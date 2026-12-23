package nl.duodeck;

import static nl.duodeck.Net.*;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;

/**
 * Activity-independent autonomous background download & multi-game queue runner.
 * Runs inside Android's User-Initiated Data Transfer JobService (Transfer, stopWithTask=false)
 * with PARTIAL_WAKE_LOCK + WifiLock so downloads, cloud polling, .zip/.7z extraction, and
 * queue advancement continue uninterrupted when going Home or swiping DuoShop away from Recents!
 */
final class BackgroundRunner {
    static final int JOB_ID = 66223;
    static final int NOTIF_ID = 66224;
    static final int DONE_BASE_ID = 66300;

    static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    static final ExecutorService MIRROR_POOL = Executors.newFixedThreadPool(4);
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    static volatile Active active;
    static volatile boolean running;
    static volatile Net overrideNet; // Only used in instrumentation tests with synthetic transport

    static final class Active {
        final DownloadQueue.Entry entry;
        final Catalog.Game displayGame;
        final String runId = UUID.randomUUID().toString();
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        volatile String phase = "Voorbereiden";
        volatile String methodBadge;
        volatile String sourceUsed;
        volatile String fileName;
        volatile String detailLine = "";
        volatile int progress;
        volatile long doneBytes, totalBytes, speedBps;
        volatile int seeds = -1, peers = -1;
        volatile long cloudSpeed;
        volatile Reply openStream;
        volatile boolean committing;
        long lastNotifMs, speedStartMs, speedStartBytes;

        Active(DownloadQueue.Entry e) {
            entry = e;
            displayGame = e.toDisplayGame();
            methodBadge = DownloadMethod.shortBadge(e.method);
            sourceUsed = e.source;
            fileName = e.expectedFile;
            totalBytes = e.expectedBytes;
        }

        String summaryLine() {
            StringBuilder sb = new StringBuilder(phase);
            if (progress > 0 || "Downloaden".equals(phase) || "Uitpakken".equals(phase))
                sb.append("  ").append(progress).append(" %");
            if (totalBytes >= 100_000L && doneBytes > 0 && "Downloaden".equals(phase)) {
                String d = Main.size(doneBytes).replaceFirst("^[\\s·]+", "");
                String tot = Main.size(totalBytes).replaceFirst("^[\\s·]+", "");
                sb.append("  ·  ").append(d).append(" / ").append(tot);
            }
            String sp = Transfer.Task.formatSpeed(speedBps);
            if (!sp.isEmpty() && ("Downloaden".equals(phase) || "Uitpakken".equals(phase)))
                sb.append("  ·  ").append(sp);
            return sb.toString();
        }
    }

    static boolean isRunning() {
        return running || active != null;
    }

    static boolean isActiveKey(String key) {
        Active a = active;
        return a != null && key != null && key.equals(a.entry.key);
    }

    /** Adds an entry to the persistent queue and starts the background UIDT engine if idle. */
    static int enqueue(Context context, DownloadQueue.Entry entry, Net netForTests) {
        Context app = context.getApplicationContext();
        if (netForTests != null && netForTests.transport != Net.HTTPS)
            overrideNet = netForTests;
        int pos = DownloadQueue.add(app, entry);
        boolean busy = isRunning() || Transfer.current != null
                || (Main.live != null && Main.live.job != null);
        if (!busy) {
            pump(app);
        } else {
            refreshNotification(app, null, null);
            notifyUi();
        }
        return pos;
    }

