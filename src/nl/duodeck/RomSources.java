package nl.duodeck;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

/** One registry for every built-in ROM catalogue: role, priority, search, shelf and download resolution. */
final class RomSources {
    static final String BLUEROMS = BlueRoms.TYPE, HEXROM = HexRom.TYPE, CONSOLEROMS = ConsoleRoms.TYPE,
            RETROSTIC = Retrostic.TYPE, PS2CHD = Ps2Chd.TYPE;
    static final String ROMSFUN = "romsfun", EDGE = "edgeemu", IA = "internetarchive";

    static final class Spec {
        final String type, name, description, role;
        final int priority;

        Spec(String type, String name, String description, String role, int priority) {
            this.type = type;
            this.name = name;
            this.description = description;
            this.role = role;
            this.priority = priority;
        }
    }

    static final List<Spec> SPECS = Collections.unmodifiableList(Arrays.asList(
            new Spec(BLUEROMS, BlueRoms.NAME, BlueRoms.DESC, "Primair", 0),
            new Spec(ROMSFUN, "ROMSFUN",
                    "Grote publieke ROM-catalogus voor Nintendo, Sega, Sony, Atari en retro-computers. "
                            + "Downloadlinks worden pas opgehaald na de korte aftelling.",
                    "Primair", 10),
            new Spec(HEXROM, HexRom.NAME, HexRom.DESC, "Aanvullend", 20),
            new Spec(EDGE, "Edge Emulation",
                    "Snelle directe downloads voor klassieke Nintendo-, Sega-, Atari- en handheldsystemen. "
                            + "Geen wachtrij en geen aftelling.",
                    "Aanvullend", 30),
            new Spec(CONSOLEROMS, ConsoleRoms.NAME, ConsoleRoms.DESC, "Aanvullend", 40),
            new Spec(RETROSTIC, Retrostic.NAME, Retrostic.DESC, "Aanvullend", 50),
            new Spec(PS2CHD, Ps2Chd.NAME, Ps2Chd.DESC, "Specialist", 60),
            new Spec(IA, "Internet Archive",
                    "Open No-Intro-collecties als reserve voor cartridge-systemen. "
                            + "Eén download per titel, zonder account.",
                    "Fallback", 70)));

    static Spec spec(String type) {
        for (Spec s : SPECS)
            if (s.type.equals(type))
                return s;
        return null;
    }

    static String id(String type) {
        return type + ":";
    }

    static boolean is(String type) {
        return spec(type) != null;
    }

    static boolean is(Catalog.Source source) {
        return source != null && is(source.type);
    }

    static Catalog.Source source(String type) throws Exception {
        Spec s = spec(type);
        if (s == null)
            throw new IllegalArgumentException("Onbekende bron: " + type);
        return new Catalog.Source(new JSONObject().put("type", s.type).put("name", s.name));
    }

    static String name(String type) {
        Spec s = spec(type);
        return s == null ? type : s.name;
    }

    static int priority(Catalog.Source source) {
        Spec s = source == null ? null : spec(source.type);
        return s == null ? 100 : s.priority;
    }

    static String shortInfo(String type) {
        if (BLUEROMS.equals(type))
            return BlueRoms.PLATFORMS.size() + " consoles · Magnets";
        if (ROMSFUN.equals(type))
            return "Primair · " + RomsFun.supportedCount() + " consoles · ZIP";
        if (HEXROM.equals(type))
            return "3DS, Wii, GC, PS2, PSP, GBA, N64 · ZIP";
        if (EDGE.equals(type))
            return "Aanvullend · " + EdgeRoms.supportedCount() + " klassieke systemen · directe ZIP";
        if (CONSOLEROMS.equals(type))
            return ConsoleRoms.SCOPES.size() + " consoles · ZIP";
        if (RETROSTIC.equals(type))
            return Retrostic.SCOPES.size() + " consoles · ZIP";
        if (PS2CHD.equals(type))
            return "PlayStation 2 · compact CHD";
        if (IA.equals(type))
            return "Reserve · " + InternetArchive.SETS.size() + " No-Intro-sets · ZIP of 7Z";
        return "";
    }

