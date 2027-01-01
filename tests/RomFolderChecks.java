package nl.duodeck;

import android.content.*;
import android.net.Uri;
import android.os.SystemClock;
import java.io.InputStream;
import java.util.*;
import org.json.JSONObject;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Systems.*;

/** Run only on an isolated emulator. Every create/delete is scoped to one
 * unique throw-away child of the explicitly selected DuoDeckTest tree. */
final class RomFolderChecks {
    final Checks t;
    final VariantChecks v;
    final Uri base = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FDuoDeckTest");

    RomFolderChecks(VariantChecks v) { this.v = v; t = v.t; }

    /** Separate process after a real DocumentsUI selection and a force-stop. */
    static void retainedRoot(Checks t, Context c) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        if (!Checks.emulator() || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId"))
            throw new AssertionError("isolated emulator only");
        Uri root = Uri.parse(p.getString(RomRoot.ROOT_KEY, ""));
        String id = "primary:Documents/ROMs";
        if ("direct".equals(t.opts.getString("folderReopen"))) {
            ContentResolver cr = c.getContentResolver();
            t.ok(id.equals(Files.parentId(root)) && getTreeDocumentId(root).equals(id) && hasGrant(cr, root),
                    "directly selected ROMs replaces the parent permission");
            t.ok(!hasGrant(cr, buildTreeDocumentUri(root.getAuthority(), "primary:Documents")),
                    "superseded parent permission released");
            Folders f = scan(cr, root, p);
            t.ok(f.direct.size() == 106 && f.known.size() == 104 && f.conflicts.isEmpty() && f.unassigned.isEmpty(),
                    "two manual destinations and one skipped folder survive process restart");
            t.ok("GBA Specials".equals(f.known.get("GBA")) && "Nintendo DS".equals(f.known.get("DS"))
                    && FolderMatch.read(p, root).skip.contains("Pocket Classics"), "explicit answers persisted");
            t.ok(getDocumentId(destination(c, p, "DS")).equals(id + "/Nintendo DS")
                    && getDocumentId(destination(c, p, "GBA")).equals(id + "/GBA Specials"),
                    "downloads continue to target the confirmed names");
            return;
        }
        t.ok(id.equals(Files.parentId(root)) && getTreeDocumentId(root).equals("primary:Documents"),
                "logical boundary survived process restart");
        ContentResolver cr = c.getContentResolver();
        t.ok(hasGrant(cr, root), "Android retained read and write grant on parent");
        Folders f = scan(cr, root, p);
        t.ok(f.direct.size() == 103 && f.known.size() == 104 && f.conflicts.isEmpty() && f.unassigned.isEmpty(),
                "all new destinations exist after cold restart");
        for (String code : new String[] {"DS", "3DS", "PS1", "Switch", "GBC"}) {
            t.ok(f.known.get(code).equals(folder(code)) && path(p, code).endsWith("ROMs › " + folder(code)),
                    "reopened mapping " + code);
        }
        t.ok(!f.direct.containsKey("roms") && !f.direct.containsKey("documents"), "no nesting or sibling imports");
    }

