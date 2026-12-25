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
    void home() {
        String root = m.prefs.getString("map." + ROOT, null);
        boolean unzip = m.prefs.getBoolean("unzip", true);
        int visible = m.visiblePlatforms().size();
        String visibleLine = follows(m.prefs)
                ? (m.rootState == null || m.rootState.loading ? "Hoofdmap wordt gescand…"
                        : !m.rootState.ready ? "Controle nodig · " + m.rootState.error
                        : "Volgt de mappen in je hoofdmap.")
                : "Je kiest zelf welke platformen in de winkel staan.";
        m.page("Opslag en uitpakken",
                Arrays.asList("Hoofdmap   ·   " + (root == null ? "Kiezen" : "Wijzigen") + "\n"
                                + (root == null ? "Kies de map ROMs. Alleen aanwezige ES-DE-mappen "
                                                        + "worden getoond."
                                                : path(m.prefs, ROOT)),
                        "Zichtbare platformen   ·   " + visible + "\n" + visibleLine,
                        "ZIP uitpakken   ·   " + (unzip ? "Aan" : "Uit") + "\n"
                                + (unzip ? "Alleen de spelbestanden blijven over. Arcade en eigen "
                                                        + "uitzonderingen blijven gelden."
                                         : "Je bewaart de ZIP. Eigen instellingen per systeem blijven "
                                                        + "gelden."),
                        "Per systeem   ·   " + folderSystemCount()
                                + "\nKies een andere ROM-map of stel een uitzondering voor ZIP in.",
                        "Back-up & herstel\nFavorieten en instellingen veilig exporteren of terugzetten.",
                        "Eigen systeem toevoegen\nGebruik de formaten van een bestaand systeem.",
                        "Hoe werken de mappen?\nBekijk uitleg over ES-DE-mappen en zichtbare platformen."),
                Collections.emptySet(), i -> {
                    if (i == 0) {
                        Nav.Page page = m.nav.page;
                        m.afterFolder = () -> m.nav.restore(page);
                        m.folder(ROOT);
                    }
                    if (i == 1)
                        visibleMenu("");
                    if (i == 2) {
                        m.prefs.edit().putBoolean("unzip", !unzip).apply();
                        home();
                    }
                    if (i == 3)
                        list("", null);
                    if (i == 4)
                        Backup.menu(m);
                    if (i == 5)
                        m.input("Eigen systeem", "", "Naam van je systeem", false, v -> listTemplates("", s -> {
                            create(m.prefs, v, s);
                            m.onPlatformsChanged();
                            details(v);
                        }));
                    if (i == 6)
                        m.confirm("ROM-mappen",
                                "Wijs ROMs aan als hoofdmap. Standaard volgt DuoShop precies de bekende "
                                        + "ES-DE-submappen die daarin staan, zoals nds, gba, n3ds en psx. "
                                        + "Zet je hoofdmap volgen uit, dan kies je platformen zelf en kunnen "
                                        + "ontbrekende mappen bij het opslaan worden gemaakt.\n\n"
                                        + "Een eigen map per systeem bepaalt de opslaglocatie, maar maakt een "
                                        + "verborgen of ontbrekend platform niet vanzelf zichtbaar. Een ZIP of 7Z "
                                        + "wordt tijdelijk verwerkt en na uitpakken opgeruimd; arcade blijft "
                                        + "standaard intact.",
                                "Sluiten", () -> {});
                }, this::home);
    }
    void visibleMenu(String query) {
        boolean hasRoot = m.prefs.contains("map." + ROOT);
        boolean follow = follows(m.prefs);
        RootState state = m.rootState;
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        Set<Integer> disabled = new HashSet<>();
        if (hasRoot) {
            labels.add("Hoofdmap volgen   ·   " + (follow ? "Aan" : "Uit") + "\n"
                    + (follow ? "Alleen aanwezige bekende submappen worden aangeboden."
                              : "Handmatige keuze is leidend. Ontbrekende mappen mogen worden gemaakt."));
            actions.add(() -> {
                m.prefs.edit().putBoolean("followRoot", !follow).apply();
                if (!follow) {
                    m.scanRoot(true, () -> {
                        if (m.current != null && m.current.isShowing()
                                && "Zichtbare platformen".equals(m.currentTitle))
                            visibleMenu(query);
                    });
                    visibleMenu(query);
                } else {
                    m.onPlatformsChanged();
                    visibleMenu(query);
                }
            });
        }
        if (follow) {
            String status = state == null || state.loading ? "Scannen…"
                    : !state.ready ? "Fout · Tik om opnieuw te proberen"
                    : state.folders.known.size() + " gevonden"
                            + (state.folders.conflicts.isEmpty() ? ""
                                    : " · " + state.folders.conflicts.size() + " conflict");
            labels.add("Hoofdmap opnieuw scannen   ·   " + status + "\n" + path(m.prefs, ROOT));
            actions.add(() -> {
                m.scanRoot(true, () -> {
                    if (m.current != null && m.current.isShowing()
                            && "Zichtbare platformen".equals(m.currentTitle))
                        visibleMenu(query);
                });
                visibleMenu(query);
            });
            if (state != null && !state.loading && !state.ready) {
                labels.add("Hoofdmap kiezen\n" + state.error);
                actions.add(() -> {
                    Nav.Page back = m.nav.page;
                    m.afterFolder = () -> m.nav.restore(back);
                    m.folder(ROOT);
                });
            }
        } else if (!hasRoot) {
            labels.add("Hoofdmap kiezen\nKies ROMs om automatisch alleen je eigen mappen te tonen.");
            actions.add(() -> {
                Nav.Page back = m.nav.page;
                m.afterFolder = () -> m.nav.restore(back);
                m.folder(ROOT);
            });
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
            if (state == null || state.loading) {
                disabled.add(labels.size());
                labels.add("Hoofdmap wordt gescand…\nEven geduld, directe submappen worden gecontroleerd.");
                actions.add(() -> {});
            } else if (!state.ready) {
                disabled.add(labels.size());
                labels.add("Hoofdmap niet beschikbaar\n" + state.error
                        + "\nKies de hoofdmap opnieuw of zet hoofdmap volgen uit.");
                actions.add(() -> {});
            } else {
                List<String> found = new ArrayList<>(state.folders.known.keySet());
                List<String> conflicts = new ArrayList<>(state.folders.conflicts);
                found.removeIf(code -> !matches(code, state.folders.known.get(code), q, query));
                conflicts.removeIf(code -> !matches(code, folder(code), q, query));
                sortCodes(found, query, null);
                sortCodes(conflicts, query, null);
                if (found.isEmpty() && conflicts.isEmpty()) {
                    disabled.add(labels.size());
                    labels.add((query.isEmpty() ? "Geen bekende systeemmappen gevonden"
                                    : "Geen platform gevonden")
                            + "\nGebruik ES-DE-mappen zoals nds, gba of psx, of zet hoofdmap volgen uit.");
                    actions.add(() -> {});
                }
                for (String code : found) {
                    boolean on = enabled(m.prefs, code);
                    String real = state.folders.known.get(code);
                    String extra = BlueRoms.playable(code) ? "BlueRoms"
                            : hasAnyDirectSource(code) ? "ROM-bronnen"
                            : Guide.all.containsKey(code) ? "Titellijst" : "Eigen bron";
                    labels.add(label(code) + "   ·   " + (on ? "Aan" : "Uit") + "\nMap: " + real
                            + "   ·   " + extra);
                    actions.add(() -> {
                        m.prefs.edit().putBoolean("hide." + code, on).apply();
                        m.onPlatformsChanged();
                        visibleMenu(query);
                    });
                }
                for (String code : conflicts) {
                    disabled.add(labels.size());
                    labels.add(label(code) + "   ·   Mapconflict\nControleer " + folder(code)
                            + " in je hoofdmap (dubbele naam of geen map).");
                    actions.add(() -> {});
                }
            }
        } else {
            List<String> codes = new ArrayList<>();
            for (String code : all)
                if (hasFolder(code) && matches(code, folder(code), q, query))
                    codes.add(code);
            sortCodes(codes, query, null);
            for (String code : codes) {
                boolean on = enabled(m.prefs, code);
                String extra = BlueRoms.playable(code) ? "BlueRoms"
                        : hasAnyDirectSource(code) ? "ROM-bronnen"
                        : Guide.all.containsKey(code) ? "Titellijst" : "Eigen bron";
                labels.add(label(code) + "   ·   " + (on ? "Aan" : "Uit") + "\nMap: " + folder(code)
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
    private static boolean hasAnyDirectSource(String code) {
        for (RomSources.Spec spec : RomSources.SPECS)
            if (RomSources.isDirect(spec.type) && RomSources.supported(spec.type, code))
                return true;
        return false;
    }

    boolean matches(String code, String folderName, String q, String raw) {
        if (q.isEmpty())
            return true;
        Systems s = entries.get(code);
        return norm(code + " " + s.label + " " + folderName).contains(q)
                || code.equals(canonical(raw)) || s.ext.contains(q);
    }
    void sortCodes(List<String> codes, String query, Map<String, Integer> counts) {
        codes.sort(Comparator
                .comparingInt((String s) -> s.equals(canonical(query)) ? -1
                        : Main.CONSOLE_ORDER.contains(s) ? Main.CONSOLE_ORDER.indexOf(s)
                        : BlueRoms.playable(s) ? 40 : 80)
                .thenComparing(Systems::label, String.CASE_INSENSITIVE_ORDER));
    }
    void browse(String query) {
        List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        List<String> visible = m.visibleActiveSystems();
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
        Map<String, Integer> counts = new HashMap<>();
        for (Group row : Catalog.filter(m.feeds.values(), "", "Alles", m.stars, m::platformVisible))
            counts.merge(row.first().system, 1, Integer::sum);
        for (String code : visible) {
            String dir = subfolder(m.prefs, code);
            if (matches(code, dir, q, query))
                codes.add(code);
        }
        sortCodes(codes, query, counts);
        for (String code : codes) {
            int owned = m.ownedCount(code);
            String dir = subfolder(m.prefs, code);
            String note = owned > 0
                    ? owned + (owned == 1 ? " spel in je map" : " spellen in je map") + "  ·  " + dir
                    : "Map: " + dir;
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
        sortCodes(codes, query, null);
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
        HashMap<String, Integer> counts = new HashMap<>();
        for (Group row : Catalog.filter(m.feeds.values(), "", "Alles", m.stars, m::platformVisible))
            counts.merge(row.first().system, 1, Integer::sum);
        sortCodes(codes, query, counts);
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
            opts.add((on ? "Platform uitschakelen" : "Platform inschakelen") + "\n"
                    + (on ? "Verberg " + s.label + " in de winkel en bij keuzes."
                          : "Toon " + s.label + " weer zodra de map klopt."));
            acts.add(() -> {
                m.prefs.edit().putBoolean("hide." + code, on).apply();
                m.onPlatformsChanged();
                details(code);
            });
            boolean los = !m.prefs.contains("map." + code) && !m.prefs.contains("map." + ROOT);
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
        opts.add("Formaten en mapinfo\n" + (folderKnown ? policy(m.prefs, code)
                : "Alleen metadata · nog geen bekende systeemmap."));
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
                        if (old != null && !m.prefs.getAll().containsValue(old)
                                && !BackgroundRunner.isRunning() && Transfer.current == null)
                            try {
                                m.getContentResolver().releasePersistableUriPermission(
                                        android.net.Uri.parse(old), 3);
                            } catch (Exception ignored) {
                            }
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
