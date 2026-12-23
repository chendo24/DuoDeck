package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.text.*;
import android.view.View;

/** Play Store / Nintendo eShop split hero header rendered on SoloPage's dark atmospheric console band. */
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
            setContentDescription(displayTitle(g) + " · " + Systems.label(g.system) + g.release() + g.locale());
            Media.load(m, g);
            invalidate();
        }
    }
    StaticLayout block(String value, float width, float height, float size, int max,
            int color, Typeface face) {
        TextPaint t = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(color);
        t.setTypeface(face);
        float min = size * .66f;
        StaticLayout layout;
        do {
            t.setTextSize(size);
            layout = StaticLayout.Builder.obtain(value, 0, value.length(), t, Math.max(1, (int) width))
                             .setIncludePad(false)
                             .setMaxLines(max)
                             .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                             .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                             .setEllipsize(TextUtils.TruncateAt.END)
                             .build();
            if (layout.getHeight() <= height
                    && layout.getEllipsisCount(layout.getLineCount() - 1) == 0)
                break;
            size -= 1;
        } while (size >= min);
        return layout;
    }
    void artwork(Canvas c, Game g, RectF area) {
        Bitmap b = Media.get(g);
        RectF image = b == null ? new RectF(area) : fit(b, area);
        RectF frame = new RectF(image);
        frame.inset(-3.5f, -3.5f);
        shadow(c, frame, 12, 3.2f, 0x99000000);
        c.drawRoundRect(frame, 12, 12, fill(0xff141b2b));
        stroke(c, frame, 12, 1.5f, 0x44ffffff);
        Path clip = new Path();
        clip.addRoundRect(image, 9, 9, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawRect(image, gradient(image.left, image.top, image.right, image.bottom,
                mix(0xff101626, accent(g), .36f), mix(0xff090d18, accent(g), .20f)));
        if (b == null) {
            float s = Math.min(image.width(), image.height()) * .62f;
            cartridge(c, g.system, image.centerX(), image.centerY(), s);
        } else
            c.drawBitmap(b, null, image, bitmapPaint);
        c.restore();
    }
    float chipRow(Canvas c, Game g, float startX, float cy, float maxW) {
        BlueRoms.Details d = g.blue == null ? null : g.blue.details;
        String rawScore = g.blue == null ? ""
                : (d != null && !d.score.isEmpty() ? d.score : g.blue.score);
        String score = formatBadgeScore(rawScore);
        String sizeLabel = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
        String region = g.region.equals("—") ? "" : g.region;
        if (score.isEmpty() && sizeLabel.isEmpty() && region.isEmpty())
            return 0;
        float h = 21, x = startX, used = 0;
        if (!score.isEmpty()) {
            float w = Showcase.drawChip(c, score, x, cy, h,
                    0xff3a2a0f, GOLD, 0xfffcd34d, pixel, true);
            x += w + 6;
            used += w + 6;
        }
        if (!sizeLabel.isEmpty() && used + 54 <= maxW) {
            float w = Showcase.drawChip(c, sizeLabel, x, cy, h, 0x26ffffff, 0x44ffffff, WHITE, bold, false);
            x += w + 6;
            used += w + 6;
        }
        if (!region.isEmpty() && used + 44 <= maxW) {
            Showcase.drawChip(c, region, x, cy, h, 0x22ffffff, 0x40ffffff, 0xe6ffffff, bold, false);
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
        if (w < 80 || h < 50)
            return;
        c.scale(dp, dp);

        // Split store hero on dark atmospheric console backdrop
        float artMaxW = Math.min(h - 14, w < 520 ? w * .30f : w * .28f);
        RectF artArea = new RectF(5, 6, 5 + artMaxW, h - 10);
        artwork(c, g, artArea);

        float x = artArea.right + (w < 520 ? 15 : 22);
        float len = Math.max(40, w - x - 4);
        BlueRoms.Details d = g.blue == null ? null : g.blue.details;
        String sys = Systems.label(g.system);
        String src = g.ref != null ? "Mijn TorBox" : g.source;
        String dev = d != null && !d.developer.isEmpty() ? d.developer
                : !g.author.isEmpty() ? g.author
                : d != null && !d.genre.isEmpty() ? d.genre : "";
        boolean hasChips = (g.blue != null && (!g.blue.score.isEmpty() || d != null && !d.score.isEmpty()))
                || g.bytes > 0 || !g.region.equals("—");

        float badgeH = 21;
        StaticLayout title = block(displayTitle(g), len, h * .46f, w < 520 ? 22 : 28, 3, WHITE, display);
        float devH = dev.isEmpty() ? 0 : 18;
        float chipsH = hasChips ? 26 : 0;
        float total = badgeH + 6 + title.getHeight() + devH + (devH > 0 ? 4 : 0) + chipsH;
        float y = Math.max(4, (h - total) / 2);

        // Console pill + translucent source pill
        float bw = Showcase.drawChip(c, sys, x, y + badgeH / 2, badgeH, systemColor(g.system), 0x44ffffff, WHITE, black, false);
        if (!src.isEmpty() && bw + 72 < len)
            Showcase.drawChip(c, src, x + bw + 6, y + badgeH / 2, badgeH - 1, 0x24ffffff, 0x44ffffff, 0xe6ffffff, bold, false);
        y += badgeH + 6;

        // Pixelify Sans bold white title
        c.save();
        c.translate(x, y);
        title.draw(c);
        c.restore();
        y += title.getHeight() + 4;

        // Developer / genre line
        if (!dev.isEmpty()) {
            text(c, dev, x, y + 7, 13, len, 0xffffb4bc, bold, false);
            y += devH + 4;
        }

        // Compact highlights chips (score, size, region)
        if (hasChips)
            chipRow(c, g, x, y + 11, len);
    }
}
