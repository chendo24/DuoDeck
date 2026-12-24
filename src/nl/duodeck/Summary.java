package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.view.*;

/**
 * The pop-up page of the game beside (or above) its work page on a device with one screen. It has the
 * same place and size as on the shelf, so opening a game never makes the box jump.
 */
final class Summary extends View {
    final Main m;
    /** True on the page of the game itself; false beside a list of files or sources. */
    final boolean detail;
    final Showcase.HitMap hits = new Showcase.HitMap();
    private final int slop;
    private float x0, y0, xl;
    private boolean sleept;
    private long tik;

    Summary(Main owner, boolean detail) {
        super(owner);
        m = owner;
        this.detail = detail;
        slop = ViewConfiguration.get(owner).getScaledTouchSlop();
        setFocusable(false);
        setSoundEffectsEnabled(false);
        setDefaultFocusHighlightEnabled(false);
        setAccessibilityHeading(true);
        update();
    }
    /** Beside a list of files this follows the chosen row. */
    Game game() {
        if (!detail && m.currentGame != null && m.versions != null && m.option >= 0 && m.option < m.versions.size())
            return m.versions.get(m.option);
        return m.currentGame != null || m.store == null ? m.currentGame : m.store.edition;
    }
    /** The heart belongs to the game, not to one file of it. */
    Game hart() {
        return m.store != null && m.store.base != null ? m.store.base : game();
    }
    void update() {
        Game g = game();
        if (g != null) {
            setContentDescription(displayTitle(g) + " · " + Systems.label(g.system) + g.release() + g.locale());
            Media.load(m, g);
            invalidate();
        }
    }
    /** Canvas units of the shelf. */
    static float schaal(Main m, int w, int h) {
        if (m.primary != null && m.primary.mode == 0 && m.primary.scale > 0)
            return m.primary.scale;
        float dichtheid = m.getResources().getDisplayMetrics().density;
        return Math.min(Math.min(w / 378f, h / (w > h * 1.53f ? 380f : 420f)), dichtheid * 1.6f);
    }
    /** Width beside, or height above, the work page: the same sums as SoloGrid makes for the shelf. */
    static int maat(Main m, int w, int h, boolean naast) {
        float s = schaal(m, w, h), wu = w / s, hu = h / s;
        if (naast)
            return wu > hu * 1.2f ? Math.round(Math.round(Math.min(wu * .37f, wu - 340)) * s) : Math.round(w * .38f);
        return Math.round(Math.round(Math.min(wu * .58f, hu * .36f)) * s);
    }
    private float s = 1;
    @Override
    protected void onDraw(Canvas c) {
        Game g = game();
        if (g == null)
            return;
        View blad = getParent() instanceof View ? (View) getParent() : this;
        s = schaal(m, blad.getWidth(), blad.getHeight());
        float w = getWidth() / s, h = getHeight() / s;
        c.scale(s, s);
        Showcase.podium(c, m, g, new RectF(0, 0, w, h), this, detail, hits);
        float px = Papier.px(c);
        if (h > w * .8f)
            c.drawRect(w - px, 0, w, h, fill(Papier.rand));
        else
            c.drawRect(0, h - px, w, h, fill(Papier.rand));
    }
    @Override
    public boolean onTouchEvent(MotionEvent e) {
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
                    m.toneel.draai((e.getX() - xl) / s * .8f);
                    xl = e.getX();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (sleept)
                    m.toneel.los();
                else if (Math.hypot(e.getX() - x0, e.getY() - y0) < slop * 2)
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
    @Override
    public boolean performClick() {
        super.performClick();
        Game g = game();
        float x = x0 / s, y = y0 / s;
        if (g == null || System.nanoTime() - tik < 250_000_000L)
            return true;
        tik = System.nanoTime();
        if (!detail && hits.fav.contains(x, y))
            m.favorite(hart());
        else if (detail || hits.cover.contains(x, y))
            // beside a list the box and the heart answer; everything else belongs to the page of the game
            Showcase.handleTap(m, hits, g, x, y);
        invalidate();
        return true;
    }
}
