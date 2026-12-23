package nl.duodeck;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Catalog.Game;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import java.util.*;
import java.util.regex.*;

/**
 * Scans the user's configured SAF ROM folders (ES-DE root subfolders + per-system overrides)
 * to automatically recognize games already present on device/SD storage—even if copied externally—
 * so DuoShop highlights owned titles across the store and prevents accidental double downloads.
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

        Entry(String system, String name, String folder, long size) {
            this.system = system;
            this.name = name;
            this.folder = folder;
            this.size = size;
        }

        String fileLine() {
            return name + Main.size(size);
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

    static Map<String, Entry> scan(Context ctx, SharedPreferences prefs) {
        if (ctx == null || prefs == null)
            return Collections.emptyMap();
        ContentResolver cr = ctx.getContentResolver();
        Map<String, Entry> found = new HashMap<>();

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
                    scanFolder(cr, rootTree, dirId, code, Systems.location(dirId), found, true);
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Scan explicit per-system override folders (take priority for display path)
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
                scanFolder(cr, tree, treeId, code, Systems.location(treeId), found, true);
            } catch (Exception ignored) {
            }
        }
        return found.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(found);
    }

    private static void scanFolder(ContentResolver cr, Uri tree, String parentDocId,
            String system, String folderLabel, Map<String, Entry> out, boolean descendDirs) {
        try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(tree, parentDocId),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE},
                null, null, null)) {
            if (cur == null)
                return;
            int count = 0;
            while (cur.moveToNext() && ++count <= MAX_FILES_PER_SYSTEM) {
                String docId = cur.getString(0);
                String name = cur.getString(1);
                String mime = cur.getString(2);
                long size = cur.isNull(3) ? 0L : cur.getLong(3);
                if (name == null || name.isEmpty() || name.startsWith("."))
                    continue;
                if (Document.MIME_TYPE_DIR.equals(mime)) {
                    if (descendDirs && docId != null)
                        scanGameSubdir(cr, tree, docId, name, system, folderLabel, out);
                    continue;
                }
                if (!isRomFile(system, name))
                    continue;
                String k = key(system, name);
                if (!k.isEmpty())
                    out.put(k, new Entry(system, name, folderLabel, size));
            }
        } catch (Exception ignored) {
        }
    }

    /** Handles multi-file disc folders (e.g. PS1/DC CUE+BIN or multi-disc game folders). */
    private static void scanGameSubdir(ContentResolver cr, Uri tree, String subDocId, String dirName,
            String system, String folderLabel, Map<String, Entry> out) {
        try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(tree, subDocId),
                new String[] {Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE},
                null, null, null)) {
            if (cur == null)
                return;
            int seen = 0;
            Entry firstRom = null;
            while (cur.moveToNext() && ++seen <= MAX_SUBDIR_FILES) {
                String name = cur.getString(0);
                String mime = cur.getString(1);
                long size = cur.isNull(2) ? 0L : cur.getLong(2);
                if (Document.MIME_TYPE_DIR.equals(mime) || !isRomFile(system, name))
                    continue;
                Entry e = new Entry(system, name, folderLabel + " › " + dirName, size);
                if (firstRom == null)
                    firstRom = e;
                String k = key(system, name);
                if (!k.isEmpty())
                    out.putIfAbsent(k, e);
            }
            if (firstRom != null) {
                String dk = key(system, dirName);
                if (!dk.isEmpty())
                    out.putIfAbsent(dk, firstRom);
            }
        } catch (Exception ignored) {
        }
    }
}
