package nl.duodeck;

import java.io.InterruptedIOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.InternetArchive.*;

/**
 * An Internet Archive page is a window of titles. Read every part of a console, then group editions,
 * then page. A continuation pins the window it came from even when another query refreshes the cache.
 */
final class ArchiveShelf {
    static final int PAGE = 60;
    private static final List<String> FIRST = Arrays.asList(
            "GBA", "DS", "NES", "SNES", "GB", "GBC", "N64", "MD", "Amiga", "SMS", "GG", "A2600");

    static List<String> systems(Collection<String> targets) {
        Set<String> rest = new LinkedHashSet<>();
        for (String code : targets)
            if (supported(code))
                rest.add(code);
        List<String> out = new ArrayList<>();
        for (String code : FIRST)
            if (rest.remove(code))
                out.add(code);
        out.addAll(rest);
        return out;
    }

    /** Other sources can still publish their first page while a cold Archive search is running. */
    interface Progress {
        int wanted();
        default void completed(String code, boolean partial) {}
        default void local(List<Game> labels) {}
        void publish(int complete, int count, int found, int shown, List<Game> preview);
    }

    private static final class Title {
        final String system, key;
        final IaFile first;
        final int tier;
        List<IaFile> others;
        long offlineAt;
        Title(String system, String key, IaFile first, int tier) {
            this.key = key;
            this.system = system;
            this.first = first;
            this.tier = tier;
        }
        private static boolean same(IaFile a, IaFile b) {
            if (a.collectionId.equals(b.collectionId) && a.name.equals(b.name))
                return true;
            if (a.bytes != b.bytes)
                return false;
            if (!a.sha1.isEmpty() && !b.sha1.isEmpty())
                return a.sha1.equalsIgnoreCase(b.sha1);
            if (!a.md5.isEmpty() && !b.md5.isEmpty())
                return a.md5.equalsIgnoreCase(b.md5);
            return a.bytes > 0 && leaf(a.name).equalsIgnoreCase(leaf(b.name));
        }
        void add(IaFile f) {
            if (same(first, f))
                return;
            if (others == null)
                others = new ArrayList<>();
            for (IaFile old : others)
                if (same(old, f))
                    return;
            others.add(f);
        }
        void append(List<Game> games) {
            if (offlineAt > 0) {
                Game info = SearchIndex.card(display(first.title), system, TYPE);
                info.region = Guide.parseRegion(first.title);
                if (others != null)
                    for (IaFile other : others)
                        info.listedRegions |= RegionPref.hints(Guide.parseRegion(other.title));
                info.language = Guide.parseLanguage(first.title);
                info.version = Guide.parseVersion(first.title);
                info.indexStamp = offlineAt;
                info.file = Offline.safe(leaf(first.name), 150);
                games.add(info);
                return;
            }
            games.add(offer(first, system, TYPE).game());
            if (others != null)
                for (IaFile f : others)
                    games.add(offer(f, system, TYPE).game());
        }
    }

    private static final class Bucket {
        final List<Title> titles;
        final int failed, loaded;
        final Exception error;
        Bucket(List<Title> titles, int failed, int loaded, Exception error) {
            this.titles = titles;
            this.failed = failed;
            this.loaded = loaded;
            this.error = error;
        }
    }

    /** A mixed item can occur on different worker threads. Keep one result, including a failure,
     * for this scan even if a large title list evicts it from the process cache meanwhile. */
    private static final class Scan {
        Map<String, ArchiveIndex.Slice> indexed = Collections.emptyMap();
        boolean offline;
        void index(Net net, Collection<String> ids, String[] words, boolean local, AtomicBoolean cancel)
                throws InterruptedIOException {
            index(net, ids, words, local, cancel, Collections.emptyList(), null);
        }
        void index(Net net, Collection<String> ids, String[] words, boolean local, AtomicBoolean cancel,
                List<String> scope, Progress progress)
                throws InterruptedIOException {
            offline = local;
            if (net.index != null && net.transport == Net.HTTPS && (!net.fresh || local)) {
                if (local)
                    net.index.archive.importOffline(ids, cancel);
                indexed = net.index.archive.read(ids, words, true, cancel, new HashSet<>(scope), progress);
            }
        }
        private final ConcurrentMap<String, FutureTask<List<IaFile>>> shared = new ConcurrentHashMap<>();
        List<IaFile> read(Net net, String id, AtomicBoolean cancel) throws Exception {
            if (!ArchiveSets.SHARED.contains(id))
                return fetchCollectionFiles(net, id, cancel);
            FutureTask<List<IaFile>> task = shared.computeIfAbsent(id,
                    key -> new FutureTask<>(() -> fetchCollectionFiles(net, key, cancel)));
            task.run();
            try {
                return task.get();
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            } catch (ExecutionException failed) {
                if (failed.getCause() instanceof Exception)
                    throw (Exception) failed.getCause();
                throw failed;
            }
        }
    }

