package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/**
 * Clean, console-grade in-app ROM Bibliotheek (Library) showing every genuine game installed in the
 * user's configured ROM folders (strictly excluding GPU drivers, BIOS, sysdata, saves & shaders),
 * with automatic rich metadata matching (high-res poster/cover art, console logo, rating, genre,
 * release year, emulator tip & gameplay screenshots cached locally), console filtering, storage
 * stats, and safe 1-confirm file deletion directly from storage (also updating Cocoon / ES-DE).
 */
final class Library {
    static final String TITLE = "Bibliotheek";
    private static final String META_FILE = "lib_meta.json";
    private static final long MISS_TTL_MS = 24L * 60L * 60L * 1000L;
    private static final int MAX_ENRICH_PER_OPEN = 16;
    private static final Pattern NUMBER_TOK = Pattern.compile(
            "\\b(?:\\d+|i|ii|iii|iv|v|vi|vii|viii|ix|x|xi|xii|y|z|zero|dx|ds|3d|64|2d|advance|ultra|ex|sp|hd|turbo|deluxe|plus|remix)\\b");
    private static volatile JSONObject memMetaCache;

    static final class Item {
        final String id;
        final OwnedRoms.Entry rom;
        String title;
        Game resolved;
        String sourceLabel;

        Item(OwnedRoms.Entry rom, String title, Game resolved, String sourceLabel) {
            this.rom = rom;
            this.id = !rom.docId.isEmpty() ? rom.docId : (rom.system + "|" + rom.name);
            this.title = title;
            this.resolved = resolved;
            this.sourceLabel = sourceLabel == null ? "" : sourceLabel;
        }
    }

    static final class Row {
        final Item item;
        final boolean child;
        final String actionId;
        final String label;
        final String subtitle;
        final String glyph;
        final int tintColor;

        Row(Item item, boolean child, String actionId, String label, String subtitle, String glyph, int tintColor) {
            this.item = item;
            this.child = child;
            this.actionId = actionId;
            this.label = label;
            this.subtitle = subtitle;
            this.glyph = glyph;
            this.tintColor = tintColor;
        }

        @Override
        public String toString() {
            return subtitle == null || subtitle.isEmpty() ? label : label + "\n" + subtitle;
        }
    }

    static final String[] SORT_LABELS = {"Console", "Grootste eerst", "A–Z", "Nieuwste eerst"};
    final Main m;
    final List<Item> allItems = new ArrayList<>();
    final List<String> availableSystems = new ArrayList<>();
    final List<Row> rows = new ArrayList<>();
    final List<Playlists.MultiDiscSet> missingPlaylists = new ArrayList<>();
    final Set<String> detailsRequested = new HashSet<>();
    String systemFilter = "Alles";
    String expandedId = null;
    int sortMode = 0;
    boolean scanning = false;
    boolean enriching = false;
    int scanGen = 0;
    long totalBytes = 0L;
    AlertDialog dialog;
    BaseAdapter adapter;

    Library(Main owner) {
        m = owner;
        sortMode = Math.max(0, Math.min(SORT_LABELS.length - 1, m.prefs.getInt("libSort", 0)));
    }

    void cycleSort() {
        sortMode = (sortMode + 1) % SORT_LABELS.length;
        m.prefs.edit().putInt("libSort", sortMode).apply();
        expandedId = null;
        m.playSfx(SoundEngine.TAB);
        rebuildRows();
        syncSelection(0);
    }

    static void open(Main m) {
        open(m, "Alles");
    }

    static void open(Main m, String initialFilter) {
        Library mgr = new Library(m);
        if (initialFilter != null && !initialFilter.isEmpty())
            mgr.systemFilter = initialFilter;
        m.libraryMgr = mgr;
        mgr.show();
    }

    boolean visible() {
        if (m.libraryMgr != this || m.current == null || !m.current.isShowing())
            return false;
        return dialog == null ? TITLE.equals(m.currentTitle) : m.current == dialog;
    }

