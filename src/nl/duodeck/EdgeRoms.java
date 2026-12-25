package nl.duodeck;

import java.util.*;
import java.util.regex.*;

/** Edge Emulation public search and direct ZIP downloads with No-Intro metadata & Libretro boxart. */
final class EdgeRoms {
    static final String TYPE = RomSources.EDGE;
    static final String ID = TYPE + ":";
    static final String BASE = "https://edgeemu.net";
    static final int MAX_RESULTS = 60;
    static final Map<String, String> SLUGS = new LinkedHashMap<>();
    static final Map<String, String> BY_SLUG = new LinkedHashMap<>();

    private static void map(String code, String slug) {
        SLUGS.put(code, slug);
        BY_SLUG.put(slug, code);
    }

    static {
        map("A2600", "atari-2600");
        map("A5200", "atari-5200");
        map("A7800", "atari-7800");
        map("Jaguar", "atari-jaguar");
        map("JaguarCD", "atari-jaguar-cd");
        map("Lynx", "atari-lynx");
        map("AtariST", "atari-st");
        map("WS", "bandai-wonderswan");
        map("Coleco", "colecovision");
        map("C64", "commodore-64");
        map("Amiga", "commodore-amiga");
        map("CD32", "commodore-amiga-cd32");
        map("Plus4", "commodore-plus-4");
        map("VIC20", "commodore-vic-20");
        map("ChannelF", "fairchild-channel-f");
        map("Vectrex", "gce-vectrex");
        map("MSX", "microsoft-msx");
        map("PCECD", "nec-pc-engine-cd-turbografx-cd");
        map("SuperGrafx", "nec-pc-engine-supergrafx");
        map("PCE", "nec-pc-engine-turbografx-16");
        map("DS", "nintendo-ds");
        map("FDS", "nintendo-fds");
        map("GB", "nintendo-gameboy");
        map("GBA", "nintendo-gameboy-advance");
        map("GBC", "nintendo-gameboy-color");
        map("GC", "nintendo-gamecube");
        map("N64", "nintendo-64");
        map("NES", "nintendo-nes");
        map("Satellaview", "nintendo-satellaview");
        map("VB", "nintendo-virtualboy");
        map("SNES", "nintendo-snes");
        map("3DO", "panasonic-3do");
        map("CDi", "philips-cdi");
        map("32X", "sega-32x");
        map("DC", "sega-dreamcast");
        map("GG", "sega-gamegear");
        map("SMS", "sega-sms");
        map("MegaCD", "sega-cd");
        map("MD", "sega-genesis");
        map("Pico", "sega-pico");
        map("Saturn", "sega-saturn");
        map("SG1000", "sega-sg1000");
        map("ZX", "sinclair-zx-spectrum-3");
        map("NeoCD", "snk-neo-geo-cd");
        map("NGPC", "snk-ngpc");
        map("Supervision", "watara-supervision");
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

    static List<RomSources.Offer> search(Net net, String q, String scope) throws Exception {
        return search(net, q, scope, 1);
    }

    static List<RomSources.Offer> search(Net net, String q, String scope, int page) throws Exception {
        if (page > 1)
            return Collections.emptyList();
        String code = scope == null || scope.isEmpty() ? null : Systems.canonical(scope);
        if (scope != null && !scope.isEmpty() && (code == null || !supported(code)))
            return Collections.emptyList();
        String slug = code == null ? "all" : SLUGS.get(code);
        Web web = new Web(net, Web.BROWSER_UA, h -> "edgeemu.net".equals(h) || "www.edgeemu.net".equals(h));
        Web.Response r = web.post(BASE + "/search.php",
                "search=" + RomSources.form(q == null ? "" : q.trim()) + "&system=" + RomSources.form(slug),
                BASE + "/");
        Net.require(r.status == 200, "Edge Emulation is niet bereikbaar (HTTP " + r.status + ").");
        List<RomSources.Offer> out = new ArrayList<>();
        Matcher m = Pattern.compile("<details[^>]*data-name=\"([^\"]+)\"[^>]*>(.*?)</details>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(r.body);
        while (m.find() && out.size() < MAX_RESULTS) {
            String dataName = RomSources.html(m.group(1)).trim();
            if (dataName.toLowerCase(Locale.ROOT).endsWith(".rar"))
                continue; // Unsupported archive format
            String block = m.group(2);
            Matcher href = Pattern.compile("<a[^>]*href=\"(/download/([^/\"]+)/[^\"]+)\"[^>]*>",
                    Pattern.CASE_INSENSITIVE).matcher(block);
            if (!href.find())
                continue;
            String rawPath = RomSources.html(href.group(1));
            if (rawPath.contains("..") || rawPath.contains("?") || rawPath.contains("\\"))
                continue;
            String resultSlug = href.group(2);
            String system = BY_SLUG.get(resultSlug);
            if (system == null || !Systems.hasFolder(system))
                continue;
            if (code != null && !system.equals(code))
                continue;
            Matcher sum = Pattern.compile("<summary[^>]*>(.*?)</summary>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
                    .matcher(block);
            String rawTitle = sum.find() ? RomSources.stripTags(sum.group(1))
                    : dataName.replaceFirst("(?i)\\.(zip|7z)$", "");
            if (rawTitle.isEmpty())
                continue;
            String cleanTitle = Guide.title(rawTitle);
            String region = Guide.parseRegion(rawTitle);
            String lang = Guide.parseLanguage(rawTitle);
            String version = Guide.parseVersion(rawTitle);
            String sizeText = "";
            Matcher size = Pattern.compile("<a[^>]*href=\"/download/[^\"]+\"[^>]*>.*?</a>\\s*\\(\\s*<span[^>]*>([^<]+)</span>",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(block);
            if (size.find())
                sizeText = size.group(1);
            long bytes = RomSources.parseSize(sizeText);
            String hash = "";
            Matcher hm = Pattern.compile("(?i)hash:\\s*<span[^>]*>([^<]+)</span>").matcher(block);
            if (hm.find())
                hash = RomSources.html(hm.group(1)).trim();
            String crc32 = "", md5 = "", sha1 = "";
            if (hash.matches("(?i)[0-9a-f]{8}"))
                crc32 = hash.toLowerCase(Locale.ROOT);
            else if (hash.matches("(?i)[0-9a-f]{32}"))
                md5 = hash.toLowerCase(Locale.ROOT);
            else if (hash.matches("(?i)[0-9a-f]{40}"))
                sha1 = hash.toLowerCase(Locale.ROOT);
            else if (!hash.isEmpty() && hash.length() <= 16)
                crc32 = hash;
            String url = HexRom.encodePathSpaces(BASE + rawPath);
            try {
                DirectDownloader.validateUrl(url, false);
            } catch (Exception badUrl) {
                continue;
            }
            String key = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
            // Instant official Libretro boxart for exact No-Intro/Redump release names!
            String cover = Guide.all.containsKey(system) ? Guide.all.get(system).thumbnail(rawTitle) : "";
            String desc = Systems.label(system) + (region.equals("—") ? "" : " · " + region);
            String safeName = HexRom.sanitizeFileName(dataName);
            if (safeName.isEmpty())
                safeName = HexRom.safeFileFromUrl(url);
            if (safeName.isEmpty())
                safeName = dataName;
            out.add(new RomSources.Offer(RomSources.EDGE, cleanTitle, system, key, url, bytes, safeName,
                    cover, region, "", desc, crc32, md5, sha1, rawTitle, lang, version, ""));
        }
        return out;
    }
}
