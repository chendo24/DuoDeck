package nl.duodeck;

import static nl.duodeck.Net.*;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/**
 * Only the final, confirmed single file crosses this boundary. Android receives
 * an opaque operation id, never a link, file name, account key or TorBox ticket.
 * After process death an orphaned system job cannot repeat a request.
 */
public final class Transfer extends JobService {
    static final ExecutorService io = Executors.newSingleThreadExecutor();
    static final int ID = 66221, DONE_ID = 66400, FAIL_ID = 66500;
    static final String CHANNEL = "duodeck-downloads", CHANNEL_DONE = "duodeck-done";
    static final Handler main = new Handler(Looper.getMainLooper());
    static volatile Task current;

    static void ensureChannels(Context app) {
        T.start(app);
        try {
            NotificationManager nm = app.getSystemService(NotificationManager.class);
            if (nm == null)
                return;
            NotificationChannel prog = new NotificationChannel(CHANNEL, T.ui("Downloadvoortgang"),
                    NotificationManager.IMPORTANCE_LOW);
            prog.setDescription(T.ui("Toont voortgang, snelheid en status tijdens het downloaden van spellen."));
            nm.createNotificationChannel(prog);
            NotificationChannel done = new NotificationChannel(CHANNEL_DONE, T.ui("Voltooide downloads"),
                    NotificationManager.IMPORTANCE_DEFAULT);
            done.setDescription(T.ui("Melding zodra een spel volledig is gedownload en uitgepakt."));
            nm.createNotificationChannel(done);
        } catch (Exception ignored) {
        }
    }
    static boolean canNotify(Context app) {
        return Build.VERSION.SDK_INT < 33
                || app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    static SharedPreferences prefs(Context app) {
        return app.getSharedPreferences("deck", 0);
    }
    static void start(Main m, Box.Ref ref, Box.Item item, Uri tree, String key, String system)
            throws Exception {
        Task t;
        boolean wifiOnly;
        synchronized (BackgroundRunner.class) {
            require(current == null && !BackgroundRunner.isRunning(), "Er loopt al een download.");
            t = new Task(m.getApplication(), m.net, ref, item, tree, key, system);
            if (m.job != null && m.job.key.equals(key)) {
                t.expectedSha1 = m.job.expectedSha1;
                t.romSha1 = m.job.romSha1;
                t.gameTitle = m.job.title;
                if (m.job.game != null) {
                    BlueRoms.Details meta = Fotos.van(m.job.game);
                    String pic = Media.coverUrl(m.job.game);
                    t.gamePicture = pic == null ? "" : pic;
                    t.gameSource = m.job.game.source == null ? "" : m.job.game.source;
                    t.gameScore = m.job.game.blue != null && m.job.game.blue.score != null && !m.job.game.blue.score.isEmpty()
                            ? m.job.game.blue.score : (meta != null && meta.score != null ? meta.score : "");
                    t.gameGenre = Main.genreOf(m.job.game);
                    t.gameDate = m.job.game.blue != null && m.job.game.blue.date != null && !m.job.game.blue.date.isEmpty()
                            ? m.job.game.blue.date : (meta != null && meta.date != null ? meta.date : "");
                }
            }
            wifiOnly = m.net.transport == Net.HTTPS && BackgroundRunner.wifiOnlyEnabled(m);
            if (wifiOnly && !BackgroundRunner.isWifiOrUnmetered(m))
                throw new Problem("Wacht op Wi-Fi (Alleen via Wi-Fi staat aan).");
            current = t;
        }
        ensureChannels(m.getApplicationContext());
        if (Build.VERSION.SDK_INT < 34) {
            DownloadService.start(m.getApplicationContext());
            t.notification();
            t.launch();
            return;
        }
        try {
            PersistableBundle extras = new PersistableBundle();
            extras.putString("run", t.run);
            JobInfo job = new JobInfo.Builder(ID, new ComponentName(m, Transfer.class))
                                  .setRequiredNetworkType(wifiOnly ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY)
                                  .setEstimatedNetworkBytes(item.size, JobInfo.NETWORK_BYTES_UNKNOWN)
                                  .setExtras(extras)
                                  .setUserInitiated(true)
                                  .build();
            require(m.getSystemService(JobScheduler.class).schedule(job) == JobScheduler.RESULT_SUCCESS,
                    "Android kan de download nu niet starten. Probeer opnieuw.");
        } catch (Exception e) {
            current = null;
            throw new Problem("Android kan de download nu niet starten. Probeer opnieuw.");
        }
    }
    public static final class Stop extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            String act = i == null ? "" : i.getAction();
            if (act != null && act.startsWith("bg:")) {
                BackgroundRunner.Active a = BackgroundRunner.active;
                if (a != null && ("bg:" + a.runId).equals(act))
                    BackgroundRunner.stopActive(c, false);
                return;
            }
            Task cur = current;
            if (cur != null && cur.run.equals(act))
                cur.cancel();
        }
    }
    static final Object RECOVERY_LOCK = new Object();

    @Override
    public boolean onStartJob(JobParameters p) {
        Context app = getApplicationContext();
        Systems.init(app);
        if (p.getExtras().getBoolean("queue", false)) {
            ensureChannels(app);
            if (!BackgroundRunner.canStartFromJob(app))
                return false;
            if (!BackgroundRunner.onJobStarted(this, p))
                return false;
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    setNotification(p, BackgroundRunner.NOTIF_ID,
                            DownloadService.buildCurrentNotification(app),
                            JOB_END_NOTIFICATION_POLICY_REMOVE);
                } catch (Exception ignored) {
                }
            }
            return true;
        }
        Task t = current;
        if (t == null || !t.run.equals(p.getExtras().getString("run")) || t.started || t.cancelled)
            return false;
        t.params = p;
        t.service = new java.lang.ref.WeakReference<>(this);
        ensureChannels(app);
        t.notification();
        t.launch();
        return true;
    }
    @Override
    public boolean onStopJob(JobParameters p) {
        if (p.getExtras().getBoolean("queue", false)) {
            return BackgroundRunner.onJobStopped(getApplicationContext(), p);
        }
        Task t = current;
        if (t != null && t.run.equals(p.getExtras().getString("run"))) {
            t.service = null;
            t.params = null;
            if (!DownloadService.isForeground())
                t.cancel();
        }
        // A retry requires explicit confirmation and a fresh ticket.
        return false;
    }

    /** Serialize with writes. Only remove the exact UUID-named temp child we recorded. */
    static void recover(Context c) {
        List<String[]> safMarkers = new ArrayList<>();
        synchronized (RECOVERY_LOCK) {
            // NEVER delete live staging/SAF .part files while BackgroundRunner or Transfer is actively downloading!
            if (BackgroundRunner.isRunning() || current != null)
                return;
            DirectDownloader.cleanupCache(c);
            DownloadQueue.cleanupOrphanPartials(c);
            File[] staged = new File(c.getCacheDir(), "zip").listFiles();
            if (staged != null)
                for (File f : staged) {
                    if (BackgroundRunner.isRunning() || current != null)
                        return;
                    if (f.getName().matches("box(?:7z)?-[0-9-]+[.]part"))
                        f.delete();
                }
            // A library refresh can run between APK verification and Android's
            // installation prompt. Main removes abandoned OTA files by age.
            SharedPreferences store = prefs(c);
            for (Map.Entry<String, ?> entry : store.getAll().entrySet()) {
                String k = entry.getKey();
                if (!k.startsWith("tmp:") || !(entry.getValue() instanceof String))
                    continue;
                String name = k.substring(4);
                if (!name.matches("Duo(?:Shop|Deck)-[a-f0-9-]{36}\\.part"))
                    continue;
                safMarkers.add(new String[] {k, name, (String) entry.getValue()});
            }
        }
        if (safMarkers.isEmpty())
            return;
        // Perform slow SAF SD-card I/O OUTSIDE RECOVERY_LOCK so UI thread enqueue/pump never stalls!
        SharedPreferences store = prefs(c);
        ContentResolver cr = c.getContentResolver();
        for (String[] pair : safMarkers) {
            if (BackgroundRunner.isRunning() || current != null)
                return;
            String k = pair[0], name = pair[1], rawTree = pair[2];
            try {
                Uri tree = Uri.parse(rawTree);
                Files.directory(tree);
                String parent = Files.parentId(tree);
                Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
                String docIdToDelete = null;
                try (Cursor rows = cr.query(
                             children, new String[] {"document_id", "_display_name"}, null, null, null)) {
                    if (rows != null) {
                        while (rows.moveToNext()) {
                            if (!name.equals(rows.getString(1)))
                                continue;
                            String id = rows.getString(0);
                            require(id.equals(parent + (parent.endsWith(":") || parent.endsWith("/") ? "" : "/")
                                            + name),
                                    "Map gewijzigd.");
                            docIdToDelete = id;
                            break;
                        }
                    }
                }
                if (docIdToDelete != null) {
                    synchronized (RECOVERY_LOCK) {
                        if (BackgroundRunner.isRunning() || current != null)
                            return;
                    }
                    require(DocumentsContract.deleteDocument(
                                    cr, DocumentsContract.buildDocumentUriUsingTree(tree, docIdToDelete)),
                            "Map niet beschikbaar.");
                }
                store.edit().remove(k).apply();
            } catch (Exception unavailable) { /* Keep marker until the SD card is available again. */
            }
        }
    }
    static Set<String> local(Context c) {
        try (Mappen ronde = new Mappen(c)) {
            return local(c, ronde);
        }
    }
    /** The receipts whose files stand there; ronde has mostly read the folders already that they stand in. */
    static Set<String> local(Context c, Mappen ronde) {
        Set<String> found = new HashSet<>();
        for (Map.Entry<String, ?> entry : prefs(c).getAll().entrySet()) {
            if (!entry.getKey().startsWith("local:"))
                continue;
            try {
                JSONArray row = new JSONArray((String) entry.getValue());
                boolean group = row.optJSONArray(0) != null;
                int count = group ? row.length() : 1;
                boolean valid = count > 0;
                for (int n = 0; n < count && valid; n++) {
                    JSONArray item = group ? row.getJSONArray(n) : row;
                    Uri file = Uri.parse(item.getString(0));
                    Files.directory(file);
                    if (ronde.heeft(file, item.getString(2), item.getLong(1)))
                        continue;
                    try (Cursor cur = c.getContentResolver().query(
                                 file, new String[] {"_size", "_display_name"}, null, null, null)) {
                        valid = cur != null && cur.moveToFirst() && cur.getLong(0) == item.getLong(1)
                                && item.getString(2).equals(cur.getString(1));
                    }
                }
                if (valid)
                    found.add(entry.getKey().substring(6));
            } catch (Exception ignored) {
            }
        }
        return found;
    }
    // The catalogue can identify the extracted ROM while a maker pins the original ZIP.
    // For a loose ROM both claims refer to the same bytes and must agree before the request.
    static String downloadDigest(String name, String expected, String rom) throws Problem {
        if (Systems.ext(name).matches("zip|7z") || rom.isEmpty())
            return expected;
        require(expected.isEmpty() || expected.equalsIgnoreCase(rom),
                "Dit bestand wijkt af van de gekozen speluitgave. Kies een andere versie.");
        return expected.isEmpty() ? rom : expected;
    }
    static final class Task implements Files.Progress {
        final android.app.Application app;
        final Net net;
        final Box.Ref ref;
        final Box.Item file;
        Uri tree;
        volatile String phase = "Downloaden";
        String expectedSha1 = "", romSha1 = "", gameTitle = "";
        String gamePicture = "", gameSource = "", gameScore = "", gameGenre = "", gameDate = "";
        String result;
        final String key, system, run = UUID.randomUUID().toString();
        String marker;
        volatile Reply stream;
        volatile boolean cancelled, started;
        boolean committing;
        int progress;
        long lastUpdate, startedAt, speedStartMs, speedStartBytes, lastWifiCheckMs;
        volatile long phaseStartMs, doneBytes, totalBytes, speedBytesPerSec;
        long networkBytes, networkMillis;
        // Android holds a job while running. The work queue must not retain
        // a stopped service when it continues under foreground ownership.
        volatile java.lang.ref.WeakReference<Transfer> service;
        volatile JobParameters params;
        Transfer attachedService() {
            java.lang.ref.WeakReference<Transfer> ref = service;
            return ref == null ? null : ref.get();
        }
        Task(android.app.Application app, Net net, Box.Ref ref, Box.Item item, Uri tree, String key, String system) {
            this.app = app;
            this.net = net;
            this.ref = ref;
            this.file = item;
            this.tree = tree;
            this.key = key;
            this.system = system;
            this.totalBytes = item.size;
        }
        static String formatSpeed(long bps) {
            if (bps <= 0)
                return "";
            if (bps >= 1000 * 1000L)
                return String.format(T.locale(), "%.1f MB/s", bps / 1_000_000.0);
            return Math.max(1, bps / 1000L) + " kB/s";
        }
        static String formatEta(long remainingBytes, long bps) {
            if (remainingBytes <= 0L || bps < 16_000L)
                return "";
            long sec = (remainingBytes + bps - 1L) / bps;
            if (sec <= 0L || sec >= 36L * 3600L)
                return "";
            if (sec < 60L)
                return "~" + sec + "s";
            long min = sec / 60L;
            long remS = sec % 60L;
            if (min < 60L)
                return remS > 0L ? ("~" + min + "m " + remS + "s") : ("~" + min + "m");
            long hrs = min / 60L;
            long remM = min % 60L;
            return "~" + hrs + (T.dutch() ? "u" : "h") + (remM > 0L ? " " + remM + "m" : "");
        }
        String summaryLine() {
            StringBuilder sb = new StringBuilder(phase).append("  ").append(progress).append(" %");
            if (totalBytes >= 100_000L && doneBytes > 0) {
                String d = Main.maat(doneBytes);
                String tot = Main.maat(totalBytes);
                sb.append("  ·  ").append(d).append(" / ").append(tot);
            }
            String sp = formatSpeed(speedBytesPerSec);
            if (!sp.isEmpty() && ("Downloaden".equals(phase) || "Uitpakken".equals(phase))) {
                sb.append("  ·  ").append(sp);
                if (phaseStartMs > 0L && SystemClock.elapsedRealtime() - phaseStartMs >= 2000L
                        && totalBytes > doneBytes && doneBytes > 0L) {
                    String eta = formatEta(totalBytes - doneBytes, speedBytesPerSec);
                    if (!eta.isEmpty())
                        sb.append("  ·  ").append(eta);
                }
            }
            return sb.toString();
        }
        void launch() {
            started = true;
            io.execute(() -> {
                PowerManager.WakeLock wakeLock = null;
                android.net.wifi.WifiManager.WifiLock wifiLock = null;
                try {
                    try {
                        PowerManager pm = app.getSystemService(PowerManager.class);
                        if (pm != null) {
                            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DuoShop:TransferWake");
                            wakeLock.setReferenceCounted(false);
                            wakeLock.acquire(2L * 60L * 60L * 1000L);
                        }
                    } catch (Exception ignored) {
                    }
                    try {
                        android.net.wifi.WifiManager wm = app.getSystemService(android.net.wifi.WifiManager.class);
                        if (wm != null) {
                            int mode = android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY;
                            wifiLock = wm.createWifiLock(mode, "DuoShop:TransferWifi");
                            wifiLock.setReferenceCounted(false);
                            wifiLock.acquire();
                        }
                    } catch (Exception ignored) {
                    }
                    check();
                    require(Systems.hasFolder(system), "Geen bekende systeemmap voor dit platform.");
                    require(Systems.enabled(prefs(app), system),
                            "Dit platform staat uit. Kijk bij Zichtbare platformen.");
                    if (tree == null)
                        tree = Systems.destination(app, prefs(app), system);
                    boolean zip = Systems.ext(file.name).equals("zip");
                    boolean sevenZ = Systems.ext(file.name).equals("7z");
                    boolean archive = zip || sevenZ;
                    boolean keep = Systems.keep(prefs(app), system);
                    StorageBudget.before(app, tree, file.name, file.size, 0, false);
                    if (!archive || keep)
                        Files.checkDestinationName(app.getContentResolver(), tree, file.name);
                    check();
                    String digest = downloadDigest(file.name, expectedSha1, romSha1);
                    Box box = new Box(net, new Vault(app).get(Vault.ACCOUNT));
                    Archives.Saved saved;
                    try (Reply r = box.open(ref, file)) {
                        stream = r;
                        r.expectedSha1 = digest;
                        r.romSha1 = romSha1;
                        check();
                        saved = zip ? Archives.unpack(app, tree, file, r, this, system, keep)
                                : sevenZ ? Archives.unpack7z(app, tree, file, r, this, system, keep)
                                : new Archives.Saved(
                                        Files.save(app.getContentResolver(), tree, file, r, this),
                                        file.name, file.size);
                        result = saved.name;
                    } finally {
                        stream = null;
                    }
                    SharedPreferences sp = prefs(app);
                    String historyEntry = "Opgeslagen in " + Systems.path(sp, system) + "\n"
                            + saved.name + Main.size(saved.size);
                    JSONArray recent = new JSONArray();
                    recent.put(new JSONObject()
                            .put("title", sp.getString("jobTitle", saved.name))
                            .put("system", system)
                            .put("key", key)
                            .put("file", saved.name)
                            .put("edition", file.name)
                            .put("region", ReleaseFiles.region(file.name))
                            .put("size", saved.size)
                            .put("path", Systems.path(sp, system))
                            .put("picture", gamePicture)
                            .put("source", gameSource)
                            .put("score", gameScore)
                            .put("genre", gameGenre)
                            .put("date", gameDate)
                            .put("method", "TorBox")
                            .put("time", System.currentTimeMillis()));
                    try {
                        JSONArray prev = new JSONArray(sp.getString("historyList", "[]"));
                        for (int hi = 0; hi < prev.length() && recent.length() < 20; hi++)
                            recent.put(prev.get(hi));
                    } catch (Exception ignored) {
                    }
                    SharedPreferences.Editor edit =
                            sp.edit()
                                    .putString("history", historyEntry)
                                    .putString("historyList", recent.toString())
                                    .remove("jobId")
                                    .remove("jobDigest")
                                    .remove("jobRomDigest")
                                    .remove("jobWeb")
                                    .remove("jobNews")
                                    .remove("jobAuto")
                                    .remove("jobApprox")
                                    .remove("jobFile")
                                    .remove("jobSize")
                                    .remove("jobTitle")
                                    .remove("jobDetail")
                                    .remove("jobSystem")
                                    .remove("jobKey");
                    if (!key.isEmpty())
                        edit.putString("local:" + key, saved.record());
                    edit.commit();
                    if (net.transport == Net.HTTPS)
                        SourceHealth.record(sp, "", "TorBox", true, networkBytes, networkMillis);
                    if (tree != null)
                        Playlists.autoCreateIfMultiDisc(app, tree, system, saved.name);
                    main.post(() -> finish(null));
                } catch (Exception e) {
                    if (!cancelled && net.transport == Net.HTTPS && SourceHealth.providerFailure(e))
                        SourceHealth.record(prefs(app), "", "TorBox", false, 0, 0);
                    String why =
                            cancelled ? "Gestopt. Kies opnieuw een bestand om verder te gaan." : message(e);
                    main.post(() -> finish(why));
                } finally {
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
                }
            });
        }
        public void check() throws InterruptedIOException {
            if (cancelled || Thread.currentThread().isInterrupted())
                throw new InterruptedIOException();
        }
        public void prepare(Uri tree, String name) throws Exception {
            marker = "tmp:" + name;
            require(prefs(app).edit().putString(marker, tree.toString()).commit(),
                    "Kan de download niet veilig voorbereiden.");
        }
        public void complete() {
            if (marker != null)
                prefs(app).edit().remove(marker).commit();
        }
        public synchronized void commit() throws Exception {
            check();
            committing = true;
        }
        public void phase(String s) throws Exception {
            phase = s;
            if ("Uitpakken".equals(s) && (Build.VERSION.SDK_INT < 34 || attachedService() == null))
                DownloadService.start(app);
            lastUpdate = 0;
            doneBytes = 0;
            speedBytesPerSec = 0;
            phaseStartMs = SystemClock.elapsedRealtime();
            speedStartMs = phaseStartMs;
            speedStartBytes = 0;
            update(0);
        }
        public void transferred(long done, long total) throws Exception {
            long now = SystemClock.elapsedRealtime();
            if (net.transport == Net.HTTPS && !committing && "Downloaden".equals(phase)
                    && now - lastWifiCheckMs >= 1000L) {
                lastWifiCheckMs = now;
                if (BackgroundRunner.wifiOnlyEnabled(app) && !BackgroundRunner.isWifiOrUnmetered(app))
                    throw new Problem("Wacht op Wi-Fi (Alleen via Wi-Fi staat aan).");
            }
            if ("Downloaden".equals(phase) && phaseStartMs > 0) {
                networkBytes = done;
                networkMillis = now - phaseStartMs;
            }
            doneBytes = done;
            totalBytes = total;
            if (speedStartMs == 0) {
                if (phaseStartMs == 0L)
                    phaseStartMs = now;
                speedStartMs = now;
                speedStartBytes = done;
                return;
            }
            long dt = now - speedStartMs;
            if (dt >= 700) {
                long inst = Math.max(0L, (done - speedStartBytes) * 1000L / dt);
                long prev = speedBytesPerSec;
                speedBytesPerSec = prev > 0L ? (prev * 4L + inst * 6L) / 10L : inst;
                if (dt >= 2500) {
                    speedStartMs = now;
                    speedStartBytes = done;
                }
            }
        }
        public int choose(List<String> games) throws Exception {
            phase("Kies één spel");
            CompletableFuture<Integer> answer = new CompletableFuture<>();
            main.post(() -> {
                Main m = Main.live;
                if (m == null || !m.active || current != this || cancelled
                        || m.current != null
                                && (m.store == null || !m.store.visible() || !m.store.assigned())
                                && (m.downloadsMgr == null || !m.downloadsMgr.visible())) {
                    answer.complete(-1);
                    return;
                }
                AlertDialog dialog =
                        m.show(m.dialog("ZIP   ·   " + system)
                                        .setAdapter(m.sheets.rows(games, false), (d, i) -> answer.complete(i))
                                        .setNegativeButton("Annuleren", (d, i) -> answer.complete(-1)),
                                false);
                dialog.setOnCancelListener(d -> answer.complete(-1));
                dialog.setOnDismissListener(d -> {
                    if (m.current == dialog) {
                        m.current = null;
                        m.currentGame = null;
                        m.versions = null;
                        m.nav.page = null;
                        if (m.primary != null)
                            m.primary.refresh();
                        if (m.second != null)
                            m.second.refresh();
                    }
                    answer.complete(-1);
                });
                answer.whenComplete((v, e) -> main.post(() -> {
                    if (dialog.isShowing())
                        dialog.dismiss();
                }));
            });
            int picked = -1;
            try {
                for (int n = 0; n < 600; n++) {
                    check();
                    try {
                        picked = answer.get(500, TimeUnit.MILLISECONDS);
                        return picked;
                    } catch (TimeoutException timeout) {
                    }
                }
                throw new Problem("Geen keuze gemaakt. Kies het bestand opnieuw.");
            } finally {
                answer.complete(-1);
                if (!cancelled && picked >= 0)
                    phase("Uitpakken");
            }
        }
        public void update(int pct) throws Exception {
            check();
            long now = SystemClock.elapsedRealtime();
            if (now - lastUpdate < 350 && pct < 100)
                return;
            lastUpdate = now;
            main.post(() -> {
                if (current != this || cancelled)
                    return;
                progress = pct;
                Main m = Main.live;
                if (m != null && m.job != null)
                    m.job.update(summaryLine());
                notification();
            });
        }
        synchronized void cancel() {
            if (committing || current != this || cancelled)
                return;
            cancelled = true;
            if (!started) {
                app.getSystemService(JobScheduler.class).cancel(ID);
                main.post(() -> finish("Gestopt vóór de overdracht."));
                return;
            }
            Reply opened = stream;
            if (opened != null)
                new Thread(() -> {
                    try {
                        opened.close();
                    } catch (Exception ignored) {
                    }
                }, "StopTransfer").start();
        }
        void finish(String failure) {
            if (current != this)
                return;
            current = null;
            Transfer attached = attachedService();
            JobParameters end = params;
            service = null;
            params = null;
            if (attached != null && end != null) attached.jobFinished(end, false);
            cancelProgressNotification();
            if (failure == null)
                notifyCompleted();
            else if (!cancelled)
                notifyFailed(failure);
            Main m = Main.live;
            if (m == null || m.job == null) {
                if (DownloadQueue.hasUnpaused(app))
                    BackgroundRunner.pump(app);
                else if (!BackgroundRunner.isRunning())
                    DownloadService.stop(app);
                return;
            }
            m.job.running = false;
            if (failure != null) {
                if (!BackgroundRunner.isRunning())
                    DownloadService.stop(app);
                m.job.retry = true;
                m.job.update(failure);
                m.toast(failure);
                return;
            }
            m.voorraad.erbij(key, system, true);
            if (m.store != null)
                m.store.gelukt(key);
            m.job.clear();
            m.refreshLocal();
            m.playSfx(SoundEngine.FAV_ON);
            m.toast("Opgeslagen  ·  " + result);
            if (DownloadQueue.hasUnpaused(app))
                BackgroundRunner.pump(app);
            else if (!BackgroundRunner.isRunning())
                DownloadService.stop(app);
        }
        String displayLabel() {
            String t = gameTitle != null && !gameTitle.isEmpty() ? gameTitle
                    : prefs(app).getString("jobTitle", file.name);
            return (t == null || t.isEmpty()) ? file.name : t;
        }
        void cancelProgressNotification() {
            try {
                NotificationManager nm = app.getSystemService(NotificationManager.class);
                if (nm != null) {
                    nm.cancel(ID);
                    if (DownloadService.instance == null)
                        nm.cancel(DownloadService.FG_ID);
                }
            } catch (Exception ignored) {
            }
        }
        void notifyCompleted() {
            if (!canNotify(app))
                return;
            try {
                ensureChannels(app);
                NotificationManager nm = app.getSystemService(NotificationManager.class);
                if (nm == null)
                    return;
                Intent open = new Intent(app, Main.class)
                        .putExtra("openDownloads", true)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent view = PendingIntent.getActivity(
                        app, DONE_ID, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                String folder = Systems.path(prefs(app), system);
                String shortText = T.ui("Opgeslagen in") + " " + T.ui(folder) + Main.size(totalBytes);
                String bigText = shortText + "\n" + T.ui("Bestand") + ": " + (result != null ? result : file.name);
                Notification n = new Notification.Builder(app, CHANNEL_DONE)
                        .setSmallIcon(Dop.icoon(app, "dop_klaar"))
                        .setContentTitle(T.ui("Download klaar") + " ✓  ·  " + displayLabel())
                        .setContentText(shortText)
                        .setStyle(new Notification.BigTextStyle().bigText(bigText))
                        .setContentIntent(view)
                        .setAutoCancel(true)
                        .build();
                nm.notify(DONE_ID + Math.abs(run.hashCode() % 100), n);
            } catch (Exception ignored) {
            }
        }
        void notifyFailed(String why) {
            if (!canNotify(app))
                return;
            try {
                ensureChannels(app);
                NotificationManager nm = app.getSystemService(NotificationManager.class);
                if (nm == null)
                    return;
                Intent open = new Intent(app, Main.class)
                        .putExtra("openDownloads", true)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent view = PendingIntent.getActivity(
                        app, FAIL_ID, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                Notification n = new Notification.Builder(app, CHANNEL_DONE)
                        .setSmallIcon(Dop.icoon(app, "dop_fout"))
                        .setContentTitle(T.ui("Download onderbroken") + "  ·  " + displayLabel())
                        .setContentText(T.ui(why))
                        .setStyle(new Notification.BigTextStyle().bigText(T.ui(why)))
                        .setContentIntent(view)
                        .setAutoCancel(true)
                        .build();
                nm.notify(FAIL_ID + Math.abs(run.hashCode() % 100), n);
            } catch (Exception ignored) {
            }
        }
        void notification() {
            if (Build.VERSION.SDK_INT < 34 && !canNotify(app))
                return;
            try {
                ensureChannels(app);
                PendingIntent cancel = PendingIntent.getBroadcast(
                        app, ID, new Intent(app, Stop.class).setAction(run), PendingIntent.FLAG_IMMUTABLE);
                Intent open = new Intent(app, Main.class)
                        .putExtra("openDownloads", true)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent view = PendingIntent.getActivity(
                        app, ID, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                String folder = Systems.path(prefs(app), system);
                String summary = T.phase(summaryLine());
                String big = summary + "\n" + file.name + "  →  " + T.ui(folder);
                Notification n =
                        new Notification.Builder(app, CHANNEL)
                                .setSmallIcon(Dop.icoon(app, "dop_haalt"))
                                .setContentTitle(displayLabel() + "  ·  " + Systems.label(system))
                                .setContentText(summary)
                                .setStyle(new Notification.BigTextStyle().bigText(big))
                                .setContentIntent(view)
                                .setOnlyAlertOnce(true)
                                .setOngoing(true)
                                .setProgress(100, progress, false)
                                .addAction(new Notification.Action
                                                .Builder((android.graphics.drawable.Icon) null, T.ui("Stoppen"), cancel)
                                                .build())
                                .build();
                Transfer attached = attachedService();
                JobParameters active = params;
                if (Build.VERSION.SDK_INT >= 34 && attached != null && active != null) {
                    attached.setNotification(active, ID, n, JOB_END_NOTIFICATION_POLICY_REMOVE);
                } else if (DownloadService.isForeground()) {
                    DownloadService.updateNotification(app, n);
                } else if (Build.VERSION.SDK_INT < 34 && canNotify(app)) {
                    NotificationManager nm = app.getSystemService(NotificationManager.class);
                    if (nm != null)
                        nm.notify(ID, n);
                }
            } catch (Exception ignored) {
            }
        }
    }
}
