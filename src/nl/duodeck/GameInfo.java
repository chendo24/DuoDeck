package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * True Dual-Screen "Spelgegevens" (Game Dossier & Interactive Photo Gallery) for DuoShop.
 * Top screen: huge framed cinema view of the currently selected screenshot/cover on an ambient
 * blurred backdrop + deep structured dossier (developer, publisher, region, languages, emulator tip,
 * archive contents & ROM-map status) + working [Y] favorite & [X] fullscreen cues.
 * Bottom screen: synchronized interactive photo filmstrip (D-pad / L1 / R1 / touch), synopsis &
 * archive contents card, and related games / quick actions strip.
 */
final class GameInfo {
    static final String TITLE = "Spelgegevens";

    static final class Photo {
        final String url;
        final String caption;
        final boolean cover;

        Photo(String url, String caption, boolean cover) {
            this.url = url;
            this.caption = caption;
            this.cover = cover;
        }
    }

    static final class QuickCard {
        final String iconKey;
        final String title;
        final String subtitle;
        final int accentColor;
        final BlueRoms.Offer related;
        final Runnable action;

        QuickCard(String iconKey, String title, String subtitle, int accentColor,
                BlueRoms.Offer related, Runnable action) {
            this.iconKey = iconKey;
            this.title = title;
            this.subtitle = subtitle;
            this.accentColor = accentColor;
            this.related = related;
            this.action = action;
        }
    }

    final Main m;
    final Store store;
    final List<Photo> photos = new ArrayList<>();
    final List<QuickCard> quickCards = new ArrayList<>();
    final Showcase.HitMap topHits = new Showcase.HitMap();
    final RectF fullscreenPillRect = new RectF();
    final List<View> duoQuickThumbs = new ArrayList<>();
    final List<View> soloShotViews = new ArrayList<>();
    boolean soloFullScreenMounted;
    boolean soloPhoneLayout;

    AlertDialog dialog;
    int photoIndex = 0;
    int focusZone = 0; // 0 = photo filmstrip, 1 = quick/related cards, 2 = footer (owned by Remote.buttonFocus)
    int cardIndex = 0;

    // Live Duo bottom panel references
    LinearLayout duoRoot;
    HorizontalScrollView duoPhotoScroll;
    LinearLayout duoPhotoStrip;
    final List<FrameLayout> duoThumbViews = new ArrayList<>();
    final List<ImageView> duoThumbImages = new ArrayList<>();
    TextView duoGalleryCount;
    LinearLayout duoQuickRow;
    final List<View> duoQuickViews = new ArrayList<>();
    LinearLayout soloBody;
    ScrollView soloScroll;
    HorizontalScrollView soloPhotoScroll;
    final List<FrameLayout> soloPhotoFrames = new ArrayList<>();
    View soloPageRoot, soloFavBtn;
    TextView soloBackBtn;

    GameInfo(Main owner, Store st) {
        m = owner;
        store = st;
    }

    static void open(Main m, Store store) {
        if (m == null || store == null)
            return;
        GameInfo mgr = new GameInfo(m, store);
        m.gameInfoMgr = mgr;
        mgr.show();
    }

    boolean visible() {
        if (m.gameInfoMgr != this || m.current == null || !m.current.isShowing())
            return false;
        return dialog == null ? TITLE.equals(m.currentTitle) : m.current == dialog;
    }

    Game game() {
        return store.edition != null ? store.edition : store.base;
    }

    BlueRoms.Details details() {
        Game g = game();
        return g != null && g.blue != null ? g.blue.details : null;
    }

    void collectMediaAndCards() {
        photos.clear();
        quickCards.clear();
        Game g = game();
        BlueRoms.Details d = details();
        Set<String> seenUrls = new LinkedHashSet<>();

        // Prioritize live gameplay screenshots first so users immediately see real game footage,
        // followed by high-res box art covers!
        if (d != null && !d.screenshots.isEmpty()) {
            for (int i = 0; i < d.screenshots.size(); i++) {
                String u = d.screenshots.get(i);
                if (u != null && !u.isEmpty() && seenUrls.add(u))
                    photos.add(new Photo(u, "Schermafbeelding " + (i + 1), false));
            }
        }
        if (d != null && !d.covers.isEmpty()) {
            for (int i = 0; i < d.covers.size(); i++) {
                String u = d.covers.get(i);
                if (u != null && !u.isEmpty() && seenUrls.add(u))
                    photos.add(new Photo(u, i == 0 ? "Spelhoes" : "Hoes " + (i + 1), true));
            }
        }
        if (g != null && g.picture != null && !g.picture.isEmpty() && seenUrls.add(g.picture)) {
            photos.add(0, new Photo(g.picture, "Spelhoes", true));
        }

        if (photoIndex >= photos.size())
            photoIndex = Math.max(0, photos.size() - 1);

        // Preload gallery images & related game covers asynchronously
        for (int i = 0; i < Math.min(12, photos.size()); i++) {
            String u = photos.get(i).url;
            if (Media.getUrl(u) == null)
                Media.loadUrl(m, u, this::onImageLoaded);
        }

        // Build related-games strip ONLY when real related titles exist (never pad with duplicate Volledig scherm / Favoriet / Map tiles!)
        if (d != null && !d.related.isEmpty()) {
            for (int i = 0; i < Math.min(3, d.related.size()); i++) {
                final BlueRoms.Offer rel = d.related.get(i);
                if (rel.cover != null && !rel.cover.isEmpty() && Media.getUrl(rel.cover) == null)
                    Media.loadUrl(m, rel.cover, this::onImageLoaded);
                quickCards.add(new QuickCard("sys:" + rel.system,
                        Scene.displayTitle(rel.game()),
                        Systems.label(rel.system),
                        systemColor(rel.system), rel, () -> {
                    m.playSfx(SoundEngine.OPEN);
                    new Store(m, Store.singleGroup(rel.game())).open();
                }));
            }
        }
        if (cardIndex >= quickCards.size())
            cardIndex = Math.max(0, quickCards.size() - 1);
        if (quickCards.isEmpty() && focusZone == 1)
            focusZone = 0;
        if (photos.isEmpty() && focusZone == 0 && !quickCards.isEmpty())
            focusZone = 1;
    }

    void onDetailsLoaded() {
        if (!visible())
            return;
        collectMediaAndCards();
        rebuildDuoPanelContent();
        rebuildSoloContent();
        redrawTop();
    }

    private void onImageLoaded() {
        if (!visible())
            return;
        for (int i = 0; i < duoThumbImages.size() && i < photos.size(); i++) {
            Bitmap b = Media.getUrl(photos.get(i).url);
            if (b != null)
                duoThumbImages.get(i).setImageBitmap(b);
        }
        for (View v : duoQuickThumbs)
            v.invalidate();
        for (View v : soloShotViews)
            v.invalidate();
        redrawTop();
    }

    private void show() {
        m.store = store;
        collectMediaAndCards();
        if (details() == null && game() != null && game().blue != null && !game().offline)
            store.loadBlueDetails();

        View soloView = buildSoloContainer();
        AlertDialog.Builder b = m.dialog(TITLE).setView(soloView);
        dialog = m.show(b, false);
        if (!m.dual() || m.swapped)
            mountSoloFullScreen();
        if (m.nav.page != null)
            m.nav.page.reopen = () -> GameInfo.open(m, store);
        dialog.setOnDismissListener(d -> {
            if (m.gameInfoMgr == this)
                m.gameInfoMgr = null;
            if (m.current == dialog) {
                m.current = null;
                m.currentGame = null;
                m.versions = null;
                m.nav.page = null;
                m.primary.refresh();
                if (m.second != null)
                    m.second.refresh();
            }
        });
    }

