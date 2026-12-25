package nl.duodeck;

import android.graphics.*;
import java.util.*;

/** Five colours taken from a cover, so the pop-up page always belongs to the box that stands on it. */
final class Kleuren {
    /** Strongest colour, a second one well away from it, a bright accent, and the pale and dark ends. */
    final int basis, tweede, fel, bleek, diep;
    private static final android.util.LruCache<String, Kleuren> kast = new android.util.LruCache<>(400);
    /** By colour: everything follows from that one, also when the ink changes. */
    private static final android.util.LruCache<Integer, Kleuren> effen = new android.util.LruCache<>(64);

    Kleuren(int basis, int tweede, int fel) {
        this.basis = basis;
        this.tweede = tweede;
        this.fel = fel;
        bleek = hsv(tint(basis), .16f, .97f);
        diep = hsv(tint(basis), .62f, .30f);
    }
    static float tint(int k) {
        float[] h = new float[3];
        Color.colorToHSV(k, h);
        return h[0];
    }
    static int hsv(float h, float s, float v) {
        return Color.HSVToColor(new float[] {((h % 360) + 360) % 360, Math.max(0, Math.min(1, s)), Math.max(0, Math.min(1, v))});
    }
    /** The same colour with a clamped strength, fit for large paper shapes. */
    static int maat(int k, float smin, float smax, float vmin, float vmax) {
        float[] h = new float[3];
        Color.colorToHSV(k, h);
        return hsv(h[0], Math.max(smin, Math.min(smax, h[1])), Math.max(vmin, Math.min(vmax, h[2])));
    }
    static Kleuren systeem(String code) {
        int k = Scene.systemColor(code);
        Kleuren q = effen.get(k);
        if (q != null)
            return q;
        float h = tint(k);
        q = new Kleuren(maat(k, .45f, .8f, .55f, .9f), hsv(h + 150, .5f, .8f), hsv(h + 45, .75f, .98f));
        effen.put(k, q);
        return q;
    }
    static Kleuren van(Catalog.Game g) {
        if (g == null)
            return systeem("");
        String k = Media.key(g);
        Kleuren q = kast.get(k);
        if (q != null)
            return q;
        Bitmap b = Media.get(g);
        if (b == null)
            return systeem(g.system);
        return bewaar(k, meet(b, Scene.systemColor(g.system)));
    }
    /** Measures a cover that has just been loaded, on any thread; the first measurement of a game stays. */
    static void meetVast(Catalog.Game g, Bitmap b) {
        String k = Media.key(g);
        if (kast.get(k) == null)
            bewaar(k, meet(b, Scene.systemColor(g.system)));
    }
    private static Kleuren bewaar(String k, Kleuren q) {
        synchronized (kast) {
            Kleuren eerst = kast.get(k);
            if (eerst != null)
                return eerst;
            kast.put(k, q);
            return q;
        }
    }
    static Kleuren meet(Bitmap b, int reserve) {
        final int n = 28;
        Bitmap klein = Bitmap.createScaledBitmap(b, n, n, true);
        if (klein.getConfig() == Bitmap.Config.HARDWARE) {
            Bitmap soft = klein.copy(Bitmap.Config.ARGB_8888, false);
            if (klein != b)
                klein.recycle();
            if (soft == null)
                return systeem2(reserve);
            klein = soft;
        }
        int[] v = new int[n * n];
        klein.getPixels(v, 0, n, 0, 0, n, n);
        // a copy of its own goes at once; a 28 x 28 source comes back as itself
        if (klein != b)
            klein.recycle();
        double[] gewicht = new double[24], x = new double[24], y = new double[24], s = new double[24], w = new double[24];
        double totaal = 0;
        float[] h = new float[3];
        for (int p : v) {
            Color.colorToHSV(p, h);
            if (h[1] < .2f || h[2] < .18f)
                continue;
            double g = h[1] * (.35 + .65 * h[2]);
            int i = (int) (h[0] / 15) % 24;
            gewicht[i] += g;
            x[i] += Math.cos(Math.toRadians(h[0])) * g;
            y[i] += Math.sin(Math.toRadians(h[0])) * g;
            s[i] += h[1] * g;
            w[i] += h[2] * g;
            totaal += g;
        }
        if (totaal < n * n * .025)
            return systeem2(reserve);
        int een = top(gewicht, null, 0), twee = top(gewicht, new int[] {een}, 3);
        int basis = bak(een, gewicht, x, y, s, w);
        int tweede = twee >= 0 && gewicht[twee] > totaal * .03 ? bak(twee, gewicht, x, y, s, w)
                                                                 : hsv(tint(basis) + 165, .5f, .82f);
        int fel = -1;
        double best = 0;
        for (int i = 0; i < 24; i++)
            if (afstand(i, een) >= 2 && (twee < 0 || afstand(i, twee) >= 2) && gewicht[i] > totaal * .012) {
                double q = s[i] / gewicht[i] * w[i] / gewicht[i] * Math.sqrt(gewicht[i]);
                if (q > best) {
                    best = q;
                    fel = i;
                }
            }
        return new Kleuren(maat(basis, .42f, .85f, .5f, .92f), maat(tweede, .4f, .85f, .5f, .95f),
                fel >= 0 ? maat(bak(fel, gewicht, x, y, s, w), .6f, .95f, .85f, 1f) : hsv(tint(basis) + 42, .75f, .98f));
    }
    private static Kleuren systeem2(int k) {
        float h = tint(k);
        return new Kleuren(maat(k, .3f, .6f, .5f, .85f), hsv(h + 150, .4f, .8f), hsv(h + 45, .7f, .98f));
    }
    private static int afstand(int a, int b) {
        int d = Math.abs(a - b);
        return Math.min(d, 24 - d);
    }
    private static int top(double[] g, int[] niet, int ver) {
        int best = -1;
        for (int i = 0; i < 24; i++) {
            if (niet != null && afstand(i, niet[0]) < ver)
                continue;
            if (g[i] > 0 && (best < 0 || g[i] > g[best]))
                best = i;
        }
        return best;
    }
    private static int bak(int i, double[] g, double[] x, double[] y, double[] s, double[] w) {
        return hsv((float) Math.toDegrees(Math.atan2(y[i], x[i])), (float) (s[i] / g[i]), (float) (w[i] / g[i]));
    }
}
