package nl.duodeck;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Local-only BIOS & firmware readiness scanner + dedicated DuoShop BIOS section.
 * Scans the user's own BIOS/system/ROM folders via Android SAF to report which consoles
 * are ready to play and which exact BIOS filenames emulators expect — never bundles,
 * downloads, or links to copyrighted BIOS files.
 */
final class BiosCheck {
    static final String TITLE = "BIOS-sectie";
    static final String MAP_KEY = "map.BIOS";
    private static final int MAX_FILES_SCAN = 1500;

    static final class Spec {
        final String system;
        final boolean required;
        final String[] displayFiles;
        final String[] matchExact;
        final String[] matchPrefix;
        final String[] matchExt;
        final String folderHint;
        final String note;

        Spec(String system, boolean required, String[] displayFiles, String[] matchExact,
                String[] matchPrefix, String[] matchExt, String folderHint, String note) {
            this.system = system;
            this.required = required;
            this.displayFiles = displayFiles;
            this.matchExact = matchExact;
            this.matchPrefix = matchPrefix;
            this.matchExt = matchExt;
            this.folderHint = folderHint;
            this.note = note;
        }

        boolean matchesFile(String fileName, long size) {
            if (fileName == null || fileName.isEmpty() || size <= 0L)
                return false;
            String low = fileName.toLowerCase(Locale.ROOT).trim();
            for (String ex : matchExact)
                if (low.equals(ex))
                    return true;
            if ("PS1".equals(system))
                return low.matches("scph[0-9]{4}\\.bin");
            if ("PS2".equals(system))
                return low.matches("(?:scph[0-9]{5}|ps2-[a-z0-9._-]+)\\.(?:bin|rom)");
            if (matchPrefix.length > 0 && matchExt.length > 0) {
                boolean extOk = false;
                for (String ext : matchExt)
                    if (low.endsWith("." + ext)) {
                        extOk = true;
                        break;
                    }
                if (extOk) {
                    for (String pre : matchPrefix)
                        if (low.startsWith(pre))
                            return true;
                }
            }
            return false;
        }

        String expectedSummary() {
            return String.join(", ", displayFiles);
        }
    }

    static final class FoundFile {
        final String name;
        final String folder;
        final long size;

        FoundFile(String name, String folder, long size) {
            this.name = name;
            this.folder = folder;
            this.size = size;
        }
    }

    static final class Status {
        final Spec spec;
        final List<FoundFile> found;

        Status(Spec spec, List<FoundFile> found) {
            this.spec = spec;
            this.found = Collections.unmodifiableList(found);
        }

        boolean ready() {
            return !found.isEmpty();
        }
    }

    static final class Snapshot {
        final Map<String, Status> bySystem;
        final List<Status> ordered;
        final int readyRequired;
        final int totalRequired;
        final int readyAny;
        final String folderLabel;
        final boolean hasFolder;

        Snapshot(Map<String, Status> bySystem, List<Status> ordered, int readyRequired,
                int totalRequired, int readyAny, String folderLabel, boolean hasFolder) {
            this.bySystem = Collections.unmodifiableMap(bySystem);
            this.ordered = Collections.unmodifiableList(ordered);
            this.readyRequired = readyRequired;
            this.totalRequired = totalRequired;
            this.readyAny = readyAny;
            this.folderLabel = folderLabel == null ? "" : folderLabel;
            this.hasFolder = hasFolder;
        }

        Status get(String system) {
            return system == null ? null : bySystem.get(system);
        }
    }