    private void ensureLoaded(Photo p) {
        if (p != null && p.url != null && !p.url.isEmpty()
                && Media.getUrl(p.url) == null && !Media.loadingUrl(p.url))
            Media.loadUrl(m, p.url, this::onImageLoaded);
    }

    void selectPhoto(int idx, boolean sfx) {
        if (photos.isEmpty())
            return;
        int next = Math.floorMod(idx, photos.size());
        if (next == photoIndex && sfx)
            return;
        photoIndex = next;
        ensureLoaded(photos.get(photoIndex));
        if (sfx)
            m.playSfx(SoundEngine.MOVE);
        updateDuoFocusVisuals();
        scrollDuoThumbIntoView();
        updateSoloPhotoHighlight();
        redrawTop();
    }

    void stepPhoto(int delta) {
        if (photos.size() <= 1)
            return;
        photoIndex = Math.floorMod(photoIndex + delta, photos.size());
        ensureLoaded(photos.get(photoIndex));
        m.playSfx(SoundEngine.TAB);
        updateDuoFocusVisuals();
        scrollDuoThumbIntoView();
        updateSoloPhotoHighlight();
        redrawTop();
    }

    void toggleFavorite() {
        store.toggleFavorite();
        if (!visible())
            return;
        collectMediaAndCards();
        rebuildDuoPanelContent();
        rebuildSoloContent();
        styleSoloFavBtn();
        redrawTop();
    }

    void refreshControls() {
        if (soloBackBtn != null)
            soloBackBtn.setText((m.controls.pad ? "B   " : "‹   ") + "Terug");
        if (soloFavBtn != null && soloFavBtn.getLayoutParams() != null) {
            int wantW = dp(m, m.controls.pad ? 72 : 44);
            if (soloFavBtn.getLayoutParams().width != wantW) {
                soloFavBtn.getLayoutParams().width = wantW;
                soloFavBtn.requestLayout();
            }
            soloFavBtn.invalidate();
        }
        rebuildSoloContent();
        updateDuoFocusVisuals();
        redrawTop();
    }

    boolean handleSoloKey(KeyEvent e) {
        if (!soloFullScreenMounted || dialog == null || !dialog.isShowing())
            return false;
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                stepPhoto(k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
            return true;
        }
        if (m.controls.isMediaKey(k)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                openLightbox();
            return true;
        }
        if (m.controls.isFavKey(k)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                toggleFavorite();
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                stepPhoto(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            // Strictly 1-button-1-function: [X] Volledig scherm opens lightbox, B closes; A never duplicates either!
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && soloScroll != null) {
                int delta = dp(m, k == KeyEvent.KEYCODE_DPAD_DOWN ? 108 : -108);
                soloScroll.smoothScrollBy(0, delta);
                m.playSfx(SoundEngine.MOVE);
            }
            return true;
        }
        return false;
    }

    private void updateSoloPhotoHighlight() {
        if (soloPhotoFrames.isEmpty())
            return;
        for (int i = 0; i < soloPhotoFrames.size(); i++) {
            FrameLayout f = soloPhotoFrames.get(i);
            boolean active = i == photoIndex;
            android.graphics.drawable.StateListDrawable fBg = new android.graphics.drawable.StateListDrawable();
            fBg.addState(new int[] {android.R.attr.state_focused},
                    round(m, night ? 0xff0d1322 : 0xff161c2a, 12, tint, 2.5f));
            fBg.addState(new int[0],
                    round(m, night ? 0xff0d1322 : 0xff161c2a, 12,
                            active ? GOLD : border, active ? 2.2f : 1f));
            f.setBackground(fBg);
        }
        if (soloPhotoScroll != null && photoIndex >= 0 && photoIndex < soloPhotoFrames.size()) {
            final View target = soloPhotoFrames.get(photoIndex);
            final int curIdx = photoIndex;
            soloPhotoScroll.post(() -> {
                if (visible() && target.getParent() instanceof ViewGroup) {
                    int x = curIdx == 0 ? 0
                            : Math.max(0, target.getLeft() - (soloPhotoScroll.getWidth() - target.getWidth()) / 2);
                    soloPhotoScroll.smoothScrollTo(x, 0);
                }
            });
        }
    }

    private void styleSoloFavBtn() {
        if (soloFavBtn == null)
            return;
        boolean starred = m.stars.contains(store.base.key());
        Sheets ui = m.sheets;
        android.graphics.drawable.StateListDrawable favBg = new android.graphics.drawable.StateListDrawable();
        if (!night && starred) {
            favBg.addState(new int[] {android.R.attr.state_focused}, ui.shape(WHITE, 14, GOLD));
            favBg.addState(new int[] {android.R.attr.state_pressed}, ui.shape(0xfffde8ea, 14, WHITE));
            favBg.addState(new int[0], ui.shape(WHITE, 14, 0x66ffffff));
        } else {
            favBg.addState(new int[] {android.R.attr.state_focused}, ui.shape(0x44ffffff, 14, WHITE));
            favBg.addState(new int[] {android.R.attr.state_pressed}, ui.shape(0x44ffffff, 14, WHITE));
            favBg.addState(new int[0], ui.shape(0x26ffffff, 14, 0x44ffffff));
        }
        soloFavBtn.setBackground(favBg);
        soloFavBtn.setContentDescription(starred ? "Verwijder uit favorieten" : "Bewaar als favoriet");
        soloFavBtn.invalidate();
    }

    void openLightbox() {
        Game g = game();
        List<String> urls = new ArrayList<>(photos.size());
        for (Photo p : photos)
            urls.add(p.url);
        Bitmap fb = g != null ? Media.get(g) : null;
        if (urls.isEmpty() && fb == null) {
            m.toast("Geen afbeeldingen beschikbaar voor dit spel.");
            return;
        }
        m.playSfx(SoundEngine.OPEN);
        MediaLightbox.open(m, urls, Math.max(0, Math.min(Math.max(0, urls.size() - 1), photoIndex)),
                g != null ? Scene.displayTitle(g) : TITLE, fb);
    }

    boolean handleTopTap(float ax, float ay) {
        if (!fullscreenPillRect.isEmpty() && fullscreenPillRect.contains(ax, ay)) {
            openLightbox();
            return true;
        }
        if (!topHits.cover.isEmpty() && topHits.cover.contains(ax, ay)) {
            openLightbox();
            return true;
        }
        if (!topHits.fav.isEmpty() && topHits.fav.contains(ax, ay)) {
            toggleFavorite();
            return true;
        }
        return Showcase.handleTap(m, topHits, game(), ax, ay);
    }

    void redrawTop() {
        m.invalidateTop(false);
    }

    private int dp(Context ctx, float n) {
        return Math.round(n * ctx.getResources().getDisplayMetrics().density);
    }

