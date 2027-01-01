package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * Community-curated game metadata from the public pages of
 * LaunchBox GamesDB (gamesdb.launchbox-app.com + images.launchbox-app.com), plus a
 * secret-free persistent disk cache shared across all ROM sources and the Library.
 */
final class LaunchBoxMeta {
    static final String NAME = "LaunchBox";
    static final String BASE = "https://gamesdb.launchbox-app.com";
    static final String IMG_BASE = "https://images.launchbox-app.com/";
    private static final String CACHE_FILE = "meta_cache.json";
    private static final int MAX_CACHE = 500;
    private static final long HIT_TTL_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final long MISS_TTL_MS = 12L * 60L * 60L * 1000L;
    private static final int MAX_READ = 2 * MB;
    private static final long PAUZE_MS = 5L * 60L * 1000L;
    /** After a refusal LaunchBox is left alone until this moment. */
    static volatile long nietVoor;

    /** Maps canonical DuoShop system codes to accepted LaunchBox platform names (lowercased). */
    static final Map<String, Set<String>> PLATFORMS = new LinkedHashMap<>();

    private static void map(String code, String... names) {
        Set<String> set = new LinkedHashSet<>();
        for (String n : names)
            set.add(n.toLowerCase(Locale.ROOT));
        PLATFORMS.put(code, Collections.unmodifiableSet(set));
    }

    static {
        map("NES", "nintendo entertainment system");
        map("FDS", "nintendo famicom disk system", "nintendo entertainment system");
        map("SNES", "super nintendo entertainment system");
        map("Satellaview", "nintendo satellaview", "super nintendo entertainment system");
        map("Sufami", "super nintendo entertainment system");
        map("N64", "nintendo 64");
        map("N64DD", "nintendo 64dd", "nintendo 64");
        map("GC", "nintendo gamecube");
        map("Wii", "nintendo wii");
        map("WiiU", "nintendo wii u");
        map("Switch", "nintendo switch");
        map("GB", "nintendo game boy");
        map("GBC", "nintendo game boy color");
        map("GBA", "nintendo game boy advance");
        map("DS", "nintendo ds");
        map("3DS", "nintendo 3ds");
        map("VB", "nintendo virtual boy");
        map("PokeMini", "nintendo pokemon mini");
        map("PS1", "sony playstation");
        map("PS2", "sony playstation 2");
        map("PS3", "sony playstation 3");
        map("PS4", "sony playstation 4");
        map("PSP", "sony psp", "sony playstation portable");
        map("Vita", "sony playstation vita");
        map("MD", "sega genesis", "sega mega drive");
        map("SMS", "sega master system");
        map("GG", "sega game gear");
        map("32X", "sega 32x");
        map("MegaCD", "sega cd", "sega mega-cd");
        map("Saturn", "sega saturn");
        map("DC", "sega dreamcast");
        map("SG1000", "sega sg-1000");
        map("Pico", "sega pico");
        // Dedicated systems have their own entries. Do not mix the versions of arcade ports.
        map("Model2", "sega model 2");
        map("Model3", "sega model 3");
        map("Atomiswave", "sammy atomiswave");
        map("Naomi", "sega naomi", "arcade");
        map("Naomi2", "sega naomi 2", "sega naomi", "arcade");
        map("PCE", "nec turbografx-16", "pc engine");
        map("PCECD", "nec turbografx-cd", "pc engine cd");
        map("SuperGrafx", "pc engine supergrafx", "nec turbografx-16");
        map("PCFX", "nec pc-fx");
        map("PC98", "nec pc-9801");
        map("A2600", "atari 2600");
        map("A5200", "atari 5200");
        map("A7800", "atari 7800");
        map("A800", "atari 800");
        map("Lynx", "atari lynx");
        map("Jaguar", "atari jaguar");
        map("JaguarCD", "atari jaguar cd");
        map("AtariST", "atari st");
        map("NeoGeo", "snk neo geo aes", "snk neo geo mvs", "arcade");
        map("AES", "snk neo geo aes", "snk neo geo mvs");
        map("NeoCD", "snk neo geo cd");
        map("NGP", "snk neo geo pocket");
        map("NGPC", "snk neo geo pocket color");
        map("WS", "wonderswan", "bandai wonderswan");
        map("WSC", "wonderswan color", "bandai wonderswan color");
        map("3DO", "3do interactive multiplayer");
        map("CDi", "philips cd-i");
        map("Xbox", "microsoft xbox");
        map("Xbox360", "microsoft xbox 360");
        map("MAME", "arcade");
        map("Amiga", "commodore amiga");
        map("CD32", "commodore amiga cd32");
        map("CDTV", "commodore cdtv");
        map("C64", "commodore 64");
        map("VIC20", "commodore vic-20");
        map("Plus4", "commodore plus 4", "commodore 16");
        map("Coleco", "colecovision");
        map("Intellivision", "mattel intellivision");
        map("Vectrex", "gce vectrex");
        map("Odyssey2", "magnavox odyssey 2");
        map("MSX", "microsoft msx");
        map("MSX2", "microsoft msx2", "microsoft msx2+");
        map("ZX", "sinclair zx spectrum");
        map("DOS", "ms-dos");
        map("ScummVM", "ms-dos", "windows");
        map("FMTowns", "fujitsu fm towns marty");
        map("X1", "sharp x1");
        map("X68000", "sharp x68000");
        map("NGage", "nokia n-gage");
        map("Supervision", "watara supervision");
        map("ChannelF", "fairchild channel f");
        map("Arcadia", "emerson arcadia 2001");
        map("SCV", "epoch super cassette vision");
        map("GameCom", "tiger game.com");
        map("BBCMicro", "bbc microcomputer system");
        map("CPC", "amstrad cpc");
        map("Archimedes", "acorn archimedes");
        map("Arduboy", "arduboy");
        map("PV1000", "casio pv-1000");
        map("GameMaster", "hartung game master");
        map("SuperACan", "funtech super acan");
        map("Win", "windows");
        map("Win3", "windows 3.x");
        map("OpenBOR", "openbor");
    }

