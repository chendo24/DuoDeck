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
        final RectF download = new RectF();
        final RectF topStatus = new RectF();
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
            download.setEmpty();
            topStatus.setEmpty();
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
        return drawChip(c, label, left, cy, h, Float.MAX_VALUE, bg, strokeCol, textCol, face, star);
    }
    static float drawChip(Canvas c, String label, float left, float cy, float h, float maxW, int bg, int strokeCol,
            int textCol, Typeface face, boolean star) {
        android.text.TextPaint tp = new android.text.TextPaint(1);
        tp.setTypeface(face);
        float size = face == pixel ? h * .48f : h * .54f;
        tp.setTextSize(size);
        float tw = tp.measureText(label);
        float iconW = star ? h * .65f : 0;
        float measuredW = tw + h * .85f + iconW;
        float w = maxW < measuredW ? Math.max(h, maxW) : measuredW;
        float maxTextW = Math.max(6f, w - h * .85f - iconW);
        RectF r = new RectF(left, cy - h / 2, left + w, cy + h / 2);
        c.drawRoundRect(r, h / 2, h / 2, fill(bg));
        if (strokeCol != 0)
            stroke(c, r, h / 2, 1f, strokeCol);
        if (star)
            starIcon(c, left + h * .52f, cy, h * .28f, GOLD);
        text(c, label, left + h * .42f + iconW + maxTextW / 2f, cy, size, maxTextW + 2f, textCol, face, true);
        return w;
    }
    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim) {
        draw(c, m, g, w, h, t, slim, null);
    }
    /**
     * Unified top header bar shared across EVERY Duo top screen (Home, Store, Systemen, Instellingen,
     * Bronnen, Downloads): DuoShop shopping bag logo + breadcrumb on left, missing-setup action chips
     * OR subtle free-storage readout + optional favorite heart on right.
     */
    static void drawTopBar(Canvas c, Main m, float w, String section, Game g, HitMap hits) {
        boolean cloudLinked = DownloadMethod.hasAnyCloud(m.vault);
        String dlMethod = DownloadMethod.current(m.prefs);
        boolean needCloudChip = !cloudLinked && !DownloadMethod.AUTO.equals(dlMethod)
                && !DownloadMethod.DIRECT.equals(dlMethod);
        boolean hasRoot = m.prefs.contains("map." + Systems.ROOT);
        boolean showFavKey = g != null && (m.controls.pad || m.dual());
        float rightEdge = w - (g == null ? 16 : showFavKey ? 68 : 44);
        android.text.TextPaint measureP = new android.text.TextPaint(1);
        measureP.setTypeface(bold);
        measureP.setTextSize(10.8f);

        // Show setup chips ONLY when actually needed (never nag for TorBox when Direct/Auto works out of the box!)
        if (!hasRoot) {
            String mapTxt = "ROM-map kiezen";
            float mapW = measureP.measureText(mapTxt) + 20;
            float mapLeft = rightEdge - mapW;
            drawChip(c, mapTxt, mapLeft, 24, 22,
                    night ? 0xff352812 : 0xfffef3c7,
                    night ? 0xffb45309 : GOLD,
                    night ? 0xfffcd34d : 0xff92400e, bold, false);
            if (hits != null)
                hits.map.set(mapLeft - 4, 4, rightEdge + 4, 44);
            rightEdge = mapLeft - 8;
        }
        if (needCloudChip) {
            String tbTxt = DownloadMethod.shortBadge(dlMethod) + " koppelen";
            float tbW = measureP.measureText(tbTxt) + 20;
            float tbLeft = rightEdge - tbW;
            drawChip(c, tbTxt, tbLeft, 24, 22,
                    night ? 0xff221c3a : 0xffede9fe,
                    night ? 0xff6d5bd0 : 0xffc4b5fd,
                    night ? 0xffc4b5fd : 0xff5b47c5, bold, false);
            if (hits != null)
                hits.torbox.set(tbLeft - 4, 4, rightEdge + 4, 44);
            rightEdge = tbLeft - 8;
        }
        // When setup is ready, show calm, genuinely helpful free storage space on the ROM device!
        if (!needCloudChip && hasRoot) {
            String free = m.freeSpaceLabel();
            if (!free.isEmpty()) {
                float fw = measureP.measureText(free) + 20;
                float fl = rightEdge - fw;
                drawChip(c, free, fl, 24, 21,
                        night ? 0xff162034 : button,
                        border, soft, bold, false);
                if (hits != null)
                    hits.map.set(fl - 4, 4, rightEdge + 4, 44);
                rightEdge = fl - 8;
            }
        }
        // Live Download Progress Pill right in the TOP SCREEN header bar beside free storage —
        // keeps ALL bottom-screen Filter / Raster-Rij / Search controls 100% visible at all times!
        boolean showDlPill = m.hasActiveDownload() && !"Downloads".equals(section);
        if (showDlPill) {
            BackgroundRunner.Active bg = BackgroundRunner.active;
            Transfer.Task tk = Transfer.current;
            int pct = bg != null ? bg.progress : tk != null ? tk.progress : 0;
            boolean indet = bg != null
                    ? (bg.progress <= 0 && !"Downloaden".equals(bg.phase) && !"Uitpakken".equals(bg.phase) && !"Opslaan".equals(bg.phase))
                    : (tk == null);
            String phase = bg != null ? bg.phase : tk != null ? tk.phase : (m.job != null ? m.job.status : "Downloaden");
            String dlTitle = bg != null ? bg.entry.title : tk != null ? tk.displayLabel() : (m.job != null ? m.job.title : "Download");
            int qn = DownloadQueue.pendingCount(m, bg != null ? bg.entry.id : null);
            String pctStr = !indet ? " " + pct + "%" : "";
            String labelTxt = phase + pctStr + " · " + dlTitle + (qn > 0 ? " (+" + qn + ")" : "");
            float maxPill = Math.min(206f, rightEdge - 196f);
            if (maxPill >= 112f) {
                float pillW = maxPill;
                float dlLeft = rightEdge - pillW;
                RectF dlBox = new RectF(dlLeft, 8.5f, rightEdge, 39.5f);
                c.drawRoundRect(dlBox, 11f, 11f, fill(night ? 0xff2b161c : 0xfffff1f2));
                stroke(c, dlBox, 11f, 1.15f, night ? 0xffa82032 : SEA);
                icon(c, "download", dlLeft + 13.5f, 21f, 13.5f, tint);
                text(c, labelTxt, dlLeft + 24f, 19.5f, 10.2f, pillW - 32f, ink, black, false);
                // Smooth embedded progress bar along the bottom edge of the top-bar pill
                float trackL = dlLeft + 10f, trackW = pillW - 20f, trackY = 31.5f;
                pill(c, trackL, trackY, trackW, 3.2f, 1.6f, night ? 0xff3b232a : 0xfff5d0d5);
                if (indet) {
                    float cyc = Motion.enabled() ? ((android.os.SystemClock.uptimeMillis() % 1300L) / 1300f) : 0.35f;
                    float pos = (float) (0.5 - 0.5 * Math.cos(cyc * Math.PI));
                    float seg = trackW * 0.35f;
                    pill(c, trackL + pos * (trackW - seg), trackY, seg, 3.2f, 1.6f, SEA);
                    if (Motion.enabled())
                        m.invalidateTop(true);
                } else {
                    pill(c, trackL, trackY, Math.max(6f, trackW * Math.max(2, pct) / 100f), 3.2f, 1.6f, SEA);
                }
                if (hits != null)
                    hits.download.set(dlLeft - 4, 4, rightEdge + 4, 44);
                rightEdge = dlLeft - 10f;
            }
        } else {
            // Compact non-blocking status pill right beside free storage for catalog loading, errors, or toasts —
            // keeps ALL bottom-screen Search / Raster-Rij / Filter buttons 100% visible & clickable!
            String topMsg = m.banner();
            if (!topMsg.isEmpty() && !topMsg.startsWith("↓")) {
                boolean isErr = !m.errors.isEmpty() && m.notice.isEmpty()
                        && m.pending == 0 && !m.blueLoadingMore && !(m.browser.here() && m.browser.loading);
                boolean isLoading = m.notice.isEmpty() && (m.pending > 0 || m.blueLoadingMore
                        || (m.browser.here() && m.browser.loading));
                String compact = topMsg.replace("   ·   ", " · ").replace("   ", " ");
                float textW = measureP.measureText(compact);
                float maxPill = Math.min(206f, rightEdge - 196f);
                if (maxPill >= 96f) {
                    float pillW = Math.min(maxPill, Math.max(108f, textW + 36f));
                    float stLeft = rightEdge - pillW;
                    RectF stBox = new RectF(stLeft, isLoading ? 9.5f : 11.5f, rightEdge, isLoading ? 38.5f : 36.5f);
                    int bg = isErr ? (night ? 0xff42281a : 0xfffff4d7)
                            : !m.notice.isEmpty() ? (night ? 0xff16293d : 0xffe8f2ff)
                                                  : (night ? 0xff182236 : surface);
                    int bd = isErr ? (night ? 0xffb45309 : GOLD)
                            : !m.notice.isEmpty() ? (night ? 0xff2563eb : 0xff60a5fa)
                                                  : border;
                    int icCol = isErr ? (night ? 0xfffcd34d : 0xff92400e)
                            : !m.notice.isEmpty() ? 0xff2563eb : tint;
                    c.drawRoundRect(stBox, 11f, 11f, fill(bg));
                    stroke(c, stBox, 11f, 1.1f, bd);
                    float cy = isLoading ? 21f : 24f;
                    icon(c, "info", stLeft + 13f, cy, 13f, icCol);
                    text(c, compact, stLeft + 23f, cy, 10.4f, pillW - 30f, ink, bold, false);
                    if (isLoading) {
                        float trackL = stLeft + 10f, trackW = pillW - 20f, trackY = 31.2f;
                        pill(c, trackL, trackY, trackW, 2.8f, 1.4f, night ? 0xff27344f : button);
                        float cyc = Motion.enabled() ? ((android.os.SystemClock.uptimeMillis() % 1300L) / 1300f) : 0.35f;
                        float pos = (float) (0.5 - 0.5 * Math.cos(cyc * Math.PI));
                        float seg = trackW * 0.35f;
                        pill(c, trackL + pos * (trackW - seg), trackY, seg, 2.8f, 1.4f, tint);
                        if (Motion.enabled())
                            m.invalidateTop(true);
                    }
                    if (hits != null)
                        hits.topStatus.set(stLeft - 4, 4, rightEdge + 4, 44);
                    rightEdge = stLeft - 10f;
                }
            }
        }

        shopLogo(c, 31, 23.5f, 25);
        String crumb = (section == null || section.isEmpty()) ? "DuoShop" : "DuoShop   ›   " + section;
        float crumbMax = Math.max(96f, Math.min(w * .48f, rightEdge - 56f));
        text(c, crumb, 51, 24, 15.5f, crumbMax, ink, display, false);
        if (hits != null)
            hits.crumb.set(10, 4, 51 + crumbMax, 44);
        if (g != null) {
            Game favKeyGame = m.gameInfoMgr != null && m.gameInfoMgr.visible() ? m.gameInfoMgr.store.base
                    : (m.store != null && m.store.visible() ? m.store.base : g);
            boolean starred = m.stars.contains(favKeyGame.key());
            float hy = 24;
            if (showFavKey) {
                RectF favPill = new RectF(w - 60, hy - 13, w - 12, hy + 13);
                c.drawRoundRect(favPill, 13, 13, fill(starred
                        ? (night ? 0xff3b1620 : 0xfffde8ea)
                        : (night ? 0xff1b2438 : 0xffeae4d8)));
                stroke(c, favPill, 13, 1f, starred
                        ? (night ? 0xffe11d48 : 0xfff43f5e) : border);
                // Dynamic controller button badge (Y in Retro mode, X in Xbox mode) right beside the heart!
                float kx = favPill.left + 13.5f;
                c.drawCircle(kx, hy, 8.6f, fill(starred ? 0xffe11d48 : (night ? 0xff2b3854 : surface)));
                if (!starred)
                    stroke(c, new RectF(kx - 8.6f, hy - 8.6f, kx + 8.6f, hy + 8.6f), 8.6f, .9f, border);
                text(c, m.controls.favLabel(), kx, hy - .2f, 9.5f, 15,
                        starred ? WHITE : ink, pixel, true);
                float hx = favPill.right - 13.5f;
                icon(c, starred ? "liked" : "heart", hx, hy, 16, starred ? 0xffe11d48 : soft);
                if (hits != null)
                    hits.fav.set(favPill.left - 4, 4, w - 2, 44);
            } else {
                float hx = w - 24;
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
        }
    }

    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim, HitMap hits) {
        if (hits != null)
            hits.clear();
        int a = accent(g);
        float x = w * .26f, width = w * .425f;
        float leftEdge = w * .045f;
        boolean detail = m.store != null && m.store.visible() && m.currentGame != null;
        boolean linked = m.vault.has(Vault.ACCOUNT);
        String where = detail && g != null ? Systems.label(g.system) : m.nav.crumb();
        drawTopBar(c, m, w, where, g, hits);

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
            // Clearly show dynamic controller media shortcut ([X] Foto's / [Y] Foto's) right on the cover in Detail view!
            if (detail && g != null && (m.controls.pad || m.dual())) {
                int mediaCount = 1;
                if (g.blue != null && g.blue.details != null && !g.blue.details.screenshots.isEmpty())
                    mediaCount = g.blue.details.screenshots.size() + (g.blue.details.covers.isEmpty() ? 0 : 1);
                String mTxt = mediaCount > 1 ? "Foto's · " + mediaCount : "Foto's";
                android.text.TextPaint mp = new android.text.TextPaint(1);
                mp.setTypeface(black);
                mp.setTextSize(10.5f);
                float badgeWidth = mp.measureText(mTxt) + 34f;
                float badgeH = 22f;
                RectF mb = new RectF(photo.right - badgeWidth - 6f, photo.bottom - badgeH - 6f,
                        photo.right - 6f, photo.bottom - 6f);
                if (mb.left >= photo.left + 4f) {
                    c.drawRoundRect(mb, 11f, 11f, fill(0xd80b1020));
                    stroke(c, mb, 11f, 1f, 0x66ffffff);
                    float kx = mb.left + 12f;
                    c.drawCircle(kx, mb.centerY(), 7.8f, fill(SEA));
                    text(c, m.controls.mediaLabel(), kx, mb.centerY() - .2f, 8.8f, 14f, WHITE, pixel, true);
                    text(c, mTxt, mb.left + 24f, mb.centerY(), 10.5f, badgeWidth - 28f, WHITE, black, false);
                }
            }
        } else {
            shadow(c, frame, 23, 4.5f, night ? 0x60000000 : 0x2c1c2434);
            c.drawRoundRect(frame, 23, 23, fill(surface));
            stroke(c, frame, 23, 1.4f, border);
            if (g == null) {
                boolean loadingNow = m.pending > 0 || m.shiftPending || (m.browser.here() && m.browser.loading);
                if (loadingNow) {
                    LoadingOverlay.drawGameParade(c, nx, ny - 6, Math.min(boxW * .66f, h * .46f));
                    if (Motion.enabled())
                        m.invalidateTop(true);
                } else {
                    shopLogo(c, nx, ny - 26, 56);
                    text(c, "DuoShop", nx, ny + 26, 24, boxW - 25, ink, display, true);
                    text(c, "Je retro-gamewinkel", nx, ny + 54, 13.5f, boxW - 22, soft, bold, true);
                }
            } else {
                cartridge(c, g.system, nx, ny - 18, Math.min(boxW * .48f, h * .38f));
                text(c, "Geen hoes beschikbaar", nx, ny + h * .24f, 13.5f, boxW - 24, soft, bold, true);
                if (hits != null)
                    hits.cover.set(frame);
            }
        }
        c.restore();
        if (g == null) {
            boolean loadingNow = m.pending > 0 || m.shiftPending || (m.browser.here() && m.browser.loading);
            boolean inFavs = "★".equals(m.filter) && !m.browser.here();
            boolean inWithFile = Main.WITH_FILE.equals(m.filter) && !m.browser.here();
            boolean hasSysFilter = Systems.entries.containsKey(m.filter);
            String emptyChip = inFavs ? "Favorieten"
                    : inWithFile ? "Met bestand"
                    : hasSysFilter ? Systems.label(m.filter) : "Winkel";
            String emptyTitle = loadingNow ? "Laden…"
                    : m.sources.isEmpty() && !m.browser.here() ? "Welkom!"
                    : inFavs && m.query.isEmpty() ? "Nog geen favorieten"
                    : "Geen spellen";
            String emptySub = loadingNow
                    ? (hasSysFilter ? Systems.label(m.filter)
                            : inFavs ? "Favorieten worden geladen"
                            : inWithFile ? "Spellen met bestand worden geladen"
                            : "Catalogus wordt opgehaald")
                    : m.sources.isEmpty() && !m.browser.here() ? "Voeg je eerste bron toe"
                    : inFavs && m.query.isEmpty()
                            ? "Markeer een spel met " + m.controls.favLabel()
                            : "Pas de filters of zoekopdracht aan";
            float cy = h * .23f;
            android.text.TextPaint cp = new android.text.TextPaint(1);
            cp.setTypeface(black);
            cp.setTextSize(26f * .54f);
            float chipW = Math.min(width, cp.measureText(emptyChip) + 26f * .85f);
            drawChip(c, emptyChip, x - chipW / 2f, cy, 26, width, button, border, ink, black, false);
            lines(c, emptyTitle, x, h * .445f, width, h * .25f, 38, 2, ink, display);
            lines(c, emptySub, x, h * .67f, width, 55, 16.5f, 2, soft, bold);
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
        float maxRowRight = leftEdge + width;
        float badgeW = drawChip(c, sys, chipStart, cursorY, 25,
                Math.max(48f, maxRowRight - chipStart), a, 0, WHITE, black, false);
        float fromLeft = chipStart + badgeW + 8;
        if (!from.isEmpty() && fromLeft + 46f <= maxRowRight) {
            drawChip(c, from, fromLeft, cursorY, 23, maxRowRight - fromLeft,
                    surface, border, soft, bold, false);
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
        String extTag = !g.file.isEmpty() && g.file.contains(".")
                ? Systems.ext(g.file).toUpperCase(Locale.ROOT) : "";
        float chipX = leftEdge;
        if (!score.isEmpty() && chipX + 40f <= maxRowRight) {
            chipX += drawChip(c, score, chipX, cursorY + 10, 23, maxRowRight - chipX,
                    night ? 0xff3a2c12 : 0xfffef3c7,
                    night ? 0xffb45309 : GOLD,
                    night ? 0xfffcd34d : 0xff92400e, pixel, true) + 7;
        }
        if (!sizeLabel.isEmpty() && chipX + 46f <= maxRowRight) {
            chipX += drawChip(c, sizeLabel, chipX, cursorY + 10, 23, maxRowRight - chipX,
                    button, border, ink, bold, false) + 7;
        }
        if (!regionLabel.isEmpty() && chipX + 46f <= maxRowRight) {
            chipX += drawChip(c, regionLabel, chipX, cursorY + 10, 23, maxRowRight - chipX,
                    surface, border, soft, bold, false) + 7;
        }
        if (!extTag.isEmpty() && extTag.length() <= 4 && chipX + 40f <= maxRowRight) {
            chipX += drawChip(c, extTag, chipX, cursorY + 10, 23, maxRowRight - chipX,
                    surface, border, soft, pixel, false) + 7;
        }
        if (!score.isEmpty() || !sizeLabel.isEmpty() || !regionLabel.isEmpty() || !extTag.isEmpty())
            cursorY += 32;

        // ONE calm product line that matters to ROM shoppers: Genre · Release Year (no redundant Publisher/USA spam!)
        BlueRoms.Details bd = g.blue == null ? null : g.blue.details;
        String genre = bd != null ? bd.genre : "";
        String rawDate = bd != null && !bd.date.isEmpty() ? bd.date : (g.blue != null ? g.blue.date : "");
        String year = rawDate.length() >= 4 ? rawDate.substring(0, 4) : "";
        String productLine = "";
        if (!genre.isEmpty() && !year.isEmpty())
            productLine = genre + "  ·  " + year;
        else if (!genre.isEmpty())
            productLine = genre;
        else if (!year.isEmpty())
            productLine = year;
        else if (!g.author.isEmpty() && !from.equalsIgnoreCase(g.author))
            productLine = g.author;
        if (detail && m.store != null && !m.store.issue.isEmpty())
            productLine = m.store.issue;
        if (!productLine.isEmpty() && cursorY < h * .76f) {
            text(c, productLine, leftEdge, cursorY + 7, 13.5f, width, soft, bold, false);
            cursorY += 24;
        }
        // Tappable live gameplay screenshot preview strip on Duo widescreen (bigger & cleaner!)
        if (hasShots && cursorY < h * .82f) {
            List<String> shots = g.blue.details.screenshots;
            int showCount = Math.min(3, shots.size());
            float gap = 7f;
            float thumbW = (width - gap * 2f) / 3f;
            float thumbH = Math.min(thumbW * .66f, h * .86f - cursorY);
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
                        if (sAlpha < 255 && Motion.enabled())
                            m.invalidateTop(true);
                    } else {
                        if (Media.loadingUrl(url))
                            shimmer(c, sr);
                        else
                            Media.loadUrl(m, url, () -> m.invalidateTop(false));
                    }
                    stroke(c, sr, 9, 1f, night ? 0x33ffffff : border);
                }
            }
        }
        // Helpful ROM-shopper tip at bottom-left (recommended emulator or language info — up to 2 crisp lines!)
        String tip = "";
        if (bd != null && !bd.emulator.isEmpty())
            tip = "Tip: " + bd.emulator;
        else if (!g.language.equals("—") && !g.language.isEmpty())
            tip = "Talen: " + g.language;
        if (!tip.isEmpty()) {
            int maxTipLines = hasShots ? 1 : 2;
            android.text.TextPaint tp = new android.text.TextPaint(1);
            tp.setTypeface(bold);
            tp.setTextSize(11.4f);
            tp.setColor(soft);
            android.text.StaticLayout tipLayout = android.text.StaticLayout.Builder
                    .obtain(tip, 0, tip.length(), tp, Math.max(1, (int) width))
                    .setIncludePad(false)
                    .setMaxLines(maxTipLines)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END)
                    .build();
            float tipY = Math.max(cursorY + 4f, h * .965f - tipLayout.getHeight());
            c.save();
            c.translate(leftEdge, tipY);
            tipLayout.draw(c);
            c.restore();
        }

        // Truly useful ROM & Device status pill beneath cover art (ZERO meaningless "Uitgave"!)
        boolean isSaved = m.isOwned(g);
        boolean activeDl = detail && m.store != null && m.store.assigned();
        boolean infoOnly = g.guide || (g.blue != null && !BlueRoms.playable(g.system));
        String spaceWarn = m.storageWarning(g);
        boolean lowSpace = !isSaved && !spaceWarn.isEmpty();
        String folderShort = Systems.folder(g.system);
        String state;
        int pillBg;
        int iconCol;
        String pillIcon;
        if (activeDl) {
            BackgroundRunner.Active bgAct = BackgroundRunner.active;
            if (bgAct != null && m.store != null && m.store.base.key().equals(bgAct.entry.key))
                state = bgAct.summary();
            else
                state = m.job != null ? m.job.status : "Downloaden…";
            pillBg = SEA;
            iconCol = WHITE;
            pillIcon = "download";
        } else if (isSaved) {
            state = "Al in je ROM-map";
            pillBg = OK;
            iconCol = WHITE;
            pillIcon = "check";
        } else if (infoOnly) {
            state = "Alleen info";
            pillBg = night ? 0xff252d40 : 0xff3b4a66;
            iconCol = 0xffcbd5e1;
            pillIcon = "info";
        } else if (DownloadMethod.needsAccount(DownloadMethod.current(m.prefs), g, m.vault)) {
            state = "TorBox koppelen";
            pillBg = 0xff5b47c5;
            iconCol = 0xffffb020;
            pillIcon = "box";
        } else if (lowSpace) {
            state = "Weinig ruimte · " + m.freeSpaceLabel();
            pillBg = 0xffb45309;
            iconCol = WHITE;
            pillIcon = "info";
        } else {
            String zipHint = Systems.keep(m.prefs, g.system) ? "" : " · uitpakken";
            state = "Map: " + folderShort + zipHint;
            pillBg = night ? 0xff192338 : NAVY;
            iconCol = 0xff60a5fa;
            pillIcon = "folder";
        }
        RectF statusRect = new RectF(nx - 102, h * .915f - 16, nx + 102, h * .915f + 16);
        c.drawRoundRect(statusRect, 14, 14, fill(pillBg));
        icon(c, pillIcon, statusRect.left + 20, h * .915f, 15, iconCol);
        text(c, state, statusRect.centerX() + 10, h * .915f, 12.2f, 158, WHITE, bold, true);
        if (hits != null)
            hits.status.set(statusRect.left - 8, statusRect.top - 6, statusRect.right + 8, statusRect.bottom + 6);
    }

    /** Handles direct touch taps on Duo's 16:9 top screen (Showcase or ContextCard). */
    static boolean handleTap(Main m, HitMap hits, Game g, float ax, float ay) {
        if (m == null || hits == null)
            return false;
        if (!hits.download.isEmpty() && hits.download.contains(ax, ay)) {
            m.playSfx(SoundEngine.OPEN);
            m.downloads();
            return true;
        }
        if (!hits.topStatus.isEmpty() && hits.topStatus.contains(ax, ay)) {
            m.playSfx(SoundEngine.OPEN);
            m.statusMenu();
            return true;
        }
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
            if (m.store != null && m.store.visible())
                m.store.toggleFavorite();
            else
                m.favorite(g);
            return true;
        }
        for (int i = 0; i < hits.shotRects.size(); i++) {
            if (hits.shotRects.get(i).contains(ax, ay)) {
                m.playSfx(SoundEngine.OPEN);
                List<String> all = g != null && g.blue != null && g.blue.details != null
                        && !g.blue.details.screenshots.isEmpty()
                        ? g.blue.details.screenshots : hits.shotUrls;
                String shotTitle = (g != null ? displayTitle(g) + "  ·  " : "") + "Schermafbeeldingen";
                openLightbox(m, all, i, shotTitle, null);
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
            if (m.store != null && m.store.visible() && m.store.assigned())
                m.downloads();
            else if (DownloadMethod.needsAccount(DownloadMethod.current(m.prefs), g, m.vault))
                m.account();
            else if (m.store != null && m.store.visible())
                m.store.info();
            else
                m.open();
            return true;
        }
        if (!hits.crumb.isEmpty() && hits.crumb.contains(ax, ay)) {
            m.playSfx(SoundEngine.BACK);
            if (m.current != null && m.current.isShowing())
                m.current.cancel();
            else
                m.goHome();
            return true;
        }
        return false;
    }

    /** Delegates to the cinematic full-bleed MediaLightbox (L1/R1, D-pad, swipe & filmstrip). */
    static void openLightbox(Main m, List<String> urls, int startIdx, String title, Bitmap fallback) {
        MediaLightbox.open(m, urls, startIdx, title, fallback);
    }
}
