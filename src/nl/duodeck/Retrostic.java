package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

/**
 * Live browse/search on Retrostic (existing systems with an ES-DE folder).
 * Uses strict host validation, zero anti-bot bypasses, and lazy direct ZIP HTTPS resolution
 * exclusively when the user explicitly confirms a download.
 */
final class Retrostic {
    static final String TYPE = "retrostic", ID = TYPE + ":", NAME = "Retrostic",
            BASE = "https://www.retrostic.com", DL_HOST = "downloads.retrostic.com";
    static final String DESC = "Klassieke thuisconsoles, arcades en computers.";
    static final int MAX_RESULTS = 48, MAX_READ = 2 * MB;
    static final Map<String, String> PLATFORMS, SCOPES;
    static {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("nes", "NES");
        p.put("snes", "SNES");
        p.put("n64", "N64");
        p.put("gb", "GB");
        p.put("gbc", "GBC");
        p.put("gba", "GBA");
        p.put("nds", "DS");
        p.put("gamecube", "GC");
        p.put("wii", "Wii");
        p.put("ps-1", "PS1");
        p.put("ps-2", "PS2");
        p.put("ps-3", "PS3");
        p.put("psp", "PSP");
        p.put("megadrive", "MD");
        p.put("saturn", "Saturn");
        p.put("dreamcast", "DC");
        p.put("master-system", "SMS");
        p.put("game-gear", "GG");
        p.put("sega-32x", "32X");
        p.put("mame", "MAME");
        p.put("neo-geo", "NeoGeo");
        p.put("turbografx16", "PCE");
        p.put("atari-2600", "A2600");
        p.put("atari-5200", "A5200");
        p.put("atari-7800", "A7800");
        p.put("atari-lynx", "Lynx");
        p.put("3do", "3DO");
        p.put("bbc-micro", "BBCMicro");
        p.put("atari-jaguar", "Jaguar");
        p.put("atari-st", "AtariST");
        p.put("cd-i", "CDi");
        p.put("cps-1", "CPS1");
        p.put("cps-2", "CPS2");
        p.put("cps-3", "CPS3");
        p.put("naomi", "Naomi");
        p.put("neo-geo-pocket", "NGP");
        p.put("sharp-x68000", "X68000");
        p.put("virtual-boy", "VB");
        p.put("wonderswan", "WS");
        p.put("wonderswan-color", "WSC");
        p.put("zx-spectrum", "ZX");
        PLATFORMS = Collections.unmodifiableMap(p);
        Map<String, String> s = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : p.entrySet())
            s.putIfAbsent(e.getValue(), e.getKey());
        SCOPES = Collections.unmodifiableMap(s);
    }

    static boolean is(String type) {
        return TYPE.equals(type);
    }
    static boolean is(Source source) {
        return source != null && is(source.type);
    }
    static Source source() throws Exception {
        return new Source(new JSONObject().put("type", TYPE).put("name", NAME));
    }
    static boolean supported(String system) {
        return SCOPES.containsKey(system) && Systems.hasFolder(system);
    }
    static boolean isApiHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return "www.retrostic.com".equals(h) || "retrostic.com".equals(h);
    }
    static boolean isDownloadHost(String host) {
        return host != null && DL_HOST.equalsIgnoreCase(host);
    }
    static boolean picture(String link) {
        if (link == null || !link.startsWith(BASE + "/img/"))
            return false;
        String tail = link.substring(BASE.length());
        if (tail.contains("..") || tail.contains("?") || tail.contains("spinner")
                || tail.matches("(?i).*%(?:2e|2f|5c).*"))
            return false;
        try {
            String dec = decodePercent(tail);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
        } catch (Exception bad) {
            return false;
        }
        return tail.matches("(?i)/img/[A-Za-z0-9_./%()-]{1,220}\\.(?:png|jpe?g|webp|gif)");
    }

    static final class Offer {
        final String title, system, consoleSlug, romSlug, cover, region;
        Offer(String title, String system, String consoleSlug, String romSlug, String cover, String region) {
            this.title = title;
            this.system = system;
            this.consoleSlug = consoleSlug;
            this.romSlug = romSlug;
            this.cover = cover == null ? "" : cover;
            this.region = region == null ? "" : region;
        }
        String identity() {
            return consoleSlug + "/" + romSlug;
        }
        Game game() {
            Game g = new Game(title, system, NAME);
            g.retrostic = this;
            g.picture = cover;
            if (region != null && !region.isEmpty())
                g.region = region;
            g.description = "Retrostic · " + Systems.label(system)
                    + (region != null && !region.isEmpty() ? " · " + region : "");
            g.offer = new RomSources.Offer(TYPE, title, system, identity(), "", 0, "", cover,
                    g.region, "", g.description, "", "", "");
            return g;
        }
    }

    static final Pattern ROW = Pattern.compile("(?s)<tr\\b[^>]*itemtype=\"https://schema\\.org/VideoGame\"[^>]*>(.*?)</tr>"),
            PLAIN_ROW = Pattern.compile("(?s)<tr\\b[^>]*>(.*?)</tr>"),
            HREF = Pattern.compile("href=\"(?:https://www\\.retrostic\\.com)?/roms/([a-z0-9-]+)/([a-z0-9-]+-[0-9]{1,10})\""),
            NAME_TAG = Pattern.compile("(?s)itemprop=\"name\"[^>]*>([^<]{1,180})<"),
            PLAIN_TITLE = Pattern.compile("(?s)<td[^>]*>\\s*<a[^>]*>([^<]{1,180})</a>\\s*</td>"),
            IMG_SRC = Pattern.compile("(?:data-)?src=\"(/img/[^\"]{1,220}\\.(?:png|jpe?g|webp|gif))\""),
            REGION = Pattern.compile("itemprop=\"gameLocation\"\\s+content=\"([A-Za-z0-9 ,/-]{1,24})\""),
            SESSION = Pattern.compile("name=\"session\"\\s+value=\"([A-Za-z0-9_-]{4,80})\""),
            DIRECT_DL = Pattern.compile("(https://downloads\\.retrostic\\.com/roms/[^\"'<>]{1,500}\\.(?:zip|7z|nes|sfc|smc|z64|n64|gb|gbc|gba|nds|iso|chd|bin|pbp|cso))",
                    Pattern.CASE_INSENSITIVE);

    static String getHtml(Net net, String url) throws Exception {
        java.net.URI u = https(url);
        require(isApiHost(u.getHost()), "Onbekend Retrostic-adres.");
        Web web = new Web(net, Net.USER_AGENT, Retrostic::isApiHost);
        Web.Response r = web.get(url, null, MAX_READ);
        require(r.status == 200, "Retrostic tijdelijk niet beschikbaar (HTTP " + r.status + ").");
        require(r.type.contains("html"), "Onverwacht antwoord van Retrostic.");
        return r.body;
    }

    static List<Offer> parse(String html, String scope) {
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher rm = ROW.matcher(html);
        while (rm.find() && out.size() < MAX_RESULTS) {
            String block = rm.group(1);
            Matcher hm = HREF.matcher(block);
            if (!hm.find())
                continue;
            String slug = hm.group(1), romSlug = hm.group(2);
            String sys = PLATFORMS.get(slug);
            if (sys == null || !Systems.hasFolder(sys)
                    || (scope != null && !scope.isEmpty() && !scope.equals(sys)))
                continue;
            String id = slug + "/" + romSlug;
            if (!seen.add(id))
                continue;
            Matcher nm = NAME_TAG.matcher(block);
            if (!nm.find())
                continue;
            String title = BlueRoms.title(nm.group(1));
            if (title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*"))
                continue;
            String cover = "";
            Matcher im = IMG_SRC.matcher(block);
            while (im.find()) {
                String cand = HexRom.encodePathSpaces(BASE + im.group(1));
                if (picture(cand)) {
                    cover = cand;
                    break;
                }
            }
            String reg = "";
            Matcher rgm = REGION.matcher(block);
            if (rgm.find()) {
                String r = rgm.group(1).trim();
                reg = r.replaceAll("(?i)\\bUS\\b", "USA")
                        .replaceAll("(?i)\\bEU\\b", "Europe")
                        .replaceAll("(?i)\\bJP\\b", "Japan");
            } else {
                String parsedReg = Guide.parseRegion(title);
                if (!"—".equals(parsedReg))
                    reg = parsedReg;
            }
            out.add(new Offer(title, sys, slug, romSlug, cover, reg));
        }
        // Search results now use a plain table (title in the third cell, thumbnail in src=), while browse
        // pages still carry schema.org rows. Accept both shapes without double-counting.
        Matcher pm = PLAIN_ROW.matcher(html);
        while (pm.find() && out.size() < MAX_RESULTS) {
            String block = pm.group(1);
            Matcher hm = HREF.matcher(block);
            if (!hm.find())
                continue;
            String slug = hm.group(1), romSlug = hm.group(2);
            String sys = PLATFORMS.get(slug);
            if (sys == null || !Systems.hasFolder(sys)
                    || (scope != null && !scope.isEmpty() && !scope.equals(sys)))
                continue;
            String id = slug + "/" + romSlug;
            if (!seen.add(id))
                continue;
            Matcher nm = PLAIN_TITLE.matcher(block);
            if (!nm.find())
                continue;
            String title = BlueRoms.title(nm.group(1));
            if (title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*"))
                continue;
            String cover = "";
            Matcher im = IMG_SRC.matcher(block);
            while (im.find()) {
                String cand = HexRom.encodePathSpaces(BASE + im.group(1));
                if (picture(cand)) {
                    cover = cand;
                    break;
                }
            }
            String parsedReg = Guide.parseRegion(title);
            out.add(new Offer(title, sys, slug, romSlug, cover, "—".equals(parsedReg) ? "" : parsedReg));
        }
        return out;
    }

    static List<Game> fetch(Net net, String query, String scope) throws Exception {
        return fetch(net, query, scope, 1);
    }

    static List<Game> fetch(Net net, String query, String scope, int page) throws Exception {
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        if (!q.isEmpty()) {
            return SourcePage.search(net, TYPE, q,
                    scope == null || scope.isEmpty() ? null : Collections.singletonList(scope), page).games;
        }
        return browse(net, scope, page).games;
    }

    private static final Pattern PAGE_LINK = Pattern.compile(
            "(?i)<a\\b[^>]{0,800}?\\shref\\s*=\\s*([\"'])(?:https://www\\.retrostic\\.com)?"
                    + "(/roms/[a-z0-9-]+/page/[1-9][0-9]{0,4})/?\\1");

    static boolean hasNext(String html, String path, int page) {
        String next = path + "/page/" + (page + 1);
        Matcher links = PAGE_LINK.matcher(html);
        while (links.find())
            if (next.equals(links.group(2)))
                return true;
        return false;
    }

    /** The last list has no link to another page, even on smaller consoles with only a few games. */
    static SourcePage browse(Net net, String scope, int page) throws Exception {
        String slug = scope != null && !scope.isEmpty() ? SCOPES.get(scope) : "n64";
        if (slug == null || page < 1 || page > 10000)
            return new SourcePage(Collections.emptyList(), null);
        String path = "/roms/" + slug;
        String html = getHtml(net, BASE + path + (page > 1 ? "/page/" + page : ""));
        List<Game> out = new ArrayList<>();
        for (Offer o : parse(html, scope))
            out.add(o.game());
        boolean more = page < 10000 && !out.isEmpty() && hasNext(html, path, page);
        return new SourcePage(out, more ? new SourcePage.Cursor(page + 1, 0) : null);
    }

    static List<Game> browseMany(Net net, String query, List<String> targets, int page, ExecutorService pool)
            throws Exception {
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        if (!q.isEmpty()) {
            return SourcePage.search(net, TYPE, q,
                    targets == null || targets.isEmpty() ? null : targets, page).games;
        }
        if (targets == null || targets.isEmpty())
            return Collections.emptyList();
        if (targets.size() == 1)
            return fetch(net, "", targets.get(0), page);
        // Classic retro spotlight order (fills consoles BlueRoms doesn't have first, plus popular classics!)
        List<String> preferred = Arrays.asList("NES", "GB", "GBC", "N64", "SNES", "GBA", "PS1", "DS");
        List<String> pick = new ArrayList<>();
        for (String p : preferred)
            if (targets.contains(p) && supported(p) && pick.size() < 4)
                pick.add(p);
        for (String t : targets)
            if (supported(t) && !pick.contains(t) && pick.size() < 4)
                pick.add(t);
        return RomSources.browseBuckets(pick, MAX_RESULTS, pool, sys -> fetch(net, "", sys, page));
    }

    /** Resolves one verified direct HTTPS ROM file URL from Retrostic on explicit download (cookie-aware). */
    static String resolveDownload(Net net, Game g) throws Exception {
        require(g != null && g.retrostic != null, "Geen geldige Retrostic-uitgave.");
        Offer o = g.retrostic;
        require(o.consoleSlug.matches("[a-z0-9-]+") && o.romSlug.matches("[a-z0-9-]+-[0-9]{1,10}"),
                "Ongeldig Retrostic-speladres.");
        String gamePage = BASE + "/roms/" + o.consoleSlug + "/" + o.romSlug;
        Web web = new Web(net, Net.USER_AGENT, Retrostic::isApiHost);
        Web.Response pageReply = web.get(gamePage, null, MAX_READ);
        require(pageReply.status == 200, "Retrostic tijdelijk niet beschikbaar (HTTP " + pageReply.status + ").");
        require(pageReply.type.contains("html"), "Onverwacht antwoord van Retrostic.");
        Matcher sm = SESSION.matcher(pageReply.body);
        require(sm.find(), "Downloadsessie bij Retrostic ontbreekt.");
        String session = sm.group(1);
        String form = "rom_url=" + enc(o.romSlug) + "&console_url=" + enc(o.consoleSlug)
                + "&session=" + enc(session);
        Web.Response dlReply = web.postForm(gamePage + "/download", form, gamePage, MAX_READ);
        require(dlReply.status == 200, "Retrostic kon de downloadlink niet aanmaken (HTTP " + dlReply.status + ").");
        Matcher dm = DIRECT_DL.matcher(dlReply.body);
        require(dm.find(), "Geen directe downloadlink gevonden bij Retrostic.");
        String direct = RomText.encodePathSpaces(dm.group(1));
        java.net.URI checked = https(direct);
        require(DL_HOST.equalsIgnoreCase(checked.getHost()), "Onbekende downloadserver van Retrostic.");
        Box.magnet(direct); // Validates direct HTTPS + supported ROM/ZIP extension!
        String fn = RomText.safeFileFromUrl(direct);
        if (!fn.isEmpty())
            g.file = fn;
        return direct;
    }
}
