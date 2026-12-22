package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.Locale;

final class Showcase {
    private static void titleLine(Canvas c, String label, float middle, float baseline, float max, float size,
            int top, int low, int ink, Typeface font, boolean outline) {
        Paint p = fill(ink);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(font);
        p.setTextSize(size);
        float w = p.measureText(label);
        if (w > max)
            p.setTextSize(size * max / w);
        float s = p.getTextSize();
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.FILL_AND_STROKE);
        for (int i = 0; i < 4; i++) {
            float stroke = new float[] {.24f, .174f, .145f, .015f}[i] * s;
            p.setStrokeWidth(stroke);
            p.setColor(i == 0 ? WHITE : i == 1 ? 0xff15243e : ink);
            if (i == 3)
                p.setShader(new LinearGradient(
                        0, baseline - .72f * s, 0, baseline, top, low, Shader.TileMode.CLAMP));
            c.drawText(label, middle, baseline + (i == 0 || i == 1 ? s * .077f : 0), p);
        }
    }
    static void logo(Canvas c, Game g, float x, float y, float max, float height) {
        int n = art(g), a = accent(g);
        if (n >= 0 && n <= 4
                && !new String[] {"Pocket Dragster", "Annalog", "Waternet", "Grimlight: The Hollow Bell",
                        "GBAtris"}[n]
                            .equalsIgnoreCase(g.title))
            n = -1;
        c.save();
        c.translate(x, y);
        if (n == 0) {
            c.rotate(-6);
            c.scale(max / 320f, Math.min(max / 320f, height / 142));
            Paint tail = fill(0xff20314a);
            for (int i = 0; i < 3; i++) {
                float k = -48 + 12 * i;
                c.drawRoundRect(-146 + i * 9, k, -85, k + 7, 4, 4, tail);
            }
            titleLine(c, "POCKET", 6, -6, 226, 62, WHITE, 0xff85eff7, 0xff102f50, race, true);
            titleLine(c, "DRAGSTER", 0, 51, 310, 67, 0xfffff696, 0xffff7437, 0xff9b232b, race, true);
            spark(c, 122, -52, 17, 0xffff9d17);
            spark(c, 141, -31, 9, 0xff14b6bf);
        } else if (n > 0 && n <= 4) {
            c.rotate(-4);
            c.scale(max / 320f, Math.min(max / 320f, height / 142));
            String[] names = {"", "Annalog", "Waternet", "GRIMLIGHT", "GBAtris"};
            int[] inks = {0, 0xff006249, 0xff0365bb, 0xff65338f, 0xff3134b8};
            titleLine(c, names[n], 0, 22, 302, 90, n == 1 || n == 3 ? 0xffffeb8f : WHITE,
                    n == 1 || n == 3 ? 0xffff9e28 : mix(a, WHITE, .53f), inks[n], display, true);
            if (n == 3)
                text(c, "THE HOLLOW BELL", 0, 57, 20, 280, inks[n], black, true);
            spark(c, 125, -47, 13, a);
            spark(c, -124, 49, 9, a);
        } else {
            String name = g == null ? "Jouw winkel" : displayTitle(g);
            TextPaint p = new TextPaint(1);
            p.setColor(ink);
            p.setTypeface(display);
            float sz = Math.min(max * .2f, height * .46f);
            p.setTextSize(sz);
            while (p.measureText(name) > max * 1.95f && sz > height * .26f) p.setTextSize(--sz);
            StaticLayout l = StaticLayout.Builder.obtain(name, 0, name.length(), p, (int) max)
                                     .setMaxLines(3)
                                     .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
                                     .setIncludePad(false)
                                     .setEllipsize(TextUtils.TruncateAt.END)
                                     .build();
            c.translate(-max / 2, -l.getHeight() / 2f);
            l.draw(c);
        }
        c.restore();
    }
    static String console(String platform) {
        switch (platform) {
            case "GB":
                return "Game Boy";
            case "GBC":
                return "Game Boy Color";
            case "GBA":
                return "Game Boy Advance";
            case "DS":
                return "Nintendo DS";
            case "3DS":
                return "Nintendo 3DS";
            case "MD":
                return "Mega Drive";
            default:
                return platform;
        }
    }
    static void backdrop(Canvas c, Game g, float w, float h, boolean slim) {
        int n = art(g), color = accent(g);
        int tint = night ? mix(0xff0a1221, color, .095f) : mix(WHITE, color, .085f);
        Bitmap art = n == 0 ? racer : n > 0 && n < 5 ? worlds : null;
        float split = slim ? .50f : .39f;
        if (art != null) {
            float left = slim ? w * .03f : n == 0 ? w * .071f : 0;
            cell(c, art, n == 0 ? 1 : 2, n == 0 ? 0 : n - 1, new RectF(left, 0, w, h), !slim);
        } else {
            c.drawRect(0, 0, w, h, gradient(0, 0, w, h, mix(color, WHITE, .62f), color));
            c.save();
            c.translate(w * .76f, h * .48f);
            for (int k = 0; k < 16; k++) {
                Path ray = new Path();
                ray.moveTo(0, 0);
                ray.lineTo(-45, h * 2);
                ray.lineTo(46, h * 2);
                ray.close();
                c.drawPath(ray, fill(0x20ffffff));
                c.rotate(22.5f);
            }
            c.restore();
            float s = Math.min(h * .60f, w * .37f), x = w * (slim ? .765f : .721f), y = h * .48f;
            if (g == null && tiles != null) {
                float sz = Math.min(w * .274f, h * .505f);
                for (int pos : new int[] {-1, 1, 0}) {
                    float cx = x + pos * sz * .48f, cy = y + (pos == 0 ? -1 : 1) * sz * .075f;
                    c.save();
                    c.rotate(pos * 15, cx, cy);
                    RectF card = new RectF(cx - sz * .5f, cy - sz * .5f, cx + sz * .5f, cy + sz * .5f);
                    shadow(c, card, sz * .2f, sz * .04f, 0x54213159);
                    pill(c, card.left - 4, card.top - 4, sz + 8, sz + 8, sz * .2f + 4, WHITE);
                    cover(c,
                            new Game(pos == -1         ? "Annalog"
                                            : pos == 1 ? "Waternet"
                                                       : "Pocket Dragster",
                                    "GB", ""),
                            card, sz * .2f);
                    c.restore();
                }
            } else {
                c.save();
                c.rotate(9, x, y);
                RectF dst = new RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2);
                shadow(c, dst, s * .21f, s * .043f, 0x54213159);
                pill(c, dst.left - 5, dst.top - 5, s + 10, s + 10, s * .21f + 5, WHITE);
                cover(c, g, dst, s * .21f);
                c.restore();
            }
            spark(c, x - s * .6f, y - s * .45f, s * .09f, WHITE);
            spark(c, x + s * .54f, y + s * .5f, s * .07f, WHITE);
        }
        float e = w * split;
        Path panel = new Path();
        panel.moveTo(0, 0);
        panel.lineTo(e + w * .038f, 0);
        panel.cubicTo(e - w * .08f, h * .20f, e + w * .09f, h * .38f, e, h * .61f);
        panel.cubicTo(e - w * .065f, h * .79f, e + w * .028f, h * .89f, e + w * .055f, h);
        panel.lineTo(0, h);
        panel.close();
        Paint edge = fill(0x55ffffff);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(22);
        c.drawPath(panel, edge);
        edge.setColor(night ? 0xff26364e : 0xeaffffff);
        edge.setStrokeWidth(7);
        c.drawPath(panel, edge);
        c.drawPath(panel, gradient(0, 0, e, h, night ? 0xff101b2c : WHITE, tint));
        c.save();
        c.clipPath(panel);
        Paint dot = fill(night ? mix(0xff26384f, color, .19f) : mix(WHITE, color, .15f));
        for (int j = 0; j < h / 16; j++)
            for (int i = 0; i < e / 16 + 3; i++) {
                if (j < 5 || j > h / 16 - 6 || i < 3 || i > e / 16 - 4)
                    c.drawCircle(8 + i * 16 + 8 * (j % 2), j * 16, 1.3f, dot);
            }
        c.restore();
    }
    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim) {
        int a = accent(g);
        int n = art(g);
        float center = w * (slim ? .25f : .196f), width = w * (slim ? .423f : .333f);
        float factor = Math.min(1.13f, Math.min(w / 560, h / 330));
        float corner = slim ? 15 : 21, header = corner + 14;
        // Two interlocking screen shapes give the store its own mark.
        c.save();
        c.translate(corner, corner);
        c.scale(factor, factor);
        pill(c, 0, 0, 27, 12, 5, 0xff14b49a);
        pill(c, 0, 14, 27, 12, 5, night ? 0xff456180 : NAVY);
        pill(c, 4, 4, 14, 4, 2, WHITE);
        c.drawCircle(20.5f, 20, 2.4f, fill(0xffffb947));
        text(c, "DuoDeck", 34, 13, 22, 105, ink, display, false);
        c.restore();
        float ht = 26 * factor,
              tagW = Math.min(width, (g == null ? 110 : console(g.system).length() * 7.2f + 44) * factor);
        float ty = h * (slim ? .218f : .212f);
        String tag = g == null ? "Gamewinkel" : console(g.system);
        pill(c, center - tagW / 2, ty - ht / 2, tagW, ht, ht, mix(night ? 0xff23354c : WHITE, a, .17f));
        icon(c, "pad", center - tagW / 2 + 15 * factor, ty, 16 * factor, mix(a, ink, night ? .80f : .55f));
        text(c, tag, center + 9 * factor, ty, 12.5f * factor, tagW - 27 * factor,
                mix(a, ink, night ? .88f : .66f), black, true);
        c.save();
        float zoom = .952f + .048f * t;
        c.scale(zoom, zoom, center, h * .445f);
        logo(c, g, center, h * .445f, width, h * .325f);
        c.restore();
        if (g != null) {
            text(c, g.author.isEmpty() ? g.source : g.author, center, h * .67f, 14 * factor, width, ink, bold,
                    true);
            String meta = g.source + g.release();
            if (g.author.isEmpty())
                meta = g.status();
            text(c, meta, center, h * .725f, 12 * factor, width, soft, body, true);
        } else
            text(c, m.sources.isEmpty() ? "Kies je eerste bron" : "Geen selectie", center, h * .676f,
                    15 * factor, width, ink, bold, true);
        float bh = 39 * factor, bw = Math.min(width, 159 * factor), by = h * .874f;
        pill(c, center - bw / 2, by - bh / 2 + 3, bw, bh, bh, 0xff0a695c);
        pill(c, center - bw / 2, by - bh / 2, bw, bh, bh, 0xff008977);
        c.drawCircle(center - bw / 2 + bh * .52f, by, bh * .31f, fill(WHITE));
        text(c, "A", center - bw / 2 + bh * .52f, by, bh * .39f, bh, SEA, black, true);
        text(c, g == null ? (m.sources.isEmpty() ? "Bron kiezen" : "Zoeken") : "Bekijk spel",
                center + bh * .32f, by, 15 * factor, bw - bh * 1.2f, WHITE, black, true);
        if (g != null) {
            boolean star = m.stars.contains(g.key());
            float fw = 57 * factor, fh = 30 * factor, fx = w - corner - fw;
            pill(c, fx, header - fh / 2, fw, fh, fh, 0xe6222c44);
            c.drawCircle(fx + 15 * factor, header, 9 * factor, fill(0xfffdfdff));
            text(c, "Y", fx + 15 * factor, header, 12 * factor, 20, NAVY, black, true);
            icon(c, star ? "liked" : "heart", fx + 38 * factor, header, 18 * factor,
                    star ? 0xffff8d98 : WHITE);
            String state = m.job != null        ? m.job.status
                    : m.local.contains(g.key()) ? "Op apparaat"
                    : g.offline                 ? "Offline info"
                    : g.ref != null             ? "Mijn TorBox"
                    : g.available()             ? "Via TorBox"
                                                : "Alleen info";
            float sw = Math.min(w * .38f, (state.length() * 6.7f + 35) * factor);
            pill(c, w - sw - corner, h - 28 * factor - corner, sw, 28 * factor, 22, 0xe0222c44);
            icon(c, "box", w - sw - corner + 15 * factor, h - 14 * factor - corner, 15 * factor, 0xff70f4ce);
            text(c, state, w - sw / 2 - corner + 9 * factor, h - 14 * factor - corner, 12 * factor,
                    sw - 29 * factor, WHITE, bold, true);
        }
    }
}
