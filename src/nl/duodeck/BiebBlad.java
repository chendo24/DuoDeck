package nl.duodeck;

import android.graphics.*;
import android.view.*;
import java.util.*;

/**
 * The pop-up page of one file from the ROM folder or one download: its box in its own scenery, with the
 * title on ink strips and every fact on a slip of paper. Used on the upper screen and, on a single
 * screen, beside or above the list. The caller fills the fields; this class only finds the room.
 */
final class BiebBlad {
    static final int KAART = 0, GOED = 1, GOUD = 2, MIS = 3, ACCENT = 4, STIL = 5;
    static final class Slip {
        final String prent, tekst;
        final int soort;
        Slip(String prent, String tekst, int soort) {
            this.prent = prent;
            this.tekst = tekst;
            this.soort = soort;
        }
        int vul() {
            return soort == GOED ? Papier.GOED : soort == GOUD ? Papier.GOUD : soort == MIS ? Papier.MIS
                    : soort == ACCENT ? Papier.accent : Papier.kaart;
        }
        int inkt() {
            return soort == GOED || soort == GOUD ? 0xff10142a : soort == MIS ? Papier.op(Papier.MIS)
                    : soort == ACCENT ? Papier.opAccent : soort == STIL ? Papier.inkt2 : Papier.inkt;
        }
    }
    /** Something of one's own between the facts and the foot of the page; gets the free area. */
    interface Midden {
        void teken(Canvas c, RectF vrij);
    }
    final Toneel toneel = new Toneel();
    Catalog.Game spel;
    String titel = "", score = "";
    final List<Slip> feiten = new ArrayList<>(), onder = new ArrayList<>();
    List<String> fotos = Collections.emptyList();
    Slip voet;
    /** On a tall page the foot stands among the facts: first, or after them. */
    boolean voetAchter;
    Midden midden;
    float middenHoog;
    /** How far the binding runs on below this page. */
    float staart;
    /** Room for labels along the top edge that the caller draws. */
    float balk;
    /** Strip below this page that only the scenery fills: the gesture bar lies over it. */
    float marge;
    /** The words stay the same until the view is invalidated, so they are kept while the scenery sways. */
    boolean vast;

    void leeg(Catalog.Game g, String naam) {
        spel = g;
        titel = naam;
        score = "";
        feiten.clear();
        onder.clear();
        fotos = Collections.emptyList();
        voet = null;
        midden = null;
        middenHoog = marge = 0;
    }
    BiebBlad feit(String prent, String tekst, int soort) {
        if (tekst != null && !tekst.isEmpty())
            feiten.add(new Slip(prent, tekst, soort));
        return this;
    }

