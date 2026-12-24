package nl.duodeck;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;

/**
 * A short message on the page that lies open. On one screen a page covers the shelf and the strip where
 * messages stand; with two screens the card on the other screen already tells it.
 */
final class Melding extends View {
    private final Main m;
    private String tekst = "";

    private Melding(Main m) {
        super(m);
        this.m = m;
        setTag("melding");
        setFocusable(false);
        setWillNotDraw(false);
        setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    }
    /** Puts the message on the open page, or takes it away once it is over. */
    static void bij(Main m) {
        AlertDialog d = m.current;
        if (d == null || !d.isShowing() || d.getWindow() == null || !(d.getWindow().getDecorView() instanceof ViewGroup))
            return;
        ViewGroup vel = (ViewGroup) d.getWindow().getDecorView();
        Melding oud = vel.findViewWithTag("melding");
        String nu = m.dual() ? "" : m.notice;
        if (nu.isEmpty()) {
            if (oud != null)
                vel.removeView(oud);
            return;
        }
        if (oud == null)
            vel.addView(oud = new Melding(m), new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!nu.equals(oud.tekst)) {
            oud.tekst = nu;
            oud.setContentDescription(nu);
            oud.invalidate();
        }
    }
    @Override
    protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        Rect scherm = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        // beside a small window the strip of the shelf is still in sight
        if (tekst.isEmpty() || w < scherm.width() * .9f || h < scherm.height() * .8f)
            return;
        float l = w > h ? w * .37f : 0, r = w, onder = h - (w > h ? 14 : 84) * d, boven = -1;
        SoloPage blad = SoloPage.get(m.current);
        if (blad != null) {
            int[] a = new int[2], b = new int[2];
            blad.getLocationInWindow(a);
            getLocationInWindow(b);
            l = a[0] - b[0] + blad.getPaddingLeft() + blad.vouw;
            r = a[0] - b[0] + blad.getWidth() - blad.getPaddingRight();
            onder = a[1] - b[1] + blad.balk - 10 * d;
            if (blad.game && !blad.phone) {
                // above the ruler, beside the button: there the rows and the download button stay in sight
                l = a[0] - b[0] + blad.back.getRight();
                boven = a[1] - b[1] + blad.getPaddingTop() + 12 * d;
            }
        }
        c.scale(d, d);
        float breed = Math.min((r - l) / d - 24, 420);
        PointF maat = Papier.briefjeMaat(tekst, breed, 15, 6);
        float x = (l + r) / 2 / d - maat.x / 2, y = boven >= 0 ? boven / d : onder / d - maat.y;
        Papier.briefje(c, tekst, x, y, breed, 15, 6);
        Papier.tape(c, x + maat.x / 2, y, 52, 11, -2, Papier.accent);
    }
    /** The page below keeps every touch. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return false;
    }
}
