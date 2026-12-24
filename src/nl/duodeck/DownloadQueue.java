package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/**
 * Application-scoped persistent download queue stored safely in SharedPreferences JSON.
 * Survives Home navigation, Activity destruction, and Android Recents swipe-away.
 * Never stores any API keys, tokens, or secrets.
 */
final class DownloadQueue {
    private static final String PREF_KEY = "downloadQueueV2";
    private static final Object LOCK = new Object();

    static final class Entry {
        final String id;
        final String title, system, key, source, method;
        final String kind; // "direct", "blueroms", "hexrom", "consoleroms", "retrostic", "ps2chd", "torbox_ref", "magnet"
        final String link, arg1, arg2;
        final String expectedFile, expectedSha1, romSha1;
        final long expectedBytes;
        final boolean approxSize;
        final boolean refWeb, refNews;
        final long refId;
        final String picture, score, genre, releaseDate, description;
        final long addedAt;

        Entry(String id, String title, String system, String key, String source, String method,
                String kind, String link, String arg1, String arg2,
                String expectedFile, long expectedBytes, boolean approxSize,
                String expectedSha1, String romSha1,
                boolean refWeb, boolean refNews, long refId,
                String picture, String score, String genre, String releaseDate, String description,
                long addedAt) {
            this.id = id != null && !id.isEmpty() ? id : UUID.randomUUID().toString();
            this.title = title == null ? "" : title;
            this.system = system == null ? "" : system;
            this.key = key == null ? "" : key;
            this.source = source == null ? "" : source;
            this.method = method == null || method.isEmpty() ? DownloadMethod.AUTO : method;
            this.kind = kind == null ? "direct" : kind;
            this.link = link == null ? "" : link;
            this.arg1 = arg1 == null ? "" : arg1;
            this.arg2 = arg2 == null ? "" : arg2;
            this.expectedFile = expectedFile == null ? "" : expectedFile;
            this.expectedBytes = Math.max(0L, expectedBytes);
            this.approxSize = approxSize;
            this.expectedSha1 = expectedSha1 == null ? "" : expectedSha1;
            this.romSha1 = romSha1 == null ? "" : romSha1;
            this.refWeb = refWeb;
            this.refNews = refNews;
            this.refId = refId;
            this.picture = picture == null ? "" : picture;
            this.score = score == null ? "" : score;
            this.genre = genre == null ? "" : genre;
            this.releaseDate = releaseDate == null ? "" : releaseDate;
            this.description = description == null ? "" : description;
            this.addedAt = addedAt > 0 ? addedAt : System.currentTimeMillis();
        }

        static Entry fromGame(Catalog.Game g, String title, String system, String key,
                String method, boolean approxSize, String romSha1) {
            String kind = "direct", arg1 = "", arg2 = "", link = g.link == null ? "" : g.link;
            boolean refWeb = false, refNews = false;
            long refId = -1;
            if (g.ref != null) {
                kind = "torbox_ref";
                refWeb = g.ref.web;
                refNews = g.ref.usenet;
                refId = g.ref.id;
            } else if (g.blue != null) {
                kind = "blueroms";
                arg1 = g.blue.identity == null ? "" : g.blue.identity;
                arg2 = g.blue.freshDownload != null && !g.blue.freshDownload.isEmpty()
                        ? g.blue.freshDownload : (g.blue.download == null ? "" : g.blue.download);
            } else if (g.hexrom != null) {
                kind = "hexrom";
                arg1 = g.hexrom.slug == null ? "" : g.hexrom.slug;
            } else if (g.consoleroms != null) {
                kind = "consoleroms";
                arg1 = g.consoleroms.consoleSlug == null ? "" : g.consoleroms.consoleSlug;
                arg2 = g.consoleroms.romSlug == null ? "" : g.consoleroms.romSlug;
            } else if (g.retrostic != null) {
                kind = "retrostic";
                arg1 = g.retrostic.consoleSlug == null ? "" : g.retrostic.consoleSlug;
                arg2 = g.retrostic.romSlug == null ? "" : g.retrostic.romSlug;
            } else if (g.ps2chd != null) {
                kind = "ps2chd";
                arg1 = g.ps2chd.genreSlug == null ? "" : g.ps2chd.genreSlug;
                arg2 = g.ps2chd.slug == null ? "" : g.ps2chd.slug;
            } else if (link.startsWith("magnet:")) {
                kind = "magnet";
            }
            String score = g.blue != null && g.blue.score != null ? g.blue.score : "";
            String genre = Main.genreOf(g);
            String relDate = g.blue != null && g.blue.date != null ? g.blue.date : "";
            return new Entry(UUID.randomUUID().toString(),
                    title, system, key, g.source, method, kind, link, arg1, arg2,
                    g.file, g.bytes, approxSize, g.sha1, romSha1,
                    refWeb, refNews, refId,
                    g.picture, score, genre, relDate, g.description,
                    System.currentTimeMillis());
        }

