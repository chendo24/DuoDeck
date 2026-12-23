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
                        : visible + (visible == 1 ? " platform actief · volgt hoofdmap"
                                : " platformen actief · volgt hoofdmap"))
                : visible + " platformen actief · handmatige keuze";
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
                        m.input("Eigen systeem", "", "Naam van je systeem", false, v -> listTemplates("", s -> {
                            create(m.prefs, v, s);
                            m.onPlatformsChanged();
                            details(v);
                        }));
                    if (i == 5)
                        m.confirm("ROM-mappen",
                                "Wijs ROMs aan als hoofdmap. Standaard volgt DuoDeck precies de bekende "
                                        + "ES-DE-submappen die daarin staan, zoals nds, gba, n3ds en psx. "
                                        + "Zet je hoofdmap volgen uit, dan kies je platformen zelf en kunnen "
                                        + "ontbrekende mappen bij het opslaan worden gemaakt.\n\n"
                                        + "Een eigen map per systeem bepaalt de opslaglocatie, maar maakt een "
                                        + "verborgen of ontbrekend platform niet vanzelf zichtbaar. Een ZIP "
                                        + "wordt tijdelijk verwerkt en na uitpakken opgeruimd; arcade en 7z "
                                        + "blijven standaard intact.",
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
                    Nav.Page back = m.nav.page;
                    m.scanRoot(true, () -> {
                        if (m.current != null && "Zichtbare platformen".equals(m.currentTitle))
                            visibleMenu(query);
                        else if (back != null)
                            m.nav.restore(back);
                    });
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
                Nav.Page back = m.nav.page;
                m.scanRoot(true, () -> {
                    if (m.current != null && "Zichtbare platformen".equals(m.currentTitle))
                        visibleMenu(query);
                    else if (back != null)
                        m.nav.restore(back);
                });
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
    boolean matches(String code, String folderName, String q, String raw) {
        if (q.isEmpty())
            return true;
        Systems s = entries.get(code);
        return norm(code + " " + s.label + " " + folderName).contains(q)
                || code.equals(canonical(raw)) || s.ext.contains(q);
    }
    void sortCodes(List<String> codes, String query, Map<String, Integer> counts) {
        List<String> primary = Arrays.asList("DS", "3DS", "GBA", "GBC", "GB", "NES", "SNES", "N64", "GC",
                "Wii", "WiiU", "Switch", "PS1", "PS2", "PSP", "Vita", "DC", "Saturn", "MD");
        codes.sort(Comparator
                .comparingInt((String s) -> s.equals(canonical(query)) ? -1
                        : counts != null && counts.containsKey(s) ? 0
                        : primary.contains(s) ? 1 + primary.indexOf(s)
                        : BlueRoms.playable(s) ? 40
                        : Guide.all.containsKey(s) ? 60 : 80)
                .thenComparing(Systems::label, String.CASE_INSENSITIVE_ORDER));
    }
    void browse(String query) {
        List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        List<String> visible = m.visiblePlatforms();
        if (visible.isEmpty()) {
            labels.add("Geen zichtbare platformen\n" + m.platformEmptyReason()
                    + "\nTik om Zichtbare platformen te openen.");
            actions.add(() -> visibleMenu(""));
            m.page("Systemen   ·   0", labels, Collections.emptySet(), i -> actions.get(i).run(),
                    () -> browse(query));
            return;
        }
        labels.add("Zoek systeem" + (query.isEmpty() ? "" : "   ·   " + query)
                + "\nZoek op naam, afkorting of map. Bijvoorbeeld nds, psx of Game Boy.");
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
            Guide book = Guide.all.get(code);
            int count = counts.getOrDefault(code, 0);
            List<String> notes = new ArrayList<>();
            if (count > 0)
                notes.add(count + (count == 1 ? " spel geladen" : " spellen geladen"));
            if (BlueRoms.playable(code) && BlueRoms.enabled(m) > 0)
                notes.add("BlueRoms");
            if (book != null && m.browser.enabled())
                notes.add(book.brand() + (book.file(m).isFile() ? " (lokaal)" : " (online)"));
            labels.add(label(code) + "\n" + (notes.isEmpty()
                    ? "Nog geen titels. Voeg een eigen bron toe."
                    : String.join("   ·   ", notes)));
            actions.add(() -> m.browser.enter(code));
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
        m.menu((action == null ? "Systeemmappen" : "Kies systeem") + "   ·   " + codes.size(), labels, i -> {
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
        });
    }
    void details(String code) {
        Systems s = entries.get(code);
        boolean shown = m.platformVisible(code);
        boolean on = enabled(m.prefs, code);
        boolean folderKnown = hasFolder(code);
        List<Group> items = Catalog.filter(m.feeds.values(), "", code, m.stars);
        long ready = items.stream().filter(Group::available).count();
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        Set<Integer> disabled = new HashSet<>();
        if (!shown)
            disabled.add(opts.size());
        opts.add("Bekijk catalogus   ·   " + items.size() + "\n"
                + (shown ? ready + " met bestandsoptie" : m.platformReason(code)));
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
            opts.add("Eigen ROM-map kiezen\n" + target(m.prefs, code) + "\n" + path(m.prefs, code));
            acts.add(() -> {
                Nav.Page back = m.nav.page;
                m.afterFolder = () -> m.nav.restore(back);
                m.folder(code);
            });
            opts.add("ZIP   ·   " + (keep(m.prefs, code) ? "Bewaren" : "Automatisch uitpakken") + "\n"
                    + target(m.prefs, code) + "\n" + path(m.prefs, code));
            acts.add(() -> m.menu("ZIP   ·   " + code,
                    Arrays.asList("Automatisch uitpakken\nEén spel of samenhangende discbestanden in "
                                    + path(m.prefs, code),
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
        if (!shown) {
            opts.add("Zichtbare platformen\nControleer hoofdmap of schakel platformen aan.");
            acts.add(() -> visibleMenu(""));
        }
        opts.add("Bron toevoegen\nEen eigen zoekbron koppelen aan de winkel");
        acts.add(m::addSource);
        if (folderKnown) {
            if (!shown)
                disabled.add(opts.size());
            opts.add("Eigen bestand\n" + (shown ? "Voeg een bestand toe voor " + code : m.platformReason(code)));
            acts.add(() -> m.manual(code));
        }
        opts.add("Formaten en systeemnummer\n" + (folderKnown ? policy(m.prefs, code)
                : "Alleen metadata · nog geen bekende systeemmap."));
        acts.add(() -> m.confirm(s.label,
                "Systeemcode   " + code + "\nScreenScraper   "
                        + (s.scraper > 0 ? "" + s.scraper : "geen gecontroleerd nummer") + "\n\n"
                        + (!folderKnown ? "Alleen metadata · nog geen bekende systeemmap voor downloads."
                                : s.ext.isEmpty() ? "Alleen archiefopslag"
                                        : String.join(", ", new TreeSet<>(s.ext)) + " en archieven")
                        + "\n\nOpslag is geen garantie voor emulatie. DuoDeck voert niets uit.",
                "Sluiten", () -> {}));
        if (m.prefs.contains("map." + code)) {
            opts.add("Eigen map loskoppelen\nBestanden blijven staan");
            acts.add(() -> m.confirm("Map loskoppelen?",
                    path(m.prefs, code) + "\n\nDe hoofdmap wordt gebruikt als die is ingesteld.",
                    "Loskoppelen", () -> {
                        String old = m.prefs.getString("map." + code, null);
                        m.prefs.edit().remove("map." + code).apply();
                        if (old != null && !m.prefs.getAll().containsValue(old))
                            try {
                                m.getContentResolver().releasePersistableUriPermission(
                                        android.net.Uri.parse(old), 3);
                            } catch (Exception ignored) {
                            }
                        details(code);
                    }));
        }
        m.page(s.label, opts, disabled, i -> acts.get(i).run(), () -> details(code));
    }
}
