package nl.duodeck;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;

/**
 * A short message on one screen: on the page that lies open, because that covers the strip of the shelf
 * where messages stand, or on the shelf itself when the words do not fit in that strip. With two screens
 * the card on the other screen tells it.
 */
final class Melding extends View {
    private final Main m;
    private final boolean pagina;
    private String tekst = "";

    private Melding(Main m, boolean pagina) {
        super(m);
        this.m = m;
        this.pagina = pagina;
        setTag("melding");
        setFocusable(false);
        setWillNotDraw(false);
        setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
    }
    /** Too long for the strip of the shelf: then the whole message lies on top of it. */
    static boolean los(Main m) {
        DeckView v = m.primary;
        if (m.dual() || m.notice.isEmpty() || v == null || v.scale <= 0)
            return false;
        // the high label of a phone has two lines, the strip of a handheld has one
        return v.solo.scroll ? Plank.breed(m.notice, 12.5f) > (v.width - v.solo.edge * 2 - 215) * 1.8f
                : Plank.breed(m.notice, 13) > v.blad.b - 62;
    }
    /** Puts the message in its place, or takes it away once it is over. */
    static void bij(Main m) {
        AlertDialog d = m.current;
        if (d != null && d.isShowing())
            bij(m, d.getWindow(), m.dual() ? "" : m.notice, true);
        bij(m, m.getWindow(), los(m) ? m.notice : "", false);
    }
    private static void bij(Main m, Window venster, String nu, boolean pagina) {
        if (venster == null || !(venster.getDecorView() instanceof ViewGroup))
            return;
        ViewGroup vel = (ViewGroup) venster.getDecorView();
        Melding oud = vel.findViewWithTag("melding");
        if (nu.isEmpty()) {
            if (oud != null)
                vel.removeView(oud);
            return;
        }
        if (oud == null)
            vel.addView(oud = new Melding(m, pagina), new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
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
        SoloPage blad = pagina ? SoloPage.get(m.current) : null;
        DeckView plank = m.primary;
        if (!pagina) {
            boolean tel = plank.solo.scroll;
            l = tel ? 0 : plank.getPaddingLeft() + plank.blad.ox * plank.scale;
            r = tel ? w : l + plank.blad.b * plank.scale;
            onder = h - plank.getPaddingBottom() - (tel ? SoloGrid.DOCK : plank.height - plank.blad.dockT + 4) * plank.scale - 6 * d;
        } else if (blad != null) {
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
