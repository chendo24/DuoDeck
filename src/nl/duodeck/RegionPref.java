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

    private static final java.util.regex.Pattern P_USA_WORD = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:usa|us|u\\.s\\.|u\\.s\\.a\\.|ntsc-u|north america|canada)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_NL = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:netherlands|dutch|nl)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_EUROPE_WORD = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:europe|eur|eu|netherlands|dutch|nl|pal|uk|u\\.k\\.|united kingdom"
                    + "|france|germany|spain|italy|sweden|scandinavia|australia|norway|denmark|finland"
                    + "|belgium|austria|switzerland|poland|portugal|greece|ireland|new zealand)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_JAPAN_WORD = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:japan|jpn|jp|ntsc-j)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_ASIA_WORD = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:asia|korea|kor|china|chn|taiwan|twn|hong kong)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_WORLD_WORD = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])world(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_TAGS = java.util.regex.Pattern.compile(
            "[(\\[]([^)\\]]+)[)\\]]");
    /** Parenthesized-only tag extractor so GoodTools [f]/[a]/[c] dump flags never match (F)/(A)/(C) country codes. */
    private static final java.util.regex.Pattern P_PAREN_TAGS = java.util.regex.Pattern.compile(
            "\\(([^()]+)\\)");
    /** Matches standalone GoodTools/No-Intro short region tag tokens only (e.g. (U), (E, U), (UE), (JUE)), never (Wii U) or (U.K.). */
    private static final java.util.regex.Pattern P_SHORT_GROUP = java.util.regex.Pattern.compile(
            "^[uejw](?:\\s*[,/\\s]+\\s*[uejw])*$|^(?:ue|eu|ju|uj|je|ej|jue|uje|eju|uej|jeu|euj)$");

    /** Extracts explicit region field + parenthesized/bracketed release tags only — never guesses from raw untagged titles. */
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
            sb.append(tm.group()).append(' ');
        return sb.toString();
    }

    private static boolean hasShortRegionCode(String hay, char code) {
        if (hay == null || hay.isEmpty())
            return false;
        java.util.regex.Matcher tm = P_TAGS.matcher(hay);
        while (tm.find()) {
            String tag = tm.group(1).trim().toLowerCase(Locale.ROOT);
            if (P_SHORT_GROUP.matcher(tag).matches() && tag.indexOf(code) >= 0)
                return true;
        }
        return false;
    }

    /** Matches GoodTools single-letter country tags in parentheses only (e.g. (F), (G), (S), (I), (A), (K), (C)). */
    private static boolean hasParenSingleCode(String hay, String uppercaseLetters) {
        if (hay == null || hay.isEmpty())
            return false;
        java.util.regex.Matcher tm = P_PAREN_TAGS.matcher(hay);
        while (tm.find()) {
            String tag = tm.group(1).trim();
            if (tag.length() == 1 && uppercaseLetters.indexOf(tag.charAt(0)) >= 0)
                return true;
        }
        return false;
    }

    static boolean isUsa(String hay) {
        if (hay == null || hay.isEmpty())
            return false;
        return P_USA_WORD.matcher(hay).find() || hasShortRegionCode(hay, 'u');
    }

    static boolean isEurope(String hay) {
        if (hay == null || hay.isEmpty())
            return false;
        return P_EUROPE_WORD.matcher(hay).find() || hasShortRegionCode(hay, 'e')
                || hasParenSingleCode(hay, "FGSIA");
    }

    static boolean isJapan(String hay) {
        if (hay == null || hay.isEmpty())
            return false;
        return P_JAPAN_WORD.matcher(hay).find() || hasShortRegionCode(hay, 'j');
    }

    static boolean isAsia(String hay) {
        if (hay == null || hay.isEmpty())
            return false;
        return P_ASIA_WORD.matcher(hay).find() || hasParenSingleCode(hay, "KC");
    }

    static boolean isWorld(String hay) {
        if (hay == null || hay.isEmpty())
            return false;
        return P_WORLD_WORD.matcher(hay).find() || hasShortRegionCode(hay, 'w');
    }

    /** Lower score = higher priority for the selected region preference. */
    static int rank(Catalog.Game g, int pref) {
        String hay = regionHaystack(g);
        return rankText(hay, pref);
    }

    /** Ranks a ROM filename or URL by its parenthesized/bracketed region tags (never false-matching title words like "World"). */
    static int rankFileName(String fileOrUrl, int pref) {
        if (fileOrUrl == null || fileOrUrl.isEmpty())
            return rankText("", pref);
        String leaf = fileOrUrl;
        int slash = leaf.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < leaf.length())
            leaf = leaf.substring(slash + 1);
        StringBuilder tags = new StringBuilder();
        java.util.regex.Matcher tm = P_TAGS.matcher(leaf);
        while (tm.find())
            tags.append(tm.group()).append(' ');
        return rankText(tags.toString(), pref);
    }

    static int rankText(String raw, int pref) {
        String hay = raw == null ? "" : raw;
        int mode = clamp(pref);
        boolean nl = P_NL.matcher(hay).find();
        boolean eu = isEurope(hay);
        boolean us = isUsa(hay);
        boolean jp = isJapan(hay);
        boolean as = isAsia(hay);
        boolean wo = isWorld(hay);
        if (mode == USA) {
            if (us) return 0;
            if (wo) return 1;
            if (eu) return 2;
            if (jp || as) return 4;
            return 3;
        }
        if (mode == EUROPE) {
            if (nl) return 0;
            if (eu) return 1;
            if (wo) return 2;
            if (us) return 3;
            if (jp || as) return 5;
            return 4;
        }
        if (mode == JAPAN) {
            if (jp) return 0;
            if (wo) return 1;
            if (us) return 2;
            if (eu) return 3;
            return 4;
        }
        // AUTO: balanced NL -> Europe -> World -> USA -> other -> Japan/Asia
        if (nl) return 0;
        if (eu) return 1;
        if (wo) return 2;
        if (us) return 3;
        if (jp || as) return 5;
        return 4;
    }

    /** Checks whether a single Catalog.Game matches the active Filter-menu region filter (0 = all). */
    static boolean matchesGameFilter(Catalog.Game g, int regionFilter) {
        int f = clamp(regionFilter);
        if (f == 0 || g == null)
            return true;
        String hay = regionHaystack(g);
        if (f == USA)
            return isUsa(hay) || isWorld(hay);
        if (f == EUROPE)
            return isEurope(hay) || isWorld(hay);
        if (f == JAPAN)
            return isJapan(hay) || isWorld(hay);
        return true;
    }

    /** Checks whether a Catalog.Group matches the active Filter-menu region filter (0 = all). */
    static boolean matchesFilter(Catalog.Group group, int regionFilter) {
        int f = clamp(regionFilter);
        if (f == 0 || group == null)
            return true;
        for (Catalog.Game g : group.choices) {
            if (matchesGameFilter(g, f))
                return true;
        }
        return false;
    }
}
