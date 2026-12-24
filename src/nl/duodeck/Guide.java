package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;

/** Public reference metadata. DAT files describe editions; they never supply download URLs. */
final class Guide {
    static final String BASE = "https://raw.githubusercontent.com/libretro/libretro-database/master/metadat/";
    static final Map<String, Guide> all = new LinkedHashMap<>();
    static final Pattern NAME = Pattern.compile("^name\\s+\"(.+)\"$"),
                         REGION = Pattern.compile("^region\\s+\"(.+)\"$"),
                         ROM = Pattern.compile(
                                 "^rom\\s*\\(\\s*name\\s+\"(.+?)\"\\s+size\\s+(\\d{1,15})(.*)\\)$"),
                         HASH = Pattern.compile("\\s(crc|md5|sha1)\\s+([0-9a-fA-F]+)(?=\\s|$)"),
                         LANGUAGE = Pattern.compile("\\((?:[A-Z][a-z],)+[A-Z][a-z]\\)"),
                         RELEASE = Pattern.compile(
                                 "(?i)\\((Rev [^)]*|v[0-9.]+|Demo|Beta[^)]*|Proto[^)]*|Disc [^)]*)\\)"),
                         END = Pattern.compile(" (?:\\([^()]*\\)\\s*)+$"),
                         THUMB = Pattern.compile("[&*/:\"\\x60<>?\\\\|]");
    final String code, kind, system, repo;
    Guide(String[] values) {
        code = values[0];
        kind = values[1];
        system = values[2];
        repo = system.replace(" (Digital)", "").replace(" ", "_");
    }
    static synchronized void init(Context c) {
        if (!all.isEmpty())
            return;
        try (BufferedReader r = new BufferedReader(
                     new InputStreamReader(c.getAssets().open("indexes.txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] fields = line.split("\\|", -1);
                if (fields.length != 3 || !Systems.entries.containsKey(fields[0])
                        || !fields[1].matches("no-intro|redump") || !fields[2].matches("[\\w .()+-]+")
                        || fields[2].contains(".."))
                    throw new IllegalStateException();
                all.put(fields[0], new Guide(fields));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
    String brand() {
        return kind.equals("no-intro") ? "No-Intro" : "Redump";
    }
    String url() {
        return BASE + kind + "/" + enc(system) + ".dat";
    }
    String thumbnail(String title) {
        String file = THUMB.matcher(title).replaceAll("_");
        return "https://raw.githubusercontent.com/libretro-thumbnails/" + repo + "/master/Named_Boxarts/"
                + enc(file) + ".png";
    }
    static String title(String full) {
        String name = END.matcher(full).replaceFirst("").trim();
        if (name.isEmpty())
            return full;
        return name;
    }
    Game entry(String full, String region) {
        Game g = new Game(title(full), code, brand());
        g.guide = true;
        g.edition = full;
        g.region = region.isEmpty() ? "—" : region;
        Matcher lang = LANGUAGE.matcher(full);
        if (lang.find())
            g.language = lang.group().replace("(", "").replace(")", "").replace(",", ", ");
        Matcher version = RELEASE.matcher(full);
        if (version.find())
            g.version = version.group(1);
        return g;
    }
    List<Game> parse(byte[] data) throws Exception {
        require(data.length > 10 && data.length <= 8 * MB, "De titellijst is ongeldig.");
        List<Game> games = new ArrayList<>();
        boolean game = false, header = false;
        String label = "", region = "", rom = "";
        int parts = 0;
        try (BufferedReader r =
                        new BufferedReader(new InputStreamReader(new ByteArrayInputStream(data), "UTF-8"))) {
            for (String line; (line = r.readLine()) != null;) {
                require(line.length() <= 8192, "Onverwachte titellijst.");
                line = line.trim();
                if (line.isEmpty())
                    continue;
                if (!header) {
                    require(line.replace("\uFEFF", "").startsWith("clrmamepro ("),
                            "Geen geldige DAT-titellijst.");
                    header = true;
                } else if (line.equals("game (") || line.equals("game(")) {
                    game = true;
                    label = region = rom = "";
                    parts = 0;
                } else if (game && (line.startsWith("rom ") || line.startsWith("rom("))) {
                    if (parts++ == 0)
                        rom = line;
                } else if (game && line.equals(")")) {
                    game = false;
                    if (label.isEmpty() || label.length() > 270 || label.contains("://"))
                        continue;
                    require(games.size() < 26000, "Deze lijst is te groot.");
                    Game g = entry(label, region);
                    if (parts == 1) {
                        Matcher file = ROM.matcher(rom);
                        if (file.matches() && !file.group(1).contains("/") && !file.group(1).contains("\\")) {
                            g.file = clean(file.group(1), 270);
                            g.bytes = Indexer.size(file.group(2));
                            Matcher hash = HASH.matcher(file.group(3));
                            while (hash.find()) {
                                String value = hash.group(2);
                                if (hash.group(1).equals("crc") && value.length() == 8)
                                    g.crc32 = value;
                                if (hash.group(1).equals("md5") && value.length() == 32)
                                    g.md5 = value;
                                if (hash.group(1).equals("sha1") && value.length() == 40)
                                    g.sha1 = value;
                            }
                        }
                    }
                    games.add(g);
                } else if (game && line.startsWith("name ")) {
                    Matcher name = NAME.matcher(line);
                    if (name.matches())
                        label = clean(name.group(1), 280);
                } else if (game && line.startsWith("region ")) {
                    Matcher area = REGION.matcher(line);
                    if (area.matches())
                        region = clean(area.group(1), 64);
                }
            }
        }
        require(!game && !games.isEmpty(), "Geen complete lijst gevonden.");
        return games;
    }
    File file(Context context) {
        return new File(context.getFilesDir(), "titles-" + code + ".dat");
    }
    List<Game> local(Context c) throws Exception {
        AtomicFile file = new AtomicFile(file(c));
        try (InputStream in = file.openRead()) {
            return parse(read(in, 8 * MB));
        }
    }
    List<Game> refresh(Context c, Net net) throws Exception {
        byte[] raw;
        try (Reply r = net.transport.send(https(url()), null, null, null)) {
            require(r.status == 200 && r.location == null
                            && (r.type.equals("text/plain") || r.type.equals("application/octet-stream"))
                            && r.size <= 8 * MB,
                    "Titellijst nu niet beschikbaar.");
            raw = read(r.in, 8 * MB);
        }
        List<Game> data = parse(raw);
        AtomicFile target = new AtomicFile(file(c));
        FileOutputStream out = null;
        try {
            out = target.startWrite();
            out.write(raw);
            target.finishWrite(out);
        } catch (IOException noSpace) {
            target.failWrite(out);
            throw new Problem("Geen ruimte voor de lokale titellijst.");
        }
        return data;
    }
    // Only public DAT rows can enter the favourites cache. No link, result or account is kept.
    static void pin(SharedPreferences prefs, Game game, boolean keep) {
        String pin = "guide." + game.key();
        SharedPreferences.Editor ed = prefs.edit();
        if (!keep)
            ed.remove(pin);
        else if (game.guide) {
            try {
                ed.putString(pin,
                        new JSONObject()
                                .put("system", game.system)
                                .put("name", game.edition)
                                .put("region", game.region)
                                .put("file", game.file)
                                .put("size", game.bytes)
                                .put("crc", game.crc32)
                                .put("md5", game.md5)
                                .put("sha1", game.sha1)
                                .toString());
            } catch (Exception ignored) {
            }
        }
        ed.apply();
    }
    static List<Game> pins(SharedPreferences prefs, Set<String> stars) {
        List<Game> saved = new ArrayList<>();
        for (String key : stars) {
            String raw = prefs.getString("guide." + key, null);
            if (raw == null)
                continue;
            try {
                JSONObject o = new JSONObject(raw);
                Guide index = all.get(o.getString("system"));
                if (index == null)
                    continue;
                Game g = index.entry(o.getString("name"), o.getString("region"));
                g.file = o.getString("file");
                g.bytes = o.getLong("size");
                g.crc32 = o.getString("crc");
                g.md5 = o.getString("md5");
                g.sha1 = o.getString("sha1");
                if (key.equals(g.key()))
                    saved.add(g);
            } catch (Exception ignored) {
            }
        }
        return saved;
    }
}
