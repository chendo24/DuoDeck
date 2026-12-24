package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.text.*;
import android.view.View;

/** Play Store / Nintendo eShop split hero header rendered on SoloPage's dark atmospheric console band. */
final class Summary extends View {
    final Main m;
    final RectF lastArtRect = new RectF();
    Summary(Main owner) {
        super(owner);
        m = owner;
        setAccessibilityHeading(true);
        setFocusable(false);
        setSoundEffectsEnabled(false);
        setOnClickListener(v -> {
            Game g = m.currentGame;
            if (g == null)
                return;
            // Fallback lightbox trigger ONLY when StoreDetail has no screenshot/cover carousel below!
            BlueRoms.Details d = g.blue == null ? null : g.blue.details;
            boolean hasCarousel = d != null && (!d.screenshots.isEmpty() || d.covers.size() > 1);
            if (!hasCarousel)
                MediaLightbox.openForGame(m, g, null);
        });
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
        float min = Math.max(11f, size * .54f);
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
        int alpha = b == null ? 255 : Media.alpha(g);
        boolean loading = b == null && Media.loading(g);
        RectF image = b == null ? new RectF(area) : fit(b, area);
        RectF frame = new RectF(image);
        frame.inset(-3f, -3f);
        shadow(c, frame, 12, 4f, 0xb0000000);
        c.drawRoundRect(frame, 12, 12, fill(0xff141b2b));
        Path clip = new Path();
        clip.addRoundRect(image, 9.5f, 9.5f, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        if (b == null) {
            drawArt(c, null, null, g.system, image, .06f, 255, loading, false);
        } else {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (alpha < 255)
                p.setAlpha(alpha);
            c.drawBitmap(b, null, image, p);
            // Subtle glossy top highlight across box art
            c.drawRect(image.left, image.top, image.right, image.top + image.height() * .20f,
                    gradient(0, image.top, 0, image.top + image.height() * .20f, 0x28ffffff, 0x00ffffff));
        }
        c.restore();
        stroke(c, frame, 12, 1.3f, 0x58ffffff);
        if (Motion.enabled() && (alpha < 255 || loading))
            postInvalidateOnAnimation();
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

        // Split store hero on dark atmospheric console backdrop (clean breathing room above the 3dp Famicom stripe)
        float safeH = Math.max(50f, h - 5f);
        float artMaxW = Math.min(safeH - 12, w < 520 ? w * .30f : w * .28f);
        RectF artArea = new RectF(5, 5, 5 + artMaxW, safeH - 8);
        lastArtRect.set(artArea);
        artwork(c, g, artArea);

        float x = artArea.right + (w < 520 ? 15 : 22);
        float len = Math.max(40, w - x - 4);
        BlueRoms.Details d = g.blue == null ? null : g.blue.details;
        String sys = Systems.label(g.system);
        String src = g.ref != null ? "Mijn TorBox" : g.source;
        String dev = d != null && !d.developer.isEmpty() ? d.developer
                : !g.author.isEmpty() ? g.author
                : d != null && !d.genre.isEmpty() ? d.genre : "";

        boolean tightHero = safeH < 114f;
        float badgeH = tightHero ? 18f : 21f;
        float gap = tightHero ? 4f : 6f;
        float devH = dev.isEmpty() ? 0 : (tightHero ? 15f : 18f);
        float maxTitleH = Math.max(18f, safeH - badgeH - gap - (devH > 0 ? gap + devH : 0) - 2f);
        StaticLayout title = block(displayTitle(g), len,
                Math.min(safeH * (tightHero ? .44f : .56f), maxTitleH),
                tightHero ? 19f : (w < 520 ? 23 : 29),
                tightHero ? 2 : 3, WHITE, display);
        if (devH > 0 && badgeH + gap + title.getHeight() + gap + devH > safeH) {
            dev = "";
            devH = 0;
        }
        float total = badgeH + gap + title.getHeight() + (devH > 0 ? gap + devH : 0);
        float y = Math.max(2, (safeH - total) / 2);

        // Console pill + translucent source pill (strictly bounded within hero text column)
        float maxSysW = src.isEmpty() ? len : Math.max(len * .56f, len - 82f);
        float bw = Showcase.drawChip(c, sys, x, y + badgeH / 2, badgeH, maxSysW, systemColor(g.system), 0x44ffffff, WHITE, black, false);
        float srcLeft = x + bw + 6;
        float srcMax = len - bw - 6;
        if (!src.isEmpty() && srcMax >= 54f)
            Showcase.drawChip(c, src, srcLeft, y + badgeH / 2, badgeH - 1, srcMax, 0x24ffffff, 0x44ffffff, 0xe6ffffff, bold, false);
        y += badgeH + gap;

        // Pixelify Sans bold white title
        c.save();
        c.translate(x, y);
        title.draw(c);
        c.restore();
        y += title.getHeight() + gap;

        // Developer / genre line (Score, Region, Year & Format appear ONCE in StoreDetail highlights below!)
        if (!dev.isEmpty())
            text(c, dev, x, y + devH * .44f, tightHero ? 11.5f : 13, len, 0xffffb4bc, bold, false);
    }
}
