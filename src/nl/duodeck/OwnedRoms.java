package nl.duodeck;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Net.require;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * Scans the user's configured SAF ROM folders (ES-DE root subfolders + per-system overrides)
 * to automatically recognize genuine game ROM files already present on device/SD storage—strictly
 * filtering out GPU drivers (Turnip/Adreno/Mesa), BIOS, sysdata, firmware, keys, saves, shaders,
 * textures, frontend media, and multi-track .bin duplicates—powers the in-app Bibliotheek overview,
 * and safely deletes individual ROM files or single-game disc folders directly from storage.
 */
final class OwnedRoms {
    private static final Pattern TRAILING_ARTICLE = Pattern.compile("(?i),\\s+(?:the|a|an)(?=\\s*[:\\-–—]|$)");
    private static final Pattern LEADING_ARTICLE = Pattern.compile("(?i)^(?:the|a|an)\\s+");
    private static final Pattern TRAILING_TAGS = Pattern.compile("\\s*(?:(?:\\([^()]*\\)|\\[[^\\[\\]]*\\])\\s*)+$");
    private static final Pattern COMPOUND_ROM_EXT = Pattern.compile(
            "(?i)\\.(?:iso\\.gz|bin\\.gz|xiso\\.iso|nkit\\.iso|nkit\\.gcz)$");
    private static final Pattern ANY_ROM_EXT = Pattern.compile(
            "(?i)\\.(?:zip|7z|chd|rvz|wua|wud|wux|wbfs|wad|cso|zso|pbp|nsp|nsz|xci|xcz|cia|3ds|3dsx|cci|cxi|zcci|nds|dsi|ids|gba|agb|gbc|cgb|gb|dmg|sgb|sfc|smc|fig|swc|bs|nes|fds|unf|unif|z64|n64|v64|ndd|iso|bin|cue|m3u|gdi|cdi|md|gen|smd|sms|gg|pce|sgx|a26|a52|a78|lnx|lyx|ngp|ngc|ngpc|ws|wsc|col|cv|int|vec|rom|dol|gcm|gcz|wia|ciso|rpx|god|gz|vpk|xex|xiso|adf|adz|d64|t64|crt|tap|tzx|z80|st|msa|neo|min|pak|j64|jag|d88|dim|xdf)$");
    private static final Pattern DISC_TRACK = Pattern.compile("(?i)\\s*(?:\\(track\\s*\\d+\\)|track\\s*\\d+)\\s*$");
    private static final Pattern TRACK_ONLY_BIN = Pattern.compile("(?i)^track\\s*0*\\d+$");
    private static final Pattern DISC_NUM_TAG = Pattern.compile("(?i)\\s*\\((?:disc|disk|cd)\\s*\\d+(?:\\s*of\\s*\\d+)?\\)");

    /** Non-game subfolders commonly placed alongside or inside ROM trees (BIOS, GPU drivers, sysdata, saves, media). */
    private static final Set<String> BLOCKED_DIR_EXACT = new HashSet<>(Arrays.asList(
            "bios", "bioses", "firmware", "fw", "bootrom", "bootroms", "system", "sysdata", "sys",
            "nand", "sdmc", "flash", "flash0", "flash1", "romfs", "exefs", "keys", "prodkeys",
            "titlekeys", "aeskeys", "certs", "decryption",
            "gpu", "gpus", "drivers", "gpudriver", "gpudrivers", "turnip", "adreno",
            "mesa", "vulkan", "freedreno", "qualcomm", "shader", "shaders", "shadercache", "cache",
            "caches", "pipeline", "pipelines",
            "save", "saves", "savedata", "savestate", "savestates", "state", "states", "memcard",
            "memcards", "memorycard", "memorycards", "srm", "battery", "config", "configs", "cfg",
            "settings", "ini", "cheat", "cheats", "cht", "patch", "patches", "mod", "mods", "load",
            "texture", "textures", "texturepack", "texturepacks", "hdtextures", "customtextures",
            "overlay", "overlays", "bezel", "bezels", "border", "borders", "filter", "filters",
            "palette", "palettes", "remap", "remaps", "input", "controller", "controllers",
            "profile", "profiles", "log", "logs", "tmp", "temp", "backup", "backups", "trash",
            "recycle", "recycled",
            "media", "images", "img", "imgs", "art", "artwork", "cover", "covers", "boxart",
            "box2dfront", "box3d", "screenshot", "screenshots", "snap", "snaps", "marquee",
            "marquees", "wheel", "wheels", "logo", "logos", "video", "videos", "manual", "manuals",
            "miximage", "miximages", "fanart", "titlescreen", "titlescreens", "scraped", "gamelist",
            "downloadedimages", "downloadedmedia", "metadata", "esde", "cocoon", "daijisho",
            "pegasus", "beacon", "launchbox", "android", "lostfound", "macosx",
            "systemvolumeinformation",
            "update", "updates", "upd", "dlc", "dlcs", "addon", "addons",
            "updatesanddlc", "updatesdlc", "updatedlc", "dlcandupdates", "dlcupdates", "updateanddlc",
            "updatesendlcs", "updatesendlc", "updatesdlcs",
            "extra", "extras", "tool",
            "tools", "util", "utils", "utilities", "app", "apps", "apk", "apks", "doc", "docs",
            "documentation", "readme", "emulator", "emulators", "core", "cores", "retroarch",
            "azahar", "citra", "dolphin", "nethersx2", "aethersx2", "duckstation", "ppsspp",
            "yuzu", "sudachi", "ryujinx", "eden", "vita3k", "cemu", "melonds", "drastic",
            "flycast", "redream"));

    private static final Set<String> BLOCKED_DIR_TOKENS = new HashSet<>(Arrays.asList(
            "bios", "bioses", "sysdata", "firmware", "bootrom", "bootroms", "turnip", "adreno",
            "freedreno", "qualcomm", "vulkan", "mesa", "gpu", "gpudriver", "gpudrivers",
            "shader", "shaders", "shadercache", "savestate", "savestates",
            "savedata", "memcard", "memcards", "sdmc", "nand", "romfs", "exefs",
            "prodkeys", "titlekeys", "aeskeys", "texturepack", "texturepacks", "hdtextures",
            "retroarch", "azahar", "citra", "nethersx2", "aethersx2", "duckstation", "sudachi",
            "ryujinx", "vita3k", "cemu", "gamelist", "boxart", "screenshots", "metadata"));

    /** Always-blocked non-game file patterns (BIOS, firmware, sysdata, keys, system dumps, shaders, frontend XML). */
    private static final Pattern NON_GAME_FILE = Pattern.compile(
            "(?i)(?:^|[._\\s\\-\\[\\(])(?:"
                    + "bios\\d*|bioses|sysdata|firmware|bootrom|boot9|boot11|seeddb"
                    + "|aes[._\\-]?keys|prod\\.keys|title\\.keys|keyfile"
                    + "|scph[-_\\s]?\\d{3,5}|ps1[._\\-]?rom|ps2[._\\-]?rom|psxonpsp"
                    + "|dc[._\\-]?boot|dc[._\\-]?flash|naomi[._\\-]?boot|awbios"
                    + "|syscard\\d*|disksys|gba[._\\-]?bios|gb[._\\-]?bios|gbc[._\\-]?bios|sgb[._\\-]?bios"
                    + "|dsi[._\\-]?bios|dsi[._\\-]?nand|sega[._\\-]?101|mpr[-_]17933|mpr[-_]18811|mpr[-_]19367"
                    + "|saturn[._\\-]?bios|eu[._\\-]?mcd|jp[._\\-]?mcd|us[._\\-]?mcd|lynxboot|panafz\\d*"
                    + "|dsp[._\\-]?rom|dsp[._\\-]?coef|kick\\d{2}|ps3updat"
                    + "|shader[._\\s\\-]?cache|texture[._\\s\\-]?pack|hd[._\\s\\-]?textures?"
                    + "|memcard|savestate|savedata|systeminfo|gamelist|readme|changelog"
                    + ")(?:$|[._\\s\\-\\]\\)])");

