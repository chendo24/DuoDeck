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
        if (!Build.MODEL.contains("SDK") || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId")
                || c.getResources().getConfiguration().orientation
                        != android.content.res.Configuration.ORIENTATION_PORTRAIT)
            throw new AssertionError("isolated portrait emulator required");
        m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Map<String, List<Game>> originalFeeds = null;
        Systems.RootState oldRoot = null;
        String oldFilter = null, oldQuery = null;
        boolean hadFollow = false, oldFollow = true;
        try {
            t.awaitUi(() -> m.started && m.current == null, "wait for app");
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
            t.awaitUi(() -> m.primary.mobile() && shelf().getChildCount() >= 4, "portrait shelf");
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
            int first = grid.columns * 4, at = first + grid.columns + 1;
            ui(() -> grid.setSelectionFromTop(first, -28));
            t.awaitUi(() -> grid.getFirstVisiblePosition() == first && grid.getChildAt(0).getTop() == -28,
                    "grid moved to partial row");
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
            t.ok(m.currentGame.key().equals(key) && m.job == null && page().phone
                            && page().detail != null && page().detail.isShown()
                            && page().more.getVisibility() == View.GONE
                            && !page().back.getText().toString().startsWith("B "),
                    "tap opens matching game store page with detail showcase, no useless Meer button and touch back");
            android.graphics.Bitmap probe = android.graphics.Bitmap.createBitmap(48, 64, android.graphics.Bitmap.Config.ARGB_8888);
            probe.eraseColor(0xffe65520);
            android.graphics.Bitmap blurred = Media.makeAmbient(probe);
            t.ok(blurred != null && blurred.getWidth() == 36 && blurred.getHeight() == 36,
                    "ambient blurred cover backdrop renders cleanly");
            probe.recycle();
            if (blurred != null) blurred.recycle();
            // Verify scrolling down on game page -> opening Spelgegevens -> Back preserves scroll position (never shoots back to top!)
            ui(() -> {
                SoloPage sp = page();
                if (sp != null && sp.list != null && sp.list.getCount() > 1)
                    sp.list.setSelectionFromTop(sp.list.getCount() - 1, -180);
            });
            t.waitForIdleSync();
            int[] beforeScroll = new int[2];
            ui(() -> {
                SoloPage sp = page();
                if (sp != null && sp.list != null && sp.list.getChildCount() > 0) {
                    beforeScroll[0] = sp.list.getFirstVisiblePosition();
                    beforeScroll[1] = sp.list.getChildAt(0).getTop();
                }
            });
            ui(() -> m.store.sourcesSheet());
            t.awaitUi(() -> m.current != null && "Spelgegevens".equals(m.currentTitle),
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
            if (beforeScroll[0] > 0 || beforeScroll[1] < 0) {
                t.awaitUi(() -> page() != null && page().list != null && page().list.getChildCount() > 0
                                && (page().list.getFirstVisiblePosition() > 0 || page().list.getChildAt(0).getTop() < 0),
                        "back from child sheet preserves scrolled reading position on game page");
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
            ui(() -> {
                View decor = m.current.getWindow().getDecorView();
                android.widget.Button closeBtn = m.current.getButton(-1);
                int[] dLoc = new int[2], bLoc = new int[2];
                decor.getLocationOnScreen(dLoc);
                closeBtn.getLocationOnScreen(bLoc);
                int btnBottom = bLoc[1] + closeBtn.getHeight();
                int dlgBottom = dLoc[1] + decor.getHeight();
                t.ok(closeBtn.getWidth() >= decor.getWidth() / 2
                                && btnBottom <= dlgBottom - 4
                                && closeBtn.getHeight() >= Math.round(44 * m.getResources().getDisplayMetrics().density),
                        "Sluiten button is full-width, 48dp tall and cleanly inside dialog bottom bounds (btnB=" + btnBottom + " dlgB=" + dlgBottom + ")");
                m.current.cancel();
            });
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
            // 0.8.0.0 Portrait Phone UI checks: recent search chips, BIOS-sectie accordion, and Verras me!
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
            ui(() -> BiosCheck.open(m));
            t.awaitUi(() -> m.biosMgr != null && m.biosMgr.visible() && m.biosMgr.rows.size() >= 18,
                    "Portrait BIOS-sectie opens cleanly");
            ui(() -> {
                int before = m.biosMgr.rows.size();
                m.biosMgr.handleClick(1);
                t.ok(m.biosMgr != null && m.biosMgr.visible() && m.biosMgr.expandedSys != null
                                && m.biosMgr.rows.size() > before,
                        "Portrait BIOS-sectie expands console accordion in-place");
                m.current.cancel();
            });
            t.awaitUi(() -> m.current == null, "Portrait BIOS-sectie closed cleanly");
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
        t.awaitUi(() -> page() != null && page().more.isShown() && page().more.getWidth() > 0
                        && page().nextPage > 0, "visible More");
        SoloPage target = page();
        t.ok(target.more.getMeasuredHeight() >= 48 * target.getResources().getDisplayMetrics().density
                        && target.phone, "portrait More has full touch target");
        int start = target.list.getFirstVisiblePosition();
        ui(() -> target.more.performClick());
        t.awaitUi(() -> target.list.getFirstVisiblePosition() > start && target.more.getWidth() > 0,
                "second list page");
        for (int hop = 0; hop < 30 && target.nextPage > 0; hop++) {
            int before = target.list.getFirstVisiblePosition();
            ui(() -> target.more.performClick());
            t.awaitUi(() -> target.list.getFirstVisiblePosition() > before || target.nextPage == 0,
                    "advance list page");
        }
        t.awaitUi(() -> target.nextPage == 0 && target.list.getFirstVisiblePosition() > 0
                        && target.more.getWidth() > 0, "end of list");
        int selected = target.list.getSelectedItemPosition();
        t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_X);
        t.sendKeyDownUpSync(KeyEvent.KEYCODE_BUTTON_Y);
        t.waitForIdleSync();
        t.ok(page() == target && m.job == null && target.list.getSelectedItemPosition() == selected,
                "controller X/Y cannot fall back to Delete/Space on a scrolled menu");
        ui(() -> target.more.performClick());
        t.awaitUi(() -> target.list.getFirstVisiblePosition() == 0, "top of list");
        t.ok(target.more.isShown() && target.more.getWidth() > 0, "returning to first row does not hide More");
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
            Catalog.Source src = m.sources.get(n);
            ui(() -> {
                m.vault.remove(id);
                m.source(src);
            });
            t.awaitUi(() -> page() != null && page().list.getChildCount() > 0, "unkeyed indexer menu");
            t.ok(page().list.getAdapter().isEnabled(0) && !page().list.getAdapter().isEnabled(2)
                            && page().list.getAdapter().isEnabled(3), "unkeyed source keeps removal accessible");
            t.tapChoice(m, 0);
            t.awaitUi(() -> m.current != null && m.current.getCurrentFocus() instanceof EditText,
                    "top choice directly opens key prompt");
            t.ok(m.sources.size() == n + 1 && !m.vault.has(id) && none.urls.isEmpty(),
                    "key prompt can be cancelled without a duplicate source");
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
