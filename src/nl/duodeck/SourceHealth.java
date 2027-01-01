package nl.duodeck;

import android.content.SharedPreferences;
import java.util.*;

/** Delivery results, separate from metadata reachability and HostSpeed's
 * routing hints. Only built-in IDs or the common TorBox route, never URLs,
 * titles, account names, search terms, paths or individual timestamps. */
final class SourceHealth {
    static final String PREFIX = "deliveryStats.";
    static final String TITLE = "Downloadkwaliteit";
    static final String EXPLAIN = "Op dit toestel · alleen afgeronde downloads en bronfouten";

    static final String METHOD = "Snelheid komt uit recente overdrachten. Pauzes, annuleringen en opslagfouten tellen niet mee.";

    private SourceHealth() {}

    static String id(String source, String method) {
        if (method != null && method.startsWith("TorBox"))
            return "torbox";
        for (RomSources.Spec spec : RomSources.SPECS)
            if (spec.name.equalsIgnoreCase(source) || spec.type.equalsIgnoreCase(source))
                return spec.type;
        return "";
    }

    static boolean providerFailure(Throwable error) {
        return BackgroundRunner.isProbeHostFault(error) || BackgroundRunner.isNotFound404(error);
    }

    static synchronized void record(SharedPreferences prefs, String source, String method,
            boolean success, long bytes, long elapsed) {
        String key = id(source, method);
        if (key.isEmpty()) return;
        String root = PREFIX + key + ".";
        try {
            SharedPreferences.Editor edit = prefs.edit();
            String counter = root + (success ? "ok" : "failed");
            edit.putInt(counter, Math.min(1_000_000, prefs.getInt(counter, 0) + 1));
            if (success && bytes >= 256L * 1024 && elapsed >= 250 && bytes < Long.MAX_VALUE / 1000) {
                long rate = (bytes * 1000L) / elapsed;
                long prev = prefs.getLong(root + "rate", 0);
                if (rate > 0 && rate < 10_000_000_000L)
                    edit.putLong(root + "rate", prev > 0 ? (prev * 3 + rate) / 4 : rate);
            }
            edit.apply();
        } catch (RuntimeException ignored) {
            // Diagnostics must never turn a saved game into a failed order.
        }
    }

    static String line(SharedPreferences prefs, String key) {
        String root = PREFIX + key + ".";
        int done = prefs.getInt(root + "ok", 0);
        int failed = prefs.getInt(root + "failed", 0);
        long bps = prefs.getLong(root + "rate", 0);
        if (done == 0 && failed == 0)
            return T.ui("Nog geen metingen");
        return "✓ " + done + "   ·   " + T.ui("Bronfouten") + " " + failed
                + (bps > 0 ? "   ·   ~" + Transfer.Task.formatSpeed(bps) : "");
    }

    static synchronized void clear(SharedPreferences prefs) {
        SharedPreferences.Editor edit = prefs.edit();
        for (String key : prefs.getAll().keySet())
            if (key.startsWith(PREFIX)) edit.remove(key);
        edit.apply();
    }

    static void open(Main m) {
        List<String> rows = new ArrayList<>();
        rows.add("TorBox\n" + line(m.prefs, "torbox"));
        for (RomSources.Spec spec : RomSources.SPECS)
            if (!spec.type.equals(BlueRoms.TYPE))
                rows.add(spec.name + "\n" + line(m.prefs, spec.type));
        rows.add("Metingen wissen\n" + EXPLAIN);
        m.page(TITLE, rows, Collections.emptySet(), n -> {
            if (n == rows.size() - 1)
                m.confirm("Metingen wissen", "Alleen de lokale downloadmetingen worden gewist.", "Wissen", () -> {
                    clear(m.prefs);
                    open(m);
                });
            else
                m.confirm(rows.get(n).split("\n")[0], rows.get(n).split("\n")[1] + "\n\n"
                        + T.ui(METHOD),
                        "Sluiten", () -> open(m));
        }, () -> open(m));
    }
}
