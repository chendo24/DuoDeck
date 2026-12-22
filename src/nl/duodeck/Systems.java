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
    static final Map<String, Systems> entries = new LinkedHashMap<>();
    static final Map<String, String> aliases = new HashMap<>(), formats = new HashMap<>();
    static volatile List<String> all = Collections.emptyList();
    final String code, label;
    final int scraper;
    final Set<String> ext;
    final boolean zipped, custom;
    static String norm(String name) {
        return java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");
    }
    Systems(String[] f, boolean user) {
        code = f[0];
        label = f[1];
        scraper = Integer.parseInt(f[2]);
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
                    new String[] {"zip", "7z", "bin", "cue", "chd", "iso", "img", "rom", "pbp", "cso"})
                formats.put(e, UNKNOWN);
            SharedPreferences p = c.getSharedPreferences("deck", 0);
            for (String name : new TreeSet<>(p.getStringSet("customSystems", Collections.emptySet()))) {
                String parent = p.getString("base." + name, UNKNOWN);
                if (entries.containsKey(parent) && canonical(name) == null)
                    add(name, parent);
            }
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
        return p.getBoolean("keep." + code, s != null && s.zipped);
    }
    static String path(SharedPreferences prefs, String code) {
        String map = prefs.getString("map." + code, null), root = prefs.getString("map." + ROOT, null);
        if (map == null && root == null)
            return "Nog een map kiezen";
        String raw = getTreeDocumentId(Uri.parse(map != null ? map : root)) + (map == null ? "/" + code : "");
        int colon = raw.indexOf(':');
        String device = raw.startsWith("primary:") ? "Interne opslag"
                                                   : ("SD " + raw.substring(0, Math.max(0, colon)));
        return device + " › " + raw.substring(colon + 1).replace("/", " › ");
    }
    static String target(SharedPreferences prefs, String code) {
        return prefs.contains("map." + code)    ? "Eigen map"
                : prefs.contains("map." + ROOT) ? "Via hoofdmap"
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
    static Uri destination(Context c, SharedPreferences p, String code) throws Exception {
        require(entries.containsKey(code), "Onbekend systeem.");
        String map = p.getString("map." + code, null), root = p.getString("map." + ROOT, null);
        require(map != null || root != null, "Kies een ROM-map.");
        ContentResolver cr = c.getContentResolver();
        Uri tree = Uri.parse(map != null ? map : root);
        Files.directory(tree);
        boolean granted = false;
        for (UriPermission g : cr.getPersistedUriPermissions())
            if (g.getUri().equals(tree) && g.isWritePermission() && g.isReadPermission())
                granted = true;
        require(granted, "Toegang vervallen. Kies je ROM-map opnieuw.");
        if (map != null)
            return tree;
        String id = getTreeDocumentId(tree);
        try (Cursor list = cr.query(buildChildDocumentsUriUsingTree(tree, id),
                     new String[] {"document_id", "_display_name", "mime_type"}, null, null, null)) {
            require(list != null, "Hoofdmap niet beschikbaar.");
            while (list.moveToNext()) {
                if (!code.equalsIgnoreCase(list.getString(1)))
                    continue;
                require(Document.MIME_TYPE_DIR.equals(list.getString(2))
                                && list.getString(0).equalsIgnoreCase(id + "/" + code),
                        "Kies een andere doelmap.");
                return buildDocumentUriUsingTree(tree, list.getString(0));
            }
        }
        Uri child = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, code);
        require(child != null && getDocumentId(child).equalsIgnoreCase(id + "/" + code),
                "Submap maken mislukt.");
        return child;
    }
}
