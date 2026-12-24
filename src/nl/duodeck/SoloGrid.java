package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.text.*;
import java.util.Locale;

/** The entire window is a shelf. Detail and settings are destinations, never neighbouring panels. */
final class SoloGrid {
    final DeckView v;
    float w, h, top, bottom, column, row, edge, cardW, cardH, filterX, filterY, filterW;
    float infoX, queryX, queryY, queryW, navEdge, navStep, navY, navR3W;
    boolean narrow, scroll, gamepad, spacious, setupVisible, list;
    float target;
    TouchShelf phone;
    private static final Paint pixel = new Paint(Paint.ANTI_ALIAS_FLAG);
    final TextPaint systemText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    ChipBar chipBar;

    SoloGrid(DeckView view) {
        v = view;
    }
    boolean shortShelf(int width, int height) {
        return height > width * 1.44f && !v.m.rows.isEmpty() && v.m.rows.size() <= 6;
    }
    boolean showSetupBar() {
        return scroll && setupChipKind() != 0 && !spacious;
    }
    void measure(int width, int height) {
        float density = v.getResources().getDisplayMetrics().density;
        float unit = Math.min(width / 378f, height / (width > height * 1.53f ? 380f : 420f));
        v.scale = Math.min(unit, density * 1.6f);
        v.width = w = width / v.scale;
        v.height = h = height / v.scale;
        gamepad = v.m.controls.pad;
        list = v.m.listView();
        narrow = w < 506;
        scroll = !gamepad && height > width * 1.04f;
        target = Math.max(scroll ? 54 : 48, 48 * density / v.scale);
        spacious = !list && narrow && shortShelf(width, height);
        setupVisible = showSetupBar();
        top = scroll ? (setupVisible ? Math.max(220, target + 166) : Math.max(156, target + 102))
                : narrow ? Math.max(103, target * 2 + 5) : Math.max(55, target + 4);
        bottom = h - (scroll ? 82 : narrow ? 114 : gamepad ? 96 : 86);
        edge = scroll ? Math.min(w * .032f, 14)
                : (!list ? (w >= 420 ? 34f : 30f) : Math.min(w * .028f, 20));
        if (list) {
            v.cols = 1;
            column = w - edge * 2;
            if (scroll) {
                row = 86f;
                v.lines = Math.max(3, (int) ((bottom - top) / row));
                cardW = column - 6f;
                cardH = row - 10f;
            } else {
                v.lines = Math.max(3, Math.min(7, Math.round((bottom - top) / 62f)));
                row = (bottom - top) / v.lines;
                cardW = column;
                cardH = row - 8f;
            }
        } else {
            v.cols = scroll ? (w >= 540 ? 3 : 2)
                    : spacious ? 2 : Math.max(2, Math.min(6, (int) ((w - edge * 2) / 136f)));
            v.lines = spacious ? 3 : Math.max(2, Math.min(4, Math.round((bottom - top) / 116f)));
            column = (w - edge * 2) / v.cols;
            row = (bottom - top) / v.lines;
            if (scroll) {
                row = spacious ? Math.min(column * 1.18f, (bottom - top) / 3f)
                        : Math.min(column * 1.24f, Math.min(224f, (bottom - top) / 2f));
                v.lines = Math.max(2, (int) ((bottom - top) / row));
                cardW = column - 14;
                cardH = row - 14;
            } else {
                cardW = Math.min(column - 14, row * 1.38f);
                cardH = Math.min(row - 14, column * 1.12f);
            }
        }
        headerSize();
        int tabs = v.tools.length;
        navR3W = !scroll && gamepad && w >= 420 ? 58f : 0f;
        float dockPad = narrow ? 12 : (navR3W > 0 ? 28 : Math.max(100, target * 2));
        navStep = scroll ? w / (float) tabs
                : Math.min(gamepad ? 80 : 86, (w - navR3W - dockPad) / (float) tabs);
        navEdge = scroll ? 0 : (w - (navStep * tabs + navR3W)) / 2;
        navY = scroll ? h - 41 : h - 38;
    }
    void headerSize() {
        filterW = narrow ? (v.m.query.isEmpty() ? w - edge * 2 : w * .51f) : Math.min(w * .31f, 210);
        filterX = narrow ? edge : Math.max(edge + 128, Math.min((w - filterW) / 2, edge + 148));
        filterY = narrow ? top - target * .5f - 3 : top / 2;
        infoX = narrow ? Math.max(138, edge + 128) : filterX + filterW + 8;
        queryX = narrow ? filterX + filterW + 7 : edge;
        queryY = filterY;
        queryW = narrow ? w - edge - queryX : filterX - edge - 8;
    }
    int pages() {
        return scroll || v.listScroll() ? 1 : Math.max(1, (v.m.rows.size() + v.per() - 1) / v.per());
    }
    float firstX() {
        return pages() > 1 ? edge : edge + Math.max(0, v.cols - (v.m.rows.size() - v.first)) * column / 2;
    }
    float firstY() {
        int n = Math.min(v.lines, (v.m.rows.size() - v.first + v.cols - 1) / v.cols);
        return pages() > 1 ? top : top + (v.lines - n) * row / 2;
    }
    void buttons() {
        headerSize();
        Main m = v.m;
        boolean query = !m.query.isEmpty();
        if (scroll) {
            float brandEnd = Math.min(122, w * .32f);
            v.gridHit(0, 0, brandEnd, target, "DuoShop · Naar Home", m::goHome);
            // Header controls (Search + Raster/Rij + Filter) ALWAYS stay visible & unambiguous!
            // Single clean Search bar spans the entire right side of the top header (no duplicate sliders icon).
            v.hasBanner = false;
            float sx = brandEnd + 4, sw = w - edge - sx;
            if (query) {
                v.gridHit(sx, 0, Math.max(36, sw - 34), target, "Zoeken · " + m.query, m::search);
                v.gridHit(sx + sw - 34, 0, 34, target, "Zoekopdracht wissen", () -> {
                    m.focus = -1;
                    m.topFocus = -1;
                    m.query = "";
                    m.playSfx(SoundEngine.BACK);
                    m.renderScope();
                });
            } else {
                v.gridHit(sx, 0, sw, target, "Zoeken", m::search);
            }
            if (chipBar == null)
                chipBar = new ChipBar(v.getContext(), m);
            int chipTop = Math.round((target + 8) * v.scale);
            int chipH = Math.round(42 * v.scale);
            if (chipBar.getParent() != v) {
                if (chipBar.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) chipBar.getParent()).removeView(chipBar);
                android.widget.FrameLayout.LayoutParams cp = new android.widget.FrameLayout.LayoutParams(
                        v.oldW, chipH);
                cp.topMargin = chipTop;
                v.addView(chipBar, cp);
            } else {
                android.view.ViewGroup.LayoutParams cur = chipBar.getLayoutParams();
                if (!(cur instanceof android.widget.FrameLayout.LayoutParams)
                        || cur.width != v.oldW || cur.height != chipH
                        || ((android.widget.FrameLayout.LayoutParams) cur).topMargin != chipTop) {
                    android.widget.FrameLayout.LayoutParams cp = new android.widget.FrameLayout.LayoutParams(
                            v.oldW, chipH);
                    cp.topMargin = chipTop;
                    chipBar.setLayoutParams(cp);
                }
            }
            chipBar.setEdgePx(Math.round(edge * v.scale));
            chipBar.sync();
            setupVisible = showSetupBar();
            if (setupVisible) {
                int kind = setupChipKind();
                v.gridHit(edge, target + 58, w - edge * 2, 56,
                        kind == 1 ? "TorBox inloggen" : "Kies ROM-map",
                        () -> {
                            if (setupChipKind() == 1)
                                m.account();
                            else
                                m.folderGuide(null);
                        });
            }
            float metaTop = setupVisible ? target + 122 : target + 58;
            float metaH = 38;
            float filterW = 84;
            float filterLeft = w - edge - filterW;
            float togW = 64;
            float togLeft = filterLeft - 8 - togW;
            if (togLeft - edge > 44) {
                v.gridHit(edge, metaTop, togLeft - edge - 6, metaH, "Status", () -> {
                    if (!m.banner().isEmpty())
                        m.statusMenu();
                });
            }
            v.gridHit(togLeft, metaTop, togW * .5f, metaH, "Weergave: Raster", () -> m.setListView(false));
            v.gridHit(togLeft + togW * .5f, metaTop, togW * .5f, metaH, "Weergave: Rij", () -> m.setListView(true));
            v.gridHit(filterLeft, metaTop, filterW + edge, metaH, "Sorteren & filteren", m::sortFilterMenu);
        } else {
            if (narrow || !query)
                v.gridHit(0, 0, narrow ? infoX : Math.min(132, filterX), target, "DuoShop · Naar Home", m::goHome);
            if (gamepad) {
                v.gridHit(filterX, filterY - 24, 48, 48, "Vorig systeem", () -> m.shift(-1));
                v.gridHit(filterX + 48, filterY - 24, filterW - 96, 48, v.filterName(), m::filterMenu);
                v.gridHit(filterX + filterW - 48, filterY - 24, 48, 48, "Volgend systeem", () -> m.shift(1));
            } else
                v.gridHit(filterX, filterY - target / 2, filterW, target,
                        "Filter · " + v.filterName(), m::filterMenu);
            // NEVER let downloads or catalog loading replace Search, Raster/Rij toggle, or Filter!
            v.hasBanner = false;
            float sw = sourceWidth();
            float togRight = w - edge - sw - 6;
            float searchW = gamepad ? 52f : 38f;
            boolean showSearch = !narrow && !query && infoX + searchW <= togRight - 60;
            float countLeft = showSearch ? infoX + searchW + 6 : infoX;
            boolean showToggle = togRight - 56 >= countLeft;
            if (showSearch)
                v.gridHit(infoX, 0, searchW, target, "Zoeken", m::search);
            float countRight = showToggle ? togRight - 60 : w - edge - sw - 4;
            if (countRight - countLeft >= 48) {
                v.gridHit(countLeft, 0, countRight - countLeft, target, "Status", () -> {
                    if (!m.banner().isEmpty())
                        m.statusMenu();
                });
            }
            if (showToggle) {
                v.gridHit(togRight - 56, 0, 28, target, "Weergave: Raster", () -> m.setListView(false));
                v.gridHit(togRight - 28, 0, 28, target, "Weergave: Rij", () -> m.setListView(true));
            }
            v.gridHit(w - edge - sw, 0, sw + edge, target, "Sorteren & filteren", m::sortFilterMenu);
            if (query) {
                v.gridHit(queryX, queryY - target / 2, queryW - target, target, "Zoeken · " + m.query, m::search);
                v.gridHit(queryX + queryW - target, queryY - target / 2, target, target, "Zoekopdracht wissen", () -> {
                    m.focus = -1;
                    m.topFocus = -1;
                    m.query = "";
                    m.playSfx(SoundEngine.BACK);
                    m.renderScope();
                });
            }
            if (countRight - countLeft < 82) {
                float sy = (bottom + navY - 29) / 2;
                v.gridHit(w * .28f, sy - 14, w * .44f, 28, "Status", () -> {
                    if (!m.banner().isEmpty())
                        m.statusMenu();
                });
            }
        }
        if (m.rows.isEmpty())
            v.gridHit(0, top, w, bottom - top, "BlueRoms of zoeken", m::emptyAction);
        if (scroll && !m.rows.isEmpty()) {
            if (phone == null || phone.columns > 0 && phone.columns != v.cols) {
                if (phone != null && phone.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) phone.getParent()).removeView(phone);
                phone = new TouchShelf(this);
            }
            phone.attach();
        } else if (v.listScroll() && !m.rows.isEmpty()) {
            if (v.listShelf == null)
                v.listShelf = new ListShelf(v);
            int lx = Math.round(edge * v.scale);
            int ty = Math.round(top * v.scale);
            int lw = Math.max(10, v.oldW - lx * 2);
            int lh = Math.max(40, Math.round((bottom - top) * v.scale));
            int rowPx = Math.max(50, Math.round(64f * v.scale));
            v.listShelf.attach(lx, ty, lw, lh, rowPx);
        } else {
            for (int i = v.first; i < Math.min(v.first + v.per(), m.rows.size()); i++) {
                int p = i - v.first;
                v.tile(i, firstX() + p % v.cols * column, firstY() + p / v.cols * row, column, row);
            }
        }
        for (int i = 0; i < v.tools.length; i++) {
            int action = i;
            if (scroll)
                v.gridHit(navEdge + i * navStep, h - 82, navStep, 82, v.names[i], () -> m.tool(action));
            else
                v.gridHit(navEdge + i * navStep, navY - 30, navStep, 60, v.names[i], () -> m.tool(action));
        }
        if (!scroll && navR3W > 0f)
            v.gridHit(navEdge + v.tools.length * navStep, navY - 30, navR3W, 60, "R3 Menu", m::toggleDockFocus);
        if (!scroll && !v.listScroll() && !m.rows.isEmpty() && (pages() > 1 || m.canLoadMoreBlue())) {
            float sideW = Math.max(18f, Math.min(30f, edge));
            if (v.page() > 0)
                v.gridHit(0, top, sideW, bottom - top, "Vorige pagina", () -> m.pageBy(-1));
            if (v.page() + 1 < pages() || m.canLoadMoreBlue())
                v.gridHit(w - sideW, top, sideW, bottom - top, "Volgende pagina", () -> m.pageBy(1));
        }
    }
    static void brand(Canvas c, float x, float y, float s) {
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        shopLogo(c, 13, 0, 26);
        text(c, "DuoShop", 31, 0, 21, 96, WHITE, display, false);
        c.restore();
    }
    float sourceWidth() {
        return Math.min(w - edge - infoX - 56, 93);
    }
    int setupChipKind() {
        Main m = v.m;
        String method = DownloadMethod.current(m.prefs);
        if (!m.vault.has(Vault.ACCOUNT) && DownloadMethod.TORBOX.equals(method))
            return 1;
        if (!m.prefs.contains("map." + Systems.ROOT) && !Systems.entries.containsKey(m.filter))
            return 2;
        return 0;
    }
    /** Compact non-blocking status/download pill that NEVER replaces Search, Raster/Rij, or Filter controls. */
    void drawCompactStatus(Canvas c, RectF box, String rawMsg, boolean onDarkBand) {
        Main m = v.m;
        boolean dl = m.hasActiveDownload() && rawMsg.startsWith("↓");
        boolean err = !dl && !m.errors.isEmpty() && m.notice.isEmpty()
                && m.pending == 0 && !m.blueLoadingMore && !(m.browser.here() && m.browser.loading);
        boolean loading = !dl && m.notice.isEmpty() && (m.pending > 0 || m.blueLoadingMore
                || (m.browser.here() && m.browser.loading));
        String msg = rawMsg.startsWith("↓") ? rawMsg.substring(1).trim() : rawMsg;
        msg = msg.replace("   ·   ", " · ").replace("   ", " ");
        int bg = dl ? (night ? 0xff2b161c : 0xfffff1f2)
                : err ? (night ? 0xff42281a : 0xfffff4d7)
                : onDarkBand ? (night ? 0xff1b2438 : WHITE) : surface;
        int bd = dl ? (night ? 0xffa82032 : SEA)
                : err ? (night ? 0xffb45309 : GOLD)
                : onDarkBand ? (night ? 0xff2b3854 : 0x55ffffff) : border;
        int icCol = err ? (night ? 0xfffcd34d : 0xff92400e) : tint;
        float r = Math.min(11f, box.height() * .42f);
        c.drawRoundRect(box, r, r, fill(bg));
        stroke(c, box, r, 1f, bd);
        BackgroundRunner.Active bgAct = BackgroundRunner.active;
        Transfer.Task curTask = Transfer.current;
        boolean hasBar = dl || loading;
        int pct = curTask != null ? curTask.progress
                : bgAct != null ? bgAct.progress : 0;
        float cy = hasBar ? box.centerY() - 2.6f : box.centerY();
        icon(c, dl ? "download" : "info", box.left + 13f, cy, 13.5f, icCol);
        text(c, msg, box.left + 24f, cy, 10.6f, Math.max(20f, box.width() - 32f), ink, bold, false);
        if (hasBar) {
            float tx = box.left + 10f, tw = Math.max(12f, box.width() - 20f), ty = box.bottom - 5.2f;
            pill(c, tx, ty, tw, 2.8f, 1.4f, night ? 0xff2c3750 : button);
            if (loading || (dl && pct <= 0)) {
                float cyc = Motion.enabled() ? ((android.os.SystemClock.uptimeMillis() % 1300L) / 1300f) : 0.35f;
                float pos = (float) (0.5 - 0.5 * Math.cos(cyc * Math.PI));
                float seg = tw * 0.35f;
                pill(c, tx + pos * (tw - seg), ty, seg, 2.8f, 1.4f, dl ? SEA : tint);
                if (Motion.enabled())
                    v.needsFrame = true;
            } else {
                pill(c, tx, ty, Math.max(5f, tw * Math.max(2, pct) / 100f), 2.8f, 1.4f, SEA);
            }
        }
    }
    void header(Canvas c) {
        Main m = v.m;
        boolean query = !m.query.isEmpty();
        if (scroll) {
            float y = (target - 2.4f) * .5f;
            brand(c, edge, y, .88f);
            float brandEnd = Math.min(122, w * .32f);
            float sx = brandEnd + 4, sw = w - edge - sx;
            RectF qBox = new RectF(sx, y - 18, sx + sw, y + 18);
            c.drawRoundRect(qBox, 12, 12, fill(night ? 0xff1b2438 : WHITE));
            if (night)
                stroke(c, qBox, 12, 1f, query ? tint : 0xff2b3854);
            icon(c, "search", sx + 15, y, 15.5f, tint);
            text(c, query ? m.query : "Zoek een spel…", sx + 30, y, 13f,
                    query ? sw - 60 : sw - 38, query ? ink : soft, bold, false);
            if (query) {
                float cx = sx + sw - 18;
                c.drawCircle(cx, y, 10, fill(button));
                c.save();
                c.rotate(45, cx, y);
                icon(c, "add", cx, y, 15, ink);
                c.restore();
            }
            if (setupVisible) {
                int kind = setupChipKind();
                RectF bar = new RectF(edge, target + 58, w - edge, target + 114);
                int bg = kind == 1 ? (night ? 0xff221c3a : 0xffede9fe) : (night ? 0xff352812 : 0xfffef3c7);
                int st = kind == 1 ? (night ? 0xff6d5bd0 : 0xffc4b5fd) : (night ? 0xffb45309 : GOLD);
                int ac = kind == 1 ? 0xff6d5bd0 : 0xffd97706;
                c.drawRoundRect(bar, 14, 14, fill(bg));
                stroke(c, bar, 14, 1.2f, st);
                RectF med = new RectF(bar.left + 10, bar.centerY() - 18, bar.left + 46, bar.centerY() + 18);
                c.drawRoundRect(med, 10, 10, fill(ac));
                icon(c, kind == 1 ? "box" : "folder", med.centerX(), med.centerY(), 19, WHITE);
                RectF cta = new RectF(bar.right - 88, bar.centerY() - 17, bar.right - 10, bar.centerY() + 17);
                c.drawRoundRect(cta, 10, 10, fill(ac));
                text(c, kind == 1 ? "Inloggen ›" : "Kiezen ›", cta.centerX(), cta.centerY(),
                        12f, 70, WHITE, black, true);
                float textX = med.right + 10;
                float textW = cta.left - textX - 8;
                text(c, kind == 1 ? "Koppel je TorBox-account" : "Kies je ROM-map",
                        textX, bar.centerY() - 8, 13.4f, textW, ink, black, false);
                text(c, kind == 1 ? "Eenmalig koppelen · direct in DuoShop"
                                  : "Mappen per console worden vanzelf gebruikt",
                        textX, bar.centerY() + 8.5f, 11.2f, textW, soft, body, false);
            }
            float metaTop = setupVisible ? target + 122 : target + 58;
            float metaY = metaTop + 19f;
            float filterW = 84;
            float filterLeft = w - edge - filterW;
            float togW = 64;
            float togLeft = filterLeft - 8 - togW;
            String statusMsg = m.banner();
            if (!statusMsg.isEmpty() && togLeft - edge >= 92f) {
                drawCompactStatus(c, new RectF(edge, metaY - 16, togLeft - 8, metaY + 16), statusMsg, false);
            } else {
                int total = m.rows.size();
                String scopeLabel = Systems.entries.containsKey(m.filter) ? Systems.label(m.filter) : v.filterName();
                String infoLine = ("Alles".equals(m.filter) ? "" : scopeLabel + "  ·  ")
                        + String.format(Locale.forLanguageTag("nl-NL"), "%,d", total)
                        + (total == 1 ? " spel" : " spellen")
                        + (m.canLoadMoreBlue() ? " +" : "");
                text(c, infoLine, edge, metaY, 12.8f, Math.max(40f, togLeft - edge - 10), soft, bold, false);
            }
            viewToggle(c, new RectF(togLeft, metaY - 16, togLeft + togW, metaY + 16), v.togglePos(), false);
            boolean filtOn = m.hasActiveSortOrFilter();
            RectF filterPill = new RectF(filterLeft, metaY - 16, w - edge, metaY + 16);
            c.drawRoundRect(filterPill, 10, 10, fill(filtOn ? SEA : surface));
            stroke(c, filterPill, 10, 1f, filtOn ? SEA : border);
            icon(c, "menu", filterPill.left + 15, metaY, 13.5f, filtOn ? WHITE : tint);
            text(c, filtOn ? "Filter •" : "Filter", filterPill.left + 52, metaY, 12.2f, filterW - 28,
                    filtOn ? WHITE : ink, black, true);
            return;
        }
        float y = narrow ? target / 2 : filterY;
        if (narrow || !query)
            brand(c, edge + 5, y, 1);
        float mid = filterX + filterW / 2;
        RectF fBox = new RectF(filterX, filterY - 18, filterX + filterW, filterY + 18);
        c.drawRoundRect(fBox, 12, 12, fill(night ? 0xff1b2438 : WHITE));
        if (night || narrow)
            stroke(c, fBox, 12, 1f, night ? 0xff2b3854 : border);
        if (gamepad) {
            v.keycap(c, "L1", filterX + 22, filterY);
            v.keycap(c, "R1", filterX + filterW - 22, filterY);
        } else {
            icon(c, "grid", filterX + 23, filterY, 17, tint);
            float arrow = filterX + filterW - 23;
            c.save();
            c.rotate(90, arrow, filterY);
            icon(c, "next", arrow, filterY, 16, soft);
            c.restore();
        }
        String filter = Systems.entries.containsKey(m.filter) ? Systems.label(m.filter) : v.filterName();
        text(c, filter, mid, filterY, 15, filterW - 76, ink, black, true);
        if (m.topFocus == 0)
            v.headerFocusRing(c, fBox, 12, narrow && !night);
        // ALWAYS render Search, Raster/Rij toggle, and Filter on Single-Screen Landscape —
        // compact status pill fits cleanly into the middle slot (or bottom bar if narrow)!
        int total = m.rows.size();
        float size = sourceWidth();
        float togRight = w - edge - size - 6;
        float searchW = gamepad ? 52f : 38f;
        boolean showSearch = !narrow && !query && infoX + searchW <= togRight - 60;
        float countLeft = showSearch ? infoX + searchW + 6 : infoX;
        boolean showToggle = togRight - 56 >= countLeft;
        int togFocusIdx = query ? 3 : 2;
        int filtFocusIdx = query ? 4 : 3;
        if (showSearch) {
            RectF sBtn = new RectF(infoX, y - 16, infoX + searchW, y + 16);
            c.drawRoundRect(sBtn, 12, 12, fill(m.topFocus == 1 ? WHITE : (night ? 0xff1b2438 : 0x29ffffff)));
            stroke(c, sBtn, 12, 1f, night ? 0xff2b3854 : 0x55ffffff);
            if (gamepad) {
                v.keycap(c, m.controls.mediaLabel(), infoX + 14.5f, y);
                icon(c, "search", infoX + 38.5f, y, 15f, m.topFocus == 1 ? SEA : WHITE);
            } else {
                icon(c, "search", sBtn.centerX(), y, 16, m.topFocus == 1 ? SEA : WHITE);
            }
            if (m.topFocus == 1)
                v.headerFocusRing(c, sBtn, 12);
        }
        if (showToggle) {
            RectF togR = new RectF(togRight - 56, y - 16, togRight, y + 16);
            viewToggle(c, togR, v.togglePos(), true);
            if (m.topFocus == togFocusIdx)
                v.headerFocusRing(c, togR, 11);
        }
        float countAvail = (showToggle ? togRight - 60 : w - edge - size - 4) - countLeft;
        String statusMsg = m.banner();
        if (!statusMsg.isEmpty() && countAvail >= 82f) {
            drawCompactStatus(c, new RectF(countLeft, y - 16, countLeft + countAvail, y + 16), statusMsg, true);
        } else if (countAvail >= 46) {
            String count = String.format(Locale.forLanguageTag("nl-NL"), "%,d", total)
                    + (total == 1 ? " spel" : " spellen")
                    + (m.canLoadMoreBlue() ? " +" : "");
            if (countAvail < 78)
                count = count.split(" ")[0];
            text(c, count, countLeft + countAvail / 2, y, 13, countAvail - 4,
                    night ? soft : 0xe6ffffff, bold, true);
        }
        RectF filterPill = new RectF(w - edge - size, y - 16, w - edge, y + 16);
        boolean filtOn = m.hasActiveSortOrFilter();
        boolean pillLight = m.topFocus == filtFocusIdx || (filtOn && !night);
        c.drawRoundRect(filterPill, 12, 12, fill(pillLight ? WHITE
                : filtOn ? SEA : (night ? 0xff1b2438 : 0x29ffffff)));
        stroke(c, filterPill, 12, 1f, pillLight ? WHITE : filtOn ? SEA : (night ? 0xff2b3854 : 0x55ffffff));
        if (m.controls.pad)
            v.keycap(c, "L3", w - edge - size * .82f, y);
        else
            icon(c, "menu", w - edge - size * .81f, y, 14.5f, pillLight ? SEA : WHITE);
        text(c, filtOn ? "Filter •" : "Filter", w - edge - size * (m.controls.pad ? .36f : .41f), y, 12.5f,
                size * (m.controls.pad ? .62f : .67f), pillLight ? SEA : WHITE, black, true);
        if (m.topFocus == filtFocusIdx)
            v.headerFocusRing(c, filterPill, 12);
        if (query) {
            RectF qBox = new RectF(queryX, queryY - 17, queryX + queryW, queryY + 17);
            c.drawRoundRect(qBox, 12, 12, fill(night ? 0xff1b2438 : WHITE));
            if (night || narrow)
                stroke(c, qBox, 12, 1f, night ? 0xff2b3854 : border);
            icon(c, "search", queryX + 18, queryY, 16, tint);
            text(c, m.query, queryX + 32, queryY, 13, queryW - 70, ink, bold, false);
            float x = queryX + queryW - 20;
            c.drawCircle(x, queryY, 11, fill(button));
            c.save();
            c.rotate(45, x, queryY);
            icon(c, "add", x, queryY, 17, ink);
            c.restore();
            if (m.topFocus == 1)
                v.headerFocusRing(c, new RectF(queryX, queryY - 17, queryX + queryW - 36, queryY + 17), 12,
                        narrow && !night);
            else if (m.topFocus == 2)
                v.headerFocusRing(c, new RectF(x - 13, queryY - 13, x + 13, queryY + 13), 13,
                        narrow && !night);
        }
    }
    void draw(Canvas c) {
        Main m = v.m;
        c.drawRect(0, 0, w, h, gradient(0, 0, w * .35f, h,
                night ? 0xff090c14 : 0xfff3f0e8,
                night ? 0xff0f1524 : 0xffe9e4d9));
        // Signature retro console top header band with CRT scanlines & Super Famicom stripe
        c.drawRect(0, 0, w, target, gradient(0, 0, w, target,
                night ? 0xff121828 : 0xffe60012,
                night ? 0xff0d1220 : 0xffc8001d));
        scanlines(c, 0, 0, w, target, 3f, 0x16000000);
        famicomStripe(c, 0, target - 2.4f, w, 2.4f);
        header(c);
        if (m.rows.isEmpty())
            v.empty(c);
        if (!scroll && !v.listScroll() && !m.rows.isEmpty()) {
            float slideX = v.pageSlideX();
            int slideAlpha = v.pageSlideAlpha();
            int layer = slideAlpha < 255 ? c.saveLayerAlpha(0, top - 10, w, bottom + 10, slideAlpha) : c.save();
            if (slideX != 0f)
                c.translate(slideX, 0);
            int hotIdx = -1;
            float hotX = 0, hotY = 0;
            int settleIdx = -1;
            float settleX = 0, settleY = 0;
            int pageEnd = Math.min(v.first + v.per(), m.rows.size());
            boolean showHot = (gamepad || m.controls.keys) && m.focus < 0 && m.topFocus < 0;
            if (showHot) {
                for (int i = v.first; i < pageEnd; i++) {
                    if (m.index == i) {
                        hotIdx = i;
                        break;
                    }
                }
            }
            v.advanceCardLift(hotIdx);
            for (int i = v.first; i < pageEnd; i++) {
                int pos = i - v.first;
                float cx = firstX() + (pos % v.cols + .5f) * column;
                float cy = firstY() + (pos / v.cols + .5f) * row;
                if (i == hotIdx) {
                    hotX = cx;
                    hotY = cy;
                    continue;
                }
                if (!list && i == v.prevHotIdx && v.prevLift > 0.01f) {
                    settleIdx = i;
                    settleX = cx;
                    settleY = cy;
                    continue;
                }
                card(c, m.rows.get(i).first(), cx, cy, false, m.rows.get(i).available(),
                        Main.hasDirectOffer(m.rows.get(i)));
            }
            if (settleIdx >= 0) {
                float sLift = 1f + (DeckView.CARD_LIFT - 1f) * v.prevLift;
                c.save();
                c.scale(sLift, sLift, settleX, settleY);
                card(c, m.rows.get(settleIdx).first(), settleX, settleY, false,
                        m.rows.get(settleIdx).available(), Main.hasDirectOffer(m.rows.get(settleIdx)));
                c.restore();
            }
            if (hotIdx >= 0) {
                float lift = !list && Motion.enabled() ? 1f + (DeckView.CARD_LIFT - 1f) * v.activeLift : 1f;
                float targetLift = !list && Motion.enabled() ? DeckView.CARD_LIFT : 1f;
                float r = list ? Math.min(12f, cardH * .22f) : Math.min(12f, Math.min(cardW, cardH) * .12f);
                c.save();
                if (lift != 1f)
                    c.scale(lift, lift, hotX, hotY);
                card(c, m.rows.get(hotIdx).first(), hotX, hotY, true, m.rows.get(hotIdx).available(),
                        Main.hasDirectOffer(m.rows.get(hotIdx)));
                c.restore();
                v.drawAnimatedFocus(c, hotX, hotY, cardW * targetLift, cardH * targetLift, r * targetLift);
            } else {
                v.resetFocusRing();
            }
            c.restoreToCount(layer);
        }
        dock(c);
    }
    final android.util.LruCache<String, StaticLayout> titles = new android.util.LruCache<>(64);
    private StaticLayout title(Game g, int color, float height, float available) {
        String name = displayTitle(g);
        if (name.length() > 13)
            name = name.replaceAll("(?<=[a-z])(?=[A-Z][a-z])", "\u200b");
        String key = color + "/" + (int) height + "/" + (int) available + "/" + name;
        StaticLayout layout = titles.get(key);
        if (layout != null)
            return layout;
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(color);
        t.setTypeface(black);
        float size = Math.min(spacious ? 15.8f : scroll && available >= 130 ? 15.4f : 13.4f, height * .47f);
        do {
            t.setTextSize(size);
            layout = StaticLayout.Builder.obtain(name, 0, name.length(), t, Math.max(1, (int) available))
                             .setIncludePad(false)
                             .setMaxLines(2)
                             .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                             .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                             .setEllipsize(TextUtils.TruncateAt.END)
                             .build();
            if (layout.getHeight() <= height && layout.getEllipsisCount(layout.getLineCount() - 1) == 0)
                break;
            size -= .7f;
        } while (size >= 9.5f);
        titles.put(key, layout);
        return layout;
    }
    String systemLabel(Game g, boolean available, float sub, float space) {
        String system = !available && g.guide && v.m.browser.here()
                ? g.system + " · Titellijst" : Systems.label(g.system);
        if (scroll && g.bytes > 0 && space >= 110) {
            String sz = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
            if (!sz.isEmpty())
                system = system + " · " + sz;
        }
        systemText.setTypeface(bold);
        systemText.setTextSize(sub);
        float measured = systemText.measureText(system);
        if (measured > space * 1.14f)
            return g.system;
        if (measured > space)
            systemText.setTextSize(sub * space / measured);
        return system;
    }
    void card(Canvas c, Game g, float x, float y, boolean hot, boolean available) {
        card(c, g, x, y, hot, available, DownloadMethod.isDirectSource(g));
    }
    void card(Canvas c, Game g, float x, float y, boolean hot, boolean available, boolean direct) {
        if (list) {
            RectF frame = new RectF(x - cardW / 2, y - cardH / 2, x + cardW / 2, y + cardH / 2);
            listCard(c, v.m, g, frame, hot, available, direct);
            return;
        }
        card(c, g, x, y, hot, available, direct, cardW, cardH);
    }
    void card(Canvas c, Game g, float x, float y, boolean hot, boolean available, float a, float b) {
        card(c, g, x, y, hot, available, DownloadMethod.isDirectSource(g), a, b);
    }
    void card(Canvas c, Game g, float x, float y, boolean hot, boolean available, boolean direct, float a, float b) {
        float r = Math.min(12f, Math.min(a, b) * .12f);
        RectF frame = new RectF(x - a / 2, y - b / 2, x + a / 2, y + b / 2);
        if (hot) {
            shadow(c, frame, r, 3.6f, night ? 0x72000000 : 0x380f172a);
        } else {
            // Hard retro cartridge bevel ledge underneath card
            c.drawRoundRect(frame.left, frame.top + 2.5f, frame.right, frame.bottom + 2.5f,
                    r, r, fill(night ? 0xff05070c : 0xffcbc4b4));
            RectF rim = new RectF(frame);
            rim.inset(-1, -1);
            c.drawRoundRect(rim, r + 1, r + 1, fill(border));
        }
        int tone = accent(g), bg = hot ? mix(surface, tint, night ? .09f : .04f) : surface;
        float labelH = scroll ? Math.min(58, b * .31f) : Math.min(spacious ? 54 : 46, b * .44f);
        RectF picture = new RectF(frame.left, frame.top, frame.right, frame.bottom - labelH);
        c.drawRoundRect(frame, r, r, fill(bg));
        c.save();
        Path clip = new Path();
        clip.addRoundRect(frame, r, r, Path.Direction.CW);
        c.clipPath(clip);
        Bitmap cover = Media.get(g);
        int coverAlpha = cover == null ? 255 : Media.alpha(g);
        boolean coverLoading = cover == null && Media.loading(g);
        if (coverAlpha < 255 || coverLoading)
            v.needsFrame = true;
        drawArt(c, cover, Media.ambient(g), g.system, picture,
                scroll ? .042f : .052f, coverAlpha, coverLoading, true);
        c.drawRect(frame.left, picture.bottom, frame.right, picture.bottom + 1f, fill(border));
        c.restore();
        float sub = scroll ? 11.2f : a >= 132 ? 10.6f : spacious ? 11.0f : labelH >= 44 ? 9.6f : 8.8f;
        float padL = 8f;
        StaticLayout lines = title(g, ink, labelH - sub - 7, a - padL * 2);
        c.save();
        c.translate(frame.left + padL, picture.bottom + (labelH - sub - 5 - lines.getHeight()) / 2);
        lines.draw(c);
        c.restore();
        String sz = (scroll || a >= 128) && g.bytes > 0 ? Main.size(g.bytes).replaceFirst("^[\\s·]+", "") : "";
        float subY = frame.bottom - sub / 2 - (spacious ? 7 : 4.5f);
        String sysOnly = !available && g.guide && v.m.browser.here()
                ? g.system + " · Lijst" : Systems.label(g.system);
        android.text.TextPaint sp = null;
        float szW = 0f;
        if (!sz.isEmpty()) {
            sp = new android.text.TextPaint(1);
            sp.setTypeface(black);
            sp.setTextSize(sub - .6f);
            sp.setColor(tint);
            sp.setTextAlign(Paint.Align.RIGHT);
            szW = sp.measureText(sz) + 6f;
        }
        float sysMaxW = sz.isEmpty() ? a - padL * 2 : Math.max(24f, a - padL * 2 - szW);
        text(c, sysOnly, frame.left + padL, subY, sub, sysMaxW, hot ? tint : soft, bold, false);
        if (sp != null)
            c.drawText(sz, frame.right - padL, subY - (sp.ascent() + sp.descent()) * .5f, sp);
        boolean star = v.m.stars.contains(g.key());
        float tagEnd = frame.left + 4f;
        float tagH = scroll ? 17.5f : Math.min(15.5f, a * .16f);
        if (cover != null && a >= 76 && !Systems.entries.containsKey(v.m.filter))
            tagEnd += consoleTag(c, g.system, frame.left + 4, frame.top + 4, tagH) + 3.5f;
        if (direct && a >= 76 && tagEnd + tagH < frame.right - (star ? 26f : 8f)) {
            RectF zap = new RectF(tagEnd, frame.top + 4f, tagEnd + tagH, frame.top + 4f + tagH);
            c.drawRoundRect(zap, tagH / 2f, tagH / 2f, fill(0xe60d9488));
            stroke(c, zap, tagH / 2f, .8f, 0x88ffffff);
            boltIcon(c, zap.centerX(), zap.centerY(), tagH * .64f, WHITE);
        }
        if (g.blue != null && !g.blue.score.isEmpty() && picture.height() >= 48 && a >= 82)
            scoreChip(c, g.blue.score, frame.right - 5, picture.bottom - 5,
                    scroll ? 17f : Math.min(15.5f, a * .14f));
        float br = Math.min(8.4f, Math.max(6.8f, a * .068f));
        float badgeInset = br + 4.6f;
        if (v.m.isOwned(g)) {
            float px = frame.left + badgeInset, py = picture.bottom - badgeInset;
            c.drawCircle(px, py + 1.1f, br + .2f, fill(0x48000000));
            c.drawCircle(px, py, br, fill(WHITE));
            c.drawCircle(px, py, br - 1.35f, fill(OK));
            icon(c, "check", px, py, br * 1.28f, WHITE);
        }
        if (star) {
            float hx = frame.right - badgeInset, hy = frame.top + badgeInset;
            c.drawCircle(hx, hy + 1.1f, br + .2f, fill(0x52000000));
            c.drawCircle(hx, hy, br, fill(WHITE));
            c.drawCircle(hx, hy, br - 1.35f, fill(0xffe11d48));
            icon(c, "liked", hx, hy + .35f, br * 1.14f, WHITE);
        }
    }
    void arrow(Canvas c, boolean right) {
        boolean enabled = right ? v.page() + 1 < pages() || v.m.canLoadMoreBlue() : v.page() > 0;
        float x = Math.max(15f, edge * .5f);
        float y = (top + bottom) * .5f;
        if (right)
            x = w - x;
        int color = enabled ? tint : night ? 0xff495670 : 0xffb8b1a3;
        if (gamepad) {
            int layer = !enabled ? c.saveLayerAlpha(x - 18, y - 24, x + 18, y + 26, 110) : c.save();
            v.keycap(c, right ? "R2" : "L2", x, y - 4f);
            c.save();
            if (!right)
                c.rotate(180, x, y + 14f);
            icon(c, "next", x, y + 14f, 11f, color);
            c.restore();
            c.restoreToCount(layer);
            return;
        }
        c.drawCircle(x, y, 14, fill(surface));
        stroke(c, new RectF(x - 14, y - 14, x + 14, y + 14), 14, 1f, border);
        c.save();
        if (!right)
            c.rotate(180, x, y);
        icon(c, "next", x, y, 14, color);
        c.restore();
    }
    void hint(Canvas c, String key, String label, float x, float y, int color) {
        c.drawCircle(x, y, 8.8f, fill(color));
        text(c, key, x, y - .3f, 8.8f, 15, WHITE, Scene.pixel, true);
        text(c, label, x + 14, y, 11.6f, 97, ink, bold, false);
    }
    void dock(Canvas c) {
        Main m = v.m;
        int pages = pages();
        float stripY = (bottom + navY - 29) / 2;
        // On narrow single-screen landscape where the top header slot is too tight for a status pill,
        // display the compact status/download pill cleanly in the bottom strip without hiding header controls.
        float sw = sourceWidth();
        float togRight = w - edge - sw - 6;
        float searchW = gamepad ? 52f : 38f;
        boolean showSearch = !narrow && m.query.isEmpty() && infoX + searchW <= togRight - 60;
        float countLeft = showSearch ? infoX + searchW + 6 : infoX;
        boolean showToggle = togRight - 56 >= countLeft;
        float countAvail = (showToggle ? togRight - 60 : w - edge - sw - 4) - countLeft;
        String narrowStatus = !scroll && countAvail < 82f ? m.banner() : "";
        boolean tight = gamepad && (narrow || w < 610) && (pages > 1 || !narrowStatus.isEmpty());
        float indent = tight ? Math.max(edge + 8, 56) : edge + 8;
        if (!scroll && !v.listScroll() && !m.rows.isEmpty() && (pages > 1 || m.canLoadMoreBlue())) {
            arrow(c, false);
            arrow(c, true);
        }
        if (!narrowStatus.isEmpty()) {
            float maxMid = tight ? Math.max(88f, w - (indent + 74f) * 2f) : Math.min(240f, w * .46f);
            float pw = Math.min(240f, Math.min(w * .46f, maxMid));
            if (pw >= 88f)
                drawCompactStatus(c, new RectF(w / 2 - pw / 2, stripY - 13, w / 2 + pw / 2, stripY + 13),
                        narrowStatus, false);
        } else if (pages > 1) {
            int span = Math.min(pages, 7);
            int pos = v.page() - Math.max(0, Math.min(pages - span, v.page() - 3));
            String pageText = (!scroll
                    ? String.format(Locale.forLanguageTag("nl-NL"), "%,d", m.rows.size())
                            + (m.rows.size() == 1 ? " spel  ·  " : " spellen  ·  ")
                    : "")
                    + (v.page() + 1) + " / " + pages + (m.canLoadMoreBlue() ? " +" : "");
            if (narrow || (gamepad && w < 610))
                text(c, pageText, w / 2, stripY, 11.5f, 136, soft, black, true);
            else {
                text(c, pageText, w / 2 + 82, stripY, 11.5f, 146, soft, black, true);
                float x = w / 2 - 5 * span - 42;
                for (int i = 0; i < span; i++) {
                    if (i == pos) {
                        pill(c, x - 2, stripY - 2.4f, 16, 4.8f, 3, tint);
                        x += 12;
                    } else
                        c.drawCircle(x, stripY, 2.25f, fill(night ? 0xff495670 : 0xffbdb7aa));
                    x += 10;
                }
            }
        }
        if (gamepad) {
            boolean favorite = m.game() != null && m.stars.contains(m.game().key());
            String action = m.focus >= 0 && !tight ? v.names[m.focus]
                    : m.rows.isEmpty() || m.focus >= 0 ? "Kiezen" : "Open";
            hint(c, "A", action, indent, stripY, SEA);
            if (navR3W <= 0f && !tight && w >= 610)
                hint(c, "R3", m.focus >= 0 ? (v.listScroll() ? "Lijst" : "Spellen") : "Menu",
                        indent + 78, stripY, 0xff2563eb);
            if (!m.rows.isEmpty())
                hint(c, m.controls.favLabel(), favorite ? tight ? "Wis hart" : "Verwijder hartje" : "Favoriet",
                        tight ? w - indent - 54 : w - edge - 105, stripY, 0xffe11d48);
        }
        if (scroll) {
            RectF dock = new RectF(0, h - 82, w, h);
            c.drawRect(dock, fill(surface));
            c.drawRect(0, h - 82, w, h - 81, fill(border));
            for (int i = 0; i < v.tools.length; i++) {
                boolean hot = m.focus == i;
                boolean activeSection = i == 0 && m.filter.equals("Alles") && m.query.isEmpty()
                        || i == 1 && Systems.entries.containsKey(m.filter)
                        || i == 3 && m.filter.equals("★");
                float x = navEdge + navStep * (i + .5f);
                float iconY = h - 52, labelY = h - 20;
                if (hot || activeSection) {
                    RectF ind = new RectF(x - 24, iconY - 15, x + 24, iconY + 15);
                    c.drawRoundRect(ind, 15, 15, fill(hot ? SEA : (night ? 0xff36141e : 0xfffde8ea)));
                    if (hot) {
                        RectF rim = new RectF(ind);
                        rim.inset(-1.8f, -1.8f);
                        stroke(c, rim, 16.8f, 1.8f, night ? WHITE : SEA);
                    }
                }
                int iconFg = hot ? WHITE : activeSection ? tint : soft;
                int labelFg = hot ? (night ? WHITE : SEA) : activeSection ? tint : soft;
                icon(c, v.tools[i], x, iconY, 22f, iconFg);
                if (i == 4 && m.hasActiveDownload())
                    c.drawCircle(x + 13, iconY - 10, 4.5f, fill(GOLD));
                text(c, v.names[i], x, labelY, 10.4f, navStep - 3,
                        labelFg, hot || activeSection ? black : bold, true);
            }
            return;
        }
        float dockTabsEnd = navEdge + navStep * v.tools.length;
        RectF dock = new RectF(navEdge, navY - 30, dockTabsEnd + navR3W, navY + 30);
        shadow(c, dock, 16, 2.5f, night ? 0x65000000 : 0x1e0f172a);
        c.drawRoundRect(dock, 16, 16, fill(surface));
        stroke(c, dock, 16, 1f, border);
        for (int i = 0; i < v.tools.length; i++) {
            boolean hot = m.focus == i;
            boolean activeSection = i == 0 && m.filter.equals("Alles") && m.query.isEmpty()
                    || i == 1 && Systems.entries.containsKey(m.filter)
                    || i == 3 && m.filter.equals("★");
            float x = navEdge + navStep * (i + .5f);
            if (hot || activeSection) {
                RectF ind = new RectF(x - 23, navY - 22, x + 23, navY + 4);
                c.drawRoundRect(ind, 13, 13, fill(hot ? SEA : (night ? 0xff36141e : 0xfffde8ea)));
                if (hot) {
                    RectF rim = new RectF(ind);
                    rim.inset(-1.8f, -1.8f);
                    stroke(c, rim, 14.8f, 1.8f, night ? WHITE : SEA);
                }
            }
            int iconFg = hot ? WHITE : activeSection ? tint : soft;
            int labelFg = hot ? (night ? WHITE : SEA) : activeSection ? tint : soft;
            icon(c, v.tools[i], x, navY - 9, 21, iconFg);
            if (i == 4 && m.hasActiveDownload())
                c.drawCircle(x + 12, navY - 17, 4.5f, fill(GOLD));
            text(c, v.names[i], x, navY + 15, 10.4f, navStep - 3,
                    labelFg, hot || activeSection ? black : bold, true);
        }
        if (navR3W > 0f)
            v.drawDockR3(c, dockTabsEnd, dockTabsEnd + navR3W, navY);
    }
}
