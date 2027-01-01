package nl.duodeck;

import android.content.ContentResolver;
import android.content.SharedPreferences;
import android.net.Uri;
import nl.duodeck.Catalog.Game;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static android.provider.DocumentsContract.*;
import static nl.duodeck.Systems.*;

/** Synthetic filenames in the disposable, user-granted subtree from RomFolderChecks.
 * No external sources or game contents are required. */
final class QuickFolderChecks {
    final Checks t;
    final VariantChecks v;
    final Main m;
    final SharedPreferences p;
    final ContentResolver cr;
    final AtomicInteger resumed = new AtomicInteger();

    QuickFolderChecks(VariantChecks v, Main m) {
        this.v = v;
        this.t = v.t;
        this.m = m;
        cr = m.getContentResolver();
        p = m.prefs;
    }
    void unit() {
        for (String pair : Arrays.asList("01 - Nintendo DS [NDS]=nds", "[02] PS2 ROMs=ps2",
                "Nintendo - NDS=nds", "New Nintendo 2DS=n3ds", "Sony PSone=psx", "SNES Games=snes",
                "Nintendo Game Boy Advance (GBA)=gba", "3DS=n3ds", "Nintendo 3DS=n3ds", "SEGA - Genesis=megadrive",
                "ROMs - PS Vita=psvita", "001. Nintendo Switch=switch", "Games - Nintendo DS Lite=nds",
                "GC - Nintendo GameCube=gc")) {
            String[] a = pair.split("=");
            t.ok(FolderMatch.recognized(a[0]).equals(a[1]), "automatic folder recognition " + pair);
        }
        for (String name : Arrays.asList("Nintendo DS (Europe)", "GBA (GBC)", "Sega - SNES",
                "PS1 + PS2", "Nintendo PS2", "My GBA", "My Games", "DS voor onderweg", "Guess.NDS",
                "../nds", "NDS/ROMs", "Downloads", ".gba", "Hidden\u200f", "GBA [USA]"))
            t.ok(FolderMatch.recognized(name).isEmpty(), "no guess for: " + name);
        for (String name : Arrays.asList("BIOS", "Saves", "media", "DCIM", "Emulators", "wallpapers",
                "sAvEsTaTeS", "Thumbnails", "Updates en DLC's", "__cache", "Firmware"))
            t.ok(!FolderMatch.assignable(name), "never assign support files: " + name);
        for (String ext : Arrays.asList("gba", "nes", "gbc", "nds", "nsp", "z64")) {
            RomDiscovery.Evidence e = new RomDiscovery.Evidence();
            e.note("title." + ext);
            t.ok(e.found && !e.reliable("") && e.reliable(formats.get(ext)), "one file requires agreement " + ext);
            e.note("Other." + ext.toUpperCase(Locale.ROOT));
            e.note(".config");
            e.note("title.sav");
            e.note("box.jpg");
            t.ok(e.reliable("") && !e.reliable("PS1"), "two matching files, no conflicting name " + ext);
            e.note("disc.iso");
            t.ok(!e.reliable(""), "mixed formats never decide " + ext);
        }
        for (String ext : Arrays.asList("bin", "zip", "7z", "iso", "md", "cue", "chd", "m3u", "rar", "apk", "png")) {
            RomDiscovery.Evidence e = new RomDiscovery.Evidence();
            e.note("First." + ext);
            e.note("Second." + ext);
            t.ok(!e.reliable(""), "ambiguous or unsafe " + ext);
        }
        Game game = new Game("Example Rom Nintendo 64 Download", "N64", "Example");
        t.ok(Scene.displayTitle(game).equals("Example") && game.title.endsWith("Download"),
                "hide known provider suffix only in the presentation");
        for (String title : Arrays.asList("Example ROM Nintendo DS Download", "Download", "Download 2",
                "Custom ROM New Download", "Example ROM N64")) {
            Game original = new Game(title, "N64", "Example");
            t.ok(Scene.displayTitle(original).equals(title), "preserve title: " + title);
        }
    }

