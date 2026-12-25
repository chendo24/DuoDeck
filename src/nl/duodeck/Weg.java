package nl.duodeck;

import android.graphics.*;
import android.util.LruCache;

/**
 * The road that is drawn while you wait. A pencil keeps just ahead of Dop and turns the dotted plan into a line:
 * stairs, holes to jump, hills, stepping stones. What stands along it folds up as soon as the line is there.
 * A level is a row of pieces of BLOK cells, in an order and a world of its own, and it goes on for as long as it
 * has to: nobody sees where it ends until the flag is planted. Every kind of piece is written down once; a picture
 * is those pieces, slid along, with a handful of small cut-outs on them. Everything counts in cells of u canvas
 * units, x to the right and up from the road.
 */
final class Weg {
    /** Cells in one piece of road. Its first and last twelve are flat, so every piece fits every other. */
    static final int BLOK = 120;
    /** No road here. */
    static final int GAT = Integer.MIN_VALUE;
    /** Nowhere on the road. */
    static final long GEEN = Long.MIN_VALUE;
    /** Cells he moves on with every picture. */
    static final int VAART = 2;
    /** Where he starts, and on every flat piece the place where he can rest. */
    static final int START = 60;
    /** The strip: rows above the lowest road, and all of them. */
    private static final int BOVEN = 16, RIJEN = 30;
    /** Cells below the lowest road, and what the whole run needs in height. */
    private static final int DIEP = 10, HOOG = 60;
    /** The same when it has to be tight: without the little marks far below the line. */
    static final int KRAP = 56;
    /** Cells the pencil is ahead of him. */
    static final int VOOR = 34;
    /** Cells from him to just past the pencil. */
    static final int VRIJ = VOOR + 17;
    /** Cells between him and the flag he runs to. */
    static final int FINISH = 18;
    private static final int BRUIN = 0xffa9703f, GROEN = 0xff22c07a, WOUD = 0xff15935b, BLAUW = 0xff4f8fe6, ZEE = 0xff3569b5, WIT = 0xfffcfdfe,
                             STAAL = 0xffc9d2df, GRIJS = 0xff8fa0bd, NACHT = 0xff3b4675, ROZE = 0xffff9fb0, ORANJE = 0xfff08a3c, ROOD = 0xffe85d5d,
                             ZAND = 0xffe8c170, PAARS = 0xff8a7bff;
    /** The tools, the flag, and what hangs in the sky. */
    private static final int POTLOOD = 0, GUM = 1, EINDE = 2, WOLK = 3, PLANEET = 4, BALLON = 5, PIJLTJE = 6, MEEUW = 7;
    /** What stands along the road. */
    private static final int BOOM = 8, HUIS = 9, VLAG = 10, BOEKEN = 11, POT = 12, LANTAARN = 13, MOLEN = 14, GUMMETJE = 15, LAMP = 16, MOK = 17,
                             PALM = 18, PARASOL = 19, BURCHT = 20, BOOT = 21, DEN = 22, SNEEUWPOP = 23, IGLO = 24, CACTUS = 25, ROTS = 26, TENT = 27,
                             RAKET = 28, KOEPEL = 29, SCHOTEL = 30, KRISTAL = 31, FLAT = 32, KANTOOR = 33, TOREN = 34, POORT = 35;
    /** What he takes along while a download is being handled, what flies out of and into it, and the start. */
    static final int DOOS = 36, MAP = 37, LOEP = 38;
    private static final int CASSETTE = 39, SCHIJF = 40, VEL = 41, PAAL = 42;
    /** How many different things there are. */
    static final int DINGEN = 43;
    /** The worlds: a village, a desk, the beach, winter, the desert, space, a city, a castle. */
    private static final int[][] LANGS = {{BOOM, HUIS, LANTAARN, BOOM, MOLEN, HUIS, VLAG}, {BOEKEN, MOK, LAMP, GUMMETJE, POT}, {PALM, PARASOL, BURCHT, PALM, BOOT},
            {DEN, SNEEUWPOP, DEN, IGLO, LANTAARN}, {CACTUS, ROTS, TENT, CACTUS, ROTS}, {RAKET, KRISTAL, SCHOTEL, KOEPEL, KRISTAL},
            {FLAT, LANTAARN, KANTOOR, BOOM}, {TOREN, VLAG, POORT, BOOM}};
    /** And what is in the sky there. */
    private static final int[][] LUCHT = {{WOLK, BALLON}, {WOLK, PIJLTJE}, {WOLK, MEEUW}, {WOLK, WOLK}, {WOLK, WOLK, BALLON}, {PLANEET, WOLK}, {WOLK, PIJLTJE},
            {WOLK, MEEUW}};
    static final int WERELDEN = LANGS.length;

    private Weg() {}