    static boolean isDirect(String type) {
        return is(type) && !BLUEROMS.equals(type);
    }

    static boolean isDirect(Catalog.Game g) {
        return g != null && (g.hexrom != null || g.consoleroms != null || g.retrostic != null
                || g.ps2chd != null || g.offer != null);
    }

    static boolean supported(String type, String system) {
        if (BLUEROMS.equals(type))
            return BlueRoms.playable(system);
        if (ROMSFUN.equals(type))
            return RomsFun.supported(system);
        if (HEXROM.equals(type))
            return HexRom.supported(system);
        if (EDGE.equals(type))
            return EdgeRoms.supported(system);
        if (CONSOLEROMS.equals(type))
            return ConsoleRoms.supported(system);
        if (RETROSTIC.equals(type))
            return Retrostic.supported(system);
        if (PS2CHD.equals(type))
            return Ps2Chd.supported(system);
        if (IA.equals(type))
            return InternetArchive.supported(system);
        return false;
    }

    static final class Offer {
        final String type, title, system, key, downloadUrl, file, cover, region, genre, details;
        final String crc32, md5, sha1;
        final String edition, language, version, publisher;
        final long bytes;

        Offer(String type, String title, String system, String key, String downloadUrl, long bytes, String file,
                String cover, String region, String genre, String details, String crc32, String md5, String sha1) {
            this(type, title, system, key, downloadUrl, bytes, file, cover, region, genre, details,
                    crc32, md5, sha1, "", "—", "", "");
        }

        Offer(String type, String title, String system, String key, String downloadUrl, long bytes, String file,
                String cover, String region, String genre, String details, String crc32, String md5, String sha1,
                String edition, String language, String version, String publisher) {
            this.type = type;
            this.title = title;
            this.system = system;
            this.key = key;
            this.downloadUrl = downloadUrl == null ? "" : downloadUrl;
            this.bytes = bytes;
            this.file = file == null ? "" : file;
            this.cover = cover == null ? "" : cover;
            this.region = region == null || region.isEmpty() ? "—" : region;
            this.genre = genre == null ? "" : genre;
            this.details = details == null ? "" : details;
            this.crc32 = crc32 == null ? "" : crc32;
            this.md5 = md5 == null ? "" : md5;
            this.sha1 = sha1 == null ? "" : sha1;
            this.edition = edition == null ? "" : edition;
            this.language = language == null || language.isEmpty() ? "—" : language;
            this.version = version == null ? "" : version;
            this.publisher = publisher == null ? "" : publisher;
        }

        String identity() {
            return type + ":" + key;
        }

        Catalog.Game game() {
            Catalog.Game g = new Catalog.Game(title, system, name(type));
            g.offer = this;
            g.picture = cover;
            g.file = file;
            g.bytes = bytes;
            g.region = region;
            g.language = language;
            g.version = version;
            g.edition = edition;
            g.genre = genre;
            g.author = publisher;
            g.description = details;
            g.crc32 = crc32;
            g.md5 = md5;
            g.sha1 = sha1;
            return g;
        }
    }

    static List<Catalog.Game> fetch(Net net, String type, String q, String scope) throws Exception {
        return fetch(net, type, q, scope, 1);
    }

    static List<Catalog.Game> fetch(Net net, String type, String q, String scope, int page) throws Exception {
        if (BLUEROMS.equals(type))
            return BlueRoms.fetch(net, q, scope);
        if (HEXROM.equals(type))
            return HexRom.fetch(net, q, scope, page);
        if (CONSOLEROMS.equals(type))
            return ConsoleRoms.fetch(net, q, scope, page);
        if (RETROSTIC.equals(type))
            return Retrostic.fetch(net, q, scope, page);
        if (PS2CHD.equals(type))
            return Ps2Chd.fetch(net, q, scope, page);
        List<Offer> offers;
        if (ROMSFUN.equals(type))
            offers = RomsFun.search(net, q, scope, page);
        else if (EDGE.equals(type))
            offers = EdgeRoms.search(net, q, scope, page);
        else if (IA.equals(type))
            offers = InternetArchive.search(net, q, scope, page);
        else
            return Collections.emptyList();
        List<Catalog.Game> games = new ArrayList<>();
        for (Offer o : offers)
            games.add(o.game());
        return games;
    }

