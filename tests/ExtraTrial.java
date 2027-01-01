package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static android.provider.DocumentsContract.*;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.widget.ListView;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** The real library row and the real shop, without network, accounts or game bytes. */
final class ExtraTrial {
    final Checks t;
    private static final String TITLE = "Nova Quest", SYS = "Switch";
    private final AtomicInteger metadata = new AtomicInteger(), unexpected = new AtomicInteger();

    ExtraTrial(Checks tests) { t = tests; }

    private static Game card(String title, String code) {
        BlueRoms.Offer o = new BlueRoms.Offer(title, code, BlueRomsChecks.GBA_TOKEN, "switch/nova_quest",
                "", "2025-01-01", "8.0", 4000L);
        o.details = new BlueRoms.Details("Adventure", "Maker", "", "8.0", "2025-01-01", BlueRomsChecks.GBA_TOKEN,
                "", "", "", "", "", 4000, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList());
        return o.game();
    }
    private static String html() {
        StringBuilder rows = new StringBuilder();
        for (String file : new String[]{TITLE + ".nsp", TITLE + " (v2.4) (Update).nsp", TITLE + " [DLC Pack 1].nsp"})
            rows.append("<li><span class=\"file-name\">").append(file)
                    .append("</span><span class=\"file-size\">1 MiB</span></li>");
        return BlueRomsChecks.detailPage("Adventure", "Maker", "Studio", "8.0", "2025-01-01",
                BlueRomsChecks.GBA_FRESH_TOKEN).replace("</body>",
                "<div class=\"panel panel-default\"><div class=\"panel-heading\"><h3>Game Files Information</h3></div>"
                + "<div class=\"panel-body\"><ul class=\"file-list\">" + rows + "</ul></div></div></body>");
    }
    private static int row(Library lib, String action) {
        for (int i = 0; i < lib.rows.size(); i++) {
            Library.Row r = lib.rows.get(i);
            if (r.item != null && TITLE.equals(r.item.title)
                    && (action == null ? !r.child : action.equals(r.actionId)))
                return i;
        }
        return -1;
    }
    private void run(Main m) throws Exception {
        Game game = card(TITLE, SYS), sibling = new Game(TITLE, SYS, "Test");
        sibling.link = "https://example.invalid/fixture.nsp";
        sibling.file = "Nova Quest.nsp";
        Source source = RomSources.source(BlueRoms.TYPE);
        t.runOnMainSync(() -> {
            m.sources.clear();
            m.sources.add(source);
            m.prefs.edit().putBoolean("on." + source.id, true).apply();
            m.net = new Net((uri, key, type, body) -> {
                if (uri.toString().equals(BlueRoms.gameUrl("switch/nova_quest")) && key == null && body == null) {
                    metadata.incrementAndGet();
                    byte[] data = Net.utf(html());
                    return new Net.Reply(200, null, "text/html", data.length, new ByteArrayInputStream(data));
                }
                unexpected.incrementAndGet();
                throw new IOException("Fixture has no such resource");
            });
            Group displayed = Store.singleGroup(sibling);
            displayed.choices.add(game);
            m.rows = new ArrayList<>(Collections.singletonList(displayed));
            m.feeds.clear();
            m.feeds.put(source.id, Arrays.asList(game, card("Nova Quest 2", SYS), card(TITLE, "3DS")));
            Library.open(m);
        });
        t.awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible() && row(m.libraryMgr, null) >= 0,
                "installed item in library");
        t.runOnMainSync(() -> m.libraryMgr.handleClick(row(m.libraryMgr, null)));
        t.awaitUi(() -> row(m.libraryMgr, "open_store") >= 0, "library shop action");
        t.ok(row(m.libraryMgr, "check_addons") == row(m.libraryMgr, "open_store") + 1,
                "extras action right below shop, separate from deletion");
        t.runOnMainSync(() -> m.libraryMgr.handleClick(row(m.libraryMgr, "open_store")));
        t.awaitUi(() -> m.store != null && m.store.visible() && m.store.library != null && !m.store.library.busy(),
                "library reaches full shop");
        Store store = m.store;
        t.ok(store.saved() && store.group.choices.size() == 2 && store.group.choices.contains(game)
                && store.group.choices.contains(sibling), "restore both releases, never another sequel or system");
        t.ok(metadata.get() == 1 && !store.library.trouble() && store.addons.size() == 2 && store.addonsIndex >= 0,
                "a cached developer and picture cannot hide the real update/DLC list, calls=" + metadata + ", size=" + store.addons.size());
        t.ok(store.labels.get(store.addonsIndex).contains("1 al in map") && store.alternatives >= 0,
                "the full store has local status plus alternative files and add-ons");
        t.ok(store.addonsShortSub().contains("1 Beschikbaar") && !store.addonsShortSub().contains("2 Beschikbaar"),
                "installed update is excluded from new offer count");
        t.runOnMainSync(() -> store.actions.get(store.addonsIndex).run());
        t.awaitUi(() -> m.current == store.addonsDialog && m.current.getListView().getCount() == 3,
                "one item saved, one still available, no duplicate update rows");
        ListView list = m.current.getListView();
        t.ok(list.getItemAtPosition(0).toString().contains("Opgeslagen")
                && list.getItemAtPosition(1).toString().contains("DLC"), "local update and downloadable DLC stay distinct");
        t.runOnMainSync(() -> list.performItemClick(null, 2, 2));
        t.awaitUi(() -> m.currentTitle.startsWith("Update- & DLC-map") && m.current.getListView().getCount() == 2,
                "two folder choices");
        ListView options = m.current.getListView();
        t.ok(options.getItemAtPosition(0).toString().startsWith("Per spel in de hoofdmap")
                        && options.getItemAtPosition(1).toString().startsWith("Zelf een map kiezen"),
                "exactly the grouped and personal folder choices");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> m.current != null && "Updates & DLC".equals(m.currentTitle), "back to extras");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> m.store != null && m.store.visible(), "back to full store");
        t.ok(m.store.addons.size() == 2 && m.job == null && metadata.get() == 1 && !m.hasActiveDownload(),
                "back retains both offers without repeated lookups or a download");
        t.runOnMainSync(() -> {
            m.prefs.edit().putBoolean("on." + source.id, false).apply();
            LibraryStore.open(m, game);
        });
        t.awaitUi(() -> m.store != store && m.store.visible() && m.store.addonsIndex >= 0, "available on storage");
        t.ok(m.store.addons.isEmpty() && m.store.addonsShortSub().contains("1 al in map")
                && metadata.get() == 1, "disabled provider stays out, own update remains visible");
        t.runOnMainSync(() -> {
            m.prefs.edit().putBoolean("on." + source.id, true).apply();
            Library.open(m);
        });
        t.awaitUi(() -> m.libraryMgr.visible() && row(m.libraryMgr, null) >= 0, "library again");
        t.runOnMainSync(() -> m.libraryMgr.handleClick(row(m.libraryMgr, null)));
        t.awaitUi(() -> row(m.libraryMgr, "check_addons") > 0, "direct extras action");
        new LanguageChecks(t).capture(m, "bibliotheekopties");
        t.runOnMainSync(() -> m.libraryMgr.handleClick(row(m.libraryMgr, "check_addons")));
        t.awaitUi(() -> m.store.library != null && !m.store.library.busy()
                && m.current == m.store.addonsDialog && m.current != null
                && m.store.addons.size() == 2, "independent library shortcut");
        ListView direct = m.current.getListView();
        t.ok(direct.getCount() == 3 && direct.getItemAtPosition(0).toString().contains("Opgeslagen")
                && direct.getItemAtPosition(1).toString().contains("Beschikbaar")
                && !m.hasActiveDownload(), "shortcut shows installed versus available without starting anything");
        new LanguageChecks(t).capture(m, "uitbreidingen");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> m.libraryMgr.visible(), "back to library from shortcut");
        t.ok(!m.hasActiveDownload() && DownloadQueue.size(m) == 0, "visiting extras needs no download");
        dop(m);
    }

    private void dop(Main m) throws Exception {
        // Draw every real frame into a larger transparent image without clipping. A pixel on
        // or beyond the boundary means a cap, hand or shoe would have been clipped on screen.
        t.runOnMainSync(() -> {
            int steps = 0;
            for (int height : new int[]{20, 33, 54, 74, 83, 106, 132}) {
                float cell = BiebBaan.cel(height, 400, 1);
                for (String pose : Arrays.asList(Dop.REN, Dop.RUST, Dop.DICHT, Dop.ZWAAI, Dop.VAL, Dop.SLAAP)) {
                    Bitmap frame = Bitmap.createBitmap(256, height + 80, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(frame);
                    int[] top = new int[256 * 41];
                    for (int i = 0; i < Dop.aantal(false, pose); i++) {
                        frame.eraseColor(0);
                        Dop.teken(c, false, pose, i, 128, height + 40, cell, false, Papier.inkt, Papier.accent);
                        frame.getPixels(top, 0, 256, 0, 0, 256, 41);
                        for (int pixel : top)
                            if (pixel != 0) throw new AssertionError("Dop exceeds lane " + pose + " " + i);
                        steps++;
                    }
                    frame.recycle();
                }
            }
            t.ok(steps > 600, "all " + steps + " small Dop frames and heights leave room over his cap");
        });
        if ("yes".equals(t.opts.getString("capture"))) {
            capture(m, true, "DopRun.png");
            capture(m, false, "DopTest.png");
        }
        String text = Addons.success(DownloadQueue.Entry.forAddon(card("Nova Quest " + TITLE + " · A very long title with a subtitle", SYS),
                new Addons.Offer(Addons.DLC, "DLC · Deel 1", "demo (World) (DLC).nsp",
                        "Test", "blueroms", "", "", "", 1, false), DownloadMethod.TORBOX));
        t.ok(!text.contains(".nsp") && text.length() <= 56, "file details stay out of the brief add-on confirmation");
    }

    /** Let the production entrance animation finish on the UI looper before taking the evidence. */
    private void capture(Main m, boolean active, String file) throws Exception {
        Downloads[] page = new Downloads[1];
        Bitmap b = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(2, 2);
        Main.Job previous = m.job;
        String suffix = " (World) (En,Ja,Fr,De,Es,It,Nl,Pt,Zh-Hant,Zh-Hans,Ko,Ru) [v196608] (v2.4) (Update).nsp";
        Downloads.Entry e = new Downloads.Entry("test", TITLE + " · Update v2.4", SYS, TITLE + suffix,
                "ROMs › Updates en DLC's › switch › " + TITLE + " › Updates", "Switch novaquest|addon:update:123",
                10485760L, 10, active, false, false, 0, 0, 0, "");
        e.resolved = new Game(TITLE, SYS, "Test");
        t.ok(Downloads.extractionHint(e, false, !active).isEmpty()
                        && Downloads.extractionHint(e, true, !active).isEmpty(), "no archive message for a plain update");
        try {
            t.runOnMainSync(() -> {
                if (active) {
                    Main.Job j = m.new Job();
                    j.title = e.title;
                    j.system = SYS;
                    j.key = e.key;
                    j.running = true;
                    j.status = "Downloaden 42 %";
                    j.expectedBytes = e.size;
                    m.job = j;
                }
                page[0] = new Downloads(m);
                page[0].entries.add(e);
                page[0].rows.add(new Downloads.Row(e, false, "toggle", e.title, "", "sys:Switch", Papier.accent));
                page[0].drawTopCard(c, 960, 540, 0);
            });
            SystemClock.sleep(900);
            t.runOnMainSync(() -> page[0].drawTopCard(c, 960, 540, 0));
            try (OutputStream out = new FileOutputStream(new File(m.getExternalFilesDir(null), file))) {
                t.ok((!active || page[0].activeProgressPct() == 42) && b.compress(Bitmap.CompressFormat.PNG, 100, out),
                        active ? "rendered Dop on the way at 42%" : "rendered Dop waving at the finish");
            }
        } finally {
            t.runOnMainSync(() -> m.job = previous);
            b.recycle();
        }
    }

    void test(Context c) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        if (!Checks.emulator() || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId"))
            throw new AssertionError("isolated emulator only");
        SharedPreferences.Editor start = p.edit(), restore = p.edit();
        for (String key : Arrays.asList("introDone", "followRoot", "catalogues", "hide.Switch")) {
            if (p.contains(key)) restore.putBoolean(key, p.getBoolean(key, false));
            else restore.remove(key);
            start.putBoolean(key, key.equals("introDone"));
        }
        for (RomSources.Spec spec : RomSources.SPECS) {
            String key = "on." + RomSources.id(spec.type);
            if (p.contains(key)) restore.putBoolean(key, p.getBoolean(key, false));
            else restore.remove(key);
            start.putBoolean(key, false);
        }
        String oldRoot = p.getString("map." + Systems.ROOT, null);
        Uri tree = Uri.parse(p.getString("map.GB", ""));
        if (!isTreeUri(tree) || !"primary:Documents/DuoDeckTest".equals(getTreeDocumentId(tree)))
            throw new AssertionError("isolated emulator SAF directory required");
        restore.putString("map." + Systems.ROOT, oldRoot);
        ContentResolver cr = c.getContentResolver();
        Uri console = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, "switch");
        Uri extras = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, Addons.ROOT_ADDONS_DIR);
        Main[] activity = {null};
        try {
            if (!getDocumentId(console).endsWith("/switch") || !getDocumentId(extras).endsWith("/" + Addons.ROOT_ADDONS_DIR))
                throw new AssertionError("clean test folder required");
            Uri sys = createDocument(cr, extras, Document.MIME_TYPE_DIR, "switch");
            Uri game = createDocument(cr, sys, Document.MIME_TYPE_DIR, TITLE);
            Uri up = createDocument(cr, game, Document.MIME_TYPE_DIR, "Updates");
            for (Uri file : new Uri[]{createDocument(cr, console, "application/octet-stream", TITLE + ".nsp"),
                    createDocument(cr, up, "application/octet-stream", TITLE + " (v2.4) (Update).nsp")})
                try (OutputStream out = cr.openOutputStream(file)) {
                    out.write(new byte[4096]);
                }
            start.putString("map." + Systems.ROOT, tree.toString()).commit();
            Main m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            activity[0] = m;
            t.awaitUi(() -> m.started && m.current == null && m.pending == 0, "test shelf");
            run(m);
        } finally {
            if (activity[0] != null)
                t.runOnMainSync(activity[0]::finish);
            t.waitForIdleSync();
            restore.commit();
            if (extras != null) deleteDocument(cr, extras);
            if (console != null) deleteDocument(cr, console);
        }
    }
}