    static boolean supported(String system) {
        return system != null && PLATFORMS.containsKey(system);
    }

    /** Strict allowlist for LaunchBox GamesDB artwork URLs (flat UUIDs or safe relative subpaths). */
    static boolean picture(String link) {
        if (link == null || !link.startsWith(IMG_BASE))
            return false;
        String tail = link.substring(IMG_BASE.length());
        if (tail.isEmpty() || tail.startsWith("/") || tail.contains("..") || tail.contains("//")
                || tail.contains("\\") || tail.contains("?") || tail.contains("#")
                || tail.matches("(?i).*%(?:2e|2f|5c).*"))
            return false;
        try {
            String dec = Net.decodePercent(tail);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
        } catch (Exception bad) {
            return false;
        }
        return tail.matches("(?i)(?:[A-Za-z0-9_.-]{1,64}/){0,4}[A-Za-z0-9_.-]{3,160}\\.(?:png|jpe?g|webp|gif)");
    }

    private static final Pattern SEARCH_CARD = Pattern.compile(
            "(?s)<a[^>]+href=\"(/games/details/([0-9]{1,9})-[a-z0-9-]{1,180})\"[^>]*>(.*?)</a>"),
            CARD_TITLE_PLAT = Pattern.compile("(?s)<h3[^>]*>(.*?)</h3>\\s*<p[^>]*>(.*?)</p>"),
            CARD_VOTES = Pattern.compile("id=\"totalVotes-[0-9]+\"[^>]*>\\s*([0-9]+)\\s*<"),
            NUXT_DATA = Pattern.compile("(?s)<script[^>]+id=\"__NUXT_DATA__\"[^>]*>(.*?)</script>"),
            VERSION_TAIL = Pattern.compile("(?i)\\s+(?:version|edition)$"),
            CHALLENGE_HTML = Pattern.compile("(?is)cf-browser-verification|cf_chl_opt|/cdn-cgi/challenge-platform"
                    + "|cf-turnstile|checking your browser before accessing|enable javascript and cookies to continue"
                    + "|<title[^>]*>\\s*(?:just a moment|attention required|access denied|403 forbidden|502 bad gateway|503 service unavailable|ddos-guard)");
    static final Pattern HACK_OR_EXTRA = Uitgave.HACK_OR_EXTRA;

    static boolean isChallengeHtml(String html) {
        return html != null && !html.isEmpty() && CHALLENGE_HTML.matcher(html).find();
    }