    /** GPU driver keywords scoped to archive/driver extensions so games like "Turnip_Boy_Commits_Tax_Evasion.zip" & "Black Mesa.zip" pass. */
    private static final Pattern DRIVER_KEYWORD_FILE = Pattern.compile(
            "(?i)(?:^|[._\\s\\-\\[\\(])(?:"
                    + "turnip(?![._\\s\\-]+boy)|adreno|freedreno|qualcomm|adpkg|vkdriver|libvulkan"
                    + "|(?:mesa|vulkan)[._\\s\\-]*(?:turnip|driver|vk|v?\\d|r\\d)"
                    + "|gpu[._\\s\\-]?drivers?|weab[._\\-]?chan|mrpurple|k11mch1"
                    + ")(?:$|[._\\s\\-\\]\\)])");

    /** Amiga Kickstart & 3DO Goldstar BIOS names scoped to BIOS extensions (never blocks C64 Kickstart.d64). */
    private static final Pattern SCOPED_BIOS_FILE = Pattern.compile(
            "(?i)(?:^|[._\\s\\-\\[\\(])(?:kickstart|goldstar)(?:$|[._\\s\\-\\]\\)])");

    private static final Set<String> DRIVER_EXTS = new HashSet<>(
            Arrays.asList("zip", "7z", "adpkg", "so", "apk", "img", "bin"));
    private static final Set<String> SCOPED_BIOS_EXTS = new HashSet<>(
            Arrays.asList("rom", "bin", "zip", "7z"));

    private static final Pattern EXACT_NON_GAME_NAMES = Pattern.compile(
            "(?i)^(?:ipl(?:_[a-z]{1,4})?\\.bin|rom[0-9]\\.bin|erom\\.bin|exec\\.bin|grom\\.bin"
                    + "|neogeo\\.zip|neocdz\\.zip|qsound\\.zip|pgm\\.zip|skns\\.zip|ym2608\\.zip"
                    + "|coleco\\.rom|o2rom\\.bin|5200\\.rom|7800bios\\.rom|tos\\.img"
                    + "|gamecontrollerdb\\.txt|systeminfo\\.txt|gamelist\\.xml|metadata\\.pegasus\\.txt"
                    + "|thumbs\\.db|desktop\\.ini)$");

    /** Archive names like "v24.3.0-driver.zip" or "gpu-drivers-r18.zip" (without blocking the game "Driver (USA).zip"!). */
    private static final Pattern ARCHIVE_DRIVER = Pattern.compile(
            "(?i)(?:(?:v\\d+(?:\\.\\d+)?|r\\d+|rev\\d+|gpu|vk|turnip|adreno|mesa|vulkan|freedreno|qualcomm).*drivers?"
                    + "|drivers?[._\\s\\-]+(?:v\\d+|r\\d+|rev\\d+|gpu|vk|turnip|adreno|mesa|vulkan|pack|android)).*\\.(?:zip|7z)$");

    /** Utility/support archives or Switch/3DS/WiiU Update/DLC packages (Switch non-...000 title IDs) that are NOT standalone games. */
    private static final Pattern UPDATE_OR_DLC_FILE = Pattern.compile(
            "(?i)(?:\\[\\s*(?:upd|update|dlc)(?:\\s+[^\\]]+)?\\s*\\]|\\(\\s*(?:upd|update|dlc)(?:\\s+[^)]+)?\\s*\\)"
                    + "|(?:^|[._\\s\\-])v\\d+\\s*[\\(\\[]?(?:upd|update|dlc)"
                    + "|\\[0100[0-9a-f]{9}(?!000)[0-9a-f]{3}\\])");
    private static final Pattern HIGH_VERSION_TAG = Pattern.compile("(?i)\\[v[1-9]\\d{4,}\\]");
    private static final Pattern SWITCH_BASE_TID = Pattern.compile("(?i)\\[0100[0-9a-f]{9}000\\]");
    private static final Pattern UTILITY_ARCHIVE = Pattern.compile(
            "(?i)(?:^(?:saves|save[._\\s\\-]?data|save[._\\s\\-]?states?|cheats?|mods?|patch(?:es)?|overlays?|bezels?|configs?|backups?|bios(?:es)?|firmware|drivers)(?:[._\\s\\-].*)?"
                    + "|[._\\s\\-](?:cheats?|mods?|patches|widescreen|60fps|save[._\\s\\-]?backup|backups?))\\.(?:zip|7z)$");

    private static final Set<String> DISC_SYSTEMS = new HashSet<>(Arrays.asList(
            "PS1", "PS2", "PS3", "GC", "PSP", "DC", "Saturn", "MegaCD", "PCECD", "3DO", "CDi", "NeoCD", "PCFX",
            "CD32", "CDTV", "FMTowns", "JaguarCD"));

    private static final Map<String, Set<String>> EXTRA_SYSTEM_EXTS = new HashMap<>();
    static {
        EXTRA_SYSTEM_EXTS.put("Switch", new HashSet<>(Arrays.asList("nsp", "nsz", "xci", "xcz")));
        EXTRA_SYSTEM_EXTS.put("3DS", new HashSet<>(Arrays.asList("3ds", "3dsx", "cia", "cci", "cxi", "zcci")));
        EXTRA_SYSTEM_EXTS.put("WiiU", new HashSet<>(Arrays.asList("wua", "wud", "wux", "rpx")));
        EXTRA_SYSTEM_EXTS.put("GC", new HashSet<>(Arrays.asList("gcm", "rvz", "gcz", "iso", "ciso", "dol", "wia", "m3u")));
        EXTRA_SYSTEM_EXTS.put("Wii", new HashSet<>(Arrays.asList("wbfs", "rvz", "gcz", "wia", "iso", "ciso", "wad", "dol")));
        EXTRA_SYSTEM_EXTS.put("PSP", new HashSet<>(Arrays.asList("iso", "cso", "zso", "pbp", "chd", "m3u")));
        EXTRA_SYSTEM_EXTS.put("PS3", new HashSet<>(Arrays.asList("iso", "m3u")));
        EXTRA_SYSTEM_EXTS.put("Vita", new HashSet<>(Arrays.asList("vpk", "iso")));
        EXTRA_SYSTEM_EXTS.put("PS1", new HashSet<>(Arrays.asList("chd", "pbp", "cue", "bin", "iso", "img", "m3u")));
        EXTRA_SYSTEM_EXTS.put("PS2", new HashSet<>(Arrays.asList("chd", "iso", "cso", "zso", "gz", "bin", "cue", "m3u")));
        EXTRA_SYSTEM_EXTS.put("DC", new HashSet<>(Arrays.asList("chd", "gdi", "cdi", "cue", "bin", "m3u")));
        EXTRA_SYSTEM_EXTS.put("Saturn", new HashSet<>(Arrays.asList("chd", "cue", "bin", "iso", "m3u")));
        EXTRA_SYSTEM_EXTS.put("MegaCD", new HashSet<>(Arrays.asList("chd", "cue", "bin", "iso", "m3u")));
        EXTRA_SYSTEM_EXTS.put("PCECD", new HashSet<>(Arrays.asList("chd", "cue", "bin", "iso", "m3u")));
        EXTRA_SYSTEM_EXTS.put("Xbox", new HashSet<>(Arrays.asList("iso", "xiso")));
        EXTRA_SYSTEM_EXTS.put("Xbox360", new HashSet<>(Arrays.asList("iso", "xex", "god")));
        EXTRA_SYSTEM_EXTS.put("DS", new HashSet<>(Arrays.asList("nds", "dsi", "ids")));
        EXTRA_SYSTEM_EXTS.put("GBA", new HashSet<>(Arrays.asList("gba", "agb")));
        EXTRA_SYSTEM_EXTS.put("GBC", new HashSet<>(Arrays.asList("gbc", "cgb")));
        EXTRA_SYSTEM_EXTS.put("GB", new HashSet<>(Arrays.asList("gb", "dmg", "sgb")));
        EXTRA_SYSTEM_EXTS.put("SNES", new HashSet<>(Arrays.asList("sfc", "smc", "fig", "swc", "bs")));
        EXTRA_SYSTEM_EXTS.put("NES", new HashSet<>(Arrays.asList("nes", "fds", "unf", "unif")));
        EXTRA_SYSTEM_EXTS.put("N64", new HashSet<>(Arrays.asList("z64", "n64", "v64", "ndd")));
    }

