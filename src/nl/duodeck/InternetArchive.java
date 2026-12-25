package nl.duodeck;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;

/**
 * Internet Archive open No-Intro per-title collections as a no-account fallback.
 * Streams /metadata/<id>/files via JsonReader (low memory, no 8 MiB DOM spike),
 * coalesces concurrent fetches, bounds cache to 4 sets, filters [BIOS] on all sets,
 * and populates clean No-Intro titles, regions, languages and instant Libretro boxart.
 */
final class InternetArchive {
    static final String TYPE = RomSources.IA;
    static final String ID = TYPE + ":";
    static final String BASE = "https://archive.org";
    private static final int MAX_CACHED_SETS = 4;

    static final class IaSet {
        final String id;
        final Set<String> extensions;

        IaSet(String id, String... extensions) {
            this.id = id;
            this.extensions = new HashSet<>(Arrays.asList(extensions));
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

    static {
        map("NES", "No-Intro_NES", "zip");
        map("SNES", "nointro-snes", "zip");
        map("N64", "No-Intro_N64_Collection", "zip");
        map("DS", "No-Intro_DS_Collection", "zip");
        map("GBA", "ef_gba_no-intro_2024-02-21", "zip");
        map("VB", "NoIntroNintendo", "zip");
        map("GB", "No-Intro_GB", "7z", "zip");
        map("GBC", "No-Intro_GBC", "7z", "zip");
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
        final String name, title, md5, crc32, sha1;
        final long bytes;

        IaFile(String name, String title, long bytes, String md5, String crc32, String sha1) {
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

    private static List<IaFile> parseStream(InputStream in, IaSet set) throws Exception {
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
                    while (jr.hasNext()) {
                        if (jr.peek() != JsonToken.BEGIN_OBJECT) {
                            jr.skipValue();
                            continue;
                        }
                        String name = "", source = "", md5 = "", crc32 = "", sha1 = "", sizeStr = "";
                        jr.beginObject();
                        while (jr.hasNext()) {
                            String fk = jr.nextName();
                            if (jr.peek() == JsonToken.NULL) {
                                jr.nextNull();
                                continue;
                            }
                            switch (fk) {
                                case "name": name = jr.nextString(); break;
                                case "source": source = jr.nextString(); break;
                                case "md5": md5 = jr.nextString(); break;
                                case "crc32": crc32 = jr.nextString(); break;
                                case "sha1": sha1 = jr.nextString(); break;
                                case "size":
                                    sizeStr = jr.peek() == JsonToken.NUMBER
                                            ? Long.toString(jr.nextLong()) : jr.nextString();
                                    break;
                                default: jr.skipValue(); break;
                            }
                        }
                        jr.endObject();
                        if (name.isEmpty() || name.startsWith("_") || name.startsWith("/")
                                || name.contains("..") || name.contains("__ia_thumb")
                                || name.startsWith("history/"))
                            continue;
                        if (!source.isEmpty() && !"original".equalsIgnoreCase(source))
                            continue;
                        if (!set.extensions.contains(extension(name)))
                            continue;
                        String rawTitle = RomSources.html(leaf(name).replaceFirst("(?i)\\.[a-z0-9]+$", ""));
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
                        out.add(new IaFile(name, rawTitle, bytes, md5, crc32, sha1));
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

    private static List<IaFile> fetchFilesStream(Net net, IaSet set) throws Exception {
        String url = BASE + "/metadata/" + RomSources.enc(set.id) + "/files";
        URI uri = Net.https(url);
        if (net != null && net.transport != Net.HTTPS) {
            try (Net.Reply r = net.transport.send(uri, null, null, null)) {
                Net.require(r.status == 200, "Internet Archive is niet bereikbaar (HTTP " + r.status + ").");
                return parseStream(r.in, set);
            }
        }
        for (InetAddress addr : InetAddress.getAllByName(uri.getHost()))
            Net.require(Net.isPublicAddress(addr), "Lokale serveradressen worden niet ondersteund.");
        HttpsURLConnection c = (HttpsURLConnection) uri.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(12000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", Web.BROWSER_UA);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("Accept-Encoding", "gzip");
        try {
            int status = c.getResponseCode();
            Net.require(status == 200, "Internet Archive is niet bereikbaar (HTTP " + status + ").");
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
                return parseStream(in, set);
            }
        } finally {
            c.disconnect();
        }
    }

    private static List<IaFile> files(Net net, IaSet set) throws Exception {
        synchronized (CACHE) {
            Long at = CACHED_AT.get(set.id);
            if (at != null && System.currentTimeMillis() - at < CACHE_TTL && CACHE.containsKey(set.id))
                return CACHE.get(set.id);
        }
        Object lock = SET_LOCKS.computeIfAbsent(set.id, k -> new Object());
        synchronized (lock) {
            synchronized (CACHE) {
                Long at = CACHED_AT.get(set.id);
                if (at != null && System.currentTimeMillis() - at < CACHE_TTL && CACHE.containsKey(set.id))
                    return CACHE.get(set.id);
            }
            List<IaFile> out = fetchFilesStream(net, set);
            synchronized (CACHE) {
                CACHE.put(set.id, out);
                CACHED_AT.put(set.id, System.currentTimeMillis());
            }
            return out;
        }
    }

    static List<RomSources.Offer> search(Net net, String q, String scope) throws Exception {
        return search(net, q, scope, 1);
    }

    static List<RomSources.Offer> search(Net net, String q, String scope, int page) throws Exception {
        if (page > 1)
            return Collections.emptyList();
        String code = scope == null || scope.isEmpty() ? "NES" : Systems.canonical(scope);
        if (code == null || !supported(code))
            return Collections.emptyList();
        IaSet set = SETS.get(code);
        String term = q == null ? "" : q.trim();
        String needle = Catalog.searchText(term);
        String[] words = needle.isEmpty() ? new String[0] : needle.split(" ");
        List<IaFile> all = files(net, set);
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
        List<RomSources.Offer> out = new ArrayList<>();
        int limit = Math.min(60, matched.size());
        for (int i = 0; i < limit; i++) {
            IaFile f = matched.get(i);
            String url = BASE + "/download/" + RomSources.enc(set.id) + "/" + RomSources.encodePath(f.name);
            String key = set.id + "/" + f.name;
            String cleanTitle = Guide.title(f.title);
            String region = Guide.parseRegion(f.title);
            String lang = Guide.parseLanguage(f.title);
            String version = Guide.parseVersion(f.title);
            String cover = Guide.all.containsKey(code) ? Guide.all.get(code).thumbnail(f.title) : "";
            String desc = Systems.label(code) + (region.equals("—") ? "" : " · " + region);
            String safeFile = HexRom.sanitizeFileName(leaf(f.name));
            if (safeFile.isEmpty())
                safeFile = leaf(f.name);
            out.add(new RomSources.Offer(RomSources.IA, cleanTitle, code, key, url, f.bytes, safeFile,
                    cover, region, "", desc, f.crc32, f.md5, f.sha1, f.title, lang, version, ""));
        }
        return out;
    }
}
