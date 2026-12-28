package nl.duodeck;
import android.app.AlertDialog;
import android.widget.ListView;
import java.util.ArrayList;
import java.util.List;

/** A page keeps a recipe for reopening a list, never an EditText, a window or a submitted value. */
final class Nav {
    static final class Page {
        final String label;
        final String gameKey;
        Page parent;
        int row;
        int scrollPos, scrollTop;
        boolean hasScroll;
        /** The list still has to bring this row to the middle of the page; until then nothing else moves it. */
        boolean land;
        Runnable reopen;
        Page(String label, Page parent) {
            this(label, "", parent);
        }
        Page(String label, String gameKey, Page parent) {
            this.label = label;
            this.gameKey = gameKey == null ? "" : gameKey;
            this.parent = parent;
        }
    }
    final Main m;
    Page page, restoring, through;
    int serial;
    /** The row the next page opens at, when it opens at something. Used once. */
    private int beginRij = -1;
    /** The Bibliotheek opens from the page of a game: B goes back to that page, also when he came to it from the Bibliotheek. */
    boolean vanSpel;
    void beginBij(int rij) {
        beginRij = rij;
    }
    Nav(Main m) {
        this.m = m;
    }
    String crumb() {
        if (m.filter.equals("Alles"))
            return "Winkel";
        if (Main.WITH_FILE.equals(m.filter))
            return "Met bestand";
        if (m.filter.equals("★"))
            return "Favorieten";
        return m.filter;
    }
    String trail(Page end, boolean includeEnd) {
        List<String> bits = new ArrayList<>();
        Page p = includeEnd || end == null ? end : end.parent;
        for (; p != null && bits.size() < 3; p = p.parent) bits.add(0, p.label);
        if (bits.isEmpty())
            return crumb();
        if (bits.size() < 3 && !crumb().equals("Winkel")
                && ("Spel".equals(bits.get(0)) || bits.get(0).startsWith("Zoek")))
            bits.add(0, crumb());
        return (bits.size() < 3 && !bits.get(0).equals("Winkel") ? "Winkel   ›   " : "")
                + String.join("   ›   ", bits);
    }
    static String label(String title) {
        String s = title.split("\n|   ·   ", 2)[0].trim();
        if (s.startsWith("Kies systeem"))
            return "Systeem";
        if (s.startsWith("Systemen en ROM"))
            return "Opslag";
        return s.length() > 25 ? s.substring(0, 24) + "…" : s;
    }
    Page parent() {
        if (restoring != null)
            return restoring.parent;
        if (through != null)
            return through;
        if (page == null || m.current == null || !m.current.isShowing())
            return null;
        return page.reopen == null ? page.parent : page;
    }
    Page begin(String title, boolean game) {
        return begin(title, game, "");
    }
    Page begin(String title, boolean game, String gameKey) {
        serial++;
        // Toggling a switch recreates the rows. The top of an unscrolled list is
        // a real position too, otherwise a second tap can hit a different switch.
        boolean sameList = !game && page != null && page == through && title.equals(m.currentTitle);
        SoloPage activeSolo = SoloPage.get(m.current);
        if (restoring == null && page != null && activeSolo != null && activeSolo.list != null
                && activeSolo.list.getChildCount() > 0) {
            int fv = activeSolo.list.getFirstVisiblePosition();
            int padTop = activeSolo.list.getPaddingTop();
            int topOffset = activeSolo.list.getChildAt(0).getTop() - padTop;
            if (activeSolo.game) {
                page.scrollPos = fv;
                page.scrollTop = topOffset;
                page.hasScroll = fv > 0 || topOffset < -activeSolo.ui.dp(6);
            } else {
                int idx = page.row - fv;
                if (idx >= 0 && idx < activeSolo.list.getChildCount()) {
                    page.scrollPos = page.row;
                    page.scrollTop = Math.max(0, activeSolo.list.getChildAt(idx).getTop() - padTop);
                    page.hasScroll = sameList || fv > 0 || topOffset < -activeSolo.ui.dp(6);
                } else {
                    page.hasScroll = false;
                }
            }
        } else if (restoring == null && page != null && m.dual() && !m.swapped
                && m.second != null && m.second.getChildAt(0) instanceof Remote) {
            Remote rem = (Remote) m.second.getChildAt(0);
            if (rem.choices != null && rem.choices.getChildCount() > 0) {
                int fv = rem.choices.getFirstVisiblePosition();
                int padTop = rem.choices.getPaddingTop();
                int topOffset = rem.choices.getChildAt(0).getTop() - padTop;
                int idx = page.row - fv;
                if (idx >= 0 && idx < rem.choices.getChildCount()) {
                    page.scrollPos = page.row;
                    page.scrollTop = Math.max(0, rem.choices.getChildAt(idx).getTop() - padTop);
                    page.hasScroll = sameList || fv > 0 || topOffset < -rem.dp(6);
                } else {
                    page.hasScroll = false;
                }
            }
        }
        String name = game && !title.equals("Andere bestanden") && !title.equals("Kies bestand") && !title.equals("Kies bron")
                ? "Spel" : label(title);
        String gKey = gameKey != null ? gameKey : "";
        Page parent = parent();
        int row = restoring == null ? 0 : restoring.row;
        int sPos = restoring == null ? 0 : restoring.scrollPos;
        int sTop = restoring == null ? 0 : restoring.scrollTop;
        boolean sHas = restoring != null && restoring.hasScroll;
        if (restoring == null && vanSpel && parent != null) {
            // going round and round makes no longer way back: what lies between the first Bibliotheek and this game drops out
            for (Page p = parent.parent; p != null; p = p.parent)
                if (p.label.equals(name))
                    parent.parent = p;
        } else if (restoring == null) {
            for (Page p = parent; p != null; p = p.parent)
                if (p.label.equals(name) && p.gameKey.equals(gKey)) {
                    row = p.row;
                    sPos = p.scrollPos;
                    sTop = p.scrollTop;
                    sHas = p.hasScroll;
                    parent = p.parent;
                    break;
                }
        }
        boolean land = beginRij >= 0;
        if (land) {
            row = beginRij;
            sHas = false;
        }
        beginRij = -1;
        vanSpel = false;
        page = new Page(name, gKey, parent);
        page.row = row;
        page.scrollPos = sPos;
        page.scrollTop = sTop;
        page.hasScroll = sHas;
        page.land = land;
        return page;
    }
    void restore(Page previous) {
        if (previous == null || previous.reopen == null || Main.live != m || m.isFinishing())
            return;
        restoring = previous;
        try {
            previous.reopen.run();
        } finally {
            restoring = null;
        }
    }
    void selected(Page current, int row, Main.Choose action) {
        if (page != current)
            return;
        current.row = row;
        Page before = through;
        through = current;
        try {
            action.at(row);
        } finally {
            through = before;
        }
    }
    void focus(AlertDialog d, Page current) {
        ListView list = d.getListView();
        if (list == null || list.getCount() == 0)
            return;
        int at = Math.min(current.row, list.getCount() - 1);
        while (at > 0 && !list.getAdapter().isEnabled(at)) at--;
        while (at < list.getCount() && !list.getAdapter().isEnabled(at)) at++;
        if (at >= list.getCount())
            return;
        final int index = at;
        m.option = current.row = at;
        if (!m.dual() && current.hasScroll && current.scrollPos == index
                && current.scrollTop >= 0 && m.currentGame == null) {
            // SoloPage.reselect restores the same offset after reparenting.
            // A second unconditional setSelection would move this row up again.
            list.setSelectionFromTop(index, current.scrollTop);
            return;
        }
        list.setSelection(index);
        // on one screen the list itself brings the row to its place
        if (current.land && !m.dual())
            return;
        list.post(() -> {
            if (m.current == d && page == current && d.isShowing()
                    && (list.getSelectedItemPosition() < 0 || current.row == index)) {
                if (current.land && m.swapped)
                    Sheets.naarMidden(list, index);
                else
                    Sheets.selectRow(list, index);
            }
        });
    }
}