    /**
     * Draws the page into v. boven = the large upper screen of a dual device, where the labels along the
     * top edge are drawn by the caller afterwards.
     */
    void teken(Canvas c, Main m, RectF v, View host, boolean boven, Showcase.HitMap hits) {
        // the strip below counts too: the shape belongs to the whole page
        boolean breed = v.width() > (v.height() + staart) * 1.15f;
        float px = Papier.px(c), rug = px * 8;
        float bx = breed ? .755f : .54f, bb = breed ? boven ? .38f : .40f : .78f, bh = breed ? boven ? .665f : .70f : .54f;
        toneel.toon(spel);
        RectF vak = new RectF(v.left + (boven ? rug : 0), v.top, v.right, v.bottom + marge);
        toneel.teken(c, vak, host, bx, bb, bh);
        if (vast)
            Delen.van(c).deel(c, k -> papier(k, m, v, host, boven, hits, breed, vak, bx));
        else
            papier(c, m, v, host, boven, hits, breed, vak, bx);
    }
    /** What lies over the scenery. */
    private void papier(Canvas c, Main m, RectF v, View host, boolean boven, Showcase.HitMap hits, boolean breed, RectF vak, float bx) {
        float px = Papier.px(c), rug = px * 8;
        c.save();
        c.clipRect(v.left, v.top, v.right, v.bottom + marge);
        Papier.spiraal(c, v.left, v.top, v.bottom + staart, rug);
        float x = boven ? v.left + Showcase.KANT : v.left + rug + px * 8;
        float breedte = (breed ? v.left + v.width() * (boven ? .475f : .50f) : v.right - px * 5) - x;
        float y = v.top + (boven ? 46 : 10 + balk), fh = boven ? 22 : 20, gat = 5;
        float in = Motion.enabled() ? Math.min(1, toneel.leeftijd() / 260f) : 1;
        boolean plaat = !fotos.isEmpty() && boven;
        // A download keeps its title in the same place when the counter gives way to “saved”.
        boolean compact = plaat || midden != null || staart > 0;
        float groot = boven ? compact ? 33 : 38 : breed ? 25 : 27, klein = boven ? 20 : 16;
        float ruimte = v.height() * (boven ? compact ? .25f : .34f : breed ? .27f : .24f);
        // rather one smaller line than a lonely number below it
        int spatie = titel.lastIndexOf(' ');
        boolean eenzaam = spatie > 0 && titel.length() - spatie <= 4 && BiebRij.breed(titel.substring(0, spatie), groot, Scene.display) < breedte - groot;
        float heel = !eenzaam ? 0 : groot * (breedte - 16) / Math.max(1, BiebRij.breed(titel, groot, Scene.display)) * .92f;
        y = Papier.titel(c, titel, x, y, breedte, ruimte, heel < groot && heel > groot * .68f ? heel : groot, klein, 3, in) + (boven ? 11 : 9);
        // the foot of the left column is measured first, so the facts know where to stop
        float eind = v.bottom - 8;
        RectF doos = toneel.doos;
        boolean hoog = !breed && !boven;
        if (!hoog) {
            // rather one label less than something over the title
            int eerste = 0;
            while (midden != null && eerste < onder.size() && eind - (onder.size() - eerste) * (fh + gat) - y < middenHoog - 11) eerste++;
            for (int i = onder.size() - 1; i >= eerste; i--) {
                Slip s = onder.get(i);
                float b = boven ? Math.max(breedte, doos.left - x - 10) : breedte;
                Papier.etiket(c, s.prent, pas(s, fh, b), x, eind - fh / 2, fh, s.vul(), s.inkt(), b);
                eind -= fh + gat;
            }
        } else
            eind = Math.max(y + fh, doos.isEmpty() ? v.top + v.height() * .4f : doos.top - 2);
        float fx = x, stop = eind - middenHoog;
        boolean los = false;
        List<Slip> lijst = feiten;
        if (hoog && voet != null) {
            lijst = new ArrayList<>(feiten.size() + 1);
            if (voetAchter) {
                lijst.addAll(feiten);
                lijst.add(voet);
            } else {
                lijst.add(voet);
                lijst.addAll(feiten);
            }
        }
        for (Slip s : lijst) {
            float b = Math.min(breedte, Papier.etiketBreed(s.prent, s.tekst, fh));
            if (fx > x && fx + b > x + breedte + 3) {
                fx = x;
                y += fh + gat;
            }
            if (y + fh > stop)
                break;
            Papier.etiket(c, s.prent, s.tekst, fx, y + fh / 2, fh, s.vul(), s.inkt(), b);
            fx += b + gat;
            los = true;
        }
        if (los)
            y += fh + (boven ? 11 : 7);
        if (midden != null)
            midden.teken(c, new RectF(x, y, x + breedte, eind));
        else if (plaat)
            fotos(c, m, x, y, breedte, eind, hits);
        if (!score.isEmpty())
            Papier.ster(c, hoog ? Math.min(v.right - 25, doos.right + 2) : Math.max(x + breedte + (boven ? 22 : 12), doos.left - (boven ? 18 : 6)),
                    boven ? v.top + v.height() * .43f : doos.bottom - (hoog ? 40 : 24), boven ? 25 : 21, score);
        if (hits != null && spel != null) {
            hits.cover.set(doos);
            if (spel.picture != null && !spel.picture.isEmpty())
                hits.coverUrl = spel.picture;
        }
        if (hoog) {
            // tall page: as many slips on the floor as fit below the box, the most important first
            int n = Math.min(onder.size(), Math.max(1, (int) ((v.bottom - 6 - Math.max(doos.bottom, v.top + v.height() * .8f)) / (fh + 4) + .3f)));
            float yy = v.bottom - 7 - n * (fh + 4) + 4;
            for (Slip s : onder.subList(0, n)) {
                Papier.etiket(c, s.prent, pas(s, fh, breedte), x, yy + fh / 2, fh, s.vul(), s.inkt(), breedte);
                yy += fh + 4;
            }
        } else if (voet != null) {
            float h = boven ? 24 : 21, max = boven ? 250 : v.right - 8 - (x + breedte + 6), b = Math.min(max, Papier.etiketBreed(voet.prent, voet.tekst, h));
            float cx = Math.min(v.right - px * 4 - b / 2, vak.left + vak.width() * bx);
            Papier.etiket(c, voet.prent, voet.tekst, cx - b / 2, v.bottom - (boven ? 19 : 17), h, voet.vul(), voet.inkt(), b);
        }
        c.restore();
        if (host != null && spel != null && in < 1)
            Motion.beeld(host);
    }
    /** A folder keeps its end, a file name its extension. */
    private static String pas(Slip s, float h, float ruim) {
        String t = s.tekst;
        if (Papier.etiketBreed(s.prent, t, h) <= ruim)
            return t;
        if ("folder".equals(s.prent)) {
            int i = t.indexOf(" › ");
            while (i > 0 && Papier.etiketBreed(s.prent, t, h) > ruim) {
                t = "…" + s.tekst.substring(i);
                i = s.tekst.indexOf(" › ", i + 1);
            }
            return t;
        }
        int punt = t.lastIndexOf('.'), kop = punt < 0 ? 0 : t.length() - punt > 6 ? 0 : punt;
        if (kop == 0)
            return t;
        String staart = t.substring(kop);
        while (kop > 6 && Papier.etiketBreed(s.prent, t, h) > ruim)
            t = s.tekst.substring(0, --kop).trim() + "…" + staart;
        return t;
    }
    /** Up to three screenshots as instant photos, taped to the page. */
    private void fotos(Canvas c, Main m, float x, float y, float w, float eind, Showcase.HitMap hits) {
        float gat = 8, b = Math.min((w - gat * 2) / 3 + 6, (eind - y - 8) / .80f), ho = b * .80f;
        if (b < 44)
            return;
        for (int i = 0; i < Math.min(3, fotos.size()); i++) {
            String url = fotos.get(i);
            RectF r = new RectF(x + i * (b + gat), y + 4, x + i * (b + gat) + b, y + 4 + ho);
            Bitmap shot = Media.getUrl(url);
            float in = shot == null ? 1 : Media.alphaUrl(url) / 255f;
            Papier.foto(c, shot, r, i == 0 ? -3f : i == 1 ? 2f : -1.5f, i == 0 ? Papier.accent : i == 1 ? Papier.GOUD : Papier.punt, in);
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
                m.invalidateTop(true);
        }
    }

