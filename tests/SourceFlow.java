package nl.duodeck;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import static nl.duodeck.RomSources.*;
import static nl.duodeck.Net.*;

/** Tests actual Activity menus, request isolation, keyboard/controller state and page rotation. */
final class SourceFlow {
    private final Checks t;
    private static final String CR = "<div class=\"thumbnail-home\"><a href=\"/roms/gba/fixture\">"
            + "<img src=\"https://www.consoleroms.com/img/roms/thumbs/fixture-thumb.jpg\" alt=\"Fixture\"></a></div>";
    private static final String PC = "<article class=\"gcard\"><a href=\"https://ps2chd.com/action/fixture\">"
            + "<span class=\"size\">1.1GB</span><h3 class=\"gt\">Fixture</h3></a></article>";
    SourceFlow(Checks t) {
        this.t = t;
    }
    private static Reply reply(int status, String text) {
        byte[] bytes = utf(text);
        return new Reply(status, null, "text/html", bytes.length, new ByteArrayInputStream(bytes));
    }

    private static String label(Main m, int i) {
        return m.current.getListView().getItemAtPosition(i).toString();
    }

    void run(Context c, boolean live) throws Exception {
        if (!Build.MODEL.contains("SDK") || new Vault(c).has(Vault.ACCOUNT))
            throw new AssertionError("isolated emulator without linked accounts required");
        SharedPreferences sp = Transfer.prefs(c);
        SharedPreferences.Editor start = sp.edit(), restore = sp.edit();
        for (Spec spec : SPECS) {
            String key = "on." + id(spec.type);
            if (sp.contains(key))
                restore.putBoolean(key, sp.getBoolean(key, true));
            else
                restore.remove(key);
            start.putBoolean(key, live || Arrays.asList(CONSOLEROMS, HEXROM, PS2CHD).contains(spec.type));
        }
        // The PS2 diagnostic is not applicable when only DS and GBA folders are visible.
        // Control this precondition for the fixture and restore the user's settings.
        if (sp.contains("followRoot"))
            restore.putBoolean("followRoot", sp.getBoolean("followRoot", false));
        else
            restore.remove("followRoot");
        start.putBoolean("followRoot", false);
        for (String key : Arrays.asList("query", "filter"))
            restore.putString(key, sp.getString(key, null));
        start.putString("query", "").putString("filter", "Alles").commit();
        Main m = null;
        try {
            m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Main activity = m;
            for (int i = 0; i < 180 && !(m.started && m.pending == 0 && !m.rows.isEmpty()); i++)
                SystemClock.sleep(250);
            t.awaitUi(() -> activity.started && activity.current == null && activity.pending == 0, "source UI ready");
            if (live)
                publicLists(m);
            else
                isolated(m);
        } finally {
            if (m != null)
                t.runOnMainSync(m::finish);
            t.waitForIdleSync();
            restore.commit();
        }
    }

    private void enter(Main m) {
        t.runOnMainSync(m::settings);
        t.awaitUi(() -> "Instellingen".equals(m.currentTitle), "settings");
        t.tapChoice(m, 0);
        t.awaitUi(() -> "Downloads & bronnen".equals(m.currentTitle), "sources");
        t.ok(label(m, 3).startsWith("Bronnen testen"), "explicit diagnostic action is visible before source switches");
        t.tapChoice(m, 3);
        t.awaitUi(() -> SourceCheck.TITLE.equals(m.currentTitle) && m.check != null, "health check");
    }

