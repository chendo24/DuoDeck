package nl.duodeck;

import android.os.SystemClock;
import android.view.KeyEvent;

/** L1 or R1 held down goes on along the consoles until it is let go. One press stays one step. */
final class Vasthouden implements Runnable {
    /** From the press to the second step, and the pace after that: first easy to follow, then quicker. */
    static final int EERST = 380, RUSTIG = 260, VLOT = 190;
    private static final int NERGENS = 0, PLANK = 1, BIEB = 2;
    private final Main m;
    private int toets, stappen, waar;
    private long gedrukt, volgende;

    Vasthouden(Main m) {
        this.m = m;
    }
    /** Is one of the two down? Then the list of a console waits until he has arrived somewhere. */
    boolean vast() {
        return toets != 0;
    }
    /** Does it go on by itself now? */
    boolean loopt() {
        return toets != 0 && stappen > 0;
    }
    int tempo() {
        return stappen <= 5 ? RUSTIG : VLOT;
    }
    /** Only listens; the first step is made by whoever handles the key. The same event may come by twice. */
    void volg(KeyEvent e) {
        int k = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_UP) {
            if (k == toets)
                laat();
            return;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN || e.getRepeatCount() > 0 || k == toets && e.getDownTime() == gedrukt)
            return;
        laat();
        if (k != KeyEvent.KEYCODE_BUTTON_L1 && k != KeyEvent.KEYCODE_BUTTON_R1 || (waar = hier()) == NERGENS)
            return;
        toets = k;
        gedrukt = e.getDownTime();
        stappen = 0;
        volgende = SystemClock.uptimeMillis() + EERST;
        m.ui.postAtTime(this, volgende);
    }
    void laat() {
        if (toets == 0)
            return;
        toets = 0;
        stappen = 0;
        m.ui.removeCallbacks(this);
        m.lijstStraks();
    }
    private int hier() {
        if (Main.live != m || m.busyDialog != null && m.busyDialog.isShowing() || MediaLightbox.active != null)
            return NERGENS;
        if (m.current == null || !m.current.isShowing())
            return PLANK;
        return m.libraryMgr != null && m.libraryMgr.visible() ? BIEB : NERGENS;
    }
    @Override
    public void run() {
        // a release that got lost does not keep it going for ever
        if (toets == 0 || hier() != waar || stappen > 150) {
            laat();
            return;
        }
        stappen++;
        int n = toets == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1;
        if (waar == PLANK)
            m.shift(n);
        else
            m.libraryMgr.cycleSystem(n);
        volgende = Math.max(volgende + tempo(), SystemClock.uptimeMillis() + tempo() / 2);
        m.ui.postAtTime(this, volgende);
    }
}
