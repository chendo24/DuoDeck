package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.nio.charset.StandardCharsets;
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
        return tail.matches("(?i)/output/[A-Za-z0-9_.%()+'!&~$@/-]{1,260}\\.(?:png|jpe?g|webp|gif)");
    }

    static String formatGenre(String slug) {
        if (slug == null || slug.isEmpty())
            return "";
        String[] parts = slug.split("[-_]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty())
                continue;
            if (sb.length() > 0)
                sb.append(' ');
            if (p.equalsIgnoreCase("rpg") || p.equalsIgnoreCase("fps"))
                sb.append(p.toUpperCase(Locale.ROOT));
            else
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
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
        require("ps2chd.com".equalsIgnoreCase(u.getHost()), "Onbekend PS2 CHD-adres.");
        try (Reply r = net.transport.send(u, null, null, null)) {
            require(r.status == 200, "PS2 CHD tijdelijk niet beschikbaar (HTTP " + r.status + ").");
            require(r.type.contains("html"), "Onverwacht antwoord van PS2 CHD.");
            return new String(read(r.in, MAX_READ), StandardCharsets.UTF_8);
        }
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

    private static List<String> lettersFor(String q) {
        List<String> out = new ArrayList<>(3);
        String s = searchText(q);
        if (s.isEmpty())
            return out;
        char c0 = Character.toUpperCase(s.charAt(0));
        out.add(c0 >= 'A' && c0 <= 'Z' ? String.valueOf(c0) : "0");
        // If query begins with "the " / "a " / "an ", also inspect the main word's letter bucket
        String rest = s.startsWith("the ") ? s.substring(4)
                : s.startsWith("an ") ? s.substring(3)
                : s.startsWith("a ") ? s.substring(2) : "";
        if (!rest.isEmpty()) {
            char c1 = Character.toUpperCase(rest.charAt(0));
            String alt = c1 >= 'A' && c1 <= 'Z' ? String.valueOf(c1) : "0";
            if (!out.contains(alt))
                out.add(alt);
        } else if (!out.contains("T")) {
            // Also check bucket "T" for "The ..." titles when user omits "The" (e.g. "Simpsons", "Godfather", "Warriors")
            out.add("T");
        }
        return out;
    }

    static List<Game> fetch(Net net, String query, String scope) throws Exception {
        return fetch(net, query, scope, 1);
    }

    static List<Game> fetch(Net net, String query, String scope, int page) throws Exception {
        if (scope != null && !scope.isEmpty() && !"PS2".equals(scope))
            return Collections.emptyList();
        if (!supported("PS2"))
            return Collections.emptyList();
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        if (!q.isEmpty()) {
            String[] words = searchText(q).split("\\s+");
            List<Game> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            Exception lastErr = null;
            boolean anyOk = false;
            for (String letter : lettersFor(q)) {
                String url = BASE + "/games?letter=" + enc(letter);
                try {
                    String html = getHtml(net, url);
                    anyOk = true;
                    for (Offer o : parse(html)) {
                        String hay = searchText(o.title);
                        boolean match = true;
                        for (String w : words) {
                            if (w.length() > 0 && !hay.contains(w)) {
                                match = false;
                                break;
                            }
                        }
                        if (match && seen.add(o.identity())) {
                            out.add(o.game());
                            if (out.size() >= MAX_RESULTS)
                                return out;
                        }
                    }
                } catch (Exception e) {
                    lastErr = e;
                }
            }
            if (!anyOk && lastErr != null)
                throw lastErr;
            return out;
        }
        // Browse PS2 CHD A-Z catalog (page 1 = /games, pages 2..27 = A..Z)
        if (page > 27)
            return Collections.emptyList();
        String url = page <= 1 ? BASE + "/games"
                : BASE + "/games?letter=" + (char) ('A' + (page - 2));
        List<Offer> offers = parse(getHtml(net, url));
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
