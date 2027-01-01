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
    static void backdrop(Canvas c, float w, float h) {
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
        boolean mapFocus = !modal && m.dual() && m.topFocus == Main.TOP_MAP;
        boolean mapFocusedDrawn = false;
        if (!hasRoot && !modal && !meldt) {
            float b = Papier.etiketBreed("folder", "ROM-map kiezen", h);
            Papier.etiket(c, "folder", "ROM-map kiezen", right - b, cy, h, Papier.GOUD, 0xff10142a, b);
            if (mapFocus) {
                Papier.kniplijn(c, new RectF(right - b - 3, cy - h / 2 - 3, right + 3, cy + h / 2 + 3), Papier.accent, 0);
                mapFocusedDrawn = true;
            }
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
            if (mapFocus && !mapFocusedDrawn) {
                Papier.kniplijn(c, new RectF(right - b - 3, cy - h / 2 - 3, right + 3, cy + h / 2 + 3), Papier.accent, 0);
                mapFocusedDrawn = true;
            }
            if (hits != null)
                hits.torbox.set(right - b - 4, 0, right + 3, 46);
            right -= b + 7;
        } else if (hasRoot && !meldt) {
            String free = m.storage.forGame(werkblad(m) ? m.currentGame : null).label();
            if (!free.isEmpty() && !(werkblad(m) && !m.storageWarning(m.currentGame).isEmpty())) {
                float b = Papier.etiketBreed(null, free, h);
                Papier.etiket(c, null, free, right - b, cy, h, Papier.kaart, Papier.inkt2, b);
                if (mapFocus && !mapFocusedDrawn) {
                    Papier.kniplijn(c, new RectF(right - b - 3, cy - h / 2 - 3, right + 3, cy + h / 2 + 3), Papier.accent, 0);
                    mapFocusedDrawn = true;
                }
                if (hits != null && !modal)
                    hits.map.set(right - b - 4, 0, right + 3, 46);
                right -= b + 7;
            }
        }
        float ruimte = Math.min(meldt ? 1000 : g == null ? 320 : 214, right - left - 6);
        boolean hieronder = g != null && m.store != null && m.store.visible() && m.currentGame != null && m.store.assigned();
        if (m.hasActiveDownload() && m.notice.isEmpty()) {
            // unless the page below follows it already
            if (!hieronder && !"Downloads".equals(section) && ruimte >= 112)
                drawRun(c, m, right - ruimte, cy, h, ruimte, modal ? null : hits);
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
                && (m.versions != null || "Andere bestanden".equals(m.currentTitle)
                        || "Kies bestand".equals(m.currentTitle) || "Kies bron".equals(m.currentTitle));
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
    /**
     * The running download: a label in line with the ones beside it. Ink fills it from the left as far as the
     * download is, along the marks of a ruler, and Dop runs in front of the words.
     */
    private static void drawRun(Canvas c, Main m, float left, float cy, float h, float w, HitMap hits) {
        BackgroundRunner.Active bg = BackgroundRunner.active;
        Transfer.Task tk = Transfer.current;
        if (bg == null && tk == null && Downloads.taakMislukt(m.job)) {
            // nothing runs any more, so no ruler either: Downloads tells why
            float b = Math.min(w, Papier.etiketBreed("info", "Download mislukt", h));
            Papier.etiket(c, "info", "Download mislukt", left + w - b, cy, h, Papier.MIS, 0xff10142a, b);
            if (hits != null && m.dual() && m.topFocus == Main.TOP_STATUS)
                Papier.kniplijn(c, new RectF(left + w - b - 3, cy - h / 2 - 3, left + w + 3, cy + h / 2 + 3), Papier.accent, 0);
            if (hits != null)
                hits.download.set(left + w - b - 4, 0, left + w + 4, 46);
            return;
        }
        int pct = bg != null ? bg.progress : tk != null ? tk.progress : 0;
        boolean onbekend = bg != null
                ? bg.progress <= 0 && !"Downloaden".equals(bg.phase) && !"Uitpakken".equals(bg.phase) && !"Opslaan".equals(bg.phase)
                : tk == null;
        String phase = bg != null ? bg.phase : tk != null ? tk.phase : m.job != null ? m.job.status : "Downloaden";
        // the ink already tells that it is downloading; only another step gets a word of its own
        String tekst = onbekend || w < 160 || "Downloaden".equals(phase) ? haalt(m) : phase + " " + haalt(m);
        vulling(c, m, tekst, left, cy, h, w, onbekend ? -1 : Math.max(2, pct) / 100f);
        if (hits != null && m.dual() && m.topFocus == Main.TOP_STATUS)
            Papier.kniplijn(c, new RectF(left - 3, cy - h / 2 - 3, left + w + 3, cy + h / 2 + 3), Papier.accent, 0);
        if (hits != null)
            hits.download.set(left - 4, 0, left + w + 4, 46);
    }
    /** deel = how full the label is, below 0 when nobody knows. */
    static void vulling(Canvas c, Main m, String tekst, float left, float cy, float h, float w, float deel) {
        float px = Papier.px(c), straal = h * .28f, lx = left + h * .38f;
        boolean loop = Motion.enabled();
        long nu = loop ? android.os.SystemClock.uptimeMillis() : 0;
        RectF r = new RectF(left, cy - h / 2, left + w, cy + h / 2);
        Papier.vlak(c, r, straal, Papier.kaart);
        // when nobody knows how far it is, a stretch of ink passes by
        float band = w * .3f, van = deel < 0 ? left - band + (loop ? nu / 60 * 60 % 1500 / 1500f : .5f) * (w + band) : left,
              tot = deel < 0 ? van + band : left + w * Math.min(1, deel);
        c.save();
        c.clipRect(Math.max(left, Papier.stipX(van)), r.top, Math.min(r.right, Papier.stipX(tot)), r.bottom);
        Papier.vlak(c, r, straal, mix(Papier.kaart, Papier.accent, night ? .42f : .5f));
        c.restore();
        Paint streep = fill(Papier.rand);
        for (int i = 1; i < 10; i++) {
            float x = Papier.stipX(left + w * i / 10);
            c.drawRect(x, r.bottom - px * (i == 5 ? 3 : 2), x + px, r.bottom - px, streep);
        }
        RectF q = new RectF(r);
        q.inset(px / 2, px / 2);
        Papier.rand(c, q, straal, px, Papier.rand);
        if (px * 17 <= h) {
            float maat = 16 * px;
            // at the top of a step his cap goes behind the edge, the label itself stays as high as the others
            c.save();
            c.clipRect(r);
            Dop.klein(c, Dop.REN, Dop.tik(100), lx + maat / 2 - px, Papier.stipY(r.bottom - px), maat, false);
            c.restore();
            lx += maat + px;
        } else {
            icon(c, "download", left + h * .62f, cy, h * .62f, Papier.inkt);
            lx = left + h * 1.16f;
        }
        text(c, T.ui(tekst), lx, cy, h * .62f, r.right - h * .3f - lx, Papier.inkt, bold, false);
        View v = gastheer(m);
        if (loop && v != null)
            Motion.straks(v, deel < 0 ? 60 : 130);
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
            if (hits != null && m.dual() && m.topFocus == Main.TOP_STATUS)
                Papier.kniplijn(c, new RectF(naastTitel - 3, cy - h / 2 - 3, right + 3, onder + 3), Papier.accent, 0);
            if (hits != null)
                hits.topStatus.set(naastTitel - 4, 0, right + 4, onder + 4);
            return;
        }
        Papier.etiket(c, "info", kort, left, cy, h, fout ? Papier.GOUD : Papier.kaart, fout ? 0xff10142a : Papier.inkt, w);
        if (hits != null && m.dual() && m.topFocus == Main.TOP_STATUS)
            Papier.kniplijn(c, new RectF(left - 3, cy - h / 2 - 3, right + 3, cy + h / 2 + 3), Papier.accent, 0);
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
        Delen deel = Delen.van(c);
        if (hits != null && deel.nieuw)
            hits.clear();
        boolean detail = m.store != null && m.store.visible() && m.currentGame != null;
        Toneel stage = m.toneel;
        View host = gastheer(m);
        RectF page = new RectF(Papier.px(c) * 8, 0, w, h);
        boolean breed = w > h * 1.6f;
        float bx = .755f, bb = breed ? .38f : .40f, bh = breed ? .665f : .58f;
        stage.toon(g);
        stage.teken(c, page, host, bx, bb, bh);
        if (g == null) {
            Papier.spiraal(c, 0, 0, h, Papier.px(c) * 8);
            drawEmpty(c, m, w, h);
            drawTopBar(c, m, w, null, null, hits);
            return;
        }
        float x = KANT, breedte = w * .475f - x;
        deel.deel(c, k -> {
            Papier.spiraal(k, 0, 0, h, Papier.px(k) * 8);
            String from = detail && m.store.selected != null ? Store.provider(m.store.selected) : Store.provider(g);
            float cy = 25, ex = x + Papier.etiket(k, "sys:" + g.system, console(g.system), x, cy, 23, Papier.kaart, Papier.inkt, breedte) + 6;
            if (!from.isEmpty() && ex + Papier.etiketBreed(null, from, 23) < w * .40f)
                Papier.etiket(k, null, from, ex, cy, 23, Papier.kaart, Papier.inkt2, breedte);
        });
        deel.deel(c, k -> drawTopBar(k, m, w, null, g, hits));
        deel.deel(c, k -> {
            float in = Motion.enabled() ? Math.min(1, stage.leeftijd() / 260f) : 1;
            boolean kaal = Fotos.spelfotos(g).isEmpty();
            deel.y = Papier.titel(k, displayTitle(g), x, 46, breedte, h * (kaal ? .42f : .27f), kaal ? 38 : 34, kaal ? 18 : 16, kaal ? 5 : 4, in) + 12;
            if (in < 1)
                Motion.beeld(host);
        });
        deel.deel(c, k -> onderTitel(k, m, g, x, deel.y, breedte, h, detail, host, hits));
        RectF box = stage.doos;
        deel.deel(c, k -> stempel(k, stage, Math.max(x + breedte + 22, box.left - 18), h * .43f, 25, cijfer(g), host));
        if (hits != null) {
            hits.cover.set(box);
            if (g.blue != null && !g.blue.cover.isEmpty())
                hits.coverUrl = g.blue.cover;
        }
        deel.deel(c, k -> {
            if (detail)
                fotos(k, m, g, box, x + breedte + 22, w - 8, box.top + 4, hits);
            // the work page has the progress, the folder and every state
            if (kiest(m) ? krap(m, g) : !detail)
                drawState(k, m, g, w * bx, h - 19, w * bx - 125, Math.min(w - 6, w * bx + 125), false, null);
        });
    }
    /** The score of a game for its stamp, or nothing. */
    private static String cijfer(Game g) {
        BlueRoms.Details meta = Fotos.van(g);
        String s = meta != null && !meta.score.isEmpty() ? meta.score
                : g.blue != null && g.blue.score != null ? g.blue.score : "";
        return formatBadgeScore(s);
    }
    /** Facts and photos below the title. */
    private static void onderTitel(Canvas c, Main m, Game g, float x, float y, float breedte, float h, boolean detail, View host, HitMap hits) {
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
        drawShots(c, m, Fotos.spelfotos(g), x, y, breedte, h, host, hits);
    }
    /**
     * The same pop-up page inside a part of a screen: the left half of a single-screen handheld, or the
     * head of a phone page. Wide: words left of the box. Tall: words above it.
     */
    static void podium(Canvas c, Main m, Game g, RectF v, View host, boolean detail, HitMap hits) {
        Delen deel = Delen.van(c);
        if (hits != null && deel.nieuw)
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
        float x = v.left + rug + px * 3, breedte = (breed ? v.left + v.width() * .50f : v.right - px * 4) - x, h = 21, y = v.top + 9;
        if (g == null) {
            Papier.spiraal(c, v.left, v.top, v.bottom, rug);
            String[] w = leeg(m);
            float yy = Papier.titel(c, T.ui(w[0]), x, y + 4, v.right - px * 4 - x, v.height() * .4f, 28, 17, 3, 1) + 10;
            dop(c, m, v.left + v.width() * bx, v.top + v.height() * .885f, v.height() * (breed ? .46f : .34f), host);
            Papier.briefje(c, w[1], x, yy, breed ? breedte : v.right - px * 4 - x, 14, 4);
            c.restore();
            return;
        }
        deel.deel(c, k -> {
            Papier.spiraal(k, v.left, v.top, v.bottom, rug);
            hoek(k, m, g, v, x, y, h, breedte, breed, detail, host, hits);
        });
        deel.deel(c, k -> {
            float in = Motion.enabled() ? Math.min(1, stage.leeftijd() / 260f) : 1;
            deel.y = Papier.titel(k, displayTitle(g), x, y + h + 7, breedte, th, breed ? 27 : 26, breed ? 16 : 15, breed ? 4 : 5, in) + 9;
            if (in < 1)
                Motion.beeld(host);
        });
        float fh = 19;
        // how far the facts came decides where the photos may begin
        deel.deel(c, k -> deel.feit = feitjes(k, feiten, x, deel.y, breedte, breed ? v.bottom - 34 : v.top + v.height() * .52f, fh));
        RectF box = stage.doos;
        deel.deel(c, k -> stempel(k, stage, Math.max(v.left + rug + 24, box.left + (breed ? -8 : 0)), box.bottom - box.height() * .42f, 21, cijfer(g), host));
        if (hits != null) {
            hits.cover.set(box);
            if (g.blue != null && !g.blue.cover.isEmpty())
                hits.coverUrl = g.blue.cover;
        }
        deel.deel(c, k -> {
            if (detail) {
                fotos(k, m, g, box, x, v.right - px * 3, breed ? box.top + 4 : Math.max(box.top + 16, deel.feit + 13), hits);
                return;
            }
            // progress, folder and warnings stand on the work page beside it
            if (!kiest(m) || krap(m, g))
                drawState(k, m, g, v.left + v.width() * bx, v.bottom - 16, breed ? x : v.left + rug + px * 2, v.right - px * 2,
                        hits != null && hits.kaal, zonderMap(m, g, host) ? hits : null);
            // with a finger the box is the button; say so (on Spelgegevens the game is open already)
            if (!m.controls.pad && (hits == null || !hits.kaal)) {
                float b = Papier.etiketBreed("stylus", "Open", 22), r = Math.min(v.right - px * 3, box.right + 12);
                // on the edge at its foot, clear of the title that a home made box carries
                Papier.etiket(k, "stylus", "Open", r - b, box.bottom + 1, 22, Papier.accent, Papier.opAccent, b);
            }
        });
        c.restore();
    }
    /** The upper edge of a page beside the shelf: which console, and the heart. */
    private static void hoek(Canvas c, Main m, Game g, RectF v, float x, float y, float h, float breedte, boolean breed, boolean detail,
            View host, HitMap hits) {
        float px = Papier.px(c);
        float hoekLinks;
        if (hits != null && hits.kaal) {
            // GameInfo.Pagina renders its own Hart view in this corner: keep room for it without drawing a duplicate.
            hoekLinks = v.right - px * 3 - 28 - (m.controls.pad ? 30 : 0);
        } else {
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
            hoekLinks = hoek.left;
        }
        float vrij = hoekLinks - 6 - x;
        if (breed)
            vrij = Math.min(vrij, breedte);
        String naam = console(g.system);
        if (Papier.etiketBreed("sys", naam, h) > vrij)
            naam = shortCode(g.system);
        Papier.etiket(c, "sys:" + g.system, naam, x, y + h / 2, h, Papier.kaart, Papier.inkt, vrij);
    }
    /** Small slips with facts, as many as fit above onder. Returns the y below them. */
    private static float feitjes(Canvas c, List<String> feiten, float x, float y, float breedte, float onder, float fh) {
        float fx = x;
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
        return fx > x ? y + fh : y - 4;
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
    private static void stempel(Canvas c, Toneel stage, float x, float y, float r, String score, View host) {
        if (score.isEmpty())
            return;
        float t = Motion.enabled() ? (stage.leeftijd() - 330) / 150f : 1;
        if (t < 1)
            Motion.beeld(host);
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
        BlueRoms.Details meta = Fotos.van(g);
        String from = detail && m.store != null && m.store.selected != null
                ? Store.provider(m.store.selected) : Store.provider(g);
        List<String> feiten = new ArrayList<>();
        String size = Main.maat(g.bytes);
        String date = meta != null && !meta.date.isEmpty() ? meta.date
                : g.blue != null && g.blue.date != null ? g.blue.date : "";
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
        else {
            String dev = meta != null && !meta.developer.isEmpty() ? meta.developer : g.author;
            if (date.length() < 4 && !dev.isEmpty() && !from.equalsIgnoreCase(dev))
                feiten.add(dev);
        }
        if (!g.region.equals("—") && !g.region.isEmpty())
            feiten.add(0, g.region);
        if ((!g.variant.isEmpty() || g.gekozen) && Media.generalCover(g))
            feiten.add(Math.min(2, feiten.size()), T.ui("Algemene spelhoes"));
        return feiten;
    }
    /** Up to three screenshots as instant photos, taped to the page. */
    private static void drawShots(Canvas c, Main m, List<String> shots, float x, float y, float w, float h, View host, HitMap hits) {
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
                if (i == 0) {
                    hits.shotRects.clear();
                    hits.shotUrls.clear();
                }
                hits.shotRects.add(new RectF(r));
                hits.shotUrls.add(url);
            }
            if (shot == null && !Media.loadingUrl(url))
                Media.loadUrl(m, url, () -> m.invalidateTop(false));
            else if (shot != null && in < 1)
                Motion.beeld(host);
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
            tekst = Store.IN_BIEB;
            prent = "check";
            vul = Papier.GOED;
            kleur = 0xff10142a;
        } else if (g.guide || g.blue != null && !BlueRoms.playable(g.system)) {
            tekst = "Alleen info";
            prent = "info";
        } else if (!krap.isEmpty()) {
            String free = StorageBudget.CACHE.equals(krap) ? new StorageBudget.Volume(m.storage.cache, true).label()
                    : m.storage.forGame(g).label();
            tekst = "Weinig ruimte · " + free;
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
        if (!wacht && m.archiveFlow != null)
            return new String[] {"Internet Archive", m.archiveFlow.status(), ""};
        if (wacht || laadt(m))
            return new String[] {wacht ? "ROM-map scannen…" : "Laden…",
                    wacht ? "Je mappen worden bekeken" : systeem ? Systems.label(m.filter)
                            : favs ? "Je favorieten" : bestand ? "Spellen met bestand"
                            : m.pending > 0 ? "Nog " + m.pending + (m.pending == 1 ? " bron" : " bronnen") : m.activeRomSummary(), ""};
        if (geenBron)
            return new String[] {"Je winkel begint hier", "Zet minstens één bron aan", "Downloads & bronnen"};
        if (fout)
            return new String[] {"Geen systemen te zien", m.platformEmptyReason(), "Zichtbare platformen"};
        if (m.verbergt())
            return new String[] {"Niets over", "Je filters verbergen alles", "Filters wissen"};
        if (m.hasSearchContinuation())
            return m.laadMis
                    ? new String[] {"Pagina niet geladen", "Je zoekopdracht blijft bewaard", "Opnieuw proberen"}
                    : new String[] {"Nog geen treffers", "De bron heeft meer pagina’s", "Verder zoeken"};
        if (m.directPages.archiveFailed > 0 && !favs)
            return new String[] {"Nog geen treffers", "Een deel van het archief ontbreekt", "Opnieuw proberen"};
        if (!m.errors.isEmpty() && !favs && !hier)
            return new String[] {"Bronnen niet bereikbaar",
                    m.errors.size() == 1 ? "Eén bron gaf geen antwoord · probeer opnieuw"
                            : m.errors.size() + " bronnen gaven geen antwoord · probeer opnieuw",
                    "Opnieuw proberen"};
        if (systeem && m.query.isEmpty())
            return new String[] {"Geen spellen", "Kies een ander systeem of kijk de map na", "ROM-map & opties"};
        if (favs && m.query.isEmpty())
            return new String[] {"Nog geen favorieten",
                    m.controls.pad ? "Markeer een spel met " + m.controls.favLabel() : "Open een spel en tik op het hartje",
                    "Alle spellen"};
        return new String[] {"Niets gevonden", "Probeer een andere titel of een ander systeem", favs || bestand ? "Alle spellen" : "Opnieuw zoeken"};
    }
    static boolean laadt(Main m) {
        return m.pending > 0 || m.shiftPending || m.rows.isEmpty() && m.blueLoadingMore
                || m.browser.here() && m.browser.loading;
    }
    private static long leegSinds, leegGezien;
    /** Dop stands where the box would be. */
    private static void dop(Canvas c, Main m, float cx, float voet, float hoog, View v) {
        float px = Papier.px(c), cel = Math.max(px, Dop.cel(c, hoog));
        long nu = android.os.SystemClock.uptimeMillis();
        // a page that was gone for a while begins with him anew
        if (nu - leegGezien > 4000)
            leegSinds = nu;
        leegGezien = nu;
        c.drawRect(cx - cel * 8, voet - px, cx + cel * 11, voet + px * 2, fill(0x50101533));
        if (laadt(m)) {
            Dop.teken(c, true, Dop.REN, Dop.tik(Dop.STAP), cx, voet, cel, false, Papier.inkt, Papier.accent);
            if (Motion.enabled() && v != null)
                Motion.straks(v, Dop.straks(Dop.STAP));
        } else
            Dop.leef(c, v, leegSinds, m.activeRomSourceCount() == 0 && !m.browser.here(), cx, voet, voet, cel, false);
    }
    private static void drawEmpty(Canvas c, Main m, float w, float h) {
        boolean favs = "★".equals(m.filter) && !m.browser.here(), systeem = Systems.entries.containsKey(m.filter);
        String waar = favs ? "Favorieten" : Main.WITH_FILE.equals(m.filter) && !m.browser.here() ? "Met bestand"
                : systeem ? Systems.label(m.filter) : "Winkel";
        String[] t = leeg(m);
        float x = KANT, breed = w * .46f;
        Papier.etiket(c, systeem ? "sys:" + m.filter : favs ? "liked" : "tas", waar, x, 25, 23, Papier.kaart, Papier.inkt, breed);
        float y = Papier.titel(c, T.ui(t[0]), x, 52, breed, h * .4f, 44, 26, 2, 1) + 14;
        Papier.briefje(c, t[1], x, y, breed + 10, 18, 3);
        dop(c, m, w * .755f, h * .885f, h * .46f, gastheer(m));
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
                m.kiesRomMap(null);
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
            if (MediaLightbox.openForGame(m, g, Media.coverUrl(g).isEmpty() ? hits.coverUrl : Media.coverUrl(g)))
                return true;
        }
        return false;
    }

    /** Delegates to the cinematic full-bleed MediaLightbox (L1/R1, D-pad, swipe & filmstrip). */
    static void openLightbox(Main m, List<String> urls, int startIdx, String title, Bitmap fallback) {
        MediaLightbox.open(m, urls, startIdx, title, fallback);
    }
}
