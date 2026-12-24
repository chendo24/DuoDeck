package nl.duodeck;
import static nl.duodeck.Scene.*;
import static nl.duodeck.Catalog.Game;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Showcase {
    static final class HitMap {
        final RectF torbox = new RectF();
        final RectF map = new RectF();
        final RectF cover = new RectF();
        final RectF fav = new RectF();
        final RectF download = new RectF();
        final RectF topStatus = new RectF();
        final List<RectF> shotRects = new ArrayList<>();
        final List<String> shotUrls = new ArrayList<>();
        String coverUrl = "";
        /** Podium without the slips of facts, for a page that lists all facts itself. */
        boolean kaal;

        void clear() {
            torbox.setEmpty();
            map.setEmpty();
            cover.setEmpty();
            fav.setEmpty();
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
    /** Where the page starts, right of the wire binding. */
    static final float KANT = 40;
    /** An empty notebook page. */
    static void backdrop(Canvas c, Game g, float w, float h, boolean slim) {
        Papier.vel(c, 0, 0, w, h);
        Papier.spiraal(c, 0, 0, h, Papier.px(c) * 8);
    }
    /** The view that currently shows the upper page. */
    static View gastheer(Main m) {
        DeckView d = m.topDeck();
        return d != null && d.getChildCount() > 0 && d.getChildAt(0) instanceof ContextCard ? d.getChildAt(0) : d;
    }
    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim) {
        draw(c, m, g, w, h, t, slim, null);
    }
    /**
     * Labels along the upper edge of every page on the top screen. Left: where you are (only when there is
     * no game to tell that). Right: the heart, what still has to be set up or the free space, and a running
     * download or message.
     */
    static void drawTopBar(Canvas c, Main m, float w, String section, Game g, HitMap hits) {
        // over an open page this bar only tells; what can be set up or tapped here belongs to the shelf
        boolean modal = m.current != null && m.current.isShowing();
        String method = DownloadMethod.current(m.prefs);
        boolean needCloud = !modal && !DownloadMethod.hasAnyCloud(m.vault) && !DownloadMethod.AUTO.equals(method)
                && !DownloadMethod.DIRECT.equals(method);
        boolean hasRoot = m.prefs.contains("map." + Systems.ROOT);
        float right = w - 14, cy = 25, h = 23, left = KANT;
        // with two screens the page on the other one already carries its name
        if (!(m.dual() && modal) && section != null && !section.isEmpty())
            left += Papier.etiket(c, section.startsWith("Downloads") ? "download" : "tas", section, KANT, cy, h, Papier.strook, Papier.strookTekst, w * .42f) + 8;
        else
            left = w * .40f;
        // the one heart of a game; a list with files or sources has nothing to do with it
        if (g != null && !kiest(m)) {
            Game base = m.gameInfoMgr != null && m.gameInfoMgr.visible() ? m.gameInfoMgr.store.base
                    : m.store != null && m.store.visible() ? m.store.base : g;
            boolean starred = m.stars.contains(base.key());
            RectF r = new RectF(right - 27, cy - h / 2, right, cy + h / 2);
            Papier.kaart(c, r, h * .28f, starred ? Papier.accent : Papier.kaart, Papier.rand, 1);
            icon(c, starred ? "liked" : "heart", r.centerX(), cy, 16, starred ? Papier.opAccent : Papier.inkt);
            // on the shelf the chosen tile already shows this key
            if (modal)
                r.left -= harttoets(c, m, r.left, cy);
            if (hits != null)
                hits.fav.set(r.left - 8, 0, w, 46);
            right = r.left - 7;
        }
        // this is the only place for messages on two screens: for those few seconds it gets all the room
        boolean meldt = !m.notice.isEmpty() && (g != null || !laadt(m));
        if (!hasRoot && !modal && !meldt) {
            float b = Papier.etiketBreed("folder", "ROM-map kiezen", h);
            Papier.etiket(c, "folder", "ROM-map kiezen", right - b, cy, h, Papier.GOUD, 0xff10142a, b);
            if (hits != null)
                hits.map.set(right - b - 4, 0, right + 3, 46);
            right -= b + 7;
        }
        // news needs the room more
        if (needCloud && (meldt || !hasRoot && (m.hasActiveDownload() || !m.banner().isEmpty())))
            needCloud = false;
        if (needCloud) {
            String s = DownloadMethod.shortBadge(method) + " koppelen";
            float b = Papier.etiketBreed("link", s, h);
            Papier.etiket(c, "link", s, right - b, cy, h, PAARS, WHITE, b);
            if (hits != null)
                hits.torbox.set(right - b - 4, 0, right + 3, 46);
            right -= b + 7;
        } else if (hasRoot && !meldt) {
            String free = m.freeSpaceLabel();
            if (!free.isEmpty() && !(werkblad(m) && !m.storageWarning(m.currentGame).isEmpty())) {
                float b = Papier.etiketBreed(null, free, h);
                Papier.etiket(c, null, free, right - b, cy, h, Papier.kaart, Papier.inkt2, b);
                if (hits != null && !modal)
                    hits.map.set(right - b - 4, 0, right + 3, 46);
                right -= b + 7;
            }
        }
        float ruimte = Math.min(meldt ? 1000 : g == null ? 320 : 214, right - left - 6);
        boolean hieronder = g != null && m.store != null && m.store.visible() && m.currentGame != null && m.store.assigned();
        if (m.hasActiveDownload() && m.notice.isEmpty()) {
            // unless the page below follows it already
            // on the lower screen a paper pixel is larger: there Krabbel needs more air above the label
            float top = Math.max(23, Papier.px(c) * 15 + 1);
            float naast = right - w * .475f - 8;
            if (top > 23 || naast >= 112)
                ruimte = Math.min(ruimte, naast);
            if (!hieronder && !"Downloads".equals(section) && ruimte >= 112)
                drawRun(c, m, right - ruimte, top, ruimte, modal ? null : hits);
        } else if (modal ? meldt : g != null || !laadt(m))
            drawNews(c, m, right, ruimte, w * .475f + 8, modal ? null : hits);
    }
    static final int PAARS = 0xff6d5bd0;
    /** While you choose a file the folder is no news, but a full disk is. */
    private static boolean krap(Main m, Game g) {
        return !m.isOwned(g) && !m.storageWarning(g).isEmpty();
    }
    /** True while a file or a source of a game is being chosen from a list. */
    private static boolean kiest(Main m) {
        return m.current != null && m.current.isShowing()
                && (m.versions != null || "Kies bestand".equals(m.currentTitle) || "Kies bron".equals(m.currentTitle));
    }
    /** True while the work page of a game is open on the other screen. */
    static boolean werkblad(Main m) {
        return m.dual() && m.store != null && m.store.visible() && m.currentGame != null;
    }

    /** Games that still wait their turn; the one that is running now is in the queue as well and does not count. */
    private static int wachtend(Main m) {
        BackgroundRunner.Active bg = BackgroundRunner.active;
        return DownloadQueue.pendingCount(m, bg != null ? bg.entry.id : null);
    }
    /** What is coming in right now, the title first: "45 % · Metroid Prime (+2)". */
    static String haalt(Main m) {
        BackgroundRunner.Active bg = BackgroundRunner.active;
        Transfer.Task tk = Transfer.current;
        int pct = bg != null ? bg.progress : tk != null ? tk.progress : 0, wacht = wachtend(m);
        String phase = bg != null ? bg.phase : tk != null ? tk.phase : m.job != null ? m.job.status : "Downloaden";
        String title = bg != null ? bg.entry.title : tk != null ? tk.displayLabel() : m.job != null ? m.job.title : "Download";
        return (pct > 0 ? pct + " %" : phase) + " · " + title + (wacht > 0 ? " (+" + wacht + ")" : "");
    }
    /** The running download: a small ruler on which Krabbel walks to the finish. */
    private static void drawRun(Canvas c, Main m, float left, float top, float w, HitMap hits) {
        BackgroundRunner.Active bg = BackgroundRunner.active;
        Transfer.Task tk = Transfer.current;
        if (bg == null && tk == null && Downloads.taakMislukt(m.job)) {
            // nothing runs any more, so no ruler either: Downloads tells why
            float b = Math.min(w, Papier.etiketBreed("info", "Download mislukt", 23));
            Papier.etiket(c, "info", "Download mislukt", left + w - b, 25, 23, Papier.MIS, 0xff10142a, b);
            if (hits != null)
                hits.download.set(left + w - b - 4, 0, left + w + 4, 46);
            return;
        }
        int pct = bg != null ? bg.progress : tk != null ? tk.progress : 0;
        boolean onbekend = bg != null
                ? bg.progress <= 0 && !"Downloaden".equals(bg.phase) && !"Uitpakken".equals(bg.phase) && !"Opslaan".equals(bg.phase)
                : tk == null;
        String phase = bg != null ? bg.phase : tk != null ? tk.phase : m.job != null ? m.job.status : "Downloaden";
        String title = bg != null ? bg.entry.title : tk != null ? tk.displayLabel() : m.job != null ? m.job.title : "Download";
        int wacht = wachtend(m);
        String tekst = w < 160 ? haalt(m) : phase + (onbekend ? "" : " " + pct + "%") + " · " + title + (wacht > 0 ? " (+" + wacht + ")" : "");
        float px = Papier.px(c);
        RectF r = new RectF(left, top, left + w, top + 26);
        Papier.kaart(c, r, 5, Papier.kaart, Papier.rand, 1);
        text(c, tekst, left + 8, top + 9, 12, w - 14, ink, bold, false);
        RectF b = new RectF(left + 7, top + 17, left + w - 7, top + 23);
        Papier.balk(c, b, onbekend ? -1 : Math.max(2, pct) / 100f, Papier.accent);
        long nu = android.os.SystemClock.uptimeMillis();
        boolean loop = Motion.enabled();
        float heen = onbekend ? loop ? nu / 90 % 29 / 29f : .4f : pct / 100f;
        Papier.krabbel(c, loop && nu / 130 % 2 == 0 ? "runa" : "runb", left + 12 + heen * (w - 24), top + px, 16 * px, false);
        if (loop) {
            View v = gastheer(m);
            if (v != null)
                Motion.straks(v, onbekend ? 90 : 130);
        }
        if (hits != null)
            hits.download.set(left - 4, 0, left + w + 4, top + 29);
    }
    /** One line about the catalogue: loading, a fault or a short message. */
    private static void drawNews(Canvas c, Main m, float right, float ruimte, float naastTitel, HitMap hits) {
        String msg = m.banner();
        if (msg.isEmpty() || msg.startsWith("↓") || ruimte < 96)
            return;
        boolean laadt = m.notice.isEmpty() && (m.pending > 0 || m.blueLoadingMore || m.browser.here() && m.browser.loading);
        boolean fout = !m.errors.isEmpty() && m.notice.isEmpty() && !laadt;
        String kort = msg.replace("   ·   ", " · ").replace("   ", " ");
        // rather a word less than half a word; a tap still tells all of it
        while (m.notice.isEmpty() && kort.contains(" · ") && Papier.etiketBreed("info", kort, 23) > ruimte)
            kort = kort.substring(0, kort.lastIndexOf(" · "));
        float h = 23, cy = 25, heel = Papier.etiketBreed("info", kort, h), w = Math.min(ruimte, heel), left = right - w;
        if (heel > ruimte && !m.notice.isEmpty()) {
            // too long for one line: a note of a few lines beside the title
            float onder = Papier.briefje(c, kort, naastTitel, cy - h / 2, right - naastTitel, 14, 6);
            if (hits != null)
                hits.topStatus.set(naastTitel - 4, 0, right + 4, onder + 4);
            return;
        }
        Papier.etiket(c, "info", kort, left, cy, h, fout ? Papier.GOUD : Papier.kaart, fout ? 0xff10142a : Papier.inkt, w);
        if (laadt) {
            Papier.balk(c, new RectF(left + 6, cy + h / 2 - 1, right - 6, cy + h / 2 + 4), -1, Papier.accent);
            View v = gastheer(m);
            if (Motion.enabled() && v != null)
                Motion.straks(v, 60);
        }
        if (hits != null)
            hits.topStatus.set(left - 4, 0, right + 4, 46);
    }

    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim, HitMap hits) {
        if (hits != null)
            hits.clear();
        boolean detail = m.store != null && m.store.visible() && m.currentGame != null;
        Toneel stage = m.toneel;
        View host = gastheer(m);
        RectF page = new RectF(Papier.px(c) * 8, 0, w, h);
        boolean breed = w > h * 1.6f;
        float bx = .755f, bb = breed ? .38f : .40f, bh = breed ? .665f : .58f;
        stage.toon(g);
        stage.teken(c, page, host, bx, bb, bh);
        Papier.spiraal(c, 0, 0, h, Papier.px(c) * 8);
        if (g == null) {
            drawEmpty(c, m, w, h);
            drawTopBar(c, m, w, null, null, hits);
            return;
        }
        float in = Motion.enabled() ? Math.min(1, stage.leeftijd() / 260f) : 1;
        float x = KANT, breedte = w * .475f - x, cy = 25;
        String from = detail && m.store.selected != null ? Store.provider(m.store.selected) : Store.provider(g);
        float ex = x + Papier.etiket(c, "sys:" + g.system, console(g.system), x, cy, 23, Papier.kaart, Papier.inkt, breedte) + 6;
        if (!from.isEmpty() && ex + Papier.etiketBreed(null, from, 23) < w * .40f)
            Papier.etiket(c, null, from, ex, cy, 23, Papier.kaart, Papier.inkt2, breedte);
        drawTopBar(c, m, w, null, g, hits);

        BlueRoms.Details bd = g.blue == null ? null : g.blue.details;
        List<String> shots = bd == null ? Collections.<String>emptyList() : bd.screenshots;
        float y = Papier.titel(c, displayTitle(g), x, 46, breedte, h * (shots.isEmpty() ? .42f : .27f), shots.isEmpty() ? 38 : 34,
                          shots.isEmpty() ? 18 : 16, shots.isEmpty() ? 5 : 4, in) + 12;
        // facts, each on its own slip of paper; what went wrong stands in full on the work page
        List<String> feiten = feiten(m, g, detail);
        float fx = x, fh = 22;
        int rij = 0;
        for (String f : feiten) {
            float b = Math.min(breedte, Papier.etiketBreed(null, f, fh));
            if (fx > x && fx + b > x + breedte + 4) {
                if (++rij > 1)
                    break;
                fx = x;
                y += fh + 5;
            }
            fx += Papier.etiket(c, null, f, fx, y + fh / 2, fh, Papier.kaart, Papier.inkt, b) + 5;
        }
        if (!feiten.isEmpty())
            y += fh + 12;
        drawShots(c, m, shots, x, y, breedte, h, hits);

        RectF box = stage.doos;
        String score = formatBadgeScore(bd != null && !bd.score.isEmpty() ? bd.score : g.blue != null ? g.blue.score : "");
        if (!score.isEmpty())
            stempel(c, stage, Math.max(x + breedte + 22, box.left - 18), h * .43f, 25, score);
        if (hits != null) {
            hits.cover.set(box);
            if (g.blue != null && !g.blue.cover.isEmpty())
                hits.coverUrl = g.blue.cover;
        }
        if (detail)
            fotos(c, m, g, box, x + breedte + 22, w - 8, box.top + 4, hits);
        // the work page has the progress, the folder and every state
        if (kiest(m) ? krap(m, g) : !detail)
            drawState(c, m, g, w * bx, h - 19, w * bx - 125, Math.min(w - 6, w * bx + 125), false, null);
        String tip = bd != null && !bd.emulator.isEmpty() ? "Tip: " + bd.emulator.split("[,;(]| - ")[0].trim()
                : !g.language.equals("—") && !g.language.isEmpty() ? "Talen: " + g.language : "";
        if (!tip.isEmpty())
            Papier.etiket(c, null, tip, x, h - 19, 22, Papier.kaart, Papier.inkt2, breedte + 14);
        if (Media.alpha(g) < 255 || in < 1)
            host.postInvalidateOnAnimation();
    }
    /**
     * The same pop-up page inside a part of a screen: the left half of a single-screen handheld, or the
     * head of a phone page. Wide: words left of the box. Tall: words above it.
     */
    static void podium(Canvas c, Main m, Game g, RectF v, View host, boolean detail, HitMap hits) {
        if (hits != null)
            hits.clear();
        boolean breed = v.width() > v.height() * 1.15f;
        float px = Papier.px(c), rug = px * 8;
        float bx = breed ? .755f : .53f, bb = breed ? .40f : .80f, bh = breed ? .64f : .53f;
        float tl = v.left + rug + px * 3, tb = (breed ? v.left + v.width() * .50f : v.right - px * 4) - tl, th = v.height() * (breed ? .40f : .24f);
        List<String> feiten = g == null || hits != null && hits.kaal ? Collections.<String>emptyList() : feiten(m, g, detail);
        if (g != null && !breed) {
            // the box gives way to a long title with many facts, never the other way round
            float ty = v.top + 9 + 21 + 7 + Papier.titelHoogte(c, displayTitle(g), tb, th, 26, 15, 5) + 9, fx = 0;
            for (String f : feiten) {
                float b = Math.min(tb, Papier.etiketBreed(null, f, 19));
                if (fx > 0 && fx + b > tb + 2) {
                    fx = 0;
                    ty += 23;
                }
                fx += b + 4;
            }
            bh = Math.max(.36f, Math.min(bh, (v.top + v.height() * .865f - ty - (feiten.isEmpty() ? 0 : 25)) / v.height()));
        }
        Toneel stage = m.toneel;
        stage.toon(g);
        stage.teken(c, v, host, bx, bb, bh);
        c.save();
        c.clipRect(v);
        Papier.spiraal(c, v.left, v.top, v.bottom, rug);
        float x = v.left + rug + px * 3, breedte = (breed ? v.left + v.width() * .50f : v.right - px * 4) - x, h = 21, y = v.top + 9;
        if (g == null) {
            String[] w = leeg(m);
            float yy = Papier.titel(c, w[0], x, y + 4, v.right - px * 4 - x, v.height() * .4f, 28, 17, 3, 1) + 10;
            krabbel(c, m, v.left + v.width() * bx, v.top + v.height() * .885f, v.height() * (breed ? .46f : .34f), host);
            Papier.briefje(c, w[1], x, yy, breed ? breedte : v.right - px * 4 - x, 14, 4);
            c.restore();
            return;
        }
        float in = Motion.enabled() ? Math.min(1, stage.leeftijd() / 260f) : 1;
        // the heart sits in the corner of the page: state and button in one
        Game base = host instanceof Summary ? ((Summary) host).hart() : g;
        boolean hart = m.stars.contains(base.key());
        RectF hoek = new RectF(v.right - px * 3 - 28, y - 2, v.right - px * 3, y + 24);
        Papier.kaart(c, hoek, 7, hart ? Papier.accent : Papier.kaart, Papier.rand, 1);
        Spelblad.beeld(c, hart ? "liked" : "heart", hoek.centerX(), hoek.centerY(), 16, hart ? Papier.opAccent : Papier.inkt, Papier.kaart);
        if (detail)
            hoek.left -= harttoets(c, m, hoek.left, hoek.centerY());
        if (hits != null)
            hits.fav.set(hoek.left - 14, v.top, v.right, hoek.bottom + 14);
        float vrij = hoek.left - 6 - x;
        if (breed)
            vrij = Math.min(vrij, breedte);
        String naam = console(g.system);
        if (Papier.etiketBreed("sys", naam, h) > vrij)
            naam = shortCode(g.system);
        Papier.etiket(c, "sys:" + g.system, naam, x, y + h / 2, h, Papier.kaart, Papier.inkt, vrij);
        y = Papier.titel(c, displayTitle(g), x, y + h + 7, breedte, th, breed ? 27 : 26, breed ? 16 : 15, breed ? 4 : 5, in) + 9;
        BlueRoms.Details bd = g.blue == null ? null : g.blue.details;
        float fx = x, fh = 19, onder = breed ? v.bottom - 34 : v.top + v.height() * .52f;
        for (String f : feiten) {
            float b = Math.min(breedte, Papier.etiketBreed(null, f, fh));
            if (fx > x && fx + b > x + breedte + 2) {
                fx = x;
                y += fh + 4;
            }
            if (y + fh > onder)
                break;
            fx += Papier.etiket(c, null, f, fx, y + fh / 2, fh, Papier.kaart, Papier.inkt, b) + 4;
        }
        RectF box = stage.doos;
        String score = formatBadgeScore(bd != null && !bd.score.isEmpty() ? bd.score : g.blue != null ? g.blue.score : "");
        if (!score.isEmpty())
            stempel(c, stage, Math.max(v.left + rug + 24, box.left + (breed ? -8 : 0)), box.bottom - box.height() * .42f, 21, score);
        if (hits != null) {
            hits.cover.set(box);
            if (g.blue != null && !g.blue.cover.isEmpty())
                hits.coverUrl = g.blue.cover;
        }
        List<String> shots = bd == null ? Collections.<String>emptyList() : bd.screenshots;
        if (detail) {
            fotos(c, m, g, box, x, v.right - px * 3, breed ? box.top + 4 : Math.max(box.top + 16, (fx > x ? y + fh : y - 4) + 13), hits);
        }
        // progress, folder and warnings stand on the work page beside it
        if (!detail) {
            if (!kiest(m) || krap(m, g))
                drawState(c, m, g, v.left + v.width() * bx, v.bottom - 16, breed ? x : v.left + rug + px * 2, v.right - px * 2,
                        hits != null && hits.kaal, zonderMap(m, g, host) ? hits : null);
            // with a finger the box is the button; say so (on Spelgegevens the game is open already)
            if (!m.controls.pad && (hits == null || !hits.kaal)) {
                float b = Papier.etiketBreed("stylus", "Open", 22), r = Math.min(v.right - px * 3, box.right + 12);
                // on the edge at its foot, clear of the title that a home made box carries
                Papier.etiket(c, "stylus", "Open", r - b, box.bottom + 1, 22, Papier.accent, Papier.opAccent, b);
            }
        }
        if (Media.alpha(g) < 255 || in < 1)
            host.postInvalidateOnAnimation();
        c.restore();
    }
    /** The key of the heart, left of it; only with a controller. Gives the room it took. */
    private static float harttoets(Canvas c, Main m, float rechts, float y) {
        if (!m.controls.pad)
            return 0;
        float b = Papier.toetsBreed(m.controls.favLabel(), 19);
        Papier.toets(c, m.controls.favLabel(), rechts - 5 - b / 2, y, 19, true);
        return b + 7;
    }
    /** The way to the pictures: a label on the box, with its key when there is a controller. */
    private static void fotos(Canvas c, Main m, Game g, RectF box, float van, float tot, float y, HitMap hits) {
        int n = MediaLightbox.aantal(g);
        // no button that can only say that there is nothing
        if (n == 0 && Media.get(g) == null && MediaLightbox.buildGallery(g).isEmpty())
            return;
        String s = n > 1 ? "Foto's · " + n : "Foto's", toets = m.controls.pad ? m.controls.mediaLabel() : null;
        float b = Papier.etiketBreed("photo", s, 20), extra = toets == null ? 0 : 22;
        float l = Math.max(van, Math.min(tot - b - extra, box.right - b * .6f));
        Papier.etiket(c, "photo", s, l, y, 20, Papier.kaart, Papier.inkt, b);
        if (toets != null)
            Papier.toets(c, toets, l + b + 11, y, 17, true);
        if (hits != null)
            hits.cover.union(l, y - 13, l + b + extra, y + 13);
    }
    /** The score is stamped on the page once the box stands. */
    private static void stempel(Canvas c, Toneel stage, float x, float y, float r, String score) {
        float t = Motion.enabled() ? (stage.leeftijd() - 330) / 150f : 1;
        if (t <= 0)
            return;
        float groei = 1 + (1 - Motion.easeOutCubic(Math.min(1, t))) * .8f;
        c.save();
        c.scale(groei, groei, x, y);
        Papier.ster(c, x, y, r, score);
        c.restore();
    }
    /** Short facts, each for its own slip of paper. */
    static List<String> feiten(Main m, Game g, boolean detail) {
        BlueRoms.Details bd = g.blue == null ? null : g.blue.details;
        String from = detail && m.store.selected != null ? Store.provider(m.store.selected) : Store.provider(g);
        List<String> feiten = new ArrayList<>();
        String size = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
        String date = bd != null && !bd.date.isEmpty() ? bd.date : g.blue != null ? g.blue.date : "";
        String genre = Main.genreOf(g);
        String ext = !g.file.isEmpty() && g.file.contains(".") ? Systems.ext(g.file).toUpperCase(Locale.ROOT) : "";
        if (ext.length() > 4)
            ext = "";
        if (!size.isEmpty() || !ext.isEmpty())
            feiten.add(size.isEmpty() ? ext : ext.isEmpty() ? size : size + " · " + ext);
        if (date.length() >= 4)
            feiten.add(date.substring(0, 4));
        if (!genre.isEmpty())
            feiten.add(genre);
        else if (date.length() < 4 && !g.author.isEmpty() && !from.equalsIgnoreCase(g.author))
            feiten.add(g.author);
        if (!g.region.equals("—") && !g.region.isEmpty())
            feiten.add(g.region);
        return feiten;
    }
    /** Up to three screenshots as instant photos, taped to the page. */
    private static void drawShots(Canvas c, Main m, List<String> shots, float x, float y, float w, float h, HitMap hits) {
        float onder = h - 38, gat = 8, b = Math.min((w - gat * 2) / 3 + 6, (onder - y) / .80f), ho = b * .80f;
        if (b < 46)
            return;
        for (int i = 0; i < Math.min(3, shots.size()); i++) {
            String url = shots.get(i);
            RectF r = new RectF(x + i * (b + gat), y + 4, x + i * (b + gat) + b, y + 4 + ho);
            Bitmap shot = Media.getUrl(url);
            float in = shot == null ? 1 : Media.alphaUrl(url) / 255f, groei = 1 + (1 - Motion.easeOutCubic(in)) * .22f;
            c.save();
            c.scale(groei, groei, r.centerX(), r.centerY());
            Papier.foto(c, shot, r, i == 0 ? -3f : i == 1 ? 2f : -1.5f, i == 0 ? Papier.accent : i == 1 ? 0xffffc62e : 0xff7fc8ff, in);
            c.restore();
            if (hits != null) {
                hits.shotRects.add(new RectF(r));
                hits.shotUrls.add(url);
            }
            if (shot == null && !Media.loadingUrl(url))
                Media.loadUrl(m, url, () -> m.invalidateTop(false));
            else if (shot != null && in < 1)
                m.invalidateTop(true);
        }
    }
    /** The shelf page has no bar for messages: there the label at the foot of the box asks for the folder. */
    private static boolean zonderMap(Main m, Game g, View host) {
        return host instanceof Podium && !heeftMap(m, g);
    }
    private static boolean heeftMap(Main m, Game g) {
        return m.prefs.contains("map." + Systems.ROOT) || m.prefs.contains("map." + g.system);
    }
    /** Where this game stands on this device, on a label at the foot of the box. */
    private static void drawState(Canvas c, Main m, Game g, float cx, float cy, float van, float tot, boolean kaal, HitMap vraag) {
        boolean bezit = m.isOwned(g);
        String krap = bezit ? "" : m.storageWarning(g), tekst, prent;
        int vul = Papier.kaart, kleur = Papier.inkt;
        if (bezit) {
            tekst = "Al in je ROM-map";
            prent = "check";
            vul = Papier.GOED;
            kleur = 0xff10142a;
        } else if (g.guide || g.blue != null && !BlueRoms.playable(g.system)) {
            tekst = "Alleen info";
            prent = "info";
        } else if (!krap.isEmpty()) {
            tekst = "Weinig ruimte · " + m.freeSpaceLabel();
            prent = "info";
            vul = Papier.GOUD;
            kleur = 0xff10142a;
        } else if (kaal)
            return; // the facts beside it name the folder
        else if (vraag != null) {
            tekst = "ROM-map kiezen";
            prent = "folder";
            vul = Papier.GOUD;
            kleur = 0xff10142a;
        } else if (!heeftMap(m, g))
            return; // the bar asks for the folder already
        else {
            tekst = "Map: " + Systems.folder(g.system) + (Systems.keep(m.prefs, g.system) ? "" : " · uitpakken");
            prent = "folder";
        }
        float ruimte = Math.min(250, tot - van), b = Papier.etiketBreed(prent, tekst, 24);
        if (b > ruimte && tekst.endsWith(" · uitpakken"))
            b = Papier.etiketBreed(prent, tekst = tekst.replace(" · uitpakken", ""), 24);
        b = Math.min(ruimte, b);
        cx = Math.max(van + b / 2, Math.min(tot - b / 2, cx));
        Papier.etiket(c, prent, tekst, cx - b / 2, cy, 24, vul, kleur, b);
        if (vraag != null && "folder".equals(prent))
            vraag.map.set(cx - b / 2 - 10, cy - 22, cx + b / 2 + 10, cy + 22);
    }
    /** No game to show: heading, explanation and the one button that helps. */
    static String[] leeg(Main m) {
        boolean hier = m.browser.here(), wortel = Systems.follows(m.prefs);
        boolean wacht = wortel && (m.rootState == null || m.rootState.loading);
        boolean fout = wortel && !wacht && (!m.rootState.ready || m.visiblePlatforms().isEmpty());
        boolean geenBron = m.activeRomSourceCount() == 0 && !m.libraryEnabled() && !hier;
        boolean favs = "★".equals(m.filter), bestand = Main.WITH_FILE.equals(m.filter);
        boolean systeem = Systems.entries.containsKey(m.filter);
        if (wacht || laadt(m))
            return new String[] {wacht ? "ROM-map scannen…" : "Laden…",
                    wacht ? "Je mappen worden bekeken" : systeem ? Systems.label(m.filter)
                            : favs ? "Je favorieten" : bestand ? "Spellen met bestand"
                            : m.pending > 0 ? "Nog " + m.pending + (m.pending == 1 ? " bron" : " bronnen") : m.activeRomSummary(), ""};
        if (geenBron)
            return new String[] {"Je winkel begint hier", "Zet minstens één bron aan", "Bronnen openen"};
        if (fout)
            return new String[] {"Geen systemen te zien", m.platformEmptyReason(), "Systemen kiezen"};
        if (m.verbergt())
            return new String[] {"Niets over", "Je filters verbergen alles", "Filters wissen"};
        if (systeem && m.query.isEmpty())
            return new String[] {"Geen spellen", "Kies een ander systeem of kijk de map na", "Systeem beheren"};
        if (favs && m.query.isEmpty())
            return new String[] {"Nog geen favorieten",
                    m.controls.pad ? "Markeer een spel met " + m.controls.favLabel() : "Open een spel en tik op het hartje",
                    "Alle spellen"};
        return new String[] {"Niets gevonden", "Probeer een andere titel of een ander systeem", favs || bestand ? "Alle spellen" : "Opnieuw zoeken"};
    }
    static boolean laadt(Main m) {
        return m.pending > 0 || m.shiftPending || m.browser.here() && m.browser.loading;
    }
    /** Krabbel stands where the box would be. */
    private static void krabbel(Canvas c, Main m, float cx, float voet, float hoog, View v) {
        float px = Papier.px(c), maat = Math.max(1, Math.round(hoog / (16 * px))) * 16 * px;
        long nu = android.os.SystemClock.uptimeMillis();
        boolean laadt = laadt(m), loop = Motion.enabled() && (laadt || nu - m.laatsteInvoer < 25000), nieuw = m.sources.isEmpty() && !m.browser.here();
        String houding = laadt ? loop && nu / 130 % 2 == 0 ? "runa" : "runb" : nieuw ? loop && nu / 420 % 2 == 0 ? "cheer" : "idle"
                                                                                      : loop && nu / 900 % 5 == 0 ? "blink" : "idle";
        c.drawRect(cx - maat * .28f, voet - px, cx + maat * .40f, voet + px * 2, fill(0x50101533));
        Papier.krabbel(c, houding, cx, voet, maat, false);
        if (loop && v != null)
            Motion.straks(v, laadt ? 130 : 210);
    }
    private static void drawEmpty(Canvas c, Main m, float w, float h) {
        boolean favs = "★".equals(m.filter) && !m.browser.here(), systeem = Systems.entries.containsKey(m.filter);
        String waar = favs ? "Favorieten" : Main.WITH_FILE.equals(m.filter) && !m.browser.here() ? "Met bestand"
                : systeem ? Systems.label(m.filter) : "Winkel";
        String[] t = leeg(m);
        float x = KANT, breed = w * .46f;
        Papier.etiket(c, systeem ? "sys:" + m.filter : favs ? "liked" : "tas", waar, x, 25, 23, Papier.kaart, Papier.inkt, breed);
        float y = Papier.titel(c, t[0], x, 52, breed, h * .4f, 44, 26, 2, 1) + 14;
        Papier.briefje(c, t[1], x, y, breed + 10, 18, 3);
        krabbel(c, m, w * .755f, h * .885f, h * .46f, gastheer(m));
    }

    static boolean handleTap(Main m, HitMap hits, Game g, float ax, float ay) {
        if (m == null || hits == null || MediaLightbox.active != null)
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
                String startUrl = i < hits.shotUrls.size() ? hits.shotUrls.get(i) : null;
                if (g != null && MediaLightbox.openForGame(m, g, startUrl))
                    return true;
                m.playSfx(SoundEngine.OPEN);
                openLightbox(m, hits.shotUrls, i, "Foto's", null);
                return true;
            }
        }
        if (g != null && !hits.cover.isEmpty() && hits.cover.contains(ax, ay)) {
            // first what was tapped: the source may start with the back or the disc
            if (MediaLightbox.openForGame(m, g, g.picture != null && !g.picture.isEmpty() ? g.picture : hits.coverUrl))
                return true;
        }
        return false;
    }

    /** Delegates to the cinematic full-bleed MediaLightbox (L1/R1, D-pad, swipe & filmstrip). */
    static void openLightbox(Main m, List<String> urls, int startIdx, String title, Bitmap fallback) {
        MediaLightbox.open(m, urls, startIdx, title, fallback);
    }
}
