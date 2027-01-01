package nl.duodeck;
import static nl.duodeck.Systems.*;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import java.util.*;

final class Platforms {
    final Main m;
    Platforms(Main m) {
        this.m = m;
    }
    int folderSystemCount() {
        int n = 0;
        for (String code : all)
            if (hasFolder(code))
                n++;
        return n;
    }
    static final String STORAGE = "ROM-mappen";
    void home() {
        String root = m.prefs.getString(RomRoot.ROOT_KEY, null);
        boolean unzip = m.prefs.getBoolean("unzip", true);
        boolean follow = follows(m.prefs);
        List<String> rows = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (root == null) {
            for (boolean create : new boolean[]{false, true}) {
                rows.add(QuickFolders.row(create));
                acts.add(() -> {
                    Nav.Page back = m.nav.page;
                    QuickFolders.pick(m, create, null, () -> m.nav.restore(back));
                });
            }
        } else {
            String attention = "";
            for (String code : all) if (FolderMatch.needsChoice(m.prefs, code)) {
                attention = QuickFolders.CONTROL + " · " + label(code);
                break;
            }
            String verified = m.bericht().startsWith(QuickFolders.READY + " ✓")
                    ? "✓ " + m.bericht().substring(m.bericht().lastIndexOf('·') + 1).trim() + "   ·   " : "";
            rows.add(QuickFolders.FIND + "\n" + (attention.isEmpty() ? verified + path(m.prefs, ROOT) : attention));
            acts.add(() -> {
                Nav.Page back = m.nav.page;
                QuickFolders.fix(m, null, () -> m.nav.restore(back));
            });
            rows.add(QuickFolders.MODIFY + "\nHerkennen of maken");
            acts.add(() -> {
                Nav.Page back = m.nav.page;
                m.kiesRomMap(() -> m.nav.restore(back));
            });
        }
        rows.add("ZIP uitpakken   ·   " + (unzip ? "Aan" : "Uit") + "\n"
                + (unzip ? "Na het uitpakken ruimt DuoShop de tijdelijke ZIP op." : "De ZIP blijft intact voor je emulator."));
        acts.add(() -> {
            m.prefs.edit().putBoolean("unzip", !unzip).apply();
            m.playSfx(unzip ? SoundEngine.FAV_OFF : SoundEngine.FAV_ON);
            home();
        });
        if (root != null) {
            rows.add(QuickFolders.IN_FOLDER + "   ·   " + (follow ? "Aan" : "Uit")
                    + "\n" + (follow ? "Alleen aanwezige bekende submappen worden aangeboden."
                    : "Bij een download maakt DuoShop ontbrekende systeemmappen aan."));
            acts.add(() -> {
                m.prefs.edit().putBoolean("followRoot", !follow).apply();
                m.playSfx(follow ? SoundEngine.FAV_OFF : SoundEngine.FAV_ON);
                if (follow) m.onPlatformsChanged();
                else m.scanRoot(false, () -> {
                    if (m.current != null && STORAGE.equals(m.currentTitle)) home();
                });
                home();
            });
        }
        String visibleLine = follow && (m.rootState == null || m.rootState.loading) ? "Hoofdmap wordt gescand…"
                : follow && !m.rootState.ready ? "Toegang vervallen. Kies je ROM-map opnieuw."
                : "Kies welke consoles je in de winkel ziet.";
        rows.add("Zichtbare platformen\n" + visibleLine);
        acts.add(() -> visibleMenu(""));
        rows.add(QuickFolders.ADVANCED + "\n" + QuickFolders.MATCH + " · Systeemmappen · Back-up & herstel");
        acts.add(this::advanced);
        m.page(STORAGE, rows, Collections.emptySet(), n -> acts.get(n).run(), this::home);
    }

