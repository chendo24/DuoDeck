package nl.duodeck;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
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

    static boolean draw(Canvas c, String code, float cx, float cy, float size) {
        Bitmap bmp = get(code);
        if (bmp == null || size <= 0)
            return false;
        float half = size * 0.5f;
        RectF dst = new RectF(cx - half, cy - half, cx + half, cy + half);
        c.drawBitmap(bmp, null, Scene.fit(bmp, dst), Scene.bitmapPaint);
        return true;
    }

    static BitmapDrawable drawable(Context context, String code, int sizePx) {
        Bitmap bmp = get(code);
        if (bmp == null || context == null || sizePx <= 0)
            return null;
        BitmapDrawable d = new BitmapDrawable(context.getResources(), bmp);
        d.setFilterBitmap(true);
        d.setAntiAlias(true);
        d.setBounds(0, 0, sizePx, sizePx);
        return d;
    }
}
