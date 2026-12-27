package nl.duodeck;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;

/**
 * Dedicated Foreground Service (`stopWithTask="false"`, `foregroundServiceType="dataSync"`)
 * keeping active downloads, heavy 4+ GB .7z/.zip extraction, cloud polling, and multi-game queue
 * execution alive at foreground OS priority across Android 11–16 — even when pressing Home,
 * switching apps, turning the screen off, or swiping DuoShop away from Recents!
 */
public final class DownloadService extends Service {
    static final int FG_ID = 66225;
    static volatile DownloadService instance;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private volatile boolean foregrounded;
    private volatile int lastStartId;

    static boolean isForeground() {
        DownloadService inst = instance;
        return inst != null && inst.foregrounded;
    }

    static boolean start(Context context) {
        Context app = context.getApplicationContext();
        try {
            Intent intent = new Intent(app, DownloadService.class);
            app.startForegroundService(intent);
            return true;
        } catch (Exception ignored) {
            // If Android 14+ blocks background FGS start when already in background, UIDT JobService keeps it alive!
            return false;
        }
    }

    static void stop(Context context) {
        Context app = context.getApplicationContext();
        MAIN.post(() -> {
            if (BackgroundRunner.isRunning() || Transfer.current != null)
                return;
            DownloadService inst = instance;
            if (inst != null) {
                // Never call stopSelf() before onStartCommand() has promoted to foreground (Android 12-16 crash)!
                if (inst.lastStartId <= 0 || !inst.foregrounded)
                    return;
                try {
                    inst.foregrounded = false;
                    inst.stopForeground(STOP_FOREGROUND_REMOVE);
                    inst.stopSelf(inst.lastStartId);
                } catch (Exception ignored) {
                }
            }
            try {
                NotificationManager nm = app.getSystemService(NotificationManager.class);
                if (nm != null)
                    nm.cancel(FG_ID);
            } catch (Exception ignored) {
            }
        });
    }

