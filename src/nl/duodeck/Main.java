package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

public final class Main extends Activity implements DisplayManager.DisplayListener {
    static Main live;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(8);
    final ExecutorService subPool = Executors.newFixedThreadPool(8);
    Net net = new Net(Net.HTTPS);
    SourceCheck check;
    final Map<String, SourceCheck.Result> recentChecks = new HashMap<>();
    SharedPreferences prefs;
    Vault vault;
    DisplayManager dm;
    DeckView primary, second;
    Presentation presentation;
    Panel panel;
    int screen = -1, blocked = -1, focus = -1, topFocus = -1, index;
    boolean swapped, active, started;
    AlertDialog current, modeDialog, busyDialog;
    LoadingOverlay.Handle busyHandle;
    void dismissBusy() {
        if (busyHandle != null) {
            LoadingOverlay.Handle h = busyHandle;
            busyHandle = null;
            h.dismiss();
        }
        if (busyDialog != null) {
            try {
                if (busyDialog.isShowing())
                    busyDialog.dismiss();
            } catch (Exception ignored) {
            }
            busyDialog = null;
        }
        if (second != null) {
            View veil = second.findViewWithTag("busyOverlay");
            if (veil != null)
                second.removeView(veil);
        }
    }
    String currentTitle = "";
    Game currentGame;
    List<Game> versions;
    int option;
    Sheets sheets;
    SoundEngine sound;
    Downloads downloadsMgr;
    Library libraryMgr;
    GameInfo gameInfoMgr;
    final Nav nav = new Nav(this);
    final Controls controls = new Controls(this);
    final Browser browser = new Browser(this);
    final Connections links = new Connections(this);
    static final ExecutorService catalogIO = Executors.newSingleThreadExecutor();
    // Home uses id, recent per-system public catalogues use id+code. No search terms or filenames as keys.
    final Map<String, Offline> copies = new Offline.Recent();
    final CatalogueNetwork network = new CatalogueNetwork(this);
    final Map<String, Long> updated = new HashMap<>();
    final List<Source> sources = new ArrayList<>();
    final Map<String, List<Game>> feeds = new LinkedHashMap<>();
    // Provisional results are never part of a live feed, a saved snapshot, or its paging cursor.
    List<Game> archiveLabels = Collections.emptyList(), localLabels = Collections.emptyList();
    private final ExecutorService lookupIO = Executors.newSingleThreadExecutor();
    private boolean indexReading;
    Boolean indexScheduled;
    private void readLocal(int gen, String term, List<String> targets) {
        if (net.index == null || net.transport != Net.HTTPS || term.isEmpty() || targets.isEmpty())
            return;
        List<String> types = new ArrayList<>();
        for (Source s : sources)
            if (s.builtinRomSite() && enabled(s) && !s.type.equals(InternetArchive.TYPE))
                types.add(s.type);
        if (types.isEmpty())
            return;
        SearchIndex db = net.index;
        AtomicBoolean cancel = shelfCancel;
        indexReading = true;
        lookupIO.execute(() -> {
            List<Game> result = Collections.emptyList();
            try {
                result = db.cards(targets, types, term, 240, cancel);
            } catch (java.io.InterruptedIOException ignored) {
                // A newer scope owns the shelf now.
            }
            List<Game> labels = result;
            ui.post(() -> {
                if (gen != generation || live != this || cancel.get())
                    return;
                indexReading = false;
                if (!labels.isEmpty()) {
                    localLabels = labels;
                    vulAan();
                } else if (pending == 0)
                    status();
            });
        });
    }

    private void indexCards(Source s, String scope, int depth, List<Game> rows) {
        SearchIndex db = net.index;
        if (db == null || net.transport != Net.HTTPS || rows.isEmpty() || !s.builtinRomSite()
                || !enabled(s) || InternetArchive.ID.equals(s.id))
            return;
        long at = System.currentTimeMillis();
        catalogIO.execute(() -> db.recordCards(s.type, scope, depth, rows, at));
    }
    final Map<String, String> errors = new LinkedHashMap<>();
    List<Group> rows = new ArrayList<>();
    List<String> filters = new ArrayList<>();
    String query = "", filter = "Alles";
    Set<String> stars;
    int generation, pending, authGeneration;
    static final String WITH_FILE = "↓";
    /** The choice stays on the first game, the best one, until he moves himself. */
    boolean followFirst = true;
    String restore = "";
    String folderSystem;
    Runnable afterFolder;
    Systems.RootState rootState;
    int rootScanGen;
    boolean rootScanning;
    String rootScanningUri = "";
    String bluePlatformsLoaded = "";
    int bluePage = 1;
    boolean blueHasMore, blueLoadingMore;
    SourcePages directPages = new SourcePages();
    ArchiveFlow archiveFlow;
    private AtomicBoolean shelfCancel = new AtomicBoolean();
    /** The place each game had when the next page of the shop came in: what he has passed stays there, the rest goes under it. */
    Map<String, Integer> lading = new HashMap<>();
    /** Down on the last game while more was on its way: the next one is chosen as soon as it is there. */
    boolean wilVerder;
    /** Fetching the next page went wrong: nothing asks for it by itself until he does. */
    boolean laadMis;
    Job job;
    Store store;
    Set<String> local = new HashSet<>();
    volatile Map<String, OwnedRoms.Entry> owned = Collections.emptyMap();
    volatile Addons.ScanResult ownedAddons = Addons.ScanResult.EMPTY;
    final Voorraad voorraad = new Voorraad(this);
    volatile long freeStorageBytes = -1L;
    List<Addons.LocalFile> addonsFor(Game g) {
        if (g == null)
            return Collections.emptyList();
        OwnedRoms.Entry oe = ownedFile(g);
        String fileHint = (oe != null && !oe.name.isEmpty()) ? oe.name : g.file;
        List<Addons.LocalFile> matched = ownedAddons.forGame(g.system, g.title, fileHint);
        if (oe != null && g.file != null && !g.file.isEmpty() && !g.file.equals(fileHint)) {
            List<Addons.LocalFile> extra = ownedAddons.forGame(g.system, g.title, g.file);
            if (!extra.isEmpty()) {
                if (matched.isEmpty())
                    return extra;
                Set<String> seen = new HashSet<>();
                List<Addons.LocalFile> merged = new ArrayList<>(matched.size() + extra.size());
                for (Addons.LocalFile lf : matched)
                    if (seen.add(lf.docId.isEmpty() ? lf.name : lf.docId))
                        merged.add(lf);
                for (Addons.LocalFile lf : extra)
                    if (seen.add(lf.docId.isEmpty() ? lf.name : lf.docId))
                        merged.add(lf);
                return merged;
            }
        }
        return matched;
    }
    boolean isOwned(Game g) {
        return g != null && (local.contains(g.key()) || ownedFile(g) != null);
    }
    OwnedRoms.Entry ownedFile(Game g) {
        // asked for every cover on every frame; the map is replaced after a scan, on any thread
        Map<String, OwnedRoms.Entry> kaart = owned;
        if (g == null)
            return null;
        OwnedRoms.Bezit b = g.bezit;
        if (b == null || b.kaart != kaart || !Objects.equals(b.file, g.file) || !Objects.equals(b.editie, g.edition)) {
            String file = g.file, editie = g.edition;
            g.bezit = b = new OwnedRoms.Bezit(kaart, file, editie, OwnedRoms.match(kaart, g));
        }
        return b.entry;
    }
    int ownedCount(String system) {
        if (system == null || system.isEmpty())
            return 0;
        String prefix = system + "|";
        int n = 0;
        for (String k : owned.keySet())
            if (k.startsWith(prefix))
                n++;
        return n;
    }
    String freeSpaceLabel() {
        long b = freeStorageBytes;
        if (b <= 0L)
            return "";
        return Main.maat(b) + " vrij";
    }
    /** Pre-download space check: warns when free space is below estimated download + extraction headroom. */
    String storageWarning(Game g) {
        if (g == null || isOwned(g) || freeStorageBytes <= 0L || g.bytes <= 0L)
            return "";
        String ext = Systems.ext(g.file);
        boolean archive = "zip".equals(ext) || "7z".equals(ext);
        boolean unpack = archive && !Systems.keep(prefs, g.system);
        long needed = unpack ? (long) (g.bytes * 2.15) : (long) (g.bytes * 1.10);
        needed = Math.max(needed, g.bytes + 64L * 1024L * 1024L);
        if (freeStorageBytes >= needed)
            return "";
        return "Weinig opslag: ~" + Main.maat(needed)
                + " nodig · nog " + freeSpaceLabel();
    }
    static long queryFreeStorage(Context app, SharedPreferences p) {
        try {
            String root = p == null ? null : p.getString("map." + Systems.ROOT, null);
            if (root != null) {
                Uri tree = Uri.parse(root);
                String docId = DocumentsContract.getTreeDocumentId(tree);
                int colon = docId.indexOf(':');
                String vol = colon > 0 ? docId.substring(0, colon) : "";
                if (!vol.isEmpty() && tree.getAuthority() != null) {
                    String[] cols = {
                            DocumentsContract.Root.COLUMN_ROOT_ID,
                            DocumentsContract.Root.COLUMN_AVAILABLE_BYTES};
                    try (android.database.Cursor cur = app.getContentResolver().query(
                            DocumentsContract.buildRootsUri(tree.getAuthority()), cols, null, null, null)) {
                        if (cur != null) {
                            while (cur.moveToNext()) {
                                if (vol.equalsIgnoreCase(cur.getString(0)) && !cur.isNull(1)) {
                                    long avail = cur.getLong(1);
                                    if (avail > 0L)
                                        return avail;
                                }
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (!vol.isEmpty() && !"primary".equalsIgnoreCase(vol) && vol.matches("[A-Za-z0-9_-]{3,32}")) {
                    File sd = new File("/storage/" + vol);
                    if (sd.exists()) {
                        StatFs st = new StatFs(sd.getPath());
                        return st.getAvailableBytes();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        try {
            File ext = Environment.getExternalStorageDirectory();
            if (ext != null && ext.exists())
                return new StatFs(ext.getPath()).getAvailableBytes();
        } catch (Exception ignored) {
        }
        try {
            return new StatFs(app.getFilesDir().getPath()).getAvailableBytes();
        } catch (Exception ignored) {
            return -1L;
        }
    }
    Runnable afterNotifications, authResume;
    DeckView topDeck() {
        return dual() && swapped ? second : primary;
    }
    /** The pop-up page; shared, so opening a game does not make the page fold again. */
    final Toneel toneel = new Toneel();
    void invalidateTop(boolean onAnim) {
        DeckView top = topDeck();
        if (top == null)
            return;
        if (onAnim) {
            top.postInvalidateOnAnimation();
            if (top.getChildAt(0) instanceof ContextCard)
                top.getChildAt(0).postInvalidateOnAnimation();
        } else {
            top.invalidate();
            if (top.getChildAt(0) instanceof ContextCard)
                top.getChildAt(0).invalidate();
        }
    }
    void refreshLocal() {
        Context app = getApplicationContext();
        // a running transfer keeps its own thread busy until it ends; there is nothing to recover then either
        java.util.function.Consumer<Runnable> waar = Transfer.current == null ? Transfer.io::execute : this::async;
        waar.accept(() -> {
            if (!BackgroundRunner.isRunning() && Transfer.current == null)
                Transfer.recover(app);
            SharedPreferences sp = Transfer.prefs(app);
            Library.loadMetaCache(app);
            Voorraad.Ronde ronde = voorraad.lees(app, sp);
            long freeBytes = queryFreeStorage(app, sp);
            ui.post(() -> {
                if (live == this) {
                    voorraad.neemRonde(ronde);
                    freeStorageBytes = freeBytes;
                    bezitVeranderd();
                }
            });
        });
    }
    /** What stands in the ROM folders was read again: every page that shows it looks once more. */
    void bezitVeranderd() {
        // refresh() looks itself whether a page of the game is in sight
        if (store != null)
            store.refresh();
        if (libraryMgr != null)
            libraryMgr.vernieuwd();
        if (hideOwned)
            render();
        else
            status();
    }
    void playSfx(int id) {
        if (sound != null)
            sound.play(id);
    }
    void notificationOption(Runnable begin) {
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) {
            // the page that asked is gone when the answer comes; what follows keeps the same way back
            Nav.Page back = nav.parent();
            afterNotifications = () -> {
                Nav.Page oud = nav.through;
                nav.through = back;
                try {
                    begin.run();
                } finally {
                    nav.through = oud;
                }
            };
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 45);
        } else
            begin.run();
    }
    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] grants) {
        super.onRequestPermissionsResult(code, names, grants);
        if (code == 45 && afterNotifications != null) {
            Runnable start = afterNotifications;
            afterNotifications = null;
            start.run();
        }
    }
    String notice = "";
    int noticeId;

    static void fullscreen(Window w) {
        if (w == null)
            return;
        WindowManager.LayoutParams lp = w.getAttributes();
        if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            w.setAttributes(lp);
        }
        w.setDecorFitsSystemWindows(false);
        if (w.peekDecorView() == null)
            return;
        WindowInsetsController c = w.getInsetsController();
        if (c != null) {
            c.hide(WindowInsets.Type.systemBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            // Top bars are always crimson or obsidian (white status icons); light bottom nav bar uses dark icons.
            int light = Scene.night ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance(light,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }
    }
    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        // old updates are cleared away next to the start, not before the first frame
        File bewaarmap = getCacheDir();
        ArchiveCache.init(bewaarmap);
        ArchiveOrder.init(getAssets());
        Transfer.io.execute(() -> {
            ArchiveCache.trim(false);
            File[] obsolete = bewaarmap.listFiles((dir, n) -> n.matches("update-[0-9-]+[.]apk"));
            if (obsolete != null)
                for (File f : obsolete)
                    if (System.currentTimeMillis() - f.lastModified() > 3600000)
                        f.delete();
        });
        Intent incoming = getIntent();
        if (Intent.ACTION_VIEW.equals(incoming.getAction()))
            setIntent(new Intent(this, Main.class));
        live = this;
        prefs = getSharedPreferences("deck", 0);
        T.init(this, prefs);
        // only these keys change which consoles show; preferences hold their listeners weakly, so it is a field
        prefLuister = (p, sleutel) -> {
            if (sleutel == null || sleutel.startsWith("hide.") || sleutel.startsWith("map.") || sleutel.equals("followRoot"))
                prefVersie++;
            if (sleutel == null || sleutel.startsWith("map.") || sleutel.startsWith("addonMap."))
                voorraad.veranderd();
        };
        prefs.registerOnSharedPreferenceChangeListener(prefLuister);
        sound = new SoundEngine(this, prefs);
        Systems.init(this);
        Guide.init(this);
        net.prefs = prefs;
        net.index = SearchIndex.of(this);
        lookupIO.execute(net.index::warm);
        vault = new Vault(this);
        applyTheme();
        voorraad.haalOp();
        dm = getSystemService(DisplayManager.class);
        swapped = prefs.getBoolean("swap", false);
        stars = new HashSet<>(prefs.getStringSet("stars", Collections.emptySet()));
        Offline.cleanupLegacy(this, prefs, stars);
        filter = prefs.getString("filter", "Alles");
        if (!"Alles".equals(filter) && !"★".equals(filter) && !WITH_FILE.equals(filter)
                && !Systems.entries.containsKey(filter))
            filter = "Alles";
        query = prefs.getString("query", "");
        folderSystem = prefs.getString("picker", null);
        migrateSources();
        Scene.load(this);
        sheets = new Sheets(this);
        primary = new DeckView(this, this, false);
        setContentView(primary);
        fullscreen(getWindow());
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        if (prefs.contains("jobId") && vault.has(Vault.ACCOUNT))
            job = new Job();
        if (Systems.follows(prefs)) {
            bluePlatformsLoaded = "\0";
            scanRoot(false, () -> {
                if (generation == 0)
                    reload(true);
            });
        } else {
            reload(true);
            browser.load(filter, false);
        }
        if (vault.has(Vault.ACCOUNT))
            links.check(false);
        if (sources.isEmpty() && !libraryEnabled() && !prefs.getBoolean("introDone", false))
            primary.post(this::welcome);
        if (incoming != null && incoming.getBooleanExtra("openDownloads", false)) {
            incoming.removeExtra("openDownloads");
            primary.post(this::downloads);
        }
    }
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra("openDownloads", false)) {
            intent.removeExtra("openDownloads");
            ui.post(() -> {
                if (live == this && !isFinishing() && !isDestroyed())
                    downloads();
            });
        }
    }
    void migrateSources() {
        RomSources.cleanupLegacyUserSources(prefs);
        String raw = prefs.getString("sources", "[]");
        List<JSONObject> legacy = new ArrayList<>();
        sources.addAll(Catalog.loadSources(raw, legacy));
        boolean changed = false;
        if (!legacy.isEmpty()) {
            changed = true;
            try {
                JSONArray stored = new JSONArray(prefs.getString("legacySources", "[]"));
                Set<String> seen = new HashSet<>();
                for (int i = 0; i < stored.length(); i++) {
                    JSONObject o = stored.optJSONObject(i);
                    if (o != null)
                        seen.add(o.toString());
                }
                for (JSONObject o : legacy)
                    if (seen.add(o.toString()))
                        stored.put(o);
                prefs.edit().putString("legacySources", stored.toString()).apply();
            } catch (Exception ignored) {
            }
        }
        for (RomSources.Spec spec : RomSources.SPECS) {
            int existingIdx = -1;
            for (int si = 0; si < sources.size(); si++) {
                if (spec.type.equals(sources.get(si).type)) {
                    existingIdx = si;
                    break;
                }
            }
            String expectedId = RomSources.id(spec.type);
            if (existingIdx < 0) {
                try {
                    Source ns = RomSources.source(spec.type);
                    sources.add(ns);
                    if (!prefs.contains("on." + ns.id)) {
                        boolean legacyOn = prefs.getBoolean("on." + spec.type, true);
                        prefs.edit().putBoolean("on." + ns.id, legacyOn).apply();
                    }
                    changed = true;
                } catch (Exception ignored) {
                }
            } else if (!expectedId.equals(sources.get(existingIdx).id)) {
                // Migrate legacy un-coloned IDs (e.g. "romsfun" -> "romsfun:") while preserving user's toggle!
                try {
                    String oldId = sources.get(existingIdx).id;
                    boolean wasOn = prefs.getBoolean("on." + oldId, true);
                    sources.set(existingIdx, RomSources.source(spec.type));
                    prefs.edit().putBoolean("on." + expectedId, wasOn).remove("on." + oldId).apply();
                    changed = true;
                } catch (Exception ignored) {
                }
            }
        }
        SharedPreferences.Editor cleanEd = null;
        for (String retired : Catalog.RETIRED_BUILTIN) {
            String k1 = "on." + retired + ":", k2 = "on." + retired;
            if (prefs.contains(k1) || prefs.contains(k2)) {
                if (cleanEd == null)
                    cleanEd = prefs.edit();
                cleanEd.remove(k1).remove(k2);
            }
        }
        if (cleanEd != null)
            cleanEd.apply();
        // Keep only vetted built-in ROM sources ordered by priority.
        if (sources.removeIf(s -> !s.builtinRomSite()))
            changed = true;
        List<Source> ordered = new ArrayList<>(sources);
        ordered.sort(Comparator.comparingInt(Main::sourcePriority));
        if (!ordered.equals(sources)) {
            sources.clear();
            sources.addAll(ordered);
            changed = true;
        }
        if (changed)
            saveSources();
        else {
            try {
                if (new JSONArray(raw).length() != sources.size())
                    saveSources();
            } catch (Exception ignored) {
                saveSources();
            }
        }
    }
    static int sourcePriority(Source s) {
        return RomSources.is(s) ? RomSources.priority(s) : 100;
    }
    int activeRomSourceCount() {
        int n = 0;
        for (Source s : sources)
            if (s.builtinRomSite() && enabled(s))
                n++;
        return n;
    }
    String activeRomSummary() {
        List<String> names = new ArrayList<>();
        for (Source s : sources) {
            if (s.builtinRomSite() && enabled(s))
                names.add(s.name);
        }
        if (names.isEmpty())
            return "Geen bron actief";
        if (names.size() > 3)
            return String.join(", ", names.subList(0, 3)) + " en " + (names.size() - 3) + " andere.";
        return String.join(", ", names);
    }
    private SourceCoverage coverage;
    SourceCoverage coverage() {
        Set<String> types = new HashSet<>();
        for (Source s : sources)
            if (RomSources.is(s) && enabled(s))
                types.add(s.type);
        if (coverage == null || !coverage.matches(types))
            coverage = new SourceCoverage(types);
        return coverage;
    }
    List<String> visibleActiveSystems() {
        SourceCoverage active = coverage();
        List<String> out = new ArrayList<>();
        for (String code : visiblePlatforms())
            if (active.active(code))
                out.add(code);
        return out;
    }
    Source blueSource() {
        for (Source s : sources)
            if (BlueRoms.is(s))
                return s;
        return null;
    }
    /** Which consoles show, worked out once for one root folder, list of systems and state of the preferences. */
    private static final class Zicht {
        final Systems.RootState wortel;
        final List<String> alle, lijst, blauw;
        final int versie;
        final Set<String> set;
        final String sleutel, blauwSleutel;
        Zicht(SharedPreferences p, Systems.RootState wortel, int versie) {
            this.wortel = wortel;
            this.versie = versie;
            alle = Systems.all;
            lijst = Collections.unmodifiableList(Systems.visibleList(p, wortel));
            set = new HashSet<>(lijst);
            List<String> uit = new ArrayList<>();
            for (String code : lijst)
                if (BlueRoms.playable(code))
                    uit.add(code);
            blauw = Collections.unmodifiableList(uit);
            sleutel = String.join(",", lijst);
            blauwSleutel = String.join(",", blauw);
        }
    }
    private Zicht zicht;
    private int prefVersie;
    private SharedPreferences.OnSharedPreferenceChangeListener prefLuister;
    private Zicht zicht() {
        // the listener hears of changes on the main thread, so only there is a kept answer to be trusted
        if (prefLuister == null || Looper.myLooper() != Looper.getMainLooper())
            return new Zicht(prefs, rootState, prefVersie);
        Zicht z = zicht;
        if (z == null || z.wortel != rootState || z.alle != Systems.all || z.versie != prefVersie)
            zicht = z = new Zicht(prefs, rootState, prefVersie);
        return z;
    }
    boolean platformVisible(String code) {
        if (Looper.myLooper() != Looper.getMainLooper())
            return Systems.visible(prefs, rootState, code);
        return zicht().set.contains(code);
    }
    List<String> visiblePlatforms() {
        return zicht().lijst;
    }
    String visibleKey() {
        return zicht().sleutel;
    }
    List<String> visibleBlueSystems() {
        return zicht().blauw;
    }
    String visibleBlueKey() {
        return zicht().blauwSleutel;
    }
    String platformStatus(String code) {
        if (!Systems.hasFolder(code))
            return "Geen bekende map";
        if (!Systems.enabled(prefs, code))
            return "Uitgeschakeld";
        if (Systems.follows(prefs)) {
            if (rootState == null || rootState.loading)
                return "Scannen…";
            if (!rootState.ready)
                return "Hoofdmap fout";
            if (rootState.folders.conflicts.contains(code))
                return "Mapconflict";
            if (!rootState.folders.known.containsKey(code))
                return "Niet in hoofdmap";
        }
        return "Actief";
    }
    String platformReason(String code) {
        if (!Systems.hasFolder(code))
            return "Voor dit platform is nog geen bekende systeemmap.";
        if (!Systems.enabled(prefs, code))
            return "Dit platform staat uit bij Zichtbare platformen.";
        if (Systems.follows(prefs)) {
            if (rootState == null || rootState.loading)
                return "De hoofdmap wordt nog gescand.";
            if (!rootState.ready)
                return rootState.error;
            if (rootState.folders.conflicts.contains(code))
                return "Er is een mapconflict in je hoofdmap voor " + Systems.folder(code) + ".";
            if (!rootState.folders.known.containsKey(code))
                return "De map " + Systems.folder(code) + " ontbreekt in je hoofdmap.";
        }
        return "";
    }
    String platformEmptyReason() {
        if (Systems.follows(prefs)) {
            if (rootState == null || rootState.loading)
                return "De hoofdmap wordt gescand…";
            if (!rootState.ready)
                return rootState.error;
            if (rootState.folders.known.isEmpty())
                return "Geen bekende systeemmappen gevonden in je hoofdmap.";
        }
        return "Alle gevonden platformen staan uit.";
    }
    void scanRoot(boolean notify) {
        scanRoot(notify, null);
    }
    void scanRoot(boolean notify, Runnable after) {
        if (!Systems.follows(prefs)) {
            rootScanGen++;
            rootScanning = false;
            rootScanningUri = "";
            rootState = null;
            if (after != null)
                after.run();
            return;
        }
        String uri = prefs.getString("map." + Systems.ROOT, null);
        if (uri == null) {
            rootScanGen++;
            rootScanning = false;
            rootScanningUri = "";
            rootState = null;
            if (after != null)
                after.run();
            return;
        }
        int gen = ++rootScanGen;
        rootScanning = true;
        rootScanningUri = uri;
        String beforeBlue = bluePlatformsLoaded;
        Systems.RootState prev = rootState;
        boolean keep = prev != null && prev.ready && Objects.equals(prev.uri, uri);
        if (!keep)
            rootState = new Systems.RootState(uri, true, false, "", null);
        async(() -> {
            Systems.Folders found = null;
            String err = "";
            try {
                found = Systems.scan(getContentResolver(), Uri.parse(uri));
            } catch (Exception e) {
                err = message(e);
            }
            Systems.Folders result = found;
            String failure = err;
            ui.post(() -> {
                if (gen == rootScanGen) {
                    rootScanning = false;
                    rootScanningUri = "";
                }
                if (live != this || gen != rootScanGen || !Systems.follows(prefs)
                        || !Objects.equals(uri, prefs.getString("map." + Systems.ROOT, null)))
                    return;
                boolean unchanged = failure.isEmpty() && keep
                        && prev.folders.known.equals(result.known)
                        && prev.folders.conflicts.equals(result.conflicts);
                if (failure.isEmpty()) {
                    Systems.syncChildren(prefs, uri, result);
                    rootState = new Systems.RootState(uri, false, true, "", result);
                    if (notify) {
                        int n = result.known.size();
                        toast(n == 0 ? "Geen bekende systeemmappen gevonden"
                                : n == 1 ? "1 platform gevonden" : n + " platformen gevonden");
                    }
                } else {
                    rootState = new Systems.RootState(uri, false, false, failure, null);
                    // the empty shelf gives this reason itself; an open page covers it
                    if (notify && current != null && current.isShowing())
                        toast(failure);
                }
                if (!unchanged)
                    onPlatformsChanged(beforeBlue);
                if (platformVisible(filter) && Guide.all.containsKey(filter) && !browser.here())
                    browser.load(filter, false);
                if (after != null)
                    after.run();
            });
        });
    }
    void onPlatformsChanged() {
        onPlatformsChanged(bluePlatformsLoaded);
    }
    void onPlatformsChanged(String priorBlueKey) {
        if (!"Alles".equals(filter) && !"★".equals(filter) && !WITH_FILE.equals(filter)
                && !platformVisible(filter)) {
            browser.close();
            filter = "Alles";
        }
        boolean hasExtra = false;
        for (Source s : sources)
            if (enabled(s) && RomSources.is(s) && !BlueRoms.is(s)) {
                hasExtra = true;
                break;
            }
        boolean blueChanged = BlueRoms.enabled(this) > 0
                && (!Objects.equals(priorBlueKey, visibleBlueKey()) || !blueLoaded.equals(blueState()));
        boolean extraChanged = hasExtra
                && (generation == 0 || feeds.isEmpty() || !extraLoaded.equals(extraState()));
        if (blueChanged || extraChanged)
            reload(false);
        else
            render();
    }
    AlertDialog greeting;
    private boolean ingekort;
    /** Nobody looks at the app now, and the game that runs instead needs the room. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (Media.ruimOp(level)) {
            ingekort = true;
            // Keep the live shelf. Historical views and previews are disposable when the system needs memory.
            standen.clear();
            voorlopig = Collections.emptyMap();
            copies.clear();
        }
    }
    /** The covers in sight that had to make room come back from the disk. */
    private void haalTerug() {
        ingekort = false;
        DeckView s = shelf();
        if (s == null)
            return;
        android.widget.AbsListView lijst = s.listShelf != null ? s.listShelf : s.solo != null ? s.solo.phone : null;
        if (lijst != null)
            for (int i = Math.min(lijst.getLastVisiblePosition(), rows.size() - 1); i >= Math.max(0, lijst.getFirstVisiblePosition()); i--)
                Media.load(this, rows.get(i).first());
        s.selection(false);
    }
    @Override
    public void onStart() {
        super.onStart();
        started = true;
        dm.registerDisplayListener(this, ui);
        controls.start();
        network.start();
        sync();
    }
    @Override
    public void onResume() {
        super.onResume();
        active = true;
        network.schedule();
        if (sound != null)
            sound.onResume();
        controls.detect();
        links.refreshIfNeeded();
        refreshLocal();
        if (Systems.follows(prefs)) {
            String curRoot = prefs.getString("map." + Systems.ROOT, null);
            if (!rootScanning || !Objects.equals(curRoot, rootScanningUri))
                scanRoot(false);
        }
        blocked = -1;
        sync();
        if (ingekort)
            haalTerug();
        if (job != null)
            job.resume();
        else if (DownloadQueue.hasUnpaused(this))
            BackgroundRunner.pump(this);
        if (authResume != null)
            authResume.run();
    }
    @Override
    public void onPause() {
        active = false;
        houd.laat();
        if (job != null)
            ui.removeCallbacks(job.retryPoll);
        if (sound != null)
            sound.onPause();
        super.onPause();
    }
    @Override
    public void onStop() {
        started = false;
        dm.unregisterDisplayListener(this);
        controls.stop();
        network.stop();
        disconnect();
        super.onStop();
    }
    @Override
    public void onDestroy() {
        if (store != null)
            store.stopLookup();
        lookupIO.shutdownNow();
        if (live == this)
            live = null;
        generation++;
        if (check != null)
            check.close();
        Net.cancelActive(shelfCancel);
        authGeneration++;
        authResume = null;
        if (MediaLightbox.active != null && MediaLightbox.active.m == this)
            MediaLightbox.active.dismiss();
        AlertDialog oldCur = current;
        current = null;
        modeDialog = null;
        if (oldCur != null) {
            try {
                oldCur.dismiss();
            } catch (Exception ignored) {
            }
        }
        dismissBusy();
        disconnect();
        if (sound != null)
            sound.release();
        ui.removeCallbacksAndMessages(null);
        if (prefLuister != null)
            prefs.unregisterOnSharedPreferenceChangeListener(prefLuister);
        pool.shutdownNow();
        subPool.shutdownNow();
        super.onDestroy();
    }
    @Override
    public void onWindowFocusChanged(boolean b) {
        super.onWindowFocusChanged(b);
        if (b) {
            fullscreen(getWindow());
            // whatever lay over the shelf is gone
            if (primary != null)
                primary.invalidate();
        }
    }
    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (sheets != null)
            sheets.metrics();
        applyTheme();
        if (busyHandle != null)
            busyHandle.resize();
        ui.post(this::sync);
    }
    public void onDisplayAdded(int id) {
        blocked = -1;
        ui.post(this::sync);
    }
    public void onDisplayRemoved(int id) {
        if (id == screen)
            disconnect();
        ui.post(this::sync);
    }
    public void onDisplayChanged(int id) {
        ui.post(this::sync);
    }
    boolean dual() {
        return second != null;
    }
    void disconnect() {
        screen = -1;
        second = null;
        clampTopFocus();
        if (presentation != null) {
            Presentation old = presentation;
            presentation = null;
            try {
                old.dismiss();
            } catch (Exception ignored) {
            }
        }
        if (panel != null) {
            Panel old = panel;
            panel = null;
            if (!old.isFinishing() && !old.isDestroyed())
                old.finishAndRemoveTask();
        }
        if (started && !isDestroyed()) {
            if (primary != null)
                primary.rebuild();
            if (gameInfoMgr != null && gameInfoMgr.visible())
                gameInfoMgr.mountSoloFullScreen();
            if (modeDialog != null)
                refreshModeMenu();
            // what is being waited for goes on, so the waiting page does too
            if (busyHandle != null)
                busyHandle.volg();
        }
    }
    void attach(Panel p) {
        if (p.target != screen)
            return;
        panel = p;
        second = p.deck;
        refreshModeMenu();
        primary.rebuild();
        second.rebuild();
        if (busyHandle != null)
            busyHandle.volg();
    }
    void detach(Panel p) {
        if (p == panel) {
            blocked = screen;
            disconnect();
        }
    }
    void sync() {
        if (!started || isFinishing() || isDestroyed())
            return;
        Display curDisplay = getDisplay();
        if (curDisplay == null)
            return;
        int local = curDisplay.getDisplayId(), preferred = prefs.getInt("display", -1);
        Display target = null;
        for (Display d : dm.getDisplays()) {
            int id = d.getDisplayId();
            if (id == local || !d.isValid() || d.getState() != Display.STATE_ON || preferred == -2)
                continue;
            if (id == preferred) {
                target = d;
                break;
            }
            if ((d.getFlags() & Display.FLAG_PRIVATE) != 0)
                continue;
            if (target == null || id == 2)
                target = d;
        }
        if (target == null || target.getDisplayId() == blocked) {
            if (screen != -1 || (primary != null && primary.mode != 0))
                disconnect();
            return;
        }
        if (screen == target.getDisplayId())
            return;
        disconnect();
        screen = target.getDisplayId();
        int id = screen;
        Presentation created = null;
        try {
            int presTheme = Scene.night
                    ? android.R.style.Theme_Material_NoActionBar
                    : android.R.style.Theme_Material_Light_NoActionBar;
            Presentation p = new Presentation(this, target, presTheme) {
                @Override
                public boolean dispatchGenericMotionEvent(MotionEvent e) {
                    stick.volg(e);
                    return super.dispatchGenericMotionEvent(e);
                }
                @Override
                public boolean dispatchKeyEvent(KeyEvent e) {
                    if (key(e))
                        return true;
                    // Never allow keys to leak to Presentation's root view while a dialog is open!
                    if (current != null && current.isShowing())
                        return true;
                    return super.dispatchKeyEvent(e);
                }
                @Override
                public void onBackPressed() {
                    back();
                }
            };
            created = p;
            DeckView other = new DeckView(p.getContext(), this, true);
            p.setContentView(other);
            p.setOnDismissListener(d -> {
                if (presentation == p) {
                    presentation = null;
                    disconnect();
                    ui.postDelayed(this::sync, 400);
                }
            });
            p.show();
            presentation = p;
            fullscreen(p.getWindow());
            second = other;
            demp(MediaLightbox.active != null);
            refreshModeMenu();
            if (Build.VERSION.SDK_INT >= 33)
                p.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
            primary.rebuild();
            other.rebuild();
            if (busyHandle != null)
                busyHandle.volg();
        } catch (RuntimeException e) {
            if (presentation != null) {
                try {
                    presentation.dismiss();
                } catch (Exception ignored) {
                }
                presentation = null;
            } else if (created != null) {
                try {
                    created.dismiss();
                } catch (Exception ignored) {
                }
            }
            second = null;
            try {
                Intent i =
                        new Intent(this, Panel.class)
                                .putExtra("screen", id)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle());
                ui.postDelayed(() -> {
                    if (live == this && started && !isFinishing() && !isDestroyed()
                            && screen == id && second == null) {
                        blocked = id;
                        disconnect();
                        toast("Gebruik één scherm of activeer het tweede in Android.");
                    }
                }, 2200);
            } catch (RuntimeException denied) {
                blocked = id;
                disconnect();
                toast("Android laat alleen één scherm toe.");
            }
        }
    }
    boolean duoMode() {
        return prefs.getInt("display", -1) != -2;
    }
    void setDuo(boolean duo) {
        if (duo == duoMode())
            return;
        boolean leavingSecond = !duo && dual() && current == modeDialog && modeDialog != null;
        SharedPreferences.Editor edit = prefs.edit();
        if (!duo)
            edit.putInt("duoDisplay", prefs.getInt("display", -1));
        edit.putInt("display", duo ? prefs.getInt("duoDisplay", -1) : -2).apply();
        blocked = -1;
        sync();
        if (modeDialog != null && current == modeDialog) {
            if (nav.page != null)
                nav.page.row = 0;
            appearance();
        }
        // Dismissing a touched Presentation otherwise leaves the gamepad on the other launcher's window.
        // Only a deliberate change from the in-app switch may bring this existing task back to the front.
        if (leavingSecond && started && !isFinishing()) {
            Display cur = getDisplay();
            if (cur != null) {
                try {
                    startActivity(new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                            ActivityOptions.makeBasic().setLaunchDisplayId(cur.getDisplayId()).toBundle());
                } catch (RuntimeException ignored) {
                    toast("Tik op het hoofdscherm voor de controller.");
                }
            }
        }
    }
    void choosePanel() {
        Display cur = getDisplay();
        if (cur == null)
            return;
        int curId = cur.getDisplayId();
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Integer> ids = new ArrayList<>();
        for (Display d : dm.getDisplays()) {
            int id = d.getDisplayId();
            if (id == curId || !d.isValid() || d.getState() != Display.STATE_ON)
                continue;
            ids.add(id);
            labels.add(d.getName() + "   ·   " + id + (id == screen ? "   ·   Actief" : ""));
        }
        if (labels.size() <= 1) {
            appearance();
            return;
        }
        menu("Tweede scherm kiezen", labels, i -> {
            prefs.edit().putInt("display", ids.get(i)).apply();
            blocked = -1;
            sync();
            appearance();
        });
    }

