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
 * Creative retro animated loading theatre:
 * - On Duo (2 screens): wall-clock-synchronized cross-hinge combo where a floating retro cloud/cartridge
 *   beacon on the top screen beams 4-color Super Famicom pixel-ROM packets straight down through the hinge
 *   into a bouncing, sparkling DuoDeck shopping bag on the bottom screen!
 * - On Single Screen: an elevated retro eShop theatre card with a bouncing DuoDeck shopping bag catching
 *   arcing 4-color Super Famicom pixel sparks and a silky wall-clock progress sweep.
 * Kept strictly independent from `m.current` so dialog stacks and navigation state stay clean.
 */
final class LoadingOverlay {
    static final int[] FAMICOM = {0xffe60012, 0xfff59e0b, 0xff0f9d6e, 0xff1d6fe2};
    static final long STREAM_CYCLE_MS = 1800L;

    static final class Handle {
        final Main m;
        final Runnable showTask;
        AlertDialog dialog;
        View companionOverlay;
        boolean closed, isDuo;

        Handle(Main owner, String title, String subtitle, long delayMs) {
            m = owner;
            m.dismissBusy();
            m.busyHandle = this;
            showTask = () -> {
                if (closed || Main.live != m || !m.started || m.isFinishing() || m.isDestroyed())
                    return;
                showNow(title, subtitle);
            };
            if (delayMs <= 0)
                showTask.run();
            else
                m.ui.postDelayed(showTask, delayMs);
        }

