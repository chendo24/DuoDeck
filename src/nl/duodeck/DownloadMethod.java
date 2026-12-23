package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.SharedPreferences;
import java.util.*;

/**
 * Download delivery method selection and smart automatic routing.
 * Clean 3-option model: Automatic (default — fastest route), Direct Turbo HTTPS (no account needed),
 * or TorBox — globally in Settings or optionally per download.
 */
final class DownloadMethod {
    static final String AUTO = "auto";
    static final String DIRECT = "direct";
    static final String TORBOX = "torbox";

    static final List<String> ALL = Arrays.asList(AUTO, DIRECT, TORBOX);

    static String current(SharedPreferences prefs) {
        if (prefs == null)
            return AUTO;
        String v = prefs.getString("downloadMethod", AUTO);
        return ALL.contains(v) ? v : AUTO;
    }

    static void set(SharedPreferences prefs, String method) {
        if (prefs != null && ALL.contains(method))
            prefs.edit().putString("downloadMethod", method).apply();
    }

    static boolean askOnDownload(SharedPreferences prefs) {
        return prefs != null && prefs.getBoolean("askMethod", false);
    }

    static void setAskOnDownload(SharedPreferences prefs, boolean on) {
        if (prefs != null)
            prefs.edit().putBoolean("askMethod", on).apply();
    }

    static String label(String method) {
        if (DIRECT.equals(method)) return "Direct (Turbo HTTPS)";
        if (TORBOX.equals(method)) return "TorBox";
        return "Automatisch";
    }

    static String shortBadge(String method) {
        if (DIRECT.equals(method)) return "Direct Turbo";
        if (TORBOX.equals(method)) return "TorBox";
        return "Automatisch";
    }

    static String summary(String method) {
        if (DIRECT.equals(method))
            return "Geen account nodig · 4-stromen Turbo HTTPS + hervatten";
        if (TORBOX.equals(method))
            return "Via TorBox cloud-CDN (magnets, webdl & slots)";
        return "Snelste route: Direct Turbo HTTPS of gecachete TorBox";
    }

    /** True if the given Game represents a direct-HTTPS ROM source (not a magnet/torrent). */
    static boolean isDirectSource(Catalog.Game g) {
        if (g == null)
            return false;
        if (g.hexrom != null || g.consoleroms != null || g.retrostic != null || g.ps2chd != null)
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
        if (TORBOX.equals(method))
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

    /** Clean user-facing route label displayed on the game's Download button subtitle. */
    static String previewRoute(SharedPreferences prefs, Vault vault, Catalog.Game g) {
        if (g == null)
            return "";
        if (g.ref != null)
            return "Via TorBox · Mijn bibliotheek";
        String m = current(prefs);
        if (DIRECT.equals(m))
            return isDirectSource(g) ? "Direct Turbo · " + g.source : "Direct Turbo · zoekt spiegel";
        if (TORBOX.equals(m))
            return "Via TorBox · " + g.source;
        // AUTO
        if (isDirectSource(g))
            return "Direct Turbo · " + g.source;
        if (g.blue != null) {
            if (hasAnyCloud(vault))
                return "Auto (TorBox / Direct)";
            return "Auto · Directe spiegel";
        }
        return hasAnyCloud(vault) ? "Via TorBox · " + g.source : "Via " + g.source;
    }

    static String linkedSummary(Vault vault) {
        if (vault != null && vault.has(Vault.ACCOUNT))
            return "TorBox gekoppeld";
        return "Niet gekoppeld · Direct Turbo werkt direct";
    }
}
