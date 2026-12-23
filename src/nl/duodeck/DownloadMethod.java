package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/**
 * Download delivery method selection and smart automatic routing.
 * Users can pick between Automatic (fastest seamless route), Direct Turbo HTTPS (no account needed),
 * TorBox, Real-Debrid, or AllDebrid — globally in Settings or optionally per download.
 */
final class DownloadMethod {
    static final String AUTO = "auto";
    static final String DIRECT = "direct";
    static final String TORBOX = "torbox";
    static final String REAL_DEBRID = "realdebrid";
    static final String ALL_DEBRID = "alldebrid";

    static final List<String> ALL = Arrays.asList(AUTO, DIRECT, TORBOX, REAL_DEBRID, ALL_DEBRID);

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
        if (REAL_DEBRID.equals(method)) return "Real-Debrid";
        if (ALL_DEBRID.equals(method)) return "AllDebrid";
        return "Automatisch";
    }

    static String shortBadge(String method) {
        if (DIRECT.equals(method)) return "Direct Turbo";
        if (TORBOX.equals(method)) return "TorBox";
        if (REAL_DEBRID.equals(method)) return "Real-Debrid";
        if (ALL_DEBRID.equals(method)) return "AllDebrid";
        return "Automatisch";
    }

    static String summary(String method) {
        if (DIRECT.equals(method))
            return "Geen account nodig · 4-stromen Turbo HTTPS + hervatten";
        if (TORBOX.equals(method))
            return "Via TorBox cloud-CDN (magnets, webdl & slots)";
        if (REAL_DEBRID.equals(method))
            return "Via Real-Debrid cloud (grootste torrent-cache)";
        if (ALL_DEBRID.equals(method))
            return "Via AllDebrid cloud (snelle alternatieve cache)";
        return "Snelste route: Direct Turbo HTTPS of gecachete cloud";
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

    /** True if the user has linked at least one cloud debrid service (TorBox, Real-Debrid or AllDebrid). */
    static boolean hasAnyCloud(Vault vault) {
        return vault != null && (vault.has(Vault.ACCOUNT) || vault.has(Vault.REAL_DEBRID)
                || vault.has(Vault.ALL_DEBRID));
    }

    /** Returns the first linked cloud method according to user preference, or empty string if none. */
    static String preferredCloud(SharedPreferences prefs, Vault vault) {
        if (vault == null)
            return "";
        String cur = current(prefs);
        if (TORBOX.equals(cur) && vault.has(Vault.ACCOUNT)) return TORBOX;
        if (REAL_DEBRID.equals(cur) && vault.has(Vault.REAL_DEBRID)) return REAL_DEBRID;
        if (ALL_DEBRID.equals(cur) && vault.has(Vault.ALL_DEBRID)) return ALL_DEBRID;
        if (vault.has(Vault.ACCOUNT)) return TORBOX;
        if (vault.has(Vault.REAL_DEBRID)) return REAL_DEBRID;
        if (vault.has(Vault.ALL_DEBRID)) return ALL_DEBRID;
        return "";
    }

    /** True if a specific method requires linking an account that is not yet saved in Vault. */
    static boolean needsAccount(String method, Catalog.Game g, Vault vault) {
        if (vault == null)
            return false;
        if (DIRECT.equals(method))
            return false;
        if (TORBOX.equals(method))
            return !vault.has(Vault.ACCOUNT);
        if (REAL_DEBRID.equals(method))
            return !vault.has(Vault.REAL_DEBRID);
        if (ALL_DEBRID.equals(method))
            return !vault.has(Vault.ALL_DEBRID);
        // AUTO mode: direct sources NEVER need an account!
        if (isDirectSource(g))
            return false;
        // BlueRoms in AUTO mode can auto-find a direct mirror when no cloud account is linked!
        if (g != null && g.blue != null)
            return false;
        // Personal TorBox library or generic non-direct link needs a cloud account
        return !hasAnyCloud(vault);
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
        if (REAL_DEBRID.equals(m))
            return "Via Real-Debrid · " + g.source;
        if (ALL_DEBRID.equals(m))
            return "Via AllDebrid · " + g.source;
        // AUTO
        if (isDirectSource(g))
            return "Direct Turbo · " + g.source;
        String cloud = preferredCloud(prefs, vault);
        if (g.blue != null) {
            if (!cloud.isEmpty())
                return "Auto (" + shortBadge(cloud) + " / Direct)";
            return "Auto · Directe spiegel";
        }
        return cloud.isEmpty() ? "Via " + g.source : "Via " + shortBadge(cloud) + " · " + g.source;
    }

    static String linkedSummary(Vault vault) {
        if (vault == null)
            return "Geen cloud gekoppeld";
        List<String> on = new ArrayList<>();
        if (vault.has(Vault.ACCOUNT)) on.add("TorBox");
        if (vault.has(Vault.REAL_DEBRID)) on.add("Real-Debrid");
        if (vault.has(Vault.ALL_DEBRID)) on.add("AllDebrid");
        return on.isEmpty() ? "Geen cloud gekoppeld · Direct werkt direct" : String.join(", ", on);
    }
}
