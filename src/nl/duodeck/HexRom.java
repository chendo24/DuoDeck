package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

/**
 * Live browse/search on HexRom (public multi-console ROM archive).
 * Uses strict host validation, zero anti-bot bypasses, and lazy direct HTTPS ZIP resolution
 * exclusively when the user explicitly confirms a download.
 */
final class HexRom {
    static final String TYPE = "hexrom", ID = TYPE + ":", NAME = "HexRom",
            BASE = "https://hexrom.com";
    static final String DESC = "3DS, Wii, GameCube, PS2, PSP, GBA, N64 en meer.";
    static final int MAX_RESULTS = 48, MAX_READ = 2 * MB;
    static final Map<String, String> PLATFORMS, SCOPES, LABEL_MAP;
    static {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("nintendo-3ds", "3DS");
        p.put("nintendo-ds", "DS");
        p.put("gameboy-advance", "GBA");
        p.put("gameboy-color", "GBC");
        p.put("gameboy", "GB");
        p.put("nintendo-64", "N64");
        p.put("snes", "SNES");
        p.put("super-nintendo", "SNES");
        p.put("nintendo", "NES");
        p.put("gamecube", "GC");
        p.put("nintendo-wii", "Wii");
        p.put("nintendo-famicom-disk-system", "FDS");
        p.put("nintendo-virtual-boy", "VB");
        p.put("playstation", "PS1");
        p.put("playstation-2", "PS2");
        p.put("playstation-portable", "PSP");
        p.put("ps-vita", "Vita");
        p.put("sega-genesis", "MD");
        p.put("sega-master-system", "SMS");
        p.put("game-gear", "GG");
        p.put("sega-32x", "32X");
        p.put("dreamcast", "DC");
        p.put("mame-037b11", "MAME");
        p.put("neo-geo", "NeoGeo");
        p.put("neo-geo-pocket", "NGP");
        p.put("neo-geo-pocket-color", "NGPC");
        p.put("turbografx-16", "PCE");
        p.put("atari-2600", "A2600");
        p.put("atari-5200-supersystem", "A5200");
        p.put("atari-7800-prosystem", "A7800");
        p.put("atari-lynx", "Lynx");
        p.put("atari-jaguar", "Jaguar");
        p.put("wonderswan", "WS");
        p.put("microsoft-xbox", "Xbox");
        p.put("xbox-360", "Xbox360");
        p.put("commodore-64", "C64");
        p.put("amiga-500", "Amiga");
        PLATFORMS = Collections.unmodifiableMap(p);
        Map<String, String> s = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : p.entrySet())
            s.putIfAbsent(e.getValue(), e.getKey());
        SCOPES = Collections.unmodifiableMap(s);
        Map<String, String> l = new HashMap<>();
        l.put("nintendo 3ds", "3DS");
        l.put("3ds", "3DS");
        l.put("nintendo ds", "DS");
        l.put("nds", "DS");
        l.put("gameboy advance", "GBA");
        l.put("game boy advance", "GBA");
        l.put("gba", "GBA");
        l.put("gameboy color", "GBC");
        l.put("game boy color", "GBC");
        l.put("gbc", "GBC");
        l.put("gameboy", "GB");
        l.put("game boy", "GB");
        l.put("gb", "GB");
        l.put("nintendo 64", "N64");
        l.put("n64", "N64");
        l.put("super nintendo", "SNES");
        l.put("snes", "SNES");
        l.put("nintendo", "NES");
        l.put("nes", "NES");
        l.put("gamecube", "GC");
        l.put("nintendo gamecube", "GC");
        l.put("gc", "GC");
        l.put("nintendo wii", "Wii");
        l.put("wii", "Wii");
        l.put("playstation", "PS1");
        l.put("playstation 1", "PS1");
        l.put("ps1", "PS1");
        l.put("psx", "PS1");
        l.put("playstation 2", "PS2");
        l.put("ps2", "PS2");
        l.put("playstation portable", "PSP");
        l.put("psp", "PSP");
        l.put("ps vita", "Vita");
        l.put("playstation vita", "Vita");
        l.put("sega genesis", "MD");
        l.put("mega drive", "MD");
        l.put("sega master system", "SMS");
        l.put("game gear", "GG");
        l.put("sega game gear", "GG");
        l.put("sega 32x", "32X");
        l.put("dreamcast", "DC");
        l.put("sega dreamcast", "DC");
        l.put("neo geo", "NeoGeo");
        l.put("mame", "MAME");
        l.put("turbografx-16", "PCE");
        l.put("wonderswan", "WS");
        l.put("microsoft xbox", "Xbox");
        l.put("xbox 360", "Xbox360");
        l.put("mame 0.37b11", "MAME");
        l.put("atari 2600", "A2600");
        l.put("a2600", "A2600");
        l.put("atari 5200 supersystem", "A5200");
        l.put("atari 7800 prosystem", "A7800");
        l.put("atari lynx", "Lynx");
        l.put("atari jaguar", "Jaguar");
        l.put("nintendo famicom disk system", "FDS");
        l.put("famicom disk system", "FDS");
        l.put("nintendo virtual boy", "VB");
        l.put("virtual boy", "VB");
        l.put("amiga 500", "Amiga");
        l.put("commodore 64", "C64");
        l.put("c64", "C64");
        l.put("neo geo pocket", "NGP");
        l.put("neo geo pocket color", "NGPC");
        LABEL_MAP = Collections.unmodifiableMap(l);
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
        return SCOPES.containsKey(system) && Systems.hasFolder(system);
    }
    static String encodePathSpaces(String url) {
        if (url == null)
            return "";
        String s = BlueRoms.unescape(url).trim();
        if (s.isEmpty())
            return "";
        int schemeEnd = s.indexOf("://");
        int pathStart = schemeEnd >= 0 ? s.indexOf('/', schemeEnd + 3) : 0;
        if (pathStart < 0)
            return s;
        int qIdx = s.indexOf('?', pathStart);
        int end = qIdx >= 0 ? qIdx : s.length();
        String prefix = s.substring(0, pathStart);
        String path = s.substring(pathStart, end);
        String suffix = end < s.length() ? s.substring(end) : "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        out.append(prefix);
        for (int i = 0; i < path.length(); i++) {
            char ch = path.charAt(i);
            if (ch == '%' && i + 2 < path.length()
                    && Character.digit(path.charAt(i + 1), 16) >= 0
                    && Character.digit(path.charAt(i + 2), 16) >= 0) {
                out.append(ch).append(path.charAt(i + 1)).append(path.charAt(i + 2));
                i += 2;
                continue;
            }
            if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')
                    || ch == '/' || ch == '-' || ch == '_' || ch == '.' || ch == '~'
                    || ch == '!' || ch == '$' || ch == '&' || ch == '(' || ch == ')'
                    || ch == '*' || ch == '+' || ch == ',' || ch == ';' || ch == '='
                    || ch == ':' || ch == '@') {
                out.append(ch);
            } else {
                byte[] utf8 = String.valueOf(ch).getBytes(StandardCharsets.UTF_8);
                for (byte b : utf8)
                    out.append(String.format(Locale.ROOT, "%%%02X", b & 0xff));
            }
        }
        if (!suffix.isEmpty())
            out.append(suffix.replace(" ", "%20").replace("#", "%23"));
        return out.toString();
    }
    static String sanitizeFileName(String raw) {
        try {
            if (raw == null || raw.isEmpty())
                return "";
            String cleaned = raw
                    .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}]+", "_")
                    .trim();
            while (cleaned.startsWith(".") || cleaned.startsWith("_"))
                cleaned = cleaned.substring(1).trim();
            while (cleaned.endsWith("."))
                cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
            if (cleaned.length() > 148) {
                int dot = cleaned.lastIndexOf('.');
                if (dot > 0 && cleaned.length() - dot <= 8)
                    cleaned = cleaned.substring(0, 148 - (cleaned.length() - dot)) + cleaned.substring(dot);
                else
                    cleaned = cleaned.substring(0, 148);
            }
            return cleaned.isEmpty() ? "" : Files.safe(cleaned);
        } catch (Exception ignored) {
            return "";
        }
    }
    static String safeFileFromUrl(String url) {
        try {
            if (url == null)
                return "";
            String cleanUrl = url;
            int cut = cleanUrl.indexOf('#');
            if (cut >= 0) cleanUrl = cleanUrl.substring(0, cut);
            cut = cleanUrl.indexOf('?');
            if (cut >= 0) cleanUrl = cleanUrl.substring(0, cut);
            int slash = cleanUrl.lastIndexOf('/');
            if (slash <= 0 || slash + 1 >= cleanUrl.length())
                return "";
            return sanitizeFileName(android.net.Uri.decode(cleanUrl.substring(slash + 1)));
        } catch (Exception ignored) {
            return "";
        }
    }
    static boolean picture(String link) {
        if (link == null || !link.startsWith(BASE + "/"))
            return false;
        String tail = link.substring(BASE.length());
        if (tail.contains("..") || tail.contains("?") || tail.contains("spinner")
                || tail.matches("(?i).*%(?:2e|2f|5c).*"))
            return false;
        try {
            String dec = decodePercent(tail);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
        } catch (Exception bad) {
            return false;
        }
        return tail.matches("(?i)/(?:wp-content/uploads|images)/[A-Za-z0-9_.%()+'!&~$@/-]{1,260}\\.(?:png|jpe?g|webp|gif)");
    }

    static final class Offer {
        final String title, system, slug, cover, genre;
        Offer(String title, String system, String slug, String cover, String genre) {
            this.title = title;
            this.system = system;
            this.slug = slug;
            this.cover = cover == null ? "" : cover;
            this.genre = genre == null ? "" : genre;
        }
        String identity() {
            return slug;
        }
        Game game() {
            Game g = new Game(title, system, NAME);
            g.hexrom = this;
            g.picture = cover;
            g.genre = genre;
            g.description = (genre != null && !genre.isEmpty() ? genre + " · " : "") + Systems.label(system);
            return g;
        }
    }

    static final Pattern LD_JSON = Pattern.compile(
            "(?s)<script[^>]*type=\"application/ld\\+json\"[^>]*>(.*?)</script>"),
            CARD = Pattern.compile("(?s)<div class=\"custom-card\">(.*?)</a>\\s*</div>"),
            CARD_TAG = Pattern.compile("(?s)<div class=\"tag[^\"]*\">([^<]{1,80})</div>"),
            CARD_IMG = Pattern.compile("<img[^>]+src=\"(https://hexrom\\.com/[^\"]{1,280}\\.(?:png|jpe?g|webp|gif))\""),
            CARD_TITLE = Pattern.compile("(?s)<h2>([^<]{1,180})</h2>"),
            CARD_SYS = Pattern.compile("(?s)<p>\\s*([^<]{1,200}?)\\s*</p>"),
            CARD_LINK = Pattern.compile("<a[^>]+href=\"https://hexrom\\.com/([a-z0-9-]{2,140})/\""),
            DL_LINK = Pattern.compile(
                    "href=\"(https://s[0-9]{1,3}\\.hexrom\\.com/rom/[^\"]{1,500}\\.(?:zip|7z|iso|chd|cia|3ds|nds|gba|gbc|gb|nes|sfc|z64|rvz|wbfs|cso|nsp|xci|pbp))\"",
                    Pattern.CASE_INSENSITIVE),
            PAREN_SUFFIX = Pattern.compile("\\s*\\(([^()]{1,32})\\)\\s*$"),
            BIOS_WORD = Pattern.compile("\\bbios\\b");

    static String resolveSystem(String raw, String fallback) {
        if (raw != null && !raw.trim().isEmpty()) {
            String low = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (low.contains("emulator") || BIOS_WORD.matcher(low).find())
                return "";
            String cleaned = low.replaceAll("\\s+roms?$", "").trim();
            String mapped = LABEL_MAP.get(cleaned);
            if (mapped != null)
                return mapped;
            String canon = Systems.canonical(cleaned);
            if (canon != null)
                return canon;
            Matcher pm = PAREN_SUFFIX.matcher(cleaned);
            if (pm.find()) {
                String base = cleaned.substring(0, pm.start()).trim();
                if (!base.isEmpty()) {
                    mapped = LABEL_MAP.get(base);
                    if (mapped != null)
                        return mapped;
                    canon = Systems.canonical(base);
                    if (canon != null)
                        return canon;
                }
                String inner = pm.group(1).trim();
                if (!inner.isEmpty()) {
                    mapped = LABEL_MAP.get(inner);
                    if (mapped != null)
                        return mapped;
                    canon = Systems.canonical(inner);
                    if (canon != null)
                        return canon;
                }
            }
            return "";
        }
        return fallback != null ? fallback : "";
    }

    static String getHtml(Net net, String url) throws Exception {
        java.net.URI u = https(url);
        require("hexrom.com".equalsIgnoreCase(u.getHost()), "Onbekend HexRom-adres.");
        try (Reply r = net.transport.send(u, null, null, null)) {
            require(r.status == 200, "HexRom tijdelijk niet beschikbaar (HTTP " + r.status + ").");
            require(r.type.contains("html"), "Onverwacht antwoord van HexRom.");
            return new String(read(r.in, MAX_READ), StandardCharsets.UTF_8);
        }
    }

    static List<Offer> parse(String html, String scope) {
        return parse(html, scope, true);
    }

    static List<Offer> parse(String html, String scope, boolean isBrowse) {
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        // 1. Parse clean <div class="custom-card"> entries (search & catalog pages)
        Matcher cm = CARD.matcher(html);
        while (cm.find() && out.size() < MAX_RESULTS) {
            String block = cm.group(1);
            Matcher lm = CARD_LINK.matcher(block);
            if (!lm.find())
                continue;
            String slug = lm.group(1);
            if (slug.equals("roms") || slug.equals("emulators") || slug.equals("bios")
                    || slug.equals("rom-category") || !seen.add(slug))
                continue;
            Matcher tm = CARD_TITLE.matcher(block);
            if (!tm.find())
                continue;
            String title = BlueRoms.title(tm.group(1));
            if (title.isEmpty() || title.matches("(?i).*(?:https?://|magnet:|apikey=|token=).*"))
                continue;
            Matcher sm = CARD_SYS.matcher(block);
            // On global search pages (isBrowse == false), never misassign untagged items to scope!
            String sys = resolveSystem(sm.find() ? BlueRoms.title(sm.group(1)) : "", isBrowse ? scope : "");
            if (sys.isEmpty() || !Systems.hasFolder(sys))
                continue;
            if (scope != null && !scope.isEmpty() && !scope.equals(sys))
                continue;
            String cover = "";
            Matcher im = CARD_IMG.matcher(block);
            while (im.find()) {
                String cand = encodePathSpaces(im.group(1));
                if (picture(cand)) {
                    cover = cand;
                    break;
                }
            }
            String genre = "";
            Matcher gm = CARD_TAG.matcher(block);
            if (gm.find()) {
                genre = clean(BlueRoms.title(gm.group(1)), 42);
                String gLow = genre.toLowerCase(Locale.ROOT);
                if (gLow.contains("emulator") || BIOS_WORD.matcher(gLow).find())
                    continue;
            }
            out.add(new Offer(title, sys, slug, cover, genre));
        }
        // 2. Also parse structured Schema.org ItemList JSON-LD on console browse pages ONLY!
        if (isBrowse && out.isEmpty() && scope != null && !scope.isEmpty() && Systems.hasFolder(scope)) {
            Matcher jm = LD_JSON.matcher(html);
            while (jm.find() && out.size() < MAX_RESULTS) {
                String raw = jm.group(1);
                if (!raw.contains("ItemList"))
                    continue;
                try {
                    JSONObject obj = new JSONObject(raw);
                    JSONArray graph = obj.optJSONArray("@graph");
                    if (graph == null)
                        graph = new JSONArray().put(obj);
                    for (int i = 0; i < graph.length(); i++) {
                        JSONObject node = graph.optJSONObject(i);
                        if (node == null || !"ItemList".equals(node.optString("@type")))
                            continue;
                        JSONArray items = node.optJSONArray("itemListElement");
                        if (items == null)
                            continue;
                        for (int j = 0; j < items.length() && out.size() < MAX_RESULTS; j++) {
                            JSONObject el = items.optJSONObject(j);
                            JSONObject item = el == null ? null : el.optJSONObject("item");
                            if (item == null)
                                continue;
                            String itemUrl = item.optString("url", "");
                            if (!itemUrl.startsWith(BASE + "/"))
                                continue;
                            String slug = itemUrl.substring((BASE + "/").length()).replaceAll("/+$", "");
                            if (!slug.matches("[a-z0-9-]{2,140}") || !seen.add(slug))
                                continue;
                            String title = BlueRoms.title(item.optString("name", ""));
                            if (title.isEmpty())
                                continue;
                            String cover = encodePathSpaces(item.optString("image", ""));
                            if (!picture(cover))
                                cover = "";
                            out.add(new Offer(title, scope, slug, cover, ""));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }
        return out;
    }

    static List<Game> fetch(Net net, String query, String scope) throws Exception {
        return fetch(net, query, scope, 1);
    }

    static List<Game> fetch(Net net, String query, String scope, int page) throws Exception {
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        String url;
        String effectiveScope = scope;
        if (!q.isEmpty()) {
            url = BASE + "/?s=" + enc(q);
        } else {
            effectiveScope = (scope != null && !scope.isEmpty()) ? scope : "3DS";
            String slug = SCOPES.get(effectiveScope);
            if (slug == null)
                return Collections.emptyList();
            url = BASE + "/roms/" + slug + (page > 1 ? "/page/" + page + "/" : "/");
        }
        List<Offer> offers = parse(getHtml(net, url), effectiveScope, q.isEmpty());
        List<Game> out = new ArrayList<>(offers.size());
        for (Offer o : offers)
            out.add(o.game());
        return out;
    }

    static List<Game> browseMany(Net net, String query, List<String> targets, int page, ExecutorService pool)
            throws Exception {
        String q = BlueRoms.query(query);
        if (q.isEmpty() && query != null && !query.trim().isEmpty())
            return Collections.emptyList();
        if (!q.isEmpty()) {
            String singleScope = (targets != null && targets.size() == 1) ? targets.get(0) : null;
            List<Game> hits = fetch(net, q, singleScope, 1);
            if (targets != null && targets.size() > 1) {
                Set<String> allow = new HashSet<>(targets);
                hits.removeIf(g -> !allow.contains(g.system));
            }
            return hits;
        }
        if (targets == null || targets.isEmpty())
            return Collections.emptyList();
        if (targets.size() == 1)
            return fetch(net, "", targets.get(0), page);
        List<String> preferred = Arrays.asList("3DS", "GBA", "N64", "PS2", "DS", "GC", "SNES", "PSP");
        List<String> pick = new ArrayList<>();
        for (String p : preferred)
            if (targets.contains(p) && supported(p) && pick.size() < 3)
                pick.add(p);
        for (String t : targets)
            if (supported(t) && !pick.contains(t) && pick.size() < 3)
                pick.add(t);
        if (pick.isEmpty())
            return Collections.emptyList();
        List<List<Game>> buckets = new ArrayList<>();
        int ok = 0;
        Exception firstErr = null;
        if (pool != null && !pool.isShutdown() && pick.size() > 1) {
            List<Future<List<Game>>> futs = new ArrayList<>();
            for (String sys : pick)
                futs.add(pool.submit(() -> fetch(net, "", sys, page)));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16);
            for (Future<List<Game>> f : futs) {
                try {
                    long rem = Math.max(1L, deadline - System.nanoTime());
                    buckets.add(f.get(rem, TimeUnit.NANOSECONDS));
                    ok++;
                } catch (ExecutionException ee) {
                    if (firstErr == null)
                        firstErr = ee.getCause() instanceof Exception ? (Exception) ee.getCause() : ee;
                    buckets.add(Collections.emptyList());
                } catch (InterruptedException ie) {
                    f.cancel(true);
                    Thread.currentThread().interrupt();
                    if (firstErr == null)
                        firstErr = ie;
                    buckets.add(Collections.emptyList());
                } catch (Exception e) {
                    f.cancel(true);
                    if (firstErr == null)
                        firstErr = e;
                    buckets.add(Collections.emptyList());
                }
            }
        } else {
            for (String sys : pick) {
                try {
                    buckets.add(fetch(net, "", sys, page));
                    ok++;
                } catch (Exception e) {
                    if (firstErr == null)
                        firstErr = e;
                    buckets.add(Collections.emptyList());
                }
            }
        }
        if (ok == 0 && firstErr != null)
            throw firstErr;
        List<Game> merged = new ArrayList<>();
        for (int idx = 0; merged.size() < MAX_RESULTS; idx++) {
            boolean any = false;
            for (List<Game> b : buckets) {
                if (idx < b.size()) {
                    merged.add(b.get(idx));
                    any = true;
                    if (merged.size() >= MAX_RESULTS)
                        break;
                }
            }
            if (!any)
                break;
        }
        return merged;
    }

    /** Resolves one verified direct HTTPS ROM file URL from HexRom on explicit download. */
    static String resolveDownload(Net net, Game g) throws Exception {
        return resolveDownload(net, g, RegionPref.AUTO);
    }

    static String resolveDownload(Net net, Game g, int regionPref) throws Exception {
        require(g != null && g.hexrom != null, "Geen geldige HexRom-uitgave.");
        Offer o = g.hexrom;
        require(o.slug.matches("[a-z0-9-]{2,140}"), "Ongeldig HexRom-speladres.");
        String html = getHtml(net, BASE + "/" + o.slug + "/download/");
        Matcher dm = DL_LINK.matcher(html);
        String best = null;
        int bestScore = Integer.MIN_VALUE;
        while (dm.find()) {
            String raw = encodePathSpaces(dm.group(1));
            String decoded = android.net.Uri.decode(raw);
            String lower = decoded.toLowerCase(Locale.ROOT);
            int regRank = RegionPref.rankFileName(decoded, regionPref);
            int score = (6 - Math.min(6, regRank)) * 6;
            if (lower.contains("rev 1") || lower.contains("rev 2"))
                score += 4;
            if (lower.contains("(demo)") || lower.contains("(kiosk)") || lower.contains("(beta)")
                    || lower.contains("(proto)"))
                score -= 50;
            if (lower.contains("_cia_"))
                score -= 12;
            if (lower.endsWith(".zip") || lower.endsWith(".7z") || lower.endsWith(".chd"))
                score += 8;
            if (score > bestScore) {
                bestScore = score;
                best = raw;
            }
        }
        require(best != null, "Geen directe downloadlink gevonden bij HexRom.");
        java.net.URI checked = https(best);
        String host = checked.getHost() == null ? "" : checked.getHost().toLowerCase(Locale.ROOT);
        require(host.matches("s[0-9]{1,3}\\.hexrom\\.com"), "Onbekende downloadserver van HexRom.");
        Box.magnet(best);
        String fn = safeFileFromUrl(best);
        if (!fn.isEmpty())
            g.file = fn;
        return best;
    }
}
