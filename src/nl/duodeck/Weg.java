package nl.duodeck;

import android.graphics.*;
import android.util.LruCache;

/**
 * The road that is drawn while you wait. A pencil keeps just ahead of Dop and turns the dotted plan into a
 * line: stairs, a hole to jump, a hill and a dip. What stands along it folds up as soon as the line is there.
 * One round is RONDE cells long and is written down once; a picture is that strip, slid along, with a handful
 * of small cut-outs on it. Everything counts in cells of u canvas units, x to the right and up from the road.
 */
final class Weg {
    static final int RONDE = 300;
    /** No road here. */
    static final int GAT = Integer.MIN_VALUE;
    /** Cells he moves on with every picture. */
    private static final int VAART = 2;
    /** The strip: rows above the lowest road, and all of them. */
    private static final int BOVEN = 16, RIJEN = 30;
    /** Cells below the lowest road, and what the whole run needs in height. */
    private static final int DIEP = 10, HOOG = 60;
    private static final int BRUIN = 0xffa9703f, GROEN = 0xff22c07a, BLAUW = 0xff4f8fe6, WIT = 0xfffcfdfe, STAAL = 0xffc9d2df,
                             GRIJS = 0xff8fa0bd;
    private static final int BOOM = 0, HUIS = 1, VLAG = 2, BOEKEN = 3, POT = 4, WOLK = 5, POTLOOD = 6, GUM = 7;
    /** Where something stands along the road: only where it is flat, so never on the stairs or over the hole. */
    static final int[] PLEKKEN = {22, 96, 156, 241, 280};
    /** And what: six things for five places, so every round differs. */
    private static final int[] LANGS = {BOOM, HUIS, BOOM, BOEKEN, VLAG, POT};

    private Weg() {}

