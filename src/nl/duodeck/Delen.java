package nl.duodeck;

import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import java.util.*;

/**
 * The paper that lies over the scenery of a pop-up page, in parts. While only the scenery sways, or one part
 * moves, the other parts are shown as they were drawn before. Any invalidate() of the view draws all of them
 * anew; only a clock (tik) leaves them alone.
 */
final class Delen {
    /** A view that can tell a clock from a change. */
    interface Gast {
        /** Draws again because time has passed; nothing else on the page changed. */
        void tik();
    }
    /** Longest time that a part may stand without being looked at again. */
    static final long KEUR = 2000;
    private static final Delen LOS = new Delen(null);
    private static Delen nu;
    private final java.lang.ref.WeakReference<View> host;
    private final List<Laag> lagen = new ArrayList<>();
    private Canvas doek;
    private boolean vuil = true, klok;
    private long keur;
    private int nr;
    /** True while the whole page is drawn anew. */
    boolean nieuw = true;
    /** Where the title ends; the parts below it start there. */
    float y;
    /** Where the facts below it end. */
    float feit;

    Delen(View host) {
        this.host = new java.lang.ref.WeakReference<>(host);
    }
    /** The parts of the view that is drawing on this canvas now; for any other canvas everything is simply drawn. */
    static Delen van(Canvas c) {
        return nu != null && nu.doek == c ? nu : LOS;
    }
    void vuil() {
        vuil = true;
    }
    void tik() {
        klok = true;
    }
    /** Around everything that onDraw does; eind() must follow. */
    void begin(Canvas c) {
        long tijd = SystemClock.uptimeMillis();
        nieuw = vuil || !klok || tijd - keur > KEUR || !Laag.kan(c);
        vuil = klok = false;
        if (nieuw) {
            keur = tijd;
            for (Laag l : lagen) l.vuil();
        }
        nr = 0;
        doek = c;
        nu = this;
    }
    void eind() {
        doek = null;
        nu = null;
    }
    /** The next part, always in the same order. */
    void deel(Canvas c, Laag.Tekenaar t) {
        View view = host.get();
        if (view == null) {
            t.teken(c);
            return;
        }
        if (nr == lagen.size())
            lagen.add(new Laag("deel " + nr, false));
        lagen.get(nr++).hier(c, view.getWidth(), view.getHeight(), t);
    }

    /** A view with a pop-up page on it. */
    abstract static class Vak extends View implements Gast {
        final Delen delen = new Delen(this);
        Vak(android.content.Context c) {
            super(c);
        }
        @Override
        public void invalidate() {
            // the constructor of View calls this as well
            if (delen != null)
                delen.vuil();
            super.invalidate();
        }
        @Override
        public void tik() {
            delen.tik();
            super.invalidate();
        }
        @Override
        protected final void onDraw(Canvas c) {
            delen.begin(c);
            try {
                beeld(c);
            } finally {
                delen.eind();
            }
        }
        abstract void beeld(Canvas c);
    }
}
