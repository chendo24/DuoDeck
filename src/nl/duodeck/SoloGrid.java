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
    float infoX, queryX, queryY, queryW, navEdge, navStep, navY;
    boolean narrow, scroll, gamepad, spacious;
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
    void measure(int width, int height) {
        float density = v.getResources().getDisplayMetrics().density;
        float unit = Math.min(width / 378f, height / (width > height * 1.53f ? 380f : 420f));
        v.scale = Math.min(unit, density * 1.6f);
        v.width = w = width / v.scale;
        v.height = h = height / v.scale;
        gamepad = v.m.controls.pad;
        narrow = w < 506;
        scroll = !gamepad && height > width * 1.04f;
        target = Math.max(48, 48 * density / v.scale);
        top = scroll ? Math.max(126, target + 78) : narrow ? Math.max(103, target * 2 + 5) : Math.max(55, target + 4);
        bottom = h - (scroll ? 76 : narrow ? 111 : gamepad ? 93 : 82);
        spacious = narrow && shortShelf(width, height);
        v.cols = scroll ? (w >= 540 ? 3 : 2) : spacious ? 2 : Math.max(3, Math.min(9, Math.round((w - 24) / 107)));
        v.lines = spacious ? 3 : Math.max(2, Math.min(8, Math.round((bottom - top) / 112)));
        edge = scroll ? Math.min(w * .026f, 12) : Math.min(w * .028f, 20);
        column = (w - edge * 2) / v.cols;
        row = (bottom - top) / v.lines;
        if (scroll) {
            row = spacious ? Math.min(column * 1.18f, (bottom - top) / 3f)
                    : Math.min(column * 1.24f, Math.min(224f, (bottom - top) / 2f));
            v.lines = Math.max(2, (int) ((bottom - top) / row));
            cardW = column - 14;
            cardH = row - 14;
        } else {
            cardW = Math.min(column - 14, row * 1.14f);
            cardH = Math.min(row - 14, column * 1.12f);
        }
        headerSize();
        navStep = Math.min(gamepad ? 94 : 100, (w - (narrow ? 18 : Math.max(117, target * 2))) / 5);
        navEdge = (w - navStep * 5) / 2;
        navY = h - 35;
    }
    void headerSize() {
        filterW = narrow ? (v.m.query.isEmpty() ? w - edge * 2 : w * .51f) : Math.min(w * .363f, 237);
        filterX = narrow ? edge : (w - filterW) / 2;
        filterY = narrow ? top - target * .5f - 3 : top / 2;
        infoX = narrow ? 138 : filterX + filterW + 9;
        queryX = narrow ? filterX + filterW + 7 : edge;
        queryY = filterY;
        queryW = narrow ? w - edge - queryX : filterX - edge - 8;
    }
    int pages() {
        return scroll ? 1 : Math.max(1, (v.m.rows.size() + v.per() - 1) / v.per());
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
            float srcW = Math.min(88, sourceWidth());
            float brandEnd = Math.min(132, w * .34f);
            v.gridHit(0, 0, brandEnd, target, "DuoDeck · Naar Home", m::goHome);
            v.hasBanner = !m.banner().isEmpty();
            if (v.hasBanner) {
                v.gridHit(brandEnd, 0, w - brandEnd, target, "Status · " + m.banner(), m::statusMenu);
            } else {
                float sx = brandEnd + 4, sw = w - edge - srcW - 6 - sx;
                if (query) {
                    v.gridHit(sx, 0, Math.max(36, sw - 34), target, "Zoeken · " + m.query, m::search);
                    v.gridHit(sx + sw - 34, 0, 34, target, "Zoekopdracht wissen", () -> {
                        m.focus = -1;
                        m.back();
                    });
                } else {
                    v.gridHit(sx, 0, sw, target, "Zoeken", m::search);
                }
                v.gridHit(w - edge - srcW, 0, srcW + edge, target, "Bronnen beheren", m::sourcesMenu);
            }
            if (chipBar == null)
                chipBar = new ChipBar(v.getContext(), m);
            if (chipBar.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup) chipBar.getParent()).removeView(chipBar);
            android.widget.FrameLayout.LayoutParams cp = new android.widget.FrameLayout.LayoutParams(
                    v.oldW, Math.round(46 * v.scale));
            cp.topMargin = Math.round((target + 2) * v.scale);
            v.addView(chipBar, cp);
            chipBar.sync();
            float metaY = target + 48;
            float metaH = Math.max(24, top - metaY);
            v.gridHit(w - 110, metaY, 110, metaH, "Filter · " + v.filterName(), m::filterMenu);
        } else {
            if (narrow || !query)
                v.gridHit(0, 0, narrow ? infoX : Math.min(132, filterX), target, "DuoDeck · Naar Home", m::goHome);
            if (gamepad) {
                v.gridHit(filterX, filterY - 24, 48, 48, "Vorig systeem", () -> m.shift(-1));
                v.gridHit(filterX + 48, filterY - 24, filterW - 96, 48, v.filterName(), m::filterMenu);
                v.gridHit(filterX + filterW - 48, filterY - 24, 48, 48, "Volgend systeem", () -> m.shift(1));
            } else
                v.gridHit(filterX, filterY - target / 2, filterW, target,
                        "Filter · " + v.filterName(), m::filterMenu);
            v.hasBanner = !m.banner().isEmpty();
            if (v.hasBanner)
                v.gridHit(infoX, 0, w - infoX, target, "Status · " + m.banner(), m::statusMenu);
            else
                v.gridHit(w - edge - sourceWidth(), 0, sourceWidth() + edge, target,
                        "Bronnen beheren", m::sourcesMenu);
            if (query) {
                v.gridHit(queryX, queryY - target / 2, queryW - target, target, "Zoeken · " + m.query, m::search);
                v.gridHit(queryX + queryW - target, queryY - target / 2, target, target, "Zoekopdracht wissen", () -> {
                    m.focus = -1;
                    m.back();
                });
            } else if (!narrow && !v.hasBanner) {
                float sx = filterX - 46;
                if (sx >= edge + 118)
                    v.gridHit(sx, 0, 40, target, "Zoeken", m::search);
            }
        }
        if (m.rows.isEmpty())
            v.gridHit(0, top, w, bottom - top, "Bronnen of zoeken", m::emptyAction);
        if (scroll && !m.rows.isEmpty()) {
            if (phone == null)
                phone = new TouchShelf(this);
            phone.attach();
        } else {
            for (int i = v.first; i < Math.min(v.first + v.per(), m.rows.size()); i++) {
                int p = i - v.first;
                v.tile(i, firstX() + p % v.cols * column, firstY() + p / v.cols * row, column, row);
            }
        }
        for (int i = 0; i < 5; i++) {
            int action = i;
            v.gridHit(navEdge + i * navStep, navY - 28, navStep, 56, v.names[i], () -> m.tool(action));
        }
        if (pages() > 1) {
            float y = narrow ? bottom - 2 : navY - 28;
            float b = narrow ? 48 : 56;
            float a = narrow ? 75 : navEdge;
            if (v.page() > 0)
                v.gridHit(0, y, a, b, "Vorige pagina", () -> m.pageBy(-1));
            if (v.page() + 1 < pages() || m.canLoadMoreBlue())
                v.gridHit(w - a, y, a, b, "Volgende pagina", () -> m.pageBy(1));
        }
    }
    static void brand(Canvas c, float x, float y, float s) {
        c.save();
        c.translate(x, y);
        c.scale(s, s);
        pill(c, 0, -12, 24, 11, 4, SEA);
        pill(c, 0, 1, 24, 11, 4, night ? 0xff3b4c68 : NAVY);
        pill(c, 4, -9, 14, 4, 2, WHITE);
        c.drawCircle(18, 6.5f, 2, fill(0xffffb020));
        text(c, "DuoDeck", 31, 0, 21, 94, ink, display, false);
        c.restore();
    }
    float sourceWidth() {
        return Math.min(w - edge - infoX - 56, 93);
    }
    void header(Canvas c) {
        Main m = v.m;
        boolean query = !m.query.isEmpty();
        if (scroll) {
            float y = target / 2;
            brand(c, edge + 2, y, .92f);
            float srcW = Math.min(88, sourceWidth());
            float brandEnd = Math.min(132, w * .34f);
            if (v.hasBanner) {
                boolean err = m.job == null && !m.errors.isEmpty() && m.notice.isEmpty();
                int col = err ? night ? 0xfffcd34d : 0xff92400e : tint;
                RectF sBox = new RectF(brandEnd, y - 18, w - edge, y + 18);
                c.drawRoundRect(sBox, 18, 18, fill(err ? night ? 0xff42281a : 0xfffff4d7 : surface));
                stroke(c, sBox, 18, 1f, err ? night ? 0xffb45309 : GOLD : border);
                icon(c, m.job == null ? "info" : "download", brandEnd + 18, y, 16, col);
                String message = m.banner();
                if (message.startsWith("↓"))
                    message = message.substring(1).trim();
                text(c, message, brandEnd + 33, Transfer.current == null ? y : y - 4, 11.5f,
                        sBox.width() - 42, ink, bold, false);
                if (Transfer.current != null) {
                    pill(c, brandEnd + 33, y + 8, sBox.width() - 48, 3, 2, button);
                    pill(c, brandEnd + 33, y + 8, (sBox.width() - 48) * Transfer.current.progress / 100f, 3, 2, tint);
                }
            } else {
                float sx = brandEnd + 4, sw = w - edge - srcW - 6 - sx;
                RectF qBox = new RectF(sx, y - 18, sx + sw, y + 18);
                c.drawRoundRect(qBox, 18, 18, fill(surface));
                stroke(c, qBox, 18, 1f, query ? tint : border);
                icon(c, "search", sx + 16, y, 15, tint);
                text(c, query ? m.query : "Zoeken", sx + 29, y, 12.5f,
                        query ? sw - 60 : sw - 36, query ? ink : soft, bold, false);
                if (query) {
                    float cx = sx + sw - 18;
                    c.drawCircle(cx, y, 10, fill(button));
                    c.save();
                    c.rotate(45, cx, y);
                    icon(c, "add", cx, y, 15, ink);
                    c.restore();
                }
                v.sourcePill(c, w - edge - srcW / 2, y, srcW);
            }
            // Context line right below ChipBar
            float metaY = (target + 48 + top) / 2;
            int total = m.rows.size();
            String scopeLabel = Systems.entries.containsKey(m.filter) ? Systems.label(m.filter) : v.filterName();
            String infoLine = scopeLabel + "  ·  "
                    + String.format(Locale.forLanguageTag("nl-NL"), "%,d", total)
                    + (total == 1 ? " spel" : " spellen")
                    + (m.canLoadMoreBlue() ? " +" : "");
            text(c, infoLine, edge + 4, metaY, 12, w - edge * 2 - 74, soft, bold, false);
            text(c, "Filter ▾", w - edge - 30, metaY, 12, 60, tint, black, true);
            return;
        }
        float y = narrow ? target / 2 : filterY;
        if (narrow || !query)
            brand(c, edge + 5, y, 1);
        float mid = filterX + filterW / 2;
        RectF fBox = new RectF(filterX, filterY - 19, filterX + filterW, filterY + 19);
        shadow(c, fBox, 19, 1.4f, night ? 0x45000000 : 0x161c2434);
        c.drawRoundRect(fBox, 19, 19, fill(surface));
        stroke(c, fBox, 19, 1f, border);
        if (gamepad) {
            v.keycap(c, "L", filterX + 22, filterY);
            v.keycap(c, "R", filterX + filterW - 22, filterY);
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
        float available = w - edge - infoX;
        if (v.hasBanner) {
            boolean err = m.job == null && !m.errors.isEmpty() && m.notice.isEmpty();
            int col = err ? night ? 0xfffcd34d : 0xff92400e : tint;
            RectF sBox = new RectF(infoX, y - 18, infoX + available, y + 18);
            c.drawRoundRect(sBox, 18, 18, fill(err ? night ? 0xff42281a : 0xfffff4d7 : surface));
            stroke(c, sBox, 18, 1f, err ? night ? 0xffb45309 : GOLD : border);
            icon(c, m.job == null ? "info" : "download", infoX + 18, y, 17, col);
            String message = m.banner();
            if (message.startsWith("↓"))
                message = message.substring(1).trim();
            text(c, message, infoX + 33, Transfer.current == null ? y : y - 4, 12, available - 42, ink,
                    bold, false);
            if (Transfer.current != null) {
                pill(c, infoX + 33, y + 8, available - 48, 3, 2, button);
                pill(c, infoX + 33, y + 8, (available - 48) * Transfer.current.progress / 100f, 3, 2, tint);
            }
        } else {
            int total = m.rows.size();
            float size = sourceWidth();
            String count = String.format(Locale.forLanguageTag("nl-NL"), "%,d", total)
                    + (total == 1 ? " spel" : " spellen")
                    + (m.canLoadMoreBlue() ? " +" : "");
            if (available - size < 74)
                count = count.split(" ")[0];
            text(c, count, infoX + (available - size) / 2, y, 13, available - size - 4, soft, bold, true);
            v.sourcePill(c, w - edge - size / 2, y, size);
        }
        if (query) {
            RectF qBox = new RectF(queryX, queryY - 18, queryX + queryW, queryY + 18);
            c.drawRoundRect(qBox, 18, 18, fill(surface));
            stroke(c, qBox, 18, 1f, border);
            icon(c, "search", queryX + 18, queryY, 16, tint);
            text(c, m.query, queryX + 32, queryY, 13, queryW - 70, ink, bold, false);
            float x = queryX + queryW - 20;
            c.drawCircle(x, queryY, 11, fill(button));
            c.save();
            c.rotate(45, x, queryY);
            icon(c, "add", x, queryY, 17, ink);
            c.restore();
        } else if (!narrow && !v.hasBanner) {
            float sx = filterX - 46;
            if (sx >= edge + 118) {
                RectF sBtn = new RectF(sx, filterY - 18, sx + 38, filterY + 18);
                c.drawRoundRect(sBtn, 18, 18, fill(surface));
                stroke(c, sBtn, 18, 1f, border);
                icon(c, "search", sBtn.centerX(), filterY, 16, tint);
            }
        }
    }
    void draw(Canvas c) {
        Main m = v.m;
        c.drawRect(0, 0, w, h, gradient(0, 0, w * .45f, h,
                night ? 0xff0e121b : 0xfff5f3ee,
                night ? 0xff141926 : 0xffeae7df));
        c.drawCircle(w * .9f, -h * .44f, h * .94f, fill(night ? 0x09ff4554 : 0x10d91e2a));
        c.drawCircle(0, h + 45, Math.min(h, w) * .54f, fill(night ? 0x083b82f6 : 0x55ffffff));
        Paint dots = fill(night ? 0x109ea9bf : 0x0b1c2434);
        for (int y = 6; y < h; y += 11)
            for (int x = 5; x < w; x += 11) c.drawCircle(x, y, .72f, dots);
        header(c);
        if (m.rows.isEmpty())
            v.empty(c);
        for (int i = v.first; !scroll && i < Math.min(v.first + v.per(), m.rows.size()); i++) {
            int pos = i - v.first;
            card(c, m.rows.get(i).first(), firstX() + (pos % v.cols + .5f) * column,
                    firstY() + (pos / v.cols + .5f) * row,
                    (gamepad || m.controls.keys) && m.focus < 0 && m.index == i,
                    m.rows.get(i).available());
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
                             .setAlignment(Layout.Alignment.ALIGN_CENTER)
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
        float a = cardW, b = cardH, r = Math.min(a, b) * .17f;
        RectF frame = new RectF(x - a / 2, y - b / 2, x + a / 2, y + b / 2);
        if (hot)
            v.ring(c, frame, r);
        else {
            shadow(c, frame, r, 2.2f, night ? 0x60000000 : 0x241c2434);
            RectF rim = new RectF(frame);
            rim.inset(-1, -1);
            c.drawRoundRect(rim, r + 1, r + 1, fill(border));
        }
        int tone = accent(g), bg = hot ? mix(surface, tint, night ? .08f : .035f) : surface;
        float labelH = scroll ? Math.min(58, b * .31f) : Math.min(spacious ? 54 : 46, b * .51f);
        RectF picture = new RectF(frame.left, frame.top, frame.right, frame.bottom - labelH);
        c.drawRoundRect(frame, r, r, fill(bg));
        c.save();
        Path clip = new Path();
        clip.addRoundRect(frame, r, r, Path.Direction.CW);
        c.clipPath(clip);
        // Subtle recessed shelf bay tinted in the console's signature hardware color.
        c.drawRect(picture, gradient(frame.left, frame.top, frame.right, picture.bottom,
                mix(surface, tone, night ? .22f : .14f),
                mix(panel, tone, night ? .16f : .10f)));
        Bitmap cover = Media.get(g);
        if (cover != null) {
            RectF inner = new RectF(picture);
            inner.inset(Math.max(4, a * .06f), Math.max(3, picture.height() * .05f));
            RectF photo = fit(cover, inner);
            shadow(c, photo, 4, 2f, night ? 0x70000000 : 0x3a1c2434);
            c.drawBitmap(cover, null, photo, cover.getWidth() < 90 ? pixel : bitmapPaint);
        } else {
            cartridge(c, g.system, x, picture.centerY(), Math.min(36, picture.height() * .74f));
        }
        c.drawRect(frame.left, picture.bottom, frame.right, picture.bottom + 1f, fill(border));
        c.restore();
        float sub = scroll ? 11.5f : spacious ? 11.4f : labelH >= 44 ? 9.8f : 9;
        StaticLayout lines = title(g, ink, labelH - sub - 6, a - 12);
        c.save();
        c.translate(x - lines.getWidth() / 2f, picture.bottom + (labelH - sub - 4 - lines.getHeight()) / 2);
        lines.draw(c);
        c.restore();
        String system = systemLabel(g, available, sub, a - (spacious ? 26 : 8));
        text(c, system, x, frame.bottom - sub / 2 - (spacious ? 7 : 4), systemText.getTextSize(), a - 6,
                hot ? tint : soft, bold, true);
        boolean star = v.m.stars.contains(g.key());
        if (cover != null && a >= 76 && !Systems.entries.containsKey(v.m.filter))
            consoleTag(c, g.system, frame.left + 4, frame.top + 4,
                    scroll ? 18 : Math.min(16, a * .16f));
        if (g.blue != null && !g.blue.score.isEmpty() && picture.height() >= 48 && a >= 82)
            scoreChip(c, g.blue.score, frame.right - 4, picture.bottom - 4,
                    scroll ? 17.5f : Math.min(15.5f, a * .14f));
        if (hot && !star) {
            spark(c, frame.right - 1, frame.top + 1, 7.2f, night ? 0xffffd166 : GOLD);
            spark(c, frame.right - 9, frame.top - 4, 3.6f, WHITE);
        }
        if (v.m.local.contains(g.key())) {
            float px = frame.left + 12, py = picture.bottom - 12;
            c.drawCircle(px, py, 9f, fill(WHITE));
            c.drawCircle(px, py, 7.6f, fill(OK));
            icon(c, "check", px, py, 11.5f, WHITE);
        }
        if (star) {
            c.drawCircle(frame.right - 5, frame.top + 5, 9.2f, fill(WHITE));
            icon(c, "liked", frame.right - 5, frame.top + 5, 11.5f, 0xffe11d48);
        }
    }
    void arrow(Canvas c, boolean right) {
        boolean enabled = right ? v.page() + 1 < pages() || v.m.canLoadMoreBlue() : v.page() > 0;
        float x = narrow ? 38 : navEdge / 2, y = narrow ? (bottom + navY - 29) / 2 : navY;
        if (right)
            x = w - x;
        float dx = right ? 1 : -1;
        int color = enabled ? tint : night ? 0xff495670 : 0xffb8b1a3;
        if (gamepad && (narrow || navEdge > 84)) {
            v.keycap(c, right ? "R2" : "L2", x - dx * 10, y);
            x += dx * 13;
        }
        if (enabled) {
            c.drawCircle(x, y, gamepad ? 11 : 18, fill(surface));
            if (!gamepad)
                stroke(c, new RectF(x - 18, y - 18, x + 18, y + 18), 18, 1f, border);
        }
        c.save();
        if (!right)
            c.rotate(180, x, y);
        icon(c, "next", x, y, gamepad ? 16 : 20, color);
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
        if (pages > 1) {
            arrow(c, false);
            arrow(c, true);
            int span = Math.min(pages, 7);
            int pos = v.page() - Math.max(0, Math.min(pages - span, v.page() - 3));
            float y = (bottom + navY - 29) / 2;
            String pageText = (v.page() + 1) + " / " + pages + (m.canLoadMoreBlue() ? " +" : "");
            if (v.hasBanner || narrow)
                text(c, pageText, w / 2, y, 11.5f, 92, soft, black, true);
            else {
                text(c, pageText, w / 2 + 60, y, 11.5f, 76, soft, black, true);
                float x = w / 2 - 5 * span - 25;
                for (int i = 0; i < span; i++) {
                    if (i == pos) {
                        pill(c, x - 2, y - 2.4f, 16, 4.8f, 3, tint);
                        x += 12;
                    } else
                        c.drawCircle(x, y, 2.25f, fill(night ? 0xff495670 : 0xffbdb7aa));
                    x += 10;
                }
            }
        }
        if (gamepad) {
            float y = (bottom + navY - 29) / 2;
            boolean favorite = m.game() != null && m.stars.contains(m.game().key());
            boolean tight = narrow && pages > 1;
            String action = m.focus >= 0 && !tight ? v.names[m.focus]
                    : m.rows.isEmpty() || m.focus >= 0 ? "Kiezen" : "Open";
            float indent = tight ? 83 : edge + 8;
            hint(c, "A", action, indent, y, SEA);
            if (!m.rows.isEmpty())
                hint(c, "Y", favorite ? tight ? "Wis hart" : "Verwijder hartje" : "Favoriet",
                        tight ? w - indent - 50 : w - edge - 105, y, 0xffe11d48);
        }
        RectF dock = new RectF(navEdge, navY - 27, w - navEdge, navY + 27);
        shadow(c, dock, 24, 2.5f, night ? 0x55000000 : 0x221c2434);
        c.drawRoundRect(dock, 24, 24, fill(surface));
        stroke(c, dock, 24, 1f, border);
        for (int i = 0; i < 5; i++) {
            boolean hot = m.focus == i;
            boolean activeSection = i == 0 && m.filter.equals("Alles") && m.query.isEmpty()
                    || i == 1 && Systems.entries.containsKey(m.filter)
                    || i == 2 && m.filter.equals("★");
            float x = navEdge + navStep * (i + .5f), y = navY - 7;
            int color = night && i == 4 ? 0xff4f6282 : v.colors[i];
            if (hot) {
                pill(c, x - navStep / 2 + 1, navY - 26, navStep - 2, 52, 23, SEA);
                pill(c, x - navStep / 2 + 3.5f, navY - 23.5f, navStep - 7, 47, 20,
                        mix(surface, tint, night ? .20f : .08f));
            }
            c.drawCircle(x, y + 1, 14, fill(mix(color, NAVY, .23f)));
            c.drawCircle(x, y - 1, 14, gradient(x, y - 14, x, y + 14, mix(color, WHITE, .14f), color));
            icon(c, v.tools[i], x, y - 1, 16, WHITE);
            if (i == 3 && m.job != null)
                c.drawCircle(x + 12, y - 11, 5, fill(GOLD));
            text(c, v.names[i], x, navY + 15, 11, navStep - 5,
                    hot || activeSection ? tint : ink, hot || activeSection ? black : bold, true);
            if (activeSection && !hot)
                pill(c, x - 11, navY + 23, 22, 2.5f, 2, tint);
        }
    }
}
