package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/**
 * Waiting pages. Dop runs along a road that a pencil draws just before his feet, see Weg.
 * On two screens each screen has its own little play inside its own edges: above Dop runs with the
 * words of what is going on, below the pencil draws one console after another. Everything moves in whole paper
 * pixels at about eleven pictures a second and stands still when animations are off.
 * Kept strictly independent from `m.current` so dialog stacks and navigation state stay clean.
 */
final class LoadingOverlay {
    /** Milliseconds per picture. */
    static final int STAP = 90;

    static final class Handle {
        final Main m;
        final String title, subtitle;
        final Runnable showTask;
        AlertDialog dialog;
        View companionOverlay;
        boolean closed, isDuo;

        Handle(Main owner, String title, String subtitle, long delayMs) {
            m = owner;
            this.title = title;
            this.subtitle = subtitle;
            m.dismissBusy();
            m.busyHandle = this;
            showTask = () -> {
                if (closed || Main.live != m || !m.started || m.isFinishing() || m.isDestroyed())
                    return;
                showNow();
            };
            if (delayMs <= 0)
                showTask.run();
            else
                m.ui.postDelayed(showTask, delayMs);
        }

        private void showNow() {
            try {
                Context ctx = m;
                boolean duo = m.dual() && m.second != null;
                isDuo = duo;

                View primaryContent;
                if (duo) {
                    primaryContent = m.swapped
                            ? new DuoBottomLoaderView(ctx, title, subtitle)
                            : new DuoTopLoaderView(ctx, title, subtitle);
                } else {
                    primaryContent = new SoloLoaderView(ctx, title, subtitle);
                }
                Motion.noFocusHighlight(primaryContent);

                AlertDialog d = new AlertDialog.Builder(ctx,
                        duo ? android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen
                            : (night ? android.R.style.Theme_Material_Dialog_Alert
                                     : android.R.style.Theme_Material_Light_Dialog_Alert))
                        .setView(primaryContent)
                        .setCancelable(false)
                        .create();
                d.setCanceledOnTouchOutside(false);
                d.setOnKeyListener((dlg, code, event) -> true);
                d.show();
                Window w = d.getWindow();
                if (w != null) {
                    Motion.noFocusHighlight(w.getDecorView());
                    if (duo) {
                        w.setBackgroundDrawable(new ColorDrawable(Papier.papier));
                        w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                        w.getDecorView().setPadding(0, 0, 0, 0);
                        w.setDimAmount(0f);
                        Main.fullscreen(w);
                    } else {
                        w.setBackgroundDrawableResource(android.R.color.transparent);
                        w.setDimAmount(.62f);
                        Sheets ui = m.sheets;
                        Rect bounds = m.getWindowManager().getCurrentWindowMetrics().getBounds();
                        int maxW = Math.min(ui.dp(376), bounds.width() - ui.dp(36));
                        int cardH = Math.min(ui.dp(316), bounds.height() - ui.dp(48));
                        w.setLayout(maxW, cardH);
                    }
                }
                dialog = d;
                m.busyDialog = d;

                // The other screen gets a page of its own; nothing travels from one to the other.
                if (duo) {
                    View old = m.second.findViewWithTag("busyOverlay");
                    if (old != null)
                        m.second.removeView(old);
                    View lower = m.swapped
                            ? new DuoTopLoaderView(m.second.getContext(), title, subtitle)
                            : new DuoBottomLoaderView(m.second.getContext(), title, subtitle);
                    lower.setTag("busyOverlay");
                    lower.setClickable(true);
                    lower.setFocusable(false);
                    lower.setDefaultFocusHighlightEnabled(false);
                    m.second.addView(lower, new FrameLayout.LayoutParams(-1, -1));
                    companionOverlay = lower;
                }
            } catch (Exception ignored) {
            }
        }

        void resize() {
            if (closed || dialog == null || !dialog.isShowing())
                return;
            Window w = dialog.getWindow();
            if (w == null)
                return;
            try {
                if (isDuo) {
                    w.setBackgroundDrawable(new ColorDrawable(Papier.papier));
                    w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                    Main.fullscreen(w);
                } else {
                    Sheets ui = m.sheets;
                    Rect bounds = m.getWindowManager().getCurrentWindowMetrics().getBounds();
                    int maxW = Math.min(ui.dp(376), bounds.width() - ui.dp(36));
                    int cardH = Math.min(ui.dp(316), bounds.height() - ui.dp(48));
                    w.setLayout(maxW, cardH);
                }
                w.getDecorView().invalidate();
                if (companionOverlay != null)
                    companionOverlay.invalidate();
            } catch (Exception ignored) {
            }
        }

        /** A second screen came or went: the same waiting page again, for the screens there are now. */
        void volg() {
            if (closed || dialog == null || isDuo == m.dual() && (!isDuo || companionOverlay != null && companionOverlay.getParent() == m.second))
                return;
            weg();
            showNow();
        }

