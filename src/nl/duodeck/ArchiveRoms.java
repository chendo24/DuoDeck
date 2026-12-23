package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/**
 * Live browse/search on Internet Archive (FMHY #1 post-Myrient archival repository).
 * Uses only the official public JSON REST API (advancedsearch.php + metadata/<id>/files)
 * and resolves direct HTTPS archive.org/download/<id>/<file> URLs on explicit user download.
 */
final class ArchiveRoms {
    static final String TYPE = "archive", ID = TYPE + ":", NAME = "Internet Archive",
            BASE = "https://archive.org";
    static final String DESC = "Openbare ROM-archieven via officiële Archive.org JSON-API · FMHY.";
    static final int MAX_RESULTS = 36, MAX_READ = 2 * MB;

    static final Map<String, String> TERMS;
    static {
        Map<String, String> t = new LinkedHashMap<>();
        t.put("NES", "\"Nintendo Entertainment System\" OR \"NES\"");
        t.put("SNES", "\"Super Nintendo\" OR \"SNES\"");
        t.put("N64", "\"Nintendo 64\" OR \"N64\"");
        t.put("GB", "\"Game Boy\"");
        t.put("GBC", "\"Game Boy Color\"");
        t.put("GBA", "\"Game Boy Advance\" OR \"GBA\"");
        t.put("DS", "\"Nintendo DS\"");
        t.put("MD", "\"Genesis\" OR \"Mega Drive\"");
        t.put("PS1", "\"PlayStation\" OR \"PSX\"");
        t.put("PSP", "\"PSP\" OR \"PlayStation Portable\"");
        t.put("DC", "\"Dreamcast\"");
        t.put("SMS", "\"Master System\"");
        t.put("GG", "\"Game Gear\"");
        t.put("A2600", "\"Atari 2600\"");
        t.put("MAME", "\"Arcade\" OR \"MAME\"");
        t.put("NeoGeo", "\"Neo Geo\"");
        TERMS = Collections.unmodifiableMap(t);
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
        return TERMS.containsKey(system) && Systems.hasFolder(system);
    }
    static boolean picture(String link) {
        if (link == null || !link.startsWith(BASE + "/services/img/"))
            return false;
        String id = link.substring((BASE + "/services/img/").length());
        return id.matches("[A-Za-z0-9._-]{2,120}") && !id.contains("..");
    }

    static final class Offer {
        final String identifier, title, system, year;
        final long bytes;
        Offer(String identifier, String title, String system, String year, long bytes) {
            this.identifier = identifier;
            this.title = title;
            this.system = system;
            this.year = year;
            this.bytes = bytes;
        }
        Game game() {
            Game g = new Game(title, system, NAME);
            g.archive = this;
            g.bytes = bytes;
            g.picture = BASE + "/services/img/" + identifier;
            g.description = "Internet Archive" + (year.isEmpty() ? "" : " · " + year)
                    + " · " + Systems.label(system);
            return g;
        }
    }

    static String detectSystem(String title, String fallback) {
        if (fallback != null && !fallback.isEmpty() && Systems.entries.containsKey(fallback))
            return fallback;
        String l = title.toLowerCase(Locale.ROOT);
        if (l.contains("game boy advance") || l.contains("(gba)")) return "GBA";
        if (l.contains("game boy color") || l.contains("(gbc)")) return "GBC";
        if (l.contains("game boy") || l.contains("(gb)")) return "GB";
        if (l.contains("nintendo 64") || l.contains("(n64)")) return "N64";
        if (l.contains("super nintendo") || l.contains("(snes)")) return "SNES";
        if (l.contains("nintendo ds") || l.contains("(nds)")) return "DS";
        if (l.contains("genesis") || l.contains("mega drive")) return "MD";
        if (l.contains("dreamcast")) return "DC";
        if (l.contains("playstation portable") || l.contains("(psp)")) return "PSP";
        if (l.contains("playstation") || l.contains("(psx)") || l.contains("(ps1)")) return "PS1";
        if (l.contains("master system")) return "SMS";
        if (l.contains("game gear")) return "GG";
        if (l.contains("atari 2600")) return "A2600";
        if (l.contains("neo geo")) return "NeoGeo";
        if (l.contains("arcade") || l.contains("mame")) return "MAME";
        if (l.contains("nes") || l.contains("famicom")) return "NES";
        return "";
    }

