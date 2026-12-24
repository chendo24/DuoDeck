package nl.duodeck;

import android.view.*;

/** A finger that goes over the box turns it, on the large pages of a dual device. */
final class Veeg {
    private float x0, y0, xl;
    private Toneel pakt;

    /**
     * x and y in the units the page was drawn in, slop likewise; toneel = the page with the box, or null when
     * there is none. True as long as the box follows the finger, the moment it lets go included: that is no tap.
     */
    boolean volg(MotionEvent e, float x, float y, float slop, Toneel toneel, View host) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                laat();
                x0 = xl = x;
                y0 = y;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (pakt == null && toneel != null && Math.abs(x - x0) > slop && Math.abs(x - x0) > Math.abs(y - y0)
                        && over(toneel, x, y, slop)) {
                    pakt = toneel;
                    xl = x;
                }
                if (pakt == null)
                    return false;
                pakt.draai((x - xl) * .8f);
                xl = x;
                Motion.beeld(host);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!laat())
                    return false;
                Motion.beeld(host);
                return true;
            default:
                return pakt != null;
        }
    }
    /** Started on the box or brushed over it from the side: both count. */
    private boolean over(Toneel t, float x, float y, float rand) {
        return !t.doos.isEmpty() && Math.max(x, x0) > t.doos.left - rand && Math.min(x, x0) < t.doos.right + rand
                && y > t.doos.top - rand && y < t.doos.bottom + rand;
    }
    private boolean laat() {
        if (pakt == null)
            return false;
        pakt.los();
        pakt = null;
        return true;
    }
}
