package nl.duodeck;

import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.os.SystemClock;
import java.util.*;
import nl.duodeck.Catalog.Game;

/**
 * The work page: folder tabs on top, covers on rulers, one line of news and the dock. It lies under
 * the hinge of a Duo and beside the pop-up page of a single screen; only its place and size differ.
 */
final class Werkblad {
    final DeckView v;
    final Main m;
    /** Place and size inside the view, in canvas units. */
    float ox, oy, b, h;
    float kop, rail, top, onder, kolom, rij, cardW, cardH, dockT, dockH, dockL, dockStap, dockR3;
    /** Room under the ruler for the price tags. */
    static final float LABEL = 14;
    static final float STROOK = 22;
    boolean toneel, toetsen, wijs;
    final RectF l1 = new RectF(), tab = new RectF(), r1 = new RectF(), zoek = new RectF(), wis = new RectF(),
                wissel = new RectF(), filter = new RectF(), nieuws = new RectF();
    final List<String> tabs = new ArrayList<>();
    final List<RectF> tabVak = new ArrayList<>();
    // Krabbel walks along the ruler to the chosen cover
    float kx = -1, kdoel;
    int kRij = -1, kPagina = -1;
    long kTijd, kSprong;
    boolean kLinks;
    String bladSleutel = "", tabSleutel;
    long tabSinds;

    Werkblad(DeckView view) {
        v = view;
        m = view.m;
    }
    /** raak = smallest touch target in canvas units; metToneel = a pop-up page shows the chosen game. */
    void meet(float x, float y, float breed, float hoog, float raak, boolean metToneel, boolean lijst) {
        ox = x;
        oy = y;
        b = breed;
        h = hoog;
        toneel = metToneel;
        toetsen = m.controls.pad;
        wijs = m.controls.pad || m.dual();
        kop = Math.max(44, Math.min(54, raak));
        dockH = Math.max(46, Math.min(58, raak));
        dockT = oy + h - dockH - 3;
        top = oy + kop;
        onder = dockT - STROOK;
        float veldH = onder - top;
        rail = lijst ? 6 : b < 400 ? 24 : 28;
        if (lijst) {
            v.cols = 1;
            v.lines = Math.max(3, Math.min(7, Math.round(veldH / 60)));
            kolom = b - rail * 2;
            rij = veldH / v.lines;
            cardW = kolom;
            cardH = rij - 6;
        } else {
            v.lines = Math.max(2, Math.min(4, Math.round(veldH / 125)));
            rij = veldH / v.lines;
            cardH = rij - Plank.LAT - LABEL - 9;
            float veldB = b - rail * 2;
            v.cols = Math.max(3, Math.min(6, (int) (veldB / 92)));
            kolom = veldB / v.cols;
            cardW = kolom - 16;
        }
        dockR3 = !wijs ? 0 : b < 400 ? 33 : 42;
        dockL = ox + 3;
        dockStap = (b - 6 - dockR3) / v.tools.length;
        kopMaat();
    }
    int paginas() {
        return v.listScroll() ? 1 : Math.max(1, (m.rows.size() + v.per() - 1) / v.per());
    }
    boolean terug() {
        return !v.listScroll() && !m.rows.isEmpty() && v.page() > 0;
    }
    boolean verder() {
        return !v.listScroll() && !m.rows.isEmpty() && (v.page() + 1 < paginas() || m.canLoadMoreBlue());
    }
    /** Left side of the first cover on this page. A shelf that is not full stands in the middle. */
    float eersteX() {
        int over = v.cols - (m.rows.size() - v.first);
        return ox + rail + (paginas() > 1 ? 0 : Math.max(0, over) * kolom / 2);
    }
    /** Top of the ruler under this row. */
    float lat(int r) {
        return top + (r + 1) * rij - Plank.LAT - LABEL;
    }

