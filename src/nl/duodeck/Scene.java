package nl.duodeck;
import static nl.duodeck.Catalog.Game;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.io.*;
import java.util.*;

/** Render verified game images or text, never substitute art by title. */
final class Scene {
    static final int NAVY = 0xff20314a, MUTED = 0xff53657b, SEA = 0xff00786c, MINT = 0xff29dfb2,
                     WHITE = Color.WHITE;
    // The artwork palette stays fixed. Only surfaces, type and controls follow the theme.
    static boolean night;
    static int ink = NAVY, soft = MUTED, panel = 0xfffafcff, surface = WHITE, tint = SEA, button = 0xffeaf0f6;
    static boolean dark(int mode, android.content.res.Configuration config) {
        return mode == 1
                || mode == 2
                && (config.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    static void theme(boolean dark) {
        night = dark;
        ink = dark ? 0xfff1f7ff : NAVY;
        soft = dark ? 0xffb6c4df : MUTED;
        panel = dark ? 0xff172236 : 0xfffafcff;
        surface = dark ? 0xff1d2b42 : WHITE;
        tint = dark ? 0xff60efce : SEA;
        button = dark ? 0xff2b3c58 : 0xffeaf0f6;
    }
    static final int[] colors = {0xfff4564c, 0xff16aa87, 0xff1aabe1, 0xff8953dd, 0xff396be6, 0xffff9826,
            0xff70bc42, 0xffeb4d82, 0xffff992f, 0xff5069de, 0xffb03eb9, 0xff138d9f, 0xff00c8ba, 0xfffc7751,
            0xffaa4ddf, 0xff568fd5};
    static Typeface body, bold, black, display;

    static final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    static void fonts(Context c) {
        if (body != null)
            return;
        body = new Typeface.Builder(c.getAssets(), "nunito.ttf")
                       .setFontVariationSettings("'wght' 600")
                       .build();
        bold = new Typeface.Builder(c.getAssets(), "nunito.ttf")
                       .setFontVariationSettings("'wght' 780")
                       .build();
        black = new Typeface.Builder(c.getAssets(), "nunito.ttf")
                        .setFontVariationSettings("'wght' 900")
                        .build();
        display = Typeface.createFromAsset(c.getAssets(), "lilitaone.ttf");
    }
    static void load(Main m) {
        fonts(m);
        Media.init(m);
        Scraper.init(m);
    }
    static int accent(Game g) {
        return g == null ? 0xff00c8ba : colors[Math.floorMod(g.key.hashCode(), colors.length)];
    }
    static int mix(int from, int to, float part) {
        return Color.rgb((int) (Color.red(from) * (1 - part) + Color.red(to) * part),
                (int) (Color.green(from) * (1 - part) + Color.green(to) * part),
                (int) (Color.blue(from) * (1 - part) + Color.blue(to) * part));
    }
    static void lines(Canvas c, String name, float x, float y, float max, float height, float size, int count,
            int color, Typeface face) {
        TextPaint t = new TextPaint(1);
        t.setColor(color);
        t.setTypeface(face);
        android.text.StaticLayout block;
        float min = size * .63f;
        t.setTextSize(size);
        for (String word : name.split("\\s+"))
            if (!word.isEmpty()) {
                float measured = t.measureText(word);
                if (measured > max - 1)
                    size = Math.max(min, Math.min(size, t.getTextSize() * (max - 1) / measured));
            }
        do {
            t.setTextSize(size);
            block = android.text.StaticLayout.Builder
                            .obtain(name, 0, name.length(), t, (int) Math.max(max, 1))
                            .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
                            .setIncludePad(false)
                            .setMaxLines(count)
                            .setEllipsize(TextUtils.TruncateAt.END)
                            .build();
            if (block.getHeight() <= height && block.getEllipsisCount(block.getLineCount() - 1) == 0)
                break;
            size *= .92f;
        } while (size > min);
        c.save();
        c.translate(x - max / 2, y - block.getHeight() / 2f);
        block.draw(c);
        c.restore();
    }
    static RectF fit(Bitmap b, RectF box) {
        float s = Math.min(box.width() / b.getWidth(), box.height() / b.getHeight());
        RectF r = new RectF(box.centerX(), box.centerY(), box.centerX(), box.centerY());
        r.inset(-s * b.getWidth() / 2, -s * b.getHeight() / 2);
        return r;
    }
    static void text(Canvas c, String label, float x, float y, float size, float width, int color,
            Typeface font, boolean center) {
        TextPaint t = new TextPaint(1);
        t.setTypeface(font);
        t.setTextSize(size);
        t.setColor(color);
        String s = TextUtils.ellipsize(label, t, Math.max(1, width), TextUtils.TruncateAt.END).toString();
        t.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
        c.drawText(s, x, y - (t.ascent() + t.descent()) * .5f, t);
    }
    static Paint fill(int col) {
        Paint p = new Paint(1);
        p.setColor(col);
        return p;
    }
    static Paint gradient(float x, float y, float x1, float y1, int a, int b) {
        Paint p = fill(WHITE);
        p.setShader(new LinearGradient(x, y, x1, y1, a, b, Shader.TileMode.CLAMP));
        return p;
    }
    static void pill(Canvas c, float x, float y, float w, float h, float r, int col) {
        c.drawRoundRect(x, y, x + w, y + h, r, r, fill(col));
    }
    static void shadow(Canvas c, RectF rect, float radius, float dy, int col) {
        Paint p = fill(col);
        for (int i = 4; i >= 1; i--) {
            float b = i * dy * .55f;
            p.setAlpha(Color.alpha(col) / 5);
            c.drawRoundRect(rect.left - b, rect.top + dy - b, rect.right + b, rect.bottom + dy + b,
                    radius + b, radius + b, p);
        }
    }
    static void spark(Canvas c, float x, float y, float r, int color) {
        Path s = new Path();
        s.moveTo(x, y - r);
        s.quadTo(x + r * .16f, y - r * .14f, x + r, y);
        s.quadTo(x + r * .16f, y + r * .14f, x, y + r);
        s.quadTo(x - r * .16f, y + r * .14f, x - r, y);
        s.quadTo(x - r * .16f, y - r * .14f, x, y - r);
        c.drawPath(s, fill(color));
    }

    private static final java.util.regex.Pattern SUFFIX =
            java.util.regex.Pattern.compile("(?i)([- ](3ds|nds|ds)( port)?| portable)$");
    static String displayTitle(Game g) {
        String title = g.title;
        String suffix = g.system.equals("3DS") ? "3ds" : g.system.equals("DS") ? "(?:n?ds)" : null;
        if (suffix != null) {
            String shortened = title.replaceFirst("(?i)[ _-]+" + suffix + "$", "");
            if (!shortened.isEmpty())
                return shortened;
        }
        return title;
    }
    static String compactName(String title) {
        return SUFFIX.matcher(title).replaceFirst("");
    }
    static void cover(Canvas c, Game g, RectF dst, float radius) {
        c.save();
        c.translate(dst.left, dst.top);
        c.scale(dst.width() / 100, dst.height() / 100);
        int a = accent(g);
        Path path = new Path();
        path.addRoundRect(0, 0, 100, 100, 20, 20, Path.Direction.CW);
        c.clipPath(path);
        Bitmap b = Media.get(g);
        c.drawRect(0, 0, 100, 100, gradient(0, 0, 65, 90, mix(surface, a, .12f), mix(surface, a, .38f)));
        if (b != null) {
            c.drawBitmap(b, null, fit(b, new RectF(0, 0, 100, 69)), bitmapPaint);
            c.drawRect(0, 69, 100, 100, fill(surface));
            lines(c, displayTitle(g), 50, 84, 86, 30, 14, 2, ink, black);
        } else {
            pill(c, 12, 11, 76, 20, 10, surface);
            text(c, g.system, 50, 21, 12, 68, tint, black, true);
            lines(c, displayTitle(g), 50, 60, 84, 49, 17, 3, ink, black);
            pill(c, 38, 89, 24, 4, 2, mix(a, ink, .2f));
        }
        c.restore();
    }
    static void icon(Canvas c, String key, float x, float y, float width, int color) {
        c.save();
        c.translate(x - width / 2, y - width / 2);
        c.scale(width / 32, width / 32);
        Paint p = fill(color);
        p.setStrokeWidth(3.2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.STROKE);
        Path a = new Path();
        switch (key) {
            case "moon":
                a.moveTo(20, 3);
                a.cubicTo(2, 0, 0, 26, 16, 28);
                a.cubicTo(23, 29, 28, 23, 29, 18);
                a.cubicTo(17, 24, 10, 9, 20, 3);
                a.close();
                c.drawPath(a, p);
                spark(c, 25, 8, 4, color);
                break;
            case "search":
                c.drawCircle(13.5f, 13.5f, 9, p);
                c.drawLine(20, 20, 28, 28, p);
                break;
            case "add":
                c.drawLine(5, 16, 27, 16, p);
                c.drawLine(16, 5, 16, 27, p);
                break;
            case "check":
                a.moveTo(5, 16);
                a.lineTo(13, 24);
                a.lineTo(27, 8);
                c.drawPath(a, p);
                break;
            case "download":
                c.drawLine(16, 4, 16, 20, p);
                c.drawLine(9, 14, 16, 21, p);
                c.drawLine(23, 14, 16, 21, p);
                c.drawLine(6, 27, 26, 27, p);
                break;
            case "menu":
                for (int i = 0; i < 3; i++) {
                    float k = 7 + i * 9, j = i == 1 ? 21 : 11;
                    c.drawLine(4, k, j - 3, k, p);
                    c.drawLine(j + 3, k, 28, k, p);
                    c.drawCircle(j, k, 3, p);
                }
                break;
            case "next":
                c.drawLine(12, 7, 21, 16, p);
                c.drawLine(21, 16, 12, 25, p);
                break;
            case "heart":
            case "liked":
                a.moveTo(16, 27);
                a.cubicTo(12, 23, 3, 17, 3, 10);
                a.cubicTo(3, 3, 12, 2, 16, 9);
                a.cubicTo(20, 2, 29, 3, 29, 10);
                a.cubicTo(29, 17, 20, 23, 16, 27);
                a.close();
                if (key.equals("liked"))
                    p.setStyle(Paint.Style.FILL_AND_STROKE);
                c.drawPath(a, p);
                break;
            case "folder":
                a.moveTo(3, 7);
                a.lineTo(12, 7);
                a.lineTo(16, 11);
                a.lineTo(29, 11);
                a.lineTo(29, 26);
                a.lineTo(3, 26);
                a.close();
                c.drawPath(a, p);
                break;
            case "link":
                c.drawArc(2, 10, 19, 23, 75, 210, false, p);
                c.drawArc(12, 10, 30, 23, -100, 205, false, p);
                c.drawLine(10, 16, 22, 16, p);
                break;
            case "screen":
                c.drawRoundRect(3, 5, 29, 22, 3, 3, p);
                c.drawLine(11, 27, 21, 27, p);
                break;
            case "box":
                a.moveTo(16, 3);
                a.lineTo(28, 10);
                a.lineTo(28, 23);
                a.lineTo(16, 29);
                a.lineTo(4, 23);
                a.lineTo(4, 10);
                a.close();
                c.drawPath(a, p);
                c.drawLine(4, 10, 16, 16, p);
                c.drawLine(28, 10, 16, 16, p);
                c.drawLine(16, 16, 16, 28, p);
                break;
            case "grid":
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 4; i++) {
                    int left = 3 + i % 2 * 14, top = 3 + i / 2 * 14;
                    c.drawRoundRect(left, top, left + 11, top + 11, 3, 3, p);
                }
                break;
            case "info":
                c.drawCircle(16, 16, 12, p);
                c.drawLine(16, 15, 16, 22, p);
                c.drawPoint(16, 10, p);
                break;
            case "lock":
                c.drawRoundRect(5, 13, 27, 28, 3, 3, p);
                c.drawArc(10, 3, 22, 23, 180, 180, false, p);
                c.drawLine(16, 19, 16, 22, p);
                break;
            default:
                c.drawRoundRect(2, 7, 30, 25, 7, 7, p);
                c.drawLine(7, 16, 13, 16, p);
                c.drawLine(10, 13, 10, 19, p);
                c.drawPoint(21, 18, p);
                c.drawPoint(25, 14, p);
        }
        c.restore();
    }
}
