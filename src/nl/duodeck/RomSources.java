package nl.duodeck;

import android.content.SharedPreferences;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.json.JSONObject;

/**
 * Single source of truth for all 10 built-in ROM catalogues:
 * metadata, UI badges/hints, speed tiers, host security allowlists, shelf browse,
 * addon delegation, and direct/magnet download resolution.
 */
final class RomSources {
    static final String BLUEROMS = BlueRoms.TYPE, HEXROM = HexRom.TYPE, CONSOLEROMS = ConsoleRoms.TYPE,
            RETROSTIC = Retrostic.TYPE, PS2CHD = Ps2Chd.TYPE,
            EDGEEMU = EdgeEmu.TYPE, ROMSPURE = RomsPure.TYPE, MDK = MdkArcade.TYPE;
    static final String ROMSFUN = "romsfun", IA = "internetarchive";

    static final int TIER_CHD = 0, TIER_FAST = 1, TIER_SLOW = 2, TIER_ARCHIVE = 3, TIER_MAGNET = 4;

    interface BucketFetcher {
        List<Catalog.Game> fetch(String system) throws Exception;
    }

    static final class Spec {
        final String type, name, badge, description, uiHint, role, referer;
        final int badgeColorIndex, priority, speedTier, maxStreams;
        final boolean direct, skipAllBrowse;
        private final Supplier<String> shortInfoFn;
        private final Predicate<String> apiHostFn, downloadHostFn, coverUrlFn;
        private final java.util.function.Function<String, String> hostFamilyFn;

        Spec(String type, String name, String badge, int badgeColorIndex, String description, String uiHint,
                String role, int priority, int speedTier, boolean direct, boolean skipAllBrowse,
                Supplier<String> shortInfoFn, Predicate<String> apiHostFn, Predicate<String> downloadHostFn,
                java.util.function.Function<String, String> hostFamilyFn, Predicate<String> coverUrlFn) {
            this(type, name, badge, badgeColorIndex, description, uiHint, role, priority, speedTier,
                    direct, skipAllBrowse, "", DirectDownloader.TURBO_STREAMS, shortInfoFn,
                    apiHostFn, downloadHostFn, hostFamilyFn, coverUrlFn);
        }

        Spec(String type, String name, String badge, int badgeColorIndex, String description, String uiHint,
                String role, int priority, int speedTier, boolean direct, boolean skipAllBrowse,
                String referer, int maxStreams,
                Supplier<String> shortInfoFn, Predicate<String> apiHostFn, Predicate<String> downloadHostFn,
                java.util.function.Function<String, String> hostFamilyFn, Predicate<String> coverUrlFn) {
            this.type = type;
            this.name = name;
            this.badge = badge;
            this.badgeColorIndex = badgeColorIndex;
            this.description = description;
            this.uiHint = uiHint;
            this.role = role;
            this.priority = priority;
            this.speedTier = speedTier;
            this.direct = direct;
            this.skipAllBrowse = skipAllBrowse;
            this.referer = referer == null ? "" : referer;
            this.maxStreams = DirectDownloader.clampMaxStreams(maxStreams);
            this.shortInfoFn = shortInfoFn;
            this.apiHostFn = apiHostFn;
            this.downloadHostFn = downloadHostFn;
            this.hostFamilyFn = hostFamilyFn;
            this.coverUrlFn = coverUrlFn;
        }

        int badgeColor() {
            return Papier.INKTEN[Math.floorMod(badgeColorIndex, Papier.INKTEN.length)];
        }

        String shortInfo() {
            return shortInfoFn == null ? "" : shortInfoFn.get();
        }

        boolean isApiHost(String host) {
            return host != null && !host.isEmpty() && apiHostFn != null && apiHostFn.test(host.toLowerCase(Locale.ROOT));
        }

        boolean isDownloadHost(String host) {
            return host != null && !host.isEmpty() && downloadHostFn != null
                    && downloadHostFn.test(host.toLowerCase(Locale.ROOT));
        }

        String hostFamily(String host) {
            if (host == null || host.isEmpty() || hostFamilyFn == null)
                return "";
            String f = hostFamilyFn.apply(host.toLowerCase(Locale.ROOT));
            return f == null ? "" : f;
        }

        boolean isValidCoverUrl(String url) {
            return url != null && !url.isEmpty() && coverUrlFn != null && coverUrlFn.test(url);
        }
    }