    private static final int MAX_FILES_PER_SYSTEM = 4000;
    private static final int MAX_SUBDIR_FILES = 256;

    static final class Entry {
        final String system;
        final String name;
        final String folder;
        final long size;
        final Uri treeUri;
        final Uri docUri;
        final String docId;
        final String consoleFolderId;
        final boolean isFolder;
        final long lastModified;
        final List<Uri> extraDocUris;
        final String innerSheetPath; // For single-game CUE/GDI disc folders, e.g. "Game (Disc 1)/Game (Disc 1).cue"

        Entry(String system, String name, String folder, long size) {
            this(system, name, folder, size, null, null, "", "", false, 0L, Collections.emptyList(), "");
        }

        Entry(String system, String name, String folder, long size,
                Uri treeUri, Uri docUri, String docId, String consoleFolderId,
                boolean isFolder, long lastModified) {
            this(system, name, folder, size, treeUri, docUri, docId, consoleFolderId,
                    isFolder, lastModified, Collections.emptyList(), "");
        }

        Entry(String system, String name, String folder, long size,
                Uri treeUri, Uri docUri, String docId, String consoleFolderId,
                boolean isFolder, long lastModified, List<Uri> extraDocUris) {
            this(system, name, folder, size, treeUri, docUri, docId, consoleFolderId,
                    isFolder, lastModified, extraDocUris, "");
        }

        Entry(String system, String name, String folder, long size,
                Uri treeUri, Uri docUri, String docId, String consoleFolderId,
                boolean isFolder, long lastModified, List<Uri> extraDocUris, String innerSheetPath) {
            this.system = system;
            this.name = name;
            this.folder = folder;
            this.size = Math.max(0L, size);
            this.treeUri = treeUri;
            this.docUri = docUri;
            this.docId = docId == null ? "" : docId;
            this.consoleFolderId = consoleFolderId == null ? "" : consoleFolderId;
            this.isFolder = isFolder;
            this.lastModified = lastModified;
            this.extraDocUris = extraDocUris == null || extraDocUris.isEmpty()
                    ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(extraDocUris));
            this.innerSheetPath = innerSheetPath == null ? "" : innerSheetPath;
        }

        String fileLine() {
            return name + Main.size(size);
        }

        private String titel, sleutel, dubbel;
        String displayTitle() {
            if (titel == null) {
                String stem = stripExt(name).replace('_', ' ').trim();
                String cleaned = TRAILING_TAGS.matcher(Guide.title(stem)).replaceFirst("").trim();
                titel = cleaned.isEmpty() ? stem : cleaned;
            }
            return titel;
        }
        String sleutel() {
            if (sleutel == null)
                sleutel = key(system, name);
            return sleutel;
        }
        /** Files with the same one are copies of the same game; empty for a file that is never a copy. */
        String dubbelSleutel() {
            if (dubbel == null)
                dubbel = OwnedRoms.dubbelSleutel(this);
            return dubbel;
        }
        /** Works out beforehand, away from the screen, what the Bibliotheek asks of every file when it opens. */
        void vooraf() {
            displayTitle();
            sleutel();
            dubbelSleutel();
        }

