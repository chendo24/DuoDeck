package nl.duodeck;

import java.util.Map;

/** Outdoor pages: race, voetbal, sport, sneeuw, zee, jungle, heuvels, wolken, boerderij, woestijn. */
final class DecorBuiten {
    private static final int GRAS = 0xff57b85c, HOUT = 0xffa8693a, WIT = 0xfff7f9fc;

    static void voegToe(Map<String, Decor.Maker> soorten) {
        soorten.put("race", DecorBuiten::race);
        soorten.put("voetbal", DecorBuiten::voetbal);
        soorten.put("sport", DecorBuiten::sport);
        soorten.put("sneeuw", DecorBuiten::sneeuw);
        soorten.put("zee", DecorBuiten::zee);
        soorten.put("jungle", DecorBuiten::jungle);
        soorten.put("heuvels", DecorBuiten::heuvels);
        soorten.put("wolken", DecorBuiten::wolken);
        soorten.put("boerderij", DecorBuiten::boerderij);
        soorten.put("woestijn", DecorBuiten::woestijn);
    }
    private static int links(Decor.Vel v) {
        return v.doos - v.doosB / 2;
    }
    private static int rechts(Decor.Vel v) {
        return v.doos + v.doosB / 2;
    }

    /** Asphalt towards the horizon, a start gantry, a grandstand and tyre stacks. */
    private static void race(Decor.Vel v) {
        Decor.zon(v, v.w - v.w / 5, v.h / 4, v.h / 9, false);
        Decor.wolk(v, v.w / 9, v.h / 7, 38);
        Decor.wolk(v, v.w * 2 / 5, v.h / 11, 26);
        int g = v.kl(GRAS), asfalt = v.kl(0xff4b5168, .1f), rood = v.kl(v.k.fel, 0), wit = v.kl(WIT, .02f);
        v.ver.heuvels(v.grond - 6, 26, 31, v.r.nextDouble() * 6, v.lichter(g, .3f), v.lichter(g, .12f), v.grond + 3);
        // grandstand with a crowd
        int tx = 6 + v.r.nextInt(10), tb = Math.max(56, links(v) - tx - 26), ty = v.grond - 42;
        v.ver.veelhoek(v.kl(v.k.tweede, 0), tx - 4, ty - 6, tx + tb + 6, ty - 14, tx + tb + 6, ty - 9, tx - 4, ty - 1);
        for (int x = tx + 4; x < tx + tb; x += tb / 4) v.ver.vlak(x, ty - 8, 2, 48, v.donker(asfalt, .2f));
        for (int i = 0; i < 6; i++) {
            v.ver.vlak(tx, ty + 6 + i * 6, tb, 7, i % 2 == 0 ? v.kl(0xffc9d2df) : v.kl(0xffa9b6ca));
            for (int x = tx + 2; x < tx + tb - 3; x += 4)
                if (v.r.nextInt(4) > 0) {
                    int k = new int[] {rood, v.kl(v.k.basis, 0), v.kl(v.k.tweede, 0), wit, v.kl(0xffffc62e)}[v.r.nextInt(5)];
                    v.ver.vlak(x, ty + 7 + i * 6, 3, 4, k);
                    v.ver.vlak(x + 1, ty + 5 + i * 6, 1, 2, v.kl(0xfff3c78c, .05f));
                }
        }
        // road, painted on the floor so that it does not fold up
        int voet = v.h, mid = v.doos;
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, g);
        for (int y = v.grond; y < voet; y++) {
            double q = (y - v.grond + 1.0) / (voet - v.grond);
            int half = (int) (v.doosB * (.55 + q * 1.15));
            int band = (int) (Math.pow(q, .55) * 11) % 2;
            if (band == 0)
                v.lucht.raster(0, y, v.w, 1, v.donker(g, .18f));
            int rand = 2 + (int) (q * 7);
            v.lucht.vlak(mid - half - rand, y, half * 2 + rand * 2, 1, band == 0 ? rood : wit);
            v.lucht.vlak(mid - half, y, half * 2, 1, asfalt);
            if (band == 0)
                v.lucht.vlak(mid - 1 - (int) (q * 3), y, 2 + (int) (q * 6), 1, wit);
        }
        // start gantry
        int boog = v.grond + 6, top = Math.round(v.h * .13f), l = links(v) - 26, r = rechts(v) + 24;
        for (int x : new int[] {l, r}) {
            v.midden.vlak(x, top, 6, boog - top, v.kl(0xffc9d2df));
            for (int y = top; y < boog; y += 6) v.midden.lijn(x, y, x + 5, y + 5, 1, v.kl(0xff6c7690));
            v.midden.vlak(x - 3, boog - 3, 12, 3, v.donker(asfalt, .3f));
        }
        for (int y = 0; y < 14; y++)
            for (int x = l; x < r + 6; x++) v.midden.zet(x, top + y, ((x - l) / 4 + y / 4) % 2 == 0 ? 0xff1a1f33 : wit);
        v.midden.vlak(l, top - 2, r - l + 6, 2, rood);
        for (int i = 0; i < 3; i++) {
            v.midden.vlak(r + 12 + i * 12, boog - 8, 11, 8, 0xff23283d);
            v.midden.vlak(r + 14 + i * 12, boog - 6, 7, 2, i % 2 == 0 ? rood : wit);
            if (i < 2)
                v.midden.vlak(r + 18 + i * 12, boog - 16, 11, 8, 0xff2d334b);
        }
        Decor.auto(v.voor, v, 14, v.h - 3, v.kl(v.k.basis, 0));
        for (int i = 0; i < 4; i++) {
            int x = v.w - 74 + i * 17;
            v.voor.veelhoek(v.kl(0xffff7a2e, .05f), x, v.h, x + 5, v.h - 17, x + 8, v.h - 17, x + 13, v.h);
            v.voor.vlak(x + 3, v.h - 9, 7, 3, wit);
        }
    }

    private static void tribune(Decor.Vel v, int y, int hoog) {
        int[] volk = {v.kl(v.k.basis, 0), v.kl(v.k.tweede, 0), v.kl(v.k.fel, 0), v.kl(WIT), v.kl(0xffffc62e)};
        v.ver.vlak(0, y - 5, v.w, 5, v.donker(v.kl(v.k.basis, 0), .25f));
        for (int r = 0; r * 6 < hoog; r++) {
            v.ver.vlak(0, y + r * 6, v.w, 6, r % 2 == 0 ? v.kl(0xffb7c2d6, .25f) : v.kl(0xff9caac4, .25f));
            for (int x = r % 2 * 2; x < v.w; x += 5)
                if (v.r.nextInt(7) > 0) {
                    v.ver.vlak(x, y + 2 + r * 6, 4, 4, volk[v.r.nextInt(volk.length)]);
                    v.ver.vlak(x + 1, y + r * 6, 2, 2, v.r.nextInt(3) == 0 ? v.kl(0xffa8693a) : v.kl(0xfff3c78c, .05f));
                }
        }
        v.ver.vlak(0, y + hoog, v.w, 8, v.kl(v.k.basis, 0));
        for (int x = 6; x < v.w; x += 46) {
            v.ver.vlak(x, y + hoog + 2, 34, 4, v.kl(WIT, .05f));
            v.ver.vlak(x + 4, y + hoog + 3, 10, 2, v.kl(v.k.tweede, 0));
        }
    }
    private static void lichtmast(Decor.Vel v, int x, int voet, int hoog, boolean naarRechts) {
        int m = v.kl(0xff7d879f);
        v.midden.vlak(x, voet - hoog, 3, hoog, m);
        v.midden.vlak(x - 2, voet - 3, 7, 3, m);
        int lx = naarRechts ? x - 2 : x - 15;
        v.midden.vlak(lx, voet - hoog - 12, 20, 13, v.kl(0xff3b425c));
        for (int i = 0; i < 6; i++) v.midden.vlak(lx + 2 + i % 3 * 6, voet - hoog - 10 + i / 3 * 5, 4, 4, 0xfffff2b0);
    }

    /** Full stadium, a goal behind the box and a ball in front. */
    private static void voetbal(Decor.Vel v) {
        int g = v.kl(0xff43ab55), wit = v.kl(WIT, .02f);
        for (int i = 0; i < 26; i++)
            v.hemel.vlak(v.r.nextInt(v.w), v.r.nextInt(v.h / 3), 2, 3,
                    new int[] {v.kl(v.k.fel, 0), v.kl(v.k.tweede, 0), v.kl(v.k.basis, 0)}[i % 3]);
        int ho = Math.round(v.h * .30f / 6) * 6;
        tribune(v, v.grond - ho - 6, ho);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, g);
        for (int y = v.grond; y < v.h; y++) {
            int band = (int) (Math.pow((y - v.grond) / (double) (v.h - v.grond), .6) * 7);
            if (band % 2 == 0)
                v.lucht.vlak(0, y, v.w, 1, v.lichter(g, .14f));
        }
        v.lucht.vlak(0, v.grond + 6, v.w, 2, wit);
        v.lucht.lijn(v.doos - v.doosB * .95, v.grond + 6, v.doos - v.doosB * 1.35, v.grond + 34, 2, wit);
        v.lucht.lijn(v.doos + v.doosB * .95, v.grond + 6, v.doos + v.doosB * 1.35, v.grond + 34, 2, wit);
        v.lucht.vlak((int) (v.doos - v.doosB * 1.35), v.grond + 33, (int) (v.doosB * 2.7), 2, wit);
        int l = links(v) - 30, r = rechts(v) + 30, voet = v.grond + 7, top = v.grond - Math.round(v.h * .37f), net = v.kl(0xffd5deea);
        for (int x = l + 5; x < r; x += 6) v.midden.lijn(x, top + 3, x + (x < v.doos ? 4 : -4), voet - 3, 1, net);
        for (int y = top + 6; y < voet; y += 6) v.midden.vlak(l, y, r - l, 1, net);
        v.midden.vlak(l - 3, top - 3, r - l + 6, 5, wit);
        v.midden.vlak(l - 3, top - 3, 5, voet - top + 3, wit);
        v.midden.vlak(r - 1, top - 3, 5, voet - top + 3, wit);
        v.midden.vlak(r + 2, top + 2, 2, voet - top - 2, v.kl(0xffa9b6ca));
        lichtmast(v, 16, voet, Math.round(v.h * .52f), true);
        lichtmast(v, v.w - 20, voet, Math.round(v.h * .52f), false);
        int bx = r + 16, by = v.h - 16;
        bal(v, bx, by, 12);
        v.voor.vlak(0, v.h - 4, v.w, 4, v.donker(g, .15f));
        for (int x = 2; x < v.w; x += 6) v.voor.vlak(x, v.h - 5 - v.r.nextInt(3), 2, 4, g);
    }
    private static void bal(Decor.Vel v, int x, int y, int r) {
        v.voor.rond(x, y, r, v.kl(WIT, 0));
        int z = 0xff20243a;
        v.voor.veelhoek(z, x - 4, y - 1, x, y - 5, x + 4, y - 1, x + 3, y + 4, x - 3, y + 4);
        v.voor.vlak(x - r + 1, y - 3, 3, 5, z);
        v.voor.vlak(x + r - 3, y - 3, 3, 5, z);
        v.voor.vlak(x - 6, y - r + 1, 4, 2, z);
        v.voor.vlak(x + 3, y - r + 1, 4, 2, z);
        v.voor.vlak(x - 6, y + r - 4, 4, 2, z);
        v.voor.vlak(x + 4, y + r - 4, 4, 2, z);
        v.voor.raster(x + 2, y + 5, r - 6, 4, 0xffb8c3d4);
    }

    /** A hall with a scoreboard, banners, a hoop and a podium. */
    private static void sport(Decor.Vel v) {
        int wit = v.kl(WIT, .02f), hout = v.kl(0xffe0a45c, .1f), a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0);
        int ho = Math.round(v.h * .24f / 6) * 6;
        tribune(v, v.grond - ho - 6, ho);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, hout);
        for (int i = -14; i <= 14; i++)
            v.lucht.lijn(v.doos + i * v.w * .04, v.grond, v.doos + i * v.w * .12, v.h, 1, v.donker(hout, .18f));
        v.lucht.ovaal(v.doos, v.h - 6, v.doosB * 1.05, 22, wit);
        v.lucht.ovaal(v.doos, v.h - 6, v.doosB * 1.05 - 3, 20, v.kl(v.k.basis, 0));
        for (int i = 0; i < 9; i++) {
            int x = i * v.w / 9 + 4, k = new int[] {a, b, f}[i % 3];
            v.hemel.veelhoek(k, x, 6, x + 18, 6, x + 9, 24);
        }
        v.hemel.vlak(0, 4, v.w, 2, v.kl(0xff7d879f));
        int voet = v.grond + 6, sx = links(v) - 70;
        // scoreboard on the left, hoop on the right
        v.midden.vlak(sx + 6, voet - 56, 3, 56, v.kl(0xff6c7690));
        v.midden.vlak(sx + 40, voet - 56, 3, 56, v.kl(0xff6c7690));
        v.midden.vlak(sx, voet - 84, 50, 32, 0xff1c2238);
        v.midden.vlak(sx + 2, voet - 82, 46, 4, a);
        String[] nul = {"111", "1.1", "1.1", "1.1", "111"}, drie = {"111", "..1", "111", "..1", "111"};
        v.midden.prent(sx + 6, voet - 74, 3, drie, '1', 0xffffc62e);
        v.midden.prent(sx + 35, voet - 74, 3, nul, '1', 0xffffc62e);
        v.midden.vlak(sx + 24, voet - 71, 3, 3, 0xffff5a5a);
        v.midden.vlak(sx + 24, voet - 65, 3, 3, 0xffff5a5a);
        int hx = rechts(v) + 40, top = voet - Math.round(v.h * .5f);
        v.midden.vlak(hx + 18, top + 8, 5, voet - top - 8, v.kl(0xff6c7690));
        v.midden.vlak(hx - 16, top - 6, 42, 28, wit);
        Stip s = v.midden;
        s.vlak(hx - 4, top + 5, 18, 2, f);
        s.vlak(hx - 4, top + 5, 2, 12, f);
        s.vlak(hx + 12, top + 5, 2, 12, f);
        s.vlak(hx - 6, top + 17, 22, 3, v.kl(0xffff7a2e, .05f));
        for (int i = 0; i < 6; i++) s.lijn(hx - 5 + i * 4, top + 20, hx - 2 + i * 3, top + 32, 1, v.kl(0xffc9d2df));
        // podium in front, and a basketball
        int px = 12;
        v.voor.vlak(px + 20, v.h - 26, 22, 26, a);
        v.voor.vlak(px, v.h - 18, 20, 18, b);
        v.voor.vlak(px + 42, v.h - 13, 20, 13, f);
        v.voor.prent(px + 28, v.h - 20, 2, new String[] {".1", "11", ".1", ".1", "11"}, '1', wit);
        int bx = v.w - 40, by = v.h - 13, bk = v.kl(0xfff08a3c, .05f);
        v.voor.rond(bx, by, 12, bk);
        v.voor.vlak(bx - 12, by, 24, 1, 0xff20243a);
        v.voor.vlak(bx, by - 12, 1, 24, 0xff20243a);
        v.voor.lijn(bx - 8, by - 8, bx - 5, by, 1, 0xff20243a);
        v.voor.lijn(bx - 5, by, bx - 8, by + 8, 1, 0xff20243a);
        v.voor.lijn(bx + 8, by - 8, bx + 5, by, 1, 0xff20243a);
        v.voor.lijn(bx + 5, by, bx + 8, by + 8, 1, 0xff20243a);
    }

    private static void berg(Stip s, Decor.Vel v, int x, int voet, int b, int ho, int k, int top) {
        int d = v.donker(k, .28f);
        s.veelhoek(k, x - b / 2.0, voet, x, voet - ho, x + b / 2.0, voet);
        s.veelhoek(d, x, voet - ho, x + b / 2.0, voet, x + b * .12, voet);
        if (top != 0) {
            double q = .34;
            s.veelhoek(top, x, voet - ho, x + b / 2.0 * q, voet - ho * (1 - q), x + b * .06, voet - ho * (1 - q * .7),
                    x, voet - ho * (1 - q * 1.15), x - b * .07, voet - ho * (1 - q * .75), x - b / 2.0 * q, voet - ho * (1 - q));
        }
    }
    private static void spar(Stip s, Decor.Vel v, int x, int voet, int ho, boolean wit) {
        int k = v.kl(0xff2f8f6a), d = v.donker(k, .3f);
        s.vlak(x - 2, voet - 6, 4, 6, v.kl(HOUT));
        for (int i = 0; i < 3; i++) {
            double y = voet - 5 - i * ho * .27, b = ho * (.30 - i * .07);
            s.veelhoek(k, x - b, y, x, y - ho * .42, x + b, y);
            s.veelhoek(d, x, y - ho * .42, x + b, y, x + b * .25, y);
            if (wit)
                s.veelhoek(v.kl(0xffffffff, .02f), x - b * .45, y - ho * .23, x, y - ho * .42, x + b * .4, y - ho * .24, x, y - ho * .20);
        }
    }

    /** Mountains, firs, a cable car and a snowman. */
    private static void sneeuw(Decor.Vel v) {
        int wit = v.kl(0xfffafdff, .03f), schaduw = v.kl(0xffc3d6ec, .1f);
        for (int i = 0; i < 46; i++) {
            int x = v.r.nextInt(v.w), y = v.r.nextInt(v.grond), q = 1 + v.r.nextInt(2);
            v.hemel.vlak(x, y, q, q, v.nacht ? 0xffe6ecff : i % 3 == 0 ? 0xffffffff : schaduw);
        }
        int[] rots = {v.kl(0xff7f93b8, .3f), v.kl(0xff6a7da6, .3f), v.kl(0xff93a5c6, .3f)};
        for (int i = 0; i < 6; i++)
            berg(v.ver, v, i * v.w / 5 + v.r.nextInt(20) - 10, v.grond + 2, 92 + v.r.nextInt(34), Math.round(v.h * (.36f + v.r.nextFloat() * .20f)),
                    rots[i % 3], wit);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, wit);
        for (int y = v.grond + 3; y < v.h; y += 7) v.lucht.raster(0, y, v.w, 1, schaduw);
        int voet = v.grond + 6;
        v.midden.lijn(0, Math.round(v.h * .16f), v.w, Math.round(v.h * .30f), 1, v.kl(0xff3b425c));
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? links(v) - 44 : rechts(v) + 46, y = Math.round(v.h * (.16f + .14f * x / v.w)), k = v.kl(q == 0 ? v.k.fel : v.k.tweede, 0);
            v.midden.vlak(x + 9, y, 2, 7, 0xff3b425c);
            v.midden.vlak(x, y + 7, 20, 15, k);
            v.midden.vlak(x + 2, y + 10, 7, 6, v.nacht ? 0xffffe27a : 0xffd8f0ff);
            v.midden.vlak(x + 11, y + 10, 7, 6, v.nacht ? 0xffffe27a : 0xffd8f0ff);
            v.midden.vlak(x, y + 20, 20, 2, v.donker(k, .3f));
        }
        for (int x = 8; x < v.w; x += 26 + v.r.nextInt(12))
            if (Math.abs(x - v.doos) > v.doosB / 2 + 8)
                spar(v.midden, v, x, voet, 34 + v.r.nextInt(18), true);
        int sx = links(v) - 26, sy = v.h - 5;
        v.voor.rond(sx, sy - 10, 12, wit);
        v.voor.rond(sx, sy - 27, 8, wit);
        v.voor.raster(sx + 3, sy - 14, 8, 12, schaduw);
        v.voor.vlak(sx - 4, sy - 29, 2, 2, 0xff20243a);
        v.voor.vlak(sx + 2, sy - 29, 2, 2, 0xff20243a);
        v.voor.vlak(sx, sy - 27, 7, 2, 0xffff7a2e);
        v.voor.vlak(sx - 8, sy - 21, 17, 4, v.kl(v.k.fel, 0));
        v.voor.vlak(sx + 5, sy - 19, 4, 10, v.kl(v.k.fel, 0));
        v.voor.vlak(sx - 6, sy - 44, 12, 10, 0xff2a3048);
        v.voor.vlak(sx - 10, sy - 35, 20, 3, 0xff2a3048);
        v.voor.heuvels(v.h, 14, 24, v.r.nextDouble() * 6, wit, schaduw, v.h);
    }

    /** Paper waves in rows, a sailing boat, a lighthouse on a rock. */
    private static void zee(Decor.Vel v) {
        Decor.zon(v, v.doos + v.doosB, Math.round(v.grond * .42f), v.h / 6, true);
        Decor.wolk(v, v.w / 8, v.h / 8, 40);
        Decor.wolk(v, v.w - 60, v.h / 6, 30);
        int z1 = v.kl(0xff6cc4ee, .22f), z2 = v.kl(0xff3a9fdc, .22f), z3 = v.kl(0xff2479bd, .22f), schuim = v.kl(0xfff4fbff, .03f);
        for (int m = 0; m < 3; m++) {
            int x = 20 + v.kies(0, v.w - 60), y = v.h / 7 + v.kies(0, v.h / 6), k = v.nacht ? 0xffc9d6ff : 0xff3b425c;
            v.hemel.lijn(x, y, x + 5, y + 3, 1, k);
            v.hemel.lijn(x + 5, y + 3, x + 10, y, 1, k);
        }
        // island with a lighthouse
        int ex = links(v) - 58, voet = v.grond + 2, rots = v.kl(0xff8c93a8, .2f), zand = v.kl(0xfff0d08a);
        v.ver.ovaal(ex, voet, 46, 14, zand);
        v.ver.ovaal(ex + 4, voet - 4, 26, 13, rots);
        v.ver.ovaal(ex + 10, voet - 2, 20, 12, v.donker(rots, .25f));
        int rood = v.kl(v.k.fel, 0), wit = v.kl(WIT, .02f), t = voet - 16, ho = Math.round(v.h * .40f);
        for (int i = 0; i < 6; i++) {
            double a = i / 6.0, b = (i + 1) / 6.0;
            v.ver.veelhoek(i % 2 == 0 ? rood : wit, ex - 9 + a * 3, t - a * ho, ex + 9 - a * 3, t - a * ho, ex + 9 - b * 3, t - b * ho, ex - 9 + b * 3, t - b * ho);
        }
        v.ver.vlak(ex - 9, t - ho - 2, 18, 3, 0xff2a3048);
        v.ver.vlak(ex - 5, t - ho - 11, 10, 9, 0xffffe27a);
        v.ver.veelhoek(rood, ex - 7, t - ho - 11, ex, t - ho - 19, ex + 7, t - ho - 11);
        v.ver.veelhoek(0xffffefb0, ex + 6, t - ho - 9, ex + 40, t - ho - 17, ex + 40, t - ho - 2, ex + 6, t - ho - 4);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, z2);
        golf(v.midden, v, v.grond + 9, z1, schuim, 0, 11);
        // boat
        int bx = rechts(v) + 20, by = v.grond + 4, hout = v.kl(HOUT);
        v.midden.veelhoek(hout, bx, by - 14, bx + 62, by - 14, bx + 52, by, bx + 10, by);
        v.midden.vlak(bx + 2, by - 11, 57, 2, v.lichter(hout, .4f));
        v.midden.vlak(bx + 30, by - 74, 3, 60, v.donker(hout, .3f));
        v.midden.veelhoek(wit, bx + 28, by - 70, bx + 28, by - 20, bx + 4, by - 20);
        v.midden.veelhoek(v.kl(v.k.basis, 0), bx + 35, by - 64, bx + 58, by - 20, bx + 35, by - 20);
        v.midden.veelhoek(rood, bx + 33, by - 76, bx + 45, by - 71, bx + 33, by - 66);
        golf(v.midden, v, v.grond + 14, z2, schuim, 9, 13);
        golf(v.voor, v, v.h - 10, z3, schuim, 4, 16);
    }
    private static void golf(Stip s, Decor.Vel v, int y, int k, int schuim, int begin, int stap) {
        for (int x = -begin; x < v.w; x++) {
            int q = Math.floorMod(x + begin, stap * 2);
            int d = (int) Math.round(Math.abs(q - stap) / (double) stap * 6);
            s.vlak(x, y - d, 1, v.h - y + d, k);
            s.vlak(x, y - d, 1, 2, schuim);
        }
    }

    /** Temple steps between palms, ferns and lianas. */
    private static void jungle(Decor.Vel v) {
        int g = v.kl(0xff3f9b57, .2f), g2 = v.kl(0xff2c7a4b, .2f), steen = v.kl(0xffb9a989, .2f);
        Decor.zon(v, v.w / 5, v.h / 4, v.h / 9, false);
        Decor.wolk(v, v.w - 70, v.h / 7, 34);
        berg(v.ver, v, v.w - 60, v.grond, 130, Math.round(v.h * .42f), v.lichter(g2, .35f), 0);
        berg(v.ver, v, 40, v.grond, 110, Math.round(v.h * .30f), v.lichter(g2, .42f), 0);
        int mid = v.doos, voet = v.grond + 2, tr = 7, hoog = Math.round(v.h * .085f);
        for (int i = 0; i < tr; i++) {
            int b = Math.round((v.doosB * 2.3f) * (1 - i / (float) (tr + 1))), y = voet - (i + 1) * hoog;
            v.ver.vlak(mid - b / 2, y, b, hoog + 1, i % 2 == 0 ? steen : v.lichter(steen, .12f));
            v.ver.vlak(mid + b / 2 - b / 6, y, b / 6, hoog + 1, v.donker(steen, .28f));
            v.ver.vlak(mid - b / 2, y, b, 2, v.lichter(steen, .4f));
            for (int x = mid - b / 2 + 8 + i * 5 % 11; x < mid + b / 2 - 4; x += 17) v.ver.vlak(x, y + 3, 1, hoog - 4, v.donker(steen, .2f));
        }
        v.ver.heuvels(v.grond + 2, 12, 9, 1, g, g2, v.grond + 6);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, v.lichter(g, .2f));
        for (int i = 0; i < 90; i++) v.lucht.vlak(v.r.nextInt(v.w), v.grond + v.r.nextInt(v.h - v.grond), 2, 2, g);
        int st = v.grond + 6;
        Decor.palm(v.midden, v, links(v) - 26, st, Math.round(v.h * .50f), -12);
        Decor.palm(v.midden, v, rechts(v) + 30, st, Math.round(v.h * .56f), 12);
        Decor.palm(v.midden, v, rechts(v) + 66, st, Math.round(v.h * .38f), 6);
        Decor.boom(v.midden, v, links(v) - 74, st, 46, 0xff3f9b57);
        for (int i = 0; i < 7; i++) {
            int x = 6 + i * v.w / 7 + v.r.nextInt(16), l = 14 + v.r.nextInt(v.h / 5);
            v.hemel.vlak(x, 0, 2, l, g2);
            for (int y = 5; y < l; y += 7) {
                v.hemel.vlak(x - 4, y, 4, 3, g);
                v.hemel.vlak(x + 2, y + 3, 4, 3, g);
            }
        }
        for (int q = 0; q < 2; q++)
            for (int i = 0; i < 9; i++) {
                double a = Math.PI + Math.PI * i / 8;
                int cx = q == 0 ? 26 : Math.max(v.w - 30, v.doos + v.doosB / 2 + 6), l = 24 + i % 3 * 6;
                v.voor.lijn(cx, v.h, cx + Math.cos(a) * l * (q == 1 && i < 4 ? .4 : 1.2), v.h + Math.sin(a) * l, 3, i % 2 == 0 ? g2 : g);
            }
        Decor.gras(v, 0xff3f9b57);
    }

    /** Rolling hills with trees, flowers and steps to jump on. */
    private static void heuvels(Decor.Vel v) {
        Decor.zon(v, v.w / 6, v.h / 5, v.h / 10, false);
        Decor.wolk(v, v.w / 3, v.h / 9, 34);
        Decor.wolk(v, v.w - 78, v.h / 6, 44);
        int g = v.kl(0xff5cc46a, .12f), g2 = v.kl(0xff3aa05a, .12f), aarde = v.kl(0xffc98a54), a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0);
        v.ver.heuvels(v.grond - 20, 46, 44, v.r.nextDouble() * 6, v.lichter(b, .38f), v.lichter(b, .22f), v.grond + 2);
        v.ver.heuvels(v.grond - 2, 34, 30, v.r.nextDouble() * 6, v.lichter(g, .15f), g, v.grond + 3);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, g);
        for (int i = 0; i < 70; i++) v.lucht.vlak(v.r.nextInt(v.w), v.grond + v.r.nextInt(v.h - v.grond), 3, 1, g2);
        int voet = v.grond + 6;
        // floating steps, each with its own grass edge
        int[][] tree = {{links(v) - 40, 30, 34}, {links(v) - 78, 52, 30}, {rechts(v) + 12, 40, 36}, {rechts(v) + 54, 66, 32}};
        for (int[] t : tree) {
            int x = t[0], y = voet - t[1], w = t[2];
            v.midden.vlak(x + 3, y + 4, w - 6, t[1] - 4, aarde);
            v.midden.vlak(x + w - 10, y + 4, 7, t[1] - 4, v.donker(aarde, .25f));
            for (int yy = y + 9; yy < voet - 3; yy += 9) v.midden.vlak(x + 6 + yy % 7, yy, 5, 3, v.donker(aarde, .18f));
            v.midden.vlak(x, y, w, 5, g);
            for (int xx = x; xx < x + w; xx += 6) v.midden.vlak(xx, y + 5, 3, 2, g2);
        }
        Decor.boom(v.midden, v, links(v) - 62, voet - 52, 30, 0xff3aa05a);
        Decor.boom(v.midden, v, rechts(v) + 72, voet - 66, 32, 0xff3aa05a);
        Decor.boom(v.midden, v, 16, voet, 50, 0xff4fb35f);
        for (int i = 0; i < 9; i++) {
            int x = 10 + i * v.w / 9 + v.r.nextInt(12), k = i % 3 == 0 ? a : i % 3 == 1 ? v.kl(v.k.fel, 0) : v.kl(WIT, 0), y = v.h - 11 - v.r.nextInt(5);
            v.voor.vlak(x, y, 2, 12, g2);
            v.voor.vlak(x - 3, y - 2, 8, 3, k);
            v.voor.vlak(x - 1, y - 4, 4, 7, k);
            v.voor.vlak(x, y - 1, 2, 2, 0xffffc62e);
        }
        Decor.gras(v, 0xff5cc46a);
    }

    /** Clouds, a paper plane, a balloon and a runway. */
    private static void wolken(Decor.Vel v) {
        int wit = v.nacht ? 0xff5b6a94 : 0xfffdfeff, zij = v.nacht ? 0xff46537a : v.kl(0xffd6e3f2), a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0);
        Decor.zon(v, v.w - v.w / 7, v.h / 5, v.h / 11, false);
        for (int i = 0; i < 4; i++) Decor.wolk(v, 8 + i * v.w / 4 + v.r.nextInt(22), v.h / 9 + v.r.nextInt(v.h / 5), 30 + v.r.nextInt(18));
        for (int rij = 0; rij < 2; rij++)
            for (int x = -10; x < v.w + 10; x += 17 + v.r.nextInt(8)) {
                int r = 13 + v.r.nextInt(10) - rij * 3;
                v.ver.rond(x, v.grond - 6 + rij * 8, r, rij == 0 ? zij : wit);
            }
        v.ver.vlak(0, v.grond, v.w, 4, wit);
        // runway
        int baan = v.kl(0xff5b6280, .15f);
        for (int y = v.grond; y < v.h; y++) {
            double q = (y - v.grond) / (double) (v.h - v.grond);
            int half = (int) (v.doosB * (.7 + q));
            v.lucht.vlak(v.doos - half, y, half * 2, 1, baan);
            v.lucht.vlak(v.doos - half + 2, y, 2 + (int) (q * 2), 1, wit);
            v.lucht.vlak(v.doos + half - 5, y, 2 + (int) (q * 2), 1, wit);
            if ((int) (Math.pow(q, .6) * 9) % 2 == 0)
                v.lucht.vlak(v.doos - 1 - (int) (q * 2), y, 3 + (int) (q * 4), 1, wit);
        }
        // hot air balloon
        int bx = links(v) - 48, by = Math.round(v.h * .28f), r = 24;
        v.midden.lijn(bx - 12, by + 18, bx - 5, by + 44, 1, 0xff3b425c);
        v.midden.lijn(bx + 12, by + 18, bx + 5, by + 44, 1, 0xff3b425c);
        v.midden.rond(bx, by, r, a);
        v.midden.ovaal(bx, by, r * .66, r, wit);
        v.midden.ovaal(bx, by, r * .3, r, f);
        v.midden.veelhoek(a, bx - 14, by + 18, bx + 14, by + 18, bx + 6, by + 30, bx - 6, by + 30);
        v.midden.vlak(bx - 7, by + 43, 14, 11, v.kl(HOUT));
        v.midden.vlak(bx - 7, by + 43, 14, 2, v.lichter(v.kl(HOUT), .4f));
        v.midden.vlak(bx, by + 54, 1, v.grond - by - 48, 0xff8b93ad);
        // aircraft on a stick
        int px = rechts(v) + 16, py = Math.round(v.h * .36f);
        v.midden.vlak(px + 34, py + 8, 1, v.grond - py, 0xff8b93ad);
        v.midden.veelhoek(b, px, py + 2, px + 10, py - 3, px + 60, py - 6, px + 66, py, px + 58, py + 7, px + 12, py + 8);
        v.midden.veelhoek(v.donker(b, .3f), px + 2, py + 5, px + 60, py + 5, px + 56, py + 8, px + 12, py + 9);
        v.midden.veelhoek(f, px, py + 1, px - 4, py - 18, px + 6, py - 18, px + 16, py - 2);
        v.midden.veelhoek(f, px + 24, py + 3, px + 14, py + 20, px + 24, py + 20, px + 42, py + 3);
        v.midden.veelhoek(v.lichter(f, .3f), px + 30, py - 5, px + 24, py - 16, px + 31, py - 16, px + 43, py - 5);
        for (int i = 0; i < 6; i++) v.midden.vlak(px + 18 + i * 6, py - 2, 3, 3, v.nacht ? 0xffffe27a : 0xffd8f0ff);
        for (int x = -6; x < v.w + 12; x += 19) v.voor.rond(x, v.h + 2, 13 + (x * 7 & 5), x % 2 == 0 ? wit : zij);
    }

    /** Barn, fence, haystack and rows of vegetables. */
    private static void boerderij(Decor.Vel v) {
        Decor.zon(v, v.w - v.w / 6, v.h / 5, v.h / 10, false);
        Decor.wolk(v, v.w / 7, v.h / 8, 40);
        Decor.wolk(v, v.w / 2 + 40, v.h / 10, 28);
        int g = v.kl(0xff6cc25e, .12f), g2 = v.kl(0xff469b4c, .12f), rood = v.kl(0xffd9503f, .2f), wit = v.kl(WIT, .02f), hout = v.kl(HOUT), stro = v.kl(0xffeec153);
        v.ver.heuvels(v.grond - 4, 34, 42, v.r.nextDouble() * 6, v.lichter(g, .25f), v.lichter(g, .1f), v.grond + 3);
        for (int i = 0; i < 5; i++) Decor.boom(v.ver, v, 14 + i * v.w / 5 + v.r.nextInt(14), v.grond - 6, 26, 0xff469b4c);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, g);
        int aarde = v.kl(0xffb87d4b);
        for (int i = -5; i <= 5; i++)
            v.lucht.veelhoek(aarde, v.doos + i * v.w * .09 - 2, v.grond + 6, v.doos + i * v.w * .09 + 3, v.grond + 6, v.doos + i * v.w * .16 + 8, v.h, v.doos + i * v.w * .16 - 7, v.h);
        int voet = v.grond + 6, x = links(v) - 78, b = 66, ho = Math.round(v.h * .26f);
        v.midden.vlak(x, voet - ho, b, ho, rood);
        v.midden.vlak(x + b - 9, voet - ho, 9, ho, v.donker(rood, .28f));
        v.midden.veelhoek(rood, x, voet - ho, x + 12, voet - ho - 18, x + b / 2.0, voet - ho - 30, x + b - 12, voet - ho - 18, x + b, voet - ho);
        int dak = v.kl(0xff515a78, .2f);
        v.midden.lijn(x - 3, voet - ho + 1, x + 11, voet - ho - 19, 4, dak);
        v.midden.lijn(x + 11, voet - ho - 19, x + b / 2.0, voet - ho - 32, 4, dak);
        v.midden.lijn(x + b / 2.0, voet - ho - 32, x + b - 11, voet - ho - 19, 4, dak);
        v.midden.lijn(x + b - 11, voet - ho - 19, x + b + 3, voet - ho + 1, 4, dak);
        v.midden.vlak(x + 17, voet - 30, 30, 30, wit);
        v.midden.vlak(x + 19, voet - 28, 26, 28, v.donker(rood, .15f));
        v.midden.lijn(x + 19, voet - 28, x + 44, voet - 1, 2, wit);
        v.midden.lijn(x + 44, voet - 28, x + 19, voet - 1, 2, wit);
        v.midden.vlak(x + b / 2 - 6, voet - ho - 14, 12, 11, wit);
        v.midden.vlak(x + b / 2 - 4, voet - ho - 12, 8, 7, 0xff2a3048);
        // haystack and windmill
        int hx = rechts(v) + 34;
        v.midden.ovaal(hx, voet - 8, 24, 20, stro);
        v.midden.vlak(hx - 24, voet - 8, 48, 8, stro);
        for (int i = 0; i < 16; i++) v.midden.lijn(hx - 18 + i * 2.4, voet - 14 - i * 5 % 9, hx - 16 + i * 2.4, voet - 8 - i * 5 % 9, 1, v.donker(stro, .25f));
        int mx = hx + 44, mt = voet - Math.round(v.h * .46f);
        v.midden.veelhoek(v.kl(0xffc9d2df), mx - 9, voet, mx - 3, mt, mx + 3, mt, mx + 9, voet);
        for (int i = 0; i < 8; i++) {
            double h = Math.PI * i / 4 + .3;
            v.midden.lijn(mx, mt, mx + Math.cos(h) * 19, mt + Math.sin(h) * 19, 4, i % 2 == 0 ? wit : v.kl(v.k.fel, 0));
        }
        v.midden.rond(mx, mt, 4, 0xff3b425c);
        // fence
        for (int xx = 2; xx < v.w; xx += 24) {
            v.voor.vlak(xx, v.h - 22, 5, 22, hout);
            v.voor.vlak(xx + 4, v.h - 22, 1, 22, v.donker(hout, .35f));
            v.voor.vlak(xx + 1, v.h - 24, 3, 2, hout);
        }
        v.voor.vlak(0, v.h - 18, v.w, 4, v.lichter(hout, .15f));
        v.voor.vlak(0, v.h - 10, v.w, 4, v.lichter(hout, .15f));
        v.voor.vlak(0, v.h - 15, v.w, 1, v.donker(hout, .35f));
        for (int xx = 0; xx < v.w; xx += 5) v.voor.vlak(xx, v.h - 3 - v.r.nextInt(4), 2, 7, g2);
    }

    private static void cactus(Stip s, Decor.Vel v, int x, int voet, int ho) {
        int k = v.kl(0xff4f9a5a), d = v.donker(k, .3f), b = Math.max(6, ho / 6);
        for (int[] r : new int[][] {{0, 0, b, ho}, {-b * 2, ho / 3, b - 1, ho / 3}, {b * 2, ho / 2, b - 1, ho / 3}}) {
            s.vlak(x + r[0], voet - r[1] - r[3], r[2], r[3], k);
            s.vlak(x + r[0] + 1, voet - r[1] - r[3] - 1, r[2] - 2, 1, k);
            s.vlak(x + r[0] + r[2] - 2, voet - r[1] - r[3], 2, r[3], d);
            for (int y = 3; y < r[3]; y += 6) s.vlak(x + r[0] + r[2] / 2, voet - r[1] - y, 1, 2, v.lichter(k, .5f));
        }
        s.vlak(x - b * 2, voet - ho / 3 - b + 1, b * 2, b - 1, k);
        s.vlak(x + b, voet - ho / 2 - b + 1, b * 2 - 1, b - 1, d);
    }
    /** Table mountains, cacti, a wooden shop front and a signpost. */
    private static void woestijn(Decor.Vel v) {
        Decor.zon(v, v.doos - v.doosB / 3, Math.round(v.grond * .5f), Math.round(v.h * .27f), true);
        Decor.wolk(v, v.w / 9, v.h / 8, 32);
        int zand = v.kl(0xfff0c583, .12f), rots = v.kl(0xffd0764a, .2f), hout = v.kl(HOUT);
        for (int i = 0; i < 5; i++) {
            int x = i * v.w / 4 - 30 + v.r.nextInt(24), b = 44 + v.r.nextInt(34), ho = Math.round(v.h * (.20f + v.r.nextFloat() * .22f)), y = v.grond + 2 - ho;
            int k = i % 2 == 0 ? rots : v.lichter(rots, .22f);
            v.ver.veelhoek(k, x + 7, y, x + b - 7, y, x + b, v.grond + 2, x, v.grond + 2);
            v.ver.veelhoek(v.donker(k, .26f), x + b * .7, y, x + b - 7, y, x + b, v.grond + 2, x + b * .62, v.grond + 2);
            for (int yy = y + 6; yy < v.grond - 3; yy += 9) v.ver.vlak(x + 9, yy, b / 2 - 4, 2, v.lichter(k, .28f));
        }
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, zand);
        for (int y = v.grond + 5; y < v.h; y += 8)
            for (int x = 0; x < v.w; x++)
                v.lucht.zet(x, y + (int) Math.round(Math.sin(x / 9.0 + y) * 1.6), v.donker(zand, .16f));
        int voet = v.grond + 6, x = rechts(v) + 18, b = 62, ho = Math.round(v.h * .32f), k = v.kl(v.k.tweede, 0);
        v.midden.vlak(x, voet - ho, b, ho, hout);
        for (int xx = x + 6; xx < x + b; xx += 7) v.midden.vlak(xx, voet - ho, 1, ho, v.donker(hout, .22f));
        v.midden.vlak(x - 3, voet - ho - 12, b + 6, 16, k);
        v.midden.vlak(x + 6, voet - ho - 7, b - 12, 3, v.kl(WIT));
        v.midden.veelhoek(v.donker(k, .3f), x - 6, voet - ho * .55, x + b + 6, voet - ho * .55, x + b + 1, voet - ho * .55 - 7, x - 1, voet - ho * .55 - 7);
        for (int xx : new int[] {x - 4, x + b + 2}) v.midden.vlak(xx, (int) (voet - ho * .55), 3, (int) (ho * .55), v.donker(hout, .3f));
        v.midden.vlak(x + b / 2 - 8, voet - 21, 16, 21, INKTDONKER);
        v.midden.vlak(x + b / 2 - 8, voet - 17, 7, 11, v.lichter(hout, .3f));
        v.midden.vlak(x + b / 2 + 1, voet - 17, 7, 11, v.lichter(hout, .3f));
        for (int xx : new int[] {x + 7, x + b - 17}) v.midden.vlak(xx, voet - 17, 10, 9, v.nacht ? 0xffffe27a : 0xffd8f0ff);
        cactus(v.midden, v, links(v) - 34, voet, Math.round(v.h * .32f));
        cactus(v.midden, v, 18, voet, Math.round(v.h * .22f));
        int bx = links(v) - 74;
        v.midden.vlak(bx + 12, voet - 40, 4, 40, v.donker(hout, .2f));
        v.midden.veelhoek(hout, bx, voet - 38, bx + 26, voet - 38, bx + 33, voet - 32, bx + 26, voet - 26, bx, voet - 26);
        v.midden.veelhoek(v.lichter(hout, .18f), bx + 28, voet - 22, bx + 4, voet - 22, bx - 3, voet - 17, bx + 4, voet - 12, bx + 28, voet - 12);
        for (int i = 0; i < 7; i++) {
            int q = v.r.nextInt(v.w), g = 5 + v.r.nextInt(8);
            v.voor.ovaal(q, v.h, g * 1.5, g, i % 2 == 0 ? rots : v.donker(rots, .2f));
        }
        cactus(v.voor, v, v.w - 26, v.h + 2, 30);
    }
    private static final int INKTDONKER = 0xff20243a;
}
