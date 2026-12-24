package nl.duodeck;

import java.util.Map;

/** Pages from the workshop side of life: klas, modelbaan, museum, werkbank, toekomst. */
final class DecorWerk {
    private static final int WIT = 0xfff7f9fc, HOUT = 0xffa8693a, INKT = 0xff20243a, STAAL = 0xffaab4c6, GOUD = 0xffe8b23c, DRAAD = 0xff8b93ad;

    static void voegToe(Map<String, Decor.Maker> soorten) {
        soorten.put("klas", DecorWerk::klas);
        soorten.put("modelbaan", DecorWerk::modelbaan);
        soorten.put("museum", DecorWerk::museum);
        soorten.put("werkbank", DecorWerk::werkbank);
        soorten.put("toekomst", DecorWerk::toekomst);
    }
    private static int links(Decor.Vel v) {
        return v.doos - v.doosB / 2;
    }
    private static int rechts(Decor.Vel v) {
        return v.doos + v.doosB / 2;
    }
    private static void planken(Decor.Vel v, int hout) {
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, hout);
        for (int y = v.grond + 5, q = 0; y < v.h; y += 6 + q++) {
            v.lucht.vlak(0, y, v.w, 1, v.donker(hout, .25f));
            for (int x = (q * 37) % 53; x < v.w; x += 53) v.lucht.vlak(x, y - 5, 1, 5, v.donker(hout, .2f));
        }
        v.lucht.vlak(0, v.grond, v.w, 2, v.donker(hout, .35f));
    }

    // ---- klas ----
    /** A classroom: chalk drawings on a large board, globe, abacus, books, a school desk and pencils. */
    private static void klas(Decor.Vel v) {
        int hout = v.kl(0xffd59a5c, .1f), rand = v.kl(0xffa8693a, .08f), bord = v.kl(0xff2f6b57, .22f), krijt = v.kl(0xfff4f7ee, .03f);
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), geel = v.kl(0xffffd95a, .05f), roze = v.kl(0xffffa9b8, .05f);
        planken(v, hout);
        // the blackboard
        int l = Math.max(14, links(v) - 118), r = Math.min(v.w - 14, rechts(v) + (v.w - rechts(v) > 90 ? 76 : 14)),
                top = Math.round(v.h * .15f), onder = v.grond - 13;
        v.ver.vlak(l - 4, top - 4, r - l + 8, onder - top + 8, rand);
        v.ver.vlak(l - 4, top - 4, r - l + 8, 2, v.lichter(rand, .35f));
        v.ver.vlak(l, top, r - l, onder - top, bord);
        v.ver.vlak(l, top, r - l, 2, v.donker(bord, .4f));
        v.ver.vlak(l, top, 2, onder - top, v.donker(bord, .4f));
        v.ver.vlak(l - 6, onder + 4, r - l + 12, 4, v.donker(rand, .2f));
        for (int i = 0; i < 3; i++) v.ver.vlak(l + 12 + i * 13, onder + 2, 8, 2, i == 0 ? krijt : i == 1 ? geel : roze);
        v.ver.vlak(r - 24, onder, 14, 4, v.kl(0xff6c7690));
        for (int x : new int[] {l + 6, r - 9}) v.ver.vlak(x, onder + 8, 3, v.grond + 3 - onder - 8, v.donker(rand, .2f));
        // chalk: the sum beside the box, the drawings further left and a star above the box
        int sx = Math.max(l + 6, links(v) - 46), sy = top + 7;
        String[][] cijfers = {{".1.", "11.", ".1.", ".1.", "111"}, {"...", ".1.", "111", ".1.", "..."}, {"11.", "..1", ".1.", "1..", "111"},
                {"...", "111", "...", "111", "..."}};
        for (int i = 0; i < 4; i++) v.ver.prent(sx + i * 8, sy, 2, cijfers[i], '1', krijt);
        v.ver.vlak(sx + 34, sy + 9, 9, 1, geel);
        int tx = links(v) - 82, ty = top + 9, zx = links(v) - 102, zy = top + 19;
        if (tx > l + 3) {
            v.ver.lijn(tx, ty + 26, tx + 15, ty, 1, krijt);
            v.ver.lijn(tx + 15, ty, tx + 30, ty + 26, 1, krijt);
            v.ver.lijn(tx, ty + 26, tx + 30, ty + 26, 1, krijt);
            v.ver.lijn(tx + 6, ty + 16, tx + 11, ty + 19, 1, roze);
            for (int i = 0; i < 4; i++) v.ver.lijn(tx + 2 + i * 5, ty + 33, tx + i * 5, ty + 42, 1, krijt);
            v.ver.lijn(tx - 3, ty + 40, tx + 21, ty + 35, 1, krijt);
        }
        if (zx > l + 14) {
            v.ver.rond(zx, zy, 7, geel);
            v.ver.rond(zx, zy, 5, bord);
            for (int i = 0; i < 8; i++) {
                double h = i * Math.PI / 4;
                v.ver.lijn(zx + Math.cos(h) * 10, zy + Math.sin(h) * 10, zx + Math.cos(h) * 14, zy + Math.sin(h) * 14, 1, geel);
            }
        }
        int ux = Math.min(r - 14, v.doos + 8), uy = top + 8;
        for (int i = 0; i < 5; i++) {
            double h = i * Math.PI * .8 - Math.PI / 2, n = h + Math.PI * .8;
            v.ver.lijn(ux + Math.cos(h) * 6, uy + Math.sin(h) * 6, ux + Math.cos(n) * 6, uy + Math.sin(n) * 6, 1, geel);
        }
        // paper plane and a planet on threads
        int px = Math.min(v.w - 44, rechts(v) - 6), py = Math.max(5, top - 15);
        v.hemel.vlak(px + 14, 0, 1, py + 5, DRAAD);
        v.hemel.veelhoek(v.kl(WIT, .03f), px, py + 3, px + 30, py, px + 12, py + 9);
        v.hemel.veelhoek(v.kl(0xffc4cede, .1f), px + 12, py + 9, px + 30, py, px + 17, py + 16);
        int qx = Math.max(20, l - 2), qy = Math.max(7, top - 14);
        v.hemel.vlak(qx, 0, 1, qy, DRAAD);
        v.hemel.rond(qx, qy, 7, f);
        v.hemel.ovaal(qx, qy + 1, 12, 2, v.lichter(b, .3f));
        int voet = v.grond + 6;
        // bookshelf at the far left
        int kx = r - rechts(v) > 60 ? rechts(v) + 26 : Math.min(12, links(v) - 140), kh = Math.round(v.h * .36f);
        v.midden.vlak(kx, voet - kh, 34, kh, rand);
        v.midden.vlak(kx + 3, voet - kh + 3, 28, kh - 6, v.donker(rand, .45f));
        int[] kaft = {a, b, f, geel, v.kl(0xff4fc78e, .05f)};
        for (int rij = 0; rij < 2; rij++) {
            int plank = voet - 3 - rij * (kh / 2 - 1);
            for (int x = kx + 4, i = rij; x < kx + 28; x += 5, i++) {
                int ho = kh / 2 - 9 + i * 3 % 5;
                v.midden.vlak(x, plank - ho, 4, ho, kaft[(i + rij * 2) % 5]);
                v.midden.vlak(x, plank - ho + 3, 4, 2, krijt);
            }
            v.midden.vlak(kx + 2, plank, 30, 3, rand);
        }
        // globe on its stand
        int gx = links(v) - 24, gr = Math.max(10, v.h / 10), gy = voet - gr - 15,
                koper = v.kl(GOUD, .08f), zee = v.kl(0xff4aa8e8, .12f), land = v.kl(0xff62b663, .08f);
        for (double h = -1.1; h < 2.2; h += .08) v.midden.rond(gx + Math.cos(h) * (gr + 3), gy + Math.sin(h) * (gr + 3), 1.6, koper);
        v.midden.rond(gx, gy, gr + 1, zee);
        v.midden.ovaal(gx - gr * .35, gy - gr * .35, gr * .45, gr * .3, land);
        v.midden.ovaal(gx - gr * .1, gy - gr * .1, gr * .22, gr * .35, land);
        v.midden.ovaal(gx + gr * .4, gy + gr * .25, gr * .32, gr * .45, v.donker(land, .15f));
        v.midden.ovaal(gx - gr * .45, gy + gr * .55, gr * .25, gr * .2, land);
        v.midden.vlak(gx - 2, gy + gr + 2, 4, voet - gy - gr - 5, koper);
        v.midden.ovaal(gx, voet - 3, 11, 3.5, v.donker(koper, .15f));
        // school desk with an exercise book, abacus standing next to it
        int bx = links(v) - 80, blad = v.kl(0xffe0b070, .1f), poot = v.kl(0xff5b6480);
        v.midden.vlak(bx, voet - 26, 36, 5, blad);
        v.midden.vlak(bx, voet - 22, 36, 2, v.donker(blad, .3f));
        v.midden.vlak(bx + 3, voet - 20, 3, 20, poot);
        v.midden.vlak(bx + 30, voet - 20, 3, 20, poot);
        v.midden.vlak(bx + 3, voet - 10, 30, 2, poot);
        v.midden.veelhoek(krijt, bx + 8, voet - 26, bx + 11, voet - 31, bx + 22, voet - 30, bx + 22, voet - 26);
        v.midden.veelhoek(v.donker(krijt, .12f), bx + 22, voet - 26, bx + 22, voet - 30, bx + 32, voet - 31, bx + 35, voet - 26);
        int ax = links(v) - 122, ah = 38;
        v.midden.vlak(ax, voet - ah, 34, 4, rand);
        v.midden.vlak(ax, voet - 8, 34, 4, rand);
        v.midden.vlak(ax, voet - ah, 3, ah, rand);
        v.midden.vlak(ax + 31, voet - ah, 3, ah, v.donker(rand, .25f));
        int[] kraal = {f, a, geel, b};
        for (int i = 0; i < 4; i++) {
            int y = voet - ah + 7 + i * 6;
            v.midden.vlak(ax + 3, y + 2, 28, 1, v.kl(STAAL));
            int n = 2 + v.r.nextInt(3);
            for (int j = 0; j < 5; j++) {
                int x = ax + 3 + j * 5 + (j >= n ? 3 : 0);
                v.midden.vlak(x, y, 4, 5, kraal[i]);
                v.midden.vlak(x + 3, y + 1, 1, 4, v.donker(kraal[i], .3f));
            }
        }
        // in front: a cup of pencils, a ruler and an apple
        int cx = 30, cy = v.h - 3;
        int[] pot = {f, geel, a, b};
        for (int i = 0; i < 4; i++) {
            int x = cx - 9 + i * 5, t = cy - 28 - i * 7 % 9;
            v.voor.vlak(x, t, 4, cy - t - 10, pot[i]);
            v.voor.veelhoek(v.kl(0xfff3c78c, .05f), x, t, x + 2, t - 5, x + 4, t);
            v.voor.vlak(x + 1, t - 5, 2, 2, pot[i]);
        }
        v.voor.vlak(cx - 12, cy - 16, 26, 18, v.lichter(b, .15f));
        v.voor.vlak(cx + 8, cy - 16, 6, 18, v.donker(b, .15f));
        v.voor.vlak(cx - 12, cy - 16, 26, 3, v.lichter(b, .5f));
        int lx = 50, lb = Math.max(20, Math.min(70, links(v) - lx - 4));
        v.voor.vlak(lx, v.h - 9, lb, 9, geel);
        v.voor.vlak(lx, v.h - 9, lb, 1, v.lichter(geel, .5f));
        for (int x = lx + 4, i = 0; x < lx + lb - 2; x += 4, i++) v.voor.vlak(x, v.h - 8, 1, i % 4 == 0 ? 5 : 3, INKT);
        appel(v, Math.min(v.w - 25, rechts(v) + 24), v.h - 11);
    }
    private static void appel(Decor.Vel v, int x, int y) {
        int rood = v.kl(0xffe2453c, .05f);
        v.voor.rond(x - 4, y, 8, rood);
        v.voor.rond(x + 4, y, 8, v.donker(rood, .18f));
        v.voor.rond(x, y + 2, 8, rood);
        v.voor.vlak(x - 8, y - 4, 3, 3, v.lichter(rood, .55f));
        v.voor.vlak(x - 1, y - 13, 2, 6, v.kl(HOUT));
        v.voor.ovaal(x + 6, y - 11, 5, 2.5, v.kl(0xff57b85c));
    }

    // ---- modelbaan ----
    /** A model world on a table: paper mountain with a tunnel, train, station, crane, gears and a control panel. */
    private static void modelbaan(Decor.Vel v) {
        int mat = v.kl(0xff7cbf63, .14f), steen = v.kl(0xffb8aa9a, .2f), sneeuw = v.kl(WIT, .03f), a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0);
        int f = v.kl(v.k.fel, 0), muur = v.kl(0xfff1e6d2, .08f), hout = v.kl(HOUT, .1f), staal = v.kl(STAAL, .1f), geel = v.kl(0xffffc62e, .08f);
        int raam = v.nacht ? 0xffffe27a : 0xff4a5578;
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, mat);
        for (int i = 0; i < 90; i++) v.lucht.vlak(v.r.nextInt(v.w), v.grond + v.r.nextInt(v.h - v.grond), 2, 1, v.donker(mat, .2f));
        // gears on threads, to show that it all works
        int hoog = Math.round(v.h * .16f);
        tandwiel(v, v.w / 7, hoog, Math.max(8, v.h / 11), v.lichter(b, .2f));
        tandwiel(v, v.w / 7 + Math.max(8, v.h / 11) + 10, hoog + 13, Math.max(5, v.h / 18), v.lichter(a, .3f));
        tandwiel(v, Math.min(v.w - 24, rechts(v) + 18), Math.round(v.h * .13f), Math.max(7, v.h / 13), v.lichter(f, .2f));
        // paper mountain with a tunnel
        int l = links(v), voet = v.grond + 3, mx = Math.max(34, l - 112), mh = Math.round(v.h * .44f);
        v.ver.veelhoek(steen, mx - 62, voet, mx - 30, voet - mh * .62, mx - 17, voet - mh * .55, mx, voet - mh,
                mx + 20, voet - mh * .6, mx + 32, voet - mh * .66,
                mx + 54, voet);
        v.ver.veelhoek(v.donker(steen, .22f), mx, voet - mh, mx + 20, voet - mh * .6, mx + 32, voet - mh * .66, mx + 54, voet, mx + 16, voet);
        v.ver.veelhoek(sneeuw, mx - 10, voet - mh * .77, mx, voet - mh, mx + 11, voet - mh * .77, mx + 5, voet - mh * .72, mx, voet - mh * .79,
                mx - 5, voet - mh * .72);
        v.ver.veelhoek(v.donker(mat, .1f), mx - 62, voet, mx - 40, voet - mh * .28, mx - 18, voet - mh * .14, mx - 4, voet);
        // crane: the jib reaches over the box
        int kx = l - 16, ky = Math.round(v.h * .17f), eind = Math.min(v.w - 16, v.doos + 20);
        for (int y = ky; y < voet; y += 8) {
            v.ver.lijn(kx, y, kx + 7, y + 8, 1, geel);
            v.ver.lijn(kx + 7, y, kx, y + 8, 1, geel);
        }
        v.ver.vlak(kx - 1, ky, 2, voet - ky, geel);
        v.ver.vlak(kx + 7, ky, 2, voet - ky, geel);
        v.ver.vlak(kx - 22, ky, eind - kx + 22, 2, geel);
        v.ver.vlak(kx - 22, ky + 7, eind - kx + 22, 2, geel);
        for (int x = kx - 20; x < eind - 6; x += 8) v.ver.lijn(x, ky + 7, x + 6, ky + 1, 1, geel);
        v.ver.lijn(kx + 4, ky - 12, kx - 20, ky, 1, INKT);
        v.ver.lijn(kx + 4, ky - 12, eind - 8, ky, 1, INKT);
        v.ver.vlak(kx + 2, ky - 13, 4, 14, geel);
        v.ver.vlak(kx - 24, ky + 6, 12, 11, v.kl(0xff6c7690));
        v.ver.vlak(kx - 3, ky + 8, 14, 11, f);
        v.ver.vlak(kx, ky + 11, 8, 5, raam);
        int hx = Math.max(kx + 14, eind - 6);
        v.ver.vlak(hx, ky + 9, 1, 9, INKT);
        v.ver.vlak(hx - 5, ky + 17, 11, 8, b);
        v.ver.vlak(hx + 2, ky + 17, 4, 8, v.donker(b, .25f));
        // lighthouse on the right
        int vx = Math.min(v.w - 20, rechts(v) + 22), vt = voet - Math.round(v.h * .48f);
        v.ver.veelhoek(sneeuw, vx - 8, voet, vx - 5, vt, vx + 5, vt, vx + 8, voet);
        for (int y = vt + 5; y < voet - 6; y += 18) v.ver.veelhoek(f, vx - 6, y, vx + 6, y, vx + 7, y + 8, vx - 7, y + 8);
        v.ver.vlak(vx - 8, vt - 2, 16, 3, INKT);
        v.ver.vlak(vx - 4, vt - 10, 8, 8, v.nacht ? 0xffffe27a : 0xffbfe6ff);
        v.ver.veelhoek(f, vx - 7, vt - 10, vx, vt - 18, vx + 7, vt - 10);
        // station and houses behind the train
        int sx = l - 80, sy = voet - 33;
        v.ver.vlak(sx, sy, 44, 33, muur);
        v.ver.vlak(sx + 36, sy, 8, 33, v.donker(muur, .2f));
        v.ver.veelhoek(a, sx - 6, sy + 1, sx + 6, sy - 12, sx + 38, sy - 12, sx + 50, sy + 1);
        v.ver.vlak(sx - 6, sy, 56, 2, v.donker(a, .3f));
        v.ver.rond(sx + 22, sy - 4, 6, WIT);
        v.ver.vlak(sx + 22, sy - 8, 1, 5, INKT);
        v.ver.vlak(sx + 22, sy - 4, 4, 1, INKT);
        for (int i = 0; i < 3; i++) v.ver.vlak(sx + 5 + i * 12, sy + 6, 7, 8, raam);
        huisje(v, rechts(v) + 36, voet, 22, b, muur, raam);
        huisje(v, 12, voet, 18, f, muur, raam);
        // the track: out of the tunnel, along the back, then round a bend to the front
        double[] px = {mx - 6, mx + 8, l - 20, rechts(v) + 6, rechts(v) + 34, rechts(v) + 4, v.doos - v.doosB};
        double[] py = {v.grond + 3, v.grond + 8, v.grond + 8, v.grond + 9, v.h - 22, v.h - 10, v.h - 7};
        int rail = v.donker(staal, .35f);
        for (int i = 0; i + 1 < px.length; i++) {
            double dx = px[i + 1] - px[i], dy = py[i + 1] - py[i], lang = Math.max(1, Math.hypot(dx, dy)), nx = -dy / lang, ny = dx / lang;
            double br = 3 + (py[i] - v.grond) / 12;
            for (double s = 0; s < lang; s += 6) {
                double x = px[i] + dx * s / lang, y = py[i] + dy * s / lang;
                v.lucht.lijn(x + nx * br, y + ny * br * .7, x - nx * br, y - ny * br * .7, 2, hout);
            }
            for (int q = -1; q <= 1; q += 2)
                v.lucht.lijn(px[i] + q * nx * br * .6, py[i] + q * ny * br * .45, px[i + 1] + q * nx * br * .6,
                        py[i + 1] + q * ny * br * .45, 1, rail);
        }
        // tunnel mouth stands in front of the track
        int tx = mx - 6;
        v.midden.rond(tx, v.grond - 9, 15, v.kl(0xffc56a4c, .1f));
        v.midden.vlak(tx - 15, v.grond - 9, 30, 15, v.kl(0xffc56a4c, .1f));
        v.midden.rond(tx, v.grond - 8, 11, INKT);
        v.midden.vlak(tx - 11, v.grond - 8, 22, 14, INKT);
        // the train: two wagons and the engine
        int y = v.grond + 9, lx = l - 36;
        int[] wagon = {b, f};
        for (int i = 0; i < 2; i++) {
            int x = lx - 58 + i * 29;
            v.midden.vlak(x, y - 21, 25, 15, wagon[i]);
            v.midden.vlak(x, y - 23, 25, 3, v.donker(wagon[i], .35f));
            v.midden.vlak(x + 21, y - 20, 4, 14, v.donker(wagon[i], .2f));
            for (int j = 0; j < 2; j++) v.midden.vlak(x + 4 + j * 10, y - 18, 7, 6, v.nacht ? 0xffffe27a : 0xffdff3ff);
            v.midden.vlak(x + 25, y - 10, 4, 2, INKT);
            wiel(v, x + 6, y - 4, 4);
            wiel(v, x + 19, y - 4, 4);
        }
        v.midden.vlak(lx, y - 26, 15, 20, a);
        v.midden.vlak(lx - 2, y - 29, 19, 4, v.donker(a, .35f));
        v.midden.vlak(lx + 3, y - 22, 9, 8, v.nacht ? 0xffffe27a : 0xffdff3ff);
        v.midden.vlak(lx + 15, y - 18, 20, 12, a);
        v.midden.vlak(lx + 15, y - 18, 20, 2, v.lichter(a, .4f));
        v.midden.vlak(lx + 25, y - 18, 2, 12, geel);
        v.midden.vlak(lx + 35, y - 17, 3, 11, v.donker(a, .3f));
        v.midden.vlak(lx + 27, y - 27, 5, 9, INKT);
        v.midden.vlak(lx + 25, y - 29, 9, 3, INKT);
        v.midden.rond(lx + 19, y - 19, 3, geel);
        v.midden.veelhoek(f, lx + 36, y - 8, lx + 43, y - 1, lx + 36, y - 1);
        v.midden.vlak(lx, y - 8, 36, 3, INKT);
        wiel(v, lx + 8, y - 5, 6);
        wiel(v, lx + 22, y - 4, 4);
        wiel(v, lx + 32, y - 4, 4);
        int wolk = v.nacht ? 0xff66749c : 0xffffffff;
        v.midden.rond(lx + 31, y - 35, 4, wolk);
        v.midden.rond(lx + 26, y - 39, 5, wolk);
        v.midden.rond(lx + 20, y - 40, 3, wolk);
        // signal post
        int px0 = rechts(v) + 9;
        v.midden.vlak(px0, v.grond - 30, 3, 36, v.kl(0xff6c7690));
        v.midden.vlak(px0 - 3, v.grond - 42, 9, 15, INKT);
        v.midden.rond(px0 + 1.5, v.grond - 38, 2.5, 0xffff5a5a);
        v.midden.rond(px0 + 1.5, v.grond - 31, 2.5, 0xff6dff8a);
        for (int x : new int[] {l > 90 ? 20 : -20, rechts(v) + 66}) {
            v.midden.vlak(x - 1, voet - 6, 3, 9, hout);
            v.midden.veelhoek(v.kl(0xff3f9a55), x - 9, voet - 5, x, voet - 24, x + 10, voet - 5);
        }
        // control panel in front
        v.voor.vlak(0, v.h - 4, v.w, 4, hout);
        if (l > 75) {
            int paneel = v.kl(0xff55607e, .2f), pb = Math.max(36, Math.min(96, l - 26)), pt = v.h - 18;
            v.voor.veelhoek(v.lichter(paneel, .25f), 12, pt, 17, pt - 5, 12 + pb - 5, pt - 5, 12 + pb, pt);
            v.voor.vlak(12, pt, pb, 22, paneel);
            v.voor.vlak(12, pt, pb, 2, v.lichter(paneel, .5f));
            for (int i = 0; i < 2; i++) {
                int x = 19 + i * 12, kop = pt - 10 + i * 5;
                v.voor.vlak(x, pt + 4, 6, 10, INKT);
                v.voor.lijn(x + 3, pt + 10, x + 3, kop, 2, staal);
                v.voor.rond(x + 3, kop, 4, i == 0 ? f : b);
            }
            int mx0 = 54;
            if (pb > 50)
                v.voor.rond(mx0, pt + 9, 8, WIT);
            if (pb > 50) {
                v.voor.lijn(mx0, pt + 12, mx0 + 4, pt + 4, 1, 0xffe2453c);
                for (int i = -2; i <= 2; i++) v.voor.vlak(mx0 + i * 3, pt + 3 + Math.abs(i), 1, 2, INKT);
            }
            for (int x = 70, i = 0; x < 12 + pb - 6; x += 11, i++) {
                v.voor.rond(x, pt + 6, 3.5, i % 2 == 0 ? geel : f);
                v.voor.rond(x, pt + 13, 2.5, i % 2 == 0 ? 0xff6dff8a : INKT);
            }
        }
    }
    private static void tandwiel(Decor.Vel v, int cx, int cy, int r, int k) {
        v.hemel.vlak(cx, 0, 1, cy - r, DRAAD);
        for (int i = 0; i < 8; i++) {
            double h = i * Math.PI / 4;
            v.hemel.lijn(cx + Math.cos(h) * (r - 2), cy + Math.sin(h) * (r - 2), cx + Math.cos(h) * (r + 2), cy + Math.sin(h) * (r + 2), 4, k);
        }
        v.hemel.rond(cx, cy, r, k);
        v.hemel.rond(cx, cy, r * .55, v.donker(k, .2f));
        v.hemel.rond(cx, cy, r * .25, v.lichter(k, .6f));
    }
    private static void huisje(Decor.Vel v, int x, int voet, int b, int dak, int muur, int raam) {
        v.ver.vlak(x, voet - 17, b, 17, muur);
        v.ver.vlak(x + b - 4, voet - 17, 4, 17, v.donker(muur, .2f));
        v.ver.veelhoek(dak, x - 3, voet - 16, x + b / 2.0, voet - 29, x + b + 3, voet - 16);
        v.ver.vlak(x + 3, voet - 13, 5, 5, raam);
        v.ver.vlak(x + b - 11, voet - 10, 5, 10, v.kl(HOUT));
    }
    private static void wiel(Decor.Vel v, int x, int y, int r) {
        v.midden.rond(x, y, r, INKT);
        v.midden.rond(x, y, r * .4, v.kl(STAAL));
    }

    // ---- museum ----
    /** A gallery: columns, paintings, plinths with treasures, spotlights, a red runner and a velvet rope. */
    private static void museum(Decor.Vel v) {
        int marmer = v.kl(0xffe9e4da, .2f), schaduw = v.donker(marmer, .22f), goud = v.kl(GOUD, .05f), rood = v.kl(0xffc0303f, .06f),
                vloer = v.kl(0xffd8d0c4, .25f);
        int l = links(v), r = rechts(v), rail = Math.round(v.h * .06f) + 2;
        // light beams from the rail onto the exhibits
        int[][] spot = {{l - 88, v.grond}, {l - 34, v.grond}, {v.doos, v.grond}, {r + 24, v.grond}};
        int licht = v.nacht ? 0xfffff0b0 : 0xffffe9a0;
        for (int[] s : spot) {
            int x = s[0] + (s[0] < v.doos ? 10 : s[0] > v.doos ? -8 : 0);
            v.lucht.veelhoek(Scene.mix(v.lucht.v[0], licht, v.nacht ? .17f : .5f), x - 3, rail + 8, x + 3, rail + 8,
                    s[0] + 19, s[1], s[0] - 19, s[1]);
            v.hemel.vlak(x - 5, rail + 1, 10, 9, INKT);
            v.hemel.vlak(x - 4, rail + 9, 8, 3, licht);
        }
        v.hemel.vlak(0, rail - 2, v.w, 4, v.kl(0xff6c7690));
        // floor tiles and the runner
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, vloer);
        for (int rij = 0, y = v.grond, ho = 4; y < v.h; y += ho, ho += 3, rij++)
            for (int i = -14; i <= 14; i++)
                if (((i + rij) & 1) == 0)
                    v.lucht.veelhoek(v.donker(vloer, .14f), v.doos + i * (13 + rij * 6), y, v.doos + (i + 1) * (13 + rij * 6), y,
                            v.doos + (i + 1) * (19 + rij * 6), y + ho, v.doos + i * (19 + rij * 6), y + ho);
        double half = v.doosB * .42;
        v.lucht.veelhoek(goud, v.doos - half - 3, v.grond, v.doos + half + 3, v.grond, v.doos + half * 1.7 + 4, v.h, v.doos - half * 1.7 - 4, v.h);
        v.lucht.veelhoek(rood, v.doos - half, v.grond, v.doos + half, v.grond, v.doos + half * 1.7, v.h, v.doos - half * 1.7, v.h);
        // wainscot, paintings and columns
        v.ver.vlak(0, v.grond - 13, v.w, 16, schaduw);
        v.ver.vlak(0, v.grond - 15, v.w, 3, marmer);
        int top = Math.round(v.h * .17f);
        schilderij(v, l - 62, Math.round(v.h * .34f), 36, Math.round(v.h * .25f), 0);
        schilderij(v, v.doos - 24, top, 48, Math.round(v.h * .25f), 1);
        schilderij(v, l - 112, Math.round(v.h * .26f), 30, Math.round(v.h * .22f), 2);
        if (v.w - r > 90) {
            schilderij(v, r + 40, Math.round(v.h * .30f), 36, Math.round(v.h * .25f), 2);
            zuil(v, r + 92, Math.round(v.h * .17f), v.grond + 3, marmer);
        }
        for (int x : new int[] {Math.min(l - 136, 14), l - 19, r + 7}) zuil(v, x, Math.round(v.h * .17f), v.grond + 3, marmer);
        // exhibits on plinths
        int voet = v.grond + 6;
        // fossil under a glass dome
        int fx = Math.max(28, l - 34), fy = sokkel(v, fx, voet, 26, 22, marmer), glas = v.nacht ? 0xff6f8fc0 : 0xffd4eefc;
        v.midden.ovaal(fx, fy - 17, 14, 15, glas);
        v.midden.vlak(fx - 14, fy - 17, 28, 15, glas);
        v.midden.vlak(fx - 2, fy - 35, 4, 4, goud);
        v.midden.ovaal(fx, fy - 12, 10, 9.5, v.kl(0xffc7a271, .03f));
        int groef = v.kl(0xff7a5534, .03f);
        for (double h = 0, straal = 1.2; straal < 9; h += .2, straal += .2)
            v.midden.zet((int) Math.round(fx + Math.cos(h) * straal), (int) Math.round(fy - 12 + Math.sin(h) * straal), groef);
        for (int i = 0; i < 9; i++) {
            double h = i * .7;
            v.midden.lijn(fx + Math.cos(h) * 6, fy - 12 + Math.sin(h) * 6, fx + Math.cos(h) * 9, fy - 12 + Math.sin(h) * 9, 1, groef);
        }
        v.midden.vlak(fx - 10, fy - 26, 2, 14, WIT);
        v.midden.vlak(fx - 15, fy - 3, 30, 3, v.kl(HOUT));
        // vase
        int ux = l - 88, uy = sokkel(v, ux, voet, 26, 30, marmer), a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0);
        v.midden.ovaal(ux, uy - 11, 11, 11, a);
        v.midden.vlak(ux - 4, uy - 27, 8, 9, a);
        v.midden.vlak(ux - 7, uy - 30, 14, 4, v.donker(a, .25f));
        v.midden.vlak(ux - 6, uy - 2, 12, 2, v.donker(a, .25f));
        v.midden.vlak(ux - 10, uy - 14, 21, 3, v.lichter(b, .35f));
        for (int x = ux - 8; x < ux + 8; x += 5) v.midden.vlak(x, uy - 9, 2, 2, v.lichter(a, .6f));
        v.midden.vlak(ux - 7, uy - 19, 2, 4, v.lichter(a, .6f));
        // golden cup
        int bx = Math.min(v.w - 24, r + 24), by = sokkel(v, bx, voet, 24, 26, marmer);
        beker(v.midden, v, bx, by, goud);
        // crystal
        int kx = l - 128, ky = sokkel(v, kx, voet, 24, 18, marmer), kr = v.lichter(v.kl(v.k.fel, 0), .25f);
        v.midden.veelhoek(kr, kx - 8, ky, kx - 11, ky - 14, kx - 5, ky - 22, kx, ky);
        v.midden.veelhoek(v.donker(kr, .2f), kx + 2, ky, kx + 8, ky - 17, kx + 11, ky - 8, kx + 8, ky);
        v.midden.veelhoek(v.lichter(kr, .4f), kx - 5, ky, kx - 2, ky - 26, kx + 2, ky - 31, kx + 2, ky);
        v.midden.veelhoek(kr, kx + 2, ky, kx + 2, ky - 31, kx + 6, ky - 23, kx + 5, ky);
        // velvet rope in front, with room for the box
        int gat = v.doosB / 2 + 8;
        paaltjes(v, 16, v.doos - gat, goud, rood);
        paaltjes(v, v.doos + gat, v.w - 14, goud, rood);
    }
    private static void schilderij(Decor.Vel v, int x, int y, int b, int ho, int soort) {
        int lijst = v.kl(GOUD, .1f), lucht = v.kl(soort == 1 ? 0xffffd9a0 : 0xffbfe0f6, .2f),
                ver = v.lichter(v.kl(v.k.tweede, 0), .2f), a = v.kl(v.k.basis, 0);
        v.ver.vlak(x - 4, y - 4, b + 8, ho + 8, lijst);
        v.ver.vlak(x - 4, y + ho + 2, b + 8, 2, v.donker(lijst, .3f));
        v.ver.vlak(x + b + 2, y - 4, 2, ho + 8, v.donker(lijst, .3f));
        v.ver.vlak(x - 1, y - 1, b + 2, ho + 2, v.donker(lijst, .45f));
        v.ver.vlak(x, y, b, ho, lucht);
        v.ver.rond(x + (soort == 2 ? b * .28 : b * .72), y + ho * .32, ho * .15, v.kl(0xfffff0a8, .05f));
        v.ver.veelhoek(ver, x, y + ho * .72, x + b * .33, y + ho * .34, x + b * .62, y + ho * .7,
                x + b * .8, y + ho * .54, x + b, y + ho * .72, x + b, y + ho,
                x, y + ho);
        v.ver.veelhoek(soort == 2 ? v.kl(0xff62b663) : a, x, y + ho * .7, x + b * .4, y + ho * .66, x + b, y + ho * .86, x + b, y + ho, x, y + ho);
    }
    private static void zuil(Decor.Vel v, int x, int top, int voet, int k) {
        int d = v.donker(k, .2f);
        v.ver.vlak(x, top, 13, voet - top, k);
        v.ver.vlak(x + 9, top, 4, voet - top, d);
        v.ver.vlak(x + 3, top + 6, 1, voet - top - 14, d);
        v.ver.vlak(x + 6, top + 6, 1, voet - top - 14, d);
        v.ver.vlak(x - 3, top - 2, 19, 5, k);
        v.ver.vlak(x - 1, top + 3, 15, 3, d);
        v.ver.vlak(x - 2, voet - 9, 17, 4, k);
        v.ver.vlak(x - 4, voet - 5, 21, 5, d);
    }
    private static int sokkel(Decor.Vel v, int cx, int voet, int b, int ho, int k) {
        int d = v.donker(k, .22f), x = cx - b / 2;
        v.midden.vlak(x + 2, voet - ho, b - 4, ho, k);
        v.midden.vlak(x + b - 7, voet - ho, 5, ho, d);
        v.midden.vlak(x, voet - ho - 3, b, 4, v.lichter(k, .4f));
        v.midden.vlak(x, voet - ho + 1, b, 2, d);
        v.midden.vlak(x, voet - 4, b, 4, d);
        v.midden.vlak(cx - 4, voet - ho / 2 - 2, 8, 4, v.kl(GOUD, .05f));
        return voet - ho - 3;
    }
    private static void beker(Stip s, Decor.Vel v, int x, int voet, int goud) {
        int d = v.donker(goud, .25f);
        s.rond(x - 9, voet - 20, 5, goud);
        s.rond(x + 9, voet - 20, 5, goud);
        s.rond(x - 9, voet - 20, 2, 0);
        s.rond(x + 9, voet - 20, 2, 0);
        s.vlak(x - 9, voet - 27, 18, 9, goud);
        s.ovaal(x, voet - 18, 9, 7, goud);
        s.vlak(x + 4, voet - 27, 5, 11, d);
        s.vlak(x - 10, voet - 29, 20, 3, v.lichter(goud, .35f));
        s.vlak(x - 2, voet - 12, 4, 8, d);
        s.vlak(x - 7, voet - 5, 14, 5, goud);
        s.vlak(x + 3, voet - 5, 4, 5, d);
        s.vlak(x - 6, voet - 25, 2, 7, v.lichter(goud, .6f));
    }
    private static void paaltjes(Decor.Vel v, int van, int tot, int goud, int rood) {
        if (tot - van < 16)
            return;
        int n = Math.max(1, Math.round((tot - van) / 42f)), top = v.h - 21;
        for (int i = 0; i < n; i++) {
            double x0 = van + (tot - van) * i / (double) n, x1 = van + (tot - van) * (i + 1) / (double) n;
            for (int x = (int) x0; x <= (int) x1; x++) {
                double q = (x - x0) / (x1 - x0);
                int y = top + 2 + (int) Math.round(Math.sin(q * Math.PI) * 7);
                v.voor.vlak(x, y, 1, 4, rood);
                v.voor.vlak(x, y + 3, 1, 1, v.donker(rood, .3f));
            }
        }
        for (int i = 0; i <= n; i++) {
            int x = van + (tot - van) * i / n;
            v.voor.vlak(x - 2, top, 4, v.h - top, goud);
            v.voor.vlak(x + 1, top, 1, v.h - top, v.donker(goud, .3f));
            v.voor.rond(x, top - 2, 4, goud);
            v.voor.vlak(x - 2, top - 4, 2, 2, v.lichter(goud, .6f));
            v.voor.ovaal(x, v.h - 2, 6, 3, goud);
        }
    }

    // ---- werkbank ----
    /** A tinkerer's workshop: tool board, jars, soldering iron, circuit board, an open kit and a jointed lamp. */
    private static void werkbank(Decor.Vel v) {
        int mat = v.kl(0xff3f8c74, .22f), bord = v.kl(0xffd9b985, .12f), hout = v.kl(0xffb9783f, .1f),
                staal = v.kl(STAAL, .1f), ijzer = v.kl(0xff6c7690, .1f);
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), groen = v.kl(0xff2f9a5c, .05f), goud = v.kl(GOUD, .05f);
        // cutting mat as the floor
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, mat);
        int ruit = v.lichter(mat, .25f);
        for (int i = -30; i <= 30; i++) v.lucht.lijn(v.doos + i * 9, v.grond, v.doos + i * 17, v.h, 1, ruit);
        for (int y = v.grond + 5, q = 5; y < v.h; q += 2, y += q) v.lucht.vlak(0, y, v.w, 1, ruit);
        // pegboard with tools
        int l = links(v), pl = Math.max(14, l - 122), pr = Math.min(v.w - 14, l + 12), top = Math.round(v.h * .17f), onder = v.grond - 22;
        v.ver.vlak(pl, top, pr - pl, onder - top, bord);
        v.ver.vlak(pl, top, pr - pl, 3, v.donker(bord, .3f));
        v.ver.vlak(pl, onder - 3, pr - pl, 3, v.donker(bord, .3f));
        for (int y = top + 7; y < onder - 5; y += 7)
            for (int x = pl + 5; x < pr - 3; x += 7) v.ver.vlak(x, y, 2, 2, v.donker(bord, .22f));
        int gx = l - 16, gy = top + 8;
        // hammer
        v.ver.vlak(gx, gy + 5, 4, 30, hout);
        v.ver.vlak(gx - 6, gy, 16, 8, ijzer);
        v.ver.vlak(gx - 8, gy + 1, 3, 6, staal);
        v.ver.vlak(gx, gy + 24, 4, 11, f);
        // saw
        int zx = l - 62;
        v.ver.veelhoek(staal, zx, gy + 1, zx + 14, gy + 1, zx + 34, gy + 28, zx + 28, gy + 31);
        for (int i = 0; i < 8; i++)
            v.ver.veelhoek(staal, zx + i * 3.5, gy + 2 + i * 3.8, zx + i * 3.5 - 2, gy + 8 + i * 3.8, zx + i * 3.5 + 5, gy + 7 + i * 3.8);
        v.ver.vlak(zx - 6, gy - 3, 20, 11, a);
        v.ver.vlak(zx - 2, gy, 10, 4, v.donker(bord, .2f));
        // screwdrivers and pliers
        for (int i = 0; i < 3; i++) {
            int x = l - 98 + i * 9, k = i == 0 ? b : i == 1 ? f : a;
            v.ver.vlak(x, gy - 1, 6, 14, k);
            v.ver.vlak(x + 4, gy - 1, 2, 14, v.donker(k, .25f));
            v.ver.vlak(x + 2, gy + 13, 2, 12 + i * 3, ijzer);
        }
        int tx = l - 114;
        v.ver.lijn(tx + 1, gy + 2, tx + 7, gy + 14, 3, ijzer);
        v.ver.lijn(tx + 11, gy + 2, tx + 5, gy + 14, 3, ijzer);
        v.ver.lijn(tx + 5, gy + 16, tx, gy + 30, 4, f);
        v.ver.lijn(tx + 7, gy + 16, tx + 12, gy + 30, 4, f);
        v.ver.rond(tx + 6, gy + 15, 3, INKT);
        // rolls of tape
        int ry = onder - 13;
        for (int i = 0; i < 2; i++) {
            int x = l - 96 + i * 20;
            v.ver.rond(x, ry, 8, i == 0 ? goud : b);
            v.ver.rond(x, ry, 3.5, v.donker(bord, .25f));
        }
        // shelf with jars, above the box
        int sx = Math.min(v.doos + 2, v.w - 66), sy = Math.round(v.h * .27f);
        int[] inhoud = {f, goud, a, b};
        for (int i = 0; i < 4; i++) {
            int x = sx + i * 13, ho = 11 + i * 5 % 7;
            v.ver.vlak(x, sy - ho, 10, ho, v.nacht ? 0xff5f7aa8 : 0xffd8eefa);
            v.ver.vlak(x + 1, sy - ho / 2 - 1, 8, ho / 2 + 1, inhoud[i]);
            v.ver.vlak(x + 1, sy - ho - 3, 8, 3, ijzer);
        }
        v.ver.vlak(sx - 4, sy, 60, 4, hout);
        v.ver.vlak(sx - 4, sy + 3, 60, 1, v.donker(hout, .3f));
        v.ver.vlak(sx + 2, sy + 4, 3, 6, ijzer);
        v.ver.vlak(sx + 46, sy + 4, 3, 6, ijzer);
        // the bench
        int voet = v.grond + 6, blad = voet - 24, bl = Math.max(8, l - 126), br = l + 2;
        v.midden.vlak(bl, blad, br - bl, 6, hout);
        v.midden.vlak(bl, blad, br - bl, 2, v.lichter(hout, .35f));
        v.midden.vlak(bl + 2, blad + 6, br - bl - 4, 4, v.donker(hout, .3f));
        for (int x : new int[] {bl + 5, br - 11}) v.midden.vlak(x, blad + 6, 6, voet - blad - 6, v.donker(hout, .15f));
        // circuit board leaning upright
        int cx = l - 70, cy = blad - 29;
        v.midden.vlak(cx, cy, 34, 29, groen);
        int baan = v.lichter(groen, .45f);
        v.midden.lijn(cx + 4, cy + 5, cx + 4, cy + 23, 1, baan);
        v.midden.lijn(cx + 4, cy + 23, cx + 14, cy + 23, 1, baan);
        v.midden.lijn(cx + 9, cy + 4, cx + 26, cy + 4, 1, baan);
        v.midden.lijn(cx + 26, cy + 4, cx + 30, cy + 8, 1, baan);
        v.midden.lijn(cx + 30, cy + 8, cx + 30, cy + 20, 1, baan);
        v.midden.vlak(cx + 10, cy + 8, 13, 11, INKT);
        for (int i = 0; i < 3; i++) {
            v.midden.vlak(cx + 8, cy + 10 + i * 3, 2, 1, staal);
            v.midden.vlak(cx + 23, cy + 10 + i * 3, 2, 1, staal);
        }
        v.midden.vlak(cx + 19, cy + 22, 10, 5, INKT);
        for (int i = 0; i < 4; i++) v.midden.rond(cx + 6 + i * 3.4, cy + 27, 1, goud);
        v.midden.rond(cx + 28, cy + 14, 2, f);
        // soldering iron in its stand, with a curl of smoke
        int ix = l - 112;
        v.midden.vlak(ix, blad - 5, 20, 5, ijzer);
        v.midden.lijn(ix + 6, blad - 5, ix + 10, blad - 12, 2, staal);
        v.midden.lijn(ix + 3, blad - 11, ix + 17, blad - 18, 5, a);
        v.midden.lijn(ix + 17, blad - 18, ix + 25, blad - 22, 2, staal);
        v.midden.vlak(ix + 25, blad - 24, 3, 3, 0xffffa03c);
        int rook = v.nacht ? 0xff7b88ae : 0xfffdfeff;
        for (int i = 0; i < 22; i++) v.midden.vlak(ix + 26 + (int) Math.round(Math.sin(i * .42) * 3), blad - 27 - i, 2, 1, rook);
        // the opened kit with loose wires
        int kx = l - 30;
        v.midden.veelhoek(v.donker(b, .1f), kx - 2, blad - 15, kx + 3, blad - 30, kx + 26, blad - 30, kx + 24, blad - 15);
        v.midden.vlak(kx - 2, blad - 15, 27, 15, b);
        v.midden.vlak(kx + 1, blad - 15, 21, 6, INKT);
        v.midden.vlak(kx + 3, blad - 13, 8, 4, groen);
        v.midden.rond(kx + 5, blad - 4, 2, f);
        v.midden.rond(kx + 12, blad - 4, 2, goud);
        v.midden.vlak(kx + 17, blad - 6, 5, 3, v.lichter(b, .5f));
        draad(v.midden, kx + 8, blad - 13, kx - 2, blad - 27, 0xffe2453c);
        draad(v.midden, kx + 13, blad - 13, kx + 12, blad - 25, goud);
        draad(v.midden, kx + 18, blad - 12, kx + 29, blad - 21, 0xff5cb4ff);
        // jointed lamp that reaches over the box
        int voetx = Math.min(v.w - 22, rechts(v) + 24), kap = Math.round(v.h * .21f), hx = v.doos - 22, knik = Math.round(v.h * .05f);
        int lamp = f, ex = voetx + 3, ey = Math.round(v.h * .24f);
        v.midden.ovaal(voetx, voet - 4, 13, 5, v.donker(lamp, .2f));
        v.midden.lijn(voetx, voet - 6, ex, ey, 4, lamp);
        v.midden.lijn(ex, ey, hx + 12, knik, 4, lamp);
        v.midden.rond(ex, ey, 4, ijzer);
        v.midden.rond(hx + 12, knik, 4, ijzer);
        v.midden.veelhoek(lamp, hx + 8, knik - 3, hx + 17, knik + 3, hx + 11, kap, hx - 15, kap - 7);
        v.midden.veelhoek(v.donker(lamp, .25f), hx + 17, knik + 3, hx + 11, kap, hx + 3, kap - 2);
        v.midden.lijn(hx - 11, kap - 5, hx + 8, kap, 3, v.nacht ? 0xffffe27a : 0xfffff6c4);
        v.lucht.veelhoek(Scene.mix(v.lucht.v[0], 0xffffe27a, v.nacht ? .22f : .5f), hx - 12, kap - 5, hx + 9, kap + 1,
                hx + 22, v.grond, hx - 46, v.grond);
        // in front: wire spools, screws and a multimeter
        int[] spoel = {a, f};
        for (int i = 0; i < 2; i++) {
            int x = 14 + i * 22, ho = 22 - i * 5;
            v.voor.vlak(x + 2, v.h - ho, 14, ho - 3, spoel[i]);
            for (int y = v.h - ho + 3; y < v.h - 4; y += 3) v.voor.vlak(x + 2, y, 14, 1, v.donker(spoel[i], .25f));
            v.voor.vlak(x, v.h - ho - 3, 18, 4, hout);
            v.voor.vlak(x, v.h - 4, 18, 4, hout);
        }
        for (int i = 0; i < 4; i++) {
            int x = 62 + i * 11;
            if (x > links(v) - 6)
                break;
            v.voor.lijn(x, v.h - 3, x + 7, v.h - 6 - i % 2 * 3, 2, staal);
            v.voor.rond(x, v.h - 4, 3, staal);
            v.voor.vlak(x - 2, v.h - 4, 4, 1, ijzer);
        }
        int mx = Math.min(v.w - 40, rechts(v) + 8), my = v.h - 27;
        v.voor.vlak(mx, my, 24, 27, goud);
        v.voor.vlak(mx + 19, my, 5, 27, v.donker(goud, .25f));
        v.voor.vlak(mx + 3, my + 3, 17, 9, v.nacht ? 0xff8dffc0 : 0xffc9ecd2);
        for (int i = 0; i < 3; i++) v.voor.vlak(mx + 5 + i * 5, my + 5, 3, 5, INKT);
        v.voor.rond(mx + 12, my + 19, 5, INKT);
        v.voor.vlak(mx + 11, my + 15, 2, 4, WIT);
        draad(v.voor, mx + 3, my + 24, mx - 16, v.h - 4, 0xffe2453c);
    }
    private static void draad(Stip s, double x0, double y0, double x1, double y1, int k) {
        double mx = (x0 + x1) / 2, my = Math.min(y0, y1) - 6, px = x0, py = y0;
        for (int i = 1; i <= 10; i++) {
            double q = i / 10.0, p = 1 - q, x = p * p * x0 + 2 * p * q * mx + q * q * x1, y = p * p * y0 + 2 * p * q * my + q * q * y1;
            s.lijn(px, py, x, y, 2, k);
            px = x;
            py = y;
        }
    }

    // ---- toekomst ----
    /** A city of tomorrow: ringed towers, domes with plants, a floating train, flyers, a robot and a landing pad. */
    private static void toekomst(Decor.Vel v) {
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), wit = v.kl(0xffeef2fa, .12f), grijs = v.kl(0xff8f9bb8, .2f);
        int gloed = v.nacht ? 0xff7ff6ff : 0xff5fd8ee, vloer = v.kl(0xff9aa8d0, .4f);
        int l = links(v), r = rechts(v);
        // glossy tiles with lines of light
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, vloer);
        for (int i = -24; i <= 24; i++) v.lucht.lijn(v.doos + i * 14, v.grond, v.doos + i * 30, v.h, 1, i % 3 == 0 ? gloed : v.lichter(vloer, .25f));
        for (int y = v.grond + 4, q = 4; y < v.h; q += 3, y += q) v.lucht.vlak(0, y, v.w, 1, v.lichter(vloer, .25f));
        for (int x = 9; x < v.w; x += 37) v.lucht.veelhoek(v.lichter(vloer, .2f), x, v.grond + 2, x + 6, v.grond + 2, x - 8, v.h, x - 20, v.h);
        // planet and moon
        int px = Math.max(30, l - 76), py = Math.round(v.h * .22f), pr = v.h / 8;
        v.hemel.vlak(px, 0, 1, py - pr, DRAAD);
        v.hemel.rond(px, py, pr, v.lichter(b, .25f));
        for (int y = py - pr; y <= py + pr; y++)
            for (int x = px - pr; x <= px + pr; x++)
                if (v.hemel.lees(x, y) != 0 && y > py - pr && ((y - py + pr) / 4 % 3 == 1 || Math.hypot(x - px + pr * .35, y - py + pr * .35) > pr))
                    v.hemel.zet(x, y, v.donker(v.lichter(b, .25f), .16f));
        v.hemel.ovaal(px, py + 2, pr * 1.7, 2.5, v.lichter(f, .35f));
        int mx = Math.min(v.w - 22, r + 22), my = Math.round(v.h * .13f);
        v.hemel.vlak(mx, 0, 1, my, DRAAD);
        v.hemel.rond(mx, my, v.h / 18.0, 0xffefe9d6);
        v.hemel.rond(mx - 2, my - 2, 2, 0xffcbc5b2);
        // towers
        int voet = v.grond + 3;
        int ver1 = Scene.mix(a, v.lucht.v[0], .55f), ver2 = Scene.mix(b, v.lucht.v[0], .55f);
        for (int x = 14, i = 0; x < v.w; x += 31, i++) toren(v, x + v.r.nextInt(8), voet, 12,
                Math.round(v.h * .22f) + v.r.nextInt(v.h / 7), i % 2 == 0 ? ver1 : ver2, v.lucht.v[0]);
        toren(v, l - 104, voet, 20, Math.round(v.h * .46f), v.lichter(a, .25f), gloed);
        toren(v, l - 24, voet, 24, Math.round(v.h * .60f), wit, gloed);
        toren(v, v.doos + 8, voet, 18, Math.round(v.h * .70f), v.lichter(b, .2f), gloed);
        toren(v, r + 28, voet, 18, Math.round(v.h * .48f), v.lichter(a, .25f), gloed);
        // floating train on its rail behind the box
        int baan = Math.round(v.h * .53f);
        for (int x = v.w / 9; x < v.w; x += 56) v.ver.veelhoek(grijs, x - 2, baan, x + 3, baan, x + 6, voet, x - 5, voet);
        v.ver.vlak(0, baan, v.w, 4, grijs);
        v.ver.vlak(0, baan + 3, v.w, 1, v.donker(grijs, .3f));
        int tx = Math.max(16, l - 80);
        for (int i = 0; i < 3; i++) {
            int x = tx + i * 27, y = baan - 15;
            v.ver.vlak(x, y, 25, 11, f);
            v.ver.vlak(x + 2, y - 2, 21, 2, f);
            if (i == 2)
                v.ver.veelhoek(f, x + 25, y - 2, x + 36, y + 7, x + 34, y + 11, x + 25, y + 11);
            v.ver.vlak(x, y + 8, 25, 3, v.donker(f, .25f));
            for (int j = 0; j < 3; j++) v.ver.vlak(x + 3 + j * 7, y + 1, 5, 4, v.nacht ? 0xffffe27a : 0xffe4f7ff);
            v.ver.vlak(x + 4, baan - 3, 17, 2, gloed);
        }
        // flying cars on threads
        wagen(v, Math.max(12, l - 48), Math.round(v.h * .30f), b, 1);
        wagen(v, Math.min(v.w - 46, v.doos - 10), Math.round(v.h * .10f), f, -1);
        wagen(v, Math.max(8, l - 132), Math.round(v.h * .42f), a, 1);
        // domes with plants
        int grond = v.grond + 6;
        koepel(v, l - 90, grond, 22, grijs);
        koepel(v, r + 34, grond, 18, grijs);
        // a robot of our own: screen face, coat of the cover, one hover foot
        int rx = Math.max(27, l - 34), huid = wit, rand = v.donker(huid, .25f);
        v.midden.ovaal(rx, grond - 2, 11, 3, gloed);
        v.midden.veelhoek(v.donker(a, .15f), rx - 9, grond - 12, rx + 9, grond - 12, rx + 5, grond - 5, rx - 5, grond - 5);
        v.midden.veelhoek(a, rx - 9, grond - 30, rx + 9, grond - 30, rx + 12, grond - 12, rx - 12, grond - 12);
        v.midden.veelhoek(v.donker(a, .22f), rx + 4, grond - 30, rx + 9, grond - 30, rx + 12, grond - 12, rx + 6, grond - 12);
        v.midden.rond(rx - 1, grond - 21, 4, huid);
        v.midden.rond(rx - 1, grond - 21, 2, gloed);
        v.midden.lijn(rx - 10, grond - 27, rx - 17, grond - 18, 3, rand);
        v.midden.rond(rx - 17, grond - 17, 3, huid);
        v.midden.lijn(rx + 10, grond - 27, rx + 16, grond - 35, 3, rand);
        v.midden.rond(rx + 16, grond - 37, 3, huid);
        v.midden.vlak(rx - 3, grond - 33, 6, 3, rand);
        v.midden.vlak(rx - 11, grond - 50, 22, 17, huid);
        v.midden.vlak(rx - 13, grond - 47, 26, 11, huid);
        v.midden.vlak(rx - 9, grond - 47, 18, 11, INKT);
        for (int q = -1; q <= 1; q += 2) v.midden.vlak(rx + q * 4 - 1, grond - 45, 3, 4, gloed);
        v.midden.vlak(rx - 2, grond - 39, 4, 1, gloed);
        v.midden.vlak(rx - 1, grond - 56, 2, 6, rand);
        v.midden.rond(rx, grond - 57, 3, f);
        // landing pad in front
        int cx = Math.max(46, Math.min(l - 42, v.w / 4 + 10)), cy = v.h - 9;
        v.voor.ovaal(cx, cy + 3, 38, 9, v.donker(grijs, .3f));
        v.voor.ovaal(cx, cy, 38, 9, grijs);
        v.voor.ovaal(cx, cy, 27, 6, v.lichter(grijs, .25f));
        v.voor.ovaal(cx, cy, 15, 3.5, a);
        for (int i = 0; i < 8; i++) {
            double h = i * Math.PI / 4 + .2;
            v.voor.rond(cx + Math.cos(h) * 33, cy + Math.sin(h) * 7.5, 2, i % 2 == 0 ? 0xffffd95a : gloed);
        }
        for (int x : new int[] {Math.min(v.w - 16, r + 16), Math.min(v.w - 16, r + 42)}) {
            v.voor.vlak(x, v.h - 14, 3, 14, grijs);
            v.voor.rond(x + 1.5, v.h - 16, 4, gloed);
        }
    }
    private static void toren(Decor.Vel v, int cx, int voet, int b, int ho, int k, int band) {
        int top = voet - ho;
        double h = b / 2.0, s = b * .34;
        v.ver.veelhoek(k, cx - h, voet, cx - s, top, cx + s, top, cx + h, voet);
        v.ver.veelhoek(v.donker(k, .18f), cx + s * .35, top, cx + s, top, cx + h, voet, cx + h * .35, voet);
        v.ver.ovaal(cx, top, s, s * .9, k);
        for (int y = top + 6; y < voet - 4; y += 9) v.ver.vlak((int) (cx - s), y, (int) (s * 2), 2, band);
        if (b > 14) {
            v.ver.ovaal(cx, top + ho * .22, h + 5, 3, v.donker(k, .28f));
            v.ver.ovaal(cx, top + ho * .22 - 2, h + 5, 2.5, v.lichter(k, .3f));
            v.ver.vlak(cx, (int) (top - s - 9), 1, 10, v.donker(k, .4f));
            v.ver.rond(cx + .5, top - s - 9, 2, 0xffff6a7a);
        }
    }
    private static void wagen(Decor.Vel v, int x, int y, int k, int kant) {
        int m = x + 17;
        v.hemel.vlak(m, 0, 1, y, DRAAD);
        v.hemel.ovaal(m, y + 2, 9, 6, v.nacht ? 0xff8fb8e8 : 0xffd4f1ff);
        v.hemel.ovaal(m, y + 7, 17, 5, k);
        v.hemel.ovaal(m, y + 9, 13, 2.5, v.donker(k, .25f));
        v.hemel.veelhoek(v.donker(k, .15f), m - kant * 12, y + 6, m - kant * 20, y - 1, m - kant * 16, y + 9);
        v.hemel.vlak(m + kant * 11 - 1, y + 5, 3, 3, 0xffffe27a);
        v.hemel.vlak(m - 8, y + 12, 5, 2, 0xff7fe8ff);
        v.hemel.vlak(m + 4, y + 12, 5, 2, 0xff7fe8ff);
    }
    private static void koepel(Decor.Vel v, int cx, int voet, int r, int voetstuk) {
        int glas = v.nacht ? 0xff4a6494 : 0xffd2f0f8, blad = v.kl(0xff2fa85a), blad2 = v.donker(blad, .25f), boven = voet - 6;
        for (int y = -r; y <= 0; y++) {
            int half = (int) Math.round(Math.sqrt(r * r - y * y));
            v.midden.vlak(cx - half, boven + y, half * 2, 1, glas);
        }
        v.midden.vlak(cx - 1, boven - r / 2, 3, r / 2, v.kl(HOUT));
        v.midden.rond(cx, boven - r * .55, r * .34, blad);
        v.midden.rond(cx - r * .42, boven - r * .22, r * .26, blad2);
        v.midden.rond(cx + r * .45, boven - r * .2, r * .28, blad);
        v.midden.vlak(cx - r / 6, (int) (boven - r * .7), 3, 3, v.lichter(blad, .4f));
        v.midden.lijn(cx - r * .72, boven - r * .35, cx - r * .4, boven - r * .75, 2, WIT);
        v.midden.vlak(cx - 1, boven - r - 2, 3, 3, voetstuk);
        v.midden.vlak(cx - r - 2, boven, r * 2 + 4, 6, voetstuk);
        v.midden.vlak(cx - r - 2, boven + 4, r * 2 + 4, 2, v.donker(voetstuk, .3f));
    }
}
