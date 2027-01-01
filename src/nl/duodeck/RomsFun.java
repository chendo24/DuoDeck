package nl.duodeck;

import java.io.InterruptedIOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;
import org.json.*;

/**
 * ROMSFUN public WordPress REST catalogue (with embedded cover media, genres & publisher in 1 call)
 * and cancelable, RegionPref-aware two-step public ticket download flow.
 */
final class RomsFun {
    static final String TYPE = RomSources.ROMSFUN;
    static final String ID = TYPE + ":";
    static final String BASE = "https://romsfun.com";
    private static final int MAX_VARIANTS_TO_TRY = 4;
    private static final Pattern KEY_PATTERN = Pattern.compile("[a-z0-9-]+-[0-9]{1,12}");
    private static final Pattern INFERIOR = Pattern.compile(
            "(?i)\\b(demo|beta|proto|prototype|sample|kiosk|unl|unlicensed|aftermarket|pirate|hack|homebrew|translation)\\b");
    /** Trial and altered variants, only downloaded when the offer asks for one by name. */
    private static final Pattern NOT_RETAIL = Pattern.compile("(?i)\\b(demo|beta|proto(?:type)?|sample|kiosk|hack)\\b");

    static final Map<String, String> SLUGS = new LinkedHashMap<>();
    static final Map<String, String> BY_ID = new LinkedHashMap<>();
    static final Map<String, String> BY_SLUG = new LinkedHashMap<>();
    static final Map<String, String> ID_BY_CODE = new LinkedHashMap<>();

    private static void map(String code, String slug, String id) {
        SLUGS.put(code, slug);
        BY_ID.put(id, code);
        BY_SLUG.put(slug, code);
        ID_BY_CODE.put(code, id);
    }

    static {
        map("3DO", "3do", "9174");
        map("A2600", "atari-2600", "16629");
        map("A7800", "atari-7800", "28299");
        map("Jaguar", "atari-jaguar", "20428");
        map("Amiga", "amiga", "15341");
        map("FDS", "fds", "35067");
        map("FMTowns", "fujitsu-fm-towns-marty", "16124");
        map("GB", "game-boy", "95");
        map("GBC", "game-boy-color", "11");
        map("GC", "gamecube", "13");
        map("GP32", "gamepark-gp32", "19255");
        map("GBA", "game-boy-advance", "4");
        map("J2ME", "j2me", "19132");
        map("MAME", "mame", "14211");
        map("MSX", "microsoft-msx", "15524");
        map("MSX2", "microsoft-msx2", "13048");
        map("DOS", "ms-dos", "19282");
        map("MUGEN", "mugen", "20570");
        map("PC98", "nec-pc-9801", "18747");
        map("PCFX", "nec-pc-fx", "18060");
        map("PCECD", "turbografx-cd", "12977");
        map("PCE", "turbografx", "12922");
        map("NeoGeo", "neo-geo", "9922");
        map("AES", "neo-geo-aes", "18040");
        map("NeoCD", "neo-geo-cd", "17973");
        map("NGPC", "snk-neo-geo-pocket-color", "18735");
        map("NES", "nes", "12");
        map("3DS", "nintendo-3ds", "91");
        map("N64", "nintendo-64", "9");
        map("DS", "nintendo-ds", "3");
        map("PokeMini", "nintendo-pokemon-mini", "19197");
        // Switch and Satellaview have empty categories here. Other catalogues serve these consoles.
        map("Model2", "sega-model-2", "35074");
        map("Model3", "sega-model-3", "35076");
        map("VB", "nintendo-virtual-boy", "16610");
        map("Wii", "nintendo-wii", "10");
        map("NGage", "nokia-n-gage", "16035");
        map("OpenBOR", "openbor", "19630");
        map("OUYA", "ouya", "12883");
        map("CDi", "philips-cd-i", "9362");
        map("PS1", "playstation", "7");
        map("Vita", "ps-vita", "89");
        map("PS2", "playstation-2", "8");
        map("PS3", "ps3", "15");
        map("PS4", "playstation-4", "87");
        map("PSP", "playstation-portable", "5");
        map("ScummVM", "scummvm", "17977");
        map("32X", "32x", "9692");
        map("MegaCD", "sega-cd", "9814");
        map("DC", "dreamcast", "2390");
        map("GG", "sega-game-gear", "9476");
        map("MD", "sega-genesis", "14");
        map("Lindbergh", "lindbergh", "21512");
        map("SMS", "sega-master-system", "9806");
        map("Naomi", "sega-naomi", "18266");
        map("Pico", "sega-pico", "26927");
        map("RingEdge", "sega-ringedge", "20401");
        map("RingEdge2", "sega-ringedge-2", "21513");
        map("Saturn", "sega-saturn", "92");
        map("SG1000", "sega-sg-1000", "18711");
        map("X1", "sharp-x1", "18710");
        map("X68000", "sharp-x68000", "18709");
        map("SNES", "super-nintendo", "6");
        map("TeknoParrot", "teknoparrot", "19192");
        map("WiiU", "wii-u", "86");
        map("Win", "windows", "9989");
        map("Win3", "windows-3x", "27583");
        map("WS", "wonderswan", "19606");
        map("WSC", "wonderswan-color", "13034");
        map("Xbox", "xbox", "90");
        map("Xbox360", "xbox-360", "94");
        map("XboxOne", "xbox-one", "88");
    }

