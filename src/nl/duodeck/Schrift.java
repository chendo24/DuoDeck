package nl.duodeck;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.*;
import android.util.LruCache;
import android.view.*;
import android.widget.TextView;
import java.util.*;
import java.util.concurrent.*;

/**
 * Everything the pages for settings, questions and typing have in common: the desk behind them, the
 * picture that stands up out of the page, notes with tape, thick paper buttons and paper switches.
 */
final class Schrift {
    /** Centre of the standing picture, as part of the width of the page. */
    static final float PLEK = .775f;
    private static final ExecutorService schaar = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "schrift");
        t.setPriority(Thread.MIN_PRIORITY + 1);
        t.setDaemon(true);
        return t;
    });
    private static final LruCache<String, Decor> bladen = new LruCache<>(5);
    private static final Set<String> bezig = Collections.synchronizedSet(new HashSet<>());
    private static final LruCache<String, Knipsel> knipsels = new LruCache<>(60);

    private Schrift() {}

    /** The desks are cut out again when a page needs one; only for when no page is open. */
    static void ruimOp() {
        bladen.evictAll();
    }

    // ---- The desk ----
    /** The desk in the owner's ink; null while it is still being cut out. */
    private static Decor decor(int w, int h, View host) {
        int inkt = Papier.accent;
        boolean nacht = Scene.night;
        String id = w + "x" + h + nacht + inkt;
        Decor d = bladen.get(id);
        if (d != null || !bezig.add(id))
            return d;
        float t = Kleuren.tint(inkt);
        Kleuren k = new Kleuren(Kleuren.maat(inkt, .34f, .66f, .74f, .95f), Kleuren.hsv(t + 150, .48f, .8f),
                Kleuren.hsv(t + 45, .72f, .98f));
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        schaar.execute(() -> {
            try {
                Decor nieuw = Decor.maak("bureau", k, nacht, "Schrift", "", w, h, Math.round(w * PLEK), Math.round(h * .5f));
                ui.post(() -> {
                    bladen.put(id, nieuw);
                    if (host != null)
                        host.invalidate();
                });
            } finally {
                bezig.remove(id);
            }
        });
        return null;
    }
    /** Size of one pixel of the desk in the units of this canvas. */
    static float stip(Canvas c, RectF vak) {
        float s = Papier.schaal(c);
        int keer = Math.max(1, Math.round(vak.height() * s / 150f));
        return vak.height() / (float) Math.max(40, Math.ceil(vak.height() * s / keer));
    }
    static void tafel(Canvas c, RectF vak, View host, boolean voor) {
        float s = Papier.schaal(c);
        int keer = Math.max(1, Math.round(vak.height() * s / 150f));
        int w = Math.max(40, (int) Math.ceil(vak.width() * s / keer)), h = Math.max(40, (int) Math.ceil(vak.height() * s / keer));
        Decor d = decor(w, h, host);
        if (d != null)
            d.teken(c, vak, 1, 0, 0, voor);
        else if (!voor)
            Papier.vel(c, vak.left, vak.top, vak.right, vak.bottom);
    }

    // ---- Pictures that stand up ----
    /** A picture cut out with a white edge and glued on cardboard, with the shadow it throws. */
    static final class Knipsel {
        final Bitmap beeld, schaduw;
        Knipsel(Bitmap beeld, Bitmap schaduw) {
            this.beeld = beeld;
            this.schaduw = schaduw;
        }
    }
    /** groot = the number of small pixels the picture may be high. */
    static Knipsel knipsel(String glyph, int groot) {
        String id = glyph + ' ' + groot + ' ' + Scene.night + Papier.accent;
        Knipsel q = knipsels.get(id);
        if (q != null)
            return q;
        Bitmap b;
        if (glyph.startsWith("sys:") && ConsoleIcons.get(glyph.substring(4)) != null)
            b = Papier.consolePixels(glyph.substring(4), 48);
        else if (glyph.startsWith("badge:") || glyph.startsWith("sys:"))
            b = stempel(glyph);
        else {
            String naam = Papier.heeft(glyph) ? glyph : "gear";
            b = Papier.prent(naam, 0xff10142a, Papier.accent, 0xffffffff);
        }
        if (b == null)
            return null;
        int bw = b.getWidth(), bh = b.getHeight();
        int[] v = new int[bw * bh];
        b.getPixels(v, 0, bw, 0, 0, bw, bh);
        int l = bw, t = bh, r = -1, o = -1;
        for (int i = 0; i < v.length; i++)
            if (v[i] != 0) {
                l = Math.min(l, i % bw);
                r = Math.max(r, i % bw);
                t = Math.min(t, i / bw);
                o = Math.max(o, i / bw);
            }
        if (r < 0)
            return null;
        int keer = Math.max(1, Math.round(groot / (float) bh)), rand = 2, dik = 4;
        int w = (r - l + 1) * keer + rand * 2 + dik, h = (o - t + 1) * keer + rand * 2;
        Stip s = new Stip(w, h);
        for (int y = t; y <= o; y++)
            for (int x = l; x <= r; x++)
                if (v[y * bw + x] != 0)
                    s.vlak(rand + (x - l) * keer, rand + (y - t) * keer, keer, keer, v[y * bw + x]);
        for (int i = 0; i < rand; i++) s.knip(0xffffffff);
        dicht(s);
        int zij = Scene.mix(Papier.schaduw, 0xff10142a, .25f);
        for (int y = 0; y < h; y++)
            for (int x = w - 1; x >= 0; x--)
                if (s.lees(x, y) == 0)
                    for (int d = 1; d <= dik; d++)
                        if (x - d >= 0 && s.v[y * w + x - d] != 0 && s.v[y * w + x - d] != zij) {
                            s.v[y * w + x] = zij;
                            break;
                        }
        int sh = Math.max(3, h / 6);
        Stip schim = new Stip(w + h / 2, sh);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (s.v[y * w + x] != 0) {
                    int hoogte = h - 1 - y, xx = x + hoogte * 2 / 5, yy = sh - 1 - hoogte * sh / h;
                    if ((xx + yy & 1) == 0)
                        schim.zet(xx, yy, 0xff000000 | Papier.inkt & 0xffffff);
                }
        if (Scene.night)
            for (int i = 0; i < schim.v.length; i++)
                if (schim.v[i] != 0)
                    schim.v[i] = 0xff02060c;
        q = new Knipsel(s.beeld(), schim.beeld());
        knipsels.put(id, q);
        return q;
    }
    /** Openings that are closed in all round become white, like the paper they were cut from. */
    private static void dicht(Stip s) {
        boolean[] buiten = new boolean[s.v.length];
        ArrayDeque<Integer> rij = new ArrayDeque<>();
        for (int i = 0; i < s.v.length; i++) {
            int x = i % s.w, y = i / s.w;
            if (s.v[i] == 0 && (x == 0 || y == 0 || x == s.w - 1 || y == s.h - 1)) {
                buiten[i] = true;
                rij.add(i);
            }
        }
        while (!rij.isEmpty()) {
            int i = rij.poll(), x = i % s.w, y = i / s.w;
            for (int q = 0; q < 4; q++) {
                int xx = x + (q == 0 ? 1 : q == 1 ? -1 : 0), yy = y + (q == 2 ? 1 : q == 3 ? -1 : 0);
                if (xx < 0 || yy < 0 || xx >= s.w || yy >= s.h)
                    continue;
                int j = yy * s.w + xx;
                if (s.v[j] == 0 && !buiten[j]) {
                    buiten[j] = true;
                    rij.add(j);
                }
            }
        }
        for (int i = 0; i < s.v.length; i++)
            if (s.v[i] == 0 && !buiten[i])
                s.v[i] = 0xffffffff;
    }
    /** Initials on a coloured card, for a source or a console without a picture. */
    private static Bitmap stempel(String glyph) {
        String tekst = glyph.startsWith("sys:") ? Scene.shortCode(glyph.substring(4)) : glyph.substring(6);
        int kleur = Sheets.tone(glyph), n = 40;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setColor(0xff10142a);
        c.drawRect(1, 0, n - 1, n, p);
        c.drawRect(0, 1, n, n - 1, p);
        p.setColor(kleur);
        c.drawRect(2, 2, n - 2, n - 2, p);
        Bitmap letters = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        c = new Canvas(letters);
        TextPaint t = new TextPaint();
        t.setTypeface(Scene.pixel);
        t.setColor(0xff000000);
        t.setTextAlign(Paint.Align.CENTER);
        float maat = 26;
        t.setTextSize(maat);
        while (maat > 8 && t.measureText(tekst) > n - 8) t.setTextSize(maat -= 1);
        c.drawText(tekst, n / 2f, n / 2f - (t.ascent() + t.descent()) / 2, t);
        for (int y = 0; y < n; y++)
            for (int x = 0; x < n; x++) {
                if (letters.getPixel(x, y) >>> 24 > 110)
                    b.setPixel(x, y, Papier.op(kleur));
            }
        letters.recycle();
        return b;
    }
    /** Draws a cut-out standing on voet; stand 0 = flat on the page, 1 = upright. */
    static void sta(Canvas c, Knipsel k, float cx, float voet, float stip, float stand) {
        if (k == null || stand <= .02f)
            return;
        Paint p = new Paint();
        p.setFilterBitmap(false);
        float w = k.beeld.getWidth() * stip, h = k.beeld.getHeight() * stip, l = cx - w / 2, q = Math.min(1, stand);
        float sw = k.schaduw.getWidth() * stip, sh = k.schaduw.getHeight() * stip;
        c.drawBitmap(k.schaduw, null, new RectF(l, voet - sh + stip, l + w + (sw - w) * q, voet + stip), p);
        if (stand == 1f) {
            c.drawBitmap(k.beeld, null, new RectF(l, voet - h, l + w, voet), p);
            return;
        }
        double a = Math.min(1.2, stand) * Math.PI / 2;
        float breed = 1 + (float) Math.cos(a) * .22f, top = voet - h * (float) Math.sin(a) / breed;
        Matrix m = new Matrix();
        float bw = k.beeld.getWidth(), bh = k.beeld.getHeight();
        if (!m.setPolyToPoly(new float[] {0, 0, bw, 0, bw, bh, 0, bh}, 0,
                    new float[] {cx - w / 2 * breed, top, cx + w / 2 * breed, top, cx + w / 2, voet, cx - w / 2, voet}, 0, 4))
            return;
        c.save();
        c.concat(m);
        c.drawBitmap(k.beeld, 0, 0, p);
        c.restore();
    }
    /**
     * One place on a page where pictures take turns: the old one falls over, the new one stands up.
     * Together that takes less than a quarter of a second.
     */
    static final class Staander {
        private static final long OM = 80, OP = 160;
        private String nu, vorig;
        private long sinds;
        void teken(Canvas c, View host, String glyph, float cx, float voet, float stip, int groot) {
            long t = SystemClock.uptimeMillis();
            if (!glyph.equals(nu)) {
                vorig = nu;
                nu = glyph;
                sinds = t;
            }
            float weg = vorig == null ? 1 : Math.min(1, (t - sinds) / (float) OM);
            float op = Math.max(0, Math.min(1, (t - sinds - (vorig == null ? 0 : OM)) / (float) OP));
            if (!Motion.enabled())
                weg = op = 1;
            if (weg < 1)
                sta(c, knipsel(vorig, groot), cx, voet, stip, 1 - weg * weg);
            else {
                float q = op - 1;
                sta(c, knipsel(nu, groot), cx, voet, stip, op >= 1 ? 1 : 1 + 2.4f * q * q * q + 1.4f * q * q);
            }
            if (op < 1 && host != null)
                host.postInvalidateOnAnimation();
        }
    }

    // ---- Pages and notes behind real windows ----
    /** Small paper note with a strip of tape, the background of a question. */
    static final class Briefje extends Drawable {
        private final int boven, rond;
        Briefje(float density) {
            boven = Math.round(9 * density);
            rond = Math.round(8 * density);
        }
        @Override
        public boolean getPadding(Rect p) {
            int k = Math.round(Papier.korrel);
            p.set(k, boven + k, k * 3, k * 3);
            return true;
        }
        @Override
        public void draw(Canvas c) {
            Rect g = getBounds();
            float px = Papier.px(c);
            Papier.kaart(c, new RectF(g.left, g.top + boven, g.right - px * 2, g.bottom - px * 2), rond, Papier.kaart, Papier.rand, 2);
            Papier.tape(c, g.exactCenterX(), g.top + boven + px, Math.min(g.width() * .3f, boven * 13), boven * 1.7f, -1.4f, Papier.accent);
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
    /** A whole page with the desk and a standing picture; the note itself is a view on top of it. */
    static final class Bladzijde extends Drawable {
        final View host;
        final String glyph;
        private final Staander staander = new Staander();
        private final long begin = SystemClock.uptimeMillis();
        Bladzijde(View host, String glyph) {
            this.host = host;
            this.glyph = glyph;
        }
        /** Tall screens put the picture above the note, wide ones beside it. */
        static boolean staand(float w, float h) {
            return h > w * 1.05f;
        }
        static float deel(float h) {
            return h * .5f;
        }
        @Override
        public boolean getPadding(Rect p) {
            p.set(0, 0, 0, 0);
            return false;
        }
        @Override
        public void draw(Canvas c) {
            Rect g = getBounds();
            boolean staand = staand(g.width(), g.height());
            RectF vak = new RectF(g.left, g.top, g.right, staand ? g.top + deel(g.height()) : g.bottom);
            if (staand)
                Papier.vel(c, g.left, vak.bottom, g.right, g.bottom);
            tafel(c, vak, host, false);
            float stip = stip(c, vak), px = Papier.px(c);
            boolean dop = glyph.startsWith("dop");
            float cx = vak.left + vak.width() * (staand ? .5f : PLEK), voet = vak.top + vak.height() * .865f;
            Integer proef = Inktdoos.proef();
            int oud = Papier.accent;
            if (proef != null)
                Papier.accent = proef;
            if (dop)
                dop(c, host, begin, glyph.equals("dop"), cx, voet, stip);
            else
                staander.teken(c, host, glyph, cx, voet, stip, 80);
            Papier.accent = oud;
            tafel(c, vak, host, true);
            if (staand)
                Papier.liniaal(c, g.left - px * 2, vak.bottom - px * 3, g.right + px * 2, px * 6);
            Papier.spiraal(c, g.left, g.top, g.bottom, px * (staand ? 5 : 8));
        }
        @Override
        public void setAlpha(int a) {}
        @Override
        public void setColorFilter(ColorFilter f) {}
        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
    /** Dop himself on the table of a page, four table pixels to a cell. */
    static void dop(Canvas c, View host, long begin, boolean blij, float cx, float voet, float stip) {
        float cel = stip * 4;
        c.drawRect(cx - cel * 8, voet - cel * .5f, cx + cel * 11, voet + cel * .5f, Scene.fill(Scene.night ? 0xff02060c : 0x50101533));
        Dop.leef(c, host, begin, blij, cx, voet, voet, cel, false);
    }
    /** Title cut out in ink, for a heading that is a real TextView. */
    static final class Strook extends Drawable {
        @Override
        public void draw(Canvas c) {
            Rect g = getBounds();
            float px = Papier.px(c);
            c.drawRect(g.left + px * 1.5f, g.top + px * 1.5f, g.right, g.bottom, Scene.fill(Papier.schaduw));
            c.drawRect(g.left, g.top, g.right - px * 1.5f, g.bottom - px * 1.5f, Scene.fill(Papier.strook));
            c.drawRect(g.left, g.top, g.left + px * 3, g.bottom - px * 1.5f, Scene.fill(Papier.accent));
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
    private static final java.util.regex.Pattern TOETS =
            java.util.regex.Pattern.compile("(?m)(?:^| {5})((?:[ABXY]|[LR][123]|Start|Select)(?: / [LR][123])?)(?= {3}\\S)");
    /** Localize the descriptions, preserving key labels and the spacing used by the keycap spans. */
    static String help(String text) {
        if (T.dutch())
            return text;
        String[] lines = text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (!TOETS.matcher(lines[i]).lookingAt()) {
                lines[i] = T.ui(lines[i]);
                continue;
            }
            String[] actions = lines[i].split("     ");
            for (int j = 0; j < actions.length; j++) {
                int pos = actions[j].indexOf("   ") + 3;
                if (pos < 3)
                    continue;
                String caption = actions[j].substring(pos);
                String label = caption.equals("Openen / kiezen") ? T.ui("Openen") + " / " + T.ui("Kiezen") : T.ui(caption);
                actions[j] = actions[j].substring(0, pos) + label;
            }
            lines[i] = String.join("     ", actions);
        }
        return String.join("\n", lines);
    }
    /** Text with the names of buttons drawn as key caps; the words themselves stay the same. */
    static CharSequence toetsen(String s) {
        android.text.SpannableString q = new android.text.SpannableString(s);
        java.util.regex.Matcher m = TOETS.matcher(s);
        while (m.find()) q.setSpan(new Toets(), m.start(1), m.end(1), 0);
        return q;
    }
    private static final class Toets extends android.text.style.ReplacementSpan {
        @Override
        public int getSize(Paint p, CharSequence s, int van, int tot, Paint.FontMetricsInt f) {
            float b = 0, h = p.getTextSize();
            for (String t : s.subSequence(van, tot).toString().split(" / ")) b += Papier.toetsBreed(t.toUpperCase(java.util.Locale.ROOT), h) + h * .15f;
            return Math.round(b);
        }
        @Override
        public void draw(Canvas c, CharSequence s, int van, int tot, float x, int top, int y, int onder, Paint p) {
            float h = p.getTextSize(), cy = y + (p.ascent() + p.descent()) / 2;
            for (String t : s.subSequence(van, tot).toString().split(" / ")) {
                String naam = t.toUpperCase(java.util.Locale.ROOT);
                float b = Papier.toetsBreed(naam, h);
                Papier.toets(c, naam, x + b / 2, cy, h, true);
                x += b + h * .15f;
            }
        }
    }
    /** Plain notebook page: squared paper with the wire binding on the left. */
    static final class Vel extends Drawable {
        @Override
        public boolean getPadding(Rect p) {
            p.set(0, 0, 0, 0);
            return false;
        }
        @Override
        public void draw(Canvas c) {
            Rect g = getBounds();
            Papier.vel(c, g.left, g.top, g.right, g.bottom);
            Papier.spiraal(c, g.left, g.top, g.bottom, Papier.px(c) * 6);
        }
        @Override
        public void setAlpha(int a) {}
        @Override
        public void setColorFilter(ColorFilter f) {}
        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
    /** End of a row: an arrow, or the key to press while the row has the cursor. */
    static final class Pijl extends TextView {
        private boolean gekozen;
        /** What the picture on the screen was drawn from. */
        private int getekend = -1;
        Pijl(Context c) {
            super(c);
            setTag("chev");
        }
        void stand(boolean aan) {
            gekozen = aan;
            if (stempel() != getekend)
                invalidate();
        }
        private int stempel() {
            Main m = Main.live;
            return Papier.versie * 4 + (m != null && m.controls.pad ? 2 : 0) + (gekozen ? 1 : 0);
        }
        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            boolean hier = gekozen || isSelected();
            if (c.isHardwareAccelerated())
                getekend = stempel();
            Main m = Main.live;
            if (hier && m != null && m.controls.pad)
                Papier.toets(c, "A", w / 2, h / 2, Math.min(w, h) * .84f, false);
            else
                Scene.icon(c, "next", w / 2, h / 2, Math.min(w, h) * .62f, hier ? Papier.strookTekst : Papier.inkt2);
        }
    }
    /** Says which of a few choices is in use. */
    static final class Merk extends View {
        private String label = "Actief", glyph = "check";
        private int color = Papier.GOED;
        void stand(int state) {
            String text = state == SourceCheck.OK ? "OK" : state == SourceCheck.ISSUE ? "Let op"
                    : state == SourceCheck.SKIP ? "Overgeslagen" : "Actief";
            if (!label.equals(text)) {
                label = text;
                color = state == SourceCheck.ISSUE ? Papier.GOUD : state == SourceCheck.SKIP ? 0xffb7c8dc : Papier.GOED;
                glyph = state == SourceCheck.ISSUE || state == SourceCheck.SKIP ? "info" : "check";
                setContentDescription(T.ui(label));
                requestLayout();
                invalidate();
            }
        }
        Merk(Context c) {
            super(c);
            setContentDescription(T.ui("Actief"));
        }
        @Override
        protected void onMeasure(int bs, int hs) {
            int h = MeasureSpec.getSize(hs);
            setMeasuredDimension((int) Math.ceil(Papier.etiketBreed(glyph, label, h * .94f)) + 2, h);
        }
        @Override
        protected void onDraw(Canvas c) {
            Papier.etiket(c, glyph, label, 0, getHeight() / 2f, getHeight() * .94f, color, 0xff10142a, getWidth());
        }
    }
    /** A note in the middle of the page; Dop stands on it while you make up your mind. */
    static final class Notitie extends android.widget.FrameLayout {
        private final RectF tekenvak = new RectF();
        private final boolean metDop;
        private final long begin = SystemClock.uptimeMillis();
        Notitie(Context c, boolean metDop) {
            super(c);
            this.metDop = metDop;
            setWillNotDraw(false);
            float d = getResources().getDisplayMetrics().density;
            setPadding(Math.round(12 * d), Math.round((metDop ? 92 : 12) * d), Math.round(12 * d), Math.round(8 * d));
        }
        @Override
        protected void onDraw(Canvas c) {
            if (getChildCount() == 0)
                return;
            View v = getChildAt(0);
            float px = Papier.px(c), d = getResources().getDisplayMetrics().density;
            RectF r = tekenvak;
            r.set(v.getLeft(), v.getTop(), v.getRight(), v.getBottom());
            Papier.kaart(c, r, px * 4, Papier.kaart, Papier.rand, 2);
            Papier.tape(c, r.left + Math.min(r.width() * .22f, 90 * d), r.top, 74 * d, 17 * d, -3, Papier.accent);
            float maat = 16 * Math.max(2, (int) Math.floor(82 * d / (16 * px))) * px;
            if (metDop && r.top >= maat + 2 * d)
                Dop.leef(c, this, begin, false, r.right - r.width() * .2f, r.top + px, r.top, Math.max(px, Dop.cel(c, maat)), true);
        }
    }
    /** Divider folder: the breadcrumb is written on a tab that is as wide as the text. */
    static final class Tab extends TextView {
        private final RectF tekenvak = new RectF();
        Tab(Context c) {
            super(c);
        }
        @Override
        protected void onDraw(Canvas c) {
            Layout l = getLayout();
            float px = Papier.px(c), w = getWidth(), h = getHeight();
            float tekst = l == null || l.getLineCount() == 0 ? w : l.getLineWidth(0);
            float r = Math.min(w, tekst + getPaddingLeft() + getPaddingRight());
            RectF q = tekenvak;
            q.set(0, 0, r, h + px * 4);
            c.save();
            c.clipRect(0, 0, w, h);
            Papier.vlak(c, q, px * 4, Papier.rand);
            q.inset(px, px);
            Papier.vlak(c, q, px * 3, Papier.map);
            c.drawRect(px, h - px * 2, r - px, h, Scene.fill(Papier.accent));
            c.drawRect(px * 5, px, r - px * 5, px * 2, Scene.fill(Scene.mix(Papier.map, Papier.knip, .55f)));
            c.restore();
            super.onDraw(c);
        }
    }
    /** Shows with a paper arrow that the list goes on above or below. */
    static void meer(Canvas c, float w, float h, boolean boven, boolean onder) {
        meer(c, w, h, boven, onder, false);
    }
    static void meer(Canvas c, float w, float h, boolean boven, boolean onder, boolean bestanden) {
        float px = Papier.px(c);
        // Keep the tab over the chevron lane on dense two-line file rows, clear of the size and name.
        float cx = bestanden ? Math.max(w / 2, w - px * 8) : w / 2;
        float half = px * (bestanden ? 6 : 11);
        for (int kant = 0; kant < 2; kant++) {
            if (kant == 0 ? !boven : !onder)
                continue;
            float y = kant == 0 ? 0 : h, s = kant == 0 ? 1 : -1;
            c.drawRect(0, Math.min(y, y + s * px), w, Math.max(y, y + s * px), Scene.fill(Papier.rand));
            RectF r = new RectF(cx - half, kant == 0 ? -px * 4 : h - px * 7, cx + half, kant == 0 ? px * 7 : h + px * 4);
            Papier.vlak(c, r, px * 4, Papier.rand);
            r.inset(px, px);
            Papier.vlak(c, r, px * 3, Papier.kaart);
            Paint p = Scene.fill(Papier.inkt);
            for (int i = 0; i < 3; i++) {
                float yy = kant == 0 ? px * (2 + i) : h - px * (3 + i), b = px * (i + .5f);
                c.drawRect(cx - b, yy, cx + b, yy + px, p);
            }
        }
    }

    // ---- Buttons ----
    /**
     * Thick paper button that sinks into the page while it is held. A text that starts with a key
     * ("B   Terug") shows that key as a cap in front of the word.
     */
    static class Knop extends TextView {
        private final RectF tekenvak = new RectF(), kader = new RectF();
        boolean hoofd, gekozen, uit, flits;
        String toets = "";
        /** Shows the A key while this button has the cursor. */
        boolean metA;
        /** Rest position: the pressed one of a pair stays down. */
        float rust;
        int vul;
        private boolean omlaag, vreemd;
        private long sinds;
        /** What the picture on the screen was drawn from. */
        private int getekend = -1, getekendVul, getekendVersie;
        private float getekendRust;
        private String getekendToets;
        /** The words as they were fitted last, and what they were fitted to. */
        private String pasVan, pasKort;
        private float pasBreed, pasHoog, pasVoor, pasMaat, pasUit;
        private Typeface pasLetter;
        private TextPaint pasPen;
        private StaticLayout pasTwee;
        Knop(Context c) {
            super(c);
            setGravity(Gravity.CENTER);
            setIncludeFontPadding(false);
        }
        /** The key in front of the word is only drawn; read aloud it is just the word. */
        @Override
        public void setText(CharSequence t, BufferType soort) {
            super.setText(t, soort);
            String s = t == null ? "" : t.toString();
            if (s.length() > 4 && s.startsWith("   ", 1))
                setContentDescription(s.substring(4));
        }
        @Override
        public void setBackground(Drawable d) {
            vreemd = d != null;
            super.setBackground(d);
        }
        void stand(boolean hoofd, boolean gekozen, boolean uit) {
            this.hoofd = hoofd;
            this.gekozen = gekozen;
            this.uit = uit;
            // the chosen main button always: its walking dashes may have come to rest
            if (hoofd && gekozen || vlaggen() != getekend || vul != getekendVul || rust != getekendRust
                    || Papier.versie != getekendVersie || !toets.equals(getekendToets))
                invalidate();
        }
        private int vlaggen() {
            return (hoofd ? 1 : 0) | (gekozen ? 2 : 0) | (uit ? 4 : 0) | (flits ? 8 : 0) | (metA ? 16 : 0);
        }
        void flits(boolean aan) {
            flits = aan;
            sinds = SystemClock.uptimeMillis();
            invalidate();
        }
        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            if (omlaag != isPressed()) {
                omlaag = isPressed();
                sinds = SystemClock.uptimeMillis();
                invalidate();
            }
        }
        private float druk() {
            float doel = omlaag || flits ? 1 : rust;
            if (!Motion.enabled())
                return doel;
            float q = Math.min(1, (SystemClock.uptimeMillis() - sinds) / (doel >= 1 ? 30f : 110f));
            if (q < 1)
                postInvalidateOnAnimation();
            return doel >= 1 ? Math.max(rust, q) : rust + (1 - rust) * (1 - q);
        }
        @Override
        protected void onDraw(Canvas c) {
            if (vreemd) {
                super.onDraw(c);
                return;
            }
            if (c.isHardwareAccelerated()) {
                getekend = vlaggen();
                getekendVul = vul;
                getekendRust = rust;
                getekendVersie = Papier.versie;
                getekendToets = toets;
            }
            float px = Papier.px(c), w = getWidth(), h = getHeight(), dikte = h > px * 18 ? 3 : 2;
            int grond = flits ? Papier.accent : uit ? Papier.papier : gekozen && !hoofd ? Papier.strook : hoofd ? Papier.accent
                    : vul != 0 ? vul : Papier.kaart;
            int tekst = uit ? Papier.inkt2 : grond == Papier.accent ? Papier.opAccent : grond == Papier.strook ? Papier.strookTekst
                    : grond == Papier.kaart || grond == Papier.map ? Papier.inkt : Papier.op(grond);
            RectF vlak = tekenvak;
            if (uit) {
                vlak.set(0, px * dikte, w, h);
                Papier.vlak(c, vlak, px * 4, Papier.zacht);
                vlak.inset(px, px);
                Papier.vlak(c, vlak, px * 3, grond);
            } else {
                vlak.set(0, 0, w, h);
                Papier.drukknop(c, vlak, px * 4, grond, dikte, druk());
            }
            if (gekozen && !flits) {
                RectF q = kader;
                q.set(vlak);
                q.inset(px, px);
                float fase = Motion.enabled() ? SystemClock.uptimeMillis() % 1200 / 1200f : 0;
                if (hoofd) {
                    Papier.kniplijn(c, q, Papier.opAccent, fase * 2);
                    if (Motion.enabled())
                        Motion.sier(this, 100);
                } else {
                    q.inset(px / 2, px / 2);
                    Papier.rand(c, q, px * 2, px, Papier.accent);
                }
            }
            inhoud(c, vlak, tekst, grond);
        }
        void inhoud(Canvas c, RectF r, int kleur, int grond) {
            float px = Papier.px(c), d = getResources().getDisplayMetrics().density, th = Math.min(r.height() * .62f, 20 * d), gat = 6 * d;
            String s = getText().toString(), t = toets;
            if (t.isEmpty() && s.length() > 4 && s.startsWith("   ", 1) && s.charAt(0) != '‹') {
                t = s.substring(0, 1);
                s = s.substring(4);
            } else if (s.startsWith("‹   ")) {
                t = "‹";
                s = s.substring(4);
            }
            if (t.isEmpty() && metA && gekozen)
                t = "A";
            boolean pijl = t.equals("‹");
            float voor = t.isEmpty() ? 0 : (pijl ? 14 * d : Papier.toetsBreed(t, th)) + gat;
            float ruim = Math.max(1, r.width() - voor - px * 6);
            if (!s.equals(pasVan) || ruim != pasBreed || r.height() != pasHoog || voor != pasVoor
                    || getPaint().getTextSize() != pasMaat || getPaint().getTypeface() != pasLetter)
                pas(s, ruim, r.height(), voor, d);
            TextPaint p = pasPen;
            p.setColor(kleur);
            float breed = pasUit;
            if (pasTwee != null) {
                c.save();
                c.translate(r.centerX() + voor / 2 - ruim / 2, r.centerY() - pasTwee.getHeight() / 2f);
                pasTwee.draw(c);
                c.restore();
            } else
                c.drawText(pasKort, r.centerX() + (voor - breed) / 2, r.centerY() - (p.ascent() + p.descent()) / 2, p);
            float x = r.centerX() - (voor + breed) / 2;
            if (pijl)
                Scene.icon(c, "back", x + 7 * d, r.centerY(), 15 * d, kleur);
            else if (!t.isEmpty())
                Papier.toets(c, t, x + (voor - gat) / 2, r.centerY(), th, grond != Papier.strook);
        }
        /** Fits the words: smaller first, then two lines, then cut off. */
        private void pas(String s, float ruim, float hoog, float voor, float d) {
            pasVan = s;
            pasBreed = ruim;
            pasHoog = hoog;
            pasVoor = voor;
            pasMaat = getPaint().getTextSize();
            pasLetter = getPaint().getTypeface();
            TextPaint p = new TextPaint(getPaint());
            p.setTextAlign(Paint.Align.LEFT);
            float maat = p.getTextSize();
            while (maat > 12 * d && p.measureText(s) > ruim) p.setTextSize(maat -= d / 2);
            float breed = p.measureText(s);
            pasPen = p;
            pasTwee = null;
            if (breed > ruim && hoog > 34 * d && s.indexOf(' ') > 0) {
                pasTwee = StaticLayout.Builder.obtain(s, 0, s.length(), p, (int) ruim)
                                  .setAlignment(Layout.Alignment.ALIGN_CENTER)
                                  .setIncludePad(false)
                                  .setMaxLines(2)
                                  .setEllipsize(TextUtils.TruncateAt.END)
                                  .build();
                pasUit = ruim;
            } else {
                pasKort = TextUtils.ellipsize(s, p, ruim, TextUtils.TruncateAt.END).toString();
                pasUit = p.measureText(pasKort);
            }
        }
    }

    /** Paper slide switch with its state written on it. */
    static final class Schakel extends TextView {
        private final RectF tekenvak = new RectF();
        private static String laatste = "";
        private static boolean was;
        private static long toen;
        private boolean aan;
        private long sinds;
        Schakel(Context c) {
            super(c);
            setGravity(Gravity.CENTER);
        }
        /** Remembers what was just switched, so the knob slides over on the page that is built next. */
        static void gezet(String naam, boolean stand) {
            laatste = naam;
            was = stand;
            toen = SystemClock.uptimeMillis();
        }
        void toon(String naam, boolean stand) {
            aan = stand;
            setText(T.ui(stand ? "Aan" : "Uit"));
            long nu = SystemClock.uptimeMillis();
            sinds = Motion.enabled() && naam.equals(laatste) && was != stand && nu - toen < 1500 ? nu : 0;
            if (sinds != 0)
                laatste = "";
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float q = sinds == 0 ? 1 : Math.min(1, (SystemClock.uptimeMillis() - sinds) / 170f), px = Papier.px(c);
            if (q < 1)
                postInvalidateOnAnimation();
            tekenvak.set(0, 0, getWidth(), getHeight() - px);
            schakel(c, tekenvak, aan ? q : 1 - q, getTextSize());
        }
    }
    /** stand 0 = off, 1 = on. */
    static void schakel(Canvas c, RectF r, float stand, float maat) {
        float px = Papier.px(c), knop = r.height() * .95f;
        boolean aan = stand > .5f;
        int baan = aan ? Papier.GOED : Papier.map;
        Papier.vlak(c, r, px * 4, Papier.rand);
        RectF in = new RectF(r);
        in.inset(px, px);
        Papier.vlak(c, in, px * 3, baan);
        c.drawRect(in.left + px * 2, in.top, in.right - px * 2, in.top + px, Scene.fill(Scene.mix(baan, 0xff10142a, .28f)));
        float x = r.left + (r.width() - knop) * stand;
        String state = T.ui(aan ? "Aan" : "Uit");
        float needed = Scene.breed(state, maat, Scene.black);
        if (needed > r.width() - knop) {
            maat = Math.max(maat * .78f, maat * (r.width() - knop) / needed);
            if (needed * .78f > r.width() - knop)
                state = aan ? "✓" : "–";
        }
        Scene.text(c, state, aan ? (r.left + x) / 2 + px / 2 : (x + knop + r.right) / 2 - px / 2, r.centerY() + px / 2, maat,
                r.width() - knop, aan ? 0xff10142a : Papier.inkt, Scene.black, true);
        RectF k = new RectF(x, r.top - px, x + knop, r.bottom + px);
        RectF v = Papier.knop(c, k, px * 3, Papier.kaart, 2, 0);
        Paint p = Scene.fill(Papier.zacht);
        for (int i = -1; i <= 1; i++)
            c.drawRect(v.centerX() + i * px * 2 - px / 2, v.centerY() - px * 2, v.centerX() + i * px * 2 + px / 2, v.centerY() + px * 2, p);
    }

    /** The picture of a row on its own little square of paper. */
    static void vakje(Canvas c, String kind, float maat) {
        if (FolderArt.icon(kind)) {
            FolderArt.draw(c, kind, maat/2, maat/2, maat);
            return;
        }
        float px = Papier.px(c);
        RectF r = new RectF(0, 0, maat, maat);
        boolean stempel = kind.startsWith("badge:");
        int vul = stempel ? Sheets.tone(kind) : Papier.kaart;
        Papier.vlak(c, r, px * 3, Papier.rand);
        r.inset(px, px);
        Papier.vlak(c, r, px * 2, vul);
        float m = maat / 2;
        if (kind.startsWith("sys:") && ConsoleIcons.get(kind.substring(4)) != null)
            Papier.console(c, kind.substring(4), m, m, maat * .82f);
        else
            Scene.icon(c, kind, m, m, maat * (stempel ? .56f : .66f), stempel ? Papier.op(vul) : Papier.inkt);
    }
}
