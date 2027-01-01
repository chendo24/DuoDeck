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
    static final int MASK = (1 << USA) | (1 << EUROPE) | (1 << JAPAN);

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
            "(?i)(?:^|[^a-z0-9])(?:usa|us|u\\.s\\.(?:a\\.?)?|ntsc[ -]?u|north america|united states(?: of america)?)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern CANADA = java.util.regex.Pattern.compile("(?i)\\bcanada\\b");
    private static final java.util.regex.Pattern OCEANIA = java.util.regex.Pattern.compile("(?i)\\b(?:australia|new zealand)\\b");
    private static final java.util.regex.Pattern OTHER = java.util.regex.Pattern.compile("(?i)\\b(?:brazil|mexico|russia|india|argentina|israel|turkey)\\b");
    private static final java.util.regex.Pattern P_NL = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:netherlands|dutch|nl)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_EUROPE_WORD = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:europe|eur|eu|netherlands|dutch|nl|pal|uk|u\\.k\\.|united kingdom"
                    + "|france|germany|spain|italy|sweden|scandinavia|norway|denmark|finland"
                    + "|belgium|austria|switzerland|poland|portugal|greece|ireland)(?:[^a-z0-9]|$)");
    private static final java.util.regex.Pattern P_JAPAN_WORD = java.util.regex.Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:japan|jpn|jp|ntsc[ -]?j)(?:[^a-z0-9]|$)");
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
            "^[uejw](?:\\s*[,/\\s]+\\s*[uejw])*$|^(?:ue|ju|uj|je|ej|jue|uje|eju|uej|jeu|euj)$");

    /** File metadata wins over a title or a shelf hint. This also keeps stale regions on
     * an index card from overriding a new file found after a refresh. */
    static String regionHaystack(Catalog.Game g) {
        if (g == null)
            return "";
        String tags = tagsOf(g.file);
        if (known(tags))
            return tags;
        tags = tagsOf(g.edition);
        if (known(tags))
            return tags;
        if (g.region != null && !g.region.equals("—") && !g.region.isEmpty())
            return "(" + g.region + ")";
        return g.variant.isEmpty() ? tagsOf(g.title) : "";
    }

    private static boolean known(String tags) {
        return !tags.isEmpty() && (isUsa(tags) || isEurope(tags) || isJapan(tags)
                || isAsia(tags) || isWorld(tags) || OTHER.matcher(tags).find());
    }

    /** PAL and NTSC family labels are useful to sort other options, but Canada alone
     * does not say USA and a stand-alone Australian file does not say Europe. */
    private static boolean matchesUs(String tags) {
        return tags != null && (P_USA_WORD.matcher(tags).find() || hasShortRegionCode(tags, 'u'));
    }

    private static boolean matchesEurope(String tags) {
        return tags != null && (P_EUROPE_WORD.matcher(tags).find() || hasParenSingleCode(tags, "FGSI")
                || hasShortRegionCode(tags, 'e'));
    }

    /** Coarse hints are enough for the offline filter. They never enable a download. */
    static int hints(Catalog.Game g) {
        return (g.listedRegions & MASK) | hints(g.region);
    }

    static int hints(String region) {
        int mask = 0;
        if (region == null || region.isEmpty() || "—".equals(region))
            return 0;
        String tags = "(" + region + ")";
        if (isWorld(tags))
            return MASK;
        for (int i = USA; i <= JAPAN; i++)
            if (includes(tags, i))
                mask |= 1 << i;
        return mask;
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
        return matchesUs(hay) || CANADA.matcher(hay).find();
    }

    static boolean isEurope(String hay) {
        if (hay == null || hay.isEmpty())
            return false;
        return matchesEurope(hay) || OCEANIA.matcher(hay).find() || hasParenSingleCode(hay, "A");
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

    static int effective(int filter, SharedPreferences prefs) {
        return clamp(filter) == AUTO ? current(prefs) : clamp(filter);
    }

    /** A preference applies to the actual release. World is a separate, manual alternative. */
    static boolean confirmed(Catalog.Game g, int pref) {
        return pref == AUTO || g != null && !ReleaseFiles.parent(g) && includes(regionHaystack(g), pref);
    }

    static boolean includes(String tags, int pref) {
        return pref == AUTO || (pref == USA ? matchesUs(tags) : pref == EUROPE ? matchesEurope(tags) : isJapan(tags));
    }

    // Neither a language list (En,Fr,Nl) nor a two-letter language suffix determines the region.
    static String tagsOf(String file) {
        if (file == null || file.isEmpty())
            return "";
        if (file.indexOf('(') < 0 && file.indexOf('[') < 0 && file.indexOf('-') < 0
                && file.indexOf('_') < 0 && file.indexOf('.') < 0 && file.indexOf('–') < 0 && file.indexOf('—') < 0)
            return "";
        String stem = Store.stem(file).replace("%20", " ");
        String region = ReleaseFiles.region(stem);
        StringBuilder tags = new StringBuilder();
        java.util.regex.Matcher m = P_TAGS.matcher(stem);
        while (m.find())
            if (!Guide.languageBlock(m.group(1)))
                tags.append(m.group()).append(' ');
        if (!"—".equals(region))
            tags.append('(').append(region).append(')');
        return tags.toString();
    }

    static boolean conflicts(String filename, int pref) {
        if (pref == AUTO)
            return false;
        String tags = tagsOf(filename);
        return !includes(tags, pref) && known(tags);
    }

    /** Ranks a ROM filename or URL by its parenthesized/bracketed region tags (never false-matching title words like "World"). */
    static int rankFileName(String fileOrUrl, int pref) {
        if (fileOrUrl == null || fileOrUrl.isEmpty())
            return rankText("", pref);
        String leaf = fileOrUrl;
        int slash = leaf.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < leaf.length())
            leaf = leaf.substring(slash + 1);
        return rankText(tagsOf(leaf), pref);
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
            if (matchesUs(hay)) return eu || jp || as || wo || CANADA.matcher(hay).find() ? 1 : 0;
            if (wo) return 2;
            if (eu) return 3;
            if (jp || as) return 5;
            return 4;
        }
        if (mode == EUROPE) {
            if (nl) return 0;
            if (matchesEurope(hay)) return us || jp || as || wo ? 2 : 1;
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
        if ((g.listedRegions & (1 << f)) != 0)
            return true;
        String hay = regionHaystack(g);
        // Some providers only disclose regions on the individual title page.
        // Keep those titles discoverable. confirmed() still requires a real release.
        if (g.listedRegions == 0 && !known(hay)
                && (ReleaseFiles.parent(g) || ReleaseFiles.expandable(g.indexSource)))
            return true;
        return includes(hay, f) || isWorld(hay);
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
