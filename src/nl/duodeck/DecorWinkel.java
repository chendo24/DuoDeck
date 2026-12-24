package nl.duodeck;

/**
 * The shop itself, cut out of paper: an awning, walls full of boxes and a counter. Any game fits here,
 * whatever it is about. The colours come from its cover or its console and the title rolls the dice,
 * so a library of hundreds of files gets a page of its own for every one of them.
 */
final class DecorWinkel {
    private DecorWinkel() {}

    static void winkel(Decor.Vel v) {
        int doek = v.kl(v.k.basis, 0), wit = v.kl(0xfffdfbf4, .04f), hout = v.kl(0xffc98f56, .08f);
        int[] kleur = {doek, v.kl(v.k.tweede, 0), v.kl(v.k.fel, 0), v.kl(0xffffc62e, .1f), v.kl(0xff57b85c, .1f), v.kl(0xff4f7fe0, .1f),
                v.kl(0xffe8604c, .1f)};
        int l = v.doos - v.doosB / 2, r = v.doos + v.doosB / 2;

        // the wall: three rulers with everything that is for sale
        int hoog = Math.max(13, Math.round(v.h * .125f)), stap = Math.max(hoog + 9, Math.round((v.grond - v.h * .13f) / 3.05f));
        for (int i = 0; i < 3; i++) {
            int y = v.grond - 7 - (2 - i) * stap;
            rij(v, y, hoog, kleur);
            int plank = ver(v, hout, .30f);
            v.ver.vlak(0, y, v.w, 4, plank);
            v.ver.vlak(0, y + 3, v.w, 1, v.donker(plank, .3f));
            for (int x = 3; x < v.w; x += 5) v.ver.vlak(x, y, 1, x % 25 == 3 ? 3 : 2, v.donker(plank, .32f));
        }
        v.ver.vlak(0, v.grond - 3, v.w, 5, ver(v, v.donker(hout, .15f), .18f));

        // the awning and a lamp on a thread
        int rand = Math.max(9, Math.round(v.h * .085f)), baan = 11, begin = -(v.r.nextInt(2) * baan);
        for (int x = begin, i = 0; x < v.w; x += baan, i++) {
            int k = i % 2 == 0 ? doek : wit;
            v.hemel.vlak(x, 0, baan, rand, k);
            v.hemel.ovaal(x + baan / 2.0 - .5, rand, baan / 2.0, 5, k);
            v.hemel.vlak(x, rand - 1, baan, 1, v.donker(k, .16f));
            v.hemel.vlak(x + baan - 1, 0, 1, rand, v.donker(k, .1f));
        }
        lamp(v, Math.min(v.w - Decor.RUIM - 9, r + Math.max(18, v.doosB / 4)), rand + Math.round(v.h * .08f), kleur[1]);

        // left of the box the counter, right of it a basket with bargains
        int voet = v.grond + 9, bank = Math.min(92, Math.max(46, l - Decor.RUIM - 6)), bx = l - 7 - bank, bh = Math.max(20, Math.round(v.h * .19f));
        toonbank(v, bx, voet, bank, bh, hout, doek, wit);
        int op = voet - bh - 4;
        kassa(v, bx + bank - 29, op, kleur[1]);
        switch (v.r.nextInt(3)) {
            case 0:
                stapel(v, bx + 7, op, kleur);
                break;
            case 1:
                potloden(v, bx + 11, op, kleur);
                break;
            default:
                plant(v, bx + 13, op, kleur[2]);
        }
        mand(v, r + 9, voet + 3, kleur, hout);
        if (r + 60 < v.w - Decor.RUIM)
            stapel(v, r + 46, voet + 1, kleur);

        // the threshold
        int y = v.h - 6;
        v.voor.vlak(0, y, v.w, 6, hout);
        v.voor.vlak(0, y, v.w, 1, v.lichter(hout, .4f));
        for (int x = 4; x < v.w; x += 23) v.voor.vlak(x + v.r.nextInt(5), y + 2, 9, 1, v.donker(hout, .22f));
        plant(v.voor, v, v.w - Decor.RUIM - 7, y + 1, Math.round(v.h * .15f), kleur[1]);
    }
    /** A colour as seen at the back of the shop: paler, so the labels in front stay easy to read. */
    private static int ver(Decor.Vel v, int k, float hoeveel) {
        return Scene.mix(k, v.lucht.v[0], hoeveel);
    }
    private static void rij(Decor.Vel v, int y, int hoog, int[] kleur) {
        int x = 2 + v.r.nextInt(6);
        while (x < v.w) {
            int k = ver(v, kleur[v.r.nextInt(kleur.length)], .42f), d = v.donker(k, .24f), li = ver(v, v.kl(0xfffdfbf4, .04f), .15f);
            switch (v.r.nextInt(6)) {
                case 0:
                case 1: // a box facing the customer
                    int b = Math.round(hoog * .72f);
                    v.ver.vlak(x, y - hoog, b, hoog, k);
                    v.ver.vlak(x + b, y - hoog + 1, 2, hoog - 1, d);
                    v.ver.vlak(x + 2, y - hoog + 4, b - 4, hoog - 7, li);
                    if (v.r.nextBoolean())
                        v.ver.rond(x + b / 2.0 - .5, y - hoog / 2.0, b * .2, d);
                    else
                        v.ver.vlak(x + 3, y - hoog / 2 - 1, b - 6, 3, d);
                    x += b + 5;
                    break;
                case 2:
                case 3:
                case 4: // a few on their side
                    int n = 3 + v.r.nextInt(5);
                    for (int i = 0; i < n; i++, x += 4) {
                        int q = ver(v, kleur[v.r.nextInt(kleur.length)], .42f), h = hoog - v.r.nextInt(3);
                        v.ver.vlak(x, y - h, 4, h, q);
                        v.ver.vlak(x + 3, y - h, 1, h, v.donker(q, .28f));
                        v.ver.vlak(x + 1, y - h + 3, 1, 4, li);
                    }
                    x += 5;
                    break;
                default: // a flat pile
                    for (int i = 0; i < 3; i++) {
                        int q = ver(v, kleur[v.r.nextInt(kleur.length)], .42f);
                        v.ver.vlak(x + i, y - 4 * (i + 1), 15 - i * 2, 4, q);
                        v.ver.vlak(x + i, y - 4 * (i + 1) + 3, 15 - i * 2, 1, v.donker(q, .28f));
                    }
                    x += 20;
            }
            if (v.r.nextInt(4) == 0)
                x += 7;
        }
    }
    private static void lamp(Decor.Vel v, int x, int y, int k) {
        v.hemel.vlak(x, 0, 1, y, v.donker(k, .5f));
        v.hemel.veelhoek(k, x - 3, y, x + 4, y, x + 9, y + 8, x - 8, y + 8);
        v.hemel.vlak(x - 8, y + 7, 17, 1, v.donker(k, .3f));
        v.hemel.vlak(x - 3, y + 8, 7, 2, v.nacht ? 0xffffe27a : 0xfffff0a8);
    }
    private static void toonbank(Decor.Vel v, int x, int voet, int b, int h, int hout, int doek, int wit) {
        int d = v.donker(hout, .28f);
        v.midden.vlak(x, voet - h, b, h, hout);
        for (int i = x + 5; i + 9 < x + b; i += 12) {
            v.midden.vlak(i, voet - h + 5, 9, h - 9, v.donker(hout, .12f));
            v.midden.vlak(i, voet - h + 5, 9, 1, d);
            v.midden.vlak(i, voet - h + 5, 1, h - 9, d);
        }
        v.midden.vlak(x - 3, voet - h - 4, b + 6, 4, v.lichter(hout, .25f));
        v.midden.vlak(x - 3, voet - h - 1, b + 6, 1, d);
        v.midden.vlak(x, voet - 2, b, 2, d);
        for (int i = x; i < x + b; i += 6) v.midden.vlak(i, voet - h, Math.min(3, x + b - i), 2, (i - x) / 6 % 2 == 0 ? doek : wit);
    }
    private static void kassa(Decor.Vel v, int x, int voet, int k) {
        int d = v.donker(k, .3f);
        v.midden.vlak(x, voet - 5, 24, 5, d);
        v.midden.vlak(x + 9, voet - 4, 6, 1, v.lichter(k, .4f));
        v.midden.veelhoek(k, x + 1, voet - 5, x + 5, voet - 14, x + 23, voet - 14, x + 23, voet - 5);
        for (int i = 0; i < 4; i++)
            for (int j = 0; j < 2; j++) v.midden.vlak(x + 7 + i * 4, voet - 11 + j * 3, 2, 2, 0xfffdfbf4);
        v.midden.vlak(x + 12, voet - 18, 3, 4, d);
        v.midden.vlak(x + 6, voet - 25, 16, 8, d);
        v.midden.vlak(x + 8, voet - 23, 12, 4, v.nacht ? 0xff9dffb0 : 0xffc8f7d0);
    }
    private static void stapel(Decor.Vel v, int x, int voet, int[] kleur) {
        for (int i = 0, y = voet; i < 4; i++, y -= 5) {
            int k = kleur[v.r.nextInt(kleur.length)], q = x + v.r.nextInt(4);
            v.midden.vlak(q, y - 5, 19, 5, k);
            v.midden.vlak(q, y - 1, 19, 1, v.donker(k, .3f));
            v.midden.vlak(q + 3, y - 4, 7, 2, v.kl(0xfffdfbf4, .04f));
        }
    }
    private static void potloden(Decor.Vel v, int x, int voet, int[] kleur) {
        for (int i = 0; i < 4; i++) {
            int k = kleur[(i + 1) % kleur.length], h = 17 + (i * 5) % 8, q = x + 1 + i * 4;
            v.midden.vlak(q, voet - h, 3, h, k);
            v.midden.vlak(q + 2, voet - h, 1, h, v.donker(k, .3f));
            v.midden.vlak(q, voet - h - 2, 3, 2, v.kl(0xfff3c78c, .05f));
            v.midden.zet(q + 1, voet - h - 3, v.donker(k, .4f));
        }
        int pot = v.kl(0xfffdfbf4, .04f);
        v.midden.vlak(x - 1, voet - 11, 18, 11, pot);
        v.midden.vlak(x + 14, voet - 11, 3, 11, v.donker(pot, .18f));
        v.midden.vlak(x - 1, voet - 7, 18, 3, kleur[0]);
    }
    private static void plant(Decor.Vel v, int x, int voet, int pot) {
        plant(v.midden, v, x, voet, 24, pot);
    }
    private static void plant(Stip s, Decor.Vel v, int x, int voet, int h, int pot) {
        int blad = v.kl(0xff3fae62, .06f), d = v.donker(blad, .28f), p = Math.max(5, h / 3);
        for (int i = -2; i <= 2; i++) {
            int tx = x + i * h / 4, ty = voet - h + Math.abs(i) * h / 7;
            s.veelhoek(i % 2 == 0 ? blad : d, x - 2, voet - p, x + 2, voet - p, tx + 2, ty + 3, tx, ty, tx - 3, ty + 4);
        }
        s.veelhoek(pot, x - p + 1, voet - p, x + p, voet - p, x + p - 2, voet, x - p + 3, voet);
        s.vlak(x - p, voet - p - 1, p * 2, 2, v.donker(pot, .22f));
    }
    /** Boxes standing up in a basket. */
    private static void mand(Decor.Vel v, int x, int voet, int[] kleur, int hout) {
        for (int i = 0; i < 5; i++) {
            int k = kleur[(i * 3 + 1) % kleur.length], h = 24 + v.r.nextInt(6), q = x + 2 + i * 6;
            v.midden.vlak(q, voet - h, 5, h - 4, k);
            v.midden.vlak(q + 4, voet - h, 1, h - 4, v.donker(k, .3f));
            v.midden.vlak(q + 1, voet - h + 2, 2, 4, v.kl(0xfffdfbf4, .04f));
        }
        int d = v.donker(hout, .3f);
        v.midden.vlak(x, voet - 15, 34, 15, hout);
        for (int j = 0; j < 3; j++)
            for (int i = 0; i < 34; i += 4) v.midden.vlak(x + (i + j * 2) % 34, voet - 13 + j * 4, 2, 3, d);
        v.midden.vlak(x - 1, voet - 16, 36, 2, v.lichter(hout, .25f));
    }
}
