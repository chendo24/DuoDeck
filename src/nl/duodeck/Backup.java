package nl.duodeck;
import static nl.duodeck.Net.*;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/**
 * Secret-free local JSON backup & restore of DuoShop favorites and preferences.
 * Strictly NEVER exports or imports Vault secrets, TorBox API keys, GitHub tokens,
 * or device-specific SAF folder URIs.
 */
final class Backup {
    static final String FORMAT = "duoshop-backup";
    static final int SCHEMA_VERSION = 1;
    static final int MAX_BYTES = 2 * 1024 * 1024;
    static final int MAX_STARS = 5000;
    static final int MAX_JSON_DEPTH = 16;
    static final int REQ_EXPORT = 17;
    static final int REQ_IMPORT = 18;

    private static String cleanStr(String s, int maxLen) {
        if (s == null)
            return "";
        String cleaned = s.replaceAll("[\\p{Cntrl}\\p{Cf}]+", "").trim();
        return cleaned.length() > maxLen ? cleaned.substring(0, maxLen).trim() : cleaned;
    }

    private static boolean hasControlChars(String s) {
        if (s == null)
            return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int type = Character.getType(c);
            if (c < 0x20 || c == 0x7f || type == Character.CONTROL || type == Character.FORMAT)
                return true;
        }
        return false;
    }

    /** Rejects deeply nested JSON upfront before Android's recursive JSONTokener can StackOverflow. */
    static void checkJsonDepth(String raw) throws Problem {
        int depth = 0;
        boolean inStr = false, esc = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
            } else {
                if (c == '"') inStr = true;
                else if (c == '{' || c == '[') {
                    if (++depth > MAX_JSON_DEPTH)
                        throw new Problem("Ongeldig JSON-bestand (te diep genest).");
                } else if (c == '}' || c == ']') {
                    depth = Math.max(0, depth - 1);
                }
            }
        }
    }

    static final class Summary {
        final int favorites;
        final int settings;
        final JSONObject root;

        Summary(int favorites, int settings, JSONObject root) {
            this.favorites = favorites;
            this.settings = settings;
            this.root = root;
        }
    }

    /** Builds a strictly secret-free JSON snapshot of favorites & user preferences. */
    static JSONObject buildJson(Context ctx, SharedPreferences prefs, Set<String> stars) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("version", SCHEMA_VERSION);
        root.put("exportedAt", System.currentTimeMillis());
        if (ctx != null)
            root.put("appVersion", Updates.version(ctx));

        JSONArray starArr = new JSONArray();
        List<String> sortedStars = new ArrayList<>(stars != null ? stars : Collections.emptySet());
        Collections.sort(sortedStars);
        for (String k : sortedStars)
            if (k != null && !k.isEmpty())
                starArr.put(k);
        root.put("stars", starArr);

        JSONObject starMeta = new JSONObject();
        JSONObject keepMap = new JSONObject();
        JSONObject hideMap = new JSONObject();
        JSONObject sourceOn = new JSONObject();
        Set<String> allowedSources = new HashSet<>();
        for (RomSources.Spec spec : RomSources.SPECS)
            allowedSources.add(RomSources.id(spec.type));
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (k.startsWith("star.") && v instanceof String) {
                starMeta.put(k, (String) v);
            } else if (k.startsWith("keep.") && v instanceof Boolean) {
                keepMap.put(k, (Boolean) v);
            } else if (k.startsWith("hide.") && v instanceof Boolean) {
                hideMap.put(k, (Boolean) v);
            } else if (k.startsWith("on.") && v instanceof Boolean) {
                String id = k.substring(3);
                if (allowedSources.contains(id))
                    sourceOn.put(k, (Boolean) v);
            }
        }
        root.put("starMeta", starMeta);
        root.put("keep", keepMap);
        root.put("hide", hideMap);
        root.put("sourcesOn", sourceOn);

        JSONObject pref = new JSONObject();
        pref.put("unzip", prefs.getBoolean("unzip", true));
        pref.put("followRoot", prefs.getBoolean("followRoot", false));
        pref.put("regionPref", prefs.getInt("regionPref", RegionPref.AUTO));
        pref.put("dlMethod", DownloadMethod.current(prefs));
        pref.put("wifiOnly", prefs.getBoolean("wifiOnly", false));
        pref.put(IndexRefresh.AUTO, prefs.getBoolean(IndexRefresh.AUTO, true));
        String language = prefs.getString(T.KEY, "nl");
        if (T.index(language) >= 0)
            pref.put(T.KEY, language);
        pref.put("theme", prefs.getInt("theme", 2));
        pref.put("inktkleur", prefs.getInt("inktkleur", 0));
        pref.put("listView", prefs.getBoolean("listView", false));
        pref.put("sfx", prefs.getBoolean("sfx", true));
        pref.put("bgm", prefs.getBoolean("bgm", true));
        pref.put("bgmVol", prefs.getInt("bgmVol", SoundEngine.DEFAULT_BGM_VOL));
        pref.put("padLayout", prefs.getInt("controllerLayout", Controls.LAYOUT_AUTO));
        pref.put("libSort", prefs.getInt("libSort", 0));
        if (prefs.contains("recentSearches"))
            pref.put("recentSearches", prefs.getString("recentSearches", "[]"));
        root.put("preferences", pref);
        return root;
    }

    /** Parses & strictly validates an imported backup JSON string. */
    static Summary parse(String raw) throws Exception {
        require(raw != null && raw.length() <= MAX_BYTES, "Back-upbestand is te groot (max. 2 MB).");
        checkJsonDepth(raw);
        JSONObject root;
        try {
            root = new JSONObject(raw);
        } catch (JSONException | StackOverflowError e) {
            throw new Problem("Ongeldig JSON-bestand.");
        }
        require(FORMAT.equals(root.optString("format", "")),
                "Dit is geen geldig DuoShop back-upbestand.");
        int ver = root.optInt("version", 0);
        require(ver >= 1 && ver <= SCHEMA_VERSION, "Niet-ondersteunde back-upversie (" + ver + ").");
        JSONArray stars = root.optJSONArray("stars");
        int favCount = 0;
        if (stars != null) {
            for (int i = 0; i < Math.min(stars.length(), MAX_STARS); i++) {
                Object o = stars.opt(i);
                if (o instanceof String && !cleanStr((String) o, 240).isEmpty())
                    favCount++;
            }
        }
        JSONObject pref = root.optJSONObject("preferences");
        int setCount = pref == null ? 0 : pref.length();
        return new Summary(favCount, setCount, root);
    }

    static boolean wouldChangeRoute(SharedPreferences prefs, Summary summary) {
        JSONObject pref = summary.root.optJSONObject("preferences");
        if (pref == null || DownloadMethod.strict(prefs)) return false;
        String next = pref.optString("dlMethod");
        if (DownloadMethod.TORBOX.equals(next)) next = DownloadMethod.STRICT;
        return DownloadMethod.ALL.contains(next) && !DownloadMethod.current(prefs).equals(next);
    }

    /** Applies a validated backup safely (merging favorites and restoring non-secret preferences). */
    static int apply(SharedPreferences prefs, Set<String> liveStars, Summary summary) {
        JSONObject root = summary.root;
        SharedPreferences.Editor ed = prefs.edit();
        Set<String> mergedStars = new HashSet<>(liveStars != null ? liveStars : Collections.emptySet());
        JSONArray stars = root.optJSONArray("stars");
        if (stars != null) {
            int added = 0;
            for (int i = 0; i < stars.length() && added < MAX_STARS; i++) {
                Object rawItem = stars.opt(i);
                if (!(rawItem instanceof String))
                    continue;
                String s = cleanStr((String) rawItem, 240);
                if (!s.isEmpty() && !hasControlChars(s)) {
                    mergedStars.add(s);
                    added++;
                }
            }
        }
        ed.putStringSet("stars", mergedStars);
        if (liveStars != null) {
            liveStars.clear();
            liveStars.addAll(mergedStars);
        }
        JSONObject starMeta = root.optJSONObject("starMeta");
        if (starMeta != null) {
            int metaCount = 0;
            Iterator<String> it = starMeta.keys();
            while (it.hasNext() && metaCount < MAX_STARS) {
                String k = it.next();
                if (!k.startsWith("star.") || k.length() > 245 || hasControlChars(k))
                    continue;
                Object rawVal = starMeta.opt(k);
                if (!(rawVal instanceof String))
                    continue;
                String v = (String) rawVal;
                if (v.isEmpty() || v.length() > 1024)
                    continue;
                try {
                    JSONObject mo = new JSONObject(v);
                    Object tObj = mo.opt("title");
                    Object sObj = mo.opt("system");
                    if (!(tObj instanceof String) || !(sObj instanceof String))
                        continue;
                    String title = cleanStr((String) tObj, 140);
                    String sys = cleanStr((String) sObj, 40);
                    if (!title.isEmpty() && Systems.entries.containsKey(sys)) {
                        ed.putString(k, new JSONObject().put("title", title).put("system", sys).toString());
                        metaCount++;
                    }
                } catch (Exception ignored) {
                }
            }
        }
        JSONObject keep = root.optJSONObject("keep");
        if (keep != null) {
            Iterator<String> it = keep.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k.startsWith("keep.") && k.length() <= 64 && !hasControlChars(k)) {
                    String sys = k.substring(5);
                    if (Systems.entries.containsKey(sys) && keep.opt(k) instanceof Boolean)
                        ed.putBoolean(k, keep.optBoolean(k, false));
                }
            }
        }
        JSONObject hide = root.optJSONObject("hide");
        if (hide != null) {
            Iterator<String> it = hide.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k.startsWith("hide.") && k.length() <= 64 && !hasControlChars(k)) {
                    String sys = k.substring(5);
                    if (Systems.entries.containsKey(sys) && hide.opt(k) instanceof Boolean)
                        ed.putBoolean(k, hide.optBoolean(k, false));
                }
            }
        }
        Set<String> allowedSources = new HashSet<>();
        for (RomSources.Spec spec : RomSources.SPECS)
            allowedSources.add(RomSources.id(spec.type));
        JSONObject srcOn = root.optJSONObject("sourcesOn");
        if (srcOn != null) {
            Iterator<String> it = srcOn.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k.startsWith("on.") && allowedSources.contains(k.substring(3))
                        && srcOn.opt(k) instanceof Boolean)
                    ed.putBoolean(k, srcOn.optBoolean(k, true));
            }
        }
        JSONObject pref = root.optJSONObject("preferences");
        if (pref != null) {
            if (pref.opt("unzip") instanceof Boolean) ed.putBoolean("unzip", pref.optBoolean("unzip", true));
            if (pref.opt("followRoot") instanceof Boolean) ed.putBoolean("followRoot", pref.optBoolean("followRoot", false));
            if (pref.opt("regionPref") instanceof Number)
                ed.putInt("regionPref", RegionPref.clamp(pref.optInt("regionPref", RegionPref.AUTO)));
            Object dmObj = pref.opt("dlMethod");
            if (DownloadMethod.STRICT.equals(dmObj) || DownloadMethod.TORBOX.equals(dmObj))
                ed.putString("downloadMethod", DownloadMethod.STRICT);
            else if (DownloadMethod.DIRECT.equals(dmObj) && !DownloadMethod.strict(prefs))
                ed.putString("downloadMethod", DownloadMethod.DIRECT);
            else if (DownloadMethod.AUTO.equals(dmObj) && !DownloadMethod.strict(prefs))
                ed.putString("downloadMethod", DownloadMethod.AUTO);
            if (pref.opt("wifiOnly") instanceof Boolean) ed.putBoolean("wifiOnly", pref.optBoolean("wifiOnly", false));
            if (pref.opt(IndexRefresh.AUTO) instanceof Boolean) ed.putBoolean(IndexRefresh.AUTO, pref.optBoolean(IndexRefresh.AUTO));
            String language = pref.optString(T.KEY, "");
            if (T.index(language) >= 0)
                ed.putString(T.KEY, language);
            if (pref.opt("theme") instanceof Number) ed.putInt("theme", Math.max(0, Math.min(2, pref.optInt("theme", 2))));
            if (pref.opt("inktkleur") instanceof Number)
                ed.putInt("inktkleur", Math.max(0, Math.min(Papier.INKTEN.length - 1, pref.optInt("inktkleur", 0))));
            if (pref.opt("listView") instanceof Boolean) ed.putBoolean("listView", pref.optBoolean("listView", false));
            if (pref.opt("sfx") instanceof Boolean) ed.putBoolean("sfx", pref.optBoolean("sfx", true));
            if (pref.opt("bgm") instanceof Boolean) ed.putBoolean("bgm", pref.optBoolean("bgm", true));
            if (pref.opt("bgmVol") instanceof Number)
                ed.putInt("bgmVol", Math.max(10, Math.min(100, pref.optInt("bgmVol", SoundEngine.DEFAULT_BGM_VOL))));
            if (pref.opt("padLayout") instanceof Number)
                ed.putInt("controllerLayout", Math.max(0, Math.min(2, pref.optInt("padLayout", Controls.LAYOUT_AUTO))));
            if (pref.opt("libSort") instanceof Number)
                ed.putInt("libSort", Math.max(0, Math.min(3, pref.optInt("libSort", 0))));
            Object rsObj = pref.opt("recentSearches");
            if (rsObj instanceof String && ((String) rsObj).length() <= 2048) {
                try {
                    JSONArray parsed = new JSONArray((String) rsObj);
                    JSONArray cleanArr = new JSONArray();
                    Set<String> seen = new HashSet<>();
                    for (int i = 0; i < parsed.length() && cleanArr.length() < 6; i++) {
                        Object item = parsed.opt(i);
                        if (!(item instanceof String))
                            continue;
                        String term = cleanStr((String) item, 80);
                        if (term.length() >= 2 && seen.add(term.toLowerCase(Locale.ROOT)))
                            cleanArr.put(term);
                    }
                    ed.putString("recentSearches", cleanArr.toString());
                } catch (Exception ignored) {
                }
            }
        }
        ed.commit();
        return mergedStars.size();
    }

    static void writeToUri(ContentResolver cr, Uri uri, JSONObject json) throws Exception {
        try (OutputStream out = cr.openOutputStream(uri, "wt")) {
            require(out != null, "Kan back-upbestand niet openen om te schrijven.");
            byte[] data = json.toString(2).getBytes(StandardCharsets.UTF_8);
            out.write(data);
            out.flush();
        }
    }

    static Summary readFromUri(ContentResolver cr, Uri uri) throws Exception {
        try (InputStream in = cr.openInputStream(uri)) {
            require(in != null, "Kan back-upbestand niet lezen.");
            byte[] bytes = read(in, MAX_BYTES);
            return parse(new String(bytes, StandardCharsets.UTF_8));
        }
    }

    static void menu(Main m) {
        m.page("Back-up & herstel",
                Arrays.asList(
                        "Back-up opslaan (JSON)\nExporteert je " + m.stars.size()
                                + " favorieten en instellingen (zonder API-sleutels)",
                        "Back-up terugzetten\nImporteert een eerder opgeslagen DuoShop-backup.json"),
                Collections.emptySet(), i -> {
                    if (i == 0) {
                        m.playSfx(SoundEngine.OPEN);
                        m.pickerBack = m.nav.parent();
                        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("application/json")
                                .putExtra(Intent.EXTRA_TITLE, "DuoShop-backup.json")
                                .putExtra(Intent.EXTRA_LOCAL_ONLY, true);
                        try {
                            m.startActivityForResult(intent, REQ_EXPORT);
                        } catch (Exception e) {
                            m.nav.restore(m.pickerBack);
                            m.pickerBack = null;
                            m.toast("Android-bestandskiezer ontbreekt.");
                        }
                    } else {
                        m.playSfx(SoundEngine.OPEN);
                        m.picker(REQ_IMPORT);
                    }
                }, () -> menu(m));
    }
}
