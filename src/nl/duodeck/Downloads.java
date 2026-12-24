package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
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

    final Main m;
    final List<Entry> entries = new ArrayList<>();
    final List<Row> rows = new ArrayList<>();
    String expandedId = null;
    AlertDialog dialog;
    BaseAdapter adapter;
    private boolean liveTicking;
    private String lastStructure = "";
    private static final Pattern PCT_NUM = Pattern.compile("(\\d{1,3})\\s*%");

    /**
     * Silky 60fps wall-clock progress bar that NEVER jumps back or stutters on adapter refreshes.
     * Supports both smooth indeterminate comet glide and eased determinate fill with luminous sheen.
     */
    static final class SmoothBar extends View {
        float displayPct = -1f;
        float targetPct = 0f;
        boolean indeterminate = true;
        long lastFrameMs = 0L;

        SmoothBar(Context ctx) {
            super(ctx);
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
        }

        void update(int pct, boolean indet) {
            float clamped = Math.max(0f, Math.min(100f, pct));
            boolean changed = indeterminate != indet || Math.abs(targetPct - clamped) > 0.01f;
            indeterminate = indet;
            targetPct = clamped;
            if (displayPct < 0f)
                displayPct = clamped;
            else if (clamped < displayPct - 15f)
                displayPct = clamped;
            if (changed)
                invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0f || h <= 0f)
                return;
            float r = h * 0.5f;
            long now = SystemClock.uptimeMillis();
            if (lastFrameMs == 0L)
                lastFrameMs = now;
            float dt = Math.max(0.001f, Math.min(0.064f, (now - lastFrameMs) / 1000f));
            lastFrameMs = now;

            // Track
            pill(c, 0, 0, w, h, r, button);

            if (indeterminate) {
                // Silky continuous comet wave driven strictly by global wall clock — NEVER resets!
                float cycle = Motion.enabled() ? ((now % 1350L) / 1350f) : 0.35f;
                float eased = (float) (0.5 - 0.5 * Math.cos(cycle * Math.PI));
                float segW = Math.max(h * 2.5f, w * 0.34f);
                float startX = -segW + eased * (w + segW);
                c.save();
                Path clip = new Path();
                clip.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
                c.clipPath(clip);
                Paint comet = new Paint(Paint.ANTI_ALIAS_FLAG);
                comet.setShader(new LinearGradient(startX, 0, startX + segW, 0,
                        new int[] {0x00ff3b4e, SEA, 0xffff808a, 0x00ff3b4e},
                        new float[] {0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
                c.drawRoundRect(startX, 0, startX + segW, h, r, r, comet);
                c.restore();
                if (Motion.enabled())
                    postInvalidateOnAnimation();
                return;
            }

            // Smooth exponential interpolation toward targetPct (never jumps backwards or snaps harshly)
            if (Motion.enabled() && Math.abs(targetPct - displayPct) > 0.15f) {
                float k = 1f - (float) Math.exp(-dt * 9.5f);
                displayPct += (targetPct - displayPct) * k;
            } else {
                displayPct = targetPct;
            }

            float fillW = Math.max(displayPct > 0.2f ? h : 0f, w * (displayPct / 100f));
            if (fillW > 0f) {
                c.save();
                Path clip = new Path();
                clip.addRoundRect(0, 0, fillW, h, r, r, Path.Direction.CW);
                c.clipPath(clip);
                c.drawRect(0, 0, fillW, h, gradient(0, 0, fillW, 0, SEA, 0xffff5c6c));
                // Subtle gliding highlight sheen across active bar (global wall clock!)
                if (Motion.enabled() && displayPct < 99.5f) {
                    float sheenT = (now % 1600L) / 1600f;
                    float sheenW = Math.max(h * 3f, w * 0.22f);
                    float sx = -sheenW + sheenT * (fillW + sheenW * 1.4f);
                    Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
                    sp.setShader(new LinearGradient(sx, 0, sx + sheenW, 0,
                            new int[] {0x00ffffff, 0x55ffffff, 0x00ffffff},
                            new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                    c.drawRect(sx, 0, sx + sheenW, h, sp);
                }
                c.restore();
            }
            if (Motion.enabled() && (Math.abs(targetPct - displayPct) > 0.15f || displayPct < 99.5f))
                postInvalidateOnAnimation();
        }
    }

    private BackgroundRunner.Active bgOf(Entry e) {
        return e != null && "active_bg".equals(e.id) ? BackgroundRunner.active : null;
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
        if (m.job == null || m.job.ready != null || m.job.retry)
            return false;
        return activeProgressPct(e) <= 1;
    }

    Downloads(Main owner) {
        m = owner;
    }

    static void open(Main m) {
        Downloads mgr = new Downloads(m);
        m.downloadsMgr = mgr;
        mgr.show();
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

    private Game resolveGame(String key, String title, String system) {
        if (key != null && !key.isEmpty()) {
            for (Catalog.Group grp : m.rows)
                if (grp.first().key().equals(key))
                    return grp.first();
            for (List<Game> feed : m.feeds.values())
                for (Game g : feed)
                    if (g.key().equals(key))
                        return g;
            for (Offline off : m.copies.values())
                for (Game g : off.games)
                    if (g.key().equals(key))
                        return g;
        }
        if (title != null && !title.isEmpty()) {
            for (Catalog.Group grp : m.rows)
                if (grp.first().title.equalsIgnoreCase(title)
                        && (system.isEmpty() || grp.first().system.equalsIgnoreCase(system)))
                    return grp.first();
            for (List<Game> feed : m.feeds.values())
                for (Game g : feed)
                    if (g.title.equalsIgnoreCase(title)
                            && (system.isEmpty() || g.system.equalsIgnoreCase(system)))
                        return g;
        }
        if (title != null && !title.isEmpty() && system != null && !system.isEmpty())
            return new Game(title, system, "Downloads");
        return null;
    }

    private void loadEntries() {
        entries.clear();
        BackgroundRunner.Active bg = BackgroundRunner.active;
        String activeBgId = bg != null ? bg.entry.id : "";
        if (bg != null) {
            Entry e = new Entry("active_bg", bg.entry.title, bg.entry.system, bg.fileName,
                    Systems.path(m.prefs, bg.entry.system), bg.entry.key, bg.totalBytes,
                    System.currentTimeMillis(), true, false, false, 0L, 0, -1, bg.methodBadge);
            Game live = resolveGame(bg.entry.key, bg.entry.title, bg.entry.system);
            e.resolved = (live != null && !live.picture.isEmpty()) ? live : bg.displayGame;
            if (e.resolved != null)
                Media.load(m, e.resolved);
            entries.add(e);
        }
        if (m.job != null) {
            Main.Job j = m.job;
            Transfer.Task t = Transfer.current;
            String file = t != null ? t.file.name : j.expected;
            long sz = t != null ? t.totalBytes : j.expectedBytes;
            Entry e = new Entry("active", j.title, j.system, file,
                    Systems.path(m.prefs, j.system), j.key, sz, System.currentTimeMillis(),
                    true, false, false, 0L, 0, -1, "TorBox");
            e.resolved = j.game != null ? j.game : resolveGame(j.key, j.title, j.system);
            if (e.resolved != null)
                Media.load(m, e.resolved);
            entries.add(e);
        }
        List<DownloadQueue.Entry> qList = DownloadQueue.all(m);
        int unpausedPos = 0;
        for (int qi = 0; qi < qList.size(); qi++) {
            DownloadQueue.Entry qj = qList.get(qi);
            if (!activeBgId.isEmpty() && activeBgId.equals(qj.id))
                continue;
            int qPos = qj.paused ? 0 : (++unpausedPos);
            long pBytes = qj.paused
                    ? Math.max(qj.pausedBytes, DirectDownloader.savedPartialBytes(DownloadQueue.partialFile(m, qj.id)))
                    : 0L;
            Entry e = new Entry("queue:" + qj.key, qj.title, qj.system, qj.expectedFile,
                    Systems.path(m.prefs, qj.system), qj.key, qj.expectedBytes,
                    qj.addedAt, false, true, qj.paused, pBytes, qPos, -1, DownloadMethod.shortBadge(qj.method));
            Game live = resolveGame(qj.key, qj.title, qj.system);
            e.resolved = (live != null && !live.picture.isEmpty()) ? live : qj.toDisplayGame();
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
                if (resolved == null || (resolved.picture.isEmpty() && !pic.isEmpty())) {
                    Game rebuilt = new Game(t, sys, src.isEmpty() ? "Downloads" : src);
                    rebuilt.file = f;
                    rebuilt.bytes = sz;
                    rebuilt.picture = pic;
                    if (!score.isEmpty() || !genre.isEmpty() || !date.isEmpty()) {
                        BlueRoms.Offer bo = new BlueRoms.Offer(t, sys, "", "", pic, date, score, sz);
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

    private void rebuildRows() {
        loadEntries();
        rows.clear();
        boolean expandedStillExists = false;
        boolean waitingWifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
        for (Entry e : entries) {
            if (e.id.equals(expandedId))
                expandedStillExists = true;
            String sub = e.active ? activeStatusLine(e)
                    : e.paused ? "⏸ Gepauzeerd"
                            + (e.pausedBytes > 0 ? "  ·  " + Main.size(e.pausedBytes).replaceFirst("^[\\s·]+", "") + " bewaard" : "")
                            + (e.size > 0 ? " / " + Main.size(e.size).replaceFirst("^[\\s·]+", "") : "")
                    : e.queued ? (waitingWifi ? "Wacht op Wi-Fi" : "Wachtrij #" + e.queuePos)
                            + (e.methodBadge.isEmpty() ? "" : "  ·  " + e.methodBadge)
                            + (e.size > 0 ? Main.size(e.size) : "")
                    : "Opgeslagen ✓"
                            + (e.size > 0 ? Main.size(e.size) : "")
                            + (e.path.isEmpty() ? "" : "  ·  " + e.path);
            rows.add(new Row(e, false, "toggle", e.title, sub, "sys:" + e.system,
                    e.active ? SEA : e.paused ? 0xff2563eb : e.queued ? GOLD : OK));
            if (e.id.equals(expandedId)) {
                if (e.active)
                    addActiveActions(e);
                else if (e.queued)
                    addQueuedActions(e);
                else
                    addHistoryActions(e);
            }
        }
        if (!expandedStillExists)
            expandedId = null;
        if (entries.isEmpty()) {
            rows.add(new Row(null, false, "empty", "Nog geen downloads",
                    "Kies een spel in de winkel om te downloaden.",
                    "download", night ? 0xff283856 : 0xff475569));
        }
        int histCount = 0;
        for (Entry e : entries)
            if (!e.active && !e.queued)
                histCount++;
        if (histCount > 0) {
            rows.add(new Row(null, false, "clear_history",
                    "Voltooide downloads wissen   ·   " + histCount,
                    "Maakt de downloadlijst leeg — je ROM-bestanden blijven veilig staan", "info", SEA));
        }
        lastStructure = structureSignature();
        if (adapter != null)
            adapter.notifyDataSetChanged();
        refreshViews();
    }

    private String structureSignature() {
        StringBuilder sb = new StringBuilder();
        BackgroundRunner.Active bg = BackgroundRunner.active;
        sb.append(bg != null
                ? "B1:" + bg.entry.id + ":" + bg.methodBadge + ":" + bg.fileName + ":" + bg.totalBytes + ":" + bg.sourceUsed
                : "B0");
        sb.append('|').append(m.job != null ? "J1:" + (m.job.ready != null) + ":" + m.job.running : "J0");
        sb.append('|').append(Transfer.current != null ? "T1" : "T0");
        sb.append('|').append(expandedId == null ? "" : expandedId);
        List<DownloadQueue.Entry> ql = DownloadQueue.all(m);
        sb.append('|').append(ql.size());
        for (DownloadQueue.Entry qe : ql)
            sb.append(',').append(qe.id).append(':').append(qe.paused ? 'P' : 'Q');
        sb.append('|').append(BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m) ? "W1" : "W0");
        sb.append('|').append(m.prefs.getString("historyList", "[]").length());
        return sb.toString();
    }

    private void updateActiveInPlace() {
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            if (!r.child && r.entry != null && r.entry.active) {
                String status = activeStatusLine(r.entry);
                int pct = activeProgressPct(r.entry);
                boolean indet = activeIndeterminate(r.entry);
                rows.set(i, new Row(r.entry, false, r.actionId, r.label, status, r.glyph, r.tintColor));
                updateListInPlace(dialog != null ? dialog.getListView() : null, r.entry.id, status, pct, indet);
                if (m.second != null && m.second.getChildAt(0) instanceof Remote)
                    updateListInPlace(((Remote) m.second.getChildAt(0)).choices, r.entry.id, status, pct, indet);
            }
        }
        m.invalidateTop(false);
    }

    private void updateListInPlace(ListView lv, String entryId, String status, int pct, boolean indet) {
        if (lv == null)
            return;
        String subTag = "dlSub:" + entryId;
        String barTag = "dlBar:" + entryId;
        for (int c = 0; c < lv.getChildCount(); c++) {
            View child = lv.getChildAt(c);
            View sub = child.findViewWithTag(subTag);
            if (sub instanceof TextView)
                ((TextView) sub).setText(status);
            View bar = child.findViewWithTag(barTag);
            if (bar instanceof SmoothBar)
                ((SmoothBar) bar).update(pct, indet);
        }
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

    private void addActiveActions(Entry e) {
        BackgroundRunner.Active bg = bgOf(e);
        if (bg != null) {
            if (!bg.committing) {
                boolean directResume = DownloadMethod.DIRECT.equals(bg.entry.method)
                        || (bg.methodBadge != null && bg.methodBadge.startsWith("Direct"));
                rows.add(new Row(e, true, "pause_bg",
                        directResume ? "Pauzeren (voortgang bewaren)" : "Pauzeren",
                        directResume
                                ? "Bewaar gedownloade data en hervat later waar je was gebleven"
                                : "Stopt nu en hervat later automatisch via TorBox",
                        "download", 0xffd97706));
            }
            rows.add(new Row(e, true, "stop_bg", "Download stoppen",
                    "Breekt de huidige download af (volgende in wachtrij start automatisch)", "info", SEA));
            int qn = DownloadQueue.pendingCount(m, bg.entry.id);
            if (qn > 0) {
                rows.add(new Row(e, true, "clear_queue", "Wachtrij legen   ·   " + qn,
                        "Verwijdert alle wachtende spellen uit de wachtrij", "info", 0xffd97706));
            }
        } else {
            Main.Job j = m.job;
            Transfer.Task t = Transfer.current;
            if (t != null) {
                rows.add(new Row(e, true, "stop_transfer", "Download stoppen",
                        "Breekt de huidige overdracht veilig af", "info", SEA));
            } else if (j != null) {
                if (j.ready != null && !j.running) {
                    rows.add(new Row(e, true, "resume_job",
                            j.retry ? "Opnieuw opslaan" : j.pinned() ? "Opslaan" : "Bestand kiezen",
                            "Ga verder met opslaan op dit apparaat", "download", OK));
                } else if (!j.running && j.ref != null) {
                    rows.add(new Row(e, true, "poll_job", "Status vernieuwen",
                            "Controleer voortgang bij TorBox", "search", 0xff2563eb));
                }
                rows.add(new Row(e, true, "stop_job", "Lokale taak stoppen",
                        "Stopt de taak in DuoShop (online TorBox blijft staan)", "info", SEA));
            }
        }
        rows.add(new Row(e, true, "change_folder", "ROM-map wijzigen",
                "Huidige map: " + Systems.path(m.prefs, e.system), "folder", 0xffd97706));
        if (e.resolved != null && e.resolved.available()) {
            rows.add(new Row(e, true, "open_game", "Spelpagina openen",
                    "Bekijk spelinfo, screenshots en uitgaven", "screen", 0xff3b4a66));
        }
    }

    private void addQueuedActions(Entry e) {
        if (e.paused) {
            rows.add(new Row(e, true, "resume_paused", "Hervatten",
                    e.pausedBytes > 0
                            ? "Gaat direct verder vanaf " + Main.size(e.pausedBytes).replaceFirst("^[\\s·]+", "")
                            : "Zet dit spel weer bovenaan en hervat de download",
                    "download", OK));
        } else if (e.queuePos >= 2) {
            rows.add(new Row(e, true, "prioritize_queued", "Nu als volgende (prioriteit)",
                    "Verplaatst dit spel naar plek #1 in de wachtrij", "download", 0xff2563eb));
        }
        rows.add(new Row(e, true, "remove_queued",
                e.paused ? "Gepauzeerde download verwijderen" : "Uit wachtrij verwijderen",
                e.paused ? "Verwijdert dit spel en eventuele tijdelijke data" : "Annuleert deze wachtrij-opdracht",
                "info", SEA));
        rows.add(new Row(e, true, "change_folder", "ROM-map wijzigen",
                "Huidige map: " + Systems.path(m.prefs, e.system), "folder", 0xffd97706));
        if (e.resolved != null) {
            rows.add(new Row(e, true, "open_game", "Spel bekijken in winkel",
                    Systems.label(e.system), "screen", 0xff2563eb));
        }
    }

    private void addHistoryActions(Entry e) {
        if (e.resolved != null) {
            rows.add(new Row(e, true, "open_game", "Spel bekijken in winkel",
                    Systems.label(e.system) + (e.file.isEmpty() ? "" : "  ·  " + e.file), "screen", 0xff2563eb));
        }
        rows.add(new Row(e, true, "change_folder", "ROM-map & ZIP-opties",
                Systems.path(m.prefs, e.system) + "  ·  "
                        + (Systems.keep(m.prefs, e.system) ? "ZIP bewaren" : "ZIP uitpakken"),
                "folder", 0xffd97706));
        rows.add(new Row(e, true, "remove_history", "Uit lijst verwijderen",
                "Verwijdert deze regel — je ROM-bestand blijft veilig staan", "info", SEA));
    }

    private void refreshViews() {
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).refreshList();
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
                return rows.get(i);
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
                return buildRowView(parent.getContext(), i, false, false);
            }
        };
        AlertDialog.Builder b = m.dialog(TITLE)
                .setAdapter(adapter, (d, i) -> {});
        AlertDialog d = m.show(b, false);
        dialog = d;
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
        if ("manual".equals(r.actionId)) {
            m.playSfx(SoundEngine.OPEN);
            m.manual();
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
            return;
        }
        Entry e = r.entry;
        if (e == null)
            return;
        m.playSfx(SoundEngine.SELECT);
        switch (r.actionId) {
            case "pause_bg":
                if (BackgroundRunner.pauseActive(m)) {
                    expandedId = null;
                    rebuildRows();
                    syncSelection(0);
                } else {
                    m.toast("Kan nu niet pauzeren tijdens het opslaan.");
                }
                break;
            case "resume_paused":
                BackgroundRunner.resumePaused(m, e.key);
                expandedId = null;
                rebuildRows();
                syncSelection(0);
                break;
            case "prioritize_queued":
                if (DownloadQueue.moveToFront(m, e.key))
                    m.toast("Staat nu als volgende in de wachtrij ✓");
                expandedId = null;
                rebuildRows();
                syncSelection(0);
                break;
            case "stop_bg":
                BackgroundRunner.stopActive(m, false);
                expandedId = null;
                m.toast("Download gestopt.");
                rebuildRows();
                syncSelection(Math.min(i, Math.max(0, rows.size() - 1)));
                break;
            case "clear_queue":
                BackgroundRunner.Active activeBg = BackgroundRunner.active;
                DownloadQueue.clearExcept(m, activeBg != null ? activeBg.entry.id : null);
                expandedId = null;
                m.toast("Wachtrij geleegd ✓");
                rebuildRows();
                syncSelection(Math.min(i, Math.max(0, rows.size() - 1)));
                break;
            case "stop_transfer":
                Transfer.Task curTask = Transfer.current;
                if (curTask != null) {
                    curTask.cancel();
                    m.toast("Download gestopt.");
                    rebuildRows();
                    syncSelection(Math.min(i, Math.max(0, rows.size() - 1)));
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
                if (e.active) {
                    m.afterFolder = () -> open(m);
                    m.folder(e.system);
                } else {
                    m.platforms.details(e.system);
                }
                break;
            case "open_game":
                if (e.resolved != null) {
                    Game target = e.resolved;
                    if (target.blue != null && (target.blue.identity == null || target.blue.identity.isEmpty())) {
                        Game clean = new Game(target.title, target.system, target.source);
                        clean.file = target.file;
                        clean.bytes = target.bytes;
                        clean.picture = target.picture;
                        target = clean;
                    } else if (target.blue != null && target.blue.details != null
                            && target.blue.details.developer.isEmpty()
                            && target.blue.details.files.isEmpty()
                            && target.blue.details.screenshots.isEmpty()) {
                        Game fresh = new Game(target.title, target.system, target.source);
                        fresh.file = target.file;
                        fresh.bytes = target.bytes;
                        fresh.picture = target.picture;
                        fresh.blue = new BlueRoms.Offer(target.title, target.system,
                                target.blue.download, target.blue.identity, target.picture,
                                target.blue.date, target.blue.score, target.bytes);
                        target = fresh;
                    }
                    new Store(m, Store.singleGroup(target)).open();
                }
                break;
            case "remove_queued": {
                BackgroundRunner.Active curBg = BackgroundRunner.active;
                if (curBg != null && e.key.equals(curBg.entry.key)) {
                    BackgroundRunner.stopActive(m, false);
                    m.toast("Download gestopt.");
                } else if (DownloadQueue.remove(m, e.key)) {
                    m.status();
                    m.toast("Uit wachtrij verwijderd");
                } else {
                    curBg = BackgroundRunner.active;
                    if (curBg != null && e.key.equals(curBg.entry.key)) {
                        BackgroundRunner.stopActive(m, false);
                        m.toast("Download gestopt.");
                    }
                }
                expandedId = null;
                rebuildRows();
                syncSelection(Math.min(i, Math.max(0, rows.size() - 1)));
                break;
            }
            case "remove_history":
                removeHistoryEntry(e);
                expandedId = null;
                rebuildRows();
                syncSelection(Math.min(i, Math.max(0, rows.size() - 1)));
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

    /** Updates a visible Download row's focus border in-place WITHOUT rebuilding or jumping ListView! */
    void applyHighlight(View v, int i, boolean hot) {
        if (v == null || i < 0 || i >= rows.size())
            return;
        Row r = rows.get(i);
        float density = v.getResources().getDisplayMetrics().density;
        if (r.child) {
            View card = v instanceof ViewGroup && ((ViewGroup) v).getChildCount() > 0
                    ? ((ViewGroup) v).getChildAt(0) : v;
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(11 * density);
            bg.setColor(hot ? (night ? 0xff2b161c : 0xfffff1f2) : (night ? 0xff111726 : 0xfffaf8f3));
            bg.setStroke(Math.round((hot ? 2f : 1f) * density), hot ? tint : border);
            card.setBackground(bg);
            View tv = card.findViewWithTag("dlTitle");
            if (tv instanceof TextView && r.tintColor == SEA)
                ((TextView) tv).setTextColor(night ? (hot ? 0xffffe4e6 : 0xffff808a) : 0xffc81020);
            View arrow = card.findViewWithTag("dlArrow");
            if (arrow instanceof TextView)
                ((TextView) arrow).setTextColor(hot ? tint : soft);
            return;
        }
        boolean expanded = r.entry != null && r.entry.id.equals(expandedId);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(13 * density);
        bg.setColor(hot ? (night ? 0xff2b161c : 0xfffff1f2)
                : expanded ? (night ? 0xff192236 : 0xfffffbf5) : surface);
        bg.setStroke(Math.round((hot ? 2f : expanded ? 1.5f : 1f) * density),
                hot ? tint : expanded ? (r.entry.active ? SEA : GOLD) : border);
        v.setBackground(bg);
        View chev = v.findViewWithTag("dlArrow");
        if (chev instanceof TextView)
            ((TextView) chev).setTextColor(hot || expanded ? tint : soft);
    }

    /** Custom sleek accordion row rendered identically in both SoloPage and Remote (Duo bottom). */
    View buildRowView(Context ctx, int i, boolean hot, boolean onCompanion) {
        Row r = i >= 0 && i < rows.size() ? rows.get(i) : null;
        float density = ctx.getResources().getDisplayMetrics().density;
        int dp2 = Math.round(2 * density), dp4 = Math.round(4 * density), dp6 = Math.round(6 * density),
            dp8 = Math.round(8 * density), dp10 = Math.round(10 * density), dp12 = Math.round(12 * density);
        if (r == null)
            return new View(ctx);

        if (r.child) {
            // Indented compact accordion child action row — fits cleanly on Duo without clipping or scroll!
            LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setGravity(Gravity.CENTER_VERTICAL);
            wrap.setPadding(Math.round((onCompanion ? 14 : 20) * density),
                    onCompanion ? dp2 : dp4, 0, onCompanion ? dp2 : dp4);

            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setMinimumHeight(Math.round((onCompanion ? 38 : 46) * density));
            card.setPadding(dp10, onCompanion ? dp4 : dp8, dp10, onCompanion ? dp4 : dp8);

            if (onCompanion) {
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(11 * density);
                bg.setColor(hot ? (night ? 0xff2b161c : 0xfffff1f2) : (night ? 0xff111726 : 0xfffaf8f3));
                bg.setStroke(Math.round((hot ? 2f : 1f) * density), hot ? tint : border);
                card.setBackground(bg);
            } else {
                android.graphics.drawable.StateListDrawable stBg = new android.graphics.drawable.StateListDrawable();
                GradientDrawable sel = new GradientDrawable();
                sel.setCornerRadius(11 * density);
                sel.setColor(night ? 0xff2b161c : 0xfffde8ea);
                sel.setStroke(Math.round(2f * density), SEA);
                GradientDrawable norm = new GradientDrawable();
                norm.setCornerRadius(11 * density);
                norm.setColor(night ? 0xff111726 : 0xfffaf8f3);
                norm.setStroke(Math.round(1f * density), border);
                stBg.addState(new int[] {android.R.attr.state_selected}, sel);
                stBg.addState(new int[] {android.R.attr.state_pressed}, sel);
                stBg.addState(new int[0], norm);
                card.setBackground(stBg);
            }

            // Colored accent rail bar on left
            View rail = new View(ctx);
            GradientDrawable railBg = new GradientDrawable();
            railBg.setColor(r.tintColor);
            railBg.setCornerRadius(3 * density);
            rail.setBackground(railBg);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    Math.round(3.5f * density), Math.round((onCompanion ? 20 : 26) * density));
            rlp.rightMargin = dp8;
            card.addView(rail, rlp);

            View iconV = new View(ctx) {
                protected void onDraw(Canvas c) {
                    int iconTint = r.tintColor == SEA && night ? 0xffff7b89 : r.tintColor;
                    icon(c, r.glyph, getWidth() / 2f, getHeight() / 2f,
                            Math.min(getWidth(), getHeight()) * .78f, iconTint);
                }
            };
            int ic = Math.round((onCompanion ? 18 : 22) * density);
            card.addView(iconV, ic, ic);

            LinearLayout copy = new LinearLayout(ctx);
            copy.setOrientation(LinearLayout.VERTICAL);
            copy.setPadding(dp8, 0, dp4, 0);
            TextView title = new TextView(ctx);
            title.setTag("dlTitle");
            title.setTypeface(black);
            title.setText(r.label);
            title.setTextSize(onCompanion ? 13f : 14f);
            // High-contrast readable destructive red on dark OLED & light cream!
            int labelCol = r.tintColor == SEA
                    ? (night ? (hot ? 0xffffe4e6 : 0xffff808a) : 0xffc81020)
                    : ink;
            title.setTextColor(labelCol);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setIncludeFontPadding(false);
            copy.addView(title, -1, -2);
            if (r.subtitle != null && !r.subtitle.isEmpty()) {
                TextView sub = new TextView(ctx);
                sub.setTypeface(body);
                sub.setText(r.subtitle);
                sub.setTextSize(onCompanion ? 10.5f : 11.5f);
                sub.setTextColor(soft);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                sub.setIncludeFontPadding(false);
                copy.addView(sub, -1, -2);
            }
            card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));

            TextView arrow = new TextView(ctx);
            arrow.setTag("dlArrow");
            arrow.setTypeface(black);
            arrow.setText("›");
            arrow.setTextSize(17);
            arrow.setTextColor(hot ? tint : soft);
            card.addView(arrow, -2, -2);

            wrap.addView(card, new LinearLayout.LayoutParams(-1, -2));
            return wrap;
        }

        // Parent download card (Hero Active Card vs Substantial Queued/History Card)
        final Entry entry = r.entry;
        boolean isHero = entry != null && entry.active;
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setSoundEffectsEnabled(false);
        int minH = isHero
                ? (onCompanion ? 108 : 124)
                : (entry != null ? (onCompanion ? 64 : 74) : (onCompanion ? 54 : 60));
        card.setMinimumHeight(Math.round(minH * density));
        int hPad = Math.round((isHero ? 14 : 12) * density);
        int vPad = Math.round((isHero ? 12 : (onCompanion ? 9 : 11)) * density);
        card.setPadding(hPad, vPad, hPad, vPad);
        boolean expanded = entry != null && entry.id.equals(expandedId);
        float rad = (isHero ? 16 : 14) * density;
        if (onCompanion) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(rad);
            bg.setColor(hot ? (night ? 0xff2b161c : 0xfffff1f2)
                    : expanded ? (night ? 0xff192236 : 0xfffffbf5) : surface);
            bg.setStroke(Math.round((hot ? 2.2f : expanded ? 1.6f : 1f) * density),
                    hot ? tint : expanded ? (isHero ? SEA : GOLD) : border);
            card.setBackground(bg);
        } else {
            android.graphics.drawable.StateListDrawable stBg = new android.graphics.drawable.StateListDrawable();
            GradientDrawable sel = new GradientDrawable();
            sel.setCornerRadius(rad);
            sel.setColor(night ? 0xff2b161c : 0xfffde8ea);
            sel.setStroke(Math.round(2.2f * density), SEA);
            GradientDrawable norm = new GradientDrawable();
            norm.setCornerRadius(rad);
            norm.setColor(expanded ? (night ? 0xff192236 : 0xfffffbf5) : surface);
            norm.setStroke(Math.round((expanded ? 1.6f : 1f) * density),
                    expanded ? (isHero ? SEA : GOLD) : border);
            stBg.addState(new int[] {android.R.attr.state_selected}, sel);
            stBg.addState(new int[] {android.R.attr.state_pressed}, sel);
            stBg.addState(new int[0], norm);
            card.setBackground(stBg);
        }

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        // Cover art or retro console icon (large commanding artwork for Hero & substantial thumbnails for list!)
        View thumb = new View(ctx) {
            protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                if (entry != null && entry.resolved != null) {
                    Bitmap b = Media.get(entry.resolved);
                    if (b != null) {
                        RectF dst = new RectF(0, 0, w, h);
                        Path clip = new Path();
                        clip.addRoundRect(dst, w * .18f, w * .18f, Path.Direction.CW);
                        c.save();
                        c.clipPath(clip);
                        drawArt(c, b, Media.ambient(entry.resolved), entry.system, dst, .04f,
                                Media.alpha(entry.resolved), false, false);
                        c.restore();
                        stroke(c, dst, w * .18f, 1.2f, night ? 0x33ffffff : border);
                        return;
                    }
                }
                if (r.glyph.startsWith("sys:") && ConsoleIcons.get(r.glyph.substring(4)) != null) {
                    int col = systemColor(r.glyph.substring(4));
                    RectF box = new RectF(1, 1, w - 1, h - 1);
                    c.drawRoundRect(box, w * .24f, w * .24f,
                            fill(night ? mix(0xff1e273c, col, .22f) : mix(WHITE, col, .10f)));
                    stroke(c, box, w * .24f, Math.max(1.2f, w * .04f), mix(col, WHITE, .25f));
                    ConsoleIcons.draw(c, r.glyph.substring(4), w / 2f, h / 2f, w * .74f);
                } else {
                    int col = r.tintColor;
                    c.drawRoundRect(0, 0, w, h, w * .26f, w * .26f, fill(col));
                    icon(c, r.glyph, w / 2f, h / 2f, w * .56f, WHITE);
                }
            }
        };
        int thumbS = Math.round((isHero ? (onCompanion ? 58 : 66) : (entry != null ? (onCompanion ? 44 : 50) : 36)) * density);
        top.addView(thumb, thumbS, thumbS);

        LinearLayout copy = new LinearLayout(ctx);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(dp12, 0, dp8, 0);

        LinearLayout titleRow = new LinearLayout(ctx);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(ctx);
        title.setTypeface(black);
        title.setText(r.label);
        title.setTextSize(isHero ? (onCompanion ? 16.5f : 17.5f) : (onCompanion ? 14.5f : 15.5f));
        title.setTextColor(ink);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setIncludeFontPadding(false);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (entry != null && !entry.methodBadge.isEmpty()) {
            TextView mBadge = new TextView(ctx);
            mBadge.setTypeface(black);
            mBadge.setText(entry.methodBadge);
            mBadge.setTextSize(9.5f);
            boolean direct = entry.methodBadge.startsWith("Direct");
            mBadge.setTextColor(WHITE);
            GradientDrawable mbg = new GradientDrawable();
            mbg.setColor(direct ? 0xff0d9488 : 0xff6d5bd0);
            mbg.setCornerRadius(6 * density);
            mBadge.setBackground(mbg);
            mBadge.setPadding(dp6, dp2, dp6, dp2);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, -2);
            mlp.leftMargin = dp6;
            titleRow.addView(mBadge, mlp);
        }
        if (entry != null && !entry.system.isEmpty()) {
            TextView sysBadge = new TextView(ctx);
            sysBadge.setTypeface(black);
            sysBadge.setText(shortCode(entry.system));
            sysBadge.setTextSize(9.5f);
            sysBadge.setTextColor(WHITE);
            GradientDrawable sbg = new GradientDrawable();
            sbg.setColor(systemColor(entry.system));
            sbg.setCornerRadius(6 * density);
            sysBadge.setBackground(sbg);
            sysBadge.setPadding(dp6, dp2, dp6, dp2);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-2, -2);
            slp.leftMargin = dp6;
            titleRow.addView(sysBadge, slp);
        }
        copy.addView(titleRow, -1, -2);

        TextView sub = new TextView(ctx);
        if (isHero)
            sub.setTag("dlSub:" + entry.id);
        sub.setTypeface(isHero ? bold : body);
        sub.setText(r.subtitle);
        sub.setTextSize(isHero ? (onCompanion ? 12.5f : 13.5f) : (onCompanion ? 11.5f : 12.5f));
        sub.setTextColor(isHero ? tint : (entry != null && entry.queued ? (night ? 0xfffcd34d : 0xff92400e) : soft));
        if (entry == null)
            sub.setMaxLines(2);
        else
            sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setIncludeFontPadding(false);
        sub.setPadding(0, dp4, 0, 0);
        copy.addView(sub, -1, -2);
        if (isHero) {
            BackgroundRunner.Active bgHero = BackgroundRunner.active;
            int qn = DownloadQueue.pendingCount(m, bgHero != null ? bgHero.entry.id : null);
            TextView cue = new TextView(ctx);
            cue.setTypeface(body);
            cue.setText((expanded ? "Tik / A om opties in te klappen" : "Tik / A voor opties (stoppen, ROM-map)")
                    + (qn > 0 ? "  ·  +" + qn + " in wachtrij" : ""));
            cue.setTextSize(10.5f);
            cue.setTextColor(soft);
            cue.setSingleLine(true);
            cue.setEllipsize(TextUtils.TruncateAt.END);
            cue.setPadding(0, dp2, 0, 0);
            copy.addView(cue, -1, -2);
        }
        top.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));

        // Right expand/collapse indicator
        TextView chevron = new TextView(ctx);
        chevron.setTag("dlArrow");
        chevron.setTypeface(black);
        chevron.setText(entry != null ? (expanded ? "▴" : "▾") : "›");
        chevron.setTextSize(entry != null ? 19 : 21);
        chevron.setTextColor(hot || expanded ? tint : soft);
        chevron.setGravity(Gravity.CENTER);
        top.addView(chevron, Math.round(26 * density), Math.round(26 * density));

        card.addView(top, -1, -2);

        // Plump 10dp silky 60fps wall-clock progress bar underneath Hero active download card!
        if (isHero) {
            SmoothBar bar = new SmoothBar(ctx);
            bar.setTag("dlBar:" + entry.id);
            bar.update(activeProgressPct(entry), activeIndeterminate(entry));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, Math.round(10 * density));
            plp.topMargin = dp10;
            card.addView(bar, plp);
        }
        Motion.noFocusHighlight(card);
        return card;
    }

    /** Renders the big top-screen Download Showcase on Retroid Pocket Duo (`ContextCard`). */
    void drawTopCard(Canvas c, float w, float h, int rowIdx) {
        drawTopCard(c, w, h, rowIdx, null);
    }

    void drawTopCard(Canvas c, float w, float h, int rowIdx, Showcase.HitMap hits) {
        Entry e = selectedEntry(rowIdx);
        Game g = e != null ? e.resolved : null;
        Showcase.backdrop(c, g, w, h, false);
        Showcase.drawTopBar(c, m, w, "Downloads", null, hits);

        if (e == null) {
            float cx = w * .5f, cy = h * .50f;
            c.drawCircle(cx, cy - 34, 34, fill(surface));
            stroke(c, new RectF(cx - 34, cy - 68, cx + 34, cy), 34, 1.5f, border);
            icon(c, "download", cx, cy - 34, 34, tint);
            text(c, "Downloads", cx, cy + 20, 26, w * .7f, ink, display, true);
            text(c, "Kies een spel in de winkel om te downloaden.",
                    cx, cy + 50, 14.5f, w * .74f, soft, body, true);
            return;
        }

        // Right half: BIG Game Cover Art (auto-fetched & showcased on ambient bokeh stage!)
        float boxW = w * .42f;
        float nx = w * .755f, ny = h * .525f;
        RectF frame = new RectF(nx - boxW / 2, h * .18f, nx + boxW / 2, h * .85f);
        if (g != null && Media.get(g) == null)
            Media.load(m, g);
        Bitmap img = g != null ? Media.get(g) : null;
        if (img != null) {
            RectF photo = fit(img, frame);
            RectF outer = new RectF(photo);
            outer.inset(-7, -7);
            shadow(c, outer, 18, 5f, night ? 0x88000000 : 0x3c1c2434);
            c.drawRoundRect(outer, 18, 18, fill(surface));
            stroke(c, outer, 18, 1.4f, night ? 0x38ffffff : border);
            c.save();
            Path clip = new Path();
            clip.addRoundRect(photo, 11, 11, Path.Direction.CW);
            c.clipPath(clip);
            c.drawBitmap(img, null, photo, bitmapPaint);
            c.restore();
        } else {
            shadow(c, frame, 20, 4f, night ? 0x60000000 : 0x261c2434);
            c.drawRoundRect(frame, 20, 20, fill(surface));
            stroke(c, frame, 20, 1.4f, border);
            if (!ConsoleIcons.draw(c, e.system, nx, ny - 14, Math.min(boxW * .52f, h * .38f)))
                cartridge(c, e.system, nx, ny - 14, Math.min(boxW * .44f, h * .34f));
            text(c, Systems.label(e.system), nx, ny + h * .22f, 13.5f, boxW - 22, soft, bold, true);
        }

        // Left half: Big Title + Game Metadata Pills + Progress & Specs
        BackgroundRunner.Active bgAct = bgOf(e);
        Transfer.Task curTask = Transfer.current;
        float leftX = w * .048f, colW = w * .46f, y = h * .185f;
        float maxChipR = leftX + colW;
        int sysCol = systemColor(e.system);
        float bw = Showcase.drawChip(c, Systems.label(e.system), leftX, y, 23,
                Math.max(48f, maxChipR - leftX), sysCol, 0, WHITE, black, false);
        boolean waitingWifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
        String badge = e.active
                ? (bgAct != null ? "● " + bgAct.methodBadge
                        : curTask != null ? "● Downloaden" : "● Actieve taak")
                : e.paused ? "⏸ Gepauzeerd"
                : e.queued ? (waitingWifi ? "Wacht op Wi-Fi" : "⏳ Wachtrij #" + e.queuePos)
                : "✓ Opgeslagen";
        int badgeBg = e.active ? (night ? 0xff3b1820 : 0xfffde8ea)
                : e.paused ? (night ? 0xff162646 : 0xffdbeafe)
                : e.queued ? (night ? 0xff3a2c12 : 0xfffef3c7) : (night ? 0xff132a22 : 0xffe6f7f0);
        int badgeFg = e.active ? SEA
                : e.paused ? (night ? 0xff93c5fd : 0xff1d4ed8)
                : e.queued ? (night ? 0xfffcd34d : 0xff92400e) : OK;
        float xCur = leftX + bw + 7;
        if (xCur + 56f <= maxChipR) {
            xCur += Showcase.drawChip(c, badge, xCur, y, 23, maxChipR - xCur,
                    badgeBg, 0, badgeFg, black, false) + 7;
        }
        String srcPill = (e.active && bgAct != null && !bgAct.sourceUsed.isEmpty())
                ? bgAct.sourceUsed
                : (g != null && g.source != null && !g.source.isEmpty() && !"Downloads".equals(g.source) ? g.source : "");
        if (!srcPill.isEmpty() && xCur + 52f <= maxChipR) {
            Showcase.drawChip(c, srcPill, xCur, y, 23, maxChipR - xCur,
                    night ? 0xff1b2438 : button, border, soft, bold, false);
        }
        y += 20;

        // Title
        android.text.TextPaint tp = new android.text.TextPaint(1);
        tp.setTypeface(display);
        tp.setColor(ink);
        tp.setTextSize(24);
        android.text.StaticLayout tl = android.text.StaticLayout.Builder
                .obtain(e.title, 0, e.title.length(), tp, Math.max(1, (int) colW))
                .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
        c.save();
        c.translate(leftX, y);
        tl.draw(c);
        c.restore();
        y += tl.getHeight() + 8;

        // Game info line (rating ★, genre, year & format) right under the title!
        String score = g != null && g.blue != null ? formatBadgeScore(g.blue.score) : "";
        String meta = "";
        if (g != null) {
            StringBuilder mb = new StringBuilder();
            if (g.blue != null && g.blue.details != null && !g.blue.details.genre.isEmpty())
                mb.append(g.blue.details.genre);
            else if (g.hexrom != null && !g.hexrom.genre.isEmpty())
                mb.append(g.hexrom.genre);
            else if (g.ps2chd != null && !g.ps2chd.genreSlug.isEmpty())
                mb.append(Character.toUpperCase(g.ps2chd.genreSlug.charAt(0)))
                        .append(g.ps2chd.genreSlug.substring(1));
            String dt = g.blue != null && !g.blue.date.isEmpty() ? BlueRoms.formatDate(g.blue.date) : "";
            if (!dt.isEmpty()) {
                if (mb.length() > 0) mb.append("  ·  ");
                mb.append(dt);
            }
            if (mb.length() == 0 && g.description != null && !g.description.isEmpty())
                mb.append(Showcase.cleanSummary(g, g.description));
            meta = mb.toString();
        }
        if (!score.isEmpty() || !meta.isEmpty()) {
            float mx = leftX;
            if (!score.isEmpty()) {
                mx += Showcase.drawChip(c, score, mx, y + 9, 20,
                        night ? 0xff3a2c12 : 0xfffef3c7, night ? 0xffb45309 : GOLD,
                        night ? 0xfffcd34d : 0xff92400e, pixel, true) + 8;
            }
            if (!meta.isEmpty())
                text(c, meta, mx, y + 9, 11.8f, Math.max(40f, leftX + colW - mx), soft, bold, false);
            y += 24;
        } else {
            y += 6;
        }

        // Progress Card (for active) OR Saved Summary Card (for history)
        RectF infoCard = new RectF(leftX, y, leftX + colW, h * .89f);
        c.drawRoundRect(infoCard, 16, 16, fill(surface));
        stroke(c, infoCard, 16, 1.2f, border);
        float ix = infoCard.left + 14, iw = infoCard.width() - 28, iy = infoCard.top + 17;

        if (e.active) {
            int pct = activeProgressPct(e);
            boolean indet = activeIndeterminate(e);
            String stateText = activeStatusLine(e);
            text(c, stateText, ix, iy, 13.5f, iw, SEA, black, false);
            iy += 17;
            // Silky track + wall-clock smooth progress bar
            pill(c, ix, iy, iw, 8.5f, 4.25f, button);
            if (indet) {
                float cycle = Motion.enabled() ? ((SystemClock.uptimeMillis() % 1350L) / 1350f) : 0.35f;
                float eased = (float) (0.5 - 0.5 * Math.cos(cycle * Math.PI));
                float segW = iw * 0.34f;
                float sx = ix - segW + eased * (iw + segW);
                c.save();
                Path clip = new Path();
                clip.addRoundRect(ix, iy, ix + iw, iy + 8.5f, 4.25f, 4.25f, Path.Direction.CW);
                c.clipPath(clip);
                Paint comet = new Paint(Paint.ANTI_ALIAS_FLAG);
                comet.setShader(new LinearGradient(sx, iy, sx + segW, iy,
                        new int[] {0x00ff3b4e, SEA, 0xffff808a, 0x00ff3b4e},
                        new float[] {0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
                c.drawRoundRect(sx, iy, sx + segW, iy + 8.5f, 4.25f, 4.25f, comet);
                c.restore();
                if (Motion.enabled())
                    m.invalidateTop(true);
            } else if (pct > 0) {
                pill(c, ix, iy, Math.max(10f, iw * pct / 100f), 8.5f, 4.25f, SEA);
            }
            iy += 22;
        }
        List<String[]> specs = new ArrayList<>();
        specs.add(new String[] {"Bestand", e.file.isEmpty() ? "—" : e.file});
        specs.add(new String[] {"Grootte", e.size > 0 ? Main.size(e.size).replaceFirst("^[\\s·]+", "") : "Onbekend"});
        specs.add(new String[] {"Doelmap", e.path.isEmpty() ? Systems.path(m.prefs, e.system) : e.path});
        if (e.active && bgAct != null && bgAct.seeds >= 0) {
            String swarm = bgAct.seeds + (bgAct.seeds == 1 ? " seeder" : " seeders")
                    + (bgAct.peers >= 0 ? "  ·  " + bgAct.peers + (bgAct.peers == 1 ? " peer" : " peers") : "");
            if (bgAct.cloudSpeed > 0)
                swarm += "  ·  " + Transfer.Task.formatSpeed(bgAct.cloudSpeed);
            specs.add(new String[] {"Swarm", swarm});
        } else if (e.active && m.job != null && m.job.seeds >= 0 && curTask == null) {
            String swarm = m.job.seeds + (m.job.seeds == 1 ? " seeder" : " seeders")
                    + (m.job.peers >= 0 ? "  ·  " + m.job.peers + (m.job.peers == 1 ? " peer" : " peers") : "");
            if (m.job.torboxSpeed > 0)
                swarm += "  ·  " + Transfer.Task.formatSpeed(m.job.torboxSpeed);
            specs.add(new String[] {"TorBox", swarm});
        }
        if (e.active && m.links.slots != null && curTask == null && bgAct == null) {
            specs.add(new String[] {"Slots", m.links.slots.free() + " van " + m.links.slots.total + " vrij"});
        } else if (!e.methodBadge.isEmpty()) {
            specs.add(new String[] {"Methode", e.methodBadge + " · "
                    + (Systems.keep(m.prefs, e.system) ? "archief bewaren" : "auto-uitpakken")});
        } else {
            specs.add(new String[] {"Archief", Systems.keep(m.prefs, e.system)
                    ? "ZIP/7Z bewaren" : "ZIP/7Z automatisch uitpakken"});
        }
        float rowGap = Math.max(15.5f, Math.min(20f, (infoCard.bottom - 10f - iy) / Math.max(1, specs.size())));
        for (String[] sp : specs) {
            if (iy > infoCard.bottom - 9)
                break;
            text(c, sp[0], ix, iy, 11.0f, 70, soft, bold, false);
            text(c, sp[1], ix + 74, iy, 11.6f, iw - 74, ink, black, false);
            iy += rowGap;
        }
    }
}
