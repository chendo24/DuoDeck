package nl.duodeck;

import java.util.Map;

/** Pages from stories: ruimte, spook, leger, kasteel, podium, arena, blokken, kaart. */
final class DecorBinnen {
    private static final int WIT = 0xfff7f9fc, HOUT = 0xffa8693a, INKT = 0xff20243a;

    static void voegToe(Map<String, Decor.Maker> soorten) {
        soorten.put("ruimte", DecorBinnen::ruimte);
        soorten.put("spook", DecorBinnen::spook);
        soorten.put("leger", DecorBinnen::leger);
        soorten.put("kasteel", DecorBinnen::kasteel);
        soorten.put("podium", DecorBinnen::podium);
        soorten.put("arena", DecorBinnen::arena);
        soorten.put("blokken", DecorBinnen::blokken);
        soorten.put("kaart", DecorBinnen::kaart);
    }
    private static int links(Decor.Vel v) {
        return v.doos - v.doosB / 2;
    }
    private static int rechts(Decor.Vel v) {
        return v.doos + v.doosB / 2;
    }

    /** Ringed planet, craters, a rocket on its launch tower. */
    private static void ruimte(Decor.Vel v) {
        int t = Math.round(Kleuren.tint(v.k.basis)), diep = Kleuren.hsv(t, .5f, v.nacht ? .13f : .26f), lijn = Kleuren.hsv(t, .45f, v.nacht ? .2f : .33f);
        v.lucht.vlak(0, 0, v.w, v.grond, diep);
        for (int x = v.doos % 11; x < v.w; x += 11) v.lucht.vlak(x, 0, 1, v.grond, lijn);
        for (int y = v.grond % 11; y < v.grond; y += 11) v.lucht.vlak(0, y, v.w, 1, lijn);
        for (int i = 0; i < 70; i++) v.lucht.zet(v.r.nextInt(v.w), v.r.nextInt(v.grond), i % 5 == 0 ? 0xffffd95a : 0xffe9edff);
        Decor.sterren(v, 10);
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), wit = v.kl(WIT, .02f);
        int px = v.w - v.w / 5, py = v.h / 4, r = v.h / 8;
        v.hemel.vlak(px, 0, 1, py, 0xff8b93ad);
        v.hemel.ovaal(px, py, r * 1.75, r * .46, v.lichter(f, .3f));
        v.hemel.ovaal(px, py, r * 1.45, r * .30, diep);
        v.hemel.rond(px, py, r, b);
        for (int y = py - r; y <= py + r; y++)
            for (int x = px - r; x <= px + r; x++)
                if (v.hemel.lees(x, y) == b && ((y - py + r) / 5 % 2 == 0 || x - px > r * .45))
                    v.hemel.zet(x, y, v.donker(b, .2f));
        for (int x = px - (int) (r * 1.75); x < px + r * 1.75; x++) {
            double q = (x - px) / (r * 1.75);
            int y = py + (int) (Math.sqrt(Math.max(0, 1 - q * q)) * r * .40);
            v.hemel.vlak(x, y, 1, 3, v.lichter(f, .3f));
        }
        int mx = v.w / 6, my = v.h / 5;
        v.hemel.vlak(mx, 0, 1, my, 0xff8b93ad);
        v.hemel.rond(mx, my, v.h / 16.0, 0xffe7e2d0);
        v.hemel.rond(mx - 3, my - 2, 3, 0xffc4bfae);
        v.hemel.rond(mx + 4, my + 4, 2, 0xffc4bfae);
        int maan = Scene.mix(a, 0xffe7ecf5, v.nacht ? .15f : .5f);
        v.ver.heuvels(v.grond, 22, 29, v.r.nextDouble() * 6, maan, v.donker(maan, .18f), v.grond + 4);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, maan);
        for (int i = 0; i < 13; i++) {
            int y = v.grond + 7 + v.r.nextInt(v.h - v.grond - 8), x = v.r.nextInt(v.w), q = 5 + (y - v.grond) / 4;
            v.lucht.ovaal(x, y, q, q * .36, v.donker(maan, .28f));
            v.lucht.ovaal(x + 1, y + 1, q - 2, Math.max(1, q * .36 - 1), v.donker(maan, .16f));
        }
        int voet = v.grond + 6, rx = links(v) - 46, ho = Math.round(v.h * .56f);
        // launch tower
        for (int y = voet - ho; y < voet; y += 9) {
            v.midden.lijn(rx - 30, y, rx - 20, y + 9, 1, f);
            v.midden.lijn(rx - 20, y, rx - 30, y + 9, 1, f);
        }
        v.midden.vlak(rx - 31, voet - ho, 2, ho, f);
        v.midden.vlak(rx - 20, voet - ho, 2, ho, f);
        v.midden.vlak(rx - 20, voet - ho * 2 / 3, 12, 2, f);
        // rocket
        int rt = voet - 9;
        v.midden.veelhoek(a, rx - 9, rt - 16, rx - 18, rt, rx - 9, rt);
        v.midden.veelhoek(v.donker(a, .25f), rx + 9, rt - 16, rx + 18, rt, rx + 9, rt);
        v.midden.vlak(rx - 9, rt - ho * 5 / 8, 18, ho * 5 / 8, wit);
        v.midden.vlak(rx + 4, rt - ho * 5 / 8, 5, ho * 5 / 8, v.donker(wit, .22f));
        v.midden.veelhoek(a, rx - 9, rt - ho * 5 / 8, rx, rt - ho * 7 / 8, rx + 9, rt - ho * 5 / 8);
        v.midden.rond(rx, rt - ho / 2, 5, INKT);
        v.midden.rond(rx, rt - ho / 2, 3, 0xff8fe0ff);
        v.midden.vlak(rx - 9, rt - 22, 18, 4, a);
        v.midden.vlak(rx - 6, rt, 12, 4, INKT);
        // rover and flag
        int ax = rechts(v) + 26;
        v.midden.vlak(ax, voet - 15, 34, 8, wit);
        v.midden.vlak(ax + 4, voet - 27, 14, 12, b);
        v.midden.vlak(ax + 6, voet - 25, 9, 6, 0xff8fe0ff);
        v.midden.vlak(ax + 28, voet - 34, 2, 20, 0xff8b93ad);
        v.midden.ovaal(ax + 29, voet - 36, 7, 4, wit);
        for (int i = 0; i < 3; i++) {
            v.midden.rond(ax + 5 + i * 12, voet - 4, 5, INKT);
            v.midden.rond(ax + 5 + i * 12, voet - 4, 2, 0xffc9d2df);
        }
        v.voor.heuvels(v.h, 16, 21, v.r.nextDouble() * 6, v.donker(maan, .12f), v.donker(maan, .3f), v.h);
    }

    /** Crooked house, bare trees, gravestones, bats and a large moon. */
    private static void spook(Decor.Vel v) {
        int t = Math.round(Kleuren.tint(v.k.basis)), diep = Kleuren.hsv(t, .36f, v.nacht ? .15f : .42f), lijn = Kleuren.hsv(t, .32f, v.nacht ? .22f : .49f);
        v.lucht.vlak(0, 0, v.w, v.grond, diep);
        for (int x = v.doos % 11; x < v.w; x += 11) v.lucht.vlak(x, 0, 1, v.grond, lijn);
        for (int y = v.grond % 11; y < v.grond; y += 11) v.lucht.vlak(0, y, v.w, 1, lijn);
        int mx = v.doos + v.doosB, my = Math.round(v.h * .27f), r = Math.round(v.h * .19f), maan = 0xfffbefc2;
        v.hemel.rond(mx, my, r, maan);
        v.hemel.rond(mx - r / 3, my + r / 4, r / 5.0, 0xffe5d49a);
        v.hemel.rond(mx + r / 2.5, my - r / 4, r / 7.0, 0xffe5d49a);
        v.hemel.rond(mx + r / 5.0, my + r / 2.0, r / 9.0, 0xffe5d49a);
        int zwart = Scene.mix(0xff1d1b33, v.k.basis, .12f), paars = Scene.mix(0xff3d3860, v.k.basis, .2f), licht = 0xffffcf4a;
        String[] vleer = {"1.......1", "11.1.1.11", "111111111", ".1111111.", "..1.1.1.."};
        for (int i = 0; i < 6; i++)
            v.hemel.prent(v.r.nextInt(v.w - 24), 8 + v.r.nextInt(v.h / 3), i % 3 == 0 ? 2 : 1, vleer, '1', zwart);
        v.ver.heuvels(v.grond + 2, 26, 36, v.r.nextDouble() * 6, paars, v.donker(paars, .2f), v.grond + 4);
        // the house
        int x = links(v) - 84, voet = v.grond + 2, b = 60, ho = Math.round(v.h * .30f);
        v.ver.vlak(x, voet - ho, b, ho, zwart);
        v.ver.veelhoek(zwart, x - 6, voet - ho, x + b * .42, voet - ho - 26, x + b + 6, voet - ho);
        v.ver.vlak(x + b - 22, voet - ho - 40, 18, 42, zwart);
        v.ver.veelhoek(zwart, x + b - 26, voet - ho - 40, x + b - 11, voet - ho - 66, x + b, voet - ho - 40);
        v.ver.vlak(x + 8, voet - ho - 28, 7, 18, zwart);
        for (int[] w : new int[][] {{8, 12}, {26, 12}, {44, 12}, {8, 32}, {44, 32}, {b - 16, -32}}) {
            v.ver.vlak(x + w[0], voet - ho + w[1], 7, 10, licht);
            v.ver.vlak(x + w[0] + 3, voet - ho + w[1], 1, 10, zwart);
            v.ver.vlak(x + w[0], voet - ho + w[1] + 5, 7, 1, zwart);
        }
        v.ver.vlak(x + 25, voet - 17, 11, 17, paars);
        v.ver.vlak(x + 33, voet - 9, 2, 2, licht);
        int grond = Scene.mix(0xff4c5570, v.k.basis, .22f);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, grond);
        for (int i = 0; i < 50; i++) v.lucht.vlak(v.r.nextInt(v.w), v.grond + v.r.nextInt(v.h - v.grond), 4, 1, v.donker(grond, .3f));
        int vm = v.grond + 6;
        tak(v.midden, rechts(v) + 34, vm, 8, -Math.PI / 2 + .08, v.h * .22, zwart, 0);
        tak(v.midden, 14, vm, 7, -Math.PI / 2 - .05, v.h * .17, zwart, 0);
        int steen = Scene.mix(0xffa9b2c6, v.k.basis, .15f);
        int[][] graf = {{rechts(v) + 64, 24, 18}, {rechts(v) + 92, 18, 15}, {links(v) - 22, 20, 14}};
        for (int[] g : graf) {
            v.midden.vlak(g[0], vm - g[1], g[2], g[1], steen);
            v.midden.vlak(g[0] + 2, vm - g[1] - 3, g[2] - 4, 3, steen);
            v.midden.vlak(g[0] + g[2] - 4, vm - g[1], 4, g[1], v.donker(steen, .3f));
            v.midden.vlak(g[0] + g[2] / 2 - 1, vm - g[1] + 4, 2, 9, v.donker(steen, .45f));
            v.midden.vlak(g[0] + g[2] / 2 - 4, vm - g[1] + 7, 8, 2, v.donker(steen, .45f));
        }
        // pumpkins in front of an iron fence, with the gate open where the box stands
        int poort = v.doosB / 2 + 5;
        for (int xx = 0; xx < v.w; xx += 11) {
            if (Math.abs(xx - v.doos) < poort)
                continue;
            v.voor.vlak(xx, v.h - 20, 2, 20, zwart);
            v.voor.veelhoek(zwart, xx - 2, v.h - 20, xx + 1, v.h - 26, xx + 4, v.h - 20);
        }
        v.voor.vlak(0, v.h - 15, v.doos - poort, 2, zwart);
        v.voor.vlak(v.doos + poort, v.h - 15, Math.max(0, v.w - v.doos - poort), 2, zwart);
        for (int q = 0; q < 2; q++) {
            int cx = q == 0 ? 34 : Math.max(v.w - 38, v.doos + v.doosB / 2 + 8), cy = v.h - 9, o = 0xfff08a2e;
            v.voor.ovaal(cx, cy, 14, 10, o);
            v.voor.ovaal(cx, cy, 5, 10, Scene.mix(o, 0xffffffff, .25f));
            v.voor.vlak(cx - 1, cy - 14, 3, 5, 0xff4f8f45);
            v.voor.veelhoek(INKT, cx - 8, cy - 1, cx - 5, cy - 6, cx - 2, cy - 1);
            v.voor.veelhoek(INKT, cx + 3, cy - 1, cx + 6, cy - 6, cx + 9, cy - 1);
            v.voor.vlak(cx - 7, cy + 3, 15, 3, INKT);
            v.voor.vlak(cx - 2, cy + 3, 2, 1, o);
        }
    }
    private static void tak(Stip s, double x, double y, int dik, double hoek, double lang, int k, int diep) {
        double x2 = x + Math.cos(hoek) * lang, y2 = y + Math.sin(hoek) * lang;
        s.lijn(x, y, x2, y2, Math.max(1, dik), k);
        if (diep > 4)
            return;
        tak(s, x2, y2, dik * 2 / 3, hoek - .55, lang * .68, k, diep + 1);
        tak(s, x2, y2, dik * 2 / 3, hoek + .48, lang * .62, k, diep + 1);
    }

    /** Ruins, searchlights, sandbags, a radio mast and a helicopter. */
    private static void leger(Decor.Vel v) {
        int beton = v.kl(0xff9aa3ad, .25f), groen = v.kl(0xff6f8155, .15f), zand = v.kl(0xffcdb27c, .1f), donker = v.kl(0xff3b4252, .15f);
        int wolk = v.nacht ? 0xff2a3148 : Scene.mix(v.lucht.v[0], v.k.basis, .22f);
        for (int i = 0; i < 9; i++) v.lucht.rond(v.r.nextInt(v.w), v.grond - 20 - v.r.nextInt(v.h / 4), 14 + v.r.nextInt(16), wolk);
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? v.w / 4 : v.w * 3 / 4;
            v.lucht.veelhoek(v.nacht ? 0xff56607c : 0xfffff2c2, x - 3, v.grond, x + 3, v.grond, x + (q == 0 ? -20 : 62), 0, x + (q == 0 ? -62 : 20), 0);
        }
        int x = -6;
        while (x < v.w) {
            int b = 26 + v.r.nextInt(22), ho = Math.round(v.h * .15f) + v.r.nextInt(Math.round(v.h * .24f)), y = v.grond - ho, k = Scene.mix(beton, v.lucht.v[0], v.r.nextFloat() * .4f);
            v.ver.vlak(x, y, b, ho + 2, k);
            for (int i = 0; i < b; i += 4) {
                int d = v.r.nextInt(12);
                v.ver.vlak(x + i, y - d, 4, d, k);
            }
            v.ver.vlak(x + b - 4, y, 4, ho + 2, v.donker(k, .28f));
            for (int yy = y + 6; yy < v.grond - 7; yy += 10)
                for (int xx = x + 4; xx < x + b - 8; xx += 9)
                    if (v.r.nextInt(5) > 0)
                        v.ver.vlak(xx, yy, 5, 6, v.r.nextInt(6) == 0 ? 0xffffc04a : v.donker(k, .5f));
            x += b + v.r.nextInt(8);
        }
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, zand);
        for (int i = 0; i < 60; i++) v.lucht.vlak(v.r.nextInt(v.w), v.grond + v.r.nextInt(v.h - v.grond), 5, 1, v.donker(zand, .2f));
        int voet = v.grond + 6, ax = links(v) - 40, ho = Math.round(v.h * .52f);
        for (int i = 0; i < ho; i += 10) {
            double w = 10 * (1 - i / (double) ho) + 1, w2 = 10 * (1 - (i + 10) / (double) ho) + 1;
            v.midden.lijn(ax - w, voet - i, ax + w2, voet - i - 10, 1, donker);
            v.midden.lijn(ax + w, voet - i, ax - w2, voet - i - 10, 1, donker);
            v.midden.lijn(ax - w, voet - i, ax - w2, voet - i - 10, 2, donker);
            v.midden.lijn(ax + w, voet - i, ax + w2, voet - i - 10, 2, donker);
        }
        v.midden.vlak(ax - 1, voet - ho - 8, 2, 10, donker);
        v.midden.vlak(ax - 2, voet - ho - 11, 5, 5, 0xffff5a5a);
        // helicopter on a thread
        int hx = rechts(v) + 24, hy = Math.round(v.h * .24f), k = groen;
        v.midden.vlak(hx + 24, hy + 18, 1, v.grond - hy - 14, 0xff8b93ad);
        v.midden.ovaal(hx + 24, hy + 10, 20, 11, k);
        v.midden.ovaal(hx + 13, hy + 8, 9, 7, v.nacht ? 0xff34456f : 0xffbfe6ff);
        v.midden.vlak(hx + 40, hy + 5, 32, 5, k);
        v.midden.veelhoek(k, hx + 66, hy + 8, hx + 74, hy - 7, hx + 79, hy - 7, hx + 75, hy + 9);
        v.midden.vlak(hx + 23, hy - 6, 3, 6, donker);
        v.midden.vlak(hx - 10, hy - 8, 68, 2, donker);
        v.midden.vlak(hx + 8, hy + 22, 34, 2, donker);
        v.midden.vlak(hx + 14, hy + 18, 2, 5, donker);
        v.midden.vlak(hx + 33, hy + 18, 2, 5, donker);
        // sandbags and crates
        int sx = rechts(v) + 14;
        for (int r = 0; r < 3; r++)
            for (int i = 0; i < 4 - r; i++) {
                v.midden.ovaal(sx + 12 + i * 19 + r * 9, voet - 5 - r * 8, 10, 5, i % 2 == 0 ? zand : v.donker(zand, .12f));
                v.midden.vlak(sx + 6 + i * 19 + r * 9, voet - 3 - r * 8, 12, 1, v.donker(zand, .35f));
            }
        for (int q = 0; q < 3; q++) {
            int s = 24, cx = q == 0 ? 10 : q == 1 ? 38 : 24, cy = v.h - (q == 2 ? 2 * s : s);
            v.voor.vlak(cx, cy, s, s, groen);
            v.voor.vlak(cx, cy, s, 2, v.lichter(groen, .35f));
            v.voor.vlak(cx + s - 4, cy, 4, s, v.donker(groen, .3f));
            v.voor.lijn(cx + 3, cy + 4, cx + s - 6, cy + s - 4, 2, v.donker(groen, .3f));
            v.voor.vlak(cx + 8, cy + 9, 7, 6, v.kl(v.k.fel, 0));
        }
        for (int xx = v.w - 90; xx < v.w; xx += 18) {
            v.voor.lijn(xx, v.h, xx + 14, v.h - 20, 3, donker);
            v.voor.lijn(xx + 14, v.h, xx, v.h - 20, 3, donker);
        }
        v.voor.vlak(v.w - 96, v.h - 11, 96, 2, v.kl(0xffc9d2df));
    }

    private static void toren(Stip s, Decor.Vel v, int x, int voet, int b, int ho, int steen, int dak) {
        int d = v.donker(steen, .26f);
        s.vlak(x, voet - ho, b, ho, steen);
        s.vlak(x + b - b / 4, voet - ho, b / 4, ho, d);
        s.vlak(x - 3, voet - ho - 5, b + 6, 7, steen);
        s.vlak(x + b - b / 4, voet - ho - 5, b / 4 + 3, 7, d);
        for (int i = 0; i < 4; i++) s.vlak(x - 3 + i * (b + 6) / 4, voet - ho - 9, (b + 6) / 8 + 1, 4, i == 3 ? d : steen);
        s.veelhoek(dak, x - 1, voet - ho - 8, x + b / 2.0, voet - ho - 8 - b * 1.3, x + b + 1, voet - ho - 8);
        s.veelhoek(v.donker(dak, .28f), x + b / 2.0, voet - ho - 8 - b * 1.3, x + b + 1, voet - ho - 8, x + b * .62, voet - ho - 8);
        int vt = (int) (voet - ho - 8 - b * 1.3);
        s.vlak(x + b / 2, vt - 9, 1, 10, INKT);
        s.veelhoek(v.kl(v.k.fel, 0), x + b / 2 + 1, vt - 9, x + b / 2 + 11, vt - 6, x + b / 2 + 1, vt - 2);
        s.vlak(x + b / 2 - 2, voet - ho + 9, 4, 8, v.nacht ? 0xffffe27a : INKT);
        for (int i = 0; i < ho / 9; i++) s.vlak(x + 3 + i * 7 % Math.max(4, b - 9), voet - ho + 22 + i * 8, 5, 2, d);
    }
    /** Castle on a hill, banners, a dragon and a path of stones. */
    private static void kasteel(Decor.Vel v) {
        Decor.zon(v, v.w - v.w / 6, v.h / 4, v.h / 10, false);
        Decor.wolk(v, v.w / 3 - 20, v.h / 9, 36);
        Decor.wolk(v, v.w - 96, v.h / 12, 28);
        int steen = v.kl(0xffc7cbd8, .2f), dak = v.kl(v.k.basis, 0), dak2 = v.kl(v.k.tweede, 0), g = v.kl(0xff62b663), g2 = v.kl(0xff3f8f52), wit = v.kl(WIT, .02f);
        v.ver.heuvels(v.grond, 40, 40, 2.2, v.lichter(g, .22f), g, v.grond + 3);
        int voet = v.grond + 1, l = links(v) - 72;
        toren(v.ver, v, l, voet, 24, Math.round(v.h * .32f), steen, dak);
        toren(v.ver, v, v.doos - 14, voet, 30, Math.round(v.h * .46f), steen, dak2);
        toren(v.ver, v, rechts(v) + 34, voet, 24, Math.round(v.h * .36f), steen, dak);
        int my = voet - Math.round(v.h * .20f);
        v.ver.vlak(l + 22, my, rechts(v) + 38 - l - 22, voet - my, steen);
        for (int x = l + 24; x < rechts(v) + 34; x += 10) v.ver.vlak(x, my - 5, 6, 5, steen);
        for (int i = 0; i < 26; i++) v.ver.vlak(l + 26 + v.r.nextInt(rechts(v) + 4 - l), my + 5 + i % 5 * 7, 6, 2, v.donker(steen, .2f));
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, g);
        for (int i = 0; i < 26; i++) {
            double q = i / 26.0;
            int y = v.grond + 4 + (int) (q * (v.h - v.grond)), s = 6 + (int) (q * 13);
            v.lucht.ovaal(v.doos + Math.sin(i * 2.4) * (12 + q * 34), y, s, 2 + q * 3, v.kl(0xffd8d3c2));
            v.lucht.vlak(v.r.nextInt(v.w), y, 3, 1, g2);
        }
        int vm = v.grond + 6;
        // banners
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? links(v) - 30 : rechts(v) + 14, k = q == 0 ? dak2 : dak, top = vm - Math.round(v.h * .46f);
            v.midden.vlak(x, top - 4, 3, vm - top + 4, v.kl(HOUT));
            v.midden.vlak(x - 1, top - 6, 5, 4, 0xffffc62e);
            v.midden.veelhoek(k, x + 3, top, x + 21, top, x + 21, top + 40, x + 12, top + 32, x + 3, top + 40);
            v.midden.vlak(x + 9, top + 9, 6, 12, wit);
            v.midden.vlak(x + 6, top + 12, 12, 4, wit);
        }
        for (int i = 0; i < 4; i++) {
            int x = i < 2 ? 12 + i * 30 : v.w - 18 - (i - 2) * 32;
            Decor.boom(v.midden, v, x, vm, 38 + i * 5 % 12, 0xff3f8f52);
        }
        // little dragon on the right
        int dx = rechts(v) + 52, dy = Math.round(v.h * .30f), dk = v.kl(v.k.fel, .0f), dd = v.donker(dk, .3f);
        v.hemel.vlak(dx + 18, 0, 1, dy + 8, 0xff8b93ad);
        v.hemel.prent(dx, dy, 2, new String[] {
                "..........22......", ".........222....1.", "....2...2222...111", "...222.22222..1w11", "..222222222..11111", ".2222222211111111.",
                "22..22211111111..1", "......1111111.....", ".....1111..11.....", "1...111....1......", "11.111............", ".1111............."},
                '1', dk, '2', dd, 'w', 0xffffffff);
        Decor.gras(v, 0xff62b663);
        v.voor.vlak(18, v.h - 34, 4, 26, 0xffc9d2df);
        v.voor.vlak(21, v.h - 34, 1, 26, 0xff8b93ad);
        v.voor.vlak(12, v.h - 40, 16, 4, 0xffffc62e);
        v.voor.vlak(18, v.h - 49, 4, 10, v.kl(HOUT));
        v.voor.ovaal(20, v.h - 4, 17, 8, steen);
    }

    /** Curtains, spotlights, speakers and a drum kit. */
    private static void podium(Decor.Vel v) {
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0), f = v.kl(v.k.fel, 0), hout = v.kl(0xffd59a5c, .1f);
        int[] lamp = {f, b, v.lichter(a, .3f), 0xffffd95a};
        for (int i = 0; i < 4; i++) {
            int x = v.w * (i * 2 + 1) / 8, naar = v.doos + (i - 1) * 40 - 20;
            v.lucht.veelhoek(Scene.mix(lamp[i], v.lucht.v[0], .55f), x - 4, 14, x + 4, 14, naar + 34, v.grond, naar - 34, v.grond);
            v.hemel.vlak(x - 7, 8, 14, 12, INKT);
            v.hemel.vlak(x - 5, 18, 10, 4, lamp[i]);
        }
        v.hemel.vlak(0, 4, v.w, 5, v.kl(0xff6c7690));
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, hout);
        for (int y = v.grond + 4, q = 0; y < v.h; y += 5 + q++) v.lucht.vlak(0, y, v.w, 1, v.donker(hout, .25f));
        for (int q = 0; q < 2; q++)
            for (int i = 0; i < 6; i++) {
                int b0 = 12, x = q == 0 ? i * b0 - 4 : v.w - (i + 1) * b0 + 4, lang = v.grond + 2 - i * i * 3;
                v.ver.vlak(x, 0, b0, lang, i % 2 == 0 ? a : v.donker(a, .25f));
                v.ver.vlak(x + 2, 0, 2, lang, v.lichter(a, .25f));
            }
        // neon notes
        String[] noot = {"..111111", "..111111", "..1....1", "..1....1", "..1....1", "111..111", "111..111", ".1....1."};
        v.ver.prent(links(v) - 32, Math.round(v.h * .26f), 3, noot, '1', f);
        v.ver.prent(rechts(v) + 12, Math.round(v.h * .20f), 3, noot, '1', b);
        int voet = v.grond + 6;
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? links(v) - 74 : rechts(v) + 38, ho = Math.round(v.h * .34f);
            v.midden.vlak(x, voet - ho, 36, ho, INKT);
            v.midden.vlak(x + 31, voet - ho, 5, ho, 0xff0f1326);
            v.midden.rond(x + 16, voet - ho + 13, 8, 0xff5b6280);
            v.midden.rond(x + 16, voet - ho + 13, 4, 0xffc9d2df);
            v.midden.rond(x + 16, voet - 19, 13, 0xff5b6280);
            v.midden.rond(x + 16, voet - 19, 9, 0xff363d58);
            v.midden.rond(x + 16, voet - 19, 4, f);
        }
        // crowd
        int[] volk = {v.donker(a, .45f), v.donker(b, .45f), INKT};
        for (int x = 4, i = 0; x < v.w; x += 17, i++) {
            boolean voorDoos = Math.abs(x - v.doos) < v.doosB / 2 + 12;
            int k = volk[i % 3], y = v.h - (voorDoos ? 4 : 9 + v.r.nextInt(5));
            v.voor.rond(x, y, 6, k);
            v.voor.vlak(x - 7, y + 6, 15, 14, k);
            if (i % 2 == 0 && !voorDoos) {
                v.voor.vlak(x - 9, y - 12, 3, 20, k);
                v.voor.vlak(x + 7, y - 14, 3, 22, k);
            }
        }
    }

    /** Wooden gate, lanterns, a dojo floor and a gong. */
    private static void arena(Decor.Vel v) {
        int rood = v.kl(0xffd2453c, .25f), rd = v.donker(rood, .3f), hout = v.kl(0xffc98f5a, .1f), wit = v.kl(WIT, .02f), f = v.kl(v.k.fel, 0), b = v.kl(v.k.tweede, 0);
        Decor.zon(v, v.doos, Math.round(v.grond * .50f), Math.round(v.h * .30f), true);
        int berg = v.lichter(v.kl(v.k.basis, 0), .42f);
        v.ver.veelhoek(berg, -10, v.grond + 2, v.w * .22, v.grond - v.h * .34, v.w * .27, v.grond - v.h * .34, v.w * .55, v.grond + 2);
        v.ver.veelhoek(v.kl(0xffffffff, .04f), v.w * .165, v.grond - v.h * .26, v.w * .22, v.grond - v.h * .34, v.w * .27, v.grond - v.h * .34, v.w * .33, v.grond - v.h * .26,
                v.w * .28, v.grond - v.h * .23, v.w * .24, v.grond - v.h * .27, v.w * .20, v.grond - v.h * .23);
        v.ver.veelhoek(v.donker(berg, .12f), v.w * .5, v.grond + 2, v.w * .82, v.grond - v.h * .24, v.w * 1.1, v.grond + 2);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, hout);
        for (int i = -16; i <= 16; i++) v.lucht.lijn(v.doos + i * v.w * .035, v.grond, v.doos + i * v.w * .115, v.h, 1, v.donker(hout, .25f));
        v.lucht.ovaal(v.doos, v.grond + (v.h - v.grond) * .55, v.doosB * 1.2, (v.h - v.grond) * .4, wit);
        v.lucht.ovaal(v.doos, v.grond + (v.h - v.grond) * .55, v.doosB * 1.2 - 4, (v.h - v.grond) * .4 - 2, v.lichter(hout, .25f));
        // gate
        int voet = v.grond + 5, l = links(v) - 34, r = rechts(v) + 26, top = Math.round(v.h * .12f);
        for (int x : new int[] {l, r}) {
            v.midden.vlak(x, top + 10, 9, voet - top - 10, rood);
            v.midden.vlak(x + 6, top + 10, 3, voet - top - 10, rd);
            v.midden.vlak(x - 2, voet - 8, 13, 8, INKT);
        }
        v.midden.vlak(l - 8, top + 24, r - l + 25, 6, rood);
        v.midden.vlak(l - 8, top + 29, r - l + 25, 2, rd);
        v.midden.veelhoek(INKT, l - 24, top - 4, l - 12, top + 2, r + 21, top + 2, r + 33, top - 4, r + 27, top + 9, l - 18, top + 9);
        v.midden.vlak(l - 14, top + 8, r - l + 37, 5, rood);
        v.midden.vlak(v.doos - 9, top + 12, 18, 14, INKT);
        v.midden.vlak(v.doos - 6, top + 15, 12, 8, 0xffffc62e);
        // lanterns
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? l - 30 : r + 40, y = Math.round(v.h * .34f), k = q == 0 ? f : b;
            v.midden.vlak(x + 9, y - 30, 2, voet - y + 30, v.kl(HOUT));
            v.midden.vlak(x - 6, y - 30, 17, 2, v.kl(HOUT));
            v.midden.vlak(x - 5, y - 29, 1, 9, INKT);
            v.midden.ovaal(x - 5, y - 8, 10, 12, k);
            for (int i = 0; i < 4; i++) v.midden.vlak(x - 14, y - 16 + i * 5, 19, 1, v.donker(k, .25f));
            v.midden.vlak(x - 10, y - 21, 11, 2, INKT);
            v.midden.vlak(x - 10, y + 4, 11, 2, INKT);
            v.midden.vlak(x - 5, y + 6, 1, 7, 0xffffc62e);
        }
        // bamboo in front
        int g = v.kl(0xff63b35a), g2 = v.kl(0xff3f8f4a);
        for (int i = 0; i < 6; i++) {
            int x = i < 3 ? 6 + i * 13 : v.w - 14 - (i - 3) * 13, ho = Math.round(v.h * (.44f - i % 3 * .11f));
            for (int y = 0; y < ho; y += 16) {
                v.voor.vlak(x, v.h - y - 15, 6, 15, i % 2 == 0 ? g : g2);
                v.voor.vlak(x - 1, v.h - y - 16, 8, 2, v.lichter(g, .4f));
            }
            v.voor.veelhoek(g2, x + 3, v.h - ho + 6, x + 22, v.h - ho - 3, x + 12, v.h - ho + 9);
            v.voor.veelhoek(g, x + 3, v.h - ho + 14, x - 16, v.h - ho + 6, x - 6, v.h - ho + 17);
        }
    }

    /** Toy blocks, dice, cards and a chess piece. */
    private static void blokken(Decor.Vel v) {
        int[] k = {v.kl(v.k.basis, 0), v.kl(v.k.tweede, 0), v.kl(v.k.fel, 0), v.kl(0xffffc62e, .05f), v.kl(0xff4fc78e, .05f), v.kl(0xff5cb4ff, .05f)};
        Decor.wolk(v, v.w / 9, v.h / 8, 34);
        Decor.wolk(v, v.w - 64, v.h / 7, 38);
        int s = 12;
        int[][][] vorm = {{{0, 0}, {1, 0}, {2, 0}, {1, 1}}, {{0, 0}, {0, 1}, {0, 2}, {1, 2}}, {{0, 0}, {1, 0}, {1, 1}, {2, 1}}, {{0, 0}, {1, 0}, {0, 1}, {1, 1}}, {{0, 0}, {1, 0}, {2, 0}, {3, 0}}};
        for (int i = 0; i < 5; i++) {
            int x = 10 + i * v.w / 5 + v.r.nextInt(12), y = 18 + v.r.nextInt(v.h / 4);
            v.hemel.vlak(x + s, 0, 1, y, 0xff8b93ad);
            for (int[] p : vorm[i]) blok(v.hemel, v, x + p[0] * s, y + p[1] * s, s, k[i]);
        }
        // wall of blocks behind the box
        int kol = v.w / 16 + 1;
        for (int c = 0; c < kol; c++) {
            int ho = 2 + v.r.nextInt(4) + (Math.abs(c * 16 - v.doos) < v.doosB / 2 ? 2 : 0);
            for (int i = 0; i < ho; i++) blok(v.ver, v, c * 16, v.grond + 2 - (i + 1) * 16, 16, k[(c * 5 + i * 3 + v.r.nextInt(2)) % k.length]);
        }
        int voet = v.grond + 6, l = links(v), r = rechts(v), wit = v.kl(WIT, 0);
        // playing cards on the left
        for (int i = 0; i < 3; i++) {
            double h = -.28 + i * .24, cx = l - 40, cy = voet + 6, b = 15, ho = 58;
            double[] p = new double[8];
            double[][] hoek = {{-b, -ho}, {b, -ho}, {b, 0}, {-b, 0}};
            for (int q = 0; q < 4; q++) {
                p[q * 2] = cx + hoek[q][0] * Math.cos(h) - hoek[q][1] * Math.sin(h) + i * 6 - 6;
                p[q * 2 + 1] = cy + hoek[q][0] * Math.sin(h) + hoek[q][1] * Math.cos(h);
            }
            v.midden.veelhoek(i == 1 ? v.donker(wit, .12f) : wit, p);
            v.midden.rond((p[0] + p[2] + p[4] + p[6]) / 4, (p[1] + p[3] + p[5] + p[7]) / 4, 6, i % 2 == 0 ? 0xffe2453c : INKT);
        }
        // chess piece on the right
        int cx = r + 40, donker = v.donker(k[0], .15f);
        v.midden.vlak(cx - 15, voet - 7, 30, 7, donker);
        v.midden.veelhoek(k[0], cx - 11, voet - 7, cx - 5, voet - 34, cx + 5, voet - 34, cx + 11, voet - 7);
        v.midden.rond(cx, voet - 42, 10, k[0]);
        v.midden.vlak(cx - 9, voet - 35, 18, 3, donker);
        v.midden.rond(cx + 3, voet - 40, 6, donker);
        // dice in front
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? 20 : Math.max(v.w - 58, v.doos + v.doosB / 2 - 2), y = v.h - 34, m = 30, kl = q == 0 ? k[2] : wit, oog = q == 0 ? wit : INKT;
            v.voor.vlak(x, y + 6, m, m, kl);
            v.voor.veelhoek(v.lichter(kl, .4f), x, y + 6, x + 7, y - 1, x + m + 7, y - 1, x + m, y + 6);
            v.voor.veelhoek(v.donker(kl, .28f), x + m, y + 6, x + m + 7, y - 1, x + m + 7, y + m, x + m, y + m + 6);
            for (int[] o : q == 0 ? new int[][] {{0, 0}, {2, 0}, {1, 1}, {0, 2}, {2, 2}} : new int[][] {{0, 0}, {1, 1}, {2, 2}})
                v.voor.vlak(x + 5 + o[0] * 8, y + 11 + o[1] * 8, 5, 5, oog);
        }
    }
    private static void blok(Stip s, Decor.Vel v, int x, int y, int m, int k) {
        s.vlak(x, y, m, m, k);
        s.vlak(x, y, m, 2, v.lichter(k, .45f));
        s.vlak(x, y, 2, m, v.lichter(k, .3f));
        s.vlak(x + m - 2, y, 2, m, v.donker(k, .32f));
        s.vlak(x, y + m - 2, m, 2, v.donker(k, .32f));
    }

    /** A folded map with pins, a compass and little buildings. */
    private static void kaart(Decor.Vel v) {
        Decor.wolk(v, v.w / 8, v.h / 9, 36);
        Decor.wolk(v, v.w - 74, v.h / 7, 42);
        int g = v.kl(0xff86c77a, .15f), g2 = v.kl(0xff5da866, .15f), water = v.kl(0xff6cc4ee, .15f), zand = v.kl(0xfff3dfab, .1f), rood = v.kl(v.k.fel, 0), a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0);
        // the map stands up in four folded panels
        int l = Math.max(12, links(v) - 96), r = Math.min(v.w - 12, rechts(v) + 96), top = Math.round(v.h * .22f), voet = v.grond + 2, n = 6;
        for (int i = 0; i < n; i++) {
            double x0 = l + (r - l) * i / (double) n, x1 = l + (r - l) * (i + 1) / (double) n, d0 = i % 2 == 0 ? 0 : 9, d1 = i % 2 == 0 ? 9 : 0;
            v.ver.veelhoek(i % 2 == 0 ? zand : v.donker(zand, .1f), x0, top + d0, x1, top + d1, x1, voet, x0, voet);
        }
        for (int i = 0; i < 9; i++) {
            int x = l + 16 + v.kies(0, r - l - 40), y = top + 22 + v.r.nextInt(Math.max(8, voet - top - 40));
            v.ver.ovaal(x, y, 12 + v.r.nextInt(12), 6 + v.r.nextInt(6), i % 3 == 0 ? water : i % 3 == 1 ? g : v.donker(g, .12f));
        }
        double px = l + 14, py = voet - 16;
        for (int i = 0; i < 26; i++) {
            double x = l + 14 + (r - l - 28) * i / 25.0, y = voet - 16 - (voet - top - 44) * (.5 - .5 * Math.cos(i / 25.0 * Math.PI)) + Math.sin(i * .8) * 7;
            if (i % 2 == 1)
                v.ver.lijn(px, py, x, y, 2, rood);
            px = x;
            py = y;
        }
        v.ver.lijn(px - 5, py - 5, px + 5, py + 5, 3, rood);
        v.ver.lijn(px + 5, py - 5, px - 5, py + 5, 3, rood);
        v.lucht.vlak(0, v.grond, v.w, v.h - v.grond, g);
        for (int i = -20; i <= 20; i++) v.lucht.lijn(v.doos + i * v.w * .035, v.grond, v.doos + i * v.w * .115, v.h, 1, g2);
        for (double q = .1; q < 1; q *= 1.5) v.lucht.vlak(0, v.grond + (int) (q * (v.h - v.grond)), v.w, 1, g2);
        int vm = v.grond + 6;
        // little settlement
        for (int i = 0; i < 5; i++) {
            int x = i < 3 ? links(v) - 26 - i * 28 : rechts(v) + 12 + (i - 3) * 30, ho = 16 + i * 7 % 15, k = i % 2 == 0 ? a : b, muur = v.kl(0xfff1e6d2);
            v.midden.vlak(x, vm - ho, 20, ho, muur);
            v.midden.vlak(x + 15, vm - ho, 5, ho, v.donker(muur, .22f));
            v.midden.veelhoek(k, x - 3, vm - ho, x + 10, vm - ho - 13, x + 23, vm - ho);
            v.midden.veelhoek(v.donker(k, .28f), x + 10, vm - ho - 13, x + 23, vm - ho, x + 14, vm - ho);
            v.midden.vlak(x + 5, vm - 9, 6, 9, v.kl(HOUT));
        }
        // flag for the finish and a compass in front
        int fx = rechts(v) + 76;
        v.midden.vlak(fx, vm - 66, 3, 66, v.kl(0xff6c7690));
        for (int y = 0; y < 5; y++)
            for (int x = 0; x < 7; x++) v.midden.vlak(fx + 3 + x * 4, vm - 66 + y * 4, 4, 4, (x + y) % 2 == 0 ? INKT : 0xffffffff);
        int cx = 36, cy = v.h - 20;
        v.voor.rond(cx, cy, 19, v.kl(0xffe0a93a, .05f));
        v.voor.rond(cx, cy, 15, v.kl(WIT, 0));
        v.voor.veelhoek(0xffe2453c, cx - 4, cy, cx, cy - 13, cx + 4, cy);
        v.voor.veelhoek(INKT, cx - 4, cy, cx, cy + 13, cx + 4, cy);
        v.voor.vlak(cx - 14, cy, 3, 1, INKT);
        v.voor.vlak(cx + 11, cy, 3, 1, INKT);
        for (int q = 0; q < 2; q++) {
            int x = q == 0 ? v.doos + v.doosB / 2 + 15 : v.doos - v.doosB / 2 - 13, y = v.h - 24 - q * 6, k = q == 0 ? rood : a;
            v.voor.rond(x, y, 9, k);
            v.voor.rond(x - 2, y - 2, 3, 0xffffffff);
            v.voor.veelhoek(k, x - 7, y + 4, x + 7, y + 4, x, v.h);
        }
    }
}
