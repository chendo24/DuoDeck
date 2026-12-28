package nl.duodeck;

import java.util.*;
import static nl.duodeck.Catalog.*;

/** A search belongs to one generation. Published batches contain only newly visible rows. */
final class ArchiveFlow implements ArchiveShelf.Progress {
    private final Main m;
    private final int generation;
    private final boolean single;
    private final Set<String> checked = new LinkedHashSet<>(), partial = new LinkedHashSet<>();
    private volatile int wanted = ArchiveShelf.PAGE;
    private int found, shown, done, count;

    static ArchiveFlow create(Main m, int generation, List<String> targets, String term) {
        List<String> systems = ArchiveShelf.systems(targets);
        boolean single = systems.size() == 1 || term.isEmpty();
        if (systems.isEmpty())
            return null;
        int count = single ? ArchiveSets.SYSTEMS.get(systems.get(0)).size() : systems.size();
        return count > 1 || !term.isEmpty() ? new ArchiveFlow(m, generation, count, single) : null;
    }

    private ArchiveFlow(Main m, int generation, int systems, boolean single) {
        this.m = m;
        this.generation = generation;
        this.count = systems;
        this.single = single;
    }

    @Override public int wanted() {
        return wanted;
    }

    String status() {
        return single ? "Laden · " + done + "/" + count + " lijsten"
                : "Zoeken · " + done + "/" + count + " systemen";
    }

    @Override public synchronized void completed(String code, boolean failed) {
        checked.add(code);
        if (failed)
            partial.add(code);
    }

    synchronized String details() {
        StringBuilder text = new StringBuilder(status());
        if (!single && !checked.isEmpty())
            text.append("\n\nDoorzocht\n").append(String.join(", ", checked));
        if (!partial.isEmpty())
            text.append("\n\nDeels beschikbaar\n").append(String.join(", ", partial));
        return text.append("\n\nHet zoeken gaat verder terwijl je door de resultaten bladert.").toString();
    }

    void keepPosition() {
        if (shown == 0 || m.rows.isEmpty() || m.shiftPending || m.sortMode != 0 || m.browser.here())
            return;
        DeckView shelf = m.shelf();
        android.widget.AbsListView list = shelf.listShelf != null ? shelf.listShelf : shelf.solo.phone;
        if (m.index > 0 || list != null && list.getFirstVisiblePosition() > 0
                || m.current != null && m.current.isShowing())
            for (Group row : m.rows)
                m.lading.putIfAbsent(row.first().groep(), m.lading.size());
    }

    boolean more() {
        return found > shown && wanted <= shown && m.pending > 0 && !m.shiftPending && !m.blueLoadingMore
                && !"★".equals(m.filter) && m.generation == generation;
    }

    void request() {
        if (more())
            wanted += ArchiveShelf.PAGE;
    }

    @Override public void local(List<Game> labels) {
        m.ui.post(() -> {
            if (generation == m.generation && Main.live == m && this == m.archiveFlow && !labels.isEmpty()) {
                m.archiveLabels = labels;
                m.vulAan();
            }
        });
    }

    @Override public void publish(int complete, int count, int found, int visible, List<Game> extra) {
        m.ui.post(() -> {
            if (generation != m.generation || Main.live != m || this != m.archiveFlow)
                return;
            this.done = complete;
            this.count = count;
            this.found = found;
            int previous = shown;
            shown = visible;
            if (extra.isEmpty()) {
                m.status();
                return;
            }
            List<Game> rows = new ArrayList<>();
            if (previous > 0) {
                keepPosition();
                rows.addAll(m.feeds.getOrDefault(InternetArchive.ID, Collections.emptyList()));
            }
            rows.addAll(extra);
            m.feeds.put(InternetArchive.ID, rows);
            m.vulAan();
        });
    }

    static String number(int n) {
        return String.format(T.locale(), "%,d", n);
    }

    /** Exact totals only apply to the unmodified Archive scope, never to a mix of feeds or filters. */
    static String count(Main m) {
        int n = m.rows.size();
        String label = number(n);
        int total = m.directPages.archiveTotal;
        if (total >= n && total > 0 && m.directPages.archiveFailed == 0 && m.pending == 0 && !m.shiftPending
                && !m.browser.here() && !"★".equals(m.filter) && !m.hideOwned && m.genreFilter.isEmpty()
                && m.regionFilter == 0 && m.errors.isEmpty() && m.feeds.containsKey(InternetArchive.ID)) {
            boolean only = true;
            for (Map.Entry<String, List<Game>> e : m.feeds.entrySet())
                if (!InternetArchive.ID.equals(e.getKey()) && !e.getValue().isEmpty()) {
                    only = false;
                    break;
                }
            if (only && total > n)
                return label + " van " + number(total);
        }
        if (m.canLoadMoreBlue() || m.blueLoadingMore)
            return label + " geladen";
        return label + (n == 1 ? " spel" : " spellen");
    }
}
