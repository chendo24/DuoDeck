package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * The rest of a game page on one screen, below the actions: photos taped to the paper, what is known
 * about this copy, and more games on a shelf. Title, year, genre, size, region and score stand on the
 * pop-up page already and are not repeated here.
 */
final class StoreDetail extends LinearLayout {
    private static final int[] TAPE = {0, Papier.GOUD, 0xff7fc8ff, Papier.GOED};
    final Main m;
    final Sheets ui;
    String signature = "";

    StoreDetail(Main owner) {
        super(owner);
        m = owner;
        ui = owner.sheets;
        setOrientation(VERTICAL);
        setPadding(0, ui.dp(4), 0, ui.dp(12));
        setClipChildren(false);
        bind();
    }

    private int dp(float v) {
        return ui.dp(v);
    }

    void resetSignature() {
        signature = "";
    }

    void bind() {
        Game g = m.currentGame;
        if (g == null) {
            removeAllViews();
            signature = "";
            return;
        }
        BlueRoms.Details own = g.blue == null ? null : g.blue.details;
        BlueRoms.Details meta = Fotos.van(g);
        boolean linked = m.vault.has(Vault.ACCOUNT);
        String dest = Systems.path(m.prefs, g.system);
        String arcKind = "7z".equals(Systems.ext(g.file)) ? "7Z" : "ZIP";
        String zip = Systems.keep(m.prefs, g.system) ? arcKind + " bewaren" : arcKind + " uitpakken";
        // only while something is really on its way: fetching that failed is over as well
        boolean loading = ((m.store != null && m.store.blueLoading && m.store.edition == g)
                || Fotos.komt(g)) && !g.offline && meta == null;

        String nextSig = night + "|" + Papier.accent + "|" + System.identityHashCode(g)
                + "|" + System.identityHashCode(own) + "|" + System.identityHashCode(meta)
                + "|" + g.key() + "|" + loading + "|" + g.edition + "|" + g.region + "|" + g.version
                + "|" + g.bytes + "|" + g.language + "|" + g.file + "|" + g.author
                + "|" + linked + "|" + dest + "|" + zip
                + "|" + (m.store != null ? m.store.offers.size() : 0)
                + "|" + (m.store != null) + "," + m.dual() + "|"
                + DownloadMethod.current(m.prefs)
                + "|" + (meta == null ? 0 : meta.related.size() + 1)
                + "|" + (meta == null ? 0 : meta.screenshots.size() + meta.covers.size() * 10 + 1);
        if (nextSig.equals(signature)) {
            refreshLoadedImages(g, own);
            refreshLoadedImages(g, meta);
            return;
        }
        signature = nextSig;
        removeAllViews();

        // 1. What is still on its way
        if (loading)
            addSection(new Laadstrook(), -1, dp(46), 10);

        // 2. Photos, taped to the page (extra covers when there are no screenshots)
        List<String> gallery = new ArrayList<>();
        final String galleryTitle = meta != null && !meta.screenshots.isEmpty() ? "Schermafbeeldingen" : "Hoezen";
        if (m.dual())
            gallery.clear();
        else if (meta != null && !meta.screenshots.isEmpty())
            gallery.addAll(meta.screenshots);
        else if (meta != null && (meta.covers.size() > 1 || meta.covers.size() == 1 && !meta.covers.get(0).equals(Media.coverUrl(g))))
            gallery.addAll(meta.covers);
        if (!gallery.isEmpty()) {
            addHeading(galleryTitle, String.valueOf(gallery.size()));
            LinearLayout row = strip(12);
            for (int i = 0; i < gallery.size(); i++) {
                final int idx = i;
                final String url = gallery.get(i);
                Polaroid foto = new Polaroid(url, i);
                foto.setContentDescription(galleryTitle + " " + (i + 1) + " van " + gallery.size());
                foto.setOnClickListener(v -> {
                    // everywhere the same pile, opened at this photo
                    if (!MediaLightbox.openForGame(m, g, url))
                        lightbox(gallery, idx, galleryTitle);
                });
                LayoutParams fp = new LayoutParams(dp(186), dp(148));
                if (i > 0)
                    fp.leftMargin = dp(6);
                row.addView(foto, fp);
            }
        }

        // 3. About this copy: only to read, what can be done stands once in the rows above
        addHeading("Over dit spel", null);
        LinearLayout specs = ui.line(true);
        specs.setBackground(new Papier.Blad(Papier.kaart, Papier.rand, dp(6), 1));
        specs.setPadding(dp(15), dp(5), dp(17), dp(8));
        int[] rowCount = {0};
        String dev = meta != null && !meta.developer.isEmpty() ? meta.developer : g.author;
        if (!dev.isEmpty())
            specRow(specs, rowCount, "Ontwikkelaar", dev);
        if (meta != null && !meta.publisher.isEmpty() && !meta.publisher.equalsIgnoreCase(dev))
            specRow(specs, rowCount, "Uitgever", meta.publisher);
        String rawDate = meta != null && !meta.date.isEmpty() ? meta.date : g.blue != null ? g.blue.date : "";
        String formattedDate = BlueRoms.formatDate(rawDate);
        // a year alone stands on the pop-up page already, just like region, score and format
        if (formattedDate.length() > 4)
            specRow(specs, rowCount, "Uitgebracht", formattedDate);
        if (!g.language.equals("—") && !g.language.isEmpty())
            specRow(specs, rowCount, "Talen", g.language);
        String release = own != null && !own.torrentName.isEmpty() ? own.torrentName
                : (g.guide && !g.edition.isEmpty() ? g.edition : "");
        boolean singleDuplicateFile = own != null && own.files.size() == 1 && !release.isEmpty()
                && (own.files.get(0).equalsIgnoreCase(release)
                        || OwnedRoms.stripExt(own.files.get(0)).equalsIgnoreCase(OwnedRoms.stripExt(release)));
        if (!release.isEmpty() && !singleDuplicateFile)
            specRow(specs, rowCount, "Bestand", release);
        if (own != null && !own.files.isEmpty()) {
            String fText;
            if (own.files.size() == 1)
                fText = own.files.get(0);
            else {
                StringBuilder sb = new StringBuilder(own.files.size() + " bestanden\n");
                for (int i = 0; i < Math.min(3, own.files.size()); i++) {
                    if (i > 0) sb.append('\n');
                    sb.append("• ").append(own.files.get(i));
                }
                if (own.files.size() > 3)
                    sb.append("\n… en ").append(own.files.size() - 3).append(" meer");
                fText = sb.toString();
            }
            specRow(specs, rowCount, own.files.size() == 1 ? "Bestand" : "Bestanden", fText);
        } else if (!g.file.isEmpty() && !g.file.equalsIgnoreCase(release)) {
            specRow(specs, rowCount, "Bestand", g.file);
        }
        // the row "ROM-map & opties" already names the folder
        if (m.store == null)
            specRow(specs, rowCount, "Opslagmap", dest + " · " + zip);
        else if (!m.dual() && "7z".equals(Systems.ext(g.file)))
            specRow(specs, rowCount, "Archief",
                    Systems.keep(m.prefs, g.system)
                            ? "7Z-archief blijft behouden voor " + Systems.label(g.system) + "."
                            : "7Z-archief wordt automatisch uitgepakt voor " + Systems.label(g.system) + ".");
        if (meta != null && !meta.emulator.isEmpty())
            specRow(specs, rowCount, "Emulator-tip", meta.emulator);
        String dlMethod = DownloadMethod.current(m.prefs);
        specRow(specs, rowCount, "Methode",
                DownloadMethod.TORBOX.equals(dlMethod) ? "TorBox · " + (linked ? "Gekoppeld ✓" : "Nog niet gekoppeld")
                        : DownloadMethod.DIRECT.equals(dlMethod) ? "Direct (Turbo HTTPS)"
                        : linked ? "Automatisch · Direct & TorBox ✓" : "Automatisch · Direct (Turbo HTTPS)");
        addSection(specs, -1, -2, 18);

        // 4. More games, standing on a ruler
        if (meta != null && !meta.related.isEmpty()) {
            boolean allSame = true;
            for (BlueRoms.Offer rel : meta.related)
                if (!g.system.equals(rel.system)) {
                    allSame = false;
                    break;
                }
            addHeading(allSame ? "Meer op " + Systems.label(g.system) : "Misschien ook leuk", null);
            LinearLayout row = strip(4);
            for (int i = 0; i < meta.related.size(); i++) {
                final BlueRoms.Offer rel = meta.related.get(i);
                Plankspel spel = new Plankspel(rel, i == 0, i == meta.related.size() - 1);
                spel.setContentDescription(spel.titel + " · " + Systems.label(rel.system));
                spel.setOnClickListener(v -> new Store(m, Store.singleGroup(rel.game())).open());
                row.addView(spel, new LayoutParams(dp(122), dp(178)));
            }
        }
    }