        /** Reconstructs a display Game for Downloads cover art & Store preview using the true source kind. */
        Catalog.Game toDisplayGame() {
            Catalog.Game g = new Catalog.Game(title, system, source);
            g.file = expectedFile;
            g.bytes = expectedBytes;
            g.picture = picture;
            g.description = description;
            if ("hexrom".equals(kind) && !arg1.isEmpty()) {
                g.hexrom = new HexRom.Offer(title, system, arg1, picture, genre);
            } else if ("consoleroms".equals(kind) && !arg1.isEmpty() && !arg2.isEmpty()) {
                g.consoleroms = new ConsoleRoms.Offer(title, system, arg1, arg2, picture);
            } else if ("retrostic".equals(kind) && !arg1.isEmpty() && !arg2.isEmpty()) {
                g.retrostic = new Retrostic.Offer(title, system, arg1, arg2, picture, "");
            } else if ("ps2chd".equals(kind) && !arg1.isEmpty() && !arg2.isEmpty()) {
                g.ps2chd = new Ps2Chd.Offer(title, arg1, arg2, picture, expectedBytes);
            } else if ("blueroms".equals(kind) && !arg1.isEmpty()) {
                BlueRoms.Offer bo = new BlueRoms.Offer(title, system, arg2, arg1, picture, releaseDate, score, expectedBytes);
                if (!genre.isEmpty())
                    bo.details = new BlueRoms.Details(genre, "", "", score, releaseDate, arg2);
                g.blue = bo;
            } else if ("torbox_ref".equals(kind) && refId > 0) {
                g.ref = new Box.Ref(refWeb, refNews, refId);
            } else if (!link.isEmpty()) {
                g.link = link;
            }
            return g;
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject()
                    .put("id", id)
                    .put("title", title)
                    .put("system", system)
                    .put("key", key)
                    .put("source", source)
                    .put("method", method)
                    .put("kind", kind)
                    .put("link", link)
                    .put("arg1", arg1)
                    .put("arg2", arg2)
                    .put("expectedFile", expectedFile)
                    .put("expectedBytes", expectedBytes)
                    .put("approxSize", approxSize)
                    .put("expectedSha1", expectedSha1)
                    .put("romSha1", romSha1)
                    .put("refWeb", refWeb)
                    .put("refNews", refNews)
                    .put("refId", refId)
                    .put("picture", picture)
                    .put("score", score)
                    .put("genre", genre)
                    .put("releaseDate", releaseDate)
                    .put("description", description)
                    .put("addedAt", addedAt);
        }

        static Entry fromJson(JSONObject j) {
            return new Entry(
                    j.optString("id", ""),
                    j.optString("title", ""),
                    j.optString("system", ""),
                    j.optString("key", ""),
                    j.optString("source", ""),
                    j.optString("method", DownloadMethod.AUTO),
                    j.optString("kind", "direct"),
                    j.optString("link", ""),
                    j.optString("arg1", ""),
                    j.optString("arg2", ""),
                    j.optString("expectedFile", ""),
                    j.optLong("expectedBytes", 0L),
                    j.optBoolean("approxSize", true),
                    j.optString("expectedSha1", ""),
                    j.optString("romSha1", ""),
                    j.optBoolean("refWeb", false),
                    j.optBoolean("refNews", false),
                    j.optLong("refId", -1L),
                    j.optString("picture", ""),
                    j.optString("score", ""),
                    j.optString("genre", ""),
                    j.optString("releaseDate", ""),
                    j.optString("description", ""),
                    j.optLong("addedAt", System.currentTimeMillis()));
        }
    }

    private static SharedPreferences prefs(Context app) {
        return app.getApplicationContext().getSharedPreferences("deck", 0);
    }

    private static List<Entry> loadLocked(Context app) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(app).getString(PREF_KEY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !o.optString("title", "").isEmpty())
                    out.add(Entry.fromJson(o));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void saveLocked(Context app, List<Entry> list) {
        JSONArray arr = new JSONArray();
        for (Entry e : list) {
            try {
                arr.put(e.toJson());
            } catch (Exception ignored) {
            }
        }
        prefs(app).edit().putString(PREF_KEY, arr.toString()).commit();
    }

    static List<Entry> all(Context app) {
        synchronized (LOCK) {
            return loadLocked(app);
        }
    }

    static int size(Context app) {
        synchronized (LOCK) {
            return loadLocked(app).size();
        }
    }

    static int indexOf(Context app, String key) {
        if (key == null || key.isEmpty())
            return -1;
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            for (int i = 0; i < list.size(); i++)
                if (key.equals(list.get(i).key))
                    return i;
            return -1;
        }
    }

    /** Adds entry if not already queued (returns 1-based queue position). */
    static int add(Context app, Entry entry) {
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            for (int i = 0; i < list.size(); i++)
                if (entry.key.equals(list.get(i).key))
                    return i + 1;
            list.add(entry);
            saveLocked(app, list);
            return list.size();
        }
    }

    static Entry popNext(Context app) {
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            if (list.isEmpty())
                return null;
            Entry first = list.remove(0);
            saveLocked(app, list);
            return first;
        }
    }

    /** Re-inserts a system-paused item at the head of the queue so it resumes first next time. */
    static void prepend(Context app, Entry entry) {
        if (entry == null)
            return;
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            list.removeIf(e -> entry.key.equals(e.key) || entry.id.equals(e.id));
            list.add(0, entry);
            saveLocked(app, list);
        }
    }

    static boolean remove(Context app, String keyOrId) {
        if (keyOrId == null || keyOrId.isEmpty())
            return false;
        boolean removed;
        boolean nowEmpty;
        String newHeadKey;
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            removed = list.removeIf(e -> keyOrId.equals(e.key) || keyOrId.equals(e.id));
            if (removed)
                saveLocked(app, list);
            nowEmpty = list.isEmpty();
            newHeadKey = nowEmpty ? "" : list.get(0).key;
        }
        if (removed) {
            if (nowEmpty)
                BackgroundRunner.onQueueEmpty(app);
            else
                BackgroundRunner.onEntryRemoved(newHeadKey);
        }
        return removed;
    }

    static void clear(Context app) {
        synchronized (LOCK) {
            prefs(app).edit().remove(PREF_KEY).commit();
        }
    }
}
