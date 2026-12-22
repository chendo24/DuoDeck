package nl.duodeck;
import static nl.duodeck.Catalog.Game;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.io.*;
import java.util.*;

/** All illustrations live in the APK. No artwork URL is ever requested from a feed. */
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
    static Typeface body, bold, black, display, race;
    static Bitmap racer, worlds, tiles, stickers;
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
        race = Typeface.createFromAsset(c.getAssets(), "racing.ttf");
    }
    static Bitmap asset(Context c, String name) {
        try (InputStream in = c.getAssets().open(name)) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException e) {
            return null;
        }
    }
    static void load(Main m) {
        fonts(m);
        if (tiles != null && worlds != null && racer != null)
            return;
        m.async(() -> {
            Bitmap t = asset(m, "covers.png"), r = asset(m, "race.png"), w = asset(m, "worlds.png"),
                   s = asset(m, "stickers.png");
            m.ui.post(() -> {
                tiles = t;
                racer = r;
                worlds = w;
                stickers = s;
                if (Main.live == m) {
                    m.primary.refresh();
                    if (m.dual())
                        m.second.refresh();
                    android.view.View welcome = m.sheets.welcomeArt.get();
                    if (welcome != null)
                        welcome.invalidate();
                }
            });
        });
    }
    static int art(Game g) {
        if (g == null)
            return -1;
        switch (g.art) {
            case "speed":
                return 0;
            case "ruins":
                return 1;
            case "water":
                return 2;
            case "moon":
                return 3;
            case "blocks":
                return 4;
            case "orbit":
                return 9;
            case "isle":
                return 15;
            case "dusk":
                return 14;
        }
        switch (g.title.toLowerCase(Locale.ROOT)) {
            case "pocket dragster":
                return 0;
            case "annalog":
                return 1;
            case "waternet":
                return 2;
            case "grimlight: the hollow bell":
                return 3;
            case "gbatris":
                return 4;
            case "speed kidd":
                return 5;
            case "koro":
                return 6;
            case "dicebits":
                return 7;
            case "2048 - 3ds port":
                return 8;
            case "bullets":
                return 9;
            case "geometry dash 3ds":
                return 10;
            case "halo renewed solitude":
                return 11;
            case "collab doodle":
                return 12;
            case "microcitynds":
                return 13;
            case "terrariads":
                return 14;
            case "derailed!":
                return 15;
        }
        return -1;
    }
    static int accent(Game g) {
        if (g == null)
            return 0xff30b79c;
        int n = art(g);
        return n < 0 ? colors[Math.floorMod(g.key().hashCode(), colors.length)] : colors[n];
    }
    static int mix(int from, int to, float part) {
        return Color.rgb((int) (Color.red(from) * (1 - part) + Color.red(to) * part),
                (int) (Color.green(from) * (1 - part) + Color.green(to) * part),
                (int) (Color.blue(from) * (1 - part) + Color.blue(to) * part));
    }
    static void cell(Canvas c, Bitmap b, int columns, int index, RectF dst, boolean stretch) {
        float cw = b.getWidth() / (float) columns, ch = b.getHeight() / (float) columns;
        int x = index % columns, y = index / columns;
        Rect from = new Rect(
                (int) (cw * x) + 2, (int) (ch * y) + 2, (int) (cw * (x + 1)) - 2, (int) (ch * (y + 1)) - 2);
        if (!stretch) {
            float target = dst.width() / dst.height();
            if (from.width() / (float) from.height() > target) {
                int dx = (int) ((from.width() - target * from.height()) * .70f);
                from.left += dx;
                from.right = from.left + (int) (target * from.height());
            } else
                from.inset(0, (int) ((from.height() - from.width() / target) * .5));
        }
        c.drawBitmap(b, from, dst, bitmapPaint);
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
    static String initials(String title) {
        String[] parts = title.trim().split("[ ._:/-]+");
        StringBuilder letters = new StringBuilder();
        for (String word : parts)
            if (!word.isEmpty() && letters.length() < 2)
                letters.appendCodePoint(word.codePointAt(0));
        if (letters.length() == 1 && title.length() >= 2)
            letters.append(title.substring(1, 2));
        return letters.toString().toUpperCase(Locale.ROOT);
    }
    static int sticker(String title, int fallback) {
        String q = title.toLowerCase(Locale.ROOT);
        switch (q) {
            case "tank!": case "t8nks": case "danm8ku": case "dodge": return 6;
            case "eaty the alien": case "red october v": case "moonwake": return 8;
            case "tick": return 2;
            case "knight": case "cave explorer": case "dvn8": return 4;
            case "fuse": case "br8kout": case "mini lights out": case "pentris": return 7;
            case "ghost escape": case "glitch ghost": case "an evening to die for": return 5;
            case "flutter by": case "into the garlicscape": case "ordinary idle garden": return 9;
            case "chipcross": case "kakuro": case "octo: a chip 8 story": case "wdl": return 3;
            case "mato8": case "snek": case "mr worm": return 11;
            case "mastermind": case "rps": return 0;
            case "octo rancher": case "emberclutch": case "flightrunner": return 13;
            case "pong": case "super pong": return 10;
            default: break;
        }
        if (q.contains("dice") || q.contains("yahtzee") || q.equals("yatzy"))
            return 0;
        if (q.contains("traffic") || q.contains("motocross") || q.contains("kart") || q.contains("park") || q.contains("race") || q.contains("racing"))
            return 1;
        if (q.contains("music") || q.contains("piano") || q.contains("orchestr") || q.contains("rhythm"))
            return 2;
        if (q.contains("word") || q.contains("draw") || q.contains("doodle") || q.contains("tic-tac"))
            return 3;
        if (q.equals("delve") || q.equals("anguna") || q.contains("zelda") || q.contains("quest") || q.contains("sword") || q.contains("dungeon"))
            return 4;
        if (q.contains("love") || q.contains("th06"))
            return 5;
        if (q.contains("missile") || q.contains("lancer") || q.contains("strike") || q.contains("shooter") || q.contains("halo") || q.contains("doom"))
            return q.contains("hive") ? 9 : 6;
        if (q.contains("2048") || q.contains("sokoban") || q.contains("crate") || q.contains("box") || q.contains("block") || q.contains("craft"))
            return 7;
        if (q.contains("mars") || q.contains("gravity") || q.contains("space") || q.contains("star"))
            return 8;
        if (q.contains("bee") || q.contains("hive"))
            return 9;
        if (q.contains("pong"))
            return 10;
        if (q.contains("snake"))
            return 11;
        return new int[] {10, 12, 13, 14, 15}[Math.floorMod(fallback, 5)];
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
        int n = art(g);
        int color = accent(g);
        Path path = new Path();
        path.addRoundRect(dst, radius, radius, Path.Direction.CW);
        c.save();
        c.clipPath(path);
        if (n >= 0 && tiles != null)
            cell(c, tiles, 4, n, dst, true);
        else {
            // Generated locally for unsupplied artwork. Two titles always have independent seeds.
            c.translate(dst.left, dst.top);
            c.scale(dst.width() / 100f, dst.height() / 100f);
            int hash = g == null ? 172 : g.key().hashCode();
            Random rand = new Random(hash);
            int dark = mix(color, NAVY, .55f), light = mix(color, WHITE, .38f);
            c.drawRect(0, 0, 100, 100, gradient(0, 0, 78, 100, light, dark));
            c.save();
            c.rotate(rand.nextInt(90) - 45, 50, 50);
            switch (Math.floorMod(hash, 4)) {
                case 0:
                    for (int i = -20; i < 130; i += 15)
                        c.drawRoundRect(-50, i, 145, i + 6, 3, 3, fill(0x20ffffff));
                    break;
                case 1:
                    for (int i = 0; i < 12; i++) {
                        c.rotate(30, 50, 45);
                        Path ray = new Path();
                        ray.moveTo(50, 45);
                        ray.lineTo(32, -46);
                        ray.lineTo(62, -46);
                        ray.close();
                        c.drawPath(ray, fill(0x28ffffff));
                    }
                    break;
                case 2:
                    for (int j = -30; j < 140; j += 13)
                        for (int i = -30; i < 140; i += 13) c.drawCircle(i, j, 3.8f, fill(0x36ffffff));
                    break;
                default:
                    for (int j = -30; j < 140; j += 16)
                        for (int i = -30; i < 140; i += 16)
                            if (((j + i + 60) / 16) % 2 == 0)
                                c.drawRect(i, j, i + 16, j + 16, fill(0x25ffffff));
            }
            c.restore();
            String title = g == null ? "DuoDeck" : g.title;
            c.save();
            c.rotate(rand.nextInt(19) - 9, 50, 41);
            if (stickers != null)
                cell(c, stickers, 4, sticker(title, hash >> 5), new RectF(14, 3, 86, 75), true);
            else
                text(c, initials(title), 50, 45, 38, 77, WHITE, display, true);
            c.restore();
            spark(c, 13, 23, 6, WHITE);
            spark(c, 86, 57, 5, 0xffffea9a);
            String compact = compactName(g == null ? title : displayTitle(g));
            pill(c, 4, 75, 92, 21, 10, 0xdf17253c);
            float fs = Math.min(14, Math.max(10, 126f / Math.max(1, compact.length())));
            text(c, compact, 50, 85, fs, 81, WHITE, black, true);
        }
        c.restore();
        Paint edge = fill(0x65ffffff);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(dst.width() * .017f);
        c.drawRoundRect(dst, radius, radius, edge);
    }
    // Icon coordinate space is 32 units, independent of display density.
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
