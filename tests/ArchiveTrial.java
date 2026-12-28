package nl.duodeck;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.InternetArchive.*;

/** Opt-in measurements on an isolated emulator. Live mode requests only Archive item metadata. */
final class ArchiveTrial {
    private final Checks t;
    ArchiveTrial(Checks tests) {
        t = tests;
    }
    void run(Context c, String mode) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        if (!Build.MODEL.contains("SDK") || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId"))
            throw new AssertionError("isolated emulator without linked accounts required");
        if ("live".equals(mode) || "cold".equals(mode)) {
            live(c, "cold".equals(mode));
            return;
        }
        boolean setup = "setup".equals(mode);
        Set<String> allowed = new HashSet<>(ArchiveChecks.SYSTEMS);
        SharedPreferences.Editor start = p.edit(), restore = p.edit();
        for (String code : Systems.all)
            bool(p, start, restore, "hide." + code, !setup && !allowed.contains(code));
        for (RomSources.Spec spec : RomSources.SPECS)
            bool(p, start, restore, "on." + RomSources.id(spec.type), setup && TYPE.equals(spec.type));
        for (String key : Arrays.asList("query", "filter"))
            restore.putString(key, p.getString(key, null));
        for (String key : Arrays.asList("introDone", "followRoot", "catalogues"))
            bool(p, start, restore, key, key.equals("introDone"));
        start.putString("query", "").putString("filter", setup ? "GBA" : "32X").commit();
        if (setup) {
            t.ok(p.getBoolean("on." + ID, false), "isolated demonstration shelf prepared");
            return;
        }
        Main m = null;
        try {
            m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Main activity = m;
            t.awaitUi(() -> activity.started && activity.current == null && activity.pending == 0, "test shelf");
            if ("ui".equals(mode))
                ui(m);
            else if ("stress".equals(mode))
                stress(m);
            else
                throw new AssertionError("unknown Archive test");
        } finally {
            if (m != null)
                t.runOnMainSync(m::finish);
            t.waitForIdleSync();
            restore.commit();
            trimCache();
        }
    }
    private static void bool(SharedPreferences p, SharedPreferences.Editor start, SharedPreferences.Editor restore,
            String key, boolean value) {
        if (p.contains(key))
            restore.putBoolean(key, p.getBoolean(key, false));
        else
            restore.remove(key);
        start.putBoolean(key, value);
    }
    private static long now() {
        return SystemClock.elapsedRealtime();
    }
    private void live(Context c, boolean cold) throws Exception {
        ArchiveCache.init(c.getCacheDir());
        if (cold)
            ArchiveCache.trim(true);
        trimCache();
        List<String> all = ArchiveShelf.systems(Systems.all);
        Net net = new Net(Net.HTTPS);
        SearchIndex db = SearchIndex.of(c);
        SharedPreferences sp = Transfer.prefs(c);
        boolean previous = sp.getBoolean("on." + ID, true);
        sp.edit().putBoolean("on." + ID, true).commit();
        net.index = db;
        if (cold)
            db.forget(TYPE);
        long opened = now();
        db.warm();
        line("START databaseMs=" + (now() - opened) + " cachedItems=" + db.archive.stamps().size());
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            for (String term : Arrays.asList("layton", "super", "layton")) {
                long start = now();
                long[] preview = {-1};
                int[] batches = {0};
                long[] label = {-1};
                SourcePage first = SourcePage.read(net, TYPE, term, all, SourcePage.FIRST, workers, new ArchiveShelf.Progress() {
                    public void local(List<Game> labels) {
                        if (labels.stream().anyMatch(g -> g.available() || !g.offline))
                            throw new AssertionError("a local label must be inert");
                        if (!labels.isEmpty())
                            label[0] = now() - start;
                    }
                    public int wanted() {
                        return ArchiveShelf.PAGE;
                    }
                    public void publish(int done, int count, int hits, int n, List<Game> extra) {
                        if (hits > 0 && preview[0] < 0)
                            preview[0] = now() - start;
                        batches[0]++;
                    }
                });
                int tiles = 0, pages = 0;
                Set<String> seen = new HashSet<>();
                for (SourcePage p = first; p != null; p = p.next == null ? null
                        : SourcePage.read(net, TYPE, term, all, p.next, workers)) {
                    List<Group> groups = filter(Collections.singletonList(p.games), term, "Alles", Collections.emptySet());
                    for (Group row : groups)
                        if (!seen.add(row.first().groep()))
                            throw new AssertionError("duplicate Archive group");
                    tiles += groups.size();
                    pages++;
                }
                line("QUERY " + term + " systems=" + all.size() + " tiles=" + tiles + " pages=" + pages
                        + " loads=" + first.loadedParts + " failed=" + first.failedParts + " batches=" + batches[0]
                        + " labelMs=" + label[0] + " previewMs=" + preview[0] + " elapsedMs=" + (now() - start));
                t.ok(tiles == first.totalTitles && tiles > 0 && batches[0] > 0, "live search reaches exactly the announced result count");
            }
            int failures = 0, accepted = 0, tiles = 0, count = 0;
            long start = now();
            for (String code : all) {
                try {
                    SourcePage p = SourcePage.read(net, TYPE, "", Collections.singletonList(code), SourcePage.FIRST, workers);
                    List<Group> first = filter(Collections.singletonList(p.games), "", code, Collections.emptySet());
                    int covers = 0, rejected = 0, mismatches = 0, pages = 0, files = 0, offers = 0;
                    Set<String> ids = new HashSet<>(), links = new HashSet<>(), titles = new HashSet<>();
                    for (Game g : p.games) {
                        ids.add(g.key());
                        if (g.available())
                            offers++;
                        if (!g.picture.isEmpty()) {
                            try {
                                Media.validate(g.picture);
                                covers++;
                            } catch (Exception e) {
                                rejected++;
                            }
                        }
                    }
                    for (SourcePage page = p; page != null; page = page.next == null ? null
                            : SourcePage.read(net, TYPE, "", Collections.singletonList(code), page.next, workers)) {
                        if (++pages > Math.max(1, (p.totalTitles + ArchiveShelf.PAGE - 1) / ArchiveShelf.PAGE))
                            throw new AssertionError("continuation beyond the announced title count");
                        for (Group group : filter(Collections.singletonList(page.games), "", code, Collections.emptySet()))
                            if (!titles.add(group.first().groep()))
                                throw new AssertionError("duplicate Archive group on " + code);
                        for (Game g : page.games) {
                            files++;
                            if (!code.equals(g.system) || g.title.trim().isEmpty() || !g.available()
                                    || g.offer == null || !TYPE.equals(g.offer.type) || !Systems.fits(code, g.file)
                                    || !g.offer.downloadUrl.startsWith("https://archive.org/download/")
                                    || !links.add(g.offer.downloadUrl))
                                mismatches++;
                        }
                    }
                    line("SAMPLE " + TYPE + " " + code + " page1 rows=" + p.games.size() + " new=" + ids.size()
                            + " covers=" + covers + " rejectedCovers=" + rejected + " offers=" + offers
                            + " matches=" + p.games.size() + " wrong=" + mismatches);
                    line("LIST " + code + " titles=" + p.totalTitles + " first=" + first.size() + " rows=" + p.games.size()
                            + " covers=" + covers + " wrong=" + mismatches + " loaded=" + p.loadedParts + " failed=" + p.failedParts
                            + " files=" + files + " pages=" + pages);
                    t.ok(rejected == 0 && mismatches == 0 && first.size() == Math.min(p.totalTitles, ArchiveShelf.PAGE)
                            && (p.next != null) == (p.totalTitles > first.size()) && titles.size() == p.totalTitles
                            && !ids.isEmpty() && offers == p.games.size(), "all live pages for " + code);
                    tiles += p.totalTitles;
                    accepted += p.loadedParts;
                    failures += p.failedParts;
                    count++;
                } catch (Exception e) {
                    failures += ArchiveSets.SYSTEMS.get(code).size();
                    line("UNAVAILABLE " + code + " " + e.getClass().getSimpleName());
                }
            }
            line("ARCHIVE systems=" + count + " titles=" + tiles + " bindings=" + accepted + " failed=" + failures
                    + " elapsedMs=" + (now() - start));
            t.ok(accepted > 0 && count == all.size() && failures == 0, "all live Archive metadata lists readable");
        } finally {
            sp.edit().putBoolean("on." + ID, previous).commit();
            workers.shutdownNow();
            trimCache();
        }
    }
    private void line(String text) {
        t.log.append('\n').append(text);
    }

    private ArchiveChecks.Lists start(Main m, int titles) {
        ArchiveChecks.Lists net = new ArchiveChecks.Lists();
        String entries = ArchiveChecks.games("Orbit", titles);
        for (String code : ArchiveChecks.SYSTEMS)
            net.add(code, entries);
        t.runOnMainSync(() -> {
            m.prefs.edit().putBoolean("on." + ID, true).apply();
            m.net = new Net(net);
            m.sortMode = m.regionFilter = 0;
            m.directOnly = m.hideOwned = false;
            m.genreFilter = "";
            m.query = "";
            m.filter = "32X";
            m.followFirst = true;
            m.reload(true);
        });
        t.awaitUi(() -> m.pending == 0 && m.rows.size() == 60, "first Archive page");
        return net;
    }
    private void ui(Main m) {
        ArchiveChecks.Lists net = start(m, 183);
        t.ok(ArchiveFlow.count(m).equals("60 van 183") && m.canLoadMoreBlue(), "counter distinguishes loaded and total");
        t.awaitUi(() -> m.primary.solo.phone != null && m.primary.solo.phone.isShown()
                && m.primary.solo.phone.getChildCount() > 0, "portrait touch shelf");
        TouchShelf grid = m.primary.solo.phone;
        for (int n : new int[]{120, 180, 183}) {
            String anchor = m.rows.get(m.rows.size() - 3).first().key();
            t.runOnMainSync(() -> grid.setSelectionFromTop(m.rows.size() - 4, 0));
            t.awaitUi(() -> m.rows.size() == n && !m.blueLoadingMore, "touch preload " + n);
            t.awaitUi(() -> grid.getCount() == n && !grid.isLayoutRequested(), "new Archive page " + n);
            t.ok(m.rows.get(n == 183 ? 177 : n - 63).first().key().equals(anchor) && net.calls.size() == 1,
                    "real touch layout adds one page, keeping the previous title in place");
        }
        t.ok(!m.canLoadMoreBlue() && ArchiveFlow.count(m).equals("183 spellen"), "no phantom next page after the last partial row");
        t.runOnMainSync(() -> {
            m.query = "Orbit 10182";
            m.prefs.edit().putBoolean("catalogues", true).apply();
            m.renderScope();
        });
        t.awaitUi(() -> m.pending == 0 && m.rows.size() == 1, "late game with optional reference lists enabled");
        t.ok(m.game().available() && m.game().title.equals("Orbit 10182"), "local reference lists never suppress a late live offer");
        trimCache();
        net.delay = 160;
        net.calls.clear();
        t.runOnMainSync(() -> {
            m.prefs.edit().putBoolean("catalogues", false).apply();
            m.query = "orbit";
            m.filter = "Alles";
            m.reload(true);
        });
        t.awaitUi(() -> m.pending > 0 && m.archiveFlow != null && m.archiveFlow.more() && m.rows.size() >= 60,
                "partial live search");
        t.ok(m.banner().contains("systemen"), "search progress is available while an early match can be selected");
        t.runOnMainSync(() -> {
            m.query = "Orbit 10181";
            m.changeFilter("A800");
        });
        t.awaitUi(() -> m.pending == 0 && m.archiveFlow == null && m.rows.size() == 1, "interrupt and narrow search");
        SystemClock.sleep(480);
        t.ok(m.query.equals("Orbit 10181") && m.filter.equals("A800") && m.rows.size() == 1
                && "A800".equals(m.game().system) && m.game().title.equals("Orbit 10181"),
                "interrupted worker cannot replace the console or the search term");
        net.delay = 0;
        net.calls.clear();
        t.runOnMainSync(() -> m.changeFilter("Alles"));
        t.awaitUi(() -> m.pending == 0 && m.rows.size() == ArchiveChecks.SYSTEMS.size(), "all enabled activities");
        Set<String> seen = new HashSet<>();
        for (Group row : m.rows)
            seen.add(row.first().system);
        t.ok(seen.equals(new HashSet<>(ArchiveChecks.SYSTEMS)) && m.directPages.archiveFailed == 0,
                "Activity queries exactly the enabled systems and retains the search term on return");
        String missing = ArchiveSets.SYSTEMS.get("AtariST").get(0);
        String response = net.documents.remove(missing);
        trimCache();
        t.runOnMainSync(() -> m.reload(true));
        t.awaitUi(() -> m.pending == 0 && m.rows.size() == ArchiveChecks.SYSTEMS.size() - 1, "partial outage");
        t.ok(m.directPages.archiveFailed == 1 && m.banner().contains("deels") && m.errors.isEmpty(),
                "one failing catalogue leaves the other systems usable and exposes its own warning");
        net.documents.put(missing, response);
        t.runOnMainSync(() -> m.reload(true));
        t.awaitUi(() -> m.pending == 0 && m.directPages.archiveFailed == 0, "recovery");
        t.ok(m.rows.size() == ArchiveChecks.SYSTEMS.size(), "retry restores the missing console");
    }
    private void stress(Main m) {
        int wanted = 6001;
        ArchiveChecks.Lists net = start(m, wanted);
        long before = now(), max = 0;
        int pages = 1;
        while (m.rows.size() < wanted) {
            int n = m.rows.size();
            long start = now();
            t.runOnMainSync(m::loadMoreBlue);
            t.awaitUi(() -> m.rows.size() > n && !m.blueLoadingMore, "Archive page after " + n);
            max = Math.max(max, now() - start);
            pages++;
        }
        Set<String> ids = new HashSet<>();
        for (Group g : m.rows)
            ids.add(g.first().groep());
        line("STRESS titles=" + m.rows.size() + " requests=" + net.calls.size() + " pages=" + pages
                + " elapsedMs=" + (now() - before) + " maxWaitMs=" + max);
        t.ok(pages == 101 && ids.size() == wanted && net.calls.size() == 1 && !m.canLoadMoreBlue(),
                "over six thousand titles reachable from a single metadata read with no duplicates or skipped pages");
        List<Group> old = m.rows;
        t.runOnMainSync(m::render);
        t.ok(m.rows.size() == old.size() && old.get(4567).first().key().equals(m.rows.get(4567).first().key())
                && old.get(wanted - 1).first().key().equals(m.rows.get(wanted - 1).first().key()),
                "incremental page order equals a complete render after thousands of titles");
    }
}
