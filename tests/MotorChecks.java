package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

/** The download engine: what survives a broken-off download and what is picked. No internet needed. */
final class MotorChecks {
    private final Checks t;
    MotorChecks(Checks t) {
        this.t = t;
    }

    private static DownloadQueue.Entry order(String id, String key, String kind, String arg1, String arg2,
            String addonKind, String addonFile) {
        return new DownloadQueue.Entry(id, "Motor " + key, "Switch", key, "BlueRoms", DownloadMethod.AUTO, kind, "",
                arg1, arg2, "", 1000L, true, "", "", false, false, -1L, "", "", "", "", "", 1L, false, 0L, "", "", "",
                addonKind, addonFile, "");
    }

    /** A partial file of 1000 bytes of which `done` are in, as the downloader leaves it. */
    private static File partial(Context c, String id, int done, String source) throws Exception {
        File f = DownloadQueue.partialFile(c, id);
        try (RandomAccessFile raf = new RandomAccessFile(f, "rw")) {
            raf.setLength(1000);
        }
        try (FileWriter w = new FileWriter(DirectDownloader.metaFile(f))) {
            w.write("v2\n1000\n1\nexample/motor|v1\n0:" + done + ":999\n" + (source.isEmpty() ? "" : "bron=" + source + "\n"));
        }
        return f;
    }

    private static Box.Item item(int id, String name, long size) throws Exception {
        return new Box.Item(new JSONObject().put("id", id).put("name", name).put("size", size));
    }

    private static void restore(SharedPreferences p, String key, String value) {
        if (value == null)
            p.edit().remove(key).commit();
        else
            p.edit().putString(key, value).commit();
    }

    void unit(Context c) {
        try {
            lists(c);
            meta(c);
            hosts(c);
            picks();
            speed();
        } catch (Exception x) {
            throw new AssertionError("MotorChecks: " + x);
        }
    }

