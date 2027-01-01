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
                         LANGUAGE = Pattern.compile(
                                 "\\(((?:(?:En|Fr|De|Es|It|Nl|Pt|Ja|Ko|Zh|Sv|No|Da|Fi|Pl|Ru|Ca|El|Hr|Hu|Cs|Sk|Ro|Tr|Uk|Ar|He)(?:-[A-Za-z]{2,4})?)(?:,(?:(?:En|Fr|De|Es|It|Nl|Pt|Ja|Ko|Zh|Sv|No|Da|Fi|Pl|Ru|Ca|El|Hr|Hu|Cs|Sk|Ro|Tr|Uk|Ar|He)(?:-[A-Za-z]{2,4})?))*)\\)"),
                         REGION_TAG = Pattern.compile(
                                 "(?i)\\(((?:USA|Europe|Japan|World|Australia|New Zealand|Canada|Brazil|Korea|China|Taiwan|Hong Kong|Asia|France|Germany|Spain|Italy|Netherlands|Belgium|Austria|Switzerland|Sweden|Norway|Denmark|Finland|Poland|Portugal|Greece|Ireland|Russia|UK|United Kingdom|Scandinavia)(?:,\\s*(?:USA|Europe|Japan|World|Australia|New Zealand|Canada|Brazil|Korea|China|Taiwan|Hong Kong|Asia|France|Germany|Spain|Italy|Netherlands|Belgium|Austria|Switzerland|Sweden|Norway|Denmark|Finland|Poland|Portugal|Greece|Ireland|Russia|UK|United Kingdom|Scandinavia))*)\\)"),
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
        return libretroImage("Named_Boxarts", title);
    }
    String snap(String title) {
        return libretroImage("Named_Snaps", title);
    }
    String titleScreen(String title) {
        return libretroImage("Named_Titles", title);
    }
    private String libretroImage(String kindDir, String title) {
        String file = THUMB.matcher(title).replaceAll("_");
        return "https://raw.githubusercontent.com/libretro-thumbnails/" + repo + "/master/" + kindDir + "/"
                + enc(file) + ".png";
    }
    private static final String REG_TOK =
            "(?:USA|US|U\\.S\\.(?:A\\.)?|NTSC-?[UJ]|Europe|EUR|EU|PAL|Japan|JPN|JP|World|Australia|Canada|Brazil|Korea|China|Taiwan|Asia|France|Germany|Spain|Italy|Netherlands|Dutch|NL|Sweden|UK|U\\.K\\.|United Kingdom|Scandinavia)";
    private static final Pattern TAG_BLOCK = Pattern.compile("[(\\[]([^)\\]]+)[)\\]]"),
            DASH_SUFFIX = Pattern.compile("(?i)(?:^|\\s)[-–—]\\s*(" + REG_TOK + "(?:\\s*[,/]\\s*" + REG_TOK + ")*)$");

    private static final Pattern FILE_REGION = Pattern.compile("[_.-](USA|EUR|JPN|US|EU|JP|NTSC-U|NTSC-J|PAL)$");

    static boolean languageBlock(String text) {
        return LANGUAGE.matcher("(" + text.replace(" ", "").replace('_', ',') + ")").matches();
    }

    static String parseRegion(String raw) {
        if (raw == null || raw.isEmpty())
            return "—";
        Matcher m = REGION_TAG.matcher(raw);
        if (m.find())
            return clean(m.group(1), 64);
        // Inspect ONLY parenthesized/bracketed tags or trailing dash suffix — never title words
        // (avoids false positives like "Super Mario World" -> "World" or "The Last of Us" -> "USA").
        StringBuilder tagText = new StringBuilder();
        Matcher tm = TAG_BLOCK.matcher(raw);
        while (tm.find())
            if (!languageBlock(tm.group(1)))
                tagText.append('(').append(tm.group(1)).append(") ");
        Matcher dm = DASH_SUFFIX.matcher(raw);
        if (dm.find())
            tagText.append('(').append(dm.group(1).trim()).append(')');
        if (tagText.length() == 0) {
            Matcher suffix = FILE_REGION.matcher(raw);
            if (suffix.find())
                tagText.append('(').append(suffix.group(1)).append(')');
        }
        String tags = tagText.toString();
        if (tags.isEmpty())
            return "—";
        if (RegionPref.includes(tags, RegionPref.USA))
            return "USA";
        if (RegionPref.isUsa(tags))
            return "Canada";
        if (RegionPref.isEurope(tags) && !RegionPref.includes(tags, RegionPref.EUROPE))
            return "Australia";
        if (RegionPref.isEurope(tags))
            return "Europe";
        if (RegionPref.isJapan(tags))
            return "Japan";
        if (RegionPref.isWorld(tags))
            return "World";
        return "—";
    }
    static String parseLanguage(String raw) {
        if (raw == null || raw.isEmpty())
            return "—";
        Matcher lang = LANGUAGE.matcher(raw);
        return lang.find() ? lang.group(1).replace(",", ", ") : "—";
    }
    static String parseVersion(String raw) {
        if (raw == null || raw.isEmpty())
            return "";
        Matcher version = RELEASE.matcher(raw);
        return version.find() ? version.group(1) : "";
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
        g.region = region.isEmpty() ? parseRegion(full) : region;
        g.language = parseLanguage(full);
        g.version = parseVersion(full);
        return g;
    }
    List<Game> parse(byte[] data) throws Exception {
        require(data.length > 10 && data.length <= 8 * MB, "De titellijst is ongeldig.");
        List<Game> games = new ArrayList<>();
        boolean game = false, header = false;
        String label = "", region = "", rom = "";
        int parts = 0;
        long totalBytes = 0L;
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
                    require(!game, "Onvolledige titel in de lijst.");
                    game = true;
                    label = region = rom = "";
                    parts = 0;
                    totalBytes = 0L;
                } else if (game && (line.startsWith("rom ") || line.startsWith("rom("))) {
                    if (parts++ == 0)
                        rom = line;
                    Matcher rm = ROM.matcher(line);
                    if (rm.matches())
                        totalBytes += Indexer.size(rm.group(2));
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
                    } else if (parts > 1 && totalBytes > 0 && totalBytes <= Files.MAX) {
                        g.bytes = totalBytes;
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
    /** Read a reference list without writing anything until the complete reply has been parsed. */
    byte[] fetch(Net net) throws Exception {
        try (Reply r = net.transport.send(https(url()), null, null, null)) {
            require(r.status == 200 && r.location == null
                            && (r.type.equals("text/plain") || r.type.equals("application/octet-stream"))
                            && r.size <= 8 * MB,
                    "Titellijst nu niet beschikbaar.");
            byte[] raw = read(r.in, 8 * MB);
            require(r.size < 0 || raw.length == r.size, "Onvolledige titellijst. Probeer het opnieuw.");
            return raw;
        }
    }
    List<Game> refresh(Context c, Net net) throws Exception {
        byte[] raw = fetch(net);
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