    // ---- The road ----
    /** The kinds of road. Flat comes back every fourth piece; the rest takes turns from two groups of GROEP. */
    private static final int VLAK = 0, TRAP = 1, GATEN = 2, HEUVEL = 3, HORDEN = 4, SCHANS = 5, GOLVEN = 6, PIRAMIDE = 7, STENEN = 8, KLIF = 9, BRUG = 10;
    static final int SOORTEN = 11;
    private static final int GROEP = 5;
    /** From where to where he jumps, by kind. */
    private static final int[][] SPRONG = {{}, {56, 92}, {21, 53, 65, 96}, {}, {26, 50, 70, 94}, {44, 94}, {}, {}, {13, 39, 46, 70, 77, 106}, {68, 107}, {}};
    /** Where something can stand, by kind: only where it is level. */
    static final int[][] PLEKKEN = {{0, 36, 84}, {0, 56}, {0, 59}, {0}, {0, 60}, {0}, {0}, {0, 60}, {0, 73}, {0}, {0}};
    /** How high the road lies and how high his feet are, by kind and cell. */
    private static final int[][] HOOGTE = new int[SOORTEN][BLOK], VOET = new int[SOORTEN][BLOK];
    static {
        for (int s = 0; s < SOORTEN; s++) {
            for (int w = 0; w < BLOK; w++) HOOGTE[s][w] = vorm(s, w);
            for (int w = 0; w < BLOK; w++) {
                // a step up begins just before the step, and never higher than the road there
                int h = HOOGTE[s][w], straks = HOOGTE[s][Math.min(BLOK - 1, w + 4)];
                VOET[s][w] = straks > h ? Math.min(straks, Math.round((h + straks) / 2f + 2)) : h;
            }
            for (int i = 0; i < SPRONG[s].length; i += 2) {
                int van = SPRONG[s][i], tot = SPRONG[s][i + 1];
                for (int w = van + 1; w < tot; w++) {
                    double t = (w - van) / (double) (tot - van);
                    VOET[s][w] = (int) Math.round(HOOGTE[s][van] + (HOOGTE[s][tot] - HOOGTE[s][van]) * t + Math.sin(t * Math.PI) * 10.5);
                }
            }
        }
    }
    private static double zacht(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
    /** 0 at both ends and `keer` bumps in between. */
    private static double bult(int w, int van, int tot, int keer) {
        return w < van || w > tot ? 0 : Math.pow(Math.sin(Math.PI * keer * (w - van) / (tot - van)), 2);
    }
    private static int vorm(int soort, int w) {
        switch (soort) {
            case TRAP:
                return w < 14 ? 0 : w < 46 ? ((w - 14) / 8 + 1) * 4 : w < 66 ? BOVEN : w < 84 ? GAT : (int) Math.round(9 - 9 * zacht((w - 93) / 14.0));
            case GATEN:
                return w >= 30 && w < 46 || w >= 72 && w < 88 ? GAT : w >= 46 && w < 72 ? 5 : 0;
            case HEUVEL:
                return (int) Math.round(14 * bult(w, 14, 106, 1));
            case HORDEN:
                return w >= 34 && w < 42 || w >= 78 && w < 86 ? 7 : 0;
            case SCHANS:
                return w < 54 ? (int) Math.round(11 * zacht((w - 14) / 30.0)) : w < 85 ? GAT : 0;
            case GOLVEN:
                return (int) Math.round(7 * bult(w, 14, 106, 3));
            case PIRAMIDE:
                return Math.max(0, Math.min(BOVEN, Math.min((w - 16) / 8 + 1, (103 - w) / 8 + 1) * 4)) * (w < 16 || w > 103 ? 0 : 1);
            case STENEN:
                return w >= 20 && w < 32 || w >= 53 && w < 63 || w >= 84 && w < 98 ? GAT : w >= 32 && w < 53 ? 6 : w >= 63 && w < 84 ? 12 : 0;
            case KLIF:
                return w < 76 ? (int) Math.round(BOVEN * zacht((w - 14) / 44.0)) : w < 100 ? GAT : 0;
            case BRUG:
                return w < 14 || w >= 106 ? 0 : w < 22 || w >= 98 ? 4 : w < 34 || w >= 86 ? 8 : (int) Math.round(8 - 6 * Math.sin(Math.PI * (w - 34) / 52));
            default:
                return 0;
        }
    }
    /** Shakes a number until nothing of it can be recognised. */
    private static long roer(long x) {
        x += 0x9e3779b97f4a7c15L;
        x = (x ^ x >>> 30) * 0xbf58476d1ce4e5b9L;
        x = (x ^ x >>> 27) * 0x94d049bb133111ebL;
        return x ^ x >>> 31;
    }
    /** The number of the level that belongs to this name; never 0. */
    static long zaad(String naam) {
        long z = 7;
        for (int i = 0; i < naam.length(); i++) z = z * 1_000_003 + naam.charAt(i);
        return roer(z) | 1;
    }

    /** One level. Everything before its second piece is flat. */
    static final class Level {
        /** Which level it is. */
        long zaad;
        /** The piece with the flag, always flat. */
        long finish = GEEN;
        /** Before this piece it is still the level he came from. */
        private long oud, van = GEEN;

        Level(long zaad) {
            this.zaad = oud = zaad;
        }
        static long stuk(long plek) {
            return Math.floorDiv(plek, (long) BLOK);
        }
        /** Goes on as another level from the first piece past the picture, which runs from links up to rechts. */
        void verder(long nieuw, long links, long rechts) {
            if (nieuw == zaad || stuk(links) < van)
                return; // it is that one already, or the last change is still in the picture
            oud = zaad;
            zaad = nieuw;
            van = stuk(rechts) + 1;
        }
        private long zaad(long stuk) {
            return stuk < van ? oud : zaad;
        }
        private static int kies(long zaad, long stuk, int uit) {
            return (int) Math.floorMod(roer(zaad ^ roer(stuk)), (long) uit);
        }
        int soort(long stuk) {
            int r = (int) Math.floorMod(stuk, 4L);
            if (stuk <= 0 || r == 0 || stuk == finish)
                return VLAK;
            long z = zaad(stuk);
            if (r == 2)
                return 1 + GROEP + kies(z, stuk, GROEP);
            // the first and the third of four come from the same group, but are never the same
            int eerst = kies(z, stuk - r, GROEP);
            return 1 + (r == 1 ? eerst : (eerst + 1 + kies(z, stuk, GROEP - 1)) % GROEP);
        }
        int wereld(long stuk) {
            return kies(zaad(stuk), -1, WERELDEN);
        }
        /** What stands on place nr of this piece. */
        private int ding(long stuk, int nr) {
            int[] rij = LANGS[wereld(stuk)];
            return rij[(int) Math.floorMod(stuk * 3 + nr + kies(zaad(stuk), -2, rij.length), (long) rij.length)];
        }
        /** How high the road lies at this place, or GAT. */
        int hoogte(long plek) {
            return HOOGTE[soort(stuk(plek))][(int) Math.floorMod(plek, (long) BLOK)];
        }
        /** How high his feet are at this place. */
        int voet(long plek) {
            return VOET[soort(stuk(plek))][(int) Math.floorMod(plek, (long) BLOK)];
        }
        /** Is he off the ground here? */
        boolean springt(long plek) {
            int[] rij = SPRONG[soort(stuk(plek))];
            int w = (int) Math.floorMod(plek, (long) BLOK);
            for (int i = 0; i < rij.length; i += 2)
                if (w > rij[i] && w < rij[i + 1])
                    return true;
            return false;
        }
        /** Is the road level around this place, up to ver cells ahead? There he can stop. */
        boolean vlak(long plek, int ver) {
            int h = hoogte(plek);
            for (int x = -8; x <= ver + 8; x++)
                if (hoogte(plek + x) != h)
                    return false;
            return h != GAT && !springt(plek);
        }
        /** Does he rest here on a stroll? */
        boolean rust(long plek) {
            return Math.floorMod(plek, (long) BLOK) == START && soort(stuk(plek)) == VLAK;
        }
        /** Plants the flag on the first piece past the picture. */
        long plant(long rechts) {
            finish = stuk(rechts) + 1;
            return finish * BLOK + START + FINISH;
        }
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
    private static final LruCache<Integer, Prent> prenten = new LruCache<>(128);
    private static Bitmap gedaan, plan, band;
    private static int inkt, accent, versie = -1;

    /** Everything is written down again when the paper or the ink gets another colour. */
    private static void verf() {
        if (gedaan != null && versie == Papier.versie && inkt == Papier.inkt && accent == Papier.accent)
            return;
        versie = Papier.versie;
        inkt = Papier.inkt;
        accent = Papier.accent;
        prenten.evictAll();
        int breed = SOORTEN * BLOK;
        int[] vol = new int[breed * RIJEN], punt = new int[breed * RIJEN], onder = new int[breed * RIJEN];
        for (int x = 0; x < breed; x++) {
            int[] weg = HOOGTE[x / BLOK];
            int w = x % BLOK, h = weg[w], y = BOVEN - h;
            if (h == GAT) {
                if (x % 4 == 0)
                    punt[(BOVEN - 12) * breed + x] = Papier.punt;
                continue;
            }
            // up and down a step the line goes along with it, and it bends over the edges of a hole
            int naast = w == 0 ? h : weg[w - 1], ander = naast == GAT || w < BLOK - 1 && weg[w + 1] == GAT ? y + 6 : BOVEN - naast;
            for (int j = Math.min(y, ander), tot = j + Math.abs(ander - y) + 2; j < tot; j++) vol[j * breed + x] = inkt;
            onder[(y + 2) * breed + x] = onder[(y + 3) * breed + x] = 0xffffffff;
            if ((x + y) % 6 == 0)
                for (int j = y + 4; j < y + 7; j++) vol[j * breed + x] = Papier.zacht;
            if (x % 10 < 2)
                vol[(y + 9) * breed + x] = Papier.zacht;
            if (x % 4 < 2)
                punt[y * breed + x] = Papier.punt;
        }
        gedaan = Bitmap.createBitmap(vol, breed, RIJEN, Bitmap.Config.ARGB_8888);
        plan = Bitmap.createBitmap(punt, breed, RIJEN, Bitmap.Config.ARGB_8888);
        // only a shape: it takes the colour it is drawn with
        band = Bitmap.createBitmap(onder, breed, RIJEN, Bitmap.Config.ARGB_8888).extractAlpha();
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
            case POTLOOD:
            case GUM:
                // the zero point is the end that touches the paper: the tip, or the rubber when it wipes
                int y = wat == GUM ? 19 : 0;
                v.r(-1, y - 3, 2, 3, 0xfff3c78c);
                v.r(-2, y - 5, 4, 2, 0xfff3c78c);
                v.r(-2, y - 14, 4, 9, accent);
                v.r(1, y - 14, 1, 9, Scene.mix(accent, 0xff10142a, .25f));
                v.r(-2, y - 16, 4, 2, STAAL);
                v.r(-2, y - 19, 4, 3, ROZE);
                v.r(-1, y - 1, 2, 1, inkt);
                hoek = (wat == GUM ? Math.PI : 0) + .5 + (beeld == 1 ? .1 : beeld == 3 ? -.1 : 0);
                break;
            case EINDE:
                v.r(0, -25, 2, 25, GRIJS);
                v.r(-1, -27, 3, 2, Papier.GOUD);
                for (int i = 0; i < 12; i++)
                    for (int j = 0; j < 3; j++)
                        v.r(2 + i, -24 + j * 3 + golf(beeld, i), 1, 3, (i / 3 + j) % 2 == 0 ? 0xff10142a : WIT);
                break;
            case WOLK:
                v.bol(0, 0, 7, 3, Papier.zacht);
                v.bol(-5, 1, 5, 2, Papier.zacht);
                v.bol(0, 0, 6, 2, Papier.kaart);
                v.bol(-5, 1, 4, 1, Papier.kaart);
                break;
            case PLANEET:
                v.r(-7, 0, 15, 1, Papier.GOUD);
                v.bol(0, 0, 3, 3, PAARS);
                v.r(-2, -2, 2, 2, 0xffb3a8ff);
                v.r(-3, 0, 7, 1, Papier.GOUD);
                break;
            case BALLON:
                v.bol(0, -1, 4, 3, accent);
                v.r(-1, -4, 2, 6, WIT);
                v.r(-1, 3, 3, 2, BRUIN);
                break;
            case PIJLTJE:
                for (int i = 0; i < 12; i++) v.r(-6 + i, 3 - i / 3, 12 - i, 1, WIT);
                v.r(-2, 3, 4, 1, STAAL);
                break;
            case MEEUW:
                for (int i = 0; i < 5; i++) {
                    v.r(-5 + i, 1 - (i == 0 || i == 4 ? 0 : 1), 1, 1, GRIJS);
                    v.r(1 + i, 1 - (i == 0 || i == 4 ? 0 : 1), 1, 1, GRIJS);
                }
                v.r(0, 1, 1, 1, GRIJS);
                break;
            case DOOS:
                // open cardboard, its flaps standing out
                v.r(-10, -8, 20, 8, BRUIN);
                v.r(6, -8, 4, 8, 0xff8a5830);
                v.r(-10, -10, 20, 2, 0xff8a5830);
                v.r(-2, -8, 4, 8, ZAND);
                for (int i = 0; i < 5; i++) {
                    v.r(-11 - i, -10 - i, 3, 2, ZAND);
                    v.r(8 + i, -10 - i, 3, 2, ZAND);
                }
                break;
            case MAP:
                // an open folder with its paper peeping out
                v.r(-10, -13, 8, 3, 0xffcfa552);
                v.r(-10, -11, 20, 10, 0xffcfa552);
                v.r(-7, -12, 13, 7, WIT);
                for (int i = 0; i < 2; i++) v.r(-5, -10 + i * 2, 9, 1, GRIJS);
                for (int j = 0; j < 7; j++) v.r(-12 + j / 3, -7 + j, 24 - j / 3 * 2, 1, ZAND);
                break;
            case LOEP:
                // the zero point is the hand that holds it
                v.r(-1, -1, 3, 3, BRUIN);
                v.r(2, 0, 3, 3, BRUIN);
                v.bol(9, 2, 6, 6, GRIJS);
                v.bol(9, 2, 4, 4, 0xffb8dcff);
                v.r(7, 0, 2, 3, WIT);
                hoek = beeld == 1 ? .14 : beeld == 3 ? -.14 : 0;
                break;
            case CASSETTE:
                v.r(-3, -4, 7, 6, NACHT);
                v.r(-2, -3, 5, 3, accent);
                v.r(-2, 2, 5, 1, GRIJS);
                break;
            case SCHIJF:
                v.bol(0, 0, 3, 3, STAAL);
                v.r(-2, -2, 2, 2, WIT);
                v.r(0, 0, 1, 1, NACHT);
                break;
            case VEL:
                v.r(-2, -3, 5, 7, WIT);
                v.r(-1, -1, 3, 1, GRIJS);
                v.r(-1, 1, 3, 1, GRIJS);
                break;
            case PAAL:
                // a post that points the way he is going to run
                v.r(0, -11, 2, 11, GRIJS);
                v.r(-4, -17, 8, 7, WIT);
                v.r(4, -15, 2, 3, WIT);
                v.r(-2, -15, 2, 1, accent);
                v.r(0, -14, 2, 1, accent);
                v.r(-2, -13, 2, 1, accent);
                break;
            default:
                ding(v, wat, beeld);
        }
        p = v.prent(hoek, op, wat != WOLK && wat != MEEUW);
        prenten.put(id, p);
        return p;
    }
    /** Cloth in the wind. */
    private static int golf(int beeld, int i) {
        return (int) Math.round(Math.sin(beeld * Math.PI / 4 - i * .6));
    }
    /** What stands along the road, on its foot. */
    private static void ding(Veld v, int wat, int beeld) {
        switch (wat) {
            case BOOM:
                v.r(-1, -5, 3, 5, BRUIN);
                v.bol(0, -10, 6, 5, GROEN);
                v.bol(-1, -12, 3, 2, 0xff5fe0a4);
                v.r(2, -9, 3, 3, WOUD);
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
                for (int i = 0; i < 10; i++) v.r(2 + i, -17 + golf(beeld, i), 1, 7, i % 4 < 2 ? accent : WIT);
                break;
            case BOEKEN:
                v.r(-9, -4, 18, 4, accent);
                v.r(-7, -8, 15, 4, BLAUW);
                v.r(-8, -12, 14, 4, Papier.GOUD);
                for (int y = -11; y < 0; y += 4) v.r(4, y, 3, 2, WIT);
                break;
            case POT:
                v.r(-5, -8, 10, 8, BLAUW);
                v.r(2, -8, 3, 8, ZEE);
                v.r(-3, -10, 6, 2, STAAL);
                v.r(-4, -13, 8, 3, GRIJS);
                v.r(-3, -6, 5, 4, WIT);
                break;
            case LANTAARN:
                v.r(-1, -16, 2, 16, GRIJS);
                v.r(-3, -2, 6, 2, GRIJS);
                v.r(-3, -21, 6, 5, Papier.GOUD);
                v.r(-2, -20, 2, 2, WIT);
                v.r(-2, -23, 4, 2, GRIJS);
                break;
            case MOLEN:
                for (int j = 0; j < 14; j++) v.r(-3 - j / 5, -14 + j, 6 + j / 5 * 2, 1, WIT);
                v.r(-1, -5, 3, 5, BRUIN);
                v.r(-3, -17, 6, 3, accent);
                for (int k = 0; k < 4; k++)
                    for (int n = 2; n < 10; n++) {
                        double a = (beeld / 8.0 + k) * Math.PI / 2;
                        v.r(Math.cos(a) * n, -15 + Math.sin(a) * n, n > 4 ? 2 : 1, n > 4 ? 2 : 1, n > 4 ? BLAUW : GRIJS);
                    }
                break;
            case GUMMETJE:
                v.r(-8, -7, 9, 7, ROZE);
                v.r(1, -7, 7, 7, BLAUW);
                v.r(0, -7, 2, 7, WIT);
                break;
            case LAMP:
                v.r(-6, -2, 10, 2, accent);
                v.r(-2, -11, 2, 9, GRIJS);
                for (int i = 0; i < 7; i++) v.r(-2 + i, -12 - i, 2, 2, GRIJS);
                v.r(3, -21, 6, 3, accent);
                v.r(1, -18, 10, 2, accent);
                v.r(4, -16, 4, 2, Papier.GOUD);
                break;
            case MOK:
                v.r(4, -7, 4, 5, ROOD);
                v.r(4, -6, 2, 3, 0);
                v.r(-5, -9, 9, 9, ROOD);
                v.r(-5, -6, 9, 2, WIT);
                break;
            case PALM:
                for (int j = 0; j < 15; j++) v.r(Math.sin(j / 12.0) * 4 - 2, -1 - j, 3, 1, j % 4 == 3 ? 0xff8a5830 : BRUIN);
                for (int i = 0; i < 9; i++) {
                    v.r(2 - i, -18 + i * i / 9, 2, 3, GROEN);
                    v.r(2 + i, -18 + i * i / 9, 2, 3, WOUD);
                }
                for (int i = 0; i < 5; i++) v.r(2 - i, -19 - i / 2, 2, 2, GROEN);
                break;
            case PARASOL:
                v.r(0, -15, 1, 15, GRIJS);
                for (int j = 0; j < 6; j++)
                    for (int x = -(2 + j * 8 / 5), tot = -x; x <= tot; x++) v.r(x, -20 + j, 1, 1, Math.floorMod(x + 2, 8) < 4 ? ROOD : WIT);
                break;
            case BURCHT:
                v.r(-9, -6, 18, 6, ZAND);
                v.r(-9, -11, 5, 5, ZAND);
                v.r(4, -11, 5, 5, ZAND);
                v.r(-3, -13, 6, 7, ZAND);
                v.r(5, -11, 2, 11, 0xffcfa552);
                v.r(-1, -4, 3, 4, BRUIN);
                v.r(0, -19, 1, 6, GRIJS);
                v.r(1, -19, 5, 3, accent);
                break;
            case BOOT:
                v.r(-9, -5, 18, 2, BRUIN);
                v.r(-7, -3, 14, 3, 0xff8a5830);
                v.r(0, -21, 1, 16, GRIJS);
                for (int j = 0; j < 13; j++) {
                    v.r(1, -20 + j, 1 + j * .55, 1, WIT);
                    v.r(-1 - j * .45, -20 + j, 1 + j * .45, 1, accent);
                }
                break;
            case DEN:
                v.r(-1, -3, 2, 3, BRUIN);
                for (int k = 0; k < 3; k++)
                    for (int j = 0; j < 6; j++) v.r(-1 - j - k, -19 + k * 5 + j, 2 + j * 2 + k * 2, 1, j < 2 ? WIT : WOUD);
                break;
            case SNEEUWPOP:
                v.bol(0, -5, 5, 4, WIT);
                v.bol(0, -12, 3, 3, WIT);
                v.r(-3, -9, 7, 1, ROOD);
                v.r(2, -8, 2, 3, ROOD);
                v.r(-3, -19, 6, 4, NACHT);
                v.r(-4, -15, 9, 1, NACHT);
                v.r(0, -13, 1, 1, NACHT);
                v.r(2, -12, 3, 1, ORANJE);
                break;
            case IGLO:
                koepel(v, -1, 9, 10, WIT);
                v.r(-8, -4, 14, 1, STAAL);
                v.r(-6, -7, 11, 1, STAAL);
                v.r(-3, -7, 1, 3, STAAL);
                v.r(3, -6, 7, 6, STAAL);
                v.r(5, -5, 4, 5, NACHT);
                break;
            case CACTUS:
                v.r(-2, -17, 5, 17, GROEN);
                v.r(-7, -13, 3, 6, GROEN);
                v.r(-7, -8, 6, 3, GROEN);
                v.r(5, -15, 3, 6, GROEN);
                v.r(2, -10, 6, 3, GROEN);
                v.r(1, -16, 1, 16, WOUD);
                v.r(-1, -19, 3, 2, ROZE);
                break;
            case ROTS:
                koepel(v, -1, 8, 7, 0xffb9805a);
                koepel(v, 3, 5, 11, 0xffcf9a72);
                v.r(-6, -3, 4, 1, 0xff8a5830);
                v.r(3, -6, 3, 1, 0xff8a5830);
                break;
            case TENT:
                v.r(0, -16, 1, 4, GRIJS);
                for (int j = 0; j < 13; j++)
                    for (int x = -j * 4 / 5; x <= j * 4 / 5; x++) v.r(x, -13 + j, 1, 1, Math.floorMod(x + 1, 6) < 3 ? ORANJE : WIT);
                for (int j = 0; j < 8; j++) v.r(-j / 3, -8 + j, j / 3 * 2 + 1, 1, NACHT);
                break;
            case RAKET:
                v.r(-6, -7, 12, 5, accent);
                v.r(-3, -17, 6, 14, WIT);
                v.r(1, -17, 2, 14, STAAL);
                for (int j = 0; j < 4; j++) v.r(-1 - j * .6, -21 + j, 2 + j * 1.3, 1, accent);
                v.r(-2, -14, 3, 3, BLAUW);
                v.r(-2, -3, 4, 1, GRIJS);
                v.r(-1, -2, 2, 2, ORANJE);
                break;
            case KOEPEL:
                koepel(v, 0, 9, 12, 0xffb8dcff);
                v.r(-1, -6, 2, 3, BRUIN);
                v.bol(0, -8, 3, 2, GROEN);
                v.r(-9, -3, 19, 3, GRIJS);
                break;
            case SCHOTEL:
                v.r(-1, -9, 3, 9, GRIJS);
                v.r(-4, -2, 9, 2, GRIJS);
                for (int j = 0; j < 9; j++) v.r(-6 + j, -17 + j, 4 - Math.abs(j - 4) / 2, 2, WIT);
                for (int j = 0; j < 4; j++) v.r(j, -13 - j, 1, 1, GRIJS);
                v.r(3, -18, 2, 2, ROOD);
                break;
            case KRISTAL:
                for (int j = 0; j < 17; j++) v.r(-4 - Math.min(j, 4) / 2, -17 + j, 1 + Math.min(j, 4), 1, PAARS);
                for (int j = 0; j < 10; j++) v.r(4 - Math.min(j, 3) / 2, -10 + j, 1 + Math.min(j, 3), 1, 0xffb3a8ff);
                v.r(-5, -12, 1, 9, 0xffb3a8ff);
                break;
            case FLAT:
                v.r(-6, -22, 12, 22, BLAUW);
                v.r(3, -22, 3, 22, ZEE);
                for (int y = -20; y < -4; y += 4)
                    for (int x = -4; x < 3; x += 4) v.r(x, y, 2, 2, (x + y) % 3 == 0 ? WIT : Papier.GOUD);
                v.r(-2, -4, 3, 4, BRUIN);
                break;
            case KANTOOR:
                v.r(5, -20, 1, 6, GRIJS);
                v.r(-8, -14, 16, 14, STAAL);
                v.r(-8, -16, 16, 2, accent);
                for (int y = -12; y < -4; y += 4)
                    for (int x = -6; x < 6; x += 5) v.r(x, y, 3, 2, BLAUW);
                v.r(-2, -4, 4, 4, NACHT);
                break;
            case TOREN:
                v.r(-4, -17, 8, 17, STAAL);
                v.r(2, -17, 2, 17, GRIJS);
                v.r(-6, -19, 12, 3, STAAL);
                for (int x = -6; x < 6; x += 5) v.r(x, -21, 2, 2, STAAL);
                v.r(-1, -13, 2, 4, NACHT);
                break;
            case POORT:
                v.r(-9, -12, 18, 12, STAAL);
                for (int x = -9; x < 9; x += 4) v.r(x, -14, 2, 2, STAAL);
                v.r(-3, -8, 6, 8, BRUIN);
                v.r(0, -8, 1, 8, 0xff8a5830);
                v.r(-7, -8, 2, 3, NACHT);
                v.r(5, -8, 2, 3, NACHT);
                break;
            default:
                throw new IllegalArgumentException("ding " + wat);
        }
    }
    /** Half a ball on the ground. */
    private static void koepel(Veld v, int cx, int breed, int hoog, int kleur) {
        for (int j = 0; j < hoog; j++) {
            double n = breed * Math.sqrt(1 - Math.pow((hoog - 1 - j) / (double) hoog, 2));
            v.r(cx - n, j - hoog, n * 2 + 1, 1, kleur);
        }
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

    /** The start of his level, on its foot. */
    static void paal(Canvas c, float x, float y, float u) {
        verf();
        prent(PAAL, 1, 0).teken(c, x, y, u);
    }
    /**
     * What he has with him: a box or folder on his raised hands, or a glass in front of him. op = how far it is
     * unfolded, val = cells it still has to drop, gang as in gang().
     */
    static void last(Canvas c, int wat, float op, int val, float x, float voet, float u, int gang, long tik) {
        verf();
        // the hands go along with his step
        int veer = gang == 0 ? (int) Math.floorMod(tik, 3L) : 0;
        if (wat == LOEP) {
            prent(LOEP, op, (int) Math.floorMod(tik / 2, 4L)).teken(c, x + (gang == 1 ? 13 : 14) * u, voet - (gang == 1 ? 12 : 10 + veer) * u, u);
            return;
        }
        // never through the roof
        float y = Math.max(15 * u, voet - (27 + veer + val - (gang == 2 ? 3 : 0)) * u);
        prent(wat, op, 0).teken(c, x + (gang == 0 ? 3 : 0) * u, y, u);
    }
    /**
     * Little things that jump out of the box and stay behind (uit), or drop into the folder from the upper right.
     * mond = the opening, sinds = pictures since it was there, top = as high as they may come. They stay close to
     * him, so they never cross the words.
     */
    static void strooi(Canvas c, boolean uit, float x, float mond, float u, long tik, long sinds, float top) {
        verf();
        float hoogst = Math.max(3 * u, Math.min(mond - 3 * u, top));
        int duur = uit ? 20 : 12, stuks = uit ? 4 : 3;
        for (int k = 0; k < stuks; k++) {
            long t = tik + k * duur / stuks;
            int a = (int) Math.floorMod(t, (long) duur), welk = (int) Math.floorMod(Math.floorDiv(t, (long) duur) + k, 4L);
            if (a > sinds)
                continue;
            float bx, by;
            if (uit) {
                bx = x - (2 + a * .75f) * u;
                by = mond - Math.round(a * 2.5f - a * a * .19f) * u;
            } else {
                float p = a / (float) duur;
                bx = x + Math.round(15 * (1 - p)) * u;
                by = mond - Math.round(13 * (1 - p) + 3 * Math.sin(p * Math.PI) - 2 * p) * u;
            }
            by = Math.max(hoogst, by);
            if (!uit)
                prent(welk % 2 == 0 ? VEL : CASSETTE, 1, 0).teken(c, bx, by, u);
            else if (welk < 2)
                prent(welk == 0 ? CASSETTE : SCHIJF, 1, 0).teken(c, bx, by, u);
            else if (welk == 2) {
                Paint goud = Scene.fill(Papier.GOUD);
                c.drawRect(bx - 2 * u, by, bx + 3 * u, by + u, goud);
                c.drawRect(bx, by - 2 * u, bx + u, by + 3 * u, goud);
            } else {
                c.drawRect(bx, by, bx + 2 * u, by + 2 * u, Scene.fill(Papier.accent));
                c.drawRect(bx + 3 * u, by + 3 * u, bx + 5 * u, by + 4 * u, Scene.fill(Papier.GOED));
            }
        }
    }

    private static final Rect uit = new Rect();
    private static final RectF in = new RectF();
    private static final Paint hard = new Paint();
    static {
        hard.setFilterBitmap(false);
        hard.setAntiAlias(false);
    }
    /** Cells van up to tot of the picture from the strip, for a picture that starts at place s of the road. */
    private static void strook(Canvas c, Level lv, Bitmap b, long s, int van, int tot, float l, float grond, float u, Paint p) {
        while (van < tot) {
            int w = (int) Math.floorMod(s + van, (long) BLOK), n = Math.min(tot - van, BLOK - w), hier = lv.soort(Level.stuk(s + van)) * BLOK + w;
            uit.set(hier, 0, hier + n, RIJEN);
            in.set(l + van * u, grond - BOVEN * u, l + (van + n) * u, grond + (RIJEN - BOVEN) * u);
            c.drawBitmap(b, uit, in, p);
            van += n;
        }
    }

    /** The level of the waiting pages: another one every time there is something to wait for. */
    private static Level wachten;
    private static long gezien;
    /** The run at picture tik. Stands on the foot of vak and never draws outside it. */
    static void teken(Canvas c, RectF vak, long tik) {
        verf();
        if (wachten == null || Math.abs(tik - gezien) > 20)
            wachten = new Level(tik);
        gezien = tik;
        float u = LoadingOverlay.cel(c, vak.width(), vak.height(), 62, HOOG);
        int kol = (int) (vak.width() / u), held = Math.round(kol * .36f), punt = held + Math.min(Math.max(VOOR, kol * 2 / 5), kol - held - 12);
        float l = Papier.stipX(vak.left + (vak.width() - kol * u) / 2), grond = Papier.stipY(vak.bottom - DIEP * u);
        // without animations he is at the start, with the first piece ahead of him
        long plek = Motion.enabled() ? tik * VAART : START;
        c.save();
        c.clipRect(l, vak.top, l + kol * u, vak.bottom);
        land(c, wachten, l, grond, u, kol, (int) ((grond - vak.top) / u), plek, held, punt, tik, true, tik, false, 0, GEEN);
        loper(c, wachten, l + held * u, grond, u, plek, tik, 0, VAART, 0);
        c.restore();
    }
    /** How he goes over this place: 0 on his feet, 1 in the air, 2 just landed. stap = cells of his last step. */
    static int gang(Level lv, long plek, int stap, int hup) {
        return lv.springt(plek) || hup > 0 ? 1 : lv.springt(plek - stap) ? 2 : 0;
    }
    /** Where his feet are; hup = cells he hops over the road of his own accord. */
    static float voeten(Level lv, float grond, float u, long plek, int hup) {
        return grond - (lv.voet(plek) + (lv.springt(plek) ? 0 : hup)) * u;
    }
    /** Dop at a run on this place of the road; vast = what he has with him (DOOS, MAP, LOEP or 0). */
    static void loper(Canvas c, Level lv, float x, float grond, float u, long plek, long tik, int hup, int stap, int vast) {
        int gang = gang(lv, plek, stap, hup);
        float voet = voeten(lv, grond, u, plek, hup);
        if (gang != 1) {
            Paint stof = Scene.fill(Papier.zacht);
            int k = (int) (tik % 3);
            c.drawRect(x - (13 + k * 2) * u, voet - (2 + k) * u, x - (11 + k) * u, voet - (1 + k) * u + (k == 2 ? 0 : u), stof);
            c.drawRect(x - (17 + k) * u, voet - (3 - k) * u, x - (16 + k) * u, voet - (2 - k) * u, stof);
        }
        String houding = vast == DOOS || vast == MAP ? gang == 1 ? Dop.DRAAG_LUCHT : gang == 2 ? Dop.DRAAG_LAND : Dop.DRAAG
                : vast == LOEP ? gang == 1 ? Dop.ZOEK_LUCHT : Dop.ZOEK : gang == 1 ? Dop.LUCHT : gang == 2 ? Dop.LAND : Dop.REN;
        Dop.teken(c, true, houding, (int) (tik % 60000), x, voet, u, false, Papier.inkt, Papier.accent);
    }

    /**
     * Everything but Dop. He is at this place of the road and in column held; the road is drawn up to column punt
     * and lies there as a plan after it. lucht = rows above the lowest road that are free of words, tik = how many
     * pictures the land has moved, sterren = he picks up stars. pen = the picture of the pencil at work, -1 = it
     * rests; gum = it is rubbing out. kleur = a line of ink below the drawn part, 0 for none; vlag = the place of the
     * finish, or GEEN.
     */
    static void land(Canvas c, Level lv, float l, float grond, float u, int kol, int lucht, long plek, int held, int punt, long tik, boolean sterren,
            long pen, boolean gum, int kleur, long vlag) {
        verf();
        long s = plek - held;
        // the sky passes by slower than the road, each cloud at its own distance from the next
        int[] hemel = LUCHT[lv.wereld(Level.stuk(plek))];
        for (int i = 0, n = lucht < 24 ? 0 : 2 + kol / 110, ver = kol + 40, top = Math.min(lucht - 6, 47); i < n; i++) {
            long weg = tik / 2 + i * ver / n + i * 9;
            prent(hemel[(int) Math.floorMod(weg / ver + i, (long) hemel.length)], 1, 0).teken(c, l + (kol + 20 - (int) (weg % ver)) * u,
                    grond - (i % 2 == 0 ? top : Math.min(top - 3, 39)) * u, u);
        }
        for (long r = Level.stuk(s); r * BLOK < s + punt; r++) {
            int[] rij = PLEKKEN[lv.soort(r)];
            for (int i = 0; i < rij.length; i++) {
                long hier = r * BLOK + rij[i], x = hier - s;
                // where the finish is nothing else stands
                float op = vlag != GEEN && Math.abs(hier - vlag) < 24 ? 0 : Math.min(klap((punt - 6 - x) / 14f), klap((x - 5) / 9f));
                if (op <= 0)
                    continue;
                int wat = lv.ding(r, i);
                prent(wat, op, wat == VLAG || wat == MOLEN ? (int) (tik % 8) : 0).teken(c, l + x * u, grond - lv.hoogte(hier) * u, u);
            }
        }
        if (vlag != GEEN && vlag - s < kol + 4)
            prent(EINDE, 1, (int) (tik % 8)).teken(c, l + (vlag - s) * u, grond - lv.hoogte(vlag) * u, u);
        if (kleur != 0)
            strook(c, lv, band, s, 0, Math.min(kol, punt), l, grond, u, streep(kleur));
        strook(c, lv, gedaan, s, 0, Math.min(kol, punt + 1), l, grond, u, hard);
        if (punt + 1 < kol)
            strook(c, lv, plan, s, punt + 1, kol, l, grond, u, hard);
        // stars to pick up on the way
        Paint goud = Scene.fill(Papier.GOUD);
        for (long i = Math.floorDiv(s, 38L); sterren && i * 38 < s + punt; i++) {
            long hier = i * 38 + 9;
            int x = (int) (hier - s), h = lv.hoogte(hier), y = Math.min(lucht - 4, (h == GAT ? 14 : h) + 34);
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
        if (punt >= kol + 12)
            return;
        int ph = lv.hoogte(s + punt);
        potlood(c, l + punt * u, grond - ((ph == GAT ? 12 : ph) + 1) * u, u, pen, gum);
    }
    private static final Paint verfje = new Paint();
    private static Paint streep(int kleur) {
        verfje.setFilterBitmap(false);
        verfje.setAntiAlias(false);
        verfje.setColor(kleur);
        return verfje;
    }
}
