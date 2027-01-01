package nl.duodeck;
import static nl.duodeck.Net.*;
import static android.provider.DocumentsContract.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import java.io.*;
import java.util.*;

final class Systems {
    static final String UNKNOWN = "Overig", ROOT = "Hoofdmap";
    static final String AUTO_FOLDERS = "Bij een download maakt DuoShop ontbrekende systeemmappen aan.";
    // Keep storage I/O off the monitor used by label(), canonical() and the UI.
    static final Object DESTINATION_LOCK = new Object();
    static final Map<String, Systems> entries = new LinkedHashMap<>();
    static final Map<String, String> aliases = new HashMap<>(), formats = new HashMap<>();
    static volatile List<String> all = Collections.emptyList();
    final String code, label;
    final List<String> dirs, folderHints;
    final int scraper;
    final Set<String> ext;
    final boolean zipped, custom;
    private static final java.util.regex.Pattern NON_CODE = java.util.regex.Pattern.compile("[^a-z0-9]");
    static String norm(String name) {
        if (name == null || name.isEmpty())
            return "";
        return NON_CODE.matcher(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
                .toLowerCase(Locale.ROOT)).replaceAll("");
    }
    Systems(String[] f, boolean user) {
        code = f[0];
        label = f[1];
        scraper = Integer.parseInt(f[2]);
        dirs = f.length < 7 || f[6].isEmpty() ? Collections.emptyList() : Arrays.asList(f[6].split(","));
        folderHints = Arrays.asList((f[4] + "," + f[5]).split(","));
        for (String folder : dirs)
            if (!folder.matches("[a-z0-9-]+"))
                throw new IllegalStateException("Ongeldige systeemmap");
        ext = new HashSet<>(Arrays.asList(f[3].split(",")));
        ext.remove("");
        zipped = f[5].contains("!arcade");
        custom = user;
        entries.put(code, this);
        for (String s : (code + "," + label + "," + f[4] + "," + f[5]).split(","))
            if (!norm(s).isEmpty() && !s.startsWith("!"))
                aliases.putIfAbsent(norm(s), code);
        if (!user && !code.equals(UNKNOWN))
            for (String e : ext) formats.merge(e, code, (a, b) -> UNKNOWN);
    }
    static synchronized void init(Context c) {
        if (!entries.isEmpty())
            return;
        try (BufferedReader r = new BufferedReader(
                     new InputStreamReader(c.getAssets().open("platforms.txt"), "UTF-8"))) {
            String s;
            while ((s = r.readLine()) != null)
                if (!s.isEmpty())
                    new Systems(s.split("\\|", -1), false);
            for (String e :
                    new String[] {"zip", "7z", "bin", "cue", "chd", "iso", "img", "rom", "pbp", "cso", "m3u"})
                formats.put(e, UNKNOWN);
            SharedPreferences p = c.getSharedPreferences("deck", 0);
            for (String name : new TreeSet<>(p.getStringSet("customSystems", Collections.emptySet()))) {
                String parent = p.getString("base." + name, UNKNOWN);
                if (entries.containsKey(parent) && canonical(name) == null)
                    add(name, parent);
            }
            for (Systems platform : entries.values())
                for (String folder : platform.dirs) aliases.putIfAbsent(norm(folder), platform.code);
            publish();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
    static void publish() {
        all = Collections.unmodifiableList(new ArrayList<>(entries.keySet()));
        Files.SYSTEMS = all;
    }
    private static void add(String name, String base) {
        Systems b = entries.get(base);
        new Systems(new String[] {name, name, "" + b.scraper, String.join(",", b.ext), "",
                            b.zipped ? "!arcade" : ""},
                true);
    }
    static synchronized void create(SharedPreferences p, String name, String base) throws Exception {
        require(name.matches("[a-zA-Z0-9][a-zA-Z0-9 _-]{0,28}[a-zA-Z0-9]") && canonical(name) == null
                        && !Arrays.asList("hoofdmap", "alles", "favorieten", "root", "null")
                                .contains(norm(name))
                        && entries.containsKey(base) && !entries.get(base).custom,
                "Kies een unieke naam met 2–30 letters of cijfers.");
        Set<String> names = new HashSet<>(p.getStringSet("customSystems", Collections.emptySet()));
        require(names.size() < 64, "Te veel eigen systemen.");
        names.add(name);
        require(p.edit().putStringSet("customSystems", names).putString("base." + name, base).commit(),
                "Bewaren mislukt.");
        add(name, base);
        publish();
    }
    static synchronized String canonical(String name) {
        return entries.containsKey(name) ? name : aliases.get(norm(name));
    }
    static synchronized String label(String code) {
        Systems s = entries.get(code);
        return s == null ? code : s.label;
    }
    static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }
    static synchronized boolean fits(String code, String name) {
        String e = ext(name);
        Systems s = entries.get(code);
        return s != null && formats.containsKey(e)
                && (UNKNOWN.equals(code) || e.equals("zip") || e.equals("7z") || s.ext.contains(e));
    }
    static boolean keep(SharedPreferences p, String code) {
        Systems s = entries.get(code);
        // Old overrides must not trigger extraction on platforms that only accept archives.
        if (s != null && s.ext.isEmpty() && !s.dirs.isEmpty())
            return true;
        return p.getBoolean("keep." + code, (s != null && s.zipped) || !p.getBoolean("unzip", true));
    }
    static String folder(String code) {
        Systems s = entries.get(code);
        return s == null || s.dirs.isEmpty() ? code : s.dirs.get(0);
    }
    static String subfolder(SharedPreferences prefs, String code) {
        String known = prefs.getString("child." + code, null);
        Systems s = entries.get(code);
        if (s != null && known != null
                && (known.equalsIgnoreCase(folder(code)) || s.dirs.contains(known.toLowerCase(Locale.ROOT))
                    || FolderMatch.authorized(prefs, code, known)))
            return known;
        return folder(code);
    }
    static void clearChildren(SharedPreferences p) {
        SharedPreferences.Editor ed = p.edit();
        for (String name : p.getAll().keySet())
            if (name.startsWith("child."))
                ed.remove(name);
        ed.apply();
    }
    static boolean hasFolder(String code) {
        Systems s = entries.get(code);
        return s != null && (!s.dirs.isEmpty() || s.custom);
    }
    static String childId(String parent, String name) {
        return parent + (parent.endsWith(":") || parent.endsWith("/") ? "" : "/") + name;
    }
    static String path(SharedPreferences prefs, String code) {
        String map = prefs.getString("map." + code, null), root = prefs.getString("map." + ROOT, null);
        if (map == null && root == null)
            return "Nog een map kiezen";
        if (map == null && !hasFolder(code))
            return "Geen bekende systeemmap";
        String raw = Files.parentId(Uri.parse(map != null ? map : root))
                + (map == null ? "/" + subfolder(prefs, code) : "");
        return location(raw);
    }
    static String location(String raw) {
        int colon = raw.indexOf(':');
        String device = raw.startsWith("primary:") ? "Interne opslag"
                                                   : ("SD " + raw.substring(0, Math.max(0, colon)));
        return device + " › " + raw.substring(colon + 1).replace("/", " › ");
    }
    static String target(SharedPreferences prefs, String code) {
        return prefs.contains("map." + code) ? "Eigen map"
                : prefs.contains("map." + ROOT)
                ? (entries.containsKey(code) && !entries.get(code).dirs.isEmpty() ? "ES-DE" : "Via hoofdmap")
                : "Nog niet gekoppeld";
    }
    static String policy(SharedPreferences prefs, String code) {
        Systems s = entries.get(code);
        if (keep(prefs, code))
            return "De ZIP blijft intact voor je emulator.";
        if (s.ext.isEmpty())
            return "Geen losse formaten bekend. Kies ZIP bewaren.";
        return "Uitpakken voor " + code + "   ·   ." + String.join("   .", new TreeSet<>(s.ext));
    }
    static boolean follows(SharedPreferences p) {
        // A root is the default storage destination. Filtering to existing folders is opt-in.
        return p.contains("map." + ROOT) && p.getBoolean("followRoot", false);
    }
    static boolean enabled(SharedPreferences p, String code) {
        return entries.containsKey(code) && !p.getBoolean("hide." + code, false);
    }
    static Uri grant(Uri tree) {
        return buildTreeDocumentUri(tree.getAuthority(), getTreeDocumentId(tree));
    }
    static boolean hasGrant(ContentResolver cr, Uri tree) {
        Uri needed = grant(tree);
        for (UriPermission g : cr.getPersistedUriPermissions())
            if (g.getUri().equals(needed) && g.isWritePermission() && g.isReadPermission())
                return true;
        return false;
    }
    // Android can keep a persisted tree grant after a directory was moved.
    // A provider returning zero children for a missing volume is not proof
    // of an empty, writable root. Check the directory document itself.
    static void verifyDirectory(ContentResolver cr, Uri tree) throws Exception {
        try (android.database.Cursor row = cr.query(Files.directory(tree),
                new String[]{Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE}, null, null, null)) {
            require(row != null && row.moveToFirst() && Files.parentId(tree).equals(row.getString(0))
                    && Document.MIME_TYPE_DIR.equals(row.getString(1)) && !row.moveToNext(),
                    "Toegang vervallen. Kies je ROM-map opnieuw.");
        }
    }

    static void granted(ContentResolver cr, Uri tree) throws Exception {
        Files.directory(tree);
        require(hasGrant(cr, tree), "Toegang vervallen. Kies je ROM-map opnieuw.");
        verifyDirectory(cr, tree);
    }

    /** The persistent permission belongs to the folder selected in Android.
     * A child ROMs root and per-system / DLC overrides can share it. */
    static void releaseUnused(Context c, SharedPreferences prefs, String old) {
        if (old == null || BackgroundRunner.isRunning() || Transfer.current != null) return;
        try {
            Uri before = grant(Uri.parse(old));
            for (Map.Entry<String,?> entry : prefs.getAll().entrySet()) {
                if (!(entry.getKey().startsWith("map.") || entry.getKey().startsWith("addonMap."))) continue;
                if (entry.getValue() instanceof String && before.equals(grant(Uri.parse((String) entry.getValue()))))
                    return;
            }
            c.getContentResolver().releasePersistableUriPermission(before,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (RuntimeException ignored) {}
    }
    static final class RootState {
        final String uri, error;
        final boolean loading, ready;
        final Folders folders;
        RootState(String uri, boolean loading, boolean ready, String error, Folders folders) {
            this.uri = uri;
            this.loading = loading;
            this.ready = ready;
            this.error = error == null ? "" : error;
            this.folders = folders;
        }
    }
    static boolean visible(SharedPreferences p, RootState root, String code) {
        if (!hasFolder(code) || !enabled(p, code))
            return false;
        if (!follows(p))
            return true;
        return root != null && root.ready && Objects.equals(root.uri, p.getString("map." + ROOT, null))
                && root.folders != null && root.folders.known.containsKey(code)
                && !root.folders.conflicts.contains(code);
    }
    static List<String> visibleList(SharedPreferences p, RootState root) {
        List<String> out = new ArrayList<>();
        for (String code : all)
            if (visible(p, root, code))
                out.add(code);
        return out;
    }
    static void syncChildren(SharedPreferences p, String rootUri, Folders folders) {
        if (rootUri == null || folders == null || !rootUri.equals(p.getString("map." + ROOT, null)))
            return;
        SharedPreferences.Editor ed = p.edit();
        for (String key : new ArrayList<>(p.getAll().keySet()))
            if (key.startsWith("child.") && !folders.known.containsKey(key.substring(6)))
                ed.remove(key);
        ed.putStringSet(FolderMatch.CONFLICTS, new HashSet<>(folders.conflicts));
        Set<String> undecided = new HashSet<>();
        for (String code : folders.conflicts) undecided.add(folder(code));
        ed.putInt(FolderMatch.PENDING, folders.unassigned.size() + undecided.size());
        for (Map.Entry<String, String> entry : folders.known.entrySet())
            ed.putString("child." + entry.getKey(), entry.getValue());
        ed.apply();
    }
    static final class Folders {
        final Map<String, String> known = new LinkedHashMap<>();
        final Set<String> conflicts = new HashSet<>();
        final Map<String, String> direct = new HashMap<>();
        final Set<String> ambiguous = new HashSet<>();
        final Set<String> broken = new LinkedHashSet<>(), manual = new HashSet<>();
        final Map<String,List<String>> possible = new LinkedHashMap<>();
        final List<String> unassigned = new ArrayList<>();
        void accept(String id, String path, String name, boolean directory) {
            if (name == null || name.isEmpty() || name.length() > 128)
                return;
            String key = name.toLowerCase(Locale.ROOT);
            if (!directory || !childId(id, name).equals(path) || direct.putIfAbsent(key, name) != null)
                ambiguous.add(key);
        }
        Folders finish() { return finish(new FolderMatch.Choices()); }
        Folders finish(FolderMatch.Choices choices) {
            FolderMatch.resolve(this, choices);
            return this;
        }
    }
    /** Only immediate children of the user's SAF tree. No ROM or other directory is opened. */
    static Folders scan(ContentResolver cr, Uri tree) throws Exception {
        return scan(cr, tree, null);
    }
    static Folders scan(ContentResolver cr, Uri tree, SharedPreferences prefs) throws Exception {
        granted(cr, tree);
        return readChildren(cr, tree).finish(FolderMatch.read(prefs, tree));
    }
    static Folders readChildren(ContentResolver cr, Uri tree) throws Exception {
        Files.directory(tree);
        String id = Files.parentId(tree);
        Folders result = new Folders();
        try (Cursor list = cr.query(buildChildDocumentsUriUsingTree(tree, id),
                     new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                             Document.COLUMN_MIME_TYPE}, null, null, null)) {
            require(list != null, "De hoofdmap is nog niet beschikbaar.");
            android.os.Bundle extras = list.getExtras();
            require(extras == null
                            || !extras.getBoolean(android.provider.DocumentsContract.EXTRA_LOADING)
                                    && !extras.containsKey(android.provider.DocumentsContract.EXTRA_ERROR),
                    "De hoofdmap is nog niet beschikbaar.");
            int count = 0;
            while (list.moveToNext()) {
                require(++count <= 16384, "Kies de map met systeemmappen.");
                result.accept(id, list.getString(0), list.getString(1),
                        Document.MIME_TYPE_DIR.equals(list.getString(2)));
            }
        }
        return result;
    }
    static Uri destination(Context c, SharedPreferences p, String code) throws Exception {
        // Serialize only selection/creation, not the transfers themselves. SAF otherwise
        // silently creates e.g. "nds (1)" if two jobs start on an empty root together.
        synchronized (DESTINATION_LOCK) {
            return resolveDestination(c, p, code);
        }
    }
    private static void sameChoice(SharedPreferences p, String code, String root, String map, boolean restrict)
            throws Exception {
        require(Objects.equals(root, p.getString("map." + ROOT, null))
                        && Objects.equals(map, p.getString("map." + code, null))
                        && restrict == follows(p) && enabled(p, code) && hasFolder(code),
                "Je mapkeuze is gewijzigd. Probeer opnieuw.");
    }
    private static Uri resolveDestination(Context c, SharedPreferences p, String code) throws Exception {
        require(hasFolder(code), "Geen bekende systeemmap voor dit platform.");
        require(enabled(p, code), "Dit platform staat uit. Kijk bij Zichtbare platformen.");
        String map = p.getString("map." + code, null), root = p.getString("map." + ROOT, null);
        require(map != null || root != null, "Kies een ROM-map.");
        ContentResolver cr = c.getContentResolver();
        boolean restrict = follows(p);
        String found = null;
        if (restrict || map == null) {
            Folders folders = scan(cr, Uri.parse(root), p);
            if (folders.conflicts.contains(code)) {
                syncChildren(p, root, folders);
                throw new Problem("Er is een mapconflict. Controleer de hoofdmap.");
            }
            found = folders.known.get(code);
            if (found != null && map == null && !folders.manual.contains(folder(code))
                    && FolderMatch.recognized(found).isEmpty()) {
                // Only inferred destinations need this bounded, on-demand check.
                // A re-used SD-card folder must not silently receive a wrong ROM.
                Uri base = Uri.parse(root);
                Uri target = buildDocumentUriUsingTree(base, childId(Files.parentId(base), found));
                FolderMatch.Choices choice = FolderMatch.read(p, base);
                require(folder(code).equals(choice.detected.get(found)), RomRoot.CHANGED);
                if (RomDiscovery.evidence(cr, target).disagrees(folder(code))) {
                    sameChoice(p, code, root, map, restrict);
                    choice.review.add(found);
                    p.edit().putString(FolderMatch.KEY, choice.encode(base)).apply();
                    syncChildren(p, root, folders.finish(choice));
                    throw new Problem(RomRoot.CHANGED);
                }
            }
            if (restrict && found == null) {
                p.edit().remove("child." + code).apply();
                throw new Problem("De map " + folder(code)
                        + " ontbreekt. Controleer je hoofdmap bij Zichtbare platformen.");
            }
        }
        sameChoice(p, code, root, map, restrict);
        if (map != null) {
            Uri tree = Uri.parse(map);
            granted(cr, tree);
            sameChoice(p, code, root, map, restrict);
            return tree;
        }
        Uri tree = Uri.parse(root);
        String id = Files.parentId(tree), preferred = folder(code);
        if (found == null) {
            // Without an explicit request to populate the root, create only the needed folder.
            require(!restrict, "Controleer je hoofdmap.");
            Uri child = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, preferred);
            require(child != null && tree.getAuthority().equals(child.getAuthority())
                            && grant(tree).equals(grant(child)) && child.equals(Files.directory(child))
                            && childId(id, preferred).equalsIgnoreCase(getDocumentId(child)),
                    "Submap maken mislukt.");
            Folders confirmed = scan(cr, tree, p);
            found = confirmed.known.get(code);
            require(preferred.equalsIgnoreCase(found) && !confirmed.conflicts.contains(code)
                            && childId(id, found).equals(getDocumentId(child)),
                    "Submap maken mislukt.");
        }
        sameChoice(p, code, root, map, restrict);
        if (!found.equals(p.getString("child." + code, null)))
            p.edit().putString("child." + code, found).apply();
        return buildDocumentUriUsingTree(tree, childId(id, found));
    }
}
