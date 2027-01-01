package nl.duodeck;

import java.util.*;
import java.util.regex.*;

/**
 * Which release of a game a name speaks of. Another source may stand in for the one that was chosen, but only with
 * the same disc and the same kind of release: never a trial version, a hack or disc 1 for the game that was asked for.
 */
final class Uitgave {
    private static final Pattern TAGS = Pattern.compile("[(\\[]([^()\\[\\]]*)[)\\]]");
    private static final Pattern DISC = Pattern.compile(
            "(?i)\\b(?:dis[ck]|cd|gd|side|tape|cart|part|vol(?:ume)?)[ ._#-]*([0-9]{1,2}(?=of[0-9])|(?:[0-9]{1,2}|[a-d]|one|two|three|four)\\b)");
    /** Outside brackets only a disc with a number counts, so "Dark Side 2" stays a title. */
    private static final Pattern KALE_DISC = Pattern.compile("(?i)\\bdis[ck][ ._#-]*([0-9]{1,2})\\b");
    private static final Pattern REV = Pattern.compile("(?i)\\brev(?:ision)?[ ._-]*([0-9a-z]{1,2})\\b");
    static final Pattern HACK_OR_EXTRA = Pattern.compile("(?i)(?:\\[h\\d+[a-z]?\\]"
            + "|[(\\[][^()\\[\\]]*(?:\\bt\\+[a-z]{2,}|\\bt-(?:eng|fre|fra|ger|deu|spa|esp|ita|por|bra|dut|nld|rus|chi|chs|cht|kor|jpn|pol|swe|ukr|tur|vie|ara|cze|hun|gre|heb|fin|nor|dan)\\b)[^()\\[\\]]*[)\\]]"
            + "|\\b(?:hack|kaizo|homebrew|aftermarket|proto(?:type)?|demo|beta|alpha|sample|kiosk"
            + "|preview|trial|taikenban|jampack|soundtrack|randomi[sz](?:er|ed)|msu-?1|bootleg|pirate|unl(?:icensed)?|(?:re)?translat(?:ion|ed)|patch(?:ed)?|mod"
            + "|undub|redux|fastrom|60fps|widescreen|fan[- ]?(?:game|made)"
            + "|(?:bonus|install(?:ation)?|data|extra) (?:dis[ck]|cd|dvd))\\b)");
    private static final Pattern SOORT = HACK_OR_EXTRA;
    /** Languages, a disc, a revision, a version, a dump mark or the number on the box. */
    private static final Pattern GEWOON = Pattern.compile("(?i)[a-z]{2}(?:-[a-z]{2,4})?(?:[,+ ]+[a-z]{2}(?:-[a-z]{2,4})?)*|(?:dis[ck]|cd|gd|side|tape|cart|part|rev|v|ver|version)[ ._#-]*[0-9a-z][0-9a-z. ]*"
            + "|[!a-z]?[0-9]*|[a-z]{4}[- _]?[0-9]{3}[.]?[0-9]{2}|ntsc(?:-[ujk])?|pal|chd|rvz|iso");
    private static final List<String> TEL = Arrays.asList("one", "two", "three", "four");

    private Uitgave() {}

