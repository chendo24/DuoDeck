package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

/**
 * Live browse/search on HexRom (public multi-console ROM archive).
 * Uses strict host validation, zero anti-bot bypasses, and lazy direct HTTPS ZIP resolution
 * exclusively when the user explicitly confirms a download.
 */
final class HexRom {
    static final String TYPE = "hexrom", ID = TYPE + ":", NAME = "HexRom",
            BASE = "https://hexrom.com";
    static final String DESC = "3DS, Wii, GameCube, PS2, PSP, GBA, N64 en meer.";
    static final int MAX_RESULTS = 48, MAX_READ = 2 * MB;
    static final Map<String, String> PLATFORMS, SCOPES, LABEL_MAP;
    static {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("nintendo-3ds", "3DS");
        p.put("nintendo-ds", "DS");
        p.put("gameboy-advance", "GBA");
        p.put("gameboy-color", "GBC");
        p.put("gameboy", "GB");
        p.put("nintendo-64", "N64");
        p.put("snes", "SNES");
        p.put("super-nintendo", "SNES");
        p.put("nintendo", "NES");
        p.put("gamecube", "GC");
        p.put("nintendo-wii", "Wii");
        p.put("nintendo-famicom-disk-system", "FDS");
        p.put("nintendo-virtual-boy", "VB");
        p.put("playstation", "PS1");
        p.put("playstation-2", "PS2");
        p.put("playstation-portable", "PSP");
        p.put("ps-vita", "Vita");
        p.put("sega-genesis", "MD");
        p.put("sega-master-system", "SMS");
        p.put("game-gear", "GG");
        p.put("sega-32x", "32X");
        p.put("dreamcast", "DC");
        p.put("mame-037b11", "MAME");
        p.put("neo-geo", "NeoGeo");
        p.put("neo-geo-pocket", "NGP");
        p.put("neo-geo-pocket-color", "NGPC");
        p.put("turbografx-16", "PCE");
        p.put("atari-2600", "A2600");
        p.put("atari-5200-supersystem", "A5200");
        p.put("atari-7800-prosystem", "A7800");
        p.put("atari-lynx", "Lynx");
        p.put("atari-jaguar", "Jaguar");
        p.put("wonderswan", "WS");
        p.put("microsoft-xbox", "Xbox");
        p.put("xbox-360", "Xbox360");
        p.put("commodore-64", "C64");
        p.put("amiga-500", "Amiga");
        PLATFORMS = Collections.unmodifiableMap(p);
        Map<String, String> s = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : p.entrySet())
            s.putIfAbsent(e.getValue(), e.getKey());
        SCOPES = Collections.unmodifiableMap(s);
        Map<String, String> l = new HashMap<>();
        l.put("nintendo 3ds", "3DS");
        l.put("3ds", "3DS");
        l.put("nintendo ds", "DS");
        l.put("nds", "DS");
        l.put("gameboy advance", "GBA");
        l.put("game boy advance", "GBA");
        l.put("gba", "GBA");
        l.put("gameboy color", "GBC");
        l.put("game boy color", "GBC");
        l.put("gbc", "GBC");
        l.put("gameboy", "GB");
        l.put("game boy", "GB");
        l.put("gb", "GB");
        l.put("nintendo 64", "N64");
        l.put("n64", "N64");
        l.put("super nintendo", "SNES");
        l.put("snes", "SNES");
        l.put("nintendo", "NES");
        l.put("nes", "NES");
        l.put("gamecube", "GC");
        l.put("nintendo gamecube", "GC");
        l.put("gc", "GC");
        l.put("nintendo wii", "Wii");
        l.put("wii", "Wii");
        l.put("playstation", "PS1");
        l.put("playstation 1", "PS1");
        l.put("ps1", "PS1");
        l.put("psx", "PS1");
        l.put("playstation 2", "PS2");
        l.put("ps2", "PS2");
        l.put("playstation portable", "PSP");
        l.put("psp", "PSP");
        l.put("ps vita", "Vita");
        l.put("playstation vita", "Vita");
        l.put("sega genesis", "MD");
        l.put("mega drive", "MD");
        l.put("sega master system", "SMS");
        l.put("game gear", "GG");
        l.put("sega game gear", "GG");
        l.put("sega 32x", "32X");
        l.put("dreamcast", "DC");
        l.put("sega dreamcast", "DC");
        l.put("neo geo", "NeoGeo");
        l.put("mame", "MAME");
        l.put("turbografx-16", "PCE");
        l.put("wonderswan", "WS");
        l.put("microsoft xbox", "Xbox");
        l.put("xbox 360", "Xbox360");
        l.put("mame 0.37b11", "MAME");
        l.put("atari 2600", "A2600");
        l.put("a2600", "A2600");
        l.put("atari 5200 supersystem", "A5200");
        l.put("atari 7800 prosystem", "A7800");
        l.put("atari lynx", "Lynx");
        l.put("atari jaguar", "Jaguar");
        l.put("nintendo famicom disk system", "FDS");
        l.put("famicom disk system", "FDS");
        l.put("nintendo virtual boy", "VB");
        l.put("virtual boy", "VB");
        l.put("amiga 500", "Amiga");
        l.put("commodore 64", "C64");
        l.put("c64", "C64");
        l.put("neo geo pocket", "NGP");
        l.put("neo geo pocket color", "NGPC");
        LABEL_MAP = Collections.unmodifiableMap(l);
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
        return "hexrom.com".equals(h) || "www.hexrom.com".equals(h);
    }
    static boolean isDownloadHost(String host) {
        return host != null && host.toLowerCase(Locale.ROOT).matches("s[0-9]{1,3}\\.hexrom\\.com");
    }
    static String encodePathSpaces(String url) {
        return RomText.encodePathSpaces(url);
    }
    static String sanitizeFileName(String raw) {
        return RomText.sanitizeFileName(raw);
    }
    static String safeFileFromUrl(String url) {
        return RomText.safeFileFromUrl(url);
    }
    static boolean picture(String link) {
        if (link == null || !link.startsWith(BASE + "/"))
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
        return tail.matches("(?i)/(?:wp-content/uploads|images)/[A-Za-z0-9_.%()+'!&~$@/-]{1,260}\\.(?:png|jpe?g|webp|gif)");
    }

    static final class Offer {
        final String title, system, slug, cover, genre;
        Offer(String title, String system, String slug, String cover, String genre) {
            this.title = title;
            this.system = system;
            this.slug = slug;
            this.cover = cover == null ? "" : cover;
            this.genre = genre == null ? "" : genre;
        }
        String identity() {
            return slug;
        }
        Game game() {
            Game g = new Game(title, system, NAME);
            g.hexrom = this;
            g.picture = cover;
            g.genre = genre;
            g.description = (genre != null && !genre.isEmpty() ? genre + " · " : "") + Systems.label(system);
            g.offer = new RomSources.Offer(TYPE, title, system, slug, "", 0, "", cover,
                    "—", genre, g.description, "", "", "");
            return g;
        }
    }

    static final Pattern LD_JSON = Pattern.compile(
            "(?s)<script[^>]*type=\"application/ld\\+json\"[^>]*>(.*?)</script>"),
            CARD = Pattern.compile("(?s)<div class=\"custom-card\">(.*?)</a>\\s*</div>"),
            CARD_TAG = Pattern.compile("(?s)<div class=\"tag[^\"]*\">([^<]{1,80})</div>"),
            CARD_IMG = Pattern.compile("<img[^>]+src=\"(https://hexrom\\.com/[^\"]{1,280}\\.(?:png|jpe?g|webp|gif))\""),
            CARD_TITLE = Pattern.compile("(?s)<h2>([^<]{1,180})</h2>"),
            CARD_SYS = Pattern.compile("(?s)<p>\\s*([^<]{1,200}?)\\s*</p>"),
            CARD_LINK = Pattern.compile("<a[^>]+href=\"https://hexrom\\.com/([a-z0-9-]{2,140})/\""),
            DL_LINK = Pattern.compile(
                    "href=\"(https://s[0-9]{1,3}\\.hexrom\\.com/rom/[^\"]{1,500}\\.(?:zip|7z|iso|chd|cia|3ds|nds|gba|gbc|gb|nes|sfc|z64|rvz|wbfs|cso|nsp|xci|pbp))\"",
                    Pattern.CASE_INSENSITIVE),
            PAREN_SUFFIX = Pattern.compile("\\s*\\(([^()]{1,32})\\)\\s*$"),
            BIOS_WORD = Pattern.compile("\\bbios\\b");

    static String resolveSystem(String raw, String fallback) {
        if (raw != null && !raw.trim().isEmpty()) {
            String low = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (low.contains("emulator") || BIOS_WORD.matcher(low).find())
                return "";
            String cleaned = low.replaceAll("\\s+roms?$", "").trim();
            String mapped = LABEL_MAP.get(cleaned);
            if (mapped != null)
                return mapped;
            String canon = Systems.canonical(cleaned);
            if (canon != null)
                return canon;
            Matcher pm = PAREN_SUFFIX.matcher(cleaned);
            if (pm.find()) {
                String base = cleaned.substring(0, pm.start()).trim();
                if (!base.isEmpty()) {
                    mapped = LABEL_MAP.get(base);
                    if (mapped != null)
                        return mapped;
                    canon = Systems.canonical(base);
                    if (canon != null)
                        return canon;
                }
                String inner = pm.group(1).trim();
                if (!inner.isEmpty()) {
                    mapped = LABEL_MAP.get(inner);
                    if (mapped != null)
                        return mapped;
                    canon = Systems.canonical(inner);
                    if (canon != null)
                        return canon;
                }
            }
            return "";
        }
        return fallback != null ? fallback : "";
    }

    static String getHtml(Net net, String url) throws Exception {
        java.net.URI u = https(url);
        require(isApiHost(u.getHost()), "Onbekend HexRom-adres.");
        Web web = new Web(net, Net.USER_AGENT, HexRom::isApiHost);
        Web.Response r = web.get(url, null, MAX_READ);
        require(r.status == 200, "HexRom tijdelijk niet beschikbaar (HTTP " + r.status + ").");
        require(r.type.contains("html"), "Onverwacht antwoord van HexRom.");
        return r.body;
    }

    static List<Offer> parse(String html, String scope) {
        return parse(html, scope, true);
    }

    static List<Offer> parse(String html, String scope, boolean isBrowse) {
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        // 1. Parse clean <div class="custom-card"> entries (search & catalog pages)
        Matcher cm = CARD.matcher(html);
        while (cm.find() && out.size() < MAX_RESULTS) {
            String block = cm.group(1);
            Matcher lm = CARD_LINK.matcher(block);
            if (!lm.find())
                continue;
            String slug = lm.group(1);
            if (slug.equals("roms") || slug.equals("emulators") || slug.equals("bios")
                    || slug.equals("rom-category") || !seen.add(slug))
                continue;
            Matcher tm = CARD_TITLE.matcher(block);
            if (!tm.find())
                continue;
            String title = BlueRoms.title(tm.group(1));
            if (title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*"))
                continue;
            Matcher sm = CARD_SYS.matcher(block);
            // On global search pages (isBrowse == false), never misassign untagged items to scope!
            String sys = resolveSystem(sm.find() ? BlueRoms.title(sm.group(1)) : "", isBrowse ? scope : "");
            if (sys.isEmpty() || !Systems.hasFolder(sys))
                continue;
            if (scope != null && !scope.isEmpty() && !scope.equals(sys))
                continue;
            String cover = "";
            Matcher im = CARD_IMG.matcher(block);
            while (im.find()) {
                String cand = encodePathSpaces(im.group(1));
                if (picture(cand)) {
                    cover = cand;
                    break;
                }
            }
            String genre = "";
            Matcher gm = CARD_TAG.matcher(block);
            if (gm.find()) {
                genre = clean(BlueRoms.title(gm.group(1)), 42);
                String gLow = genre.toLowerCase(Locale.ROOT);
                if (gLow.contains("emulator") || BIOS_WORD.matcher(gLow).find())
                    continue;
            }
            out.add(new Offer(title, sys, slug, cover, genre));
        }
        // 2. Also parse structured Schema.org ItemList JSON-LD on console browse pages ONLY!
        if (isBrowse && out.isEmpty() && scope != null && !scope.isEmpty() && Systems.hasFolder(scope)) {
            Matcher jm = LD_JSON.matcher(html);
            while (jm.find() && out.size() < MAX_RESULTS) {
                String raw = jm.group(1);
                if (!raw.contains("ItemList"))
                    continue;
                try {
                    JSONObject obj = new JSONObject(raw);
                    JSONArray graph = obj.optJSONArray("@graph");
                    if (graph == null)
                        graph = new JSONArray().put(obj);
                    for (int i = 0; i < graph.length(); i++) {
                        JSONObject node = graph.optJSONObject(i);
                        if (node == null || !"ItemList".equals(node.optString("@type")))
                            continue;
                        JSONArray items = node.optJSONArray("itemListElement");
                        if (items == null)
                            continue;
                        for (int j = 0; j < items.length() && out.size() < MAX_RESULTS; j++) {
                            JSONObject el = items.optJSONObject(j);
                            JSONObject item = el == null ? null : el.optJSONObject("item");
                            if (item == null)
                                continue;
                            String itemUrl = item.optString("url", "");
                            if (!itemUrl.startsWith(BASE + "/"))
                                continue;
                            String slug = itemUrl.substring((BASE + "/").length()).replaceAll("/+$", "");
                            if (!slug.matches("[a-z0-9-]{2,140}") || !seen.add(slug))
                                continue;
                            String title = BlueRoms.title(item.optString("name", ""));
                            if (title.isEmpty())
                                continue;
                            String cover = encodePathSpaces(item.optString("image", ""));
                            if (!picture(cover))
                                cover = "";
                            out.add(new Offer(title, scope, slug, cover, ""));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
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
        String effectiveScope = scope;
        if (!q.isEmpty()) {
            return SourcePage.search(net, TYPE, q,
                    scope == null || scope.isEmpty() ? null : Collections.singletonList(scope), page).games;
        } else {
            effectiveScope = (scope != null && !scope.isEmpty()) ? scope : "3DS";
            String slug = SCOPES.get(effectiveScope);
            if (slug == null)
                return Collections.emptyList();
            url = BASE + "/roms/" + slug + (page > 1 ? "/page/" + page + "/" : "/");
        }
        List<Offer> offers = parse(getHtml(net, url), effectiveScope, q.isEmpty());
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
            return SourcePage.search(net, TYPE, q,
                    targets == null || targets.isEmpty() ? null : targets, page).games;
        }
        if (targets == null || targets.isEmpty())
            return Collections.emptyList();
        if (targets.size() == 1)
            return fetch(net, "", targets.get(0), page);
        List<String> preferred = Arrays.asList("3DS", "GBA", "N64", "PS2", "DS", "GC", "SNES", "PSP");
        List<String> pick = new ArrayList<>();
        for (String p : preferred)
            if (targets.contains(p) && supported(p) && pick.size() < 3)
                pick.add(p);
        for (String t : targets)
            if (supported(t) && !pick.contains(t) && pick.size() < 3)
                pick.add(t);
        return RomSources.browseBuckets(pick, MAX_RESULTS, pool, sys -> fetch(net, "", sys, page));
    }

    /** Read only the title page. The links themselves stay in memory for this resolution. */
    static List<ReleaseFiles.Row> rows(Net net, Game g) throws Exception {
        require(g != null && (g.hexrom != null || g.offer != null && TYPE.equals(g.offer.type)),
                "Geen geldige HexRom-uitgave.");
        String slug = g.hexrom != null ? g.hexrom.slug : g.offer.key;
        require(slug.matches("[a-z0-9-]{2,140}"), "Ongeldig HexRom-speladres.");
        String html = getHtml(net, BASE + "/" + slug + "/download/");
        List<ReleaseFiles.Row> rows = new ArrayList<>();
        Matcher dm = DL_LINK.matcher(html);
        Set<String> seen = new HashSet<>();
        while (dm.find() && rows.size() < 512) {
            String raw = encodePathSpaces(RomText.unescape(dm.group(1)));
            try {
                java.net.URI u = https(raw);
                String path = u.getPath();
                if (!isDownloadHost(u.getHost()) || u.getRawQuery() != null || u.getRawFragment() != null
                        || path == null || !path.startsWith("/rom/") || path.contains("..")
                        || path.contains("\\") || !seen.add(path))
                    continue;
                String file = safeFileFromUrl(raw);
                if (file.isEmpty() || !Systems.fits(g.system, file))
                    continue;
                String format = file.toLowerCase(Locale.ROOT).contains("_cia_")
                        ? "CIA · " + ReleaseFiles.formatOf(file) : ReleaseFiles.formatOf(file);
                rows.add(new ReleaseFiles.Row(path, file, format, 0, raw));
            } catch (Net.Problem ignored) {
                // A malformed row is not a reason to discard the other releases.
            }
        }
        return rows;
    }

    static String resolveDownload(Net net, Game g) throws Exception {
        return resolveDownload(net, g, RegionPref.AUTO);
    }

    static String resolveDownload(Net net, Game g, int regionPref) throws Exception {
        List<ReleaseFiles.Row> files = rows(net, g);
        require(!files.isEmpty(), "Geen directe downloadlink gevonden bij HexRom.");
        ReleaseFiles.Row row = ReleaseFiles.ordered(g, files, regionPref).get(0);
        Box.magnet(row.url);
        ReleaseFiles.verified(g, row, row.name, regionPref);
        return row.url;
    }

}
