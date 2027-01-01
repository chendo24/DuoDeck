package nl.duodeck;
import static nl.duodeck.Catalog.*;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Stand-alone portrait integration tests for the disposable, account-free Android phone profile. */
final class PhoneChecks {
    final Checks t;
    Main m;
    PhoneChecks(Checks tests) {
        t = tests;
    }
    void ui(Runnable r) {
        t.runOnMainSync(r);
        t.waitForIdleSync();
    }
    TouchShelf shelf() {
        return m.primary.solo.phone;
    }
    SoloPage page() {
        return SoloPage.get(m.current);
    }
    // The metadata loading indicator can disappear while a child sheet is open.
    // Accept a displaced anchor only if that exact anchor is now beyond the scroll limit.
    private boolean restored(int[] before) {
        SoloPage sp = page();
        if (sp == null || sp.list == null || sp.detail == null || sp.list.isLayoutRequested()) return false;
        ListView list = sp.list;
        int idx = before[0] - list.getFirstVisiblePosition();
        if (idx < 0 || idx >= list.getChildCount()) return false;
        int delta = list.getChildAt(idx).getTop() - before[1];
        if (Math.abs(delta) <= 2) return true;
        int shrink = before[2] - sp.detail.getHeight();
        return shrink > 0 && delta > 0 && delta <= shrink + 2 && !list.canScrollVertically(1)
                && list.getLastVisiblePosition() == list.getCount() - 1
                && Math.abs(sp.detail.getBottom() + list.getPaddingBottom() - list.getHeight()) <= 2;
    }
    private void scrollState(String when) {
        ui(() -> {
            SoloPage sp = page();
            Nav.Page saved = m.nav.page;
            if (sp == null || sp.list == null || sp.list.getChildCount() == 0) return;
            ListView list = sp.list;
            t.log.append("\nSCROLL ").append(when).append(" size=").append(list.getWidth()).append("x").append(list.getHeight())
                    .append(" position=").append(list.getFirstVisiblePosition()).append("/").append(list.getCount())
                    .append(" offset=").append(list.getChildAt(0).getTop() - list.getPaddingTop())
                    .append(" end=").append(list.getLastVisiblePosition()).append("/")
                    .append(list.getChildAt(list.getChildCount() - 1).getBottom() - list.getHeight())
                    .append(" details=").append(sp.detail == null ? 0 : sp.detail.getHeight())
                    .append(" more=").append(list.canScrollVertically(1))
                    .append(" selected=").append(list.getSelectedItemPosition())
                    .append(" touch=").append(list.isInTouchMode()).append(" pad=").append(m.controls.pad)
                    .append(" stored=").append(saved == null ? "-" : saved.scrollPos + "/" + saved.scrollTop + "/" + saved.hasScroll);
        });
    }
    static List<Game> sampleGames(int count, String system) {
        List<Game> list = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            BlueRoms.Offer offer = new BlueRoms.Offer("Voorbeeld Spel " + i, system,
                    BlueRomsChecks.GBA_TOKEN, system.toLowerCase(Locale.ROOT) + "/sample_" + i,
                    "", "2005-05-01", "8.5", 4 * 1024 * 1024L);
            list.add(offer.game());
        }
        return list;
    }
    void run(Context c) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        if (!Checks.emulator() || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId")
                || c.getResources().getConfiguration().orientation
                        != android.content.res.Configuration.ORIENTATION_PORTRAIT)
            throw new AssertionError("isolated portrait emulator required");
        m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Map<String, List<Game>> originalFeeds = null;
        Systems.RootState oldRoot = null;
        String oldFilter = null, oldQuery = null;
        boolean hadFollow = false, oldFollow = true;
        try {
            // The Android 16 launcher can restore the previous landscape orientation as
            // this task comes to the front, even after wm user-rotation lock 0. Request
            // the intended test geometry in the activity just like the later rotations.
            ui(() -> m.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
            t.awaitUi(() -> m.started && m.current == null && m.primary != null
                    && m.primary.getHeight() > m.primary.getWidth() && m.primary.mobile(), "initial phone orientation");
            t.ok(!m.dual() && !m.controls.pad, "single touch display without gamepad");
            t.ok(m.blueSource() != null, "BlueRoms is active as default primary source");
            originalFeeds = new LinkedHashMap<>(m.feeds);
            oldRoot = m.rootState;
            oldFilter = m.filter;
            oldQuery = m.query;
            hadFollow = m.prefs.contains("followRoot");
            oldFollow = m.prefs.getBoolean("followRoot", true);

            ui(() -> {
                m.prefs.edit().putBoolean("followRoot", false).commit();
                m.generation++;
                m.pending = 0;
                m.feeds.clear();
                m.feeds.put(BlueRoms.ID, sampleGames(60, "GBA"));
                m.feeds.put("short", sampleGames(6, "SNES"));
                m.filter = "Alles";
                m.query = "";
                m.blueLoaded = m.blueState();
                m.bluePlatformsLoaded = m.visibleBlueKey();
                m.render();
            });
            try {
                t.awaitUi(() -> m.primary.mobile() && shelf() != null && shelf().getChildCount() >= 4, "portrait shelf");
            } catch (AssertionError e) {
                t.runOnMainSync(() -> t.log.append("\nSHELF ").append(m.primary.getWidth()).append("x")
                        .append(m.primary.getHeight()).append(" rows=").append(m.rows.size())
                        .append(" children=").append(shelf() == null ? -1 : shelf().getChildCount())
                        .append(" mobile=").append(m.primary.mobile()).append(" pad=").append(m.controls.pad)
                        .append(" filterAll=").append("Alles".equals(m.filter)).append(" gba=").append(m.platformVisible("GBA"))
                        .append(" requestedOrientation=").append(m.getRequestedOrientation()));
                throw e;
            }
            TouchShelf grid = shelf();
            t.ok(grid.isShown() && grid.getChildCount() < grid.getCount()
                            && grid.getCount() >= 50 && grid.getColumnWidth() > m.primary.getWidth() * 2 / 5
                            && grid.getNumColumns() == 2,
                    "touch shelf is a native virtualised 2-column grid");
            t.ok(m.getWindow().getAttributes().layoutInDisplayCutoutMode
                            == WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS,
                    "window renders full edge-to-edge into display cutout");
            t.ok(m.primary.solo.chipBar != null && m.primary.solo.chipBar.isShown()
                            && m.primary.solo.chipBar.strip.getChildCount() > 0
                            && "Alle spellen".contentEquals(
                                    m.primary.solo.chipBar.strip.getChildAt(0).getContentDescription()),
                    "portrait chip bar is visible with Alle spellen chip");
            ChipBar chips = m.primary.solo.chipBar;
            t.ok(chips.pageSize >= 3 && chips.paged && chips.strip.getChildAt(0).getHeight() >= chips.dp(48)
                            && chips.strip.getChildAt(chips.pageSize - 1).getRight() <= chips.getWidth()
                            && chips.strip.getChildAt(0).getWidth() >= chips.dp(48),
                    "portrait console tabs fit a whole page with touch-friendly targets");
            ui(() -> {
                int count = 0;
                for (int i = 0; i < m.primary.getChildCount(); i++) {
                    View hit = m.primary.getChildAt(i);
                    if (hit.getClass().getSuperclass() != View.class || !hit.isClickable()
                            || hit.getContentDescription() == null) continue;
                    count++;
                    t.ok(hit.getWidth() >= chips.dp(48) && hit.getHeight() >= chips.dp(48),
                            "phone action target at least 48 dp " + i + " " + hit.getWidth() + "x" + hit.getHeight());
                }
                t.ok(count >= 10, "measured actual phone control targets");
            });
            int tabCount = chips.strip.getChildCount();
            ui(chips::next);
            t.awaitUi(() -> chips.getScrollX() > chips.stride * 2, "next set of phone tabs");
            t.ok("Alles".equals(m.filter) && chips.strip.getChildCount() == tabCount,
                    "paging the system tabs never selects a hidden console");
            ui(() -> chips.smoothScrollTo(0, 0));
            int first = grid.columns * 4, at = first + grid.columns + 1;
            // a controller came by: from here on Android keeps a chosen place of its own
            t.setInTouchMode(false);
            // API 30 may not propagate setInTouchMode to the view root until a key arrives.
            if (grid.isInTouchMode()) {
                t.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
                t.waitForIdleSync();
            }
            t.awaitUi(() -> !grid.isInTouchMode(), "a controller is in use");
            ui(() -> grid.setSelection(first + 12));
            t.awaitUi(() -> grid.getFirstVisiblePosition() == first + 12 && !grid.isLayoutRequested(), "grid further down");
            ui(() -> grid.setSelectionFromTop(first, -28));
            t.awaitUi(() -> grid.getFirstVisiblePosition() == first && grid.getChildAt(0).getTop() == -28,
                    "grid moved to partial row");
            ui(grid::requestLayout);
            t.awaitUi(() -> !grid.isLayoutRequested(), "laid out again");
            ui(() -> t.ok(grid.getFirstVisiblePosition() == first && grid.getChildAt(0).getTop() == -28,
                    "a new layout leaves the shelf where he scrolled it, also with a controller"));
            t.setInTouchMode(true);
            ui(grid::remember);
            t.ok(m.index >= first && m.index <= grid.last, "scroll updates the controller anchor");
            String key = grid.data.get(at).first().key();
            boolean starred = m.stars.contains(key);
            ui(() -> hold(grid, at));
            t.awaitUi(() -> grid.getChildCount() > 0 && grid.getFirstVisiblePosition() == first,
                    "scroll location survives favourite");
            t.ok(m.stars.contains(key) != starred && m.current == null && m.job == null,
                    "long touch changes the favourite without opening a download");
            ui(() -> hold(grid, at));
            t.ok(m.stars.contains(key) == starred, "repeat long touch restores the favourite");
            ui(() -> grid.performItemClick(grid.getChildAt(at - grid.getFirstVisiblePosition()), at, at));
            t.awaitUi(() -> m.store != null && m.store.visible() && page() != null
                            && page().back.isShown() && page().back.getWidth() > 0, "portrait game page");
            t.ok(m.currentGame.key().equals(key) && m.job == null,
                    "tap opens the selected game, without starting a download");
            t.ok(page().phone, "portrait store uses the single-column phone layout");
            new LanguageChecks(t).phoneCapture(m, "spelpagina");
            // Details follow action rows in the scrollable list. At a large font the rows must
            // expand. The primary action and Back must always fit without scrolling.
            ui(() -> {
                SoloPage sp = page();
                int min = Math.round(48 * m.getResources().getDisplayMetrics().density);
                android.graphics.Rect a = new android.graphics.Rect(), b = new android.graphics.Rect();
                t.ok(sp.vast.getGlobalVisibleRect(a) && sp.back.getGlobalVisibleRect(b)
                        && Math.min(a.width(), b.width()) >= min && Math.min(a.height(), b.height()) >= min
                        && !android.graphics.Rect.intersects(a, b)
                        && sp.list.getBottom() <= Math.min(sp.back.getTop(), sp.vast.getTop()),
                        "game action and back are fully visible, independent touch targets");
            });
            boolean tall = page().getHeight() >= page().getWidth() * 2;
            boolean large = m.getResources().getConfiguration().fontScale > 1.28f;
            t.ok(page().detail != null && (!tall || large || page().detail.isShown()),
                    "the list footer exists and fits on tall phones at ordinary text sizes");
            t.ok(!page().back.getText().toString().startsWith("B "), "touch back uses no controller prompt");
            // Verify scrolling down on game page -> opening Spelgegevens -> Back preserves scroll position (never shoots back to top!)
            t.waitForIdleSync();
            t.awaitUi(() -> page() != null && page().list.getHeight() > 0 && !page().list.isLayoutRequested(),
                    "phone actions measured");
            // Scroll with touch steps. The ListView footer itself is not a selectable item.
            ui(() -> page().list.scrollListBy(page().list.getHeight()));
            for (int step = 1; large && step < 4 && !page().detail.isShown(); step++)
                ui(() -> page().list.scrollListBy(page().list.getHeight()));
            t.awaitUi(() -> page() != null && page().detail != null && page().detail.isShown()
                            && page().detail.getHeight() > 0 && page().detail.getTop() < page().list.getHeight()
                            && page().detail.getBottom() > 0, "details are reachable on short as well as tall phones");
            int[] beforeScroll = new int[3];
            ui(() -> {
                SoloPage sp = page();
                if (sp != null && sp.list != null && sp.list.getChildCount() > 0) {
                    beforeScroll[0] = sp.list.getFirstVisiblePosition();
                    beforeScroll[1] = sp.list.getChildAt(0).getTop();
                    beforeScroll[2] = sp.detail.getHeight();
                }
            });
            scrollState("before");
            ui(() -> m.store.infoDetails());
            t.awaitUi(() -> m.current != null && GameInfo.TITLE.equals(m.currentTitle),
                    "game page Spelgegevens button opens game details sheet");
            ui(() -> {
                View decor = m.current.getWindow().getDecorView();
                t.ok(decor.getWidth() >= m.primary.getWidth() * 9 / 10
                                && decor.getHeight() >= m.primary.getHeight() * 9 / 10,
                        "Spelgegevens renders full-screen on portrait phone without clipped popup button");
            });
            ui(() -> m.current.cancel());
            t.awaitUi(() -> m.store != null && m.store.visible() && page() != null && page().detail != null,
                    "back from Spelgegevens returns cleanly to game page");
            t.waitForIdleSync();
            scrollState("back");
            if (beforeScroll[0] > 0 || beforeScroll[1] < 0) {
                try {
                    t.awaitUi(() -> restored(beforeScroll),
                            "back from child sheet preserves scrolled reading position on game page");
                } catch (AssertionError mismatch) {
                    scrollState("late");
                    throw mismatch;
                }
            }
            // Regression 0.7.0.2: Long-body modal AlertDialog (e.g. Geen nieuwere versie) NEVER clips Sluiten off bottom!
            ui(() -> {
                StringBuilder longBody = new StringBuilder();
                for (int li = 0; li < 25; li++)
                    longBody.append("• Release punt ").append(li + 1).append(" met volledige omschrijving van een verbetering.\n");
                m.confirm("Geen nieuwere versie", longBody.toString(), "Sluiten", () -> {});
            });
            t.awaitUi(() -> m.current != null && "Geen nieuwere versie".equals(m.currentTitle)
                            && m.current.getButton(-1) != null && m.current.getButton(-1).getHeight() > 0,
                    "long modal confirm dialog visible");
            t.awaitUi(() -> {
                View decor = m.current.getWindow().getDecorView();
                android.widget.Button closeBtn = m.current.getButton(-1);
                int[] dLoc = new int[2], bLoc = new int[2];
                decor.getLocationOnScreen(dLoc);
                closeBtn.getLocationOnScreen(bLoc);
                int btnBottom = bLoc[1] + closeBtn.getHeight();
                int dlgBottom = dLoc[1] + decor.getHeight();
                return !decor.isLayoutRequested() && closeBtn.getWidth() >= decor.getWidth() / 2
                        && btnBottom <= Math.min(dlgBottom, m.primary.getHeight()) - 4
                        && closeBtn.getHeight() >= Math.round(44 * m.getResources().getDisplayMetrics().density);
            }, "Sluiten stays fully inside both the dialog and the physical screen after layout");
            t.ok(m.current.getButton(-1).isShown(), "long messages leave a visible full-width close button");
            ui(() -> m.current.cancel());
            t.awaitUi(() -> m.store != null && m.store.visible() && page() != null && page().detail != null,
                    "back from long modal returns to game page");
            int[] xy = new int[2];
            ui(() -> page().back.getLocationInWindow(xy));
            t.ok(xy[1] > .7f * m.primary.getHeight(), "back control within thumb reach");
            rotate(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, false);
            t.ok(!m.primary.mobile() && m.currentGame.key().equals(key) && m.job == null,
                    "portrait to landscape preserves game without download");
            rotate(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, true);
            t.ok(m.primary.mobile() && m.currentGame.key().equals(key) && page().back.isShown(),
                    "rotating back restores touch controls");
            ui(() -> page().back.performClick());
            try {
                t.awaitUi(() -> m.current == null && shelf() != null && shelf().getChildCount() > 0
                                && shelf().getFirstVisiblePosition() <= at
                                && shelf().getLastVisiblePosition() >= at, "return to tapped game");
            } catch (AssertionError ae) {
                throw new AssertionError("return to tapped game failed: current=" + (m.current != null ? m.currentTitle : "null")
                        + " index=" + m.index + " at=" + at
                        + " shelf=" + (shelf() == null ? "null" : "kids=" + shelf().getChildCount()
                                + " first=" + shelf().getFirstVisiblePosition()
                                + " last=" + shelf().getLastVisiblePosition()
                                + " savedFirst=" + shelf().first + " savedLast=" + shelf().last));
            }
            t.ok(m.index == at && m.game().key().equals(key) && m.job == null, "selection retained after rotation");
            int normalWidth = grid.getColumnWidth();
            ui(() -> {
                m.filter = "SNES";
                m.render();
            });
            t.awaitUi(() -> grid.getNumColumns() == 2 && grid.getCount() == 6 && grid.getChildCount() == 6,
                    "short SNES list");
            t.ok(grid.getChildAt(5).getBottom() <= grid.getHeight(),
                    "short portrait lists keep all six options on screen");
            ui(() -> m.tool(0));
            t.awaitUi(() -> "Alles".equals(m.filter) && m.query.isEmpty() && grid.getCount() >= 50,
                    "Home tab returns immediately to all games");
            t.ok(!m.primary.solo.spacious && grid.getColumnWidth() == normalWidth,
                    "Home restores the full 2-column scrolling shelf");
            ui(() -> m.setListView(true));
            t.awaitUi(() -> m.listView() && shelf() != null && shelf().getNumColumns() == 1
                            && shelf().getChildCount() > 0,
                    "Rij mode switches portrait phone to 1-column full-width list");
            ui(() -> {
                int touchCount = 0;
                for (int ci = 0; ci < m.primary.getChildCount(); ci++)
                    if (m.primary.getChildAt(ci) instanceof TouchShelf)
                        touchCount++;
                t.ok(touchCount == 1 && m.primary.listShelf == null
                                && shelf().getParent() == m.primary && shelf().columns == 1,
                        "switching Raster -> Rij leaves exactly ONE TouchShelf attached (no overlapping tiles behind list)");
            });
            // Regression: clicking a Store item in Rij (list) AND Raster (tile) mode NEVER detaches/jumps TouchShelf!
            for (int modeIdx = 0; modeIdx < 2; modeIdx++) {
                boolean expectList = modeIdx == 0;
                if (!expectList) {
                    ui(() -> m.setListView(false));
                    t.awaitUi(() -> !m.listView() && shelf() != null && shelf().getNumColumns() == 2
                                    && shelf().getChildCount() > 0,
                            "Raster mode restores 2-column portrait phone grid");
                }
                int[] clickScroll = new int[2];
                int[] pickPos = new int[1];
                ui(() -> {
                    TouchShelf ts = shelf();
                    ts.scrollListBy(ts.cellHeight / 2);
                    clickScroll[0] = ts.getFirstVisiblePosition();
                    clickScroll[1] = ts.getChildAt(0).getTop();
                    pickPos[0] = Math.min(ts.getLastVisiblePosition(), clickScroll[0] + ts.columns);
                });
                t.waitForIdleSync();
                ui(() -> {
                    TouchShelf ts = shelf();
                    clickScroll[0] = ts.getFirstVisiblePosition();
                    clickScroll[1] = ts.getChildAt(0).getTop();
                    ts.host.choose(pickPos[0]);
                });
                t.awaitUi(() -> m.store != null && m.store.visible(),
                        (expectList ? "Rij" : "Raster") + " item opens Store cleanly");
                ui(() -> {
                    TouchShelf ts = shelf();
                    t.ok(ts != null && ts.getParent() == m.primary && ts.getChildCount() > 0
                                    && ts.getFirstVisiblePosition() == clickScroll[0]
                                    && ts.getChildAt(0).getTop() == clickScroll[1],
                            (expectList ? "Rij" : "Raster")
                                    + " shelf stays attached with 0px scroll jump when opening Store item (pos="
                                    + (ts == null ? -1 : ts.getFirstVisiblePosition()) + " top="
                                    + (ts == null || ts.getChildCount() == 0 ? 0 : ts.getChildAt(0).getTop()) + ")");
                    m.current.cancel();
                });
                t.awaitUi(() -> m.current == null && shelf() != null && shelf().getChildCount() > 0,
                        "returning from Store keeps " + (expectList ? "Rij" : "Raster") + " shelf intact");
                ui(() -> {
                    TouchShelf ts = shelf();
                    t.ok(ts.getFirstVisiblePosition() == clickScroll[0]
                                    && ts.getChildAt(0).getTop() == clickScroll[1],
                            (expectList ? "Rij" : "Raster")
                                    + " shelf preserves exact 0px scroll offset after closing Store item");
                });
            }
            ui(() -> {
                int touchCount = 0;
                for (int ci = 0; ci < m.primary.getChildCount(); ci++)
                    if (m.primary.getChildAt(ci) instanceof TouchShelf)
                        touchCount++;
                t.ok(touchCount == 1 && shelf().getParent() == m.primary && shelf().columns == 2,
                        "switching Rij -> Raster leaves exactly ONE 2-column TouchShelf attached");
            });
            pages();
            text();
            // 0.8.0.1 Portrait Phone UI checks: recent search chips and Verras me!
            ui(() -> {
                m.clearRecentSearches();
                m.recordSearch("Zelda");
                m.recordSearch("Metroid");
                m.search();
            });
            t.awaitUi(() -> m.current != null && m.current.getWindow().getDecorView().findViewWithTag("recentChip:0") != null,
                    "Portrait Search dialog renders tappable recent search chips");
            ui(() -> {
                View chip = m.current.getWindow().getDecorView().findViewWithTag("recentChip:0");
                t.ok(chip instanceof TextView && "Metroid".contentEquals(((TextView) chip).getText()),
                        "Most recent search chip appears first in Portrait Search dialog");
                m.current.cancel();
                m.clearRecentSearches();
            });
            t.awaitUi(() -> m.current == null, "Search dialog closed cleanly");
            ui(m::surpriseMe);
            t.awaitUi(() -> m.store != null && m.store.visible(), "Portrait Verras me! opens Store detail");
            ui(() -> m.current.cancel());
            t.awaitUi(() -> m.current == null, "Portrait Verras me! Store closed cleanly");
            try {
                ui(() -> TorBoxSetup.open(m, null));
                t.awaitUi(() -> m.current != null && m.current.getButton(-1) != null
                                && m.current.getButton(-1).isEnabled(), "TorBox wizard ready");
                t.ok("Inloggen bij TorBox".equals(m.currentTitle)
                                && "Koppelen".contentEquals(m.current.getButton(-1).getText())
                                && (m.current.getWindow().getAttributes().flags
                                        & WindowManager.LayoutParams.FLAG_SECURE) != 0,
                        "in-app 1-screen TorBox API-key wizard opens cleanly with FLAG_SECURE and no device-code approval");
                ui(() -> m.current.cancel());
                t.awaitUi(() -> m.current == null && m.authResume == null, "TorBox wizard dismissed cleanly");
            } finally {
                if (m.current != null && m.current.isShowing())
                    ui(() -> m.current.cancel());
            }
            t.ok(m.job == null && !p.contains("jobId") && !m.vault.has(Vault.ACCOUNT),
                    "no account access or downloads in phone flow");
        } finally {
            Map<String, List<Game>> restoreFeeds = originalFeeds;
            Systems.RootState restoreRoot = oldRoot;
            String restoreFilter = oldFilter, restoreQuery = oldQuery;
            boolean rHad = hadFollow, rFollow = oldFollow;
            ui(() -> {
                if (restoreFeeds != null) {
                    SharedPreferences.Editor ed = m.prefs.edit();
                    if (rHad)
                        ed.putBoolean("followRoot", rFollow);
                    else
                        ed.remove("followRoot");
                    ed.commit();
                    m.rootState = restoreRoot;
                    m.feeds.clear();
                    m.feeds.putAll(restoreFeeds);
                    m.filter = restoreFilter;
                    m.query = restoreQuery;
                    m.render();
                }
                m.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                m.finish();
            });
        }
    }
    void hold(TouchShelf grid, int at) {
        View tile = grid.getChildAt(at - grid.getFirstVisiblePosition());
        if (tile == null || !grid.getOnItemLongClickListener().onItemLongClick(grid, tile, at, at))
            throw new AssertionError("visible long touch");
    }
    void rotate(int direction, boolean portrait) {
        ui(() -> m.setRequestedOrientation(direction));
        t.awaitUi(() -> m.current != null && page() != null && page().phone == portrait
                        && (page().getHeight() > page().getWidth()) == portrait
                        && (m.primary.getHeight() > m.primary.getWidth()) == portrait
                        && m.primary.mobile() == portrait,
                "page orientation " + direction);
    }
    void pages() {
        ui(() -> m.platforms.visibleMenu(""));
        t.awaitUi(() -> page() != null && page().back.isShown() && page().list.getCount() > 15,
                "visible platforms list");
        SoloPage target = page();
        t.ok(target.back.getMeasuredHeight() >= 48 * target.getResources().getDisplayMetrics().density
                        && target.phone, "portrait back bar has full touch target without redundant Meer button");
        int lastIdx = target.list.getCount() - 1;
        ui(() -> target.list.setSelection(lastIdx));
        t.awaitUi(() -> target.list.getFirstVisiblePosition() > 0, "scrolled down long list");
        int selected = target.list.getSelectedItemPosition();
        t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_X);
        t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_Y);
        t.waitForIdleSync();
        t.ok(page() == target && m.job == null && target.list.getSelectedItemPosition() == selected,
                "controller X/Y cannot fall back to Delete/Space on a scrolled menu");
        ui(() -> target.list.setSelection(0));
        t.awaitUi(() -> target.list.getFirstVisiblePosition() == 0, "top of list");
        ui(() -> target.back.performClick());
        t.awaitUi(() -> m.current == null, "leave visible platforms list");
    }
    void torznab() throws Exception {
        String endpoint = "https://zoek.example/7/api";
        String id = "torznab:" + endpoint;
        int n = m.sources.size();
        String previous = m.prefs.getString("sources", "");
        Checks.Fake none = new Checks.Fake();
        Net before = m.net;
        t.ok(!m.vault.has(id) && m.sources.stream().noneMatch(s -> s.id.equals(id)), "clean test origin");
        try {
            ui(() -> {
                m.net = new Net(none);
                m.addSource();
            });
            t.awaitUi(() -> page() != null && page().list.getChildCount() > 1, "source picker");
            t.tapChoice(m, 1);
            t.awaitUi(() -> m.current != null && m.current.getCurrentFocus() instanceof EditText, "Torznab URL");
            AlertDialog url = m.current;
            ui(() -> {
                ((EditText) url.getCurrentFocus()).setText(endpoint);
                url.getButton(-1).performClick();
            });
            t.awaitUi(() -> m.current != null && m.current != url && m.current.getCurrentFocus() instanceof EditText,
                    "Torznab URL flows directly to key");
            AlertDialog secret = m.current;
            t.ok(m.currentTitle.contains("zoek.example") && "Koppelen".contentEquals(secret.getButton(-1).getText())
                            && (secret.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0
                            && m.sources.size() == n && !m.vault.has(id) && none.urls.isEmpty(),
                    "indexer prompt shows host, prevents screen captures and waits before saving");
            ui(() -> {
                ((EditText) secret.getCurrentFocus()).setText(Checks.FAKE);
                secret.getButton(-1).performClick();
            });
            t.awaitUi(() -> m.current == null && m.sources.size() == n + 1 && m.pending == 0, "indexer saved");
            t.ok(m.vault.has(id) && Checks.FAKE.equals(m.vault.get(id)) && none.urls.isEmpty()
                            && !m.prefs.getString("sources", "").contains(Checks.FAKE),
                    "single indexer saved, key only in vault and no query sent");
        } finally {
            ui(() -> {
                if (m.current != null)
                    m.current.dismiss();
                m.net = before;
                m.sources.removeIf(s -> s.id.equals(id));
                m.vault.remove(id);
                m.prefs.edit().putString("sources", previous).commit();
            });
        }
    }
    void text() {
        ui(m::search);
        t.awaitUi(() -> m.current != null && m.current.getCurrentFocus() instanceof EditText, "search editor");
        AlertDialog dialog = m.current;
        EditText field = (EditText) dialog.getCurrentFocus();
        ui(() -> {
            field.setText("High Noon");
            field.setSelection(field.length());
        });
        t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_X);
        t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_Y);
        t.waitForIdleSync();
        t.ok("High Noon".contentEquals(field.getText()) && field.hasFocus() && m.current == dialog,
                "controller keys preserve the typed query and its focus");
        ui(dialog::cancel);
        t.awaitUi(() -> m.current == null, "dismiss editor");
    }
}
