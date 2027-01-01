package nl.duodeck;

import android.net.Uri;
import java.util.*;

import static nl.duodeck.Systems.*;

/** One choice followed by Android's own folder permission. The exceptional
 * paths deal with one specific question at a time. No mandatory e-mail,
 * account or extra storage permission. All disk operations run off the UI. */
final class QuickFolders {
    static final String FIND = "Mijn mappen herkennen";
    static final String MAKE = "Laat DuoShop mappen maken";
    static final String PICK = "Kies de map met je spellen.";
    static final String PLACE = "Kies alleen een plek voor ROMs.";
    static final String AGAIN = "Andere map kiezen";
    static final String WHICH = "Welke map?";
    static final String WHAT = "Welke console?";
    static final String EMPT = "Geen systeemmap gevonden";
    static final String SINGLE = "Kies één map hoger";
    static final String LATER = "Later instellen";
    static final String MANUAL = "Zelf kiezen";
    static final String ADVANCED = "Meer opties";
    static final String MODIFY = "ROM-map wijzigen";
    static final String MATCH = "Mappen aanpassen";
    static final String READY = "ROM-map klaar";
    static final String STATUS = "mappen";
    static final String IN_FOLDER = "Alleen mijn systemen";
    static final String CONTROL = "Map kiezen voor";
    static final String SOURCES = "Bronnen beheren";
    final Main m;
    final Runnable after;
    final String system;
    final boolean create;
    final Nav.Page origin;
    final Set<String> later = new HashSet<>();
    RomDiscovery discovery;
    RomRoot plan;
    volatile boolean saving;

    private QuickFolders(Main m, boolean create, String system, Runnable after) {
        this.m = m;
        this.create = create;
        this.system = system;
        this.after = after;
        origin = m.nav.parent();
    }

    static String row(boolean create) {
        return create ? MAKE + "\n" + PLACE : FIND + "\n" + PICK;
    }

    static void start(Main m, String system, Runnable after) {
        m.page(RomSetup.MENU, Arrays.asList(row(false), row(true)), Collections.emptySet(),
                n -> pick(m, n == 1, system, after), () -> start(m, system, after));
    }

    static void pick(Main m, boolean create, String system, Runnable after) {
        pick(m, create, system, after, null);
    }

    private static void pick(Main m, boolean create, String system, Runnable after, Uri initial) {
        if (DownloadMethod.routeBusy()) {
            m.toast(DownloadMethod.BUSY);
            m.nav.restore(m.nav.page);
            return;
        }
        m.afterFolder = after;
        m.systemForRoot = system;
        m.folder(create ? RomRoot.NEW : ROOT, initial);
    }

    static void selected(Main m, Uri picked, boolean create, String system, Runnable after) {
        if (m.notice != null && m.notice.startsWith(READY)) m.meldingWeg();
        QuickFolders flow = new QuickFolders(m, create, system, after);
        m.doWork("Mappen zoeken…", location(Files.parentId(picked)), false,
                () -> RomDiscovery.find(m.getContentResolver(), m.prefs, picked, create),
                flow::found);
    }

    static void fix(Main m, String system, Runnable after) {
        String uri = m.prefs.getString(RomRoot.ROOT_KEY, null);
        if (uri == null) { start(m, system, after); return; }
        if (DownloadMethod.routeBusy()) {
            m.toast(DownloadMethod.BUSY);
            m.nav.restore(m.nav.page);
            return;
        }
        QuickFolders flow = new QuickFolders(m, false, system, after);
        if (m.notice != null && m.notice.startsWith(READY)) m.meldingWeg();
        m.doWork("Mappen zoeken…", path(m.prefs, ROOT), false, () -> {
            Uri tree = Uri.parse(uri);
            try {
                granted(m.getContentResolver(), tree);
                RomRoot root = RomRoot.inspect(m.getContentResolver(), m.prefs, tree, false);
                // Recheck this exact location. Don't move to a nested ROMs
                // tree when the player just asked to rescan an existing one.
                return RomDiscovery.rescan(m.getContentResolver(), m.prefs, root, system == null);
            } catch (Exception offline) {
                return null; // No writes, no automatic switch to a different root.
            }
        }, result -> {
            if (result == null) {
                m.page("Toegang vervallen. Kies je ROM-map opnieuw.",
                        Collections.singletonList(AGAIN + "\n" + path(m.prefs, ROOT)),
                        Collections.emptySet(), n -> flow.again(), () -> fix(m, system, after));
            } else flow.found(result);
        });
    }

