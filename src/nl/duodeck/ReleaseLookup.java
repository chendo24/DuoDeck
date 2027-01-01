package nl.duodeck;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static nl.duodeck.Catalog.*;

/**
 * One bounded public metadata lookup for a single game. The detail page and the file
 * picker can wait on the same work. Only the UI thread merges completed snapshots.
 */
final class ReleaseLookup {
    static final class Result {
        final Source source;
        final List<Game> files = new ArrayList<>();
        final Map<String, Game> expanded = new LinkedHashMap<>();
        volatile boolean done;
        volatile boolean error;
        Result(Source source) {
            this.source = source;
        }
    }

    private final Game base;
    private final boolean listPages;
    private final String query;
    private final Net net;
    private final ExecutorService subPool;
    private final AtomicBoolean cancel = new AtomicBoolean();
    private final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(9);
    private final List<Future<?>> tasks = new ArrayList<>();
    final List<Result> results = new ArrayList<>();
    private final CountDownLatch completed;
    boolean applied; // UI thread only
    private volatile boolean finished;

    ReleaseLookup(Store store, List<Source> sources, ExecutorService pool) {
        this(store.m, store.base, candidates(store), sources, pool, true);
    }

    private static Collection<Game> candidates(Store store) {
        List<Game> all = new ArrayList<>(store.offers);
        all.addAll(store.expandedPages.values());
        return all;
    }

    ReleaseLookup(Main m, Game base, Collection<Game> candidates, List<Source> sources,
            ExecutorService pool, boolean listPages) {
        this.base = base;
        this.listPages = listPages;
        query = Store.searchQuery(base.title);
        net = m.net.catalogue(false, false);
        net.titlesOnly = true;
        subPool = m.subPool;
        completed = new CountDownLatch(sources.size());
        for (Source source : sources) {
            Result r = new Result(source);
            results.add(r);
            List<Game> known = new ArrayList<>();
            for (Game g : candidates)
                if (ReleaseFiles.parent(g) && source.type.equals(Store.sourceTypeOf(g)))
                    known.add(g);
            tasks.add(pool.submit(() -> read(r, known)));
        }
    }

    private void expand(Result r, Game parent, Set<String> checked) {
        String key = ReleaseFiles.pageKey(parent);
        if (!checked.add(key) || cancel.get())
            return;
        try {
            List<Game> list = ReleaseFiles.expand(net, parent, cancel);
            synchronized (r) {
                if (!cancel.get()) {
                    r.expanded.put(key, parent);
                    r.files.addAll(list);
                }
            }
        } catch (Exception unavailable) {
            r.error = true;
        }
    }

    private void read(Result r, List<Game> known) {
        Net.CancelScope scope = Net.openCancelScope(cancel);
        try {
            Set<String> checked = new HashSet<>();
            for (Game parent : known)
                expand(r, parent, checked);
            if (!listPages)
                return;
            // The shelf can be just page one, or a single local index hit. Even a source
            // already represented on the shelf may have further releases of this game.
            SourcePage.Cursor cursor = SourcePage.FIRST;
            for (int page = 0; page < 3 && cursor != null && !cancel.get() && !query.isEmpty(); page++) {
                SourcePage batch = SourcePage.read(net, r.source.type, query, Collections.singletonList(base.system),
                        cursor, subPool);
                cursor = batch.next;
                if (batch.failedParts > 0)
                    r.error = true;
                for (Game g : batch.games) {
                    if (cancel.get())
                        return;
                    if (!base.system.equals(g.system) || !g.available() || g.unsupported() || !Store.sameTitleMatch(base, g))
                        continue;
                    if (ReleaseFiles.parent(g)) {
                        expand(r, g, checked);
                    } else if (Uitgave.zelfdeSoort(base.title, Uitgave.naam(g))
                            && !Addons.isAddonKind(Addons.classify(g.system, g.file.isEmpty() ? g.title : g.file, false))) {
                        synchronized (r) {
                            if (!cancel.get())
                                r.files.add(g);
                        }
                    }
                }
            }
        } catch (Exception unavailable) {
            r.error = true;
        } finally {
            scope.close();
            r.done = true;
            completed.countDown();
        }
    }

    boolean empty() {
        return results.isEmpty();
    }

    /** Keep successful rows even if another page or source times out. */
    void await() {
        if (finished)
            return;
        try {
            long left = Math.max(0, deadline - System.nanoTime());
            if (!completed.await(left, TimeUnit.NANOSECONDS))
                stop();
        } catch (InterruptedException stopped) {
            stop();
            Thread.currentThread().interrupt();
        }
        finished = true;
    }

    void stop() {
        if (finished || !cancel.compareAndSet(false, true))
            return;
        for (Result r : results)
            if (!r.done)
                r.error = true;
        for (Future<?> task : tasks)
            if (!task.isDone())
                task.cancel(true);
        Net.cancelActive(cancel);
        while (completed.getCount() > 0)
            completed.countDown();
    }
}
