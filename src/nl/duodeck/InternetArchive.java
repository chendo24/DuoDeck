package nl.duodeck;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;

/**
 * Internet Archive open No-Intro per-title collections as a no-account fallback,
 * plus reusable streaming collection reader for user-added Archive.org sources.
 * Streams /metadata/<id>/files via JsonReader (low memory, no 8 MiB DOM spike),
 * supports ordered backup collection IDs, coalesces concurrent fetches, bounds cache to 4 sets,
 * filters [BIOS] on all sets, and populates clean No-Intro titles, regions, languages and Libretro boxart.
 */
final class InternetArchive {
    static final String TYPE = RomSources.IA;
    static final String ID = TYPE + ":";
    static final String BASE = "https://archive.org";
    private static final int MAX_CACHED_SETS = 4;

    static final class IaSet {
        final String id;
        final List<String> ids;
        final Set<String> extensions;

        IaSet(String id, String... extensions) {
            this(Collections.singletonList(id), extensions);
        }

        IaSet(List<String> ids, String... extensions) {
            this.ids = Collections.unmodifiableList(new ArrayList<>(ids));
            this.id = this.ids.isEmpty() ? "" : this.ids.get(0);
            this.extensions = extensions == null || extensions.length == 0
                    ? Collections.emptySet()
                    : Collections.unmodifiableSet(new HashSet<>(Arrays.asList(extensions)));
        }
    }

