package nl.duodeck;

import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Checks.*;
import static nl.duodeck.DownloadQueue.Entry;
import static nl.duodeck.VariantChecks.*;

/** Offline delivery and queue regressions. Only used on the no-account test AVD. */
final class DeliveryChecks {
    private final VariantChecks v;
    private final Checks t;
    private final AtomicInteger metadata = new AtomicInteger(), unexpected = new AtomicInteger();
    private final AtomicBoolean broken = new AtomicBoolean();
    private final Uri tree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FDuoDeckTest");

    DeliveryChecks(VariantChecks variants) { v = variants; t = variants.t; }

    private Entry order(Game g) {
        return Entry.fromGame(g, TITLE, "DS", g.key(), DownloadMethod.AUTO, true, "", RegionPref.USA, true);
    }
    private static Game row(Game parent, String name) {
        Game g = new ReleaseFiles.Row("4", name, "No-Intro", 30000L, "").game(parent);
        g.gekozen = true;
        return g;
    }

    private void budget(Main m) throws Exception {
        StorageBudget.check(200, 200, true, 100, 100);
        StorageBudget.check(100, 100, false, 100, 100);
        StorageBudget.check(-1, -1, false, 100, 100);
        StorageBudget.check(90, 90, true, 20, 70);
        StorageBudget.check(0, 100, false, 0, 100);
        t.ok(StorageBudget.shared(tree) && !StorageBudget.shared(Uri.parse(
                "content://com.android.externalstorage.documents/tree/AAAA-BBBB%3AROMs")),
                "primary shared peak, separate SD, resumed and unknown volume budgets");
        t.rejected("same-volume peak cannot overwrite free space", () -> StorageBudget.check(199, 300, true, 100, 100));
        t.rejected("insufficient cache even with free SD", () -> StorageBudget.check(99, 500, false, 100, 100));
        t.rejected("full SD even with free cache", () -> StorageBudget.check(500, 99, false, 100, 100));
        t.rejected("peak addition cannot overflow", () -> StorageBudget.check(Long.MAX_VALUE, -1, true, 1, Long.MAX_VALUE));
        t.rejected("unknown target size does not mask full cache", () -> StorageBudget.check(99, -1, false, 100, 50));
        t.ok(StorageBudget.internal(m) > 0 && Files.available(m.getContentResolver(), tree) > 0,
                "Android cache and external storage free space obtained without extra permission");
        Game preview = new Game("Test", "DS", "Source");
        preview.file = "Test.zip";
        preview.bytes = 400L << 20;
        StorageBudget.Volume sd = new StorageBudget.Volume(600L << 20, false);
        StorageBudget.Snapshot split = new StorageBudget.Snapshot(
                new StorageBudget.Volume(500L << 20, true), 500L << 20, Collections.singletonMap("DS", sd));
        t.ok(split.forGame(preview) == sd && split.warning(preview).isEmpty()
                && !split.root.label().equals(sd.label()), "preview prefers system override, no double count on SD");
        t.ok(StorageBudget.CACHE.equals(new StorageBudget.Snapshot(sd, 10L, Collections.emptyMap()).warning(preview))
                && new StorageBudget.Volume(-1, false).label().isEmpty()
                && !new StorageBudget.Volume(0L, false).label().isEmpty(),
                "internal shortage and zero free bytes distinct from unknown provider");
        StorageBudget.Snapshot real = StorageBudget.snapshot(m, m.prefs);
        t.ok(real.custom.containsKey("DS") && real.forGame(preview).free > 0 && real.forGame(preview).shared,
                "selected Android folder measured on inventory worker");
        t.rejected("too large ZIP rejected before requesting any transfer",
                () -> StorageBudget.before(m, tree, "A.zip", Archives.LIMIT + 1L, 0, false));
        t.rejected("too large 7z rejected before requesting any transfer",
                () -> StorageBudget.before(m, tree, "A.7z", Archives.TOTAL + 1L, 0, false));
    }

