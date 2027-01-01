package nl.duodeck;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Net.require;

/** The public rows under a title are releases. A title alone does not identify a file. */
final class ReleaseFiles {
    private ReleaseFiles() {}

    static final String CHANGED = "De uitgave is niet beschikbaar. Ververs de lijst.";
    static final String MISMATCH = "Dit bestand wijkt af van de gekozen speluitgave. Kies een andere versie.";

    static boolean expandable(String type) {
        return RomSources.ROMSFUN.equals(type) || RomSources.ROMSPURE.equals(type)
                || RomSources.HEXROM.equals(type);
    }
    static boolean parent(Game g) {
        return g != null && g.offer != null && g.variant.isEmpty() && expandable(g.offer.type);
    }

    /** The AJAX search and browse page can give the same RomsPure entry different keys. */
    static String pageKey(Game g) {
        if (g.offer == null)
            return "";
        String key = g.offer.key;
        if (RomSources.ROMSPURE.equals(g.offer.type) && key.startsWith("id:") && key.contains("|/roms/"))
            key = key.substring(key.indexOf('|') + 1);
        return g.offer.type + ":" + key;
    }

    private static final Pattern REGION_ONLY = Pattern.compile(
            "(?i)^(?:USA?|U\\.S\\.(?:A\\.?)?|Europe|Eur?|Japan|Jpn?|World|PAL|NTSC[ -]?[UJ]|North America|United States)(?:\\s*\\.[a-z0-9]{2,4})?$");
    private static final Pattern COMBINED = Pattern.compile(
            "(?i)\\(((?:USA|Europe|Japan|Canada|Australia|Asia|Korea)(?:[ ,/]+(?:USA|Europe|Japan|Canada|Australia|Asia|Korea))+)\\)");
    private static final Pattern COMPACT_LANG = Pattern.compile(
            "\\(((?:En|Fr|De|Es|It|Nl|Pt|Ja|Ko|Zh|Sv|No|Da|Fi|Pl|Ru|Ca|El|Hr|Hu|Cs|Sk|Ro|Tr|Uk|Ar|He){2,24})\\)");
    private static final Pattern PACK = Pattern.compile("(?i)\\b(chd|rvz|iso|cia|nsp|xci|7z|zip|cso|wbfs|pbp)\\b");
    private static final Pattern BAD = Pattern.compile("(?i)\\.(?:exe|apk|dmg|msi|bat|cmd|js|html?|rar|torrent)\\s*$");

    static String region(String label) {
        if (label == null || label.isEmpty())
            return "—";
        String plain = Store.stem(label).trim();
        String s = plain.replace('_', ' ').replace('[', '(').replace(']', ')');
        Matcher both = COMBINED.matcher(s);
        if (both.find())
            return both.group(1).replaceAll("[ ,/]+", ", ");
        String tag = Guide.parseRegion(REGION_ONLY.matcher(s).matches() ? "(" + s + ")" : s);
        return "—".equals(tag) && !plain.equals(s) ? Guide.parseRegion(plain) : tag;
    }

    /** The address of a file is transient. Only this public description and its fingerprint
     * can survive a trip through the store / queue / resume path. */
    static final class Row {
        final String id, name, format, url;
        final long bytes;
        Row(String id, String label, String format, long bytes, String url) {
            this.id = id;
            this.name = Catalog.clean(label, 360);
            this.format = Catalog.clean(format, 64);
            this.bytes = bytes;
            this.url = url;
        }
        String fingerprint(Game g) {
            // Include the row number AND its contents. A provider can reuse a row number
            // when a version is inserted above it. Don't silently fetch the new occupant.
            return Media.digest(Net.utf(g.system + "\n" + pageKey(g) + "\n" + id + "\n" + name
                    + "\n" + format + "\n" + bytes));
        }
        boolean playable(Game g) {
            if (name.isEmpty() || BAD.matcher(name).find() || name.contains("://"))
                return false;
            if (Files.supported(name) && !Systems.fits(g.system, name))
                return false;
            String label = name + " " + format;
            if (Addons.isAddonKind(Addons.classify(g.system, label, false))
                    || !RomsFun.isBaseVariant(g.system, g.title, label))
                return false;
            // Keep extra discs selectable without letting a demo, hack, or patch replace the game.
            return Uitgave.zelfdeSoort(g.title, label);
        }
        Game game(Game parent) {
            Game g = parent.offer.game();
            g.hexrom = parent.hexrom;
            g.picture = "";
            g.variant = fingerprint(parent);
            g.listedRegions = 0;
            g.variantFormat = format;
            g.region = region(name);
            g.edition = name;
            g.file = Files.supported(name) ? name : "";
            g.version = Guide.parseVersion(name);
            g.bytes = bytes;
            g.language = Guide.parseLanguage(name);
            Media.borrowCover(g, parent);
            Matcher languages = COMPACT_LANG.matcher(name);
            if ("—".equals(g.language) && languages.find())
                g.language = languages.group(1).replaceAll("(?<=[a-z])(?=[A-Z])", ", ");
            return g;
        }
    }

