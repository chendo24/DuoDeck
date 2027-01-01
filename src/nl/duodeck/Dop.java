package nl.duodeck;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import java.io.*;
import java.util.*;

/**
 * Dop the felt-tip pen, the mascot. His pictures lie in assets/dop.bin (made by tests/dop.js) as numbers of
 * colours, so he always wears the ink of the owner. There are two of him: a large one for pages and
 * a small one, sixteen pixels high, for beside the covers and in labels.
 */
final class Dop {
    /** Milliseconds per picture. */
    static final int STAP = 90;
    static final String RUST = "rust", DICHT = "dicht", REN = "ren", LUCHT = "lucht", LAND = "land", JUICH = "juich", SLAAP = "slaap",
                        VAL = "val", KLIM = "klim", ZWAAI = "zwaai", KUNST = "kunst", ZIT = "zit", WARM = "warm", DRAAG = "draag",
                        DRAAG_LUCHT = "draaglucht", DRAAG_LAND = "draagland", ZOEK = "zoek", ZOEK_LUCHT = "zoeklucht";
    /** Cells from his feet to the top of his cap when he stands still. */
    static final int GROOT = 25, KLEIN = 16;

    private static final class Reeks {
        final int[] beelden;
        Reeks(int n) {
            beelden = new int[n];
        }
    }
    private static byte[] bron;
    private static int[] plek;
    private static final Map<String, Reeks> groot = new HashMap<>(), klein = new HashMap<>();
    /** The coloured pictures of the last while; about half a megabyte. */
    private static final LruCache<Long, Bitmap> beelden = new LruCache<Long, Bitmap>(512 * 1024) {
        @Override
        protected int sizeOf(Long k, Bitmap b) {
            return b.getAllocationByteCount();
        }
    };
    private static final int[] verf = new int[16];
    private static int verfInkt, verfAccent;

    private Dop() {}