    static List<Game> fetch(Net net, String query, String scope, int page) throws Exception {
        String q = BlueRoms.query(query);
        StringBuilder expr = new StringBuilder("collection:(consolelivingroom OR emulation) AND mediatype:software");
        if (!q.isEmpty())
            expr.append(" AND title:(").append(q.replace('"', ' ')).append(")");
        if (scope != null && !scope.isEmpty() && TERMS.containsKey(scope))
            expr.append(" AND (").append(TERMS.get(scope)).append(")");
        String url = BASE + "/advancedsearch.php?q=" + enc(expr.toString())
                + "&fl[]=identifier&fl[]=title&fl[]=year&fl[]=item_size"
                + "&sort[]=downloads+desc&rows=" + MAX_RESULTS
                + "&page=" + Math.max(1, page) + "&output=json";
        String raw;
        try (Reply r = net.transport.send(https(url), null, null, null)) {
            require(r.status == 200, "Internet Archive tijdelijk niet beschikbaar (HTTP " + r.status + ").");
            raw = new String(read(r.in, MAX_READ), StandardCharsets.UTF_8);
        }
        JSONObject root = new JSONObject(raw);
        JSONObject resp = root.optJSONObject("response");
        JSONArray docs = resp == null ? null : resp.optJSONArray("docs");
        if (docs == null)
            return Collections.emptyList();
        List<Game> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < docs.length(); i++) {
            JSONObject d = docs.optJSONObject(i);
            if (d == null)
                continue;
            String id = d.optString("identifier", "").trim();
            String title = clean(d.optString("title", ""), 100);
            if (!id.matches("[A-Za-z0-9._-]{2,120}") || id.contains("..") || title.isEmpty() || !seen.add(id))
                continue;
            if (title.toLowerCase(Locale.ROOT).contains("full romset")
                    || title.toLowerCase(Locale.ROOT).contains("complete set"))
                continue;
            String sys = detectSystem(title, scope);
            if (sys.isEmpty() || !Systems.hasFolder(sys))
                continue;
            long sz = d.optLong("item_size", 0);
            if (sz < 0 || sz > Files.MAX)
                sz = 0;
            String cleanTitle = title.replaceFirst("(?i)\\s*\\((?:NES|SNES|N64|GBA|GBC|GB|Genesis|Mega Drive|PlayStation|PSX|Atari 2600)\\)\\s*$", "").trim();
            if (cleanTitle.isEmpty())
                cleanTitle = title;
            out.add(new Offer(id, cleanTitle, sys, clean(d.optString("year", ""), 10), sz).game());
        }
        return out;
    }

    /** Resolves one verified playable ROM/ZIP file URL from archive.org/metadata/<id>/files. */
    static String resolveDownload(Net net, Game g) throws Exception {
        require(g != null && g.archive != null, "Geen geldige Internet Archive-uitgave.");
        String id = g.archive.identifier;
        require(id.matches("[A-Za-z0-9._-]{2,120}") && !id.contains(".."), "Ongeldig archief-ID.");
        String raw;
        try (Reply r = net.transport.send(https(BASE + "/metadata/" + enc(id) + "/files"), null, null, null)) {
            require(r.status == 200, "Bestandenlijst van Internet Archive niet bereikbaar (HTTP " + r.status + ").");
            raw = new String(read(r.in, MAX_READ), StandardCharsets.UTF_8);
        }
        JSONArray files = new JSONObject(raw).optJSONArray("result");
        require(files != null && files.length() > 0, "Geen bestanden gevonden in dit archief.");
        String bestName = null;
        long bestSize = 0;
        int bestScore = -1;
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.optJSONObject(i);
            if (f == null)
                continue;
            String name = f.optString("name", "");
            if (name.isEmpty() || name.contains("..") || name.contains("\\") || name.startsWith("__"))
                continue;
            String lower = name.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".torrent") || lower.endsWith(".xml") || lower.endsWith(".sqlite")
                    || lower.endsWith(".jpg") || lower.endsWith(".png") || lower.endsWith(".txt"))
                continue;
            if (!Files.supported(lower) || !Systems.fits(g.system, name))
                continue;
            long sz = 0;
            try {
                sz = Long.parseLong(f.optString("size", "0"));
            } catch (NumberFormatException ignored) {
            }
            if (sz <= 0 || sz > Files.MAX)
                continue;
            int score = lower.endsWith(".zip") ? 30 : lower.endsWith(".7z") ? 20 : 25;
            if (!name.contains("/"))
                score += 10;
            if (score > bestScore) {
                bestScore = score;
                bestName = name;
                bestSize = sz;
            }
        }
        require(bestName != null, "Geen compatibel spelbestand voor " + Systems.label(g.system) + " in dit archief.");
        StringBuilder path = new StringBuilder();
        for (String seg : bestName.split("/")) {
            if (!seg.isEmpty())
                path.append('/').append(enc(seg));
        }
        String url = BASE + "/download/" + enc(id) + path;
        Box.magnet(url); // Validates strict HTTPS + supported ROM/ZIP extension!
        g.file = Files.safe(bestName);
        if (bestSize > 0)
            g.bytes = bestSize;
        return url;
    }
}
