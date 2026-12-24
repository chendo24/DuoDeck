package nl.duodeck;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Ruitjespapier: every surface of the shop is drawn as paper in a squared notebook. Corners are cut in
 * pixel steps, shadows are hard, and light always falls from the top left. One paper pixel is a fixed
 * number of screen pixels, whatever the scale of the canvas, so all screens share the same grain.
 */
final class Papier {
    static final int LICHT = 0, DONKER = 1;
    // Day colours; thema() swaps the set. "inkt" is the pen, "accent" the ink the owner picked.
    static int papier = 0xffe9edf2, lijn = 0xffcdd7e4, punt = 0xffb4c2d6, kaart = 0xfffcfdfe, map = 0xffc3cfdf,
               inkt = 0xff151a35, inkt2 = 0xff434b72, rand = 0xff151a35, zacht = 0xffa9b8cf,
               schaduw = 0xff8fa0bd, accent = 0xffff6242, accentTekst = 0xffc2391c, opAccent = 0xff10142a,
               strook = 0xff151a35, strookTekst = 0xfff6f8fb, knip = 0xfffcfdfe;
    static final int GOED = 0xff22c07a, GOUD = 0xffffc62e, MIS = 0xffff4d5e;
    static final int[] INKTEN = {0xffff6242, 0xffff5470, 0xffff86c8, 0xffe58bff, 0xffb79bff, 0xff93a4ff,
            0xff5cb4ff, 0xff4fd2ff, 0xff35dccb, 0xff33e0a1, 0xff7bdc5a, 0xffb9e03a, 0xffffd92e, 0xffffb52e,
            0xffdfa772, 0xffb7c3d8};
    static final String[] INKTNAMEN = {"Oranje", "Koraal", "Roze", "Lila", "Paars", "Korenblauw", "Hemelsblauw",
            "IJsblauw", "Turquoise", "Mint", "Gras", "Limoen", "Geel", "Goud", "Kraft", "Potloodgrijs"};
    static int inktkleur;
    /** Screen pixels per paper pixel. */
    static float korrel = 4f;

    static void thema(boolean nacht) {
        accent = INKTEN[Math.floorMod(inktkleur, INKTEN.length)];
        opAccent = 0xff10142a;
        if (nacht) {
            papier = 0xff000000;
            lijn = 0xff0b2a22;
            punt = 0xff1f6b52;
            kaart = 0xff0a1f19;
            map = 0xff0b2a22;
            inkt = 0xffc9ffe9;
            inkt2 = 0xff74cfab;
            rand = 0xff3fbf92;
            zacht = 0xff1f6b52;
            schaduw = 0xff0c3a2c;
            strook = 0xffc9ffe9;
            strookTekst = 0xff02120c;
            knip = 0xffc9ffe9;
            accentTekst = Scene.mix(accent, 0xffffffff, .22f);
        } else {
            papier = 0xffe9edf2;
            lijn = 0xffcdd7e4;
            punt = 0xffb4c2d6;
            kaart = 0xfffcfdfe;
            map = 0xffc3cfdf;
            inkt = 0xff151a35;
            inkt2 = 0xff434b72;
            rand = 0xff151a35;
            zacht = 0xffa9b8cf;
            schaduw = 0xff8fa0bd;
            strook = 0xff151a35;
            strookTekst = 0xfff6f8fb;
            knip = 0xfffcfdfe;
            accentTekst = leesbaar(accent, papier);
        }
        ruit = null;
    }
    /** Darkens a colour until it can carry small text on the given background. */
    static int leesbaar(int kleur, int achter) {
        int k = kleur;
        for (int i = 0; i < 14 && contrast(k, achter) < 4.6; i++)
            k = Scene.mix(k, 0xff10142a, .12f);
        return k;
    }
    static double contrast(int a, int b) {
        double x = licht(a) + .05, y = licht(b) + .05;
        return x > y ? x / y : y / x;
    }
    static double licht(int k) {
        return .2126 * lin(Color.red(k)) + .7152 * lin(Color.green(k)) + .0722 * lin(Color.blue(k));
    }
    private static double lin(int v) {
        double s = v / 255.0;
        return s <= .03928 ? s / 12.92 : Math.pow((s + .055) / 1.055, 2.4);
    }
    /** Ink or white, whichever reads best on this colour. */
    static int op(int vul) {
        return contrast(0xff10142a, vul) >= contrast(0xffffffff, vul) ? 0xff10142a : 0xffffffff;
    }