    private static Bucket select(Net net, String code, String needle, AtomicBoolean cancel, Scan scan) throws Exception {
        scan.index(net, SETS.get(code), needle.isEmpty() ? new String[0] : needle.split(" "), net.localOnly, cancel);
        return select(net, code, needle, cancel, scan, SETS.get(code));
    }
    private static Bucket select(Net net, String code, String needle, AtomicBoolean cancel, Scan scan,
            List<String> items) throws Exception {
        String[] words = needle.isEmpty() ? new String[0] : needle.split(" ");
        Map<String, Title> groups = new LinkedHashMap<>();
        int failed = 0, loaded = 0;
        Exception first = null;
        for (String id : items) {
            check(cancel);
            int accepted = 0;
            try {
                ArchiveIndex.Slice slice = scan.indexed.get(id);
                boolean cached = slice != null && slice.systems.contains(code) && (scan.offline || valid(slice.stamp));
                if (scan.offline && !cached)
                    throw new Net.Problem("Geen netwerkverbinding. Je kunt je offline lijst gebruiken.");
                if (cached)
                    accepted = 1; // The committed item was valid, even if this query matches zero rows.
                for (IaFile incoming : cached ? slice.rows : scan.read(net, id, cancel)) {
                    check(cancel);
                    if (!ArchiveSets.accepts(code, id, incoming.name))
                        continue;
                    // Once the collection is known to have a valid game, avoid digesting
                    // unrelated editions in the streaming fallback. Arcade IDs need expansion.
                    boolean testTitle = words.length != 0 && !cached && !Retail.usesAlias(code);
                    boolean relevant = !testTitle || matchesWords(searchText(incoming.title), words);
                    if (!relevant && accepted > 0)
                        continue;
                    IaFile file = cached || net.transport != Net.HTTPS ? incoming : Retail.match(code, incoming);
                    if (file == null)
                        continue;
                    accepted++;
                    if (!relevant || !testTitle && words.length != 0 && !matchesWords(searchText(file.title), words))
                        continue;
                    String title = clean(display(file.title), 100);
                    String key = groupKey(code, title);
                    Title t = groups.get(key);
                    if (t == null) {
                        String normalized = words.length == 0 ? "" : searchText(title);
                        int tier = normalized.equals(needle) ? 0 : normalized.startsWith(needle) ? 1 : 2;
                        Title added = new Title(code, key, file, tier);
                        if (scan.offline)
                            added.offlineAt = slice.stamp;
                        groups.put(key, added);
                    } else
                        t.add(file);
                }
                Net.require(accepted > 0, "Geen passende bestanden in deze Internet Archive-collectie.");
                loaded++;
            } catch (Exception e) {
                check(cancel);
                failed++;
                if (first == null)
                    first = e;
            }
        }
        List<Title> titles = new ArrayList<>(groups.values());
        if (!needle.isEmpty())
            titles.sort(Comparator.comparingInt(t -> t.tier));
        return new Bucket(titles, failed, loaded, first);
    }

    static List<RomSources.Offer> offers(Net net, String code, String q, int page) throws Exception {
        Net.require(!net.localOnly, "Geen netwerkverbinding. Je kunt je offline lijst gebruiken.");
        Bucket b = select(net, code, searchText(q == null ? "" : q), Net.currentCancel(), new Scan());
        if (b.loaded == 0 && b.error != null)
            throw b.error;
        List<RomSources.Offer> out = new ArrayList<>();
        int end = Math.min(page * PAGE, b.titles.size());
        for (int i = (page - 1) * PAGE; i < end; i++) {
            Title t = b.titles.get(i);
            out.add(offer(t.first, code, TYPE));
            if (t.others != null)
                for (IaFile f : t.others)
                    out.add(offer(f, code, TYPE));
        }
        return out;
    }

