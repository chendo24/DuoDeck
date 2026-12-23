package nl.duodeck;
import static nl.duodeck.Net.*;

import android.util.Xml;
import java.io.*;
import java.util.*;
import org.json.*;
import org.xmlpull.v1.*;

final class Catalog {
    static final java.util.regex.Pattern CLEAN = java.util.regex.Pattern.compile("[\\p{Cntrl}\\p{Cf}]+"),
                                         PUNCT = java.util.regex.Pattern.compile("[^\\p{L}\\p{N}]");
    static String clean(String v, int max) {
        String s = CLEAN.matcher(v).replaceAll(" ").trim();
        return s.substring(0, Math.min(max, s.length()));
    }
    static String field(JSONObject j, String key, String fallback) {
        return j.isNull(key) ? fallback : clean(j.optString(key), 500);
    }
    static String required(JSONObject j, String k) throws Exception {
        Object v = j.get(k);
        require(v instanceof String && !((String) v).trim().isEmpty(), "Veld ontbreekt of is leeg: " + k);
        return (String) v;
    }
    static void keys(JSONObject j, String allowed) throws Exception {
        Iterator<String> it = j.keys();
        while (it.hasNext())
            require(Arrays.asList(allowed.split(" ")).contains(it.next()), "Onbekend veld in bronbestand.");
    }
    static void version(JSONObject j) throws Exception {
        require(Integer.valueOf(1).equals(j.get("version")), "Alleen bronversie 1 is ondersteund.");
    }
    static class Source {
        final String name, type, url, id;
        final JSONObject data;
        Source(JSONObject j) throws Exception {
            data = j;
            type = required(j, "type");
            name = clean(required(j, "name"), 42);
            url = j.optString("url", "");
            require(!name.isEmpty(), "Bronnaam ontbreekt.");
            switch (type) {
                case "inline":
                    keys(j, "name type games");
                    games(j, this);
                    break;
                case "folder":
                    keys(j, "type name system url");
                    WebFolder.folder(url);
                    String console = Systems.canonical(required(j, "system"));
                    require(console != null && !console.equals(Systems.UNKNOWN),
                            "Kies een specifiek systeem.");
                    break;
                case "mojon":
                    keys(j, "type name");
                    require(Makers.NAME.equals(name), "Gebruik de officiële bronnaam.");
                    break;
                case "chip8":
                case "openemu":
                    require(Plus.label(type).equals(name), "Gebruik de officiële bronnaam.");
                case "homebrew":
                case "universal":
                    keys(j, "type name");
                    break;
                case "catalog":
                case "newznab":
                case "torznab":
                    keys(j, "name type url");
                    metadata(url, indexer());
                    break;
                default:
                    throw new Problem("Onbekend brontype.");
            }
            id = type + ":" + url + (url.isEmpty() && type.equals("inline") ? name : "");
        }
        boolean indexer() {
            return type.equals("torznab") || type.equals("newznab");
        }
        String info() {
            if (type.equals("folder"))
                return data.optString("system") + "   ·   " + url;
            if (type.equals("mojon"))
                return "archive.org   ·   CC BY-NC-SA 3.0";
            if (Plus.index(type))
                return type.equals("chip8") ? "JohnEarnest/chip8Archive" : "OpenEmu/OpenEmu-Update";
            if (type.equals("inline"))
                return data.optJSONArray("games").length() + " titels • lokaal";
            if (type.equals("universal"))
                return "db.universal-team.net";
            if (type.equals("homebrew"))
                return "hh3.gbdev.io";
            return url;
        }
        List<Game> fetch(Net net, String key, String q) throws Exception {
            switch (type) {
                case "folder":
                    require(key == null, "Webmappen zijn altijd openbaar.");
                    return WebFolder.fetch(net, this);
                case "mojon":
                    return Makers.fetch(net);
                case "inline":
                    return games(data, this);
                case "homebrew":
                    return hub(new JSONObject(net.meta(HUB, null, q, false)), name);
                case "universal":
                    return universal(new JSONArray(net.meta(UDB, null, "", false)), name);
                case "chip8":
                case "openemu":
                    return Plus.fetch(net, this);
                case "newznab":
                case "torznab":
                    require(!q.trim().isEmpty(), "Zoek eerst op titel.");
                    return Indexer.parse(net.meta(url, key, q, true), this, name);
                default:
                    JSONObject j = new JSONObject(net.meta(url, key, "", false));
                    keys(j, "version games");
                    version(j);
                    return games(j, this);
            }
        }
    }
    static List<Source> pack(String raw) throws Exception {
        require(raw.length() <= 1024 * 1024, "Bronpakket groter dan 1 MiB.");
        JSONObject j = new JSONObject(raw);
        keys(j, "version sources");
        version(j);
        JSONArray a = j.getJSONArray("sources");
        require(a.length() > 0 && a.length() <= 12, "Kies een pakket met 1 tot 12 bronnen.");
        List<Source> result = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            Source s = new Source(a.getJSONObject(i));
            require(ids.add(s.id), "Dubbele bron in het pakket.");
            result.add(s);
        }
        return result;
    }
    static List<Source> detect(Net net, String link, String local) throws Exception {
        if (Plus.LINK.equals(link))
            return Plus.bundle();
        if (link != null && link.regionMatches(true, 0, "duodeck:", 0, 8))
            throw new Problem("Onbekende pakketlink. Gebruik duodeck://packs/homebrew-plus");
        if (Net.UDB.equals(link) || Net.HUB.equals(link)) {
            boolean hub = Net.HUB.equals(link);
            return Collections.singletonList(new Source(new JSONObject()
                            .put("name", hub ? "Homebrew Hub" : "Universal-DB")
                            .put("type", hub ? "homebrew" : "universal")));
        }
        JSONObject source = new JSONObject();
        String raw = local;
        if (link != null) {
            boolean index = link.matches(".*/api/?");
            source.put("name", metadata(link, index).getHost())
                    .put("type", index ? "torznab" : "catalog")
                    .put("url", link);
            if (index)
                return Collections.singletonList(new Source(source));
            try {
                raw = net.meta(link, null, "", false);
            } catch (Net.PrivateSource locked) {
                return Collections.singletonList(new Source(source));
            }
        }
        require(raw != null && raw.length() <= MB, "Bronbestand te groot.");
        JSONObject doc = new JSONObject(raw);
        if (doc.has("sources"))
            return pack(raw);
        keys(doc, "version games");
        version(doc);
        if (link == null)
            source.put("type", "inline")
                    .put("name", "Import " + doc.getJSONArray("games").getJSONObject(0).getString("title"))
                    .put("games", doc.getJSONArray("games"));
        Source s = new Source(source);
        games(doc, s);
        return Collections.singletonList(s);
    }
    static final java.util.regex.Pattern MARKS = java.util.regex.Pattern.compile("[\u0300-\u036f]"),
                                         GAPS = java.util.regex.Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    // Only the shop search folds accents and punctuation. File identification and saved keys remain exact.
    static String searchText(String value) {
        String normal =
                java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        return GAPS.matcher(MARKS.matcher(normal).replaceAll("")).replaceAll(" ").trim();
    }
    static class Game {
        final String title, system, key;
        String author, description, licence, region, language, art, version, source, link = "", file = "";
        boolean offline, guide;
        String edition = "", searchLabel;
        Indexer indexer;
        Makers archive;
        String project = "", picture = "", crc32 = "", md5 = "", sha1 = "", mediaId;
        String locale() {
            return (region.equals("—") ? "" : "  ·  " + region)
                    + (language.equals("—") ? "" : "  ·  " + language);
        }
        Box.Ref ref;
        long bytes;
        Game(String title, String system, String source) {
            this.title = clean(title, 100);
            String canonical = Systems.canonical(system);
            this.system = system = canonical == null ? system : canonical;
            key = system + " " + PUNCT.matcher(this.title.toLowerCase(Locale.ROOT)).replaceAll("");
            this.source = source;
            author = "";
            description = "";
            licence = "Niet opgegeven";
            region = "—";
            language = "—";
            art = "";
            version = "";
        }
        void candidate(String url) {
            try {
                Box.magnet(url);
                link = url;
            } catch (Exception ignored) {
            }
        }
        boolean available() {
            return !offline && (ref != null || indexer != null || !link.isEmpty());
        }
        boolean unsupported() {
            return !offline && ref == null
                    && link.regionMatches(true, 0, "https://raw.githubusercontent.com/", 0,
                            "https://raw.githubusercontent.com/".length());
        }
        String key() {
            return guide ? key + " [catalogus]" : key;
        }
        String release() {
            if (version.isEmpty())
                return "";
            return "   ·   " + (Character.isDigit(version.charAt(0)) ? "v" : "") + version;
        }
        String details() {
            return system + "   /   " + source + release();
        }
        String status() {
            return offline          ? "Offline info"
                    : ref != null   ? "Gereed"
                    : unsupported() ? "Alleen info"
                    : available()   ? "Spelbestand"
                                    : "Alleen info";
        }
    }
    static List<Game> games(JSONObject j, Source source) throws Exception {
        List<Game> list = new ArrayList<>();
        JSONArray a = j.getJSONArray("games");
        require(a.length() > 0 && a.length() <= 2000, "Gebruik 1 tot 2000 titels per catalogus.");
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            keys(x,
                    "title system author description license region language art version link size crc32 md5 "
                            + "sha1");
            Game g = new Game(required(x, "title"), required(x, "system"), source.name);
            require(Files.SYSTEMS.contains(g.system) && !g.title.isEmpty(),
                    "Onbekend systeem of geen titel.");
            g.author = field(x, "author", "");
            g.description = field(x, "description", "");
            g.bytes = x.optLong("size", 0);
            g.licence = field(x, "license", g.licence);
            g.region = field(x, "region", "—");
            g.language = field(x, "language", "—");
            g.version = field(x, "version", "");
            g.art = field(x, "art", "");
            g.crc32 = field(x, "crc32", "");
            g.md5 = field(x, "md5", "");
            g.sha1 = field(x, "sha1", "");
            require(g.crc32.matches("(?i)([a-f0-9]{8})?") && g.md5.matches("(?i)([a-f0-9]{32})?")
                            && g.sha1.matches("(?i)([a-f0-9]{40})?"),
                    "Ongeldige ROM-controlesom.");
            if (x.has("link")) {
                String l = required(x, "link");
                Box.magnet(l);
                g.link = l;
                if (source.type.equals("inline") && l.startsWith("https:"))
                    require(https(l).getRawQuery() == null, "Geen URL-parameters in opgeslagen bestanden.");
                if (l.startsWith("https:"))
                    g.file = Files.safe(https(l).getPath());
            }
            list.add(g);
        }
        return list;
    }
    static List<Game> universal(JSONArray a, String label) throws Exception {
        List<Game> list = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || !x.optString("categories").contains("\"game\""))
                continue;
            JSONObject downloads = x.optJSONObject("downloads");
            if (downloads == null)
                continue;
            for (Iterator<String> it = downloads.keys(); it.hasNext();) {
                String file = it.next();
                JSONObject obj = downloads.optJSONObject(file);
                if (obj == null || !Files.supported(file))
                    continue;
                String sys = Files.system(file);
                if (!sys.equals("3DS") && !sys.equals("DS"))
                    sys = x.optString("systems").contains("3DS") ? "3DS" : "DS";
                Game g = new Game(x.optString("title", file), sys, label);
                g.file = clean(file, 150);
                g.bytes = obj.optLong("size");
                g.author = field(x, "author", "");
                g.description = field(x, "description", "");
                g.version = field(x, "version", "");
                g.licence = field(x, "license", "Niet opgegeven");
                g.candidate(obj.optString("url"));
                g.picture = Media.universal(x.optString("github"), x.optString("image"));
                list.add(g);
            }
        }
        return list;
    }
    static List<Game> hub(JSONObject j, String label) throws Exception {
        List<Game> list = new ArrayList<>();
        JSONArray a = j.getJSONArray("entries");
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || !"game".equals(x.optString("typetag")))
                continue;
            JSONArray fs = x.optJSONArray("files");
            String slug = x.optString("slug");
            if (fs == null || !slug.matches("[A-Za-z0-9._-]+") || slug.contains(".."))
                continue;
            for (int n = 0; n < fs.length(); n++) {
                JSONObject f = fs.optJSONObject(n);
                if (f == null || !f.optBoolean("playable"))
                    continue;
                String file = f.optString("filename");
                String filename = file.startsWith("files/") ? file.substring(6) : file;
                String sys = Files.system(filename);
                if (!Arrays.asList("GB", "GBC", "GBA", "NES").contains(sys)
                        || !filename.matches("[\\p{L}\\p{N} _.,!()'&+-]{1,150}") || filename.contains("..")
                        || filename.startsWith("."))
                    continue;
                Game g = new Game(x.optString("title", slug), sys, label);
                Object author = x.opt("developer");
                if (author instanceof JSONArray)
                    author = ((JSONArray) author).opt(0);
                if (author instanceof JSONObject)
                    author = ((JSONObject) author).opt("name");
                g.author = author instanceof String ? clean((String) author, 64) : "";
                g.licence = field(x, "gameLicense", field(x, "license", "Niet opgegeven"));
                g.version = field(f, "version", "");
                g.description = field(x, "description", "");
                g.file = clean(filename, 150);
                String repo = sys.equals("GBA") ? "gbadev-org/games"
                        : sys.equals("NES")     ? "nesdev-org/homebrew-db"
                                                : "gbdev/database";
                g.candidate("https://raw.githubusercontent.com/" + repo + "/master/entries/" + enc(slug) + "/"
                        + (file.startsWith("files/") ? "files/" : "") + enc(filename));
                JSONArray shots = x.optJSONArray("screenshots");
                if (shots != null && shots.optString(0).matches("[a-zA-Z0-9_ .-]{1,120}"))
                    g.picture = "https://raw.githubusercontent.com/" + repo + "/master/entries/" + enc(slug)
                            + "/" + enc(shots.optString(0));
                list.add(g);
            }
        }
        return list;
    }
    static List<Game> torznab(String xml, String label) throws Exception {
        return Indexer.parse(xml, null, label);
    }
    static List<Game> library(JSONArray rows, boolean web) throws Exception {
        return library(rows, web, false);
    }
    static List<Game> library(JSONArray rows, boolean web, boolean usenet) throws Exception {
        List<Game> result = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject j = rows.getJSONObject(i);
            long id = j.optLong("id", -1);
            if (id < 0)
                continue;
            try {
                Box.State st = new Box.State(j);
                for (Box.Item f : st.files) {
                    Game g = new Game(f.name.substring(0, f.name.lastIndexOf('.')), Files.system(f.name),
                            "Mijn TorBox");
                    g.file = f.name;
                    g.bytes = f.size;
                    g.ref = new Box.Ref(web, usenet, id);
                    result.add(g);
                }
            } catch (Problem ignored) {
            }
        }
        return result;
    }
    static class Group {
        final List<Game> choices = new ArrayList<>();
        final Set<String> links = new HashSet<>();
        Game first() {
            return choices.get(0);
        }
        boolean available() {
            for (Game g : choices)
                if (g.available() && !g.unsupported())
                    return true;
            return false;
        }
    }
    static List<Group> filter(Collection<List<Game>> feeds, String q, String system, Set<String> stars) {
        Map<String, Group> rows = new LinkedHashMap<>();
        String query = searchText(q);
        for (List<Game> feed : feeds)
            for (Game g : feed) {
                if (system.equals("★") ? !stars.contains(g.key())
                                       : !system.equals("Alles") && !system.equals(g.system))
                    continue;
                if (!query.isEmpty()
                        && !searchText(g.title + " " + g.author + " " + g.file + " " + g.system + " "
                                + Systems.label(g.system) + " " + Systems.folder(g.system))
                                .contains(query))
                    continue;
                Group row = rows.computeIfAbsent(g.key(), k -> new Group());
                if (g.offline && !row.choices.isEmpty() && row.first().available())
                    continue;
                if (g.available())
                    row.choices.removeIf(x -> x.offline);
                if (!g.link.isEmpty() && !row.links.add(g.link))
                    continue;
                if (!row.choices.isEmpty()
                        && (g.ref != null && row.first().ref == null || g.available() && !row.available()
                                || g.available() && !g.unsupported() && row.first().unsupported()))
                    row.choices.add(0, g);
                else
                    row.choices.add(g);
            }
        return new ArrayList<>(rows.values());
    }
}