    void advanced() {
        String root = m.prefs.getString(RomRoot.ROOT_KEY, null);
        List<String> rows = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (root != null) {
            rows.add(QuickFolders.MATCH + "\n" + path(m.prefs, ROOT));
            actions.add(() -> {
                Nav.Page back = m.nav.page;
                RomSetup.inspect(m, android.net.Uri.parse(root), false, () -> m.nav.restore(back));
            });
        }
        rows.add("Systeemmappen   ·   " + folderSystemCount()
                + "\nKies een andere ROM-map of stel een uitzondering voor ZIP in.");
        actions.add(() -> list("", null));
        rows.add("Back-up & herstel\nFavorieten en instellingen veilig exporteren of terugzetten.");
        actions.add(() -> Backup.menu(m));
        rows.add("Eigen systeem toevoegen\nGebruik de formaten van een bestaand systeem.");
        actions.add(() -> m.input("Eigen systeem", "", "Naam van je systeem", false, v -> listTemplates("", s -> {
            create(m.prefs, v, s);
            m.onPlatformsChanged();
            details(v);
        })));
        rows.add("Hoe werken de mappen?\nBekijk uitleg over ES-DE-mappen en zichtbare platformen.");
        actions.add(() -> m.confirm(STORAGE,
                QuickFolders.FIND + "\n" + RomSetup.MATCH + "\n\n" + QuickFolders.MAKE + "\n" + RomSetup.CREATE_ALL
                + "\nES-DE   ·   nds, n3ds, gba, psx, switch"
                + "\n\n" + QuickFolders.IN_FOLDER + "\nAlleen aanwezige bekende submappen worden aangeboden.\n\n"
                + "Een eigen systeemmap heeft altijd voorrang.", "Sluiten", () -> {}));
        m.page(QuickFolders.ADVANCED, rows, Collections.emptySet(), n -> actions.get(n).run(), this::advanced);
    }
    void visibleMenu(String query) {
        SourceCoverage coverage = m.coverage();
        boolean follow = follows(m.prefs);
        RootState state = m.rootState;
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        Set<Integer> disabled = new HashSet<>();
        if (follow) {
            String status = state == null || state.loading ? "Scannen…"
                    : !state.ready ? "Fout · Tik om opnieuw te proberen"
                    : state.folders.known.size() + " gevonden"
                            + (state.folders.conflicts.isEmpty() ? ""
                                    : " · " + state.folders.conflicts.size() + " conflict");
            labels.add("Hoofdmap opnieuw scannen   ·   " + status + "\n" + path(m.prefs, ROOT));
            actions.add(() -> {
                Nav.Page back = m.nav.page;
                QuickFolders.fix(m, null, () -> m.nav.restore(back));
            });
            if (state != null && !state.loading && !state.ready) {
                labels.add("Hoofdmap kiezen\n" + state.error + "\nOf zet ‘Alleen mijn systemen’ uit.");
                actions.add(() -> {
                    Nav.Page back = m.nav.page;
                    m.kiesRomMap(() -> m.nav.restore(back));
                });
            }
        }
        labels.add("Zoek platform" + (query.isEmpty() ? "" : "   ·   " + query)
                + "\nZoek op naam, afkorting of mapnaam.");
        actions.add(() -> m.input("Zoek platform", query, "Bijvoorbeeld nds, gba of psx", false, this::visibleMenu));
        if (!query.isEmpty()) {
            labels.add("Alle platformen tonen");
            actions.add(() -> visibleMenu(""));
        }
        String q = norm(query);
        if (follow) {
            // while it scans or when it went wrong, the rows above already say so
            if (state != null && !state.loading && state.ready) {
                List<String> found = new ArrayList<>(state.folders.known.keySet());
                List<String> conflicts = new ArrayList<>(state.folders.conflicts);
                found.removeIf(code -> !matches(code, state.folders.known.get(code), q, query));
                conflicts.removeIf(code -> !matches(code, folder(code), q, query));
                sortCodes(found, query);
                sortCodes(conflicts, query);
                if (found.isEmpty() && conflicts.isEmpty()) {
                    disabled.add(labels.size());
                    labels.add((query.isEmpty() ? "Geen bekende systeemmappen gevonden"
                                    : "Geen platform gevonden")
                            + "\n" + (query.isEmpty() ? "Of zet ‘Alleen mijn systemen’ uit." : "Alle platformen tonen"));
                    actions.add(() -> {});
                }
                for (String code : found) {
                    boolean on = enabled(m.prefs, code);
                    String real = state.folders.known.get(code);
                    String extra = coverage.count(code);
                    labels.add(label(code) + "   ·   " + (on ? "Aan" : "Uit") + "\nMap: " + real
                            + "   ·   " + extra);
                    actions.add(() -> {
                        m.prefs.edit().putBoolean("hide." + code, on).apply();
                        m.onPlatformsChanged();
                        visibleMenu(query);
                    });
                }
                for (String code : conflicts) {
                    labels.add(label(code) + "   ·   " + QuickFolders.WHICH + "\n" + RomSetup.CHOOSE);
                    actions.add(() -> QuickFolders.fix(m, code, () -> visibleMenu(query)));
                }
            }
        } else {
            List<String> codes = new ArrayList<>();
            for (String code : all)
                if (hasFolder(code) && matches(code, subfolder(m.prefs, code), q, query))
                    codes.add(code);
            sortCodes(codes, query);
            for (String code : codes) {
                boolean on = enabled(m.prefs, code);
                String extra = coverage.count(code);
                labels.add(label(code) + "   ·   " + (on ? "Aan" : "Uit") + "\nMap: " + subfolder(m.prefs, code)
                        + "   ·   " + extra);
                actions.add(() -> {
                    m.prefs.edit().putBoolean("hide." + code, on).apply();
                    m.onPlatformsChanged();
                    visibleMenu(query);
                });
            }
        }
        m.page("Zichtbare platformen", labels, disabled, i -> actions.get(i).run(), () -> visibleMenu(query));
    }