    private static final List<String> PREFERRED = Arrays.asList(
            "PS2", "PS1", "GBA", "SNES", "NES", "N64", "DS", "GC", "MD", "GB", "GBC", "PSP", "Saturn", "DC", "3DS", "Wii");

    /** Shelf browse: one console stays scoped; an all-systems shelf samples up to three supported systems. */
    static List<Catalog.Game> browseMany(Net net, String type, String query, List<String> targets, int page,
            ExecutorService pool) throws Exception {
        String q = query == null ? "" : query.trim();
        List<String> allow = new ArrayList<>();
        if (targets != null)
            for (String raw : targets) {
                String code = Systems.canonical(raw);
                if (code != null && supported(type, code) && !allow.contains(code))
                    allow.add(code);
            }
        if (allow.isEmpty())
            return Collections.emptyList();
        if (BLUEROMS.equals(type))
            return BlueRoms.browseMany(net, q, allow, page, pool).games;
        if (HEXROM.equals(type))
            return HexRom.browseMany(net, q, allow, page, pool);
        if (CONSOLEROMS.equals(type))
            return ConsoleRoms.browseMany(net, q, allow, page, pool);
        if (RETROSTIC.equals(type))
            return Retrostic.browseMany(net, q, allow, page, pool);
        if (PS2CHD.equals(type))
            return Ps2Chd.fetch(net, q, allow.get(0), page);
        // On unfiltered Home ("Alles" with no search query), don't hammer heavy Fallback/search-only sources
        // (Internet Archive multi-MB JSONs or Edge empty-query POSTs). They run on single-console, search & mirrors!
        if (q.isEmpty() && allow.size() > 1 && (IA.equals(type) || EDGE.equals(type)))
            return Collections.emptyList();
        if (!q.isEmpty() && (allow.size() == 1 || !IA.equals(type))) {
            List<Catalog.Game> hits = fetch(net, type, q, allow.size() == 1 ? allow.get(0) : null, page);
            if (allow.size() > 1)
                hits.removeIf(g -> !allow.contains(g.system));
            return hits;
        }
        List<String> pick = new ArrayList<>();
        for (String p : PREFERRED)
            if (allow.contains(p) && pick.size() < 3)
                pick.add(p);
        for (String p : allow)
            if (!pick.contains(p) && pick.size() < 3)
                pick.add(p);
        if (pick.size() == 1)
            return fetch(net, type, q, pick.get(0), page);
        List<List<Catalog.Game>> buckets = new ArrayList<>();
        int ok = 0;
        Exception firstErr = null;
        if (pool != null && !pool.isShutdown()) {
            List<Future<List<Catalog.Game>>> futs = new ArrayList<>();
            for (String sys : pick)
                futs.add(pool.submit(() -> fetch(net, type, q, sys, page)));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16);
            for (Future<List<Catalog.Game>> f : futs) {
                try {
                    long rem = Math.max(1L, deadline - System.nanoTime());
                    buckets.add(f.get(rem, TimeUnit.NANOSECONDS));
                    ok++;
                } catch (ExecutionException ee) {
                    if (firstErr == null)
                        firstErr = ee.getCause() instanceof Exception ? (Exception) ee.getCause() : ee;
                    buckets.add(Collections.emptyList());
                } catch (InterruptedException ie) {
                    for (Future<List<Catalog.Game>> x : futs)
                        x.cancel(true);
                    Thread.currentThread().interrupt();
                    if (firstErr == null)
                        firstErr = ie;
                    buckets.add(Collections.emptyList());
                    break;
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
                    buckets.add(fetch(net, type, q, sys, page));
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
        List<Catalog.Game> merged = new ArrayList<>();
        for (int idx = 0; merged.size() < 120; idx++) {
            boolean any = false;
            for (List<Catalog.Game> b : buckets) {
                if (idx < b.size()) {
                    merged.add(b.get(idx));
                    any = true;
                    if (merged.size() >= 120)
                        break;
                }
            }
            if (!any)
                break;
        }
        return merged;
    }

    static String resolveDownload(Net net, Catalog.Game game) throws Exception {
        return resolveDownload(net, game, RegionPref.AUTO, null, null);
    }

    static String resolveDownload(Net net, Catalog.Game game, int regionPref,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        if (game == null)
            throw new Net.Problem("Geen broninformatie voor deze download.");
        if (game.hexrom != null)
            return HexRom.resolveDownload(net, game, regionPref);
        if (game.consoleroms != null)
            return ConsoleRoms.resolveDownload(net, game);
        if (game.retrostic != null)
            return Retrostic.resolveDownload(net, game);
        if (game.ps2chd != null)
            return Ps2Chd.resolveDownload(net, game);
        if (game.blue != null)
            return BlueRoms.selected(net, game);
        Offer o = game.offer;
        if (o == null)
            throw new Net.Problem("Geen broninformatie voor deze download.");
        if (ROMSFUN.equals(o.type))
            return RomsFun.resolveDownload(net, game, regionPref, cancelFlag, progress);
        if (EDGE.equals(o.type) || IA.equals(o.type)) {
            Net.require(o.downloadUrl != null && o.downloadUrl.startsWith("https://"),
                    "Geen directe downloadlink beschikbaar.");
            DirectDownloader.validateUrl(o.downloadUrl, false);
            return o.downloadUrl;
        }
        throw new Net.Problem("Onbekende bron.");
    }

    /** Hardened allowlist for ROMSFUN cover images (no traversal, query strings, or non-image paths). */
    static boolean picture(String raw) {
        if (raw == null || raw.isEmpty())
            return false;
        try {
            java.net.URI u = Net.https(raw);
            String h = u.getHost().toLowerCase(Locale.ROOT);
            if (!h.equals("romsfun.com") && !h.equals("www.romsfun.com"))
                return false;
            if (u.getRawQuery() != null)
                return false;
            String tail = u.getRawPath();
            if (tail == null || !tail.startsWith("/wp-content/uploads/")
                    || tail.contains("..") || tail.contains("spinner")
                    || tail.matches("(?i).*%(?:2e|2f|5c).*"))
                return false;
            String dec = Net.decodePercent(tail);
            if (dec.contains("..") || dec.contains("\\"))
                return false;
            return tail.matches("(?i)/wp-content/uploads/[A-Za-z0-9_.%()+'!&~$@/-]{1,280}\\.(?:png|jpe?g|webp|gif)");
        } catch (Exception e) {
            return false;
        }
    }

    static String enc(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }

    static String form(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    static String encodePath(String path) {
        StringBuilder out = new StringBuilder();
        for (String part : path.split("/", -1)) {
            if (out.length() > 0)
                out.append('/');
            out.append(enc(part));
        }
        return out.toString();
    }

    static String stripTags(String html) {
        if (html == null)
            return "";
        String s = html.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?s)<[^>]+>", " ");
        return html(s).replaceAll("\\s+", " ").trim();
    }

    /** Single-pass HTML entity decoder (delegates to BlueRoms.unescape to prevent &amp;lt; double-decoding). */
    static String html(String value) {
        if (value == null || value.indexOf('&') < 0)
            return value == null ? "" : value;
        return BlueRoms.unescape(value);
    }

    static long parseSize(String text) {
        if (text == null)
            return 0;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?i)([0-9]+(?:[.,][0-9]+)?)\\s*(bytes?|[kmgt]i?b|[kmgt])\\b").matcher(text);
        if (!m.find())
            return 0;
        try {
            double n = Double.parseDouble(m.group(1).replace(',', '.'));
            String u = m.group(2).toLowerCase(Locale.ROOT);
            double mult = u.startsWith("t") ? 1024d * 1024 * 1024 * 1024
                    : u.startsWith("g") ? 1024d * 1024 * 1024
                    : u.startsWith("m") ? 1024d * 1024
                    : u.startsWith("k") ? 1024d : 1d;
            return (long) (n * mult);
        } catch (Exception e) {
            return 0;
        }
    }
}
