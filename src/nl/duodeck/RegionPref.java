package nl.duodeck;

import android.content.SharedPreferences;
import java.util.*;

/**
 * User region preference (Automatic / USA 60Hz NTSC / Europe-NL PAL / Japan) and catalog region filter.
 * Used by Store offer selection, No-Intro/Redump Browser sorting, direct mirror matching, and Filter menu.
 */
final class RegionPref {
    static final int AUTO = 0;
    static final int USA = 1;
    static final int EUROPE = 2;
    static final int JAPAN = 3;

    static final String[] LABELS = {
            "Automatisch",
            "USA (60Hz NTSC)",
            "Europa / NL (PAL)",
            "Japan"
    };

    static final String[] SHORT = {
            "Auto",
            "USA 60Hz",
            "Europa / NL",
            "Japan"
    };

    static final String[] FILTER_LABELS = {
            "Alle regio's",
            "USA (60Hz)",
            "Europa / PAL",
            "Japan"
    };

    static int clamp(int v) {
        return Math.max(0, Math.min(3, v));
    }

    static int current(SharedPreferences prefs) {
        return prefs == null ? AUTO : clamp(prefs.getInt("regionPref", AUTO));
    }

    static void set(SharedPreferences prefs, int mode) {
        if (prefs != null)
            prefs.edit().putInt("regionPref", clamp(mode)).apply();
    }

    static String label(int mode) {
        return LABELS[clamp(mode)];
    }

    static String shortLabel(int mode) {
        return SHORT[clamp(mode)];
    }

    private static final java.util.regex.Pattern P_USA = java.util.regex.Pattern.compile(
            "(?:^|[^a-z0-9])(?:usa|u\\.s\\.|u\\.s\\.a\\.|ntsc-u|north america|u)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_USA_TEXT = java.util.regex.Pattern.compile(
            "(?:^|[^a-z0-9])(?:usa|u\\.s\\.|u\\.s\\.a\\.|ntsc-u|north america)(?:[^a-z0-9]|$)|\\(u\\)");
    private static final java.util.regex.Pattern P_NL = java.util.regex.Pattern.compile(
            "(?:^|[^a-z0-9])(?:netherlands|dutch|nl)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_EUROPE = java.util.regex.Pattern.compile(
            "(?:^|[^a-z0-9])(?:europe|eur|eu|netherlands|dutch|pal|uk|france|germany|spain|italy)(?:[^a-z0-9]|$)|\\(e\\)");
    private static final java.util.regex.Pattern P_JAPAN = java.util.regex.Pattern.compile(
            "(?:^|[^a-z0-9])(?:japan|jpn|jp|ntsc-j)(?:[^a-z0-9]|$)|\\(j\\)");
    private static final java.util.regex.Pattern P_WORLD = java.util.regex.Pattern.compile(
            "(?:^|[^a-z0-9])world(?:[^a-z0-9]|$)|\\(w\\)");
    private static final java.util.regex.Pattern P_TAGS = java.util.regex.Pattern.compile(
            "[(\\[]([^)\\]]+)[)\\]]");

    /** Extracts explicit region field + parenthesized/bracketed release tags first, falling back to full text only if no tags exist. */
    private static String regionHaystack(Catalog.Game g) {
        if (g == null)
            return "";
        StringBuilder sb = new StringBuilder();
        if (g.region != null && !g.region.equals("—") && !g.region.isEmpty())
            sb.append('(').append(g.region).append(") ");
        String combined = (g.file == null ? "" : g.file) + " "
                + (g.edition == null ? "" : g.edition) + " "
                + (g.title == null ? "" : g.title);
        java.util.regex.Matcher tm = P_TAGS.matcher(combined);
        while (tm.find())
            sb.append('(').append(tm.group(1)).append(") ");
        if (sb.length() > 0)
            return sb.toString().toLowerCase(Locale.ROOT);
        return combined.toLowerCase(Locale.ROOT);
    }

    static boolean isUsa(String hay) {
        if (hay == null || hay.isEmpty())
            return false;
        return hay.contains("(") ? P_USA.matcher(hay).find() : P_USA_TEXT.matcher(hay).find();
    }

    static boolean isEurope(String hay) {
        return hay != null && !hay.isEmpty() && P_EUROPE.matcher(hay).find();
    }

    static boolean isJapan(String hay) {
        return hay != null && !hay.isEmpty() && P_JAPAN.matcher(hay).find();
    }

    static boolean isWorld(String hay) {
        return hay != null && !hay.isEmpty() && P_WORLD.matcher(hay).find();
    }

    /** Lower score = higher priority for the selected region preference. */
    static int rank(Catalog.Game g, int pref) {
        String hay = regionHaystack(g);
        return rankText(hay, pref);
    }

    static int rankText(String raw, int pref) {
        String hay = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
        int mode = clamp(pref);
        boolean nl = P_NL.matcher(hay).find();
        boolean eu = isEurope(hay);
        boolean us = isUsa(hay);
        boolean jp = isJapan(hay);
        boolean wo = isWorld(hay);
        if (mode == USA) {
            if (us) return 0;
            if (wo) return 1;
            if (eu) return 2;
            if (jp) return 4;
            return 3;
        }
        if (mode == EUROPE) {
            if (nl) return 0;
            if (eu) return 1;
            if (wo) return 2;
            if (us) return 3;
            if (jp) return 5;
            return 4;
        }
        if (mode == JAPAN) {
            if (jp) return 0;
            if (wo) return 1;
            if (us) return 2;
            if (eu) return 3;
            return 4;
        }
        // AUTO: balanced NL -> Europe -> World -> USA -> other -> Japan
        if (nl) return 0;
        if (eu) return 1;
        if (wo) return 2;
        if (us) return 3;
        if (jp) return 5;
        return 4;
    }

    /** Checks whether a Catalog.Group matches the active Filter-menu region filter (0 = all). */
    static boolean matchesFilter(Catalog.Group group, int regionFilter) {
        int f = clamp(regionFilter);
        if (f == 0 || group == null)
            return true;
        for (Catalog.Game g : group.choices) {
            String hay = regionHaystack(g);
            if (f == USA && (isUsa(hay) || isWorld(hay)))
                return true;
            if (f == EUROPE && (isEurope(hay) || isWorld(hay)))
                return true;
            if (f == JAPAN && isJapan(hay))
                return true;
        }
        return false;
    }
}
