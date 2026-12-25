package nl.duodeck;

import android.os.SystemClock;
import android.view.KeyEvent;

/**
 * L1/R1 held down steps along consoles (or library filters), and L2/R2 held down pages smoothly
 * through games on the shelf at the exact same pace until released. One tap stays one step.
 */
final class Vasthouden implements Runnable {
    /** From the press to the second step, and the pace after that: first easy to follow, then quicker. */
    static final int EERST = 380, RUSTIG = 260, VLOT = 190;
    private static final int NERGENS = 0, PLANK = 1, BIEB = 2, PAGINA = 3;
    private final Main m;
    private int toets, stappen, waar, wacht, laadAantal;
    private boolean laadGeprobeerd;
    private long gedrukt, volgende;

    Vasthouden(Main m) {
        this.m = m;
    }
    /** Is L1 or R1 held down on the console rail? Then console loading waits until released. */
    boolean vast() {
        return toets != 0 && waar == PLANK;
    }
    /** Is L1 or R1 actively stepping along consoles right now? */
    boolean loopt() {
        return toets != 0 && waar == PLANK && stappen > 0;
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
        boolean isShoulder = k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1;
        boolean isTrigger = k == KeyEvent.KEYCODE_BUTTON_L2 || k == KeyEvent.KEYCODE_BUTTON_R2;
        if (!isShoulder && !isTrigger)
            return;
        waar = hier(isTrigger);
        if (waar == NERGENS)
            return;
        toets = k;
        gedrukt = e.getDownTime();
        stappen = 0;
        wacht = 0;
        laadGeprobeerd = false;
        laadAantal = 0;
        volgende = SystemClock.uptimeMillis() + EERST;
        m.ui.postAtTime(this, volgende);
    }
    void laat() {
        if (toets == 0)
            return;
        int was = waar;
        toets = 0;
        waar = NERGENS;
        stappen = 0;
        wacht = 0;
        laadGeprobeerd = false;
        laadAantal = 0;
        m.ui.removeCallbacks(this);
        if (was == PLANK)
            m.lijstStraks();
    }
    private int hier(boolean trigger) {
        if (Main.live != m || m.busyDialog != null && m.busyDialog.isShowing() || MediaLightbox.active != null)
            return NERGENS;
        if (m.current == null || !m.current.isShowing()) {
            if (trigger)
                return m.rows.isEmpty() ? NERGENS : PAGINA;
            return PLANK;
        }
        return !trigger && m.libraryMgr != null && m.libraryMgr.visible() ? BIEB : NERGENS;
    }
    @Override
    public void run() {
        boolean isTrigger = toets == KeyEvent.KEYCODE_BUTTON_L2 || toets == KeyEvent.KEYCODE_BUTTON_R2;
        // a release that got lost does not keep it going for ever
        if (toets == 0 || hier(isTrigger) != waar || stappen > 150) {
            laat();
            return;
        }
        int n = (toets == KeyEvent.KEYCODE_BUTTON_L1 || toets == KeyEvent.KEYCODE_BUTTON_L2) ? -1 : 1;
        if (waar == PAGINA && n > 0) {
            DeckView s = m.shelf();
            int per = Math.max(1, s.per());
            boolean aanEind = s.listScroll()
                    ? m.index >= m.rows.size() - 1
                    : (m.index / per + 1) * per >= m.rows.size();
            if (aanEind) {
                if (m.blueLoadingMore) {
                    if (!laadGeprobeerd) {
                        laadGeprobeerd = true;
                        laadAantal = m.rows.size();
                    }
                    if (++wacht > 40) {
                        laat();
                        return;
                    }
                    volgende = Math.max(volgende + tempo(), SystemClock.uptimeMillis() + tempo() / 2);
                    m.ui.postAtTime(this, volgende);
                    return;
                }
                wacht = 0;
                if (laadGeprobeerd) {
                    if (m.rows.size() <= laadAantal) {
                        // End-of-list load failed or returned no new titles: stop cleanly instead of retrying in a loop
                        laat();
                        return;
                    }
                    laadGeprobeerd = false;
                }
            } else {
                wacht = 0;
                if (laadGeprobeerd && m.rows.size() > laadAantal)
                    laadGeprobeerd = false;
            }
        }
        stappen++;
        if (waar == PLANK) {
            m.shift(n);
        } else if (waar == BIEB) {
            m.libraryMgr.cycleSystem(n);
        } else if (waar == PAGINA) {
            int voorIdx = m.index, voorWens = m.bladWens, voorAantal = m.rows.size();
            boolean voorLaden = m.blueLoadingMore;
            m.pageBy(n);
            if (n > 0 && !voorLaden && m.blueLoadingMore && m.index == voorIdx) {
                laadGeprobeerd = true;
                laadAantal = voorAantal;
            } else if (m.index == voorIdx && m.bladWens == voorWens) {
                laat();
                return;
            }
        }
        volgende = Math.max(volgende + tempo(), SystemClock.uptimeMillis() + tempo() / 2);
        m.ui.postAtTime(this, volgende);
    }
}