    private static final Map<String, String> BY_SLUG_ID = new LinkedHashMap<>();
    static {
        for (Map.Entry<String, String> e : SLUGS.entrySet())
            BY_SLUG_ID.put(e.getValue(), ID_BY_CODE.get(e.getKey()));
    }

    private static final long TAXONOMY_TTL_MS = 24L * 60L * 60L * 1000L;
    private static final Map<String, String> DYN_BY_ID = new ConcurrentHashMap<>();
    private static final Map<String, String> DYN_ID_BY_SLUG = new ConcurrentHashMap<>();
    private static volatile long taxonomyRefreshedAt;

    static void trimCache() {
        DYN_BY_ID.clear();
        DYN_ID_BY_SLUG.clear();
        taxonomyRefreshedAt = 0L;
    }

    static boolean supported(String system) {
        return system != null && SLUGS.containsKey(system) && Systems.hasFolder(system);
    }

    static int supportedCount() {
        int n = 0;
        for (String code : SLUGS.keySet())
            if (Systems.hasFolder(code))
                n++;
        return n;
    }

    static boolean isApiHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return "romsfun.com".equals(h) || "www.romsfun.com".equals(h);
    }

    private static boolean isRomsFunHost(String host) {
        return isApiHost(host);
    }

    static boolean isDownloadHost(String host) {
        return "sto.romsfast.com".equalsIgnoreCase(host)
                || "statics.romsfun.com".equalsIgnoreCase(host);
    }

    private static String consoleIdForSlug(String slug) {
        if (slug == null)
            return null;
        String dyn = DYN_ID_BY_SLUG.get(slug);
        return dyn != null ? dyn : BY_SLUG_ID.get(slug);
    }

    /** Refreshes WP console taxonomy IDs dynamically in case ROMSFUN renumbers console terms. */
    static boolean refreshTaxonomy(Net net) {
        return refreshTaxonomy(net, null);
    }

    static boolean refreshTaxonomy(Net net, AtomicBoolean cancelFlag) {
        try {
            Web web = new Web(net, Net.USER_AGENT, RomsFun::isApiHost, cancelFlag);
            Web.Response r = web.get(BASE + "/wp-json/wp/v2/console?per_page=100&_fields=id,slug", null, 2 * Net.MB);
            if (r.status != 200)
                return false;
            JSONArray arr = new JSONArray(r.body);
            int mapped = 0;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item == null)
                    continue;
                long id = item.optLong("id", 0);
                String slug = item.optString("slug", "").trim().toLowerCase(Locale.ROOT);
                String code = BY_SLUG.get(slug);
                if (id > 0 && code != null) {
                    String idStr = Long.toString(id);
                    DYN_ID_BY_SLUG.put(slug, idStr);
                    DYN_BY_ID.put(idStr, code);
                    mapped++;
                }
            }
            if (mapped > 0)
                taxonomyRefreshedAt = System.currentTimeMillis();
            return mapped > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String niceSlug(String raw) {
        return RomText.niceSlug(raw);
    }

    private static String extractGenres(JSONObject p) {
        JSONArray cls = p.optJSONArray("class_list");
        if (cls == null)
            return "";
        List<String> out = new ArrayList<>();
        for (int i = 0; i < cls.length() && out.size() < 3; i++) {
            String c = cls.optString(i, "");
            if (c.startsWith("genre-") && c.length() > 6) {
                String g = niceSlug(c.substring(6));
                if (!g.isEmpty() && !out.contains(g))
                    out.add(g);
            }
        }
        return String.join(", ", out);
    }

    private static String extractPublisher(JSONObject p) {
        JSONArray cls = p.optJSONArray("class_list");
        if (cls == null)
            return "";
        for (int i = 0; i < cls.length(); i++) {
            String c = cls.optString(i, "");
            if (c.startsWith("pub-") && c.length() > 4)
                return niceSlug(c.substring(4));
            if (c.startsWith("publisher-") && c.length() > 10)
                return niceSlug(c.substring(10));
        }
        return "";
    }

    private static String embeddedCover(JSONObject p) {
        JSONObject emb = p.optJSONObject("_embedded");
        if (emb == null)
            return "";
        JSONArray media = emb.optJSONArray("wp:featuredmedia");
        if (media == null || media.length() == 0)
            return "";
        JSONObject first = media.optJSONObject(0);
        return first == null ? "" : first.optString("source_url", "");
    }

    static List<RomSources.Offer> search(Net net, String q, String scope) throws Exception {
        return search(net, q, scope, 1);
    }

    /** Ranks official retail titles ahead of pure ROM hacks/homebrew while keeping hacks searchable. */
    private static int catalogRank(JSONObject p) {
        JSONArray cls = p.optJSONArray("class_list");
        boolean hackTag = false, officialRegion = false;
        if (cls != null) {
            for (int i = 0; i < cls.length(); i++) {
                String c = cls.optString(i, "");
                if ("type-hack".equals(c) || "type-homebrew".equals(c))
                    hackTag = true;
                else if (c.startsWith("region-") && c.length() > 7
                        && !"region-other".equals(c) && !"region-unknown".equals(c))
                    officialRegion = true;
            }
        }
        String rawTitle = RomSources.html(p.optJSONObject("title") == null ? ""
                : p.optJSONObject("title").optString("rendered"));
        boolean inferiorTitle = INFERIOR.matcher(rawTitle).find();
        if (inferiorTitle && !officialRegion)
            return 2;
        if (!hackTag)
            return inferiorTitle ? 1 : 0;
        return officialRegion ? 1 : 2;
    }

    private static String buildSearchUrl(String slug, String term, int page, boolean titleOnly, boolean artwork) {
        StringBuilder url = new StringBuilder(BASE).append("/wp-json/wp/v2/rom?per_page=40");
        if (artwork)
            url.append("&_embed=wp:featuredmedia&_fields=id,slug,link,title,featured_media,console,class_list,_links,_embedded");
        else
            url.append("&_fields=id,slug,link,title,console,class_list");
        if (slug != null) {
            String cid = consoleIdForSlug(slug);
            if (cid != null)
                url.append("&console=").append(RomText.enc(cid));
        }
        if (page > 1)
            url.append("&page=").append(page);
        url.append("&orderby=id&order=asc");
        if (!term.isEmpty()) {
            url.append("&search=").append(RomText.enc(term));
            if (titleOnly)
                url.append("&search_columns=post_title");
        }
        return url.toString();
    }

    static List<RomSources.Offer> search(Net net, String q, String scope, int page) throws Exception {
        String code = scope == null || scope.isEmpty() ? null : Systems.canonical(scope);
        if (scope != null && !scope.isEmpty() && (code == null || !supported(code)))
            return Collections.emptyList();
        String slug = code == null ? null : SLUGS.get(code);
        String term = q == null ? "" : q.trim();
        Web web = new Web(net, Net.USER_AGENT, RomsFun::isRomsFunHost);
        boolean artwork = net == null || !net.titlesOnly;
        Web.Response r = web.get(buildSearchUrl(slug, term, page, !term.isEmpty(), artwork));
        if (page > 1 && r.status == 400 && r.body.contains("rest_post_invalid_page_number"))
            return Collections.emptyList();
        if (r.status == 400 && slug != null && net != null && net.transport == Net.HTTPS
                && System.currentTimeMillis() - taxonomyRefreshedAt > TAXONOMY_TTL_MS
                && refreshTaxonomy(net)) {
            r = web.get(buildSearchUrl(slug, term, page, !term.isEmpty(), artwork));
            if (page > 1 && r.status == 400 && r.body.contains("rest_post_invalid_page_number"))
                return Collections.emptyList();
        }
        Net.require(r.status == 200, "ROMSFUN is niet bereikbaar (HTTP " + r.status + ").");
        JSONArray posts;
        try {
            posts = new JSONArray(r.body);
        } catch (JSONException e) {
            throw new Net.Problem("ROMSFUN gaf onverwachte catalogusdata terug.");
        }
        if (posts.length() == 0 && page == 1 && !term.isEmpty()) {
            try {
                Web.Response fb = web.get(buildSearchUrl(slug, term, 1, false, artwork));
                if (fb.status == 200)
                    posts = new JSONArray(fb.body);
            } catch (Exception ignored) {
            }
        }
        List<JSONObject> kept = new ArrayList<>();
        List<String> missingMediaIds = new ArrayList<>();
        for (int i = 0; i < posts.length(); i++) {
            JSONObject p = posts.optJSONObject(i);
            if (p == null)
                continue;
            String system = systemOf(p);
            if (system == null || !Systems.hasFolder(system))
                continue;
            if (code != null && !system.equals(code))
                continue;
            kept.add(p);
            if (artwork && embeddedCover(p).isEmpty()) {
                long media = p.optLong("featured_media", 0);
                if (media > 0)
                    missingMediaIds.add(String.valueOf(media));
            }
        }
        kept.sort(Comparator.comparingInt(RomsFun::catalogRank));
        Map<String, String> covers = new LinkedHashMap<>();
        if (!missingMediaIds.isEmpty()) {
            try {
                String murl = BASE + "/wp-json/wp/v2/media?include=" + String.join(",", missingMediaIds)
                        + "&per_page=100&_fields=id,source_url";
                Web.Response mr = web.get(murl);
                if (mr.status == 200) {
                    JSONArray media = new JSONArray(mr.body);
                    for (int i = 0; i < media.length(); i++) {
                        JSONObject m = media.optJSONObject(i);
                        if (m != null)
                            covers.put(m.optString("id"), m.optString("source_url"));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        List<RomSources.Offer> out = new ArrayList<>();
        for (JSONObject p : kept) {
            long id = p.optLong("id", 0);
            String slugValue = p.optString("slug");
            if (id <= 0 || slugValue.isEmpty())
                continue;
            String rawTitle = RomSources.html(p.optJSONObject("title") == null ? ""
                    : p.optJSONObject("title").optString("rendered"));
            rawTitle = rawTitle.replaceAll("\\s+", " ").trim();
            if (rawTitle.isEmpty())
                continue;
            String system = systemOf(p);
            String cover = artwork ? embeddedCover(p) : "";
            if (cover.isEmpty())
                cover = covers.getOrDefault(String.valueOf(p.optLong("featured_media", 0)), "");
            cover = HexRom.encodePathSpaces(cover);
            if (!RomSources.picture(cover))
                cover = "";
            String genre = extractGenres(p);
            String publisher = extractPublisher(p);
            String region = Guide.parseRegion(rawTitle);
            String lang = Guide.parseLanguage(rawTitle);
            String key = slugValue + "-" + id;
            String desc = (genre.isEmpty() ? "" : genre + " · ") + Systems.label(system);
            RomSources.Offer offer = new RomSources.Offer(RomSources.ROMSFUN, rawTitle, system, key, "", 0, "", cover,
                    region, genre, desc, "", "", "", "", lang, "", publisher);
            JSONArray classes = p.optJSONArray("class_list");
            for (int j = 0; classes != null && j < classes.length(); j++) {
                String tag = classes.optString(j, "");
                if (!tag.startsWith("region-"))
                    continue;
                String area = "(" + tag.substring(7).replace('-', ' ') + ")";
                for (int mode = RegionPref.USA; mode <= RegionPref.JAPAN; mode++)
                    if (RegionPref.includes(area, mode) || RegionPref.isWorld(area))
                        offer.listedRegions |= 1 << mode;
            }
            out.add(offer);
        }
        return out;
    }

    private static String systemOf(JSONObject p) {
        JSONArray consoles = p.optJSONArray("console");
        if (consoles != null)
            for (int i = 0; i < consoles.length(); i++) {
                String idStr = String.valueOf(consoles.opt(i));
                String code = DYN_BY_ID.get(idStr);
                if (code == null)
                    code = BY_ID.get(idStr);
                if (code != null && Systems.hasFolder(code))
                    return code;
            }
        String link = p.optString("link");
        Matcher m = Pattern.compile("romsfun\\.com/roms/([^/]+)/").matcher(link);
        if (m.find()) {
            String code = BY_SLUG.get(m.group(1));
            if (code != null && Systems.hasFolder(code))
                return code;
        }
        return null;
    }

    private static final Pattern VARIANT_HREF = Pattern.compile(
            "(?is)<a\\b[^>]{0,2048}?\\shref\\s*=\\s*[\"'](?:https://(?:www\\.)?romsfun\\.com)?/download/"
                    + "([a-z0-9-]{1,250})/([0-9]{1,12})/?[\"'][^>]{0,2048}>(.{0,16384}?)</a\\s*>");
    private static final Pattern EXTRA_CELLS = Pattern.compile(
            "(?is)\\s*</td>\\s*<td\\b[^>]{0,512}>(.{0,1024}?)</td>\\s*<td\\b[^>]{0,512}>(.{0,1024}?)</td>");

    private static String attr(String html, String name) {
        Matcher m = Pattern.compile("(?i)\\b" + Pattern.quote(name) + "\\s*=\\s*\"([^\"]*)\"").matcher(html);
        return m.find() ? RomText.unescape(m.group(1)) : "";
    }

    /** Read one public list, not the individual session/ticket pages. No crawling of hrefs. */
    static List<ReleaseFiles.Row> rows(Net net, Catalog.Game game, AtomicBoolean cancel) throws Exception {
        RomSources.Offer o = game.offer;
        Net.require(o != null && TYPE.equals(o.type) && o.key != null && KEY_PATTERN.matcher(o.key).matches(),
                "Ongeldig ROMSFUN-speladres.");
        Web web = new Web(net, Net.USER_AGENT, RomsFun::isRomsFunHost, cancel);
        Web.Response page = web.get(BASE + "/download/" + o.key, null, 2 * Net.MB);
        Net.require(page.status == 200, "ROMSFUN-downloadpagina niet bereikbaar (HTTP " + page.status + ").");
        return parseRows(page.body, o.key);
    }

    static List<ReleaseFiles.Row> parseRows(String html, String key) {
        List<ReleaseFiles.Row> out = new ArrayList<>();
        Matcher m = VARIANT_HREF.matcher(html);
        Matcher cells = EXTRA_CELLS.matcher(html);
        Set<String> seen = new HashSet<>();
        while (m.find() && out.size() < 512) {
            if (!m.group(1).equals(key) || !seen.add(m.group(2)))
                continue;
            String label = RomText.stripTags(m.group(3));
            String kind = "";
            long bytes = 0;
            if (cells.region(m.end(), html.length()).lookingAt()) {
                kind = RomText.stripTags(cells.group(1));
                bytes = RomText.parseSize(RomText.stripTags(cells.group(2)));
            }
            String id = m.group(2);
            out.add(new ReleaseFiles.Row(id, label, kind, bytes, BASE + "/download/" + key + "/" + id));
        }
        return out;
    }

    /** Discovers public Update & DLC download variants on a ROMSFUN game download page. */
    static List<Addons.Offer> listAddons(Net net, Catalog.Game game) {
        return listAddons(net, game, null);
    }

    static List<Addons.Offer> listAddons(Net net, Catalog.Game game, AtomicBoolean cancelFlag) {
        if (net == null || game == null || game.offer == null || !TYPE.equals(game.offer.type)
                || !Addons.supported(game.system))
            return Collections.emptyList();
        String key = game.offer.key;
        if (key == null || !KEY_PATTERN.matcher(key).matches())
            return Collections.emptyList();
        try {
            List<Addons.Offer> out = new ArrayList<>();
            for (ReleaseFiles.Row row : rows(net, game, cancelFlag)) {
                String kind = Addons.classify(game.system, row.name);
                if (!Addons.isAddonKind(kind))
                    continue;
                String nice = Addons.shortLabel(kind, row.name, game.title);
                out.add(new Addons.Offer(kind, nice, row.name, "ROMSFUN", "romsource",
                        TYPE, key, row.url, row.bytes, true));
            }
            Addons.sortOffers(out);
            return out;
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    private static final Pattern VARIANT_URL_PAT = Pattern.compile(
            "^https://romsfun\\.com/download/([a-z0-9-]+-[0-9]{1,12})/[0-9]{1,12}$");

    /** Resolves ONE explicit ROMSFUN variant URL (e.g. a specific Update or DLC link) to its CDN URL. */
    static String resolveVariantUrl(Net net, String variantUrl, Catalog.Game game,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        Net.require(variantUrl != null && VARIANT_URL_PAT.matcher(variantUrl).matches(),
                "Ongeldige ROMSFUN-variantlink.");
        Matcher m = VARIANT_URL_PAT.matcher(variantUrl);
        Net.require(m.matches(), "Ongeldige ROMSFUN-variantlink.");
        String referer = BASE + "/download/" + m.group(1);
        Web web = new Web(net, Web.BROWSER_UA, RomsFun::isRomsFunHost, cancelFlag);
        String resolved = resolveSingleVariant(web, variantUrl, referer, game, cancelFlag, progress, null);
        Net.require(resolved != null && !resolved.isEmpty(),
                "Geen openbare ROMSFUN-downloadlink gevonden voor deze update/DLC.");
        return resolved;
    }

    private static String resolveSingleVariant(Web web, String variantUrl, String referer,
            Catalog.Game game, AtomicBoolean cancelFlag, Files.Progress progress, boolean[] open) throws Exception {
        Web.Response variant = web.get(variantUrl, referer);
        if (variant.status == 403 || variant.status == 429 || variant.status >= 500)
            throw new Net.Problem("ROMSFUN tijdelijk niet beschikbaar (HTTP " + variant.status + ").");
        if (variant.status != 200)
            return null;
        String key = attr(variant.body, "data-rf-key");
        if (key.isEmpty())
            return null; // members-only variant
        if (open != null)
            open[0] = true;

        // Strictly validate AJAX endpoint from untrusted HTML (SSRF defense!)
        String rawAjax = attr(variant.body, "data-ajax-url");
        String ajax = BASE + "/wp-admin/admin-ajax.php";
        if (!rawAjax.isEmpty()) {
            URI au = Net.https(rawAjax);
            String ah = au.getHost() == null ? "" : au.getHost().toLowerCase(Locale.ROOT);
            Net.require(isRomsFunHost(ah) && au.getPath() != null && au.getPath().startsWith("/wp-admin/"),
                    "ROMSFUN-downloadadres geblokkeerd.");
            ajax = au.toString();
        }

        int countdown = 7;
        try {
            String cd = attr(variant.body, "data-countdown");
            if (!cd.isEmpty())
                countdown = Integer.parseInt(cd);
        } catch (Exception ignored) {
        }

        Web.Response ticketReply = web.post(ajax, "action=k_get_download", variantUrl);
        if (ticketReply.status == 403 || ticketReply.status == 429 || ticketReply.status >= 500)
            throw new Net.Problem("ROMSFUN tijdelijk niet beschikbaar (HTTP " + ticketReply.status + ").");
        if (ticketReply.status != 200)
            return null;
        JSONObject ticketJson;
        try {
            ticketJson = new JSONObject(ticketReply.body);
        } catch (Exception e) {
            return null;
        }
        JSONObject ticketData = ticketJson.optJSONObject("data");
        if (!ticketJson.optBoolean("success") || ticketData == null)
            return null;
        String ticket = ticketData.optString("ticket");
        if (ticket.isEmpty())
            return null;

        int wait = ticketData.optInt("wait", countdown);
        if (wait <= 0)
            wait = countdown;
        wait = Math.max(0, Math.min(30, wait));
        sleepCancelable(wait, cancelFlag, progress);

        for (int tries = 0; tries < 4; tries++) {
            if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            Web.Response linkReply = web.post(ajax, "action=k_get_download&ticket=" + RomSources.enc(ticket), variantUrl);
            if (linkReply.status == 403 || linkReply.status == 429 || linkReply.status >= 500)
                throw new Net.Problem("ROMSFUN tijdelijk niet beschikbaar (HTTP " + linkReply.status + ").");
            if (linkReply.status != 200)
                break;
            JSONObject linkJson;
            try {
                linkJson = new JSONObject(linkReply.body);
            } catch (Exception e) {
                break;
            }
            JSONObject data = linkJson.optJSONObject("data");
            if (linkJson.optBoolean("success") && data != null) {
                String url = data.optString("download_url");
                if (url.isEmpty()) {
                    Matcher hm = Pattern.compile("href=\"([^\"]+)\"").matcher(data.optString("html"));
                    if (hm.find())
                        url = RomSources.html(hm.group(1));
                }
                if (!url.isEmpty()) {
                    url = HexRom.encodePathSpaces(url);
                    URI uri = Net.https(url);
                    Net.require(isDownloadHost(uri.getHost()),
                            "ROMSFUN gaf een onbekende downloadserver terug.");
                    String fn = HexRom.safeFileFromUrl(url);
                    if (!Files.supported(fn.isEmpty() ? uri.getPath() : fn))
                        break;
                    if (game != null && (game.file == null || game.file.isEmpty()) && !fn.isEmpty())
                        game.file = fn;
                    return url;
                }
            }
            if (data != null && "too_early".equals(data.optString("code"))) {
                sleepCancelable(Math.max(1, Math.min(10, data.optInt("wait_left", 1))), cancelFlag, progress);
                continue;
            }
            break;
        }
        return null;
    }

    private static void sleepCancelable(int seconds, AtomicBoolean cancelFlag, Files.Progress progress)
            throws Exception {
        if (seconds <= 0)
            return;
        long end = System.currentTimeMillis() + seconds * 1000L;
        int lastShown = -1;
        while (true) {
            if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            if (progress != null)
                progress.check();
            long remMs = end - System.currentTimeMillis();
            if (remMs <= 0)
                return;
            int remSec = (int) ((remMs + 999L) / 1000L);
            if (progress != null && remSec != lastShown) {
                lastShown = remSec;
                progress.phase("ROMSFUN aftellen (" + remSec + " s)…");
            }
            try {
                Thread.sleep(Math.min(200L, remMs));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
        }
    }

    /** False for a variant that must never stand in for the base game of this offer. */
    static boolean isBaseVariant(String system, String title, String label) {
        if (Addons.supported(system) && Addons.isAddonKind(Addons.classify(system, label))
                && !Addons.isAddonKind(Addons.classify(system, title)))
            return false;
        Matcher m = NOT_RETAIL.matcher(label);
        while (m.find()) {
            String word = m.group(1).toLowerCase(Locale.ROOT);
            if (!title.toLowerCase(Locale.ROOT).contains(word.startsWith("proto") ? "proto" : word))
                return false;
        }
        return true;
    }

    static String resolveDownload(Net net, Catalog.Game game) throws Exception {
        return resolveDownload(net, game, RegionPref.AUTO, null, null);
    }

    static String resolveDownload(Net net, Catalog.Game game, int regionPref,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        RomSources.Offer offer = game == null ? null : game.offer;
        if (offer == null || !RomSources.ROMSFUN.equals(offer.type))
            throw new Net.Problem("Geen ROMSFUN-downloadinformatie.");
        Net.require(offer.key != null && KEY_PATTERN.matcher(offer.key).matches(),
                "Ongeldig ROMSFUN-speladres.");

        Web web = new Web(net, Web.BROWSER_UA, RomsFun::isRomsFunHost, cancelFlag);
        String main = BASE + "/download/" + offer.key;
        Web.Response page = web.get(main, null, 2 * Net.MB);
        Net.require(page.status == 200, "ROMSFUN-downloadpagina niet bereikbaar (HTTP " + page.status + ").");
        List<ReleaseFiles.Row> variants = ReleaseFiles.ordered(game, parseRows(page.body, offer.key), regionPref);
        int tried = 0, inspected = 0;
        for (ReleaseFiles.Row v : variants) {
            if (tried >= MAX_VARIANTS_TO_TRY || ++inspected > 12)
                break;
            if (Thread.currentThread().isInterrupted() || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            if (progress != null)
                progress.check();
            boolean[] open = {false};
            String url = resolveSingleVariant(web, v.url, main, null, cancelFlag, progress, open);
            if (url != null) {
                ReleaseFiles.verified(game, v, RomText.safeFileFromUrl(url), regionPref);
                return url;
            }
            // only variants that were really public count towards the limit
            if (open[0])
                tried++;
        }
        throw new Net.Problem("Geen openbare ROMSFUN-downloadlink gevonden. Probeer een andere uitgave.");
    }
}
