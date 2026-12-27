package nl.duodeck;

import java.io.InterruptedIOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;

/**
 * MDK Arcade (https://mdk.cab/) — open, zero-CAPTCHA MAME arcade ROM repository
 * with server-side search, cached letter browsing, screenshots, and direct HTTP 206 .zip/.7z downloads.
 */
final class MdkArcade {
    static final String TYPE = "mdk";
    static final String ID = TYPE + ":";
    static final String NAME = "MDK Arcade";
    static final String HOST = "mdk.cab";
    static final String BASE = "https://" + HOST;
    static final String REFERER = "";
    static final int MAX_STREAMS = 2;
    static final String DESC = "Open MAME arcade-archief met directe ZIP/7Z-downloads en screenshots.";

    private static final int MAX_HTML_READ = 1024 * 1024;
    private static final int MAX_CACHE_ENTRIES = 8;
    private static final long CACHE_TTL_MS = 15L * 60L * 1000L;
    private static final String[] LETTERS = {
            "s", "m", "p", "d", "c", "a", "b", "f", "g", "k", "t", "r", "w",
            "e", "h", "i", "j", "l", "n", "o", "q", "u", "v", "x", "y", "z", "1"
    };

    private static final Pattern DETAILS_CARD = Pattern.compile(
            "(?is)<details\\b[^>]*\\bdata-name=\"([A-Za-z0-9_.-]{1,40})\"[^>]*>(.*?)</details>");
    private static final Pattern SUMMARY_TAG = Pattern.compile("(?is)<summary[^>]*>(.*?)</summary>");
    private static final Pattern SNAP_IMG = Pattern.compile("(?is)<img\\b[^>]*\\bsrc\\s*=\\s*\"(/img/snap/[^\"]+)\"");
    private static final Pattern GENRE_ROW = Pattern.compile("(?is)<td>Genre</td>\\s*<td>([^<]+)</td>");
    private static final Pattern MDK_DL_LINK = Pattern.compile(
            "(?is)href\\s*=\\s*\"(/download/(split|full|standalone)/([A-Za-z0-9_.%-]+\\.(?:zip|7z)))\"");

    private static final Map<String, Long> LETTER_AT = new HashMap<>();
    static final class Listing {
        final List<RomSources.Offer> offers;
        final boolean next;
        Listing(List<RomSources.Offer> offers, boolean next) {
            this.offers = Collections.unmodifiableList(offers);
            this.next = next;
        }
    }