    private void stats(Main m) throws Exception {
        SharedPreferences sp = m.getSharedPreferences("delivery-isolated", 0);
        sp.edit().clear().putBoolean("unrelated", true).commit();
        try {
            SourceHealth.record(sp, "test.invalid/resource/game.zip", "direct", true, 9L, 1000L);
            t.ok(sp.getAll().size() == 1, "no unregistered provider, title, URL or path accepted");
            SourceHealth.record(sp, "ROMSFUN", "Direct Turbo", true, 2_000_000L, 1000L);
            SourceHealth.record(sp, "ROMSFUN", "Direct Turbo", true, 4_000_000L, 1000L);
            SourceHealth.record(sp, "ROMSFUN", "Direct Turbo", false, 4_000_000L, 1000L);
            SourceHealth.record(sp, "test.invalid/resource/game.zip", "TorBox (reserve)", true, 1, 0);
            t.ok(sp.getInt(SourceHealth.PREFIX + "romsfun.ok", 0) == 2
                    && sp.getInt(SourceHealth.PREFIX + "romsfun.failed", 0) == 1
                    && sp.getLong(SourceHealth.PREFIX + "romsfun.rate", 0) == 2_500_000L
                    && SourceHealth.line(sp, "romsfun").contains("MB/s"), "real delivery aggregation and rolling speed");
            t.ok(SourceHealth.line(sp, "torbox").startsWith("✓ 1") && !sp.getAll().toString().contains("invalid"),
                    "only TorBox aggregate for private source");
            t.ok(SourceHealth.providerFailure(new Net.Problem("HTTP 503"))
                    && !SourceHealth.providerFailure(new InterruptedIOException())
                    && !SourceHealth.providerFailure(new Net.Problem(StorageBudget.TARGET)),
                    "network errors distinct from stops and storage problems");
            SourceHealth.clear(sp);
            t.ok(sp.getAll().size() == 1 && sp.getBoolean("unrelated", false), "reset affects only measurements");
        } finally { sp.edit().clear().commit(); }
    }

