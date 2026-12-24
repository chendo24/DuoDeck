package nl.duodeck;

import android.graphics.Bitmap;
import java.util.Random;

/** A tiny pixel canvas on which the paper decors are drawn. Runs off the UI thread. */
final class Stip {
    final int w, h;
    final int[] v;
    Stip(int w, int h) {
        this.w = w;
        this.h = h;
        v = new int[w * h];
    }
    void zet(int x, int y, int k) {
        if (x >= 0 && y >= 0 && x < w && y < h)
            v[y * w + x] = k;
    }
    int lees(int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h ? v[y * w + x] : 0;
    }
    void vlak(int x, int y, int b, int ho, int k) {
        for (int yy = Math.max(0, y); yy < Math.min(h, y + ho); yy++)
            for (int xx = Math.max(0, x); xx < Math.min(w, x + b); xx++) v[yy * w + xx] = k;
    }
    /** Checkered fill, the only half tone paper knows. */
    void raster(int x, int y, int b, int ho, int k) {
        for (int yy = Math.max(0, y); yy < Math.min(h, y + ho); yy++)
            for (int xx = Math.max(0, x); xx < Math.min(w, x + b); xx++)
                if (((xx + yy) & 1) == 0)
                    v[yy * w + xx] = k;
    }
    void rond(double cx, double cy, double r, int k) {
        ovaal(cx, cy, r, r, k);
    }
    void ovaal(double cx, double cy, double rx, double ry, int k) {
        for (int y = (int) (cy - ry - 1); y <= cy + ry + 1; y++)
            for (int x = (int) (cx - rx - 1); x <= cx + rx + 1; x++) {
                double a = (x + .5 - cx) / rx, b = (y + .5 - cy) / ry;
                if (a * a + b * b <= 1)
                    zet(x, y, k);
            }
    }
    void lijn(double x0, double y0, double x1, double y1, int dik, int k) {
        int n = (int) Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= n; i++) {
            int x = (int) Math.round(x0 + (x1 - x0) * i / n), y = (int) Math.round(y0 + (y1 - y0) * i / n);
            vlak(x - dik / 2, y - dik / 2, dik, dik, k);
        }
    }
    /** Filled polygon, points as x0, y0, x1, y1, ... */
    void veelhoek(int k, double... p) {
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (int i = 1; i < p.length; i += 2) {
            lo = Math.min(lo, p[i]);
            hi = Math.max(hi, p[i]);
        }
        int n = p.length / 2;
        for (int y = Math.max(0, (int) lo); y <= Math.min(h - 1, (int) hi); y++) {
            double yy = y + .5;
            double[] s = new double[n];
            int q = 0;
            for (int i = 0, j = n - 1; i < n; j = i++) {
                double ya = p[i * 2 + 1], yb = p[j * 2 + 1];
                if (ya <= yy && yb > yy || yb <= yy && ya > yy)
                    s[q++] = p[i * 2] + (yy - ya) / (yb - ya) * (p[j * 2] - p[i * 2]);
            }
            java.util.Arrays.sort(s, 0, q);
            for (int i = 0; i + 1 < q; i += 2)
                for (int x = (int) Math.round(s[i]); x < Math.round(s[i + 1]); x++) zet(x, y, k);
        }
    }
    /** Rolling ground from side to side: base line, height of the waves, and a darker cut at the foot. */
    void heuvels(int y, int hoog, double breed, double begin, int k, int onder, int bodem) {
        for (int x = 0; x < w; x++) {
            double q = Math.sin(x / breed + begin) * .6 + Math.sin(x / breed * 2.3 + begin * 1.7) * .4;
            int t = y - (int) Math.round((q * .5 + .5) * hoog / 2) * 2;
            for (int yy = Math.max(0, t); yy < Math.min(h, bodem); yy++) v[yy * w + x] = yy > t + hoog * .8 ? onder : k;
        }
    }
    /** Little picture: every string is a row, every letter a colour from the pairs that follow. */
    void prent(int x, int y, int schaal, String[] rijen, Object... kleuren) {
        for (int r = 0; r < rijen.length; r++)
            for (int i = 0; i < rijen[r].length(); i++) {
                char c = rijen[r].charAt(i);
                for (int q = 0; q + 1 < kleuren.length; q += 2)
                    if ((Character) kleuren[q] == c)
                        vlak(x + i * schaal, y + r * schaal, schaal, schaal, (Integer) kleuren[q + 1]);
            }
    }
    /** Copies another picture on top, optionally mirrored. */
    void plak(Stip s, int x, int y, boolean spiegel) {
        for (int yy = 0; yy < s.h; yy++)
            for (int xx = 0; xx < s.w; xx++) {
                int k = s.v[yy * s.w + (spiegel ? s.w - 1 - xx : xx)];
                if (k != 0)
                    zet(x + xx, y + yy, k);
            }
    }
    /** The white edge that scissors leave around everything that pops up. */
    void knip(int k) {
        int[] o = v.clone();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (o[y * w + x] == 0 && (vol(o, x - 1, y) || vol(o, x + 1, y) || vol(o, x, y - 1) || vol(o, x, y + 1)
                                || vol(o, x - 1, y - 1) || vol(o, x + 1, y - 1)))
                    v[y * w + x] = k;
    }
    private boolean vol(int[] o, int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h && o[y * w + x] != 0;
    }
    /** Shades the right hand side of whatever is drawn, as light falls from the top left. */
    void schaduw(int diep, double sterk) {
        int[] o = v.clone();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int k = o[y * w + x];
                if (k != 0 && (lees(o, x + 1, y) == 0 || lees(o, x + 2, y) == 0))
                    v[y * w + x] = Scene.mix(k, diep, (float) sterk);
            }
    }
    private int lees(int[] o, int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h ? o[y * w + x] : 1;
    }
    Bitmap beeld() {
        return Bitmap.createBitmap(v, w, h, Bitmap.Config.ARGB_8888);
    }
    static Random dobbel(String zaad) {
        return new Random(zaad.hashCode() * 2654435761L);
    }
}