    /**
     * A search uses one immutable sequence of matched groups. Home instead visits a different console
     * per page and remembers a separate position for each. Neither mode discards a capped tail.
     */
    static final class Window {
        final List<String> systems;
        final String query;
        final List<Title> matches;
        final Bucket[] shelves;
        final int[] positions;
        final int turn, failed, loaded;
        final String partial;
        Window(List<String> systems, String query, List<Title> matches, Bucket[] shelves, int[] positions,
                int turn, int failed, int loaded, String partial) {
            this.systems = systems;
            this.query = query;
            this.matches = matches;
            this.shelves = shelves;
            this.positions = positions;
            this.turn = turn;
            this.partial = partial;
            this.failed = failed;
            this.loaded = loaded;
        }
        SourcePage page(int start, int page, int want) {
            int end = Math.min(start + want, matches.size());
            List<Game> out = new ArrayList<>(Math.max(0, end - start));
            for (int i = start; i < end; i++)
                matches.get(i).append(out);
            return new SourcePage(out, end < matches.size() ? new SourcePage.Cursor(page + 1, end, this) : null,
                    matches.size(), failed, loaded, partial);
        }
        int retainedTitles() {
            if (matches != null)
                return matches.size();
            int amount = 0;
            for (Bucket b : shelves)
                if (b != null)
                    amount += b.titles.size();
            return amount;
        }
    }

    static SourcePage read(Net net, String query, List<String> targets, SourcePage.Cursor cursor,
            ExecutorService pool, Progress progress) throws Exception {
        List<String> scope = systems(targets);
        Net.require(!scope.isEmpty(), "Geen ingeschakelde systemen voor Internet Archive.");
        String needle = searchText(query);
        Window state = cursor.archive;
        if (state != null) {
            Net.require(scope.equals(state.systems) && needle.equals(state.query),
                    "De systeemkeuze of zoekopdracht is veranderd.");
            if (state.matches != null)
                return state.page(cursor.offset, cursor.page, PAGE);
        }
        if (scope.size() > 1 && needle.isEmpty() && query.isEmpty())
            return nextConsole(net, scope, state, cursor.page, pool, progress);
        if (query.isEmpty() || !needle.isEmpty()) {
            Window found = searchAll(net, scope, needle, pool, progress);
            int limit = progress == null ? PAGE : Math.max(PAGE, progress.wanted());
            return found.page(cursor.offset, cursor.page, limit);
        }
        return new SourcePage(Collections.emptyList(), null, 0, 0, 0);
    }

