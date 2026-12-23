package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Rich scrollable Nintendo eShop / Play Store showcase footer for SoloPage game pages. */
final class StoreDetail extends LinearLayout {
    final Main m;
    final Sheets ui;
    String signature = "";

    StoreDetail(Main owner) {
        super(owner);
        m = owner;
        ui = owner.sheets;
        setOrientation(VERTICAL);
        setPadding(0, ui.dp(10), 0, ui.dp(18));
        bind();
    }

    private int dp(float v) {
        return ui.dp(v);
    }

    private ViewOutlineProvider roundOutline(float radiusDp) {
        return new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(radiusDp));
            }
        };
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
        BlueRoms.Details d = g.blue == null ? null : g.blue.details;
        Scraper.Match sc = Scraper.info(g);
        boolean linked = m.vault.has(Vault.ACCOUNT);
        String dest = Systems.path(m.prefs, g.system);
        String zip = Systems.keep(m.prefs, g.system) ? "ZIP bewaren" : "ZIP uitpakken";
        boolean loading = g.blue != null && !g.offline && d == null;

        String nextSig = night + "|" + g.key() + "|" + (d != null) + "|" + loading + "|"
                + sc.id + "|" + sc.text.length() + "|" + g.bytes + "|" + g.region + "|"
                + g.language + "|" + g.file + "|" + g.author + "|" + linked + "|" + dest + "|" + zip
                + "|" + (d == null ? 0 : d.screenshots.size() + d.covers.size() * 10 + d.related.size() * 100);
        if (nextSig.equals(signature)) {
            refreshLoadedImages(g, d);
            return;
        }
        signature = nextSig;
        removeAllViews();

        // 1. Subtle loading pill while BlueRoms /game/ metadata loads
        if (loading) {
            LinearLayout loadCard = ui.line(false);
            loadCard.setGravity(Gravity.CENTER_VERTICAL);
            loadCard.setBackground(ui.shape(surface, 16, border));
            loadCard.setPadding(dp(14), dp(10), dp(14), dp(10));
            ProgressBar pb = new ProgressBar(m);
            pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(tint));
            loadCard.addView(pb, dp(18), dp(18));
            TextView txt = ui.label("Spelgegevens en schermafbeeldingen laden…", bold, 12, soft);
            txt.setPadding(dp(10), 0, 0, 0);
            loadCard.addView(txt, new LayoutParams(0, -2, 1));
            addSection(loadCard, 8);
        }

        // 2. 4-Column Store Highlights Strip
        List<String[]> stats = new ArrayList<>();
        String rawScore = g.blue != null
                ? (d != null && !d.score.isEmpty() ? d.score : g.blue.score) : "";
        String score = formatBadgeScore(rawScore);
        if (!score.isEmpty())
            stats.add(new String[] {score, "Score", "gold"});
        String sizeLabel = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
        if (!sizeLabel.isEmpty())
            stats.add(new String[] {sizeLabel, "Grootte", ""});
        if (!g.region.equals("—") && !g.region.isEmpty())
            stats.add(new String[] {g.region, "Regio", ""});
        else
            stats.add(new String[] {shortCode(g.system), "Platform", ""});
        String rawDate = d != null && !d.date.isEmpty() ? d.date : g.blue != null ? g.blue.date : "";
        if (rawDate.length() >= 4)
            stats.add(new String[] {rawDate.substring(0, 4), "Jaar", ""});
        else if (!g.file.isEmpty() && g.file.contains("."))
            stats.add(new String[] {Systems.ext(g.file).toUpperCase(Locale.ROOT), "Formaat", ""});

        if (stats.size() >= 2) {
            LinearLayout strip = ui.line(false);
            strip.setBackground(ui.shape(surface, 14, border));
            strip.setPadding(dp(6), dp(12), dp(6), dp(12));
            for (int i = 0; i < stats.size(); i++) {
                if (i > 0) {
                    View div = new View(m);
                    div.setBackgroundColor(border);
                    strip.addView(div, new LayoutParams(dp(1), dp(30)));
                }
                String[] st = stats.get(i);
                LinearLayout col = ui.line(true);
                col.setGravity(Gravity.CENTER);
                boolean isGold = "gold".equals(st[2]);
                boolean isSize = "Grootte".equals(st[1]);
                TextView val = ui.label(isGold ? "★ " + st[0] : st[0],
                        black, 14,
                        isGold ? (night ? 0xfffcd34d : 0xffb45309) : ink);
                val.setGravity(Gravity.CENTER);
                val.setSingleLine(true);
                val.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(val, -1, -2);
                TextView lbl = ui.label(st[1], bold, 11, soft);
                lbl.setGravity(Gravity.CENTER);
                lbl.setPadding(0, dp(3), 0, 0);
                col.addView(lbl, -1, -2);
                strip.addView(col, new LayoutParams(0, -2, 1));
            }
            addSection(strip, 16);
        }

        // 3. Schermafbeeldingen Carousel (falls back to extra covers if no screenshots exist)
        List<String> gallery = new ArrayList<>();
        final String galleryTitle = d != null && !d.screenshots.isEmpty() ? "Schermafbeeldingen"
                : "Hoezen";
        if (d != null && !d.screenshots.isEmpty())
            gallery.addAll(d.screenshots);
        else if (d != null && d.covers.size() > 1)
            gallery.addAll(d.covers);
        if (!gallery.isEmpty()) {
            addHeading(galleryTitle, String.valueOf(gallery.size()));
            HorizontalScrollView hs = new HorizontalScrollView(m);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setHorizontalFadingEdgeEnabled(true);
            hs.setFadingEdgeLength(dp(26));
            hs.setClipToPadding(false);
            hs.setPadding(0, dp(2), 0, dp(4));
            hs.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
            LinearLayout row = ui.line(false);
            row.setPadding(dp(2), 0, dp(16), 0);
            int cardW = dp(224), cardH = dp(132);
            for (int i = 0; i < gallery.size(); i++) {
                final String url = gallery.get(i);
                final int idx = i;
                FrameLayout frame = new FrameLayout(m);
                frame.setBackground(ui.shape(mix(0xff12192b, accent(g), .32f), 14, border));
                frame.setOutlineProvider(roundOutline(14));
                frame.setClipToOutline(true);
                frame.setElevation(dp(3));
                ImageView iv = new ImageView(m);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setTag("img:" + url);
                Bitmap cached = Media.getUrl(url);
                if (cached != null)
                    iv.setImageBitmap(cached);
                else
                    Media.loadUrl(m, url, () -> updateImageTag(url));
                frame.addView(iv, new FrameLayout.LayoutParams(-1, -1));
                View rim = new View(m);
                rim.setBackground(ui.shape(0x00000000, 14, night ? 0x33ffffff : 0x260f172a));
                frame.addView(rim, new FrameLayout.LayoutParams(-1, -1));
                frame.setContentDescription(galleryTitle + " " + (i + 1) + " van " + gallery.size());
                Motion.pressable(frame, .96f);
                frame.setOnClickListener(v -> lightbox(gallery, idx, galleryTitle));
                LayoutParams fp = new LayoutParams(cardW, cardH);
                if (i > 0)
                    fp.leftMargin = dp(10);
                row.addView(frame, fp);
            }
            hs.addView(row, new ViewGroup.LayoutParams(-2, -2));
            addSection(hs, 16);
        }

        // 3b. Clean 2-button Store Quick-Actions Strip (favorite lives once in the top-right hero corner!)
        if (m.store != null) {
            LinearLayout qa = ui.line(false);
            String[] qaLabels = {"Bronnen", "Map & opties"};
            Runnable[] qaRuns = {
                () -> {
                    if (m.store != null)
                        m.store.sourcesSheet();
                },
                () -> {
                    if (m.store != null)
                        m.store.info();
                }
            };
            for (int i = 0; i < 2; i++) {
                TextView btn = ui.label(qaLabels[i], black, 13, ink);
                btn.setGravity(Gravity.CENTER);
                btn.setMinHeight(dp(48));
                btn.setMinimumHeight(dp(48));
                btn.setBackground(ui.shape(surface, 14, border));
                btn.setPadding(dp(12), 0, dp(12), 0);
                btn.setSingleLine(true);
                btn.setEllipsize(TextUtils.TruncateAt.END);
                final int which = i;
                Motion.pressable(btn, .95f);
                btn.setOnClickListener(v -> qaRuns[which].run());
                LayoutParams qp = new LayoutParams(0, -2, 1);
                if (i > 0)
                    qp.leftMargin = dp(10);
                qa.addView(btn, qp);
            }
            addSection(qa, 16);
        }

        // 4. Over dit spel & Spelgegevens Card
        addHeading("Over dit spel", null);
        String story = sc.text.trim();
        if (!story.isEmpty()) {
            TextView descCard = ui.label(story, body, 14, ink);
            descCard.setLineSpacing(dp(3), 1f);
            descCard.setBackground(ui.shape(surface, 14, border));
            descCard.setPadding(dp(14), dp(12), dp(14), dp(12));
            addSection(descCard, 10);
        }

        LinearLayout specs = ui.line(true);
        specs.setBackground(ui.shape(surface, 14, border));
        specs.setPadding(dp(14), dp(4), dp(14), dp(4));
        int[] rowCount = {0};
        specRow(specs, rowCount, "Platform", Systems.label(g.system), ink, null);
        if (d != null && !d.genre.isEmpty())
            specRow(specs, rowCount, "Genre", d.genre, ink, null);
        String dev = d != null && !d.developer.isEmpty() ? d.developer : g.author;
        if (!dev.isEmpty())
            specRow(specs, rowCount, "Ontwikkelaar", dev, ink, null);
        if (d != null && !d.publisher.isEmpty())
            specRow(specs, rowCount, "Uitgever", d.publisher, ink, null);
        String formattedDate = BlueRoms.formatDate(rawDate);
        if (!formattedDate.isEmpty())
            specRow(specs, rowCount, "Uitgebracht", formattedDate, ink, null);
        if (!g.region.equals("—") && !g.region.isEmpty())
            specRow(specs, rowCount, "Regio", g.region, ink, null);
        if (!g.language.equals("—") && !g.language.isEmpty())
            specRow(specs, rowCount, "Talen", g.language, ink, null);
        String release = d != null && !d.torrentName.isEmpty() ? d.torrentName
                : (g.guide && !g.edition.isEmpty() ? g.edition : "");
        if (!release.isEmpty())
            specRow(specs, rowCount, "Uitgave", release, ink, null);
        if (d != null && !d.files.isEmpty()) {
            String fText;
            if (d.files.size() == 1)
                fText = d.files.get(0);
            else {
                StringBuilder sb = new StringBuilder(d.files.size() + " bestanden\n");
                for (int i = 0; i < Math.min(3, d.files.size()); i++) {
                    if (i > 0) sb.append('\n');
                    sb.append("• ").append(d.files.get(i));
                }
                if (d.files.size() > 3)
                    sb.append("\n… en ").append(d.files.size() - 3).append(" meer");
                fText = sb.toString();
            }
            specRow(specs, rowCount, "Bestanden", fText, ink, null);
        } else if (!g.file.isEmpty()) {
            specRow(specs, rowCount, "Bestand", g.file, ink, null);
        }
        boolean hasFolder = m.prefs.contains("map." + g.system) || m.prefs.contains("map." + Systems.ROOT);
        specRow(specs, rowCount, "Opslagmap", dest + " · " + zip + " ›", tint,
                () -> {
                    if (!hasFolder)
                        m.folderGuide(() -> {
                            resetSignature();
                            bind();
                        });
                    else
                        m.platforms.details(g.system);
                });
        if (d != null && !d.emulator.isEmpty())
            specRow(specs, rowCount, "Emulator-tip", d.emulator, ink, null);
        else if ("7z".equals(Systems.ext(g.file)) && g.system.matches("PS2|GC|Wii|PS1|PSP|DC|Saturn|3DS"))
            specRow(specs, rowCount, "Emulator-tip",
                    "7z-archief: pak indien nodig eenmalig uit (bijv. met ZArchiver) voor "
                            + Systems.label(g.system) + ".",
                    soft, null);
        if (linked)
            specRow(specs, rowCount, "Downloadroute", "TorBox · Gekoppeld ✓", OK, null);
        else
            specRow(specs, rowCount, "Downloadroute", "TorBox · Inloggen in 10 sec ›", 0xff6d5bd0,
                    () -> TorBoxSetup.open(m, () -> {
                        if (m.store != null)
                            m.store.show();
                    }));
        addSection(specs, 16);

        // 5. Misschien ook leuk / Meer op <Platform> Carousel
        if (d != null && !d.related.isEmpty()) {
            addHeading("Meer op " + Systems.label(g.system), null);
            HorizontalScrollView hs = new HorizontalScrollView(m);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setHorizontalFadingEdgeEnabled(true);
            hs.setFadingEdgeLength(dp(26));
            hs.setClipToPadding(false);
            hs.setPadding(0, dp(2), 0, dp(4));
            hs.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
            LinearLayout row = ui.line(false);
            row.setPadding(dp(2), 0, dp(16), 0);
            int cardW = dp(116), coverH = dp(116);
            for (int i = 0; i < d.related.size(); i++) {
                final BlueRoms.Offer rel = d.related.get(i);
                LinearLayout card = ui.line(true);
                card.setBackground(ui.shape(surface, 13, border));
                card.setOutlineProvider(roundOutline(13));
                card.setClipToOutline(true);
                card.setElevation(dp(2));

                FrameLayout artWrap = new FrameLayout(m);
                View artView = new View(m) {
                    @Override
                    protected void onDraw(Canvas c) {
                        RectF bay = new RectF(0, 0, getWidth(), getHeight());
                        Bitmap b = Media.getUrl(rel.cover);
                        int a = b == null ? 255 : Media.alphaUrl(rel.cover);
                        boolean load = b == null && Media.loadingUrl(rel.cover);
                        drawArt(c, b, Media.ambientUrl(rel.cover), rel.system, bay, .05f, a, load, true);
                        if (Motion.enabled() && (a < 255 || load))
                            postInvalidateOnAnimation();
                    }
                };
                artView.setTag("art:" + rel.cover);
                if (!rel.cover.isEmpty() && Media.getUrl(rel.cover) == null)
                    Media.loadUrl(m, rel.cover, () -> updateImageTag(rel.cover));
                artWrap.addView(artView, new FrameLayout.LayoutParams(-1, -1));

                TextView badge = ui.label(shortCode(rel.system), black, 10, WHITE);
                badge.setBackground(ui.shape(systemColor(rel.system), 8, 0));
                badge.setPadding(dp(6), dp(2), dp(6), dp(2));
                FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2);
                bp.leftMargin = dp(5);
                bp.topMargin = dp(5);
                artWrap.addView(badge, bp);
                card.addView(artWrap, new LayoutParams(-1, coverH));

                TextView title = ui.label(displayTitle(rel.game()), black, 11, ink);
                title.setMaxLines(2);
                title.setEllipsize(TextUtils.TruncateAt.END);
                title.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
                title.setPadding(dp(6), dp(5), dp(6), dp(6));
                card.addView(title, new LayoutParams(-1, dp(42)));

                Motion.pressable(card, .95f);
                card.setOnClickListener(v -> {
                    Game nextGame = rel.game();
                    new Store(m, Store.singleGroup(nextGame)).open();
                });
                LayoutParams cp = new LayoutParams(cardW, -2);
                if (i > 0)
                    cp.leftMargin = dp(10);
                row.addView(card, cp);
            }
            hs.addView(row, new ViewGroup.LayoutParams(-2, -2));
            addSection(hs, 6);
        }
    }

    private void addHeading(String title, String badge) {
        LinearLayout head = ui.line(false);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = ui.label(title, display, 16, ink);
        head.addView(tv, new LayoutParams(-2, -2));
        if (badge != null && !badge.isEmpty()) {
            TextView pill = ui.label(badge, bold, 11, soft);
            pill.setBackground(ui.shape(button, 10, border));
            pill.setPadding(dp(9), dp(2), dp(9), dp(2));
            LayoutParams bp = new LayoutParams(-2, -2);
            bp.leftMargin = dp(8);
            head.addView(pill, bp);
        }
        addSection(head, 8);
    }

    private void addSection(View v, int bottomMarginDp) {
        LayoutParams lp = new LayoutParams(-1, -2);
        lp.bottomMargin = dp(bottomMarginDp);
        addView(v, lp);
    }

    private void specRow(LinearLayout parent, int[] count, String label, String value, int valueColor,
            Runnable tap) {
        if (count[0] > 0) {
            View div = new View(m);
            div.setBackgroundColor(border);
            parent.addView(div, new LayoutParams(-1, dp(1)));
        }
        count[0]++;
        LinearLayout row = ui.line(false);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(10), 0, dp(10));
        TextView k = ui.label(label, bold, 12, soft);
        k.setPadding(0, dp(1), dp(10), 0);
        row.addView(k, new LayoutParams(dp(106), -2));
        TextView v = ui.label(value, bold, 13, valueColor);
        v.setGravity(Gravity.END);
        v.setMaxLines(6);
        v.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(v, new LayoutParams(0, -2, 1));
        if (tap != null)
            row.setOnClickListener(x -> tap.run());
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
        Bitmap b = Media.getUrl(url);
        if (b == null)
            return;
        View v = findViewWithTag("img:" + url);
        if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            boolean fresh = iv.getDrawable() == null;
            iv.setImageBitmap(b);
            if (fresh)
                Motion.fadeIn(iv);
        }
        View art = findViewWithTag("art:" + url);
        if (art != null)
            art.invalidate();
    }

    /** Full-screen child lightbox dialog without overwriting m.current or losing scroll position. */
    private void lightbox(List<String> urls, int start, String title) {
        final int[] idx = {Math.max(0, Math.min(urls.size() - 1, start))};
        LinearLayout box = ui.line(true);
        box.setBackgroundColor(0xff0b0f18);
        box.setPadding(dp(12), dp(12), dp(12), dp(12));

        LinearLayout top = ui.line(false);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView counter = ui.label("", pixel, 13, WHITE);
        top.addView(counter, new LayoutParams(0, -2, 1));
        TextView close = ui.label("Sluiten", black, 14, WHITE);
        close.setGravity(Gravity.CENTER);
        close.setMinHeight(dp(48));
        close.setMinimumHeight(dp(48));
        close.setBackground(ui.shape(0xff252d40, 14, 0xff3b4c68));
        close.setPadding(dp(16), 0, dp(16), 0);
        top.addView(close, -2, -2);
        box.addView(top, -1, -2);

        ImageView image = new ImageView(m);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setMinimumHeight(dp(240));
        LayoutParams imgLp = new LayoutParams(-1, 0, 1);
        imgLp.topMargin = dp(10);
        imgLp.bottomMargin = dp(10);
        box.addView(image, imgLp);

        LinearLayout nav = ui.line(false);
        nav.setGravity(Gravity.CENTER);
        TextView prev = ui.label("‹  Vorige", black, 14, WHITE);
        prev.setGravity(Gravity.CENTER);
        prev.setMinHeight(dp(48));
        prev.setMinimumHeight(dp(48));
        prev.setBackground(ui.shape(0xff252d40, 14, 0));
        prev.setPadding(dp(16), 0, dp(16), 0);
        TextView next = ui.label("Volgende  ›", black, 14, WHITE);
        next.setGravity(Gravity.CENTER);
        next.setMinHeight(dp(48));
        next.setMinimumHeight(dp(48));
        next.setBackground(ui.shape(SEA, 14, 0));
        next.setPadding(dp(16), 0, dp(16), 0);
        if (urls.size() > 1) {
            nav.addView(prev, new LayoutParams(0, -2, 1));
            View gap = new View(m);
            nav.addView(gap, dp(10), 1);
            nav.addView(next, new LayoutParams(0, -2, 1));
            box.addView(nav, -1, -2);
        }

        Runnable show = () -> {
            String u = urls.get(idx[0]);
            counter.setText(title + "  " + (idx[0] + 1) + " / " + urls.size());
            Bitmap b = Media.getUrl(u);
            image.setImageBitmap(b);
            if (b != null)
                Motion.fadeIn(image);
            else
                Media.loadUrl(m, u, () -> {
                    if (urls.get(idx[0]).equals(u)) {
                        image.setImageBitmap(Media.getUrl(u));
                        Motion.fadeIn(image);
                    }
                });
        };
        Motion.pressable(close, .94f);
        Motion.pressable(prev, .95f);
        Motion.pressable(next, .95f);
        prev.setOnClickListener(v -> {
            idx[0] = Math.floorMod(idx[0] - 1, urls.size());
            show.run();
        });
        next.setOnClickListener(v -> {
            idx[0] = Math.floorMod(idx[0] + 1, urls.size());
            show.run();
        });

        AlertDialog viewer = new AlertDialog.Builder(m, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
                .setView(box)
                .create();
        close.setOnClickListener(v -> viewer.dismiss());
        show.run();
        viewer.show();
    }
}
