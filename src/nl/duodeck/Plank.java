package nl.duodeck;

import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.os.SystemClock;
import android.text.*;
import nl.duodeck.Catalog.Game;

/** Everything that stands on a shelf: covers on a ruler, the slip on the chosen one and the paper dock. */
final class Plank {
    /** Height of the ruler under every row. */
    static final float LAT = 8;
    private static final Paint beeld = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    /** Size of a cover inside the given room, in its own shape. */
    static float[] maat(Game g, float maxW, float maxH) {
        Bitmap b = Media.get(g);
        float v = b != null ? b.getWidth() / (float) b.getHeight() : Media.loading(g) ? .76f : 312 / 420f;
        v = Math.max(.5f, Math.min(1.9f, v));
        float h = Math.min(maxH, maxW / v);
        return new float[] {h * v, h};
    }

    /**
     * A cover standing on the ruler. voet = top of the ruler, om 0..1 = chosen: it comes up a little and
     * makes room for its slip, op 0..1 = unfolded from the paper, druk = held by a finger.
     */
    static void hoes(Canvas c, DeckView v, Game g, float cx, float voet, float maxW, float maxH, float om,
            float op, boolean druk) {
        float px = Papier.px(c);
        float[] m = maat(g, maxW, maxH);
        float w = m[0], h = m[1], til = til(px, om);
        c.save();
        c.translate(cx, voet - til);
        if (op < 1)
            c.scale(1, Math.max(.02f, op));
        if (druk)
            c.scale(.95f, .95f);
        RectF r = new RectF(-w / 2, -h, w / 2, 0);
        float dik = px * 2;
        Kleuren k = Kleuren.van(g);
        // hard shadow on the page, then the side of the box
        if (til > 0)
            c.drawRect(r.left + px * 2, 0, r.right + dik + px, til, fill(Papier.schaduw));
        c.drawRect(r.right + dik, r.top + px * 3, r.right + dik + px, 0, fill(Papier.schaduw));
        c.drawRect(r.right, r.top + px, r.right + dik + px, 0, fill(Papier.rand));
        c.drawRect(r.right, r.top + px * 2, r.right + dik, -px, fill(k.diep));
        voorkant(c, v, g, r, om);
        c.restore();
    }
    private static void voorkant(Canvas c, DeckView v, Game g, RectF r, float om) {
        float px = Papier.px(c);
        Bitmap b = Media.get(g);
        int alpha = b == null ? 255 : Media.alpha(g);
        boolean laadt = b == null && Media.loading(g);
        if (alpha < 255)
            v.needsFrame = true;
        else if (laadt && !(v.mode == 0 && v.solo.scroll) && !v.stil())
            // the pixels step at this pace; on a phone every tile keeps its own time
            v.straks(60);
        if (alpha < 255 || laadt) {
            c.drawRect(r, fill(mix(Papier.kaart, systemColor(g.system), .18f)));
            Papier.console(c, g.system, r.centerX(), r.centerY(), Math.min(r.width(), r.height()) * .56f);
            if (laadt)
                shimmer(c, r);
        }
        if (!laadt) {
            beeld.setAlpha(alpha);
            boolean kaal = v.mode == 0 && v.solo.scroll;
            Bitmap eigen = b != null ? b : Doos.hoes(g, !kaal, true);
            if (eigen == null) {
                // one home-made cover per picture, so that leafing through never waits for them
                v.needsFrame = true;
                c.drawRect(r, fill(mix(Papier.kaart, systemColor(g.system), .18f)));
            } else
                c.drawBitmap(eigen, null, r, beeld);
        }
        RectF rand = new RectF(r);
        rand.inset(px / 2, px / 2);
        Papier.rand(c, rand, 0, px, Papier.rand);
        if (om > .3f) {
            rand.inset(px / 2, px / 2);
            Papier.rand(c, rand, 0, px * 2, Papier.accent);
        }
        float t = Math.max(12, Math.min(18, r.width() * .22f));
        if ((v.mode == 2 || v.mode == 0 && !v.solo.scroll) && v.blad.showTitles && !Systems.entries.containsKey(v.m.filter)
                && b != null && !v.m.stars.contains(g.key())) {
            String label = shortCode(g.system);
            float h = 14, width = Math.min(r.width() + 4, Papier.etiketBreed(null, label, h));
            Papier.etiket(c, null, label, r.right - width + 3, r.top + h * .37f,
                    h, Papier.kaart, Papier.inkt, width);
        }
        if (v.m.isOwned(g))
            hoekje(c, "check", r.left, r.bottom - strookHoog(r.height()) * om, t, true, 0xff10142a, Papier.GOED);
        if (om < .5f && v.m.stars.contains(g.key()) && !"★".equals(v.m.filter))
            // the slip of a chosen cover tells this already; upstairs, because Dop stands at the foot of the cover beside it
            hoekje(c, "liked", r.right, v.mode == 0 && v.solo.scroll ? r.bottom : r.top + t + px, t, false, Papier.accent, Papier.opAccent);
    }
    /** A small square in a corner of the cover. */
    private static void hoekje(Canvas c, String prent, float x, float onder, float t, boolean links, int vul, int kleur) {
        float px = Papier.px(c), l = links ? x : x - t;
        c.drawRect(l - (links ? 0 : px), onder - t - px, l + t + (links ? px : 0), onder, fill(Papier.rand));
        c.drawRect(l + (links ? px : 0), onder - t, l + t - (links ? 0 : px), onder - px, fill(vul));
        icon(c, prent, l + t / 2, onder - t / 2, t * .8f, kleur);
    }
    /** How far a chosen cover comes up from the ruler, in whole paper pixels. */
    private static float til(float px, float om) {
        return Math.round(3 * om) * px;
    }
    /** Height of the slip along the foot of a chosen cover. */
    private static float strookHoog(float hoes) {
        return Math.max(17, Math.min(22, hoes * .25f));
    }
    /**
     * The slip along the foot of the chosen cover: what the buttons do here. The picture stays in sight, so
     * the slip sticks out on the right where the cover is narrow; ruimte = how far it may go from the middle.
     */
    static void strookje(Canvas c, Main m, Game g, float cx, float voet, float maxW, float maxH, float om, boolean toetsen,
            float ruimte) {
        if (om < .05f)
            return;
        float px = Papier.px(c), hoes = maat(g, maxW, maxH)[1], l = -maat(g, maxW, maxH)[0] / 2, h = strookHoog(hoes);
        String fav = m.controls.favLabel();
        float s = 1, rand = 3, gat = 3, kop, open, hart, knop, w;
        while (true) {
            kop = h * .68f * s;
            open = breed(T.ui("Open"), h * .62f * s);
            hart = h * .66f * s;
            knop = toetsen ? Papier.toetsBreed(fav, h * .6f * s) + 1 : 0;
            w = rand * 2 + kop + gat + open + gat * 1.6f + hart + knop;
            if (w <= ruimte - l || s < .7f)
                break;
            s -= .04f;
        }
        c.save();
        c.translate(cx, voet - til(px, om));
        c.scale(1, om);
        RectF r = new RectF(l, -h, Math.max(l + w, -l), 0);
        Papier.kaart(c, r, 0, Papier.kaart, Papier.accent, 1);
        // room that is left goes between the two, so each stands on its own side
        float cy = r.centerY(), x = r.left + rand, rechts = r.right - rand;
        if (toetsen)
            Papier.toets(c, "A", x + kop / 2, cy - px * .5f, kop, true);
        else
            icon(c, "stylus", x + kop / 2, cy, kop, Papier.inkt);
        text(c, T.ui("Open"), x + kop + gat, cy, h * .62f * s, open + 2, Papier.inkt, bold, false);
        if (toetsen)
            Papier.toets(c, fav, rechts - (knop - 1) / 2, cy - px * .5f, h * .6f * s, true);
        icon(c, m.stars.contains(g.key()) ? "liked" : "heart", rechts - knop - hart / 2, cy, hart, Papier.inkt);
        c.restore();
    }
    /** The tag that hangs from the ruler: which console, and what it costs in space. */
    static void prijs(Canvas c, Main m, Game g, float cx, float cy, float max, boolean console, boolean available) {
        String maat = g.bytes > 0 ? Main.maat(g.bytes) : "";
        String rawScore = Main.scoreOf(g);
        String score = !rawScore.isEmpty() ? formatBadgeScore(rawScore) : "";
        if (!available && g.guide && m.browser.here())
            maat = "Titel";
        String key = console ? "sys:" + g.system : null, tekst = maat.isEmpty() ? console ? shortCode(g.system) : "" : maat;
        // without a picture of the console the label shows its code; once is enough
        if (key != null && maat.isEmpty() && Papier.consolePixels(g.system, 16) == null)
            key = null;
        float px = Papier.px(c), h = Math.max(17, 9 * px), a = tekst.isEmpty() ? 0 : Papier.etiketBreed(key, tekst, h), b = score.isEmpty() ? 0 : Papier.etiketBreed(null, score, h);
        if (a + b > max && a > 0 && b > 0 && a + b > max + 6) {
            tekst = maat.isEmpty() ? tekst : maat.replace(" ", "");
            a = Papier.etiketBreed(key, tekst, h);
            if (a + b > max + 6)
                b = 0;
        }
        float x = cx - (a + b - (a > 0 && b > 0 ? px : 0)) / 2;
        if (a > 0)
            Papier.etiket(c, key, tekst, x, cy, h, Papier.kaart, Papier.inkt, Math.min(a, max));
        if (b > 0)
            Papier.etiket(c, null, score, x + a - (a > 0 ? px : 0), cy, h, Papier.GOUD, 0xff10142a, b);
    }

