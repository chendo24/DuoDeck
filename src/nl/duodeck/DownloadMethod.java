package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.SharedPreferences;
import java.util.*;

/**
 * Download delivery settings and smart automatic routing.
 * Default order Direct Turbo then TorBox. "torbox_only" denies all direct ROM traffic
 * (AUTO = reserve on, DIRECT = Direct Turbo only). An explicit legacy TorBox preference remains TorBox only.
 */
final class DownloadMethod {
    static final String AUTO = "auto";
    static final String DIRECT = "direct";
    /** Legacy constant kept for addon/queue entries and migration of old saved prefs. */
    static final String TORBOX = "torbox";

    static final String STRICT = "torbox_only";
    static final String BLOCKED = "Alleen via TorBox · geen geschikte bron voor dit bestand";
    static final String BUSY = "Pauzeer eerst de actieve download.";
    static final List<String> ALL = Arrays.asList(AUTO, DIRECT, STRICT);

    static String current(SharedPreferences prefs) {
        if (prefs == null)
            return AUTO;
        // The default applies only to a missing preference. A legacy TorBox
        // selection or a corrupt saved value must never enable direct transfers.
        try {
            String v = prefs.getString("downloadMethod", AUTO);
            return AUTO.equals(v) || DIRECT.equals(v) ? v : STRICT;
        } catch (ClassCastException invalidPreference) {
            return STRICT;
        }
    }

    static boolean strict(SharedPreferences prefs) {
        return STRICT.equals(current(prefs));
    }

    // A resumed order keeps its own restriction even after the global preference
    // changes. In particular older queues persisted the literal "torbox".
    static boolean cloudOnly(DownloadQueue.Entry order) {
        return !AUTO.equals(order.method) && !DIRECT.equals(order.method);
    }

    static boolean strict(SharedPreferences prefs, DownloadQueue.Entry order) {
        return cloudOnly(order) || strict(prefs);
    }

    static boolean permitted(SharedPreferences prefs, DownloadQueue.Entry order) {
        if (!ALL.contains(order.method) && !TORBOX.equals(order.method)) return false;
        return !strict(prefs, order) || viaTorBox(order);
    }

    private static boolean cloudWeb(String link) {
        if (link == null || !link.startsWith("https://")) return false;
        try {
            // Same local validation as Box.submit. No probes or bytes from the origin.
            return !DirectDownloader.isAllowedDirectHost(https(link).getHost()) && !Box.magnet(link);
        } catch (Exception invalid) {
            return false;
        }
    }

    static boolean viaTorBox(Catalog.Game g) {
        return g != null && (g.ref != null || g.indexer != null || g.blue != null
                || g.link != null && g.link.startsWith("magnet:")
                || !isDirectSource(g) && cloudWeb(g.link));
    }

    static boolean viaTorBox(DownloadQueue.Entry e) {
        return "torbox_ref".equals(e.kind) && e.refId > 0 || "indexer".equals(e.kind)
                || "blueroms".equals(e.kind) || "magnet".equals(e.kind) && e.link.startsWith("magnet:")
                || "direct".equals(e.kind) && cloudWeb(e.link);
    }

    static boolean routeBusy() {
        return BackgroundRunner.active != null || BackgroundRunner.prefetchBusy()
                || Transfer.current != null;
    }

    static String forOrder(SharedPreferences prefs, String configured) {
        return strict(prefs) ? STRICT : configured;
    }

    static void set(SharedPreferences prefs, String method) {
        if (prefs == null)
            return;
        if (TORBOX.equals(method)) method = STRICT;
        if (ALL.contains(method))
            prefs.edit().putString("downloadMethod", method).apply();
    }

    static boolean torboxReserve(SharedPreferences prefs) {
        return AUTO.equals(current(prefs));
    }

    static void setTorboxReserve(SharedPreferences prefs, boolean on) {
        set(prefs, on ? AUTO : DIRECT);
    }

    static String label(String method) {
        if (STRICT.equals(method)) return "Alleen via TorBox";
        if (DIRECT.equals(method)) return "Direct (Turbo HTTPS)";
        if (TORBOX.equals(method)) return "TorBox";
        return "Automatisch";
    }

    static String shortBadge(String method) {
        if (DIRECT.equals(method)) return "Direct Turbo";
        if (TORBOX.equals(method) || STRICT.equals(method)) return "TorBox";
        return "Automatisch";
    }

    static String summary(String method) {
        if (STRICT.equals(method))
            return "Geen directe downloads, ook niet bij fouten";
        if (DIRECT.equals(method))
            return "Geen automatische reserve";
        if (TORBOX.equals(method))
            return "Via TorBox cloud-CDN (reserve)";
        return "Direct Turbo HTTPS altijd eerst · TorBox als reserve";
    }

    /** True if the given Game represents a direct-HTTPS ROM source (not a magnet/torrent). */
    static boolean isDirectSource(Catalog.Game g) {
        if (g == null)
            return false;
        if (RomSources.isDirect(g))
            return true;
        if (g.link != null && g.link.startsWith("https://")) {
            try {
                return DirectDownloader.isAllowedDirectHost(https(g.link).getHost());
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /** True if TorBox is linked in Vault. */
    static boolean hasAnyCloud(Vault vault) {
        return vault != null && vault.has(Vault.ACCOUNT);
    }

    /** Returns TORBOX when linked, or empty string if no TorBox account is saved. */
    static String preferredCloud(SharedPreferences prefs, Vault vault) {
        return hasAnyCloud(vault) ? TORBOX : "";
    }

    /** True if a specific method requires linking TorBox before starting. */
    static boolean needsAccount(String method, Catalog.Game g, Vault vault) {
        if (vault == null)
            return false;
        if (DIRECT.equals(method))
            return false;
        if (TORBOX.equals(method) || STRICT.equals(method))
            return !vault.has(Vault.ACCOUNT);
        // AUTO mode: direct sources NEVER need an account!
        if (isDirectSource(g))
            return false;
        // BlueRoms in AUTO mode can auto-find a direct mirror when TorBox is not linked!
        if (g != null && g.blue != null)
            return false;
        // Personal TorBox library or generic non-direct link needs TorBox
        return !vault.has(Vault.ACCOUNT);
    }

    static String linkedSummary(Main m) {
        Vault vault = m.vault;
        if (vault != null && vault.has(Vault.ACCOUNT))
            return "TorBox gekoppeld";
        return strict(m.prefs) ? "Niet gekoppeld · TorBox vereist" : "Niet gekoppeld · Direct Turbo werkt direct";
    }
}
