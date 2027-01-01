package nl.duodeck;

import android.net.Uri;
import java.util.*;
import static nl.duodeck.Systems.*;

/** All map edits are a preview until the user accepts the visible path. */
final class RomSetup {
    static final String MENU = "ROM-map instellen";
    static final String CREATE = "Nieuwe ROM-map maken";
    static final String EXISTING = "Bestaande ROM-map kiezen";
    static final String REVIEW = "Mappen koppelen";
    static final String ASSIGN = "Systeem toewijzen";
    static final String FILL = "Ontbrekende systeemmappen maken";
    static final String SKIP = "Overslaan";
    static final String CHOOSE = "Kies één map voor nieuwe downloads.";
    static final String CREATE_ALL = "Kies een locatie voor ROMs en alle systeemmappen.";
    static final String MATCH = "DuoShop herkent de namen en vraagt bij twijfel om hulp.";

    private final Main m;
    private final Runnable after;
    private final RomRoot plan;
    private final Folders folders;

    private RomSetup(Main m, RomRoot plan, Runnable after) {
        this.m = m;
        this.plan = plan;
        this.after = after;
        folders = plan.folders;
    }

    /** Complement the lower screen with consequences, instead of repeating
     * the same instruction and path on both displays. */
    static String hint(String screen, String action) {
        if (MENU.equals(screen))
            return CREATE.equals(action) ? "ROMs   ›   nds, n3ds, gba, psx, switch…\n" + T.ui("Bestaande systeemmappen worden opnieuw gebruikt.")
                    : EXISTING.equals(action) ? "Bestanden blijven staan" : "Een eigen systeemmap heeft altijd voorrang.";
        if (REVIEW.equals(screen)) {
            if ("Map kiezen".equals(action)) return CHOOSE;
            if (ASSIGN.equals(action)) return "Niet gekoppeld";
            if ("Gekoppeld".equals(action)) return "Een eigen systeemmap heeft altijd voorrang.";
            if (FILL.equals(action) || "Mappen maken".equals(action)) return "Bestaande systeemmappen worden opnieuw gebruikt.";
            if ("Hoofdmap gebruiken".equals(action)) return "Bestanden blijven staan";
        }
        if ("Map kiezen".equals(screen)) return CHOOSE;
        if (ASSIGN.equals(screen)) return SKIP.equals(action) ? "Bestanden blijven staan" : CHOOSE;
        return "";
    }

    static void start(Main m, Runnable after) {
        String root = m.prefs.getString(RomRoot.ROOT_KEY, null);
        List<String> rows = new ArrayList<>();
        if (root != null) rows.add(REVIEW + "\n" + path(m.prefs, ROOT));
        rows.add(EXISTING + "\n" + MATCH);
        rows.add(CREATE + "\n" + CREATE_ALL);
        m.page(MENU, rows, Collections.emptySet(), n -> {
            if (n == 0 && root != null) {
                inspect(m, Uri.parse(root), false, after);
            } else {
                m.afterFolder = after;
                m.folder(n == rows.size() - 1 ? RomRoot.NEW : ROOT);
            }
        }, () -> start(m, after));
    }

    static void inspect(Main m, Uri picked, boolean create, Runnable after) {
        m.doWork("Hoofdmap controleren", MATCH,
                () -> RomRoot.inspect(m.getContentResolver(), m.prefs, picked, create),
                plan -> new RomSetup(m, plan, after).review());
    }

    private static String sample(Collection<String> labels) {
        List<String> result = new ArrayList<>();
        for (String name : labels) {
            if (result.size() >= 5) break;
            result.add(name);
        }
        return String.join(" · ", result) + (result.size() < labels.size() ? " …" : "");
    }

    private void review() {
        folders.finish(plan.choices);
        List<String> rows = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        List<String> unknown = new ArrayList<>(folders.unassigned);
        List<String> missing = plan.missing();
        Set<String> names = new LinkedHashSet<>(folders.known.values());
        Set<Integer> disabled = new HashSet<>();
        List<String> todo = new ArrayList<>();
        String first = plan.populate && !missing.isEmpty() ? "Mappen maken   ·   " + missing.size() : "Hoofdmap gebruiken";
        rows.add(first + "\n" + plan.path);
        actions.add(() -> {
            if (todo.isEmpty()) save();
            else m.confirm("Niet gekoppeld   ·   " + todo.size(), sample(todo) + "\n\n"
                    + T.ui("Bestanden blijven staan"), SKIP, () -> {
                        for (String name : unknown) plan.choices.ignore(name);
                        save();
                    });
        });

        for (String dir : FolderMatch.directories()) {
            String code = FolderMatch.code(dir);
            if (!folders.conflicts.contains(code)) continue;
            todo.add(dir);
            List<String> options = folders.possible.getOrDefault(dir, Collections.emptyList());
            if (folders.broken.contains(dir)) {
                disabled.add(rows.size());
                rows.add("Mapconflict   ·   " + dir + "\n" + RomRoot.COLLISION);
                actions.add(() -> {});
            } else {
                rows.add("Map kiezen   ·   " + label(code) + "\n"
                        + (options.isEmpty() ? plan.choices.picked.get(dir) : sample(options)));
                actions.add(() -> chooseFolder(dir));
            }
        }
        for (String name : unknown) {
            todo.add(name);
            if (rows.size() > 512) continue;
            rows.add(ASSIGN + "\n" + name);
            actions.add(() -> assign(name, ""));
        }
        if (!names.isEmpty()) {
            rows.add("Gekoppeld   ·   " + names.size() + "\n" + sample(names));
            actions.add(this::linked);
        }
        if (!missing.isEmpty()) {
            if (plan.newChild) {
                rows.add("Indeling bekijken\n" + sample(missing));
                actions.add(() -> preview(missing));
            } else {
                rows.add(FILL + "   ·   " + (plan.populate ? "Aan" : "Uit")
                        + "\n" + missing.size() + "   ·   " + sample(missing));
                actions.add(() -> {
                    plan.populate = !plan.populate;
                    review();
                });
            }
        }
        if (!plan.choices.skip.isEmpty()) {
            rows.add("Overgeslagen   ·   " + plan.choices.skip.size() + "\n" + sample(plan.choices.skip));
            actions.add(this::skipped);
        }
        m.page(REVIEW, rows, disabled, n -> actions.get(n).run(), this::review);
    }

