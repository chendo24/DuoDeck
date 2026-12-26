package nl.duodeck;

import android.content.SharedPreferences;
import java.io.InterruptedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;
import org.json.*;

/**
 * Modular "paste 1 https:// link and done" custom ROM source engine.
 * Supports:
 * 1. Archive.org collections (archive.org/details/<id> or /download/<id>/)
 * 2. Direct HTTPS directory indexes / multi-console ROM mirrors (same-host scoped, zero traversal)
 * 3. Direct HTTPS JSON catalogs & source bundles (same-host validated items only)
 *
 * Security: strict HTTPS-443, public-IP SSRF checks (via Web/InternetArchive), zero credentials,
 * bounded reads (<= 2 MiB HTML/JSON, <= 48 MiB streamed IA), and instant host-allowlist revocation on removal.
 */
final class UserSources {
    static final String PREFIX = "user:";
    static final String KIND_DIR = "dir", KIND_IA = "ia", KIND_JSON = "json";
    static final String PREF_KEY = "userSourcesV1";
    static final int MAX_USER_SOURCES = 24;
    static final int MAX_READ = 2 * Net.MB;
    private static final int MAX_CACHED_DIRS = 8;
    private static final int MAX_CACHED_JSON = 8;
    private static final int MAX_PROBE_SUBDIRS = 3;
    private static final long CACHE_TTL_MS = 15L * 60L * 1000L;

    static final String REJECT_HTML_MSG =
            "Op dit adres staan geen directe ROM-bestanden, Archive.org-collectie of JSON-catalogus. "
                    + "Websites met losse downloadpagina's, reclame-links of .rar-hosters kunnen niet automatisch worden toegevoegd.";

    private static volatile List<UserSource> active = Collections.emptyList();
    private static volatile boolean loaded;

