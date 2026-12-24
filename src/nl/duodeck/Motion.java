package nl.duodeck;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.AbsListView;

/** Material Design 3 motion tokens, tactile press springs and silky scroll edge fades. */
final class Motion {
    // M3 Emphasized Decelerate (spatial transitions) & Standard Decelerate (quick micro-feedback)
    static final Interpolator EMPHASIZED = new PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f);
    static final Interpolator STANDARD = new PathInterpolator(0f, 0f, 0f, 1f);
    static final Interpolator SPRING = new OvershootInterpolator(1.35f);

    static boolean enabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    /** Strips Android's milky-gray defaultFocusHighlight overlay recursively across a view hierarchy. */
    static void noFocusHighlight(View v) {
        if (v == null)
            return;
        v.setDefaultFocusHighlightEnabled(false);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++)
                noFocusHighlight(g.getChildAt(i));
        }
    }

    /** Configures silky low-friction modern touch flinging on any ListView or GridView. */
    static void tuneScroll(AbsListView list) {
        if (list == null)
            return;
        list.setSmoothScrollbarEnabled(true);
        list.setFriction(ViewConfiguration.getScrollFriction() * 0.60f);
        list.setVelocityScale(1.18f);
        list.setScrollingCacheEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
    }

    /**
     * Critically-damped 60/120Hz VSync physics scroller for ListView & GridView.
     * Replaces harsh 1-frame scrollListBy/setSelectionFromTop teleports with silky console gliding,
     * dynamic lookahead framing, and instant yield to user touch drags.
     */
    static final class ListGlide {
        final AbsListView list;
        final Runnable onStep;
        int targetPos = -1, lookaheadPx, topPx;
        boolean toTopMode, running, hopping;
        float carry;
        long lastMs;
        Runnable doneCallback;

        ListGlide(AbsListView view, Runnable stepHook) {
            list = view;
            onStep = stepHook;
            tuneScroll(view);
        }

        void cancel() {
            running = false;
            carry = 0f;
            doneCallback = null;
            list.removeCallbacks(ticker);
        }

        void reveal(int pos, int lookahead) {
            int count = list.getCount();
            if (count <= 0)
                return;
            int clamped = Math.max(0, Math.min(count - 1, pos));
            doneCallback = null;
            if (!enabled() || list.getHeight() <= 1 || list.getChildCount() == 0) {
                cancel();
                jumpReveal(clamped, lookahead);
                return;
            }
            targetPos = clamped;
            lookaheadPx = Math.max(0, lookahead);
            toTopMode = false;
            start();
        }

        void toTop(int pos, int topOffset, Runnable onDone) {
            int count = list.getCount();
            if (count <= 0) {
                if (onDone != null)
                    onDone.run();
                return;
            }
            int clamped = Math.max(0, Math.min(count - 1, pos));
            if (!enabled() || list.getHeight() <= 1 || list.getChildCount() == 0) {
                cancel();
                list.setSelection(clamped);
                if (onDone != null)
                    onDone.run();
                return;
            }
            targetPos = clamped;
            topPx = topOffset;
            toTopMode = true;
            doneCallback = onDone;
            start();
        }

        private void start() {
            if (!running) {
                running = true;
                carry = 0f;
                lastMs = SystemClock.uptimeMillis();
                list.postOnAnimation(ticker);
            }
        }

        private void jumpReveal(int clamped, int margin) {
            int first = list.getFirstVisiblePosition();
            int last = list.getLastVisiblePosition();
            if (list.getChildCount() == 0 || list.getHeight() <= 1) {
                list.setSelection(clamped);
                return;
            }
            if (clamped >= first && clamped <= last) {
                View child = list.getChildAt(clamped - first);
                if (child != null) {
                    if (child.getTop() < margin)
                        list.scrollListBy(child.getTop() - margin);
                    else if (child.getBottom() > list.getHeight() - margin)
                        list.scrollListBy(child.getBottom() - (list.getHeight() - margin));
                }
            } else {
                int rowH = Math.max(48, list.getChildAt(0).getHeight());
                int y = clamped > last ? Math.max(margin, list.getHeight() - rowH - margin) : margin;
                if (list instanceof android.widget.ListView)
                    ((android.widget.ListView) list).setSelectionFromTop(clamped, y);
                else
                    list.setSelection(clamped);
            }
            if (onStep != null)
                onStep.run();
        }

        private final Runnable ticker = new Runnable() {
            public void run() {
                if (!running || !list.isAttachedToWindow() || list.getHeight() <= 1 || list.getChildCount() == 0) {
                    cancel();
                    return;
                }
                int count = list.getCount();
                if (targetPos < 0 || targetPos >= count) {
                    cancel();
                    return;
                }
                long now = SystemClock.uptimeMillis();
                float dt = Math.max(0.004f, Math.min(0.050f, (now - lastMs) / 1000f));
                lastMs = now;

                int h = list.getHeight();
                int first = list.getFirstVisiblePosition();
                int last = list.getLastVisiblePosition();
                int rowH = Math.max(48, list.getChildAt(0).getHeight());
                int margin = toTopMode ? 0 : Math.min(lookaheadPx, Math.max(0, (h - rowH) / 2));

                int numCols = list instanceof android.widget.GridView
                        ? Math.max(1, ((android.widget.GridView) list).getNumColumns()) : 1;
                int hopMargin = 8 * numCols;
                // If target is far off-screen (> 8 rows away), close the gap cleanly and wait 1 frame for layout!
                if (targetPos > last + hopMargin) {
                    int hop = Math.max(first, targetPos - 3 * numCols);
                    hopping = true;
                    try {
                        if (list instanceof android.widget.ListView)
                            ((android.widget.ListView) list).setSelectionFromTop(hop, Math.max(0, h - rowH * 2));
                        else
                            list.setSelection(hop);
                    } finally {
                        hopping = false;
                    }
                    list.postOnAnimation(this);
                    return;
                } else if (targetPos < first - hopMargin) {
                    int hop = Math.min(count - 1, targetPos + 3 * numCols);
                    hopping = true;
                    try {
                        if (list instanceof android.widget.ListView)
                            ((android.widget.ListView) list).setSelectionFromTop(hop, rowH);
                        else
                            list.setSelection(hop);
                    } finally {
                        hopping = false;
                    }
                    list.postOnAnimation(this);
                    return;
                }

                float dy;
                if (targetPos >= first && targetPos <= last) {
                    View child = list.getChildAt(targetPos - first);
                    if (child == null) {
                        finish();
                        return;
                    }
                    if (toTopMode) {
                        dy = child.getTop() - topPx;
                    } else if (child.getHeight() >= h) {
                        // Variable-height row taller than viewport: align top edge cleanly without oscillation
                        dy = child.getTop();
                        if (Math.abs(dy) <= 2f) {
                            finish();
                            return;
                        }
                    } else {
                        int effMargin = Math.min(margin, Math.max(0, (h - child.getHeight()) / 2));
                        if (child.getTop() < effMargin) {
                            dy = child.getTop() - effMargin;
                        } else if (child.getBottom() > h - effMargin) {
                            dy = child.getBottom() - (h - effMargin);
                        } else {
                            finish();
                            return;
                        }
                    }
                } else if (targetPos > last) {
                    View tail = list.getChildAt(list.getChildCount() - 1);
                    int rowsBeyond = Math.max(1, (targetPos - last + numCols - 1) / numCols);
                    dy = (tail.getBottom() - (h - margin)) + rowsBeyond * rowH;
                    if (dy < 8f)
                        dy = rowH;
                } else {
                    View head = list.getChildAt(0);
                    int rowsBefore = Math.max(1, (first - targetPos + numCols - 1) / numCols);
                    dy = (head.getTop() - margin) - rowsBefore * rowH;
                    if (dy > -8f)
                        dy = -rowH;
                }

                if (Math.abs(dy) <= 1.5f) {
                    int finalPx = Math.round(dy);
                    if (finalPx != 0)
                        list.scrollListBy(finalPx);
                    finish();
                    return;
                }

                float k = 1f - (float) Math.exp(-dt * 18.5f);
                float raw = dy * k + carry;
                int step = Math.round(raw);
                carry = raw - step;
                if (step == 0)
                    step = dy > 0 ? 1 : -1;
                int maxStep = Math.max(rowH * 2, h / 2);
                step = Math.max(-maxStep, Math.min(maxStep, step));

                int beforeFirst = list.getFirstVisiblePosition();
                int beforeTop = list.getChildAt(0).getTop();
                list.scrollListBy(step);
                if (onStep != null)
                    onStep.run();
                if (list.getChildCount() == 0
                        || (list.getFirstVisiblePosition() == beforeFirst
                                && list.getChildAt(0).getTop() == beforeTop)) {
                    finish();
                    return;
                }
                list.postOnAnimation(this);
            }

            private void finish() {
                Runnable cb = doneCallback;
                running = false;
                carry = 0f;
                doneCallback = null;
                if (onStep != null)
                    onStep.run();
                if (cb != null)
                    cb.run();
            }
        };
    }

    /** Critically damped cubic ease-out for alpha/color effects (never overshoots past 1). */
    static float easeOutCubic(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        float inv = 1f - c;
        return 1f - inv * inv * inv;
    }

    /** Emphasized spatial ease-out for canvas page slides and toggle pills. */
    static float emphasized(float t) {
        return EMPHASIZED.getInterpolation(Math.max(0f, Math.min(1f, t)));
    }

    /** Non-consuming tactile press scale with M3 Expressive release spring. */
    static void pressable(View v, float pressedScale) {
        if (v == null)
            return;
        v.setOnTouchListener((view, ev) -> {
            if (!enabled())
                return false;
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.animate().cancel();
                view.animate().scaleX(pressedScale).scaleY(pressedScale)
                        .setDuration(85).setInterpolator(STANDARD).start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.animate().cancel();
                view.animate().scaleX(1f).scaleY(1f)
                        .setDuration(220).setInterpolator(SPRING).start();
            }
            return false;
        });
    }

    /** Crisp hardware haptic tick/click for controller typing and key feedback (safe no-op if unavailable). */
    static void haptic(View v, boolean strong) {
        if (v == null)
            return;
        try {
            android.os.Vibrator vib = v.getContext().getSystemService(android.os.Vibrator.class);
            if (vib != null && vib.hasVibrator()) {
                android.os.VibrationEffect fx = android.os.VibrationEffect.createPredefined(
                        strong ? android.os.VibrationEffect.EFFECT_CLICK
                               : android.os.VibrationEffect.EFFECT_TICK);
                vib.vibrate(fx);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            v.performHapticFeedback(strong ? HapticFeedbackConstants.KEYBOARD_TAP
                    : HapticFeedbackConstants.CLOCK_TICK,
                    HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        } catch (Throwable ignored) {
        }
    }

    /** Critically damped alpha crossfade when an image finishes loading into an ImageView. */
    static void fadeIn(View v) {
        if (v == null || !enabled())
            return;
        v.animate().cancel();
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(220).setInterpolator(STANDARD).start();
    }

    /** Subtle entrance glide for dual-screen companions and lightbox previews. */
    static void enterSubtle(View v, float riseDp) {
        if (v == null || !enabled())
            return;
        float rise = riseDp * v.getResources().getDisplayMetrics().density;
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(rise);
        v.animate().alpha(1f).translationY(0f).setDuration(230).setInterpolator(EMPHASIZED).start();
    }

    /** The page wears off in pixels where there is more to scroll to. */
    static void drawEdgeFade(Canvas c, float x, float y, float w, float h,
            int solidColor, boolean topToBottom, float strength) {
        if (strength > .3f && h > 0 && w > 0)
            Papier.rafel(c, x, topToBottom ? y : y + h, w, solidColor, topToBottom ? 0 : 1);
    }

    /** The hard edge under a heading or above a dock. */
    static void drawEdgeShadow(Canvas c, float x, float y, float w, float h,
            boolean topDown, float strength, boolean dark) {
        if (strength <= .2f || h <= 0 || w <= 0)
            return;
        float px = Papier.px(c), t = topDown ? y : y + h - px;
        c.drawRect(x, t, x + w, t + px, Scene.fill(Papier.schaduw));
    }

    /** The same worn edge at the side of a row that scrolls sideways. */
    static void drawHorizontalEdgeFade(Canvas c, float x, float y, float w, float h,
            int solidColor, boolean leftToRight, float strength) {
        if (strength > .3f && h > 0 && w > 0)
            Papier.rafel(c, leftToRight ? x : x + w, y, h, solidColor, leftToRight ? 2 : 3);
    }

    /** HorizontalScrollView that shows with a worn edge that there is more. */
    static class FadingHScroll extends android.widget.HorizontalScrollView {
        final int fixedColor;
        final float fadeDp;

        FadingHScroll(android.content.Context ctx, int fadeColor, float fadeWidthDp) {
            super(ctx);
            fixedColor = fadeColor;
            fadeDp = fadeWidthDp;
        }

        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            postInvalidateOnAnimation();
        }

        @Override
        protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || getChildCount() == 0)
                return;
            int contentW = getChildAt(0).getWidth();
            int maxScroll = Math.max(0, contentW - (w - getPaddingLeft() - getPaddingRight()));
            if (maxScroll <= 2)
                return;
            float d = getResources().getDisplayMetrics().density;
            float fw = Math.min(w * 0.20f, fadeDp * d);
            int sx = getScrollX();
            int bg = fixedColor != 0 ? fixedColor : Papier.papier;
            float leftStr = Math.min(1f, sx / (18f * d));
            float rightStr = Math.min(1f, (maxScroll - sx) / (18f * d));
            if (leftStr > 0.01f)
                drawHorizontalEdgeFade(c, sx, 0, fw, h, bg, true, leftStr);
            if (rightStr > 0.01f)
                drawHorizontalEdgeFade(c, sx + w - fw, 0, fw, h, bg, false, rightStr);
        }
    }

    // ---- One wake-up per view ----
    private static final java.util.WeakHashMap<android.view.View, Wekker> wekkers = new java.util.WeakHashMap<>();
    private static final class Wekker implements Runnable {
        final java.lang.ref.WeakReference<android.view.View> view;
        long om;
        Wekker(android.view.View v) {
            view = new java.lang.ref.WeakReference<>(v);
        }
        @Override
        public void run() {
            om = 0;
            android.view.View v = view.get();
            if (v != null)
                v.invalidate();
        }
    }
    /** Draws this view again after ms. Every turn may ask; one request waits at a time and the earliest wins. */
    static void straks(android.view.View v, long ms) {
        long nu = SystemClock.uptimeMillis(), wanneer = nu + ms;
        Wekker w = wekkers.get(v);
        if (w == null)
            wekkers.put(v, w = new Wekker(v));
        if (w.om > nu && w.om <= wanneer)
            return;
        v.removeCallbacks(w);
        w.om = wanneer;
        v.postDelayed(w, ms);
    }
    /** The same for mere decoration: that lies still once nobody has touched anything for a while. */
    static void sier(android.view.View v, long ms) {
        Main m = Main.live;
        if (m == null || SystemClock.uptimeMillis() - m.laatsteInvoer < 25000)
            straks(v, ms);
    }
    /** The next pose of Krabbel: while he walks they follow quickly, but a blink now and then is decoration. */
    static void stap(android.view.View v, long ms) {
        if (ms > 200)
            sier(v, ms);
        else
            straks(v, ms);
    }
}
