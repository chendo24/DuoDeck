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
            routing(c);
            builtInSources(c);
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
            List<String> stored = new ArrayList<>();
            try (BufferedReader r = new BufferedReader(new FileReader(DirectDownloader.metaFile(f)))) {
                for (String line; (line = r.readLine()) != null;) {
                    written |= line.equals("bron=ConsoleROMs");
                    stored.add(line);
                }
            }
            t.ok("v3".equals(stored.get(0)) && stored.get(3).matches("[a-f0-9]{64}")
                            && !String.join("\n", stored).contains("example/motor")
                            && DirectDownloader.loadResumeCursors(f, 1000L, "example/motor|v1",
                                    new long[] {0L}, new long[] {999L}) != null
                            && DirectDownloader.loadResumeCursors(f, 1000L, "example/motor|v2",
                                    new long[] {0L}, new long[] {999L}) == null,
                    "private resume fingerprint preserves exact matching without a cleartext URL or ETag");
            t.ok(written && DirectDownloader.savedSource(f).isEmpty(),
                    "the downloader writes the source into its notes; with nothing saved there is nothing to prefer");
        } finally {
            DownloadQueue.deletePartialFile(c, "motor-meta");
        }
        t.ok(DirectDownloader.isNetworkError(new java.net.UnknownHostException()) && DirectDownloader.isNetworkError(new java.net.SocketTimeoutException())
                        && !DirectDownloader.isNetworkError(new InterruptedIOException()) && !DirectDownloader.isNetworkError(new Net.Problem("x"))
                        && !DirectDownloader.isNetworkError(new DirectDownloader.SlowMirrorException(1L)),
                "a broken connection is told apart from a refusal, a pause and a slow mirror");
        javax.net.ssl.SSLHandshakeException certFail = new javax.net.ssl.SSLHandshakeException("expired");
        certFail.initCause(new java.security.cert.CertificateExpiredException("expired"));
        t.ok(DirectDownloader.isPermanentError(certFail)
                        && DirectDownloader.isPermanentError(new javax.net.ssl.SSLPeerUnverifiedException("bad host"))
                        && DirectDownloader.isPermanentError(new java.net.UnknownHostException("no dns"))
                        && DirectDownloader.isPermanentError(new DirectDownloader.ConcurrencyLimitException(429, 1000L))
                        && !DirectDownloader.isPermanentError(new java.net.SocketTimeoutException("timeout"))
                        && !DirectDownloader.isPermanentError(new IOException("reset")),
                "DirectDownloader treats TLS cert, DNS and concurrency-limit errors as permanent (0s wasted retries)");
        t.ok(DirectDownloader.sourceIdentity(URI.create("https://sto.romsfast.com/PS2/gta.zip?e=1"), "\"v1\"", null)
                        .equals(DirectDownloader.sourceIdentity(URI.create("https://statics.romsfun.com/PS2/gta.zip?e=2"), "\"v1\"", null))
                        && DirectDownloader.sourceIdentity(URI.create("https://s1.hexrom.com/rom/n64/sm64.zip"), "\"h1\"", null)
                                .equals(DirectDownloader.sourceIdentity(URI.create("https://s2.hexrom.com/rom/n64/sm64.zip"), "\"h1\"", null))
                        && !DirectDownloader.sourceIdentity(URI.create("https://sto.romsfast.com/PS2/gta.zip"), null, "Mon, 01 Jan 2026 00:00:00 GMT")
                                .equals(DirectDownloader.sourceIdentity(URI.create("https://statics.romsfun.com/PS2/gta.zip"), null, "Mon, 01 Jan 2026 00:00:00 GMT")),
                "DirectDownloader.sourceIdentity resumes across CDN hostFamily flips when ETag matches");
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

            HostSpeed.recordSingleStreamHint(c, url);
            boolean hinted = HostSpeed.preferSingleStream(c, url);
            HostSpeed.stat(c, url).singleStreamUntil -= (HostSpeed.SINGLE_STREAM_TTL_MS + 1000L);
            t.ok(hinted && !HostSpeed.preferSingleStream(c, url),
                    "HostSpeed remembers single-stream concurrency hint for 15 min and expires cleanly");
            javax.net.ssl.SSLHandshakeException probeCert = new javax.net.ssl.SSLHandshakeException("expired");
            probeCert.initCause(new java.security.cert.CertificateExpiredException("expired"));
            t.ok(BackgroundRunner.isNotFound404(new Net.Problem("Downloadserver niet beschikbaar (HTTP 404)."))
                            && !BackgroundRunner.isProbeHostFault(new Net.Problem("Downloadserver niet beschikbaar (HTTP 404)."))
                            && BackgroundRunner.isProbeHostFault(new Net.Problem("Downloadserver niet beschikbaar (HTTP 503)."))
                            && BackgroundRunner.isProbeHostFault(probeCert),
                    "HTTP 404 is not treated as a CDN host outage while HTTP 503 and TLS cert failures are");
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

    private static Net.Reply reply(int status, String type, String body) {
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return new Net.Reply(status, null, type, bytes.length, new ByteArrayInputStream(bytes));
    }

    private void routing(Context c) throws Exception {
        SharedPreferences deck = Transfer.prefs(c);
        String origQueue = deck.getString("downloadQueueV2", null);
        SharedPreferences sp = c.getSharedPreferences("motor-routing", Context.MODE_PRIVATE);
        android.net.Uri fakeTree = android.net.Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs");
        BackgroundRunner.AccountAccess linked = new BackgroundRunner.AccountAccess() {
            @Override public boolean has() { return true; }
            @Override public String key() { return Checks.FAKE; }
        };
        BackgroundRunner.AccountAccess unlinked = new BackgroundRunner.AccountAccess() {
            @Override public boolean has() { return false; }
            @Override public String key() { return null; }
        };
        try {
            // 1. Tier-2 upgrade eligibility respects pinned (Andere bestanden), addons, and partial savedSource
            Catalog.Game rfGame = new RomSources.Offer(RomSources.ROMSFUN, "Grand Theft Auto: San Andreas", "PS2",
                    "gta-sa-1", "", 0L, "gta-sa.zip", "", "USA", "", "", "", "", "").game();
            DownloadQueue.Entry autoRf = DownloadQueue.Entry.fromGame(rfGame, rfGame.title, rfGame.system,
                    rfGame.key(), DownloadMethod.AUTO, true, "");
            rfGame.gekozen = true;
            DownloadQueue.Entry pinnedRf = DownloadQueue.Entry.fromGame(rfGame, rfGame.title, rfGame.system,
                    rfGame.key(), DownloadMethod.AUTO, true, "");
            rfGame.gekozen = false;
            DownloadQueue.Entry hexEntry = order("m-hex", "motor:hex", "hexrom", "gta-sa", "", "", "");
            DownloadQueue.Entry rfAddon = order("m-rfa", "motor:rfa", "romsource", RomSources.ROMSFUN, "gta-sa-1",
                    Addons.UPDATE, "upd.zip");
            t.ok(BackgroundRunner.isTier2DirectEntry(autoRf)
                            && BackgroundRunner.shouldUpgradeTier2(autoRf, "")
                            && !BackgroundRunner.shouldUpgradeTier2(autoRf, "ROMSFUN")
                            && !BackgroundRunner.shouldUpgradeTier2(pinnedRf, "")
                            && !BackgroundRunner.shouldUpgradeTier2(rfAddon, "")
                            && !BackgroundRunner.isTier2DirectEntry(hexEntry)
                            && !BackgroundRunner.shouldUpgradeTier2(hexEntry, ""),
                    "unpinned base Tier-2 entries upgrade to Tier-0/1 unless pinned, addon, or already resuming");

            // 2. AUTO/DIRECT preserve the HTTP error. A legacy TorBox order cannot
            // use a direct-only listing, even if the global setting is now AUTO.
            sp.edit().clear().putBoolean("unzip", true).putBoolean("on." + BlueRoms.ID, false).commit();
            String rfPage = "<a href=\"https://romsfun.com/download/gta-sa-1/2\">GTA SA (USA)</a>";
            String rfVar = "<div data-rf-key=\"k1\" data-countdown=\"0\"></div>";
            String rfTkt = "{\"success\":true,\"data\":{\"ticket\":\"t1\",\"wait\":0}}";
            String rfUrl = "{\"success\":true,\"data\":{\"download_url\":\"https://sto.romsfast.com/PS2/gta-sa.zip\"}}";
            for (String mth : new String[] {DownloadMethod.AUTO, DownloadMethod.DIRECT, DownloadMethod.TORBOX, DownloadMethod.STRICT}) {
                DownloadQueue.Entry rfOrder = DownloadQueue.Entry.fromGame(rfGame, rfGame.title, rfGame.system,
                        rfGame.key(), mth, true, "");
                Checks.Fake api = new Checks.Fake(
                        reply(200, "text/html", rfPage),
                        reply(200, "text/html", rfVar),
                        reply(200, "application/json", rfTkt),
                        reply(200, "application/json", rfUrl),
                        reply(503, "text/plain", "overloaded"));
                BackgroundRunner.Active cur = new BackgroundRunner.Active(rfOrder);
                Exception caught = null;
                try {
                    BackgroundRunner.executeEntryWith(c, new Net(api), sp, null, linked, fakeTree, cur);
                } catch (Exception ex) {
                    caught = ex;
                } finally {
                    DownloadQueue.deletePartialFile(c, rfOrder.id);
                }
                String msg = caught == null ? "" : Net.message(caught);
                if (DownloadMethod.TORBOX.equals(mth) || DownloadMethod.STRICT.equals(mth)) {
                    t.ok(caught instanceof Net.Problem && DownloadMethod.BLOCKED.equals(msg) && api.urls.isEmpty(),
                            "explicit " + mth + " refuses direct-only task before any request");
                    continue;
                }
                t.ok(caught instanceof Net.Problem && api.urls.size() == 5 && msg.contains("503") && !msg.contains("TorBox")
                                && api.urls.stream().noneMatch(u -> u.contains("torbox.app") || u.contains("webdl")),
                        "ROMSFUN failure (" + mth + ") preserves direct HTTP 503 error and never calls TorBox webdl (got=" + msg + ")");
            }

            // 3. ROMSFUN failure with AUTO + TorBox linked + BlueRoms ON: tries BlueRoms magnet (torrents/createtorrent, NEVER webdl),
            //    and if TorBox fails on the magnet, STILL rethrows the real direct error and marks taakOnbruikbaar!
            sp.edit().clear().putBoolean("unzip", true).putBoolean("on." + BlueRoms.ID, true).commit();
            String blueSearch = BlueRomsChecks.search(BlueRomsChecks.card("ps2", "gta-san-andreas",
                    "Grand Theft Auto: San Andreas", "3.2 GB", BlueRomsChecks.GBA_TOKEN));
            String blueMag = "<div class=\"magnet-box\" data-link=\"" + BlueRomsChecks.b64(BlueRomsChecks.RAW_A) + "\"></div>";
            DownloadQueue.Entry rfWithBlue = DownloadQueue.Entry.fromGame(rfGame, rfGame.title, rfGame.system,
                    rfGame.key(), DownloadMethod.AUTO, true, "");
            Checks.Fake blueApi = new Checks.Fake(
                    reply(200, "text/html", rfPage),
                    reply(200, "text/html", rfVar),
                    reply(200, "application/json", rfTkt),
                    reply(200, "application/json", rfUrl),
                    reply(503, "text/plain", "overloaded"),
                    BlueRomsChecks.html(blueSearch),
                    BlueRomsChecks.html(blueMag),
                    reply(500, "application/json", "{\"success\":false,\"error\":\"INTERNAL\"}"));
            BackgroundRunner.Active blueCur = new BackgroundRunner.Active(rfWithBlue);
            Exception blueCaught = null;
            try {
                BackgroundRunner.executeEntryWith(c, new Net(blueApi), sp, null, linked, fakeTree, blueCur);
            } catch (Exception ex) {
                blueCaught = ex;
            } finally {
                DownloadQueue.deletePartialFile(c, rfWithBlue.id);
            }
            String blueMsg = blueCaught == null ? "" : Net.message(blueCaught);
            t.ok(blueCaught instanceof Net.Problem && blueMsg.contains("503") && !blueMsg.contains("TorBox")
                            && blueCur.taakOnbruikbaar
                            && "Direct Turbo".equals(blueCur.methodBadge)
                            && "ROMSFUN".equals(blueCur.sourceUsed)
                            && blueApi.urls.stream().anyMatch(u -> u.contains("torrents/createtorrent"))
                            && blueApi.urls.stream().noneMatch(u -> u.contains("webdl/createwebdownload")),
                    "ROMSFUN AUTO fallback uses BlueRoms torrent magnet only and preserves primaryErr when TorBox fails (got=" + blueMsg + ")");

            // 4. BlueRoms DIRECT entry: real mirror error is surfaced instead of misleading "Geen directe spiegel gevonden"
            SharedPreferences.Editor ed4 = sp.edit().clear().putBoolean("unzip", true);
            for (RomSources.Spec s : RomSources.SPECS)
                if (s.direct)
                    ed4.putBoolean("on." + RomSources.id(s.type), false);
            ed4.commit();
            DownloadQueue.Entry blueDirect = new DownloadQueue.Entry("m-bd1", "Super Mario 64", "N64", "N64 sm64",
                    BlueRoms.NAME, DownloadMethod.DIRECT, "blueroms", "", "n64/sm64", "/download/tok1234567890123456",
                    "", 0L, true, "", "", false, false, -1L, "", "", "", "", "", 1L);
            BackgroundRunner.putPrefetchedMirror(blueDirect.key, new BackgroundRunner.ResolvedDirect(
                    "https://downloads.consoleroms.com/roms/sm64.zip", "sm64.zip", ConsoleRoms.NAME));
            Checks.Fake mirrorFailApi = new Checks.Fake(reply(503, "text/plain", "busy"));
            Exception mirrorCaught = null;
            try {
                BackgroundRunner.executeEntryWith(c, new Net(mirrorFailApi), sp, null, unlinked, fakeTree,
                        new BackgroundRunner.Active(blueDirect));
            } catch (Exception ex) {
                mirrorCaught = ex;
            } finally {
                DownloadQueue.deletePartialFile(c, blueDirect.id);
                BackgroundRunner.takePrefetchedMirror(blueDirect.key);
            }
            String mirrorMsg = mirrorCaught == null ? "" : Net.message(mirrorCaught);
            t.ok(mirrorCaught instanceof Net.Problem && mirrorMsg.contains("503")
                            && !mirrorMsg.contains("Geen directe spiegel"),
                    "BlueRoms DIRECT surfaces real mirror HTTP 503 error instead of saying no mirror found (got=" + mirrorMsg + ")");

            // 5. BlueRoms DIRECT entry with zero mirrors available still reports "Geen directe spiegel gevonden"
            Exception noMirrorCaught = null;
            try {
                BackgroundRunner.executeEntryWith(c, new Net(new Checks.Fake()), sp, null, unlinked, fakeTree,
                        new BackgroundRunner.Active(blueDirect));
            } catch (Exception ex) {
                noMirrorCaught = ex;
            } finally {
                DownloadQueue.deletePartialFile(c, blueDirect.id);
            }
            String noMirrorMsg = noMirrorCaught == null ? "" : Net.message(noMirrorCaught);
            t.ok(noMirrorCaught instanceof Net.Problem && noMirrorMsg.contains("Geen directe spiegel gevonden"),
                    "BlueRoms DIRECT reports no direct mirror found when zero mirrors exist (got=" + noMirrorMsg + ")");

            // 6. runPrefetch candidate resolution: saved ROMSFUN partial file is NOT clobbered by a cached PS2 CHD mirror,
            //    while fresh unpinned ROMSFUN takes the cached PS2 CHD mirror and pinned ROMSFUN stays on ROMSFUN.
            BackgroundRunner.ResolvedDirect cachedPs2 = new BackgroundRunner.ResolvedDirect(
                    "https://download.ps2chd.com/gta-sa.chd", "gta-sa.chd", Ps2Chd.NAME);
            try {
                File rfPart = partial(c, autoRf.id, 500, "ROMSFUN");
                BackgroundRunner.putPrefetchedMirror(autoRf.key, cachedPs2);
                Checks.Fake rfResumeApi = new Checks.Fake(
                        reply(200, "text/html", rfPage),
                        reply(200, "text/html", rfVar),
                        reply(200, "application/json", rfTkt),
                        reply(200, "application/json", rfUrl));
                BackgroundRunner.ResolvedDirect resumePicked = BackgroundRunner.resolvePrefetchCandidate(
                        c, new Net(rfResumeApi), sp, autoRf, rfPart, new AtomicBoolean());
                BackgroundRunner.ResolvedDirect untouchedCache = BackgroundRunner.takePrefetchedMirror(autoRf.key);
                t.ok(resumePicked != null && "ROMSFUN".equals(resumePicked.sourceName)
                                && resumePicked.url.contains("sto.romsfast.com")
                                && untouchedCache != null && Ps2Chd.NAME.equals(untouchedCache.sourceName),
                        "runPrefetch keeps resuming a saved ROMSFUN partial file instead of clobbering it with cached Tier-0/1 mirror");

                DownloadQueue.deletePartialFile(c, autoRf.id);
                BackgroundRunner.putPrefetchedMirror(autoRf.key, cachedPs2);
                BackgroundRunner.ResolvedDirect freshPicked = BackgroundRunner.resolvePrefetchCandidate(
                        c, new Net(new Checks.Fake()), sp, autoRf, DownloadQueue.partialFile(c, autoRf.id), new AtomicBoolean());
                t.ok(freshPicked != null && Ps2Chd.NAME.equals(freshPicked.sourceName),
                        "runPrefetch upgrades a fresh unpinned Tier-2 entry to a cached Tier-0/1 mirror");

                BackgroundRunner.putPrefetchedMirror(pinnedRf.key, cachedPs2);
                Checks.Fake pinnedApi = new Checks.Fake(
                        reply(200, "text/html", rfPage),
                        reply(200, "text/html", rfVar),
                        reply(200, "application/json", rfTkt),
                        reply(200, "application/json", rfUrl));
                BackgroundRunner.ResolvedDirect pinnedPicked = BackgroundRunner.resolvePrefetchCandidate(
                        c, new Net(pinnedApi), sp, pinnedRf, DownloadQueue.partialFile(c, pinnedRf.id), new AtomicBoolean());
                BackgroundRunner.ResolvedDirect pinnedUntouched = BackgroundRunner.takePrefetchedMirror(pinnedRf.key);
                t.ok(pinnedPicked != null && "ROMSFUN".equals(pinnedPicked.sourceName)
                                && pinnedUntouched != null && Ps2Chd.NAME.equals(pinnedUntouched.sourceName),
                        "runPrefetch keeps a pinned Andere bestanden entry on its chosen source");
            } finally {
                DownloadQueue.deletePartialFile(c, autoRf.id);
                DownloadQueue.deletePartialFile(c, pinnedRf.id);
                BackgroundRunner.takePrefetchedMirror(autoRf.key);
            }

            // 7. resolveEntryDirectUrl honors pinned e.regio over global RegionPref + unified DownloadQueue romsource compat
            sp.edit().clear().putInt("regionPref", RegionPref.USA).commit();
            Catalog.Game hrEuGame = new HexRom.Offer("Super Mario 64 (Europe)", "N64", "super-mario-64", "", "Platform").game();
            hrEuGame.region = "Europe";
            hrEuGame.gekozen = true;
            DownloadQueue.Entry hrUnified = DownloadQueue.Entry.fromGame(hrEuGame, hrEuGame.title, hrEuGame.system,
                    hrEuGame.key(), DownloadMethod.AUTO, true, "");
            DownloadQueue.Entry hrLegacy = order("m-hr-leg", hrEuGame.key(), "hexrom", "super-mario-64", "", "", "");
            String hrDlHtml = "<a href=\"https://s2.hexrom.com/rom/n64/Super%20Mario%2064%20(USA).zip\">US</a>"
                    + "<a href=\"https://s2.hexrom.com/rom/n64/Super%20Mario%2064%20(Europe).zip\">EU</a>";
            BackgroundRunner.ResolvedDirect hrRes = BackgroundRunner.resolveEntryDirectUrl(
                    new Net(new Checks.Fake(reply(200, "text/html", hrDlHtml))), sp, hrUnified, new AtomicBoolean(), null);
            Catalog.Game hrRestored = hrUnified.toDisplayGame();
            t.ok("romsource".equals(hrUnified.kind) && RomSources.HEXROM.equals(hrUnified.arg1)
                            && !hrUnified.sameSource(hrLegacy)
                            && hrUnified.sameSource(DownloadQueue.Entry.fromJson(hrLegacy.toJson()
                                    .put("regio", RegionPref.EUROPE)))
                            && hrRestored.offer != null && hrRestored.hexrom != null
                            && hrRes.url.contains("(Europe).zip"),
                    "pinned Europe wins over USA, legacy bytes only reused for the same region");

            // 8. Mid-transfer expired signed URL (HTTP 403) with saved partial bytes refreshes link ONCE before failing over
            sp.edit().clear().putBoolean("unzip", true).putBoolean("on." + BlueRoms.ID, false).commit();
            DownloadQueue.Entry rfExpire = DownloadQueue.Entry.fromGame(rfGame, rfGame.title, rfGame.system,
                    rfGame.key(), DownloadMethod.AUTO, true, "");
            String rfUrlOld = "{\"success\":true,\"data\":{\"download_url\":\"https://sto.romsfast.com/PS2/gta-sa.zip?e=old\"}}";
            String rfUrlFresh = "{\"success\":true,\"data\":{\"download_url\":\"https://sto.romsfast.com/PS2/gta-sa.zip?e=fresh\"}}";
            try {
                partial(c, rfExpire.id, 500, "ROMSFUN");
                Checks.Fake expApi = new Checks.Fake(
                        reply(200, "text/html", rfPage),
                        reply(200, "text/html", rfVar),
                        reply(200, "application/json", rfTkt),
                        reply(200, "application/json", rfUrlOld),
                        reply(403, "text/plain", "expired token"),
                        reply(200, "text/html", rfPage),
                        reply(200, "text/html", rfVar),
                        reply(200, "application/json", rfTkt),
                        reply(200, "application/json", rfUrlFresh),
                        reply(503, "text/plain", "still busy"));
                Exception expCaught = null;
                try {
                    BackgroundRunner.executeEntryWith(c, new Net(expApi), sp, null, unlinked, fakeTree,
                            new BackgroundRunner.Active(rfExpire));
                } catch (Exception ex) {
                    expCaught = ex;
                }
                t.ok(expCaught instanceof Net.Problem && Net.message(expCaught).contains("503")
                                && expApi.urls.stream().anyMatch(u -> u.contains("?e=old"))
                                && expApi.urls.stream().anyMatch(u -> u.contains("?e=fresh")),
                        "mid-transfer HTTP 403 with saved partial bytes refreshes signed URL once before failing over");
            } finally {
                DownloadQueue.deletePartialFile(c, rfExpire.id);
            }

            // 9. Pinned BlueRoms ("Andere bestanden" -> BlueRoms): NEVER hijacked to direct mirrors (AUTO or DIRECT),
            //    shows TorBox badge immediately, leaves cached direct mirror untouched, goes straight to BlueRoms -> TorBox!
            sp.edit().clear().putBoolean("unzip", true)
                    .putBoolean("on." + BlueRoms.ID, true)
                    .putBoolean("on." + RomsFun.ID, true)
                    .putBoolean("on." + ConsoleRoms.ID, true)
                    .putBoolean("on." + Ps2Chd.ID, true).commit();
            Catalog.Game bluePicked = new BlueRoms.Offer("Grand Theft Auto: San Andreas", "PS2",
                    BlueRomsChecks.GBA_TOKEN, "ps2/gta-sa", "", "", "", 0L).game();
            bluePicked.gekozen = true;
            BackgroundRunner.ResolvedDirect cachedCr = new BackgroundRunner.ResolvedDirect(
                    "https://downloads.consoleroms.com/roms/gta-sa.zip", "gta-sa.zip", ConsoleRoms.NAME);
            for (String mth : new String[] {DownloadMethod.AUTO, DownloadMethod.DIRECT}) {
                DownloadQueue.Entry pinnedBlue = DownloadQueue.Entry.fromGame(bluePicked, bluePicked.title,
                        bluePicked.system, bluePicked.key(), mth, true, "");
                BackgroundRunner.Active pbCur = new BackgroundRunner.Active(pinnedBlue);
                boolean initBadgeOk = "TorBox".equals(pbCur.methodBadge);
                BackgroundRunner.putPrefetchedMirror(pinnedBlue.key, cachedCr);
                Checks.Fake pbApi = new Checks.Fake(
                        BlueRomsChecks.html(blueMag),
                        reply(500, "application/json", "{\"success\":false,\"error\":\"TORBOX_REACHED\"}"));
                Exception pbCaught = null;
                try {
                    BackgroundRunner.executeEntryWith(c, new Net(pbApi), sp, null, linked, fakeTree, pbCur);
                } catch (Exception ex) {
                    pbCaught = ex;
                } finally {
                    DownloadQueue.deletePartialFile(c, pinnedBlue.id);
                }
                BackgroundRunner.ResolvedDirect keptMirror = BackgroundRunner.takePrefetchedMirror(pinnedBlue.key);
                t.ok(pinnedBlue.pinned && initBadgeOk
                                && pbCaught instanceof Net.Problem
                                && "TorBox".equals(pbCur.methodBadge) && BlueRoms.NAME.equals(pbCur.sourceUsed)
                                && pbApi.urls.size() == 2
                                && pbApi.urls.get(0).contains(BlueRomsChecks.GBA_TOKEN)
                                && pbApi.urls.get(1).contains("torrents/createtorrent")
                                && pbApi.urls.stream().noneMatch(u -> u.contains("consoleroms")
                                        || u.contains("romsfun") || u.contains("ps2chd") || u.contains("webdl"))
                                && keptMirror != null && ConsoleRoms.NAME.equals(keptMirror.sourceName),
                        "pinned BlueRoms (" + mth + ") goes straight to BlueRoms magnet + TorBox without direct mirror hijack");
            }

            // 10. Pinned BlueRoms without linked TorBox fails cleanly with Dutch TorBox prompt and ZERO HTTP calls
            for (String mth : new String[] {DownloadMethod.AUTO, DownloadMethod.DIRECT}) {
                DownloadQueue.Entry pinnedBlueNoTb = DownloadQueue.Entry.fromGame(bluePicked, bluePicked.title,
                        bluePicked.system, bluePicked.key(), mth, true, "");
                BackgroundRunner.Active noTbCur = new BackgroundRunner.Active(pinnedBlueNoTb);
                BackgroundRunner.putPrefetchedMirror(pinnedBlueNoTb.key, cachedCr);
                Checks.Fake zeroApi = new Checks.Fake();
                Exception noTbCaught = null;
                try {
                    BackgroundRunner.executeEntryWith(c, new Net(zeroApi), sp, null, unlinked, fakeTree, noTbCur);
                } catch (Exception ex) {
                    noTbCaught = ex;
                } finally {
                    DownloadQueue.deletePartialFile(c, pinnedBlueNoTb.id);
                }
                BackgroundRunner.ResolvedDirect untouched = BackgroundRunner.takePrefetchedMirror(pinnedBlueNoTb.key);
                String noTbMsg = noTbCaught == null ? "" : Net.message(noTbCaught);
                t.ok(noTbCaught instanceof Net.Problem
                                && noTbMsg.contains("Koppel eerst TorBox") && noTbMsg.contains(BlueRoms.NAME)
                                && zeroApi.urls.isEmpty()
                                && "TorBox".equals(noTbCur.methodBadge) && BlueRoms.NAME.equals(noTbCur.sourceUsed)
                                && untouched != null && ConsoleRoms.NAME.equals(untouched.sourceName),
                        "pinned BlueRoms (" + mth + ") without TorBox fails cleanly with zero HTTP calls (got=" + noTbMsg + ")");
            }

            // 11. Pinned direct source (ROMSFUN) NEVER fails over to backup mirrors, TorBox reserve, or cached mirrors
            try {
                BackgroundRunner.putPrefetchedMirror(pinnedRf.key, cachedPs2);
                Checks.Fake pinnedRfApi = new Checks.Fake(
                        reply(200, "text/html", rfPage),
                        reply(200, "text/html", rfVar),
                        reply(200, "application/json", rfTkt),
                        reply(200, "application/json", rfUrl),
                        reply(503, "text/plain", "overloaded"));
                BackgroundRunner.Active prfCur = new BackgroundRunner.Active(pinnedRf);
                Exception prfCaught = null;
                try {
                    BackgroundRunner.executeEntryWith(c, new Net(pinnedRfApi), sp, null, linked, fakeTree, prfCur);
                } catch (Exception ex) {
                    prfCaught = ex;
                }
                BackgroundRunner.ResolvedDirect prfKept = BackgroundRunner.takePrefetchedMirror(pinnedRf.key);
                String prfMsg = prfCaught == null ? "" : Net.message(prfCaught);
                t.ok(prfCaught instanceof Net.Problem && prfMsg.contains("503")
                                && "Direct Turbo".equals(prfCur.methodBadge) && "ROMSFUN".equals(prfCur.sourceUsed)
                                && pinnedRfApi.urls.stream().noneMatch(u -> u.contains("torbox.app")
                                        || u.contains("blueroms") || u.contains("ps2chd") || u.contains("consoleroms"))
                                && prfKept != null && Ps2Chd.NAME.equals(prfKept.sourceName),
                        "pinned ROMSFUN never fails over to BlueRoms/TorBox or backup mirrors on HTTP 503 (got=" + prfMsg + ")");
            } finally {
                DownloadQueue.deletePartialFile(c, pinnedRf.id);
                BackgroundRunner.takePrefetchedMirror(pinnedRf.key);
            }

            // 12. resolvePrefetchCandidate returns null for pinned BlueRoms without consuming cache or hitting network,
            //     and pinned ROMSFUN ignores foreign saved partial source (bron=PS2 CHD) instead of switching back to PS2 CHD
            DownloadQueue.Entry pinnedBluePf = DownloadQueue.Entry.fromGame(bluePicked, bluePicked.title,
                    bluePicked.system, bluePicked.key(), DownloadMethod.AUTO, true, "");
            try {
                BackgroundRunner.putPrefetchedMirror(pinnedBluePf.key, cachedPs2);
                Checks.Fake pfZeroApi = new Checks.Fake();
                BackgroundRunner.ResolvedDirect bluePfRes = BackgroundRunner.resolvePrefetchCandidate(
                        c, new Net(pfZeroApi), sp, pinnedBluePf, DownloadQueue.partialFile(c, pinnedBluePf.id),
                        new AtomicBoolean());
                BackgroundRunner.ResolvedDirect bluePfKept = BackgroundRunner.takePrefetchedMirror(pinnedBluePf.key);
                t.ok(bluePfRes == null && pfZeroApi.urls.isEmpty()
                                && bluePfKept != null && Ps2Chd.NAME.equals(bluePfKept.sourceName),
                        "resolvePrefetchCandidate returns null for pinned BlueRoms without consuming cached mirror");

                File foreignPart = partial(c, pinnedRf.id, 500, Ps2Chd.NAME);
                Checks.Fake rfOnlyApi = new Checks.Fake(
                        reply(200, "text/html", rfPage),
                        reply(200, "text/html", rfVar),
                        reply(200, "application/json", rfTkt),
                        reply(200, "application/json", rfUrl));
                BackgroundRunner.ResolvedDirect rfPfRes = BackgroundRunner.resolvePrefetchCandidate(
                        c, new Net(rfOnlyApi), sp, pinnedRf, foreignPart, new AtomicBoolean());
                t.ok(rfPfRes != null && "ROMSFUN".equals(rfPfRes.sourceName)
                                && rfOnlyApi.urls.stream().noneMatch(u -> u.contains("ps2chd")),
                        "resolvePrefetchCandidate on pinned ROMSFUN ignores foreign PS2 CHD partial instead of hijacking");
            } finally {
                DownloadQueue.deletePartialFile(c, pinnedBluePf.id);
                DownloadQueue.deletePartialFile(c, pinnedRf.id);
                BackgroundRunner.takePrefetchedMirror(pinnedBluePf.key);
            }

            // 13. DownloadQueue.Entry preserves pinned across JSON, pause, id swap, TorBox ref, and display round-trip;
            //     unpinned BlueRoms still follows DownloadMethod.shortBadge (AUTO -> Automatisch, DIRECT -> Direct Turbo)
            DownloadQueue.Entry jsonRound = DownloadQueue.Entry.fromJson(pinnedBluePf.toJson());
            DownloadQueue.Entry pausedPin = jsonRound.withPaused(true, 123L);
            DownloadQueue.Entry idPin = pausedPin.withId("pin-new-id");
            DownloadQueue.Entry refPin = idPin.withTorBoxRef(new Box.Ref(false, false, 77L));
            bluePicked.gekozen = false;
            DownloadQueue.Entry unpinnedBlueAuto = DownloadQueue.Entry.fromGame(bluePicked, bluePicked.title,
                    bluePicked.system, bluePicked.key(), DownloadMethod.AUTO, true, "");
            DownloadQueue.Entry unpinnedBlueDirect = DownloadQueue.Entry.fromGame(bluePicked, bluePicked.title,
                    bluePicked.system, bluePicked.key(), DownloadMethod.DIRECT, true, "");
            t.ok(jsonRound.pinned && pausedPin.pinned && idPin.pinned && refPin.pinned
                            && jsonRound.toDisplayGame().gekozen
                            && !unpinnedBlueAuto.pinned && !unpinnedBlueDirect.pinned
                            && "Automatisch".equals(new BackgroundRunner.Active(unpinnedBlueAuto).methodBadge)
                            && "Direct Turbo".equals(new BackgroundRunner.Active(unpinnedBlueDirect).methodBadge),
                    "DownloadQueue.Entry preserves pinned across all transforms and keeps unpinned BlueRoms method badge");
        } finally {
            sp.edit().clear().commit();
            restore(deck, "downloadQueueV2", origQueue);
        }
    }

    private void builtInSources(Context c) throws Exception {
        SharedPreferences sp = c.getSharedPreferences("motor-builtins", Context.MODE_PRIVATE);
        try {
            // 1. All 10 built-in RomSources specs registered with unique types/badges and exact speed tiers
            Set<String> seenTypes = new HashSet<>(), seenBadges = new HashSet<>();
            int prevPrio = -1;
            boolean monotonicPrio = true, noneRetired = true;
            for (RomSources.Spec s : RomSources.SPECS) {
                seenTypes.add(s.type);
                seenBadges.add(s.badge);
                if (s.priority <= prevPrio)
                    monotonicPrio = false;
                if (Catalog.RETIRED_BUILTIN.contains(s.type))
                    noneRetired = false;
                prevPrio = s.priority;
            }
            RomSources.Spec edgeSpec = RomSources.SPEC_BY_TYPE.get(EdgeEmu.TYPE);
            RomSources.Spec rpSpec = RomSources.SPEC_BY_TYPE.get(RomsPure.TYPE);
            RomSources.Spec mdkSpec = RomSources.SPEC_BY_TYPE.get(MdkArcade.TYPE);
            t.ok(RomSources.SPECS.size() == 10 && seenTypes.size() == 10 && seenBadges.size() == 10
                            && monotonicPrio && noneRetired
                            && edgeSpec != null && edgeSpec.direct && edgeSpec.speedTier == RomSources.TIER_FAST
                            && edgeSpec.referer.isEmpty() && edgeSpec.maxStreams == 4
                            && rpSpec != null && rpSpec.direct && rpSpec.speedTier == RomSources.TIER_SLOW
                            && RomsPure.REFERER.equals(rpSpec.referer) && rpSpec.maxStreams == 4
                            && mdkSpec != null && mdkSpec.direct && mdkSpec.speedTier == RomSources.TIER_FAST
                            && mdkSpec.referer.isEmpty() && mdkSpec.maxStreams == 2
                            && !RomSources.is("user:11223344"),
                    "RomSources registers all 10 built-in specs with unique badges, priorities, referer & maxStreams");

            // 2. resolveDownloadDetailed plumbs exact referer & maxStreams for EdgeEmu, RomsPure, and MdkArcade
            Catalog.Game edgeGame = new RomSources.Offer(EdgeEmu.TYPE, "Metroid Fusion", "GBA",
                    "nintendo-gameboy-advance/Metroid Fusion (USA).zip",
                    "https://edgeemu.net/download/nintendo-gameboy-advance/Metroid%20Fusion%20(USA).zip",
                    6_000_000L, "Metroid Fusion (USA).zip", "", "USA", "", "", "", "", "").game();
            RomSources.ResolvedDownload edgeRd = RomSources.resolveDownloadDetailed(
                    new Net(new Checks.Fake()), edgeGame, RegionPref.AUTO, null, null);

            Catalog.Game rpGame = new RomSources.Offer(RomsPure.TYPE, "Metroid Fusion", "GBA",
                    "id:42|/roms/nintendo-game-boy-advance/metroid-fusion/", "",
                    6_000_000L, "", "", "USA", "", "", "", "", "").game();
            Checks.Fake rpResolveFake = new Checks.Fake(
                    reply(200, "text/html", "<a href='/download/metroid-fusion-42'>Files</a>"),
                    reply(200, "text/html", "<a href='/download/metroid-fusion-42/3'>Metroid Fusion (USA)</a>"),
                    reply(200, "application/json", "{\"success\":true,\"data\":{\"nonce\":\"abc123\"}}"),
                    reply(200, "application/json",
                            "{\"success\":true,\"data\":{\"url\":\"https://statics.romsfun.com/roms/gba/Metroid Fusion (USA).zip\"}}"));
            RomSources.ResolvedDownload rpRd = RomSources.resolveDownloadDetailed(
                    new Net(rpResolveFake), rpGame, RegionPref.AUTO, null, null);

            Catalog.Game mdkGame = new RomSources.Offer(MdkArcade.TYPE, "Metal Slug", "MAME",
                    "mslug", "", 13_000_000L, "mslug.zip", "", "World", "", "", "", "", "").game();
            Checks.Fake mdkResolveFake = new Checks.Fake(
                    reply(200, "text/html",
                            "<html><a href=\"/download/split/mslug.zip\">Download mslug.zip</a></html>"));
            RomSources.ResolvedDownload mdkRd = RomSources.resolveDownloadDetailed(
                    new Net(mdkResolveFake), mdkGame, RegionPref.AUTO, null, null);

            t.ok(edgeRd.url.equals("https://edgeemu.net/download/nintendo-gameboy-advance/Metroid%20Fusion%20(USA).zip")
                            && edgeRd.referer.isEmpty() && edgeRd.maxStreams == 4
                            && rpRd.url.equals("https://statics.romsfun.com/roms/gba/Metroid%20Fusion%20(USA).zip")
                            && RomsPure.REFERER.equals(rpRd.referer) && rpRd.maxStreams == 4
                            && "Metroid Fusion (USA).zip".equals(rpRd.fileName)
                            && rpResolveFake.forms.get(3).contains("index=3")
                            && mdkRd.url.equals("https://mdk.cab/download/split/mslug.zip")
                            && mdkRd.referer.isEmpty() && mdkRd.maxStreams == 2
                            && "mslug.zip".equals(mdkRd.fileName),
                    "resolveDownloadDetailed preserves exact URL, fileName, referer & maxStreams for all 3 new built-in sources");

            // 3. browseMany stays polite on unfiltered Home ("Alles"): samples 1 console (no multi-bucket hammering)
            EdgeEmu.trimCache();
            Checks.Fake politeEdge = new Checks.Fake(
                    reply(200, "text/html",
                            "<details><summary>Metroid Fusion (USA)</summary>"
                                    + "<a href=\"/download/nintendo-gameboy-advance/Metroid%20Fusion%20(USA).zip\">Download</a>"
                                    + " (<span>6.0 MB</span>)</details>"));
            List<Catalog.Game> homeEdge = RomSources.browseMany(new Net(politeEdge), EdgeEmu.TYPE, "",
                    Arrays.asList("GBA", "SNES", "NES", "N64"), 1, null);
            t.ok(politeEdge.urls.size() == 1 && homeEdge.size() == 1,
                    "RomSources.browseMany keeps unfiltered Home polite for EdgeEmu (1 request, got="
                            + politeEdge.urls.size() + ")");

            // 4. cleanupLegacyUserSources removes stale 0.9.0.8/0.9.0.9 custom-source prefs and keeps built-in toggles
            sp.edit().clear()
                    .putString("userSourcesV1", "[{\"id\":\"user:1234\"}]")
                    .putString("user_sources_v1", "[]")
                    .putBoolean("on.user:1234:", true)
                    .putBoolean("on.usr_legacy", false)
                    .putBoolean("on.edge:old", true)
                    .putBoolean("on." + EdgeEmu.ID, false)
                    .putBoolean("on." + RomsPure.ID, true)
                    .putBoolean("on." + MdkArcade.ID, false)
                    .putBoolean("on." + RomSources.id(RomSources.ROMSFUN), true)
                    .putBoolean("unzip", false)
                    .commit();
            RomSources.cleanupLegacyUserSources(sp);
            t.ok(!sp.contains("userSourcesV1") && !sp.contains("user_sources_v1")
                            && !sp.contains("on.user:1234:") && !sp.contains("on.usr_legacy")
                            && !sp.contains("on.edge:old")
                            && sp.contains("on." + EdgeEmu.ID) && !sp.getBoolean("on." + EdgeEmu.ID, true)
                            && sp.getBoolean("on." + RomsPure.ID, false)
                            && sp.contains("on." + MdkArcade.ID) && !sp.getBoolean("on." + MdkArcade.ID, true)
                            && sp.getBoolean("on." + RomSources.id(RomSources.ROMSFUN), false)
                            && !sp.getBoolean("unzip", true),
                    "RomSources.cleanupLegacyUserSources strips stale custom-source prefs while preserving all 10 built-in toggles");

            // 5. Tier classification & pinned Andere bestanden invariants across new built-in sources
            DownloadQueue.Entry edgeEntry = DownloadQueue.Entry.fromGame(edgeGame, edgeGame.title, "GBA",
                    edgeGame.key(), DownloadMethod.AUTO, true, "");
            DownloadQueue.Entry mdkEntry = DownloadQueue.Entry.fromGame(mdkGame, mdkGame.title, "MAME",
                    mdkGame.key(), DownloadMethod.AUTO, true, "");
            rpGame.gekozen = false;
            DownloadQueue.Entry rpUnpinned = DownloadQueue.Entry.fromGame(rpGame, rpGame.title, "GBA",
                    rpGame.key(), DownloadMethod.AUTO, true, "");
            rpGame.gekozen = true;
            DownloadQueue.Entry rpPinned = DownloadQueue.Entry.fromGame(rpGame, rpGame.title, "GBA",
                    rpGame.key(), DownloadMethod.AUTO, true, "");
            t.ok(!BackgroundRunner.isTier2DirectEntry(edgeEntry)
                            && !BackgroundRunner.isTier2DirectEntry(mdkEntry)
                            && BackgroundRunner.isTier2DirectEntry(rpUnpinned)
                            && BackgroundRunner.shouldUpgradeTier2(rpUnpinned, "")
                            && rpPinned.pinned
                            && !BackgroundRunner.shouldUpgradeTier2(rpPinned, ""),
                    "EdgeEmu/MdkArcade are Tier-1 fast, RomsPure is Tier-2 and strictly respects pinned Andere bestanden");
        } finally {
            sp.edit().clear().commit();
            EdgeEmu.trimCache();
            RomsPure.trimCache();
            MdkArcade.trimCache();
        }
    }
}
