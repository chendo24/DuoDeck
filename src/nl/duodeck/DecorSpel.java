package nl.duodeck;

import java.util.Map;

/** Pages for places where you play: speelhal, casino, kermis, speeltuin, doolhof. */
final class DecorSpel {
    private static final int WIT = 0xfff7f9fc, HOUT = 0xffa8693a, INKT = 0xff20243a, GOUD = 0xffffc62e, ROOD = 0xffe0453f, DRAAD = 0xff8b93ad;

    static void voegToe(Map<String, Decor.Maker> soorten) {
        soorten.put("speelhal", DecorSpel::speelhal);
        soorten.put("casino", DecorSpel::casino);
        soorten.put("kermis", DecorSpel::kermis);
        soorten.put("speeltuin", DecorSpel::speeltuin);
        soorten.put("doolhof", DecorSpel::doolhof);
    }
    private static int links(Decor.Vel v) {
        return v.doos - v.doosB / 2;
    }
    private static int rechts(Decor.Vel v) {
        return v.doos + v.doosB / 2;
    }
    /** Where the top of the box will be. */
    private static int boven(Decor.Vel v) {
        return (int) Math.round(v.h * .865 - v.doosB / .82);
    }
    private static boolean smal(Decor.Vel v) {
        return v.w - 2 * Decor.RUIM < v.h * 1.2f;
    }
    /** Squared wall paper in one deep colour of the cover. */
    private static void wand(Decor.Vel v, int kleur, int lijn) {
        v.lucht.vlak(0, 0, v.w, v.grond, kleur);
        for (int x = v.doos % 11; x < v.w; x += 11) v.lucht.vlak(x, 0, 1, v.grond, lijn);
        for (int y = v.grond % 11; y < v.grond; y += 11) v.lucht.vlak(0, y, v.w, 1, lijn);
    }