    private static final Map<String, Long> DIR_AT = new HashMap<>();
    private static final Map<String, List<DirItem>> DIR_CACHE =
            new LinkedHashMap<String, List<DirItem>>(12, .75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<DirItem>> eldest) {
                    if (size() > MAX_CACHED_DIRS) {
                        DIR_AT.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            };
    private static final Map<String, Long> JSON_AT = new HashMap<>();
    private static final Map<String, List<JsonItem>> JSON_CACHE =
            new LinkedHashMap<String, List<JsonItem>>(12, .75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<JsonItem>> eldest) {
                    if (size() > MAX_CACHED_JSON) {
                        JSON_AT.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            };
    private static final ConcurrentHashMap<String, Object> FETCH_LOCKS = new ConcurrentHashMap<>();

    private static final Pattern IA_PATH = Pattern.compile(
            "^/(?:details|download|metadata)/([A-Za-z0-9._-]{2,120})(?:/.*)?$");
    private static final Pattern ANCHOR = Pattern.compile(
            "(?is)<a\\b[^>]{0,1024}\\bhref\\s*=\\s*(?:\"([^\"]{1,1024})\"|'([^']{1,1024})')[^>]{0,512}>(.*?)</a>");
    private static final Pattern HTML_TITLE = Pattern.compile("(?is)<title[^>]*>(.*?)</title>");
    private static final Pattern NON_GAME_DIR = Pattern.compile(
            "(?i)(?:^|[\\s._\\-/])(?:bios|emulator|emulators|manual|manuals|soundtrack|ost|video|videos|"
                    + "media|images|img|covers|screenshots|docs|documentation|tools|firmware|saves|patches|hacks?|"
                    + "homebrew|magazine|magazines|artwork|boxart|themes?|"
                    + "free|download|downloads|review|reviews|guide|guides|cheats|wiki|news|blog|posts?|"
                    + "tag|tags|category|categories|author|authors|page|pages|wp-content|wp-admin|wp-json|"
                    + "wp-includes|about|contact|privacy|terms|dmca|faq|login|register|signup|account|"
                    + "nsp|xci|nsz|pkg|apk|torrent|magnet)(?:$|[\\s._\\-/])");
    private static final Pattern DIR_PREFIX = Pattern.compile(
            "(?i)^(?:no[-_\\s.]?intro|redump|tosec|goodsets?|myrient|trurip|hearto|roms?|games?|isos?|chds?|"
                    + "nintendo|sony|sega|atari|snk|nec|microsoft|bandai|commodore|philips|panasonic|coleco|"
                    + "mattel|sinclair|amstrad|apple|sharp|fujitsu|casio|gce|tiger|vtech|watara|epoch|entex|"
                    + "fairchild|magnavox)(?:\\s*[-–—:._]\\s*|\\s+)");
    private static final Pattern DIR_SUFFIX = Pattern.compile(
            "(?i)(?:\\s*[-–—:._]\\s*|\\s+)(?:no[-_\\s.]?intro|redump|tosec|goodsets?|roms?|games?|isos?|chds?|"
                    + "collection|set|pack|files|archive|usa|eur|europe|jpn|japan|world|pal|ntsc|(?:19|20)\\d{2})$");
    private static final Pattern KNOWN_DIR_META = Pattern.compile(
            "(?i)^(?:no[-_\\s.]?intro|redump|tosec|goodsets?|myrient|trurip|hearto|roms?|games?|isos?|chds?|"
                    + "nintendo|sony|sega|atari|snk|nec|microsoft|bandai|commodore|philips|panasonic|coleco|"
                    + "mattel|sinclair|amstrad|apple|sharp|fujitsu|casio|gce|tiger|vtech|watara|epoch|entex|"
                    + "fairchild|magnavox)$");
    private static final Pattern TRAILING_PARENS = Pattern.compile("\\s*(?:\\([^()]*\\)|\\[[^\\[\\]]*\\])\\s*$");

    static final class UserSource {
        final String id;
        final String kind;
        final String name;
        final String url;
        final String host;
        final String singleSystem;
        final Map<String, String> systems;
        final Set<String> dlHosts;
        final long addedAt;

        UserSource(String id, String kind, String name, String url, String host, String singleSystem,
                Map<String, String> systems, Set<String> dlHosts, long addedAt) {
            this.id = id;
            this.kind = kind;
            this.name = Catalog.clean(name == null ? "" : name, 42);
            this.url = url;
            this.host = host == null ? "" : host.toLowerCase(Locale.ROOT);
            this.singleSystem = singleSystem == null ? "" : singleSystem;
            Map<String, String> sm = new LinkedHashMap<>();
            if (systems != null)
                sm.putAll(systems);
            this.systems = Collections.unmodifiableMap(sm);
            Set<String> dh = new LinkedHashSet<>();
            if (dlHosts != null) {
                for (String h : dlHosts)
                    if (h != null && !h.trim().isEmpty())
                        dh.add(h.trim().toLowerCase(Locale.ROOT));
            }
            if (dh.isEmpty() && !this.host.isEmpty())
                dh.add(this.host);
            this.dlHosts = Collections.unmodifiableSet(dh);
            this.addedAt = addedAt > 0 ? addedAt : System.currentTimeMillis();
        }

        UserSource withSingleSystem(String sys) {
            String canon = sys == null || sys.isEmpty() ? "" : Systems.canonical(sys);
            return new UserSource(id, kind, name, url, host, canon == null ? "" : canon,
                    systems, dlHosts, addedAt);
        }

        UserSource withName(String newName) {
            String clean = Catalog.clean(newName == null ? "" : newName, 42);
            return new UserSource(id, kind, clean.isEmpty() ? name : clean, url, host, singleSystem,
                    systems, dlHosts, addedAt);
        }

        String prefKey() {
            return "on." + RomSources.id(id);
        }

        String badge() {
            StringBuilder letters = new StringBuilder(2);
            for (String w : name.split("[\\s._\\-/]+")) {
                for (int i = 0; i < w.length(); i++) {
                    char ch = w.charAt(i);
                    if (Character.isLetterOrDigit(ch)) {
                        letters.append(Character.toUpperCase(ch));
                        break;
                    }
                }
                if (letters.length() >= 2)
                    break;
            }
            if (letters.length() < 2) {
                for (int i = 0; i < name.length() && letters.length() < 2; i++) {
                    char ch = name.charAt(i);
                    if (Character.isLetterOrDigit(ch)) {
                        char up = Character.toUpperCase(ch);
                        if (letters.length() == 0 || letters.charAt(0) != up || i > 0)
                            letters.append(up);
                    }
                }
            }
            return letters.length() >= 2 ? letters.substring(0, 2) : "US";
        }

        int inkIndex() {
            return Math.floorMod(id.hashCode(), 14);
        }

        int speedTier() {
            return KIND_IA.equals(kind) ? 3 : 1;
        }

        boolean supported(String system) {
            if (system == null || !Systems.hasFolder(system))
                return false;
            if (!singleSystem.isEmpty())
                return singleSystem.equals(system);
            if (!systems.isEmpty())
                return systems.containsKey(system);
            return KIND_JSON.equals(kind);
        }

        String shortInfo() {
            if (KIND_IA.equals(kind))
                return "Eigen Archive.org · " + (!singleSystem.isEmpty() ? Systems.label(singleSystem) : "collectie");
            if (KIND_JSON.equals(kind))
                return "Eigen JSON · " + (!singleSystem.isEmpty() ? Systems.label(singleSystem)
                        : !systems.isEmpty() ? systems.size() + " consoles" : host);
            if (!systems.isEmpty())
                return "Eigen ROM-map · " + (systems.size() == 1
                        ? Systems.label(systems.keySet().iterator().next())
                        : systems.size() + " consoles") + " · Direct";
            return "Eigen ROM-map · " + (!singleSystem.isEmpty() ? Systems.label(singleSystem) : host) + " · Direct";
        }

        String uiHint() {
            return host + " · " + shortInfo();
        }

        String baseDir() {
            try {
                return baseDirOf(Net.https(url));
            } catch (Exception e) {
                return "/";
            }
        }

        boolean allowsDownloadUrl(URI uri) {
            if (uri == null || uri.getHost() == null || !isSafePath(uri.getRawPath()))
                return false;
            String h = uri.getHost().toLowerCase(Locale.ROOT);
            if (KIND_IA.equals(kind)) {
                if (!InternetArchive.isDownloadHost(h))
                    return false;
                if ("archive.org".equals(h)) {
                    String colId = extractIaId(url);
                    String p = uri.getRawPath() == null ? "" : uri.getRawPath();
                    return colId != null && (p.startsWith("/download/" + colId + "/")
                            || p.startsWith("/download/" + RomText.enc(colId) + "/"));
                }
                return true;
            }
            if (!dlHosts.contains(h))
                return false;
            if (KIND_DIR.equals(kind)) {
                String p = uri.getRawPath() == null ? "" : uri.getRawPath();
                if (!systems.isEmpty()) {
                    for (String sub : systems.values()) {
                        try {
                            if (p.startsWith(baseDirOf(Net.https(sub))))
                                return true;
                        } catch (Exception ignored) {
                        }
                    }
                    return false;
                }
                return p.startsWith(baseDir());
            }
            return true;
        }

        JSONObject toJson() throws JSONException {
            JSONObject j = new JSONObject();
            j.put("id", id);
            j.put("kind", kind);
            j.put("name", name);
            j.put("url", url);
            j.put("host", host);
            j.put("singleSystem", singleSystem);
            JSONObject sm = new JSONObject();
            for (Map.Entry<String, String> e : systems.entrySet())
                sm.put(e.getKey(), e.getValue());
            j.put("systems", sm);
            JSONArray dh = new JSONArray();
            for (String h : dlHosts)
                dh.put(h);
            j.put("dlHosts", dh);
            j.put("addedAt", addedAt);
            return j;
        }

        static UserSource fromJson(JSONObject j) {
            if (j == null)
                return null;
            try {
                String id = j.optString("id", "").trim();
                String kind = j.optString("kind", "").trim();
                String name = Catalog.clean(j.optString("name", "").trim(), 42);
                String rawUrl = j.optString("url", "").trim();
                if (!isUserType(id) || name.isEmpty() || rawUrl.isEmpty())
                    return null;
                if (!KIND_DIR.equals(kind) && !KIND_IA.equals(kind) && !KIND_JSON.equals(kind))
                    return null;
                URI u = Net.https(rawUrl);
                String host = u.getHost().toLowerCase(Locale.ROOT);
                String single = j.optString("singleSystem", "").trim();
                if (!single.isEmpty()) {
                    String canon = Systems.canonical(single);
                    single = canon == null ? "" : canon;
                }
                Map<String, String> sysMap = new LinkedHashMap<>();
                JSONObject sm = j.optJSONObject("systems");
                if (sm != null) {
                    Iterator<String> keys = sm.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        String canon = Systems.canonical(k);
                        String subUrl = sm.optString(k, "").trim();
                        if (canon == null || subUrl.isEmpty())
                            continue;
                        try {
                            URI su = Net.https(subUrl);
                            if (su.getHost().equalsIgnoreCase(host))
                                sysMap.put(canon, su.toString());
                        } catch (Exception ignored) {
                        }
                    }
                }
                Set<String> dlHosts = new LinkedHashSet<>();
                if (KIND_IA.equals(kind)) {
                    dlHosts.add("archive.org");
                } else {
                    dlHosts.add(host);
                }
                long addedAt = j.optLong("addedAt", System.currentTimeMillis());
                return new UserSource(id, kind, name, u.toString(), host, single, sysMap, dlHosts, addedAt);
            } catch (Exception ignored) {
                return null;
            }
        }
    }

    static final class ProbeResult {
        final UserSource source;
        final List<String> bundleUrls;
        final boolean needsSystem;
        final int detectedItems;
        final String summary;

        ProbeResult(UserSource source, List<String> bundleUrls, boolean needsSystem, int detectedItems, String summary) {
            this.source = source;
            this.bundleUrls = bundleUrls == null ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(bundleUrls));
            this.needsSystem = needsSystem;
            this.detectedItems = detectedItems;
            this.summary = summary == null ? "" : summary;
        }

        boolean isBundle() {
            return source == null && !bundleUrls.isEmpty();
        }
    }

    private static final class DirItem {
        final String url, file, title;
        final long bytes;
        DirItem(String url, String file, String title, long bytes) {
            this.url = url;
            this.file = file;
            this.title = title;
            this.bytes = bytes;
        }
    }

    private static final class JsonItem {
        final String title, system, url, file, region, language, version, cover, genre, desc, crc32, md5, sha1;
        final long bytes;
        JsonItem(String title, String system, String url, String file, long bytes, String region, String language,
                String version, String cover, String genre, String desc, String crc32, String md5, String sha1) {
            this.title = title;
            this.system = system;
            this.url = url;
            this.file = file;
            this.bytes = bytes;
            this.region = region;
            this.language = language;
            this.version = version;
            this.cover = cover;
            this.genre = genre;
            this.desc = desc;
            this.crc32 = crc32;
            this.md5 = md5;
            this.sha1 = sha1;
        }
    }