    // ---- Head: folder tabs, search, view and filter ----
    void kopMaat() {
        boolean vraag = !m.query.isEmpty();
        float cy = oy + kop / 2, half = 14, rechts = ox + b - 6;
        float f = toetsen ? 67 : 60, w = 54;
        filter.set(rechts - f, cy - half, rechts, cy + half);
        wissel.set(filter.left - 5 - w, cy - half, filter.left - 5, cy + half);
        float links = ox + 6, eind = wissel.left - 6;
        l1.setEmpty();
        r1.setEmpty();
        wis.setEmpty();
        tabs.clear();
        tabVak.clear();
        if (!vraag) {
            float z = wijs ? 45 : 44;
            zoek.set(eind + 1 - z, cy - half, eind + 1, cy + half);
            eind = zoek.left - 6;
        }
        if (wijs) {
            l1.set(links, oy, links + 23, oy + kop);
            links += 25;
        }
        float r = wijs ? 25 : 0, ruimte = eind - links - r;
        float naam = Math.min(134, 44 + Plank.breed(v.filterName(), 14));
        if (vraag) {
            float t = ruimte - Math.max(74, naam) >= 118 ? Math.max(74, naam) : 34;
            tab.set(links, oy + 6, links + t, oy + kop);
            if (wijs)
                r1.set(tab.right + 2, oy, tab.right + 25, oy + kop);
            zoek.set((wijs ? r1.right : tab.right) + 5, cy - half, eind, cy + half);
            wis.set(zoek.right - 28, zoek.top, zoek.right, zoek.bottom);
            return;
        }
        List<String> ring = m.cycleFilters();
        int nu = ring.indexOf(m.filter);
        // a finger needs more room than an eye
        float klein = wijs ? 29 : 42;
        naam = Math.min(ruimte, Math.max(ruimte < 150 ? ruimte : 84, naam));
        int plek = Math.max(0, Math.min((int) ((ruimte - naam) / klein), ring.size() - (nu < 0 ? 0 : 1)));
        // one tab before the open one, so that it is clear where L1 leads
        int voor = nu <= 0 ? 0 : Math.min(nu, plek > 1 ? Math.max(1, plek - (ring.size() - 1 - nu)) : 0);
        float x = links;
        for (int i = 0; i < voor; i++, x += klein) {
            tabs.add(ring.get(nu - voor + i));
            tabVak.add(new RectF(x, oy + 10, x + klein + 2, oy + kop));
        }
        tab.set(x, oy + 6, x + naam, oy + kop);
        x = tab.right;
        for (int i = 0; i < plek - voor && nu + 1 + i < ring.size(); i++, x += klein) {
            tabs.add(ring.get(nu + 1 + i));
            tabVak.add(new RectF(x - 2, oy + 10, x + klein, oy + kop));
        }
        if (wijs)
            r1.set(x + 2, oy, x + 25, oy + kop);
    }
    static String tabPrent(String code) {
        return Systems.entries.containsKey(code) ? "sys:" + code : "★".equals(code) ? "liked"
                : Main.WITH_FILE.equals(code) ? "check" : "grid";
    }
    private void tabblad(Canvas c, RectF r, int vul, boolean open) {
        float px = Papier.px(c), s = 6;
        c.save();
        c.clipRect(r.left - px * 2, r.top - px, r.right + px * 3, open ? r.bottom + px : r.bottom);
        RectF o = new RectF(r.left, r.top, r.right, r.bottom + 12);
        if (open)
            Papier.vlak(c, o.left + px * 2, o.top + px, o.right + px * 2, o.bottom, s, fill(Papier.schaduw));
        Papier.vlak(c, o, s, Papier.rand);
        o.inset(px, px);
        Papier.vlak(c, o, s - px, vul);
        c.restore();
    }
    void kop(Canvas c) {
        kopMaat();
        float px = Papier.px(c), cy = oy + kop / 2;
        boolean vraag = !m.query.isEmpty();
        long nu = SystemClock.uptimeMillis();
        if (!v.filterName().equals(tabSleutel)) {
            if (tabSleutel != null)
                tabSinds = nu;
            tabSleutel = v.filterName();
        }
        c.drawRect(ox, oy, ox + b, oy + kop, fill(Papier.map));
        for (int i = 0; i < tabs.size(); i++) {
            RectF r = tabVak.get(i);
            boolean druk = ("Ga naar " + naam(tabs.get(i))).equals(v.druk);
            tabblad(c, r, druk ? Papier.accent : mix(Papier.map, Papier.kaart, .45f), false);
            buur(c, tabs.get(i), r.centerX(), r.top + (r.height() - 2) / 2, r.width() - px * 4);
        }
        c.drawRect(ox, oy + kop - px, ox + b, oy + kop, fill(Papier.rand));
        // the open tab is part of the page; it rises when another one is opened
        float t = Motion.enabled() ? Math.min(1, (nu - tabSinds) / 130f) : 1;
        if (t < 1)
            v.needsFrame = true;
        RectF open = new RectF(tab.left, tab.top + (1 - t) * 7, tab.right, tab.bottom);
        boolean hot = m.topFocus == 0;
        tabblad(c, open, hot ? Papier.accent : Papier.papier, true);
        String code = m.filter;
        int kleur = hot ? Papier.opAccent : Papier.inkt;
        float my = open.top + (open.height() + 1) / 2;
        if (open.width() < 60)
            icon(c, tabPrent(code), open.centerX(), my, 18, kleur);
        else {
            icon(c, tabPrent(code), open.left + 18, my, 18, kleur);
            float over = open.width() - 38, vol = Plank.breed(v.filterName(), 14.4f);
            text(c, v.filterName(), open.left + 32, my, Math.max(11, Math.min(14, 14 * over / vol)), over, kleur, black, false);
        }
        if (hot)
            v.kniplijn(c, new RectF(open.left + px * 2, open.top + px * 2, open.right - px * 2, open.bottom - px), Papier.opAccent);
        if (wijs) {
            // no room for tabs: the keys themselves say where they lead
            List<String> ring = tabs.isEmpty() && !vraag ? m.cycleFilters() : Collections.<String>emptyList();
            int plek = ring.indexOf(m.filter), n = ring.size();
            float op = n > 1 ? 7 : 0;
            stap(c, "L1", l1.centerX(), cy - op, "Vorig systeem".equals(v.druk));
            stap(c, "R1", r1.centerX(), cy - op, "Volgend systeem".equals(v.druk));
            if (n > 1) {
                buur(c, ring.get(plek < 0 ? 0 : Math.floorMod(plek - 1, n)), l1.centerX(), cy + 11, l1.width() + 2);
                buur(c, ring.get(plek < 0 ? 1 : (plek + 1) % n), r1.centerX(), cy + 11, r1.width() + 2);
            }
        }
        if (vraag) {
            boolean f = m.topFocus == 1;
            Papier.kaart(c, zoek, 7, f ? Papier.accent : Papier.kaart, Papier.rand, 1);
            icon(c, "search", zoek.left + 14, cy, 16, f ? Papier.opAccent : Papier.inkt);
            text(c, m.query, zoek.left + 26, cy, 14, wis.left - zoek.left - 28, f ? Papier.opAccent : Papier.inkt, bold, false);
            boolean g = m.topFocus == 2;
            RectF k = new RectF(wis);
            k.inset(px * 2, px * 2);
            Papier.vlak(c, k, 5, g ? Papier.accent : Papier.strook);
            c.save();
            c.rotate(45, k.centerX(), k.centerY());
            icon(c, "add", k.centerX(), k.centerY(), 15, g ? Papier.opAccent : Papier.strookTekst);
            c.restore();
        } else {
            boolean f = m.topFocus == 1;
            RectF in = knopje(c, zoek, f, "Zoeken");
            int k = f ? Papier.opAccent : Papier.inkt;
            if (wijs) {
                icon(c, "search", in.left + 13, in.centerY(), 16, k);
                Papier.toets(c, m.controls.mediaLabel(), in.right - 13, in.centerY() - px * .5f, 15, true);
            } else
                icon(c, "search", in.centerX(), in.centerY(), 17, k);
        }
        viewToggle(c, wissel, v.togglePos(), true);
        if (m.topFocus == (vraag ? 3 : 2))
            gekozen(c, wissel);
        boolean aan = m.hasActiveSortOrFilter(), f = m.topFocus == (vraag ? 4 : 3);
        RectF in = knopje(c, filter, f || aan, "Sorteren & filteren");
        int k = f || aan ? Papier.opAccent : Papier.inkt;
        if (toetsen)
            Papier.toets(c, "L3", in.left + 14, in.centerY() - px * .5f, 14, true);
        else
            icon(c, "menu", in.left + 13, in.centerY(), 14, k);
        text(c, "Filter", in.left + (toetsen ? 26 : 23), in.centerY(), 13, in.right - in.left - (toetsen ? 28 : 25), k, black, false);
        if (f)
            gekozen(c, filter);
    }
    /** Another shelf in the fewest signs: a console by its code, the other shelves by their picture. */
    private void buur(Canvas c, String code, float x, float y, float ruimte) {
        if (!Systems.entries.containsKey(code)) {
            icon(c, tabPrent(code), x, y, 15, Papier.inkt);
            return;
        }
        String kort = shortCode(code);
        float maat = Math.min(14, 13 * ruimte / Math.max(1, Plank.breed(kort, 13)));
        text(c, kort, x, y, maat, ruimte + 2, Papier.inkt, black, true);
    }
    private RectF knopje(Canvas c, RectF r, boolean aan, String naam) {
        return Papier.knop(c, new RectF(r.left, r.top, r.right, r.bottom + Papier.px(c)), 7, aan ? Papier.accent : Papier.kaart, 1, naam.equals(v.druk) ? 1 : 0);
    }
    private void gekozen(Canvas c, RectF r) {
        RectF q = new RectF(r);
        q.inset(-3, -3);
        v.kniplijn(c, q, Papier.inkt);
    }
    private void stap(Canvas c, String naam, float x, float y, boolean druk) {
        float px = Papier.px(c);
        if (toetsen)
            Papier.toets(c, naam, x, y + (druk ? px : 0), 15, true);
        else {
            c.save();
            if (naam.startsWith("L"))
                c.scale(-1, 1, x, y);
            icon(c, "next", x, y, 15, Papier.inkt);
            c.restore();
        }
    }
    static String naam(String code) {
        return "Alles".equals(code) ? "Alle spellen" : Systems.label(code);
    }

