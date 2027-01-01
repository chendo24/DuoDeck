package nl.duodeck;

import android.app.job.*;
import android.content.*;
import android.net.*;
import android.os.Process;
import android.os.SystemClock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static nl.duodeck.InternetArchive.*;

/** Android schedules public metadata only. Foreground transfers and metered connections win.
 * No foreground service, account access, search history, artwork requests or game transfers. */
public final class IndexRefresh extends JobService {
    static final String AUTO = "index.auto", LAST = "index.last", MISSED = "index.missed";
    static final String HINT = "Werkt alleen openbare titels bij op een verbinding zonder datalimiet.";
    static final int PERIODIC = 66241, FIRST = 66242;
    private static final long INTERVAL = 6 * 3600000L;
    private static final AtomicBoolean running = new AtomicBoolean();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Map<Integer, AtomicBoolean> active = new HashMap<>();

    static JobInfo job(Context c, boolean periodic) {
        JobInfo.Builder b = new JobInfo.Builder(periodic ? PERIODIC : FIRST, new ComponentName(c, IndexRefresh.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setRequiresBatteryNotLow(true)
                .setRequiresStorageNotLow(true);
        // Android may defer both jobs. Avoid competing with startup, and never force a deadline.
        return (periodic ? b.setPeriodic(INTERVAL, INTERVAL / 3) : b.setMinimumLatency(120000L)).build();
    }

    static void schedule(Main m) {
        if (m.net.index == null || m.net.transport != Net.HTTPS)
            return;
        boolean want = m.prefs.getBoolean(AUTO, true) && m.activeRomSourceCount() > 0;
        if (m.indexScheduled != null && m.indexScheduled == want)
            return;
        m.indexScheduled = want;
        Context c = m.getApplicationContext();
        SharedPreferences p = m.prefs;
        Main.catalogIO.execute(() -> {
            try {
                JobScheduler jobs = c.getSystemService(JobScheduler.class);
                if (jobs == null)
                    return;
                if (!want || !p.getBoolean(AUTO, true)) {
                    jobs.cancel(PERIODIC);
                    jobs.cancel(FIRST);
                    return;
                }
                if (jobs.getPendingJob(PERIODIC) == null)
                    jobs.schedule(job(c, true));
                long elapsed = System.currentTimeMillis() - p.getLong(LAST, 0);
                if ((elapsed >= INTERVAL || elapsed < 0) && jobs.getPendingJob(FIRST) == null)
                    jobs.schedule(job(c, false));
            } catch (RuntimeException unavailable) {
                // App-initiated refresh remains available on vendor builds with jobs disabled.
            }
        });
    }

    static boolean suitable(Context c) {
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    && !BackgroundRunner.isRunning() && !Transfer.prefs(c).contains("jobId");
        } catch (RuntimeException restricted) {
            return false;
        }
    }

    static List<String> scope(Context c, SharedPreferences p) throws Exception {
        Systems.RootState root = null;
        if (Systems.follows(p)) {
            String id = p.getString("map." + Systems.ROOT, null);
            if (id == null)
                return Collections.emptyList();
            Uri tree = Uri.parse(id);
            Systems.granted(c.getContentResolver(), tree);
            root = new Systems.RootState(id, false, true, "", Systems.scan(c.getContentResolver(), tree, p));
        }
        return Systems.visibleList(p, root);
    }

    static final class Counts {
        int ok, failed, skipped;
        boolean stopped;
    }
    interface Reader {
        List<Catalog.Game> page(String type, List<String> targets, int pages) throws Exception;
        boolean item(String id) throws Exception;
    }
    interface Ready {
        boolean allowed();
    }

    /** Make one pass across sites before loading another console of the same site.
     * The oldest eligible visit leads each group, independent of the number of failed visits. */
    static List<SearchIndex.Visit> rotate(List<SearchIndex.Visit> visits) {
        Map<String, Deque<SearchIndex.Visit>> queues = new LinkedHashMap<>();
        for (SearchIndex.Visit v : visits)
            queues.computeIfAbsent(v.type, k -> new ArrayDeque<>()).add(v);
        List<SearchIndex.Visit> result = new ArrayList<>(visits.size());
        while (result.size() < visits.size())
            for (Deque<SearchIndex.Visit> q : queues.values())
                if (!q.isEmpty())
                    result.add(q.removeFirst());
        return result;
    }

    /** At most one background request at a time. Previously visited lists are fair-queued by age.
     * A bad host cannot starve the next source. An interactive query can still use the second slot. */
    static Counts update(SearchIndex db, List<String> visible, long start, AtomicBoolean cancel,
            Ready gate, Reader reader) {
        Counts count = new Counts();
        List<SearchIndex.Visit> plans = rotate(db.due(visible, start));
        Set<String> unavailableSites = new HashSet<>();
        int pageBudget = 18;
        for (SearchIndex.Visit plan : plans) {
            if (pageBudget <= 0)
                break;
            if (cancel.get() || !db.prefs.getBoolean(AUTO, true) || !gate.allowed()) {
                count.stopped = true;
                return count;
            }
            if (unavailableSites.contains(plan.type))
                continue;
            List<String> targets = new ArrayList<>();
            for (String code : visible)
                if ((plan.system.isEmpty() || code.equals(plan.system)) && Systems.enabled(db.prefs, code)
                        && RomSources.supported(plan.type, code))
                    targets.add(code);
            if (!db.enabled(plan.type) || targets.isEmpty() || plan.system.isEmpty()
                    && (RomSources.skipAllBrowse(plan.type) && targets.size() > 1
                            || BlueRoms.TYPE.equals(plan.type) && targets.size() > 1 && targets.size() <= 6))
                continue;
            try {
                int depth = Math.min(pageBudget, plan.depth);
                pageBudget -= depth;
                List<Catalog.Game> rows = reader.page(plan.type, targets, depth);
                if (!cancel.get() && db.enabled(plan.type) && !rows.isEmpty()) {
                    db.recordCards(plan.type, plan.system, depth, rows, System.currentTimeMillis());
                    count.ok++;
                } else
                    count.failed++;
            } catch (Exception unavailable) {
                // Leave time for the other sites. Retain the last good list for the next run.
                unavailableSites.add(plan.type);
                count.failed++;
            }
        }
        if (!db.enabled(TYPE))
            return count;
        Map<String, Long> age = db.archive.stamps();
        Set<String> ids = new LinkedHashSet<>();
        for (String system : ArchiveShelf.systems(visible))
            ids.addAll(SETS.get(system));
        List<String> ordered = new ArrayList<>(ids);
        ordered.sort(Comparator.comparingLong(id -> age.getOrDefault(id, 0L)));
        for (String id : ordered) {
            if (valid(age.getOrDefault(id, 0L))) {
                count.skipped++;
                continue;
            }
            if (cancel.get() || !db.prefs.getBoolean(AUTO, true) || !db.enabled(TYPE) || !gate.allowed()) {
                count.stopped = true;
                break;
            }
            try {
                if (reader.item(id))
                    count.ok++;
                else
                    count.failed++;
            } catch (Exception unavailable) {
                count.failed++;
            }
        }
        return count;
    }

    static Reader live(Net net, AtomicBoolean cancel) {
        return new Reader() {
            @Override public List<Catalog.Game> page(String type, List<String> targets, int depth) throws Exception {
                List<Catalog.Game> rows = new ArrayList<>();
                SourcePage.Cursor cursor = SourcePage.FIRST;
                for (int i = 0; i < depth && cursor != null; i++) {
                    check(cancel);
                    SourcePage page = SourcePage.read(net, type, "", targets, cursor, null);
                    rows.addAll(page.games);
                    cursor = page.next;
                }
                return rows;
            }
            @Override public boolean item(String id) throws Exception {
                return !fetchCollectionFiles(net, id, cancel).isEmpty();
            }
        };
    }

    private boolean run(AtomicBoolean cancel) {
        Context c = getApplicationContext();
        SharedPreferences p = Transfer.prefs(c);
        SharedPreferences.OnSharedPreferenceChangeListener changes = (prefs, key) -> {
            if (key == null || key.equals(AUTO) || key.startsWith("on.") || key.startsWith("hide.")
                    || key.equals("followRoot") || key.startsWith("map."))
                Net.cancelActive(cancel);
        };
        p.registerOnSharedPreferenceChangeListener(changes);
        Net.CancelScope token = Net.openCancelScope(cancel);
        try {
            if (!p.getBoolean(AUTO, true))
                return false;
            if (!suitable(c))
                return true;
            Systems.init(c);
            Guide.init(c);
            ArchiveOrder.init(c.getAssets());
            ArchiveCache.init(c.getCacheDir());
            List<String> visible = scope(c, p);
            if (visible.isEmpty())
                return false;
            SearchIndex db = SearchIndex.of(c);
            db.warm();
            Net net = new Net(Net.HTTPS);
            net.index = db;
            net.titlesOnly = true;
            long deadline = SystemClock.elapsedRealtime() + 6 * 60000L;
            Counts counts = update(db, visible, System.currentTimeMillis(), cancel,
                    () -> suitable(c) && SystemClock.elapsedRealtime() < deadline, live(net, cancel));
            if (!cancel.get() && !counts.stopped) {
                SharedPreferences.Editor state = p.edit().putInt(MISSED, counts.failed);
                if (counts.ok > 0 || counts.failed == 0)
                    state.putLong(LAST, System.currentTimeMillis());
                state.apply();
            }
            return counts.stopped && !cancel.get();
        } catch (Exception unavailable) {
            return false;
        } finally {
            token.close();
            p.unregisterOnSharedPreferenceChangeListener(changes);
        }
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (!running.compareAndSet(false, true))
            return false;
        AtomicBoolean cancel = new AtomicBoolean();
        active.put(params.getJobId(), cancel);
        worker.execute(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            boolean reschedule = run(cancel);
            running.set(false);
            getMainExecutor().execute(() -> {
                if (active.remove(params.getJobId(), cancel))
                    jobFinished(params, reschedule);
            });
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        AtomicBoolean cancel = active.remove(params.getJobId());
        if (cancel != null)
            Net.cancelActive(cancel);
        return params.getJobId() == FIRST && Transfer.prefs(this).getBoolean(AUTO, true);
    }
}