        private void showNow(String title, String subtitle) {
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
                        w.setBackgroundDrawable(new ColorDrawable(night ? 0xff080c18 : 0xfff3efe4));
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

                // Synchronized lower-screen half of the 2-screen combo on Duo!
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

        void dismiss() {
            if (closed)
                return;
            closed = true;
            m.ui.removeCallbacks(showTask);
            if (m.busyHandle == this)
                m.busyHandle = null;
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
    // Shared Retro Canvas Art Primitives (Shopping Bag, Cartridge Beacon, Comet Bar)
    // -------------------------------------------------------------------------

    static void drawBackdrop(Canvas c, float w, float h, boolean topStripe) {
        c.drawRect(0, 0, w, h, gradient(0, 0, w * .3f, h,
                night ? 0xff080c18 : 0xfff5f1e7,
                night ? 0xff11192e : 0xffe8e1d1));
        // Subtle atmospheric corner glows
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setShader(new RadialGradient(w * .5f, h * .45f, Math.max(w, h) * .62f,
                new int[] {night ? 0x26e60012 : 0x18e60012, 0x00000000},
                new float[] {0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, glow);
        scanlines(c, 0, 0, w, h, Math.max(3f, h * .009f), night ? 0x18000000 : 0x08000000);
        if (topStripe)
            famicomStripe(c, 0, 0, w, Math.max(3f, h * .011f));
    }

    /** Draws DuoDeck's signature retro eShop Shopping Bag with squash/stretch catch physics! */
    static void drawShoppingBag(Canvas c, float cx, float cy, float size, float squashX, float squashY) {
        // Ground contact shadow
        float shW = size * .42f * squashX;
        float shH = size * .09f;
        c.drawOval(new RectF(cx - shW, cy + size * .44f - shH, cx + shW, cy + size * .44f + shH),
                fill(night ? 0x66000000 : 0x281c2434));

        c.save();
        c.scale(squashX, squashY, cx, cy + size * .38f);

        // Curved bag handle arch
        Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
        handle.setStyle(Paint.Style.STROKE);
        handle.setStrokeWidth(size * .075f);
        handle.setStrokeCap(Paint.Cap.ROUND);
        handle.setColor(night ? 0xfff8fafc : 0xff28354d);
        RectF arch = new RectF(cx - size * .20f, cy - size * .46f, cx + size * .20f, cy - size * .06f);
        c.drawArc(arch, 180f, 180f, false, handle);

        // Inner dark opening lip at top of bag
        RectF lip = new RectF(cx - size * .36f, cy - size * .26f, cx + size * .36f, cy - size * .14f);
        c.drawRoundRect(lip, size * .06f, size * .06f, fill(0xff7d000c));

        // Main glossy crimson bag body
        RectF body = new RectF(cx - size * .38f, cy - size * .22f, cx + size * .38f, cy + size * .38f);
        c.drawRoundRect(body, size * .14f, size * .14f,
                gradient(body.left, body.top, body.right, body.bottom, 0xffff2638, 0xffb80010));
        stroke(c, body, size * .14f, Math.max(1.5f, size * .022f), 0x44ffffff);

        // Glossy top specular sheen
        RectF sheen = new RectF(body.left + size * .05f, body.top + size * .04f,
                body.right - size * .05f, body.top + size * .18f);
        c.drawRoundRect(sheen, size * .09f, size * .09f,
                gradient(0, sheen.top, 0, sheen.bottom, 0x3affffff, 0x00ffffff));

        // Handle anchor eyelets
        c.drawCircle(cx - size * .19f, cy - size * .11f, size * .036f, fill(0x66000000));
        c.drawCircle(cx + size * .19f, cy - size * .11f, size * .036f, fill(0x66000000));
        c.drawCircle(cx - size * .19f, cy - size * .11f, size * .022f, fill(0xffffd166));
        c.drawCircle(cx + size * .19f, cy - size * .11f, size * .022f, fill(0xffffd166));

        // Retro eShop emblem on bag front: mini dual-screen icon + 4 Famicom micro-dots
        float ew = size * .30f, eh = size * .12f;
        pill(c, cx - ew / 2f, cy + size * .00f, ew, eh, eh * .35f, WHITE);
        pill(c, cx - ew / 2f, cy + eh + size * .035f, ew, eh, eh * .35f, 0xddffe4e6);
        float dotY = cy + size * .305f;
        for (int i = 0; i < 4; i++) {
            float dx = cx + (i - 1.5f) * size * .085f;
            c.drawCircle(dx, dotY, size * .026f, fill(FAMICOM[i]));
        }
        c.restore();
    }

    /** Draws a glowing floating retro ROM cartridge / cloud transmitter beacon. */
    static void drawCloudBeacon(Canvas c, float cx, float cy, float size, long now) {
        float t = Motion.enabled() ? (now % 1600L) / 1600f : 0.25f;
        // Expanding 4-color sonar transmission rings
        Paint ringP = new Paint(Paint.ANTI_ALIAS_FLAG);
        ringP.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 3; i++) {
            float p = (t + i / 3f) % 1f;
            float r = size * (.36f + p * .58f);
            int alpha = Math.round((1f - p) * (night ? 120f : 95f));
            ringP.setStrokeWidth(Math.max(1.5f, size * .032f * (1f - p * .5f)));
            ringP.setColor((alpha << 24) | (FAMICOM[i % 4] & 0x00ffffff));
            c.drawCircle(cx, cy, r, ringP);
        }

        float bob = Motion.enabled() ? (float) Math.sin((now % 2000L) / 2000f * Math.PI * 2.0) * size * .06f : 0f;
        float by = cy + bob;

        // Soft medallion plate
        c.drawCircle(cx, by, size * .40f, fill(night ? 0xff162036 : WHITE));
        stroke(c, new RectF(cx - size * .40f, by - size * .40f, cx + size * .40f, by + size * .40f),
                size * .40f, Math.max(1.8f, size * .028f), night ? 0xff33476b : border);

        // Retro game cartridge silhouette inside the transmitter medallion
        float cw = size * .44f, ch = size * .48f;
        RectF cart = new RectF(cx - cw / 2f, by - ch / 2f, cx + cw / 2f, by + ch / 2f);
        c.drawRoundRect(cart, size * .07f, size * .07f,
                gradient(cart.left, cart.top, cart.right, cart.bottom, 0xff2563eb, 0xff173b8f));
        // Grip ribs at top of cartridge
        for (int i = 0; i < 3; i++) {
            float ry = cart.top + ch * (.12f + i * .075f);
            c.drawRect(cart.left + cw * .14f, ry, cart.right - cw * .14f, ry + ch * .032f, fill(0x55ffffff));
        }
        // Colorful cartridge label sticker
        RectF lbl = new RectF(cart.left + cw * .12f, cart.top + ch * .40f,
                cart.right - cw * .12f, cart.bottom - ch * .14f);
        c.drawRoundRect(lbl, size * .04f, size * .04f, fill(WHITE));
        famicomStripe(c, lbl.left, lbl.bottom - ch * .10f, lbl.width(), ch * .10f);
        c.drawCircle(lbl.centerX(), lbl.top + lbl.height() * .38f, size * .045f, fill(SEA));
    }

    /** Draws a glowing retro pixel-ROM data packet moving along a path. */
    static void drawPacket(Canvas c, float x, float y, float r, int color) {
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setShader(new RadialGradient(x, y, r * 2.4f,
                new int[] {(0x88 << 24) | (color & 0x00ffffff), 0x00000000},
                new float[] {0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r * 2.4f, halo);
        RectF box = new RectF(x - r, y - r * .85f, x + r, y + r * .85f);
        c.drawRoundRect(box, r * .42f, r * .42f, fill(color));
        c.drawRoundRect(new RectF(x - r * .55f, y - r * .42f, x + r * .55f, y + r * .10f),
                r * .2f, r * .2f, fill(0xaaFFFFFF));
    }

    /** Draws a silky continuous 4-color Super Famicom sweeping bar driven by wall clock. */
    static void drawFamicomCometBar(Canvas c, float left, float top, float w, float h, long now) {
        float r = h * .5f;
        pill(c, left, top, w, h, r, night ? 0xff1b253b : 0xffdfd8c8);
        float t = Motion.enabled() ? ((now % 1450L) / 1450f) : 0.35f;
        float eased = (float) (0.5 - 0.5 * Math.cos(t * Math.PI));
        float segW = Math.max(h * 3f, w * .42f);
        float sx = left - segW + eased * (w + segW);
        c.save();
        Path clip = new Path();
        clip.addRoundRect(left, top, left + w, top + h, r, r, Path.Direction.CW);
        c.clipPath(clip);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(sx, top, sx + segW, top,
                new int[] {0x00e60012, 0xffe60012, 0xfff59e0b, 0xff0f9d6e, 0xff1d6fe2, 0x001d6fe2},
                new float[] {0f, 0.16f, 0.42f, 0.66f, 0.88f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(sx, top, sx + segW, top + h, r, r, p);
        c.restore();
    }

    // -------------------------------------------------------------------------
    // DUO TOP SCREEN: Retro Cloud Cartridge Transmitter beaming DOWN across hinge
    // -------------------------------------------------------------------------
    static final class DuoTopLoaderView extends View {
        final String title, subtitle;
        DuoTopLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
        }
        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0)
                return;
            long now = SystemClock.uptimeMillis();
            drawBackdrop(c, w, h, true);

            float cx = w * .5f;
            float unit = Math.min(w, h);
            float beaconY = h * .28f;
            float beaconS = Math.min(w * .20f, h * .34f);

            // Vertical luminous conduit beam from below subtitle straight to the bottom hinge edge (y = h)!
            float railStart = h * .66f;
            float railW = Math.max(4f, unit * .016f);
            Paint beam = new Paint(Paint.ANTI_ALIAS_FLAG);
            beam.setShader(new LinearGradient(cx, railStart, cx, h,
                    new int[] {0x001d6fe2, night ? 0x553b82f6 : 0x441d6fe2, night ? 0xaaFFD166 : 0x88e60012},
                    new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawRoundRect(cx - railW * 2.2f, railStart, cx + railW * 2.2f, h + railW, railW * 2f, railW * 2f, beam);
            c.drawRect(cx - railW * .5f, railStart, cx + railW * .5f, h, fill(night ? 0x66ffffff : 0x55e60012));

            // 3 staggered glowing 4-color pixel-ROM packets streaming DOWN into the hinge (phase 0.0 -> 0.50)
            float baseT = Motion.enabled() ? (now % STREAM_CYCLE_MS) / (float) STREAM_CYCLE_MS : 0.2f;
            float pktR = Math.max(5f, unit * .022f);
            for (int i = 0; i < 3; i++) {
                float phase = (baseT + i / 3f) % 1f;
                if (phase <= 0.52f) {
                    float local = phase / 0.50f;
                    float py = railStart + local * (h - railStart + pktR * 2f);
                    drawPacket(c, cx, py, pktR, FAMICOM[(i + (int) (now / STREAM_CYCLE_MS)) & 3]);
                }
            }

            // Downward hinge guide chevrons beside beam
            Paint chev = new Paint(Paint.ANTI_ALIAS_FLAG);
            chev.setStyle(Paint.Style.STROKE);
            chev.setStrokeWidth(Math.max(2f, unit * .007f));
            chev.setStrokeCap(Paint.Cap.ROUND);
            chev.setStrokeJoin(Paint.Join.ROUND);
            float chevS = Math.max(6f, unit * .020f);
            for (int k = 0; k < 3; k++) {
                float cy = railStart + (h - railStart) * (.25f + k * .27f);
                float pulse = Motion.enabled()
                        ? 0.3f + 0.7f * (float) Math.max(0.0, Math.sin((baseT * 6f - k * 1.1f) * Math.PI))
                        : 0.6f;
                int a = Math.round(pulse * 180f);
                chev.setColor((a << 24) | ((night ? 0xff93c5fd : SEA) & 0x00ffffff));
                for (int side : new int[] {-1, 1}) {
                    float x = cx + side * unit * .075f;
                    Path p = new Path();
                    p.moveTo(x - chevS, cy - chevS * .4f);
                    p.lineTo(x, cy + chevS * .45f);
                    p.lineTo(x + chevS, cy - chevS * .4f);
                    c.drawPath(p, chev);
                }
            }

            // Floating retro cartridge cloud beacon + sparkles
            drawCloudBeacon(c, cx, beaconY, beaconS, now);
            spark(c, cx - beaconS * .68f, beaconY - beaconS * .24f, Math.max(6f, unit * .024f), GOLD);
            spark(c, cx + beaconS * .68f, beaconY + beaconS * .18f, Math.max(5f, unit * .018f), 0xff0f9d6e);

            // Title & subtitle centered cleanly above the beam
            text(c, title, cx, h * .53f, Math.max(18f, unit * .068f), w * .84f, ink, display, true);
            if (!subtitle.isEmpty())
                text(c, subtitle, cx, h * .605f, Math.max(12f, unit * .038f), w * .80f, soft, bold, true);

            if (Motion.enabled())
                postInvalidateOnAnimation();
        }
    }

    // -------------------------------------------------------------------------
    // DUO BOTTOM SCREEN: Receiving 4-color packets FROM hinge into bouncing Bag!
    // -------------------------------------------------------------------------
    static final class DuoBottomLoaderView extends View {
        final String title, subtitle;
        DuoBottomLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
        }
        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0)
                return;
            long now = SystemClock.uptimeMillis();
            drawBackdrop(c, w, h, false);

            float cx = w * .5f;
            float unit = Math.min(w, h);
            float bagS = Math.min(w * .34f, h * .40f);
            float bagY = h * .54f;
            float catchY = bagY - bagS * .20f;

            // Vertical receiving conduit beam coming straight from top hinge edge (y = 0) into the shopping bag!
            float railW = Math.max(4f, unit * .018f);
            Paint beam = new Paint(Paint.ANTI_ALIAS_FLAG);
            beam.setShader(new LinearGradient(cx, 0, cx, catchY,
                    new int[] {night ? 0xaaFFD166 : 0x88e60012, night ? 0x553b82f6 : 0x441d6fe2, 0x001d6fe2},
                    new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawRoundRect(cx - railW * 2.2f, -railW, cx + railW * 2.2f, catchY, railW * 2f, railW * 2f, beam);
            c.drawRect(cx - railW * .5f, 0, cx + railW * .5f, catchY, fill(night ? 0x66ffffff : 0x55e60012));

            // Receive the EXACT same 3 packets crossing from top screen (phase 0.50 -> 0.88) + catch bounce!
            float baseT = Motion.enabled() ? (now % STREAM_CYCLE_MS) / (float) STREAM_CYCLE_MS : 0.65f;
            float pktR = Math.max(5f, unit * .025f);
            float impact = 0f;
            int impactColor = GOLD;
            for (int i = 0; i < 3; i++) {
                float phase = (baseT + i / 3f) % 1f;
                int col = FAMICOM[(i + (int) (now / STREAM_CYCLE_MS)) & 3];
                if (phase >= 0.48f && phase <= 0.88f) {
                    float local = (phase - 0.50f) / 0.38f;
                    float py = local * catchY;
                    drawPacket(c, cx, py, pktR, col);
                }
                if (phase > 0.84f || phase < 0.08f) {
                    float age = phase >= 0.84f ? (phase - 0.84f) / 0.24f : (phase + 0.16f) / 0.24f;
                    float boost = (float) Math.sin(Math.min(1f, age) * Math.PI);
                    if (boost > impact) {
                        impact = boost;
                        impactColor = col;
                    }
                    // Pop 4 joyful pixel stars outward when the shopping bag catches a packet!
                    float spread = age * bagS * .68f;
                    float starSize = Math.max(3f, unit * .022f * (1f - age * .6f));
                    int sa = Math.round((1f - age) * 235f);
                    int sc = (sa << 24) | (col & 0x00ffffff);
                    spark(c, cx - spread * .9f, catchY - spread * .55f, starSize, sc);
                    spark(c, cx + spread * .9f, catchY - spread * .55f, starSize, sc);
                    spark(c, cx - spread * .55f, catchY - spread * .95f, starSize * .85f, (sa << 24) | (GOLD & 0x00ffffff));
                    spark(c, cx + spread * .55f, catchY - spread * .95f, starSize * .85f, (sa << 24) | (GOLD & 0x00ffffff));
                }
            }

            // Tactile catch glow ring + squash-and-stretch DuoDeck Shopping Bag!
            if (impact > 0.02f) {
                Paint burst = new Paint(Paint.ANTI_ALIAS_FLAG);
                burst.setStyle(Paint.Style.STROKE);
                burst.setStrokeWidth(Math.max(2f, unit * .010f));
                burst.setColor((Math.round(impact * 120f) << 24) | (impactColor & 0x00ffffff));
                c.drawCircle(cx, bagY, bagS * (.52f + (1f - impact) * .22f), burst);
            }
            float idleBob = Motion.enabled() ? (float) Math.sin((now % 1200L) / 1200f * Math.PI * 2.0) * .018f : 0f;
            float sx = 1f + impact * 0.09f - idleBob;
            float sy = 1f - impact * 0.08f + idleBob;
            drawShoppingBag(c, cx, bagY, bagS, sx, sy);

            // Silky 4-color Super Famicom sweeping progress bar + friendly caption below
            float barW = Math.min(w * .74f, unit * .88f);
            float barH = Math.max(7f, unit * .024f);
            drawFamicomCometBar(c, cx - barW / 2f, h * .81f, barW, barH, now);
            text(c, "DuoShop maakt alles klaar…", cx, h * .90f, Math.max(12f, unit * .040f), w * .84f, soft, bold, true);

            if (Motion.enabled())
                postInvalidateOnAnimation();
        }
    }

    // -------------------------------------------------------------------------
    // SINGLE-SCREEN CREATIVE THEATRE: Bouncing Shopping Bag + Arcing Pixel Sparks
    // -------------------------------------------------------------------------
    static final class SoloLoaderView extends View {
        final String title, subtitle;
        SoloLoaderView(Context ctx, String t, String s) {
            super(ctx);
            title = t == null ? "Even laden…" : t;
            subtitle = s == null ? "" : s;
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
        }
        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0)
                return;
            long now = SystemClock.uptimeMillis();
            float r = Math.min(w, h) * .075f;
            RectF card = new RectF(2f, 2f, w - 2f, h - 2f);

            c.save();
            Path clip = new Path();
            clip.addRoundRect(card, r, r, Path.Direction.CW);
            c.clipPath(clip);
            drawBackdrop(c, w, h, true);

            float cx = w * .5f;
            float unit = Math.min(w, h);
            float bagS = unit * .36f;
            float bagY = h * .40f;
            float catchY = bagY - bagS * .20f;

            // Orbiting 4-color Super Famicom sparks arcing gracefully into the bouncing shopping bag!
            float t = Motion.enabled() ? (now % 2000L) / 2000f : 0.25f;
            float impact = 0f;
            for (int i = 0; i < 4; i++) {
                float p = (t + i * 0.25f) % 1f;
                int col = FAMICOM[i];
                if (p < 0.78f) {
                    float u = p / 0.78f;
                    float side = (i % 2 == 0) ? -1f : 1f;
                    float sx = cx + side * bagS * 1.05f * (1f - u);
                    float archH = bagS * (.88f + (i / 2) * .18f);
                    float sy = catchY - (float) Math.sin(u * Math.PI) * archH - (1f - u) * bagS * .12f;
                    float pr = Math.max(4f, unit * .022f * (0.72f + 0.38f * (float) Math.sin(u * Math.PI)));
                    drawPacket(c, sx, sy, pr, col);
                } else {
                    float age = (p - 0.78f) / 0.22f;
                    float b = (float) Math.sin(age * Math.PI);
                    if (b > impact)
                        impact = b;
                    float sp = age * bagS * .55f;
                    int sa = Math.round((1f - age) * 220f);
                    spark(c, cx - sp, catchY - sp * .65f, Math.max(3f, unit * .022f), (sa << 24) | (col & 0x00ffffff));
                    spark(c, cx + sp, catchY - sp * .65f, Math.max(3f, unit * .022f), (sa << 24) | (GOLD & 0x00ffffff));
                }
            }

            float sx = 1f + impact * 0.085f;
            float sy = 1f - impact * 0.075f;
            drawShoppingBag(c, cx, bagY, bagS, sx, sy);

            // Title, subtitle & silky sweeping 4-color progress track
            text(c, title, cx, h * .675f, Math.max(17f, unit * .068f), w * .84f, ink, display, true);
            if (!subtitle.isEmpty())
                lines(c, subtitle, cx, h * .775f, w * .82f, h * .14f,
                        Math.max(12f, unit * .042f), 2, soft, body);
            float barW = w * .76f;
            float barH = Math.max(6f, unit * .024f);
            drawFamicomCometBar(c, cx - barW / 2f, h * .895f, barW, barH, now);
            c.restore();

            stroke(c, card, r, Math.max(1.5f, unit * .006f), border);

            if (Motion.enabled())
                postInvalidateOnAnimation();
        }
    }

    /** Draws a colorful tumbling retro game cartridge with grip ribs, label & gold contact pins. */
    static void drawMiniCartridge(Canvas c, float cx, float cy, float size, int colA, int colB, float tiltDeg) {
        c.save();
        c.translate(cx, cy);
        c.rotate(tiltDeg);
        float cw = size * .86f, ch = size;
        RectF body = new RectF(-cw / 2f, -ch / 2f, cw / 2f, ch / 2f);
        c.drawRoundRect(body, size * .14f, size * .14f, gradient(body.left, body.top, body.right, body.bottom, colA, colB));
        stroke(c, body, size * .14f, Math.max(1f, size * .045f), 0x44ffffff);
        // Top grip ribs
        for (int i = 0; i < 2; i++) {
            float ry = body.top + ch * (.13f + i * .10f);
            c.drawRect(body.left + cw * .16f, ry, body.right - cw * .16f, ry + ch * .045f, fill(0x55ffffff));
        }
        // Bright cartridge sticker label + Famicom accent
        RectF lbl = new RectF(body.left + cw * .14f, body.top + ch * .37f,
                body.right - cw * .14f, body.bottom - ch * .16f);
        c.drawRoundRect(lbl, size * .07f, size * .07f, fill(WHITE));
        famicomStripe(c, lbl.left, lbl.bottom - ch * .11f, lbl.width(), ch * .11f);
        // Bottom gold connector pins
        for (int p = -1; p <= 1; p++) {
            float px = p * cw * .18f;
            c.drawRect(px - cw * .05f, body.bottom - ch * .10f, px + cw * .05f, body.bottom - ch * .02f, fill(0xffffd166));
        }
        c.restore();
    }

    /**
     * Playful retro arcade game-loading animation: 3 colorful game cartridges joyfully leap in
     * rainbow arcs and plop into the bouncing, sparkling DuoShop shopping bag!
     */
    static void drawGameParade(Canvas c, float cx, float cy, float size) {
        long now = SystemClock.uptimeMillis();
        float t = Motion.enabled() ? (now % 2100L) / 2100f : 0.28f;
        float bagS = size * .54f;
        float bagY = cy + size * .10f;
        float catchY = bagY - bagS * .20f;

        // Soft glowing retro spotlight ring behind the parade
        Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        halo.setShader(new RadialGradient(cx, cy, size * .68f,
                new int[] {night ? 0x26e60012 : 0x16e60012, 0x00000000},
                new float[] {0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, size * .68f, halo);

        int[][] palettes = {
            {0xffff3b4e, 0xffb80010}, // Nintendo crimson cart
            {0xff7c3aed, 0xff4c1d95}, // SNES violet cart
            {0xff10b981, 0xff047857}  // Game Boy emerald cart
        };
        float impact = 0f;
        int impactCol = GOLD;

        for (int i = 0; i < 3; i++) {
            float p = (t + i / 3f) % 1f;
            int col = FAMICOM[i % 4];
            if (p < 0.74f) {
                float u = p / 0.74f;
                float side = (i % 2 == 0) ? -1f : 1f;
                float arcW = size * (.58f - (i == 1 ? .06f : 0f));
                float arcH = size * (.52f + (i == 2 ? .06f : 0f));
                float x = cx + side * arcW * (1f - u);
                float y = catchY - (float) Math.sin(u * Math.PI) * arcH - (1f - u) * size * .06f;
                float tilt = side * (22f - u * 44f);
                float cartS = size * (.22f + 0.04f * (float) Math.sin(u * Math.PI));
                // Subtle dotted rainbow trail behind flying cartridge
                if (u > 0.12f) {
                    float tu = u - 0.10f;
                    float tx = cx + side * arcW * (1f - tu);
                    float ty = catchY - (float) Math.sin(tu * Math.PI) * arcH - (1f - tu) * size * .06f;
                    c.drawCircle(tx, ty, size * .026f, fill((0x66 << 24) | (col & 0x00ffffff)));
                }
                drawMiniCartridge(c, x, y, cartS, palettes[i][0], palettes[i][1], tilt);
            } else {
                float age = (p - 0.74f) / 0.26f;
                float b = (float) Math.sin(age * Math.PI);
                if (b > impact) {
                    impact = b;
                    impactCol = col;
                }
                // Joyful pixel stars & sparks popping out of the bag mouth on catch!
                float sp = age * bagS * .65f;
                int sa = Math.round((1f - age) * 235f);
                spark(c, cx - sp, catchY - sp * .62f, Math.max(3f, size * .045f), (sa << 24) | (col & 0x00ffffff));
                spark(c, cx + sp, catchY - sp * .62f, Math.max(3f, size * .045f), (sa << 24) | (GOLD & 0x00ffffff));
                spark(c, cx + (i % 2 == 0 ? 1 : -1) * sp * .4f, catchY - sp * 1.05f,
                        Math.max(2.5f, size * .036f), (sa << 24) | (0xff38bdf8 & 0x00ffffff));
            }
        }

        if (impact > 0.02f) {
            Paint burst = new Paint(Paint.ANTI_ALIAS_FLAG);
            burst.setStyle(Paint.Style.STROKE);
            burst.setStrokeWidth(Math.max(1.8f, size * .018f));
            burst.setColor((Math.round(impact * 125f) << 24) | (impactCol & 0x00ffffff));
            c.drawCircle(cx, bagY, bagS * (.52f + (1f - impact) * .20f), burst);
        }

        // Bouncing DuoShop shopping bag catching cartridges!
        float sway = Motion.enabled() ? (float) Math.sin((now % 1400L) / 1400f * Math.PI * 2.0) * size * .025f : 0f;
        float sx = 1f + impact * 0.11f;
        float sy = 1f - impact * 0.09f;
        drawShoppingBag(c, cx + sway, bagY, bagS, sx, sy);

        // Silky 4-color Super Famicom comet track right below the bag
        float barW = size * 1.10f;
        float barH = Math.max(5f, size * .048f);
        drawFamicomCometBar(c, cx - barW / 2f, bagY + bagS * .54f, barW, barH, now);
    }

    /** 60fps retro 4-color Super Famicom orbiting spinner with pulsing DuoShop emblem (for inline empty/lightbox states). */
    static void drawSpinner(Canvas c, float cx, float cy, float radius) {
        long now = SystemClock.uptimeMillis();
        float deg = Motion.enabled() ? ((now % 1300L) / 1300f) * 360f : 0f;
        float pulse = Motion.enabled() ? 1f + 0.06f * (float) Math.sin((now % 1100L) / 1100f * Math.PI * 2.0) : 1f;

        c.drawCircle(cx, cy, radius * 1.02f, fill(surface));
        Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(radius * .16f);
        track.setColor(night ? 0xff1e273c : 0xffe4dfd2);
        c.drawCircle(cx, cy, radius * .86f, track);

        RectF oval = new RectF(cx - radius * .86f, cy - radius * .86f, cx + radius * .86f, cy + radius * .86f);
        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setStrokeWidth(radius * .17f);
        for (int i = 0; i < 4; i++) {
            arc.setColor(FAMICOM[i]);
            c.drawArc(oval, deg + i * 90f, 52f, false, arc);
        }

        c.save();
        c.scale(pulse, pulse, cx, cy);
        drawShoppingBag(c, cx, cy + radius * .02f, radius * .82f, 1f, 1f);
        c.restore();
    }

    static final class SpinnerView extends View {
        SpinnerView(Context ctx) {
            super(ctx);
        }
        @Override
        protected void onDraw(Canvas c) {
            float r = Math.min(getWidth(), getHeight()) * .46f;
            drawSpinner(c, getWidth() / 2f, getHeight() / 2f, r);
            if (Motion.enabled())
                postInvalidateOnAnimation();
        }
    }
}
