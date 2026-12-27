package nl.duodeck;

import android.app.AlertDialog;
import android.os.SystemClock;
import java.io.InterruptedIOException;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLException;

import static nl.duodeck.Catalog.*;
import static nl.duodeck.RomSources.*;

/**
 * An explicit, read-only catalogue check. One visible system per enabled provider.
 * No accounts, previous search, resolver, ROM, image or personal library are involved.
 * UI state stays on the main thread. Each running request owns a separate cancellation scope.
 */
final class SourceCheck {
    static final String TITLE = "Broncontrole";
    static final String HINT = "Test één systeem per bron, zonder spelbestanden.";
    static final String RESERVE = "Alleen na koppeling. BlueRoms gebruikt altijd TorBox.";
    static final int TIMEOUT = 20000, TOTAL = 48000, PARALLEL = 2;
    static final int OK = 1, IDLE = 0, SKIP = 2, ISSUE = -1;
    private static final List<String> PREFERRED = Arrays.asList("GBA", "NES", "MAME", "PS2", "SNES", "DS", "GB");
    private final Main m;
    private final List<Row> rows = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private final Runnable deadline = this::expired;
    private final Runnable refresh = this::render;
    AlertDialog dialog;
    private int running;
    private boolean closed;

    static final class Result {
        final int state;
        final String text, hint;
        final long at;
        Result(int state, String text, String hint) {
            this.state = state;
            this.text = text;
            this.hint = hint;
            at = SystemClock.elapsedRealtime();
        }
        int waitMs(long now) {
            int delay = state == OK ? 30000 : text.equals("Geen netwerk") ? 0 : 4000;
            return (int) Math.max(0, delay - Math.max(0, now - at));
        }
        static Result problem(String text, String hint) {
            return new Result(ISSUE, text, hint);
        }
        static Result offline() {
            return problem("Geen netwerk", "Maak verbinding en probeer opnieuw. Je bewaarde lijst blijft beschikbaar.");
        }
        static Result slow() {
            return problem("Te traag", "De wachttijd is verstreken. Probeer deze bron later nog eens.");
        }
        static Result unsupported() {
            return new Result(SKIP, "Geen passend systeem", "Deze bron heeft geen lijst voor je zichtbare systemen. Controleer je ROM-map en systeemkeuze.");
        }
        static Result from(Exception e) {
            // Do not display exception messages, external HTML, parameters, paths or account data.
            String msg = e instanceof Net.Problem ? String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT) : "";
            if (e instanceof SSLException)
                return problem("Verbinding geweigerd", "De beveiligde verbinding kon niet worden gecontroleerd.");
            if (e instanceof InterruptedIOException)
                return slow();
            if (e instanceof UnknownHostException || e instanceof ConnectException || e instanceof NoRouteToHostException)
                return problem("Geen verbinding", "De server is onbereikbaar. Controleer je netwerk of probeer het later.");
            if (msg.contains("controlepagina") || msg.contains("browsercontrole") || msg.contains("403"))
                return problem("Toegang beperkt", "De bron vraagt een browsercontrole of weigert de aanvraag. Andere bronnen blijven werken.");
            if (msg.contains("429") || msg.contains("503") || msg.contains("wacht"))
                return problem("Bron is druk", "Deze server vraagt om een pauze. DuoShop respecteert de wachttijd.");
            if (msg.contains("onleesbaar") || msg.contains("onverwacht") || msg.contains("ongeldig"))
                return problem("Onleesbare lijst", "Het antwoord komt niet overeen met de verwachte spellenlijst.");
            return problem("Lijst niet geladen", "De aanvraag is mislukt. Je kunt deze bron later apart testen.");
        }
    }

    private static final class Row {
        final Source source;
        final String system, badge;
        AtomicBoolean request;
        Runnable timeout;
        Result result;
        Row(Source s, String system) {
            source = s;
            this.system = system;
            badge = "badge:" + RomSources.badge(s.type);
            if (system.isEmpty())
                result = Result.unsupported();
        }
    }

    static String target(String type, String system, List<String> visible) {
        if (system != null && !system.isEmpty() && visible.contains(system) && supported(type, system))
            return system;
        for (String code : PREFERRED)
            if (visible.contains(code) && supported(type, code))
                return code;
        for (String code : visible)
            if (supported(type, code))
                return code;
        return "";
    }

    static Result read(Net net, String type, String system) throws Exception {
        return read(net, type, system, null);
    }

    private static Result read(Net net, String type, String system, java.util.concurrent.ExecutorService pool)
            throws Exception {
        if (system.isEmpty() || !supported(type, system))
            return Result.unsupported();
        long start = SystemClock.elapsedRealtime();
        SourcePage page = SourcePage.read(new Net(net.transport, true), type, "",
                Collections.singletonList(system), SourcePage.FIRST, IA.equals(type) ? pool : null);
        Set<String> titles = new HashSet<>();
        for (Game g : page.games)
            if (system.equals(g.system) && !g.title.trim().isEmpty())
                titles.add(g.key());
        if (titles.isEmpty())
            return Result.problem("Geen titels", "Geen bruikbare titels op de eerste pagina voor " + Systems.label(system) + ".");
        long delta = Math.max(0, SystemClock.elapsedRealtime() - start);
        String time = delta < 100 ? String.format(T.locale(), "< %.1f s", .1) : String.format(T.locale(), "%.1f s", delta / 1000.0);
        if (page.totalTitles >= 0) {
            String n = String.format(T.locale(), "%,d", page.totalTitles);
            String count = n + (page.totalTitles == 1 ? " titel" : " titels");
            int total = page.loadedParts + page.failedParts;
            String parts = total == 1 ? "1 lijst" : page.loadedParts + " van " + total + " lijsten";
            return new Result(page.failedParts == 0 ? OK : ISSUE, count + " · "
                    + (page.failedParts == 0 ? total == 1 ? "1 lijst" : total + " lijsten" : "deels"),
                    Systems.label(system) + " · " + parts + " gelezen in " + time + ". Uitgaven van hetzelfde spel tellen één keer."
                    + (page.failedParts == 0 ? " Bestanden zijn niet getest." : " Tik om opnieuw te testen."));
        }
        return new Result(OK, titles.size() + (titles.size() == 1 ? " titel" : " titels") + " op p. 1 · " + time,
                "De eerste pagina voor " + Systems.label(system) + " is leesbaar. De test controleert geen spelbestanden.");
    }

    /** Read-only memory of this visit. A result always belongs to one source and the actual tested system. */
    static String summary(Main m) {
        if (m.recentChecks.isEmpty())
            return "";
        long now = SystemClock.elapsedRealtime();
        int tested = 0, ok = 0;
        List<String> visible = m.visiblePlatforms();
        for (Source s : m.sources) {
            if (!isBuiltin(s.type) || !m.enabled(s))
                continue;
            String system = target(s.type, m.blueScope(), visible);
            if (system.isEmpty())
                continue;
            Result r = m.recentChecks.get(s.id + system);
            if (r == null || now - r.at > 5 * 60 * 1000)
                return "";
            tested++;
            if (r.state == OK)
                ok++;
        }
        return tested == 0 ? "" : "Laatste test · " + ok + " van " + tested + " leesbaar";
    }

    private SourceCheck(Main m) {
        this.m = m;
        labels.add("");
        List<String> visible = m.visiblePlatforms();
        String scope = m.blueScope();
        boolean connected = online();
        long now = SystemClock.elapsedRealtime();
        for (Source s : m.sources) {
            if (!isBuiltin(s.type) || !m.enabled(s))
                continue;
            Row row = new Row(s, target(s.type, scope, visible));
            Result previous = m.recentChecks.get(s.id + row.system);
            if (connected && row.result == null && previous != null && previous.waitMs(now) > 0)
                row.result = previous;
            rows.add(row);
            labels.add("");
        }
    }

    static void open(Main m) {
        if (m.activeRomSourceCount() == 0) {
            m.toast("Zet eerst een bron aan.");
            m.sourcesSettings();
            return;
        }
        if (m.check != null)
            m.check.close();
        SourceCheck check = new SourceCheck(m);
        m.check = check;
        check.fill();
        check.dialog = m.choices(TITLE, null, check.labels, Collections.emptySet(), check::retry,
                () -> open(m));
        check.pump();
    }

    private void fill() {
        int ok = 0, issue = 0, skipped = 0, offline = 0;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            Result r = row.result;
            if (r != null) {
                if (r.text.equals("Geen netwerk"))
                    offline++;
                if (r.state == OK)
                    ok++;
                else if (r.state == ISSUE)
                    issue++;
                else
                    skipped++;
            }
            String text = r != null ? r.text : row.request != null ? "Lijst laden…" : "In de wachtrij";
            labels.set(i + 1, row.source.name + "\n" + (row.system.isEmpty() ? "" : row.system + " · ") + text);
        }
        int total = rows.size() - skipped, done = ok + issue;
        String head = done < total ? "Testen   ·   " + done + " van " + total
                : total == 0 ? "Geen passende bron" : ok + " van " + total + " bereikbaar";
        String sub = done < total ? "Terug om te stoppen" : total == 0 ? "Controleer je zichtbare systemen"
                : issue > 0 ? "Kies een bron om opnieuw te testen" : "Alle lijsten opnieuw testen";
        if (skipped > 0 && total > 0)
            sub = skipped + " overgeslagen · geen passend systeem";
        if (total > 0 && offline == total) {
            head = "Geen netwerk";
            sub = "Test opnieuw zodra je online bent";
        }
        labels.set(0, head + "\n" + sub);
    }

    private boolean active() {
        return !closed && Main.live == m && m.check == this && dialog != null && dialog == m.current && dialog.isShowing();
    }

    private void render() {
        if (active()) {
            fill();
            m.herlees();
        }
    }

    int size() {
        return rows.size();
    }

    String badge(int i) {
        return rows.get(i - 1).badge;
    }

    String heading() {
        int ok = 0, failed = 0;
        for (Row row : rows) {
            if (row.result == null)
                return "Bronnen testen";
            if (row.result.state == OK)
                ok++;
            else if (row.result.state == ISSUE)
                failed++;
        }
        if (failed > 0)
            return labels.get(0).startsWith("Geen netwerk") ? "Offline" : "Controleer je bronnen";
        if (ok == 0)
            return "Geen passende lijst";
        return ok == rows.size() ? "Alles bereikbaar" : "Controle klaar";
    }

    int state(int i) {
        if (closed || i < 1 || i > rows.size())
            return IDLE;
        Result r = rows.get(i - 1).result;
        return r == null ? IDLE : r.state;
    }

    String hint(int i) {
        if (labels.get(0).startsWith("Geen netwerk") && i < 1)
            return "Maak verbinding en kies de bovenste rij om alle lijsten opnieuw te testen.";
        if (i < 1 || i > rows.size()) {
            if (running > 0)
                return "Eén systeem per bron. Kies Terug om te stoppen.";
            if (rows.stream().allMatch(row -> row.result != null && row.result.state == SKIP))
                return "Kies bij Systemen een console die past bij je bronnen.";
            if (rows.stream().anyMatch(row -> row.result != null && row.result.state == ISSUE))
                return "Kies een bron met een uitroepteken om die opnieuw te testen.";
            return "Kies een bron om de lijst opnieuw te testen. Er worden geen spelbestanden opgehaald.";
        }
        Row row = rows.get(i - 1);
        if (row.result == null && IA.equals(row.source.type))
            return "Alle gekoppelde lijsten voor " + Systems.label(row.system) + ". Verschillende uitgaven tellen één keer.";
        if (row.result == null)
            return "Eerste pagina van " + Systems.label(row.system) + ". Andere bronnen worden onafhankelijk getest.";
        return row.result.hint;
    }

    private boolean online() {
        return m.net.transport != Net.HTTPS || m.network.online();
    }

    private void retry(int index) {
        if (!active())
            return;
        long now = SystemClock.elapsedRealtime();
        boolean run = false;
        int delay = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (index != 0 && index != i + 1)
                continue;
            Row row = rows.get(i);
            Result r = row.result;
            if (r == null || r.state == SKIP)
                continue;
            int wait = r.waitMs(now);
            if (wait > 0) {
                delay = Math.max(delay, wait);
                continue;
            }
            run = true;
            row.result = null;
        }
        if (run)
            pump();
        else if (delay > 0)
            m.toast("Opnieuw testen kan over " + ((delay + 999) / 1000) + " s.");
        else if (index == 0 && running > 0 || index > 0 && rows.get(index - 1).result == null)
            m.toast("De controle loopt al.");
        else
            m.toast("Geen passend systeem zichtbaar.");
    }

    private void pump() {
        if (!active())
            return;
        boolean online = online();
        if (running == 0)
            m.ui.postDelayed(deadline, TOTAL);
        for (Row row : rows) {
            if (running == PARALLEL)
                break;
            if (row.result != null || row.request != null)
                continue;
            if (!m.enabled(row.source) || !m.platformVisible(row.system)) {
                row.result = Result.unsupported();
                continue;
            }
            if (!online) {
                row.result = Result.offline();
                continue;
            }
            // Archive may need two readers for one console. Keep the overall budget at two.
            boolean archive = IA.equals(row.source.type);
            if (archive && running > 0)
                break;
            running++;
            AtomicBoolean flag = new AtomicBoolean();
            row.request = flag;
            Net net = m.net;
            row.timeout = () -> {
                if (active() && row.request == flag) {
                    Net.cancelActive(flag);
                    finish(row, flag, Result.slow());
                }
            };
            m.ui.postDelayed(row.timeout, archive ? 34000 : TIMEOUT);
            m.shelfTask(flag, () -> {
                Result value;
                try {
                    value = read(net, row.source.type, row.system, m.subPool);
                } catch (Exception e) {
                    value = Result.from(e);
                }
                Result result = value;
                if (!flag.get())
                    m.ui.post(() -> finish(row, flag, result));
            });
            if (archive)
                break;
        }
        if (running == 0) {
            m.ui.removeCallbacks(deadline);
            completed();
        }
        m.ui.removeCallbacks(refresh);
        if (running == 0)
            render();
        else
            m.ui.postDelayed(refresh, 60);
    }

    private void completed() {
        for (Row row : rows)
            if (row.result != null && row.result.state != SKIP)
                m.recentChecks.put(row.source.id + row.system, row.result);
    }

    private void finish(Row row, AtomicBoolean flag, Result result) {
        if (!active() || row.request != flag)
            return;
        m.ui.removeCallbacks(row.timeout);
        row.request = null;
        row.result = result;
        running--;
        pump();
    }

    private void stop() {
        m.ui.removeCallbacks(deadline);
        m.ui.removeCallbacks(refresh);
        for (Row row : rows) {
            if (row.request != null) {
                m.ui.removeCallbacks(row.timeout);
                Net.cancelActive(row.request);
                row.request = null;
            }
        }
        running = 0;
    }

    private void expired() {
        if (!active())
            return;
        stop();
        for (Row row : rows)
            if (row.result == null)
                row.result = Result.slow();
        completed();
        render();
    }

    void close() {
        closed = true;
        stop();
        if (m.check == this)
            m.check = null;
    }
}
