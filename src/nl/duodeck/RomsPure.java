package nl.duodeck;

import java.io.InterruptedIOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;
import org.json.*;

/**
 * RomsPure (https://romspure.cc/) — open, zero-CAPTCHA retro & modern ROM catalogue
 * (27 consoles) using WordPress AJAX nonce/search and lazy signed CDN resolution.
 */
final class RomsPure {
    static final String TYPE = "romspure";
    static final String ID = TYPE + ":";
    static final String NAME = "RomsPure";
    static final String HOST = "romspure.cc";
    static final String BASE = "https://" + HOST;
    static final String REFERER = BASE + "/";
    static final String AJAX_URL = BASE + "/wp-admin/admin-ajax.php";
    static final int MAX_STREAMS = 4;
    static final String DESC = "Uitgebreide ROM-catalogus voor 27 retro- en moderne consoles met directe ZIP-downloads.";

    private static final int MAX_HTML_READ = 1024 * 1024;
    private static final int MAX_CACHE_ENTRIES = 8;
    private static final long CACHE_TTL_MS = 15L * 60L * 1000L;

    private static final Set<String> DL_HOSTS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "statics.romsfun.com", "sto.romsfast.com", HOST, "www." + HOST)));

    private static final Pattern DATA_CONSOLE = Pattern.compile("data-console=\"(\\d{1,10})\"");
    private static final Pattern CARD_LINK = Pattern.compile(
            "(?is)<a\\b[^>]*\\bhref\\s*=\\s*\"https://romspure\\.cc(/roms/([a-z0-9-]+)/([a-z0-9-]+)/)\"[^>]*>(.*?)</a>");
    private static final Pattern IMG_TAG = Pattern.compile("(?is)<img\\b[^>]*>");
    private static final Pattern ATTR_SRC = Pattern.compile("(?is)\\bsrc\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern ATTR_ALT = Pattern.compile("(?is)\\balt\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern DL_PAGE_LINK = Pattern.compile(
            "(?is)href\\s*=\\s*\"https://romspure\\.cc(/download/[a-z0-9-]+-(\\d{1,10}))/?\"");
    private static final Pattern VARIANT_LINK = Pattern.compile(
            "(?is)<a\\b[^>]*\\bhref\\s*=\\s*\"https://romspure\\.cc/download/[a-z0-9-]+-(\\d{1,10})/(\\d{1,4})/?\"[^>]*>(.*?)</a>");

    static final Map<String, String> SLUG_BY_SYS = new LinkedHashMap<>();
    static final Map<String, String> SYS_BY_SLUG = new LinkedHashMap<>();
    static {
        reg("GBA", "nintendo-game-boy-advance");
        reg("N64", "nintendo-64");
        reg("SNES", "super-nintendo-entertainment-system");
        reg("NES", "nintendo-entertainment-system");
        reg("DS", "nintendo-ds");
        reg("3DS", "3ds");
        reg("GC", "nintendo-gamecube");
        reg("Wii", "nintendo-wii");
        reg("WiiU", "wii-u");
        // The category is /roms/wii-u/, while its cards and search hits use /roms/nintendo-wii-u/.
        SYS_BY_SLUG.put("nintendo-wii-u", "WiiU");
        reg("GB", "nintendo-game-boy");
        reg("GBC", "nintendo-game-boy-color");
        reg("PS1", "sony-playstation");
        reg("PS2", "sony-playstation-2");
        reg("PS3", "sony-playstation-3");
        reg("PS4", "sony-playstation-4");
        reg("PSP", "sony-psp");
        reg("Vita", "sony-playstation-vita");
        reg("MD", "sega-genesis");
        reg("DC", "sega-dreamcast");
        reg("Saturn", "sega-saturn");
        reg("GG", "sega-game-gear");
        reg("Xbox", "microsoft-xbox");
        reg("Xbox360", "microsoft-xbox-360");
        reg("AES", "snk-neo-geo-aes");
        reg("MAME", "mame");
        reg("3DO", "3do-interactive-multiplayer");
        reg("FMTowns", "fujitsu-fm-towns-marty");
    }

    private static void reg(String sys, String slug) {
        SLUG_BY_SYS.put(sys, slug);
        SYS_BY_SLUG.put(slug, sys);
    }

    private static final ConcurrentHashMap<String, String> CONSOLE_IDS = new ConcurrentHashMap<>();
    private static final Map<String, Long> BROWSE_AT = new HashMap<>();
    private static final Map<String, List<RomSources.Offer>> BROWSE_CACHE =
            new LinkedHashMap<String, List<RomSources.Offer>>(12, 0.75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<RomSources.Offer>> eldest) {
                    if (size() > MAX_CACHE_ENTRIES) {
                        BROWSE_AT.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            };

    private RomsPure() {
    }

    static boolean isApiHost(String host) {
        if (host == null || host.isEmpty())
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return HOST.equals(h) || ("www." + HOST).equals(h);
    }

    static boolean isDownloadHost(String host) {
        return host != null && DL_HOSTS.contains(host.toLowerCase(Locale.ROOT));
    }

    static String hostFamily(String host) {
        if (!isDownloadHost(host))
            return "";
        return isApiHost(host) ? HOST : "romsfun-cdn";
    }

    static boolean picture(String url) {
        if (url == null || url.isEmpty())
            return false;
        try {
            URI u = Net.https(url);
            if (!isApiHost(u.getHost()) || u.getRawQuery() != null)
                return false;
            String p = u.getRawPath();
            return p != null && p.startsWith("/wp-content/uploads/") && isSafePath(p)
                    && p.matches("(?i)/wp-content/uploads/[A-Za-z0-9_.%()+'!&~$@/-]{1,280}\\.(?:png|jpe?g|webp|gif)");
        } catch (Exception ignored) {
            return false;
        }
    }

    static boolean supported(String system) {
        String c = Systems.canonical(system);
        return c != null && SLUG_BY_SYS.containsKey(c) && Systems.hasFolder(c);
    }

    static int supportedCount() {
        return SLUG_BY_SYS.size();
    }

    static void trimCache() {
        CONSOLE_IDS.clear();
        synchronized (BROWSE_CACHE) {
            BROWSE_CACHE.clear();
            BROWSE_AT.clear();
        }
    }

    /** Non-recursive JSON nesting guard preventing StackOverflowError in Android's recursive JSONTokener. */
    static void checkJsonDepth(String raw, int maxDepth) throws Net.Problem {
        if (raw == null)
            return;
        int depth = 0;
        boolean inStr = false, esc = false;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (inStr) {
                if (esc)
                    esc = false;
                else if (ch == '\\')
                    esc = true;
                else if (ch == '"')
                    inStr = false;
            } else if (ch == '"') {
                inStr = true;
            } else if (ch == '{' || ch == '[') {
                if (++depth > maxDepth)
                    throw new Net.Problem("Onverwachte JSON-gegevens (te diep genest).");
            } else if (ch == '}' || ch == ']') {
                depth = Math.max(0, depth - 1);
            }
        }
    }

    /** Rejects traversal, backslashes, and control characters in URL paths. */
    static boolean isSafePath(String path) {
        if (path == null || !path.startsWith("/") || path.contains("..") || path.contains("\\"))
            return false;
        for (int i = 0; i < path.length(); i++)
            if (path.charAt(i) < 0x20 || path.charAt(i) == 0x7f)
                return false;
        String low = path.toLowerCase(Locale.ROOT);
        if (low.matches(".*%(?:00|0a|0d|2e|5c).*"))
            return false;
        try {
            String dec = Net.decodePercent(path);
            return !dec.contains("..") && !dec.contains("\\");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void checkCancelled(AtomicBoolean cancelFlag) throws InterruptedIOException {
        AtomicBoolean eff = cancelFlag != null ? cancelFlag : Net.currentCancel();
        if (Thread.currentThread().isInterrupted() || (eff != null && eff.get()))
            throw new InterruptedIOException();
    }

    private static boolean isJunk(String rawName) {
        if (rawName == null || rawName.trim().isEmpty())
            return true;
        String low = rawName.toLowerCase(Locale.ROOT);
        return low.contains("[bios]") || low.contains("(bios)") || low.startsWith("bios ")
                || low.endsWith(" bios") || low.contains(" bios)") || low.contains(" bios]")
                || low.contains("(program)") || low.contains("emulator");
    }

    private static String mapSystemFromSlugOrLabel(String permalink, String consoleLabel) {
        if (permalink != null && !permalink.isEmpty()) {
            try {
                URI u = Net.https(permalink);
                String path = u.getRawPath();
                if (!isApiHost(u.getHost()) || u.getRawQuery() != null || u.getRawFragment() != null
                        || !isSafePath(path) || !path.matches("/roms/[a-z0-9-]+/[A-Za-z0-9_%-]{1,250}/?")
                        || path.matches("(?i).*%(?:2f|25|0[0-9a-f]|1[0-9a-f]|7f).*"))
                    return "";
                if (path.startsWith("/roms/")) {
                    String rest = path.substring("/roms/".length());
                    int slash = rest.indexOf('/');
                    String slug = (slash > 0 ? rest.substring(0, slash) : rest).toLowerCase(Locale.ROOT);
                    String hit = SYS_BY_SLUG.get(slug);
                    if (hit != null && Systems.hasFolder(hit))
                        return hit;
                }
            } catch (Exception ignored) {
                return "";
            }
        }
        if (consoleLabel != null && !consoleLabel.isEmpty()) {
            String low = consoleLabel.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            String hex = HexRom.LABEL_MAP.get(low);
            if (hex != null && supported(hex))
                return hex;
            String canon = Systems.canonical(consoleLabel);
            if (canon != null && supported(canon))
                return canon;
        }
        return "";
    }

    static List<RomSources.Offer> parseSearchJson(String json, String filterSys) {
        if (json == null || json.trim().isEmpty())
            return Collections.emptyList();
        List<RomSources.Offer> out = new ArrayList<>();
        try {
            checkJsonDepth(json, 16);
            JSONObject root = new JSONObject(json);
            if (!root.optBoolean("success", false))
                return out;
            JSONObject data = root.optJSONObject("data");
            JSONArray results = data == null ? null : data.optJSONArray("results");
            if (results == null)
                return out;
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < results.length() && out.size() < 60; i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null)
                    continue;
                long id = item.optLong("id", 0L);
                String title = RomText.title(item.optString("title", ""));
                String permalink = item.optString("permalink", "").trim();
                String console = RomText.plain(item.optString("console", ""));
                String typeLabel = item.optString("type_label", "").trim().toLowerCase(Locale.ROOT);
                if (id <= 0L || title.isEmpty() || isJunk(title))
                    continue;
                if (!typeLabel.isEmpty() && (typeLabel.contains("emulator") || typeLabel.contains("news")
                        || typeLabel.contains("guide") || typeLabel.contains("bios")))
                    continue;
                String sys = mapSystemFromSlugOrLabel(permalink, console);
                if (sys.isEmpty() || (filterSys != null && !filterSys.equals(sys)))
                    continue;
                String permPath = "";
                try {
                    URI pu = Net.https(permalink);
                    if (isApiHost(pu.getHost())) {
                        String rp = pu.getRawPath();
                        if (isSafePath(rp))
                            permPath = rp;
                    }
                } catch (Exception ignored) {
                }
                String key = "id:" + id + (permPath.isEmpty() ? "" : "|" + permPath);
                if (!seen.add(key))
                    continue;
                String thumb = item.optString("thumb", "").trim();
                String cover = picture(thumb) ? thumb
                        : (Guide.all.containsKey(sys) ? Guide.all.get(sys).thumbnail(title) : "");
                String region = Guide.parseRegion(title);
                String desc = Systems.label(sys) + ("—".equals(region) ? "" : " · " + region);
                out.add(new RomSources.Offer(TYPE, title, sys, key, "", 0L, "",
                        cover, region, "", desc, "", "", ""));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static List<RomSources.Offer> parseBrowseHtml(String html, String sys, String slug) {
        if (html == null || html.isEmpty() || sys == null || !sys.equals(SYS_BY_SLUG.get(slug)))
            return Collections.emptyList();
        Matcher cm = DATA_CONSOLE.matcher(html);
        if (cm.find() && slug != null && !slug.isEmpty())
            CONSOLE_IDS.put(slug, cm.group(1));
        List<RomSources.Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher m = CARD_LINK.matcher(html);
        while (m.find() && out.size() < 80) {
            String relPath = m.group(1);
            String cardSlug = m.group(2).toLowerCase(Locale.ROOT);
            String gameSlug = m.group(3).toLowerCase(Locale.ROOT);
            if (!sys.equals(SYS_BY_SLUG.get(cardSlug)) || "feed".equals(gameSlug) || "page".equals(gameSlug))
                continue;
            if (!isSafePath(relPath) || !seen.add(relPath))
                continue;
            String inner = m.group(4);
            String title = "";
            String cover = "";
            Matcher im = IMG_TAG.matcher(inner);
            if (im.find()) {
                String imgTag = im.group(0);
                Matcher am = ATTR_ALT.matcher(imgTag);
                if (am.find())
                    title = RomText.title(am.group(1));
                Matcher sm = ATTR_SRC.matcher(imgTag);
                if (sm.find()) {
                    String cand = RomText.unescape(sm.group(1)).trim();
                    if (picture(cand))
                        cover = cand;
                }
            }
            if (title.isEmpty())
                title = Catalog.clean(RomText.niceSlug(gameSlug), 100);
            if (title.isEmpty() || isJunk(title))
                continue;
            if (cover.isEmpty() && Guide.all.containsKey(sys))
                cover = Guide.all.get(sys).thumbnail(title);
            String region = Guide.parseRegion(title);
            String desc = Systems.label(sys) + ("—".equals(region) ? "" : " · " + region);
            out.add(new RomSources.Offer(TYPE, title, sys, relPath, "", 0L, "",
                    cover, region, "", desc, "", "", ""));
        }
        return out;
    }

    static final class Variant {
        final String postId, index, label;
        Variant(String postId, String index, String label) {
            this.postId = postId;
            this.index = index;
            this.label = label;
        }
    }

    static List<Variant> parseDownloadVariants(String html) {
        if (html == null || html.isEmpty())
            return Collections.emptyList();
        List<Variant> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher m = VARIANT_LINK.matcher(html);
        while (m.find() && out.size() < 40) {
            String pid = m.group(1);
            String idx = m.group(2);
            String label = RomText.stripTags(m.group(3));
            if (seen.add(pid + "/" + idx))
                out.add(new Variant(pid, idx, label));
        }
        return out;
    }

    private static String fetchNonce(Web web) throws Exception {
        Web.Response r = web.post(AJAX_URL, "action=romspure_get_nonce", REFERER, 32 * 1024);
        Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
        try {
            checkJsonDepth(r.body, 16);
            JSONObject j = new JSONObject(r.body);
            JSONObject data = j.optJSONObject("data");
            String nonce = data != null ? data.optString("nonce", "") : j.optString("nonce", "");
            Net.require(!nonce.isEmpty(), NAME + " gaf geen geldige sessiesleutel terug.");
            return nonce;
        } catch (JSONException e) {
            throw new Net.Problem(NAME + " gaf onverwachte sessiegegevens terug.");
        }
    }

    static List<RomSources.Offer> search(Net net, String query, String scope, int page) throws Exception {
        return search(net, query, scope, page, Net.currentCancel());
    }

    static List<RomSources.Offer> search(Net net, String query, String scope, int page,
            AtomicBoolean cancelFlag) throws Exception {
        checkCancelled(cancelFlag);
        if (page < 1)
            page = 1;
        String canonScope = scope == null || scope.isEmpty() ? null : Systems.canonical(scope);
        if (canonScope != null && !SLUG_BY_SYS.containsKey(canonScope))
            return Collections.emptyList();
        String q = query == null ? "" : query.trim();
        Web web = new Web(net, Net.USER_AGENT, RomsPure::isApiHost, cancelFlag);
        if (!q.isEmpty()) {
            if (page > 1)
                return Collections.emptyList();
            String consoleId = "";
            if (canonScope != null) {
                String slug = SLUG_BY_SYS.get(canonScope);
                consoleId = CONSOLE_IDS.getOrDefault(slug, "");
                if (consoleId.isEmpty() && slug != null) {
                    try {
                        Web.Response cr = web.get(BASE + "/roms/" + slug + "/", REFERER, MAX_HTML_READ);
                        if (cr.status == 200) {
                            Matcher cm = DATA_CONSOLE.matcher(cr.body);
                            if (cm.find()) {
                                consoleId = cm.group(1);
                                CONSOLE_IDS.put(slug, consoleId);
                            }
                        }
                    } catch (InterruptedIOException ie) {
                        throw ie;
                    } catch (Exception ignored) {
                    }
                }
            }
            String nonce = fetchNonce(web);
            String form = "action=app_live_search&nonce=" + RomText.form(nonce)
                    + "&s=" + RomText.form(q)
                    + "&post_type=rom&console=" + RomText.form(consoleId);
            Web.Response r = web.post(AJAX_URL, form, REFERER, 256 * 1024);
            Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
            return parseSearchJson(r.body, canonScope);
        }
        String targetSys = canonScope != null ? canonScope : "GBA";
        String slug = SLUG_BY_SYS.get(targetSys);
        if (slug == null)
            return Collections.emptyList();
        String cacheKey = slug + "|" + page;
        synchronized (BROWSE_CACHE) {
            Long at = BROWSE_AT.get(cacheKey);
            if (!net.fresh && at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && BROWSE_CACHE.containsKey(cacheKey))
                return new ArrayList<>(BROWSE_CACHE.get(cacheKey));
        }
        String url = page <= 1 ? (BASE + "/roms/" + slug + "/") : (BASE + "/roms/" + slug + "/page/" + page + "/");
        Web.Response r = web.get(url, REFERER, MAX_HTML_READ);
        if (r.status == 404 && page > 1)
            return Collections.emptyList();
        Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
        List<RomSources.Offer> parsed = Collections.unmodifiableList(parseBrowseHtml(r.body, targetSys, slug));
        if (!parsed.isEmpty()) synchronized (BROWSE_CACHE) {
            BROWSE_CACHE.put(cacheKey, parsed);
            BROWSE_AT.put(cacheKey, System.currentTimeMillis());
        }
        return new ArrayList<>(parsed);
    }

    static String resolveDownload(Net net, Catalog.Game game, int regionPref,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        checkCancelled(cancelFlag);
        RomSources.Offer o = game == null ? null : game.offer;
        Net.require(o != null && o.key != null && !o.key.isEmpty(), "Geen RomsPure-item gevonden.");
        Web web = new Web(net, Net.USER_AGENT, RomsPure::isApiHost, cancelFlag);
        String postId = "";
        String gamePath = "";
        String dlPath = "";
        if (o.key.startsWith("id:")) {
            String rest = o.key.substring(3);
            int bar = rest.indexOf('|');
            postId = bar > 0 ? rest.substring(0, bar) : rest;
            gamePath = bar > 0 ? rest.substring(bar + 1) : "";
        } else if (o.key.startsWith("/roms/") && isSafePath(o.key)) {
            gamePath = o.key;
        }
        if (postId.isEmpty() || (regionPref != RegionPref.AUTO && !gamePath.isEmpty())) {
            if (!gamePath.isEmpty() && isSafePath(gamePath)) {
                try {
                    Web.Response gp = web.get(BASE + gamePath, REFERER, MAX_HTML_READ);
                    if (gp.status == 200) {
                        Matcher dm = DL_PAGE_LINK.matcher(gp.body);
                        if (dm.find()) {
                            dlPath = dm.group(1);
                            if (postId.isEmpty())
                                postId = dm.group(2);
                        }
                    }
                } catch (InterruptedIOException ie) {
                    throw ie;
                } catch (Exception ignored) {
                }
            }
        }
        Net.require(postId.matches("\\d{1,10}"), "Geen download-ID gevonden op RomsPure.");
        String bestIdx = "1";
        if (regionPref != RegionPref.AUTO && !dlPath.isEmpty() && isSafePath(dlPath)) {
            try {
                Web.Response vp = web.get(BASE + dlPath, REFERER, MAX_HTML_READ);
                if (vp.status == 200) {
                    List<Variant> vars = parseDownloadVariants(vp.body);
                    int bestRank = Integer.MAX_VALUE;
                    for (Variant v : vars) {
                        if (!postId.equals(v.postId))
                            continue;
                        int rank = RegionPref.rankFileName(v.label, regionPref);
                        if (rank < bestRank) {
                            bestRank = rank;
                            bestIdx = v.index;
                        }
                    }
                }
            } catch (InterruptedIOException ie) {
                throw ie;
            } catch (Exception ignored) {
            }
        }
        checkCancelled(cancelFlag);
        String nonce = fetchNonce(web);
        String form = "action=app_get_download_link&post_id=" + RomText.form(postId)
                + "&index=" + RomText.form(bestIdx)
                + "&nonce=" + RomText.form(nonce);
        String ref = !dlPath.isEmpty() ? (BASE + dlPath + "/" + bestIdx) : REFERER;
        Web.Response ar = web.post(AJAX_URL, form, ref, 64 * 1024);
        Net.require(ar.status == 200, NAME + " niet bereikbaar (HTTP " + ar.status + ").");
        String dlUrl = "";
        try {
            checkJsonDepth(ar.body, 16);
            JSONObject j = new JSONObject(ar.body);
            JSONObject data = j.optJSONObject("data");
            dlUrl = data != null ? data.optString("url", data.optString("download_url", "")) : j.optString("url", "");
        } catch (JSONException e) {
            throw new Net.Problem("Onverwacht antwoord van RomsPure.");
        }
        dlUrl = RomText.encodePathSpaces(dlUrl);
        Net.require(dlUrl.startsWith("https://"), "Geen directe downloadlink van RomsPure.");
        URI u = Net.https(dlUrl);
        Net.require(isDownloadHost(u.getHost()) && isSafePath(u.getRawPath()),
                "Downloadhost niet toegestaan voor RomsPure: " + u.getHost());
        String fn = RomText.safeFileFromUrl(dlUrl);
        Net.require(!fn.isEmpty() && Files.supported(fn), "Niet-ondersteund bestandsformaat.");
        if (game.file == null || game.file.isEmpty())
            game.file = fn;
        return u.toString();
    }
}