    private void strict(Main m) throws Exception {
        SharedPreferences sp = m.getSharedPreferences("delivery-strict", 0);
        sp.edit().clear().commit();
        BackgroundRunner.AccountAccess linked = new BackgroundRunner.AccountAccess() {
            public boolean has() { return true; }
            public String key() { return FAKE; }
        };
        try {
            DownloadMethod.set(sp, DownloadMethod.STRICT);
            Entry existing = order(row(rf(), US)).withPaused(true, 23).withPaused(false, 0);
            Entry extra = Entry.forAddon(rf(), new Addons.Offer(Addons.DLC, "DLC 1", "DLC.zip", "ROMSFUN",
                    "romsource", "romsfun", "flight", "", 4096L, true), DownloadMethod.DIRECT);
            Entry fixed = Entry.fromGame(rp(), TITLE, "DS", rf().key(), DownloadMethod.STRICT, true, "");
            t.ok(DownloadMethod.strict(sp) && !DownloadMethod.torboxReserve(sp)
                    && "TorBox".equals(Downloads.entryBadge(fixed)), "route persists and has a distinct badge");
            Fake none = new Fake();
            Entry legacy = Entry.fromJson(existing.toJson().put("method", DownloadMethod.TORBOX)).withPaused(true, 12).withPaused(false, 0);
            Entry unknown = Entry.fromJson(extra.toJson().put("method", "new-or-damaged"));
            for (Entry e : Arrays.asList(existing, extra, fixed, legacy, unknown)) {
                if (e == fixed)
                    DownloadMethod.set(sp, DownloadMethod.AUTO);
                t.ok(BackgroundRunner.resolvePrefetchCandidate(m, new Net(none), sp, e,
                        DownloadQueue.partialFile(m, e.id), new AtomicBoolean()) == null, "strict prefetch denied " + e.kind);
                try {
                    BackgroundRunner.executeEntryWith(m, new Net(none), sp, null, linked, tree, new BackgroundRunner.Active(e));
                    throw new AssertionError("direct task accepted by strict route");
                } catch (Net.Problem denied) {
                    t.ok(DownloadMethod.BLOCKED.equals(denied.getMessage()), "reject direct task before I/O, including DLC");
                }
            }
            t.ok(none.urls.isEmpty(), "strict preflight made zero external requests");
            DownloadMethod.set(sp, DownloadMethod.STRICT);
            Game web = new Game(TITLE, "GB", "Example");
            web.link = "https://example.org/demo.gb";
            Entry webTask = Entry.fromGame(web, TITLE, "GB", web.key(), DownloadMethod.TORBOX, false, "");
            t.ok(DownloadMethod.viaTorBox(web) && DownloadMethod.permitted(sp, webTask),
                    "user file link stays eligible through the TorBox web endpoint");
            Fake unavailable = new Fake(new Net.Reply(503, null, "application/json", 0, new ByteArrayInputStream(new byte[0])));
            t.rejected("failed cloud web job has no direct fallback", () -> BackgroundRunner.executeEntryWith(m,
                    new Net(unavailable), sp, null, linked, tree, new BackgroundRunner.Active(webTask)));
            t.ok(unavailable.urls.size() == 1
                    && unavailable.urls.get(0).equals("https://api.torbox.app/v1/api/webdl/createwebdownload"),
                    "only TorBox received the file link");
            for (String invalid : Arrays.asList("https://example.org/demo.exe", "https://example.org/demo",
                    "https://example.org/demo.torrent", "https://a.tb-cdn.io/demo.gb", "http://example.org/demo.gb")) {
                web.link = invalid;
                t.ok(!DownloadMethod.viaTorBox(web), "unsupported WebDL input is never offered by the strict route");
            }
            Game g = new Game(TITLE, "GB", "Personal");
            g.ref = new Box.Ref(false, false, 3);
            g.file = "test.gb";
            Entry cloud = Entry.fromGame(g, TITLE, "GB", g.key(), DownloadMethod.STRICT, false, "");
            Fake wrong = new Fake(result(READY), result("'https://a.tb-cdn.sh/file'"), redirect("https://example.invalid/leak.gb"));
            t.rejected("strict route rejects external redirect", () -> BackgroundRunner.executeEntryWith(m,
                    new Net(wrong), sp, null, linked, tree, new BackgroundRunner.Active(cloud)));
            t.ok(wrong.urls.size() == 3 && wrong.urls.get(0).startsWith("https://api.torbox.app/")
                    && wrong.urls.get(2).startsWith("https://a.tb-cdn.sh/")
                    && wrong.bearers.get(2) == null, "TorBox API and CDN only, no bearer at CDN");
            Game magnet = new Game(TITLE, "GB", "Example");
            magnet.link = "magnet:?xt=urn:btih:" + HASH;
            Entry task = Entry.fromGame(magnet, TITLE, "GB", magnet.key(), DownloadMethod.AUTO, false, "");
            Fake fail = new Fake(new Net.Reply(503, null, "application/json", 0, new ByteArrayInputStream(new byte[0])));
            t.rejected("cloud refusal has no direct fallback", () -> BackgroundRunner.executeEntryWith(m,
                    new Net(fail), sp, null, linked, tree, new BackgroundRunner.Active(task)));
            t.ok(fail.urls.size() == 1 && fail.urls.get(0).contains("torrents/createtorrent"),
                    "older auto magnet also obeys new TorBox-only setting");
            if ("yes".equals(t.opts.getString("saf")))
                saveStrict(m, sp, linked);
        } finally { sp.edit().clear().commit(); }
    }

