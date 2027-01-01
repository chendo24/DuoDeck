package nl.duodeck;

import java.util.*;
import static nl.duodeck.Catalog.Game;

/** A shelf game, a release of it and a location that offers that release
 * are three different things. No URL or access token belongs in this identity. */
final class Editions {
    private Editions() {}

    static String label(Game g) {
        return !g.file.isEmpty() ? g.file : !g.edition.isEmpty() ? g.edition : g.title;
    }

    static String format(Game g) {
        return !g.variantFormat.isEmpty() ? g.variantFormat
                : g.ps2chd != null ? "CHD" : ReleaseFiles.formatOf(label(g));
    }

    private static String value(String v) {
        return v == null || "—".equals(v) ? "" : v.trim().toLowerCase(Locale.ROOT);
    }

    static String area(Game g) {
        if (g == null)
            return "";
        String actual = ReleaseFiles.region(label(g));
        if ("—".equals(actual))
            actual = g.region;
        return value(actual).isEmpty() ? "" : actual;
    }

    // Keep digits, word boundaries and all qualifiers, including regional language
    // packs, disc, revision, and special editions. Never group a bare title.
    static String key(Game g) {
        return key(g.title, g.file, g.edition, area(g), format(g), g.version, g.language);
    }

    static String key(String base, String file, String edition, String area, String format, String version, String language) {
        String name = file.isEmpty() ? edition : file;
        if (name.isEmpty()) {
            // Some catalogues know the region from the console listing but name
            // the actual file only at transfer time. Keep that choice distinct
            // from other areas; a generic legacy order still matches by title.
            int disc = Uitgave.disc(base);
            String rev = value(version);
            if (rev.isEmpty())
                rev = value(Guide.parseVersion(base));
            if (disc == 0 && rev.isEmpty() && value(area).isEmpty())
                return "";
            return "listing\n" + value(area) + "\n" + disc + "\n" + rev + "\n" + value(format)
                    + "\n" + value(language);
        }
        String title = Store.stem(name).trim();
        if (title.isEmpty())
            return "";
        String region = ReleaseFiles.region(name);
        if ("—".equals(region))
            region = area;
        String pack = value(format);
        if (pack.isEmpty())
            pack = value(ReleaseFiles.formatOf(name));
        String rev = value(version);
        if (rev.isEmpty())
            rev = value(Guide.parseVersion(name));
        String lang = value(language);
        if (lang.isEmpty())
            lang = value(Guide.parseLanguage(name));
        // "No-Intro" describes a catalogue, not a file encoding. Some
        // providers omit that tag for the very same named release.
        if ("no-intro".equals(pack) || "no intro".equals(pack) || "redump".equals(pack))
            pack = "";
        return value(title).replace('_', ' ').replaceAll("\\s+", " ")
                .replaceAll("\\s*([,()\\[\\]])\\s*", "$1") + "\n"
                + value(region) + "\n" + lang.replaceAll("[,\\s]+", "") + "\n"
                + rev + "\n" + pack;
    }

    static boolean conflicts(String first, String other) {
        return first != null && other != null && !first.isEmpty() && !other.isEmpty()
                && !first.equalsIgnoreCase(other);
    }

    /** Preserve every location as an explicit choice, even within a group.
     * Conflicting checksums are evidence against grouping equally named files. */
    static List<List<Game>> group(List<Game> sorted) {
        List<List<Game>> groups = new ArrayList<>();
        Map<String,List<Game>> byEdition = new LinkedHashMap<>();
        for (Game g : sorted) {
            String id = g.available() && !g.unsupported() && !g.system.equals(Systems.UNKNOWN) ? key(g) : "";
            if (id.isEmpty() || g.file.isEmpty() && g.edition.isEmpty() || (area(g).isEmpty() && g.file.isEmpty())
                    || (g.file.isEmpty() && Guide.title(g.edition).equals(g.edition))) {
                groups.add(Collections.singletonList(g));
                continue;
            }
            id = g.system + "\n" + id;
            List<Game> row = byEdition.get(id);
            if (row != null) {
                for (Game alt : row) {
                    if (conflicts(g.sha1, alt.sha1) || conflicts(g.md5, alt.md5)
                            || conflicts(g.crc32, alt.crc32)) {
                        row = null;
                        break;
                    }
                }
            }
            if (row == null) {
                row = new ArrayList<>();
                groups.add(row);
                byEdition.putIfAbsent(id, row);
            }
            row.add(g);
        }
        return groups;
    }

    static String detail(Game g) {
        if (g == null)
            return "";
        List<String> bits = new ArrayList<>();
        String region = area(g);
        if (!region.isEmpty())
            bits.add(region);
        String label = label(g);
        int disc = Uitgave.disc(label);
        if (disc > 0)
            bits.add("Disc " + disc);
        String version = g.version.isEmpty() ? Guide.parseVersion(label) : g.version;
        if (!version.isEmpty() && !"—".equals(version))
            bits.add(version);
        return String.join(" · ", bits);
    }
}
