package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * Live browse/search on PS2 CHD (PlayStation 2 archive in compact ready-to-play .chd format).
 * Uses strict host validation, zero anti-bot bypasses, and lazy direct HTTPS .chd resolution
 * exclusively when the user explicitly confirms a download.
 */
final class Ps2Chd {
    static final String TYPE = "ps2chd", ID = TYPE + ":", NAME = "PS2 CHD",
            BASE = "https://ps2chd.com", DL_HOST = "download.ps2chd.com";
    static final String DESC = "PlayStation 2 in compact CHD-formaat (direct speelbaar).";
    static final int MAX_RESULTS = 48, MAX_READ = 2 * MB;
    private static final int MAX_CACHED_PAGES = 6;
    private static final long CACHE_TTL_MS = 15L * 60L * 1000L;
    private static final Map<String, Long> CACHED_AT = new HashMap<>();
    private static final Map<String, List<Offer>> PAGE_CACHE =
            new LinkedHashMap<String, List<Offer>>(8, .75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Offer>> eldest) {
                    if (size() > MAX_CACHED_PAGES) {
                        CACHED_AT.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            };
    private static final Object[] PAGE_LOCKS = {new Object(), new Object(), new Object(), new Object()};
    private static final Pattern RESULT_LINK = Pattern.compile(
            "https://ps2chd\\.com/([a-z0-9-]{1,60})/([a-z0-9-]{1,160})");

    static void trimCache() {
        synchronized (PAGE_CACHE) {
            PAGE_CACHE.clear();
            CACHED_AT.clear();
        }
    }

    static boolean isApiHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return "ps2chd.com".equals(h) || "www.ps2chd.com".equals(h);
    }
    static boolean isDownloadHost(String host) {
        return host != null && DL_HOST.equalsIgnoreCase(host);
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
        return "PS2".equals(system) && Systems.hasFolder("PS2");
    }
    static boolean picture(String link) {
        if (link == null || !link.startsWith(BASE + "/output/"))
            return false;
        String tail = link.substring(BASE.length());
        if (tail.contains("..") || tail.contains("\\") || tail.contains("?")
                || tail.matches("(?i).*%(?:2e|2f|5c).*"))
            return false;
        try {
            String dec = decodePercent(tail);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
        } catch (Exception bad) {
            return false;
        }
        return tail.matches("(?i)/output/[A-Za-z0-9_.%()+'!&~$@/-]{1,260}\\.(?:png|jpe?g|webp|gif)");
    }

    static String formatGenre(String slug) {
        return RomText.niceSlug(slug);
    }

    static final class Offer {
        final String title, genreSlug, genre, slug, cover;
        final long bytes;
        Offer(String title, String genreSlug, String slug, String cover, long bytes) {
            this.title = title;
            this.genreSlug = genreSlug == null ? "" : genreSlug;
            this.genre = formatGenre(this.genreSlug);
            this.slug = slug;
            this.cover = cover == null ? "" : cover;
            this.bytes = bytes;
        }
        String identity() {
            return genreSlug + "/" + slug;
        }
        Game game() {
            Game g = new Game(title, "PS2", NAME);
            g.ps2chd = this;
            g.bytes = bytes;
            g.file = slug + ".chd";
            g.picture = cover;
            g.genre = genre;
            g.description = (genre.isEmpty() ? "" : genre + " · ") + "CHD · PlayStation 2";
            g.offer = new RomSources.Offer(TYPE, title, "PS2", identity(), "", bytes, g.file, cover,
                    "—", genre, g.description, "", "", "");
            return g;
        }
    }

    static final Pattern CARD = Pattern.compile("(?s)<article class=\"gcard\">(.*?)</article>"),
            HREF = Pattern.compile("href=\"https://ps2chd\\.com/([a-z0-9-]+)/([a-z0-9-]+)\""),
            IMG = Pattern.compile("<img[^>]+src=\"(https://ps2chd\\.com/output/[^\"]{1,220}\\.(?:png|jpe?g|webp|gif))\""),
            SIZE = Pattern.compile("<span class=\"size\">([0-9]+(?:\\.[0-9]+)?)\\s*(GB|MB)</span>",
                    Pattern.CASE_INSENSITIVE),
            TITLE = Pattern.compile("(?s)<h3 class=\"gt\">([^<]{1,180})</h3>"),
            DIRECT_DL = Pattern.compile("(https://download\\.ps2chd\\.com/[^\"'<>]{1,500}\\.chd)",
                    Pattern.CASE_INSENSITIVE);

