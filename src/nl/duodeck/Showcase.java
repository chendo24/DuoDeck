package nl.duodeck;
import static nl.duodeck.Scene.*;
import static nl.duodeck.Catalog.Game;
import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Showcase {
    static final class HitMap {
        final RectF torbox = new RectF();
        final RectF map = new RectF();
        final RectF cover = new RectF();
        final RectF status = new RectF();
        final RectF fav = new RectF();
        final RectF crumb = new RectF();
        final List<RectF> shotRects = new ArrayList<>();
        final List<String> shotUrls = new ArrayList<>();
        String coverUrl = "";

        void clear() {
            torbox.setEmpty();
            map.setEmpty();
            cover.setEmpty();
            status.setEmpty();
            fav.setEmpty();
            crumb.setEmpty();
            shotRects.clear();
            shotUrls.clear();
            coverUrl = "";
        }
    }

    static String console(String platform) {
        return Systems.label(platform);
    }
    static void backdrop(Canvas c, Game g, float w, float h, boolean slim) {
        int a = accent(g);
        c.drawRect(0, 0, w, h,
                gradient(0, 0, w, h, night ? mix(0xff090c14, a, .12f) : 0xfff3f0e8,
                        night ? mix(0xff0f1524, a, .22f) : mix(0xffe9e4d9, a, .14f)));
        Bitmap amb = Media.ambient(g);
        if (amb != null) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setAlpha(night ? 76 : 44);
            c.drawBitmap(amb, null, fillCrop(amb, new RectF(0, 46, w, h)), p);
            int baseBg = night ? 0xff090c14 : 0xfff3f0e8;
            c.drawRect(0, 46, w, h, gradient(0, 46, w * .68f, 46,
                    (0xe8 << 24) | (baseBg & 0x00ffffff),
                    (0x48 << 24) | (baseBg & 0x00ffffff)));
        } else {
            c.drawCircle(w * .88f, h * .76f, w * .48f,
                    fill(night ? mix(0xff121828, a, .24f) : mix(0xffe6e0d2, a, .20f)));
        }
        c.drawRect(0, 0, w, 46, gradient(0, 0, w, 46,
                night ? 0xff121828 : 0xfffaf8f3,
                night ? 0xff0d1220 : 0xfff2eee5));
        scanlines(c, 0, 2.5f, w, 43.5f, 3f, night ? 0x1a000000 : 0x09000000);
        c.drawRect(0, 45, w, 46, fill(border));
        famicomStripe(c, 0, 0, w, 2.6f);
    }
    static String cleanSummary(Game g, String summary) {
        if (summary == null || summary.isEmpty() || g.blue == null)
            return summary == null ? "" : summary;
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
        draw(c, m, g, w, h, t, slim, null);
    }
    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim, HitMap hits) {
        if (hits != null)
            hits.clear();
        int a = accent(g);
        float x = w * .26f, width = w * .425f;
        float leftEdge = w * .045f;
        // Nintendo-inspired handheld logo pill (red top screen + slate bottom screen + gold LED)
        pill(c, 20, 12, 24, 11, 4, SEA);
        pill(c, 20, 25, 24, 11, 4, night ? 0xff3b4c68 : NAVY);
        pill(c, 24, 15, 14, 4, 2, WHITE);
        c.drawCircle(38, 30.5f, 2, fill(0xffffb020));
        boolean detail = m.store != null && m.store.visible() && m.currentGame != null;
        String where = m.nav.crumb();
        text(c, "DuoDeck   ›   " + where, 52, 24, 15.5f, w * .42f, ink, display, false);
        if (hits != null)
            hits.crumb.set(10, 4, w * .46f, 44);

        // Live tappable telemetry pills in top-right header bar (TorBox + ROM-map + Heart)
        boolean linked = m.vault.has(Vault.ACCOUNT);
        boolean hasRoot = m.prefs.contains("map." + Systems.ROOT);
        float rightEdge = w - (g != null ? 44 : 18);
        String mapTxt = hasRoot ? "✓ ROM-map" : "ROM-map kiezen";
        android.text.TextPaint measureP = new android.text.TextPaint(1);
        measureP.setTypeface(bold);
        measureP.setTextSize(10.8f);
        float mapW = measureP.measureText(mapTxt) + 20;
        float mapLeft = rightEdge - mapW;
        drawChip(c, mapTxt, mapLeft, 24, 22,
                hasRoot ? (night ? 0xff132a22 : 0xffe6f7f0) : (night ? 0xff352812 : 0xfffef3c7),
                hasRoot ? (night ? 0xff1d6b4d : 0xff9de0c5) : (night ? 0xffb45309 : GOLD),
                hasRoot ? OK : (night ? 0xfffcd34d : 0xff92400e), bold, false);
        if (hits != null)
            hits.map.set(mapLeft - 4, 4, rightEdge + 4, 44);

        String tbTxt = linked ? "✓ TorBox" : "TorBox koppelen";
        float tbW = measureP.measureText(tbTxt) + 20;
        float tbLeft = mapLeft - 8 - tbW;
        drawChip(c, tbTxt, tbLeft, 24, 22,
                linked ? (night ? 0xff132a22 : 0xffe6f7f0) : (night ? 0xff221c3a : 0xffede9fe),
                linked ? (night ? 0xff1d6b4d : 0xff9de0c5) : (night ? 0xff6d5bd0 : 0xffc4b5fd),
                linked ? OK : (night ? 0xffc4b5fd : 0xff5b47c5), bold, false);
        if (hits != null)
            hits.torbox.set(tbLeft - 4, 4, mapLeft - 4, 44);

        // Always-tappable plush Heart icon in top-right when viewing a game!
        if (g != null) {
            boolean starred = m.stars.contains(g.key());
            float hx = w - 24, hy = 24;
            if (starred) {
                c.drawCircle(hx, hy, 14, fill(night ? 0xff3b1620 : 0xfffde8ea));
                icon(c, "liked", hx, hy, 19, 0xffe11d48);
            } else {
                c.drawCircle(hx, hy, 14, fill(night ? 0xff1b2438 : 0xffeae4d8));
                icon(c, "heart", hx, hy, 18, soft);
            }
            if (hits != null)
                hits.fav.set(hx - 20, 4, w - 2, 44);
        }

        float boxW = w * .46f;
        Bitmap image = Media.get(g);
        float nx = w * .742f, ny = h * .495f;
        RectF frame = new RectF(nx - boxW / 2, h * .168f, nx + boxW / 2, h * .825f);
        c.save();
        if (image != null) {
            int alpha = Media.alpha(g);
            RectF photo = fit(image, frame);
            frame.set(photo);
            frame.inset(-7, -7);
            shadow(c, frame, 18, 5.5f, night ? 0x88000000 : 0x421c2434);
            c.drawRoundRect(frame, 18, 18, fill(surface));
            stroke(c, frame, 18, 1.4f, night ? 0x38ffffff : border);
            Path clip = new Path();
            clip.addRoundRect(photo, 11, 11, Path.Direction.CW);
            c.clipPath(clip);
            Paint imgP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (alpha < 255)
                imgP.setAlpha(alpha);
            c.drawBitmap(image, null, photo, imgP);
            c.drawRect(photo.left, photo.top, photo.right, photo.top + photo.height() * .18f,
                    gradient(0, photo.top, 0, photo.top + photo.height() * .18f, 0x24ffffff, 0x00ffffff));
            if (hits != null) {
                hits.cover.set(frame);
                if (g != null && g.blue != null && !g.blue.cover.isEmpty())
                    hits.coverUrl = g.blue.cover;
            }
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
                if (hits != null)
                    hits.cover.set(frame);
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
        float cursorY = h * .175f;
        String sys = console(g.system);
        String from =
                detail && m.store.selected != null ? Store.provider(m.store.selected) : Store.provider(g);
        // Tiny console hardware icon beside platform chip when available
        float chipStart = leftEdge;
        if (ConsoleIcons.get(g.system) != null) {
            RectF plate = new RectF(chipStart, cursorY - 12.5f, chipStart + 25f, cursorY + 12.5f);
            c.drawRoundRect(plate, 8, 8, fill(night ? mix(0xff1e273c, a, .25f) : mix(WHITE, a, .10f)));
            stroke(c, plate, 8, 1f, mix(a, WHITE, .25f));
            ConsoleIcons.draw(c, g.system, plate.centerX(), plate.centerY(), 19f);
            chipStart += 30f;
        }
        float badgeW = drawChip(c, sys, chipStart, cursorY, 25, a, 0, WHITE, black, false);
        if (!from.isEmpty() && chipStart + badgeW + 10 < leftEdge + width - 56) {
            drawChip(c, from, chipStart + badgeW + 8, cursorY, 23, surface, border, soft, bold, false);
        }
        cursorY += 22;

        android.text.TextPaint titlePaint = new android.text.TextPaint(1);
        titlePaint.setTypeface(display);
        titlePaint.setColor(ink);
        boolean hasShots = g.blue != null && g.blue.details != null && !g.blue.details.screenshots.isEmpty();
        float tSize = hasShots ? 29 : 34;
        android.text.StaticLayout titleBlock;
        do {
            titlePaint.setTextSize(tSize);
            titleBlock = android.text.StaticLayout.Builder
                                 .obtain(displayTitle(g), 0, displayTitle(g).length(), titlePaint,
                                         Math.max(1, (int) width))
                                 .setIncludePad(false)
                                 .setMaxLines(hasShots ? 2 : 3)
                                 .setEllipsize(android.text.TextUtils.TruncateAt.END)
                                 .build();
            if (titleBlock.getHeight() <= h * (hasShots ? .23f : .34f)
                    && titleBlock.getEllipsisCount(titleBlock.getLineCount() - 1) == 0)
                break;
            tSize -= 2f;
        } while (tSize >= 19f);
        c.save();
        c.translate(leftEdge, cursorY);
        titleBlock.draw(c);
        c.restore();
        cursorY += titleBlock.getHeight() + 10;

        String rawScore = g.blue == null ? ""
                : (g.blue.details != null && !g.blue.details.score.isEmpty()
                        ? g.blue.details.score
                        : g.blue.score);
        String score = formatBadgeScore(rawScore);
        String sizeLabel = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
        String regionLabel = g.region.equals("—") ? "" : g.region;
        float chipX = leftEdge;
        if (!score.isEmpty()) {
            chipX += drawChip(c, score, chipX, cursorY + 10, 23,
                    night ? 0xff3a2c12 : 0xfffef3c7,
                    night ? 0xffb45309 : GOLD,
                    night ? 0xfffcd34d : 0xff92400e, pixel, true) + 7;
        }
        if (!sizeLabel.isEmpty()) {
            chipX += drawChip(c, sizeLabel, chipX, cursorY + 10, 23,
                    button, border, ink, bold, false) + 7;
        }
        if (!regionLabel.isEmpty() && chipX + 54 < leftEdge + width) {
            chipX += drawChip(c, regionLabel, chipX, cursorY + 10, 23,
                    surface, border, soft, bold, false) + 7;
        }
        if (!score.isEmpty() || !sizeLabel.isEmpty() || !regionLabel.isEmpty())
            cursorY += 30;

        Scraper.Match info = Scraper.info(g);
        String by = info.id > 0 ? (info.year.isEmpty() ? "ScreenScraper" : info.year + " · ScreenScraper")
                                : g.author;
        if (from.equalsIgnoreCase(by))
            by = !g.licence.equals("Niet opgegeven") ? g.licence : "";
        String loc = (by + g.locale()).replaceFirst("^\\s*·\\s*", "").trim();
        if (!loc.isEmpty() && cursorY < h * .76f) {
            text(c, loc, leftEdge, cursorY + 7, 13f, width, ink, bold, false);
            cursorY += 20;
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
        if (!summary.isEmpty() && cursorY < h * .76f) {
            android.text.TextPaint sp = new android.text.TextPaint(1);
            sp.setTypeface(body);
            sp.setTextSize(13.2f);
            sp.setColor(soft);
            float limitY = hasShots ? h * .69f : h * .87f;
            int maxH = Math.max(18, (int) (limitY - cursorY));
            int maxLines = Math.max(1, Math.min(hasShots ? 2 : 4, maxH / 16));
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
            cursorY += desc.getHeight() + 8;
        }
        // Tappable live gameplay screenshot preview strip on Duo widescreen
        if (hasShots && cursorY < h * .82f) {
            List<String> shots = g.blue.details.screenshots;
            int showCount = Math.min(3, shots.size());
            float gap = 7f;
            float thumbW = (width - gap * 2f) / 3f;
            float thumbH = Math.min(thumbW * .62f, h * .895f - cursorY);
            if (thumbH >= 28f) {
                for (int si = 0; si < showCount; si++) {
                    String url = shots.get(si);
                    RectF sr = new RectF(leftEdge + si * (thumbW + gap), cursorY,
                            leftEdge + si * (thumbW + gap) + thumbW, cursorY + thumbH);
                    if (hits != null) {
                        hits.shotRects.add(new RectF(sr));
                        hits.shotUrls.add(url);
                    }
                    c.drawRoundRect(sr, 8, 8, fill(night ? 0xff141b2b : 0xffdcd6c8));
                    Bitmap shot = Media.getUrl(url);
                    if (shot != null) {
                        int sAlpha = Media.alphaUrl(url);
                        c.save();
                        Path p = new Path();
                        p.addRoundRect(sr, 9, 9, Path.Direction.CW);
                        c.clipPath(p);
                        Paint sp2 = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                        if (sAlpha < 255)
                            sp2.setAlpha(sAlpha);
                        c.drawBitmap(shot, null, fillCrop(shot, sr), sp2);
                        c.drawRect(sr.left, sr.top, sr.right, sr.top + sr.height() * .24f,
                                gradient(0, sr.top, 0, sr.top + sr.height() * .24f, 0x22ffffff, 0x00ffffff));
                        c.restore();
                        if (sAlpha < 255 && m.primary != null)
                            m.primary.postInvalidateOnAnimation();
                    } else {
                        if (Media.loadingUrl(url))
                            shimmer(c, sr);
                        Media.loadUrl(m, url, () -> {
                            if (m.primary != null) m.primary.invalidate();
                            if (m.second != null) m.second.invalidate();
                        });
                    }
                    stroke(c, sr, 9, 1f, night ? 0x33ffffff : border);
                }
            }
        }
        String file = detail ? m.store.fileLine() : g.file;
        if (file.isEmpty() && g.blue != null && g.blue.details != null && !g.blue.details.files.isEmpty())
            file = g.blue.details.files.size() == 1 ? g.blue.details.files.get(0)
                    : g.blue.details.files.size() + " bestanden · " + g.blue.details.files.get(0);
        if (!file.isEmpty() && (!g.guide || detail))
            text(c, file, leftEdge, h * .935f, 11.5f, width, soft, bold, false);

        // Status pill beneath cover art (also tappable!)
        if (detail && (m.store.selected != null || m.store.saved())) {
            lines(c, m.store.destination(), nx, h * .922f, boxW, h * .109f, 13.5f, 2, ink, black);
            if (hits != null)
                hits.status.set(nx - boxW * .45f, h * .86f, nx + boxW * .45f, h * .98f);
        } else {
            boolean isSaved = m.local.contains(g.key());
            boolean infoOnly = g.guide || (g.blue != null && !BlueRoms.playable(g.system));
            String state = isSaved ? "Op apparaat"
                    : g.guide ? "Titellijst"
                    : infoOnly ? "Alleen info"
                    : linked ? g.status() : "TorBox koppelen";
            int pillBg = isSaved ? OK : infoOnly ? (night ? 0xff252d40 : 0xff3b4a66)
                    : linked ? NAVY : 0xff5b47c5;
            int iconCol = isSaved ? WHITE : infoOnly ? 0xffcbd5e1 : 0xffffb020;
            RectF statusRect = new RectF(nx - 92, h * .915f - 16, nx + 92, h * .915f + 16);
            c.drawRoundRect(statusRect, 14, 14, fill(pillBg));
            if (isSaved)
                icon(c, "check", nx - 72, h * .915f, 15, WHITE);
            else
                icon(c, infoOnly ? "info" : "box", nx - 72, h * .915f, 15, iconCol);
            text(c, state, nx + 10, h * .915f, 12.5f, 140, WHITE, bold, true);
            if (hits != null)
                hits.status.set(statusRect.left - 8, statusRect.top - 6, statusRect.right + 8, statusRect.bottom + 6);
        }
    }

    /** Handles direct touch taps on Duo's 16:9 top screen (Showcase or ContextCard). */
    static boolean handleTap(Main m, HitMap hits, Game g, float ax, float ay) {
        if (m == null || hits == null)
            return false;
        if (!hits.torbox.isEmpty() && hits.torbox.contains(ax, ay)) {
            m.playSfx(SoundEngine.OPEN);
            m.account();
            return true;
        }
        if (!hits.map.isEmpty() && hits.map.contains(ax, ay)) {
            m.playSfx(SoundEngine.OPEN);
            if (!m.prefs.contains("map." + Systems.ROOT))
                m.folderGuide(null);
            else
                m.platforms.home();
            return true;
        }
        if (g != null && !hits.fav.isEmpty() && hits.fav.contains(ax, ay)) {
            Game target = m.store != null && m.store.visible() ? m.store.base : g;
            m.favorite(target);
            if (m.store != null && m.store.visible())
                m.store.show();
            return true;
        }
        for (int i = 0; i < hits.shotRects.size(); i++) {
            if (hits.shotRects.get(i).contains(ax, ay)) {
                m.playSfx(SoundEngine.OPEN);
                List<String> all = g != null && g.blue != null && g.blue.details != null
                        && !g.blue.details.screenshots.isEmpty()
                        ? g.blue.details.screenshots : hits.shotUrls;
                openLightbox(m, all, i, displayTitle(g) + "  ·  Schermafbeeldingen", null);
                return true;
            }
        }
        if (g != null && !hits.cover.isEmpty() && hits.cover.contains(ax, ay)) {
            m.playSfx(SoundEngine.OPEN);
            List<String> gallery = new ArrayList<>();
            if (g.blue != null && g.blue.details != null && !g.blue.details.covers.isEmpty())
                gallery.addAll(g.blue.details.covers);
            else if (hits.coverUrl != null && !hits.coverUrl.isEmpty())
                gallery.add(hits.coverUrl);
            if (g.blue != null && g.blue.details != null && !g.blue.details.screenshots.isEmpty())
                gallery.addAll(g.blue.details.screenshots);
            Bitmap direct = Media.get(g);
            if (!gallery.isEmpty() || direct != null) {
                openLightbox(m, gallery, 0, displayTitle(g), direct);
                return true;
            }
        }
        if (g != null && !hits.status.isEmpty() && hits.status.contains(ax, ay)) {
            m.playSfx(SoundEngine.OPEN);
            if (!m.vault.has(Vault.ACCOUNT))
                m.account();
            else if (m.store != null && m.store.visible())
                m.store.info();
            else
                m.open();
            return true;
        }
        return false;
    }

    /** Crisp full-screen cover & screenshot viewer directly on the top 16:9 screen. */
    static void openLightbox(Main m, List<String> urls, int startIdx, String title, Bitmap fallback) {
        Sheets ui = m.sheets;
        int[] cur = {Math.max(0, Math.min(Math.max(0, urls.size() - 1), startIdx))};
        LinearLayout box = ui.line(true);
        box.setBackgroundColor(0xff090c14);
        box.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));

        LinearLayout top = ui.line(false);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = ui.label(title, display, 16, WHITE);
        heading.setSingleLine(true);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        TextView counter = ui.label(urls.size() > 1 ? (cur[0] + 1) + " / " + urls.size() : "", bold, 13, 0xff94a3b8);
        counter.setPadding(ui.dp(10), 0, 0, 0);
        top.addView(counter, -2, -2);
        box.addView(top, new LinearLayout.LayoutParams(-1, -2));

        ImageView iv = new ImageView(m);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(-1, 0, 1);
        ivLp.topMargin = ui.dp(10);
        ivLp.bottomMargin = ui.dp(10);
        box.addView(iv, ivLp);

        LinearLayout nav = ui.line(false);
        nav.setGravity(Gravity.CENTER);
        TextView prev = ui.label("‹  Vorige", black, 14, WHITE);
        prev.setGravity(Gravity.CENTER);
        prev.setBackground(ui.shape(0xff1e273c, 14, 0xff334155));
        prev.setPadding(ui.dp(18), 0, ui.dp(18), 0);
        TextView close = ui.label("Sluiten", black, 14, WHITE);
        close.setGravity(Gravity.CENTER);
        close.setBackground(ui.shape(SEA, 14, 0));
        close.setPadding(ui.dp(24), 0, ui.dp(24), 0);
        TextView next = ui.label("Volgende  ›", black, 14, WHITE);
        next.setGravity(Gravity.CENTER);
        next.setBackground(ui.shape(0xff1e273c, 14, 0xff334155));
        next.setPadding(ui.dp(18), 0, ui.dp(18), 0);
        if (urls.size() > 1) {
            nav.addView(prev, new LinearLayout.LayoutParams(-2, ui.dp(48)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, ui.dp(48));
            clp.leftMargin = ui.dp(12);
            clp.rightMargin = ui.dp(12);
            nav.addView(close, clp);
            nav.addView(next, new LinearLayout.LayoutParams(-2, ui.dp(48)));
        } else {
            nav.addView(close, new LinearLayout.LayoutParams(-2, ui.dp(48)));
        }
        box.addView(nav, new LinearLayout.LayoutParams(-1, -2));

        Runnable renderImg = () -> {
            if (urls.isEmpty()) {
                if (fallback != null)
                    iv.setImageBitmap(fallback);
                return;
            }
            String u = urls.get(cur[0]);
            counter.setText(urls.size() > 1 ? (cur[0] + 1) + " / " + urls.size() : "");
            Bitmap b = Media.getUrl(u);
            if (b != null)
                iv.setImageBitmap(b);
            else {
                if (cur[0] == 0 && fallback != null)
                    iv.setImageBitmap(fallback);
                Media.loadUrl(m, u, () -> {
                    Bitmap loaded = Media.getUrl(u);
                    if (loaded != null && cur[0] < urls.size() && u.equals(urls.get(cur[0])))
                        iv.setImageBitmap(loaded);
                });
            }
        };

        AlertDialog viewer = new AlertDialog.Builder(m, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
                .setView(box)
                .create();
        prev.setOnClickListener(v -> {
            if (urls.size() > 1) {
                cur[0] = (cur[0] - 1 + urls.size()) % urls.size();
                m.playSfx(SoundEngine.TAB);
                renderImg.run();
            }
        });
        next.setOnClickListener(v -> {
            if (urls.size() > 1) {
                cur[0] = (cur[0] + 1) % urls.size();
                m.playSfx(SoundEngine.TAB);
                renderImg.run();
            }
        });
        close.setOnClickListener(v -> {
            m.playSfx(SoundEngine.BACK);
            viewer.dismiss();
        });
        iv.setOnClickListener(v -> {
            if (urls.size() > 1) {
                cur[0] = (cur[0] + 1) % urls.size();
                m.playSfx(SoundEngine.TAB);
                renderImg.run();
            } else {
                m.playSfx(SoundEngine.BACK);
                viewer.dismiss();
            }
        });
        viewer.setOnKeyListener((dlg, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN)
                return false;
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && urls.size() > 1) {
                prev.performClick();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && urls.size() > 1) {
                next.performClick();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK
                    || keyCode == KeyEvent.KEYCODE_ESCAPE) {
                close.performClick();
                return true;
            }
            return false;
        });
        renderImg.run();
        viewer.show();
        if (viewer.getWindow() != null) {
            viewer.getWindow().setLayout(-1, -1);
            Main.fullscreen(viewer.getWindow());
        }
    }
}
