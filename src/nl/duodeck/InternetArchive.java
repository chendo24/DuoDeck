package nl.duodeck;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;

/** Streaming reader for public Internet Archive metadata. No file content is read by this class. */
final class InternetArchive {
    static final String TYPE = RomSources.IA;
    static final String ID = TYPE + ":";
    static final String BASE = "https://archive.org";
    static final Map<String, List<String>> SETS = ArchiveSets.SYSTEMS;
    static final long CACHE_TTL = 6L * 60 * 60 * 1000;
    private static final Map<String, Snapshot> CACHE = new LinkedHashMap<>(64, .75f, true);
    // Keep at most a fraction of the normal app heap. Low-memory devices reuse the disk index.
    private static final int MAX_ROWS = (int) Math.max(14000L,
            Math.min(100000L, Runtime.getRuntime().maxMemory() / 2150L));
    private static int rowCount;
    private static final java.util.concurrent.Semaphore slots = new java.util.concurrent.Semaphore(2, true);
    private static final Object[] locks = new Object[97];
    static {
        Arrays.setAll(locks, i -> new Object());
    }
    static final class Snapshot {
        final long at;
        final List<IaFile> rows;
        final boolean live;
        Snapshot(List<IaFile> rows, long at, boolean live) {
            this.rows = Collections.unmodifiableList(rows);
            this.at = at;
            this.live = live;
        }
    }

