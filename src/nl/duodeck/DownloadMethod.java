package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.SharedPreferences;
import java.util.*;

/**
 * Download delivery settings and smart automatic routing.
 * Direct Turbo HTTPS always runs first; TorBox acts as an optional automatic reserve
 * (AUTO = reserve on, DIRECT = Direct Turbo only). Legacy "torbox" values migrate to AUTO.
 */
final class DownloadMethod {
    static final String AUTO = "auto";
    static final String DIRECT = "direct";
    /** Legacy constant kept for addon/queue entries and migration of old saved prefs. */
    static final String TORBOX = "torbox";

    static final List<String> ALL = Arrays.asList(AUTO, DIRECT);

    static String current(SharedPreferences prefs) {
        if (prefs == null)
            return AUTO;
        String v = prefs.getString("downloadMethod", AUTO);
        return DIRECT.equals(v) ? DIRECT : AUTO;
    }

    static void set(SharedPreferences prefs, String method) {
        if (prefs == null)
            return;
        if (DIRECT.equals(method))
            prefs.edit().putString("downloadMethod", DIRECT).apply();
        else if (AUTO.equals(method) || TORBOX.equals(method))
            prefs.edit().putString("downloadMethod", AUTO).apply();
    }

    static boolean torboxReserve(SharedPreferences prefs) {
        return !DIRECT.equals(current(prefs));
    }

    static void setTorboxReserve(SharedPreferences prefs, boolean on) {
        set(prefs, on ? AUTO : DIRECT);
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
            return "Alleen Direct Turbo HTTPS · 4-stromen + hervatten (geen TorBox)";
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

    static String linkedSummary(Vault vault) {
        if (vault != null && vault.has(Vault.ACCOUNT))
            return "TorBox gekoppeld";
        return "Niet gekoppeld · Direct Turbo werkt direct";
    }
}