    boolean collapseIfExpanded() {
        if (expandedId == null)
            return false;
        String prev = expandedId;
        expandedId = null;
        rebuildRows();
        int target = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).child && rows.get(i).item != null && prev.equals(rows.get(i).item.id)) {
                target = i;
                break;
            }
        }
        syncSelection(target);
        m.playSfx(SoundEngine.BACK);
        return true;
    }

    void cycleSystem(int delta) {
        if (availableSystems.size() <= 1)
            return;
        List<String> ring = new ArrayList<>();
        ring.add("Alles");
        ring.addAll(availableSystems);
        int cur = ring.indexOf(systemFilter);
        if (cur < 0)
            cur = 0;
        systemFilter = ring.get(Math.floorMod(cur + delta, ring.size()));
        expandedId = null;
        m.playSfx(SoundEngine.TAB);
        rebuildRows();
        syncSelection(0);
    }

    // ---- Persistent local metadata cache (title, poster cover, score, genre, date, emulator, screenshots) ----

    private static synchronized JSONObject getMetaEntry(String key) {
        if (memMetaCache == null || key == null || key.isEmpty())
            return null;
        return memMetaCache.optJSONObject(key);
    }

    private static synchronized JSONObject loadMetaCache(Context app) {
        if (memMetaCache != null)
            return memMetaCache;
        if (app == null)
            return new JSONObject();
        File f = new File(app.getFilesDir(), META_FILE);
        if (!f.isFile()) {
            memMetaCache = new JSONObject();
            return memMetaCache;
        }
        try {
            byte[] bytes = new AtomicFile(f).readFully();
            memMetaCache = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            return memMetaCache;
        } catch (Exception ignored) {
            memMetaCache = new JSONObject();
            return memMetaCache;
        }
    }

    private static synchronized void clearMissEntries(Context app) {
        if (app == null)
            return;
        try {
            JSONObject all = loadMetaCache(app);
            List<String> misses = new ArrayList<>();
            Iterator<String> it = all.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject o = all.optJSONObject(k);
                if (o != null && o.optBoolean("miss", false))
                    misses.add(k);
            }
            if (misses.isEmpty())
                return;
            for (String k : misses)
                all.remove(k);
            AtomicFile af = new AtomicFile(new File(app.getFilesDir(), META_FILE));
            FileOutputStream fos = af.startWrite();
            try {
                fos.write(all.toString().getBytes(StandardCharsets.UTF_8));
                af.finishWrite(fos);
            } catch (Exception e) {
                af.failWrite(fos);
            }
        } catch (Exception ignored) {
        }
    }

    private static synchronized void saveMetaEntry(Context app, String key, JSONObject entry) {
        if (app == null || key == null || key.isEmpty() || entry == null)
            return;
        try {
            JSONObject all = loadMetaCache(app);
            all.put(key, entry);
            // Bound cache cleanly to 600 entries max
            if (all.length() > 600) {
                Iterator<String> it = all.keys();
                int drop = all.length() - 550;
                List<String> toRemove = new ArrayList<>();
                while (it.hasNext() && toRemove.size() < drop)
                    toRemove.add(it.next());
                for (String k : toRemove)
                    all.remove(k);
            }
            AtomicFile af = new AtomicFile(new File(app.getFilesDir(), META_FILE));
            FileOutputStream fos = af.startWrite();
            try {
                fos.write(all.toString().getBytes(StandardCharsets.UTF_8));
                af.finishWrite(fos);
            } catch (Exception e) {
                af.failWrite(fos);
            }
        } catch (Exception ignored) {
        }
    }

    private static JSONObject serializeMeta(Game g) {
        JSONObject o = new JSONObject();
        try {
            o.put("title", g.title == null ? "" : g.title);
            o.put("picture", g.picture == null ? "" : g.picture);
            o.put("source", g.source == null ? "" : g.source);
            o.put("ts", System.currentTimeMillis());
            if (g.blue != null) {
                o.put("score", g.blue.score == null ? "" : g.blue.score);
                o.put("date", g.blue.date == null ? "" : g.blue.date);
                o.put("blueId", g.blue.identity == null ? "" : g.blue.identity);
                if (g.blue.details != null) {
                    o.put("genre", g.blue.details.genre == null ? "" : g.blue.details.genre);
                    o.put("emulator", g.blue.details.emulator == null ? "" : g.blue.details.emulator);
                    if (!g.blue.details.score.isEmpty())
                        o.put("score", g.blue.details.score);
                    if (!g.blue.details.date.isEmpty())
                        o.put("date", g.blue.details.date);
                    if (!g.blue.details.screenshots.isEmpty()) {
                        JSONArray shots = new JSONArray();
                        for (int i = 0; i < Math.min(6, g.blue.details.screenshots.size()); i++)
                            shots.put(g.blue.details.screenshots.get(i));
                        o.put("shots", shots);
                    }
                }
            } else {
                String genre = Main.genreOf(g);
                if (!genre.isEmpty())
                    o.put("genre", genre);
            }
        } catch (Exception ignored) {
        }
        return o;
    }

    private static Game deserializeMeta(OwnedRoms.Entry rom, JSONObject o) {
        if (o == null || o.optBoolean("miss", false))
            return null;
        String t = o.optString("title", "");
        String pic = o.optString("picture", "");
        String src = o.optString("source", "Bibliotheek");
        String score = o.optString("score", "");
        String genre = o.optString("genre", "");
        String date = o.optString("date", "");
        String emulator = o.optString("emulator", "");
        String blueId = o.optString("blueId", "");
        String blueDl = o.optString("blueDl", "");
        if (t.isEmpty() && pic.isEmpty())
            return null;
        Game g = new Game(t.isEmpty() ? rom.displayTitle() : t, rom.system, src.isEmpty() ? "Bibliotheek" : src);
        g.file = rom.name;
        g.bytes = rom.size;
        g.picture = pic;
        if (!blueId.isEmpty() || !score.isEmpty() || !genre.isEmpty() || !date.isEmpty() || !emulator.isEmpty()) {
            BlueRoms.Offer bo = new BlueRoms.Offer(g.title, rom.system, blueDl, blueId, pic, date, score, rom.size);
            List<String> shots = new ArrayList<>();
            JSONArray sa = o.optJSONArray("shots");
            if (sa != null)
                for (int i = 0; i < sa.length(); i++) {
                    String u = sa.optString(i, "");
                    if (!u.isEmpty())
                        shots.add(u);
                }
            if (!genre.isEmpty() || !emulator.isEmpty() || !shots.isEmpty()) {
                List<String> covers = pic.isEmpty() ? Collections.emptyList() : Collections.singletonList(pic);
                bo.details = new BlueRoms.Details(genre, "", "", score, date, blueDl,
                        "", "", "", "", emulator, rom.size,
                        Collections.emptyList(), covers, shots, Collections.emptyList());
            }
            g.blue = bo;
        }
        return g;
    }

    // ---- Smart strict title matching for external ROMs against BlueRoms / HexRom / ConsoleROMs ----

    private static Set<String> wordTokens(String raw) {
        String clean = OwnedRoms.stripExt(raw).replace('_', ' ')
                .replaceAll("\\s*(?:(?:\\([^()]*\\)|\\[[^\\[\\]]*\\])\\s*)+$", "").trim();
        String norm = Catalog.searchText(Guide.title(clean));
        Set<String> out = new LinkedHashSet<>();
        for (String w : norm.split("\\s+")) {
            if (w.length() >= 2 && !w.equals("the") && !w.equals("and") && !w.equals("of"))
                out.add(w);
            else if (w.length() == 1 && (Character.isDigit(w.charAt(0))
                    || w.equals("x") || w.equals("y") || w.equals("z")))
                out.add(w);
        }
        return out;
    }

    static Set<String> sequelTokens(String raw) {
        return numberTokens(raw);
    }

    private static Set<String> numberTokens(String raw) {
        String clean = OwnedRoms.stripExt(raw).replace('_', ' ')
                .replaceAll("\\s*(?:(?:\\([^()]*\\)|\\[[^\\[\\]]*\\])\\s*)+$", "").trim();
        String norm = Catalog.searchText(Guide.title(clean));
        Set<String> out = new HashSet<>();
        Matcher mm = NUMBER_TOK.matcher(norm);
        while (mm.find())
            out.add(mm.group());
        return out;
    }

    static Game bestMatch(String system, String romName, List<Game> candidates) {
        if (candidates == null || candidates.isEmpty() || system == null || romName == null)
            return null;
        String wantKey = OwnedRoms.titleKey(romName);
        if (wantKey.isEmpty())
            return null;
        Set<String> wantWords = wordTokens(romName);
        Set<String> wantNums = numberTokens(romName);
        Game best = null;
        int bestScore = 0;
        for (Game cand : candidates) {
            if (cand == null || !system.equals(cand.system))
                continue;
            String candKey = OwnedRoms.titleKey(cand.title);
            if (candKey.isEmpty())
                continue;
            int sc = 0;
            if (candKey.equals(wantKey)) {
                sc = 1000;
            } else {
                Set<String> candNums = numberTokens(cand.title);
                if (!wantNums.equals(candNums))
                    continue; // Never cross-match sequels (e.g. Mario 64 vs Mario 64 DS, FIFA Street vs FIFA Street 2)
                Set<String> candWords = wordTokens(cand.title);
                if (wantWords.isEmpty() || candWords.isEmpty())
                    continue;
                int shared = 0;
                for (String w : wantWords)
                    if (candWords.contains(w))
                        shared++;
                int maxSz = Math.max(wantWords.size(), candWords.size());
                float ratio = shared / (float) maxSz;
                // Require strict symmetric word overlap (>= 0.85) so base games NEVER cross-match subtitled spin-offs/sequels!
                if (ratio >= 0.85f && (shared >= 2 || (wantWords.size() == 1 && candWords.size() == 1)))
                    sc = Math.round(ratio * 700f);
            }
            if (sc > 0) {
                if (cand.picture != null && !cand.picture.isEmpty())
                    sc += 40;
                if (cand.blue != null && !cand.blue.score.isEmpty())
                    sc += 20;
                if (sc > bestScore) {
                    bestScore = sc;
                    best = cand;
                }
            }
        }
        return best;
    }

    private Map<String, JSONObject> loadHistoryMeta() {
        Map<String, JSONObject> map = new HashMap<>();
        try {
            JSONArray arr = new JSONArray(m.prefs.getString("historyList", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null)
                    continue;
                String sys = o.optString("system", "");
                String file = o.optString("file", "");
                String title = o.optString("title", "");
                if (!sys.isEmpty() && !file.isEmpty())
                    map.putIfAbsent(OwnedRoms.key(sys, file), o);
                if (!sys.isEmpty() && !title.isEmpty())
                    map.putIfAbsent(OwnedRoms.key(sys, title), o);
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    private Game resolveGame(OwnedRoms.Entry rom, Map<String, JSONObject> historyMeta) {
        String k = OwnedRoms.key(rom.system, rom.name);
        // 1. Live store rows / feeds / offline cache (richest live object)
        if (!k.isEmpty()) {
            for (Catalog.Group grp : m.rows) {
                Game g = grp.first();
                if (rom.system.equals(g.system) && k.equals(OwnedRoms.key(g.system, g.title)))
                    return g;
            }
            for (List<Game> feed : m.feeds.values()) {
                for (Game g : feed) {
                    if (rom.system.equals(g.system) && k.equals(OwnedRoms.key(g.system, g.title)))
                        return g;
                }
            }
        }
        // 2. Persistent Bibliotheek metadata cache (BEFORE stripped m.copies offline snapshots!)
        JSONObject diskEntry = getMetaEntry(k);
        if (diskEntry != null) {
            Game cached = deserializeMeta(rom, diskEntry);
            if (cached != null)
                return cached;
        }
        // 3. Persisted DuoShop download history metadata
        JSONObject hist = !k.isEmpty() ? historyMeta.get(k) : null;
        if (hist != null) {
            Game fromHist = deserializeMeta(rom, hist);
            if (fromHist != null)
                return fromHist;
        }
        // 4. Fallback to stripped offline catalogue titles (if no richer metadata exists yet)
        if (!k.isEmpty()) {
            for (Offline off : m.copies.values()) {
                for (Game g : off.games) {
                    if (rom.system.equals(g.system) && k.equals(OwnedRoms.key(g.system, g.title)))
                        return g;
                }
            }
        }
        Game plain = new Game(rom.displayTitle(), rom.system, "Op opslag");
        plain.file = rom.name;
        plain.bytes = rom.size;
        return plain;
    }

    private void populateFromScan(List<OwnedRoms.Entry> scanned) {
        allItems.clear();
        availableSystems.clear();
        totalBytes = 0L;
        Set<String> sysSet = new LinkedHashSet<>();
        Map<String, JSONObject> histMeta = loadHistoryMeta();
        for (OwnedRoms.Entry rom : scanned) {
            Game resolved = resolveGame(rom, histMeta);
            String title = resolved != null && !resolved.title.isEmpty()
                    ? Scene.displayTitle(resolved) : rom.displayTitle();
            String src = resolved != null ? resolved.source : "";
            if (resolved != null && !resolved.picture.isEmpty())
                Media.load(m, resolved);
            allItems.add(new Item(rom, title, resolved, src));
            sysSet.add(rom.system);
            totalBytes += rom.size;
        }
        availableSystems.addAll(sysSet);
        if (!"Alles".equals(systemFilter) && !sysSet.contains(systemFilter))
            systemFilter = "Alles";
    }

    private static final class LookupResult {
        final Game game;
        final boolean confirmedMiss;
        LookupResult(Game game, boolean confirmedMiss) {
            this.game = game;
            this.confirmedMiss = confirmedMiss;
        }
    }

    /** Gently enriches unmatched local ROMs in the background with matching posters & metadata (cached to disk). */
    private void enrichMissingAsync() {
        if (enriching || allItems.isEmpty() || !visible())
            return;
        Context app = m.getApplicationContext();
        long now = System.currentTimeMillis();
        List<Item> todo = new ArrayList<>();
        Item focused = selectedItem(m.option);
        if (focused != null && needsEnrich(focused, now))
            todo.add(focused);
        for (Item it : allItems) {
            if (it == focused)
                continue;
            if (needsEnrich(it, now)) {
                todo.add(it);
                if (todo.size() >= MAX_ENRICH_PER_OPEN)
                    break;
            }
        }
        if (todo.isEmpty())
            return;
        final int gen = scanGen;
        enriching = true;
        m.subPool.execute(() -> {
            try {
                loadMetaCache(app);
                for (Item it : todo) {
                    if (Main.live != m || m.libraryMgr != this || gen != scanGen)
                        return;
                    String k = OwnedRoms.key(it.rom.system, it.rom.name);
                    if (k.isEmpty())
                        continue;
                    LookupResult res = lookupRemoteMeta(it.rom);
                    if (res.game != null) {
                        Game matched = res.game;
                        saveMetaEntry(app, k, serializeMeta(matched));
                        m.ui.post(() -> {
                            if (Main.live != m || !visible() || gen != scanGen)
                                return;
                            it.resolved = matched;
                            it.title = Scene.displayTitle(matched);
                            it.sourceLabel = matched.source == null ? "" : matched.source;
                            if (!matched.picture.isEmpty())
                                Media.load(m, matched);
                            rebuildRows();
                        });
                    } else if (res.confirmedMiss) {
                        JSONObject miss = new JSONObject();
                        try {
                            miss.put("miss", true);
                            miss.put("ts", System.currentTimeMillis());
                        } catch (Exception ignored) {
                        }
                        saveMetaEntry(app, k, miss);
                    }
                    try {
                        Thread.sleep(160L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            } finally {
                m.ui.post(() -> {
                    if (gen == scanGen)
                        enriching = false;
                });
            }
        });
    }

    private boolean needsEnrich(Item it, long now) {
        if (it == null || it.resolved == null)
            return false;
        if (it.resolved.picture != null && !it.resolved.picture.isEmpty())
            return false;
        String k = OwnedRoms.key(it.rom.system, it.rom.name);
        if (k.isEmpty())
            return false;
        JSONObject prev = getMetaEntry(k);
        if (prev != null && prev.optBoolean("miss", false)
                && now - prev.optLong("ts", 0L) < MISS_TTL_MS)
            return false;
        return true;
    }

    private LookupResult lookupRemoteMeta(OwnedRoms.Entry rom) {
        String q = BlueRoms.query(rom.displayTitle());
        if (q.length() < 2)
            return new LookupResult(null, true);
        boolean anyReachable = false;
        // 1. BlueRoms (highest quality covers, ratings, release dates & screenshots)
        if (BlueRoms.supported(rom.system)) {
            try {
                BlueRoms.Page p = BlueRoms.browse(m.net, q, rom.system, 1);
                anyReachable = true;
                Game hit = bestMatch(rom.system, rom.name, p.games);
                if (hit != null) {
                    hit.file = rom.name;
                    if (hit.bytes <= 0)
                        hit.bytes = rom.size;
                    return new LookupResult(hit, false);
                }
            } catch (Exception ignored) {
            }
        }
        // 2. HexRom fallback (3DS, Wii, GC, PS2, PSP, GBA, N64, DS, SNES, NES, PS1)
        if (HexRom.supported(rom.system)) {
            try {
                List<Game> hits = HexRom.fetch(m.net, q, rom.system, 1);
                anyReachable = true;
                Game hit = bestMatch(rom.system, rom.name, hits);
                if (hit != null) {
                    hit.file = rom.name;
                    if (hit.bytes <= 0)
                        hit.bytes = rom.size;
                    return new LookupResult(hit, false);
                }
            } catch (Exception ignored) {
            }
        }
        // 3. ConsoleROMs fallback (51 retro systems including GB/GBC/NES/SMS/GG/Atari/PCE)
        if (ConsoleRoms.supported(rom.system)) {
            try {
                List<Game> hits = ConsoleRoms.fetch(m.net, q, rom.system, 1);
                anyReachable = true;
                Game hit = bestMatch(rom.system, rom.name, hits);
                if (hit != null) {
                    hit.file = rom.name;
                    if (hit.bytes <= 0)
                        hit.bytes = rom.size;
                    return new LookupResult(hit, false);
                }
            } catch (Exception ignored) {
            }
        }
        // 4. Direct No-Intro / Redump exact boxart fallback via libretro-thumbnails (zero API call)
        Guide guide = Guide.all.get(rom.system);
        if (guide != null) {
            String stem = OwnedRoms.stripExt(rom.name);
            if (!stem.isEmpty()) {
                try {
                    String thumbUrl = guide.thumbnail(stem);
                    Bitmap b = Media.fetchImage(Media.validate(thumbUrl));
                    if (b != null) {
                        String uk = Media.urlKey(thumbUrl);
                        Media.recordLoaded(uk, b);
                        try {
                            Media.store(m, uk, b);
                        } catch (Exception ignored) {
                        }
                        Game g = new Game(rom.displayTitle(), rom.system, guide.brand());
                        g.file = rom.name;
                        g.bytes = rom.size;
                        g.picture = thumbUrl;
                        return new LookupResult(g, false);
                    }
                } catch (Exception ignored) {
                }
            }
        }
        // Only cache a 24h miss when at least one remote source was actually reachable!
        return new LookupResult(null, anyReachable);
    }

    /** Lazily loads full BlueRoms details (genre, emulator tip & gameplay screenshots) for the highlighted game. */
    private void ensureDetails(Item it) {
        if (it == null || it.resolved == null || it.resolved.blue == null)
            return;
        BlueRoms.Offer bo = it.resolved.blue;
        if (bo.details != null || bo.identity == null || bo.identity.isEmpty())
            return;
        if (!detailsRequested.add(bo.identity))
            return;
        Context app = m.getApplicationContext();
        String k = OwnedRoms.key(it.rom.system, it.rom.name);
        m.subPool.execute(() -> {
            try {
                BlueRoms.Details d = BlueRoms.details(m.net, bo);
                if (d != null) {
                    bo.details = d;
                    if (!k.isEmpty())
                        saveMetaEntry(app, k, serializeMeta(it.resolved));
                    m.ui.post(() -> {
                        if (Main.live == m && visible())
                            refreshTopScreen();
                    });
                }
            } catch (Exception ignored) {
            }
        });
    }

    private void scanAsync(boolean showToast) {
        if (scanning)
            return;
        scanning = true;
        enriching = false;
        final int gen = ++scanGen;
        rebuildRows();
        Context app = m.getApplicationContext();
        m.async(() -> {
            loadMetaCache(app);
            if (showToast)
                clearMissEntries(app);
            List<OwnedRoms.Entry> fresh = OwnedRoms.scanAll(app, Transfer.prefs(app));
            Map<String, OwnedRoms.Entry> idx = new HashMap<>(fresh.size() * 2);
            for (OwnedRoms.Entry e : fresh) {
                String k = OwnedRoms.key(e.system, e.name);
                if (!k.isEmpty())
                    idx.put(k, e);
            }
            m.ui.post(() -> {
                m.owned = idx.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(idx);
                if (Main.live != m || !visible() || gen != scanGen)
                    return;
                scanning = false;
                populateFromScan(fresh);
                rebuildRows();
                enrichMissingAsync();
                if (showToast)
                    m.toast(fresh.size() == 1 ? "1 spel gevonden in je ROM-mappen"
                            : fresh.size() + " spellen gevonden in je ROM-mappen");
            });
        });
    }

    private boolean hasAnyRomFolder() {
        if (m.prefs.contains("map." + Systems.ROOT))
            return true;
        for (String code : Systems.all)
            if (!Systems.UNKNOWN.equals(code) && m.prefs.contains("map." + code))
                return true;
        return false;
    }

    private void rebuildRows() {
        String prevItemId = null;
        String prevActionId = null;
        if (adapter != null && m.option >= 0 && m.option < rows.size()) {
            Row cur = rows.get(m.option);
            prevItemId = cur.item != null ? cur.item.id : null;
            prevActionId = cur.actionId;
        }
        rows.clear();
        missingPlaylists.clear();
        List<OwnedRoms.Entry> rawEntries = new ArrayList<>(allItems.size());
        for (Item it : allItems)
            rawEntries.add(it.rom);
        missingPlaylists.addAll(Playlists.findMissingSets(rawEntries));

        List<Item> shown = new ArrayList<>(allItems.size());
        long shownBytes = 0L;
        for (Item it : allItems) {
            if (!"Alles".equals(systemFilter) && !systemFilter.equals(it.rom.system))
                continue;
            shown.add(it);
            shownBytes += Math.max(0L, it.rom.size);
        }
        if (sortMode == 1) {
            shown.sort((a, b) -> {
                int cmp = Long.compare(b.rom.size, a.rom.size);
                return cmp != 0 ? cmp : a.title.compareToIgnoreCase(b.title);
            });
        } else if (sortMode == 2) {
            shown.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        } else if (sortMode == 3) {
            shown.sort((a, b) -> {
                int cmp = Long.compare(b.rom.lastModified, a.rom.lastModified);
                return cmp != 0 ? cmp : a.title.compareToIgnoreCase(b.title);
            });
        }

        if (availableSystems.size() > 1) {
            String sizePart = shownBytes > 0 ? Main.size(shownBytes) : "";
            String filterLbl = "Alles".equals(systemFilter)
                    ? "Alle consoles   ·   " + allItems.size() + sizePart
                    : Systems.label(systemFilter) + "   ·   " + shown.size() + sizePart;
            rows.add(new Row(null, false, "cycle_system", "Filter   ·   " + filterLbl,
                    "Tik of druk op L1 / R1 om per console te filteren", "sliders", 0xff2563eb));
        }
        if (shown.size() > 1) {
            rows.add(new Row(null, false, "cycle_sort",
                    "Sorteren   ·   " + SORT_LABELS[sortMode],
                    "Tik of druk op L3 · Console, Grootste eerst, A–Z of Nieuwste", "sliders", 0xff6d5bd0));
        }
        if (!missingPlaylists.isEmpty()) {
            int n = missingPlaylists.size();
            rows.add(new Row(null, false, "make_m3u",
                    "Multi-disc .m3u maken   ·   " + n + (n == 1 ? " spel" : " spellen"),
                    "Bundelt losse Disc 1/2/3-bestanden automatisch voor Cocoon & ES-DE", "folder", OK));
        }

        boolean expandedStillExists = false;
        for (Item it : shown) {
            if (it.id.equals(expandedId))
                expandedStillExists = true;
            String scoreTag = it.resolved != null && it.resolved.blue != null
                    ? formatBadgeScore(it.resolved.blue.score) : "";
            StringBuilder sub = new StringBuilder();
            if (!scoreTag.isEmpty())
                sub.append("★ ").append(scoreTag);
            if (it.rom.size > 0) {
                if (sub.length() > 0)
                    sub.append("  ·  ");
                sub.append(Main.size(it.rom.size).replaceFirst("^[\\s·]+", ""));
            }
            if (!it.rom.folder.isEmpty()) {
                if (sub.length() > 0)
                    sub.append("  ·  ");
                sub.append(it.rom.folder);
            }
            if (sub.length() == 0)
                sub.append(it.rom.name);
            rows.add(new Row(it, false, "toggle", it.title, sub.toString(), "sys:" + it.rom.system,
                    systemColor(it.rom.system)));
            if (it.id.equals(expandedId))
                addItemActions(it);
        }
        if (!expandedStillExists)
            expandedId = null;

        if (allItems.isEmpty()) {
            if (scanning) {
                rows.add(new Row(null, false, "scanning", "Bibliotheek scannen…",
                        "Je ROM-mappen worden gecontroleerd op spellen.", "search", 0xff2563eb));
            } else if (!hasAnyRomFolder()) {
                rows.add(new Row(null, false, "pick_folder", "Kies eerst je ROM-map",
                        "Stel je hoofdmap in om al je geïnstalleerde spellen hier te beheren.",
                        "folder", 0xffd97706));
            } else {
                rows.add(new Row(null, false, "empty", "Nog geen spellen gevonden",
                        "Download spellen in de winkel — ze verschijnen hier automatisch!",
                        "library", night ? 0xff283856 : 0xff475569));
            }
        }

        if (hasAnyRomFolder() && !scanning) {
            rows.add(new Row(null, false, "rescan",
                    "Bibliotheek opnieuw scannen"
                            + (allItems.isEmpty() ? "" : "   ·   " + allItems.size()
                                    + (totalBytes > 0 ? Main.size(totalBytes) : "")),
                    "Ververst je ROM-mappen en spellen-metadata", "search", 0xff2563eb));
        }

        int matchedRow = -1;
        if (adapter != null) {
            adapter.notifyDataSetChanged();
            if (prevActionId != null && !rows.isEmpty()) {
                for (int ri = 0; ri < rows.size(); ri++) {
                    Row candidate = rows.get(ri);
                    String cId = candidate.item != null ? candidate.item.id : null;
                    if (Objects.equals(prevItemId, cId) && Objects.equals(prevActionId, candidate.actionId)) {
                        matchedRow = ri;
                        m.option = ri;
                        if (m.nav.page != null)
                            m.nav.page.row = ri;
                        break;
                    }
                }
            }
            if (matchedRow >= 0 && matchedRow < rows.size() && adapter.isEnabled(matchedRow)) {
                if (m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote) {
                    ((Remote) m.second.getChildAt(0)).position = matchedRow;
                } else if (dialog != null && dialog.getListView() != null) {
                    ListView lv = dialog.getListView();
                    if (lv.getSelectedItemPosition() >= 0 && lv.getSelectedItemPosition() != matchedRow)
                        Sheets.selectRow(lv, matchedRow);
                }
            }
        }
        refreshViews();
    }

    private void addItemActions(Item it) {
        if (it.rom.canDelete()) {
            rows.add(new Row(it, true, "delete_rom", "Spel verwijderen uit map",
                    "Verwijdert " + it.rom.name + " definitief (verdwijnt ook uit Cocoon)",
                    "trash", SEA));
        }
        if (it.resolved != null && (it.resolved.available()
                || (it.resolved.blue != null && !it.resolved.blue.identity.isEmpty()))) {
            rows.add(new Row(it, true, "open_store", "Spel bekijken in winkel",
                    Systems.label(it.rom.system) + "  ·  details en screenshots", "screen", 0xff2563eb));
        }
        rows.add(new Row(it, true, "folder_opts", "ROM-map & opties",
                "Huidige map: " + Systems.path(m.prefs, it.rom.system), "folder", 0xffd97706));
    }

    private void show() {
        // Seed immediately from cached m.owned if available, then refresh asynchronously from disk
        if (!m.owned.isEmpty()) {
            List<OwnedRoms.Entry> seed = new ArrayList<>(m.owned.values());
            seed.sort(Comparator
                    .comparingInt((OwnedRoms.Entry e) -> {
                        int idx = Main.CONSOLE_ORDER.indexOf(e.system);
                        return idx >= 0 ? idx : 100;
                    })
                    .thenComparing(e -> Systems.label(e.system), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(OwnedRoms.Entry::displayTitle, String.CASE_INSENSITIVE_ORDER));
            populateFromScan(seed);
        }
        rebuildRows();
        adapter = new BaseAdapter() {
            public int getCount() {
                return rows.size();
            }
            public Object getItem(int i) {
                return i >= 0 && i < rows.size() ? rows.get(i) : "";
            }
            public long getItemId(int i) {
                return i;
            }
            public boolean areAllItemsEnabled() {
                for (Row r : rows)
                    if ("empty".equals(r.actionId) || "scanning".equals(r.actionId))
                        return false;
                return true;
            }
            public boolean isEnabled(int i) {
                if (i < 0 || i >= rows.size())
                    return false;
                String act = rows.get(i).actionId;
                return !"empty".equals(act) && !"scanning".equals(act);
            }
            public View getView(int i, View convert, ViewGroup parent) {
                if (i < 0 || i >= rows.size())
                    return new View(parent.getContext());
                return buildRowView(parent.getContext(), i, false, false);
            }
        };

        AlertDialog.Builder b = m.dialog(TITLE).setAdapter(adapter, null);
        dialog = m.show(b, false);
        if (m.nav.page != null)
            m.nav.page.reopen = () -> Library.open(m, systemFilter);
        ListView list = dialog.getListView();
        if (list != null) {
            list.setOnItemClickListener((p, v, i, id) -> handleClick(i));
        }
        dialog.setOnDismissListener(d -> {
            if (m.libraryMgr == this)
                m.libraryMgr = null;
            if (m.current == dialog) {
                m.current = null;
                m.currentGame = null;
                m.versions = null;
                m.nav.page = null;
                m.primary.refresh();
                if (m.second != null)
                    m.second.refresh();
            }
        });
        if (hasAnyRomFolder())
            scanAsync(false);
    }

    void handleClick(int index) {
        if (index < 0 || index >= rows.size())
            return;
        m.option = index;
        if (m.nav.page != null)
            m.nav.page.row = index;
        Row row = rows.get(index);
        if ("empty".equals(row.actionId) || "scanning".equals(row.actionId))
            return;
        if (!row.child && "toggle".equals(row.actionId) && row.item != null) {
            String clickedId = row.item.id;
            boolean expanding = !clickedId.equals(expandedId);
            expandedId = expanding ? clickedId : null;
            m.playSfx(expanding ? SoundEngine.OPEN : SoundEngine.BACK);
            rebuildRows();
            int target = 0;
            for (int i = 0; i < rows.size(); i++) {
                if (!rows.get(i).child && rows.get(i).item != null && clickedId.equals(rows.get(i).item.id)) {
                    target = expanding && i + 1 < rows.size() && rows.get(i + 1).child ? i + 1 : i;
                    break;
                }
            }
            syncSelection(target);
            return;
        }
        switch (row.actionId) {
            case "cycle_system":
                cycleSystem(1);
                break;
            case "cycle_sort":
                cycleSort();
                break;
            case "make_m3u":
                createMissingPlaylists();
                break;
            case "delete_rom":
                if (row.item != null)
                    confirmDelete(row.item);
                break;
            case "open_store":
                if (row.item != null && row.item.resolved != null) {
                    m.playSfx(SoundEngine.OPEN);
                    Game target = row.item.resolved;
                    // Don't feed a fake BlueRoms.Offer (empty identity) or stub Details into Store!
                    if (target.blue != null && (target.blue.identity == null || target.blue.identity.isEmpty())) {
                        Game clean = new Game(target.title, target.system, target.source);
                        clean.file = target.file;
                        clean.bytes = target.bytes;
                        clean.picture = target.picture;
                        target = clean;
                    } else if (target.blue != null && target.blue.details != null
                            && target.blue.details.developer.isEmpty() && target.blue.details.files.isEmpty()) {
                        Game fresh = new Game(target.title, target.system, target.source);
                        fresh.file = target.file;
                        fresh.bytes = target.bytes;
                        fresh.picture = target.picture;
                        fresh.blue = new BlueRoms.Offer(target.title, target.system,
                                target.blue.download, target.blue.identity, target.picture,
                                target.blue.date, target.blue.score, target.bytes);
                        target = fresh;
                    }
                    new Store(m, Store.singleGroup(target)).open();
                }
                break;
            case "folder_opts":
                if (row.item != null) {
                    m.playSfx(SoundEngine.OPEN);
                    m.platforms.details(row.item.rom.system);
                }
                break;
            case "pick_folder":
                m.playSfx(SoundEngine.OPEN);
                m.folderGuide(() -> Library.open(m));
                break;
            case "rescan":
                m.playSfx(SoundEngine.SELECT);
                scanAsync(true);
                break;
            default:
                break;
        }
    }

    private void createMissingPlaylists() {
        List<Playlists.MultiDiscSet> sets = new ArrayList<>(missingPlaylists);
        if (sets.isEmpty())
            return;
        m.doWork(".m3u playlists maken…",
                sets.size() == 1 ? sets.get(0).playlistName : sets.size() + " multi-disc spellen", () -> {
            int okCount = 0;
            for (Playlists.MultiDiscSet s : sets) {
                try {
                    Playlists.createSet(m.getApplicationContext(), s);
                    okCount++;
                } catch (Exception ignored) {
                }
            }
            return okCount;
        }, count -> {
            m.playSfx(SoundEngine.FAV_ON);
            m.toast(count == 1 ? "1 multi-disc .m3u aangemaakt ✓"
                    : count + " multi-disc .m3u playlists aangemaakt ✓");
            if (visible())
                scanAsync(false);
        });
    }

    void confirmDelete(Item item) {
        String sizeStr = item.rom.size > 0 ? Main.size(item.rom.size).replaceFirst("^[\\s·]+", "") : "";
        String extraWarn = "";
        if (item.rom.isFolder) {
            extraWarn = "\nLet op: dit verwijdert de hele spelmap inclusief bijbehorende bestanden.";
        } else if (!item.rom.extraDocUris.isEmpty()) {
            int n = item.rom.extraDocUris.size();
            extraWarn = "\nBijbehorend: +" + n + (n == 1 ? " bestand wordt mee verwijderd."
                    : " bestanden worden mee verwijderd.");
        }
        String body = item.title + "\n"
                + Systems.label(item.rom.system) + (sizeStr.isEmpty() ? "" : "  ·  " + sizeStr)
                + "\nBestand: " + item.rom.name
                + (item.rom.folder.isEmpty() ? "" : "\nMap: " + item.rom.folder)
                + extraWarn
                + "\n\nDit verwijdert het spel definitief uit je ROM-map. "
                + "Daardoor verdwijnt het ook automatisch uit Cocoon en andere launchers.";
        m.playSfx(SoundEngine.OPEN);
        m.confirm("Spel verwijderen?", body, "Verwijderen", () -> executeDelete(item));
    }

    private void executeDelete(Item item) {
        Context app = m.getApplicationContext();
        m.doWork("Spel verwijderen…", item.title, () -> {
            OwnedRoms.deleteEntry(app, item.rom);
            return Boolean.TRUE;
        }, ok -> {
            m.playSfx(SoundEngine.BACK);
            String freed = item.rom.size > 0
                    ? " (" + Main.size(item.rom.size).replaceFirst("^[\\s·]+", "") + " vrijgemaakt)"
                    : "";
            m.toast(item.title + " verwijderd ✓" + freed);
            // Immediately drop deleted entry from in-memory owned/local maps so Library doesn't flash it back!
            String delKey = OwnedRoms.key(item.rom.system, item.rom.name);
            if (!delKey.isEmpty() && m.owned.containsKey(delKey)) {
                Map<String, OwnedRoms.Entry> nextOwned = new HashMap<>(m.owned);
                nextOwned.remove(delKey);
                m.owned = nextOwned.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(nextOwned);
            }
            if (!m.local.isEmpty()) {
                Set<String> nextLocal = new HashSet<>(m.local);
                boolean changed = !delKey.isEmpty() && nextLocal.remove(delKey);
                if (item.resolved != null)
                    changed |= nextLocal.remove(item.resolved.key());
                changed |= nextLocal.remove(new Game(item.title, item.rom.system, "").key());
                if (!delKey.isEmpty()) {
                    for (Iterator<String> it2 = nextLocal.iterator(); it2.hasNext(); ) {
                        String lk = it2.next();
                        if (!m.prefs.contains("local:" + lk)) {
                            it2.remove();
                            changed = true;
                            continue;
                        }
                        int sep = lk.indexOf(' ');
                        if (sep > 0 && item.rom.system.equals(lk.substring(0, sep))) {
                            String rest = lk.substring(sep + 1).replace(" [catalogus]", "").trim();
                            if (delKey.equals(OwnedRoms.key(item.rom.system, rest))) {
                                it2.remove();
                                changed = true;
                            }
                        }
                    }
                }
                if (changed)
                    m.local = nextLocal;
            }
            m.refreshLocal();
            Library.open(m, systemFilter);
        });
    }

    private void syncSelection(int pos) {
        int clamped = Math.max(0, Math.min(Math.max(0, rows.size() - 1), pos));
        m.option = clamped;
        if (m.nav.page != null)
            m.nav.page.row = clamped;
        if (dialog != null && dialog.getListView() != null)
            Sheets.selectRow(dialog.getListView(), clamped);
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).jumpTo(clamped);
        refreshTopScreen();
    }

    private void refreshViews() {
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).refreshList();
        refreshTopScreen();
    }

    private void refreshTopScreen() {
        m.invalidateTop(false);
    }

    private int dp(Context ctx, float n) {
        return Math.round(n * ctx.getResources().getDisplayMetrics().density);
    }

    private GradientDrawable round(Context ctx, int color, float rDp, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(ctx, rDp));
        if (strokeDp > 0)
            d.setStroke(dp(ctx, strokeDp), strokeColor);
        return d;
    }

    void applyHighlight(View rowView, int i, boolean hot) {
        if (rowView == null || i < 0 || i >= rows.size())
            return;
        Context ctx = rowView.getContext();
        Row row = rows.get(i);
        if (row.child) {
            int bg = hot ? (night ? 0xff2f1a24 : 0xffffeef0) : (night ? 0xff131b2c : 0xfff3efe6);
            rowView.setBackground(round(ctx, bg, 11, hot ? tint : border, hot ? 2f : 1f));
        } else {
            boolean expanded = row.item != null && row.item.id.equals(expandedId);
            int bg = hot ? (night ? 0xff2b161c : 0xfffff1f2)
                    : expanded ? (night ? 0xff1a2235 : 0xfffaf6ee) : surface;
            rowView.setBackground(round(ctx, bg, 14, hot ? tint : (expanded ? SEA : border), hot ? 2.1f : 1.1f));
        }
    }

    private android.graphics.drawable.StateListDrawable soloRowBg(Context ctx, boolean child, boolean expanded) {
        android.graphics.drawable.StateListDrawable st = new android.graphics.drawable.StateListDrawable();
        float r = child ? 11f : 14f;
        int selBg = child ? (night ? 0xff2f1a24 : 0xffffeef0) : (night ? 0xff2b161c : 0xfffde8ea);
        int normBg = child ? (night ? 0xff131b2c : 0xfff3efe6)
                : expanded ? (night ? 0xff1a2235 : 0xfffaf6ee) : surface;
        st.addState(new int[] {android.R.attr.state_selected}, round(ctx, selBg, r, SEA, 2.1f));
        st.addState(new int[] {android.R.attr.state_pressed}, round(ctx, selBg, r, tint, 2.1f));
        st.addState(new int[0], round(ctx, normBg, r, expanded ? SEA : border, 1.1f));
        return st;
    }

    View buildRowView(Context ctx, int i, boolean hot, boolean duo) {
        Row row = rows.get(i);
        if (row.child) {
            LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setGravity(Gravity.CENTER_VERTICAL);
            wrap.setPadding(dp(ctx, duo ? 22 : 26), dp(ctx, 7), dp(ctx, 12), dp(ctx, 7));
            wrap.setMinimumHeight(dp(ctx, duo ? 48 : 52));
            if (duo)
                applyHighlight(wrap, i, hot);
            else
                wrap.setBackground(soloRowBg(ctx, true, false));

            View badge = new View(ctx) {
                protected void onDraw(Canvas c) {
                    float s = getWidth();
                    c.drawRoundRect(0, 0, s, s, s * .32f, s * .32f, fill(row.tintColor));
                    icon(c, row.glyph, s / 2f, s / 2f, s * .56f, WHITE);
                }
            };
            wrap.addView(badge, dp(ctx, 30), dp(ctx, 30));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(ctx, 11), 0, dp(ctx, 8), 0);
            TextView title = new TextView(ctx);
            title.setText(row.label);
            title.setTypeface(black);
            title.setTextSize(duo ? 13.5f : 14f);
            title.setTextColor("delete_rom".equals(row.actionId) ? (night ? 0xffff8a98 : SEA) : ink);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(title, -1, -2);
            if (row.subtitle != null && !row.subtitle.isEmpty()) {
                TextView sub = new TextView(ctx);
                sub.setText(row.subtitle);
                sub.setTypeface(body);
                sub.setTextSize(11.5f);
                sub.setTextColor(soft);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(sub, -1, -2);
            }
            wrap.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

            TextView arrow = new TextView(ctx);
            arrow.setText("›");
            arrow.setTypeface(black);
            arrow.setTextSize(16);
            arrow.setTextColor(hot ? tint : soft);
            wrap.addView(arrow, -2, -2);
            return wrap;
        }

        // Main Library Game Card or Utility Row
        Item item = row.item;
        if (item != null && item.resolved != null && !item.resolved.picture.isEmpty()
                && Media.get(item.resolved) == null)
            Media.load(m, item.resolved);
        boolean expanded = item != null && item.id.equals(expandedId);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(ctx, 13), dp(ctx, 10), dp(ctx, 13), dp(ctx, 10));
        card.setMinimumHeight(dp(ctx, item != null ? (duo ? 66 : 70) : (duo ? 58 : 62)));
        if (duo)
            applyHighlight(card, i, hot);
        else
            card.setBackground(soloRowBg(ctx, false, expanded));

        int thumbSize = dp(ctx, item != null ? (duo ? 46 : 50) : 38);
        View thumb = new View(ctx) {
            protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                if (item != null && item.resolved != null) {
                    Bitmap b = Media.get(item.resolved);
                    if (b != null) {
                        RectF dst = new RectF(0, 0, w, h);
                        Path clip = new Path();
                        clip.addRoundRect(dst, w * .18f, w * .18f, Path.Direction.CW);
                        c.save();
                        c.clipPath(clip);
                        int al = Media.alpha(item.resolved);
                        drawArt(c, b, Media.ambient(item.resolved), item.rom.system, dst, .04f,
                                al, false, false);
                        c.restore();
                        stroke(c, dst, w * .18f, 1.2f, night ? 0x33ffffff : border);
                        if (Motion.enabled() && al < 255)
                            postInvalidateOnAnimation();
                        return;
                    }
                    if (Media.loading(item.resolved)) {
                        RectF dst = new RectF(0, 0, w, h);
                        shimmer(c, dst);
                        stroke(c, dst, w * .18f, 1f, border);
                        if (Motion.enabled())
                            postInvalidateOnAnimation();
                        return;
                    }
                }
                if (item != null && ConsoleIcons.get(item.rom.system) != null) {
                    int col = systemColor(item.rom.system);
                    RectF r = new RectF(1, 1, w - 1, h - 1);
                    c.drawRoundRect(r, w * .24f, w * .24f,
                            fill(night ? mix(0xff1e273c, col, .24f) : mix(WHITE, col, .12f)));
                    stroke(c, r, w * .24f, 1.2f, mix(col, WHITE, .25f));
                    ConsoleIcons.draw(c, item.rom.system, w / 2f, h / 2f, w * .72f);
                    return;
                }
                c.drawRoundRect(0, 0, w, h, w * .30f, w * .30f, fill(row.tintColor));
                icon(c, row.glyph, w / 2f, h / 2f, w * .56f, WHITE);
            }
        };
        card.addView(thumb, thumbSize, thumbSize);

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(ctx, 13), 0, dp(ctx, 8), 0);

        TextView title = new TextView(ctx);
        title.setText(row.label);
        title.setTypeface(black);
        title.setTextSize(duo ? 15f : 15.5f);
        title.setTextColor(ink);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title, -1, -2);

        if (row.subtitle != null && !row.subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(row.subtitle);
            sub.setTypeface(body);
            sub.setTextSize(12f);
            sub.setTextColor(soft);
            if (item == null)
                sub.setMaxLines(2);
            else
                sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setPadding(0, dp(ctx, 2), 0, 0);
            texts.addView(sub, -1, -2);
        }
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

        if (item != null) {
            TextView sysPill = new TextView(ctx);
            sysPill.setText(shortCode(item.rom.system));
            sysPill.setTypeface(black);
            sysPill.setTextSize(10.5f);
            sysPill.setTextColor(WHITE);
            sysPill.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
            sysPill.setBackground(round(ctx, systemColor(item.rom.system), 8, 0, 0));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
            sp.rightMargin = dp(ctx, 8);
            card.addView(sysPill, sp);

            TextView chev = new TextView(ctx);
            chev.setText(expanded ? "▴" : "▾");
            chev.setTypeface(black);
            chev.setTextSize(14f);
            chev.setTextColor(expanded ? SEA : (hot ? tint : soft));
            card.addView(chev, -2, -2);
        } else {
            TextView chev = new TextView(ctx);
            chev.setText("›");
            chev.setTypeface(black);
            chev.setTextSize(17f);
            chev.setTextColor(hot ? tint : soft);
            card.addView(chev, -2, -2);
        }
        return card;
    }

    Item selectedItem(int rowIdx) {
        if (rowIdx >= 0 && rowIdx < rows.size() && rows.get(rowIdx).item != null)
            return rows.get(rowIdx).item;
        for (Row r : rows)
            if (r.item != null)
                return r.item;
        return null;
    }

    /** Renders Duo's rich top-screen Bibliotheek showcase with poster, console logo, rating, genre & screenshots. */
    void drawTopCard(Canvas c, float w, float h, int rowIdx, Showcase.HitMap hits) {
        Item it = selectedItem(rowIdx);
        Game g = it != null ? it.resolved : null;
        Showcase.backdrop(c, g, w, h, false);
        Showcase.drawTopBar(c, m, w, TITLE, null, hits);

        if (it == null) {
            float cx = w * .5f, cy = h * .50f;
            c.drawCircle(cx, cy - 34, 34, fill(surface));
            stroke(c, new RectF(cx - 34, cy - 68, cx + 34, cy), 34, 1.5f, border);
            icon(c, "library", cx, cy - 34, 34, tint);
            text(c, scanning ? "Bibliotheek scannen…" : "Je game-bibliotheek",
                    cx, cy + 20, 24, w * .76f, ink, display, true);
            text(c, hasAnyRomFolder()
                            ? "Alle spellen in je ROM-mappen staan hier overzichtelijk — direct te beheren of verwijderen."
                            : "Kies eerst je ROM-map om al je geïnstalleerde spellen hier te zien en beheren.",
                    cx, cy + 50, 13.5f, w * .76f, soft, body, true);
            return;
        }
        ensureDetails(it);

        // Right half: BIG framed Game Poster / Box Art on ambient bokeh stage (tappable -> Lightbox!)
        float boxW = w * .43f;
        float nx = w * .755f, ny = h * .525f;
        RectF frame = new RectF(nx - boxW / 2, h * .175f, nx + boxW / 2, h * .855f);
        if (g != null && !g.picture.isEmpty() && Media.get(g) == null)
            Media.load(m, g);
        Bitmap img = g != null ? Media.get(g) : null;
        if (img != null) {
            RectF photo = fit(img, frame);
            RectF outer = new RectF(photo);
            outer.inset(-7, -7);
            shadow(c, outer, 18, 5.5f, night ? 0x88000000 : 0x3c1c2434);
            c.drawRoundRect(outer, 18, 18, fill(surface));
            stroke(c, outer, 18, 1.4f, night ? 0x38ffffff : border);
            Path clip = new Path();
            clip.addRoundRect(photo, 11, 11, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            int al = Media.alpha(g);
            Paint imgP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            imgP.setAlpha(al);
            c.drawBitmap(img, null, photo, imgP);
            c.drawRect(photo.left, photo.top, photo.right, photo.top + photo.height() * .16f,
                    gradient(0, photo.top, 0, photo.top + photo.height() * .16f, 0x22ffffff, 0x00ffffff));
            c.restore();
            if (hits != null) {
                hits.cover.set(outer);
                hits.coverUrl = g.picture == null ? "" : g.picture;
            }
            if (Motion.enabled() && al < 255)
                m.invalidateTop(true);
        } else {
            shadow(c, frame, 20, 4f, night ? 0x60000000 : 0x261c2434);
            c.drawRoundRect(frame, 20, 20, fill(surface));
            stroke(c, frame, 20, 1.4f, border);
            if (!ConsoleIcons.draw(c, it.rom.system, nx, ny - 14, Math.min(boxW * .52f, h * .38f)))
                cartridge(c, it.rom.system, nx, ny - 14, Math.min(boxW * .44f, h * .34f));
            text(c, enriching ? "Poster ophalen…" : Systems.label(it.rom.system),
                    nx, ny + h * .22f, 13.5f, boxW - 22, soft, bold, true);
        }

        // Left half: Console hardware logo + Console pill + Installed pill + Title + Chips + Screenshots + Info Card
        float lx = w * .046f, lw = w * .465f, y = h * .182f;
        float xCur = lx;
        int sysCol = systemColor(it.rom.system);
        if (ConsoleIcons.get(it.rom.system) != null) {
            RectF plate = new RectF(xCur, y - 12f, xCur + 24f, y + 12f);
            c.drawRoundRect(plate, 8, 8, fill(night ? mix(0xff1e273c, sysCol, .26f) : mix(WHITE, sysCol, .10f)));
            stroke(c, plate, 8, 1f, mix(sysCol, WHITE, .25f));
            ConsoleIcons.draw(c, it.rom.system, plate.centerX(), plate.centerY(), 18f);
            xCur += 29f;
        }
        float maxChipR = lx + lw;
        xCur += Showcase.drawChip(c, Systems.label(it.rom.system), xCur, y, 23,
                Math.max(48f, maxChipR - xCur), sysCol, 0, WHITE, black, false) + 6f;
        if (xCur + 64f <= maxChipR) {
            xCur += Showcase.drawChip(c, "✓ Geïnstalleerd", xCur, y, 23, maxChipR - xCur,
                    night ? 0xff132a22 : 0xffe6f7f0, 0, night ? 0xff34d399 : OK, black, false) + 6f;
        }
        String countBadge = allItems.size() + (allItems.size() == 1 ? " spel" : " spellen");
        if (xCur + 52f <= maxChipR) {
            Showcase.drawChip(c, countBadge, xCur, y, 22, maxChipR - xCur,
                    night ? 0xff1b2438 : button, border, soft, bold, false);
        }
        y += 19f;

        android.text.TextPaint tp = new android.text.TextPaint(1);
        tp.setTypeface(display);
        tp.setColor(ink);
        tp.setTextSize(23.5f);
        android.text.StaticLayout tl = android.text.StaticLayout.Builder
                .obtain(it.title, 0, it.title.length(), tp, Math.max(1, (int) lw))
                .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
        c.save();
        c.translate(lx, y);
        tl.draw(c);
        c.restore();
        y += tl.getHeight() + 8f;

        // Rating ★, Size, Format, Genre & Release Date chips
        BlueRoms.Details bd = g != null && g.blue != null ? g.blue.details : null;
        String rawScore = g != null && g.blue != null
                ? (bd != null && !bd.score.isEmpty() ? bd.score : g.blue.score) : "";
        String score = formatBadgeScore(rawScore);
        String szText = it.rom.size > 0 ? Main.size(it.rom.size).replaceFirst("^[\\s·]+", "") : "";
        String extTag = !it.rom.isFolder && it.rom.name.contains(".")
                ? Systems.ext(it.rom.name).toUpperCase(Locale.ROOT) : "";
        float mx = lx;
        if (!score.isEmpty()) {
            mx += Showcase.drawChip(c, score, mx, y + 10, 21,
                    night ? 0xff3a2c12 : 0xfffef3c7, night ? 0xffb45309 : GOLD,
                    night ? 0xfffcd34d : 0xff92400e, pixel, true) + 6f;
        }
        if (!szText.isEmpty() && mx + 52f < lx + lw) {
            mx += Showcase.drawChip(c, szText, mx, y + 10, 21,
                    button, border, ink, bold, false) + 6f;
        }
        if (!extTag.isEmpty() && extTag.length() <= 4 && mx + 42f < lx + lw) {
            mx += Showcase.drawChip(c, extTag, mx, y + 10, 21,
                    surface, border, soft, pixel, false) + 6f;
        }
        if (mx > lx)
            y += 26f;

        String genre = g != null ? Main.genreOf(g) : "";
        String rawDate = bd != null && !bd.date.isEmpty() ? bd.date
                : (g != null && g.blue != null && g.blue.date != null ? g.blue.date : "");
        String dateLbl = BlueRoms.formatDate(rawDate);
        String metaLine = (genre.isEmpty() ? "" : genre)
                + (!genre.isEmpty() && !dateLbl.isEmpty() ? "  ·  " : "")
                + dateLbl;
        if (!metaLine.isEmpty()) {
            text(c, metaLine, lx, y + 7, 12.0f, lw, soft, bold, false);
            y += 19f;
        }

        // Tappable gameplay screenshots preview strip when available from BlueRoms metadata!
        if (bd != null && !bd.screenshots.isEmpty() && y < h * .60f) {
            List<String> shots = bd.screenshots;
            int nShots = Math.min(3, shots.size());
            float gap = 6f;
            float tw = (lw - gap * 2f) / 3f;
            float th = Math.min(tw * .60f, 52f);
            for (int si = 0; si < nShots; si++) {
                String u = shots.get(si);
                RectF sr = new RectF(lx + si * (tw + gap), y, lx + si * (tw + gap) + tw, y + th);
                if (hits != null) {
                    hits.shotRects.add(new RectF(sr));
                    hits.shotUrls.add(u);
                }
                c.drawRoundRect(sr, 8, 8, fill(night ? 0xff141b2b : 0xffdcd6c8));
                Bitmap sb = Media.getUrl(u);
                if (sb != null) {
                    c.save();
                    Path sp = new Path();
                    sp.addRoundRect(sr, 8, 8, Path.Direction.CW);
                    c.clipPath(sp);
                    c.drawBitmap(sb, null, fillCrop(sb, sr), new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
                    c.restore();
                } else {
                    if (Media.loadingUrl(u))
                        shimmer(c, sr);
                    else
                        Media.loadUrl(m, u, this::refreshTopScreen);
                }
                stroke(c, sr, 8, 1f, night ? 0x33ffffff : border);
            }
            y += th + 8f;
        } else {
            y += 4f;
        }

        // Frosted Specs Panel (Bestand, Map, Emulator/Tip)
        RectF infoCard = new RectF(lx, y, lx + lw, h * .91f);
        if (infoCard.height() >= 48f) {
            c.drawRoundRect(infoCard, 15, 15, fill(surface));
            stroke(c, infoCard, 15, 1.2f, border);
            float ix = infoCard.left + 13f, iw = infoCard.width() - 26f, iy = infoCard.top + 16f;
            String tipVal = bd != null && !bd.emulator.isEmpty()
                    ? bd.emulator : "A = opties of verwijderen";
            String[][] specs = {
                {"Bestand", it.rom.name},
                {"Map", it.rom.folder.isEmpty() ? Systems.path(m.prefs, it.rom.system) : it.rom.folder},
                {bd != null && !bd.emulator.isEmpty() ? "Emulator" : "Tip", tipVal}
            };
            float rowGap = Math.max(15f, Math.min(21f, (infoCard.bottom - 9f - iy) / specs.length));
            for (String[] sp : specs) {
                if (iy > infoCard.bottom - 8f)
                    break;
                text(c, sp[0], ix, iy, 10.8f, 66f, soft, bold, false);
                text(c, sp[1], ix + 70f, iy, 11.3f, iw - 70f,
                        "Tip".equals(sp[0]) ? tint : ink, black, false);
                iy += rowGap;
            }
        }
    }
}