    interface Choose {
        void at(int i);
    }
    interface Receive<T> {
        void got(T value) throws Exception;
    }
    void async(Runnable work) {
        if (!pool.isShutdown())
            pool.submit(work);
    }
    <T> void doWork(Callable<T> work, Receive<T> done) {
        doWork("Even laden…", "Verbinding maken, een ogenblik geduld.", false, work, done, null);
    }
    <T> void doWork(String title, String subtitle, Callable<T> work, Receive<T> done) {
        doWork(title, subtitle, true, work, done, null);
    }
    <T> void doWork(String title, String subtitle, Callable<T> work, Receive<T> done, Runnable onAbandoned) {
        doWork(title, subtitle, true, work, done, onAbandoned);
    }
    <T> void doWork(String title, String subtitle, boolean immediate, Callable<T> work, Receive<T> done) {
        doWork(title, subtitle, immediate, work, done, null);
    }
    <T> void doWork(String title, String subtitle, boolean immediate, Callable<T> work, Receive<T> done,
            Runnable onAbandoned) {
        if (isFinishing() || isDestroyed()) {
            if (onAbandoned != null)
                onAbandoned.run();
            return;
        }
        Nav.Page back = nav.parent();
        int screen = nav.serial;
        LoadingOverlay.Handle loader = immediate
                ? LoadingOverlay.show(this, title, subtitle)
                : LoadingOverlay.showDelayed(this, title, subtitle, 160L);
        async(() -> {
            try {
                T result = work.call();
                ui.post(() -> {
                    loader.dismiss();
                    if (live != this || isFinishing() || isDestroyed() || screen != nav.serial) {
                        if (onAbandoned != null)
                            onAbandoned.run();
                        return;
                    }
                    Nav.Page previous = nav.through;
                    nav.through = back;
                    try {
                        done.got(result);
                    } catch (Exception e) {
                        showWorkError(back, screen, e);
                    } finally {
                        nav.through = previous;
                    }
                });
            } catch (Throwable t) {
                Exception e = t instanceof Exception ? (Exception) t : new Problem("Bewerking mislukt.");
                ui.post(() -> {
                    loader.dismiss();
                    if (live == this && !isFinishing() && !isDestroyed() && screen == nav.serial)
                        showWorkError(back, screen, e);
                    else if (onAbandoned != null)
                        onAbandoned.run();
                });
            }
        });
    }
    void showWorkError(Nav.Page page, int screen, Exception problem) {
        if (screen != nav.serial)
            return;
        if (page == null) {
            toast(message(problem));
            return;
        }
        Nav.Page last = nav.through;
        nav.through = page;
        try {
            confirm("Niet gelukt", message(problem), "Sluiten", () -> {});
        } finally {
            nav.through = last;
        }
    }
    void toast(String msg) {
        notice = msg;
        int n = ++noticeId;
        melding.bij();
        if (primary != null)
            status();
        ui.postDelayed(() -> {
            if (n == noticeId)
                meldingWeg();
        }, 4500);
    }
    final Melding melding = new Melding(this);
    void meldingWeg() {
        notice = "";
        melding.bij();
        status();
    }
    /** The message as the line on the shelf has to tell it; empty while a slip already does. */
    String bericht() {
        return melding.hangt() ? "" : notice;
    }
    AlertDialog show(AlertDialog.Builder b, boolean secure) {
        if (MediaLightbox.active != null && MediaLightbox.active.m == this)
            MediaLightbox.active.dismiss();
        String pageKey = sheets.game != null ? (store != null ? store.base.key() : sheets.game.key())
                : (store != null && (GameInfo.TITLE.equals(sheets.title) || "ROM-map & opties".equals(sheets.title)
                        || "Andere bestanden".equals(sheets.title) || "Updates & DLC".equals(sheets.title))
                        ? store.base.key() : "");
        // photos that still stand open would hide another page and keep its keys
        if (MediaLightbox.active != null && !Objects.equals(sheets.title, currentTitle))
            MediaLightbox.active.dismiss();
        Nav.Page screen = nav.begin(sheets.title, sheets.game != null, pageKey);
        AlertDialog oud = current, d = b.create();
        int sheetAnim = getResources().getIdentifier("DeckSheetAnim", "style", getPackageName());
        // only the first page comes up from the shelf; after that one page takes the place of the other
        boolean eerste = oud == null || !oud.isShowing();
        d.getWindow().setWindowAnimations(sheetAnim != 0 && eerste && !dual() && Motion.enabled() ? sheetAnim : 0);
        current = d;
        currentTitle = sheets.title;
        currentGame = sheets.game;
        versions = null;
        option = 0;
        if (secure)
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.setOnCancelListener(x -> {
            if (current == d)
                nav.restore(screen.parent);
        });
        d.setOnDismissListener(x -> {
            if (check != null && check.dialog == d)
                check.close();
            if (modeDialog == d)
                modeDialog = null;
            if (store != null && store.dialog == d) {
                store.cancelMirrorPrefetch();
                if (current == d)
                    store.stopLookup();
            }
            if (current == d) {
                current = null;
                currentGame = null;
                versions = null;
                nav.page = null;
                network.schedule();
                melding.bij();
                primary.refresh();
                if (second != null)
                    second.refresh();
            }
        });
        d.setOnKeyListener((dlg, code, event) -> {
            invoer();
            controls.key(event);
            houd.volg(event);
            SoloPage activePage = SoloPage.get(d);
            if (activePage != null && event.getAction() == KeyEvent.ACTION_DOWN)
                activePage.listGlide.cancel();
            if (MediaLightbox.active != null && MediaLightbox.active.handleKey(event))
                return true;
            if (code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_BACK
                    || code == KeyEvent.KEYCODE_ESCAPE) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    if (downloadsMgr != null && downloadsMgr.visible() && downloadsMgr.collapseIfExpanded())
                        return true;
                    if (libraryMgr != null && libraryMgr.visible() && libraryMgr.collapseIfExpanded())
                        return true;
                    playSfx(SoundEngine.BACK);
                    terug(dlg);
                }
                return true;
            }
            if (dual() && second != null && second.getChildAt(0) instanceof Remote) {
                if (((Remote) second.getChildAt(0)).handleKey(event))
                    return true;
            }
            if (gameInfoMgr != null && gameInfoMgr.visible() && gameInfoMgr.handleSoloKey(event))
                return true;
            // Universal in-dialog shortcuts matching every on-screen button hint (Duo + Single-Screen)!
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (libraryMgr != null && libraryMgr.visible()) {
                    if (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1) {
                        libraryMgr.cycleSystem(code == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_BUTTON_THUMBL) {
                        libraryMgr.cycleSort();
                        return true;
                    }
                }
                if (gameInfoMgr != null && gameInfoMgr.visible()) {
                    if (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1) {
                        gameInfoMgr.stepPhoto(code == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
                        return true;
                    }
                    if (controls.isMediaKey(code)) {
                        gameInfoMgr.openLightbox();
                        return true;
                    }
                    if (controls.isFavKey(code)) {
                        gameInfoMgr.toggleFavorite();
                        return true;
                    }
                }
                if (store != null && store.visible()) {
                    if (controls.isFavKey(code)) {
                        store.toggleFavorite();
                        return true;
                    }
                    if (controls.isMediaKey(code)) {
                        MediaLightbox.openForGame(this, currentGame);
                        return true;
                    }
                }
            }
            if (DisplayChoice.key(this, d, code, event))
                return true;
            // Fix single-screen last-row DPAD_DOWN padding stall so 1 press moves straight to Terug!
            if (!(dual() && !swapped) && event.getAction() == KeyEvent.ACTION_DOWN) {
                ListView lv = d.getListView();
                if (lv != null && lv.hasFocus() && code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    int sel = lv.getSelectedItemPosition();
                    ListAdapter ad = lv.getAdapter();
                    if (ad != null && sel >= 0) {
                        int nextEnabled = -1;
                        for (int n = sel + 1; n < ad.getCount(); n++)
                            if (ad.isEnabled(n)) {
                                nextEnabled = n;
                                break;
                            }
                        if (nextEnabled < 0) {
                            Button backBtn = d.getButton(-2);
                            if (backBtn != null && backBtn.isShown() && backBtn.isFocusable()) {
                                backBtn.requestFocus();
                                playSfx(SoundEngine.MOVE);
                                return true;
                            }
                        }
                    }
                }
                if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    View focused = d.getCurrentFocus();
                    if (!(focused instanceof Inktdoos)) {
                        boolean moved = true;
                        if (lv != null && lv.hasFocus()) {
                            int sel = lv.getSelectedItemPosition();
                            ListAdapter ad = lv.getAdapter();
                            moved = false;
                            if (ad != null && sel >= 0) {
                                int step = code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1;
                                for (int n = sel + step; n >= 0 && n < ad.getCount(); n += step) {
                                    if (ad.isEnabled(n)) {
                                        moved = true;
                                        break;
                                    }
                                }
                            }
                        } else if (lv == null && focused != null) {
                            int dir = code == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN : View.FOCUS_UP;
                            moved = focused.focusSearch(dir) != null;
                        }
                        if (moved)
                            playSfx(SoundEngine.MOVE);
                    }
                } else if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    View focused = d.getCurrentFocus();
                    if ((focused instanceof Button || klinktZelf(focused)) && !(focused instanceof Inktdoos))
                        playSfx(SoundEngine.MOVE);
                } else if ((code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_ENTER
                        || code == KeyEvent.KEYCODE_DPAD_CENTER) && event.getRepeatCount() == 0) {
                    View focused = d.getCurrentFocus();
                    if (focused != null && focused == d.getButton(-2))
                        playSfx(SoundEngine.BACK);
                    else if ((lv == null || !lv.hasFocus()) && !(focused instanceof EditText) && !klinktZelf(focused))
                        playSfx(SoundEngine.SELECT);
                }
            }
            // Android's Generic.kcm turns an unhandled Y into Space and X into Delete.
            // Neither should submit a choice or edit a secret when a dialog has focus.
            if (KeyEvent.isGamepadButton(code) && (event.getRepeatCount() > 0
                    || code != KeyEvent.KEYCODE_BUTTON_A && code != KeyEvent.KEYCODE_BUTTON_B))
                return true;
            return false;
        });
        if (isFinishing() || isDestroyed()) {
            ruimOp(oud, null);
            if (current == d) {
                current = null;
                currentGame = null;
                versions = null;
                nav.page = null;
            }
            return d;
        }
        try {
            fullscreen(d.getWindow());
            d.show();
            fullscreen(d.getWindow());
            d.getWindow().getDecorView().setOnGenericMotionListener((v, e) -> {
                stick.volg(e);
                return false;
            });
            if (Build.VERSION.SDK_INT >= 33)
                d.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
            sheets.style(d);
            nav.focus(d, screen);
        } catch (WindowManager.BadTokenException ignored) {
            ruimOp(oud, null);
            if (current == d) {
                current = null;
                currentGame = null;
                versions = null;
                nav.page = null;
            }
            return d;
        }
        melding.bij();
        primary.refresh();
        if (second != null)
            second.refresh();
        ruimOp(oud, d);
        return d;
    }
    final Stick stick = new Stick(this);
    final Vasthouden houd = new Vasthouden(this);
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        stick.volg(e);
        return super.dispatchGenericMotionEvent(e);
    }
    /** The row that is chosen on the open page. */
    int rijNu() {
        ListView list = current == null ? null : current.getListView();
        return swapped && list != null && list.getSelectedItemPosition() >= 0 ? list.getSelectedItemPosition() : Math.max(0, option);
    }
    /** The page with the box that stands in sight now, or null while there is no box to turn. */
    Toneel toneelNu() {
        if (MediaLightbox.active != null || busyDialog != null && busyDialog.isShowing())
            return null;
        if (current == null || !current.isShowing())
            return game() == null ? null : toneel;
        if (gameInfoMgr != null && gameInfoMgr.visible())
            return dual() && gameInfoMgr.fotoBoven() ? null : toneel;
        if (libraryMgr != null && libraryMgr.visible())
            return libraryMgr.toneel(rijNu());
        if (downloadsMgr != null && downloadsMgr.visible())
            return downloadsMgr.toneel(rijNu());
        return currentGame != null ? toneel : null;
    }
    /** What the right stick turns now: the enlarged box, or the one on the page. */
    Stick.Draait draaitNu() {
        MediaLightbox groot = MediaLightbox.active;
        if (groot != null && (busyDialog == null || !busyDialog.isShowing()))
            return groot.tafel.doosje ? groot.tafel : null;
        return toneelNu();
    }
    /** The page that was here goes once the new one is on the glass, so nothing shines through in between. */
    private void ruimOp(AlertDialog oud, AlertDialog nieuw) {
        if (oud == null || oud == nieuw)
            return;
        Runnable weg = () -> {
            try {
                oud.dismiss();
            } catch (Exception ignored) {
            }
        };
        if (nieuw == null || !nieuw.isShowing() || !oud.isShowing()) {
            weg.run();
            return;
        }
        oud.getWindow().setWindowAnimations(0);
        nieuw.getWindow().getDecorView().getViewTreeObserver().registerFrameCommitCallback(() -> ui.post(weg));
        // a screen that is off draws nothing
        ui.postDelayed(weg, 300);
    }
    /** One page back. The page before opens first, over this one; without it this window just closes. */
    void terug(DialogInterface d) {
        Nav.Page hier = nav.page, vorige = hier == null ? null : hier.parent;
        // a window without a recipe of its own may have to answer when it is cancelled
        if (d != current || hier == null || hier.reopen == null || vorige == null || vorige.reopen == null) {
            d.cancel();
            return;
        }
        nav.restore(vorige);
        if (current == d)
            d.dismiss();
    }
    /** While photos fill one screen the other steps back under a dark sheet; "B Terug" stays bright and tappable. */
    void demp(boolean aan) {
        if (second == null)
            return;
        if (!aan) {
            second.setForeground(null);
            return;
        }
        final int scrim = Scene.night ? 0x99000000 : 0xb80a0d1c;
        second.setForeground(new android.graphics.drawable.Drawable() {
            @Override
            public void draw(android.graphics.Canvas c) {
                c.drawColor(scrim);
                if (second == null || !(second.getChildAt(0) instanceof Remote))
                    return;
                TextView terug = ((Remote) second.getChildAt(0)).terugKnop();
                if (terug == null || terug.getVisibility() != View.VISIBLE
                        || terug.getWidth() <= 0 || terug.getHeight() <= 0)
                    return;
                float ox = 0, oy = 0;
                View cur = terug;
                while (cur != null && cur != second) {
                    ox += cur.getLeft() - cur.getScrollX();
                    oy += cur.getTop() - cur.getScrollY();
                    ViewParent p = cur.getParent();
                    cur = p instanceof View ? (View) p : null;
                }
                if (cur != second)
                    return;
                c.save();
                c.translate(ox, oy);
                terug.draw(c);
                c.restore();
            }
            @Override
            public void setAlpha(int alpha) {}
            @Override
            public void setColorFilter(android.graphics.ColorFilter cf) {}
            @Override
            @SuppressWarnings("deprecation")
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        });
        second.invalidate();
    }
    /** The small buttons beside a field sound when they are pressed; the key itself stays silent, so it is heard once. */
    private static boolean klinktZelf(View v) {
        String tag = v != null && v.getTag() instanceof String ? (String) v.getTag() : "";
        return tag.startsWith("recent") || tag.equals("plakken");
    }
    AlertDialog.Builder dialog(String title) {
        return sheets.builder(title, null);
    }
    void menu(String title, List<String> items, Choose action) {
        page(title, items, Collections.emptySet(), action, null);
    }
    void page(String title, List<String> items, Set<Integer> disabled, Choose action, Runnable reopen) {
        choices(title, null, items, disabled, action, reopen);
    }
    AlertDialog choices(String title, Game game, List<String> items, Set<Integer> disabled, Choose action,
            Runnable reopen) {
        Nav.Page[] page = new Nav.Page[1];
        AlertDialog d = show(sheets.builder(title, game).setAdapter(sheets.rows(items, game != null, disabled), null), false);
        page[0] = nav.page;
        ListView lijst = d.getListView();
        if (lijst != null)
            // a click listener of the window itself would close it before the next page is on the glass
            lijst.setOnItemClickListener((av, view, i, id) -> {
                if (current != d || disabled.contains(i))
                    return;
                long tok = sound != null ? sound.lastPlayToken() : 0L;
                nav.selected(page[0], i, action);
                if (sound != null && sound.lastPlayToken() == tok)
                    playSfx(SoundEngine.SELECT);
                if (current == d && (check == null || check.dialog != d))
                    d.dismiss();
            });
        if (nav.page != null)
            nav.page.reopen = reopen != null ? reopen : () -> choices(title, game, items, disabled, action, null);
        return d;
    }
    void confirm(String title, String detail, String ok, Runnable action) {
        AlertDialog.Builder b =
                dialog(title).setMessage(detail).setPositiveButton(ok, (d, i) -> action.run());
        if (ok.equals("Sluiten"))
            b.setNegativeButton(null, null).setPositiveButton(ok, (d, i) -> {
                action.run();
                d.cancel();
            });
        show(b, false);
    }
    void input(String title, String initial, String hint, boolean secret, Receive<String> done) {
        boolean search = title.startsWith("Zoek") && !secret;
        EditText edit = new EditText(this) {
            boolean first = true;
            @Override
            public void onWindowFocusChanged(boolean focused) {
                super.onWindowFocusChanged(focused);
                if (focused && first) {
                    first = false;
                    Sheets.keyboard(this);
                }
            }
        };
        edit.setTag("input");
        edit.setShowSoftInputOnFocus(!dual() || swapped);
        edit.setSingleLine();
        edit.setHint(T.ui(hint));
        edit.setText(initial);
        edit.setSelection(initial.length());
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD
                          : search ? InputType.TYPE_TEXT_VARIATION_NORMAL : InputType.TYPE_TEXT_VARIATION_URI));
        edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        edit.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
                | (search ? android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                          : android.view.inputmethod.EditorInfo.IME_ACTION_DONE));
        edit.setSaveEnabled(false);
        sheets.styleInput(edit);
        FrameLayout wrap = new FrameLayout(this);
        int margin = (int) (getResources().getDisplayMetrics().density * 20);
        wrap.setPadding(margin, 0, margin, 0);
        if (secret && (!dual() || swapped)) {
            LinearLayout fieldRow = sheets.line(false);
            fieldRow.addView(edit, new LinearLayout.LayoutParams(0, -2, 1));
            TextView paste = sheets.label("Plakken", Scene.black, 15, Papier.opAccent);
            paste.setGravity(Gravity.CENTER);
            paste.setBackground(sheets.shape(Scene.SEA, 14, 0));
            paste.setPadding(sheets.dp(16), 0, sheets.dp(16), 0);
            paste.setMinHeight(sheets.dp(48));
            paste.setMinimumHeight(sheets.dp(48));
            paste.setTag("plakken");
            paste.setFocusable(controls.pad);
            paste.setSoundEffectsEnabled(false);
            paste.setOnClickListener(v -> {
                playSfx(SoundEngine.SELECT);
                android.content.ClipboardManager cm = getSystemService(android.content.ClipboardManager.class);
                ClipData clip = cm == null ? null : cm.getPrimaryClip();
                CharSequence raw = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
                if (raw != null && raw.length() <= 8192) {
                    edit.setText(raw.toString().trim());
                    edit.setSelection(edit.length());
                } else
                    toast("Klembord is leeg.");
            });
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
            pp.leftMargin = sheets.dp(8);
            fieldRow.addView(paste, pp);
            wrap.addView(fieldRow, -1, -2);
        } else if (search && title.startsWith("Zoek in ") && (!dual() || swapped) && !recentSearches().isEmpty()) {
            LinearLayout col = sheets.line(true);
            col.addView(edit, -1, -2);
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setFocusable(false);
            hs.setFocusableInTouchMode(false);
            hs.setDescendantFocusability(controls.pad
                    ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setPadding(0, sheets.dp(8), 0, 0);
            LinearLayout chips = sheets.line(false);
            List<String> rec = recentSearches();
            for (int ri = 0; ri < rec.size(); ri++) {
                final String term = rec.get(ri);
                // Sheets.style draws it, with or without the cursor
                TextView chip = sheets.rawLabel(term, Scene.bold, 15, Scene.ink);
                chip.setSingleLine(true);
                chip.setFocusable(controls.pad);
                chip.setSoundEffectsEnabled(false);
                chip.setTag("recentChip:" + ri);
                chip.setOnClickListener(v -> {
                    playSfx(SoundEngine.SELECT);
                    edit.setText(term);
                    edit.setSelection(term.length());
                    if (current != null && current.isShowing() && current.getButton(-1) != null)
                        current.getButton(-1).performClick();
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
                if (ri > 0)
                    clp.leftMargin = sheets.dp(6);
                chips.addView(chip, clp);
            }
            TextView clr = sheets.label("Wis lijst", Scene.bold, 15, Scene.soft);
            clr.setSingleLine(true);
            clr.setTag("recentWis");
            clr.setContentDescription(T.ui("Recente zoektermen wissen"));
            clr.setFocusable(controls.pad);
            clr.setSoundEffectsEnabled(false);
            clr.setOnClickListener(v -> {
                playSfx(SoundEngine.BACK);
                clearRecentSearches();
                hs.setVisibility(View.GONE);
            });
            LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(-2, -2);
            xlp.leftMargin = sheets.dp(6);
            chips.addView(clr, xlp);
            hs.addView(chips, -2, -2);
            col.addView(hs, -1, -2);
            wrap.addView(col, -1, -2);
        } else {
            wrap.addView(edit, -1, -2);
        }
        String button = title.startsWith("Zoek") ? "Zoeken"
                : title.startsWith("Plak")        ? "Controleren"
                : secret && title.startsWith("Koppel ") ? "Koppelen"
                                                 : "Verder";
        AlertDialog d = show(dialog(title).setView(wrap).setPositiveButton(button, (x, i) -> {
            String value = edit.getText().toString().trim();
            edit.setText("");
            try {
                done.got(value);
            } catch (Exception e) {
                toast(message(e));
            }
        }), secret);
        edit.setOnEditorActionListener((v, a, e) -> {
            if (d == current && d.isShowing()
                    && (e == null || e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0))
                d.getButton(-1).performClick();
            return true;
        });
        edit.requestFocus();
        if (secret)
            d.setOnCancelListener(x -> {
                edit.setText("");
                if (current == d && nav.page != null)
                    nav.restore(nav.page.parent);
            });
    }
    void welcome() {
        greeting = show(
                dialog("Welkom bij DuoShop")
                        .setMessage("Kies je favoriete retrospellen uit de winkel. Direct Turbo HTTPS werkt meteen — "
                                + "of koppel optioneel je TorBox-account.\n\n"
                                + "Download alleen spellen die je mag gebruiken.")
                        .setNegativeButton("TorBox koppelen", (d, i) -> {
                            prefs.edit().putBoolean("introDone", true).apply();
                            TorBoxSetup.open(this, null);
                        })
                        .setPositiveButton("Starten", (d, i) -> prefs.edit().putBoolean("introDone", true).apply()),
                false);
    }
    void addSource() {
        if (blueSource() == null) {
            try {
                sources.add(0, BlueRoms.source());
                saveSources();
            } catch (Exception ignored) {
            }
        }
        reload(true);
        toast("BlueRoms staat klaar ✓");
    }
    List<Source> missing(List<Source> list) {
        List<Source> add = new ArrayList<>();
        for (Source s : list)
            if (sources.stream().noneMatch(a -> a.id.equals(s.id)))
                add.add(s);
        return add;
    }
    void preview(List<Source> list) {
        List<Source> add = missing(list);
        if (add.isEmpty()) {
            confirm("Bronnen al bekend",
                    "Alle bronnen staan in je lijst. Uitgeschakelde bronnen blijven uit.", "Sluiten",
                    () -> {});
            return;
        }
        if (add.size() + sources.size() > 24) {
            confirm("Te weinig plek",
                    "Maak eerst ruimte voor " + add.size() + " bronnen. Je kunt maximaal 24 bronnen bewaren.",
                    "Sluiten", () -> {});
            return;
        }
        StringBuilder text =
                new StringBuilder(add.size() == 1 ? "Eén nieuwe bron" : add.size() + " nieuwe bronnen");
        if (list.size() > add.size())
            text.append("   ·   Bestaande bronnen blijven staan.");
        for (Source s : add) {
            text.append("\n\n").append(s.name);
            if (s.indexer())
                text.append(s.type.equals("newznab") ? "   ·   Nieuwsgroepen" : "   ·   Torrentzoeker");
            text.append("\n").append(s.info());
        }
        confirm("Bronnen controleren", text.toString(), "Toevoegen", () -> install(list));
    }
    void install(List<Source> list) {
        List<Source> add = missing(list);
        int n = add.size();
        if (n == 0 || sources.size() + n > 24) {
            toast(n == 0 ? "Deze bronnen zijn al bekend." : "Te weinig plek voor dit pakket.");
            return;
        }
        sources.addAll(add);
        SharedPreferences.Editor ed = prefs.edit().putBoolean("introDone", true);
        if (add.stream().anyMatch(BlueRoms::is))
            ed.remove("blueRemoved");
        ed.apply();
        saveSources();
        filter = "Alles";
        query = restore = "";
        focus = -1;
        followFirst = true;
        browser.close();
        reload(true);
        toast(n == 1 ? "1 bron toegevoegd" : n + " bronnen toegevoegd");
    }
    void saveSources() {
        JSONArray a = new JSONArray();
        for (Source s : sources) a.put(s.data);
        prefs.edit().putString("sources", a.toString()).apply();
    }
    boolean enabled(Source s) {
        return prefs.getBoolean("on." + s.id, true) && (!s.type.equals("newznab") || links.pro());
    }
    boolean libraryEnabled() {
        return vault.has(Vault.ACCOUNT) && prefs.getBoolean("library", false);
    }
    void sourcesSettings() {
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        boolean tbReserve = DownloadMethod.torboxReserve(prefs);
        opts.add("TorBox als reserve   ·   " + (tbReserve ? "Aan" : "Uit") + "\n"
                + (tbReserve
                        ? (vault.has(Vault.ACCOUNT) ? "Bij ontbrekende directe bestanden"
                                : "Pas na koppeling")
                        : "Geen automatische reserve"));
        acts.add(() -> {
            boolean next = !DownloadMethod.torboxReserve(prefs);
            DownloadMethod.setTorboxReserve(prefs, next);
            playSfx(next ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            sourcesSettings();
        });
        boolean wifiOnly = prefs.getBoolean("wifiOnly", false);
        opts.add("Alleen via Wi-Fi   ·   " + (wifiOnly ? "Aan" : "Uit") + "\n"
                + (wifiOnly ? "Pauzeer downloads op mobiel internet"
                        : "Ook op mobiel internet"));
        acts.add(() -> {
            boolean next = !prefs.getBoolean("wifiOnly", false);
            prefs.edit().putBoolean("wifiOnly", next).apply();
            playSfx(next ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            if (!next && DownloadQueue.hasUnpaused(this))
                BackgroundRunner.pump(this);
            sourcesSettings();
        });
        int regPref = RegionPref.current(prefs);
        opts.add("Regio-voorkeur   ·   " + RegionPref.shortLabel(regPref)
                + "\nWelke uitgave voorrang krijgt");
        acts.add(this::regionPrefMenu);
        int count = activeRomSourceCount();
        String summary = SourceCheck.summary(this);
        opts.add("Bronnen testen\n" + (!summary.isEmpty() ? summary : count == 0 ? "Zet eerst een bron aan" : count == 1
                ? "Test één systeem" : count + " actieve bronnen controleren"));
        acts.add(() -> SourceCheck.open(this));
        boolean automatic = prefs.getBoolean(IndexRefresh.AUTO, true);
        long stamp = prefs.getLong(IndexRefresh.LAST, 0);
        String subtitle = automatic ? "Zoekindex alleen zonder datalimiet" : "Zoekindex handmatig bijwerken";
        if (automatic && prefs.getInt(IndexRefresh.MISSED, 0) > 0)
            subtitle = "Zoekindex · Deels beschikbaar";
        else if (automatic && stamp > 0)
            subtitle = "Zoekindex · " + Offline.age(stamp);
        opts.add("Automatisch verversen   ·   " + (automatic ? "Aan" : "Uit") + "\n" + subtitle);
        acts.add(() -> {
            prefs.edit().putBoolean(IndexRefresh.AUTO, !automatic).apply();
            IndexRefresh.schedule(this);
            playSfx(!automatic ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            sourcesSettings();
        });
        for (Source s : sources) {
            if (!RomSources.isBuiltin(s.type))
                continue;
            boolean on = enabled(s);
            String shortInfo = RomSources.shortInfo(s.type);
            opts.add(s.name + "   ·   " + (on ? "Aan" : "Uit") + "\n" + shortInfo);
            acts.add(() -> {
                boolean next = !enabled(s);
                prefs.edit().putBoolean("on." + s.id, next).apply();
                playSfx(next ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
                if (!next)
                    forget(s);
                else if (InternetArchive.ID.equals(s.id) && net.index != null)
                    catalogIO.execute(net.index::warm);
                reload(true);
                sourcesSettings();
            });
        }
        opts.add("Bronnen verversen\nLijsten nu bijwerken");
        acts.add(() -> {
            if (activeRomSourceCount() == 0) {
                toast("Zet eerst minstens één ROM-bron aan.");
                return;
            }
            playSfx(SoundEngine.SELECT);
            refreshCatalogues();
            toast("Bronnen worden ververst…");
        });
        page("Downloads & bronnen", opts, Collections.emptySet(), i -> acts.get(i).run(), this::sourcesSettings);
    }
    void regionPrefMenu() {
        int cur = RegionPref.current(prefs);
        List<String> opts = new ArrayList<>();
        for (int i = 0; i < RegionPref.LABELS.length; i++)
            opts.add(RegionPref.LABELS[i] + (cur == i ? "   ·   Actief" : ""));
        page("Regio-voorkeur", opts, Collections.emptySet(), i -> {
            RegionPref.set(prefs, i);
            // A new explicit preference must not be overridden by an old temporary shelf filter.
            if (regionFilter != RegionPref.AUTO && regionFilter != i) {
                regionFilter = RegionPref.AUTO;
                render();
            }
            playSfx(SoundEngine.SELECT);
            if (browser.here())
                browser.resortRegions();
            sourcesSettings();
        }, this::regionPrefMenu);
    }
    List<Game> fetch(Source s, String q) throws Exception {
        return fetch(s, q, null);
    }
    List<Game> fetch(Source s, String q, String scope) throws Exception {
        require(!s.type.equals("newznab") || links.pro(), "Nieuwsgroepen vereisen Pro.");
        String key = s.url.isEmpty() ? null : vault.get(s.id);
        require(key == null || !key.equals(vault.get(Vault.ACCOUNT)), "Gebruik een aparte bronsleutel.");
        List<Game> list = RomSources.is(s) ? RomSources.fetch(net, s.type, q, scope)
                : s.fetch(net, key, q);
        if (key != null)
            for (Game game : list)
                if (Uri.decode(game.link).contains(key))
                    game.link = "";
        if (key != null && s.indexer())
            list.removeIf(g -> g.title.contains(key) || !g.available());
        return list;
    }
    void forget(Source s) {
        if (InternetArchive.ID.equals(s.id)) {
            InternetArchive.trimCache();
            catalogIO.execute(() -> ArchiveCache.trim(true));
        }
        recentChecks.keySet().removeIf(k -> k.startsWith(s.id));
        copies.keySet().removeIf(k -> k.startsWith(s.id));
        updated.keySet().removeIf(k -> k.startsWith(s.id));
        Context app = getApplicationContext();
        if (Offline.allowed(s.id))
            catalogIO.execute(() -> {
                Offline.forget(app, s.id);
                SearchIndex.of(app).forget(s.type);
            });
    }
    private void savePage(Source source, String scope, List<Game> hits) {
        if (source == null || !Offline.allowed(source.id) || !enabled(source) || hits.isEmpty()
                || InternetArchive.ID.equals(source.id) && net.index != null && net.transport == Net.HTTPS
                || !query.isEmpty() || !sourceQuery.isEmpty())
            return;
        String key = source.id + scope;
        long stamp = Math.max(System.currentTimeMillis(), 1L + updated.getOrDefault(key, 0L));
        updated.put(key, stamp);
        // Keep disk I/O, filtering and encoding away from navigation. Feed lists are replaced, not appended in place.
        Context app = getApplicationContext();
        catalogIO.execute(() -> {
            try {
                Offline copy = new Offline(Offline.put(app, source.id, scope, hits, stamp), stamp);
                for (Game g : copy.games)
                    g.groep();
                ui.post(() -> {
                    if (live == this && sources.contains(source) && enabled(source)
                            && updated.getOrDefault(key, 0L) == stamp)
                        copies.put(key, copy);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (live == this && sources.contains(source) && enabled(source)
                            && updated.getOrDefault(key, 0L) == stamp)
                        toast("Offline bewaren van " + source.name + " is niet gelukt.");
                });
            }
        });
    }

    private Offline lastGood(String id) {
        String scope = blueScope();
        Offline saved = copies.get(id + scope);
        if (saved != null || scope.isEmpty())
            return saved;
        Offline home = copies.get(id);
        if (home != null)
            for (Game g : home.games)
                if (scope.equals(g.system))
                    return home;
        return null;
    }
    /** Cancelling a shelf may release catalogue connections, never a game transfer or account call. */
    void shelfTask(AtomicBoolean cancel, Runnable task) {
        if (cancel.get() || pool.isShutdown())
            return;
        try {
            pool.submit(() -> {
                if (cancel.get())
                    return;
                Net.CancelScope scope = Net.openCancelScope(cancel);
                try {
                    task.run();
                } finally {
                    scope.close();
                }
            });
        } catch (RejectedExecutionException stopped) {
            if (!pool.isShutdown())
                throw stopped;
        }
    }

    void feed(String id, int gen, Callable<List<Game>> load) {
        feed(id, gen, false, load);
    }

    private void feed(String id, int gen, boolean archiveLocal, Callable<List<Game>> load) {
        Source source = sources.stream().filter(s -> s.id.equals(id)).findFirst().orElse(null);
        boolean shared = source != null && Offline.allowed(id);
        String scope = shared ? blueScope() : "";
        boolean browse = shared && query.isEmpty() && sourceQuery.isEmpty();
        // Archive has per-item snapshots. A second page cache cannot invalidate one
        // withdrawn item, and would queue every search behind unrelated disk writes.
        boolean indexed = InternetArchive.ID.equals(id) && net.index != null && net.transport == Net.HTTPS;
        String key = id + scope;
        Offline local = shared && !indexed ? copies.get(key) : null;
        List<Game> preview = indexed ? Collections.emptyList() : local != null ? local.games : voorlopig(id);
        if (shared && !indexed && preview.isEmpty() && !scope.isEmpty() && copies.containsKey(id))
            for (Game g : copies.get(id).games)
                if (scope.equals(g.system))
                    preview.add(g);
        feeds.put(id, preview);
        pending++;
        AtomicBoolean cancel = shelfCancel;
        Runnable request = () -> shelfTask(cancel, () -> {
            List<Game> hits = new ArrayList<>();
            String failure = "";
            try {
                if (shared && net.transport == Net.HTTPS && !archiveLocal && !network.online())
                    throw new Problem("Geen netwerkverbinding. Je kunt je offline lijst gebruiken.");
                hits = load.call();
                if (browse)
                    require(!hits.isEmpty(), "Bron gaf geen titels terug. Controleer de bron later opnieuw.");
                // the grouping of the shelf is worked out here already, off the main thread
                for (Game g : hits)
                    g.groep();
            } catch (Exception e) {
                failure = message(e);
            }
            List<Game> result = hits;
            String msg = failure;
            ui.post(() -> {
                if (gen != generation || live != this)
                    return;
                if (InternetArchive.ID.equals(id)) {
                    if (archiveFlow != null && msg.isEmpty())
                        archiveFlow.keepPosition();
                    archiveFlow = null;
                    archiveLabels = Collections.emptyList();
                }
                if (msg.isEmpty()) {
                    feeds.put(id, result);
                    if (archiveLocal || indexed && !result.isEmpty() && result.stream().allMatch(g -> g.offline)) {
                        errors.put(id, "Geen netwerkverbinding. Je kunt je offline lijst gebruiken.");
                        network.failed();
                    } else if (shared) {
                        indexCards(source, scope, browse ? 1 : 0, result);
                        savePage(source, scope, result);
                    }
                } else {
                    errors.put(id, msg);
                    if (shared) {
                        // Never let a provisional result act like a freshly confirmed offer on failure.
                        List<Game> stale = feeds.get(id);
                        if (stale != null && !stale.isEmpty() && !stale.get(0).offline)
                            feeds.put(id, Offline.snapshot(stale));
                        network.failed();
                    }
                }
                pending--;
                if (pending == 0)
                    network.schedule();
                if (source != null && BlueRoms.is(source))
                    hoofd = 0;
                // the other sources wait a moment for the main list, or the whole shelf changes places when it comes
                long nog = hoofd == gen ? 900 - (SystemClock.elapsedRealtime() - hoofdSinds) : 0;
                if (nog <= 0)
                    vulAan();
                else {
                    status();
                    // those that waited all end at the same moment: one new shelf for all of them
                    vulGen = gen;
                    ui.removeCallbacks(vulStraks);
                    ui.postDelayed(vulStraks, nog);
                }
            });
        });
        if (shared && !indexed && local == null) {
            Context app = getApplicationContext();
            catalogIO.execute(() -> {
                if (cancel.get())
                    return;
                Offline copy = Offline.get(app, source, scope);
                if (copy != null)
                    for (Game g : copy.games)
                        g.groep();
                if (copy != null)
                    ui.post(() -> {
                        if (gen != generation || live != this || !enabled(source)
                                || !sources.contains(source))
                            return;
                        copies.put(key, copy);
                        updated.put(key, copy.time);
                        feeds.put(id, copy.games);
                        vulAan();
                    });
                request.run();
            });
        } else
            request.run();
    }
    // A search in a console's title list is local, including on cold start before Browser.load.
    // Revisit external sources only when the query or visible BlueRoms platform scope has changed.
    String sourceQuery = "";
    String searchScope() {
        return browser.enabled() && Guide.all.containsKey(filter) ? "" : query;
    }
    // A reference list only knows names. Archive still needs the actual search term to find
    // playable matches beyond its first page, including when that optional list is enabled.
    private String archiveLoaded = "";
    private String archiveQuery() {
        if (query.isEmpty() || !browser.enabled() || !Guide.all.containsKey(filter)
                || !InternetArchive.supported(filter))
            return "";
        Source ia = sourceById(InternetArchive.ID);
        return ia != null && enabled(ia) ? query : "";
    }
    String blueLoaded = "";
    /** The last query and what BlueRoms is asked for it; asked several times per frame. */
    private String[] blauweVraag = {"", ""};
    String blueQuery() {
        String ruw = query;
        String[] v = blauweVraag;
        if (!v[0].equals(ruw))
            blauweVraag = v = new String[] {ruw, BlueRoms.query(ruw)};
        return v[1];
    }
    String blueScope() {
        return Systems.entries.containsKey(filter) && !Systems.UNKNOWN.equals(filter) ? filter : "";
    }
    String blueState() {
        if (BlueRoms.enabled(this) == 0)
            return "";
        if (Systems.follows(prefs) && !followsReady())
            return "";
        String scope = blueScope();
        if (!scope.isEmpty() && (!BlueRoms.supported(scope) || !platformVisible(scope)))
            return "";
        String targets = scope.isEmpty() ? visibleBlueKey() : scope;
        if (targets.isEmpty())
            return "";
        return blueQuery() + "\n" + scope + "\n" + targets;
    }
    boolean followsReady() {
        return !Systems.follows(prefs)
                || rootState != null && rootState.ready
                        && Objects.equals(rootState.uri, prefs.getString("map." + Systems.ROOT, null));
    }
    String extraLoaded = "";
    int sortMode = 0; // 0=Populair, 1=Hoogste rating, 2=Naam A-Z, 3=Kleinste eerst, 4=Grootste eerst
    String genreFilter = "";
    int regionFilter = 0; // 0=Alle, 1=USA, 2=Europa, 3=Japan
    boolean hideOwned = false;
    boolean directOnly = false;
    static final String RECENT_SEARCH_KEY = "recentSearches";
    static final String[] SORT_NAMES = {
        "Populair (standaard)", "Hoogste rating (★)", "Naam (A → Z)", "Kleinste eerst", "Grootste eerst"
    };
    boolean hasActiveSortOrFilter() {
        return sortMode != 0 || !genreFilter.isEmpty() || regionFilter != 0 || hideOwned || directOnly;
    }
    /** A filter that can hide games is on. */
    boolean verbergt() {
        return !genreFilter.isEmpty() || regionFilter != 0 || hideOwned || directOnly;
    }
    void clearFilters() {
        sortMode = 0;
        toonWeer();
    }
    /** Drops everything that hides games; the chosen order stays. */
    private void toonWeer() {
        genreFilter = "";
        regionFilter = 0;
        hideOwned = false;
        directOnly = false;
        playSfx(SoundEngine.BACK);
        followFirst = true;
        render();
    }
    static boolean hasDirectOffer(Group grp) {
        if (grp == null)
            return false;
        for (Game c : grp.choices)
            if (DownloadMethod.isDirectSource(c))
                return true;
        return false;
    }
    List<String> recentSearches() {
        List<String> out = new ArrayList<>();
        if (prefs == null)
            return out;
        try {
            JSONArray arr = new JSONArray(prefs.getString(RECENT_SEARCH_KEY, "[]"));
            for (int i = 0; i < arr.length() && out.size() < 6; i++) {
                Object raw = arr.opt(i);
                if (!(raw instanceof String))
                    continue;
                String s = clean((String) raw, 80);
                if (s.length() >= 2 && !out.contains(s))
                    out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }
    void recordSearch(String term) {
        if (prefs == null || term == null)
            return;
        String clean = term.trim();
        if (clean.length() < 2)
            return;
        List<String> list = recentSearches();
        list.removeIf(s -> s.equalsIgnoreCase(clean));
        list.add(0, clean);
        while (list.size() > 6)
            list.remove(list.size() - 1);
        JSONArray arr = new JSONArray();
        for (String s : list)
            arr.put(s);
        prefs.edit().putString(RECENT_SEARCH_KEY, arr.toString()).apply();
    }
    void clearRecentSearches() {
        if (prefs != null)
            prefs.edit().remove(RECENT_SEARCH_KEY).apply();
    }
    void surpriseMe() {
        if (rows.isEmpty()) {
            toast("Geen spellen om uit te kiezen.");
            return;
        }
        List<Integer> topUnowned = new ArrayList<>();
        List<Integer> anyUnowned = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Group g = rows.get(i);
            if (!isOwned(g.first())) {
                anyUnowned.add(i);
                if (ratingOf(g) >= 8.0)
                    topUnowned.add(i);
            }
        }
        List<Integer> poolIdx = !topUnowned.isEmpty() ? topUnowned : anyUnowned;
        int pickedIdx = !poolIdx.isEmpty()
                ? poolIdx.get(new Random().nextInt(poolIdx.size()))
                : new Random().nextInt(rows.size());
        playSfx(SoundEngine.FAV_ON);
        pick(pickedIdx, true);
        new Store(this, rows.get(pickedIdx)).open();
    }
    static String scoreOf(Game g) {
        if (g == null)
            return "";
        if (g.blue != null) {
            if (g.blue.details != null && g.blue.details.score != null && !g.blue.details.score.isEmpty())
                return g.blue.details.score;
            if (g.blue.score != null && !g.blue.score.isEmpty())
                return g.blue.score;
        }
        BlueRoms.Details d = Fotos.van(g);
        return d != null && d.score != null ? d.score : "";
    }
    static String dateOf(Game g) {
        if (g == null)
            return "";
        if (g.blue != null) {
            if (g.blue.details != null && g.blue.details.date != null && !g.blue.details.date.isEmpty())
                return g.blue.details.date;
            if (g.blue.date != null && !g.blue.date.isEmpty())
                return g.blue.date;
        }
        BlueRoms.Details d = Fotos.van(g);
        return d != null && d.date != null ? d.date : "";
    }
    static double ratingOf(Game g) {
        String raw = scoreOf(g);
        if (raw.isEmpty())
            return -1.0;
        try {
            return Double.parseDouble(raw.trim().replace(',', '.'));
        } catch (NumberFormatException ignored) {
            return -1.0;
        }
    }
    static double ratingOf(Group grp) {
        double best = -1.0;
        if (grp == null)
            return best;
        for (Game c : grp.choices)
            best = Math.max(best, ratingOf(c));
        return best;
    }
    static long bytesOf(Group grp, boolean max) {
        if (grp == null)
            return 0L;
        long best = max ? 0L : Long.MAX_VALUE;
        boolean found = false;
        for (Game c : grp.choices) {
            if (c.bytes <= 0L)
                continue;
            found = true;
            best = max ? Math.max(best, c.bytes) : Math.min(best, c.bytes);
        }
        return found ? best : (max ? 0L : Long.MAX_VALUE);
    }
    static boolean matchesGenre(Group grp, String gfLower) {
        if (grp == null || gfLower.isEmpty())
            return true;
        for (Game c : grp.choices)
            if (genreOf(c).toLowerCase(Locale.ROOT).contains(gfLower))
                return true;
        return false;
    }
    static String genreOf(Game g) {
        if (g == null)
            return "";
        if (g.blue != null) {
            if (g.blue.details != null && g.blue.details.genre != null && !g.blue.details.genre.isEmpty())
                return g.blue.details.genre;
            return g.genre == null ? "" : g.genre;
        }
        BlueRoms.Details meta = Fotos.van(g);
        if (meta != null && meta.genre != null && !meta.genre.isEmpty())
            return meta.genre;
        if (g.hexrom != null && g.hexrom.genre != null && !g.hexrom.genre.isEmpty())
            return g.hexrom.genre;
        if (g.ps2chd != null && g.ps2chd.genre != null && !g.ps2chd.genre.isEmpty())
            return g.ps2chd.genre;
        if (g.genre != null && !g.genre.isEmpty())
            return g.genre;
        return "";
    }
    List<String> availableGenres() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Collection<List<Game>> allFeeds = feeds.values();
        for (List<Game> list : allFeeds) {
            for (Game g : list) {
                if (!platformVisible(g.system))
                    continue;
                if (Systems.entries.containsKey(filter) && !filter.equals(g.system))
                    continue;
                String raw = genreOf(g);
                if (raw.isEmpty())
                    continue;
                for (String part : raw.split("[,/·]")) {
                    String clean = part.trim();
                    if (clean.length() >= 3 && clean.length() <= 32)
                        counts.put(clean, counts.getOrDefault(clean, 0) + 1);
                }
            }
        }
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> {
            int cmp = Integer.compare(b.getValue(), a.getValue());
            return cmp != 0 ? cmp : a.getKey().compareToIgnoreCase(b.getKey());
        });
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Integer> e : sorted)
            out.add(e.getKey() + "   ·   " + e.getValue());
        return out;
    }
    Game bestOfferForBatch(Group grp) {
        if (grp == null || grp.choices.isEmpty())
            return null;
        List<Game> usable = new ArrayList<>();
        for (Game g : grp.choices)
            if (g.available() && !g.unsupported())
                usable.add(g);
        if (usable.isEmpty())
            return null;
        int pref = RegionPref.effective(regionFilter, prefs);
        usable.sort(Store.offerOrder(grp.first().title, pref));
        for (Game g : usable)
            if ((pref == RegionPref.AUTO || RegionPref.confirmed(g, pref) || ReleaseFiles.parent(g))
                    && Uitgave.past(grp.first().title, Uitgave.naam(g)))
                return g;
        return null;
    }
    List<Group> downloadableUnownedFavorites() {
        if (stars.isEmpty() || rows.isEmpty())
            return Collections.emptyList();
        List<Group> out = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (Group grp : rows) {
            Game first = grp.first();
            String k = first.key();
            if (k.isEmpty() || !seenKeys.add(k) || !stars.contains(k))
                continue;
            if (isOwned(first) || !platformVisible(first.system) || !Systems.hasFolder(first.system))
                continue;
            if (BackgroundRunner.isActiveKey(k) || queueIndex(k) >= 0 || (job != null && k.equals(job.key)))
                continue;
            if (bestOfferForBatch(grp) != null)
                out.add(grp);
        }
        return out;
    }
    void confirmBatchFavorites(List<Group> todo) {
        if (todo == null || todo.isEmpty()) {
            toast("Alle zichtbare favorieten zijn al gedownload of in de wachtrij.");
            return;
        }
        boolean hasRoot = prefs.contains("map." + Systems.ROOT);
        if (!hasRoot) {
            for (Group grp : todo) {
                if (!prefs.contains("map." + grp.first().system)) {
                    folderGuide(() -> confirmBatchFavorites(todo));
                    return;
                }
            }
        }
        String method = DownloadMethod.current(prefs);
        List<Group> ready = new ArrayList<>();
        int skippedAuth = 0;
        long estBytes = 0L;
        for (Group grp : todo) {
            Game first = grp.first();
            String k = first.key();
            if (isOwned(first) || !platformVisible(first.system) || !Systems.hasFolder(first.system)
                    || !(prefs.contains("map." + Systems.ROOT) || prefs.contains("map." + first.system))
                    || BackgroundRunner.isActiveKey(k) || queueIndex(k) >= 0 || (job != null && k.equals(job.key)))
                continue;
            Game best = bestOfferForBatch(grp);
            if (best == null)
                continue;
            if (DownloadMethod.needsAccount(method, best, vault)) {
                skippedAuth++;
                continue;
            }
            ready.add(grp);
            if (best.bytes > 0L)
                estBytes += best.bytes;
        }
        if (ready.isEmpty()) {
            if (skippedAuth > 0)
                account(() -> confirmBatchFavorites(todo));
            else
                toast("Geen downloadbare favorieten beschikbaar.");
            return;
        }
        StringBuilder body = new StringBuilder();
        int preview = Math.min(5, ready.size());
        for (int i = 0; i < preview; i++) {
            Game g = ready.get(i).first();
            body.append("• ").append(Scene.displayTitle(g))
                    .append(" (").append(Scene.shortCode(g.system)).append(")\n");
        }
        if (ready.size() > preview)
            body.append("… en nog ").append(ready.size() - preview).append(" meer\n");
        if (estBytes > 0L)
            body.append("\nGeschatte grootte: ~").append(maat(estBytes));
        if (skippedAuth > 0)
            body.append("\n").append(skippedAuth).append(" overgeslagen (TorBox vereist)");
        body.append("\n\nDirect Turbo HTTPS wordt altijd eerst gebruikt. Alles loopt automatisch door op de achtergrond.");
        String title = ready.size() == 1
                ? "1 ontbrekende favoriet downloaden?"
                : ready.size() + " ontbrekende favorieten downloaden?";
        confirm(title, body.toString().trim(), "Alles in wachtrij", () -> {
            notificationOption(() -> {
                if (Main.live != this)
                    return;
                int added = 0;
                for (Group grp : ready) {
                    Game first = grp.first();
                    String k = first.key();
                    if (isOwned(first) || !platformVisible(first.system) || !Systems.hasFolder(first.system)
                            || !(prefs.contains("map." + Systems.ROOT) || prefs.contains("map." + first.system))
                            || BackgroundRunner.isActiveKey(k) || queueIndex(k) >= 0
                            || (job != null && k.equals(job.key)))
                        continue;
                    Game best = bestOfferForBatch(grp);
                    if (best == null || DownloadMethod.needsAccount(method, best, vault))
                        continue;
                    boolean approx = best.blue != null || best.hexrom != null
                            || best.consoleroms != null || best.retrostic != null
                            || best.ps2chd != null || best.offer != null;
                    enqueueDownload(best, first.title, first.system, first.key(), method, approx, "");
                    added++;
                }
                if (added > 0) {
                    playSfx(SoundEngine.FAV_ON);
                    toast(added == 1 ? "1 favoriet in wachtrij gezet ✓"
                            : added + " favorieten in wachtrij gezet ✓");
                    downloads();
                } else {
                    toast("Geen nieuwe favorieten toegevoegd.");
                }
            });
        });
    }
    void sortFilterMenu() {
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if ("★".equals(filter)) {
            List<Group> missingFavs = downloadableUnownedFavorites();
            if (!missingFavs.isEmpty()) {
                opts.add("Ontbrekende favorieten downloaden   ·   " + missingFavs.size()
                        + "\nZet alle " + missingFavs.size()
                        + " nog niet gedownloade favorieten direct in de wachtrij");
                acts.add(() -> confirmBatchFavorites(missingFavs));
            }
        }
        opts.add("Verras me!\nOpen een willekeurig top-beoordeeld spel dat je nog niet hebt");
        acts.add(this::surpriseMe);
        for (int i = 0; i < SORT_NAMES.length; i++) {
            final int modeIdx = i;
            opts.add(SORT_NAMES[i] + (sortMode == i ? "   ·   Actief" : ""));
            acts.add(() -> {
                sortMode = modeIdx;
                playSfx(SoundEngine.SELECT);
                followFirst = true;
                render();
                if (current != null && current.isShowing())
                    current.dismiss();
            });
        }
        List<String> genres = availableGenres();
        opts.add("Genre   ·   " + (genreFilter.isEmpty() ? "Alle genres" : genreFilter)
                + "\n" + (genres.isEmpty() ? "Blader eerst door een console voor genres"
                        : genres.size() + " genres beschikbaar"));
        acts.add(this::genreMenu);
        opts.add("Regio   ·   " + RegionPref.FILTER_LABELS[Math.max(0, Math.min(3, regionFilter))]
                + "\nFilter spellen op USA, Europa of Japan");
        acts.add(this::regionFilterMenu);
        opts.add("Alleen directe downloads   ·   " + (directOnly ? "Aan" : "Uit")
                + "\nToon alleen spellen via directe Turbo HTTPS-bronnen");
        acts.add(() -> {
            directOnly = !directOnly;
            playSfx(directOnly ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            followFirst = true;
            render();
            sortFilterMenu();
        });
        opts.add("Alleen nog niet in ROM-map   ·   " + (hideOwned ? "Aan" : "Uit")
                + "\nVerberg spellen die je al op je opslag hebt");
        acts.add(() -> {
            hideOwned = !hideOwned;
            playSfx(hideOwned ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            followFirst = true;
            render();
            sortFilterMenu();
        });
        if (hasActiveSortOrFilter()) {
            opts.add("Alle filters wissen\nTerug naar standaard weergave");
            acts.add(() -> {
                clearFilters();
                if (current != null && current.isShowing())
                    current.dismiss();
            });
        }
        page("Sorteren & filteren", opts, Collections.emptySet(), i -> acts.get(i).run(), this::sortFilterMenu);
    }
    void regionFilterMenu() {
        List<String> opts = new ArrayList<>();
        for (int i = 0; i < RegionPref.FILTER_LABELS.length; i++)
            opts.add(RegionPref.FILTER_LABELS[i] + (regionFilter == i ? "   ·   Actief" : ""));
        page("Regio", opts, Collections.emptySet(), i -> {
            regionFilter = i;
            playSfx(SoundEngine.SELECT);
            followFirst = true;
            render();
            if (current != null && current.isShowing())
                current.dismiss();
        }, this::regionFilterMenu);
    }
    void genreMenu() {
        List<String> opts = new ArrayList<>();
        List<String> values = new ArrayList<>();
        opts.add("Alle genres" + (genreFilter.isEmpty() ? "   ·   Actief" : ""));
        values.add("");
        for (String item : availableGenres()) {
            String name = item.split("   ·   ", 2)[0];
            opts.add(item + (name.equalsIgnoreCase(genreFilter) ? "   ·   Actief" : ""));
            values.add(name);
        }
        page("Genre", opts, Collections.emptySet(), i -> {
            genreFilter = values.get(i);
            playSfx(SoundEngine.SELECT);
            followFirst = true;
            render();
            if (current != null && current.isShowing())
                current.dismiss();
        }, this::genreMenu);
    }
    String extraState() {
        return searchScope() + "\n" + blueScope() + "\n" + visibleKey();
    }
    void renderScope() {
        if (sourceQuery.equals(searchScope()) && blueLoaded.equals(blueState())
                && extraLoaded.equals(extraState()) && archiveLoaded.equals(archiveQuery()))
            render();
        else
            reload(false);
    }
    /** The list of a console as it was left behind: whoever comes back finds it without waiting. */
    private static final class Stand {
        final Map<String, List<Game>> feeds;
        final Map<String, String> errors;
        final int page;
        final boolean more;
        final SourcePages direct;
        final int weight;
        final long tijd;
        final Map<String, Integer> lading;
        Stand(Main m) {
            feeds = new LinkedHashMap<>(m.feeds);
            errors = new LinkedHashMap<>(m.errors);
            page = m.bluePage;
            more = m.blueHasMore;
            direct = new SourcePages(m.directPages);
            int amount = direct.retainedTitles();
            for (List<Game> feed : feeds.values())
                amount += feed.size();
            weight = amount;
            tijd = m.standTijd;
            lading = new HashMap<>(m.lading);
        }
    }
    private final Map<String, Stand> standen = new LinkedHashMap<String, Stand>(16, .75f, true) {
        private static final long serialVersionUID = 1;
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Stand> e) {
            return size() > 12;
        }
    };
    private String standNu = "";
    private long standTijd;
    private String standSleutel() {
        StringBuilder s = new StringBuilder(blueState()).append('\n').append(extraState()).append('\n').append(libraryEnabled());
        s.append('\n').append(archiveQuery());
        for (Source bron : sources)
            if (enabled(bron))
                s.append('\n').append(bron.id);
        return s.toString();
    }
    /** The list for the page that is chosen now, when it was here a short while ago. */
    private Stand bewaard() {
        Stand s = standen.get(standSleutel());
        return s != null && SystemClock.elapsedRealtime() - s.tijd
                < (s.errors.isEmpty() && s.direct.archiveFailed == 0 ? 600000 : 45000) ? s : null;
    }
    /** What the page before already had of this console stays until its own list is in. */
    private Map<String, List<Game>> voorlopig = Collections.emptyMap();
    private List<Game> voorlopig(String id) {
        List<Game> uit = new ArrayList<>();
        for (Game g : voorlopig.getOrDefault(id, Collections.emptyList()))
            if (g.system.equals(blueScope()))
                uit.add(g);
        Stand alles = uit.isEmpty() ? overal() : null;
        if (alles != null)
            for (Game g : alles.feeds.getOrDefault(id, Collections.emptyList()))
                if (g.system.equals(blueScope()))
                    uit.add(g);
        return uit;
    }
    /** The list of all consoles together, when it was here a short while ago. */
    private Stand overal() {
        String hier = filter;
        filter = "Alles";
        try {
            return bewaard();
        } finally {
            filter = hier;
        }
    }
    /** Generation whose main list is still on its way, and since when. */
    private int hoofd;
    private long hoofdSinds;
    private int vulGen;
    private final Runnable vulStraks = () -> {
        if (vulGen == generation && live == this && this.hoofd == vulGen)
            vulAan();
    };
    /** Explicit refreshes bypass only the catalogue caches. Host backoff still applies. */
    void refreshCatalogues() {
        if (restore.isEmpty() && game() != null)
            restore = game().key();
        followFirst = false;
        reload(true, true);
    }
    void reload(boolean all) {
        reload(all, false);
    }
    private void reload(boolean all, boolean fresh) {
        final Net reader = fresh ? net.catalogue(true, false) : net;
        // everything anew starts at the top again; otherwise he finds the game back that he stood at
        if (all && restore.isEmpty())
            followFirst = true;
        else if (game() != null && restore.isEmpty())
            restore = game().key();
        if (all)
            standen.clear();
        else if (!standNu.isEmpty() && pending == 0 && !feeds.isEmpty()) {
            standen.put(standNu, new Stand(this));
            int weight = 0;
            for (Stand previous : standen.values())
                weight += previous.weight;
            // A broad query can refer to tens of thousands of editions. Keep the active window
            // complete, but never pin a dozen large, inactive windows behind it.
            Iterator<Stand> oldest = standen.values().iterator();
            while (weight > 18000 && oldest.hasNext()) {
                weight -= oldest.next().weight;
                oldest.remove();
            }
        }
        standNu = "";
        String vorigeVraag = sourceQuery;
        String prevBlueKey = blueLoaded;
        String prevExtraKey = extraLoaded;
        int prevBluePage = bluePage;
        boolean prevBlueMore = blueHasMore;
        SourcePages previousPages = directPages;
        boolean incompleteArchive = archiveFlow != null;
        String oldArchive = archiveLoaded;
        Net.cancelActive(shelfCancel);
        shelfCancel = new AtomicBoolean();
        ui.removeCallbacks(vulStraks);
        int gen = ++generation;
        archiveLabels = localLabels = Collections.emptyList();
        indexReading = false;
        archiveFlow = null;
        pending = 0;
        bluePage = 1;
        blueHasMore = false;
        blueLoadingMore = false;
        directPages = new SourcePages();
        bladWens = 0;
        lading.clear();
        wilVerder = laadMis = false;
        if (all)
            libraryPage = 0;
        Map<String, List<Game>> old = new HashMap<>(feeds);
        feeds.clear();
        errors.clear();
        if (Systems.follows(prefs) && rootState != null && rootState.loading) {
            blueLoaded = "";
            extraLoaded = "";
            bluePlatformsLoaded = "";
            render();
            return;
        }
        sourceQuery = searchScope();
        archiveLoaded = archiveQuery();
        String q = sourceQuery;
        String blueKey = blueState(), blueQ = blueQuery(), blueSystem = blueScope();
        String scopeState = q + "\n" + blueSystem + "\n" + visibleKey();
        IndexRefresh.schedule(this);
        List<String> blueTargets = blueSystem.isEmpty()
                ? visibleBlueSystems() : Collections.singletonList(blueSystem);
        List<String> extraTargets = blueSystem.isEmpty()
                ? visiblePlatforms() : Collections.singletonList(blueSystem);
        blueLoaded = blueKey;
        extraLoaded = scopeState;
        bluePlatformsLoaded = visibleBlueKey();
        standNu = standSleutel();
        readLocal(gen, query, extraTargets);
        Stand eerder = all ? null : bewaard();
        if (eerder != null) {
            feeds.putAll(eerder.feeds);
            // his own files are the same for every console; more of them may have come in since
            for (String eigen : new String[] {"Mijn webdownloads", "Mijn torrents"})
                if (feeds.containsKey(eigen) && old.containsKey(eigen) && old.get(eigen).size() > feeds.get(eigen).size())
                    feeds.put(eigen, old.get(eigen));
            errors.putAll(eerder.errors);
            bluePage = eerder.page;
            blueHasMore = eerder.more;
            directPages = new SourcePages(eerder.direct);
            lading.putAll(eerder.lading);
            standTijd = eerder.tijd;
            render();
            return;
        }
        standTijd = SystemClock.elapsedRealtime();
        voorlopig = !all && !blueSystem.isEmpty() && q.equals(vorigeVraag) ? old : Collections.emptyMap();
        hoofd = 0;
        // the list with the best games on top goes first, wherever that source stands among the others
        List<Source> volgorde = new ArrayList<>(sources);
        volgorde.sort(Comparator.comparingInt(s -> BlueRoms.is(s) ? 0 : 1));
        for (Source s : volgorde)
            if (enabled(s)) {
                if (s.indexer() && (q.isEmpty() || !vault.has(s.id)))
                    continue;
                if (BlueRoms.is(s)) {
                    if (blueKey.isEmpty() || blueTargets.isEmpty())
                        feeds.put(s.id, Collections.emptyList());
                    else if (!all && blueKey.equals(prevBlueKey) && old.containsKey(s.id)
                            && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline) {
                        feeds.put(s.id, old.get(s.id));
                        bluePage = prevBluePage;
                        blueHasMore = prevBlueMore;
                    } else {
                        hoofd = gen;
                        hoofdSinds = SystemClock.elapsedRealtime();
                        feed(s.id, gen, () -> {
                            BlueRoms.Page page = BlueRoms.browseMany(reader, blueQ, blueTargets, 1, subPool);
                            ui.post(() -> {
                                if (gen == generation && live == this) {
                                    bluePage = 1;
                                    blueHasMore = page.next;
                                }
                            });
                            return page.games;
                        });
                    }
                } else if (RomSources.is(s)) {
                    boolean archive = InternetArchive.ID.equals(s.id);
                    String term = archive ? query : q;
                    if (nietOpStart(s.type, term, extraTargets.size())) {
                        // nothing to ask and so nothing to warn about; a list saved offline still shows
                        Offline copy = copies.get(s.id);
                        feeds.put(s.id, copy != null ? copy.games : Collections.emptyList());
                    } else if (!RomSources.hasAnySupported(s.type, extraTargets))
                        feeds.put(s.id, Collections.emptyList());
                    else if (!all && (!archive || !incompleteArchive && oldArchive.equals(archiveLoaded))
                            && scopeState.equals(prevExtraKey) && old.containsKey(s.id)
                            && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline) {
                        feeds.put(s.id, old.get(s.id));
                        directPages.register(s.id, previousPages.cursor(s.id));
                        if (InternetArchive.ID.equals(s.id))
                            directPages.archiveInfo(previousPages.archiveTotal, previousPages.archiveFailed,
                                    previousPages.archiveLoaded, previousPages.partialSystems);
                    } else {
                        // Reserve positions in priority order, independent of network timing.
                        directPages.register(s.id, null);
                        ArchiveFlow scan = archive ? ArchiveFlow.create(this, gen, extraTargets, term) : null;
                        if (scan != null)
                            archiveFlow = scan;
                        boolean archiveLocal = archive && reader.index != null && reader.transport == Net.HTTPS
                                && !network.online();
                        feed(s.id, gen, archiveLocal, () -> {
                            Net selected = archiveLocal ? reader.catalogue(false, true) : reader;
                            SourcePage page = SourcePage.read(selected, s.type, term, extraTargets, SourcePage.FIRST, subPool, scan);
                            ui.post(() -> {
                                if (gen == generation && live == this && enabled(s)) {
                                    directPages.register(s.id, page.next);
                                    directPages.loaded(s, page);
                                }
                            });
                            return page.games;
                        });
                    }
                } else if (!all && !s.indexer() && old.containsKey(s.id)
                        && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline)
                    feeds.put(s.id, old.get(s.id));
                else
                    feed(s.id, gen, () -> fetch(s, q));
            }
        if (libraryEnabled())
            for (boolean web : new boolean[] {false, true}) {
                String key = web ? "Mijn webdownloads" : "Mijn torrents";
                if (!all && old.containsKey(key) && !old.get(key).isEmpty())
                    feeds.put(key, old.get(key));
                else
                    feed(key, gen, () -> Catalog.library(accountBox().library(web, 0), web));
            }
        render();
    }
    /** These give nothing for the page with all consoles when nothing is searched for. */
    static boolean nietOpStart(String type, String query, int platforms) {
        return query.isEmpty() && platforms > 1 && RomSources.skipAllBrowse(type);
    }
    List<Game> starFallbacks() {
        List<Game> saved = new ArrayList<>();
        for (String key : stars) {
            String raw = prefs.getString("star." + key, null);
            if (raw == null || prefs.contains("guide." + key))
                continue;
            try {
                JSONObject o = new JSONObject(raw);
                String title = o.getString("title"), system = o.getString("system");
                if (!Systems.entries.containsKey(system))
                    continue;
                Game g = new Game(title, system, "Bewaard");
                g.offline = true;
                g.description = "Favoriet uit een eerdere of uitgeschakelde bron.";
                if (key.equals(g.key()))
                    saved.add(g);
            } catch (Exception ignored) {
            }
        }
        return saved;
    }
    static final List<String> CONSOLE_ORDER = Arrays.asList(
            "DS", "3DS", "GBA", "GBC", "GB", "NES", "SNES", "N64", "GC", "Wii", "WiiU", "Switch",
            "PS1", "PS2", "PS3", "PS4", "PSP", "Vita",
            "DC", "Saturn", "MD", "SMS", "GG", "MAME", "NeoGeo", "PCE", "A2600", "Xbox", "Xbox360");

    boolean vultAan;
    /** Another source has come in while the shelf already stands there. */
    void vulAan() {
        vultAan = true;
        try {
            render();
        } finally {
            vultAan = false;
        }
    }
    void render() {
        String previous = !restore.isEmpty() ? restore : game() == null ? "" : game().key();
        int stond = index;
        filters = new ArrayList<>(Arrays.asList("Alles", "★", WITH_FILE));
        Set<String> used = new LinkedHashSet<>();
        for (List<Game> l : feeds.values())
            for (Game g : l)
                if (!used.contains(g.system) && platformVisible(g.system))
                    used.add(g.system);
        List<String> systems = new ArrayList<>();
        SourceCoverage coverage = coverage();
        for (String code : visiblePlatforms()) {
            if (coverage.active(code) || used.contains(code) || code.equals(filter))
                systems.add(code);
        }
        systems.sort(Comparator
                .comparingInt((String s) -> {
                    int p = CONSOLE_ORDER.indexOf(s);
                    return p >= 0 ? p : 100;
                })
                .thenComparing(Systems::label, String.CASE_INSENSITIVE_ORDER));
        filters.addAll(systems);
        if (!filters.contains(filter) && Systems.entries.containsKey(filter) && platformVisible(filter))
            filters.add(filter);
        if (!filters.contains(filter) && pending == 0 && followsReady())
            filter = "Alles";
        Collection<List<Game>> activeFeeds = feeds.values();
        // on his way along the consoles he sees what the page with all games already had of this one
        if (shiftPending && Systems.entries.containsKey(filter) && !used.contains(filter)) {
            Stand alles = overal();
            if (alles != null)
                activeFeeds = alles.feeds.values();
        }
        if ((!archiveLabels.isEmpty() || !localLabels.isEmpty()) && !shiftPending && !query.isEmpty()) {
            activeFeeds = new ArrayList<>(activeFeeds);
            if (!archiveLabels.isEmpty())
                activeFeeds.add(archiveLabels);
            if (!localLabels.isEmpty())
                activeFeeds.add(localLabels);
        }
        if (filter.equals("★")) {
            activeFeeds = new ArrayList<>(activeFeeds);
            activeFeeds.add(Guide.pins(prefs, stars));
            activeFeeds.add(starFallbacks());
        }
        List<Group> liveRows = Catalog.filter(activeFeeds, query,
                WITH_FILE.equals(filter) ? "Alles" : filter, stars, this::platformVisible);
        prioritize(liveRows, WITH_FILE.equals(filter));
        rows = browser.combine(liveRows, query);
        if (!genreFilter.isEmpty()) {
            String gf = genreFilter.toLowerCase(Locale.ROOT);
            rows = new ArrayList<>(rows);
            rows.removeIf(grp -> !matchesGenre(grp, gf));
        }
        if (directOnly && regionFilter != 0) {
            rows = new ArrayList<>(rows);
            rows.removeIf(grp -> {
                for (Game c : grp.choices)
                    if (DownloadMethod.isDirectSource(c) && RegionPref.matchesGameFilter(c, regionFilter))
                        return false;
                return true;
            });
        } else {
            if (regionFilter != 0) {
                rows = new ArrayList<>(rows);
                rows.removeIf(grp -> !RegionPref.matchesFilter(grp, regionFilter));
            }
            if (directOnly) {
                rows = new ArrayList<>(rows);
                rows.removeIf(grp -> !hasDirectOffer(grp));
            }
        }
        if (hideOwned) {
            rows = new ArrayList<>(rows);
            rows.removeIf(grp -> isOwned(grp.first()));
        }
        if (!query.isEmpty() && sortMode == 0)
            rows = rank(rows, query);
        else if (sortMode == 1) {
            rows = new ArrayList<>(rows);
            opWaarde(rows, Main::ratingOf, true, OP_TITEL);
        } else if (sortMode == 2) {
            rows = new ArrayList<>(rows);
            rows.sort(Comparator.comparing(g -> g.first().title, String.CASE_INSENSITIVE_ORDER));
        } else if (sortMode == 3) {
            rows = new ArrayList<>(rows);
            opWaarde(rows, g -> bytesOf(g, false), false, OP_TITEL);
        } else if (sortMode == 4) {
            rows = new ArrayList<>(rows);
            opWaarde(rows, g -> bytesOf(g, true), true, OP_TITEL);
        }
        if (sortMode == 0 && !lading.isEmpty() && !"★".equals(filter)) {
            rows = new ArrayList<>(rows);
            rows.sort(Comparator.comparingInt(g -> lading.getOrDefault(g.first().groep(), Integer.MAX_VALUE)));
        }
        index = 0;
        boolean gevonden = false;
        for (int i = 0; !followFirst && i < rows.size(); i++)
            if (rows.get(i).first().isKey(previous)) {
                index = i;
                gevonden = true;
                break;
            }
        // his game left the list (star off, now in the ROM folder): the shelf stays where it stood
        if (!gevonden && !followFirst && restore.isEmpty() && !previous.isEmpty())
            index = Math.max(0, Math.min(stond, rows.size() - 1));
        // games that come in later push his game along; the page he looks at stays in front of him all the same
        if (vultAan && !followFirst && restore.isEmpty() && index / bladStap() != stond / bladStap()
                && (current == null || !current.isShowing()))
            index = Math.max(0, Math.min(stond, rows.size() - 1));
        finishRender();
    }

    private void finishRender() {
        boolean paged = false;
        boolean readyForPage = archiveFlow != null && pending == 1 && bladWens > 0
                && bladWens * bladStap() < rows.size();
        if ((pending == 0 || readyForPage) && !blueLoadingMore && followsReady()
                && !(browser.here() && browser.loading && browser.items.isEmpty())) {
            restore = "";
            if (!shiftPending && bladWens > 0) {
                if (!rows.isEmpty() && (current == null || !current.isShowing())) {
                    int stap = bladStap(), blad = Math.min(bladWens, (rows.size() - 1) / stap);
                    if (blad > index / stap) {
                        index = blad * stap;
                        paged = true;
                        playSfx(SoundEngine.TAB);
                    }
                }
                bladWens = 0;
            }
        }
        if (wilVerder && vultAan && !shiftPending && opLijst() && index + 1 < rows.size()) {
            wilVerder = false;
            index++;
            paged = true;
            ui.post(() -> {
                // its row is taller than the strip that stood there
                if (opLijst() && shelf().listShelf != null)
                    shelf().listShelf.reveal(index);
            });
        }
        // a page without anything he may see is no reason to stop, as long as there is another one
        wilVerder &= laadtNog() || canLoadMoreBlue();
        if (!filter.equals(prefs.getString("filter", null)) || !query.equals(prefs.getString("query", null)))
            prefs.edit().putString("filter", filter).putString("query", query).apply();
        clampTopFocus();
        primary.refresh();
        if (dual())
            second.refresh();
        if (paged) {
            primary.selection(true);
            if (dual())
                second.selection(true);
        }
        if (pending == 0 && platforms.geteld != null)
            platforms.geteld.run();
    }
    private static final Comparator<Group> OP_TITEL = (a, b) -> a.first().title.compareToIgnoreCase(b.first().title);
    /** Each value is asked once: scores and sizes come in from other threads while the sort runs. */
    static <T> void opWaarde(List<T> lijst, java.util.function.ToDoubleFunction<T> waarde, boolean hoogEerst,
            Comparator<T> daarna) {
        Map<T, Double> eens = new IdentityHashMap<>();
        for (T t : lijst)
            eens.put(t, waarde.applyAsDouble(t));
        lijst.sort((a, b) -> {
            int cmp = hoogEerst ? Double.compare(eens.get(b), eens.get(a)) : Double.compare(eens.get(a), eens.get(b));
            return cmp != 0 ? cmp : daarna.compare(a, b);
        });
    }
    static void prioritize(List<Group> groups, boolean onlyFiles) {
        if (onlyFiles) {
            groups.removeIf(g -> !g.available());
            return;
        }
        // what can be had goes first, both halves in their own order; each game is asked only once
        List<Group> niet = new ArrayList<>();
        int n = 0;
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            if (g.available())
                groups.set(n++, g);
            else
                niet.add(g);
        }
        for (Group g : niet)
            groups.set(n++, g);
    }
    static List<Group> rank(List<Group> games, String query) {
        String q = searchText(query);
        if (q.isEmpty())
            return games;
        List<List<Group>> tiers = new ArrayList<>();
        for (int i = 0; i < 5; i++) tiers.add(new ArrayList<>());
        for (Group group : games) {
            String title = group.first().searchTitle();
            int i = title.indexOf(q), end = i + q.length();
            boolean word = i >= 0 && (i == 0 || !Character.isLetterOrDigit(title.charAt(i - 1)))
                    && (end == title.length() || !Character.isLetterOrDigit(title.charAt(end)));
            int score = title.equals(q) ? 0 : word && i == 0 ? 1 : word ? 2 : i >= 0 ? 3 : 4;
            tiers.get(score).add(group);
        }
        List<Group> result = new ArrayList<>(games.size());
        for (List<Group> tier : tiers) result.addAll(tier);
        return result;
    }
    Game game() {
        return rows.isEmpty() ? null : rows.get(index).first();
    }
    void status() {
        clampTopFocus();
        if (store != null)
            store.refresh();
        if (primary != null) {
            primary.status();
            if (primary.listShelf != null)
                primary.listShelf.redraw();
            if (primary.solo.phone != null)
                primary.solo.phone.redraw();
        }
        if (dual() && second != null) {
            second.status();
            if (second.listShelf != null)
                second.listShelf.redraw();
            if (second.solo.phone != null)
                second.solo.phone.redraw();
        }
        invalidateTop(false);
    }
    /** Header buttons (Search, Raster/Rij, Filter) are NEVER replaced by status banners on Duo or Solo! */
    String shelfBanner() {
        return "";
    }
    String banner() {
        if (!bericht().isEmpty())
            return bericht();
        BackgroundRunner.Active bg = BackgroundRunner.active;
        if (bg != null) {
            int q = DownloadQueue.pendingCount(this, bg.entry.id);
            return "↓   " + bg.summaryLine() + "   ·   " + bg.entry.title
                    + (q > 0 ? " (+" + q + ")" : "");
        }
        if (job != null)
            return "↓   " + job.status + "   ·   " + job.title;
        if (browser.here() && browser.loading)
            return "Titels voor " + filter + " laden…";
        if (browser.here() && !browser.error.isEmpty())
            return (browser.items.isEmpty() ? "Lijst niet geladen" : "Eerdere lijst") + "   ·   Opnieuw";
        // the list says so itself, right under its last game
        if (blueLoadingMore && !shelf().listScroll())
            return "Volgende pagina laden…";
        if (pending > 0 && (!archiveLabels.isEmpty() || !localLabels.isEmpty()))
            return "Lokale zoekresultaten · Bijwerken…";
        if (archiveFlow != null)
            return archiveFlow.status();
        if (indexReading && pending == 0)
            return "Lokale zoekresultaten";
        if (pending > 0)
            return "Catalogi laden…   " + pending + " resterend";
        if (laadMis && canLoadMoreBlue())
            return "Pagina mislukt · Opnieuw";
        if (directPages.archiveFailed > 0 && errors.isEmpty())
            return "Archief deels geladen · Details";
        if (!errors.isEmpty() && allFeedsOffline())
            return "Offline lijst · ververs je bronnen";
        if (!errors.isEmpty())
            return errors.size() == 1 ? "1 bron offline   ·   Details"
                                      : "Bronmeldingen (" + errors.size() + ")   ·   Details";
        return "";
    }
    private boolean allFeedsOffline() {
        if (errors.keySet().stream().noneMatch(id -> lastGood(id) != null)
                && feeds.values().stream().noneMatch(list -> !list.isEmpty() && list.get(0).offline))
            return false;
        for (List<Game> list : feeds.values())
            if (list != null && !list.isEmpty() && !list.get(0).offline)
                return false;
        return true;
    }
    void statusMenu() {
        // a tap opens what the line says: a message goes before a download or a source that is offline
        if (!bericht().isEmpty()) {
            String tekst = notice;
            meldingWeg();
            confirm("Melding", tekst, "Sluiten", () -> {});
            return;
        }
        if (job == null && browser.here() && !browser.error.isEmpty()) {
            confirm("Titellijst " + filter, browser.error, "Opnieuw", () -> browser.load(filter, true));
            return;
        }
        if (job != null || BackgroundRunner.isRunning() || DownloadQueue.size(this) > 0) {
            downloads();
            return;
        }
        if (laadMis && canLoadMoreBlue()) {
            loadMoreBlue();
            return;
        }
        if (archiveFlow != null) {
            if (canLoadMoreBlue())
                loadMoreBlue();
            else
                confirm("Internet Archive", archiveFlow.details(), "Sluiten", () -> {});
            return;
        }
        String issue = directPages.archiveFailed == 0 ? ""
                : "Onvolledig voor " + directPages.partialSystems + ".\n"
                        + directPages.archiveLoaded + " systeemlijsten gelezen. " + directPages.archiveFailed
                        + " niet bereikbaar of ongeschikt. Andere resultaten blijven beschikbaar.";
        if (errors.isEmpty() && directPages.archiveFailed > 0) {
            confirm("Internet Archive", issue, "Opnieuw", () -> reload(true));
            return;
        }
        if (errors.isEmpty())
            return;
        StringBuilder msg = new StringBuilder();
        if (!issue.isEmpty())
            msg.append("Internet Archive\n").append(issue).append("\n\n");
        errors.forEach((k, v) -> {
            String name = sources.stream().filter(s -> s.id.equals(k)).map(s -> s.name).findFirst().orElse(k);
            msg.append(name).append("\n");
            Offline copy = lastGood(k);
            if (copy != null)
                msg.append("Laatst bijgewerkt ")
                        .append(Offline.age(copy.time))
                        .append(". Alleen informatie.\n");
            msg.append(v).append("\n\n");
        });
        confirm("Bronmeldingen", msg.toString(), "Opnieuw", this::refreshCatalogues);
    }
    void pick(int next, boolean scroll) {
        followFirst = false;
        bladWens = 0;
        wilVerder = false;
        restore = "";
        if (!rows.isEmpty())
            index = Math.max(0, Math.min(rows.size() - 1, next));
        primary.selection(scroll);
        if (dual())
            second.selection(scroll);
    }
    void search() {
        input("Zoek in "
                        + (filter.equals("Alles")                  ? "de winkel"
                                        : WITH_FILE.equals(filter) ? "spellen met bestand"
                                        : filter.equals("★")       ? "favorieten"
                                                                   : filter),
                query, "Titel, maker of bestandsnaam", false, v -> {
                    query = clean(v, 80);
                    if (!query.isEmpty())
                        recordSearch(query);
                    focus = -1;
                    topFocus = -1;
                    followFirst = true;
                    restore = "";
                    if (browser.here()) {
                        renderScope();
                        return;
                    }
                    reload(false);
                });
    }
    void changeFilter(String value) {
        ui.removeCallbacks(shiftReload);
        shiftPending = false;
        if (!"Alles".equals(value) && !"★".equals(value) && !WITH_FILE.equals(value)
                && !platformVisible(value)) {
            toast(platformReason(value));
            return;
        }
        if (!filter.equals(value))
            browser.close();
        focus = -1;
        topFocus = -1;
        followFirst = true;
        bladWens = 0;
        filter = value;
        if (Systems.entries.containsKey(value))
            browser.load(value, false);
        renderScope();
    }
    List<String> cycleFilters() {
        List<String> ring = new ArrayList<>();
        ring.add("Alles");
        if (filters.size() > 3)
            ring.addAll(filters.subList(3, filters.size()));
        return ring;
    }
    boolean shiftPending;
    final Runnable shiftReload = () -> {
        shiftPending = false;
        if (live == this && !isFinishing() && !isDestroyed()) {
            if (Systems.entries.containsKey(filter))
                browser.load(filter, false);
            renderScope();
        }
    };
    private long shiftSinds;
    /** Fetches the list of the console he stopped at, once he really stays there. */
    void lijstStraks() {
        ui.removeCallbacks(shiftReload);
        if (shiftPending)
            ui.postDelayed(shiftReload, Math.max(60, shiftSinds + 220 - SystemClock.uptimeMillis()));
    }
    void shift(int n) {
        List<String> ring = cycleFilters();
        if (ring.isEmpty())
            return;
        playSfx(SoundEngine.TAB);
        int cur = ring.indexOf(filter);
        String next = cur < 0
                ? (n > 0 && ring.size() > 1 ? ring.get(1) : ring.get(0))
                : ring.get(Math.floorMod(cur + n, ring.size()));
        if (!"Alles".equals(next) && !platformVisible(next)) {
            toast(platformReason(next));
            return;
        }
        boolean anders = !filter.equals(next);
        if (anders)
            browser.close();
        focus = -1;
        topFocus = -1;
        followFirst = true;
        bladWens = 0;
        filter = next;
        ui.removeCallbacks(shiftReload);
        if (bewaard() != null)
            shiftReload.run();
        else {
            shiftPending = true;
            shiftSinds = SystemClock.uptimeMillis();
            render();
            if (!houd.vast())
                lijstStraks();
        }
        if (anders)
            shelf().blad.stapOpzij(n);
    }
    void favorite() {
        if (game() == null)
            return;
        favorite(game());
    }
    void favorite(Game item) {
        boolean kept = stars.add(item.key());
        if (!kept)
            stars.remove(item.key());
        playSfx(kept ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
        Guide.pin(prefs, item, kept);
        SharedPreferences.Editor ed = prefs.edit().putStringSet("stars", new HashSet<>(stars));
        if (!kept)
            ed.remove("star." + item.key());
        else if (!item.guide) {
            try {
                ed.putString("star." + item.key(),
                        new JSONObject().put("title", item.title)
                                .put("system", item.system).toString());
            } catch (Exception ignored) {
            }
        }
        ed.apply();
        if ("★".equals(filter)) {
            render();
            return;
        }
        // The labels of already bound cards include the favorite state.
        if (primary != null) {
            primary.relabel();
            if (primary.listShelf != null)
                primary.listShelf.redraw();
            if (primary.solo.phone != null)
                primary.solo.phone.redraw();
            if (primary.getChildAt(0) instanceof ContextCard)
                primary.getChildAt(0).invalidate();
            primary.invalidate();
        }
        if (dual() && second != null) {
            second.relabel();
            if (second.listShelf != null)
                second.listShelf.redraw();
            if (second.getChildAt(0) instanceof Remote)
                ((Remote) second.getChildAt(0)).rebuildStoreDeck();
            else if (second.getChildAt(0) instanceof ContextCard)
                second.getChildAt(0).invalidate();
            second.invalidate();
        }
        SoloPage page = SoloPage.get(current);
        if (page != null)
            page.updateFav();
    }
    DeckView shelf() {
        return dual() && !swapped ? second : primary;
    }
    /** Page asked for while the shelf was still being filled; it opens as soon as the games are there. */
    int bladWens;
    void pageBy(int delta) {
        int stap = bladStap(), hier = index / stap;
        boolean vult = shiftPending || pending > 0 && !(archiveFlow != null && pending == 1 && canLoadMoreBlue());
        boolean kan = delta < 0 ? hier > 0 : (hier + 1) * stap < rows.size();
        if (!kan && (vult || delta > 0 && blueLoadingMore)) {
            if (delta > 0 && archiveFlow != null)
                archiveFlow.request();
            focus = -1;
            topFocus = -1;
            int wens = vult ? Math.max(0, Math.max(bladWens, hier) + delta) : hier + 1;
            // in the list he waits at the last game, where the strip shows what he waits for
            if (delta > 0 && shelf().listScroll())
                pick(rows.size() - 1, true);
            bladWens = wens;
            redrawShelves();
            return;
        }
        if (delta < 0)
            bladWens = 0;
        else if (vult)
            bladWens = Math.max(0, Math.max(bladWens, hier) + delta);
        else
            bladWens = 0;
        blader(delta);
    }
    /** Games between one page and the next. */
    private int bladStap() {
        DeckView s = shelf();
        return Math.max(1, s.listScroll() ? Math.max(4, s.lines) : s.per());
    }
    private void blader(int delta) {
        DeckView s = shelf();
        focus = -1;
        topFocus = -1;
        if (s.listScroll()) {
            int step = Math.max(4, s.lines);
            int target = Math.max(0, Math.min(rows.size() - 1, index + delta * step));
            if (delta > 0 && target == index && canLoadMoreBlue()) {
                bladWens = index / step + 1;
                loadMoreBlue();
                return;
            }
            if (delta > 0)
                haalVooruit(target);
            if (target != index)
                playSfx(SoundEngine.TAB);
            pick(target, true);
            return;
        }
        int per = s.per(), next = index / per + delta;
        if (next >= 0 && next * per < rows.size()) {
            playSfx(SoundEngine.TAB);
            pick(Math.min(next * per + index % per, rows.size() - 1), true);
        } else if (delta > 0 && canLoadMoreBlue()) {
            bladWens = index / per + 1;
            loadMoreBlue();
        } else
            pick(index, false);
    }
    final Platforms platforms = new Platforms(this);
    boolean hasSearchContinuation() {
        return rows.isEmpty() && !query.isEmpty() && !browser.here() && canLoadMoreBlue();
    }
    void emptyAction() {
        if (activeRomSourceCount() == 0 && !libraryEnabled() && !browser.here()) {
            sourcesSettings();
            return;
        }
        if (Systems.follows(prefs) && (!followsReady() || visiblePlatforms().isEmpty())) {
            platforms.visibleMenu("");
            return;
        }
        if (Showcase.laadt(this))
            return; // the page only says that it is loading: there is no button yet
        if (verbergt()) {
            toonWeer();
            return;
        }
        if (hasSearchContinuation()) {
            loadMoreBlue();
            return;
        }
        if ((!errors.isEmpty() || directPages.archiveFailed > 0) && !"★".equals(filter) && !browser.here()) {
            refreshCatalogues();
            return;
        }
        if (Systems.entries.containsKey(filter) && query.isEmpty()) {
            platforms.details(filter);
            return;
        }
        if (sources.isEmpty() && !libraryEnabled()) {
            migrateSources();
            reload(true);
        } else if (filter.equals("★") || WITH_FILE.equals(filter))
            changeFilter("Alles");
        else
            search();
    }
    void goHome() {
        focus = -1;
        topFocus = -1;
        query = "";
        browser.close();
        changeFilter("Alles");
        pick(0, true);
        if (primary != null && primary.solo.phone != null)
            primary.solo.phone.setSelectionFromTop(0, 0);
        if (primary != null && primary.listShelf != null)
            primary.listShelf.setSelectionFromTop(0, 0);
        if (second != null && second.listShelf != null)
            second.listShelf.setSelectionFromTop(0, 0);
    }
    void library() {
        Library.open(this);
    }
    void tool(int which) {
        focus = -1;
        topFocus = -1;
        pick(index, false);
        switch (which) {
            case 0:
                goHome();
                break;
            case 1:
                platforms.browse("");
                break;
            case 2:
                library();
                break;
            case 3:
                changeFilter(filter.equals("★") ? "Alles" : "★");
                break;
            case 4:
                downloads();
                break;
            default:
                settings();
        }
    }
    @Override
    public void onBackPressed() {
        back();
    }
    void back() {
        if (busyDialog != null && busyDialog.isShowing())
            return;
        if (MediaLightbox.active != null) {
            playSfx(SoundEngine.BACK);
            MediaLightbox.active.dismiss();
            return;
        }
        if (current != null && current.isShowing()) {
            if (downloadsMgr != null && downloadsMgr.visible() && downloadsMgr.collapseIfExpanded())
                return;
            if (libraryMgr != null && libraryMgr.visible() && libraryMgr.collapseIfExpanded())
                return;
            playSfx(SoundEngine.BACK);
            terug(current);
            return;
        }
        if (topFocus != -1) {
            topFocus = -1;
            playSfx(SoundEngine.BACK);
            pick(index, false);
        } else if (focus != -1) {
            focus = -1;
            playSfx(SoundEngine.BACK);
            pick(index, false);
        } else if (!query.isEmpty()) {
            query = "";
            playSfx(SoundEngine.BACK);
            renderScope();
        } else if (!filter.equals("Alles")) {
            playSfx(SoundEngine.BACK);
            if (!browser.leave()) {
                browser.close();
                changeFilter("Alles");
            }
        } else
            moveTaskToBack(true);
    }
    int activeDockTab() {
        if (Systems.entries.containsKey(filter))
            return 1;
        if ("★".equals(filter))
            return 3;
        return 0;
    }
    void toggleDockFocus() {
        playSfx(SoundEngine.MOVE);
        if (focus >= 0) {
            focus = -1;
            pick(index, true);
        } else {
            topFocus = -1;
            focus = activeDockTab();
            pick(index, false);
        }
        redrawShelves();
    }
    int topFocusSlots() {
        return !query.isEmpty() ? 5 : 4;
    }
    void redrawShelves() {
        if (primary != null) {
            if (primary.listShelf != null)
                primary.listShelf.redraw();
            primary.invalidate();
        }
        if (dual() && second != null) {
            if (second.listShelf != null)
                second.listShelf.redraw();
            second.invalidate();
        }
    }
    static final int TOP_STATUS = 5, TOP_MAP = 6;

    boolean dualTopHasStatus() {
        if (!dual())
            return false;
        if (hasActiveDownload() && notice.isEmpty())
            return true;
        String msg = banner();
        return (game() != null || !Showcase.laadt(this)) && !msg.isEmpty() && !msg.startsWith("↓");
    }
    boolean dualTopHasMapOrCloud() {
        if (!dual())
            return false;
        if (!notice.isEmpty() && (game() != null || !Showcase.laadt(this)))
            return false;
        if (!prefs.contains("map." + Systems.ROOT))
            return true;
        return !freeSpaceLabel().isEmpty();
    }
    private void clampTopFocus() {
        if ((topFocus == TOP_STATUS && !dualTopHasStatus())
                || (topFocus == TOP_MAP && !dualTopHasMapOrCloud()))
            topFocus = dual() && (current == null || !current.isShowing()) ? 0 : -1;
    }

    void activateTopFocus() {
        int slot = topFocus;
        if (slot == TOP_STATUS) {
            topFocus = -1;
            if (hasActiveDownload() && notice.isEmpty()) {
                playSfx(SoundEngine.OPEN);
                downloads();
            } else if (!banner().isEmpty()) {
                AlertDialog before = current;
                statusMenu();
                if (current != before && current != null && current.isShowing())
                    playSfx(SoundEngine.OPEN);
                else
                    redrawShelves();
            } else {
                redrawShelves();
            }
            return;
        }
        if (slot == TOP_MAP) {
            topFocus = -1;
            playSfx(SoundEngine.OPEN);
            if (!prefs.contains("map." + Systems.ROOT))
                kiesRomMap(null);
            else
                platforms.home();
            return;
        }
        if (!query.isEmpty()) {
            if (slot == 0) {
                topFocus = -1;
                playSfx(SoundEngine.OPEN);
                platforms.browse("");
            } else if (slot == 1) {
                topFocus = -1;
                playSfx(SoundEngine.OPEN);
                search();
            } else if (slot == 2) {
                topFocus = -1;
                playSfx(SoundEngine.BACK);
                query = "";
                renderScope();
            } else if (slot == 3) {
                playSfx(SoundEngine.TAB);
                setListView(!listView());
                redrawShelves();
            } else {
                topFocus = -1;
                playSfx(SoundEngine.OPEN);
                sortFilterMenu();
            }
            return;
        }
        if (slot == 0) {
            topFocus = -1;
            playSfx(SoundEngine.OPEN);
            platforms.browse("");
        } else if (slot == 1) {
            topFocus = -1;
            playSfx(SoundEngine.OPEN);
            search();
        } else if (slot == 2) {
            playSfx(SoundEngine.TAB);
            setListView(!listView());
            redrawShelves();
        } else {
            topFocus = -1;
            playSfx(SoundEngine.OPEN);
            sortFilterMenu();
        }
    }
    /**
     * On one screen: does a page lie over the whole shelf? The shelf then keeps its last picture and costs
     * nothing; it draws itself again as soon as that page is gone.
     */
    boolean bedekt() {
        if (dual())
            return false;
        if (MediaLightbox.active != null && MediaLightbox.active.m == this)
            return true;
        AlertDialog d = current;
        return d != null && d.isShowing() && (SoloPage.get(d) != null || sheets.pagina(d)
                || gameInfoMgr != null && gameInfoMgr.soloFullScreenMounted && gameInfoMgr.visible());
    }
    /** With two screens: do the waiting pages lie over both shelves? Time then stands still underneath. */
    boolean wacht() {
        return dual() && busyDialog != null && busyDialog.isShowing();
    }
    /** The last sign of life; long after it the shelf stops moving. */
    long laatsteInvoer = android.os.SystemClock.uptimeMillis();
    void invoer() {
        long nu = android.os.SystemClock.uptimeMillis();
        boolean wakker = nu - laatsteInvoer > 20000;
        laatsteInvoer = nu;
        if (wakker)
            redrawShelves();
    }
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        invoer();
    }
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        return key(e) || super.dispatchKeyEvent(e);
    }
    /**
     * With upper and lower exchanged a page stands on one screen while the other may hold the keys. Android only turns an
     * unused A into its confirm key, and only moves between buttons, in the window that got the key: here it is done by hand.
     */
    private boolean doorgeven(KeyEvent e) {
        AlertDialog d = current;
        if (d == null || !d.isShowing())
            return false;
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_A)
            return d.dispatchKeyEvent(new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(),
                    KeyEvent.KEYCODE_DPAD_CENTER, e.getRepeatCount(), e.getMetaState(), e.getDeviceId(), e.getScanCode(),
                    e.getFlags() | KeyEvent.FLAG_FALLBACK, e.getSource()));
        int kant = k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : k == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : k == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : k == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        View nu = d.getCurrentFocus();
        if (kant == 0 || nu == null || e.getAction() != KeyEvent.ACTION_DOWN)
            return false;
        View naar = nu.focusSearch(kant);
        return naar != null && naar != nu && naar.requestFocus(kant);
    }
    boolean key(KeyEvent e) {
        invoer();
        controls.key(e);
        houd.volg(e);
        if (busyDialog != null && busyDialog.isShowing())
            return true;
        if (MediaLightbox.active != null && MediaLightbox.active.handleKey(e))
            return true;
        if (current != null && current.isShowing()) {
            return current.dispatchKeyEvent(e) || doorgeven(e);
        }
        int k = e.getKeyCode();
        if (e.getAction() != KeyEvent.ACTION_DOWN)
            return KeyEvent.isGamepadButton(k);
        if (e.getRepeatCount() > 0 && (k < 19 || k > 22))
            return KeyEvent.isGamepadButton(k);
        DeckView activeShelf = shelf();
        if (k != KeyEvent.KEYCODE_BUTTON_L2 && k != KeyEvent.KEYCODE_BUTTON_R2
                && k != KeyEvent.KEYCODE_DPAD_LEFT && k != KeyEvent.KEYCODE_DPAD_RIGHT)
            bladWens = 0;
        if (k != KeyEvent.KEYCODE_DPAD_DOWN)
            wilVerder = false;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (topFocus >= TOP_STATUS)
                    break;
                if (topFocus >= 0) {
                    if (dual() && !activeShelf.mobile()) {
                        int jump = dualTopHasStatus() ? TOP_STATUS : dualTopHasMapOrCloud() ? TOP_MAP : -1;
                        if (jump >= 0) {
                            topFocus = jump;
                            playSfx(SoundEngine.MOVE);
                            redrawShelves();
                        }
                    }
                    break;
                }
                if (focus >= 0) {
                    focus = -1;
                    playSfx(SoundEngine.MOVE);
                    pick(index, true);
                } else if (rows.isEmpty()) {
                    if (!activeShelf.mobile()) {
                        topFocus = 0;
                        playSfx(SoundEngine.MOVE);
                        redrawShelves();
                    }
                } else if (activeShelf.listScroll()) {
                    if (index <= 0) {
                        if (!activeShelf.mobile()) {
                            topFocus = 0;
                            playSfx(SoundEngine.MOVE);
                            redrawShelves();
                        }
                    } else {
                        playSfx(SoundEngine.MOVE);
                        pick(index - 1, true);
                    }
                } else if ((activeShelf.mobile() ? index : index % activeShelf.per()) < activeShelf.cols) {
                    if (!activeShelf.mobile()) {
                        topFocus = 0;
                        playSfx(SoundEngine.MOVE);
                        redrawShelves();
                    }
                } else {
                    playSfx(SoundEngine.MOVE);
                    pick(index - activeShelf.cols, true);
                }
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (topFocus >= TOP_STATUS) {
                    topFocus = 0;
                    playSfx(SoundEngine.MOVE);
                    redrawShelves();
                    break;
                }
                if (topFocus >= 0) {
                    topFocus = -1;
                    playSfx(SoundEngine.MOVE);
                    pick(index, true);
                    redrawShelves();
                    break;
                }
                if (focus < 0) {
                    if (rows.isEmpty()) {
                        if (Showcase.laadt(this))
                            break; // the games are on their way; the menu is not what he is after
                        focus = 0;
                        playSfx(SoundEngine.MOVE);
                        redrawShelves();
                    } else if (activeShelf.listScroll()) {
                        if (index >= rows.size() - 1)
                            onderaan(e.getRepeatCount() == 0);
                        else {
                            playSfx(SoundEngine.MOVE);
                            pick(index + 1, true);
                            haalVooruit(index);
                        }
                    } else if (index - index % activeShelf.cols + activeShelf.cols >= rows.size()
                            || !activeShelf.mobile()
                                    && index % activeShelf.per() >= activeShelf.per() - activeShelf.cols) {
                        int maxTab = activeShelf.tools.length - 1;
                        focus = activeShelf.cols <= 1 ? 0
                                : Math.min(maxTab, Math.round(index % activeShelf.cols * (float) maxTab / (activeShelf.cols - 1)));
                        playSfx(SoundEngine.MOVE);
                        pick(index, false);
                    } else {
                        playSfx(SoundEngine.MOVE);
                        pick(index + activeShelf.cols, true);
                    }
                }
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                int delta = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (topFocus >= 0) {
                    int[] order = activeShelf.topFocusOrder();
                    int curIdx = 0;
                    for (int i = 0; i < order.length; i++)
                        if (order[i] == topFocus) {
                            curIdx = i;
                            break;
                        }
                    topFocus = order[Math.floorMod(curIdx + delta, order.length)];
                    playSfx(SoundEngine.MOVE);
                    redrawShelves();
                } else if (focus >= 0) {
                    focus = Math.floorMod(focus + delta, activeShelf.tools.length);
                    playSfx(SoundEngine.MOVE);
                    pick(index, false);
                } else if (rows.isEmpty()) {
                    break;
                } else if (activeShelf.listScroll() || activeShelf.cols == 1) {
                    pageBy(delta);
                } else if (activeShelf.mobile()) {
                    int nextIdx = Math.max(0, Math.min(rows.size() - 1, index + delta));
                    if (nextIdx != index)
                        playSfx(SoundEngine.MOVE);
                    pick(nextIdx, true);
                } else {
                    // Same-row horizontal grid navigation: stay on the current row & flip pages at left/right edge!
                    int per = activeShelf.per(), cols = activeShelf.cols;
                    int pg = index / per, pos = index % per, row = pos / cols, col = pos % cols;
                    if (delta > 0) {
                        if (col < cols - 1 && index + 1 < rows.size()) {
                            playSfx(SoundEngine.MOVE);
                            pick(index + 1, true);
                        } else if (col == cols - 1) {
                            int nextPageStart = (pg + 1) * per;
                            if (nextPageStart < rows.size()) {
                                playSfx(SoundEngine.TAB);
                                pick(Math.min(nextPageStart + row * cols, rows.size() - 1), true);
                            } else if (canLoadMoreBlue()) {
                                bladWens = pg + 1;
                                loadMoreBlue();
                            } else if (blueLoadingMore) {
                                bladWens = pg + 1;
                            }
                        } else if (index == rows.size() - 1 && canLoadMoreBlue()) {
                            bladWens = pg + 1;
                            loadMoreBlue();
                        } else if (index == rows.size() - 1 && blueLoadingMore) {
                            bladWens = pg + 1;
                        }
                    } else {
                        if (col > 0) {
                            playSfx(SoundEngine.MOVE);
                            pick(index - 1, true);
                        } else if (pg > 0) {
                            playSfx(SoundEngine.TAB);
                            int prevTarget = (pg - 1) * per + row * cols + (cols - 1);
                            pick(Math.min(prevTarget, rows.size() - 1), true);
                        }
                    }
                }
                break;
            case KeyEvent.KEYCODE_BUTTON_L1:
                shift(-1);
                break;
            case KeyEvent.KEYCODE_BUTTON_R1:
                shift(1);
                break;
            case KeyEvent.KEYCODE_BUTTON_L2:
                pageBy(-1);
                break;
            case KeyEvent.KEYCODE_BUTTON_R2:
                pageBy(1);
                break;
            case KeyEvent.KEYCODE_BUTTON_THUMBL:
                playSfx(SoundEngine.OPEN);
                sortFilterMenu();
                break;
            case KeyEvent.KEYCODE_BUTTON_THUMBR:
                toggleDockFocus();
                break;
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (controls.isFavKey(k))
                    favorite();
                else {
                    playSfx(SoundEngine.OPEN);
                    search();
                }
                break;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
                back();
                break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_MENU:
                playSfx(SoundEngine.OPEN);
                settings();
                break;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                playSfx(SoundEngine.OPEN);
                downloads();
                break;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                if (topFocus >= 0)
                    activateTopFocus();
                else if (focus >= 0) {
                    playSfx(SoundEngine.OPEN);
                    tool(focus);
                } else {
                    playSfx(SoundEngine.SELECT);
                    open();
                }
                break;
            default:
                return false;
        }
        return true;
    }

    /** The list lies open and the cursor stands on one of its games. */
    private boolean opLijst() {
        return shelf().listScroll() && focus < 0 && topFocus < 0 && (current == null || !current.isShowing());
    }
    /**
     * Down on the last game of the list. The cursor stays there, however fast he goes: while more games are on their way
     * the strip under it says so, and then it goes on by itself. R3 is the way to the menu; only without a controller,
     * where that button is missing, down still leads there.
     */
    private void onderaan(boolean nieuw) {
        if (nieuw)
            laadMis = false;
        if (!laadMis)
            loadMoreBlue();
        if (laadtNog() || canLoadMoreBlue()) {
            wilVerder = laadtNog();
            // from here he goes on by himself; what comes in no longer decides where he stands
            followFirst = false;
            restore = "";
            ListShelf lijst = shelf().listShelf;
            if (lijst != null)
                lijst.reveal(index);
        } else if (nieuw && !controls.pad) {
            focus = 0;
            playSfx(SoundEngine.MOVE);
            pick(index, false);
        }
    }
    /** Games are being fetched for the page he looks at. */
    boolean laadtNog() {
        return blueLoadingMore || Showcase.laadt(this);
    }
    /** The next page is asked for well before the last game, so that he seldom has to wait for it. */
    void haalVooruit(int tot) {
        if (magVooruit(tot))
            loadMoreBlue();
    }
    boolean magVooruit(int tot) {
        return !laadMis && tot >= rows.size() - Math.max(5, Math.min(24, rows.size() / 4)) && canLoadMoreBlue();
    }

    int libraryPage = 0;
    Source sourceById(String id) {
        if (id == null || id.isEmpty())
            return null;
        for (Source s : sources)
            if (id.equals(s.id))
                return s;
        return null;
    }
    private boolean canPage() {
        // Never block a completed provider on the long initial scan of all Archive systems.
        return !"★".equals(filter) && !blueLoadingMore && !shiftPending
                && (pending == 0 || pending == 1 && archiveFlow != null) && followsReady();
    }
    private boolean canLoadMoreBlueDirect() {
        return !directOnly && blueHasMore && canPage() && BlueRoms.enabled(this) > 0
                && !blueLoaded.isEmpty() && blueLoaded.equals(blueState());
    }
    boolean canLoadMoreDirect() {
        return canPage() && !extraLoaded.isEmpty() && extraLoaded.equals(extraState())
                && directPages.current(this) != null;
    }
    /** Favourites are always shown in full, so a next page of the shop has nothing to add there. */
    boolean canLoadMoreBlue() {
        return archiveFlow != null && archiveFlow.more() || canLoadMoreBlueDirect() || canLoadMoreDirect();
    }
    /** Every game keeps the place it has now, also one that a filter hides: it is back there when he takes the filter off. */
    void legVast(String scope) {
        if (unfilteredPage(scope)) {
            for (Group g : rows)
                lading.putIfAbsent(g.first().groep(), lading.size());
            return;
        }
        // the console the page was asked for: by now he may already be on his way to another one
        List<Group> alles = Catalog.filter(feeds.values(), query, scope.isEmpty() ? "Alles" : scope, stars, this::platformVisible);
        prioritize(alles, false);
        for (Group g : rank(alles, query))
            lading.putIfAbsent(g.first().groep(), lading.size());
    }
    private boolean unfilteredPage(String scope) {
        return !shiftPending && !browser.here() && !directOnly && !hideOwned && regionFilter == 0
                && genreFilter.isEmpty() && sortMode == 0 && (scope.isEmpty() ? "Alles" : scope).equals(filter);
    }

    private boolean archiveOnly(String scope) {
        if (!unfilteredPage(scope) || pending != 0 || !feeds.containsKey(InternetArchive.ID) || rows.isEmpty())
            return false;
        for (Map.Entry<String, List<Game>> e : feeds.entrySet())
            if (!InternetArchive.ID.equals(e.getKey()) && !e.getValue().isEmpty())
                return false;
        return true;
    }

    /** A pinned Archive cursor never splits or repeats a group. Append just the new page when
     * no other feed or filter can change its order. Keep the visible item and touch offset intact. */
    private void appendArchive(List<Group> extra) {
        List<Group> list = new ArrayList<>(rows.size() + extra.size());
        list.addAll(rows);
        list.addAll(extra);
        rows = list;
        vultAan = true;
        try {
            finishRender();
        } finally {
            vultAan = false;
        }
    }
    void loadMoreBlue() {
        loadMoreBlue(2);
    }
    /** A page may contain only games another source has already shown. Honour a pending
     * navigation gesture across at most two such gaps. Passive prefetch never cascades. */
    private boolean continueAfterGap(int before, int wanted, int retries) {
        if (retries <= 0 || !active || !canLoadMoreBlue() || rows.size() > before || shiftPending
                || (current != null && current.isShowing()) || (wanted <= 0 && !wilVerder))
            return false;
        bladWens = wanted;
        loadMoreBlue(retries - 1);
        return blueLoadingMore;
    }
    private void loadMoreBlue(int retries) {
        if (archiveFlow != null && archiveFlow.more()) {
            archiveFlow.request();
            return;
        }
        if (canLoadMoreBlueDirect() && (!directPages.directTurn() || !canLoadMoreDirect())) {
            Source blue = blueSource();
            if (blue == null)
                return;
            int gen = generation, next = bluePage + 1;
            String loadedKey = blueLoaded, q = blueQuery(), scope = blueScope();
            List<String> targets = scope.isEmpty() ? visibleBlueSystems() : Collections.singletonList(scope);
            if (targets.isEmpty())
                return;
            blueLoadingMore = true;
            laadMis = false;
            status();
            shelfTask(shelfCancel, () -> {
                BlueRoms.Page page = null;
                Exception err = null;
                try {
                    page = BlueRoms.browseMany(net, q, targets, next, subPool);
                } catch (Exception e) {
                    err = e;
                }
                BlueRoms.Page result = page;
                Exception failure = err;
                ui.post(() -> {
                    if (gen != generation || live != this)
                        return;
                    blueLoadingMore = false;
                    directPages.afterBlue();
                    if (failure != null) {
                        bladWens = 0;
                        wilVerder = false;
                        laadMis = true;
                        status();
                        toast(message(failure));
                        return;
                    }
                    if (!loadedKey.equals(blueLoaded) || !sources.contains(blue) || !enabled(blue)) {
                        bladWens = 0;
                        wilVerder = false;
                        status();
                        return;
                    }
                    legVast(scope);
                    bluePage = next;
                    blueHasMore = result.next;
                    List<Game> curList = new ArrayList<>(feeds.getOrDefault(blue.id, Collections.emptyList()));
                    Set<String> seen = new HashSet<>();
                    for (Game g : curList)
                        if (g.blue != null)
                            seen.add(g.blue.identity);
                    int added = 0;
                    for (Game g : result.games)
                        if (g.blue == null || seen.add(g.blue.identity)) {
                            curList.add(g);
                            added++;
                        }
                    if (added == 0)
                        blueHasMore = false;
                    int before = rows.size();
                    restore = "";
                    followFirst = false;
                    feeds.put(blue.id, curList);
                    if (added > 0) {
                        indexCards(blue, scope, q.isEmpty() ? next : 0, result.games);
                        savePage(blue, scope, curList);
                    }
                    int wanted = bladWens;
                    vulAan();
                    if (continueAfterGap(before, wanted, retries) || shelf().listScroll())
                        return;
                    if (added > 0)
                        toast("Pagina " + next + " geladen  ·  " + Math.max(0, rows.size() - before) + " nieuwe titels");
                    else
                        toast("Geen nieuwe titels op pagina " + next + ".");
                });
            });
            return;
        }
        if (canLoadMoreDirect())
            loadMoreDirect(retries);
    }
    private void loadMoreDirect(int retries) {
        Source src = directPages.current(this);
        if (src == null || !enabled(src))
            return;
        int gen = generation;
        SourcePage.Cursor position = directPages.cursor(src.id);
        boolean archive = InternetArchive.ID.equals(src.id) && position.archive != null;
        String loadedExtra = extraLoaded, q = archive ? query : sourceQuery, scope = blueScope();
        List<String> targets = scope.isEmpty() ? visiblePlatforms() : Collections.singletonList(scope);
        if (!RomSources.hasAnySupported(src.type, targets)) {
            directPages.advance(src.id, null);
            return;
        }
        blueLoadingMore = true;
        laadMis = false;
        status();
        shelfTask(shelfCancel, () -> {
            SourcePage fetched = null;
            Exception err = null;
            try {
                Net readNet = archive && net.index != null && net.transport == Net.HTTPS && !network.online()
                        ? net.catalogue(false, true) : net;
                fetched = SourcePage.read(readNet, src.type, q, targets, position, subPool);
                for (Game g : fetched.games) {
                    g.groep();
                    if (!q.isEmpty())
                        g.searchFields();
                }
            } catch (Exception e) {
                err = e;
            }
            SourcePage result = fetched;
            Exception failure = err;
            List<Group> extraGroups = archive && result != null
                    ? rank(Catalog.filter(Collections.singletonList(result.games), q, "Alles", Collections.emptySet()), q)
                    : null;
            ui.post(() -> {
                if (gen != generation || live != this)
                    return;
                blueLoadingMore = false;
                if (failure != null) {
                    directPages.advance(src.id, position);
                    bladWens = 0;
                    wilVerder = false;
                    laadMis = true;
                    status();
                    toast(message(failure));
                    return;
                }
                if (!loadedExtra.equals(extraLoaded) || !sources.contains(src) || !enabled(src)) {
                    bladWens = 0;
                    wilVerder = false;
                    status();
                    return;
                }
                boolean append = extraGroups != null && archiveOnly(scope) && q.equals(query);
                if (append) {
                    for (int i = lading.size(); i < rows.size(); i++)
                        lading.putIfAbsent(rows.get(i).first().groep(), lading.size());
                } else
                    legVast(scope);
                List<Game> currentFeed = feeds.getOrDefault(src.id, Collections.emptyList());
                List<Game> curList = new ArrayList<>(currentFeed.size() + (result == null ? 0 : result.games.size()));
                curList.addAll(currentFeed);
                Set<String> seen = new HashSet<>();
                if (!archive)
                    for (Game g : curList)
                        seen.add(g.offer != null ? g.offer.identity() : g.key());
                int added = 0;
                if (archive && result != null) {
                    curList.addAll(result.games);
                    added = result.games.size();
                } else if (result != null)
                    for (Game g : result.games) {
                        String id = g.offer != null ? g.offer.identity() : g.key();
                        if (seen.add(id)) {
                            curList.add(g);
                            added++;
                        }
                    }
                // A server may return page one again. Never keep requesting identical pages.
                boolean segmented = RomSources.EDGEEMU.equals(src.type) || RomSources.MDK.equals(src.type);
                if (result != null)
                    directPages.loaded(src, result);
                directPages.advance(src.id, result != null && (added > 0 || segmented || result.games.isEmpty()) ? result.next : null);
                int before = rows.size();
                restore = "";
                followFirst = false;
                feeds.put(src.id, curList);
                if (added > 0 && !archive)
                    indexCards(src, scope, q.isEmpty() ? position.page : 0, result.games);
                if (added > 0 && (!archive || currentFeed.size() < Offline.MAX_GAMES)
                        && !curList.get(0).offline)
                    savePage(src, scope, curList);
                int wanted = bladWens;
                if (append)
                    appendArchive(extraGroups);
                else
                    vulAan();
                if (continueAfterGap(before, wanted, retries) || shelf().listScroll()
                        || archive && extraGroups != null && !extraGroups.isEmpty())
                    return;
                int extra = Math.max(0, rows.size() - before);
                if (extra > 0)
                    toast(src.name + "   ·   " + extra + (extra == 1 ? " nieuw spel" : " nieuwe spellen"));
                else
                    toast("Geen extra titels bij " + src.name + ".");
            });
        });
    }
    void loadMoreTorBoxLibrary() {
        if (!libraryEnabled()) {
            toast("Zet eerst 'TorBox-bestanden in de winkel' aan.");
            return;
        }
        if (pending > 0) {
            toast("Wacht tot de bronnen geladen zijn.");
            return;
        }
        int gen = generation, next = libraryPage + 1;
        boolean news = links.pro();
        doWork(
                () -> {
                    Box box = accountBox();
                    return new JSONArray[] {box.library(false, next * 100),
                            box.library(true, next * 100),
                            news ? box.newsLibrary(next * 100) : new JSONArray()};
                },
                pages -> {
                    if (gen != generation || next != libraryPage + 1 || !libraryEnabled()
                            || news != links.pro())
                        return;
                    if (pages[0].length() + pages[1].length() + pages[2].length() == 0) {
                        toast("Geen TorBox-bestanden meer.");
                        return;
                    }
                    for (int i = 0; i < pages.length; i++) {
                        if (pages[i].length() == 0)
                            continue;
                        String id = i == 0 ? "Mijn torrents"
                                : i == 1   ? "Mijn webdownloads"
                                           : "Mijn nieuwsgroepen";
                        List<Game> result =
                                new ArrayList<>(feeds.getOrDefault(id, Collections.emptyList()));
                        result.addAll(Catalog.library(pages[i], i == 1, i == 2));
                        feeds.put(id, result);
                    }
                    libraryPage = next;
                    render();
                    toast("TorBox-bestanden aangevuld");
                });
    }
    static final String[] THEMES = {"Licht", "Donker", "Systeem"};
    int themeIndex() {
        return Math.max(0, Math.min(2, prefs.getInt("theme", 2)));
    }
    void applyTheme() {
        int mode = themeIndex();
        Papier.inktkleur = prefs.getInt("inktkleur", 0);
        Scene.theme(Scene.dark(mode, getResources().getConfiguration()));
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                UiModeManager um = getSystemService(UiModeManager.class);
                if (um != null) {
                    int want = mode == 0 ? UiModeManager.MODE_NIGHT_NO
                            : mode == 1 ? UiModeManager.MODE_NIGHT_YES
                            : UiModeManager.MODE_NIGHT_AUTO;
                    um.setApplicationNightMode(want);
                }
            } catch (Exception ignored) {
            }
        }
        if (primary != null && getWindow() != null)
            fullscreen(getWindow());
        if (presentation != null && presentation.getWindow() != null)
            fullscreen(presentation.getWindow());
        if (panel != null && panel.getWindow() != null)
            fullscreen(panel.getWindow());
        if (primary != null) {
            primary.setBackgroundColor(Scene.panel);
            if (primary.solo.chipBar != null)
                primary.solo.chipBar.sync();
            if (primary.solo.phone != null)
                primary.solo.phone.redraw();
            if (primary.listShelf != null)
                primary.listShelf.redraw();
            primary.invalidate();
        }
        if (second != null) {
            second.setBackgroundColor(Scene.panel);
            if (second.solo.chipBar != null)
                second.solo.chipBar.sync();
            if (second.solo.phone != null)
                second.solo.phone.redraw();
            if (second.listShelf != null)
                second.listShelf.redraw();
            second.invalidate();
        }
        SoloPage page = SoloPage.get(current);
        boolean fullInfo = gameInfoMgr != null && gameInfoMgr.visible() && gameInfoMgr.soloFullScreenMounted;
        if (page != null)
            page.colors();
        else if (fullInfo)
            gameInfoMgr.refreshSoloTheme();
        else if (current != null && current.isShowing() && sheets != null) {
            sheets.style(current);
            BaseAdapter ad = SoloPage.unwrap(current.getListView());
            if (ad != null)
                ad.notifyDataSetChanged();
        }
        if (dual() && current != null && current.isShowing()) {
            if (primary != null)
                primary.rebuild();
            if (second != null)
                second.rebuild();
        }
        if (melding != null)
            melding.bij();
        if (MediaLightbox.active != null)
            MediaLightbox.active.refreshTheme();
        if (busyHandle != null)
            busyHandle.resize();
        invalidateTop(false);
    }
    void chooseTheme() {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < THEMES.length; i++)
            names.add(THEMES[i] + (i == themeIndex() ? "   ·   Actief" : ""));
        menu("Thema", names, i -> {
            prefs.edit().putInt("theme", i).apply();
            applyTheme();
            appearance();
        });
    }
    void settings() {
        int activeSources = activeRomSourceCount();
        String downloadsSub = activeSources == 0 ? "Geen bron actief"
                : activeSources + (activeSources == 1 ? " bron" : " bronnen")
                        + (prefs.getBoolean("wifiOnly", false) ? " · Alleen Wi-Fi"
                                : " · Regio " + RegionPref.shortLabel(RegionPref.current(prefs)));
        String tbSub = vault.has(Vault.ACCOUNT) ? links.status() : "Niet gekoppeld · Optioneel";
        String mapSub = prefs.contains("map." + Systems.ROOT)
                ? visibleActiveSystems().size() + " consoles"
                        // on two screens it already stands at the top right
                        + (dual() || freeSpaceLabel().isEmpty() ? "" : " · " + freeSpaceLabel())
                : "Kies je ROM-map";
        page("Instellingen",
                Arrays.asList("Downloads & bronnen\n" + downloadsSub,
                        "TorBox\n" + tbSub,
                        "Opslag en uitpakken\n" + mapSub,
                        "Beeld en bediening\n" + (dual() ? "Duo" : "Eén scherm")
                                + " · " + THEMES[themeIndex()],
                        "Updates   ·   " + Updates.version(this)
                                + "\nNieuwe versie zoeken of zelf installeren",
                        "Taal\n" + T.name() + (T.dutch() ? " · Language" : "")),
                Collections.emptySet(), i -> {
                    if (i == 0)
                        sourcesSettings();
                    if (i == 1)
                        account();
                    if (i == 2)
                        platforms.home();
                    if (i == 3)
                        appearance();
                    if (i == 4)
                        Updates.menu(this);
                    if (i == 5)
                        T.choose(this);
                }, this::settings);
    }
    boolean modeTwo;
    void refreshModeMenu() {
        ui.post(() -> {
            if (started && !isFinishing() && !isDestroyed()
                    && current != null && current == modeDialog && current.isShowing() && modeTwo != dual())
                appearance();
        });
    }
    boolean listView() {
        return prefs.getBoolean("listView", false);
    }
    void setListView(boolean list) {
        if (listView() == list)
            return;
        prefs.edit().putBoolean("listView", list).apply();
        if (primary != null) {
            primary.animateToggle(list);
            primary.rebuild();
        }
        if (dual() && second != null) {
            second.animateToggle(list);
            second.rebuild();
        }
        if (topFocus >= 0) {
            DeckView sh = shelf();
            if (sh != null) {
                int[] order = sh.topFocusOrder();
                boolean validSlot = false;
                for (int id : order)
                    if (id == topFocus) {
                        validSlot = true;
                        break;
                    }
                if (!validSlot)
                    topFocus = order.length > 0 ? order[0] : -1;
            }
        }
    }
    /** Reads the rows of the open page again, without opening it anew. */
    void herlees() {
        if (current == null || !current.isShowing())
            return;
        BaseAdapter b = SoloPage.unwrap(current.getListView());
        if (b != null)
            b.notifyDataSetChanged();
        SoloPage blad = SoloPage.get(current);
        if (blad != null)
            blad.bind();
        if (dual() && second != null && second.getChildAt(0) instanceof Remote)
            ((Remote) second.getChildAt(0)).refreshList();
        invalidateTop(false);
    }
    void appearance() {
        modeTwo = dual();
        List<String> options = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        options.add("Schermmodus\nIn Duo staan de spelgegevens boven en de knoppen beneden.");
        actions.add(() -> setDuo(!duoMode()));
        if (dual()) {
            options.add("Boven en onder wisselen\nVerplaats het raster en de bediening naar het andere scherm.");
            actions.add(() -> {
                swapped = !swapped;
                prefs.edit().putBoolean("swap", swapped).apply();
                primary.rebuild();
                if (dual())
                    second.rebuild();
                appearance();
            });
            if (dm.getDisplays().length > 2) {
                options.add("Tweede scherm kiezen");
                actions.add(this::choosePanel);
            }
        }
        options.add("Geluid en muziek\n"
                + (sound != null && sound.sfxEnabled() ? "UI-geluiden aan" : "UI-geluiden uit")
                + "   ·   "
                + (sound != null && sound.bgmEnabled()
                        ? "Muziek " + sound.bgmVolumePercent() + "%" : "Muziek uit"));
        actions.add(this::audioSettings);
        options.add("Thema   ·   " + THEMES[themeIndex()] + "\nKies licht, donker of de instelling van Android.");
        actions.add(this::chooseTheme);
        options.add("Inktkleur   ·   " + Inktdoos.gekozen() + "\nKleur van de knoppen, de rug van het schrift en Dop.");
        actions.add(() -> Inktdoos.open(this, this::appearance));
        options.add("Knoppenindeling\n" + controls.layoutSummary());
        actions.add(this::controllerLayoutMenu);
        options.add("Bediening\n" + (controls.pad ? "Controller verbonden   ·   Knoppen en aanrakingen"
                                                    : "Aanraakbediening   ·   Controller automatisch herkend"));
        actions.add(this::controls);
        page("Beeld en bediening", options, Collections.emptySet(), n -> actions.get(n).run(), this::appearance);
        modeDialog = current;
    }
    void controllerLayoutMenu() {
        int cur = controls.layoutMode();
        List<String> opts = Arrays.asList(
                "Automatisch" + (cur == Controls.LAYOUT_AUTO ? "   ·   Actief" : "")
                        + "\nLeest de aangesloten controller uit ("
                        + (controls.detectedXbox ? "Xbox" : "Retro") + ")",
                "Retro (Nintendo)" + (cur == Controls.LAYOUT_RETRO ? "   ·   Actief" : "")
                        + "\nY = Favoriet   ·   X = Zoeken / Foto's",
                "Xbox" + (cur == Controls.LAYOUT_XBOX ? "   ·   Actief" : "")
                        + "\nX = Favoriet   ·   Y = Zoeken / Foto's");
        page("Knoppenindeling", opts, Collections.emptySet(), i -> {
            controls.setLayoutMode(i);
            playSfx(SoundEngine.SELECT);
            appearance();
        }, this::controllerLayoutMenu);
    }
    void audioSettings() {
        if (sound == null)
            return;
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        opts.add("UI-geluiden   ·   " + (sound.sfxEnabled() ? "Aan" : "Uit")
                + "\nZachte klik- en selectiegeluiden bij het navigeren.");
        acts.add(() -> {
            sound.setSfxEnabled(!sound.sfxEnabled());
            audioSettings();
        });
        opts.add("Achtergrondmuziek   ·   " + (sound.bgmEnabled() ? "Aan" : "Uit")
                + "\nNaadloze winkelmuziek op de achtergrond.");
        acts.add(() -> {
            sound.setBgmEnabled(!sound.bgmEnabled());
            audioSettings();
        });
        int vol = sound.bgmVolumePercent();
        opts.add("Muziekvolume   ·   " + vol + "%\nTik om te wisselen (20% · 38% · 55% · 75% · 95%).");
        acts.add(() -> {
            int[] steps = {20, 38, 55, 75, 95};
            int next = steps[0];
            for (int i = 0; i < steps.length; i++)
                if (vol < steps[i]) {
                    next = steps[i];
                    break;
                }
            sound.setBgmVolumePercent(next);
            playSfx(SoundEngine.TAB);
            audioSettings();
        });
        opts.add("Eigen achtergrondmuziek kiezen\n"
                + (sound.hasCustomBgm() ? "Eigen audiobestand actief · tik om een ander nummer te kiezen."
                        : "Kies optioneel een eigen MP3-, OGG- of WAV-bestand op dit apparaat."));
        acts.add(() -> picker(15));
        if (sound.hasCustomBgm()) {
            opts.add("Standaard winkelmuziek herstellen\nSchakel terug naar de ingebouwde naadloze muziek.");
            acts.add(() -> {
                sound.setCustomBgm(null);
                toast("Standaard winkelmuziek hersteld");
                audioSettings();
            });
        }
        page("Geluid en muziek", opts, Collections.emptySet(), i -> acts.get(i).run(), this::audioSettings);
    }
    void controls() {
        String gestures = "Tik op een spel om de winkelpagina te openen."
                + (!dual() && !controls.pad ? " Houd een tegel vast om favoriet aan/uit te zetten." : "")
                + (shelf().mobile() ? "\nVeeg omhoog om verder te bladeren."
                        : controls.pad ? "\nVeeg opzij of gebruik L2 / R2 voor pagina's." : "\nVeeg opzij voor de volgende pagina.")
                + "\nTik op Download om te starten.";
        String keys = "A   Openen / kiezen     B   Terug\n"
                + controls.mediaLabel() + "   Zoeken (winkel) · Foto's (spel)     " + controls.favLabel() + "   Favoriet\n"
                + "L1 / R1   Systeem · Foto     L2 / R2   Pagina\n"
                + "Houd L1 of R1 vast om door te lopen\n"
                + "L3   Filter / Sorteren     R3   Menu\n"
                + "R3 opzij duwen   Doosje draaien\n"
                + "Start   Instellingen     Select   Downloads";
        confirm("Bediening", controls.pad ? keys + "\n\n" + gestures
                : gestures + "\n\nSluit een controller aan voor knopaanwijzingen en een focusring.",
                "Sluiten", () -> {});
    }
    Box accountBox() throws Exception {
        return new Box(net, vault.get(Vault.ACCOUNT));
    }
    void account() {
        account(null);
    }
    /** For a button that says it already: straight to the folders of Android. */
    void kiesRomMap(Runnable after) {
        afterFolder = after;
        folder(Systems.ROOT);
    }
    /** For someone who asked for something else and first needs a folder. */
    void folderGuide(Runnable after) {
        confirm("Kies je ROM-map",
                prefs.getBoolean("followRoot", false) ? "Alleen aanwezige bekende submappen worden aangeboden."
                        : Systems.AUTO_FOLDERS,
                "ROM-map kiezen", () -> kiesRomMap(after));
    }
    void account(Runnable onLinked) {
        if (!vault.has(Vault.ACCOUNT)) {
            TorBoxSetup.open(this, onLinked);
            return;
        }
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        opts.add("Account controleren");
        acts.add(() -> links.check(true));
        opts.add("TorBox-bestanden in de winkel   ·   " + (libraryEnabled() ? "Aan" : "Uit") + "\nJe eigen spelbestanden tussen de resultaten.");
        acts.add(() -> {
            prefs.edit().putBoolean("library", !libraryEnabled()).apply();
            reload(true);
            account(onLinked);
        });
        if (libraryEnabled()) {
            opts.add("Meer TorBox-bestanden laden");
            acts.add(this::loadMoreTorBoxLibrary);
        }
        opts.add("Account loskoppelen");
        acts.add(() -> {
            if (hasActiveDownload() || DownloadQueue.size(this) > 0) {
                downloads();
                return;
            }
            confirm("Account loskoppelen?",
                    "De lokale sleutel en taak worden gewist. Opdrachten op TorBox zelf blijven bestaan.",
                    "Loskoppelen", () -> {
                        if (job != null)
                            job.clear();
                        authGeneration++;
                        links.reset();
                        vault.remove(Vault.ACCOUNT);
                        prefs.edit().remove("library").remove("history").apply();
                        reload(true);
                        toast("Losgekoppeld");
                    });
        });
        page("TorBox   ·   " + links.status(), opts, Collections.emptySet(),
                i -> acts.get(i).run(), () -> account(onLinked));
    }
    void connect(String key, int gen, Runnable onLinked) {
        doWork("TorBox koppelen…", "API-sleutel en abonnement worden geverifieerd", () -> new Box(net, key).verify(), ok -> {
            if (gen != authGeneration)
                return;
            vault.put(Vault.ACCOUNT, key);
            links.account(ok);
            toast("TorBox gekoppeld ✓");
            if (primary != null)
                primary.refresh();
            if (onLinked != null) {
                onLinked.run();
                return;
            }
            if (!prefs.contains("map." + Systems.ROOT)) {
                confirm("TorBox gekoppeld! ✓",
                        "Je account (" + ok.name()
                                + ") is klaar. Kies nu je ROM-map; DuoShop zet elk spel daarna in de juiste consolemap.",
                        "ROM-map kiezen", () -> kiesRomMap(null));
                return;
            }
            // the page of the account has the switch for the user's own files
            account();
        });
    }
    void systems(Receive<String> action) {
        platforms.list("", action);
    }
    void folder(String system) {
        folderSystem = system;
        prefs.edit().putString("picker", system).apply();
        picker(13);
    }
    Nav.Page pickerBack;
    void picker(int request) {
        pickerBack = nav.parent();
        Intent i = new Intent(request == 13 ? Intent.ACTION_OPEN_DOCUMENT_TREE : Intent.ACTION_OPEN_DOCUMENT);
        if (request == 15) {
            i.setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        } else if (request != 13)
            i.setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        try {
            startActivityForResult(i, request);
        } catch (Exception e) {
            if (request == 13) {
                afterFolder = null;
                prefs.edit().remove("picker").apply();
            }
            nav.restore(pickerBack);
            pickerBack = null;
            toast("Android-bestandskiezer ontbreekt.");
        }
    }
    @Override
    public void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Runnable cont = afterFolder;
        afterFolder = null;
        Nav.Page back = pickerBack;
        pickerBack = null;
        if (result != RESULT_OK || data == null || data.getData() == null) {
            if (request == 13)
                prefs.edit().remove("picker").apply();
            if (current == null)
                nav.restore(back);
            return;
        }
        Uri uri = data.getData();
        try {
            require("content".equals(uri.getScheme()), "Kies een lokaal bestand.");
            if (request == 15) {
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
                if (sound != null) {
                    sound.setBgmEnabled(true);
                    sound.setCustomBgm(uri.toString());
                }
                toast("Eigen achtergrondmuziek ingesteld ✓");
                if (back != null)
                    nav.restore(back);
                else
                    audioSettings();
                return;
            }
            if (request == Backup.REQ_EXPORT) {
                final Set<String> starsSnap = new HashSet<>(stars);
                Nav.Page prevThrough = nav.through;
                nav.through = back;
                try {
                    doWork("Back-up maken…", "Favorieten en instellingen worden veilig opgeslagen", () -> {
                        JSONObject snap = Backup.buildJson(this, prefs, starsSnap);
                        Backup.writeToUri(getContentResolver(), uri, snap);
                        return starsSnap.size();
                    }, count -> {
                        toast("Back-up opgeslagen ✓ (" + count + " favorieten)");
                        if (back != null)
                            nav.restore(back);
                    });
                } finally {
                    nav.through = prevThrough;
                }
                return;
            }
            if (request == Backup.REQ_IMPORT) {
                Nav.Page prevThrough = nav.through;
                nav.through = back;
                try {
                    doWork("Back-up lezen…", "Bestand wordt gecontroleerd",
                            () -> Backup.readFromUri(getContentResolver(), uri),
                            summary -> confirm("Back-up terugzetten?",
                                    "Gevonden: " + summary.favorites + " favorieten en " + summary.settings
                                            + " instellingen.\n\nJe bestaande favorieten worden samengevoegd. "
                                            + "API-sleutels en ROM-mappen blijven ongewijzigd.",
                                    "Terugzetten", () -> {
                                        int total = Backup.apply(prefs, stars, summary);
                                        String oldLanguage = T.code();
                                        T.init(this, prefs);
                                        if (!oldLanguage.equals(T.code()))
                                            T.changed(this);
                                        if (!Systems.follows(prefs)) {
                                            rootState = null;
                                            rootScanning = false;
                                            rootScanningUri = "";
                                        }
                                        for (Source s : sources)
                                            if (!enabled(s))
                                                forget(s);
                                        if (net.index != null)
                                            catalogIO.execute(net.index::warm);
                                        if (!"Alles".equals(filter) && !"★".equals(filter)
                                                && !WITH_FILE.equals(filter) && !platformVisible(filter)) {
                                            browser.close();
                                            filter = "Alles";
                                        }
                                        applyTheme();
                                        if (sound != null) {
                                            sound.setBgmEnabled(sound.bgmEnabled());
                                            sound.setBgmVolumePercent(sound.bgmVolumePercent());
                                        }
                                        if (primary != null)
                                            primary.rebuild();
                                        if (dual() && second != null)
                                            second.rebuild();
                                        if (browser.here())
                                            browser.resortRegions();
                                        if (Systems.follows(prefs) && !followsReady())
                                            scanRoot(false, () -> reload(true));
                                        else
                                            reload(true);
                                        if (!BackgroundRunner.wifiOnlyEnabled(this) && DownloadQueue.hasUnpaused(this))
                                            BackgroundRunner.pump(this);
                                        toast("Back-up teruggezet ✓ (" + total + " favorieten)");
                                        if (back != null)
                                            nav.restore(back);
                                    }));
                } finally {
                    nav.through = prevThrough;
                }
                return;
            }
            if (request == 13) {
                if (folderSystem == null || folderSystem.isEmpty()) {
                    prefs.edit().remove("picker").apply();
                    if (current == null && back != null)
                        nav.restore(back);
                    return;
                }
                Files.directory(uri);
                int rw = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
                if (folderSystem.startsWith("addon:")) {
                    String addonSys = folderSystem.substring(6);
                    String oldUpd = prefs.getString("addonMap." + addonSys + "." + Addons.UPDATE, null);
                    String oldDlc = prefs.getString("addonMap." + addonSys + "." + Addons.DLC, null);
                    Addons.validateCustomFolder(prefs, addonSys, uri);
                    getContentResolver().takePersistableUriPermission(uri, rw);
                    prefs.edit().remove("picker").apply();
                    Addons.saveCustomFolder(this, prefs, addonSys, uri);
                    releaseAddonFolders(oldUpd, oldDlc);
                    toast("Update- & DLC-map voor " + Systems.label(addonSys) + " ingesteld ✓");
                    refreshLocal();
                    if (cont != null) {
                        Nav.Page prevThrough = nav.through;
                        nav.through = back;
                        try {
                            cont.run();
                        } finally {
                            nav.through = prevThrough;
                        }
                    } else if (back != null) {
                        nav.restore(back);
                    }
                    return;
                }
                getContentResolver().takePersistableUriPermission(uri, rw);
                String old = prefs.getString("map." + folderSystem, null);
                boolean isRoot = Systems.ROOT.equals(folderSystem);
                if (isRoot)
                    Systems.clearChildren(prefs);
                prefs.edit().putString("map." + folderSystem, uri.toString()).remove("picker").apply();
                if (old != null && !prefs.getAll().containsValue(old)
                        && !BackgroundRunner.isRunning() && Transfer.current == null)
                    try {
                        getContentResolver().releasePersistableUriPermission(Uri.parse(old), rw);
                    } catch (Exception ignored) {
                    }
                toast(isRoot ? "Hoofdmap ingesteld" : "Map voor " + folderSystem + " ingesteld");
                refreshLocal();
                if (isRoot)
                    scanRoot(true, cont);
                else {
                    onPlatformsChanged();
                    if (cont != null)
                        cont.run();
                }
                return;
            }
            Nav.Page prevThrough = nav.through;
            nav.through = back;
            try {
                doWork(
                        ()
                                -> {
                            try (android.database.Cursor cursor = getContentResolver().query(uri,
                                         new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null,
                                         null)) {
                                require(cursor != null && cursor.moveToFirst()
                                                && cursor.getString(0)
                                                        .toLowerCase(Locale.ROOT)
                                                        .endsWith(request == 11         ? ".json"
                                                                        : request == 14 ? ".nzb"
                                                                                        : ".torrent"),
                                        "Onjuist bestandstype.");
                            }
                            try (InputStream in = getContentResolver().openInputStream(uri)) {
                                return read(in, request == 11 ? MB : 4 * MB);
                            }
                        },
                        bytes -> {
                            if (request == 11)
                                preview(Catalog.pack(new String(bytes, "UTF-8")));
                            else if (request == 14) {
                                Indexer.checkNzb(bytes);
                                if (torrentSystem != null)
                                    newsFile(torrentSystem, bytes);
                                else
                                    systems(system -> newsFile(system, bytes));
                            } else if (torrentSystem != null)
                                candidate(new Game("Eigen torrent", torrentSystem, "Lokaal"), bytes);
                            else
                                systems(system -> candidate(new Game("Eigen torrent", system, "Lokaal"), bytes));
                        });
            } finally {
                nav.through = prevThrough;
            }
        } catch (Exception e) {
            if (request == 13)
                prefs.edit().remove("picker").apply();
            if (current == null && back != null)
                nav.restore(back);
            toast(message(e));
        }
    }
    String torrentSystem;
    void newsFile(String system, byte[] bytes) {
        if (!links.pro()) {
            toast("Controleer je TorBox Pro-abonnement bij Instellingen.");
            return;
        }
        Game game = new Game("Eigen NZB", system, "Lokaal");
        confirm("Nieuwsgroep",
                Systems.label(system) + "\n" + Systems.path(prefs, system)
                        + ("\n\nGebruik alleen een eigen, toegestane NZB. Je Pro-account verwerkt de "
                                + "opdracht."),
                "Download", () -> {
                    if (hasActiveDownload() || DownloadQueue.size(this) > 0) {
                        downloads();
                        return;
                    }
                    job = new Job(game);
                    job.newsFile = true;
                    job.start(game, bytes);
                });
    }
    void open() {
        if (rows.isEmpty()) {
            emptyAction();
            return;
        }
        followFirst = false;
        new Store(this, rows.get(index)).open();
    }
    private static final android.util.LruCache<Long, String> maten = new android.util.LruCache<>(1024);
    static String size(long n) {
        return n <= 0 ? "" : "   ·   " + maat(n);
    }
    /** A size in words, "1,25 GB"; empty when it is unknown. */
    static String maat(long n) {
        if (n <= 0)
            return "";
        String s = maten.get(n);
        if (s == null)
            maten.put(n, s = reken(n));
        return s;
    }
    private static String reken(long n) {
        String[] units = {"B", "kB", "MB", "GB", "TB", "PB", "EB"};
        int i = 0;
        double size = n;
        while (size >= 1000 && i < units.length - 1) {
            size /= 1000;
            i++;
        }
        java.text.NumberFormat fmt = java.text.NumberFormat.getInstance(T.locale());
        fmt.setMaximumFractionDigits(2);
        return fmt.format(size) + " " + units[i];
    }
    void candidate(Game g, byte[] torrent) {
        if (g.offline) {
            confirm(g.title,
                    "Offline informatie van " + g.source
                            + ". Controleer de bron opnieuw voor actuele bestanden en licenties.",
                    "Verversen", () -> {
                        restore = g.key();
                        refreshCatalogues();
                    });
            return;
        }
        if (g.unsupported() && torrent == null) {
            confirm(g.title,
                    g.details() + "\n" + g.file
                            + ("\n\nDeze host wordt niet ondersteund. Kies een andere uitgave. Er is niets "
                                    + "aangevraagd."),
                    "Sluiten", () -> {});
            return;
        }
        if (!g.available() && torrent == null) {
            confirm(g.title,
                    g.details() + "\n" + g.licence + "\n\n" + g.description
                            + "\n\nGeen ondersteunde bestandslink.",
                    "Sluiten", () -> {});
            return;
        }
        if (!vault.has(Vault.ACCOUNT)) {
            account(() -> candidate(g, torrent));
            return;
        }
        if (job != null || BackgroundRunner.isRunning() || DownloadQueue.size(this) > 0) {
            downloads();
            return;
        }
        if (g.link.startsWith("magnet:")) {
            toast("Beschikbaarheid controleren…");
            doWork(()
                            -> accountBox().cached(g.link),
                    hit
                    -> review(g, null,
                            hit == null   ? "Cache onbekend"
                                    : hit ? "Direct beschikbaar"
                                          : "Eerst ophalen"));
        } else
            review(g, torrent, g.ref == null ? "Beschikbaarheid nog niet bevestigd" : "In Mijn TorBox");
    }
    void review(Game g, byte[] torrent, String state) {
        String origin = g.ref != null          ? "Mijn TorBox"
                : torrent != null              ? "Lokaal .torrent-bestand"
                : g.link.startsWith("magnet:") ? "Magnet"
                                               : Uri.parse(g.link).getHost();
        String text = g.details() + g.locale() + "\n" + origin + (g.file.isEmpty() ? "" : "\n" + g.file)
                + size(g.bytes) + "\n" + state + "\nMap   " + Systems.path(prefs, g.system) + "\nZIP   "
                + (Systems.keep(prefs, g.system) ? "Bewaren" : "Veilig uitpakken")
                + "\nLicentie: " + g.licence + "\n\n"
                + "Alleen voor eigen of toegestane bestanden. "
                + (g.ref == null ? "Deze opdracht kan "
                                        + "meetellen voor de limieten van je account. "
                                 : "")
                + "Je kiest daarna zelf één bestand.";
        confirm(g.title, text, g.ref == null ? "Download" : "Kies bestand", () -> {
            if (hasActiveDownload() || DownloadQueue.size(this) > 0) {
                downloads();
                return;
            }
            job = new Job(g);
            job.start(g, torrent);
        });
    }
    void downloads() {
        Store van = store != null && store.visible() ? store
                : gameInfoMgr != null && gameInfoMgr.visible() ? gameInfoMgr.store : null;
        Downloads.open(this, van == null ? "" : van.base.key());
    }
    boolean hasActiveDownload() {
        return job != null || BackgroundRunner.isRunning() || Transfer.current != null;
    }
    int queueIndex(String key) {
        return DownloadQueue.indexOf(this, key);
    }
    int enqueueDownload(Game selected, String title, String system, String key,
            boolean approxSize, String romSha1) {
        return enqueueDownload(selected, title, system, key, DownloadMethod.current(prefs), approxSize, romSha1);
    }
    int enqueueDownload(Game selected, String title, String system, String key, String method,
            boolean approxSize, String romSha1) {
        DownloadQueue.Entry entry = DownloadQueue.Entry.fromGame(
                selected, title, system, key, method, approxSize, romSha1, RegionPref.effective(regionFilter, prefs));
        int pos = BackgroundRunner.enqueue(this, entry, net);
        status();
        return pos;
    }
    int enqueueAddon(Game base, Addons.Offer addon, String method) {
        DownloadQueue.Entry entry = DownloadQueue.Entry.forAddon(base, addon, method);
        int pos = BackgroundRunner.enqueue(this, entry, net);
        status();
        return pos;
    }
    /** Always offer exactly two destinations. Old inside-console locations are only read. */
    void addonFolderSetup(String system, Runnable onReady) {
        if (!Addons.supported(system)) {
            toast("Dit systeem ondersteunt geen losse updates of DLC.");
            return;
        }
        boolean own = Addons.custom(prefs, system), root = Addons.hasRootFolder(prefs);
        String example = Addons.ROOT_ADDONS_DIR + " › " + Systems.folder(system) + " › " + T.ui("Spelnaam");
        List<String> options = Arrays.asList(
                "Per spel in de hoofdmap" + (root && !own ? "   ✓" : "") + "\n"
                        + (root ? example : "Kies je ROM-hoofdmap voor deze indeling"),
                "Zelf een map kiezen" + (own ? "   ✓" : "") + "\n"
                        + (own ? Addons.displayPath(prefs, system) : "Alle updates en DLC van dit systeem in één map"));
        page("Update- & DLC-map   ·   " + Systems.label(system), options, Collections.emptySet(), i -> {
            if (i == 1) {
                afterFolder = onReady;
                folder("addon:" + system);
                return;
            }
            Runnable useRoot = () -> {
                String old = prefs.getString("addonMap." + system + "." + Addons.UPDATE, null);
                String oldDlc = prefs.getString("addonMap." + system + "." + Addons.DLC, null);
                Addons.useGameFolders(prefs, system);
                releaseAddonFolders(old, oldDlc);
                toast("Updates en DLC per spel ingesteld ✓");
                refreshLocal();
                if (onReady != null)
                    onReady.run();
            };
            if (!Addons.hasRootFolder(prefs)) {
                kiesRomMap(useRoot);
                return;
            }
            Context app = getApplicationContext();
            doWork("Hoofdmap controleren…", Systems.label(system),
                    () -> Addons.rootReady(app, prefs), ok -> {
                        if (ok)
                            useRoot.run();
                        else
                            kiesRomMap(useRoot);
                    });
        }, () -> addonFolderSetup(system, onReady));
    }

    private void releaseAddonFolders(String... oldFolders) {
        if (BackgroundRunner.isRunning() || Transfer.current != null)
            return;
        for (String old : new HashSet<>(Arrays.asList(oldFolders))) {
            if (old != null && !old.isEmpty() && !prefs.getAll().containsValue(old))
                try {
                    getContentResolver().releasePersistableUriPermission(Uri.parse(old),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ignored) {
                }
        }
    }

    void removeQueued(String key) {
        if (DownloadQueue.remove(this, key))
            status();
    }
    void startNextQueued() {
        if (job == null && DownloadQueue.hasUnpaused(this))
            BackgroundRunner.pump(this);
    }
    final class Job {
        String title, system, status = "Voorbereiden…", detail = "";
        volatile String expected = "";
        boolean automatic, approxSize, newsFile, cacheHit, torboxCached;
        long expectedBytes, torboxSpeed, torboxEta;
        int seeds = -1, peers = -1;
        String expectedSha1 = "", romSha1 = "";
        volatile boolean cancelled;
        boolean running, retry;
        int pollAttempt;
        Box.Ref ref;
        Box.State ready;
        String key;
        Game game;
        final Runnable retryPoll = () -> {
            if (active && job == this && live == Main.this)
                resume();
        };
        Job(Game g) {
            game = g;
            key = g.key();
            title = g.title;
            system = g.system;
            detail = g.source + g.release() + g.locale();
        }
        Job() {
            key = prefs.getString("jobKey", "");
            Transfer.Task curTask = Transfer.current;
            running = curTask != null;
            if (curTask != null)
                status = curTask.summaryLine();
            title = prefs.getString("jobTitle", "Download");
            detail = prefs.getString("jobDetail", "");
            system = prefs.getString("jobSystem", "Overig");
            ref = new Box.Ref(prefs.getBoolean("jobWeb", false), prefs.getBoolean("jobNews", false),
                    prefs.getLong("jobId", -1));
            automatic = prefs.getBoolean("jobAuto", false);
            approxSize = prefs.getBoolean("jobApprox", false);
            expected = prefs.getString("jobFile", "");
            expectedBytes = prefs.getLong("jobSize", 0);
            expectedSha1 = prefs.getString("jobDigest", "");
            romSha1 = prefs.getString("jobRomDigest", "");
        }
        void update(String s) {
            status = s;
            if (job == this)
                Main.this.status();
        }
        void clear() {
            cancelled = true;
            ui.removeCallbacks(retryPoll);
            if (job != this)
                return;
            job = null;
            prefs.edit()
                    .remove("jobId")
                    .remove("jobTitle")
                    .remove("jobDetail")
                    .remove("jobSystem")
                    .remove("jobDigest")
                    .remove("jobRomDigest")
                    .remove("jobWeb")
                    .remove("jobNews")
                    .remove("jobAuto")
                    .remove("jobApprox")
                    .remove("jobFile")
                    .remove("jobSize")
                    .remove("jobKey")
                    .commit();
            Main.this.status();
            if (DownloadQueue.hasUnpaused(Main.this))
                ui.post(Main.this::startNextQueued);
        }
        void fail(Exception e) {
            ui.post(() -> {
                if (job == this && live == Main.this) {
                    running = false;
                    update(message(e));
                    toast(status);
                    if (ref == null) {
                        if (store != null && store.assigned())
                            store.issue = status;
                        clear();
                    }
                }
            });
        }
        void start(Game g, byte[] torrent) {
            if (job != this || running || cancelled || ref != null)
                return;
            running = true;
            expected = g.file;
            expectedBytes = g.bytes;
            update(status);
            Source index = g.indexer == null
                    ? null
                    : sources.stream()
                              .filter(s -> s.id.equals(g.indexer.sourceId) && enabled(s))
                              .findFirst()
                              .orElse(null);
            async(() -> {
                try {
                    // Check the user-selected tree and platform visibility before any network request.
                    if (automatic || Systems.follows(prefs))
                        Systems.destination(Main.this, prefs, system);
                    if (cancelled)
                        return;
                    Box box = accountBox();
                    byte[] data = torrent;
                    String link = g.link;
                    String resolvedFile = g.file;
                    if (g.blue != null) {
                        ui.post(() -> {
                            if (job == this && live == Main.this && !cancelled)
                                update("Magnet ophalen…");
                        });
                        link = BlueRoms.selected(net, g);
                    } else if (RomSources.isDirect(g)) {
                        throw new Problem("Directe ROM-bronnen worden niet via TorBox gedownload.");
                    }
                    if (link != null && link.startsWith("https://")) {
                        try {
                            if (DirectDownloader.isAllowedDirectHost(https(link).getHost()))
                                throw new Problem("Directe ROM-bronnen worden niet via TorBox gedownload.");
                        } catch (Problem p) {
                            throw p;
                        } catch (Exception ignored) {
                        }
                    }
                    if (g.indexer != null) {
                        require(index != null && (!g.indexer.news || links.pro()),
                                "Controleer je TorBox-account.");
                        String secret = vault.get(index.id);
                        require(secret != null && !secret.equals(vault.get(Vault.ACCOUNT)),
                                "Controleer je indexersleutel.");
                        data = g.indexer.descriptor(net, index, secret);
                    }
                    if (cancelled)
                        return;
                    boolean news = newsFile || g.indexer != null && g.indexer.news;
                    Box.Ref id = g.ref != null ? g.ref
                            : news             ? box.news(data, Systems.keep(prefs, system))
                                               : box.submit(link, data);
                    final String finalExpected = resolvedFile == null ? "" : resolvedFile;
                    ui.post(() -> {
                        if (job != this || live != Main.this)
                            return;
                        expected = finalExpected;
                        ref = id;
                        running = false;
                        prefs.edit()
                                .putLong("jobId", id.id)
                                .putString("jobKey", key)
                                .putBoolean("jobWeb", id.web)
                                .putBoolean("jobNews", id.usenet)
                                .putBoolean("jobAuto", automatic)
                                .putBoolean("jobApprox", approxSize)
                                .putString("jobFile", expected)
                                .putLong("jobSize", expectedBytes)
                                .putString("jobDigest", expectedSha1)
                                .putString("jobRomDigest", romSha1)
                                .putString("jobTitle", title)
                                .putString("jobDetail", detail)
                                .putString("jobSystem", system)
                                .apply();
                        poll();
                    });
                } catch (Exception e) {
                    fail(e);
                }
            });
        }
        void resume() {
            if (!running && ready == null && ref != null)
                poll();
            else if (!running && ready != null && automatic && !retry && active)
                deliver();
        }
        void poll() {
            if (job != this || running || !started || ref == null)
                return;
            ui.removeCallbacks(retryPoll);
            running = true;
            update("Status opvragen…");
            async(() -> {
                try {
                    Box.State st = accountBox().state(ref);
                    Box.Slots slotSnap = null;
                    if (!st.ready && pollAttempt % 3 == 0) {
                        try {
                            slotSnap = accountBox().slots(links.plan);
                        } catch (Exception ignored) {
                        }
                    }
                    Box.Slots finalSlotSnap = slotSnap;
                    ui.post(() -> {
                        if (job != this || live != Main.this)
                            return;
                        running = false;
                        seeds = st.seeds;
                        peers = st.peers;
                        torboxSpeed = st.speed;
                        torboxEta = st.eta;
                        torboxCached = st.cached;
                        if (finalSlotSnap != null)
                            links.slots = finalSlotSnap;
                        if (st.ready) {
                            if (st.files.isEmpty()) {
                                if (net.transport == Net.HTTPS && pollAttempt < 2) {
                                    pollAttempt++;
                                    update("Bestanden opvragen…");
                                    ui.removeCallbacks(retryPoll);
                                    ui.postDelayed(retryPoll, 2000);
                                    return;
                                }
                                update("Geen ondersteund los bestand");
                                toast(status);
                                return;
                            }
                            ready = st;
                            update("Bestand gereed");
                            if (active)
                                deliver();
                        } else {
                            int[] delays = {2000, 3000, 5000, 8000, 12000, 15000};
                            long waitMs = delays[Math.min(pollAttempt++, delays.length - 1)];
                            update(st.label + "  " + st.percent + " %");
                            ui.removeCallbacks(retryPoll);
                            ui.postDelayed(retryPoll, waitMs);
                        }
                    });
                } catch (Exception e) {
                    fail(e);
                }
            });
        }
        boolean pinned() {
            return !expectedSha1.isEmpty();
        }
        void mismatch() {
            ready = null;
            update("Het gekozen bestand ontbreekt of wijkt af. Er is niets opgeslagen.");
            toast(status);
        }
        Box.Item match() {
            if (ready == null || !automatic || system.equals(Systems.UNKNOWN))
                return null;
            List<Box.Item> matches = new ArrayList<>();
            if (pinned()) {
                for (Box.Item f : ready.files)
                    if (f.name.equalsIgnoreCase(expected))
                        matches.add(f);
                if (matches.size() != 1)
                    return null;
                Box.Item item = matches.get(0);
                return item.name.equals(expected) && expectedBytes == item.size && Systems.fits(system, item.name)
                        ? item : null;
            }
            for (Box.Item f : ready.files) {
                if (!Systems.fits(system, f.name))
                    continue;
                if (!expected.isEmpty() && !expected.equalsIgnoreCase(f.name))
                    continue;
                if (!expected.isEmpty() && expectedBytes > 0) {
                    if (approxSize) {
                        long tol = Math.max(256L * 1024L, expectedBytes / 8L);
                        if (Math.abs(f.size - expectedBytes) > tol)
                            continue;
                    } else if (f.size != expectedBytes)
                        continue;
                }
                if (expected.isEmpty()) {
                    if (ready.files.size() != 1)
                        continue;
                    if (!Store.sameName(new Game(title, system, ""), new Game(f.name, system, "")))
                        continue;
                }
                matches.add(f);
            }
            if (matches.isEmpty() && approxSize && ready.files.size() == 1) {
                Box.Item only = ready.files.get(0);
                long tol = Math.max(256L * 1024L, expectedBytes / 8L);
                if (Systems.fits(system, only.name)
                        && (expectedBytes <= 0 || Math.abs(only.size - expectedBytes) <= tol))
                    return only;
            }
            return matches.size() == 1 ? matches.get(0) : null;
        }
        void deliver() {
            if (job != this || running || ready == null || !active)
                return;
            Box.Item file = match();
            if (file != null && !retry) {
                save(file);
                return;
            }
            if (pinned() && file == null) {
                mismatch();
                return;
            }
            update(pinned() ? "Klaar om opnieuw op te slaan" : "Kies één bestand");
            if (current == null || store != null && store.visible() && store.assigned())
                choose();
        }
        void choose() {
            if (job != this || running || ready == null)
                return;
            if (pinned()) {
                Box.Item item = match();
                if (item == null)
                    mismatch();
                else
                    store(item);
                return;
            }
            List<String> options = new ArrayList<>();
            for (Box.Item f : ready.files) options.add(f.name + size(f.size));
            menu("Eén bestand kiezen", options, i -> {
                Box.Item item = ready.files.get(i);
                String detected = Files.system(item.name);
                if (!Systems.fits(system, item.name) || system.equals("Overig"))
                    system = detected == null ? Systems.UNKNOWN : detected;
                if (system.equals("Overig"))
                    systems(s -> {
                        require(Systems.fits(s, item.name), "Bestandsformaat past niet bij dit systeem.");
                        system = s;
                        store(item);
                    });
                else
                    store(item);
            });
        }
        void store(Box.Item file) {
            if (job != this)
                return;
            if (!prefs.contains("map." + system) && !prefs.contains("map." + Systems.ROOT)) {
                afterFolder = () -> store(file);
                folder(system);
                return;
            }
            String fileExt = Systems.ext(file.name);
            String archive = ("zip".equals(fileExt) || "7z".equals(fileExt))
                    ? (Systems.keep(prefs, system)
                                      ? "\n" + fileExt.toUpperCase(Locale.ROOT) + " bewaren voor dit systeem"
                                      : "\n" + fileExt.toUpperCase(Locale.ROOT)
                                              + " automatisch uitpakken. Bij meerdere spellen kies je er één.")
                    : "";
            confirm("Lokaal bewaren?",
                    title + "   ·   " + system + "\n" + detail + "\n" + file.name + size(file.size)
                            + "\nMap   ·   " + Systems.path(prefs, system) + archive
                            + (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)
                                                    && checkSelfPermission(
                                                               android.Manifest.permission.POST_NOTIFICATIONS)
                                                            != 0
                                            ? "\n\nMeldingen zijn optioneel. Hiermee kun je voortgang zien "
                                                    + "en stoppen buiten de app."
                                            : ""),
                    "Opslaan", () -> save(file));
        }
        void save(Box.Item file) {
            if (job != this || running)
                return;
            if (pinned() && (file == null || file != match())) {
                mismatch();
                return;
            }
            running = true;
            update("Wachten op verbinding…");
            prefs.edit().putString("jobSystem", system).apply();
            notificationOption(() -> {
                if (job != this || live != Main.this)
                    return;
                try {
                    Transfer.start(Main.this, ref, file, null, key, system);
                } catch (Exception e) {
                    fail(e);
                }
            });
        }
    }
}
