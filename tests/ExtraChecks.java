package nl.duodeck;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Addons.*;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

/** Exercise the production queue and SAF layout with tiny inert test bytes, never game content. */
final class ExtraChecks {
    final Checks t;
    static final String SYSTEM = "Switch", GAME = "Nova · Arcade", ROOT = "primary:Documents/DuoDeckTest";
    ExtraChecks(Checks checks) { t = checks; }

    private static DownloadQueue.Entry entry(String code, String title, String kind) throws Exception {
        Catalog.Game game = new Catalog.Game(title, code, "Test");
        String label = UPDATE.equals(kind) ? "Update v2.4" : "DLC · Deel 1";
        String file = (UPDATE.equals(kind) ? "Update v2.4" : "DLC Pack 1") + ("3DS".equals(code) ? ".cia" : ".nsp");
        Offer item = new Offer(kind, label, file, "Test", "blueroms", "demo", "/dl/voorbeeld", "", 4, false);
        return DownloadQueue.Entry.fromJson(DownloadQueue.Entry.forAddon(game, item, DownloadMethod.TORBOX).toJson());
    }

    void unit(Context c) throws Exception {
        SharedPreferences sp = c.getSharedPreferences("extra-test", 0);
        Uri tree = buildTreeDocumentUri("com.android.externalstorage.documents", ROOT);
        sp.edit().clear().putString("map." + Systems.ROOT, tree.toString()).commit();
        try {
            t.ok("Updates en DLC's".equals(ROOT_ADDONS_DIR) && "DLC's".equals(DIR_DLC)
                            && "Updates".equals(DIR_UPDATES) && OwnedRoms.isNonGameDir(ROOT_ADDONS_DIR)
                            && OwnedRoms.isNonGameDir(DIR_DLC), "the new directories are not game directories");
            t.ok("folder".equals(Sheets.symbol("Zelf een map kiezen")) && "folder".equals(Sheets.symbol("Per spel in de hoofdmap")),
                    "both destinations have a folder icon");
            DownloadQueue.Entry first = entry(SYSTEM, GAME, UPDATE), next = entry(SYSTEM, GAME, DLC);
            t.ok(GAME.equals(gameTitle(first)) && GAME.equals(gameTitle(next)),
                    "queue round-trip separates the game name from both labels even with a middle dot");
            String prefix = "Updates en DLC's › switch › " + GAME + " › ";
            t.ok((prefix + "Updates").equals(displayPath(sp, first)) && (prefix + "DLC's").equals(displayPath(sp, next)),
                    "queue and notification preview show their actual per-game folders");
            String dirty = gameFolder("../..\u202e/ A:\\B | \"D\" * ? <> .");
            t.ok(!dirty.isEmpty() && !dirty.startsWith(".") && !dirty.endsWith(".") && !dirty.contains("\u202e")
                            && !dirty.matches(".*[/:*?\"<>|\\\\].*") && gameFolder("...").isEmpty()
                            && !"con".equalsIgnoreCase(gameFolder("con")), "unsafe punctuation cannot escape or hide a game folder");
            t.ok("Étoile d'été".equals(gameFolder(" E\u0301toile    d'été ")) && "月の旅".equals(gameFolder("月の旅")),
                    "accents, non-Latin titles and apostrophes survive");
            StringBuilder name = new StringBuilder();
            for (int i = 0; i < 140; i++) name.append("星");
            String longName = gameFolder(name + " A");
            t.ok(longName.getBytes("UTF-8").length <= 160 && !longName.equals(gameFolder(name + " B"))
                            && longName.equals(gameFolder(name + " A")), "long titles are bounded and stable without merging common prefixes");
            for (String code : new String[] {"Switch", "3DS", "WiiU", "PS3", "Vita", "PSP", "Xbox360", "PS4"}) {
                sp.edit().putString("addonLayout." + code, "inside").commit();
                String folder = "Updates en DLC's › " + Systems.folder(code) + " › ";
                t.ok(supported(code) && displayPath(sp, code).startsWith(folder)
                                && displayPath(sp, entry(code, GAME, DLC)).equals(folder + GAME + " › DLC's"),
                        "old inside preference now defaults to per-game for " + code);
            }
            String document = ROOT + "/Updates en DLC's/switch/" + GAME + "/Updates";
            LocalFile f = new LocalFile(SYSTEM, UPDATE, "Update v2.4.nsp", Systems.location(document),
                    4, 1, tree, null, document + "/Update v2.4.nsp", document);
            ScanResult scan = new ScanResult(Collections.singletonList(f));
            t.ok(scan.forGame(SYSTEM, GAME, "").size() == 1 && scan.forGame(SYSTEM, "Update", "").isEmpty()
                    && scan.forGame("3DS", GAME, "").isEmpty(), "generic update name keys off the system and game folder");
            Uri custom = buildTreeDocumentUri(tree.getAuthority(), "primary:Documents/ExtraTest");
            saveCustomFolder(c, sp, SYSTEM, custom);
            t.ok(custom(sp, SYSTEM) && displayPath(sp, first).endsWith("ExtraTest") && !ready(c, sp, SYSTEM, true, true),
                    "lost personal folder stays selected until explicitly changed");
            t.rejected("no silent fallback if a personal folder loses permission", () -> destination(c, sp, next));
            useGameFolders(sp, SYSTEM);
            t.ok(!custom(sp, SYSTEM) && displayPath(sp, first).startsWith(prefix), "return from personal to per-game");
            sp.edit().remove("map." + Systems.ROOT).commit();
            t.rejected("unlinked root cannot fall back to a console folder", () -> destination(c, sp, first));
        } finally {
            sp.edit().clear().commit();
        }
    }

