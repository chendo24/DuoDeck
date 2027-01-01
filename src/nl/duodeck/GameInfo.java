package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Everything there is to know about one game, as a page in a scrapbook.
 * Two screens: above the pop-up page of the game with a card to read, below the instant photos, the other
 * facts and three games to go on with. A photo that is chosen below lies large on the page above.
 * One screen: the box on its scenery, beside it or below it photos, facts, words and files.
 */
final class GameInfo {
    static final String TITLE = "Spelinfo";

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

    /** A related game to go on with. */
    static final class QuickCard {
        final String title;
        final String subtitle;
        final BlueRoms.Offer related;
        final Runnable action;

        QuickCard(String title, String subtitle, BlueRoms.Offer related, Runnable action) {
            this.title = title;
            this.subtitle = subtitle;
            this.related = related;
            this.action = action;
        }
    }

    final Main m;
    final Store store;
    final List<Photo> photos = new ArrayList<>();
    final List<QuickCard> quickCards = new ArrayList<>();
    final Showcase.HitMap topHits = new Showcase.HitMap();
    final List<View> soloShotViews = new ArrayList<>();
    boolean soloFullScreenMounted;

    AlertDialog dialog;
    int photoIndex = 0;
    int focusZone = 0; // 0 = photo filmstrip, 1 = related games, 2 = footer (owned by Remote.buttonFocus)
    int cardIndex = 0;

