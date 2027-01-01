package nl.duodeck;

import static nl.duodeck.Net.*;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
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
    static final ExecutorService MIRROR_POOL = newMirrorPool(12, "DownloadMirror");
    static final ExecutorService PREFETCH_MIRROR_POOL = newMirrorPool(4, "PrefetchMirror");
    static final ExecutorService PREFETCH_POOL = Executors.newSingleThreadExecutor();
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final Object PREFETCH_LOCK = new Object();
    private static final long PREFETCH_MIRROR_TTL_MS = 4L * 60L * 1000L;
    private static final class PrefetchedMirror {
        final ResolvedDirect mirror;
        final long atMs;
        PrefetchedMirror(ResolvedDirect mirror, long atMs) {
            this.mirror = mirror;
            this.atMs = atMs;
        }
    }
    private static final Map<String, PrefetchedMirror> PREFETCHED_MIRRORS =
            new LinkedHashMap<String, PrefetchedMirror>(16, 0.75f, true) {
                private static final long serialVersionUID = 1;
                @Override protected boolean removeEldestEntry(Map.Entry<String, PrefetchedMirror> e) {
                    return size() > 16;
                }
            };

    static void putPrefetchedMirror(String key, ResolvedDirect mirror) {
        putPrefetchedMirror(key, mirror, SystemClock.elapsedRealtime());
    }

    /** atMs = when the link was found (elapsedRealtime), so two lifetimes do not add up. */
    static void putPrefetchedMirror(String key, ResolvedDirect mirror, long atMs) {
        if (key == null || key.isEmpty() || mirror == null || mirror.url == null || mirror.url.isEmpty())
            return;
        synchronized (PREFETCHED_MIRRORS) {
            PREFETCHED_MIRRORS.put(key, new PrefetchedMirror(mirror, atMs));
        }
    }

    static ResolvedDirect takePrefetchedMirror(String key) {
        if (key == null || key.isEmpty())
            return null;
        synchronized (PREFETCHED_MIRRORS) {
            PrefetchedMirror pm = PREFETCHED_MIRRORS.remove(key);
            if (pm == null)
                return null;
            return SystemClock.elapsedRealtime() - pm.atMs <= PREFETCH_MIRROR_TTL_MS ? pm.mirror : null;
        }
    }

    /** The old mirror cache is keyed by game only, so it cannot identify a
     * particular region, disc or release. Consume but discard it in those cases. */
    static ResolvedDirect mirrorFor(DownloadQueue.Entry entry) {
        ResolvedDirect cached = takePrefetchedMirror(entry.key);
        if (cached == null || entry.pinned || entry.regio != RegionPref.AUTO || DownloadMethod.cloudOnly(entry))
            return null;
        if (!entry.releaseKey().isEmpty()) {
            String name = cached.fileName;
            if (name == null || name.isEmpty() || !Uitgave.past(Uitgave.naam(entry), name)
                    || !Uitgave.sameRevision(Uitgave.naam(entry), name)
                    || !entry.region.isEmpty() && !"—".equals(entry.region)
                    && !"—".equals(ReleaseFiles.region(name))
                    && !entry.region.equalsIgnoreCase(ReleaseFiles.region(name)))
                return null;
        }
        return cached;
    }

    static final class Prefetch {
        final String entryId, key, title, system;
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        final AtomicBoolean preservePartial = new AtomicBoolean(true);
        final CountDownLatch done = new CountDownLatch(1);
        volatile String url = "", fileName = "", sourceUsed = "", referer = "";
        volatile int maxStreams = DirectDownloader.TURBO_STREAMS;
        volatile DirectDownloader.Probe probe;
        volatile int progress;
        volatile long doneBytes, totalBytes, speedBps;
        volatile boolean completed;
        Thread runner; // Guarded by PREFETCH_LOCK
        long speedStartMs, speedStartBytes, lastUiMs;

        Prefetch(DownloadQueue.Entry e) {
            this.entryId = e.id;
            this.key = e.key;
            this.title = e.title;
            this.system = e.system;
            this.sourceUsed = e.source;
            this.fileName = e.expectedFile;
            this.totalBytes = e.expectedBytes;
        }
    }

    static volatile Prefetch activePrefetch;
    private static volatile Prefetch runningPrefetch;

    static boolean prefetchBusy() {
        // A cancelled prefetch may still be closing its network stream.
        return activePrefetch != null || runningPrefetch != null;
    }

    private static ExecutorService newMirrorPool(int threads, String name) {
        ThreadPoolExecutor exec = new ThreadPoolExecutor(
                threads, threads, 30L, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
                    Thread t = new Thread(r, name);
                    t.setDaemon(true);
                    return t;
                });
        exec.allowCoreThreadTimeOut(true);
        return exec;
    }

    static volatile Active active;
    static volatile String startingKey = "";
    static volatile boolean running;
    static volatile boolean stopLoop;

    // Called with the queue lock held. Do not acquire the runner lock here.
    static void queueWriteFailed() {
        stopLoop = true;
        MAIN.post(() -> {
            Main m = Main.live;
            if (m != null)
                m.toast("Wachtrij opslaan mislukt");
        });
    }
    static volatile Transfer activeJobService;
    static volatile JobParameters activeJobParams;
    static final AtomicBoolean workerScheduled = new AtomicBoolean(false);
    static volatile Net overrideNet; // Only used in instrumentation tests with synthetic transport

    static final class Active {
        volatile DownloadQueue.Entry entry;
        /** The order as it was given, before TorBox got a task for it. */
        final DownloadQueue.Entry opdracht;
        /** TorBox has nothing usable (any more) under that task: a new try starts from the order itself. */
        volatile boolean taakOnbruikbaar;
        final Catalog.Game displayGame;
        final String runId = UUID.randomUUID().toString();
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        final AtomicBoolean stoppedByUser = new AtomicBoolean(false);
        final AtomicBoolean pausedByUser = new AtomicBoolean(false);
        final AtomicBoolean pausedByWifi = new AtomicBoolean(false);
        final AtomicBoolean preservePartial = new AtomicBoolean(false);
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
        volatile boolean stagedLocally;
        volatile boolean committing;
        volatile boolean pausedBySystem;
        volatile long phaseStartMs;
        volatile Uri destTree;
        volatile String singleStreamDlUrl = "";
        volatile long singleStreamDlStartMs, singleStreamDlBytes, singleStreamDlElapsedMs;
        volatile long networkBytes, networkMillis;
        long lastNotifMs, speedStartMs, speedStartBytes, lastWifiCheckMs;
        /** When doneBytes last went up. */
        volatile long lastByteMs;
        /** Set for a real download: where to ask whether there is a network at all. */
        volatile Context netCheck;
        /** The link being tried was found a while ago, so it may simply have expired. */
        volatile boolean oldLink;

        boolean offline() {
            return netCheck != null && noNetwork(netCheck);
        }

        /** The speed to show: 0 when nothing came in for more than three seconds. */
        long currentSpeed() {
            return lastByteMs > 0L && SystemClock.elapsedRealtime() - lastByteMs > 3000L ? 0L : speedBps;
        }

        Active(DownloadQueue.Entry e) {
            entry = opdracht = e;
            displayGame = e.toDisplayGame();
            boolean torboxDirect = DownloadMethod.cloudOnly(e) || "torbox_ref".equals(e.kind) || "indexer".equals(e.kind)
                    || ("direct".equals(e.kind) && !isDirectKindEntry(e) && e.link.startsWith("https://"))
                    || ((e.pinned || e.isAddon()) && ("blueroms".equals(e.kind) || "magnet".equals(e.kind)));
            methodBadge = torboxDirect ? "TorBox" : DownloadMethod.shortBadge(e.method);
            sourceUsed = e.source;
            fileName = e.expectedFile;
            totalBytes = e.expectedBytes;
        }

        boolean indeterminate() {
            boolean numericPhase = "Downloaden".equals(phase) || "Uitpakken".equals(phase)
                    || "Opslaan".equals(phase) || "ZIP bewaren".equals(phase) || "7Z bewaren".equals(phase);
            return !numericPhase && progress <= 0;
        }

        String summaryLine() {
            StringBuilder sb = new StringBuilder(phase);
            boolean numericPhase = "Downloaden".equals(phase) || "Uitpakken".equals(phase)
                    || "Opslaan".equals(phase) || "ZIP bewaren".equals(phase) || "7Z bewaren".equals(phase);
            if (progress > 0 || numericPhase)
                sb.append("  ").append(progress).append(" %");
            if (totalBytes >= 100_000L && doneBytes > 0 && numericPhase) {
                String d = Main.maat(doneBytes);
                String tot = Main.maat(totalBytes);
                sb.append("  ·  ").append(d).append(" / ").append(tot);
            }
            long speed = currentSpeed();
            String sp = Transfer.Task.formatSpeed(speed);
            if (!sp.isEmpty() && numericPhase) {
                sb.append("  ·  ").append(sp);
                if (phaseStartMs > 0L && SystemClock.elapsedRealtime() - phaseStartMs >= 2000L
                        && totalBytes > doneBytes && doneBytes > 0L) {
                    String eta = Transfer.Task.formatEta(totalBytes - doneBytes, speed);
                    if (!eta.isEmpty())
                        sb.append("  ·  ").append(eta);
                }
            }
            return sb.toString();
        }
    }

    static boolean isRunning() {
        return running || active != null;
    }

    static boolean isActiveKey(String key) {
        if (key == null || key.isEmpty())
            return false;
        Active a = active;
        return (a != null && key.equals(a.entry.key)) || key.equals(startingKey);
    }

    private static boolean alreadyActive(Context app, DownloadQueue.Entry entry) {
        Active cur = active;
        if (cur != null && cur.entry.sameRelease(entry))
            return true;
        if (entry.key.isEmpty() || !entry.key.equals(startingKey))
            return false;
        // A service may still be starting. Only a *known different* head
        // permits another order for that same game during this narrow gap.
        DownloadQueue.Entry head = DownloadQueue.peekNextUnpaused(app);
        return head == null || !entry.key.equals(head.key) || head.sameRelease(entry);
    }

    /** Atomically deduplicates against active & queued downloads and starts the background engine if idle. */
    static synchronized int enqueue(Context context, DownloadQueue.Entry entry, Net netForTests) {
        Context app = context.getApplicationContext();
        if (netForTests != null && netForTests.transport != Net.HTTPS)
            overrideNet = netForTests;
        if (!DownloadMethod.permitted(Transfer.prefs(app), entry))
            return -1;
        // The deferred head remains in the queue, where it too is checked by release.
        if (alreadyActive(app, entry))
            return 0;
        Active curActive = active;
        String activeId = curActive != null ? curActive.entry.id : null;
        int existingRank = 0;
        for (DownloadQueue.Entry qe : DownloadQueue.all(app)) {
            if (activeId != null && activeId.equals(qe.id))
                continue;
            if (!qe.paused)
                existingRank++;
            if (entry.sameRelease(qe))
                return Math.max(1, existingRank);
        }
        // tried again from the page of the game: carry on with what the broken-off try saved
        Downloads.bewaar(app);
        DownloadQueue.Entry broken = Downloads.failedRelease(entry);
        if (broken != null && broken.sameSource(entry)) {
            String savedSrc = DirectDownloader.savedSource(DownloadQueue.partialFile(app, broken.id));
            if (!entry.pinned || (isDirectKindEntry(entry)
                    && (savedSrc.isEmpty() || savedSrc.equalsIgnoreCase(entry.source))))
                entry = entry.withId(broken.id);
        }
        if (DownloadQueue.add(app, entry) < 0)
            return -1;
        // Transfer ownership of this retry before it can run and fail again.
        if (broken != null && broken.id.equals(entry.id))
            Downloads.vergeet(entry.id);
        boolean busy = (isRunning() && workerScheduled.get()) || curActive != null || Transfer.current != null
                || (Main.live != null && Main.live.job != null);
        if (!busy) {
            pump(app);
        } else {
            refreshNotification(app);
            notifyUi();
        }
        return Math.max(1, DownloadQueue.unpausedSize(app, activeId));
    }

    /** Submit a confirmed batch as one durable change and wake the worker once. */
    static synchronized int enqueueBatch(Context context, List<DownloadQueue.Entry> orders, Net netForTests) {
        Context app = context.getApplicationContext();
        if (netForTests != null && netForTests.transport != Net.HTTPS)
            overrideNet = netForTests;
        List<DownloadQueue.Entry> fresh = new ArrayList<>();
        Downloads.bewaar(app);
        Active current = active;
        for (DownloadQueue.Entry order : orders) {
            if (alreadyActive(app, order))
                continue;
            if (!DownloadMethod.permitted(Transfer.prefs(app), order))
                continue;
            DownloadQueue.Entry failed = Downloads.failedRelease(order);
            if (failed != null && failed.sameSource(order)) {
                String saved = DirectDownloader.savedSource(DownloadQueue.partialFile(app, failed.id));
                if (!order.pinned || isDirectKindEntry(order) && (saved.isEmpty() || order.source.equalsIgnoreCase(saved)))
                    order = order.withId(failed.id);
            }
            fresh.add(order);
        }
        int count = DownloadQueue.addAll(app, fresh);
        if (count > 0) {
            if (current == null && !workerScheduled.get() && Transfer.current == null
                    && (Main.live == null || Main.live.job == null))
                pump(app);
            else {
                refreshNotification(app);
                notifyUi();
            }
        }
        return count;
    }

    static boolean wifiOnlyEnabled(Context app) {
        return Transfer.prefs(app).getBoolean("wifiOnly", false);
    }

    /** True when the active network is Wi-Fi, Ethernet, or unmetered (or synthetic test transport is active). */
    static boolean isWifiOrUnmetered(Context app) {
        if (overrideNet != null)
            return true;
        try {
            ConnectivityManager cm = app.getApplicationContext().getSystemService(ConnectivityManager.class);
            if (cm == null)
                return true;
            Network activeNet = cm.getActiveNetwork();
            if (activeNet == null)
                return false;
            NetworkCapabilities nc = cm.getNetworkCapabilities(activeNet);
            if (nc == null)
                return false;
            return nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                    || nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        } catch (Exception ignored) {
            return true;
        }
    }

    static final String WAITS_FOR_INTERNET = "Wacht op internet · gaat vanzelf verder";

    /** True when Android has no network at all (a router without internet still counts as one). */
    static boolean noNetwork(Context app) {
        try {
            ConnectivityManager cm = app.getApplicationContext().getSystemService(ConnectivityManager.class);
            return cm != null && cm.getActiveNetwork() == null;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** The queue stands still for lack of a network; with "Alleen via Wi-Fi" on, that message goes first. */
    static boolean waitsForInternet(Context app) {
        return overrideNet == null && !wifiOnlyEnabled(app) && noNetwork(app);
    }

    /** Ensures the background queue runner is scheduled whenever pending unpaused items exist. */
    static synchronized void pump(Context context) {
        Context app = context.getApplicationContext();
        if (active != null || Transfer.current != null)
            return;
        if (Main.live != null && Main.live.job != null)
            return;
        DownloadQueue.Entry next = DownloadQueue.peekNextUnpaused(app);
        if (next == null) {
            if (running && !workerScheduled.get()) {
                synchronized (Transfer.RECOVERY_LOCK) {
                    running = false;
                    startingKey = "";
                }
            }
            return;
        }
        boolean wifiOnly = wifiOnlyEnabled(app);
        if (wifiOnly && !isWifiOrUnmetered(app)) {
            if (running && !workerScheduled.get()) {
                synchronized (Transfer.RECOVERY_LOCK) {
                    running = false;
                    startingKey = "";
                }
            }
            scheduleWifiDeferredJob(app, next);
            notifyUi();
            return;
        }
        if (waitsForInternet(app)) {
            if (workerScheduled.get())
                return; // the worker sees it itself
            if (running) {
                synchronized (Transfer.RECOVERY_LOCK) {
                    running = false;
                    startingKey = "";
                }
            }
            scheduleDeferredJob(app, next, JobInfo.NETWORK_TYPE_ANY);
            notifyUi();
            return;
        }
        if (running) {
            // Upgrade a deferred UIDT job to an immediate FGS worker when possible (e.g., user returned to app)
            if (!workerScheduled.get() && DownloadService.start(app)) {
                try {
                    JobScheduler js = app.getSystemService(JobScheduler.class);
                    if (js != null)
                        js.cancel(JOB_ID);
                } catch (Exception ignored) {
                }
                startOnWorker(app, null, null);
            }
            return;
        }
        synchronized (Transfer.RECOVERY_LOCK) {
            running = true;
            stopLoop = false;
            startingKey = next.key;
        }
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
                long est = next.expectedBytes <= 0
                        ? 50L * 1024L * 1024L : next.expectedBytes;
                JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(app, Transfer.class))
                        .setRequiredNetworkType(wifiOnly ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY)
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

    private static void scheduleWifiDeferredJob(Context app, DownloadQueue.Entry next) {
        scheduleDeferredJob(app, next, JobInfo.NETWORK_TYPE_UNMETERED);
    }

    /** One job (JOB_ID) that starts the queue again as soon as the wanted kind of network is there. */
    private static void scheduleDeferredJob(Context app, DownloadQueue.Entry next, int networkType) {
        JobScheduler js = app.getSystemService(JobScheduler.class);
        if (js == null)
            return;
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean("queue", true);
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                long est = next != null && next.expectedBytes > 0
                        ? next.expectedBytes : 50L * 1024L * 1024L;
                JobInfo uidt = new JobInfo.Builder(JOB_ID, new ComponentName(app, Transfer.class))
                        .setRequiredNetworkType(networkType)
                        .setEstimatedNetworkBytes(est, JobInfo.NETWORK_BYTES_UNKNOWN)
                        .setExtras(extras)
                        .setUserInitiated(true)
                        .build();
                if (js.schedule(uidt) == JobScheduler.RESULT_SUCCESS)
                    return;
            } catch (Exception ignored) {
                // Background UIDT scheduling rejected on API 34-36 -> fall through to standard unmetered job!
            }
        }
        try {
            JobInfo std = new JobInfo.Builder(JOB_ID, new ComponentName(app, Transfer.class))
                    .setRequiredNetworkType(networkType)
                    .setExtras(extras)
                    .build();
            js.schedule(std);
        } catch (Exception ignored) {
        }
    }

    /** Pauses the currently running download while preserving Direct Turbo partial progress on disk! */
    static boolean pauseActive(Context context) {
        return pauseActive(context, null);
    }

    static boolean pauseActive(Context context, String expectedId) {
        Active cur = active;
        if (cur == null || cur.committing || expectedId != null && !cur.entry.id.equals(expectedId))
            return false;
        cur.pausedByUser.set(true);
        cur.preservePartial.set(true);
        cur.cancelFlag.set(true);
        Reply r = cur.openStream;
        // Only close active network streams asynchronously; never close/delete a finished localFile mid-extraction!
        if (r != null && r.localFile == null) {
            new Thread(() -> {
                try {
                    r.close();
                } catch (Exception ignored) {
                }
            }, "PauseBgStream").start();
        }
        return true;
    }

    /** Unpauses a paused entry, prioritizes it to the front, and immediately resumes downloading. */
    static void resumePaused(Context context, String keyOrId) {
        Context app = context.getApplicationContext();
        if (DownloadQueue.resume(app, keyOrId)) {
            if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)) {
                DownloadQueue.Entry next = DownloadQueue.peekNextUnpaused(app);
                scheduleWifiDeferredJob(app, next);
                MAIN.post(() -> {
                    Main m = Main.live;
                    if (m != null)
                        m.toast("Wacht op Wi-Fi (Alleen via Wi-Fi staat aan)");
                });
                notifyUi();
                return;
            }
            pump(app);
            if (waitsForInternet(app))
                MAIN.post(() -> {
                    Main m = Main.live;
                    if (m != null)
                        m.toast(WAITS_FOR_INTERNET);
                });
            notifyUi();
        }
    }

    /** Called by Transfer.onStartJob to check whether the UIDT job should actually run. */
    static synchronized boolean canStartFromJob(Context app) {
        if (workerScheduled.get())
            return false;
        if (DownloadQueue.hasUnpaused(app)) {
            if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app))
                return false;
            return true;
        }
        if (active == null) {
            synchronized (Transfer.RECOVERY_LOCK) {
                running = false;
                startingKey = "";
            }
        }
        return false;
    }

    /** Keeps startingKey aligned with the actual head entry when the deferred head item is removed. */
    static synchronized void onEntryRemoved(String newHeadKey) {
        if (active == null && !workerScheduled.get() && running && !startingKey.isEmpty()
                && !startingKey.equals(newHeadKey)) {
            synchronized (Transfer.RECOVERY_LOCK) {
                startingKey = newHeadKey == null ? "" : newHeadKey;
            }
        }
    }

    /** Clears pending UIDT scheduling state when the last unpaused queued entry is removed before the worker starts. */
    static synchronized void onQueueEmpty(Context context) {
        Context app = context.getApplicationContext();
        if (active != null || workerScheduled.get() || DownloadQueue.hasUnpaused(app))
            return;
        try {
            JobScheduler js = app.getSystemService(JobScheduler.class);
            if (js != null)
                js.cancel(JOB_ID);
        } catch (Exception ignored) {
        }
        synchronized (Transfer.RECOVERY_LOCK) {
            running = false;
            startingKey = "";
        }
        cancelNotification(app);
        DownloadService.stop(app);
        notifyUi();
    }

    /** Called by Transfer.onStartJob when our UIDT JobService launches! Returns true only if worker claimed. */
    static boolean onJobStarted(Transfer service, JobParameters params) {
        return startOnWorker(service.getApplicationContext(), service, params);
    }

    /** Called by Transfer.onStopJob; ignores stale JobParameters and requests reschedule on OS timeout if unpaused work remains. */
    static boolean onJobStopped(Context context, JobParameters params) {
        Context app = context.getApplicationContext();
        synchronized (BackgroundRunner.class) {
            if (activeJobParams != params)
                return false;
            activeJobService = null;
            activeJobParams = null;
        }
        if (!DownloadService.isForeground()) {
            Active cur = active;
            if (cur != null && !cur.committing && !cur.stoppedByUser.get()) {
                cur.preservePartial.set(true);
                if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app))
                    cur.pausedByWifi.set(true);
                else
                    cur.pausedBySystem = true;
            }
            stopLoop = true;
            haltActiveForSystem();
            return DownloadQueue.hasUnpaused(app);
        }
        return false;
    }

    /** Called by DownloadService.onTimeout() on Android 15/16 to cleanly halt without losing the active item. */
    static void pauseForTimeout(Context context) {
        Context app = context.getApplicationContext();
        Active cur = active;
        if (cur != null && !cur.committing && !cur.stoppedByUser.get()) {
            cur.preservePartial.set(true);
            cur.pausedBySystem = true;
            // Synchronously persist active entry state before OS tears down the process
            DownloadQueue.updateEntry(app, cur.entry);
        }
        stopLoop = true;
        haltActiveForSystem();
    }

    /** Internal non-destructive stream interruption used by OS timeouts & JobScheduler stops (preserves pause flags). */
    private static void haltActiveForSystem() {
        cancelPrefetchAsync(true);
        Active cur = active;
        if (cur != null && !cur.committing) {
            cur.cancelFlag.set(true);
            Reply r = cur.openStream;
            if (r != null && r.localFile == null) {
                new Thread(() -> {
                    try {
                        r.close();
                    } catch (Exception ignored) {
                    }
                }, "HaltBgStream").start();
            }
        }
    }

    /** Explicit user stop: cancels ONLY the currently running item (or entire queue if stopAll=true) and clears any pause flags. */
    static void stopActive(Context context, boolean stopAll) {
        stopActive(context, stopAll, null);
    }

    static void stopActive(Context context, boolean stopAll, String expectedId) {
        Context app = context.getApplicationContext();
        if (stopAll)
            cancelPrefetchAsync(false);
        Active cur = active;
        if (cur != null && !cur.committing && (expectedId == null || cur.entry.id.equals(expectedId))) {
            cur.stoppedByUser.set(true);
            cur.pausedByUser.set(false);
            cur.pausedByWifi.set(false);
            cur.preservePartial.set(false);
            cur.pausedBySystem = false;
            cur.cancelFlag.set(true);
            Reply r = cur.openStream;
            if (r != null && r.localFile == null) {
                new Thread(() -> {
                    try {
                        r.close();
                    } catch (Exception ignored) {
                    }
                }, "StopBgStream").start();
            }
        }
        if (stopAll) {
            if (!DownloadQueue.clear(app))
                queueWriteFailed();
            try {
                JobScheduler js = app.getSystemService(JobScheduler.class);
                if (js != null)
                    js.cancel(JOB_ID);
            } catch (Exception ignored) {
            }
            synchronized (BackgroundRunner.class) {
                if (active == null && !workerScheduled.get()) {
                    running = false;
                    startingKey = "";
                }
            }
            if (!isRunning()) {
                cancelNotification(app);
                DownloadService.stop(app);
                notifyUi();
            }
        }
    }

    /** True once download bytes are already staged locally or offline verification/extraction/SAF-saving is underway. */
    private static boolean isLocalOnly(Active a) {
        if (a == null)
            return false;
        if (a.stagedLocally || (a.openStream != null && a.openStream.localFile != null))
            return true;
        String ph = a.phase;
        return "ZIP controleren".equals(ph) || "7Z controleren".equals(ph)
                || "Uitpakken".equals(ph) || "Kies één spel".equals(ph)
                || "Opslaan".equals(ph) || "ZIP bewaren".equals(ph)
                || "7Z bewaren".equals(ph);
    }

    private static boolean startOnWorker(Context app, Transfer service, JobParameters params) {
        synchronized (BackgroundRunner.class) {
            if (!workerScheduled.compareAndSet(false, true))
                return false;
            synchronized (Transfer.RECOVERY_LOCK) {
                running = true;
                stopLoop = false;
                activeJobService = service;
                activeJobParams = params;
            }
        }
        WORKER.execute(() -> {
            PowerManager.WakeLock wakeLock = null;
            WifiManager.WifiLock wifiLock = null;
            ConnectivityManager cm = null;
            ConnectivityManager.NetworkCallback wifiCallback = null;
            int completedCount = 0;
            String lastCompletedTitle = "";
            boolean haltedBySystem = false;
            boolean deferForWifi = false;
            boolean deferForNet = false;
            DownloadQueue.Entry wifiDeferredEntry = null;
            try {
                // Ensure platform definitions are loaded even on OS cold-start!
                Systems.init(app);
                try {
                    if (overrideNet == null) {
                        cm = app.getSystemService(ConnectivityManager.class);
                        if (cm != null) {
                            wifiCallback = new ConnectivityManager.NetworkCallback() {
                                private void checkWifi() {
                                    if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app))
                                        cancelPrefetchAsync(true);
                                    Active a = active;
                                    if (a != null && !a.committing && !a.stoppedByUser.get() && !a.pausedByUser.get()
                                            && !isLocalOnly(a)
                                            && wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)) {
                                        a.pausedByWifi.set(true);
                                        a.preservePartial.set(true);
                                        a.cancelFlag.set(true);
                                        Reply r = a.openStream;
                                        if (r != null && r.localFile == null) {
                                            new Thread(() -> {
                                                try { r.close(); } catch (Exception ignored) {}
                                            }, "WifiDropClose").start();
                                        }
                                    }
                                }
                                @Override public void onLost(Network n) { checkWifi(); }
                                @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities nc) { checkWifi(); }
                            };
                            cm.registerDefaultNetworkCallback(wifiCallback);
                        }
                    }
                } catch (Exception ignored) {
                    wifiCallback = null;
                }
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
                        int mode = WifiManager.WIFI_MODE_FULL_LOW_LATENCY;
                        wifiLock = wm.createWifiLock(mode, "DuoShop:DownloadWifi");
                        wifiLock.setReferenceCounted(false);
                        wifiLock.acquire();
                    }
                } catch (Exception ignored) {
                }

                Net net = overrideNet != null ? overrideNet : new Net(Net.HTTPS);
                net.prefs = Transfer.prefs(app);

                while (!stopLoop) {
                    if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)) {
                        DownloadQueue.Entry waiting = DownloadQueue.peekNextUnpaused(app);
                        if (waiting != null) {
                            deferForWifi = true;
                            wifiDeferredEntry = waiting;
                            haltedBySystem = true;
                        }
                        break;
                    }
                    // without any network nothing is taken from the queue: it would only end up as failed
                    if (net.transport == Net.HTTPS && !wifiOnlyEnabled(app) && noNetwork(app)) {
                        DownloadQueue.Entry waiting = DownloadQueue.peekNextUnpaused(app);
                        if (waiting != null) {
                            deferForNet = true;
                            wifiDeferredEntry = waiting;
                            haltedBySystem = true;
                        }
                        break;
                    }
                    Active cur;
                    synchronized (BackgroundRunner.class) {
                        if (stopLoop)
                            break;
                        // Keep active entry persisted in downloadQueueV2 until terminal finish/cancel so OS kills never lose it!
                        DownloadQueue.Entry next = DownloadQueue.peekNextUnpaused(app);
                        if (next == null)
                            break;
                        cur = new Active(next);
                        cur.netCheck = net.transport == Net.HTTPS ? app : null;
                        active = cur;
                        startingKey = "";
                    }
                    if (wakeLock != null) {
                        try { wakeLock.acquire(4L * 60L * 60L * 1000L); } catch (Exception ignored) {}
                    }
                    Downloads.bewaar(app);
                    DownloadQueue.Entry failed = Downloads.failedRelease(cur.entry);
                    if (failed != null) {
                        Downloads.vergeet(app, failed.id, cur.entry.id);
                    }
                    refreshNotification(app);
                    notifyUi();
                    try {
                        Archives.Saved saved = executeEntry(app, net, cur);
                        DownloadQueue.removeCompleted(app, cur.entry.id);
                        Uri destTree = cur.destTree;
                        if (destTree == null) {
                            try {
                                destTree = cur.entry.isAddon()
                                        ? Addons.destination(app, Transfer.prefs(app), cur.entry)
                                        : Systems.destination(app, Transfer.prefs(app), cur.entry.system);
                            } catch (Exception ignored) {
                            }
                        }
                        recordSuccess(app, destTree, cur, saved);
                        if (net.transport == Net.HTTPS) {
                            SourceHealth.record(Transfer.prefs(app), cur.sourceUsed, cur.methodBadge,
                                    true, cur.networkBytes, cur.networkMillis);
                        }
                        completedCount++;
                        lastCompletedTitle = cur.entry.title;
                        notifyItemDone(app, cur, saved);
                    } catch (Exception e) {
                        // Also defer to Wi-Fi when a network-phase Problem (e.g. failed mirror/probe) happened right as Wi-Fi dropped!
                        if (!cur.committing && !cur.stoppedByUser.get() && !cur.pausedByUser.get() && !isLocalOnly(cur)
                                && wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)) {
                            cur.pausedByWifi.set(true);
                            cur.preservePartial.set(true);
                        }
                        if (cur.stoppedByUser.get() && !cur.committing) {
                            DownloadQueue.removeCompleted(app, cur.entry.id);
                        } else if (cur.pausedByUser.get() && !cur.committing) {
                            long savedBytes = DirectDownloader.savedPartialBytes(
                                    DownloadQueue.partialFile(app, cur.entry.id));
                            DownloadQueue.prepend(app, cur.entry.withPaused(true, savedBytes));
                            String note = savedBytes > 0
                                    ? cur.entry.title + ": gepauzeerd (" + Main.maat(savedBytes) + " bewaard)"
                                    : cur.entry.title + ": gepauzeerd";
                            MAIN.post(() -> {
                                Main m = Main.live;
                                if (m != null)
                                    m.toast(note);
                            });
                        } else if (cur.pausedByWifi.get() && !cur.committing) {
                            DownloadQueue.prepend(app, cur.entry.withPaused(false, 0L));
                            deferForWifi = true;
                            wifiDeferredEntry = cur.entry;
                            haltedBySystem = true;
                            MAIN.post(() -> {
                                Main m = Main.live;
                                if (m != null)
                                    m.toast(cur.entry.title + ": wacht op Wi-Fi");
                            });
                            break;
                        } else if (cur.pausedBySystem && !cur.committing) {
                            DownloadQueue.prepend(app, cur.entry);
                            notifyItemFailed(app, cur, "Download gepauzeerd", "dop_haalt",
                                    "Gepauzeerd door Android — blijft bovenaan in de wachtrij.");
                            MAIN.post(() -> {
                                Main m = Main.live;
                                if (m != null)
                                    m.toast(cur.entry.title + ": gepauzeerd — blijft in de wachtrij.");
                            });
                        } else if (!cur.cancelFlag.get() && !cur.committing && !wifiOnlyEnabled(app)
                                && !isLocalOnly(cur) && cur.offline()) {
                            // stays first in the queue, with its partial file
                            DownloadQueue.prepend(app, cur.entry.withPaused(false, 0L));
                            deferForNet = true;
                            wifiDeferredEntry = cur.entry;
                            haltedBySystem = true;
                            MAIN.post(() -> {
                                Main m = Main.live;
                                if (m != null)
                                    m.toast(cur.entry.title + ": " + WAITS_FOR_INTERNET);
                            });
                            break;
                        } else if (!cur.cancelFlag.get()) {
                            String why = message(e);
                            // first on the list of broken downloads, then out of the queue: it is always in one of them
                            if (net.transport == Net.HTTPS && !cur.offline() && SourceHealth.providerFailure(e))
                                SourceHealth.record(Transfer.prefs(app), cur.sourceUsed, cur.methodBadge, false, 0, 0);
                        Downloads.mislukt(cur.taakOnbruikbaar ? cur.opdracht : cur.entry, why);
                            DownloadQueue.removeFailed(app, cur.entry.id);
                            notifyItemFailed(app, cur, "Download mislukt", "dop_fout", why);
                            MAIN.post(() -> {
                                Main m = Main.live;
                                // the page of this game tells it itself and keeps it, with a button to try again
                                if (m != null && !(m.store != null && m.store.matches(cur.entry) && m.store.mislukt(cur.entry.key, why)))
                                    m.toast(cur.entry.title + ": " + why);
                            });
                        } else {
                            DownloadQueue.removeCompleted(app, cur.entry.id);
                        }
                    } finally {
                        synchronized (BackgroundRunner.class) {
                            active = null;
                        }
                        notifyUi();
                    }
                }
                if (stopLoop)
                    haltedBySystem = true;
                if (completedCount > 1)
                    notifyBatchDone(app, completedCount, lastCompletedTitle);
            } finally {
                cancelPrefetch(true);
                if (cm != null && wifiCallback != null) {
                    try {
                        cm.unregisterNetworkCallback(wifiCallback);
                    } catch (Exception ignored) {
                    }
                }
                Transfer finSvc;
                JobParameters finParams;
                synchronized (BackgroundRunner.class) {
                    finSvc = activeJobService;
                    finParams = activeJobParams;
                    activeJobService = null;
                    activeJobParams = null;
                    running = false;
                    active = null;
                    startingKey = "";
                    overrideNet = null;
                    workerScheduled.set(false);
                }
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
                if (Transfer.current == null)
                    DownloadService.stop(app);
                if (finSvc != null && finParams != null) {
                    try {
                        finSvc.jobFinished(finParams, false);
                    } catch (Exception ignored) {
                    }
                }
                notifyUi();
                if (deferForWifi && DownloadQueue.hasUnpaused(app)) {
                    if (isWifiOrUnmetered(app))
                        MAIN.post(() -> pump(app));
                    else
                        scheduleWifiDeferredJob(app, wifiDeferredEntry);
                } else if (deferForNet && DownloadQueue.hasUnpaused(app)) {
                    // only pump right away when the network is back by now, otherwise it would spin
                    if (noNetwork(app))
                        scheduleDeferredJob(app, wifiDeferredEntry, JobInfo.NETWORK_TYPE_ANY);
                    else
                        MAIN.post(() -> pump(app));
                } else if (!haltedBySystem && DownloadQueue.hasUnpaused(app)) {
                    MAIN.post(() -> pump(app));
                }
            }
        });
        return true;
    }

    private static boolean isDirectKindEntry(DownloadQueue.Entry e) {
        if (e == null)
            return false;
        boolean allowedRawDirect = false;
        if ("direct".equals(e.kind) && e.link.startsWith("https://")) {
            try {
                allowedRawDirect = DirectDownloader.isAllowedDirectHost(https(e.link).getHost());
            } catch (Exception ignored) {
            }
        }
        return "hexrom".equals(e.kind) || "consoleroms".equals(e.kind)
                || "retrostic".equals(e.kind) || "ps2chd".equals(e.kind)
                || "romsource".equals(e.kind) || allowedRawDirect;
    }

    private static long primaryReserveForActive(Active cur) {
        if (cur == null || cur.destTree == null || !isPrimaryVolume(cur.destTree))
            return 0L;
        long base = Math.max(0L, cur.totalBytes);
        if (base <= 0L)
            return 256L * 1024L * 1024L;
        String ext = cur.fileName != null ? Systems.ext(cur.fileName) : "";
        boolean archive = "zip".equals(ext) || "7z".equals(ext);
        return archive ? Math.min(Archives.TOTAL, base * 2L) : base;
    }

    /** Starts pipelined background pre-download of the next queued game while the current game extracts/saves locally. */
    private static void maybeStartNextPrefetch(Context app, Net net, Active cur) {
        if (app == null || net == null || net.transport != Net.HTTPS || cur == null)
            return;
        if (stopLoop || cur.stoppedByUser.get() || cur.pausedByUser.get())
            return;
        if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app))
            return;
        SharedPreferences sp = Transfer.prefs(app);
        DownloadQueue.Entry next = null;
        for (DownloadQueue.Entry cand : DownloadQueue.all(app)) {
            if (!cand.paused && !cand.id.equals(cur.entry.id)) {
                next = cand;
                break;
            }
        }
        if (next == null)
            return;
        String method = next.method == null || next.method.isEmpty() ? DownloadMethod.current(sp) : next.method;
        if (DownloadMethod.strict(sp, next) || next.isAddon() || (!isDirectKindEntry(next) && (next.pinned || DownloadMethod.TORBOX.equals(method)))
                || "torbox_ref".equals(next.kind) || "indexer".equals(next.kind))
            return;
        if ("direct".equals(next.kind) && !isDirectKindEntry(next))
            return;
        if (!Systems.hasFolder(next.system) || !Systems.enabled(sp, next.system))
            return;
        long freeCache = app.getCacheDir().getUsableSpace();
        long activeReserve = primaryReserveForActive(cur);
        long minFree = Math.max(512L * 1024L * 1024L, next.expectedBytes + activeReserve + 384L * 1024L * 1024L);
        if (freeCache < minFree)
            return;
        final DownloadQueue.Entry target = next;
        final Prefetch pf;
        synchronized (PREFETCH_LOCK) {
            if (activePrefetch != null || runningPrefetch != null)
                return;
            if (active != cur || !isLocalOnly(cur) || stopLoop
                    || cur.stoppedByUser.get() || cur.pausedByUser.get() || cur.pausedByWifi.get())
                return;
            boolean stillNext = false;
            for (DownloadQueue.Entry cand : DownloadQueue.all(app)) {
                if (!cand.paused && !cand.id.equals(cur.entry.id)) {
                    stillNext = target.id.equals(cand.id);
                    break;
                }
            }
            if (!stillNext)
                return;
            pf = new Prefetch(target);
            activePrefetch = pf;
            runningPrefetch = pf;
            PREFETCH_POOL.execute(() -> runPrefetch(app, net, sp, pf, target));
        }
    }

    private static void interruptPrefetch(Prefetch pf) {
        if (pf == null)
            return;
        synchronized (PREFETCH_LOCK) {
            if (pf.runner != null)
                pf.runner.interrupt();
        }
    }

    static ResolvedDirect resolvePrefetchCandidate(Context app, Net net, SharedPreferences sp,
            DownloadQueue.Entry target, File partFile, AtomicBoolean cancelFlag) throws Exception {
        if (DownloadMethod.strict(sp, target))
            return null;
        boolean direct = isDirectKindEntry(target);
        // Explicit "Andere bestanden" pick on a non-direct source (BlueRoms/magnet) must NEVER prefetch direct mirrors!
        if (target.pinned && !direct)
            return null;
        String savedSource = DirectDownloader.savedSource(partFile);
        boolean upgradeTier2 = shouldUpgradeTier2(target, savedSource);
        // a prefetched mirror is kept per game, not per source: never for a source that was chosen itself
        ResolvedDirect resolved = (target.pinned || (direct && !upgradeTier2)) ? null : mirrorFor(target);
        if (resolved != null && upgradeTier2 && isTier2SourceName(resolved.sourceName))
            resolved = null;
        if (!target.pinned && !savedSource.isEmpty() && !(direct && savedSource.equalsIgnoreCase(target.source))
                && !fitsPartial(resolved, partFile, savedSource)) {
            ResolvedDirect previous = previousMirror(app, net, sp, target, partFile, savedSource, cancelFlag);
            if (previous != null)
                resolved = previous;
        }
        if (resolved == null) {
            if (direct && upgradeTier2) {
                List<ResolvedDirect> fast = findDirectMirrors(app, net, sp, target.title, target.system,
                        Uitgave.naam(target), target.regio, cancelFlag, "", "", TIER_FAST_ONLY, PREFETCH_MIRROR_POOL);
                if (!fast.isEmpty())
                    resolved = fast.get(0);
            }
            if (resolved == null) {
                if (direct) {
                    ResolvedDirect baseRes = resolveEntryDirectUrl(net, sp, target, cancelFlag, null);
                    if (cancelFlag.get())
                        return null;
                    resolved = verifyDirectCandidate(app, net, baseRes.url, baseRes.fileName, baseRes.sourceName,
                            cancelFlag, baseRes.referer, baseRes.maxStreams);
                } else {
                    List<ResolvedDirect> mirrors = findDirectMirrors(app, net, sp, target.title, target.system,
                            Uitgave.naam(target), target.regio, cancelFlag, "", "", TIER_ALL, PREFETCH_MIRROR_POOL);
                    if (!mirrors.isEmpty())
                        resolved = mirrors.get(0);
                }
            }
        }
        return resolved;
    }

    private static void runPrefetch(Context app, Net net, SharedPreferences sp, Prefetch pf,
            DownloadQueue.Entry target) {
        boolean finishedClean = false;
        synchronized (PREFETCH_LOCK) {
            pf.runner = Thread.currentThread();
        }
        try {
            if (pf.cancelFlag.get() || (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)))
                return;
            File partFile = DownloadQueue.partialFile(app, target.id);
            ResolvedDirect resolved = resolvePrefetchCandidate(app, net, sp, target, partFile, pf.cancelFlag);
            if (resolved == null || pf.cancelFlag.get())
                return;
            DirectDownloader.Probe probe = resolved.probe;
            if (probe == null || !probe.rangeSupported || probe.totalBytes <= 0L
                    || probe.totalBytes > DirectDownloader.MAX_DIRECT_BYTES
                    || oversized(resolved.fileName, probe.totalBytes)) {
                if (!target.pinned)
                    putPrefetchedMirror(target.key, resolved);
                return;
            }
            long existingBefore = DirectDownloader.savedPartialBytes(partFile, probe.totalBytes, probe.identity);
            long activeReserve = primaryReserveForActive(active);
            long needCache = Math.max(0L, probe.totalBytes - existingBefore) + activeReserve + 384L * 1024L * 1024L;
            if (app.getCacheDir().getUsableSpace() < needCache) {
                if (!target.pinned)
                    putPrefetchedMirror(target.key, resolved);
                return;
            }
            if (pf.cancelFlag.get() || DownloadMethod.strict(sp, target))
                return;
            String folder = sp.getString("map." + target.system, sp.getString("map." + Systems.ROOT, ""));
            if (folder == null || folder.isEmpty())
                return;
            Uri targetTree = Uri.parse(folder);
            try {
                StorageBudget.before(app, targetTree, resolved.fileName, probe.totalBytes, existingBefore, true);
            } catch (Exception tooLittleSpace) {
                return; // the regular worker checks again after earlier tasks have released their cache
            }
            File parent = partFile.getParentFile();
            if (parent != null)
                parent.mkdirs();
            pf.url = resolved.url;
            pf.fileName = resolved.fileName;
            pf.sourceUsed = resolved.sourceName;
            pf.referer = resolved.referer;
            pf.maxStreams = resolved.maxStreams;
            pf.probe = probe;
            pf.totalBytes = probe.totalBytes;
            notifyUi();

            int streams = (probe.totalBytes >= DirectDownloader.TURBO_MIN_BYTES && resolved.maxStreams > 1)
                    ? Math.min(DirectDownloader.TURBO_STREAMS, resolved.maxStreams) : 1;
            long t0 = SystemClock.elapsedRealtime();
            Files.Progress pfProg = new Files.Progress() {
                volatile long lastWifiCheck;
                @Override
                public void check() throws InterruptedIOException {
                    if (pf.cancelFlag.get() || Thread.currentThread().isInterrupted())
                        throw new InterruptedIOException();
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastWifiCheck >= 1000L) {
                        lastWifiCheck = now;
                        if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)) {
                            pf.preservePartial.set(true);
                            pf.cancelFlag.set(true);
                            throw new InterruptedIOException("Wi-Fi verbroken");
                        }
                    }
                }
                @Override public boolean allowsRelease(String filename) {
                    return acceptsEntryName(target, filename);
                }
                @Override public void prepare(Uri tree, String name) {}
                @Override public void complete() {}
                @Override public void commit() {}
                @Override public void phase(String s) {}
                @Override public int choose(List<String> games) { return -1; }
                @Override
                public synchronized void transferred(long done, long total) throws Exception {
                    check();
                    long now = SystemClock.elapsedRealtime();
                    if (done > pf.doneBytes)
                        pf.doneBytes = done;
                    if (total > 0L)
                        pf.totalBytes = total;
                    if (pf.speedStartMs == 0L) {
                        pf.speedStartMs = now;
                        pf.speedStartBytes = pf.doneBytes;
                        return;
                    }
                    long dt = now - pf.speedStartMs;
                    if (dt >= 700L) {
                        long inst = Math.max(0L, (pf.doneBytes - pf.speedStartBytes) * 1000L / dt);
                        long prev = pf.speedBps;
                        pf.speedBps = prev > 0L ? (prev * 4L + inst * 6L) / 10L : inst;
                        if (dt >= 2500L) {
                            pf.speedStartMs = now;
                            pf.speedStartBytes = pf.doneBytes;
                        }
                    }
                }
                @Override
                public synchronized void update(int pct) throws Exception {
                    check();
                    int clamped = Math.max(0, Math.min(100, pct));
                    if (clamped < pf.progress && clamped > 0)
                        return;
                    pf.progress = clamped;
                    long now = SystemClock.elapsedRealtime();
                    if (now - pf.lastUiMs >= 600L || clamped >= 100) {
                        pf.lastUiMs = now;
                        notifyUi();
                    }
                }
            };
            if (pf.cancelFlag.get())
                return;
            require(pfProg.allowsRelease(pf.fileName), ReleaseFiles.MISMATCH);
            DirectDownloader.checkRelease(probe.finalUri, pfProg);
            DirectDownloader.noteSource(partFile, pf.sourceUsed);
            DirectDownloader.downloadParallel(probe.finalUri, probe.totalBytes, partFile, streams,
                    pfProg, pf.cancelFlag, true, probe.identity, false, resolved.referer);
            long elapsed = SystemClock.elapsedRealtime() - t0;
            long deltaBytes = Math.max(0L, probe.totalBytes - existingBefore);
            if (deltaBytes > 0L)
                HostSpeed.recordSuccess(app, pf.url, deltaBytes, elapsed);
            pf.doneBytes = probe.totalBytes;
            pf.progress = 100;
            pf.speedBps = 0L;
            pf.completed = true;
            finishedClean = true;
            notifyUi();
        } catch (Exception failed) {
            pf.speedBps = 0L;
            if (!pf.cancelFlag.get()) {
                // what is there stays: the order is still in the queue and can resume from it
                if (!pf.url.isEmpty() && isHostsFault(app, failed))
                    HostSpeed.recordFailure(app, pf.url);
            } else if (!pf.preservePartial.get()) {
                DownloadQueue.deletePartialFile(app, target.id);
            }
        } finally {
            synchronized (PREFETCH_LOCK) {
                pf.runner = null;
                if (runningPrefetch == pf)
                    runningPrefetch = null;
                if (!finishedClean && activePrefetch == pf)
                    activePrefetch = null;
                Thread.interrupted(); // Clear any late interrupt before returning worker thread to PREFETCH_POOL
            }
            pf.done.countDown();
            notifyUi();
        }
    }

    private static final class PrefetchHandoff {
        final Prefetch pf;
        final boolean partialBusy;
        PrefetchHandoff(Prefetch pf, boolean partialBusy) {
            this.pf = pf;
            this.partialBusy = partialBusy;
        }
    }

    /** Stops and awaits any active or winding-down prefetch, returning a handoff only if it terminated cleanly for entryId. */
    private static PrefetchHandoff finishPrefetchFor(String entryId) {
        Prefetch pf;
        boolean wasActive;
        synchronized (PREFETCH_LOCK) {
            if (activePrefetch != null) {
                pf = activePrefetch;
                activePrefetch = null;
                wasActive = true;
            } else {
                pf = runningPrefetch;
                wasActive = false;
            }
        }
        if (pf == null)
            return new PrefetchHandoff(null, false);
        boolean match = entryId != null && entryId.equals(pf.entryId);
        if (wasActive)
            pf.preservePartial.set(true);
        pf.cancelFlag.set(true);
        boolean terminated = pf.done.getCount() == 0L;
        if (!terminated) {
            try {
                terminated = pf.done.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            if (!terminated) {
                interruptPrefetch(pf);
                try {
                    terminated = pf.done.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        if (!terminated)
            // without a url it has not written and, being cancelled, never will; one that must delete still can
            return new PrefetchHandoff(null, match && (!pf.url.isEmpty() || !pf.preservePartial.get()));
        return new PrefetchHandoff(
                wasActive && match && !pf.url.isEmpty() && pf.probe != null ? pf : null, false);
    }

    private static void cancelPrefetchAsync(boolean preservePartial) {
        synchronized (PREFETCH_LOCK) {
            boolean wasActive = activePrefetch != null;
            Prefetch pf = wasActive ? activePrefetch : runningPrefetch;
            if (pf != null) {
                if (wasActive || !preservePartial)
                    pf.preservePartial.set(preservePartial);
                pf.cancelFlag.set(true);
            }
        }
    }

    static void cancelPrefetch(boolean preservePartial) {
        Prefetch pf;
        boolean wasActive;
        synchronized (PREFETCH_LOCK) {
            wasActive = activePrefetch != null;
            pf = wasActive ? activePrefetch : runningPrefetch;
            activePrefetch = null;
        }
        if (pf == null)
            return;
        if (wasActive || !preservePartial)
            pf.preservePartial.set(preservePartial);
        pf.cancelFlag.set(true);
        if (pf.done.getCount() > 0L) {
            boolean done = false;
            try {
                done = pf.done.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            if (!done) {
                interruptPrefetch(pf);
                try {
                    pf.done.await(1, TimeUnit.SECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    /** Non-blocking cancellation + ordered partial deletion (safe on Android Main thread with 0 ms freeze). */
    static void cancelPrefetchAndDeletePartial(Context app, String entryId) {
        if (app == null || entryId == null || entryId.isEmpty())
            return;
        Prefetch pf = null;
        synchronized (PREFETCH_LOCK) {
            if (activePrefetch != null && entryId.equals(activePrefetch.entryId)) {
                pf = activePrefetch;
                activePrefetch = null;
            } else if (runningPrefetch != null && entryId.equals(runningPrefetch.entryId)) {
                pf = runningPrefetch;
            }
        }
        if (pf == null) {
            DownloadQueue.deletePartialFile(app, entryId);
            return;
        }
        pf.preservePartial.set(false);
        pf.cancelFlag.set(true);
        interruptPrefetch(pf);
        Context appCtx = app.getApplicationContext();
        // PREFETCH_POOL is single-threaded -> deletion runs strictly AFTER runPrefetch finishes, never racing!
        PREFETCH_POOL.execute(() -> {
            Active cur = active;
            if (cur == null || !entryId.equals(cur.entry.id))
                DownloadQueue.deletePartialFile(appCtx, entryId);
        });
        notifyUi();
    }

    /** Cancels and retargets prefetch when the user prioritizes or resumes a different queued game. */
    static void onQueueReordered(Context app, String nextUnpausedId) {
        if (app == null)
            return;
        Prefetch pf = null;
        synchronized (PREFETCH_LOCK) {
            if (activePrefetch != null && !activePrefetch.entryId.equals(nextUnpausedId)) {
                pf = activePrefetch;
                activePrefetch = null;
            }
        }
        if (pf == null)
            return;
        // it stays in the queue, so what it has stays too
        pf.preservePartial.set(true);
        pf.cancelFlag.set(true);
        interruptPrefetch(pf);
        Context appCtx = app.getApplicationContext();
        PREFETCH_POOL.execute(() -> {
            Active cur = active;
            if (cur != null && isLocalOnly(cur) && overrideNet == null) {
                Net freshNet = new Net(Net.HTTPS);
                freshNet.prefs = Transfer.prefs(appCtx);
                maybeStartNextPrefetch(appCtx, freshNet, cur);
            }
        });
        notifyUi();
    }

    interface AccountAccess {
        boolean has();
        String key() throws Exception;
    }

    static boolean isTier2DirectEntry(DownloadQueue.Entry e) {
        if (e == null || !"romsource".equals(e.kind))
            return false;
        RomSources.Spec s = RomSources.spec(e.arg1);
        return s != null && s.direct && s.speedTier >= RomSources.TIER_SLOW;
    }

    private static boolean isTier2SourceName(String sourceName) {
        if (sourceName == null || sourceName.isEmpty())
            return false;
        for (RomSources.Spec s : RomSources.directSpecsByTier(RomSources.TIER_SLOW, RomSources.TIER_ARCHIVE))
            if (s.name.equalsIgnoreCase(sourceName))
                return true;
        return false;
    }

    static boolean shouldUpgradeTier2(DownloadQueue.Entry e, String savedSource) {
        return e != null && !e.pinned && !e.isAddon() && isTier2DirectEntry(e)
                && (savedSource == null || savedSource.isEmpty());
    }

    private static String findBlueRomsMagnet(Net net, SharedPreferences sp, DownloadQueue.Entry e,
            AtomicBoolean cancelFlag) throws Exception {
        if (e == null || e.isAddon() || !sp.getBoolean("on." + BlueRoms.ID, true)
                || !BlueRoms.playable(e.system))
            return null;
        if (cancelFlag != null && cancelFlag.get())
            throw new InterruptedIOException();
        String q = Store.searchQuery(e.title);
        if (q.isEmpty())
            return null;
        List<Catalog.Game> hits = new ArrayList<>();
        Catalog.Game base = new Catalog.Game(e.title, e.system, "");
        for (Catalog.Game g : BlueRoms.fetch(net, q, e.system))
            if (g.blue != null && g.blue.canRequest() && Store.sameTitleMatch(base, g))
                hits.add(g);
        if (hits.isEmpty())
            return null;
        int regionPref = e.regio == RegionPref.AUTO ? RegionPref.current(sp) : e.regio;
        Catalog.Game best = Uitgave.beste(hits, Uitgave.naam(e), regionPref);
        if (best == null || !RegionPref.confirmed(best, regionPref))
            return null;
        if (cancelFlag != null && cancelFlag.get())
            throw new InterruptedIOException();
        return BlueRoms.selected(net, best);
    }

    private static Archives.Saved executeEntry(Context app, Net net, Active cur) throws Exception {
        DownloadQueue.Entry e = cur.entry;
        SharedPreferences sp = Transfer.prefs(app);
        Vault vault = new Vault(app);
        checkCancel(cur);
        require(DownloadMethod.permitted(sp, e), DownloadMethod.BLOCKED);
        require(Systems.hasFolder(e.system), "Geen bekende systeemmap voor dit platform.");
        require(Systems.enabled(sp, e.system), "Dit platform staat uit. Kijk bij Zichtbare platformen.");
        Uri tree = e.isAddon()
                ? Addons.destination(app, sp, e)
                : Systems.destination(app, sp, e.system);
        AccountAccess account = new AccountAccess() {
            @Override public boolean has() { return vault.has(Vault.ACCOUNT); }
            @Override public String key() throws Exception { return vault.get(Vault.ACCOUNT); }
        };
        return executeEntryWith(app, net, sp, vault, account, tree, cur);
    }

    static Archives.Saved executeEntryWith(Context app, Net net, SharedPreferences sp, Vault vault,
            AccountAccess account, Uri tree, Active cur) throws Exception {
        DownloadQueue.Entry e = cur.entry;
        PrefetchHandoff handoff = finishPrefetchFor(e.id);
        Prefetch handedOff = handoff.pf;
        boolean allowResumeFile = !handoff.partialBusy;
        checkCancel(cur);
        cur.destTree = tree;

        Files.Progress prog = makeProgress(app, net, cur);

        String method = e.method;
        if (method == null || method.isEmpty())
            method = DownloadMethod.current(sp);

        // what a pre-download already showed to be broken is not fetched from there again
        Exception broken = null;
        String brokenSource = "", brokenUrl = "";

        boolean isDirectKind = isDirectKindEntry(e);
        // Re-evaluate the *current* policy for old, paused and rescheduled orders.
        // Never consume direct partials or hand-offs in TorBox-only mode.
        boolean strict = DownloadMethod.strict(sp, e);
        if (strict) {
            require(DownloadMethod.permitted(sp, e) && !isDirectKind, DownloadMethod.BLOCKED);
            method = DownloadMethod.TORBOX;
            cur.methodBadge = "TorBox";
            takePrefetchedMirror(e.key);
        }

        // 0. Instant zero-waste handoff from pipelined background pre-download! (base games only)
        boolean prefetchMatchesPinned = !e.pinned
                || (isDirectKind && handedOff != null && handedOff.sourceUsed != null
                        && handedOff.sourceUsed.equalsIgnoreCase(e.source));
        if (!strict && !e.isAddon() && handedOff != null && prefetchMatchesPinned
                && (isDirectKind || !DownloadMethod.TORBOX.equals(method))
                && !"torbox_ref".equals(e.kind) && !"indexer".equals(e.kind)) {
            try {
                cur.methodBadge = "Direct Turbo";
                cur.sourceUsed = handedOff.sourceUsed;
                cur.fileName = handedOff.fileName;
                return transferDirectUrl(app, net, sp, tree, cur, handedOff.url, handedOff.fileName,
                        false, prog, handedOff.probe, false, allowResumeFile,
                        handedOff.referer, handedOff.maxStreams);
            } catch (Exception hx) {
                if (!shouldFailoverDirect(cur, hx))
                    throw hx;
                if (isRemotePayloadProblem(hx)) {
                    broken = hx;
                    brokenSource = handedOff.sourceUsed;
                    brokenUrl = handedOff.url;
                }
            }
        }

        // 1. Personal TorBox library reference -> always TorBox
        if ("torbox_ref".equals(e.kind) && e.refId > 0) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxRef(app, net, account, sp, tree, cur,
                    new Box.Ref(e.refWeb, e.refNews, e.refId), prog);
        }

        // 1b. Torznab/Newznab Indexer entries -> fetch descriptor & submit to TorBox
        if ("indexer".equals(e.kind)) {
            cur.methodBadge = "TorBox";
            return runViaIndexer(app, net, vault, account, sp, tree, cur, prog);
        }

        // 2. Direct ROM site entries (HexRom, ConsoleROMs, Retrostic, PS2 CHD, ROMSFUN, IA, allowlisted HTTPS)
        if (isDirectKind) {
            // NEVER submit direct ROM-site CDN URLs to TorBox webdl/createwebdownload!
            // Always download via Direct Turbo HTTPS; on unpinned Tier-2 (ROMSFUN/IA), race faster Tier-0/1 mirrors first.
            ResolvedDirect primaryResolved = null;
            ResolvedDirect slowFallback = null;
            Exception primaryErr = null;
            Set<String> triedSources = new HashSet<>();
            String savedSource = "";
            // The saved bytes came from a backup: carry on there, the chosen source would start the file anew
            if (net.transport == Net.HTTPS && !e.isAddon() && !e.pinned && allowResumeFile) {
                File part = DownloadQueue.partialFile(app, e.id);
                savedSource = DirectDownloader.savedSource(part);
                if (!savedSource.isEmpty() && !savedSource.equalsIgnoreCase(e.source)) {
                    updatePhase(app, cur, "Downloadlink ophalen…");
                    ResolvedDirect previous = previousMirror(app, net, sp, e, part, savedSource, cur.cancelFlag);
                    checkCancel(cur);
                    if (previous != null) {
                        triedSources.add(previous.sourceName.toLowerCase(Locale.ROOT));
                        try {
                            cur.methodBadge = "Direct Turbo";
                            cur.sourceUsed = previous.sourceName;
                            cur.fileName = previous.fileName;
                            return transferDirectUrl(app, net, sp, tree, cur, previous.url, previous.fileName,
                                    false, prog, previous.probe, false, allowResumeFile,
                                    previous.referer, previous.maxStreams);
                        } catch (Exception vx) {
                            if (!shouldFailoverDirect(cur, vx))
                                throw vx;
                        }
                    }
                }
            }
            // Unpinned auto "Download" on slower Tier-2 (ROMSFUN/IA): race faster Tier-0/1 mirrors first!
            boolean tier1Tried = false;
            if (net.transport == Net.HTTPS && shouldUpgradeTier2(e, savedSource)) {
                tier1Tried = true;
                ResolvedDirect prefetched = mirrorFor(e);
                if (prefetched != null && (prefetched.sourceName.equalsIgnoreCase(brokenSource)
                        || prefetched.sourceName.equalsIgnoreCase(e.source)
                        || isTier2SourceName(prefetched.sourceName)))
                    prefetched = null;
                String skipFast = brokenSource;
                if (prefetched != null) {
                    try {
                        cur.methodBadge = "Direct Turbo";
                        cur.sourceUsed = prefetched.sourceName;
                        cur.fileName = prefetched.fileName;
                        cur.oldLink = true;
                        return transferDirectUrl(app, net, sp, tree, cur, prefetched.url, prefetched.fileName,
                                false, prog, prefetched.probe, true, allowResumeFile,
                                prefetched.referer, prefetched.maxStreams);
                    } catch (Exception px) {
                        if (!shouldFailoverDirect(cur, px))
                            throw px;
                        if (px instanceof DirectDownloader.SlowMirrorException)
                            slowFallback = prefetched;
                        if (!isExpiredLink(px)) {
                            skipFast = prefetched.sourceName;
                            triedSources.add(prefetched.sourceName.toLowerCase(Locale.ROOT));
                        }
                    } finally {
                        cur.oldLink = false;
                    }
                }
                updatePhase(app, cur, "Snelste directe download zoeken…");
                List<ResolvedDirect> fastMirrors = findDirectMirrors(app, net, sp, e.title, e.system,
                        Uitgave.naam(e), e.regio, cur.cancelFlag, skipFast, "", TIER_FAST_ONLY, MIRROR_POOL);
                checkCancel(cur);
                for (int fi = 0; fi < fastMirrors.size(); fi++) {
                    ResolvedDirect fast = fastMirrors.get(fi);
                    if (!triedSources.add(fast.sourceName.toLowerCase(Locale.ROOT)))
                        continue;
                    try {
                        cur.methodBadge = "Direct Turbo";
                        cur.sourceUsed = fast.sourceName;
                        cur.fileName = fast.fileName;
                        return transferDirectUrl(app, net, sp, tree, cur, fast.url, fast.fileName,
                                false, prog, fast.probe, true, allowResumeFile,
                                fast.referer, fast.maxStreams);
                    } catch (Exception fx) {
                        if (!shouldFailoverDirect(cur, fx))
                            throw fx;
                        if (fx instanceof DirectDownloader.SlowMirrorException && slowFallback == null)
                            slowFallback = fast;
                    }
                }
            }
            triedSources.add(e.source.toLowerCase(Locale.ROOT));
            for (int linkTry = 0; linkTry < 2; linkTry++) {
                try {
                    cur.methodBadge = "Direct Turbo";
                    cur.sourceUsed = e.source;
                    updatePhase(app, cur, linkTry == 0 ? "Downloadlink ophalen…" : "Downloadlink vernieuwen…");
                    primaryResolved = resolveEntryDirectUrl(net, sp, e, cur.cancelFlag, prog);
                    checkCancel(cur);
                    cur.fileName = primaryResolved.fileName;
                    cur.methodBadge = "Direct Turbo";
                    if (linkTry == 0 && broken != null && brokenUrl.equals(primaryResolved.url))
                        throw broken;
                    return transferDirectUrl(app, net, sp, tree, cur, primaryResolved.url, primaryResolved.fileName,
                            false, prog, primaryResolved.probe, net.transport == Net.HTTPS && !e.isAddon() && !e.pinned,
                            allowResumeFile, primaryResolved.referer, primaryResolved.maxStreams);
                } catch (Exception ex) {
                    if (!shouldFailoverDirect(cur, ex))
                        throw ex;
                    boolean canRefreshExpired = linkTry == 0 && allowResumeFile
                            && isExpiredLink(ex) && !isNotFound404(ex)
                            && DirectDownloader.savedPartialBytes(DownloadQueue.partialFile(app, e.id)) > 0L;
                    if (canRefreshExpired)
                        continue;
                    primaryErr = ex;
                    if (ex instanceof DirectDownloader.SlowMirrorException && primaryResolved != null)
                        slowFallback = primaryResolved;
                    break;
                }
            }
            if (e.isAddon() && !e.pinned && !isTooLarge(primaryErr)) {
                Archives.Saved addonBackup = tryAddonFailover(app, net, sp, account, tree, cur, method, prog,
                        allowResumeFile);
                if (addonBackup != null)
                    return addonBackup;
            }
            if (net.transport == Net.HTTPS && !e.isAddon() && !e.pinned) {
                updatePhase(app, cur, primaryErr instanceof DirectDownloader.SlowMirrorException
                        ? "Traag · snellere directe spiegel zoeken…"
                        : "Andere directe spiegel zoeken…");
                List<ResolvedDirect> backups = findDirectMirrors(app, net, sp, e.title, e.system, Uitgave.naam(e), e.regio,
                        cur.cancelFlag, e.source, "", tier1Tried ? TIER_SLOW_ONLY : TIER_ALL, MIRROR_POOL);
                checkCancel(cur);
                for (int bi = 0; bi < backups.size(); bi++) {
                    ResolvedDirect backup = backups.get(bi);
                    if (!triedSources.add(backup.sourceName.toLowerCase(Locale.ROOT)))
                        continue;
                    boolean hasAnother = bi + 1 < backups.size();
                    try {
                        cur.methodBadge = "Direct Turbo";
                        cur.sourceUsed = backup.sourceName;
                        cur.fileName = backup.fileName;
                        return transferDirectUrl(app, net, sp, tree, cur, backup.url, backup.fileName,
                                false, prog, backup.probe, hasAnother, allowResumeFile,
                                backup.referer, backup.maxStreams);
                    } catch (Exception bx) {
                        if (!shouldFailoverDirect(cur, bx))
                            throw bx;
                        if (bx instanceof DirectDownloader.SlowMirrorException && slowFallback == null)
                            slowFallback = backup;
                    }
                }
            }
            // If all faster backups failed/missing and we had a working slow mirror, finish cleanly on it!
            if (!e.pinned && slowFallback != null) {
                try {
                    cur.methodBadge = "Direct Turbo";
                    cur.sourceUsed = slowFallback.sourceName;
                    cur.fileName = slowFallback.fileName;
                    return transferDirectUrl(app, net, sp, tree, cur, slowFallback.url, slowFallback.fileName,
                            false, prog, slowFallback.probe, false, allowResumeFile,
                            slowFallback.referer, slowFallback.maxStreams);
                } catch (Exception sx) {
                    if (!shouldFailoverDirect(cur, sx))
                        throw sx;
                    primaryErr = sx;
                }
            }
            // TorBox strictly as LAST resort (only when TorBox reserve is active & linked, via BlueRoms magnet —
            // NEVER submit direct ROM-site URLs to TorBox webdl/createwebdownload! Always preserve primaryErr on fallback failure.)
            boolean allowTorBoxReserve = !DownloadMethod.DIRECT.equals(method);
            if (allowTorBoxReserve && !e.isAddon() && !e.pinned && account.has() && !isTooLarge(primaryErr)) {
                try {
                    checkCancel(cur);
                    updatePhase(app, cur, "Direct mislukt · TorBox als laatste keuze…");
                    String magnet = findBlueRomsMagnet(net, sp, e, cur.cancelFlag);
                    if (magnet != null && !magnet.isEmpty()) {
                        checkCancel(cur);
                        cur.methodBadge = "TorBox (reserve)";
                        cur.sourceUsed = BlueRoms.NAME;
                        return runViaTorBoxSubmit(app, net, account, sp, tree, cur, magnet, prog);
                    }
                } catch (Exception tbErr) {
                    if (cur.stoppedByUser.get() || cur.pausedByUser.get() || cur.pausedByWifi.get()
                            || cur.pausedBySystem || cur.cancelFlag.get() || Thread.currentThread().isInterrupted())
                        throw tbErr;
                    cur.taakOnbruikbaar = true;
                }
                cur.methodBadge = "Direct Turbo";
                cur.sourceUsed = e.source;
            }
            throw primaryErr;
        }

        // 2b. Non-allowlisted HTTPS / GitHub Release / WebDL catalog links -> submit via TorBox WebDL
        if ("direct".equals(e.kind) && e.link.startsWith("https://")) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxSubmit(app, net, account, sp, tree, cur, e.link, prog);
        }

        // 3. Magnet / BlueRoms entries -> Addon entries and explicit "Andere bestanden" picks (e.pinned)
        //    go strictly to their exact torrent via TorBox (NEVER hijacked to direct mirrors!);
        //    unpinned base games ("Download") race DIRECT TURBO mirrors first with TorBox strictly last resort.
        if (e.isAddon() || e.pinned || DownloadMethod.TORBOX.equals(method)) {
            String srcName = !e.source.isEmpty() ? e.source
                    : ("blueroms".equals(e.kind) ? BlueRoms.NAME : "deze bron");
            cur.methodBadge = "TorBox";
            cur.sourceUsed = srcName;
            if (!account.has())
                throw new Problem("Koppel eerst TorBox om via " + srcName + " te downloaden.");
            updatePhase(app, cur, "Magnet ophalen…");
            String magnet = resolveEntryMagnet(net, e);
            checkCancel(cur);
            return runViaTorBoxSubmit(app, net, account, sp, tree, cur, magnet, prog);
        }

        // Step 1 (AUTO & DIRECT): Check instant Store-prefetched mirror first (0 ms!), then race ALL direct HTTPS mirrors!
        Exception lastDirectErr = null;
        if (DownloadMethod.DIRECT.equals(method) || net.transport == Net.HTTPS) {
            cur.methodBadge = "Direct Turbo";
            ResolvedDirect prefetched = mirrorFor(e);
            ResolvedDirect slowFallback = null;
            String skipSource = brokenSource;
            if (prefetched != null && prefetched.sourceName.equalsIgnoreCase(brokenSource))
                prefetched = null;
            // first the mirror the saved bytes came from: any other one starts the file anew
            if (net.transport == Net.HTTPS && allowResumeFile) {
                File part = DownloadQueue.partialFile(app, e.id);
                String savedSource = DirectDownloader.savedSource(part);
                if (!savedSource.isEmpty() && !fitsPartial(prefetched, part, savedSource)) {
                    updatePhase(app, cur, "Snelste directe download zoeken…");
                    ResolvedDirect previous = previousMirror(app, net, sp, e, part, savedSource, cur.cancelFlag);
                    checkCancel(cur);
                    if (previous != null)
                        prefetched = previous;
                }
            }
            if (prefetched != null) {
                try {
                    cur.sourceUsed = prefetched.sourceName;
                    cur.fileName = prefetched.fileName;
                    cur.oldLink = true;
                    return transferDirectUrl(app, net, sp, tree, cur, prefetched.url, prefetched.fileName,
                            false, prog, prefetched.probe, net.transport == Net.HTTPS, allowResumeFile,
                            prefetched.referer, prefetched.maxStreams);
                } catch (Exception px) {
                    if (!shouldFailoverDirect(cur, px))
                        throw px;
                    lastDirectErr = px;
                    if (px instanceof DirectDownloader.SlowMirrorException)
                        slowFallback = prefetched;
                    // an expired link says nothing about the source: it may hand out a fresh one
                    if (!isExpiredLink(px))
                        skipSource = prefetched.sourceName;
                } finally {
                    cur.oldLink = false;
                }
            }
            updatePhase(app, cur, slowFallback != null
                    ? "Traag · snellere directe spiegel zoeken…"
                    : "Snelste directe download zoeken…");
            List<ResolvedDirect> mirrors = findDirectMirrors(app, net, sp, e.title, e.system, Uitgave.naam(e), e.regio,
                    cur.cancelFlag, skipSource, "", TIER_ALL, MIRROR_POOL);
            checkCancel(cur);
            for (int mi = 0; mi < mirrors.size(); mi++) {
                ResolvedDirect mirror = mirrors.get(mi);
                boolean hasBackup = mi + 1 < mirrors.size();
                try {
                    cur.methodBadge = "Direct Turbo";
                    cur.sourceUsed = mirror.sourceName;
                    cur.fileName = mirror.fileName;
                    return transferDirectUrl(app, net, sp, tree, cur, mirror.url, mirror.fileName,
                            false, prog, mirror.probe, hasBackup, allowResumeFile,
                            mirror.referer, mirror.maxStreams);
                } catch (Exception mx) {
                    if (!shouldFailoverDirect(cur, mx))
                        throw mx;
                    lastDirectErr = mx;
                    if (mx instanceof DirectDownloader.SlowMirrorException && slowFallback == null)
                        slowFallback = mirror;
                }
            }
            // If all faster alternatives failed/missing and we had a working slow mirror, finish cleanly on it!
            if (slowFallback != null) {
                try {
                    cur.methodBadge = "Direct Turbo";
                    cur.sourceUsed = slowFallback.sourceName;
                    cur.fileName = slowFallback.fileName;
                    return transferDirectUrl(app, net, sp, tree, cur, slowFallback.url, slowFallback.fileName,
                            false, prog, slowFallback.probe, false, allowResumeFile,
                            slowFallback.referer, slowFallback.maxStreams);
                } catch (Exception sx) {
                    if (!shouldFailoverDirect(cur, sx))
                        throw sx;
                    lastDirectErr = sx;
                }
            }
            if (DownloadMethod.DIRECT.equals(method)) {
                if (lastDirectErr != null)
                    throw lastDirectErr;
                throw new Problem("Geen directe spiegel gevonden voor " + e.title
                        + ". Zet TorBox als reserve aan bij Instellingen › Downloads & bronnen.");
            }
        }

        // Step 2 (AUTO LAST RESORT): Only when ZERO direct mirrors worked, fall back to TorBox if linked!
        boolean hasTb = account.has();
        if (!hasTb) {
            if (lastDirectErr != null)
                throw lastDirectErr;
            throw new Problem("Geen directe spiegel gevonden. Koppel optioneel TorBox bij Instellingen › TorBox als reserve.");
        }
        updatePhase(app, cur, "Geen directe spiegel · TorBox starten…");
        String magnet = resolveEntryMagnet(net, e);
        checkCancel(cur);
        cur.methodBadge = "TorBox (reserve)";
        cur.sourceUsed = e.source;
        return runViaTorBoxSubmit(app, net, account, sp, tree, cur, magnet, prog);
    }

    private static boolean isRemotePayloadProblem(Exception ex) {
        if (!(ex instanceof Problem) || ex.getMessage() == null)
            return false;
        String msg = ex.getMessage().toLowerCase(Locale.ROOT);
        return msg.contains("zip beschadigd") || msg.contains("7z beschadigd")
                || msg.contains("ongeldig zip") || msg.contains("ongeldig 7z")
                || msg.contains("onverwacht archief") || msg.contains("onverwacht bestandsformaat")
                || msg.contains("geen spel voor") || msg.contains("geen losse spellen")
                || msg.contains("te veel bestanden") || msg.contains("versleuteld 7z")
                || msg.contains("verdachte compressie");
    }

    /** An archive above what can be unpacked: another mirror may offer a smaller form. */
    private static boolean isTooLarge(Exception ex) {
        String msg = ex instanceof Problem && ex.getMessage() != null ? ex.getMessage() : "";
        return msg.contains("groter dan 4 GiB") || msg.contains("groter dan 8 GiB")
                || msg.contains("groter dan 16 GiB");
    }

    static boolean isNotFound404(Throwable ex) {
        String msg = ex instanceof Problem && ex.getMessage() != null ? ex.getMessage() : "";
        return msg.contains("HTTP 404");
    }

    static boolean isProbeHostFault(Throwable ex) {
        if (ex == null || isNotFound404(ex))
            return false;
        if (Net.isCertError(ex) || ex instanceof java.net.SocketTimeoutException)
            return true;
        if (ex instanceof Problem) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage();
            return msg.matches("(?s).*HTTP (?:429|5[0-9]{2}).*") || msg.contains("ongeldig bestandstype");
        }
        return false;
    }

    private static boolean isExpiredLink(Exception ex) {
        String msg = ex instanceof Problem && ex.getMessage() != null ? ex.getMessage() : "";
        return msg.contains("niet meer beschikbaar") || msg.matches("(?s).*HTTP (403|404|410).*");
    }

    /** Attempts failover to another registered Addons.Provider when a direct Update/DLC download fails. */
    private static Archives.Saved tryAddonFailover(Context app, Net net, SharedPreferences sp,
            AccountAccess account, Uri tree, Active cur, String method, Files.Progress prog,
            boolean allowResumeFile) throws Exception {
        DownloadQueue.Entry e = cur.entry;
        Addons.Offer wanted = Addons.Offer.fromQueueEntry(e);
        if (wanted == null)
            return null;
        String failedType = "romsource".equals(e.kind) ? e.arg1 : e.kind;
        int sep = e.title.lastIndexOf(" · ");
        String baseTitle = sep > 0 ? e.title.substring(0, sep) : e.title;
        String q = Store.searchQuery(baseTitle);
        if (q.isEmpty())
            return null;
        Catalog.Game base = new Catalog.Game(baseTitle, e.system, "");
        boolean allowTorBoxReserve = !DownloadMethod.DIRECT.equals(method) && account != null && account.has();
        for (Addons.Provider p : Addons.providers()) {
            String pType = p.sourceType();
            if (pType == null || pType.isEmpty() || pType.equalsIgnoreCase(failedType))
                continue;
            if (!sp.getBoolean("on." + RomSources.id(pType), true))
                continue;
            boolean isBlue = BlueRoms.TYPE.equals(pType);
            if (isBlue && !allowTorBoxReserve)
                continue;
            if (!RomSources.supported(pType, e.system))
                continue;
            try {
                checkCancel(cur);
                List<Catalog.Game> hits = RomSources.fetch(net, pType, q, e.system, 1);
                for (Catalog.Game cand : hits) {
                    if (!Store.sameTitleMatch(base, cand))
                        continue;
                    if (isBlue && cand.blue != null && cand.blue.details == null) {
                        try {
                            BlueRoms.details(net, cand.blue);
                        } catch (Exception ignored) {
                            continue;
                        }
                    }
                    if (!p.supports(cand))
                        continue;
                    List<Addons.Offer> alts = p.list(net, cand);
                    for (Addons.Offer alt : alts) {
                        if (!Addons.matchesOffer(wanted, alt))
                            continue;
                        checkCancel(cur);
                        if (isBlue) {
                            DownloadQueue.Entry prevEntry = cur.entry;
                            try {
                                String magnet = BlueRoms.selected(net, cand);
                                cur.entry = prevEntry.withAddonFile(alt.fileName);
                                cur.methodBadge = "TorBox (reserve)";
                                cur.sourceUsed = BlueRoms.NAME;
                                return runViaTorBoxSubmit(app, net, account, sp, tree, cur, magnet, prog);
                            } catch (Exception bx) {
                                cur.entry = prevEntry;
                                throw bx;
                            }
                        }
                        Catalog.Game dlGame = new Catalog.Game(e.title, e.system, alt.sourceName);
                        dlGame.file = "";
                        String u = Addons.resolveOffer(net, alt, dlGame, cur.cancelFlag, prog);
                        String fn = dlGame.file.isEmpty() ? RomText.safeFileFromUrl(u) : dlGame.file;
                        cur.methodBadge = "Direct Turbo";
                        cur.sourceUsed = alt.sourceName;
                        cur.fileName = fn;
                        return transferDirectUrl(app, net, sp, tree, cur, u, fn, false, prog, null, false, allowResumeFile);
                    }
                }
            } catch (Exception fx) {
                if (cur.stoppedByUser.get() || cur.pausedByUser.get() || cur.pausedByWifi.get()
                        || cur.pausedBySystem || cur.cancelFlag.get() || Thread.currentThread().isInterrupted())
                    throw fx;
                if (isBlue)
                    cur.taakOnbruikbaar = true;
            }
        }
        cur.methodBadge = "Direct Turbo";
        cur.sourceUsed = e.source;
        return null;
    }

    /** False when the failure is our own connection rather than the server. */
    private static boolean isHostsFault(Context app, Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause())
            if (t instanceof java.net.UnknownHostException)
                return false;
        return !noNetwork(app);
    }

    /** The expected hash belongs to the file of the chosen source, not to the one of a stand-in. */
    private static String expectedSha1(Active cur) {
        return cur.sourceUsed == null || cur.sourceUsed.equalsIgnoreCase(cur.entry.source)
                ? cur.entry.expectedSha1 : "";
    }

    static boolean fitsPartial(ResolvedDirect mirror, File part, String savedSource) {
        if (mirror == null)
            return false;
        if (mirror.probe == null)
            return mirror.sourceName.equalsIgnoreCase(savedSource);
        return DirectDownloader.savedPartialBytes(part, mirror.probe.totalBytes, mirror.probe.identity) > 0L;
    }

    /** Asks only the source the saved bytes came from; null when it no longer offers that same file. */
    private static ResolvedDirect previousMirror(Context app, Net net, SharedPreferences sp, DownloadQueue.Entry e,
            File part, String savedSource, AtomicBoolean cancelFlag) {
        for (ResolvedDirect r : findDirectMirrors(app, net, sp, e.title, e.system, Uitgave.naam(e), e.regio,
                cancelFlag, "", savedSource))
            if (fitsPartial(r, part, savedSource))
                return r;
        return null;
    }

    private static boolean shouldFailoverDirect(Active cur, Exception ex) {
        if (cur == null || cur.stoppedByUser.get() || cur.pausedByUser.get()
                || cur.pausedByWifi.get() || cur.committing
                || cur.cancelFlag.get() || Thread.currentThread().isInterrupted())
            return false;
        // without a network another mirror only overwrites the partial file
        if (cur.offline())
            return false;
        if (isLocalOnly(cur) && !isRemotePayloadProblem(ex))
            return false;
        if (ex instanceof Problem) {
            String msg = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase(Locale.ROOT);
            if (msg.contains("bestaat al") || msg.contains("opslagruimte") || msg.contains("rom-map")
                    || msg.contains("wi-fi") || msg.contains("systeemmap")
                    || msg.contains("platform") || msg.contains("komt niet overeen"))
                return false;
        }
        return true;
    }

    private static Archives.Saved runViaIndexer(Context app, Net net, Vault vault, AccountAccess account,
            SharedPreferences sp, Uri tree, Active cur, Files.Progress prog) throws Exception {
        DownloadQueue.Entry e = cur.entry;
        String tbKey = account.key();
        require(tbKey != null, "Koppel eerst je TorBox-account bij Instellingen.");
        Catalog.Source src = null;
        try {
            JSONArray raw = new JSONArray(sp.getString("sources", "[]"));
            for (int i = 0; i < raw.length(); i++) {
                Catalog.Source cand = new Catalog.Source(raw.getJSONObject(i));
                if (cand.id.equals(e.arg1)) {
                    src = cand;
                    break;
                }
            }
        } catch (Exception ignored) {
        }
        require(src != null, "Indexer niet meer geconfigureerd in Instellingen.");
        String idxKey = vault.get(src.id);
        String[] parts = e.arg2.split("\\|", 3);
        boolean news = parts.length > 0 && "1".equals(parts[0]);
        String guid = parts.length > 1 && !parts[1].isEmpty() ? parts[1] : null;
        String fname = parts.length > 2 && !parts[2].isEmpty() ? parts[2] : null;
        String link = e.link.isEmpty() ? null : e.link;
        Indexer idx = new Indexer(src, guid, link, fname);
        updatePhase(app, cur, news ? "NZB ophalen…" : "Torrent ophalen…");
        byte[] desc = idx.descriptor(net, src, idxKey);
        checkCancel(cur);
        Box box = new Box(net, tbKey);
        prog.phase("TorBox voorbereiden");
        Box.Ref ref = news ? box.news(desc, Systems.keep(sp, e.system)) : box.submit(null, desc);
        cur.entry = cur.entry.withTorBoxRef(ref);
        DownloadQueue.updateEntry(app, cur.entry);
        return runViaTorBoxRef(app, net, account, sp, tree, cur, ref, prog);
    }

    static final class ResolvedDirect {
        final String url, fileName, sourceName, referer;
        final DirectDownloader.Probe probe;
        final long probeMs;
        final int maxStreams;
        ResolvedDirect(String url, String fileName, String sourceName) {
            this(url, fileName, sourceName, null, Long.MAX_VALUE, "", DirectDownloader.TURBO_STREAMS);
        }
        ResolvedDirect(String url, String fileName, String sourceName,
                DirectDownloader.Probe probe, long probeMs) {
            this(url, fileName, sourceName, probe, probeMs, "", DirectDownloader.TURBO_STREAMS);
        }
        ResolvedDirect(String url, String fileName, String sourceName,
                DirectDownloader.Probe probe, long probeMs, String referer, int maxStreams) {
            this.url = url;
            this.fileName = fileName;
            this.sourceName = sourceName;
            this.probe = probe;
            this.probeMs = probeMs;
            this.referer = referer == null ? "" : referer;
            this.maxStreams = Math.max(1, Math.min(DirectDownloader.TURBO_STREAMS, maxStreams));
        }
        /** From another region than was asked for: only when there is nothing better, and the page tells it. */
        boolean vreemd;
        ResolvedDirect uitgave(boolean vreemd) {
            this.vreemd = vreemd;
            return this;
        }
        boolean turboCapable() {
            return probe != null && probe.rangeSupported;
        }
        boolean isChd() {
            return Ps2Chd.NAME.equals(sourceName)
                    || (fileName != null && "chd".equals(Systems.ext(fileName)));
        }
        long probeBytes() {
            return probe != null && probe.totalBytes > 0L ? probe.totalBytes : -1L;
        }
    }

    static ResolvedDirect resolveEntryDirectUrl(Net net, SharedPreferences sp, DownloadQueue.Entry e,
            AtomicBoolean cancelFlag, Files.Progress prog)
            throws Exception {
        String url = e.link;
        String file = e.expectedFile;
        String referer = "";
        int maxStreams = DirectDownloader.TURBO_STREAMS;
        int regionPref = e.regio == RegionPref.AUTO ? RegionPref.current(sp) : e.regio;
        if (e.isAddon()) {
            Addons.Offer addonOffer = Addons.Offer.fromQueueEntry(e);
            if (addonOffer != null && Addons.providerForOffer(addonOffer) != null) {
                Catalog.Game g = new Catalog.Game(e.title, e.system, e.source);
                // Clear label-derived expectedFile so the provider sets the true CDN filename (.zip/.7z/.nsp)
                g.file = "";
                url = Addons.resolveOffer(net, addonOffer, g, cancelFlag, prog);
                file = g.file.isEmpty() ? RomText.safeFileFromUrl(url) : g.file;
            }
        } else {
            String srcType = null, srcKey = null;
            if ("romsource".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
                srcType = e.arg1;
                srcKey = e.arg2;
            } else if ("hexrom".equals(e.kind) && !e.arg1.isEmpty()) {
                srcType = RomSources.HEXROM;
                srcKey = e.arg1;
            } else if ("consoleroms".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
                srcType = RomSources.CONSOLEROMS;
                srcKey = e.arg1 + "/" + e.arg2;
            } else if ("retrostic".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
                srcType = RomSources.RETROSTIC;
                srcKey = e.arg1 + "/" + e.arg2;
            } else if ("ps2chd".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
                srcType = RomSources.PS2CHD;
                srcKey = e.arg1 + "/" + e.arg2;
            }
            if (srcType != null) {
                Catalog.Game g = new Catalog.Game(e.title, e.system, RomSources.name(srcType));
                g.file = e.expectedFile;
                g.region = e.region;
                g.gekozen = e.pinned && e.regio == RegionPref.AUTO;
                g.variant = e.variant;
                g.edition = e.edition;
                g.variantFormat = e.variantFormat;
                g.crc32 = e.crc32;
                g.md5 = e.md5;
                g.sha1 = e.expectedSha1;
                g.offer = new RomSources.Offer(srcType, e.title, e.system, srcKey, e.link, e.expectedBytes,
                        e.expectedFile, e.picture, e.region, e.genre, e.description, e.crc32, e.md5, e.expectedSha1);
                RomSources.ResolvedDownload rd = RomSources.resolveDownloadDetailed(net, g, regionPref, cancelFlag, prog);
                url = rd.url;
                referer = rd.referer;
                maxStreams = rd.maxStreams;
                if (!rd.fileName.isEmpty())
                    file = rd.fileName;
                else if (!g.file.isEmpty())
                    file = g.file;
            }
        }
        require(url != null && url.startsWith("https://"), "Geen directe downloadlink gevonden.");
        if (file == null || file.isEmpty()) {
            file = RomText.safeFileFromUrl(url);
            if (file.isEmpty()) {
                String cleanTitle = e.title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}]+", " ")
                        .replaceAll("\\s+", " ").trim();
                if (cleanTitle.isEmpty()) cleanTitle = "game";
                if (cleanTitle.length() > 140) cleanTitle = cleanTitle.substring(0, 140).trim();
                file = Files.safe(cleanTitle + ".zip");
            }
        }
        if (!e.isAddon() && (e.regio != RegionPref.AUTO || !e.pinned))
            require(!RegionPref.conflicts(file, regionPref), ReleaseFiles.MISMATCH);
        return new ResolvedDirect(url, file, e.source, null, Long.MAX_VALUE, referer, maxStreams);
    }

    private static String resolveEntryMagnet(Net net, DownloadQueue.Entry e) throws Exception {
        if (e.link != null && e.link.startsWith("magnet:"))
            return e.link;
        if ("blueroms".equals(e.kind)) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, BlueRoms.NAME);
            // Pass g.title (already truncated to 100 chars by Catalog.Game) so BlueRoms.selected() equality always matches!
            g.blue = new BlueRoms.Offer(g.title, e.system, e.arg2, e.arg1, e.picture, e.releaseDate,
                    e.score, e.expectedBytes);
            return BlueRoms.selected(net, g);
        }
        throw new Problem("Geen geldige magnet voor dit spel.");
    }

    /** Concurrently searches enabled fast direct HTTPS ROM mirrors, live-probing to pick the fastest Range-capable server first. */
    static ResolvedDirect findDirectMirror(Context app, Net net, SharedPreferences sp,
            String title, String system) {
        return findDirectMirror(app, net, sp, title, system, null);
    }

    static ResolvedDirect findDirectMirror(Context app, Net net, SharedPreferences sp,
            String title, String system, AtomicBoolean cancelFlag) {
        List<ResolvedDirect> ranked = findDirectMirrors(app, net, sp, title, system, cancelFlag, "");
        return ranked.isEmpty() ? null : ranked.get(0);
    }

    private static ResolvedDirect verifyDirectCandidate(Context app, Net net, String url, String fileName,
            String sourceName, AtomicBoolean cancelFlag) throws Exception {
        return verifyDirectCandidate(app, net, url, fileName, sourceName, cancelFlag, "", DirectDownloader.TURBO_STREAMS);
    }

    private static ResolvedDirect verifyDirectCandidate(Context app, Net net, String url, String fileName,
            String sourceName, AtomicBoolean cancelFlag, String referer, int maxStreams) throws Exception {
        if (net != null && net.transport != Net.HTTPS)
            return new ResolvedDirect(url, fileName, sourceName, null, Long.MAX_VALUE, referer, maxStreams);
        long t0 = SystemClock.elapsedRealtime();
        DirectDownloader.Probe probe;
        try {
            probe = DirectDownloader.probe(url, false, cancelFlag, referer);
        } catch (Exception ex) {
            if (app != null && (cancelFlag == null || !cancelFlag.get())
                    && isProbeHostFault(ex) && isHostsFault(app, ex))
                HostSpeed.recordFailure(app, url, false);
            throw ex;
        }
        long dt = Math.max(1L, SystemClock.elapsedRealtime() - t0);
        if (oversized(fileName, probe.totalBytes))
            return null;
        return new ResolvedDirect(url, fileName, sourceName, probe, dt, referer, maxStreams);
    }

    static boolean oversized(String fileName, long bytes) {
        String ext = fileName == null ? "" : Systems.ext(fileName);
        return "zip".equals(ext) && bytes > Archives.LIMIT || "7z".equals(ext) && bytes > Archives.TOTAL;
    }

    private static ResolvedDirect marked(ResolvedDirect candidate, boolean vreemd) {
        return candidate == null ? null : candidate.uitgave(vreemd);
    }

    private static boolean asks(String source, String skip, String only) {
        return !source.equalsIgnoreCase(skip) && (only.isEmpty() || source.equalsIgnoreCase(only));
    }

    /** Races enabled direct mirrors in parallel and returns live verified mirrors sorted fastest Turbo-first. */
    static List<ResolvedDirect> findDirectMirrors(Context app, Net net, SharedPreferences sp,
            String title, String system, AtomicBoolean cancelFlag, String excludeSource) {
        return findDirectMirrors(app, net, sp, title, system, title, RegionPref.AUTO, cancelFlag, excludeSource);
    }

    private static final int TIER_ALL = 0, TIER_FAST_ONLY = 1, TIER_SLOW_ONLY = 2;

    /**
     * gevraagd = everything known about the release that was chosen (see Uitgave.naam): only the same disc and kind may
     * stand in for it. regio = the region of a release that was picked by hand; AUTO = follow the preference.
     */
    static List<ResolvedDirect> findDirectMirrors(Context app, Net net, SharedPreferences sp,
            String title, String system, String gevraagd, int regio, AtomicBoolean cancelFlag, String excludeSource) {
        return findDirectMirrors(app, net, sp, title, system, gevraagd, regio, cancelFlag, excludeSource, "",
                TIER_ALL, PREFETCH_MIRROR_POOL);
    }

    /** Races ONLY Tier-0/1 fast direct mirrors (PS2 CHD, HexRom, Edge Emulation, ConsoleROMs, Retrostic, MDK Arcade). */
    static List<ResolvedDirect> findFastDirectMirrors(Context app, Net net, SharedPreferences sp,
            String title, String system, String gevraagd, int regio, AtomicBoolean cancelFlag, String excludeSource) {
        return findDirectMirrors(app, net, sp, title, system, gevraagd, regio, cancelFlag, excludeSource, "",
                TIER_FAST_ONLY, PREFETCH_MIRROR_POOL);
    }

    /** onlySource = ask just this one source; empty = all of them. */
    private static List<ResolvedDirect> findDirectMirrors(Context app, Net net, SharedPreferences sp,
            String title, String system, String gevraagd, int regio, AtomicBoolean cancelFlag, String excludeSource,
            String onlySource) {
        return findDirectMirrors(app, net, sp, title, system, gevraagd, regio, cancelFlag, excludeSource, onlySource,
                TIER_ALL, MIRROR_POOL);
    }

    private static Callable<ResolvedDirect> mirrorTask(Context app, Net net, Catalog.Game base,
            String type, String srcName, String q, String system, String wens, int regionPref,
            AtomicBoolean tierCancel) {
        return () -> {
            List<Catalog.Game> hits = new ArrayList<>();
            for (Catalog.Game g : RomSources.fetch(net, type, q, system, 1))
                if (Store.sameTitleMatch(base, g))
                    hits.add(g);
            if (hits.isEmpty())
                return null;
            Catalog.Game g = Uitgave.beste(hits, wens, regionPref);
            if (g == null)
                return null;
            RomSources.ResolvedDownload rd = RomSources.resolveDownloadDetailed(net, g, regionPref, tierCancel, null);
            String u = rd.url;
            String fn = !rd.fileName.isEmpty() ? rd.fileName
                    : (g.file.isEmpty() ? RomText.safeFileFromUrl(u) : g.file);
            // some sources only name the file itself once its page has been opened
            String fullName = Uitgave.naam(g) + " " + fn;
            if (!Uitgave.past(wens, fullName) || RegionPref.conflicts(fn, regionPref)
                    || regionPref != RegionPref.AUTO && !RegionPref.includes(RegionPref.tagsOf(fn), regionPref)
                            && !RegionPref.confirmed(g, regionPref))
                return null;
            return marked(verifyDirectCandidate(app, net, u, fn, srcName, tierCancel, rd.referer, rd.maxStreams),
                    Uitgave.vreemd(fullName, regionPref));
        };
    }

    private static List<ResolvedDirect> findDirectMirrors(Context app, Net net, SharedPreferences sp,
            String title, String system, String gevraagd, int regio, AtomicBoolean cancelFlag, String excludeSource,
            String onlySource, int tierMode, ExecutorService mirrorPool) {
        if (DownloadMethod.strict(sp))
            return Collections.emptyList();
        String q = Store.searchQuery(title);
        if (q.isEmpty() || system == null || system.isEmpty())
            return Collections.emptyList();
        if (cancelFlag != null && cancelFlag.get())
            return Collections.emptyList();
        final int regionPref = regio == RegionPref.AUTO ? RegionPref.current(sp) : regio;
        final String wens = gevraagd == null || gevraagd.isEmpty() ? title : gevraagd;
        final String skip = excludeSource == null ? "" : excludeSource;
        final Catalog.Game base = new Catalog.Game(title, system, "");
        boolean liveProbe = net == null || net.transport == Net.HTTPS;
        if (tierMode != TIER_SLOW_ONLY) {
            AtomicBoolean tier1Cancel = new AtomicBoolean(false);
            List<Callable<ResolvedDirect>> tier1Tasks = new ArrayList<>();
            for (RomSources.Spec spec : RomSources.directSpecsByTier(RomSources.TIER_CHD, RomSources.TIER_FAST)) {
                if (asks(spec.name, skip, onlySource)
                        && sp.getBoolean("on." + RomSources.id(spec.type), true)
                        && RomSources.supported(spec.type, system)) {
                    tier1Tasks.add(mirrorTask(app, net, base, spec.type, spec.name, q, system, wens,
                            regionPref, tier1Cancel));
                }
            }
            boolean waitForChd = liveProbe && asks(Ps2Chd.NAME, skip, onlySource)
                    && sp.getBoolean("on." + Ps2Chd.ID, true) && Ps2Chd.supported(system);
            List<ResolvedDirect> fast = raceMirrorsRanked(app, tier1Tasks, cancelFlag, tier1Cancel,
                    14, liveProbe, waitForChd, mirrorPool);
            if (tierMode == TIER_FAST_ONLY || !fast.isEmpty() || (cancelFlag != null && cancelFlag.get()))
                return fast;
        }
        // Tier 2/3: countdown / archive direct HTTPS mirrors (ROMSFUN, RomsPure, Internet Archive) — STILL before TorBox!
        AtomicBoolean tier2Cancel = new AtomicBoolean(false);
        List<Callable<ResolvedDirect>> tier2 = new ArrayList<>();
        for (RomSources.Spec spec : RomSources.directSpecsByTier(RomSources.TIER_SLOW, RomSources.TIER_ARCHIVE)) {
            if (asks(spec.name, skip, onlySource)
                    && sp.getBoolean("on." + RomSources.id(spec.type), true)
                    && RomSources.supported(spec.type, system)) {
                tier2.add(mirrorTask(app, net, base, spec.type, spec.name, q, system, wens,
                        regionPref, tier2Cancel));
            }
        }
        return raceMirrorsRanked(app, tier2, cancelFlag, tier2Cancel, 20, liveProbe, false, mirrorPool);
    }

    static List<ResolvedDirect> raceMirrorsRanked(List<Callable<ResolvedDirect>> tasks,
            AtomicBoolean cancelFlag, int timeoutSeconds, boolean preferTurboWait) {
        return raceMirrorsRanked(null, tasks, cancelFlag, new AtomicBoolean(false), timeoutSeconds,
                preferTurboWait, false, MIRROR_POOL);
    }

    static List<ResolvedDirect> raceMirrorsRanked(List<Callable<ResolvedDirect>> tasks,
            AtomicBoolean cancelFlag, AtomicBoolean raceCancel, int timeoutSeconds, boolean preferTurboWait) {
        return raceMirrorsRanked(null, tasks, cancelFlag, raceCancel, timeoutSeconds,
                preferTurboWait, false, MIRROR_POOL);
    }

    static List<ResolvedDirect> raceMirrorsRanked(Context app, List<Callable<ResolvedDirect>> tasks,
            AtomicBoolean cancelFlag, AtomicBoolean raceCancel, int timeoutSeconds,
            boolean preferTurboWait, boolean waitForChd) {
        return raceMirrorsRanked(app, tasks, cancelFlag, raceCancel, timeoutSeconds,
                preferTurboWait, waitForChd, MIRROR_POOL);
    }

    /**
     * Races direct mirrors concurrently and sorts live winners by HostSpeed score:
     * 1) Healthy hosts over recently failed hosts,
     * 2) Ready-to-play .chd on disc consoles (zero extraction, smaller files),
     * 3) HTTP 206 Range support (4-stream Turbo HTTPS!),
     * 4) Proven historical throughput (MB/s EMA) + live measured TTFB probe latency.
     */
    static List<ResolvedDirect> raceMirrorsRanked(Context app, List<Callable<ResolvedDirect>> tasks,
            AtomicBoolean cancelFlag, AtomicBoolean raceCancel, int timeoutSeconds,
            boolean preferTurboWait, boolean waitForChd, ExecutorService pool) {
        if (tasks.isEmpty())
            return Collections.emptyList();
        ExecutorCompletionService<ResolvedDirect> ecs = new ExecutorCompletionService<>(
                pool != null ? pool : MIRROR_POOL);
        List<Future<ResolvedDirect>> futs = new ArrayList<>(tasks.size());
        for (Callable<ResolvedDirect> t : tasks) {
            futs.add(ecs.submit(() -> {
                if ((cancelFlag != null && cancelFlag.get()) || raceCancel.get())
                    return null;
                Net.CancelScope scopeRef = Net.openCancelScope(raceCancel);
                try {
                    return t.call();
                } catch (Exception ignored) {
                    return null;
                } finally {
                    scopeRef.close();
                }
            }));
        }
        long hardDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        long softDeadline = hardDeadline;
        boolean hasTurbo = false;
        boolean hasChd = false;
        List<ResolvedDirect> found = new ArrayList<>();
        int remaining = futs.size();
        try {
            while (remaining > 0) {
                if (cancelFlag != null && cancelFlag.get()) {
                    Net.cancelActive(raceCancel);
                    return Collections.emptyList();
                }
                long leftNs = Math.min(hardDeadline, softDeadline) - System.nanoTime();
                if (leftNs <= 0L)
                    break;
                long sliceMs = Math.min(150L, Math.max(1L, TimeUnit.NANOSECONDS.toMillis(leftNs)));
                Future<ResolvedDirect> doneFut = ecs.poll(sliceMs, TimeUnit.MILLISECONDS);
                if (doneFut == null)
                    continue;
                remaining--;
                try {
                    ResolvedDirect res = doneFut.get();
                    if (res != null) {
                        found.add(res);
                        if (res.isChd())
                            hasChd = true;
                        if (!preferTurboWait)
                            break;
                        long now = System.nanoTime();
                        if (res.vreemd) {
                            softDeadline = Math.min(softDeadline, now + TimeUnit.MILLISECONDS.toNanos(2500L));
                        } else if (res.turboCapable()) {
                            if (res.isChd()) {
                                hasTurbo = true;
                                softDeadline = Math.min(softDeadline, now + TimeUnit.MILLISECONDS.toNanos(350L));
                            } else if (!hasTurbo) {
                                hasTurbo = true;
                                long waitMs = (waitForChd && !hasChd) ? 1500L : 350L;
                                softDeadline = Math.min(softDeadline, now + TimeUnit.MILLISECONDS.toNanos(waitMs));
                            }
                        } else if (!hasTurbo && found.size() == 1) {
                            softDeadline = Math.min(softDeadline, now + TimeUnit.MILLISECONDS.toNanos(1500L));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } finally {
            Net.cancelActive(raceCancel);
            for (Future<ResolvedDirect> f : futs)
                f.cancel(true);
        }
        found.sort((a, b) -> {
            if (a.vreemd != b.vreemd)
                return a.vreemd ? 1 : -1;
            long sa = HostSpeed.score(app, a.url, a.isChd(), a.turboCapable(), a.probeMs);
            long sb = HostSpeed.score(app, b.url, b.isChd(), b.turboCapable(), b.probeMs);
            int cmp = Long.compare(sb, sa);
            return cmp != 0 ? cmp : Long.compare(a.probeMs, b.probeMs);
        });
        return found;
    }

    private static boolean isPrimaryVolume(Uri tree) {
        return StorageBudget.shared(tree);
    }

    private static Archives.Saved transferDirectUrl(Context app, Net net, SharedPreferences sp, Uri tree,
            Active cur, String url, String rawFileName, boolean allowCloudCdn, Files.Progress prog,
            DirectDownloader.Probe preProbed, boolean allowSlowAbort, boolean allowResumeFile)
            throws Exception {
        return transferDirectUrl(app, net, sp, tree, cur, url, rawFileName, allowCloudCdn, prog,
                preProbed, allowSlowAbort, allowResumeFile, "", DirectDownloader.TURBO_STREAMS);
    }

    private static Archives.Saved transferDirectUrl(Context app, Net net, SharedPreferences sp, Uri tree,
            Active cur, String url, String rawFileName, boolean allowCloudCdn, Files.Progress prog,
            DirectDownloader.Probe preProbed, boolean allowSlowAbort, boolean allowResumeFile,
            String referer, int maxStreams)
            throws Exception {
        checkCancel(cur);
        require(!DownloadMethod.strict(sp, cur.entry), DownloadMethod.BLOCKED);
        String name = (rawFileName == null || rawFileName.isEmpty()) ? "" : HexRom.sanitizeFileName(rawFileName);
        if (name.isEmpty())
            name = HexRom.safeFileFromUrl(url);
        if (name.isEmpty())
            name = Files.safe(https(url).getPath());
        require(acceptsEntryName(cur.entry, name), ReleaseFiles.MISMATCH);
        cur.fileName = name;
        String system = cur.entry.system;
        boolean zip = Systems.ext(name).equals("zip");
        boolean sevenZ = Systems.ext(name).equals("7z");
        boolean archive = zip || sevenZ;
        boolean keep = !cur.entry.isAddon() && Systems.keep(sp, system);
        boolean sameVolAsCache = isPrimaryVolume(tree);
        // Pre-flight destination name check BEFORE downloading multi-GB files!
        if (!archive || keep)
            Files.checkDestinationName(app.getContentResolver(), tree, name);
        prog.phase("Downloaden");
        File resumeFile = allowResumeFile ? DownloadQueue.partialFile(app, cur.entry.id) : null;
        DirectDownloader.noteSource(resumeFile, cur.sourceUsed);
        long dlStartMs = SystemClock.elapsedRealtime();
        cur.stagedLocally = false;
        cur.singleStreamDlUrl = "";
        cur.singleStreamDlStartMs = 0L;
        cur.singleStreamDlBytes = 0L;
        cur.singleStreamDlElapsedMs = 0L;
        boolean succeeded = false;
        boolean slowAborted = false;
        boolean unusable = false; // the file itself is wrong, so resuming it would only repeat that
        final String checkedName = name;
        try (Reply r = DirectDownloader.open(app, net, url, allowCloudCdn, prog, cur.cancelFlag,
                new DirectDownloader.Preflight() {
                    public void check(long total) throws Exception {
                        cur.totalBytes = total;
                        StorageBudget.before(app, tree, checkedName, total, 0, false);
                    }
                    public void staged(long total, long reused) throws Exception {
                        cur.totalBytes = total;
                        StorageBudget.before(app, tree, checkedName, total, reused, true);
                    }
                }, sameVolAsCache, resumeFile, cur.preservePartial, preProbed, allowSlowAbort,
                referer, maxStreams)) {
            cur.stagedLocally = r.localFile != null;
            cur.openStream = r;
            long stagedElapsedMs = cur.stagedLocally ? (SystemClock.elapsedRealtime() - dlStartMs) : 0L;
            long stagedDeltaBytes = cur.stagedLocally && r.size > 0L ? Math.max(0L, r.size - r.resumedBytes) : 0L;
            if (!cur.stagedLocally && net.transport == Net.HTTPS) {
                cur.singleStreamDlUrl = url;
                cur.singleStreamDlStartMs = dlStartMs;
            }
            long exactSize = r.size > 0 ? r.size : -1L;
            if (exactSize > 0)
                cur.totalBytes = exactSize;
            Archives.Saved result;
            if (!archive && exactSize < 0) {
                r.expectedSha1 = Transfer.downloadDigest(name, expectedSha1(cur), cur.entry.romSha1);
                r.romSha1 = cur.entry.romSha1;
                Uri savedUri = Files.saveAs(app.getContentResolver(), tree, name, -1L, r, prog);
                result = new Archives.Saved(savedUri, name, Math.max(0L, cur.doneBytes));
            } else {
                long itemSize = exactSize > 0 ? exactSize : Math.max(1L, cur.entry.expectedBytes);
                Box.Item item = new Box.Item(new JSONObject()
                        .put("id", 0)
                        .put("name", name)
                        .put("size", itemSize));
                result = saveStreamToSaf(app, sp, tree, cur, item, r, prog);
            }
            if (cur.stagedLocally) {
                cur.networkBytes = stagedDeltaBytes;
                cur.networkMillis = stagedElapsedMs;
            }
            // Record HostSpeed ONLY after payload/archive validation & SAF save succeed!
            if (net.transport == Net.HTTPS) {
                if (cur.stagedLocally) {
                    if (stagedDeltaBytes > 0L)
                        HostSpeed.recordSuccess(app, url, stagedDeltaBytes, stagedElapsedMs);
                } else if (cur.singleStreamDlBytes > 0L && cur.singleStreamDlElapsedMs > 0L) {
                    HostSpeed.recordSuccess(app, url, cur.singleStreamDlBytes, cur.singleStreamDlElapsedMs);
                } else if (!archive) {
                    long measuredBytes = exactSize > 0L ? exactSize : result.size;
                    if (measuredBytes > 0L)
                        HostSpeed.recordSuccess(app, url, measuredBytes, SystemClock.elapsedRealtime() - dlStartMs);
                }
            }
            succeeded = true;
            return result;
        } catch (Exception ex) {
            slowAborted = ex instanceof DirectDownloader.SlowMirrorException;
            String msg = ex instanceof Problem && ex.getMessage() != null ? ex.getMessage() : "";
            unusable = isRemotePayloadProblem(ex) || msg.contains("komt niet overeen") || msg.contains("wijkt af");
            if (net.transport == Net.HTTPS && shouldFailoverDirect(cur, ex) && !isTooLarge(ex)
                    && !isNotFound404(ex) && !(cur.oldLink && isExpiredLink(ex)) && isHostsFault(app, ex))
                HostSpeed.recordFailure(app, url, slowAborted);
            throw ex;
        } finally {
            boolean localOnly = isLocalOnly(cur);
            cur.openStream = null;
            cur.stagedLocally = false;
            cur.singleStreamDlUrl = "";
            if (!succeeded && !localOnly && !cur.committing && !cur.stoppedByUser.get() && !cur.pausedByUser.get()
                    && net.transport == Net.HTTPS && wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)) {
                cur.pausedByWifi.set(true);
                cur.preservePartial.set(true);
            }
            // Clean up only after extraction/SAF save exits. Saved bytes survive network and local errors.
            if (allowResumeFile && (succeeded || unusable || cur.stoppedByUser.get()
                    || (!cur.preservePartial.get() && !slowAborted && DirectDownloader.savedPartialBytes(
                            DownloadQueue.partialFile(app, cur.entry.id)) <= 0L)))
                DownloadQueue.deletePartialFile(app, cur.entry.id);
        }
    }

    private static Archives.Saved runViaTorBoxSubmit(Context app, Net net, AccountAccess account,
            SharedPreferences sp, Uri tree, Active cur, String linkOrMagnet, Files.Progress prog)
            throws Exception {
        String key = account.key();
        require(key != null, "Koppel eerst je TorBox-account bij Instellingen.");
        Box box = new Box(net, key);
        prog.phase("TorBox voorbereiden");
        Box.Ref ref;
        try {
            ref = box.submit(linkOrMagnet, null);
        } catch (Problem p) {
            // the same torrent for another file (add-ons of one game): carry on with the one that is there
            ref = String.valueOf(p.getMessage()).startsWith("Al toegevoegd") ? box.existing(linkOrMagnet) : null;
            if (ref == null)
                throw p;
        }
        // Immediately persist Box.Ref so pausing/Wi-Fi drop resumes this existing job instead of hitting DUPLICATE!
        cur.entry = cur.entry.withTorBoxRef(ref);
        DownloadQueue.updateEntry(app, cur.entry);
        return runViaTorBoxRef(app, net, account, sp, tree, cur, ref, prog);
    }

    private static Archives.Saved runViaTorBoxRef(Context app, Net net, AccountAccess account,
            SharedPreferences sp, Uri tree, Active cur, Box.Ref ref, Files.Progress prog)
            throws Exception {
        String key = account.key();
        require(key != null, "Koppel eerst je TorBox-account bij Instellingen.");
        Box box = new Box(net, key);
        Box.State ready = null;
        int emptyReadyCount = 0;
        int[] delays = {2000, 3000, 5000, 8000, 12000, 15000};
        for (int attempt = 0; attempt < 360; attempt++) {
            checkCancel(cur);
            Box.State st;
            try {
                st = box.state(ref);
            } catch (Problem p) {
                cur.taakOnbruikbaar = String.valueOf(p.getMessage()).startsWith("TorBox weigert deze aanvraag");
                throw p;
            }
            cur.seeds = st.seeds;
            cur.peers = st.peers;
            cur.cloudSpeed = st.speed;
            if (st.ready && !st.files.isEmpty()) {
                ready = st;
                break;
            }
            if (st.ready && st.files.isEmpty()) {
                emptyReadyCount++;
                cur.taakOnbruikbaar = emptyReadyCount > 2;
                require(emptyReadyCount <= 2, "Geen ondersteund los bestand.");
            } else {
                emptyReadyCount = 0;
            }
            cur.phase = st.label;
            cur.progress = st.percent;
            prog.update(st.percent);
            long wait = delays[Math.min(attempt, delays.length - 1)];
            sleepCancelable(cur, wait);
        }
        cur.taakOnbruikbaar = true;
        require(ready != null && !ready.files.isEmpty(), "TorBox kon dit bestand niet gereedmaken.");
        Box.Item item = pickBestTorBoxItem(ready.files, cur.entry);
        require(item != null, "Geen passend spelbestand voor " + Systems.label(cur.entry.system) + ".");
        cur.taakOnbruikbaar = false;
        cur.fileName = item.name;
        cur.totalBytes = item.size;
        StorageBudget.before(app, tree, item.name, item.size, 0, false);
        prog.phase("Downloaden");
        cur.stagedLocally = false;
        try (Reply r = box.open(ref, item)) {
            cur.stagedLocally = r.localFile != null;
            cur.openStream = r;
            return saveStreamToSaf(app, sp, tree, cur, item, r, prog);
        } finally {
            cur.openStream = null;
        }
    }

    /** Whether two names state a different version or Title ID. */
    private static boolean conflicts(String wanted, String found) {
        String v1 = Addons.versionToken(wanted), v2 = Addons.versionToken(found);
        String t1 = Addons.switchTitleId(wanted), t2 = Addons.switchTitleId(found);
        return !v1.isEmpty() && !v2.isEmpty() && !v1.equals(v2)
                || !t1.isEmpty() && !t2.isEmpty() && !t1.equalsIgnoreCase(t2);
    }

    static Box.Item pickBestTorBoxItem(List<Box.Item> files, DownloadQueue.Entry e) {
        List<Box.Item> fit = new ArrayList<>();
        for (Box.Item f : files)
            if (Systems.fits(e.system, f.name))
                fit.add(f);
        if (fit.isEmpty())
            return null;
        // Strict addon selection: match exact requested addon file first, then addon kind — NEVER download base game!
        if (e.isAddon()) {
            String want = e.addonFile.isEmpty() ? e.expectedFile : e.addonFile;
            if (!want.isEmpty()) {
                for (Box.Item f : fit)
                    if (f.name.equalsIgnoreCase(want))
                        return f;
                String wantNorm = Store.normalize(OwnedRoms.stripExt(want));
                if (!wantNorm.isEmpty()) {
                    for (Box.Item f : fit)
                        if (Store.normalize(OwnedRoms.stripExt(f.name)).equals(wantNorm))
                            return f;
                }
            }
            List<Box.Item> sameKind = new ArrayList<>();
            for (Box.Item f : fit)
                if (e.addonKind.equals(Addons.classify(e.system, f.name)))
                    sameKind.add(f);
            // never another version or another pack: one with the same Title ID or version, or else the only one
            String tid = Addons.switchTitleId(want);
            String version = Addons.UPDATE.equals(e.addonKind) ? Addons.versionToken(want) : "";
            List<Box.Item> same = new ArrayList<>();
            for (Box.Item f : sameKind)
                if (!conflicts(want, f.name) && (!tid.isEmpty() && tid.equalsIgnoreCase(Addons.switchTitleId(f.name))
                        || !version.isEmpty() && version.equals(Addons.versionToken(f.name))))
                    same.add(f);
            if (same.size() == 1)
                return same.get(0);
            return sameKind.size() == 1 && !conflicts(want, sameKind.get(0).name) ? sameKind.get(0) : null;
        }
        // A task can contain several regional releases of the same game. Size and
        // directory order are never evidence of a match.
        List<String> names = new ArrayList<>();
        for (Box.Item f : fit)
            names.add(f.name);
        int result = chooseTaskFile(names, e, false);
        return result < 0 ? null : fit.get(result);
    }

    /** Apply this both to the server's file list and to the game inside an archive. */
    static boolean acceptsEntryName(DownloadQueue.Entry e, String name) {
        if (e.isAddon())
            return true;
        if (Addons.isAddonKind(Addons.classify(e.system, name))
                || RegionPref.conflicts(name, e.regio))
            return false;
        if (e.regio == RegionPref.AUTO && e.variant.isEmpty() && !e.pinned)
            return true;
        String wanted = e.edition.isEmpty() ? Uitgave.naam(e) : e.edition;
        return Uitgave.sameRevision(wanted, name)
                && (Uitgave.disc(name) == 0 ? Uitgave.zelfdeSoort(wanted, name) : Uitgave.past(wanted, name));
    }

    static int chooseTaskFile(List<String> games, DownloadQueue.Entry e, boolean insideArchive) {
        if (e.isAddon())
            return autoPickGame(games, e.title, e.system, true);
        int exact = -1, best = -1, score = Integer.MAX_VALUE;
        boolean tied = false;
        Catalog.Game target = new Catalog.Game(Guide.title(e.title), e.system, "");
        for (int i = 0; i < games.size(); i++) {
            String name = games.get(i).split("\n", 2)[0];
            if (!acceptsEntryName(e, name))
                continue;
            if (name.equalsIgnoreCase(e.expectedFile)) {
                if (exact >= 0)
                    return -1;
                exact = i;
                continue;
            }
            if (games.size() == 1 && !insideArchive) {
                best = i;
                continue;
            }
            if (!Store.sameName(target, new Catalog.Game(name, e.system, "")))
                continue;
            if (e.regio != RegionPref.AUTO && !RegionPref.includes(RegionPref.tagsOf(name), e.regio))
                continue;
            int rank = RegionPref.rankFileName(name, e.regio);
            if (rank < score) {
                best = i;
                score = rank;
                tied = false;
            } else if (rank == score) {
                tied = true;
            }
        }
        if (exact >= 0)
            return exact;
        if (!insideArchive && e.pinned && !e.expectedFile.isEmpty()
                && ("blueroms".equals(e.kind) || "torbox_ref".equals(e.kind)))
            return -1;
        return tied ? -1 : best;
    }

    private static Archives.Saved saveStreamToSaf(Context app, SharedPreferences sp, Uri tree,
            Active cur, Box.Item item, Reply r, Files.Progress prog) throws Exception {
        String system = cur.entry.system;
        boolean zip = Systems.ext(item.name).equals("zip");
        boolean sevenZ = Systems.ext(item.name).equals("7z");
        boolean archive = zip || sevenZ;
        boolean isAddon = cur.entry.isAddon();
        boolean keep = !isAddon && Systems.keep(sp, system);
        if (!archive || keep) {
            if (r.size < 0)
                Files.checkDestinationName(app.getContentResolver(), tree, item.name);
            else
                Files.checkDestination(app.getContentResolver(), tree, item);
        }
        if (r.size >= 0 && zip)
            require(item.size <= Archives.LIMIT, "ZIP groter dan 8 GiB.");
        if (r.size >= 0 && sevenZ)
            require(item.size <= Archives.TOTAL, "7Z groter dan 8 GiB.");
        r.expectedSha1 = Transfer.downloadDigest(item.name, expectedSha1(cur), cur.entry.romSha1);
        r.romSha1 = cur.entry.romSha1;
        checkCancel(cur);
        if (zip)
            return Archives.unpack(app, tree, item, r, prog, system, keep, isAddon);
        if (sevenZ)
            return Archives.unpack7z(app, tree, item, r, prog, system, keep, isAddon);
        if (r.localFile != null && r.localFile.exists())
            prog.phase("Opslaan");
        return new Archives.Saved(Files.save(app.getContentResolver(), tree, item, r, prog),
                item.name, item.size > 0 ? item.size : Math.max(0L, r.size));
    }

    private static void recordSuccess(Context app, Uri tree, Active cur, Archives.Saved saved) {
        SharedPreferences sp = Transfer.prefs(app);
        String system = cur.entry.system;
        boolean isAddon = cur.entry.isAddon();
        String m3uName = (!isAddon && tree != null) ? Playlists.autoCreateIfMultiDisc(app, tree, system, saved.name) : null;
        String destPath = tree != null
                ? Systems.location(Files.parentId(tree))
                : Systems.path(sp, system);
        String historyEntry = "Opgeslagen in " + destPath + "\n"
                + saved.name + Main.size(saved.size);
        JSONArray recent = new JSONArray();
        try {
            recent.put(new JSONObject()
                    .put("title", cur.entry.title)
                    .put("system", system)
                    .put("key", cur.entry.key)
                    .put("task", cur.entry.id)
                    .put("release", cur.entry.releaseKey())
                    .put("region", cur.entry.region)
                    .put("edition", cur.entry.edition)
                    .put("format", cur.entry.variantFormat)
                    .put("version", cur.entry.version)
                    .put("language", cur.entry.language)
                    .put("file", saved.name)
                    .put("size", saved.size)
                    .put("path", destPath)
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
        final String toastMsg = isAddon
                ? Addons.success(cur.entry)
                : m3uName != null
                        ? "Opgeslagen ✓  ·  " + saved.name + "  (+ " + m3uName + ")"
                        : "Opgeslagen ✓  ·  " + saved.name;
        MAIN.post(() -> {
            Main m = Main.live;
            if (m != null) {
                m.voorraad.erbij(cur.entry.key, system, !isAddon);
                if (!isAddon && m.store != null && m.store.matches(cur.entry))
                    m.store.gelukt(cur.entry.key);
                m.refreshLocal();
                m.playSfx(SoundEngine.FAV_ON);
                m.toast(toastMsg);
                m.status();
            }
        });
    }

    private static Files.Progress makeProgress(Context app, Net net, Active cur) {
        return new Files.Progress() {
            String marker;
            @Override
            public void check() throws InterruptedIOException {
                if (cur.stoppedByUser.get())
                    checkCancel(cur);
                if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app) && !cur.committing
                        && !cur.stoppedByUser.get() && !cur.pausedByUser.get() && !isLocalOnly(cur)
                        && "Downloaden".equals(cur.phase)) {
                    cur.pausedByWifi.set(true);
                    cur.preservePartial.set(true);
                    cur.cancelFlag.set(true);
                    throw new InterruptedIOException("Wi-Fi verbroken");
                }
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
                cur.committing = false;
                if (marker != null)
                    Transfer.prefs(app).edit().remove(marker).apply();
            }
            @Override
            public void commit() throws Exception {
                check();
                cur.committing = true;
            }
            @Override
            public synchronized void phase(String s) throws Exception {
                long now = SystemClock.elapsedRealtime();
                if ("Downloaden".equals(s)) {
                    cur.networkBytes = 0;
                    cur.networkMillis = 0;
                }
                // Snapshot exact single-stream download throughput BEFORE transitioning into archive verification/extraction!
                if ("Downloaden".equals(cur.phase) && !"Downloaden".equals(s)
                        && !cur.singleStreamDlUrl.isEmpty() && cur.singleStreamDlStartMs > 0L
                        && cur.singleStreamDlBytes == 0L && cur.doneBytes > 0L) {
                    cur.singleStreamDlBytes = cur.doneBytes;
                    cur.singleStreamDlElapsedMs = Math.max(1L, now - cur.singleStreamDlStartMs);
                }
                cur.phase = s;
                cur.progress = 0;
                cur.lastNotifMs = 0;
                cur.doneBytes = 0;
                cur.speedBps = 0;
                cur.lastByteMs = 0L;
                cur.phaseStartMs = now;
                cur.speedStartMs = 0L;
                cur.speedStartBytes = 0L;
                if ("Downloaden".equals(s))
                    cancelPrefetchAsync(true);
                if (isLocalOnly(cur))
                    maybeStartNextPrefetch(app, net, cur);
                refreshNotification(app);
                notifyUi();
            }
            @Override
            public synchronized void transferred(long done, long total) throws Exception {
                if (cur.stoppedByUser.get())
                    checkCancel(cur);
                long now = SystemClock.elapsedRealtime();
                if (now - cur.lastWifiCheckMs >= 1000L) {
                    cur.lastWifiCheckMs = now;
                    if (wifiOnlyEnabled(app) && !isWifiOrUnmetered(app) && !cur.committing
                            && !cur.stoppedByUser.get() && !cur.pausedByUser.get() && !isLocalOnly(cur)
                            && "Downloaden".equals(cur.phase)) {
                        cur.pausedByWifi.set(true);
                        cur.preservePartial.set(true);
                        cur.cancelFlag.set(true);
                        throw new InterruptedIOException("Wi-Fi verbroken");
                    }
                }
                if (!cur.stagedLocally && "Downloaden".equals(cur.phase) && cur.phaseStartMs > 0) {
                    cur.networkBytes = done;
                    cur.networkMillis = now - cur.phaseStartMs;
                }
                if (done > cur.doneBytes) {
                    cur.doneBytes = done;
                    cur.lastByteMs = now;
                }
                if (total > 0)
                    cur.totalBytes = total;
                if (cur.speedStartMs == 0) {
                    cur.speedStartMs = now;
                    cur.speedStartBytes = cur.doneBytes;
                    return;
                }
                long dt = now - cur.speedStartMs;
                if (dt >= 700) {
                    long inst = Math.max(0L, (cur.doneBytes - cur.speedStartBytes) * 1000L / dt);
                    long prev = cur.speedBps;
                    cur.speedBps = prev > 0L ? (prev * 4L + inst * 6L) / 10L : inst;
                    if (dt >= 2500) {
                        cur.speedStartMs = now;
                        cur.speedStartBytes = cur.doneBytes;
                    }
                }
            }
            @Override
            public boolean allowsRelease(String filename) {
                return acceptsEntryName(cur.entry, filename);
            }
            @Override
            public int choose(List<String> games) throws Exception {
                if (games.isEmpty())
                    return -1;
                // When running unattended in background/swiped away, auto-pick the exact title match cleanly!
                Main m = Main.live;
                if (m == null || !m.active)
                    return autoPickGame(games, cur);
                phase("Kies één spel");
                CompletableFuture<Integer> answer = new CompletableFuture<>();
                MAIN.post(() -> {
                    Main live = Main.live;
                    if (live == null || !live.active || cur.cancelFlag.get()) {
                        answer.complete(cur.cancelFlag.get() ? -1 : autoPickGame(games, cur));
                        return;
                    }
                    AlertDialog dialog = live.show(live.dialog("Archief   ·   " + cur.entry.system)
                                    .setAdapter(live.sheets.rows(games, false), (d, i) -> answer.complete(i))
                                    .setNegativeButton("Annuleren", (d, i) -> answer.complete(-1)),
                            false);
                    dialog.setOnCancelListener(d -> answer.complete(-1));
                    dialog.setOnDismissListener(d -> {
                        if (live.current == dialog) {
                            live.current = null;
                            live.currentGame = null;
                            live.versions = null;
                            live.nav.page = null;
                            if (live.primary != null)
                                live.primary.refresh();
                            if (live.second != null)
                                live.second.refresh();
                        }
                        if (!answer.isDone())
                            answer.complete(cur.cancelFlag.get() ? -1 : autoPickGame(games, cur));
                    });
                    answer.whenComplete((v, err) -> MAIN.post(() -> {
                        if (dialog.isShowing())
                            dialog.dismiss();
                    }));
                });
                int picked = -1;
                try {
                    for (int n = 0; n < 300; n++) {
                        check();
                        try {
                            picked = answer.get(500, TimeUnit.MILLISECONDS);
                            return picked;
                        } catch (TimeoutException ignored) {
                        }
                    }
                    picked = autoPickGame(games, cur);
                    return picked;
                } finally {
                    answer.complete(autoPickGame(games, cur));
                    if (!cur.cancelFlag.get() && picked >= 0)
                        phase("Uitpakken");
                }
            }
            @Override
            public synchronized void update(int pct) throws Exception {
                check();
                int clamped = Math.max(0, Math.min(100, pct));
                if (clamped < cur.progress && clamped > 0)
                    return;
                long now = SystemClock.elapsedRealtime();
                if (now - cur.lastNotifMs < 350 && clamped < 100 && clamped > 0)
                    return;
                cur.lastNotifMs = now;
                cur.progress = clamped;
                refreshNotification(app);
                notifyUi();
            }
        };
    }

    private static int autoPickGame(List<String> games, Active cur) {
        return chooseTaskFile(games, cur.entry, true);
    }

    /** The file with the right title; for a game never an update or DLC while the archive holds anything else. */
    static int autoPickGame(List<String> games, String title, String system, boolean addon) {
        if (games.isEmpty())
            return -1;
        Catalog.Game target = new Catalog.Game(title, system, "");
        int plain = -1, named = -1;
        for (int i = 0; i < games.size(); i++) {
            String leaf = games.get(i).split("\n", 2)[0];
            boolean fits = addon || !Addons.isAddonKind(Addons.classify(system, leaf));
            boolean sameName = Store.sameName(target, new Catalog.Game(leaf, system, ""));
            if (fits && sameName)
                return i;
            if (fits && plain < 0)
                plain = i;
            if (sameName && named < 0)
                named = i;
        }
        return plain >= 0 ? plain : Math.max(0, named);
    }

    private static void updatePhase(Context app, Active cur, String phase) {
        cur.phase = phase;
        // the numbers of a broken-off try do not belong to this step
        cur.progress = 0;
        cur.doneBytes = 0;
        cur.speedBps = 0;
        cur.lastNotifMs = 0;
        refreshNotification(app);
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

    static void refreshNotification(Context app) {
        Active cur = active;
        if (cur == null)
            return;
        if (Build.VERSION.SDK_INT < 34 && !Transfer.canNotify(app))
            return;
        Transfer service;
        JobParameters params;
        synchronized (BackgroundRunner.class) {
            service = activeJobService;
            params = activeJobParams;
        }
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
            if (nm != null) {
                nm.cancel(NOTIF_ID);
                if (DownloadService.instance == null)
                    nm.cancel(DownloadService.FG_ID);
            }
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
            String folder = cur.entry.isAddon()
                    ? (cur.destTree != null ? Systems.location(Files.parentId(cur.destTree))
                            : Addons.displayPath(Transfer.prefs(app), cur.entry))
                    : Systems.path(Transfer.prefs(app), cur.entry.system);
            String shortText = T.ui("Opgeslagen in") + " " + T.ui(folder) + Main.size(saved.size)
                    + " · " + T.ui(cur.methodBadge);
            Notification n = new Notification.Builder(app, Transfer.CHANNEL_DONE)
                    .setSmallIcon(Dop.icoon(app, "dop_klaar"))
                    .setContentTitle(T.ui("Download klaar") + " ✓  ·  " + cur.entry.title)
                    .setContentText(shortText)
                    .setStyle(new Notification.BigTextStyle().bigText(shortText + "\n" + T.ui("Bestand") + ": " + saved.name))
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
                    .setSmallIcon(Dop.icoon(app, "dop_klaar"))
                    .setContentTitle(T.ui("Alle " + count + " downloads voltooid ✓"))
                    .setContentText(T.ui("Laatste") + ": " + lastTitle + " · " + T.ui("klaar om te spelen!"))
                    .setContentIntent(view)
                    .setAutoCancel(true)
                    .build();
            nm.notify(DONE_BASE_ID + 99, n);
        } catch (Exception ignored) {
        }
    }

    private static void notifyItemFailed(Context app, Active cur, String title, String icon, String why) {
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
                    .setSmallIcon(Dop.icoon(app, icon))
                    .setContentTitle(T.ui(title) + "  ·  " + cur.entry.title)
                    .setContentText(T.ui(why))
                    .setStyle(new Notification.BigTextStyle().bigText(T.ui(why)))
                    .setContentIntent(view)
                    .setAutoCancel(true)
                    .build();
            nm.notify(DONE_BASE_ID + 98, n);
        } catch (Exception ignored) {
        }
    }
}