    /** A single BlueRoms item may already list multiple games. Split only named
     * releases of this title, never tracks, bonus content or an entire collection. */
    static List<Game> members(Game parent) {
        BlueRoms.Details details = parent.blue == null ? null : parent.blue.details;
        if (details == null || !parent.file.isEmpty() || details.files.size() < 2)
            return Collections.emptyList();
        Game title = new Game(Guide.title(parent.title), parent.system, "");
        Map<String, Game> games = new LinkedHashMap<>();
        Set<String> ambiguous = new HashSet<>();
        for (String path : details.files) {
            String name;
            try {
                name = Files.safe(path);
            } catch (Net.Problem unsafe) {
                continue;
            }
            if (!Systems.fits(parent.system, name)
                    || !Store.sameName(title, new Game(name, parent.system, ""))
                    || !Uitgave.zelfdeSoort(parent.title, name)
                    || Addons.isAddonKind(Addons.classify(parent.system, name)))
                continue;
            String key = name.toLowerCase(Locale.ROOT);
            if (games.containsKey(key)) {
                ambiguous.add(key);
                continue;
            }
            Game g = parent.blue.game();
            g.file = name;
            g.edition = name;
            g.region = region(name);
            g.language = Guide.parseLanguage(name);
            g.version = Guide.parseVersion(name);
            g.picture = parent.picture;
            g.bytes = 0; // the source gives a total, not a byte count for each member
            games.put(key, g);
        }
        games.keySet().removeAll(ambiguous);
        return games.size() < 2 ? Collections.emptyList() : new ArrayList<>(games.values());
    }

    static List<Game> expand(Net net, Game g, AtomicBoolean cancel) throws Exception {
        if (!parent(g))
            return Collections.singletonList(g);
        List<Row> rows;
        switch (g.offer.type) {
            case RomSources.ROMSFUN: rows = RomsFun.rows(net, g, cancel); break;
            case RomSources.ROMSPURE: rows = RomsPure.rows(net, g, cancel); break;
            case RomSources.HEXROM: rows = HexRom.rows(net, g); break;
            default: throw new Net.Problem(CHANGED);
        }
        require(!rows.isEmpty(), CHANGED);
        List<Game> files = new ArrayList<>();
        for (Row row : rows)
            if (row.playable(g))
                files.add(row.game(g));
        return files;
    }

    /** An explicit file never falls through to another variant or to the default first row. */
    static List<Row> ordered(Game game, List<Row> rows, int pref) throws Exception {
        List<Row> allowed = new ArrayList<>();
        for (Row row : rows) {
            if (!row.playable(game))
                continue;
            if (!game.variant.isEmpty()) {
                if (game.variant.equals(row.fingerprint(game)))
                    return Collections.singletonList(row);
                continue;
            }
            if (!Uitgave.past(Uitgave.naam(game), row.name + " " + row.format))
                continue;
            if (pref != RegionPref.AUTO && !RegionPref.includes("(" + region(row.name) + ") " +
                    RegionPref.tagsOf(row.name), pref))
                continue;
            allowed.add(row);
        }
        require(game.variant.isEmpty(), CHANGED);
        require(!allowed.isEmpty(), MISMATCH);
        allowed.sort(Comparator.comparingInt((Row r) -> rank(r, pref))
                .thenComparingInt(r -> r.format.toUpperCase(Locale.ROOT).contains("CHD") ? 0 : 1)
                .thenComparingInt(r -> Guide.parseVersion(r.name).isEmpty() ? 0 : 1));
        return allowed;
    }
    private static int rank(Row r, int pref) {
        return RegionPref.rankText("(" + region(r.name) + ") " + RegionPref.tagsOf(r.name), pref);
    }

    static String formatOf(String label) {
        if (Files.supported(label))
            return Systems.ext(label).toUpperCase(Locale.ROOT);
        Matcher m = PACK.matcher(label);
        return m.find() ? m.group(1).toUpperCase(Locale.ROOT) : "";
    }

    static void verified(Game game, Row row, String filename, int pref) throws Exception {
        require(!filename.isEmpty() && Files.supported(filename) && Systems.fits(game.system, filename), MISMATCH);
        String actual = RegionPref.tagsOf(filename);
        String tags = "(" + region(row.name) + ") " + RegionPref.tagsOf(row.name);
        int requested = !game.variant.isEmpty() ? Uitgave.regio(row.game(game)) : pref;
        if (requested == RegionPref.AUTO && !game.gekozen && !game.variant.isEmpty()
                && RegionPref.includes(tags, pref))
            requested = pref;
        if (requested == RegionPref.AUTO && !RegionPref.isWorld(tags)) {
            // If more than one country is listed, the returned file can name one of them.
            boolean us = RegionPref.includes(tags, RegionPref.USA);
            boolean eu = RegionPref.includes(tags, RegionPref.EUROPE);
            boolean jp = RegionPref.includes(tags, RegionPref.JAPAN);
            if ((us ? 1 : 0) + (eu ? 1 : 0) + (jp ? 1 : 0) == 1)
                requested = us ? RegionPref.USA : eu ? RegionPref.EUROPE : RegionPref.JAPAN;
        }
        // Wrappers can contain an image in a different format. Two conflicting bare images cannot.
        String kind = formatOf(row.format), received = formatOf(filename);
        if (!kind.isEmpty() && !received.isEmpty() && !received.equals("ZIP") && !received.equals("7Z")
                && !kind.equals("ZIP") && !kind.equals("7Z"))
            require(kind.equals(received), MISMATCH);
        require(!RegionPref.conflicts(filename, requested)
                && !(RegionPref.isWorld(tags) && !RegionPref.isWorld(actual)
                        && (RegionPref.isUsa(actual) || RegionPref.isEurope(actual)
                            || RegionPref.isJapan(actual) || RegionPref.isAsia(actual)))
                && !Addons.isAddonKind(Addons.classify(game.system, filename, false))
                && Uitgave.past(row.name, filename) && Uitgave.sameRevision(row.name, filename), MISMATCH);
        game.file = filename;
    }
}
