package nl.duodeck;
import static nl.duodeck.Scene.*;
import static nl.duodeck.Catalog.Game;
import android.graphics.*;

final class Showcase {
    static String console(String platform) {
        return Systems.label(platform);
    }
    static void backdrop(Canvas c, Game g, float w, float h, boolean slim) {
        int a = accent(g);
        c.drawRect(0, 0, w, h,
                gradient(0, 0, w, h, night ? mix(0xff090c14, a, .12f) : 0xfff2f4f8,
                        night ? mix(0xff0f1524, a, .22f) : mix(WHITE, a, .12f)));
        c.drawCircle(w * .94f, h * .82f, w * .52f,
                fill(night ? mix(0xff121828, a, .22f) : mix(0xffe9edf5, a, .18f)));
    }
    static String cleanSummary(Game g, String summary) {
        if (summary == null || summary.isEmpty() || g.blue == null)
            return summary == null ? "" : summary;
        // Score and file size are shown as dedicated chips above the text block.
        String stripped = summary.replaceAll("(?i)(?:^|\\s*·\\s*)Score\\s+[0-9]+(?:[.,][0-9])?(?=\\s*·|$)", "")
                                  .replaceAll("^\\s*·\\s*|\\s*·\\s*$", "")
                                  .trim();
        return stripped;
    }
    static float drawChip(Canvas c, String label, float left, float cy, float h, int bg, int strokeCol,
            int textCol, Typeface face, boolean star) {
        android.text.TextPaint tp = new android.text.TextPaint(1);
        tp.setTypeface(face);
        float size = face == pixel ? h * .48f : h * .54f;
        tp.setTextSize(size);
        float tw = tp.measureText(label);
        float iconW = star ? h * .65f : 0;
        float w = tw + h * .85f + iconW;
        RectF r = new RectF(left, cy - h / 2, left + w, cy + h / 2);
        c.drawRoundRect(r, h / 2, h / 2, fill(bg));
        if (strokeCol != 0)
            stroke(c, r, h / 2, 1f, strokeCol);
        if (star)
            starIcon(c, left + h * .52f, cy, h * .28f, GOLD);
        text(c, label, left + h * .42f + iconW + tw / 2, cy, size, tw + 2, textCol, face, true);
        return w;
    }
    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim) {
        int a = accent(g);
        float x = w * .26f, width = w * .425f;
        float leftEdge = w * .045f;
        // Nintendo-inspired handheld logo pill (red top screen + slate bottom screen + gold LED)
        pill(c, 20, 18, 24, 11, 4, SEA);
        pill(c, 20, 31, 24, 11, 4, night ? 0xff3b4c68 : NAVY);
        pill(c, 24, 21, 14, 4, 2, WHITE);
        c.drawCircle(38, 36.5f, 2, fill(0xffffb020));
        boolean detail = m.store != null && m.store.visible() && m.currentGame != null;
        String where = m.nav.crumb();
        text(c, "DuoDeck   ›   " + where, 52, 30, 16, w * .39f, ink, display, false);
        float boxW = w * .47f;
        Bitmap image = Media.get(g);
        float nx = w * .742f, ny = h * .455f;
        RectF frame = new RectF(nx - boxW / 2, h * .095f, nx + boxW / 2, h * .815f);
        c.save();
        if (image != null) {
            RectF photo = fit(image, frame);
            frame.set(photo);
            frame.inset(-8, -8);
            shadow(c, frame, 18, 4.5f, night ? 0x70000000 : 0x381c2434);
            c.drawRoundRect(frame, 18, 18, fill(surface));
            stroke(c, frame, 18, 1.4f, border);
            Path clip = new Path();
            clip.addRoundRect(photo, 10, 10, Path.Direction.CW);
            c.clipPath(clip);
            c.drawBitmap(image, null, photo, bitmapPaint);
        } else {
            shadow(c, frame, 23, 4.5f, night ? 0x60000000 : 0x2c1c2434);
            c.drawRoundRect(frame, 23, 23, fill(surface));
            stroke(c, frame, 23, 1.4f, border);
            if (g == null) {
                icon(c, "pad", nx, ny - 30, 54, tint);
                text(c, "DuoDeck", nx, ny + 22, 24, boxW - 25, ink, display, true);
                text(c, "Je eigen retro-gamewinkel", nx, ny + 52, 13.5f, boxW - 22, soft, bold, true);
            } else {
                cartridge(c, g.system, nx, ny - 18, Math.min(boxW * .48f, h * .38f));
                text(c, "Geen hoes beschikbaar", nx, ny + h * .24f, 13.5f, boxW - 24, soft, bold, true);
            }
        }
        c.restore();
        if (g == null) {
            float cy = h * .23f;
            drawChip(c, "Bibliotheek", x - 52, cy, 26, button, border, ink, black, false);
            lines(c,
                    m.browser.here() && m.browser.loading              ? "Laden…"
                            : m.sources.isEmpty() && !m.browser.here() ? "Welkom!"
                                                                       : "Geen spellen",
                    x, h * .445f, width, h * .25f, 38, 2, ink, display);
            lines(c,
                    m.browser.here() && m.browser.loading ? Systems.label(m.filter)
                            : m.sources.isEmpty()         ? "Voeg je eerste bron toe"
                                                          : "Pas de filters of zoekopdracht aan",
                    x, h * .67f, width, 55, 16.5f, 2, soft, bold);
            return;
        }
        // Dynamic left column flowing tightly with zero dead vertical gaps.
        float cursorY = h * .185f;
        String sys = console(g.system);
        String from =
                detail && m.store.selected != null ? Store.provider(m.store.selected) : Store.provider(g);
        float badgeW = drawChip(c, sys, leftEdge, cursorY, 26, a, 0, WHITE, black, false);
        if (!from.isEmpty() && leftEdge + badgeW + 10 < leftEdge + width - 56) {
            drawChip(c, from, leftEdge + badgeW + 8, cursorY, 24, surface, border, soft, bold, false);
        }
        cursorY += 26;

        // Title block left-aligned cleanly
        android.text.TextPaint titlePaint = new android.text.TextPaint(1);
        titlePaint.setTypeface(display);
        titlePaint.setColor(ink);
        float tSize = 34;
        android.text.StaticLayout titleBlock;
        do {
            titlePaint.setTextSize(tSize);
            titleBlock = android.text.StaticLayout.Builder
                                 .obtain(displayTitle(g), 0, displayTitle(g).length(), titlePaint,
                                         Math.max(1, (int) width))
                                 .setIncludePad(false)
                                 .setMaxLines(3)
                                 .setEllipsize(android.text.TextUtils.TruncateAt.END)
                                 .build();
            if (titleBlock.getHeight() <= h * .34f
                    && titleBlock.getEllipsisCount(titleBlock.getLineCount() - 1) == 0)
                break;
            tSize -= 2f;
        } while (tSize >= 20f);
        c.save();
        c.translate(leftEdge, cursorY);
        titleBlock.draw(c);
        c.restore();
        cursorY += titleBlock.getHeight() + 14;

        // Compact metadata chip row (Score in gold pixel font + file size + region)
        String rawScore = g.blue == null ? ""
                : (g.blue.details != null && !g.blue.details.score.isEmpty()
                        ? g.blue.details.score
                        : g.blue.score);
        String score = formatBadgeScore(rawScore);
        String sizeLabel = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
        String regionLabel = g.region.equals("—") ? "" : g.region;
        float chipX = leftEdge;
        if (!score.isEmpty()) {
            chipX += drawChip(c, score, chipX, cursorY + 11, 24,
                    night ? 0xff3a2c12 : 0xfffef3c7,
                    night ? 0xffb45309 : GOLD,
                    night ? 0xfffcd34d : 0xff92400e, pixel, true) + 8;
        }
        if (!sizeLabel.isEmpty()) {
            chipX += drawChip(c, sizeLabel, chipX, cursorY + 11, 24,
                    button, border, ink, bold, false) + 8;
        }
        if (!regionLabel.isEmpty() && chipX + 54 < leftEdge + width) {
            chipX += drawChip(c, regionLabel, chipX, cursorY + 11, 24,
                    surface, border, soft, bold, false) + 8;
        }
        if (!score.isEmpty() || !sizeLabel.isEmpty() || !regionLabel.isEmpty())
            cursorY += 34;

        Scraper.Match info = Scraper.info(g);
        String by = info.id > 0 ? (info.year.isEmpty() ? "ScreenScraper" : info.year + " · ScreenScraper")
                                : g.author;
        if (from.equalsIgnoreCase(by))
            by = !g.licence.equals("Niet opgegeven") ? g.licence : "";
        String loc = (by + g.locale()).replaceFirst("^\\s*·\\s*", "").trim();
        if (!loc.isEmpty() && cursorY < h * .76f) {
            text(c, loc, leftEdge, cursorY + 8, 13.5f, width, ink, bold, false);
            cursorY += 24;
        }

        String summary = cleanSummary(g, info.text.isEmpty() ? g.description : info.text);
        if (detail && m.option > 0 && m.option < m.store.labels.size()) {
            String[] label = m.store.labels.get(m.option).split("\n", 2);
            if (label.length > 1)
                summary = label[1];
        }
        if (detail && m.option == 0) {
            if (m.store.assigned() && m.job.retry)
                summary = m.job.status;
            else if (!m.store.issue.isEmpty())
                summary = m.store.issue;
            else if (m.store.selected == null)
                summary = m.store.message();
        }
        if (summary.isEmpty() && g.guide)
            summary = "Titellijst van " + g.source + " · "
                    + (Scraper.hasHash(g) ? "Bestandsgegevens bekend" : "Spelgegevens");
        if (!summary.isEmpty() && cursorY < h * .85f) {
            android.text.TextPaint sp = new android.text.TextPaint(1);
            sp.setTypeface(body);
            sp.setTextSize(14);
            sp.setColor(soft);
            int maxH = Math.max(18, (int) (h * .88f - cursorY));
            int maxLines = Math.max(1, Math.min(4, maxH / 18));
            android.text.StaticLayout desc = android.text.StaticLayout.Builder
                                                     .obtain(summary, 0, summary.length(), sp,
                                                             Math.max(1, (int) width))
                                                     .setIncludePad(false)
                                                     .setMaxLines(maxLines)
                                                     .setEllipsize(android.text.TextUtils.TruncateAt.END)
                                                     .build();
            c.save();
            c.translate(leftEdge, cursorY);
            desc.draw(c);
            c.restore();
        }
        String file = detail ? m.store.fileLine() : g.file;
        if (file.isEmpty() && g.blue != null && g.blue.details != null && !g.blue.details.files.isEmpty())
            file = g.blue.details.files.size() == 1 ? g.blue.details.files.get(0)
                    : g.blue.details.files.size() + " bestanden · " + g.blue.details.files.get(0);
        if (!file.isEmpty() && (!g.guide || detail))
            text(c, file, leftEdge, h * .93f, 12, width, soft, bold, false);

        // Status pill beneath cover art
        if (detail && (m.store.selected != null || m.store.saved())) {
            lines(c, m.store.destination(), nx, h * .922f, boxW, h * .109f, 13.5f, 2, ink, black);
        } else {
            boolean isSaved = m.local.contains(g.key());
            boolean infoOnly = g.guide || (g.blue != null && !BlueRoms.playable(g.system));
            String state = isSaved ? "Op apparaat"
                    : g.guide ? "Titellijst"
                    : infoOnly ? "Alleen info"
                    : g.status();
            int pillBg = isSaved ? OK : infoOnly ? (night ? 0xff252d40 : 0xff3b4a66) : NAVY;
            int iconCol = isSaved ? WHITE : infoOnly ? 0xffcbd5e1 : 0xffffb020;
            RectF statusRect = new RectF(nx - 84, h * .915f - 15, nx + 84, h * .915f + 15);
            c.drawRoundRect(statusRect, 15, 15, fill(pillBg));
            if (isSaved)
                icon(c, "check", nx - 64, h * .915f, 15, WHITE);
            else
                icon(c, infoOnly ? "info" : "box", nx - 64, h * .915f, 15, iconCol);
            text(c, state, nx + 10, h * .915f, 13, 132, WHITE, bold, true);
        }
        if (m.stars.contains(g.key()))
            icon(c, "liked", w - 25, 25, 22, 0xffe11d48);
    }
}
