package nl.duodeck;

import java.util.*;
import static nl.duodeck.Catalog.*;

/** Next page per active direct catalogue, in rotation. Only accessed from the UI thread.
 * A completed read goes to the back. A failed page keeps its cursor for a manual retry. */
final class SourcePages {
    private final Map<String, SourcePage.Cursor> pending = new LinkedHashMap<>();
    private boolean directTurn;
    int archiveTotal = -1, archiveFailed, archiveLoaded;
    String partialSystems = "";

    SourcePages() {}

    SourcePages(SourcePages other) {
        pending.putAll(other.pending);
        directTurn = other.directTurn;
        archiveInfo(other.archiveTotal, other.archiveFailed, other.archiveLoaded, other.partialSystems);
    }

    void archiveInfo(int total, int failed, int loaded, String partial) {
        archiveTotal = total;
        archiveFailed = failed;
        archiveLoaded = loaded;
        partialSystems = partial;
    }

    void loaded(Source source, SourcePage page) {
        if (RomSources.IA.equals(source.type))
            archiveInfo(page.totalTitles, page.failedParts, page.loadedParts, page.partialSystems);
    }

    int retainedTitles() {
        SourcePage.Cursor c = cursor(InternetArchive.ID);
        return c != null && c.archive != null ? c.archive.retainedTitles() : 0;
    }

    void register(String id, SourcePage.Cursor cursor) {
        pending.put(id, cursor);
    }

    SourcePage.Cursor cursor(String id) {
        return pending.get(id);
    }

    Source current(Main m) {
        for (Map.Entry<String, SourcePage.Cursor> item : pending.entrySet()) {
            if (m.archiveFlow != null && InternetArchive.ID.equals(item.getKey()))
                continue;
            if (item.getValue() == null || !m.feeds.containsKey(item.getKey()))
                continue;
            Source source = m.sourceById(item.getKey());
            if (source != null && m.enabled(source) && RomSources.isDirect(source.type))
                return source;
        }
        return null;
    }

    boolean directTurn() {
        return directTurn;
    }

    void afterBlue() {
        directTurn = true;
    }

    void advance(String id, SourcePage.Cursor cursor) {
        pending.remove(id);
        if (cursor != null)
            pending.put(id, cursor);
        directTurn = false;
    }
}