    private void found(RomDiscovery discovery) {
        this.discovery = discovery;
        plan = discovery.roots.get(0);
        if (discovery.single) {
            m.page(SINGLE, Collections.singletonList(AGAIN + "\n" + RomDiscovery.SELECT_AGAIN),
                    Collections.emptySet(), n -> again(), () -> found(discovery));
            return;
        }
        if (discovery.roots.size() > 1) {
            List<String> rows = new ArrayList<>();
            for (RomRoot option : discovery.roots)
                rows.add(RomDiscovery.leaf(option.tree) + "\n" + option.path);
            m.page(WHICH, rows, Collections.emptySet(), n -> {
                plan = discovery.roots.get(n);
                m.doWork("Mappen zoeken…", plan.path, false, () -> {
                    discovery.discover(plan);
                    return plan;
                }, p -> next());
            }, () -> found(discovery));
            return;
        }
        if (create && !plan.populate) {
            // A pre-existing collection with a different name. Don't create
            // another ROMs inside it or add dozens of folders unannounced.
            m.page("Bestaande mappen gevonden", Arrays.asList(
                    "Bestaande mappen gebruiken\n" + plan.path,
                    RomSetup.FILL + "\n" + plan.path,
                    AGAIN + "\n" + PLACE), Collections.emptySet(), n -> {
                        if (n == 2) again();
                        else {
                            plan.populate = n == 1;
                            next();
                        }
                    }, () -> found(discovery));
            return;
        }
        next();
    }

    private void again() {
        m.nav.through = origin;
        Uri initial = null;
        if (discovery != null && discovery.single) {
            String id = Files.parentId(plan.tree);
            int i = id.lastIndexOf('/');
            // Only a suggestion for the Android picker, never a parent grant.
            if (i > id.indexOf(':') && i > 0) initial = android.provider.DocumentsContract
                    .buildDocumentUri(plan.tree.getAuthority(), id.substring(0, i));
        }
        pick(m, create, system, after, initial);
    }

    private void next() {
        if (saving) return;
        Folders f = plan.folders.finish(plan.choices);
        // An interrupted download should ask about that console, not about
        // dozens of other systems. An unrelated folder is never an error.
        if (system != null && f.conflicts.contains(system) && !m.prefs.contains("map." + system)) {
            duplicate(folder(system));
            return;
        }
        if (system == null) {
            for (String dir : FolderMatch.directories()) {
                String code = FolderMatch.code(dir);
                if (f.conflicts.contains(code) && !later.contains(dir) && !m.prefs.contains("map." + code)) {
                    duplicate(dir);
                    return;
                }
            }
        }
        if (discovery != null) {
            for (String name : f.unassigned) {
                String hint = discovery.hints.get(name);
                boolean evidence = discovery.candidates.contains(name);
                if (hint == null && !evidence) continue;
                if (system != null && (f.known.containsKey(system) || hint != null && !system.equals(hint)))
                    continue;
                if (hint != null && (f.known.containsKey(hint) || f.conflicts.contains(hint))) continue;
                unknown(name, hint);
                return;
            }
        }
        if (discovery != null && !discovery.rescan && !plan.populate && !RomDiscovery.recognized(plan)) {
            empty();
            return;
        }
        save();
    }

