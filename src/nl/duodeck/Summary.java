package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.text.*;
import android.view.View;

/** A single responsive game heading, directly above the file and its actions. */
final class Summary extends View {
    final Main m;
    Summary(Main owner) {
        super(owner);
        m = owner;
        setAccessibilityHeading(true);
        update();
    }
    void update() {
        Game g = m.currentGame;
        if (g != null) {
            setContentDescription(displayTitle(g) + " · " + Systems.label(g.system) + g.release() + g.locale()
                    + " · " + description(g));
            Media.load(m, g);
            invalidate();
        }
    }
    String description(Game g) {
        Scraper.Match info = Scraper.info(g);
        String raw = (info.text.isEmpty() ? g.description : info.text).trim().replace('\n', ' ');
        return Showcase.cleanSummary(g, raw);
    }
    StaticLayout block(String value, float width, float height, float size, int max,
            int color, Typeface face, boolean center) {
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(color);
        t.setTypeface(face);
        float min = size * .72f;
        StaticLayout layout;
        do {
            t.setTextSize(size);
            layout = StaticLayout.Builder.obtain(value, 0, value.length(), t, Math.max(1, (int) width))
                             .setIncludePad(false)
                             .setMaxLines(max)
                             .setAlignment(center ? Layout.Alignment.ALIGN_CENTER : Layout.Alignment.ALIGN_NORMAL)
                             .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                             .setEllipsize(TextUtils.TruncateAt.END)
                             .build();
            if (layout.getHeight() <= height && (face == body
                    || layout.getEllipsisCount(layout.getLineCount() - 1) == 0))
                break;
            size -= 1;
        } while (size >= min);
        return layout;
    }
    void artwork(Canvas c, Game g, RectF area) {
        Bitmap b = Media.get(g);
        RectF image = b == null ? new RectF(area) : fit(b, area);
        RectF frame = new RectF(image);
        frame.inset(-6, -6);
        shadow(c, frame, 17, 3.0f, night ? 0x65000000 : 0x2c1c2434);
        c.drawRoundRect(frame, 17, 17, fill(surface));
        stroke(c, frame, 17, 1.3f, border);
        Path clip = new Path();
        clip.addRoundRect(image, 12, 12, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawRect(image, gradient(image.left, image.top, image.right, image.bottom,
                mix(surface, accent(g), night ? .20f : .14f),
                mix(panel, accent(g), night ? .16f : .10f)));
        if (b == null) {
            float s = Math.min(image.width(), image.height()) * .62f;
            cartridge(c, g.system, image.centerX(), image.centerY(), s);
        } else
            c.drawBitmap(b, null, image, bitmapPaint);
        c.restore();
    }
    float chipRow(Canvas c, Game g, float centerX, float startX, float cy, float maxW, boolean center) {
        String rawScore = g.blue == null ? ""
                : (g.blue.details != null && !g.blue.details.score.isEmpty()
                        ? g.blue.details.score
                        : g.blue.score);
        String score = formatBadgeScore(rawScore);
        String sizeLabel = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
        if (score.isEmpty() && sizeLabel.isEmpty())
            return 0;
        float h = 23;
        TextPaint tp = new TextPaint(1);
        tp.setTypeface(pixel);
        tp.setTextSize(h * .48f);
        float scoreW = score.isEmpty() ? 0 : tp.measureText(score) + h * 1.50f;
        tp.setTypeface(bold);
        tp.setTextSize(h * .54f);
        float sizeW = sizeLabel.isEmpty() ? 0 : tp.measureText(sizeLabel) + h * .85f;
        float total = scoreW + sizeW + (scoreW > 0 && sizeW > 0 ? 7 : 0);
        if (total > maxW)
            return 0;
        float x = center ? centerX - total / 2 : startX;
        if (!score.isEmpty()) {
            x += Showcase.drawChip(c, score, x, cy, h,
                    night ? 0xff3a2c12 : 0xfffef3c7,
                    night ? 0xffb45309 : GOLD,
                    night ? 0xfffcd34d : 0xff92400e, pixel, true) + 7;
        }
        if (!sizeLabel.isEmpty()) {
            Showcase.drawChip(c, sizeLabel, x, cy, h, button, border, ink, bold, false);
        }
        return h;
    }
    @Override
    public void onDraw(Canvas c) {
        Game g = m.currentGame;
        if (g == null)
            return;
        float dp = m.getResources().getDisplayMetrics().density;
        float w = getWidth() / dp, h = getHeight() / dp;
        if (w < 40 || h < 30)
            return;
        float scale = Math.min(1.25f, Math.min(w / 610, h / 173));
        boolean stack = h >= 232 && (w < 535 || w < h * 1.35f);
        if (stack)
            scale = Math.min(1.13f, Math.min(w / 340, h / 302));
        scale = Math.max(.68f, scale);
        c.scale(dp * scale, dp * scale);
        w /= scale;
        h /= scale;
        float x = 0, y = 0;
        if (stack) {
            float picture = Math.max(76, h * .42f - 14);
            artwork(c, g, new RectF(7, 10, w - 7, picture + 10));
            y = picture + 20;
        } else if (w >= 390 && h >= 90) {
            Bitmap b = Media.get(g);
            float natural = b == null ? 1 : (float) b.getWidth() / b.getHeight();
            float frame = Math.min(w * .345f, Math.max(.76f, natural) * (h - 32));
            artwork(c, g, new RectF(8, 10, 8 + frame, h - 22));
            x = frame + 40;
        }
        float length = w - x - 6;
        float free = h - y - 8;
        String sys = Systems.label(g.system);
        String summary = description(g);
        int limit = free >= 124 ? 2 : 1;
        StaticLayout name = block(displayTitle(g), length, free * .42f, stack ? 28 : 34,
                limit, ink, display, stack);
        boolean hasChips = (g.blue != null && (!g.blue.score.isEmpty() || g.blue.details != null && !g.blue.details.score.isEmpty()))
                || g.bytes > 0;
        float badgeRow = 25;
        float chipsH = hasChips ? 29 : 0;
        float room = free - badgeRow - name.getHeight() - chipsH - 10;
        int lines = Math.min(3, (int) Math.floor(room / 15.5f));
        StaticLayout copy = summary.isEmpty() || lines < 1 ? null
                : block(summary, length, room, 14f, lines, soft, body, stack);
        float group = badgeRow + name.getHeight() + chipsH + (copy == null ? 0 : 6 + copy.getHeight());
        y = Math.max(y, y + (free - group) / 2 - 2);
        // Colored console pill
        TextPaint tp = new TextPaint(1);
        tp.setTypeface(black);
        tp.setTextSize(12);
        float pillW = Math.min(length, tp.measureText(sys) + 22);
        float pillX = stack ? w / 2 - pillW / 2 : x;
        RectF sysRect = new RectF(pillX, y, pillX + pillW, y + 21);
        c.drawRoundRect(sysRect, 11, 11, fill(systemColor(g.system)));
        text(c, sys, sysRect.centerX(), sysRect.centerY(), 11.8f, pillW - 10, WHITE, black, true);
        c.save();
        c.translate(x, y + badgeRow);
        name.draw(c);
        c.restore();
        float afterTitle = y + badgeRow + name.getHeight() + 6;
        if (hasChips) {
            float drawn = chipRow(c, g, w / 2, x, afterTitle + 11, length, stack);
            if (drawn > 0)
                afterTitle += drawn + 6;
        }
        if (copy != null) {
            c.save();
            c.translate(x, afterTitle);
            copy.draw(c);
            c.restore();
        }
    }
}