    static final List<Spec> SPECS = Collections.unmodifiableList(Arrays.asList(
            new Spec(BLUEROMS, BlueRoms.NAME, "BR", 6, BlueRoms.DESC,
                    "Kies je zelf een bestand van BlueRoms, dan is een gekoppeld TorBox-account nodig.",
                    "Primair", 0, TIER_MAGNET, false, false,
                    () -> systemCount(BLUEROMS) + " consoles · TorBox",
                    BlueRoms::isApiHost,
                    h -> false,
                    h -> BlueRoms.isApiHost(h) ? "blueroms.ws" : "",
                    u -> BlueRoms.picture(u) || BlueRoms.screenshot(u)),
            new Spec(ROMSFUN, "ROMSFUN", "RF", 1,
                    "Grote publieke ROM-catalogus voor Nintendo, Sega, Sony, Atari en retro-computers. "
                            + "Downloadlinks worden pas opgehaald na de korte aftelling.",
                    "Breed aanbod voor nieuwere en retroconsoles · directe ZIP",
                    "Primair", 10, TIER_SLOW, true, false,
                    () -> RomsFun.supportedCount() + " consoles · ZIP",
                    RomsFun::isApiHost,
                    RomsFun::isDownloadHost,
                    h -> RomsFun.isDownloadHost(h) ? "romsfun-cdn" : "",
                    RomSources::picture),
            new Spec(HEXROM, HexRom.NAME, "HR", 7, HexRom.DESC,
                    "3DS, Wii, GameCube, PS2, PSP, GBA, N64 en meer · directe ZIP",
                    "Aanvullend", 20, TIER_FAST, true, false,
                    () -> systemCount(HEXROM) + " consoles · ZIP",
                    HexRom::isApiHost,
                    HexRom::isDownloadHost,
                    h -> h.endsWith(".hexrom.com") || h.equals("hexrom.com") ? "hexrom.com" : "",
                    HexRom::picture),
            new Spec(EDGEEMU, EdgeEmu.NAME, "EE", 2, EdgeEmu.DESC,
                    EdgeEmu.supportedCount() + " klassieke consoles · directe ZIP",
                    "Aanvullend", 30, TIER_FAST, true, false,
                    EdgeEmu.REFERER, EdgeEmu.MAX_STREAMS,
                    () -> EdgeEmu.supportedCount() + " consoles · ZIP",
                    EdgeEmu::isApiHost,
                    EdgeEmu::isDownloadHost,
                    EdgeEmu::hostFamily,
                    EdgeEmu::picture),
            new Spec(CONSOLEROMS, ConsoleRoms.NAME, "CR", 4, ConsoleRoms.DESC,
                    ConsoleRoms.SCOPES.size() + " retroconsoles · directe ZIP-archieven",
                    "Aanvullend", 40, TIER_FAST, true, false,
                    () -> ConsoleRoms.SCOPES.size() + " consoles · ZIP",
                    ConsoleRoms::isApiHost,
                    ConsoleRoms::isDownloadHost,
                    h -> ConsoleRoms.isDownloadHost(h) ? ConsoleRoms.DL_HOST : "",
                    ConsoleRoms::picture),
            new Spec(RETROSTIC, Retrostic.NAME, "RS", 9, Retrostic.DESC,
                    Retrostic.SCOPES.size() + " retroconsoles · directe ZIP-archieven",
                    "Aanvullend", 50, TIER_FAST, true, false,
                    () -> Retrostic.SCOPES.size() + " consoles · ZIP",
                    Retrostic::isApiHost,
                    Retrostic::isDownloadHost,
                    h -> Retrostic.isDownloadHost(h) ? Retrostic.DL_HOST : "",
                    Retrostic::picture),
            new Spec(PS2CHD, Ps2Chd.NAME, "PC", 13, Ps2Chd.DESC,
                    "PlayStation 2 in compact, direct speelbaar CHD-formaat.",
                    "Specialist", 60, TIER_CHD, true, false,
                    () -> "PlayStation 2 · compact CHD",
                    Ps2Chd::isApiHost,
                    Ps2Chd::isDownloadHost,
                    h -> Ps2Chd.isDownloadHost(h) ? Ps2Chd.DL_HOST : "",
                    Ps2Chd::picture),
            new Spec(MDK, MdkArcade.NAME, "MK", 5, MdkArcade.DESC,
                    "MAME arcade-archief · directe ZIP of 7Z",
                    "Specialist", 65, TIER_FAST, true, false,
                    MdkArcade.REFERER, MdkArcade.MAX_STREAMS,
                    () -> "MAME arcade · ZIP of 7Z",
                    MdkArcade::isApiHost,
                    MdkArcade::isDownloadHost,
                    MdkArcade::hostFamily,
                    MdkArcade::picture),
            new Spec(ROMSPURE, RomsPure.NAME, "RP", 3, RomsPure.DESC,
                    RomsPure.supportedCount() + " retro- en moderne consoles · directe ZIP",
                    "Aanvullend", 68, TIER_SLOW, true, false,
                    RomsPure.REFERER, RomsPure.MAX_STREAMS,
                    () -> RomsPure.supportedCount() + " consoles · ZIP",
                    RomsPure::isApiHost,
                    RomsPure::isDownloadHost,
                    RomsPure::hostFamily,
                    RomsPure::picture),
            new Spec(IA, "Internet Archive", "IA", 11,
                    "Alleen herkenbare speluitgaven. Demo’s, hacks en prototypes zijn uitgefilterd.",
                    "Alle doorzoekt de gekoppelde systemen die je hebt ingeschakeld. Kies één console om te bladeren.",
                    "Aanvullend", 70, TIER_ARCHIVE, true, false,
                    () -> ArchiveSets.SYSTEMS.size() + " systemen · " + ArchiveSets.ITEMS.size() + " lijsten",
                    InternetArchive::isApiHost,
                    InternetArchive::isDownloadHost,
                    h -> (h.equals("archive.org") || h.endsWith(".archive.org")) ? "archive.org" : "",
                    u -> false)));