    /** Synthetic transport, real archive reader and the AVD's test-only Documents tree. */
    private void saveStrict(Main m, SharedPreferences sp, BackgroundRunner.AccountAccess account) throws Exception {
        android.content.ContentResolver cr = m.getContentResolver();
        Systems.granted(cr, tree);
        String folder = "DuoShop-test-" + UUID.randomUUID().toString();
        Uri destination = android.provider.DocumentsContract.createDocument(cr, Files.directory(tree),
                android.provider.DocumentsContract.Document.MIME_TYPE_DIR, folder);
        if (destination == null || !Files.parentId(destination).endsWith("/" + folder))
            throw new AssertionError("isolated temporary destination unavailable");
        try {
            for (boolean zipped : new boolean[]{false, true}) {
                String name = "Night Flight (USA)" + (zipped ? ".zip" : ".gb");
                String content = "DuoShop test content";
                byte[] binary = zipped ? Advanced.zip("Game/Night Flight (USA).gb", content) : Net.utf(content);
                Game g = new Game(TITLE, "GB", "TorBox");
                g.ref = new Box.Ref(false, false, 3);
                g.file = name;
                g.gekozen = true;
                String response = READY.replace("dir/test.gb", name).replace("size:4}", "size:" + binary.length + "}");
                Entry order = Entry.fromGame(g, TITLE, "GB", g.key(), DownloadMethod.STRICT, false, "");
                Fake mock = new Fake(result(response), result("'https://a.tb-cdn.sh/object'"),
                        redirect("https://store.tb-cdn.io/asset"), Advanced.data(binary));
                BackgroundRunner.Active running = new BackgroundRunner.Active(order);
                Archives.Saved saved = BackgroundRunner.executeEntryWith(m, new Net(mock), sp, null, account,
                        destination, running);
                t.ok(saved.rows.length() == 1 && saved.name.equals("Night Flight (USA).gb")
                        && mock.urls.size() == 4 && mock.bearers.get(2) == null && mock.bearers.get(3) == null
                        && "TorBox".equals(running.methodBadge), "synthetic TorBox-only route into Android SAF, ZIP=" + zipped);
                Uri uri = Uri.parse(saved.rows.getJSONArray(0).getString(0));
                try (InputStream input = cr.openInputStream(uri)) {
                    t.ok(Arrays.equals(Net.read(input, 128), Net.utf(content)), "read back saved bytes, ZIP=" + zipped);
                }
                android.provider.DocumentsContract.deleteDocument(cr, uri);
            }
        } finally {
            android.provider.DocumentsContract.deleteDocument(cr, destination);
        }
    }

    /** Simulate the documented failure mode where commit() changes memory but
     * returns false. Never fill the emulator's real storage to exercise this. */
    private void diskFailure(Main m, Entry one, Entry two) throws Exception {
        SharedPreferences sp = m.getSharedPreferences("queue-disk-test", 0);
        sp.edit().clear().commit();
        ClassLoader loader = getClass().getClassLoader();
        SharedPreferences disk = (SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(loader,
                new Class<?>[]{SharedPreferences.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("edit")) return method.invoke(sp, args);
                    SharedPreferences.Editor real = sp.edit();
                    return java.lang.reflect.Proxy.newProxyInstance(loader,
                            new Class<?>[]{SharedPreferences.Editor.class}, (editor, op, params) -> {
                                Object result = op.invoke(real, params);
                                if (op.getName().equals("commit")) return false;
                                return result == real ? editor : result;
                            });
                });
        android.content.ContextWrapper c = new android.content.ContextWrapper(m) {
            public android.content.Context getApplicationContext() { return this; }
            public SharedPreferences getSharedPreferences(String name, int mode) {
                return name.equals("deck") ? disk : super.getSharedPreferences(name, mode);
            }
        };
        boolean priorStop = BackgroundRunner.stopLoop;
        try {
            t.ok(DownloadQueue.addAll(c, Arrays.asList(one, two)) == -1 && DownloadQueue.size(c) == 0,
                    "disk full on enqueue rolls back the complete batch");
            sp.edit().putString("downloadQueueV2", new JSONArray().put(one.toJson()).put(two.toJson()).toString()).commit();
            t.ok(!DownloadQueue.clearWaiting(c, null) && DownloadQueue.size(c) == 2,
                    "clear waiting cannot silently discard orders on write failure");
            BackgroundRunner.stopLoop = false;
            DownloadQueue.removeCompleted(c, one.id);
            t.ok(BackgroundRunner.stopLoop && DownloadQueue.size(c) == 1
                    && DownloadQueue.peekNextUnpaused(c).id.equals(two.id),
                    "disk full after save halts the runner, never repeats completed item in memory");
            BackgroundRunner.stopLoop = false;
            DownloadQueue.removeFailed(c, two.id);
            t.ok(BackgroundRunner.stopLoop && DownloadQueue.size(c) == 0,
                    "failure receipts cannot spin the worker on a full disk");
        } finally {
            BackgroundRunner.stopLoop = priorStop;
            sp.edit().clear().commit();
        }
    }