    static void check(AtomicBoolean cancel) throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted() || cancel != null && cancel.get())
            throw new InterruptedIOException();
    }

    static boolean isApiHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return "archive.org".equals(h) || "www.archive.org".equals(h);
    }

    static boolean isDownloadHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return "archive.org".equals(h)
                || h.matches("(?:ia|dn)[a-z0-9-]{1,24}\\.(?:us|ca)\\.archive\\.org");
    }

    static boolean supported(String system) {
        return system != null && SETS.containsKey(system) && Systems.hasFolder(system);
    }

    static void trimCache() {
        synchronized (CACHE) {
            CACHE.clear();
            rowCount = 0;
        }
    }

    private static void forget(String id) {
        synchronized (CACHE) {
            Snapshot old = CACHE.remove(id);
            if (old != null)
                rowCount -= old.rows.size();
        }
        ArchiveCache.remove(id);
        SearchIndex.withdraw(id);
    }

    static final class IaFile {
        final String collectionId, name, title, md5, crc32, sha1;
        final long bytes;

        IaFile(String name, String title, long bytes, String md5, String crc32, String sha1) {
            this("", name, title, bytes, md5, crc32, sha1);
        }

        IaFile(String collectionId, String name, String title, long bytes, String md5, String crc32, String sha1) {
            this.collectionId = collectionId == null ? "" : collectionId;
            this.name = name;
            this.title = title;
            this.bytes = bytes;
            this.md5 = md5 == null ? "" : md5;
            this.crc32 = crc32 == null ? "" : crc32;
            this.sha1 = sha1 == null ? "" : sha1;
        }
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    static String leaf(String name) {
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        return slash < 0 ? name : name.substring(slash + 1);
    }

    /** Ignore restricted records rather than advertising a title the public adapter cannot obtain. */
    private static boolean restricted(JsonReader jr) throws IOException {
        if (jr.peek() == JsonToken.BOOLEAN)
            return jr.nextBoolean();
        if (jr.peek() == JsonToken.STRING || jr.peek() == JsonToken.NUMBER) {
            String value = jr.nextString().trim();
            return !value.isEmpty() && !"0".equals(value) && !"false".equalsIgnoreCase(value);
        }
        jr.skipValue();
        return true;
    }

    private static final java.util.regex.Pattern UNSAFE_ENTRY = java.util.regex.Pattern.compile(
            "[\\\\?#\\p{Cntrl}\\p{Cf}]|(?:^|/)\\.|//|%[0-9a-fA-F]{2}");

    /** Metadata may be redirected between archive.org and www only, never to an item or download. */
    static URI metadataHop(URI current, String target) throws Exception {
        URI next = Net.https(current.resolve(new URI(DirectDownloader.encodeRedirectLocation(target))).toString());
        Net.require(isApiHost(next.getHost()) && next.getRawQuery() == null
                        && current.getRawPath().equals(next.getRawPath()),
                "Onbekende omleiding bij de Internet Archive-catalogus.");
        return next;
    }

    private static boolean gate(String key) {
        return key.equals("private") || key.equals("is_dark") || key.equals("noindex")
                || key.equals("access-restricted-item") || key.equals("access-restricted");
    }

    private static final java.util.regex.Pattern PRIVATE = java.util.regex.Pattern.compile(
            "(?i)://|(?:^|[^a-z])(?:token|bearer|apikey|password|signature)\\s*[:=]|magnet:|"
            + "[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}|(?:gh[pousr]|github_pat)_[a-z0-9_]{16,}");
    private static final java.util.regex.Pattern EMAIL = java.util.regex.Pattern.compile("\\S+@\\S+\\.\\S+");
    private static final Set<String> FORMATS = new HashSet<>(Arrays.asList("zip", "7z", "gb", "gbc", "gba", "sg",
            "dim", "iso", "bin", "a52", "tap", "tzx", "z80", "sna", "chd", "nes", "rom", "3dsx", "vpk",
            "ngp", "ngpc", "pak"));
    static final int LIMIT = 30000;

    static IaFile record(String id, String path, long bytes, String md5, String crc, String sha) {
        if (path.isEmpty() || path.length() > 512 || UNSAFE_ENTRY.matcher(path).find()
                || path.startsWith("_") || path.startsWith("/") || path.contains("..")
                || path.contains("__ia_thumb") || path.startsWith("history/") || PRIVATE.matcher(path).find()
                || path.indexOf('@') >= 0 && EMAIL.matcher(path).find()
                || bytes < 0 || bytes > DirectDownloader.MAX_DIRECT_BYTES)
            return null;
        String leaf = leaf(path);
        String ext = extension(leaf);
        if (ext.isEmpty() || (ArchiveSets.ITEMS.contains(id) ? !FORMATS.contains(ext) : !Files.supported(leaf)))
            return null;
        String raw = RomText.unescape(leaf.substring(0, leaf.lastIndexOf('.'))).trim();
        if (raw.isEmpty() || ArchiveSets.supportFile(raw.toLowerCase(Locale.ROOT)))
            return null;
        return new IaFile(id, path, raw, bytes, validHash(md5, 32), validHash(crc, 8), validHash(sha, 40));
    }

    private static String validHash(String s, int n) {
        if (s.length() != n)
            return "";
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'A' && c <= 'F' || c >= 'a' && c <= 'f'))
                return "";
        }
        return s;
    }

    /** Fetch the whole metadata object so flags on the item (including after files) are enforced too. */
    static List<IaFile> parseStream(InputStream in, String collectionId, boolean live) throws Exception {
        List<IaFile> out = new ArrayList<>();
        try (JsonReader jr = new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            if (jr.peek() != JsonToken.BEGIN_OBJECT)
                throw new Net.Problem("Internet Archive gaf onverwachte catalogusdata terug.");
            jr.beginObject();
            boolean sawArray = false, restrictedItem = false, identified = false, typed = false;
            long declared = -1;
            int count = 0;
            while (jr.hasNext()) {
                String key = jr.nextName();
                if (gate(key)) {
                    restrictedItem |= restricted(jr);
                } else if (key.equals("metadata") && jr.peek() == JsonToken.BEGIN_OBJECT) {
                    jr.beginObject();
                    while (jr.hasNext()) {
                        String field = jr.nextName();
                        if (gate(field))
                            restrictedItem |= restricted(jr);
                        else if ("identifier".equals(field)) {
                            Net.require(!identified && collectionId.equals(jr.nextString()), "Onjuiste Internet Archive-collectie.");
                            identified = true;
                        } else if ("mediatype".equals(field) && ArchiveSets.ITEMS.contains(collectionId)) {
                            Net.require(!typed && ArchiveSets.validType(collectionId, jr.nextString()), "Onverwacht collectietype.");
                            typed = true;
                        } else
                            jr.skipValue();
                    }
                    jr.endObject();
                } else if ("files_count".equals(key) && jr.peek() != JsonToken.NULL)
                    declared = jr.nextLong();
                else if (("files".equals(key) || !live && "result".equals(key)) && jr.peek() == JsonToken.BEGIN_ARRAY) {
                    Net.require(!sawArray, "Dubbele bestandslijst.");
                    sawArray = true;
                    jr.beginArray();
                    AtomicBoolean cancel = Net.currentCancel();
                    while (jr.hasNext()) {
                        check(cancel);
                        count++;
                        if (jr.peek() != JsonToken.BEGIN_OBJECT) {
                            jr.skipValue();
                            continue;
                        }
                        String name = "", source = "", md5 = "", crc32 = "", sha1 = "", sizeStr = "";
                        boolean hidden = false;
                        jr.beginObject();
                        while (jr.hasNext()) {
                            String fk = jr.nextName();
                            if (gate(fk)) {
                                hidden |= restricted(jr);
                                continue;
                            }
                            if (jr.peek() != JsonToken.STRING && jr.peek() != JsonToken.NUMBER) {
                                if ("name".equals(fk) || "source".equals(fk) || "size".equals(fk))
                                    hidden = true;
                                jr.skipValue();
                                continue;
                            }
                            switch (fk) {
                                case "name": hidden |= !name.isEmpty(); name = jr.nextString(); break;
                                case "source": source = jr.nextString(); hidden |= !"original".equalsIgnoreCase(source); break;
                                case "md5": md5 = jr.nextString(); break;
                                case "crc32": crc32 = jr.nextString(); break;
                                case "sha1": sha1 = jr.nextString(); break;
                                case "size": sizeStr = jr.nextString(); break;
                                default: jr.skipValue(); break;
                            }
                        }
                        jr.endObject();
                        if (hidden || live && (source.isEmpty() || sizeStr.isEmpty()))
                            continue;
                        long bytes = 0;
                        if (!sizeStr.isEmpty()) {
                            try {
                                bytes = Long.parseLong(sizeStr);
                            } catch (NumberFormatException e) {
                                continue;
                            }
                            if (bytes <= 0)
                                continue;
                        }
                        IaFile row = record(collectionId, name, bytes, md5, crc32, sha1);
                        if (row != null) {
                            Net.require(out.size() < LIMIT, "Internet Archive-collectie is te groot.");
                            out.add(row);
                        }
                    }
                    jr.endArray();
                } else {
                    jr.skipValue();
                }
            }
            jr.endObject();
            if (restrictedItem || out.isEmpty()) {
                if (live)
                    forget(collectionId);
                throw new Net.Problem(restrictedItem ? "Toegang tot deze Internet Archive-collectie is beperkt."
                        : "Internet Archive-collectie bevat geen geldige spellen.");
            }
            Net.require(sawArray && (!live || identified && (typed || !ArchiveSets.ITEMS.contains(collectionId)))
                    && (declared < 0 || declared == count)
                    && jr.peek() == JsonToken.END_DOCUMENT, "Onvolledige Internet Archive-collectie.");
        }
        return out;
    }

    private static List<IaFile> fetchFilesStream(Net net, String collectionId,
            AtomicBoolean cancelFlag) throws Exception {
        AtomicBoolean effCancel = cancelFlag != null ? cancelFlag : Net.currentCancel();
        if (Thread.currentThread().isInterrupted() || (effCancel != null && effCancel.get()))
            throw new InterruptedIOException();
        String url = BASE + "/metadata/" + RomText.enc(collectionId);
        URI uri = Net.https(url);
        if (net != null && net.transport != Net.HTTPS) {
            try (Net.Reply r = net.transport.send(uri, null, null, null)) {
                Net.require(r.status == 200, "Internet Archive is niet bereikbaar (HTTP " + r.status + ").");
                Web.validateBody(r.status, r.type, false, r.cfMitigated);
                return parseStream(r.in, collectionId, false);
            }
        }
        for (int hop = 0; hop <= 3; hop++) {
            if (Thread.currentThread().isInterrupted() || (effCancel != null && effCancel.get()))
                throw new InterruptedIOException();
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            Net.require(isApiHost(host), "Onbekend Internet Archive-adres.");
            Net.checkHostCooldown(host);
            for (InetAddress addr : InetAddress.getAllByName(host))
                Net.require(Net.isPublicAddress(addr), "Lokale serveradressen worden niet ondersteund.");
            HttpsURLConnection c = (HttpsURLConnection) uri.toURL().openConnection();
            Net.registerConnection(c, effCancel);
            try {
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                c.setConnectTimeout(12000);
                c.setReadTimeout(18000);
                c.setRequestProperty("User-Agent", Net.USER_AGENT);
                c.setRequestProperty("Accept", "application/json");
                c.setRequestProperty("Accept-Encoding", "gzip");
                int status = c.getResponseCode();
                String ra = c.getHeaderField("Retry-After");
                String cf = c.getHeaderField("Cf-Mitigated");
                Net.recordHostCooldown(host, status, ra, cf);
                String loc = c.getHeaderField("Location");
                if ((status == 301 || status == 302 || status == 303 || status == 307 || status == 308) && loc != null) {
                    uri = metadataHop(uri, loc);
                    continue;
                }
                if (status != 200) {
                    if (status == 401 || status == 403 || status == 404 || status == 410 || status == 451)
                        forget(collectionId);
                    InputStream err = c.getErrorStream();
                    if (err != null) {
                        try { err.close(); } catch (Exception ignored) {}
                    }
                    throw new Net.Problem("Internet Archive is niet bereikbaar (HTTP " + status + ").");
                }
                Web.validateBody(status, c.getContentType(), false, cf);
                InputStream raw = c.getInputStream();
                if ("gzip".equalsIgnoreCase(c.getContentEncoding())) {
                    PushbackInputStream pb = new PushbackInputStream(raw, 2);
                    byte[] sig = new byte[2];
                    int n = 0, rd;
                    while (n < 2 && (rd = pb.read(sig, n, 2 - n)) > 0)
                        n += rd;
                    if (n > 0)
                        pb.unread(sig, 0, n);
                    raw = (n == 2 && (sig[0] & 0xff) == 0x1f && (sig[1] & 0xff) == 0x8b)
                            ? new GZIPInputStream(pb) : pb;
                }
                final long maxStreamBytes = 48L * Net.MB;
                try (InputStream in = new FilterInputStream(raw) {
                    private long readTotal;
                    @Override
                    public int read() throws IOException {
                        int b = super.read();
                        if (b >= 0 && ++readTotal > maxStreamBytes)
                            throw new IOException("Internet Archive-catalogus te groot.");
                        return b;
                    }
                    @Override
                    public int read(byte[] b, int off, int len) throws IOException {
                        int n = super.read(b, off, len);
                        if (n > 0 && (readTotal += n) > maxStreamBytes)
                            throw new IOException("Internet Archive-catalogus te groot.");
                        return n;
                    }
                }) {
                    return parseStream(in, collectionId, true);
                }
            } finally {
                Net.unregisterConnection(c);
                c.disconnect();
            }
        }
        throw new Net.Problem("Te veel omleidingen bij Internet Archive.");
    }

    private static Snapshot memory(Net net, String id) {
        if (net.fresh)
            return null;
        synchronized (CACHE) {
            Snapshot s = CACHE.get(id);
            if (s != null && s.live == (net.transport == Net.HTTPS) && valid(s.at))
                return s;
            return null;
        }
    }

    static boolean valid(long at) {
        long age = System.currentTimeMillis() - at;
        return at > 0 && age >= 0 && age < CACHE_TTL;
    }

    /** Single-flight reads with a shared two-connection budget across searches, retries and diagnostics. */
    static List<IaFile> fetchCollectionFiles(Net net, String id, AtomicBoolean flag) throws Exception {
        Net.require(id != null && id.matches("[A-Za-z0-9._-]{2,120}") && !id.contains(".."),
                "Ongeldige Archive.org-collectie.");
        AtomicBoolean cancel = flag == null ? Net.currentCancel() : flag;
        check(cancel);
        Net.require(!net.localOnly, "Geen netwerkverbinding. Je kunt je offline lijst gebruiken.");
        Snapshot hit = memory(net, id);
        if (hit != null)
            return hit.rows;
        synchronized (locks[Math.floorMod(id.hashCode(), locks.length)]) {
            check(cancel);
            hit = memory(net, id);
            if (hit != null)
                return hit.rows;
            boolean live = net.transport == Net.HTTPS;
            boolean cacheable = live && ArchiveSets.ITEMS.contains(id);
            if (!net.fresh && cacheable)
                hit = ArchiveCache.read(id, cancel);
            if (hit == null) {
                try {
                    while (!slots.tryAcquire(150, java.util.concurrent.TimeUnit.MILLISECONDS))
                        check(cancel);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException();
                }
                try {
                    check(cancel);
                    List<IaFile> files = fetchFilesStream(net, id, cancel);
                    check(cancel);
                    hit = new Snapshot(files, System.currentTimeMillis(), live);
                } finally {
                    slots.release();
                }
                if (cacheable && (net.index == null || net.index.enabled(TYPE)))
                    ArchiveCache.write(id, hit);
            }
            check(cancel);
            if (cacheable && net.index != null)
                net.index.archive.put(id, hit, cancel);
            check(cancel);
            synchronized (CACHE) {
                Snapshot prior = CACHE.put(id, hit);
                rowCount += hit.rows.size() - (prior == null ? 0 : prior.rows.size());
                Iterator<Snapshot> oldest = CACHE.values().iterator();
                while ((CACHE.size() > ArchiveSets.ITEMS.size() + 8 || rowCount > MAX_ROWS) && oldest.hasNext()) {
                    rowCount -= oldest.next().rows.size();
                    oldest.remove();
                }
            }
            return hit.rows;
        }
    }

    static RomSources.Offer offer(IaFile f, String code, String type) {
        String url = BASE + "/download/" + RomText.enc(f.collectionId) + "/" + RomText.encodePath(f.name);
        String cleanTitle = display(f.title);
        String region = Guide.parseRegion(f.title);
        String cover = Guide.all.containsKey(code) ? Guide.all.get(code).thumbnail(f.title) : "";
        String desc = Systems.label(code) + (region.equals("—") ? "" : " · " + region);
        String safeFile = RomText.sanitizeFileName(leaf(f.name));
        return new RomSources.Offer(type, cleanTitle, code, f.collectionId + "/" + f.name, url, f.bytes,
                safeFile.isEmpty() ? leaf(f.name) : safeFile, cover, region, "", desc, f.crc32, f.md5, f.sha1,
                f.title, Guide.parseLanguage(f.title), Guide.parseVersion(f.title), "");
    }

    // Some computer catalogues use adjacent TOSEC tags such as (1992)(Author)[a] after the name.
    private static final java.util.regex.Pattern TAGS = java.util.regex.Pattern.compile(
            " (?:\\([^()]*\\)|\\[[^\\[\\]]*\\])(?:\\s*(?:\\([^()]*\\)|\\[[^\\[\\]]*\\]))*+$");
    static String display(String title) {
        if (title.indexOf('[') < 0)
            return Guide.title(title);
        String t = TAGS.matcher(title).replaceFirst("").trim();
        return t.isEmpty() ? title : t;
    }

    static List<RomSources.Offer> search(Net net, String q, String scope) throws Exception {
        return search(net, q, scope, 1);
    }

    static List<RomSources.Offer> search(Net net, String q, String scope, int page) throws Exception {
        String code = scope == null || scope.isEmpty() ? "NES" : Systems.canonical(scope);
        if (page < 1 || page > 10000 || !supported(code))
            return Collections.emptyList();
        return ArchiveShelf.offers(net, code, q, page);
    }
}
