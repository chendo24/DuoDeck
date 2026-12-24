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
 * Waiting pages. Krabbel runs along a ruler while consoles and school things fold up out of the paper.
 * On two screens each screen has its own little play inside its own edges: above Krabbel runs with the
 * words of what is going on, below one console after another unfolds. Everything moves in whole paper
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
                    w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                    Main.fullscreen(w);
                } else {
                    Sheets ui = m.sheets;
                    Rect bounds = m.getWindowManager().getCurrentWindowMetrics().getBounds();
                    int maxW = Math.min(ui.dp(376), bounds.width() - ui.dp(36));
                    int cardH = Math.min(ui.dp(316), bounds.height() - ui.dp(48));
                    w.setLayout(maxW, cardH);
                }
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
    // The run along the ruler
    // -------------------------------------------------------------------------

    /** Things along the road. Everything without "sys:" in front of "!" lies on the ruler: Krabbel jumps it. */
    private static final String[] WEG = {"sys:GB", "sys:N64", "!gum", "sys:PS1", "boeken", "sys:SNES", "!slijper",
            "sys:GBA", "sys:DC", "inktpot", "sys:PS2", "!boeken", "sys:NES", "sys:PSP"};
    /** Room one thing takes along the road, in scene pixels. */
    private static final int PAS = 33;
    private static final android.util.LruCache<String, Bitmap> knipsels = new android.util.LruCache<>(48);

    /** A picture cut out of paper: hard pixels with a paper edge all around. */
    static Bitmap knipsel(String naam, int n) {
        int rand = Papier.knip;
        String id = naam + n + ' ' + rand + ' ' + Papier.accent + ' ' + Papier.inkt;
        Bitmap b = knipsels.get(id);
        if (b != null)
            return b;
        Bitmap bron = naam.startsWith("sys:") ? Papier.consolePixels(naam.substring(4), n)
                : Papier.prent(naam, Papier.inkt, Papier.accent, night ? Papier.zacht : 0xffffffff);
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
    private static float cel(Canvas c, float breed, float hoog, int kolommen, int rijen) {
        float s = Papier.schaal(c), dev = Math.min(breed * s / kolommen, hoog * s / rijen), half = Math.max(1, Papier.korrel / 2);
        return (dev >= half ? (float) Math.floor(dev / half) * half : Math.max(1, (float) Math.floor(dev))) / s;
    }
    static long klok() {
        return Motion.enabled() ? SystemClock.uptimeMillis() : 5400;
    }
    /** 0..1: how far a thing has folded up; just over 1 while it swings past upright. */
    private static float klap(float t) {
        return t <= 0 ? 0 : t >= 1 ? 1 : t < .62f ? t / .62f * 1.14f : 1.14f - (t - .62f) / .38f * .14f;
    }

    /**
     * The run: Krabbel keeps his place while the ruler slides past below him. Fills vak from the ruler at
     * the bottom upwards and never draws outside it.
     */
    static void drawLoop(Canvas c, RectF vak, long nu) {
        float s = Papier.schaal(c), u = cel(c, vak.width(), vak.height(), 62, 43);
        int kol = (int) (vak.width() / u), lineaal = 7;
        long stap = nu / STAP, schuif = stap * 2;
        float voet = Papier.stipY(vak.bottom - (lineaal + 1) * u), l = Papier.stipX(vak.left + (vak.width() - kol * u) / 2),
              r = l + kol * u;
        c.save();
        c.clipRect(l, vak.top, r + u, vak.bottom);
        // clouds pass by slower than the ruler
        if (vak.height() > 52 * u || kol > 90)
            for (int i = 0; i < 1 + kol / 60; i++) {
                float ver = kol + 40, wx = ver - Math.floorMod(stap / 3 + i * 53L, (long) ver) - 20;
                Papier.prent(c, "wolk", l + wx * u, Math.max(vak.top + 9 * u, voet - (46 + i * 13 % 17) * u), 16 * u,
                        Papier.zacht, 0, night ? 0 : Papier.kaart);
            }
        // what folds up out of the paper, behind Krabbel
        int held = Math.max(17, Math.round(kol * .34f));
        long eerste = Math.floorDiv(schuif - 30, (long) PAS), laatste = Math.floorDiv(schuif + kol + 30, (long) PAS);
        float sprong = 0;
        boolean landt = false;
        for (long i = eerste; i <= laatste; i++) {
            String ding = WEG[(int) Math.floorMod(i, (long) WEG.length)];
            boolean voor = ding.startsWith("!");
            int x = (int) (i * PAS - schuif);
            if (voor) {
                float d = (x - held) / 17f;
                if (Math.abs(d) < 1)
                    sprong = (1 - d * d) * 19;
                else if (d <= -1 && d > -1.2f)
                    landt = true;
            }
            Bitmap b = knipsel(voor ? ding.substring(1) : ding, 24);
            int bw = b.getWidth(), bh = b.getHeight();
            float in = klap((kol - 9 - x) / 11f), uit = klap((x - 7) / 9f), op = Math.min(in, uit);
            int hoog = Math.round(bh * op);
            if (hoog <= 0)
                continue;
            float dx = l + (x - bw / 2) * u;
            c.drawRect(dx + 2 * u, voet - u, dx + (bw + 1) * u, voet, fill(0x40101533));
            Papier.punten(c, b, dx, voet - hoog * u, dx + bw * u, voet, null);
        }
        // the ruler
        c.drawRect(l + u, voet + u, r + u, voet + (lineaal + 1) * u, fill(Papier.schaduw));
        c.drawRect(l, voet, r, voet + lineaal * u, fill(Papier.rand));
        c.drawRect(l + u, voet + u, r - u, voet + (lineaal - 1) * u, fill(Papier.kaart));
        Paint streep = fill(Papier.rand);
        for (int x = (int) (4 - schuif % 4); x < kol - 1; x += 4)
            if (x > 0) {
                boolean lang = Math.floorMod(x + schuif, 20L) == 0;
                c.drawRect(l + x * u, voet + u, l + (x + 1) * u, voet + (lang ? 4 : 2) * u, streep);
            }
        // Krabbel himself
        int top = Math.round(sprong);
        float kx = l + held * u;
        String houding = !Motion.enabled() ? "runa" : top > 1 ? "jump" : landt ? "land" : stap % 2 == 0 ? "runa" : "runb";
        c.drawRect(kx - 4 * u, voet - u, kx + 5 * u, voet, fill(top > 9 ? 0x30101533 : 0x60101533));
        if (top <= 1) {
            Paint stof = fill(Papier.zacht);
            int k = (int) (stap % 3);
            c.drawRect(kx - (9 + k * 2) * u, voet - (2 + k) * u, kx - (7 + k) * u, voet - (1 + k) * u + (k == 2 ? 0 : u), stof);
            c.drawRect(kx - (13 + k) * u, voet - (3 - k) * u, kx - (12 + k) * u, voet - (2 - k) * u, stof);
        }
        Papier.krabbel(c, houding, kx, voet - top * u, 16 * u, false);
        c.restore();
    }

    /**
     * One thing after another folds up out of the page, stands for a moment and folds away again. For the
     * second screen, so it does not repeat what the first one shows.
     */
    static void drawPopup(Canvas c, RectF vak, long nu) {
        final int beurt = 1530;
        float u = cel(c, vak.width(), vak.height(), 44, 36);
        long t = nu / STAP * STAP, n = t / beurt;
        float voet = Papier.stipY(vak.bottom - 3 * u), cx = Papier.stipX(vak.centerX());
        int deel = (int) (t % beurt);
        float op = !Motion.enabled() ? 1 : deel < 360 ? klap(deel / 360f) : deel > beurt - 270 ? klap((beurt - deel) / 270f) : 1;
        String[] rij = {"sys:GBA", "sys:PS2", "sys:N64", "sys:PSP", "sys:SNES", "sys:DS", "sys:PS1", "sys:GB", "sys:DC", "sys:NES"};
        Bitmap b = knipsel(rij[(int) Math.floorMod(n, (long) rij.length)], 32);
        int bw = b.getWidth(), hoog = Math.round(b.getHeight() * op);
        // the sheet it comes out of: a fold line with a flap
        c.drawRect(cx - 20 * u, voet + u, cx + 22 * u, voet + 3 * u, fill(Papier.schaduw));
        c.drawRect(cx - 21 * u, voet - u, cx + 21 * u, voet + 2 * u, fill(Papier.rand));
        c.drawRect(cx - 20 * u, voet, cx + 20 * u, voet + u, fill(Papier.kaart));
        if (hoog > 0) {
            float l = cx - bw / 2 * u;
            c.save();
            c.translate(0, -u);
            c.drawRect(l + 3 * u, voet - u, l + (bw + 2) * u, voet, fill(0x40101533));
            Papier.punten(c, b, l, voet - hoog * u, l + bw * u, voet, null);
            c.restore();
        }
        // little stars jump off when it stands up
        if (deel >= 270 && deel < 810 && Motion.enabled()) {
            int k = (deel - 270) / STAP;
            Paint p = fill(Papier.accent);
            int[][] weg = {{-15, 20}, {15, 24}, {-19, 11}, {19, 13}};
            for (int i = 0; i < weg.length; i++) {
                float sx = cx + weg[i][0] * u * (1 + k * .06f), sy = voet - (weg[i][1] + k) * u;
                int arm = k < 2 ? 1 : k < 4 ? 2 : 1;
                p.setColor(i % 2 == 0 ? Papier.accent : Papier.GOUD);
                c.drawRect(sx - arm * u, sy, sx + (arm + 1) * u, sy + u, p);
                c.drawRect(sx, sy - arm * u, sx + u, sy + (arm + 1) * u, p);
            }
        }
    }

    /** Words, one centred line that shrinks before it is cut off. */
    private static void regel(Canvas c, String tekst, float cx, float cy, float maat, float klein, float breed, int kleur, Typeface letter) {
        android.text.TextPaint t = new android.text.TextPaint(1);
        t.setTypeface(letter);
        t.setTextSize(maat);
        float w = t.measureText(tekst);
        text(c, tekst, cx, cy, w <= breed ? maat : Math.max(klein, maat * breed / w), breed, kleur, letter, true);
    }

    // -------------------------------------------------------------------------
    // Upper screen of a dual device
    // -------------------------------------------------------------------------
    static final class DuoTopLoaderView extends View {
        final String title, subtitle;
        DuoTopLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(title + " " + subtitle);
        }
        @Override
        protected void onDraw(Canvas c) {
            if (getWidth() <= 0 || getHeight() <= 0)
                return;
            float s = Math.min(getWidth() / 630f, getHeight() / 355f), w = getWidth() / s, h = getHeight() / s;
            c.scale(s, s);
            Papier.vel(c, 0, 0, w, h);
            drawLoop(c, new RectF(Papier.px(c) * 9, h * .34f, w + 2, h * .93f), klok());
            Papier.spiraal(c, 0, 0, h, Papier.px(c) * 8);
            float y = Papier.titel(c, title, Showcase.KANT, 26, w * .8f, h * .24f, 40, 22, 2, 1) + 9;
            if (Papier.etiketBreed(null, subtitle, 26) > w * .8f)
                Papier.briefje(c, subtitle, Showcase.KANT, y, w * .8f, 16, 2);
            else if (!subtitle.isEmpty())
                Papier.etiket(c, null, subtitle, Showcase.KANT, y + 13, 26, Papier.kaart, Papier.inkt, w * .8f);
            if (Motion.enabled())
                Motion.straks(this, STAP);
        }
    }

    // -------------------------------------------------------------------------
    // Lower screen of a dual device
    // -------------------------------------------------------------------------
    static final class DuoBottomLoaderView extends View {
        final String title, subtitle;
        DuoBottomLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription("DuoShop maakt alles klaar…");
        }
        @Override
        protected void onDraw(Canvas c) {
            if (getWidth() <= 0 || getHeight() <= 0)
                return;
            float s = Math.min(getWidth() / 640f, getHeight() / 480f), w = getWidth() / s, h = getHeight() / s;
            c.scale(s, s);
            Papier.vel(c, 0, 0, w, h);
            drawPopup(c, new RectF(w * .12f, h * .06f, w * .88f, h * .68f), klok());
            regel(c, "DuoShop maakt alles klaar…", w / 2, h * .775f, 26, 15, w * .86f, Papier.inkt, display);
            Papier.balk(c, new RectF(w / 2 - 150, h * .85f, w / 2 + 150, h * .85f + 14), Motion.enabled() ? -1 : .35f, Papier.accent);
            if (Motion.enabled())
                Motion.straks(this, STAP);
        }
    }

    // -------------------------------------------------------------------------
    // One screen: everything on one card
    // -------------------------------------------------------------------------
    static final class SoloLoaderView extends View {
        final String title, subtitle;
        SoloLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(title + " " + subtitle);
        }
        @Override
        protected void onDraw(Canvas c) {
            if (getWidth() <= 0 || getHeight() <= 0)
                return;
            float s = getResources().getDisplayMetrics().density, w = getWidth() / s, h = getHeight() / s;
            c.scale(s, s);
            float px = Papier.px(c), rug = px * 7;
            RectF blad = new RectF(0, 0, w - px * 3, h - px * 3);
            c.drawRect(px * 3, px * 3, w, h, fill(Papier.schaduw));
            c.drawRect(blad, fill(Papier.rand));
            c.save();
            c.clipRect(px, px, blad.right - px, blad.bottom - px);
            Papier.vel(c, px, px, blad.right, blad.bottom);
            float onder = subtitle.isEmpty() ? 74 : Math.min(118, h * .40f), links = rug + px * 8, mid = (links + blad.right - px * 3) / 2,
                  breed = blad.right - px * 5 - links;
            // plain paper under the ruler, so the words read easily
            c.drawRect(px + rug, h - onder - px * 2, blad.right, blad.bottom, fill(Papier.kaart));
            drawLoop(c, new RectF(px + rug, px * 4, blad.right - px, h - onder), klok());
            Papier.spiraal(c, px, px, blad.bottom - px, rug);
            float y = h - onder + 20;
            regel(c, title, mid, y, 23, 13, breed, Papier.inkt, display);
            if (!subtitle.isEmpty())
                lines(c, subtitle, mid, y + 13 + (onder - 66) / 2, breed, onder - 60, 15, 2, Papier.inkt, body);
            Papier.balk(c, new RectF(links, blad.bottom - px * 4 - 10, blad.right - px * 5, blad.bottom - px * 4),
                    Motion.enabled() ? -1 : .35f, Papier.accent);
            c.restore();
            if (Motion.enabled())
                Motion.straks(this, STAP);
        }
    }

    /**
     * The run in the middle of another page (empty shelf, upper screen). Stays within 0.6 x size on both
     * sides, .56 above and .46 below the centre, whatever the size. The caller asks for the next picture.
     */
    static void drawGameParade(Canvas c, float cx, float cy, float size) {
        drawLoop(c, new RectF(cx - size * .60f, cy - size * .56f, cx + size * .60f, cy + size * .46f), klok());
    }
}
