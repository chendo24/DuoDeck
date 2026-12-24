package nl.duodeck;

import android.content.Context;
import android.graphics.*;

/** The road on the waiting pages: Dop stays on it, jumps the hole, and nothing is drawn outside its own part. */
final class WegChecks {
    private final Checks t;
    WegChecks(Checks t) {
        this.t = t;
    }
    void unit(Context c) {
        int laagst = 99, hoogst = 0, sprong = 0, gaten = 0;
        boolean draagt = true;
        for (int w = 0; w < Weg.RONDE; w++) {
            int h = Weg.hoogte(w), v = Weg.voet(w);
            if (h == Weg.GAT) {
                gaten++;
                draagt &= Weg.springt(w) && v > 9;
            } else {
                laagst = Math.min(laagst, h);
                hoogst = Math.max(hoogst, h);
                draagt &= v >= h && (Weg.springt(w) || v <= Math.max(h, Weg.hoogte(w + 4)));
            }
            sprong = Math.max(sprong, Math.abs(Weg.voet(w + 2) - v));
        }
        t.ok(draagt && gaten == 20, "Dop walks on the road and only jumps where there is none");
        boolean vlak = true;
        for (int p : Weg.PLEKKEN)
            for (int x = p - 9; x <= p + 9; x++)
                vlak &= Weg.hoogte(x) == Weg.hoogte(p);
        t.ok(vlak, "everything along the road stands on a flat part of it");
        t.ok(laagst >= -3 && hoogst == 16 && sprong <= 5, "the road goes on without a leap, " + laagst + " " + hoogst + " " + sprong);
        t.ok(Weg.hoogte(-1) == Weg.hoogte(Weg.RONDE - 1) && Weg.hoogte(Weg.RONDE * 7000000000L + 60) == Weg.hoogte(60), "one round joins the next, however long you wait");
        boolean[] goed = {true, true, true};
        t.runOnMainSync(() -> {
            Papier.laad(c);
            // width and height of the part the run gets, as on the pages that show it
            for (int[] maat : new int[][] {{350, 194}, {620, 230}, {300, 120}, {130, 110}, {900, 200}, {64, 30}}) {
                int rand = 40;
                Bitmap b = Bitmap.createBitmap(maat[0] * 2 + rand * 2, maat[1] * 2 + rand * 2, Bitmap.Config.ARGB_8888);
                Canvas k = new Canvas(b);
                k.scale(2, 2);
                int[] p = new int[b.getWidth() * b.getHeight()];
                for (int beeld = 7; beeld < 150; beeld += 13) {
                    b.eraseColor(0);
                    Weg.teken(k, new RectF(rand / 2f, rand / 2f, rand / 2f + maat[0], rand / 2f + maat[1]), beeld);
                    b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
                    int wit = 0;
                    for (int i = 0; i < p.length; i++) {
                        int x = i % b.getWidth(), y = i / b.getWidth();
                        if (p[i] != 0 && (x < rand || y < rand || x >= b.getWidth() - rand || y >= b.getHeight() - rand))
                            goed[0] = false;
                        // the first row is only for clouds and stars, the cap of Dop never touches it
                        if (y == rand && p[i] == 0xff10142a)
                            goed[1] = false;
                        if (p[i] != 0)
                            wit++;
                    }
                    goed[2] &= wit > 60;
                }
                b.recycle();
            }
        });
        t.ok(goed[0], "the run stays inside its own part, whatever the size");
        t.ok(goed[1] && goed[2], "Dop fits under the edge, also on top of a jump");
    }
}