    // ---- Shelf ----
    void teken(Canvas c) {
        kop(c);
        if (m.rows.isEmpty())
            leeg(c);
        else if (!v.listScroll())
            plank(c);
        strook(c);
        Plank.dock(c, v, dockL, dockT, dockStap, dockH, dockR3);
    }
    private void linialen(Canvas c) {
        float in = rail * .42f;
        for (int r = 0; r < v.lines; r++)
            Papier.liniaal(c, ox + in, lat(r), ox + b - in, Plank.LAT);
    }
    private void plank(Canvas c) {
        float px = Papier.px(c);
        long nu = SystemClock.uptimeMillis();
        int eind = Math.min(m.rows.size(), v.first + v.per());
        String sleutel = m.filter + "|" + v.first + "|" + v.cols + "|" + m.rows.get(v.first).first().key();
        if (!sleutel.equals(bladSleutel)) {
            bladSleutel = sleutel;
            if (Motion.enabled())
                v.pageSlideAt = nu;
        }
        boolean kies = m.focus < 0 && m.topFocus < 0 && (wijs || m.controls.keys);
        int hot = kies && m.index >= v.first && m.index < eind ? m.index : -1;
        // with a finger nothing turns over, but the shelf does show which game the pop-up page is about
        int toon = hot >= 0 ? hot : toneel && m.focus < 0 && m.topFocus < 0 && m.index >= v.first && m.index < eind ? m.index : -1;
        v.advanceCardLift(hot);
        linialen(c);
        boolean gemengd = !Systems.entries.containsKey(m.filter);
        for (int i = v.first; i < eind; i++) {
            int p = i - v.first;
            Catalog.Group rijtje = m.rows.get(i);
            // the pop-up page already tells this about the chosen game
            if (i == toon && (toneel || m.dual()))
                continue;
            Plank.prijs(c, m, rijtje.first(), eersteX() + (p % v.cols + .5f) * kolom, lat(p / v.cols) + Plank.LAT + 5,
                    kolom - 4, gemengd, rijtje.available());
        }
        spullen(c, eind - v.first);
        for (int i = v.first; i < eind; i++) {
            int p = i - v.first, k = p % v.cols;
            float x = eersteX() + (k + .5f) * kolom, voet = lat(p / v.cols), op = 1;
            if (v.pageSlideAt > 0) {
                float t = (nu - v.pageSlideAt - k * 24 - p / v.cols * 40) / 190f;
                op = t <= 0 ? .02f : t >= 1 ? 1 : 1 - (1 - t) * (1 - t) * (float) Math.cos(t * 5);
                v.needsFrame = true;
            }
            float om = !toneel && !m.dual() ? 0 : i == hot ? v.activeLift : i == v.prevHotIdx ? v.prevLift : 0;
            Plank.hoes(c, v, m.rows.get(i).first(), x, voet, cardW, cardH, om, op, i == v.drukTegel, wijs);
        }
        if (v.pageSlideAt > 0 && nu - v.pageSlideAt > 190 + v.cols * 24 + v.lines * 40)
            v.pageSlideAt = 0;
        if (toon >= 0) {
            int p = toon - v.first;
            float x = eersteX() + (p % v.cols + .5f) * kolom, voet = lat(p / v.cols);
            float[] q = Plank.maat(m.rows.get(toon).first(), cardW, cardH);
            v.kniplijn(c, new RectF(x - q[0] / 2 - 5, voet - q[1] - 5, x + q[0] / 2 + 5 + px * 2, voet + px), Papier.inkt);
            krabbel(c, x - q[0] / 2 - 8, p / v.cols, nu);
        } else
            kRij = -1;
        zijkant(c);
    }
    /** Desk things on the empty places of the last page. */
    private void spullen(Canvas c, int vol) {
        int leeg = v.per() - vol;
        if (leeg <= 0 || paginas() == 1 && vol < v.cols)
            return;
        String[] wat = {"inktpot", "gum", "slijper", "boeken"};
        float maat = Math.max(1, Math.round(26 / (16 * Papier.px(c)))) * 16 * Papier.px(c);
        for (int i = vol; i < v.per(); i += 2) {
            int k = i % v.cols;
            Papier.prent(c, wat[(i + v.first) % 4], eersteX() + (k + .5f) * kolom, lat(i / v.cols) - maat / 2, maat);
        }
    }
    private void krabbel(Canvas c, float doel, int r, long nu) {
        float px = Papier.px(c), maat = 16 * px * Math.max(1, Math.round(24 / (16 * px)));
        doel = Math.max(ox + maat * .42f, doel - maat * .22f);
        boolean loop = Motion.enabled();
        if (kRij != r || kPagina != v.first || !loop || kx < 0) {
            if (loop && kRij >= 0)
                kSprong = nu;
            kx = loop && kRij >= 0 && kPagina == v.first ? doel - 14 : doel;
            kRij = r;
            kPagina = v.first;
            kTijd = nu;
        }
        float dt = Math.min(.05f, (nu - kTijd) / 1000f), ver = doel - kx;
        kTijd = nu;
        String pose;
        float hoog = 0;
        if (Math.abs(ver) > .6f) {
            float stap = Math.max(130, Math.abs(ver) * 9) * dt;
            kLinks = ver < 0;
            kx += Math.abs(ver) <= stap ? ver : Math.signum(ver) * stap;
            pose = nu / 85 % 2 == 0 ? "runa" : "runb";
            v.needsFrame = true;
        } else {
            kx = doel;
            kLinks = false;
            pose = loop && !v.stil() && nu / 170 % 17 == 0 ? "blink" : "idle";
        }
        if (kSprong > 0) {
            float t = (nu - kSprong) / 260f;
            if (t >= 1)
                kSprong = 0;
            else {
                hoog = (float) Math.sin(t * Math.PI) * 13;
                pose = "jump";
                v.needsFrame = true;
            }
        }
        Papier.krabbel(c, pose, kx, lat(r) - Math.round(hoog / px) * px, maat, kLinks);
    }
    /** Beside the covers: leaf through the pages. */
    private void zijkant(Canvas c) {
        float y = lat(0) + (Plank.LAT + LABEL) / 2 + 10;
        for (int i = 0; i < 2; i++) {
            if (i == 0 ? !terug() : !verder())
                continue;
            float x = i == 0 ? ox + rail / 2 + 1 : ox + b - rail / 2 - 1;
            boolean druk = (i == 0 ? "Vorige pagina" : "Volgende pagina").equals(v.druk);
            RectF r = new RectF(x - 10, y - 19, x + 10, y + 19);
            RectF in = Papier.knop(c, r, 5, Papier.kaart, 1, druk ? 1 : 0);
            c.save();
            if (i == 0)
                c.scale(-1, 1, in.centerX(), in.centerY());
            icon(c, "next", in.centerX(), toetsen ? in.centerY() - 8 : in.centerY(), 14, Papier.inkt);
            c.restore();
            if (toetsen)
                Papier.toets(c, i == 0 ? "L2" : "R2", in.centerX(), in.centerY() + 8, 11.5f, true);
        }
    }