    private static Set<String> names(ContentResolver cr, Uri tree) throws Exception {
        Set<String> found = new HashSet<>();
        try (Cursor list = cr.query(buildChildDocumentsUriUsingTree(tree, Files.parentId(tree)),
                new String[]{Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (list == null)
                throw new IOException("onleesbare testmap");
            while (list.moveToNext())
                found.add(list.getString(0));
        }
        return found;
    }

    private static Uri write(ContentResolver cr, Uri tree, String file) throws Exception {
        Box.Item item = new Box.Item(new JSONObject().put("name", file).put("size", 4).put("id", 1));
        Uri saved = Files.save(cr, tree, item, Checks.bytes("TEST"), p -> {});
        try (InputStream in = cr.openInputStream(saved)) {
            if (!Arrays.equals(Net.read(in, 8), Net.utf("TEST")))
                throw new AssertionError("SAF readback");
        }
        return saved;
    }

    void saf(Context c, Uri tree) throws Exception {
        if (!ROOT.equals(getTreeDocumentId(tree)) || !android.os.Build.FINGERPRINT.contains("generic")
                && !android.os.Build.MODEL.contains("SDK"))
            throw new AssertionError("isolated SDK emulator tree only");
        ContentResolver cr = c.getContentResolver();
        SharedPreferences sp = c.getSharedPreferences("extra-test", 0);
        Uri root = Files.directory(tree);
        Set<String> old = names(cr, tree);
        for (String folder : new String[]{ROOT_ADDONS_DIR, LEGACY_ROOT, "switch"})
            if (old.contains(folder))
                throw new AssertionError("Test requires a clean folder");
        sp.edit().clear().putString("map." + Systems.ROOT, tree.toString()).commit();
        Uri gameTree = buildDocumentUriUsingTree(tree, ROOT + "/" + ROOT_ADDONS_DIR);
        try {
            DownloadQueue.Entry q = entry(SYSTEM, GAME, UPDATE), companion = entry(SYSTEM, GAME, DLC);
            sp.edit().putString("addonLayout.Switch", "inside").commit();
            t.ok(rootReady(c, sp) && ready(c, sp, SYSTEM, true, true) && names(cr, tree).equals(old),
                    "preflight does not create unused folders");
            String prefix = ROOT + "/Updates en DLC's/switch/" + GAME;
            Uri first = destination(c, sp, q);
            t.ok((prefix + "/Updates").equals(getDocumentId(first))
                            && names(cr, buildDocumentUriUsingTree(tree, prefix)).equals(new HashSet<>(Arrays.asList("Updates", "DLC's")))
                            && names(cr, gameTree).equals(Collections.singleton("switch")),
                    "first queue item creates only its system, title and both kind directories");
            Uri second = destination(c, sp, companion);
            t.ok((prefix + "/DLC's").equals(getDocumentId(second)) && destination(c, sp, q).equals(first),
                    "second job and retry reuse their existing paths");
            Uri one = write(cr, first, q.addonFile);
            write(cr, second, companion.addonFile);
            t.ok(names(cr, first).equals(Collections.singleton(q.addonFile))
                    && names(cr, second).equals(Collections.singleton(companion.addonFile)),
                    "SAF bytes read back independently, no marker files and no leftovers");
            Uri other = destination(c, sp, entry(SYSTEM, "Nova 2", UPDATE));
            write(cr, other, q.addonFile);
            DownloadQueue.Entry portable = entry("3DS", GAME, DLC);
            Uri handheld = destination(c, sp, portable);
            write(cr, handheld, portable.addonFile);
            t.ok(!other.equals(first) && getDocumentId(handheld).equals(ROOT + "/Updates en DLC's/n3ds/" + GAME + "/DLC's")
                            && names(cr, tree).size() == old.size() + 1,
                    "same filename on a different game and same title on another system are isolated");
            Uri legacy = createDocument(cr, root, Document.MIME_TYPE_DIR, LEGACY_ROOT);
            Uri oldSwitch = createDocument(cr, legacy, Document.MIME_TYPE_DIR, "switch");
            Uri oldUpdates = createDocument(cr, oldSwitch, Document.MIME_TYPE_DIR, "Updates");
            write(cr, oldUpdates, "Old Game (Update).nsp");
            Uri console = createDocument(cr, root, Document.MIME_TYPE_DIR, "switch");
            Uri inside = createDocument(cr, console, Document.MIME_TYPE_DIR, "DLC");
            write(cr, inside, "Old Game (DLC).nsp");
            write(cr, console, GAME + ".nsp");
            write(cr, second, "Base [0100152000022000].nsp");
            ScanResult scan = scanAll(c, sp);
            List<LocalFile> local = scan.forGame(SYSTEM, GAME, "");
            t.ok(local.size() == 2 && scan.forGame(SYSTEM, "Nova 2", "").size() == 1
                            && scan.forGame("3DS", GAME, "").size() == 1 && scan.forGame(SYSTEM, "Old Game", "").size() == 2
                            && scan.all.size() == 6, "scan groups by game across new paths, old _addons and former inside layout");
            t.ok(names(cr, console).size() == 2 && scan.forGame(SYSTEM, GAME, "").get(0).docUri.equals(one)
                            && destination(c, sp, q).equals(first) && names(cr, oldUpdates).size() == 1,
                    "base file stays put and old folders are never reused for new jobs");
            t.ok(OwnedRoms.scanAll(c, sp).size() == 1, "library treats only the base game as playable");
            Uri folder = buildDocumentUriUsingTree(tree, ROOT + "/Updates en DLC's/switch");
            write(cr, folder, "collision.nsp");
            t.rejected("a file with the same name must not create collision (1)",
                    () -> destination(c, sp, entry(SYSTEM, "collision.nsp", UPDATE)));
            t.ok(deleteLocalFile(c, local.get(0)) && names(cr, first).isEmpty()
                    && names(cr, second).size() == 2 && names(cr, console).contains(GAME + ".nsp"),
                    "removing one update leaves the game and DLC intact");
            if ("yes".equals(t.opts.getString("extraCustom"))) {
                Uri custom = buildTreeDocumentUri(tree.getAuthority(), "primary:Documents/ExtraMapDuoShop");
                if (!names(cr, custom).isEmpty())
                    throw new AssertionError("requires empty custom test folder");
                saveCustomFolder(c, sp, SYSTEM, custom);
                t.ok(destination(c, sp, q).equals(custom) && destination(c, sp, companion).equals(custom),
                        "personal choice receives both kinds directly");
                Uri testCustom = write(cr, destination(c, sp, q), "Nova (Update).nsp");
                try {
                    t.ok(scanAll(c, sp).forGame(SYSTEM, "Nova", "").size() == 1
                                    && destination(c, sp, portable).equals(handheld),
                            "personal choice applies to exactly one console");
                } finally {
                    deleteDocument(cr, testCustom);
                }
                useGameFolders(sp, SYSTEM);
                t.ok(destination(c, sp, companion).equals(second), "return from personal to grouped folder reuses existing files");
            }
        } finally {
            for (String created : new String[]{LEGACY_ROOT, "switch", ROOT_ADDONS_DIR})
                if (names(cr, tree).contains(created))
                    deleteDocument(cr, buildDocumentUriUsingTree(tree, ROOT + "/" + created));
            sp.edit().clear().commit();
        }
    }
}