    private void file(Uri parent, String name) throws Exception {
        Uri f = createDocument(cr, Files.directory(parent), "application/octet-stream", name);
        t.ok(f != null && getDocumentId(f).equals(childId(Files.parentId(parent), name)), "create test name " + name);
    }
    private void clearDialog() {
        t.runOnMainSync(() -> {
            if (m.current != null) m.current.dismiss();
            m.meldingWeg();
        });
        t.waitForIdleSync();
    }
    private void waitFor(String page) {
        t.awaitUi(() -> m.current != null && m.current.isShowing() && m.currentTitle != null
                && m.currentTitle.startsWith(page) && m.current.getListView() != null, "quick page " + page);
    }
    private String row(int i) {
        return m.current.getListView().getItemAtPosition(i).toString();
    }
    private void select(Uri tree, boolean make) {
        t.runOnMainSync(() -> QuickFolders.selected(m, tree, make, null, resumed::incrementAndGet));
    }
    private void ready(Uri tree, int count) {
        t.awaitUi(() -> resumed.get() >= count && p.getString(RomRoot.ROOT_KEY, "").equals(tree.toString())
                && (m.current == null || !m.current.isShowing()), "commit and return " + count);
        t.waitForIdleSync();
        t.ok(resumed.get() == count, "continuation ran exactly once " + count);
    }