    // ---- Arcade ----
    /** A cabinet seen a little from the left: front, dark side, marquee, tube, joystick and coin door. */
    private static void kast(Stip s, Decor.Vel v, int x, int voet, int ho, int kleur, int accent, int beeld) {
        int b = Math.max(18, ho * 2 / 5), z = b / 3, d = v.donker(kleur, .38f), top = voet - ho;
        int paneel = top + ho * 56 / 100;
        // side with its painted stripe
        s.veelhoek(d, x + b, top, x + b + z, top + 5, x + b + z, voet - 4, x + b, voet);
        s.veelhoek(d, x + b, paneel - 4, x + b + z + 3, paneel + 2, x + b + z, paneel + 9, x + b, paneel + 7);
        s.veelhoek(v.donker(accent, .2f), x + b, top + ho / 4, x + b + z, top + ho / 2, x + b + z, top + ho / 2 + 7, x + b, top + ho / 4 + 7);
        s.vlak(x, top, b, ho, kleur);
        s.vlak(x, top, 2, ho, v.lichter(kleur, .3f));
        // marquee
        int licht = v.nacht ? Scene.mix(v.k.fel, 0xffffffff, .35f) : v.lichter(accent, .35f);
        s.vlak(x + 1, top + 2, b - 2, 8, licht);
        for (int i = 3; i < b - 4; i += 5) s.vlak(x + i, top + 4, 3, 4, i % 2 == 0 ? accent : v.donker(accent, .25f));
        // tube
        int sy = top + 13, sh = paneel - sy - 3, sb = b - 6, sx = x + 3;
        int donkerBeeld = v.nacht ? 0xff172060 : 0xff232a55;
        s.vlak(x + 1, sy - 2, b - 2, sh + 4, INKT);
        s.vlak(sx, sy, sb, sh, donkerBeeld);
        int c1 = v.nacht ? 0xff6ff6ff : 0xff5fd8ee, c2 = v.nacht ? 0xffff7ad9 : 0xffee78c4, c3 = v.nacht ? 0xfffff07a : 0xffffd95a;
        if (beeld % 3 == 0) {
            for (int r = 0; r < 3; r++)
                for (int i = 1; i + 3 <= sb; i += 4) s.vlak(sx + i, sy + 2 + r * 3, 3, 2, r == 0 ? c2 : r == 1 ? c3 : c1);
            s.vlak(sx + sb / 2 + 2, sy + sh - 8, 2, 2, WIT);
            s.vlak(sx + sb / 2 - 4, sy + sh - 3, 8, 2, c1);
        } else if (beeld % 3 == 1) {
            for (int i = 0; i < 9; i++) s.zet(sx + 1 + i * 7 % Math.max(1, sb - 2), sy + 1 + i * 5 % Math.max(1, sh - 2), i % 2 == 0 ? WIT : c3);
            int mx = sx + sb / 2, my = sy + sh / 2;
            s.veelhoek(c3, mx, my - 7, mx + 2, my - 2, mx + 7, my - 2, mx + 3, my + 1, mx + 5, my + 6, mx, my + 3, mx - 5, my + 6, mx - 3, my + 1,
                    mx - 7, my - 2, mx - 2, my - 2);
        } else {
            for (int y = sy + 1; y < sy + sh - 1; y += 4) s.vlak(sx + sb / 2, y, 1, 2, 0xff6b74b0);
            s.vlak(sx + 1, sy + 3, 2, 8, c1);
            s.vlak(sx + sb - 3, sy + sh - 11, 2, 8, c2);
            s.rond(sx + sb * .68, sy + sh * .35, 2.2, c3);
        }
        s.lijn(sx + 1, sy + 5, sx + 5, sy + 1, 1, 0xffaab4e8);
        // control panel sticking out
        int blad = v.lichter(kleur, .45f);
        s.veelhoek(blad, x, paneel - 1, x + b, paneel - 1, x + b + 3, paneel + 5, x - 3, paneel + 5);
        s.vlak(x - 3, paneel + 5, b + 6, 3, v.donker(kleur, .2f));
        s.vlak(x + 4, paneel - 4, 2, 7, INKT);
        s.rond(x + 5, paneel - 5, 2.6, ROOD);
        int[] knop = {GOUD, 0xff3fbf6a, 0xff4a8ee8};
        for (int i = 0; i < 3 && x + 10 + i * 4 < x + b - 1; i++) s.vlak(x + 10 + i * 4, paneel + 1 + i % 2, 3, 2, knop[i]);
        // coin door and plinth
        int my = paneel + 12;
        s.vlak(x + b / 2 - 5, my, 11, voet - my - 5, v.donker(kleur, .22f));
        s.vlak(x + b / 2 - 3, my + 2, 2, 5, GOUD);
        s.vlak(x + b / 2 + 2, my + 2, 2, 5, GOUD);
        s.vlak(x, voet - 3, b, 3, INKT);
    }
    private static void kruk(Stip s, Decor.Vel v, int x, int voet, int kleur) {
        int chroom = v.kl(0xffc9d2df, .05f), dof = v.donker(chroom, .35f);
        s.vlak(x - 1, voet - 17, 3, 16, chroom);
        s.vlak(x + 1, voet - 17, 1, 16, dof);
        s.ovaal(x + .5, voet - 2, 9, 3, dof);
        s.vlak(x - 5, voet - 8, 11, 2, dof);
        s.ovaal(x + .5, voet - 17, 11, 4, v.donker(kleur, .3f));
        s.ovaal(x + .5, voet - 20, 11, 4, kleur);
        s.ovaal(x - 2, voet - 21, 5, 1.5, v.lichter(kleur, .4f));
    }
    private static void munten(Stip s, Decor.Vel v, int x, int voet, int n) {
        int goud = v.kl(GOUD, .05f);
        for (int i = 0; i < n; i++) {
            s.ovaal(x, voet - i * 3, 6, 2.6, v.donker(goud, .28f));
            s.ovaal(x, voet - i * 3 - 1, 6, 2, goud);
        }
        s.vlak(x - 2, voet - n * 3 + 1, 3, 1, v.lichter(goud, .5f));
    }
    /** A row of arcade cabinets, a pinball table, a neon joystick, a string of lamps and a party carpet. */
    private static void speelhal(Decor.Vel v) {
        int t = Math.round(Kleuren.tint(v.k.basis));
        int muur = Kleuren.hsv(t, .42f, v.nacht ? .14f : .50f), voeg = Kleuren.hsv(t, .4f, v.nacht ? .20f : .57f);
        wand(v, muur, voeg);
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0);
        int[] neon = v.nacht ? new int[] {Scene.mix(v.k.fel, 0xffffffff, .25f), 0xff6ff6ff, 0xffff7ad9}
                : new int[] {v.lichter(v.k.fel, .2f), 0xff9af2f8, 0xffffa6e2};
        // carpet
        int tapijt = Kleuren.hsv(t + 25, .5f, v.nacht ? .2f : .36f);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, tapijt);
        for (int y = v.grond + 3, rij = 0; y < v.h; y += 5 + rij++) {
            int stap = 17 + rij * 5;
            for (int x = (rij % 2) * stap / 2 - 4; x < v.w; x += stap) {
                int k = v.donker(neon[Math.abs(x + rij) % 3], v.nacht ? .45f : .2f), m = 1 + rij / 3;
                switch (v.r.nextInt(3)) {
                    case 0:
                        v.lucht.veelhoek(k, x, y + 2 * m, x + 2 * m, y - 1, x + 4 * m, y + 2 * m);
                        break;
                    case 1:
                        v.lucht.lijn(x, y + m, x + 2 * m, y, m, k);
                        v.lucht.lijn(x + 2 * m, y, x + 4 * m, y + m, m, k);
                        break;
                    default:
                        v.lucht.veelhoek(k, x, y + m, x + 2 * m, y - 1, x + 4 * m, y + m, x + 2 * m, y + 2 * m + 1);
                }
            }
        }
        v.lucht.vlak(0, v.grond, v.w, 2, neon[0]);
        // lamps along the top
        v.hemel.vlak(0, 3, v.w, 2, INKT);
        for (int x = 4, i = 0; x < v.w; x += 12, i++) {
            int y = 7 + (i % 4 == 1 || i % 4 == 2 ? 2 : 0);
            v.hemel.vlak(x, 4, 1, y - 4, INKT);
            v.hemel.rond(x + .5, y + 1, 2.8, neon[i % 3]);
        }
        // neon joystick sign above the box
        int bo = boven(v), nx = v.doos, ny = Math.max(19, bo - 11);
        v.hemel.vlak(nx - 14, 4, 1, ny - 9, DRAAD);
        v.hemel.vlak(nx + 14, 4, 1, ny - 9, DRAAD);
        v.hemel.vlak(nx - 23, ny - 10, 47, 22, INKT);
        v.hemel.vlak(nx - 20, ny - 13, 41, 3, INKT);
        v.hemel.veelhoek(neon[1], nx - 19, ny + 9, nx - 14, ny + 3, nx + 1, ny + 3, nx + 6, ny + 9);
        v.hemel.lijn(nx - 6, ny + 2, nx - 10, ny - 5, 3, WIT);
        v.hemel.rond(nx - 11, ny - 6, 5.5, neon[2]);
        v.hemel.rond(nx - 13, ny - 8, 1.6, WIT);
        v.hemel.rond(nx + 8, ny + 3, 3.6, neon[0]);
        v.hemel.rond(nx + 17, ny - 2, 3.6, neon[2]);
        for (int i = -18; i <= 18; i += 6) v.hemel.vlak(nx + i, ny - 12, 2, 2, neon[0]);
        // a back row, faded into the wall
        int ho = Math.round(v.h * .40f);
        for (int x = v.doos % 30 - 30, i = 0; x < v.w; x += 30, i++) {
            int k = Scene.mix(i % 2 == 0 ? b : a, muur, .55f), top = v.grond - ho;
            v.ver.vlak(x, top, 24, ho + 2, k);
            v.ver.vlak(x + 20, top, 4, ho + 2, v.donker(k, .3f));
            v.ver.vlak(x + 3, top + 2, 17, 5, Scene.mix(neon[i % 3], muur, .3f));
            v.ver.vlak(x + 3, top + 10, 17, 16, Scene.mix(INKT, muur, .2f));
            v.ver.vlak(x + 6 + i * 3 % 8, top + 14, 3, 3, Scene.mix(neon[(i + 1) % 3], muur, .2f));
            v.ver.vlak(x + 8, top + 20, 7, 2, Scene.mix(neon[(i + 2) % 3], muur, .2f));
            v.ver.vlak(x, top + 29, 24, 3, v.lichter(k, .2f));
        }
        int voet = v.grond + 7, l = links(v), hoog = Math.round(v.h * .50f);
        kast(v.midden, v, l - 34, voet, hoog, a, f, 0);
        kast(v.midden, v, l - 68, voet - 2, hoog - 3, b, f, 1);
        kast(v.midden, v, rechts(v) + 9, voet, hoog - 2, f, b, 2);
        kast(v.midden, v, l - 184, voet - 2, hoog - 4, a, b, 2);
        kast(v.midden, v, l - 218, voet, hoog, b, f, 0);
        kast(v.midden, v, rechts(v) + 45, voet - 2, hoog - 5, a, f, 1);
        flipper(v.midden, v, l - 136, voet + 2, neon);
        // stool and coins
        kruk(v.voor, v, l - 17, v.h - 2, f);
        munten(v.voor, v, l - 40, v.h - 4, 4);
        munten(v.voor, v, l - 53, v.h - 3, 2);
        munten(v.voor, v, l - 96, v.h - 4, 3);
        kruk(v.voor, v, l - 118, v.h - 2, b);
        munten(v.voor, v, rechts(v) + 14, v.h - 4, 3);
        munten(v.voor, v, rechts(v) + 27, v.h - 3, 2);
    }
    /** A pinball table from the side: back box at the left, sloping cabinet on four legs. */
    private static void flipper(Stip s, Decor.Vel v, int x, int voet, int[] neon) {
        int k = v.kl(v.k.tweede, 0), d = v.donker(k, .35f), chroom = v.kl(0xffc9d2df, .05f), f = v.kl(v.k.fel, 0);
        int hoog = Math.round(v.h * .22f), y = voet - hoog;
        for (int[] p : new int[][] {{6, 4}, {48, 10}}) {
            s.vlak(x + p[0] + 5, y + p[1], 2, voet - y - p[1] - 3, v.donker(chroom, .45f));
            s.vlak(x + p[0], y + p[1], 3, voet - y - p[1], chroom);
            s.vlak(x + p[0] - 1, voet - 2, 5, 2, INKT);
        }
        // back box
        int bt = y - 36;
        s.vlak(x, bt, 17, 34, k);
        s.vlak(x + 13, bt, 4, 34, d);
        s.vlak(x + 2, bt + 2, 10, 24, INKT);
        s.rond(x + 7, bt + 8, 4, neon[2]);
        s.rond(x + 7, bt + 8, 2, neon[0]);
        for (int i = 0; i < 3; i++) s.vlak(x + 3 + i * 3, bt + 16, 2, 3, neon[(i + 1) % 3]);
        s.vlak(x + 3, bt + 21, 8, 2, neon[1]);
        s.vlak(x - 1, bt - 3, 19, 3, neon[0]);
        // playfield glass with bumpers
        s.veelhoek(v.nacht ? 0xff4a6ab0 : 0xffbfe6ff, x + 14, y - 8, x + 56, y + 2, x + 56, y + 5, x + 14, y - 3);
        s.rond(x + 27, y - 7, 3.2, ROOD);
        s.rond(x + 39, y - 4, 3.2, GOUD);
        s.rond(x + 34, y - 9, 1.6, WIT);
        // body
        s.veelhoek(k, x, y - 5, x + 57, y + 4, x + 57, y + 14, x, y + 9);
        s.veelhoek(d, x, y + 5, x + 57, y + 11, x + 57, y + 14, x, y + 9);
        s.veelhoek(f, x + 12, y, x + 44, y + 4, x + 38, y + 8);
        s.lijn(x, y - 5, x + 57, y + 4, 2, chroom);
        s.rond(x + 49, y + 7, 2.4, WIT);
        s.vlak(x + 56, y + 5, 4, 2, chroom);
        s.rond(x + 60, y + 6, 2, ROOD);
    }

    // ---- Casino ----
    private static final String[][] TEKEN = {
            {".11.11.", "1111111", "1111111", ".11111.", "..111..", "...1..."},
            {"...1...", "..111..", ".11111.", "1111111", ".11111.", "..111..", "...1..."},
            {"...1...", "..111..", ".11111.", "1111111", "1111111", ".1.1.1.", "..111.."},
            {"..111..", "..111..", ".11111.", "1111111", "11.1.11", "...1...", "..111.."}};

    private static void fiches(Stip s, Decor.Vel v, int x, int voet, int n, int kleur) {
        int k = v.kl(kleur, .04f), d = v.donker(k, .35f), wit = v.kl(WIT, .02f);
        for (int i = 0; i < n; i++) {
            int y = voet - i * 4, q = x + (i * 5 % 3) - 1;
            s.ovaal(q, y, 8, 3, d);
            s.vlak(q - 8, y - 3, 16, 3, k);
            s.vlak(q - 5, y - 2, 2, 4, wit);
            s.vlak(q + 2, y - 2, 2, 4, wit);
            s.ovaal(q, y - 3, 8, 3, v.lichter(k, .12f));
        }
        int q = x + ((n - 1) * 5 % 3) - 1, y = voet - (n - 1) * 4 - 3;
        s.ovaal(q, y, 5, 1.8, wit);
        s.ovaal(q, y, 3, 1, k);
    }
    private static void rad(Decor.Vel v, int cx, int cy, int r, int voet) {
        Stip s = v.ver;
        int goud = v.kl(GOUD, .05f), gd = v.donker(goud, .3f), hout = v.kl(HOUT, .15f), hd = v.donker(hout, .3f);
        s.veelhoek(hout, cx - 4, cy, cx + 1, cy, cx - r / 2.0 + 2, voet, cx - r / 2.0 - 5, voet);
        s.veelhoek(hd, cx - 1, cy, cx + 4, cy, cx + r / 2.0 + 5, voet, cx + r / 2.0 - 2, voet);
        s.vlak(cx - r / 2 - 9, voet - 4, r + 18, 5, hd);
        s.rond(cx, cy, r + 2, gd);
        s.rond(cx - .5, cy - .5, r + 1, goud);
        int[] vak = {v.kl(v.k.basis, 0), v.kl(WIT, .03f), v.kl(v.k.tweede, 0), v.kl(v.k.fel, 0)};
        int n = 12, in = r - 5;
        for (int i = 0; i < n; i++) {
            double h0 = i * 2 * Math.PI / n, h1 = (i + .5) * 2 * Math.PI / n, h2 = (i + 1) * 2 * Math.PI / n;
            s.veelhoek(vak[i % 4], cx, cy, cx + Math.cos(h0) * in, cy + Math.sin(h0) * in, cx + Math.cos(h1) * (in + .6),
                    cy + Math.sin(h1) * (in + .6), cx + Math.cos(h2) * in, cy + Math.sin(h2) * in);
            double mx = cx + Math.cos(h1) * in * .7, my = cy + Math.sin(h1) * in * .7;
            s.rond(mx, my, 2.2, i % 4 == 1 ? v.kl(ROOD, .05f) : v.kl(WIT, .03f));
            s.lijn(cx, cy, cx + Math.cos(h0) * in, cy + Math.sin(h0) * in, 1, gd);
            int lamp = i % 2 == 0 ? (v.nacht ? 0xfffff3a0 : 0xfffffbe0) : (v.nacht ? 0xffff9a6a : 0xffd8433c);
            s.rond(cx + Math.cos(h0) * (r - 2), cy + Math.sin(h0) * (r - 2), 1.8, lamp);
        }
        s.rond(cx, cy, 7, gd);
        s.rond(cx - 1, cy - 1, 5.5, goud);
        s.rond(cx - 2, cy - 2, 2, v.lichter(goud, .6f));
        s.veelhoek(v.kl(ROOD, .03f), cx - 6, cy - r - 8, cx + 7, cy - r - 8, cx + .5, cy - r + 5);
        s.rond(cx + .5, cy - r - 7, 3, goud);
    }
    private static void automaat(Stip s, Decor.Vel v, int x, int voet, int ho) {
        int k = v.kl(v.k.basis, 0), d = v.donker(k, .32f), goud = v.kl(GOUD, .05f), chroom = v.kl(0xffc9d2df, .05f), wit = v.kl(WIT, .02f);
        int b = 46, top = voet - ho;
        // lever
        int hy = top + 12;
        s.vlak(x + b, voet - ho / 2, 7, 5, v.donker(chroom, .3f));
        s.vlak(x + b + 4, hy, 3, voet - ho / 2 - hy, chroom);
        s.rond(x + b + 5.5, hy - 1, 4.5, v.kl(ROOD, .03f));
        s.vlak(x + b + 3, hy - 3, 2, 2, wit);
        s.ovaal(x + b / 2.0, top + 11, b / 2.0, 12, goud);
        s.ovaal(x + b / 2.0, top + 11, b / 2.0 - 3, 9, k);
        s.vlak(x, top + 11, b, ho - 11, k);
        s.vlak(x + b - 6, top + 11, 6, ho - 11, d);
        s.vlak(x, top + 11, 2, ho - 11, v.lichter(k, .3f));
        for (int i = 0; i < 5; i++) s.rond(x + 9 + i * 7, top + 6 + Math.abs(i - 2), 2, v.nacht ? 0xfffff3a0 : 0xfffffbe0);
        // reels
        int ry = top + 17, rh = 19;
        s.vlak(x + 3, ry - 3, b - 6, rh + 6, goud);
        for (int i = 0; i < 3; i++) {
            int rx = x + 5 + i * 12, mx = rx + 6, my = ry + rh / 2;
            s.vlak(rx, ry, 11, rh, v.nacht ? 0xfffff6d8 : 0xfffffdf4);
            s.vlak(rx, ry, 11, 3, 0xffd8d5cc);
            s.vlak(rx, ry + rh - 3, 11, 3, 0xffd8d5cc);
            if (i == 0) {
                s.lijn(mx - 3, my + 1, mx + 1, my - 6, 1, 0xff3f9a48);
                s.lijn(mx + 2, my + 2, mx + 1, my - 6, 1, 0xff3f9a48);
                s.rond(mx - 2.5, my + 3, 3, 0xffd8323c);
                s.rond(mx + 3, my + 4, 3, 0xffd8323c);
            } else if (i == 1) {
                s.ovaal(mx - .5, my, 5, 4, 0xfff6cf22);
                s.vlak(mx - 6, my - 1, 2, 2, 0xfff6cf22);
                s.vlak(mx + 3, my - 1, 2, 2, 0xfff6cf22);
                s.vlak(mx - 3, my - 2, 2, 1, 0xfffff2a0);
            } else {
                s.ovaal(mx - .5, my - 1, 3.5, 4, 0xffe9a51c);
                s.vlak(mx - 4, my + 1, 8, 3, 0xffe9a51c);
                s.vlak(mx - 5, my + 3, 10, 2, 0xffb97b10);
                s.vlak(mx - 1, my - 7, 2, 3, 0xffb97b10);
                s.rond(mx - .5, my + 6, 1.6, 0xffb97b10);
            }
        }
        // button shelf and tray
        int py = ry + rh + 7;
        s.vlak(x - 2, py, b + 4, 6, chroom);
        s.vlak(x - 2, py + 4, b + 4, 2, v.donker(chroom, .3f));
        for (int i = 0; i < 3; i++) s.vlak(x + 7 + i * 10, py - 1, 6, 3, i == 2 ? v.kl(ROOD, .03f) : goud);
        s.vlak(x + 9, voet - 13, b - 20, 8, INKT);
        for (int i = 0; i < 5; i++) s.rond(x + 12 + i * 5, voet - 6 - i % 2 * 2, 2.6, goud);
        s.vlak(x + 6, voet - 5, b - 14, 3, chroom);
        s.vlak(x - 2, voet - 2, b + 4, 2, d);
    }
    /** A wheel of fortune, a fruit machine, stacks of chips, a chandelier and a fan of cards. */
    private static void casino(Decor.Vel v) {
        int t = Math.round(Kleuren.tint(v.k.basis));
        int muur = Kleuren.hsv(t, .46f, v.nacht ? .15f : .54f), ruit = Kleuren.hsv(t, .46f, v.nacht ? .19f : .60f);
        v.lucht.vlak(0, 0, v.w, v.grond, muur);
        for (int y = 8, rij = 0; y < v.grond; y += 12, rij++)
            for (int x = v.doos % 18 - 18 + rij % 2 * 9; x < v.w; x += 18) v.lucht.veelhoek(ruit, x, y, x + 4, y - 6, x + 8, y, x + 4, y + 6);
        // felt with the lines of a table
        int vilt = v.kl(0xff2c9458, .08f), lijn = Scene.mix(vilt, 0xffffffff, v.nacht ? .25f : .55f);
        int diep = v.h - v.grond;
        v.lucht.vlak(0, v.grond, v.w, diep, vilt);
        v.lucht.vlak(0, v.grond, v.w, 3, v.kl(HOUT, .1f));
        int y1 = v.grond + 8, y2 = v.grond + diep * 58 / 100;
        v.lucht.vlak(0, y1, v.w, 1, lijn);
        v.lucht.vlak(0, y2, v.w, 1, lijn);
        for (int i = -14; i <= 14; i++) {
            double x0 = v.doos + i * v.w * .055, x1 = v.doos + i * v.w * .09;
            v.lucht.lijn(x0, y1, x1, y2, 1, lijn);
            if (i % 2 == 0)
                v.lucht.veelhoek(v.kl(i % 4 == 0 ? ROOD : INKT, .05f), x0 + v.w * .013, y1 + 3, x0 + v.w * .04, y1 + 3,
                        x1 + v.w * .058, y2 - 2, x1 + v.w * .018, y2 - 2);
        }
        // garland of lamps and a chandelier
        int goud = v.kl(GOUD, .05f), gd = v.donker(goud, .3f), lamp = v.nacht ? 0xfffff3a0 : 0xfffffbe0;
        for (int x = v.doos % 40 - 40; x < v.w; x += 40) {
            for (int i = 0; i <= 40; i++) v.hemel.vlak(x + i, (int) Math.round(Math.sin(Math.PI * i / 40) * 8) + 1, 1, 2, gd);
            for (int i = 5; i < 40; i += 10) v.hemel.rond(x + i, Math.sin(Math.PI * i / 40) * 8 + 4.5, 2.4, lamp);
        }
        int cx = v.doos + v.doosB / 6, cy = Math.max(20, boven(v) - 12);
        v.hemel.vlak(cx, 0, 2, cy, gd);
        v.hemel.rond(cx + 1, cy - 5, 4, goud);
        for (int q = -1; q <= 1; q += 2) {
            for (int i = 0; i <= 22; i++)
                v.hemel.vlak(cx + q * i, cy + (int) Math.round(Math.sin(Math.PI * i / 22) * 5) - i / 7, 2, 2, goud);
            for (int i = 11; i <= 22; i += 11) {
                int x = cx + q * i, y = cy + (i == 11 ? 3 : -5);
                v.hemel.vlak(x - 2, y, 5, 2, goud);
                v.hemel.vlak(x - 1, y - 5, 3, 5, v.kl(WIT, .02f));
                v.hemel.ovaal(x + .5, y - 7, 2, 3, v.nacht ? 0xffffd95a : 0xffffb53a);
                v.hemel.vlak(x, y + 3, 1, 3, 0xffbfe6ff);
            }
        }
        v.hemel.veelhoek(0xffbfe6ff, cx - 2, cy + 3, cx + 4, cy + 3, cx + 1, cy + 10);
        int voet = v.grond + 7, l = links(v);
        int r = Math.round(v.h * .28f);
        if (smal(v))
            rad(v, v.doos, boven(v) + 3, r, voet - 4);
        else
            rad(v, l - 17, Math.round(v.h * .385f), r, voet - 4);
        int ax = l - 117;
        automaat(v.midden, v, ax, voet, Math.round(v.h * .49f));
        fiches(v.midden, v, l - 49, voet - 1, 7, ROOD);
        fiches(v.midden, v, l - 31, voet + 2, 4, 0xff3566c8);
        fiches(v.midden, v, l - 13, voet, 5, 0xff2b2f45);
        fiches(v.midden, v, ax - 18, voet, 6, 0xff8a4ac0);
        fiches(v.midden, v, ax - 36, voet + 2, 3, 0xff2fa85a);
        fiches(v.midden, v, rechts(v) + 13, voet, 8, 0xff3566c8);
        fiches(v.midden, v, rechts(v) + 31, voet + 2, 5, ROOD);
        fiches(v.midden, v, rechts(v) + 50, voet, 3, 0xff2fa85a);
        automaat(v.midden, v, ax - 112, voet, Math.round(v.h * .46f));
        automaat(v.midden, v, rechts(v) + 68, voet, Math.round(v.h * .46f));
        // a fan of cards
        waaier(v, l - 34, v.h + 14);
        fiches(v.voor, v, l - 82, v.h - 4, 3, ROOD);
        fiches(v.voor, v, l - 98, v.h - 3, 2, 0xff2b2f45);
        fiches(v.voor, v, rechts(v) + 18, v.h - 4, 3, 0xff8a4ac0);
    }
    private static void waaier(Decor.Vel v, int px, int py) {
        int wit = v.nacht ? 0xffd9dcec : 0xfffdfdf8, rand = v.donker(wit, .4f);
        for (int i = 0; i < 4; i++) {
            double a = -.66 + i * .44, sin = Math.sin(a), cos = Math.cos(a);
            kaartvorm(v.voor, rand, px, py, sin, cos, -10, 20, 45);
            kaartvorm(v.voor, wit, px, py, sin, cos, -9, 18, 44);
            int mx = (int) Math.round(px + sin * 35 - cos * 2), my = (int) Math.round(py - cos * 35 - sin * 2);
            int k = i % 2 == 0 ? v.kl(0xffd8323c, .03f) : INKT;
            v.voor.prent(mx - 3, my - 3, 1, TEKEN[i == 0 ? 0 : i == 1 ? 2 : i == 2 ? 1 : 3], '1', k);
        }
    }
    /** A card turned around the hand at px, py: u across, r away from the pivot. */
    private static void kaartvorm(Stip s, int k, int px, int py, double sin, double cos, int u, int b, int ver) {
        double[] p = new double[8];
        int[][] h = {{u, ver}, {u + b, ver}, {u + b, 14}, {u, 14}};
        for (int i = 0; i < 4; i++) {
            p[i * 2] = px + sin * h[i][1] + cos * h[i][0];
            p[i * 2 + 1] = py - cos * h[i][1] + sin * h[i][0];
        }
        s.veelhoek(k, p);
    }

    // ---- Fair ----
    private static void reuzenrad(Decor.Vel v, int cx, int cy, int r, int voet) {
        Stip s = v.ver;
        int staal = v.kl(0xff7d88ab, .2f), sd = v.donker(staal, .3f), velg = v.kl(v.k.basis, 0);
        s.veelhoek(staal, cx - 3, cy, cx + 1, cy, cx - r * .55, voet, cx - r * .55 - 6, voet);
        s.veelhoek(sd, cx, cy, cx + 4, cy, cx + r * .55 + 6, voet, cx + r * .55, voet);
        int n = 10;
        for (int i = 0; i < n; i++) {
            double h = (i + .25) * 2 * Math.PI / n, h2 = (i + 1.25) * 2 * Math.PI / n;
            double x = cx + Math.cos(h) * r, y = cy + Math.sin(h) * r;
            s.lijn(cx, cy, x, y, 1, staal);
            s.lijn(x, y, cx + Math.cos(h2) * r, cy + Math.sin(h2) * r, 3, velg);
            s.lijn(cx + Math.cos(h) * r * .62, cy + Math.sin(h) * r * .62, cx + Math.cos(h2) * r * .62, cy + Math.sin(h2) * r * .62, 1, velg);
        }
        int[] bak = {v.kl(v.k.fel, 0), v.kl(v.k.tweede, 0), v.kl(GOUD, .05f), v.kl(ROOD, .05f), v.kl(0xff3fbf8a, .05f)};
        for (int i = 0; i < n; i++) {
            double h = (i + .25) * 2 * Math.PI / n;
            int x = (int) Math.round(cx + Math.cos(h) * r), y = (int) Math.round(cy + Math.sin(h) * r), k = bak[i % bak.length];
            s.vlak(x, y, 1, 4, sd);
            s.veelhoek(v.donker(k, .25f), x - 7, y + 3, x + .5, y - 1, x + 8, y + 3);
            s.vlak(x - 6, y + 6, 13, 6, k);
            s.vlak(x - 5, y + 12, 11, 1, k);
            s.vlak(x + 4, y + 6, 3, 6, v.donker(k, .28f));
            s.vlak(x - 5, y + 3, 1, 3, sd);
            s.vlak(x + 5, y + 3, 1, 3, sd);
            if (v.nacht)
                s.vlak(x - 1, y + 4, 3, 2, 0xfffff3a0);
        }
        for (int i = 0; i < n; i++) {
            double h = (i + .75) * 2 * Math.PI / n;
            s.rond(cx + Math.cos(h) * r * .95, cy + Math.sin(h) * r * .95, 1.6, v.nacht ? 0xfffff3a0 : GOUD);
        }
        s.rond(cx, cy, 6, sd);
        s.rond(cx, cy, 3.5, v.kl(GOUD, .05f));
    }
    private static void tent(Stip s, Decor.Vel v, int cx, int voet, int b) {
        int k = v.kl(v.k.basis, 0), wit = v.kl(WIT, .03f), goud = v.kl(GOUD, .05f);
        int wand = Math.round(v.h * .17f), dak = Math.round(v.h * .20f), y = voet - wand, top = y - dak, half = b / 2, n = 6;
        for (int i = 0; i < n; i++) {
            int x0 = cx - half + i * b / n, x1 = cx - half + (i + 1) * b / n, c = i % 2 == 0 ? k : wit;
            if (i >= 4)
                c = v.donker(c, .2f);
            s.vlak(x0, y, x1 - x0, wand, c);
            s.veelhoek(c, x0 - (cx - x0) * .12, y, cx, top, x1 - (cx - x1) * .12, y);
        }
        for (int i = 0; i < n; i++) {
            double x0 = cx - half * 1.12 + i * b * 1.12 / n, w = b * 1.12 / n;
            s.ovaal(x0 + w / 2, y, w / 2 + .3, 4.5, i % 2 == 0 ? goud : v.donker(goud, .15f));
        }
        s.veelhoek(INKT, cx - 11, voet, cx, y + 1, cx + 11, voet);
        s.veelhoek(v.nacht ? 0xffffd95a : v.donker(k, .5f), cx - 5, voet, cx, y + 9, cx + 5, voet);
        s.vlak(cx - 1, top - 13, 2, 15, v.kl(HOUT));
        s.veelhoek(v.kl(v.k.fel, 0), cx + 1, top - 13, cx + 15, top - 9, cx + 1, top - 4);
        s.rond(cx, top + 1, 3, goud);
    }
    private static void ballon(Stip s, Decor.Vel v, int x, int y, int k, int px, int py) {
        s.lijn(x, y + 8, px, py, 1, v.donker(v.kl(DRAAD), .2f));
        s.ovaal(x, y, 7, 8.5, k);
        s.ovaal(x + 2, y + 2, 4, 5, v.donker(k, .18f));
        s.ovaal(x - 1, y - 1, 4.5, 6, k);
        s.ovaal(x - 3, y - 4, 1.6, 2.4, v.lichter(k, .6f));
        s.veelhoek(k, x - 2, y + 11, x + .5, y + 7, x + 3, y + 11);
    }
    /** A cart with a striped awning selling candy floss or ice cream. */
    private static void kraam(Stip s, Decor.Vel v, int x, int voet, boolean spin) {
        int k = v.kl(v.k.tweede, 0), wit = v.kl(WIT, .03f), a = v.kl(v.k.fel, 0), paal = v.kl(0xffc9d2df, .05f);
        int top = voet - Math.round(v.h * .37f), werk = voet - 21;
        s.vlak(x + 2, top, 2, werk - top, paal);
        s.vlak(x + 30, top, 2, werk - top, v.donker(paal, .3f));
        if (spin) {
            int roze = v.kl(0xffff9ccc, .05f), blauw = v.kl(0xff9ad8ff, .05f);
            for (int i = 0; i < 2; i++) {
                int cx = x + 10 + i * 14, c = i == 0 ? roze : blauw;
                s.vlak(cx, werk - 9, 2, 9, wit);
                s.rond(cx + 1, werk - 14, 6, c);
                s.rond(cx - 3, werk - 11, 3.5, c);
                s.rond(cx + 5, werk - 11, 3.5, v.donker(c, .12f));
                s.rond(cx - 1, werk - 17, 2.5, v.lichter(c, .4f));
            }
        } else {
            int[] smaak = {v.kl(0xffff9ccc, .05f), v.kl(0xfffff0c2, .05f), v.kl(0xff8a5a3a, .05f)};
            for (int i = 0; i < 2; i++) {
                int cx = x + 11 + i * 12;
                s.veelhoek(v.kl(0xffe0a458, .05f), cx - 4, werk - 9, cx + 5, werk - 9, cx + .5, werk + 1);
                s.rond(cx + .5, werk - 11, 4.5, smaak[i]);
                s.rond(cx + .5, werk - 16, 3.5, smaak[i + 1]);
            }
        }
        for (int i = 0; i < 6; i++) {
            int c = i % 2 == 0 ? a : wit;
            s.vlak(x - 3 + i * 7, top - 6, 7, 8, c);
            s.ovaal(x - 3 + i * 7 + 3.5, top + 2, 3.5, 3, c);
        }
        s.veelhoek(a, x - 3, top - 6, x + 17, top - 14, x + 39, top - 6);
        s.vlak(x - 2, werk, 38, 15, k);
        s.vlak(x + 29, werk, 7, 15, v.donker(k, .28f));
        s.vlak(x - 3, werk, 40, 3, v.lichter(k, .45f));
        s.rond(x + 13, werk + 9, 4, wit);
        s.rond(x + 13, werk + 9, 2, a);
        for (int w : new int[] {x + 6, x + 28}) {
            s.rond(w, voet - 5, 5.5, INKT);
            s.rond(w, voet - 5, 2, paal);
        }
    }
    private static void cadeau(Stip s, Decor.Vel v, int x, int voet, int b, int ho, int k, int lint) {
        s.vlak(x, voet - ho, b, ho, k);
        s.vlak(x + b - b / 4, voet - ho, b / 4, ho, v.donker(k, .28f));
        s.vlak(x - 1, voet - ho - 4, b + 2, 4, v.lichter(k, .2f));
        s.vlak(x + b / 2 - 2, voet - ho - 4, 4, ho + 4, lint);
        s.ovaal(x + b / 2.0 - 4, voet - ho - 7, 4, 3, lint);
        s.ovaal(x + b / 2.0 + 4, voet - ho - 7, 4, 3, lint);
        s.vlak(x + b / 2 - 2, voet - ho - 7, 4, 4, v.donker(lint, .25f));
    }
    /** Big wheel, striped tent, bunting, balloons, carts and presents. */
    private static void kermis(Decor.Vel v) {
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), goud = v.kl(GOUD, .05f), rood = v.kl(ROOD, .05f);
        Decor.sterren(v, v.nacht ? 14 : 5);
        Decor.wolk(v, v.w / 6, v.h / 5, 30);
        int grond = v.kl(0xffe3bd84, .2f);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, grond);
        v.lucht.vlak(0, v.grond, v.w, 2, v.donker(grond, .2f));
        int[] snipper = {a, b, f, goud, rood};
        for (int i = 0; i < v.w / 2; i++) {
            int x = v.r.nextInt(v.w), y = v.grond + 3 + v.r.nextInt(Math.max(1, v.h - v.grond - 3));
            v.lucht.vlak(x, y, i % 2 == 0 ? 3 : 2, i % 2 == 0 ? 1 : 2, snipper[i % snipper.length]);
        }
        // bunting
        int[] vlag = {a, goud, b, rood, f};
        int n = 0;
        for (int x = v.doos % 64 - 64; x < v.w; x += 64) {
            for (int i = 0; i <= 64; i++) v.hemel.vlak(x + i, 2 + (int) Math.round(Math.sin(Math.PI * i / 64) * 9), 1, 1, INKT);
            for (int i = 3; i < 60; i += 11, n++) {
                double y0 = 2 + Math.sin(Math.PI * i / 64) * 9, y1 = 2 + Math.sin(Math.PI * (i + 9) / 64) * 9;
                v.hemel.veelhoek(vlag[n % vlag.length], x + i, y0 + 1, x + i + 9, y1 + 1, x + i + 4.5, (y0 + y1) / 2 + 11);
            }
        }
        int voet = v.grond + 6, l = links(v), r = Math.round(v.h * .29f);
        // hedge of distant tops
        v.ver.heuvels(v.grond - 4, 12, 17, v.r.nextDouble() * 6, v.lichter(v.kl(0xff5fae6a), .25f), v.kl(0xff5fae6a), v.grond + 3);
        if (smal(v))
            reuzenrad(v, v.doos, boven(v) + 9, r, voet - 3);
        else
            reuzenrad(v, l - 12, Math.round(v.h * .42f), r, voet - 3);
        tent(v.midden, v, l - 76, voet, 56);
        kraam(v.midden, v, l - 154, voet, true);
        kraam(v.midden, v, rechts(v) + 7, voet, false);
        tent(v.midden, v, l - 200, voet, 50);
        tent(v.midden, v, rechts(v) + 80, voet, 52);
        // balloons tied to a post
        int px = l - 24, py = voet - 14;
        v.midden.vlak(px - 2, py - 2, 4, voet - py + 2, v.kl(HOUT));
        ballon(v.midden, v, px - 10, py - 30, b, px, py);
        ballon(v.midden, v, px + 9, py - 34, goud, px, py);
        ballon(v.midden, v, px, py - 45, rood, px, py);
        cadeau(v.voor, v, l - 40, v.h - 3, 20, 15, a, goud);
        cadeau(v.voor, v, l - 58, v.h - 2, 14, 10, rood, v.kl(WIT, .03f));
        cadeau(v.voor, v, l - 118, v.h - 3, 17, 12, b, f);
        cadeau(v.voor, v, rechts(v) + 12, v.h - 3, 17, 13, f, b);
        for (int x = 3; x < v.w; x += 29)
            if (Math.abs(x - v.doos) > v.doosB / 2 + 4) {
                int y = v.h - 4 - v.r.nextInt(3);
                v.voor.veelhoek(snipper[v.r.nextInt(snipper.length)], x, y + 2, x + 3, y - 2, x + 7, y + 1, x + 4, y + 4);
            }
    }

    // ---- Sandbox ----
    /** A tower turned out of a bucket: wider at the foot, with battlements. */
    private static void emmertoren(Stip s, Decor.Vel v, int x, int voet, int b, int ho, int zand) {
        int d = v.donker(zand, .22f), l = v.lichter(zand, .3f), top = voet - ho;
        s.veelhoek(zand, x - b / 2.0 - 3, voet, x - b / 2.0, top, x + b / 2.0, top, x + b / 2.0 + 3, voet);
        s.veelhoek(d, x + b / 4.0, top, x + b / 2.0, top, x + b / 2.0 + 3, voet, x + b / 4.0 + 2, voet);
        s.vlak(x - b / 2 - 1, top - 3, b + 2, 5, l);
        for (int i = 0; i < 3; i++) s.vlak(x - b / 2 - 1 + i * (b - 2) / 2, top - 7, 4, 4, i == 2 ? zand : l);
        s.vlak(x - b / 2 - 1, top + 2, b + 2, 1, d);
        s.vlak(x - b / 2 - 2, voet - ho / 3, b + 2, 1, d);
        s.vlak(x - 2, top + 7, 4, 6, v.donker(zand, .55f));
        int breed = Math.max(2, b - 2), hoog = Math.max(2, ho - 8);
        for (int i = 0; i < ho / 3; i++) s.vlak(x - b / 2 + i * 7 % breed, top + 4 + i * 11 % hoog, 2, 1, i % 2 == 0 ? d : l);
    }
    private static void zandkasteel(Decor.Vel v, int cx, int voet) {
        Stip s = v.midden;
        int zand = v.kl(0xffe9b661, .08f), d = v.donker(zand, .22f), l = v.lichter(zand, .3f);
        int ho = Math.round(v.h * .24f);
        s.ovaal(cx, voet, 50, 7, d);
        emmertoren(s, v, cx, voet - 4, 24, Math.round(v.h * .37f), zand);
        s.vlak(cx - 31, voet - ho, 62, ho, zand);
        s.vlak(cx - 31, voet - ho, 62, 2, l);
        for (int i = 0; i < 6; i++) s.vlak(cx - 25 + i * 9, voet - ho - 4, 5, 4, l);
        for (int i = 0; i < 9; i++) s.vlak(cx - 24 + i * 23 % 47, voet - ho + 6 + i * 7 % Math.max(3, ho - 10), 3, 1, d);
        s.ovaal(cx, voet - 14, 8, 8, v.donker(zand, .5f));
        s.vlak(cx - 8, voet - 14, 16, 14, v.donker(zand, .5f));
        for (int i = 0; i < 3; i++) s.vlak(cx - 5 + i * 4, voet - 20, 1, 20, v.donker(zand, .3f));
        emmertoren(s, v, cx - 32, voet, 18, Math.round(v.h * .29f), zand);
        emmertoren(s, v, cx + 31, voet, 16, Math.round(v.h * .25f), zand);
        int top = voet - 4 - Math.round(v.h * .37f) - 7;
        s.vlak(cx, top - 14, 2, 15, v.kl(HOUT));
        s.veelhoek(v.kl(v.k.fel, 0), cx + 2, top - 14, cx + 18, top - 10, cx + 2, top - 5);
        // shells
        for (int q = -1; q <= 1; q += 2) {
            int x = cx + q * 17, y = voet - ho + 9;
            s.ovaal(x, y, 3.5, 3, v.kl(0xfffff0e0, .03f));
            s.vlak(x - 1, y + 2, 3, 2, v.kl(0xfffff0e0, .03f));
            s.vlak(x, y - 2, 1, 4, v.kl(0xffe8b8a8, .03f));
        }
    }
    private static void emmer(Stip s, Decor.Vel v, int cx, int voet, int ho, int k) {
        int d = v.donker(k, .28f), b = ho * 3 / 5, top = voet - ho;
        for (int i = 0; i <= 40; i++) {
            double h = Math.PI + Math.PI * i / 40;
            s.vlak((int) Math.round(cx + Math.cos(h) * (b * .95)), (int) Math.round(top + Math.sin(h) * (ho * .42)), 2, 2, v.kl(0xffc9d2df, .05f));
        }
        s.veelhoek(k, cx - b, top, cx + b, top, cx + b * .68, voet, cx - b * .68, voet);
        s.veelhoek(d, cx + b * .45, top, cx + b, top, cx + b * .68, voet, cx + b * .3, voet);
        s.veelhoek(v.lichter(k, .4f), cx - b * .75, top + 6, cx - b * .52, top + 6, cx - b * .42, voet - 3, cx - b * .55, voet - 3);
        s.ovaal(cx, top, b + 2, 3.5, v.lichter(k, .25f));
        s.ovaal(cx, top, b - 2, 2, v.kl(0xffd9a552, .08f));
    }
    private static void schep(Stip s, Decor.Vel v, int x, int voet, int lang, int k) {
        int d = v.donker(k, .28f);
        s.lijn(x, voet - 9, x + 9, voet - lang, 4, k);
        s.lijn(x + 2, voet - 9, x + 11, voet - lang, 1, d);
        s.lijn(x + 4, voet - lang - 1, x + 15, voet - lang + 2, 4, d);
        s.veelhoek(k, x - 9, voet - 12, x + 5, voet - 8, x + 1, voet + 2, x - 10, voet - 2);
        s.veelhoek(d, x - 2, voet - 10, x + 5, voet - 8, x + 1, voet + 2, x - 4, voet);
    }
    /** A play tower with a pointed roof and a slide down to the left. */
    private static void glijbaan(Decor.Vel v, int x, int voet, int vloer) {
        Stip s = v.ver;
        int hout = v.kl(HOUT), hd = v.donker(hout, .3f), dak = v.kl(v.k.basis, 0), baan = v.kl(v.k.fel, 0), rand = v.lichter(baan, .4f);
        s.vlak(x - 14, vloer - 18, 3, voet - vloer + 18, hout);
        s.vlak(x + 12, vloer - 18, 3, voet - vloer + 18, hd);
        s.vlak(x - 14, vloer - 24, 3, 8, hout);
        s.vlak(x + 12, vloer - 24, 3, 8, hd);
        // ladder
        s.lijn(x + 15, vloer, x + 27, voet - 2, 2, hd);
        s.lijn(x + 9, vloer + 6, x + 19, voet - 2, 2, hout);
        for (int y = vloer + 8; y < voet - 4; y += 7) {
            int q = (y - vloer) * 12 / Math.max(1, voet - vloer);
            s.vlak(x + 9 + q, y, 9, 2, hout);
        }
        s.veelhoek(dak, x - 19, vloer - 22, x + .5, vloer - 40, x + 20, vloer - 22);
        s.veelhoek(v.donker(dak, .28f), x + .5, vloer - 40, x + 20, vloer - 22, x + 8, vloer - 22);
        s.vlak(x, vloer - 49, 1, 10, INKT);
        s.veelhoek(v.kl(GOUD, .05f), x + 1, vloer - 49, x + 10, vloer - 46, x + 1, vloer - 43);
        for (int i = -10; i <= 9; i += 6) s.vlak(x + i, vloer - 10, 2, 10, hout);
        s.vlak(x - 14, vloer - 12, 29, 2, hout);
        s.vlak(x - 16, vloer, 33, 5, hd);
        // chute
        double mx = x - 36, my = voet - 14, ex = x - 58, ey = voet - 5;
        s.vlak((int) mx + 6, (int) my + 4, 3, voet - (int) my - 4, hd);
        s.veelhoek(baan, x - 13, vloer - 4, x - 13, vloer + 5, mx, my + 6, ex, ey + 4, ex, ey - 3, mx - 3, my - 3);
        s.lijn(x - 13, vloer - 5, mx - 3, my - 4, 2, rand);
        s.lijn(mx - 3, my - 4, ex, ey - 4, 2, rand);
        s.lijn(x - 13, vloer + 4, mx, my + 5, 2, v.donker(baan, .3f));
    }
    /** A wooden block with a lit top and a shaded side. */
    private static void blok(Stip s, Decor.Vel v, int x, int voet, int z, int k, int vorm) {
        int d = v.donker(k, .3f), top = voet - z;
        s.veelhoek(v.lichter(k, .35f), x, top, x + 5, top - 5, x + z + 5, top - 5, x + z, top);
        s.veelhoek(d, x + z, top, x + z + 5, top - 5, x + z + 5, voet - 5, x + z, voet);
        s.vlak(x, top, z, z, k);
        int w = v.lichter(k, .6f), cx = x + z / 2, cy = top + z / 2;
        if (vorm == 0)
            s.rond(cx, cy, z * .26, w);
        else if (vorm == 1)
            s.veelhoek(w, cx - z * .3, cy + z * .26, cx, cy - z * .3, cx + z * .3, cy + z * .26);
        else
            s.vlak(cx - z / 4, cy - z / 4, z / 2, z / 2, w);
    }
    /** Seen from the sand: a castle of bucket towers, slide, swing, bucket and spade, inside the wooden rim. */
    private static void speeltuin(Decor.Vel v) {
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), hout = v.kl(0xffc98a4e, .1f), hd = v.donker(hout, .3f);
        Decor.zon(v, v.w - v.w / 7, v.h / 6, v.h / 11, false);
        Decor.wolk(v, v.w / 8, v.h / 7, 32);
        Decor.wolk(v, v.w * 2 / 5, v.h / 11, 26);
        int zand = v.kl(0xfff0c878, .1f);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, zand);
        for (int y = v.grond + 6, rij = 0; y < v.h; y += 6 + rij++)
            for (int x = v.r.nextInt(20) - 10; x < v.w; x += 22 + v.r.nextInt(14)) {
                v.lucht.vlak(x, y, 6 + rij, 1, v.donker(zand, .16f));
                v.lucht.vlak(x + 2, y + 1, 2 + rij, 1, v.lichter(zand, .35f));
            }
        // garden fence and bushes far away
        int groen = v.kl(0xff5fae6a, .15f);
        v.ver.heuvels(v.grond - 6, 14, 13, v.r.nextDouble() * 6, v.lichter(groen, .2f), groen, v.grond + 1);
        v.ver.vlak(0, v.grond - 4, v.w, 6, hout);
        v.ver.vlak(0, v.grond - 4, v.w, 2, v.lichter(hout, .3f));
        for (int x = v.doos % 27; x < v.w; x += 27) v.ver.vlak(x, v.grond - 4, 1, 6, hd);
        int voet = v.grond + 6, l = links(v), bo = boven(v);
        // a swing over the whole box, so its beam shows on every page
        int half = v.doosB / 2, sl = v.doos - half - 20, sr = v.doos + half + 12, st = Math.max(14, bo - 12);
        for (int x : new int[] {sl, sr}) {
            v.ver.lijn(x, st, x - 9, v.grond + 2, 3, b);
            v.ver.lijn(x, st, x + 9, v.grond + 2, 3, v.donker(b, .3f));
        }
        v.ver.vlak(sl - 5, st - 2, sr - sl + 11, 5, b);
        v.ver.vlak(sl - 5, st + 2, sr - sl + 11, 1, v.donker(b, .3f));
        for (int x : new int[] {l - 13, v.doos + 4}) {
            v.ver.vlak(x, st, 1, v.grond - 24 - st, INKT);
            v.ver.vlak(x + 9, st, 1, v.grond - 24 - st, INKT);
            v.ver.vlak(x - 1, v.grond - 24, 12, 3, f);
        }
        if (!smal(v))
            glijbaan(v, Math.max(40, l - 112), v.grond + 2, Math.round(v.h * .45f));
        zandkasteel(v, smal(v) ? l - 16 : l - 52, voet);
        schep(v.midden, v, rechts(v) + 18, voet - 5, 38, f);
        emmer(v.midden, v, rechts(v) + 20, voet + 1, 23, a);
        emmer(v.midden, v, l - 180, voet, 20, f);
        // only wide pages have room for two more bucket towers on the right
        emmertoren(v.midden, v, rechts(v) + 64, voet, 18, Math.round(v.h * .27f), v.kl(0xffe9b661, .08f));
        emmertoren(v.midden, v, rechts(v) + 86, voet + 1, 16, Math.round(v.h * .19f), v.kl(0xffe9b661, .08f));
        // the wooden rim of the sandbox
        int rand = v.h - 8;
        v.voor.vlak(0, rand, v.w, 8, hout);
        v.voor.vlak(0, rand, v.w, 2, v.lichter(hout, .4f));
        v.voor.vlak(0, v.h - 2, v.w, 2, hd);
        for (int x = v.doos % 46; x < v.w; x += 46) {
            v.voor.vlak(x, rand + 2, 1, 6, hd);
            v.voor.vlak(x + 8, rand + 4, 13, 1, hd);
            v.voor.vlak(x + 3, rand + 3, 2, 2, v.donker(hout, .5f));
        }
        blok(v.voor, v, l - 34, rand + 1, 15, b, 0);
        blok(v.voor, v, l - 53, rand + 1, 13, f, 1);
        blok(v.voor, v, l - 47, rand - 12, 11, a, 2);
        // a star shaped sand mould and what came out of it
        ster(v.voor, l - 100, rand - 7, 12, a, v.donker(a, .3f));
        ster(v.voor, l - 101, rand - 8, 6, v.lichter(a, .35f), a);
        ster(v.voor, l - 125, rand - 3, 8, v.lichter(zand, .25f), v.donker(zand, .2f));
        blok(v.voor, v, rechts(v) + 14, rand + 1, 14, a, 1);
        v.voor.ovaal(rechts(v) + 46, rand, 9, 8, b);
        v.voor.ovaal(rechts(v) + 46, rand, 3, 8, v.lichter(b, .5f));
    }
    private static void ster(Stip s, int cx, int cy, int r, int k, int rand) {
        for (int q = 0; q < 2; q++) {
            double[] p = new double[20];
            for (int i = 0; i < 10; i++) {
                double h = -Math.PI / 2 + i * Math.PI / 5, lang = i % 2 == 0 ? r : r * .52;
                p[i * 2] = cx + Math.cos(h) * lang + (q == 0 ? 1 : 0);
                p[i * 2 + 1] = cy + Math.sin(h) * lang + (q == 0 ? 2 : 0);
            }
            s.veelhoek(q == 0 ? rand : k, p);
        }
    }

    // ---- Maze ----
    /** Clipped hedge: leafy face, a light top and a dark foot. */
    private static void heg(Stip s, Decor.Vel v, int x, int y, int b, int ho, int k) {
        int d = v.donker(k, .24f), l = v.lichter(k, .24f);
        s.vlak(x, y, b, ho, k);
        for (int i = 2; i < b - 2; i += 6) s.ovaal(x + i + 2, y + 1, 3.5, 2.5, k);
        for (int yy = y + 6, rij = 0; yy < y + ho - 2; yy += 5, rij++)
            for (int xx = x + 2 + rij % 2 * 4; xx < x + b - 4; xx += 8) {
                s.vlak(xx, yy, 2, 1, l);
                s.vlak(xx + 1, yy + 1, 3, 1, d);
            }
        s.vlak(x, y, b, 3, l);
        s.vlak(x, y + ho - 4, b, 4, d);
        s.vlak(x + b - 4, y + 2, 4, ho - 2, d);
    }
    private static void bol(Stip s, Decor.Vel v, int cx, int voet, int r, int k) {
        s.vlak(cx - 1, voet - r, 3, r, v.kl(HOUT));
        s.rond(cx + .5, voet - r * 1.8, r, v.donker(k, .22f));
        s.rond(cx - .5, voet - r * 1.8 - 1, r - 1, k);
        s.ovaal(cx - r * .35, voet - r * 2.2, r * .35, r * .25, v.lichter(k, .3f));
    }
    private static void piramide(Stip s, Decor.Vel v, int cx, int voet, int b, int ho, int k) {
        s.veelhoek(k, cx - b / 2.0, voet, cx + .5, voet - ho, cx + b / 2.0, voet);
        s.veelhoek(v.donker(k, .24f), cx + .5, voet - ho, cx + b / 2.0, voet, cx + b / 8.0, voet);
        for (int i = 1; i < 5; i++) s.vlak(cx - (5 - i) * b / 14, voet - ho + i * ho / 5 + 2, 3, 1, v.lichter(k, .3f));
    }
    /** A wooden board with a pointed end; kant -1 points left, 1 points right. */
    private static void pijl(Stip s, Decor.Vel v, int x, int y, int kant, int lang, int k) {
        int uit = x + kant * lang;
        s.veelhoek(k, x - kant * 3, y - 5, uit, y - 5, uit + kant * 8, y, uit, y + 5, x - kant * 3, y + 5);
        s.vlak(Math.min(x - kant * 3, uit), y + 3, Math.abs(uit - x) + 3, 2, v.donker(k, .28f));
        s.vlak(Math.min(x, uit) + 4, y - 1, Math.max(0, lang - 8), 2, v.lichter(k, .65f));
    }
    /** The plan of a maze on the floor, narrowing towards the fold. */
    private static void plattegrond(Decor.Vel v, int pad, int muur) {
        int n = 6;
        double[] ys = new double[n + 1];
        for (int j = 0; j <= n; j++) ys[j] = v.grond + 3 + (v.h - v.grond) * Math.pow(j / (double) n, 1.25);
        double cel = v.w * .06;
        int m = 14;
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, pad);
        for (int j = 0; j <= n; j++) {
            int dik = 2 + j / 3;
            for (int i = -m; i <= m; i++) {
                double y = ys[j], x0 = v.doos + i * cel * breed(v, y), x1 = v.doos + (i + 1) * cel * breed(v, y);
                // every cell closes either its far side or its left side, as a real maze does
                boolean dwars = v.r.nextBoolean();
                if (dwars || j == 0)
                    v.lucht.lijn(x0, y, x1, y, dik, muur);
                if (!dwars && j < n) {
                    double y1 = ys[j + 1];
                    v.lucht.lijn(x0, y, v.doos + i * cel * breed(v, y1), y1, dik + 1, muur);
                }
            }
        }
    }
    private static double breed(Decor.Vel v, double y) {
        return .75 + 1.3 * (y - v.grond) / Math.max(1, v.h - v.grond);
    }
    /** Hedges in layers with openings, a hedge arch behind the box, a signpost, a lookout and the flag. */
    private static void doolhof(Decor.Vel v) {
        int groen = v.kl(0xff4a9c4e, .12f), diep = v.kl(0xff37804a, .12f), hout = v.kl(HOUT, .12f), hd = v.donker(hout, .3f);
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), wit = v.kl(WIT, .03f);
        Decor.zon(v, v.w - v.w / 8, v.h / 6, v.h / 11, false);
        Decor.wolk(v, v.w / 7, v.h / 7, 34);
        Decor.wolk(v, v.w / 2 - 20, v.h / 10, 26);
        plattegrond(v, v.kl(0xffead7a8, .15f), v.kl(0xff55a355, .1f));
        // two rows of hedge far away, with openings that do not line up
        int ver = Scene.mix(diep, v.lucht.v[0], .38f);
        int y0 = v.grond - Math.round(v.h * .25f);
        for (int x = v.doos % 47 - 47; x < v.w; x += 47) {
            heg(v.ver, v, x, y0, 37, v.grond - y0, ver);
            piramide(v.ver, v, x + 8, y0, 12, 17, ver);
            bol(v.ver, v, x + 28, y0 + 1, 5, ver);
        }
        int y1 = v.grond - Math.round(v.h * .13f);
        for (int x = v.doos % 61 - 37; x < v.w; x += 61) heg(v.ver, v, x, y1, 48, v.grond - y1 + 3, diep);
        int voet = v.grond + 6, l = links(v), bo = boven(v);
        // lookout
        int tx = l - 104, vloer = voet - Math.round(v.h * .33f);
        v.midden.lijn(tx - 13, vloer, tx - 17, voet - 2, 3, hout);
        v.midden.lijn(tx + 13, vloer, tx + 17, voet - 2, 3, hd);
        v.midden.lijn(tx - 14, vloer + 4, tx + 15, voet - 8, 1, hd);
        v.midden.lijn(tx + 14, vloer + 4, tx - 15, voet - 8, 1, hd);
        v.midden.vlak(tx - 14, vloer - 20, 2, 20, hout);
        v.midden.vlak(tx + 12, vloer - 20, 2, 20, hd);
        for (int i = -8; i <= 8; i += 5) v.midden.vlak(tx + i, vloer - 9, 2, 9, hout);
        v.midden.vlak(tx - 15, vloer - 11, 31, 3, hout);
        v.midden.vlak(tx - 17, vloer, 35, 4, hd);
        v.midden.veelhoek(a, tx - 20, vloer - 19, tx + .5, vloer - 34, tx + 21, vloer - 19);
        v.midden.veelhoek(v.donker(a, .28f), tx + .5, vloer - 34, tx + 21, vloer - 19, tx + 8, vloer - 19);
        // arch of hedge around the box, high enough to show above it
        int half = v.doosB / 2 + 9, top = Math.max(16, bo - 15), dik = 13;
        int bocht = Math.max(8, Math.min(22, half / 2));
        for (int q = -1; q <= 1; q += 2) {
            int x = q < 0 ? v.doos - half - dik : v.doos + half;
            heg(v.midden, v, x, top + bocht, dik, voet - top - bocht, groen);
        }
        for (int x = v.doos - half - dik; x < v.doos + half + dik; x++) {
            double q = Math.abs(x + .5 - v.doos) / (half + dik);
            int y = top + (int) Math.round(bocht * q * q * q);
            v.midden.vlak(x, y, 1, 13, groen);
            v.midden.vlak(x, y, 1, 3, v.lichter(groen, .24f));
            v.midden.vlak(x, y + 10, 1, 3, v.donker(groen, .24f));
            if ((x - v.doos + 800) % 8 < 2)
                v.midden.vlak(x, y + 6, 2, 1, v.donker(groen, .24f));
        }
        bol(v.midden, v, v.doos, top + 2, 6, groen);
        // side hedges running away from the arch
        heg(v.midden, v, v.doos + half + dik, voet - 30, 44, 30, groen);
        piramide(v.midden, v, v.doos + half + dik + 22, voet - 29, 15, 20, groen);
        heg(v.midden, v, l - 182, voet - 26, 56, 26, groen);
        bol(v.midden, v, l - 165, voet - 25, 7, groen);
        piramide(v.midden, v, l - 140, voet - 25, 14, 22, groen);
        heg(v.midden, v, l - 84, voet - 19, 22, 19, groen);
        bol(v.midden, v, l - 73, voet - 18, 7, groen);
        // signpost with arrows all ways
        int px = l - 39;
        v.midden.vlak(px - 2, voet - 52, 5, 52, hout);
        v.midden.vlak(px + 1, voet - 52, 2, 52, hd);
        v.midden.veelhoek(v.kl(GOUD, .05f), px - 5, voet - 52, px + .5, voet - 61, px + 6, voet - 52);
        pijl(v.midden, v, px, voet - 45, -1, 17, f);
        pijl(v.midden, v, px, voet - 33, 1, 14, a);
        pijl(v.midden, v, px, voet - 21, -1, 13, b);
        // flag at the way out
        int fx = l - 68, ft = voet - Math.round(v.h * .48f);
        v.midden.vlak(fx, ft, 2, voet - ft, wit);
        v.midden.rond(fx + 1, ft - 1, 2.5, v.kl(GOUD, .05f));
        v.midden.veelhoek(v.kl(ROOD, .05f), fx + 2, ft + 1, fx + 22, ft + 3, fx + 17, ft + 9, fx + 22, ft + 15, fx + 2, ft + 14);
        // low hedge in front, open where the box stands
        int open = v.doosB / 2 + 6, hy = v.h - 13;
        for (int x = v.doos - open - 44; x > -44; x -= 56) {
            heg(v.voor, v, x, hy, 44, 13, groen);
            bol(v.voor, v, x + 8, hy + 1, 6, groen);
        }
        for (int x = v.doos + open; x < v.w; x += 56) {
            heg(v.voor, v, x, hy, 44, 13, groen);
            bol(v.voor, v, x + 34, hy + 1, 6, groen);
        }
    }
}
