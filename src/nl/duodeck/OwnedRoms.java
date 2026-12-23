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
 * to automatically recognize games already present on device/SD storage—even if copied externally—
 * powers the in-app Bibliotheek (Library) overview, and safely deletes individual ROM files
 * or single-game disc folders directly from storage (so frontends like Cocoon / ES-DE update automatically).
 */
final class OwnedRoms {
    private static final Pattern TRAILING_ARTICLE = Pattern.compile("(?i),\\s+(?:the|a|an)(?=\\s*[:\\-–—]|$)");
    private static final Pattern LEADING_ARTICLE = Pattern.compile("(?i)^(?:the|a|an)\\s+");
    private static final Pattern EXTRA_EXT = Pattern.compile(
            "(?i)\\.(?:zip|7z|chd|rvz|wua|wbfs|wad|cso|pbp|nsp|xci|cia|3ds|cci|nds|dsi|gba|gbc|gb|sfc|smc|nes|fds|z64|n64|v64|iso|bin|cue|gdi|md|gen|smd|sms|gg|pce|a26|a52|a78|lnx|ngp|ngc|ws|wsc|col|int|vec|rom|dol|elf|gcm|vpk|pkg|xex|xiso)$");
    private static final int MAX_FILES_PER_SYSTEM = 4000;
    private static final int MAX_SUBDIR_FILES = 16;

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

        Entry(String system, String name, String folder, long size) {
            this(system, name, folder, size, null, null, "", "", false, 0L);
        }

        Entry(String system, String name, String folder, long size,
                Uri treeUri, Uri docUri, String docId, String consoleFolderId,
                boolean isFolder, long lastModified) {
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
        }

        String fileLine() {
            return name + Main.size(size);
        }

        String displayTitle() {
            String stem = stripExt(name).replace('_', ' ').trim();
            String cleaned = Guide.title(stem);
            return cleaned.isEmpty() ? stem : cleaned;
        }