    void saf(Uri parent) throws Exception {
        clearDialog();
        p.edit().remove(RomRoot.ROOT_KEY).remove(FolderMatch.KEY).remove("map.DS").putBoolean("followRoot", false)
                .putBoolean("hide.GBA", false).putBoolean("hide.GBC", false).commit();
        Uri place = RomRoot.createChild(cr, parent, "Console Hub");
        Uri emu = RomRoot.createChild(cr, place, "Emulation");
        Uri games = RomRoot.createChild(cr, emu, "rOms");
        Uri ds = RomRoot.createChild(cr, games, "03 - Nintendo DS (NDS)");
        Uri mystery = RomRoot.createChild(cr, games, "Pocket Classics");
        Uri saves = RomRoot.createChild(cr, games, "Saves");
        file(saves, "S.gba");
        file(saves, "S2.gba");
        file(mystery, "Skies.gbc");
        file(mystery, "Clouds.GBC");
        file(mystery, "note.txt");
        Uri advance = RomRoot.createChild(cr, games, "GBA Favorites");
        file(advance, "Sky.gba");
        RomRoot.createChild(cr, games, "Unrelated");
        RomRoot.createChild(cr, games, "PlayStation 2");
        RomDiscovery r = RomDiscovery.find(cr, p, place, false);
        t.ok(r.roots.size() == 1 && r.roots.get(0).tree.equals(games) && !r.single,
                "understands Emulation/roms without reading unrelated directories");
        t.ok(r.roots.get(0).folders.known.size() == 4 && r.hints.get("Pocket Classics").equals("GBC")
                && r.hints.get("GBA Favorites").equals("GBA") && r.candidates.size() == 2, "file type detection");
        t.ok(!p.contains(RomRoot.ROOT_KEY) && !p.contains(FolderMatch.KEY), "find is read only");
        t.runOnMainSync(() -> {
            m.filter = "Alles";
            m.render();
        });
        t.waitForIdleSync();
        boolean phone = !m.dual() && m.primary.solo.scroll;
        if (phone) t.ok(m.primary.solo.setupVisible, "first use strip visible");
        select(place, false);
        ready(games, 1);
        if (phone) t.ok(!m.primary.solo.setupVisible && !m.primary.solo.showSetupBar(), "no stale setup strip");
        t.ok(destination(m, p, "DS").equals(ds) && destination(m, p, "GBC").equals(mystery)
                && destination(m, p, "GBA").equals(advance), "real output destinations inside nested root");
        t.ok(!p.getString(FolderMatch.KEY, "").contains("Skies") && readChildren(cr, games).direct.size() == 6,
                "no file list persisted, no renames or speculative empty folders");
        t.ok(FolderMatch.authorized(p, "GBC", "Pocket Classics") && !FolderMatch.authorized(p, "DS", "Pocket Classics")
                && !FolderMatch.authorized(p, "GBC", "Saves"), "inference scoped to system and exact folder");
        t.ok(scan(cr, games, p).known.size() == 4 && FolderMatch.read(p, place).detected.isEmpty(),
                "inferred matches survive a new scan of the same root only");
        select(ds, false);
        waitFor(QuickFolders.SINGLE);
        t.ok(resumed.get() == 1 && m.current.getListView().getCount() == 1 && row(0).startsWith(QuickFolders.AGAIN)
                && readChildren(cr, ds).direct.isEmpty(), "one level too deep cannot nest a set");
        clearDialog();
        select(games, true);
        ready(games, 2);
        t.ok(scan(cr, games, p).known.size() == 104 && !readChildren(cr, games).direct.containsKey("roms")
                && !readChildren(cr, games).direct.containsKey("gbc"), "populate uses existing names, including inferred ones");
        t.runOnMainSync(m.platforms::home);
        waitFor(Platforms.STORAGE);
        t.ok(row(0).startsWith(QuickFolders.FIND) && row(1).startsWith(QuickFolders.MODIFY)
                && row(3).startsWith(QuickFolders.IN_FOLDER)
                && row(2).startsWith("ZIP uitpakken"), "configured folder controls");
        t.runOnMainSync(m::meldingWeg);
        t.tapChoice(m, 0);
        t.awaitUi(() -> m.current != null && Platforms.STORAGE.equals(m.currentTitle) && m.current.isShowing()
                && m.bericht().startsWith(QuickFolders.READY), "one tap reuses grant and returns to settings");
        t.ok(row(0).contains("✓") && row(0).contains("103"), "rescan success shown inside the settings row");
        v.capture(m, "mapactief");
        t.tapChoice(m, 3);
        t.awaitUi(() -> follows(p) && m.rootState != null && m.rootState.ready, "follow the root");
        t.ok(row(3).contains("Aan"), "follow mode active");
        t.tapChoice(m, 3);
        t.awaitUi(() -> !follows(p), "stop following the root");
        clearDialog();
        Uri rival = RomRoot.createChild(cr, games, "NDS");
        select(games, false);
        waitFor(QuickFolders.WHICH);
        t.ok(m.current.getListView().getCount() == 3 && row(2).startsWith(QuickFolders.LATER)
                && row(0).contains("Nintendo DS") && row(1).contains("NDS"), "only one duplicate question");
        v.capture(m, "mapdubbel");
        t.tapChoice(m, 2);
        ready(games, 3);
        t.ok(FolderMatch.needsChoice(p, "DS") && !FolderMatch.needsChoice(p, "GBA"), "later affects ambiguous writes only");
        boolean stopped = false;
        try { destination(m, p, "DS"); } catch (Net.Problem expected) { stopped = true; }
        t.ok(stopped && destination(m, p, "GBA").equals(advance), "no write on conflict");
        t.runOnMainSync(() -> QuickFolders.fix(m, "DS", resumed::incrementAndGet));
        waitFor(QuickFolders.WHICH);
        t.ok(m.current.getListView().getCount() == 2, "interrupted download asks only about chosen system");
        t.tapChoice(m, 1);
        ready(games, 4);
        t.ok(destination(m, p, "DS").equals(rival), "remembered explicit selection");
        // Same directory ID, different contents. A previous guess must no longer authorize writes.
        file(mystery, "Other.gba");
        stopped = false;
        try { destination(m, p, "GBC"); } catch (Net.Problem expected) { stopped = true; }
        t.ok(stopped && !FolderMatch.authorized(p, "GBC", "Pocket Classics")
                && FolderMatch.needsChoice(p, "GBC") && scan(cr, games, p).conflicts.contains("GBC")
                && destination(m, p, "GBA").equals(advance), "changed contents suspend only the affected auto-match");
        AtomicInteger confirmed = new AtomicInteger();
        t.runOnMainSync(() -> QuickFolders.fix(m, "GBC", confirmed::incrementAndGet));
        waitFor(QuickFolders.WHICH);
        t.ok(row(0).startsWith("Pocket Classics") && row(1).startsWith("Eigen map loskoppelen"),
                "when an inferred target changes, offer to confirm or detach");
        t.tapChoice(m, 0);
        t.awaitUi(() -> confirmed.get() == 1, "confirmed without creating another folder");
        t.ok(destination(m, p, "GBC").equals(mystery) && FolderMatch.read(p, games).review.isEmpty(),
                "explicit choice overrides conflicting file hints");
        t.ok(deleteDocument(cr, mystery), "remove a temporary confirmed destination");
        t.ok(scan(cr, games, p).conflicts.contains("GBC"), "disappearing inferred link is not silently replaced");
        t.runOnMainSync(() -> QuickFolders.fix(m, "GBC", resumed::incrementAndGet));
        waitFor(QuickFolders.WHICH);
        t.ok(row(0).contains("Pocket Classics"), "missing target is named");
        t.tapChoice(m, 0);
        ready(games, 5);
        t.ok(!scan(cr, games, p).conflicts.contains("GBC") && !readChildren(cr, games).direct.containsKey("gbc"),
                "explicit release doesn't create a replacement");
        Uri separate = RomRoot.createChild(cr, place, "Games");
        Uri tiny = RomRoot.createChild(cr, separate, "Pocket");
        file(tiny, "A.gba");
        RomRoot.createChild(cr, separate, "N64");
        select(place, false);
        waitFor(QuickFolders.WHICH);
        t.ok(m.current.getListView().getCount() == 2 && row(0).contains("rOms") && row(1).contains("Games"),
                "two valid locations require a root selection");
        t.tapChoice(m, 1);
        waitFor(QuickFolders.WHAT);
        t.ok(row(0).contains("Game Boy Advance") && row(1).startsWith(QuickFolders.MANUAL)
                && row(2).startsWith(RomSetup.SKIP), "single file offered for confirmation");
        v.capture(m, "mapvraag");
        t.tapChoice(m, 0);
        ready(separate, 6);
        t.ok(destination(m, p, "GBA").equals(tiny) && !p.getString(FolderMatch.KEY, "").contains("Pocket Classics"),
                "only approved folder in new root");
        Uri bare = RomRoot.createChild(cr, parent, "Empty");
        select(bare, false);
        waitFor(QuickFolders.EMPT);
        t.ok(row(0).startsWith(QuickFolders.AGAIN) && row(1).startsWith(QuickFolders.MAKE)
                && readChildren(cr, bare).direct.isEmpty(), "empty location allows immediate creation");
        t.tapChoice(m, 1);
        Uri created = buildDocumentUriUsingTree(bare, childId(Files.parentId(bare), "ROMs"));
        ready(created, 7);
        t.ok(readChildren(cr, created).direct.size() == 103 && destination(m, p, "DS").equals(
                buildDocumentUriUsingTree(created, childId(Files.parentId(created), "nds"))), "one choice to make all folders");
        clearDialog();
        // Confirm that stale permissions cannot turn a missing directory
        // into a successful empty scan. Only the test subtree is removed.
        t.ok(deleteDocument(cr, created), "remove temporary root to simulate a missing SD directory");
        stopped = false;
        try { scan(cr, created, p); } catch (Exception missing) { stopped = true; }
        t.ok(stopped, "a stale grant is not an empty tree");
        p.edit().putString("map.DS", created.toString()).commit();
        stopped = false;
        try { destination(m, p, "DS"); } catch (Exception missing) { stopped = true; }
        t.ok(stopped, "a missing manually selected destination blocks the download");
        p.edit().remove("map.DS").commit();
        t.runOnMainSync(() -> QuickFolders.fix(m, null, resumed::incrementAndGet));
        waitFor("Toegang vervallen.");
        t.ok(row(0).startsWith(QuickFolders.AGAIN) && resumed.get() == 7
                && created.toString().equals(p.getString(RomRoot.ROOT_KEY, "")),
                "lost storage does not resume writes, reset choices or choose another volume");
        clearDialog();
        t.runOnMainSync(m::settings);
        waitFor("Instellingen");
        t.tapChoice(m, 0);
        waitFor("Downloads & bronnen");
        t.ok(m.current.getListView().getCount() == 7 && row(4).startsWith(QuickFolders.SOURCES),
                "short downloads menu");
        v.capture(m, "downloadsopties");
        t.tapChoice(m, 4);
        waitFor(QuickFolders.SOURCES);
        t.ok(m.current.getListView().getCount() == 11 && row(0).startsWith("Automatisch verversen"), "source controls kept together");
        t.runOnMainSync(m::back);
        waitFor("Downloads & bronnen");
        clearDialog();
        p.edit().putBoolean("hide.GBA", true).putBoolean("hide.GBC", true).commit();
        t.runOnMainSync(() -> {
            m.filter = "DS";
            m.render();
        });
    }
}
