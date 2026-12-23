package nl.duodeck;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.view.*;
import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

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

    /** Silky multi-stop vertical edge fade scrim so scrolling cards never hard-clip abruptly. */
    static void drawEdgeFade(Canvas c, float x, float y, float w, float h,
            int solidColor, boolean topToBottom, float strength) {
        if (strength <= 0.01f || h <= 0f || w <= 0f)
            return;
        int rgb = solidColor & 0x00ffffff;
        int aMax = Math.min(255, Math.round(255 * Math.min(1f, strength)));
        int aMid = Math.round(aMax * 0.62f);
        int aSoft = Math.round(aMax * 0.22f);
        int c0 = (aMax << 24) | rgb;
        int c1 = (aMid << 24) | rgb;
        int c2 = (aSoft << 24) | rgb;
        int c3 = rgb;
        int[] cols = topToBottom ? new int[] {c0, c1, c2, c3} : new int[] {c3, c2, c1, c0};
        float[] stops = topToBottom ? new float[] {0f, 0.34f, 0.70f, 1f} : new float[] {0f, 0.30f, 0.66f, 1f};
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(x, y, x, y + h, cols, stops, Shader.TileMode.CLAMP));
        c.drawRect(x, y, x + w, y + h, p);
    }

    /** Subtle vertical elevation drop shadow under sticky headers or above floating docks. */
    static void drawEdgeShadow(Canvas c, float x, float y, float w, float h,
            boolean topDown, float strength, boolean dark) {
        if (strength <= 0.01f || h <= 0f || w <= 0f)
            return;
        int maxAlpha = Math.round((dark ? 92 : 28) * Math.min(1f, strength));
        int darkCol = (maxAlpha << 24) | (dark ? 0x000000 : 0x0f172a);
        int clear = dark ? 0x00000000 : 0x000f172a;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(x, y, x, y + h,
                topDown ? darkCol : clear, topDown ? clear : darkCol, Shader.TileMode.CLAMP));
        c.drawRect(x, y, x + w, y + h, p);
    }
}
