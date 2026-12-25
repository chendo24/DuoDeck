package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

/**
 * Live browse/search on BlueRoms, a public ROM index. Search and public game pages are untrusted HTML:
 * follow only validated paths on the fixed host and resolve one clean infohash magnet on explicit download.
 */
final class BlueRoms {
    static final String TYPE = "blueroms", ID = TYPE + ":", NAME = "BlueRoms", BASE = "https://www.blueroms.ws";
    static final String DESC = "Blader en zoek op 24 systemen.";
    static final int MAX_RESULTS = 60, MAX_READ = 2 * MB;
    static final Map<String, String> PLATFORMS, SCOPES;
    static {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("arcade", "MAME");
        p.put("dreamcast", "DC");
        p.put("gba", "GBA");
        p.put("genesis", "MD");
        p.put("neogeo", "NeoGeo");
        p.put("3ds", "3DS");
        p.put("n64", "N64");
        p.put("nds", "DS");
        p.put("gamecube", "GC");
        p.put("switch", "Switch");
        p.put("switch2", "Switch2");
        p.put("wii", "Wii");
        p.put("wiiu", "WiiU");
        p.put("ps1", "PS1");
        p.put("ps2", "PS2");
        p.put("ps3", "PS3");
        p.put("ps4", "PS4");
        p.put("ps5", "PS5");
        p.put("psp", "PSP");
        p.put("psvita", "Vita");
        p.put("saturn", "Saturn");
        p.put("snes", "SNES");
        p.put("xbox", "Xbox");
        p.put("xbox360", "Xbox360");
        PLATFORMS = Collections.unmodifiableMap(p);
        Map<String, String> s = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : p.entrySet()) s.putIfAbsent(e.getValue(), e.getKey());
        SCOPES = Collections.unmodifiableMap(s);
    }
    static boolean is(String type) {
        return TYPE.equals(type);
    }
    static boolean is(Source source) {
        return source != null && is(source.type);
    }
    static int enabled(Main m) {
        int count = 0;
        for (Source s : m.sources)
            if (is(s) && m.enabled(s))
                count++;
        return count;
    }
    static Source source() throws Exception {
        return new Source(new JSONObject().put("type", TYPE).put("name", NAME));
    }
    static void add(Main m) {
        try {
            m.preview(Collections.singletonList(source()));
        } catch (Exception e) {
            m.toast(message(e));
        }
    }
    private static final Pattern HAAKJES = Pattern.compile("\\([^()]*\\)|\\[[^\\[\\]]*\\]");
    /** Search terms are accent-folded words. Punctuation and region tags only dilute BlueRoms' search. */
    static String query(String raw) {
        if (raw == null)
            return "";
        String terms = searchText(HAAKJES.matcher(raw).replaceAll(" "));
        return terms.length() <= 80 ? terms : terms.substring(0, 80).trim();
    }
    static boolean supported(String system) {
        return SCOPES.containsKey(system);
    }
    static boolean playable(String code) {
        // These platforms have their own catalogue and no validated storage format yet.
        return supported(code) && Systems.hasFolder(code) && !"Switch2".equals(code) && !"PS5".equals(code);
    }
    static String gameUrl(String identity) throws Problem {
        require(identity != null && identity.matches("[a-z0-9]+/[a-z0-9_.-]{1,250}") && !identity.contains(".."),
                "Onverwacht speladres.");
        return BASE + "/game/" + identity;
    }
    static String searchUrl(String terms, String scope, int page) {
        String platform = scope == null || scope.isEmpty() ? "0" : SCOPES.get(scope);
        if (platform == null || page < 1 || page > 10000)
            throw new IllegalArgumentException();
        return BASE + "/search?page=" + page + "&q=" + enc(terms) + "&g=0&p=" + platform
                + "&ord=desc&at=" + (terms.isEmpty() ? "score" : "date");
    }
    static final class Details {
        final String genre, developer, publisher, score, date, download;
        final String region, torrentName, languages, revision, emulator;
        final long bytes;
        final List<String> files, covers, screenshots;
        final List<Offer> related;
        /** What the pictures of the package show, by address. */
        final Map<String, String> soort = new HashMap<>();
        /** The scenery that fits what the source writes about the game; empty when that says too little. */
        String thema = "";
        /** Plain-text game overview from BlueRoms or LaunchBox GamesDB (optional). */
        String overview = "";
        /** Read back from meta_cache.json: not to be stamped as new again. */
        boolean bewaard;
        Details(String genre, String developer, String publisher, String score, String date, String download) {
            this(genre, developer, publisher, score, date, download,
                    "", "", "", "", "", 0,
                    Collections.emptyList(), Collections.emptyList(),
                    Collections.emptyList(), Collections.emptyList());
        }
        Details(String genre, String developer, String publisher, String score, String date, String download,
                String region, String torrentName, String languages, String revision, String emulator,
                long bytes, List<String> files, List<String> covers, List<String> screenshots,
                List<Offer> related) {
            this.genre = genre;
            this.developer = developer;
            this.publisher = publisher;
            this.score = score;
            this.date = date;
            this.download = download;
            this.region = region;
            this.torrentName = torrentName;
            this.languages = languages;
            this.revision = revision;
            this.emulator = emulator;
            this.bytes = bytes;
            this.files = Collections.unmodifiableList(files);
            this.covers = Collections.unmodifiableList(covers);
            this.screenshots = Collections.unmodifiableList(screenshots);
            this.related = Collections.unmodifiableList(related);
        }
    }
    static final class Offer {
        final String title, system, download, identity, cover, date, score;
        final long bytes;
        volatile Details details;
        volatile String freshDownload;
        Offer(String title, String system, String download, String identity, String cover, String date, long bytes) {
            this(title, system, download, identity, cover, date, "", bytes);
        }
        Offer(String title, String system, String download, String identity, String cover, String date,
                String score, long bytes) {
            this.title = title;
            this.system = system;
            this.download = download;
            this.identity = identity == null ? "" : identity;
            this.cover = cover == null ? "" : cover;
            this.date = date == null ? "" : date;
            this.score = score == null ? "" : score;
            this.bytes = bytes;
        }
        String activeDownload() {
            String fresh = freshDownload;
            return fresh != null && !fresh.isEmpty() ? fresh : download;
        }
        private static final class Oordeel {
            final String adres;
            final boolean goed;
            Oordeel(String adres, boolean goed) {
                this.adres = adres;
                this.goed = goed;
            }
        }
        private volatile Oordeel oordeel;
        boolean canRequest() {
            if (!playable(system))
                return false;
            // asked for every tile; the address of up to 1 kB is only read again when it is another one
            String adres = activeDownload();
            Oordeel o = oordeel;
            if (o == null || o.adres != adres)
                oordeel = o = new Oordeel(adres, TOKEN.matcher(adres).matches());
            return o.goed;
        }
        Game game() {
            Game game = new Game(title, system, NAME);
            game.bytes = bytes;
            game.blue = this;
            game.picture = cover;
            game.description = description(date, bytes, score);
            return game;
        }
    }
    static String formatScore(String score) {
        if (score == null || score.isEmpty())
            return "";
        return "Score " + score.replace('.', ',');
    }
    static String description(String date, long bytes) {
        return description(date, bytes, "");
    }
    static String formatDate(String date) {
        if (date == null || date.isEmpty())
            return "";
        if (date.matches("[0-9]{4}"))
            return date;
        try {
            return java.time.LocalDate.parse(date)
                    .format(java.time.format.DateTimeFormatter.ofPattern("d MMM uuuu", Locale.forLanguageTag("nl")));
        } catch (RuntimeException ignored) {
            return "";
        }
    }
    static String description(String date, long bytes, String score) {
        List<String> parts = new ArrayList<>();
        if (score != null && !score.isEmpty())
            parts.add(formatScore(score));
        String when = formatDate(date);
        if (!when.isEmpty())
            parts.add(when);
        return String.join("   ·   ", parts);
    }
    static final Pattern HEADING = Pattern.compile(
            "(?s)<h4\\b[^>]{0,800}\\bclass=\"card-title[^\"]*\"[^>]{0,800}>\\s*<a\\s+href=\"/game/([a-z0-9]+)/([a-z0-9_.-]{1,250})\""
                    + "[^>]{0,400}>(.{1,600}?)</a>\\s*</h4>"),
            RELATED_HEADING = Pattern.compile(
            "(?s)<h[45]\\b[^>]{0,800}\\bclass=\"card-title[^\"]*\"[^>]{0,800}>\\s*<a\\s+href=\"/game/([a-z0-9]+)/([a-z0-9_.-]{1,250})\""
                    + "[^>]{0,400}>(.{1,600}?)</a>\\s*</h[45]>"),
            FOOTER = Pattern.compile("<div\\b[^>]{0,512}\\bclass=\"card-footer\"[^>]{0,512}>\\s*<a\\s+href=\"([^\"]{1,1100})\""),
            COVER = Pattern.compile("<a\\s+href=\"/game/([a-z0-9]+/[a-z0-9_.-]{1,250})\"[^>]{0,300}>\\s*<img\\s+src=\"([^\"]{1,220})\""),
            PICTURE = Pattern.compile("/static/game/[0-9]{1,12}/imgs/covers/cover[0-9]{1,3}\\.(?:png|jpe?g|webp)"),
            SCREENSHOT = Pattern.compile("/static/game/[0-9]{1,12}/imgs/screenshots/screenshot[0-9]{1,3}\\.(?:png|jpe?g|webp|gif)"),
            BIJSCHRIFT = Pattern.compile("\\b(?:data-caption|alt)=\"([^\"]{0,400})\""),
            DATE = Pattern.compile("\\bRelease Date:\\s*([0-9]{4}-[0-9]{2}-[0-9]{2})\\b"),
            SCORE = Pattern.compile("\\bScore:\\s*([0-9]{1,2}(?:\\.[0-9])?)\\b"),
            SIZE = Pattern.compile("(?i)\\bSize:\\s*([0-9]+(?:[.,][0-9]+)?)\\s*([KMGTP]?i?B)\\b"),
            GAME_PATH = Pattern.compile("/game/[a-z0-9]+/[a-z0-9_.-]{1,250}"),
            DETAIL_PANEL = Pattern.compile("(?s)<div\\b[^>]{0,400}\\bclass=\"[^\"]*\\bpanel-body\\b[^\"]*\"[^>]{0,400}>(.{1,16384})"),
            DETAIL_FIELD = Pattern.compile("(?is)<strong>\\s*(Genre|Publisher|Developer|Release date):\\s*</strong>\\s*(?:<br\\s*/?>\\s*)?([^<]{1,200})"),
            FILES_FIELD = Pattern.compile("(?is)<strong>\\s*(Torrent Name|Region|Files Size):\\s*</strong>\\s*(?:<br\\s*/?>\\s*)?([^<]{1,240})"),
            FILE_ITEM = Pattern.compile("(?is)<span\\s+class=\"file-name\"[^>]*>\\s*([^<]{1,220}?)\\s*</span>"),
            EMULATOR = Pattern.compile("(?is)Recommended Emulator:\\s*(.{1,400}?)(?:<br|</div|</p)"),
            DETAIL_SCORE = Pattern.compile("(?is)<span\\b[^>]{0,120}\\bclass=\"[^\"]*\\bscore-value\\b[^\"]*\"[^>]{0,120}>\\s*([0-9]{1,2}(?:\\.[0-9])?)\\s*</span>"),
            DETAIL_DOWNLOAD = Pattern.compile("(?is)<a\\s+href=\"(/download/[^\"]{1,1100})\""),
            COMMENT = Pattern.compile("(?s)<!--.*?-->"),
            MAGNET_BOX = Pattern.compile("<div\\b[^>]{0,8192}\\bclass=\"[^\"]*\\bmagnet-box\\b[^\"]*\"[^>]{0,8192}>"),
            DATA_LINK = Pattern.compile("\\bdata-link=\"([^\"]{1,6144})\""),
            TOKEN = Pattern.compile("/download/[A-Za-z0-9_-]{16,1024}(?:%3[Dd]){0,2}"),
            ENTITY = Pattern.compile("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z]{2,16});"),
            BTIH = Pattern.compile("(?i)urn:btih:([0-9a-f]{40}|[a-z2-7]{32})");
    static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    static boolean picture(String link) {
        return link.startsWith(BASE + "/static/game/") && PICTURE.matcher(link.substring(BASE.length())).matches();
    }
    static boolean screenshot(String link) {
        return link.startsWith(BASE + "/static/game/") && SCREENSHOT.matcher(link.substring(BASE.length())).matches();
    }
    static String unescape(String raw) {
        Matcher m = ENTITY.matcher(raw);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String name = m.group(1), value;
            switch (name.toLowerCase(Locale.ROOT)) {
                case "amp": value = "&"; break;
                case "lt": value = "<"; break;
                case "gt": value = ">"; break;
                case "quot": value = "\""; break;
                case "apos": value = "'"; break;
                case "nbsp": value = " "; break;
                case "ndash": value = "–"; break;
                case "mdash": value = "—"; break;
                case "rsquo": case "lsquo": value = "'"; break;
                case "rdquo": case "ldquo": value = "\""; break;
                case "hellip": value = "…"; break;
                case "eacute": value = "é"; break;
                case "egrave": value = "è"; break;
                case "ecirc": value = "ê"; break;
                case "uuml": value = "ü"; break;
                case "ouml": value = "ö"; break;
                case "auml": value = "ä"; break;
                case "ntilde": value = "ñ"; break;
                case "ccedil": value = "ç"; break;
                case "aacute": value = "á"; break;
                case "iacute": value = "í"; break;
                case "oacute": value = "ó"; break;
                case "uacute": value = "ú"; break;
                case "trade": value = "™"; break;
                case "reg": value = "®"; break;
                case "copy": value = "©"; break;
                case "times": value = "×"; break;
                case "middot": value = "·"; break;
                default:
                    value = m.group();
                    try {
                        int code = name.matches("(?i)#x[0-9a-f]+")
                                ? Integer.parseInt(name.substring(2), 16)
                                : name.startsWith("#") ? Integer.parseInt(name.substring(1)) : -1;
                        if (code >= 32 && code <= 0x10ffff && (code < 0xd800 || code > 0xdfff))
                            value = new String(Character.toChars(code));
                    } catch (NumberFormatException ignored) {
                    }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }
    static String title(String raw) {
        String plain = unescape(raw.replaceAll("(?s)<[^>]*>", "")).replaceAll("\\s+", " ").trim();
        return clean(plain, 100);
    }
    static String plain(String raw) {
        return unescape(raw.replaceAll("(?s)<[^>]*>", " ")).replaceAll("\\s+", " ").trim();
    }
    static long size(String raw) {
        Matcher m = SIZE.matcher(plain(raw));
        if (!m.find())
            return 0;
        String unit = m.group(2).toUpperCase(Locale.ROOT);
        int power = unit.startsWith("K") ? 1 : unit.startsWith("M") ? 2 : unit.startsWith("G") ? 3
                : unit.startsWith("T") ? 4 : unit.startsWith("P") ? 5 : 0;
        double factor = Math.pow(unit.contains("I") ? 1024 : 1000, power);
        try {
            long bytes = Math.round(Double.parseDouble(m.group(1).replace(',', '.')) * factor);
            return bytes > 0 && bytes <= Files.MAX ? bytes : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }
    static final class Page {
        final List<Game> games = new ArrayList<>();
        boolean next;
    }
    static List<Offer> parse(String html) {
        List<Offer> offers = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        // Parse each card separately. A broken footer can never borrow the following game's URL.
        int start = html.indexOf("<div class=\"card\"");
        for (int i = 0; start >= 0 && i < 80 && offers.size() < MAX_RESULTS; i++) {
            int end = html.indexOf("<div class=\"card\"", start + 1);
            String card = html.substring(start, Math.min(start + 12000, end < 0 ? html.length() : end));
            start = end;
            Matcher m = HEADING.matcher(card);
            if (!m.find())
                continue;
            String platform = m.group(1), slug = m.group(2), name = title(m.group(3));
            String system = PLATFORMS.get(platform);
            String identity = platform + "/" + slug;
            if (system == null || slug.contains("..") || name.isEmpty()
                    || name.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*") || !seen.add(identity))
                continue;
            String body = card.substring(m.end());
            if (m.find())
                continue;
            Matcher footer = FOOTER.matcher(body);
            String path = footer.find() ? unescape(footer.group(1)) : "";
            if (!TOKEN.matcher(path).matches() || footer.find())
                path = "";
            Matcher art = COVER.matcher(card);
            String cover = art.find() && identity.equals(art.group(1)) && PICTURE.matcher(art.group(2)).matches()
                    ? BASE + art.group(2) : "";
            String bodyPlain = plain(body);
            Matcher date = DATE.matcher(bodyPlain);
            Matcher score = SCORE.matcher(bodyPlain);
            offers.add(new Offer(name, system, path, identity, cover,
                    date.find() ? date.group(1) : "", score.find() ? score.group(1) : "", size(body)));
        }
        return offers;
    }
    static String detailField(String raw) {
        if (raw == null)
            return "";
        String value = unescape(raw).replace(" / ", " · ").replace("/", " · ").replaceAll("\\s+", " ").trim();
        if (value.isEmpty() || value.matches("(?i).*(?:https?://|magnet:|apikey=|token=|password=).*"))
            return "";
        return clean(value, 80);
    }
    static String panelAfter(String cleaned, String heading, int maxLen) {
        Matcher hm = Pattern.compile("(?is)<h[2-5][^>]*>\\s*" + Pattern.quote(heading) + "\\s*</h[2-5]>").matcher(cleaned);
        if (!hm.find())
            return "";
        int h = hm.end();
        int body = cleaned.indexOf("panel-body", h);
        if (body < 0 || body - h > 800)
            return "";
        int open = cleaned.indexOf('>', body);
        if (open < 0)
            return "";
        int next = cleaned.indexOf("panel panel-default", open + 1);
        int end = next > open ? Math.min(next, open + 1 + maxLen) : Math.min(cleaned.length(), open + 1 + maxLen);
        return cleaned.substring(open + 1, end);
    }
    /** Parses public sections of a /game/... page; comments are stripped first. */
    static Details parseDetails(String html) {
        if (html == null || html.isEmpty())
            return new Details("", "", "", "", "", "");
        String cleaned = COMMENT.matcher(html).replaceAll("");
        Matcher panel = DETAIL_PANEL.matcher(cleaned);
        if (!panel.find())
            return new Details("", "", "", "", "", "");
        String section = panel.group(1);
        int nextPanel = section.indexOf("panel panel-default");
        if (nextPanel > 0)
            section = section.substring(0, nextPanel);
        String genre = "", developer = "", publisher = "", date = "", score = "", download = "";
        Matcher field = DETAIL_FIELD.matcher(section);
        while (field.find()) {
            String key = field.group(1).toLowerCase(Locale.ROOT);
            String value = detailField(field.group(2));
            switch (key) {
                case "genre": if (genre.isEmpty()) genre = value; break;
                case "developer": if (developer.isEmpty()) developer = value; break;
                case "publisher": if (publisher.isEmpty()) publisher = value; break;
                case "release date":
                    if (date.isEmpty() && value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
                        date = value;
                    break;
            }
        }
        Matcher sc = DETAIL_SCORE.matcher(section);
        if (sc.find())
            score = sc.group(1);
        Matcher dl = DETAIL_DOWNLOAD.matcher(section);
        if (dl.find()) {
            String path = unescape(dl.group(1));
            if (TOKEN.matcher(path).matches() && !dl.find())
                download = path;
        }
        String region = "", torrentName = "", languages = "", revision = "", emulator = "";
        long bytes = 0;
        List<String> files = new ArrayList<>();
        // room for every file of a package: the downloads of updates and DLC come from this list
        String filesPanel = panelAfter(cleaned, "Game Files Information", 128000);
        if (!filesPanel.isEmpty()) {
            Matcher fm = FILES_FIELD.matcher(filesPanel);
            while (fm.find()) {
                String k = fm.group(1).toLowerCase(Locale.ROOT);
                String v = unescape(fm.group(2)).replaceAll("\\s+", " ").trim();
                if (v.isEmpty() || v.matches("(?i).*(?:https?://|magnet:|apikey=|token=|password=).*"))
                    continue;
                if (k.equals("torrent name") && torrentName.isEmpty())
                    torrentName = clean(v, 160);
                else if (k.equals("region") && region.isEmpty())
                    region = clean(v, 40);
                else if (k.equals("files size") && bytes == 0)
                    bytes = size("Size: " + v);
            }
            if (!torrentName.isEmpty()) {
                Matcher lang = Guide.LANGUAGE.matcher(torrentName);
                if (lang.find())
                    languages = lang.group().replace("(", "").replace(")", "").replace(",", ", ");
                Matcher rev = Guide.RELEASE.matcher(torrentName);
                if (rev.find())
                    revision = clean(rev.group(1), 24);
            }
            Matcher fi = FILE_ITEM.matcher(filesPanel);
            while (fi.find() && files.size() < 256) {
                String f = clean(unescape(fi.group(1)).replaceAll("\\s+", " ").trim(), 180);
                if (!f.isEmpty() && !f.contains("..") && !f.contains("://")
                        && !f.toLowerCase(Locale.ROOT).contains("magnet:"))
                    files.add(f);
            }
        }
        String howPanel = panelAfter(cleaned, "How to Play", 4000);
        if (!howPanel.isEmpty()) {
            Matcher em = EMULATOR.matcher(howPanel);
            if (em.find()) {
                String e = clean(plain(em.group(1)).replaceAll("\\s+([,.;:])", "$1")
                        .replaceAll("\\s*[.,;]+\\s*$", ""), 110);
                if (!e.isEmpty() && !e.contains("://") && !e.toLowerCase(Locale.ROOT).contains("magnet:"))
                    emulator = e;
            }
        }
        // the front first; the source has the backs, the discs and the booklets in between
        Map<String, String> hoezen = platen(panelAfter(cleaned, "Covers", 16000), PICTURE), soort = new HashMap<>();
        List<String> covers = new ArrayList<>();
        for (Map.Entry<String, String> e : hoezen.entrySet()) {
            String wat = Fotos.soort(e.getValue());
            if (!wat.isEmpty())
                soort.put(e.getKey(), wat);
            if (picture(e.getKey()) && (!wat.isEmpty() || e.getValue().isEmpty()))
                covers.add(e.getKey());
        }
        covers.sort(Comparator.comparingInt(u -> Fotos.VOOR.equals(soort.get(u)) ? 0
                : Fotos.ACHTER.equals(soort.get(u)) ? 2 : Fotos.SPEL.equals(soort.get(u)) ? 3 : 1));
        // the game itself first; the title and the menus only fill what is left
        Map<String, String> schermen = platen(panelAfter(cleaned, "Screenshots", 40000), SCREENSHOT);
        List<String> screenshots = new ArrayList<>(schermen.keySet());
        screenshots.removeIf(u -> !screenshot(u));
        screenshots.sort(Comparator.comparingInt(u -> Fotos.spelend(schermen.get(u)) ? 0 : 1));
        List<Offer> related = new ArrayList<>();
        int relIdx = cleaned.indexOf("class=\"related-games-heading");
        if (relIdx < 0)
            relIdx = cleaned.indexOf(">You May Also Like<");
        if (relIdx >= 0) {
            String relArea = cleaned.substring(relIdx, Math.min(cleaned.length(), relIdx + 30000));
            Set<String> seenRel = new HashSet<>();
            int start = relArea.indexOf("<div class=\"card\"");
            for (int i = 0; start >= 0 && i < 12 && related.size() < 8; i++) {
                int end = relArea.indexOf("<div class=\"card\"", start + 1);
                String card = relArea.substring(start, Math.min(start + 6000, end < 0 ? relArea.length() : end));
                start = end;
                Matcher m = RELATED_HEADING.matcher(card);
                if (!m.find())
                    continue;
                String platform = m.group(1), slug = m.group(2), name = title(m.group(3));
                String system = PLATFORMS.get(platform);
                String identity = platform + "/" + slug;
                if (system == null || slug.contains("..") || name.isEmpty()
                        || name.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*") || !seenRel.add(identity))
                    continue;
                Matcher art = COVER.matcher(card);
                String cover = art.find() && identity.equals(art.group(1)) && PICTURE.matcher(art.group(2)).matches()
                        ? BASE + art.group(2) : "";
                related.add(new Offer(name, system, "", identity, cover, "", "", 0));
            }
        }
        Details uit = new Details(genre, developer, publisher, score, date, download,
                region, torrentName, languages, revision, emulator, bytes, files,
                covers.subList(0, Math.min(6, covers.size())), screenshots.subList(0, Math.min(8, screenshots.size())), related);
        uit.soort.putAll(soort);
        String story = verhaal(html);
        uit.overview = clean(story.replaceAll("\\s+", " ").trim(), 600);
        uit.thema = Decor.thema(genre, story + " " + String.join(" ", schermen.values()));
        return uit;
    }
    /** What the source writes about the game. Its page carries that text, but keeps it out of sight. */
    private static String verhaal(String html) {
        int van = html.indexOf("Game description"), tot = van < 0 ? -1 : html.indexOf("How to Play", van);
        return tot < 0 ? "" : unescape(html.substring(van + 16, Math.min(tot, van + 8000)).replaceAll("<!--|-->|<[^>]{0,300}>", " "));
    }
    /** The pictures in a panel in their own order, each with the words the source wrote with it. */
    private static Map<String, String> platen(String paneel, Pattern adres) {
        Map<String, String> uit = new LinkedHashMap<>();
        Matcher plaat = adres.matcher(paneel);
        while (plaat.find() && uit.size() < 60) {
            int eind = paneel.indexOf('>', plaat.end());
            Matcher woorden = BIJSCHRIFT.matcher(paneel.substring(plaat.end(), eind < 0 ? paneel.length() : eind));
            uit.putIfAbsent(BASE + plaat.group(), woorden.find() ? unescape(woorden.group(1)).trim() : "");
        }
        return uit;
    }
    static Details details(Net net, Offer offer) throws Exception {
        require(offer != null, "Onbekende uitgave.");
        Details parsed = parseDetails(get(net, gameUrl(offer.identity)));
        offer.details = parsed;
        if (!parsed.download.isEmpty())
            offer.freshDownload = parsed.download;
        return parsed;
    }
    static void applyDetails(Game game, Details d) {
        if (game == null || d == null || game.blue == null)
            return;
        String author = !d.developer.isEmpty() ? d.developer : d.publisher;
        if (!author.isEmpty())
            game.author = author;
        if (!d.genre.isEmpty())
            game.genre = d.genre;
        if (game.region.equals("—") && !d.region.isEmpty())
            game.region = d.region;
        if (game.language.equals("—") && !d.languages.isEmpty())
            game.language = d.languages;
        if (game.version.isEmpty() && !d.revision.isEmpty())
            game.version = d.revision;
        if (game.bytes <= 0 && d.bytes > 0)
            game.bytes = d.bytes;
        if (game.file.isEmpty() && d.files.size() == 1)
            game.file = d.files.get(0);
        // the front, never the back or the disc
        if (game.picture.isEmpty() && !d.covers.isEmpty()
                && Fotos.VOOR.equals(d.soort.getOrDefault(d.covers.get(0), Fotos.VOOR)))
            game.picture = d.covers.get(0);
        List<String> parts = new ArrayList<>();
        if (!d.genre.isEmpty())
            parts.add(d.genre);
        String score = !d.score.isEmpty() ? d.score : game.blue.score;
        if (!score.isEmpty())
            parts.add(formatScore(score));
        if (!d.publisher.isEmpty() && !d.publisher.equalsIgnoreCase(author))
            parts.add("Uitgever: " + d.publisher);
        String date = !d.date.isEmpty() ? d.date : game.blue.date;
        String when = formatDate(date);
        if (!when.isEmpty())
            parts.add(when);
        if (!parts.isEmpty())
            game.description = String.join("   ·   ", parts);
    }
    static String hexHash(String value) {
        String id = value.toUpperCase(Locale.ROOT);
        if (id.matches("[0-9A-F]{40}"))
            return id.toLowerCase(Locale.ROOT);
        byte[] out = new byte[20];
        int buffer = 0, bits = 0, at = 0;
        for (char c : id.toCharArray()) {
            int v = ALPHABET.indexOf(c);
            if (v < 0)
                return "";
            buffer = (buffer << 5) | v;
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                if (at >= out.length)
                    return "";
                out[at++] = (byte) ((buffer >> bits) & 255);
            }
        }
        if (at != out.length)
            return "";
        StringBuilder hex = new StringBuilder();
        for (byte b : out) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
        return hex.toString();
    }
    /** Keep one validated BTIH. Drop trackers, display names, passkeys, webseeds and unrecognised fields. */
    static String magnet(String raw) throws Exception {
        require(raw != null && raw.length() <= 8192 && raw.regionMatches(true, 0, "magnet:?", 0, 8),
                "BlueRoms gaf een ongeldige magnet.");
        String query = raw.substring(8);
        int fragment = query.indexOf('#');
        if (fragment >= 0)
            query = query.substring(0, fragment);
        String hash = "";
        for (String param : query.split("&")) {
            int eq = param.indexOf('=');
            if (eq <= 0)
                continue;
            String key = param.substring(0, eq).toLowerCase(Locale.ROOT), value = param.substring(eq + 1);
            if ("xt".equals(key)) {
                Matcher m = BTIH.matcher(value);
                if (m.matches()) {
                    String found = hexHash(m.group(1));
                    require(!found.isEmpty() && (hash.isEmpty() || hash.equals(found)),
                            "BlueRoms gaf een ongeldige magnet.");
                    hash = found;
                }
            }
        }
        require(!hash.isEmpty(), "BlueRoms gaf een ongeldige magnet.");
        return "magnet:?xt=urn:btih:" + hash;
    }
    static String pageMagnet(String html) throws Exception {
        Matcher box = MAGNET_BOX.matcher(html);
        require(box.find(), "BlueRoms-downloadpagina bevat geen magnet.");
        String tag = box.group(), encoded = null;
        require(!box.find(), "Meerdere magnets. Kies een andere uitgave.");
        if (tag.length() <= 8192) {
            Matcher attr = DATA_LINK.matcher(tag);
            if (attr.find())
                encoded = unescape(attr.group(1)).replaceAll("\\s+", "");
        }
        require(encoded != null && encoded.length() >= 20 && encoded.length() <= 6144
                        && encoded.matches("[A-Za-z0-9+/_=-]+"),
                "BlueRoms-downloadpagina bevat geen bruikbare magnet.");
        while (encoded.length() % 4 != 0) encoded += "=";
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException standard) {
            try {
                decoded = Base64.getUrlDecoder().decode(encoded);
            } catch (IllegalArgumentException urlSafe) {
                throw new Problem("BlueRoms-downloadpagina bevat geen bruikbare magnet.");
            }
        }
        require(decoded.length > 8 && decoded.length <= 6144, "BlueRoms gaf een ongeldige magnet.");
        return magnet(new String(decoded, StandardCharsets.UTF_8));
    }
    static String get(Net net, String url) throws Exception {
        String path = url.startsWith(BASE) ? url.substring(BASE.length()) : "";
        boolean search = path.startsWith("/search?");
        boolean game = path.startsWith("/game/") && GAME_PATH.matcher(path).matches();
        boolean download = path.startsWith("/download/") && TOKEN.matcher(path).matches();
        require(search || game || download, "Onverwacht bronadres.");
        try (Reply r = net.transport.send(https(url), null, null, null)) {
            require(r.status == 200 && r.location == null && "text/html".equals(r.type) && r.size <= MAX_READ,
                    "BlueRoms is niet bereikbaar. Probeer het later opnieuw.");
            return new String(read(r.in, MAX_READ), StandardCharsets.UTF_8);
        }
    }
    /** A single player action opens its selected public link, never a catalogue crawl.
     * On an expired token, refresh once via the public /game/ page. Never contact a tracker or save magnets. */
    static String selected(Net net, Game game) throws Exception {
        Offer offer = game.blue;
        require(!game.offline && offer != null && offer.canRequest() && playable(game.system)
                        && NAME.equals(game.source) && offer.system.equals(game.system)
                        && offer.title.equals(game.title) && game.ref == null && game.indexer == null
                        && game.link.isEmpty(),
                "De uitgave is niet beschikbaar. Ververs de lijst.");
        String firstPath = offer.activeDownload();
        String link;
        try {
            link = pageMagnet(get(net, BASE + firstPath));
        } catch (Exception firstError) {
            Details fresh;
            try {
                fresh = details(net, offer);
            } catch (Exception ignored) {
                throw firstError;
            }
            if (fresh.download.isEmpty() || fresh.download.equals(firstPath))
                throw firstError;
            link = pageMagnet(get(net, BASE + fresh.download));
        }
        require(Box.magnet(link), "Geen bruikbare magnet.");
        return link;
    }
    static Page browse(Net net, String rawQuery, String scope, int page) throws Exception {
        String terms = query(rawQuery);
        Page result = new Page();
        if (scope != null && !scope.isEmpty() && !supported(scope)
                || terms.isEmpty() && rawQuery != null && !rawQuery.trim().isEmpty())
            return result;
        String html = get(net, searchUrl(terms, scope, page));
        List<Offer> parsed = parse(html);
        for (Offer item : parsed) {
            if (scope == null || scope.isEmpty() || scope.equals(item.system))
                result.games.add(item.game());
        }
        if (parsed.isEmpty() && ((terms.isEmpty() && page == 1) || html.contains("class=\"card-title")))
            throw new Problem("Geen geldige spellenlijst van BlueRoms. Probeer het later opnieuw.");
        result.next = !parsed.isEmpty() && page < 10000
                && html.contains("href=\"/search?page=" + (page + 1) + "&");
        return result;
    }
    /** Browse across the user's visible supported systems so page 1 is never accidentally emptied by hidden platforms. */
    static Page browseMany(Net net, String rawQuery, List<String> systems, int page, ExecutorService pool)
            throws Exception {
        String terms = query(rawQuery);
        Page combined = new Page();
        if (terms.isEmpty() && rawQuery != null && !rawQuery.trim().isEmpty())
            return combined;
        List<String> targets = new ArrayList<>();
        Set<String> allowed = new LinkedHashSet<>();
        for (String code : systems)
            if (supported(code) && allowed.add(code))
                targets.add(code);
        if (targets.isEmpty())
            return combined;
        if (targets.size() == 1)
            return browse(net, rawQuery, targets.get(0), page);
        if (targets.size() <= 6) {
            List<Page> pages = new ArrayList<>();
            Exception firstError = null;
            if (net.transport == Net.HTTPS && pool != null && !pool.isShutdown()) {
                List<Future<Page>> futures = new ArrayList<>();
                for (String code : targets)
                    futures.add(pool.submit(() -> browse(net, rawQuery, code, page)));
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16);
                for (Future<Page> future : futures) {
                    try {
                        long rem = Math.max(1L, deadline - System.nanoTime());
                        pages.add(future.get(rem, TimeUnit.NANOSECONDS));
                    } catch (ExecutionException e) {
                        if (firstError == null)
                            firstError = e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
                    } catch (InterruptedException e) {
                        for (Future<Page> f : futures)
                            f.cancel(true);
                        Thread.currentThread().interrupt();
                        if (firstError == null)
                            firstError = e;
                        break;
                    } catch (Exception e) {
                        future.cancel(true);
                        if (firstError == null)
                            firstError = e;
                    }
                }
            } else {
                for (String code : targets) {
                    try {
                        pages.add(browse(net, rawQuery, code, page));
                    } catch (Exception e) {
                        if (firstError == null)
                            firstError = e;
                    }
                }
            }
            if (pages.isEmpty())
                throw firstError != null ? firstError
                        : new Problem("BlueRoms is niet bereikbaar. Probeer het later opnieuw.");
            Set<String> seen = new HashSet<>();
            int maxLen = 0;
            for (Page p : pages) {
                combined.next |= p.next;
                maxLen = Math.max(maxLen, p.games.size());
            }
            for (int row = 0; row < maxLen; row++) {
                for (Page p : pages) {
                    if (row < p.games.size()) {
                        Game g = p.games.get(row);
                        if (g.blue == null || seen.add(g.blue.identity))
                            combined.games.add(g);
                    }
                }
            }
            return combined;
        }
        Page all = browse(net, rawQuery, "", page);
        for (Game g : all.games)
            if (allowed.contains(g.system))
                combined.games.add(g);
        combined.next = all.next;
        if (!all.games.isEmpty() && combined.games.isEmpty())
            return browseMany(net, rawQuery, targets.subList(0, Math.min(4, targets.size())), page, pool);
        return combined;
    }
    static List<Game> fetch(Net net, String rawQuery, String scope) throws Exception {
        return query(rawQuery).isEmpty() ? Collections.emptyList() : browse(net, rawQuery, scope, 1).games;
    }
}
