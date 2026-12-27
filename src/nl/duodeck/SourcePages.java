package nl.duodeck;

import java.util.*;
import static nl.duodeck.Catalog.*;

/** Next page per active direct catalogue, in rotation. Only accessed from the UI thread.
 * A completed read goes to the back. A failed page keeps its cursor for a manual retry. */
final class SourcePages {
    private final Map<String, SourcePage.Cursor> pending = new LinkedHashMap<>();
    private boolean directTurn;

    SourcePages() {}

    SourcePages(SourcePages other) {
        pending.putAll(other.pending);
        directTurn = other.directTurn;
    }

    void register(String id, SourcePage.Cursor cursor) {
        pending.put(id, cursor);
    }

    SourcePage.Cursor cursor(String id) {
        return pending.get(id);
    }

    Source current(Main m) {
        for (Map.Entry<String, SourcePage.Cursor> item : pending.entrySet()) {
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