    /** A strip that scrolls sideways, as wide as the page itself. */
    private LinearLayout strip(int onder) {
        HorizontalScrollView hs = new HorizontalScrollView(m);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(false);
        hs.setOverScrollMode(OVER_SCROLL_NEVER);
        LinearLayout row = new LinearLayout(m);
        hs.addView(row, new ViewGroup.LayoutParams(-2, -2));
        addSection(hs, -1, -2, onder);
        return row;
    }

    private void addHeading(String title, String badge) {
        LinearLayout head = ui.line(false);
        TextView tv = ui.label(title, display, 20, Papier.inkt);
        head.addView(tv, new LayoutParams(-2, -2));
        if (badge != null && !badge.isEmpty()) {
            TextView pill = ui.label(badge, bold, 14, Papier.inkt);
            pill.setBackground(new Papier.Blad(Papier.kaart, Papier.rand, dp(5), 0));
            pill.setPadding(dp(8), dp(2), dp(8), dp(2));
            LayoutParams bp = new LayoutParams(-2, -2);
            bp.leftMargin = dp(9);
            head.addView(pill, bp);
        }
        addSection(head, -1, -2, 8);
    }

    private void addSection(View v, int w, int h, int bottomMarginDp) {
        LayoutParams lp = new LayoutParams(w, h);
        lp.bottomMargin = dp(bottomMarginDp);
        addView(v, lp);
    }

