package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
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
    /** Games of which a question failed: not asked again for a while, so the next games get their turn. */
    private static final int MAX_LATER = 512;
    private static final Map<String, Long> later = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long LATER_MS = 5L * 60L * 1000L;

    private static void putLater(String key, long untilMs) {
        if (key == null || key.isEmpty())
            return;
        if (later.size() >= MAX_LATER && !later.containsKey(key)) {
            long now = System.currentTimeMillis();
            later.entrySet().removeIf(e -> e.getValue() <= now);
            if (later.size() >= MAX_LATER) {
                List<Map.Entry<String, Long>> entries = new ArrayList<>(later.entrySet());
                entries.sort(Comparator.comparingLong(Map.Entry::getValue));
                int drop = entries.size() - (MAX_LATER * 3 / 4);
                for (int i = 0; i < drop && i < entries.size(); i++)
                    later.remove(entries.get(i).getKey());
            }
        }
        later.put(key, untilMs);
    }

    static final class Item {
        final String id;
        final OwnedRoms.Entry rom;
        String title;
        Game resolved;
        String sourceLabel;
        /** The size in words; a thousand of these take too long to make with every tap. */
        final String maat;
        final List<Addons.LocalFile> addons;
        final int updateCount, dlcCount;
        final long addonsBytes;

        Item(OwnedRoms.Entry rom, String title, Game resolved, String sourceLabel) {
            this(rom, title, resolved, sourceLabel, Collections.emptyList());
        }

        Item(OwnedRoms.Entry rom, String title, Game resolved, String sourceLabel, List<Addons.LocalFile> addons) {
            this.rom = rom;
            this.id = !rom.docId.isEmpty() ? rom.docId : (rom.system + "|" + rom.name);
            this.title = title;
            this.resolved = resolved;
            this.sourceLabel = sourceLabel == null ? "" : sourceLabel;
            maat = maat(rom.size);
            this.addons = addons == null || addons.isEmpty()
                    ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(addons));
            int u = 0, d = 0;
            long ab = 0L;
            for (Addons.LocalFile af : this.addons) {
                if (Addons.UPDATE.equals(af.kind)) u++;
                else if (Addons.DLC.equals(af.kind)) d++;
                ab += Math.max(0L, af.size);
            }
            this.updateCount = u;
            this.dlcCount = d;
            this.addonsBytes = ab;
        }
    }

    static final class Row {
        final Item item;
        final boolean child;
        final String actionId;
        final String label;
        final String subtitle;

        Row(Item item, boolean child, String actionId, String label, String subtitle) {
            this.item = item;
            this.child = child;
            this.actionId = actionId;
            this.label = label;
            this.subtitle = subtitle;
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
    final List<OwnedRoms.DuplicateGroup> duplicateGroups = new ArrayList<>();
    final List<Addons.LocalFile> unmatchedAddons = new ArrayList<>();
    final Set<String> detailsRequested = new HashSet<>();
    String systemFilter = "Alles";
    String expandedId = null;
    /** The game he came for from its own page, until its row is found. */
    Game doel;
    /** That row, until he opens or closes something: when the file turns out to be gone he is told so. */
    private String gekomenVoor;
    /** What the list was made of, to see whether a new scan brought anything. */
    private List<OwnedRoms.Entry> getoond = Collections.emptyList();
    /** The row that led to the page he comes back from; it may stand somewhere else by now. */
    private Row vanaf;
    private Addons.ScanResult getoondeAddons;
    int sortMode = 0;
    boolean scanning = false;
    boolean enriching = false;
    int scanGen = 0;
    AlertDialog dialog;
    BaseAdapter adapter;

    Library(Main owner) {
        m = owner;
        sortMode = Math.max(0, Math.min(SORT_LABELS.length - 1, m.prefs.getInt("libSort", 0)));
    }

    void cycleSort() {
        kiesVolgorde((sortMode + 1) % SORT_LABELS.length);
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
    /** From the page of a game: the list opens at that game. What he wants with it is up to him, so its row stays folded. */
    static void open(Main m, Game spel) {
        Library mgr = new Library(m);
        mgr.doel = spel;
        m.libraryMgr = mgr;
        m.nav.vanSpel = true;
        mgr.show();
    }
    /** The same page once more, after a page that lay over it. */
    private void heropen() {
        Library mgr = new Library(m);
        mgr.systemFilter = systemFilter;
        mgr.expandedId = expandedId;
        mgr.gekomenVoor = gekomenVoor;
        mgr.doel = doel;
        Nav.Page p = m.nav.restoring;
        if (p != null && p.row >= 0 && p.row < rows.size())
            mgr.vanaf = rows.get(p.row);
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
        klap(expandedId, false);
        m.playSfx(SoundEngine.BACK);
        return true;
    }
    /** Folds the row of this game open or shut; the row itself stays where he sees it. */
    private void klap(String id, boolean open) {
        Remote onder = onderlijst();
        ListView lijst = onder != null ? onder.choices : dialog == null ? null : dialog.getListView();
        View rij = lijst == null ? null : lijst.getChildAt(kop(id) - lijst.getFirstVisiblePosition());
        int top = rij == null ? 0 : rij.getTop(), hoog = rij == null ? 0 : rij.getHeight();
        SoloPage pagina = onder == null ? SoloPage.get(dialog) : null;
        if (pagina != null)
            pagina.listGlide.cancel();
        expandedId = open ? id : null;
        rebuildRows();
        int kop = Math.max(0, kop(id)), knop = open ? eersteKnop(kop) : kop;
        syncSelection(knop);
        // the rows have other numbers now, and only stand in their new places after the layout
        Runnable groep = () -> {
            if (!visible() || onderlijst() != onder)
                return;
            if (open && id.equals(expandedId))
                BiebRij.toonGroep(m, dialog, kop(id), onder(kop(id)));
            else if (!open && onder != null && expandedId == null && m.option == knop)
                onder.jumpTo(knop);
        };
        if (rij == null) {
            groep.run();
            return;
        }
        if (onder == null) {
            // a row that had half gone past an edge is whole again now that he chooses it
            top = Math.max(lijst.getPaddingTop(), Math.min(top, lijst.getHeight() - lijst.getPaddingBottom() - hoog));
            float een = BiebRij.eenheid(m);
            int y = top - lijst.getPaddingTop()
                    + (knop == kop ? 0 : hoog + lijst.getDividerHeight() + Math.round((knop - kop - 1) * KNOP_HOOG * een));
            lijst.setSelectionFromTop(knop, Math.min(y, lijst.getHeight() - Math.round(KNOP_HOOG * een)));
        }
        Sheets.blijf(lijst, kop, top, groep);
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
        kiesSysteem(ring.get(Math.floorMod(cur + delta, ring.size())));
    }

    // ---- Persistent local metadata cache (title, poster cover, score, genre, date, emulator, screenshots) ----

    private static synchronized JSONObject getMetaEntry(String key) {
        if (memMetaCache == null || key == null || key.isEmpty())
            return null;
        return memMetaCache.optJSONObject(key);
    }

    static synchronized JSONObject loadMetaCache(Context app) {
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
        later.clear();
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

    private static boolean metaVers;
    private static synchronized void saveMetaEntry(Context app, String key, JSONObject entry) {
        zetMeta(app, key, entry);
        schrijfMeta(app);
    }
    /** Keeps one entry in memory; schrijfMeta() puts it on disk. */
    private static synchronized void zetMeta(Context app, String key, JSONObject entry) {
        if (app == null || key == null || key.isEmpty() || entry == null)
            return;
        try {
            JSONObject all = loadMetaCache(app);
            all.put(key, entry);
            // Bound cache cleanly to 600 entries max: evict misses first, then oldest timestamps
            if (all.length() > 600) {
                int drop = all.length() - 550;
                List<String> keys = new ArrayList<>(all.length());
                Iterator<String> it = all.keys();
                while (it.hasNext())
                    keys.add(it.next());
                keys.sort((a, b) -> {
                    JSONObject oa = all.optJSONObject(a), ob = all.optJSONObject(b);
                    boolean ma = oa != null && oa.optBoolean("miss", false);
                    boolean mb = ob != null && ob.optBoolean("miss", false);
                    if (ma != mb)
                        return ma ? -1 : 1;
                    long ta = oa == null ? 0L : oa.optLong("ts", 0L);
                    long tb = ob == null ? 0L : ob.optLong("ts", 0L);
                    return Long.compare(ta, tb);
                });
                for (int i = 0; i < drop && i < keys.size(); i++)
                    all.remove(keys.get(i));
            }
            metaVers = true;
        } catch (Exception ignored) {
        }
    }
    private static synchronized void schrijfMeta(Context app) {
        if (app == null || !metaVers)
            return;
        metaVers = false;
        try {
            JSONObject all = loadMetaCache(app);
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
            BlueRoms.Details d = Fotos.van(g);
            String pic = Media.coverUrl(g);
            o.put("title", g.title == null ? "" : g.title);
            o.put("picture", pic == null ? "" : pic);
            o.put("source", g.source == null ? "" : g.source);
            o.put("ts", System.currentTimeMillis());
            String score = d != null && !d.score.isEmpty() ? d.score
                    : g.blue != null && g.blue.score != null ? g.blue.score : "";
            String date = d != null && !d.date.isEmpty() ? d.date
                    : g.blue != null && g.blue.date != null ? g.blue.date : "";
            String genre = d != null && !d.genre.isEmpty() ? d.genre : Main.genreOf(g);
            if (!score.isEmpty())
                o.put("score", score);
            if (!date.isEmpty())
                o.put("date", date);
            if (!genre.isEmpty())
                o.put("genre", genre);
            if (g.blue != null) {
                if (g.blue.identity != null && !g.blue.identity.isEmpty())
                    o.put("blueId", g.blue.identity);
                if (g.blue.download != null && !g.blue.download.isEmpty())
                    o.put("blueDl", g.blue.download);
            }
            if (d != null) {
                if (!d.developer.isEmpty())
                    o.put("developer", d.developer);
                if (!d.publisher.isEmpty())
                    o.put("publisher", d.publisher);
                if (!d.overview.isEmpty())
                    o.put("overview", d.overview);
                if (!d.thema.isEmpty())
                    o.put("thema", d.thema);
                if (!d.emulator.isEmpty())
                    o.put("emulator", d.emulator);
                if (!d.screenshots.isEmpty()) {
                    JSONArray shots = new JSONArray();
                    for (int i = 0; i < Math.min(6, d.screenshots.size()); i++)
                        shots.put(d.screenshots.get(i));
                    o.put("fotos", shots);
                }
                if (!d.covers.isEmpty()) {
                    JSONArray covers = new JSONArray();
                    for (int i = 0; i < Math.min(4, d.covers.size()); i++)
                        covers.put(d.covers.get(i));
                    o.put("covers", covers);
                }
                if (!d.soort.isEmpty()) {
                    JSONObject soort = new JSONObject();
                    for (Map.Entry<String, String> se : d.soort.entrySet())
                        if (se.getKey() != null && se.getValue() != null)
                            soort.put(se.getKey(), se.getValue());
                    if (soort.length() > 0)
                        o.put("soort", soort);
                }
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
        String dev = o.optString("developer", "");
        String pub = o.optString("publisher", "");
        String overview = o.optString("overview", "");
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
        g.genre = genre;
        if (!dev.isEmpty())
            g.author = dev;
        List<String> shots = new ArrayList<>();
        JSONArray sa = o.optJSONArray("fotos");
        if (sa != null)
            for (int i = 0; i < sa.length(); i++) {
                String u = sa.optString(i, "");
                if (!u.isEmpty())
                    shots.add(u);
            }
        List<String> covers = new ArrayList<>();
        JSONArray ca = o.optJSONArray("covers");
        if (ca != null)
            for (int i = 0; i < ca.length(); i++) {
                String u = ca.optString(i, "");
                if (!u.isEmpty())
                    covers.add(u);
            }
        if (covers.isEmpty() && !pic.isEmpty())
            covers.add(pic);
        boolean hasDetails = !genre.isEmpty() || !dev.isEmpty() || !pub.isEmpty()
                || !emulator.isEmpty() || !overview.isEmpty() || !shots.isEmpty();
        BlueRoms.Details d = null;
        if (hasDetails) {
            d = new BlueRoms.Details(genre, dev, pub, score, date, blueDl,
                    "", "", "", "", emulator, rom.size,
                    Collections.emptyList(), covers, shots, Collections.emptyList());
            d.overview = overview;
            d.thema = o.optString("thema", "");
            JSONObject so = o.optJSONObject("soort");
            if (so != null) {
                Iterator<String> sk = so.keys();
                while (sk.hasNext()) {
                    String key = sk.next();
                    String val = so.optString(key, "");
                    if (!key.isEmpty() && !val.isEmpty())
                        d.soort.put(key, val);
                }
            }
            BlueRoms.Details prev = Fotos.van(g);
            if (prev == null || !d.screenshots.isEmpty() || !d.developer.isEmpty()
                    || (prev.screenshots.isEmpty() && prev.developer.isEmpty()))
                Fotos.bewaar(g, d);
        }
        if (!blueId.isEmpty()) {
            BlueRoms.Offer bo = new BlueRoms.Offer(g.title, rom.system, blueDl, blueId, pic, date, score, rom.size);
            bo.details = d;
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
            if (w.length() >= 2 && !w.equals("the") && !w.equals("and") && !w.equals("of") && !w.equals("version"))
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
            if (LaunchBoxMeta.HACK_OR_EXTRA.matcher(cand.title).find()
                    && !LaunchBoxMeta.HACK_OR_EXTRA.matcher(romName).find())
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
                // a word more or less is a matter of spelling; "Blue" against "White" is another game
                if (shared < Math.min(wantWords.size(), candWords.size()))
                    continue;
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

    /** The store by title key, made once for a whole scan: a thousand files times a long list takes seconds. */
    private static void opSleutel(Map<String, Game> uit, Collection<Game> spellen, Set<String> consoles) {
        for (Game g : spellen)
            if (consoles.contains(g.system))
                uit.putIfAbsent(OwnedRoms.key(g.system, g.title), g);
    }
    private Game resolveGame(OwnedRoms.Entry rom, Map<String, Game> winkel, Map<String, Game> kopie,
            Map<String, JSONObject> historyMeta) {
        String k = rom.sleutel();
        // 1. Live store rows / feeds (richest live object when it has cover or BlueRoms metadata)
        Game live = k.isEmpty() ? null : winkel.get(k);
        JSONObject diskEntry = getMetaEntry(k);
        if (live != null && (!live.picture.isEmpty() || diskEntry == null || diskEntry.optString("picture", "").isEmpty()))
            return live;
        // 2. Persistent Bibliotheek metadata cache (BEFORE stripped m.copies offline snapshots!)
        if (diskEntry != null) {
            Game cached = deserializeMeta(rom, diskEntry);
            if (cached != null)
                return cached;
        }
        if (live != null)
            return live;
        // 3. Persisted DuoShop download history metadata
        JSONObject hist = !k.isEmpty() ? historyMeta.get(k) : null;
        if (hist != null) {
            Game fromHist = deserializeMeta(rom, hist);
            if (fromHist != null)
                return fromHist;
        }
        // 4. Fallback to stripped offline catalogue titles (if no richer metadata exists yet)
        Game bewaard = k.isEmpty() ? null : kopie.get(k);
        if (bewaard != null)
            return bewaard;
        Game plain = new Game(rom.displayTitle(), rom.system, "Op opslag");
        plain.file = rom.name;
        plain.bytes = rom.size;
        return plain;
    }

    private void populateFromScan(List<OwnedRoms.Entry> scanned, Addons.ScanResult addonScan) {
        allItems.clear();
        availableSystems.clear();
        unmatchedAddons.clear();
        Addons.ScanResult scanAddons = addonScan != null ? addonScan : Addons.ScanResult.EMPTY;
        Set<String> matchedAddonIds = new HashSet<>();
        Set<String> sysSet = new LinkedHashSet<>();
        Map<String, JSONObject> histMeta = loadHistoryMeta();
        for (OwnedRoms.Entry rom : scanned)
            sysSet.add(rom.system);
        Map<String, Game> winkel = new HashMap<>(), kopie = new HashMap<>();
        List<Game> eerste = new ArrayList<>();
        for (Catalog.Group grp : m.rows)
            eerste.add(grp.first());
        opSleutel(winkel, eerste, sysSet);
        for (List<Game> feed : m.feeds.values())
            opSleutel(winkel, feed, sysSet);
        for (Offline off : m.copies.values())
            opSleutel(kopie, off.games, sysSet);
        int hoezen = 0;
        for (OwnedRoms.Entry rom : scanned) {
            Game resolved = resolveGame(rom, winkel, kopie, histMeta);
            String title = resolved != null && !resolved.title.isEmpty()
                    ? Scene.displayTitle(resolved) : rom.displayTitle();
            String src = resolved != null ? resolved.source : "";
            // the first pages at once, the others when their row comes into view
            if (resolved != null && !resolved.picture.isEmpty() && hoezen++ < 20)
                Media.load(m, resolved);
            List<Addons.LocalFile> gameAddons = scanAddons.forGame(rom.system, title, rom.name);
            for (Addons.LocalFile af : gameAddons)
                matchedAddonIds.add(af.docId);
            allItems.add(new Item(rom, title, resolved, src, gameAddons));
        }
        for (Addons.LocalFile af : scanAddons.all) {
            if (!matchedAddonIds.contains(af.docId) && af.canDelete())
                unmatchedAddons.add(af);
        }
        // only new files can bring new sets of discs or duplicates; opening a row or sorting cannot
        missingPlaylists.clear();
        missingPlaylists.addAll(Playlists.findMissingSets(scanned));
        duplicateGroups.clear();
        for (OwnedRoms.DuplicateGroup dg : OwnedRoms.findDuplicates(scanned, RegionPref.current(m.prefs))) {
            boolean hasDeletable = false;
            for (OwnedRoms.Entry de : dg.entries) {
                if (de != dg.keep && de.canDelete()) {
                    hasDeletable = true;
                    break;
                }
            }
            if (hasDeletable)
                duplicateGroups.add(dg);
        }
        availableSystems.addAll(sysSet);
        if (!"Alles".equals(systemFilter) && !sysSet.contains(systemFilter))
            systemFilter = "Alles";
    }

    private static final class LookupResult {
        final Game game;
        final boolean confirmedMiss, failed;
        LookupResult(Game game, boolean confirmedMiss) {
            this(game, confirmedMiss, false);
        }
        LookupResult(Game game, boolean confirmedMiss, boolean failed) {
            this.game = game;
            this.confirmedMiss = confirmedMiss;
            this.failed = failed;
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
                        zetMeta(app, k, serializeMeta(matched));
                        m.ui.post(new Runnable() {
                            @Override
                            public void run() {
                                if (Main.live != m || !visible() || gen != scanGen)
                                    return;
                                if (BiebRij.vinger()) {
                                    m.ui.postDelayed(this, 120);
                                    return;
                                }
                                Item nu = item(it.id);
                                if (nu == null)
                                    return;
                                nu.resolved = matched;
                                nu.title = Scene.displayTitle(matched);
                                nu.sourceLabel = matched.source == null ? "" : matched.source;
                                if (!matched.picture.isEmpty())
                                    Media.load(m, matched);
                                rebuildRows();
                            }
                        });
                    } else if (res.failed) {
                        putLater(k, System.currentTimeMillis() + LATER_MS);
                    } else if (res.confirmedMiss) {
                        JSONObject miss = new JSONObject();
                        try {
                            miss.put("miss", true);
                            miss.put("ts", System.currentTimeMillis());
                        } catch (Exception ignored) {
                        }
                        zetMeta(app, k, miss);
                    }
                    try {
                        Thread.sleep(160L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            } finally {
                // once for the whole round, also when the page closed halfway
                schrijfMeta(app);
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
        if (k.isEmpty() || later.getOrDefault(k, 0L) > now)
            return false;
        JSONObject prev = getMetaEntry(k);
        if (prev != null && now - prev.optLong("ts", 0L) < MISS_TTL_MS)
            return false;
        return true;
    }

    /** A source that is switched off under Bronnen never hears the titles of the user's own files. */
    private boolean bronAan(String type) {
        return m.prefs.getBoolean("on." + RomSources.id(type), true);
    }

    private LookupResult lookupRemoteMeta(OwnedRoms.Entry rom) {
        String q = BlueRoms.query(rom.displayTitle());
        if (q.length() < 2)
            return new LookupResult(null, true);
        boolean anyReachable = false, failed = false;
        // 1. BlueRoms (curated covers, scores, dates, emulator tips & screenshots)
        if (BlueRoms.supported(rom.system) && bronAan(RomSources.BLUEROMS)) {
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
                failed = true;
            }
        }
        // 2. LaunchBox GamesDB (100% free, zero API key, 75+ consoles: HD boxart, screenshots, rating, genre, dev, pub, overview!)
        if (m.net.transport == Net.HTTPS && LaunchBoxMeta.supported(rom.system)) {
            Context app = m.getApplicationContext();
            int regPref = RegionPref.current(m.prefs);
            String tk = OwnedRoms.titleKey(rom.displayTitle());
            String lbKey = tk.isEmpty() ? "" : rom.system + " " + tk;
            BlueRoms.Details lb = lbKey.isEmpty() ? null : LaunchBoxMeta.getCached(app, lbKey, regPref);
            if (lb != null) {
                anyReachable = true;
            } else if (lbKey.isEmpty() || !LaunchBoxMeta.isCachedMiss(app, lbKey)) {
                try {
                    lb = LaunchBoxMeta.lookup(m.net, rom.system, rom.displayTitle(), regPref);
                    anyReachable = true;
                    if (!lbKey.isEmpty()) {
                        if (lb != null)
                            LaunchBoxMeta.putCached(app, lbKey, lb, regPref);
                        else
                            LaunchBoxMeta.putMiss(app, lbKey);
                    }
                } catch (Exception ignored) {
                    failed = true;
                    if (!lbKey.isEmpty())
                        lb = LaunchBoxMeta.getOud(app, lbKey);
                }
            } else {
                anyReachable = true;
            }
            if (lb != null && (!lb.covers.isEmpty() || !lb.screenshots.isEmpty() || !lb.genre.isEmpty())) {
                Game g = new Game(rom.displayTitle(), rom.system, LaunchBoxMeta.NAME);
                g.file = rom.name;
                g.bytes = rom.size;
                Fotos.applyMetaToGame(g, lb);
                if ((g.picture == null || g.picture.isEmpty()) && Guide.all.containsKey(rom.system)) {
                    String stem = OwnedRoms.stripExt(rom.name);
                    if (!stem.isEmpty()) {
                        try {
                            String thumbUrl = Guide.all.get(rom.system).thumbnail(stem);
                            Bitmap b = Media.fetchImage(Media.validate(thumbUrl));
                            if (b != null) {
                                b.prepareToDraw();
                                String uk = Media.urlKey(thumbUrl);
                                Media.recordLoaded(uk, b);
                                g.picture = thumbUrl;
                                Kleuren.meetVast(g, b);
                                try { Media.store(m, uk, b); } catch (Exception ignored) {}
                            }
                        } catch (Exception ignored) {}
                    }
                }
                Fotos.bewaar(g, lb);
                return new LookupResult(g, false);
            }
        }
        // 3. Direct No-Intro / Redump exact boxart via Libretro Thumbnails (instant, zero API call)
        Guide guide = Guide.all.get(rom.system);
        if (m.net.transport == Net.HTTPS && guide != null) {
            String stem = OwnedRoms.stripExt(rom.name);
            if (!stem.isEmpty()) {
                try {
                    String thumbUrl = guide.thumbnail(stem);
                    Bitmap b = Media.fetchImage(Media.validate(thumbUrl));
                    if (b != null) {
                        b.prepareToDraw();
                        String uk = Media.urlKey(thumbUrl);
                        Media.recordLoaded(uk, b);
                        Game g = new Game(rom.displayTitle(), rom.system, guide.brand());
                        g.file = rom.name;
                        g.bytes = rom.size;
                        g.picture = thumbUrl;
                        Kleuren.meetVast(g, b);
                        try {
                            Media.store(m, uk, b);
                        } catch (Exception ignored) {
                        }
                        return new LookupResult(g, false);
                    }
                } catch (Exception ignored) {
                }
            }
        }
        // 4. ROM source fallbacks (HexRom, ConsoleROMs, ROMSFUN, Retrostic, PS2 CHD)
        if (HexRom.supported(rom.system) && bronAan(RomSources.HEXROM)) {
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
                failed = true;
            }
        }
        if (ConsoleRoms.supported(rom.system) && bronAan(RomSources.CONSOLEROMS)) {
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
                failed = true;
            }
        }
        if (RomsFun.supported(rom.system) && bronAan(RomSources.ROMSFUN)) {
            try {
                List<Game> hits = RomSources.fetch(m.net, RomSources.ROMSFUN, q, rom.system, 1);
                anyReachable = true;
                Game hit = bestMatch(rom.system, rom.name, hits);
                if (hit != null) {
                    hit.file = rom.name;
                    if (hit.bytes <= 0)
                        hit.bytes = rom.size;
                    return new LookupResult(hit, false);
                }
            } catch (Exception ignored) {
                failed = true;
            }
        }
        if (Ps2Chd.supported(rom.system) && bronAan(RomSources.PS2CHD)) {
            try {
                List<Game> hits = Ps2Chd.fetch(m.net, q, rom.system, 1);
                anyReachable = true;
                Game hit = bestMatch(rom.system, rom.name, hits);
                if (hit != null) {
                    hit.file = rom.name;
                    if (hit.bytes <= 0)
                        hit.bytes = rom.size;
                    return new LookupResult(hit, false);
                }
            } catch (Exception ignored) {
                failed = true;
            }
        }
        if (Retrostic.supported(rom.system) && bronAan(RomSources.RETROSTIC)) {
            try {
                List<Game> hits = Retrostic.fetch(m.net, q, rom.system, 1);
                anyReachable = true;
                Game hit = bestMatch(rom.system, rom.name, hits);
                if (hit != null) {
                    hit.file = rom.name;
                    if (hit.bytes <= 0)
                        hit.bytes = rom.size;
                    return new LookupResult(hit, false);
                }
            } catch (Exception ignored) {
                failed = true;
            }
        }
        // Only cache a 24h miss when a source answered and no question failed
        return new LookupResult(null, anyReachable && !failed, failed);
    }

    /** Lazily loads full free details (genre, score, dev, pub, emulator tip & gameplay screenshots) for the highlighted game. */
    private void ensureDetails(Item it) {
        if (it == null || it.resolved == null)
            return;
        BlueRoms.Offer bo = it.resolved.blue;
        if (bo == null || bo.details != null || bo.identity == null || bo.identity.isEmpty()) {
            Fotos.zoek(m, it.resolved, () -> {
                String k = OwnedRoms.key(it.rom.system, it.rom.name);
                if (!k.isEmpty() && Fotos.van(it.resolved) != null) {
                    Context appCtx = m.getApplicationContext();
                    JSONObject snap = serializeMeta(it.resolved);
                    m.subPool.execute(() -> saveMetaEntry(appCtx, k, snap));
                }
                if (visible())
                    refreshTopScreen();
            });
            return;
        }
        if (!detailsRequested.add(bo.identity))
            return;
        Context app = m.getApplicationContext();
        String k = OwnedRoms.key(it.rom.system, it.rom.name);
        m.subPool.execute(() -> {
            try {
                BlueRoms.Details d = BlueRoms.details(m.net, bo);
                if (d != null) {
                    m.ui.post(() -> {
                        if (Main.live != m)
                            return;
                        BlueRoms.applyDetails(it.resolved, d);
                        Fotos.bewaar(it.resolved, d);
                        Item nu = item(it.id);
                        if (nu != null && nu != it && nu.resolved != null && nu.resolved != it.resolved
                                && nu.resolved.blue != null && bo.identity.equals(nu.resolved.blue.identity)) {
                            BlueRoms.applyDetails(nu.resolved, d);
                            Fotos.bewaar(nu.resolved, d);
                        }
                        if (it.resolved.picture != null && !it.resolved.picture.isEmpty()
                                && Media.get(it.resolved) == null)
                            Media.load(m, it.resolved);
                        if (!k.isEmpty()) {
                            JSONObject snap = serializeMeta(it.resolved);
                            m.subPool.execute(() -> saveMetaEntry(app, k, snap));
                        }
                        if (visible())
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
        // a round that is under way will do, unless he asks for a new one or waits for a game that may be newer
        if (!showToast && doel == null && m.voorraad.meelopen(() -> gescand(gen, false)))
            return;
        Context app = m.getApplicationContext();
        m.async(() -> {
            loadMetaCache(app);
            if (showToast)
                clearMissEntries(app);
            Voorraad.Ronde ronde = m.voorraad.lees(app, Transfer.prefs(app));
            m.ui.post(() -> {
                m.voorraad.neemRonde(ronde);
                gescand(gen, showToast);
            });
        });
    }
    /** All folders were read for this list. */
    private void gescand(int gen, boolean showToast) {
        if (Main.live != m || !visible() || gen != scanGen)
            return;
        if (BiebRij.vinger()) {
            m.ui.postDelayed(() -> gescand(gen, showToast), 120);
            return;
        }
        scanning = false;
        // nothing else in the folders: the rows that stand there are still right
        if (showToast || !metBewaard || getoond != m.voorraad.lijst() || getoondeAddons != m.ownedAddons)
            vul();
        rebuildRows();
        if (doel != null ? !naarDoel() : gekomenVoor != null && item(gekomenVoor) == null)
            nietGevonden();
        enrichMissingAsync();
        if (showToast)
            m.toast(getoond.size() == 1 ? "1 spel gevonden in je ROM-mappen"
                    : getoond.size() + " spellen gevonden in je ROM-mappen");
    }
    /** The row of this file now; a new scan makes new ones. */
    private Item item(String id) {
        for (Item it : allItems)
            if (it.id.equals(id))
                return it;
        return null;
    }
    /** The rows know the covers and names that were kept from before; right after the start these may still have to be read. */
    private boolean metBewaard;
    private static synchronized boolean bewaardGelezen() {
        return memMetaCache != null;
    }
    private void vul() {
        metBewaard = bewaardGelezen();
        getoond = m.voorraad.lijst();
        getoondeAddons = m.ownedAddons;
        populateFromScan(getoond, getoondeAddons);
    }
    /** The ROM folders were read somewhere else: an open list takes over what is new, and the choice stays on its row. */
    void vernieuwd() {
        if (!visible())
            return;
        if (BiebRij.vinger()) {
            m.ui.postDelayed(this::vernieuwd, 120);
            return;
        }
        if (getoond != m.voorraad.lijst() || getoondeAddons != m.ownedAddons)
            vul();
        else if (bijwerken() == bijgewerkt)
            return;
        rebuildRows();
        if (doel != null)
            naarDoel();
    }
    /** True while something he expects is not in the list yet. */
    private boolean bijwerken() {
        return doel != null || m.voorraad.wacht();
    }
    /** What the rows on the screen say about that. */
    private boolean bijgewerkt;

    /** The file of the game he came for: the one its receipt names, else the one the shop recognises. */
    private Item zoekDoel() {
        Set<String> bon = OwnedRoms.bonBestanden(m.prefs.getString("local:" + doel.key(), ""));
        for (Item it : allItems)
            if (OwnedRoms.hoortBij(it.rom, bon))
                return it;
        OwnedRoms.Entry eigen = m.ownedFile(doel);
        for (Item it : allItems)
            if (eigen != null && (it.rom == eigen || !eigen.docId.isEmpty() && eigen.docId.equals(it.rom.docId)))
                return it;
        return null;
    }
    /** Chooses the row of that game when it is there; an open page goes to it. */
    private boolean naarDoel() {
        Item it = zoekDoel();
        if (it == null)
            return false;
        doel = null;
        gekomenVoor = it.id;
        if (!"Alles".equals(systemFilter) && !systemFilter.equals(it.rom.system))
            systemFilter = "Alles";
        rebuildRows();
        if (adapter != null)
            land(kop(it.id));
        return true;
    }
    /** The open list goes to this row, and that comes to rest in the middle of the page. */
    private void land(int rij) {
        m.option = rij;
        if (m.nav.page != null)
            m.nav.page.row = rij;
        Remote onder = onderlijst();
        SoloPage solo = onder == null ? SoloPage.get(dialog) : null;
        if (onder != null)
            onder.land(rij);
        else if (solo != null)
            solo.land(rij);
        else if (dialog != null)
            Sheets.naarMidden(dialog.getListView(), rij);
        refreshTopScreen();
    }
    /** The list on the lower screen, when this page has one there. */
    private Remote onderlijst() {
        return m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote
                ? (Remote) m.second.getChildAt(0) : null;
    }
    private int kop(String id) {
        for (int i = 0; i < rows.size(); i++)
            if (!rows.get(i).child && rows.get(i).item != null && id.equals(rows.get(i).item.id))
                return i;
        return 0;
    }
    private int onder(int kop) {
        while (kop + 1 < rows.size() && rows.get(kop + 1).child)
            kop++;
        return kop;
    }
    /** The choice starts on a row that only opens a page, never on the one that deletes. */
    private int eersteKnop(int kop) {
        for (int i = kop + 1; i < rows.size() && rows.get(i).child; i++)
            if (!"delete_rom".equals(rows.get(i).actionId))
                return i;
        return kop;
    }
    /** All folders were read and it is not there: said at once, and the page of the game looks again as well. */
    private void nietGevonden() {
        doel = null;
        gekomenVoor = null;
        rebuildRows();
        m.toast("Dit spel staat niet meer in je ROM-mappen");
        m.refreshLocal();
    }

    private boolean hasAnyRomFolder() {
        if (m.prefs.contains("map." + Systems.ROOT))
            return true;
        for (String code : Systems.all)
            if (!Systems.UNKNOWN.equals(code) && m.prefs.contains("map." + code))
                return true;
        return false;
    }

    /** How many games a console has and how much room they take; counted when the rows are made. */
    private static final class Telling {
        int aantal;
        long groot;
    }
    private static final Telling GEEN = new Telling();
    private final Map<String, Telling> perSysteem = new HashMap<>();
    private Telling telling(String system) {
        Telling t = perSysteem.get(system);
        return t == null ? GEEN : t;
    }

    private List<Addons.LocalFile> filteredUnmatchedAddons() {
        if ("Alles".equals(systemFilter))
            return unmatchedAddons;
        List<Addons.LocalFile> out = new ArrayList<>();
        for (Addons.LocalFile af : unmatchedAddons)
            if (systemFilter.equals(af.system))
                out.add(af);
        return out;
    }

    static List<OwnedRoms.DuplicateGroup> voorConsole(List<OwnedRoms.DuplicateGroup> groups, String filter) {
        if ("Alles".equals(filter))
            return groups;
        List<OwnedRoms.DuplicateGroup> out = new ArrayList<>();
        for (OwnedRoms.DuplicateGroup dg : groups)
            if (filter.equals(dg.system))
                out.add(dg);
        return out;
    }

    private List<OwnedRoms.DuplicateGroup> filteredDuplicateGroups() {
        return voorConsole(duplicateGroups, systemFilter);
    }

    private void rebuildRows() {
        perSysteem.clear();
        for (Item it : allItems) {
            Telling t = perSysteem.computeIfAbsent(it.rom.system, k -> new Telling());
            t.aantal++;
            t.groot += Math.max(0, it.rom.size);
        }
        String prevItemId = null;
        String prevActionId = null;
        if (adapter != null && m.option >= 0 && m.option < rows.size()) {
            Row cur = rows.get(m.option);
            prevItemId = cur.item != null ? cur.item.id : null;
            prevActionId = cur.actionId;
        }
        // nothing to choose from until now, so the cursor has no place yet
        boolean leeg = rows.size() == 1 && ("scanning".equals(rows.get(0).actionId) || "empty".equals(rows.get(0).actionId));
        rows.clear();
        bijgewerkt = bijwerken();
        if (bijgewerkt && !allItems.isEmpty())
            rows.add(new Row(null, false, "scanning", "Bibliotheek wordt bijgewerkt…",
                    doel != null ? "Je ziet dit spel hier zo staan." : "Je nieuwe download komt er zo bij."));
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
                    toetsen() ? "L1 / R1 om per console te filteren" : "Tik om per console te filteren"));
        }
        if (shown.size() > 1) {
            rows.add(new Row(null, false, "cycle_sort",
                    "Sorteren   ·   " + SORT_LABELS[sortMode],
                    toetsen() ? "L3 · Console, Grootste eerst, A–Z of Nieuwste"
                            : "Console, Grootste eerst, A–Z of Nieuwste"));
        }
        if (!missingPlaylists.isEmpty()) {
            int n = missingPlaylists.size();
            rows.add(new Row(null, false, "make_m3u",
                    "Multi-disc .m3u maken   ·   " + n + (n == 1 ? " spel" : " spellen"),
                    "Bundelt losse Disc 1/2/3-bestanden automatisch voor Cocoon & ES-DE"));
        }
        List<OwnedRoms.DuplicateGroup> shownDups = filteredDuplicateGroups();
        if (!shownDups.isEmpty()) {
            int dn = shownDups.size();
            long reclaimBytes = 0L;
            for (OwnedRoms.DuplicateGroup dg : shownDups)
                reclaimBytes += dg.reclaimableBytes;
            String saveTag = reclaimBytes > 0L ? Main.maat(reclaimBytes) + " te besparen · " : "";
            rows.add(new Row(null, false, "clean_dups",
                    "Dubbele ROM's opruimen   ·   " + dn + (dn == 1 ? " spel" : " spellen"),
                    saveTag + "veilig per spel kiezen welke kopie weg mag"));
        }
        List<Addons.LocalFile> shownOrphans = filteredUnmatchedAddons();
        if (!shownOrphans.isEmpty()) {
            int an = shownOrphans.size();
            long ab = 0L;
            for (Addons.LocalFile af : shownOrphans)
                ab += af.size;
            String saveTag = ab > 0L ? Main.maat(ab) + " vrij te maken · " : "";
            rows.add(new Row(null, false, "clean_orphan_addons",
                    "Losse updates & DLC opruimen   ·   " + an,
                    saveTag + "na installatie in je emulator veilig te verwijderen"));
        }

        boolean expandedStillExists = false;
        for (Item it : shown) {
            if (it.id.equals(expandedId))
                expandedStillExists = true;
            BlueRoms.Details meta = it.resolved == null ? null : Fotos.van(it.resolved);
            String rawScore = meta != null && !meta.score.isEmpty() ? meta.score
                    : it.resolved != null && it.resolved.blue != null ? it.resolved.blue.score : "";
            String scoreTag = formatBadgeScore(rawScore);
            StringBuilder sub = new StringBuilder();
            if (!scoreTag.isEmpty())
                sub.append("★ ").append(scoreTag);
            if (it.rom.size > 0) {
                if (sub.length() > 0)
                    sub.append("  ·  ");
                sub.append(it.maat);
            }
            if (!it.rom.folder.isEmpty()) {
                if (sub.length() > 0)
                    sub.append("  ·  ");
                sub.append(it.rom.folder);
            }
            if (sub.length() == 0)
                sub.append(it.rom.name);
            rows.add(new Row(it, false, "toggle", it.title, sub.toString()));
            if (it.id.equals(expandedId))
                addItemActions(it);
        }
        if (!expandedStillExists)
            expandedId = null;

        if (allItems.isEmpty()) {
            if (scanning) {
                rows.add(new Row(null, false, "scanning", "Bibliotheek scannen…",
                        "Je ROM-mappen worden gecontroleerd op spellen."));
            } else if (!hasAnyRomFolder()) {
                rows.add(new Row(null, false, "pick_folder", "Kies eerst je ROM-map",
                        "Stel je ROM-map in om al je geïnstalleerde spellen hier te beheren."));
            } else {
                rows.add(new Row(null, false, "empty", "Nog geen spellen gevonden",
                        "Download spellen in de winkel — ze verschijnen hier automatisch!"));
            }
        }

        if (hasAnyRomFolder() && !scanning) {
            rows.add(new Row(null, false, "rescan",
                    "Bibliotheek opnieuw scannen",
                    "Ververst je ROM-mappen en spellen-metadata"));
        }

        int matchedRow = -1;
        if (adapter != null) {
            // where the chosen row stands on a single screen, before the rows are made again
            ListView solo = dialog == null || onderlijst() != null ? null : dialog.getListView();
            View stond = solo == null ? null : solo.getChildAt(m.option - solo.getFirstVisiblePosition());
            adapter.notifyDataSetChanged();
            int was = m.option;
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
                if (onderlijst() != null) {
                    onderlijst().schuif(matchedRow);
                } else if (solo != null && matchedRow != was) {
                    SoloPage pagina = SoloPage.get(dialog);
                    if (pagina != null)
                        pagina.listGlide.verder(matchedRow);
                    if (stond != null && pagina != null)
                        pagina.listGlide.zet(matchedRow, stond.getTop() - solo.getPaddingTop());
                    else if (stond != null)
                        solo.setSelectionFromTop(matchedRow, stond.getTop() - solo.getPaddingTop());
                    else if (solo.getSelectedItemPosition() >= 0)
                        Sheets.selectRow(solo, matchedRow);
                }
            } else if ((!scanning || leeg) && m.controls.pad && !m.dual() && dialog != null && dialog.getListView() != null) {
                // while the page was still looking there was nothing to choose, so the cursor had no place yet
                ListView lv = dialog.getListView();
                lv.post(() -> {
                    SoloPage pagina = SoloPage.get(dialog);
                    if (m.current != dialog || lv.getSelectedView() != null && lv.getSelectedView().isSelected()
                            || pagina != null && pagina.listGlide.landt())
                        return;
                    for (int ri = 0; ri < lv.getCount(); ri++)
                        if (lv.getAdapter().isEnabled(ri)) {
                            Sheets.selectRow(lv, ri);
                            return;
                        }
                });
            }
        }
        refreshViews();
    }

    private static boolean inWinkel(Item it) {
        Game g = it.resolved;
        return g != null && (g.available() || g.blue != null && !g.blue.identity.isEmpty()
                || Addons.supported(it.rom.system));
    }
    private void addItemActions(Item it) {
        if (inWinkel(it)) {
            rows.add(new Row(it, true, "open_store", "Spel bekijken in winkel",
                    Systems.label(it.rom.system) + (Addons.supported(it.rom.system)
                            ? "  ·  spelinfo, updates en DLC" : "  ·  details en screenshots")));
            if (Addons.supported(it.rom.system)) {
                String local = it.addons.isEmpty() ? "Beschikbaarheid controleren"
                        : it.addons.size() + " al in map" + "  ·  " + T.ui("Beschikbaarheid controleren");
                rows.add(new Row(it, true, "check_addons", "Updates & DLC", local));
            }
        }
        rows.add(new Row(it, true, "folder_opts", "ROM-map & opties",
                "Huidige map: " + Systems.path(m.prefs, it.rom.system)));
        if (!it.addons.isEmpty()) {
            String freed = it.addonsBytes > 0L ? Main.maat(it.addonsBytes) + " vrij te maken · " : "";
            rows.add(new Row(it, true, "clean_game_addons",
                    "Updates & DLC verwijderen   ·   " + it.addons.size(),
                    freed + "kies welke updates/DLC weg mogen (basisspel blijft staan)"));
        }
        if (it.rom.canDelete())
            rows.add(new Row(it, true, "delete_rom", "Spel verwijderen uit map",
                    "Verwijdert " + it.rom.name + " definitief (verdwijnt ook uit Cocoon)"));
    }

    private void show() {
        // what is known stands there at once; after that the folders are read again
        BiebRij.los();
        vul();
        if (doel != null && naarDoel()) {
            m.nav.beginBij(kop(gekomenVoor));
        } else {
            rebuildRows();
            for (int i = 0; vanaf != null && i < rows.size(); i++) {
                Row r = rows.get(i);
                if (Objects.equals(r.actionId, vanaf.actionId) && (r.item == null ? vanaf.item == null
                        : vanaf.item != null && r.item.id.equals(vanaf.item.id))) {
                    m.nav.restoring.row = m.nav.restoring.scrollPos = i;
                    break;
                }
            }
        }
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
                return buildRowView(parent.getContext(), i, false, false, convert);
            }
        };

        AlertDialog.Builder b = m.dialog(TITLE).setAdapter(adapter, null);
        dialog = m.show(b, false);
        podium = BiebPodium.hang(m, dialog, new Naast());
        if (m.nav.page != null)
            m.nav.page.reopen = this::heropen;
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
        if (hasAnyRomFolder()) {
            if (doel != null)
                // his console first, the round along all folders takes longer
                m.voorraad.zoek(doel.system);
            scanAsync(false);
        } else if (doel != null)
            nietGevonden();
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
            doel = null;
            gekomenVoor = null;
            m.playSfx(expanding ? SoundEngine.OPEN : SoundEngine.BACK);
            klap(clickedId, expanding);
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
                m.playSfx(SoundEngine.SELECT);
                // the discs come together under a new name
                gekomenVoor = null;
                createMissingPlaylists();
                break;
            case "clean_dups":
                m.playSfx(SoundEngine.OPEN);
                openDuplicateCleaner();
                break;
            case "clean_game_addons":
                if (row.item != null) {
                    m.playSfx(SoundEngine.OPEN);
                    openAddonsCleaner(row.item.title, row.item.addons);
                }
                break;
            case "clean_orphan_addons":
                m.playSfx(SoundEngine.OPEN);
                openAddonsCleaner("Losse updates & DLC", filteredUnmatchedAddons());
                break;
            case "delete_rom":
                if (row.item != null)
                    confirmDelete(row.item);
                break;
            case "check_addons":
                if (row.item != null && row.item.resolved != null) {
                    m.playSfx(SoundEngine.OPEN);
                    LibraryStore.extras(m, row.item.resolved);
                }
                break;
            case "open_store":
                if (row.item != null && row.item.resolved != null) {
                    m.playSfx(SoundEngine.OPEN);
                    LibraryStore.open(m, row.item.resolved);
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
                m.kiesRomMap(() -> Library.open(m));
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
            Exception waarom = null;
            for (Playlists.MultiDiscSet s : sets) {
                try {
                    Playlists.createSet(m.getApplicationContext(), s);
                    okCount++;
                } catch (Exception e) {
                    waarom = e;
                }
            }
            // nothing written is no success; the page then gives the reason
            if (okCount == 0 && waarom != null)
                throw waarom;
            return okCount;
        }, count -> {
            m.playSfx(SoundEngine.FAV_ON);
            m.toast(count < sets.size() ? count + " van " + sets.size() + " .m3u playlists aangemaakt"
                    : count == 1 ? "1 multi-disc .m3u aangemaakt ✓"
                    : count + " multi-disc .m3u playlists aangemaakt ✓");
            // a round that is under way may have been past that folder already
            m.voorraad.veranderd();
            m.refreshLocal();
        });
    }

    private void openDuplicateCleaner() {
        List<OwnedRoms.DuplicateGroup> groups = new ArrayList<>(filteredDuplicateGroups());
        if (groups.isEmpty()) {
            m.toast("Geen dubbele ROM's gevonden.");
            return;
        }
        List<String> opts = new ArrayList<>();
        for (OwnedRoms.DuplicateGroup grp : groups) {
            String save = grp.reclaimableBytes > 0L ? " · " + Main.maat(grp.reclaimableBytes) + " vrij te maken" : "";
            opts.add(grp.title + "   ·   " + grp.entries.size() + " kopieën\n"
                    + Systems.label(grp.system) + save + " · bewaar " + grp.keep.name);
        }
        m.page("Dubbele ROM's opruimen", opts, Collections.emptySet(),
                i -> openDuplicateGroup(groups.get(i)), this::openDuplicateCleaner);
    }

    private void openDuplicateGroup(OwnedRoms.DuplicateGroup grp) {
        List<String> opts = new ArrayList<>();
        List<OwnedRoms.Entry> copies = grp.entries;
        for (OwnedRoms.Entry e : copies) {
            boolean recommended = (e == grp.keep);
            String sz = e.size > 0L ? Main.maat(e.size) : "";
            String head = (recommended ? "★ Aanbevolen   ·   " : "Verwijderen   ·   ") + e.name;
            String detail = (recommended ? "Beste kopie om te bewaren" : "Tik om deze dubbele kopie te verwijderen")
                    + (sz.isEmpty() ? "" : " · " + sz)
                    + (e.folder.isEmpty() ? "" : " · " + e.folder);
            opts.add(head + "\n" + detail);
        }
        // the copy to keep cannot be picked: the choice starts at the first one that may go
        m.page(grp.title, opts, Collections.singleton(copies.indexOf(grp.keep)), i -> {
            OwnedRoms.Entry picked = copies.get(i);
            if (!picked.canDelete()) {
                m.toast("Dit bestand kan niet worden verwijderd.");
                return;
            }
            Item temp = new Item(picked, grp.title, null, "");
            confirmDelete(temp, grp.keep);
        }, () -> openDuplicateGroup(grp));
    }

    /** Per-game (or orphan) Updates & DLC cleanup sheet: pick individual files or wipe all while keeping base game intact. */
    private void openAddonsCleaner(String title, List<Addons.LocalFile> files) {
        List<Addons.LocalFile> list = new ArrayList<>();
        if (files != null)
            for (Addons.LocalFile f : files)
                if (f != null && f.canDelete())
                    list.add(f);
        if (list.isEmpty()) {
            m.toast("Geen losse updates of DLC gevonden om op te ruimen.");
            return;
        }
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (list.size() >= 2) {
            long tot = 0L;
            for (Addons.LocalFile f : list)
                tot += f.size;
            String sz = tot > 0L ? "   ·   " + Main.maat(tot) : "";
            opts.add("Alle updates & DLC verwijderen" + sz + "\nVerwijdert alle " + list.size()
                    + " losse bestanden · basisspel blijft behouden");
            acts.add(() -> confirmDeleteAddons(title, list));
        }
        for (Addons.LocalFile f : list) {
            String kindTag = Addons.kindLabel(f.kind);
            String sz = f.size > 0L ? "   ·   " + Main.maat(f.size) : "";
            String head = kindTag + " · " + f.label + sz;
            String sub = f.name + (f.folder.isEmpty() ? "" : " · " + f.folder);
            opts.add(head + "\n" + sub);
            acts.add(() -> confirmDeleteAddons(f.label, Collections.singletonList(f)));
        }
        m.page("Updates & DLC · " + title, opts, Collections.emptySet(),
                i -> acts.get(i).run(), () -> openAddonsCleaner(title, list));
    }

    private void confirmDeleteAddons(String label, List<Addons.LocalFile> targets) {
        long tot = 0L;
        for (Addons.LocalFile f : targets)
            tot += f.size;
        StringBuilder body = new StringBuilder();
        if (targets.size() == 1) {
            Addons.LocalFile f = targets.get(0);
            body.append(Addons.kindLabel(f.kind)).append(" · ").append(f.label)
                    .append(f.size > 0L ? " (" + Main.maat(f.size) + ")" : "")
                    .append("\nBestand: ").append(f.name)
                    .append(f.folder.isEmpty() ? "" : "\nMap: " + f.folder);
        } else {
            body.append(targets.size()).append(" losse update-/DLC-bestanden")
                    .append(tot > 0L ? " (" + Main.maat(tot) + " totaal)" : "")
                    .append("\n");
            for (int i = 0; i < Math.min(4, targets.size()); i++)
                body.append("\n• ").append(targets.get(i).name);
            if (targets.size() > 4)
                body.append("\n… en ").append(targets.size() - 4).append(" meer");
        }
        body.append("\n\nAlleen de geselecteerde losse update-/DLC-bestanden worden verwijderd. "
                + "Je basisspel en geïnstalleerde emulator-data blijven intact.");
        m.playSfx(SoundEngine.OPEN);
        m.confirm(targets.size() == 1 ? "Update/DLC verwijderen?" : "Updates & DLC verwijderen?",
                body.toString(), "Verwijderen", () -> executeDeleteAddons(label, targets));
    }

    private void executeDeleteAddons(String label, List<Addons.LocalFile> targets) {
        Context app = m.getApplicationContext();
        m.doWork("Updates & DLC verwijderen…", label, () -> {
            int okCount = 0;
            long freed = 0L;
            Set<String> removedIds = new HashSet<>();
            Exception err = null;
            for (Addons.LocalFile f : targets) {
                try {
                    Addons.deleteLocalFile(app, f);
                    okCount++;
                    freed += f.size;
                    if (!f.docId.isEmpty())
                        removedIds.add(f.docId);
                } catch (Exception e) {
                    err = e;
                }
            }
            if (okCount == 0 && err != null)
                throw err;
            return new Object[] {okCount, freed, removedIds};
        }, res -> {
            m.playSfx(SoundEngine.BACK);
            int cnt = (Integer) res[0];
            long freed = (Long) res[1];
            @SuppressWarnings("unchecked")
            Set<String> removedIds = (Set<String>) res[2];
            m.voorraad.addonsWeg(removedIds);
            String freedStr = freed > 0L ? " (" + Main.maat(freed) + " vrijgemaakt)" : "";
            m.toast(addonMelding(label, cnt, targets.size()) + freedStr);
            m.refreshLocal();
            Library.open(m, systemFilter);
        });
    }

    /** What is said after removing updates and DLC; a part that stayed behind is never called done. */
    static String addonMelding(String label, int gelukt, int totaal) {
        if (gelukt < totaal)
            return gelukt + " van " + totaal + " updates/DLC verwijderd";
        return totaal == 1 ? label + " verwijderd ✓" : gelukt + " updates/DLC verwijderd ✓";
    }

    // blijft: the name of the copy that stays when a duplicate is removed, empty for a game that goes
    static String verwijderVraag(String blijft) {
        return blijft.isEmpty() ? "Spel verwijderen?" : "Dubbele kopie verwijderen?";
    }

    static String verwijderSlot(String blijft) {
        return blijft.isEmpty() ? "Dit verwijdert het spel definitief uit je ROM-map. "
                + "Daardoor verdwijnt het ook automatisch uit Cocoon en andere launchers."
                : "Deze kopie blijft staan: " + blijft;
    }

    static final String VERANDERD = "Je ROM-map is veranderd. Er is niets verwijderd, kijk nog een keer.";
    static String verwijderMelding(String title, String blijft) {
        return blijft.isEmpty() ? title + " verwijderd ✓" : "Dubbele kopie verwijderd ✓";
    }

    void confirmDelete(Item item) {
        confirmDelete(item, null);
    }

    /** houd = the copy that stays, null for a game that goes. */
    void confirmDelete(Item item, OwnedRoms.Entry houd) {
        String blijft = houd == null ? "" : houd.name;
        String sizeStr = item.rom.size > 0 ? Main.maat(item.rom.size) : "";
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
                + "\n\n" + verwijderSlot(blijft);
        m.playSfx(SoundEngine.OPEN);
        m.confirm(verwijderVraag(blijft), body, "Verwijderen", () -> executeDelete(item, houd));
    }

    private void executeDelete(Item item, OwnedRoms.Entry houd) {
        Context app = m.getApplicationContext();
        String blijft = houd == null ? "" : houd.name;
        m.doWork(blijft.isEmpty() ? "Spel verwijderen…" : "Kopie verwijderen…", item.title, () -> {
            // the row may be older than the folder, and what is gone cannot be brought back
            boolean zo = OwnedRoms.nogZo(app, Transfer.prefs(app), item.rom, houd);
            if (zo)
                OwnedRoms.deleteEntry(app, item.rom);
            return zo;
        }, ok -> {
            if (!ok) {
                m.toast(VERANDERD);
                // a round that is under way may have been past that folder already
                m.voorraad.veranderd();
                m.refreshLocal();
                Library.open(m, systemFilter);
                return;
            }
            m.playSfx(SoundEngine.BACK);
            String freed = item.rom.size > 0
                    ? " (" + Main.maat(item.rom.size) + " vrijgemaakt)"
                    : "";
            m.toast(verwijderMelding(item.title, blijft) + freed);
            // a second copy of the same game stays, and keeps it marked as owned
            m.voorraad.weg(item.rom);
            String delKey = item.rom.sleutel();
            boolean survivor = m.owned.containsKey(delKey);
            if (!m.local.isEmpty()) {
                Set<String> nextLocal = new HashSet<>(m.local);
                boolean changed = false;
                for (Iterator<String> it2 = nextLocal.iterator(); it2.hasNext(); ) {
                    String lk = it2.next();
                    if (!m.prefs.contains("local:" + lk)) {
                        it2.remove();
                        changed = true;
                    }
                }
                if (!survivor) {
                    if (!delKey.isEmpty())
                        changed |= nextLocal.remove(delKey);
                    if (item.resolved != null && !m.prefs.contains("local:" + item.resolved.key()))
                        changed |= nextLocal.remove(item.resolved.key());
                }
                if (changed)
                    m.local = nextLocal;
            }
            m.voorraad.lokaalVeranderd();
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
        podiumVers();
        m.invalidateTop(false);
    }

    // ---- Drawing: rows on paper, and the pop-up page of the chosen file ----

    final BiebBlad blad = new BiebBlad();
    private BiebPodium podium;

    void applyHighlight(View rowView, int i, boolean hot) {
        if (rowView instanceof BiebRij)
            ((BiebRij) rowView).hot(hot);
    }
    /** True when the page of the chosen row is in view, so its facts need not be repeated in the list. */
    private boolean samen(boolean duo) {
        return duo || m.dual() || podium != null && podium.zichtbaar();
    }
    private boolean toetsen() {
        return m.controls.pad;
    }
    private void podiumVers() {
        if (podium != null)
            podium.postInvalidate();
    }
    private static String kort(String s) {
        return s.replace("   ·   ", " · ").replace("  ·  ", " · ");
    }
    private static String maat(long bytes) {
        return bytes > 0 ? Main.maat(bytes) : "";
    }

    View buildRowView(Context ctx, int i, boolean hot, boolean duo, View oud) {
        // a list that is still gliding may ask for a row that has just gone
        if (i < 0 || i >= rows.size())
            return new BiebRij(ctx, 40, duo, false, "");
        Row row = rows.get(i);
        BiebRij v;
        if (row.child) {
            int soort = "delete_rom".equals(row.actionId) || "clean_game_addons".equals(row.actionId)
                    ? BiebRij.WEG : BiebRij.GEWOON;
            v = BiebRij.actie(oud, ctx, duo, hot, toetsen(), true, prent(row), row.label,
                    samen(duo) ? bondig(row) : kort(row.subtitle), soort);
        } else if (row.item != null)
            v = spelrij(ctx, i, hot, duo, oud);
        else
            switch (row.actionId) {
                case "cycle_system":
                    v = tabrij(ctx, row, hot, duo);
                    break;
                case "cycle_sort":
                    v = sorteerrij(ctx, row, hot, duo);
                    break;
                case "scanning":
                case "empty":
                    v = berichtrij(ctx, row, duo, oud);
                    break;
                case "pick_folder":
                    v = BiebRij.actie(oud, ctx, duo, hot, toetsen(), false, "folder", row.label,
                            samen(duo) ? null : row.subtitle, BiebRij.HOOFD);
                    break;
                default:
                    v = BiebRij.actie(oud, ctx, duo, hot, toetsen(), false, prent(row), kort(row.label),
                            "make_m3u".equals(row.actionId) ? "Voor losse Disc 1, 2 en 3 in Cocoon & ES-DE" : row.subtitle, BiebRij.GEWOON);
            }
        v.gekozen = this::podiumVers;
        if (!duo && i == m.option)
            podiumVers();
        return v;
    }
    /** The explanation of a button without the file name and folder that the page already shows. */
    private static String bondig(Row r) {
        return "delete_rom".equals(r.actionId) ? "Voorgoed, ook uit Cocoon en andere launchers"
                : "clean_game_addons".equals(r.actionId) ? "Kies per bestand · basisspel blijft behouden"
                : "check_addons".equals(r.actionId) ? r.subtitle
                : "open_store".equals(r.actionId) ? "Details, schermen en andere uitgaven"
                : "Andere map kiezen, ZIP bewaren of uitpakken";
    }
    private static String prent(Row r) {
        switch (r.actionId) {
            case "delete_rom":
            case "clean_dups":
            case "clean_game_addons":
            case "clean_orphan_addons":
                return "trash";
            case "open_store": return "tas";
            case "check_addons": return "download";
            case "rescan": return "refresh";
            case "make_m3u": return "boeken";
            default: return "folder";
        }
    }

    /** Heights of the heading of a console, a game and a button with an explanation under it. */
    private static final int KOP_HOOG = 34, SPEL_HOOG = 64, KNOP_HOOG = 54;
    /** A game from the ROM folder: its box on the ruler, its name and its size. */
    private BiebRij spelrij(Context ctx, int i, boolean hot, boolean duo, View oud) {
        Row row = rows.get(i);
        Item it = row.item;
        Game g = it.resolved;
        haalHoes(g);
        boolean open = it.id.equals(expandedId), samen = samen(duo), toetsen = toetsen();
        boolean groepen = sortMode == 0 && "Alles".equals(systemFilter) && availableSystems.size() > 1;
        int vorige = i - 1;
        while (vorige >= 0 && rows.get(vorige).child) vorige--;
        boolean eerste = groepen && (vorige < 0 || rows.get(vorige).item == null
                || !rows.get(vorige).item.rom.system.equals(it.rom.system));
        float kop = eerste ? KOP_HOOG : 0;
        Telling som = eerste ? telling(it.rom.system) : null;
        String telling = som == null ? "" : som.aantal + " · " + maat(som.groot), groot = maat(it.rom.size);
        BlueRoms.Details meta = g == null ? null : Fotos.van(g);
        String rawCijfer = meta != null && !meta.score.isEmpty() ? meta.score
                : g != null && g.blue != null ? g.blue.score : "";
        String cijfer = formatBadgeScore(rawCijfer);
        // everything the drawing below looks at; the box is known by its picture, or else by its console and title
        Object[] merk = {"spel", duo, toetsen, it.id, row.toString(), it.title, it.rom.name, it.rom.folder, it.rom.system, open, samen,
                groepen, availableSystems.size() > 1 && "Alles".equals(systemFilter), eerste, telling, groot, cijfer,
                it.updateCount, it.dlcCount,
                System.identityHashCode(g == null ? null : Media.get(g)),
                g == null ? null : g.system, g == null ? null : g.title, g == null ? null : g.picture};
        BiebRij zelfde = BiebRij.weer(oud, ctx, merk);
        if (zelfde != null) {
            if (duo)
                zelfde.hot(hot);
            return zelfde;
        }
        BiebRij v = new BiebRij(ctx, kop + SPEL_HOOG, duo, hot, row.toString());
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c);
            if (kop > 0)
                BiebRij.kop(c, "sys:" + it.rom.system, Systems.label(it.rom.system), telling, w, kop);
            RectF r = new RectF(px, kop + 2, w - px * 2, h - 3);
            BiebRij.vel(c, r, aan, open);
            int tekst = Papier.rijTekst(aan), bij = Papier.rijTekst2(aan);
            float cy = r.centerY(), x = r.left + 60, rand = r.right - 13;
            // a box that left the memory is asked for again by drawing the row, without building a new one
            haalHoes(g);
            Doos.teken(c, g, g == null ? null : Media.get(g), r.left + 33, r.bottom - px * 2.5f, 40, r.height() - 9,
                    Doos.DRAAI, Doos.KANTEL, 1, false);
            if (aan && samen) {
                rand -= BiebRij.knop(c, open ? "Sluiten" : "Opties", rand, cy, toetsen) + 10;
                if (it.updateCount > 0 || it.dlcCount > 0) {
                    BiebRij.titel(c, it.title, x, cy - 10, rand - x, tekst);
                    drawAddonPills(c, x, cy + 10, rand - x, it.updateCount, it.dlcCount);
                } else {
                    BiebRij.kopregel(c, it.title, x, cy, rand - x, tekst);
                }
                return 0;
            }
            BiebRij.hoek(c, rand - 5, cy, open, bij);
            rand -= 24;
            if (open && samen) {
                if (it.updateCount > 0 || it.dlcCount > 0) {
                    BiebRij.titel(c, it.title, x, cy - 10, rand - x, tekst);
                    drawAddonPills(c, x, cy + 10, rand - x, it.updateCount, it.dlcCount);
                } else {
                    BiebRij.kopregel(c, it.title, x, cy, rand - x, tekst);
                }
                return 0;
            }
            float breed = Math.max(groot.isEmpty() ? 0 : BiebRij.breed(groot, 16, bold), cijfer.isEmpty() ? 0 : 36);
            if (!groot.isEmpty())
                BiebRij.rechts(c, groot, rand, cijfer.isEmpty() ? cy : cy - 10, 16, tekst, bold);
            if (!cijfer.isEmpty()) {
                float b = BiebRij.rechts(c, cijfer, rand, cy + 10, 14, bij, bold);
                icon(c, "star", rand - b - 11, cy + 9, 13, aan ? Papier.strookTekst : Papier.inkt);
            }
            float ruim = rand - breed - 12 - x;
            BiebRij.titel(c, it.title, x, cy - 10, ruim, tekst);
            float bx = x;
            if (!groepen && availableSystems.size() > 1 && "Alles".equals(systemFilter)) {
                BiebRij.console(c, it.rom.system, x + 9, cy + 10, 15, Scene.night != aan);
                bx += 24;
            }
            if (it.updateCount > 0 || it.dlcCount > 0)
                bx += drawAddonPills(c, bx, cy + 10, x + ruim - bx, it.updateCount, it.dlcCount);
            if (x + ruim - bx > 24)
                text(c, samen ? it.rom.name : it.rom.name + " · " + it.rom.folder, bx, cy + 10, 15, x + ruim - bx, bij, body, false);
            return 0;
        };
        return v.merk(merk);
    }

    /** Crisp Ruitjespapier paper pills showing attached Update & DLC counts on a Library game row. */
    private static float drawAddonPills(Canvas c, float x, float cy, float maxW, int upd, int dlc) {
        float used = 0f;
        if (upd > 0) {
            String t = upd > 1 ? "UPD · " + upd : "UPD";
            float pw = Papier.etiketBreed(null, t, 18);
            if (used + pw <= maxW) {
                Papier.etiket(c, t, x + used, cy, 18, Papier.GOUD, Papier.op(Papier.GOUD));
                used += pw + 5f;
            }
        }
        if (dlc > 0) {
            String t = dlc > 1 ? "DLC · " + dlc : "DLC";
            float pw = Papier.etiketBreed(null, t, 18);
            if (used + pw <= maxW) {
                Papier.etiket(c, t, x + used, cy, 18, Papier.GOED, Papier.op(Papier.GOED));
                used += pw + 5f;
            }
        }
        return used > 0f ? used + 3f : 0f;
    }

    /** One line about an empty or busy library; the page above tells the rest. */
    private BiebRij berichtrij(Context ctx, Row row, boolean duo, View oud) {
        // beside other games the page above shows the chosen one, so this line has to tell it all
        boolean samen = samen(duo) && allItems.isEmpty(), zoekt = "scanning".equals(row.actionId);
        Object[] merk = {"bericht", samen, zoekt, row.toString(), row.label, row.subtitle};
        BiebRij zelfde = BiebRij.weer(oud, ctx, merk);
        if (zelfde != null)
            return zelfde;
        BiebRij v = new BiebRij(ctx, samen ? 62 : 84, true, false, row.toString());
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c);
            RectF r = new RectF(px, 2, w - px * 2, h - 3);
            Papier.kaart(c, r, 9, Papier.kaart, Papier.rand, 1);
            long nu = android.os.SystemClock.uptimeMillis();
            boolean leeft = Motion.enabled();
            if (samen)
                // Dop himself stands on the shelves of the page
                icon(c, zoekt ? "search" : "boeken", r.left + 32, r.centerY(), 30, Papier.inkt);
            else
                Dop.klein(c, zoekt ? Dop.REN : Dop.RUST, zoekt ? Dop.tik(100) : 0, r.left + 32, r.bottom - px * 2, 40, false);
            float x = r.left + 64, cy = r.centerY(), ruim = r.right - 12 - x;
            if (samen)
                BiebRij.regels(c, row.subtitle, x, cy, ruim, 16, 2, Papier.inkt, body);
            else {
                text(c, T.ui(row.label), x, cy - 16, 18, ruim, Papier.inkt, black, false);
                BiebRij.regels(c, row.subtitle, x, cy + 14, ruim, 15, 2, Papier.inkt2, body);
            }
            return zoekt && !samen ? 130 : 0;
        };
        return v.merk(merk);
    }

    private void kiesSysteem(String code) {
        if (code.equals(systemFilter))
            return;
        systemFilter = code;
        dicht();
        m.playSfx(SoundEngine.TAB);
        rebuildRows();
        syncSelection(bovenaan());
    }
    /** How far the tabs were pushed aside, and at which console that was. */
    private String tabsBij;
    private float tabsOp;
    /** Folder tabs, one for every console that has games. */
    private BiebRij tabrij(Context ctx, Row row, boolean hot, boolean duo) {
        List<String> ring = new ArrayList<>();
        ring.add("Alles");
        ring.addAll(availableSystems);
        int[] tel = new int[ring.size()];
        tel[0] = allItems.size();
        for (int i = 1; i < ring.size(); i++)
            tel[i] = telling(ring.get(i)).aantal;
        String kortLabel = kort(row.label);
        String actief = systemFilter, som = kortLabel.startsWith("Filter · ") ? kortLabel.substring(9) : kortLabel;
        boolean toetsen = toetsen(), samen = samen(duo);
        BiebRij v = new BiebRij(ctx, 76, duo, hot, row.toString());
        float[] begin = new float[ring.size() + 1];
        for (int i = 0; i < ring.size(); i++)
            begin[i + 1] = begin[i] + 47 + BiebRij.breed(i == 0 ? T.ui("Alles") : shortCode(ring.get(i)), 15, bold)
                    + BiebRij.breed("" + tel[i], 14, body);
        float kant = toetsen ? 38 : 4;
        boolean[] gezet = {false};
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c), ruim = w - kant * 2, lijn = 41;
            v.bereik = Math.max(0, begin[ring.size()] - ruim);
            int nu = Math.max(0, ring.indexOf(actief));
            if (!gezet[0]) {
                gezet[0] = true;
                // the same strip drawn anew stays where the owner pushed it
                v.schuif = Math.max(0, Math.min(v.bereik, actief.equals(tabsBij) ? tabsOp : (begin[nu] + begin[nu + 1] - ruim) / 2));
            }
            tabsBij = actief;
            tabsOp = v.schuif;
            RectF map = new RectF(px, lijn - px, w - px * 2, h - 3);
            int vel = aan ? Papier.strook : Papier.kaart, tekst = Papier.rijTekst(aan), lijnkleur = aan ? Papier.accent : Papier.rand;
            Papier.kaart(c, map, 6, vel, lijnkleur, 1);
            c.save();
            c.clipRect(kant - 2, 0, w - kant + 2, lijn + px);
            for (int i = 0; i < ring.size(); i++) {
                float l = kant + begin[i] - v.schuif, b = begin[i + 1] - begin[i] - 4;
                if (l + b < kant - 4 || l > w - kant + 4)
                    continue;
                boolean dit = i == nu;
                RectF t = new RectF(l, dit ? 3 : 9, l + b, lijn);
                Papier.vlak(c, t.left, t.top, t.right, t.bottom + 6, 8, fill(dit ? lijnkleur : Papier.rand));
                Papier.vlak(c, t.left + px, t.top + px, t.right - px, t.bottom + 6, 7, fill(dit ? vel : Papier.papier));
                if (dit)
                    c.drawRect(t.left + 8, t.top + px, t.right - 8, t.top + px * 3, fill(Papier.accent));
                else
                    c.drawRect(t.left, lijn - px, t.right, lijn, fill(lijnkleur));
                float cy = (t.top + px * 2 + lijn) / 2;
                int k = dit ? tekst : Papier.inkt2;
                if (i > 0)
                    BiebRij.console(c, ring.get(i), l + 18, cy, 16, Scene.night != (dit && aan));
                else
                    icon(c, "library", l + 18, cy, 18, dit ? tekst : Papier.inkt);
                String naam = i == 0 ? T.ui("Alles") : shortCode(ring.get(i));
                float nb = BiebRij.breed(naam, 15, bold);
                text(c, naam, l + 33, cy, 15, nb + 2, k, bold, false);
                text(c, "" + tel[i], l + 38 + nb, cy, 14, 40, k, body, false);
            }
            c.restore();
            if (v.schuif > 1)
                c.drawRect(kant - 2 - px, 12, kant - 2, lijn - px, fill(Papier.rand));
            if (v.schuif < v.bereik - 1)
                c.drawRect(w - kant + 2, 12, w - kant + 2 + px, lijn - px, fill(Papier.rand));
            if (toetsen) {
                Papier.toets(c, "L1", 17, 22, 20, false);
                Papier.toets(c, "R1", w - 18, 22, 20, false);
            }
            float cy = (lijn + map.bottom) / 2, rand = map.right - 11;
            if (aan) {
                if (toetsen)
                    rand -= BiebRij.knop(c, "Volgende", rand, cy, true) + 8;
                text(c, T.ui(samen ? "Kies een console" : som), 13, cy, 15, rand - 13, tekst, bold, false);
            } else
                text(c, T.ui(som), 13, cy, 15, rand - 13, tekst, bold, false);
            return 0;
        };
        v.tik = (x, y) -> {
            if (y > 43)
                return false;
            for (int i = 0; i < ring.size(); i++)
                if (x >= kant + begin[i] - v.schuif && x < kant + begin[i + 1] - v.schuif) {
                    kiesSysteem(ring.get(i));
                    return true;
                }
            return true;
        };
        return v;
    }
    private void kiesVolgorde(int nieuw) {
        if (nieuw == sortMode)
            return;
        sortMode = nieuw;
        m.prefs.edit().putInt("libSort", sortMode).apply();
        dicht();
        m.playSfx(SoundEngine.TAB);
        rebuildRows();
        syncSelection(bovenaan());
    }
    /** Another look at the list: no row is open any more, and none is waited for. */
    private void dicht() {
        expandedId = gekomenVoor = null;
        doel = null;
    }
    /** The first row that can be chosen; the line about an update cannot. */
    private int bovenaan() {
        return !rows.isEmpty() && "scanning".equals(rows.get(0).actionId) && rows.size() > 1 ? 1 : 0;
    }
    /** The four ways to sort, on one strip. */
    private BiebRij sorteerrij(Context ctx, Row row, boolean hot, boolean duo) {
        boolean toetsen = toetsen();
        int nu = sortMode;
        String[] naam = SORT_LABELS.clone();
        for (int i = 0; i < naam.length; i++)
            naam[i] = T.ui(naam[i]);
        float[] begin = new float[naam.length + 1];
        for (int i = 0; i < naam.length; i++)
            begin[i + 1] = begin[i] + BiebRij.breed(naam[i], 15, bold) + 22;
        BiebRij v = new BiebRij(ctx, 44, duo, hot, row.toString());
        boolean[] gezet = {false};
        float kop = 34;
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c);
            RectF r = new RectF(px, 2, w - px * 2, h - 3);
            Papier.kaart(c, r, 9, aan ? Papier.strook : Papier.kaart, aan ? Papier.accent : Papier.rand, 1);
            float cy = r.centerY(), rand = r.right - 6;
            icon(c, "sorteer", r.left + 19, cy, 20, Papier.rijTekst(aan));
            if (toetsen)
                rand -= Papier.toets(c, "L3", r.right - 20, cy, 20, false) + 10;
            float ruim = rand - kop;
            if (begin[naam.length] > ruim)
                // no room for the whole sentence: one word says it as well
                for (int i = 0; i < naam.length; i++) {
                    naam[i] = naam[i].split(" ")[0];
                    begin[i + 1] = begin[i] + BiebRij.breed(naam[i], 15, bold) + 22;
                }
            v.bereik = Math.max(0, begin[naam.length] - ruim);
            if (!gezet[0]) {
                gezet[0] = true;
                v.schuif = Math.max(0, Math.min(v.bereik, (begin[nu] + begin[nu + 1] - ruim) / 2));
            }
            c.save();
            c.clipRect(kop, 0, rand, h);
            for (int i = 0; i < naam.length; i++) {
                float l = kop + begin[i] - v.schuif, b = begin[i + 1] - begin[i];
                boolean dit = i == nu;
                if (dit)
                    Papier.vlak(c, new RectF(l + 2, r.top + 6, l + b - 2, r.bottom - 6), 6, aan ? Papier.accent : Papier.strook);
                text(c, naam[i], l + b / 2, cy, 15, b, dit ? aan ? Papier.opAccent : Papier.strookTekst : Papier.rijTekst2(aan), bold, true);
            }
            c.restore();
            return 0;
        };
        v.tik = (x, y) -> {
            for (int i = 0; i < naam.length; i++)
                if (x >= kop + begin[i] - v.schuif && x < kop + begin[i + 1] - v.schuif) {
                    kiesVolgorde(i);
                    return true;
                }
            return false;
        };
        return v;
    }

    Item selectedItem(int rowIdx) {
        if (rowIdx >= 0 && rowIdx < rows.size() && rows.get(rowIdx).item != null)
            return rows.get(rowIdx).item;
        for (Row r : rows)
            if (r.item != null)
                return r.item;
        return null;
    }

    private final Map<String, Long> gehaald = new HashMap<>();
    /**
     * Fetches a box that is not in memory. The same one at most every few seconds: when a page shows more than
     * the memory holds, they would otherwise keep pushing each other out with every frame.
     */
    private void haalHoes(Game g) {
        if (g == null || g.picture.isEmpty() || Media.get(g) != null)
            return;
        long nu = android.os.SystemClock.uptimeMillis();
        Long eerder = gehaald.get(g.picture);
        if (eerder != null && nu - eerder < 4000)
            return;
        Media.load(m, g);
        if (Media.loading(g))
            gehaald.put(g.picture, nu);
    }
    /** The game whose page is shown; null on the tools above and below the list. */
    private Item gekozen(int rowIdx) {
        return rowIdx >= 0 && rowIdx < rows.size() ? rows.get(rowIdx).item : null;
    }
    private void vulBlad(Item it, boolean boven) {
        ensureDetails(it);
        Game g = it.resolved;
        haalHoes(g);
        blad.leeg(g, it.title);
        BlueRoms.Details bd = Fotos.van(g);
        // a low page has room for one line of facts; the file name below ends in the extension anyway
        boolean krap = !boven && podium != null && podium.krap();
        blad.feit("sys:" + it.rom.system, krap ? shortCode(it.rom.system) : Systems.label(it.rom.system), BiebBlad.KAART);
        blad.voetAchter = true;
        String ext = krap ? "" : !it.rom.isFolder && it.rom.name.contains(".") ? Systems.ext(it.rom.name).toUpperCase(Locale.ROOT) : "";
        String groot = maat(it.rom.size);
        blad.feit(null, groot + (ext.isEmpty() || ext.length() > 4 ? "" : groot.isEmpty() ? ext : " · " + ext), BiebBlad.KAART);
        String datum = bd != null && !bd.date.isEmpty() ? bd.date : g != null && g.blue != null && g.blue.date != null ? g.blue.date : "";
        blad.feit(null, BlueRoms.formatDate(datum), BiebBlad.KAART);
        blad.feit(null, g != null ? Main.genreOf(g) : "", BiebBlad.KAART);
        String rawScore = bd != null && !bd.score.isEmpty() ? bd.score : g != null && g.blue != null ? g.blue.score : "";
        blad.score = formatBadgeScore(rawScore);
        blad.fotos = Fotos.spelfotos(g);
        blad.onder.add(new BiebBlad.Slip("box", it.rom.name, BiebBlad.KAART));
        blad.onder.add(new BiebBlad.Slip("folder", it.rom.folder.isEmpty() ? Systems.path(m.prefs, it.rom.system) : it.rom.folder, BiebBlad.KAART));
        if (!it.addons.isEmpty()) {
            List<String> ap = new ArrayList<>();
            if (it.updateCount > 0)
                ap.add(it.updateCount == 1 ? "1 update" : it.updateCount + " updates");
            if (it.dlcCount > 0)
                ap.add(it.dlcCount == 1 ? "1 DLC" : it.dlcCount + " DLC's");
            if (it.addonsBytes > 0L)
                ap.add(maat(it.addonsBytes));
            blad.feit("download", String.join(" · ", ap), BiebBlad.GOUD);
        }
        blad.voet = enriching && (g == null || g.picture == null || g.picture.isEmpty()) ? new BiebBlad.Slip("search", "Poster ophalen…", BiebBlad.GOUD)
                : new BiebBlad.Slip("check", "In je ROM-map", BiebBlad.GOED);
    }

    /** The page with the box of this row, or null when the row is no game. */
    Toneel toneel(int rij) {
        return gekozen(rij) == null ? null : blad.toneel;
    }
    /** The upper screen: the pop-up page of the chosen file, or the bookcase with everything you have. */
    void drawTopCard(Canvas c, float w, float h, int rowIdx, Showcase.HitMap hits) {
        Item it = gekozen(rowIdx);
        View host = Showcase.gastheer(m);
        if (it == null) {
            Showcase.backdrop(c, w, h);
            long straks = overzicht(c, new RectF(Showcase.KANT, 46, w - 14, h - 14), rowIdx, true);
            if (straks > 0 && host != null && Motion.enabled())
                Motion.stap(host, straks);
        } else {
            if (Delen.van(c).nieuw)
                vulBlad(it, true);
            blad.vast = true;
            blad.teken(c, m, new RectF(0, 0, w, h), host, true, hits);
        }
        Delen.van(c).deel(c, k -> Showcase.drawTopBar(k, m, w, TITLE, null, hits));
    }
    /** The same page beside or above the list on a device with one screen. */
    private final class Naast implements BiebPodium.Maker {
        private Item laatst;
        private BlueRoms.Details laatstMeta;
        private boolean laatstBezig, laatstKrap;
        public Game spel() {
            Item it = gekozen(podium == null ? m.option : podium.keuze());
            return it == null ? null : it.resolved;
        }
        public Toneel toneel() {
            return blad.toneel;
        }
        public long teken(Canvas c, RectF v, View host, Showcase.HitMap hits) {
            int n = podium == null ? m.option : podium.keuze();
            Item it = gekozen(n);
            if (it != null) {
                BlueRoms.Details meta = it.resolved == null ? null : Fotos.van(it.resolved);
                boolean krap = podium != null && podium.krap();
                if (it != laatst || meta != laatstMeta || enriching != laatstBezig || krap != laatstKrap) {
                    laatst = it;
                    laatstMeta = meta;
                    laatstBezig = enriching;
                    laatstKrap = krap;
                    vulBlad(it, false);
                }
                blad.vast = false;
                blad.balk = podium == null ? 0 : podium.balk;
                blad.marge = podium == null ? 0 : podium.onderrand;
                blad.teken(c, m, v, host, false, hits);
                return 0;
            }
            laatst = null;
            float px = Papier.px(c);
            Papier.spiraal(c, v.left, v.top, v.bottom, px * 8);
            return overzicht(c, new RectF(v.left + px * 16, v.top + 12 + (podium == null ? 0 : podium.balk), v.right - px * 5, v.bottom - 12), n, false);
        }
    }

    /** What there is to see when no game is chosen: the whole collection, or why there is none yet. */
    private long overzicht(Canvas c, RectF v, int rowIdx, boolean boven) {
        Row r = rowIdx >= 0 && rowIdx < rows.size() ? rows.get(rowIdx) : null;
        String actie = r == null ? "" : r.actionId;
        boolean breed = v.width() > v.height() * 1.15f;
        float links = breed ? v.width() * (boven ? .34f : .38f) : v.width(), y = v.top, x = v.left;
        float groot = boven ? 34 : breed ? 25 : 28, lees = boven ? 17 : 16;
        if (allItems.isEmpty()) {
            boolean map = hasAnyRomFolder();
            String kop = scanning ? "Bibliotheek scannen…" : map ? "Nog geen spellen gevonden" : "Je game-bibliotheek";
            // the line in the list already says what happens; only the choice of a folder needs a word here
            String uitleg = scanning || map ? "" : "Kies je ROM-map en al je spellen staan hier op de plank.";
            float b = breed ? v.width() * .50f : v.width();
            y = BiebBlad.kop(c, kop, x, y, b, v.height() * .4f, groot) + 14;
            if (!uitleg.isEmpty())
                y = BiebRij.alinea(c, uitleg, x, y, b, lees, 3, Papier.inkt, body) + 12;
            RectF kast = breed ? new RectF(v.left + v.width() * .56f, v.top + 4, v.right, v.bottom)
                               : new RectF(v.left, y, v.right, v.bottom);
            return legeKast(c, kast, scanning);
        }
        String kop, uitleg = "";
        List<Item> plank = null;
        List<String> tel = new ArrayList<>();
        if ("cycle_sort".equals(actie)) {
            kop = sortMode == 0 ? "Per console" : SORT_LABELS[sortMode];
            uitleg = sortMode == 1 ? "De grootste bestanden staan vooraan." : sortMode == 2 ? "Op alfabet, alle consoles door elkaar."
                    : sortMode == 3 ? "Wat het laatst is bijgekomen staat vooraan." : "Elke console krijgt een eigen plank.";
            if (sortMode != 0)
                plank = opPlank();
        } else if ("make_m3u".equals(actie)) {
            kop = "Schijven bundelen";
            uitleg = "Een .m3u-lijst maakt van losse schijven weer een spel.";
            plank = new ArrayList<>();
            for (Playlists.MultiDiscSet s : missingPlaylists)
                for (Playlists.DiscRef d : s.discs)
                    for (Item it : allItems)
                        if (it.rom.system.equals(s.system)
                                && (it.rom.name.equals(d.fileName)
                                        || (!it.rom.innerSheetPath.isEmpty()
                                                && it.rom.innerSheetPath.equalsIgnoreCase(d.fileName)))
                                && !plank.contains(it))
                            plank.add(it);
        } else {
            boolean alles = "Alles".equals(systemFilter) || "rescan".equals(actie);
            int n = 0;
            long som = 0;
            for (Map.Entry<String, Telling> per : perSysteem.entrySet())
                if (alles || per.getKey().equals(systemFilter)) {
                    n += per.getValue().aantal;
                    som += per.getValue().groot;
                }
            kop = alles ? n + (n == 1 ? " spel" : " spellen") : Systems.label(systemFilter);
            if (!alles) {
                plank = opPlank();
                tel.add(n + (n == 1 ? " spel" : " spellen"));
            }
            if (som > 0)
                tel.add(maat(som));
            if (alles && availableSystems.size() > 1)
                tel.add(availableSystems.size() + " consoles");
        }
        y = BiebBlad.kop(c, kop, x, y, links, v.height() * (breed ? .42f : .2f), groot) + 11;
        float fx = x;
        for (String t : tel) {
            float b = Papier.etiketBreed(null, t, boven ? 23 : 21);
            if (fx > x && fx + b > x + links) {
                fx = x;
                y += boven ? 28 : 25;
            }
            fx += Papier.etiket(c, t, fx, y + 11, boven ? 23 : 21, Papier.kaart, Papier.inkt) + 6;
        }
        if (!tel.isEmpty())
            y += 34;
        if (!uitleg.isEmpty())
            y = BiebRij.alinea(c, uitleg, x, y, links, lees, breed ? 4 : 2, Papier.inkt, body) + 12;
        RectF kast = breed ? new RectF(v.left + links + 14, v.top + 2, v.right, v.bottom) : new RectF(v.left, y, v.right, v.bottom);
        if (plank != null && !plank.isEmpty())
            planken(c, kast, plank);
        else
            boekenkast(c, kast);
        if (breed && v.bottom - y > 70) {
            // Dop keeps an eye on the collection
            return BiebBlad.toeschouwer(c, v.left, v.bottom, links - 8, boven ? 4 : 3, false);
        }
        return 0;
    }
    /** Every console on its own piece of shelf, with as many spines beside it as there are games. */
    private void boekenkast(Canvas c, RectF r) {
        float px = Papier.px(c);
        int n = availableSystems.size(), kol = 1;
        float best = 0;
        // as many boards as make the pictures largest
        for (int k = 1; k <= n; k++) {
            float g = Math.min((r.width() - px * 12) / k * .5f, (r.height() - px * 7) / (float) Math.ceil(n / (double) k) - 32);
            if (g > best + .5f) {
                best = g;
                kol = k;
            }
        }
        // a small collection gets a small cabinet, not one large empty one
        int rij = (int) Math.ceil(n / (double) kol);
        r = new RectF(r.left, Math.max(r.top, r.bottom - rij * (Math.min(best, 92) + 54) - px * 7), r.right, r.bottom);
        BiebBlad.kastwand(c, r);
        RectF in = new RectF(r.left + px * 6, r.top + px * 5, r.right - px * 6, r.bottom - px * 2);
        float kort = 0;
        for (String code : availableSystems)
            kort = Math.max(kort, Papier.etiketBreed(null, shortCode(code), 17));
        float cw = in.width() / kol, ch = in.height() / rij, maat = Math.max(18, Math.min(best, 92)), dik = px * (maat > 60 ? 5 : 4);
        for (int i = 0; i < n; i++) {
            String code = availableSystems.get(i);
            int aantal = telling(code).aantal;
            int pas = Math.min(aantal, (int) Math.max(1, (cw - maat - 10) / dik));
            float voet = in.top + (i / kol + 1) * ch - 24, x = in.left + i % kol * cw, l = x + (cw - maat - 3 - pas * dik) / 2;
            BiebBlad.console(c, code, l + maat / 2, voet, maat);
            l += maat + 3;
            // spines
            int kleur = systemColor(code);
            long zaad = code.hashCode();
            for (int k = 0; k < pas; k++) {
                zaad = zaad * 6364136223846793005L + 1442695040888963407L;
                int z = (int) (zaad >>> 40 & 1023);
                float bh = Math.round(maat * (.58f + z % 5 * .08f) / px) * px, bx = l + k * dik;
                int rug = mix(kleur, z % 3 == 0 ? Papier.kaart : Papier.strook, z % 4 * .12f);
                c.drawRect(bx, voet - bh, bx + dik, voet, fill(Papier.rand));
                c.drawRect(bx + px * .75f, voet - bh + px * .75f, bx + dik - px * .75f, voet, fill(rug));
                c.drawRect(bx + px * .75f, voet - bh * .74f, bx + dik - px * .75f, voet - bh * .74f + px * 1.5f, fill(Papier.op(rug)));
            }
            // how many there are stands on the tab of the console, and the spines show it
            String tekst = shortCode(code);
            float b = Math.min(cw - 4, Papier.etiketBreed(null, tekst, 17));
            if (i % kol == 0)
                Papier.liniaal(c, r.left + px * 3, voet, r.right - px * 3, px * 4);
            if (kort > cw - 3)
                text(c, tekst, x + cw / 2, voet + 14, 11, cw, Papier.inkt, bold, true);
            else
                Papier.etiket(c, null, tekst, x + (cw - b) / 2, voet + 12, 17, Papier.kaart, Papier.inkt, b);
        }
    }
    /** The games of the list below, in the same order. */
    private List<Item> opPlank() {
        List<Item> l = new ArrayList<>();
        for (Row r : rows)
            if (r.item != null && !r.child)
                l.add(r.item);
        return l;
    }
    /** The first of them on the shelves, each with the thing they are sorted by. */
    private void planken(Canvas c, RectF r, List<Item> spellen) {
        List<Game> dozen = new ArrayList<>();
        List<String> slips = new ArrayList<>();
        for (Item it : spellen.subList(0, Math.min(15, spellen.size()))) {
            Matcher d = DISC.matcher(it.rom.name);
            haalHoes(it.resolved);
            dozen.add(it.resolved);
            slips.add(d.find() ? "Disc " + d.group(1) : sortMode == 3 ? shortCode(it.rom.system) : sortMode == 2
                    ? it.title.substring(0, Math.min(1, it.title.length())).toUpperCase(Locale.ROOT) : maat(it.rom.size));
        }
        BiebBlad.planken(c, r, dozen, slips);
    }
    private static final Pattern DISC = Pattern.compile("(?i)\\(dis[ck]\\s*(\\d+)");
    /** Empty shelves with Dop: he waits, or looks for games. */
    private long legeKast(Canvas c, RectF r, boolean zoekt) {
        float px = Papier.px(c);
        long nu = android.os.SystemClock.uptimeMillis();
        boolean leeft = Motion.enabled();
        BiebBlad.kastwand(c, r);
        int rij = r.height() > 150 ? 3 : 2;
        float ch = (r.height() - px * 6) / rij, hoog = Math.min(ch - px * 6, 16 * px * 5);
        int keer = Math.max(1, (int) Math.floor(hoog / (16 * px)));
        float maat = 16 * px * keer;
        for (int i = 0; i < rij; i++)
            Papier.liniaal(c, r.left + px * 3, r.top + px * 4 + (i + 1) * ch - px * 7, r.right - px * 3, px * 5);
        int plank = zoekt && leeft ? (int) (nu / 2600 % rij) : rij - 1;
        float voet = r.top + px * 4 + (plank + 1) * ch - px * 7, van = r.left + maat * .6f, tot = r.right - maat * (zoekt ? .95f : .6f);
        float deel = zoekt ? leeft ? nu % 2600 / 2600f : .5f : .3f, x = Papier.stipX(van + deel * (tot - van));
        boolean knip = leeft && nu % 3600 < 180;
        Dop.teken(c, zoekt ? Dop.REN : knip ? Dop.DICHT : Dop.RUST, zoekt ? Dop.tik(100) : 0, x, voet, maat, false);
        if (zoekt)
            icon(c, "search", x + maat * .62f, voet - maat * .55f, maat * .5f, Papier.inkt);
        return zoekt ? 66 : knip ? 180 - nu % 3600 : 3600 - nu % 3600;
    }
}