    // ---- The road ----
    private static double zacht(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
    /** How high the road lies at this place, or GAT. */
    static int hoogte(long plek) {
        int w = (int) Math.floorMod(plek, (long) RONDE);
        if (w < 50)
            return 0;
        if (w < 82)
            return ((w - 50) / 8 + 1) * 4;
        if (w < 118)
            return BOVEN;
        if (w < 138)
            return GAT;
        if (w < 168)
            return 9;
        if (w < 232) {
            double t = (w - 168) / 64.0;
            return (int) Math.round(9 - 9 * zacht(t) + Math.sin(t * Math.PI * 3) * 6 * Math.sin(t * Math.PI));
        }
        return 0;
    }
    /** Is he off the ground here? */
    static boolean springt(long plek) {
        int w = (int) Math.floorMod(plek, (long) RONDE);
        return w > 108 && w < 146;
    }
    /** How high his feet are at this place. */
    static int voet(long plek) {
        if (springt(plek)) {
            double t = (Math.floorMod(plek, (long) RONDE) - 108) / 38.0;
            return (int) Math.round(BOVEN + (9 - BOVEN) * t + Math.sin(t * Math.PI) * 10.5);
        }
        int h = hoogte(plek), straks = hoogte(plek + 4);
        // a step up begins just before the step, and never higher than the road there
        return straks > h ? Math.min(straks, Math.round((h + straks) / 2f + 2)) : h;
    }

    // ---- Small pictures ----
    /** A little sheet of pixels that is drawn on around its own zero point. */
    private static final class Veld {
        static final int B = 64, H = 64, X = 32, Y = 44;
        final int[] d = new int[B * H];
        void r(double x, double y, double b, double h, int kleur) {
            int l = (int) Math.round(x + X), t = (int) Math.round(y + Y);
            for (int j = Math.max(0, t); j < Math.min(H, t + Math.round(h)); j++)
                for (int i = Math.max(0, l); i < Math.min(B, l + Math.round(b)); i++)
                    d[j * B + i] = kleur;
        }
        void bol(int cx, int cy, int rx, int ry, int kleur) {
            for (int j = -ry; j <= ry; j++) {
                int n = (int) Math.round(rx * Math.sqrt(Math.max(0, 1 - Math.pow(j / (ry + .3), 2))));
                r(cx - n, cy + j, n * 2 + 1, 1, kleur);
            }
        }
        /** Turned around the zero point or folded towards it, and then a line of ink around everything but ink. */
        Prent prent(double hoek, double op, boolean rand) {
            int[] u = d;
            if (hoek != 0 || op != 1) {
                u = new int[B * H];
                double co = Math.cos(hoek), si = Math.sin(hoek);
                for (int j = 0; j < H; j++)
                    for (int i = 0; i < B; i++) {
                        double dx = i - X + .5, dy = j - Y + .5;
                        int bx = (int) Math.floor(dx * co + dy * si + X), by = (int) Math.floor((dy * co - dx * si) / op + Y);
                        if (bx >= 0 && by >= 0 && bx < B && by < H)
                            u[j * B + i] = d[by * B + bx];
                    }
            }
            int[] uit = new int[B * H];
            int l = B, t = H, r = -1, o = -1;
            for (int j = 1; j < H - 1; j++)
                for (int i = 1; i < B - 1; i++) {
                    int q = j * B + i, k = u[q];
                    if (k == 0 && rand && (vol(u[q - 1]) || vol(u[q + 1]) || vol(u[q - B]) || vol(u[q + B])))
                        k = Papier.inkt;
                    if (k == 0)
                        continue;
                    uit[q] = k;
                    l = Math.min(l, i);
                    r = Math.max(r, i);
                    t = Math.min(t, j);
                    o = Math.max(o, j);
                }
            if (r < 0)
                return new Prent(null, 0, 0);
            return new Prent(Bitmap.createBitmap(uit, t * B + l, B, r - l + 1, o - t + 1, Bitmap.Config.ARGB_8888), l - X, t - Y);
        }
        private static boolean vol(int k) {
            return k != 0 && k != Papier.inkt;
        }
    }
    private static final class Prent {
        final Bitmap b;
        /** Where its left top corner is, seen from the zero point. */
        final int l, t;
        Prent(Bitmap b, int l, int t) {
            this.b = b;
            this.l = l;
            this.t = t;
        }
        void teken(Canvas c, float x, float y, float u) {
            if (b != null)
                Papier.punten(c, b, x + l * u, y + t * u, x + (l + b.getWidth()) * u, y + (t + b.getHeight()) * u, null);
        }
    }
    private static final LruCache<Integer, Prent> prenten = new LruCache<>(96);
    private static Bitmap gedaan, plan;
    private static int inkt, accent, versie = -1;

    /** Everything is written down again when the paper or the ink gets another colour. */
    private static void verf() {
        if (gedaan != null && versie == Papier.versie && inkt == Papier.inkt && accent == Papier.accent)
            return;
        versie = Papier.versie;
        inkt = Papier.inkt;
        accent = Papier.accent;
        prenten.evictAll();
        int[] vol = new int[RONDE * RIJEN], punt = new int[RONDE * RIJEN];
        for (int x = 0; x < RONDE; x++) {
            int h = hoogte(x), y = BOVEN - h;
            if (h == GAT) {
                if (x % 4 == 0)
                    punt[(BOVEN - 12) * RONDE + x] = Papier.punt;
                continue;
            }
            // up and down a step the line goes along with it, and it bends over the edge of the hole
            int naast = hoogte(x - 1), ander = naast == GAT ? y + 6 : BOVEN - naast;
            for (int j = Math.min(y, ander), tot = j + Math.abs(ander - y) + 2; j < tot; j++) vol[j * RONDE + x] = inkt;
            if ((x + y) % 6 == 0)
                for (int j = y + 4; j < y + 7; j++) vol[j * RONDE + x] = Papier.zacht;
            if (x % 10 < 2)
                vol[(y + 9) * RONDE + x] = Papier.zacht;
            if (x % 4 < 2)
                punt[y * RONDE + x] = Papier.punt;
        }
        gedaan = Bitmap.createBitmap(vol, RONDE, RIJEN, Bitmap.Config.ARGB_8888);
        plan = Bitmap.createBitmap(punt, RONDE, RIJEN, Bitmap.Config.ARGB_8888);
    }
    /** One cut-out; op = how far it has folded up, beeld = which picture of its movement. */
    private static Prent prent(int wat, float op, int beeld) {
        int stand = Math.round(op * 50), id = (wat * 64 + stand) * 8 + beeld;
        Prent p = prenten.get(id);
        if (p != null)
            return p;
        Veld v = new Veld();
        double hoek = 0;
        switch (wat) {
            case BOOM:
                v.r(-1, -5, 3, 5, BRUIN);
                v.bol(0, -10, 6, 5, GROEN);
                v.bol(-1, -12, 3, 2, 0xff5fe0a4);
                v.r(2, -9, 3, 3, 0xff15935b);
                break;
            case HUIS:
                v.r(-7, -9, 14, 9, WIT);
                v.r(3, -9, 4, 9, STAAL);
                for (int i = 0; i < 6; i++) v.r(-9 + i * 1.5, -10 - i, 18 - i * 3, 1, accent);
                v.r(-2, -6, 4, 6, BRUIN);
                v.r(-6, -7, 3, 3, BLAUW);
                break;
            case VLAG:
                v.r(0, -18, 2, 18, GRIJS);
                v.r(-1, -20, 3, 2, Papier.GOUD);
                for (int i = 0; i < 10; i++)
                    v.r(2 + i, -17 + Math.round(Math.sin(beeld * Math.PI / 4 - i * .6)), 1, 7, i % 4 < 2 ? accent : WIT);
                break;
            case BOEKEN:
                v.r(-9, -4, 18, 4, accent);
                v.r(-7, -8, 15, 4, BLAUW);
                v.r(-8, -12, 14, 4, Papier.GOUD);
                for (int y = -11; y < 0; y += 4) v.r(4, y, 3, 2, WIT);
                break;
            case POT:
                v.r(-5, -8, 10, 8, BLAUW);
                v.r(2, -8, 3, 8, 0xff3569b5);
                v.r(-3, -10, 6, 2, STAAL);
                v.r(-4, -13, 8, 3, GRIJS);
                v.r(-3, -6, 5, 4, WIT);
                break;
            case WOLK:
                v.bol(0, 0, 7, 3, Papier.zacht);
                v.bol(-5, 1, 5, 2, Papier.zacht);
                v.bol(0, 0, 6, 2, Papier.kaart);
                v.bol(-5, 1, 4, 1, Papier.kaart);
                break;
            default:
                // the zero point is the end that touches the paper: the tip, or the rubber when it wipes
                int y = wat == GUM ? 19 : 0;
                v.r(-1, y - 3, 2, 3, 0xfff3c78c);
                v.r(-2, y - 5, 4, 2, 0xfff3c78c);
                v.r(-2, y - 14, 4, 9, accent);
                v.r(1, y - 14, 1, 9, Scene.mix(accent, 0xff10142a, .25f));
                v.r(-2, y - 16, 4, 2, STAAL);
                v.r(-2, y - 19, 4, 3, 0xffff9fb0);
                v.r(-1, y - 1, 2, 1, inkt);
                hoek = (wat == GUM ? Math.PI : 0) + .5 + (beeld == 1 ? .1 : beeld == 3 ? -.1 : 0);
        }
        p = v.prent(hoek, wat < WOLK ? op : 1, wat != WOLK);
        prenten.put(id, p);
        return p;
    }
    /** 0..1: how far a thing has folded up; just over 1 while it swings past upright. */
    static float klap(float t) {
        return t <= 0 ? 0 : t >= 1 ? 1 : t < .62f ? t / .62f * 1.14f : 1.14f - (t - .62f) / .38f * .14f;
    }
    /** The pencil with its tip (or its rubber) on this point; tik lets it wobble while it is at work, -1 = at rest. */
    static void potlood(Canvas c, float x, float y, float u, long tik, boolean gum) {
        verf();
        prent(gum ? GUM : POTLOOD, 1, tik < 0 ? 0 : (int) (tik % 4)).teken(c, x, y, u);
    }

    private static final Rect uit = new Rect();
    private static final RectF in = new RectF();
    private static final Paint hard = new Paint();
    static {
        hard.setFilterBitmap(false);
        hard.setAntiAlias(false);
    }
    /** Cells van up to tot of the picture from the strip, which starts at place s of the road. */
    private static void strook(Canvas c, Bitmap b, long s, int van, int tot, float l, float grond, float u) {
        while (van < tot) {
            int w = (int) Math.floorMod(s + van, (long) RONDE), n = Math.min(tot - van, RONDE - w);
            uit.set(w, 0, w + n, RIJEN);
            in.set(l + van * u, grond - BOVEN * u, l + (van + n) * u, grond + (RIJEN - BOVEN) * u);
            c.drawBitmap(b, uit, in, hard);
            van += n;
        }
    }

    /** The run at picture tik. Stands on the foot of vak and never draws outside it. */
    static void teken(Canvas c, RectF vak, long tik) {
        verf();
        float u = LoadingOverlay.cel(c, vak.width(), vak.height(), 62, HOOG);
        int kol = (int) (vak.width() / u), held = Math.round(kol * .36f), punt = held + Math.min(34, kol - held - 12);
        float l = Papier.stipX(vak.left + (vak.width() - kol * u) / 2), grond = Papier.stipY(vak.bottom - DIEP * u);
        int lucht = (int) ((grond - vak.top) / u);
        long s = tik * VAART;
        c.save();
        c.clipRect(l, vak.top, l + kol * u, vak.bottom);
        // clouds pass by slower than the road, each at its own distance from the next
        for (int i = 0, n = 2 + kol / 110, ver = kol + 40; i < n; i++)
            prent(WOLK, 1, 0).teken(c, l + (kol + 20 - (int) ((tik / 2 + i * ver / n + i * 9) % ver)) * u,
                    grond - Math.min(lucht - 5, i % 2 == 0 ? 47 : 39) * u, u);
        for (long r = Math.floorDiv(s, (long) RONDE); r * RONDE < s + punt; r++)
            for (int i = 0; i < PLEKKEN.length; i++) {
                long plek = r * RONDE + PLEKKEN[i], x = plek - s;
                int wat = LANGS[(int) Math.floorMod(r * PLEKKEN.length + i, (long) LANGS.length)];
                float op = Math.min(klap((punt - 6 - x) / 14f), klap((x - 5) / 9f));
                if (op > 0)
                    prent(wat, op, wat == VLAG ? (int) (tik % 8) : 0).teken(c, l + x * u, grond - hoogte(plek) * u, u);
            }
        strook(c, gedaan, s, 0, punt + 1, l, grond, u);
        strook(c, plan, s, punt + 1, kol, l, grond, u);
        // stars to pick up on the way
        Paint goud = Scene.fill(Papier.GOUD);
        for (long i = Math.floorDiv(s, 38L); i * 38 < s + punt; i++) {
            long plek = i * 38 + 9;
            int x = (int) (plek - s), h = hoogte(plek), y = Math.min(lucht - 4, (h == GAT ? 14 : h) + 34);
            if (x > held + 2 && x < punt + 6) {
                int g = tik % 8 < 4 ? 2 : 1;
                float sx = l + x * u, sy = grond - (y - Math.round((float) Math.sin(tik % 1000000 * .4 + i % 100))) * u;
                c.drawRect(sx - g * u, sy, sx + (g + 1) * u, sy + u, goud);
                c.drawRect(sx, sy - g * u, sx + u, sy + (g + 1) * u, goud);
            } else if (x <= held + 2 && x > held - 14)
                for (int k = 0; k < 6; k++) {
                    double ver = (held + 2 - x) * .8, hoek = k * Math.PI / 3;
                    float sx = l + (held + Math.round(Math.cos(hoek) * ver)) * u, sy = grond - (y - Math.round(Math.sin(hoek) * ver)) * u;
                    c.drawRect(sx, sy, sx + u, sy + u, goud);
                }
        }
        int ph = hoogte(s + punt);
        potlood(c, l + punt * u, grond - ((ph == GAT ? 12 : ph) + 1) * u, u, tik, false);
        boolean los = springt(s + held);
        float x = l + held * u, voet = grond - voet(s + held) * u;
        if (!los) {
            Paint stof = Scene.fill(Papier.zacht);
            int k = (int) (tik % 3);
            c.drawRect(x - (13 + k * 2) * u, voet - (2 + k) * u, x - (11 + k) * u, voet - (1 + k) * u + (k == 2 ? 0 : u), stof);
            c.drawRect(x - (17 + k) * u, voet - (3 - k) * u, x - (16 + k) * u, voet - (2 - k) * u, stof);
        }
        Dop.teken(c, true, los ? Dop.LUCHT : springt(s + held - VAART) ? Dop.LAND : Dop.REN, (int) (tik % 60000), x, voet, u, false,
                Papier.inkt, Papier.accent);
        c.restore();
    }
}
