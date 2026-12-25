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
    static final ExecutorService MIRROR_POOL = newMirrorPool();
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static ExecutorService newMirrorPool() {
        ThreadPoolExecutor exec = new ThreadPoolExecutor(
                12, 12, 30L, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
        exec.allowCoreThreadTimeOut(true);
        return exec;
    }

    static volatile Active active;
    static volatile String startingKey = "";
    static volatile boolean running;
    static volatile boolean stopLoop;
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
        long lastNotifMs, speedStartMs, speedStartBytes, lastWifiCheckMs;

        Active(DownloadQueue.Entry e) {
            entry = opdracht = e;
            displayGame = e.toDisplayGame();
            methodBadge = DownloadMethod.shortBadge(e.method);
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
            String sp = Transfer.Task.formatSpeed(speedBps);
            if (!sp.isEmpty() && numericPhase)
                sb.append("  ·  ").append(sp);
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

    /** Atomically deduplicates against active & queued downloads and starts the background engine if idle. */
    static synchronized int enqueue(Context context, DownloadQueue.Entry entry, Net netForTests) {
        Context app = context.getApplicationContext();
        if (netForTests != null && netForTests.transport != Net.HTTPS)
            overrideNet = netForTests;
        // NEVER enqueue a duplicate of a game that is already actively downloading or starting!
        if (isActiveKey(entry.key))
            return 0;
        Active curActive = active;
        String activeId = curActive != null ? curActive.entry.id : null;
        int existingRank = 0;
        for (DownloadQueue.Entry qe : DownloadQueue.all(app)) {
            if (activeId != null && activeId.equals(qe.id))
                continue;
            if (!qe.paused)
                existingRank++;
            if (entry.key.equals(qe.key))
                return Math.max(1, existingRank);
        }
        DownloadQueue.add(app, entry);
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
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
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
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setExtras(extras)
                    .build();
            js.schedule(std);
        } catch (Exception ignored) {
        }
    }

    /** Pauses the currently running download while preserving Direct Turbo partial progress on disk! */
    static boolean pauseActive(Context context) {
        Active cur = active;
        if (cur == null || cur.committing)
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
        Context app = context.getApplicationContext();
        Active cur = active;
        if (cur != null && !cur.committing) {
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
            DownloadQueue.clear(app);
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
            DownloadQueue.Entry wifiDeferredEntry = null;
            try {
                // Ensure platform definitions are loaded even when Android cold-starts in the background!
                Systems.init(app);
                try {
                    if (overrideNet == null) {
                        cm = app.getSystemService(ConnectivityManager.class);
                        if (cm != null) {
                            wifiCallback = new ConnectivityManager.NetworkCallback() {
                                private void checkWifi() {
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
                    Active cur;
                    synchronized (BackgroundRunner.class) {
                        if (stopLoop)
                            break;
                        // Keep active entry persisted in downloadQueueV2 until terminal finish/cancel so OS kills never lose it!
                        DownloadQueue.Entry next = DownloadQueue.peekNextUnpaused(app);
                        if (next == null)
                            break;
                        cur = new Active(next);
                        active = cur;
                        startingKey = "";
                    }
                    if (wakeLock != null) {
                        try { wakeLock.acquire(4L * 60L * 60L * 1000L); } catch (Exception ignored) {}
                    }
                    Downloads.bewaar(app);
                    Downloads.vergeet(cur.entry.key);
                    refreshNotification(app);
                    notifyUi();
                    try {
                        Archives.Saved saved = executeEntry(app, net, cur);
                        DownloadQueue.removeCompleted(app, cur.entry.id);
                        Uri destTree = null;
                        try {
                            destTree = Systems.destination(app, Transfer.prefs(app), cur.entry.system);
                        } catch (Exception ignored) {
                        }
                        recordSuccess(app, destTree, cur, saved);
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
                            notifyItemFailed(app, cur, "Gepauzeerd door Android — blijft bovenaan in de wachtrij.");
                            MAIN.post(() -> {
                                Main m = Main.live;
                                if (m != null)
                                    m.toast(cur.entry.title + ": gepauzeerd — blijft in de wachtrij.");
                            });
                        } else if (!cur.cancelFlag.get()) {
                            String why = message(e);
                            // first on the list of broken downloads, then out of the queue: it is always in one of them
                            Downloads.mislukt(cur.taakOnbruikbaar ? cur.opdracht : cur.entry, why);
                            DownloadQueue.removeCompleted(app, cur.entry.id);
                            notifyItemFailed(app, cur, why);
                            MAIN.post(() -> {
                                Main m = Main.live;
                                // the page of this game tells it itself and keeps it, with a button to try again
                                if (m != null && !(m.store != null && m.store.mislukt(cur.entry.key, why)))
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
                } else if (!haltedBySystem && DownloadQueue.hasUnpaused(app)) {
                    MAIN.post(() -> pump(app));
                }
            }
        });
        return true;
    }

    private static Archives.Saved executeEntry(Context app, Net net, Active cur) throws Exception {
        DownloadQueue.Entry e = cur.entry;
        SharedPreferences sp = Transfer.prefs(app);
        Vault vault = new Vault(app);
        checkCancel(cur);
        require(Systems.hasFolder(e.system), "Geen bekende systeemmap voor dit platform.");
        require(Systems.enabled(sp, e.system), "Dit platform staat uit. Kijk bij Zichtbare platformen.");
        Uri tree = Systems.destination(app, sp, e.system);

        Files.Progress prog = makeProgress(app, cur);

        String method = e.method;
        if (method == null || method.isEmpty())
            method = DownloadMethod.current(sp);

        // 1. Personal TorBox library reference -> always TorBox
        if ("torbox_ref".equals(e.kind) && e.refId > 0) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxRef(app, net, vault, sp, tree, cur,
                    new Box.Ref(e.refWeb, e.refNews, e.refId), prog);
        }

        // 1b. Torznab/Newznab Indexer entries -> fetch descriptor & submit to TorBox
        if ("indexer".equals(e.kind)) {
            cur.methodBadge = "TorBox";
            return runViaIndexer(app, net, vault, sp, tree, cur, prog);
        }

        // 2. Direct ROM site entries (HexRom, ConsoleROMs, Retrostic, PS2 CHD, allowlisted direct HTTPS URL)
        boolean allowedRawDirect = false;
        if ("direct".equals(e.kind) && e.link.startsWith("https://")) {
            try {
                allowedRawDirect = DirectDownloader.isAllowedDirectHost(https(e.link).getHost());
            } catch (Exception ignored) {
            }
        }
        boolean isDirectKind = "hexrom".equals(e.kind) || "consoleroms".equals(e.kind)
                || "retrostic".equals(e.kind) || "ps2chd".equals(e.kind)
                || "romsource".equals(e.kind) || allowedRawDirect;

        if (isDirectKind) {
            updatePhase(app, cur, "Downloadlink ophalen…");
            ResolvedDirect resolved = resolveEntryDirectUrl(net, sp, e, cur.cancelFlag, prog);
            checkCancel(cur);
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
            cur.methodBadge = "Direct Turbo";
            return transferDirectUrl(app, net, sp, tree, cur, resolved.url, resolved.fileName, false, prog);
        }

        // 2b. Non-allowlisted HTTPS / GitHub Release / WebDL catalog links -> submit via TorBox WebDL
        if ("direct".equals(e.kind) && e.link.startsWith("https://")) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, e.link, prog);
        }

        // 3. Magnet / BlueRoms entries -> Smart Routing (TorBox or Direct Turbo HTTPS)!
        if (DownloadMethod.DIRECT.equals(method)) {
            cur.methodBadge = "Direct Turbo";
            updatePhase(app, cur, "Directe spiegel zoeken…");
            ResolvedDirect mirror = findDirectMirror(app, net, sp, e.title, e.system, cur.cancelFlag);
            checkCancel(cur);
            require(mirror != null,
                    "Geen directe spiegel gevonden voor " + e.title
                            + ". Schakel naar Automatisch of koppel TorBox.");
            cur.sourceUsed = mirror.sourceName;
            cur.fileName = mirror.fileName;
            return transferDirectUrl(app, net, sp, tree, cur, mirror.url, mirror.fileName, false, prog);
        }

        updatePhase(app, cur, "Magnet ophalen…");
        String magnet = resolveEntryMagnet(net, e);
        checkCancel(cur);

        if (DownloadMethod.TORBOX.equals(method)) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, magnet, prog);
        }

        // AUTO MODE: Instant-First Smart Strategy!
        // Step A: If TorBox is linked and magnet is ALREADY CACHED -> instant TorBox CDN!
        boolean hasTb = vault.has(Vault.ACCOUNT);
        if (hasTb) {
            Boolean hit = null;
            try {
                Box box = new Box(net, vault.get(Vault.ACCOUNT));
                hit = box.cached(magnet);
            } catch (Exception ignored) {
            }
            checkCancel(cur);
            if (Boolean.TRUE.equals(hit)) {
                cur.methodBadge = "TorBox · Direct";
                return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, magnet, prog);
            }
        }
        // Step B: Not cached on TorBox (or no TorBox linked) -> try fast Direct Turbo HTTPS mirror FIRST!
        if (net.transport == Net.HTTPS) {
            updatePhase(app, cur, "Snelle directe spiegel zoeken…");
            ResolvedDirect mirror = findDirectMirror(app, net, sp, e.title, e.system, cur.cancelFlag);
            checkCancel(cur);
            if (mirror != null) {
                cur.methodBadge = "Direct Turbo";
                cur.sourceUsed = mirror.sourceName;
                cur.fileName = mirror.fileName;
                return transferDirectUrl(app, net, sp, tree, cur, mirror.url, mirror.fileName, false, prog);
            }
        }
        // Step C: No direct mirror found -> use TorBox if linked!
        if (hasTb) {
            cur.methodBadge = "TorBox";
            return runViaTorBoxSubmit(app, net, vault, sp, tree, cur, magnet, prog);
        }
        throw new Problem("Geen directe spiegel gevonden. Koppel TorBox bij Instellingen › TorBox.");
    }

    private static Archives.Saved runViaIndexer(Context app, Net net, Vault vault,
            SharedPreferences sp, Uri tree, Active cur, Files.Progress prog) throws Exception {
        DownloadQueue.Entry e = cur.entry;
        String tbKey = vault.get(Vault.ACCOUNT);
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
        return runViaTorBoxRef(app, net, vault, sp, tree, cur, ref, prog);
    }

    static final class ResolvedDirect {
        final String url, fileName, sourceName;
        ResolvedDirect(String url, String fileName, String sourceName) {
            this.url = url;
            this.fileName = fileName;
            this.sourceName = sourceName;
        }
    }

    private static ResolvedDirect resolveEntryDirectUrl(Net net, SharedPreferences sp, DownloadQueue.Entry e,
            AtomicBoolean cancelFlag, Files.Progress prog)
            throws Exception {
        String url = e.link;
        String file = e.expectedFile;
        int regionPref = RegionPref.current(sp);
        if ("hexrom".equals(e.kind) && !e.arg1.isEmpty()) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, HexRom.NAME);
            g.hexrom = new HexRom.Offer(e.title, e.system, e.arg1, e.picture, e.genre);
            url = HexRom.resolveDownload(net, g, regionPref);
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
            if (!g.file.isEmpty()) file = g.file;
        } else if ("ps2chd".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, Ps2Chd.NAME);
            g.ps2chd = new Ps2Chd.Offer(e.title, e.arg1, e.arg2, e.picture, e.expectedBytes);
            url = Ps2Chd.resolveDownload(net, g);
            if (!g.file.isEmpty()) file = g.file;
        } else if ("romsource".equals(e.kind) && !e.arg1.isEmpty() && !e.arg2.isEmpty()) {
            Catalog.Game g = new Catalog.Game(e.title, e.system, RomSources.name(e.arg1));
            g.file = e.expectedFile;
            g.region = e.region;
            g.crc32 = e.crc32;
            g.md5 = e.md5;
            g.sha1 = e.expectedSha1;
            g.offer = new RomSources.Offer(e.arg1, e.title, e.system, e.arg2, e.link, e.expectedBytes,
                    e.expectedFile, e.picture, e.region, e.genre, e.description, e.crc32, e.md5, e.expectedSha1);
            url = RomSources.resolveDownload(net, g, regionPref, cancelFlag, prog);
            if (!g.file.isEmpty()) file = g.file;
        }
        require(url != null && url.startsWith("https://"), "Geen directe downloadlink gevonden.");
        if (file == null || file.isEmpty()) {
            file = HexRom.safeFileFromUrl(url);
            if (file.isEmpty()) {
                String cleanTitle = e.title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}]+", " ")
                        .replaceAll("\\s+", " ").trim();
                if (cleanTitle.isEmpty()) cleanTitle = "game";
                if (cleanTitle.length() > 140) cleanTitle = cleanTitle.substring(0, 140).trim();
                file = Files.safe(cleanTitle + ".zip");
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

    /** Concurrently searches enabled fast direct HTTPS ROM mirrors without head-of-line blocking, honoring cancelFlag. */
    static ResolvedDirect findDirectMirror(Context app, Net net, SharedPreferences sp,
            String title, String system) {
        return findDirectMirror(app, net, sp, title, system, null);
    }

    static ResolvedDirect findDirectMirror(Context app, Net net, SharedPreferences sp,
            String title, String system, AtomicBoolean cancelFlag) {
        String q = Store.searchQuery(title);
        if (q.isEmpty() || system == null || system.isEmpty())
            return null;
        if (cancelFlag != null && cancelFlag.get())
            return null;
        final int regionPref = RegionPref.current(sp);
        Catalog.Game base = new Catalog.Game(title, system, "");
        // Tier 1: zero-wait fast HTTPS mirrors (Edge, ConsoleROMs, PS2 CHD, Retrostic, HexRom)
        List<Callable<ResolvedDirect>> tier1 = new ArrayList<>();
        if (sp.getBoolean("on." + ConsoleRoms.ID, true) && ConsoleRoms.supported(system)) {
            tier1.add(() -> {
                List<Catalog.Game> hits = new ArrayList<>();
                for (Catalog.Game g : ConsoleRoms.fetch(net, q, system, 1))
                    if (Store.sameTitleMatch(base, g))
                        hits.add(g);
                if (!hits.isEmpty()) {
                    hits.sort((a, b) -> Integer.compare(RegionPref.rank(a, regionPref), RegionPref.rank(b, regionPref)));
                    Catalog.Game g = hits.get(0);
                    String u = ConsoleRoms.resolveDownload(net, g);
                    String fn = g.file.isEmpty() ? HexRom.safeFileFromUrl(u) : g.file;
                    return new ResolvedDirect(u, fn, ConsoleRoms.NAME);
                }
                return null;
            });
        }
        if (sp.getBoolean("on." + EdgeRoms.ID, true) && EdgeRoms.supported(system)) {
            tier1.add(() -> {
                List<Catalog.Game> hits = new ArrayList<>();
                for (Catalog.Game g : RomSources.fetch(net, RomSources.EDGE, q, system, 1))
                    if (Store.sameTitleMatch(base, g))
                        hits.add(g);
                if (!hits.isEmpty()) {
                    hits.sort((a, b) -> Integer.compare(RegionPref.rank(a, regionPref), RegionPref.rank(b, regionPref)));
                    Catalog.Game g = hits.get(0);
                    String u = RomSources.resolveDownload(net, g, regionPref, cancelFlag, null);
                    String fn = g.file.isEmpty() ? HexRom.safeFileFromUrl(u) : g.file;
                    return new ResolvedDirect(u, fn, RomSources.name(RomSources.EDGE));
                }
                return null;
            });
        }
        if (sp.getBoolean("on." + Ps2Chd.ID, true) && Ps2Chd.supported(system)) {
            tier1.add(() -> {
                List<Catalog.Game> hits = new ArrayList<>();
                for (Catalog.Game g : Ps2Chd.fetch(net, q, system, 1))
                    if (Store.sameTitleMatch(base, g))
                        hits.add(g);
                if (!hits.isEmpty()) {
                    hits.sort((a, b) -> Integer.compare(RegionPref.rank(a, regionPref), RegionPref.rank(b, regionPref)));
                    Catalog.Game g = hits.get(0);
                    String u = Ps2Chd.resolveDownload(net, g);
                    String fn = g.file.isEmpty() ? HexRom.safeFileFromUrl(u) : g.file;
                    return new ResolvedDirect(u, fn, Ps2Chd.NAME);
                }
                return null;
            });
        }
        if (sp.getBoolean("on." + Retrostic.ID, true) && Retrostic.supported(system)) {
            tier1.add(() -> {
                List<Catalog.Game> hits = new ArrayList<>();
                for (Catalog.Game g : Retrostic.fetch(net, q, system, 1))
                    if (Store.sameTitleMatch(base, g))
                        hits.add(g);
                if (!hits.isEmpty()) {
                    hits.sort((a, b) -> Integer.compare(RegionPref.rank(a, regionPref), RegionPref.rank(b, regionPref)));
                    Catalog.Game g = hits.get(0);
                    String u = Retrostic.resolveDownload(net, g);
                    String fn = g.file.isEmpty() ? HexRom.safeFileFromUrl(u) : g.file;
                    return new ResolvedDirect(u, fn, Retrostic.NAME);
                }
                return null;
            });
        }
        if (sp.getBoolean("on." + HexRom.ID, true) && HexRom.supported(system)) {
            tier1.add(() -> {
                List<Catalog.Game> hits = new ArrayList<>();
                for (Catalog.Game g : HexRom.fetch(net, q, system, 1))
                    if (Store.sameTitleMatch(base, g))
                        hits.add(g);
                if (!hits.isEmpty()) {
                    hits.sort((a, b) -> Integer.compare(RegionPref.rank(a, regionPref), RegionPref.rank(b, regionPref)));
                    Catalog.Game g = hits.get(0);
                    String u = HexRom.resolveDownload(net, g, regionPref);
                    String fn = g.file.isEmpty() ? HexRom.safeFileFromUrl(u) : g.file;
                    return new ResolvedDirect(u, fn, HexRom.NAME);
                }
                return null;
            });
        }
        ResolvedDirect fast = raceMirrors(tier1, cancelFlag, 14);
        if (fast != null || (cancelFlag != null && cancelFlag.get()))
            return fast;
        // Tier 2: slower/countdown/large-archive mirrors (ROMSFUN, Internet Archive) only when Tier 1 found nothing
        List<Callable<ResolvedDirect>> tier2 = new ArrayList<>();
        for (String type : new String[]{RomSources.ROMSFUN, RomSources.IA}) {
            if (!sp.getBoolean("on." + RomSources.id(type), true) || !RomSources.supported(type, system))
                continue;
            tier2.add(() -> {
                List<Catalog.Game> hits = new ArrayList<>();
                for (Catalog.Game g : RomSources.fetch(net, type, q, system, 1))
                    if (Store.sameTitleMatch(base, g))
                        hits.add(g);
                if (!hits.isEmpty()) {
                    hits.sort((a, b) -> Integer.compare(RegionPref.rank(a, regionPref), RegionPref.rank(b, regionPref)));
                    Catalog.Game g = hits.get(0);
                    String u = RomSources.resolveDownload(net, g, regionPref, cancelFlag, null);
                    String fn = g.file.isEmpty() ? HexRom.safeFileFromUrl(u) : g.file;
                    return new ResolvedDirect(u, fn, RomSources.name(type));
                }
                return null;
            });
        }
        return raceMirrors(tier2, cancelFlag, 18);
    }

    private static ResolvedDirect raceMirrors(List<Callable<ResolvedDirect>> tasks,
            AtomicBoolean cancelFlag, int timeoutSeconds) {
        if (tasks.isEmpty())
            return null;
        ExecutorCompletionService<ResolvedDirect> ecs = new ExecutorCompletionService<>(MIRROR_POOL);
        List<Future<ResolvedDirect>> futs = new ArrayList<>(tasks.size());
        for (Callable<ResolvedDirect> t : tasks) {
            futs.add(ecs.submit(() -> {
                if (cancelFlag != null && cancelFlag.get())
                    return null;
                try {
                    return t.call();
                } catch (Exception ignored) {
                    return null;
                }
            }));
        }
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        int remaining = futs.size();
        try {
            while (remaining > 0) {
                if (cancelFlag != null && cancelFlag.get())
                    return null;
                long leftNs = deadline - System.nanoTime();
                if (leftNs <= 0L)
                    return null;
                long sliceMs = Math.min(200L, Math.max(1L, TimeUnit.NANOSECONDS.toMillis(leftNs)));
                Future<ResolvedDirect> doneFut = ecs.poll(sliceMs, TimeUnit.MILLISECONDS);
                if (doneFut == null)
                    continue;
                remaining--;
                try {
                    ResolvedDirect res = doneFut.get();
                    if (res != null)
                        return res;
                } catch (Exception ignored) {
                }
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } finally {
            for (Future<ResolvedDirect> f : futs)
                f.cancel(true);
        }
        return null;
    }

    private static boolean isPrimaryVolume(Uri tree) {
        try {
            String docId = android.provider.DocumentsContract.getTreeDocumentId(tree);
            int colon = docId.indexOf(':');
            String vol = colon > 0 ? docId.substring(0, colon) : "";
            return "primary".equalsIgnoreCase(vol);
        } catch (Exception ignored) {
            return true;
        }
    }

    private static Archives.Saved transferDirectUrl(Context app, Net net, SharedPreferences sp, Uri tree,
            Active cur, String url, String rawFileName, boolean allowCloudCdn, Files.Progress prog)
            throws Exception {
        checkCancel(cur);
        String name = (rawFileName == null || rawFileName.isEmpty()) ? "" : HexRom.sanitizeFileName(rawFileName);
        if (name.isEmpty())
            name = HexRom.safeFileFromUrl(url);
        if (name.isEmpty())
            name = Files.safe(https(url).getPath());
        cur.fileName = name;
        String system = cur.entry.system;
        boolean zip = Systems.ext(name).equals("zip");
        boolean sevenZ = Systems.ext(name).equals("7z");
        boolean archive = zip || sevenZ;
        boolean keep = Systems.keep(sp, system);
        boolean sameVolAsCache = isPrimaryVolume(tree);
        // Pre-flight destination name check BEFORE downloading multi-GB files!
        if (!archive || keep)
            Files.checkDestinationName(app.getContentResolver(), tree, name);
        prog.phase("Downloaden");
        File resumeFile = DownloadQueue.partialFile(app, cur.entry.id);
        cur.stagedLocally = false;
        boolean succeeded = false;
        try (Reply r = DirectDownloader.open(app, net, url, allowCloudCdn, prog, cur.cancelFlag,
                total -> {
                    if (total > 0) {
                        cur.totalBytes = total;
                        if (zip)
                            require(total <= Archives.LIMIT, "ZIP groter dan 4 GiB.");
                        if (sevenZ)
                            require(total <= Archives.TOTAL, "7Z groter dan 8 GiB.");
                        // Preflight destination space for BOTH raw files and archives!
                        Files.checkSpace(app.getContentResolver(), tree, total);
                    }
                }, sameVolAsCache, resumeFile, cur.preservePartial)) {
            cur.stagedLocally = r.localFile != null;
            cur.openStream = r;
            long exactSize = r.size > 0 ? r.size : -1L;
            if (exactSize > 0)
                cur.totalBytes = exactSize;
            Archives.Saved result;
            if (!archive && exactSize < 0) {
                r.expectedSha1 = Transfer.downloadDigest(name, cur.entry.expectedSha1, cur.entry.romSha1);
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
            succeeded = true;
            return result;
        } finally {
            boolean localOnly = isLocalOnly(cur);
            cur.openStream = null;
            if (!succeeded && !localOnly && !cur.committing && !cur.stoppedByUser.get() && !cur.pausedByUser.get()
                    && net.transport == Net.HTTPS && wifiOnlyEnabled(app) && !isWifiOrUnmetered(app)) {
                cur.pausedByWifi.set(true);
                cur.preservePartial.set(true);
            }
            // Clean up staged partial ONLY after extraction/SAF save exits and NOT paused!
            if (succeeded || !cur.preservePartial.get())
                DownloadQueue.deletePartialFile(app, cur.entry.id);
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
        // Immediately persist Box.Ref so pausing/Wi-Fi drop resumes this existing job instead of hitting DUPLICATE!
        cur.entry = cur.entry.withTorBoxRef(ref);
        DownloadQueue.updateEntry(app, cur.entry);
        return runViaTorBoxRef(app, net, vault, sp, tree, cur, ref, prog);
    }

    private static Archives.Saved runViaTorBoxRef(Context app, Net net, Vault vault,
            SharedPreferences sp, Uri tree, Active cur, Box.Ref ref, Files.Progress prog)
            throws Exception {
        String key = vault.get(Vault.ACCOUNT);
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
        if (!archive || keep) {
            if (r.size < 0)
                Files.checkDestinationName(app.getContentResolver(), tree, item.name);
            else
                Files.checkDestination(app.getContentResolver(), tree, item);
        }
        if (r.size >= 0 && zip)
            require(item.size <= Archives.LIMIT, "ZIP groter dan 4 GiB.");
        if (r.size >= 0 && sevenZ)
            require(item.size <= Archives.TOTAL, "7Z groter dan 8 GiB.");
        r.expectedSha1 = Transfer.downloadDigest(item.name, cur.entry.expectedSha1, cur.entry.romSha1);
        r.romSha1 = cur.entry.romSha1;
        checkCancel(cur);
        if (zip)
            return Archives.unpack(app, tree, item, r, prog, system, keep);
        if (sevenZ)
            return Archives.unpack7z(app, tree, item, r, prog, system, keep);
        if (r.localFile != null && r.localFile.exists())
            prog.phase("Opslaan");
        return new Archives.Saved(Files.save(app.getContentResolver(), tree, item, r, prog),
                item.name, item.size > 0 ? item.size : Math.max(0L, r.size));
    }

    private static void recordSuccess(Context app, Uri tree, Active cur, Archives.Saved saved) {
        SharedPreferences sp = Transfer.prefs(app);
        String system = cur.entry.system;
        String m3uName = tree != null ? Playlists.autoCreateIfMultiDisc(app, tree, system, saved.name) : null;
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
        final String toastMsg = m3uName != null
                ? "Opgeslagen ✓  ·  " + saved.name + "  (+ " + m3uName + ")"
                : "Opgeslagen ✓  ·  " + saved.name;
        MAIN.post(() -> {
            Main m = Main.live;
            if (m != null) {
                if (!cur.entry.key.isEmpty())
                    m.local.add(cur.entry.key);
                if (m.store != null)
                    m.store.gelukt(cur.entry.key);
                m.refreshLocal();
                m.playSfx(SoundEngine.FAV_ON);
                m.toast(toastMsg);
                m.status();
            }
        });
    }

    private static Files.Progress makeProgress(Context app, Active cur) {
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
                cur.phase = s;
                cur.progress = 0;
                cur.lastNotifMs = 0;
                cur.doneBytes = 0;
                cur.speedBps = 0;
                cur.speedStartMs = 0L;
                cur.speedStartBytes = 0L;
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
                if (done > cur.doneBytes)
                    cur.doneBytes = done;
                if (total > 0)
                    cur.totalBytes = total;
                if (cur.speedStartMs == 0) {
                    cur.speedStartMs = now;
                    cur.speedStartBytes = cur.doneBytes;
                    return;
                }
                long dt = now - cur.speedStartMs;
                if (dt >= 700) {
                    cur.speedBps = Math.max(0L, (cur.doneBytes - cur.speedStartBytes) * 1000L / dt);
                    if (dt >= 2500) {
                        cur.speedStartMs = now;
                        cur.speedStartBytes = cur.doneBytes;
                    }
                }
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
        if (games.isEmpty())
            return -1;
        Catalog.Game target = new Catalog.Game(cur.entry.title, cur.entry.system, "");
        for (int i = 0; i < games.size(); i++) {
            String leaf = games.get(i).split("\n", 2)[0];
            if (Store.sameName(target, new Catalog.Game(leaf, cur.entry.system, "")))
                return i;
        }
        return 0;
    }

    private static void updatePhase(Context app, Active cur, String phase) {
        cur.phase = phase;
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
            String folder = Systems.path(Transfer.prefs(app), cur.entry.system);
            String shortText = "Opgeslagen in " + folder + Main.size(saved.size)
                    + " · " + cur.methodBadge;
            Notification n = new Notification.Builder(app, Transfer.CHANNEL_DONE)
                    .setSmallIcon(Dop.icoon(app, "dop_klaar"))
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
                    .setSmallIcon(Dop.icoon(app, "dop_klaar"))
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
                    .setSmallIcon(Dop.icoon(app, "dop_fout"))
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