    // ---- One line between shelf and dock ----
    private void strook(Canvas c) {
        float y = onder + STROOK / 2 - 2, px = Papier.px(c), l = ox + 8, r = ox + b - 8;
        // a message lies over the counters for a few seconds, so that it can be read to the end
        boolean meldt = !m.dual() && !m.bericht().isEmpty();
        int alles = meldt ? 0 : m.rows.size(), pag = meldt ? 1 : paginas();
        String tel = String.format(Locale.forLanguageTag("nl-NL"), "%,d", alles) + (alles == 1 ? " spel" : " spellen")
                + (m.canLoadMoreBlue() ? " +" : "");
        boolean duo = m.dual(), laadt = m.pending > 0 || m.blueLoadingMore || m.browser.here() && m.browser.loading;
        // with two screens the words stand on the upper one; here only a sign that opens them
        boolean teken = duo && (laadt && alles > 0 || !laadt && !m.errors.isEmpty());
        String nieuw = duo || alles == 0 && laadt && !meldt ? "" : m.hasActiveDownload() && m.bericht().isEmpty() ? "↓ " + Showcase.haalt(m) : m.banner();
        float telB = alles == 0 ? 0 : Math.min(b * .3f, Plank.breed(tel, 12.5f) + 2), midden = 0;
        // on a screen without a pop-up page the name of the chosen game stands here
        String titel = !toneel && !duo && wijs && m.game() != null && m.focus < 0 ? displayTitle(m.game()) : "";
        if (alles > 0)
            text(c, tel, r - telB / 2, y, 12.5f, telB, Papier.inkt2, bold, true);
        float mx = b < 480 && !nieuw.isEmpty() ? r - telB - 34 : ox + b / 2;
        if (pag > 1) {
            int n = Math.min(pag, 9);
            if (pag > 9) {
                String t = (v.page() + 1) + " / " + pag + (m.canLoadMoreBlue() ? " +" : "");
                midden = Plank.breed(t, 13) + 8;
                text(c, t, mx, y, 13, midden, Papier.inkt, black, true);
            } else {
                float stap = px * 6, x = mx - (n - 1) * stap / 2;
                midden = n * stap;
                for (int i = 0; i < n; i++, x += stap) {
                    boolean hier = i == v.page();
                    float q = hier ? px * 2 : px;
                    c.drawRect(x - q, y - q, x + q, y + q, fill(hier ? Papier.accent : Papier.zacht));
                    if (hier)
                        Papier.rand(c, new RectF(x - q - px / 2, y - q - px / 2, x + q + px / 2, y + q + px / 2), 0, px, Papier.rand);
                }
            }
        }
        if (!titel.isEmpty() && nieuw.isEmpty())
            Papier.etiket(c, null, titel, l, y, 18, Papier.strook, Papier.strookTekst, (midden > 0 ? mx - midden / 2 : r - telB) - 10 - l);
        nieuws.setEmpty();
        if (teken) {
            nieuws.set(l, y - 9.5f, l + 24, y + 9.5f);
            Plank.nieuws(c, v, "", nieuws, laadt);
        } else if (!nieuw.isEmpty()) {
            float max = (midden > 0 ? mx - midden / 2 - 8 : r - telB - 10) - l;
            nieuws.set(l, y - 9.5f, l + max, y + 9.5f);
            Plank.nieuws(c, v, nieuw, nieuws, laadt);
        }
    }