        boolean canDelete() {
            return treeUri != null && docUri != null && !docId.isEmpty()
                    && !docId.equals(consoleFolderId)
                    && !name.isEmpty() && !name.startsWith(".")
                    && (isFolder ? !isNonGameDir(name) : isRomFile(system, name));
        }
    }

    private static final Pattern PRE_RELEASE_TAG = Pattern.compile(
            "(?i)[(\\[](?:beta|proto(?:type)?|demo|sample|kiosk|test|preview|alpha|trial|taikenban)(?:\\s*[^)\\]]*)?[)\\]]");
    private static final Pattern MOD_OR_TRANSLATION_TAG = Pattern.compile(
            "(?i)(?:\\[h\\d+[a-z]?\\]|[(\\[][^)\\]]*(?:\\bt\\+[a-z]{2,}|\\bt-(?:eng|fre|fra|ger|deu|spa|esp|ita|por|bra|dut|nld|rus|chi|chs|cht|kor|jpn|pol|swe|ukr|tur|vie|ara|cze|hun|gre|heb|fin|nor|dan)\\b|\\b(?:(?:re)?translat(?:ion|ed)|hack|kaizo|homebrew|aftermarket|undub|redux|randomi[sz](?:er|ed)|msu-?1|fastrom|bootleg|pirate|unl(?:icensed)?|mod|patch(?:ed)?|60fps|widescreen|fan[- ]?(?:game|made))\\b)[^)\\]]*[)\\]])");
    private static final Pattern ANY_TAG = Pattern.compile("\\([^()]*\\)|\\[[^\\[\\]]*\\]");
    private static final String REGION = "(?:usa|us|europe|eur|japan|jpn|jp|world|asia|korea|china|taiwan|hong kong"
            + "|france|germany|spain|italy|uk|netherlands|australia|brazil|canada|sweden|norway|denmark|finland|russia"
            + "|scandinavia|latin america|greece|portugal|poland|austria|belgium|switzerland|ireland|new zealand|mexico"
            + "|india|israel|turkey|south africa|ntsc|pal|ntsc-u|ntsc-j|u|e|j|w|k|ue|eu|ju|uj|je|ej|jue|uje|eju)";
    private static final Pattern REGION_LIST = Pattern.compile(REGION + "(?:\\s*,\\s*" + REGION + ")*");
    private static final String LANG = "(?:en|fr|de|es|it|nl|pt|sv|no|da|fi|ja|zh|ko|pl|ru|el|cs|hu|tr|ar|ca|hr|he)(?:-[a-z]{2,4})?";
    /** Neutral tag contents: a list of two or more languages, a revision, a trial version. */
    private static final Pattern NEUTRAL_TAG = Pattern.compile(
            LANG + "(?:\\s*[,+]\\s*" + LANG + ")+"
                    + "|rev(?:ision)?[ ._\\-]?(?:\\d+(?:\\.\\d+)*|[a-z])?"
                    + "|(?:beta|proto|prototype|demo|sample|kiosk|test|preview|alpha)(?:\\s*\\d{1,2})?");
    private static final Pattern VERSION_TAG = Pattern.compile("v(?:er(?:sion)?)?[ ._]?\\d+(?:\\.\\d+)*[a-z]?");
    private static final Pattern DUMP_TAG = Pattern.compile("(?i)\\[(!|[abfopt]\\d*)\\]");
    private static final Set<String> EAST_REGIONS = new HashSet<>(Arrays.asList(
            "japan", "jpn", "jp", "j", "korea", "k", "china", "asia", "taiwan", "hong kong", "ntsc-j"));
    /** On these systems another version is another file, and a much smaller file is rarely a copy. */
    private static final Set<String> VERSIONED_SYSTEMS = new HashSet<>(Arrays.asList("Switch", "3DS", "WiiU"));
    /** Names that say nothing about which game is inside. */
    private static final Pattern GENERIC_KEY = Pattern.compile(
            "(?:eboot|disc|disk|game|default|image|rom|boot|main|track|data|cd|dvd)\\d*");

    static final class DuplicateGroup {
        final String system;
        final String title;
        final List<Entry> entries;
        final Entry keep;
        final long reclaimableBytes;

        DuplicateGroup(String system, String title, List<Entry> entries, Entry keep, long reclaimableBytes) {
            this.system = system;
            this.title = title;
            this.entries = Collections.unmodifiableList(entries);
            this.keep = keep;
            this.reclaimableBytes = Math.max(0L, reclaimableBytes);
        }
    }

    private static int formatRank(String fileName) {
        String ext = Systems.ext(fileName);
        if ("chd".equals(ext) || "rvz".equals(ext) || "wua".equals(ext) || "nsz".equals(ext)
                || "xcz".equals(ext) || "cso".equals(ext) || "zso".equals(ext)
                || "pbp".equals(ext) || "wia".equals(ext))
            return 0;
        if ("zip".equals(ext) || "7z".equals(ext))
            return 2;
        return 1;
    }

    /**
     * What makes files of one title different releases: every tag that is not neutral, an eastern-only
     * region, and media that differ from the usual dump.
     */
    private static String releaseKey(String system, String name) {
        boolean versions = VERSIONED_SYSTEMS.contains(system), east = false, west = false;
        List<String> own = new ArrayList<>();
        Matcher m = ANY_TAG.matcher(stripExt(name).replace('_', ' '));
        while (m.find()) {
            String tag = m.group().toLowerCase(Locale.ROOT);
            String inner = tag.substring(1, tag.length() - 1).trim();
            if (REGION_LIST.matcher(inner).matches()) {
                for (String region : inner.split(",")) {
                    if (EAST_REGIONS.contains(region.trim()))
                        east = true;
                    else
                        west = true;
                }
            } else if (!NEUTRAL_TAG.matcher(inner).matches() && !DUMP_TAG.matcher(tag).matches()
                    && !Playlists.isDiscTag(tag) && (versions || !VERSION_TAG.matcher(inner).matches())) {
                own.add(tag);
            }
        }
        Collections.sort(own);
        String ext = Systems.ext(name);
        return own + (east && !west ? "|east" : "") + ("fds".equals(ext) || "ndd".equals(ext) ? "|" + ext : "");
    }

    /** [!] first, then unmarked, then altered or fixed, then bad, over, pirated or trained dumps. */
    private static int dumpRank(String name) {
        int rank = 1;
        Matcher m = DUMP_TAG.matcher(name);
        while (m.find()) {
            char c = Character.toLowerCase(m.group(1).charAt(0));
            if (c == 'b' || c == 'o' || c == 'p' || c == 't')
                return 3;
            rank = c == '!' ? 0 : 2;
        }
        return rank;
    }

    private static String place(Entry e) {
        return e.system + "|" + e.consoleFolderId + "|" + e.folder + "|" + titleKey(e.name);
    }

    /** True when the sizes show that the recommended copy may not be the complete one. */
    private static boolean doubtfulSizes(Entry keep, List<Entry> all) {
        boolean versioned = VERSIONED_SYSTEMS.contains(keep.system);
        for (Entry e : all) {
            if (e == keep)
                continue;
            boolean archive = formatRank(e.name) == 2;
            // an unpacked file smaller than its archive is probably half extracted
            if (archive && formatRank(keep.name) == 1 && keep.size < e.size)
                return true;
            if (versioned && (keep.size * 3 < e.size || (!archive && e.size * 3 < keep.size)))
                return true;
        }
        return false;
    }

    private static String dubbelSleutel(Entry e) {
        if (e.system == null || Systems.UNKNOWN.equals(e.system) || e.name == null || "m3u".equals(Systems.ext(e.name))
                || MOD_OR_TRANSLATION_TAG.matcher(e.name).find())
            return "";
        String tk = titleKey(e.name);
        if (tk.isEmpty() || GENERIC_KEY.matcher(tk).matches())
            return "";
        String ext = e.isFolder ? "" : Systems.ext(e.name);
        if (e.extraDocUris.isEmpty() && ("cue".equals(ext) || "gdi".equals(ext)
                || (DISC_SYSTEMS.contains(e.system) && ("bin".equals(ext) || "img".equals(ext)))))
            return "";
        return e.system + "|" + tk + "|" + Playlists.discOrder(e.name) + "|" + releaseKey(e.system, e.name);
    }

    /**
     * Detects genuine duplicate ROM copies (e.g. .zip + unpacked ROM, or duplicate USA + Europe dumps)
     * while strictly excluding multi-disc sets (Disc 1 vs Disc 2), multi-tape/part sets, .m3u playlists,
     * and ROM hacks / fan translations / undubs / mods.
     * Recommends keeping retail over Demo/Beta/Proto, then best playable format (.chd/.rvz > unpacked > archive),
     * then the user's preferred region.
     */
    static List<DuplicateGroup> findDuplicates(List<Entry> entries, int regionPref) {
        if (entries == null || entries.size() < 2)
            return Collections.emptyList();
        Map<String, List<Entry>> buckets = new LinkedHashMap<>();
        // a .cue/.gdi needs the data files around it, so those are no copies of anything
        Set<String> sheets = new HashSet<>();
        for (Entry e : entries) {
            if (e != null && e.system != null && e.name != null && !e.isFolder
                    && ("cue".equals(Systems.ext(e.name)) || "gdi".equals(Systems.ext(e.name))))
                sheets.add(place(e));
        }
        for (Entry e : entries) {
            if (e == null || e.dubbelSleutel().isEmpty())
                continue;
            String ext = e.isFolder || sheets.isEmpty() ? "" : Systems.ext(e.name);
            if (("bin".equals(ext) || "img".equals(ext) || "iso".equals(ext) || "raw".equals(ext))
                    && sheets.contains(place(e)))
                continue;
            buckets.computeIfAbsent(e.dubbelSleutel(), k -> new ArrayList<>()).add(e);
        }
        List<DuplicateGroup> out = new ArrayList<>();
        for (List<Entry> bucket : buckets.values()) {
            if (bucket.size() < 2)
                continue;
            List<Entry> sorted = new ArrayList<>(bucket);
            sorted.sort((a, b) -> {
                int pa = PRE_RELEASE_TAG.matcher(a.name).find() ? 1 : 0;
                int pb = PRE_RELEASE_TAG.matcher(b.name).find() ? 1 : 0;
                int cmp = Integer.compare(pa, pb);
                if (cmp != 0) return cmp;
                cmp = Integer.compare(dumpRank(a.name), dumpRank(b.name));
                if (cmp != 0) return cmp;
                cmp = Integer.compare(formatRank(a.name), formatRank(b.name));
                if (cmp != 0) return cmp;
                cmp = Integer.compare(RegionPref.rankFileName(a.name, regionPref),
                        RegionPref.rankFileName(b.name, regionPref));
                if (cmp != 0) return cmp;
                cmp = Long.compare(b.size, a.size);
                if (cmp != 0) return cmp;
                return a.name.compareToIgnoreCase(b.name);
            });
            Entry keep = sorted.get(0);
            if (doubtfulSizes(keep, sorted))
                continue;
            long reclaim = 0L;
            for (int i = 1; i < sorted.size(); i++)
                reclaim += Math.max(0L, sorted.get(i).size);
            out.add(new DuplicateGroup(keep.system, keep.displayTitle(), sorted, keep, reclaim));
        }
        out.sort((a, b) -> {
            int cmp = Long.compare(b.reclaimableBytes, a.reclaimableBytes);
            return cmp != 0 ? cmp : a.title.compareToIgnoreCase(b.title);
        });
        return out;
    }

    static String stripExt(String raw) {
        if (raw == null)
            return "";
        String s = raw.trim();
        String compound = COMPOUND_ROM_EXT.matcher(s).replaceFirst("");
        if (!compound.equals(s))
            return compound;
        if (Files.supported(s))
            return s.substring(0, s.lastIndexOf('.'));
        return ANY_ROM_EXT.matcher(s).replaceFirst("");
    }

    /** Returns true for non-game support directories (BIOS, sysdata, GPU drivers, saves, shaders, media, emulators). */
    static boolean isNonGameDir(String dirName) {
        if (dirName == null)
            return true;
        String trimmed = dirName.trim();
        if (trimmed.isEmpty() || trimmed.startsWith(".") || trimmed.startsWith("_"))
            return true;
        String lower = trimmed.toLowerCase(Locale.ROOT);
        String compact = lower.replaceAll("[^a-z0-9]", "");
        // A non-Latin collection name can be mapped explicitly; punctuation alone cannot.
        if (compact.isEmpty() && trimmed.codePoints().noneMatch(Character::isLetter) || BLOCKED_DIR_EXACT.contains(compact))
            return true;
        for (String tok : lower.split("[^a-z0-9]+")) {
            if (!tok.isEmpty() && BLOCKED_DIR_TOKENS.contains(tok))
                return true;
        }
        return false;
    }

    /** Returns true for non-game files (Turnip/Adreno GPU drivers, BIOS, firmware, sysdata, keys, shaders, XML, 0-byte stubs). */
    static boolean isNonGameFile(String system, String name, long size) {
        if (name == null || size == 0L)
            return true;
        String trimmed = name.trim();
        if (trimmed.isEmpty() || trimmed.startsWith(".")
                || trimmed.toLowerCase(Locale.ROOT).endsWith(".part"))
            return true;
        if (EXACT_NON_GAME_NAMES.matcher(trimmed).matches())
            return true;
        if (NON_GAME_FILE.matcher(trimmed).find())
            return true;
        String ext = Systems.ext(trimmed);
        if (DRIVER_EXTS.contains(ext) && DRIVER_KEYWORD_FILE.matcher(trimmed).find())
            return true;
        if (SCOPED_BIOS_EXTS.contains(ext) && SCOPED_BIOS_FILE.matcher(trimmed).find())
            return true;
        if (ARCHIVE_DRIVER.matcher(trimmed).find())
            return true;
        if (UTILITY_ARCHIVE.matcher(trimmed).matches())
            return true;
        if (Addons.supported(system) && Addons.isAddonKind(Addons.classify(system, trimmed)))
            return true;
        // Guard against stray system BIOS .bin dumps inside disc folders (without blocking "BioShock" or "Romance of the Three Kingdoms"!)
        if ("bin".equals(ext) && DISC_SYSTEMS.contains(system)) {
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.matches("^bios(?:[._\\s\\-0-9].*|\\.bin)$") || lower.matches("rom[0-9].*")
                    || lower.startsWith("scph") || lower.startsWith("ps1") || lower.startsWith("ps2")
                    || lower.startsWith("ipl"))
                return true;
        }
        return false;
    }

    /**
     * Strictly validates that a filename is an authentic game ROM for the given console system.
     * Enforces per-system extensions (never letting .bin pass inside 3DS/DS/GBA/SNES/Switch/GC/Wii)
     * and excludes GPU drivers, BIOS, firmware, sysdata, keys, and support files.
     */
    static boolean isRomFile(String system, String name) {
        return isRomFile(system, name, -1L);
    }

    static boolean isRomFile(String system, String name, long size) {
        if (isNonGameFile(system, name, size))
            return false;
        String ext = Systems.ext(name);
        if (ext.isEmpty())
            return false;
        if ("zip".equals(ext) || "7z".equals(ext))
            return true;
        Systems s = Systems.entries.get(system);
        if (s != null && s.ext.contains(ext))
            return true;
        Set<String> extra = EXTRA_SYSTEM_EXTS.get(system);
        if (extra != null && extra.contains(ext))
            return true;
        return Systems.UNKNOWN.equals(system) && ANY_ROM_EXT.matcher(name).find();
    }

    /**
     * Normalizes a title or ROM filename into a strict comparison key.
     * Strips extensions, region/rev/disc tags, accents, punctuation, and English articles ("The", "A", "An")
     * while preserving digits and Roman numerals so sequels (e.g. II vs III, 1 vs 2) never collide.
     */
    private static final Pattern VERSION_SUFFIX = Pattern.compile("(?i)\\s+version$");
    static String titleKey(String raw) {
        if (raw == null || raw.isEmpty())
            return "";
        String stem = stripExt(raw).replace('_', ' ').trim();
        String base = TRAILING_TAGS.matcher(Guide.title(stem)).replaceFirst("").trim();
        if (base.isEmpty())
            base = stem;
        base = TRAILING_ARTICLE.matcher(base).replaceAll("");
        base = LEADING_ARTICLE.matcher(base).replaceFirst("");
        String strippedVer = VERSION_SUFFIX.matcher(base).replaceFirst("").trim();
        if (!strippedVer.isEmpty())
            base = strippedVer;
        String norm = Store.normalize(base);
        return norm.length() >= 2 ? norm : "";
    }

    static String key(String system, String titleOrFile) {
        if (system == null || system.isEmpty() || Systems.UNKNOWN.equals(system))
            return "";
        String tk = titleKey(titleOrFile);
        return tk.isEmpty() ? "" : system + "|" + tk;
    }

    /** The comparison keys of one game; made again only when its file or edition is filled in later. */
    static final class Sleutels {
        final String file, editie, uitTitel, uitFile, uitEditie;
        Sleutels(String system, String titel, String file, String editie) {
            this.file = file;
            this.editie = editie;
            uitTitel = key(system, titel);
            uitFile = file == null || file.isEmpty() ? "" : key(system, file);
            uitEditie = editie == null || editie.isEmpty() ? "" : key(system, editie);
        }
    }
    /** The last answer for one game, "not there" included, with everything it came from. */
    static final class Bezit {
        final Map<String, Entry> kaart;
        final String file, editie;
        final Entry entry;
        Bezit(Map<String, Entry> kaart, String file, String editie, Entry entry) {
            this.kaart = kaart;
            this.file = file;
            this.editie = editie;
            this.entry = entry;
        }
    }

    static Entry match(Map<String, Entry> index, Game g) {
        if (index == null || index.isEmpty() || g == null
                || g.system == null || Systems.UNKNOWN.equals(g.system))
            return null;
        String file = g.file, editie = g.edition;
        Sleutels s = g.sleutels;
        if (s == null || !Objects.equals(s.file, file) || !Objects.equals(s.editie, editie))
            g.sleutels = s = new Sleutels(g.system, g.title, file, editie);
        if (!s.uitTitel.isEmpty()) {
            Entry e = index.get(s.uitTitel);
            if (e != null)
                return e;
        }
        if (!s.uitFile.isEmpty()) {
            Entry e = index.get(s.uitFile);
            if (e != null)
                return e;
        }
        return s.uitEditie.isEmpty() ? null : index.get(s.uitEditie);
    }

    /**
     * Full list of every genuine ROM file / single-game disc subfolder on device/SD storage,
     * with exact SAF document URIs for safe deletion from Bibliotheek.
     */
    static List<Entry> scanAll(Context ctx, SharedPreferences prefs) {
        return scanAll(ctx, prefs, null);
    }
    /** The same for a few consoles only; alleen = null reads them all. */
    static List<Entry> scanAll(Context ctx, SharedPreferences prefs, Set<String> alleen) {
        if (ctx == null || prefs == null)
            return Collections.emptyList();
        try (Mappen mappen = new Mappen(ctx)) {
            return scanAll(mappen, prefs, alleen);
        }
    }
    /** One folder to look through; the rows of the round are made in this order. */
    private static final class Plek {
        final Uri tree;
        final String id, code;
        Plek(Uri tree, String id, String code) {
            this.tree = tree;
            this.id = id;
            this.code = code;
        }
    }
    static List<Entry> scanAll(Mappen mappen, SharedPreferences prefs, Set<String> alleen) {
        Map<String, Entry> byDocId = new LinkedHashMap<>();
        List<Plek> plekken = new ArrayList<>();

        // 1. Scan known system subfolders under the configured ES-DE ROM root
        String rootStr = prefs.getString("map." + Systems.ROOT, null);
        if (rootStr != null) {
            try {
                Uri rootTree = Uri.parse(rootStr);
                Systems.Folders folders = mappen.hoofdmap(rootTree, prefs);
                // Remember existing aliases/case for previews even with the catalogue filter off.
                if (!Systems.follows(prefs))
                    Systems.syncChildren(prefs, rootStr, folders);
                String rootId = Files.parentId(rootTree);
                Set<String> scannedDirs = new HashSet<>();
                for (String code : Systems.all) {
                    if (Systems.UNKNOWN.equals(code) || alleen != null && !alleen.contains(code))
                        continue;
                    Systems sys = Systems.entries.get(code);
                    if (sys == null)
                        continue;
                    // Scan ALL existing ES-DE alias directories (e.g. megadrive + genesis, snes + sfc, nes + famicom)
                    // and custom user systems (which use their own code as folder name under Hoofdmap).
                    List<String> aliases = folders.possible.getOrDefault(Systems.folder(code), Collections.emptyList());
                    for (String alias : aliases) {
                        String dirName = folders.direct.get(alias.toLowerCase(Locale.ROOT));
                        if (dirName == null || isNonGameDir(dirName))
                            continue;
                        String dirId = Systems.childId(rootId, dirName);
                        if (!scannedDirs.add(dirId))
                            continue;
                        plekken.add(new Plek(rootTree, dirId, code));
                    }
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Scan explicit per-system override folders (take priority on identical document IDs)
        for (String code : Systems.all) {
            if (Systems.UNKNOWN.equals(code) || alleen != null && !alleen.contains(code))
                continue;
            String mapStr = prefs.getString("map." + code, null);
            if (mapStr == null)
                continue;
            try {
                Uri tree = Uri.parse(mapStr);
                Systems.granted(mappen.cr, tree);
                plekken.add(new Plek(tree, Files.parentId(tree), code));
            } catch (Exception ignored) {
            }
        }

        // the storage is slow and we are not: it is asked for the next folders while the first ones are worked out
        for (Plek p : plekken)
            mappen.vooruit(p.tree, p.id, r -> !r.naam.startsWith(".") && !isNonGameDir(r.naam));
        for (Plek p : plekken)
            try {
                scanFolder(mappen, p.tree, p.id, p.code, Systems.location(p.id), byDocId, true);
            } catch (Exception ignored) {
            }

        List<Entry> result = new ArrayList<>(byDocId.values());
        for (Entry e : result)
            e.vooraf();
        sorteer(result);
        return result;
    }
    /** The order of the Bibliotheek: by console, then by title. */
    static void sorteer(List<Entry> lijst) {
        Map<String, String> namen = new HashMap<>();
        for (Entry e : lijst)
            namen.computeIfAbsent(e.system, Systems::label);
        lijst.sort(Comparator
                .comparingInt((Entry e) -> {
                    int idx = Main.CONSOLE_ORDER.indexOf(e.system);
                    return idx >= 0 ? idx : 100;
                })
                .thenComparing(e -> namen.get(e.system), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Entry::displayTitle, String.CASE_INSENSITIVE_ORDER));
    }
    /** The files a receipt speaks of; empty when it cannot be read. */
    static Set<String> bonBestanden(String bon) {
        Set<String> ids = new LinkedHashSet<>();
        try {
            JSONArray rijen = new JSONArray(bon);
            boolean groep = rijen.optJSONArray(0) != null;
            for (int i = 0; i < (groep ? rijen.length() : 1); i++)
                ids.add(getDocumentId(Uri.parse((groep ? rijen.getJSONArray(i) : rijen).getString(0))));
        } catch (Exception ignored) {
        }
        return ids;
    }
    /** Is this file, or one that belongs to it, one of these documents? */
    static boolean hoortBij(Entry e, Set<String> docIds) {
        if (e.docId.isEmpty() || docIds.isEmpty())
            return false;
        if (docIds.contains(e.docId))
            return true;
        for (String id : docIds)
            if (e.isFolder && id.startsWith(e.docId + "/"))
                return true;
        for (Uri u : e.extraDocUris)
            try {
                String deel = getDocumentId(u);
                // a disc in a folder of its own: the receipt names the files inside it
                for (String id : docIds)
                    if (id.equals(deel) || id.startsWith(deel + "/"))
                        return true;
            } catch (Exception ignored) {
            }
        return false;
    }

    /**
     * Reads the console of this file again: is it still the same game with the same parts, and is the copy that stays
     * really there? A list from before may call a folder one game while something else was put in it since.
     */
    static boolean nogZo(Context ctx, SharedPreferences prefs, Entry e, Entry blijft) {
        boolean zelfde = false, kopie = blijft == null;
        for (Entry nu : scanAll(ctx, prefs, Collections.singleton(e.system))) {
            zelfde |= nu.docId.equals(e.docId) && nu.isFolder == e.isFolder && nu.innerSheetPath.equals(e.innerSheetPath)
                    && delen(nu).equals(delen(e));
            kopie |= blijft != null && nu.docId.equals(blijft.docId);
        }
        return zelfde && kopie;
    }
    private static Set<String> delen(Entry e) {
        Set<String> ids = new HashSet<>();
        for (Uri u : e.extraDocUris)
            ids.add(getDocumentId(u));
        return ids;
    }

    /**
     * Safely deletes a single ROM file or single-game disc subfolder from the user's SAF storage.
     * Strictly refuses ever deleting a root folder, a console directory, hidden files, or non-ROM paths.
     * Also clears matching DuoShop local receipts so the Store immediately reflects deletion.
     */
    static boolean deleteEntry(Context ctx, Entry e) throws Exception {
        require(ctx != null && e != null && e.canDelete(), "Dit spel kan niet veilig worden verwijderd.");
        Files.directory(e.treeUri);
        String treeRootId = Files.parentId(e.treeUri);
        require(e.docId.startsWith(Systems.childId(treeRootId, ""))
                && e.docId.equals(getDocumentId(e.docUri))
                && e.docUri.equals(buildDocumentUriUsingTree(e.treeUri, e.docId)),
                "Dit spel kan niet veilig worden verwijderd.");
        require(!e.docId.equals(treeRootId) && !e.docId.equals(e.consoleFolderId),
                "Systeemmap mag nooit worden verwijderd.");
        ContentResolver cr = ctx.getContentResolver();
        boolean deleted = false;
        try {
            deleted = deleteDocument(cr, e.docUri);
        } catch (java.io.FileNotFoundException gone) {
            deleted = true;
        }
        if (!deleted) {
            try (Cursor check = cr.query(e.docUri, new String[] {Document.COLUMN_DOCUMENT_ID}, null, null, null)) {
                if (check == null || !check.moveToFirst())
                    deleted = true;
            } catch (IllegalArgumentException gone) {
                deleted = true;
            }
        }
        require(deleted, "Verwijderen mislukt. Controleer of je opslag of SD-kaart beschrijfbaar is.");
        // Also delete collapsed companion disc files (e.g., .bin tracks or multi-disc sheets bundled under .cue/.m3u)
        for (Uri companion : e.extraDocUris) {
            if (companion == null || companion.equals(e.docUri))
                continue;
            try {
                String compId = getDocumentId(companion);
                if (compId != null && compId.startsWith(Systems.childId(treeRootId, ""))
                        && !compId.equals(e.consoleFolderId)
                        && companion.equals(buildDocumentUriUsingTree(e.treeUri, compId)))
                    deleteDocument(cr, companion);
            } catch (Exception ignored) {
            }
        }
        clearReceiptsFor(ctx, e);
        return true;
    }

    private static void clearReceiptsFor(Context ctx, Entry e) {
        try {
            SharedPreferences sp = Transfer.prefs(ctx);
            SharedPreferences.Editor ed = sp.edit();
            boolean changed = false;
            Set<String> targetUris = new HashSet<>();
            Set<String> targetDocIds = new HashSet<>();
            List<String> folderPrefixes = new ArrayList<>();
            if (e.docUri != null)
                targetUris.add(e.docUri.toString());
            if (!e.docId.isEmpty()) {
                targetDocIds.add(e.docId);
                if (e.isFolder)
                    folderPrefixes.add(e.docId + "/");
            }
            for (Uri cu : e.extraDocUris) {
                if (cu == null)
                    continue;
                targetUris.add(cu.toString());
                try {
                    String compDocId = getDocumentId(cu);
                    if (compDocId != null && !compDocId.isEmpty()) {
                        targetDocIds.add(compDocId);
                        folderPrefixes.add(compDocId + "/");
                    }
                } catch (Exception ignored2) {
                }
            }
            String innerLeaf = "";
            if (e.isFolder && !e.innerSheetPath.isEmpty()) {
                int sl = e.innerSheetPath.lastIndexOf('/');
                innerLeaf = sl >= 0 ? e.innerSheetPath.substring(sl + 1) : e.innerSheetPath;
            }
            for (Map.Entry<String, ?> pref : sp.getAll().entrySet()) {
                String k = pref.getKey();
                if (!k.startsWith("local:") || !(pref.getValue() instanceof String))
                    continue;
                String raw = (String) pref.getValue();
                boolean match = false;
                try {
                    JSONArray arr = new JSONArray(raw);
                    boolean grouped = arr.optJSONArray(0) != null;
                    int count = grouped ? arr.length() : 1;
                    for (int ri = 0; ri < count && !match; ri++) {
                        JSONArray row = grouped ? arr.optJSONArray(ri) : arr;
                        if (row == null)
                            continue;
                        String rowUriStr = row.optString(0, "");
                        if (!rowUriStr.isEmpty()) {
                            if (targetUris.contains(rowUriStr)) {
                                match = true;
                            } else {
                                try {
                                    String rowDocId = getDocumentId(Uri.parse(rowUriStr));
                                    if (rowDocId != null && !rowDocId.isEmpty()) {
                                        if (targetDocIds.contains(rowDocId)) {
                                            match = true;
                                        } else {
                                            for (String prefix : folderPrefixes) {
                                                if (rowDocId.startsWith(prefix)) {
                                                    match = true;
                                                    break;
                                                }
                                            }
                                        }
                                    }
                                } catch (Exception ignored2) {
                                }
                            }
                        } else if (k.startsWith("local:" + e.system + " ")) {
                            String file = row.optString(2, "");
                            if (file.equalsIgnoreCase(e.name)
                                    || (!innerLeaf.isEmpty() && file.equalsIgnoreCase(innerLeaf)))
                                match = true;
                        }
                    }
                } catch (Exception ignored) {
                }
                if (match) {
                    ed.remove(k);
                    changed = true;
                }
            }
            if (changed)
                ed.commit();
        } catch (Exception ignored) {
        }
    }

    private static final class RawFile {
        final String docId, name, ext;
        final long size, mod;
        RawFile(String docId, String name, long size, long mod) {
            this.docId = docId;
            this.name = name;
            this.ext = Systems.ext(name);
            this.size = size;
            this.mod = mod;
        }
    }

    /** Reads an .m3u playlist (bounded to 64 KiB) and returns exact referenced file names / relative paths (lowercase). */
    private static Set<String> readM3uTargets(ContentResolver cr, Uri docUri) {
        Set<String> refs = new HashSet<>();
        try (java.io.InputStream in = cr.openInputStream(docUri)) {
            if (in == null)
                return refs;
            byte[] data = Net.read(in, 65536);
            String raw = new String(data, java.nio.charset.StandardCharsets.UTF_8);
            if (raw.startsWith("\uFEFF"))
                raw = raw.substring(1);
            for (String line : raw.split("[\\r\\n]+")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#"))
                    continue;
                String norm = trimmed.replace('\\', '/');
                if (norm.contains("..") || norm.startsWith("/"))
                    continue;
                refs.add(norm.toLowerCase(Locale.ROOT));
            }
        } catch (Exception ignored) {
        }
        return refs;
    }

    private static void scanFolder(Mappen mappen, Uri tree, String parentDocId,
            String system, String folderLabel, Map<String, Entry> out, boolean descendDirs) {
        List<RawFile> files = new ArrayList<>();
        Map<String, RawFile> cueParent = new HashMap<>();
        Map<String, RawFile> m3uByTarget = new HashMap<>();
        List<RawFile> m3uFiles = new ArrayList<>();
        RawFile soleCueSheet = null;
        int cueSheetTotal = 0;
        boolean discSys = DISC_SYSTEMS.contains(system);
        List<Mappen.Rij> rijen = mappen.lees(tree, parentDocId);
        if (rijen == null)
            return;
        for (Mappen.Rij r : rijen.size() > MAX_FILES_PER_SYSTEM ? rijen.subList(0, MAX_FILES_PER_SYSTEM) : rijen) {
            String docId = r.id, name = r.naam;
            if (docId == null || name == null || name.isEmpty() || name.startsWith("."))
                continue;
            if (r.map) {
                if (descendDirs && !isNonGameDir(name))
                    scanGameSubdir(mappen, tree, parentDocId, docId, name, system, folderLabel, r.tijd, out);
                continue;
            }
            if (!isRomFile(system, name, r.maat))
                continue;
            RawFile rf = new RawFile(docId, name, r.maat, r.tijd);
            files.add(rf);
            if (discSys && ("cue".equals(rf.ext) || "gdi".equals(rf.ext))) {
                cueSheetTotal++;
                soleCueSheet = cueSheetTotal == 1 ? rf : null;
                String stem = stripExt(name).trim().toLowerCase(Locale.ROOT);
                if (!stem.isEmpty())
                    cueParent.putIfAbsent(stem, rf);
            } else if (discSys && "m3u".equals(rf.ext)) {
                m3uFiles.add(rf);
            }
        }
        // Parse actual .m3u playlist contents so ONLY explicitly referenced discs are collapsed/associated (never unrelated backups!)
        if (discSys && !m3uFiles.isEmpty()) {
            for (RawFile m3u : m3uFiles) {
                Set<String> targets = readM3uTargets(mappen.cr, buildDocumentUriUsingTree(tree, m3u.docId));
                for (String ref : targets) {
                    m3uByTarget.putIfAbsent(ref, m3u);
                }
            }
        }
        // Collapse multi-track .bin files under their matching .cue/.gdi and ONLY discs explicitly listed in an .m3u!
        Map<String, Long> extraBytes = new HashMap<>();
        Map<String, List<Uri>> extraUris = new HashMap<>();
        List<RawFile> kept = new ArrayList<>(files.size());
        for (RawFile rf : files) {
            RawFile parent = null;
            if (discSys && ("bin".equals(rf.ext) || "img".equals(rf.ext)) && cueSheetTotal > 0) {
                String stem = stripExt(rf.name).trim();
                if (TRACK_ONLY_BIN.matcher(stem).matches()) {
                    // Only attach generic track01.bin when this folder has a SINGLE unambiguous .cue/.gdi sheet (never .m3u)!
                    parent = soleCueSheet;
                } else {
                    String exactBinStem = DISC_TRACK.matcher(stem).replaceFirst("")
                            .trim().toLowerCase(Locale.ROOT);
                    if (!exactBinStem.isEmpty())
                        parent = cueParent.get(exactBinStem);
                }
            }
            if (parent == null && discSys && !m3uByTarget.isEmpty() && !"m3u".equals(rf.ext)) {
                parent = m3uByTarget.get(rf.name.toLowerCase(Locale.ROOT));
            }
            if (parent != null && !parent.docId.equals(rf.docId)) {
                if (discSys && !m3uByTarget.isEmpty() && !"m3u".equals(parent.ext)) {
                    RawFile m3u = m3uByTarget.get(parent.name.toLowerCase(Locale.ROOT));
                    if (m3u != null)
                        parent = m3u;
                }
                extraBytes.put(parent.docId, extraBytes.getOrDefault(parent.docId, 0L) + Math.max(0L, rf.size));
                extraUris.computeIfAbsent(parent.docId, k -> new ArrayList<>())
                        .add(buildDocumentUriUsingTree(tree, rf.docId));
                continue;
            }
            kept.add(rf);
        }
        // Also collapse any subfolder CUE/GDI disc entries whose relative innerSheetPath is explicitly listed in an .m3u
        if (discSys && !m3uByTarget.isEmpty()) {
            Iterator<Map.Entry<String, Entry>> it = out.entrySet().iterator();
            while (it.hasNext()) {
                Entry sub = it.next().getValue();
                if (sub.isFolder && parentDocId.equals(sub.consoleFolderId) && !sub.innerSheetPath.isEmpty()) {
                    RawFile m3u = m3uByTarget.get(sub.innerSheetPath.toLowerCase(Locale.ROOT));
                    if (m3u != null) {
                        extraBytes.put(m3u.docId, extraBytes.getOrDefault(m3u.docId, 0L) + Math.max(0L, sub.size));
                        extraUris.computeIfAbsent(m3u.docId, k -> new ArrayList<>()).add(sub.docUri);
                        it.remove();
                    }
                }
            }
        }
        for (RawFile rf : kept) {
            Uri docUri = buildDocumentUriUsingTree(tree, rf.docId);
            long totalSize = Math.max(0L, rf.size) + extraBytes.getOrDefault(rf.docId, 0L);
            List<Uri> companions = extraUris.getOrDefault(rf.docId, Collections.emptyList());
            out.put(rf.docId, new Entry(system, rf.name, folderLabel, totalSize,
                    tree, docUri, rf.docId, parentDocId, false, rf.mod, companions));
        }
    }

    /**
     * Handles subfolders inside a console directory:
     * - On disc systems, collapses a true single-game disc folder ONLY when it has zero nested
     *   subdirectories, zero non-ROM files, was not truncated, has exactly one .cue/.gdi sheet, and EVERY
     *   other file in the folder is a companion .bin/.img/.iso track of that exact sheet (never hides another region/chd!).
     * - Otherwise recurses 1 level so every individual ROM is listed and deletable independently.
     */
    private static void scanGameSubdir(Mappen mappen, Uri tree, String consoleFolderId,
            String subDocId, String dirName, String system, String folderLabel, long dirMod,
            Map<String, Entry> out) {
        if (isNonGameDir(dirName))
            return;
        boolean discSys = DISC_SYSTEMS.contains(system);
        if (!discSys) {
            scanFolder(mappen, tree, subDocId, system, folderLabel + " › " + dirName, out, false);
            return;
        }
        List<Mappen.Rij> rijen = mappen.lees(tree, subDocId);
        if (rijen == null)
            return;
        int seen = 0;
        long totalSize = 0L;
        boolean hasRom = false, hasSubdir = false, hasNonRom = false, truncated = false;
        String soleSheetName = null;
        int sheetCount = 0;
        List<String> nonSheetFiles = new ArrayList<>();
        List<String> rawTracks = new ArrayList<>();
        for (Mappen.Rij r : rijen) {
            if (++seen > MAX_SUBDIR_FILES) {
                truncated = true;
                break;
            }
            String name = r.naam;
            if (r.map) {
                hasSubdir = true;
                continue;
            }
            if (name == null || name.isEmpty() || name.startsWith("."))
                continue;
            totalSize += Math.max(0L, r.maat);
            if (isRomFile(system, name, r.maat)) {
                hasRom = true;
                String ext = Systems.ext(name);
                if ("cue".equals(ext) || "gdi".equals(ext)) {
                    sheetCount++;
                    soleSheetName = name;
                } else {
                    nonSheetFiles.add(name);
                }
            } else if ("raw".equals(Systems.ext(name))) {
                rawTracks.add(name);
            } else {
                hasNonRom = true;
            }
        }
        if (!hasRom)
            return;
        // .raw is an audio track of a .gdi and a stray file anywhere else
        if (!rawTracks.isEmpty()) {
            if (sheetCount == 1 && "gdi".equals(Systems.ext(soleSheetName)))
                nonSheetFiles.addAll(rawTracks);
            else
                hasNonRom = true;
        }
        boolean allTracksMatchSheet = sheetCount == 1 && soleSheetName != null && !nonSheetFiles.isEmpty();
        if (allTracksMatchSheet) {
            String sheetStem = stripExt(soleSheetName).trim().toLowerCase(Locale.ROOT);
            for (String nf : nonSheetFiles) {
                String ext = Systems.ext(nf);
                if (!("bin".equals(ext) || "img".equals(ext) || "iso".equals(ext) || "raw".equals(ext))) {
                    allTracksMatchSheet = false;
                    break;
                }
                String stem = stripExt(nf).trim();
                if (!TRACK_ONLY_BIN.matcher(stem).matches()) {
                    String trackBase = DISC_TRACK.matcher(stem).replaceFirst("").trim().toLowerCase(Locale.ROOT);
                    if (!trackBase.equals(sheetStem)) {
                        allTracksMatchSheet = false;
                        break;
                    }
                }
            }
        }
        boolean singleGameDiscFolder = !hasSubdir && !hasNonRom && !truncated && allTracksMatchSheet;
        if (singleGameDiscFolder) {
            Uri subUri = buildDocumentUriUsingTree(tree, subDocId);
            out.put(subDocId, new Entry(system, dirName, folderLabel + " › " + dirName, totalSize,
                    tree, subUri, subDocId, consoleFolderId, true, dirMod,
                    Collections.emptyList(), dirName + "/" + soleSheetName));
        } else {
            scanFolder(mappen, tree, subDocId, system, folderLabel + " › " + dirName, out, false);
        }
    }
}