        boolean canDelete() {
            return treeUri != null && docUri != null && !docId.isEmpty()
                    && !docId.equals(consoleFolderId)
                    && !name.isEmpty() && !name.startsWith(".")
                    && (isFolder || isRomFile(system, name));
        }
    }

    static String stripExt(String raw) {
        if (raw == null)
            return "";
        String s = raw.trim();
        if (Files.supported(s))
            return s.substring(0, s.lastIndexOf('.'));
        return EXTRA_EXT.matcher(s).replaceFirst("");
    }

    static boolean isRomFile(String system, String name) {
        if (name == null || name.isEmpty() || name.startsWith(".")
                || name.toLowerCase(Locale.ROOT).endsWith(".part"))
            return false;
        if (Systems.fits(system, name))
            return true;
        return EXTRA_EXT.matcher(name).find();
    }

    /**
     * Normalizes a title or ROM filename into a strict comparison key.
     * Strips extensions, region/rev/disc tags, accents, punctuation, and English articles ("The", "A", "An")
     * while preserving digits and Roman numerals so sequels (e.g. II vs III, 1 vs 2) never collide.
     */
    static String titleKey(String raw) {
        if (raw == null || raw.isEmpty())
            return "";
        String stem = stripExt(raw).replace('_', ' ').trim();
        String base = Guide.title(stem);
        if (base.isEmpty())
            base = stem;
        base = TRAILING_ARTICLE.matcher(base).replaceAll("");
        base = LEADING_ARTICLE.matcher(base).replaceFirst("");
        String norm = Store.normalize(base);
        return norm.length() >= 2 ? norm : "";
    }

    static String key(String system, String titleOrFile) {
        if (system == null || system.isEmpty() || Systems.UNKNOWN.equals(system))
            return "";
        String tk = titleKey(titleOrFile);
        return tk.isEmpty() ? "" : system + "|" + tk;
    }

    static Entry match(Map<String, Entry> index, Game g) {
        if (index == null || index.isEmpty() || g == null
                || g.system == null || Systems.UNKNOWN.equals(g.system))
            return null;
        String k = key(g.system, g.title);
        if (!k.isEmpty()) {
            Entry e = index.get(k);
            if (e != null)
                return e;
        }
        if (g.file != null && !g.file.isEmpty()) {
            String fk = key(g.system, g.file);
            if (!fk.isEmpty()) {
                Entry e = index.get(fk);
                if (e != null)
                    return e;
            }
        }
        if (g.edition != null && !g.edition.isEmpty()) {
            String ek = key(g.system, g.edition);
            if (!ek.isEmpty())
                return index.get(ek);
        }
        return null;
    }

    /** Fast normalized lookup index used by the Store to highlight already-owned ROMs. */
    static Map<String, Entry> scan(Context ctx, SharedPreferences prefs) {
        List<Entry> all = scanAll(ctx, prefs);
        if (all.isEmpty())
            return Collections.emptyMap();
        Map<String, Entry> found = new HashMap<>(all.size() * 2);
        for (Entry e : all) {
            String k = key(e.system, e.name);
            if (!k.isEmpty())
                found.put(k, e);
        }
        return Collections.unmodifiableMap(found);
    }

    /**
     * Full list of every individual ROM file / single-game disc subfolder on device/SD storage,
     * with exact SAF document URIs for safe deletion from Bibliotheek.
     */
    static List<Entry> scanAll(Context ctx, SharedPreferences prefs) {
        if (ctx == null || prefs == null)
            return Collections.emptyList();
        ContentResolver cr = ctx.getContentResolver();
        Map<String, Entry> byDocId = new LinkedHashMap<>();

        // 1. Scan known system subfolders under the configured ES-DE ROM root
        String rootStr = prefs.getString("map." + Systems.ROOT, null);
        if (rootStr != null) {
            try {
                Uri rootTree = Uri.parse(rootStr);
                Systems.Folders folders = Systems.scan(cr, rootTree);
                String rootId = getTreeDocumentId(rootTree);
                for (Map.Entry<String, String> sys : folders.known.entrySet()) {
                    String code = sys.getKey();
                    String dirName = sys.getValue();
                    String dirId = Systems.childId(rootId, dirName);
                    scanFolder(cr, rootTree, dirId, code, Systems.location(dirId), byDocId, true);
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Scan explicit per-system override folders (take priority on identical document IDs)
        for (String code : Systems.all) {
            if (Systems.UNKNOWN.equals(code))
                continue;
            String mapStr = prefs.getString("map." + code, null);
            if (mapStr == null)
                continue;
            try {
                Uri tree = Uri.parse(mapStr);
                Systems.granted(cr, tree);
                String treeId = getTreeDocumentId(tree);
                scanFolder(cr, tree, treeId, code, Systems.location(treeId), byDocId, true);
            } catch (Exception ignored) {
            }
        }

        List<Entry> result = new ArrayList<>(byDocId.values());
        result.sort(Comparator
                .comparingInt((Entry e) -> {
                    int idx = Main.CONSOLE_ORDER.indexOf(e.system);
                    return idx >= 0 ? idx : 100;
                })
                .thenComparing(e -> Systems.label(e.system), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Entry::displayTitle, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    /**
     * Safely deletes a single ROM file or single-game disc subfolder from the user's SAF storage.
     * Strictly refuses ever deleting a root folder, a console directory, hidden files, or non-ROM paths.
     * Also clears matching DuoShop local receipts so the Store immediately reflects deletion.
     */
    static boolean deleteEntry(Context ctx, Entry e) throws Exception {
        require(ctx != null && e != null && e.canDelete(), "Dit spel kan niet veilig worden verwijderd.");
        Files.directory(e.treeUri);
        String treeRootId = getTreeDocumentId(e.treeUri);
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
        clearReceiptsFor(ctx, e);
        return true;
    }

    private static void clearReceiptsFor(Context ctx, Entry e) {
        try {
            SharedPreferences sp = Transfer.prefs(ctx);
            SharedPreferences.Editor ed = sp.edit();
            boolean changed = false;
            String targetUri = e.docUri != null ? e.docUri.toString() : "";
            String targetKey = key(e.system, e.name);
            for (Map.Entry<String, ?> pref : sp.getAll().entrySet()) {
                String k = pref.getKey();
                if (!k.startsWith("local:") || !(pref.getValue() instanceof String))
                    continue;
                String raw = (String) pref.getValue();
                boolean match = (!targetUri.isEmpty() && raw.contains(targetUri));
                if (!match) {
                    try {
                        JSONArray arr = new JSONArray(raw);
                        JSONArray first = arr.optJSONArray(0) != null ? arr.getJSONArray(0) : arr;
                        String file = first.optString(2, "");
                        if (file.equalsIgnoreCase(e.name)
                                || (!targetKey.isEmpty() && targetKey.equals(key(e.system, file))))
                            match = true;
                    } catch (Exception ignored) {
                    }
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

    private static void scanFolder(ContentResolver cr, Uri tree, String parentDocId,
            String system, String folderLabel, Map<String, Entry> out, boolean descendDirs) {
        try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(tree, parentDocId),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED},
                null, null, null)) {
            if (cur == null)
                return;
            int count = 0;
            while (cur.moveToNext() && ++count <= MAX_FILES_PER_SYSTEM) {
                String docId = cur.getString(0);
                String name = cur.getString(1);
                String mime = cur.getString(2);
                long size = cur.isNull(3) ? 0L : cur.getLong(3);
                long mod = cur.isNull(4) ? 0L : cur.getLong(4);
                if (docId == null || name == null || name.isEmpty() || name.startsWith("."))
                    continue;
                if (Document.MIME_TYPE_DIR.equals(mime)) {
                    if (descendDirs)
                        scanGameSubdir(cr, tree, parentDocId, docId, name, system, folderLabel, mod, out);
                    continue;
                }
                if (!isRomFile(system, name))
                    continue;
                Uri docUri = buildDocumentUriUsingTree(tree, docId);
                out.put(docId, new Entry(system, name, folderLabel, size,
                        tree, docUri, docId, parentDocId, false, mod));
            }
        } catch (Exception ignored) {
        }
    }

    /** Handles multi-file disc folders (e.g. PS1/DC CUE+BIN or multi-disc game folders). */
    private static void scanGameSubdir(ContentResolver cr, Uri tree, String consoleFolderId,
            String subDocId, String dirName, String system, String folderLabel, long dirMod,
            Map<String, Entry> out) {
        try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(tree, subDocId),
                new String[] {Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE},
                null, null, null)) {
            if (cur == null)
                return;
            int seen = 0;
            long totalSize = 0L;
            boolean hasRom = false;
            while (cur.moveToNext() && ++seen <= MAX_SUBDIR_FILES) {
                String name = cur.getString(0);
                String mime = cur.getString(1);
                long size = cur.isNull(2) ? 0L : cur.getLong(2);
                if (Document.MIME_TYPE_DIR.equals(mime))
                    continue;
                totalSize += Math.max(0L, size);
                if (isRomFile(system, name))
                    hasRom = true;
            }
            if (hasRom) {
                Uri subUri = buildDocumentUriUsingTree(tree, subDocId);
                out.put(subDocId, new Entry(system, dirName, folderLabel + " › " + dirName, totalSize,
                        tree, subUri, subDocId, consoleFolderId, true, dirMod));
            }
        } catch (Exception ignored) {
        }
    }
}
