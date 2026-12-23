package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/**
 * Unified retro animated loading modal used whenever DuoDeck connects, verifies an account,
 * checks for updates, tests a source, or fetches remote metadata.
 * Kept strictly independent from `m.current` so dialog stacks and navigation state stay clean.
 */
final class LoadingOverlay {
    static final class Handle {
        final Main m;
        final Runnable showTask;
        AlertDialog dialog;
        View companionOverlay;
        boolean closed;

        Handle(Main owner, String title, String subtitle, long delayMs) {
            m = owner;
            showTask = () -> {
                if (closed || Main.live != m || !m.active || m.isFinishing() || m.isDestroyed())
                    return;
                showNow(title, subtitle);
            };
            if (delayMs <= 0)
                showTask.run();
            else
                m.ui.postDelayed(showTask, delayMs);
        }

        private LinearLayout buildCard(Context ctx, String title, String subtitle) {
            Sheets ui = m.sheets;
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(ui.dp(24), ui.dp(0), ui.dp(24), ui.dp(22));
            GradientDrawable bg = ui.shape(panel, 20, border);
            card.setBackground(bg);

            View stripe = new View(ctx) {
                @Override
                protected void onDraw(Canvas c) {
                    Path clip = new Path();
                    clip.addRoundRect(0, 0, getWidth(), getHeight() + ui.dp(12),
                            ui.dp(20), ui.dp(20), Path.Direction.CW);
                    c.save();
                    c.clipPath(clip);
                    famicomStripe(c, 0, 0, getWidth(), getHeight());
                    c.restore();
                }
            };
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, ui.dp(4));
            slp.leftMargin = -ui.dp(24);
            slp.rightMargin = -ui.dp(24);
            slp.bottomMargin = ui.dp(20);
            card.addView(stripe, slp);

            SpinnerView spinner = new SpinnerView(ctx);
            LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(ui.dp(74), ui.dp(74));
            spLp.bottomMargin = ui.dp(16);
            card.addView(spinner, spLp);

            TextView head = new TextView(ctx);
            head.setText(title);
            head.setTypeface(display);
            head.setTextColor(ink);
            head.setTextSize(19);
            head.setIncludeFontPadding(false);
            head.setGravity(Gravity.CENTER);
            card.addView(head, -1, -2);

            if (subtitle != null && !subtitle.isEmpty()) {
                TextView sub = new TextView(ctx);
                sub.setText(subtitle);
                sub.setTypeface(body);
                sub.setTextColor(soft);
                sub.setTextSize(13);
                sub.setIncludeFontPadding(false);
                sub.setGravity(Gravity.CENTER);
                sub.setLineSpacing(ui.dp(2), 1f);
                sub.setPadding(0, ui.dp(6), 0, 0);
                card.addView(sub, -1, -2);
            }
            Motion.noFocusHighlight(card);
            return card;
        }

        private void showNow(String title, String subtitle) {
            try {
                m.dismissBusy();
                Context ctx = m;
                Sheets ui = m.sheets;
                LinearLayout card = buildCard(ctx, title, subtitle);

                AlertDialog d = new AlertDialog.Builder(ctx,
                        night ? android.R.style.Theme_Material_Dialog_Alert
                              : android.R.style.Theme_Material_Light_Dialog_Alert)
                        .setView(card)
                        .setCancelable(false)
                        .create();
                d.setCanceledOnTouchOutside(false);
                d.setOnKeyListener((dlg, code, event) -> true);
                d.show();
                Window w = d.getWindow();
                if (w != null) {
                    Motion.noFocusHighlight(w.getDecorView());
                    w.setBackgroundDrawableResource(android.R.color.transparent);
                    w.setDimAmount(.56f);
                    Rect bounds = m.getWindowManager().getCurrentWindowMetrics().getBounds();
                    int maxW = Math.min(ui.dp(360), bounds.width() - ui.dp(44));
                    w.setLayout(maxW, WindowManager.LayoutParams.WRAP_CONTENT);
                }
                dialog = d;
                m.busyDialog = d;

                // Mirror a sleek animated loading veil on the Duo lower screen so neither screen looks frozen!
                if (m.dual() && m.second != null) {
                    View old = m.second.findViewWithTag("busyOverlay");
                    if (old != null)
                        m.second.removeView(old);
                    FrameLayout veil = new FrameLayout(m.second.getContext());
                    veil.setTag("busyOverlay");
                    veil.setClickable(true);
                    veil.setFocusable(false);
                    veil.setDefaultFocusHighlightEnabled(false);
                    veil.setBackgroundColor(night ? 0xe0090c14 : 0xe0f3f0e8);
                    LinearLayout subCard = buildCard(m.second.getContext(), title, subtitle);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                            Math.min(ui.dp(340), Math.max(ui.dp(240), m.second.getWidth() - ui.dp(40))),
                            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
                    veil.addView(subCard, lp);
                    m.second.addView(veil, new FrameLayout.LayoutParams(-1, -1));
                    companionOverlay = veil;
                }
            } catch (Exception ignored) {
            }
        }

        void dismiss() {
            if (closed)
                return;
            closed = true;
            m.ui.removeCallbacks(showTask);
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

    /** 60fps retro 4-color Super Famicom orbiting spinner with pulsing DuoDeck emblem. */
    static void drawSpinner(Canvas c, float cx, float cy, float radius) {
        long now = SystemClock.uptimeMillis();
        float deg = Motion.enabled() ? ((now % 1300L) / 1300f) * 360f : 0f;
        float pulse = Motion.enabled() ? 1f + 0.06f * (float) Math.sin((now % 1100L) / 1100f * Math.PI * 2.0) : 1f;

        // Soft ceramic/dark medallion plate behind spinner
        c.drawCircle(cx, cy, radius * 1.02f, fill(surface));
        Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(radius * .16f);
        track.setColor(night ? 0xff1e273c : 0xffe4dfd2);
        c.drawCircle(cx, cy, radius * .86f, track);

        // 4 orbiting Super Famicom color arcs
        int[] cols = {0xffe60012, 0xfff59e0b, 0xff0f9d6e, 0xff1d6fe2};
        RectF oval = new RectF(cx - radius * .86f, cy - radius * .86f, cx + radius * .86f, cy + radius * .86f);
        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setStrokeWidth(radius * .17f);
        for (int i = 0; i < 4; i++) {
            arc.setColor(cols[i]);
            c.drawArc(oval, deg + i * 90f, 52f, false, arc);
        }

        // Pulsing mini DuoDeck dual-screen handheld emblem at center
        c.save();
        c.scale(pulse, pulse, cx, cy);
        float bw = radius * .64f, bh = radius * .28f;
        pill(c, cx - bw / 2f, cy - bh - radius * .04f, bw, bh, bh * .36f, SEA);
        pill(c, cx - bw / 2f, cy + radius * .04f, bw, bh, bh * .36f, night ? 0xff3b4c68 : NAVY);
        pill(c, cx - bw * .32f, cy - bh + bh * .22f - radius * .04f, bw * .56f, bh * .36f, bh * .18f, WHITE);
        c.drawCircle(cx + bw * .24f, cy + radius * .04f + bh * .5f, bh * .20f, fill(0xffffb020));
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