    private void isolated(Main m) throws Exception {
        t.ok(m.activeRomSourceCount() == 3, "three enabled sources in diagnostic fixture");
        SourcePages pages = new SourcePages();
        SourcePage.Cursor one = new SourcePage.Cursor(2, 0);
        pages.register(HexRom.ID, one);
        pages.register(ConsoleRoms.ID, one);
        SourcePages saved = new SourcePages(pages);
        pages.advance(HexRom.ID, one);
        t.ok(pages.current(m) != null && pages.current(m).id.equals(ConsoleRoms.ID)
                        && saved.current(m).id.equals(HexRom.ID) && pages.cursor(HexRom.ID) == one,
                "a failed page yields to another catalogue and keeps its position; previous screens keep independent cursors");
        pages.afterBlue();
        t.ok(pages.directTurn() && !saved.directTurn(), "page rotation survives returning to an earlier shelf");
        pages.advance(ConsoleRoms.ID, null);
        t.ok(!pages.directTurn() && pages.current(m).id.equals(HexRom.ID),
                "a completed provider drops out of the rotation");
        AtomicInteger calls = new AtomicInteger(), active = new AtomicInteger(), max = new AtomicInteger();
        AtomicInteger ps2 = new AtomicInteger();
        AtomicBoolean unexpected = new AtomicBoolean(), slow = new AtomicBoolean();
        AtomicReference<AtomicBoolean> seen = new AtomicReference<>();
        int count = m.rows.size();
        String selected = m.game() == null ? "" : m.game().key();
        t.runOnMainSync(() -> m.net = new Net((uri, key, mime, body) -> {
            String host = uri.getHost(), path = uri.getPath();
            if (key != null || body != null || path.contains("download") || uri.getRawQuery() != null
                    || !Arrays.asList("www.consoleroms.com", "hexrom.com", "ps2chd.com").contains(host)) {
                unexpected.set(true);
                throw new IOException("unexpected");
            }
            calls.incrementAndGet();
            max.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                AtomicBoolean flag = currentCancel();
                seen.set(flag);
                if (slow.get()) {
                    long end = SystemClock.elapsedRealtime() + 4000L;
                    while (flag != null && !flag.get() && SystemClock.elapsedRealtime() < end)
                        SystemClock.sleep(20);
                } else
                    SystemClock.sleep(140);
                if ("hexrom.com".equals(host))
                    return reply(503, "not a list");
                if ("ps2chd.com".equals(host))
                    return reply(200, ps2.incrementAndGet() == 1 ? PC : PC + PC.replace("fixture", "another").replace("Fixture", "Another"));
                return reply(200, CR);
            } finally {
                active.decrementAndGet();
            }
        }));
        enter(m);
        t.awaitUi(() -> label(m, 0).startsWith("2 van 3"), "one failing catalogue leaves the other two live");
        t.ok(!unexpected.get() && calls.get() == 3 && max.get() == 2 && active.get() == 0,
                "exactly one anonymous listing per active provider, bounded to two simultaneous checks");
        t.ok(m.check.state(1) == SourceCheck.ISSUE && m.check.state(2) == SourceCheck.OK
                        && m.check.state(3) == SourceCheck.OK && label(m, 1).contains("Bron is druk"),
                "independent 503, working GBA and PS2 results with clear status");
        t.tapChoice(m, 2);
        t.ok(SourceCheck.TITLE.equals(m.currentTitle) && calls.get() == 3, "rapid retries do not refetch or dismiss the menu");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> "Downloads & bronnen".equals(m.currentTitle) && m.check == null, "back to sources");
        t.ok(m.option == 3 && m.rows.size() == count && (m.game() == null || m.game().isKey(selected)),
                "return restores the diagnostic row and unchanged shelf selection");
        t.ok(label(m, 3).contains("2 van 3 leesbaar"), "recent result shown in settings after navigating back");
        t.tapChoice(m, 3);
        t.awaitUi(() -> SourceCheck.TITLE.equals(m.currentTitle) && label(m, 0).startsWith("2 van 3"),
                "recent diagnostic shown immediately");
        t.ok(calls.get() == 3 && active.get() == 0, "back and reopen does not hammer the same catalogues");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> "Downloads & bronnen".equals(m.currentTitle) && m.check == null, "back to sources again");
        t.runOnMainSync(m.recentChecks::clear);
        seen.set(null);
        slow.set(true);
        t.tapChoice(m, 3);
        t.awaitUi(() -> active.get() == 2 && seen.get() != null, "two cancellable diagnostics in progress");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> "Downloads & bronnen".equals(m.currentTitle) && m.check == null && active.get() == 0,
                "health-check workers cancelled");
        SystemClock.sleep(200);
        t.ok(seen.get().get() && calls.get() == 5 && label(m, 3).startsWith("Bronnen testen") && !unexpected.get(),
                "leaving a check stops in-flight reads, never starts the next source, and ignores late replies");
        t.ok(m.activeRomSourceCount() == 3 && DownloadQueue.size(m) == 0 && !m.vault.has(Vault.ACCOUNT),
                "no account, switch, queue or download side effects");
        // The probe just warmed the PS2 list. The last settings row must actually re-read it.
        slow.set(false);
        t.runOnMainSync(() -> m.filter = "PS2");
        t.ok(ps2.get() == 1 && Ps2Chd.fetchPageCached(m.net, 1).size() == 1 && ps2.get() == 1,
                "regular browsing uses a warm catalogue");
        t.tapChoice(m, m.current.getListView().getCount() - 1);
        settle(m, "explicit refresh");
        t.ok(ps2.get() == 2 && m.feeds.get(Ps2Chd.ID).size() == 2 && Ps2Chd.fetchPageCached(m.net, 1).size() == 2
                        && ps2.get() == 2, "manual refresh bypasses and replaces the warm cache once");
        scopedFailure(m);
        for (int i = 0; m.current != null && i < 4; i++) {
            t.runOnMainSync(m::back);
            t.waitForIdleSync();
        }
        t.awaitUi(() -> m.current == null, "back to the grid for a page with no new titles");
        gap(m, false);
        gap(m, true);
        continueSearch(m);
    }

    private void continueSearch(Main m) {
        AtomicInteger attempts = new AtomicInteger();
        t.runOnMainSync(() -> {
            m.filter = "N64";
            m.query = m.sourceQuery = "fixture";
            m.feeds.clear();
            m.errors.clear();
            m.feeds.put(HexRom.ID, Collections.emptyList());
            m.extraLoaded = m.extraState();
            m.lading.clear();
            m.directPages = new SourcePages();
            m.directPages.register(HexRom.ID, new SourcePage.Cursor(4, 0));
            m.net = new Net((uri, key, mime, body) -> {
                if (key != null || body != null || !uri.toString().equals(HexRom.BASE + "/page/4/?s=fixture"))
                    throw new IOException("unexpected");
                if (attempts.incrementAndGet() == 1)
                    throw new IOException("delayed");
                return reply(200, "<div class=\"custom-card\"><div class=\"tag\">Platform</div>"
                        + "<img src=\"https://hexrom.com/images/icon/n/Fixture.jpg\" />"
                        + "<h2>Fixture</h2><p>Nintendo 64</p><a href=\"https://hexrom.com/fixture/\"></a></div>");
            });
            m.render();
            t.ok("Verder zoeken".equals(Showcase.leeg(m)[2]), "a scoped query offers to continue past empty pages");
            m.emptyAction();
            t.ok(Showcase.laadt(m) && Showcase.leeg(m)[2].isEmpty(), "loading replaces the action on an empty shelf");
            m.emptyAction();
        });
        settle(m, "unavailable fourth page");
        t.ok(attempts.get() == 1 && "Opnieuw proberen".equals(Showcase.leeg(m)[2]),
                "a second tap never duplicates a pending page request");
        t.runOnMainSync(m::emptyAction);
        settle(m, "fourth page works on retry");
        t.ok(attempts.get() == 2 && m.rows.size() == 1 && "N64".equals(m.rows.get(0).first().system)
                        && "fixture".equals(m.query), "retry reads the same page and keeps the selected console and query");
    }

    private void gap(Main m, boolean gesture) {
        AtomicInteger empty = new AtomicInteger(), next = new AtomicInteger();
        t.runOnMainSync(() -> {
            m.filter = "GBA";
            m.query = m.sourceQuery = "";
            m.feeds.clear();
            m.errors.clear();
            m.feeds.put(HexRom.ID, Collections.emptyList());
            m.feeds.put(ConsoleRoms.ID, Collections.singletonList(new Catalog.Game("Opening", "GBA", ConsoleRoms.NAME)));
            m.extraLoaded = m.extraState();
            m.lading.clear();
            m.directPages = new SourcePages();
            m.directPages.register(HexRom.ID, new SourcePage.Cursor(2, 0));
            m.directPages.register(ConsoleRoms.ID, new SourcePage.Cursor(2, 0));
            m.net = new Net((uri, key, mime, body) -> {
                if (key != null || body != null || !uri.getPath().contains("/page/2"))
                    throw new IOException("unexpected");
                if ("hexrom.com".equals(uri.getHost())) {
                    empty.incrementAndGet();
                    return reply(200, "<html></html>");
                }
                if (!"www.consoleroms.com".equals(uri.getHost()))
                    throw new IOException("unexpected");
                next.incrementAndGet();
                StringBuilder entries = new StringBuilder();
                for (int i = 0; i < 24; i++)
                    entries.append(CR.replace("fixture", "fixture" + i).replace("Fixture", "Fixture " + i));
                return reply(200, entries.toString());
            });
            m.render();
            m.bladWens = gesture ? 1 : 0;
            m.loadMoreBlue();
        });
        settle(m, "settled after empty page");
        if (gesture)
            t.ok(empty.get() == 1 && next.get() == 1 && m.rows.size() > 5 && m.index > 0 && m.bladWens == 0,
                    "one gesture reaches the next source across an empty page");
        else
            t.ok(empty.get() == 1 && next.get() == 0 && m.index == 0, "passive prefetch never cascades");
    }

    private void scopedFailure(Main m) {
        String id = ConsoleRoms.ID;
        Catalog.Game saved = new Catalog.Game("Bewaarde test", "GBA", ConsoleRoms.NAME);
        Offline preview = new Offline(Offline.snapshot(Collections.singletonList(saved)), System.currentTimeMillis());
        t.runOnMainSync(() -> {
            m.filter = "GBA";
            m.query = m.sourceQuery = "";
            m.copies.put(id + "GBA", preview);
            m.errors.clear();
            m.feed(id, m.generation, Collections::emptyList);
        });
        settle(m, "bad format with cached console");
        List<Catalog.Game> stale = m.feeds.get(id);
        t.ok(m.errors.containsKey(id) && stale.size() == 1 && stale.get(0).offline && !stale.get(0).available(),
                "empty console list preserves the usable preview without playable links");
        t.runOnMainSync(() -> {
            m.query = m.sourceQuery = "absent title";
            m.errors.clear();
            m.feed(id, m.generation, Collections::emptyList);
        });
        settle(m, "empty query result");
        t.ok(!m.errors.containsKey(id) && m.feeds.get(id).isEmpty() && m.copies.get(id + "GBA") == preview,
                "empty search is valid and leaves the existing preview intact");
        t.runOnMainSync(() -> m.query = m.sourceQuery = "");
    }

    private void settle(Main m, String name) {
        for (int i = 0; i < 180 && (m.pending != 0 || m.blueLoadingMore); i++)
            SystemClock.sleep(250);
        t.awaitUi(() -> m.pending == 0 && !m.blueLoadingMore, name);
    }

    /** Compare each complete shelf with exactly its own saved response. The next live reply
     * is allowed to change when a provider adds games or changes its popularity order. */
    private Map<String, Set<String>> roundTrip(Main m, String scope) throws Exception {
        Main.catalogIO.submit(() -> {}).get(12, java.util.concurrent.TimeUnit.SECONDS);
        t.waitForIdleSync();
        Map<String, Set<String>> liveByProvider = new TreeMap<>();
        Set<String> live = new HashSet<>(), stored = new HashSet<>();
        List<List<Catalog.Game>> restored = new ArrayList<>();
        for (Catalog.Source source : m.sources) {
            if (!isBuiltin(source.type) || !m.enabled(source))
                continue;
            List<Catalog.Game> hits = m.feeds.get(source.id);
            if (hits == null || hits.isEmpty() || hits.get(0).offline)
                continue;
            Set<String> before = new HashSet<>(), after = new HashSet<>();
            for (Catalog.Game g : hits)
                before.add(g.groep());
            List<Catalog.Game> saved = null;
            if (source.type.equals(IA)) {
                // IA stores a complete committed collection, so reopen the same page window
                // through the production offline reader, with every network request disabled.
                saved = new ArrayList<>();
                SourcePage.Cursor cursor = SourcePage.FIRST;
                List<String> systems = scope.isEmpty() ? m.visiblePlatforms() : Collections.singletonList(scope);
                while (cursor != null && saved.size() < before.size()) {
                    SourcePage page = SourcePage.read(m.net.catalogue(false, true), IA, "", systems, cursor, null);
                    saved.addAll(page.games);
                    cursor = page.next;
                }
            } else {
                Offline disk = Offline.get(m, source, scope);
                if (disk != null)
                    saved = disk.games;
            }
            boolean metadata = saved != null;
            if (saved != null) {
                restored.add(saved);
                for (Catalog.Game g : saved) {
                    after.add(g.groep());
                    metadata &= g.offline && !g.available() && g.offer == null && g.link.isEmpty();
                }
            }
            t.ok(metadata && after.equals(before), "offline round trip " + source.type + " "
                    + (scope.isEmpty() ? "home" : scope) + " groups=" + before.size() + " restored=" + after.size());
            live.addAll(before);
            stored.addAll(after);
            liveByProvider.put(source.type, before);
        }
        String filter = scope.isEmpty() ? "Alles" : scope;
        int grouped = Catalog.filter(restored, "", filter, m.stars, m::platformVisible).size();
        t.log.append("\nSNAPSHOT ").append(filter).append(" online=").append(m.rows.size())
                .append(" groups=").append(live.size()).append(" offline=").append(grouped);
        t.ok(!live.isEmpty() && live.equals(stored) && grouped == live.size() && m.rows.size() == grouped,
                "every displayed game returns once from the same response " + filter);
        return liveByProvider;
    }

    /** Opt-in public catalogue-only integration, no store action or file request. */
    private void publicLists(Main m) throws Exception {
        t.ok(m.activeRomSourceCount() == SPECS.size(), "all built-in listings enabled on emulator");
        t.log.append("\nINFO home rows=").append(m.rows.size()).append(" source issues=").append(m.errors.size());
        roundTrip(m, "");
        enter(m);
        for (int i = 0; i < 220; i++) {
            boolean[] done = {false};
            t.runOnMainSync(() -> done[0] = !label(m, 0).startsWith("Testen"));
            if (done[0])
                break;
            SystemClock.sleep(250);
        }
        t.runOnMainSync(() -> {
            for (int i = 1; i < m.current.getListView().getCount(); i++)
                t.log.append("\nHEALTH ").append(label(m, i).replace("\n", " "));
            t.ok(label(m, 0).startsWith("10 van 10"), "ten real metadata providers are reachable from the new diagnostic sheet");
        });
        t.runOnMainSync(m::back);
        t.waitForIdleSync();
        t.runOnMainSync(m::back);
        t.waitForIdleSync();
        t.runOnMainSync(m::back);
        t.awaitUi(() -> m.current == null, "store restored");
        t.runOnMainSync(() -> m.changeFilter("DS"));
        settle(m, "live DS shelf");
        t.ok("DS".equals(m.filter) && m.rows.size() > 5 && m.rows.stream().allMatch(g -> "DS".equals(g.first().system)),
                "live DS browsing uses only the selected platform");
        Map<String, Set<String>> first = roundTrip(m, "DS");
        t.runOnMainSync(m::refreshCatalogues);
        settle(m, "fresh DS shelf");
        Map<String, Set<String>> again = roundTrip(m, "DS");
        for (String id : first.keySet())
            if (!first.get(id).equals(again.get(id))) {
                Set<String> delta = new HashSet<>(first.get(id));
                delta.removeAll(again.getOrDefault(id, Collections.emptySet()));
                t.log.append("\nCHANGE ").append(id).append(" before=").append(first.get(id).size())
                        .append(" after=").append(again.getOrDefault(id, Collections.emptySet()).size())
                        .append(" moved=").append(delta.size());
            }
        int before = m.rows.size();
        String selected = m.game().key();
        for (int i = 0; i < 4; i++) {
            t.runOnMainSync(m::loadMoreBlue);
            settle(m, "next listing");
            t.log.append("\nINFO shelf ").append(i + 1).append(" rows=").append(m.rows.size());
        }
        roundTrip(m, "DS");
        t.ok(m.rows.size() > before && m.game().isKey(selected),
                "more pages from different live sources without moving the chosen game");
        t.ok(DownloadQueue.size(m) == 0 && !m.vault.has(Vault.ACCOUNT), "metadata-only store flow");
    }
}
