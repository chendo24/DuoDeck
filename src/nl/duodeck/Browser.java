package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import java.util.*;

/** One reference catalogue is open at a time. Querying the local list never calls an indexer. */
final class Browser {
    final Main m;
    Browser(Main m) {
        this.m = m;
    }
    String code = "", error = "";
    String lastQuery;
    String previousKey = "", previousQuery = "", previousFilter = "Alles";
    volatile int generation;
    boolean loading;
    long saved;
    volatile List<Group> items = Collections.emptyList(), filtered;
    Nav.Page returnTo;
    boolean enabled() {
        return m.prefs.getBoolean("catalogues", false);
    }
    boolean here() {
        return code.equals(m.filter) && !code.isEmpty() && enabled();
    }
    void close() {
        generation++;
        code = error = "";
        loading = false;
        saved = 0;
        items = Collections.emptyList();
        filtered = null;
        returnTo = null;
    }
    void enter(String system) {
        if (!m.platformVisible(system)) {
            m.toast(m.platformReason(system));
            return;
        }
        if (!here()) {
            previousKey = m.game() == null ? "" : m.game().key();
            previousQuery = m.query;
            previousFilter = m.filter;
        }
        m.query = "";
        m.filter = system;
        m.focus = -1;
        m.restore = "";
        m.index = 0;
        m.followFirst = true;
        close();
        returnTo = m.nav.page;
        m.renderScope();
        load(system, false);
    }
    boolean leave() {
        if (returnTo == null)
            return false;
        Nav.Page back = returnTo;
        close();
        m.restore = previousKey;
        m.followFirst = false;
        m.query = previousQuery;
        m.filter = previousFilter;
        m.focus = -1;
        m.renderScope();
        m.nav.restore(back);
        return true;
    }
    void load(String system, boolean force) {
        Guide src = Guide.all.get(system);
        if (src == null || !enabled() || !m.platformVisible(system) || (loading && code.equals(system)))
            return;
        if (!code.equals(system)) {
            items = Collections.emptyList();
            filtered = null;
        }
        code = system;
        error = "";
        saved = src.file(m).lastModified();
        loading = true;
        int gen = ++generation;
        m.status();
        Main.catalogIO.execute(() -> {
            boolean cached = false;
            if (src.file(m).isFile() && items.isEmpty()) {
                try {
                    deliver(src, src.local(m), gen, true);
                    cached = true;
                } catch (Exception ignored) {
                }
            } else if (!items.isEmpty())
                cached = true;
            if (cached && !force) {
                m.ui.post(() -> {
                    if (gen == generation && Main.live == m) {
                        loading = false;
                        m.status();
                    }
                });
                return;
            }
            if (gen != generation)
                return;
            m.async(() -> {
                try {
                    List<Game> titles;
                    synchronized (src) {
                        if (gen != generation)
                            return;
                        titles = src.refresh(m, m.net);
                    }
                    deliver(src, titles, gen, false);
                } catch (Exception failure) {
                    m.ui.post(() -> {
                        if (gen != generation || Main.live != m)
                            return;
                        loading = false;
                        error = message(failure);
                        if (here())
                            m.toast(items.isEmpty() ? "Titellijst niet geladen" : "Eerdere lijst in gebruik");
                        m.render();
                    });
                }
            });
        });
    }
    void deliver(Guide src, List<Game> data, int gen, boolean local) {
        for (Game g : data) g.searchLabel = searchText(g.edition + " " + g.file);
        List<Group> groups =
                Catalog.filter(Collections.singleton(data), "", src.code, Collections.emptySet());
        int regionPref = RegionPref.current(m.prefs);
        for (Group row : groups)
            if (row.choices.size() > 1)
                row.choices.sort(Comparator.comparingInt(g -> RegionPref.rank(g, regionPref)));
        long stamp = src.file(m).lastModified();
        m.ui.post(() -> {
            if (gen != generation || Main.live != m)
                return;
            items = groups;
            filtered = null;
            saved = stamp;
            if (!local)
                loading = false;
            if (here())
                m.render();
        });
    }
    void resortRegions() {
        if (!here() || items.isEmpty())
            return;
        int pref = RegionPref.current(m.prefs);
        for (Group row : items)
            if (row.choices.size() > 1)
                row.choices.sort(Comparator.comparingInt(g -> RegionPref.rank(g, pref)));
        filtered = null;
        m.render();
    }
    List<Group> combine(List<Group> live, String query) {
        if (!here() || items.isEmpty())
            return live;
        if (filtered == null || !query.equals(lastQuery)) {
            lastQuery = query;
            if (query.isEmpty())
                filtered = items;
            else {
                filtered = new ArrayList<>();
                String term = searchText(query);
                String[] words = term.isEmpty() ? new String[0] : term.split("\\s+");
                for (Group row : items)
                    for (Game g : row.choices)
                        if (matchesWords(g.searchLabel, words)) {
                            filtered.add(row);
                            break;
                        }
            }
        }
        if (live.isEmpty())
            return filtered;
        // BlueRoms and linked sources stay on top. Only fill in missing titles from No-Intro/Redump,
        // without ever copying a reference DAT hash onto a live offer.
        Set<String> present = new HashSet<>();
        for (Group row : live)
            if (row.available() || !row.first().offline) {
                Game g = row.first();
                present.add(g.system + " " + Store.normalize(g.title));
            }
        List<Group> out = new ArrayList<>(live);
        for (Group row : filtered) {
            Game g = row.first();
            String id = g.system + " " + Store.normalize(g.title);
            if (!present.contains(id) && m.platformVisible(g.system))
                out.add(row);
        }
        return out;
    }
    void catalogues() {
        List<String> options = new ArrayList<>();
        boolean on = enabled();
        options.add("Titellijsten   ·   " + (on ? "Aan" : "Uit")
                + "\nNo-Intro en Redump vullen titels aan die BlueRoms mist of niet voert ("
                + Guide.all.size() + " systemen).");
        options.add("Blader per systeem\nKies één zichtbaar systeem om alle titels te bekijken.");
        if (on && Guide.all.containsKey(m.filter) && m.platformVisible(m.filter))
            options.add("Ververs " + m.filter + "\n"
                    + (saved == 0 ? "Download alleen de titellijst."
                                  : "Laatst bijgewerkt " + Offline.age(saved)));
        m.page("Titellijsten", options, Collections.emptySet(), i -> {
            if (i == 0) {
                m.prefs.edit().putBoolean("catalogues", !on).apply();
                if (on)
                    close();
                else
                    load(m.filter, false);
                m.renderScope();
                catalogues();
            } else if (i == 1)
                m.platforms.browse("");
            else
                load(m.filter, true);
        }, this::catalogues);
    }
    void letters() {
        Map<String, Integer> groups = new TreeMap<>();
        for (int i = 0; i < m.rows.size(); i++) {
            String name = m.rows.get(i).first().title.toUpperCase(Locale.ROOT);
            char first = name.isEmpty() ? '#' : name.charAt(0);
            groups.putIfAbsent(first >= 'A' && first <= 'Z' ? String.valueOf(first) : "#", i);
        }
        List<String> labels = new ArrayList<>(groups.keySet());
        m.menu("Ga naar letter", labels, i -> {
            m.focus = -1;
            m.pick(Math.min(m.rows.size() - 1, groups.get(labels.get(i))), true);
        });
    }
}