    // ---- Bookcase ----
    /** Back panel of a bookcase. */
    static void kastwand(Canvas c, RectF r) {
        float px = Papier.px(c);
        Papier.kaart(c, r, 0, Papier.kaart, Papier.rand, 2);
        c.drawRect(r.left + px, r.top + px, r.left + px * 4, r.bottom - px, Scene.fill(Papier.lijn));
        c.drawRect(r.right - px * 4, r.top + px, r.right - px, r.bottom - px, Scene.fill(Papier.lijn));
        c.drawRect(r.left + px * 4, r.top + px, r.right - px * 4, r.top + px * 4, Scene.fill(Papier.punt));
    }
    private static final Paint omtrek = new Paint();
    private static int omtrekKleur;
    private static final Map<Bitmap, Integer> bodem = new WeakHashMap<>();
    /** A console that really stands on the shelf: empty rows below the picture do not count. */
    static void console(Canvas c, String code, float cx, float voet, float maat) {
        float schaal = Papier.schaal(c);
        int korrel = Math.max(2, Math.round(Papier.korrel / 2)), n = Math.max(16, Math.min(44, Math.round(maat * schaal / korrel)));
        while (n * korrel < maat * schaal * .8f) korrel++;
        Bitmap b = Papier.consolePixels(code, n);
        if (b == null) {
            Papier.prent(c, "pad", cx, voet - maat * .42f, maat * .84f);
            return;
        }
        Integer leeg = bodem.get(b);
        if (leeg == null) {
            int y = b.getHeight() - 1;
            boolean vol = false;
            while (y > 0 && !vol) {
                for (int x = 0; x < b.getWidth() && !vol; x++) vol = b.getPixel(x, y) >>> 24 > 0;
                if (!vol)
                    y--;
            }
            bodem.put(b, leeg = b.getHeight() - 1 - y);
        }
        float h = n * korrel / schaal, onder = voet + leeg * korrel / schaal, l = Papier.stipX(cx - h / 2), t = Papier.stipY(onder - h);
        if (Scene.night) {
            // a light outline, or a black console disappears in the dark
            float d = korrel / schaal;
            if (omtrekKleur != Papier.inkt2)
                omtrek.setColorFilter(new android.graphics.PorterDuffColorFilter(omtrekKleur = Papier.inkt2, android.graphics.PorterDuff.Mode.SRC_IN));
            for (int i = 0; i < 4; i++) {
                float dx = i == 0 ? -d : i == 1 ? d : 0, dy = i == 2 ? -d : i == 3 ? d : 0;
                Papier.punten(c, b, l + dx, t + dy, l + h + dx, t + h + dy, omtrek);
            }
        }
        Papier.punten(c, b, l, t, l + h, t + h, null);
    }
    /** Boxes on one or two rulers, each with a slip hanging below it. */
    static void planken(Canvas c, RectF kast, List<Catalog.Game> dozen, List<String> slips) {
        float px = Papier.px(c), ruim = kast.width() - px * 14, hoog = kast.height() - px * 7;
        int n = dozen.size(), kol = Math.max(2, Math.min(5, (int) (ruim / 78)));
        // a few boxes stand larger, together in the middle
        kol = Math.max(1, Math.min(kol, n));
        int rij = Math.max(1, Math.min((n + kol - 1) / kol, (int) (hoog / 108)));
        float cw = ruim / kol, bw = Math.min(150, cw * .78f), ch = hoog / rij, top = 40;
        for (Catalog.Game g : dozen.subList(0, Math.min(n, kol * rij)))
            if (g != null) {
                Bitmap hoes = Media.get(g);
                top = Math.max(top, Doos.maat(hoes != null ? hoes : Doos.hoes(g), bw, ch - 38)[1]);
            }
        ch = Math.min(ch, top + 48);
        RectF r = new RectF(kast.left, Math.max(kast.top, kast.bottom - ch * rij - px * 7), kast.right, kast.bottom);
        kastwand(c, r);
        for (int i = 0; i < Math.min(n, kol * rij); i++) {
            Catalog.Game g = dozen.get(i);
            float cx = r.left + px * 7 + (i % kol + .5f) * cw, voet = r.top + px * 5 + (i / kol + 1) * ch - 25;
            if (i % kol == 0)
                Papier.liniaal(c, r.left + px * 3, voet, r.right - px * 3, px * 4);
            if (g != null)
                Doos.teken(c, g, Media.get(g), cx, voet, bw, ch - 38, Doos.DRAAI, Doos.KANTEL, 1, false);
            String s = slips.get(i);
            if (!s.isEmpty()) {
                float b = Math.min(cw - 4, Papier.etiketBreed(null, s, 17));
                Papier.etiket(c, null, s, cx - b / 2, voet + 13, 17, Papier.kaart, Papier.inkt, b);
            }
        }
    }
    /** The title strips of a page without a game; rather one smaller line than a broken name. */
    static float kop(Canvas c, String tekst, float x, float y, float breed, float hoog, float groot) {
        tekst = T.ui(tekst);
        float past = groot * (breed - 16) / Math.max(1, BiebRij.breed(tekst, groot, Scene.display));
        return Papier.titel(c, tekst, x, y, breed, hoog, past < groot && past > groot * .68f ? past * .92f : groot, 17, 3, 1);
    }
    /** Dop on his own little ruler, watching the shelves; returns the wait until the next picture. */
    static long toeschouwer(Canvas c, float x, float onder, float breed, int keer, boolean blij) {
        long nu = android.os.SystemClock.uptimeMillis(), tel = nu % 3600;
        Papier.liniaal(c, x, onder - 13, x + breed, 10);
        boolean knip = Motion.enabled() && tel < 180;
        Dop.teken(c, knip ? Dop.DICHT : blij ? Dop.ZWAAI : Dop.RUST, 0, x + breed * .45f, onder - 13, 16 * Papier.px(c) * keer, false);
        return knip ? 180 - tel : 3600 - tel;
    }
}
