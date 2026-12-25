package nl.duodeck;

import android.os.SystemClock;
import android.view.*;

/** The right stick turns the box that stands on the page now, or the enlarged one. How far it is pushed is how fast it goes. */
final class Stick implements Runnable {
    /** A box that can be turned. */
    interface Draait {
        /** The view that shows it; null while there is none. */
        View gast();
        /** False while no box stands there. */
        boolean staat();
        /** Whether it also tilts when the stick goes up and down. */
        boolean kantelt();
        void draai(float graden, float helling);
        void los();
    }
    private static final float DOOD = .22f, VAART = 330, HELLING = 90;
    private final Main m;
    private float uit, op;
    private Draait pakt;
    private View host;
    private long toen;

    Stick(Main m) {
        this.m = m;
    }
    /** Only listens: the same event also carries the left stick, which Android turns into arrow keys by itself. */
    void volg(MotionEvent e) {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.getActionMasked() != MotionEvent.ACTION_MOVE)
            return;
        zet(as(e, MotionEvent.AXIS_Z), as(e, MotionEvent.AXIS_RZ));
    }
    private static float as(MotionEvent e, int as) {
        InputDevice pad = e.getDevice();
        InputDevice.MotionRange r = pad == null ? null : pad.getMotionRange(as, e.getSource());
        // on some controllers this is a trigger, and that only goes one way
        return r == null || r.getMin() >= 0 ? 0 : e.getAxisValue(as);
    }
    /** x: -1 = all the way to the left, 1 = all the way to the right; y: -1 = up, 1 = down. */
    void zet(float x, float y) {
        uit = druk(x);
        op = druk(y);
        if (uit == 0 && op == 0)
            laat();
        else if (pakt == null) {
            m.invoer();
            pak(m.draaitNu());
        }
    }
    private static float druk(float x) {
        float ver = Math.abs(x);
        return ver < DOOD ? 0 : Math.signum(x) * Math.min(1, (ver - DOOD) / (1 - DOOD));
    }
    private boolean stil(Draait t) {
        return uit == 0 && (op == 0 || !t.kantelt());
    }
    private void pak(Draait t) {
        View v = t == null || !t.staat() || stil(t) ? null : t.gast();
        if (v == null || !v.isAttachedToWindow())
            return;
        pakt = t;
        host = v;
        toen = SystemClock.uptimeMillis();
        host.postOnAnimation(this);
    }
    @Override
    public void run() {
        if (pakt == null)
            return;
        if (stil(pakt) || pakt != m.draaitNu() || !host.isAttachedToWindow()) {
            laat();
            return;
        }
        long nu = SystemClock.uptimeMillis();
        float dt = Math.min(40, nu - toen) / 1000f;
        pakt.draai(uit * VAART * dt, op * HELLING * dt);
        toen = nu;
        Motion.tik(host);
        host.postOnAnimation(this);
    }
    void laat() {
        if (pakt == null)
            return;
        host.removeCallbacks(this);
        pakt.los();
        Motion.beeld(host);
        pakt = null;
        host = null;
    }
}
