package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** Only anonymous public browse metadata. Never persist a raw response, magnet, token or candidate. */
final class Offline {
    private static final Pattern REJECT = Pattern.compile("(?i)(://|^//"
            + "|www\\.|magnet:|https?%|[@=\\\\]|[?&][a-z0-9_]+="
            + "|(?:token|bearer|apikey|password|signature)\\s*[:=]"
            + "|[0-9a-f]{40}|[a-z0-9]{40}"
            + "|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
            + "|eyj[a-z0-9_-]{10,}\\.[a-z0-9_-]{10,}"
            + "|(?:gh[pousr]|github_pat)_[a-z0-9_]{16,})");
    final List<Game> games;
    final long time;
    Offline(List<Game> games, long time) {
        this.games = games;
        this.time = time;
    }
    static boolean allowed(String id) {
        return id != null && id.endsWith(":") && RomSources.isBuiltin(id.substring(0, id.length() - 1));
    }
    static String safe(String value, int limit) {
        if (value == null)
            return "";
        String s = clean(value, limit);
        return s.contains("/") || REJECT.matcher(s).find() ? "" : s;
    }
    static List<Game> snapshot(List<Game> source) {
        List<Game> result = new ArrayList<>();
        for (Game g : source) {
            if (g.ref != null || !Files.SYSTEMS.contains(g.system))
                continue;
            // A slash alone is meaningful in a display name such as "Raptor DS/3DS".
            // A spaced ampersand in a title is typography, not a query delimiter.
            String title = REJECT.matcher(g.title.replace(" & ", " ")).find() ? "" : g.title;
            if (title.isEmpty())
                continue;
            Game x = new Game(title, g.system, g.source);
            x.author = safe(g.author, 64);
            x.version = safe(g.version, 48);
            x.licence = safe(g.licence, 90);
            x.file = safe(g.file, 150);
            if (x.licence.isEmpty())
                x.licence = "Niet opgegeven";
            x.description = safe(g.description, 300);
            String reg = safe(g.region, 48);
            x.region = reg.isEmpty() ? "—" : reg;
            String lang = safe(g.language, 48);
            x.language = lang.isEmpty() ? "—" : lang;
            x.genre = safe(Main.genreOf(g), 64);
            x.bytes = g.bytes > 0 && g.bytes <= Files.MAX ? g.bytes : 0;
            x.offline = true;
            x.mediaId = Media.id(g);
            result.add(x);
            if (result.size() >= 5000)
                break;
        }
        return result;
    }
    private static AtomicFile file(Context c, String id) {
        if (!allowed(id))
            throw new IllegalArgumentException();
        return new AtomicFile(
                new File(c.getNoBackupFilesDir(), id.substring(0, id.length() - 1) + ".catalogue-v1"));
    }
    static synchronized void forget(Context c, String id) {
        if (allowed(id))
            file(c, id).delete();
    }
    /** Preserve title+system for starred items from retired sources, then delete obsolete disk caches. */
    static synchronized void cleanupLegacy(Context c, SharedPreferences prefs, Set<String> stars) {
        File dir = c.getNoBackupFilesDir();
        if (dir == null)
            return;
        File[] files = dir.listFiles((d, name) -> name.endsWith(".catalogue-v1")
                && !allowed(name.substring(0, name.length() - ".catalogue-v1".length()) + ":"));
        if (files == null)
            return;
        SharedPreferences.Editor ed = prefs.edit();
        boolean changed = false;
        for (File f : files) {
            if (!stars.isEmpty()) {
                try (InputStream in = new AtomicFile(f).openRead()) {
                    JSONObject j = new JSONObject(new String(read(in, 4 * MB), "UTF-8"));
                    JSONArray a = j.optJSONArray("games");
                    for (int i = 0; a != null && i < a.length(); i++) {
                        JSONArray row = a.optJSONArray(i);
                        if (row == null || row.length() < 2)
                            continue;
                        String title = safe(row.optString(0), 100);
                        String system = row.optString(1);
                        if (title.isEmpty() || !Systems.entries.containsKey(system))
                            continue;
                        Game probe = new Game(title, system, "");
                        if (stars.contains(probe.key())
                                && !prefs.contains("guide." + probe.key())
                                && !prefs.contains("star." + probe.key())) {
                            ed.putString("star." + probe.key(),
                                    new JSONObject().put("title", probe.title)
                                            .put("system", probe.system).toString());
                            changed = true;
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            f.delete();
        }
        if (changed)
            ed.apply();
    }
    /** Returns the safe list that was written, so nobody has to make it a second time. */
    static synchronized List<Game> put(Context c, String id, List<Game> rows, long time) throws Exception {
        if (!allowed(id))
            return Collections.emptyList();
        JSONArray a = new JSONArray();
        List<Game> veilig = snapshot(rows);
        for (Game g : veilig) {
            a.put(new JSONArray()
                            .put(g.title)
                            .put(g.system)
                            .put(g.author)
                            .put(g.version)
                            .put(g.licence)
                            .put(g.file)
                            .put(g.description)
                            .put(g.mediaId)
                            .put(g.bytes)
                            .put(g.region)
                            .put(g.language)
                            .put(g.genre));
        }
        require(a.length() > 0, "Lege catalogus. Vorige versie behouden.");
        byte[] bytes = utf(new JSONObject().put("v", 1).put("time", time).put("games", a).toString());
        require(bytes.length < 4 * MB, "Catalogus te groot voor offline gebruik.");
        AtomicFile f = file(c, id);
        FileOutputStream out = f.startWrite();
        try {
            out.write(bytes);
            f.finishWrite(out);
        } catch (Exception e) {
            f.failWrite(out);
            throw e;
        }
        return veilig;
    }
    static synchronized Offline get(Context c, Source s) {
        if (!allowed(s.id))
            return null;
        try (InputStream in = file(c, s.id).openRead()) {
            JSONObject j = new JSONObject(new String(read(in, 4 * MB), "UTF-8"));
            long time = j.getLong("time");
            JSONArray a = j.getJSONArray("games");
            require(j.getInt("v") == 1 && time > 0 && time <= System.currentTimeMillis() + 60000
                            && a.length() <= 5000,
                    "Ongeldige kopie.");
            List<Game> rows = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONArray x = a.getJSONArray(i);
                Game g = new Game(x.getString(0), x.getString(1), s.name);
                g.author = x.getString(2);
                g.version = x.getString(3);
                g.licence = x.getString(4);
                g.file = x.getString(5);
                g.description = x.getString(6);
                if (x.optString(7).matches("[a-f0-9]{64}"))
                    g.mediaId = x.getString(7);
                long size = x.optLong(8, 0);
                if (size > 0 && size <= Files.MAX)
                    g.bytes = size;
                String reg = x.optString(9, "");
                if (!reg.isEmpty())
                    g.region = reg;
                String lang = x.optString(10, "");
                if (!lang.isEmpty())
                    g.language = lang;
                String gen = x.optString(11, "");
                if (!gen.isEmpty())
                    g.genre = gen;
                rows.add(g);
            }
            return new Offline(snapshot(rows), time);
        } catch (Exception invalid) {
            return null;
        }
    }
    static String age(long stamp) {
        long minutes = Math.max(0, System.currentTimeMillis() - stamp) / 60000;
        if (minutes < 1)
            return "zojuist";
        if (minutes < 60)
            return minutes + " min geleden";
        if (minutes < 1440)
            return minutes / 60 + " uur geleden";
        return new java.text.SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("nl-NL"))
                .format(new Date(stamp));
    }
}
