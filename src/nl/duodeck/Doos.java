package nl.duodeck;

import android.graphics.*;
import android.text.*;
import java.util.*;

/**
 * A real box: six flat sides turned in space and projected on the page. The front is the cover, the
 * spine carries the title and the back shows what is known about the game.
 */
final class Doos {
    static final float DRAAI = -26f, KANTEL = 5f;
    private static final android.util.LruCache<String, Bitmap> platen =
            new android.util.LruCache<String, Bitmap>(14 << 20) {
                protected int sizeOf(String k, Bitmap b) {
                    return b.getAllocationByteCount();
                }
            };
    /** Nobody sees the boxes now; they are drawn again when they are needed. */
    static void ruimOp() {
        platen.evictAll();
    }
    /** Depth of the box as part of its height. */
    static float diepte(String systeem) {
        if (systeem == null)
            return .2f;
        switch (systeem) {
            case "PS1": case "Saturn": case "DC": case "MegaCD": case "CD": case "PCECD": case "3DO": case "CDi":
            case "NeoCD": case "PCFX": case "JaguarCD":
                return .09f;
            case "PS2": case "PS3": case "PS4": case "PS5": case "Xbox": case "Xbox360": case "XboxOne": case "X360":
            case "GC": case "Wii": case "WiiU": case "Switch": case "Switch2": case "Vita": case "PSP":
                return .085f;
            case "DS": case "3DS":
                return .12f;
            default:
                return .2f;
        }
    }
    /** Colour of a plastic case, or 0 for a cardboard box. */
    static int kunststof(String systeem) {
        if (systeem == null)
            return 0;
        switch (systeem) {
            case "PS2": case "GC": case "DS":
                return 0xff1b1d27;
            case "PS1": case "Saturn": case "MegaCD": case "CD": case "PCECD": case "3DO": case "NeoCD": case "PCFX": case "JaguarCD":
                return 0xff2b2e39;
            case "DC": case "Wii": case "3DS": case "PSP": case "Switch": case "Switch2":
                return 0xffeef1f6;
            case "PS3":
                return 0xffc3d3e6;
            case "PS4": case "PS5": case "Vita":
                return 0xff2b66d6;
            case "WiiU":
                return 0xff36b6e6;
            case "Xbox": case "Xbox360": case "XboxOne": case "X360":
                return 0xff7cc142;
            default:
                return 0;
        }
    }
    static float vorm(Bitmap hoes) {
        return hoes == null ? .74f : Math.max(.56f, Math.min(1.55f, hoes.getWidth() / (float) Math.max(1, hoes.getHeight())));
    }
    /** Width and height of the front inside a square of the given size. */
    static float[] maat(Bitmap hoes, float w, float h) {
        float v = vorm(hoes);
        float hh = Math.min(h, w / v);
        return new float[] {hh * v, hh};
    }

    private static final int[][] ZIJ = {
            {-1, -1, 1, 1, -1, 1, 1, 1, 1, -1, 1, 1}, // front
            {1, -1, -1, -1, -1, -1, -1, 1, -1, 1, 1, -1}, // back
            {-1, -1, -1, -1, -1, 1, -1, 1, 1, -1, 1, -1}, // left, the spine
            {1, -1, 1, 1, -1, -1, 1, 1, -1, 1, 1, 1}, // right
            {-1, -1, -1, 1, -1, -1, 1, -1, 1, -1, -1, 1}, // top
            {-1, 1, 1, 1, 1, 1, 1, 1, -1, -1, 1, -1}}; // bottom
    private static final float[][] NORM = {{0, 0, 1}, {0, 0, -1}, {-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}};

    // used again on every frame by the thread that draws; any other thread makes its own
    private static final float[] punten = new float[8], hoeken = new float[8];
    private static final Matrix matrix = new Matrix();
    private static final Path vlakPad = new Path(), glimPad = new Path(), schimPad = new Path();

