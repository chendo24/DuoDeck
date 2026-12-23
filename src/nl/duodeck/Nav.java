package nl.duodeck;
import android.app.AlertDialog;
import android.widget.ListView;
import java.util.ArrayList;
import java.util.List;

/** A page keeps a recipe for reopening a list, never an EditText, a window or a submitted value. */
final class Nav {
    static final class Page {
        final String label;
        final Page parent;
        int row;
        Runnable reopen;
        Page(String label, Page parent) {
            this.label = label;
            this.parent = parent;
        }
    }
    final Main m;
    Page page, restoring, through;
    int serial;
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
        serial++;
        String name = game && !title.equals("Kies bestand") ? "Spel" : label(title);
        Page parent = parent();
        int row = restoring == null ? 0 : restoring.row;
        if (restoring == null) {
            for (Page p = parent; p != null; p = p.parent)
                if (p.label.equals(name)) {
                    row = p.row;
                    parent = p.parent;
                    break;
                }
        }
        page = new Page(name, parent);
        page.row = row;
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
        list.setSelection(index);
        list.post(() -> {
            if (m.current == d && page == current && d.isShowing()
                    && (list.getSelectedItemPosition() < 0 || current.row == index))
                Sheets.selectRow(list, index);
        });
    }
}
