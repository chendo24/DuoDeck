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
        m.menu("Systemen en ROM-mappen",
                Arrays.asList("Alle systemen   ·   " + all.size() + "\nZoeken, selecteren en mappen koppelen",
                        "Hoofdmap kiezen\n"
                                + (root == null ? "Eén map met een submap per systeem" : path(m.prefs, ROOT)),
                        "Eigen systeem toevoegen\nGebruik de formaten van een bestaand systeem",
                        "Hoe werken de mappen?"),
                i -> {
                    if (i == 0)
                        list("", null);
                    if (i == 1)
                        m.folder(ROOT);
                    if (i == 2)
                        m.input("Eigen systeem", "", "Naam van je systeem", false, v -> list("", s -> {
                            create(m.prefs, v, s);
                            details(v);
                        }));
                    if (i == 3)
                        m.confirm("ROM-mappen",
                                "Kies een hoofdmap, bijvoorbeeld Games. Bij opslag maakt DuoDeck daarin een "
                                + "submap met de systeemcode. Een aparte systeemmap heeft altijd voorrang. "
                                + "Geef toegang opnieuw als de SD-kaart wisselt. Niet elk systeem heeft een "
                                + "spelbron of een geschikt bestandsformaat.",
                                "Sluiten", () -> {});
                });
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
        m.menu((action == null ? "Systemen" : "Kies systeem") + "   ·   " + codes.size(), labels, i -> {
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
        List<String> opts = new ArrayList<>(Arrays.asList("Bekijk catalogus   ·   " + items.size() + "\n"
                        + ready + " met bestandsoptie · beschikbaarheid via TorBox",
                "Eigen ROM-map kiezen\n" + target(m.prefs, code) + "\n" + path(m.prefs, code),
                "ZIP   ·   " + (keep(m.prefs, code) ? "Bewaren" : "Automatisch uitpakken") + "\n"
                        + target(m.prefs, code) + "\n" + path(m.prefs, code),
                "Bron toevoegen\nEen eigen catalogus koppelen aan de winkel",
                "Eigen bestand via TorBox\nMagnet, torrent of directe bestandslink voor " + code,
                "Formaten en systeemnummer\n" + policy(m.prefs, code)));
        if (m.prefs.contains("map." + code))
            opts.add("Eigen map loskoppelen\nBestanden blijven staan");
        m.menu(s.label, opts, i -> {
            if (i == 0) {
                m.query = "";
                m.filter = code;
                m.focus = -1;
                m.reload(false);
            } else if (i == 1)
                m.folder(code);
            else if (i == 2)
                m.menu("ZIP   ·   " + code,
                        Arrays.asList("Automatisch uitpakken\nEén spel of samenhangende discbestanden in "
                                        + path(m.prefs, code),
                                "ZIP bewaren\nHet hele archief blijft intact. Handig voor arcade."),
                        v -> {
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
        });
    }
}