    /** Turns a point of the box and projects it; result in uit[at], uit[at + 1]. */
    private static void punt(float x, float y, float z, float[] d, float ver, float[] uit, int at) {
        float x1 = x * d[0] + z * d[1], z1 = -x * d[1] + z * d[0];
        float y1 = y * d[2] - z1 * d[3], z2 = y * d[3] + z1 * d[2];
        float s = ver / (ver - z2);
        uit[at] = x1 * s;
        uit[at + 1] = y1 * s;
    }

    /**
     * Draws the box with its centre at cx and its foot on voet. draai and kantel in degrees; draai 0
     * shows the front, 180 the back. alpha 0..1.
     */
    static void teken(Canvas c, Catalog.Game g, Bitmap hoes, float cx, float voet, float maxW, float maxH,
            float draai, float kantel, float alpha, boolean schaduw) {
        if (alpha <= .01f || maxW < 2 || maxH < 2)
            return;
        // in a list nobody can read the title on the box, so there one box per console will do
        boolean klein = hoes == null && maxW < 60;
        Bitmap voor = hoes != null ? hoes : hoes(g, !klein, false);
        float[] wh = maat(voor, maxW, maxH);
        float w = wh[0], h = wh[1], diep = Math.max(h, w) * diepte(g == null ? "" : g.system), ver = h * 3.4f;
        double ry = Math.toRadians(draai), rx = Math.toRadians(kantel);
        float[] d = {(float) Math.cos(ry), (float) Math.sin(ry), (float) Math.cos(rx), (float) Math.sin(rx)};
        float cy = voet - h / 2;
        c.save();
        c.translate(cx, cy);
        if (schaduw)
            schaduw(c, w, h, diep, d, ver, alpha);
        int laag = alpha < .995f ? c.saveLayerAlpha(-w * 1.3f, -h, w * 1.3f, h, Math.round(alpha * 255)) : -1;
        boolean eigen = Scene.tekent();
        float[] q = eigen ? punten : new float[8], bron = eigen ? hoeken : new float[8];
        Matrix m = eigen ? matrix : new Matrix();
        Path rand = eigen ? vlakPad : new Path();
        int basis = zijkleur(g);
        for (int i = 5; i >= 0; i--) {
            int[] z = ZIJ[i];
            for (int k = 0; k < 4; k++)
                punt(z[k * 3] * w / 2, z[k * 3 + 1] * h / 2, z[k * 3 + 2] * diep / 2, d, ver, q, k * 2);
            float vlak = (q[2] - q[0]) * (q[5] - q[1]) - (q[3] - q[1]) * (q[4] - q[0]);
            if (vlak <= .5f)
                continue;
            Bitmap plaat = i == 0 ? voor : i == 1 ? achter(g, w / h) : i == 2 ? rug(g, h / diep, !klein) : null;
            rand.rewind();
            rand.moveTo(q[0], q[1]);
            rand.lineTo(q[2], q[3]);
            rand.lineTo(q[4], q[5]);
            rand.lineTo(q[6], q[7]);
            rand.close();
            c.drawPath(rand, Scene.fill(i >= 4 ? Scene.mix(basis, 0xffffffff, i == 4 ? .25f : 0f) : basis));
            if (plaat != null) {
                float pw = plaat.getWidth(), ph = plaat.getHeight();
                bron[0] = 0; bron[1] = 0; bron[2] = pw; bron[3] = 0;
                bron[4] = pw; bron[5] = ph; bron[6] = 0; bron[7] = ph;
                if (m.setPolyToPoly(bron, 0, q, 0, 4)) {
                    c.save();
                    c.concat(m);
                    c.drawBitmap(plaat, 0, 0, Scene.bitmapPaint);
                    if (i == 0)
                        glans(c, pw, ph, draai);
                    c.restore();
                }
            }
            // light from the top left, in front of the page
            float[] n = NORM[i];
            float nx = n[0] * d[0] + n[2] * d[1], nz = -n[0] * d[1] + n[2] * d[0], ny = n[1] * d[2] - nz * d[3],
                  nz2 = n[1] * d[3] + nz * d[2];
            float licht = -nx * .50f - ny * .55f + nz2 * .67f;
            float donker = Math.max(0, Math.min(.5f, (.62f - licht) * .55f));
            if (donker > .02f)
                c.drawPath(rand, Scene.fill(Math.round(donker * 255) << 24 | 0x0a0d22));
            else if (licht > .8f)
                c.drawPath(rand, Scene.fill(Math.round((licht - .8f) * 160) << 24 | 0xffffff));
        }
        if (laag >= 0)
            c.restoreToCount(laag);
        c.restore();
    }
    private static void glans(Canvas c, float w, float h, float draai) {
        float at = w * (.30f - draai / 60f);
        c.save();
        c.clipRect(0, 0, w, h);
        Path p = Scene.tekent() ? glimPad : new Path();
        p.rewind();
        p.moveTo(at, 0);
        p.lineTo(at + w * .20f, 0);
        p.lineTo(at - w * .20f, h);
        p.lineTo(at - w * .40f, h);
        p.close();
        p.moveTo(at + w * .27f, 0);
        p.lineTo(at + w * .33f, 0);
        p.lineTo(at - w * .07f, h);
        p.lineTo(at - w * .13f, h);
        p.close();
        c.drawPath(p, Scene.fill(0x24ffffff));
        c.drawRect(0, 0, w, h * .008f + 1, Scene.fill(0x55ffffff));
        c.drawRect(0, 0, w * .008f + 1, h, Scene.fill(0x55ffffff));
        c.restore();
    }
    private static Bitmap ruit;
    /** The paint with the checks of the shadow, and the size of a screen pixel it was last set to. */
    private static Paint schimVerf;
    private static float schimPx;
    /** Checkered shadow that lies on the floor to the right of the box. */
    private static void schaduw(Canvas c, float w, float h, float diep, float[] d, float ver, float alpha) {
        if (ruit == null)
            ruit = Bitmap.createBitmap(new int[] {0x66101533, 0, 0, 0x66101533}, 2, 2, Bitmap.Config.ARGB_8888);
        float px = Papier.px(c);
        boolean eigen = Scene.tekent();
        Paint p = eigen ? schimVerf : null;
        if (p == null || px != schimPx) {
            Shader s = p != null ? p.getShader() : new BitmapShader(ruit, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            Matrix m = eigen ? matrix : new Matrix();
            m.setScale(px, px);
            s.setLocalMatrix(m);
            if (p == null) {
                p = new Paint();
                p.setFilterBitmap(false);
                p.setShader(s);
            }
            if (eigen) {
                schimVerf = p;
                schimPx = px;
            }
        }
        p.setAlpha(Math.round(alpha * 255));
        float[] q = eigen ? punten : new float[8];
        punt(-w / 2, h / 2, diep / 2, d, ver, q, 0);
        punt(w / 2, h / 2, diep / 2, d, ver, q, 2);
        punt(w / 2, h / 2, -diep / 2, d, ver, q, 4);
        punt(-w / 2, h / 2, -diep / 2, d, ver, q, 6);
        float dx = h * .20f, dy = -h * .035f;
        Path v = eigen ? schimPad : new Path();
        v.rewind();
        v.moveTo(q[0], q[1] + px);
        v.lineTo(q[2], q[3] + px * 2);
        v.lineTo(q[2] + dx, q[3] + dy);
        v.lineTo(q[4] + dx, q[5] + dy);
        v.lineTo(q[6] + dx * .5f, q[7] + dy);
        v.close();
        c.drawPath(v, p);
    }
    static int zijkleur(Catalog.Game g) {
        int k = g == null ? 0 : kunststof(g.system);
        return k != 0 ? k : Scene.mix(Kleuren.van(g).basis, 0xff10142a, .12f);
    }
    /** Spine with the title from top to bottom. */
    private static Bitmap rug(Catalog.Game g, float lang, boolean metNaam) {
        String id = "rug" + (g == null ? "" : metNaam ? Media.key(g) + (Media.get(g) != null) : "|" + g.system);
        Bitmap b = platen.get(id);
        if (b != null)
            return b;
        int w = 44, h = Math.max(120, Math.min(560, Math.round(w * lang)));
        b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Kleuren k = Kleuren.van(g);
        int kast = zijkleur(g), vel = Scene.mix(k.basis, 0xff10142a, .18f);
        c.drawColor(kast);
        if (g != null) {
            RectF in = kunststof(g.system) != 0 ? new RectF(6, h * .02f, w - 6, h * .98f) : new RectF(0, 0, w, h);
            c.drawRect(in, Scene.fill(vel));
            c.drawRect(in.left, in.top, in.right, in.top + w * 1.1f, Scene.fill(Scene.systemColor(g.system)));
            Papier.console(c, g.system, w / 2f, in.top + w * .55f, w * .72f);
            if (metNaam) {
                TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                t.setTypeface(Scene.display);
                t.setTextSize(w * .62f);
                t.setColor(Papier.op(vel));
                float ruimte = in.bottom - in.top - w * 1.7f;
                String s = TextUtils.ellipsize(Scene.displayTitle(g), t, Math.max(10, ruimte), TextUtils.TruncateAt.END).toString();
                c.save();
                c.translate(w / 2f, in.top + w * 1.45f);
                c.rotate(90);
                c.drawText(s, 0, -(t.ascent() + t.descent()) / 2, t);
                c.restore();
            }
        }
        platen.put(id, b);
        return b;
    }
    /** Back of the box: facts and two screenshots when they are known. */
    private static Bitmap achter(Catalog.Game g, float vorm) {
        List<String> foto = Fotos.spelfotos(g);
        Bitmap f0 = foto.size() > 0 ? Media.getUrl(foto.get(0)) : null, f1 = foto.size() > 1 ? Media.getUrl(foto.get(1)) : null;
        Main live = Main.live;
        if (live != null) {
            if (foto.size() > 0 && f0 == null && !Media.loadingUrl(foto.get(0)))
                Media.loadUrl(live, foto.get(0), () -> Media.redraw(live));
            if (foto.size() > 1 && f1 == null && !Media.loadingUrl(foto.get(1)))
                Media.loadUrl(live, foto.get(1), () -> Media.redraw(live));
        }
        String id = "achter" + (g == null ? "" : Media.key(g) + (Media.get(g) != null)) + (f0 != null) + (f1 != null);
        Bitmap b = platen.get(id);
        if (b != null)
            return b;
        int h = 520, w = Math.round(h * vorm);
        b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Kleuren k = Kleuren.van(g);
        c.drawColor(Scene.mix(k.basis, 0xff10142a, .15f));
        if (g != null) {
            float m = w * .07f;
            Paint wit = Scene.fill(0xfffcfdfe);
            Scene.text(c, Scene.displayTitle(g), m, m + 18, 34, w - m * 2, Papier.op(k.basis), Scene.display, false);
            float y = m + 48;
            for (Bitmap f : new Bitmap[] {f0, f1})
                if (f != null) {
                    RectF r = new RectF(m, y, w - m, Math.min(h * .72f, y + (w - m * 2) * .5f));
                    c.drawRect(r.left - 5, r.top - 5, r.right + 5, r.bottom + 5, wit);
                    c.save();
                    c.clipRect(r);
                    c.drawBitmap(f, null, Scene.fillCrop(f, r), Scene.bitmapPaint);
                    c.restore();
                    y = r.bottom + 18;
                }
            if (f0 == null)
                Papier.console(c, g.system, w / 2f, h * .42f, Math.min(w, h) * .55f);
            Random d = Stip.dobbel(g.title);
            float bx = w - m - 118, by = h - m - 62;
            c.drawRect(bx - 8, by - 8, w - m + 6, h - m + 8, wit);
            for (float x = bx; x < w - m - 3; ) {
                float dik = 2 + d.nextInt(3) * 2;
                c.drawRect(x, by, x + dik, h - m, Scene.fill(0xff10142a));
                x += dik + 2 + d.nextInt(2) * 2;
            }
            Papier.console(c, g.system, m + 34, h - m - 32, 68);
        }
        platen.put(id, b);
        return b;
    }

    /** A home made cover for games that have none: squared paper, the console and the title. */
    static Bitmap hoes(Catalog.Game g) {
        return hoes(g, true, false);
    }
    private static long laatste;
    /** metNaam = false where the title stands under the cover; rustig = at most one new cover per picture, else null. */
    static Bitmap hoes(Catalog.Game g, boolean metNaam, boolean rustig) {
        String sys = g == null ? "" : g.system, naam = g == null ? "DuoShop" : Scene.displayTitle(g);
        String id = "hoes" + sys + "|" + (metNaam ? naam : "");
        Bitmap b = platen.get(id);
        if (b != null)
            return b;
        long nu = android.os.SystemClock.uptimeMillis();
        if (rustig && Motion.enabled() && nu - laatste < 9)
            return null;
        int w = 312, h = 420;
        b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        int kleur = Kleuren.maat(Scene.systemColor(sys), .4f, .8f, .62f, .95f);
        Paint ruitje = Papier.ruitjes(c, 0xfff6f8fb, Scene.mix(0xfff6f8fb, kleur, .22f), Scene.mix(0xfff6f8fb, kleur, .45f), 24, 0, 0);
        c.drawRect(0, 0, w, h, ruitje);
        c.drawRect(0, 0, w, 62, Scene.fill(kleur));
        c.drawRect(0, 62, w, 68, Scene.fill(0xff151a35));
        // a long name gets a slightly smaller letter; longer still, then the short name in full size
        String kop = g == null ? "" : sys.isEmpty() ? "Spel" : Systems.label(sys);
        float past = 32 * Math.min(1, (w - 26) / Math.max(1, Plank.breed(kop, 32)));
        if (past < 28 && !sys.isEmpty()) {
            kop = Scene.shortCode(sys);
            past = 32;
        }
        Scene.text(c, kop, w / 2f, 32, past, w - 24, Papier.op(kleur), Scene.bold, true);
        float midden = metNaam ? 188 : 244;
        // pencil hatching behind the console
        Paint p = Scene.fill(Scene.mix(kleur, 0xffffffff, .35f));
        for (int y = 0; y < 24; y++)
            for (int x = 0; x < 34; x++) {
                double q = Math.hypot((x - 16.5) / 15.5, (y - 11.5) / 11.0);
                if (q < 1 && (x + y) % 3 != 0)
                    c.drawRect(20 + x * 8, midden - 96 + y * 8, 28 + x * 8, midden - 88 + y * 8, p);
            }
        if (!Papier.console(c, sys, w / 2f, midden, metNaam ? 168 : 200))
            Papier.punten(c, Papier.prent("pad", 0xff151a35, kleur, 0xffffffff), w / 2f - 76, midden - 76, w / 2f + 76, midden + 76, null);
        if (metNaam)
            // clear of the foot, where the label with the button hangs
            Scene.lines(c, naam, w / 2f, 338, w - 30, 104, 46, 3, 0xff151a35, Scene.display);
        Papier.rand(c, new RectF(3, 3, w - 3, h - 3), 0, 6, 0xff151a35);
        platen.put(id, b);
        laatste = android.os.SystemClock.uptimeMillis();
        return b;
    }
}
