package nl.duodeck;
import static nl.duodeck.Catalog.*;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Runs only inside Checks.checkFlow on the dedicated Android emulator. All actions are local. */
final class ScreenChecks {
    final Checks t;
    final Main m;
    final boolean attached;
    ScreenChecks(Checks tests, Main main) {
        t = tests;
        m = main;
        attached = main.dual();
    }
    void press(int code) {
        t.runOnMainSync(() -> t.press(m, code));
        t.waitForIdleSync();
    }
    boolean focused(int i) {
        if (!t.visibleRow(m, i))
            return false;
        if (m.dual())
            return m.second.getChildAt(0) instanceof Remote
                    && ((Remote) m.second.getChildAt(0)).position == i;
        SoloPage screen = SoloPage.get(m.current);
        return screen != null && screen.list.getSelectedView().isSelected();
    }
    void checkLayout() {
        DeckView v = m.primary;
        t.ok(!m.dual() && v.mode == 0 && v.grid() && Math.abs(v.width * v.scale - v.oldW) < 1
                        && Math.abs(v.height * v.scale - v.oldH) < 1,
                "single shelf uses the entire window, without a second panel");
        DeckView probe = new DeckView(m, m, false);
        for (int[] size : new int[][] {{1920, 1080}, {1280, 960}, {1080, 1920}, {2400, 1080},
                     {720, 1600}, {1280, 720}, {640, 640}}) {
            SoloGrid grid = probe.solo;
            grid.measure(size[0], size[1]);
            Werkblad page = probe.blad;
            boolean phone = grid.scroll;
            float across = phone ? grid.edge * 2 + grid.column * probe.cols
                    : page.ox + page.rail * 2 + page.kolom * probe.cols;
            t.ok(grid.cardW > 60 && grid.cardH > 60 && grid.row - grid.cardH >= 13
                            && grid.column - grid.cardW >= 13 && grid.navStep > 48
                            && Math.abs(across * probe.scale - size[0]) < 1,
                    "separate covers and reachable toolbar " + size[0] + " x " + size[1]);
            if (!phone)
                t.ok(page.top + page.rij * probe.lines <= page.dockT - Werkblad.STROOK + .5f
                                && page.dockT + page.dockH <= page.oy + page.h
                                && page.kop * probe.scale >= Math.min(48 * m.getResources().getDisplayMetrics().density,
                                        54 * probe.scale) - 1,
                        "shelf, news line and dock do not overlap " + size[0] + " x " + size[1]);
            if (!phone && size[0] != size[1])
                t.ok(!grid.podiumVak.isEmpty() && (page.ox == grid.podiumVak.right || page.oy == grid.podiumVak.bottom)
                                && page.b >= 330,
                        "pop-up page beside a full work page " + size[0] + " x " + size[1]);
        }
        t.ok(v.oldW != 1920 || v.oldH != 1080 || v.cols == 4 && v.lines == 2,
                "16:9 handheld shelf holds 4 x 2 covers beside the pop-up page");
        // Verify dynamic Rij (list) mode measures cleanly and restores Raster
        m.setListView(true);
        t.ok(m.listView() && v.cols == 1 && v.lines >= 3, "Rij list view uses full-width stacked rows");
        m.setListView(false);
        t.ok(!m.listView() && v.cols >= 2 && v.lines >= 2, "Raster view restores dynamic multi-column grid");
    }
    void menu() {
        t.runOnMainSync(m::settings);
        t.awaitUi(() -> focused(0), "open settings for display switch");
        t.tapChoice(m, 3);
        t.awaitUi(() -> m.current == m.modeDialog && focused(0), "appearance page");
        press(KeyEvent.KEYCODE_DPAD_LEFT);
        t.awaitUi(() -> !m.duoMode() && !m.dual() && focused(0), "one screen via D-pad");
        t.runOnMainSync(() -> {
            t.ok(m.prefs.getInt("display", -1) == -2 && m.current.getListView().getCount() == 6,
                    "single preference remembered with Schermmodus, Geluid en muziek, Thema, Inktkleur, Knoppenindeling and Bediening");
            SoloPage page = SoloPage.get(m.current);
            t.ok(page != null && page.getWidth() == m.primary.getWidth() && page.summary == null,
                    "full-window settings without game preview");
            ViewGroup item = (ViewGroup) page.list.getSelectedView();
            ViewGroup control = (ViewGroup) item.getChildAt(1);
            TextView solo = (TextView) control.getChildAt(0);
            TextView duo = (TextView) control.getChildAt(1);
            t.ok(solo.getText().toString().equals("Eén scherm") && duo.getText().toString().equals("Duo")
                            && solo.isSelected() && !duo.isSelected() && solo.getHeight() >= m.sheets.dp(44),
                    "one two-position control with an unambiguous active segment");
            solo.performClick();
            t.ok(page.dialog == m.current && !m.duoMode(), "tapping the active segment is idempotent");
            boolean dubbel = false;
            for (int i = 0; i < page.list.getCount(); i++)
                dubbel |= String.valueOf(page.list.getItemAtPosition(i)).startsWith("Weergave");
            t.ok(!dubbel, "Raster and Rij are only chosen above the shelf");
            duo.performClick();
        });
        t.awaitUi(() -> m.duoMode() && focused(0) && m.dual() == attached, "touch Duo");
        t.ok(m.duoMode() && m.dual() == attached, attached
                        ? "touch Duo attaches a separate Android display"
                        : "Duo without a connected panel remains a usable single-window store");
        t.waitForIdleSync();
        t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_A);
        try {
            t.awaitUi(() -> !m.duoMode() && focused(0), "A selects single");
        } catch (AssertionError missed) {
            throw new AssertionError("A toggles display (Duo=" + m.duoMode() + ", panel=" + m.dual()
                    + ", menu=" + (m.modeDialog != null && m.modeDialog == m.current)
                    + ", focused=" + focused(0) + ")");
        }
        t.ok(SoloPage.get(m.current) != null && !m.dual(), "one A switches exactly once");
        press(KeyEvent.KEYCODE_BUTTON_B);
        t.awaitUi(() -> focused(3) && m.currentTitle.equals("Instellingen"), "restore appearance row");
        t.runOnMainSync(() -> SoloPage.get(m.current).back.performClick());
        t.awaitUi(() -> m.current == null, "touch back");
        t.runOnMainSync(this::checkLayout);
    }
    void game() {
        int selected = m.index;
        String key = m.game().key();
        t.runOnMainSync(() -> {
            DeckView shelf = m.shelf();
            View tile = shelf.findViewWithTag(selected);
            t.ok(tile != null && tile.isSelected() && tile.isShown(), "selected tile is visible");
            tile.performClick();
        });
        t.awaitUi(() -> m.store != null && m.store.visible() && focused(0), "tap opens game page");
        t.runOnMainSync(() -> {
            SoloPage page = SoloPage.get(m.current);
            // an open notebook: the pop-up page beside the actions, on a phone held upright above them
            boolean beside = page != null && page.getWidth() > page.getHeight();
            t.ok(page != null && page.summary != null && page.summary.isShown()
                            && page.getWidth() == m.primary.getWidth() && page.getHeight() == m.primary.getHeight()
                            && (beside ? page.list.getLeft() >= page.summary.getRight()
                                                    && page.list.getWidth() > .5f * page.getWidth()
                                       : page.list.getTop() >= page.summary.getBottom()
                                                    && page.list.getWidth() > .73f * page.getWidth()),
                    "pop-up page of the game with its native actions beside or below it");
            Podium shelfPage = m.primary.podium;
            t.ok(shelfPage == null || shelfPage.getWidth() == page.summary.getWidth()
                            && shelfPage.getHeight() == page.summary.getHeight()
                            && shelfPage.getLeft() == page.summary.getLeft() && shelfPage.getTop() == page.summary.getTop(),
                    "opening a game keeps its pop-up page in the same place");
            t.ok(m.currentGame.key().equals(key) && m.job == null, "opening a tile creates no download");
        });
        press(KeyEvent.KEYCODE_BUTTON_B);
        t.awaitUi(() -> m.current == null, "back to selected tile");
        t.ok(m.game().key().equals(key) && m.index == selected && m.focus < 0,
                "B preserves selection and page after game details");
    }
    void longList() {
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < 50; i++)
            rows.add("Regel " + (i + 1));
        int[] picked = {-1};
        t.runOnMainSync(() -> m.menu("Opties", rows, index -> picked[0] = index));
        t.awaitUi(() -> focused(0), "long list opens focused at row 0");
        SoloPage page = SoloPage.get(m.current);
        for (int step = 0; step < 12; step++)
            press(KeyEvent.KEYCODE_DPAD_DOWN);
        t.awaitUi(() -> focused(12), "D-pad scrolls smoothly down long list");
        t.ok(picked[0] == -1 && page.list.getSelectedView() != null
                        && page.list.getSelectedView().getTop() >= 0
                        && page.list.getSelectedView().getBottom() <= page.list.getHeight(),
                "long list moves focus smoothly into view without activating an option");
        t.runOnMainSync(() -> page.list.setSelection(0));
        t.awaitUi(() -> focused(0), "jump to first option focused");
        t.ok(picked[0] == -1 && page.list.getFirstVisiblePosition() == 0,
                "returning to start preserves the menu and does not choose an option");
        press(KeyEvent.KEYCODE_BUTTON_B);
        t.awaitUi(() -> m.current == null, "exit long list");
    }
    void handoff() {
        Game east = new Game("Test", "GB", "ConsoleROMs");
        Game west = new Game("Test", "GB", "ConsoleROMs");
        east.file = "east.zip";
        west.file = "west.zip";
        east.link = "https://downloads.consoleroms.com/roms/east.zip";
        west.link = "https://downloads.consoleroms.com/roms/west.zip";
        Group group = StoreChecks.group(east);
        group.choices.add(west);
        Store store = new Store(m, group);
        store.sourceSearched = true;
        t.runOnMainSync(store::open);
        t.awaitUi(() -> store.visible() && focused(0), "open two versions");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && focused(0), "Andere bestanden list");
        press(KeyEvent.KEYCODE_DPAD_DOWN);
        t.awaitUi(() -> focused(1), "select second file");
        AlertDialog before = m.current;
        ListView original = before.getListView();
        t.runOnMainSync(() -> m.setDuo(true));
        t.awaitUi(() -> m.dual() == attached && focused(1), "transfer to second display");
        t.ok(m.current == before && m.current.getListView() == original && m.job == null,
                "same active file chooser and same highlight after enabling Duo");
        t.runOnMainSync(() -> m.setDuo(false));
        try {
            t.awaitUi(() -> !m.dual() && focused(1), "restore single display focus");
        } catch (AssertionError err) {
            String[] diag = {""};
            t.runOnMainSync(() -> {
                AlertDialog c = m.current;
                ListView l = c != null ? c.getListView() : null;
                SoloPage sp = SoloPage.get(c);
                View sv = l != null ? l.getSelectedView() : null;
                diag[0] = "dual=" + m.dual() + " pad=" + m.controls.pad
                        + " showing=" + (c != null && c.isShowing())
                        + " winFocus=" + (c != null && c.getWindow() != null && c.getWindow().getDecorView().hasWindowFocus())
                        + " sp=" + (sp != null)
                        + " hasFocus=" + (l != null && l.hasFocus())
                        + " touch=" + (l != null && l.isInTouchMode())
                        + " selPos=" + (l != null ? l.getSelectedItemPosition() : -9)
                        + " sv=" + (sv != null)
                        + " svShown=" + (sv != null && sv.isShown())
                        + " svSel=" + (sv != null && sv.isSelected())
                        + " curFocus=" + (c != null ? c.getCurrentFocus() : null);
            });
            throw new AssertionError(err.getMessage() + " [" + diag[0] + "]");
        }
        t.ok(m.current == before && original.getParent() instanceof SoloPage && m.job == null,
                "same dialog and focus after return to single, no implicit action");
        Main.Job hold = m.new Job();
        hold.title = "Hold";
        hold.system = "GB";
        hold.key = "GB hold";
        hold.status = "Downloaden 50 %";
        try {
            t.runOnMainSync(() -> m.job = hold);
            t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_A);
            t.awaitUi(() -> store.visible() && store.selected == west, "one A after handoff");
            t.ok(west.gekozen && m.queueIndex(east.key()) >= 0 && store.fileLine().startsWith(west.file),
                    "A selects and immediately queues the highlighted file once after handoff");
        } finally {
            t.runOnMainSync(() -> {
                DownloadQueue.clear(m);
                m.job = null;
            });
        }
        press(KeyEvent.KEYCODE_BUTTON_B);
        t.awaitUi(() -> m.current == null, "exit game");
        t.runOnMainSync(m::search);
        t.awaitUi(() -> m.current.getCurrentFocus() instanceof EditText, "search editor");
        EditText field = (EditText) m.current.getCurrentFocus();
        t.runOnMainSync(() -> {
            field.setText("Duo");
            m.setDuo(true);
        });
        t.awaitUi(() -> m.dual() == attached && field.hasFocus(), "editor still active");
        t.runOnMainSync(() -> m.setDuo(false));
        t.waitForIdleSync();
        t.ok(m.current.getCurrentFocus() == field && field.getText().toString().equals("Duo")
                        && field.getShowSoftInputOnFocus(),
                "editor, query and keyboard preserved over display changes");
        press(KeyEvent.KEYCODE_BUTTON_B);
        t.awaitUi(() -> m.current == null, "dismiss editor");
    }
    void sources() {
        int selected = m.index, generation = m.generation;
        press(KeyEvent.KEYCODE_BUTTON_THUMBL);
        t.awaitUi(() -> m.current != null && "Sorteren & filteren".equals(m.currentTitle),
                "L3 opens Sorteren & filteren menu");
        t.ok(m.index == selected && m.generation == generation, "L3 opens Filter without reloading");
        press(KeyEvent.KEYCODE_BUTTON_B);
        t.awaitUi(() -> m.current == null, "back to shop");
        t.ok(m.index == selected && m.generation == generation, "back restores the same game");
        // Verify Duo real InputDispatcher scrolling on Systemen (row 10 must be physically scrolled into view!)
        if (m.dual()) {
            t.runOnMainSync(() -> m.platforms.browse(""));
            t.awaitUi(() -> m.currentTitle.startsWith("Systemen") && m.current != null
                            && m.current.getWindow() != null
                            && m.current.getWindow().getDecorView().hasWindowFocus()
                            && m.second.getChildAt(0) instanceof Remote,
                    "Systemen opened and focused on Duo");
            t.waitForIdleSync();
            Remote rem = (Remote) m.second.getChildAt(0);
            t.runOnMainSync(() -> {
                boolean hasDup = false;
                for (int r = 0; r < rem.choices.getCount(); r++) {
                    String txt = String.valueOf(rem.choices.getItemAtPosition(r));
                    if (txt.startsWith("Weergave") || txt.startsWith("Favorieten")
                            || txt.startsWith("Zichtbare platformen") || txt.startsWith("Meer spellen laden"))
                        hasDup = true;
                }
                t.ok(!hasDup, "Systemen contains only console choices with zero duplicate settings/dock actions");
            });
            for (int step = 0; step < 10; step++)
                t.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
            int[] vis = new int[7];
            try {
                t.awaitUi(() -> {
                    vis[0] = rem.position;
                    int fv = rem.choices.getFirstVisiblePosition();
                    View child = rem.choices.getChildAt(rem.position - fv);
                    vis[1] = child != null ? child.getTop() : -999;
                    vis[2] = child != null && child.getBottom() <= rem.choices.getHeight() + 2 ? 1 : 0;
                    vis[3] = rem.choices.getCount();
                    vis[4] = rem.buttonFocus;
                    vis[5] = fv;
                    vis[6] = rem.choices.getLastVisiblePosition();
                    return vis[0] == 10 && vis[1] >= 0 && vis[2] == 1;
                }, "real InputDispatcher DPAD_DOWN smoothly glides Duo Systemen row 10 into view");
            } catch (AssertionError err) {
                throw new AssertionError(err.getMessage() + " (pos=" + vis[0] + ", top=" + vis[1]
                        + ", inView=" + vis[2] + ", count=" + vis[3] + ", bf=" + vis[4]
                        + ", fv=" + vis[5] + ", lv=" + vis[6] + ")");
            }
            t.ok(vis[0] == 10 && vis[1] >= 0 && vis[2] == 1,
                    "real InputDispatcher DPAD_DOWN scrolls Duo Systemen row 10 physically into view (pos="
                            + vis[0] + ", top=" + vis[1] + ", inView=" + vis[2] + ")");
            press(KeyEvent.KEYCODE_BUTTON_B);
            t.awaitUi(() -> m.current == null, "back from Systemen");
        }
    }
    /** Regression #80: Settings -> Downloads & bronnen UP from bottom switch rows must NEVER jump up. */
    void bronnenScroll() {
        if (!m.dual())
            return;
        final int regioRow = 2;
        final int manageRow = 4;
        final int bottomRow = RomSources.SPECS.size(); // row 0 is automatic refresh
        final int beforeLast = bottomRow - 1;
        boolean wasPad = m.controls.pad;
        t.runOnMainSync(() -> {
            m.controls.pad = true;
            m.sourcesSettings();
        });
        try {
            t.awaitUi(() -> "Downloads & bronnen".equals(m.currentTitle) && m.current != null
                            && m.current.getWindow() != null
                            && m.current.getWindow().getDecorView().hasWindowFocus()
                            && m.second.getChildAt(0) instanceof Remote
                            && ((Remote) m.second.getChildAt(0)).choices != null
                            && ((Remote) m.second.getChildAt(0)).choices.getChildCount() > 0,
                    "Downloads & bronnen opened on Duo for controller scroll check");
            t.waitForIdleSync();
            for (int step = 0; step < manageRow; step++)
                t.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
            t.awaitUi(() -> ((Remote) m.second.getChildAt(0)).position == manageRow, "reach source manager");
            t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_A);
            t.awaitUi(() -> QuickFolders.SOURCES.equals(m.currentTitle)
                    && m.second.getChildAt(0) instanceof Remote
                    && ((Remote) m.second.getChildAt(0)).choices != null
                    && ((Remote) m.second.getChildAt(0)).choices.getCount() == bottomRow + 1,
                    "controller opens automatic refresh and all source switches");
            t.waitForIdleSync();
            Remote rem = (Remote) m.second.getChildAt(0);
            // Step down via real InputDispatcher (switches Window to real !isInTouchMode() controller mode) to the final source switch
            for (int step = 0; step < bottomRow; step++)
                t.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
            int[] stateBot = new int[5];
            t.awaitUi(() -> {
                stateBot[0] = rem.position;
                stateBot[1] = rem.choices.getFirstVisiblePosition();
                stateBot[2] = rem.choices.getLastVisiblePosition();
                View c = rem.choices.getChildAt(rem.position - stateBot[1]);
                stateBot[3] = c != null ? c.getTop() : -999;
                stateBot[4] = c != null && c.getBottom() <= rem.choices.getHeight() + 2 ? 1 : 0;
                return stateBot[0] == bottomRow && stateBot[3] >= 0 && stateBot[4] == 1 && !rem.choicesGlide.running;
            }, "Downloads & bronnen smoothly reaches row " + bottomRow + " (last source) fully in view");

            // Press UP once from the bottom source to the previous switch
            t.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);
            android.os.SystemClock.sleep(380);
            int[] stateUp = new int[6];
            t.runOnMainSync(() -> {
                stateUp[0] = rem.position;
                stateUp[1] = rem.choices.getFirstVisiblePosition();
                stateUp[2] = rem.choices.getLastVisiblePosition();
                View c = rem.choices.getChildAt(rem.position - stateUp[1]);
                stateUp[3] = c != null ? c.getTop() : -999;
                stateUp[4] = c != null && c.getBottom() <= rem.choices.getHeight() + 2 ? 1 : 0;
                View prevSw = rem.choices.getChildAt((beforeLast - 1) - stateUp[1]);
                stateUp[5] = prevSw != null && prevSw.getTag() instanceof Remote.ChoiceHolder
                        && ((Remote.ChoiceHolder) prevSw.getTag()).chev.getVisibility() == View.INVISIBLE ? 1 : 0;
            });
            t.ok(stateUp[0] == beforeLast && stateUp[3] >= 0 && stateUp[4] == 1
                            && stateUp[1] >= Math.max(0, stateBot[1] - 3) && stateUp[5] == 1,
                    "Downloads & bronnen UP from bottom stays smoothly on row " + beforeLast + " with zero jump-up or GONE relayout"
                            + " (pos=" + stateUp[0] + ", fvBot=" + stateBot[1] + ", fvUp=" + stateUp[1]
                            + ", lvUp=" + stateUp[2] + ", top=" + stateUp[3] + ", inView=" + stateUp[4]
                            + ", chevInvis=" + stateUp[5] + ")");

            // Walk all the way UP from beforeLast - 1 -> 0 and assert EVERY row stays smoothly visible with zero teleport
            for (int expect = beforeLast - 1; expect >= 0; expect--) {
                t.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);
                final int exp = expect;
                int[] st = new int[4];
                t.awaitUi(() -> {
                    st[0] = rem.position;
                    int fv = rem.choices.getFirstVisiblePosition();
                    View c = rem.choices.getChildAt(rem.position - fv);
                    st[1] = c != null ? c.getTop() : -999;
                    st[2] = c != null && c.getBottom() <= rem.choices.getHeight() + 2 ? 1 : 0;
                    st[3] = fv;
                    return st[0] == exp && st[1] >= 0 && st[2] == 1;
                }, "Downloads & bronnen UP step to row " + exp + " stays cleanly visible");
            }

            // Step down to Regio-voorkeur, open it, then press B and verify exact scroll/row restore
            t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
            t.awaitUi(() -> "Downloads & bronnen".equals(m.currentTitle)
                    && m.second.getChildAt(0) instanceof Remote
                    && ((Remote) m.second.getChildAt(0)).position == manageRow, "restore source manager row");
            Remote settings = (Remote) m.second.getChildAt(0);
            for (int step = manageRow; step > regioRow; step--)
                t.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);
            t.awaitUi(() -> settings.position == regioRow && !settings.choicesGlide.running,
                    "rapid DPAD_UP reaches row " + regioRow + " cleanly");
            t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_A);
            t.awaitUi(() -> "Regio-voorkeur".equals(m.currentTitle), "A opens Regio-voorkeur from row " + regioRow);
            t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_B);
            t.awaitUi(() -> "Downloads & bronnen".equals(m.currentTitle) && m.second.getChildAt(0) instanceof Remote
                            && ((Remote) m.second.getChildAt(0)).choices != null
                            && ((Remote) m.second.getChildAt(0)).position == regioRow,
                    "Back from Regio-voorkeur restores Downloads & bronnen row " + regioRow);
            android.os.SystemClock.sleep(250);
            t.runOnMainSync(() -> {
                Remote r2 = (Remote) m.second.getChildAt(0);
                int fv = r2.choices.getFirstVisiblePosition();
                View c = r2.choices.getChildAt(regioRow - fv);
                t.ok(c != null && c.getTop() >= 0 && c.getBottom() <= r2.choices.getHeight() + 2,
                        "Returning from Regio-voorkeur restores Downloads & bronnen scroll directly on row " + regioRow);
            });
            press(KeyEvent.KEYCODE_BUTTON_B);
            t.awaitUi(() -> m.current == null, "back from Downloads & bronnen to shop");
        } finally {
            t.runOnMainSync(() -> {
                m.controls.pad = wasPad;
                while (m.current != null && m.current.isShowing())
                    m.current.cancel();
            });
        }
    }
    void run() {
        boolean saved = m.prefs.contains("display"), preferred = m.prefs.contains("duoDisplay");
        int display = m.prefs.getInt("display", -1), prior = m.prefs.getInt("duoDisplay", -1);
        try {
            sources();
            bronnenScroll();
            menu();
            game();
            longList();
            handoff();
        } finally {
            t.runOnMainSync(() -> {
                if (m.current != null)
                    m.current.dismiss();
                SharedPreferences.Editor edit = m.prefs.edit();
                if (saved)
                    edit.putInt("display", display);
                else
                    edit.remove("display");
                if (preferred)
                    edit.putInt("duoDisplay", prior);
                else
                    edit.remove("duoDisplay");
                edit.apply();
                m.blocked = -1;
                m.sync();
            });
            t.waitForIdleSync();
        }
        t.awaitUi(() -> m.current == null && m.dual() == attached, "original display restored");
    }
}
