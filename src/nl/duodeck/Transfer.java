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
    static Task current;

    static SharedPreferences prefs(Context app) {
        return app.getSharedPreferences("deck", 0);
    }
    static void start(Main m, Box.Ref ref, Box.Item item, Uri tree, String key, String system)
            throws Exception {
        require(current == null, "Er loopt al een download.");
        Task t = new Task(m.getApplicationContext(), m.net, ref, item, tree, key, system);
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
                String parent = DocumentsContract.getTreeDocumentId(tree);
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
                Uri file = Uri.parse(row.getString(0));
                Files.directory(file);
                try (Cursor cur = c.getContentResolver().query(
                             file, new String[] {"_size", "_display_name"}, null, null, null)) {
                    if (cur != null && cur.moveToFirst() && cur.getLong(0) == row.getLong(1)
                            && row.getString(2).equals(cur.getString(1)))
                        found.add(entry.getKey().substring(6));
                }
            } catch (Exception ignored) {
            }
        }
        return found;
    }
    static final class Task implements Files.Progress {
        final Context app;
        final Net net;
        final Box.Ref ref;
        final Box.Item file;
        final Uri tree;
        final String key, system, run = UUID.randomUUID().toString();
        String marker;
        volatile Reply stream;
        volatile boolean cancelled;
        boolean committing, started;
        int progress;
        long lastUpdate;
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
        }
        void launch() {
            started = true;
            io.execute(() -> {
                try {
                    check();
                    Files.checkDestination(app.getContentResolver(), tree, file);
                    check();
                    Box box = new Box(net, new Vault(app).get(Vault.ACCOUNT));
                    Uri saved;
                    try (Reply r = box.open(ref, file)) {
                        stream = r;
                        check();
                        saved = Files.save(app.getContentResolver(), tree, file, r, this);
                    } finally {
                        stream = null;
                    }
                    SharedPreferences.Editor edit =
                            prefs(app)
                                    .edit()
                                    .putString("history",
                                            "Opgeslagen in " + system + "\n" + file.name
                                                    + Main.size(file.size))
                                    .remove("jobId")
                                    .remove("jobWeb")
                                    .remove("jobTitle")
                                    .remove("jobSystem")
                                    .remove("jobKey");
                    if (!key.isEmpty())
                        edit.putString("local:" + key,
                                new JSONArray()
                                        .put(saved.toString())
                                        .put(file.size)
                                        .put(file.name)
                                        .toString());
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
                    m.job.update("Opslaan  " + pct + " %");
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
            m.job.clear();
            m.refreshLocal();
            m.toast("Opgeslagen  ·  " + file.name);
        }
        void notification() {
            if (Build.VERSION.SDK_INT < 34 || service == null)
                return;
            PendingIntent cancel = PendingIntent.getBroadcast(
                    app, ID, new Intent(app, Stop.class).setAction(run), PendingIntent.FLAG_IMMUTABLE);
            PendingIntent view = PendingIntent.getActivity(
                    app, ID, new Intent(app, Main.class), PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(app, CHANNEL)
                                     .setSmallIcon(android.R.drawable.stat_sys_download)
                                     .setContentTitle("DuoDeck  ·  Via TorBox")
                                     .setContentText("Opslaan  " + progress + " %")
                                     .setContentIntent(view)
                                     .setOnlyAlertOnce(true)
                                     .setOngoing(true)
                                     .setProgress(100, progress, false)
                                     .addAction(new Notification.Action
                                                        .Builder((android.graphics.drawable.Icon) null,
                                                                "Stoppen", cancel)
                                                        .build())
                                     .build();
            service.setNotification(params, ID, n, JOB_END_NOTIFICATION_POLICY_REMOVE);
        }
    }
}
