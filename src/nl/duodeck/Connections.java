package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import java.util.*;
import org.json.JSONObject;

/** Service settings are confined here. No credential, query key or private URL enters a Game. */
final class Connections {
    final Main m;
    volatile Box.Plan plan;
    volatile long checked;
    boolean checking, failed;
    int request;
    Connections(Main m) {
        this.m = m;
    }
    boolean pro() {
        Box.Plan p = plan;
        long age = android.os.SystemClock.elapsedRealtime() - checked;
        return p != null && age >= 0 && age < 15 * 60_000 && p.pro() && m.vault.has(Vault.ACCOUNT);
    }
    String status() {
        if (!m.vault.has(Vault.ACCOUNT))
            return "Koppelen";
        if (checking)
            return "Controleren…";
        if (failed)
            return "Controle nodig";
        return plan == null ? "Gekoppeld" : plan.name();
    }
    void reset() {
        m.ui.removeCallbacks(renewal);
        ++request;
        plan = null;
        failed = checking = false;
    }
    final Runnable renewal = this::refreshIfNeeded;
    void refreshIfNeeded() {
        if (Main.live == m && m.active && !checking && m.vault.has(Vault.ACCOUNT)
                && android.os.SystemClock.elapsedRealtime() - checked >= 14 * 60_000
                && (m.libraryEnabled() || m.sources.stream().anyMatch(s -> s.type.equals("newznab"))))
            check(false);
    }
    void account(Box.Plan info) {
        reset();
        plan = info;
        checked = android.os.SystemClock.elapsedRealtime();
        if (info != null && info.pro())
            m.ui.postDelayed(renewal, 14 * 60_000);
    }
    void check(boolean direct) {
        if (checking || !m.vault.has(Vault.ACCOUNT))
            return;
        int gen = ++request;
        checking = true;
        if (direct)
            m.toast("TorBox-account controleren…");
        m.async(() -> {
            Box.Plan found = null;
            String message = "";
            try {
                found = m.accountBox().verify();
            } catch (Exception problem) {
                message = Net.message(problem);
            }
            String error = message;
            Box.Plan result = found;
            m.ui.post(() -> {
                if (gen != request || Main.live != m || !m.vault.has(Vault.ACCOUNT))
                    return;
                boolean prior = pro();
                account(result);
                failed = result == null;
                if (pro() != prior && (m.libraryEnabled() || !m.query.isEmpty()))
                    m.reload(true);
                if (direct) {
                    if (failed) {
                        m.confirm("TorBox-controle mislukt",
                                "DuoDeck kon je TorBox-account niet bereiken:\n\n" + error
                                        + "\n\nControleer je internetverbinding of koppel je sleutel opnieuw.",
                                "Opnieuw koppelen", () -> TorBoxSetup.open(m, null));
                    } else {
                        m.playSfx(SoundEngine.FAV_ON);
                        StringBuilder details = new StringBuilder();
                        details.append("Status:  Verbonden en gecontroleerd ✓\n");
                        if (!result.email.isEmpty())
                            details.append("Account:  ").append(result.email).append("\n");
                        details.append("Abonnement:  ").append(result.name()).append("\n");
                        details.append("Geldigheid:  ").append(result.expiryText()).append("\n");
                        details.append("Nieuwsgroepen (Usenet):  ")
                                .append(result.pro() ? "Actief (Pro)" : "Pro-abonnement nodig")
                                .append("\n");
                        details.append("Mijn bibliotheek:  ")
                                .append(m.libraryEnabled() ? "Zichtbaar in winkel" : "Verborgen");
                        m.confirm("TorBox-account gecontroleerd ✓", details.toString(),
                                "OK", m::account);
                    }
                    return;
                }
                if (m.current != null && m.current.isShowing() && "Integraties".equals(m.currentTitle))
                    menu();
            });
        });
    }
    int count(boolean news) {
        int n = 0;
        for (Source s : m.sources)
            if (s.type.equals(news ? "newznab" : "torznab") && m.enabled(s) && m.vault.has(s.id))
                n++;
        return n;
    }
    // Enter the same settings page from an empty search. Keep B bound to the selected game.
    void findSource() {
        menu();
        if (m.current == null || m.nav.page == null || !"Integraties".equals(m.currentTitle))
            return;
        m.nav.page.row = !m.vault.has(Vault.ACCOUNT) ? 0 : pro() && count(true) == 0 ? 3 : 2;
        m.nav.focus(m.current, m.nav.page);
    }
    void menu() {
        boolean linked = m.vault.has(Vault.ACCOUNT);
        if (linked && android.os.SystemClock.elapsedRealtime() - checked > 14 * 60_000)
            check(false);
        boolean news = pro();
        String account = status();
        List<String> options = Arrays.asList("TorBox   ·   " + account + "\n"
                        + (linked ? "Bekijk je abonnement en beheer je persoonlijke bibliotheek."
                                  : "Koppel één keer om te downloaden. Ook nodig voor nieuwsgroepen."),
                "ScreenScraper   ·   " + (m.vault.has(Scraper.key(3)) ? "Ingesteld" : "Optioneel")
                        + "\nNiet nodig voor BlueRoms · Extra hoezen en tekst voor eigen lijsten.",
                "Torrentzoekers   ·   " + (count(false) + BlueRoms.enabled(m))
                        + "\nBeheer BlueRoms, Torznab of Prowlarr.",
                "Nieuwsgroepen   ·   " + (news ? count(true) + " actief" : "Pro nodig") + "\n"
                        + (news ? "Zoek met Newznab. Je Pro-account verwerkt het NZB-overzicht."
                                : "Beschikbaar na controle van een actief TorBox Pro-abonnement."),
                "Automatisch zoeken   ·   " + (auto() ? "Aan" : "Uit")
                        + ("\nZoek bij openen van een titel in je ingestelde indexers en je ingeschakelde "
                                + "bibliotheek."),
                "Prowlarr koppelen\nVoeg meerdere actieve zoekbronnen toe met één HTTPS-adres en één "
                        + "sleutel.");
        m.page("Integraties", options, news ? Collections.emptySet() : Collections.singleton(3), i -> {
            if (i == 0)
                m.account();
            if (i == 1)
                Scraper.settings(m);
            if (i == 2 || i == 3)
                indexers(i == 3);
            if (i == 5)
                Prowlarr.link(m);
            if (i == 4) {
                m.prefs.edit().putBoolean("automaticSearch", !auto()).apply();
                menu();
            }
        }, this::menu);
    }
    boolean auto() {
        return m.prefs.getBoolean("automaticSearch", true);
    }
    void indexers(boolean news) {
        if (news && !pro()) {
            m.toast("Controleer je Pro-abonnement.");
            return;
        }
        String type = news ? "newznab" : "torznab";
        List<String> items = new ArrayList<>();
        List<Source> shown = new ArrayList<>();
        if (!news) {
            Source blue = m.blueSource();
            items.add(blue == null
                    ? "BlueRoms toevoegen\nOpenbare spelindex op 24 systemen."
                    : "BlueRoms   ·   " + (m.enabled(blue) ? "Actief" : "Uit")
                            + "\nOpenbare spelindex op 24 systemen.");
        }
        items.add((news ? "Newznab" : "Torznab")
                + " toevoegen\nGebruik de HTTPS-API van je indexer of Prowlarr.");
        items.add("Zo werkt het\nEen zoekbron zoekt. Spelbestanden komen uitsluitend van TorBox.");
        if (!news)
            items.add("Prowlarr koppelen\nImporteer je zoekbronnen in één keer.");
        for (Source s : m.sources)
            if (s.type.equals(type)) {
                shown.add(s);
                items.add(s.name + "   ·   "
                        + (!m.enabled(s)                    ? "Uit"
                                        : m.vault.has(s.id) ? "Actief"
                                                            : "Sleutel nodig")
                        + "\n" + s.url);
            }
        m.page(news ? "Nieuwsgroepen" : "Torrentzoekers", items, Collections.emptySet(), i -> {
            if (!news && i == 0) {
                Source blue = m.blueSource();
                if (blue == null)
                    BlueRoms.add(m);
                else
                    m.source(blue);
            } else if (!news && i == 3)
                Prowlarr.link(m);
            else if (i == (news ? 0 : 1))
                add(news);
            else if (i == (news ? 1 : 2))
                m.confirm(news ? "Nieuwsgroepen" : "Torrentzoekers",
                        "Gebruik een eigen, toegestane " + (news ? "Newznab-" : "Torznab-")
                                + ("bron. Voer de URL tot en met /api in, zonder sleutel. Je sleutel blijft "
                                        + "bij die bron.\n\n")
                                + ("DuoDeck zoekt op titel. Kies bij twijfel zelf de juiste uitgave. Na "
                                        + "Download gaat alleen ")
                                + (news ? "het NZB-overzicht" : "de magnet of het torrentoverzicht")
                                + " naar TorBox. Er is geen lokale verbinding met peers of nieuwsservers.",
                        "Sluiten", () -> {});
            else
                m.source(shown.get(i - (news ? 2 : 4)));
        }, () -> indexers(news));
    }
    void add(boolean news) {
        if (news && !pro())
            return;
        String name = news ? "Newznab" : "Torznab";
        m.input(name + " toevoegen", "", "https://zoek.example/api zonder sleutel", false,
                value -> configure(value, news));
    }
    void configure(String value, boolean news) throws Exception {
        require(!news || pro(), "Controleer je Pro-abonnement.");
        String name = news ? "Newznab" : "Torznab";
        String host = metadata(value, true).getHost();
        Source src = new Source(new JSONObject()
                        .put("name", name + " · " + host)
                        .put("type", name.toLowerCase(Locale.ROOT))
                        .put("url", value));
        for (Source existing : m.sources)
            if (existing.id.equals(src.id)) {
                if (m.vault.has(existing.id))
                    m.source(existing);
                else
                    key(existing, false);
                return;
            }
        require(m.sources.size() < 24, "Maak eerst ruimte bij Bronnen.");
        key(src, true);
    }
    void key(Source src, boolean fresh) throws Exception {
        boolean news = src.type.equals("newznab");
        String name = news ? "Newznab" : "Torznab";
        String host = metadata(src.url, true).getHost();
        m.input("Koppel " + name + " · " + host, "", "Eigen " + name + "-sleutel", true, key -> {
            require(key.length() >= 6 && key.length() <= 512, "Controleer je indexersleutel.");
            require(!news || pro(), "Controleer je abonnement opnieuw.");
            require(fresh ? m.sources.size() < 24 && m.sources.stream().noneMatch(s -> s.id.equals(src.id))
                          : m.sources.contains(src), "Je bronnen zijn gewijzigd. Open de bron opnieuw.");
            m.vault.put(src.id, key);
            if (fresh) {
                m.sources.add(src);
                m.prefs.edit().putBoolean("introDone", true).apply();
                m.saveSources();
            }
            m.reload(false);
            m.toast(m.enabled(src) ? name + " ingesteld. Zoek op een speltitel." : "Sleutel bewaard. Bron staat uit.");
        });
    }
}