    private void changed(Main m, Uri parent, ContentResolver cr) throws Exception {
        SharedPreferences sp = m.getSharedPreferences("root-remap-qa", 0);
        sp.edit().clear().commit();
        try {
            Uri root = RomRoot.createChild(cr, parent, "Classic Collection");
            Uri custom = RomRoot.createChild(cr, root, "Purple Handheld");
            Uri ds = RomRoot.createChild(cr, root, "Nintendo DS");
            RomRoot.createChild(cr, root, "Other Files");
            RomRoot.inspect(cr, sp, root, false).apply(m, sp);
            t.ok(FolderMatch.pending(sp) == 2, "unresolved names are counted on the current root");
            RomRoot pick = RomRoot.inspect(cr, sp, root, false);
            pick.choices.assign("GBC", "Purple Handheld");
            pick.choices.ignore("Other Files");
            pick.folders.finish(pick.choices);
            pick.apply(m, sp);
            t.ok(FolderMatch.pending(sp) == 0 && scan(cr, root, sp).unassigned.isEmpty(),
                    "explicitly skipped directories stay quiet on rescan");
            Uri direct = buildTreeDocumentUri(root.getAuthority(), Files.parentId(root));
            t.ok(FolderMatch.read(sp, direct).picked.containsKey("gbc") && FolderMatch.read(sp, direct).skip.contains("Other Files")
                    && FolderMatch.read(sp, parent).picked.isEmpty(), "logical scope holds when reselecting a parent-created root directly");
            sp.edit().putBoolean("followRoot", true).commit();
            t.rejected("follow root blocks creating an absent system", () -> destination(m, sp, "GBA"));
            Uri added = RomRoot.createChild(cr, root, "NINTENDO - GBA");
            Folders dynamic = scan(cr, root, sp);
            syncChildren(sp, root.toString(), dynamic);
            t.ok(visible(sp, new RootState(root.toString(), false, true, "", dynamic), "GBA")
                    && added.equals(destination(m, sp, "GBA")) && custom.equals(destination(m, sp, "GBC")),
                    "new alias on later scan becomes visible without resetting custom links");
            RomRoot.createChild(cr, root, "nds");
            Folders conflict = scan(cr, root, sp);
            syncChildren(sp, root.toString(), conflict);
            t.ok(FolderMatch.pending(sp) == 1 && FolderMatch.needsChoice(sp, "DS")
                    && !sp.contains("child.DS") && !visible(sp, new RootState(root.toString(), false, true, "", conflict), "DS"),
                    "new duplicate on later scan requires a choice");
            t.rejected("no write into an unresolved duplicate", () -> destination(m, sp, "DS"));
            RomRoot review = RomRoot.inspect(cr, sp, root, false);
            review.choices.assign("DS", "Nintendo DS");
            review.folders.finish(review.choices);
            review.apply(m, sp);
            t.ok(FolderMatch.pending(sp) == 0 && destination(m, sp, "DS").equals(ds), "one explicit choice resolves ambiguity");
            sp.edit().putBoolean("followRoot", false).commit();
            t.ok(deleteDocument(cr, custom), "simulate disappearance of manual folder");
            t.rejected("missing custom folder blocks automatic fallback", () -> destination(m, sp, "GBC"));
            t.ok(!readChildren(cr, root).direct.containsKey("gbc"), "no accidental replacement directory");
            Uri own = RomRoot.createChild(cr, parent, "Existing override");
            sp.edit().putString("map.GBC", own.toString()).commit();
            t.ok(!FolderMatch.needsChoice(sp, "GBC") && destination(m, sp, "GBC").equals(own),
                    "explicit per-system destination still overrides automatic root layout");
            RomRoot fill = RomRoot.inspect(cr, sp, root, false);
            t.ok(!fill.populate && fill.missing().size() == 100, "existing roots leave missing folders untouched by default");
            fill.populate = true;
            Folders filled = fill.apply(m, sp);
            t.ok(filled.direct.size() == 104 && !filled.direct.containsKey("gba") && !filled.direct.containsKey("gbc")
                    && added.equals(destination(m, sp, "GBA")) && own.equals(destination(m, sp, "GBC"))
                    && ds.equals(destination(m, sp, "DS")), "fill keeps GBA alias, DS choice and explicit GBC destination");
            t.ok(filled.conflicts.contains("GBC") && filled.unassigned.isEmpty(),
                    "populate never resolves a lost folder by guessing");
        } finally { sp.edit().clear().commit(); }
    }

