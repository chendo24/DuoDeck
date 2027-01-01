package nl.duodeck;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Net.*;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;

/**
 * Categorizes, locates, stores, scans and cleans up game Updates & DLC packages
 * (Switch, 3DS, Wii U, PS3, PS Vita, PSP, Xbox 360, PS4).
 *
 * Updates and DLC live alongside console folders, in a tree grouped by console and game.
 * Older locations are still scanned read-only. Only a deliberate personal SAF choice overrides
 * the grouped destination. A rescan never moves files or makes directories.
 */
final class Addons {
    static final String BASE = "", UPDATE = "update", DLC = "dlc";
    static final String LAYOUT_BESIDE = "beside", LAYOUT_INSIDE = "inside", LAYOUT_CUSTOM = "custom";
    static final String ROOT_ADDONS_DIR = "Updates en DLC's", LEGACY_ROOT = "_addons";
    static final String DIR_UPDATES = "Updates", DIR_DLC = "DLC's";

    private static final Set<String> SUPPORTED_SYSTEMS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "Switch", "3DS", "WiiU", "PS3", "Vita", "PSP", "Xbox360", "PS4")));

    /** Full 16-hex Switch Title ID (bracketed [0100...], parenthesized, or standalone token). */
    private static final Pattern SWITCH_TID = Pattern.compile(
            "(?i)(?:^|[\\[\\(\\s._\\-/])(0100[0-9a-f]{12})(?=$|[\\]\\)\\s._\\-/])");
    /** Strict DLC markers: matches standalone/tagged DLC while excluding title-initial "DLC Quest" & "+ Expansion Pass". */
    private static final Pattern DLC_PAT = Pattern.compile(
            "(?i)(?:\\[\\s*dlc(?:\\s+[^\\]]*)?\\s*\\]|\\(\\s*dlc(?:\\s+[^)]*)?\\s*\\)"
                    + "|(?<![a-z0-9])dlc(?![a-z0-9])(?![._\\s\\-]+quest\\b)"
                    + "|(?<!\\+\\s)\\b(?:booster\\s+course\\s+pass|expansion\\s+pass|season\\s+pass|add[\\-\\s]?on(?:s)?|fighters?\\s+pass|wave\\s*\\d+\\s*[\\-–]\\s*\\d+|challenger[\\s_]*pack[\\s_]*\\d+)\\b)");
    private static final Pattern UPDATE_PAT = Pattern.compile(
            "(?i)(?:\\[\\s*(?:upd|update|patch)(?:\\s+[^\\]]*)?\\s*\\]|\\(\\s*(?:upd|update|patch)(?:\\s+[^)]*)?\\s*\\)"
                    + "|(?:^|[._\\s\\-/])(?:update|upd)(?:[._\\s\\-]*v?\\d|$|[._\\s\\-/])"
                    + "|(?:^|[._\\s\\-])v\\d+(?:\\.\\d+){1,3}[._\\s\\-]*(?:upd|update)(?:$|[._\\s\\-\\)\\]])"
                    + "|(?:^|[._\\s\\-])patch[._\\s\\-]*v?\\d+(?:\\.\\d+)+)");
    /** "TU5" is only read as a title update on Xbox 360. */
    private static final Pattern XBOX_TU_PAT = Pattern.compile("(?i)(?:^|[._\\s\\-\\(\\[])tu\\s?\\d+(?=$|[._\\s\\-\\)\\]])");
    /** 3DS and Wii U Title IDs; the first eight digits give the kind. */
    private static final Pattern CTR_TID = Pattern.compile(
            "(?i)(?:^|[\\[\\(\\s._\\-/])((?:00040000|0004000e|0004008c|00050000|0005000e|0005000c)[0-9a-f]{8})(?=$|[\\]\\)\\s._\\-/])");
    /** File types that are always a whole game, whatever the name says. */
    private static final Set<String> FULL_GAME_EXTS = new HashSet<>(Arrays.asList(
            "xci", "xcz", "3ds", "cci", "cxi", "zcci", "wua", "wud", "wux", "iso", "cso", "zso", "chd", "vpk"));
    private static final Pattern BUNDLE_WORD = Pattern.compile(
            "(?i)(?:^|[^a-z0-9])(?:(?:incl|included)(?![a-z0-9])|(?:base|game)[\\s_]*\\+)");
    /** "Update 1.2 incl. DLC" has no game in it. */
    private static final Pattern ADDON_FIRST = Pattern.compile("(?i)^[^a-z0-9]*(?:update|upd|patch|dlc|all[\\s_]+dlc)(?![a-z])(?![._\\s\\-]+quest\\b)");
    private static final Pattern BUNDLE_DIR = Pattern.compile(
            "(?i)\\+|(?:^|[^a-z0-9])(?:base|game|incl|included)(?![a-z0-9])");
    /** A version written without "v" behind the word update or patch. */
    private static final Pattern UPDATE_VER = Pattern.compile(
            "(?i)(?:^|[^a-z])(?:update|upd|patch)[ ._\\-]*v?(\\d+(?:\\.\\d+){1,3})");
    /** Matches both bracketed [v1376256] / (v393216) AND unbracketed _v262144 Switch version numbers. */
    private static final Pattern HIGH_VER_TAG = Pattern.compile("(?i)(?:^|[\\(\\[._\\s\\-])v([1-9]\\d{4,})(?=$|[\\)\\]._\\s\\-])");
    private static final Pattern SEMVER_TAG = Pattern.compile("(?i)(?:^|[\\(\\[\\s._\\-/])v(\\d+(?:\\.\\d+){1,3})(?=[\\)\\]\\s._\\-/]|$)");
    private static final Pattern DLC_PACK_LABEL = Pattern.compile(
            "(?i)\\b((?:wave\\s*\\d+(?:\\s*[\\-–]\\s*\\d+)?|dlc\\s*pack\\s*\\d+|challenger\\s*pack\\s*\\d+|part\\s*\\d+|booster\\s+course\\s+pass"
                    + "|expansion\\s+pass|season\\s+pass|fighters?\\s+pass(?:\\s*vol\\.?\\s*\\d+)?|dlc\\s+unlocker))\\b");
    /** Lowercase scene group prefix (e.g. v-hades_ii_v262144); case-sensitive so Pac-Man/F-Zero/R-Type are untouched. */
    private static final Pattern SCENE_PREFIX = Pattern.compile("^[a-z]{1,3}-(?=[a-z0-9]{2,}[_.\\-])");
    private static final Pattern TRAILING_VER_NUM = Pattern.compile("(?i)[._\\s\\-]+v\\d+(?:\\.\\d+)*(?:[._\\s\\-]*(?:update|upd|patch).*)?$");
    private static final Pattern STRIP_ADDON_SUFFIX = Pattern.compile(
            "(?i)(?:(?:\\s*[\\-–—:]\\s*|\\s+)(?:wave\\s*\\d+.*|dlc\\s*pack.*|challenger\\s*pack.*|dlc\\s+unlocker.*|booster\\s+course.*|expansion\\s+pass.*|season\\s+pass.*|fighters?\\s+pass.*)"
                    + "|[._\\s\\-]+(?:update|upd|dlc)(?:[._\\s\\-].*)?)$");
    private static final Pattern TRAILING_TAGS = Pattern.compile("\\s*(?:(?:\\([^()]*\\)|\\[[^\\[\\]]*\\])\\s*)+$");

    private static final Set<String> UPDATE_DIR_NAMES = new HashSet<>(Arrays.asList(
            "update", "updates", "upd", "patch", "patches"));
    private static final Set<String> DLC_DIR_NAMES = new HashSet<>(Arrays.asList(
            "dlc", "dlcs", "dlc's", "addon", "addons", "add-on", "add-ons"));
    private static final Set<String> COMBINED_DIR_NAMES = new HashSet<>(Arrays.asList(
            "updates_and_dlc", "updatesanddlc", "updates-and-dlc", "dlc_and_updates", "updates_dlc", "update_dlc",
            "updates & dlc", "update & dlc", "updates and dlc", "dlc & updates", "dlc and updates"));

    private static final int MAX_ADDON_FILES_PER_DIR = 1000;

    static boolean supported(String system) {
        return system != null && SUPPORTED_SYSTEMS.contains(system) && Systems.hasFolder(system);
    }

    static boolean isAddonKind(String kind) {
        return UPDATE.equals(kind) || DLC.equals(kind);
    }

    static String kindLabel(String kind) {
        return UPDATE.equals(kind) ? "Update" : DLC.equals(kind) ? "DLC" : "Basisspel";
    }

    /** Extracts exact 16-hex Switch Title ID (lowercase) if present, else empty string. */
    static String switchTitleId(String rawName) {
        if (rawName == null || rawName.isEmpty())
            return "";
        Matcher m = SWITCH_TID.matcher(rawName);
        return m.find() ? m.group(1).toLowerCase(Locale.ROOT) : "";
    }

    /**
     * Per Nintendo Switch HOS spec:
     * - Base:   (tid & 0x1FFF) == 0x0000  (e.g. 0100152000022000)
     * - Update: (tid & 0x1FFF) == 0x0800  (e.g. 0100152000022800)
     * - DLC:    bit 12 set (base + 0x1000 | dlcIndex, e.g. 0100152000023001)
     * Masking `tid & ~0x1FFFL` maps Base, Update AND all DLCs to the EXACT same 16-hex Base Title ID!
     */
    static String switchBaseTid(String rawName) {
        String hex = switchTitleId(rawName);
        if (hex.isEmpty())
            return "";
        try {
            long tid = Long.parseUnsignedLong(hex, 16);
            return String.format(Locale.ROOT, "%016x", tid & ~0x1FFFL);
        } catch (Exception ignored) {
            return "";
        }
    }

    /** Returns true when a Switch filename carries an authoritative Base Game Title ID (...000 with bit 12 = 0). */
    static boolean hasSwitchBaseTid(String rawName) {
        String hex = switchTitleId(rawName);
        if (hex.isEmpty())
            return false;
        try {
            long tid = Long.parseUnsignedLong(hex, 16);
            return (tid & 0x1FFFL) == 0L;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** The kind a 3DS or Wii U Title ID states, or null without such an ID. */
    private static String ctrKind(String system, String name) {
        if (name == null || !("3DS".equals(system) || "WiiU".equals(system)))
            return null;
        Matcher m = CTR_TID.matcher(name);
        if (!m.find())
            return null;
        String high = m.group(1).substring(0, 8).toLowerCase(Locale.ROOT);
        return high.endsWith("0000") ? BASE : high.endsWith("e") ? UPDATE : DLC;
    }

    /** True when the Title ID in this name says it is the base game itself. */
    static boolean hasBaseTid(String system, String name) {
        return hasSwitchBaseTid(name) || BASE.equals(ctrKind(system, name));
    }

    /** A whole game, or a bundle with the game in it: never advise deleting such a file. */
    static boolean isWholeGameName(String leaf) {
        if (FULL_GAME_EXTS.contains(Systems.ext(leaf)))
            return true;
        if (ADDON_FIRST.matcher(leaf).find())
            return false;
        if (BUNDLE_WORD.matcher(leaf).find())
            return true;
        int plus = leaf.indexOf('+');
        if (plus < 0)
            return false;
        String left = leaf.substring(0, plus);
        return !DLC_PAT.matcher(left).find() && !UPDATE_PAT.matcher(left).find();
    }

    /** Classifies a single filename or path segment (without parent directory inheritance). */
    private static String classifySegment(String system, String seg) {
        if (seg == null || seg.isEmpty())
            return BASE;
        String hex = switchTitleId(seg);
        if (!hex.isEmpty()) {
            try {
                long tid = Long.parseUnsignedLong(hex, 16);
                long low13 = tid & 0x1FFFL;
                if (low13 == 0L)
                    return BASE;
                if (low13 == 0x0800L)
                    return UPDATE;
                return DLC;
            } catch (Exception ignored) {
            }
        }
        String ctr = ctrKind(system, seg);
        if (ctr != null)
            return ctr;
        if (DLC_PAT.matcher(seg).find())
            return DLC;
        if (UPDATE_PAT.matcher(seg).find())
            return UPDATE;
        if ("Xbox360".equals(system) && XBOX_TU_PAT.matcher(seg).find())
            return UPDATE;
        if ("Switch".equals(system) && HIGH_VER_TAG.matcher(seg).find())
            return UPDATE;
        return BASE;
    }

    /**
     * Classifies a filename, relative path, or download variant label into BASE, UPDATE, or DLC.
     * Always evaluates the leaf filename FIRST so a parent folder's TID or mixed bundle name never overrides
     * the file's own authoritative Title ID or Update/DLC kind; falls back to parent path only when requested.
     */
    static String classify(String system, String rawPathOrName) {
        return classify(system, rawPathOrName, true);
    }

    static String classify(String system, String rawPathOrName, boolean allowDirFallback) {
        if (rawPathOrName == null || rawPathOrName.isEmpty())
            return BASE;
        String full = rawPathOrName.replace('\\', '/').trim();
        int slash = full.lastIndexOf('/');
        String leaf = slash >= 0 && slash + 1 < full.length() ? full.substring(slash + 1) : full;
        String dir = slash > 0 ? full.substring(0, slash) : "";
        // 1. Leaf filename is strictly authoritative (TID, DLC, Update, high integer Switch version)
        if (!switchTitleId(leaf).isEmpty() || ctrKind(system, leaf) != null)
            return classifySegment(system, leaf);
        if (isWholeGameName(leaf))
            return BASE;
        String leafKind = classifySegment(system, leaf);
        if (isAddonKind(leafKind))
            return leafKind;
        // 2. Fallback to parent directory only when leaf had no TID/markers and caller allows dir inheritance
        if (allowDirFallback && !dir.isEmpty()) {
            // only the nearest folder, and never one that names a bundle
            String parent = dir.substring(dir.lastIndexOf('/') + 1);
            if (!BUNDLE_DIR.matcher(parent).find())
                return classifySegment(system, parent);
        }
        return BASE;
    }

    /** Extracts exact normalized version token for an Update (e.g. "3.0.5" or "1376256"), or empty if unversioned. */
    static String versionToken(String rawName) {
        if (rawName == null || rawName.isEmpty())
            return "";
        String norm = rawName.replace('\\', '/');
        Matcher sem = SEMVER_TAG.matcher(norm);
        if (sem.find())
            return "v" + trimZeros(sem.group(1));
        Matcher word = UPDATE_VER.matcher(norm);
        if (word.find())
            return "v" + trimZeros(word.group(1));
        Matcher hv = HIGH_VER_TAG.matcher(norm);
        if (hv.find())
            return "v" + hv.group(1);
        return "";
    }

    private static String trimZeros(String version) {
        // one dot stays, so "2.0.0" is not mistaken for a plain version number
        return version.replaceFirst("(?<=\\.\\d{1,9})(?:\\.0+)+$", "");
    }

    /** Two version tokens only contradict each other when both are of one sort (1.2.1 or 393216). */
    static boolean versionClash(String a, String b) {
        return !a.isEmpty() && !b.isEmpty() && a.indexOf('.') >= 0 == b.indexOf('.') >= 0 && !a.equals(b);
    }

    /** The most telling pack name: a numbered pack before "part N", a numbered pass, or a bare pass name. */
    private static String packName(String text) {
        String best = "";
        int bestRank = 9;
        Matcher m = DLC_PACK_LABEL.matcher(text);
        while (m.find()) {
            String found = m.group(1);
            String low = found.toLowerCase(Locale.ROOT);
            int rank = !low.matches("(?s).*\\d.*") ? 3 : low.startsWith("fighter") ? 2 : low.startsWith("part") ? 1 : 0;
            if (rank < bestRank) {
                best = found;
                bestRank = rank;
            }
        }
        return best;
    }

    /** Extracts exact normalized non-generic DLC pack identifier (e.g. "wave16", "dlcpack1"), or empty if generic. */
    static String dlcPackToken(String rawName) {
        if (rawName == null || rawName.isEmpty())
            return "";
        String pack = packName(rawName.replace('\\', '/').replace('_', ' '));
        // a pass without a number names the whole series, not one pack
        return pack.matches("(?s).*\\d.*") ? Store.normalize(pack) : "";
    }

    /** Extracts a concise, friendly label for an Update or DLC (e.g. "Update v3.0.5" or "DLC · Wave 1-6"). */
    static String shortLabel(String kind, String rawPathOrName, String gameTitle) {
        String full = rawPathOrName == null ? "" : rawPathOrName.replace('\\', '/').trim();
        int slash = full.lastIndexOf('/');
        String leaf = slash >= 0 && slash + 1 < full.length() ? full.substring(slash + 1) : full;
        String fullStem = OwnedRoms.stripExt(full).replace('_', ' ').replaceAll("\\s+", " ").trim();
        String leafStem = OwnedRoms.stripExt(leaf).replace('_', ' ').replaceAll("\\s+", " ").trim();
        if (UPDATE.equals(kind)) {
            Matcher ver = SEMVER_TAG.matcher(fullStem);
            if (ver.find())
                return "Update v" + ver.group(1);
            Matcher word = UPDATE_VER.matcher(fullStem);
            if (word.find())
                return "Update v" + word.group(1);
            Matcher hv = HIGH_VER_TAG.matcher(fullStem);
            if (hv.find())
                return "Update v" + hv.group(1);
            return "Update";
        }
        if (DLC.equals(kind)) {
            String pack = packName(fullStem);
            if (!pack.isEmpty()) {
                String found = pack.replaceAll("\\s+", " ").trim();
                if (found.toLowerCase(Locale.ROOT).startsWith("dlc"))
                    return found;
                return "DLC · " + found;
            }
            if (gameTitle != null && !gameTitle.isEmpty()) {
                String clean = TRAILING_TAGS.matcher(leafStem).replaceFirst("").trim();
                String lowClean = clean.toLowerCase(Locale.ROOT);
                String lowTitle = gameTitle.trim().toLowerCase(Locale.ROOT);
                if (lowClean.startsWith(lowTitle) && clean.length() > lowTitle.length() + 3) {
                    String rest = clean.substring(lowTitle.length()).replaceFirst("^[\\s\\-–—:]+", "").trim();
                    if (!rest.isEmpty() && rest.length() <= 48)
                        return rest.toLowerCase(Locale.ROOT).startsWith("dlc") ? rest : "DLC · " + rest;
                }
            }
            return "DLC-pakket";
        }
        return leafStem.isEmpty() ? kindLabel(kind) : leafStem;
    }

    /** Derives the normalized game lookup key (same namespace as OwnedRoms.key) for an Update/DLC filename. */
    static String gameKeyForAddon(String system, String fileName) {
        if (system == null || system.isEmpty() || fileName == null || fileName.isEmpty())
            return "";
        String leaf = fileName.replace('\\', '/');
        int slash = leaf.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < leaf.length())
            leaf = leaf.substring(slash + 1);
        String rawStem = OwnedRoms.stripExt(leaf).trim();
        if (!rawStem.contains(" "))
            rawStem = SCENE_PREFIX.matcher(rawStem).replaceFirst("").trim();
        String stem = rawStem.replace('_', ' ').trim();
        return OwnedRoms.key(system, baseTitle(TRAILING_TAGS.matcher(Guide.title(stem)).replaceFirst("").trim()));
    }

    /** An add-on tag with more words of the name after it. */
    private static final Pattern TAG_MIDWAY =
            Pattern.compile("(?i)(?<=\\S)\\s*[\\[(](?:DLC|UPD|Update)\\b[^\\])]*[\\])](?=\\s*[\\p{L}\\p{N}])");
    /** Second guess for "Game - Name of the DLC": the title before the last " - " or before a tag halfway, or empty. */
    static String altGameKeyForAddon(String system, String fileName) {
        if (system == null || system.isEmpty() || fileName == null || fileName.isEmpty())
            return "";
        String leaf = fileName.replace('\\', '/');
        leaf = leaf.substring(leaf.lastIndexOf('/') + 1);
        String stem = OwnedRoms.stripExt(leaf).replace('_', ' ').trim();
        String noTags = TRAILING_TAGS.matcher(Guide.title(stem)).replaceFirst("").trim();
        int dash = noTags.lastIndexOf(" - ");
        if (dash <= 0) {
            // "Hollow Knight [DLC] Godmaster": what stands before the tag is the game
            Matcher tag = TAG_MIDWAY.matcher(stem);
            if (!tag.find())
                return "";
            String voor = OwnedRoms.key(system, baseTitle(Guide.title(stem.substring(0, tag.start())).trim()));
            return voor.equals(gameKeyForAddon(system, fileName)) ? "" : voor;
        }
        // "Zelda - Breath of the Wild DLC Pack 1": the part after the dash is still the game's own title
        String tail = noTags.substring(dash + 3).trim();
        if (!baseTitle(tail).equals(tail))
            return "";
        String alt = OwnedRoms.key(system, baseTitle(noTags.substring(0, dash).trim()));
        return alt.equals(gameKeyForAddon(system, fileName)) ? "" : alt;
    }

    /** Strips version and Update/DLC suffixes from a name without tags. */
    private static String baseTitle(String noTags) {
        String cleaned = noTags;
        for (int pass = 0; pass < 3; pass++) {
            String prev = cleaned;
            cleaned = TRAILING_VER_NUM.matcher(cleaned).replaceFirst("").trim();
            cleaned = STRIP_ADDON_SUFFIX.matcher(cleaned).replaceFirst("").trim();
            cleaned = TRAILING_TAGS.matcher(cleaned).replaceFirst("").trim();
            if (cleaned.equals(prev))
                break;
        }
        return cleaned.isEmpty() ? noTags : cleaned;
    }

    private static String shortHash16(String input) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest((input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++)
                sb.append(String.format(Locale.ROOT, "%02x", d[i] & 0xff));
            return sb.toString();
        } catch (Exception ignored) {
            return Integer.toHexString(input == null ? 0 : input.hashCode());
        }
    }

    /** A downloadable Update or DLC offer discovered from BlueRoms, ROMSFUN, or sibling catalog entries. */
    static final class Offer {
        final String kind; // UPDATE or DLC
        final String label;
        final String fileName; // Exact leaf filename or variant label
        final String sourceName; // "ROMSFUN" or "BlueRoms" etc.
        final String sourceKind; // "romsource" or "blueroms" or "direct"
        final String arg1, arg2, variantUrl;
        final long bytes;
        final boolean direct;

        Offer(String kind, String label, String fileName, String sourceName, String sourceKind,
                String arg1, String arg2, String variantUrl, long bytes, boolean direct) {
            this.kind = kind;
            this.label = label == null ? kindLabel(kind) : label;
            this.fileName = fileName == null ? "" : fileName;
            this.sourceName = sourceName == null ? "" : sourceName;
            this.sourceKind = sourceKind == null ? "" : sourceKind;
            this.arg1 = arg1 == null ? "" : arg1;
            this.arg2 = arg2 == null ? "" : arg2;
            this.variantUrl = variantUrl == null ? "" : variantUrl;
            this.bytes = Math.max(0L, bytes);
            this.direct = direct;
        }

        String dedupeKey() {
            String tid = switchTitleId(fileName);
            if (!tid.isEmpty()) {
                if (UPDATE.equals(kind)) {
                    String vt = versionToken(fileName.isEmpty() ? label : fileName);
                    return vt.isEmpty() ? kind + "|tid:" + tid : kind + "|tid:" + tid + "|ver:" + vt;
                }
                return kind + "|tid:" + tid;
            }
            if (UPDATE.equals(kind)) {
                String vt = versionToken(fileName.isEmpty() ? label : fileName);
                if (!vt.isEmpty())
                    return kind + "|ver:" + vt;
            }
            if (DLC.equals(kind)) {
                String pt = dlcPackToken(fileName.isEmpty() ? label : fileName);
                if (!pt.isEmpty())
                    return kind + "|pack:" + pt;
            }
            String norm = Store.normalize(label + " " + OwnedRoms.stripExt(fileName));
            return kind + "|" + norm;
        }

        String queueKey(String baseGameKey) {
            String sig = shortHash16(kind + "|" + fileName + "|" + label + "|" + variantUrl);
            return baseGameKey + "|addon:" + kind + ":" + sig;
        }

        /** Reconstructs an Offer from a queued addon Entry so resolveOffer() works cleanly without source switches. */
        static Offer fromQueueEntry(DownloadQueue.Entry e) {
            if (e == null || !e.isAddon())
                return null;
            String fn = e.addonFile != null && !e.addonFile.isEmpty() ? e.addonFile : e.expectedFile;
            return new Offer(e.addonKind, e.addonLabel, fn, e.source, e.kind,
                    e.arg1, e.arg2, e.link, e.expectedBytes, DownloadMethod.DIRECT.equals(e.method));
        }
    }

    /**
     * Source-neutral SPI for ROM sources that can supply downloadable Updates & DLCs.
     * Built-in sources (BlueRoms, ROMSFUN) register automatically; any future or custom source
     * plugs in via {@link #registerProvider(Provider)} without touching Store or BackgroundRunner.
     */
    interface Provider {
        /** Canonical source type key (e.g. RomSources.BLUEROMS, RomSources.ROMSFUN, or custom). */
        String sourceType();

        /** True when {@link #list(Net, Catalog.Game)} performs network I/O rather than reading loaded details. */
        default boolean needsNetwork() {
            return true;
        }

        /** True when this provider can inspect {@code game} for Update/DLC offers. */
        boolean supports(Catalog.Game game);

        /** Lists Update & DLC offers for {@code game}. Throw on transient failure so callers may retry. */
        List<Offer> list(Net net, Catalog.Game game) throws Exception;

        /**
         * Resolves a direct HTTPS download URL for {@code offer} (for direct providers).
         * Returns empty string when handled via TorBox/magnet rather than direct HTTPS.
         */
        default String resolve(Net net, Offer offer, Catalog.Game game,
                AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
            return "";
        }
    }

    private static final List<Provider> PROVIDERS = new CopyOnWriteArrayList<>();

    static {
        // Default built-in providers (extensible in Phase 2 / future sources via registerProvider).
        registerProvider(new Provider() {
            @Override
            public String sourceType() {
                return BlueRoms.TYPE;
            }
            @Override
            public boolean needsNetwork() {
                return false;
            }
            @Override
            public boolean supports(Catalog.Game game) {
                return game != null && supported(game.system)
                        && game.blue != null && !game.blue.identity.isEmpty();
            }
            @Override
            public List<Offer> list(Net net, Catalog.Game game) {
                if (!supports(game))
                    return Collections.emptyList();
                BlueRoms.Details d = game.blue.details != null ? game.blue.details : Fotos.van(game);
                return d == null || d.files.isEmpty() ? Collections.emptyList() : fromBlueRoms(game, d);
            }
        });
        registerProvider(new Provider() {
            @Override
            public String sourceType() {
                return RomSources.ROMSFUN;
            }
            @Override
            public boolean needsNetwork() {
                return true;
            }
            @Override
            public boolean supports(Catalog.Game game) {
                return game != null && supported(game.system)
                        && game.offer != null && RomSources.ROMSFUN.equals(game.offer.type);
            }
            @Override
            public List<Offer> list(Net net, Catalog.Game game) {
                return supports(game) ? RomsFun.listAddons(net, game) : Collections.emptyList();
            }
            @Override
            public String resolve(Net net, Offer offer, Catalog.Game game,
                    AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
                Net.require(offer != null && offer.variantUrl != null
                        && offer.variantUrl.startsWith("https://romsfun.com/download/"),
                        "Ongeldige ROMSFUN-variantlink.");
                return RomsFun.resolveVariantUrl(net, offer.variantUrl, game, cancelFlag, progress);
            }
        });
    }

    /** Registers or replaces an addon provider keyed by {@link Provider#sourceType()}. */
    static synchronized void registerProvider(Provider provider) {
        if (provider == null || provider.sourceType() == null || provider.sourceType().isEmpty())
            return;
        String type = provider.sourceType();
        for (int i = 0; i < PROVIDERS.size(); i++) {
            if (type.equals(PROVIDERS.get(i).sourceType())) {
                PROVIDERS.set(i, provider);
                return;
            }
        }
        PROVIDERS.add(provider);
    }

    /** Removes a registered addon provider by source type (used on source retirement or in tests). */
    static synchronized void unregisterProvider(String sourceType) {
        if (sourceType == null || sourceType.isEmpty())
            return;
        PROVIDERS.removeIf(p -> sourceType.equals(p.sourceType()));
    }

    /** Snapshot of all registered addon providers in registration order. */
    static List<Provider> providers() {
        return Collections.unmodifiableList(new ArrayList<>(PROVIDERS));
    }

    /** Looks up a registered provider by canonical source type. */
    static Provider providerFor(String sourceType) {
        if (sourceType == null || sourceType.isEmpty())
            return null;
        for (Provider p : PROVIDERS)
            if (sourceType.equals(p.sourceType()))
                return p;
        return null;
    }

    /** Looks up the registered provider responsible for {@code offer}. */
    static Provider providerForOffer(Offer offer) {
        if (offer == null)
            return null;
        if ("romsource".equals(offer.sourceKind) && !offer.arg1.isEmpty()) {
            Provider p = providerFor(offer.arg1);
            if (p != null)
                return p;
        }
        Provider byKind = providerFor(offer.sourceKind);
        return byKind != null ? byKind : providerFor(offer.arg1);
    }

    /** Collects & merges offers from all synchronous (non-network) providers across candidate games. */
    static List<Offer> collectLocal(Collection<Catalog.Game> candidates) {
        if (candidates == null || candidates.isEmpty())
            return Collections.emptyList();
        List<Offer> raw = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Catalog.Game g : candidates) {
            if (g == null || !supported(g.system))
                continue;
            for (Provider p : PROVIDERS) {
                if (p.needsNetwork() || !p.supports(g))
                    continue;
                String dedupe = p.sourceType() + "|"
                        + (g.blue != null ? g.blue.identity : (g.offer != null ? g.offer.identity() : g.key()));
                if (!seen.add(dedupe))
                    continue;
                try {
                    raw.addAll(p.list(null, g));
                } catch (Exception ignored) {
                }
            }
        }
        return mergeOffers(raw);
    }

    /** Resolves a direct download URL for {@code offer} via its registered {@link Provider}. */
    static String resolveOffer(Net net, Offer offer, Catalog.Game game,
            AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        Provider p = providerForOffer(offer);
        Net.require(p != null, "Deze bron ondersteunt geen directe update- of DLC-downloads meer.");
        String url = p.resolve(net, offer, game, cancelFlag, progress);
        Net.require(url != null && !url.isEmpty(), "Geen downloadlink gevonden voor deze update of DLC.");
        return url;
    }

    /** True when two offers from different providers represent the same Update or DLC (enables failover). */
    static boolean matchesOffer(Offer a, Offer b) {
        if (a == null || b == null || !isAddonKind(a.kind) || !a.kind.equals(b.kind))
            return false;
        String ta = switchTitleId(a.fileName), tb = switchTitleId(b.fileName);
        if (UPDATE.equals(a.kind)) {
            String va = versionToken(a.fileName.isEmpty() ? a.label : a.fileName);
            String vb = versionToken(b.fileName.isEmpty() ? b.label : b.fileName);
            if (versionClash(va, vb))
                return false;
            if (!ta.isEmpty() && !tb.isEmpty())
                return ta.equals(tb);
            return !va.isEmpty() && va.equals(vb);
        }
        if (!ta.isEmpty() && !tb.isEmpty())
            return ta.equals(tb);
        String pa = dlcPackToken(a.fileName.isEmpty() ? a.label : a.fileName);
        String pb = dlcPackToken(b.fileName.isEmpty() ? b.label : b.fileName);
        if (!pa.isEmpty() && !pb.isEmpty())
            return pa.equals(pb);
        return a.dedupeKey().equals(b.dedupeKey());
    }

    /** Extracts downloadable Update & DLC offers from a BlueRoms game's Details.files list. */
    static List<Offer> fromBlueRoms(Catalog.Game game, BlueRoms.Details d) {
        if (game == null || d == null || d.files.isEmpty() || !supported(game.system))
            return Collections.emptyList();
        BlueRoms.Offer bo = game.blue;
        if (bo == null || bo.identity.isEmpty())
            return Collections.emptyList();
        String dlPath = !d.download.isEmpty() ? d.download : bo.activeDownload();
        if (dlPath == null || dlPath.isEmpty())
            return Collections.emptyList();
        // Detect multi-file bundle folders (e.g. "Zelda (DLC) + Update/" containing base ROM + updates/DLC together):
        // in bundle folders, never let the folder name turn a plain base ROM into a fake Update/DLC!
        Map<String, Integer> dirPlayableCount = new HashMap<>();
        Set<String> dirHasLeafAddon = new HashSet<>();
        for (String rawFile : d.files) {
            if (rawFile == null || rawFile.isEmpty())
                continue;
            String normPath = rawFile.replace('\\', '/');
            int slash = normPath.lastIndexOf('/');
            String leaf = slash >= 0 && slash + 1 < normPath.length() ? normPath.substring(slash + 1) : normPath;
            if (!Systems.fits(game.system, leaf))
                continue;
            String dir = slash > 0 ? normPath.substring(0, slash) : "";
            if (!dir.isEmpty()) {
                dirPlayableCount.put(dir, dirPlayableCount.getOrDefault(dir, 0) + 1);
                if (isAddonKind(classify(game.system, leaf, false)))
                    dirHasLeafAddon.add(dir);
            }
        }
        List<Offer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String rawFile : d.files) {
            if (rawFile == null || rawFile.isEmpty())
                continue;
            String normPath = rawFile.replace('\\', '/');
            int slash = normPath.lastIndexOf('/');
            String leaf = slash >= 0 && slash + 1 < normPath.length() ? normPath.substring(slash + 1) : normPath;
            if (!Systems.fits(game.system, leaf))
                continue;
            String dir = slash > 0 ? normPath.substring(0, slash) : "";
            boolean isBundleDir = !dir.isEmpty() && dirPlayableCount.getOrDefault(dir, 0) > 1
                    && dirHasLeafAddon.contains(dir);
            String kind = classify(game.system, normPath, !isBundleDir);
            if (!isAddonKind(kind))
                continue;
            String label = shortLabel(kind, isBundleDir ? leaf : normPath, game.title);
            Offer o = new Offer(kind, label, leaf, BlueRoms.NAME, "blueroms",
                    bo.identity, dlPath, "", 0L, false);
            if (seen.add(o.dedupeKey()))
                out.add(o);
        }
        sortOffers(out);
        return out;
    }

    static void sortOffers(List<Offer> list) {
        list.sort((a, b) -> {
            int ka = UPDATE.equals(a.kind) ? 0 : 1;
            int kb = UPDATE.equals(b.kind) ? 0 : 1;
            if (ka != kb)
                return Integer.compare(ka, kb);
            if (a.direct != b.direct)
                return a.direct ? -1 : 1;
            return a.label.compareToIgnoreCase(b.label);
        });
    }

    @SafeVarargs
    static List<Offer> mergeOffers(List<Offer>... lists) {
        Map<String, Offer> byKey = new LinkedHashMap<>();
        for (List<Offer> list : lists) {
            if (list == null)
                continue;
            for (Offer o : list) {
                if (o == null || !isAddonKind(o.kind))
                    continue;
                String dk = o.dedupeKey();
                Offer existing = byKey.get(dk);
                if (existing == null || (!existing.direct && o.direct))
                    byKey.put(dk, o);
            }
        }
        List<Offer> merged = new ArrayList<>(byKey.values());
        sortOffers(merged);
        return merged;
    }

    // ---- Local downloaded Update/DLC files on SAF storage ----

    static final class LocalFile {
        final String system;
        final String kind; // UPDATE or DLC
        final String name;
        final String label;
        final String gameKey;
        final String altGameKey;
        final String switchBaseTid;
        final String folder;
        final long size;
        final long lastModified;
        final Uri treeUri;
        final Uri docUri;
        final String docId;
        final String parentFolderId;

        LocalFile(String system, String kind, String name, String folder, long size, long lastModified,
                Uri treeUri, Uri docUri, String docId, String parentFolderId) {
            this.system = system;
            this.kind = kind;
            this.name = name == null ? "" : name;
            this.label = shortLabel(kind, this.name, "");
            String game = gameInPath(system, parentFolderId, treeUri);
            this.gameKey = game.isEmpty() ? gameKeyForAddon(system, this.name) : OwnedRoms.key(system, game);
            this.altGameKey = game.isEmpty() ? altGameKeyForAddon(system, this.name) : "";
            this.switchBaseTid = "Switch".equals(system) ? switchBaseTid(this.name) : "";
            this.folder = folder == null ? "" : folder;
            this.size = Math.max(0L, size);
            this.lastModified = lastModified;
            this.treeUri = treeUri;
            this.docUri = docUri;
            this.docId = docId == null ? "" : docId;
            this.parentFolderId = parentFolderId == null ? "" : parentFolderId;
        }

        boolean canDelete() {
            return treeUri != null && docUri != null && !docId.isEmpty()
                    && !parentFolderId.isEmpty()
                    && !docId.equals(parentFolderId)
                    && !name.isEmpty() && !name.startsWith(".")
                    && !name.equalsIgnoreCase("noload.txt")
                    && !name.equalsIgnoreCase(".nomedia")
                    && !hasBaseTid(system, name);
        }
    }

    static final class ScanResult {
        final List<LocalFile> all;
        final Map<String, List<LocalFile>> byGameKey;
        final Map<String, List<LocalFile>> bySwitchBaseTid;

        ScanResult(List<LocalFile> all) {
            this.all = Collections.unmodifiableList(all);
            Map<String, List<LocalFile>> gk = new HashMap<>();
            Map<String, List<LocalFile>> sp = new HashMap<>();
            for (LocalFile f : all) {
                if (!f.gameKey.isEmpty())
                    gk.computeIfAbsent(f.gameKey, k -> new ArrayList<>()).add(f);
                if (!f.altGameKey.isEmpty())
                    gk.computeIfAbsent(f.altGameKey, k -> new ArrayList<>()).add(f);
                if (!f.switchBaseTid.isEmpty())
                    sp.computeIfAbsent(f.switchBaseTid, k -> new ArrayList<>()).add(f);
            }
            this.byGameKey = Collections.unmodifiableMap(gk);
            this.bySwitchBaseTid = Collections.unmodifiableMap(sp);
        }

        static final ScanResult EMPTY = new ScanResult(Collections.emptyList());

        ScanResult withoutDocIds(Set<String> removedDocIds) {
            if (removedDocIds == null || removedDocIds.isEmpty() || all.isEmpty())
                return this;
            List<LocalFile> kept = new ArrayList<>(all.size());
            for (LocalFile f : all)
                if (!removedDocIds.contains(f.docId))
                    kept.add(f);
            return kept.isEmpty() ? EMPTY : new ScanResult(kept);
        }

        List<LocalFile> forGame(String system, String titleOrFile, String fallbackFile) {
            if (all.isEmpty() || system == null || !supported(system))
                return Collections.emptyList();
            List<LocalFile> found = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            String k1 = OwnedRoms.key(system, titleOrFile);
            String directoryKey = OwnedRoms.key(system, gameFolder(titleOrFile));
            if (!directoryKey.isEmpty() && !directoryKey.equals(k1)) {
                List<LocalFile> inFolder = byGameKey.get(directoryKey);
                if (inFolder != null)
                    for (LocalFile f : inFolder)
                        if (seen.add(f.docId))
                            found.add(f);
            }
            if (!k1.isEmpty()) {
                List<LocalFile> hits = byGameKey.get(k1);
                if (hits != null)
                    for (LocalFile f : hits)
                        if (seen.add(f.docId))
                            found.add(f);
            }
            if (fallbackFile != null && !fallbackFile.isEmpty()) {
                String k2 = OwnedRoms.key(system, fallbackFile);
                if (!k2.isEmpty() && !k2.equals(k1)) {
                    List<LocalFile> hits = byGameKey.get(k2);
                    if (hits != null)
                        for (LocalFile f : hits)
                            if (seen.add(f.docId))
                                found.add(f);
                }
                if ("Switch".equals(system)) {
                    String baseTid = switchBaseTid(fallbackFile);
                    if (!baseTid.isEmpty()) {
                        found.removeIf(f -> !f.switchBaseTid.isEmpty() && !f.switchBaseTid.equals(baseTid));
                        List<LocalFile> hits = bySwitchBaseTid.get(baseTid);
                        if (hits != null)
                            for (LocalFile f : hits)
                                if (seen.add(f.docId))
                                    found.add(f);
                    }
                }
            }
            if (found.size() > 1) {
                found.sort((a, b) -> {
                    int ka = UPDATE.equals(a.kind) ? 0 : 1;
                    int kb = UPDATE.equals(b.kind) ? 0 : 1;
                    if (ka != kb)
                        return Integer.compare(ka, kb);
                    return a.name.compareToIgnoreCase(b.name);
                });
            }
            return found;
        }
    }

    // ---- SAF Folder Discovery, Layout Persistence & Creation ----

    static final class FolderInfo {
        final Uri updateDir;
        final Uri dlcDir;
        final String updatePath;
        final String dlcPath;
        final String sourceLayout; // LAYOUT_BESIDE, LAYOUT_INSIDE, LAYOUT_CUSTOM, or ""

        FolderInfo(Uri updateDir, Uri dlcDir, String updatePath, String dlcPath, String sourceLayout) {
            this.updateDir = updateDir;
            this.dlcDir = dlcDir;
            this.updatePath = updatePath == null ? "" : updatePath;
            this.dlcPath = dlcPath == null ? "" : dlcPath;
            this.sourceLayout = sourceLayout == null ? "" : sourceLayout;
        }

        boolean has(String kind) {
            return UPDATE.equals(kind) ? updateDir != null : DLC.equals(kind) && dlcDir != null;
        }

        Uri dir(String kind) {
            return UPDATE.equals(kind) ? updateDir : DLC.equals(kind) ? dlcDir : null;
        }

        String path(String kind) {
            return UPDATE.equals(kind) ? updatePath : DLC.equals(kind) ? dlcPath : "";
        }

        boolean hasAny() {
            return updateDir != null || dlcDir != null;
        }
    }

    private static String prefMapKey(String system, String kind) {
        return "addonMap." + system + "." + kind;
    }

    private static String prefLayoutKey(String system) {
        return "addonLayout." + system;
    }

    static String savedLayout(SharedPreferences p, String system) {
        return p == null || system == null ? "" : p.getString(prefLayoutKey(system), "");
    }

    static boolean hasRootFolder(SharedPreferences p) {
        return p != null && p.contains("map." + Systems.ROOT);
    }

    /** Defaults (including old "inside" and "_addons" settings) are per game.
     * An explicit personal folder is never silently replaced when it goes offline. */
    static boolean custom(SharedPreferences p, String system) {
        return LAYOUT_CUSTOM.equals(savedLayout(p, system)) || p.contains(prefMapKey(system, UPDATE))
                || p.contains(prefMapKey(system, DLC));
    }

    /** The label after the title is separate queue metadata, even on entries saved by older builds. */
    static String gameTitle(DownloadQueue.Entry entry) {
        String suffix = " · " + entry.addonLabel;
        return entry.title.endsWith(suffix) ? entry.title.substring(0, entry.title.length() - suffix.length())
                : Downloads.baseTitleOf(entry.key, entry.title);
    }

    static String success(DownloadQueue.Entry entry) {
        String title = gameTitle(entry);
        if (title.codePointCount(0, title.length()) > 34)
            title = title.substring(0, title.offsetByCodePoints(0, 33)).trim() + "…";
        return kindLabel(entry.addonKind) + " opgeslagen ✓" + (title.isEmpty() ? "" : " · " + title);
    }

    /** One readable FAT-compatible path component. Keep real spelling and Unicode, including apostrophes. */
    static String gameFolder(String title) {
        if (title == null)
            return "";
        String name = java.text.Normalizer.normalize(title, java.text.Normalizer.Form.NFC)
                .replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Cs}\\p{Z}]+", " ")
                .replaceAll("^[. ]+|[. ]+$", "")
                .replace(':', '꞉').replace('/', '／').replace('\\', '＼').replace('?', '？')
                .replace('*', '＊').replace('"', '”').replace('|', '｜').replace('<', '‹').replace('>', '›');
        if (name.isEmpty())
            return "";
        if (name.matches("(?i)(?:aux|prn|con|nul|com[1-9]|lpt[1-9])(?:\\..*)?"))
            name = "Spel - " + name;
        // Room for the original filename below the directory, even with multi-byte characters.
        if (name.getBytes(StandardCharsets.UTF_8).length > 160) {
            StringBuilder first = new StringBuilder();
            int bytes = 0;
            for (int i = 0; i < name.length();) {
                int cp = name.codePointAt(i);
                bytes += cp <= 0x7f ? 1 : cp <= 0x7ff ? 2 : cp <= 0xffff ? 3 : 4;
                if (bytes > 142)
                    break;
                first.appendCodePoint(cp);
                i += Character.charCount(cp);
            }
            name = first.toString().trim() + "… " + shortHash16(name).substring(0, 10);
        }
        return name;
    }

    static String displayPath(SharedPreferences p, String system) {
        return displayPath(p, system, T.ui("Spelnaam"), "");
    }

    static String displayPath(SharedPreferences p, DownloadQueue.Entry e) {
        return displayPath(p, e.system, gameTitle(e), e.addonKind);
    }

    static String displayPath(SharedPreferences p, String system, String title, String kind) {
        if (p == null || system == null)
            return "Wordt gevraagd bij download";
        if (custom(p, system)) {
            String uri = p.getString(prefMapKey(system, DLC.equals(kind) ? DLC : UPDATE), null);
            if (uri != null)
                try {
                    return "Eigen map · " + Systems.location(Files.parentId(Uri.parse(uri)));
                } catch (Exception ignored) {
                }
            return "Kies je eigen map opnieuw";
        }
        if (!hasRootFolder(p))
            return "Kies je ROM-hoofdmap of een eigen map";
        String last = UPDATE.equals(kind) ? DIR_UPDATES : DLC.equals(kind) ? DIR_DLC : DIR_UPDATES + " / " + DIR_DLC;
        return ROOT_ADDONS_DIR + " › " + Systems.folder(system) + " › " + gameFolder(title) + " › " + last;
    }

    /** Only the new known layout links a generic filename such as Update v2 to its game. */
    private static String gameInPath(String system, String parentId, Uri tree) {
        if (parentId == null || tree == null || !supported(system))
            return "";
        try {
            String prefix = Systems.childId(Files.parentId(tree), ROOT_ADDONS_DIR) + "/" + Systems.folder(system) + "/";
            if (parentId.regionMatches(true, 0, prefix, 0, prefix.length())) {
                String[] parts = parentId.substring(prefix.length()).split("/", -1);
                if (parts.length == 2 && !parts[0].startsWith(".")
                        && (DIR_UPDATES.equalsIgnoreCase(parts[1]) || DIR_DLC.equalsIgnoreCase(parts[1])))
                    return parts[0];
            }
        } catch (IllegalArgumentException ignored) {
        }
        return "";
    }

    private static String findChildDir(Mappen mappen, Uri tree, String parentDocId, Set<String> lowerCandidates) {
        List<Mappen.Rij> rijen = mappen.lees(tree, parentDocId);
        if (rijen != null)
            for (Mappen.Rij r : rijen)
                if (r.map && r.id != null && r.naam != null && lowerCandidates.contains(r.naam.toLowerCase(Locale.ROOT)))
                    return r.id;
        return null;
    }
    private static String findChildDirExact(Mappen mappen, Uri tree, String parentDocId, String exactName) {
        return findChildDir(mappen, tree, parentDocId, Collections.singleton(exactName.toLowerCase(Locale.ROOT)));
    }

    /** Refuse a file in place of a directory, ambiguous names or provider-generated "(1)" paths. */
    private static String child(ContentResolver cr, Uri tree, String parent, String name) throws Exception {
        require(!name.isEmpty() && !name.startsWith(".") && !name.contains("/") && !name.contains("\\"),
                "Ongeldige mapnaam voor updates of DLC.");
        String id = null;
        try (Cursor rows = cr.query(buildChildDocumentsUriUsingTree(tree, parent),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE},
                null, null, null)) {
            require(rows != null, "Map niet bereikbaar. Controleer je opslag of SD-kaart.");
            while (rows.moveToNext()) {
                String found = rows.getString(1);
                if (!name.equalsIgnoreCase(found))
                    continue;
                require(id == null && Document.MIME_TYPE_DIR.equals(rows.getString(2)),
                        "Er is al een bestand of tweede map met de naam ‘" + name + "’. Controleer je opslag.");
                id = rows.getString(0);
                require(Systems.childId(parent, found).equals(id), "Onverwachte map voor updates of DLC.");
            }
        }
        if (id == null) {
            Uri created = createDocument(cr, buildDocumentUriUsingTree(tree, parent), Document.MIME_TYPE_DIR, name);
            require(created != null && Systems.childId(parent, name).equals(getDocumentId(created)),
                    "Kon de map ‘" + name + "’ niet aanmaken. Controleer je opslag.");
            id = getDocumentId(created);
        }
        return id;
    }

    private static Uri checkedFolder(ContentResolver cr, String raw) throws Exception {
        require(raw != null && !raw.isEmpty(), "Kies eerst je ROM-hoofdmap of een eigen map voor updates en DLC.");
        Uri tree = Uri.parse(raw);
        Systems.granted(cr, tree);
        try (Cursor c = cr.query(Files.directory(tree), new String[]{Document.COLUMN_MIME_TYPE}, null, null, null)) {
            require(c != null && c.moveToFirst() && Document.MIME_TYPE_DIR.equals(c.getString(0)),
                    "Map niet bereikbaar. Controleer je opslag of SD-kaart.");
        }
        return tree;
    }

    static boolean rootReady(Context ctx, SharedPreferences sp) {
        try {
            checkedFolder(ctx.getContentResolver(), sp.getString("map." + Systems.ROOT, null));
            return true;
        } catch (Exception unavailable) {
            return false;
        }
    }

    static boolean ready(Context ctx, SharedPreferences sp, String system, boolean needUpd, boolean needDlc) {
        try {
            ContentResolver cr = ctx.getContentResolver();
            if (custom(sp, system)) {
                if (needUpd)
                    customDir(cr, sp, system, UPDATE);
                if (needDlc)
                    customDir(cr, sp, system, DLC);
            } else {
                checkedFolder(cr, sp.getString("map." + Systems.ROOT, null));
            }
            return true;
        } catch (Exception unavailable) {
            return false;
        }
    }

    private static Uri customDir(ContentResolver cr, SharedPreferences sp, String system, String kind) throws Exception {
        Uri chosen = checkedFolder(cr, sp.getString(prefMapKey(system, kind), null));
        validateCustomFolder(sp, system, chosen);
        return chosen;
    }

    /** Settings never create empty trees. Create both children together only when a job starts. */
    static synchronized Uri destination(Context ctx, SharedPreferences sp, DownloadQueue.Entry entry) throws Exception {
        String system = entry.system, kind = entry.addonKind;
        require(supported(system) && isAddonKind(kind), "Ongeldige update- of DLC-bestemming.");
        ContentResolver cr = ctx.getContentResolver();
        if (custom(sp, system))
            return customDir(cr, sp, system, kind);
        String game = gameFolder(gameTitle(entry));
        require(!game.isEmpty(), "Spelnaam ontbreekt. Kies het spel opnieuw.");
        Uri root = checkedFolder(cr, sp.getString("map." + Systems.ROOT, null));
        String extras = child(cr, root, Files.parentId(root), ROOT_ADDONS_DIR);
        String console = child(cr, root, extras, Systems.folder(system));
        String title = child(cr, root, console, game);
        String updates = child(cr, root, title, DIR_UPDATES);
        String dlc = child(cr, root, title, DIR_DLC);
        return buildDocumentUriUsingTree(root, UPDATE.equals(kind) ? updates : dlc);
    }

    private static FolderInfo detectFolders(Mappen mappen, SharedPreferences sp, String system) {
        ContentResolver cr = mappen.cr;
        Uri updUri = null, dlcUri = null;
        String updPath = "", dlcPath = "", layout = "";

        // 1. Explicit custom SAF picks
        String cUpd = sp.getString(prefMapKey(system, UPDATE), null);
        if (cUpd != null) {
            try {
                Uri u = Uri.parse(cUpd);
                Systems.granted(cr, u);
                updUri = u;
                updPath = Systems.location(Files.parentId(u));
                layout = LAYOUT_CUSTOM;
            } catch (Exception ignored) {
            }
        }
        String cDlc = sp.getString(prefMapKey(system, DLC), null);
        if (cDlc != null) {
            try {
                Uri u = Uri.parse(cDlc);
                Systems.granted(cr, u);
                dlcUri = u;
                dlcPath = Systems.location(Files.parentId(u));
                if (layout.isEmpty())
                    layout = LAYOUT_CUSTOM;
            } catch (Exception ignored) {
            }
        }
        if (updUri != null && dlcUri != null)
            return new FolderInfo(updUri, dlcUri, updPath, dlcPath, layout);

        String saved = savedLayout(sp, system);
        boolean checkBesideFirst = !LAYOUT_INSIDE.equals(saved);

        for (int pass = 0; pass < 2; pass++) {
            boolean besidePass = (pass == 0) == checkBesideFirst;
            if (besidePass) {
                String rootStr = sp.getString("map." + Systems.ROOT, null);
                if (rootStr == null)
                    continue;
                try {
                    Uri rootTree = Uri.parse(rootStr);
                    Systems.granted(cr, rootTree);
                    String rootId = Files.parentId(rootTree);
                    String sysDir = Systems.subfolder(sp, system);
                    Set<String> sysNames = new HashSet<>();
                    sysNames.add(sysDir.toLowerCase(Locale.ROOT));
                    Systems s = Systems.entries.get(system);
                    if (s != null)
                        for (String d : s.dirs)
                            sysNames.add(d.toLowerCase(Locale.ROOT));
                    sysNames.add(system.toLowerCase(Locale.ROOT));

                    // 2a. _addons/<sys>/Updates & DLC
                    String addonsId = findChildDirExact(mappen, rootTree, rootId, LEGACY_ROOT);
                    if (addonsId != null) {
                        String sysAddonsId = findChildDir(mappen, rootTree, addonsId, sysNames);
                        if (sysAddonsId != null) {
                            if (updUri == null) {
                                String uid = findChildDir(mappen, rootTree, sysAddonsId, UPDATE_DIR_NAMES);
                                if (uid == null)
                                    uid = findChildDir(mappen, rootTree, sysAddonsId, COMBINED_DIR_NAMES);
                                if (uid != null) {
                                    updUri = buildDocumentUriUsingTree(rootTree, uid);
                                    updPath = Systems.location(uid);
                                    if (layout.isEmpty()) layout = LAYOUT_BESIDE;
                                }
                            }
                            if (dlcUri == null) {
                                String did = findChildDir(mappen, rootTree, sysAddonsId, DLC_DIR_NAMES);
                                if (did == null)
                                    did = findChildDir(mappen, rootTree, sysAddonsId, COMBINED_DIR_NAMES);
                                if (did != null) {
                                    dlcUri = buildDocumentUriUsingTree(rootTree, did);
                                    dlcPath = Systems.location(did);
                                    if (layout.isEmpty()) layout = LAYOUT_BESIDE;
                                }
                            }
                        }
                    }
                    // 2b. Top-level Updates/<sys> or _updates/<sys>, DLC/<sys> or _dlc/<sys>, <sys>_updates, <sys>_dlc
                    if (updUri == null) {
                        Set<String> uRoots = new HashSet<>(Arrays.asList("updates", "update", "_updates", "_update"));
                        String uRoot = findChildDir(mappen, rootTree, rootId, uRoots);
                        String uid = uRoot != null ? findChildDir(mappen, rootTree, uRoot, sysNames) : null;
                        if (uid == null) {
                            Set<String> flatU = new HashSet<>();
                            for (String sn : sysNames) {
                                flatU.add(sn + "_updates");
                                flatU.add(sn + "-updates");
                                flatU.add(sn + "_update");
                                flatU.add(sn + " updates");
                            }
                            uid = findChildDir(mappen, rootTree, rootId, flatU);
                        }
                        if (uid != null) {
                            updUri = buildDocumentUriUsingTree(rootTree, uid);
                            updPath = Systems.location(uid);
                            if (layout.isEmpty()) layout = LAYOUT_BESIDE;
                        }
                    }
                    if (dlcUri == null) {
                        Set<String> dRoots = new HashSet<>(Arrays.asList("dlc", "dlcs", "_dlc", "_dlcs"));
                        String dRoot = findChildDir(mappen, rootTree, rootId, dRoots);
                        String did = dRoot != null ? findChildDir(mappen, rootTree, dRoot, sysNames) : null;
                        if (did == null) {
                            Set<String> flatD = new HashSet<>();
                            for (String sn : sysNames) {
                                flatD.add(sn + "_dlc");
                                flatD.add(sn + "-dlc");
                                flatD.add(sn + "_dlcs");
                                flatD.add(sn + " dlc");
                            }
                            did = findChildDir(mappen, rootTree, rootId, flatD);
                        }
                        if (did != null) {
                            dlcUri = buildDocumentUriUsingTree(rootTree, did);
                            dlcPath = Systems.location(did);
                            if (layout.isEmpty()) layout = LAYOUT_BESIDE;
                        }
                    }
                } catch (Exception ignored) {
                }
            } else {
                try {
                    Uri consoleUri = resolveConsoleDirReadOnly(mappen, sp, system);
                    if (consoleUri != null) {
                        String consoleId = Files.parentId(consoleUri);
                        if (updUri == null) {
                            String uid = findChildDir(mappen, consoleUri, consoleId, UPDATE_DIR_NAMES);
                            if (uid == null)
                                uid = findChildDir(mappen, consoleUri, consoleId, COMBINED_DIR_NAMES);
                            if (uid != null) {
                                updUri = buildDocumentUriUsingTree(consoleUri, uid);
                                updPath = Systems.location(uid);
                                if (layout.isEmpty()) layout = LAYOUT_INSIDE;
                            }
                        }
                        if (dlcUri == null) {
                            String did = findChildDir(mappen, consoleUri, consoleId, DLC_DIR_NAMES);
                            if (did == null)
                                did = findChildDir(mappen, consoleUri, consoleId, COMBINED_DIR_NAMES);
                            if (did != null) {
                                dlcUri = buildDocumentUriUsingTree(consoleUri, did);
                                dlcPath = Systems.location(did);
                                if (layout.isEmpty()) layout = LAYOUT_INSIDE;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            if (updUri != null && dlcUri != null)
                break;
        }
        return new FolderInfo(updUri, dlcUri, updPath, dlcPath, layout);
    }

    private static Uri resolveConsoleDirReadOnly(Mappen mappen, SharedPreferences sp, String system) {
        String map = sp.getString("map." + system, null);
        if (map != null) {
            try {
                Uri tree = Uri.parse(map);
                Systems.granted(mappen.cr, tree);
                return tree;
            } catch (Exception ignored) {
                return null;
            }
        }
        String rootStr = sp.getString("map." + Systems.ROOT, null);
        if (rootStr == null)
            return null;
        try {
            Uri rootTree = Uri.parse(rootStr);
            Systems.Folders folders = mappen.hoofdmap(rootTree, sp);
            String found = folders.known.get(system);
            if (found == null)
                return null;
            String rootId = Files.parentId(rootTree);
            return buildDocumentUriUsingTree(rootTree, Systems.childId(rootId, found));
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Validates a custom addon folder before granting SAF permissions: refuses volume root, ROM root, ancestors, or any console ROM folder. */
    static void validateCustomFolder(SharedPreferences sp, String system, Uri treeUri) throws Exception {
        require(sp != null && system != null && treeUri != null, "Ongeldige mapkeuze.");
        String chosenId = Files.parentId(treeUri);
        require(chosenId != null && !chosenId.isEmpty() && !chosenId.endsWith(":"),
                "Kies een aparte submap voor Updates & DLC, niet de hoofdmap van je opslag.");
        String chosenLow = chosenId.toLowerCase(Locale.ROOT);
        String rootStr = sp.getString("map." + Systems.ROOT, null);
        if (rootStr != null) {
            String rootId = Files.parentId(Uri.parse(rootStr));
            if (rootId != null && !rootId.isEmpty()) {
                String rootLow = rootId.toLowerCase(Locale.ROOT);
                require(!chosenLow.equals(rootLow),
                        "Kies een aparte map voor Updates & DLC, niet je ROM-hoofdmap.");
                require(!rootLow.startsWith(chosenLow + "/"),
                        "Kies een aparte map voor Updates & DLC, geen bovenliggende map van je ROM-hoofdmap.");
                for (String code : Systems.all) {
                    if (Systems.UNKNOWN.equals(code))
                        continue;
                    String sub = Systems.subfolder(sp, code);
                    if (!sub.isEmpty() && chosenLow.equals(Systems.childId(rootId, sub).toLowerCase(Locale.ROOT)))
                        throw new Problem("Kies een aparte map voor Updates & DLC, niet de spelmap " + sub + ".");
                    String defSub = Systems.folder(code);
                    if (!defSub.isEmpty() && !defSub.equalsIgnoreCase(sub)
                            && chosenLow.equals(Systems.childId(rootId, defSub).toLowerCase(Locale.ROOT)))
                        throw new Problem("Kies een aparte map voor Updates & DLC, niet de spelmap " + defSub + ".");
                }
            }
        }
        for (String code : Systems.all) {
            String sm = sp.getString("map." + code, null);
            if (sm != null) {
                String smId = Files.parentId(Uri.parse(sm));
                if (smId != null && chosenLow.equals(smId.toLowerCase(Locale.ROOT)))
                    throw new Problem("Kies een aparte map voor Updates & DLC, niet een spelmap.");
                require(smId == null || !smId.toLowerCase(Locale.ROOT).startsWith(chosenLow + "/"),
                        "Kies een aparte map voor Updates & DLC, geen bovenliggende map van een spelmap.");
            }
        }
    }

    /** Validates and persists a custom addon folder, refusing ROM root or any console base ROM folder. */
    static void saveCustomFolder(Context ctx, SharedPreferences sp, String system, Uri treeUri) throws Exception {
        validateCustomFolder(sp, system, treeUri);
        sp.edit()
                .putString(prefLayoutKey(system), LAYOUT_CUSTOM)
                .putString(prefMapKey(system, UPDATE), treeUri.toString())
                .putString(prefMapKey(system, DLC), treeUri.toString())
                .apply();
    }

    static void useGameFolders(SharedPreferences sp, String system) {
        sp.edit().putString(prefLayoutKey(system), LAYOUT_BESIDE)
                .remove(prefMapKey(system, UPDATE))
                .remove(prefMapKey(system, DLC))
                .apply();
    }

    // ---- Scanning & Safe Deletion of Local Update/DLC Files ----

    static ScanResult scanAll(Context ctx, SharedPreferences sp) {
        if (ctx == null || sp == null)
            return ScanResult.EMPTY;
        try (Mappen mappen = new Mappen(ctx)) {
            return scanAll(mappen, sp);
        }
    }
    static ScanResult scanAll(Mappen mappen, SharedPreferences sp) {
        Map<String, LocalFile> byDocId = new LinkedHashMap<>();
        Set<String> scannedDirIds = new HashSet<>();

        for (String system : SUPPORTED_SYSTEMS) {
            if (!Systems.hasFolder(system))
                continue;
            FolderInfo info = detectFolders(mappen, sp, system);
            boolean strictCustom = LAYOUT_CUSTOM.equals(info.sourceLayout);
            if (info.updateDir != null)
                scanAddonDir(mappen, info.updateDir, Files.parentId(info.updateDir), system,
                        strictCustom ? "" : UPDATE, info.updatePath, 0, scannedDirIds, byDocId);
            if (info.dlcDir != null)
                scanAddonDir(mappen, info.dlcDir, Files.parentId(info.dlcDir), system,
                        strictCustom ? "" : DLC, info.dlcPath, 0, scannedDirIds, byDocId);
            scanExtraLocationsForSystem(mappen, sp, system, scannedDirIds, byDocId);
        }
        if (byDocId.isEmpty())
            return ScanResult.EMPTY;
        List<LocalFile> list = new ArrayList<>(byDocId.values());
        list.sort((a, b) -> {
            int cmp = a.system.compareToIgnoreCase(b.system);
            if (cmp != 0) return cmp;
            int ka = UPDATE.equals(a.kind) ? 0 : 1;
            int kb = UPDATE.equals(b.kind) ? 0 : 1;
            if (ka != kb) return Integer.compare(ka, kb);
            return a.name.compareToIgnoreCase(b.name);
        });
        return new ScanResult(list);
    }

    private static void scanExtraLocationsForSystem(Mappen mappen, SharedPreferences sp, String system,
            Set<String> scannedDirIds, Map<String, LocalFile> out) {
        Uri consoleUri = resolveConsoleDirReadOnly(mappen, sp, system);
        if (consoleUri != null) {
            String consoleId = Files.parentId(consoleUri);
            String consoleLabel = Systems.location(consoleId);
            List<Mappen.Rij> rijen = mappen.lees(consoleUri, consoleId);
            int n = 0;
            for (Mappen.Rij r : rijen == null ? Collections.<Mappen.Rij>emptyList() : rijen) {
                if (++n > MAX_ADDON_FILES_PER_DIR)
                    break;
                String docId = r.id, name = r.naam;
                if (docId == null || name == null || name.isEmpty() || name.startsWith("."))
                    continue;
                if (r.map) {
                    String low = name.toLowerCase(Locale.ROOT);
                    if (UPDATE_DIR_NAMES.contains(low))
                        scanAddonDir(mappen, consoleUri, docId, system, UPDATE,
                                Systems.location(docId), 0, scannedDirIds, out);
                    else if (DLC_DIR_NAMES.contains(low))
                        scanAddonDir(mappen, consoleUri, docId, system, DLC,
                                Systems.location(docId), 0, scannedDirIds, out);
                    else if (COMBINED_DIR_NAMES.contains(low))
                        scanAddonDir(mappen, consoleUri, docId, system, "",
                                Systems.location(docId), 0, scannedDirIds, out);
                    continue;
                }
                if (r.maat <= 0L || !Systems.fits(system, name) || hasBaseTid(system, name))
                    continue;
                // next to the games, a name with both markers may be the game with everything in it
                if (switchTitleId(name).isEmpty() && ctrKind(system, name) == null
                        && UPDATE_PAT.matcher(name).find() && DLC_PAT.matcher(name).find())
                    continue;
                String kind = classify(system, name);
                if (isAddonKind(kind) && !out.containsKey(docId)) {
                    Uri docUri = buildDocumentUriUsingTree(consoleUri, docId);
                    out.put(docId, new LocalFile(system, kind, name, consoleLabel, r.maat, r.tijd,
                            consoleUri, docUri, docId, consoleId));
                }
            }
        }
        String rootStr = sp.getString("map." + Systems.ROOT, null);
        if (rootStr != null) {
            try {
                Uri rootTree = Uri.parse(rootStr);
                Systems.granted(mappen.cr, rootTree);
                String rootId = Files.parentId(rootTree);
                scanByGame(mappen, rootTree, rootId, system, scannedDirIds, out);
                String addonsId = findChildDirExact(mappen, rootTree, rootId, LEGACY_ROOT);
                if (addonsId != null) {
                    Set<String> sysNames = new HashSet<>();
                    sysNames.add(Systems.subfolder(sp, system).toLowerCase(Locale.ROOT));
                    Systems s = Systems.entries.get(system);
                    if (s != null)
                        for (String d : s.dirs)
                            sysNames.add(d.toLowerCase(Locale.ROOT));
                    String sysAddonsId = findChildDir(mappen, rootTree, addonsId, sysNames);
                    if (sysAddonsId != null) {
                        String uid = findChildDir(mappen, rootTree, sysAddonsId, UPDATE_DIR_NAMES);
                        if (uid != null)
                            scanAddonDir(mappen, rootTree, uid, system, UPDATE,
                                    Systems.location(uid), 0, scannedDirIds, out);
                        String did = findChildDir(mappen, rootTree, sysAddonsId, DLC_DIR_NAMES);
                        if (did != null)
                            scanAddonDir(mappen, rootTree, did, system, DLC,
                                    Systems.location(did), 0, scannedDirIds, out);
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    /** The new branch has exactly one game level. Do not descend into arbitrary download trees. */
    private static void scanByGame(Mappen mappen, Uri tree, String root, String system,
            Set<String> seen, Map<String, LocalFile> files) {
        String extras = findChildDirExact(mappen, tree, root, ROOT_ADDONS_DIR);
        if (extras == null)
            return;
        String console = findChildDirExact(mappen, tree, extras, Systems.folder(system));
        if (console == null)
            return;
        List<Mappen.Rij> games = mappen.lees(tree, console);
        if (games == null)
            return;
        for (Mappen.Rij game : games) {
            if (!game.map || game.naam == null || game.naam.isEmpty() || game.naam.startsWith(".")
                    || !Systems.childId(console, game.naam).equals(game.id))
                continue;
            List<Mappen.Rij> folders = mappen.lees(tree, game.id);
            if (folders == null)
                continue;
            for (Mappen.Rij dir : folders) {
                if (!dir.map || dir.naam == null || !Systems.childId(game.id, dir.naam).equals(dir.id))
                    continue;
                String kind = DIR_UPDATES.equalsIgnoreCase(dir.naam) ? UPDATE
                        : DIR_DLC.equalsIgnoreCase(dir.naam) ? DLC : BASE;
                if (isAddonKind(kind))
                    scanAddonDir(mappen, tree, dir.id, system, kind, Systems.location(dir.id), 1, seen, files);
            }
        }
    }

    private static void scanAddonDir(Mappen mappen, Uri tree, String dirDocId, String system,
            String defaultKind, String folderLabel, int depth, Set<String> scannedDirIds,
            Map<String, LocalFile> out) {
        if (dirDocId == null || depth > 1 || !scannedDirIds.add(dirDocId))
            return;
        List<Mappen.Rij> rijen = mappen.lees(tree, dirDocId);
        int count = 0;
        for (Mappen.Rij r : rijen == null ? Collections.<Mappen.Rij>emptyList() : rijen) {
            if (++count > MAX_ADDON_FILES_PER_DIR)
                break;
            String docId = r.id, name = r.naam;
            if (docId == null || name == null || name.isEmpty() || name.startsWith(".")
                    || name.equalsIgnoreCase("noload.txt") || name.toLowerCase(Locale.ROOT).endsWith(".part"))
                continue;
            if (r.map) {
                if (depth == 0) {
                    String low = name.toLowerCase(Locale.ROOT);
                    String subKind = UPDATE_DIR_NAMES.contains(low) ? UPDATE
                            : DLC_DIR_NAMES.contains(low) ? DLC : defaultKind;
                    scanAddonDir(mappen, tree, docId, system, subKind,
                            folderLabel + " › " + name, depth + 1, scannedDirIds, out);
                }
                continue;
            }
            if (r.maat <= 0L || !Systems.fits(system, name) || hasBaseTid(system, name))
                continue;
            String detected = classify(system, name);
            // the folder never turns a whole game or bundle into something to delete
            if (!isAddonKind(detected) && isWholeGameName(name))
                continue;
            // In shared/custom folders (defaultKind empty), NEVER coerce unclassified base ROMs into Update/DLC!
            if (!isAddonKind(detected) && !isAddonKind(defaultKind))
                continue;
            String kind = isAddonKind(detected) ? detected : defaultKind;
            if (!out.containsKey(docId)) {
                Uri docUri = buildDocumentUriUsingTree(tree, docId);
                out.put(docId, new LocalFile(system, kind, name, folderLabel, r.maat, r.tijd,
                        tree, docUri, docId, dirDocId));
            }
        }
    }

    /** Safely deletes ONE verified non-directory local Update or DLC file from SAF storage. */
    static boolean deleteLocalFile(Context ctx, LocalFile file) throws Exception {
        require(ctx != null && file != null && file.canDelete(),
                "Dit update- of DLC-bestand kan niet veilig worden verwijderd.");
        Files.directory(file.treeUri);
        String treeRootId = Files.parentId(file.treeUri);
        require(file.docId.startsWith(Systems.childId(treeRootId, ""))
                        && !file.docId.equals(file.parentFolderId)
                        && file.docUri.equals(buildDocumentUriUsingTree(file.treeUri, file.docId)),
                "Een map mag niet als update-bestand worden verwijderd.");
        String expectedPrefix = file.parentFolderId.endsWith(":") || file.parentFolderId.endsWith("/")
                ? file.parentFolderId : file.parentFolderId + "/";
        require(file.docId.startsWith(expectedPrefix)
                        && file.docId.indexOf('/', expectedPrefix.length()) < 0,
                "Onveilig bestandspad geweigerd.");
        ContentResolver cr = ctx.getContentResolver();
        try (Cursor meta = cr.query(file.docUri,
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE}, null, null, null)) {
            if (meta != null && meta.moveToFirst()) {
                require(!Document.MIME_TYPE_DIR.equals(meta.getString(1)),
                        "Een map mag niet als update-bestand worden verwijderd.");
            }
        } catch (IllegalArgumentException gone) {
            return true;
        }
        boolean deleted = false;
        try {
            deleted = deleteDocument(cr, file.docUri);
        } catch (java.io.FileNotFoundException gone) {
            deleted = true;
        }
        if (!deleted) {
            try (Cursor check = cr.query(file.docUri, new String[] {Document.COLUMN_DOCUMENT_ID}, null, null, null)) {
                if (check == null || !check.moveToFirst())
                    deleted = true;
            } catch (IllegalArgumentException gone) {
                deleted = true;
            }
        }
        require(deleted, "Verwijderen mislukt. Controleer of je opslag of SD-kaart beschrijfbaar is.");
        return true;
    }
}
