package nl.duodeck;

import java.io.InterruptedIOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;

/**
 * Edge Emulation (https://edgeemu.net/) — open, zero-CAPTCHA retro ROM catalogue
 * covering 46 classic consoles with direct HTTP 206 Range .zip/.7z downloads, file sizes, and CRC32.
 */
final class EdgeEmu {
    static final String TYPE = "edgeemu";
    static final String ID = TYPE + ":";
    static final String NAME = "Edge Emulation";
    static final String HOST = "edgeemu.net";
    static final String BASE = "https://" + HOST;
    static final String REFERER = "";
    static final int MAX_STREAMS = 4;
    static final String DESC = "Open retro-archief met 46 klassieke consoles en directe ZIP-downloads.";

    private static final int MAX_HTML_READ = 1024 * 1024;
    private static final int MAX_CACHE_ENTRIES = 8;
    private static final long CACHE_TTL_MS = 15L * 60L * 1000L;

    private static final Pattern DETAILS_BLOCK = Pattern.compile("(?is)<details\\b[^>]*>(.*?)</details>");
    private static final Pattern SUMMARY_TAG = Pattern.compile("(?is)<summary[^>]*>(.*?)</summary>");
    private static final Pattern DL_HREF = Pattern.compile(
            "(?is)<a\\b[^>]*\\bhref\\s*=\\s*\"(/download/([a-z0-9-]+)/([^\"]+))\"[^>]*>");
    private static final Pattern SIZE_SPAN = Pattern.compile("(?is)</a>\\s*\\(\\s*<span>([^<]+)</span>");
    private static final Pattern HASH_SPAN = Pattern.compile("(?is)hash:(?:&nbsp;|\\s)*<span>([0-9a-fA-F]{8})</span>");

    static final Map<String, String> SLUG_BY_SYS = new LinkedHashMap<>();
    static final Map<String, String> SYS_BY_SLUG = new LinkedHashMap<>();
    static {
        reg("GBA", "nintendo-gameboy-advance");
        reg("SNES", "nintendo-snes");
        reg("N64", "nintendo-64");
        reg("DS", "nintendo-ds");
        reg("GB", "nintendo-gameboy");
        reg("GBC", "nintendo-gameboy-color");
        reg("NES", "nintendo-nes");
        reg("GC", "nintendo-gamecube");
        reg("FDS", "nintendo-fds");
        reg("VB", "nintendo-virtualboy");
        reg("Satellaview", "nintendo-satellaview");
        reg("MD", "sega-genesis");
        reg("Saturn", "sega-saturn");
        reg("DC", "sega-dreamcast");
        reg("MegaCD", "sega-cd");
        reg("32X", "sega-32x");
        reg("GG", "sega-gamegear");
        reg("SMS", "sega-sms");
        reg("SG1000", "sega-sg1000");
        reg("Pico", "sega-pico");
        reg("PCE", "nec-pc-engine-turbografx-16");
        reg("PCECD", "nec-pc-engine-cd-turbografx-cd");
        reg("SuperGrafx", "nec-pc-engine-supergrafx");
        reg("NeoCD", "snk-neo-geo-cd");
        reg("NGPC", "snk-ngpc");
        reg("WS", "bandai-wonderswan");
        reg("3DO", "panasonic-3do");
        reg("CDi", "philips-cdi");
        reg("A2600", "atari-2600");
        reg("A5200", "atari-5200");
        reg("A7800", "atari-7800");
        reg("Jaguar", "atari-jaguar");
        reg("JaguarCD", "atari-jaguar-cd");
        reg("Lynx", "atari-lynx");
        reg("AtariST", "atari-st");
        reg("Coleco", "colecovision");
        reg("C64", "commodore-64");
        reg("Amiga", "commodore-amiga");
        reg("CD32", "commodore-amiga-cd32");
        reg("Plus4", "commodore-plus-4");
        reg("VIC20", "commodore-vic-20");
        reg("ChannelF", "fairchild-channel-f");
        reg("Vectrex", "gce-vectrex");
        reg("MSX", "microsoft-msx");
        reg("ZX", "sinclair-zx-spectrum-3");
        reg("Supervision", "watara-supervision");
    }

    private static void reg(String sys, String slug) {
        SLUG_BY_SYS.put(sys, slug);
        SYS_BY_SLUG.put(slug, sys);
    }