    static final List<Spec> SPECS = Collections.unmodifiableList(Arrays.asList(
            new Spec("PS1", true,
                    new String[] {"scph5501.bin", "scph5500.bin", "scph5502.bin"},
                    new String[] {"scph5500.bin", "scph5501.bin", "scph5502.bin", "scph1001.bin",
                            "scph7001.bin", "scph7502.bin", "psxonpsp660.bin"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "DuckStation en SwanStation vereisen minstens één PlayStation 1 BIOS (USA/EU/JP)."),
            new Spec("PS2", true,
                    new String[] {"scph39001.bin", "scph70012.bin", "scph77001.bin"},
                    new String[] {"scph39001.bin", "scph70012.bin", "scph77001.bin", "scph90001.bin",
                            "scph10000.bin", "ps2-0230a-20080220.bin", "ps2-0230e-20080220.bin"},
                    new String[0], new String[0],
                    "ROMs/bios  of  ROMs/bios/ps2",
                    "NetherSX2 / PCSX2 vereist een eigen gedumpte PS2-BIOS (4 MiB .bin)."),
            new Spec("DC", true,
                    new String[] {"dc_boot.bin", "dc_flash.bin"},
                    new String[] {"dc_boot.bin", "dc_flash.bin", "naomi.zip"},
                    new String[0], new String[0],
                    "ROMs/bios/dc  of  RetroArch/system/dc",
                    "Flycast gebruikt dc_boot.bin voor originele Dreamcast-compatibiliteit en opstartscherm."),
            new Spec("Saturn", true,
                    new String[] {"saturn_bios.bin", "sega_101.bin", "mpr-17933.bin"},
                    new String[] {"saturn_bios.bin", "sega_101.bin", "mpr-17933.bin",
                            "mpr-18811-mx.ic1", "mpr-19367-mx.ic1", "hisaturn.bin"},
                    new String[] {"saturn_bios"}, new String[] {"bin"},
                    "ROMs/bios  of  RetroArch/system",
                    "Beetle Saturn en Yaba Sanshiro hebben een Sega Saturn BIOS nodig voor betrouwbare werking."),
            new Spec("MegaCD", true,
                    new String[] {"bios_CD_U.bin", "bios_CD_E.bin", "bios_CD_J.bin"},
                    new String[] {"bios_cd_u.bin", "bios_cd_e.bin", "bios_cd_j.bin",
                            "us_scd1_9210.bin", "eu_mcd1_9210.bin", "jp_mcd1_9112.bin"},
                    new String[] {"bios_cd_"}, new String[] {"bin"},
                    "ROMs/bios  of  RetroArch/system",
                    "Genesis Plus GX vereist de juiste regio-BIOS (U/E/J) voor Mega-CD / Sega CD-spellen."),
            new Spec("PCECD", true,
                    new String[] {"syscard3.pce", "syscard2.pce"},
                    new String[] {"syscard3.pce", "syscard2.pce", "syscard1.pce", "gexpress.pce"},
                    new String[] {"syscard"}, new String[] {"pce"},
                    "ROMs/bios  of  RetroArch/system",
                    "Beetle PCE vereist syscard3.pce voor PC Engine CD / TurboGrafx-CD spellen."),
            new Spec("NeoGeo", true,
                    new String[] {"neogeo.zip"},
                    new String[] {"neogeo.zip"},
                    new String[0], new String[0],
                    "ROMs/neogeo  of  ROMs/bios",
                    "FBNeo en MAME vereisen neogeo.zip in de neogeo- of bios-map."),
            new Spec("NeoCD", true,
                    new String[] {"neocd_z.rom", "neocd.bin", "000-lo.lo"},
                    new String[] {"neocd_z.rom", "neocd_f.rom", "neocd.bin", "000-lo.lo",
                            "neocdz.zip", "neocd.zip", "uni-bioscd.rom"},
                    new String[] {"neocd"}, new String[] {"rom", "bin", "zip"},
                    "ROMs/bios/neocd  of  RetroArch/system/neocd",
                    "NeoCD-core vereist een Neo Geo CD BIOS-rom."),
            new Spec("Switch", true,
                    new String[] {"prod.keys", "title.keys"},
                    new String[] {"prod.keys", "title.keys"},
                    new String[0], new String[0],
                    "ROMs/bios/switch  of  emulator keys-map",
                    "Switch-emulators vereisen je eigen prod.keys om spellen te laden."),
            new Spec("FDS", true,
                    new String[] {"disksys.rom"},
                    new String[] {"disksys.rom"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "Famicom Disk System vereist disksys.rom in de BIOS-map."),
            new Spec("3DO", true,
                    new String[] {"panafz10.bin", "panafz1.bin", "goldstar.bin"},
                    new String[] {"panafz10.bin", "panafz10-norsa.bin", "panafz1.bin",
                            "goldstar.bin", "sanyotry.bin"},
                    new String[] {"panafz"}, new String[] {"bin"},
                    "ROMs/bios  of  RetroArch/system",
                    "Opera 3DO-core vereist een Panasonic FZ-1/FZ-10 of Goldstar BIOS."),
            new Spec("Lynx", true,
                    new String[] {"lynxboot.img"},
                    new String[] {"lynxboot.img"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "Handy / Beetle Lynx vereist lynxboot.img."),
            new Spec("Amiga", true,
                    new String[] {"kick34005.A500", "kick40068.A1200"},
                    new String[] {"kick34005.a500", "kick40063.a600", "kick40068.a1200",
                            "kick33180.a500", "kick13.rom", "kick31.rom"},
                    new String[] {"kick"}, new String[] {"rom", "a500", "a600", "a1200"},
                    "ROMs/bios  of  RetroArch/system",
                    "PUAE gebruikt Amiga Kickstart ROM-bestanden (1.3 / 3.1)."),
            new Spec("PCFX", true,
                    new String[] {"pcfx.rom"},
                    new String[] {"pcfx.rom", "pcfxbios.bin"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "Beetle PC-FX vereist pcfx.rom."),
            new Spec("Coleco", true,
                    new String[] {"colecovision.rom"},
                    new String[] {"colecovision.rom", "coleco.rom"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "BlueMSX / Gearcoleco vereist colecovision.rom."),
            new Spec("Intellivision", true,
                    new String[] {"exec.bin", "grom.bin"},
                    new String[] {"exec.bin", "grom.bin"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "FreeIntv vereist zowel exec.bin als grom.bin."),
            new Spec("DS", false,
                    new String[] {"bios7.bin", "bios9.bin", "firmware.bin"},
                    new String[] {"bios7.bin", "bios9.bin", "firmware.bin", "bios7i.bin", "bios9i.bin"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "Optioneel voor standaard DS (melonDS heeft ingebouwde HLE), vereist voor DSi."),
            new Spec("GBA", false,
                    new String[] {"gba_bios.bin"},
                    new String[] {"gba_bios.bin"},
                    new String[0], new String[0],
                    "ROMs/bios  of  RetroArch/system",
                    "Optioneel: mGBA werkt ook zonder, maar gba_bios.bin toont het originele opstartscherm.")
    ));

    static final Map<String, Spec> SPEC_MAP;
    static {
        Map<String, Spec> map = new LinkedHashMap<>();
        for (Spec s : SPECS)
            map.put(s.system, s);
        SPEC_MAP = Collections.unmodifiableMap(map);
    }

    static Spec specFor(String system) {
        return system == null ? null : SPEC_MAP.get(system);
    }

    private static final Set<String> BIOS_ROOT_DIRS = new HashSet<>(Arrays.asList(
            "bios", "system", "firmware", "keys", "retroarch"));

    /** Scans the user's configured BIOS folder and ROMs/bios subfolders (strictly read-only). */
    static Snapshot scan(Context ctx, SharedPreferences prefs) {
        Map<String, List<FoundFile>> hits = new LinkedHashMap<>();
        for (Spec s : SPECS)
            hits.put(s.system, new ArrayList<>());
        if (ctx == null || prefs == null)
            return buildSnapshot(hits, "", false);

        ContentResolver cr = ctx.getContentResolver();
        int[] budget = {MAX_FILES_SCAN};
        Set<String> visitedTrees = new HashSet<>();
        String folderLabel = "";
        boolean hasFolder = false;

        // 1. Explicit BIOS folder chosen by user (map.BIOS)
        String customBios = prefs.getString(MAP_KEY, null);
        if (customBios != null && !customBios.isEmpty()) {
            try {
                Uri tree = Uri.parse(customBios);
                Systems.granted(cr, tree);
                String rootId = getTreeDocumentId(tree);
                folderLabel = Systems.location(rootId);
                hasFolder = true;
                visitedTrees.add(rootId);
                scanDir(cr, tree, rootId, folderLabel, 0, hits, budget);
            } catch (Exception ignored) {
            }
        }

        // 2. Auto-detect bios / system / firmware / keys / retroarch/system under ROM Hoofdmap
        String rootStr = prefs.getString("map." + Systems.ROOT, null);
        if (rootStr != null && !rootStr.isEmpty()) {
            try {
                Uri rootTree = Uri.parse(rootStr);
                Systems.granted(cr, rootTree);
                String rootId = getTreeDocumentId(rootTree);
                hasFolder = true;
                try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(rootTree, rootId),
                        new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                                Document.COLUMN_MIME_TYPE},
                        null, null, null)) {
                    if (cur != null) {
                        while (cur.moveToNext() && budget[0] > 0) {
                            budget[0]--;
                            String docId = cur.getString(0);
                            String name = cur.getString(1);
                            String mime = cur.getString(2);
                            if (docId == null || name == null || !Document.MIME_TYPE_DIR.equals(mime))
                                continue;
                            String low = name.toLowerCase(Locale.ROOT);
                            if (BIOS_ROOT_DIRS.contains(low) && visitedTrees.add(docId)) {
                                String loc = Systems.location(docId);
                                if (folderLabel.isEmpty() && ("bios".equals(low) || "system".equals(low)))
                                    folderLabel = loc;
                                scanDir(cr, rootTree, docId, loc, 0, hits, budget);
                            } else if (("neogeo".equals(low) || "fbneo".equals(low) || "ps2".equals(low)
                                    || "switch".equals(low)) && visitedTrees.add(docId)) {
                                // Some users keep neogeo.zip inside roms/neogeo or prod.keys in roms/switch
                                scanDir(cr, rootTree, docId, Systems.location(docId), 2, hits, budget);
                            }
                        }
                    }
                }
                if (folderLabel.isEmpty())
                    folderLabel = Systems.location(rootId) + " › bios";
            } catch (Exception ignored) {
            }
        }

        return buildSnapshot(hits, folderLabel, hasFolder);
    }

    private static void scanDir(ContentResolver cr, Uri tree, String dirId, String label,
            int depth, Map<String, List<FoundFile>> hits, int[] budget) {
        if (depth > 2 || budget[0] <= 0)
            return;
        try (Cursor cur = cr.query(buildChildDocumentsUriUsingTree(tree, dirId),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE},
                null, null, null)) {
            if (cur == null)
                return;
            while (cur.moveToNext() && budget[0] > 0) {
                budget[0]--;
                String docId = cur.getString(0);
                String name = cur.getString(1);
                String mime = cur.getString(2);
                long size = cur.isNull(3) ? 0L : cur.getLong(3);
                if (docId == null || name == null || name.isEmpty() || name.startsWith("."))
                    continue;
                if (Document.MIME_TYPE_DIR.equals(mime)) {
                    if (depth < 2)
                        scanDir(cr, tree, docId, label + " › " + name, depth + 1, hits, budget);
                    continue;
                }
                for (Spec spec : SPECS) {
                    if (spec.matchesFile(name, size)) {
                        List<FoundFile> list = hits.get(spec.system);
                        if (list != null && list.size() < 6) {
                            boolean dup = false;
                            for (FoundFile ff : list)
                                if (ff.name.equalsIgnoreCase(name)) {
                                    dup = true;
                                    break;
                                }
                            if (!dup)
                                list.add(new FoundFile(name, label, size));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static Snapshot buildSnapshot(Map<String, List<FoundFile>> hits, String folderLabel, boolean hasFolder) {
        Map<String, Status> bySys = new LinkedHashMap<>();
        List<Status> ordered = new ArrayList<>();
        int readyReq = 0, totalReq = 0, readyAny = 0;
        for (Spec s : SPECS) {
            List<FoundFile> found = hits.getOrDefault(s.system, Collections.emptyList());
            Status st = new Status(s, found);
            bySys.put(s.system, st);
            ordered.add(st);
            if (st.ready())
                readyAny++;
            if (s.required) {
                totalReq++;
                if (st.ready())
                    readyReq++;
            }
        }
        return new Snapshot(bySys, ordered, readyReq, totalReq, readyAny, folderLabel, hasFolder);
    }

    /** Short one-line StoreDetail/Showcase status text (empty if console needs no BIOS). */
    static String storeStatus(Snapshot snap, String system) {
        Spec sp = specFor(system);
        if (sp == null)
            return "";
        Status st = snap == null ? null : snap.get(system);
        if (st != null && st.ready())
            return "Gevonden ✓ · " + st.found.get(0).name;
        if (sp.required)
            return "Vereist · " + sp.displayFiles[0] + " (niet gevonden)";
        return "Optioneel · " + sp.displayFiles[0];
    }

    // ---- Interactive BIOS Section Screen (works on Duo, Swapped Duo, Single Screen & Phone) ----

    static final class Row {
        final Status status;
        final boolean child;
        final String actionId;
        final String label;
        final String subtitle;
        final String glyph;
        final int tintColor;

        Row(Status status, boolean child, String actionId, String label, String subtitle,
                String glyph, int tintColor) {
            this.status = status;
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

    final Main m;
    final List<Row> rows = new ArrayList<>();
    Snapshot snapshot;
    String expandedSys = null;
    boolean scanning;
    AlertDialog dialog;
    BaseAdapter adapter;

    BiosCheck(Main owner, String initialFocusSys) {
        m = owner;
        snapshot = m.biosSnapshot;
        if (initialFocusSys != null && SPEC_MAP.containsKey(initialFocusSys))
            expandedSys = initialFocusSys;
    }

    static void open(Main m) {
        open(m, null);
    }

    static void open(Main m, String focusSystem) {
        BiosCheck mgr = new BiosCheck(m, focusSystem);
        m.biosMgr = mgr;
        mgr.show();
    }

    boolean visible() {
        if (m.biosMgr != this || m.current == null || !m.current.isShowing())
            return false;
        return dialog == null ? TITLE.equals(m.currentTitle) : m.current == dialog;
    }

    boolean collapseIfExpanded() {
        if (expandedSys == null)
            return false;
        String prev = expandedSys;
        expandedSys = null;
        rebuildRows();
        for (int i = 0; i < rows.size(); i++)
            if (!rows.get(i).child && rows.get(i).status != null && prev.equals(rows.get(i).status.spec.system)) {
                syncSelection(i);
                break;
            }
        m.playSfx(SoundEngine.BACK);
        return true;
    }

    Status selectedStatus(int rowIndex) {
        if (rowIndex >= 0 && rowIndex < rows.size())
            return rows.get(rowIndex).status;
        return null;
    }

    private void show() {
        rebuildRows();
        adapter = new BaseAdapter() {
            public int getCount() {
                return rows.size();
            }
            public Row getItem(int i) {
                return rows.get(i);
            }
            public long getItemId(int i) {
                return i;
            }
            public boolean isEnabled(int i) {
                return i >= 0 && i < rows.size() && !"scanning".equals(rows.get(i).actionId);
            }
            public boolean areAllItemsEnabled() {
                for (Row r : rows)
                    if ("scanning".equals(r.actionId))
                        return false;
                return true;
            }
            public View getView(int i, View convert, ViewGroup parent) {
                return buildRowView(parent.getContext(), i, false, false);
            }
        };
        AlertDialog.Builder b = m.dialog(TITLE)
                .setAdapter(adapter, (d, i) -> {});
        AlertDialog d = m.show(b, false);
        dialog = d;
        if (m.nav.page != null)
            m.nav.page.reopen = () -> BiosCheck.open(m, expandedSys);
        ListView lv = d.getListView();
        if (lv != null) {
            lv.setOnItemClickListener((parent, view, position, id) -> handleClick(position));
        }
        d.setOnDismissListener(x -> {
            if (m.biosMgr == this)
                m.biosMgr = null;
            if (m.current == d) {
                m.current = null;
                m.currentGame = null;
                m.versions = null;
                m.nav.page = null;
                m.primary.refresh();
                if (m.second != null)
                    m.second.refresh();
            }
        });
        focusExpandedSystem();
        if (lv != null)
            lv.post(this::focusExpandedSystem);
        scanAsync(false);
    }

    private void focusExpandedSystem() {
        if (expandedSys == null || !visible())
            return;
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).child && rows.get(i).status != null
                    && expandedSys.equals(rows.get(i).status.spec.system)) {
                syncSelection(i);
                return;
            }
        }
    }

    void scanAsync(boolean notify) {
        if (scanning)
            return;
        scanning = true;
        rebuildRows();
        Context app = m.getApplicationContext();
        SharedPreferences sp = m.prefs;
        m.async(() -> {
            Snapshot fresh = scan(app, sp);
            m.ui.post(() -> {
                if (Main.live != m)
                    return;
                m.biosSnapshot = fresh;
                scanning = false;
                snapshot = fresh;
                if (visible()) {
                    rebuildRows();
                    focusExpandedSystem();
                    if (notify)
                        m.toast("BIOS-scan klaar · " + fresh.readyRequired + "/" + fresh.totalRequired + " vereiste consoles");
                }
            });
        });
    }

    void rebuildRows() {
        rows.clear();
        Snapshot snap = snapshot != null ? snapshot : m.biosSnapshot;
        String customUri = m.prefs.getString(MAP_KEY, null);
        String biosPath = customUri != null
                ? Systems.path(m.prefs, "BIOS")
                : (snap != null && !snap.folderLabel.isEmpty() ? snap.folderLabel : "ROMs/bios (automatisch)");
        rows.add(new Row(null, false, "pick_bios",
                "BIOS-map   ·   " + (customUri != null ? "Eigen map" : "Automatisch"),
                biosPath + "  ·  Tik om een eigen BIOS-map te kiezen",
                "folder", 0xffd97706));

        if (scanning && snap == null) {
            rows.add(new Row(null, false, "scanning", "BIOS-mappen scannen…",
                    "Controleert je lokale BIOS- en systeemmappen.", "search", 0xff2563eb));
        } else {
            List<Status> list = new ArrayList<>(snap != null ? snap.ordered : Collections.emptyList());
            if (list.isEmpty()) {
                for (Spec sp : SPECS)
                    list.add(new Status(sp, Collections.emptyList()));
            }
            // Prioritize consoles the user actually has ROMs for or has visible, then required missing, then ready
            Set<String> ownedSystems = new HashSet<>();
            for (OwnedRoms.Entry oe : m.owned.values())
                ownedSystems.add(oe.system);
            list.sort((a, b) -> {
                boolean ao = ownedSystems.contains(a.spec.system);
                boolean bo = ownedSystems.contains(b.spec.system);
                if (ao != bo) return ao ? -1 : 1;
                if (a.spec.required != b.spec.required) return a.spec.required ? -1 : 1;
                if (a.ready() != b.ready()) return a.ready() ? 1 : -1;
                return Systems.label(a.spec.system).compareToIgnoreCase(Systems.label(b.spec.system));
            });
            for (Status st : list) {
                boolean open = st.spec.system.equals(expandedSys);
                String sysLabel = Systems.label(st.spec.system);
                String badge = st.ready() ? "✓ Klaar"
                        : st.spec.required ? "Ontbreekt" : "Optioneel";
                String sub = st.ready()
                        ? st.found.get(0).name
                                + (st.found.size() > 1 ? " (+" + (st.found.size() - 1) + ")" : "")
                                + "  ·  " + st.found.get(0).folder
                        : "Verwacht: " + st.spec.expectedSummary();
                int col = st.ready() ? OK : st.spec.required ? 0xffd97706 : (night ? 0xff475569 : 0xff64748b);
                rows.add(new Row(st, false, "sys:" + st.spec.system,
                        sysLabel + "   ·   " + badge, sub, "sys:" + st.spec.system, col));
                if (open) {
                    rows.add(new Row(st, true, "info",
                            "Doelmap: " + st.spec.folderHint,
                            st.spec.note, "info", 0xff2563eb));
                    if (st.ready()) {
                        StringBuilder foundLine = new StringBuilder();
                        for (int fi = 0; fi < st.found.size(); fi++) {
                            if (fi > 0) foundLine.append(" · ");
                            FoundFile ff = st.found.get(fi);
                            foundLine.append(ff.name);
                            if (ff.size > 0)
                                foundLine.append(" (").append(Main.size(ff.size).replaceFirst("^[\\s·]+", "")).append(")");
                        }
                        rows.add(new Row(st, true, "found",
                                "Gevonden bestanden (" + st.found.size() + ")",
                                foundLine.toString(), "check", OK));
                    } else {
                        rows.add(new Row(st, true, "expected",
                                "Verwachte bestandsnamen",
                                st.spec.expectedSummary() + " · plaats je eigen dump in de BIOS-map",
                                "folder", 0xffd97706));
                    }
                }
            }
        }

        if (!scanning) {
            rows.add(new Row(null, false, "rescan", "BIOS-map opnieuw scannen",
                    "Controleert opnieuw alle lokale BIOS-bestanden", "search", 0xff2563eb));
        }
        if (customUri != null) {
            rows.add(new Row(null, false, "clear_bios", "Eigen BIOS-map loskoppelen",
                    "Gebruik weer automatisch ROMs/bios onder je hoofdmap", "trash", SEA));
        }

        if (adapter != null)
            adapter.notifyDataSetChanged();
        refreshViews();
    }

    void handleClick(int i) {
        if (i < 0 || i >= rows.size())
            return;
        Row r = rows.get(i);
        if ("pick_bios".equals(r.actionId)) {
            m.playSfx(SoundEngine.OPEN);
            m.afterFolder = () -> BiosCheck.open(m, expandedSys);
            m.folder("BIOS");
            return;
        }
        if ("rescan".equals(r.actionId)) {
            m.playSfx(SoundEngine.SELECT);
            scanAsync(true);
            return;
        }
        if ("clear_bios".equals(r.actionId)) {
            String old = m.prefs.getString(MAP_KEY, null);
            m.prefs.edit().remove(MAP_KEY).apply();
            if (old != null && !m.prefs.getAll().containsValue(old)) {
                try {
                    m.getContentResolver().releasePersistableUriPermission(Uri.parse(old), 3);
                } catch (Exception ignored) {
                }
            }
            m.playSfx(SoundEngine.BACK);
            m.toast("Automatische BIOS-map hersteld");
            scanAsync(false);
            return;
        }
        if (!r.child && r.status != null) {
            String code = r.status.spec.system;
            if (code.equals(expandedSys)) {
                expandedSys = null;
                m.playSfx(SoundEngine.BACK);
            } else {
                expandedSys = code;
                m.playSfx(SoundEngine.OPEN);
            }
            rebuildRows();
            for (int ri = 0; ri < rows.size(); ri++)
                if (!rows.get(ri).child && rows.get(ri).status != null
                        && code.equals(rows.get(ri).status.spec.system)) {
                    syncSelection(ri);
                    break;
                }
        }
    }

    private void syncSelection(int target) {
        if (rows.isEmpty())
            return;
        int clamped = Math.max(0, Math.min(rows.size() - 1, target));
        m.option = clamped;
        if (m.nav.page != null)
            m.nav.page.row = clamped;
        if (m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote) {
            Remote rem = (Remote) m.second.getChildAt(0);
            rem.jumpTo(clamped);
        } else if (dialog != null && dialog.getListView() != null) {
            Sheets.selectRow(dialog.getListView(), clamped);
        }
        m.invalidateTop(false);
    }

    private void refreshViews() {
        if (m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).refreshList();
        m.invalidateTop(false);
    }

    void applyHighlight(View v, int i, boolean hot) {
        if (v == null || i < 0 || i >= rows.size())
            return;
        Row r = rows.get(i);
        float density = v.getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius((r.child ? 12 : 14) * density);
        bg.setColor(hot ? (night ? 0xff2b161c : 0xfffff1f2)
                : r.child ? (night ? 0xff161f33 : 0xfff8f5ee) : surface);
        bg.setStroke(Math.round((hot ? 2f : 1f) * density), hot ? tint : border);
        v.setBackground(bg);
        View chev = v.findViewWithTag("biosArrow");
        if (chev instanceof TextView)
            ((TextView) chev).setTextColor(hot ? tint : soft);
    }

    View buildRowView(Context ctx, int i, boolean hot, boolean onCompanion) {
        if (i < 0 || i >= rows.size())
            return new View(ctx);
        Row r = rows.get(i);
        float density = ctx.getResources().getDisplayMetrics().density;
        int dp2 = Math.round(2 * density), dp8 = Math.round(8 * density),
            dp10 = Math.round(10 * density), dp11 = Math.round(11 * density),
            dp12 = Math.round(12 * density), dp14 = Math.round(14 * density);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setSoundEffectsEnabled(false);
        if (r.child) {
            card.setPadding(Math.round((onCompanion ? 18 : 24) * density),
                    Math.round((onCompanion ? 7 : 9) * density), dp12,
                    Math.round((onCompanion ? 7 : 9) * density));
        } else {
            card.setPadding(dp12, Math.round((onCompanion ? 8 : 10) * density), dp12,
                    Math.round((onCompanion ? 8 : 10) * density));
        }
        float rad = (r.child ? 12 : 14) * density;
        if (onCompanion) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(rad);
            bg.setColor(hot ? (night ? 0xff2b161c : 0xfffff1f2)
                    : r.child ? (night ? 0xff161f33 : 0xfff8f5ee) : surface);
            bg.setStroke(Math.round((hot ? 2f : 1f) * density), hot ? tint : border);
            card.setBackground(bg);
        } else {
            android.graphics.drawable.StateListDrawable stBg = new android.graphics.drawable.StateListDrawable();
            GradientDrawable sel = new GradientDrawable();
            sel.setCornerRadius(rad);
            sel.setColor(night ? 0xff2b161c : 0xfffde8ea);
            sel.setStroke(Math.round(2f * density), SEA);
            GradientDrawable norm = new GradientDrawable();
            norm.setCornerRadius(rad);
            norm.setColor(r.child ? (night ? 0xff161f33 : 0xfff8f5ee) : surface);
            norm.setStroke(Math.round(1f * density), border);
            stBg.addState(new int[] {android.R.attr.state_selected}, sel);
            stBg.addState(new int[] {android.R.attr.state_pressed}, sel);
            stBg.addState(new int[0], norm);
            card.setBackground(stBg);
        }

        int iconSz = Math.round((r.child ? (onCompanion ? 22 : 26) : (onCompanion ? 30 : 36)) * density);
        View glyphView = new View(ctx) {
            @Override
            protected void onDraw(Canvas c) {
                float s = getWidth();
                if (r.glyph != null && r.glyph.startsWith("sys:")
                        && ConsoleIcons.get(r.glyph.substring(4)) != null) {
                    int col = systemColor(r.glyph.substring(4));
                    RectF box = new RectF(1f, 1f, s - 1f, s - 1f);
                    c.drawRoundRect(box, s * .28f, s * .28f,
                            fill(night ? mix(0xff1e273c, col, .24f) : mix(WHITE, col, .10f)));
                    stroke(c, box, s * .28f, 1.1f, mix(col, WHITE, .25f));
                    ConsoleIcons.draw(c, r.glyph.substring(4), s / 2f, s / 2f, s * .74f);
                } else {
                    c.drawRoundRect(0, 0, s, s, s * .32f, s * .32f, fill(r.tintColor));
                    icon(c, r.glyph == null ? "info" : r.glyph, s / 2f, s / 2f, s * .56f, WHITE);
                }
            }
        };
        card.addView(glyphView, iconSz, iconSz);
        LinearLayout copy = new LinearLayout(ctx);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(dp11, 0, dp8, 0);
        TextView title = new TextView(ctx);
        title.setTypeface(r.child ? bold : black);
        title.setText(r.label);
        title.setTextSize(r.child ? (onCompanion ? 12.5f : 13f) : (onCompanion ? 13.5f : 14f));
        title.setTextColor(ink);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setIncludeFontPadding(false);
        copy.addView(title, -1, -2);
        if (r.subtitle != null && !r.subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setTypeface(body);
            sub.setText(r.subtitle);
            sub.setTextSize(onCompanion ? 11f : 12f);
            sub.setTextColor(soft);
            sub.setMaxLines(onCompanion ? 2 : 3);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setIncludeFontPadding(false);
            sub.setPadding(0, dp2, 0, 0);
            copy.addView(sub, -1, -2);
        }
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        if (!r.child && r.status != null) {
            boolean exp = r.status.spec.system.equals(expandedSys);
            TextView chev = new TextView(ctx);
            chev.setTag("biosArrow");
            chev.setTypeface(black);
            chev.setText(exp ? "▴" : "▾");
            chev.setTextSize(18);
            chev.setTextColor(hot ? tint : soft);
            card.addView(chev, -2, -2);
        }
        Motion.noFocusHighlight(card);
        return card;
    }

    /** Duo top-screen ContextCard showcase for the BIOS section. */
    void drawTopCard(Canvas c, float w, float h, int rowIndex, Showcase.HitMap hits) {
        c.drawRect(0, 0, w, h, gradient(0, 0, w, h,
                night ? 0xff090c14 : 0xfff3f0e8, night ? 0xff101828 : 0xffe9e4d9));
        c.drawRect(0, 0, w, 46, gradient(0, 0, w, 46,
                night ? 0xff121828 : 0xfffaf8f3, night ? 0xff0d1220 : 0xfff2eee5));
        c.drawRect(0, 45, w, 46, fill(border));
        famicomStripe(c, 0, 0, w, 2.6f);
        Showcase.drawTopBar(c, m, w, TITLE, null, hits);

        Snapshot snap = snapshot != null ? snapshot : m.biosSnapshot;
        Status st = selectedStatus(rowIndex);
        if (st == null) {
            RectF card = new RectF(w * .08f, h * .19f, w * .92f, h * .87f);
            shadow(c, card, 22, 6, night ? 0x55000000 : 0x221c2434);
            c.drawRoundRect(card, 22, 22, fill(surface));
            stroke(c, card, 22, 1.3f, border);
            c.drawCircle(w / 2f, h * .34f, 28, fill(night ? 0xff1b2640 : 0xffe8effc));
            icon(c, "pad", w / 2f, h * .34f, 30, 0xff2563eb);
            String headline = snap != null
                    ? snap.readyRequired + " van " + snap.totalRequired + " vereiste consoles klaar"
                    : "BIOS-overzicht";
            text(c, headline, w / 2f, h * .50f, 23, card.width() - 40, ink, display, true);
            String pathInfo = snap != null && !snap.folderLabel.isEmpty()
                    ? "Map: " + snap.folderLabel : "Kies je ROMs- of BIOS-map om lokaal te scannen";
            text(c, pathInfo, w / 2f, h * .61f, 13.5f, card.width() - 48, soft, bold, true);
            lines(c, "DuoShop controleert puur lokaal welke BIOS-bestanden je emulators verwachten en levert zelf geen BIOS-bestanden mee.",
                    w / 2f, h * .75f, card.width() - 64, 46, 12.5f, 2, soft, body);
            return;
        }

        // Left: Console BIOS dossier; Right: Console artwork & local status badge
        int col = systemColor(st.spec.system);
        float leftX = w * .05f, colW = w * .52f, y = h * .19f;
        String sysChip = Systems.label(st.spec.system);
        if (sysChip.length() > 20)
            sysChip = shortCode(st.spec.system);
        float bw = Showcase.drawChip(c, sysChip, leftX, y, 24, col, 0, WHITE, black, false);
        String badge = st.ready() ? "✓ BIOS gevonden" : st.spec.required ? "Vereist · ontbreekt" : "Optioneel";
        int bBg = st.ready() ? (night ? 0xff132a22 : 0xffe6f7f0)
                : st.spec.required ? (night ? 0xff3a2c12 : 0xfffef3c7) : button;
        int bFg = st.ready() ? OK : st.spec.required ? (night ? 0xfffcd34d : 0xff92400e) : soft;
        if (leftX + bw + 8 + 135f <= leftX + colW) {
            Showcase.drawChip(c, badge, leftX + bw + 8, y, 24, bBg, 0, bFg, black, false);
            y += 28;
        } else {
            y += 28;
            Showcase.drawChip(c, badge, leftX, y, 22, bBg, 0, bFg, black, false);
            y += 24;
        }
        text(c, "Benodigde bestanden", leftX, y, 12, colW, soft, bold, false);
        y += 22;
        android.text.TextPaint tp = new android.text.TextPaint(1);
        tp.setTypeface(display);
        tp.setColor(ink);
        tp.setTextSize(17);
        String expText = st.spec.expectedSummary();
        android.text.StaticLayout sl = android.text.StaticLayout.Builder
                .obtain(expText, 0, expText.length(), tp, Math.max(1, (int) colW))
                .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
        c.save();
        c.translate(leftX, y - 10);
        sl.draw(c);
        c.restore();
        y += sl.getHeight() + 14;

        RectF infoBox = new RectF(leftX, y, leftX + colW, h * .89f);
        c.drawRoundRect(infoBox, 16, 16, fill(surface));
        stroke(c, infoBox, 16, 1.2f, border);
        float ix = infoBox.left + 14, iw = infoBox.width() - 28, iy = infoBox.top + 18;
        text(c, "Doelmap", ix, iy, 11.2f, 70, soft, bold, false);
        text(c, st.spec.folderHint, ix + 74, iy, 11.8f, iw - 74, ink, black, false);
        iy += 22;
        if (st.ready()) {
            text(c, "Gevonden", ix, iy, 11.2f, 70, soft, bold, false);
            text(c, st.found.get(0).name + (st.found.size() > 1 ? " (+" + (st.found.size() - 1) + ")" : ""),
                    ix + 74, iy, 11.8f, iw - 74, OK, black, false);
            iy += 24;
        }
        lines(c, st.spec.note, ix + iw / 2f, Math.min(infoBox.bottom - 24, iy + 18), iw,
                Math.max(28, infoBox.bottom - iy - 8), 11.5f, 3, soft, body);

        // Right emblem card
        RectF rightCard = new RectF(w * .61f, h * .19f, w * .95f, h * .89f);
        shadow(c, rightCard, 20, 5, night ? 0x55000000 : 0x241c2434);
        c.drawRoundRect(rightCard, 20, 20, fill(surface));
        stroke(c, rightCard, 20, 1.3f, st.ready() ? OK : border);
        float rcx = rightCard.centerX(), rcy = rightCard.centerY() - 18;
        if (!ConsoleIcons.draw(c, st.spec.system, rcx, rcy, Math.min(rightCard.width() * .58f, h * .34f)))
            cartridge(c, st.spec.system, rcx, rcy, Math.min(rightCard.width() * .48f, h * .30f));
        text(c, st.ready() ? "Klaar om te spelen ✓" : (st.spec.required ? "Plaats eigen BIOS-dump" : "Optionele BIOS"),
                rcx, rightCard.bottom - 30, 12.5f, rightCard.width() - 24,
                st.ready() ? OK : soft, black, true);
    }
}
