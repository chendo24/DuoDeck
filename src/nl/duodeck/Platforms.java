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
    void home() {
        String root = m.prefs.getString("map." + ROOT, null);
        boolean unzip = m.prefs.getBoolean("unzip", true);
        m.page("Opslag en uitpakken",
                Arrays.asList("Hoofdmap   ·   " + (root == null ? "Kiezen" : "Wijzigen") + "\n"
                                + (root == null ? "Kies de map ROMs. De juiste ES-DE-submappen worden "
                                                        + "vanzelf gebruikt."
                                                : path(m.prefs, ROOT)),
                        "ZIP uitpakken   ·   " + (unzip ? "Aan" : "Uit") + "\n"
                                + (unzip ? "Alleen de spelbestanden blijven over. Arcade en eigen "
                                                        + "uitzonderingen blijven gelden."
                                         : "Je bewaart de ZIP. Eigen instellingen per systeem blijven "
                                                        + "gelden."),
                        "Per systeem   ·   " + all.size()
                                + "\nKies een andere ROM-map of stel een uitzondering voor ZIP in.",
                        "Eigen systeem toevoegen\nGebruik de formaten van een bestaand systeem.",
                        "Hoe werken de mappen?\nBekijk een voorbeeld met Nintendo DS en PlayStation."),
                Collections.emptySet(), i -> {
                    if (i == 0) {
                        Nav.Page page = m.nav.page;
                        m.afterFolder = () -> m.nav.restore(page);
                        m.folder(ROOT);
                    }
                    if (i == 1) {
                        m.prefs.edit().putBoolean("unzip", !unzip).apply();
                        home();
                    }
                    if (i == 2)
                        list("", null);
                    if (i == 3)
                        m.input("Eigen systeem", "", "Naam van je systeem", false, v -> list("", s -> {
                            create(m.prefs, v, s);
                            details(v);
                        }));
                    if (i == 4)
                        m.confirm("ROM-mappen",
                                "Wijs ROMs aan als hoofdmap. Nintendo DS komt in nds, 3DS in n3ds en "
                                        + "PlayStation in psx. Ontbrekende mappen worden bij het opslaan "
                                        + "gemaakt. "
                                        + "Je eigen map per systeem gaat altijd voor. Bestaande bestanden "
                                        + "blijven staan.\n\n"
                                        + "Een ZIP wordt tijdelijk verwerkt en na uitpakken opgeruimd. Voor "
                                        + "arcade en 7z "
                                        + "blijft het archief standaard intact. Kies bij meerdere spellen "
                                        + "zelf één spel.",
                                "Sluiten", () -> {});
                }, this::home);
    }
    void browse(String query) {
        List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
        labels.add("Zoek systeem" + (query.isEmpty() ? "" : "   ·   " + query)
                + "\nZoek op naam, afkorting of map. Bijvoorbeeld nds, psx of Game Boy.");
        if (!query.isEmpty())
            labels.add("Alle systemen");
        String q = norm(query);
        Map<String, Integer> counts = new HashMap<>();
        for (Group row : Catalog.filter(m.feeds.values(), "", "Alles", m.stars))
            counts.merge(row.first().system, 1, Integer::sum);
        for (String code : all) {
            Systems s = entries.get(code);
            if (q.isEmpty() || norm(code + " " + s.label).contains(q) || code.equals(canonical(query))
                    || s.ext.contains(q))
                codes.add(code);
        }
        List<String> primary = Arrays.asList("DS", "3DS", "GBA", "GBC", "GB", "NES", "SNES", "N64", "GC",
                "Wii", "Switch", "PS1", "PS2", "PSP", "Vita", "DC", "MD");
        codes.sort(Comparator
                        .comparingInt((String s)
                                              -> s.equals(canonical(query)) ? -1
                                        : primary.contains(s)               ? primary.indexOf(s)
                                        : counts.containsKey(s)             ? 80
                                        : Guide.all.containsKey(s)          ? 90
                                                                            : 100)
                        .thenComparing(Systems::label, String.CASE_INSENSITIVE_ORDER));
        int offset = labels.size();
        for (String code : codes) {
            Guide book = Guide.all.get(code);
            int count = counts.getOrDefault(code, 0);
            String source = count > 0
                    ? count + (count == 1 ? " spel uit je bronnen" : " spellen uit je bronnen")
                    : "";
            if (book != null && m.browser.enabled()) {
                source += (source.isEmpty() ? "" : "\n") + book.brand() + "   ·   "
                        + (book.file(m).isFile() ? "Titellijst lokaal" : "Titellijst online");
            }
            labels.add(label(code) + "\n"
                    + (source.isEmpty() ? "Nog geen titels. Voeg een eigen bron toe." : source));
        }
        m.page("Systemen   ·   " + codes.size(), labels, Collections.emptySet(), i -> {
            if (i == 0)
                m.input("Zoek systeem", query, "Bijvoorbeeld nds of PS2", false, this::browse);
            else if (i < offset)
                browse("");
            else
                m.browser.enter(codes.get(i - offset));
        }, () -> browse(query));
    }
    void list(String query, Main.Receive<String> action) {
        List<String> codes = new ArrayList<>(), labels = new ArrayList<>();
        labels.add("Zoek systeem" + (query.isEmpty() ? "" : "   ·   " + query)
                + "\nNaam, afkorting of bestandsformaat");
        if (!query.isEmpty())
            labels.add("Alle systemen");
        String q = norm(query);
        for (String code : all) {
            Systems s = entries.get(code);
            if (!q.isEmpty() && !norm(code + " " + s.label).contains(q) && !code.equals(canonical(query))
                    && !s.ext.contains(q))
                continue;
            codes.add(code);
        }
        HashMap<String, Integer> counts = new HashMap<>();
        for (Group row : Catalog.filter(m.feeds.values(), "", "Alles", m.stars))
            counts.merge(row.first().system, 1, Integer::sum);
        codes.sort(Comparator
                        .comparingInt((String s)
                                              -> s.equals(canonical(query)) ? -1
                                        : counts.containsKey(s)             ? 0
                                                                            : 1)
                        .thenComparing(Systems::label, String.CASE_INSENSITIVE_ORDER));
        int offset = labels.size();
        for (String code : codes) {
            int n = counts.getOrDefault(code, 0);
            labels.add(label(code) + (label(code).equals(code) ? "" : "   ·   " + code) + "\n"
                    + (n == 0                ? "Geen titels"
                                    : n == 1 ? "1 titel"
                                             : n + " titels")
                    + "   ·   " + target(m.prefs, code) + "\n" + path(m.prefs, code));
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
        List<Group> items = Catalog.filter(m.feeds.values(), "", code, m.stars);
        long ready = items.stream().filter(Group::available).count();
        List<String> opts = new ArrayList<>(
                Arrays.asList("Bekijk catalogus   ·   " + items.size() + "\n" + ready + " met bestandsoptie",
                        "Eigen ROM-map kiezen\n" + target(m.prefs, code) + "\n" + path(m.prefs, code),
                        "ZIP   ·   " + (keep(m.prefs, code) ? "Bewaren" : "Automatisch uitpakken") + "\n"
                                + target(m.prefs, code) + "\n" + path(m.prefs, code),
                        "Bron toevoegen\nEen eigen catalogus koppelen aan de winkel",
                        "Eigen bestand\nVoeg een bestand toe voor " + code,
                        "Formaten en systeemnummer\n" + policy(m.prefs, code)));
        if (m.prefs.contains("map." + code))
            opts.add("Eigen map loskoppelen\nBestanden blijven staan");
        m.page(s.label, opts, Collections.emptySet(), i -> {
            if (i == 0) {
                m.browser.enter(code);
            } else if (i == 1) {
                Nav.Page back = m.nav.page;
                m.afterFolder = () -> m.nav.restore(back);
                m.folder(code);
            } else if (i == 2)
                m.menu("ZIP   ·   " + code,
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
                        });
            else if (i == 3)
                m.addSource();
            else if (i == 4)
                m.manual(code);
            else if (i == 5)
                m.confirm(s.label,
                        "Systeemcode   " + code + "\nScreenScraper   "
                                + (s.scraper > 0 ? "" + s.scraper : "geen gecontroleerd nummer") + "\n\n"
                                + (s.ext.isEmpty()
                                                ? "Alleen archiefopslag"
                                                : String.join(", ", new TreeSet<>(s.ext)) + " en archieven")
                                + "\n\nOpslag is geen garantie voor emulatie. DuoDeck voert niets uit.",
                        "Sluiten", () -> {});
            else
                m.confirm("Map loskoppelen?",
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
                        });
        }, () -> details(code));
    }
}