    private static boolean isSearchPageHtml(String html) {
        if (html == null || html.isEmpty())
            return false;
        if (SEARCH_CARD.matcher(html).find() || NUXT_DATA.matcher(html).find())
            return true;
        String low = html.toLowerCase(Locale.ROOT);
        return low.contains("id=\"__nuxt\"") || low.contains("gamesdb") || low.contains("launchbox");
    }

    /** Parse once. Reject excessive nesting before Android's recursive JSON parser sees the data. */
    private static JSONArray payload(String html) {
        if (html == null || html.isEmpty())
            return null;
        Matcher nm = NUXT_DATA.matcher(html);
        if (!nm.find())
            return null;
        try {
            String body = nm.group(1);
            RomsPure.checkJsonDepth(body, 32);
            return new JSONArray(body);
        } catch (Exception malformed) {
            return null;
        }
    }

    /** The detail page can also contain recommendations. The lookup must return the game
     * that was selected on the results page, even after a redirect on the same origin. */
    private static JSONObject game(JSONArray arr, String path) {
        if (arr == null)
            return null;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null || !o.has("communityRating") || !o.has("gameImages"))
                continue;
            if (path == null)
                return o; // isolated parser tests without a search response
            Object id = deref(arr, o.opt("gameKey"), 0);
            if ((id instanceof Integer || id instanceof Long || id instanceof String)
                    && id.toString().matches("[1-9][0-9]{0,8}") && path.startsWith("/games/details/" + id + "-"))
                return o;
        }
        return null;
    }

    private static String stripEditionWord(String s) {
        return VERSION_TAIL.matcher(s == null ? "" : s.trim()).replaceFirst("").trim();
    }

    private static boolean platformMatches(String system, String rawPlatform) {
        Set<String> allowed = PLATFORMS.get(system);
        if (allowed == null || rawPlatform == null)
            return false;
        return allowed.contains(rawPlatform.trim().toLowerCase(Locale.ROOT));
    }

    private static int titleMatchScore(String wantRaw, String candRaw) {
        String wantClean = Guide.title(wantRaw);
        String candClean = Guide.title(candRaw);
        String wantKey = OwnedRoms.titleKey(wantClean);
        String candKey = OwnedRoms.titleKey(candClean);
        if (wantKey.isEmpty() || candKey.isEmpty())
            return 0;
        if (wantKey.equals(candKey))
            return 1000;
        String wNoVer = OwnedRoms.titleKey(stripEditionWord(wantClean));
        String cNoVer = OwnedRoms.titleKey(stripEditionWord(candClean));
        if (!wNoVer.isEmpty() && wNoVer.equals(cNoVer))
            return 940;
        // Strict sequel-number check so "Super Mario Bros" never matches "Super Mario Bros. 3"
        Set<String> wn = Library.sequelTokens(wantClean);
        Set<String> cn = Library.sequelTokens(candClean);
        if (!wn.equals(cn))
            return 0;
        Set<String> ww = tokens(stripEditionWord(wantClean));
        Set<String> cw = tokens(stripEditionWord(candClean));
        if (ww.isEmpty() || cw.isEmpty())
            return 0;
        int shared = 0;
        for (String w : ww)
            if (cw.contains(w))
                shared++;
        int minSz = Math.min(ww.size(), cw.size());
        int maxSz = Math.max(ww.size(), cw.size());
        if (shared < minSz)
            return 0;
        float ratio = shared / (float) maxSz;
        if (ratio >= 0.85f && (shared >= 2 || (ww.size() == 1 && cw.size() == 1)))
            return Math.round(ratio * 720f);
        return 0;
    }

    private static Set<String> tokens(String raw) {
        String norm = Catalog.searchText(raw);
        Set<String> out = new LinkedHashSet<>();
        for (String w : norm.split("\\s+")) {
            if (w.length() >= 2 && !w.equals("the") && !w.equals("and") && !w.equals("of"))
                out.add(w);
            else if (w.length() == 1 && (Character.isDigit(w.charAt(0))
                    || w.equals("x") || w.equals("y") || w.equals("z")))
                out.add(w);
        }
        return out;
    }

    /** Finds the best canonical LaunchBox detail path (/games/details/<id>-<slug>) for (system, title). */
    static String searchBestPath(String html, String system, String title) {
        if (html == null || html.isEmpty() || !supported(system) || title == null || title.isEmpty())
            return null;
        String bestPath = null;
        int bestScore = 0;
        Matcher cm = SEARCH_CARD.matcher(html);
        while (cm.find()) {
            String path = cm.group(1);
            long dbId = 0;
            try {
                dbId = Long.parseLong(cm.group(2));
            } catch (Exception ignored) {
            }
            String body = cm.group(3);
            Matcher tp = CARD_TITLE_PLAT.matcher(body);
            if (!tp.find())
                continue;
            String cardPlat = BlueRoms.title(tp.group(2));
            if (!platformMatches(system, cardPlat))
                continue;
            String cardTitle = BlueRoms.title(tp.group(1));
            int sc = titleMatchScore(title, cardTitle);
            if (sc <= 0)
                continue;
            if (HACK_OR_EXTRA.matcher(cardTitle).find() && !HACK_OR_EXTRA.matcher(title).find())
                continue;
            // Votes and age only break ties within the same quality of title match.
            sc *= 16;
            if (!cardTitle.contains("(") && !cardTitle.contains("["))
                sc += 80;
            if (body.contains(">Unlicensed<"))
                sc -= 200;
            else if (body.contains(">Released<"))
                sc += 120;
            int votes = 0;
            Matcher vm = CARD_VOTES.matcher(body);
            if (vm.find()) {
                try {
                    votes = Integer.parseInt(vm.group(1));
                } catch (Exception ignored) {
                }
            }
            sc += Math.min(280, votes);
            if (dbId > 0 && dbId < 100000L)
                sc += 35;
            if (sc > bestScore) {
                bestScore = sc;
                bestPath = path;
            }
        }
        return bestPath;
    }

    /** Resolves a single Nuxt devalue index reference (never chasing numeric leaf values). */
    private static Object deref(JSONArray arr, Object ref, int depth) {
        if (depth > 3)
            return null;
        if (!(ref instanceof Integer || ref instanceof Long))
            return ref;
        long idx = ((Number) ref).longValue();
        if (idx < 0 || idx >= arr.length())
            return null;
        Object val = arr.opt((int) idx);
        if (val instanceof JSONArray) {
            JSONArray a = (JSONArray) val;
            if (a.length() == 2 && a.opt(0) instanceof String
                    && (a.opt(1) instanceof Integer || a.opt(1) instanceof Long)) {
                String tag = a.optString(0);
                if ("Reactive".equals(tag) || "ShallowReactive".equals(tag)
                        || "Ref".equals(tag) || "ShallowRef".equals(tag))
                    return deref(arr, a.opt(1), depth + 1);
            }
        }
        return val;
    }

    private static String derefStr(JSONArray arr, JSONObject obj, String key) {
        if (obj == null || !obj.has(key))
            return "";
        Object v = deref(arr, obj.opt(key), 0);
        return v instanceof String ? ((String) v).trim() : "";
    }

    private static double derefNum(JSONArray arr, JSONObject obj, String key) {
        if (obj == null || !obj.has(key))
            return 0.0;
        Object v = deref(arr, obj.opt(key), 0);
        if (v instanceof Number)
            return ((Number) v).doubleValue();
        if (v instanceof String) {
            try {
                return Double.parseDouble(((String) v).trim());
            } catch (Exception ignored) {
            }
        }
        return 0.0;
    }

    private static String joinNames(JSONArray arr, JSONObject obj, String key, int maxItems) {
        if (obj == null || !obj.has(key))
            return "";
        Object listObj = deref(arr, obj.opt(key), 0);
        if (!(listObj instanceof JSONArray))
            return "";
        JSONArray list = (JSONArray) listObj;
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < list.length() && out.size() < maxItems; i++) {
            Object item = deref(arr, list.opt(i), 0);
            if (item instanceof JSONObject) {
                String name = Catalog.clean(derefStr(arr, (JSONObject) item, "name"), 60);
                if (!name.isEmpty() && seen.add(name.toLowerCase(Locale.ROOT)))
                    out.add(name);
            }
        }
        return String.join(", ", out);
    }

    private static int regionRank(String regionName, int pref) {
        if (regionName == null || regionName.isEmpty())
            return 3;
        return RegionPref.rankText("(" + regionName + ")", pref);
    }

    /** Parses a LaunchBox GamesDB detail page's embedded __NUXT_DATA__ JSON into unified BlueRoms.Details. */
    static BlueRoms.Details parseDetails(String html, int regionPref) {
        JSONArray arr = payload(html);
        return parseDetails(arr, game(arr, null), regionPref, false);
    }

    private static BlueRoms.Details parseDetails(JSONArray arr, JSONObject gameObj, int regionPref, boolean arcade) {
        if (gameObj == null)
            return null;
        String genre = joinNames(arr, gameObj, "gameGenres", 3);
        String developer = joinNames(arr, gameObj, "gameDevelopers", 2);
        String publisher = joinNames(arr, gameObj, "gamePublishers", 2);
        String rawDate = derefStr(arr, gameObj, "releaseDate");
        if (rawDate.length() > 10)
            rawDate = rawDate.substring(0, 10);
        if (!rawDate.matches("[0-9]{4}(?:-[0-9]{2}-[0-9]{2})?"))
            rawDate = "";
        if (rawDate.isEmpty()) {
            int yr = (int) Math.round(derefNum(arr, gameObj, "releaseYear"));
            if (yr >= 1970 && yr <= 2040)
                rawDate = Integer.toString(yr);
        }

        double rating5 = derefNum(arr, gameObj, "communityRating");
        int votes = (int) Math.round(derefNum(arr, gameObj, "totalVotes"));
        String score = "";
        if (rating5 > 0.0 && rating5 <= 5.05 && votes >= 3) {
            double s10 = Math.max(0.0, Math.min(10.0, rating5 * 2.0));
            score = String.format(Locale.US, "%.1f", s10);
        }

        String overview = Catalog.clean(derefStr(arr, gameObj, "overview"), 600);

        List<String[]> frontBoxes = new ArrayList<>();
        List<String[]> flyers = new ArrayList<>();
        List<String[]> backBoxes = new ArrayList<>();
        List<String[]> mediaArt = new ArrayList<>();
        List<String> gameplayShots = new ArrayList<>();
        List<String> titleShots = new ArrayList<>();
        Set<String> seenImgs = new HashSet<>();

        Object imgsObj = deref(arr, gameObj.opt("gameImages"), 0);
        if (imgsObj instanceof JSONArray) {
            JSONArray imgs = (JSONArray) imgsObj;
            for (int i = 0; i < imgs.length(); i++) {
                Object entry = deref(arr, imgs.opt(i), 0);
                if (!(entry instanceof JSONObject))
                    continue;
                JSONObject img = (JSONObject) entry;
                String file = derefStr(arr, img, "imageFileName");
                if (file.isEmpty())
                    continue;
                String url = IMG_BASE + (file.startsWith("/") ? file.substring(1) : file);
                if (!picture(url) || !seenImgs.add(url))
                    continue;
                String type = derefStr(arr, img, "imageTypeName");
                String reg = derefStr(arr, img, "regionName");
                String lowType = type.toLowerCase(Locale.ROOT);
                if (lowType.equals("box - front") || lowType.equals("box - front - reconstructed")) {
                    frontBoxes.add(new String[] {url, reg, lowType.contains("reconstructed") ? "1" : "0"});
                } else if (arcade && lowType.equals("advertisement flyer - front")) {
                    flyers.add(new String[] {url, reg, "0"});
                } else if (lowType.equals("box - back") || lowType.equals("box - back - reconstructed")) {
                    backBoxes.add(new String[] {url, reg, lowType.contains("reconstructed") ? "1" : "0"});
                } else if (lowType.startsWith("cart -") || lowType.equals("disc")) {
                    mediaArt.add(new String[] {url, reg, "0"});
                } else if (lowType.equals("screenshot - gameplay")) {
                    if (gameplayShots.size() < 8)
                        gameplayShots.add(url);
                } else if (lowType.equals("screenshot - game title") || lowType.equals("screenshot - game select")) {
                    if (titleShots.size() < 4)
                        titleShots.add(url);
                }
            }
        }

        Comparator<String[]> byPref = Comparator
                .comparingInt((String[] a) -> "0".equals(a[2]) ? 0 : 1)
                .thenComparingInt(a -> regionRank(a[1], regionPref));
        frontBoxes.sort(byPref);
        backBoxes.sort(byPref);
        mediaArt.sort(byPref);

        List<String> covers = new ArrayList<>();
        Map<String, String> soort = new HashMap<>();
        if (!frontBoxes.isEmpty()) {
            String u = frontBoxes.get(0)[0];
            covers.add(u);
            soort.put(u, Fotos.VOOR);
        } else if (!flyers.isEmpty()) {
            // Cabinets often have no retail box. Use a matching front flyer, never fan art.
            flyers.sort(byPref);
            String u = flyers.get(0)[0];
            covers.add(u);
            soort.put(u, Fotos.FLYER);
        }
        if (!backBoxes.isEmpty()) {
            String u = backBoxes.get(0)[0];
            covers.add(u);
            soort.put(u, Fotos.ACHTER);
        }
        if (!mediaArt.isEmpty()) {
            String u = mediaArt.get(0)[0];
            covers.add(u);
            soort.put(u, Fotos.SPEL);
        }
        for (int i = 1; i < frontBoxes.size() && covers.size() < 6; i++) {
            String u = frontBoxes.get(i)[0];
            covers.add(u);
            soort.put(u, Fotos.VOOR);
        }

        List<String> shots = new ArrayList<>(gameplayShots);
        if (shots.size() < 2) {
            for (String u : titleShots) {
                if (shots.size() >= 6)
                    break;
                shots.add(u);
            }
        }

        if (genre.isEmpty() && developer.isEmpty() && publisher.isEmpty()
                && rawDate.isEmpty() && score.isEmpty() && covers.isEmpty() && shots.isEmpty())
            return null;

        BlueRoms.Details d = new BlueRoms.Details(
                genre, developer, publisher, score, rawDate, "",
                "", "", "", "", "", 0L,
                Collections.emptyList(), covers, shots, Collections.emptyList());
        d.soort.putAll(soort);
        for (String[] art : frontBoxes)
            if (covers.contains(art[0]) && !art[1].isEmpty())
                d.coverRegions.put(art[0], art[1]);
        d.overview = overview;
        d.thema = Decor.thema(genre, overview);
        return d;
    }

    /** Live lookup on LaunchBox GamesDB (zero API key, strict host allowlist). */
    static BlueRoms.Details lookup(Net net, String system, String title) throws Exception {
        return lookup(net, system, title, RegionPref.AUTO);
    }

    static BlueRoms.Details lookup(Net net, String system, String title, int regionPref) throws Exception {
        if (net == null || !supported(system) || title == null)
            return null;
        String q = BlueRoms.query(stripEditionWord(Guide.title(title)));
        if (q.length() < 2)
            return null;
        // a pause is a failed question, never "no data"
        if (System.currentTimeMillis() < nietVoor)
            throw new IOException("LaunchBox is even niet bereikbaar.");
        Web web = new Web(net, Web.BROWSER_UA, h -> "gamesdb.launchbox-app.com".equals(h));
        Web.Response searchResp = requestPage(web, BASE + "/games/results/" + RomSources.enc(q), null);
        if (!gevonden(searchResp.status))
            return null;
        if (isChallengeHtml(searchResp.body) || !isSearchPageHtml(searchResp.body)) {
            nietVoor = System.currentTimeMillis() + PAUZE_MS;
            throw new IOException("LaunchBox zoekpagina-indeling niet herkend.");
        }
        String detailPath = searchBestPath(searchResp.body, system, title);
        if (detailPath == null)
            return null;
        Web.Response detailResp = requestPage(web, BASE + detailPath, BASE + "/games/results/" + RomSources.enc(q));
        if (!gevonden(detailResp.status))
            return null;
        JSONArray data = isChallengeHtml(detailResp.body) ? null : payload(detailResp.body);
        JSONObject selected = game(data, detailPath);
        if (selected == null && game(data, null) == null) {
            nietVoor = System.currentTimeMillis() + PAUZE_MS;
            throw new IOException("LaunchBox detailpagina-indeling niet herkend.");
        }
        Object platform = selected == null ? null : deref(data, selected.opt("platform"), 0);
        String actual = derefStr(data, selected, "name");
        if (!(platform instanceof JSONObject) || !platformMatches(system, derefStr(data, (JSONObject) platform, "name"))
                || titleMatchScore(title, actual) <= 0
                || (HACK_OR_EXTRA.matcher(actual).find() && !HACK_OR_EXTRA.matcher(title).find()))
            throw new IOException("Deze LaunchBox-pagina hoort niet bij het gekozen spel of systeem.");
        boolean arcade = "Model2".equals(system) || "Model3".equals(system) || "MAME".equals(system)
                || "Naomi".equals(system) || "Naomi2".equals(system) || "Atomiswave".equals(system);
        return parseDetails(data, selected, regionPref, arcade);
    }

    private static Web.Response requestPage(Web web, String url, String referer) throws Exception {
        try {
            return web.get(url, referer, MAX_READ);
        } catch (Net.Problem rejected) {
            // A rejected verification page is a provider pause, never cache it as an absent game.
            nietVoor = System.currentTimeMillis() + PAUZE_MS;
            throw rejected;
        }
    }

    /** True for an answer, false for "not found"; anything else failed and says nothing about the game. */
    private static boolean gevonden(int status) throws IOException {
        if (status == 200) {
            nietVoor = 0L;
            return true;
        }
        if (status == 404)
            return false;
        if (status == 429 || status == 403 || status == 503)
            nietVoor = System.currentTimeMillis() + PAUZE_MS;
        throw new IOException("LaunchBox antwoordde met HTTP " + status + ".");
    }

    // ---- Persistent secret-free on-disk metadata cache (meta_cache.json) ----

    private static JSONObject diskCache;
    private static boolean diskDirty;

    private static synchronized JSONObject loadCache(Context app) {
        if (diskCache != null)
            return diskCache;
        if (app == null)
            return new JSONObject();
        File f = new File(app.getFilesDir(), CACHE_FILE);
        if (!f.isFile()) {
            diskCache = new JSONObject();
            return diskCache;
        }
        try {
            byte[] raw = new AtomicFile(f).readFully();
            diskCache = new JSONObject(new String(raw, StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            diskCache = new JSONObject();
        }
        return diskCache;
    }

    static BlueRoms.Details getCached(Context app, String key) {
        return getCached(app, key, -1);
    }

    /** A fresh hit; one made under another region preference counts as expired (-1: any region). */
    static synchronized BlueRoms.Details getCached(Context app, String key, int regionPref) {
        if (app == null || key == null || key.isEmpty())
            return null;
        JSONObject all = loadCache(app);
        JSONObject o = all.optJSONObject(key);
        if (o == null)
            return null;
        long now = System.currentTimeMillis();
        long ts = o.optLong("ts", 0L);
        if (o.optBoolean("miss", false))
            return null;
        if (ts > 0 && now - ts > HIT_TTL_MS)
            return null;
        // files from before this field count for every region
        if (regionPref >= 0 && o.has("regio") && o.optInt("regio") != regionPref)
            return null;
        return fromJson(o);
    }

    /** A kept hit however old, for when the network fails. */
    static synchronized BlueRoms.Details getOud(Context app, String key) {
        if (app == null || key == null || key.isEmpty())
            return null;
        JSONObject o = loadCache(app).optJSONObject(key);
        return o == null || o.optBoolean("miss", false) ? null : fromJson(o);
    }

    static synchronized boolean isCachedMiss(Context app, String key) {
        if (app == null || key == null || key.isEmpty())
            return false;
        JSONObject o = loadCache(app).optJSONObject(key);
        if (o == null || !o.optBoolean("miss", false))
            return false;
        return System.currentTimeMillis() - o.optLong("ts", 0L) < MISS_TTL_MS;
    }

    static void putCached(Context app, String key, BlueRoms.Details d) {
        putCached(app, key, d, -1);
    }

    static synchronized void putCached(Context app, String key, BlueRoms.Details d, int regionPref) {
        if (app == null || key == null || key.isEmpty() || d == null)
            return;
        try {
            JSONObject all = loadCache(app);
            JSONObject hit = toJson(d);
            if (regionPref >= 0)
                hit.put("regio", regionPref);
            all.put(key, hit);
            evictIfNeeded(all);
            diskDirty = true;
            flush(app);
        } catch (Exception ignored) {
        }
    }

    static synchronized void putMiss(Context app, String key) {
        if (app == null || key == null || key.isEmpty())
            return;
        try {
            JSONObject all = loadCache(app);
            if (all.optJSONObject(key) != null && !all.optJSONObject(key).optBoolean("miss", false))
                return; // Never overwrite a real hit with a miss
            all.put(key, new JSONObject().put("miss", true).put("ts", System.currentTimeMillis()));
            evictIfNeeded(all);
            diskDirty = true;
            flush(app);
        } catch (Exception ignored) {
        }
    }

    static synchronized void clearMemoryCache() {
        nietVoor = 0L;
        diskCache = null;
        diskDirty = false;
    }

    private static void evictIfNeeded(JSONObject all) {
        if (all.length() <= MAX_CACHE)
            return;
        List<Map.Entry<String, Long>> items = new ArrayList<>();
        Iterator<String> it = all.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject o = all.optJSONObject(k);
            boolean miss = o != null && o.optBoolean("miss", false);
            long ts = o == null ? 0L : o.optLong("ts", 0L);
            // Evict misses first, then oldest hits
            items.add(new AbstractMap.SimpleEntry<>(k, miss ? ts - (1L << 40) : ts));
        }
        items.sort(Comparator.comparingLong(Map.Entry::getValue));
        int drop = all.length() - (MAX_CACHE - 50);
        for (int i = 0; i < drop && i < items.size(); i++)
            all.remove(items.get(i).getKey());
    }

    private static void flush(Context app) {
        if (!diskDirty || app == null || diskCache == null)
            return;
        diskDirty = false;
        AtomicFile af = new AtomicFile(new File(app.getFilesDir(), CACHE_FILE));
        FileOutputStream fos = null;
        try {
            fos = af.startWrite();
            fos.write(diskCache.toString().getBytes(StandardCharsets.UTF_8));
            af.finishWrite(fos);
        } catch (Exception e) {
            if (fos != null)
                af.failWrite(fos);
        }
    }

    private static JSONObject toJson(BlueRoms.Details d) throws JSONException {
        JSONObject o = new JSONObject();
        o.put("ts", System.currentTimeMillis());
        o.put("genre", d.genre);
        o.put("dev", d.developer);
        o.put("pub", d.publisher);
        o.put("score", d.score);
        o.put("date", d.date);
        o.put("emu", d.emulator);
        o.put("overview", d.overview == null ? "" : d.overview);
        o.put("thema", d.thema == null ? "" : d.thema);
        JSONArray covs = new JSONArray();
        for (String c : d.covers)
            covs.put(c);
        o.put("covers", covs);
        JSONArray shots = new JSONArray();
        for (String s : d.screenshots)
            shots.put(s);
        o.put("shots", shots);
        JSONObject soort = new JSONObject();
        for (Map.Entry<String, String> e : d.soort.entrySet())
            soort.put(e.getKey(), e.getValue());
        o.put("soort", soort);
        o.put("coverRegions", new JSONObject(d.coverRegions));
        return o;
    }

    private static BlueRoms.Details fromJson(JSONObject o) {
        List<String> covers = new ArrayList<>();
        JSONArray ca = o.optJSONArray("covers");
        if (ca != null)
            for (int i = 0; i < ca.length(); i++) {
                String u = ca.optString(i, "");
                if (!u.isEmpty())
                    covers.add(u);
            }
        List<String> shots = new ArrayList<>();
        JSONArray sa = o.optJSONArray("shots");
        if (sa != null)
            for (int i = 0; i < sa.length(); i++) {
                String u = sa.optString(i, "");
                if (!u.isEmpty())
                    shots.add(u);
            }
        BlueRoms.Details d = new BlueRoms.Details(
                o.optString("genre", ""),
                o.optString("dev", ""),
                o.optString("pub", ""),
                o.optString("score", ""),
                o.optString("date", ""),
                "",
                "", "", "", "",
                o.optString("emu", ""),
                0L,
                Collections.emptyList(),
                covers,
                shots,
                Collections.emptyList());
        d.overview = o.optString("overview", "");
        d.thema = o.optString("thema", "");
        d.bewaard = true;
        JSONObject regions = o.optJSONObject("coverRegions");
        if (regions != null)
            for (String url : covers)
                if (regions.has(url))
                    d.coverRegions.put(url, regions.optString(url, ""));
        JSONObject soort = o.optJSONObject("soort");
        if (soort != null) {
            Iterator<String> it = soort.keys();
            while (it.hasNext()) {
                String k = it.next();
                String v = soort.optString(k, "");
                if (!v.isEmpty())
                    d.soort.put(k, v);
            }
        }
        return d;
    }
}
