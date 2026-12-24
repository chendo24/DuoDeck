package nl.duodeck;

import android.graphics.*;

/**
 * A part of a page that stays the same between two pictures. It is written down once and then only shown
 * again, until vuil() says that something in it changed. The drawer gets a canvas with the measures of the whole
 * view and repeats exactly the shifting and scaling its page uses, so every pixel falls where it always fell.
 * On a canvas in memory nothing is kept.
 */
final class Laag {
    /** For the tests: draw everything anew, as if nothing was ever kept. */
    static boolean uit;
    interface Tekenaar {
        void teken(Canvas c);
    }
    private static final Matrix NUL = new Matrix();
    private final RenderNode node;
    private boolean vuil = true;
    private int breed, hoog;

    /** textuur: keep the result as one picture on the graphics chip; only for a part that fills its whole page. */
    Laag(String naam, boolean textuur) {
        node = new RenderNode(naam);
        if (textuur)
            node.setUseCompositingLayer(true, null);
    }
    void vuil() {
        vuil = true;
    }
    /** Whether this canvas can show parts that were kept. */
    static boolean kan(Canvas c) {
        return !uit && c.isHardwareAccelerated();
    }
    /** True when it has to be written down again before it can be shown. */
    boolean moet(int w, int h) {
        return vuil || w != breed || h != hoog || !node.hasDisplayList();
    }
    /** Shows the whole part this far to the right of where it was written down; whole screen pixels only. */
    void opzij(float x) {
        node.setTranslationX(x);
    }
    /**
     * c must be the canvas of the view itself, not yet shifted or scaled; w and h are the measures of that view.
     * A part that asks for another picture while it is drawn moves by itself, and is written down again next time.
     */
    void teken(Canvas c, int w, int h, Tekenaar t) {
        if (!kan(c) || w <= 0 || h <= 0) {
            vuil = true;
            t.teken(c);
            return;
        }
        if (moet(w, h)) {
            boolean eerder = Motion.gevraagd;
            Motion.gevraagd = false;
            vuil = false;
            breed = w;
            hoog = h;
            node.setPosition(0, 0, w, h);
            RecordingCanvas r = node.beginRecording(w, h);
            try {
                t.teken(r);
            } finally {
                node.endRecording();
            }
            vuil |= Motion.gevraagd;
            Motion.gevraagd |= eerder;
        }
        c.drawRenderNode(node);
    }
    /** The same in the middle of a page: takes over how the canvas is shifted and scaled at this moment. */
    void hier(Canvas c, int w, int h, Tekenaar t) {
        if (!kan(c) || w <= 0 || h <= 0) {
            vuil = true;
            t.teken(c);
            return;
        }
        Matrix stand = new Matrix();
        c.getMatrix(stand);
        c.save();
        // for a view this is its own top left corner, wherever it stands on the screen
        c.setMatrix(NUL);
        teken(c, w, h, r -> {
            r.concat(stand);
            t.teken(r);
        });
        c.restore();
    }
}