    private static final Map<String, Listing> LETTER_CACHE =
            new LinkedHashMap<String, Listing>(12, 0.75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Listing> eldest) {
                    if (size() > MAX_CACHE_ENTRIES) {
                        LETTER_AT.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            };
    private MdkArcade() {
    }

    static boolean isApiHost(String host) {
        if (host == null || host.isEmpty())
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return HOST.equals(h) || ("www." + HOST).equals(h);
    }

    static boolean isDownloadHost(String host) {
        return isApiHost(host);
    }

    static String hostFamily(String host) {
        return isDownloadHost(host) ? HOST : "";
    }

    static boolean picture(String url) {
        if (url == null || url.isEmpty())
            return false;
        try {
            URI u = Net.https(url);
            if (!isApiHost(u.getHost()) || u.getRawQuery() != null)
                return false;
            String p = u.getRawPath();
            return p != null && p.startsWith("/img/snap/") && isSafeRelativePath(p)
                    && p.matches("(?i)/img/snap/[A-Za-z0-9_.%-]{1,120}\\.(?:png|jpe?g|webp|gif)");
        } catch (Exception ignored) {
            return false;
        }
    }

    static boolean supported(String system) {
        return "MAME".equals(Systems.canonical(system)) && Systems.hasFolder("MAME");
    }

    static int supportedCount() {
        return 1;
    }

    static void trimCache() {
        synchronized (LETTER_CACHE) {
            LETTER_CACHE.clear();
            LETTER_AT.clear();
        }
    }

    private static void checkCancelled(AtomicBoolean cancelFlag) throws InterruptedIOException {
        AtomicBoolean eff = cancelFlag != null ? cancelFlag : Net.currentCancel();
        if (Thread.currentThread().isInterrupted() || (eff != null && eff.get()))
            throw new InterruptedIOException();
    }

    private static boolean isJunk(String rawName) {
        if (rawName == null || rawName.trim().isEmpty())
            return true;
        String low = rawName.toLowerCase(Locale.ROOT);
        return low.contains("[bios]") || low.contains("(bios)") || low.startsWith("bios ")
                || low.endsWith(" bios") || low.contains(" bios)") || low.contains(" bios]")
                || low.contains("[device]");
    }

    private static boolean isSafeRelativePath(String path) {
        if (path == null || !path.startsWith("/") || path.contains("..") || path.contains("\\"))
            return false;
        String low = path.toLowerCase(Locale.ROOT);
        if (low.matches(".*%(?:00|0a|0d|2e|5c).*"))
            return false;
        try {
            String dec = Net.decodePercent(path);
            return !dec.contains("..") && !dec.contains("\\");
        } catch (Exception ignored) {
            return false;
        }
    }

    static List<RomSources.Offer> parseList(String html) {
        if (html == null || html.isEmpty())
            return Collections.emptyList();
        List<RomSources.Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher dm = DETAILS_CARD.matcher(html);
        while (dm.find() && out.size() < 200) {
            String shortName = dm.group(1).trim();
            String block = dm.group(2);
            if (shortName.isEmpty() || !seen.add(shortName.toLowerCase(Locale.ROOT)))
                continue;
            Matcher sm = SUMMARY_TAG.matcher(block);
            String rawTitle = sm.find() ? RomText.title(sm.group(1)) : shortName;
            if (rawTitle.isEmpty() || isJunk(rawTitle) || isJunk(shortName))
                continue;
            String cover = "";
            Matcher im = SNAP_IMG.matcher(block);
            if (im.find()) {
                String cand = BASE + im.group(1);
                if (picture(cand))
                    cover = cand;
            }
            String genre = "";
            Matcher gm = GENRE_ROW.matcher(block);
            if (gm.find()) {
                String g = RomText.plain(gm.group(1));
                if (!"N/A".equalsIgnoreCase(g))
                    genre = Catalog.clean(g, 40);
            }
            String region = Guide.parseRegion(rawTitle);
            String desc = "MAME" + (genre.isEmpty() ? "" : " · " + genre);
            out.add(new RomSources.Offer(TYPE, rawTitle, "MAME", shortName, "", 0L,
                    shortName + ".zip", cover, region, genre, desc, "", "", ""));
        }
        return out;
    }

    /** Picks the exact game ROM archive (preferring split .zip, then standalone/full .7z), ignoring BIOS/artwork. */
    static String parseDownloadUrl(String html, String shortName) {
        if (html == null || html.isEmpty() || shortName == null || shortName.isEmpty())
            return "";
        String wantZip = (shortName + ".zip").toLowerCase(Locale.ROOT);
        String want7z = (shortName + ".7z").toLowerCase(Locale.ROOT);
        String splitMatch = "", fullMatch = "", standaloneMatch = "", anyMatch = "";
        Matcher m = MDK_DL_LINK.matcher(html);
        while (m.find()) {
            String rel = m.group(1);
            String kind = m.group(2).toLowerCase(Locale.ROOT);
            String fn = m.group(3).toLowerCase(Locale.ROOT);
            if (!isSafeRelativePath(rel))
                continue;
            if (!fn.equals(wantZip) && !fn.equals(want7z))
                continue;
            if ("split".equals(kind) && splitMatch.isEmpty())
                splitMatch = BASE + rel;
            else if ("full".equals(kind) && fullMatch.isEmpty())
                fullMatch = BASE + rel;
            else if ("standalone".equals(kind) && standaloneMatch.isEmpty())
                standaloneMatch = BASE + rel;
            if (anyMatch.isEmpty())
                anyMatch = BASE + rel;
        }
        if (!splitMatch.isEmpty())
            return splitMatch;
        if (!standaloneMatch.isEmpty())
            return standaloneMatch;
        if (!fullMatch.isEmpty())
            return fullMatch;
        return anyMatch;
    }

    static List<RomSources.Offer> search(Net net, String query, String scope, int page) throws Exception {
        return search(net, query, scope, page, Net.currentCancel());
    }

    static List<RomSources.Offer> search(Net net, String query, String scope, int page,
            AtomicBoolean cancelFlag) throws Exception {
        checkCancelled(cancelFlag);
        if (page < 1)
            page = 1;
        String canonScope = scope == null || scope.isEmpty() ? null : Systems.canonical(scope);
        if (canonScope != null && !"MAME".equals(canonScope))
            return Collections.emptyList();
        String q = query == null ? "" : query.trim();
        Web web = new Web(net, Net.USER_AGENT, MdkArcade::isApiHost, cancelFlag);
        if (!q.isEmpty()) {
            if (page > 1)
                return Collections.emptyList();
            String form = "search=" + RomText.form(q) + "&what=description&year=&genre=&show=originals";
            Web.Response r = web.postForm(BASE + "/search.php", form, BASE + "/", MAX_HTML_READ);
            Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
            List<RomSources.Offer> hits = new ArrayList<>(parseList(r.body));
            if (hits.isEmpty() && q.matches("(?i)[a-z0-9_]{2,16}")) {
                String formName = "search=" + RomText.form(q) + "&what=name&year=&genre=&show=";
                Web.Response r2 = web.postForm(BASE + "/search.php", formName, BASE + "/", MAX_HTML_READ);
                if (r2.status == 200)
                    hits.addAll(parseList(r2.body));
            }
            return hits.size() > 80 ? hits.subList(0, 80) : hits;
        }
        return new ArrayList<>(browse(net, page, 0, cancelFlag).offers);
    }

    static int sections() {
        return LETTERS.length;
    }

    static Listing browse(Net net, int section, int offset, AtomicBoolean cancel) throws Exception {
        checkCancelled(cancel);
        if (section < 1 || section > LETTERS.length || offset < 0 || offset > 999)
            return new Listing(Collections.emptyList(), false);
        String letter = LETTERS[section - 1];
        String key = letter + (offset == 0 ? "" : "/" + (offset + 1));
        synchronized (LETTER_CACHE) {
            Long at = LETTER_AT.get(key);
            if (!net.fresh && at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && LETTER_CACHE.containsKey(key))
                return LETTER_CACHE.get(key);
        }
        Web web = new Web(net, Net.USER_AGENT, MdkArcade::isApiHost, cancel);
        Web.Response r = web.get(BASE + "/browse/" + key, BASE + "/", MAX_HTML_READ);
        Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
        String next = "/browse/" + letter + "/" + (offset + 2);
        Listing result = new Listing(parseList(r.body), r.body.contains("href=\"" + next + "\"")
                        || r.body.contains("href='" + next + "'"));
        Net.require(!result.offers.isEmpty() || r.body.contains("games starting with"),
                "Onleesbare spellenlijst van " + NAME + ".");
        checkCancelled(cancel);
        if (!result.offers.isEmpty()) {
            synchronized (LETTER_CACHE) {
                LETTER_CACHE.put(key, result);
                LETTER_AT.put(key, System.currentTimeMillis());
            }
        }
        return result;
    }

    static String resolveDownload(Net net, Catalog.Game game) throws Exception {
        return resolveDownload(net, game, Net.currentCancel());
    }

    static String resolveDownload(Net net, Catalog.Game game, AtomicBoolean cancelFlag) throws Exception {
        checkCancelled(cancelFlag);
        RomSources.Offer o = game == null ? null : game.offer;
        Net.require(o != null && o.key != null && o.key.matches("[A-Za-z0-9_.-]{1,40}"),
                "Geen geldig MAME-spel voor MDK Arcade.");
        Web web = new Web(net, Net.USER_AGENT, MdkArcade::isApiHost, cancelFlag);
        Web.Response r = web.get(BASE + "/game/" + o.key, BASE + "/", MAX_HTML_READ);
        Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
        String dlUrl = parseDownloadUrl(r.body, o.key);
        Net.require(!dlUrl.isEmpty(), "Geen downloadbestand gevonden op MDK Arcade.");
        URI u = Net.https(dlUrl);
        Net.require(isDownloadHost(u.getHost()) && isSafeRelativePath(u.getRawPath()),
                "Downloadhost niet toegestaan voor MDK Arcade: " + u.getHost());
        String fn = RomText.safeFileFromUrl(dlUrl);
        Net.require(!fn.isEmpty() && Files.supported(fn), "Niet-ondersteund bestandsformaat.");
        if (game.file == null || game.file.isEmpty())
            game.file = fn;
        return u.toString();
    }
}