    static final Map<String, Spec> SPEC_BY_TYPE;
    static {
        Map<String, Spec> m = new LinkedHashMap<>();
        for (Spec s : SPECS)
            m.put(s.type, s);
        SPEC_BY_TYPE = Collections.unmodifiableMap(m);
    }

    static Spec spec(String type) {
        return type == null ? null : SPEC_BY_TYPE.get(type);
    }

    /** Silently removes stale custom-source prefs left by 0.9.0.8/0.9.0.9 upgrades. */
    static void cleanupLegacyUserSources(SharedPreferences prefs) {
        if (prefs == null)
            return;
        List<String> stale = new ArrayList<>();
        for (String k : prefs.getAll().keySet()) {
            if ("userSourcesV1".equals(k) || "user_sources_v1".equals(k)
                    || k.startsWith("on.user:") || k.startsWith("on.usr_") || k.startsWith("on.edge:"))
                stale.add(k);
        }
        if (stale.isEmpty())
            return;
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : stale)
            ed.remove(k);
        ed.apply();
    }

    static List<Spec> directSpecsByTier(int minTier, int maxTier) {
        List<Spec> out = new ArrayList<>();
        for (Spec s : SPECS)
            if (s.direct && s.speedTier >= minTier && s.speedTier <= maxTier)
                out.add(s);
        return out;
    }

    static String id(String type) {
        return type + ":";
    }

    static boolean isBuiltin(String type) {
        return spec(type) != null;
    }

    static boolean is(String type) {
        return spec(type) != null;
    }

    static boolean is(Catalog.Source source) {
        return source != null && is(source.type);
    }

    static Catalog.Source source(String type) throws Exception {
        Spec s = spec(type);
        if (s != null)
            return new Catalog.Source(new JSONObject().put("type", s.type).put("name", s.name));
        throw new IllegalArgumentException("Onbekende bron: " + type);
    }

    static String name(String type) {
        Spec s = spec(type);
        return s != null ? s.name : type;
    }

    static int priority(Catalog.Source source) {
        if (source == null)
            return 100;
        Spec s = spec(source.type);
        return s != null ? s.priority : 100;
    }

    static int systemCount(String type) {
        int n = 0;
        for (String code : Systems.all)
            if (supported(type, code))
                n++;
        return n;
    }

    static String shortInfo(String type) {
        Spec s = spec(type);
        return s != null ? s.shortInfo() : "";
    }

    static String uiHint(String nameOrType) {
        if (nameOrType == null || nameOrType.isEmpty())
            return "";
        Spec s = findByNameOrType(nameOrType);
        return s != null ? s.uiHint : "";
    }

    static String badge(String nameOrType) {
        if (nameOrType == null || nameOrType.isEmpty())
            return "";
        Spec s = findByNameOrType(nameOrType);
        return s != null ? s.badge : "";
    }

    static int badgeColorIndex(String badge) {
        if (badge == null || badge.isEmpty())
            return -1;
        String code = badge.startsWith("badge:") ? badge.substring(6) : badge;
        for (Spec s : SPECS)
            if (s.badge.equalsIgnoreCase(code))
                return s.badgeColorIndex;
        return -1;
    }

    private static boolean matchesLabelPrefix(String low, String nameLow) {
        if (nameLow.isEmpty())
            return false;
        return low.equals(nameLow)
                || low.startsWith(nameLow + "   ·")
                || low.startsWith(nameLow + " ·")
                || low.startsWith(nameLow + "\n");
    }

    private static Spec findByNameOrType(String nameOrType) {
        String low = nameOrType.trim().toLowerCase(Locale.ROOT);
        for (Spec s : SPECS)
            if (s.type.equalsIgnoreCase(low) || matchesLabelPrefix(low, s.name.toLowerCase(Locale.ROOT)))
                return s;
        return null;
    }

    static boolean skipAllBrowse(String type) {
        Spec s = spec(type);
        return s != null && s.skipAllBrowse;
    }

    static boolean isAnyApiHost(String host) {
        if (host == null || host.isEmpty())
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (Spec s : SPECS)
            if (s.isApiHost(h))
                return true;
        return false;
    }

    static boolean isAnyDirectDownloadHost(String host) {
        if (host == null || host.isEmpty())
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (Spec s : SPECS)
            if (s.isDownloadHost(h))
                return true;
        return false;
    }

    static String hostFamily(String host) {
        if (host == null || host.isEmpty())
            return "";
        String h = host.toLowerCase(Locale.ROOT);
        for (Spec s : SPECS) {
            String f = s.hostFamily(h);
            if (!f.isEmpty())
                return f;
        }
        if (Net.isCdn(h))
            return "tb-cdn";
        return h;
    }

    static boolean isValidCoverUrl(String url) {
        if (url == null || url.isEmpty())
            return false;
        for (Spec s : SPECS)
            if (s.isValidCoverUrl(url))
                return true;
        return false;
    }

    static int speedTier(Catalog.Game g) {
        if (g == null)
            return TIER_MAGNET;
        boolean direct = isDirect(g)
                || (g.link != null && g.link.startsWith("https://") && isDirectLink(g.link));
        if (g.ps2chd != null || (direct && g.file != null && "chd".equals(Systems.ext(g.file))))
            return TIER_CHD;
        if (g.consoleroms != null || g.hexrom != null || g.retrostic != null)
            return TIER_FAST;
        if (g.offer != null) {
            Spec s = spec(g.offer.type);
            return s != null ? s.speedTier : TIER_SLOW;
        }
        if (direct)
            return TIER_FAST;
        return TIER_MAGNET;
    }

    private static boolean isDirectLink(String link) {
        try {
            return isAnyDirectDownloadHost(Net.https(link).getHost());
        } catch (Exception ignored) {
            return false;
        }
    }

    static boolean isDirect(String type) {
        Spec s = spec(type);
        return s != null && s.direct;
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
        if (EDGEEMU.equals(type))
            return EdgeEmu.supported(system);
        if (CONSOLEROMS.equals(type))
            return ConsoleRoms.supported(system);
        if (RETROSTIC.equals(type))
            return Retrostic.supported(system);
        if (PS2CHD.equals(type))
            return Ps2Chd.supported(system);
        if (MDK.equals(type))
            return MdkArcade.supported(system);
        if (ROMSPURE.equals(type))
            return RomsPure.supported(system);
        if (IA.equals(type))
            return InternetArchive.supported(system);
        return false;
    }

    static boolean hasAnySupported(String type, Collection<String> systems) {
        if (systems == null || systems.isEmpty())
            return false;
        for (String raw : systems) {
            String code = Systems.canonical(raw);
            if (code != null && supported(type, code))
                return true;
        }
        return false;
    }

    static List<Addons.Offer> listAddons(Net net, Catalog.Game game) {
        return listAddons(net, game, null);
    }

    static List<Addons.Offer> listAddons(Net net, Catalog.Game game, AtomicBoolean cancelFlag) {
        if (game == null)
            return Collections.emptyList();
        if (game.offer != null && ROMSFUN.equals(game.offer.type))
            return RomsFun.listAddons(net, game, cancelFlag);
        if (game.blue != null && game.blue.details != null)
            return Addons.fromBlueRoms(game, game.blue.details);
        return Collections.emptyList();
    }

    static String resolveAddon(Net net, String type, String url, Catalog.Game game,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        if (ROMSFUN.equals(type))
            return RomsFun.resolveVariantUrl(net, url, game, cancelFlag, progress);
        throw new Net.Problem("Deze bron ondersteunt geen losse updates of DLC.");
    }

    static void trimCaches() {
        InternetArchive.trimCache();
        Ps2Chd.trimCache();
        RomsFun.trimCache();
        EdgeEmu.trimCache();
        RomsPure.trimCache();
        MdkArcade.trimCache();
    }

    static final class Offer {
        final String type, title, system, key, downloadUrl, file, cover, region, genre, details;
        int listedRegions; // Discovery hint only. The actual row must confirm the region.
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
            g.listedRegions = listedRegions;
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
        if (ROMSFUN.equals(type)) {
            offers = RomsFun.search(net, q, scope, page);
        } else if (EDGEEMU.equals(type)) {
            offers = EdgeEmu.search(net, q, scope, page);
        } else if (ROMSPURE.equals(type)) {
            offers = RomsPure.search(net, q, scope, page);
        } else if (MDK.equals(type)) {
            offers = MdkArcade.search(net, q, scope, page);
        } else if (IA.equals(type)) {
            offers = InternetArchive.search(net, q, scope, page);
        } else {
            return Collections.emptyList();
        }
        List<Catalog.Game> games = new ArrayList<>(offers.size());
        for (Offer o : offers)
            games.add(o.game());
        return games;
    }

    private static final List<String> PREFERRED = Arrays.asList(
            "PS2", "PS1", "GBA", "SNES", "NES", "N64", "DS", "GC", "MD", "GB", "GBC", "PSP", "Saturn", "DC", "3DS", "Wii");

    /** Shared multi-console concurrent bucket fetcher (properly cancels all remaining futures on interrupt). */
    static List<Catalog.Game> browseBuckets(List<String> pick, int maxResults, ExecutorService pool,
            BucketFetcher fetcher) throws Exception {
        if (pick == null || pick.isEmpty())
            return Collections.emptyList();
        if (pick.size() == 1)
            return fetcher.fetch(pick.get(0));
        List<List<Catalog.Game>> buckets = new ArrayList<>(pick.size());
        int ok = 0;
        Exception firstErr = null;
        if (pool != null && !pool.isShutdown()) {
            AtomicBoolean parentCancel = Net.currentCancel();
            List<Future<List<Catalog.Game>>> futs = new ArrayList<>(pick.size());
            for (String sys : pick) {
                futs.add(pool.submit(() -> {
                    Net.CancelScope scopeRef = Net.openCancelScope(parentCancel);
                    try {
                        return fetcher.fetch(sys);
                    } finally {
                        scopeRef.close();
                    }
                }));
            }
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
                    buckets.add(fetcher.fetch(sys));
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
        for (int idx = 0; merged.size() < maxResults; idx++) {
            boolean any = false;
            for (List<Catalog.Game> b : buckets) {
                if (idx < b.size()) {
                    merged.add(b.get(idx));
                    any = true;
                    if (merged.size() >= maxResults)
                        break;
                }
            }
            if (!any)
                break;
        }
        return merged;
    }

    /** Keep non-UI callers on the same per-source pagination rules as the shop. */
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
        if (MDK.equals(type))
            return fetch(net, MDK, q, allow.get(0), page);
        if (IA.equals(type)) {
            if (page < 1 || page > 10000)
                return Collections.emptyList();
            SourcePage.Cursor cursor = SourcePage.FIRST;
            for (int n = 1; cursor != null; n++) {
                SourcePage batch = ArchiveShelf.read(net, q, allow, cursor, pool, null);
                if (n == page)
                    return batch.games;
                cursor = batch.next;
            }
            return Collections.emptyList();
        }
        if (q.isEmpty() && allow.size() > 1 && skipAllBrowse(type))
            return Collections.emptyList();
        if (!q.isEmpty()) {
            List<Catalog.Game> hits = fetch(net, type, q, allow.size() == 1 ? allow.get(0) : null, page);
            if (allow.size() > 1)
                hits.removeIf(g -> !allow.contains(g.system));
            return hits;
        }
        // Keep EdgeEmu & RomsPure polite on unfiltered Home ("Alles"): sample 1 preferred console, no multi-bucket hammering.
        List<String> pick = sample(type, allow);
        return browseBuckets(pick, 120, pool, sys -> fetch(net, type, q, sys, page));
    }

    static List<String> sample(String type, List<String> allow) {
        int bucketCap = (EDGEEMU.equals(type) || ROMSPURE.equals(type)) ? 1 : 3;
        List<String> pick = new ArrayList<>();
        for (String p : PREFERRED)
            if (allow.contains(p) && pick.size() < bucketCap)
                pick.add(p);
        for (String p : allow)
            if (!pick.contains(p) && pick.size() < bucketCap)
                pick.add(p);
        return pick;
    }

    static final class ResolvedDownload {
        final String url, fileName, referer;
        final int maxStreams;

        ResolvedDownload(String url, String fileName, String referer, int maxStreams) {
            this.url = url == null ? "" : url;
            this.fileName = fileName == null ? "" : fileName;
            this.referer = referer == null ? "" : referer;
            this.maxStreams = Math.max(1, Math.min(DirectDownloader.TURBO_STREAMS, maxStreams));
        }
    }

    static ResolvedDownload resolveDownloadDetailed(Net net, Catalog.Game game, int regionPref,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        if (game == null)
            throw new Net.Problem("Geen broninformatie voor deze download.");
        Net.CancelScope scopeRef = Net.openCancelScope(cancelFlag);
        try {
            String url = resolveDownload(net, game, regionPref, cancelFlag, progress);
            Spec s = game.offer != null ? spec(game.offer.type) : null;
            String ref = s != null ? s.referer : "";
            int streams = s != null ? s.maxStreams : DirectDownloader.TURBO_STREAMS;
            return new ResolvedDownload(url, game.file, ref, streams);
        } finally {
            scopeRef.close();
        }
    }

    static String resolveDownload(Net net, Catalog.Game game) throws Exception {
        return resolveDownload(net, game, RegionPref.AUTO, null, null);
    }

    static String resolveDownload(Net net, Catalog.Game game, int regionPref,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        if (game == null)
            throw new Net.Problem("Geen broninformatie voor deze download.");
        Net.CancelScope scopeRef = Net.openCancelScope(cancelFlag);
        try {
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
            if (EDGEEMU.equals(o.type))
                return EdgeEmu.resolveDownload(net, game, cancelFlag);
            if (ROMSPURE.equals(o.type))
                return RomsPure.resolveDownload(net, game, regionPref, cancelFlag, progress);
            if (MDK.equals(o.type))
                return MdkArcade.resolveDownload(net, game, cancelFlag);
            if (IA.equals(o.type)) {
                Net.require(o.downloadUrl != null && o.downloadUrl.startsWith("https://"),
                        "Geen directe downloadlink beschikbaar.");
                DirectDownloader.validateUrl(o.downloadUrl, false);
                return o.downloadUrl;
            }
            if (HEXROM.equals(o.type) && o.key != null && !o.key.isEmpty()) {
                game.hexrom = new HexRom.Offer(o.title, o.system, o.key, o.cover, o.genre);
                return HexRom.resolveDownload(net, game, regionPref);
            }
            if (CONSOLEROMS.equals(o.type) && o.key != null && o.key.contains("/")) {
                String[] p = o.key.split("/", 2);
                game.consoleroms = new ConsoleRoms.Offer(o.title, o.system, p[0], p[1], o.cover);
                return ConsoleRoms.resolveDownload(net, game);
            }
            if (RETROSTIC.equals(o.type) && o.key != null && o.key.contains("/")) {
                String[] p = o.key.split("/", 2);
                game.retrostic = new Retrostic.Offer(o.title, o.system, p[0], p[1], o.cover,
                        "—".equals(o.region) ? "" : o.region);
                return Retrostic.resolveDownload(net, game);
            }
            if (PS2CHD.equals(o.type) && o.key != null && o.key.contains("/")) {
                String[] p = o.key.split("/", 2);
                game.ps2chd = new Ps2Chd.Offer(o.title, p[0], p[1], o.cover, o.bytes);
                return Ps2Chd.resolveDownload(net, game);
            }
            throw new Net.Problem("Deze bron is niet meer beschikbaar. Probeer een andere bron.");
        } finally {
            scopeRef.close();
        }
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
        return RomText.enc(value);
    }

    static String form(String value) {
        return RomText.form(value);
    }

    static String encodePath(String path) {
        return RomText.encodePath(path);
    }

    static String stripTags(String html) {
        return RomText.stripTags(html);
    }

    /** Single-pass HTML entity decoder (delegates to RomText.unescape to prevent &amp;lt; double-decoding). */
    static String html(String value) {
        return RomText.unescape(value);
    }

    static long parseSize(String text) {
        return RomText.parseSize(text);
    }
}
