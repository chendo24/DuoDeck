package nl.duodeck;

import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.os.SystemClock;
import java.util.*;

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
    private final ShelfTitle.Cache titles = new ShelfTitle.Cache();
    private float labelHeight = LABEL;
    boolean showTitles;
    static final float STROOK = 22;
    /** So long after he arrived Dop begins with his balloon. */
    private static final int KUNST_NA = 5000;
    boolean toneel, toetsen, wijs;
    final RectF l1 = new RectF(), tab = new RectF(), r1 = new RectF(), zoek = new RectF(), wis = new RectF(),
                wissel = new RectF(), filter = new RectF();
    final List<String> tabs = new ArrayList<>();
    final List<RectF> tabVak = new ArrayList<>();
    // Dop: his place along the ruler, the shelf he stands on (between two of them he is on the rope), and since when he stands again
    float kx, kRij = -1;
    private int kPagina = -1, kMaat;
    private long kTijd, kLand, kStil;
    private boolean kLinks;
    /** The rope: how far it hangs down, where, and between which shelves. */
    private float touw, touwX;
    private int touwVan, touwTot;
    String bladSleutel = "", tabSleutel;
    long tabSinds;
    /** Covers on this page at the last look, and from which place and since when others came. */
    private int gezien, nieuwVan;
    private long nieuwOp;
    /** How many places the tabs still have to go to lie still; L1 and R1 push them along. */
    float schuif;
    private long schuifTijd;
    /** Number of tabs before the open one, and how far each one is from it. */
    private int voor;
    private final List<Integer> tabVer = new ArrayList<>();

    /** Goes n places along the consoles: all tabs and covers come from the side where the next one was. */
    void stapOpzij(int n) {
        if (!Motion.enabled())
            return;
        schuif = Math.max(-2.5f, Math.min(2.5f, schuif + n));
        schuifTijd = SystemClock.uptimeMillis();
        v.pageSlideAt = 0;
        v.invalidate();
    }
    private void schuiven(long nu) {
        if (schuif == 0)
            return;
        long dt = nu - schuifTijd;
        schuifTijd = nu;
        float ver = Math.abs(schuif);
        // held down it goes on at one pace, without a halt at every console
        schuif = dt > 600 || !Motion.enabled() ? 0
                : m.houd.loopt() ? Math.signum(schuif) * Math.max(0, ver - dt * Math.max(1f / m.houd.tempo(), (ver - 1) / 75f))
                : schuif * (float) Math.exp(-dt / 75f);
        if (Math.abs(schuif) < .012f)
            schuif = 0;
        else
            v.needsFrame = true;
    }
    /** The shelf that lies d places further; after the last one the first comes again, like L1 and R1 do it. */
    private static String verder(List<String> ring, int nu, int d) {
        return ring.get(Math.floorMod(nu < 0 && d < 0 ? d + 1 : Math.max(0, nu) + d, ring.size()));
    }

    Werkblad(DeckView view) {
        v = view;
        m = view.m;
    }
    /**
     * toetsen = a controller is there, so its keys may be shown; wijs = there is something that points
     * at one game. raak = smallest touch target in canvas units; metToneel = a pop-up page shows
     * the chosen game.
     */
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
        showTitles = false;
        labelHeight = LABEL;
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
            showTitles = rij >= 99;
            labelHeight = showTitles ? 27 : LABEL;
            cardH = rij - Plank.LAT - labelHeight - 9;
            float veldB = b - rail * 2;
            v.cols = Math.max(3, Math.min(6, (int) (veldB / 92)));
            kolom = veldB / v.cols;
            cardW = kolom - 16;
        }
        dockR3 = !toetsen ? 0 : b < 400 ? 33 : 42;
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
        return top + (r + 1) * rij - Plank.LAT - labelHeight;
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
        tabVer.clear();
        voor = 0;
        if (!vraag) {
            float z = toetsen ? 45 : 44;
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
        // the open tab keeps its place and its width; the others go past it, as many on either side
        naam = ruimte >= 134 + klein * 2 ? 134 : Math.min(ruimte, Math.max(ruimte < 150 ? ruimte : 84, naam));
        int plek = Math.max(0, Math.min((int) ((ruimte - naam) / klein), ring.size() - (nu < 0 ? 0 : 1)));
        voor = plek / 2;
        float x = links;
        for (int i = 0; i < voor; i++, x += klein) {
            tabs.add(verder(ring, nu, i - voor));
            tabVer.add(i - voor);
            tabVak.add(new RectF(x, oy + 10, x + klein + 2, oy + kop));
        }
        tab.set(x, oy + 6, x + naam, oy + kop);
        x = tab.right;
        for (int i = 0; i < plek - voor; i++, x += klein) {
            tabs.add(verder(ring, nu, i + 1));
            tabVer.add(i + 1);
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
        c.drawRect(ox, oy, ox + b, oy + kop, fill(Papier.map));
        if (!tabs.isEmpty()) {
            float klein = wijs ? 29 : 42, opzij = Math.round(schuif * klein / px) * px;
            int na = tabs.size() - voor, meer = schuif == 0 ? 0 : 1 + (int) Math.abs(schuif);
            List<String> ring = m.cycleFilters();
            int hier = ring.indexOf(m.filter);
            c.save();
            c.clipRect(tab.left - voor * klein, oy, tab.right + na * klein, oy + kop);
            for (int d = -voor - meer; d <= na + meer; d++) {
                if (d == 0)
                    continue;
                float x = (d < 0 ? tab.left + d * klein : tab.right + (d - 1) * klein - 2) + opzij;
                RectF r = new RectF(x, oy + 10, x + klein + 2, oy + kop);
                String code = verder(ring, hier, d);
                tabblad(c, r, ("Ga naar " + naam(code)).equals(v.druk) ? Papier.accent : mix(Papier.map, Papier.kaart, .45f), false);
                // the open tab and its shadow cover a strip of the one beside it; the name stands in what is left
                boolean onder = r.left < tab.right && r.right > tab.right, boven = r.left < tab.left && r.right > tab.left + 3;
                float l = onder ? tab.right + px * 2 : r.left, re = boven ? tab.left : onder ? r.right - 2 : r.right;
                if (re - l > klein * .4f)
                    buur(c, code, (l + re) / 2, r.top + (r.height() - 2) / 2, re - l - px * (onder ? 2 : 4));
            }
            c.restore();
        }
        c.drawRect(ox, oy + kop - px, ox + b, oy + kop, fill(Papier.rand));
        // the open tab is part of the page; it rises when another one is opened
        float t = Motion.enabled() && schuif == 0 ? Math.min(1, (nu - tabSinds) / 130f) : 1;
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
            float over = open.width() - 38, vol = Plank.breed(T.ui(v.filterName()), 14.4f);
            // picture and name stand in the middle together and come along with the tabs
            float x = open.left + Math.max(0, (over - vol) / 2) + Math.round(schuif * open.width() * .5f / px) * px;
            c.save();
            c.clipRect(open.left + px, open.top, open.right - px, open.bottom);
            icon(c, tabPrent(code), x + 18, my, 18, kleur);
            text(c, T.ui(v.filterName()), x + 32, my, Math.max(11, Math.min(14, 14 * over / vol)), over, kleur, black, false);
            c.restore();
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
            if (toetsen) {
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
            icon(c, "filter", in.left + 13, in.centerY(), 14, k);
        text(c, T.ui("Filter"), in.left + (toetsen ? 26 : 23), in.centerY(), 13, in.right - in.left - (toetsen ? 28 : 25), k, black, false);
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

    // ---- What lies still and what moves ----
    /** Everything that lies still, as one picture; the covers and tags, which slide along with L1 and R1; and the arrows. */
    private final Laag grond = new Laag("grond", true), schap = new Laag("schap", false), pijlen = new Laag("pijlen", false);
    /** The page in parts; from HOES on every place on the shelf is one of its own. */
    private static final int KOP = 0, LEEG = 1, STROOKJE = 2, DOCK = 3, HOES = 4;
    /** Lies in the ground, moves by itself, or stands loose because it is chosen. */
    private static final int VAST = 0, LOS = 1, GEKOZEN = 2;
    /** Whether a part asked for another picture the last time it was drawn. */
    private boolean[] leeft = new boolean[HOES];
    /** Where every part was when the ground was drawn. */
    private int[] waar = new int[HOES];
    private boolean vuil = true, klok, glijdt;
    private long keur;
    private String merk = "";
    // The page as it is in this picture
    private long nu;
    private int eind, hot, toon;
    private float opzij;

    /** Something changed: nothing that was kept counts any more. */
    void vuil() {
        vuil = true;
    }
    /** Only time has passed. */
    void tik() {
        klok = true;
    }
    /** The whole page on the canvas of its view, which is not shifted or scaled yet. */
    void beeld(Canvas c, int w, int hoog) {
        boolean nieuw = vuil || !klok;
        vuil = klok = false;
        if (!Laag.kan(c)) {
            vuil = true;
            v.papier(c);
            c.save();
            v.zet(c);
            teken(c);
            c.restore();
            return;
        }
        stand();
        boolean schaft = !m.rows.isEmpty() && !v.listScroll();
        int delen = HOES + (schaft ? v.per() : 0);
        if (leeft.length != delen) {
            leeft = Arrays.copyOf(leeft, delen);
            waar = new int[delen];
            nieuw = true;
        }
        leeft[KOP] |= schuif != 0;
        String zo = v.first + " " + eind + ' ' + toon + ' ' + Papier.versie + ' ' + Papier.accent;
        if (nieuw || nu - keur > Delen.KEUR || !zo.equals(merk) || glijdt != (schuif != 0) || schaft && !losGenoeg()
                || grond.moet(w, hoog)) {
            merk = zo;
            keur = nu;
            glijdt = schuif != 0;
            for (int i = 0; i < delen; i++) waar[i] = i >= HOES && gekozen(i) ? GEKOZEN : leeft[i] || i >= HOES && klapt(i - HOES) ? LOS : VAST;
            grond.vuil();
            schap.vuil();
            pijlen.vuil();
        }
        grond.teken(c, w, hoog, r -> {
            v.papier(r);
            if (schaft) {
                r.save();
                v.zet(r);
                linialen(r);
                r.restore();
                if (!glijdt) {
                    schap.opzij(0);
                    schap.teken(r, w, hoog, this::schap);
                }
            }
            r.save();
            v.zet(r);
            for (int i = 0; i < HOES; i++)
                if (waar[i] == VAST)
                    deel(r, i);
            r.restore();
        });
        if (glijdt && schaft) {
            c.save();
            c.clipRect(v.getPaddingLeft() + ox * v.scale, v.getPaddingTop() + top * v.scale, v.getPaddingLeft() + (ox + b) * v.scale,
                    v.getPaddingTop() + onder * v.scale);
            schap.opzij(Math.round(opzij * v.scale));
            schap.teken(c, w, hoog, this::schap);
            c.restore();
        }
        c.save();
        v.zet(c);
        for (int i = 0; i < HOES; i++)
            if (waar[i] != VAST)
                deel(c, i);
        if (schaft) {
            c.save();
            c.clipRect(ox, top, ox + b, onder);
            for (int i = HOES; i < delen; i++)
                if (waar[i] != VAST)
                    deel(c, i);
            ervoor(c);
            c.restore();
            pijlen.hier(c, w, hoog, this::zijkant);
        }
        c.restore();
        // a part that came to rest goes back into the ground, and one that began to move comes out of it
        for (int i = 0; i < delen; i++) vuil |= waar[i] != GEKOZEN && leeft[i] != (waar[i] == LOS);
    }
    /** The chosen cover, the one before it, and the neighbour of both that lies over their right edge. */
    private boolean gekozen(int deel) {
        int p = deel - HOES, i = v.first + p;
        return i == hot || i == v.prevHotIdx || p % v.cols > 0 && (i - 1 == hot || v.prevHotIdx >= 0 && i - 1 == v.prevHotIdx);
    }
    /** Every cover that moves now stands loose already. */
    private boolean losGenoeg() {
        for (int i = HOES; i < waar.length; i++)
            if (waar[i] == VAST && (gekozen(i) || klapt(i - HOES)))
                return false;
        return true;
    }
    /** Draws one part, and remembers whether it asks for another picture. */
    private void deel(Canvas c, int i) {
        boolean beeld = v.needsFrame, straks = v.gevraagd;
        v.needsFrame = v.gevraagd = false;
        if (i == KOP)
            kop(c);
        else if (i == LEEG)
            open(c);
        else if (i == STROOKJE)
            strook(c);
        else if (i == DOCK)
            Plank.dock(c, v, dockL, dockT, dockStap, dockH, dockR3);
        else if (v.first + i - HOES < eind)
            hoes(c, v.first + i - HOES);
        leeft[i] = v.needsFrame && Motion.enabled() || v.gevraagd || i == KOP && schuif != 0;
        v.needsFrame |= beeld;
        v.gevraagd |= straks;
    }
    /** The tags and the covers that stand still, where they are without L1 and R1. */
    private void schap(Canvas c) {
        float ver = opzij;
        opzij = 0;
        c.save();
        v.zet(c);
        if (!glijdt)
            c.clipRect(ox, top, ox + b, onder);
        prijzen(c);
        for (int i = HOES; i < waar.length; i++)
            if (waar[i] == VAST)
                deel(c, i);
        c.restore();
        opzij = ver;
    }

    // ---- Shelf ----
    /** The page all at once, in the order in which the paper lies. */
    void teken(Canvas c) {
        stand();
        kop(c);
        if (m.rows.isEmpty())
            leeg(c);
        else if (!v.listScroll()) {
            linialen(c);
            c.save();
            c.clipRect(ox, top, ox + b, onder);
            prijzen(c);
            open(c);
            for (int i = v.first; i < eind; i++) hoes(c, i);
            ervoor(c);
            c.restore();
            zijkant(c);
        }
        strook(c);
        Plank.dock(c, v, dockL, dockT, dockStap, dockH, dockR3);
    }
    private void linialen(Canvas c) {
        float in = rail * .42f;
        for (int r = 0; r < v.lines; r++)
            Papier.liniaal(c, ox + in, lat(r), ox + b - in, Plank.LAT);
    }
    /** Brings the clocks of this page up to date, before anything is drawn. */
    private void stand() {
        nu = SystemClock.uptimeMillis();
        if (!v.filterName().equals(tabSleutel)) {
            // going along with L1 and R1 the name comes from the side; only a jump makes the tab rise
            if (tabSleutel != null && schuif == 0)
                tabSinds = nu;
            tabSleutel = v.filterName();
        }
        schuiven(nu);
        float px = Papier.korrel / v.scale;
        opzij = Math.round(schuif * kolom * .5f / px) * px;
        eind = Math.min(m.rows.size(), v.first + v.per());
        hot = toon = -1;
        if (m.rows.isEmpty()) {
            bladSleutel = "";
            gezien = 0;
            return;
        }
        if (v.listScroll())
            return;
        int duur = 190 + v.cols * 24 + v.lines * 40;
        if (v.pageSlideAt > 0 && nu - v.pageSlideAt > duur)
            v.pageSlideAt = 0;
        if (nieuwOp > 0 && nu - nieuwOp > duur)
            nieuwOp = 0;
        // the page unfolds for a choice, not again for every source that comes in with a few more games
        String sleutel = m.filter + "|" + m.query + "|" + m.sortMode + "|" + m.genreFilter + "|" + m.regionFilter + "|" + v.first + "|" + v.cols;
        if (!sleutel.equals(bladSleutel)) {
            bladSleutel = sleutel;
            if (Motion.enabled() && schuif == 0)
                v.pageSlideAt = nu;
            nieuwOp = 0;
        } else if (eind - v.first > gezien && Motion.enabled()) {
            // more covers for the same page: only those come up
            nieuwVan = gezien;
            nieuwOp = nu;
        }
        gezien = eind - v.first;
        boolean kies = m.focus < 0 && m.topFocus < 0 && (wijs || m.controls.keys);
        hot = kies && m.index >= v.first && m.index < eind ? m.index : -1;
        // with a finger no slip comes up, but the shelf does show which game the pop-up page is about
        toon = hot >= 0 ? hot : toneel && m.focus < 0 && m.topFocus < 0 && m.index >= v.first && m.index < eind ? m.index : -1;
        v.advanceCardLift(hot);
    }
    /** Middle of a place on the shelf. */
    private float plekX(int p) {
        return eersteX() + (p % v.cols + .5f) * kolom + opzij;
    }
    private void prijzen(Canvas c) {
        boolean gemengd = !Systems.entries.containsKey(m.filter);
        for (int i = v.first; i < eind; i++) {
            int p = i - v.first;
            Catalog.Group rijtje = m.rows.get(i);
            if (showTitles) {
                float width = kolom - 11;
                titles.get(displayTitle(rijtje.first()), width).draw(c, plekX(p),
                        lat(p / v.cols) + Plank.LAT + labelHeight * .5f, width, i == toon);
                continue;
            }
            // the pop-up page already tells this about the chosen game
            if (i == toon && (toneel || m.dual()))
                continue;
            Plank.prijs(c, m, rijtje.first(), plekX(p), lat(p / v.cols) + Plank.LAT + 5, kolom - 4, gemengd, rijtje.available());
        }
    }
    /** The places without a cover. */
    private void open(Canvas c) {
        if (m.rows.isEmpty()) {
            leeg(c);
            return;
        }
        if (v.listScroll())
            return;
        c.save();
        c.clipRect(ox, top, ox + b, onder);
        if (Showcase.laadt(m) && eind - v.first < v.per()) {
            for (int i = eind - v.first; i < v.per(); i++)
                vakje(c, i, opzij, nu);
            v.straks(110);
        } else
            spullen(c, eind - v.first);
        c.restore();
    }
    /** Whether the cover on this place is still unfolding from the paper. */
    private boolean klapt(int p) {
        return v.pageSlideAt > 0 || p >= nieuwVan && nieuwOp > 0;
    }
    private float uitgeklapt(int p) {
        if (!klapt(p))
            return 1;
        v.needsFrame = true;
        float t = (nu - (v.pageSlideAt > 0 ? v.pageSlideAt : nieuwOp) - p % v.cols * 24 - p / v.cols * 40) / 190f;
        return t <= 0 ? .02f : t >= 1 ? 1 : 1 - (1 - t) * (1 - t) * (float) Math.cos(t * 5);
    }
    private void hoes(Canvas c, int i) {
        int p = i - v.first;
        Catalog.Game g = m.rows.get(i).first();
        float x = plekX(p), voet = lat(p / v.cols), om = !toneel && !m.dual() ? 0 : i == hot ? v.activeLift : i == v.prevHotIdx ? v.prevLift : 0;
        Plank.hoes(c, v, g, x, voet, cardW, cardH, om, uitgeklapt(p), i == v.drukTegel);
        if (i != hot && m.dual())
            Plank.strookje(c, m, g, x, voet, cardW, cardH, om, toetsen, kolom / 2 - 2);
    }
    /** What lies over the covers: the cutting line, the slip of the chosen one, and Dop. */
    private void ervoor(Canvas c) {
        float px = Papier.px(c);
        if (toon >= 0) {
            int p = toon - v.first;
            float x = plekX(p), voet = lat(p / v.cols), staat = hot >= 0 ? uitgeklapt(p) : 1;
            float[] q = Plank.maat(m.rows.get(toon).first(), cardW, cardH);
            v.kniplijn(c, new RectF(x - q[0] / 2 - 5, voet - q[1] - 5, x + q[0] / 2 + 5 + px * 2, voet + px), Papier.inkt);
            // over the cutting line, because it may stick out
            if (hot >= 0 && staat > .9f && m.dual())
                Plank.strookje(c, m, m.rows.get(hot).first(), x, voet, cardW, cardH, v.activeLift, toetsen, kolom / 2 - 2);
            dop(c, x - opzij - q[0] / 2 - 8, p / v.cols, nu);
        }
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
    /** Dop goes to the chosen game himself: along the ruler, and by rope when it stands on another shelf. */
    private void dop(Canvas c, float doel, int r, long nu) {
        float px = Papier.px(c), maat = 16 * px * Math.max(1, Math.round(24 / (16 * px))), stip = maat / 16;
        doel = Math.max(ox + maat * .42f, doel - maat * .22f);
        boolean loop = Motion.enabled();
        int blad = Math.round(b) * 31 + v.lines;
        if (!loop || kRij >= 0 && kMaat != blad) {
            // stand still, or another layout: he is simply there
            kx = doel;
            kRij = r;
            touw = 0;
        } else if (kRij < 0 || kPagina != v.first) {
            // on a page that was turned he comes in from the side
            kx = kRij >= 0 && kPagina > v.first ? ox + b + maat * .5f : ox - maat * .5f;
            kRij = r;
            touw = 0;
        }
        kMaat = blad;
        kPagina = v.first;
        float dt = Math.min(.05f, (nu - kTijd) / 1000f), ver = doel - kx, op = r - kRij;
        kTijd = nu;
        // the further behind he is, the harder he runs
        float weg = Math.abs(ver) + Math.abs(op) * rij, stap = Math.max(150, weg * 4.5f) * dt;
        boolean hangt = kRij != Math.round(kRij);
        String pose;
        int nr = 0;
        if (!hangt && Math.abs(ver) > .6f) {
            kLinks = ver < 0;
            kx += Math.abs(ver) <= stap ? ver : Math.signum(ver) * stap;
            pose = Dop.REN;
            nr = (int) (nu / (weg > 150 ? 35 : 60) % 60000);
        } else if (op != 0) {
            // hand over hand up, and down in one slide
            kLinks = false;
            kRij = Math.abs(op) * rij <= stap ? r : kRij + Math.signum(op) * stap / rij;
            pose = Dop.KLIM;
            nr = op > 0 ? 0 : Math.floorMod((int) (kRij * rij / (stip * 3)), 4);
            if (kRij == r)
                kLand = nu;
        } else {
            kx = doel;
            kLinks = false;
            pose = loop && nu - kLand < 110 ? Dop.LAND : loop && !v.stil() && nu / 170 % 17 == 0 ? Dop.DICHT : Dop.RUST;
            // who stays with a game for a moment gets his balloon to see, once
            long stil = nu - kStil - KUNST_NA;
            if (loop && kStil > 0 && stil >= 0 && stil < (long) Dop.aantal(false, Dop.KUNST) * Dop.STAP && !v.stil()) {
                pose = Dop.KUNST;
                nr = (int) (stil / Dop.STAP);
                v.straks((int) (Dop.STAP - stil % Dop.STAP));
            }
        }
        if (kRij != r) {
            // the rope hangs ready before he gets there
            touwX = kRij != Math.round(kRij) ? kx : doel;
            touwVan = Math.min((int) Math.floor(kRij), r);
            touwTot = Math.max((int) Math.ceil(kRij), r);
            touw = Math.min(1, touw + dt / .09f);
        } else
            touw = loop ? Math.max(0, touw - dt / .14f) : 0;
        if (kRij != r || touw > 0 || Math.abs(doel - kx) > .6f || loop && nu - kLand < 110) {
            v.needsFrame = true;
            kStil = nu;
        }
        if (touw > 0) {
            float x = Papier.stipX(touwX + stip * 4), t = Papier.stipY(lat(touwVan) - stip * 2), e = t + (lat(touwTot) - stip - t) * touw;
            c.drawRect(x - stip, t, x + stip * 2, e, fill(Papier.rand));
            for (int i = 0; t + (i * 2 + 1) * stip < e - stip; i++)
                c.drawRect(x, t + (i * 2 + 1) * stip, x + stip, Math.min(e - stip, t + (i * 2 + 3) * stip), fill(i % 2 == 0 ? Papier.GOUD : 0xffd79f63));
        }
        float voet = kRij == Math.round(kRij) ? lat(Math.round(kRij)) : Papier.stipY(top + (kRij + 1) * rij - Plank.LAT - labelHeight);
        if (pose.equals(Dop.REN) && weg > 150) {
            // dust, only when he really has to hurry
            float achter = kLinks ? 1 : -1;
            int k = (int) (nu / 60 % 3);
            for (int i = 0; i < 2; i++) {
                float x = kx + achter * (7 + i * 4 + k) * stip, y = voet - (1 + k + i) * stip;
                c.drawRect(x - stip, y - stip, x + stip, y + (i == 0 ? stip : 0), fill(Papier.zacht));
            }
        }
        Dop.klein(c, pose, nr, kx, voet, maat, kLinks);
    }
    /** Beside the covers: leaf through the pages. */
    private void zijkant(Canvas c) {
        float y = lat(0) + (Plank.LAT + labelHeight) / 2 + 10;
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
        String tel = T.ui(ArchiveFlow.count(m));
        // with two screens the news stands once, on the other one; here only the counters
        boolean duo = m.dual(), laadt = m.pending > 0 || m.blueLoadingMore || m.browser.here() && m.browser.loading;
        String nieuw = duo || alles == 0 && laadt && !meldt ? "" : m.hasActiveDownload() && m.bericht().isEmpty() ? "↓ " + Showcase.haalt(m) : m.banner();
        float telB = alles == 0 ? 0 : Math.min(b * .3f, Plank.breed(tel, 12.5f) + 2), midden = 0;
        // on a screen without a pop-up page the name of the chosen game stands here
        String titel = !toneel && !duo && wijs && m.game() != null && m.focus < 0 ? displayTitle(m.game()) : "";
        if (alles > 0)
            text(c, tel, r - telB / 2, y, 12.5f, telB, Papier.inkt2, bold, true);
        int n = Math.min(pag, 9);
        String pagTekst = pag > 9 ? (v.page() + 1) + " / " + pag + (m.canLoadMoreBlue() || m.blueLoadingMore ? " +" : "") : "";
        float stap = px * 6;
        if (pag > 1)
            midden = pag > 9 ? Plank.breed(pagTekst, 13) + 8 : n * stap;
        float maxMx = r - telB - midden / 2 - 10;
        float mx = b < 480 && !nieuw.isEmpty() ? Math.min(r - telB - 34, maxMx) : Math.min(ox + b / 2, maxMx);
        if (pag > 1) {
            if (pag > 9) {
                text(c, pagTekst, mx, y, 13, midden, Papier.inkt, black, true);
            } else {
                float x = mx - (n - 1) * stap / 2;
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
        // how far a download is comes from the clock, not from a change on this page
        if (nieuw.startsWith("↓"))
            v.straks(500);
        if (!nieuw.isEmpty())
            Plank.nieuws(c, v, nieuw, new RectF(l, y - 9.5f, (midden > 0 ? mx - midden / 2 - 8 : r - telB - 10), y + 9.5f), laadt);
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
                float opzij = Math.round(schuif * kolom * .5f / px) * px;
                c.save();
                c.clipRect(ox, top, ox + b, onder);
                for (int i = 0; i < v.cols * v.lines; i++)
                    vakje(c, i, opzij, nu);
                c.restore();
            }
            v.straks(110);
            // where nothing else says so, Dop runs for it
            if (uitleg) {
                float x = loop ? ox - maat + (nu % 3200) / 3200f * (b + maat * 2) : mx;
                c.save();
                c.clipRect(ox, top, ox + b, onder);
                Dop.klein(c, Dop.REN, Dop.tik(Dop.STAP), x, voet, maat, false);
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
            Dop.teken(c, Dop.RUST, 0, mx, my - 34, maat * 1.5f, false);
            text(c, T.ui(t[0]), mx, my - 16, 26, b - 24, Papier.inkt, display, true);
            lines(c, T.ui(t[1]), mx, my + 12, b - 40, 34, 14, 2, Papier.inkt2, bold);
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
        float w = Math.min(b - 30, Plank.breed(T.ui(t[2]), 16) + (toetsen ? 62 : 36));
        knop(c, new RectF(mx - w / 2, my - 19, mx + w / 2, my + 19), t[2]);
    }
    private void vakje(Canvas c, int i, float opzij, long nu) {
        float x = ox + rail + (i % v.cols + .5f) * kolom + opzij, y = lat(i / v.cols), w = Math.min(cardW, cardH * .72f);
        wacht(c, new RectF(x - w / 2, y - cardH, x + w / 2, y), i, nu);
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
        RectF in = Papier.knop(c, r, 8, Papier.accent, 2, naam.equals(v.druk) ? 1 : 0);
        float extra = toetsen ? 24 : 0;
        text(c, T.ui(naam), in.centerX() - extra / 2, in.centerY(), 16, in.width() - extra - 14, Papier.opAccent, black, true);
        if (toetsen)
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
            v.gridHit(tab.left, t, tab.width(), k, v.filterName(), () -> m.platforms.browse(""));
            v.gridHit(r1.left - 1, t, r1.width() + 4, k, "Volgend systeem", () -> m.shift(1));
        } else
            v.gridHit(tab.left, t, tab.width(), k, "Systeem · " + v.filterName(), () -> m.platforms.browse(""));
        for (int i = 0; i < tabs.size(); i++) {
            String code = tabs.get(i);
            int ver = tabVer.get(i);
            RectF r = tabVak.get(i);
            v.gridHit(r.left, t, r.width(), k, "Ga naar " + naam(code), () -> {
                m.playSfx(SoundEngine.TAB);
                if ("Alles".equals(code))
                    m.goHome();
                else
                    m.changeFilter(code);
                if (code.equals(m.filter))
                    stapOpzij(ver);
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
        // two halves side by side: each selects its own view mode explicitly
        v.gridHit(wissel.left - 2, t, wissel.width() / 2 + 2, k, "Weergave: Raster", () -> {
            if (m.listView()) {
                m.playSfx(SoundEngine.TAB);
                m.setListView(false);
            }
        });
        v.gridHit(wissel.centerX(), t, wissel.width() / 2 + 2, k, "Weergave: Rij", () -> {
            if (!m.listView()) {
                m.playSfx(SoundEngine.TAB);
                m.setListView(true);
            }
        });
        v.gridHit(filter.left - 2, t, filter.width() + 8, k, "Sorteren & filteren", m::sortFilterMenu);
        v.gridHit(ox, onder - 2, b, STROOK + 4,
                m.canLoadMoreBlue() && (m.dual() || m.banner().isEmpty()) ? "Meer spellen laden" : "Status", () -> {
            if (m.laadMis || !m.dual() && !m.banner().isEmpty())
                m.statusMenu();
            else if (m.canLoadMoreBlue())
                m.loadMoreBlue();
            else if (m.directPages.archiveFailed > 0)
                m.statusMenu();
        });
        if (m.rows.isEmpty())
            v.gridHit(ox, top, b, onder - top - 2, Showcase.leeg(m)[2], m::emptyAction);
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
    }
}