    static String dockLabel(String name, float width, float size) {
        String full = T.ui(name);
        if (Scene.breed(full, size, black) <= width)
            return full;
        String shorter = T.compact(name);
        return Scene.breed(shorter, size, black) < Scene.breed(full, size, black) ? shorter : full;
    }
    /** Six paper buttons along the bottom edge, and the shortcut between shelf and dock. */
    static void dock(Canvas c, DeckView v, float l, float t, float stap, float hoog, float r3) {
        Main m = v.m;
        float px = Papier.px(c), groot = hoog > 60 ? 12f : 11.4f, ruim = stap - px * 5;
        float maat = Math.max(10.3f, past(ruim, groot, T.ui("Instellingen"), T.ui("Favorieten"), T.ui("Downloads")));
        for (int i = 0; i < v.tools.length; i++) {
            boolean hot = m.focus == i;
            boolean hier = i == 0 && m.filter.equals("Alles") && m.query.isEmpty() || i == 1 && Systems.entries.containsKey(m.filter)
                    || i == 3 && m.filter.equals("★");
            RectF r = new RectF(l + i * stap + px, t, l + (i + 1) * stap - px * 1.5f, t + hoog);
            boolean druk = v.names[i].equals(v.druk);
            int vul = hot ? Papier.accent : hier ? Papier.strook : Papier.kaart;
            int kleur = hot ? Papier.opAccent : hier ? Papier.strookTekst : Papier.inkt;
            RectF in = Papier.knop(c, r, 6, vul, 2, druk ? 1 : hier && !hot ? .5f : 0);
            float cy = in.top + in.height() * .37f, ic = Math.min(hoog * .46f, 26);
            icon(c, v.tools[i], in.centerX(), cy, ic, kleur);
            String label = dockLabel(v.names[i], ruim, 9.7f);
            float width = Scene.breed(label, maat, black);
            float size = Math.max(8.5f, Math.min(maat, maat * ruim / Math.max(1, width)));
            float space = stap - px * 3;
            float actual = Scene.breed(label, size, black);
            if (actual > space) {
                c.save();
                c.scale(Math.max(.8f, space / actual), 1f, in.centerX(), 0);
            }
            text(c, label, in.centerX(), in.bottom - maat * .82f, size, Math.max(space, Math.min(actual + 1, space * 1.25f)),
                    kleur, hot || hier ? black : bold, true);
            if (actual > space)
                c.restore();
            if (i == 4 && m.hasActiveDownload()) {
                float q = px * 5, x = in.centerX() + ic * .55f, y = in.top + px * 2;
                boolean aan = !Motion.enabled() || SystemClock.uptimeMillis() / 500 % 2 == 0;
                c.drawRect(x, y, x + q, y + q, fill(Papier.rand));
                c.drawRect(x + px, y + px, x + q - px, y + q - px, fill(aan ? Papier.GOUD : Papier.kaart));
                if (Motion.enabled())
                    v.straks(500);
            }
            if (hot)
                v.kniplijn(c, in, Papier.opAccent);
        }
        if (r3 > 0) {
            boolean in = m.focus >= 0;
            float x = l + v.tools.length * stap;
            RectF r = new RectF(x + px, t, x + r3 - px, t + hoog);
            RectF b = Papier.knop(c, r, 6, Papier.map, 2, 0);
            Papier.toets(c, "R3", b.centerX(), b.top + b.height() * .36f, 16, true);
            text(c, T.ui(in ? v.listScroll() ? "Lijst" : "Plank" : "Menu"), b.centerX(), b.bottom - maat * .82f, maat, r3 - px * 3, Papier.inkt, bold, true);
        }
    }
    /** The place where the second line of a high label begins, or -1 when the text stands on one line. */
    private static int knip(String s, float ruimte, float hoog, float maat) {
        int knip = hoog < 28 || breed(s, maat) <= ruimte ? -1 : s.lastIndexOf(' ');
        while (knip > 0 && breed(s.substring(0, knip), 12.5f) > ruimte) knip = s.lastIndexOf(' ', knip - 1);
        return knip;
    }
    /** Whether a label of this size can tell all of it. */
    static boolean past(String ruw, float breed, float hoog) {
        String s = T.ui(ruw.replace("   ·   ", " · ").replace("   ", " "));
        float maat = Math.min(15, hoog * .68f), ruimte = breed - hoog * 1.14f - 5;
        int knip = knip(s, ruimte, hoog, maat);
        return knip > 0 ? breed(s.substring(knip + 1), 12.5f) <= ruimte + 2 : breed(s, maat) <= ruimte;
    }
    /** A slip with news: loading, downloading or something that went wrong. */
    static void nieuws(Canvas c, DeckView v, String ruw, RectF vak, boolean laadt) {
        Main m = v.m;
        boolean haalt = ruw.startsWith("↓"), fout = !haalt && !laadt && !m.errors.isEmpty() && m.bericht().isEmpty();
        boolean klaar = ruw.startsWith(QuickFolders.READY + " ✓");
        boolean deels = fout && !m.rows.isEmpty();
        if (klaar) {
            ruw = ruw.replace(" ✓", "");
            laadt = false;
        }
        String s = T.ui((haalt ? ruw.substring(1).trim() : ruw).replace("   ·   ", " · ").replace("   ", " "));
        float px = Papier.px(c), maat = Math.min(15, vak.height() * .68f), kop = vak.height() * (ruw.isEmpty() ? 1.12f : 1.14f);
        // a little smaller rather than cut off, when that is enough
        while (maat > 13 && breed(s, 13) + kop + 10 <= vak.width() && breed(s, maat) + kop + 10 > vak.width()) maat -= .5f;
        float w = ruw.isEmpty() ? kop : Math.min(vak.width(), kop + breed(s, maat) + 10);
        RectF r = new RectF(vak.left, vak.top, vak.left + w, vak.bottom);
        Papier.kaart(c, r, vak.height() * .25f, klaar ? Papier.GOED : fout && !deels ? Papier.GOUD : Papier.kaart, Papier.rand, 0);
        int kleur = klaar || fout && !deels ? 0xff10142a : Papier.inkt;
        float x = r.left + (ruw.isEmpty() ? kop * .5f : vak.height() * .56f), cy = r.centerY();
        if (klaar)
            icon(c, "check", x, cy, vak.height() * .64f, kleur);
        else if (haalt)
            icon(c, "download", x, cy, vak.height() * .72f, kleur);
        else if (laadt) {
            // three dots that take turns
            int stap = Motion.enabled() ? (int) (SystemClock.uptimeMillis() / 220 % 3) : 1;
            for (int i = 0; i < 3; i++) {
                float a = x + (i - 1) * px * 3, y = cy - (i == stap ? px : 0);
                c.drawRect(a - px, y - px, a + px, y + px, fill(i == stap ? Papier.accent : Papier.zacht));
            }
            v.straks(110);
        } else
            icon(c, "info", x, cy, vak.height() * .72f, kleur);
        float ruimte = r.width() - kop - 5;
        int knip = haalt ? -1 : knip(s, ruimte, vak.height(), maat);
        if (knip > 0) {
            // the high label of a phone has room for a second line
            text(c, s.substring(0, knip), r.left + kop, cy - 6.5f, 12.5f, ruimte + 2, kleur, bold, false);
            text(c, s.substring(knip + 1), r.left + kop, cy + 6.5f, 12.5f, ruimte + 2, kleur, bold, false);
        } else
            text(c, s, r.left + kop, cy, maat, ruimte, kleur, bold, false);
        if (haalt) {
            BackgroundRunner.Active bezig = BackgroundRunner.active;
            Transfer.Task taak = Transfer.current;
            int pct = taak != null ? taak.progress : bezig != null ? bezig.progress : 0;
            if (pct > 0)
                c.drawRect(r.left + px * 2, r.bottom - px * 2, r.left + px * 2 + (r.width() - px * 4) * Math.min(100, pct) / 100f, r.bottom - px, fill(Papier.accent));
        }
    }
    /** One place of a long ruler; the pieces of a row join without a seam. */
    static void latdeel(Canvas c, float l, float t, float r, float hoog) {
        float px = Papier.px(c);
        c.drawRect(l, t + hoog, r, t + hoog + px * 2, fill(Papier.schaduw));
        c.drawRect(l, t, r, t + hoog, fill(Papier.rand));
        c.drawRect(l, t + px, r, t + hoog - px, fill(Papier.kaart));
        Paint p = fill(Papier.rand);
        int n = Math.max(5, Math.round((r - l) / (px * 4)) / 5 * 5);
        for (int i = 0; i < n; i++) {
            float x = l + (r - l) * i / n, d = i % 5 == 0 ? px * 3 : px * 1.5f;
            c.drawRect(x, t + px, x + px * .75f, t + px + d, p);
        }
    }
    /** A paper picture for a real button. */
    static final class Icoon extends android.graphics.drawable.Drawable {
        final String prent;
        final int maat, kleur;
        Icoon(String prent, int maat, int kleur) {
            this.prent = prent;
            this.maat = maat;
            this.kleur = kleur;
            setBounds(0, 0, maat, maat);
        }
        @Override
        public void draw(Canvas c) {
            Rect r = getBounds();
            icon(c, prent, r.exactCenterX(), r.exactCenterY(), prent.startsWith("sys:") ? maat * .8f : maat, kleur);
        }
        @Override
        public int getIntrinsicWidth() {
            return maat;
        }
        @Override
        public int getIntrinsicHeight() {
            return maat;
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
    /** The largest letter at which every word fits. Widths grow in steps on some screens, so this measures each size. */
    private static float past(float ruimte, float groot, String... woorden) {
        float maat = groot;
        for (String w : woorden)
            while (maat > 9.4f && breed(w, maat) > ruimte) maat = Math.max(9.4f, maat - .4f);
        return maat;
    }
    /** Measured the way Scene.text writes it: without subpixels every letter is rounded and a word may not fit. */
    static float breed(String tekst, float maat) {
        return Scene.breed(tekst, maat, bold);
    }
}