    private void unsafe() throws Exception {
        String authority = base.getAuthority();
        for (String bad : Arrays.asList("primary:../sibling", "primary:./sibling", "primary:ROMs//nested",
                "primary:ROMs/../sibling", "primary:ROMs/.", "primary:ROMs\\gb", "primary:ROMs:other"))
            t.rejected("unsafe local document id", () -> Files.directory(buildTreeDocumentUri(authority, bad)));
        for (String suffix : Arrays.asList("/children", "/document/other/extra", "?query=x", "#x", "/bad/primary"))
            t.rejected("malformed directory URI", () -> Files.directory(Uri.parse(base.toString() + suffix)));
        t.rejected("outside grant", () -> Files.directory(buildDocumentUriUsingTree(base, getTreeDocumentId(base) + "-other")));
        t.rejected("other provider", () -> Files.directory(buildTreeDocumentUri("example.invalid", "primary:ROMs")));
        t.ok(getDocumentId(Files.directory(buildTreeDocumentUri(authority, "AB12-CD34:Games/Console 1")))
                .equals("AB12-CD34:Games/Console 1"), "standard SD card ID accepted");
    }

    private void names() {
        Folders f = new Folders();
        String root = "primary:Documents/ROMs";
        for (String s : new String[]{"NDS", "Nintendo - Game Boy Advance", "Game_Boy_Color", "PlayStation 2",
                "Nintendo 3DS", "Nintendo Switch", "Sony PlayStation", "Sega Genesis", "Nintendo GameCube",
                "SNES", "Super Nintendo", "Nintendo - PS3", "DS van Chris", "PS5", "neoGeo",
                "bios", "saves", "Updates en DLC's", ".hidden", "_addons", "PSP/Level", "romfs", "Screenshots"})
            f.accept(root, childId(root, s), s, true);
        f.finish();
        t.ok(f.known.get("DS").equals("NDS") && f.known.get("GBA").equals("Nintendo - Game Boy Advance")
                && f.known.get("GBC").equals("Game_Boy_Color"), "case, separators and manufacturer labels");
        t.ok(f.known.containsKey("PS2") && f.known.containsKey("3DS") && f.known.containsKey("Switch")
                && f.known.containsKey("PS1") && f.known.containsKey("MD") && f.known.containsKey("GC"),
                "safe aliases never require renaming a collection");
        t.ok(!f.known.containsKey("PS3") && !f.known.containsKey("PS5") && f.unassigned.contains("DS van Chris")
                && f.unassigned.contains("Nintendo - PS3"), "ambiguous and unsupported names cannot silently link");
        t.ok(!f.known.containsKey("SNES") && f.conflicts.contains("SNES")
                && f.possible.get("snes").size() == 2, "two compatible folders require an explicit write destination");
        t.ok(f.known.get("AES").equals("neoGeo") && f.known.get("NeoGeo").equals("neoGeo"),
                "Neo Geo AES and MVS have a shared canonical folder");
        t.ok(!f.unassigned.stream().anyMatch(a -> Arrays.asList("bios", "saves", "Updates en DLC's", ".hidden",
                "_addons", "PSP/Level", "romfs", "Screenshots").contains(a)),
                "no hidden paths, system files, saves or add-ons in suggestions");
        t.ok(FolderMatch.recognized("Nintendo DS (NDS)").equals("nds")
                && FolderMatch.recognized("PSX - PlayStation").equals("psx"),
                "consistent directory and long system name recognized together");
        t.ok(FolderMatch.assignable("ゲーム") && FolderMatch.recognized("DS 日本").isEmpty()
                && FolderMatch.recognized("GB Color Extra").isEmpty(), "other alphabets preserved for manual assignment");
        t.ok(FolderMatch.suggestion("NDS Classics").equals("DS")
                && FolderMatch.suggestion("Pocket Classics - PlayStation 2").equals("PS2")
                && FolderMatch.suggestion("NDS & GBA").isEmpty() && FolderMatch.recognized("NDS Classics").isEmpty(),
                "whole-word hints need explicit user action and never decide between systems");
        FolderMatch.Choices picked = new FolderMatch.Choices();
        picked.assign("SNES", "Super Nintendo");
        picked.assign("GBA", "DS van Chris");
        picked.ignore("Nintendo - PS3");
        f.finish(picked);
        t.ok("Super Nintendo".equals(f.known.get("SNES")) && "DS van Chris".equals(f.known.get("GBA"))
                && !f.unassigned.contains("Nintendo - PS3"), "manual target and skip take effect in preview");
        f.direct.remove("ds van chris");
        f.finish(picked);
        t.ok(f.conflicts.contains("GBA") && !f.known.containsKey("GBA"), "lost manual folder cannot silently switch destination");
        t.ok(!FolderMatch.safeName("..") && !FolderMatch.safeName("a/b") && !FolderMatch.safeName("a\\b")
                && !FolderMatch.safeName(".hidden") && !FolderMatch.safeName("b\u202ea"), "unsafe names excluded");
        for (String dir : FolderMatch.directories()) {
            t.ok(FolderMatch.assignable(dir) && dir.equals(FolderMatch.recognized(dir)),
                    "standard name " + dir);
        }
    }

