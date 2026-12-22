package nl.duodeck;

import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.content.Context;
import android.content.Intent;
import android.util.Xml;
import java.io.*;
import java.util.*;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;

/** A package link selects one local, signed manifest. No user-controlled network endpoints. */
final class Plus {
    static final String LINK = "duodeck://packs/homebrew-plus";
    static final String OPEN = "https://raw.githubusercontent.com/OpenEmu/OpenEmu-Update/master/games.xml";
    static final String CHIP = "https://raw.githubusercontent.com/JohnEarnest/chip8Archive/master/programs.json";
    private static volatile String manifest;
    private static String selection;
    private static Set<String> reviewed;

    static boolean accepts(Intent i) {
        return i != null && Intent.ACTION_VIEW.equals(i.getAction()) && LINK.equals(i.getDataString());
    }
    static boolean index(String type) {
        return "openemu".equals(type) || "chip8".equals(type);
    }
    static String label(String type) {
        return "openemu".equals(type) ? "OpenEmu" : "CHIP-8 Archive";
    }
    private static String text(Context c, String file) throws Exception {
        try (InputStream in = c.getAssets().open(file)) {
            return new String(read(in, MB), "UTF-8");
        }
    }
    static synchronized void init(Context c) throws Exception {
        if (manifest != null)
            return;
        String raw = text(c, "homebrew-plus.json");
        Set<String> assets = new HashSet<>();
        for (Source s : pack(raw))
            if (s.type.equals("inline"))
                for (Game g : games(s.data, s)) {
                    require(release(https(g.link)), "Ongeldige makerrelease.");
                    assets.add(g.link);
                }
        selection = text(c, "plus-selectie.json");
        reviewed = Collections.unmodifiableSet(assets);
        manifest = raw;
    }
    static List<Source> bundle() throws Exception {
        require(manifest != null, "Pakket ontbreekt. Installeer DuoDeck opnieuw.");
        return pack(manifest);
    }
    static boolean original(List<Source> sources) {
        if (manifest == null)
            return false;
        try {
            List<Source> expected = bundle();
            if (sources.size() != expected.size())
                return false;
            for (int i = 0; i < sources.size(); i++)
                if (!expected.get(i).data.toString().equals(sources.get(i).data.toString()))
                    return false;
            return true;
        } catch (Exception e) {
            return false;
        }
    }
    static void identify(Game g) throws Exception {
        if (manifest != null && reviewed.contains(g.link) && g.system.equals(Files.system(g.file))) {
            String[] parts = https(g.link).getRawPath().split("/");
            g.project = parts[1] + "/" + parts[2];
        }
    }
    static List<Game> selection(Source s) throws Exception {
        require(index(s.type) && manifest != null, "Onbekende spelindex.");
        JSONArray games = new JSONObject(selection).getJSONArray(s.type);
        return Catalog.games(new JSONObject().put("games", games), s);
    }
    // All requests below are for fixed metadata documents, never a file, redirect, search or account.
    private static String metadata(Net net, String url, boolean xml) throws Exception {
        try (Reply r = net.transport.send(https(url), null, null, null)) {
            require(r.status != 403 && r.status != 429, "GitHub-limiet · probeer later");
            require(r.status == 200, "Index tijdelijk niet beschikbaar.");
            require(r.type.equals("text/plain") || (xml
                            ? r.type.equals("text/xml") || r.type.equals("application/xml")
                            : r.type.equals("application/json")),
                    "De bron geeft geen metadata terug.");
            return new String(read(r.in, MB), "UTF-8");
        }
    }
    static List<Game> fetch(Net net, Source s) throws Exception {
        List<Game> valid = selection(s);
        boolean xml = s.type.equals("openemu");
        String response = metadata(net, xml ? OPEN : CHIP, xml);
        List<Game> result = xml ? openemu(response, valid) : chip8(response, valid);
        require(!result.isEmpty(), "Geen goedgekeurde spellen in de index.");
        return result;
    }
    static List<Game> openemu(String raw, List<Game> valid) throws Exception {
        require(!raw.contains("<!DOCTYPE") && !raw.contains("<!ENTITY"), "Geen XML-entiteiten toegestaan.");
        Map<String, Game> files = new HashMap<>();
        for (Game g : valid) files.put(g.link, g);
        XmlPullParser x = Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        x.setInput(new StringReader(raw));
        List<Game> games = new ArrayList<>();
        for (int e = x.next(); e != XmlPullParser.END_DOCUMENT; e = x.next()) {
            if (e != XmlPullParser.START_TAG || !x.getName().equals("game"))
                continue;
            Game g = files.get(x.getAttributeValue(null, "file"));
            if (g == null || !g.title.equals(x.getAttributeValue(null, "name"))
                    || !g.author.equals(x.getAttributeValue(null, "developer"))
                    || !("openemu.system." + g.system.toLowerCase(Locale.ROOT))
                                .equals(x.getAttributeValue(null, "system")))
                continue;
            files.remove(g.link);
            games.add(g);
        }
        return games;
    }
    static List<Game> chip8(String raw, List<Game> valid) throws Exception {
        JSONObject programs = new JSONObject(raw);
        List<Game> games = new ArrayList<>();
        for (Game g : valid) {
            JSONObject item = programs.optJSONObject(g.file.substring(0, g.file.length() - 4));
            if (item == null || !g.title.equals(item.optString("title")))
                continue;
            String platform = item.optString("platform");
            String variant = "chip8".equals(platform) ? "CHIP-8"
                    : "schip".equals(platform)        ? "Super-CHIP"
                    : "xochip".equals(platform)       ? "XO-CHIP" : "";
            JSONArray authors = item.optJSONArray("authors");
            if (!g.version.equals(variant) || authors == null || authors.length() > 10)
                continue;
            List<String> names = new ArrayList<>();
            for (int i = 0; i < authors.length(); i++) names.add(authors.optString(i));
            if (String.join(" · ", names).equals(g.author))
                games.add(g);
        }
        return games;
    }
    // On demand, one public API call for one approved project. A new tag must still
    // publish this exact file (allow the embedded version number to change).
    static Game latest(Net net, Game base) throws Exception {
        require(!base.project.isEmpty() && reviewed.contains(base.link)
                        && base.link.startsWith("https://github.com/" + base.project + "/releases/download/"),
                "Onbekend project.");
        JSONObject j = new JSONObject(metadata(net,
                "https://api.github.com/repos/" + base.project + "/releases/latest", false));
        String tag = required(j, "tag_name");
        String repo = "https://github.com/" + base.project + "/releases/";
        require(Boolean.FALSE.equals(j.opt("draft")) && Boolean.FALSE.equals(j.opt("prerelease"))
                        && tag.matches("[A-Za-z0-9][A-Za-z0-9_.+-]{0,47}") && !tag.contains("..")
                        && (repo + "tag/" + tag).equals(j.optString("html_url")), "Onbekende release.");
        JSONArray assets = j.getJSONArray("assets");
        String want = base.file;
        if (!base.version.isEmpty() && want.contains("-" + base.version + "."))
            want = want.replace("-" + base.version + ".", "-" + tag + ".");
        else if (want.contains("-" + base.version.replaceFirst("^v", "") + "."))
            want = want.replace("-" + base.version.replaceFirst("^v", "") + ".",
                    "-" + tag.replaceFirst("^v", "") + ".");
        String expected = repo + "download/" + tag + "/" + want;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if (!want.equals(a.optString("name")) || !expected.equals(a.optString("browser_download_url"))
                    || !"uploaded".equals(a.optString("state")) || a.optLong("size") <= 0
                    || !release(https(expected)) || !base.system.equals(Files.system(want)))
                continue;
            Game g = new Game(base.title, base.system, base.source);
            g.file = want;
            g.author = base.author;
            g.description = base.description;
            g.bytes = a.getLong("size");
            g.version = tag;
            g.licence = tag.equals(base.version) ? base.licence : "Nieuwe versie · controleer de voorwaarden";
            g.link = expected;
            return g;
        }
        throw new Problem("Geen passend spelbestand in de nieuwste release.");
    }
}