    boolean matches(String code, String folderName, String q, String raw) {
        if (q.isEmpty())
            return true;
        Systems s = entries.get(code);
        return norm(code + " " + s.label + " " + folderName).contains(q)
                || code.equals(canonical(raw)) || s.ext.contains(q);
    }
    void sortCodes(List<String> codes, String query) {
        String exact = query.isEmpty() ? null : canonical(query);
        codes.sort(Comparator
                .comparingInt((String s) -> s.equals(exact) ? -1
                        : Main.CONSOLE_ORDER.contains(s) ? Main.CONSOLE_ORDER.indexOf(s)
                        : BlueRoms.playable(s) ? 40 : 80)
                .thenComparing(Systems::label, String.CASE_INSENSITIVE_ORDER));
    }
    void browse(String query) {
        List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        SourceCoverage coverage = m.coverage();
        List<String> visible = new ArrayList<>(m.visibleActiveSystems());
        // also what only comes with the user's own files, just like L1 and R1
        for (String code : m.cycleFilters())
            if (!"Alles".equals(code) && !visible.contains(code))
                visible.add(code);
        if (visible.isEmpty()) {
            labels.add("Geen zichtbare platformen\n" + m.platformEmptyReason()
                    + "\nTik om Zichtbare platformen te openen.");
            actions.add(() -> visibleMenu(""));
            m.page("Systemen   ·   0", labels, Collections.emptySet(), i -> actions.get(i).run(),
                    () -> browse(query));
            return;
        }
        labels.add("Zoek systeem" + (query.isEmpty() ? "" : "   ·   " + query)
                + "\nZoek op naam of afkorting, bijv. N64 of PS2.");
        actions.add(() -> m.input("Zoek systeem", query, "Bijvoorbeeld nds of PS2", false, this::browse));
        if (!query.isEmpty()) {
            labels.add("Alle zichtbare systemen");
            actions.add(() -> browse(""));
        }
        String q = norm(query);
        for (String code : visible) {
            String dir = subfolder(m.prefs, code);
            if (matches(code, dir, q, query))
                codes.add(code);
        }
        sortCodes(codes, query);
        for (String code : codes) {
            int owned = m.ownedCount(code);
            String dir = subfolder(m.prefs, code);
            String note = owned > 0
                    ? owned + (owned == 1 ? " spel in je map" : " spellen in je map") + "  ·  " + dir
                    : "Map: " + dir + "   ·   " + coverage.count(code);
            labels.add(label(code) + "\n" + note);
            actions.add(() -> m.changeFilter(code));
        }
        if (codes.isEmpty()) {
            labels.add("Geen zichtbaar platform gevonden\nOpen Zichtbare platformen om mappen te controleren.");
            actions.add(() -> visibleMenu(query));
        }
        m.page("Systemen   ·   " + codes.size(), labels, Collections.emptySet(),
                i -> actions.get(i).run(), () -> browse(query));
    }
    void listTemplates(String query, Main.Receive<String> action) {
        List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
        labels.add("Zoek basissysteem" + (query.isEmpty() ? "" : "   ·   " + query)
                + "\nKies het platform waarvan de formaten worden overgenomen.");
        if (!query.isEmpty())
            labels.add("Alle systemen");
        String q = norm(query);
        for (String code : all) {
            Systems s = entries.get(code);
            if (!s.custom && hasFolder(code) && matches(code, folder(code), q, query))
                codes.add(code);
        }
        sortCodes(codes, query);
        int offset = labels.size();
        for (String code : codes)
            labels.add(label(code) + (label(code).equals(code) ? "" : "   ·   " + code)
                    + "\n." + String.join("  .", new TreeSet<>(entries.get(code).ext)));
        m.menu("Kies basissysteem", labels, i -> {
            if (i == 0)
                m.input("Zoek basissysteem", query, "Bijvoorbeeld NES of PS2", false,
                        v -> listTemplates(v, action));
            else if (i < offset)
                listTemplates("", action);
            else {
                try {
                    action.got(codes.get(i - offset));
                } catch (Exception e) {
                    m.toast(message(e));
                }
            }
        });
    }
    void list(String query, Main.Receive<String> action) {
        List<String> sourceCodes = new ArrayList<>();
        if (action != null) {
            sourceCodes.addAll(m.visiblePlatforms());
            if (sourceCodes.isEmpty()) {
                m.menu("Geen zichtbare platformen",
                        Collections.singletonList("Zichtbare platformen openen\n" + m.platformEmptyReason()),
                        i -> visibleMenu(""));
                return;
            }
        } else {
            for (String code : all)
                if (hasFolder(code))
                    sourceCodes.add(code);
        }
        List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
        labels.add("Zoek systeem" + (query.isEmpty() ? "" : "   ·   " + query)
                + "\nNaam, afkorting of bestandsformaat");
        if (!query.isEmpty())
            labels.add("Alle systemen");
        String q = norm(query);
        for (String code : sourceCodes)
            if (matches(code, subfolder(m.prefs, code), q, query))
                codes.add(code);
        sortCodes(codes, query);
        int offset = labels.size();
        for (String code : codes) {
            String state = m.platformVisible(code) ? "Actief" : m.platformStatus(code);
            labels.add(label(code) + (label(code).equals(code) ? "" : "   ·   " + code) + "\n"
                    + state + "   ·   " + target(m.prefs, code) + "\n" + path(m.prefs, code));
        }
        m.page((action == null ? "Systeemmappen" : "Kies systeem") + "   ·   " + codes.size(),
                labels, Collections.emptySet(), i -> {
            if (i == 0) {
                m.input("Zoek systeem", query, "Bijvoorbeeld PS2 of GameCube", false, v -> list(v, action));
                return;
            }
            if (i < offset) {
                list("", action);
                return;
            }
            String code = codes.get(i - offset);
            if (action == null)
                details(code);
            else
                try {
                    action.got(code);
                } catch (Exception e) {
                    m.toast(message(e));
                }
        }, () -> list(query, action));
    }
    void details(String code) {
        Systems s = entries.get(code);
        boolean shown = m.platformVisible(code);
        boolean on = enabled(m.prefs, code);
        boolean folderKnown = hasFolder(code);
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        Set<Integer> disabled = new HashSet<>();
        if (!shown)
            disabled.add(opts.size());
        opts.add(catalogus(code));
        acts.add(() -> m.browser.enter(code));
        if (folderKnown) {
            // on and off is one list for all consoles; from here only the way to it, for a console that is off
            if (!on && (!follows(m.prefs) || m.rootState != null && m.rootState.ready && m.rootState.folders.known.containsKey(code))) {
                opts.add("Zichtbare platformen\nZet " + s.label + " hier weer aan.");
                acts.add(() -> visibleMenu(s.label));
            }
            boolean los = !m.prefs.contains("map." + code) && !m.prefs.contains("map." + ROOT);
            if (los || FolderMatch.needsChoice(m.prefs, code)) {
                opts.add(los ? RomSetup.MENU + "\nHerkennen of maken"
                        : QuickFolders.WHICH + "\n" + RomSetup.CHOOSE);
                acts.add(() -> {
                    Nav.Page back = m.nav.page;
                    if (los) QuickFolders.start(m, null, () -> m.nav.restore(back));
                    else QuickFolders.fix(m, code, () -> m.nav.restore(back));
                });
            }
            opts.add("Eigen ROM-map kiezen\n" + target(m.prefs, code) + (los ? "" : "\n" + path(m.prefs, code)));
            acts.add(() -> {
                Nav.Page back = m.nav.page;
                m.afterFolder = () -> m.nav.restore(back);
                m.folder(code);
            });
            if (Addons.supported(code)) {
                opts.add("Update- & DLC-map\n" + Addons.displayPath(m.prefs, code));
                acts.add(() -> m.addonFolderSetup(code, () -> details(code)));
            }
            if (!s.ext.isEmpty()) {
                // the folder stands in the row above
                opts.add("ZIP   ·   " + (keep(m.prefs, code) ? "Bewaren\nHet hele archief blijft intact."
                                                              : "Automatisch uitpakken\nDe spelbestanden komen los in de map."));
                acts.add(() -> m.menu("ZIP   ·   " + code,
                        Arrays.asList("Automatisch uitpakken\nEén spel of samenhangende discbestanden"
                                        + (path(m.prefs, code).equals("Nog een map kiezen") ? "." : " in " + path(m.prefs, code)),
                                "ZIP bewaren\nHet hele archief blijft intact. Handig voor arcade.",
                                "Standaard gebruiken\nVolg de algemene instelling. Arcade blijft standaard "
                                        + "een ZIP."),
                        v -> {
                            if (v == 2)
                                m.prefs.edit().remove("keep." + code).apply();
                            else
                                m.prefs.edit().putBoolean("keep." + code, v == 1).apply();
                            details(code);
                        }));
            }
        }
        // what happens to a ZIP stands in the row above
        opts.add("Formaten en mapinfo\n" + (!folderKnown ? "Alleen metadata · nog geen bekende systeemmap."
                : s.ext.isEmpty() ? "ZIP en 7Z blijven intact" : String.join(", ", new TreeSet<>(s.ext)) + " en archieven"));
        acts.add(() -> m.confirm("Formaten · " + s.label,
                "Systeemcode   " + code + "\nES-DE-map   " + folder(code) + "\n\n"
                        + (!folderKnown ? "Alleen metadata · nog geen bekende systeemmap voor downloads."
                                : s.ext.isEmpty() ? "Alleen archiefopslag"
                                        : String.join(", ", new TreeSet<>(s.ext)) + " en archieven")
                        + "\n\nOpslag is geen garantie voor emulatie. DuoShop voert niets uit.",
                "Sluiten", () -> {}));
        if (m.prefs.contains("map." + code)) {
            opts.add("Eigen map loskoppelen\nBestanden blijven staan");
            acts.add(() -> m.confirm("Map loskoppelen?",
                    path(m.prefs, code) + "\n\nDe hoofdmap wordt gebruikt als die is ingesteld.",
                    "Loskoppelen", () -> {
                        String old = m.prefs.getString("map." + code, null);
                        m.prefs.edit().remove("map." + code).apply();
                        // a running download may still write there; access that stays does no harm
                        Systems.releaseUnused(m, m.prefs, old);
                        m.refreshLocal();
                        details(code);
                    }));
        }
        m.page(s.label, opts, disabled, i -> acts.get(i).run(), () -> details(code));
        android.app.AlertDialog open = m.current;
        geteld = () -> {
            if (open == null || m.current != open || !open.isShowing()) {
                geteld = null;
                return;
            }
            String nu = catalogus(code);
            if (!nu.equals(opts.get(0))) {
                opts.set(0, nu);
                m.herlees();
            }
        };
    }
    /** Counts again on the open page of a system: its games may still be coming in when it opens. */
    Runnable geteld;
    private String catalogus(String code) {
        List<Group> items = Catalog.filter(m.feeds.values(), "", code, m.stars);
        return "Bekijk catalogus   ·   " + items.size() + "\n" + (m.platformVisible(code)
                ? items.stream().filter(Group::available).count() + " met bestandsoptie" : m.platformReason(code));
    }
}
