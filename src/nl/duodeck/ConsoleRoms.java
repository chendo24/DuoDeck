package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

/**
 * Live browse/search on ConsoleROMs (37 retro consoles with direct HTTPS ZIP archives).
 * Uses strict host validation, zero anti-bot bypasses, and lazy direct ZIP resolution
 * exclusively when the user explicitly confirms a download.
 */
final class ConsoleRoms {
    static final String TYPE = "consoleroms", ID = TYPE + ":", NAME = "ConsoleROMs",
            BASE = "https://www.consoleroms.com", DL_HOST = "downloads.consoleroms.com";
    static final String DESC = "37 retro consoles met directe ZIP-archieven.";
    static final int MAX_RESULTS = 48, MAX_READ = 2 * MB;
    static final Map<String, String> PLATFORMS, SCOPES;
    static {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("gba", "GBA");
        p.put("gbc", "GBC");
        p.put("gb", "GB");
        p.put("nds", "DS");
        p.put("n64", "N64");
        p.put("snes", "SNES");
        p.put("nes", "NES");
        p.put("famicom", "FDS");
        p.put("gamecube", "GC");
        p.put("wii", "Wii");
        p.put("virtual-boy", "VB");
        p.put("psx", "PS1");
        p.put("ps2", "PS2");
        p.put("ps3", "PS3");
        p.put("psp", "PSP");
        p.put("sega-genesis", "MD");
        p.put("sega-master-system", "SMS");
        p.put("sega-game-gear", "GG");
        p.put("sega-32x", "32X");
        p.put("sega-cd", "MegaCD");
        p.put("sega-saturn", "Saturn");
        p.put("sega-dreamcast", "DC");
        p.put("mame", "MAME");
        p.put("new-geo", "NeoGeo"); // ConsoleROMs's live URL is literally /roms/new-geo
        p.put("neo-geo", "NeoGeo"); // Parse alias in case ConsoleROMs ever adds /roms/neo-geo
        p.put("neo-geo-pocket", "NGP");
        p.put("turbografx16", "PCE");
        p.put("atari-2600", "A2600");
        p.put("atari-5200", "A5200");
        p.put("atari-7800", "A7800");
        p.put("atari-lynx", "Lynx");
        p.put("atari-jaguar", "Jaguar");
        p.put("wonderswan", "WS");
        p.put("wonderswan-color", "WSC");
        p.put("amiga", "Amiga");
        p.put("3do", "3DO");
        p.put("dos", "DOS");
        p.put("scummvm", "ScummVM");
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
        return "www.consoleroms.com".equals(h) || "consoleroms.com".equals(h);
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
        final String title, system, consoleSlug, romSlug, cover;
        Offer(String title, String system, String consoleSlug, String romSlug, String cover) {
            this.title = title;
            this.system = system;
            this.consoleSlug = consoleSlug;
            this.romSlug = romSlug;
            this.cover = cover == null ? "" : cover;
        }
        String identity() {
            return consoleSlug + "/" + romSlug;
        }
        Game game() {
            Game g = new Game(title, system, NAME);
            g.consoleroms = this;
            g.picture = cover;
            g.description = "ConsoleROMs · " + Systems.label(system);
            g.offer = new RomSources.Offer(TYPE, title, system, identity(), "", 0, "", cover,
                    "—", "", g.description, "", "", "");
            return g;
        }
    }

    static final Pattern CARD = Pattern.compile("(?s)<div class=\"thumbnail-home\">(.*?)</a>\\s*</div>"),
            HREF = Pattern.compile("href=\"(?:https://www\\.consoleroms\\.com)?/roms/([a-z0-9-]+)/([a-z0-9-]+)\""),
            IMG_SRC = Pattern.compile("<img[^>]+src=\"(https://www\\.consoleroms\\.com/img/[^\"]{1,220}\\.(?:png|jpe?g|webp|gif))\""),
            IMG_ALT = Pattern.compile("<img[^>]+alt=\"([^\"]{1,180})\""),
            DIRECT_DL = Pattern.compile(
                    "(https://downloads\\.consoleroms\\.com/roms/[^\"'<>]{1,500}\\.(?:zip|7z|nes|sfc|smc|z64|n64|gb|gbc|gba|nds|iso|chd|bin|pbp|cso))",
                    Pattern.CASE_INSENSITIVE);

    static String getHtml(Net net, String url) throws Exception {
        java.net.URI u = https(url);
        require(isApiHost(u.getHost()), "Onbekend ConsoleROMs-adres.");
        Web web = new Web(net, Net.USER_AGENT, ConsoleRoms::isApiHost);
        Web.Response r = web.get(url, null, MAX_READ);
        require(r.status == 200, "ConsoleROMs tijdelijk niet beschikbaar (HTTP " + r.status + ").");
        require(r.type.contains("html"), "Onverwacht antwoord van ConsoleROMs.");
        return r.body;
    }

