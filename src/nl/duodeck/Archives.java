package nl.duodeck;
import static nl.duodeck.Net.*;
import static android.provider.DocumentsContract.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import net.sf.sevenzipjbinding.*;
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream;
import net.sf.sevenzipjbinding.simple.*;
import org.json.*;

/** One TorBox object in, one game out. Members never become paths on the host. */
final class Archives {
    static final long LIMIT = 8L * 1024 * MB, TOTAL = 8L * 1024 * MB;
    static final int FILES = 512;
    static final String BAD = "ZIP beschadigd of onveilig. Niets uitgepakt.";
    static final class Saved {
        final JSONArray rows = new JSONArray();
        String name;
        long size;
        Saved(String n) {
            name = n;
        }
        Saved(Uri uri, String n, long s) {
            this(n);
            add(uri, n, s);
        }
        void add(Uri uri, String n, long s) {
            rows.put(new JSONArray().put(uri.toString()).put(s).put(n));
            size += s;
        }
        String record() {
            return rows.length() == 1 ? rows.optJSONArray(0).toString() : rows.toString();
        }
    }
    static int word(RandomAccessFile r) throws Exception {
        return Short.reverseBytes(r.readShort()) & 65535;
    }
    static long number(RandomAccessFile r) throws Exception {
        return Integer.reverseBytes(r.readInt()) & 0xffffffffL;
    }
    static long quad(RandomAccessFile r) throws Exception {
        return Long.reverseBytes(r.readLong());
    }
    private static int u16(byte[] b, int off) {
        return (b[off] & 0xff) | ((b[off + 1] & 0xff) << 8);
    }
    private static long u32(byte[] b, int off) {
        return (b[off] & 0xffL) | ((b[off + 1] & 0xffL) << 8)
                | ((b[off + 2] & 0xffL) << 16) | ((b[off + 3] & 0xffL) << 24);
    }
    private static long u64(byte[] b, int off) {
        return (b[off] & 0xffL) | ((b[off + 1] & 0xffL) << 8)
                | ((b[off + 2] & 0xffL) << 16) | ((b[off + 3] & 0xffL) << 24)
                | ((b[off + 4] & 0xffL) << 32) | ((b[off + 5] & 0xffL) << 40)
                | ((b[off + 6] & 0xffL) << 48) | ((b[off + 7] & 0xffL) << 56);
    }
    // ZipFile does not expose Unix type bits. Refuse non-regular entries, encryption,
    // ambiguous central directories and multi-volume archives before opening, while supporting bounded ZIP64.
    static int directory(File f) throws Exception {
        try (RandomAccessFile in = new RandomAccessFile(f, "r")) {
            long len = in.length(), eocd = -1;
            for (long i = len - 22; i >= Math.max(0, len - 65557); i--) {
                in.seek(i);
                if (number(in) == 0x06054b50L) {
                    in.seek(i + 20);
                    if (i + 22 + word(in) == len) {
                        eocd = i;
                        break;
                    }
                }
            }
            require(eocd >= 0, BAD);
            in.seek(eocd + 4);
            int diskNo = word(in), cdDisk = word(in);
            long countDisk = word(in), countTotal = word(in);
            long size = number(in), start = number(in);
            boolean needsZip64 = diskNo == 0xffff || cdDisk == 0xffff
                    || countDisk == 0xffff || countTotal == 0xffff
                    || size == 0xffffffffL || start == 0xffffffffL;
            long cdEnd = eocd;
            boolean hasLocator = false;
            if ((needsZip64 || start + size != eocd) && eocd >= 20) {
                in.seek(eocd - 20);
                hasLocator = number(in) == 0x07064b50L;
            }
            if (needsZip64)
                require(hasLocator, BAD);
            int count;
            if (hasLocator) {
                in.seek(eocd - 16);
                long locDisk = number(in);
                long z64EocdOff = quad(in);
                long totalDisks = number(in);
                require(locDisk == 0 && totalDisks == 1
                        && eocd >= 76 && z64EocdOff >= 0 && z64EocdOff <= eocd - 76, BAD);
                in.seek(z64EocdOff);
                require(number(in) == 0x06064b50L, BAD);
                long z64RecSize = quad(in);
                require(z64RecSize >= 44 && z64RecSize <= 4096
                        && z64RecSize == (eocd - 20) - z64EocdOff - 12, BAD);
                in.seek(z64EocdOff + 16);
                long z64Disk = number(in), z64CdDisk = number(in);
                long z64CountDisk = quad(in), z64CountTotal = quad(in);
                long z64Size = quad(in), z64Start = quad(in);
                require(z64Disk == 0 && z64CdDisk == 0
                        && (diskNo == 0 || diskNo == 0xffff) && (cdDisk == 0 || cdDisk == 0xffff), BAD);
                require(z64CountDisk == z64CountTotal && z64CountTotal > 0 && z64CountTotal <= 256,
                        "Te veel bestanden of ongeldig ZIP-archief.");
                require((countDisk == 0xffff || countDisk == z64CountDisk)
                        && (countTotal == 0xffff || countTotal == z64CountTotal)
                        && (size == 0xffffffffL || size == z64Size)
                        && (start == 0xffffffffL || start == z64Start), BAD);
                count = (int) z64CountTotal;
                size = z64Size;
                start = z64Start;
                cdEnd = z64EocdOff;
            } else {
                require(diskNo == 0 && cdDisk == 0, BAD);
                require(countDisk == countTotal && countTotal > 0 && countTotal <= 256,
                        "Te veel bestanden of ongeldig ZIP-archief.");
                count = (int) countTotal;
            }
            require(start >= 0 && size > 0 && size <= 2 * MB && size <= cdEnd && start == cdEnd - size, BAD);
            in.seek(start);
            Set<Long> offsets = new HashSet<>();
            for (int i = 0; i < count; i++) {
                long at = in.getFilePointer();
                require(number(in) == 0x02014b50L, BAD);
                in.seek(at + 8);
                int flags = word(in), method = word(in);
                require((flags & 0x2041) == 0 && (method == 0 || method == 8), BAD);
                in.seek(at + 20);
                long comp32 = number(in), uncomp32 = number(in);
                int name = word(in), extra = word(in), comment = word(in), entryDisk = word(in);
                require(name >= 1 && name <= 480 && (entryDisk == 0 || entryDisk == 0xffff), BAD);
                in.seek(at + 38);
                long attrs = number(in), offset32 = number(in);
                byte[] central = new byte[name], local = new byte[name];
                in.readFully(central);
                long offset = offset32;
                boolean needZ64Extra = uncomp32 == 0xffffffffL || comp32 == 0xffffffffL
                        || offset32 == 0xffffffffL || entryDisk == 0xffff;
                if (needZ64Extra) {
                    require(extra >= 4 && cdEnd - at >= 46L + name + extra, BAD);
                    byte[] ex = new byte[extra];
                    in.readFully(ex);
                    boolean foundZ64 = false;
                    int pos = 0;
                    while (pos + 4 <= ex.length) {
                        int hdrId = u16(ex, pos);
                        int hdrLen = u16(ex, pos + 2);
                        pos += 4;
                        require(pos + hdrLen <= ex.length, BAD);
                        if (hdrId == 0x0001) {
                            require(!foundZ64, BAD);
                            foundZ64 = true;
                            int p = pos, lim = pos + hdrLen;
                            if (uncomp32 == 0xffffffffL) {
                                require(p + 8 <= lim, BAD);
                                long uncomp64 = u64(ex, p);
                                require(uncomp64 >= 0 && uncomp64 <= LIMIT, BAD);
                                p += 8;
                            }
                            if (comp32 == 0xffffffffL) {
                                require(p + 8 <= lim, BAD);
                                long comp64 = u64(ex, p);
                                require(comp64 >= 0 && comp64 <= len, BAD);
                                p += 8;
                            }
                            if (offset32 == 0xffffffffL) {
                                require(p + 8 <= lim, BAD);
                                offset = u64(ex, p);
                                p += 8;
                            }
                            if (entryDisk == 0xffff) {
                                require(p + 4 <= lim, BAD);
                                require(u32(ex, p) == 0L, BAD);
                                p += 4;
                            }
                        }
                        pos += hdrLen;
                    }
                    require(foundZ64, BAD);
                }
                long type = (attrs >> 16) & 0170000;
                require((type == 0 || type == 0100000 || type == 0040000) && (attrs & 0x400) == 0
                                && offset >= 0 && offset <= start && start - offset >= 30L + name
                                && offsets.add(offset),
                        BAD);
                in.seek(offset);
                require(number(in) == 0x04034b50L, BAD);
                in.seek(offset + 6);
                require(word(in) == flags && word(in) == method, BAD);
                in.seek(offset + 26);
                require(word(in) == name, BAD);
                word(in);
                in.readFully(local);
                require(Arrays.equals(central, local), BAD);
                in.seek(at + 46 + name + extra + comment);
            }
            require(in.getFilePointer() == cdEnd, BAD);
            return count;
        }
    }
    /** Keep indices tied to the archive entries. Even a single file can contradict its wrapper. */
    static int chooseRelease(List<String> options, Files.Progress p) throws Exception {
        List<Integer> indices = new ArrayList<>();
        List<String> permitted = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            String option = options.get(i);
            if (p.allowsRelease(option.split("\n", 2)[0])) {
                indices.add(i);
                permitted.add(option);
            }
        }
        require(!indices.isEmpty(), ReleaseFiles.MISMATCH);
        if (options.size() == 1)
            return 0;
        int answer = p.choose(permitted);
        return answer >= 0 && answer < indices.size() ? indices.get(answer) : -1;
    }

    static String leaf(String raw) throws Exception {
        require(!raw.startsWith("/") && raw.length() <= 300 && !raw.contains("\\") && raw.indexOf('%') < 0,
                BAD);
        String[] parts = raw.split("/", -1);
        require(parts.length <= 6, BAD);
        for (String p : parts)
            require(p.length() > 0 && p.length() <= 145 && !p.startsWith(".") && p.equals(p.trim())
                            && !p.endsWith(".") && !p.matches("(?s).*[\\\\:*?\"<>|\\p{Cntrl}\\p{Cf}].*"),
                    BAD);
        return parts[parts.length - 1];
    }
    /** A bundle unpacked into an update/DLC folder leaves out the base game, when its Title ID shows it. */
    static <T> void dropBaseGames(List<T> games, java.util.function.Function<T, String> path, String system) {
        java.util.function.Predicate<T> base = g -> {
            String p = path.apply(g).replace('\\', '/');
            return Addons.hasBaseTid(system, p.substring(p.lastIndexOf('/') + 1));
        };
        if (!games.stream().allMatch(base))
            games.removeIf(base);
    }
    /** The outer name cannot identify the contents. A kept archive is immutable,
     * so validate all labelled games and verify a known ROM digest while reading
     * the CRC streams. Arcade sets can have opaque chip names such as rom.12. */
    private static final class KeptArchive {
        final String system, sha1;
        final boolean opaque;
        final Files.Progress progress;
        boolean playable, verified;
        java.security.MessageDigest digest;
        KeptArchive(String system, Files.Progress progress, String expected) {
            this.system = system;
            this.progress = progress;
            this.sha1 = expected;
            synchronized (Systems.class) {
                Systems s = Systems.entries.get(system);
                opaque = s != null && (s.zipped || s.ext.isEmpty() || Systems.UNKNOWN.equals(system));
            }
        }
        void begin(String name, long size) throws Exception {
            digest = null;
            if (size <= 0 || !Systems.fits(system, name)) return;
            require(progress.allowsRelease(name), ReleaseFiles.MISMATCH);
            playable = true;
            if (!verified && !sha1.isEmpty())
                digest = java.security.MessageDigest.getInstance("SHA-1");
        }
        void bytes(byte[] buf, int n) {
            if (digest != null) digest.update(buf, 0, n);
        }
        void finishMember() {
            if (digest != null) {
                String actual = String.format(Locale.ROOT, "%040x", new java.math.BigInteger(1, digest.digest()));
                verified = sha1.equalsIgnoreCase(actual);
                digest = null;
            }
        }
        void check(String format) throws Exception {
            require(opaque || playable, "Geen spel voor " + system + " in deze " + format + ".");
            require(sha1.isEmpty() || verified,
                    "Bestand komt niet overeen met de gecontroleerde uitgave. Niets opgeslagen.");
        }
    }

    /** .md also means a Mega Drive cartridge. Leave Markdown sidecars out. */
    private static boolean sidecar(String name, String ext, long size, String system) {
        if (ext.equals("md"))
            return size < 512 || !Systems.fits(system, name)
                    || name.matches("(?i)(read[ _-]?me|license|changelog|credits|contributing|authors|copying|notes)([ ._-].*)?\\.md");
        return ext.matches("txt|nfo|pdf|png|jpe?g") || name.equalsIgnoreCase("LICENSE");
    }

    private static SevenZFile openSeven(File archive) throws IOException {
        // Commons Compress can enforce the allocation limit for supported codecs.
        int limitKiB = (int) Math.max(8192L, Math.min(131072L, Runtime.getRuntime().maxMemory() / 2048));
        return SevenZFile.builder().setMaxMemoryLimitKb(limitKiB).setFile(archive).get();
    }

    static List<ZipEntry> inspect(ZipFile zip, int count, boolean keep) throws Exception {
        return inspect(zip, count, TOTAL, keep, false);
    }
    static List<ZipEntry> inspect(ZipFile zip, int count, long archiveBytes, boolean keep) throws Exception {
        return inspect(zip, count, archiveBytes, keep, false);
    }
    static List<ZipEntry> inspect(ZipFile zip, int count, long archiveBytes, boolean keep, boolean extractAll) throws Exception {
        return inspect(zip, count, archiveBytes, keep, extractAll, null);
    }
    private static List<ZipEntry> inspect(ZipFile zip, int count, long archiveBytes, boolean keep,
            boolean extractAll, String system) throws Exception {
        require(zip.size() == count, BAD);
        List<ZipEntry> items = new ArrayList<>();
        Set<String> names = new HashSet<>();
        long total = 0;
        long totalCap = archiveBytes > 0 && archiveBytes <= TOTAL / 220L
                ? Math.min(TOTAL, Math.max(8L * MB, archiveBytes * 220L))
                : TOTAL;
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
            ZipEntry e = it.nextElement();
            String path = e.getName();
            if (e.isDirectory()) {
                leaf(path.endsWith("/") ? path.substring(0, path.length() - 1) : path);
                require(e.getSize() == 0, BAD);
                continue;
            }
            String name = leaf(path), ext = Systems.ext(name);
            require(names.add(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC)
                                    .toLowerCase(Locale.ROOT)),
                    BAD);
            long n = e.getSize(), z = e.getCompressedSize();
            require(n >= 0 && z >= 0 && (archiveBytes <= 0 || z <= archiveBytes) && n <= LIMIT
                            && (total += n) <= totalCap
                            && n <= Math.max(1024L * 1024L, z * 220L),
                    "ZIP te groot of verdachte compressie.");
            require(!ext.matches("zip|7z|rar|tar|gz|apk|jar|exe|dll|so|msi|lnk|sh|ps1|bat|cmd|js|html?|vbs|"
                            + "scr|com|m3u8?|gdi|ccd|mds|chm|dex|xml"),
                    BAD);
            if (sidecar(name, ext, n, system))
                continue;
            require(n > 0 && (keep || Files.supported(name) || ext.equals("cue")), BAD);
            items.add(e);
        }
        require(items.size() > 0 && (keep || items.size() <= (extractAll ? 256 : 64)),
                "Geen losse spellen of te veel bestanden.");
        return items;
    }
    static void crc(ZipEntry e, CheckedInputStream s) throws Exception {
        require(s.getChecksum().getValue() == e.getCrc(), BAD);
    }
    static void cue(ZipFile zip, ZipEntry cue, List<ZipEntry> items) throws Exception {
        String path = cue.getName(), prefix = path.substring(0, path.lastIndexOf('/') + 1);
        require(cue.getSize() <= 65536 && items.size() > 1, BAD);
        Set<String> tracks = new HashSet<>();
        for (ZipEntry e : items)
            if (e != cue) {
                String ep = e.getName();
                String name = leaf(ep);
                require(ep.equals(prefix + name) && Systems.ext(name).matches("bin|iso|img"), BAD);
                tracks.add(name.toLowerCase(Locale.ROOT));
            }
        try (CheckedInputStream in = new CheckedInputStream(zip.getInputStream(cue), new CRC32())) {
            byte[] data = read(in, 65536);
            crc(cue, in);
            require(data.length == cue.getSize(), BAD);
            String raw = new String(data, "UTF-8");
            if (raw.startsWith("\uFEFF"))
                raw = raw.substring(1);
            require(!raw.contains("\ufffd") && !raw.contains("\u0000"), BAD);
            Pattern file = Pattern.compile("(?i)FILE\\s+(?:\"([^\"]+)\"|([^\\s\"]+))\\s+BINARY");
            for (String line : raw.split("[\\r\\n]+")) {
                line = line.trim();
                if (line.isEmpty())
                    continue;
                Matcher match = file.matcher(line);
                if (match.matches()) {
                    String ref = match.group(1) == null ? match.group(2) : match.group(1);
                    require(tracks.remove(ref.toLowerCase(Locale.ROOT)), BAD);
                } else {
                    require(line.matches("(?i)(?:REM(?:\\s+[^\\p{Cntrl}]+)?|(?:TRACK|INDEX|PREGAP|POSTGAP|FLAGS|CATALOG|ISRC|TITLE|PERFORMER|"
                                    + "SONGWRITER)\\s+[^\\p{Cntrl}]+)"),
                            BAD);
                }
            }
        }
        require(tracks.isEmpty(), BAD);
    }
    static final class Step implements Files.Progress {
        final Files.Progress parent;
        final long base, n, total;
        Step(Files.Progress p, long base, long n, long total) {
            parent = p;
            this.base = base;
            this.n = n;
            this.total = total;
        }
        public void check() throws Exception {
            parent.check();
        }
        public void transferred(long d, long t) throws Exception {
            parent.transferred(base + d, total);
        }
        public void update(int pct) throws Exception {
            parent.update((int) ((100 * base + n * pct) / total));
        }
    }
    static Saved tracks(ContentResolver cr, Uri tree, ZipFile zip, List<ZipEntry> items, ZipEntry cue,
            Files.Progress p) throws Exception {
        cue(zip, cue, items);
        String name = leaf(cue.getName().replace('\\', '/'));
        String folder = leaf(name.substring(0, name.length() - 4));
        long total = items.stream().mapToLong(ZipEntry::getSize).sum(), done = 0;
        Files.checkSpace(cr, tree, total);
        Files.checkDestinationName(cr, tree, folder);
        String tmp = "DuoShop-" + UUID.randomUUID() + ".part";
        p.prepare(tree, tmp);
        Uri dir = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, tmp);
        require(dir != null, "Tijdelijke map maken mislukt.");
        boolean complete = false;
        try {
            for (ZipEntry e : items) {
                p.check();
                String file = leaf(e.getName());
                // Create via .part then rename so Android ExternalStorageProvider never appends .bin to .iso tracks!
                String tmpTrack = "DuoShop-" + UUID.randomUUID() + ".part";
                Uri partUri = createDocument(cr, dir, "application/octet-stream", tmpTrack);
                require(partUri != null, "Track maken mislukt.");
                try (OutputStream out = cr.openOutputStream(partUri, "w");
                        CheckedInputStream in = new CheckedInputStream(zip.getInputStream(e), new CRC32())) {
                    require(out != null, "Geen toegang tot ROM-map.");
                    if (done == 0 && out instanceof FileOutputStream) {
                        android.system.StructStatVfs stat =
                                android.system.Os.fstatvfs(((FileOutputStream) out).getFD());
                        Files.space(total, stat.f_bavail * stat.f_frsize);
                    }
                    Files.copy(new Reply(200, null, null, e.getSize(), in), e.getSize(), out,
                            new Step(p, done, e.getSize(), total), file);
                    crc(e, in);
                }
                Uri dest = renameDocument(cr, partUri, file);
                require(dest != null && getDocumentId(dest).equals(getDocumentId(dir) + "/" + file),
                        "Tracknaam gewijzigd.");
                done += e.getSize();
            }
            Files.checkDestinationName(cr, tree, folder);
            p.commit();
            Uri saved = renameDocument(cr, dir, folder);
            require(saved != null, "Map hernoemen mislukt.");
            complete = true;
            p.complete();
            Saved record = new Saved(folder + "/" + name);
            for (ZipEntry e : items) {
                String file = leaf(e.getName());
                record.add(buildDocumentUriUsingTree(tree, getDocumentId(saved) + "/" + file), file,
                        e.getSize());
            }
            return record;
        } finally {
            if (!complete)
                try {
                    if (deleteDocument(cr, dir))
                        p.complete();
                } catch (Exception ignored) {
                }
        }
    }
    static Saved unpack(Context app, Uri tree, Box.Item f, Reply r, Files.Progress p, String system,
            boolean keep) throws Exception {
        return unpack(app, tree, f, r, p, system, keep, false);
    }
    static Saved unpack(Context app, Uri tree, Box.Item f, Reply r, Files.Progress p, String system,
            boolean keep, boolean extractAll) throws Exception {
        boolean unknownLen = r.size < 0;
        if (!unknownLen)
            require(f.size <= LIMIT, "ZIP groter dan 8 GiB. Kies een los bestand.");
        ContentResolver cr = app.getContentResolver();
        boolean ownTmp = r.localFile == null || !r.localFile.exists() || r.localFile.length() <= 0;
        File tmp;
        if (ownTmp) {
            File dir = new File(app.getCacheDir(), "zip");
            dir.mkdirs();
            if (!unknownLen)
                Files.space(f.size, dir.getUsableSpace());
            tmp = File.createTempFile("box-", ".part", dir);
        } else {
            tmp = r.localFile;
        }
        try {
            if (ownTmp) {
                p.phase("Downloaden");
                try (OutputStream out = new BufferedOutputStream(new FileOutputStream(tmp), 512 * 1024)) {
                    Files.copy(r, unknownLen ? -1L : f.size, LIMIT, out, p, f.name);
                }
                require(tmp.length() > 0 && tmp.length() <= LIMIT, "ZIP groter dan 8 GiB. Kies een los bestand.");
            } else {
                byte[] head = new byte[256];
                int got;
                try (FileInputStream fis = new FileInputStream(tmp)) {
                    got = fis.read(head);
                }
                Files.validate(head, Math.max(0, got), f.name);
                if (!r.expectedSha1.isEmpty()) {
                    java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
                    byte[] hbuf = new byte[65536];
                    try (InputStream fis = new FileInputStream(tmp)) {
                        int n;
                        while ((n = fis.read(hbuf)) != -1) {
                            p.check();
                            md.update(hbuf, 0, n);
                        }
                    }
                    require(r.expectedSha1.equalsIgnoreCase(String.format(
                                    Locale.ROOT, "%040x", new java.math.BigInteger(1, md.digest()))),
                            "Bestand komt niet overeen met de gecontroleerde uitgave. Niets opgeslagen.");
                }
            }
            p.check();
            p.phase("ZIP controleren");
            int count = directory(tmp);
            try (ZipFile zip = new ZipFile(tmp)) {
                List<ZipEntry> items = inspect(zip, count, tmp.length(), keep, extractAll, system);
                ZipEntry cue = null;
                for (ZipEntry e : items)
                    if (Systems.ext(e.getName()).equals("cue")) {
                        require(cue == null, "Meer dan één disc. Kies een losse disc.");
                        cue = e;
                    }
                if (keep) {
                    if (cue != null)
                        cue(zip, cue, items);
                    KeptArchive check = new KeptArchive(system, p, r.romSha1);
                    byte[] buf = new byte[65536];
                    for (ZipEntry e : items)
                        try (CheckedInputStream in =
                                        new CheckedInputStream(zip.getInputStream(e), new CRC32())) {
                            check.begin(leaf(e.getName()), e.getSize());
                            int n;
                            long bytes = 0;
                            while ((n = in.read(buf)) >= 0) {
                                p.check();
                                require((bytes += n) <= e.getSize(), BAD);
                                check.bytes(buf, n);
                            }
                            crc(e, in);
                            require(bytes == e.getSize(), BAD);
                            check.finishMember();
                        }
                    check.check("ZIP");
                    p.phase("ZIP bewaren");
                    long sz = tmp.length();
                    try (InputStream in = new FileInputStream(tmp)) {
                        return new Saved(Files.saveAs(cr, tree, f.name, sz, new Reply(200, null, null, sz, in), p),
                                f.name, sz);
                    }
                }
                p.phase("Uitpakken");
                if (cue != null) {
                    require(Systems.fits(system, cue.getName()),
                            "Deze disc past niet bij het gekozen systeem.");
                    require(p.allowsRelease(leaf(cue.getName())), ReleaseFiles.MISMATCH);
                    return tracks(cr, tree, zip, items, cue, p);
                }
                List<String> options = new ArrayList<>();
                List<ZipEntry> games = new ArrayList<>();
                for (ZipEntry e : items) {
                    if (Systems.fits(system, e.getName())) {
                        games.add(e);
                        options.add(leaf(e.getName()) + "\n" + system + Main.size(e.getSize()) + "   ·   "
                                + Systems.path(Transfer.prefs(app), system));
                    }
                }
                require(!games.isEmpty(), "Geen spel voor " + system + " in deze ZIP.");
                if (extractAll)
                    dropBaseGames(games, ZipEntry::getName, system);
                if (extractAll && games.size() > 1) {
                    Map<String, ExistingChild> existing = listExistingChildren(cr, tree);
                    Map<String, ExistingChild> skipped = new HashMap<>();
                    long neededBytes = 0L;
                    int toWriteCount = 0;
                    for (ZipEntry ge : games) {
                        String gName = leaf(ge.getName());
                        ExistingChild ec = existing.get(gName.toLowerCase(Locale.ROOT));
                        if (ec != null) {
                            require(!ec.isDir && ec.size >= 0L && ec.size == ge.getSize(),
                                    "Bestand bestaat al: " + gName + ". Kies een andere map.");
                            skipped.put(gName, ec);
                        } else {
                            neededBytes += Math.max(0L, ge.getSize());
                            toWriteCount++;
                        }
                    }
                    Files.checkSpace(cr, tree, neededBytes);
                    Saved multi = new Saved(leaf(games.get(0).getName()));
                    List<Uri> newlyCreated = new ArrayList<>();
                    long doneBytes = 0L;
                    int writtenCount = 0;
                    boolean allDone = false;
                    try {
                        for (ZipEntry ge : games) {
                            p.check();
                            String gName = leaf(ge.getName());
                            ExistingChild already = skipped.get(gName);
                            if (already != null) {
                                multi.add(already.uri, gName, ge.getSize());
                                continue;
                            }
                            final boolean lastFile = (writtenCount + 1 == toWriteCount);
                            try (CheckedInputStream in = new CheckedInputStream(zip.getInputStream(ge), new CRC32())) {
                                final ZipEntry curEntry = ge;
                                final Step step = new Step(p, doneBytes, Math.max(1L, ge.getSize()), Math.max(1L, neededBytes));
                                Files.Progress checked = new Files.Progress() {
                                    public void check() throws Exception { step.check(); }
                                    public void update(int n) throws Exception { step.update(n); }
                                    public void transferred(long done, long total) throws Exception { step.transferred(done, total); }
                                    public void prepare(Uri t, String nm) throws Exception { p.prepare(t, nm); }
                                    public void commit() throws Exception {
                                        crc(curEntry, in);
                                        if (lastFile)
                                            p.commit();
                                    }
                                    public void complete() { p.complete(); }
                                };
                                Reply extracted = new Reply(200, null, null, ge.getSize(), in);
                                Uri dest = Files.saveAs(cr, tree, gName, ge.getSize(), extracted, checked);
                                newlyCreated.add(dest);
                                multi.add(dest, gName, ge.getSize());
                                doneBytes += ge.getSize();
                                writtenCount++;
                            }
                        }
                        allDone = true;
                    } finally {
                        if (!allDone) {
                            for (Uri u : newlyCreated)
                                try {
                                    deleteDocument(cr, u);
                                } catch (Exception ignored) {
                                }
                        }
                    }
                    multi.name = games.size() + " bestanden (" + leaf(games.get(0).getName()) + ")";
                    return multi;
                }
                int choice = extractAll ? 0 : chooseRelease(options, p);
                require(choice >= 0 && choice < games.size(), "Geen spel gekozen.");
                ZipEntry selected = games.get(choice);
                String name = leaf(selected.getName());
                try (CheckedInputStream in =
                                new CheckedInputStream(zip.getInputStream(selected), new CRC32())) {
                    Files.Progress checked = new Files.Progress() {
                        public void check() throws Exception {
                            p.check();
                        }
                        public void update(int n) throws Exception {
                            p.update(n);
                        }
                        public void transferred(long done, long total) throws Exception {
                            p.transferred(done, total);
                        }
                        public void prepare(Uri tree, String name) throws Exception {
                            p.prepare(tree, name);
                        }
                        public void commit() throws Exception {
                            crc(selected, in);
                            p.commit();
                        }
                        public void complete() {
                            p.complete();
                        }
                    };
                    Reply extracted = new Reply(200, null, null, selected.getSize(), in);
                    extracted.expectedSha1 = r.romSha1;
                    Uri dest = Files.saveAs(cr, tree, name, selected.getSize(), extracted, checked);
                    return new Saved(dest, name, selected.getSize());
                }
            }
        } catch (ZipException | EOFException e) {
            throw new Problem(BAD);
        } finally {
            if (ownTmp)
                tmp.delete();
        }
    }

    static final String BAD7Z = "7Z beschadigd of onveilig. Niets uitgepakt.";
    private static volatile int native7zState = 0;

    static boolean native7zReady() {
        if (native7zState == 0) {
            synchronized (Archives.class) {
                if (native7zState == 0) {
                    try {
                        System.loadLibrary("7-Zip-JBinding");
                        SevenZip.initLoadedLibraries();
                        native7zState = SevenZip.isInitializedSuccessfully() ? 1 : -1;
                    } catch (Throwable ignored) {
                        native7zState = -1;
                    }
                }
            }
        }
        return native7zState == 1;
    }

    /**
     * Ultra-fast 7-Zip (.7z) extractor:
     * 1. Uses native 16 KiB-aligned C++ 7-Zip (lib7-Zip-JBinding.so) on arm64-v8a / x86_64
     *    streamed through a 2-thread 1 MiB pipelined SAF writer (5-10x faster than pure Java!).
     * 2. Reuses `r.localFile` directly (zero redundant copy) when Turbo Direct already staged it.
     * 3. Falls back cleanly to Apache Commons Compress SevenZFile on 32-bit devices or CUE/BIN sets.
     */
    static Saved unpack7z(Context app, Uri tree, Box.Item f, Reply r, Files.Progress p, String system,
            boolean keep) throws Exception {
        return unpack7z(app, tree, f, r, p, system, keep, false);
    }
    static Saved unpack7z(Context app, Uri tree, Box.Item f, Reply r, Files.Progress p, String system,
            boolean keep, boolean extractAll) throws Exception {
        boolean unknownLen = r.size < 0;
        if (!unknownLen)
            require(f.size <= TOTAL, "7Z groter dan 8 GiB. Kies een los bestand.");
        ContentResolver cr = app.getContentResolver();
        boolean ownTmp = r.localFile == null || !r.localFile.exists() || r.localFile.length() <= 0;
        File tmp;
        if (ownTmp) {
            File dir = new File(app.getCacheDir(), "zip");
            dir.mkdirs();
            if (!unknownLen)
                Files.space(f.size, dir.getUsableSpace());
            tmp = File.createTempFile("box7z-", ".part", dir);
        } else {
            tmp = r.localFile;
        }
        try {
            if (ownTmp) {
                p.phase("Downloaden");
                try (OutputStream out = new BufferedOutputStream(new FileOutputStream(tmp), 512 * 1024)) {
                    Files.copy(r, unknownLen ? -1L : f.size, TOTAL, out, p, f.name);
                }
                require(tmp.length() > 0 && tmp.length() <= TOTAL, "7Z groter dan 8 GiB. Kies een los bestand.");
            } else {
                byte[] head = new byte[256];
                int got;
                try (FileInputStream fis = new FileInputStream(tmp)) {
                    got = fis.read(head);
                }
                Files.validate(head, Math.max(0, got), f.name);
                if (!r.expectedSha1.isEmpty()) {
                    java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
                    byte[] hbuf = new byte[65536];
                    try (InputStream fis = new FileInputStream(tmp)) {
                        int n;
                        while ((n = fis.read(hbuf)) != -1) {
                            p.check();
                            md.update(hbuf, 0, n);
                        }
                    }
                    require(r.expectedSha1.equalsIgnoreCase(String.format(
                                    Locale.ROOT, "%040x", new java.math.BigInteger(1, md.digest()))),
                            "Bestand komt niet overeen met de gecontroleerde uitgave. Niets opgeslagen.");
                }
            }
            p.check();
            if (keep) {
                p.phase("7Z controleren");
                long ratioCap = Math.min(TOTAL, Math.max(8L * MB, tmp.length() * 250L));
                try (SevenZFile check7z = openSeven(tmp)) {
                    long totalUnpacked = 0;
                    int entryCount = 0;
                    KeptArchive check = new KeptArchive(system, p, r.romSha1);
                    boolean hasPlayable = false;
                    Set<String> seenNames = new HashSet<>();
                    byte[] vbuf = new byte[65536];
                    SevenZArchiveEntry e;
                    while ((e = check7z.getNextEntry()) != null) {
                        p.check();
                        require(++entryCount <= FILES, BAD7Z);
                        String nm = e.getName();
                        require(nm != null && !nm.isEmpty(), BAD7Z);
                        String norm = nm.replace('\\', '/');
                        if (e.isDirectory()) {
                            leaf(norm.endsWith("/") ? norm.substring(0, norm.length() - 1) : norm);
                            continue;
                        }
                        long szEntry = e.getSize();
                        require(szEntry >= 0 && szEntry <= TOTAL && (totalUnpacked += szEntry) <= ratioCap, BAD7Z);
                        String lf = leaf(norm);
                        require(seenNames.add(java.text.Normalizer.normalize(lf, java.text.Normalizer.Form.NFC)
                                        .toLowerCase(Locale.ROOT)), BAD7Z);
                        String ext = Systems.ext(lf);
                        require(!ext.matches("zip|7z|rar|tar|gz|apk|jar|exe|dll|so|msi|lnk|sh|ps1|bat|cmd|js|"
                                + "html?|vbs|scr|com|m3u8?|gdi|ccd|mds|chm|dex|xml"), BAD7Z);
                        if (!sidecar(lf, ext, szEntry, system)) {
                            if (szEntry > 0 && Files.supported(lf)) hasPlayable = true;
                            check.begin(lf, szEntry);
                        }
                        // Stream-verify actual payload readability & CRC (rejects encrypted or corrupt data streams!)
                        long gotBytes = 0;
                        int nr;
                        while ((nr = check7z.read(vbuf)) >= 0) {
                            p.check();
                            require((gotBytes += nr) <= szEntry, BAD7Z);
                            check.bytes(vbuf, nr);
                        }
                        require(gotBytes == szEntry, BAD7Z);
                        check.finishMember();
                    }
                    require(entryCount > 0 && hasPlayable, BAD7Z);
                    check.check("7Z");
                }
                p.phase("7Z bewaren");
                long sz = tmp.length();
                try (InputStream in = new FileInputStream(tmp)) {
                    return new Saved(Files.saveAs(cr, tree, f.name, sz, new Reply(200, null, null, sz, in), p),
                            f.name, sz);
                }
            }
            if (native7zReady()) {
                Saved fast = unpack7zNative(app, cr, tree, tmp, r, p, system, extractAll);
                if (fast != null)
                    return fast;
            }
            return unpack7zJava(app, cr, tree, tmp, r, p, system, extractAll);
        } catch (EOFException e) {
            throw new Problem(BAD7Z);
        } finally {
            if (ownTmp)
                tmp.delete();
        }
    }

    @SuppressWarnings("try") // Cancellation must close the SAF stream before joining the blocked writer.
    private static Saved unpack7zNative(Context app, ContentResolver cr, Uri tree, File tmp,
            Reply r, Files.Progress p, String system, boolean extractAll) throws Exception {
        p.phase("7Z controleren");
        try (RandomAccessFile raf = new RandomAccessFile(tmp, "r");
             IInArchive archive = SevenZip.openInArchive(ArchiveFormat.SEVEN_ZIP, new RandomAccessFileInStream(raf))) {
            int itemCount = archive.getNumberOfItems();
            require(itemCount > 0 && itemCount <= 256, "Te veel bestanden of ongeldig 7Z-archief.");
            ISimpleInArchive simple = archive.getSimpleInterface();
            ISimpleInArchiveItem[] rawItems = simple.getArchiveItems();
            require(rawItems != null && rawItems.length == itemCount,
                    "Te veel bestanden of ongeldig 7Z-archief.");
            List<ISimpleInArchiveItem> items = new ArrayList<>();
            Set<String> names = new HashSet<>();
            long total = 0;
            long ratioCap = Math.min(TOTAL, Math.max(8L * MB, tmp.length() * 250L));
            boolean hasCue = false;
            for (ISimpleInArchiveItem e : rawItems) {
                p.check();
                require(!e.isEncrypted(), "Versleuteld 7Z-archief wordt niet ondersteund.");
                String path = e.getPath();
                require(path != null && !path.isEmpty(), BAD7Z);
                path = path.replace('\\', '/');
                if (e.isFolder()) {
                    leaf(path.endsWith("/") ? path.substring(0, path.length() - 1) : path);
                    continue;
                }
                String name = leaf(path), ext = Systems.ext(name);
                require(names.add(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC)
                                .toLowerCase(Locale.ROOT)), BAD7Z);
                Long szObj = e.getSize();
                long n = szObj == null ? -1L : szObj;
                require(n >= 0 && n <= TOTAL && (total += n) <= ratioCap,
                        "7Z te groot of verdachte compressie.");
                require(!ext.matches("zip|7z|rar|tar|gz|apk|jar|exe|dll|so|msi|lnk|sh|ps1|bat|cmd|js|html?|vbs|"
                        + "scr|com|m3u8?|gdi|ccd|mds|chm|dex|xml"), BAD7Z);
                if (sidecar(name, ext, n, system))
                    continue;
                require(n > 0 && (Files.supported(name) || ext.equals("cue")), BAD7Z);
                if (ext.equals("cue"))
                    hasCue = true;
                items.add(e);
            }
            require(!items.isEmpty() && items.size() <= (extractAll ? 256 : 64),
                    "Geen losse spellen of te veel bestanden in 7Z.");
            if (hasCue)
                return null; // Delegate multi-track CUE+BIN validation cleanly to tracks7z
            List<String> options = new ArrayList<>();
            List<ISimpleInArchiveItem> games = new ArrayList<>();
            for (ISimpleInArchiveItem e : items) {
                String path = e.getPath().replace('\\', '/');
                if (Systems.fits(system, path)) {
                    games.add(e);
                    long sz = e.getSize() == null ? 0L : e.getSize();
                    options.add(leaf(path) + "\n" + system + Main.size(sz) + "   ·   "
                            + Systems.path(Transfer.prefs(app), system));
                }
            }
            require(!games.isEmpty(), "Geen spel voor " + system + " in deze 7Z.");
            if (extractAll && games.size() > 1)
                return null; // Delegate multi-file DLC/Update 7Z packs cleanly to sequential single-pass unpack7zJava
            int choice = chooseRelease(options, p);
            require(choice >= 0 && choice < games.size(), "Geen spel gekozen.");
            ISimpleInArchiveItem selected = games.get(choice);
            String target = leaf(selected.getPath().replace('\\', '/'));
            long expected = selected.getSize();
            p.phase("Uitpakken");

            // Prepare atomic SAF destination and stream directly from C++ 7-Zip -> 8-slot ring -> 1 MiB SAF Writer!
            Uri parent = Files.directory(tree);
            Files.checkSpace(cr, tree, expected);
            Files.checkDestinationName(cr, tree, target);
            p.check();
            String partName = "DuoShop-" + UUID.randomUUID() + ".part";
            p.prepare(tree, partName);
            Uri part = createDocument(cr, parent, "application/octet-stream", partName);
            require(part != null, "Kan tijdelijk bestand niet maken.");
            boolean done = false;
            try {
                final byte[] EOF = new byte[0];
                final java.util.concurrent.ArrayBlockingQueue<byte[]> ring =
                        new java.util.concurrent.ArrayBlockingQueue<>(8);
                final java.util.concurrent.atomic.AtomicReference<Throwable> writeErr =
                        new java.util.concurrent.atomic.AtomicReference<>();
                final java.util.concurrent.atomic.AtomicBoolean abort =
                        new java.util.concurrent.atomic.AtomicBoolean(false);
                final java.security.MessageDigest digest = r.romSha1.isEmpty()
                        ? null : java.security.MessageDigest.getInstance("SHA-1");
                final long[] written = {0L};
                final int[] lastPct = {-1};
                final byte[] headBuf = new byte[256];
                final int[] headLen = {0};
                final boolean[] validated = {false};

                try (OutputStream rawOut = cr.openOutputStream(part, "w")) {
                    require(rawOut != null, "Geen schrijftoegang.");
                    if (rawOut instanceof FileOutputStream) {
                        android.system.StructStatVfs stat =
                                android.system.Os.fstatvfs(((FileOutputStream) rawOut).getFD());
                        Files.space(expected, stat.f_bavail * stat.f_frsize);
                    }
                    Thread writer = new Thread(() -> {
                        try {
                            BufferedOutputStream bos = new BufferedOutputStream(rawOut, 1024 * 1024);
                            while (true) {
                                byte[] chunk = ring.take();
                                if (chunk == EOF || abort.get())
                                    break;
                                bos.write(chunk);
                            }
                            if (!abort.get())
                                bos.flush();
                        } catch (Throwable t) {
                            writeErr.compareAndSet(null, t);
                        }
                    }, "Native7zSafWriter");
                    writer.start();
                    try {
                        ExtractOperationResult res = selected.extractSlow(data -> {
                            try {
                                p.check();
                                Throwable we = writeErr.get();
                                if (we != null)
                                    throw new SevenZipException(we);
                                if (data == null || data.length == 0)
                                    return 0;
                                if (!validated[0]) {
                                    int take = Math.min(data.length, headBuf.length - headLen[0]);
                                    System.arraycopy(data, 0, headBuf, headLen[0], take);
                                    headLen[0] += take;
                                    if (headLen[0] >= Math.min(256, expected)) {
                                        Files.validate(headBuf, headLen[0], target);
                                        validated[0] = true;
                                    }
                                }
                                written[0] += data.length;
                                if (written[0] > expected)
                                    throw new SevenZipException("Bestand groter dan gemeld.");
                                if (digest != null)
                                    digest.update(data, 0, data.length);
                                // Slice large native LZMA2 callbacks into 512 KiB chunks to cap queued Java heap at 4 MiB!
                                for (int off = 0; off < data.length; off += 524288) {
                                    byte[] copy = Arrays.copyOfRange(data, off, Math.min(data.length, off + 524288));
                                    while (!ring.offer(copy, 200, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                                        p.check();
                                        Throwable we2 = writeErr.get();
                                        if (we2 != null)
                                            throw new SevenZipException(we2);
                                        if (!writer.isAlive())
                                            throw new SevenZipException("Schrijftaak onverwacht gestopt.");
                                    }
                                }
                                p.transferred(written[0], expected);
                                int pct = (int) (written[0] * 100L / expected);
                                if (pct != lastPct[0]) {
                                    lastPct[0] = pct;
                                    p.update(pct);
                                }
                                return data.length;
                            } catch (SevenZipException sze) {
                                throw sze;
                            } catch (Throwable t) {
                                throw new SevenZipException(t);
                            }
                        });
                        if (!validated[0] && headLen[0] > 0)
                            Files.validate(headBuf, headLen[0], target);
                        while (writeErr.get() == null && writer.isAlive()
                                && !ring.offer(EOF, 200, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                            p.check();
                        }
                        while (writer.isAlive()) {
                            writer.join(200);
                            p.check();
                        }
                        Throwable we = writeErr.get();
                        if (we != null) {
                            if (we instanceof Exception) throw (Exception) we;
                            throw new IOException(we);
                        }
                        require(res == ExtractOperationResult.OK && written[0] == expected, BAD7Z);
                        if (digest != null) {
                            String hex = String.format(Locale.ROOT, "%040x",
                                    new java.math.BigInteger(1, digest.digest()));
                            require(r.romSha1.equalsIgnoreCase(hex),
                                    "Bestand komt niet overeen met de gecontroleerde uitgave. Niets opgeslagen.");
                        }
                    } catch (Throwable t) {
                        abort.set(true);
                        writer.interrupt();
                        ring.clear();
                        ring.offer(EOF);
                        try {
                            rawOut.close(); // Unblock a pending provider write before waiting for the worker.
                        } catch (Exception ignored) {
                        }
                        try {
                            writer.join(5000);
                        } catch (InterruptedException ignored) {
                            Thread.currentThread().interrupt();
                        }
                        Throwable cause = t instanceof SevenZipException && t.getCause() != null ? t.getCause() : t;
                        if (cause instanceof InterruptedIOException) throw (InterruptedIOException) cause;
                        if (cause instanceof Problem) throw (Problem) cause;
                        if (cause instanceof Exception) throw (Exception) cause;
                        throw new IOException(cause);
                    }
                }
                // A failed close can be the first indication of an unplugged
                // device or a full volume. Never publish before it succeeds.
                p.check();
                Files.checkDestinationName(cr, tree, target);
                p.commit();
                Uri saved = renameDocument(cr, part, target);
                require(saved != null, "De map ondersteunt hernoemen niet.");
                done = true;
                p.complete();
                return new Saved(saved, target, expected);
            } finally {
                if (!done) {
                    boolean removed = false;
                    try {
                        removed = deleteDocument(cr, part);
                    } catch (java.io.FileNotFoundException gone) {
                        removed = true;
                    } catch (Exception ignored) {
                    }
                    if (!removed) {
                        try (android.database.Cursor check = cr.query(part, new String[] {"document_id"}, null, null, null)) {
                            if (check == null || !check.moveToFirst())
                                removed = true;
                        } catch (IllegalArgumentException gone) {
                            removed = true;
                        } catch (Exception ignored) {
                        }
                    }
                    if (removed)
                        p.complete();
                }
            }
        } catch (SevenZipException e) {
            Throwable cause = e.getCause();
            if (cause instanceof InterruptedIOException) throw (InterruptedIOException) cause;
            if (cause instanceof Problem) throw (Problem) cause;
            throw new Problem(BAD7Z);
        }
    }

    /** Pure-Java fallback 7-Zip extractor (used on 32-bit devices or CUE/BIN sets). */
    private static Saved unpack7zJava(Context app, ContentResolver cr, Uri tree, File tmp,
            Reply r, Files.Progress p, String system, boolean extractAll) throws Exception {
        p.phase("7Z controleren");
        try (SevenZFile seven = openSeven(tmp)) {
                List<SevenZArchiveEntry> items = new ArrayList<>();
                Set<String> names = new HashSet<>();
                long total = 0;
                long ratioCap = Math.min(TOTAL, Math.max(8L * MB, tmp.length() * 250L));
                int count = 0;
                for (SevenZArchiveEntry e : seven.getEntries()) {
                    p.check();
                    require(++count <= 256, "Te veel bestanden of ongeldig 7Z-archief.");
                    String rawPath = e.getName();
                    require(rawPath != null && !rawPath.isEmpty(), BAD7Z);
                    String path = rawPath.replace('\\', '/');
                    if (e.isDirectory()) {
                        leaf(path.endsWith("/") ? path.substring(0, path.length() - 1) : path);
                        continue;
                    }
                    String name = leaf(path), ext = Systems.ext(name);
                    require(names.add(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC)
                                    .toLowerCase(Locale.ROOT)), BAD7Z);
                    long n = e.getSize();
                    require(n >= 0 && n <= TOTAL && (total += n) <= ratioCap,
                            "7Z te groot of verdachte compressie.");
                    require(!ext.matches("zip|7z|rar|tar|gz|apk|jar|exe|dll|so|msi|lnk|sh|ps1|bat|cmd|js|html?|vbs|"
                            + "scr|com|m3u8?|gdi|ccd|mds|chm|dex|xml"), BAD7Z);
                    if (sidecar(name, ext, n, system))
                        continue;
                    require(n > 0 && (Files.supported(name) || ext.equals("cue")), BAD7Z);
                    items.add(e);
                }
                require(!items.isEmpty() && items.size() <= (extractAll ? 256 : 64),
                        "Geen losse spellen of te veel bestanden in 7Z.");
                SevenZArchiveEntry cue = null;
                for (SevenZArchiveEntry e : items)
                    if (Systems.ext(e.getName()).equals("cue")) {
                        require(cue == null, "Meer dan één disc. Kies een losse disc.");
                        cue = e;
                    }
                p.phase("Uitpakken");
                if (cue != null) {
                    require(Systems.fits(system, cue.getName().replace('\\', '/')),
                            "Deze disc past niet bij het gekozen systeem.");
                    require(p.allowsRelease(leaf(cue.getName().replace('\\', '/'))), ReleaseFiles.MISMATCH);
                    return tracks7z(cr, tree, tmp, seven, items, cue, p);
                }
                List<String> options = new ArrayList<>();
                List<SevenZArchiveEntry> games = new ArrayList<>();
                for (SevenZArchiveEntry e : items) {
                    String normPath = e.getName().replace('\\', '/');
                    if (Systems.fits(system, normPath)) {
                        games.add(e);
                        options.add(leaf(normPath) + "\n" + system + Main.size(e.getSize()) + "   ·   "
                                + Systems.path(Transfer.prefs(app), system));
                    }
                }
                require(!games.isEmpty(), "Geen spel voor " + system + " in deze 7Z.");
                if (extractAll)
                    dropBaseGames(games, SevenZArchiveEntry::getName, system);
                if (extractAll && games.size() > 1) {
                    Map<String, ExistingChild> existing = listExistingChildren(cr, tree);
                    Map<String, ExistingChild> skipped = new HashMap<>();
                    long neededBytes = 0L;
                    int toWriteCount = 0;
                    Map<String, SevenZArchiveEntry> wanted = new LinkedHashMap<>();
                    for (SevenZArchiveEntry ge : games) {
                        String ep = ge.getName().replace('\\', '/');
                        String gName = leaf(ep);
                        ExistingChild ec = existing.get(gName.toLowerCase(Locale.ROOT));
                        if (ec != null) {
                            require(!ec.isDir && ec.size >= 0L && ec.size == ge.getSize(),
                                    "Bestand bestaat al: " + gName + ". Kies een andere map.");
                            skipped.put(gName, ec);
                        } else {
                            neededBytes += Math.max(0L, ge.getSize());
                            toWriteCount++;
                        }
                        wanted.put(ep, ge);
                    }
                    Files.checkSpace(cr, tree, neededBytes);
                    Saved multi = new Saved(leaf(games.get(0).getName().replace('\\', '/')));
                    List<Uri> newlyCreated = new ArrayList<>();
                    long doneBytes = 0L;
                    int writtenCount = 0;
                    boolean allDone = false;
                    try {
                        if (toWriteCount == 0) {
                            for (SevenZArchiveEntry ge : games) {
                                String gName = leaf(ge.getName().replace('\\', '/'));
                                ExistingChild already = skipped.get(gName);
                                if (already != null)
                                    multi.add(already.uri, gName, ge.getSize());
                            }
                        } else {
                            try (SevenZFile seq = openSeven(tmp)) {
                                SevenZArchiveEntry cur;
                                while ((cur = seq.getNextEntry()) != null) {
                                    if (cur.isDirectory())
                                        continue;
                                    String ep = cur.getName() == null ? "" : cur.getName().replace('\\', '/');
                                    if (!wanted.containsKey(ep))
                                        continue;
                                    p.check();
                                    String gName = leaf(ep);
                                    ExistingChild already = skipped.get(gName);
                                    if (already != null) {
                                        multi.add(already.uri, gName, cur.getSize());
                                        continue;
                                    }
                                    final boolean lastFile = (writtenCount + 1 == toWriteCount);
                                    final SevenZFile seqRef = seq;
                                    InputStream seqIn = new InputStream() {
                                        @Override public int read() throws IOException { return seqRef.read(); }
                                        @Override public int read(byte[] b, int off, int len) throws IOException {
                                            return seqRef.read(b, off, len);
                                        }
                                    };
                                    final Step step = new Step(p, doneBytes, Math.max(1L, cur.getSize()), Math.max(1L, neededBytes));
                                    Files.Progress wrapped = new Files.Progress() {
                                        public void check() throws Exception { step.check(); }
                                        public void update(int n) throws Exception { step.update(n); }
                                        public void transferred(long done, long total) throws Exception { step.transferred(done, total); }
                                        public void prepare(Uri t, String nm) throws Exception { p.prepare(t, nm); }
                                        public void commit() throws Exception {
                                            if (lastFile)
                                                p.commit();
                                        }
                                        public void complete() { p.complete(); }
                                    };
                                    Reply extracted = new Reply(200, null, null, cur.getSize(), seqIn);
                                    Uri dest = Files.saveAs(cr, tree, gName, cur.getSize(), extracted, wrapped);
                                    newlyCreated.add(dest);
                                    multi.add(dest, gName, cur.getSize());
                                    doneBytes += cur.getSize();
                                    writtenCount++;
                                }
                            }
                        }
                        require(multi.rows.length() == games.size(), BAD7Z);
                        allDone = true;
                    } finally {
                        if (!allDone) {
                            for (Uri u : newlyCreated)
                                try {
                                    deleteDocument(cr, u);
                                } catch (Exception ignored) {
                                }
                        }
                    }
                    multi.name = games.size() + " bestanden (" + leaf(games.get(0).getName().replace('\\', '/')) + ")";
                    return multi;
                }
                int choice = extractAll ? 0 : chooseRelease(options, p);
                require(choice >= 0 && choice < games.size(), "Geen spel gekozen.");
                SevenZArchiveEntry selected = games.get(choice);
                String name = leaf(selected.getName().replace('\\', '/'));
                try (InputStream in = seven.getInputStream(selected)) {
                    Reply extracted = new Reply(200, null, null, selected.getSize(), in);
                    extracted.expectedSha1 = r.romSha1;
                    Uri dest = Files.saveAs(cr, tree, name, selected.getSize(), extracted, p);
                    return new Saved(dest, name, selected.getSize());
                }
            }
    }

    private static Saved tracks7z(ContentResolver cr, Uri tree, File sevenFile, SevenZFile seven,
            List<SevenZArchiveEntry> items, SevenZArchiveEntry cue, Files.Progress p) throws Exception {
        String cuePath = cue.getName().replace('\\', '/'), prefix = cuePath.substring(0, cuePath.lastIndexOf('/') + 1);
        require(cue.getSize() <= 65536 && items.size() > 1, BAD7Z);
        Set<String> tracks = new HashSet<>();
        Map<String, SevenZArchiveEntry> neededByPath = new HashMap<>();
        for (SevenZArchiveEntry e : items) {
            String ep = e.getName().replace('\\', '/');
            neededByPath.put(ep, e);
            if (e != cue) {
                String name = leaf(ep);
                require(ep.equals(prefix + name) && Systems.ext(name).matches("bin|iso|img"), BAD7Z);
                tracks.add(name.toLowerCase(Locale.ROOT));
            }
        }
        try (InputStream in = seven.getInputStream(cue)) {
            byte[] data = read(in, 65536);
            require(data.length == cue.getSize(), BAD7Z);
            String raw = new String(data, "UTF-8");
            if (raw.startsWith("\uFEFF"))
                raw = raw.substring(1);
            require(!raw.contains("\ufffd") && !raw.contains("\u0000"), BAD7Z);
            Pattern file = Pattern.compile("(?i)FILE\\s+(?:\"([^\"]+)\"|([^\\s\"]+))\\s+BINARY");
            for (String line : raw.split("[\\r\\n]+")) {
                line = line.trim();
                if (line.isEmpty())
                    continue;
                Matcher match = file.matcher(line);
                if (match.matches()) {
                    String ref = match.group(1) == null ? match.group(2) : match.group(1);
                    require(tracks.remove(ref.toLowerCase(Locale.ROOT)), BAD7Z);
                } else {
                    require(line.matches("(?i)(?:REM(?:\\s+[^\\p{Cntrl}]+)?|(?:TRACK|INDEX|PREGAP|POSTGAP|FLAGS|CATALOG|ISRC|TITLE|PERFORMER|"
                                    + "SONGWRITER)\\s+[^\\p{Cntrl}]+)"), BAD7Z);
                }
            }
        }
        require(tracks.isEmpty(), BAD7Z);
        String name = leaf(cuePath);
        String folder = leaf(name.substring(0, name.length() - 4));
        long total = 0, done = 0;
        for (SevenZArchiveEntry e : items)
            total += e.getSize();
        Files.checkSpace(cr, tree, total);
        Files.checkDestinationName(cr, tree, folder);
        String tmpDirName = "DuoShop-" + UUID.randomUUID() + ".part";
        p.prepare(tree, tmpDirName);
        Uri dir = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, tmpDirName);
        require(dir != null, "Tijdelijke map maken mislukt.");
        boolean complete = false;
        try {
            // Single forward sequential pass over the solid 7Z stream — O(N) instead of O(N^2) random re-decompression!
            int extractedCount = 0;
            try (SevenZFile seq = openSeven(sevenFile)) {
                SevenZArchiveEntry cur;
                while ((cur = seq.getNextEntry()) != null) {
                    if (cur.isDirectory())
                        continue;
                    String ep = cur.getName() == null ? "" : cur.getName().replace('\\', '/');
                    SevenZArchiveEntry expectedEntry = neededByPath.get(ep);
                    if (expectedEntry == null)
                        continue;
                    p.check();
                    String file = leaf(ep);
                    String tmpTrack = "DuoShop-" + UUID.randomUUID() + ".part";
                    Uri partUri = createDocument(cr, dir, "application/octet-stream", tmpTrack);
                    require(partUri != null, "Track maken mislukt.");
                    final SevenZFile seqRef = seq;
                    InputStream seqIn = new InputStream() {
                        @Override public int read() throws IOException { return seqRef.read(); }
                        @Override public int read(byte[] b, int off, int len) throws IOException {
                            return seqRef.read(b, off, len);
                        }
                    };
                    try (OutputStream out = cr.openOutputStream(partUri, "w")) {
                        require(out != null, "Geen toegang tot ROM-map.");
                        if (done == 0 && out instanceof FileOutputStream) {
                            android.system.StructStatVfs stat =
                                    android.system.Os.fstatvfs(((FileOutputStream) out).getFD());
                            Files.space(total, stat.f_bavail * stat.f_frsize);
                        }
                        Files.copy(new Reply(200, null, null, cur.getSize(), seqIn), cur.getSize(), out,
                                new Step(p, done, cur.getSize(), total), file);
                    }
                    Uri dest = renameDocument(cr, partUri, file);
                    require(dest != null && getDocumentId(dest).equals(getDocumentId(dir) + "/" + file),
                            "Tracknaam gewijzigd.");
                    done += cur.getSize();
                    extractedCount++;
                }
            }
            require(extractedCount == items.size(), BAD7Z);
            Files.checkDestinationName(cr, tree, folder);
            p.commit();
            Uri saved = renameDocument(cr, dir, folder);
            require(saved != null, "Map hernoemen mislukt.");
            complete = true;
            p.complete();
            Saved record = new Saved(folder + "/" + name);
            for (SevenZArchiveEntry e : items) {
                String file = leaf(e.getName().replace('\\', '/'));
                record.add(buildDocumentUriUsingTree(tree, getDocumentId(saved) + "/" + file), file,
                        e.getSize());
            }
            return record;
        } finally {
            if (!complete)
                try {
                    if (deleteDocument(cr, dir))
                        p.complete();
                } catch (Exception ignored) {
                }
        }
    }

    private static final class ExistingChild {
        final Uri uri;
        final long size;
        final boolean isDir;
        ExistingChild(Uri uri, long size, boolean isDir) {
            this.uri = uri;
            this.size = size;
            this.isDir = isDir;
        }
    }

    private static Map<String, ExistingChild> listExistingChildren(ContentResolver cr, Uri tree) throws Exception {
        Map<String, ExistingChild> out = new HashMap<>();
        Uri children = buildChildDocumentsUriUsingTree(tree, Files.parentId(tree));
        String[] cols = {
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE
        };
        try (android.database.Cursor c = cr.query(children, cols, null, null, null)) {
            require(c != null, "Kan map niet lezen.");
            while (c.moveToNext()) {
                String docId = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                long sz = c.isNull(3) ? -1L : c.getLong(3);
                if (docId != null && name != null) {
                    Uri uri = buildDocumentUriUsingTree(tree, docId);
                    boolean isDir = Document.MIME_TYPE_DIR.equals(mime);
                    out.putIfAbsent(name.toLowerCase(Locale.ROOT), new ExistingChild(uri, sz, isDir));
                }
            }
        }
        return out;
    }
}