    /** Reading Home must not start a scan of dozens of systems. */
    private static SourcePage nextConsole(Net net, List<String> scope, Window prev, int page,
            ExecutorService pool, Progress progress) throws Exception {
        int n = scope.size(), turn = prev == null ? 0 : prev.turn;
        Bucket[] shelves = prev == null ? new Bucket[n] : prev.shelves.clone();
        int[] positions = prev == null ? new int[n] : prev.positions.clone();
        int failed = prev == null ? 0 : prev.failed, loaded = prev == null ? 0 : prev.loaded;
        Exception error = null;
        List<Game> out = new ArrayList<>();
        for (int step = 0; step < n; step++) {
            int i = turn;
            turn = (turn + 1) % n;
            if (shelves[i] == null) {
                Bucket b;
                if (net.localOnly || net.index != null || pool != null && SETS.get(scope.get(i)).size() > 1) {
                    try {
                        Window w = searchAll(net, Collections.singletonList(scope.get(i)), "", pool, progress);
                        b = new Bucket(w.matches, w.failed, w.loaded, null);
                    } catch (Exception e) {
                        check(Net.currentCancel());
                        b = new Bucket(Collections.emptyList(), SETS.get(scope.get(i)).size(), 0, e);
                    }
                } else
                    b = select(net, scope.get(i), "", Net.currentCancel(), new Scan());
                failed += b.failed;
                loaded += b.loaded;
                if (b.error != null && error == null)
                    error = b.error;
                shelves[i] = b;
            }
            List<Title> choices = shelves[i].titles;
            int amount = progress == null ? PAGE : Math.max(PAGE, progress.wanted());
            int to = Math.min(positions[i] + amount, choices.size());
            while (positions[i] < to)
                choices.get(positions[i]++).append(out);
            if (!out.isEmpty())
                break;
        }
        if (out.isEmpty() && error != null)
            throw error;
        boolean more = false;
        int total = 0;
        List<String> incomplete = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (shelves[i] != null && shelves[i].failed > 0)
                incomplete.add(scope.get(i));
            more |= shelves[i] == null || positions[i] < shelves[i].titles.size();
            if (shelves[i] == null)
                total = -1;
            else if (total >= 0)
                total += shelves[i].titles.size();
        }
        String partial = String.join(", ", incomplete);
        Window next = more ? new Window(scope, "", null, shelves, positions, turn, failed, loaded, partial) : null;
        return new SourcePage(out, more ? new SourcePage.Cursor(page + 1, 0, next) : null, total, failed, loaded, partial);
    }

    /** One item on one console. A mixed item can supply several jobs but only one metadata read. */
    private static final class Part {
        final String code, id;
        final int index, score;
        Bucket bucket;
        boolean published;

        Part(int index, String code, String id, int score) {
            this.index = index;
            this.code = code;
            this.id = id;
            this.score = score;
        }
    }

    private static Part searchPart(Part p, Net net, String query, AtomicBoolean cancel, Scan scan) throws Exception {
        Net.CancelScope token = Net.openCancelScope(cancel);
        try {
            p.bucket = select(net, p.code, query, cancel, scan, Collections.singletonList(p.id));
            ArchiveIndex.Slice last = scan.indexed.get(p.id);
            if (!scan.offline && p.bucket.failed > 0 && last != null && !valid(last.stamp)
                    && last.systems.contains(p.code) && net.index.archive.retained(p.id, last.stamp)) {
                // A failed refresh can still show inert titles. 401/403/404 or a restricted
                // reply already invalidated the stamp and can never take this route.
                Scan local = new Scan();
                local.offline = true;
                local.indexed = scan.indexed;
                Bucket old = select(net, p.code, query, cancel, local, Collections.singletonList(p.id));
                p.bucket = new Bucket(old.titles, p.bucket.failed, 0, p.bucket.error);
            }
            return p;
        } finally {
            token.close();
        }
    }

    /** Publish the first usable matches as soon as any of the two readers returns. Subsequent
     * progress-only updates do not rebuild the grid and the number of visible rows stays bounded. */
    private static final class Preview {
        final Progress sink;
        final Set<String> seen = new HashSet<>();
        final List<Title> first = new ArrayList<>();
        long lastUpdate;
        int sent;
        Preview(Progress sink) {
            this.sink = sink;
        }
        void add(Bucket bucket, int done, int count) {
            if (sink == null)
                return;
            for (Title title : bucket.titles)
                if (seen.add(title.key))
                    first.add(title);
            long now = android.os.SystemClock.elapsedRealtime();
            int end = Math.min(sink.wanted(), first.size());
            if (lastUpdate != 0 && (sent != 0 || end == 0) && now - lastUpdate < 300)
                return;
            List<Game> extra = new ArrayList<>();
            for (int j = sent; j < end; j++)
                first.get(j).append(extra);
            sent = end;
            for (Game g : extra) {
                g.groep();
                g.searchFields();
            }
            sink.publish(done, count, first.size(), end, extra);
            lastUpdate = now;
        }
    }

    private static Window searchAll(Net net, List<String> scope, String needle, ExecutorService pool,
            Progress progress) throws Exception {
        AtomicBoolean cancel = Net.currentCancel();
        check(cancel);
        int n = scope.size();
        String[] words = needle.isEmpty() ? new String[0] : needle.split(" ");
        List<Part> parts = new ArrayList<>();
        int[] left = new int[n];
        Set<String> incomplete = new LinkedHashSet<>();
        int done = 0;
        for (int i = 0; i < n; i++) {
            String code = scope.get(i);
            for (String id : SETS.get(code)) {
                left[i]++;
                parts.add(new Part(i, code, id, ArchiveOrder.score(id, words)));
            }
            if (left[i] == 0) {
                done++;
                if (progress != null)
                    progress.completed(code, false);
            }
        }

        Scan scan = new Scan();
        Set<String> ids = new LinkedHashSet<>();
        for (Part p : parts)
            ids.add(p.id);
        scan.index(net, ids, words, net.localOnly, cancel, scope, progress);
        if (!scan.offline && progress != null && !needle.isEmpty() && net.index != null) {
            List<Game> labels = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Part p : parts) {
                ArchiveIndex.Slice slice = scan.indexed.get(p.id);
                if (slice == null || valid(slice.stamp))
                    continue;
                for (IaFile f : slice.rows) {
                    if (!ArchiveSets.accepts(p.code, p.id, f.name))
                        continue;
                    Game g = SearchIndex.card(display(f.title), p.code, TYPE);
                    if (seen.add(g.groep())) {
                        g.indexStamp = slice.stamp;
                        labels.add(g);
                    }
                    if (labels.size() >= PAGE)
                        break;
                }
                if (labels.size() >= PAGE)
                    break;
            }
            if (labels.size() < PAGE && scan.indexed.size() < ids.size())
                labels.addAll(net.index.archive.preview(scope, needle, PAGE - labels.size(), cancel));
            if (!labels.isEmpty())
                progress.local(labels);
        }

        // Hints only affect scheduling. All eligible items are visited and their replies are
        // merged in registry order, regardless of completion order, connectivity or hint age.
        List<Part> queue = new ArrayList<>(parts);
        queue.sort(Comparator.comparingInt((Part p) -> {
            ArchiveIndex.Slice slice = scan.indexed.get(p.id);
            return slice != null && (scan.offline || valid(slice.stamp)) ? Integer.MAX_VALUE : p.score;
        }).reversed());
        // Already-local results must not queue behind unrelated network requests.
        int local = 0;
        for (Part p : queue) {
            ArchiveIndex.Slice slice = scan.indexed.get(p.id);
            if (!scan.offline && (slice == null || !valid(slice.stamp) || !slice.systems.contains(p.code)))
                break;
            local++;
        }
        CompletionService<Part> ready = pool == null || pool.isShutdown() || queue.size() - local < 2
                ? null : new ExecutorCompletionService<>(pool);
        Set<Future<Part>> active = new HashSet<>();
        Preview preview = new Preview(progress);
        try {
            int submitted = local, prefix = 0;
            for (int i = 0; i < queue.size(); i++) {
                check(cancel);
                Part p;
                if (i < local || ready == null)
                    p = searchPart(queue.get(i), net, needle, cancel, scan);
                else {
                    while (active.size() < 2 && submitted < queue.size()) {
                        Part request = queue.get(submitted++);
                        active.add(ready.submit(() -> searchPart(request, net, needle, cancel, scan)));
                    }
                    Future<Part> task;
                    while ((task = ready.poll(150, TimeUnit.MILLISECONDS)) == null)
                        check(cancel);
                    active.remove(task);
                    p = task.get();
                }
                check(cancel);
                if (p.bucket.failed > 0)
                    incomplete.add(p.code);
                if (--left[p.index] == 0) {
                    done++;
                    if (progress != null)
                        progress.completed(p.code, incomplete.contains(p.code));
                }
                if (progress != null && i + 1 < queue.size()) {
                    if (!needle.isEmpty())
                        preview.add(p.bucket, n == 1 ? i + 1 : done, n == 1 ? queue.size() : n);
                    else {
                        // Browsing has a defined first title. A faster supplemental list must
                        // not briefly replace the first rows and then jump out of view.
                        p.published = true;
                        while (prefix < parts.size() && parts.get(prefix).published)
                            preview.add(parts.get(prefix++).bucket, i + 1, queue.size());
                    }
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        } catch (ExecutionException stopped) {
            if (stopped.getCause() instanceof Exception)
                throw (Exception) stopped.getCause();
            throw stopped;
        } finally {
            for (Future<Part> request : active)
                request.cancel(true);
        }
        check(cancel);
        int loaded = 0, failed = 0;
        Exception first = null;
        Map<String, Title> groups = new LinkedHashMap<>();
        for (Part p : parts) {
            Bucket b = p.bucket;
            if (b.error != null && first == null)
                first = b.error;
            failed += b.failed;
            loaded += b.loaded;
            for (Title t : b.titles) {
                Title old = groups.putIfAbsent(t.key, t);
                if (old != null) {
                    if (old.offlineAt > 0 || t.offlineAt > 0) {
                        if (t.offlineAt < old.offlineAt)
                            groups.put(t.key, t);
                        continue;
                    }
                    old.add(t.first);
                    if (t.others != null)
                        for (IaFile f : t.others)
                            old.add(f);
                }
            }
        }
        if (loaded == 0 && groups.isEmpty() && first != null)
            throw first;
        List<Title> found = new ArrayList<>(groups.values());
        if (!needle.isEmpty())
            found.sort(Comparator.comparingInt(t -> t.tier));
        return new Window(scope, needle, found, null, null, 0, failed, loaded, String.join(", ", incomplete));
    }
}