    static String titleFromSlug(String slug) {
        String[] parts = slug.split("-");
        StringBuilder sb = new StringBuilder();
        for (String w : parts) {
            if (w.isEmpty())
                continue;
            if (sb.length() > 0)
                sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    static List<Offer> parse(String html, String scope) {
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher cm = CARD.matcher(html);
        while (cm.find() && out.size() < MAX_RESULTS) {
            String block = cm.group(1);
            Matcher hm = HREF.matcher(block);
            if (!hm.find())
                continue;
            String slug = hm.group(1), romSlug = hm.group(2);
            String sys = PLATFORMS.get(slug);
            if (sys == null || !Systems.hasFolder(sys))
                continue;
            if (scope != null && !scope.isEmpty() && !scope.equals(sys))
                continue;
            String id = slug + "/" + romSlug;
            if (!seen.add(id))
                continue;
            String title = "";
            Matcher am = IMG_ALT.matcher(block);
            if (am.find())
                title = BlueRoms.title(am.group(1));
            if (title.isEmpty())
                title = titleFromSlug(romSlug);
            if (title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*"))
                continue;
            String cover = "";
            Matcher im = IMG_SRC.matcher(block);
            while (im.find()) {
                String cand = HexRom.encodePathSpaces(im.group(1));
                if (picture(cand)) {
                    cover = cand;
                    break;
                }
            }
            out.add(new Offer(title, sys, slug, romSlug, cover));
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
        String url;
        if (!q.isEmpty()) {
            if (page > 1)
                return Collections.emptyList();
            url = BASE + "/search?search_term_string=" + enc(q);
        } else {
            String slug = scope != null && !scope.isEmpty() ? SCOPES.get(scope) : "gba";
            if (slug == null)
                return Collections.emptyList();
            url = BASE + "/roms/" + slug + (page > 1 ? "/page/" + page : "");
        }
        List<Offer> offers = parse(getHtml(net, url), scope);
        List<Game> out = new ArrayList<>(offers.size());
        for (Offer o : offers)
            out.add(o.game());
        return out;
    }

    static List<Game> browseMany(Net net, String query, List<String> targets, int page, ExecutorService pool)
            throws Exception {
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        if (!q.isEmpty()) {
            String singleScope = (targets != null && targets.size() == 1) ? targets.get(0) : null;
            List<Game> hits = fetch(net, q, singleScope, page);
            if (targets != null && targets.size() > 1) {
                Set<String> allow = new HashSet<>(targets);
                hits.removeIf(g -> !allow.contains(g.system));
            }
            return hits;
        }
        if (targets == null || targets.isEmpty())
            return Collections.emptyList();
        if (targets.size() == 1)
            return fetch(net, "", targets.get(0), page);
        List<String> preferred = Arrays.asList("GBA", "N64", "SNES", "PS1", "DS", "NES", "GBC", "PS2");
        List<String> pick = new ArrayList<>();
        for (String p : preferred)
            if (targets.contains(p) && supported(p) && pick.size() < 3)
                pick.add(p);
        for (String t : targets)
            if (supported(t) && !pick.contains(t) && pick.size() < 3)
                pick.add(t);
        return RomSources.browseBuckets(pick, MAX_RESULTS, pool, sys -> fetch(net, "", sys, page));
    }

    /** Resolves one verified direct HTTPS ROM ZIP URL from ConsoleROMs on explicit download. */
    static String resolveDownload(Net net, Game g) throws Exception {
        require(g != null && g.consoleroms != null, "Geen geldige ConsoleROMs-uitgave.");
        Offer o = g.consoleroms;
        require(o.consoleSlug.matches("[a-z0-9-]+") && o.romSlug.matches("[a-z0-9-]+"),
                "Ongeldig ConsoleROMs-speladres.");
        String html = getHtml(net, BASE + "/roms/" + o.consoleSlug + "/" + o.romSlug + "/download");
        Matcher dm = DIRECT_DL.matcher(html);
        require(dm.find(), "Geen directe downloadlink gevonden bij ConsoleROMs.");
        String direct = HexRom.encodePathSpaces(dm.group(1));
        java.net.URI checked = https(direct);
        require(DL_HOST.equalsIgnoreCase(checked.getHost()), "Onbekende downloadserver van ConsoleROMs.");
        Box.magnet(direct);
        String fn = HexRom.safeFileFromUrl(direct);
        if (!fn.isEmpty())
            g.file = fn;
        return direct;
    }
}