    /** Everything a game of the shelf tells about its release. */
    static String naam(Catalog.Game g) {
        if (g == null)
            return "";
        return naam(g.variant.isEmpty() ? g.title : Guide.title(g.title),
                g.file + " " + (g.edition == null ? "" : g.edition), g.region);
    }
    /** The same for a download that waits in the queue. */
    static String naam(DownloadQueue.Entry e) {
        return e == null ? "" : naam(e.title, e.expectedFile + " " + e.edition, e.region);
    }
    private static String naam(String titel, String bestand, String regio) {
        return ((titel == null ? "" : titel) + " " + (bestand == null ? "" : bestand)
                + (regio == null || regio.isEmpty() || regio.equals("—") ? "" : " (" + regio + ")")).replace('_', ' ').replace("%20", " ");
    }
    private static String tags(String naam) {
        StringBuilder b = new StringBuilder();
        for (Matcher t = TAGS.matcher(naam); t.find(); )
            b.append(t.group()).append(' ');
        return b.toString();
    }
    /** The number of the disc, side or part; 0 when the name does not tell. */
    static int disc(String naam) {
        Matcher t = DISC.matcher(tags(naam));
        if (!t.find()) {
            t = KALE_DISC.matcher(naam);
            if (!t.find())
                return 0;
        }
        String s = t.group(1).toLowerCase(Locale.ROOT);
        if (Character.isDigit(s.charAt(0))) {
            // (CD32) is a machine
            int nr = Integer.parseInt(s);
            return nr > 12 ? 0 : nr;
        }
        return s.length() == 1 ? s.charAt(0) - 'a' + 1 : TEL.indexOf(s) + 1;
    }
    private static Set<String> soort(String tekst) {
        Set<String> uit = new TreeSet<>();
        for (Matcher t = SOORT.matcher(tekst); t.find(); ) {
            String raw = t.group().toLowerCase(Locale.ROOT);
            if (raw.startsWith("[h")) {
                uit.add("hack");
                continue;
            }
            if ((raw.startsWith("[") || raw.startsWith("(")) && (raw.contains("t+") || raw.contains("t-"))) {
                uit.add("vertaald");
                continue;
            }
            String s = raw.replace('k', 'c');
            uit.add(s.startsWith("proto") ? "proto"
                    : s.startsWith("unl") ? "unl"
                    : s.startsWith("random") ? "random"
                    : s.contains("translat") ? "vertaald"
                    : s.startsWith("patch") ? "patch"
                    : s.startsWith("fan") ? "fangame"
                    : s);
        }
        return uit;
    }
    private static String rev(String naam) {
        Matcher t = REV.matcher(tags(naam));
        return t.find() ? t.group(1).toLowerCase(Locale.ROOT) : "";
    }
    /** File servers may shorten a label. A reported different revision, version or disc is decisive. */
    static boolean sameRevision(String wanted, String received) {
        String a = rev(wanted), b = rev(received);
        if (!a.isEmpty() && !b.isEmpty() && !a.equals(b))
            return false;
        String va = Guide.parseVersion(wanted), vb = Guide.parseVersion(received);
        return !va.matches("(?i)v[0-9.]+") || !vb.matches("(?i)v[0-9.]+") || va.equalsIgnoreCase(vb);
    }
    /** How many remarks it has that say it is something special, as in (Shindou Edition) or (LodgeNet). */
    private static int bijzonder(String naam) {
        int n = 0;
        for (Matcher t = TAGS.matcher(naam); t.find(); ) {
            String full = t.group();
            String s = t.group(1).trim();
            if (!GEWOON.matcher(s).matches() && !RegionPref.isUsa(full) && !RegionPref.isEurope(full)
                    && !RegionPref.isJapan(full) && !RegionPref.isAsia(full) && !RegionPref.isWorld(full))
                n++;
        }
        return Math.min(n, 3);
    }
    /** May this release be fetched when that one was asked for? */
    static boolean past(String gevraagd, String gevonden) {
        int d = disc(gevraagd), k = disc(gevonden);
        if (k != d && !(d <= 1 && k <= 1))
            return false;
        return zelfdeSoort(gevraagd, gevonden);
    }
    static boolean zelfdeSoort(String gevraagd, String gevonden) {
        // a word of the title itself, as in ".hack", stands in both
        if (!soort(gevraagd).containsAll(soort(gevonden)))
            return false;
        return soort(gevonden).containsAll(soort(tags(gevraagd)));
    }
    /** Does its name tell of another region than the preferred one? */
    static boolean vreemd(String gevonden, int voorkeur) {
        String k = tags(gevonden);
        boolean us = RegionPref.isUsa(k), eu = RegionPref.isEurope(k),
                jp = RegionPref.isJapan(k), as = RegionPref.isAsia(k);
        if (RegionPref.isWorld(k) || !us && !eu && !jp && !as)
            return false;
        return voorkeur == RegionPref.JAPAN ? !jp
                : voorkeur == RegionPref.USA ? !us
                : voorkeur == RegionPref.EUROPE ? !eu
                : !us && !eu;
    }
    /** The region of a release that was picked by hand, as a preference; AUTO when it does not have just one. */
    static int regio(Catalog.Game g) {
        String k = RegionPref.regionHaystack(g);
        boolean us = RegionPref.includes(k, RegionPref.USA), eu = RegionPref.includes(k, RegionPref.EUROPE),
                jp = RegionPref.isJapan(k), as = RegionPref.isAsia(k);
        if (RegionPref.isWorld(k) || as || (us ? 1 : 0) + (eu ? 1 : 0) + (jp ? 1 : 0) != 1)
            return RegionPref.AUTO;
        return us ? RegionPref.USA : eu ? RegionPref.EUROPE : RegionPref.JAPAN;
    }
    /** The one of these that comes closest to what was asked for, or null when none may stand in for it. */
    static Catalog.Game beste(List<Catalog.Game> gevonden, String gevraagd, int voorkeur) {
        Catalog.Game uit = null;
        int laagst = Integer.MAX_VALUE;
        for (Catalog.Game g : gevonden) {
            String naam = naam(g);
            if (!past(gevraagd, naam) || Addons.isAddonKind(Addons.classify(g.system, g.file.isEmpty() ? naam : g.file, false)))
                continue;
            int rang = (vreemd(naam, voorkeur) ? 1000 : 0) + RegionPref.rank(g, voorkeur) * 8 + Math.max(0, bijzonder(naam) - bijzonder(gevraagd)) * 2 + (rev(gevraagd).equals(rev(naam)) ? 0 : 1);
            if (rang < laagst) {
                laagst = rang;
                uit = g;
            }
        }
        return uit;
    }
}