    static long parseBytes(String block) {
        Matcher m = SIZE.matcher(block);
        if (!m.find())
            return 0;
        try {
            double v = Double.parseDouble(m.group(1));
            boolean gb = "GB".equalsIgnoreCase(m.group(2));
            long b = Math.round(v * (gb ? 1024.0 * 1024.0 * 1024.0 : 1024.0 * 1024.0));
            return b > 0 && b <= Files.MAX ? b : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    static String getHtml(Net net, String url) throws Exception {
        java.net.URI u = https(url);
        require(isApiHost(u.getHost()), "Onbekend PS2 CHD-adres.");
        Web web = new Web(net, Net.USER_AGENT, Ps2Chd::isApiHost);
        Web.Response r = web.get(url, null, MAX_READ);
        require(r.status == 200, "PS2 CHD tijdelijk niet beschikbaar (HTTP " + r.status + ").");
        require(r.type.contains("html"), "Onverwacht antwoord van PS2 CHD.");
        return r.body;
    }

    /** /games/2 continues the whole list. A letter page is itself paginated. */
    static List<Offer> fetchPageCached(Net net, int number) throws Exception {
        if (number < 1 || number > 10000)
            return Collections.emptyList();
        String key = Integer.toString(number);
        synchronized (PAGE_LOCKS[number % PAGE_LOCKS.length]) {
            synchronized (PAGE_CACHE) {
                Long at = CACHED_AT.get(key);
                if (!net.fresh && at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && PAGE_CACHE.containsKey(key))
                    return PAGE_CACHE.get(key);
            }
            String url = BASE + "/games" + (number > 1 ? "/" + key : "");
            Web.Response r = new Web(net, Net.USER_AGENT, Ps2Chd::isApiHost).get(url, null, MAX_READ);
            if (number > 1 && r.status == 404)
                return Collections.emptyList();
            require(r.status == 200 && r.type.contains("html"),
                    "PS2 CHD tijdelijk niet beschikbaar (HTTP " + r.status + ").");
            List<Offer> parsed = Collections.unmodifiableList(parse(r.body));
            require(!parsed.isEmpty() || number > 1 && r.body.contains("id=\"tsInput\""),
                    "Onleesbare spellenlijst van PS2 CHD.");
            if (!parsed.isEmpty()) {
                synchronized (PAGE_CACHE) {
                    PAGE_CACHE.put(key, parsed);
                    CACHED_AT.put(key, System.currentTimeMillis());
                }
            }
            return parsed;
        }
    }

    /** The site's own read-only search. A result is a title and a strictly checked game path. */
    static List<Offer> searchResults(String text, String query) throws Exception {
        RomsPure.checkJsonDepth(text, 12);
        JSONArray rows = new JSONObject(text).getJSONArray("results");
        Set<String> seen = new HashSet<>();
        List<Offer> out = new ArrayList<>();
        String[] parts = searchText(query).split(" ");
        for (int i = 0; i < Math.min(rows.length(), 100) && out.size() < MAX_RESULTS; i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null)
                continue;
            Matcher href = RESULT_LINK.matcher(row.optString("href", ""));
            String title = BlueRoms.title(row.optString("title", ""));
            if (!href.matches() || title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*")
                    || Arrays.asList("download", "games", "output", "api").contains(href.group(1)))
                continue;
            String normalized = searchText(title);
            boolean match = true;
            for (String part : parts)
                if (!normalized.contains(part))
                    match = false;
            if (!match || !seen.add(href.group()))
                continue;
            String cover = row.optString("cover", "");
            out.add(new Offer(title, href.group(1), href.group(2), picture(cover) ? cover : "", 0));
        }
        return out;
    }

    static List<Offer> parse(String html) {
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher cm = CARD.matcher(html);
        while (cm.find()) {
            String block = cm.group(1);
            Matcher hm = HREF.matcher(block);
            if (!hm.find())
                continue;
            String genre = hm.group(1), slug = hm.group(2);
            String id = genre + "/" + slug;
            if (!seen.add(id))
                continue;
            Matcher tm = TITLE.matcher(block);
            if (!tm.find())
                continue;
            String title = BlueRoms.title(tm.group(1));
            if (title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*"))
                continue;
            String cover = "";
            Matcher im = IMG.matcher(block);
            if (im.find()) {
                String cand = HexRom.encodePathSpaces(im.group(1));
                if (picture(cand))
                    cover = cand;
            }
            out.add(new Offer(title, genre, slug, cover, parseBytes(block)));
        }
        return out;
    }

    static List<Game> fetch(Net net, String query, String scope) throws Exception {
        return fetch(net, query, scope, 1);
    }

    static List<Game> fetch(Net net, String query, String scope, int page) throws Exception {
        if ((scope != null && !scope.isEmpty() && !"PS2".equals(scope)) || !supported("PS2"))
            return Collections.emptyList();
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        List<Offer> offers;
        if (!q.isEmpty()) {
            if (page > 1)
                return Collections.emptyList();
            Web.Response r = new Web(net, Net.USER_AGENT, Ps2Chd::isApiHost)
                    .get(BASE + "/api.php?action=search&q=" + enc(q), BASE + "/games", 256 * 1024);
            require(r.status == 200, "PS2 CHD tijdelijk niet beschikbaar (HTTP " + r.status + ").");
            offers = searchResults(r.body, q);
        } else {
            offers = fetchPageCached(net, page);
        }
        List<Game> out = new ArrayList<>(Math.min(MAX_RESULTS, offers.size()));
        for (int i = 0; i < offers.size() && out.size() < MAX_RESULTS; i++)
            out.add(offers.get(i).game());
        return out;
    }

    /** Resolves one verified direct HTTPS .chd URL from PS2 CHD on explicit download. */
    static String resolveDownload(Net net, Game g) throws Exception {
        require(g != null && g.ps2chd != null, "Geen geldige PS2 CHD-uitgave.");
        Offer o = g.ps2chd;
        require(o.genreSlug.matches("[a-z0-9-]+") && o.slug.matches("[a-z0-9-]+"),
                "Ongeldig PS2 CHD-speladres.");
        String html = getHtml(net, BASE + "/" + o.genreSlug + "/" + o.slug + "/download");
        Matcher dm = DIRECT_DL.matcher(html);
        require(dm.find(), "Geen directe CHD-downloadlink gevonden bij PS2 CHD.");
        String direct = HexRom.encodePathSpaces(dm.group(1));
        java.net.URI checked = https(direct);
        require(DL_HOST.equalsIgnoreCase(checked.getHost()), "Onbekende downloadserver van PS2 CHD.");
        Box.magnet(direct);
        String fn = HexRom.safeFileFromUrl(direct);
        if (!fn.isEmpty())
            g.file = fn;
        return direct;
    }
}