    private static final Map<String, Long> BROWSE_AT = new HashMap<>();
    private static final Map<String, List<RomSources.Offer>> BROWSE_CACHE =
            new LinkedHashMap<String, List<RomSources.Offer>>(12, 0.75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<RomSources.Offer>> eldest) {
                    if (size() > MAX_CACHE_ENTRIES) {
                        BROWSE_AT.remove(eldest.getKey());
                        return true;
                    }
                    return false;
                }
            };

    private EdgeEmu() {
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
        return false; // Edge Emulation uses Libretro Guide cover thumbnails
    }

    static boolean supported(String system) {
        String c = Systems.canonical(system);
        return c != null && SLUG_BY_SYS.containsKey(c) && Systems.hasFolder(c);
    }

    static int supportedCount() {
        int count = 0;
        for (String code : SLUG_BY_SYS.keySet())
            if (supported(code))
                count++;
        return count;
    }

    static void trimCache() {
        synchronized (BROWSE_CACHE) {
            BROWSE_CACHE.clear();
            BROWSE_AT.clear();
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
                || low.contains("(program)") || low.contains("(test program)")
                || low.contains("emulator") || low.contains("[device]");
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

    static List<RomSources.Offer> parseItems(String html, String forcedSys) {
        if (html == null || html.isEmpty())
            return Collections.emptyList();
        List<RomSources.Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher dm = DETAILS_BLOCK.matcher(html);
        while (dm.find() && out.size() < 500) {
            String block = dm.group(1);
            Matcher hm = DL_HREF.matcher(block);
            if (!hm.find())
                continue;
            String relPath = RomText.unescape(hm.group(1)).trim();
            String slug = hm.group(2).toLowerCase(Locale.ROOT);
            if (!isSafeRelativePath(relPath))
                continue;
            String sys = SYS_BY_SLUG.get(slug);
            if (sys == null || !Systems.hasFolder(sys)
                    || (forcedSys != null && !forcedSys.isEmpty() && !forcedSys.equals(sys)))
                continue;
            String fullUrl = BASE + RomText.encodePathSpaces(relPath);
            if (!seen.add(fullUrl))
                continue;
            String fileName = RomText.safeFileFromUrl(fullUrl);
            if (fileName.isEmpty() || !Files.supported(fileName))
                continue;
            Matcher sm = SUMMARY_TAG.matcher(block);
            String rawName = sm.find() ? RomText.plain(sm.group(1))
                    : fileName.replaceFirst("(?i)\\.[a-z0-9]+$", "");
            if (isJunk(rawName) || isJunk(fileName))
                continue;
            String cleanTitle = Guide.title(rawName);
            if (cleanTitle.isEmpty())
                cleanTitle = RomText.title(rawName);
            if (cleanTitle.isEmpty())
                continue;
            long bytes = 0L;
            Matcher szm = SIZE_SPAN.matcher(block);
            if (szm.find()) {
                String szText = szm.group(1);
                int comma = szText.indexOf(',');
                bytes = RomText.parseSize(comma > 0 ? szText.substring(0, comma) : szText);
            }
            String crc32 = "";
            Matcher cr = HASH_SPAN.matcher(block);
            if (cr.find())
                crc32 = cr.group(1).toUpperCase(Locale.ROOT);
            String region = Guide.parseRegion(rawName);
            String lang = Guide.parseLanguage(rawName);
            String ver = Guide.parseVersion(rawName);
            String cover = Guide.all.containsKey(sys) ? Guide.all.get(sys).thumbnail(rawName) : "";
            String desc = Systems.label(sys) + ("—".equals(region) ? "" : " · " + region);
            out.add(new RomSources.Offer(TYPE, cleanTitle, sys, slug + "/" + fileName, fullUrl, bytes,
                    fileName, cover, region, "", desc, crc32, "", "", rawName, lang, ver, ""));
        }
        return out;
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
        if (canonScope != null && !SLUG_BY_SYS.containsKey(canonScope))
            return Collections.emptyList();
        String q = query == null ? "" : query.trim();
        Web web = new Web(net, Net.USER_AGENT, EdgeEmu::isApiHost, cancelFlag);
        if (!q.isEmpty()) {
            if (page > 1)
                return Collections.emptyList();
            String sysSlug = canonScope != null ? SLUG_BY_SYS.get(canonScope) : "all";
            String form = "search=" + RomText.form(q) + "&system=" + RomText.form(sysSlug);
            Web.Response r = web.postForm(BASE + "/search.php", form, BASE + "/", MAX_HTML_READ);
            Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
            List<RomSources.Offer> hits = new ArrayList<>(parseItems(r.body, canonScope));
            String needle = Catalog.searchText(q);
            hits.sort(Comparator.comparingInt(o -> {
                String hay = Catalog.searchText(o.title);
                return hay.equals(needle) ? 0 : hay.startsWith(needle) ? 1 : 2;
            }));
            return hits.size() > 80 ? hits.subList(0, 80) : hits;
        }
        return browse(net, canonScope == null ? "GBA" : canonScope, page, 0, cancelFlag).offers;
    }

    /** The landing page is a small selection. 1, a ... z are separate public indexes. */
    static final class Slice {
        final List<RomSources.Offer> offers;
        final boolean remaining;
        Slice(List<RomSources.Offer> offers, boolean remaining) {
            this.offers = offers;
            this.remaining = remaining;
        }
    }

    static Slice browse(Net net, String code, int page, int offset, AtomicBoolean cancel) throws Exception {
        checkCancelled(cancel);
        String slug = SLUG_BY_SYS.get(code);
        if (slug == null || page < 1 || page > 28 || offset < 0)
            return new Slice(Collections.emptyList(), false);
        String key = slug + (page == 1 ? "" : page == 2 ? "/1" : "/" + (char) ('a' + page - 3));
        List<RomSources.Offer> all;
        synchronized (BROWSE_CACHE) {
            Long at = BROWSE_AT.get(key);
            all = (!net.fresh && at != null && System.currentTimeMillis() - at < CACHE_TTL_MS) ? BROWSE_CACHE.get(key) : null;
        }
        if (all == null) {
            Web web = new Web(net, Net.USER_AGENT, EdgeEmu::isApiHost, cancel);
            Web.Response r = web.get(BASE + "/browse/" + key, BASE + "/", MAX_HTML_READ);
            Net.require(r.status == 200, NAME + " niet bereikbaar (HTTP " + r.status + ").");
            all = Collections.unmodifiableList(parseItems(r.body, code));
            Net.require(!all.isEmpty() || r.body.contains("name=\"letter\""),
                    "Onleesbare spellenlijst van " + NAME + ".");
            checkCancelled(cancel);
            if (!all.isEmpty()) {
                synchronized (BROWSE_CACHE) {
                    BROWSE_CACHE.put(key, all);
                    BROWSE_AT.put(key, System.currentTimeMillis());
                }
            }
        }
        if (offset >= all.size())
            return new Slice(Collections.emptyList(), false);
        int end = Math.min(all.size(), offset + 60);
        return new Slice(new ArrayList<>(all.subList(offset, end)), end < all.size());
    }

    static String resolveDownload(Net net, Catalog.Game game) throws Exception {
        return resolveDownload(net, game, Net.currentCancel());
    }

    static String resolveDownload(Net net, Catalog.Game game, AtomicBoolean cancelFlag) throws Exception {
        checkCancelled(cancelFlag);
        RomSources.Offer o = game == null ? null : game.offer;
        String url = o != null && o.downloadUrl != null && !o.downloadUrl.isEmpty() ? o.downloadUrl : "";
        if (url.isEmpty() && o != null && o.key != null && o.key.contains("/"))
            url = BASE + "/download/" + RomText.encodePath(o.key);
        Net.require(url.startsWith("https://"), "Geen directe downloadlink beschikbaar.");
        URI u = Net.https(url);
        Net.require(isDownloadHost(u.getHost()) && isSafeRelativePath(u.getRawPath())
                        && u.getRawPath().startsWith("/download/"),
                "Downloadadres valt buiten Edge Emulation en is geblokkeerd.");
        String fn = o != null && o.file != null && !o.file.isEmpty() ? o.file : RomText.safeFileFromUrl(url);
        Net.require(!fn.isEmpty() && Files.supported(fn), "Niet-ondersteund bestandsformaat.");
        if (game.file == null || game.file.isEmpty())
            game.file = fn;
        return u.toString();
    }
}
