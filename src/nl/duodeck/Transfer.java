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
    static final int ID = 66221;
    static final String CHANNEL = "duodeck-downloads";
    static final Handler main = new Handler(Looper.getMainLooper());
    static volatile Task current;

    static SharedPreferences prefs(Context app) {
        return app.getSharedPreferences("deck", 0);
    }
    static void start(Main m, Box.Ref ref, Box.Item item, Uri tree, String key, String system)
            throws Exception {
        require(current == null, "Er loopt al een download.");
        Task t = new Task(m.getApplicationContext(), m.net, ref, item, tree, key, system);
        if (m.job != null && m.job.key.equals(key)) {
            t.expectedSha1 = m.job.expectedSha1;
            t.romSha1 = m.job.romSha1;
        }
        current = t;
        if (Build.VERSION.SDK_INT < 34) {
            t.launch();
            return;
        }
        try {
            PersistableBundle extras = new PersistableBundle();
            extras.putString("run", t.run);
            JobInfo job = new JobInfo.Builder(ID, new ComponentName(m, Transfer.class))
                                  .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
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
            if (current != null && current.run.equals(i.getAction()))
                current.cancel();
        }
    }
    @Override
    public boolean onStartJob(JobParameters p) {
        Task t = current;
        if (t == null || !t.run.equals(p.getExtras().getString("run")) || t.started)
            return false;
        t.params = p;
        t.service = this;
        getSystemService(NotificationManager.class)
                .createNotificationChannel(
                        new NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW));
        t.notification();
        t.launch();
        return true;
    }
    @Override
    public boolean onStopJob(JobParameters p) {
        Task t = current;
        if (t != null && t.run.equals(p.getExtras().getString("run"))) {
            t.service = null;
            t.cancel();
        }
        // A retry requires explicit confirmation and a fresh ticket.
        return false;
    }

    /** Serialize with writes. Only remove the exact UUID-named temp child we recorded. */
    static void recover(Context c) {
        File[] staged = new File(c.getCacheDir(), "zip").listFiles();
        if (staged != null)
            for (File f : staged)
                if (f.getName().matches("box-[0-9-]+[.]part"))
                    f.delete();
        SharedPreferences store = prefs(c);
        ContentResolver cr = c.getContentResolver();
        for (Map.Entry<String, ?> entry : store.getAll().entrySet()) {
            String k = entry.getKey();
            if (!k.startsWith("tmp:"))
                continue;
            String name = k.substring(4);
            if (!name.matches("DuoDeck-[a-f0-9-]{36}\\.part"))
                continue;
            try {
                Uri tree = Uri.parse((String) entry.getValue());
                Files.directory(tree);
                String parent = Files.parentId(tree);
                Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
                try (Cursor rows = cr.query(
                             children, new String[] {"document_id", "_display_name"}, null, null, null)) {
                    if (rows == null)
                        continue;
                    while (rows.moveToNext()) {
                        if (!name.equals(rows.getString(1)))
                            continue;
                        String id = rows.getString(0);
                        require(id.equals(parent + (parent.endsWith(":") || parent.endsWith("/") ? "" : "/")
                                        + name),
                                "Map gewijzigd.");
                        require(DocumentsContract.deleteDocument(
                                        cr, DocumentsContract.buildDocumentUriUsingTree(tree, id)),
                                "Map niet beschikbaar.");
                        break;
                    }
                }
                store.edit().remove(k).apply();
            } catch (Exception unavailable) { /* Keep marker until the SD card is available again. */
            }
        }
    }
    static Set<String> local(Context c) {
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
        final Context app;
        final Net net;
        final Box.Ref ref;
        final Box.Item file;
        Uri tree;
        volatile String phase = "Downloaden";
        String expectedSha1 = "", romSha1 = "";
        String result;
        final String key, system, run = UUID.randomUUID().toString();
        String marker;
        volatile Reply stream;
        volatile boolean cancelled;
        boolean committing, started;
        int progress;
        long lastUpdate, startedAt, speedStartMs, speedStartBytes;
        volatile long doneBytes, totalBytes, speedBytesPerSec;
        Transfer service;
        JobParameters params;
        Task(Context app, Net net, Box.Ref ref, Box.Item item, Uri tree, String key, String system) {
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
                return String.format(Locale.forLanguageTag("nl-NL"), "%.1f MB/s", bps / 1_000_000.0);
            return Math.max(1, bps / 1000L) + " kB/s";
        }
        String summaryLine() {
            StringBuilder sb = new StringBuilder(phase).append("  ").append(progress).append(" %");
            if (totalBytes >= 100_000L && doneBytes > 0) {
                String d = Main.size(doneBytes).replaceFirst("^[\\s·]+", "");
                String tot = Main.size(totalBytes).replaceFirst("^[\\s·]+", "");
                sb.append("  ·  ").append(d).append(" / ").append(tot);
            }
            String sp = formatSpeed(speedBytesPerSec);
            if (!sp.isEmpty() && "Downloaden".equals(phase))
                sb.append("  ·  ").append(sp);
            return sb.toString();
        }
        void launch() {
            started = true;
            io.execute(() -> {
                try {
                    check();
                    require(Systems.hasFolder(system), "Geen bekende systeemmap voor dit platform.");
                    require(Systems.enabled(prefs(app), system),
                            "Dit platform staat uit. Kijk bij Zichtbare platformen.");
                    if (tree == null)
                        tree = Systems.destination(app, prefs(app), system);
                    boolean zip = Systems.ext(file.name).equals("zip");
                    boolean keep = Systems.keep(prefs(app), system);
                    if (!zip || keep)
                        Files.checkDestination(app.getContentResolver(), tree, file);
                    if (zip)
                        require(file.size <= Archives.LIMIT, "ZIP groter dan 4 GiB.");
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
                            .put("file", saved.name)
                            .put("size", saved.size)
                            .put("path", Systems.path(sp, system))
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
                    main.post(() -> finish(null));
                } catch (Exception e) {
                    String why =
                            cancelled ? "Gestopt. Kies opnieuw een bestand om verder te gaan." : message(e);
                    main.post(() -> finish(why));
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
            prefs(app).edit().remove(marker).apply();
        }
        public synchronized void commit() throws Exception {
            check();
            committing = true;
        }
        public void phase(String s) throws Exception {
            phase = s;
            lastUpdate = 0;
            doneBytes = 0;
            speedBytesPerSec = 0;
            speedStartMs = SystemClock.elapsedRealtime();
            speedStartBytes = 0;
            update(0);
        }
        public void transferred(long done, long total) throws Exception {
            doneBytes = done;
            totalBytes = total;
            long now = SystemClock.elapsedRealtime();
            if (speedStartMs == 0) {
                speedStartMs = now;
                speedStartBytes = done;
                return;
            }
            long dt = now - speedStartMs;
            if (dt >= 700) {
                speedBytesPerSec = Math.max(0, (done - speedStartBytes) * 1000L / dt);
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
                                && (m.store == null || !m.store.visible() || !m.store.assigned())) {
                    answer.complete(-1);
                    return;
                }
                AlertDialog dialog =
                        m.show(m.dialog("ZIP   ·   " + system)
                                        .setAdapter(m.sheets.rows(games, false), (d, i) -> answer.complete(i))
                                        .setNegativeButton("Annuleren", (d, i) -> answer.complete(-1)),
                                false);
                dialog.setOnCancelListener(d -> answer.complete(-1));
                answer.whenComplete((v, e) -> main.post(() -> {
                    if (dialog.isShowing())
                        dialog.dismiss();
                }));
            });
            try {
                for (int n = 0; n < 600; n++) {
                    check();
                    try {
                        return answer.get(500, TimeUnit.MILLISECONDS);
                    } catch (TimeoutException timeout) {
                    }
                }
                throw new Problem("Geen keuze gemaakt. Kies het bestand opnieuw.");
            } finally {
                answer.complete(-1);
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
                if (service != null)
                    notification();
            });
        }
        synchronized void cancel() {
            if (committing || current != this || cancelled)
                return;
            cancelled = true;
            if (!started) {
                app.getSystemService(JobScheduler.class).cancel(ID);
                finish("Gestopt vóór de overdracht.");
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
            if (service != null) {
                service.jobFinished(params, false);
                service = null;
            }
            Main m = Main.live;
            if (m == null || m.job == null)
                return;
            m.job.running = false;
            if (failure != null) {
                m.job.retry = true;
                m.job.update(failure);
                m.toast(failure);
                return;
            }
            if (!key.isEmpty())
                m.local.add(key);
            m.job.clear();
            m.refreshLocal();
            m.toast("Opgeslagen  ·  " + result);
        }
        void notification() {
            if (Build.VERSION.SDK_INT < 34 || service == null)
                return;
            PendingIntent cancel = PendingIntent.getBroadcast(
                    app, ID, new Intent(app, Stop.class).setAction(run), PendingIntent.FLAG_IMMUTABLE);
            PendingIntent view = PendingIntent.getActivity(
                    app, ID, new Intent(app, Main.class), PendingIntent.FLAG_IMMUTABLE);
            Notification n =
                    new Notification.Builder(app, CHANNEL)
                            .setSmallIcon(android.R.drawable.stat_sys_download)
                            .setContentTitle("DuoDeck  ·  " + system)
                            .setContentText(summaryLine())
                            .setContentIntent(view)
                            .setOnlyAlertOnce(true)
                            .setOngoing(true)
                            .setProgress(100, progress, false)
                            .addAction(new Notification.Action
                                            .Builder((android.graphics.drawable.Icon) null, "Stoppen", cancel)
                                            .build())
                            .build();
            service.setNotification(params, ID, n, JOB_END_NOTIFICATION_POLICY_REMOVE);
        }
    }
}