    private void storage(Main m, Uri parent, ContentResolver cr) throws Exception {
        SharedPreferences sp = m.getSharedPreferences("root-setup-qa", 0);
        sp.edit().clear().commit();
        try {
            RomRoot plan = RomRoot.inspect(cr, sp, parent, true);
            int count = FolderMatch.directories().size();
            t.ok(count == 103 && plan.newChild && plan.missing().size() == count
                    && !readChildren(cr, parent).direct.containsKey("roms"), "preview only, 103 unique names for 104 systems");
            long started = SystemClock.elapsedRealtime();
            Folders made = plan.apply(m, sp);
            t.log.append("\nCREATE timeMs=").append(SystemClock.elapsedRealtime() - started)
                    .append(" dirs=").append(made.direct.size()).append(" systems=").append(made.known.size());
            Uri root = Uri.parse(sp.getString(RomRoot.ROOT_KEY, ""));
            String id = getDocumentId(root);
            t.ok(made.known.size() == 104 && made.direct.size() == count && made.conflicts.isEmpty()
                    && root.equals(plan.tree) && id.equals(childId(Files.parentId(parent), "ROMs")),
                    "ROMs and all names verified by Android SAF");
            t.ok(grant(root).equals(base) && hasGrant(cr, root) && path(sp, ROOT).endsWith(" › ROMs")
                    && path(sp, "DS").endsWith(" › ROMs › nds"), "grant scope and actual ROM root kept separate");
            for (String code : Systems.all)
                if (hasFolder(code))
                    t.ok(folder(code).equals(made.known.get(code)), "root folder for " + code);
            t.ok(!made.direct.containsKey("ps5") && !made.direct.containsKey("overig")
                    && !made.direct.containsKey("switch2"), "no fabricated folder for metadata-only consoles");
            RomRoot retry = RomRoot.inspect(cr, sp, parent, true);
            t.ok(!retry.newChild && retry.missing().isEmpty() && retry.tree.equals(root)
                    && retry.apply(m, sp).direct.size() == count, "repeat on parent does not duplicate names");
            RomRoot noNest = RomRoot.inspect(cr, sp, root, true);
            t.ok(noNest.tree.equals(root) && noNest.missing().isEmpty() && !noNest.folders.direct.containsKey("roms"),
                    "no ROMs inside ROMs");
            sp.edit().putBoolean("followRoot", true).commit();
            t.ok(IndexRefresh.scope(m, sp).contains("DS"), "background search respects the new root");
            Uri ds = destination(m, sp, "DS");
            t.ok(getDocumentId(ds).equals(id + "/nds"), "spelling and target for Nintendo DS");
            Box.Item probe = new Box.Item(new JSONObject().put("id", 1).put("name", "Orbit.nds").put("size", 4));
            Uri actual = Files.save(cr, ds, probe, Checks.bytes("TEST"), n -> {});
            try (InputStream input = cr.openInputStream(actual)) {
                t.ok(Arrays.equals(Net.read(input, 8), Net.utf("TEST")), "synthetic DS file read back from generated nds");
            }
            List<OwnedRoms.Entry> owned = OwnedRoms.scanAll(m, sp);
            t.ok(owned.stream().anyMatch(e -> e.docUri.equals(actual) && e.system.equals("DS")),
                    "library finds the generated child even under a parent permission");
            Uri extra = Addons.destination(m, sp, ExtraChecks.entry("Switch", "Orbit", Addons.UPDATE));
            t.ok(getDocumentId(extra).equals(id + "/Updates en DLC's/switch/Orbit/Updates"),
                    "updates are in the chosen root, never the parent");
            t.rejected("custom add-on path may not point at ROMs inside a larger grant",
                    () -> Addons.validateCustomFolder(sp, "Switch", root));
            t.rejected("custom add-on path may not point at an ancestor of ROMs",
                    () -> Addons.validateCustomFolder(sp, "Switch", parent));
            t.ok(RomRoot.inspect(cr, sp, root, false).folders.unassigned.isEmpty(),
                    "add-on directory never turns into a playable system");
            Uri blocker = RomRoot.createChild(cr, parent, "Blocked");
            createDocument(cr, Files.directory(blocker), "application/octet-stream", "ROMs");
            t.rejected("a plain file named ROMs cannot cause ROMs (1)",
                    () -> RomRoot.inspect(cr, sp, blocker, true));
            Uri race = RomRoot.createChild(cr, parent, "Changed");
            RomRoot old = RomRoot.inspect(cr, sp, race, true);
            RomRoot.createChild(cr, race, "roms");
            t.rejected("changed storage after review must be checked again", () -> old.apply(m, sp));
            t.ok(sp.getString(RomRoot.ROOT_KEY, "").equals(root.toString())
                    && readChildren(cr, race).direct.size() == 1, "failed creation preserves the last good selection");
        } finally { sp.edit().clear().commit(); }
    }

