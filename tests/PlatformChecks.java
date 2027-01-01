package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Checks.*;
import static android.provider.DocumentsContract.*;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Unit, SAF and UI tests for platform visibility, ES-DE root scanning and source migration. */
final class PlatformChecks {
    final Checks t;
    PlatformChecks(Checks tests) {
        t = tests;
    }
    void unit(Context c) throws Exception {
        t.ok(Systems.entries.size() >= 118 && Systems.entries.containsKey("Switch2")
                        && Systems.entries.containsKey("PS5"),
                "Switch 2 and PS5 are separate metadata platforms");
        t.ok(!Systems.hasFolder("Switch2") && !Systems.hasFolder("PS5") && !Systems.hasFolder("Overig")
                        && Systems.hasFolder("DS") && Systems.hasFolder("3DS") && Systems.hasFolder("PS1"),
                "only consoles with known ES-DE folders are downloadable");
        t.ok(!BlueRoms.playable("Switch2") && !BlueRoms.playable("PS5") && BlueRoms.playable("DS")
                        && BlueRoms.playable("GBA") && BlueRoms.playable("PS1"),
                "Switch 2 and PS5 are not treated as Switch/PS4 downloads");
        t.ok("1234-5678:nds".equals(Systems.childId("1234-5678:", "nds"))
                        && "primary:ROMs/nds".equals(Systems.childId("primary:ROMs", "nds")),
                "SAF child document IDs handle both SD card roots and nested directories");

        // Empty folder
        Systems.Folders empty = new Systems.Folders().finish();
        t.ok(empty.known.isEmpty() && empty.conflicts.isEmpty(), "empty root finds no systems");

        // nds, gba, psx + unknown folder + deeper nested folder + file with folder name + duplicate casing
        Systems.Folders mixed = new Systems.Folders();
        mixed.accept("primary:ROMs", "primary:ROMs/nds", "nds", true);
        mixed.accept("primary:ROMs", "primary:ROMs/GBA", "GBA", true);
        mixed.accept("primary:ROMs", "primary:ROMs/psx", "psx", true);
        mixed.accept("primary:ROMs", "primary:ROMs/bios", "bios", true);
        mixed.accept("primary:ROMs", "primary:ROMs/sub/n64", "n64", true);
        mixed.accept("primary:ROMs", "primary:ROMs/snes", "snes", false);
        mixed.accept("primary:ROMs", "primary:ROMs/gc", "gc", true);
        mixed.accept("primary:ROMs", "primary:ROMs/GC", "GC", true);
        mixed.finish();
        t.ok(mixed.known.size() == 3
                        && "nds".equals(mixed.known.get("DS"))
                        && "GBA".equals(mixed.known.get("GBA"))
                        && "psx".equals(mixed.known.get("PS1")),
                "only direct matching directories are recognized with real casing");
        t.ok(!mixed.known.containsKey("N64") && !mixed.known.containsKey("SNES")
                        && !mixed.known.containsKey("GC") && !mixed.known.containsKey("GB"),
                "nested folders, files with folder names and unknown folders are excluded");
        t.ok(mixed.conflicts.contains("SNES") && mixed.conflicts.contains("GC")
                        && mixed.conflicts.contains("N64"),
                "files, duplicate case variants and unexpected paths raise conflicts");

        // SD card root ID without trailing slash
        Systems.Folders sd = new Systems.Folders();
        sd.accept("1234-5678:", "1234-5678:nds", "nds", true);
        sd.accept("1234-5678:", "1234-5678:gba", "gba", true);
        sd.finish();
        t.ok(sd.known.size() == 2 && sd.conflicts.isEmpty(),
                "SD card root IDs recognize direct ES-DE folders without false conflicts");

        // Visibility rules
        SharedPreferences p = c.getSharedPreferences("platform-unit-fixture", 0);
        p.edit().clear().commit();
        try {
            String fakeRoot = "content://com.android.externalstorage.documents/tree/primary%3AROMs";
            t.ok(Systems.visible(p, null, "DS") && !Systems.visible(p, null, "Switch2")
                            && !Systems.visible(p, null, "PS5") && !Systems.visible(p, null, "Overig"),
                    "without a root folder, known ES-DE platforms are visible by default");
            p.edit().putBoolean("hide.GBA", true).commit();
            t.ok(!Systems.visible(p, null, "GBA") && Systems.visible(p, null, "DS"),
                    "manual hide removes GBA without a root folder");
            p.edit().clear().putString("map.Hoofdmap", fakeRoot).commit();
            t.ok(!Systems.follows(p) && Systems.visible(p, null, "DS") && Systems.visible(p, null, "3DS")
                            && Systems.path(p, "DS").endsWith(" › nds") && Systems.path(p, "3DS").endsWith(" › n3ds")
                            && Systems.path(p, "Switch").endsWith(" › switch"),
                    "new root keeps download targets visible before the first download and previews ES-DE names");
            p.edit().putBoolean("followRoot", true).commit();
            t.ok(Systems.follows(p) && !Systems.visible(p, null, "DS"),
                    "missing scan result fails closed when following root");
            Systems.RootState errorState = new Systems.RootState(fakeRoot, false, false, "SD-kaart mist", null);
            t.ok(!Systems.visible(p, errorState, "DS"), "failed scan never opens the full catalogue");
            Systems.RootState staleState = new Systems.RootState(fakeRoot + "Old", false, true, "", mixed);
            t.ok(!Systems.visible(p, staleState, "DS"), "stale scan from previous root is ignored");
            Systems.RootState valid = new Systems.RootState(fakeRoot, false, true, "", mixed);
            t.ok(Systems.visibleList(p, valid).equals(Arrays.asList("GBA", "DS", "PS1")),
                    "only detected nds, gba and psx are visible");
            p.edit().putBoolean("hide.GBA", true).commit();
            t.ok(Systems.visibleList(p, valid).equals(Arrays.asList("DS", "PS1")),
                    "hiding GBA leaves DS and PS1 only");
            p.edit().putBoolean("followRoot", false).commit();
            t.ok(Systems.visible(p, valid, "N64") && !Systems.visible(p, valid, "GBA"),
                    "turning off followRoot switches back to manual choices");
            t.ok(!Systems.visible(p, valid, "Switch2") && !Systems.visible(p, valid, "PS5"),
                    "Switch 2 and PS5 stay non-downloadable even with followRoot off");
        } finally {
            p.edit().clear().commit();
        }

        // Source migration & legacy cache cleanup
        migration(c);

        // Typography, Nintendo eShop console colors & badge mapping
        Scene.fonts(c);
        t.ok(Scene.body != null && Scene.bold != null && Scene.black != null
                        && Scene.display != null && Scene.pixel != null,
                "pixel typefaces initialize cleanly");
        t.ok(Scene.systemColor("GBA") != Scene.systemColor("PS2")
                        && Scene.systemColor("DS") == Scene.systemColor("DS"),
                "console signature colors are distinct and deterministic");
        t.ok("sys:PS2".equals(Sheets.symbol("PlayStation 2"))
                        && "sys:DS".equals(Sheets.symbol("Nintendo DS   ·   Aan"))
                        && "badge:BR".equals(Sheets.symbol("BlueRoms"))
                        && "download".equals(Sheets.symbol("Verder via TorBox")),
                "platform rows use pixel console badges while actions keep action icons");
    }
    void migration(Context c) throws Exception {
        String raw = "["
                + "{type:'universal',name:'Universal-DB'},"
                + "{type:'mojon',name:'Mojon Twins'},"
                + "{type:'catalog',name:'Eigen JSON',url:'https://custom.example/games.json'},"
                + "{type:'corrupt',bad:true},"
                + "{type:'torznab',name:'Torznab · zoek.example',url:'https://zoek.example/api'},"
                + "{type:'newznab',name:'Newznab · news.example',url:'https://news.example/api'}"
                + "]";
        List<JSONObject> legacy = new ArrayList<>();
        List<Source> loaded = Catalog.loadSources(raw, legacy);
        t.ok(loaded.size() == 2 && loaded.get(0).type.equals("torznab")
                        && loaded.get(1).type.equals("newznab"),
                "per-element migration drops retired presets without losing later valid indexers");
        t.ok(legacy.size() == 2 && "Eigen JSON".equals(legacy.get(0).optString("name"))
                        && "corrupt".equals(legacy.get(1).optString("type")),
                "retired custom and unreadable entries are archived separately");
        List<JSONObject> legacy2 = new ArrayList<>();
        JSONArray resave = new JSONArray();
        for (Source s : loaded) resave.put(s.data);
        List<Source> second = Catalog.loadSources(resave.toString(), legacy2);
        t.ok(second.size() == 2 && legacy2.isEmpty(), "migration is idempotent on repeat run");

        // Legacy disk cache cleanup preserves starred title+system only
        File folder = new File(c.getCacheDir(), "legacy-" + UUID.randomUUID());
        if (!folder.mkdir())
            throw new AssertionError("legacy cache sandbox");
        Context isolated = new ContextWrapper(c) {
            @Override
            public File getNoBackupFilesDir() {
                return folder;
            }
        };
        SharedPreferences prefs = c.getSharedPreferences("legacy-star-fixture", 0);
        prefs.edit().clear().commit();
        try {
            Game starred = new Game("Old Favorite", "GB", "Mojon Twins");
            JSONObject oldJson = new JSONObject()
                    .put("v", 1)
                    .put("time", System.currentTimeMillis())
                    .put("games", new JSONArray().put(new JSONArray()
                            .put(starred.title).put(starred.system).put("Author").put("1.0")
                            .put("MIT").put("old.gb").put("Desc").put("")));
            File oldFile = new File(folder, "mojon.catalogue-v1");
            try (FileOutputStream out = new FileOutputStream(oldFile)) {
                out.write(Net.utf(oldJson.toString()));
            }
            File blueFile = new File(folder, "blueroms.catalogue-v1");
            try (FileOutputStream out = new FileOutputStream(blueFile)) {
                out.write(Net.utf(oldJson.toString()));
            }
            File hexFile = new File(folder, "hexrom.catalogue-v1");
            try (FileOutputStream out = new FileOutputStream(hexFile)) {
                out.write(Net.utf(oldJson.toString()));
            }
            File crFile = new File(folder, "consoleroms.catalogue-v1");
            try (FileOutputStream out = new FileOutputStream(crFile)) {
                out.write(Net.utf(oldJson.toString()));
            }
            Offline.cleanupLegacy(isolated, prefs, Collections.singleton(starred.key()));
            t.ok(!oldFile.exists() && blueFile.exists() && hexFile.exists() && crFile.exists(),
                    "legacy catalogue cache removed while all built-in ROM source caches stay");
            String savedStar = prefs.getString("star." + starred.key(), "");
            JSONObject obj = new JSONObject(savedStar);
            t.ok(obj.length() == 2 && starred.title.equals(obj.getString("title"))
                            && starred.system.equals(obj.getString("system")),
                    "starred item from retired source keeps only title and system");
        } finally {
            prefs.edit().clear().commit();
            File[] left = folder.listFiles();
            if (left != null)
                for (File f : left) f.delete();
            folder.delete();
        }
    }
    void saf(Context c, Uri tree) throws Exception {
        if (!"primary:Documents/DuoDeckTest".equals(getTreeDocumentId(tree)))
            throw new AssertionError("isolated test tree required");
        ContentResolver cr = c.getContentResolver();
        SharedPreferences prefs = c.getSharedPreferences("platform-saf-fixture", 0);
        prefs.edit().clear().commit();
        List<Uri> created = new ArrayList<>();
        try {
            Systems.Folders before = Systems.scan(cr, tree);
            if (!before.known.isEmpty() || !before.conflicts.isEmpty())
                throw new AssertionError("an empty isolated system root is required");
            prefs.edit().putString("map.Hoofdmap", tree.toString())
                    .putString("map.GB", tree.toString())
                    .commit();

            OwnedRoms.scanAll(c, prefs);
            t.ok(Systems.scan(cr, tree).known.isEmpty() && !Systems.follows(prefs),
                    "choosing or scanning a root does not populate it");
            Uri nds = Systems.destination(c, prefs, "DS");
            created.add(nds);
            t.ok(getDocumentId(nds).endsWith("/nds") && Systems.scan(cr, tree).known.size() == 1
                            && nds.equals(Systems.destination(c, prefs, "DS")),
                    "first DS download creates only nds and the next one reuses it");
            prefs.edit().putBoolean("hide.Switch", true).commit();
            t.rejected("hidden console cannot create a subfolder", () -> Systems.destination(c, prefs, "Switch"));
            t.ok(!Systems.scan(cr, tree).known.containsKey("Switch"), "no directory for disabled system");
            // Two queued downloads for a console missing from a partially populated root.
            ExecutorService jobs = Executors.newFixedThreadPool(2);
            try {
                CountDownLatch start = new CountDownLatch(1);
                Callable<Uri> next = () -> {
                    start.await(5, TimeUnit.SECONDS);
                    return Systems.destination(c, prefs, "3DS");
                };
                Future<Uri> a = jobs.submit(next), b = jobs.submit(next);
                start.countDown();
                Uri ctr = a.get(10, TimeUnit.SECONDS);
                created.add(ctr);
                Systems.Folders result;
                t.ok(ctr.equals(b.get(10, TimeUnit.SECONDS)) && getDocumentId(ctr).endsWith("/n3ds")
                                && (result = Systems.scan(cr, tree)).known.size() == 2
                                && result.direct.keySet().stream().filter(n -> n.startsWith("n3ds")).count() == 1,
                        "parallel downloads create a single n3ds, never n3ds (1)");
            } finally {
                jobs.shutdownNow();
            }
            Uri genesis = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, "Genesis");
            created.add(genesis);
            OwnedRoms.scanAll(c, prefs);
            t.ok(Systems.path(prefs, "MD").endsWith(" › Genesis") && genesis.equals(Systems.destination(c, prefs, "MD"))
                            && !Systems.scan(cr, tree).direct.containsKey("megadrive"),
                    "preview and download use existing mixed-case ES-DE alias without creating another folder");
            t.ok(Systems.destination(c, prefs, "GB").equals(tree) && !Systems.scan(cr, tree).known.containsKey("GB"),
                    "a custom destination has priority and does not create an unused gb directory");
            // Create existing mixed-case GBA, psx and a file named snes.
            Uri gba = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, "GBA");
            Uri psx = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, "psx");
            Uri snesFile = createDocument(cr, Files.directory(tree), "application/octet-stream", "snes");
            created.addAll(Arrays.asList(gba, psx, snesFile));
            t.rejected("auto mode never renames a directory around a blocking file",
                    () -> Systems.destination(c, prefs, "SNES"));
            t.ok(Systems.destination(c, prefs, "GBA").equals(gba)
                            && Systems.scan(cr, tree).direct.keySet().stream().filter(n -> n.startsWith("gba")).count() == 1,
                    "automatic mode preserves original casing and reuses GBA");
            prefs.edit().putBoolean("followRoot", true).commit();

            Systems.Folders scan = Systems.scan(cr, tree);
            t.ok("nds".equals(scan.known.get("DS")) && "GBA".equals(scan.known.get("GBA"))
                            && "psx".equals(scan.known.get("PS1")) && !scan.known.containsKey("SNES")
                            && scan.conflicts.contains("SNES") && !scan.known.containsKey("GB"),
                    "real SAF scan matches nds/GBA/psx and flags file named snes");
            t.rejected("missing folder blocks an old custom override when followRoot is on",
                    () -> Systems.destination(c, prefs, "GB"));
            t.rejected("file with folder name blocks saving", () -> Systems.destination(c, prefs, "SNES"));
            t.rejected("Switch 2 blocked from saving", () -> Systems.destination(c, prefs, "Switch2"));
            t.ok(Systems.destination(c, prefs, "GBA").equals(gba)
                            && Systems.path(prefs, "GBA").endsWith(" › GBA"),
                    "real directory casing preserved in path and destination");
            prefs.edit().putBoolean("hide.GBA", true).commit();
            t.rejected("hidden platform blocked at destination check", () -> Systems.destination(c, prefs, "GBA"));
            prefs.edit().putBoolean("followRoot", false).commit();
            t.ok(Systems.destination(c, prefs, "GB").equals(tree),
                    "override works once followRoot is explicitly turned off");
            prefs.edit().putBoolean("followRoot", true).putBoolean("hide.GBA", false).commit();
            // Write synthetic file inside nds, scan & safely delete via OwnedRoms (Bibliotheek engine)
            Box.Item sample = new Box.Item(new JSONObject().put("id", 0).put("name", "probe.nds").put("size", 4));
            Uri written = Files.save(cr, Systems.destination(c, prefs, "DS"), sample, Checks.bytes("TEST"), n -> {});
            try (InputStream in = cr.openInputStream(written)) {
                t.ok(Arrays.equals(Net.read(in, 8), Net.utf("TEST")), "synthetic ROM saved inside nds and read back");
            }
            List<OwnedRoms.Entry> libEntries = OwnedRoms.scanAll(c, prefs);
            OwnedRoms.Entry foundProbe = null;
            for (OwnedRoms.Entry oe : libEntries)
                if ("DS".equals(oe.system) && "probe.nds".equals(oe.name))
                    foundProbe = oe;
            t.ok(foundProbe != null && foundProbe.canDelete() && "probe".equals(foundProbe.displayTitle()),
                    "OwnedRoms.scanAll discovers SAF ROM with deletable docUri for Bibliotheek");
            // a row from the list of last time may be older than the folder
            OwnedRoms.Entry probe = foundProbe, elders = new OwnedRoms.Entry("DS", "probe.zip", "nds", 4, tree, nds,
                    foundProbe.consoleFolderId + "/probe.zip", foundProbe.consoleFolderId, false, 0L);
            t.ok(OwnedRoms.nogZo(c, prefs, probe, null) && OwnedRoms.nogZo(c, prefs, probe, probe)
                            && !OwnedRoms.nogZo(c, prefs, probe, elders) && !OwnedRoms.nogZo(c, prefs, elders, null),
                    "a duplicate only goes when the copy that stays is really there");
            Uri spelMap = createDocument(cr, psx, Document.MIME_TYPE_DIR, "Proef (USA)");
            for (String deel : new String[] {"Proef (USA).cue", "Proef (USA).bin"})
                vul(cr, spelMap, deel);
            OwnedRoms.Entry heleMap = ps1(c, prefs, "Proef (USA)");
            t.ok(heleMap != null && heleMap.isFolder && OwnedRoms.nogZo(c, prefs, heleMap, null), "a folder with one game goes as a whole");
            Uri later = vul(cr, spelMap, "Later erbij (Europe).chd");
            t.ok(!OwnedRoms.nogZo(c, prefs, heleMap, null), "but not when another game was put in it since");
            deleteDocument(cr, later);
            vul(cr, spelMap, "opgeslagen spel.srm");
            t.ok(!OwnedRoms.nogZo(c, prefs, heleMap, null), "and not when a file of your own was put in it");
            // Safety check: OwnedRoms.deleteEntry MUST refuse deleting the console folder itself!
            OwnedRoms.Entry unsafeFolder = new OwnedRoms.Entry("DS", "nds", "nds", 0,
                    tree, nds, foundProbe.consoleFolderId, foundProbe.consoleFolderId, true, 0L);
            t.rejected("OwnedRoms refuses deleting a console directory", () -> OwnedRoms.deleteEntry(c, unsafeFolder));
            OwnedRoms.deleteEntry(c, foundProbe);
            boolean stillThere = false;
            for (OwnedRoms.Entry oe : OwnedRoms.scanAll(c, prefs))
                if ("DS".equals(oe.system) && "probe.nds".equals(oe.name))
                    stillThere = true;
            t.ok(!stillThere, "OwnedRoms.deleteEntry removes ROM cleanly from storage (and Cocoon/ES-DE folders)");
            // Lost permission / invalid URI
            prefs.edit().putString("map.Hoofdmap",
                    "content://com.android.externalstorage.documents/tree/FFFF-FFFF%3AROMs").commit();
            t.rejected("missing SD card / revoked tree fails closed", () -> Systems.destination(c, prefs, "DS"));
            prefs.edit().remove("followRoot").commit();
            t.rejected("automatic creation does not bypass lost root permission", () -> Systems.destination(c, prefs, "DS"));
        } finally {
            for (int i = created.size() - 1; i >= 0; i--) {
                try {
                    deleteDocument(cr, created.get(i));
                } catch (Exception ignored) {
                }
            }
            prefs.edit().clear().commit();
        }
    }
    private static Uri vul(ContentResolver cr, Uri map, String naam) throws Exception {
        Uri f = createDocument(cr, map, "application/octet-stream", naam);
        try (OutputStream os = cr.openOutputStream(f, "w")) {
            os.write(Net.utf("DATA-" + naam));
        }
        return f;
    }
    private static OwnedRoms.Entry ps1(Context c, SharedPreferences prefs, String naam) {
        for (OwnedRoms.Entry e : OwnedRoms.scanAll(c, prefs))
            if ("PS1".equals(e.system) && naam.equals(e.name))
                return e;
        return null;
    }
    void ui(Main m) throws Exception {
        String oldRoot = m.prefs.getString("map.Hoofdmap", null);
        boolean hadFollow = m.prefs.contains("followRoot"), oldFollow = m.prefs.getBoolean("followRoot", true);
        boolean hadHide = m.prefs.contains("hide.GBA"), oldHide = m.prefs.getBoolean("hide.GBA", false);
        Systems.RootState oldState = m.rootState;
        String oldFilter = m.filter, oldQuery = m.query;
        List<Source> oldSources = new ArrayList<>(m.sources);
        Map<String, List<Game>> oldFeeds = new LinkedHashMap<>(m.feeds);
        Net oldNet = m.net;
        try {
            Systems.Folders folders = new Systems.Folders();
            folders.accept("primary:ROMs", "primary:ROMs/nds", "nds", true);
            folders.accept("primary:ROMs", "primary:ROMs/GBA", "GBA", true);
            folders.accept("primary:ROMs", "primary:ROMs/psx", "psx", true);
            folders.finish();
            String rootUri = "content://com.android.externalstorage.documents/tree/primary%3AROMs";
            t.runOnMainSync(() -> {
                m.prefs.edit().putString("map.Hoofdmap", rootUri)
                        .putBoolean("followRoot", true).remove("hide.GBA").commit();
                m.rootState = new Systems.RootState(rootUri, false, true, "", folders);
                m.sources.clear();
                m.feeds.clear();
                Game ds = new Game("DS Game", "DS", "BlueRoms");
                Game gba = new Game("GBA Game", "GBA", "BlueRoms");
                Game n64 = new Game("N64 Game", "N64", "BlueRoms");
                m.feeds.put("test", Arrays.asList(ds, gba, n64));
                m.filter = "Alles";
                m.query = "";
                m.render();
            });
            t.ok(m.rows.size() == 2 && m.visiblePlatforms().equals(Arrays.asList("GBA", "DS", "PS1")),
                    "shop filters out consoles missing from the root folder");
            t.runOnMainSync(() -> {
                m.prefs.edit().putBoolean("hide.GBA", true).commit();
                m.onPlatformsChanged();
            });
            t.ok(m.rows.size() == 1 && "DS".equals(m.rows.get(0).first().system)
                            && m.visiblePlatforms().equals(Arrays.asList("DS", "PS1")),
                    "disabling GBA removes it immediately from the shop");
            t.runOnMainSync(() -> {
                m.changeFilter("GBA");
                m.platforms.visibleMenu("");
            });
            t.awaitUi(() -> "Zichtbare platformen".equals(m.currentTitle) && m.current.getListView().getCount() >= 4,
                    "visible platforms menu");
            t.ok("Alles".equals(m.filter) && m.current.getListView().getItemAtPosition(0).toString().startsWith(m.prefs.getBoolean("followRoot", false) ? "Hoofdmap opnieuw scannen" : "Zoek platform"),
                    "hidden system cannot be selected as active filter and visible platforms starts at the filter or root scan");
            t.runOnMainSync(() -> {
                m.current.dismiss();
                m.platforms.details("GBA");
            });
            t.awaitUi(() -> "Game Boy Advance".equals(m.currentTitle), "hidden platform details");
            t.ok(!m.current.getListView().getAdapter().isEnabled(0),
                    "disabled platform blocks browsing its catalogue until re-enabled");
            t.runOnMainSync(() -> m.current.dismiss());
        } finally {
            t.runOnMainSync(() -> {
                if (m.current != null)
                    m.current.dismiss();
                SharedPreferences.Editor ed = m.prefs.edit();
                if (oldRoot != null)
                    ed.putString("map.Hoofdmap", oldRoot);
                else
                    ed.remove("map.Hoofdmap");
                if (hadFollow)
                    ed.putBoolean("followRoot", oldFollow);
                else
                    ed.remove("followRoot");
                if (hadHide)
                    ed.putBoolean("hide.GBA", oldHide);
                else
                    ed.remove("hide.GBA");
                ed.commit();
                m.rootState = oldState;
                m.sources.clear();
                m.sources.addAll(oldSources);
                m.feeds.clear();
                m.feeds.putAll(oldFeeds);
                m.filter = oldFilter;
                m.query = oldQuery;
                m.net = oldNet;
                m.render();
            });
            t.waitForIdleSync();
        }
    }
}
