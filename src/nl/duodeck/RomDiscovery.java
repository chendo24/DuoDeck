package nl.duodeck;

import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.SystemClock;
import java.util.*;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Systems.*;

/** A one-time local setup scan. Folder selection never walks an entire drive.
 * The routine has no network access and opens neither ROMs nor archives. */
final class RomDiscovery {
    static final int MAX_FOLDERS = 32, MAX_ENTRIES = 256;
    private static final Set<String> WRAPPERS = new HashSet<>(Arrays.asList(
            "emulation", "emulators", "esde", "retroarch", "emudeck", "retrogames", "games", "retro"));
    private static final Set<String> DISTINCT = new HashSet<>(Arrays.asList((
            "gb dmg sgb gbc cgb gba agb nes unf unif z64 n64 v64 nds dsi 3ds 3dsx cia cci cxi gcm wbfs "
            + "wua wud wux rpx nsp xci nsz xcz vboy fds vpk xiso xex gen smd sms gg 32x gdi "
            + "a26 a52 a78 j64 jag lnx lyx ngp ngc ngpc mx1 mx2 wsc gxb tzx ch8 ndd arduboy sgx").split(" ")));
    private static final Set<String> NEUTRAL = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "webp", "gif", "txt", "nfo", "xml", "json", "sav", "srm", "rtc", "state"));

    final List<RomRoot> roots = new ArrayList<>();
    final Map<String,String> hints = new LinkedHashMap<>();
    final Set<String> candidates = new LinkedHashSet<>();
    boolean single, rescan;
    private final ContentResolver cr;
    private final SharedPreferences prefs;

    private RomDiscovery(ContentResolver cr, SharedPreferences prefs) {
        this.cr = cr;
        this.prefs = prefs;
    }

    static String leaf(Uri tree) {
        String id = Files.parentId(tree);
        return id.substring(Math.max(id.lastIndexOf(':'), id.lastIndexOf('/')) + 1);
    }
    static boolean recognized(RomRoot plan) {
        return !plan.folders.known.isEmpty() || !plan.folders.conflicts.isEmpty();
    }
    private static Uri child(RomRoot parent, String name) throws Exception {
        String k = name.toLowerCase(Locale.ROOT);
        if (!FolderMatch.safeName(name) || !name.equals(parent.folders.direct.get(k))
                || parent.folders.ambiguous.contains(k)) return null;
        return Files.directory(buildDocumentUriUsingTree(parent.tree, childId(Files.parentId(parent.tree), name)));
    }
    private void add(RomRoot r) {
        for (RomRoot prev : roots)
            if (Files.parentId(prev.tree).equals(Files.parentId(r.tree))) return;
        roots.add(r);
    }
    private void below(RomRoot parent, boolean wrappers) throws Exception {
        // Only known layouts: ROMs, Games, Emulation/roms, ES-DE/ROMs etc.
        List<String> dirs = new ArrayList<>(parent.folders.direct.values());
        dirs.sort(String.CASE_INSENSITIVE_ORDER);
        int examined = 0;
        for (String name : dirs) {
            String id = name.toLowerCase(Locale.ROOT).replaceAll("[ _.-]", "");
            boolean rootName = id.equals("roms");
            if (!rootName && !(wrappers && WRAPPERS.contains(id))) continue;
            if (++examined > 12) throw new Net.Problem(SELECT_AGAIN);
            Uri location = child(parent, name);
            if (location == null) continue;
            RomRoot possible = RomRoot.inspect(cr, prefs, location, false);
            if (recognized(possible)) add(possible);
            else if (rootName && !possible.folders.unassigned.isEmpty()) add(possible);
            if (!rootName) below(possible, false);
        }
    }

    static RomDiscovery rescan(ContentResolver cr, SharedPreferences prefs, RomRoot root, boolean checkNames) throws Exception {
        RomDiscovery r = new RomDiscovery(cr, prefs);
        r.rescan = true;
        r.add(root);
        if (checkNames) r.discover(root);
        return r;
    }

    static final String SELECT_AGAIN = "Kies de map met je consoles.";
    static RomDiscovery find(ContentResolver cr, SharedPreferences prefs, Uri picked, boolean create)
            throws Exception {
        RomDiscovery result = new RomDiscovery(cr, prefs);
        RomRoot base = RomRoot.inspect(cr, prefs, picked, false);
        String dir = leaf(picked);
        boolean console = !FolderMatch.recognized(dir).isEmpty();
        if (console && !recognized(base) && !base.folders.direct.containsKey("roms")) {
            // Access to one system does not allow access to its parent.
            result.single = true;
            result.add(base);
            return result;
        }
        if (create) {
            // The explicit creation command only writes inside ROMs. If the
            // selected tree IS a populated collection, ask before filling it.
            if (recognized(base) && !dir.equalsIgnoreCase("roms")) {
                result.add(base);
                result.discover(base);
                return result;
            }
            result.add(RomRoot.inspect(cr, prefs, picked, true));
        } else {
            if (recognized(base)) result.add(base);
            if (!dir.equalsIgnoreCase("roms") && !console)
                result.below(base, true);
            if (result.roots.isEmpty()) result.add(base);
        }
        if (result.roots.size() == 1) result.discover(result.roots.get(0));
        return result;
    }

    /** At most one directory listing per unknown folder on a user-initiated
     * scan. No names of game files leave this method. Repeated distinctive
     * file suffixes count only when the complete listing agrees. */
    void discover(RomRoot plan) throws Exception {
        hints.clear();
        candidates.clear();
        if (plan.newChild) return;
        String last = leaf(plan.tree);
        boolean broad = last.isEmpty() || Arrays.asList(
                "documents","download","downloads","android","pictures","dcim","music","movies","emulators")
                .contains(norm(last));
        int left = MAX_FOLDERS;
        long deadline = SystemClock.elapsedRealtime() + 1800;
        // Recheck earlier file-based guesses on an explicit re-scan. An
        // edited folder must not silently change systems. Empty folders
        // keep their prior association after the user removes a game.
        if (!broad) for (String name : new ArrayList<>(plan.choices.detected.keySet())) {
            if (left <= 0 || SystemClock.elapsedRealtime() >= deadline) break;
            Uri folder = child(plan, name);
            if (folder == null) continue;
            left--;
            Evidence e = evidence(cr, folder);
            String dir = plan.choices.detected.get(name);
            if (e.disagrees(dir))
                plan.choices.review.add(name);
        }
        plan.folders.finish(plan.choices);
        for (String name : new ArrayList<>(plan.folders.unassigned)) {
            String hint = FolderMatch.suggestion(name);
            if (!hint.isEmpty()) hints.put(name, hint);
            if (broad || left-- <= 0 || SystemClock.elapsedRealtime() >= deadline) continue;
            Uri folder = child(plan, name);
            if (folder == null) continue;
            Evidence e = evidence(cr, folder);
            if (e.found) candidates.add(name);
            if (e.code.isEmpty() || e.mixed || !hint.isEmpty() && !hint.equals(e.code)) continue;
            hints.put(name, e.code);
            if (e.reliable(hint) && !plan.folders.known.containsKey(e.code)
                    && !plan.folders.conflicts.contains(e.code))
                plan.choices.detect(e.code, name);
        }
        plan.folders.finish(plan.choices);
    }

    static final class Evidence {
        String code = "";
        boolean found, mixed;
        int strong;
        void note(String name) {
            if (name == null || name.startsWith(".") || name.endsWith(".part")) return;
            String ext = ext(name);
            if (NEUTRAL.contains(ext)) return;
            String system = formats.get(ext);
            if (system == null) { mixed = true; return; }
            found = true;
            if (UNKNOWN.equals(system) || !hasFolder(system) || !DISTINCT.contains(ext)) {
                mixed = true;
                return;
            }
            if (!code.isEmpty() && !code.equals(system)) mixed = true;
            code = system;
            strong++;
        }
        boolean disagrees(String dir) {
            return mixed || found && (code.isEmpty() || !dir.equals(folder(code)));
        }
        boolean reliable(String hint) {
            return !mixed && !code.isEmpty() && (hint.isEmpty() || hint.equals(code))
                    && (strong >= 2 || strong == 1 && code.equals(hint));
        }
    }

    static Evidence evidence(ContentResolver cr, Uri folder) {
        Evidence e = new Evidence();
        String id = Files.parentId(folder);
        try (Cursor list = cr.query(buildChildDocumentsUriUsingTree(folder, id),
                new String[]{Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE},
                null, null, null)) {
            if (list == null) {
                e.mixed = true;
                return e;
            }
            int n = 0;
            while (list.moveToNext()) {
                if (++n > MAX_ENTRIES) { e.mixed = true; break; }
                String name = list.getString(1);
                if (name == null || name.contains("/") || !childId(id, name).equals(list.getString(0))) {
                    e.mixed = true;
                    break;
                }
                if (!Document.MIME_TYPE_DIR.equals(list.getString(2))) e.note(name);
                else if (FolderMatch.assignable(name)) e.mixed = true;
            }
            android.os.Bundle extras = list.getExtras();
            if (extras != null && (extras.getBoolean(android.provider.DocumentsContract.EXTRA_LOADING)
                    || extras.containsKey(android.provider.DocumentsContract.EXTRA_ERROR))) e.mixed = true;
        } catch (RuntimeException unavailable) {
            e.mixed = true;
        }
        return e;
    }
}
