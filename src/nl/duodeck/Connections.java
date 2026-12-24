package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import java.util.*;
import org.json.JSONObject;

/** Service settings are confined here. No credential, query key or private URL enters a Game. */
final class Connections {
    final Main m;
    volatile Box.Plan plan;
    volatile Box.Slots slots;
    volatile long checked;
    boolean checking, failed, showResultOnFinish;
    LoadingOverlay.Handle pendingLoader;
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
        slots = null;
        failed = checking = showResultOnFinish = false;
        if (pendingLoader != null) {
            pendingLoader.dismiss();
            pendingLoader = null;
        }
    }
    final Runnable renewal = this::refreshIfNeeded;
    void refreshIfNeeded() {
        if (Main.live == m && m.active && !checking && m.vault.has(Vault.ACCOUNT)
                && (failed || android.os.SystemClock.elapsedRealtime() - checked >= 14 * 60_000)
                && (failed || (plan != null && plan.pro()) || m.libraryEnabled()
                        || m.sources.stream().anyMatch(s -> s.type.equals("newznab"))))
            check(false);
    }
    void account(Box.Plan info) {
        reset();
        plan = info;
        checked = info != null ? android.os.SystemClock.elapsedRealtime() : 0L;
        if (info != null && info.pro())
            m.ui.postDelayed(renewal, 14 * 60_000);
    }
    void check(boolean direct) {
        if (!m.vault.has(Vault.ACCOUNT))
            return;
        if (checking) {
            if (direct) {
                showResultOnFinish = true;
                if (pendingLoader == null)
                    pendingLoader = LoadingOverlay.show(m, "TorBox-account controleren…",
                            "Verbinding, abonnement en geldigheid worden opgehaald");
            }
            return;
        }
        int gen = ++request;
        final Nav.Page backPage = direct ? m.nav.parent() : null;
        checking = true;
        showResultOnFinish = direct;
        pendingLoader = direct
                ? LoadingOverlay.show(m, "TorBox-account controleren…",
                        "Verbinding, abonnement en geldigheid worden opgehaald")
                : null;
        m.async(() -> {
            Box.Plan found = null;
            Box.Slots foundSlots = null;
            String message = "";
            try {
                Box b = m.accountBox();
                found = b.verify();
                try {
                    foundSlots = b.slots(found);
                } catch (Exception ignored) {
                }
            } catch (Exception problem) {
                message = Net.message(problem);
            }
            String error = message;
            Box.Plan result = found;
            Box.Slots slotResult = foundSlots;
            m.ui.post(() -> {
                if (gen != request)
                    return;
                boolean notifyUser = showResultOnFinish;
                LoadingOverlay.Handle loader = pendingLoader;
                pendingLoader = null;
                showResultOnFinish = false;
                checking = false;
                if (loader != null)
                    loader.dismiss();
                if (Main.live != m || m.isFinishing() || m.isDestroyed())
                    return;
                if (!m.vault.has(Vault.ACCOUNT)) {
                    account(null);
                    slots = null;
                    failed = false;
                    if (notifyUser) {
                        Nav.Page prev = m.nav.through;
                        m.nav.through = backPage;
                        try {
                            m.confirm("TorBox opnieuw koppelen",
                                    "Je opgeslagen TorBox-sleutel kon niet meer worden gelezen. Koppel je account opnieuw.",
                                    "Opnieuw koppelen", () -> TorBoxSetup.open(m, null));
                        } finally {
                            m.nav.through = prev;
                        }
                    }
                    return;
                }
                boolean prior = pro();
                account(result);
                slots = slotResult;
                failed = result == null;
                if (pro() != prior && (m.libraryEnabled() || !m.query.isEmpty()))
                    m.reload(true);
                if (notifyUser) {
                    Nav.Page prev = m.nav.through;
                    m.nav.through = backPage;
                    try {
                        if (failed) {
                            m.confirm("TorBox-controle mislukt",
                                    "DuoShop kon je TorBox-account niet bereiken:\n\n" + error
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
                            if (slotResult != null)
                                details.append("Downloadslots:  ").append(slotResult.free())
                                        .append(" van ").append(slotResult.total).append(" vrij\n");
                            details.append("Mijn bibliotheek:  ")
                                    .append(m.libraryEnabled() ? "Zichtbaar in winkel" : "Verborgen");
                            m.confirm("TorBox-account gecontroleerd ✓", details.toString(),
                                    "Sluiten", m::account);
                        }
                    } finally {
                        m.nav.through = prev;
                    }
                    return;
                }
                if (m.current != null && m.current.isShowing() && m.currentTitle.startsWith("TorBox"))
                    m.account();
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
    void findSource() {
        m.account();
    }
    void menu() {
        m.account();
    }
    boolean auto() {
        return m.prefs.getBoolean("automaticSearch", true);
    }
    void add(boolean news) {
        m.account();
    }
    void key(Source src, boolean fresh) throws Exception {
        m.account();
    }
}
