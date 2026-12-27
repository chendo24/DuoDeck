package nl.duodeck;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.*;
import android.util.LruCache;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Lazy-cached open-source retro console & controller icon loader (`assets/systems/<CODE>.png`).
 * Attribution: CC-BY-4.0 (KyleBing/retro-game-console-icons + libretro/retroarch-assets).
 */
final class ConsoleIcons {
    private static AssetManager assets;
    private static final LruCache<String, Bitmap> cache = new LruCache<>(128);
    private static final Set<String> missing = Collections.synchronizedSet(new HashSet<>());

    static void init(Context context) {
        if (context != null)
            assets = context.getApplicationContext().getAssets();
    }

    /** They are read from the app again when they are needed. */
    static void ruimOp() {
        cache.evictAll();
    }

    static Bitmap get(String rawCode) {
        if (assets == null && Main.live != null)
            assets = Main.live.getApplicationContext().getAssets();
        if (assets == null || rawCode == null || rawCode.isEmpty())
            return null;
        String code = Systems.canonical(rawCode);
        if (code == null)
            code = rawCode;
        Bitmap cached = cache.get(code);
        if (cached != null)
            return cached;
        if (missing.contains(code))
            return null;
        if ("Model2".equals(code) || "Model3".equals(code) || "BBCMicro".equals(code)) {
            Bitmap drawn = systemStamp(code);
            cache.put(code, drawn);
            return drawn;
        }
        try (InputStream in = assets.open("systems/" + code + ".png")) {
            byte[] data = Net.read(in, 256 * 1024);
            Bitmap bmp = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (bmp != null) {
                cache.put(code, bmp);
                return bmp;
            }
        } catch (Exception ignored) {
        }
        missing.add(code);
        return null;
    }

    /** DuoShop's own tiny keyboard and cabinet stamps. Painted once, without a network or font. */
    private static Bitmap systemStamp(String code) {
        Bitmap icon = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(icon);
        Paint p = new Paint();
        int ink = 0xff161a32, rim = 0xff71819a, ivory = 0xfff8edd3, cyan = 0xff68ddf0;
        if ("BBCMicro".equals(code)) {
            p.setColor(ink);
            c.drawRect(1, 8, 31, 25, p);
            c.drawRect(2, 7, 30, 26, p);
            p.setColor(ivory);
            c.drawRect(2, 9, 30, 24, p);
            c.drawRect(3, 8, 29, 25, p);
            p.setColor(ink);
            c.drawRect(4, 10, 28, 22, p);
            p.setColor(0xfff25139);
            c.drawRect(5, 11, 25, 13, p);
            p.setColor(0xffc3c0bd);
            for (int y = 14; y < 20; y += 2)
                for (int x = 5; x < 27; x += 3)
                    c.drawRect(x, y, x + 2, y + 1, p);
            c.drawRect(10, 20, 22, 21, p);
            p.setColor(0xffeca028);
            c.drawRect(26, 11, 27, 12, p);
        } else {
            boolean two = "Model2".equals(code);
            int color = two ? 0xff2494ed : 0xffff704f;
            p.setColor(ink);
            c.drawRect(6, 1, 26, 31, p);
            c.drawRect(5, 2, 27, 7, p);
            c.drawRect(4, 17, 28, 22, p);
            p.setColor(color);
            c.drawRect(7, 2, 25, 6, p);
            c.drawRect(7, 22, 25, 29, p);
            p.setColor(ivory);
            c.drawRect(9, 3, 18, 5, p);
            c.drawRect(20, 3, 23, 5, p);
            c.drawRect(5, 18, 27, 21, p);
            p.setColor(rim);
            c.drawRect(8, 7, 24, 16, p);
            c.drawRect(6, 20, 26, 21, p);
            p.setColor(ink);
            c.drawRect(9, 8, 23, 16, p);
            c.drawRect(12, 23, 20, 29, p);
            c.drawRect(10, 16, 11, 19, p);
            p.setColor(cyan);
            c.drawRect(10, 9, 22, 15, p);
            p.setColor(ink);
            c.drawRect(14, 9, 18, 10, p);
            c.drawRect(17, 10, 18, 14, p);
            c.drawRect(14, 11, 18, 12, p);
            c.drawRect(14, 14, 18, 15, p);
            if (two) {
                c.drawRect(14, 12, 15, 14, p);
                p.setColor(cyan);
                c.drawRect(17, 12, 18, 14, p);
            }
            p.setColor(0xffffb629);
            c.drawRect(9, 15, 12, 17, p);
            c.drawRect(14, 24, 15, 26, p);
            for (int i = 0; i < (two ? 2 : 3); i++)
                c.drawRect(16 + i * 3, 17, 18 + i * 3, 19, p);
        }
        return icon;
    }

    static boolean draw(Canvas c, String code, float cx, float cy, float size) {
        Bitmap bmp = get(code);
        if (bmp == null || size <= 0)
            return false;
        float half = size * 0.5f;
        RectF dst = new RectF(cx - half, cy - half, cx + half, cy + half);
        c.drawBitmap(bmp, null, Scene.fit(bmp, dst), Scene.bitmapPaint);
        return true;
    }
}
