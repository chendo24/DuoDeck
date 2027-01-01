package nl.duodeck;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** The two pictograms use a common pixel grid from the smallest list to the
 * large selected item on the upper screen. Keep a light rim against dark ink. */
final class FolderArt {
    static boolean setup(String action) {
        return action.equals(QuickFolders.FIND) || action.equals(QuickFolders.MAKE);
    }
    static boolean icon(String key) {
        return "folder-find".equals(key) || "folder-new".equals(key);
    }
    private static final int INK = 0xff161e3a, PAPER = 0xfffcf8ed, SUN = 0xffffe17b;
    private static final ThreadLocal<Paint> pen = ThreadLocal.withInitial(Paint::new);
    private static void box(Canvas c, int x, int y, int w, int h, int color) {
        Paint p = pen.get();
        p.setColor(color);
        c.drawRect(x, y, x + w, y + h, p);
    }
    private static void round(Canvas c, int x, int y, int d, int color) {
        box(c, x+3, y, d-6, d, color);
        box(c, x+1, y+1, d-2, d-2, color);
        box(c, x, y+3, d, d-6, color);
    }
    private static void spark(Canvas c, int x, int y, int color) {
        box(c, x-2, y, 5, 1, color);
        box(c, x, y-2, 1, 5, color);
        box(c, x-1, y-1, 3, 3, color);
    }
    static void draw(Canvas c, String key, float x, float y, float side) {
        boolean add = "folder-new".equals(key);
        float px = Math.max(.45f, side / 34f);
        if (px >= 3 && Math.round(px) <= px + .15f) px = Math.round(px);
        c.save();
        c.translate(Math.round(x - 16 * px), Math.round(y - 16 * px));
        c.scale(px, px);
        int color = add ? 0xfffc9f36 : 0xff4bbcf7, bottom = add ? 0xffed672c : 0xff3670df;
        int light = add ? SUN : 0xff98e9ff;
        // Stepped folder tab, paper and the edge of a second sheet.
        box(c, 1, 7, 26, 19, PAPER);
        box(c, 2, 4, 11, 23, PAPER);
        box(c, 0, 9, 28, 16, PAPER);
        box(c, 2, 7, 24, 19, INK);
        box(c, 1, 8, 26, 17, INK);
        box(c, 2, 6, 12, 4, INK);
        box(c, 3, 5, 9, 4, INK);
        box(c, 3, 7, 8, 6, color);
        box(c, 3, 9, 22, 7, bottom);
        box(c, 6, 10, 17, 7, INK);
        box(c, 7, 11, 15, 5, PAPER);
        box(c, 2, 13, 23, 12, INK);
        box(c, 3, 14, 22, 10, color);
        box(c, 3, 14, 22, 2, light);
        box(c, 3, 23, 22, 1, bottom);
        box(c, 5, 18, 8, 2, INK);
        box(c, 6, 18, 6, 1, PAPER);
        if (add) {
            round(c, 16, 15, 15, PAPER);
            round(c, 17, 16, 13, INK);
            round(c, 18, 17, 11, 0xff00c895);
            box(c, 22, 18, 3, 9, INK);
            box(c, 19, 21, 9, 3, INK);
            box(c, 22, 18, 2, 8, PAPER);
            box(c, 19, 21, 8, 2, PAPER);
        } else {
            for (int i = 0; i < 6; i++)
                box(c, 23+i, 21+i, 4, 5, PAPER);
            for (int i = 0; i < 6; i++)
                box(c, 23+i, 21+i, 4, 4, INK);
            round(c, 14, 12, 14, PAPER);
            round(c, 15, 13, 12, INK);
            round(c, 17, 15, 8, 0xffaef8ee);
            box(c, 19, 16, 3, 1, PAPER);
            box(c, 18, 17, 2, 2, PAPER);
            for (int i = 0; i < 4; i++) box(c, 25+i, 23+i, 2, 2, 0xffff7355);
        }
        spark(c, 20, 3, add ? 0xfffa8041 : 0xff38baf8);
        spark(c, 29, 10, add ? SUN : 0xff12cf9f);
        c.restore();
    }
}