    private void duplicate(String dir) {
        String code = FolderMatch.code(dir);
        List<String> options = plan.folders.possible.getOrDefault(dir, Collections.emptyList());
        List<String> rows = new ArrayList<>();
        boolean broken = plan.folders.broken.contains(dir);
        if (!broken) for (String name : options)
            rows.add(name + "\n" + label(code));
        int count = rows.size();
        String missing = plan.choices.remembered(dir);
        boolean changed = missing != null && plan.choices.review.contains(missing);
        boolean lost = !broken && missing != null && (options.isEmpty() || changed);
        if (lost)
            rows.add("Eigen map loskoppelen\n" + missing);
        if (count == 0) rows.add(AGAIN + "\n" + (broken ? RomRoot.COLLISION : plan.path));
        if (system == null) rows.add(LATER + "\nBestanden blijven staan");
        m.nav.beginBij(0);
        m.page(WHICH + "   ·   " + label(code), rows, Collections.emptySet(), n -> {
            if (n < count) {
                plan.choices.assign(code, options.get(n));
                next();
            } else if (lost && n == count) {
                plan.choices.forget(dir);
                next();
            } else if (count == 0 && n == (lost ? 1 : 0)) {
                again();
            } else {
                // Save the clear matches, block only ambiguous writes.
                for (String c : plan.folders.conflicts) later.add(folder(c));
                save();
            }
        }, () -> duplicate(dir));
    }

    private void unknown(String name, String hint) {
        List<String> rows = new ArrayList<>();
        if (hint != null) rows.add(label(hint) + "\n" + name);
        rows.add(MANUAL + "\n" + name);
        rows.add(RomSetup.SKIP + "\nBestanden blijven staan");
        if (plan.folders.unassigned.size() > 1 && RomDiscovery.recognized(plan))
            rows.add(LATER + "\n" + plan.path);
        m.nav.beginBij(0);
        m.page(WHAT + "   ·   " + name, rows, Collections.emptySet(), n -> {
            if (hint != null && n == 0) {
                plan.choices.assign(hint, name);
                next();
            } else if (n == (hint == null ? 0 : 1)) {
                new RomSetup(m, plan, after).pickSystem(name, this::next);
            } else if (n == (hint == null ? 1 : 2)) {
                plan.choices.ignore(name);
                next();
            } else save();
        }, () -> unknown(name, hint));
    }

    private void empty() {
        List<String> rows = new ArrayList<>();
        rows.add(AGAIN + "\n" + PICK);
        if (!plan.folders.unassigned.isEmpty() || !plan.choices.skip.isEmpty())
            rows.add(MANUAL + "\n" + plan.path);
        rows.add(MAKE + "\n" + (RomDiscovery.leaf(plan.tree).equalsIgnoreCase("roms")
                ? plan.path : plan.path + " › ROMs"));
        m.page(EMPT, rows, Collections.emptySet(), n -> {
            if (n == 0) again();
            else if (n == rows.size() - 1) selected(m, plan.tree, true, system, after);
            else new RomSetup(m, plan, after).chooseUnmatched(this::next);
        }, this::empty);
    }

    private void save() {
        if (saving) return;
        if (DownloadMethod.routeBusy()) {
            m.toast(DownloadMethod.BUSY);
            m.nav.restore(origin);
            return;
        }
        saving = true;
        boolean make = plan.populate && !plan.missing().isEmpty();
        m.doWork(make ? "Mappen maken…" : "Mappen zoeken…", plan.path, make, () -> {
            try { return plan.apply(m.getApplicationContext(), m.prefs); }
            catch (Exception e) { saving = false; throw e; }
        }, result -> {
            m.foldersChanged();
            int count = new HashSet<>(result.known.values()).size();
            m.toast(READY + " ✓   ·   " + (count == 1 ? "1 map" : count + " " + STATUS));
            if (m.current != null && m.current.isShowing()) m.current.dismiss();
            m.scanRoot(false, () -> {
                if (after == null) return;
                Nav.Page previous = m.nav.through;
                m.nav.through = origin == null ? null : origin.parent;
                try { after.run(); }
                finally { m.nav.through = previous; }
            });
        });
    }
}
