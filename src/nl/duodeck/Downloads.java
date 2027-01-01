package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * Console-grade accordion Download Manager (active transfers with inline progress bar + recent history).
 * Selecting any item showcases big cover art & live transfer telemetry on Duo's top screen;
 * pressing A or tapping expands inline sub-actions directly beneath the item; pressing A again or B collapses.
 */
final class Downloads {
    static final String TITLE = "Downloads";

    static final class Entry {
        final String id;
        final String title;
        final String system;
        final String file;
        final String path;
        final String key;
        final long size;
        final long time;
        final boolean active;
        final boolean queued;
        final boolean paused;
        final long pausedBytes;
        final int queuePos;
        final int historyIndex;
        final String methodBadge;
        Game resolved;
        String taskId = "";
        DownloadQueue.Entry order;

        boolean blocked(Main m) {
            return order != null && DownloadMethod.strict(m.prefs, order) && !DownloadMethod.viaTorBox(order);
        }
        String rowId() { return taskId.isEmpty() ? key : taskId; }
        String provider() {
            BackgroundRunner.Active running = bgOf(this);
            if (running != null && !running.sourceUsed.isEmpty())
                return running.sourceUsed;
            return resolved != null && resolved.source != null && !"Downloads".equals(resolved.source)
                    ? resolved.source : "";
        }
        String shortRelease() {
            String name = provider();
            return plak(Editions.detail(resolved), name.equalsIgnoreCase(methodBadge) ? "" : name);
        }
        /** Why this download broke off, or empty. */
        String fout = "";
        /** A task at TorBox that came to a halt; it is still the active one. */
        boolean stuk;

        Entry(String id, String title, String system, String file, String path, String key,
                long size, long time, boolean active, boolean queued, boolean paused, long pausedBytes,
                int queuePos, int historyIndex, String methodBadge) {
            this.id = id;
            this.title = title;
            this.system = system;
            this.file = file;
            this.path = path;
            this.key = key;
            this.size = size;
            this.time = time;
            this.active = active;
            this.queued = queued;
            this.paused = paused;
            this.pausedBytes = Math.max(0L, pausedBytes);
            this.queuePos = queuePos;
            this.historyIndex = historyIndex;
            this.methodBadge = methodBadge == null ? "" : methodBadge;
        }
    }

    static final class Row {
        final Entry entry;
        final boolean child;
        final String actionId;
        final String label;
        final String subtitle;
        final String glyph;
        final int tintColor;

        Row(Entry entry, boolean child, String actionId, String label, String subtitle, String glyph, int tintColor) {
            this.entry = entry;
            this.child = child;
            this.actionId = actionId;
            this.label = label;
            this.subtitle = subtitle;
            this.glyph = glyph;
            this.tintColor = tintColor;
        }

        @Override
        public String toString() {
            return subtitle == null || subtitle.isEmpty() ? label : label + "\n" + subtitle;
        }
    }