    /** Ensures the background queue runner is scheduled whenever pending items exist. */
    static synchronized void pump(Context context) {
        Context app = context.getApplicationContext();
        if (running || active != null || Transfer.current != null)
            return;
        if (Main.live != null && Main.live.job != null)
            return;
        if (DownloadQueue.size(app) == 0)
            return;
        running = true;
        Transfer.ensureChannels(app);
        // Primary foreground anchor across Android 11–16: DownloadService (dataSync, stopWithTask=false)
        // Guarantees ONE crisp notification and survives offline 4+ GB .7z extraction + swipe-away without UIDT timeouts.
        if (DownloadService.start(app)) {
            startOnWorker(app, null, null);
            return;
        }
        // Fallback when cold-started in background on API 34+ where FGS launch is restricted: use UIDT JobService!
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                PersistableBundle extras = new PersistableBundle();
                extras.putBoolean("queue", true);
                List<DownloadQueue.Entry> all = DownloadQueue.all(app);
                long est = all.isEmpty() || all.get(0).expectedBytes <= 0
                        ? 50L * 1024L * 1024L : all.get(0).expectedBytes;
                JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(app, Transfer.class))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setEstimatedNetworkBytes(est, JobInfo.NETWORK_BYTES_UNKNOWN)
                        .setExtras(extras)
                        .setUserInitiated(true)
                        .build();
                int res = app.getSystemService(JobScheduler.class).schedule(job);
                if (res == JobScheduler.RESULT_SUCCESS)
                    return;
            } catch (Exception ignored) {
            }
        }
        startOnWorker(app, null, null);
    }

    /** Called by Transfer.onStartJob when our UIDT JobService launches! */
    static void onJobStarted(Transfer service, JobParameters params) {
        startOnWorker(service.getApplicationContext(), service, params);
    }

    /** Stops ONLY the currently running item (or entire queue if stopAll=true). */
    static void stopActive(Context context, boolean stopAll) {
        Context app = context.getApplicationContext();
        if (stopAll)
            DownloadQueue.clear(app);
        Active cur = active;
        if (cur != null && !cur.committing) {
            cur.cancelFlag.set(true);
            Reply r = cur.openStream;
            if (r != null) {
                new Thread(() -> {
                    try {
                        r.close();
                    } catch (Exception ignored) {
                    }
                }, "StopBgStream").start();
            }
        }
        if (stopAll && !isRunning()) {
            cancelNotification(app);
            notifyUi();
        }
    }

    private static void startOnWorker(Context app, Transfer service, JobParameters params) {
        running = true;
        WORKER.execute(() -> {
            PowerManager.WakeLock wakeLock = null;
            WifiManager.WifiLock wifiLock = null;
            int completedCount = 0;
            String lastCompletedTitle = "";
            try {
                try {
                    PowerManager pm = app.getSystemService(PowerManager.class);
                    if (pm != null) {
                        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DuoShop:DownloadWake");
                        wakeLock.setReferenceCounted(false);
                        wakeLock.acquire(4L * 60L * 60L * 1000L);
                    }
                } catch (Exception ignored) {
                }
                try {
                    WifiManager wm = app.getSystemService(WifiManager.class);
                    if (wm != null) {
                        int mode = Build.VERSION.SDK_INT >= 29
                                ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                        wifiLock = wm.createWifiLock(mode, "DuoShop:DownloadWifi");
                        wifiLock.setReferenceCounted(false);
                        wifiLock.acquire();
                    }
                } catch (Exception ignored) {
                }

                Net net = overrideNet != null ? overrideNet : new Net(Net.HTTPS);
                net.prefs = Transfer.prefs(app);

                while (true) {
                    DownloadQueue.Entry next = DownloadQueue.popNext(app);
                    if (next == null)
                        break;
                    Active cur = new Active(next);
                    active = cur;
                    refreshNotification(app, service, params);
                    notifyUi();
                    try {
                        Archives.Saved saved = executeEntry(app, net, cur, service, params);
                        recordSuccess(app, cur, saved);
                        completedCount++;
                        lastCompletedTitle = cur.entry.title;
                        notifyItemDone(app, cur, saved);
                    } catch (Exception e) {
                        if (!cur.cancelFlag.get()) {
                            String why = message(e);
                            notifyItemFailed(app, cur, why);
                            MAIN.post(() -> {
                                Main m = Main.live;
                                if (m != null)
                                    m.toast(cur.entry.title + ": " + why);
                            });
                        }
                    } finally {
                        active = null;
                        notifyUi();
                    }
                }
                if (completedCount > 1)
                    notifyBatchDone(app, completedCount, lastCompletedTitle);
            } finally {
                running = false;
                active = null;
                overrideNet = null;
                if (wifiLock != null) {
                    try {
                        if (wifiLock.isHeld()) wifiLock.release();
                    } catch (Exception ignored) {
                    }
                }
                if (wakeLock != null) {
                    try {
                        if (wakeLock.isHeld()) wakeLock.release();
                    } catch (Exception ignored) {
                    }
                }
                cancelNotification(app);
                if (Transfer.current == null && DownloadQueue.size(app) == 0)
                    DownloadService.stop(app);
                if (service != null && params != null) {
                    try {
                        service.jobFinished(params, false);
                    } catch (Exception ignored) {
                    }
                }
                notifyUi();
                // Re-check in case an entry was enqueued in the exact microsecond we finished!
                if (DownloadQueue.size(app) > 0)
                    MAIN.post(() -> pump(app));
            }
        });
    }

    private static Archives.Saved executeEntry(Context app, Net net, Active cur,
            Transfer service, JobParameters params) throws Exception {
        DownloadQueue.Entry e = cur.entry;
        SharedPreferences sp = Transfer.prefs(app);
        Vault vault = new Vault(app);
        checkCancel(cur);
        require(Systems.hasFolder(e.system), "Geen bekende systeemmap voor dit platform.");
        require(Systems.enabled(sp, e.system), "Dit platform staat uit. Kijk bij Zichtbare platformen.");
        Uri tree = Systems.destination(app, sp, e.system);

        Files.Progress prog = makeProgress(app, cur, service, params);

        String method = e.method;
        if (method == null || method.isEmpty())
            method = DownloadMethod.current(sp);

        // 1. Personal TorBox library reference -> always TorBox
        if ("torbox_ref".equals(e.kind) && e.refId > 0) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxRef(app, net, vault, sp, tree, cur,
                    new Box.Ref(e.refWeb, e.refNews, e.refId), prog);
        }

        // 2. Direct ROM site entries (HexRom, ConsoleROMs, Retrostic, PS2 CHD, direct HTTPS URL)
        boolean isDirectKind = "hexrom".equals(e.kind) || "consoleroms".equals(e.kind)
                || "retrostic".equals(e.kind) || "ps2chd".equals(e.kind)
                || ("direct".equals(e.kind) && e.link.startsWith("https://"));

        if (isDirectKind) {
            updatePhase(app, cur, "Downloadlink ophalen…", service, params);
            ResolvedDirect resolved = resolveEntryDirectUrl(net, e);
            cur.fileName = resolved.fileName;
            if (DownloadMethod.AUTO.equals(method) || DownloadMethod.DIRECT.equals(method)) {
                cur.methodBadge = "Direct Turbo";
                return transferDirectUrl(app, net, sp, tree, cur, resolved.url, resolved.fileName,
                        false, prog);
            }
            if (DownloadMethod.TORBOX.equals(method)) {
                cur.methodBadge = "TorBox";
                return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, resolved.url, prog);
            }
            if (DownloadMethod.REAL_DEBRID.equals(method)) {
                cur.methodBadge = "Real-Debrid";
                return runViaRealDebrid(app, net, vault, sp, tree, cur, resolved.url, false, prog);
            }
            if (DownloadMethod.ALL_DEBRID.equals(method)) {
                cur.methodBadge = "AllDebrid";
                return runViaAllDebrid(app, net, vault, sp, tree, cur, resolved.url, false, prog);
            }
            cur.methodBadge = "Direct Turbo";
            return transferDirectUrl(app, net, sp, tree, cur, resolved.url, resolved.fileName, false, prog);
        }

        // 3. Magnet / BlueRoms entries -> Smart Multi-Engine Routing!
        if (DownloadMethod.DIRECT.equals(method)) {
            cur.methodBadge = "Direct Turbo";
            updatePhase(app, cur, "Directe spiegel zoeken…", service, params);
            ResolvedDirect mirror = findDirectMirror(app, net, sp, e.title, e.system);
            require(mirror != null,
                    "Geen directe spiegel gevonden voor " + e.title
                            + ". Schakel naar Automatisch of koppel TorBox / Real-Debrid.");
            cur.sourceUsed = mirror.sourceName;
            cur.fileName = mirror.fileName;
            return transferDirectUrl(app, net, sp, tree, cur, mirror.url, mirror.fileName, false, prog);
        }

        updatePhase(app, cur, "Magnet ophalen…", service, params);
        String magnet = resolveEntryMagnet(net, e);
        checkCancel(cur);

        if (DownloadMethod.TORBOX.equals(method)) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, magnet, prog);
        }
        if (DownloadMethod.REAL_DEBRID.equals(method)) {
            cur.methodBadge = "Real-Debrid";
            return runViaRealDebrid(app, net, vault, sp, tree, cur, magnet, true, prog);
        }
        if (DownloadMethod.ALL_DEBRID.equals(method)) {
            cur.methodBadge = "AllDebrid";
            return runViaAllDebrid(app, net, vault, sp, tree, cur, magnet, true, prog);
        }

        // AUTO MODE: Instant-First Smart Strategy!
        // Step A: If TorBox is linked and magnet is ALREADY CACHED -> instant TorBox CDN!
        boolean hasTb = vault.has(Vault.ACCOUNT);
        boolean hasRd = vault.has(Vault.REAL_DEBRID);
        boolean hasAd = vault.has(Vault.ALL_DEBRID);
        if (hasTb) {
            try {
                Box box = new Box(net, vault.get(Vault.ACCOUNT));
                Boolean hit = box.cached(magnet);
                if (Boolean.TRUE.equals(hit)) {
                    cur.methodBadge = "TorBox · Direct";
                    return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, magnet, prog);
                }
            } catch (Exception ignored) {
            }
        }
        // Step B: Not cached on TorBox (or no cloud linked) -> try fast Direct HTTPS mirror FIRST!
        if (net.transport == Net.HTTPS) {
            updatePhase(app, cur, "Snelle directe spiegel zoeken…", service, params);
            ResolvedDirect mirror = findDirectMirror(app, net, sp, e.title, e.system);
            if (mirror != null) {
                cur.methodBadge = "Direct Turbo";
                cur.sourceUsed = mirror.sourceName;
                cur.fileName = mirror.fileName;
                return transferDirectUrl(app, net, sp, tree, cur, mirror.url, mirror.fileName, false, prog);
            }
        }
        // Step C: No direct mirror found -> use linked cloud service (Real-Debrid -> TorBox -> AllDebrid)!
        if (hasRd) {
            cur.methodBadge = "Real-Debrid";
            return runViaRealDebrid(app, net, vault, sp, tree, cur, magnet, true, prog);
        }
        if (hasTb) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, magnet, prog);
        }
        if (hasAd) {
            cur.methodBadge = "AllDebrid";
            return runViaAllDebrid(app, net, vault, sp, tree, cur, magnet, true, prog);
        }
        throw new Problem("Geen directe spiegel gevonden. Koppel TorBox, Real-Debrid of AllDebrid bij Instellingen.");
    }

    static final class ResolvedDirect {
        final String url, fileName, sourceName;
        ResolvedDirect(String url, String fileName, String sourceName) {
            this.url = url;
            this.fileName = fileName;
            this.sourceName = sourceName;
        }
    }

    private static ResolvedDirect resolveEntryDirectUrl(Net net, DownloadQueue.Entry e) throws Exception {
        String url = e.link;
        String file = e.expectedFile;
        if ("hexrom".equals(e.kind) && !e.arg1.isEmpty()) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, HexRom.NAME);
            g.hexrom = new HexRom.Offer(e.title, e.system, e.arg1, e.picture, e.genre);
            url = HexRom.resolveDownload(net, g);
            if (!g.file.isEmpty()) file = g.file;
        } else if ("consoleroms".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, ConsoleRoms.NAME);
            g.consoleroms = new ConsoleRoms.Offer(e.title, e.system, e.arg1, e.arg2, e.picture);
            url = ConsoleRoms.resolveDownload(net, g);
            if (!g.file.isEmpty()) file = g.file;
        } else if ("retrostic".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, Retrostic.NAME);
            g.retrostic = new Retrostic.Offer(e.title, e.system, e.arg1, e.arg2, e.picture, "");
            url = Retrostic.resolveDownload(net, g);
        } else if ("ps2chd".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, Ps2Chd.NAME);
            g.ps2chd = new Ps2Chd.Offer(e.title, e.arg1, e.arg2, e.picture, e.expectedBytes);
            url = Ps2Chd.resolveDownload(net, g);
            if (!g.file.isEmpty()) file = g.file;
        }
        require(url != null && url.startsWith("https://"), "Geen directe downloadlink gevonden.");
        if (file == null || file.isEmpty()) {
            try {
                file = Files.safe(https(url).getPath());
            } catch (Exception ignored) {
                file = Files.safe(e.title + ".zip");
            }
        }
        return new ResolvedDirect(url, file, e.source);
    }

    private static String resolveEntryMagnet(Net net, DownloadQueue.Entry e) throws Exception {
        if (e.link != null && e.link.startsWith("magnet:"))
            return e.link;
        if ("blueroms".equals(e.kind)) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, BlueRoms.NAME);
            g.blue = new BlueRoms.Offer(e.title, e.system, e.arg2, e.arg1, e.picture, e.releaseDate,
                    e.score, e.expectedBytes);
            return BlueRoms.selected(net, g);
        }
        throw new Problem("Geen geldige magnet voor dit spel.");
    }

    /** Concurrently searches enabled fast direct HTTPS ROM mirrors (ConsoleROMs, PS2 CHD, Retrostic, HexRom). */
    static ResolvedDirect findDirectMirror(Context app, Net net, SharedPreferences sp,
            String title, String system) {
        String q = Store.searchQuery(title);
        if (q.isEmpty() || system == null || system.isEmpty())
            return null;
        Catalog.Game base = new Catalog.Game(title, system, "");
        // Order by verified live speed: ConsoleROMs (4 MB/s) -> PS2 CHD -> Retrostic (1.5 MB/s) -> HexRom (Turbo)
        List<Callable<ResolvedDirect>> tasks = new ArrayList<>();
        if (sp.getBoolean("on." + ConsoleRoms.ID, true) && ConsoleRoms.supported(system)) {
            tasks.add(() -> {
                for (Catalog.Game g : ConsoleRoms.fetch(net, q, system, 1)) {
                    if (Store.sameTitleMatch(base, g)) {
                        String u = ConsoleRoms.resolveDownload(net, g);
                        String fn = g.file.isEmpty() ? Files.safe(https(u).getPath()) : g.file;
                        return new ResolvedDirect(u, fn, ConsoleRoms.NAME);
                    }
                }
                return null;
            });
        }
        if (sp.getBoolean("on." + Ps2Chd.ID, true) && Ps2Chd.supported(system)) {
            tasks.add(() -> {
                for (Catalog.Game g : Ps2Chd.fetch(net, q, system, 1)) {
                    if (Store.sameTitleMatch(base, g)) {
                        String u = Ps2Chd.resolveDownload(net, g);
                        String fn = g.file.isEmpty() ? Files.safe(https(u).getPath()) : g.file;
                        return new ResolvedDirect(u, fn, Ps2Chd.NAME);
                    }
                }
                return null;
            });
        }
        if (sp.getBoolean("on." + Retrostic.ID, true) && Retrostic.supported(system)) {
            tasks.add(() -> {
                for (Catalog.Game g : Retrostic.fetch(net, q, system, 1)) {
                    if (Store.sameTitleMatch(base, g)) {
                        String u = Retrostic.resolveDownload(net, g);
                        String fn = Files.safe(https(u).getPath());
                        return new ResolvedDirect(u, fn, Retrostic.NAME);
                    }
                }
                return null;
            });
        }
        if (sp.getBoolean("on." + HexRom.ID, true) && HexRom.supported(system)) {
            tasks.add(() -> {
                for (Catalog.Game g : HexRom.fetch(net, q, system, 1)) {
                    if (Store.sameTitleMatch(base, g)) {
                        String u = HexRom.resolveDownload(net, g);
                        String fn = g.file.isEmpty() ? Files.safe(https(u).getPath()) : g.file;
                        return new ResolvedDirect(u, fn, HexRom.NAME);
                    }
                }
                return null;
            });
        }
        if (tasks.isEmpty())
            return null;
        List<Future<ResolvedDirect>> futs = new ArrayList<>();
        for (Callable<ResolvedDirect> t : tasks)
            futs.add(MIRROR_POOL.submit(() -> {
                try {
                    return t.call();
                } catch (Exception ignored) {
                    return null;
                }
            }));
        for (Future<ResolvedDirect> f : futs) {
            try {
                ResolvedDirect res = f.get(15, TimeUnit.SECONDS);
                if (res != null) {
                    for (Future<ResolvedDirect> other : futs)
                        if (other != f) other.cancel(true);
                    return res;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static Archives.Saved transferDirectUrl(Context app, Net net, SharedPreferences sp, Uri tree,
            Active cur, String url, String rawFileName, boolean allowCloudCdn, Files.Progress prog)
            throws Exception {
        checkCancel(cur);
        String name = Files.safe(rawFileName);
        if (name.isEmpty())
            name = Files.safe(https(url).getPath());
        cur.fileName = name;
        prog.phase("Downloaden");
        try (Reply r = DirectDownloader.open(app, net, url, allowCloudCdn, prog, cur.cancelFlag)) {
            cur.openStream = r;
            long size = r.size > 0 ? r.size : cur.entry.expectedBytes;
            if (size > 0)
                cur.totalBytes = size;
            Box.Item item = new Box.Item(new JSONObject()
                    .put("id", 0)
                    .put("name", name)
                    .put("size", Math.max(0L, size)));
            return saveStreamToSaf(app, sp, tree, cur, item, r, prog);
        } finally {
            cur.openStream = null;
        }
    }

    private static Archives.Saved runViaTorBoxSubmit(Context app, Net net, Vault vault,
            SharedPreferences sp, Uri tree, Active cur, String linkOrMagnet, Files.Progress prog)
            throws Exception {
        String key = vault.get(Vault.ACCOUNT);
        require(key != null, "Koppel eerst je TorBox-account bij Instellingen.");
        Box box = new Box(net, key);
        prog.phase("TorBox voorbereiden");
        Box.Ref ref = box.submit(linkOrMagnet, null);
        return runViaTorBoxRef(app, net, vault, sp, tree, cur, ref, prog);
    }

    private static Archives.Saved runViaTorBoxRef(Context app, Net net, Vault vault,
            SharedPreferences sp, Uri tree, Active cur, Box.Ref ref, Files.Progress prog)
            throws Exception {
        String key = vault.get(Vault.ACCOUNT);
        require(key != null, "Koppel eerst je TorBox-account bij Instellingen.");
        Box box = new Box(net, key);
        Box.State ready = null;
        int[] delays = {2000, 3000, 5000, 8000, 12000, 15000};
        for (int attempt = 0; attempt < 360; attempt++) {
            checkCancel(cur);
            Box.State st = box.state(ref);
            cur.seeds = st.seeds;
            cur.peers = st.peers;
            cur.cloudSpeed = st.speed;
            if (st.ready && !st.files.isEmpty()) {
                ready = st;
                break;
            }
            cur.phase = st.label;
            cur.progress = st.percent;
            prog.update(st.percent);
            long wait = delays[Math.min(attempt, delays.length - 1)];
            sleepCancelable(cur, wait);
        }
        require(ready != null && !ready.files.isEmpty(), "TorBox kon dit bestand niet gereedmaken.");
        Box.Item item = pickBestTorBoxItem(ready.files, cur.entry);
        require(item != null, "Geen passend spelbestand voor " + Systems.label(cur.entry.system) + ".");
        cur.fileName = item.name;
        cur.totalBytes = item.size;
        prog.phase("Downloaden");
        try (Reply r = box.open(ref, item)) {
            cur.openStream = r;
            return saveStreamToSaf(app, sp, tree, cur, item, r, prog);
        } finally {
            cur.openStream = null;
        }
    }

    private static Archives.Saved runViaRealDebrid(Context app, Net net, Vault vault,
            SharedPreferences sp, Uri tree, Active cur, String linkOrMagnet, boolean isMagnet,
            Files.Progress prog) throws Exception {
        String key = vault.get(Vault.REAL_DEBRID);
        require(key != null, "Koppel eerst je Real-Debrid API-token bij Instellingen.");
        RealDebrid rd = new RealDebrid(net, key);
        String hosterLink;
        if (isMagnet) {
            prog.phase("Real-Debrid voorbereiden");
            String id = rd.addMagnet(linkOrMagnet);
            RealDebrid.TorrentInfo info = null;
            int[] delays = {1500, 2500, 4000, 6000, 10000, 15000};
            for (int attempt = 0; attempt < 360; attempt++) {
                checkCancel(cur);
                info = rd.info(id);
                cur.seeds = info.seeders;
                cur.cloudSpeed = info.speed;
                require(!info.failed(), "Real-Debrid kon deze torrent niet verwerken (" + info.status + ").");
                if (info.needsSelection()) {
                    rd.selectFiles(id, RealDebrid.pickBestFileIds(info.files, cur.entry.system));
                    sleepCancelable(cur, 1200);
                    continue;
                }
                if (info.ready())
                    break;
                cur.phase = "Real-Debrid " + info.progress + " %";
                cur.progress = info.progress;
                prog.update(info.progress);
                sleepCancelable(cur, delays[Math.min(attempt, delays.length - 1)]);
            }
            require(info != null && info.ready(), "Real-Debrid taak duurde te lang.");
            hosterLink = info.links.get(0);
        } else {
            hosterLink = linkOrMagnet;
        }
        prog.phase("Link vrijgeven…");
        RealDebrid.Unrestricted un = rd.unrestrict(hosterLink);
        return transferDirectUrl(app, net, sp, tree, cur, un.downloadUrl, un.filename, true, prog);
    }

    private static Archives.Saved runViaAllDebrid(Context app, Net net, Vault vault,
            SharedPreferences sp, Uri tree, Active cur, String linkOrMagnet, boolean isMagnet,
            Files.Progress prog) throws Exception {
        String key = vault.get(Vault.ALL_DEBRID);
        require(key != null, "Koppel eerst je AllDebrid API-sleutel bij Instellingen.");
        AllDebrid ad = new AllDebrid(net, key);
        String hosterLink;
        if (isMagnet) {
            prog.phase("AllDebrid voorbereiden");
            long id = ad.uploadMagnet(linkOrMagnet);
            AllDebrid.MagnetStatus st = null;
            int[] delays = {1500, 2500, 4000, 6000, 10000, 15000};
            for (int attempt = 0; attempt < 360; attempt++) {
                checkCancel(cur);
                st = ad.status(id);
                cur.seeds = st.seeders;
                cur.cloudSpeed = st.speed;
                require(!st.failed(), "AllDebrid kon deze torrent niet verwerken (" + st.status + ").");
                if (st.ready())
                    break;
                cur.phase = "AllDebrid " + st.percent() + " %";
                cur.progress = st.percent();
                prog.update(st.percent());
                sleepCancelable(cur, delays[Math.min(attempt, delays.length - 1)]);
            }
            require(st != null && st.ready(), "AllDebrid taak duurde te lang.");
            AllDebrid.MagnetLink best = AllDebrid.pickBestLink(st.links, cur.entry.system);
            require(best != null, "Geen downloadlink ontvangen van AllDebrid.");
            hosterLink = best.link;
        } else {
            hosterLink = linkOrMagnet;
        }
        prog.phase("Link vrijgeven…");
        AllDebrid.Unlocked un = ad.unlock(hosterLink);
        return transferDirectUrl(app, net, sp, tree, cur, un.downloadUrl, un.filename, true, prog);
    }

    private static Box.Item pickBestTorBoxItem(List<Box.Item> files, DownloadQueue.Entry e) {
        List<Box.Item> fit = new ArrayList<>();
        for (Box.Item f : files)
            if (Systems.fits(e.system, f.name))
                fit.add(f);
        if (fit.isEmpty())
            return null;
        if (fit.size() == 1)
            return fit.get(0);
        if (!e.expectedFile.isEmpty()) {
            for (Box.Item f : fit)
                if (f.name.equalsIgnoreCase(e.expectedFile))
                    return f;
        }
        Catalog.Game target = new Catalog.Game(e.title, e.system, "");
        for (Box.Item f : fit)
            if (Store.sameName(target, new Catalog.Game(f.name, e.system, "")))
                return f;
        fit.sort((a, b) -> Long.compare(b.size, a.size));
        return fit.get(0);
    }

    private static Archives.Saved saveStreamToSaf(Context app, SharedPreferences sp, Uri tree,
            Active cur, Box.Item item, Reply r, Files.Progress prog) throws Exception {
        String system = cur.entry.system;
        boolean zip = Systems.ext(item.name).equals("zip");
        boolean sevenZ = Systems.ext(item.name).equals("7z");
        boolean archive = zip || sevenZ;
        boolean keep = Systems.keep(sp, system);
        if (!archive || keep)
            Files.checkDestination(app.getContentResolver(), tree, item);
        if (zip)
            require(item.size <= Archives.LIMIT, "ZIP groter dan 4 GiB.");
        if (sevenZ)
            require(item.size <= Archives.TOTAL, "7Z groter dan 8 GiB.");
        r.expectedSha1 = Transfer.downloadDigest(item.name, cur.entry.expectedSha1, cur.entry.romSha1);
        r.romSha1 = cur.entry.romSha1;
        checkCancel(cur);
        return zip ? Archives.unpack(app, tree, item, r, prog, system, keep)
                : sevenZ ? Archives.unpack7z(app, tree, item, r, prog, system, keep)
                : new Archives.Saved(Files.save(app.getContentResolver(), tree, item, r, prog),
                        item.name, item.size > 0 ? item.size : Math.max(0L, r.size));
    }

    private static void recordSuccess(Context app, Active cur, Archives.Saved saved) {
        SharedPreferences sp = Transfer.prefs(app);
        String system = cur.entry.system;
        String historyEntry = "Opgeslagen in " + Systems.path(sp, system) + "\n"
                + saved.name + Main.size(saved.size);
        JSONArray recent = new JSONArray();
        try {
            recent.put(new JSONObject()
                    .put("title", cur.entry.title)
                    .put("system", system)
                    .put("key", cur.entry.key)
                    .put("file", saved.name)
                    .put("size", saved.size)
                    .put("path", Systems.path(sp, system))
                    .put("picture", cur.entry.picture)
                    .put("source", cur.sourceUsed)
                    .put("score", cur.entry.score)
                    .put("genre", cur.entry.genre)
                    .put("date", cur.entry.releaseDate)
                    .put("method", cur.methodBadge)
                    .put("time", System.currentTimeMillis()));
            JSONArray prev = new JSONArray(sp.getString("historyList", "[]"));
            for (int i = 0; i < prev.length() && recent.length() < 25; i++)
                recent.put(prev.get(i));
        } catch (Exception ignored) {
        }
        SharedPreferences.Editor ed = sp.edit()
                .putString("history", historyEntry)
                .putString("historyList", recent.toString());
        if (!cur.entry.key.isEmpty())
            ed.putString("local:" + cur.entry.key, saved.record());
        ed.commit();
        MAIN.post(() -> {
            Main m = Main.live;
            if (m != null) {
                if (!cur.entry.key.isEmpty())
                    m.local.add(cur.entry.key);
                m.refreshLocal();
                m.playSfx(SoundEngine.FAV_ON);
                m.toast("Opgeslagen ✓  ·  " + saved.name);
                m.status();
            }
        });
    }

    private static Files.Progress makeProgress(Context app, Active cur, Transfer service, JobParameters params) {
        return new Files.Progress() {
            String marker;
            @Override
            public void check() throws InterruptedIOException {
                checkCancel(cur);
            }
            @Override
            public void prepare(Uri tree, String name) throws Exception {
                marker = "tmp:" + name;
                require(Transfer.prefs(app).edit().putString(marker, tree.toString()).commit(),
                        "Kan de download niet veilig voorbereiden.");
            }
            @Override
            public void complete() {
                if (marker != null)
                    Transfer.prefs(app).edit().remove(marker).apply();
            }
            @Override
            public void commit() throws Exception {
                check();
                cur.committing = true;
            }
            @Override
            public void phase(String s) throws Exception {
                cur.phase = s;
                cur.lastNotifMs = 0;
                cur.doneBytes = 0;
                cur.speedBps = 0;
                cur.speedStartMs = SystemClock.elapsedRealtime();
                cur.speedStartBytes = 0;
                update(0);
            }
            @Override
            public void transferred(long done, long total) throws Exception {
                cur.doneBytes = done;
                if (total > 0)
                    cur.totalBytes = total;
                long now = SystemClock.elapsedRealtime();
                if (cur.speedStartMs == 0) {
                    cur.speedStartMs = now;
                    cur.speedStartBytes = done;
                    return;
                }
                long dt = now - cur.speedStartMs;
                if (dt >= 700) {
                    cur.speedBps = Math.max(0L, (done - cur.speedStartBytes) * 1000L / dt);
                    if (dt >= 2500) {
                        cur.speedStartMs = now;
                        cur.speedStartBytes = done;
                    }
                }
            }
            @Override
            public int choose(List<String> games) throws Exception {
                if (games.isEmpty())
                    return -1;
                // When running unattended in background/swiped away, auto-pick the exact title match cleanly!
                Main m = Main.live;
                if (m == null || !m.active) {
                    Catalog.Game target = new Catalog.Game(cur.entry.title, cur.entry.system, "");
                    for (int i = 0; i < games.size(); i++)
                        if (Store.sameName(target, new Catalog.Game(games.get(i), cur.entry.system, "")))
                            return i;
                    return 0;
                }
                phase("Kies één spel");
                CompletableFuture<Integer> answer = new CompletableFuture<>();
                MAIN.post(() -> {
                    Main live = Main.live;
                    if (live == null || !live.active || cur.cancelFlag.get()) {
                        answer.complete(0);
                        return;
                    }
                    AlertDialog dialog = live.show(live.dialog("Archief   ·   " + cur.entry.system)
                                    .setAdapter(live.sheets.rows(games, false), (d, i) -> answer.complete(i))
                                    .setNegativeButton("Annuleren", (d, i) -> answer.complete(-1)),
                            false);
                    dialog.setOnCancelListener(d -> answer.complete(-1));
                    answer.whenComplete((v, err) -> MAIN.post(() -> {
                        if (dialog.isShowing())
                            dialog.dismiss();
                    }));
                });
                try {
                    for (int n = 0; n < 300; n++) {
                        check();
                        try {
                            return answer.get(500, TimeUnit.MILLISECONDS);
                        } catch (TimeoutException ignored) {
                        }
                    }
                    return 0;
                } finally {
                    answer.complete(0);
                    phase("Uitpakken");
                }
            }
            @Override
            public void update(int pct) throws Exception {
                check();
                long now = SystemClock.elapsedRealtime();
                if (now - cur.lastNotifMs < 350 && pct < 100 && pct > 0)
                    return;
                cur.lastNotifMs = now;
                cur.progress = pct;
                refreshNotification(app, service, params);
                notifyUi();
            }
        };
    }

    private static void updatePhase(Context app, Active cur, String phase,
            Transfer service, JobParameters params) {
        cur.phase = phase;
        cur.lastNotifMs = 0;
        refreshNotification(app, service, params);
        notifyUi();
    }

    private static void checkCancel(Active cur) throws InterruptedIOException {
        if (cur.cancelFlag.get() || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException();
    }

    private static void sleepCancelable(Active cur, long ms) throws InterruptedIOException {
        long end = SystemClock.elapsedRealtime() + ms;
        while (SystemClock.elapsedRealtime() < end) {
            checkCancel(cur);
            try {
                Thread.sleep(Math.min(250L, Math.max(10L, end - SystemClock.elapsedRealtime())));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
        }
    }

    private static void notifyUi() {
        MAIN.post(() -> {
            Main m = Main.live;
            if (m != null)
                m.status();
        });
    }

    static void refreshNotification(Context app, Transfer service, JobParameters params) {
        Active cur = active;
        if (cur == null)
            return;
        if (Build.VERSION.SDK_INT < 34 && !Transfer.canNotify(app))
            return;
        try {
            Transfer.ensureChannels(app);
            Notification n = DownloadService.buildCurrentNotification(app);
            if (Build.VERSION.SDK_INT >= 34 && service != null && params != null) {
                service.setNotification(params, NOTIF_ID, n, JobService.JOB_END_NOTIFICATION_POLICY_REMOVE);
            } else {
                DownloadService.updateNotification(app, n);
            }
        } catch (Exception ignored) {
        }
    }

    private static void cancelNotification(Context app) {
        try {
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            if (nm != null)
                nm.cancel(NOTIF_ID);
        } catch (Exception ignored) {
        }
    }

    private static void notifyItemDone(Context app, Active cur, Archives.Saved saved) {
        if (!Transfer.canNotify(app))
            return;
        try {
            Transfer.ensureChannels(app);
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            if (nm == null)
                return;
            Intent open = new Intent(app, Main.class)
                    .putExtra("openDownloads", true)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent view = PendingIntent.getActivity(app, DONE_BASE_ID, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            String folder = Systems.path(Transfer.prefs(app), cur.entry.system);
            String shortText = "Opgeslagen in " + folder + Main.size(saved.size)
                    + " · " + cur.methodBadge;
            Notification n = new Notification.Builder(app, Transfer.CHANNEL_DONE)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Download klaar ✓  ·  " + cur.entry.title)
                    .setContentText(shortText)
                    .setStyle(new Notification.BigTextStyle().bigText(shortText + "\nBestand: " + saved.name))
                    .setContentIntent(view)
                    .setAutoCancel(true)
                    .build();
            nm.notify(DONE_BASE_ID + Math.abs(cur.runId.hashCode() % 90), n);
        } catch (Exception ignored) {
        }
    }

    private static void notifyBatchDone(Context app, int count, String lastTitle) {
        if (!Transfer.canNotify(app))
            return;
        try {
            Transfer.ensureChannels(app);
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            if (nm == null)
                return;
            Intent open = new Intent(app, Main.class)
                    .putExtra("openDownloads", true)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent view = PendingIntent.getActivity(app, DONE_BASE_ID + 99, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(app, Transfer.CHANNEL_DONE)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Alle " + count + " downloads voltooid ✓")
                    .setContentText("Laatste: " + lastTitle + " · klaar om te spelen!")
                    .setContentIntent(view)
                    .setAutoCancel(true)
                    .build();
            nm.notify(DONE_BASE_ID + 99, n);
        } catch (Exception ignored) {
        }
    }

    private static void notifyItemFailed(Context app, Active cur, String why) {
        if (!Transfer.canNotify(app))
            return;
        try {
            Transfer.ensureChannels(app);
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            if (nm == null)
                return;
            Intent open = new Intent(app, Main.class)
                    .putExtra("openDownloads", true)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent view = PendingIntent.getActivity(app, DONE_BASE_ID + 98, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(app, Transfer.CHANNEL_DONE)
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle("Download mislukt  ·  " + cur.entry.title)
                    .setContentText(why)
                    .setStyle(new Notification.BigTextStyle().bigText(why))
                    .setContentIntent(view)
                    .setAutoCancel(true)
                    .build();
            nm.notify(DONE_BASE_ID + 98, n);
        } catch (Exception ignored) {
        }
    }
}