    private GradientDrawable round(Context ctx, int color, float rDp, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(ctx, rDp));
        if (strokeDp > 0 && strokeColor != 0)
            d.setStroke(dp(ctx, strokeDp), strokeColor);
        return d;
    }

    private Drawable focusFrame(Context ctx, int fillColor, float rDp) {
        int outerRing = night ? WHITE : SEA;
        int gapColor = night ? 0xff0c111d : WHITE;
        GradientDrawable outer = round(ctx, outerRing, rDp, 0, 0);
        GradientDrawable gap = round(ctx, gapColor, Math.max(4f, rDp - 1.8f), 0, 0);
        GradientDrawable core = round(ctx, fillColor, Math.max(4f, rDp - 3.0f), 0, 0);
        LayerDrawable layer = new LayerDrawable(new Drawable[] {outer, gap, core});
        int o = dp(ctx, 2.0f);
        int in = dp(ctx, 3.2f);
        layer.setLayerInset(1, o, o, o, o);
        layer.setLayerInset(2, in, in, in, in);
        return layer;
    }

    // -------------------------------------------------------------------------
    // DUO BOTTOM SCREEN PANEL (Mounted inside Remote)
    // -------------------------------------------------------------------------

    View buildDuoPanel(Context ctx) {
        duoRoot = new LinearLayout(ctx);
        duoRoot.setOrientation(LinearLayout.VERTICAL);
        duoRoot.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 4));
        rebuildDuoPanelContent();
        return duoRoot;
    }

    void rebuildDuoPanelContent() {
        if (duoRoot == null)
            return;
        Context ctx = duoRoot.getContext();
        duoRoot.removeAllViews();
        duoThumbViews.clear();
        duoThumbImages.clear();
        duoQuickViews.clear();
        duoQuickThumbs.clear();

        Game g = game();
        BlueRoms.Details d = details();
        boolean pad = m.controls.pad || m.dual();

        // 1. INTERACTIVE PHOTO FILMSTRIP SECTION (strictly photo selector; [X] Volledig scherm on top opens lightbox!)
        LinearLayout galHead = new LinearLayout(ctx);
        galHead.setOrientation(LinearLayout.HORIZONTAL);
        galHead.setGravity(Gravity.CENTER_VERTICAL);
        galHead.setPadding(dp(ctx, 4), 0, dp(ctx, 4), dp(ctx, 4));

        TextView galLbl = new TextView(ctx);
        galLbl.setText(photos.isEmpty()
                ? (store.blueLoading ? "Foto's laden…" : "Geen foto's")
                : "Foto's");
        galLbl.setTypeface(black);
        galLbl.setTextSize(12.5f);
        galLbl.setTextColor(ink);
        galHead.addView(galLbl, new LinearLayout.LayoutParams(0, -2, 1));

        duoGalleryCount = new TextView(ctx);
        duoGalleryCount.setTypeface(bold);
        duoGalleryCount.setTextSize(11f);
        duoGalleryCount.setTextColor(soft);
        if (pad && photos.size() > 1)
            duoGalleryCount.setText("L1 / R1");
        galHead.addView(duoGalleryCount, -2, -2);
        duoRoot.addView(galHead, new LinearLayout.LayoutParams(-1, -2));

        if (!photos.isEmpty()) {
            duoPhotoScroll = new Motion.FadingHScroll(ctx, 0, 22f);
            duoPhotoScroll.setHorizontalScrollBarEnabled(false);
            duoPhotoScroll.setHorizontalFadingEdgeEnabled(false);
            duoPhotoScroll.setFillViewport(true);
            duoPhotoScroll.setClipToPadding(false);
            duoPhotoScroll.setSoundEffectsEnabled(false);

            duoPhotoStrip = new LinearLayout(ctx);
            duoPhotoStrip.setOrientation(LinearLayout.HORIZONTAL);
            duoPhotoStrip.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            duoPhotoStrip.setPadding(dp(ctx, 4), dp(ctx, 2), dp(ctx, 4), dp(ctx, 4));

            int tw = dp(ctx, 102), th = dp(ctx, 64);
            for (int i = 0; i < photos.size(); i++) {
                final int pos = i;
                final Photo p = photos.get(i);
                FrameLayout cell = new FrameLayout(ctx);
                cell.setPadding(dp(ctx, 3.5f), dp(ctx, 3.5f), dp(ctx, 3.5f), dp(ctx, 3.5f));

                ImageView iv = new ImageView(ctx);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(ctx, 8));
                    }
                });
                iv.setClipToOutline(true);
                Bitmap bmp = Media.getUrl(p.url);
                if (bmp != null)
                    iv.setImageBitmap(bmp);
                else
                    iv.setBackgroundColor(night ? 0xff162036 : 0xffe4dfd3);
                cell.addView(iv, new FrameLayout.LayoutParams(-1, -1));

                // Small bottom-left tag ("Hoes" or "#1")
                TextView tag = new TextView(ctx);
                tag.setText(p.cover ? "Hoes" : "#" + (i + 1));
                tag.setTypeface(black);
                tag.setTextSize(9f);
                tag.setTextColor(WHITE);
                tag.setPadding(dp(ctx, 5), dp(ctx, 1), dp(ctx, 5), dp(ctx, 1));
                tag.setBackground(round(ctx, 0xbb0a0f1c, 5, 0, 0));
                FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
                tlp.leftMargin = dp(ctx, 4);
                tlp.bottomMargin = dp(ctx, 4);
                cell.addView(tag, tlp);

                cell.setSoundEffectsEnabled(false);
                Motion.pressable(cell, .94f);
                cell.setOnClickListener(v -> {
                    if (MediaLightbox.active != null)
                        return;
                    if (m.second != null && m.second.getChildAt(0) instanceof Remote) {
                        Remote rem = (Remote) m.second.getChildAt(0);
                        if (rem.buttonFocus >= 0) {
                            rem.buttonFocus = -1;
                            rem.focus();
                        }
                    }
                    focusZone = 0;
                    selectPhoto(pos, true);
                });

                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(tw, th);
                if (i > 0)
                    clp.leftMargin = dp(ctx, 8);
                duoPhotoStrip.addView(cell, clp);
                duoThumbViews.add(cell);
                duoThumbImages.add(iv);
            }
            duoPhotoScroll.addView(duoPhotoStrip, new FrameLayout.LayoutParams(-2, -1, Gravity.START | Gravity.CENTER_VERTICAL));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(ctx, 72));
            slp.bottomMargin = dp(ctx, 6);
            duoRoot.addView(duoPhotoScroll, slp);
        }

        // 2. DEEP INFO / SYNOPSIS / ARCHIVE FILES CARD (fills middle proportionally)
        LinearLayout infoBox = new LinearLayout(ctx);
        infoBox.setOrientation(LinearLayout.VERTICAL);
        infoBox.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
        infoBox.setBackground(round(ctx, surface, 13, border, 1f));

        String desc = g != null && g.description != null ? g.description.trim() : "";
        String filesLine = "";
        if (d != null && !d.files.isEmpty()) {
            StringBuilder fb = new StringBuilder();
            fb.append("Pakket (").append(d.files.size()).append("): ");
            for (int i = 0; i < Math.min(3, d.files.size()); i++) {
                if (i > 0) fb.append("  ·  ");
                fb.append(d.files.get(i));
            }
            if (d.files.size() > 3)
                fb.append("  +").append(d.files.size() - 3);
            filesLine = fb.toString();
        } else if (g != null && !g.file.isEmpty()) {
            filesLine = "Bestand: " + g.file + Main.size(g.bytes);
        }

        TextView descView = new TextView(ctx);
        descView.setTypeface(body);
        descView.setTextSize(11.8f);
        descView.setTextColor(ink);
        int maxDescLines = quickCards.isEmpty() ? (filesLine.isEmpty() ? 7 : 6) : (filesLine.isEmpty() ? 4 : 3);
        descView.setMaxLines(maxDescLines);
        descView.setEllipsize(TextUtils.TruncateAt.END);
        String emuTip = d != null && !d.emulator.isEmpty() ? "Emulator-tip: " + d.emulator : "";
        String mapInfo = "Map: " + Systems.folder(store.base.system) + "  ·  "
                + (Systems.keep(m.prefs, store.base.system) ? "Archief bewaren" : "Automatisch uitpakken");
        if (!desc.isEmpty()) {
            StringBuilder full = new StringBuilder(desc);
            if (!emuTip.isEmpty())
                full.append('\n').append(emuTip);
            else
                full.append('\n').append(mapInfo);
            descView.setText(full.toString());
        } else if (store.blueLoading) {
            descView.setText("Uitgebreide spelgegevens, screenshots en archiefinhoud worden opgehaald…");
            descView.setTextColor(soft);
        } else {
            StringBuilder fallback = new StringBuilder();
            fallback.append(Systems.label(store.base.system));
            if (g != null && !g.region.equals("—") && !g.region.isEmpty())
                fallback.append("  ·  Regio: ").append(g.region);
            if (g != null && !g.language.equals("—") && !g.language.isEmpty())
                fallback.append("  ·  Talen: ").append(g.language);
            fallback.append('\n').append(!emuTip.isEmpty() ? emuTip : mapInfo);
            descView.setText(fallback.toString());
        }
        infoBox.addView(descView, new LinearLayout.LayoutParams(-1, -2));

        if (!filesLine.isEmpty()) {
            TextView fView = new TextView(ctx);
            fView.setText(filesLine);
            fView.setTypeface(bold);
            fView.setTextSize(10.5f);
            fView.setTextColor(soft);
            fView.setSingleLine(true);
            fView.setEllipsize(TextUtils.TruncateAt.END);
            fView.setPadding(0, dp(ctx, 4), 0, 0);
            infoBox.addView(fView, new LinearLayout.LayoutParams(-1, -2));
        }

        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, 0, 1);
        ilp.bottomMargin = dp(ctx, 6);
        duoRoot.addView(infoBox, ilp);

        // 3. RELATED GAMES OR QUICK ACTION STRIP
        if (!quickCards.isEmpty()) {
            boolean hasRelated = quickCards.get(0).related != null;
            TextView qHead = new TextView(ctx);
            qHead.setText(hasRelated ? "Meer op " + Systems.label(store.base.system) : "Snelle opties");
            qHead.setTypeface(black);
            qHead.setTextSize(11.5f);
            qHead.setTextColor(soft);
            qHead.setPadding(dp(ctx, 4), 0, dp(ctx, 4), dp(ctx, 3));
            duoRoot.addView(qHead, new LinearLayout.LayoutParams(-1, -2));

            duoQuickRow = new LinearLayout(ctx);
            duoQuickRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < quickCards.size(); i++) {
                final int idx = i;
                final QuickCard qc = quickCards.get(i);
                LinearLayout tile = new LinearLayout(ctx);
                tile.setOrientation(LinearLayout.HORIZONTAL);
                tile.setGravity(Gravity.CENTER_VERTICAL);
                tile.setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 8), dp(ctx, 5));

                View thumb = new View(ctx) {
                    protected void onDraw(Canvas c) {
                        float s = getWidth(), h = getHeight();
                        if (qc.related != null && qc.related.cover != null && !qc.related.cover.isEmpty()) {
                            Bitmap bmp = Media.getUrl(qc.related.cover);
                            if (bmp != null) {
                                RectF dst = new RectF(0, 0, s, h);
                                Path clip = new Path();
                                clip.addRoundRect(dst, s * .22f, s * .22f, Path.Direction.CW);
                                c.save();
                                c.clipPath(clip);
                                drawArt(c, bmp, Media.ambientUrl(qc.related.cover), qc.related.system, dst, .04f,
                                        Media.alphaUrl(qc.related.cover), false, false);
                                c.restore();
                                return;
                            }
                        }
                        c.drawRoundRect(0, 0, s, h, s * .28f, s * .28f, fill(qc.accentColor));
                        icon(c, qc.iconKey, s / 2f, h / 2f, Math.min(s, h) * .56f, WHITE);
                    }
                };
                tile.addView(thumb, dp(ctx, 32), dp(ctx, 32));
                duoQuickThumbs.add(thumb);

                LinearLayout copy = new LinearLayout(ctx);
                copy.setOrientation(LinearLayout.VERTICAL);
                copy.setPadding(dp(ctx, 8), 0, 0, 0);
                TextView t1 = new TextView(ctx);
                t1.setText(qc.title);
                t1.setTypeface(black);
                t1.setTextSize(11.6f);
                t1.setTextColor(ink);
                t1.setIncludeFontPadding(false);
                t1.setSingleLine(true);
                t1.setEllipsize(TextUtils.TruncateAt.END);
                copy.addView(t1, -1, -2);
                TextView t2 = new TextView(ctx);
                t2.setText(qc.subtitle);
                t2.setTypeface(body);
                t2.setTextSize(10f);
                t2.setTextColor(soft);
                t2.setSingleLine(true);
                t2.setEllipsize(TextUtils.TruncateAt.END);
                t2.setPadding(0, dp(ctx, 1), 0, dp(ctx, 1));
                copy.addView(t2, -1, -2);
                tile.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));

                tile.setSoundEffectsEnabled(false);
                Motion.pressable(tile, .95f);
                tile.setOnClickListener(v -> {
                    if (MediaLightbox.active != null)
                        return;
                    if (m.second != null && m.second.getChildAt(0) instanceof Remote) {
                        Remote rem = (Remote) m.second.getChildAt(0);
                        if (rem.buttonFocus >= 0) {
                            rem.buttonFocus = -1;
                            rem.focus();
                        }
                    }
                    focusZone = 1;
                    cardIndex = idx;
                    updateDuoFocusVisuals();
                    qc.action.run();
                });
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(ctx, 54), 1);
                if (i > 0)
                    tlp.leftMargin = dp(ctx, 6);
                duoQuickRow.addView(tile, tlp);
                duoQuickViews.add(tile);
            }
            duoRoot.addView(duoQuickRow, new LinearLayout.LayoutParams(-1, -2));
        }
        Motion.noFocusHighlight(duoRoot);
        updateDuoFocusVisuals();
        scrollDuoThumbIntoView();
    }

    void updateDuoFocusVisuals() {
        if (duoRoot == null)
            return;
        Context ctx = duoRoot.getContext();
        Remote rem = m.second != null && m.second.getChildAt(0) instanceof Remote
                ? (Remote) m.second.getChildAt(0) : null;
        boolean inFooter = rem != null && rem.buttonFocus >= 0;

        if (duoGalleryCount != null) {
            boolean pad = m.controls.pad || m.dual();
            duoGalleryCount.setText(pad && photos.size() > 1 ? "L1 / R1" : "");
        }
        for (int i = 0; i < duoThumbViews.size(); i++) {
            FrameLayout cell = duoThumbViews.get(i);
            boolean active = i == photoIndex;
            boolean focused = !inFooter && focusZone == 0 && active;
            if (focused) {
                cell.setBackground(focusFrame(ctx, night ? 0xff2b161c : 0xffffeef0, 11));
                cell.setAlpha(1f);
            } else if (active) {
                cell.setBackground(round(ctx, night ? 0xff1e293b : surface, 11, GOLD, 2f));
                cell.setAlpha(1f);
            } else {
                cell.setBackground(round(ctx, night ? 0xff11192b : surface, 11, border, 1f));
                cell.setAlpha(0.76f);
            }
        }
        for (int i = 0; i < duoQuickViews.size(); i++) {
            View tile = duoQuickViews.get(i);
            boolean focused = !inFooter && focusZone == 1 && i == cardIndex;
            if (focused)
                tile.setBackground(focusFrame(ctx, night ? 0xff2b161c : 0xfffff1f2, 12));
            else
                tile.setBackground(round(ctx, surface, 12, border, 1f));
        }
    }

    private void scrollDuoThumbIntoView() {
        if (duoPhotoScroll == null || photoIndex < 0 || photoIndex >= duoThumbViews.size())
            return;
        final View target = duoThumbViews.get(photoIndex);
        final int curIdx = photoIndex;
        duoPhotoScroll.post(() -> {
            if (visible() && target.getParent() == duoPhotoStrip) {
                int x = curIdx == 0 ? 0
                        : Math.max(0, target.getLeft() - (duoPhotoScroll.getWidth() - target.getWidth()) / 2);
                duoPhotoScroll.smoothScrollTo(x, 0);
            }
        });
    }

    boolean handleDuoKey(KeyEvent e, Remote rem) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                stepPhoto(k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
            return true;
        }
        if (m.controls.isMediaKey(k)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                openLightbox();
            return true;
        }
        if (m.controls.isFavKey(k)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                toggleFavorite();
            return true;
        }
        boolean isDpad = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean isConfirm = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_DPAD_CENTER;
        if (!isDpad && !isConfirm)
            return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN)
            return true;
        if (isConfirm && e.getRepeatCount() > 0)
            return true;

        if (isConfirm) {
            if (rem.buttonFocus >= 0) {
                rem.triggerFooter();
            } else if (focusZone == 1 && cardIndex >= 0 && cardIndex < quickCards.size()) {
                quickCards.get(cardIndex).action.run();
            }
            // Note: focusZone == 0 (photo filmstrip) is strictly for browsing photos; [X] Volledig scherm is the ONE control for fullscreen!
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            int delta = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
            if (rem.buttonFocus >= 0) {
                rem.stepFooter(delta);
            } else if (focusZone == 0 && photos.size() > 1) {
                selectPhoto(photoIndex + delta, true);
            } else if (focusZone == 1 && quickCards.size() > 1) {
                cardIndex = Math.floorMod(cardIndex + delta, quickCards.size());
                m.playSfx(SoundEngine.MOVE);
                updateDuoFocusVisuals();
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (rem.buttonFocus >= 0)
                return true;
            if (focusZone == 0 && !quickCards.isEmpty()) {
                focusZone = 1;
                m.playSfx(SoundEngine.MOVE);
                updateDuoFocusVisuals();
            } else {
                rem.enterFooter(0);
                updateDuoFocusVisuals();
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP) {
            if (rem.buttonFocus >= 0) {
                if (!photos.isEmpty() || !quickCards.isEmpty()) {
                    rem.buttonFocus = -1;
                    focusZone = !quickCards.isEmpty() ? 1 : 0;
                    m.playSfx(SoundEngine.MOVE);
                    rem.focus();
                    updateDuoFocusVisuals();
                }
            } else if (focusZone == 1 && !photos.isEmpty()) {
                focusZone = 0;
                m.playSfx(SoundEngine.MOVE);
                updateDuoFocusVisuals();
            }
            return true;
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // DUO TOP SCREEN SHOWCASE (Rendered inside ContextCard in 630x355 coords!)
    // -------------------------------------------------------------------------

    void drawTopCard(Canvas c, float w, float h) {
        topHits.clear();
        Game g = game();
        BlueRoms.Details d = details();
        Photo activePhoto = !photos.isEmpty() && photoIndex < photos.size() ? photos.get(photoIndex) : null;
        Bitmap activeBmp = activePhoto != null ? Media.getUrl(activePhoto.url) : null;
        if (activeBmp == null && g != null)
            activeBmp = Media.get(g);
        Bitmap amb = activePhoto != null ? Media.ambientUrl(activePhoto.url) : null;
        if (amb == null && g != null)
            amb = Media.ambient(g);

        // 1. Ambient backdrop tinted by the CURRENTLY SELECTED photo!
        int a = accent(g);
        c.drawRect(0, 0, w, h,
                gradient(0, 0, w, h, night ? mix(0xff090c14, a, .14f) : 0xfff3f0e8,
                        night ? mix(0xff0f1524, a, .24f) : mix(0xffe9e4d9, a, .14f)));
        if (amb != null) {
            Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            ap.setAlpha(night ? 82 : 46);
            c.drawBitmap(amb, null, fillCrop(amb, new RectF(0, 46, w, h)), ap);
            int baseBg = night ? 0xff090c14 : 0xfff3f0e8;
            c.drawRect(0, 46, w, h, gradient(0, 46, w * .62f, 46,
                    (0xeb << 24) | (baseBg & 0x00ffffff),
                    (0x40 << 24) | (baseBg & 0x00ffffff)));
        }
        c.drawRect(0, 0, w, 46, gradient(0, 0, w, 46,
                night ? 0xff121828 : 0xfffaf8f3,
                night ? 0xff0d1220 : 0xfff2eee5));
        scanlines(c, 0, 2.5f, w, 43.5f, 3f, night ? 0x1a000000 : 0x09000000);
        c.drawRect(0, 45, w, 46, fill(border));
        famicomStripe(c, 0, 0, w, 2.6f);

        Showcase.drawTopBar(c, m, w, TITLE, g, topHits);

        // 2. RIGHT HALF (54%): HUGE CINEMA PHOTO STAGE synced live with bottom gallery!
        RectF stage = new RectF(w * .445f, h * .165f, w * .968f, h * .845f);
        if (activeBmp != null) {
            RectF photoRect = fit(activeBmp, stage);
            RectF frame = new RectF(photoRect);
            frame.inset(-6f, -6f);
            shadow(c, frame, 16, 5f, night ? 0x88000000 : 0x3c1c2434);
            c.drawRoundRect(frame, 16, 16, fill(surface));
            stroke(c, frame, 16, 1.4f, night ? 0x38ffffff : border);
            c.save();
            Path clip = new Path();
            clip.addRoundRect(photoRect, 10, 10, Path.Direction.CW);
            c.clipPath(clip);
            Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            int alpha = activePhoto != null ? Media.alphaUrl(activePhoto.url) : Media.alpha(g);
            if (alpha < 255) {
                ip.setAlpha(alpha);
                if (Motion.enabled())
                    m.invalidateTop(true);
            }
            c.drawBitmap(activeBmp, null, photoRect, ip);
            c.restore();
            topHits.cover.set(frame);
            if (activePhoto != null)
                topHits.coverUrl = activePhoto.url;
        } else {
            shadow(c, stage, 18, 4f, night ? 0x60000000 : 0x261c2434);
            c.drawRoundRect(stage, 18, 18, fill(surface));
            stroke(c, stage, 18, 1.3f, border);
            ensureLoaded(activePhoto);
            if (activePhoto != null && Media.loadingUrl(activePhoto.url)) {
                shimmer(c, stage);
                if (Motion.enabled())
                    m.invalidateTop(true);
            }
            cartridge(c, store.base.system, stage.centerX(), stage.centerY() - 12, Math.min(stage.width() * .34f, h * .34f));
            text(c, store.blueLoading ? "Afbeeldingen laden…" : "Geen afbeelding",
                    stage.centerX(), stage.centerY() + h * .20f, 12.5f, stage.width() - 24, soft, bold, true);
        }

        // Caption & Controller Badges cleanly underneath the Cinema Photo Stage!
        float barY = h * .912f;
        String cap = activePhoto != null
                ? activePhoto.caption + "  ·  " + (photoIndex + 1) + " / " + photos.size()
                : Systems.label(store.base.system);
        text(c, cap, stage.left + 4f, barY, 11.5f, stage.width() * .56f, soft, bold, false);

        fullscreenPillRect.setEmpty();
        if (!photos.isEmpty() || activeBmp != null) {
            String hintTxt = "Volledig scherm";
            android.text.TextPaint hp = new android.text.TextPaint(1);
            hp.setTypeface(black);
            hp.setTextSize(10.5f);
            float hw = hp.measureText(hintTxt) + 34f;
            RectF hb = new RectF(stage.right - hw, barY - 11f, stage.right, barY + 11f);
            fullscreenPillRect.set(hb.left - 8f, hb.top - 8f, hb.right + 8f, hb.bottom + 8f);
            c.drawRoundRect(hb, 11f, 11f, fill(night ? 0xff1b2438 : surface));
            stroke(c, hb, 11f, 1f, border);
            c.drawCircle(hb.left + 12f, barY, 7.6f, fill(SEA));
            text(c, m.controls.mediaLabel(), hb.left + 12f, barY - .2f, 8.6f, 14f, WHITE, pixel, true);
            text(c, hintTxt, hb.left + 24f, barY, 10.5f, hw - 28f, ink, black, false);
        }

        // 3. LEFT HALF (39%): GAME HEADER + DEEP SPELDOSSIER CARD
        float lx = w * .035f, lw = w * .388f, y = h * .172f;
        float cx = lx;
        if (ConsoleIcons.get(store.base.system) != null) {
            RectF plate = new RectF(cx, y - 11f, cx + 22f, y + 11f);
            c.drawRoundRect(plate, 7, 7, fill(night ? mix(0xff1e273c, a, .25f) : mix(WHITE, a, .10f)));
            stroke(c, plate, 7, 1f, mix(a, WHITE, .25f));
            ConsoleIcons.draw(c, store.base.system, plate.centerX(), plate.centerY(), 17f);
            cx += 26f;
        }
        float maxChipR = lx + lw;
        cx += Showcase.drawChip(c, Systems.label(store.base.system), cx, y, 22,
                Math.max(48f, maxChipR - cx), a, 0, WHITE, black, false) + 6f;
        String rawScore = g != null && g.blue != null
                ? (d != null && !d.score.isEmpty() ? d.score : g.blue.score) : "";
        String score = formatBadgeScore(rawScore);
        if (!score.isEmpty() && cx + 44f <= maxChipR) {
            Showcase.drawChip(c, score, cx, y, 22, maxChipR - cx,
                    night ? 0xff3a2c12 : 0xfffef3c7, night ? 0xffb45309 : GOLD,
                    night ? 0xfffcd34d : 0xff92400e, pixel, true);
        }
        y += 18f;

        String titleText = g != null ? Scene.displayTitle(g) : store.base.title;
        android.text.TextPaint tp = new android.text.TextPaint(1);
        tp.setTypeface(display);
        tp.setColor(ink);
        tp.setTextSize(20.5f);
        android.text.StaticLayout tl = android.text.StaticLayout.Builder
                .obtain(titleText, 0, titleText.length(), tp, Math.max(1, (int) lw))
                .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
        c.save();
        c.translate(lx, y);
        tl.draw(c);
        c.restore();
        y += tl.getHeight() + 8f;

        // Structured Frosted Speldossier Card
        RectF card = new RectF(lx, y, lx + lw, h * .93f);
        c.drawRoundRect(card, 15, 15, fill(surface));
        stroke(c, card, 15, 1.1f, border);

        List<String[]> specs = buildSpecRows();
        float sx = card.left + 12f, sw = card.width() - 24f;
        float sy = card.top + 15f;
        float availH = Math.max(40f, card.bottom - 10f - sy);
        int maxRows = Math.min(specs.size(), Math.max(4, (int) (availH / 20f)));
        float step = maxRows > 0 ? Math.min(24f, availH / maxRows) : 22f;
        for (int i = 0; i < maxRows; i++) {
            String[] sp = specs.get(i);
            text(c, sp[0], sx, sy, 10.5f, 76f, soft, bold, false);
            int valCol = "Status".equals(sp[0]) && sp[1].startsWith("✓") ? OK : ink;
            text(c, sp[1], sx + 80f, sy, 11.2f, sw - 80f, valCol, black, false);
            sy += step;
        }
    }

    private List<String[]> buildSpecRows() {
        Game g = game();
        BlueRoms.Details d = details();
        List<String[]> specs = new ArrayList<>();
        if (store.saved())
            specs.add(new String[] {"Status", "✓ Al in je ROM-map"});
        if (d != null && !d.genre.isEmpty())
            specs.add(new String[] {"Genre", d.genre});
        String dev = d != null && !d.developer.isEmpty() ? d.developer : (g != null ? g.author : "");
        if (!dev.isEmpty())
            specs.add(new String[] {"Maker", dev});
        if (d != null && !d.publisher.isEmpty() && !d.publisher.equalsIgnoreCase(dev))
            specs.add(new String[] {"Uitgever", d.publisher});
        String rawDate = d != null && !d.date.isEmpty() ? d.date
                : (g != null && g.blue != null ? g.blue.date : "");
        String prettyDate = BlueRoms.formatDate(rawDate);
        if (!prettyDate.isEmpty())
            specs.add(new String[] {"Jaar", prettyDate});
        if (g != null && !g.region.equals("—") && !g.region.isEmpty())
            specs.add(new String[] {"Regio", g.region});
        if (g != null && !g.language.equals("—") && !g.language.isEmpty())
            specs.add(new String[] {"Talen", g.language});
        String sz = g != null && g.bytes > 0 ? Main.size(g.bytes).replaceFirst("^[\\s·]+", "") : "";
        String fmt = g != null && !g.file.isEmpty() && g.file.contains(".")
                ? Systems.ext(g.file).toUpperCase(Locale.ROOT) : "";
        if (!sz.isEmpty() || !fmt.isEmpty())
            specs.add(new String[] {"Formaat", sz + (!sz.isEmpty() && !fmt.isEmpty() ? "  ·  " : "") + fmt});
        String src = store.selected != null ? Store.provider(store.selected) : (g != null ? g.source : "");
        if (!src.isEmpty())
            specs.add(new String[] {"Bron", src});
        if (d != null && !d.emulator.isEmpty())
            specs.add(new String[] {"Emulator", d.emulator});
        specs.add(new String[] {"ROM-map", Systems.path(m.prefs, store.base.system)});
        return specs;
    }

    // -------------------------------------------------------------------------
    // SINGLE-SCREEN / PORTRAIT PHONE FULL-SCREEN VIEW (Matches SoloPage!)
    // -------------------------------------------------------------------------

    void mountSoloFullScreen() {
        if (dialog == null || dialog.getWindow() == null)
            return;
        if (soloFullScreenMounted) {
            Window w = dialog.getWindow();
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            Main.fullscreen(w);
            return;
        }
        ViewGroup content = dialog.findViewById(android.R.id.content);
        if (content == null || soloBody == null || !(soloBody.getParent() instanceof ScrollView))
            return;
        soloFullScreenMounted = true;
        ScrollView sv = (ScrollView) soloBody.getParent();
        if (sv.getParent() instanceof ViewGroup)
            ((ViewGroup) sv.getParent()).removeView(sv);
        for (int i = 0; i < content.getChildCount(); i++)
            content.getChildAt(i).setVisibility(View.GONE);

        Sheets ui = m.sheets;
        LinearLayout page = new LinearLayout(m) {
            @Override
            protected void onDraw(Canvas c) {
                int w = getWidth(), h = getHeight();
                c.drawRect(0, 0, w, h, gradient(0, 0, w * .35f, h,
                        night ? 0xff090c14 : 0xfff3f0e8,
                        night ? 0xff0f1524 : 0xffe9e4d9));
                View head = getChildAt(0);
                if (head != null && head.getBottom() > 0) {
                    float hb = head.getBottom();
                    c.drawRect(0, 0, w, hb, gradient(0, 0, w, hb,
                            night ? 0xff121828 : 0xffe60012,
                            night ? 0xff0d1220 : 0xffc8001d));
                    scanlines(c, 0, 0, w, hb, Math.max(3f, ui.dp(3)), 0x16000000);
                    famicomStripe(c, 0, hb - ui.dp(3), w, ui.dp(3));
                }
                View foot = getChildCount() > 2 ? getChildAt(2) : null;
                if (foot != null && foot.getTop() > 0) {
                    float ft = foot.getTop();
                    c.drawRect(0, ft, w, h, fill(surface));
                    c.drawRect(0, ft, w, ft + ui.dp(1), fill(border));
                }
            }
        };
        page.setWillNotDraw(false);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = DeckView.safe(insets, !m.controls.pad);
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });

        // 1. Clean Top Header Bar (matches SoloPage: Landscape puts Terug top-left; Portrait puts Terug in bottom thumb bar!)
        android.graphics.Rect bounds = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        boolean phoneLayout = bounds.height() > bounds.width() * 1.04f && bounds.height() > dp(m, 510);
        boolean swappedDuo = m.dual() && m.swapped;
        soloPhoneLayout = phoneLayout;

        LinearLayout head = ui.line(false);
        head.setPadding(dp(m, 16), dp(m, 10), dp(m, 16), dp(m, 12));
        head.setMinimumHeight(dp(m, 64));

        soloBackBtn = ui.label((m.controls.pad ? "B   " : "‹   ") + "Terug", black, phoneLayout ? 15 : 14,
                phoneLayout ? ink : WHITE);
        soloBackBtn.setGravity(Gravity.CENTER);
        soloBackBtn.setBackground(phoneLayout ? ui.choices(false) : ui.shape(0x26ffffff, 14, 0x44ffffff));
        soloBackBtn.setMinHeight(dp(m, 48));
        soloBackBtn.setFocusable(false);
        soloBackBtn.setSoundEffectsEnabled(false);
        Motion.pressable(soloBackBtn, .96f);
        soloBackBtn.setOnClickListener(v -> {
            if (dialog != null && dialog.isShowing())
                dialog.cancel();
        });
        if (!phoneLayout) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(m, 100), dp(m, 48));
            blp.rightMargin = dp(m, 14);
            head.addView(soloBackBtn, blp);
        }

        LinearLayout titles = ui.line(true);
        Game g = game();
        String crumb = g != null ? "Winkel   ›   " + Systems.label(g.system) : "Winkel   ›   Spel";
        TextView path = ui.label(crumb, bold, 12, 0xddffffff);
        path.setSingleLine(true);
        path.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(path, -1, -2);
        TextView heading = ui.label(g != null ? Scene.displayTitle(g) : TITLE, display, 20, WHITE);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        heading.setPadding(0, dp(m, 2), 0, 0);
        titles.addView(heading, -1, -2);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));

        if (!swappedDuo) {
            soloFavBtn = new View(m) {
                @Override
                protected void onDraw(Canvas c) {
                    boolean starred = m.stars.contains(store.base.key());
                    int heartCol = starred ? (!night ? 0xffe11d48 : 0xffff4554) : WHITE;
                    float vw = getWidth(), vh = getHeight(), cy = vh / 2f;
                    if (m.controls.pad && vw >= vh * 1.25f) {
                        float r = vh * .28f, kx = vw * .30f;
                        c.drawCircle(kx, cy, r, fill(starred ? 0xffe11d48 : 0x33ffffff));
                        text(c, m.controls.favLabel(), kx, cy - .5f, r * 1.05f, r * 1.8f, WHITE, pixel, true);
                        icon(c, starred ? "liked" : "heart", vw * .72f, cy, vh * .48f, heartCol);
                    } else {
                        icon(c, starred ? "liked" : "heart", vw / 2f, cy,
                                Math.min(vw, vh) * .54f, heartCol);
                    }
                }
            };
            styleSoloFavBtn();
            soloFavBtn.setFocusable(false);
            soloFavBtn.setSoundEffectsEnabled(false);
            Motion.pressable(soloFavBtn, .92f);
            soloFavBtn.setOnClickListener(v -> toggleFavorite());
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(dp(m, m.controls.pad ? 72 : 44), dp(m, 44));
            flp.leftMargin = dp(m, 10);
            head.addView(soloFavBtn, flp);
        } else {
            soloFavBtn = null;
        }
        page.addView(head, new LinearLayout.LayoutParams(-1, -2));

        // 2. Full-Height Content (Swapped Duo mounts Duo panel so it never duplicates the showcase on the 2nd display!)
        if (swappedDuo) {
            View duoPanel = buildDuoPanel(m);
            duoPanel.setPadding(dp(m, 14), dp(m, 10), dp(m, 14), dp(m, 10));
            page.addView(duoPanel, new LinearLayout.LayoutParams(-1, 0, 1f));
        } else {
            soloScroll = sv;
            sv.setVerticalScrollBarEnabled(true);
            sv.setClipToPadding(false);
            soloBody.setPadding(dp(m, 16), dp(m, 14), dp(m, 16), dp(m, 16));
            page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        }

        // 3. Clean Full-Width Thumb-Reach Footer Bar (Portrait Phone only — Landscape uses top-left Terug!)
        if (phoneLayout) {
            LinearLayout foot = ui.line(false);
            foot.setPadding(dp(m, 16), dp(m, 10), dp(m, 16), dp(m, 10));
            foot.addView(soloBackBtn, new LinearLayout.LayoutParams(-1, dp(m, 48)));
            page.addView(foot, new LinearLayout.LayoutParams(-1, dp(m, 68)));
        }

        soloPageRoot = page;
        content.addView(page, new FrameLayout.LayoutParams(-1, -1));
        Motion.noFocusHighlight(page);
        Window w = dialog.getWindow();
        w.setBackgroundDrawableResource(android.R.color.transparent);
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        Main.fullscreen(w);
    }

    void refreshSoloTheme() {
        if (!soloFullScreenMounted || dialog == null || !dialog.isShowing())
            return;
        if (soloBackBtn != null) {
            soloBackBtn.setTextColor(soloPhoneLayout ? ink : WHITE);
            soloBackBtn.setBackground(soloPhoneLayout ? m.sheets.choices(false)
                    : m.sheets.shape(0x26ffffff, 14, 0x44ffffff));
        }
        styleSoloFavBtn();
        rebuildSoloContent();
        if (duoRoot != null)
            rebuildDuoPanelContent();
        if (soloPageRoot != null)
            soloPageRoot.invalidate();
        mountSoloFullScreen();
    }

    private View buildSoloContainer() {
        ScrollView sv = new ScrollView(m);
        sv.setVerticalScrollBarEnabled(false);
        soloBody = new LinearLayout(m);
        soloBody.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(m, 16);
        soloBody.setPadding(pad, dp(m, 6), pad, dp(m, 14));
        sv.addView(soloBody, new ViewGroup.LayoutParams(-1, -2));
        rebuildSoloContent();
        return sv;
    }

    void rebuildSoloContent() {
        if (soloBody == null)
            return;
        soloBody.removeAllViews();
        soloShotViews.clear();
        soloPhotoFrames.clear();
        soloPhotoScroll = null;
        Game g = game();
        BlueRoms.Details d = details();

        // 1. Uncropped Swipeable Photo Strip (full 4:3 / 16:9 artwork over ambient dark backdrop — ZERO slicing!)
        if (!photos.isEmpty()) {
            if (m.controls.pad) {
                LinearLayout ph = new LinearLayout(m);
                ph.setOrientation(LinearLayout.HORIZONTAL);
                ph.setGravity(Gravity.CENTER_VERTICAL);
                ph.setPadding(dp(m, 2), 0, dp(m, 2), dp(m, 6));
                TextView pLbl = new TextView(m);
                pLbl.setText("Foto's");
                pLbl.setTypeface(display);
                pLbl.setTextSize(15f);
                pLbl.setTextColor(ink);
                ph.addView(pLbl, new LinearLayout.LayoutParams(0, -2, 1));
                TextView pHint = new TextView(m);
                pHint.setText((photos.size() > 1 ? "L1 / R1  ·  " : "") + m.controls.mediaLabel() + " Volledig scherm");
                pHint.setTypeface(bold);
                pHint.setTextSize(11.5f);
                pHint.setTextColor(soft);
                ph.addView(pHint, -2, -2);
                soloBody.addView(ph, new LinearLayout.LayoutParams(-1, -2));
            }
            HorizontalScrollView hs = new Motion.FadingHScroll(m, 0, 28f);
            soloPhotoScroll = hs;
            hs.setHorizontalScrollBarEnabled(false);
            hs.setFillViewport(true);
            hs.setClipToPadding(false);
            LinearLayout strip = new LinearLayout(m);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            strip.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            int cw = dp(m, 184), ch = dp(m, 128);
            for (int i = 0; i < photos.size(); i++) {
                final int pos = i;
                final Photo p = photos.get(i);
                FrameLayout f = new FrameLayout(m);
                boolean active = i == photoIndex;
                android.graphics.drawable.StateListDrawable fBg = new android.graphics.drawable.StateListDrawable();
                fBg.addState(new int[] {android.R.attr.state_focused},
                        round(m, night ? 0xff0d1322 : 0xff161c2a, 12, tint, 2.5f));
                fBg.addState(new int[0],
                        round(m, night ? 0xff0d1322 : 0xff161c2a, 12,
                                active ? GOLD : border, active ? 2.2f : 1f));
                f.setBackground(fBg);
                f.setPadding(dp(m, 2), dp(m, 2), dp(m, 2), dp(m, 2));
                f.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(m, 12));
                    }
                });
                f.setClipToOutline(true);
                View shot = new View(m) {
                    @Override
                    protected void onDraw(Canvas c) {
                        RectF box = new RectF(0, 0, getWidth(), getHeight());
                        Bitmap b = Media.getUrl(p.url);
                        if (b != null) {
                            Bitmap amb = Media.ambientUrl(p.url);
                            if (amb != null) {
                                Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                                ap.setAlpha(155);
                                c.drawBitmap(amb, null, fillCrop(amb, box), ap);
                                c.drawRect(box, fill(0x66080c16));
                            }
                            Paint ip = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
                            int al = Media.alphaUrl(p.url);
                            if (al < 255) {
                                ip.setAlpha(al);
                                if (Motion.enabled())
                                    postInvalidateOnAnimation();
                            }
                            c.drawBitmap(b, null, fit(b, box), ip);
                        } else {
                            ensureLoaded(p);
                            if (Media.loadingUrl(p.url)) {
                                shimmer(c, box);
                                if (Motion.enabled())
                                    postInvalidateOnAnimation();
                            }
                        }
                    }
                };
                f.addView(shot, new FrameLayout.LayoutParams(-1, -1));
                soloShotViews.add(shot);
                soloPhotoFrames.add(f);
                f.setFocusable(false);
                f.setSoundEffectsEnabled(false);
                Motion.pressable(f, .95f);
                f.setOnClickListener(v -> {
                    photoIndex = pos;
                    openLightbox();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cw, ch);
                if (i > 0) lp.leftMargin = dp(m, 8);
                strip.addView(f, lp);
            }
            hs.addView(strip, new FrameLayout.LayoutParams(-2, -1, Gravity.START | Gravity.CENTER_VERTICAL));
            LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(-1, dp(m, 134));
            hslp.bottomMargin = dp(m, 14);
            soloBody.addView(hs, hslp);
        }

        // 2. Structured Specs Card
        LinearLayout card = new LinearLayout(m);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(m, surface, 14, border, 1f));
        card.setPadding(dp(m, 14), dp(m, 8), dp(m, 14), dp(m, 8));
        List<String[]> specs = buildSpecRows();
        for (int i = 0; i < specs.size(); i++) {
            if (i > 0) {
                View div = new View(m);
                div.setBackgroundColor(border);
                card.addView(div, new LinearLayout.LayoutParams(-1, dp(m, 1)));
            }
            LinearLayout row = new LinearLayout(m);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(m, 7), 0, dp(m, 7));
            TextView k = new TextView(m);
            k.setText(specs.get(i)[0]);
            k.setTypeface(bold);
            k.setTextSize(12.5f);
            k.setTextColor(soft);
            row.addView(k, new LinearLayout.LayoutParams(dp(m, 92), -2));
            TextView v = new TextView(m);
            v.setText(specs.get(i)[1]);
            v.setTypeface(black);
            v.setTextSize(13f);
            v.setTextColor("Status".equals(specs.get(i)[0]) && specs.get(i)[1].startsWith("✓") ? OK : ink);
            v.setGravity(Gravity.END);
            row.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.bottomMargin = dp(m, 12);
        soloBody.addView(card, clp);

        // 3. Description & Archive Files
        if (g != null && g.description != null && !g.description.trim().isEmpty()) {
            TextView desc = new TextView(m);
            desc.setText(g.description.trim());
            desc.setTypeface(body);
            desc.setTextSize(13.5f);
            desc.setTextColor(ink);
            desc.setPadding(dp(m, 4), 0, dp(m, 4), dp(m, 10));
            soloBody.addView(desc, new LinearLayout.LayoutParams(-1, -2));
        }
        if (d != null && !d.files.isEmpty()) {
            StringBuilder fb = new StringBuilder("Bestanden in pakket (").append(d.files.size()).append("):");
            for (int i = 0; i < Math.min(8, d.files.size()); i++)
                fb.append("\n• ").append(d.files.get(i));
            TextView fv = new TextView(m);
            fv.setText(fb.toString());
            fv.setTypeface(body);
            fv.setTextSize(12f);
            fv.setTextColor(soft);
            fv.setPadding(dp(m, 4), 0, dp(m, 4), dp(m, 6));
            soloBody.addView(fv, new LinearLayout.LayoutParams(-1, -2));
        }
    }
}
