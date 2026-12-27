package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.FrameLayout;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One screen. On a handheld the window is an open notebook: the pop-up page of the chosen game beside
 * the work page. On a phone held upright it is one long page with a scrolling shelf.
 */
final class SoloGrid {
    /** Height of the dock on a phone. */
    static final float DOCK = 68;
    final DeckView v;
    float w, h, top, bottom, column, row, edge, cardW, cardH, navStep;
    /** Place of the pop-up page; empty when there is no room for it. */
    final RectF podiumVak = new RectF();
    boolean narrow, scroll, gamepad, spacious, setupVisible, list;
    float target, chipArrow;
    private float toggleHalf() { return Math.min(56, Math.max(48, target - 3)); }
    TouchShelf phone;
    final TextPaint systemText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    ChipBar chipBar;

    SoloGrid(DeckView view) {
        v = view;
    }
    boolean shortShelf(int width, int height) {
        return height > width * 1.44f && !v.m.rows.isEmpty() && v.m.rows.size() <= 6;
    }
    boolean showSetupBar() {
        return scroll && setupChipKind() != 0;
    }
    boolean wantSpacious(int width, int height) {
        return scroll && !list && narrow && !showSetupBar() && shortShelf(width, height);
    }
    boolean podium() {
        return !podiumVak.isEmpty();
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
        target = Math.max(scroll ? 54 : 44, 48 * density / v.scale);
        setupVisible = showSetupBar();
        spacious = wantSpacious(width, height);
        podiumVak.setEmpty();
        if (!scroll) {
            float x = 0, y = 0;
            if (w > h * 1.2f)
                podiumVak.set(0, 0, x = Math.round(Math.min(w * .37f, w - 340)), h);
            else if (h > w * 1.2f)
                podiumVak.set(0, 0, w, y = Math.round(Math.min(w * .58f, h * .36f)));
            v.blad.meet(x, y, w - x, h - y, target, podium(), list);
            edge = v.blad.rail;
            column = v.blad.kolom;
            row = v.blad.rij;
            cardW = v.blad.cardW;
            cardH = v.blad.cardH;
            top = v.blad.top;
            bottom = v.blad.onder;
            navStep = v.blad.dockStap;
            return;
        }
        top = setupVisible ? Math.max(226, target + 172) : Math.max(162, target + 108);
        bottom = h - DOCK;
        edge = Math.min(w * .032f, 14);
        if (list) {
            v.cols = 1;
            column = w - edge * 2;
            row = 82f;
            v.lines = Math.max(3, (int) ((bottom - top) / row));
            cardW = column - 6f;
            cardH = row - 10f;
        } else {
            v.cols = w >= 540 ? 3 : 2;
            column = (w - edge * 2) / v.cols;
            row = spacious ? Math.min(column * 1.18f, (bottom - top) / 3f)
                    : Math.min(column * 1.24f, Math.min(224f, (bottom - top) / 2f));
            v.lines = Math.max(2, (int) ((bottom - top) / row));
            cardW = column - 14;
            cardH = row - 14;
        }
        navStep = w / v.tools.length;
    }
    void buttons() {
        if (scroll)
            telefoon();
        else {
            if (podium()) {
                if (v.podium == null)
                    v.podium = new Podium(v.m);
                float s = v.scale;
                int b = Math.round(podiumVak.width() * s), hoog = Math.round(podiumVak.height() * s);
                ViewGroup.LayoutParams nu = v.podium.getLayoutParams();
                if (v.podium.getParent() != v) {
                    if (v.podium.getParent() instanceof ViewGroup)
                        ((ViewGroup) v.podium.getParent()).removeView(v.podium);
                    v.addView(v.podium, 0, new FrameLayout.LayoutParams(b, hoog));
                } else if (nu.width != b || nu.height != hoog)
                    v.podium.setLayoutParams(new FrameLayout.LayoutParams(b, hoog));
                v.podium.setContentDescription(v.m.game() == null ? T.ui("Uitgelicht spel") : T.ui("Uitgelicht") + ": " + displayTitle(v.m.game()));
            }
            v.blad.raakvlakken();
        }
    }
    /** Room for the line with news on a phone, left of the two buttons. */
    float meldRuimte() {
        return w - edge * 2 - 84 - 8 - toggleHalf() * 2 - 8;
    }
    private float meta() {
        return setupVisible ? target + 122 : target + 58;
    }
    private void telefoon() {
        Main m = v.m;
        // the logo is only the name of the shop: Home stands once, in the dock
        float eind = Math.min(122, w * .32f);
        v.hasBanner = false;
        float sx = eind + 4, sw = w - edge - sx;
        if (!m.query.isEmpty()) {
            v.gridHit(sx, 0, Math.max(36, sw - 38), target, "Zoeken · " + m.query, m::search);
            v.gridHit(sx + sw - 38, 0, 38 + edge, target, "Zoekopdracht wissen", () -> {
                m.focus = -1;
                m.topFocus = -1;
                m.query = "";
                m.playSfx(SoundEngine.BACK);
                m.renderScope();
            });
        } else
            v.gridHit(sx, 0, sw + edge, target, "Zoeken", m::search);
        if (chipBar == null)
            chipBar = new ChipBar(v.getContext(), m);
        int chipTop = Math.round((target + 2) * v.scale), chipH = Math.round(54 * v.scale);
        chipArrow = m.visibleActiveSystems().size() + 1 > Math.max(2, (v.oldW - Math.round(2 * edge * v.scale))
                / chipBar.dp(71)) ? Math.max(54, target) : 0;
        int stripWidth = v.oldW - Math.round(chipArrow * v.scale);
        ViewGroup.LayoutParams cur = chipBar.getParent() == v ? chipBar.getLayoutParams() : null;
        if (!(cur instanceof FrameLayout.LayoutParams) || cur.width != stripWidth || cur.height != chipH
                || ((FrameLayout.LayoutParams) cur).topMargin != chipTop) {
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(stripWidth, chipH);
            cp.topMargin = chipTop;
            if (cur != null)
                chipBar.setLayoutParams(cp);
            else {
                if (chipBar.getParent() instanceof ViewGroup)
                    ((ViewGroup) chipBar.getParent()).removeView(chipBar);
                v.addView(chipBar, cp);
            }
        }
        chipBar.sizeFor(Math.round(edge * v.scale), stripWidth, chipArrow > 0);
        chipBar.sync();
        if (chipArrow > 0)
            v.gridHit(w - chipArrow, target + 2, chipArrow, 54, "Meer systemen", chipBar::next);
        setupVisible = showSetupBar();
        if (setupVisible)
            v.gridHit(edge, target + 58, w - edge * 2, 56, setupChipKind() == 1 ? "TorBox inloggen" : "ROM-map kiezen", () -> {
                if (setupChipKind() == 1)
                    m.account();
                else
                    m.kiesRomMap(null);
            });
        float y = meta(), hoog = 44, half = toggleHalf(), fl = w - edge - 84, tl = fl - 8 - half * 2;
        if (tl - edge >= 92)
            v.gridHit(edge, y - 2, tl - edge - 6, hoog + 6,
                    m.banner().isEmpty() && m.canLoadMoreBlue() ? "Meer spellen laden" : "Status", () -> {
                if (!m.banner().isEmpty())
                    m.statusMenu();
                else if (m.canLoadMoreBlue())
                    m.loadMoreBlue();
            });
        // two halves side by side: each selects its own view mode explicitly
        v.gridHit(tl, y - 4, half, hoog + 8, "Weergave: Raster", () -> {
            if (m.listView()) {
                m.playSfx(SoundEngine.TAB);
                m.setListView(false);
            }
        });
        v.gridHit(tl + half, y - 4, half, hoog + 8, "Weergave: Rij", () -> {
            if (!m.listView()) {
                m.playSfx(SoundEngine.TAB);
                m.setListView(true);
            }
        });
        v.gridHit(fl, y - 4, 84 + edge, hoog + 8, "Sorteren & filteren", m::sortFilterMenu);
        if (m.rows.isEmpty())
            v.gridHit(0, top, w, bottom - top, Showcase.leeg(m)[2], m::emptyAction);
        else {
            if (phone == null || phone.columns > 0 && phone.columns != v.cols) {
                if (phone != null && phone.getParent() instanceof ViewGroup)
                    ((ViewGroup) phone.getParent()).removeView(phone);
                phone = new TouchShelf(this);
            }
            phone.attach();
        }
        for (int i = 0; i < v.tools.length; i++) {
            int action = i;
            v.gridHit(i * navStep, h - DOCK, navStep, DOCK, v.names[i], () -> m.tool(action));
        }
    }
    int setupChipKind() {
        Main m = v.m;
        if (!m.prefs.contains("map." + Systems.ROOT) && !Systems.entries.containsKey(m.filter))
            return 2;
        return 0;
    }
    void draw(Canvas c) {
        Main m = v.m;
        float px = Papier.px(c), y = target / 2;
        boolean vraag = !m.query.isEmpty();
        c.drawRect(0, target - px, w, target, fill(Papier.rand));
        shopLogo(c, edge + 12, y, 25);
        text(c, "DuoShop", edge + 27, y, 19.5f, 90, Papier.inkt, display, false);
        float sx = Math.min(122, w * .32f) + 7;
        RectF veld = new RectF(sx, y - 18, w - edge, y + 17);
        Papier.kaart(c, veld, 8, Papier.kaart, Papier.rand, 1);
        icon(c, "search", sx + 17, y, 18, Papier.inkt);
        text(c, vraag ? m.query : T.ui("Zoek een spel…"), sx + 32, y, 15, veld.width() - (vraag ? 70 : 38), vraag ? Papier.inkt : Papier.inkt2, bold, false);
        if (vraag) {
            RectF k = new RectF(veld.right - 31, veld.top + 4, veld.right - 4, veld.bottom - 4);
            Papier.vlak(c, k, 5, Papier.strook);
            c.save();
            c.rotate(45, k.centerX(), k.centerY());
            icon(c, "add", k.centerX(), k.centerY(), 17, Papier.strookTekst);
            c.restore();
        }
        if (chipArrow > 0) {
            RectF more = Papier.knop(c, new RectF(w - chipArrow + 4, target + 11, w - edge, target + 47),
                    7, Papier.kaart, 1, "Meer systemen".equals(v.druk) ? 1 : 0);
            icon(c, "next", more.centerX(), more.centerY(), 15, Papier.inkt);
        }
        if (setupVisible)
            begin(c, setupChipKind() == 1);
        float my = meta() + 21, fl = w - edge - 84, tl = fl - 8 - toggleHalf() * 2;
        String nieuws = m.hasActiveDownload() && m.bericht().isEmpty() ? "↓ " + Showcase.haalt(m) : m.banner();
        if (!nieuws.isEmpty() && tl - edge >= 92) {
            boolean laadt = m.pending > 0 || m.blueLoadingMore || m.browser.here() && m.browser.loading;
            Plank.nieuws(c, v, nieuws, new RectF(edge, my - 16, tl - 8, my + 16), laadt);
        } else {
            String tel = T.ui(ArchiveFlow.count(m));
            boolean more = m.canLoadMoreBlue();
            boolean systeem = Systems.entries.containsKey(m.filter);
            float x = edge + 2;
            if (!"Alles".equals(m.filter)) {
                icon(c, Werkblad.tabPrent(m.filter), x + 9, my, 18, Papier.inkt);
                x += 24;
                String naam = systeem ? Systems.label(m.filter) : T.ui(v.filterName());
                float over = tl - x - 10, nb = Plank.breed(naam, 14), tb = Plank.breed(tel, 14) + 14;
                if (nb + tb <= over) {
                    text(c, naam, x, my, 14, over, Papier.inkt, bold, false);
                    x += nb + 12;
                }
            }
            float space = Math.max(40, tl - x - 8);
            float type = Plank.breed(tel, 14) + 18 > space ? 12 : 14;
            float width = Plank.breed(tel, type);
            text(c, tel, x, my, type, space, more ? Papier.inkt : Papier.inkt2, bold, false);
            if (more && width + 25 <= space) {
                c.save();
                c.rotate(90, x + width + 16, my);
                icon(c, "next", x + width + 16, my, 12, Papier.inkt);
                c.restore();
            }
        }
        viewToggle(c, new RectF(tl, my - 17, tl + toggleHalf() * 2, my + 17), v.togglePos(), false);
        boolean aan = m.hasActiveSortOrFilter();
        RectF f = Papier.knop(c, new RectF(fl, my - 16, w - edge, my + 17), 7, aan ? Papier.accent : Papier.kaart, 1,
                "Sorteren & filteren".equals(v.druk) ? 1 : 0);
        icon(c, "filter", f.left + 17, f.centerY(), 16, aan ? Papier.opAccent : Papier.inkt);
        text(c, T.ui("Filter"), f.left + 30, f.centerY(), 15, f.width() - 34, aan ? Papier.opAccent : Papier.inkt, black, false);
        if (m.rows.isEmpty()) {
            Werkblad b = v.blad;
            b.ox = 0;
            b.b = w;
            b.h = h;
            b.top = top;
            b.onder = bottom;
            b.rail = edge;
            b.toneel = false;
            b.wijs = b.toetsen = false;
            b.kolom = column;
            b.rij = row;
            b.cardW = cardW - 26;
            b.cardH = cardH - 40;
            b.leeg(c);
        }
        Plank.dock(c, v, 2, h - DOCK + 4, (w - 4) / v.tools.length, DOCK - 8, 0);
    }
    /** First steps: link the account or choose the folder. */
    private void begin(Canvas c, boolean account) {
        float px = Papier.px(c);
        RectF r = new RectF(edge, target + 58, w - edge, target + 112);
        Papier.kaart(c, r, 9, Papier.kaart, Papier.rand, 1);
        RectF vak = new RectF(r.left + px, r.top + px, r.left + 46, r.bottom - px);
        c.drawRect(vak, fill(Papier.accent));
        icon(c, account ? "box" : "folder", vak.centerX(), vak.centerY(), 28, Papier.opAccent);
        RectF k = Papier.knop(c, new RectF(r.right - 90, r.centerY() - 18, r.right - 9, r.centerY() + 18), 7, Papier.accent, 2,
                (account ? "TorBox inloggen" : "ROM-map kiezen").equals(v.druk) ? 1 : 0);
        text(c, T.ui(account ? "Inloggen" : "Kiezen"), k.centerX(), k.centerY(), 15, k.width() - 8, Papier.opAccent, black, true);
        float x = vak.right + 10, breed = r.right - 98 - x;
        text(c, T.ui(account ? "Koppel je TorBox" : "Kies je ROM-map"), x, r.centerY() - 9, 16, breed, Papier.inkt, black, false);
        text(c, T.ui(account ? "Eén keer koppelen" : "Mappen per console gaan vanzelf"), x, r.centerY() + 10, 12.5f, breed, Papier.inkt2, bold, false);
    }
    String systemLabel(Game g, boolean available, float sub, float space) {
        String system = !available && g.guide && v.m.browser.here()
                ? g.system + " · Titellijst" : Systems.label(g.system);
        if (scroll && g.bytes > 0 && space >= 110) {
            String sz = Main.maat(g.bytes);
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
    final android.util.LruCache<String, StaticLayout> titles = new android.util.LruCache<>(64);
    private static final Pattern WORD_BREAK = Pattern.compile("(?<=[a-z])(?=[A-Z][a-z])");
    private StaticLayout title(Game g, int color, float height, float available) {
        String name = displayTitle(g);
        String key = color + "/" + (int) height + "/" + (int) available + "/" + name;
        StaticLayout layout = titles.get(key);
        if (layout != null)
            return layout;
        if (name.length() > 13)
            name = WORD_BREAK.matcher(name).replaceAll("\u200b");
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(color);
        t.setTypeface(black);
        float size = 14.6f;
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
            size -= .5f;
        } while (size >= 13f);
        if (layout.getLineCount() > 0 && layout.getEllipsisCount(layout.getLineCount() - 1) > 0) {
            ShelfTitle shorter = ShelfTitle.fit(displayTitle(g), available - 1, 14.6f);
            String compact = shorter.first + (shorter.last.isEmpty() ? "" : "\n" + shorter.last);
            t.setTextSize(shorter.size);
            layout = StaticLayout.Builder.obtain(compact, 0, compact.length(), t, Math.max(1, (int) available))
                    .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
        }
        titles.put(key, layout);
        return layout;
    }
    /** One place on the phone shelf: cover on its piece of the ruler, name and facts below. */
    void card(Canvas c, Game g, float breed, float hoog, boolean hot, boolean available) {
        if (list) {
            listCard(c, v.m, g, new RectF(3, 4, breed - 3, hoog - 5), hot, available);
            return;
        }
        Main m = v.m;
        float px = Papier.px(c), tekst = spacious ? 54 : 56, voet = hoog - tekst - Plank.LAT, mx = breed / 2;
        Plank.latdeel(c, 0, voet, breed, Plank.LAT);
        float mw = breed - 30, mh = voet - 8;
        Plank.hoes(c, v, g, mx, voet, mw, mh, 0, 1, false);
        String rawScore = Main.scoreOf(g);
        String score = !rawScore.isEmpty() ? formatBadgeScore(rawScore) : "";
        float[] q = Plank.maat(g, mw, mh);
        if (!score.isEmpty()) {
            float sb = Papier.etiketBreed(null, score, 17);
            Papier.etiket(c, null, score, mx + q[0] / 2 - sb + px * 3,
                    // a home made cover has its console written there: then the score sits on the edge
                    Media.get(g) == null ? Math.max(9, voet - q[1] - 1) : voet - q[1] + 6, 17, Papier.GOUD, 0xff10142a, sb);
        }
        if (hot)
            v.kniplijn(c, new RectF(mx - q[0] / 2 - 5, voet - q[1] - 5, mx + q[0] / 2 + 5 + px * 2, voet + px), Papier.inkt);
        StaticLayout naam = title(g, Papier.inkt, tekst - 23, breed - 12);
        c.save();
        c.translate(7, voet + Plank.LAT + 4);
        naam.draw(c);
        c.restore();
        float y = voet + Plank.LAT + 4 + naam.getHeight() + 8, x = 7;
        if (!Systems.entries.containsKey(m.filter) && Papier.console(c, g.system, x + 8, y, 17))
            x += 20;
        String maat = g.bytes > 0 ? Main.maat(g.bytes) : "";
        String wat = !available && g.guide && m.browser.here() ? T.ui("Titellijst") : maat.isEmpty() ? Systems.label(g.system) : maat;
        text(c, wat, x, y, 13, breed - x - 7, Papier.inkt2, bold, false);
    }
}
