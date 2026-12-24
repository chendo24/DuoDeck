package nl.duodeck;

import android.graphics.*;
import android.view.*;

/** The pop-up page beside the shelf on a device with one screen. Drag to turn the box, tap to open. */
final class Podium extends View {
    final Main m;
    final Showcase.HitMap raak = new Showcase.HitMap();
    private float x0, y0, xl;
    private boolean sleept;

    Podium(Main m) {
        super(m);
        this.m = m;
        setFocusable(false);
        setDefaultFocusHighlightEnabled(false);
        setContentDescription("Uitgelicht spel");
    }
    private float schaal() {
        return m.primary == null || m.primary.scale <= 0 ? 1 : m.primary.scale;
    }
    /**
     * The page of another game lies on top. There is one stage for both, so drawing this game here would
     * turn its page back again and again. Closing the page refreshes the shelf.
     */
    private boolean bedekt() {
        if (m.current == null || !m.current.isShowing())
            return false;
        SoloPage blad = SoloPage.get(m.current);
        Catalog.Game open = blad != null && blad.summary != null ? blad.summary.game() : m.currentGame != null ? m.currentGame
                : m.gameInfoMgr != null && m.gameInfoMgr.visible() ? m.gameInfoMgr.game() : null;
        return open != null && (m.game() == null || !Media.key(open).equals(Media.key(m.game())));
    }
    @Override
    protected void onDraw(Canvas c) {
        if (bedekt()) {
            Papier.vel(c, 0, 0, getWidth(), getHeight());
            return;
        }
        float s = schaal(), w = getWidth() / s, h = getHeight() / s;
        c.scale(s, s);
        Showcase.podium(c, m, m.game(), new RectF(0, 0, w, h), this, false, raak);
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
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (sleept)
                    m.toneel.los();
                else if (Math.hypot(e.getX() - x0, e.getY() - y0) < slop * 1.6f)
                    performTap(e.getX() / schaal(), e.getY() / schaal());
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
    private void performTap(float x, float y) {
        if (m.game() == null) {
            m.emptyAction();
            return;
        }
        if (raak.fav.contains(x, y)) {
            m.favorite();
            return;
        }
        if (raak.status.contains(x, y)) {
            Showcase.handleTap(m, raak, m.game(), x, y);
            return;
        }
        m.focus = -1;
        m.topFocus = -1;
        m.playSfx(SoundEngine.SELECT);
        m.open();
    }
}