        void dismiss() {
            if (closed)
                return;
            closed = true;
            m.ui.removeCallbacks(showTask);
            if (m.busyHandle == this)
                m.busyHandle = null;
            weg();
        }

        private void weg() {
            if (companionOverlay != null) {
                try {
                    if (companionOverlay.getParent() instanceof ViewGroup)
                        ((ViewGroup) companionOverlay.getParent()).removeView(companionOverlay);
                } catch (Exception ignored) {
                }
                companionOverlay = null;
            }
            if (dialog != null) {
                try {
                    if (m.busyDialog == dialog)
                        m.busyDialog = null;
                    if (dialog.isShowing())
                        dialog.dismiss();
                } catch (Exception ignored) {
                }
                dialog = null;
                // on two screens the shelves stood still underneath
                if (isDuo)
                    m.redrawShelves();
            }
        }
    }

    static Handle show(Main m, String title, String subtitle) {
        return new Handle(m, title, subtitle, 0L);
    }

    static Handle showDelayed(Main m, String title, String subtitle, long delayMs) {
        return new Handle(m, title, subtitle, delayMs);
    }

    // -------------------------------------------------------------------------
    // Pictures on the waiting pages
    // -------------------------------------------------------------------------

    private static final android.util.LruCache<String, Bitmap> knipsels = new android.util.LruCache<>(48);