    static void laad(Context c) {
        android.util.DisplayMetrics d = c.getResources().getDisplayMetrics();
        korrel = Math.max(2f, Math.min(6f, Math.round(Math.min(d.widthPixels, d.heightPixels) / 270f)));
        if (!prenten.isEmpty())
            return;
        try (BufferedReader in = new BufferedReader(
                     new InputStreamReader(c.getAssets().open("prenten.txt"), StandardCharsets.UTF_8))) {
            String naam = null, regel;
            StringBuilder beeld = new StringBuilder();
            while ((regel = in.readLine()) != null) {
                if (regel.startsWith(";"))
                    continue;
                if (regel.startsWith("#")) {
                    if (naam != null)
                        prenten.put(naam, beeld.toString());
                    naam = regel.substring(1);
                    beeld.setLength(0);
                } else
                    beeld.append(regel);
            }
            if (naam != null)
                prenten.put(naam, beeld.toString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- Paper pixels ----
    private static final Matrix meet = new Matrix();
    private static final float[] waarden = new float[9];
    /** Size of one paper pixel in the units of this canvas. */
    static float px(Canvas c) {
        return korrel / schaal(c);
    }
    @SuppressWarnings("deprecation")
    static float schaal(Canvas c) {
        c.getMatrix(meet);
        meet.getValues(waarden);
        float s = (float) Math.hypot(waarden[Matrix.MSCALE_X], waarden[Matrix.MSKEW_Y]);
        return s <= .0001f ? 1f : s;
    }
    /** After px() or schaal(): the nearest x and y that fall on a whole screen pixel. */
    static float stipX(float x) {
        float s = waarden[Matrix.MSCALE_X];
        return waarden[Matrix.MSKEW_X] != 0 || s <= .0001f ? x
                : (Math.round(x * s + waarden[Matrix.MTRANS_X]) - waarden[Matrix.MTRANS_X]) / s;
    }
    static float stipY(float y) {
        float s = waarden[Matrix.MSCALE_Y];
        return waarden[Matrix.MSKEW_Y] != 0 || s <= .0001f ? y
                : (Math.round(y * s + waarden[Matrix.MTRANS_Y]) - waarden[Matrix.MTRANS_Y]) / s;
    }
    private static final int[][] TRAP = {{}, {1}, {2, 1}, {3, 1, 1}, {4, 2, 1, 1}, {5, 3, 2, 1, 1}};
    static int stappen(float straal, float px, float w, float h) {
        int n = Math.round(straal / px * .5f);
        if (straal > px * .5f)
            n = Math.max(1, n);
        while (n > 0 && Math.min(w, h) < n * 2.6f * px) n--;
        return Math.max(0, Math.min(5, n));
    }
    /** Adds a rectangle whose corners are cut in pixel steps. */
    static void vorm(Path p, float l, float t, float r, float b, int n, float px) {
        int[] s = TRAP[Math.max(0, Math.min(5, n))];
        if (s.length == 0) {
            p.addRect(l, t, r, b, Path.Direction.CW);
            return;
        }
        int m = s.length;
        p.moveTo(l + s[0] * px, t);
        p.lineTo(r - s[0] * px, t);
        for (int i = 0; i < m; i++) {
            float y = t + (i + 1) * px;
            p.lineTo(r - s[i] * px, y);
            p.lineTo(r - (i + 1 < m ? s[i + 1] : 0) * px, y);
        }
        for (int i = m - 1; i >= 0; i--) {
            float y = b - (i + 1) * px;
            p.lineTo(r - (i + 1 < m ? s[i + 1] : 0) * px, y);
            p.lineTo(r - s[i] * px, y);
        }
        p.lineTo(r - s[0] * px, b);
        p.lineTo(l + s[0] * px, b);
        for (int i = 0; i < m; i++) {
            float y = b - (i + 1) * px;
            p.lineTo(l + s[i] * px, y);
            p.lineTo(l + (i + 1 < m ? s[i + 1] : 0) * px, y);
        }
        for (int i = m - 1; i >= 0; i--) {
            float y = t + (i + 1) * px;
            p.lineTo(l + (i + 1 < m ? s[i + 1] : 0) * px, y);
            p.lineTo(l + s[i] * px, y);
        }
        p.close();
    }
    static Path vorm(Canvas c, RectF r, float straal) {
        float px = px(c);
        Path p = new Path();
        vorm(p, r.left, r.top, r.right, r.bottom, stappen(straal, px, r.width(), r.height()), px);
        return p;
    }
    /** Drop-in for drawRoundRect: the same rectangle, cut out of paper. */
    static void vlak(Canvas c, float l, float t, float r, float b, float straal, Paint verf) {
        float px = px(c);
        if (verf.getStyle() == Paint.Style.STROKE) {
            rand(c, l, t, r, b, straal, verf.getStrokeWidth(), verf);
            return;
        }
        int n = stappen(straal, px, r - l, b - t);
        l = stipX(l);
        t = stipY(t);
        r = stipX(r);
        b = stipY(b);
        if (n == 0) {
            c.drawRect(l, t, r, b, verf);
            return;
        }
        Path p = new Path();
        vorm(p, l, t, r, b, n, px);
        c.drawPath(p, verf);
    }
    static void vlak(Canvas c, float l, float t, float r, float b, float rx, float ry, Paint verf) {
        vlak(c, l, t, r, b, Math.min(rx, ry), verf);
    }
    static void vlak(Canvas c, RectF r, float rx, float ry, Paint verf) {
        vlak(c, r.left, r.top, r.right, r.bottom, Math.min(rx, ry), verf);
    }
    static void rondom(Canvas c, Path p, RectF r, float rx, float ry) {
        rondom(c, p, r.left, r.top, r.right, r.bottom, rx, ry);
    }
    static void rondom(Canvas c, Path p, float l, float t, float r, float b, float rx, float ry) {
        float px = px(c);
        vorm(p, stipX(l), stipY(t), stipX(r), stipY(b), stappen(Math.min(rx, ry), px, r - l, b - t), px);
    }
    static void vlak(Canvas c, RectF r, float straal, Paint verf) {
        vlak(c, r.left, r.top, r.right, r.bottom, straal, verf);
    }
    static void vlak(Canvas c, RectF r, float straal, int kleur) {
        vlak(c, r.left, r.top, r.right, r.bottom, straal, Scene.fill(kleur));
    }
    /** Outline of whole or half paper pixels, centred on the edge like a normal stroke. */
    static void rand(Canvas c, float l, float t, float r, float b, float straal, float dik, Paint verf) {
        float px = px(c), d = dik < px * .62f ? px * .5f : Math.max(1, Math.round(dik / px)) * px, h = d / 2;
        Paint q = new Paint(verf);
        q.setStyle(Paint.Style.FILL);
        Path p = new Path();
        p.setFillType(Path.FillType.EVEN_ODD);
        int n = stappen(straal, px, r - l, b - t);
        float bl = stipX(l - h), bt = stipY(t - h), br = stipX(r + h), bb = stipY(b + h);
        vorm(p, bl, bt, br, bb, n, px);
        if (r - l > d && b - t > d)
            vorm(p, bl + d, bt + d, br - d, bb - d, n, px);
        c.drawPath(p, q);
    }
    static void rand(Canvas c, RectF r, float straal, float dik, int kleur) {
        rand(c, r.left, r.top, r.right, r.bottom, straal, dik, Scene.fill(kleur));
    }

    /** A paper card with outline and a hard shadow of the given height in paper pixels. */
    static void kaart(Canvas c, RectF r, float straal, int vul, int lijnkleur, float hoogte) {
        float px = px(c);
        if (hoogte > 0)
            vlak(c, r.left + hoogte * px, r.top + hoogte * px, r.right + hoogte * px, r.bottom + hoogte * px,
                    straal, Scene.fill(schaduw));
        vlak(c, r, straal, vul);
        if (lijnkleur != 0) {
            RectF q = new RectF(r);
            q.inset(px / 2, px / 2);
            rand(c, q, straal, px, lijnkleur);
        }
    }
    /** A thick push button. druk 0 = up, 1 = pushed into the page. */
    static RectF knop(Canvas c, RectF r, float straal, int vul, float dikte, float druk) {
        float px = px(c), d = dikte * px, y = d * Math.max(0, Math.min(1, druk));
        RectF boven = new RectF(r.left, r.top + y, r.right, r.bottom - d + y);
        vlak(c, r.left, r.top + d, r.right, r.bottom, straal, Scene.fill(rand));
        RectF zij = new RectF(r.left + px, r.top + d, r.right - px, r.bottom - px);
        vlak(c, zij, Math.max(0, straal - px), Scene.mix(vul, 0xff10142a, Scene.night ? .45f : .28f));
        vlak(c, boven, straal, rand);
        RectF in = new RectF(boven);
        in.inset(px, px);
        vlak(c, in, Math.max(0, straal - px), vul);
        // light from the top left
        c.drawRect(in.left + straal * .5f + px, in.top, in.right - straal * .5f - px, in.top + px,
                Scene.fill(Scene.mix(vul, 0xffffffff, Scene.night || licht(vul) < .1 ? .18f : .5f)));
        return in;
    }
    /** Controller key: L1, R2, A, X. Returns its width. */
    static float toets(Canvas c, String naam, float cx, float cy, float h, boolean donker) {
        float px = px(c), w = toetsBreed(naam, h);
        RectF r = new RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
        int vul = donker ? strook : kaart, tekst = donker ? strookTekst : inkt;
        vlak(c, r.left, r.top + px, r.right, r.bottom + px, h * .3f, Scene.fill(donker ? schaduw : rand));
        vlak(c, r, h * .3f, vul);
        RectF q = new RectF(r);
        q.inset(px / 2, px / 2);
        rand(c, q, h * .3f, px, donker ? strook : rand);
        Scene.text(c, naam, cx, cy, h * .72f, w, tekst, Scene.bold, true);
        return w;
    }
    static float toetsBreed(String naam, float h) {
        return naam.length() <= 1 ? h : h * (.55f + .42f * naam.length());
    }

    // ---- Squared paper, ruler, cutting line ----
    private static Bitmap ruit;
    private static int ruitPapier;
    static Paint ruitjes(Canvas c, int vel, int lijnkleur, int puntkleur, float cel, float ox, float oy) {
        final int n = 12;
        if (ruit == null || ruitPapier != (vel ^ lijnkleur * 31 ^ puntkleur * 17)) {
            int[] v = new int[n * n];
            Arrays.fill(v, vel);
            for (int i = 0; i < n; i++) {
                v[i] = lijnkleur;
                v[i * n] = lijnkleur;
            }
            v[0] = puntkleur;
            ruit = Bitmap.createBitmap(v, n, n, Bitmap.Config.ARGB_8888);
            ruitPapier = vel ^ lijnkleur * 31 ^ puntkleur * 17;
        }
        BitmapShader s = new BitmapShader(ruit, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        Matrix m = new Matrix();
        float k = cel > 0 ? cel / n : px(c);
        m.setScale(k, k);
        m.postTranslate(ox, oy);
        s.setLocalMatrix(m);
        Paint p = new Paint();
        p.setFilterBitmap(false);
        p.setShader(s);
        return p;
    }
    private static final Map<Integer, Bitmap> rafels = new HashMap<>();
    /**
     * Worn edge of paper, six pixels deep. x, y = start of the edge, lang = its length; kant 0 top, 1 bottom,
     * 2 left, 3 right.
     */
    static void rafel(Canvas c, float x, float y, float lang, int kleur, int kant) {
        Bitmap b = rafels.get(kleur);
        if (b == null) {
            int[] v = new int[4 * 6];
            int[] dicht = {15, 15, 7, 10, 5, 1};
            for (int r = 0; r < 6; r++)
                for (int k = 0; k < 4; k++)
                    v[r * 4 + k] = (dicht[r] >> (k + r % 2 * 2) % 4 & 1) != 0 ? kleur | 0xff000000 : 0;
            if (rafels.size() > 12)
                rafels.clear();
            rafels.put(kleur, b = Bitmap.createBitmap(v, 4, 6, Bitmap.Config.ARGB_8888));
        }
        float px = px(c);
        BitmapShader s = new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(px, px);
        s.setLocalMatrix(m);
        Paint p = new Paint();
        p.setFilterBitmap(false);
        p.setShader(s);
        c.save();
        c.translate(x, y);
        if (kant == 1)
            c.scale(1, -1);
        else if (kant >= 2) {
            c.rotate(90);
            c.scale(1, kant == 2 ? -1 : 1);
        }
        c.drawRect(0, 0, lang, px * 6, p);
        c.restore();
    }
    static void vel(Canvas c, float l, float t, float r, float b) {
        c.drawRect(l, t, r, b, ruitjes(c, papier, lijn, punt, 0, l, t));
    }
    /** The ruler that carries every shelf. Ticks count in paper pixels. */
    static void liniaal(Canvas c, float l, float t, float r, float hoog) {
        float px = px(c);
        c.drawRect(l + px * 2, t + px * 2, r + px * 2, t + hoog + px * 2, Scene.fill(schaduw));
        c.drawRect(l, t, r, t + hoog, Scene.fill(rand));
        c.drawRect(l + px, t + px, r - px, t + hoog - px, Scene.fill(kaart));
        Paint p = Scene.fill(rand);
        int i = 0;
        for (float x = l + px * 4; x < r - px * 3; x += px * 4, i++) {
            float d = i % 5 == 0 ? px * 3 : px * 1.5f;
            c.drawRect(x, t + px, x + px * .75f, t + px + Math.min(d, hoog - px * 2), p);
        }
    }
    /** Cutting line that walks around the chosen thing. fase counts in dashes. */
    static void kniplijn(Canvas c, RectF r, int kleur, float fase) {
        float px = px(c), d = px * 3, stap = d * 2;
        Paint p = Scene.fill(kleur);
        float o = (fase % 1f) * stap;
        for (float x = r.left - stap + o; x < r.right; x += stap) {
            float a = Math.max(r.left, x), b = Math.min(r.right, x + d);
            if (b > a)
                c.drawRect(a, r.top, b, r.top + px, p);
            float a2 = r.left + r.right - b, b2 = r.left + r.right - a;
            if (b > a)
                c.drawRect(a2, r.bottom - px, b2, r.bottom, p);
        }
        for (float y = r.top - stap + o; y < r.bottom; y += stap) {
            float a = Math.max(r.top, y), b = Math.min(r.bottom, y + d);
            if (b > a)
                c.drawRect(r.right - px, a, r.right, b, p);
            float a2 = r.top + r.bottom - b, b2 = r.top + r.bottom - a;
            if (b > a)
                c.drawRect(r.left, a2, r.left + px, b2, p);
        }
    }
    /** Coloured spine with wire binding along the left edge of a notebook page. */
    static void spiraal(Canvas c, float l, float t, float b, float breed) {
        float px = px(c);
        c.drawRect(l, t, l + breed, b, Scene.fill(accent));
        c.drawRect(l + breed, t, l + breed + px, b, Scene.fill(rand));
        float stap = px * 11, n = Math.max(1, (float) Math.floor((b - t) / stap)), y = t + ((b - t) - n * stap) / 2;
        for (int i = 0; i < n; i++, y += stap) {
            float my = y + stap / 2;
            c.drawRect(l + breed - px * 2, my - px, l + breed + px * 4, my, Scene.fill(knip));
            c.drawRect(l + breed - px * 2, my, l + breed + px * 4, my + px, Scene.fill(rand));
            c.drawRect(l + breed + px * 3, my - px * 1.5f, l + breed + px * 5.5f, my + px * 1.5f, Scene.fill(rand));
        }
    }
    /** Ink line with a strip of the owner's colour, the edge of a page heading. */
    static void lat(Canvas c, float x, float y, float w, float h) {
        c.drawRect(x, y, x + w, y + h, Scene.fill(rand));
        c.drawRect(x, y, x + w * .22f, y + h, Scene.fill(accent));
    }
    /** Strip of tape at a slight angle. */
    static void tape(Canvas c, float cx, float cy, float w, float h, float graden, int kleur) {
        float px = px(c);
        c.save();
        c.rotate(graden, cx, cy);
        Paint p = Scene.fill((0xc8 << 24) | kleur & 0xffffff);
        Path q = new Path();
        float l = cx - w / 2, r = cx + w / 2, t = cy - h / 2, b = cy + h / 2;
        q.moveTo(l, t);
        q.lineTo(r, t);
        for (float y = t; y < b; y += px * 2) {
            q.lineTo(r - px, y + px);
            q.lineTo(r, Math.min(b, y + px * 2));
        }
        q.lineTo(l, b);
        for (float y = b; y > t; y -= px * 2) {
            q.lineTo(l + px, y - px);
            q.lineTo(l, Math.max(t, y - px * 2));
        }
        q.close();
        c.drawPath(q, p);
        c.restore();
    }
    /** Progress as coloured squares on a line of squared paper. deel < 0 = busy without a known end. */
    static void balk(Canvas c, RectF r, float deel, int kleur) {
        float px = px(c);
        c.drawRect(r, Scene.fill(rand));
        RectF in = new RectF(r.left + px * .5f, r.top + px * .5f, r.right - px * .5f, r.bottom - px * .5f);
        c.drawRect(in, Scene.fill(kaart));
        float hok = Math.max(px * 2, in.height()), n = Math.max(1, Math.round(in.width() / hok));
        hok = in.width() / n;
        float gat = px * .5f;
        int vol = Math.round(Math.max(0, Math.min(1, deel)) * n);
        int loop = deel < 0 ? (int) (android.os.SystemClock.uptimeMillis() / 90 % (long) (n + 4)) : 0;
        Paint p = Scene.fill(kleur);
        for (int i = 0; i < n; i++)
            if (deel < 0 ? i <= loop && i > loop - 4 : i < vol)
                c.drawRect(in.left + i * hok + gat, in.top + gat, in.left + (i + 1) * hok - gat, in.bottom - gat, p);
    }
    /** Pixel starburst for a score. */
    static void ster(Canvas c, float cx, float cy, float straal, String tekst) {
        float px = px(c);
        int n = Math.max(6, Math.round(straal / px));
        Bitmap b = sterren.get(n);
        if (b == null) {
            int s = n * 2 + 1;
            b = Bitmap.createBitmap(s, s, Bitmap.Config.ALPHA_8);
            Bitmap argb = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            for (int y = 0; y < s; y++)
                for (int x = 0; x < s; x++) {
                    double dx = x - n, dy = y - n, a = Math.atan2(dy, dx), d = Math.hypot(dx, dy);
                    if (d <= n * (.93 + .07 * Math.cos(a * 10)))
                        argb.setPixel(x, y, 0xffffffff);
                }
            b = argb;
            sterren.put(n, b);
        }
        Paint p = new Paint();
        p.setFilterBitmap(false);
        float h = (n + .5f) * px;
        p.setColorFilter(new PorterDuffColorFilter(rand, PorterDuff.Mode.SRC_IN));
        c.drawBitmap(b, null, new RectF(cx - h, cy - h, cx + h, cy + h), p);
        h -= px * 1.2f;
        p.setColorFilter(new PorterDuffColorFilter(accent, PorterDuff.Mode.SRC_IN));
        c.drawBitmap(b, null, new RectF(cx - h, cy - h, cx + h, cy + h), p);
        Scene.text(c, tekst, cx, cy, straal * .92f, straal * 1.7f, opAccent, Scene.display, true);
    }
    private static final Map<Integer, Bitmap> sterren = new HashMap<>();

    // ---- Pixel pictures ----
    static final Map<String, String> prenten = new HashMap<>();
    private static final android.util.LruCache<String, Bitmap> beelden = new android.util.LruCache<>(260);
    static boolean heeft(String naam) {
        return prenten.containsKey(naam);
    }
    /** k = line, a = colour, w = white parts. 0 leaves that part open. */
    static Bitmap prent(String naam, int k, int a, int w) {
        String s = prenten.get(naam);
        if (s == null)
            return null;
        String id = naam + k + ' ' + a + ' ' + w;
        Bitmap b = beelden.get(id);
        if (b != null)
            return b;
        int[] v = new int[256];
        for (int i = 0; i < Math.min(256, s.length()); i++)
            switch (s.charAt(i)) {
                case 'k': v[i] = k; break;
                case 'a':
                case 'b': v[i] = a; break;
                case 'w': v[i] = naam.startsWith("kr_") ? 0xfff3c78c : w; break;
                case 'e': v[i] = 0xffffffff; break;
                case 'p': v[i] = 0xff10142a; break;
                case 'o': v[i] = 0xffd79f63; break;
                case 's': v[i] = 0xffc9d2df; break;
                case 'g': v[i] = 0xffff9fb0; break;
                case 'h': v[i] = 0xffe6788c; break;
                case 'd': v[i] = a == 0 ? 0 : Scene.mix(a, 0xff10142a, .25f); break;
                default: v[i] = 0;
            }
        b = Bitmap.createBitmap(v, 16, 16, Bitmap.Config.ARGB_8888);
        beelden.put(id, b);
        return b;
    }
    static void prent(Canvas c, String naam, float cx, float cy, float maat, int k, int a, int w) {
        Bitmap b = prent(naam, k, a, w);
        if (b != null)
            heel(c, b, cx, cy, maat);
    }
    /** Centres a small picture and scales it by a whole number, so every pixel is equally large. */
    static void heel(Canvas c, Bitmap b, float cx, float cy, float maat) {
        float s = schaal(c);
        int keer = Math.max(1, Math.round(maat * s / b.getHeight()));
        float h = b.getHeight() * keer / s, w = b.getWidth() * keer / s;
        float l = stipX(cx - w / 2), t = stipY(cy - h / 2);
        punten(c, b, l, t, l + w, t + h, null);
    }
    /** The usual coloured picture in the owner's ink. */
    static void prent(Canvas c, String naam, float cx, float cy, float maat) {
        prent(c, naam, cx, cy, maat, inkt, accent, Scene.night ? 0xff1f6b52 : 0xffffffff);
    }
    /** Draws a small bitmap as hard pixels. */
    static void punten(Canvas c, Bitmap b, float l, float t, float r, float o, Paint extra) {
        Paint p = extra == null ? new Paint() : new Paint(extra);
        p.setFilterBitmap(false);
        p.setAntiAlias(false);
        c.drawBitmap(b, null, new RectF(l, t, r, o), p);
    }
    /** Console picture turned into pixels. False when there is none for this system. */
    static boolean console(Canvas c, String code, float cx, float cy, float maat) {
        if ("Wii".equals(code)) {
            // the photo is a white box on white paper; this one has edges
            prent(c, "wii", cx, cy, maat, inkt, 0xff5cc8f2, 0xffffffff);
            return true;
        }
        float dev = maat * schaal(c);
        int korr = Math.max(2, Math.round(korrel / 2)), n = Math.max(16, Math.min(44, Math.round(dev / korr)));
        while (n * korr < dev * .8f) korr++;
        // a tiny one has smaller pixels rather than running into the words beside it
        while (korr > 1 && (n + 2) * korr > dev * 1.2f)
            n = Math.max(12, Math.min(44, Math.round(dev / --korr) - 2));
        Bitmap b = consolePixels(code, n);
        if (b == null)
            return false;
        float h = (n + 2) * korr / schaal(c), l = stipX(cx - h / 2), t = stipY(cy - h / 2);
        punten(c, b, l, t, l + h, t + h, null);
        return true;
    }
    static Bitmap consolePixels(String code) {
        return consolePixels(code, 24);
    }
    static Bitmap consolePixels(String code, int n) {
        String id = "sys " + code + n;
        Bitmap b = beelden.get(id);
        if (b != null)
            return b;
        Bitmap bron = "Wii".equals(code) ? prent("wii", 0xff10142a, 0xff5cc8f2, 0xffffffff) : ConsoleIcons.get(code);
        if (bron == null)
            return null;
        b = uitgeknipt(pixels(bron, n, n));
        beelden.put(id, b);
        return b;
    }
    /** Leaves a paper edge of one pixel around the picture, so that a dark console shows on dark ink. */
    private static Bitmap uitgeknipt(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] in = new int[w * h], uit = new int[(w + 2) * (h + 2)];
        b.getPixels(in, 0, w, 0, 0, w, h);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (in[y * w + x] != 0)
                    for (int i = 0; i < 4; i++) {
                        int q = (y + 1 + (i == 0 ? -1 : i == 1 ? 1 : 0)) * (w + 2) + x + 1 + (i == 2 ? -1 : i == 3 ? 1 : 0);
                        if (uit[q] == 0)
                            uit[q] = 0xfffcfdfe;
                    }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (in[y * w + x] != 0)
                    uit[(y + 1) * (w + 2) + x + 1] = in[y * w + x];
        return Bitmap.createBitmap(uit, w + 2, h + 2, Bitmap.Config.ARGB_8888);
    }
    /** Averages a picture down to a few hard pixels; half empty pixels become fully empty. */
    static Bitmap pixels(Bitmap bron, int w, int h) {
        int bw = bron.getWidth(), bh = bron.getHeight();
        int[] in = new int[bw * bh], uit = new int[w * h];
        Bitmap lees = bron.getConfig() == Bitmap.Config.HARDWARE
                ? bron.copy(Bitmap.Config.ARGB_8888, false) : bron;
        lees.getPixels(in, 0, bw, 0, 0, bw, bh);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int x0 = x * bw / w, x1 = Math.max(x0 + 1, (x + 1) * bw / w), y0 = y * bh / h,
                    y1 = Math.max(y0 + 1, (y + 1) * bh / h), a = 0, r = 0, g = 0, b = 0, n = 0;
                for (int yy = y0; yy < y1; yy++)
                    for (int xx = x0; xx < x1; xx++, n++) {
                        int v = in[yy * bw + xx], q = v >>> 24;
                        a += q;
                        r += (v >> 16 & 255) * q;
                        g += (v >> 8 & 255) * q;
                        b += (v & 255) * q;
                    }
                uit[y * w + x] = a < n * 110 ? 0 : 0xff000000 | r / a << 16 | g / a << 8 | b / a;
            }
        return Bitmap.createBitmap(uit, w, h, Bitmap.Config.ARGB_8888);
    }

    /** Label cut from paper; returns its width. cy is the middle. */
    static float etiket(Canvas c, String tekst, float x, float cy, float h, int vul, int kleur) {
        return etiket(c, null, tekst, x, cy, h, vul, kleur, 10000);
    }
    /** Label with a picture in front. key may be any Scene.icon key or null. */
    static float etiket(Canvas c, String key, String tekst, float x, float cy, float h, int vul, int kleur, float max) {
        float w = Math.min(max, etiketBreed(key, tekst, h)), px = px(c), lx = x + h * .38f;
        RectF r = new RectF(x, cy - h / 2, x + w, cy + h / 2);
        vlak(c, r, h * .28f, vul);
        RectF q = new RectF(r);
        q.inset(px / 2, px / 2);
        rand(c, q, h * .28f, px, vul == strook ? strook : rand);
        if (key != null) {
            Scene.icon(c, key, x + h * .62f, cy, h * .62f, kleur);
            lx = x + h * 1.16f;
        }
        Scene.text(c, tekst, lx, cy, h * .62f, x + w - h * .2f - lx, kleur, Scene.bold, false);
        return w;
    }
    static float etiketBreed(String key, String tekst, float h) {
        android.text.TextPaint t = new android.text.TextPaint(android.text.TextPaint.ANTI_ALIAS_FLAG | android.text.TextPaint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(Scene.bold);
        t.setTextSize(h * .62f);
        return t.measureText(tekst) + (key == null ? h * .76f : h * 1.54f);
    }
    private static final android.util.LruCache<String, android.text.StaticLayout> briefjes = new android.util.LruCache<>(16);
    /** An explanation of a few lines on its own card, x and y = top left. Returns the y below it. */
    static float briefje(Canvas c, String tekst, float x, float y, float breed, float maat, int regels) {
        android.text.StaticLayout blok = blok(tekst, breed, maat, regels);
        float rand = maat * .6f, vol = blokBreed(blok), onder = y + blok.getHeight() + rand;
        kaart(c, new RectF(x, y, x + vol + rand * 2, onder), 6, kaart, Papier.rand, 1);
        c.save();
        c.translate(x + rand, y + rand / 2);
        blok.draw(c);
        c.restore();
        return onder;
    }
    /** Width and height of such a card, before it is drawn. */
    static PointF briefjeMaat(String tekst, float breed, float maat, int regels) {
        android.text.StaticLayout blok = blok(tekst, breed, maat, regels);
        return new PointF(blokBreed(blok) + maat * 1.2f, blok.getHeight() + maat * .6f);
    }
    private static float blokBreed(android.text.StaticLayout blok) {
        float vol = 0;
        for (int i = 0; i < blok.getLineCount(); i++) vol = Math.max(vol, blok.getLineWidth(i));
        return vol;
    }
    private static android.text.StaticLayout blok(String tekst, float breed, float maat, int regels) {
        String id = tekst + "|" + (int) breed + "|" + (int) (maat * 10) + "|" + regels + "|" + inkt;
        android.text.StaticLayout blok = briefjes.get(id);
        float rand = maat * .6f;
        if (blok == null) {
            android.text.TextPaint t = new android.text.TextPaint(1);
            t.setTypeface(Scene.bold);
            t.setColor(inkt);
            t.setTextSize(maat);
            int w = Math.max(1, (int) Math.ceil(Math.min(breed - rand * 2, t.measureText(tekst) + 1)));
            blok = android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, w).setIncludePad(false)
                           .setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED).setMaxLines(regels)
                           .setEllipsize(android.text.TextUtils.TruncateAt.END).build();
            briefjes.put(id, blok);
        }
        return blok;
    }
    /** How high titel() will be, before it is drawn. */
    static float titelHoogte(Canvas c, String tekst, float breed, float hoog, float groot, float klein, int regels) {
        Kop k = kop(c, tekst, breed, hoog, groot, klein, regels);
        return k.regels.length * k.maat * 1.22f;
    }
    private static Kop kop(Canvas c, String tekst, float breed, float hoog, float groot, float klein, int regels) {
        float px = px(c);
        String id = tekst + "|" + (int) breed + "|" + (int) hoog + "|" + groot + "|" + regels + "|" + (int) (px * 100);
        Kop k = koppen.get(id);
        if (k == null)
            koppen.put(id, k = new Kop(tekst, breed - px * 3, hoog, groot, klein, regels));
        return k;
    }
    /**
     * Title cut out in ink, one strip per line, x and y = top left. deel 0..1 rolls the strips out.
     * Returns the y below the last strip.
     */
    static float titel(Canvas c, String tekst, float x, float y, float breed, float hoog, float groot, float klein,
            int regels, float deel) {
        float px = px(c), rug = px * 3;
        Kop k = kop(c, tekst, breed, hoog, groot, klein, regels);
        float rij = k.maat * 1.22f;
        int n = k.regels.length;
        for (int i = 0; i < n; i++) {
            float w = k.breed[i] + rug + k.maat * .62f, top = y + i * rij;
            float q = Motion.easeOutCubic(deel * (1 + n * .35f) - i * .35f);
            if (q <= 0)
                continue;
            c.save();
            c.clipRect(x, top, x + (w + px * 2) * q, top + rij + px * 3);
            c.drawRect(x + px * 1.5f, top + px * 1.5f, x + w + px * 1.5f, top + rij + px * 1.5f, Scene.fill(schaduw));
            c.drawRect(x, top, x + w, top + rij + .5f, Scene.fill(strook));
            c.drawRect(x, top, x + rug, top + rij + .5f, Scene.fill(accent));
            k.verf.setColor(strookTekst);
            c.drawText(k.regels[i], x + rug + k.maat * .30f, top + rij / 2 - (k.verf.ascent() + k.verf.descent()) / 2, k.verf);
            c.restore();
        }
        return y + n * rij;
    }
    private static final android.util.LruCache<String, Kop> koppen = new android.util.LruCache<>(24);
    /** A heading cut into strips: as large as fits, without a lonely "4" on a strip of its own. */
    private static final class Kop {
        final android.text.TextPaint verf = new android.text.TextPaint(1);
        final String[] regels;
        final float[] breed;
        final float maat;

        Kop(String tekst, float ruimte, float hoog, float groot, float klein, int max) {
            verf.setTypeface(Scene.display);
            float m = groot;
            android.text.StaticLayout blok = leg(tekst, ruimte, m, max);
            while (m > klein && !(heel(blok, tekst) && blok.getLineCount() * m * 1.22f <= hoog)) {
                m = Math.max(klein, m - 1.5f);
                blok = leg(tekst, ruimte, m, max);
            }
            int n = blok.getLineCount();
            if (n > 1 && tekst.substring(blok.getLineStart(n - 1)).trim().length() < 4)
                for (float f = m - 1; f >= Math.max(klein, m * .72f); f--) {
                    android.text.StaticLayout strak = leg(tekst, ruimte, f, max);
                    if (strak.getLineCount() < n && heel(strak, tekst)) {
                        blok = strak;
                        m = f;
                        break;
                    }
                }
            maat = m;
            verf.setTextSize(m);
            regels = new String[blok.getLineCount()];
            breed = new float[regels.length];
            for (int i = 0; i < regels.length; i++) {
                int a = blok.getLineStart(i);
                regels[i] = blok.getEllipsisCount(i) > 0 ? tekst.substring(a, a + blok.getEllipsisStart(i)).trim() + "…"
                        : tekst.substring(a, blok.getLineEnd(i)).trim();
                breed[i] = verf.measureText(regels[i]);
            }
        }
        private android.text.StaticLayout leg(String tekst, float ruimte, float m, int max) {
            verf.setTextSize(m);
            return android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), verf, Math.max(1, (int) (ruimte - m * .62f)))
                    .setIncludePad(false).setMaxLines(max).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
        }
        /** Everything is there and no word is broken. */
        private static boolean heel(android.text.StaticLayout blok, String tekst) {
            if (blok.getEllipsisCount(blok.getLineCount() - 1) > 0)
                return false;
            for (int i = 0; i < blok.getLineCount() - 1; i++) {
                int e = blok.getLineEnd(i);
                if (e > 0 && e < tekst.length() && !Character.isWhitespace(tekst.charAt(e - 1)) && tekst.charAt(e - 1) != '-')
                    return false;
            }
            return true;
        }
    }
    /** Instant photo stuck to the page with tape. beeld null = still developing. */
    static void foto(Canvas c, Bitmap beeld, RectF r, float graden, int tape, float alpha) {
        float px = px(c);
        c.save();
        c.rotate(graden, r.centerX(), r.centerY());
        c.drawRect(r.left + px * 1.5f, r.top + px * 1.5f, r.right + px * 1.5f, r.bottom + px * 1.5f, Scene.fill(0x40101533));
        c.drawRect(r, Scene.fill(Scene.night ? 0xffdfeee8 : 0xffffffff));
        float m = Math.max(px, r.height() * .06f);
        RectF in = new RectF(r.left + m, r.top + m, r.right - m, r.bottom - m * 2.2f);
        c.drawRect(in, Scene.fill(0xff2a3150));
        if (beeld != null) {
            c.save();
            c.clipRect(in);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            p.setAlpha(Math.round(255 * Math.max(0, Math.min(1, alpha))));
            c.drawBitmap(beeld, null, Scene.fillCrop(beeld, in), p);
            c.restore();
        } else
            prent(c, "photo", in.centerX(), in.centerY(), Math.min(in.width(), in.height()) * .5f, 0xffc9d2df, accent, 0xff434b72);
        c.restore();
        if (tape != 0)
            tape(c, r.centerX(), r.top, r.width() * .34f, Math.max(px * 3, r.height() * .12f), graden - 3, tape);
    }

    /** Krabbel the pencil. pose is one of the kr_ pictures without its prefix. */
    static void krabbel(Canvas c, String pose, float cx, float voet, float maat, boolean links) {
        Bitmap b = prent("kr_" + pose, inkt, accent, 0);
        if (b == null)
            return;
        c.save();
        if (links)
            c.scale(-1, 1, cx, voet);
        punten(c, b, cx - maat / 2, voet - maat, cx + maat / 2, voet, null);
        c.restore();
    }

    /** Paper background for real Android views; takes the same calls as a GradientDrawable. */
    static final class Blad extends Drawable {
        int vul, lijnkleur, hoogte, dik = 1, breed = -1, hoogPx = -1;
        float straal;
        boolean ruitjes;
        Blad() {}
        Blad(int vul, int lijnkleur, float straal, int hoogte) {
            this.vul = vul;
            this.lijnkleur = lijnkleur;
            this.straal = straal;
            this.hoogte = hoogte;
        }
        void setColor(int kleur) {
            vul = kleur;
            invalidateSelf();
        }
        void setCornerRadius(float r) {
            straal = r;
        }
        void setStroke(int dikte, int kleur) {
            lijnkleur = dikte > 0 ? kleur : 0;
            dik = Math.max(1, Math.round(dikte / korrel));
            invalidateSelf();
        }
        void setSize(int b, int h) {
            breed = b;
            hoogPx = h;
        }
        @Override
        public int getIntrinsicWidth() {
            return breed;
        }
        @Override
        public int getIntrinsicHeight() {
            return hoogPx;
        }
        /** Hard shadow of n paper pixels, inside the bounds. */
        Blad hoog(int n) {
            hoogte = n;
            return this;
        }
        @Override
        public void draw(Canvas c) {
            float px = korrel;
            Rect g = getBounds();
            RectF r = new RectF(g.left, g.top, g.right - hoogte * px, g.bottom - hoogte * px);
            float hoek = Math.min(straal, Math.min(r.width(), r.height()) * .3f);
            if (ruitjes)
                c.drawRect(g, Papier.ruitjes(c, vul, lijn, punt, 0, g.left, g.top));
            else if (dik <= 1)
                kaart(c, r, hoek, vul, lijnkleur, hoogte);
            else {
                kaart(c, r, hoek, lijnkleur, 0, hoogte);
                r.inset(dik * px, dik * px);
                vlak(c, r, Math.max(0, hoek - dik * px), vul);
            }
        }
        @Override
        public void setAlpha(int a) {}
        @Override
        public void setColorFilter(ColorFilter f) {}
        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
    /** Background of one row in a page: the chosen row is written in negative. */
    static Blad rij(boolean gekozen) {
        return gekozen ? new Blad(strook, accent, 14, 0) : new Blad(kaart, rand, 14, 0);
    }
    static int rijTekst(boolean gekozen) {
        return gekozen ? strookTekst : inkt;
    }
    static int rijTekst2(boolean gekozen) {
        return gekozen ? Scene.mix(strookTekst, strook, .28f) : inkt2;
    }
    /** Background of a button: hoofd = the one big action of this page. */
    static Blad knopBlad(boolean gekozen, boolean hoofd) {
        return hoofd ? new Blad(accent, gekozen ? strook : rand, 14, gekozen ? 0 : 1)
                     : gekozen ? new Blad(strook, accent, 14, 0) : new Blad(kaart, rand, 14, 1);
    }
    static int knopTekst(boolean gekozen, boolean hoofd) {
        return hoofd ? opAccent : gekozen ? strookTekst : inkt;
    }
}