    private UserSources() {
    }

    static boolean isUserType(String type) {
        return type != null && type.startsWith(PREFIX) && type.length() > PREFIX.length();
    }

    static List<UserSource> all() {
        return active;
    }

    static UserSource byId(String id) {
        if (id == null || id.isEmpty())
            return null;
        String norm = id.endsWith(":") && id.indexOf(':') != id.length() - 1
                ? id.substring(0, id.length() - 1) : id;
        for (UserSource us : active)
            if (us.id.equals(norm))
                return us;
        return null;
    }

    static String nameOf(String id) {
        UserSource us = byId(id);
        return us == null ? id : us.name;
    }

    static int speedTier(String id) {
        UserSource us = byId(id);
        return us == null ? 2 : us.speedTier();
    }

    static boolean isEnabled(SharedPreferences prefs, UserSource us) {
        if (us == null)
            return false;
        if (prefs == null)
            return true;
        String key = us.prefKey();
        if (prefs.contains(key))
            return prefs.getBoolean(key, true);
        return prefs.getBoolean("on." + us.id, true);
    }

    static void ensureLoaded(SharedPreferences prefs) {
        if (loaded || prefs == null)
            return;
        synchronized (UserSources.class) {
            if (!loaded)
                load(prefs);
        }
    }

    static synchronized List<UserSource> load(SharedPreferences prefs) {
        if (prefs == null)
            return active;
        loaded = true;
        String raw = prefs.getString(PREF_KEY, null);
        if (raw == null || raw.trim().isEmpty()) {
            active = Collections.emptyList();
            return active;
        }
        List<UserSource> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length() && out.size() < MAX_USER_SOURCES; i++) {
                UserSource us = UserSource.fromJson(arr.optJSONObject(i));
                if (us != null && seen.add(us.id))
                    out.add(us);
            }
        } catch (Exception ignored) {
        }
        active = Collections.unmodifiableList(out);
        return active;
    }

    static synchronized void save(SharedPreferences prefs, List<UserSource> list) {
        loaded = true;
        List<UserSource> clean = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (list != null) {
            for (UserSource us : list)
                if (us != null && seen.add(us.id) && clean.size() < MAX_USER_SOURCES)
                    clean.add(us);
        }
        active = Collections.unmodifiableList(clean);
        if (prefs == null)
            return;
        JSONArray arr = new JSONArray();
        for (UserSource us : clean) {
            try {
                arr.put(us.toJson());
            } catch (Exception ignored) {
            }
        }
        if (arr.length() == 0)
            prefs.edit().remove(PREF_KEY).commit();
        else
            prefs.edit().putString(PREF_KEY, arr.toString()).commit();
    }

    static synchronized UserSource add(SharedPreferences prefs, UserSource source) throws Net.Problem {
        Net.require(source != null, "Ongeldige bron.");
        List<UserSource> next = new ArrayList<>(active);
        boolean replaced = false;
        for (int i = 0; i < next.size(); i++) {
            if (next.get(i).id.equals(source.id) || next.get(i).url.equalsIgnoreCase(source.url)) {
                next.set(i, source);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            Net.require(next.size() < MAX_USER_SOURCES, "Maximaal " + MAX_USER_SOURCES + " eigen bronnen bereikt.");
            next.add(source);
        }
        save(prefs, next);
        if (prefs != null && !prefs.contains(source.prefKey()))
            prefs.edit().putBoolean(source.prefKey(), true).commit();
        return source;
    }

    static synchronized boolean remove(SharedPreferences prefs, String id) {
        if (id == null || id.isEmpty())
            return false;
        String norm = id.endsWith(":") && id.indexOf(':') != id.length() - 1
                ? id.substring(0, id.length() - 1) : id;
        List<UserSource> next = new ArrayList<>();
        boolean removed = false;
        for (UserSource us : active) {
            if (us.id.equals(norm)) {
                removed = true;
            } else {
                next.add(us);
            }
        }
        if (removed) {
            save(prefs, next);
            if (prefs != null)
                prefs.edit().remove("on." + RomSources.id(norm)).remove("on." + norm).commit();
            trimCache();
        }
        return removed;
    }

    static JSONArray exportJson() {
        JSONArray arr = new JSONArray();
        for (UserSource us : active) {
            try {
                arr.put(us.toJson());
            } catch (Exception ignored) {
            }
        }
        return arr;
    }

    static synchronized int importJson(SharedPreferences prefs, JSONArray arr) {
        if (arr == null || arr.length() == 0)
            return 0;
        List<UserSource> merged = new ArrayList<>(active);
        Set<String> seen = new HashSet<>();
        for (UserSource existing : merged)
            seen.add(existing.id);
        int added = 0;
        for (int i = 0; i < arr.length() && merged.size() < MAX_USER_SOURCES; i++) {
            UserSource us = UserSource.fromJson(arr.optJSONObject(i));
            if (us != null && seen.add(us.id)) {
                merged.add(us);
                added++;
            }
        }
        if (added > 0)
            save(prefs, merged);
        return added;
    }

    static void trimCache() {
        synchronized (DIR_CACHE) {
            DIR_CACHE.clear();
            DIR_AT.clear();
        }
        synchronized (JSON_CACHE) {
            JSON_CACHE.clear();
            JSON_AT.clear();
        }
    }

    static synchronized void clearForTests() {
        loaded = true;
        active = Collections.emptyList();
        trimCache();
    }

    static synchronized void resetLoadedForTests() {
        loaded = false;
        active = Collections.emptyList();
        trimCache();
    }

    static boolean isSafePath(String rawPath) {
        if (rawPath == null || rawPath.isEmpty())
            return false;
        if (rawPath.contains("..") || rawPath.contains("\\")
                || rawPath.matches("(?i).*%(?:00|0a|0d|2e|2f|5c).*"))
            return false;
        try {
            String dec = Net.decodePercent(rawPath);
            if (dec.contains("..") || dec.contains("\\") || dec.indexOf('\0') >= 0)
                return false;
        } catch (Exception bad) {
            return false;
        }
        return true;
    }

    static void checkJsonDepth(String raw, int maxDepth) throws Net.Problem {
        if (raw == null)
            return;
        int depth = 0;
        boolean inStr = false, esc = false;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (inStr) {
                if (esc) {
                    esc = false;
                } else if (ch == '\\') {
                    esc = true;
                } else if (ch == '"') {
                    inStr = false;
                }
            } else if (ch == '"') {
                inStr = true;
            } else if (ch == '{' || ch == '[') {
                if (++depth > maxDepth)
                    throw new Net.Problem("JSON-catalogus is te diep genest.");
            } else if (ch == '}' || ch == ']') {
                if (depth > 0)
                    depth--;
            }
        }
    }

    static boolean isUserHost(String host) {
        if (host == null || host.isEmpty())
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (UserSource us : active)
            if (us.host.equals(h) || us.dlHosts.contains(h))
                return true;
        return false;
    }

    static boolean isAllowedDownloadHost(String host) {
        if (host == null || host.isEmpty())
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (UserSource us : active) {
            if (KIND_IA.equals(us.kind) && InternetArchive.isDownloadHost(h))
                return true;
            if (us.dlHosts.contains(h))
                return true;
        }
        return false;
    }

    static boolean isAllowedDownloadUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty())
            return false;
        try {
            URI u = Net.https(rawUrl);
            for (UserSource us : active)
                if (us.allowsDownloadUrl(u))
                    return true;
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    static String hostFamily(String host) {
        if (host == null || host.isEmpty())
            return "";
        String h = host.toLowerCase(Locale.ROOT);
        for (UserSource us : active) {
            if (KIND_IA.equals(us.kind) && InternetArchive.isDownloadHost(h))
                return "archive.org";
            if (us.host.equals(h) || us.dlHosts.contains(h))
                return us.host;
        }
        return "";
    }

    static boolean isValidCoverUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty())
            return false;
        try {
            URI u = Net.https(rawUrl);
            String h = u.getHost().toLowerCase(Locale.ROOT);
            if (!isUserHost(h) || u.getRawQuery() != null)
                return false;
            String p = u.getRawPath();
            if (p == null || p.contains("..") || p.contains("\\") || p.matches("(?i).*%(?:2e|2f|5c).*"))
                return false;
            String dec = Net.decodePercent(p);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
            return p.matches("(?i)/[A-Za-z0-9_.%()+'!&~$@/-]{1,280}\\.(?:png|jpe?g|webp|gif)");
        } catch (Exception ignored) {
            return false;
        }
    }

    static String idForUrl(String normalizedUrl) {
        try {
            URI u = Net.https(normalizedUrl);
            String canonical = u.getHost().toLowerCase(Locale.ROOT)
                    + (u.getRawPath() == null ? "/" : u.getRawPath().replaceAll("/+$", "/"))
                    + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery());
            byte[] dig = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(8);
            for (int i = 0; i < 4; i++)
                hex.append(String.format(Locale.ROOT, "%02x", dig[i] & 0xff));
            return PREFIX + hex;
        } catch (Exception e) {
            return PREFIX + String.format(Locale.ROOT, "%08x", normalizedUrl.hashCode());
        }
    }

    static String normalizeInputUrl(String raw) throws Net.Problem {
        Net.require(raw != null && !raw.trim().isEmpty(), "Plak eerst een HTTPS-link.");
        String s = raw.trim();
        if (!s.contains("://"))
            s = "https://" + s;
        URI u = Net.https(s);
        return u.toString();
    }

    private static String extractIaId(String rawUrl) {
        try {
            URI u = Net.https(rawUrl);
            if (!InternetArchive.isApiHost(u.getHost()))
                return null;
            String path = u.getRawPath() == null ? "" : u.getRawPath();
            Matcher m = IA_PATH.matcher(path);
            if (!m.matches())
                return null;
            String colId = m.group(1);
            return colId.contains("..") ? null : colId;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String baseDirOf(URI u) {
        String p = u.getRawPath();
        if (p == null || p.isEmpty())
            return "/";
        if (p.endsWith("/"))
            return p;
        int slash = p.lastIndexOf('/');
        return slash < 0 ? "/" : p.substring(0, slash + 1);
    }

    /** Resolves a link strictly inside the same host + baseDir with zero traversal or scheme escape. */
    private static URI resolveScopedLink(URI base, String baseDir, String rawHref) {
        if (rawHref == null)
            return null;
        String href = RomText.unescape(rawHref).trim();
        if (href.isEmpty() || href.startsWith("#") || href.startsWith("?"))
            return null;
        String low = href.toLowerCase(Locale.ROOT);
        if (low.startsWith("javascript:") || low.startsWith("mailto:") || low.startsWith("data:")
                || low.startsWith("tel:") || low.startsWith("http://"))
            return null;
        if (href.equals("../") || href.equals("..") || href.startsWith("../") || href.contains("/../")
                || href.endsWith("/..") || href.contains("\\") || low.matches(".*%(?:00|0a|0d|2e|5c).*"))
            return null;
        try {
            String encoded = DirectDownloader.encodeRedirectLocation(href);
            URI resolved = base.resolve(new URI(encoded));
            if (resolved.getRawQuery() != null || resolved.getRawFragment() != null)
                return null;
            URI checked = Net.https(resolved.toString());
            if (!checked.getHost().equalsIgnoreCase(base.getHost()))
                return null;
            String path = checked.getRawPath();
            if (path == null || !path.startsWith(baseDir) || path.equals(baseDir))
                return null;
            String dec = Net.decodePercent(path);
            if (dec.contains("..") || dec.contains("\\"))
                return null;
            return checked;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Infers a canonical supported system code from a clean console folder/collection name (ES-DE, No-Intro, Redump). */
    static String inferSystemFromDirName(String raw) {
        if (raw == null || raw.trim().isEmpty())
            return "";
        String cleaned;
        try {
            cleaned = Net.decodePercent(raw);
        } catch (Exception e) {
            cleaned = raw;
        }
        cleaned = cleaned.replaceAll("/+$", "").trim();
        if (cleaned.isEmpty() || NON_GAME_DIR.matcher(cleaned).find())
            return "";
        String noParens = cleaned;
        for (int i = 0; i < 4; i++) {
            String next = TRAILING_PARENS.matcher(noParens).replaceAll("").trim();
            if (next.equals(noParens) || next.isEmpty())
                break;
            noParens = next;
        }
        // Reject long multi-word article/blog slugs (e.g. "animal-crossing-new-horizons-free-download-switch-nsp"),
        // while keeping structured No-Intro/Redump folder names with spaced dashes.
        boolean structuredDash = noParens.contains(" - ") || noParens.contains(" – ") || noParens.contains(" — ");
        String[] rawWords = noParens.split("[\\s._\\-/–—:|]+");
        if (!structuredDash && rawWords.length > 6)
            return "";

        String hit = matchCleanSystem(noParens);
        if (!hit.isEmpty())
            return hit;

        // Iteratively peel known trailing tags (ROMs, Games, CHD, ISO, region, year) and vendor/collection prefixes
        String cur = noParens;
        for (int pass = 0; pass < 4; pass++) {
            String peeled = DIR_SUFFIX.matcher(cur).replaceFirst("").trim();
            if (!peeled.equals(cur) && !peeled.isEmpty()) {
                cur = peeled;
                hit = matchCleanSystem(cur);
                if (!hit.isEmpty())
                    return hit;
                continue;
            }
            peeled = DIR_PREFIX.matcher(cur).replaceFirst("").trim();
            if (!peeled.equals(cur) && !peeled.isEmpty()) {
                cur = peeled;
                hit = matchCleanSystem(cur);
                if (!hit.isEmpty())
                    return hit;
                continue;
            }
            break;
        }

        // Structured multi-part No-Intro/Redump folder names with spaced dashes ONLY (e.g. "Sega - Mega Drive - Genesis"):
        // every leading segment must be a known vendor/collection or system name so blog titles never match.
        if (structuredDash) {
            String[] parts = cur.split("\\s+[-–—]\\s+");
            if (parts.length >= 2 && parts.length <= 4) {
                for (int i = parts.length - 1; i >= 0; i--) {
                    String cand = matchCleanSystem(parts[i].trim());
                    if (cand.isEmpty())
                        continue;
                    boolean prefixClean = true;
                    for (int j = 0; j < i; j++) {
                        String p = parts[j].trim();
                        if (!KNOWN_DIR_META.matcher(p).matches() && matchCleanSystem(p).isEmpty()) {
                            prefixClean = false;
                            break;
                        }
                    }
                    if (prefixClean)
                        return cand;
                }
            }
        }
        return "";
    }

    private static String matchCleanSystem(String raw) {
        if (raw == null || raw.trim().isEmpty())
            return "";
        String hit = matchSystemToken(raw);
        if (!hit.isEmpty())
            return hit;
        String spaced = raw.replaceAll("[_.-]+", " ").replaceAll("\\s+", " ").trim();
        return spaced.equals(raw) ? "" : matchSystemToken(spaced);
    }

    private static String matchSystemToken(String token) {
        if (token == null || token.trim().isEmpty())
            return "";
        String t = token.trim();
        String low = t.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        String hexMapped = HexRom.LABEL_MAP.get(low);
        if (hexMapped != null && Systems.hasFolder(hexMapped))
            return hexMapped;
        String canon = Systems.canonical(t);
        if (canon != null && !Systems.UNKNOWN.equals(canon) && Systems.hasFolder(canon))
            return canon;
        return "";
    }

    private static String inferSystemFromFiles(List<String> fileNames) {
        String unique = "";
        for (String name : fileNames) {
            String sys = Files.system(name);
            if (sys == null || Systems.UNKNOWN.equals(sys) || !Systems.hasFolder(sys))
                continue;
            if (unique.isEmpty()) {
                unique = sys;
            } else if (!unique.equals(sys)) {
                return "";
            }
        }
        return unique;
    }

    private static String cleanTitleFromHtml(String html, URI uri) {
        if (html != null) {
            Matcher tm = HTML_TITLE.matcher(html);
            if (tm.find()) {
                String t = RomText.title(tm.group(1))
                        .replaceFirst("(?i)^index\\s+of\\s*:?\\s*", "")
                        .replaceFirst("(?i)^directory\\s+listing\\s+for\\s*", "")
                        .replaceAll("^/+|/+$", "")
                        .trim();
                if (!t.isEmpty() && t.length() >= 2 && !t.equalsIgnoreCase("index"))
                    return Catalog.clean(t, 42);
            }
        }
        String host = uri.getHost() == null ? "Bron" : uri.getHost().replaceFirst("(?i)^www\\.", "");
        String path = uri.getRawPath() == null ? "" : uri.getRawPath().replaceAll("/+$", "");
        int slash = path.lastIndexOf('/');
        String seg = slash >= 0 ? path.substring(slash + 1) : "";
        try {
            seg = Net.decodePercent(seg);
        } catch (Exception ignored) {
        }
        if (!seg.isEmpty() && !seg.endsWith(".json") && !seg.endsWith(".html"))
            return Catalog.clean(host + " · " + RomText.niceSlug(seg), 42);
        return Catalog.clean(host, 42);
    }

    /** Probes ONE user-pasted https:// URL and classifies it as Archive.org, ROM directory, JSON catalog, or bundle. */
    static ProbeResult probe(Net net, String rawUrl) throws Exception {
        return probe(net, rawUrl, null);
    }

    static ProbeResult probe(Net net, String rawUrl, AtomicBoolean cancelFlag) throws Exception {
        String normalized = normalizeInputUrl(rawUrl);
        URI uri = Net.https(normalized);
        String host = uri.getHost().toLowerCase(Locale.ROOT);

        // 1. Archive.org collection link (/details/<id> or /download/<id>/)
        if (InternetArchive.isApiHost(host)) {
            String colId = extractIaId(normalized);
            Net.require(colId != null, "Geef een geldige Archive.org-collectielink (archive.org/details/…).");
            List<InternetArchive.IaFile> files = InternetArchive.fetchCollectionFiles(net, colId, cancelFlag);
            Net.require(!files.isEmpty(), "Deze Archive.org-collectie bevat geen ondersteunde ROM-bestanden.");
            String inferred = inferSystemFromDirName(colId);
            if (inferred.isEmpty()) {
                List<String> names = new ArrayList<>(Math.min(files.size(), 100));
                for (int i = 0; i < files.size() && i < 100; i++)
                    names.add(files.get(i).name);
                inferred = inferSystemFromFiles(names);
            }
            String canonicalUrl = InternetArchive.BASE + "/details/" + colId;
            String niceName = Catalog.clean(colId.replace('_', ' ').replace('.', ' ').replaceAll("\\s+", " ").trim(), 42);
            if (niceName.isEmpty())
                niceName = "Archive.org";
            UserSource us = new UserSource(idForUrl(canonicalUrl), KIND_IA, niceName, canonicalUrl,
                    "archive.org", inferred, Collections.emptyMap(),
                    Collections.singleton("archive.org"), System.currentTimeMillis());
            boolean needsSys = inferred.isEmpty();
            String sum = (needsSys ? "Kies console" : Systems.label(inferred)) + " · " + files.size() + " bestanden";
            return new ProbeResult(us, Collections.emptyList(), needsSys, files.size(), sum);
        }

        // 2. Fetch page via hardened Web (same-host allowlisted, SSRF-safe, <= 2 MiB, zero credentials)
        Web web = new Web(net, Net.USER_AGENT, h -> h.equalsIgnoreCase(host), cancelFlag);
        Web.Response r = web.get(normalized, null, MAX_READ);
        Net.require(r.status == 200, "Bron niet bereikbaar (HTTP " + r.status + ").");
        URI finalUri = Net.https(r.url);
        String finalHost = finalUri.getHost().toLowerCase(Locale.ROOT);
        String bodyTrim = r.body.trim();

        // 3. JSON catalog or source bundle
        boolean looksJson = r.type.contains("json")
                || (finalUri.getRawPath() != null && finalUri.getRawPath().toLowerCase(Locale.ROOT).endsWith(".json"))
                || bodyTrim.startsWith("{") || bodyTrim.startsWith("[");
        if (looksJson) {
            ProbeResult jsonRes = parseJsonProbe(finalUri, finalHost, bodyTrim);
            if (jsonRes != null)
                return jsonRes;
        }

        // 4. HTML directory index / ROM mirror / direct-file listing
        String baseDir = baseDirOf(finalUri);
        String finalPath = finalUri.getRawPath() == null ? "" : finalUri.getRawPath();
        String subPrefix = !finalPath.isEmpty() && !finalPath.endsWith("/")
                && !finalPath.substring(finalPath.lastIndexOf('/') + 1).contains(".")
                ? finalPath + "/" : "";
        Map<String, String> consoleDirs = new LinkedHashMap<>();
        List<DirItem> directFiles = new ArrayList<>();
        Set<String> seenUrls = new HashSet<>();
        Matcher am = ANCHOR.matcher(r.body);
        while (am.find() && directFiles.size() < 30000) {
            String href = am.group(1) != null ? am.group(1) : am.group(2);
            String label = RomText.stripTags(am.group(3));
            if ("parent directory".equalsIgnoreCase(label) || "../".equals(label))
                continue;
            URI resolved = resolveScopedLink(finalUri, baseDir, href);
            if (resolved == null)
                continue;
            String resStr = resolved.toString();
            if (!seenUrls.add(resStr))
                continue;
            String resPath = resolved.getRawPath();
            String rel = (!subPrefix.isEmpty() && resPath.startsWith(subPrefix))
                    ? resPath.substring(subPrefix.length())
                    : resPath.substring(baseDir.length());
            boolean isDir = rel.endsWith("/") || (!rel.contains(".") && !rel.contains("/"));
            if (isDir) {
                String seg = rel.replaceAll("/+$", "");
                if (seg.contains("/"))
                    continue; // only direct child console folders
                String sys = inferSystemFromDirName(seg);
                if (sys.isEmpty() && !label.isEmpty())
                    sys = inferSystemFromDirName(label);
                if (!sys.isEmpty() && Systems.hasFolder(sys)) {
                    String dirUrl = resStr.endsWith("/") ? resStr : resStr + "/";
                    consoleDirs.putIfAbsent(sys, dirUrl);
                }
            } else {
                String fn = RomText.safeFileFromUrl(resStr);
                if (fn.isEmpty() || !Files.supported(fn))
                    continue;
                String rawTitle = fn.replaceFirst("(?i)\\.[a-z0-9]+$", "");
                String low = rawTitle.toLowerCase(Locale.ROOT);
                if (low.contains("[bios]") || low.startsWith("bios ") || low.contains(" bios)"))
                    continue;
                // Extract optional size printed immediately after </a> on Apache/Nginx listings
                long bytes = 0L;
                int tailEnd = Math.min(r.body.length(), am.end() + 96);
                String tail = r.body.substring(am.end(), tailEnd);
                int nl = tail.indexOf('\n');
                if (nl > 0)
                    tail = tail.substring(0, nl);
                bytes = RomText.parseSize(RomText.stripTags(tail));
                directFiles.add(new DirItem(resStr, fn, rawTitle, bytes));
            }
        }

        String name = cleanTitleFromHtml(r.body, finalUri);
        if (consoleDirs.size() >= 2 || (consoleDirs.size() == 1 && directFiles.isEmpty())) {
            // Mandatory live verification: never accept an HTML page as a ROM mirror unless at least one
            // candidate console folder actually lists downloadable direct ROM files (warms DIR_CACHE too).
            UserSource probeSrc = new UserSource(idForUrl(finalUri.toString()), KIND_DIR, name,
                    finalUri.toString(), finalHost, "", consoleDirs,
                    Collections.singleton(finalHost), System.currentTimeMillis());
            Map<String, String> verifiedDirs = new LinkedHashMap<>();
            boolean verifyAll = consoleDirs.size() <= MAX_PROBE_SUBDIRS;
            int probed = 0, confirmed = 0;
            for (Map.Entry<String, String> entry : consoleDirs.entrySet()) {
                if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                    throw new InterruptedIOException();
                boolean shouldProbe = verifyAll || (confirmed == 0 && probed < MAX_PROBE_SUBDIRS);
                if (!shouldProbe) {
                    verifiedDirs.put(entry.getKey(), entry.getValue());
                    continue;
                }
                probed++;
                String dirUrl = entry.getValue();
                List<DirItem> subItems = Collections.emptyList();
                try {
                    subItems = fetchDirItems(net, probeSrc, dirUrl, cancelFlag);
                } catch (InterruptedIOException cancelled) {
                    if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                        throw cancelled;
                } catch (Exception ignored) {
                }
                if (!subItems.isEmpty()) {
                    confirmed++;
                    verifiedDirs.put(entry.getKey(), dirUrl);
                } else {
                    synchronized (DIR_CACHE) {
                        DIR_CACHE.remove(dirUrl);
                        DIR_AT.remove(dirUrl);
                    }
                }
            }
            if (confirmed > 0 && !verifiedDirs.isEmpty()) {
                UserSource us = new UserSource(idForUrl(finalUri.toString()), KIND_DIR, name, finalUri.toString(),
                        finalHost, "", verifiedDirs, Collections.singleton(finalHost), System.currentTimeMillis());
                String sum = verifiedDirs.size() + (verifiedDirs.size() == 1 ? " console gevonden" : " consoles gevonden");
                return new ProbeResult(us, Collections.emptyList(), false, verifiedDirs.size(), sum);
            }
        }

        if (!directFiles.isEmpty()) {
            String inferred = inferSystemFromUriAndHtml(finalUri, r.body);
            if (inferred.isEmpty()) {
                List<String> names = new ArrayList<>(Math.min(directFiles.size(), 100));
                for (int i = 0; i < directFiles.size() && i < 100; i++)
                    names.add(directFiles.get(i).file);
                inferred = inferSystemFromFiles(names);
            }
            synchronized (DIR_CACHE) {
                DIR_CACHE.put(finalUri.toString(), Collections.unmodifiableList(directFiles));
                DIR_AT.put(finalUri.toString(), System.currentTimeMillis());
            }
            UserSource us = new UserSource(idForUrl(finalUri.toString()), KIND_DIR, name, finalUri.toString(),
                    finalHost, inferred, Collections.emptyMap(),
                    Collections.singleton(finalHost), System.currentTimeMillis());
            boolean needsSys = inferred.isEmpty();
            String sum = (needsSys ? "Kies console" : Systems.label(inferred)) + " · " + directFiles.size() + " bestanden";
            return new ProbeResult(us, Collections.emptyList(), needsSys, directFiles.size(), sum);
        }

        throw new Net.Problem(REJECT_HTML_MSG);
    }

    private static String inferSystemFromUriAndHtml(URI uri, String html) {
        String path = uri.getRawPath() == null ? "" : uri.getRawPath().replaceAll("/+$", "");
        String[] segs = path.split("/");
        for (int i = segs.length - 1; i >= 0 && i >= segs.length - 2; i--) {
            String hit = inferSystemFromDirName(segs[i]);
            if (!hit.isEmpty())
                return hit;
        }
        if (html != null) {
            Matcher tm = HTML_TITLE.matcher(html);
            if (tm.find()) {
                String titleText = RomText.title(tm.group(1))
                        .replaceFirst("(?i)^(?:index\\s+of|directory\\s+listing\\s+for)\\s*:?\\s*", "")
                        .replaceAll("^/+|/+$", "").trim();
                int slash = titleText.lastIndexOf('/');
                String hit = inferSystemFromDirName(slash >= 0 ? titleText.substring(slash + 1) : titleText);
                if (!hit.isEmpty())
                    return hit;
            }
        }
        return "";
    }

    private static ProbeResult parseJsonProbe(URI finalUri, String finalHost, String bodyTrim) throws Net.Problem {
        checkJsonDepth(bodyTrim, 16);
        String customName = "";
        JSONArray gamesArr = null;
        try {
            if (bodyTrim.startsWith("{")) {
                JSONObject root = new JSONObject(bodyTrim);
                JSONArray sources = root.optJSONArray("sources");
                gamesArr = root.optJSONArray("games");
                if (gamesArr == null)
                    gamesArr = root.optJSONArray("roms");
                if (gamesArr == null)
                    gamesArr = root.optJSONArray("items");
                if (sources != null && gamesArr == null) {
                    List<String> urls = new ArrayList<>();
                    for (int i = 0; i < sources.length() && urls.size() < 16; i++) {
                        String cand = "";
                        Object item = sources.opt(i);
                        if (item instanceof String)
                            cand = ((String) item).trim();
                        else if (item instanceof JSONObject)
                            cand = ((JSONObject) item).optString("url", "").trim();
                        if (cand.isEmpty())
                            continue;
                        try {
                            URI u = Net.https(cand);
                            if (!urls.contains(u.toString()))
                                urls.add(u.toString());
                        } catch (Exception ignored) {
                        }
                    }
                    Net.require(!urls.isEmpty(), "Bronpakket bevat geen geldige HTTPS-links.");
                    return new ProbeResult(null, urls, false, urls.size(),
                            urls.size() + (urls.size() == 1 ? " bron in pakket" : " bronnen in pakket"));
                }
                customName = Catalog.clean(root.optString("name", "").trim(), 42);
            } else if (bodyTrim.startsWith("[")) {
                gamesArr = new JSONArray(bodyTrim);
            }
        } catch (JSONException e) {
            return null;
        }
        if (gamesArr == null)
            return null;
        List<JsonItem> parsed = parseJsonGames(gamesArr, finalHost);
        Net.require(!parsed.isEmpty(), "JSON-catalogus bevat geen geldige spellen op dezelfde server.");
        Set<String> foundSystems = new LinkedHashSet<>();
        for (JsonItem it : parsed)
            foundSystems.add(it.system);
        String singleSys = foundSystems.size() == 1 ? foundSystems.iterator().next() : "";
        Map<String, String> sysMap = new LinkedHashMap<>();
        if (foundSystems.size() > 1)
            for (String s : foundSystems)
                sysMap.put(s, finalUri.toString());
        if (customName.isEmpty())
            customName = cleanTitleFromHtml(null, finalUri);
        synchronized (JSON_CACHE) {
            JSON_CACHE.put(finalUri.toString(), Collections.unmodifiableList(parsed));
            JSON_AT.put(finalUri.toString(), System.currentTimeMillis());
        }
        UserSource us = new UserSource(idForUrl(finalUri.toString()), KIND_JSON, customName, finalUri.toString(),
                finalHost, singleSys, sysMap, Collections.singleton(finalHost), System.currentTimeMillis());
        String sum = (singleSys.isEmpty() ? foundSystems.size() + " consoles" : Systems.label(singleSys))
                + " · " + parsed.size() + " spellen";
        return new ProbeResult(us, Collections.emptyList(), false, parsed.size(), sum);
    }

    private static List<JsonItem> parseJsonGames(JSONArray arr, String allowedHost) {
        List<JsonItem> out = new ArrayList<>();
        for (int i = 0; i < arr.length() && out.size() < 30000; i++) {
            JSONObject g = arr.optJSONObject(i);
            if (g == null)
                continue;
            String title = Catalog.clean(g.optString("title", g.optString("name", "")).trim(), 100);
            String sysRaw = g.optString("system", g.optString("console", g.optString("platform", ""))).trim();
            String sys = Systems.canonical(sysRaw);
            if (sys == null || !Systems.hasFolder(sys)) {
                String inferred = inferSystemFromDirName(sysRaw);
                sys = inferred.isEmpty() ? null : inferred;
            }
            String rawUrl = g.optString("url", g.optString("download", g.optString("link", ""))).trim();
            if (title.isEmpty() || sys == null || !Systems.hasFolder(sys) || rawUrl.isEmpty())
                continue;
            String encUrl = RomText.encodePathSpaces(rawUrl);
            URI itemUri;
            try {
                itemUri = Net.https(encUrl);
            } catch (Exception ignored) {
                continue;
            }
            if (!allowedHost.equalsIgnoreCase(itemUri.getHost()) || !isSafePath(itemUri.getRawPath()))
                continue;
            String file = RomText.sanitizeFileName(g.optString("file", ""));
            if (file.isEmpty())
                file = RomText.safeFileFromUrl(encUrl);
            if (file.isEmpty() || !Files.supported(file))
                continue;
            long bytes = g.optLong("bytes", g.optLong("size", 0L));
            if (bytes < 0 || bytes > Files.MAX)
                bytes = 0L;
            String region = Catalog.clean(g.optString("region", ""), 40);
            if (region.isEmpty())
                region = Guide.parseRegion(title + " " + file);
            String lang = Catalog.clean(g.optString("language", ""), 40);
            if (lang.isEmpty())
                lang = Guide.parseLanguage(title + " " + file);
            String ver = Catalog.clean(g.optString("version", ""), 24);
            if (ver.isEmpty())
                ver = Guide.parseVersion(title + " " + file);
            String cover = RomText.encodePathSpaces(g.optString("cover", g.optString("picture", "")));
            if (!isSameHostImage(cover, allowedHost))
                cover = Guide.all.containsKey(sys) ? Guide.all.get(sys).thumbnail(title) : "";
            String genre = Catalog.clean(g.optString("genre", ""), 60);
            String desc = Catalog.clean(g.optString("description", ""), 200);
            if (desc.isEmpty())
                desc = Systems.label(sys) + (region.equals("—") ? "" : " · " + region);
            out.add(new JsonItem(title, sys, itemUri.toString(), file, bytes, region, lang, ver, cover, genre, desc,
                    Catalog.clean(g.optString("crc32", ""), 16),
                    Catalog.clean(g.optString("md5", ""), 40),
                    Catalog.clean(g.optString("sha1", ""), 50)));
        }
        return out;
    }

    private static boolean isSameHostImage(String rawUrl, String allowedHost) {
        if (rawUrl == null || rawUrl.isEmpty())
            return false;
        try {
            URI u = Net.https(rawUrl);
            if (!allowedHost.equalsIgnoreCase(u.getHost()) || u.getRawQuery() != null)
                return false;
            String p = u.getRawPath();
            if (p == null || p.contains("..") || p.contains("\\") || p.matches("(?i).*%(?:2e|2f|5c).*"))
                return false;
            String dec = Net.decodePercent(p);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
            return p.matches("(?i)/[A-Za-z0-9_.%()+'!&~$@/-]{1,280}\\.(?:png|jpe?g|webp|gif)");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static List<DirItem> fetchDirItems(Net net, UserSource src, String dirUrl, AtomicBoolean cancelFlag)
            throws Exception {
        synchronized (DIR_CACHE) {
            Long at = DIR_AT.get(dirUrl);
            if (at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && DIR_CACHE.containsKey(dirUrl))
                return DIR_CACHE.get(dirUrl);
        }
        Object lock = FETCH_LOCKS.computeIfAbsent("dir:" + dirUrl, k -> new Object());
        synchronized (lock) {
            synchronized (DIR_CACHE) {
                Long at = DIR_AT.get(dirUrl);
                if (at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && DIR_CACHE.containsKey(dirUrl))
                    return DIR_CACHE.get(dirUrl);
            }
            if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            Web web = new Web(net, Net.USER_AGENT, h -> h.equalsIgnoreCase(src.host), cancelFlag);
            Web.Response r = web.get(dirUrl, null, MAX_READ);
            Net.require(r.status == 200, src.name + " niet bereikbaar (HTTP " + r.status + ").");
            URI finalUri = Net.https(r.url);
            String baseDir = baseDirOf(finalUri);
            List<DirItem> items = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            Matcher am = ANCHOR.matcher(r.body);
            while (am.find() && items.size() < 30000) {
                String href = am.group(1) != null ? am.group(1) : am.group(2);
                URI resolved = resolveScopedLink(finalUri, baseDir, href);
                if (resolved == null)
                    continue;
                String resStr = resolved.toString();
                if (resStr.endsWith("/") || !seen.add(resStr))
                    continue;
                String fn = RomText.safeFileFromUrl(resStr);
                if (fn.isEmpty() || !Files.supported(fn))
                    continue;
                String rawTitle = fn.replaceFirst("(?i)\\.[a-z0-9]+$", "");
                String low = rawTitle.toLowerCase(Locale.ROOT);
                if (low.contains("[bios]") || low.startsWith("bios ") || low.contains(" bios)"))
                    continue;
                int tailEnd = Math.min(r.body.length(), am.end() + 96);
                String tail = r.body.substring(am.end(), tailEnd);
                int nl = tail.indexOf('\n');
                if (nl > 0)
                    tail = tail.substring(0, nl);
                long bytes = RomText.parseSize(RomText.stripTags(tail));
                items.add(new DirItem(resStr, fn, rawTitle, bytes));
            }
            List<DirItem> frozen = Collections.unmodifiableList(items);
            synchronized (DIR_CACHE) {
                DIR_CACHE.put(dirUrl, frozen);
                DIR_AT.put(dirUrl, System.currentTimeMillis());
            }
            return frozen;
        }
    }

    private static List<JsonItem> fetchJsonItems(Net net, UserSource src, AtomicBoolean cancelFlag) throws Exception {
        synchronized (JSON_CACHE) {
            Long at = JSON_AT.get(src.url);
            if (at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && JSON_CACHE.containsKey(src.url))
                return JSON_CACHE.get(src.url);
        }
        Object lock = FETCH_LOCKS.computeIfAbsent("json:" + src.url, k -> new Object());
        synchronized (lock) {
            synchronized (JSON_CACHE) {
                Long at = JSON_AT.get(src.url);
                if (at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && JSON_CACHE.containsKey(src.url))
                    return JSON_CACHE.get(src.url);
            }
            if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            Web web = new Web(net, Net.USER_AGENT, h -> h.equalsIgnoreCase(src.host), cancelFlag);
            Web.Response r = web.get(src.url, null, MAX_READ);
            Net.require(r.status == 200, src.name + " niet bereikbaar (HTTP " + r.status + ").");
            String bodyTrim = r.body.trim();
            checkJsonDepth(bodyTrim, 16);
            JSONArray gamesArr = null;
            if (bodyTrim.startsWith("{")) {
                JSONObject root = new JSONObject(bodyTrim);
                gamesArr = root.optJSONArray("games");
                if (gamesArr == null)
                    gamesArr = root.optJSONArray("roms");
                if (gamesArr == null)
                    gamesArr = root.optJSONArray("items");
            } else if (bodyTrim.startsWith("[")) {
                gamesArr = new JSONArray(bodyTrim);
            }
            Net.require(gamesArr != null, src.name + " gaf onverwachte JSON-data terug.");
            List<JsonItem> frozen = Collections.unmodifiableList(parseJsonGames(gamesArr, src.host));
            synchronized (JSON_CACHE) {
                JSON_CACHE.put(src.url, frozen);
                JSON_AT.put(src.url, System.currentTimeMillis());
            }
            return frozen;
        }
    }

    static List<RomSources.Offer> fetch(Net net, UserSource src, String query, String scope, int page)
            throws Exception {
        return fetch(net, src, query, scope, page, Net.currentCancel());
    }

    static List<RomSources.Offer> fetch(Net net, UserSource src, String query, String scope, int page,
            AtomicBoolean cancelFlag) throws Exception {
        if (src == null)
            return Collections.emptyList();
        if (page < 1)
            page = 1;
        String canonScope = scope == null || scope.isEmpty() ? null : Systems.canonical(scope);
        if (scope != null && !scope.isEmpty() && (canonScope == null || !src.supported(canonScope)))
            return Collections.emptyList();

        if (KIND_IA.equals(src.kind)) {
            String targetSys = !src.singleSystem.isEmpty() ? src.singleSystem : canonScope;
            if (targetSys == null || !Systems.hasFolder(targetSys))
                return Collections.emptyList();
            String colId = extractIaId(src.url);
            if (colId == null)
                return Collections.emptyList();
            return InternetArchive.fetchCollection(net, colId, targetSys, query, page, src.id, cancelFlag);
        }

        String term = query == null ? "" : query.trim();
        String needle = Catalog.searchText(term);
        String[] words = needle.isEmpty() ? new String[0] : needle.split(" ");

        if (KIND_DIR.equals(src.kind)) {
            String targetSys = !src.singleSystem.isEmpty() ? src.singleSystem
                    : (canonScope != null ? canonScope
                    : (src.systems.isEmpty() ? null : src.systems.keySet().iterator().next()));
            if (targetSys == null || !Systems.hasFolder(targetSys))
                return Collections.emptyList();
            String dirUrl = !src.singleSystem.isEmpty() ? src.url : src.systems.get(targetSys);
            if (dirUrl == null || dirUrl.isEmpty())
                return Collections.emptyList();
            List<DirItem> all = fetchDirItems(net, src, dirUrl, cancelFlag);
            List<DirItem> matched = new ArrayList<>();
            for (DirItem it : all) {
                if (words.length == 0 || Catalog.matchesWords(Catalog.searchText(it.title), words))
                    matched.add(it);
            }
            if (!needle.isEmpty()) {
                matched.sort(Comparator.comparingInt((DirItem it) -> {
                    String hay = Catalog.searchText(Guide.title(it.title));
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
                DirItem it = matched.get(i);
                String cleanTitle = Guide.title(it.title);
                if (cleanTitle.isEmpty())
                    cleanTitle = it.title;
                String region = Guide.parseRegion(it.title);
                String lang = Guide.parseLanguage(it.title);
                String version = Guide.parseVersion(it.title);
                String cover = Guide.all.containsKey(targetSys) ? Guide.all.get(targetSys).thumbnail(it.title) : "";
                String desc = Systems.label(targetSys) + (region.equals("—") ? "" : " · " + region);
                out.add(new RomSources.Offer(src.id, cleanTitle, targetSys, it.file, it.url, it.bytes, it.file,
                        cover, region, "", desc, "", "", "", it.title, lang, version, ""));
            }
            return out;
        }

        if (KIND_JSON.equals(src.kind)) {
            List<JsonItem> all = fetchJsonItems(net, src, cancelFlag);
            List<JsonItem> matched = new ArrayList<>();
            for (JsonItem it : all) {
                if (canonScope != null && !canonScope.equals(it.system))
                    continue;
                if (words.length == 0 || Catalog.matchesWords(Catalog.searchText(it.title), words))
                    matched.add(it);
            }
            if (!needle.isEmpty()) {
                matched.sort(Comparator.comparingInt((JsonItem it) -> {
                    String hay = Catalog.searchText(Guide.title(it.title));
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
                JsonItem it = matched.get(i);
                out.add(new RomSources.Offer(src.id, it.title, it.system, it.file, it.url, it.bytes, it.file,
                        it.cover, it.region, it.genre, it.desc, it.crc32, it.md5, it.sha1,
                        it.title, it.language, it.version, ""));
            }
            return out;
        }
        return Collections.emptyList();
    }

    static String resolveDownload(String type, Catalog.Game game) throws Exception {
        UserSource src = byId(type);
        Net.require(src != null, "Deze eigen bron is verwijderd. Voeg de bron opnieuw toe of kies een andere.");
        RomSources.Offer o = game == null ? null : game.offer;
        Net.require(o != null && o.downloadUrl != null && o.downloadUrl.startsWith("https://"),
                "Geen directe downloadlink beschikbaar.");
        URI checked = Net.https(o.downloadUrl);
        Net.require(src.allowsDownloadUrl(checked),
                "Downloadadres valt buiten deze eigen bron en is geblokkeerd.");
        String fn = o.file.isEmpty() ? RomText.safeFileFromUrl(o.downloadUrl) : o.file;
        Net.require(!fn.isEmpty() && Files.supported(fn), "Niet-ondersteund bestandsformaat.");
        if (game.file == null || game.file.isEmpty())
            game.file = fn;
        return o.downloadUrl;
    }
}