    /** A console cut out of paper: hard pixels with a paper edge all around. */
    static Bitmap knipsel(String naam, int n) {
        int rand = Papier.knip;
        String id = naam + n + ' ' + rand + ' ' + Papier.accent + ' ' + Papier.inkt;
        Bitmap b = knipsels.get(id);
        if (b != null)
            return b;
        Bitmap bron = Papier.consolePixels(naam, n);
        if (bron == null)
            bron = Papier.prent("pad", Papier.inkt, Papier.accent, 0xffffffff);
        int w = bron.getWidth(), h = bron.getHeight(), top = h, bodem = -1;
        int[] in = new int[w * h], uit = new int[(w + 2) * (h + 1)];
        bron.getPixels(in, 0, w, 0, 0, w, h);
        for (int i = 0; i < in.length; i++)
            if (in[i] >>> 24 > 0) {
                top = Math.min(top, i / w);
                bodem = Math.max(bodem, i / w);
            }
        if (bodem < 0)
            return bron;
        // stand on the lowest filled row, so nothing floats above the ruler
        int zak = h - 1 - bodem;
        for (int y = h - 1; y >= 0; y--)
            for (int x = 0; x < w; x++) {
                int v = y - zak >= 0 ? in[(y - zak) * w + x] : 0;
                if (v >>> 24 == 0)
                    continue;
                for (int dy = 0; dy <= 2; dy++)
                    for (int dx = 0; dx <= 2; dx++) {
                        int at = (y + dy) * (w + 2) + x + dx;
                        if (at < uit.length && uit[at] == 0)
                            uit[at] = rand;
                    }
            }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int v = y - zak >= 0 ? in[(y - zak) * w + x] : 0;
                if (v >>> 24 > 0)
                    uit[(y + 1) * (w + 2) + x + 1] = v;
            }
        b = Bitmap.createBitmap(uit, w + 2, h + 1, Bitmap.Config.ARGB_8888);
        knipsels.put(id, b);
        return b;
    }
    /** Size of one scene pixel in canvas units: whole screen pixels, and whole paper pixels when there is room. */
    static float cel(Canvas c, float breed, float hoog, int kolommen, int rijen) {
        float s = Papier.schaal(c), dev = Math.min(breed * s / kolommen, hoog * s / rijen), half = Math.max(1, Math.round(Papier.korrel / 2));
        return (dev >= half ? (float) Math.floor(dev / half) * half : Math.max(1, (float) Math.floor(dev))) / s;
    }
    static long klok() {
        // without animations: Dop at the foot of the stairs, a tree behind him
        return Motion.enabled() ? SystemClock.uptimeMillis() : 900 * STAP;
    }
    private static final String[] CONSOLES = {"GBA", "PS2", "N64", "PSP", "SNES", "DS", "PS1", "GB", "DC", "NES"};
    /** The run along the road he makes himself. Fills vak from the foot upwards and never draws outside it. */
    static void drawLoop(Canvas c, RectF vak, long nu) {
        Weg.teken(c, vak, nu / STAP);
    }

    /**
     * The pencil draws a line, a console folds up out of it, stands for a moment and folds away again, and
     * the rubber wipes the line for the next one. For the second screen, so it does not repeat the first.
     */
    static void drawPopup(Canvas c, RectF vak, long nu) {
        final int beurt = 27, half = 21;
        // the pencil sticks out on the right, so the line itself lies a little to the left
        float u = cel(c, vak.width(), vak.height(), 56, 36);
        long tik = nu / STAP;
        int deel = Motion.enabled() ? (int) (tik % beurt) : 12;
        float voet = Papier.stipY(vak.bottom - 3 * u), l = Papier.stipX(vak.centerX()) - (half + 6) * u;
        // seven pictures to draw the line, four to wipe it, and the console in between
        int lang = deel < 7 ? (deel + 1) * 6 : deel < 23 ? half * 2 : (beurt - 1 - deel) * half * 2 / 4;
        float op = deel < 7 ? 0 : deel < 11 ? Weg.klap((deel - 6) / 4f) : deel < 20 ? 1 : Weg.klap((23 - deel) / 4f);
        c.drawRect(l, voet, l + lang * u, voet + 2 * u, fill(Papier.inkt));
        Paint licht = fill(Papier.zacht);
        for (int x = 3; x < lang; x += 6) c.drawRect(l + x * u, voet + 3 * u, l + (x + 1) * u, voet + 5 * u, licht);
        Bitmap b = knipsel(CONSOLES[(int) Math.floorMod(tik / beurt, (long) CONSOLES.length)], 32);
        int bw = b.getWidth(), hoog = Math.round(b.getHeight() * op);
        if (hoog > 0) {
            float x = l + (half - bw / 2) * u;
            c.drawRect(x + 3 * u, voet - u, x + (bw + 2) * u, voet, fill(0x40101533));
            Papier.punten(c, b, x, voet - hoog * u, x + bw * u, voet, null);
        }
        // little stars jump off when it stands up
        if (deel >= 10 && deel < 16 && Motion.enabled()) {
            int k = deel - 10;
            int[][] weg = {{-15, 20}, {15, 24}, {-19, 11}, {19, 13}};
            for (int i = 0; i < weg.length; i++) {
                float sx = l + (half + Math.round(weg[i][0] * (1 + k * .06f))) * u, sy = voet - (weg[i][1] + k) * u;
                int arm = k < 2 ? 1 : k < 4 ? 2 : 1;
                Paint p = fill(i % 2 == 0 ? Papier.accent : Papier.GOUD);
                c.drawRect(sx - arm * u, sy, sx + (arm + 1) * u, sy + u, p);
                c.drawRect(sx, sy - arm * u, sx + u, sy + (arm + 1) * u, p);
            }
        }
        // while the console stands there the pencil waits at the end of the line and hops along once
        Weg.potlood(c, l + lang * u, voet - (deel == 9 || deel == 10 ? 3 : 0) * u, u, deel < 7 || deel >= 23 ? tik : -1, deel >= 23);
    }

    /** Words, one centred line that shrinks before it is cut off. */
    private static void regel(Canvas c, String tekst, float cx, float cy, float maat, float klein, float breed, int kleur, Typeface letter) {
        android.text.TextPaint t = new android.text.TextPaint(1);
        t.setTypeface(letter);
        t.setTextSize(maat);
        tekst = T.ui(tekst);
        float w = t.measureText(tekst);
        text(c, tekst, cx, cy, w <= breed ? maat : Math.max(klein, maat * breed / w), breed, kleur, letter, true);
    }

    /** The still part of a waiting page; written down again when the colours or the paper pixel change. */
    private static final class Vast {
        private final Laag laag;
        private int versie;
        private float korrel;
        Vast(String naam) {
            laag = new Laag(naam, false);
        }
        void teken(Canvas c, View v, Laag.Tekenaar t) {
            if (versie != Papier.versie || korrel != Papier.korrel) {
                versie = Papier.versie;
                korrel = Papier.korrel;
                laag.vuil();
            }
            laag.teken(c, v.getWidth(), v.getHeight(), t);
        }
    }

    // -------------------------------------------------------------------------
    // Upper screen of a dual device
    // -------------------------------------------------------------------------
    static final class DuoTopLoaderView extends View {
        final String title, subtitle;
        /** The words and the binding: written down once, above the run. */
        private final Vast vast = new Vast("wachtboven");
        private final RectF vak = new RectF();
        DuoTopLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(T.ui(title) + " " + T.ui(subtitle));
        }
        @Override
        protected void onDraw(Canvas c) {
            if (getWidth() <= 0 || getHeight() <= 0)
                return;
            float s = Math.min(getWidth() / 630f, getHeight() / 355f), w = getWidth() / s, h = getHeight() / s;
            c.save();
            c.scale(s, s);
            Papier.vel(c, 0, 0, w, h);
            vak.set(Papier.px(c) * 9, h * .34f, w + 2, h * .93f);
            drawLoop(c, vak, klok());
            c.restore();
            vast.teken(c, this, r -> {
                r.save();
                r.scale(s, s);
                Papier.spiraal(r, 0, 0, h, Papier.px(r) * 8);
                float y = Papier.titel(r, title, Showcase.KANT, 26, w * .8f, h * .24f, 40, 22, 2, 1) + 9;
                if (Papier.etiketBreed(null, subtitle, 26) > w * .8f)
                    Papier.briefje(r, subtitle, Showcase.KANT, y, w * .8f, 16, 2);
                else if (!subtitle.isEmpty())
                    Papier.etiket(r, null, subtitle, Showcase.KANT, y + 13, 26, Papier.kaart, Papier.inkt, w * .8f);
                r.restore();
            });
            if (Motion.enabled())
                Motion.straks(this, Dop.straks(STAP));
        }
    }

    // -------------------------------------------------------------------------
    // Lower screen of a dual device
    // -------------------------------------------------------------------------
    static final class DuoBottomLoaderView extends View {
        final String title, subtitle;
        /** The line under the drawing: written down once. */
        private final Vast vast = new Vast("wachtonder");
        private final RectF vak = new RectF();
        DuoBottomLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(T.ui("DuoShop maakt alles klaar…"));
        }
        @Override
        protected void onDraw(Canvas c) {
            if (getWidth() <= 0 || getHeight() <= 0)
                return;
            float s = Math.min(getWidth() / 640f, getHeight() / 480f), w = getWidth() / s, h = getHeight() / s;
            c.save();
            c.scale(s, s);
            Papier.vel(c, 0, 0, w, h);
            vak.set(w * .12f, h * .06f, w * .88f, h * .68f);
            drawPopup(c, vak, klok());
            c.restore();
            vast.teken(c, this, r -> {
                r.save();
                r.scale(s, s);
                regel(r, "DuoShop maakt alles klaar…", w / 2, h * .775f, 26, 15, w * .86f, Papier.inkt, display);
                r.restore();
            });
            c.save();
            c.scale(s, s);
            vak.set(w / 2 - 150, h * .85f, w / 2 + 150, h * .85f + 14);
            Papier.balk(c, vak, Motion.enabled() ? -1 : .35f, Papier.accent);
            c.restore();
            if (Motion.enabled())
                Motion.straks(this, Dop.straks(STAP));
        }
    }

    // -------------------------------------------------------------------------
    // One screen: everything on one card
    // -------------------------------------------------------------------------
    static final class SoloLoaderView extends View {
        final String title, subtitle;
        /** The words and the binding: written down once, above the run. */
        private final Vast vast = new Vast("wachtkaart");
        private final RectF blad = new RectF(), vak = new RectF();
        SoloLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(T.ui(title) + " " + T.ui(subtitle));
        }
        @Override
        protected void onDraw(Canvas c) {
            if (getWidth() <= 0 || getHeight() <= 0)
                return;
            float s = getResources().getDisplayMetrics().density, w = getWidth() / s, h = getHeight() / s;
            c.save();
            c.scale(s, s);
            float px = Papier.px(c), rug = px * 7;
            blad.set(0, 0, w - px * 3, h - px * 3);
            c.drawRect(px * 3, px * 3, w, h, fill(Papier.schaduw));
            c.drawRect(blad, fill(Papier.rand));
            c.save();
            c.clipRect(px, px, blad.right - px, blad.bottom - px);
            Papier.vel(c, px, px, blad.right, blad.bottom);
            float onder = subtitle.isEmpty() ? 74 : Math.min(118, h * .40f), links = rug + px * 8, mid = (links + blad.right - px * 3) / 2,
                  breed = blad.right - px * 5 - links;
            // plain paper under the ruler, so the words read easily
            c.drawRect(px + rug, h - onder - px * 2, blad.right, blad.bottom, fill(Papier.kaart));
            vak.set(px + rug, px * 4, blad.right - px, h - onder);
            drawLoop(c, vak, klok());
            c.restore();
            c.restore();
            vast.teken(c, this, r -> {
                r.save();
                r.scale(s, s);
                r.clipRect(px, px, blad.right - px, blad.bottom - px);
                Papier.spiraal(r, px, px, blad.bottom - px, rug);
                float y = h - onder + 20;
                regel(r, title, mid, y, 23, 13, breed, Papier.inkt, display);
                if (!subtitle.isEmpty())
                    lines(r, subtitle, mid, y + 13 + (onder - 66) / 2, breed, onder - 60, 15, 2, Papier.inkt, body);
                r.restore();
            });
            c.save();
            c.scale(s, s);
            c.clipRect(px, px, blad.right - px, blad.bottom - px);
            vak.set(links, blad.bottom - px * 4 - 10, blad.right - px * 5, blad.bottom - px * 4);
            Papier.balk(c, vak,
                    Motion.enabled() ? -1 : .35f, Papier.accent);
            c.restore();
            if (Motion.enabled())
                Motion.straks(this, Dop.straks(STAP));
        }
    }
}
