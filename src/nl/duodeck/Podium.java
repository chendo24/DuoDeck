package nl.duodeck;

import android.graphics.*;
import android.view.*;

/** The pop-up page beside the shelf on a device with one screen. Drag to turn the box, tap to open. */
final class Podium extends Delen.Vak {
    final Main m;
    final Showcase.HitMap raak = new Showcase.HitMap();
    private final RectF ruimte = new RectF();
    private float x0, y0, xl;
    private boolean sleept;

    Podium(Main m) {
        super(m);
        this.m = m;
        setFocusable(false);
        setClickable(true);
        setSoundEffectsEnabled(false);
        setDefaultFocusHighlightEnabled(false);
        setContentDescription(T.ui("Uitgelicht spel"));
    }
    private float schaal() {
        return m.primary == null || m.primary.scale <= 0 ? 1 : m.primary.scale;
    }
    /**
     * Under a page nothing has to move here. What was drawn last stays, so nothing flashes while that page
     * opens; closing it draws the shelf again.
     */
    @Override
    public void invalidate() {
        if (m == null || !m.bedekt())
            super.invalidate();
        else
            delen.vuil();
    }
    @Override
    public void tik() {
        if (!m.bedekt())
            super.tik();
    }
    @Override
    void beeld(Canvas c) {
        float s = schaal(), w = getWidth() / s, h = getHeight() / s;
        c.scale(s, s);
        // an open page plays on the same stage; the shelf under it must not change the game there
        Catalog.Game g = m.bedekt() || m.current != null && m.current.isShowing() ? m.toneel.spel() : m.game();
        ruimte.set(0, 0, w, h);
        Showcase.podium(c, m, g, ruimte, this, false, raak);
        // the fold between the two pages
        float px = Papier.px(c);
        if (h > w)
            c.drawRect(w - px, 0, w, h, Scene.fill(Papier.rand));
        else
            c.drawRect(0, h - px, w, h, Scene.fill(Papier.rand));
    }
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (m.busyDialog != null && m.busyDialog.isShowing() || m.current != null && m.current.isShowing()) {
            if (sleept) {
                sleept = false;
                m.toneel.los();
            }
            return false;
        }
        float slop = 10 * getResources().getDisplayMetrics().density;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = xl = e.getX();
                y0 = e.getY();
                sleept = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!sleept && Math.abs(e.getX() - x0) > slop) {
                    sleept = true;
                    xl = e.getX();
                }
                if (sleept) {
                    m.toneel.draai((e.getX() - xl) / schaal() * .8f);
                    xl = e.getX();
                    tik();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (sleept)
                    m.toneel.los();
                else if (Math.hypot(e.getX() - x0, e.getY() - y0) < slop * 1.6f
                        && !tapAction(e.getX() / schaal(), e.getY() / schaal()))
                    performClick();
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                m.toneel.los();
                invalidate();
                return true;
            default:
                return true;
        }
    }
    private boolean tapAction(float x, float y) {
        if (m.game() == null) return false;
        if (raak.fav.contains(x, y)) {
            m.favorite();
            return true;
        }
        if (raak.map.contains(x, y)) {
            m.playSfx(SoundEngine.OPEN);
            m.kiesRomMap(null);
            return true;
        }
        return false;
    }
    @Override
    public boolean performClick() {
        if (!isShown() || !isEnabled() || m.lightbox != null
                || m.busyDialog != null && m.busyDialog.isShowing()
                || m.current != null && m.current.isShowing()) return false;
        super.performClick();
        if (m.game() == null) {
            m.emptyAction();
            return true;
        }
        m.focus = -1;
        m.topFocus = -1;
        m.playSfx(SoundEngine.SELECT);
        m.open();
        return true;
    }
}
