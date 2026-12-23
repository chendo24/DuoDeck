package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;

/** Only anonymous, built-in public browse feeds. Never persist a raw response or candidate. */
final class Offline {
    private static final Pattern REJECT = Pattern.compile("(?i)(://|^//"
            + "|www\\.|magnet:|https?%|[@?=&\\\\]|(?:token|bearer|apikey|password|signature)"
            + "\\b|[a-z0-9_-]{40})");
    final List<Game> games;
    final long time;
    Offline(List<Game> games, long time) {
        this.games = games;
        this.time = time;
    }
    static boolean allowed(String id) {
        return "universal:".equals(id) || "homebrew:".equals(id) || "openemu:".equals(id)
                || "chip8:".equals(id) || "mojon:".equals(id);
    }
    static String safe(String value, int limit) {
        String s = clean(value, limit);
        return s.contains("/") || REJECT.matcher(s).find() ? "" : s;
    }
    static List<Game> snapshot(List<Game> source) {
        List<Game> result = new ArrayList<>();
        for (Game g : source) {
            if (g.ref != null || !Files.SYSTEMS.contains(g.system))
                continue;
            // A slash alone is meaningful in a display name such as "Raptor DS/3DS".
            String title = REJECT.matcher(g.title).find() ? "" : g.title;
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
    static synchronized void put(Context c, String id, List<Game> rows, long time) throws Exception {
        if (!allowed(id))
            return;
        JSONArray a = new JSONArray();
        for (Game g : snapshot(rows)) {
            a.put(new JSONArray()
                            .put(g.title)
                            .put(g.system)
                            .put(g.author)
                            .put(g.version)
                            .put(g.licence)
                            .put(g.file)
                            .put(g.description)
                            .put(g.mediaId));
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