    static void laad(Context c) {
        if (bron != null)
            return;
        try (InputStream in = c.getAssets().open("dop.bin")) {
            ByteArrayOutputStream uit = new ByteArrayOutputStream(60000);
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0;)
                uit.write(buf, 0, n);
            byte[] b = uit.toByteArray();
            int p = 0;
            for (Map<String, Reeks> set : Arrays.asList(groot, klein))
                for (int n = b[p++]; n > 0; n--) {
                    String naam = new String(b, p + 1, b[p], java.nio.charset.StandardCharsets.US_ASCII);
                    p += 1 + b[p];
                    Reeks r = new Reeks(b[p++] & 255);
                    for (int i = 0; i < r.beelden.length; i++, p += 2)
                        r.beelden[i] = twee(b, p);
                    set.put(naam, r);
                }
            plek = new int[twee(b, p)];
            p += 2;
            for (int i = 0; i < plek.length; i++) {
                plek[i] = p + 2;
                p += 2 + twee(b, p);
            }
            bron = b;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
    /** His small white icon in the status bar: dop_haalt, dop_klaar or dop_fout. */
    static int icoon(Context c, String naam) {
        if ("dop_haalt".equals(naam)) return R.drawable.dop_haalt;
        if ("dop_klaar".equals(naam)) return R.drawable.dop_klaar;
        if ("dop_fout".equals(naam)) return R.drawable.dop_fout;
        return android.R.drawable.stat_sys_download;
    }
    private static int twee(byte[] b, int p) {
        return (b[p] & 255) << 8 | b[p + 1] & 255;
    }
    private static Reeks reeks(boolean g, String wat) {
        Reeks r = (g ? groot : klein).get(wat);
        if (r == null)
            throw new IllegalArgumentException(wat);
        return r;
    }
    static int aantal(boolean g, String wat) {
        return reeks(g, wat).beelden.length;
    }
    /** How many cells the large one needs above his feet for this movement. */
    private static int hoog(String wat) {
        int uit = 0;
        for (int id : reeks(true, wat).beelden)
            uit = Math.max(uit, bron[plek[id] + 3] & 255);
        return uit;
    }
    private static Bitmap beeld(int id, int inkt, int accent) {
        long sleutel = ((long) inkt & 0xffffff) << 40 | ((long) accent & 0xffffff) << 16 | id;
        Bitmap b = beelden.get(sleutel);
        if (b != null)
            return b;
        if (verfInkt != inkt || verfAccent != accent || verf[1] == 0) {
            verfInkt = inkt;
            verfAccent = accent;
            int[] k = {0, inkt, 0xff10142a, accent, Scene.mix(accent, 0xff10142a, .25f), Scene.mix(accent, 0xffffffff, .45f), 0xfffcfdfe, 0xffc9d2df,
                    0xff8fa0bd, 0xffff9fb0, Papier.GOUD, 0xffa9b8cf, Scene.mix(inkt, 0xff8fa0bd, .4f), Scene.mix(accent, 0xffffffff, .34f),
                    Scene.mix(accent, 0xffffffff, .78f), Scene.mix(accent, 0xffffffff, .1f)};
            System.arraycopy(k, 0, verf, 0, 16);
        }
        int p = plek[id], w = bron[p] & 255, h = bron[p + 1] & 255;
        int[] v = new int[w * h];
        p += 4;
        for (int i = 0; i < v.length; p++) {
            int kleur = verf[bron[p] >> 4 & 15], tot = i + (bron[p] & 15) + 1;
            while (i < tot)
                v[i++] = kleur;
        }
        b = Bitmap.createBitmap(v, w, h, Bitmap.Config.ARGB_8888);
        beelden.put(sleutel, b);
        return b;
    }

    /** The picture of this moment for something that goes on and on; always the first one when animations are off. */
    static int tik(int stap) {
        return Motion.enabled() ? (int) (SystemClock.uptimeMillis() / stap % 1000000) : 0;
    }
    /** How long it is until tik(stap) gives the next picture. Waiting a whole stap would skip one now and then. */
    static int straks(int stap) {
        return (int) (stap - SystemClock.uptimeMillis() % stap);
    }
    /** Draws picture nr of a movement with his feet on voet; every cell of him is cel large. */
    static void teken(Canvas c, boolean g, String wat, int nr, float cx, float voet, float cel, boolean links, int inkt, int accent) {
        Reeks r = reeks(g, wat);
        int id = r.beelden[Math.floorMod(nr, r.beelden.length)], p = plek[id], w = bron[p] & 255, h = bron[p + 1] & 255, ax = bron[p + 2] & 255,
            ay = bron[p + 3] & 255;
        float l = cx - (links ? w - ax : ax) * cel, t = voet - ay * cel;
        Bitmap b = beeld(id, inkt, accent);
        if (!links) {
            Papier.punten(c, b, l, t, l + w * cel, t + h * cel, null);
            return;
        }
        c.save();
        c.scale(-1, 1, l + w * cel / 2, 0);
        Papier.punten(c, b, l, t, l + w * cel, t + h * cel, null);
        c.restore();
    }
    /** The small one, for places where every pixel counts. maat is the height of sixteen cells. */
    static void klein(Canvas c, String wat, int nr, float cx, float voet, float maat, boolean links) {
        teken(c, false, wat, nr, cx, voet, maat / 16, links, Papier.inkt, Papier.accent);
    }
    /** About maat high: the large one as soon as there is room for his details, otherwise the small one. */
    static void teken(Canvas c, String wat, int nr, float cx, float voet, float maat, boolean links) {
        float cel = cel(c, maat);
        teken(c, cel > 0, wat, nr, cx, voet, cel > 0 ? cel : maat / 16, links, Papier.inkt, Papier.accent);
    }
    /** Cell size of the large one for this height, or 0 when the small one belongs there. */
    static float cel(Canvas c, float maat) {
        float s = Papier.schaal(c), half = Math.max(1, Papier.korrel / 2), dev = maat * s;
        int n = Math.round(dev / GROOT / half);
        while (n > 0 && n * half * GROOT > dev * 1.1f) n--;
        return n * half < Papier.korrel * .99f ? 0 : n * half / s;
    }

    /**
     * He lives on a page of his own accord: cheers when there is something to cheer about, looks around,
     * and every now and then blows himself a balloon. Where that does not fit below ruimte, the height that is
     * free above his feet, he waves. Asks host for the next picture only when it differs.
     */
    static void leef(Canvas c, View host, long begin, boolean blij, float cx, float voet, float ruimte, float cel, boolean links) {
        if (!Motion.enabled()) {
            teken(c, true, blij ? ZWAAI : RUST, 0, cx, voet, cel, links, Papier.inkt, Papier.accent);
            return;
        }
        boolean ballon = hoog(KUNST) * cel <= ruimte;
        int t = (int) ((SystemClock.uptimeMillis() - begin) / STAP), juich = blij ? aantal(true, JUICH) : 0, rust = aantal(true, RUST),
            kunst = ballon ? aantal(true, KUNST) : aantal(true, ZWAAI) * 5;
        String wat;
        int nr;
        if (t < juich) {
            wat = JUICH;
            nr = t;
        } else {
            int q = Math.floorMod(t - juich, rust / 2 + kunst + rust * 2);
            boolean trekt = q >= rust / 2 && q < rust / 2 + kunst;
            wat = trekt ? ballon ? KUNST : ZWAAI : RUST;
            nr = trekt ? q - rust / 2 : q < rust / 2 ? q : (q - rust / 2 - kunst) % rust;
        }
        teken(c, true, wat, nr, cx, voet, cel, links, Papier.inkt, Papier.accent);
        if (host == null)
            return;
        long tot = STAP - (SystemClock.uptimeMillis() - begin) % STAP;
        if (RUST.equals(wat)) {
            int[] b = reeks(true, RUST).beelden;
            for (int i = nr; i + 1 < b.length && b[i + 1] == b[nr]; i++)
                tot += STAP;
            Motion.sier(host, tot);
        } else
            Motion.straks(host, tot);
    }
}
