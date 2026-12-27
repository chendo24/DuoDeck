package nl.duodeck;

import android.graphics.Canvas;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;

import static nl.duodeck.Scene.*;

/**
 * A label under a shelf has room for two short lines. For long names keep both the beginning
 * and the edition at the end. Nothing here changes the catalogue title or the favourite key.
 */
final class ShelfTitle {
    final String first, last;
    final float size;

    private ShelfTitle(String first, String last, float size) {
        this.first = first;
        this.last = last;
        this.size = size;
    }

    static ShelfTitle fit(String title, float width, float max) {
        String s = title.trim().replaceAll("\\s+", " ");
        TextPaint t = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(black);
        float min = Math.max(10.2f, max - 1.8f);
        for (float size = max; size >= min - .01f; size -= .45f) {
            t.setTextSize(size);
            if (t.measureText(s) <= width)
                return new ShelfTitle(s, "", size);
            if (t.measureText(s) > width * 2 + t.measureText(" "))
                continue;
            int best = -1;
            float cost = Float.MAX_VALUE;
            for (int i = s.indexOf(' '); i > 0 && i < s.length() - 1; i = s.indexOf(' ', i + 1)) {
                float a = t.measureText(s, 0, i), b = t.measureText(s, i + 1, s.length());
                if (a > width)
                    break;
                if (b > width)
                    continue;
                float c = Math.abs(a - b) + (a < b ? 2 : 0) - (s.charAt(i - 1) == ':' ? width * .4f : 0);
                if (c < cost) {
                    cost = c;
                    best = i;
                }
            }
            if (best >= 0)
                return new ShelfTitle(s.substring(0, best), s.substring(best + 1), size);
        }
        // Keep the tail readable even for near-identical titles with a long common prefix.
        t.setTextSize(min);
        int n = t.breakText(s, true, width, null);
        int k = s.lastIndexOf(' ', n);
        if (k < n / 2)
            k = n;
        if (k > 0 && k < s.length() && Character.isLowSurrogate(s.charAt(k)))
            k--;
        String head = s.substring(0, k).trim();
        String rest = s.substring(k).trim();
        String tail = TextUtils.ellipsize(rest, t, width, TextUtils.TruncateAt.START).toString();
        if (!tail.equals(rest)) {
            int boundary = rest.length() - tail.length() + 1;
            if (boundary > 0 && boundary <= rest.length() && rest.charAt(boundary - 1) != ' ')
                boundary = rest.indexOf(' ', boundary);
            if (boundary > 0 && boundary < rest.length()) {
                String words = rest.substring(boundary).trim().replaceFirst("^[-–—:]+\\s*", "");
                if (!words.isEmpty() && t.measureText("… " + words) <= width && t.measureText(words) > width * .31f)
                    tail = "… " + words;
            }
        }
        return new ShelfTitle(head, tail, min);
    }

    static final class Cache {
        final LruCache<String, ShelfTitle> built = new LruCache<>(64);
        private float width;
        private Typeface font;
        ShelfTitle get(String name, float w) {
            if (font != black || Math.abs(width - w) > .25f) {
                built.evictAll();
                font = black;
                width = w;
            }
            ShelfTitle result = built.get(name);
            if (result == null) {
                result = fit(name, w, 12.6f);
                built.put(name, result);
            }
            return result;
        }
    }

    void draw(Canvas c, float x, float y, float width, boolean hot) {
        int ink = hot ? Papier.strookTekst : Papier.inkt;
        if (hot)
            Papier.vlak(c, new android.graphics.RectF(x - width / 2 - 1, y - 12, x + width / 2 + 1, y + 12), 4, Papier.strook);
        float gap = Math.min(5.8f, size * .5f);
        text(c, first, x, last.isEmpty() ? y : y - gap, size, width, ink, black, true);
        if (!last.isEmpty())
            text(c, last, x, y + gap, size, width, ink, black, true);
    }
}
