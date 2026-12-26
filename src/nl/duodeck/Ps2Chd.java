package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;
import org.json.*;

/**
 * Live browse/search on PS2 CHD (PlayStation 2 archive in compact ready-to-play .chd format).
 * Uses strict host validation, zero anti-bot bypasses, and lazy direct HTTPS .chd resolution
 * exclusively when the user explicitly confirms a download.
 */
final class Ps2Chd {
    static final String TYPE = "ps2chd", ID = TYPE + ":", NAME = "PS2 CHD",
            BASE = "https://ps2chd.com", DL_HOST = "download.ps2chd.com";
    static final String DESC = "PlayStation 2 in compact CHD-formaat (direct speelbaar).";
    static final int MAX_RESULTS = 48, MAX_READ = 2 * MB;
    private static final int MAX_CACHED_LETTERS = 6;
    private static final long CACHE_TTL_MS = 15L * 60L * 1000L;
    private static final Map<String, Long> CACHED_AT = new HashMap<>();
    private static final Map<String, List<Offer>> LETTER_CACHE =
            new LinkedHashMap<String, List<Offer>>(8, .75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Offer>> eldest) {
                    if (size() > MAX_CACHED_LETTERS) {
                        CACHED_AT.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            };
    private static final ConcurrentHashMap<String, Object> LETTER_LOCKS = new ConcurrentHashMap<>();
    private static final ExecutorService LETTER_POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Ps2ChdLetter");
        t.setDaemon(true);
        return t;
    });

    static void trimCache() {
        synchronized (LETTER_CACHE) {
            LETTER_CACHE.clear();
            CACHED_AT.clear();
        }
    }

    static boolean isApiHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return "ps2chd.com".equals(h) || "www.ps2chd.com".equals(h);
    }
    static boolean isDownloadHost(String host) {
        return host != null && DL_HOST.equalsIgnoreCase(host);
    }

    static boolean is(String type) {
        return TYPE.equals(type);
    }
    static boolean is(Source source) {
        return source != null && is(source.type);
    }
    static Source source() throws Exception {
        return new Source(new JSONObject().put("type", TYPE).put("name", NAME));
    }
    static boolean supported(String system) {
        return "PS2".equals(system) && Systems.hasFolder("PS2");
    }
    static boolean picture(String link) {
        if (link == null || !link.startsWith(BASE + "/output/"))
            return false;
        String tail = link.substring(BASE.length());
        if (tail.contains("..") || tail.contains("\\") || tail.contains("?")
                || tail.matches("(?i).*%(?:2e|2f|5c).*"))
            return false;
        try {
            String dec = decodePercent(tail);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
        } catch (Exception bad) {
            return false;
        }
        return tail.matches("(?i)/output/[A-Za-z0-9_.%()+'!&~$@/-]{1,260}\\.(?:png|jpe?g|webp|gif)");
    }

    static String formatGenre(String slug) {
        return RomText.niceSlug(slug);
    }

    static final class Offer {
        final String title, genreSlug, genre, slug, cover;
        final long bytes;
        Offer(String title, String genreSlug, String slug, String cover, long bytes) {
            this.title = title;
            this.genreSlug = genreSlug == null ? "" : genreSlug;
            this.genre = formatGenre(this.genreSlug);
            this.slug = slug;
            this.cover = cover == null ? "" : cover;
            this.bytes = bytes;
        }
        String identity() {
            return genreSlug + "/" + slug;
        }
        Game game() {
            Game g = new Game(title, "PS2", NAME);
            g.ps2chd = this;
            g.bytes = bytes;
            g.file = slug + ".chd";
            g.picture = cover;
            g.genre = genre;
            g.description = (genre.isEmpty() ? "" : genre + " · ") + "CHD · PlayStation 2";
            g.offer = new RomSources.Offer(TYPE, title, "PS2", identity(), "", bytes, g.file, cover,
                    "—", genre, g.description, "", "", "");
            return g;
        }
    }

    static final Pattern CARD = Pattern.compile("(?s)<article class=\"gcard\">(.*?)</article>"),
            HREF = Pattern.compile("href=\"https://ps2chd\\.com/([a-z0-9-]+)/([a-z0-9-]+)\""),
            IMG = Pattern.compile("<img[^>]+src=\"(https://ps2chd\\.com/output/[^\"]{1,220}\\.(?:png|jpe?g|webp|gif))\""),
            SIZE = Pattern.compile("<span class=\"size\">([0-9]+(?:\\.[0-9]+)?)\\s*(GB|MB)</span>",
                    Pattern.CASE_INSENSITIVE),
            TITLE = Pattern.compile("(?s)<h3 class=\"gt\">([^<]{1,180})</h3>"),
            DIRECT_DL = Pattern.compile("(https://download\\.ps2chd\\.com/[^\"'<>]{1,500}\\.chd)",
                    Pattern.CASE_INSENSITIVE);

    static long parseBytes(String block) {
        Matcher m = SIZE.matcher(block);
        if (!m.find())
            return 0;
        try {
            double v = Double.parseDouble(m.group(1));
            boolean gb = "GB".equalsIgnoreCase(m.group(2));
            long b = Math.round(v * (gb ? 1024.0 * 1024.0 * 1024.0 : 1024.0 * 1024.0));
            return b > 0 && b <= Files.MAX ? b : 0;
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    static String getHtml(Net net, String url) throws Exception {
        java.net.URI u = https(url);
        require(isApiHost(u.getHost()), "Onbekend PS2 CHD-adres.");
        Web web = new Web(net, Net.USER_AGENT, Ps2Chd::isApiHost);
        Web.Response r = web.get(url, null, MAX_READ);
        require(r.status == 200, "PS2 CHD tijdelijk niet beschikbaar (HTTP " + r.status + ").");
        require(r.type.contains("html"), "Onverwacht antwoord van PS2 CHD.");
        return r.body;
    }

    static List<Offer> fetchLetterCached(Net net, String letter) throws Exception {
        String key = letter == null || letter.isEmpty() ? "_HOME" : letter.toUpperCase(Locale.ROOT);
        synchronized (LETTER_CACHE) {
            Long at = CACHED_AT.get(key);
            if (at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && LETTER_CACHE.containsKey(key))
                return LETTER_CACHE.get(key);
        }
        Object lock = LETTER_LOCKS.computeIfAbsent(key, k -> new Object());
        synchronized (lock) {
            synchronized (LETTER_CACHE) {
                Long at = CACHED_AT.get(key);
                if (at != null && System.currentTimeMillis() - at < CACHE_TTL_MS && LETTER_CACHE.containsKey(key))
                    return LETTER_CACHE.get(key);
            }
            String url = "_HOME".equals(key) ? BASE + "/games" : BASE + "/games?letter=" + enc(key);
            List<Offer> parsed = Collections.unmodifiableList(parse(getHtml(net, url)));
            synchronized (LETTER_CACHE) {
                LETTER_CACHE.put(key, parsed);
                CACHED_AT.put(key, System.currentTimeMillis());
            }
            return parsed;
        }
    }

    private static List<Offer> fetchLetter(Net net, String letter, boolean useCache) throws Exception {
        if (useCache)
            return fetchLetterCached(net, letter);
        String url = letter == null || letter.isEmpty() ? BASE + "/games" : BASE + "/games?letter=" + enc(letter);
        return parse(getHtml(net, url));
    }

    static List<Offer> parse(String html) {
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher cm = CARD.matcher(html);
        while (cm.find()) {
            String block = cm.group(1);
            Matcher hm = HREF.matcher(block);
            if (!hm.find())
                continue;
            String genre = hm.group(1), slug = hm.group(2);
            String id = genre + "/" + slug;
            if (!seen.add(id))
                continue;
            Matcher tm = TITLE.matcher(block);
            if (!tm.find())
                continue;
            String title = BlueRoms.title(tm.group(1));
            if (title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*"))
                continue;
            String cover = "";
            Matcher im = IMG.matcher(block);
            if (im.find()) {
                String cand = HexRom.encodePathSpaces(im.group(1));
                if (picture(cand))
                    cover = cand;
            }
            out.add(new Offer(title, genre, slug, cover, parseBytes(block)));
        }
        return out;
    }

    private static List<String> lettersFor(String q) {
        List<String> out = new ArrayList<>(3);
        String s = searchText(q);
        if (s.isEmpty())
            return out;
        char c0 = Character.toUpperCase(s.charAt(0));
        out.add(c0 >= 'A' && c0 <= 'Z' ? String.valueOf(c0) : "0");
        // If query begins with "the " / "a " / "an ", also inspect the main word's letter bucket
        String rest = s.startsWith("the ") ? s.substring(4)
                : s.startsWith("an ") ? s.substring(3)
                : s.startsWith("a ") ? s.substring(2) : "";
        if (!rest.isEmpty()) {
            char c1 = Character.toUpperCase(rest.charAt(0));
            String alt = c1 >= 'A' && c1 <= 'Z' ? String.valueOf(c1) : "0";
            if (!out.contains(alt))
                out.add(alt);
        } else if (!out.contains("T")) {
            // Also check bucket "T" for "The ..." titles when user omits "The" (e.g. "Simpsons", "Godfather", "Warriors")
            out.add("T");
        }
        return out;
    }

    static List<Game> fetch(Net net, String query, String scope) throws Exception {
        return fetch(net, query, scope, 1);
    }

    static List<Game> fetch(Net net, String query, String scope, int page) throws Exception {
        if (scope != null && !scope.isEmpty() && !"PS2".equals(scope))
            return Collections.emptyList();
        if (!supported("PS2"))
            return Collections.emptyList();
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        if (!q.isEmpty()) {
            String[] words = searchText(q).split("\\s+");
            List<String> letters = lettersFor(q);
            boolean live = net != null && net.transport == Net.HTTPS;
            List<List<Offer>> pages = new ArrayList<>(letters.size());
            Exception lastErr = null;
            boolean anyOk = false;
            if (live && letters.size() > 1) {
                AtomicBoolean parentCancel = Net.currentCancel();
                List<Future<List<Offer>>> futs = new ArrayList<>(letters.size());
                for (String letter : letters) {
                    futs.add(LETTER_POOL.submit(() -> {
                        Net.CancelScope scopeRef = Net.openCancelScope(parentCancel);
                        try {
                            return fetchLetter(net, letter, true);
                        } finally {
                            scopeRef.close();
                        }
                    }));
                }
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16);
                for (Future<List<Offer>> f : futs) {
                    try {
                        long rem = Math.max(1L, deadline - System.nanoTime());
                        pages.add(f.get(rem, TimeUnit.NANOSECONDS));
                        anyOk = true;
                    } catch (ExecutionException ee) {
                        lastErr = ee.getCause() instanceof Exception ? (Exception) ee.getCause() : ee;
                    } catch (InterruptedException ie) {
                        for (Future<List<Offer>> x : futs)
                            x.cancel(true);
                        Thread.currentThread().interrupt();
                        throw ie;
                    } catch (Exception e) {
                        f.cancel(true);
                        lastErr = e;
                    }
                }
            } else {
                for (String letter : letters) {
                    try {
                        pages.add(fetchLetter(net, letter, live));
                        anyOk = true;
                    } catch (Exception e) {
                        lastErr = e;
                    }
                }
            }
            if (!anyOk && lastErr != null)
                throw lastErr;
            List<Game> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (List<Offer> offers : pages) {
                for (Offer o : offers) {
                    String hay = searchText(o.title);
                    boolean match = true;
                    for (String w : words) {
                        if (w.length() > 0 && !hay.contains(w)) {
                            match = false;
                            break;
                        }
                    }
                    if (match && seen.add(o.identity())) {
                        out.add(o.game());
                        if (out.size() >= MAX_RESULTS)
                            return out;
                    }
                }
            }
            return out;
        }
        // Browse PS2 CHD A-Z catalog (page 1 = /games, pages 2..27 = A..Z)
        if (page > 27)
            return Collections.emptyList();
        String letter = page <= 1 ? "" : String.valueOf((char) ('A' + (page - 2)));
        List<Offer> offers = fetchLetter(net, letter, net != null && net.transport == Net.HTTPS);
        List<Game> out = new ArrayList<>(Math.min(MAX_RESULTS, offers.size()));
        for (int i = 0; i < offers.size() && out.size() < MAX_RESULTS; i++)
            out.add(offers.get(i).game());
        return out;
    }

    /** Resolves one verified direct HTTPS .chd URL from PS2 CHD on explicit download. */
    static String resolveDownload(Net net, Game g) throws Exception {
        require(g != null && g.ps2chd != null, "Geen geldige PS2 CHD-uitgave.");
        Offer o = g.ps2chd;
        require(o.genreSlug.matches("[a-z0-9-]+") && o.slug.matches("[a-z0-9-]+"),
                "Ongeldig PS2 CHD-speladres.");
        String html = getHtml(net, BASE + "/" + o.genreSlug + "/" + o.slug + "/download");
        Matcher dm = DIRECT_DL.matcher(html);
        require(dm.find(), "Geen directe CHD-downloadlink gevonden bij PS2 CHD.");
        String direct = HexRom.encodePathSpaces(dm.group(1));
        java.net.URI checked = https(direct);
        require(DL_HOST.equalsIgnoreCase(checked.getHost()), "Onbekende downloadserver van PS2 CHD.");
        Box.magnet(direct);
        String fn = HexRom.safeFileFromUrl(direct);
        if (!fn.isEmpty())
            g.file = fn;
        return direct;
    }
}