    /** Nothing on the shelf: loading, or the one thing that helps. */
    void leeg(Canvas c) {
        boolean bezig = Showcase.laadt(m) || Systems.follows(m.prefs) && (m.rootState == null || m.rootState.loading);
        float px = Papier.px(c), mx = ox + b / 2, maat = 16 * px * Math.max(1, Math.round(30 / (16 * px)));
        long nu = SystemClock.uptimeMillis();
        String[] t = Showcase.leeg(m);
        boolean uitleg = !toneel && !m.dual(), loop = Motion.enabled();
        if (bezig) {
            float voet = v.listProfile ? top + (onder - top) * .5f : lat(0);
            if (v.listProfile) {
                int n = Math.max(3, Math.round((onder - top) / 61));
                for (int i = 0; i < n; i++)
                    wacht(c, new RectF(ox + 10, top + 8 + i * 61, ox + b - 10, top + 58 + i * 61), i, nu);
            } else {
                linialen(c);
                for (int i = 0; i < v.cols * v.lines; i++) {
                    float x = ox + rail + (i % v.cols + .5f) * kolom, y = lat(i / v.cols), w = Math.min(cardW, cardH * .72f);
                    wacht(c, new RectF(x - w / 2, y - cardH, x + w / 2, y), i, nu);
                }
            }
            v.straks(110);
            // where nothing else says so, Krabbel runs for it
            if (uitleg) {
                float x = loop ? ox - maat + (nu % 3200) / 3200f * (b + maat * 2) : mx;
                c.save();
                c.clipRect(ox, top, ox + b, onder);
                Papier.krabbel(c, nu / 110 % 2 == 0 ? "runa" : "runb", x, voet, maat, false);
                c.restore();
                float eb = Math.min(b - 20, Papier.etiketBreed(null, t[0], 28));
                Papier.etiket(c, null, t[0], mx - eb / 2, voet + 36, 28, Papier.strook, Papier.strookTekst, eb);
                if (loop)
                    v.needsFrame = true;
            }
            return;
        }
        float my = (top + onder) / 2;
        if (uitleg) {
            Papier.krabbel(c, "idle", mx, my - 34, maat * 1.5f, false);
            text(c, t[0], mx, my - 16, 26, b - 24, Papier.inkt, display, true);
            lines(c, t[1], mx, my + 12, b - 40, 34, 14, 2, Papier.inkt2, bold);
            my += 58;
        } else {
            float voet = my + 4;
            Papier.liniaal(c, ox + rail, voet, ox + b - rail, Plank.LAT);
            float g = 32, s = b / 5;
            Papier.prent(c, "inktpot", ox + s, voet - g / 2, g);
            Papier.prent(c, "boeken", ox + s * 2.5f, voet - g / 2, g);
            Papier.prent(c, "slijper", ox + s * 4, voet - g / 2, g);
            my += 48;
        }
        float w = Math.min(b - 30, Plank.breed(t[2], 16) + (wijs ? 62 : 36));
        knop(c, new RectF(mx - w / 2, my - 19, mx + w / 2, my + 19), t[2]);
    }
    /** Place that is still being filled; one after the other lights up. */
    private void wacht(Canvas c, RectF r, int i, long nu) {
        boolean aan = Motion.enabled() && nu / 160 % (v.cols * v.lines + 3) == i;
        if (aan)
            c.drawRect(r, fill(mix(Papier.papier, Papier.accent, .22f)));
        Papier.kniplijn(c, r, aan ? Papier.accent : Papier.zacht, 0);
    }
    private void knop(Canvas c, RectF r, String naam) {
        boolean hot = m.focus < 0 && m.topFocus < 0 && (wijs || m.controls.keys);
        RectF in = Papier.knop(c, r, 8, Papier.accent, 2, "BlueRoms of zoeken".equals(v.druk) ? 1 : 0);
        float extra = wijs ? 24 : 0;
        text(c, naam, in.centerX() - extra / 2, in.centerY(), 16, in.width() - extra - 14, Papier.opAccent, black, true);
        if (wijs)
            Papier.toets(c, "A", in.right - 19, in.centerY(), 18, true);
        if (hot) {
            RectF q = new RectF(r);
            q.inset(-4, -4);
            v.kniplijn(c, q, Papier.inkt);
        }
    }

