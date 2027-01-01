package nl.duodeck;

import android.content.*;
import android.net.Uri;
import java.util.*;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Net.*;
import static nl.duodeck.Systems.*;

/** Plan first, create only after the user has seen the destination. A tree
 * permission may be for the parent, but ROMs remains the logical boundary. */
final class RomRoot {
    static final String NEW = ":create-roms";
    static final String CHANGED = "De map is gewijzigd. Controleer de indeling opnieuw.";
    static final String COLLISION = "Mapnaam in gebruik. Controleer de bestanden op deze locatie.";
    static final String ROOT_KEY = "map." + ROOT;
    final Uri picked, tree;
    final boolean newChild;
    final String oldRoot, oldChoices;
    final FolderMatch.Choices choices;
    final Folders folders;
    final String path;
    boolean populate;

    private RomRoot(SharedPreferences prefs, Uri picked, Uri tree, boolean newChild,
            Folders folders, boolean populate) {
        this.picked = picked;
        this.tree = tree;
        this.newChild = newChild;
        this.populate = populate;
        oldRoot = prefs.getString(ROOT_KEY, null);
        oldChoices = prefs.getString(FolderMatch.KEY, "");
        path = location(Files.parentId(tree));
        choices = FolderMatch.read(prefs, tree);
        choices.skip.removeIf(name -> !name.equals(folders.direct.get(name.toLowerCase(Locale.ROOT))));
        this.folders = folders.finish(choices);
    }

    /** The picker grant can be temporary. No new permission is persisted
     * during preview. Only query immediate names, never file contents. */
    static RomRoot inspect(ContentResolver cr, SharedPreferences prefs, Uri picked, boolean populate)
            throws Exception {
        Files.directory(picked);
        String id = Files.parentId(picked);
        String last = id.substring(Math.max(id.lastIndexOf(':'), id.lastIndexOf('/')) + 1);
        verifyDirectory(cr, picked);
        Folders now = readChildren(cr, picked);
        if (!populate || "ROMs".equalsIgnoreCase(last))
            return new RomRoot(prefs, picked, picked, false, now, populate);
        require(!now.ambiguous.contains("roms"), COLLISION);
        String name = now.direct.get("roms");
        Uri root = buildDocumentUriUsingTree(picked, childId(id, name == null ? "ROMs" : name));
        Files.directory(root);
        return new RomRoot(prefs, picked, root, name == null,
                name == null ? new Folders() : readChildren(cr, root), true);
    }

    List<String> missing() {
        List<String> out = new ArrayList<>();
        for (String dir : FolderMatch.directories()) {
            String code = FolderMatch.code(dir);
            if (!folders.known.containsKey(code) && !folders.conflicts.contains(code)
                    && FolderMatch.assignable(dir))
                out.add(dir);
        }
        return out;
    }

    static Uri createChild(ContentResolver cr, Uri parent, String name) throws Exception {
        require(FolderMatch.safeName(name), "Onveilige map.");
        Uri result = createDocument(cr, Files.directory(parent), Document.MIME_TYPE_DIR, name);
        Uri expected = buildDocumentUriUsingTree(parent, childId(Files.parentId(parent), name));
        require(expected.equals(result) && result.equals(Files.directory(result)), "Submap maken mislukt.");
        return result;
    }

    /** Check for storage / selection races before AND after creating. Never
     * rename, move, empty or delete an existing directory, even on failure. */
    Folders apply(Context context, SharedPreferences prefs) throws Exception {
        synchronized (Systems.DESTINATION_LOCK) {
            ContentResolver cr = context.getContentResolver();
            sameRoot(prefs);
            Uri permission = grant(tree);
            boolean retained = hasGrant(cr, tree);
            boolean success = false;
            try {
                if (!retained)
                    cr.takePersistableUriPermission(permission,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                // Establish the grant before creating even the first empty folder.
                // Some providers offer transient access only.
                granted(cr, picked);
                Folders verified = prepare(cr, prefs);
                String encoded = choices.encode(tree);
                SharedPreferences.Editor edit = prefs.edit().putString(ROOT_KEY, tree.toString())
                        .putString(FolderMatch.KEY, encoded);
                if (!edit.commit()) {
                    // Android may already have updated the in-memory preference.
                    prefs.edit().putString(ROOT_KEY, oldRoot).putString(FolderMatch.KEY, oldChoices).commit();
                    throw new Problem("Bewaren mislukt.");
                }
                success = true;
                syncChildren(prefs, tree.toString(), verified);
                releaseUnused(context, prefs, oldRoot);
                return verified;
            } finally {
                if (!retained && !success) releaseUnused(context, prefs, permission.toString());
            }
        }
    }

    private Folders prepare(ContentResolver cr, SharedPreferences prefs) throws Exception {
        List<String> create = populate ? missing() : Collections.emptyList();
        if (newChild) {
            Folders parent = readChildren(cr, picked);
            require(!parent.ambiguous.contains("roms") && !parent.direct.containsKey("roms"), CHANGED);
            require(tree.equals(createChild(cr, picked, "ROMs")), CHANGED);
        }
        if (newChild) verifyDirectory(cr, tree);
        Folders before = readChildren(cr, tree);
        require(before.direct.equals(folders.direct) && before.ambiguous.equals(folders.ambiguous), CHANGED);
        for (String name : create) {
            require(!Thread.currentThread().isInterrupted(), "Bewerking mislukt.");
            require(!before.direct.containsKey(name.toLowerCase(Locale.ROOT))
                    && !before.ambiguous.contains(name.toLowerCase(Locale.ROOT)), COLLISION);
            createChild(cr, tree, name);
        }
        Folders verified = readChildren(cr, tree).finish(choices);
        for (Map.Entry<String,String> link : folders.known.entrySet())
            require(link.getValue().equals(verified.known.get(link.getKey())), CHANGED);
        for (String dir : create)
            require(dir.equals(verified.known.get(FolderMatch.code(dir))), CHANGED);
        sameRoot(prefs);
        return verified;
    }

    private void sameRoot(SharedPreferences prefs) throws Exception {
        require(Objects.equals(oldRoot, prefs.getString(ROOT_KEY, null))
                && oldChoices.equals(prefs.getString(FolderMatch.KEY, "")), CHANGED);
    }
}
