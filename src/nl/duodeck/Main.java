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
import org.json.*;

public final class Main extends Activity implements DisplayManager.DisplayListener {
    static Main live;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(8);
    final ExecutorService subPool = Executors.newFixedThreadPool(8);
    Net net = new Net(Net.HTTPS);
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
    final Map<String, Offline> copies = new HashMap<>();
    final Map<String, Long> updated = new HashMap<>();
    final List<Source> sources = new ArrayList<>();
    final Map<String, List<Game>> feeds = new LinkedHashMap<>();
    final Map<String, String> errors = new LinkedHashMap<>();
    List<Group> rows = new ArrayList<>();
    List<String> filters = new ArrayList<>();
    String query = "", filter = "Alles";
    Set<String> stars;
    int generation, pending, authGeneration;
    static final String WITH_FILE = "↓";
    boolean followFirst;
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
    Job job;
    Store store;
    Set<String> local = new HashSet<>();
    volatile Map<String, OwnedRoms.Entry> owned = Collections.emptyMap();
    volatile long freeStorageBytes = -1L;
    boolean isOwned(Game g) {
        return g != null && (local.contains(g.key()) || ownedFile(g) != null);
    }
    OwnedRoms.Entry ownedFile(Game g) {
        return OwnedRoms.match(owned, g);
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
    boolean askSourceOnDownload() {
        return prefs != null && prefs.getBoolean("askSource", false);
    }
    String freeSpaceLabel() {
        long b = freeStorageBytes;
        if (b <= 0L)
            return "";
        return Main.size(b).replaceFirst("^[\\s·]+", "") + " vrij";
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
        return "Weinig opslag: ~" + Main.size(needed).replaceFirst("^[\\s·]+", "")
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
        Transfer.io.execute(() -> {
            if (!BackgroundRunner.isRunning() && Transfer.current == null)
                Transfer.recover(app);
            SharedPreferences sp = Transfer.prefs(app);
            Set<String> saved = Transfer.local(app);
            Map<String, OwnedRoms.Entry> scanned = OwnedRoms.scan(app, sp);
            long freeBytes = queryFreeStorage(app, sp);
            ui.post(() -> {
                if (live == this) {
                    local = saved;
                    owned = scanned;
                    freeStorageBytes = freeBytes;
                    if (hideOwned)
                        render();
                    else
                        status();
                }
            });
        });
    }
    void playSfx(int id) {
        if (sound != null)
            sound.play(id);
    }
    void notificationOption(Runnable begin) {
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) {
            afterNotifications = begin;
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
        File[] obsolete = getCacheDir().listFiles((dir, n) -> n.matches("update-[0-9-]+[.]apk"));
        if (obsolete != null)
            for (File f : obsolete)
                if (System.currentTimeMillis() - f.lastModified() > 3600000)
                    f.delete();
        Intent incoming = getIntent();
        if (Intent.ACTION_VIEW.equals(incoming.getAction()))
            setIntent(new Intent(this, Main.class));
        live = this;
        prefs = getSharedPreferences("deck", 0);
        sound = new SoundEngine(this, prefs);
        Systems.init(this);
        Guide.init(this);
        net.prefs = prefs;
        vault = new Vault(this);
        applyTheme();
        dm = getSystemService(DisplayManager.class);
        swapped = prefs.getBoolean("swap", false);
        stars = new HashSet<>(prefs.getStringSet("stars", Collections.emptySet()));
        Offline.cleanupLegacy(this, prefs, stars);
        filter = prefs.getString("filter", "Alles");
        if (!"Alles".equals(filter) && !"★".equals(filter) && !WITH_FILE.equals(filter)
                && !Systems.entries.containsKey(filter))
            filter = "Alles";
        query = prefs.getString("query", "");
        restore = prefs.getString("last", "");
        followFirst = restore.isEmpty();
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
        if (blueSource() == null) {
            try {
                sources.add(0, BlueRoms.source());
                changed = true;
            } catch (Exception ignored) {
            }
        }
        if (sources.stream().noneMatch(HexRom::is)) {
            try {
                Source hr = HexRom.source();
                sources.add(hr);
                if (!prefs.contains("on." + hr.id))
                    prefs.edit().putBoolean("on." + hr.id, true).apply();
                changed = true;
            } catch (Exception ignored) {
            }
        }
        if (sources.stream().noneMatch(ConsoleRoms::is)) {
            try {
                Source cr = ConsoleRoms.source();
                sources.add(cr);
                if (!prefs.contains("on." + cr.id))
                    prefs.edit().putBoolean("on." + cr.id, true).apply();
                changed = true;
            } catch (Exception ignored) {
            }
        }
        if (sources.stream().noneMatch(Retrostic::is)) {
            try {
                Source rs = Retrostic.source();
                sources.add(rs);
                if (!prefs.contains("on." + rs.id))
                    prefs.edit().putBoolean("on." + rs.id, true).apply();
                changed = true;
            } catch (Exception ignored) {
            }
        }
        if (sources.stream().noneMatch(Ps2Chd::is)) {
            try {
                Source pc = Ps2Chd.source();
                sources.add(pc);
                if (!prefs.contains("on." + pc.id))
                    prefs.edit().putBoolean("on." + pc.id, true).apply();
                changed = true;
            } catch (Exception ignored) {
            }
        }
        // Keep only the vetted built-in ROM sources (BlueRoms, HexRom, ConsoleROMs, Retrostic, PS2 CHD).
        if (sources.removeIf(s -> !s.builtinRomSite()))
            changed = true;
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
        return String.join(", ", names);
    }
    boolean systemSupportedByActiveSources(String code) {
        for (Source s : sources) {
            if (!enabled(s))
                continue;
            if (BlueRoms.is(s) && BlueRoms.playable(code))
                return true;
            if (HexRom.is(s) && HexRom.supported(code))
                return true;
            if (ConsoleRoms.is(s) && ConsoleRoms.supported(code))
                return true;
            if (Retrostic.is(s) && Retrostic.supported(code))
                return true;
            if (Ps2Chd.is(s) && Ps2Chd.supported(code))
                return true;
        }
        return false;
    }
    List<String> visibleActiveSystems() {
        List<String> out = new ArrayList<>();
        for (String code : visiblePlatforms())
            if (systemSupportedByActiveSources(code))
                out.add(code);
        return out;
    }
    Source blueSource() {
        for (Source s : sources)
            if (BlueRoms.is(s))
                return s;
        return null;
    }
    boolean platformVisible(String code) {
        return Systems.visible(prefs, rootState, code);
    }
    List<String> visiblePlatforms() {
        return Systems.visibleList(prefs, rootState);
    }
    String visibleKey() {
        return String.join(",", visiblePlatforms());
    }
    List<String> visibleBlueSystems() {
        List<String> out = new ArrayList<>();
        for (String code : visiblePlatforms())
            if (BlueRoms.playable(code))
                out.add(code);
        return out;
    }
    String visibleBlueKey() {
        return String.join(",", visibleBlueSystems());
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
                        if (n == 0 && result.conflicts.isEmpty() && started && !isFinishing() && !isDestroyed()) {
                            if (!unchanged)
                                onPlatformsChanged(beforeBlue);
                            meldingWeg();
                            boolean[] finished = {false};
                            Runnable runAfter = () -> {
                                if (!finished[0]) {
                                    finished[0] = true;
                                    if (after != null)
                                        after.run();
                                }
                            };
                            AlertDialog prompt = show(dialog("Nieuwe spellenmap klaarzetten")
                                    .setMessage("Deze map bevat nog geen losse consolemappen (zoals snes, gba of ps2).\n\n"
                                            + "Wil je dat DuoShop alle benodigde consolemappen automatisch aanmaakt?")
                                    .setPositiveButton("Ja, maak mappen aan", (d, i) -> {
                                        prefs.edit().putBoolean("followRoot", false).apply();
                                        onPlatformsChanged(beforeBlue);
                                        toast("Consolemappen worden automatisch aangemaakt ✓");
                                        runAfter.run();
                                    }), false);
                            Nav.Page prevParent = nav.page != null ? nav.page.parent : null;
                            prompt.setOnCancelListener(d -> {
                                if (current == prompt)
                                    nav.restore(prevParent);
                                runAfter.run();
                            });
                            return;
                        }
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
            if (enabled(s) && (HexRom.is(s) || ConsoleRoms.is(s) || Retrostic.is(s) || Ps2Chd.is(s))) {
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
        if (level < TRIM_MEMORY_UI_HIDDEN)
            return;
        Doos.ruimOp();
        // a page that is open keeps its pictures, so that it is still there when the player returns
        if (current == null || !current.isShowing()) {
            Media.images.trimToSize(24 * Net.MB);
            ingekort = true;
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
        sync();
    }
    @Override
    public void onResume() {
        super.onResume();
        active = true;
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
        disconnect();
        super.onStop();
    }
    @Override
    public void onDestroy() {
        if (live == this)
            live = null;
        generation++;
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
                : (store != null && (GameInfo.TITLE.equals(sheets.title) || "Map & opties".equals(sheets.title)
                        || "Bestand, map & opties".equals(sheets.title) || "Versies".equals(sheets.title)
                        || "Kies downloadmethode".equals(sheets.title))
                        ? store.base.key() : "");
        // photos that still stand open would hide another page and keep its keys
        if (MediaLightbox.active != null && !Objects.equals(sheets.title, currentTitle))
            MediaLightbox.active.dismiss();
        Nav.Page screen = nav.begin(sheets.title, sheets.game != null, pageKey);
        if (current != null) {
            try {
                current.dismiss();
            } catch (Exception ignored) {
            }
        }
        AlertDialog d = b.create();
        int sheetAnim = getResources().getIdentifier("DeckSheetAnim", "style", getPackageName());
        d.getWindow().setWindowAnimations(sheetAnim != 0 && !dual() && Motion.enabled() ? sheetAnim : 0);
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
            if (modeDialog == d)
                modeDialog = null;
            if (current == d) {
                current = null;
                currentGame = null;
                versions = null;
                nav.page = null;
                melding.bij();
                primary.refresh();
                if (second != null)
                    second.refresh();
            }
        });
        d.setOnKeyListener((dlg, code, event) -> {
            invoer();
            controls.key(event);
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
                    dlg.cancel();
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
                    }
                    if (moved)
                        playSfx(SoundEngine.MOVE);
                } else if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    View focused = d.getCurrentFocus();
                    if (focused instanceof Button || klinktZelf(focused))
                        playSfx(SoundEngine.MOVE);
                } else if ((code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_ENTER
                        || code == KeyEvent.KEYCODE_DPAD_CENTER) && event.getRepeatCount() == 0) {
                    View focused = d.getCurrentFocus();
                    if (focused != null && (focused == d.getButton(-2)
                            || gameInfoMgr != null && focused == gameInfoMgr.soloBackBtn))
                        playSfx(SoundEngine.BACK);
                    // a photo and the heart of Spelgegevens sound when they are pressed
                    else if ((lv == null || !lv.hasFocus()) && !(focused instanceof EditText) && !klinktZelf(focused)
                            && !(focused instanceof GameInfo.Polaroid) && !(focused instanceof GameInfo.Hart))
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
            if (Build.VERSION.SDK_INT >= 33)
                d.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
            sheets.style(d);
            nav.focus(d, screen);
        } catch (WindowManager.BadTokenException ignored) {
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
        return d;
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
        AlertDialog d = show(sheets.builder(title, game)
                                     .setAdapter(sheets.rows(items, game != null, disabled),
                                             (dialog, i) -> {
                                                 if (!disabled.contains(i) && current == dialog) {
                                                     long tok = sound != null ? sound.lastPlayToken() : 0L;
                                                     nav.selected(page[0], i, action);
                                                     if (sound != null && sound.lastPlayToken() == tok)
                                                         playSfx(SoundEngine.SELECT);
                                                 }
                                             }),
                false);
        page[0] = nav.page;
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
        edit.setHint(hint);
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
                TextView chip = sheets.label(term, Scene.bold, 15, Scene.ink);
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
            clr.setContentDescription("Recente zoektermen wissen");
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
                : title.startsWith("Plak")       ? "Controleren"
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
                        .setMessage("Kies je favoriete retrospellen uit de winkel. Log één keer in bij TorBox "
                                + "en DuoShop regelt de rest automatisch.\n\n"
                                + "Download alleen spellen die je mag gebruiken.")
                        .setPositiveButton("Verder", (d, i) -> prefs.edit().putBoolean("introDone", true).apply())
                        .setNeutralButton("TorBox koppelen", (d, i) -> {
                            prefs.edit().putBoolean("introDone", true).apply();
                            TorBoxSetup.open(this, null);
                        }),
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
    void sourcesMenu() {
        sourcesSettings();
    }
    void sourcesSettings() {
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        for (Source s : sources) {
            if (!s.builtinRomSite())
                continue;
            boolean on = enabled(s);
            String shortInfo = BlueRoms.is(s) ? BlueRoms.PLATFORMS.size() + " consoles · Magnets"
                    : HexRom.is(s) ? "3DS, Wii, GC, PS2, PSP, GBA, N64 · ZIP"
                    : ConsoleRoms.is(s) ? "51 consoles · ZIP"
                    : Retrostic.is(s) ? Retrostic.PLATFORMS.size() + " consoles · ZIP"
                    : "PlayStation 2 · compact CHD";
            opts.add(s.name + "   ·   " + (on ? "Aan" : "Uit") + "\n" + shortInfo);
            acts.add(() -> {
                boolean next = !enabled(s);
                prefs.edit().putBoolean("on." + s.id, next).apply();
                playSfx(next ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
                if (!next)
                    forget(s);
                reload(true);
                sourcesSettings();
            });
        }
        boolean ask = askSourceOnDownload();
        opts.add("Bron kiezen bij downloaden   ·   " + (ask ? "Aan" : "Uit") + "\n"
                + (ask ? "Kies zelf de bron bij elke download" : "Standaard automatisch"));
        acts.add(() -> {
            boolean next = !askSourceOnDownload();
            prefs.edit().putBoolean("askSource", next).apply();
            playSfx(next ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            sourcesSettings();
        });
        int regPref = RegionPref.current(prefs);
        opts.add("Regio-voorkeur   ·   " + RegionPref.shortLabel(regPref)
                + "\nGeeft voorrang aan jouw gewenste regio (USA 60Hz, Europa of Japan)");
        acts.add(this::regionPrefMenu);
        opts.add("Bronnen verversen\nLijsten nu bijwerken");
        acts.add(() -> {
            if (activeRomSourceCount() == 0) {
                toast("Zet eerst minstens één ROM-bron aan.");
                return;
            }
            playSfx(SoundEngine.SELECT);
            reload(true);
            toast("Bronnen worden ververst…");
        });
        page("Bronnen", opts, Collections.emptySet(), i -> acts.get(i).run(), this::sourcesSettings);
    }
    void regionPrefMenu() {
        int cur = RegionPref.current(prefs);
        List<String> opts = new ArrayList<>();
        for (int i = 0; i < RegionPref.LABELS.length; i++)
            opts.add(RegionPref.LABELS[i] + (cur == i ? "   ·   Actief" : ""));
        page("Regio-voorkeur", opts, Collections.emptySet(), i -> {
            RegionPref.set(prefs, i);
            playSfx(SoundEngine.SELECT);
            if (browser.here())
                browser.resortRegions();
            sourcesSettings();
        }, this::regionPrefMenu);
    }
    int legacyCount() {
        try {
            return new JSONArray(prefs.getString("legacySources", "[]")).length();
        } catch (Exception e) {
            return 0;
        }
    }
    void legacySourcesMenu() {
        StringBuilder body = new StringBuilder(
                "Deze eerdere eigen bronnen worden in deze versie niet meer actief geladen, "
                        + "maar zijn veilig bewaard:\n");
        try {
            JSONArray a = new JSONArray(prefs.getString("legacySources", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null)
                    continue;
                body.append("\n· ").append(clean(o.optString("name", o.optString("type", "Onbekend")), 42));
                String type = o.optString("type", "");
                if (!type.isEmpty())
                    body.append(" (").append(clean(type, 24)).append(")");
            }
        } catch (Exception ignored) {
        }
        confirm("Oude bronnen (inactief)", body.toString(), "Sluiten", () -> {});
    }
    void source(Source s) {
        List<String> list = new ArrayList<>(Arrays.asList(
                enabled(s) ? "Uitschakelen" : "Inschakelen", "Controleren en voorbeeld", "Verwijderen"));
        if (!s.url.isEmpty()) {
            list.add("Eigen sleutel instellen");
            if (vault.has(s.id))
                list.add("Sleutel wissen");
        }
        boolean locked = s.type.equals("newznab") && !links.pro();
        Set<Integer> disabled = locked ? new HashSet<>(Arrays.asList(0, 1, 3)) : Collections.emptySet();
        if (locked)
            list.set(0, "Nieuwsgroepen   ·   Pro nodig");
        boolean keyFirst = !locked && s.indexer() && !vault.has(s.id);
        if (keyFirst) {
            list.add(0, list.remove(3));
            disabled = Collections.singleton(2);
        }
        page(s.name, list, disabled, row -> {
            int i = keyFirst ? (row == 0 ? 3 : row - 1) : row;
            if (i == 0) {
                prefs.edit().putBoolean("on." + s.id, !enabled(s)).apply();
                if (!enabled(s))
                    forget(s);
                reload(true);
                source(s);
            }
            if (i == 1) {
                if (s.searchable() && query.isEmpty() && !BlueRoms.is(s)) {
                    input("Zoek bij " + s.name, "", "Titel van een spel", false,
                            value -> test(s, clean(value, 80)));
                    return;
                }
                test(s, query);
            }
            if (i == 2)
                confirm("Bron verwijderen?", s.info(), "Verwijderen", () -> {
                    sources.remove(s);
                    forget(s);
                    saveSources();
                    SharedPreferences.Editor ed = prefs.edit().remove("on." + s.id);
                    if (BlueRoms.is(s))
                        ed.putBoolean("blueRemoved", true);
                    ed.apply();
                    vault.remove(s.id);
                    reload(true);
                });
            if (i == 3 && s.indexer()) {
                try {
                    links.key(s, false);
                } catch (Exception e) {
                    toast(message(e));
                }
            } else if (i == 3)
                input("Alleen voor " + s.url, "", "Eigen bronsleutel", true, v -> doWork(() -> {
                    vault.put(s.id, v);
                    return true;
                }, ok -> reload(true)));
            if (i == 4) {
                vault.remove(s.id);
                reload(true);
            }
        }, () -> source(s));
    }
    void test(Source s, String q) {
        doWork("Bron controleren…", s.name + " wordt getest", () -> fetch(s, q, blueScope().isEmpty() ? null : blueScope()), hits -> {
            StringBuilder b = new StringBuilder(s.info() + "\n\n" + hits.size() + " resultaten\n");
            for (Game g : hits.subList(0, Math.min(5, hits.size())))
                b.append("\n").append(g.title).append("  ·  ").append(g.system);
            confirm("Test · " + s.name, b.toString(), "Sluiten", () -> {});
        });
    }
    List<Game> fetch(Source s, String q) throws Exception {
        return fetch(s, q, null);
    }
    List<Game> fetch(Source s, String q, String scope) throws Exception {
        require(!s.type.equals("newznab") || links.pro(), "Nieuwsgroepen vereisen Pro.");
        String key = s.url.isEmpty() ? null : vault.get(s.id);
        require(key == null || !key.equals(vault.get(Vault.ACCOUNT)), "Gebruik een aparte bronsleutel.");
        List<Game> list = BlueRoms.is(s) ? BlueRoms.fetch(net, q, scope)
                : HexRom.is(s) ? HexRom.fetch(net, q, scope)
                : ConsoleRoms.is(s) ? ConsoleRoms.fetch(net, q, scope)
                : Retrostic.is(s) ? Retrostic.fetch(net, q, scope)
                : Ps2Chd.is(s) ? Ps2Chd.fetch(net, q, scope)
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
        copies.remove(s.id);
        updated.remove(s.id);
        Context app = getApplicationContext();
        if (Offline.allowed(s.id))
            catalogIO.execute(() -> Offline.forget(app, s.id));
    }
    void cache(Source s, List<Game> hits, long stamp) {
        if (!Offline.allowed(s.id))
            return;
        Context app = getApplicationContext();
        catalogIO.execute(() -> {
            try {
                Offline.put(app, s.id, hits, stamp);
                Offline copy = new Offline(Offline.snapshot(hits), stamp);
                ui.post(() -> {
                    if (live == this && sources.contains(s) && enabled(s)
                            && updated.getOrDefault(s.id, 0L) == stamp)
                        copies.put(s.id, copy);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (live == this && sources.contains(s) && enabled(s))
                        toast("Offline bewaren van " + s.name + " is niet gelukt.");
                });
            }
        });
    }
    void feed(String id, int gen, Callable<List<Game>> load) {
        Source source = sources.stream().filter(s -> s.id.equals(id)).findFirst().orElse(null);
        boolean shared = source != null && Offline.allowed(id);
        boolean browse = shared && query.isEmpty() && blueScope().isEmpty();
        Offline local = browse ? copies.get(id) : null;
        feeds.put(id, local != null ? local.games : Collections.emptyList());
        pending++;
        Runnable request = () -> async(() -> {
            List<Game> hits = new ArrayList<>();
            String failure = "";
            try {
                hits = load.call();
                if (browse)
                    require(!hits.isEmpty(), "Bron gaf geen titels terug.");
            } catch (Exception e) {
                failure = message(e);
            }
            List<Game> result = hits;
            String msg = failure;
            ui.post(() -> {
                if (gen != generation || live != this)
                    return;
                if (msg.isEmpty()) {
                    feeds.put(id, result);
                    if (browse) {
                        long stamp = System.currentTimeMillis();
                        updated.put(id, stamp);
                        cache(source, result, stamp);
                    }
                } else
                    errors.put(id, msg);
                pending--;
                render();
            });
        });
        if (browse && local == null) {
            Context app = getApplicationContext();
            catalogIO.execute(() -> {
                Offline copy = Offline.get(app, source);
                if (copy != null)
                    ui.post(() -> {
                        if (gen != generation || live != this || !enabled(source)
                                || !sources.contains(source))
                            return;
                        copies.put(id, copy);
                        updated.put(id, copy.time);
                        feeds.put(id, copy.games);
                        render();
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
    String blueLoaded = "";
    String blueQuery() {
        return BlueRoms.query(query);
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
    static double ratingOf(Game g) {
        if (g == null || g.blue == null)
            return -1.0;
        String raw = g.blue.details != null && g.blue.details.score != null && !g.blue.details.score.isEmpty()
                ? g.blue.details.score : g.blue.score;
        if (raw == null || raw.isEmpty())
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
        if (g.blue != null && g.blue.details != null && g.blue.details.genre != null
                && !g.blue.details.genre.isEmpty())
            return g.blue.details.genre;
        if (g.hexrom != null && g.hexrom.genre != null && !g.hexrom.genre.isEmpty())
            return g.hexrom.genre;
        if (g.ps2chd != null && g.ps2chd.genreSlug != null && !g.ps2chd.genreSlug.isEmpty())
            return Character.toUpperCase(g.ps2chd.genreSlug.charAt(0)) + g.ps2chd.genreSlug.substring(1);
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
    void sortFilterMenu() {
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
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
                && extraLoaded.equals(extraState()))
            render();
        else
            reload(false);
    }
    void reload(boolean all) {
        if (game() != null && restore.isEmpty())
            restore = game().key();
        String prevBlueKey = blueLoaded;
        String prevExtraKey = extraLoaded;
        int prevBluePage = bluePage;
        boolean prevBlueMore = blueHasMore;
        int gen = ++generation;
        pending = 0;
        bluePage = 1;
        blueHasMore = false;
        blueLoadingMore = false;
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
        String q = sourceQuery;
        String blueKey = blueState(), blueQ = blueQuery(), blueSystem = blueScope();
        String scopeState = q + "\n" + blueSystem + "\n" + visibleKey();
        List<String> blueTargets = blueSystem.isEmpty()
                ? visibleBlueSystems() : Collections.singletonList(blueSystem);
        List<String> extraTargets = blueSystem.isEmpty()
                ? visiblePlatforms() : Collections.singletonList(blueSystem);
        blueLoaded = blueKey;
        extraLoaded = scopeState;
        bluePlatformsLoaded = visibleBlueKey();
        for (Source s : sources)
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
                    } else
                        feed(s.id, gen, () -> {
                            BlueRoms.Page page = BlueRoms.browseMany(net, blueQ, blueTargets, 1, subPool);
                            ui.post(() -> {
                                if (gen == generation && live == this) {
                                    bluePage = 1;
                                    blueHasMore = page.next;
                                }
                            });
                            return page.games;
                        });
                } else if (HexRom.is(s)) {
                    if (!blueSystem.isEmpty() && !HexRom.supported(blueSystem))
                        feeds.put(s.id, Collections.emptyList());
                    else if (!all && scopeState.equals(prevExtraKey) && old.containsKey(s.id)
                            && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline)
                        feeds.put(s.id, old.get(s.id));
                    else
                        feed(s.id, gen, () -> HexRom.browseMany(net, q, extraTargets, 1, subPool));
                } else if (ConsoleRoms.is(s)) {
                    if (!blueSystem.isEmpty() && !ConsoleRoms.supported(blueSystem))
                        feeds.put(s.id, Collections.emptyList());
                    else if (!all && scopeState.equals(prevExtraKey) && old.containsKey(s.id)
                            && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline)
                        feeds.put(s.id, old.get(s.id));
                    else
                        feed(s.id, gen, () -> ConsoleRoms.browseMany(net, q, extraTargets, 1, subPool));
                } else if (Retrostic.is(s)) {
                    if (!blueSystem.isEmpty() && !Retrostic.supported(blueSystem))
                        feeds.put(s.id, Collections.emptyList());
                    else if (!all && scopeState.equals(prevExtraKey) && old.containsKey(s.id)
                            && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline)
                        feeds.put(s.id, old.get(s.id));
                    else
                        feed(s.id, gen, () -> Retrostic.browseMany(net, q, extraTargets, 1, subPool));
                } else if (Ps2Chd.is(s)) {
                    if (!blueSystem.isEmpty() && !Ps2Chd.supported(blueSystem))
                        feeds.put(s.id, Collections.emptyList());
                    else if (!visiblePlatforms().contains("PS2"))
                        feeds.put(s.id, Collections.emptyList());
                    else if (!all && scopeState.equals(prevExtraKey) && old.containsKey(s.id)
                            && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline)
                        feeds.put(s.id, old.get(s.id));
                    else
                        feed(s.id, gen, () -> Ps2Chd.fetch(net, q, blueSystem, 1));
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

    void render() {
        String previous = !restore.isEmpty() ? restore : game() == null ? "" : game().key();
        filters = new ArrayList<>(Arrays.asList("Alles", "★", WITH_FILE));
        Set<String> used = new LinkedHashSet<>();
        for (List<Game> l : feeds.values())
            for (Game g : l)
                if (platformVisible(g.system))
                    used.add(g.system);
        List<String> systems = new ArrayList<>();
        for (String code : visiblePlatforms()) {
            if (systemSupportedByActiveSources(code) || used.contains(code) || code.equals(filter))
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
            rows.sort((a, b) -> {
                int cmp = Double.compare(ratingOf(b), ratingOf(a));
                return cmp != 0 ? cmp : a.first().title.compareToIgnoreCase(b.first().title);
            });
        } else if (sortMode == 2) {
            rows = new ArrayList<>(rows);
            rows.sort(Comparator.comparing(g -> g.first().title, String.CASE_INSENSITIVE_ORDER));
        } else if (sortMode == 3) {
            rows = new ArrayList<>(rows);
            rows.sort((a, b) -> {
                int cmp = Long.compare(bytesOf(a, false), bytesOf(b, false));
                return cmp != 0 ? cmp : a.first().title.compareToIgnoreCase(b.first().title);
            });
        } else if (sortMode == 4) {
            rows = new ArrayList<>(rows);
            rows.sort((a, b) -> {
                int cmp = Long.compare(bytesOf(b, true), bytesOf(a, true));
                return cmp != 0 ? cmp : a.first().title.compareToIgnoreCase(b.first().title);
            });
        }
        index = 0;
        for (int i = 0; i < rows.size(); i++)
            if (!followFirst && rows.get(i).first().key().equals(previous)) {
                index = i;
                break;
            }
        if (pending == 0 && followsReady() && !(browser.here() && browser.loading && browser.items.isEmpty())) {
            restore = "";
            if (!shiftPending && bladWens > 0) {
                int stap = bladStap(), blad = Math.min(bladWens, (rows.size() - 1) / stap);
                if (blad > index / stap)
                    index = blad * stap;
                bladWens = 0;
            }
        }
        prefs.edit().putString("filter", filter).putString("query", query).apply();
        primary.refresh();
        if (dual())
            second.refresh();
        if (pending == 0 && platforms.geteld != null)
            platforms.geteld.run();
    }
    static void prioritize(List<Group> groups, boolean onlyFiles) {
        if (onlyFiles)
            groups.removeIf(g -> !g.available());
        else
            groups.sort(Comparator.comparingInt(g -> g.available() ? 0 : 1));
    }
    static List<Group> rank(List<Group> games, String query) {
        String q = searchText(query);
        if (q.isEmpty())
            return games;
        List<List<Group>> tiers = new ArrayList<>();
        for (int i = 0; i < 5; i++) tiers.add(new ArrayList<>());
        for (Group group : games) {
            String title = searchText(group.first().title);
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
        if (blueLoadingMore)
            return "Volgende pagina laden…";
        if (pending > 0)
            return "Catalogi laden…   " + pending + " resterend";
        if (!errors.isEmpty() && errors.keySet().stream().anyMatch(copies::containsKey))
            return "Offline lijst · verversen nodig   ·   " + rows.size();
        if (!errors.isEmpty())
            return errors.size() == 1 ? "1 bron offline   ·   Details"
                                      : "Bronmeldingen (" + errors.size() + ")   ·   Details";
        return "";
    }
    void statusMenu() {
        // a tap opens what the line says: a message goes before a download or a source that is offline
        if (!bericht().isEmpty()) {
            String tekst = notice;
            meldingWeg();
            show(dialog("Melding").setMessage(tekst), false);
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
        if (errors.isEmpty()) {
            if (pending == 0)
                search();
            return;
        }
        StringBuilder msg = new StringBuilder();
        errors.forEach((k, v) -> {
            String name = sources.stream().filter(s -> s.id.equals(k)).map(s -> s.name).findFirst().orElse(k);
            msg.append(name).append("\n");
            if (copies.containsKey(k))
                msg.append("Laatst bijgewerkt ")
                        .append(Offline.age(copies.get(k).time))
                        .append(". Alleen informatie.\n");
            msg.append(v).append("\n\n");
        });
        confirm("Bronmeldingen", msg.toString(), "Opnieuw", () -> reload(true));
    }
    void pick(int next, boolean scroll) {
        followFirst = false;
        bladWens = 0;
        restore = "";
        if (!rows.isEmpty())
            index = Math.max(0, Math.min(rows.size() - 1, next));
        if (game() != null)
            prefs.edit().putString("last", game().key()).apply();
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
        if (!filter.equals(next))
            browser.close();
        focus = -1;
        topFocus = -1;
        followFirst = true;
        bladWens = 0;
        filter = next;
        shiftPending = true;
        render();
        ui.removeCallbacks(shiftReload);
        ui.postDelayed(shiftReload, 220);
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
        // In-place visual refresh with zero view teardown or screen flash!
        if (primary != null) {
            if (primary.listShelf != null)
                primary.listShelf.redraw();
            if (primary.solo.phone != null)
                primary.solo.phone.redraw();
            if (primary.getChildAt(0) instanceof ContextCard)
                primary.getChildAt(0).invalidate();
            primary.invalidate();
        }
        if (dual() && second != null) {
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
        boolean vult = shiftPending || pending > 0, kan = delta < 0 ? hier > 0 : (hier + 1) * stap < rows.size();
        int wens = vult ? Math.max(0, Math.max(bladWens, hier) + delta) : 0;
        if (vult && !kan) {
            focus = -1;
            topFocus = -1;
            bladWens = wens;
            redrawShelves();
            return;
        }
        blader(delta);
        bladWens = wens;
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
            if (delta > 0 && target >= rows.size() - 4 && canLoadMoreBlue())
                loadMoreBlue();
            if (target != index)
                playSfx(SoundEngine.TAB);
            pick(target, true);
            return;
        }
        int per = s.per(), next = index / per + delta;
        if (next >= 0 && next * per < rows.size()) {
            playSfx(SoundEngine.TAB);
            pick(Math.min(next * per + index % per, rows.size() - 1), true);
        } else if (delta > 0 && canLoadMoreBlue())
            loadMoreBlue();
        else
            pick(index, false);
    }
    void filterMenu() {
        int visibleCount = visibleActiveSystems().size();
        List<String> options =
                new ArrayList<>(Arrays.asList("Alle spellen\nAlle beschikbare spellen doorbladeren",
                        "Favorieten",
                        "Blader per systeem   ·   " + visibleCount
                                + "\nKies een console om alle beschikbare spellen te bekijken."));
        List<Runnable> actions = new ArrayList<>(Arrays.asList(() -> {
            query = "";
            changeFilter("Alles");
        }, () -> changeFilter("★"), () -> platforms.browse("")));
        options.add(1,
                "Weergave   ·   " + (listView() ? "Rij (onder elkaar)" : "Raster (grote tegels)")
                        + "\nWissel tussen grote speltegels en een lijst onder elkaar.");
        actions.add(1, () -> setListView(!listView()));
        options.add("Zichtbare platformen   ·   " + visibleCount
                + "\nBeheer je hoofdmap en schakel consoles aan of uit.");
        actions.add(() -> platforms.visibleMenu(""));
        if (canLoadMoreBlue() || libraryEnabled()) {
            options.add("Meer spellen laden\nVolgende pagina ophalen.");
            actions.add(this::more);
        }
        for (String value : filters.subList(3, filters.size())) {
            options.add(Systems.label(value) + "\n" + value);
            actions.add(() -> changeFilter(value));
        }
        page("Bladeren", options, Collections.emptySet(), i -> actions.get(i).run(), this::filterMenu);
    }
    final Platforms platforms = new Platforms(this);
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
        if (Systems.entries.containsKey(filter) && query.isEmpty()) {
            platforms.details(filter);
            return;
        }
        if (sources.isEmpty() && !libraryEnabled()) {
            try {
                sources.add(0, BlueRoms.source());
                saveSources();
            } catch (Exception ignored) {
            }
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
            current.cancel();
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
    void activateTopFocus() {
        int slot = topFocus;
        if (!query.isEmpty()) {
            if (slot == 0) {
                topFocus = -1;
                playSfx(SoundEngine.OPEN);
                filterMenu();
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
            filterMenu();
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
    boolean key(KeyEvent e) {
        invoer();
        controls.key(e);
        if (busyDialog != null && busyDialog.isShowing())
            return true;
        if (MediaLightbox.active != null && MediaLightbox.active.handleKey(e))
            return true;
        if (current != null && current.isShowing()) {
            return current.dispatchKeyEvent(e);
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
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (topFocus >= 0)
                    break;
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
                if (topFocus >= 0) {
                    topFocus = -1;
                    playSfx(SoundEngine.MOVE);
                    pick(index, true);
                    redrawShelves();
                    break;
                }
                if (focus < 0) {
                    if (rows.isEmpty()) {
                        focus = 0;
                        playSfx(SoundEngine.MOVE);
                        redrawShelves();
                    } else if (activeShelf.listScroll()) {
                        if (index >= rows.size() - 1) {
                            if (canLoadMoreBlue())
                                loadMoreBlue();
                            else {
                                focus = 0;
                                playSfx(SoundEngine.MOVE);
                                pick(index, false);
                            }
                        } else {
                            playSfx(SoundEngine.MOVE);
                            pick(index + 1, true);
                            if (index >= rows.size() - 5 && canLoadMoreBlue())
                                loadMoreBlue();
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
                                loadMoreBlue();
                            }
                        } else if (index == rows.size() - 1 && canLoadMoreBlue()) {
                            loadMoreBlue();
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

    int libraryPage = 0;
    boolean canLoadMoreBlue() {
        return !directOnly && BlueRoms.enabled(this) > 0 && blueHasMore && !blueLoadingMore && !shiftPending
                && pending == 0 && !blueLoaded.isEmpty() && blueLoaded.equals(blueState());
    }
    void loadMoreBlue() {
        if (!canLoadMoreBlue())
            return;
        Source blue = blueSource();
        if (blue == null)
            return;
        int gen = generation, next = bluePage + 1;
        String loadedKey = blueLoaded, q = blueQuery(), scope = blueScope();
        List<String> targets = scope.isEmpty() ? visibleBlueSystems() : Collections.singletonList(scope);
        if (targets.isEmpty())
            return;
        blueLoadingMore = true;
        status();
        async(() -> {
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
                if (failure != null) {
                    status();
                    toast(message(failure));
                    return;
                }
                if (!loadedKey.equals(blueLoaded) || !sources.contains(blue) || !enabled(blue)) {
                    status();
                    return;
                }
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
                int before = rows.size();
                restore = game() == null ? "" : game().key();
                followFirst = false;
                feeds.put(blue.id, curList);
                render();
                if (added > 0)
                    toast("Pagina " + next + " geladen  ·  " + Math.max(0, rows.size() - before) + " nieuwe titels");
                else
                    toast("Geen nieuwe titels op pagina " + next + ".");
            });
        });
    }
    void more() {
        ArrayList<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (canLoadMoreBlue()) {
            labels.add("BlueRoms  ·  pagina " + (bluePage + 1));
            actions.add(this::loadMoreBlue);
        }
        if (libraryEnabled()) {
            labels.add("Mijn bibliotheek  ·  volgende 100 per type");
            actions.add(() -> {
                int gen = generation, next = libraryPage + 1;
                boolean news = links.pro();
                doWork(
                        ()
                                -> {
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
                                toast("Einde van de bibliotheek.");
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
                            toast("Bibliotheek aangevuld");
                        });
            });
        }
        if (labels.isEmpty()) {
            toast("Geen actieve bron met meer pagina’s.");
            return;
        }
        if (pending > 0) {
            toast("Wacht tot de bronnen geladen zijn.");
            return;
        }
        menu("Meer laden", labels, i -> actions.get(i).run());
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
        String methodSub = DownloadMethod.label(DownloadMethod.current(prefs))
                + (DownloadMethod.askOnDownload(prefs) ? " · vragen bij download" : "");
        String tbSub = vault.has(Vault.ACCOUNT) ? links.status() : "Optioneel · Direct Turbo werkt direct";
        String mapSub = prefs.contains("map." + Systems.ROOT)
                ? visibleActiveSystems().size() + " consoles"
                        + (freeSpaceLabel().isEmpty() ? "" : " · " + freeSpaceLabel())
                : "Kies je ROM-map";
        page("Instellingen",
                Arrays.asList("Downloadmethode\n" + methodSub,
                        "TorBox\n" + tbSub,
                        "Bronnen\n" + activeRomSummary(),
                        "Opslag en uitpakken\n" + mapSub,
                        "Beeld en bediening\n" + (dual() ? "Duo" : "Eén scherm")
                                + " · " + THEMES[themeIndex()],
                        "Updates   ·   " + Updates.version(this)
                                + "\nControleren op updates"),
                Collections.emptySet(), i -> {
                    if (i == 0)
                        downloadMethodMenu();
                    if (i == 1)
                        account();
                    if (i == 2)
                        sourcesSettings();
                    if (i == 3)
                        platforms.home();
                    if (i == 4)
                        appearance();
                    if (i == 5)
                        Updates.menu(this);
                }, this::settings);
    }
    void downloadMethodMenu() {
        String cur = DownloadMethod.current(prefs);
        boolean ask = DownloadMethod.askOnDownload(prefs);
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        for (String mId : DownloadMethod.ALL) {
            boolean active = mId.equals(cur);
            String extra = "";
            if (DownloadMethod.TORBOX.equals(mId))
                extra = vault.has(Vault.ACCOUNT) ? " · Gekoppeld" : " · Nog koppelen";
            opts.add(DownloadMethod.label(mId) + (active ? "   ·   Actief" : "")
                    + "\n" + DownloadMethod.summary(mId) + extra);
            acts.add(() -> {
                DownloadMethod.set(prefs, mId);
                playSfx(SoundEngine.SELECT);
                if (DownloadMethod.TORBOX.equals(mId) && !vault.has(Vault.ACCOUNT)) {
                    account(this::downloadMethodMenu);
                    return;
                }
                downloadMethodMenu();
            });
        }
        opts.add("Methode kiezen bij downloaden   ·   " + (ask ? "Aan" : "Uit")
                + "\n" + (ask ? "Kies per spel tussen Automatisch, Direct Turbo of TorBox"
                        : "Standaard gebruikt DuoShop je gekozen methode"));
        acts.add(() -> {
            boolean next = !DownloadMethod.askOnDownload(prefs);
            DownloadMethod.setAskOnDownload(prefs, next);
            playSfx(next ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            downloadMethodMenu();
        });
        boolean wifiOnly = prefs.getBoolean("wifiOnly", false);
        opts.add("Alleen via Wi-Fi   ·   " + (wifiOnly ? "Aan" : "Uit")
                + "\n" + (wifiOnly ? "Downloads pauzeren op mobiel internet en hervatten op Wi-Fi"
                        : "Downloadt zowel via Wi-Fi als mobiel internet"));
        acts.add(() -> {
            boolean next = !prefs.getBoolean("wifiOnly", false);
            prefs.edit().putBoolean("wifiOnly", next).apply();
            playSfx(next ? SoundEngine.FAV_ON : SoundEngine.FAV_OFF);
            if (!next && DownloadQueue.hasUnpaused(this))
                BackgroundRunner.pump(this);
            downloadMethodMenu();
        });
        page("Downloadmethode", opts, Collections.emptySet(), i -> acts.get(i).run(), this::downloadMethodMenu);
    }
    void catalogues() {
        reload(true);
        toast("BlueRoms wordt ververst…");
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
        if (current != null && current == modeDialog)
            herlees();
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
        options.add("Weergave\nKies grote tegels (Raster) of spellen onder elkaar (Rij).");
        actions.add(() -> {
            setListView(!listView());
            appearance();
        });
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
        options.add("Inktkleur   ·   " + Inktdoos.gekozen() + "\nKleur van de knoppen, de rug van het schrift en Krabbel.");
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
        String gestures = "Tik op een spel om het te bekijken. "
                + (dual() || controls.pad ? "Houd een tegel vast voor een voorvertoning."
                        : "Houd een tegel vast om je favorieten te wijzigen.")
                + (shelf().mobile() ? "\nVeeg omhoog om verder te bladeren."
                        : "\nVeeg naar links of rechts om te bladeren.")
                + "\nTik op Download om te beginnen. Zijn er meerdere versies, kies dan eerst het juiste bestand.";
        String keys = "A   Open de selectie     B   Terug\n"
                + controls.mediaLabel() + "   Zoek / Foto's     " + controls.favLabel() + "   Favoriet\n"
                + "L1 / R1   Systeem     L2 / R2   Pagina     L3   Filter     R3   Menu\n"
                + "Start   Instellingen     Select   Downloads";
        confirm("Bediening", controls.pad ? keys + "\n\n" + gestures
                : gestures + "\n\nSluit een controller aan voor vaste pagina’s, een focusring en knopaanwijzingen.",
                "Sluiten", () -> {});
    }
    Box accountBox() throws Exception {
        return new Box(net, vault.get(Vault.ACCOUNT));
    }
    void account() {
        account(null);
    }
    void folderGuide(Runnable after) {
        confirm("Kies je spellenmap",
                "Selecteer je ROMs-map. DuoShop zet elk spel daarna automatisch in de juiste consolemap.",
                "Map kiezen", () -> {
                    afterFolder = after;
                    folder(Systems.ROOT);
                });
    }
    void account(Runnable onLinked) {
        if (!vault.has(Vault.ACCOUNT)) {
            TorBoxSetup.open(this, onLinked);
            return;
        }
        page("TorBox   ·   " + links.status(),
                Arrays.asList("Account controleren",
                        libraryEnabled() ? "Bibliotheek verbergen" : "Toon mijn bestanden in de catalogus",
                        "Meer resultaten laden", "Account loskoppelen"),
                Collections.emptySet(),
                i -> {
                    if (i == 0)
                        links.check(true);
                    if (i == 1) {
                        prefs.edit().putBoolean("library", !libraryEnabled()).apply();
                        reload(true);
                        account(onLinked);
                    }
                    if (i == 2)
                        more();
                    if (i == 3 && (hasActiveDownload() || DownloadQueue.size(this) > 0)) {
                        downloads();
                        return;
                    }
                    if (i == 3)
                        confirm("Account loskoppelen?",
                                "De lokale sleutel en taak worden gewist. Opdrachten op TorBox zelf blijven "
                                        + "bestaan.",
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
                }, () -> account(onLinked));
    }
    void device(JSONObject j, int id, Runnable onLinked) throws Exception {
        if (id != authGeneration)
            return;
        String code = j.getString("code");
        require(code.matches("[0-9]{6}"), "Ongeldige koppelcode.");
        String token = j.getString("device_code");
        long interval = Math.max(5, j.getLong("interval")) * 1000L;
        long expires = SystemClock.elapsedRealtime() + Math.min(1800, j.getLong("expires_in")) * 1000L;
        AlertDialog d = show(
                dialog("Koppelcode   " + code)
                        .setMessage("Open https://tor.box/link op je telefoon en voer deze code in. Deel de "
                                + "code met niemand. DuoShop controleert de koppeling automatisch."),
                true);
        d.setOnDismissListener(x -> {
            if (current == d) {
                current = null;
                currentGame = null;
                versions = null;
                nav.page = null;
                primary.refresh();
                if (second != null)
                    second.refresh();
            }
            if (id == authGeneration)
                authGeneration++;
        });
        ui.postDelayed(new Runnable() {
            public void run() {
                if (id != authGeneration || !d.isShowing())
                    return;
                if (SystemClock.elapsedRealtime() >= expires) {
                    d.dismiss();
                    toast("Code verlopen.");
                    return;
                }
                if (!active) {
                    ui.postDelayed(this, interval);
                    return;
                }
                async(() -> {
                    try {
                        String k = new Box(net, null).redeem(token);
                        ui.post(() -> {
                            if (id != authGeneration)
                                return;
                            if (k == null)
                                ui.postDelayed(this, interval);
                            else {
                                d.dismiss();
                                connect(k, ++authGeneration, onLinked);
                            }
                        });
                    } catch (Exception e) {
                        ui.post(() -> {
                            if (id == authGeneration) {
                                d.dismiss();
                                toast(message(e));
                            }
                        });
                    }
                });
            }
        }, interval);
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
                                + ") is klaar. Wil je nu meteen je ROMs-map kiezen zodat je direct spellen kunt downloaden?",
                        "Kies ROM-map", () -> folderGuide(null));
                return;
            }
            confirm("Mijn TorBox", "Ook je eigen beschikbare spelbestanden tussen de resultaten tonen?",
                    "Tonen", () -> {
                        prefs.edit().putBoolean("library", true).apply();
                        reload(true);
                    });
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
                                        if (!Systems.follows(prefs)) {
                                            rootState = null;
                                            rootScanning = false;
                                            rootScanningUri = "";
                                        }
                                        for (Source s : sources)
                                            if (!enabled(s))
                                                forget(s);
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
                getContentResolver().takePersistableUriPermission(uri, rw);
                String old = prefs.getString("map." + folderSystem, null);
                boolean isRoot = Systems.ROOT.equals(folderSystem);
                if (isRoot)
                    Systems.clearChildren(prefs);
                prefs.edit().putString("map." + folderSystem, uri.toString()).remove("picker").apply();
                if (old != null && !prefs.getAll().containsValue(old))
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
    void manual() {
        manual(null);
    }
    String torrentSystem;
    void manual(String preset) {
        boolean news = links.pro();
        page("Eigen bestand",
                Arrays.asList("Magnet of directe HTTPS-bestandslink", "Lokaal .torrent-bestand",
                        "Lokaal .nzb-bestand" + (news ? "" : "   ·   Pro nodig")
                                + "\nControleer je TorBox Pro-account bij Instellingen › TorBox."),
                news ? Collections.emptySet() : Collections.singleton(2), i -> {
                    if (i == 1 || i == 2) {
                        torrentSystem = preset;
                        picker(i == 2 ? 14 : 12);
                        return;
                    }
                    input("Eigen bestandslink", "", "magnet:?xt=urn:btih:… of https://…/spel.gb", true, v -> {
                        boolean magnet = Box.magnet(v);
                        String file = magnet ? "Eigen magnet" : Files.safe(https(v).getPath());
                        Receive<String> add = system -> {
                            Game g = new Game(file, system, "Eigen link");
                            g.link = v;
                            g.file = magnet ? "" : file;
                            require(magnet || Systems.fits(system, file),
                                    "Dit bestand past niet bij je systeem.");
                            candidate(g, null);
                        };
                        if (preset == null)
                            systems(add);
                        else
                            add.got(preset);
                    });
                }, () -> manual(preset));
    }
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
    static String size(long n) {
        if (n <= 0)
            return "";
        String[] units = {"B", "kB", "MB", "GB", "TB", "PB", "EB"};
        int i = 0;
        double size = n;
        while (size >= 1000 && i < units.length - 1) {
            size /= 1000;
            i++;
        }
        java.text.NumberFormat fmt = java.text.NumberFormat.getInstance(Locale.forLanguageTag("nl-NL"));
        fmt.setMaximumFractionDigits(2);
        return "   ·   " + fmt.format(size) + " " + units[i];
    }
    void candidate(Game g, byte[] torrent) {
        if (g.offline) {
            confirm(g.title,
                    "Offline informatie van " + g.source
                            + ". Controleer de bron opnieuw voor actuele bestanden en licenties.",
                    "Verversen", () -> reload(true));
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
            review(g, torrent, g.ref == null ? "Beschikbaarheid nog niet bevestigd" : "In je bibliotheek");
    }
    void review(Game g, byte[] torrent, String state) {
        String origin = g.ref != null          ? "Mijn bibliotheek"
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
                selected, title, system, key, method, approxSize, romSha1);
        int pos = BackgroundRunner.enqueue(this, entry, net);
        status();
        return pos;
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
                    } else if (g.hexrom != null) {
                        ui.post(() -> {
                            if (job == this && live == Main.this && !cancelled)
                                update("Downloadlink ophalen…");
                        });
                        link = HexRom.resolveDownload(net, g);
                        resolvedFile = g.file;
                    } else if (g.consoleroms != null) {
                        ui.post(() -> {
                            if (job == this && live == Main.this && !cancelled)
                                update("Downloadlink ophalen…");
                        });
                        link = ConsoleRoms.resolveDownload(net, g);
                        resolvedFile = g.file;
                    } else if (g.retrostic != null) {
                        ui.post(() -> {
                            if (job == this && live == Main.this && !cancelled)
                                update("Downloadlink ophalen…");
                        });
                        link = Retrostic.resolveDownload(net, g);
                        if (g.file != null && !g.file.isEmpty())
                            resolvedFile = g.file;
                        else {
                            try {
                                resolvedFile = Files.safe(https(link).getPath());
                            } catch (Exception ignored) {
                            }
                        }
                    } else if (g.ps2chd != null) {
                        ui.post(() -> {
                            if (job == this && live == Main.this && !cancelled)
                                update("CHD-link ophalen…");
                        });
                        link = Ps2Chd.resolveDownload(net, g);
                        resolvedFile = g.file;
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
