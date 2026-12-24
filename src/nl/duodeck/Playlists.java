package nl.duodeck;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Net.*;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/**
 * Automatic multi-disc .m3u playlist generator for disc-based consoles (PS1, PS2, Dreamcast,
 * Saturn, GameCube, PSP, Mega-CD, PC Engine CD, 3DO, Neo Geo CD, PS3).
 * Strictly groups discs by exact normalized stem + region/edition (never mixes USA & Europe),
 * orders them numerically (Disc 1, Disc 2, ...), and writes clean UTF-8 .m3u files via SAF
 * so launchers like Cocoon, ES-DE, and RetroArch display multi-disc games as a single entry.
 */
final class Playlists {
    private static final Pattern DISC_TAG = Pattern.compile(
            "(?i)\\s*[(\\[](?:disc|disk|cd|side)\\s*([0-9]{1,2}|[a-d])(?:\\s*of\\s*[0-9]{1,2})?[)\\]]");

    static final Set<String> SUPPORTED_SYSTEMS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "PS1", "PS2", "DC", "Saturn", "GC", "PSP", "MegaCD", "PCECD", "3DO", "NeoCD", "PCFX", "CDi", "CD32", "PS3")));

    private static final List<String> DISC_EXT_PRIORITY = Collections.unmodifiableList(Arrays.asList(
            "chd", "cue", "gdi", "rvz", "pbp", "cso", "gcz", "cdi", "iso", "img"));

    private static final Set<String> DISC_IMAGE_EXTS = Collections.unmodifiableSet(new HashSet<>(DISC_EXT_PRIORITY));

    static int extPriority(String fileName) {
        int idx = DISC_EXT_PRIORITY.indexOf(Systems.ext(fileName));
        return idx >= 0 ? idx : 99;
    }

    /** Normalized grouping key shared with OwnedRoms so loose discs always collapse under their .m3u cleanly. */
    static String m3uKey(String fileName) {
        if (fileName == null || fileName.isEmpty())
            return "";
        String stem = OwnedRoms.stripExt(fileName);
        String stripped = DISC_TAG.matcher(stem).replaceAll(" ").replaceAll("\\s+", " ").trim();
        stripped = stripped.replaceAll("[\\s-]+$", "").trim();
        return stripped.toLowerCase(Locale.ROOT);
    }

    static boolean isSafePlaylistName(String name) {
        if (name == null || name.isEmpty() || name.length() > 150)
            return false;
        if (name.startsWith(".") || name.contains(".."))
            return false;
        if (!name.toLowerCase(Locale.ROOT).endsWith(".m3u"))
            return false;
        return !name.matches("(?s).*[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}].*");
    }

    static final class DiscRef {
        final String fileName;
        final int discNum;

        DiscRef(String fileName, int discNum) {
            this.fileName = fileName;
            this.discNum = discNum;
        }
    }

    static final class MultiDiscSet {
        final String system;
        final String baseName; // Exact display name without (Disc N), e.g. "Final Fantasy VII (USA)"
        final String playlistName; // e.g. "Final Fantasy VII (USA).m3u"
        final Uri treeUri;
        final String consoleFolderId;
        final List<DiscRef> discs;
        final boolean hasPlaylist;

        MultiDiscSet(String system, String baseName, Uri treeUri, String consoleFolderId,
                List<DiscRef> discs, boolean hasPlaylist) {
            this.system = system;
            this.baseName = baseName;
            this.playlistName = baseName + ".m3u";
            this.treeUri = treeUri;
            this.consoleFolderId = consoleFolderId;
            this.discs = Collections.unmodifiableList(discs);
            this.hasPlaylist = hasPlaylist;
        }
    }

    /** Extracts disc number (1..99) from filename, or -1 if not a multi-disc file. */
    static int discNumber(String fileName) {
        if (fileName == null || fileName.isEmpty())
            return -1;
        String stem = OwnedRoms.stripExt(fileName);
        Matcher m = DISC_TAG.matcher(stem);
        if (!m.find())
            return -1;
        String tok = m.group(1);
        if (tok == null || tok.isEmpty())
            return -1;
        if (tok.length() == 1 && Character.isLetter(tok.charAt(0)))
            return Character.toUpperCase(tok.charAt(0)) - 'A' + 1;
        try {
            int n = Integer.parseInt(tok);
            return n >= 1 && n <= 20 ? n : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /** Returns the clean base filename (preserving region/rev tags!) with only `(Disc N)` removed. */
    static String baseWithoutDisc(String fileName) {
        if (fileName == null || fileName.isEmpty())
            return "";
        String stem = OwnedRoms.stripExt(fileName);
        if (!DISC_TAG.matcher(stem).find())
            return "";
        String stripped = DISC_TAG.matcher(stem).replaceAll(" ").replaceAll("\\s+", " ").trim();
        // Clean dangling separators and reject unsafe dotfiles / illegal characters
        stripped = stripped.replaceAll("[\\s-]+$", "").trim();
        if (stripped.isEmpty() || stripped.startsWith(".") || stripped.contains("..")
                || stripped.length() > 146
                || stripped.matches("(?s).*[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}].*"))
            return "";
        return stripped;
    }

    /** Builds the UTF-8 .m3u file contents for an ordered list of discs. */
    static String formatM3u(List<DiscRef> discs) {
        List<DiscRef> sorted = new ArrayList<>(discs);
        sorted.sort(Comparator.comparingInt((DiscRef d) -> d.discNum)
                .thenComparing(d -> d.fileName, String.CASE_INSENSITIVE_ORDER));
        StringBuilder sb = new StringBuilder();
        for (DiscRef d : sorted) {
            if (!d.fileName.contains("/") && !d.fileName.contains("\\")
                    && !d.fileName.contains("\n") && !d.fileName.contains("\r")) {
                sb.append(d.fileName).append('\n');
            }
        }
        return sb.toString();
    }

    /**
     * Automatically creates or updates a `.m3u` playlist in `tree` after saving `savedName`
     * when at least 2 sibling discs of the exact same game + region exist in that console directory.
     * Returns the playlist filename if created/updated, or null if not applicable.
     */
    static String autoCreateIfMultiDisc(Context ctx, Uri tree, String system, String savedName) {
        if (ctx == null || tree == null || !SUPPORTED_SYSTEMS.contains(system))
            return null;
        if (savedName == null || savedName.matches("(?s).*[\\\\/\\p{Cntrl}\\p{Cf}].*"))
            return null;
        String ext = Systems.ext(savedName);
        if (!DISC_IMAGE_EXTS.contains(ext) || "m3u".equals(ext))
            return null;
        int discNum = discNumber(savedName);
        if (discNum < 1)
            return null;
        String baseName = baseWithoutDisc(savedName);
        if (baseName.isEmpty() || !isSafePlaylistName(baseName + ".m3u"))
            return null;
        String targetKey = baseName.toLowerCase(Locale.ROOT);
        ContentResolver cr = ctx.getContentResolver();
        String parentId = Files.parentId(tree);
        Map<Integer, DiscRef> bestByDisc = new TreeMap<>();
        Uri existingM3u = null;
        try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(tree, parentId),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE},
                null, null, null)) {
            if (cur == null)
                return null;
            while (cur.moveToNext()) {
                String docId = cur.getString(0);
                String name = cur.getString(1);
                String mime = cur.getString(2);
                if (docId == null || name == null || Document.MIME_TYPE_DIR.equals(mime))
                    continue;
                String e = Systems.ext(name);
                if ("m3u".equals(e) && OwnedRoms.stripExt(name).trim().equalsIgnoreCase(baseName)) {
                    existingM3u = buildDocumentUriUsingTree(tree, docId);
                    continue;
                }
                if (!DISC_IMAGE_EXTS.contains(e))
                    continue;
                int dn = discNumber(name);
                if (dn < 1)
                    continue;
                String bn = baseWithoutDisc(name);
                if (!bn.toLowerCase(Locale.ROOT).equals(targetKey))
                    continue;
                DiscRef prev = bestByDisc.get(dn);
                if (prev == null || extPriority(name) < extPriority(prev.fileName))
                    bestByDisc.put(dn, new DiscRef(name, dn));
            }
        } catch (Exception ignored) {
            return null;
        }
        if (bestByDisc.size() < 2)
            return null;
        try {
            return writePlaylist(cr, tree, parentId, baseName + ".m3u", existingM3u,
                    new ArrayList<>(bestByDisc.values()));
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Finds loose multi-disc sets in a scanned OwnedRoms list that don't yet have a .m3u playlist. */
    static List<MultiDiscSet> findMissingSets(List<OwnedRoms.Entry> owned) {
        if (owned == null || owned.isEmpty())
            return Collections.emptyList();
        Set<String> existingM3u = new HashSet<>();
        Map<String, List<OwnedRoms.Entry>> grouped = new LinkedHashMap<>();
        for (OwnedRoms.Entry e : owned) {
            if (!SUPPORTED_SYSTEMS.contains(e.system) || !e.canDelete())
                continue;
            String ext = Systems.ext(e.name);
            if ("m3u".equals(ext)) {
                existingM3u.add(e.system + "|" + e.consoleFolderId + "|"
                        + OwnedRoms.stripExt(e.name).trim().toLowerCase(Locale.ROOT));
                continue;
            }
            if (!DISC_IMAGE_EXTS.contains(ext))
                continue;
            int dn = discNumber(e.name);
            if (dn < 1)
                continue;
            String base = baseWithoutDisc(e.name);
            if (base.isEmpty())
                continue;
            String gKey = e.system + "|" + e.consoleFolderId + "|" + base.toLowerCase(Locale.ROOT);
            grouped.computeIfAbsent(gKey, k -> new ArrayList<>()).add(e);
        }
        List<MultiDiscSet> out = new ArrayList<>();
        for (Map.Entry<String, List<OwnedRoms.Entry>> kv : grouped.entrySet()) {
            if (existingM3u.contains(kv.getKey()))
                continue;
            List<OwnedRoms.Entry> list = kv.getValue();
            if (list.size() < 2)
                continue;
            OwnedRoms.Entry first = list.get(0);
            String base = baseWithoutDisc(first.name);
            if (!isSafePlaylistName(base + ".m3u"))
                continue;
            Map<Integer, DiscRef> bestByDisc = new TreeMap<>();
            for (OwnedRoms.Entry e : list) {
                int dn = discNumber(e.name);
                if (dn >= 1) {
                    DiscRef prev = bestByDisc.get(dn);
                    if (prev == null || extPriority(e.name) < extPriority(prev.fileName))
                        bestByDisc.put(dn, new DiscRef(e.name, dn));
                }
            }
            if (bestByDisc.size() >= 2) {
                out.add(new MultiDiscSet(first.system, base, first.treeUri, first.consoleFolderId,
                        new ArrayList<>(bestByDisc.values()), false));
            }
        }
        return out;
    }

    /** Creates a `.m3u` playlist file for a discovered MultiDiscSet in its SAF console folder. */
    static String createSet(Context ctx, MultiDiscSet set) throws Exception {
        require(ctx != null && set != null && set.treeUri != null && set.consoleFolderId != null
                && !set.consoleFolderId.isEmpty() && set.discs.size() >= 2
                && isSafePlaylistName(set.playlistName),
                "Geen geldige multi-disc set.");
        ContentResolver cr = ctx.getContentResolver();
        Uri existing = null;
        try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(set.treeUri, set.consoleFolderId),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE},
                null, null, null)) {
            if (cur != null) {
                while (cur.moveToNext()) {
                    String docId = cur.getString(0);
                    String name = cur.getString(1);
                    String mime = cur.getString(2);
                    if (docId != null && !Document.MIME_TYPE_DIR.equals(mime)
                            && set.playlistName.equalsIgnoreCase(name)) {
                        existing = buildDocumentUriUsingTree(set.treeUri, docId);
                        break;
                    }
                }
            }
        }
        return writePlaylist(cr, set.treeUri, set.consoleFolderId, set.playlistName, existing, set.discs);
    }

    private static String writePlaylist(ContentResolver cr, Uri tree, String folderId,
            String playlistName, Uri existingM3u, List<DiscRef> discs) throws Exception {
        require(isSafePlaylistName(playlistName), "Ongeldige playlistnaam.");
        Files.directory(tree);
        String rootId = getTreeDocumentId(tree);
        require(folderId != null && !folderId.contains("/../") && !folderId.endsWith("/..")
                && (folderId.equals(rootId) || folderId.startsWith(rootId + "/")
                        || (rootId.endsWith(":") && folderId.startsWith(rootId))),
                "Map valt buiten de gekozen ROM-map.");
        String content = formatM3u(discs);
        require(!content.isEmpty(), "Lege playlist.");
        Uri target = existingM3u;
        if (target == null) {
            Uri parentUri = buildDocumentUriUsingTree(tree, folderId);
            target = createDocument(cr, parentUri, "audio/x-mpegurl", playlistName);
            require(target != null, "Kon .m3u bestand niet aanmaken.");
        }
        try (OutputStream out = cr.openOutputStream(target, "wt")) {
            require(out != null, "Geen schrijftoegang tot ROM-map.");
            out.write(content.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
        return playlistName;
    }
}