    // ---- Touch: every place on this page, in the same rectangles as the picture ----
    void raakvlakken() {
        kopMaat();
        boolean vraag = !m.query.isEmpty();
        float t = oy, k = kop;
        if (wijs) {
            v.gridHit(l1.left - 6, t, l1.width() + 7, k, "Vorig systeem", () -> m.shift(-1));
            v.gridHit(tab.left, t, tab.width(), k, v.filterName(), m::filterMenu);
            v.gridHit(r1.left - 1, t, r1.width() + 4, k, "Volgend systeem", () -> m.shift(1));
        } else
            v.gridHit(tab.left, t, tab.width(), k, "Filter · " + v.filterName(), m::filterMenu);
        for (int i = 0; i < tabs.size(); i++) {
            String code = tabs.get(i);
            RectF r = tabVak.get(i);
            v.gridHit(r.left, t, r.width(), k, "Ga naar " + naam(code), () -> {
                m.playSfx(SoundEngine.TAB);
                if ("Alles".equals(code))
                    m.goHome();
                else
                    m.changeFilter(code);
            });
        }
        if (vraag) {
            v.gridHit(zoek.left, t, wis.left - zoek.left, k, m.dual() ? "Zoekopdracht wijzigen" : "Zoeken · " + m.query, m::search);
            v.gridHit(wis.left, t, wis.width() + 3, k, "Zoekopdracht wissen", () -> {
                m.focus = -1;
                m.topFocus = -1;
                m.query = "";
                m.playSfx(SoundEngine.BACK);
                m.renderScope();
            });
        } else
            v.gridHit(zoek.left - 2, t, zoek.width() + 4, k, "Zoeken", m::search);
        // two narrow halves side by side: either of them turns the switch
        v.gridHit(wissel.left - 2, t, wissel.width() / 2 + 2, k, "Weergave: Raster", () -> m.setListView(!m.listView()));
        v.gridHit(wissel.centerX(), t, wissel.width() / 2 + 2, k, "Weergave: Rij", () -> m.setListView(!m.listView()));
        v.gridHit(filter.left - 2, t, filter.width() + 8, k, "Sorteren & filteren", m::sortFilterMenu);
        v.gridHit(ox, onder - 2, b, STROOK + 4, "Status", () -> {
            if (!m.banner().isEmpty())
                m.statusMenu();
            else if (m.dual())
                m.filterMenu();
        });
        if (m.rows.isEmpty())
            v.gridHit(ox, top, b, onder - top - 2, "BlueRoms of zoeken", m::emptyAction);
        else if (v.listScroll()) {
            if (v.listShelf == null)
                v.listShelf = new ListShelf(v);
            float s = v.scale;
            v.listShelf.attach(Math.round((ox + 3) * s), Math.round(top * s), Math.max(10, Math.round((b - 6) * s)),
                    Math.max(40, Math.round((onder - top) * s)), Math.max(48, Math.round(61 * s)));
        } else {
            for (int i = v.first; i < Math.min(v.first + v.per(), m.rows.size()); i++) {
                int p = i - v.first;
                v.tile(i, eersteX() + p % v.cols * kolom, top + p / v.cols * rij, kolom, rij);
            }
            // up to the edge of the covers beside it
            float breed = rail + (wijs ? 0 : (kolom - cardW) / 2);
            if (terug())
                v.gridHit(ox, top, breed, onder - top, "Vorige pagina", () -> m.pageBy(-1));
            if (verder())
                v.gridHit(ox + b - breed, top, breed, onder - top, "Volgende pagina", () -> m.pageBy(1));
        }
        for (int i = 0; i < v.tools.length; i++) {
            int actie = i;
            v.gridHit(dockL + i * dockStap, dockT - 2, dockStap, oy + h - dockT + 2, v.names[i], () -> m.tool(actie));
        }
        if (dockR3 > 0)
            v.gridHit(dockL + v.tools.length * dockStap, dockT - 2, dockR3, oy + h - dockT + 2, "R3 Menu", m::toggleDockFocus);
    }
}
