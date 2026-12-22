package nl.duodeck;
import static nl.duodeck.Net.*;

import android.util.Xml;
import java.io.*;
import java.util.*;
import org.json.*;
import org.xmlpull.v1.*;

final class Catalog {
    static String clean(String v, int max) {
        String s = v.replaceAll("[\\p{Cntrl}\\p{Cf}]+", " ").trim();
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
                case "chip8":
                case "openemu":
                    require(Plus.label(type).equals(name), "Gebruik de officiële bronnaam.");
                case "homebrew":
                case "universal":
                    keys(j, "type name");
                    break;
                case "catalog":
                case "torznab":
                    keys(j, "name type url");
                    metadata(url, type.equals("torznab"));
                    break;
                default:
                    throw new Problem("Onbekend brontype.");
            }
            id = type + ":" + url + (url.isEmpty() && type.equals("inline") ? name : "");
        }
        String info() {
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
                case "inline":
                    return games(data, this);
                case "homebrew":
                    return hub(new JSONObject(net.meta(HUB, null, q, false)), name);
                case "universal":
                    return universal(new JSONArray(net.meta(UDB, null, "", false)), name);
                case "chip8":
                case "openemu":
                    return Plus.fetch(net, this);
                case "torznab":
                    return torznab(net.meta(url, key, q, true), name);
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
    static class Game {
        final String title, system, key;
        String author, description, licence, region, language, art, version, source, link = "", file = "";
        boolean offline;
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
            key = system + " " + this.title.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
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
            return !offline && (ref != null || !link.isEmpty());
        }
        boolean unsupported() {
            return !offline && ref == null && link.regionMatches(true, 0,
                    "https://raw.githubusercontent.com/", 0, "https://raw.githubusercontent.com/".length());
        }
        String key() {
            return key;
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
            return offline        ? "Offline info"
                    : ref != null ? "Mijn TorBox"
                    : unsupported() ? "Alleen info"
                    : available() ? "Nog te controleren"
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
        require(!xml.contains("<!DOCTYPE") && !xml.contains("<!ENTITY"), "Onveilig XML-document.");
        XmlPullParser p = Xml.newPullParser();
        p.setInput(new StringReader(xml));
        List<Game> list = new ArrayList<>();
        String title = null, link = null;
        for (int e = p.getEventType(); e != XmlPullParser.END_DOCUMENT; e = p.next()) {
            String tag = p.getName();
            if (e == XmlPullParser.START_TAG) {
                if ("item".equals(tag)) {
                    title = "";
                    link = null;
                }
                if (title == null)
                    continue;
                if ("title".equals(tag))
                    title = p.nextText();
                if ("attr".equals(tag) && "magneturl".equals(p.getAttributeValue(null, "name")))
                    link = p.getAttributeValue(null, "value");
                if ("link".equals(tag)) {
                    String l = p.nextText();
                    if (l.startsWith("magnet:?"))
                        link = l;
                }
                if ("enclosure".equals(tag)) {
                    String url = p.getAttributeValue(null, "url");
                    if (url != null && url.startsWith("magnet:?"))
                        link = url;
                }
            } else if (e == XmlPullParser.END_TAG && "item".equals(tag)) {
                if (title != null && link != null && !title.isEmpty() && link.startsWith("magnet:?")) {
                    Game g = new Game(title, "Overig", label);
                    g.candidate(link);
                    if (g.available())
                        list.add(g);
                }
                title = null;
                if (list.size() >= 50)
                    break;
            }
        }
        return list;
    }
    static List<Game> library(JSONArray rows, boolean web) throws Exception {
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
                    g.ref = new Box.Ref(web, id);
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
                if (g.available())
                    return true;
            return false;
        }
    }
    static List<Group> filter(Collection<List<Game>> feeds, String q, String system, Set<String> stars) {
        Map<String, Group> rows = new LinkedHashMap<>();
        String query = q.toLowerCase(Locale.ROOT);
        for (List<Game> feed : feeds)
            for (Game g : feed) {
                if (system.equals("★") ? !stars.contains(g.key())
                                       : !system.equals("Alles") && !system.equals(g.system))
                    continue;
                if (!(g.title + " " + g.author + " " + g.file + " " + g.system + " "
                            + Systems.label(g.system))
                                .toLowerCase(Locale.ROOT)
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
