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
import org.json.*;

/** One TorBox object in, one game out. Members never become paths on the host. */
final class Archives {
    static final long LIMIT = 4L * 1024 * MB - 1, TOTAL = 8L * 1024 * MB;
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
    // ZipFile does not expose Unix type bits. Refuse non-regular entries, encryption,
    // ambiguous central directories, multi-volume and ZIP64 archives before opening.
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
            require(number(in) == 0, BAD);
            int count = word(in);
            require(count == word(in) && count > 0 && count <= 256,
                    "Te veel bestanden of ongeldig ZIP-archief.");
            long size = number(in), start = number(in);
            require(start + size == eocd && size <= 2 * MB, BAD);
            in.seek(start);
            Set<Long> offsets = new HashSet<>();
            for (int i = 0; i < count; i++) {
                long at = in.getFilePointer();
                require(number(in) == 0x02014b50L, BAD);
                in.seek(at + 8);
                int flags = word(in), method = word(in);
                require((flags & 0x2041) == 0 && (method == 0 || method == 8), BAD);
                in.seek(at + 28);
                int name = word(in), extra = word(in), comment = word(in);
                require(name >= 1 && name <= 480 && word(in) == 0, BAD);
                in.seek(at + 38);
                long attrs = number(in), offset = number(in);
                long type = (attrs >> 16) & 0170000;
                require((type == 0 || type == 0100000 || type == 0040000) && (attrs & 0x400) == 0
                                && offset < start && offsets.add(offset),
                        BAD);
                byte[] central = new byte[name], local = new byte[name];
                in.readFully(central);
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
            require(in.getFilePointer() == eocd, BAD);
            return count;
        }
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
    static List<ZipEntry> inspect(ZipFile zip, int count, boolean keep) throws Exception {
        require(zip.size() == count, BAD);
        List<ZipEntry> items = new ArrayList<>();
        Set<String> names = new HashSet<>();
        long total = 0;
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
            ZipEntry e = it.nextElement();
            String path = e.getName();
            if (e.isDirectory()) {
                leaf(path.substring(0, path.length() - 1));
                require(e.getSize() == 0, BAD);
                continue;
            }
            String name = leaf(path), ext = Systems.ext(name);
            require(names.add(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC)
                                    .toLowerCase(Locale.ROOT)),
                    BAD);
            long n = e.getSize(), z = e.getCompressedSize();
            require(n >= 0 && z >= 0 && n <= LIMIT && (total += n) <= TOTAL
                            && n <= Math.max(1024 * 1024, z * 220),
                    "ZIP te groot of verdachte compressie.");
            require(!ext.matches("zip|7z|rar|tar|gz|apk|jar|exe|dll|so|msi|lnk|sh|ps1|bat|cmd|js|html?|vbs|"
                            + "scr|com|m3u8?|gdi|ccd|mds|chm|dex|xml"),
                    BAD);
            if (ext.matches("txt|nfo|md|pdf|png|jpe?g") || name.equalsIgnoreCase("LICENSE"))
                continue;
            require(n > 0 && (keep || Files.supported(name) || ext.equals("cue")), BAD);
            items.add(e);
        }
        require(items.size() > 0 && (keep || items.size() <= 64), "Geen losse spellen of te veel bestanden.");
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
                String name = leaf(e.getName());
                require(e.getName().equals(prefix + name) && Systems.ext(name).matches("bin|iso|img"), BAD);
                tracks.add(name);
            }
        try (CheckedInputStream in = new CheckedInputStream(zip.getInputStream(cue), new CRC32())) {
            byte[] data = read(in, 65536);
            crc(cue, in);
            require(data.length == cue.getSize(), BAD);
            String raw = new String(data, "UTF-8");
            require(!raw.contains("\ufffd") && !raw.contains("\u0000"), BAD);
            Pattern file = Pattern.compile("(?i)FILE\\s+(?:\"([^\"]+)\"|([^\\s\"]+))\\s+BINARY");
            for (String line : raw.split("[\\r\\n]+")) {
                line = line.trim();
                if (line.isEmpty())
                    continue;
                Matcher match = file.matcher(line);
                if (match.matches())
                    require(tracks.remove(match.group(1) == null ? match.group(2) : match.group(1)), BAD);
                else
                    require(line.matches("(?i)(TRACK|INDEX|PREGAP|POSTGAP|FLAGS|CATALOG|ISRC|TITLE|PERFORMER|"
                                    + "SONGWRITER|REM)\\s+[^\\p{Cntrl}]+"),
                            BAD);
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
        public void update(int pct) throws Exception {
            parent.update((int) ((100 * base + n * pct) / total));
        }
    }
    static Saved tracks(ContentResolver cr, Uri tree, ZipFile zip, List<ZipEntry> items, ZipEntry cue,
            Files.Progress p) throws Exception {
        cue(zip, cue, items);
        String name = leaf(cue.getName());
        String folder = leaf(name.substring(0, name.length() - 4));
        long total = items.stream().mapToLong(ZipEntry::getSize).sum(), done = 0;
        Files.checkSpace(cr, tree, total);
        Files.checkDestinationName(cr, tree, folder);
        String tmp = "DuoDeck-" + UUID.randomUUID() + ".part";
        p.prepare(tree, tmp);
        Uri dir = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, tmp);
        require(dir != null, "Tijdelijke map maken mislukt.");
        boolean complete = false;
        try {
            for (ZipEntry e : items) {
                p.check();
                String file = leaf(e.getName());
                Uri dest = createDocument(cr, dir, "application/octet-stream", file);
                require(dest != null && getDocumentId(dest).equals(getDocumentId(dir) + "/" + file),
                        "Tracknaam gewijzigd.");
                try (OutputStream out = cr.openOutputStream(dest, "w");
                        CheckedInputStream in = new CheckedInputStream(zip.getInputStream(e), new CRC32())) {
                    require(out != null, "Geen toegang tot ROM-map.");
                    Files.copy(new Reply(200, null, null, e.getSize(), in), e.getSize(), out,
                            new Step(p, done, e.getSize(), total), file);
                    crc(e, in);
                }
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
        require(f.size <= LIMIT, "ZIP groter dan 4 GiB. Kies een los bestand.");
        File dir = new File(app.getCacheDir(), "zip");
        dir.mkdirs();
        Files.space(f.size, dir.getUsableSpace());
        File tmp = File.createTempFile("box-", ".part", dir);
        ContentResolver cr = app.getContentResolver();
        try {
            p.phase("Downloaden");
            try (OutputStream out = new FileOutputStream(tmp)) {
                Files.copy(r, f.size, out, p, f.name);
            }
            p.check();
            p.phase("ZIP controleren");
            int count = directory(tmp);
            try (ZipFile zip = new ZipFile(tmp)) {
                List<ZipEntry> items = inspect(zip, count, keep);
                ZipEntry cue = null;
                for (ZipEntry e : items)
                    if (Systems.ext(e.getName()).equals("cue")) {
                        require(cue == null, "Meer dan één disc. Kies een losse disc.");
                        cue = e;
                    }
                if (keep) {
                    if (cue != null)
                        cue(zip, cue, items);
                    byte[] buf = new byte[65536];
                    for (ZipEntry e : items)
                        try (CheckedInputStream in =
                                        new CheckedInputStream(zip.getInputStream(e), new CRC32())) {
                            int n;
                            long bytes = 0;
                            while ((n = in.read(buf)) >= 0) {
                                p.check();
                                require((bytes += n) <= e.getSize(), BAD);
                            }
                            crc(e, in);
                            require(bytes == e.getSize(), BAD);
                        }
                    p.phase("ZIP bewaren");
                    try (InputStream in = new FileInputStream(tmp)) {
                        return new Saved(Files.save(cr, tree, f, new Reply(200, null, null, f.size, in), p),
                                f.name, f.size);
                    }
                }
                p.phase("Uitpakken");
                if (cue != null) {
                    require(Systems.fits(system, cue.getName()),
                            "Deze disc past niet bij het gekozen systeem.");
                    return tracks(cr, tree, zip, items, cue, p);
                }
                List<String> options = new ArrayList<>();
                List<ZipEntry> games = new ArrayList<>();
                for (ZipEntry e : items)
                    if (Systems.fits(system, e.getName())) {
                        games.add(e);
                        options.add(leaf(e.getName()) + "\n" + system + Main.size(e.getSize()) + "   ·   "
                                + Systems.path(Transfer.prefs(app), system));
                    }
                require(!games.isEmpty(), "Geen spel voor " + system + " in deze ZIP.");
                int choice = games.size() == 1 ? 0 : p.choose(options);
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
            tmp.delete();
        }
    }

    static final String BAD7Z = "7Z beschadigd of onveilig. Niets uitgepakt.";

    /**
     * Full native 7-Zip (.7z) extractor supporting LZMA, LZMA2, Deflate, Copy, BZIP2, BCJ/ARM/x86
     * filters, solid archives, and multi-file CUE/BIN disc sets with strict safety validation.
     */
    static Saved unpack7z(Context app, Uri tree, Box.Item f, Reply r, Files.Progress p, String system,
            boolean keep) throws Exception {
        require(f.size <= TOTAL, "7Z groter dan 8 GiB. Kies een los bestand.");
        File dir = new File(app.getCacheDir(), "zip");
        dir.mkdirs();
        Files.space(f.size, dir.getUsableSpace());
        File tmp = File.createTempFile("box7z-", ".part", dir);
        ContentResolver cr = app.getContentResolver();
        try {
            p.phase("Downloaden");
            try (OutputStream out = new FileOutputStream(tmp)) {
                Files.copy(r, f.size, out, p, f.name);
            }
            p.check();
            p.phase("7Z controleren");
            try (SevenZFile seven = SevenZFile.builder().setFile(tmp).get()) {
                List<SevenZArchiveEntry> items = new ArrayList<>();
                Set<String> names = new HashSet<>();
                long total = 0;
                int count = 0;
                for (SevenZArchiveEntry e : seven.getEntries()) {
                    p.check();
                    require(++count <= 256, "Te veel bestanden of ongeldig 7Z-archief.");
                    String path = e.getName();
                    require(path != null && !path.isEmpty(), BAD7Z);
                    if (e.isDirectory()) {
                        leaf(path.endsWith("/") ? path.substring(0, path.length() - 1) : path);
                        continue;
                    }
                    String name = leaf(path), ext = Systems.ext(name);
                    require(names.add(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC)
                                    .toLowerCase(Locale.ROOT)), BAD7Z);
                    long n = e.getSize();
                    require(n >= 0 && n <= TOTAL && (total += n) <= TOTAL,
                            "7Z te groot of ongeldige bestandsgrootte.");
                    require(!ext.matches("zip|7z|rar|tar|gz|apk|jar|exe|dll|so|msi|lnk|sh|ps1|bat|cmd|js|html?|vbs|"
                            + "scr|com|m3u8?|gdi|ccd|mds|chm|dex|xml"), BAD7Z);
                    if (ext.matches("txt|nfo|md|pdf|png|jpe?g") || name.equalsIgnoreCase("LICENSE"))
                        continue;
                    require(n > 0 && (keep || Files.supported(name) || ext.equals("cue")), BAD7Z);
                    items.add(e);
                }
                require(!items.isEmpty() && (keep || items.size() <= 64),
                        "Geen losse spellen of te veel bestanden in 7Z.");
                SevenZArchiveEntry cue = null;
                for (SevenZArchiveEntry e : items)
                    if (Systems.ext(e.getName()).equals("cue")) {
                        require(cue == null, "Meer dan één disc. Kies een losse disc.");
                        cue = e;
                    }
                if (keep) {
                    p.phase("7Z bewaren");
                    try (InputStream in = new FileInputStream(tmp)) {
                        return new Saved(Files.save(cr, tree, f, new Reply(200, null, null, f.size, in), p),
                                f.name, f.size);
                    }
                }
                p.phase("Uitpakken");
                if (cue != null) {
                    require(Systems.fits(system, cue.getName()),
                            "Deze disc past niet bij het gekozen systeem.");
                    return tracks7z(cr, tree, seven, items, cue, p);
                }
                List<String> options = new ArrayList<>();
                List<SevenZArchiveEntry> games = new ArrayList<>();
                for (SevenZArchiveEntry e : items)
                    if (Systems.fits(system, e.getName())) {
                        games.add(e);
                        options.add(leaf(e.getName()) + "\n" + system + Main.size(e.getSize()) + "   ·   "
                                + Systems.path(Transfer.prefs(app), system));
                    }
                require(!games.isEmpty(), "Geen spel voor " + system + " in deze 7Z.");
                int choice = games.size() == 1 ? 0 : p.choose(options);
                require(choice >= 0 && choice < games.size(), "Geen spel gekozen.");
                SevenZArchiveEntry selected = games.get(choice);
                String name = leaf(selected.getName());
                try (InputStream in = seven.getInputStream(selected)) {
                    Reply extracted = new Reply(200, null, null, selected.getSize(), in);
                    extracted.expectedSha1 = r.romSha1;
                    Uri dest = Files.saveAs(cr, tree, name, selected.getSize(), extracted, p);
                    return new Saved(dest, name, selected.getSize());
                }
            }
        } catch (EOFException e) {
            throw new Problem(BAD7Z);
        } finally {
            tmp.delete();
        }
    }

    private static Saved tracks7z(ContentResolver cr, Uri tree, SevenZFile seven,
            List<SevenZArchiveEntry> items, SevenZArchiveEntry cue, Files.Progress p) throws Exception {
        String cuePath = cue.getName(), prefix = cuePath.substring(0, cuePath.lastIndexOf('/') + 1);
        require(cue.getSize() <= 65536 && items.size() > 1, BAD7Z);
        Set<String> tracks = new HashSet<>();
        for (SevenZArchiveEntry e : items)
            if (e != cue) {
                String name = leaf(e.getName());
                require(e.getName().equals(prefix + name) && Systems.ext(name).matches("bin|iso|img"), BAD7Z);
                tracks.add(name);
            }
        try (InputStream in = seven.getInputStream(cue)) {
            byte[] data = read(in, 65536);
            require(data.length == cue.getSize(), BAD7Z);
            String raw = new String(data, "UTF-8");
            require(!raw.contains("\ufffd") && !raw.contains("\u0000"), BAD7Z);
            Pattern file = Pattern.compile("(?i)FILE\\s+(?:\"([^\"]+)\"|([^\\s\"]+))\\s+BINARY");
            for (String line : raw.split("[\\r\\n]+")) {
                line = line.trim();
                if (line.isEmpty())
                    continue;
                Matcher match = file.matcher(line);
                if (match.matches())
                    require(tracks.remove(match.group(1) == null ? match.group(2) : match.group(1)), BAD7Z);
                else
                    require(line.matches("(?i)(TRACK|INDEX|PREGAP|POSTGAP|FLAGS|CATALOG|ISRC|TITLE|PERFORMER|"
                                    + "SONGWRITER|REM)\\s+[^\\p{Cntrl}]+"), BAD7Z);
            }
        }
        require(tracks.isEmpty(), BAD7Z);
        String name = leaf(cue.getName());
        String folder = leaf(name.substring(0, name.length() - 4));
        long total = 0, done = 0;
        for (SevenZArchiveEntry e : items)
            total += e.getSize();
        Files.checkSpace(cr, tree, total);
        Files.checkDestinationName(cr, tree, folder);
        String tmpDirName = "DuoDeck-" + UUID.randomUUID() + ".part";
        p.prepare(tree, tmpDirName);
        Uri dir = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, tmpDirName);
        require(dir != null, "Tijdelijke map maken mislukt.");
        boolean complete = false;
        try {
            for (SevenZArchiveEntry e : items) {
                p.check();
                String file = leaf(e.getName());
                Uri dest = createDocument(cr, dir, "application/octet-stream", file);
                require(dest != null && getDocumentId(dest).equals(getDocumentId(dir) + "/" + file),
                        "Tracknaam gewijzigd.");
                try (OutputStream out = cr.openOutputStream(dest, "w");
                        InputStream in = seven.getInputStream(e)) {
                    require(out != null, "Geen toegang tot ROM-map.");
                    Files.copy(new Reply(200, null, null, e.getSize(), in), e.getSize(), out,
                            new Step(p, done, e.getSize(), total), file);
                }
                done += e.getSize();
            }
            Files.checkDestinationName(cr, tree, folder);
            p.commit();
            Uri saved = renameDocument(cr, dir, folder);
            require(saved != null, "Map hernoemen mislukt.");
            complete = true;
            p.complete();
            Saved record = new Saved(folder + "/" + name);
            for (SevenZArchiveEntry e : items) {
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
}