    private void queue(Main m) throws Exception {
        Game a = rf(), b = rp();
        Game us = row(b, US), eu = row(a, EU), rev = row(a, US + " (Rev 1)");
        Game cd1 = row(a, US + " (Disc 1)"), cd2 = row(a, US + " (Disc 2)");
        Entry one = Entry.fromJson(order(us).toJson()), two = order(eu), again = order(row(a, US));
        diskFailure(m, one, two);
        Game listed = new Retrostic.Offer(TITLE, "DS", "nds", "night-flight-124", "", "USA").game();
        Entry guessed = Entry.fromGame(listed, TITLE, "DS", listed.key(), DownloadMethod.AUTO, true, "");
        BackgroundRunner.putPrefetchedMirror(guessed.key,
                new BackgroundRunner.ResolvedDirect("https://example.invalid/", EU + ".zip", "ROMSFUN"));
        t.ok(BackgroundRunner.mirrorFor(guessed) == null, "automatic mirror cannot swap the exact area from a listing");
        BackgroundRunner.putPrefetchedMirror(guessed.key,
                new BackgroundRunner.ResolvedDirect("https://example.invalid/", US + ".zip", "ROMSFUN"));
        t.ok(BackgroundRunner.mirrorFor(guessed) != null, "matching automatic mirror still permitted");
        Game listing = new Retrostic.Offer(TITLE, "DS", "nds", "night-flight-124", "", "USA").game();
        listing.gekozen = true;
        Game otherListing = VariantChecks.eu();
        otherListing.gekozen = true;
        t.ok(!order(listing).sameRelease(order(otherListing))
                && order(listing).matches(listing.key(), listing)
                && !order(listing).matches(listing.key(), otherListing)
                && Editions.group(Arrays.asList(listing, listing)).size() == 2,
                "catalog listing with a region but no filename cannot swallow another region");
        t.ok(one.sameRelease(again) && !one.sameSource(again) && !one.sameRelease(two)
                && !one.sameRelease(order(rev)) && !order(cd1).sameRelease(order(cd2)),
                "release and transport identities separate mirrors from regions, discs and revisions");
        t.ok(!Media.id(cd1).equals(Media.id(cd2)) && !Media.id(us).equals(Media.id(eu)),
                "illustration cache independent per release without file extensions");
        t.ok(one.region.equals("USA") && one.edition.equals(US) && one.expectedFile.isEmpty()
                && one.toDisplayGame().source.equals(b.source), "full selected label without a file extension");
        a.picture = "https://example.invalid/shelf.png";
        a.region = "Europe";
        Game display = Downloads.addonSafeResolved(one, a);
        t.ok(display != a && display.region.equals("USA") && display.source.equals(b.source)
                && !display.picture.equals(a.picture) && Editions.detail(display).equals("USA"),
                "an unrelated European shelf picture cannot overwrite the selected provider");
        String frontUS = "https://example.invalid/usa.png", frontEU = "https://example.invalid/eu.png";
        BlueRoms.Details art = new BlueRoms.Details("", "", "", "", "", "", "", "", "", "", "", 0,
                Collections.emptyList(), Arrays.asList(frontEU, frontUS), Collections.emptyList(), Collections.emptyList());
        art.coverRegions.put(frontEU, "Europe");
        art.coverRegions.put(frontUS, "North America");
        t.ok(Media.detailsCover(display, art).equals(frontUS) && Media.detailsCover(eu, art).equals(frontEU),
                "front selected by actual release region, independent of global preference");
        t.ok(Editions.group(Arrays.asList(us, row(a, US), eu, rev, cd1, cd2)).size() == 5,
                "same release grouped, other platforms and editions remain distinct");
        Game incompatible = row(a, US);
        incompatible.sha1 = "abcdef"; us.sha1 = "fedcba";
        t.ok(Editions.group(Arrays.asList(us, incompatible)).size() == 2, "conflicting checksums never grouped");
        us.sha1 = "";
        t.ok(DownloadQueue.addAll(m, Arrays.asList(one.withPaused(true, 0), two.withPaused(true, 0),
                again.withPaused(true, 0), order(rev).withPaused(true, 0), order(cd1).withPaused(true, 0),
                order(cd2).withPaused(true, 0))) == 5 && DownloadQueue.size(m) == 5, "one transaction, only the mirror omitted");
        t.ok(DownloadQueue.resume(m, two.id) && DownloadQueue.peekNextUnpaused(m).id.equals(two.id)
                && DownloadQueue.all(m).get(1).paused, "resume only the requested edition");
        DownloadQueue.prepend(m, two.withPaused(true, 0));
        t.ok(DownloadQueue.size(m) == 5 && DownloadQueue.moveToFront(m, one.id)
                && DownloadQueue.all(m).get(0).id.equals(one.id), "pause then prioritize by order ID");
        DownloadQueue.updateEntry(m, two.withTorBoxRef(new Box.Ref(false, false, 5)));
        t.ok(DownloadQueue.all(m).get(0).source.equals(b.source)
                && DownloadQueue.all(m).get(1).refId == 5, "ref update cannot replace its sibling");
        t.ok(DownloadQueue.remove(m, two.id) && DownloadQueue.size(m) == 4 && DownloadQueue.contains(m, one),
                "remove only one order by UUID");
        DownloadQueue.clear(m);
        Downloads.mislukt(one, "HTTP 503");
        Downloads.mislukt(two, "HTTP 404");
        Downloads.herlaadMislukt();
        Downloads.bewaar(m);
        t.ok(Downloads.failedRelease(one).id.equals(one.id) && Downloads.failedRelease(two).id.equals(two.id),
                "failure list survives restart for both regions");
        Downloads.vergeet(one.id);
        t.ok(Downloads.failedRelease(one) == null && Downloads.failedRelease(two) != null,
                "removing one error keeps a different release");
        Downloads.vergeet(two.id);
        for (int round = 0; round < 3; round++) {
            List<Entry> fifty = new ArrayList<>();
            for (int i = 0; i < 50; i++)
                fifty.add(Entry.fromGame(us, "Test " + i, "DS", "DS test" + i, DownloadMethod.AUTO, true, "")
                        .withPaused(true, 0));
            long start = SystemClock.elapsedRealtime();
            for (Entry q : fifty) DownloadQueue.add(m, q);
            long sequential = SystemClock.elapsedRealtime() - start;
            DownloadQueue.clear(m);
            start = SystemClock.elapsedRealtime();
            int inserted = DownloadQueue.addAll(m, fifty);
            long batch = SystemClock.elapsedRealtime() - start;
            t.ok(inserted == 50 && DownloadQueue.size(m) == 50 && DownloadQueue.addAll(m, fifty) == 0,
                    "fifty orders in one durable write, idempotent on repeat");
            t.log.append("\nBATCH sequentialMs=").append(sequential).append(" batchMs=").append(batch);
            DownloadQueue.clear(m);
        }
    }


