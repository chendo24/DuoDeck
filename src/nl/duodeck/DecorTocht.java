package nl.duodeck;

import java.util.Map;

/** Pages for journeys and fights: actie, avontuur, overleven, slagveld, bloesem. */
final class DecorTocht {
    private static final int WIT = 0xfff7f9fc, HOUT = 0xffa8693a, INKT = 0xff20243a, GOUD = 0xffffc62e, STAAL = 0xffc9d2df;

    static void voegToe(Map<String, Decor.Maker> soorten) {
        soorten.put("actie", DecorTocht::actie);
        soorten.put("avontuur", DecorTocht::avontuur);
        soorten.put("overleven", DecorTocht::overleven);
        soorten.put("slagveld", DecorTocht::slagveld);
        soorten.put("bloesem", DecorTocht::bloesem);
    }
    private static int links(Decor.Vel v) {
        return v.doos - v.doosB / 2;
    }
    private static int rechts(Decor.Vel v) {
        return v.doos + v.doosB / 2;
    }
    /** Keeps the left edge of a thing on the visible part of the page. */
    private static int rand(int x) {
        return Math.max(Decor.RUIM + 2, x);
    }

    // ---- actie ----
    /** A comic page: speed lines, bursts, a raised bridge, a crane, a ramp and barriers. */
    private static void actie(Decor.Vel v) {
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), geel = v.kl(GOUD, .06f), wit = v.kl(WIT, .02f);
        int lucht = v.lucht.v[0], l = links(v), r = rechts(v), voet = v.grond + 5;
        // speed lines from behind the box
        double fx = v.doos, fy = v.h * .42, ver = v.w + v.h;
        int streep = Scene.mix(a, lucht, .72f), streep2 = Scene.mix(a, lucht, .86f);
        Stip vaag = new Stip(v.w, v.h);
        for (int i = 0; i < 26; i++) {
            double h = i * Math.PI * 2 / 26 + .07, d = i % 2 == 0 ? .05 : .03;
            vaag.veelhoek(i % 2 == 0 ? streep : streep2, fx, fy, fx + Math.cos(h - d) * ver, fy + Math.sin(h - d) * ver,
                    fx + Math.cos(h + d) * ver, fy + Math.sin(h + d) * ver);
        }
        for (int y = 0; y < v.grond; y++)
            for (int x = 0; x < v.w; x++)
                if (vaag.lees(x, y) != 0 && Math.hypot(x - fx, y - fy) > v.h * .28)
                    v.lucht.zet(x, y, vaag.lees(x, y));
        // half tone dots that grow towards the corners
        int stip = Scene.mix(a, lucht, .55f);
        for (int y = 2, rij = 0; y < v.grond - 3; y += 6, rij++)
            for (int x = 2 + rij % 2 * 3; x < v.w - 2; x += 6) {
                double q = Math.hypot((x - fx) / (v.w * .62), (y - fy) / (v.h * .55));
                if (q > 1.25)
                    v.lucht.vlak(x - 1, y - 1, 4, 4, stip);
                else if (q > 1.0)
                    v.lucht.vlak(x, y, 2, 2, stip);
            }
        // one large burst behind the box and a small one on the left
        knal(v, l + 4, Math.round(v.h * .40f), Math.round(v.h * .37f), v.kl(0xffff6a3c, .08f), geel, wit);
        if (l > 66)
            knal(v, rand(l - 122) + 16, Math.round(v.h * .23f), Math.round(v.h * .13f), f, geel, wit);
        if (l > 90)
            brug(v, a, b);
        // crane: mast just left of the box, jib across the top of it
        int kx = rand(l - 16), ky = Math.round(v.h * .12f), k = v.kl(0xffffb02e, .08f), kd = v.donker(k, .3f);
        v.midden.vlak(kx, ky, 2, voet - ky, k);
        v.midden.vlak(kx + 8, ky, 2, voet - ky, kd);
        for (int y = ky + 2; y < voet - 8; y += 8) {
            v.midden.lijn(kx + 1, y, kx + 8, y + 7, 1, k);
            v.midden.vlak(kx, y + 7, 10, 1, kd);
        }
        v.midden.vlak(kx - 3, voet - 5, 16, 5, INKT);
        int eind = Math.min(v.w - Decor.RUIM - 3, r + 8), staart = kx - 22;
        v.midden.vlak(staart, ky - 1, eind - staart, 2, k);
        v.midden.vlak(staart, ky + 5, eind - staart, 2, kd);
        for (int x = staart; x < eind - 6; x += 8) {
            v.midden.lijn(x, ky + 5, x + 4, ky, 1, k);
            v.midden.lijn(x + 4, ky, x + 8, ky + 5, 1, k);
        }
        v.midden.veelhoek(k, kx, ky - 1, kx + 5, ky - 10, kx + 10, ky - 1);
        v.midden.lijn(kx + 5, ky - 9, eind - 8, ky - 1, 1, INKT);
        v.midden.lijn(kx + 5, ky - 9, staart + 3, ky - 1, 1, INKT);
        v.midden.vlak(staart, ky + 6, 11, 9, v.donker(v.kl(0xff7d879f), .2f));
        v.midden.vlak(kx - 1, ky + 7, 12, 11, a);
        v.midden.vlak(kx + 2, ky + 9, 6, 5, v.nacht ? 0xffffe27a : 0xffd8f0ff);
        int hx = Math.min(eind - 6, v.doos + v.doosB / 5), hy = Math.round(v.h * .235f);
        v.midden.vlak(hx - 3, ky + 6, 7, 3, INKT);
        v.midden.vlak(hx, ky + 9, 1, hy - ky - 9, INKT);
        v.midden.vlak(hx - 2, hy, 5, 4, f);
        v.midden.vlak(hx, hy + 4, 2, 4, INKT);
        v.midden.vlak(hx - 3, hy + 6, 5, 2, INKT);
        v.midden.vlak(hx - 3, hy + 4, 2, 2, INKT);
        // crates and barrels on the right
        krat(v.midden, v, r + 4, voet, 19);
        ton(v.midden, v, r + 24, voet, f);
        krat(v.midden, v, r + 8, voet - 19, 14);
        ton(v.midden, v, r + 40, voet, b);
        // wooden ramp and barrels on the left
        if (l > 66) {
            int sx = rand(l - 76), hout = v.kl(HOUT), ho = Math.round(v.h * .17f);
            v.midden.veelhoek(hout, sx, voet, sx + 42, voet - ho, sx + 42, voet);
            for (int i = 8; i < 42; i += 9) v.midden.vlak(sx + i, voet - ho * i / 42 + 2, 2, ho * i / 42 - 2, v.donker(hout, .25f));
            v.midden.lijn(sx, voet - 1, sx + 42, voet - ho, 3, wit);
            for (int i = 0; i < 42; i += 10) v.midden.lijn(sx + i, voet - 1 - ho * i / 42, sx + i + 5, voet - 1 - ho * (i + 5) / 42, 3, f);
            ton(v.midden, v, sx + 44, voet, a);
        }
        // rubble and barriers in front
        int steen = v.kl(0xff9aa3b5, .2f);
        brok(v, rand(l - 34), v.h, 15, steen);
        brok(v, rand(l - 34) + 17, v.h, 9, steen);
        hek(v, rand(l - 92), v.h, 36, f, wit);
        brok(v, rand(l - 138), v.h, 12, steen);
        hek(v, r + 4, v.h, 30, f, wit);
        brok(v, v.w - Decor.RUIM - 30, v.h, 8, steen);
    }
    private static void ster(Stip s, double cx, double cy, double r, double binnen, int punten, double draai, int k) {
        double[] p = new double[punten * 4];
        for (int i = 0; i < punten * 2; i++) {
            double h = draai + Math.PI * i / punten, q = i % 2 == 0 ? r * (i % 4 == 0 ? 1 : .84) : r * binnen;
            p[i * 2] = cx + Math.cos(h) * q;
            p[i * 2 + 1] = cy + Math.sin(h) * q;
        }
        s.veelhoek(k, p);
    }
    private static void knal(Decor.Vel v, int x, int y, int r, int buiten, int midden, int binnen) {
        v.hemel.vlak(x, 0, 1, y, 0xff8b93ad);
        ster(v.hemel, x, y, r, .66, 12, -1.45, buiten);
        ster(v.hemel, x, y, r * .76, .66, 12, -1.2, midden);
        ster(v.hemel, x, y, r * .46, .66, 10, -1.35, binnen);
    }
    /** A bascule bridge whose two halves of road stand open. */
    private static void brug(Decor.Vel v, int a, int b) {
        int l = links(v), xb = l - 44, xa = Math.max(Decor.RUIM + 8, xb - 118), dek = v.grond - 27;
        int staal = v.kl(0xff6c7690, .25f), sd = v.donker(staal, .3f), weg = v.kl(0xff454c66, .1f), water = v.kl(0xff4aa8e0, .25f);
        v.lucht.veelhoek(water, xa + 6, v.grond + 1, xb + 4, v.grond + 1, xb - 6, v.grond + 17, xa + 16, v.grond + 17);
        for (int y = v.grond + 4; y < v.grond + 16; y += 4)
            for (int x = xa + 18; x < xb - 16; x += 17) v.lucht.vlak(x + y % 7, y, 8, 1, v.lichter(water, .55f));
        int lang = (int) ((xb - xa - 10) * .42), top = dek - Math.round(v.h * .27f);
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? xa : xb, s = q == 0 ? 1 : -1;
            double ex = x + s * (6 + lang * .80), ey = dek - lang * .60;
            // fixed road, pier and truss
            v.ver.vlak(q == 0 ? x - 30 : x - 6, dek, 36, 5, weg);
            v.ver.vlak(x - 7, dek + 5, 14, v.grond + 3 - dek - 5, v.kl(0xffaeb4c4, .2f));
            v.ver.vlak(x + 2, dek + 5, 5, v.grond + 3 - dek - 5, v.donker(v.kl(0xffaeb4c4, .2f), .25f));
            // the raised half
            v.ver.veelhoek(weg, x + s * 6, dek, ex, ey, ex + s * 3, ey + 4, x + s * 6, dek + 6);
            v.ver.lijn(x + s * 6, dek + 5, ex + s * 2, ey + 4, 2, a);
            for (double t = .2; t < .9; t += .3)
                v.ver.lijn(x + s * 6 + (ex - x - s * 6) * t, dek + 2 + (ey - dek) * t,
                        x + s * 6 + (ex - x - s * 6) * (t + .12), dek + 2 + (ey - dek) * (t + .12), 1, GOUD);
            v.ver.vlak((int) ex - 1, (int) ey - 2, 3, 3, GOUD);
            // pylon and cables
            v.ver.vlak(x - 5, top, 3, dek - top, staal);
            v.ver.vlak(x + 3, top, 3, dek - top, sd);
            for (int y = top + 6; y < dek - 6; y += 10) {
                v.ver.lijn(x - 3, y, x + 3, y + 8, 1, staal);
                v.ver.lijn(x + 3, y, x - 3, y + 8, 1, staal);
            }
            v.ver.vlak(x - 7, top - 3, 15, 4, b);
            v.ver.lijn(x, top, ex, ey, 1, INKT);
            v.ver.lijn(x, top, x - s * 24, dek, 1, INKT);
        }
    }
    private static void krat(Stip s, Decor.Vel v, int x, int voet, int m) {
        int hout = v.kl(0xffd59a52, .1f), d = v.donker(hout, .32f);
        s.vlak(x, voet - m, m, m, hout);
        s.vlak(x, voet - m, m, 2, d);
        s.vlak(x, voet - 2, m, 2, d);
        s.vlak(x, voet - m, 2, m, d);
        s.vlak(x + m - 3, voet - m, 3, m, d);
        s.lijn(x + 2, voet - m + 2, x + m - 4, voet - 3, 2, d);
    }
    private static void ton(Stip s, Decor.Vel v, int x, int voet, int k) {
        int d = v.donker(k, .3f);
        s.vlak(x + 1, voet - 20, 12, 20, k);
        s.vlak(x, voet - 17, 14, 14, k);
        s.vlak(x + 10, voet - 19, 3, 18, d);
        s.vlak(x, voet - 15, 14, 2, INKT);
        s.vlak(x, voet - 7, 14, 2, INKT);
        s.vlak(x + 3, voet - 19, 2, 17, v.lichter(k, .4f));
    }
    private static void brok(Decor.Vel v, int x, int voet, int m, int k) {
        v.voor.veelhoek(k, x, voet, x + m * .15, voet - m * .7, x + m * .6, voet - m, x + m * 1.2, voet - m * .45, x + m * 1.35, voet);
        v.voor.veelhoek(v.donker(k, .3f), x + m * .6, voet - m, x + m * 1.2, voet - m * .45, x + m * 1.35, voet, x + m * .75, voet);
        v.voor.lijn(x + m * .25, voet - m * .65, x + m * .55, voet - m * .85, 1, v.lichter(k, .5f));
    }
    private static void hek(Decor.Vel v, int x, int voet, int b, int k, int wit) {
        v.voor.vlak(x + 4, voet - 20, 3, 20, INKT);
        v.voor.vlak(x + b - 7, voet - 20, 3, 20, INKT);
        for (int y = 0; y < 8; y++)
            for (int i = 0; i < b; i++) v.voor.zet(x + i, voet - 20 + y, Math.floorMod(i + y, 12) < 6 ? k : wit);
        v.voor.vlak(x, voet - 8, b, 3, wit);
        v.voor.vlak(x + 3, voet - 23, 5, 3, GOUD);
        v.voor.vlak(x + b - 8, voet - 23, 5, 3, GOUD);
    }

    // ---- avontuur ----
    /** Mountains with a winding path, a balloon, a rope bridge, a camp and a treasure chest. */
    private static void avontuur(Decor.Vel v) {
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), wit = v.kl(WIT, .02f);
        int l = links(v), r = rechts(v), voet = v.grond + 5;
        Decor.zon(v, v.w - Decor.RUIM - v.h / 9, v.h / 5, v.h / 11, false);
        Decor.wolk(v, v.w * 5 / 12, v.h / 8, 30);
        Decor.wolk(v, rand(v.w / 16), v.h / 6, 38);
        int rots = v.kl(0xff9a8fb0, .3f), g = v.kl(0xff67b866, .12f), g2 = v.kl(0xff43955a, .12f), zand = v.kl(0xfff1d8a0, .08f);
        // mountains
        int top = Math.round(v.h * .33f), mx = rand(l - 66);
        berg(v, mx - 62, 116, Math.round(v.h * .36f), v.lichter(rots, .36f), wit);
        berg(v, r + 6, 130, Math.round(v.h * .40f), v.lichter(rots, .24f), wit);
        berg(v, mx, 150, v.grond + 2 - top, rots, wit);
        // the path that winds up to the summit
        double[] px = {20, -26, 14, -12, 7, -3, 0};
        for (int i = 0; i + 1 < px.length; i++) {
            double y0 = v.grond + 2 - (v.grond - top - 3) * i / 6.0, y1 = v.grond + 2 - (v.grond - top - 3) * (i + 1) / 6.0;
            v.ver.lijn(mx + px[i], y0, mx + px[i + 1], y1, i < 2 ? 4 : i < 4 ? 3 : 2, zand);
        }
        v.ver.vlak(mx, top - 12, 2, 13, INKT);
        v.ver.veelhoek(f, mx + 2, top - 12, mx + 14, top - 9, mx + 2, top - 5);
        v.ver.heuvels(v.grond - 1, 14, 21, v.r.nextDouble() * 6, v.lichter(g, .14f), g, v.grond + 3);
        // floor: grass with the path leading away
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, g);
        for (int i = 0; i < 70; i++) v.lucht.vlak(v.r.nextInt(v.w), v.grond + v.r.nextInt(v.h - v.grond), 3, 1, g2);
        for (int y = v.grond; y < v.h; y++) {
            double q = (y - v.grond) / (double) (v.h - v.grond);
            double x = mx + 20 + q * (v.doos - mx - 20) + Math.sin(q * 6) * 12;
            v.lucht.vlak((int) (x - 3 - q * 13), y, (int) (6 + q * 26), 1, zand);
        }
        // balloon
        int br = Math.max(10, Math.round(v.h * .135f)), bx = Math.max(Decor.RUIM + br + 3, l - 20), by = br + 5;
        ballon(v, bx, by, br, a, b, f, wit);
        // rope bridge between two rocks
        if (l > 98) {
            int x0 = rand(l - 152), x1 = l - 62, ho = Math.round(v.h * .22f);
            x0 = Math.max(x0, x1 - 74);
            hangbrug(v, x0, x1, voet, ho);
        }
        // tent and campfire
        int tx = rand(l - 54), tb = 38, th = Math.round(v.h * .21f);
        v.midden.veelhoek(b, tx, voet, tx + tb / 2.0, voet - th, tx + tb, voet);
        v.midden.veelhoek(v.donker(b, .28f), tx + tb / 2.0, voet - th, tx + tb + 9, voet - 5, tx + tb, voet);
        v.midden.veelhoek(v.donker(b, .55f), tx + tb / 2.0 - 8, voet, tx + tb / 2.0, voet - th * .7, tx + tb / 2.0 + 8, voet);
        v.midden.veelhoek(v.lichter(b, .35f), tx + tb / 2.0 - 8, voet, tx + tb / 2.0, voet - th * .7, tx + tb / 2.0 - 2, voet);
        v.midden.vlak(tx + tb / 2, voet - th - 4, 1, 5, INKT);
        vuur(v.midden, v, l - 8, voet);
        // signpost on the right
        int sx = r + 12, hout = v.kl(HOUT), licht = v.lichter(hout, .25f), sh = Math.round(v.h * .32f);
        v.midden.vlak(sx + 4, voet - sh, 4, sh, v.donker(hout, .15f));
        v.midden.veelhoek(licht, sx - 8, voet - sh + 2, sx + 17, voet - sh + 2, sx + 23, voet - sh + 7, sx + 17, voet - sh + 12, sx - 8,
                voet - sh + 12);
        v.midden.veelhoek(hout, sx + 19, voet - sh + 15, sx - 4, voet - sh + 15, sx - 10, voet - sh + 20, sx - 4, voet - sh + 25, sx + 19,
                voet - sh + 25);
        v.midden.vlak(sx - 3, voet - sh + 6, 12, 2, v.donker(hout, .3f));
        v.midden.vlak(sx + 1, voet - sh + 19, 12, 2, v.donker(hout, .45f));
        Decor.boom(v.midden, v, r + 46, voet, Math.round(v.h * .30f), 0xff43955a);
        // chest, map and compass in front
        kist(v, rand(l - 46), v.h - 3);
        int cx = rand(l - 82) + 10, cy = v.h - 11;
        if (l > 84) {
            v.voor.rond(cx, cy, 10, v.kl(0xffe0a93a, .05f));
            v.voor.rond(cx, cy, 7, wit);
            v.voor.veelhoek(0xffe2453c, cx - 3, cy, cx + 4, cy - 6, cx + 2, cy + 1);
            v.voor.veelhoek(INKT, cx + 2, cy + 1, cx - 4, cy + 6, cx - 3, cy);
            v.voor.vlak(cx - 2, cy - 13, 4, 3, v.kl(0xffe0a93a, .05f));
        }
        for (int i = 0; i < 4; i++) {
            int x = i == 0 ? Decor.RUIM + 2 : i == 1 ? r + 4 : i == 2 ? r + 22 : v.w - Decor.RUIM - 8;
            v.voor.veelhoek(g2, x - 6, v.h, x - 4, v.h - 9, x, v.h - 4, x + 3, v.h - 13, x + 5, v.h - 4, x + 9, v.h - 8, x + 11, v.h);
        }
    }
    private static void berg(Decor.Vel v, int x, int b, int ho, int k, int sneeuw) {
        int voet = v.grond + 2;
        v.ver.veelhoek(k, x - b / 2.0, voet, x - b * .2, voet - ho * .68, x - b * .12, voet - ho * .66, x, voet - ho, x + b * .16, voet - ho * .66,
                x + b * .24, voet - ho * .62, x + b / 2.0, voet);
        v.ver.veelhoek(v.donker(k, .22f), x, voet - ho, x + b * .16, voet - ho * .66, x + b * .24, voet - ho * .62, x + b / 2.0, voet,
                x + b * .14, voet);
        v.ver.veelhoek(sneeuw, x - b * .09, voet - ho * .83, x, voet - ho, x + b * .09, voet - ho * .81, x + b * .04, voet - ho * .77,
                x, voet - ho * .83, x - b * .04, voet - ho * .76);
    }
    private static void ballon(Decor.Vel v, int x, int y, int r, int a, int b, int f, int wit) {
        v.hemel.vlak(x, 0, 1, y - r, 0xff8b93ad);
        int mand = y + r + 9;
        v.hemel.lijn(x - r * .45, y + r * .8, x - 5, mand, 1, INKT);
        v.hemel.lijn(x + r * .45, y + r * .8, x + 5, mand, 1, INKT);
        v.hemel.rond(x, y, r, a);
        v.hemel.veelhoek(a, x - r * .8, y + r * .55, x + r * .8, y + r * .55, x + 4, y + r + 4, x - 4, y + r + 4);
        for (int yy = y - r - 1; yy <= y + r + 4; yy++)
            for (int xx = x - r - 1; xx <= x + r + 1; xx++) {
                if (v.hemel.lees(xx, yy) != a)
                    continue;
                double half = Math.sqrt(Math.max(.04, 1 - Math.pow((yy - y) / (double) (r + 4), 2))) * r;
                double q = Math.asin(Math.max(-1, Math.min(1, (xx + .5 - x) / half))) / (Math.PI / 2);
                int baan = (int) Math.floor((q + 1) * 2.499);
                int k = baan == 1 || baan == 3 ? wit : baan == 2 ? f : b;
                v.hemel.zet(xx, yy, q > .55 ? v.donker(k, .22f) : k);
            }
        v.hemel.vlak(x - 6, mand, 12, 9, v.kl(HOUT));
        v.hemel.vlak(x - 7, mand, 14, 2, v.lichter(v.kl(HOUT), .35f));
        v.hemel.vlak(x + 2, mand + 2, 4, 7, v.donker(v.kl(HOUT), .3f));
    }
    private static void hangbrug(Decor.Vel v, int x0, int x1, int voet, int ho) {
        int rots = v.kl(0xffb98a66, .2f), d = v.donker(rots, .28f), hout = v.kl(HOUT), touw = v.donker(hout, .4f), y = voet - ho;
        int g = v.kl(0xff67b866, .12f);
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? x0 : x1, s = q == 0 ? 1 : -1;
            v.midden.veelhoek(rots, x - s * 14, voet, x - s * 9, y, x + s * 9, y, x + s * 5, y + ho * .4, x + s * 10, voet);
            v.midden.veelhoek(d, x + s * 2, y, x + s * 9, y, x + s * 5, y + ho * .4, x + s * 10, voet, x + s * 1, voet);
            v.midden.vlak(x - 10, y - 2, 20, 4, g);
            v.midden.vlak(x + s * 6 - 1, y - 13, 3, 13, touw);
        }
        int a = x0 + 7, b = x1 - 7;
        for (int x = a; x <= b; x++) {
            double q = (x - a) / (double) Math.max(1, b - a), zak = Math.sin(q * Math.PI) * 9;
            int dek = (int) (y + zak);
            v.midden.vlak(x, dek - 10 + (int) (zak * .15), 1, 2, touw);
            v.midden.vlak(x, dek, 1, 4, (x - a) % 5 == 4 ? touw : hout);
            if ((x - a) % 9 == 4)
                v.midden.vlak(x, dek - 9 + (int) (zak * .15), 1, 10, touw);
        }
    }
    private static void vuur(Stip s, Decor.Vel v, int x, int voet) {
        int hout = v.kl(HOUT), rood = 0xffff6a2e, geel = 0xffffd24a;
        s.veelhoek(rood, x - 7, voet - 3, x - 8, voet - 10, x - 4, voet - 8, x - 1, voet - 19, x + 3, voet - 10, x + 7, voet - 13, x + 7, voet - 3);
        s.veelhoek(geel, x - 4, voet - 3, x - 3, voet - 8, x, voet - 12, x + 4, voet - 6, x + 3, voet - 3);
        s.lijn(x - 8, voet - 1, x + 6, voet - 4, 3, hout);
        s.lijn(x - 6, voet - 4, x + 8, voet - 1, 3, v.donker(hout, .25f));
    }
    private static void kist(Decor.Vel v, int x, int voet) {
        int hout = v.kl(0xffb8713c, .08f), d = v.donker(hout, .35f), goud = v.kl(GOUD, .03f), papier = v.kl(0xfff6e6bc, .04f);
        // rolled map standing in the chest, lid open behind it
        v.voor.veelhoek(d, x + 1, voet - 14, x + 3, voet - 24, x + 9, voet - 27, x + 27, voet - 27, x + 33, voet - 24, x + 35, voet - 14);
        v.voor.veelhoek(v.donker(d, .35f), x + 4, voet - 14, x + 6, voet - 22, x + 30, voet - 22, x + 32, voet - 14);
        v.voor.lijn(x + 26, voet - 13, x + 39, voet - 28, 7, papier);
        v.voor.rond(x + 39.5, voet - 28, 3.5, v.donker(papier, .22f));
        v.voor.rond(x + 39.5, voet - 28, 1.4, papier);
        v.voor.lijn(x + 31, voet - 23, x + 36, voet - 19, 2, 0xffe2453c);
        v.voor.ovaal(x + 15, voet - 14, 13, 5, goud);
        v.voor.rond(x + 9, voet - 17, 3, goud);
        v.voor.veelhoek(v.kl(v.k.fel, 0), x + 17, voet - 17, x + 21, voet - 21, x + 25, voet - 17, x + 21, voet - 13);
        v.voor.vlak(x, voet - 13, 36, 13, hout);
        v.voor.vlak(x + 30, voet - 13, 6, 13, v.donker(hout, .2f));
        v.voor.vlak(x, voet - 13, 36, 2, goud);
        v.voor.vlak(x + 4, voet - 11, 3, 11, goud);
        v.voor.vlak(x + 29, voet - 11, 3, 11, goud);
        v.voor.vlak(x + 15, voet - 11, 6, 6, goud);
        v.voor.vlak(x + 17, voet - 9, 2, 3, INKT);
    }

    // ---- overleven ----
    /** A wet night: storm clouds, lightning, firs, a shelter with a lantern and a palisade. */
    private static void overleven(Decor.Vel v) {
        // a slate storm sky whatever the cover is, only tinted by it
        int diep = Scene.mix(v.nacht ? 0xff151b2e : 0xff56658a, v.k.basis, .12f), lijn = Scene.mix(diep, 0xffffffff, .08f);
        int l = links(v), r = rechts(v), voet = v.grond + 5;
        v.lucht.vlak(0, 0, v.w, v.grond, diep);
        for (int x = v.doos % 11; x < v.w; x += 11) v.lucht.vlak(x, 0, 1, v.grond, lijn);
        for (int y = v.grond % 11; y < v.grond; y += 11) v.lucht.vlak(0, y, v.w, 1, lijn);
        int regen = Scene.mix(diep, v.nacht ? 0xff9fc4ff : 0xffe4f2ff, .45f);
        for (int i = 0; i < v.w * v.grond / 190; i++) {
            int x = v.r.nextInt(v.w), y = v.r.nextInt(v.grond);
            v.lucht.lijn(x, y, x - 3, y + 6, 1, regen);
        }
        // lightning just left of the box
        int bx = Math.max(Decor.RUIM + 12, l - 22), geel = 0xffffe566;
        v.hemel.veelhoek(geel, bx, 8, bx + 14, 8, bx + 5, v.h * .24, bx + 14, v.h * .24, bx - 10, v.h * .50, bx - 2, v.h * .31, bx - 10, v.h * .31);
        v.hemel.veelhoek(0xfffffbd0, bx + 3, 8, bx + 8, 8, bx - 1, v.h * .28, bx - 4, v.h * .28);
        int wolk = v.nacht ? 0xff2c3552 : Scene.mix(0xff69728f, v.k.basis, .12f);
        onweer(v, bx + 10, Math.round(v.h * .07f), 26, wolk);
        onweer(v, v.doos + v.doosB / 3, Math.round(v.h * .05f), 22, v.donker(wolk, .1f));
        onweer(v, rand(v.w / 14) + 20, Math.round(v.h * .09f), 21, v.lichter(wolk, .1f));
        onweer(v, r + 34, Math.round(v.h * .12f), 17, v.donker(wolk, .15f));
        // two rows of firs
        int ver = Scene.mix(v.kl(0xff2e5f66, .2f), diep, .45f), nabij = v.kl(0xff1f4a43, .18f);
        for (int x = -4; x < v.w + 8; x += 11 + v.r.nextInt(5)) den(v.ver, x, v.grond - 6, Math.round(v.h * .24f) + v.r.nextInt(v.h / 10), ver);
        for (int x = 3; x < v.w + 8; x += 17 + v.r.nextInt(8)) den(v.ver, x, v.grond + 2, Math.round(v.h * .17f) + v.r.nextInt(v.h / 9), nabij);
        // ground
        int aarde = v.kl(0xff6d6250, .18f), d = v.donker(aarde, .25f);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, aarde);
        for (int i = 0; i < 80; i++) v.lucht.vlak(v.r.nextInt(v.w), v.grond + v.r.nextInt(v.h - v.grond), 4, 1, d);
        int plas = v.nacht ? 0xff34467a : Scene.mix(0xff8fbbe0, v.k.basis, .2f);
        plas(v, l - 70, v.h - 15, 21, plas);
        plas(v, l - 8, v.h - 5, 17, plas);
        plas(v, r + 24, v.h - 12, 18, plas);
        plas(v, rand(v.w / 14), v.grond + 13, 16, plas);
        // palisade with a gate
        int hout = v.kl(HOUT, .14f), paal = Scene.mix(v.donker(hout, .2f), diep, .25f), ph = Math.round(v.h * .17f), poort = l > 110 ? l - 124 : -100;
        for (int x = 0; x < v.w; x += 7) {
            if (x + 6 > poort && x < poort + 32)
                continue;
            int h = ph + x * 3 % 5;
            v.ver.vlak(x, voet - h, 6, h, paal);
            v.ver.veelhoek(paal, x, voet - h, x + 3, voet - h - 5, x + 6, voet - h);
            v.ver.vlak(x + 4, voet - h, 2, h, v.donker(paal, .3f));
        }
        v.ver.vlak(0, voet - ph + 6, Math.max(0, poort), 3, v.donker(hout, .4f));
        v.ver.vlak(poort + 32, voet - ph + 6, v.w, 3, v.donker(hout, .4f));
        if (poort > 0) {
            for (int x : new int[] {poort - 1, poort + 28}) v.ver.vlak(x, voet - ph - 9, 5, ph + 9, v.donker(hout, .25f));
            v.ver.vlak(poort - 4, voet - ph - 9, 40, 5, hout);
            v.ver.vlak(poort + 4, voet - ph, 24, ph, v.lichter(hout, .12f));
            v.ver.lijn(poort + 5, voet - ph + 2, poort + 26, voet - 3, 2, v.donker(hout, .4f));
            v.ver.lijn(poort + 26, voet - ph + 2, poort + 5, voet - 3, 2, v.donker(hout, .4f));
            v.ver.vlak(poort + 15, voet - ph, 2, ph, v.donker(hout, .4f));
        }
        schuil(v, rand(l - 82), voet);
        int vx = l - 13;
        vuur(v.midden, v, vx, voet);
        for (int i = -2; i <= 2; i++) v.midden.ovaal(vx + i * 5, voet, 3, 2, v.kl(0xff9aa0ae, .15f));
        // rain barrel on the right
        ton(v.midden, v, r + 8, voet, v.kl(0xff8a5a34));
        v.midden.ovaal(r + 15, voet - 20, 6, 2, plas);
        den(v.midden, r + 34, voet, Math.round(v.h * .34f), v.donker(nabij, .2f));
        // backpack and chopping block in front
        if (l > 90)
            rugzak(v, l - 82, v.h - 2);
        int hx = rand(l - 40), hy = v.h - 2;
        v.voor.vlak(hx, hy - 11, 20, 11, v.kl(HOUT));
        v.voor.vlak(hx + 15, hy - 11, 5, 11, v.donker(v.kl(HOUT), .3f));
        v.voor.ovaal(hx + 10, hy - 11, 10, 3, v.kl(0xffe8bd80, .05f));
        v.voor.ovaal(hx + 10, hy - 11, 4, 1.2, v.kl(HOUT));
        v.voor.lijn(hx + 10, hy - 14, hx + 23, hy - 24, 3, v.kl(0xffd9964e, .05f));
        v.voor.veelhoek(v.kl(STAAL, .1f), hx + 4, hy - 21, hx + 13, hy - 18, hx + 14, hy - 11, hx + 8, hy - 11, hx + 3, hy - 15);
        v.voor.lijn(hx + 4, hy - 20, hx + 3, hy - 15, 2, v.kl(WIT, 0));
    }
    private static void onweer(Decor.Vel v, int x, int y, int r, int k) {
        v.hemel.vlak(x, 0, 1, y, 0xff8b93ad);
        v.hemel.rond(x - r * .7, y + 4, r * .42, k);
        v.hemel.rond(x - r * .1, y, r * .6, k);
        v.hemel.rond(x + r * .6, y + 3, r * .46, k);
        v.hemel.vlak(x - r, y + 4, r * 2, (int) (r * .42), k);
        v.hemel.vlak(x - r, y + 3 + (int) (r * .42), r * 2, 3, v.donker(k, .25f));
    }
    private static void den(Stip s, int x, int voet, int ho, int k) {
        s.vlak(x - 1, voet - 5, 3, 7, k);
        for (int i = 0; i < 4; i++) {
            double y = voet - 3 - i * ho * .21, b = ho * (.27 - i * .045);
            s.veelhoek(k, x - b, y, x + .5, y - ho * .37, x + b + 1, y);
        }
    }
    private static void plas(Decor.Vel v, int x, int y, int r, int k) {
        v.lucht.ovaal(x, y, r, r * .24, k);
        v.lucht.vlak(x - r / 2, y - 1, r / 2 + 2, 1, v.lichter(k, .55f));
        v.lucht.vlak(x + 2, y + 1, r / 3, 1, v.lichter(k, .4f));
    }
    private static void schuil(Decor.Vel v, int x, int voet) {
        int hout = v.kl(0xffc08a54, .08f), d = v.donker(hout, .35f), doek = v.kl(v.k.fel, .05f), schaduw = v.donker(doek, .28f);
        int ho = Math.round(v.h * .30f), top = voet - ho;
        // lantern light on the sky around the shelter, not on pages so low that it would fall on the floor
        int gloed = v.nacht ? 0xff8a6a30 : 0xffffd98a;
        for (int y = -20; y <= 20 && v.h > 100; y++)
            for (int xx = -20; xx <= 20; xx++)
                if (xx * xx + y * y < 400 && ((xx + y) & 1) == 0 && (xx * xx + y * y < 150 || (xx & 1) == 0))
                    v.lucht.zet(x + 46 + xx, top + 20 + y, gloed);
        // plank walls with a dark doorway and a bedroll
        v.midden.vlak(x + 2, top + 10, 40, ho - 10, hout);
        v.midden.vlak(x + 32, top + 10, 10, ho - 10, v.donker(hout, .18f));
        for (int i = x + 8; i < x + 42; i += 7) v.midden.vlak(i, top + 10, 1, ho - 10, d);
        v.midden.veelhoek(v.donker(hout, .65f), x + 9, voet, x + 9, voet - 14, x + 18, voet - 20, x + 27, voet - 14, x + 27, voet);
        v.midden.vlak(x + 10, voet - 5, 16, 5, v.kl(v.k.tweede, 0));
        v.midden.vlak(x + 2, voet - ho / 2, 7, 3, d);
        v.midden.vlak(x + 27, voet - ho / 2, 15, 3, d);
        // a tarp over a ridge pole, with a loose hem and two patches
        v.midden.lijn(x + 4, top - 2, x + 26, top - 10, 3, v.kl(HOUT));
        v.midden.veelhoek(doek, x - 9, top + 17, x + 16, top - 7, x + 27, top + 1, x + 18, top + 12, x + 9, top + 10, x + 1, top + 19);
        v.midden.veelhoek(schaduw, x + 16, top - 7, x + 50, top + 9, x + 49, top + 16, x + 40, top + 11, x + 31, top + 15, x + 22,
                top + 10, x + 18, top + 12);
        v.midden.lijn(x + 16, top - 7, x + 49, top + 9, 2, v.lichter(doek, .3f));
        v.midden.lijn(x + 16, top - 7, x - 8, top + 16, 2, v.lichter(doek, .3f));
        v.midden.vlak(x + 6, top + 6, 6, 5, v.kl(v.k.tweede, 0));
        v.midden.vlak(x + 31, top + 5, 7, 5, v.donker(v.kl(v.k.basis, 0), .15f));
        v.midden.lijn(x - 9, top + 18, x - 13, voet - 1, 1, INKT);
        v.midden.vlak(x - 15, voet - 4, 4, 4, d);
        // lantern under the eave
        v.midden.vlak(x + 46, top + 12, 1, 5, INKT);
        v.midden.vlak(x + 43, top + 16, 7, 2, INKT);
        v.midden.vlak(x + 43, top + 18, 7, 8, 0xffffd24a);
        v.midden.vlak(x + 45, top + 19, 3, 6, 0xfffffbd0);
        v.midden.vlak(x + 42, top + 26, 9, 2, INKT);
    }
    private static void rugzak(Decor.Vel v, int x, int voet) {
        int k = v.kl(v.k.tweede, 0), d = v.donker(k, .3f);
        v.voor.vlak(x + 2, voet - 20, 18, 20, k);
        v.voor.vlak(x + 4, voet - 23, 14, 3, k);
        v.voor.vlak(x + 16, voet - 19, 4, 19, d);
        v.voor.vlak(x, voet - 13, 3, 11, d);
        v.voor.vlak(x + 5, voet - 10, 11, 8, d);
        v.voor.vlak(x + 5, voet - 10, 11, 2, v.lichter(k, .3f));
        v.voor.vlak(x + 6, voet - 18, 2, 7, INKT);
        v.voor.vlak(x + 13, voet - 18, 2, 7, INKT);
        v.voor.vlak(x + 1, voet - 27, 20, 5, v.kl(v.k.fel, 0));
        v.voor.vlak(x + 6, voet - 27, 2, 5, INKT);
        v.voor.vlak(x + 14, voet - 27, 2, 5, INKT);
    }

    // ---- slagveld ----
    /** An old arena at sunset: a broken arch, torn banners, stuck swords, shields and a fire bowl. */
    private static void slagveld(Decor.Vel v) {
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), l = links(v), r = rechts(v), voet = v.grond + 5;
        // sunset in bands, with a low sun
        int[] avond = v.nacht ? new int[] {0xff171233, 0xff2a1a44, 0xff45224c, 0xff672d47, 0xff8a3f3c}
                : new int[] {0xff9c7fc0, 0xffd4879f, 0xfff29a7c, 0xffffb968, 0xffffd884};
        for (int y = 0; y < v.grond; y++) {
            double q = y * 4.999 / v.grond;
            int i = (int) q;
            boolean meng = q - i > .72 && i < 4 && ((y & 1) == 0);
            v.lucht.vlak(0, y, v.w, 1, Scene.mix(avond[meng ? i + 1 : i], v.k.basis, .14f));
        }
        v.lucht.rond(l - 84, v.grond - v.h * .27, v.h * .17, v.nacht ? 0xffd9774a : 0xfffff0b0);
        for (int i = 0; i < 6; i++) {
            int x = v.r.nextInt(v.w), y = v.h / 9 + v.r.nextInt(v.h / 4);
            v.lucht.vlak(x, y, 24 + v.r.nextInt(26), 2, v.nacht ? 0xff54305a : 0xffffc9a8);
        }
        // the far wall of the arena, broken at the top
        int muur = Scene.mix(v.kl(0xffb0708a, .2f), v.lucht.lees(2, v.grond - 20), .30f), gat = v.donker(muur, .35f);
        int mh = Math.round(v.h * .22f);
        for (int x = 0; x < v.w; x += 18) {
            int h = mh + (int) Math.round(Math.sin(x * .05 + 2) * 8) + v.r.nextInt(5);
            v.ver.vlak(x, v.grond + 2 - h, 18, h, muur);
            v.ver.vlak(x, v.grond + 2 - h, 9, 3 + v.r.nextInt(3), 0);
            v.ver.vlak(x, v.grond + 2 - mh + 8, 18, 2, v.lichter(muur, .25f));
            v.ver.vlak(x + 5, v.grond - 9, 8, 11, gat);
            v.ver.vlak(x + 6, v.grond - 11, 6, 2, gat);
            if (h > mh - 2)
                v.ver.vlak(x + 6, v.grond + 2 - mh + 1, 6, 7, gat);
        }
        // broken arch around the box, and columns that shrink into the distance
        int steen = v.kl(0xffe2c3a0, .18f);
        int top = Math.round(v.h * .29f), spr = v.doosB / 2 + 10;
        boog(v, v.doos - 11, top + spr * 3 / 5, spr, v.grond + 6, steen);
        if (l > 110) {
            zuil(v.ver, v, l - 108, v.grond + 2, 11, Math.round(v.h * .40f), v.lichter(steen, .06f));
            zuil(v.ver, v, l - 138, v.grond, 9, Math.round(v.h * .19f), v.donker(steen, .1f));
        }
        // tiled floor with cracks
        int vloer = v.kl(0xffc9a585, .2f), voeg = v.donker(vloer, .25f);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, vloer);
        for (int i = -18; i <= 18; i++) v.lucht.lijn(v.doos + i * v.w * .05, v.grond, v.doos + i * v.w * .14, v.h, 1, voeg);
        for (double q = .09; q < 1; q *= 1.55) v.lucht.vlak(0, v.grond + (int) (q * (v.h - v.grond)), v.w, 1, voeg);
        for (int i = 0; i < 9; i++) {
            int x = v.r.nextInt(Math.max(1, v.w)), y = v.grond + 5 + v.r.nextInt(Math.max(1, v.h - v.grond - 10)), k = v.donker(vloer, .5f);
            v.lucht.lijn(x, y, x + 5, y + 3, 1, k);
            v.lucht.lijn(x + 5, y + 3, x + 7, y + 8, 1, k);
            v.lucht.lijn(x + 5, y + 3, x + 13, y + 2, 1, k);
        }
        // banners
        banier(v, rand(l - 66), voet, Math.round(v.h * .50f), a);
        banier(v, r + 6, voet, Math.round(v.h * .54f), b);
        // fire bowl
        if (l > 66)
            vuurschaal(v, rand(l - 132) + 16, voet);
        // weapons in the ground and shields
        if (l > 130) {
            zwaard(v.midden, v, l - 100, voet, Math.round(v.h * .25f), 4);
            speer(v, l - 83, voet, Math.round(v.h * .40f), f);
        } else if (l <= 66)
            speer(v, rand(l - 6), voet, Math.round(v.h * .56f), f);
        schild(v.midden, v, rand(l - 50), voet - 11, 12, a, true);
        schild(v.midden, v, r + 22, voet - 10, 11, f, false);
        zwaard(v.midden, v, r + 38, voet, Math.round(v.h * .24f), -4);
        // big sword in a rock and a helmet in front
        int rots = v.kl(0xff99909f, .2f), sx = rand(l - 40) + 14;
        Stip s = v.voor;
        s.lijn(sx - 2, v.h - 10, sx + 9, v.h - 31, 6, v.kl(STAAL, .1f));
        s.lijn(sx - 3, v.h - 11, sx + 7, v.h - 30, 1, v.kl(WIT, 0));
        s.lijn(sx + 2, v.h - 34, sx + 17, v.h - 27, 4, v.kl(GOUD, .03f));
        s.lijn(sx + 10, v.h - 33, sx + 14, v.h - 41, 4, v.kl(0xff8a5a34));
        s.rond(sx + 15, v.h - 42, 3.5, v.kl(GOUD, .03f));
        s.veelhoek(rots, sx - 18, v.h, sx - 13, v.h - 10, sx - 4, v.h - 15, sx + 8, v.h - 11, sx + 17, v.h);
        s.veelhoek(v.donker(rots, .3f), sx + 2, v.h - 13, sx + 8, v.h - 11, sx + 17, v.h, sx + 4, v.h);
        s.veelhoek(v.lichter(rots, .35f), sx - 13, v.h - 10, sx - 4, v.h - 15, sx - 3, v.h - 12, sx - 10, v.h - 8);
        if (l > 90)
            helm(v, l - 89, v.h - 2, f);
        for (int i = 0; i < 3; i++) brok(v, i == 0 ? r + 6 : i == 1 ? v.w - Decor.RUIM - 24 : rand(l - 140), v.h, 8 + i, rots);
    }
    private static void zuil(Stip s, Decor.Vel v, int x, int voet, int b, int ho, int k) {
        int d = v.donker(k, .28f);
        s.vlak(x, voet - ho, b, ho, k);
        s.vlak(x + b * 2 / 3, voet - ho, b - b * 2 / 3, ho, d);
        s.vlak(x + b / 4, voet - ho, 1, ho, d);
        s.veelhoek(k, x, voet - ho, x, voet - ho - 6, x + b * .35, voet - ho - 2, x + b * .6, voet - ho - 8, x + b, voet - ho);
        s.vlak(x - 2, voet - 5, b + 4, 5, k);
        for (int y = voet - 14; y > voet - ho; y -= 11) s.vlak(x, y, b, 1, d);
    }
    private static void boog(Decor.Vel v, int cx, int cy, int r, int voet, int steen) {
        int d = v.donker(steen, .28f), dik = 12;
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? cx - r - dik : cx + r;
            v.ver.vlak(x, cy, dik, voet - cy, steen);
            v.ver.vlak(x + dik - 3, cy, 3, voet - cy, d);
            v.ver.vlak(x - 2, cy - 1, dik + 4, 4, v.lichter(steen, .25f));
            for (int y = cy + 14; y < voet - 6; y += 12) v.ver.vlak(x, y, dik, 1, d);
        }
        for (int i = 0; i <= 120; i++) {
            double h = Math.PI + Math.PI * i / 120.0;
            if (i > 74 && i < 100)
                continue;
            int k = i % 15 == 0 ? d : steen;
            v.ver.lijn(cx + Math.cos(h) * r, cy + Math.sin(h) * r, cx + Math.cos(h) * (r + dik), cy + Math.sin(h) * (r + dik), 2, k);
        }
        v.ver.vlak(cx - 4, cy - r - dik - 2, 9, dik + 3, v.lichter(steen, .2f));
    }
    private static void banier(Decor.Vel v, int x, int voet, int ho, int k) {
        int top = voet - ho, hout = v.kl(HOUT), lang = ho * 3 / 5, licht = v.kl(0xfffff0c8, .05f);
        v.midden.vlak(x, top - 4, 3, ho + 4, hout);
        v.midden.veelhoek(v.kl(STAAL, .1f), x - 2, top - 4, x + 1.5, top - 13, x + 5, top - 4);
        v.midden.veelhoek(k, x + 3, top, x + 13, top + 3, x + 22, top, x + 20, top + lang * .45, x + 23, top + lang,
                x + 18, top + lang - 8, x + 14, top + lang + 2, x + 10, top + lang - 11, x + 6, top + lang - 3, x + 3, top + lang - 6);
        v.midden.veelhoek(v.donker(k, .26f), x + 13, top + 3, x + 16, top + 2, x + 14, top + lang * .5, x + 16, top + lang - 3,
                x + 14, top + lang + 2, x + 11, top + lang - 9, x + 10, top + lang * .5);
        v.midden.veelhoek(licht, x + 12, top + 8, x + 18, top + 15, x + 12, top + 22, x + 6, top + 15);
        v.midden.vlak(x + 3, top, 20, 2, v.kl(GOUD, .03f));
    }
    private static void vuurschaal(Decor.Vel v, int x, int voet) {
        int steen = v.kl(0xffc9ac90, .2f), d = v.donker(steen, .3f), brons = v.kl(0xff8a5a3a, .1f), top = voet - Math.round(v.h * .30f);
        v.midden.vlak(x - 6, top + 8, 12, voet - top - 8, steen);
        v.midden.vlak(x + 2, top + 8, 4, voet - top - 8, d);
        v.midden.vlak(x - 10, voet - 6, 20, 6, steen);
        v.midden.vlak(x - 9, top + 7, 18, 4, steen);
        int h = Math.round(v.h * .24f);
        v.midden.veelhoek(0xffff6a2e, x - 13, top, x - 15, top - h * .5, x - 8, top - h * .36, x - 6, top - h * .78, x - 1, top - h * .55,
                x + 3, top - h, x + 7, top - h * .52, x + 12, top - h * .7, x + 14, top - h * .28, x + 13, top);
        v.midden.veelhoek(0xffffb52e, x - 9, top, x - 8, top - h * .35, x - 3, top - h * .26, x + 1, top - h * .66, x + 5, top - h * .3,
                x + 9, top - h * .42, x + 9, top);
        v.midden.veelhoek(0xfffff0a0, x - 4, top, x - 2, top - h * .24, x + 1, top - h * .36, x + 5, top);
        v.midden.veelhoek(brons, x - 16, top - 2, x + 16, top - 2, x + 9, top + 8, x - 9, top + 8);
        v.midden.vlak(x - 17, top - 3, 34, 3, v.lichter(brons, .3f));
        v.midden.veelhoek(v.donker(brons, .3f), x + 4, top, x + 15, top, x + 9, top + 8, x + 2, top + 8);
    }
    private static void zwaard(Stip s, Decor.Vel v, int x, int voet, int ho, int scheef) {
        int top = voet - ho;
        s.lijn(x, voet, x + scheef, top + 9, 4, v.kl(STAAL, .1f));
        s.lijn(x - 1, voet - 2, x + scheef - 1, top + 9, 1, v.kl(WIT, 0));
        s.vlak(x + scheef - 6, top + 7, 13, 3, v.kl(GOUD, .03f));
        s.vlak(x + scheef - 1, top, 3, 7, v.kl(0xff8a5a34));
        s.rond(x + scheef + .5, top - 1, 2.6, v.kl(GOUD, .03f));
    }
    private static void speer(Decor.Vel v, int x, int voet, int ho, int lint) {
        v.midden.vlak(x, voet - ho, 2, ho, v.kl(HOUT));
        v.midden.veelhoek(v.kl(STAAL, .1f), x - 3, voet - ho, x + 1, voet - ho - 12, x + 5, voet - ho, x + 1, voet - ho + 4);
        v.midden.veelhoek(lint, x + 2, voet - ho + 5, x + 13, voet - ho + 7, x + 7, voet - ho + 10, x + 12, voet - ho + 15, x + 2, voet - ho + 11);
    }
    private static void schild(Stip s, Decor.Vel v, int x, int y, int r, int k, boolean kruis) {
        int goud = v.kl(GOUD, .05f), licht = v.kl(0xfffff0c8, .05f);
        s.rond(x, y, r, v.donker(goud, .2f));
        s.rond(x, y, r - 2, k);
        for (int yy = y - r + 2; yy <= y + r - 2; yy++)
            for (int xx = x - r + 2; xx <= x + r - 2; xx++)
                if (s.lees(xx, yy) == k && (kruis ? Math.abs(xx - x) < 2 || Math.abs(yy - y) < 2 : xx < x == yy < y))
                    s.zet(xx, yy, licht);
        s.rond(x, y, 3.2, goud);
    }
    private static void helm(Decor.Vel v, int x, int voet, int pluim) {
        int m = v.kl(0xffb9c2d4, .12f), d = v.donker(m, .3f), goud = v.kl(GOUD, .05f);
        v.voor.veelhoek(pluim, x + 2, voet - 15, x + 5, voet - 23, x + 12, voet - 26, x + 20, voet - 23, x + 26, voet - 13, x + 20,
                voet - 17, x + 12, voet - 19);
        v.voor.ovaal(x + 11, voet - 11, 10, 9, m);
        v.voor.vlak(x + 1, voet - 11, 20, 11, m);
        v.voor.vlak(x + 16, voet - 14, 5, 14, d);
        v.voor.vlak(x + 1, voet - 12, 20, 2, goud);
        v.voor.vlak(x + 4, voet - 9, 14, 3, INKT);
        v.voor.vlak(x + 10, voet - 9, 3, 9, INKT);
    }

    // ---- bloesem ----
    /** A Japanese street in spring: blossom trees, a shop, poles with wires, a train and a bicycle. */
    private static void bloesem(Decor.Vel v) {
        int l = links(v), r = rechts(v), voet = v.grond + 5, wit = v.kl(WIT, .02f);
        int roze = v.kl(0xffff9ec4, .07f), rozeD = v.kl(0xffe8709f, .08f), rozeL = v.kl(0xffffcfe2, .05f);
        Decor.zon(v, v.doos + v.doosB / 3, v.h / 5, v.h / 9, false);
        Decor.wolk(v, v.w * 2 / 5, v.h / 9, 30);
        // a far mountain with snow
        int berg = Scene.mix(v.kl(0xff7f8fd0, .3f), v.lucht.v[0], .45f), bx = rand(l - 92);
        double bt = v.grond - v.h * .48;
        v.ver.veelhoek(berg, bx - 86, v.grond, bx - 13, bt, bx + 13, bt, bx + 86, v.grond);
        v.ver.veelhoek(v.kl(0xffffffff, .04f), bx - 29, bt + v.h * .09, bx - 13, bt, bx + 13, bt, bx + 29, bt + v.h * .09, bx + 17, bt + v.h * .065,
                bx + 9, bt + v.h * .12, bx, bt + v.h * .07, bx - 10, bt + v.h * .11, bx - 18, bt + v.h * .065);
        // wires
        int draad = v.nacht ? 0xff7e8ab0 : 0xff6b7290, paalX = rand(l - 12), paalY = Math.round(v.h * .15f);
        for (int i = 0; i < 3; i++) {
            int y = paalY + 2 + i * 6;
            for (int x = 0; x < v.w; x++) {
                double q = x < paalX ? (paalX - x) / (double) v.w : (x - paalX) / (double) v.w;
                v.lucht.zet(x, y + (int) Math.round(Math.sin(Math.min(1, q * 1.5) * Math.PI) * 6 + q * 4), draad);
            }
        }
        // embankment with a little train
        int dijk = v.kl(0xff8cc56a, .12f), dy = v.grond - Math.round(v.h * .17f);
        v.ver.vlak(0, dy, v.w, v.grond + 3 - dy, dijk);
        for (int x = 3; x < v.w; x += 9) v.ver.vlak(x, dy + 5 + x % 7, 3, 2, v.donker(dijk, .2f));
        v.ver.vlak(0, dy - 2, v.w, 2, v.kl(0xff7a6a66, .1f));
        int trein = v.kl(v.k.tweede, .05f), room = v.kl(0xfffff3d6, .05f), raam = v.nacht ? 0xffffe27a : 0xff9fd4f0;
        int eind = l - 66;
        for (int c = -2; c < 3; c++) {
            int x = eind - 46 - c * 49, y = dy - 23;
            v.ver.vlak(x, y + 2, 46, 17, room);
            v.ver.vlak(x + 2, y, 42, 2, v.donker(trein, .3f));
            v.ver.vlak(x, y + 12, 46, 7, trein);
            for (int i = 0; i < 4; i++) v.ver.vlak(x + 4 + i * 10, y + 4, 8, 7, raam);
            v.ver.vlak(x + 4, y + 19, 9, 3, INKT);
            v.ver.vlak(x + 33, y + 19, 9, 3, INKT);
            if (c < 2)
                v.ver.vlak(x - 3, y + 13, 3, 3, INKT);
        }
        // pavement and street
        int stoep = v.kl(0xffd9d3d6, .2f), weg = v.kl(0xff8d8fa6, .2f);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, stoep);
        v.lucht.vlak(0, v.grond + 13, v.w, v.h - v.grond - 13, weg);
        v.lucht.vlak(0, v.grond + 13, v.w, 2, wit);
        for (int x = 4; x < v.w; x += 24) v.lucht.vlak(x, v.grond + (v.h - v.grond) * 2 / 3, 12, 2, wit);
        for (int x = v.doos % 14; x < v.w; x += 14) v.lucht.vlak(x, v.grond, 1, 13, v.donker(stoep, .15f));
        // petals in the air and on the street
        for (int i = 0; i < v.w * v.h / 420; i++) {
            int x = v.r.nextInt(v.w), y = v.r.nextInt(v.h - 3), k = i % 3 == 0 ? rozeD : i % 3 == 1 ? roze : v.kl(0xffffb4d2, .05f);
            v.lucht.vlak(x, y, 3, 2, k);
            v.lucht.vlak(x + 1, y + 2, 2, 1, k);
        }
        // utility pole
        int paal = v.kl(0xff7a6258, .15f);
        v.midden.vlak(paalX, paalY - 4, 4, voet - paalY + 4, paal);
        v.midden.vlak(paalX + 3, paalY - 4, 1, voet - paalY + 4, v.donker(paal, .3f));
        for (int i = 0; i < 2; i++) {
            v.midden.vlak(paalX - 9 + i * 2, paalY + i * 8, 22 - i * 4, 2, v.donker(paal, .2f));
            v.midden.vlak(paalX - 8 + i * 2, paalY - 3 + i * 8, 2, 3, wit);
            v.midden.vlak(paalX + 10 - i * 2, paalY - 3 + i * 8, 2, 3, wit);
        }
        // trees behind the shop and to the right of the box
        sakura(v, r + 20, voet, Math.round(v.h * .58f), roze, rozeD, rozeL);
        // on a narrow page the left tree grows taller, so that it shows above the shop
        sakura(v, l > 100 ? Math.max(30, l - 142) : Decor.RUIM + 12, voet, Math.round(v.h * (l > 100 ? .50f : .66f)), roze, rozeD, rozeL);
        winkel(v, rand(l - 66), voet);
        // crossing barrier on the right
        int gx = r + 6;
        v.midden.vlak(gx + 20, voet - 30, 3, 30, INKT);
        for (int i = -4; i < 34; i++) v.midden.vlak(gx + i, voet - 17, 1, 5, Math.floorMod(i, 10) < 5 ? v.kl(GOUD, .03f) : INKT);
        v.midden.rond(gx + 21.5, voet - 32, 4, 0xffff5a5a);
        // low wall with a rail, fallen petals and a bicycle
        int muur = v.kl(0xffc7c2cc, .25f), mv = v.h;
        for (int x = 0; x < v.w; x += 18) {
            v.voor.vlak(x, mv - 9, 18, 9, muur);
            v.voor.vlak(x + 16, mv - 9, 2, 9, v.donker(muur, .25f));
            v.voor.vlak(x, mv - 11, 18, 2, v.lichter(muur, .4f));
            v.voor.vlak(x + 3 + v.r.nextInt(7), mv - 11, 3, 2, roze);
            v.voor.vlak(x + 2 + v.r.nextInt(10), mv - 5 + v.r.nextInt(3), 2, 2, rozeD);
        }
        int reling = v.kl(0xff5b6280, .15f);
        for (int x = 5; x < v.w; x += 14) v.voor.vlak(x, mv - 17, 2, 6, reling);
        v.voor.vlak(0, mv - 18, v.w, 2, reling);
        // not on a page so narrow that the box would cut the bicycle in half
        if (l >= 54)
            fiets(v, rand(l - 54), v.h - 4, v.kl(v.k.fel, 0));
    }
    private static void sakura(Decor.Vel v, int x, int voet, int ho, int k, int d, int licht) {
        int stam = v.kl(0xff7a4a44, .1f), r = Math.max(7, ho / 4), y = voet - ho + r;
        v.midden.veelhoek(stam, x - 4, voet, x - 2, voet - ho * .4, x - 3, y, x + 2, y, x + 3, voet - ho * .4, x + 5, voet);
        v.midden.lijn(x, voet - ho * .36, x - r, y + r * .5, 3, stam);
        v.midden.lijn(x, voet - ho * .44, x + r, y + r * .4, 3, stam);
        double[][] pluk = {{-1.05, .55, .72}, {1.05, .55, .72}, {.45, .72, .66}, {-.55, -.05, .76}, {.6, -.02, .78}, {0, -.15, .9}, {-.25, .65, .66}};
        for (int i = 0; i < pluk.length; i++) {
            double px = x + pluk[i][0] * r, py = y + pluk[i][1] * r, q = pluk[i][2] * r;
            v.midden.rond(px + 2, py + 2, q, d);
            v.midden.rond(px, py, q, k);
        }
        for (int i = 0; i < r + 4; i++) {
            int px = x - r + v.r.nextInt(r * 2), py = y - r / 2 + v.r.nextInt(r * 3 / 2);
            if (v.midden.lees(px, py) == k)
                v.midden.vlak(px, py, 3, 2, i % 3 == 0 ? d : licht);
        }
    }
    private static void winkel(Decor.Vel v, int x, int voet) {
        int muur = v.kl(0xfff3e4c8, .08f), hout = v.kl(0xff8a5a3c, .1f), dak = v.kl(0xff4d5a7c, .25f), doek = v.kl(v.k.basis, 0);
        int b = 58, ho = Math.round(v.h * .25f), top = voet - ho;
        v.midden.vlak(x, top, b, ho, muur);
        v.midden.vlak(x + b - 5, top, 5, ho, v.donker(muur, .22f));
        v.midden.vlak(x, top, 3, ho, hout);
        v.midden.vlak(x + b - 3, top, 3, ho, v.donker(hout, .3f));
        // roof with upturned eaves
        v.midden.veelhoek(dak, x - 9, top - 3, x - 3, top, x + b + 3, top, x + b + 9, top - 3, x + b + 4, top + 5, x - 4, top + 5);
        v.midden.veelhoek(dak, x + 1, top, x + 9, top - 14, x + b - 9, top - 14, x + b - 1, top);
        for (int i = x + 8; i < x + b - 6; i += 6) v.midden.lijn(i, top - 12, i - 2, top + 1, 1, v.donker(dak, .3f));
        v.midden.vlak(x + 7, top - 16, b - 14, 3, v.donker(dak, .35f));
        // doorway with a split curtain, and a lattice window
        v.midden.vlak(x + 7, top + 8, 27, ho - 8, v.nacht ? 0xffffd27a : v.donker(hout, .45f));
        v.midden.vlak(x + 6, top + 8, 29, 2, hout);
        for (int i = 0; i < 3; i++) {
            v.midden.vlak(x + 7 + i * 9, top + 10, 8, 12, doek);
            v.midden.vlak(x + 13 + i * 9, top + 10, 2, 12, v.donker(doek, .25f));
        }
        v.midden.vlak(x + 7, top + 14, 27, 2, v.kl(WIT, .02f));
        v.midden.vlak(x + 39, top + 10, 14, 15, v.nacht ? 0xffffe27a : v.kl(0xffbfe6ff, .05f));
        for (int i = 0; i <= 14; i += 7) v.midden.vlak(x + 39 + Math.min(13, i), top + 10, 1, 15, hout);
        v.midden.vlak(x + 39, top + 17, 14, 1, hout);
        v.midden.vlak(x + 37, top + 25, 18, 3, hout);
        // paper lantern
        int lx = x - 2, ly = top + 14;
        v.midden.vlak(lx, top + 5, 1, 4, INKT);
        v.midden.ovaal(lx + .5, ly, 6, 7, v.nacht ? 0xffff7a4a : 0xffe8483c);
        v.midden.vlak(lx - 5, ly - 2, 11, 1, v.nacht ? 0xffffc04a : 0xffb8322e);
        v.midden.vlak(lx - 5, ly + 2, 11, 1, v.nacht ? 0xffffc04a : 0xffb8322e);
        v.midden.vlak(lx - 2, ly - 8, 5, 2, INKT);
        v.midden.vlak(lx - 2, ly + 6, 5, 2, INKT);
    }
    private static void ring(Stip s, int cx, int cy, int r, int dik, int k) {
        for (int y = -r; y <= r; y++)
            for (int x = -r; x <= r; x++) {
                double d = Math.hypot(x, y);
                if (d <= r + .4 && d > r - dik + .4)
                    s.zet(cx + x, cy + y, k);
            }
    }
    private static void fiets(Decor.Vel v, int x, int voet, int k) {
        int a = x + 9, b = x + 35, y = voet - 9;
        Stip s = v.voor;
        for (int w : new int[] {a, b}) {
            ring(s, w, y, 9, 2, INKT);
            s.lijn(w - 6, y, w + 6, y, 1, v.kl(STAAL, .1f));
            s.lijn(w, y - 6, w, y + 6, 1, v.kl(STAAL, .1f));
        }
        s.lijn(a, y, x + 19, y - 11, 2, k);
        s.lijn(x + 19, y - 11, x + 31, y - 11, 2, k);
        s.lijn(x + 31, y - 11, x + 22, y, 2, k);
        s.lijn(x + 22, y, a, y, 2, k);
        s.lijn(x + 18, y - 14, x + 22, y, 2, k);
        s.lijn(b, y, x + 30, y - 16, 2, k);
        s.vlak(x + 15, y - 16, 7, 3, INKT);
        s.vlak(x + 27, y - 18, 7, 2, INKT);
        s.vlak(x + 33, y - 17, 9, 7, v.kl(0xffc98f5a, .08f));
        s.vlak(x + 34, y - 19, 3, 2, v.kl(0xffff9ec4, .05f));
        s.vlak(x + 38, y - 20, 3, 3, v.kl(0xffff9ec4, .05f));
        s.rond(x + 22, y, 2, INKT);
    }
}