    private int row(Main m, String prefix) {
        android.widget.ListView l = m.current.getListView();
        for (int i = 0; i < l.getCount(); i++)
            if (l.getItemAtPosition(i).toString().startsWith(prefix)) return i;
        throw new AssertionError("missing row: " + prefix);
    }

    private void screen(Main m, Uri parent, ContentResolver cr) throws Exception {
        Uri shelf = RomRoot.createChild(cr, parent, "Retro");
        Uri nds = RomRoot.createChild(cr, shelf, "Nintendo DS");
        RomRoot.createChild(cr, shelf, "NDS");
        RomRoot.createChild(cr, shelf, "Game Boy Advance");
        RomRoot.createChild(cr, shelf, "Sony PlayStation 2");
        RomRoot.createChild(cr, shelf, "BIOS");
        RomRoot.createChild(cr, shelf, "saves");
        RomRoot.createChild(cr, shelf, "Updates en DLC's");
        Uri custom = RomRoot.createChild(cr, shelf, "Pocket Classics");
        m.prefs.edit().remove(RomRoot.ROOT_KEY).remove(FolderMatch.KEY).commit();
        t.runOnMainSync(m::settings);
        t.tapChoice(m, 2);
        t.ok(Platforms.STORAGE.equals(m.currentTitle) && row(m, QuickFolders.FIND) == 0
                && row(m, QuickFolders.MAKE) == 1, "two actions directly on storage settings");
        v.capture(m, "mapinstellen");
        t.runOnMainSync(() -> m.kiesRomMap(null));
        t.ok(RomSetup.MENU.equals(m.currentTitle) && m.current.getListView().getCount() == 2, "two root setup choices from settings");
        v.capture(m, "mapkeuze");
        t.runOnMainSync(() -> RomSetup.inspect(m, shelf, false, null));
        t.awaitUi(() -> m.current != null && m.current.isShowing() && RomSetup.REVIEW.equals(m.currentTitle), "review existing folders");
        t.ok(m.current.getListView().getCount() == 5 && row(m, "Map kiezen") > 0
                && row(m, RomSetup.ASSIGN) > 0, "existing layout asks about duplicate and unknown, skips support folders");
        v.capture(m, "mapadvies");
        t.tapChoice(m, row(m, "Map kiezen"));
        t.ok(m.current.getListView().getCount() == 2, "one row per matching folder with no duplicate back button");
        t.tapChoice(m, row(m, "Nintendo DS"));
        t.tapChoice(m, row(m, RomSetup.ASSIGN));
        t.tapChoice(m, row(m, RomSetup.SKIP));
        t.tapChoice(m, row(m, "Overgeslagen"));
        t.ok(row(m, "Pocket Classics") == 0, "skipped folders can be reviewed one at a time");
        t.tapChoice(m, 0);
        t.tapChoice(m, row(m, "Game Boy Color"));
        t.ok(row(m, "Gekoppeld") == 1, "user can assign an unrecognized folder to a hidden console");
        v.capture(m, "mapgereed");
        t.tapChoice(m, 0);
        t.awaitUi(() -> shelf.toString().equals(m.prefs.getString(RomRoot.ROOT_KEY, "")) && m.busyDialog == null,
                "saved existing folder layout");
        t.ok(!Systems.enabled(m.prefs, "GBC"), "choosing a folder keeps hidden system preferences");
        m.prefs.edit().remove("hide.GBC").commit();
        t.ok(destination(m, m.prefs, "DS").equals(nds) && destination(m, m.prefs, "GBC").equals(custom)
                && path(m.prefs, "GBC").endsWith("Pocket Classics") && path(m.prefs, "GBA").endsWith("Game Boy Advance"),
                "exact and custom locations retained in the final display and on disk");
        t.ok(scan(cr, shelf, m.prefs).known.get("GBC").equals("Pocket Classics")
                && !FolderMatch.read(m.prefs, parent).picked.containsKey("gbc"), "choices scoped to this root on reload");
        t.ok(readChildren(cr, shelf).direct.size() == 8 && !readChildren(cr, shelf).direct.containsKey("gbc"),
                "mapping creates no unused ES-DE folders and does not rename user data");
        t.runOnMainSync(() -> RomSetup.inspect(m, parent, true, null));
        t.awaitUi(() -> m.current != null && m.current.isShowing() && RomSetup.REVIEW.equals(m.currentTitle), "new folder layout preview");
        t.ok(row(m, "Mappen maken") == 0, "all new folders offered in a single confirmation");
        t.runOnMainSync(m::meldingWeg);
        v.capture(m, "mapnieuw");
        t.tapChoice(m, row(m, "Indeling bekijken"));
        t.ok(m.current.getListView().getCount() == 103, "preview lists all real directories");
        t.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        t.waitForIdleSync();
        SystemClock.sleep(330);
        t.awaitUi(() -> RomSetup.REVIEW.equals(m.currentTitle), "Android BACK returns to review, one step only");
        t.ok(row(m, "Mappen maken") == 0, "back did not save or dismiss the confirmation");
        t.runOnMainSync(m::back);
        t.ok(!readChildren(cr, parent).direct.containsKey("roms")
                && m.prefs.getString(RomRoot.ROOT_KEY, "").equals(shelf.toString()), "back is side-effect free");
    }

    void run(Main m) throws Exception {
        names();
        unsafe();
        QuickFolderChecks quick = new QuickFolderChecks(v, m);
        quick.unit();
        if (!"yes".equals(t.opts.getString("saf"))) return;
        ContentResolver cr = m.getContentResolver();
        granted(cr, base);
        String id = "DuoSetup-" + UUID.randomUUID().toString().substring(0, 8);
        Uri parent = RomRoot.createChild(cr, base, id);
        try {
            Uri test = RomRoot.createChild(cr, parent, "Handheld");
            screen(m, parent, cr);
            quick.saf(parent);
            if ("yes".equals(t.opts.getString("complete"))) {
                storage(m, test, cr);
                changed(m, test, cr);
            }
        } finally {
            if (getDocumentId(parent).equals(childId(getTreeDocumentId(base), id)) && grant(parent).equals(base))
                deleteDocument(cr, parent);
        }
    }
}