    private int pos(Main m, String id, String action) {
        List<Downloads.Row> choices = m.downloadsMgr.rows;
        for (int i = 0; i < choices.size(); i++) {
            Downloads.Row r = choices.get(i);
            if (r.entry != null && id.equals(r.entry.rowId()) && action.equals(r.actionId))
                return i;
        }
        throw new AssertionError("action not found: " + action);
    }

    private void selection(Main m) throws Exception {
        Group group = Store.singleGroup(rf());
        group.choices.add(rp());
        List<Group> groups = Collections.singletonList(group);
        String onlyEU = RF.substring(0, RF.indexOf("</tr>")+5);
        Source siteA = RomSources.source(RomSources.ROMSFUN), siteB = RomSources.source(RomSources.ROMSPURE);
        t.runOnMainSync(() -> {
            m.sources.clear();
            m.sources.add(siteA);
            m.sources.add(siteB);
            m.net = new Net((u, bearer, type, body) -> {
                metadata.incrementAndGet();
                if (u.getPath().equals("/download/night-flight-91"))
                    return html(onlyEU);
                if (u.getHost().equals("romspure.cc") && u.getPath().startsWith("/roms/"))
                    return html(RP_PAGE);
                if (u.getPath().equals("/download/night-flight-81"))
                    return html(broken.get() ? RP.substring(0, RP.indexOf("</a>")+4) : RP);
                unexpected.incrementAndGet();
                throw new Net.Problem("No file request permitted in the preview");
            });
            Main.Job hold = m.new Job();
            hold.title = "Orbit";
            hold.system = "GB";
            hold.key = "GB orbit";
            hold.status = "Downloaden 50 %";
            m.job = hold;
            m.stars.add(group.first().key());
        });
        FavoriteBatch.Pick best = new FavoriteBatch(m, groups).check(group);
        t.ok(best.release != null && "USA".equals(best.release.region)
                && best.release.source.equals(rp().source) && !ReleaseFiles.parent(best.release)
                && best.release.edition.equals(US), "bulk chooses actual USA file on second provider");
        broken.set(true);
        FavoriteBatch.Pick absent = new FavoriteBatch(m, groups).check(group);
        t.ok(absent.release == null && metadata.get() >= 4 && unexpected.get() == 0,
                "bulk skips Europe-only results when USA required, no tickets");
        broken.set(false);
        t.runOnMainSync(() -> m.confirmBatchFavorites(groups));
        t.awaitUi(() -> m.current != null && m.current.getListView() != null
                && m.current.getListView().getItemAtPosition(1).toString().contains(US), "confirmed US choice visible");
        t.ok(DownloadQueue.size(m) == 0, "bulk waits for explicit confirmation");
        quietCapture(m, "favorieten");
        int reads = metadata.get();
        t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_DPAD_DOWN));
        t.awaitUi(() -> m.option == 1, "review reachable with D-pad");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.current != null && m.current.getButton(-1) != null, "row review");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> "Favorieten controleren".equals(m.currentTitle) && m.option == 1, "return to reviewed row");
        t.ok(metadata.get() == reads && DownloadQueue.size(m) == 0, "back keeps checked choices and starts nothing");
        t.tapChoice(m, 0);
        t.awaitUi(() -> m.current != null && m.current.getButton(-1) != null, "bulk confirmation");
        t.ok(DownloadQueue.size(m) == 0 && unexpected.get() == 0, "still no task before final tap");
        t.runOnMainSync(() -> m.current.getButton(-1).performClick());
        t.awaitUi(() -> DownloadQueue.size(m) == 1, "bulk submit queued");
        Entry queued = DownloadQueue.all(m).get(0);
        t.ok(queued.pinned && queued.source.equals(rp().source) && queued.regio == RegionPref.USA
                && queued.edition.equals(US) && !queued.variant.isEmpty(), "selected USA offer persisted without resolution drift");
        t.awaitUi(() -> m.downloadsMgr != null && m.downloadsMgr.visible(), "successful batch opens Downloads");
        Entry europe = order(row(rf(), EU)).withPaused(true, 0);
        t.runOnMainSync(() -> {
            DownloadQueue.add(m, europe);
            Downloads.open(m, queued.id);
        });
        t.awaitUi(() -> m.downloadsMgr.visible() && m.option == pos(m, queued.id, "toggle"), "elected US task focused");
        Downloads mgr = m.downloadsMgr;
        Downloads.Entry us = mgr.rows.get(pos(m, queued.id, "toggle")).entry;
        Downloads.Entry eu = mgr.rows.get(pos(m, europe.id, "toggle")).entry;
        t.ok(us.resolved.source.equals(rp().source) && us.resolved.region.equals("USA")
                && eu.resolved.source.equals(rf().source) && eu.resolved.region.equals("Europe"),
                "queue provider and region for active and paused sibling");
        t.ok(us.shortRelease().contains(rp().source) && us.shortRelease().contains("USA")
                && eu.shortRelease().contains("Europe"), "active highlight retains provider plus region");
        quietCapture(m, "wachtrij");
        t.runOnMainSync(() -> mgr.handleClick(pos(m, europe.id, "toggle")));
        t.runOnMainSync(() -> mgr.handleClick(pos(m, europe.id, "remove_queued")));
        t.ok(DownloadQueue.size(m) == 1 && DownloadQueue.all(m).get(0).id.equals(queued.id),
                "row command cannot remove another regional version");
        t.runOnMainSync(() -> {
            DownloadQueue.clear(m);
            Downloads.mislukt(queued, "HTTP 503");
            Downloads.mislukt(europe.withPaused(false, 0), "HTTP 404");
            Downloads.open(m, queued.id);
        });
        t.awaitUi(() -> m.option == pos(m, queued.id, "toggle"), "retry US row");
        t.runOnMainSync(() -> m.downloadsMgr.handleClick(pos(m, queued.id, "toggle")));
        t.runOnMainSync(() -> m.downloadsMgr.handleClick(pos(m, queued.id, "retry_failed")));
        t.ok(DownloadQueue.size(m) == 1 && DownloadQueue.all(m).get(0).id.equals(queued.id)
                && Downloads.failedRelease(queued) == null && Downloads.failedRelease(europe) != null,
                "retry one keeps the failed sibling and restores the correct task");
        String history = new JSONArray().put(new JSONObject().put("title", TITLE)
                .put("system", "DS").put("file", US + ".nds").put("key", queued.key)
                .put("source", rp().source).put("time", System.currentTimeMillis() + 100)
                .put("task", queued.id).put("release", queued.releaseKey())
                .put("path", "ROMs › nds").put("region", "USA")).toString();
        t.runOnMainSync(() -> {
            DownloadQueue.clear(m);
            m.prefs.edit().putString("historyList", history).apply();
            Downloads.open(m);
        });
        t.ok(Downloads.failedRelease(europe) != null && m.downloadsMgr.entries.stream().anyMatch(e ->
                e.historyIndex == 0 && e.provider().equals(rp().source) && e.shortRelease().contains("USA")
                && e.file.endsWith(".nds") && e.path.endsWith("nds")), "US receipt does not erase European error");
        t.runOnMainSync(() -> {
            Downloads.vergeet(europe.id);
            m.job = null;
            m.current.dismiss();
            m.settings();
        });
        t.tapChoice(m, 0);
        t.tapChoice(m, 0);
        t.awaitUi(() -> m.current != null && m.current.getListView() != null
                && m.current.getListView().getCount() == 3, "three download routes");
        t.tapChoice(m, 2);
        t.ok(DownloadMethod.strict(m.prefs), "touch activates TorBox only");
        t.tapChoice(m, 0);
        t.awaitUi(() -> m.option == 2 && m.currentTitle.equals("Downloadroute"), "focus on current route");
        t.ok(m.nav.page.parent != null && m.nav.page.parent.label.equals("Downloads & bronnen"),
                "download route is reachable from settings");
        quietCapture(m, "routes");
        Store store = new Store(m, group);
        store.add(row(rf(), US));
        t.ok(store.fileCount() == 0, "strict store has no direct route");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> m.currentTitle.equals("Downloads & bronnen"), "back to downloads and sources");
        t.tapChoice(m, m.current.getListView().getCount() - 2);
        t.ok(m.currentTitle.equals(SourceHealth.TITLE), "download quality from settings");
        v.capture(m, "kwaliteit");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> m.currentTitle.equals("Downloads & bronnen"), "return from local results");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> m.currentTitle.equals("Instellingen"), "settings back stack");
        t.runOnMainSync(() -> {
            DownloadQueue.add(m, queued.withPaused(true, 23L));
            Downloads.mislukt(europe, "HTTP 503");
            Downloads.open(m);
        });
        for (String id : Arrays.asList(queued.id, europe.id)) {
            t.runOnMainSync(() -> m.downloadsMgr.handleClick(pos(m, id, "toggle")));
            t.runOnMainSync(() -> m.downloadsMgr.handleClick(pos(m, id, "route_blocked")));
            t.ok(DownloadQueue.size(m) == 1 && DownloadQueue.all(m).get(0).paused
                    && Downloads.failedRelease(europe) != null,
                    "TorBox only keeps incompatible retries and pauses untouched");
        }
        DownloadQueue.clear(m);
        Downloads.vergeet(europe.id);
        t.ok(unexpected.get() == 0, "bulk preview and submit only contacted metadata endpoints");
    }

    private void quietCapture(Main m, String name) throws Exception {
        if ("yes".equals(t.opts.getString("capture")) || name.equals(t.opts.getString("hold"))) {
            t.runOnMainSync(m::meldingWeg);
            SystemClock.sleep(450);
        }
        v.capture(m, name);
    }

    void test(Main m) throws Exception {
        m.prefs.edit().remove("misluktList").remove("historyList").putString("map.DS",tree.toString())
                .putBoolean("asked",true).putString("downloadMethod","auto")
                .putBoolean("on."+RomSources.id("romsfun"),true)
                .putBoolean("on."+RomSources.id("romspure"),true).commit();
        Downloads.herlaadMislukt();
        Downloads.bewaar(m);
        budget(m);
        stats(m);
        strict(m);
        queue(m);
        selection(m);
    }
}
