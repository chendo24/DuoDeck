package nl.duodeck;
import static nl.duodeck.Net.*;

import android.util.Xml;
import java.io.*;
import java.util.*;
import org.json.*;
import org.xmlpull.v1.*;

final class Catalog {
    static final java.util.regex.Pattern CLEAN = java.util.regex.Pattern.compile("[\\p{Cntrl}\\p{Cf}]+"),
                                         PUNCT = java.util.regex.Pattern.compile("[^\\p{L}\\p{N}]");
    static String clean(String v, int max) {
        String s = CLEAN.matcher(v).replaceAll(" ").trim();
        return s.substring(0, Math.min(max, s.length()));
    }
    static String field(JSONObject j, String key, String fallback) {
        return j.isNull(key) ? fallback : clean(j.optString(key), 500);
    }
    static String required(JSONObject j, String k) throws Exception {
        Object v = j.get(k);
        require(v instanceof String && !((String) v).trim().isEmpty(), "Veld ontbreekt of is leeg: " + k);
        return (String) v;
    }
    static void keys(JSONObject j, String allowed) throws Exception {
        Iterator<String> it = j.keys();
        while (it.hasNext())
            require(Arrays.asList(allowed.split(" ")).contains(it.next()), "Onbekend veld in bronbestand.");
    }
    static class Source {
        final String name, type, url, id;
        final JSONObject data;
        Source(JSONObject j) throws Exception {
            type = required(j, "type");
            name = clean(required(j, "name"), 42);
            url = j.optString("url", "");
            require(!name.isEmpty(), "Bronnaam ontbreekt.");
            if (RomSources.is(type)) {
                keys(j, "type name");
                if (RomSources.isBuiltin(type))
                    require(RomSources.name(type).equals(name), "Gebruik de officiële bronnaam.");
            } else {
                require(indexer(), "Deze bron wordt niet meer gebruikt.");
                keys(j, "name type url");
                metadata(url, true);
            }
            id = type + ":" + url;
            data = j;
        }
        boolean indexer() {
            return type.equals("torznab") || type.equals("newznab");
        }
        boolean builtinRomSite() {
            return RomSources.is(this);
        }
        boolean searchable() {
            return builtinRomSite() || indexer();
        }
        String info() {
            if (RomSources.isBuiltin(type))
                return RomSources.spec(type).description;
            return url;
        }
        List<Game> fetch(Net net, String key, String q) throws Exception {
            if (RomSources.is(this)) {
                require(key == null, "Deze bron heeft geen sleutel nodig.");
                return RomSources.fetch(net, type, q, null);
            }
            require(indexer() && !q.trim().isEmpty(), "Zoek eerst op titel.");
            return Indexer.parse(net.meta(url, key, q, true), this, name);
        }
    }
    static final java.util.regex.Pattern MARKS = java.util.regex.Pattern.compile("[\u0300-\u036f]"),
                                         APOST = java.util.regex.Pattern.compile("['’`]+"),
                                         GAPS = java.util.regex.Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    // Only the shop search folds accents, apostrophes and punctuation. File identification and saved keys remain exact.
    static String searchText(String value) {
        // Most catalogue filenames are plain ASCII. Match the Unicode path's punctuation and
        // apostrophe rules without running a normalizer and three regex passes on every row.
        int n = value.length();
        for (int i = 0; i < n; i++)
            if (value.charAt(i) > 127)
                return unicodeSearchText(value);
        char[] chars = new char[n];
        int length = 0;
        boolean gap = false;
        for (int i = 0; i < n; i++) {
            char c = value.charAt(i);
            if (c >= 'A' && c <= 'Z')
                c += 'a' - 'A';
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                if (gap && length > 0)
                    chars[length++] = ' ';
                chars[length++] = c;
                gap = false;
            } else if (c != '\'' && c != '`')
                gap = true;
        }
        return new String(chars, 0, length);
    }

    static String unicodeSearchText(String value) {
        String normal =
                java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD).toLowerCase(Locale.ROOT);
        String stripped = APOST.matcher(MARKS.matcher(normal).replaceAll("")).replaceAll("");
        return GAPS.matcher(stripped).replaceAll(" ").trim();
    }
    static boolean matchesWords(String haystack, String[] words) {
        for (String w : words)
            if (!w.isEmpty() && !haystack.contains(w))
                return false;
        return true;
    }
    static class Game {
        final String title, system, key;
        /** Under which its pictures are kept; made once, asked for on every frame. */
        String fotoSleutel;
        // Per release, independent of title-level screenshots and text.
        String editionCover, artRelease, artRegionText, artFilename, artUrl, artRegionTag;
        int artRegion;
        String author, description, licence, region, language, art, version, source, link = "", file = "";
        boolean offline, guide;
        String indexSource = "";
        long indexStamp;
        /** Picked by hand from a list of releases: then its region counts for more than the preference. */
        boolean gekozen;
        // A public title page may list several releases. A variant is a fingerprint of a
        // single row, never a download URL. The shelf key and favourites stay title-based.
        String variant = "", variantFormat = "";
        int listedRegions;
        String edition = "", searchLabel;
        Indexer indexer;
        BlueRoms.Offer blue;
        HexRom.Offer hexrom;
        ConsoleRoms.Offer consoleroms;
        Retrostic.Offer retrostic;
        Ps2Chd.Offer ps2chd;
        RomSources.Offer offer;
        String genre = "";
        String picture = "", crc32 = "", md5 = "", sha1 = "", mediaId;
        String locale() {
            return (region.equals("—") ? "" : "  ·  " + region)
                    + (language.equals("—") ? "" : "  ·  " + language);
        }
        Box.Ref ref;
        long bytes;
        Game(String title, String system, String source) {
            this.title = clean(title, 100);
            String canonical = Systems.canonical(system);
            this.system = system = canonical == null ? system : canonical;
            key = system + " " + naam(PUNCT.matcher(this.title.toLowerCase(Locale.ROOT)).replaceAll(""), this.title);
            this.source = source;
            author = "";
            description = "";
            licence = "Niet opgegeven";
            region = "—";
            language = "—";
            art = "";
            version = "";
        }
        void candidate(String url) {
            try {
                Box.magnet(url);
                link = url;
            } catch (Exception ignored) {
            }
        }
        // Only built for entries actually searched. Never retained outside this row or written
        // to disk. Edition metadata can be enriched after the first result is drawn.
        private static final class SearchFields {
            final String author, file, label, folder, words;
            SearchFields(String author, String file, String label, String folder, String words) {
                this.author = author;
                this.file = file;
                this.label = label;
                this.folder = folder;
                this.words = words;
            }
        }
        private SearchFields fields;
        private String normalizedTitle;
        String searchTitle() {
            if (normalizedTitle == null)
                normalizedTitle = searchText(title);
            return normalizedTitle;
        }
        String searchFields() {
            String a = author, f = file, label = Systems.label(system), folder = Systems.folder(system);
            SearchFields last = fields;
            if (last != null && a == last.author && f == last.file && label == last.label && folder == last.folder)
                return last.words;
            String words = searchText(title + " " + a + " " + f + " " + system + " " + label + " " + folder);
            fields = words.length() <= 1024 && (a == null || a.length() <= 512) && (f == null || f.length() <= 512)
                    ? new SearchFields(a, f, label, folder, words) : null;
            return words;
        }
        private String groep;
        /** Console and title as the shelf groups them; worked out once, every new list asks it of every game. */
        String groep() {
            if (groep == null)
                groep = groupKey(system, title);
            return groep;
        }
        /** What was worked out about this game and is asked on every frame; each holds what it was made from. */
        OwnedRoms.Sleutels sleutels;
        OwnedRoms.Bezit bezit;
        Decor.Keuze keuze;
        private String zonderTekens;
        /** Console and title without marks, to see whether two lists mean the same game. */
        String zonderTekens() {
            if (zonderTekens == null)
                zonderTekens = system + " " + Store.normalize(title);
            return zonderTekens;
        }
        boolean available() {
            return !offline && (ref != null || indexer != null || !link.isEmpty()
                    || blue != null && blue.canRequest()
                    || hexrom != null
                    || consoleroms != null
                    || retrostic != null
                    || ps2chd != null
                    || offer != null);
        }
        boolean unsupported() {
            return !offline && ref == null
                    && link.regionMatches(true, 0, "https://raw.githubusercontent.com/", 0,
                            "https://raw.githubusercontent.com/".length());
        }
        String key() {
            return guide ? key + " [catalogus]" : key;
        }
        /** The same as key().equals(k), without making the text for a catalogue row. */
        boolean isKey(String k) {
            if (!guide)
                return key.equals(k);
            return k.length() == key.length() + 12 && k.startsWith(key) && k.endsWith(" [catalogus]");
        }
        String release() {
            if (version.isEmpty())
                return "";
            return "   ·   " + (Character.isDigit(version.charAt(0)) ? "v" : "") + version;
        }
        String details() {
            return system + "   /   " + source + release();
        }
        String status() {
            return offline                ? "Offline info"
                    : blue != null        ? blue.canRequest() ? "Klaar voor download" : "Alleen info"
                    : hexrom != null      ? "Klaar voor download"
                    : consoleroms != null ? "Klaar voor download"
                    : retrostic != null   ? "Klaar voor download"
                    : ps2chd != null      ? "Klaar voor download"
                    : offer != null       ? "Klaar voor download"
                    : ref != null         ? "In TorBox"
                    : unsupported()       ? "Alleen info"
                    : available()         ? "Klaar voor download"
                                          : "Alleen info";
        }
    }
    static final Set<String> RETIRED_BUILTIN = new HashSet<>(Arrays.asList(
            "universal", "homebrew", "inline", "openemu", "chip8", "mojon", "ia-handheld", "ia-nes",
            "ia-atari", "retroromrunner", "johntapes", "retroworks", "4mhz"));
    static List<Source> pack(String raw) throws Exception {
        JSONObject j = new JSONObject(raw);
        keys(j, "version sources");
        require(j.getInt("version") == 1, "Onbekende pakketversie.");
        JSONArray a = j.getJSONArray("sources");
        require(a.length() <= 24, "Te veel bronnen in dit pakket.");
        List<Source> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            Source s = new Source(a.getJSONObject(i));
            if (seen.add(s.id))
                out.add(s);
        }
        return out;
    }
    /** Migrate stored sources one element at a time so one retired entry never drops later valid indexers. */
    static List<Source> loadSources(String raw, List<JSONObject> legacy) {
        List<Source> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        JSONArray a;
        try {
            a = new JSONArray(raw);
        } catch (Exception bad) {
            return out;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject obj = a.optJSONObject(i);
            if (obj == null)
                continue;
            try {
                Source s = new Source(obj);
                if (seen.add(s.id))
                    out.add(s);
            } catch (Exception retiredOrInvalid) {
                String type = obj.optString("type", "");
                if (!RETIRED_BUILTIN.contains(type) && legacy != null)
                    legacy.add(obj);
            }
        }
        return out;
    }
    static List<Game> torznab(String xml, String label) throws Exception {
        return Indexer.parse(xml, null, label);
    }
    static List<Game> library(JSONArray rows, boolean web) throws Exception {
        return library(rows, web, false);
    }
    static List<Game> library(JSONArray rows, boolean web, boolean usenet) throws Exception {
        List<Game> result = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject j = rows.getJSONObject(i);
            long id = j.optLong("id", -1);
            if (id < 0)
                continue;
            try {
                Box.State st = new Box.State(j);
                for (Box.Item f : st.files) {
                    Game g = new Game(f.name.substring(0, f.name.lastIndexOf('.')), Files.system(f.name),
                            "Mijn TorBox");
                    g.file = f.name;
                    g.bytes = f.size;
                    g.ref = new Box.Ref(web, usenet, id);
                    result.add(g);
                }
            } catch (Problem ignored) {
            }
        }
        return result;
    }
    static class Group {
        final List<Game> choices = new ArrayList<>();
        private Set<String> links;
        Game first() {
            return choices.get(0);
        }
        boolean available() {
            for (Game g : choices)
                if (g.available() && !g.unsupported())
                    return true;
            return false;
        }
    }
    /** The counting pass and the store must use the exact same title equivalence. */
    static String groupKey(String system, String title) {
        String keyTitle = OwnedRoms.titleKey(title);
        return system + " " + naam(keyTitle.isEmpty() ? Store.normalize(title) : keyTitle, title);
    }
    /** A title of nothing but signs ("???") stays itself, or all of those would be one and the same game. */
    private static String naam(String letters, String titel) {
        return letters.isEmpty() ? titel.trim() : letters;
    }
    static List<Group> filter(Collection<List<Game>> feeds, String q, String system, Set<String> stars) {
        return filter(feeds, q, system, stars, null);
    }
    static List<Group> filter(Collection<List<Game>> feeds, String q, String system, Set<String> stars,
            java.util.function.Predicate<String> allow) {
        Map<String, Group> rows = new LinkedHashMap<>();
        String query = searchText(q);
        String[] words = query.isEmpty() ? new String[0] : query.split("\\s+");
        for (List<Game> feed : feeds)
            for (Game g : feed) {
                if (allow != null && !allow.test(g.system))
                    continue;
                if (system.equals("★") ? !stars.contains(g.key())
                                       : !system.equals("Alles") && !system.equals(g.system))
                    continue;
                if (words.length > 0 && !matchesWords(g.searchFields(), words))
                    continue;
                String groupKey = g.guide ? g.groep() + " [catalogus]" : g.groep();
                Group row = rows.computeIfAbsent(groupKey, k -> new Group());
                if (g.offline && !row.choices.isEmpty() && row.first().available())
                    continue;
                if (g.available())
                    row.choices.removeIf(x -> x.offline);
                String dedupe = !g.variant.isEmpty() ? "row:" + g.variant
                        : g.blue != null ? "blue:" + g.blue.identity
                        : g.hexrom != null ? "hexrom:" + g.hexrom.identity()
                        : g.consoleroms != null ? "consoleroms:" + g.consoleroms.identity()
                        : g.retrostic != null ? "retrostic:" + g.retrostic.identity()
                        : g.ps2chd != null ? "ps2chd:" + g.ps2chd.identity()
                        : g.offer != null ? "offer:" + g.offer.identity()
                        : g.ref != null ? "ref:" + g.ref.path() + ":" + g.ref.id + ":" + g.file
                        : g.indexer != null ? "idx:" + g.indexer.sourceId + ":" + g.indexer.link + ":" + g.file
                        : g.link;
                if (!dedupe.isEmpty()) {
                    if (row.links == null)
                        row.links = new HashSet<>();
                    if (!row.links.add(dedupe))
                        continue;
                }
                if (!row.choices.isEmpty()
                        && (g.ref != null && row.first().ref == null || g.available() && !row.available()
                                || g.available() && !g.unsupported() && row.first().unsupported()))
                    row.choices.add(0, g);
                else
                    row.choices.add(g);
            }
        // The shelf only needs the choices. Don't retain a second copy of every offer identity.
        for (Group row : rows.values())
            row.links = null;
        return new ArrayList<>(rows.values());
    }
}