    static final Map<String, IaSet> SETS = new LinkedHashMap<>();
    static final Map<String, List<IaFile>> CACHE = new LinkedHashMap<String, List<IaFile>>(8, .75f, true) {
        private static final long serialVersionUID = 1;
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<IaFile>> eldest) {
            if (size() > MAX_CACHED_SETS) {
                CACHED_AT.remove(eldest.getKey());
                return true;
            }
            return false;
        }
    };
    static final long CACHE_TTL = 6L * 60 * 60 * 1000;
    static final Map<String, Long> CACHED_AT = new HashMap<>();
    private static final ConcurrentHashMap<String, Object> SET_LOCKS = new ConcurrentHashMap<>();

    private static void map(String system, String id, String... extensions) {
        SETS.put(system, new IaSet(id, extensions));
    }

    private static void map(String system, List<String> ids, String... extensions) {
        SETS.put(system, new IaSet(ids, extensions));
    }

    static {
        map("NES", Arrays.asList("No-Intro_NES", "nointro.nes"), "zip", "7z");
        map("SNES", Arrays.asList("nointro-snes", "nointro.snes"), "zip", "7z");
        map("N64", Arrays.asList("No-Intro_N64_Collection", "nointro.n64"), "zip", "7z");
        map("DS", Arrays.asList("No-Intro_DS_Collection", "nointro.nds"), "zip", "7z");
        map("GBA", Arrays.asList("ef_gba_no-intro_2024-02-21", "nointro.gba"), "zip", "7z");
        map("VB", "NoIntroNintendo", "zip");
        map("GB", Arrays.asList("No-Intro_GB", "nointro.gb"), "7z", "zip");
        map("GBC", Arrays.asList("No-Intro_GBC", "nointro.gbc"), "7z", "zip");
        map("MD", "nointro.md", "7z");
        map("GG", "nointro.gg", "7z");
        map("SMS", "nointro.ms-mkiii", "7z");
        map("PCE", "nointro.tg-16", "7z");
        map("SuperGrafx", "nointro.sg", "7z");
        map("32X", "nointro.32x", "7z");
        map("A2600", "nointro.atari-2600", "7z");
        map("A7800", "nointro.atari-7800", "7z");
        map("WS", "nointro.ws", "7z");
        map("WSC", "nointro.wsc", "7z");
        map("C64", "nointro.c64", "7z");
        map("Amiga", "nointro.ca", "7z");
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
            CACHED_AT.clear();
        }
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

    private static String leaf(String name) {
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

    private static List<IaFile> parseStream(InputStream in, String collectionId, Set<String> allowedExts) throws Exception {
        List<IaFile> out = new ArrayList<>();
        try (JsonReader jr = new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            if (jr.peek() != JsonToken.BEGIN_OBJECT)
                throw new Net.Problem("Internet Archive gaf onverwachte catalogusdata terug.");
            jr.beginObject();
            boolean sawArray = false;
            while (jr.hasNext()) {
                String key = jr.nextName();
                if (("files".equals(key) || "result".equals(key)) && jr.peek() == JsonToken.BEGIN_ARRAY) {
                    sawArray = true;
                    jr.beginArray();
                    AtomicBoolean cancel = Net.currentCancel();
                    while (jr.hasNext()) {
                        if (Thread.currentThread().isInterrupted() || (cancel != null && cancel.get()))
                            throw new InterruptedIOException();
                        if (jr.peek() != JsonToken.BEGIN_OBJECT) {
                            jr.skipValue();
                            continue;
                        }
                        String name = "", source = "", md5 = "", crc32 = "", sha1 = "", sizeStr = "";
                        boolean hidden = false;
                        jr.beginObject();
                        while (jr.hasNext()) {
                            String fk = jr.nextName();
                            if (jr.peek() == JsonToken.NULL) {
                                jr.nextNull();
                                continue;
                            }
                            if ("private".equals(fk) || "access-restricted-item".equals(fk)) {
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
                                case "name": name = jr.nextString(); break;
                                case "source": source = jr.nextString(); break;
                                case "md5": md5 = jr.nextString(); break;
                                case "crc32": crc32 = jr.nextString(); break;
                                case "sha1": sha1 = jr.nextString(); break;
                                case "size": sizeStr = jr.nextString(); break;
                                default: jr.skipValue(); break;
                            }
                        }
                        jr.endObject();
                        if (hidden || name.isEmpty() || name.length() > 512 || UNSAFE_ENTRY.matcher(name).find()
                                || name.startsWith("_") || name.startsWith("/")
                                || name.contains("..") || name.contains("__ia_thumb")
                                || name.startsWith("history/"))
                            continue;
                        if (!source.isEmpty() && !"original".equalsIgnoreCase(source))
                            continue;
                        String leafName = leaf(name);
                        if (allowedExts != null && !allowedExts.isEmpty()) {
                            if (!allowedExts.contains(extension(leafName)))
                                continue;
                        } else if (!Files.supported(leafName)) {
                            continue;
                        }
                        String rawTitle = RomText.unescape(leafName.replaceFirst("(?i)\\.[a-z0-9]+$", ""));
                        if (rawTitle.isEmpty())
                            continue;
                        String lowTitle = rawTitle.toLowerCase(Locale.ROOT);
                        if (lowTitle.contains("[bios]") || lowTitle.startsWith("bios ") || lowTitle.contains(" bios)"))
                            continue;
                        long bytes = 0;
                        try {
                            bytes = Long.parseLong(sizeStr);
                        } catch (Exception ignored) {
                        }
                        if (bytes < 0 || bytes > DirectDownloader.MAX_DIRECT_BYTES
                                || bytes == 0 && !sizeStr.isEmpty())
                            continue;
                        out.add(new IaFile(collectionId, name, rawTitle, bytes,
                                md5.matches("(?i)[a-f0-9]{32}") ? md5 : "",
                                crc32.matches("(?i)[a-f0-9]{8}") ? crc32 : "",
                                sha1.matches("(?i)[a-f0-9]{40}") ? sha1 : ""));
                        if (out.size() >= 30000) {
                            while (jr.hasNext())
                                jr.skipValue();
                            break;
                        }
                    }
                    jr.endArray();
                } else {
                    jr.skipValue();
                }
            }
            jr.endObject();
            Net.require(sawArray && !out.isEmpty(), "Internet Archive-collectie bevat geen geldige spellen.");
        }
        return out;
    }

    private static List<IaFile> fetchFilesStream(Net net, String collectionId, Set<String> allowedExts,
            AtomicBoolean cancelFlag) throws Exception {
        AtomicBoolean effCancel = cancelFlag != null ? cancelFlag : Net.currentCancel();
        if (Thread.currentThread().isInterrupted() || (effCancel != null && effCancel.get()))
            throw new InterruptedIOException();
        String url = BASE + "/metadata/" + RomText.enc(collectionId) + "/files";
        URI uri = Net.https(url);
        if (net != null && net.transport != Net.HTTPS) {
            try (Net.Reply r = net.transport.send(uri, null, null, null)) {
                Net.require(r.status == 200, "Internet Archive is niet bereikbaar (HTTP " + r.status + ").");
                Web.validateBody(r.status, r.type, false, r.cfMitigated);
                return parseStream(r.in, collectionId, allowedExts);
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
                c.setReadTimeout(30000);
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
                    return parseStream(in, collectionId, allowedExts);
                }
            } finally {
                Net.unregisterConnection(c);
                c.disconnect();
            }
        }
        throw new Net.Problem("Te veel omleidingen bij Internet Archive.");
    }

    private static List<IaFile> filesForCollection(Net net, String collectionId, Set<String> allowedExts,
            AtomicBoolean cancelFlag) throws Exception {
        String cacheKey = collectionId + (allowedExts == null || allowedExts.isEmpty() ? "|*" : "");
        synchronized (CACHE) {
            Long at = CACHED_AT.get(cacheKey);
            if (!net.fresh && at != null && System.currentTimeMillis() - at < CACHE_TTL && CACHE.containsKey(cacheKey))
                return CACHE.get(cacheKey);
        }
        Object lock = SET_LOCKS.computeIfAbsent(cacheKey, k -> new Object());
        synchronized (lock) {
            synchronized (CACHE) {
                Long at = CACHED_AT.get(cacheKey);
                if (!net.fresh && at != null && System.currentTimeMillis() - at < CACHE_TTL && CACHE.containsKey(cacheKey))
                    return CACHE.get(cacheKey);
            }
            List<IaFile> out = Collections.unmodifiableList(fetchFilesStream(net, collectionId, allowedExts, cancelFlag));
            synchronized (CACHE) {
                CACHE.put(cacheKey, out);
                CACHED_AT.put(cacheKey, System.currentTimeMillis());
            }
            return out;
        }
    }

    private static List<IaFile> files(Net net, IaSet set, AtomicBoolean cancelFlag) throws Exception {
        Exception firstErr = null;
        for (String colId : set.ids) {
            if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            try {
                return filesForCollection(net, colId, set.extensions, cancelFlag);
            } catch (InterruptedIOException ie) {
                throw ie;
            } catch (Exception e) {
                if (firstErr == null)
                    firstErr = e;
            }
        }
        throw firstErr != null ? firstErr : new Net.Problem("Internet Archive is niet bereikbaar.");
    }

    /** Streaming collection fetch for user-added Archive.org collections (accepts any supported ROM/archive file). */
    static List<IaFile> fetchCollectionFiles(Net net, String collectionId, AtomicBoolean cancelFlag) throws Exception {
        Net.require(collectionId != null && collectionId.matches("[A-Za-z0-9._-]{2,120}") && !collectionId.contains(".."),
                "Ongeldige Archive.org-collectie.");
        return filesForCollection(net, collectionId, null, cancelFlag);
    }

    static List<RomSources.Offer> fetchCollection(Net net, String collectionId, String system, String query,
            AtomicBoolean cancelFlag) throws Exception {
        return fetchCollection(net, collectionId, system, query, 1, RomSources.IA, cancelFlag);
    }

    static List<RomSources.Offer> fetchCollection(Net net, String collectionId, String system, String query,
            int page, String sourceType, AtomicBoolean cancelFlag) throws Exception {
        if (page < 1 || page > 10000)
            return Collections.emptyList();
        String code = system == null || system.isEmpty() ? null : Systems.canonical(system);
        if (code == null || !Systems.hasFolder(code))
            return Collections.emptyList();
        List<IaFile> all = fetchCollectionFiles(net, collectionId, cancelFlag);
        return toOffers(all, collectionId, code, query, page, sourceType == null ? RomSources.IA : sourceType);
    }

    private static List<RomSources.Offer> toOffers(List<IaFile> all, String defaultColId, String code,
            String q, int page, String sourceType) {
        String term = q == null ? "" : q.trim();
        String needle = Catalog.searchText(term);
        String[] words = needle.isEmpty() ? new String[0] : needle.split(" ");
        List<IaFile> matched = new ArrayList<>();
        for (IaFile f : all) {
            if (words.length == 0) {
                matched.add(f);
            } else {
                String hay = Catalog.searchText(f.title);
                boolean ok = true;
                for (String w : words)
                    if (!w.isEmpty() && !hay.contains(w)) {
                        ok = false;
                        break;
                    }
                if (ok)
                    matched.add(f);
            }
        }
        if (!needle.isEmpty()) {
            matched.sort(Comparator.comparingInt((IaFile f) -> {
                String hay = Catalog.searchText(Guide.title(f.title));
                return hay.equals(needle) ? 0 : hay.startsWith(needle) ? 1 : 2;
            }));
        }
        int perPage = 60;
        int start = (page - 1) * perPage;
        if (start >= matched.size())
            return Collections.emptyList();
        int end = Math.min(matched.size(), start + perPage);
        List<RomSources.Offer> out = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            IaFile f = matched.get(i);
            String colId = f.collectionId.isEmpty() ? defaultColId : f.collectionId;
            String url = BASE + "/download/" + RomText.enc(colId) + "/" + RomText.encodePath(f.name);
            String key = colId + "/" + f.name;
            String cleanTitle = Guide.title(f.title);
            String region = Guide.parseRegion(f.title);
            String lang = Guide.parseLanguage(f.title);
            String version = Guide.parseVersion(f.title);
            String cover = Guide.all.containsKey(code) ? Guide.all.get(code).thumbnail(f.title) : "";
            String desc = Systems.label(code) + (region.equals("—") ? "" : " · " + region);
            String safeFile = RomText.sanitizeFileName(leaf(f.name));
            if (safeFile.isEmpty())
                safeFile = leaf(f.name);
            out.add(new RomSources.Offer(sourceType, cleanTitle, code, key, url, f.bytes, safeFile,
                    cover, region, "", desc, f.crc32, f.md5, f.sha1, f.title, lang, version, ""));
        }
        return out;
    }

    static List<RomSources.Offer> search(Net net, String q, String scope) throws Exception {
        return search(net, q, scope, 1);
    }

    static List<RomSources.Offer> search(Net net, String q, String scope, int page) throws Exception {
        if (page < 1 || page > 10000)
            return Collections.emptyList();
        String code = scope == null || scope.isEmpty() ? "NES" : Systems.canonical(scope);
        if (code == null || !supported(code))
            return Collections.emptyList();
        IaSet set = SETS.get(code);
        List<IaFile> all = files(net, set, Net.currentCancel());
        return toOffers(all, set.id, code, q, page, RomSources.IA);
    }
}