    static void updateNotification(Context context, Notification n) {
        if (n == null)
            return;
        Context app = context.getApplicationContext();
        DownloadService inst = instance;
        if (inst != null && inst.foregrounded) {
            // Update existing foreground notification via NotificationManager.notify() — NEVER re-call startForeground() every 350ms!
            try {
                NotificationManager nm = app.getSystemService(NotificationManager.class);
                if (nm != null) {
                    nm.notify(FG_ID, n);
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        if (inst == null && (BackgroundRunner.isRunning() || Transfer.current != null)
                && !BackgroundRunner.stopLoop && Transfer.canNotify(app)) {
            try {
                NotificationManager nm = app.getSystemService(NotificationManager.class);
                if (nm != null)
                    nm.notify(FG_ID, n);
            } catch (Exception ignored) {
            }
        }
    }

    private void promote(Notification n) {
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(FG_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else
            startForeground(FG_ID, n);
        foregrounded = true;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Context app = getApplicationContext();
        Systems.init(app);
        Transfer.ensureChannels(app);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        instance = this;
        lastStartId = startId;
        Notification n = buildCurrentNotification(getApplicationContext());
        try {
            if (!foregrounded) {
                promote(n);
            } else {
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null)
                    nm.notify(FG_ID, n);
            }
        } catch (Exception failedPromote) {
            foregrounded = false;
            if (instance == this)
                instance = null;
            try {
                stopSelf(startId);
            } catch (Exception ignored) {
            }
            return START_NOT_STICKY;
        }
        // If there is nothing running and no unpaused queued work left, shut down cleanly AFTER promoting to foreground!
        if (!BackgroundRunner.isRunning() && Transfer.current == null
                && !DownloadQueue.hasUnpaused(getApplicationContext())) {
            foregrounded = false;
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } catch (Exception ignored) {
            }
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        // If items exist in persistent queue (e.g. after system restart or deferred UIDT), resume draining automatically!
        if ((!BackgroundRunner.isRunning() || !BackgroundRunner.workerScheduled.get())
                && Transfer.current == null && DownloadQueue.hasUnpaused(getApplicationContext())) {
            BackgroundRunner.pump(getApplicationContext());
            if (!BackgroundRunner.isRunning() && Transfer.current == null) {
                foregrounded = false;
                try {
                    stopForeground(STOP_FOREGROUND_REMOVE);
                } catch (Exception ignored) {
                }
                stopSelf(startId);
                return START_NOT_STICKY;
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // User swiped DuoShop away from Recents: DO NOT cancel active downloads, extraction, or queue!
        // Keep existing foreground notification updated via notify() without calling startForeground() from background.
        if (BackgroundRunner.isRunning() || Transfer.current != null
                || DownloadQueue.hasUnpaused(getApplicationContext())) {
            if (foregrounded)
                updateNotification(getApplicationContext(), buildCurrentNotification(getApplicationContext()));
        } else if (lastStartId > 0 && foregrounded) {
            foregrounded = false;
            try {
                stopForeground(STOP_FOREGROUND_REMOVE);
            } catch (Exception ignored) {
            }
            stopSelf(lastStartId);
        }
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        // Android 15/16 6-hour dataSync FGS safeguard: halt active loop cleanly and stop unconditionally!
        foregrounded = false;
        if (instance == this)
            instance = null;
        BackgroundRunner.pauseForTimeout(getApplicationContext());
        Transfer.Task tk = Transfer.current;
        if (tk != null)
            tk.cancel();
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null)
                nm.cancel(FG_ID);
            stopSelf();
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        foregrounded = false;
        if (instance == this)
            instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    static Notification buildCurrentNotification(Context app) {
        Transfer.ensureChannels(app);
        BackgroundRunner.Active bg = BackgroundRunner.active;
        Transfer.Task tk = Transfer.current;
        Intent open = new Intent(app, Main.class)
                .putExtra("openDownloads", true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent view = PendingIntent.getActivity(
                app, FG_ID, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (bg != null) {
            int queued = DownloadQueue.unpausedSize(app, bg.entry.id);
            String title = bg.entry.title + "  ·  " + Systems.label(bg.entry.system);
            String summary = T.phase(bg.summaryLine() + (queued > 0 ? "  ·  +" + queued + " in wachtrij" : ""));
            String folder = bg.entry.isAddon()
                    ? (bg.destTree != null ? Systems.location(Files.parentId(bg.destTree))
                            : Addons.displayPath(Transfer.prefs(app), bg.entry))
                    : Systems.path(Transfer.prefs(app), bg.entry.system);
            String big = summary + "\n" + T.ui(bg.methodBadge) + " (" + bg.sourceUsed + ")  →  " + T.ui(folder);
            boolean indet = bg.progress <= 0 && !bg.phase.startsWith("Downloaden") && !bg.phase.startsWith("Uitpakken");
            PendingIntent cancel = PendingIntent.getBroadcast(app, FG_ID,
                    new Intent(app, Transfer.Stop.class).setAction("bg:" + bg.runId),
                    PendingIntent.FLAG_IMMUTABLE);
            return new Notification.Builder(app, Transfer.CHANNEL)
                    .setSmallIcon(Dop.icoon(app, "dop_haalt"))
                    .setContentTitle(title)
                    .setContentText(summary)
                    .setStyle(new Notification.BigTextStyle().bigText(big))
                    .setContentIntent(view)
                    .setOnlyAlertOnce(true)
                    .setOngoing(true)
                    .setProgress(100, bg.progress, indet)
                    .addAction(new Notification.Action.Builder(
                            (android.graphics.drawable.Icon) null, T.ui("Stoppen"), cancel).build())
                    .build();
        }
        if (tk != null) {
            int queued = DownloadQueue.unpausedSize(app);
            String title = tk.displayLabel() + "  ·  " + Systems.label(tk.system);
            String summary = T.phase(tk.summaryLine() + (queued > 0 ? "  ·  +" + queued + " in wachtrij" : ""));
            String folder = Systems.path(Transfer.prefs(app), tk.system);
            PendingIntent cancel = PendingIntent.getBroadcast(app, FG_ID,
                    new Intent(app, Transfer.Stop.class).setAction(tk.run),
                    PendingIntent.FLAG_IMMUTABLE);
            return new Notification.Builder(app, Transfer.CHANNEL)
                    .setSmallIcon(Dop.icoon(app, "dop_haalt"))
                    .setContentTitle(title)
                    .setContentText(summary)
                    .setStyle(new Notification.BigTextStyle().bigText(summary + "\n" + tk.file.name + "  →  " + T.ui(folder)))
                    .setContentIntent(view)
                    .setOnlyAlertOnce(true)
                    .setOngoing(true)
                    .setProgress(100, tk.progress, false)
                    .addAction(new Notification.Action.Builder(
                            (android.graphics.drawable.Icon) null, T.ui("Stoppen"), cancel).build())
                    .build();
        }
        return new Notification.Builder(app, Transfer.CHANNEL)
                .setSmallIcon(Dop.icoon(app, "dop_haalt"))
                .setContentTitle(T.ui("DuoShop Downloads"))
                .setContentText(T.ui("Download wordt voorbereid op de achtergrond…"))
                .setContentIntent(view)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setProgress(100, 0, true)
                .build();
    }
}