    private void lists(Context c) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        String failed = p.getString("misluktList", null), queue = p.getString("downloadQueueV2", null);
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 9; i++)
            ids.add("motor-" + i);
        ids.add("motor-orphan");
        try {
            // the real queue and list stay in place, so that clearing up keeps their files
            Downloads.herlaadMislukt();
            Downloads.bewaar(c);
            for (int i = 0; i < 8; i++)
                Downloads.mislukt(order("motor-" + i, "motor:" + i, "hexrom", "slug" + i, "", "", ""), "weg");
            Downloads.herlaadMislukt();
            Downloads.bewaar(c);
            t.ok(Downloads.misluktIds().containsAll(ids.subList(0, 8)),
                    "the list of failed downloads keeps more than five, also after a restart");

            File kept = partial(c, "motor-0", 500, ""), orphan = partial(c, "motor-orphan", 500, "");
            DownloadQueue.cleanupOrphanPartials(c);
            t.ok(kept.exists() && DirectDownloader.metaFile(kept).exists() && !orphan.exists()
                    && !DirectDownloader.metaFile(orphan).exists(), "clearing up keeps what a failed download saved");

            DownloadQueue.add(c, order("motor-8", "motor:8", "hexrom", "slug8", "", "", ""));
            File saved = partial(c, "motor-8", 500, "");
            DownloadQueue.removeFailed(c, "motor-8");
            boolean stays = DownloadQueue.indexOf(c, "motor:8") < 0 && saved.exists();
            DownloadQueue.add(c, order("motor-8", "motor:8", "hexrom", "slug8", "", "", ""));
            File empty = partial(c, "motor-8", 0, "");
            DownloadQueue.removeFailed(c, "motor-8");
            t.ok(stays && !empty.exists(), "a failed order leaves the queue; its file stays only when there is something in it");

            Downloads.vergeet(c, "motor:0", "motor-0");
            boolean carried = kept.exists();
            File gone = partial(c, "motor-1", 500, "");
            Downloads.vergeet(c, "motor:1", null);
            t.ok(carried && !gone.exists() && Downloads.misluktVan("motor:1") == null,
                    "taking a failed download off the list deletes its partial file, unless an order carries on with it");

            DownloadQueue.Entry old = order("motor-2", "motor:2", "blueroms", "switch/spel", "page-1", "", "");
            DownloadQueue.Entry again = order("new-id", "motor:2", "blueroms", "switch/spel", "page-2", "", "");
            t.ok(old.sameSource(again) && again.withId(old.id).id.equals("motor-2") && again.withId(old.id).arg2.equals("page-2")
                            && !old.sameSource(order("x", "motor:2", "hexrom", "switch/spel", "page-1", "", ""))
                            && !order("a", "k", "retrostic", "gba", "one", "", "").sameSource(order("b", "k", "retrostic", "gba", "two", "", "")),
                    "a new order for the same source takes over the id of the failed one");
        } finally {
            for (String id : ids)
                DownloadQueue.deletePartialFile(c, id);
            restore(p, "misluktList", failed);
            restore(p, "downloadQueueV2", queue);
            Downloads.herlaadMislukt();
        }
    }

    private void meta(Context c) throws Exception {
        try {
            File f = partial(c, "motor-meta", 500, "HexRom");
            t.ok(DirectDownloader.savedPartialBytes(f) == 500 && "HexRom".equals(DirectDownloader.savedSource(f))
                            && DirectDownloader.loadResumeCursors(f, 1000L, "example/motor|v1", new long[] {0L}, new long[] {999L}) != null,
                    "the partial file remembers which source it came from");
            DirectDownloader.Probe same = new DirectDownloader.Probe(URI.create("https://example.org/a"), 1000L, true, "", "example/motor|v1");
            DirectDownloader.Probe other = new DirectDownloader.Probe(URI.create("https://example.org/b"), 1000L, true, "", "example/other");
            t.ok(BackgroundRunner.fitsPartial(new BackgroundRunner.ResolvedDirect("https://example.org/a", "a.zip", "X", same, 1L), f, "HexRom")
                            && !BackgroundRunner.fitsPartial(new BackgroundRunner.ResolvedDirect("https://example.org/b", "a.zip", "HexRom", other, 1L), f, "HexRom")
                            && !BackgroundRunner.fitsPartial(null, f, "HexRom"),
                    "only a mirror with the very same file resumes it");
            DirectDownloader.deleteMeta(f);
            DirectDownloader.noteSource(f, "ConsoleROMs");
            try {
                DirectDownloader.downloadParallel(URI.create("https://example.invalid/a"), 1000L, f, 1,
                        new Files.Progress() {
                            public void check() {}
                            public void prepare(android.net.Uri tree, String name) {}
                            public void complete() {}
                            public void commit() {}
                            public void phase(String s) throws Exception {
                                throw new InterruptedIOException(); // stop before anything goes over the network
                            }
                            public int choose(List<String> games) {
                                return -1;
                            }
                            public void transferred(long done, long total) {}
                            public void update(int pct) {}
                        }, new AtomicBoolean(false), true, "example/motor|v1");
            } catch (InterruptedIOException expected) {
            }
            boolean written = false;
            try (BufferedReader r = new BufferedReader(new FileReader(DirectDownloader.metaFile(f)))) {
                for (String line; (line = r.readLine()) != null;)
                    written |= line.equals("bron=ConsoleROMs");
            }
            t.ok(written && DirectDownloader.savedSource(f).isEmpty(),
                    "the downloader writes the source into its notes; with nothing saved there is nothing to prefer");
        } finally {
            DownloadQueue.deletePartialFile(c, "motor-meta");
        }
        t.ok(DirectDownloader.isNetworkError(new java.net.UnknownHostException()) && DirectDownloader.isNetworkError(new java.net.SocketTimeoutException())
                        && !DirectDownloader.isNetworkError(new InterruptedIOException()) && !DirectDownloader.isNetworkError(new Net.Problem("x"))
                        && !DirectDownloader.isNetworkError(new DirectDownloader.SlowMirrorException(1L)),
                "a broken connection is told apart from a refusal, a pause and a slow mirror");
        t.ok(DirectDownloader.slowLimit(4_000_000_000L) == 64L * 1024 * 1024 && DirectDownloader.slowLimit(100_000_000L) == 40_000_000L,
                "a slow mirror is only given up while little is in");
        t.ok(BackgroundRunner.oversized("a.zip", Archives.LIMIT + 1) && !BackgroundRunner.oversized("a.zip", Archives.LIMIT)
                        && BackgroundRunner.oversized("a.7z", Archives.TOTAL + 1) && !BackgroundRunner.oversized("a.chd", Archives.TOTAL),
                "an archive too large to unpack is no mirror");
    }

    private void hosts(Context c) {
        SharedPreferences p = Transfer.prefs(c);
        String before = p.getString("hostSpeedsV1", null);
        String url = "https://motor.example/a.zip";
        try {
            HostSpeed.clearForTests(c);
            HostSpeed.recordSuccess(c, url, 20_000_000L, 1000L);
            long healthy = HostSpeed.score(c, url, false, true, 100L);
            HostSpeed.recordFailure(c, url, true);
            boolean penalised = HostSpeed.score(c, url, false, true, 100L) < healthy;
            HostSpeed.stat(c, url).failAt -= 16L * 60L * 1000L;
            t.ok(penalised && HostSpeed.score(c, url, false, true, 100L) == healthy, "the penalty for a slow host ends after a while");
        } finally {
            HostSpeed.clearForTests(c);
            restore(p, "hostSpeedsV1", before);
        }
    }

    private void picks() throws Exception {
        DownloadQueue.Entry update = order("u", "motor:u", "blueroms", "", "", Addons.UPDATE, "Spel Update v1.2.0.nsp");
        Box.Item older = item(1, "Spel Update v1.1.0.nsp", 500), wanted = item(2, "Spel [Update] (v1.2.0).nsp", 100),
                dlc = item(3, "Spel DLC Pack.nsp", 900);
        t.ok(BackgroundRunner.pickBestTorBoxItem(Arrays.asList(older, wanted, dlc), update) == wanted
                        && BackgroundRunner.pickBestTorBoxItem(Arrays.asList(older, dlc), update) == null,
                "a missing update is never replaced by another version");
        DownloadQueue.Entry pack = order("d", "motor:d", "blueroms", "", "", Addons.DLC, "Spel DLC Gone.nsp");
        Box.Item second = item(4, "Spel DLC Other.nsp", 100);
        t.ok(BackgroundRunner.pickBestTorBoxItem(Arrays.asList(dlc, second), pack) == null
                        && BackgroundRunner.pickBestTorBoxItem(Arrays.asList(dlc), pack) == dlc,
                "a missing pack is only replaced when there is just one");
        List<String> inside = Arrays.asList("Zelda (World) (v1.2.1) (Update).nsp", "Zelda (World).nsp");
        t.ok(BackgroundRunner.autoPickGame(inside, "Zelda", "Switch", false) == 1
                        && BackgroundRunner.autoPickGame(Arrays.asList("x DLC.nsp", "0100abc.nsp"), "Zelda", "Switch", false) == 1
                        && BackgroundRunner.autoPickGame(inside, "Zelda", "Switch", true) == 0,
                "out of an archive the game is picked and not its update");
    }

    private void speed() {
        BackgroundRunner.Active a = new BackgroundRunner.Active(order("s", "motor:s", "hexrom", "slug", "", "", ""));
        a.speedBps = 5_000_000L;
        a.lastByteMs = SystemClock.elapsedRealtime();
        boolean moving = a.currentSpeed() == 5_000_000L;
        a.lastByteMs -= 4000L;
        t.ok(moving && a.currentSpeed() == 0L, "a download that stands still shows no speed");
    }
}
