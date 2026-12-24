package nl.duodeck;

import android.os.SystemClock;
import android.view.*;

/** The right stick turns the box that stands on the page now. How far it is pushed is how fast the box goes. */
final class Stick implements Runnable {
    private static final float DOOD = .22f, VAART = 330;
    private final Main m;
    private float uit;
    private Toneel pakt;
    private View host;
    private long toen;

    Stick(Main m) {
        this.m = m;
    }
    /** Only listens: the same event also carries the left stick, which Android turns into arrow keys by itself. */
    void volg(MotionEvent e) {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.getActionMasked() != MotionEvent.ACTION_MOVE)
            return;
        InputDevice pad = e.getDevice();
        InputDevice.MotionRange z = pad == null ? null : pad.getMotionRange(MotionEvent.AXIS_Z, e.getSource());
        // on some controllers Z is a trigger, and that only goes one way
        zet(z == null || z.getMin() >= 0 ? 0 : e.getAxisValue(MotionEvent.AXIS_Z));
    }
    /** -1 = all the way to the left, 1 = all the way to the right. */
    void zet(float x) {
        float ver = Math.abs(x);
        uit = ver < DOOD ? 0 : Math.signum(x) * Math.min(1, (ver - DOOD) / (1 - DOOD));
        if (uit == 0)
            laat();
        else if (pakt == null) {
            m.invoer();
            pak(m.toneelNu());
        }
    }
    private void pak(Toneel t) {
        View v = t == null || t.doos.isEmpty() ? null : t.gast();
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
        if (uit == 0 || pakt != m.toneelNu() || !host.isAttachedToWindow()) {
            laat();
            return;
        }
        long nu = SystemClock.uptimeMillis();
        pakt.draai(uit * VAART * Math.min(40, nu - toen) / 1000f);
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