    private void specRow(LinearLayout parent, int[] count, String label, String value) {
        if (count[0] > 0) {
            View div = new View(m);
            div.setBackgroundColor(Papier.lijn);
            parent.addView(div, new LayoutParams(-1, Math.round(Papier.korrel)));
        }
        count[0]++;
        LinearLayout row = ui.line(false);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(10), 0, dp(10));
        TextView k = ui.label(label, bold, 15, Papier.inkt2);
        k.setPadding(0, 0, dp(10), 0);
        row.addView(k, new LayoutParams(dp(108), -2));
        TextView v = ui.label(value, bold, 16, Papier.inkt);
        v.setLineSpacing(dp(2), 1);
        v.setMaxLines(6);
        v.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(v, new LayoutParams(0, -2, 1));
        parent.addView(row, new LayoutParams(-1, -2));
    }

    private void refreshLoadedImages(Game g, BlueRoms.Details d) {
        if (d == null)
            return;
        for (String u : d.screenshots)
            updateImageTag(u);
        for (String u : d.covers)
            updateImageTag(u);
        for (BlueRoms.Offer rel : d.related)
            updateImageTag(rel.cover);
    }

    private void updateImageTag(String url) {
        if (url == null || url.isEmpty())
            return;
        View v = findViewWithTag("img:" + url);
        if (v != null)
            v.invalidate();
        View art = findViewWithTag("art:" + url);
        if (art != null)
            art.invalidate();
    }

    /** Full-screen MediaLightbox without overwriting m.current or losing the scroll position. */
    private void lightbox(List<String> urls, int start, String title) {
        MediaLightbox.open(m, urls, start, title, null);
    }

    /** Runs across a strip of squared paper until the details have arrived. */
    private final class Laadstrook extends View {
        Laadstrook() {
            super(m);
            setContentDescription("Spelgegevens en schermafbeeldingen laden");
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.px(c), w = getWidth(), h = getHeight(), maat = 16 * px, lat = h - px * 7;
            long nu = SystemClock.uptimeMillis();
            boolean loop = Motion.enabled();
            Papier.balk(c, new RectF(0, lat, w, lat + px * 5), -1, Papier.accent);
            String t = "Foto's en gegevens komen eraan…";
            // he runs in the room after the words
            float van = Math.min(w * .8f, Spelblad.breed(t, dp(16), bold) + maat * .8f);
            float x = loop ? van + nu % 2600 / 2600f * (w + maat - van) : w * .85f;
            text(c, t, 0, lat / 2, dp(16), w, Papier.inkt2, bold, false);
            Dop.klein(c, Dop.REN, Dop.tik(Dop.STAP), x, lat, maat, false);
            if (loop && isShown())
                Motion.straks(this, 60);
        }
    }

    /** One instant photo, slightly crooked. */
    private final class Polaroid extends View {
        final String url;
        final int nr;
        private final Media.Weer weer = new Media.Weer();
        Polaroid(String url, int nr) {
            super(m);
            this.url = url;
            this.nr = nr;
            setTag("img:" + url);
            setSoundEffectsEnabled(false);
            if (Media.getUrl(url) == null)
                Media.loadUrl(m, url, () -> updateImageTag(url));
        }
        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.px(c);
            Bitmap b = Media.getUrl(url);
            if (b == null)
                weer.vraag(m, this, url);
            float in = b == null ? 1 : Media.alphaUrl(url) / 255f, groei = isPressed() ? .96f : 1;
            RectF r = new RectF(dp(6), dp(11), getWidth() - dp(9), getHeight() - dp(9));
            c.scale(groei, groei, r.centerX(), r.centerY());
            Papier.foto(c, b, r, new float[] {-1.6f, 1.2f, -.7f, 1.8f}[nr % 4], nr % 4 == 0 ? Papier.accent : TAPE[nr % 4], in);
            if (b == null && Media.loadingUrl(url)) {
                Papier.balk(c, new RectF(r.left + dp(14), r.bottom - px * 5, r.right - dp(14), r.bottom - px * 2), -1, Papier.accent);
                if (Motion.enabled())
                    Motion.straks(this, 90);
            }
            if (in < 1)
                postInvalidateOnAnimation();
        }
    }

    /** A cover on its piece of the ruler, with its name below. */
    private final class Plankspel extends View {
        final BlueRoms.Offer rel;
        final String titel;
        final boolean eerste, laatste;
        private final Media.Weer weer = new Media.Weer();
        Plankspel(BlueRoms.Offer rel, boolean eerste, boolean laatste) {
            super(m);
            this.rel = rel;
            this.titel = displayTitle(rel.game());
            this.eerste = eerste;
            this.laatste = laatste;
            setTag("art:" + rel.cover);
            setSoundEffectsEnabled(false);
            if (!rel.cover.isEmpty() && Media.getUrl(rel.cover) == null)
                Media.loadUrl(m, rel.cover, () -> updateImageTag(rel.cover));
        }
        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.px(c), w = getWidth(), lat = Math.round(dp(122) / px) * px, lh = px * 5;
            Bitmap b = Media.getUrl(rel.cover);
            if (b == null)
                weer.vraag(m, this, rel.cover);
            boolean load = b == null && Media.loadingUrl(rel.cover);
            int a = b == null ? 255 : Media.alphaUrl(rel.cover);
            float v = b == null ? .74f : Math.max(.5f, Math.min(1.5f, b.getWidth() / (float) b.getHeight()));
            float ho = Math.min(dp(112), dp(104) / v), br = ho * v, l = Math.round((w - br) / 2 / px) * px;
            RectF r = new RectF(l, lat - ho, l + br, lat);
            // the ruler runs on through all the games
            c.save();
            c.clipRect(0, 0, w, getHeight());
            Papier.liniaal(c, eerste ? 0 : -px * 16 * 4, lat, laatste ? w - px * 3 : w + px * 16, lh);
            c.restore();
            c.save();
            if (isPressed())
                c.scale(.95f, .95f, r.centerX(), r.bottom);
            c.drawRect(r.right, r.top + px, r.right + px * 2, r.bottom, fill(Papier.rand));
            c.drawRect(r.left - px, r.top - px, r.right + px, r.bottom, fill(Papier.rand));
            if (b != null) {
                c.drawRect(r, fill(Papier.kaart));
                Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
                p.setAlpha(a);
                c.drawBitmap(b, null, r, p);
            } else {
                c.drawRect(r, fill(mix(Papier.kaart, systemColor(rel.system), .22f)));
                Papier.console(c, rel.system, r.centerX(), r.centerY(), br * .62f);
            }
            c.restore();
            if (!rel.system.equals(m.currentGame == null ? "" : m.currentGame.system))
                Papier.etiket(c, null, shortCode(rel.system), r.left - px, r.top + dp(7), dp(18), Papier.strook, Papier.strookTekst, br);
            lines(c, titel, w / 2, lat + lh + dp(22), w - dp(12), dp(36), dp(15), 2, Papier.inkt, bold);
            if ((a < 255 || load) && Motion.enabled())
                if (load)
                    Motion.straks(this, 120);
                else
                    postInvalidateOnAnimation();
        }
    }
}