    private void skipped() {
        List<String> names = new ArrayList<>(plan.choices.skip);
        List<String> rows = new ArrayList<>();
        for (String name : names) rows.add(name + "\n" + ASSIGN);
        m.page("Overgeslagen   ·   " + names.size(), rows, Collections.emptySet(),
                n -> assign(names.get(n), ""), this::skipped);
    }

    private void preview(List<String> missing) {
        List<String> rows = new ArrayList<>();
        for (String dir : missing) rows.add(dir + "\n" + label(FolderMatch.code(dir)));
        m.page("Mappen maken   ·   " + missing.size(), rows, Collections.emptySet(), n -> review(),
                () -> preview(missing));
    }

    private void linked() {
        List<String> rows = new ArrayList<>(), dirs = new ArrayList<>();
        for (String dir : FolderMatch.directories()) {
            String code = FolderMatch.code(dir);
            String name = folders.known.get(code);
            if (name == null) continue;
            rows.add(label(code) + "\n" + name + "   ·   " + T.ui(folders.manual.contains(dir) ? "Gekozen" : "Automatisch"));
            dirs.add(dir);
        }
        if (rows.isEmpty()) { review(); return; }
        m.page("Gekoppeld   ·   " + dirs.size(), rows, Collections.emptySet(),
                n -> chooseFolder(dirs.get(n)), this::linked);
    }

    private void chooseFolder(String dir) {
        String code = FolderMatch.code(dir);
        List<String> options = folders.possible.getOrDefault(dir, Collections.emptyList());
        List<String> rows = new ArrayList<>();
        for (String name : options)
            rows.add(name + (name.equals(folders.known.get(code)) ? "   ✓" : ""));
        if (plan.choices.picked.containsKey(dir))
            rows.add("Eigen map loskoppelen\nBestanden blijven staan");
        if (rows.isEmpty()) { review(); return; }
        m.page("Map kiezen   ·   " + label(code), rows, Collections.emptySet(), n -> {
            if (n < options.size()) plan.choices.assign(code, options.get(n));
            else plan.choices.picked.remove(dir);
            review();
        }, () -> chooseFolder(dir));
    }

    private void assign(String name, String query) {
        List<String> rows = new ArrayList<>(), codes = new ArrayList<>();
        rows.add("Zoek systeem\n" + (query.isEmpty() ? name : query));
        rows.add(SKIP + "\n" + name);
        if (!query.isEmpty()) rows.add("Alle systemen");
        String q = norm(query);
        for (String dir : FolderMatch.directories()) {
            String code = FolderMatch.code(dir);
            if (m.platforms.matches(code, dir, q, query)) codes.add(code);
        }
        m.platforms.sortCodes(codes, query);
        String suggestion = query.isEmpty() ? FolderMatch.suggestion(name) : "";
        if (!suggestion.isEmpty() && codes.remove(suggestion)) codes.add(0, suggestion);
        int start = rows.size();
        for (String code : codes) {
            String known = folders.known.get(code);
            rows.add(label(code) + (code.equals(suggestion) ? "?" : "") + "\n"
                    + (known == null ? folder(code) : known + "   →   " + name));
        }
        m.page(ASSIGN + "   ·   " + name, rows, Collections.emptySet(), n -> {
            if (n == 0) {
                m.input("Zoek systeem", query, "Bijvoorbeeld PS2 of GameCube", false, value -> assign(name, value));
            } else if (n == 1) {
                plan.choices.ignore(name);
                review();
            } else if (n < start) {
                assign(name, "");
            } else {
                String code = codes.get(n - start);
                Runnable apply = () -> { plan.choices.assign(code, name); review(); };
                String old = folders.known.get(code);
                if (old == null) apply.run();
                else m.confirm(label(code), old + "   →   " + name + "\n\n" + T.ui("Bestanden blijven staan"),
                        "Wijzigen", apply);
            }
        }, () -> assign(name, query));
    }

    private void save() {
        if (DownloadMethod.routeBusy()) {
            m.toast(DownloadMethod.BUSY);
            review();
            return;
        }
        m.doWork(plan.populate ? "Mappen maken…" : "Hoofdmap controleren", plan.path,
                () -> plan.apply(m.getApplicationContext(), m.prefs), result -> {
                    m.refreshLocal();
                    m.toast("Hoofdmap ingesteld");
                    m.scanRoot(false, after);
                });
    }
}