    /** A download that broke off. Kept until it is tried again or taken off the list, also after a restart. */
    private static final class Mislukt {
        final DownloadQueue.Entry opdracht;
        final String reden;
        final long tijd;
        Mislukt(DownloadQueue.Entry opdracht, String reden, long tijd) {
            this.opdracht = opdracht;
            this.reden = reden == null || reden.isEmpty() ? "Download mislukt." : reden;
            this.tijd = tijd;
        }
    }
    private static final String MISLUKT = "misluktList";
    private static final List<Mislukt> mislukt = new ArrayList<>();
    private static SharedPreferences bewaard;
    /** Reads the list of last time once; after that every change is written back. */
    static void bewaar(Context c) {
        synchronized (mislukt) {
            if (bewaard != null)
                return;
            bewaard = Transfer.prefs(c);
            try {
                JSONArray a = new JSONArray(bewaard.getString(MISLUKT, "[]"));
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    mislukt.add(new Mislukt(DownloadQueue.Entry.fromJson(o.getJSONObject("opdracht")), o.optString("reden"), o.optLong("tijd")));
                }
            } catch (JSONException ignored) {
            }
        }
    }
    private static void schrijf() {
        if (bewaard == null)
            return;
        JSONArray a = new JSONArray();
        try {
            for (Mislukt x : mislukt)
                a.put(new JSONObject().put("opdracht", x.opdracht.toJson()).put("reden", x.reden).put("tijd", x.tijd));
        } catch (JSONException ignored) {
        }
        if (a.length() == 0)
            bewaard.edit().remove(MISLUKT).apply();
        else
            bewaard.edit().putString(MISLUKT, a.toString()).apply();
    }
    static void mislukt(DownloadQueue.Entry e, String reden) {
        synchronized (mislukt) {
            mislukt.removeIf(x -> x.opdracht.sameRelease(e));
            mislukt.add(0, new Mislukt(e, reden, System.currentTimeMillis()));
            schrijf();
        }
    }
    static void vergeet(String key) {
        synchronized (mislukt) {
            if (mislukt.removeIf(x -> key == null || x.opdracht.id.equals(key) || x.opdracht.key.equals(key)))
                schrijf();
        }
    }
    /** The order of the failed download of this game, or null. */
    static DownloadQueue.Entry misluktVan(String key) {
        synchronized (mislukt) {
            for (Mislukt x : mislukt)
                if (x.opdracht.id.equals(key) || x.opdracht.key.equals(key))
                    return x.opdracht;
            return null;
        }
    }
    static DownloadQueue.Entry failedRelease(DownloadQueue.Entry order) {
        synchronized (mislukt) {
            for (Mislukt x : mislukt)
                if (order.sameRelease(x.opdracht))
                    return x.opdracht;
            return null;
        }
    }

    static List<String> misluktIds() {
        synchronized (mislukt) {
            List<String> ids = new ArrayList<>();
            for (Mislukt x : mislukt)
                ids.add(x.opdracht.id);
            return ids;
        }
    }
    /** Takes it off the list for good: what it saved goes too, unless the order with id `houdId` carries on with it. */
    static void vergeet(Context c, String key, String houdId) {
        DownloadQueue.Entry weg = misluktVan(key);
        vergeet(key);
        if (weg == null || weg.id.equals(houdId))
            return;
        for (DownloadQueue.Entry e : DownloadQueue.all(c))
            if (weg.id.equals(e.id))
                return;
        BackgroundRunner.cancelPrefetchAndDeletePartial(c, weg.id);
    }
    /** For tests: read the list again from the preferences. */
    static void herlaadMislukt() {
        synchronized (mislukt) {
            mislukt.clear();
            bewaard = null;
        }
    }
    /** The same, also on the page of the game when that lies below this one. */
    private void streep(Entry row) {
        String key = row.key;
        if (m.store != null && m.store.base.key().equals(key) && (row.resolved == null
                || m.store.selected == null || !m.store.selected.gekozen
                || Editions.key(row.resolved).equals(Editions.key(m.store.selected))))
            m.store.issue = "";
    }
    private static List<Mislukt> misluktNu() {
        synchronized (mislukt) {
            return new ArrayList<>(mislukt);
        }
    }

    final Main m;
    final List<Entry> entries = new ArrayList<>();
    final List<Row> rows = new ArrayList<>();
    String expandedId = null;
    AlertDialog dialog;
    BaseAdapter adapter;
    private boolean liveTicking;
    private String lastStructure = "";
    private static final Pattern PCT_NUM = Pattern.compile("(\\d{1,3})\\s*%"), PCT_EIND = Pattern.compile("(?s).*\\d\\s*%"),
            PCT_WEG = Pattern.compile("[\\s·:-]*\\d+\\s*%");
    /** How many downloads each group holds, counted when the rows are made. */
    private final int[] inGroep = new int[4];

    /** One step from the shown value to the real one. */
    private static float glij(float van, float naar, long ms) {
        if (!Motion.enabled() || van < 0 || Math.abs(naar - van) <= .15f)
            return naar;
        return van + (naar - van) * (1f - (float) Math.exp(-Math.max(1, Math.min(250, ms)) / 1000f * 6f));
    }

    static String entryBadge(DownloadQueue.Entry e) {
        if (e == null)
            return "";
        if (DownloadMethod.cloudOnly(e) || (e.pinned && ("blueroms".equals(e.kind) || "magnet".equals(e.kind)))
                || "torbox_ref".equals(e.kind) || "indexer".equals(e.kind))
            return "TorBox";
        return DownloadMethod.shortBadge(e.method);
    }

    /** The background download behind this row; null for a task at TorBox, which can run beside it. */
    private static BackgroundRunner.Active bgOf(Entry e) {
        BackgroundRunner.Active a = BackgroundRunner.active;
        return e != null && a != null && e.id.equals("active_bg:" + a.entry.id) ? a : null;
    }

    /** Active pipelined pre-download matching a queued row, if any. */
    private static BackgroundRunner.Prefetch prefetchOf(Entry e) {
        BackgroundRunner.Prefetch pf = BackgroundRunner.activePrefetch;
        return pf != null && e != null && !e.active && e.queued && !e.paused && e.rowId().equals(pf.entryId) ? pf : null;
    }

    int activeProgressPct() {
        for (Entry e : entries)
            if (e.active)
                return activeProgressPct(e);
        return activeProgressPct(null);
    }

    int activeProgressPct(Entry e) {
        BackgroundRunner.Active bg = bgOf(e);
        if (bg != null)
            return Math.max(0, Math.min(100, bg.progress));
        Transfer.Task t = Transfer.current;
        if (t != null)
            return Math.max(0, Math.min(100, t.progress));
        if (m.job != null) {
            if (m.job.ready != null)
                return 100;
            if (m.job.status != null) {
                Matcher pm = PCT_NUM.matcher(m.job.status);
                if (pm.find()) {
                    try {
                        return Math.max(0, Math.min(100, Integer.parseInt(pm.group(1))));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return 0;
    }

    boolean activeIndeterminate() {
        for (Entry e : entries)
            if (e.active)
                return activeIndeterminate(e);
        return activeIndeterminate(null);
    }

    boolean activeIndeterminate(Entry e) {
        BackgroundRunner.Active bg = bgOf(e);
        if (bg != null)
            return bg.progress <= 1 && !bg.phase.startsWith("Downloaden") && !bg.phase.startsWith("Uitpakken");
        Transfer.Task t = Transfer.current;
        if (t != null)
            return false;
        if (m.job == null || m.job.ready != null || taakMislukt(m.job))
            return false;
        return activeProgressPct(e) <= 1;
    }
    /** A task at TorBox that stands still with a reason, instead of waiting for its next look or for you. */
    static boolean taakMislukt(Main.Job j) {
        String s = j == null || j.status == null ? "" : j.status.trim();
        if (s.isEmpty() || j.running || j.ref == null && !j.retry || s.endsWith("…") || PCT_EIND.matcher(s).matches())
            return false;
        return !s.equals("Bestand gereed") && !s.equals("Kies één bestand") && !s.equals("Klaar om opnieuw op te slaan");
    }

    Downloads(Main owner) {
        m = owner;
        bewaar(m);
    }

    static void open(Main m) {
        open(m, "");
    }
    /** Opened from the page of a game: the list starts at that game, when it is in there. */
    static void open(Main m, String key) {
        Downloads mgr = new Downloads(m);
        m.downloadsMgr = mgr;
        mgr.show();
        for (int i = 0; i < mgr.rows.size() && !key.isEmpty(); i++) {
            Row r = mgr.rows.get(i);
            if (r.child || r.entry == null || !key.equals(r.entry.key) && !key.equals(r.entry.rowId()))
                continue;
            if (i > 0)
                m.ui.post(() -> {
                    int rij = mgr.plaats(r.entry.id);
                    mgr.syncSelection(rij);
                    // and one row further, so that the chosen one is whole on every screen
                    m.ui.postDelayed(() -> {
                        if (mgr.visible())
                            BiebRij.toonGroep(m, mgr.dialog, rij - 1, Math.min(rij + 1, mgr.rows.size() - 1));
                    }, 80);
                });
            break;
        }
    }
    private int plaats(String id) {
        for (int i = 0; i < rows.size(); i++)
            if (!rows.get(i).child && rows.get(i).entry != null && id.equals(rows.get(i).entry.id))
                return i;
        return 0;
    }

    boolean visible() {
        if (m.downloadsMgr != this || m.current == null || !m.current.isShowing())
            return false;
        return dialog == null ? TITLE.equals(m.currentTitle) : m.current == dialog;
    }

    boolean collapseIfExpanded() {
        if (expandedId == null)
            return false;
        String prev = expandedId;
        expandedId = null;
        rebuildRows();
        int target = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).child && rows.get(i).entry != null && prev.equals(rows.get(i).entry.id)) {
                target = i;
                break;
            }
        }
        syncSelection(target);
        m.playSfx(SoundEngine.BACK);
        return true;
    }

    static String baseTitleOf(String key, String title) {
        if (title == null)
            return "";
        if (key != null && key.contains("|addon:")) {
            int sep = title.indexOf(" · DLC");
            if (sep <= 0)
                sep = title.indexOf(" · Update");
            if (sep <= 0)
                sep = title.indexOf(" · ");
            if (sep > 0)
                return title.substring(0, sep).trim();
        }
        return title;
    }

    private Game resolveGame(String key, String title, String system) {
        boolean isAddon = key != null && key.contains("|addon:");
        String lookupKey = isAddon ? key.substring(0, key.indexOf("|addon:")) : key;
        String lookupTitle = baseTitleOf(key, title);
        if (lookupKey != null && !lookupKey.isEmpty()) {
            for (Catalog.Group grp : m.rows)
                if (grp.first().key().equals(lookupKey))
                    return grp.first();
            for (List<Game> feed : m.feeds.values())
                for (Game g : feed)
                    if (g.key().equals(lookupKey))
                        return g;
            for (Offline off : m.copies.values())
                for (Game g : off.games)
                    if (g.key().equals(lookupKey))
                        return g;
        }
        if (lookupTitle != null && !lookupTitle.isEmpty()) {
            for (Catalog.Group grp : m.rows)
                if (grp.first().title.equalsIgnoreCase(lookupTitle)
                        && (system.isEmpty() || grp.first().system.equalsIgnoreCase(system)))
                    return grp.first();
            for (List<Game> feed : m.feeds.values())
                for (Game g : feed)
                    if (g.title.equalsIgnoreCase(lookupTitle)
                            && (system.isEmpty() || g.system.equalsIgnoreCase(system)))
                        return g;
        }
        if (lookupTitle != null && !lookupTitle.isEmpty() && system != null && !system.isEmpty())
            return new Game(lookupTitle, system, "Downloads");
        return null;
    }

    static Game addonSafeResolved(DownloadQueue.Entry q, Game live) {
        // A shelf result can provide artwork, never a replacement release or source.
        Game chosen = q.toDisplayGame();
        if (q.isAddon()) {
            String title = baseTitleOf(q.key, q.title);
            chosen = new Game(title.isEmpty() ? q.title : title, q.system, q.source);
            chosen.picture = q.picture;
            chosen.region = q.region;
        }
        Media.borrowCover(chosen, live);
        return chosen;
    }

    private void loadEntries() {
        entries.clear();
        BackgroundRunner.Active bg = BackgroundRunner.active;
        String activeBgId = bg != null ? bg.entry.id : "";
        if (bg != null) {
            String bgPath = bg.destTree != null ? Systems.location(Files.parentId(bg.destTree))
                    : bg.entry.isAddon() ? Addons.displayPath(m.prefs, bg.entry)
                    : Systems.path(m.prefs, bg.entry.system);
            Entry e = new Entry("active_bg:" + bg.entry.id, bg.entry.title, bg.entry.system, bg.fileName,
                    bgPath, bg.entry.key, bg.totalBytes,
                    System.currentTimeMillis(), true, false, false, 0L, 0, -1, bg.methodBadge);
            Game live = resolveGame(bg.entry.key, bg.entry.title, bg.entry.system);
            e.taskId = bg.entry.id;
            e.resolved = addonSafeResolved(bg.entry, live);
            if (e.resolved != null)
                Media.load(m, e.resolved);
            entries.add(e);
        }
        if (m.job != null) {
            Main.Job j = m.job;
            Transfer.Task t = Transfer.current;
            String file = t != null ? t.file.name : j.expected;
            long sz = t != null ? t.totalBytes : j.expectedBytes;
            Entry e = new Entry("active:" + j.key, j.title, j.system, file,
                    Systems.path(m.prefs, j.system), j.key, sz, System.currentTimeMillis(),
                    true, false, false, 0L, 0, -1, "TorBox");
            e.stuk = t == null && taakMislukt(j);
            e.resolved = j.game != null ? j.game : resolveGame(j.key, j.title, j.system);
            if (e.resolved != null)
                Media.load(m, e.resolved);
            entries.add(e);
        }
        List<DownloadQueue.Entry> qList = DownloadQueue.all(m);
        String gelukt = m.prefs.getString("historyList", "[]");
        for (Mislukt x : misluktNu()) {
            DownloadQueue.Entry q = x.opdracht;
            // on its way again: the next try decides whether the message stays
            if (bg != null && bg.entry.sameRelease(q) || DownloadQueue.contains(m, q) || m.job != null && q.key.equals(m.job.key))
                continue;
            if (laterGelukt(gelukt, q, x.tijd)) {
                vergeet(m, q.id, null);
                continue;
            }
            String errPath = q.isAddon() ? Addons.displayPath(m.prefs, q) : Systems.path(m.prefs, q.system);
            Entry e = new Entry("fout:" + q.id, q.title, q.system, q.expectedFile, errPath, q.key,
                    q.expectedBytes, x.tijd, false, false, false, 0L, 0, -1, entryBadge(q));
            e.taskId = q.id;
            e.order = q;
            e.fout = x.reden;
            Game live = resolveGame(q.key, q.title, q.system);
            e.resolved = addonSafeResolved(q, live);
            if (e.resolved != null)
                Media.load(m, e.resolved);
            entries.add(e);
        }
        int unpausedPos = 0;
        for (int qi = 0; qi < qList.size(); qi++) {
            DownloadQueue.Entry qj = qList.get(qi);
            if (!activeBgId.isEmpty() && activeBgId.equals(qj.id))
                continue;
            int qPos = qj.paused ? 0 : (++unpausedPos);
            long pBytes = qj.paused
                    ? DirectDownloader.savedPartialBytes(DownloadQueue.partialFile(m, qj.id))
                    : 0L;
            String qPath = qj.isAddon() ? Addons.displayPath(m.prefs, qj) : Systems.path(m.prefs, qj.system);
            Entry e = new Entry("queue:" + qj.id, qj.title, qj.system, qj.expectedFile,
                    qPath, qj.key, qj.expectedBytes,
                    qj.addedAt, false, true, qj.paused, pBytes, qPos, -1, entryBadge(qj));
            Game live = resolveGame(qj.key, qj.title, qj.system);
            e.taskId = qj.id;
            e.order = qj;
            e.resolved = addonSafeResolved(qj, live);
            if (e.resolved != null)
                Media.load(m, e.resolved);
            entries.add(e);
        }
        try {
            JSONArray recent = new JSONArray(m.prefs.getString("historyList", "[]"));
            for (int i = 0; i < recent.length(); i++) {
                JSONObject item = recent.optJSONObject(i);
                if (item == null)
                    continue;
                String t = item.optString("title", item.optString("file", "Spel"));
                String sys = item.optString("system", "Overig");
                String f = item.optString("file", "");
                String p = item.optString("path", Systems.path(m.prefs, sys));
                String k = item.optString("key", "");
                long sz = item.optLong("size", 0);
                long tm = item.optLong("time", 0);
                String pic = item.optString("picture", "");
                String src = item.optString("source", "");
                String score = item.optString("score", "");
                String genre = item.optString("genre", "");
                String date = item.optString("date", "");
                String method = item.optString("method", "");
                Entry e = new Entry("hist:" + tm + ":" + k + ":" + f, t, sys, f, p, k, sz, tm,
                        false, false, false, 0L, 0, i, method);
                Game resolved = resolveGame(k, t, sys);
                // Preserve persisted cover art, score, genre & source even after changing consoles/restarting app!
                if (resolved == null || !src.isEmpty() || !pic.isEmpty() || !f.isEmpty()) {
                    String safeTitle = baseTitleOf(k, t);
                    String cleanTitle = safeTitle.isEmpty() ? t : safeTitle;
                    Game rebuilt = new Game(cleanTitle, sys, src.isEmpty() ? "Downloads" : src);
                    if (k == null || !k.contains("|addon:")) {
                        rebuilt.file = f;
                        rebuilt.bytes = sz;
                    }
                    rebuilt.picture = pic;
                    rebuilt.region = item.optString("region", ReleaseFiles.region(f));
                    rebuilt.edition = item.optString("edition", "");
                    rebuilt.variantFormat = item.optString("format", "");
                    rebuilt.version = item.optString("version", Guide.parseVersion(f));
                    rebuilt.language = item.optString("language", Guide.parseLanguage(f));
                    Media.borrowCover(rebuilt, resolved);
                    if (!score.isEmpty() || !genre.isEmpty() || !date.isEmpty()) {
                        BlueRoms.Offer bo = new BlueRoms.Offer(cleanTitle, sys, "", "", pic, date, score, sz);
                        if (!genre.isEmpty())
                            bo.details = new BlueRoms.Details(genre, "", "", score, date, "");
                        rebuilt.blue = bo;
                    }
                    resolved = rebuilt;
                }
                e.resolved = resolved;
                if (e.resolved != null)
                    Media.load(m, e.resolved);
                entries.add(e);
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean laterGelukt(String lijst, DownloadQueue.Entry order, long sinds) {
        String key = order.key;
        try {
            JSONArray a = new JSONArray(lijst);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null && !key.isEmpty() && key.equals(o.optString("key")) && o.optLong("time") > sinds
                        && (order.id.equals(o.optString("task")) || order.releaseKey().isEmpty()
                        || order.releaseKey().equals(o.optString("release"))))
                    return true;
            }
        } catch (JSONException ignored) {
        }
        return false;
    }

    private void rebuildRows() {
        Row was = adapter != null && m.option >= 0 && m.option < rows.size() ? rows.get(m.option) : null;
        loadEntries();
        rows.clear();
        boolean expandedStillExists = false;
        boolean waitingWifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
        boolean waitingNet = BackgroundRunner.waitsForInternet(m);
        int queuedCount = 0, waitingCount = 0, pausedCount = 0, queuedSeen = 0;
        Arrays.fill(inGroep, 0);
        for (Entry e : entries)
            inGroep[groep(e)]++;
        for (Entry e : entries)
            if (e.queued) {
                queuedCount++;
                if (e.paused)
                    pausedCount++;
                else
                    waitingCount++;
            }
        for (Entry e : entries) {
            if (e.id.equals(expandedId))
                expandedStillExists = true;
            BackgroundRunner.Prefetch pf = prefetchOf(e);
            String sub = !e.fout.isEmpty() ? "Mislukt  ·  " + e.fout
                    : e.active ? activeStatusLine(e)
                    : e.paused ? "⏸ Gepauzeerd"
                            + (e.pausedBytes > 0 ? "  ·  " + Main.maat(e.pausedBytes) + " bewaard" : "")
                            + (e.size > 0 ? " / " + Main.maat(e.size) : "")
                    : e.queued && pf != null && (pf.progress > 0 || pf.completed)
                            ? (pf.completed ? "Alvast gedownload · wacht op uitpakken"
                                    : "Alvast downloaden  " + pf.progress + " %"
                                            + (pf.speedBps > 0 ? "  ·  " + Transfer.Task.formatSpeed(pf.speedBps) : ""))
                    : e.queued ? (waitingWifi ? "Wacht op Wi-Fi"
                            : waitingNet ? BackgroundRunner.WAITS_FOR_INTERNET : "Wachtrij #" + e.queuePos)
                            + (e.methodBadge.isEmpty() ? "" : "  ·  " + e.methodBadge)
                            + (e.size > 0 ? Main.size(e.size) : "")
                    : "Opgeslagen ✓"
                            + (e.size > 0 ? Main.size(e.size) : "")
                            + (e.path.isEmpty() ? "" : "  ·  " + e.path);
            rows.add(new Row(e, false, "toggle", e.title, sub, "sys:" + e.system,
                    BiebBaan.kleur(stand(e))));
            if (e.id.equals(expandedId)) {
                if (!e.fout.isEmpty())
                    addFailedActions(e);
                else if (e.active)
                    addActiveActions(e);
                else if (e.queued)
                    addQueuedActions(e);
                else
                    addHistoryActions(e);
            }
            if (e.queued && ++queuedSeen == queuedCount && waitingCount > 0 && queuedCount > 1)
                // the one button that empties waiting items closes the group it belongs to (paused items stay safe)
                rows.add(new Row(null, false, "clear_queue_top", "Wachtrij legen   ·   " + waitingCount,
                        pausedCount > 0 ? "Verwijdert wachtende spellen — gepauzeerde downloads blijven bewaard"
                                : "Verwijdert alle wachtende spellen uit de wachtrij", "list", Papier.GOUD));
        }
        if (!expandedStillExists)
            expandedId = null;
        if (entries.isEmpty()) {
            rows.add(new Row(null, false, "empty", "Nog geen downloads",
                    "Kies een spel in de winkel om te downloaden.",
                    "download", Papier.inkt2));
        }
        int histCount = 0;
        for (Entry e : entries)
            if (!e.active && !e.queued && e.fout.isEmpty())
                histCount++;
        if (histCount > 0) {
            rows.add(new Row(null, false, "clear_history",
                    "Voltooide downloads wissen   ·   " + histCount,
                    "Maakt de downloadlijst leeg — je ROM-bestanden blijven veilig staan", "trash", Papier.MIS));
        }
        lastStructure = structureSignature();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
            if (was != null) {
                int oud = m.option;
                volg(was);
                refreshViews();
                // the row it went to has to be in sight as well
                Remote r = m.second != null && m.second.getChildAt(0) instanceof Remote ? (Remote) m.second.getChildAt(0) : null;
                if (r != null && m.option != oud && r.buttonFocus < 0 && visible())
                    r.jumpTo(m.option);
                return;
            }
        }
        refreshViews();
    }
    /** The list moved on by itself: stay with the same game, so a press never hits its neighbour. */
    private void volg(Row was) {
        int doel = -1;
        for (int i = 0; i < rows.size() && doel < 0; i++) {
            Row r = rows.get(i);
            if (r.actionId.equals(was.actionId) && (was.entry == null ? r.entry == null : r.entry != null && r.entry.id.equals(was.entry.id)))
                doel = i;
        }
        // a race that is run makes room for the next one
        if (doel < 0 && was.entry != null && !(was.entry.active && entries.size() > 0 && entries.get(0).active))
            for (int i = 0; i < rows.size() && doel < 0; i++) {
                Entry e = rows.get(i).entry;
                if (e != null && !rows.get(i).child && (e.id.equals(was.entry.id) || !e.rowId().isEmpty() && e.rowId().equals(was.entry.rowId())))
                    doel = i;
            }
        if (doel < 0)
            doel = was.entry != null && was.entry.active ? 0 : Math.max(0, Math.min(rows.size() - 1, m.option));
        m.option = doel;
        if (m.nav.page != null && visible())
            m.nav.page.row = doel;
        if (m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).position = doel;
        else if (dialog != null && dialog.getListView() != null) {
            int nu = dialog.getListView().getSelectedItemPosition();
            if (nu >= 0 && nu != doel)
                Sheets.selectRow(dialog.getListView(), doel);
        }
    }

    private String structureSignature() {
        StringBuilder sb = new StringBuilder();
        BackgroundRunner.Active bg = BackgroundRunner.active;
        sb.append(bg != null
                ? "B1:" + bg.entry.id + ":" + bg.methodBadge + ":" + bg.fileName + ":" + bg.totalBytes + ":" + bg.sourceUsed
                : "B0");
        sb.append('|').append(m.job != null ? "J1:" + (m.job.ready != null) + ":" + m.job.running + ":" + (m.job.ref != null)
                + (taakMislukt(m.job) ? m.job.status : "") : "J0");
        sb.append('|').append(Transfer.current != null ? "T1" : "T0");
        sb.append('|').append(expandedId == null ? "" : expandedId);
        List<DownloadQueue.Entry> ql = DownloadQueue.all(m);
        sb.append('|').append(ql.size());
        for (DownloadQueue.Entry qe : ql)
            sb.append(',').append(qe.id).append(':').append(qe.paused ? 'P' : 'Q');
        sb.append('|').append(BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m) ? "W1" : "W0");
        sb.append(BackgroundRunner.waitsForInternet(m) ? "N1" : "N0");
        sb.append(bg != null && keepsProgress(bg) ? "K1" : "K0");
        BackgroundRunner.Prefetch pf = BackgroundRunner.activePrefetch;
        sb.append('|').append(pf != null ? ("P1:" + pf.entryId + ":" + pf.completed) : "P0");
        sb.append('|').append(m.prefs.getString("historyList", "[]").length());
        for (Mislukt x : misluktNu())
            sb.append('!').append(x.opdracht.id).append(x.tijd);
        return sb.toString();
    }

    private void updateActiveInPlace() {
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            if (!r.child && r.entry != null && r.entry.active) {
                String nu = activeStatusLine(r.entry);
                if (!Objects.equals(nu, r.subtitle))
                    rows.set(i, new Row(r.entry, false, r.actionId, r.label, nu, r.glyph, r.tintColor));
            } else if (!r.child && r.entry != null && r.entry.queued) {
                BackgroundRunner.Prefetch pf = prefetchOf(r.entry);
                if (pf != null && (pf.progress > 0 || pf.completed)) {
                    String nu = pf.completed ? "Alvast gedownload · wacht op uitpakken"
                            : "Alvast downloaden  " + pf.progress + " %"
                                    + (pf.speedBps > 0 ? "  ·  " + Transfer.Task.formatSpeed(pf.speedBps) : "");
                    if (!Objects.equals(nu, r.subtitle))
                        rows.set(i, new Row(r.entry, false, r.actionId, r.label, nu, r.glyph, r.tintColor));
                }
            }
        }
        ververs(dialog != null ? dialog.getListView() : null);
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ververs(((Remote) m.second.getChildAt(0)).choices);
        Entry nu = selectedEntry(podium != null && podium.zichtbaar() ? podium.keuze() : m.option);
        if (nu != null && !nu.active && prefetchOf(nu) == null)
            return;
        if (podium != null)
            podium.invalidate();
        m.invalidateTop(false);
    }

    /** The running rows read their numbers while drawing, so the list never has to be rebuilt for them. */
    private static void ververs(ListView lijst) {
        for (int i = 0; lijst != null && i < lijst.getChildCount(); i++)
            if (lijst.getChildAt(i) instanceof BiebRij && ((BiebRij) lijst.getChildAt(i)).levend)
                lijst.getChildAt(i).invalidate();
    }

    private String activeStatusLine(Entry e) {
        BackgroundRunner.Active bg = bgOf(e);
        if (bg != null)
            return bg.summaryLine();
        Transfer.Task t = Transfer.current;
        if (t != null)
            return t.summaryLine();
        return m.job != null ? m.job.status : "Voorbereiden…";
    }

    /** The same button under every download, whatever its state. */
    private Row folderRow(Entry e) {
        if (e.key != null && e.key.contains("|addon:")) {
            return new Row(e, true, "change_folder", "Update- & DLC-map",
                    e.path.isEmpty() ? Addons.displayPath(m.prefs, e.system) : e.path, "folder", Papier.GOUD);
        }
        return new Row(e, true, "change_folder", "ROM-map & opties",
                Systems.path(m.prefs, e.system) + "  ·  "
                        + (Systems.keep(m.prefs, e.system) ? "ZIP bewaren" : "ZIP uitpakken"),
                "folder", Papier.GOUD);
    }

    /** Only a direct download that really writes a partial file can carry on later. */
    private boolean keepsProgress(BackgroundRunner.Active bg) {
        boolean torbox = bg.methodBadge != null && bg.methodBadge.startsWith("TorBox");
        return !torbox && DirectDownloader.savedPartialBytes(DownloadQueue.partialFile(m, bg.entry.id)) > 0L;
    }

    private void addActiveActions(Entry e) {
        BackgroundRunner.Active bg = bgOf(e);
        if (bg != null) {
            if (!bg.committing) {
                // only a direct download keeps what it has; TorBox starts its transfer again
                boolean torbox = bg.methodBadge != null && bg.methodBadge.startsWith("TorBox");
                boolean bewaart = keepsProgress(bg);
                rows.add(new Row(e, true, "pause_bg", bewaart ? "Pauzeren (voortgang bewaren)" : "Pauzeren",
                        bewaart ? "Bewaar gedownloade data en hervat later waar je was gebleven"
                                : torbox ? "Stopt nu en hervat later automatisch via TorBox" : "Stopt nu en begint later opnieuw",
                        "pause", Papier.GOUD));
            }
            rows.add(new Row(e, true, "stop_bg", "Download stoppen",
                    "Breekt de huidige download af (volgende in wachtrij start automatisch)", "trash", Papier.MIS));
        } else {
            Main.Job j = m.job;
            Transfer.Task t = Transfer.current;
            if (t != null) {
                rows.add(new Row(e, true, "stop_transfer", "Download stoppen",
                        "Breekt de huidige overdracht veilig af", "trash", Papier.MIS));
            } else if (j != null) {
                if (j.ready != null && !j.running) {
                    rows.add(new Row(e, true, "resume_job",
                            j.retry ? "Opnieuw opslaan" : j.pinned() ? "Opslaan" : "Bestand kiezen",
                            "Ga verder met opslaan op dit apparaat", j.retry ? "refresh" : "download", Papier.GOED));
                } else if (!j.running && j.ref != null) {
                    rows.add(new Row(e, true, "poll_job", "Status vernieuwen",
                            "Controleer voortgang bij TorBox", "refresh", Papier.accent));
                }
                rows.add(new Row(e, true, "stop_job", "Lokale taak stoppen",
                        "Stopt de taak in DuoShop (online TorBox blijft staan)", "trash", Papier.MIS));
            }
        }
        rows.add(folderRow(e));
        if (e.resolved != null && e.resolved.available()) {
            rows.add(new Row(e, true, "open_game", "Spel bekijken in winkel",
                    Systems.label(e.system), "tas", Papier.accent));
        }
    }

    private void addQueuedActions(Entry e) {
        if (e.blocked(m)) {
            routeWarning(e);
        } else if (e.paused) {
            rows.add(new Row(e, true, "resume_paused", "Hervatten",
                    e.pausedBytes > 0
                            ? "Gaat direct verder vanaf " + Main.maat(e.pausedBytes)
                            : "Zet dit spel weer bovenaan en hervat de download",
                    "play", Papier.GOED));
        } else if (e.queuePos >= 2) {
            rows.add(new Row(e, true, "prioritize_queued", "Nu als volgende (prioriteit)",
                    "Verplaatst dit spel naar plek #1 in de wachtrij", "start", Papier.accent));
        }
        rows.add(new Row(e, true, "remove_queued",
                e.paused ? "Gepauzeerde download verwijderen" : "Uit wachtrij verwijderen",
                e.paused ? "Verwijdert dit spel en eventuele tijdelijke data" : "Annuleert deze wachtrij-opdracht",
                "trash", Papier.MIS));
        rows.add(folderRow(e));
        if (e.resolved != null) {
            rows.add(new Row(e, true, "open_game", "Spel bekijken in winkel",
                    Systems.label(e.system), "tas", Papier.accent));
        }
    }

    private void routeWarning(Entry e) {
        rows.add(new Row(e, true, "route_blocked", "Geen TorBox-optie",
                "Geen directe downloads, ook niet bij fouten", "info", Papier.GOUD));
    }

    private void addFailedActions(Entry e) {
        if (e.blocked(m))
            routeWarning(e);
        else
            rows.add(new Row(e, true, "retry_failed", "Probeer opnieuw",
                    "Zet deze download weer in de wachtrij", "refresh", Papier.GOED));
        rows.add(folderRow(e));
        if (e.resolved != null) {
            rows.add(new Row(e, true, "open_game", "Spel bekijken in winkel",
                    "Kies een andere uitgave of bron", "tas", Papier.accent));
        }
        DownloadQueue.Entry broken = misluktVan(e.rowId());
        boolean saved = broken != null
                && DirectDownloader.savedPartialBytes(DownloadQueue.partialFile(m, broken.id)) > 0L;
        rows.add(new Row(e, true, "remove_failed", "Uit lijst verwijderen",
                saved ? "Verwijdert deze melding en het bewaarde deel" : "Verwijdert deze melding", "trash", Papier.MIS));
    }

    private void addHistoryActions(Entry e) {
        if (e.resolved != null) {
            rows.add(new Row(e, true, "open_game", "Spel bekijken in winkel",
                    Systems.label(e.system) + (e.file.isEmpty() ? "" : "  ·  " + e.file), "tas", Papier.accent));
        }
        rows.add(folderRow(e));
        rows.add(new Row(e, true, "remove_history", "Uit lijst verwijderen",
                "Verwijdert deze regel — je ROM-bestand blijft veilig staan", "trash", Papier.MIS));
    }

    private void refreshViews() {
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).refreshList();
        if (podium != null)
            podium.postInvalidate();
        m.invalidateTop(false);
    }

    private void syncSelection(int target) {
        if (!visible())
            return;
        int clamped = Math.max(0, Math.min(rows.size() - 1, target));
        m.option = clamped;
        if (m.nav.page != null)
            m.nav.page.row = clamped;
        ListView list = dialog.getListView();
        if (list != null)
            Sheets.selectRow(list, clamped);
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).jumpTo(clamped);
        refreshViews();
    }

    void show() {
        rebuildRows();
        adapter = new BaseAdapter() {
            public int getCount() {
                return rows.size();
            }
            public Row getItem(int i) {
                return i >= 0 && i < rows.size() ? rows.get(i) : null;
            }
            public long getItemId(int i) {
                return i;
            }
            public boolean isEnabled(int i) {
                return i >= 0 && i < rows.size() && !"empty".equals(rows.get(i).actionId);
            }
            public boolean areAllItemsEnabled() {
                for (Row r : rows)
                    if ("empty".equals(r.actionId))
                        return false;
                return true;
            }
            public View getView(int i, View convert, ViewGroup parent) {
                return buildRowView(parent.getContext(), i, false, false, convert);
            }
        };
        AlertDialog.Builder b = m.dialog(TITLE)
                .setAdapter(adapter, (d, i) -> {});
        AlertDialog d = m.show(b, false);
        dialog = d;
        podium = BiebPodium.hang(m, d, new Naast());
        if (m.nav.page != null)
            m.nav.page.reopen = () -> open(m);
        ListView lv = d.getListView();
        if (lv != null) {
            lv.setOnItemClickListener((parent, view, position, id) -> handleClick(position));
        }
        d.setOnDismissListener(x -> {
            liveTicking = false;
            if (m.downloadsMgr == this)
                m.downloadsMgr = null;
            if (m.current == d) {
                m.current = null;
                m.currentGame = null;
                m.versions = null;
                m.nav.page = null;
                m.primary.refresh();
                if (m.second != null)
                    m.second.refresh();
            }
        });
        // Auto-expand active download on first open if running? Keep collapsed so user sees clean list first,
        // or expand on tap/A as user requested!
        startLiveTicks();
    }

    private void startLiveTicks() {
        if (liveTicking)
            return;
        liveTicking = true;
        m.ui.postDelayed(new Runnable() {
            public void run() {
                if (!liveTicking || !visible()) {
                    liveTicking = false;
                    return;
                }
                if (BackgroundRunner.isRunning() || m.job != null || Transfer.current != null) {
                    if (!structureSignature().equals(lastStructure))
                        rebuildRows();
                    else
                        updateActiveInPlace();
                } else if (!structureSignature().equals(lastStructure)) {
                    rebuildRows();
                }
                m.ui.postDelayed(this, 350);
            }
        }, 350);
    }

    void handleClick(int i) {
        if (!visible() || i < 0 || i >= rows.size())
            return;
        Row r = rows.get(i);
        if ("empty".equals(r.actionId))
            return;
        if ("clear_queue_top".equals(r.actionId)) {
            m.playSfx(SoundEngine.OPEN);
            int begin = 0;
            while (begin < i && (rows.get(begin).entry == null || !rows.get(begin).entry.queued)) begin++;
            final int focusBack = begin;
            m.confirm("Wachtrij legen?",
                    "Alle wachtende spellen worden uit de wachtrij gehaald. Gepauzeerde en lopende downloads blijven veilig bewaard.",
                    "Wachtrij legen", () -> {
                        BackgroundRunner.Active activeBg = BackgroundRunner.active;
                        if (!DownloadQueue.clearWaiting(m, activeBg != null ? activeBg.entry.id : null)) {
                            open(m);
                            m.toast("Wachtrij opslaan mislukt");
                            return;
                        }
                        expandedId = null;
                        m.status();
                        open(m);
                        Downloads next = m.downloadsMgr;
                        if (next != null) {
                            int target = Math.min(focusBack, Math.max(0, next.rows.size() - 1));
                            m.option = target;
                            if (m.nav.page != null)
                                m.nav.page.row = target;
                            m.ui.post(() -> {
                                if (m.downloadsMgr == next && next.visible())
                                    next.syncSelection(target);
                            });
                        }
                        m.toast("Wachtrij geleegd ✓");
                    });
            return;
        }
        if ("clear_history".equals(r.actionId)) {
            m.playSfx(SoundEngine.OPEN);
            m.confirm("Voltooide downloads wissen?",
                    "Alle voltooide regels worden uit de downloadlijst gehaald. Je opgeslagen ROM-bestanden blijven gewoon op je opslag staan.",
                    "Lijst wissen", () -> {
                        m.prefs.edit().remove("historyList").remove("history").apply();
                        open(m);
                        m.toast("Downloadlijst gewist ✓");
                    });
            return;
        }
        if ("toggle".equals(r.actionId) && r.entry != null) {
            boolean opening = !r.entry.id.equals(expandedId);
            expandedId = opening ? r.entry.id : null;
            m.playSfx(opening ? SoundEngine.OPEN : SoundEngine.BACK);
            rebuildRows();
            int headerPos = 0;
            for (int k = 0; k < rows.size(); k++) {
                if (!rows.get(k).child && rows.get(k).entry != null && r.entry.id.equals(rows.get(k).entry.id)) {
                    headerPos = k;
                    break;
                }
            }
            syncSelection(headerPos);
            int onder = headerPos;
            while (onder + 1 < rows.size() && rows.get(onder + 1).child) onder++;
            BiebRij.toonGroep(m, dialog, headerPos, onder);
            return;
        }
        Entry e = r.entry;
        if (e == null)
            return;
        m.playSfx(SoundEngine.SELECT);
        // when these buttons are gone the choice goes back to where their game stood
        int plek = i;
        while (plek > 0 && rows.get(plek).child) plek--;
        if ("route_blocked".equals(r.actionId) || e.blocked(m)
                && ("resume_paused".equals(r.actionId) || "retry_failed".equals(r.actionId)
                    || "prioritize_queued".equals(r.actionId))) {
            m.toast(DownloadMethod.BLOCKED);
            return;
        }
        switch (r.actionId) {
            case "pause_bg":
                if (bgOf(e) != null && BackgroundRunner.pauseActive(m, e.taskId)) {
                    expandedId = null;
                    rebuildRows();
                    syncSelection(0);
                } else {
                    m.toast("Kan nu niet pauzeren tijdens het opslaan.");
                }
                break;
            case "resume_paused":
                BackgroundRunner.resumePaused(m, e.rowId());
                expandedId = null;
                rebuildRows();
                syncSelection(0);
                break;
            case "retry_failed":
                for (Mislukt x : misluktNu())
                    if (x.opdracht.id.equals(e.taskId)) {
                        if (x.opdracht.pinned)
                            BackgroundRunner.takePrefetchedMirror(x.opdracht.key);
                        if (BackgroundRunner.enqueue(m, x.opdracht, m.net) < 0)
                            m.toast("Wachtrij opslaan mislukt");
                        else
                            // A retry can already have failed again with this same ID.
                            streep(e);
                        m.status();
                        break;
                    }
                expandedId = null;
                rebuildRows();
                syncSelection(0);
                break;
            case "remove_failed":
                vergeet(m, e.rowId(), null);
                streep(e);
                expandedId = null;
                rebuildRows();
                syncSelection(Math.min(plek, rows.size() - 1));
                m.toast("Verwijderd uit lijst");
                break;
            case "prioritize_queued":
                if (DownloadQueue.moveToFront(m, e.rowId()))
                    m.toast("Staat nu als volgende in de wachtrij ✓");
                expandedId = null;
                rebuildRows();
                syncSelection(0);
                break;
            case "stop_bg":
                if (bgOf(e) == null) break;
                BackgroundRunner.stopActive(m, false, e.taskId);
                expandedId = null;
                m.toast("Download gestopt.");
                rebuildRows();
                syncSelection(Math.min(plek, rows.size() - 1));
                break;
            case "stop_transfer":
                Transfer.Task curTask = Transfer.current;
                if (curTask != null) {
                    curTask.cancel();
                    m.toast("Download gestopt.");
                    rebuildRows();
                    syncSelection(Math.min(plek, rows.size() - 1));
                }
                break;
            case "resume_job":
                if (m.job != null && m.job.ready != null)
                    m.job.choose();
                break;
            case "poll_job":
                if (m.job != null) {
                    m.toast("Status controleren bij TorBox…");
                    m.job.poll();
                }
                break;
            case "stop_job":
                if (m.job != null) {
                    Main.Job target = m.job;
                    m.confirm("Lokale taak stoppen?",
                            "Deze opdracht stopt in DuoShop. Online bestanden in je TorBox-account blijven staan.",
                            "Stoppen", () -> {
                                target.clear();
                                open(m);
                            });
                }
                break;
            case "change_folder":
                if (e.key != null && e.key.contains("|addon:"))
                    m.addonFolderSetup(e.system, () -> open(m));
                else
                    m.platforms.details(e.system);
                break;
            case "open_game":
                if (e.resolved != null)
                    Store.bekijk(m, e.resolved);
                break;
            case "remove_queued": {
                BackgroundRunner.Active curBg = BackgroundRunner.active;
                if (curBg != null && e.taskId.equals(curBg.entry.id)) {
                    BackgroundRunner.stopActive(m, false, e.taskId);
                    m.toast("Download gestopt.");
                } else if (DownloadQueue.remove(m, e.rowId())) {
                    m.status();
                    m.toast("Uit wachtrij verwijderd");
                } else {
                    curBg = BackgroundRunner.active;
                    if (curBg != null && e.taskId.equals(curBg.entry.id)) {
                        BackgroundRunner.stopActive(m, false, e.taskId);
                        m.toast("Download gestopt.");
                    }
                }
                expandedId = null;
                rebuildRows();
                syncSelection(Math.min(plek, rows.size() - 1));
                break;
            }
            case "remove_history":
                removeHistoryEntry(e);
                expandedId = null;
                rebuildRows();
                syncSelection(Math.min(plek, rows.size() - 1));
                m.toast("Verwijderd uit lijst");
                break;
        }
    }

    private void removeHistoryEntry(Entry target) {
        if (target == null)
            return;
        try {
            JSONArray old = new JSONArray(m.prefs.getString("historyList", "[]"));
            JSONArray next = new JSONArray();
            boolean removed = false;
            for (int i = 0; i < old.length(); i++) {
                JSONObject o = old.optJSONObject(i);
                if (!removed && o != null
                        && o.optLong("time", -1L) == target.time
                        && target.file.equals(o.optString("file", ""))
                        && target.key.equals(o.optString("key", ""))) {
                    removed = true;
                    continue;
                }
                next.put(old.get(i));
            }
            if (!removed && target.historyIndex >= 0 && target.historyIndex < old.length()) {
                next = new JSONArray();
                for (int i = 0; i < old.length(); i++)
                    if (i != target.historyIndex)
                        next.put(old.get(i));
            }
            if (next.length() == 0)
                m.prefs.edit().remove("historyList").remove("history").apply();
            else
                m.prefs.edit().putString("historyList", next.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    Entry selectedEntry(int rowIndex) {
        if (rows.isEmpty())
            return null;
        int idx = Math.max(0, Math.min(rows.size() - 1, rowIndex));
        return rows.get(idx).entry;
    }

    // ---- Drawing: every download is a race on a ruler ----

    private final BiebBlad blad = new BiebBlad();
    private BiebPodium podium;
    /** What every running row shows right now, and since when. */
    private final Map<String, float[]> getoond = new HashMap<>();
    private final Map<String, Long> getoondOp = new HashMap<>();

    /** What the drawings have to know about one download. */
    private static final class Beeld {
        int stand = BiebBaan.WACHT;
        /** 0..1, or below 0 while the length is not known. */
        float deel;
        /** The real percentage, without the glide. */
        int pct;
        /** What is going on, how much there is, how fast it goes, and a line about the source. */
        String kop = "", groot = "", snel = "", bron = "", prent = "download";
        int slip = BiebBlad.KAART;
        boolean preKlaar;
        boolean procent() {
            return deel > 0 && deel < 1 || stand == BiebBaan.RENT && deel >= 0 || preKlaar;
        }
        String regel() {
            return stand == BiebBaan.VALT ? groot : plak(kop, groot, snel);
        }
    }
    private static String plak(String... delen) {
        StringBuilder b = new StringBuilder();
        for (String d : delen)
            if (d != null && !d.isEmpty())
                b.append(b.length() > 0 ? " · " : "").append(d);
        return b.toString();
    }
    private static String maat(long bytes) {
        return bytes > 0 ? Main.maat(bytes) : "";
    }
    /** "1,84 van 4,39 GB": the unit only once when both have the same. */
    private static String van(long deel, long heel) {
        String a = maat(deel), b = maat(heel);
        int i = a.lastIndexOf(' ');
        return b.isEmpty() ? a : a.isEmpty() ? b : (i > 0 && b.endsWith(a.substring(i)) ? a.substring(0, i) : a) + " van " + b;
    }
    private static String nog(long rest, long perSeconde) {
        if (rest <= 0 || perSeconde < 16_000L)
            return "";
        long s = (rest + perSeconde - 1L) / perSeconde;
        return s < 60 ? "nog " + Math.max(1, s) + " sec" : s < 3600 ? "nog " + (s + 30) / 60 + " min"
                : s < 86400 ? "nog " + s / 3600 + " u " + s % 3600 / 60 + " min" : "";
    }
    private static String helpers(int seeds, int peers, long snel) {
        return seeds < 0 ? "" : plak(seeds + (seeds == 1 ? " seeder" : " seeders"),
                peers >= 0 ? peers + (peers == 1 ? " peer" : " peers") : "", snel > 0 ? Transfer.Task.formatSpeed(snel) : "");
    }
    /** Progress that glides instead of jumping, the same everywhere on the screen. */
    private float vloeiend(Entry e) {
        float doel = activeProgressPct(e);
        long nu = SystemClock.uptimeMillis();
        Long sinds = getoondOp.put(e.id, nu);
        float[] stand = getoond.computeIfAbsent(e.id, k -> new float[] {doel});
        stand[0] = sinds == null || doel < stand[0] - 15 ? doel : glij(stand[0], doel, nu - sinds);
        return stand[0] / 100f;
    }
    private Beeld beeld(Entry e) {
        Beeld b = new Beeld();
        if (!e.fout.isEmpty()) {
            b.stand = BiebBaan.VALT;
            b.kop = "Mislukt";
            b.groot = e.fout;
            b.prent = "info";
            b.slip = BiebBlad.MIS;
        } else if (e.active) {
            BackgroundRunner.Active bg = bgOf(e);
            Transfer.Task t = bg != null ? null : Transfer.current;
            Main.Job j = m.job;
            b.stand = BiebBaan.RENT;
            b.slip = BiebBlad.ACCENT;
            b.pct = activeProgressPct(e);
            b.deel = activeIndeterminate(e) ? -1 : vloeiend(e);
            if (bg != null || t != null) {
                long klaar = bg != null ? bg.doneBytes : t.doneBytes, heel = bg != null ? bg.totalBytes : t.totalBytes,
                     snel = bg != null ? bg.currentSpeed() : t.speedBytesPerSec;
                long phaseStart = bg != null ? bg.phaseStartMs : t.phaseStartMs;
                boolean etaReady = phaseStart <= 0L || SystemClock.elapsedRealtime() - phaseStart >= 2000L;
                b.kop = bg != null ? bg.phase : t.phase;
                b.groot = klaar > 0 && b.deel >= 0 ? van(klaar, heel) : maat(heel);
                b.snel = b.deel >= 0 ? plak(Transfer.Task.formatSpeed(snel), etaReady ? nog(heel - klaar, snel) : "") : "";
                if (bg != null)
                    b.bron = helpers(bg.seeds, bg.peers, bg.cloudSpeed);
            } else if (j != null) {
                b.kop = j.status == null ? "Voorbereiden…" : j.status;
                b.groot = maat(j.expectedBytes);
                b.bron = helpers(j.seeds, j.peers, j.torboxSpeed);
                if (e.stuk) {
                    b.stand = BiebBaan.VALT;
                    b.slip = BiebBlad.MIS;
                    b.prent = "info";
                    b.deel = 0;
                    b.groot = b.kop;
                    b.kop = "Mislukt";
                } else if (!j.running && j.ready != null) {
                    b.stand = BiebBaan.WACHT;
                    b.slip = BiebBlad.GOUD;
                    b.deel = 0;
                }
            }
            if (b.procent())
                b.kop = PCT_WEG.matcher(b.kop).replaceAll("");
        } else if (e.paused) {
            b.stand = BiebBaan.SLAAPT;
            b.kop = "Gepauzeerd";
            b.deel = e.size > 0 ? Math.min(.99f, e.pausedBytes / (float) e.size) : 0;
            b.groot = e.pausedBytes > 0 ? van(e.pausedBytes, e.size) + " bewaard" : maat(e.size);
            b.prent = "pause";
            b.slip = BiebBlad.GOUD;
        } else if (e.queued) {
            BackgroundRunner.Prefetch pf = prefetchOf(e);
            if (pf != null && (pf.progress > 0 || pf.completed)) {
                b.stand = pf.completed ? BiebBaan.KLAAR : BiebBaan.RENT;
                b.preKlaar = pf.completed;
                b.deel = Math.max(0.01f, Math.min(1f, pf.progress / 100f));
                b.pct = pf.progress;
                b.kop = pf.completed ? "Alvast gedownload" : "Alvast downloaden " + pf.progress + "%";
                b.groot = pf.totalBytes > 0 ? van(pf.doneBytes, pf.totalBytes) : maat(e.size);
                b.snel = pf.completed ? "Wacht op uitpakken" : Transfer.Task.formatSpeed(pf.speedBps);
                b.prent = "download";
                b.slip = BiebBlad.ACCENT;
            } else {
                boolean wifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
                boolean net = BackgroundRunner.waitsForInternet(m);
                b.kop = wifi ? "Wacht op Wi-Fi" : net ? BackgroundRunner.WAITS_FOR_INTERNET : e.queuePos <= 1 ? "Als volgende aan de beurt" : "Nummer " + e.queuePos + " in de wachtrij";
                b.groot = maat(e.size);
                b.prent = wifi || net ? "wifi" : "list";
                b.slip = wifi || net ? BiebBlad.GOUD : BiebBlad.KAART;
            }
        } else {
            b.stand = BiebBaan.KLAAR;
            b.deel = 1;
            b.kop = "Opgeslagen";
            b.groot = maat(e.size);
            b.prent = "check";
            b.slip = BiebBlad.GOED;
        }
        b.kop = T.phase(b.kop);
        b.groot = T.ui(b.groot);
        b.snel = T.ui(b.snel);
        return b;
    }
    private int stand(Entry e) {
        return !e.fout.isEmpty() || e.stuk ? BiebBaan.VALT : e.active ? BiebBaan.RENT : e.paused ? BiebBaan.SLAAPT : e.queued ? BiebBaan.WACHT : BiebBaan.KLAAR;
    }

    private boolean samen(boolean duo) {
        return duo || m.dual() || podium != null && podium.zichtbaar();
    }
    private boolean toetsen() {
        return m.controls.pad;
    }
    private void podiumVers() {
        if (podium != null)
            podium.postInvalidate();
    }

    void applyHighlight(View v, int i, boolean hot) {
        if (v instanceof BiebRij)
            ((BiebRij) v).hot(hot);
    }

    /** One row, the same on both screens of a dual device and on a single screen. */
    View buildRowView(Context ctx, int i, boolean hot, boolean onCompanion, View oud) {
        Row r = i >= 0 && i < rows.size() ? rows.get(i) : null;
        if (r == null)
            return new View(ctx);
        BiebRij v;
        if (r.child || r.entry == null && !"empty".equals(r.actionId)) {
            v = BiebRij.actie(oud, ctx, onCompanion, hot, toetsen(), r.child, r.glyph, r.label.replace("   ·   ", " · "),
                    uitleg(r, onCompanion), soort(r.actionId));
        } else if (r.entry == null)
            v = leegrij(ctx, r, onCompanion, oud);
        else if (r.entry.active && !r.entry.stuk)
            v = loopbaan(ctx, r, hot, onCompanion);
        else
            v = briefje(ctx, i, hot, onCompanion, oud);
        v.gekozen = this::podiumVers;
        if (!onCompanion && i == m.option)
            podiumVers();
        return v;
    }
    /** The explanation of a button; short where the page beside it already shows the folder. */
    private String uitleg(Row r, boolean duo) {
        if ("clear_history".equals(r.actionId))
            return "Je ROM-bestanden blijven veilig staan";
        if ("open_game".equals(r.actionId) && samen(duo) && r.entry.fout.isEmpty())
            return "Details, schermen en andere uitgaven";
        if ("remove_history".equals(r.actionId))
            return "Je ROM-bestand blijft veilig staan";
        if ("pause_bg".equals(r.actionId))
            return r.subtitle.startsWith("Bewaar") ? "Later verder waar je was gebleven" : r.subtitle;
        if (r.subtitle.startsWith("Breekt de huidige download af"))
            return "De volgende in de wachtrij begint vanzelf";
        return "change_folder".equals(r.actionId) && samen(duo) && !(podium != null && podium.krap())
                ? "Andere map kiezen, ZIP bewaren of uitpakken"
                : r.subtitle.replace("  ·  ", " · ");
    }
    private static int soort(String actie) {
        switch (actie) {
            case "resume_paused": case "resume_job": case "retry_failed": case "poll_job":
                return BiebRij.HOOFD;
            case "stop_bg": case "stop_transfer": case "stop_job": case "remove_queued": case "remove_history": case "remove_failed":
            case "clear_queue_top": case "clear_history":
                return BiebRij.WEG;
            default:
                return BiebRij.GEWOON;
        }
    }
    private BiebRij leegrij(Context ctx, Row r, boolean duo, View oud) {
        boolean samen = samen(duo);
        Object[] merk = {"leeg", samen, r.toString(), r.label, r.subtitle};
        BiebRij zelfde = BiebRij.weer(oud, ctx, merk);
        if (zelfde != null)
            return zelfde;
        BiebRij v = new BiebRij(ctx, samen ? 62 : 84, true, false, r.toString());
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c);
            RectF k = new RectF(px, 2, w - px * 2, h - 3);
            Papier.kaart(c, k, 9, Papier.kaart, Papier.rand, 1);
            icon(c, "tas", k.left + 28, k.centerY(), 30, Papier.inkt);
            float x = k.left + 56, ruim = k.right - 12 - x;
            if (!samen)
                text(c, T.ui(r.label), x, k.centerY() - 13, 18, ruim, Papier.inkt, black, false);
            BiebRij.regels(c, r.subtitle, x, k.centerY() + (samen ? 0 : 13), ruim, 16, 2, samen ? Papier.inkt : Papier.inkt2, body);
            return 0;
        };
        return v.merk(merk);
    }
    private void focusedTitle(android.graphics.Canvas c, String title, String detail,
            float x, float center, float width, int ink, int secondary) {
        if (detail.isEmpty()) {
            BiebRij.kopregel(c, title, x, center, width, ink);
            return;
        }
        BiebRij.titel(c, title, x, center - 10, width, ink);
        text(c, detail, x, center + 10, 15, width, secondary, body, false);
    }

    /** The running download: a wide row with the whole race on it. */
    private BiebRij loopbaan(Context ctx, Row r, boolean hot, boolean duo) {
        Entry e = r.entry;
        boolean open = e.id.equals(expandedId), samen = samen(duo), toetsen = toetsen();
        String edition = e.shortRelease();
        BiebRij v = new BiebRij(ctx, samen ? 112 : 124, duo, hot, plak(r.toString(), edition));
        v.levend = true;
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c);
            RectF k = new RectF(px, 2, w - px * 2, h - 3);
            BiebRij.vel(c, k, aan, open);
            Beeld b = beeld(e);
            if (e.resolved != null)
                Doos.teken(c, e.resolved, Media.get(e.resolved), k.left + 45, k.bottom - 8, 62, k.height() - 18, Doos.DRAAI, Doos.KANTEL, 1, false);
            float x = k.left + 88, rand = k.right - 14;
            int tekst = Papier.rijTekst(aan), bij = Papier.rijTekst2(aan);
            // the page beside or above runs the same race already
            if (aan && samen) {
                float vrij = rand - BiebRij.knop(c, open ? "Sluiten" : "Opties", rand, k.centerY(), toetsen) - 10;
                focusedTitle(c, r.label, edition, x, k.centerY(), vrij - x, tekst, bij);
                return 0;
            }
            Entry nu = open && samen ? selectedEntry(m.option) : null;
            if (nu != null && nu.id.equals(e.id)) {
                BiebRij.hoek(c, rand - 5, k.centerY(), true, bij);
                focusedTitle(c, r.label, edition, x, k.centerY(), rand - 22 - x, tekst, bij);
                return 0;
            }
            String proc = b.procent() ? b.pct + "%" : "";
            BiebRij.hoek(c, rand - 5, k.top + 21, open, bij);
            float vrij = rand - 22;
            if (!proc.isEmpty())
                vrij -= BiebRij.rechts(c, proc, vrij, k.top + 21, 27, tekst, display) + 10;
            float tb = Math.min(vrij - x, BiebRij.breed(r.label, 18, black));
            if (!e.methodBadge.isEmpty()) {
                float eb = Papier.etiketBreed(null, e.methodBadge, 18);
                if (tb + eb + 10 > vrij - x && vrij - x - eb - 10 > 150)
                    tb = vrij - x - eb - 10;
                if (tb + eb + 9 <= vrij - x)
                    Papier.etiket(c, null, e.methodBadge, x + tb + 8, k.top + 20, 18, aan ? Papier.strook : Papier.papier, tekst, eb);
            }
            text(c, r.label, x, k.top + 20, 18, tb + 2, tekst, black, false);
            text(c, plak(edition, T.ui(b.regel())), x, k.top + 41, 15, rand - x, bij, body, false);
            return BiebBaan.teken(c, new RectF(x, k.top + 52, rand, k.bottom - 9), 16, b.deel, b.stand, true, aan);
        };
        return v;
    }
    /** Waiting, sleeping, broken off or done: a small note on the row tells which. */
    private BiebRij briefje(Context ctx, int i, boolean hot, boolean duo, View oud) {
        Row r = rows.get(i);
        Entry e = r.entry;
        boolean open = e.id.equals(expandedId), samen = samen(duo), toetsen = toetsen();
        int groep = groep(e);
        int vorige = i - 1;
        while (vorige >= 0 && rows.get(vorige).child) vorige--;
        boolean eerste = vorige < 0 || rows.get(vorige).entry == null || groep(rows.get(vorige).entry) != groep;
        String naam = groep == 1 ? "Mislukt" : groep == 2 ? "Wachtrij" : "Klaar", telling = "" + inGroep[groep];
        float kop = eerste ? 34 : 0;
        BackgroundRunner.Prefetch initPf = prefetchOf(e);
        boolean prefetchedRow = initPf != null;
        boolean initPfLive = initPf != null && (initPf.progress > 0 || initPf.completed);
        Beeld b = beeld(e);
        String sub = groep == 1 ? b.groot : groep == 2 ? plak(b.stand == BiebBaan.SLAAPT || "wifi".equals(b.prent) || initPfLive ? b.kop : "",
                initPfLive ? b.snel : b.groot, initPfLive ? "" : e.methodBadge)
                : plak(b.groot, e.methodBadge, e.path);
        // everything the drawing below looks at; the box is known by its picture, or else by its console and title
        Game g = e.resolved;
        String edition = e.shortRelease();
        Object[] merk = {"briefje", duo, toetsen, e.id, r.toString(), r.label, groep, eerste, eerste ? telling : "", open, samen,
                b.stand, b.deel, b.slip, b.prent, sub, edition, prefetchedRow, initPfLive, e.queuePos, e.system, e.methodBadge, System.identityHashCode(g == null ? null : Media.get(g)),
                g == null ? null : g.system, g == null ? null : g.title, g == null ? null : g.picture};
        BiebRij zelfde = prefetchedRow ? null : BiebRij.weer(oud, ctx, merk);
        if (zelfde != null) {
            if (duo)
                zelfde.hot(hot);
            return zelfde;
        }
        BiebRij v = new BiebRij(ctx, kop + 64, duo, hot, plak(r.toString(), edition));
        v.levend = prefetchedRow;
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c);
            if (kop > 0)
                BiebRij.kop(c, groep == 1 ? "info" : groep == 2 ? "list" : "check", naam, telling, w, kop);
            RectF k = new RectF(px, kop + 2, w - px * 2, h - 3);
            BiebRij.vel(c, k, aan, open);
            BackgroundRunner.Prefetch lpf = prefetchedRow ? prefetchOf(e) : null;
            boolean lPfLive = lpf != null && (lpf.progress > 0 || lpf.completed);
            Beeld lb = prefetchedRow ? beeld(e) : b;
            String lSub = prefetchedRow
                    ? (lPfLive ? plak(lb.kop, lb.snel)
                            : plak("wifi".equals(lb.prent) ? lb.kop : "", lb.groot, e.methodBadge))
                    : sub;
            int tekst = Papier.rijTekst(aan), bij = Papier.rijTekst2(aan);
            float cy = k.centerY(), rand = k.right - 13;
            // the note, stuck on with a piece of tape
            RectF n = new RectF(k.left + 10, cy - 16, k.left + 42, cy + 18);
            int vul = lb.slip == BiebBlad.KAART ? Papier.kaart : new BiebBlad.Slip(null, "", lb.slip).vul(), inkt = Papier.op(vul);
            Papier.kaart(c, n, 2, vul, Papier.rand, 1);
            Papier.tape(c, n.centerX(), n.top, 18, 7, -4, lb.slip == BiebBlad.GOUD ? Papier.accent : Papier.GOUD);
            if (groep == 2 && lb.stand == BiebBaan.WACHT && !"wifi".equals(lb.prent) && !lPfLive)
                text(c, "" + e.queuePos, n.centerX(), n.centerY() + 2, 24, 30, inkt, display, true);
            else
                Papier.prent(c, lb.prent, n.centerX(), n.centerY() + 2, 20, inkt,
                        "info".equals(lb.prent) ? Papier.op(inkt) : Scene.mix(inkt, vul, .35f), Scene.mix(inkt, vul, .7f));
            if (e.resolved != null)
                Doos.teken(c, e.resolved, Media.get(e.resolved), k.left + 70, k.bottom - px * 2.5f, 38, k.height() - 11, Doos.DRAAI, Doos.KANTEL, 1, false);
            float x = k.left + 98;
            if (aan && samen) {
                rand -= BiebRij.knop(c, open ? "Sluiten" : "Opties", rand, cy, toetsen) + 10;
                focusedTitle(c, r.label, edition, x, cy, rand - x, tekst, bij);
                return 0;
            }
            BiebRij.hoek(c, rand - 5, cy, open, bij);
            rand -= 24;
            if (open && samen) {
                focusedTitle(c, r.label, edition, x, cy, rand - x, tekst, bij);
                return 0;
            }
            long straks = 0;
            if (((lb.stand == BiebBaan.SLAAPT || lb.stand == BiebBaan.RENT) && lb.deel > 0
                    || (lPfLive && lb.stand == BiebBaan.KLAAR) || lb.stand == BiebBaan.VALT) && w > 400) {
                float baan = Math.min(150, w * .24f);
                straks = BiebBaan.teken(c, new RectF(rand - baan, k.top + 5, rand, k.bottom - 9), 12, lb.deel,
                        lb.stand, true, aan);
                rand -= baan + 12;
            }
            BiebRij.titel(c, r.label, x, cy - 10, rand - x, tekst);
            BiebRij.console(c, e.system, x + 9, cy + 10, 15, Scene.night != aan);
            // whole parts give way: how it is fetched, then what the note with the bars already says
            String regel = edition.isEmpty() ? T.ui(lSub) : plak(edition, T.ui(lSub));
            if (groep == 2)
                for (String[] weg : new String[][] {{" · " + e.methodBadge, ""}, {"Gepauzeerd · ", ""}, {" bewaard", ""}})
                    if (BiebRij.breed(regel, 15, body) > rand - x - 24)
                        regel = regel.replace(T.ui(weg[0]), weg[1]);
            text(c, regel, x + 24, cy + 10, 15, rand - x - 24, bij, body, false);
            return straks;
        };
        return v.merk(merk);
    }
    private static int groep(Entry e) {
        return e.active && !e.stuk ? 0 : !e.fout.isEmpty() || e.stuk ? 1 : e.queued ? 2 : 3;
    }

    /** Fills the pop-up page with everything known about this download. */
    private Beeld vulBlad(Entry e) {
        Game g = e.resolved;
        if (g != null && Media.get(g) == null)
            Media.load(m, g);
        Beeld b = beeld(e);
        blad.leeg(g, e.title);
        if (!e.system.isEmpty())
            blad.feit("sys:" + e.system, podium != null && podium.krap() ? shortCode(e.system) : Systems.label(e.system), BiebBlad.KAART);
        blad.feit(null, Editions.detail(g), BiebBlad.GOUD);
        blad.feit(null, e.methodBadge.isEmpty() ? "" : e.methodBadge, BiebBlad.KAART);
        String bron = e.provider();
        if (!bron.equalsIgnoreCase(e.methodBadge))
            blad.feit(null, bron, BiebBlad.STIL);
        if (!b.procent())
            blad.feit(null, e.size > 0 ? maat(e.size) : "", BiebBlad.KAART);
        // who shares it stands below the amount, where the speed of a direct download stands
        if (b.snel.isEmpty() && b.procent())
            b.snel = b.bron;
        else
            blad.feit("link", b.bron, BiebBlad.KAART);
        if (e.active && m.links.slots != null && Transfer.current == null && bgOf(e) == null)
            blad.feit(null, m.links.slots.free() + " van " + m.links.slots.total + " plekken vrij", BiebBlad.KAART);
        if (g != null) {
            BlueRoms.Details meta = Fotos.van(g);
            String dDate = meta != null && !meta.date.isEmpty() ? meta.date
                    : g.blue != null && g.blue.date != null ? g.blue.date : "";
            blad.feit(null, dDate.isEmpty() ? "" : BlueRoms.formatDate(dDate), BiebBlad.STIL);
            blad.feit(null, Main.genreOf(g), BiebBlad.STIL);
            String dScore = meta != null && !meta.score.isEmpty() ? meta.score
                    : g.blue != null && g.blue.score != null ? g.blue.score : "";
            blad.score = formatBadgeScore(dScore);
        }
        String archive = extractionHint(e, Systems.keep(m.prefs, e.system), b.stand == BiebBaan.KLAAR);
        String filename = e.file.isEmpty() && g != null ? (!g.file.isEmpty() ? g.file : g.edition) : e.file;
        if (!filename.isEmpty())
            blad.onder.add(new BiebBlad.Slip("box", filename, BiebBlad.KAART));
        blad.onder.add(new BiebBlad.Slip("folder", plak(e.path.isEmpty() ? Systems.path(m.prefs, e.system) : e.path,
                archive), BiebBlad.KAART));
        blad.voet = new BiebBlad.Slip(b.prent, b.kop, b.slip);
        return b;
    }
    static String extractionHint(Entry entry, boolean keep, boolean done) {
        String ext = Systems.ext(entry.file);
        if (done || !("zip".equals(ext) || "7z".equals(ext)))
            return "";
        return keep && (entry.key == null || !entry.key.contains("|addon:"))
                ? (ext.equals("7z") ? "7Z bewaren" : "ZIP bewaren") : "uitpakken";
    }
    private static final int REGELS = 10;
    /** The big figures: how far, how much, how fast; or why it went wrong. */
    private void cijfers(Canvas c, RectF r, Beeld b, float groot, boolean kaart) {
        boolean fout = b.stand == BiebBaan.VALT;
        String p = fout || !b.procent() ? "" : (b.stand == BiebBaan.RENT ? b.pct : Math.round(b.deel * 100)) + "%";
        if (p.isEmpty() && b.groot.isEmpty())
            return;
        float maat = Math.min(18, fout ? groot * .46f : groot * .42f), pb = p.isEmpty() ? 0 : BiebRij.breed(p, groot, display) + groot * .28f, rand = kaart ? 9 : 0;
        if (kaart) {
            // rather a little smaller than a figure without its end
            float ruim = r.width() - rand * 2 - pb;
            while (!fout && maat > 11.5f && Math.max(BiebRij.breed(b.groot, maat, bold), BiebRij.breed(b.snel, maat, body)) > ruim) maat -= .5f;
            float b1 = BiebRij.breed(b.groot, maat, fout ? body : bold), b2 = b.snel.isEmpty() ? 0 : BiebRij.breed(b.snel, maat, body);
            RectF k = new RectF(r.left, r.top, Math.min(r.right, r.left + rand * 2 + pb + Math.max(b1, b2) + 3), r.bottom);
            Papier.kaart(c, k, 6, Papier.kaart, Papier.rand, 2);
            r = new RectF(k.left + rand, k.top, k.right - rand + 3, k.bottom);
        }
        float x = r.left + pb, cy = r.centerY();
        String langst = b.snel.isEmpty() ? b.groot : b.snel;
        // letters on whole screen pixels turn out a little wider than they measure
        float over = (r.width() - pb) * .96f;
        while (!kaart && !fout && maat > 13 && BiebRij.breed(langst, maat, b.snel.isEmpty() ? bold : body) > over) maat -= .5f;
        if (!kaart && !p.isEmpty() && BiebRij.breed(langst, maat, b.snel.isEmpty() ? bold : body) > over) {
            // a narrow page: the percentage first, the speed on a line of its own
            boolean kort = b.snel.isEmpty();
            float klein = 13.5f, een = r.top + r.height() * .30f, twee = r.top + r.height() * .80f;
            text(c, p, r.left, een, groot * .72f, r.width(), Papier.inkt, display, false);
            x = r.left + BiebRij.breed(p, groot * .72f, display) + 8;
            if (!kort)
                text(c, b.groot, x, een, klein, r.right - x, Papier.inkt, bold, false);
            text(c, kort ? b.groot.replace(" " + T.ui("bewaard"), "") : b.snel, r.left, twee, klein, r.width(), Papier.inkt2, kort ? bold : body, false);
            return;
        }
        if (!p.isEmpty())
            text(c, p, r.left, cy, groot, pb + 4, Papier.inkt, display, false);
        if (b.snel.isEmpty()) {
            // the reason of a failure has to be readable to its end; pagina() already made room for all its lines
            float ruim = r.right - x, plek = r.height() - (kaart ? 12 : 4);
            int regels = fout ? REGELS : 2;
            while (fout && maat > 11.5f && BiebRij.hoogte(b.groot, ruim, maat, regels, body) > plek) maat -= .5f;
            while (fout && regels > 2 && BiebRij.hoogte(b.groot, ruim, maat, regels, body) > plek) regels--;
            BiebRij.regels(c, b.groot, x, cy, ruim, maat, regels, Papier.inkt, fout ? body : bold);
        } else {
            text(c, b.groot, x, cy - maat * .56f, maat, r.right - x, Papier.inkt, bold, false);
            text(c, b.snel, x, cy + maat * .62f, maat, r.right - x, Papier.inkt2, body, false);
        }
    }

    /** Renders the upper screen without tap areas. */
    void drawTopCard(Canvas c, float w, float h, int rowIdx) {
        drawTopCard(c, w, h, rowIdx, null);
    }
    /** The page with the box of this row, or null when the row is no download. */
    Toneel toneel(int rij) {
        return selectedEntry(rij) == null ? null : blad.toneel;
    }
    /** The upper screen: the box in its own scenery, and under it the whole race on one long ruler. */
    void drawTopCard(Canvas c, float w, float h, int rowIdx, Showcase.HitMap hits) {
        Entry e = selectedEntry(rowIdx);
        View host = Showcase.gastheer(m);
        long straks;
        if (e == null) {
            Showcase.backdrop(c, w, h);
            straks = overzicht(c, new RectF(Showcase.KANT, 46, w - 16, h - 12), true);
        } else
            straks = pagina(c, new RectF(0, 0, w, h), e, host, true, hits);
        Showcase.drawTopBar(c, m, w, TITLE, null, hits);
        if (straks > 0 && host != null && Motion.enabled())
            Motion.stap(host, straks);
    }
    private long pagina(Canvas c, RectF v, Entry e, View host, boolean boven, Showcase.HitMap hits) {
        Beeld b = vulBlad(e);
        boolean breed = v.width() > v.height() * 1.15f;
        float px = Papier.px(c), groot = boven ? 46 : breed ? 32 : 36;
        boolean telt = b.procent() || b.stand == BiebBaan.VALT;
        float over = !breed ? v.width() - px * 20 : boven ? v.width() * .475f - Showcase.KANT : v.width() * .5f - px * 16;
        float cijfer = groot * (breed ? 1.08f : 1.05f);
        // the reason of a failure gets the height its lines ask for, as far as the page allows
        if (b.stand == BiebBaan.VALT)
            cijfer = Math.max(cijfer, Math.min(v.height() * (breed ? .36f : .45f),
                    BiebRij.hoogte(b.groot, over, 12.5f, REGELS, body) + (breed ? 13 : 5)));
        float rij = boven ? 76 : breed ? 54 : Math.max(54, Math.min(62, v.height() * .13f)), onder = rij + (breed || !telt ? 10 : 11.5f + cijfer);
        RectF boek = new RectF(v.left, v.top, v.right, v.bottom - onder);
        blad.staart = onder;
        blad.balk = boven || podium == null ? 0 : podium.balk;
        if (breed && telt) {
            float mh = cijfer;
            blad.middenHoog = mh + 10;
            blad.midden = (cc, vrij) -> {
                float my = vrij.top, bot = Math.min(vrij.bottom - 2, my + mh);
                if (bot - my >= 24)
                    cijfers(cc, new RectF(vrij.left, my, vrij.right + (boven ? 14 : 18), bot), b, groot, true);
            };
        }
        blad.teken(c, m, boek, host, boven, hits);
        // the strip below the page carries the race
        c.save();
        c.clipRect(v.left, boek.bottom, v.right, v.bottom);
        Papier.vel(c, v.left, boek.bottom, v.right, v.bottom);
        Papier.spiraal(c, v.left, v.top, v.bottom, px * 8);
        c.drawRect(v.left + px * 9, boek.bottom, v.right, boek.bottom + px, fill(Papier.rand));
        float x = boven ? Showcase.KANT : v.left + px * 16, rand = v.right - (boven ? 16 : px * 4);
        if (!breed && telt)
            cijfers(c, new RectF(x, boek.bottom + 6, rand, boek.bottom + 6 + cijfer), b, groot, false);
        long straks = BiebBaan.teken(c, new RectF(x, v.bottom - rij - 4, rand, v.bottom - (boven ? 8 : 6)), boven ? 24 : 21, b.deel, b.stand, true);
        c.restore();
        return straks;
    }
    /** Nothing is chosen: an empty track that invites, or the boxes that already came in. */
    private long overzicht(Canvas c, RectF v, boolean boven) {
        boolean breed = v.width() > v.height() * 1.15f;
        List<Game> dozen = new ArrayList<>();
        List<String> slips = new ArrayList<>();
        long som = 0;
        int klaar = 0;
        for (Entry e : entries)
            if (groep(e) == 3) {
                klaar++;
                som += e.size;
                if (e.resolved != null && dozen.size() < 15) {
                    dozen.add(e.resolved);
                    slips.add(shortCode(e.system));
                }
            }
        float groot = boven ? 34 : 26, lees = boven ? 18 : 16, links = breed ? v.width() * (dozen.isEmpty() ? .62f : .36f) : v.width();
        String kop = klaar > 0 ? klaar + " opgeslagen" : "Nog geen downloads";
        float y = BiebBlad.kop(c, kop, v.left, v.top, links, v.height() * .4f, groot) + 12;
        if (klaar > 0) {
            if (som > 0)
                Papier.etiket(c, maat(som), v.left, y + 11, boven ? 23 : 21, Papier.kaart, Papier.inkt);
            y += 34;
            if (!dozen.isEmpty())
                BiebBlad.planken(c, breed ? new RectF(v.left + links + 14, v.top + 2, v.right, v.bottom)
                                          : new RectF(v.left, y, v.right, v.bottom), dozen, slips);
            if (breed && v.bottom - y > 70)
                return BiebBlad.toeschouwer(c, v.left, v.bottom, links - 8, boven ? 4 : 3, true);
            return 0;
        }
        BiebRij.alinea(c, "Kies iets moois en het rent zo naar je ROM-map.", v.left, y, links, lees, 3, Papier.inkt, body);
        float hoog = Math.min(v.height() * .5f, boven ? 130 : 110);
        return BiebBaan.teken(c, new RectF(v.left, v.bottom - hoog, v.right, v.bottom), boven ? 26 : 22, 0, BiebBaan.WACHT, true);
    }
    /** The same page beside or above the list on a device with one screen. */
    private final class Naast implements BiebPodium.Maker {
        private Entry nu() {
            return selectedEntry(podium == null ? m.option : podium.keuze());
        }
        public Game spel() {
            Entry e = nu();
            return e == null ? null : e.resolved;
        }
        public Toneel toneel() {
            return blad.toneel;
        }
        public long teken(Canvas c, RectF v, View host, Showcase.HitMap hits) {
            Entry e = nu();
            if (e != null)
                return pagina(c, v, e, host, false, hits);
            float px = Papier.px(c);
            Papier.spiraal(c, v.left, v.top, v.bottom, px * 8);
            return overzicht(c, new RectF(v.left + px * 16, v.top + 12 + (podium == null ? 0 : podium.balk), v.right - px * 5, v.bottom - 10), false);
        }
    }
}