    // The panel on the lower screen
    LinearLayout duoRoot;
    HorizontalScrollView duoPhotoScroll;
    LinearLayout duoPhotoStrip;
    final List<Polaroid> duoThumbViews = new ArrayList<>();
    FotoKop duoGalleryCount, soloGalleryCount;
    final List<Tegel> duoQuickViews = new ArrayList<>();
    // The page on a single screen
    LinearLayout soloBody;
    ScrollView soloScroll;
    HorizontalScrollView soloPhotoScroll;
    Pagina soloPageRoot;
    Hart soloFavBtn;
    MediaLightbox.Knop soloBackBtn;
    private final List<Tegel> soloTegels = new ArrayList<>();
    /** The related game the controller stands on; -1 while the arrows move the page. */
    private int soloKaart = -1;
    /** The other screen showed the box and the main facts when this page was filled. */
    private boolean soloDual;
    // The upper screen
    /** True once the owner turns over photos; until then the box stands on the page above. */
    private boolean bladert, fotoLag;
    private long fotoSinds;
    private final RectF tekstVak = new RectF();
    private int tekstPagina, tekstPaginas = 1;
    private float tekstY;
    private long tekstTik;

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
        return Fotos.van(game());
    }

    private BlueRoms.Details ownDetails() {
        Game g = game();
        return g != null && g.blue != null ? g.blue.details : null;
    }

    private boolean isMetadataLoading() {
        Game g = game();
        return store.blueLoading || Fotos.komt(g);
    }

    void collectMediaAndCards() {
        woorden = null;
        photos.clear();
        quickCards.clear();
        Game g = game();
        BlueRoms.Details d = details();

        // the same order as everywhere else: the front of the box, the game itself, the rest of the package
        for (String u : MediaLightbox.buildGallery(g)) {
            String naam = Fotos.naam(g, u);
            photos.add(new Photo(u, naam, !naam.equals("Schermafbeelding")));
        }

        if (photoIndex >= photos.size())
            photoIndex = Math.max(0, photos.size() - 1);

        // Preload gallery images & related game covers asynchronously
        fotoWeer.clear();
        for (int i = 0; i < Math.min(12, photos.size()); i++)
            haalFoto(photos.get(i).url);

        // Only real related games: photos, heart and ROM-map each have their own single place already
        if (d != null && !d.related.isEmpty()) {
            for (int i = 0; i < Math.min(3, d.related.size()); i++) {
                final BlueRoms.Offer rel = d.related.get(i);
                if (rel.cover != null && !rel.cover.isEmpty() && Media.getUrl(rel.cover) == null)
                    Media.loadUrl(m, rel.cover, this::onImageLoaded);
                quickCards.add(new QuickCard(Scene.displayTitle(rel.game()), bij(rel), rel, () -> {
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

    /** When a photo may be asked for again, and how often that has been done. */
    private final Map<String, long[]> fotoWeer = new HashMap<>();
    /** Fetches a photo; also one that was pushed out of the cache, or for which the queue was full. */
    private void haalFoto(String u) {
        long nu = SystemClock.uptimeMillis();
        long[] w = fotoWeer.get(u);
        if (Media.getUrl(u) != null || Media.loadingUrl(u) || w != null && (w[1] >= 3 || nu < w[0]))
            return;
        fotoWeer.put(u, new long[] {nu + 1100, w == null ? 1 : w[1] + 1});
        if (!Media.loadUrl(m, u, this::onImageLoaded))
            m.ui.postDelayed(this::onImageLoaded, 1200);
    }

    /** The photo when it is there; for the cover also the one the shop already has from its own source. */
    private Bitmap beeld(String u) {
        Bitmap b = Media.getUrl(u);
        Game g = game();
        return b == null && g != null && u.equals(Media.coverUrl(g)) ? Media.get(g) : b;
    }

    void onDetailsLoaded() {
        woorden = null;
        if (!visible())
            return;
        collectMediaAndCards();
        rebuildDuoPanelContent();
        rebuildSoloContent();
        redrawTop();
    }

    /** Second line of a related game: only what the heading above does not say already. */
    private String bij(BlueRoms.Offer rel) {
        if (!rel.system.equals(store.base.system))
            return Systems.label(rel.system);
        String jaar = rel.date != null && rel.date.length() >= 4 ? rel.date.substring(0, 4) : "", punt = formatBadgeScore(rel.score);
        return jaar + (!jaar.isEmpty() && !punt.isEmpty() ? "  ·  " : "") + (punt.isEmpty() ? "" : "Score " + punt);
    }

    private void onImageLoaded() {
        if (!visible())
            return;
        for (View v : duoThumbViews)
            v.invalidate();
        for (View v : duoQuickViews)
            v.invalidate();
        for (View v : soloShotViews)
            v.invalidate();
        for (View v : soloTegels)
            v.invalidate();
        redrawTop();
    }

    private void show() {
        m.store = store;
        collectMediaAndCards();
        if (details() == null || Fotos.spelfotos(game()).isEmpty())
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

    void selectPhoto(int idx, boolean sfx) {
        if (photos.isEmpty())
            return;
        int next = Math.floorMod(idx, photos.size());
        if (next == photoIndex && sfx) {
            if (!bladert) {
                // the first photo is already chosen; now it also comes to lie on the page above
                bladert = true;
                updateDuoFocusVisuals();
            }
            return;
        }
        zetFoto(next, sfx ? SoundEngine.MOVE : -1);
    }

    void stepPhoto(int delta) {
        if (photos.size() <= 1)
            return;
        zetFoto(Math.floorMod(photoIndex + delta, photos.size()), SoundEngine.TAB);
    }
    /** The large photo was turned over: the same one is chosen here. */
    void volg(String url) {
        for (int i = 0; i < photos.size(); i++)
            if (i != photoIndex && photos.get(i).url.equals(url)) {
                zetFoto(i, -1);
                return;
            }
    }
    private void zetFoto(int next, int geluid) {
        photoIndex = next;
        bladert = true;
        fotoSinds = SystemClock.uptimeMillis();
        // choosing a photo is a new reason to fetch it, also one far down the row that had to wait
        fotoWeer.remove(photos.get(next).url);
        haalFoto(photos.get(next).url);
        if (geluid >= 0)
            m.playSfx(geluid);
        updateDuoFocusVisuals();
        scrollDuoThumbIntoView();
        toonSoloFoto(true);
        redrawTop();
    }

    void toggleFavorite() {
        store.toggleFavorite();
        if (!visible())
            return;
        if (soloFavBtn != null)
            soloFavBtn.bij();
        redrawTop();
    }

    /** A controller came or went, or its letters changed: every key that is written on this page follows. */
    void refreshControls() {
        if (soloPageRoot != null) {
            soloBackBtn.toets(m.controls.pad ? "B" : null);
            soloFavBtn.bij();
            soloPageRoot.requestApplyInsets();
            soloPageRoot.requestLayout();
            rebuildSoloContent();
        }
        updateDuoFocusVisuals();
        redrawTop();
    }

    /** The keys on the page of a single screen; a key that is held down keeps turning over and scrolling. */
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
        // left and right choose the photo as well; A does nothing with it, the media key is the way to the large one
        if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                stepPhoto(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0
                    && soloKaart >= 0 && soloKaart < quickCards.size())
                quickCards.get(soloKaart).action.run();
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                rolSolo(k == KeyEvent.KEYCODE_DPAD_DOWN);
            return true;
        }
        return false;
    }
    /** Up and down move the page; at its foot they go along the related games. */
    private void rolSolo(boolean neer) {
        boolean rolt = soloScroll != null && soloScroll.canScrollVertically(neer ? 1 : -1);
        if (neer ? (soloKaart >= 0 || !rolt) && soloKaart + 1 < soloTegels.size() : soloKaart >= 0) {
            soloKaart += neer ? 1 : -1;
            toonSoloKaart();
            m.playSfx(SoundEngine.MOVE);
            if (soloKaart >= 0) {
                View v = soloTegels.get(soloKaart);
                v.requestRectangleOnScreen(new Rect(0, 0, v.getWidth(), v.getHeight()), !Motion.enabled());
                return;
            }
        } else if (rolt)
            m.playSfx(SoundEngine.MOVE);
        if (rolt) {
            int stap = dp(m, neer ? 108 : -108);
            if (Motion.enabled())
                soloScroll.smoothScrollBy(0, stap);
            else
                soloScroll.scrollBy(0, stap);
        }
    }
    private void toonSoloKaart() {
        for (int i = 0; i < soloTegels.size(); i++)
            soloTegels.get(i).zet(i == soloKaart);
    }

    /** Opens what lies on the page now: the chosen photo, or the box. */
    void openLightbox() {
        openLightbox(!m.dual() || fotoBoven() ? photoIndex : hoesIndex());
    }
    private void openLightbox(int start) {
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
        // opened from the box: the strip below stands at the same picture from the start
        if (start != photoIndex && start >= 0 && start < photos.size())
            zetFoto(start, -1);
        MediaLightbox.open(m, urls, Math.max(0, Math.min(Math.max(0, urls.size() - 1), start)),
                g != null ? Scene.displayTitle(g) : TITLE, fb);
    }
    /** The front of the box among the photos. */
    private int hoesIndex() {
        for (int i = 0; i < photos.size(); i++)
            if (photos.get(i).cover)
                return i;
        return photoIndex;
    }
    private static boolean voorkant(Game g, Photo p) {
        if (g == null || p == null)
            return false;
        String cover = Media.coverUrl(g);
        return (!cover.isEmpty() && cover.equals(p.url)) || "Spelhoes".equals(p.caption);
    }

    boolean handleTopTap(float ax, float ay) {
        if (tekstPaginas > 1 && tekstVak.contains(ax, ay)) {
            bladerTekst(1, true);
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

    private static int dp(Context ctx, float n) {
        return Math.round(n * ctx.getResources().getDisplayMetrics().density);
    }

    // -------------------------------------------------------------------------
    // Words and facts
    // -------------------------------------------------------------------------

    /**
     * The description without the bits that have a place of their own on this page. Most sources send no
     * more than such bits ("Racing · Score 9,2 · 26 okt 2004"); then nothing is left.
     */
    private String omschrijving() {
        Tekst t = woorden();
        if (t.oms == null)
            t.oms = leesOmschrijving();
        return t.oms;
    }
    private static final Pattern DEEL = Pattern.compile("\\s*·\\s*"), SCORE = Pattern.compile("score:?\\s+[0-9]+([.,][0-9])?"),
            WIE = Pattern.compile("(uitgever|maker):?\\s.*"), WIE_VOOR = Pattern.compile("^(uitgever|maker):?\\s+");

    /** The texts of the game as it is now; every frame asks for them, so they are made once. */
    private static final class Tekst {
        Object[] van;
        String oms, maker, uitgever, datum;
    }
    private Tekst woorden;
    private Tekst woorden() {
        Game g = game();
        Tekst t = woorden;
        if (t != null && zelfde(t.van, g))
            return t;
        t = new Tekst();
        t.van = g == null ? new Object[] {null} : new Object[] {g, details(), g.blue, g.ref, g.description, g.title, g.file, g.bytes,
                Main.genreOf(g), g.author, g.region, g.language, g.source, g.system};
        return woorden = t;
    }
    /** Without making a list of them first: nothing the texts are made from has changed. */
    private boolean zelfde(Object[] van, Game g) {
        if (g == null)
            return van.length == 1;
        return van.length > 1 && van[0] == g && van[1] == details() && van[2] == g.blue && van[3] == g.ref
                && Objects.equals(van[4], g.description) && Objects.equals(van[5], g.title)
                && Objects.equals(van[6], g.file) && (Long) van[7] == g.bytes
                && Objects.equals(van[8], Main.genreOf(g)) && Objects.equals(van[9], g.author)
                && Objects.equals(van[10], g.region) && Objects.equals(van[11], g.language)
                && Objects.equals(van[12], g.source) && Objects.equals(van[13], g.system);
    }
    private String leesOmschrijving() {
        Game g = game();
        if (g == null)
            return "";
        BlueRoms.Details d = details();
        if (d != null && d.overview != null && !d.overview.trim().isEmpty())
            return d.overview.trim();
        if (g.description == null || g.description.isEmpty())
            return "";
        Set<String> bekend = new HashSet<>(Arrays.asList(
                "zip", "7z", "chd", "iso", "rom", "no-intro", "redump", "direct", "magnet"));
        String datum = datum();
        for (String s : new String[] {Main.genreOf(g), d == null ? "" : d.genre, d == null ? "" : d.developer, d == null ? "" : d.publisher,
                     g.author, g.region, g.language, g.source, Store.provider(g), g.system, shortCode(g.system), Systems.label(g.system),
                     datum, datum.length() > 4 ? datum.substring(datum.length() - 4) : "", formaat(g), g.file, g.title, displayTitle(g),
                     Main.maat(g.bytes)})
            for (String deel : DEEL.split(s == null ? "" : s + "·" + s.replace("·", "")))
                bekend.add(deel.trim().toLowerCase(Locale.ROOT));
        StringBuilder uit = new StringBuilder();
        for (String regel : g.description.trim().split("\n")) {
            StringBuilder nu = new StringBuilder();
            for (String deel : DEEL.split(regel.trim())) {
                String k = deel.trim().toLowerCase(Locale.ROOT);
                if (k.isEmpty() || bekend.contains(k) || SCORE.matcher(k).matches()
                        || WIE.matcher(k).matches() && bekend.contains(WIE_VOOR.matcher(k).replaceFirst("")))
                    continue;
                nu.append(nu.length() > 0 ? " · " : "").append(deel.trim());
            }
            if (nu.length() > 0 || uit.length() > 0 && regel.trim().isEmpty())
                uit.append(uit.length() > 0 ? "\n" : "").append(nu);
        }
        return uit.toString().trim();
    }
    private String maker() {
        Tekst t = woorden();
        if (t.maker == null)
            t.maker = leesMaker();
        return t.maker;
    }
    private String leesMaker() {
        BlueRoms.Details d = details();
        Game g = game();
        String s = d != null && !d.developer.isEmpty() ? d.developer : g != null && g.author != null ? g.author : "";
        return g != null && s.equalsIgnoreCase(Store.provider(g)) ? "" : s;
    }
    private String uitgever() {
        Tekst t = woorden();
        if (t.uitgever == null) {
            BlueRoms.Details d = details();
            t.uitgever = d != null && !d.publisher.isEmpty() && !d.publisher.equalsIgnoreCase(maker()) ? d.publisher : "";
        }
        return t.uitgever;
    }
    private String datum() {
        Tekst t = woorden();
        if (t.datum == null)
            t.datum = leesDatum();
        return t.datum;
    }
    private String leesDatum() {
        BlueRoms.Details d = details();
        Game g = game();
        return BlueRoms.formatDate(d != null && !d.date.isEmpty() ? d.date : g != null && g.blue != null ? g.blue.date : "");
    }
    private static String formaat(Game g) {
        String sz = g != null && g.bytes > 0 ? Main.maat(g.bytes) : "";
        String fmt = g != null && !g.file.isEmpty() && g.file.contains(".") ? Systems.ext(g.file).toUpperCase(Locale.ROOT) : "";
        if (fmt.length() > 4)
            fmt = "";
        return sz + (!sz.isEmpty() && !fmt.isEmpty() ? " · " : "") + fmt;
    }
    private static boolean echt(String s) {
        return s != null && !s.isEmpty() && !s.equals("—");
    }

    /** All facts for the list; boven = the upper screen already shows part of them. */
    private List<String[]> buildSpecRows(boolean boven) {
        Game g = game();
        BlueRoms.Details d = details();
        BlueRoms.Details own = ownDetails();
        List<String[]> specs = new ArrayList<>();
        if (store.saved() && (boven || m.dual() || !m.isOwned(g)))
            specs.add(new String[] {"Status", "✓ " + Store.IN_BIEB});
        if (!boven) {
            String genre = d != null && !d.genre.isEmpty() ? d.genre : Main.genreOf(g);
            if (echt(genre))
                specs.add(new String[] {"Genre", genre});
            if (echt(maker()))
                specs.add(new String[] {"Maker", maker()});
            if (echt(uitgever()))
                specs.add(new String[] {"Uitgever", uitgever()});
            if (!datum().isEmpty())
                specs.add(new String[] {"Uitgebracht", datum()});
            if (g != null && echt(g.region))
                specs.add(new String[] {"Regio", g.region});
            if (!formaat(g).isEmpty())
                specs.add(new String[] {"Formaat", formaat(g)});
        }
        if (g != null && echt(g.language))
            specs.add(new String[] {"Talen", g.language});
        String ver = own != null && echt(own.revision) ? own.revision : (g != null && echt(g.version) ? g.version : "");
        if (echt(ver))
            specs.add(new String[] {"Versie", ver});
        if (d != null && echt(d.emulator))
            specs.add(new String[] {"Emulator", d.emulator});
        String src = store.selected != null ? Store.provider(store.selected) : g != null ? g.source : "";
        if (echt(src))
            specs.add(new String[] {"Bron", src});
        // on a single screen the label under the box already tells whether it unpacks
        specs.add(new String[] {"ROM-map", Systems.path(m.prefs, store.base.system) + (!boven && !m.dual() ? "" : "  ·  "
                + (Systems.keep(m.prefs, store.base.system) ? "archief bewaren" : "automatisch uitpakken"))});
        if ((own == null || own.files.isEmpty()) && g != null && !g.file.isEmpty())
            specs.add(new String[] {"Bestand", g.file});
        return specs;
    }

    /**
     * Facts in two columns, label above value or (naast) beside it; long ones take the whole width.
     * A third word asks for one line, whatever the length.
     */
    private void vulFeiten(LinearLayout doel, List<String[]> feiten, float maat, boolean naast) {
        Context ctx = doel.getContext();
        LinearLayout rij = null;
        for (int i = 0; i < feiten.size(); i++) {
            String[] f = feiten.get(i);
            boolean lang = lang(f);
            if (lang || rij == null || rij.getChildCount() == 2) {
                // a long one that comes after half a row starts a row of its own
                rij = new LinearLayout(ctx);
                rij.setBaselineAligned(false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = doel.getChildCount() == 0 ? 0 : dp(ctx, naast ? 6 : 8);
                doel.addView(rij, lp);
            }
            LinearLayout cel = new LinearLayout(ctx);
            cel.setOrientation(naast ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            cel.setPadding(0, 0, dp(ctx, 10), 0);
            cel.addView(tekst(ctx, T.ui(f[0]), bold, naast ? 14 : 13, Papier.inkt2), naast ? dp(ctx, 92) : -1, -2);
            boolean ok = f[1].startsWith("✓");
            String label = ok ? T.ui(f[1].substring(1).trim()) : f[0].equals("ROM-map") ? T.ui(f[1]) : f[1];
            TextView v = tekst(ctx, label, bold, maat, Papier.inkt);
            if (f.length > 2) {
                v.setSingleLine(true);
                v.setEllipsize(TextUtils.TruncateAt.END);
            }
            if (ok) {
                v.setTextColor(Papier.op(Papier.GOED));
                v.setBackground(new Papier.Blad(Papier.GOED, Papier.rand, dp(ctx, 5), 0));
                v.setPadding(dp(ctx, 7), dp(ctx, 1), dp(ctx, 7), dp(ctx, 1));
            }
            cel.addView(v, ok ? new LinearLayout.LayoutParams(-2, -2) : naast ? new LinearLayout.LayoutParams(0, -2, 1) : new LinearLayout.LayoutParams(-1, -2));
            rij.addView(cel, new LinearLayout.LayoutParams(0, -2, 1));
            boolean volgendeLang = i + 1 < feiten.size() && lang(feiten.get(i + 1));
            if (lang)
                rij = null;
            else if (rij.getChildCount() == 1 && (volgendeLang || i + 1 == feiten.size())) {
                rij.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1));
                rij = null;
            }
        }
    }
    /** Needs a row of its own. */
    private static boolean lang(String[] f) {
        return f.length > 2 || f[1].length() > 27;
    }
    private static TextView tekst(Context ctx, String s, Typeface letter, float maat, int kleur) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTypeface(letter);
        t.setTextSize(maat);
        t.setTextColor(kleur);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0, 1.08f);
        t.setPaintFlags(t.getPaintFlags() | LETTER);
        return t;
    }

    // -------------------------------------------------------------------------
    // Pieces of the scrapbook
    // -------------------------------------------------------------------------

    /** Letters measured in units smaller than a pixel, or the words creep together on an enlarged canvas. */
    private static final int LETTER = Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG;
    private static final int[] TAPE = {0, Papier.GOUD, 0xff7fc8ff, 0xff7bdc5a};

    /**
     * An instant photo with room to write below. Covers are shown whole, screenshots fill the frame.
     * hot = this one is chosen and the arrows are on it: frame and words in negative.
     */
    private static void polaroid(Canvas c, Bitmap b, RectF r, float graden, int tape, String onder, float strook, boolean hot, boolean heel,
            float alpha, boolean laadt) {
        float px = Papier.px(c), m = Math.max(px, Math.min(px * 3, r.height() * .045f));
        c.save();
        if (graden != 0)
            c.rotate(graden, r.centerX(), r.centerY());
        c.drawRect(r.left + px * 1.5f, r.top + px * 1.5f, r.right + px * 1.5f, r.bottom + px * 1.5f, fill(Papier.schaduw));
        c.drawRect(r, fill(hot ? Papier.strook : MediaLightbox.fotopapier()));
        Papier.rand(c, new RectF(r.left + px / 4, r.top + px / 4, r.right - px / 4, r.bottom - px / 4), 0, px / 2,
                hot ? Papier.accent : Papier.rand);
        RectF in = new RectF(r.left + m, r.top + m, r.right - m, r.bottom - Math.max(m, strook));
        c.drawRect(in, fill(MediaLightbox.FOTO_LEEG));
        if (b != null) {
            c.save();
            c.clipRect(in);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            p.setAlpha(Math.round(255 * Math.max(0, Math.min(1, alpha))));
            c.drawBitmap(b, null, heel ? fit(b, in) : fillCrop(b, in), p);
            c.restore();
        } else if (laadt) {
            float maat = Math.max(1, Math.round(in.height() * .5f / (16 * px))) * 16 * px, voet = in.centerY() + maat / 2;
            Dop.teken(c, false, Dop.REN, Dop.tik(100), in.centerX(), voet, maat / 16, false, MediaLightbox.FOTO_PEN, Papier.accent);
        } else
            Papier.prent(c, "photo", in.centerX(), in.centerY(), Math.min(in.width(), in.height()) * .5f, MediaLightbox.FOTO_LIJN, Papier.accent, MediaLightbox.FOTO_GRIJS);
        if (onder != null && strook > 0)
            text(c, T.ui(onder), r.centerX(), (in.bottom + r.bottom) / 2, strook * .74f, r.width() - m * 2, hot ? Papier.strookTekst : Papier.opAccent, bold, true);
        if (tape != 0)
            Papier.tape(c, r.centerX() + r.width() * .12f, r.top + px * .5f, Math.min(r.width() * .42f, px * 22), Math.max(px * 4, r.height() * .09f), -4, tape);
        c.restore();
    }

    /** One photo in the strip. */
    final class Polaroid extends View {
        private final RectF tekenvak = new RectF();
        final Photo p;
        final int nr;
        boolean active, hot;
        private Bitmap kopie;

        Polaroid(Context ctx, int i, Photo p) {
            super(ctx);
            this.p = p;
            nr = i;
            setContentDescription(T.ui(p.caption + ", foto " + (i + 1)));
            setSoundEffectsEnabled(false);
            setFocusable(false);
            Motion.pressable(this, .94f);
        }
        void zet(boolean active, boolean hot) {
            if (this.active == active && this.hot == hot)
                return;
            this.active = active;
            this.hot = hot;
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth() / d, h = getHeight() / d;
            c.scale(d, d);
            float in = active || hot ? 5 : 8, px = Papier.px(c);
            RectF r = tekenvak;
            r.set(in, in + 2, w - in, h - in);
            if (kopie == null) {
                kopie = MediaLightbox.verklein(beeld(p.url), getWidth(), getHeight());
                if (kopie == null)
                    haalFoto(p.url);
            }
            Bitmap b = kopie;
            boolean laadt = b == null && Media.loadingUrl(p.url);
            float alpha = b == null ? 1 : Media.alphaUrl(p.url) / 255f;
            int kleur = TAPE[nr % TAPE.length];
            polaroid(c, b, r, active || hot ? 0 : nr % 2 == 0 ? -2.2f : 1.8f, active || hot ? 0 : kleur == 0 ? Papier.accent : kleur,
                    !p.cover ? "#" + (nr + 1) : p.caption.equals(Fotos.ACHTER) ? "Achter" : p.caption.equals(Fotos.SPEL) ? "Spel"
                            : p.caption.equals(Fotos.FLYER) ? "Flyer" : "Hoes", 18, hot, p.cover, alpha, laadt);
            if (hot) {
                r.inset(-px, -px);
                Papier.kniplijn(c, r, Papier.accent,
                        Motion.enabled() ? SystemClock.uptimeMillis() / 110 % 6 / 6f : 0);
                if (Motion.enabled())
                    Motion.sier(this, 110);
            } else if (active)
                Papier.rand(c, r.left - px / 2, r.top - px / 2, r.right + px / 2, r.bottom + px / 2, 0, px, fill(Papier.accent));
            if (laadt && Motion.enabled())
                Motion.straks(this, 130);
            else if (alpha < 1 && Motion.enabled())
                postInvalidateOnAnimation();
        }
    }

    /**
     * Heading of the photos, with a controller its keys on the right. The place in the row stands once, on
     * the large photo; with two screens the way to the full screen is written there too.
     */
    final class FotoKop extends View {
        private final TextPaint liniaal = new TextPaint(1);
        FotoKop(Context ctx) {
            super(ctx);
        }
        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth() / d, cy = getHeight() / d / 2, r = w - Papier.korrel / d;
            c.scale(d, d);
            if (m.controls.pad && !photos.isEmpty()) {
                if (!m.dual()) {
                    TextPaint t = liniaal;
                    t.setTypeface(bold);
                    t.setTextSize(14);
                    float b = t.measureText(T.ui(VOL));
                    text(c, T.ui(VOL), r - b, cy, 14, b + 2, Papier.inkt2, bold, false);
                    r -= b + 16;
                    Papier.toets(c, m.controls.mediaLabel(), r, cy, 20, false);
                    r -= 22;
                }
                if (photos.size() > 1) {
                    Papier.toets(c, "R1", r - 13, cy, 20, false);
                    Papier.toets(c, "L1", r - 43, cy, 20, false);
                    r -= 66;
                }
            }
            text(c, photos.isEmpty() ? T.ui(isMetadataLoading() ? "Foto's laden…" : "Geen foto's") : "Foto's", 0, cy, 17, r, Papier.inkt, display, false);
        }
    }
    private static final String VOL = "Volledig scherm";

    /** A related game with its box. */
    final class Tegel extends View {
        private final RectF tekenvak = new RectF();
        private final TextPaint label = new TextPaint(LETTER);
        private StaticLayout titelBlok;
        final QuickCard q;
        final Game spel;
        boolean hot;
        private final Media.Weer weer = new Media.Weer();

        Tegel(Context ctx, QuickCard q) {
            super(ctx);
            this.q = q;
            spel = q.related.game();
            setContentDescription(q.subtitle.isEmpty() ? q.title : q.title + ", " + q.subtitle);
            setSoundEffectsEnabled(false);
            setFocusable(false);
            Motion.pressable(this, .95f);
        }
        void zet(boolean hot) {
            if (this.hot == hot)
                return;
            this.hot = hot;
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth() / d, h = getHeight() / d, px = Papier.korrel / d, x = 52;
            c.scale(d, d);
            RectF r = tekenvak;
            r.set(0, 0, w - px, h - px);
            Papier.kaart(c, r, 7, hot ? Papier.strook : Papier.kaart, hot ? Papier.accent : Papier.rand, hot ? 0 : 1);
            Bitmap b = Media.getUrl(q.related.cover);
            if (b == null)
                weer.vraag(m, this, q.related.cover);
            Doos.teken(c, spel, b, 27, h - 9, 38, h - 16, Doos.DRAAI, Doos.KANTEL, 1, true);
            TextPaint t = label;
            t.setTypeface(bold);
            t.setTextSize(15);
            t.setColor(hot ? Papier.strookTekst : Papier.inkt);
            int breedte = Math.max(1, (int) (w - x - 7));
            if (titelBlok == null || titelBlok.getWidth() != breedte)
                titelBlok = StaticLayout.Builder.obtain(q.title, 0, q.title.length(), t, breedte).setIncludePad(false)
                                         .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0, .95f).build();
                                     StaticLayout s = titelBlok;
            float hoog = s.getHeight() + (q.subtitle.isEmpty() ? 0 : 17), y = (h - px - hoog) / 2;
            c.save();
            c.translate(x, y);
            s.draw(c);
            c.restore();
            if (!q.subtitle.isEmpty())
                text(c, q.subtitle, x, y + s.getHeight() + 9, 13, w - x - 7, hot ? Papier.rijTekst2(true) : Papier.inkt2, bold, false);
        }
    }

    /** Dop in the place of the photos: running while they are on their way, else beside an empty frame. */
    final class GeenFotos extends View {
        private final RectF tekenvak = new RectF();
        GeenFotos(Context ctx) {
            super(ctx);
        }
        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth() / d, h = getHeight() / d;
            c.scale(d, d);
            if (isMetadataLoading()) {
                tekenvak.set(0, 0, w, h);
                LoadingOverlay.drawLoop(c, tekenvak, LoadingOverlay.klok());
                if (Motion.enabled())
                    Motion.straks(this, Dop.straks(LoadingOverlay.STAP));
                return;
            }
            float px = Papier.px(c), maat = Math.max(1, Math.round(h * .62f / (16 * px))) * 16 * px, voet = h - 8;
            tekenvak.set(w / 2 - 74, 6, w / 2 + 32, h - 12);
            polaroid(c, null, tekenvak, -2.5f, Papier.accent, null, 16, false, false, 1, false);
            c.drawRect(w / 2 + 62 - maat * .3f, voet - px, w / 2 + 62 + maat * .4f, voet + px, fill(0x40101533));
            Dop.teken(c, Dop.RUST, 0, w / 2 + 62, voet, maat, true);
        }
    }

    /** A sheet stuck to the page with a strip of tape. */
    static final class Kaartje extends FrameLayout {
        private final RectF tekenvak = new RectF();
        Kaartje(Context ctx) {
            super(ctx);
            setWillNotDraw(false);
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.korrel, w = getWidth(), h = getHeight();
            tekenvak.set(0, px * 2, w - px * 2, h - px);
            Papier.kaart(c, tekenvak, px * 2, Papier.kaart, Papier.rand, 1);
        }
        @Override
        protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            float px = Papier.korrel;
            Papier.tape(c, getWidth() * .5f, px * 2.5f, px * 24, px * 5, -2, Papier.GOUD);
        }
    }

    // -------------------------------------------------------------------------
    // Lower screen of a dual device (mounted inside Remote)
    // -------------------------------------------------------------------------

    View buildDuoPanel(Context ctx) {
        duoRoot = new LinearLayout(ctx);
        duoRoot.setOrientation(LinearLayout.VERTICAL);
        duoRoot.setPadding(dp(ctx, 2), 0, dp(ctx, 2), dp(ctx, 4));
        rebuildDuoPanelContent();
        return duoRoot;
    }

    void rebuildDuoPanelContent() {
        if (duoRoot == null)
            return;
        Context ctx = duoRoot.getContext();
        duoRoot.removeAllViews();
        duoThumbViews.clear();
        duoQuickViews.clear();
        duoPhotoScroll = null;
        Game g = game();
        BlueRoms.Details d = details();
        BlueRoms.Details own = ownDetails();
        // 1. The photos
        duoGalleryCount = new FotoKop(ctx);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(ctx, 24));
        glp.leftMargin = glp.rightMargin = dp(ctx, 4);
        duoRoot.addView(duoGalleryCount, glp);
        if (!photos.isEmpty()) {
            duoPhotoScroll = strook(ctx);
            duoPhotoStrip = (LinearLayout) duoPhotoScroll.getChildAt(0);
            for (int i = 0; i < photos.size(); i++) {
                final int pos = i;
                Polaroid cel = new Polaroid(ctx, i, photos.get(i));
                cel.setOnClickListener(v -> {
                    if (m.lightbox != null)
                        return;
                    verlaatVoet();
                    focusZone = 0;
                    selectPhoto(pos, true);
                });
                duoPhotoStrip.addView(cel, new LinearLayout.LayoutParams(dp(ctx, photos.get(i).cover ? 82 : 124), -1));
                duoThumbViews.add(cel);
            }
            duoRoot.addView(duoPhotoScroll, new LinearLayout.LayoutParams(-1, dp(ctx, 100)));
        } else
            duoRoot.addView(new GeenFotos(ctx), new LinearLayout.LayoutParams(-1, dp(ctx, 100)));

        // 2. The facts the upper screen does not show
        Kaartje kaart = new Kaartje(ctx);
        ScrollView rol = new ScrollView(ctx);
        rol.setVerticalScrollBarEnabled(false);
        rol.setFocusable(false);
        LinearLayout lijst = new LinearLayout(ctx);
        lijst.setOrientation(LinearLayout.VERTICAL);
        lijst.setPadding(dp(ctx, 14), dp(ctx, 6), dp(ctx, 8), dp(ctx, 4));
        if (d == null && isMetadataLoading())
            lijst.addView(tekst(ctx, T.ui("Uitgebreide spelgegevens, screenshots en archiefinhoud worden opgehaald…"), body, 16, Papier.inkt), -1, -2);
        else {
            List<String[]> feiten = buildSpecRows(true);
            if (own != null && !own.files.isEmpty()) {
                StringBuilder s = new StringBuilder();
                for (int i = 0; i < Math.min(3, own.files.size()); i++)
                    s.append(i > 0 ? "  ·  " : "").append(own.files.get(i));
                feiten.add(new String[] {"Pakket (" + own.files.size() + ")", s.toString(), "breed"});
            }
            vulFeiten(lijst, feiten, 15.5f, true);
        }
        rol.addView(lijst, new ViewGroup.LayoutParams(-1, -2));
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-1, -1);
        rlp.setMargins(dp(ctx, 3), dp(ctx, 9), dp(ctx, 7), dp(ctx, 5));
        kaart.addView(rol, rlp);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, 0, 1);
        ilp.bottomMargin = dp(ctx, 5);
        duoRoot.addView(kaart, ilp);

        // 3. Three games to go on with
        if (!quickCards.isEmpty()) {
            TextView kop = tekst(ctx, T.ui("Meer op") + " " + Systems.label(store.base.system), display, 16, Papier.inkt);
            kop.setPadding(dp(ctx, 4), 0, 0, dp(ctx, 4));
            duoRoot.addView(kop, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout rij = new LinearLayout(ctx);
            for (int i = 0; i < quickCards.size(); i++) {
                final int idx = i;
                final QuickCard qc = quickCards.get(i);
                Tegel tegel = new Tegel(ctx, qc);
                tegel.setOnClickListener(v -> {
                    if (m.lightbox != null)
                        return;
                    verlaatVoet();
                    focusZone = 1;
                    cardIndex = idx;
                    updateDuoFocusVisuals();
                    qc.action.run();
                });
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(ctx, 62), 1);
                tlp.leftMargin = i > 0 ? dp(ctx, 7) : 0;
                rij.addView(tegel, tlp);
                duoQuickViews.add(tegel);
            }
            duoRoot.addView(rij, new LinearLayout.LayoutParams(-1, -2));
        }
        Motion.noFocusHighlight(duoRoot);
        updateDuoFocusVisuals();
        scrollDuoThumbIntoView();
    }
    /** A row of photos that slides sideways. */
    private static HorizontalScrollView strook(Context ctx) {
        HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setFillViewport(true);
        hs.setSoundEffectsEnabled(false);
        LinearLayout strip = new LinearLayout(ctx);
        strip.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        strip.setClipChildren(false);
        hs.addView(strip, new FrameLayout.LayoutParams(-2, -1));
        return hs;
    }
    private void verlaatVoet() {
        if (m.second != null && m.second.getChildAt(0) instanceof Remote) {
            Remote rem = (Remote) m.second.getChildAt(0);
            if (rem.buttonFocus >= 0) {
                rem.buttonFocus = -1;
                rem.focus();
            }
        }
    }

    void updateDuoFocusVisuals() {
        if (duoRoot != null) {
            Remote rem = m.second != null && m.second.getChildAt(0) instanceof Remote ? (Remote) m.second.getChildAt(0) : null;
            boolean inFooter = rem != null && rem.buttonFocus >= 0;
            if (duoGalleryCount != null)
                duoGalleryCount.invalidate();
            for (int i = 0; i < duoThumbViews.size(); i++)
                duoThumbViews.get(i).zet(i == photoIndex, !inFooter && focusZone == 0 && i == photoIndex);
            for (int i = 0; i < duoQuickViews.size(); i++)
                duoQuickViews.get(i).zet(!inFooter && focusZone == 1 && i == cardIndex);
        }
        if (fotoBoven() != fotoLag) {
            fotoLag = !fotoLag;
            fotoSinds = SystemClock.uptimeMillis();
            redrawTop();
        }
    }

    private void scrollDuoThumbIntoView() {
        if (duoPhotoScroll != null)
            schuif(duoPhotoScroll, duoThumbViews, photoIndex);
    }
    private void schuif(HorizontalScrollView hs, List<? extends View> cellen, int nr) {
        if (nr < 0 || nr >= cellen.size())
            return;
        final View doel = cellen.get(nr);
        hs.post(() -> {
            if (!visible() || !doel.isAttachedToWindow())
                return;
            int x = nr == 0 ? 0 : Math.max(0, doel.getLeft() - (hs.getWidth() - doel.getWidth()) / 2);
            if (Motion.enabled())
                hs.smoothScrollTo(x, 0);
            else
                hs.scrollTo(x, 0);
        });
    }

    boolean handleDuoKey(KeyEvent e, Remote rem) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                stepPhoto(k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
            return true;
        }
        // the text above turns a page; there is nothing else on these keys here
        if ((k == KeyEvent.KEYCODE_BUTTON_L2 || k == KeyEvent.KEYCODE_BUTTON_R2) && tekstPaginas > 1) {
            if (e.getAction() == KeyEvent.ACTION_DOWN)
                bladerTekst(k == KeyEvent.KEYCODE_BUTTON_L2 ? -1 : 1, false);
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
            // on the photos A does nothing: L1, R1 and the arrows choose, the media key is the one way to the large photo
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
    // Upper screen of a dual device (drawn by ContextCard, 630 x 355 units)
    // -------------------------------------------------------------------------

    /** Is there a photo on the page above, or the box? */
    boolean fotoBoven() {
        return bladert && focusZone == 0 && photoIndex >= 0 && photoIndex < photos.size() && !voorkant(game(), photos.get(photoIndex));
    }

    void drawTopCard(Canvas c, float w, float h) {
        Delen deel = Delen.van(c);
        if (deel.nieuw) {
            topHits.clear();
            tekstVak.setEmpty();
        }
        Game g = game();
        BlueRoms.Details d = details();
        View host = Showcase.gastheer(m);
        float px = Papier.px(c), x = Showcase.KANT, breedte = w * .475f - x;
        // the same page as in the shop, so nothing jumps when this one opens
        boolean breed = w > h * 1.6f, shots = !Fotos.spelfotos(g).isEmpty();
        m.toneel.toon(g);
        m.toneel.teken(c, new RectF(px * 8, 0, w, h), host, .755f, breed ? .38f : .40f, breed ? .665f : .58f);
        deel.deel(c, k -> {
            Papier.spiraal(k, 0, 0, h, px * 8);
            Papier.etiket(k, "sys:" + store.base.system, Systems.label(store.base.system), x, 25, 23, Papier.kaart, Papier.inkt, breedte);
        });
        deel.deel(c, k -> Showcase.drawTopBar(k, m, w, null, g, topHits));
        // a long text gets its room from the title
        boolean lang = !m.swapped && omschrijving().length() > 130;
        deel.deel(c, k -> {
            float in = Motion.enabled() ? Math.min(1, m.toneel.leeftijd() / 260f) : 1;
            deel.y = Papier.titel(k, g != null ? displayTitle(g) : store.base.title, x, 46, breedte, h * (lang ? .20f : shots ? .25f : .34f),
                             lang ? 28 : shots ? 34 : 38, lang ? 17 : 20, 3, in) + (lang ? 9 : 12);
            if (in < 1)
                Motion.beeld(host);
        });
        deel.deel(c, k -> onderTitel(k, g, d, w, h, x, breedte, deel.y, lang));
    }
    /** Facts, text, photo and score: everything on the upper page below the title. */
    private void onderTitel(Canvas c, Game g, BlueRoms.Details d, float w, float h, float x, float breedte, float y, boolean lang) {
        float fx = x, fh = lang ? 20 : 22;
        List<String> slips = new ArrayList<>();
        String genre = Main.genreOf(g);
        while (genre.contains("·") && Papier.etiketBreed(null, genre, fh) > breedte)
            genre = genre.substring(0, genre.lastIndexOf('·')).trim();
        for (String s : new String[] {formaat(g), datum(), genre, g == null ? "" : g.region})
            if (echt(s))
                slips.add(s);
        for (String s : slips) {
            float b = Math.min(breedte, Papier.etiketBreed(null, s, fh));
            if (fx > x && fx + b > x + breedte + 4) {
                fx = x;
                y += fh + 5;
            }
            fx += Papier.etiket(c, null, s, fx, y + fh / 2, fh, Papier.kaart, Papier.inkt, b) + 5;
        }
        if (!slips.isEmpty())
            y += fh + (lang ? 7 : 12);
        tekenTekst(c, x, y, breedte, h - (lang ? 9 : 14), lang ? 13.5f : 14.5f);

        boolean foto = fotoBoven();
        RectF doos = m.toneel.doos, plek = foto ? tekenFoto(c, w, h) : doos;
        topHits.cover.set(plek);
        if (!photos.isEmpty() || g != null && Media.get(g) != null)
            tekenVol(c, w * .755f, h - 19);
        String score = formatBadgeScore(d != null && !d.score.isEmpty() ? d.score : g != null && g.blue != null ? g.blue.score : "");
        if (!score.isEmpty())
            Papier.ster(c, Math.max(x + breedte + 22, plek.left - (foto ? 4 : 18)), h * (foto ? .30f : .43f), 25, score);
    }

    /** The one way to the large photos, below what they would open: a label to tap, with its key for a controller. */
    private void tekenVol(Canvas c, float cx, float cy) {
        float b = Papier.etiketBreed("photo", VOL, 22), extra = m.controls.pad ? 24 : 0, l = cx - (b + extra) / 2;
        if (m.controls.pad)
            Papier.toets(c, m.controls.mediaLabel(), l + 10, cy, 20, true);
        Papier.etiket(c, "photo", VOL, l + extra, cy, 22, Papier.kaart, Papier.inkt, b);
        topHits.cover.union(l - 6, cy - 15, l + extra + b + 6, cy + 17);
    }

    private Bitmap groot;
    private String grootVan;

    /** The photo that is chosen below, large on the page. Returns where it lies. */
    private RectF tekenFoto(Canvas c, float w, float h) {
        Photo p = photos.get(photoIndex);
        if (!p.url.equals(grootVan)) {
            grootVan = p.url;
            groot = null;
        }
        if (groot == null && (groot = beeld(p.url)) == null)
            haalFoto(p.url);
        Bitmap b = groot;
        boolean laadt = b == null && Media.loadingUrl(p.url);
        float strook = 25, rand = Math.min(Papier.px(c) * 3, 9), v = b == null ? 1.5f : b.getWidth() / (float) Math.max(1, b.getHeight());
        float maxW = w * .455f, maxH = h * .74f, ph = Math.min(maxH - strook - rand, (maxW - rand * 2) / v), pw = ph * v;
        float cx = w * .752f, cy = h * .525f;
        RectF r = new RectF(cx - pw / 2 - rand, cy - (ph + strook + rand) / 2, cx + pw / 2 + rand, cy + (ph + strook + rand) / 2);
        float t = Motion.enabled() ? Math.min(1, (SystemClock.uptimeMillis() - fotoSinds) / 220f) : 1, e = Motion.easeOutCubic(t);
        float schaal = 1 + (1 - e) * .10f, stand = (photoIndex % 2 == 0 ? -1.4f : 1.4f) + (1 - e) * (photoIndex % 2 == 0 ? -5 : 5);
        c.save();
        c.clipRect(Papier.px(c) * 9, 0, w, h);
        c.scale(schaal, schaal, cx, cy);
        polaroid(c, b, r, stand, TAPE[photoIndex % TAPE.length] == 0 ? Papier.accent : TAPE[photoIndex % TAPE.length],
                p.caption + (photos.size() > 1 ? "  ·  " + (photoIndex + 1) + " / " + photos.size() : ""), strook, false, true,
                b == null ? 1 : Media.alphaUrl(p.url) / 255f, laadt);
        c.restore();
        if (t < 1 || b != null && Media.alphaUrl(p.url) < 255)
            m.invalidateTop(true);
        else if (laadt && Motion.enabled()) {
            View v2 = Showcase.gastheer(m);
            if (v2 != null)
                Motion.straks(v2, 130);
        }
        return r;
    }

    private StaticLayout blok;
    private String blokVan = "";

    /** Maker, publisher and description on one card; what does not fit follows with a tap or R2. */
    private void tekenTekst(Canvas c, float x, float y, float breed, float onder, float maat) {
        // with the screens swapped the other screen has the whole text to scroll through
        String oms = m.swapped ? "" : omschrijving(), maker = maker(), uitgever = uitgever();
        if (oms.isEmpty() && maker.isEmpty() && uitgever.isEmpty()) {
            tekstPaginas = 1;
            return;
        }
        float px = Papier.px(c), rand = 11, boven = 15;
        String sleutel = maker + '|' + uitgever + '|' + oms + '|' + breed + '|' + Papier.inkt;
        if (blok == null || !sleutel.equals(blokVan)) {
            if (!blokVan.startsWith(maker + '|' + uitgever + '|' + oms + '|')) {
                tekstPagina = 0;
                tekstY = 0;
            }
            blokVan = sleutel;
            SpannableStringBuilder s = new SpannableStringBuilder();
            for (String[] f : new String[][] {{"Maker", maker}, {"Uitgever", uitgever}})
                if (!f[1].isEmpty()) {
                    int a = s.length() + (s.length() > 0 ? 1 : 0);
                    s.append(s.length() > 0 ? "\n" : "").append(T.ui(f[0])).append("  ");
                    int b = s.length();
                    s.append(f[1]);
                    s.setSpan(new android.text.style.ForegroundColorSpan(Papier.inkt2), a, b, 0);
                    s.setSpan(new android.text.style.TypefaceSpan(bold), a, s.length(), 0);
                }
            if (!oms.isEmpty())
                s.append(s.length() > 0 ? "\n" : "").append(oms);
            TextPaint t = new TextPaint(LETTER);
            t.setTypeface(body);
            t.setTextSize(maat);
            t.setColor(Papier.inkt);
            blok = StaticLayout.Builder.obtain(s, 0, s.length(), t, Math.max(1, (int) (breed - rand * 2))).setIncludePad(false)
                           .setLineSpacing(1, 1).build();
        }
        float ruimte = onder - y - 4, nodig = blok.getHeight() + boven + 9;
        boolean past = nodig <= ruimte;
        float voet = past ? 9 : 26, kijk = past ? blok.getHeight() : ruimte - boven - voet;
        if (kijk < 16) {
            tekstPaginas = 1;
            return;
        }
        // whole lines on every page
        List<Integer> begin = new ArrayList<>();
        begin.add(0);
        if (!past)
            for (int i = 0; i < blok.getLineCount(); i++)
                if (blok.getLineBottom(i) - blok.getLineTop(begin.get(begin.size() - 1)) > kijk + .5f && i > begin.get(begin.size() - 1))
                    begin.add(i);
        tekstPaginas = begin.size();
        tekstPagina = Math.max(0, Math.min(tekstPaginas - 1, tekstPagina));
        int eerste = begin.get(tekstPagina), laatste = tekstPagina + 1 < tekstPaginas ? begin.get(tekstPagina + 1) - 1 : blok.getLineCount() - 1;
        float doel = blok.getLineTop(eerste);
        long nu = SystemClock.uptimeMillis();
        if (!Motion.enabled() || Math.abs(tekstY - doel) < .4f)
            tekstY = doel;
        else {
            tekstY = doel + (tekstY - doel) * (float) Math.exp(-Math.min(48, nu - tekstTik) / 1000f * 18);
            m.invalidateTop(true);
        }
        tekstTik = nu;
        RectF r = new RectF(x, y + 4, x + breed, y + 4 + (past ? nodig : ruimte));
        Papier.kaart(c, r, 4, Papier.kaart, Papier.rand, 1);
        Papier.tape(c, r.centerX() - breed * .22f, r.top + px * .5f, px * 26, px * 5, -3, Papier.GOUD);
        c.save();
        float zicht = r.top + boven + (tekstY == doel ? blok.getLineBottom(laatste) - doel : kijk);
        c.clipRect(r.left + px, r.top + boven - (tekstY == doel ? 3 : 0), r.right - px, zicht + 1);
        c.translate(r.left + rand, r.top + boven - tekstY);
        blok.draw(c);
        c.restore();
        if (tekstPaginas > 1) {
            float cy = r.bottom - 13;
            c.drawRect(r.left + rand, cy - 11, r.right - rand, cy - 11 + px / 2, fill(Papier.zacht));
            text(c, tekstPagina + 1 + " / " + tekstPaginas, r.left + rand, cy, 13, 60, Papier.inkt2, bold, false);
            float rx = r.right - rand;
            if (m.controls.pad) {
                Papier.toets(c, "R2", rx - 10, cy, 16, false);
                Papier.toets(c, "L2", rx - 35, cy, 16, false);
                rx -= 52;
            }
            text(c, T.ui("Verder lezen"), rx - 76, cy, 13, 76, Papier.inkt2, bold, false);
            tekstVak.set(r);
        }
    }
    private void bladerTekst(int stap, boolean rond) {
        int n = rond ? Math.floorMod(tekstPagina + stap, tekstPaginas) : Math.max(0, Math.min(tekstPaginas - 1, tekstPagina + stap));
        if (n == tekstPagina)
            return;
        tekstPagina = n;
        tekstTik = SystemClock.uptimeMillis();
        m.playSfx(SoundEngine.MOVE);
        redrawTop();
    }

    // -------------------------------------------------------------------------
    // One screen
    // -------------------------------------------------------------------------

    /** The box on its scenery; a drag turns it, a tap opens the photos. */
    private final class Podium extends Delen.Vak {
        private final Showcase.HitMap raak = new Showcase.HitMap();
        private final RectF ruimte = new RectF();
        private float downX, downY, lastX;
        private boolean sleept;

        Podium() {
            super(m);
            raak.kaal = true;
            setClickable(true);
            setFocusable(false);
            setSoundEffectsEnabled(false);
            Game g = game();
            setContentDescription((g != null ? displayTitle(g) : store.base.title) + ", " + Systems.label(store.base.system));
        }
        @Override
        void beeld(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            c.scale(d, d);
            ruimte.set(0, 0, getWidth() / d, getHeight() / d);
            Showcase.podium(c, m, game(), ruimte, this, false, raak);
        }
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float d = getResources().getDisplayMetrics().density, x = e.getX() / d, y = e.getY() / d;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = lastX = x;
                    downY = y;
                    sleept = false;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!sleept && Math.abs(x - downX) > 8 && Math.abs(x - downX) > Math.abs(y - downY)) {
                        sleept = true;
                        lastX = x;
                    }
                    if (sleept) {
                        m.toneel.draai((x - lastX) * .7f);
                        lastX = x;
                        tik();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_UP:
                    if (sleept) {
                        m.toneel.los();
                        invalidate();
                    } else if (e.getActionMasked() == MotionEvent.ACTION_UP && Math.hypot(x - downX, y - downY) < 14
                            && raak.cover.contains(x, y))
                        performClick();
                    sleept = false;
                    return true;
                default:
                    return true;
            }
        }
        @Override
        public boolean performClick() {
            if (!isShown() || !isEnabled() || !visible() || m.lightbox != null) return false;
            super.performClick();
            openLightbox(hoesIndex());
            return true;
        }
    }

    /** Heart in the corner of the page, with its key in front when there is a controller. */
    final class Hart extends View {
        private final RectF tekenvak = new RectF();
        Hart() {
            super(m);
            setSoundEffectsEnabled(false);
            Motion.pressable(this, .92f);
            setOnClickListener(v -> toggleFavorite());
            setFocusable(false);
            bij();
        }
        void bij() {
            setContentDescription(T.ui(m.stars.contains(store.base.key()) ? "Verwijder uit favorieten" : "Bewaar als favoriet"));
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth() / d;
            c.scale(d, d);
            boolean aan = m.stars.contains(store.base.key());
            float r = w - Papier.px(c) * 3;
            RectF hoek = tekenvak;
            hoek.set(r - 28, 7, r, 33);
            Papier.kaart(c, hoek, 7, aan ? Papier.accent : Papier.kaart, Papier.rand, 1);
            icon(c, aan ? "liked" : "heart", hoek.centerX(), hoek.centerY(), 16, aan ? Papier.opAccent : Papier.inkt);
            if (m.controls.pad)
                Papier.toets(c, m.controls.favLabel(), hoek.left - 15, hoek.centerY(), 19, true);
        }
    }

    /**
     * The page on a single screen. Lying: box on the left, the rest scrolls on the right and the way back is
     * in the corner above it. Upright: box on top, the rest scrolls below and the way back is under the thumb.
     * With the screens swapped the box and the heart stand on the other screen already.
     */
    final class Pagina extends ViewGroup {
        final View podium = new Podium(), rol;
        final Hart hart = new Hart();
        final MediaLightbox.Knop terug;
        boolean liggend, metPodium;
        private int kopH, links, boven;

        Pagina(View rol) {
            super(m);
            this.rol = rol;
            setWillNotDraw(false);
            terug = new MediaLightbox.Knop(m, "Terug", m.controls.pad ? "B" : null, "back");
            terug.setOnClickListener(v -> {
                if (dialog != null && dialog.isShowing())
                    dialog.cancel();
            });
            terug.setFocusable(false);
            addView(podium);
            addView(hart);
            addView(rol);
            addView(terug);
        }
        @Override
        protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
            setMeasuredDimension(w, h);
            int b = w - getPaddingLeft() - getPaddingRight(), ho = h - getPaddingTop() - getPaddingBottom();
            liggend = b > ho * 1.1f;
            metPodium = !m.dual();
            podium.setVisibility(metPodium ? VISIBLE : GONE);
            hart.setVisibility(metPodium ? VISIBLE : GONE);
            links = metPodium && liggend ? Math.round(b * (ho < dp(m, 430) ? .42f : .44f)) : 0;
            boven = metPodium && !liggend ? Math.round(Math.min(ho * .40f, b / 1.19f)) : 0;
            kopH = dp(m, liggend ? 51 : 46);
            int kolom = b - links;
            if (metPodium)
                podium.measure(vast(liggend ? links : b), vast(liggend ? ho : boven));
            hart.measure(vast(dp(m, m.controls.pad ? 72 : 48)), vast(dp(m, 46)));
            int voet = liggend ? 0 : dp(m, 66);
            terug.measure(liggend ? MeasureSpec.makeMeasureSpec(kolom / 2, MeasureSpec.AT_MOST) : vast(kolom - dp(m, 28)), vast(dp(m, liggend ? 44 : 50)));
            rol.measure(vast(kolom), vast(ho - boven - kopH - voet));
        }
        private int vast(int n) {
            return MeasureSpec.makeMeasureSpec(Math.max(0, n), MeasureSpec.EXACTLY);
        }
        @Override
        protected void onLayout(boolean changed, int l0, int t0, int r0, int b0) {
            int l = getPaddingLeft(), t = getPaddingTop(), r = r0 - l0 - getPaddingRight(), b = b0 - t0 - getPaddingBottom();
            if (metPodium)
                podium.layout(l, t, l + podium.getMeasuredWidth(), t + podium.getMeasuredHeight());
            int hr = metPodium && liggend ? l + links : r;
            hart.layout(hr - hart.getMeasuredWidth(), t, hr, t + hart.getMeasuredHeight());
            int kt = t + boven + kopH;
            rol.layout(l + links, kt, r, kt + rol.getMeasuredHeight());
            if (liggend) {
                int x = l + links + dp(m, 14);
                terug.layout(x, t + dp(m, 2), x + terug.getMeasuredWidth(), t + dp(m, 2) + terug.getMeasuredHeight());
            } else {
                int y = b - dp(m, 8) - terug.getMeasuredHeight();
                terug.layout(l + links + dp(m, 14), y, r - dp(m, 14), y + terug.getMeasuredHeight());
            }
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.korrel;
            Papier.vel(c, 0, 0, getWidth(), getHeight());
            int l = getPaddingLeft() + links, t = getPaddingTop() + boven, r = getWidth() - getPaddingRight();
            float d = getResources().getDisplayMetrics().density;
            c.save();
            c.scale(d, d);
            float x = liggend ? terug.getRight() / d + 12 : l / d + 14;
            text(c, T.ui(TITLE), x, t / d + 23, 21, r / d - x - 14, Papier.inkt, display, false);
            c.restore();
            Papier.lat(c, l + 14 * d, t + kopH - px * 1.5f, r - l - 28 * d, px);
            if (!liggend)
                c.drawRect(l, rol.getBottom(), r, rol.getBottom() + px / 2, fill(Papier.zacht));
        }
        @Override
        protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            float px = Papier.korrel;
            // the edge of the sheet the box stands on
            if (metPodium && liggend)
                c.drawRect(getPaddingLeft() + links - px, 0, getPaddingLeft() + links, getHeight(), fill(Papier.rand));
            else if (metPodium)
                c.drawRect(0, getPaddingTop() + boven - px, getWidth(), getPaddingTop() + boven, fill(Papier.rand));
        }
    }

    void mountSoloFullScreen() {
        if (dialog == null || dialog.getWindow() == null)
            return;
        Window w = dialog.getWindow();
        if (!soloFullScreenMounted) {
            ViewGroup content = dialog.findViewById(android.R.id.content);
            if (content == null || soloBody == null || !(soloBody.getParent() instanceof ScrollView))
                return;
            soloFullScreenMounted = true;
            ScrollView sv = (ScrollView) soloBody.getParent();
            if (sv.getParent() instanceof ViewGroup)
                ((ViewGroup) sv.getParent()).removeView(sv);
            for (int i = 0; i < content.getChildCount(); i++)
                content.getChildAt(i).setVisibility(View.GONE);
            sv.setVerticalScrollBarEnabled(true);
            Pagina page = new Pagina(sv);
            page.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets safe = DeckView.safe(insets, !m.controls.pad);
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
            soloPageRoot = page;
            soloScroll = sv;
            soloFavBtn = page.hart;
            soloBackBtn = page.terug;
            rebuildSoloContent();
            content.addView(page, new FrameLayout.LayoutParams(-1, -1));
            Motion.noFocusHighlight(page);
        } else if (soloPageRoot != null && soloDual != m.dual()) {
            // the other screen came or went
            rebuildSoloContent();
            soloPageRoot.requestLayout();
        }
        w.setBackgroundDrawableResource(android.R.color.transparent);
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        Main.fullscreen(w);
    }

    void refreshSoloTheme() {
        if (!soloFullScreenMounted || dialog == null || !dialog.isShowing())
            return;
        rebuildSoloContent();
        if (soloPageRoot != null) {
            soloPageRoot.invalidate();
            for (int i = 0; i < soloPageRoot.getChildCount(); i++)
                soloPageRoot.getChildAt(i).invalidate();
        }
        mountSoloFullScreen();
    }

    private View buildSoloContainer() {
        ScrollView sv = new ScrollView(m);
        sv.setVerticalScrollBarEnabled(false);
        soloBody = new LinearLayout(m);
        soloBody.setOrientation(LinearLayout.VERTICAL);
        soloBody.setPadding(dp(m, 14), dp(m, 8), dp(m, 14), dp(m, 14));
        sv.addView(soloBody, new ViewGroup.LayoutParams(-1, -2));
        rebuildSoloContent();
        return sv;
    }
    private void sectie(String naam) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(m, 14);
        lp.bottomMargin = dp(m, 5);
        soloBody.addView(tekst(m, T.ui(naam), display, 17, Papier.inkt), lp);
    }

    void rebuildSoloContent() {
        if (soloBody == null)
            return;
        soloBody.removeAllViews();
        soloShotViews.clear();
        soloTegels.clear();
        soloPhotoScroll = null;
        soloDual = m.dual();
        BlueRoms.Details d = details();
        BlueRoms.Details own = ownDetails();
        android.util.DisplayMetrics dm = m.getResources().getDisplayMetrics();
        boolean laag = dm.heightPixels < dp(m, 430);

        // 1. The photos
        soloGalleryCount = new FotoKop(m);
        soloBody.addView(soloGalleryCount, new LinearLayout.LayoutParams(-1, dp(m, 26)));
        if (!photos.isEmpty()) {
            soloPhotoScroll = strook(m);
            LinearLayout strip = (LinearLayout) soloPhotoScroll.getChildAt(0);
            for (int i = 0; i < photos.size(); i++) {
                final int pos = i;
                Polaroid f = new Polaroid(m, i, photos.get(i));
                f.setOnClickListener(v -> {
                    if (m.dual()) {
                        // the other screen shows it large, with the way to the full screen under it
                        selectPhoto(pos, true);
                        return;
                    }
                    photoIndex = pos;
                    toonSoloFoto(false);
                    openLightbox(pos);
                });
                strip.addView(f, new LinearLayout.LayoutParams(dp(m, photos.get(i).cover ? laag ? 92 : 112 : laag ? 146 : 184), -1));
                soloShotViews.add(f);
            }
            soloBody.addView(soloPhotoScroll, new LinearLayout.LayoutParams(-1, dp(m, laag ? 116 : 146)));
        } else
            soloBody.addView(new GeenFotos(m), new LinearLayout.LayoutParams(-1, dp(m, laag ? 90 : 116)));

        // 2. The facts
        Kaartje kaart = new Kaartje(m);
        LinearLayout lijst = new LinearLayout(m);
        lijst.setOrientation(LinearLayout.VERTICAL);
        lijst.setPadding(dp(m, 15), dp(m, 18), dp(m, 10), dp(m, 13));
        vulFeiten(lijst, buildSpecRows(soloDual), 16, false);
        if (d == null && isMetadataLoading()) {
            TextView t = tekst(m, T.ui("Uitgebreide spelgegevens, screenshots en archiefinhoud worden opgehaald…"), body, 15, Papier.inkt);
            t.setPadding(0, dp(m, 8), 0, 0);
            lijst.addView(t, -1, -2);
        }
        kaart.addView(lijst, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(m, 8);
        soloBody.addView(kaart, clp);

        // 3. The words and the files in the package
        String oms = omschrijving();
        if (!oms.isEmpty()) {
            sectie("Over dit spel");
            TextView t = tekst(m, oms, body, 17, Papier.inkt);
            t.setLineSpacing(dp(m, 2), 1.1f);
            t.setBackground(new Papier.Blad(Papier.kaart, Papier.rand, dp(m, 5), 1));
            t.setPadding(dp(m, 14), dp(m, 11), dp(m, 14), dp(m, 14));
            soloBody.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        if (own != null && !own.files.isEmpty()) {
            sectie("Bestanden in pakket (" + own.files.size() + ")");
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < Math.min(8, own.files.size()); i++)
                s.append(i > 0 ? "\n" : "").append("• ").append(own.files.get(i));
            if (own.files.size() > 8)
                s.append("\n+ nog ").append(own.files.size() - 8);
            TextView t = tekst(m, s.toString(), bold, 15, Papier.inkt);
            t.setBackground(new Papier.Blad(Papier.kaart, Papier.rand, dp(m, 5), 1));
            t.setPadding(dp(m, 14), dp(m, 10), dp(m, 14), dp(m, 13));
            soloBody.addView(t, new LinearLayout.LayoutParams(-1, -2));
        }
        // 4. Games to go on with: the page of the game has them for a finger, a controller reaches them here
        if (m.controls.pad && !quickCards.isEmpty()) {
            sectie("Meer op " + Systems.label(store.base.system));
            for (int i = 0; i < quickCards.size(); i++) {
                final QuickCard qc = quickCards.get(i);
                Tegel t = new Tegel(m, qc);
                t.setOnClickListener(v -> qc.action.run());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(m, 62));
                lp.topMargin = i > 0 ? dp(m, 6) : 0;
                soloBody.addView(t, lp);
                soloTegels.add(t);
            }
        }
        soloKaart = Math.min(soloKaart, soloTegels.size() - 1);
        Motion.noFocusHighlight(soloBody);
        toonSoloKaart();
        toonSoloFoto(false);
    }
    /** Marks the photo L1 and R1 stand on and brings it into view. */
    private void toonSoloFoto(boolean schuif) {
        if (soloGalleryCount != null)
            soloGalleryCount.invalidate();
        for (int i = 0; i < soloShotViews.size(); i++)
            ((Polaroid) soloShotViews.get(i)).zet((m.controls.pad || m.dual()) && i == photoIndex, false);
        if (schuif && soloPhotoScroll != null)
            schuif(soloPhotoScroll, soloShotViews, photoIndex);
    }
}
