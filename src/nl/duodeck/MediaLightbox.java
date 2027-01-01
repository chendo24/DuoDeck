package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.Dialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Photos of a game on the whole screen: a pile of instant photos on squared paper with a contact print
 * below. L1 / R1, left / right, a swipe and the contact print turn over a photo; a pinch, a double tap or
 * A enlarge it. The cover can also stand up as a box that turns by hand. B closes.
 */
final class MediaLightbox {
    /** The dialog is owned by one activity and released in Main.onDestroy. */
    static MediaLightbox current() {
        Main owner = Main.live;
        return owner == null ? null : owner.lightbox;
    }

    /** Milliseconds a photo needs to leave the pile. */
    private static final int WEG = 260;
    private static final float GROOT = 2.2f;
    /** An instant photo looks the same by day and by night: undeveloped sheet, lines, grey and pen on it. */
    static final int FOTO_LEEG = 0xff2a3150, FOTO_LIJN = 0xffc9d2df, FOTO_GRIJS = 0xff434b72, FOTO_PEN = 0xfff6f8fb;
    static int fotopapier() {
        return night ? 0xffdfeee8 : 0xffffffff;
    }

    final Main m;
    final List<String> urls;
    final Bitmap fallback;
    final String title;
    final Dialog dialog;
    final float density;
    /** Whose photos these are; null when unknown, then there is no box to turn. */
    final Catalog.Game game;
    int index;

    final Album album;
    final Tafel tafel;
    final Knop sluit, actie;
    final HorizontalScrollView filmScroll;
    final Film film;
    final List<View> thumbs = new ArrayList<>();
    private final Bitmap[] beelden, mini;
    private final Set<String> mislukt = new HashSet<>();

    static void open(Main m, List<String> rawUrls, int startIdx, String title, Bitmap fallback) {
        if (m == null || m.isFinishing() || m.isDestroyed())
            return;
        if (m.lightbox != null)
            m.lightbox.dismiss();
        List<String> list = rawUrls == null ? Collections.emptyList() : new ArrayList<>(rawUrls);
        if (list.isEmpty() && fallback == null)
            return;
        new MediaLightbox(m, list, startIdx, title == null ? "" : title, fallback);
    }

    static boolean openForGame(Main m, Catalog.Game g) {
        return openForGame(m, g, null);
    }

    /** Every picture of a game, in the order in which they lie on the table. */
    static List<String> buildGallery(Catalog.Game g) {
        return Fotos.stapel(g);
    }
    /** How many pictures there are; a cover alone does not count as an album. */
    static int aantal(Catalog.Game g) {
        int n = buildGallery(g).size();
        return n > 1 ? n : 0;
    }
    static boolean openForGame(Main m, Catalog.Game g, String startUrl) {
        if (m == null || g == null)
            return false;
        List<String> gallery = buildGallery(g);
        Bitmap direct = Media.get(g);
        if (gallery.isEmpty() && direct == null) {
            m.toast("Geen afbeeldingen beschikbaar voor dit spel.");
            return false;
        }
        int startIdx = 0;
        if (startUrl != null && !startUrl.isEmpty()) {
            int pos = gallery.indexOf(startUrl);
            if (pos >= 0)
                startIdx = pos;
        }
        Bitmap fb = gallery.isEmpty() || (g.picture != null && g.picture.equals(gallery.get(startIdx))) ? direct : null;
        m.playSfx(SoundEngine.OPEN);
        open(m, gallery, startIdx, displayTitle(g), fb);
        return true;
    }

    /** The game on the page these photos were opened from. */
    private static Catalog.Game eigenaar(Main m, List<String> urls, Bitmap fb) {
        List<Catalog.Game> wie = new ArrayList<>();
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible())
            wie.add(m.gameInfoMgr.game());
        if (m.store != null && m.store.visible())
            wie.add(m.store.edition);
        if (m.libraryMgr != null && m.libraryMgr.visible()) {
            Library.Item it = m.libraryMgr.selectedItem(m.option);
            wie.add(it == null ? null : it.resolved);
        }
        wie.add(m.currentGame);
        wie.add(m.game());
        for (Catalog.Game g : wie) {
            if (g == null)
                continue;
            if (urls.isEmpty() ? fb != null && fb == Media.get(g) : hoort(g, urls.get(0)) || hoort(g, urls.get(urls.size() - 1)))
                return g;
        }
        return null;
    }
    private static boolean hoort(Catalog.Game g, String url) {
        BlueRoms.Details d = Fotos.van(g);
        String cover = Media.coverUrl(g);
        return url.equals(g.picture) || (!cover.isEmpty() && url.equals(cover))
                || g.blue != null && url.equals(g.blue.cover)
                || d != null && (d.covers.contains(url) || d.screenshots.contains(url));
    }
    /** Is this the front of the box? */
    private boolean voorkant(int i) {
        if (game == null)
            return false;
        if (urls.isEmpty())
            return fallback != null;
        String u = urls.get(i);
        String cover = Media.coverUrl(game);
        if (!cover.isEmpty() && u.equals(cover))
            return true;
        return i == 0 && "Spelhoes".equals(Fotos.naam(game, u));
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private MediaLightbox(Main owner, List<String> list, int startIdx, String heading, Bitmap fb) {
        m = owner;
        urls = list;
        fallback = fb;
        title = heading.replace("Schermafbeeldingen", "Foto's");
        density = m.getResources().getDisplayMetrics().density;
        index = urls.isEmpty() ? 0 : Math.max(0, Math.min(urls.size() - 1, startIdx));
        beelden = new Bitmap[Math.max(1, urls.size())];
        mini = new Bitmap[beelden.length];
        game = eigenaar(m, urls, fb);

        dialog = new Dialog(m, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        boolean toetsen = m.controls.pad;
        album = new Album(m);
        album.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets safe = insets.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.systemBars());
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        tafel = new Tafel(m);
        album.addView(tafel);

        film = new Film(m);
        filmScroll = new HorizontalScrollView(m);
        filmScroll.setHorizontalScrollBarEnabled(false);
        filmScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        filmScroll.setSoundEffectsEnabled(false);
        filmScroll.setFillViewport(true);
        filmScroll.setFocusable(false);
        FrameLayout midden = new FrameLayout(m);
        midden.addView(film, new FrameLayout.LayoutParams(-2, -1, Gravity.CENTER_HORIZONTAL));
        filmScroll.addView(midden, new FrameLayout.LayoutParams(-2, -1));
        if (urls.size() > 1) {
            maakFilm();
            album.addView(filmScroll);
        }

        sluit = new Knop(m, "Sluiten", toetsen ? "B" : null, "f_kruis");
        sluit.setOnClickListener(v -> {
            m.playSfx(SoundEngine.BACK);
            dismiss();
        });
        album.addView(sluit);
        actie = new Knop(m, "Groter", toetsen ? "A" : null, "search");
        actie.setOnClickListener(v -> doeActie());
        album.addView(actie);

        Motion.noFocusHighlight(album);
        dialog.setContentView(album);
        dialog.setOnKeyListener((dlg, code, event) -> handleKey(event));
        dialog.getWindow().getDecorView().setOnGenericMotionListener((v, e) -> {
            m.stick.volg(e);
            return false;
        });
        dialog.setOnDismissListener(d -> {
            if (m.lightbox == this)
                m.lightbox = null;
            if (m.lightbox == null)
                m.demp(false);
            tafel.wis();
            // whoever still holds on to this window does not hold on to its pictures
            Arrays.fill(beelden, null);
            Arrays.fill(mini, null);
            // the shelf lay still under the pictures
            if (Main.live == m && m.primary != null)
                m.primary.invalidate();
            // the game page held back new rows while the pictures stood open
            if (Main.live == m && m.store != null)
                m.store.refresh();
        });

        if (android.os.Build.VERSION.SDK_INT >= 33) {
            dialog.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {
                        m.playSfx(SoundEngine.BACK);
                        dismiss();
                    });
        }

        m.lightbox = this;
        try {
            dialog.show();
        } catch (WindowManager.BadTokenException ignored) {
            if (m.lightbox == this)
                m.lightbox = null;
            return;
        }
        m.demp(m.dual());
        m.melding.bij();
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Papier.papier));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            w.getDecorView().setPadding(0, 0, 0, 0);
            w.setDimAmount(0f);
            Main.fullscreen(w);
        }
        render(0);
    }

    // ---- Which photo ----

    private boolean dichtbij(int i) {
        int n = urls.size();
        return i == index || i == Math.floorMod(index + 1, n) || i == Math.floorMod(index - 1, n) || tafel != null && i == tafel.oud;
    }
    /** The picture itself. Only the photos around the chosen one are held on to, the cache decides about the rest. */
    private Bitmap echt(int i) {
        Bitmap b = beelden[i] != null ? beelden[i] : Media.getUrl(urls.get(i));
        if (dichtbij(i))
            beelden[i] = b;
        return b;
    }
    private Bitmap beeld(int i) {
        Bitmap b = urls.isEmpty() ? null : echt(i);
        if (b == null && i == 0)
            b = fallback;
        // the shop may have the cover already, from its own source
        return b == null && voorkant(i) ? Media.get(game) : b;
    }
    /** The same picture at the size of the film strip. */
    private Bitmap klein(int i, float w, float h) {
        if (mini[i] == null)
            mini[i] = verklein(echt(i), w, h);
        return mini[i] != null ? mini[i] : beeld(i);
    }
    /** A copy just large enough to cover w x h; the picture itself when it is no larger than that. */
    static Bitmap verklein(Bitmap b, float w, float h) {
        if (b == null || w <= 0 || h <= 0)
            return null;
        float k = Math.max(w / b.getWidth(), h / b.getHeight());
        return k > .8f ? b : Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
    }
    private void haal(int i, int keer) {
        if (urls.isEmpty() || echt(i) != null)
            return;
        // a full queue answers both here and through the callback; one answer is enough
        boolean[] klaar = {false};
        Runnable antwoord = () -> {
            if (!klaar[0]) {
                klaar[0] = true;
                gehaald(i, keer);
            }
        };
        if (!Media.loadUrl(m, urls.get(i), antwoord))
            antwoord.run();
    }
    /** Not there yet can also mean: a full queue, or pushed out of the cache by its neighbours. Then once more. */
    private void gehaald(int i, int keer) {
        if (m.lightbox != this)
            return;
        if (beeld(i) == null && mini[i] == null) {
            if (keer < 2)
                m.ui.postDelayed(() -> {
                    if (m.lightbox == this)
                        haal(i, keer + 1);
                }, 1100);
            else
                mislukt.add(urls.get(i));
        } else
            mislukt.remove(urls.get(i));
        if (i < thumbs.size())
            thumbs.get(i).invalidate();
        if (i == index && actie != null)
            toonActie();
        tafel.invalidate();
    }

    void refreshTheme() {
        if (m.lightbox != this || dialog == null || !dialog.isShowing())
            return;
        Window w = dialog.getWindow();
        if (w != null)
            w.setBackgroundDrawable(new ColorDrawable(Papier.papier));
        album.invalidate();
        tafel.invalidate();
        film.invalidate();
        sluit.invalidate();
        actie.invalidate();
        for (View v : thumbs)
            v.invalidate();
    }

    void step(int dir) {
        if (urls.size() <= 1)
            return;
        toon(Math.floorMod(index + dir, urls.size()), dir);
    }
    void jumpTo(int pos) {
        if (pos < 0 || pos >= urls.size() || pos == index)
            return;
        toon(pos, pos > index ? 1 : -1);
    }
    private void toon(int pos, int dir) {
        tafel.weg(index, dir);
        index = pos;
        m.playSfx(SoundEngine.TAB);
        render(dir);
        // the page these photos came from turns along, also on the other screen
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible())
            m.gameInfoMgr.volg(urls.get(pos));
    }

    private void render(int slideDir) {
        for (int i = 0; i < urls.size(); i++)
            if (!dichtbij(i))
                beelden[i] = null;
        haal(index, 0);
        if (urls.size() > 1) {
            haal(Math.floorMod(index + 1, urls.size()), 0);
            haal(Math.floorMod(index - 1, urls.size()), 0);
        }
        tafel.leg(slideDir == 0);
        actie.zet(voorkant(index) ? "3D-doosje" : "Groter", voorkant(index) ? "box" : "search");
        toonActie();
        for (View v : thumbs)
            v.invalidate();
        if (index < thumbs.size()) {
            final View target = thumbs.get(index);
            final int nu = index;
            filmScroll.post(() -> {
                if (m.lightbox != this || target.getParent() != film)
                    return;
                int x = nu == 0 ? 0 : Math.max(0, film.getLeft() + target.getLeft() - (filmScroll.getWidth() - target.getWidth()) / 2);
                if (Motion.enabled())
                    filmScroll.smoothScrollTo(x, 0);
                else
                    filmScroll.scrollTo(x, 0);
            });
        }
    }

    /** Nothing to enlarge while there is no picture. */
    private void toonActie() {
        actie.setVisibility(tafel.zicht(index) == null && !voorkant(index) ? View.INVISIBLE : View.VISIBLE);
    }

    /** A or the button at the side: enlarge the photo, or stand the cover up as a box; again to undo. */
    void doeActie() {
        if (actie.getVisibility() != View.VISIBLE)
            return;
        m.playSfx(SoundEngine.SELECT);
        if (tafel.zoomDoel > 1.01f) {
            tafel.vergroot(1, tafel.getWidth() / 2f, tafel.getHeight() / 2f, true);
        } else if (voorkant(index)) {
            tafel.zetDoos(!tafel.doosje);
            actie.zet(tafel.doosje ? "Plat" : "3D-doosje", tafel.doosje ? "photo" : "box");
        } else {
            tafel.vergroot(GROOT, tafel.getWidth() / 2f, tafel.getHeight() / 2f, true);
        }
    }
    private void zoomTekst() {
        if (!voorkant(index) || tafel.zoomDoel > 1.01f)
            actie.zet(tafel.zoomDoel > 1.01f ? "Passend" : "Groter", "search");
        else
            actie.zet("3D-doosje", "box");
    }

    boolean handleKey(KeyEvent e) {
        if (m.lightbox != this || !dialog.isShowing())
            return false;
        m.invoer();
        m.controls.key(e);
        int k = e.getKeyCode();
        if (e.getAction() != KeyEvent.ACTION_DOWN)
            return k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1
                    || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT
                    || k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK
                    || k == KeyEvent.KEYCODE_ESCAPE || KeyEvent.isGamepadButton(k);
        int dx = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : k == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0,
            dy = k == KeyEvent.KEYCODE_DPAD_UP ? -1 : k == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
        // an enlarged photo takes the arrows; L1 and R1 always turn over
        if ((dx != 0 || dy != 0) && tafel.stuur(dx, dy))
            return true;
        if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_DPAD_LEFT) {
            step(-1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_R1 || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            step(1);
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
            if (e.getRepeatCount() == 0) {
                m.playSfx(SoundEngine.BACK);
                dismiss();
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (e.getRepeatCount() == 0)
                doeActie();
            return true;
        }
        return KeyEvent.isGamepadButton(k) || (k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_CENTER);
    }

    void dismiss() {
        if (m.lightbox == this)
            m.lightbox = null;
        m.demp(false);
        try {
            if (dialog.isShowing())
                dialog.dismiss();
        } catch (Exception ignored) {
        }
    }

    // ---- The sheet and where everything lies on it ----

    /** Places title, buttons, photo and contact print; the photo gets all the room that is left. */
    final class Album extends ViewGroup {
        /** Buttons beside the photo (wide screens) or above and below it. */
        boolean zij, hoog;
        /** Room for one photo with its white edge. */
        final RectF plek = new RectF();
        /** Room for the title. */
        final RectF kop = new RectF();

        Album(Context ctx) {
            super(ctx);
        }
        @Override
        protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
            setMeasuredDimension(w, h);
            int l = getPaddingLeft(), t = getPaddingTop(), r = w - getPaddingRight(), b = h - getPaddingBottom(), rand = dp(10);
            // an upright screen has room to spare below a photo: larger prints there
            boolean staand = b - t > (r - l) * 1.4f;
            int filmH = urls.size() > 1 ? dp(b - t < dp(420) ? 56 : staand ? 104 : 66) : 0, cel = dp(b - t < dp(420) ? 62 : staand ? 120 : 74);
            for (View v : thumbs)
                v.getLayoutParams().width = cel;
            int ruimte = b - t - filmH - rand - (filmH > 0 ? dp(4) : rand);
            float zijde = (r - l - ruimte * 1.42f) / 2;
            zij = r - l > b - t && zijde >= dp(108);
            // the longest name of a button has to fit in full
            zijde = Math.max(zijde, dp(136));
            hoog = b - t > (r - l) * 1.04f;
            tafel.measure(vast(w), vast(h));
            filmScroll.measure(vast(r - l - (m.controls.pad ? dp(92) : 0)), vast(filmH));
            int vrij = MeasureSpec.makeMeasureSpec(zij ? Math.round(zijde) - rand - dp(4) : r - l, MeasureSpec.AT_MOST);
            sluit.measure(vrij, vast(dp(46)));
            actie.measure(vrij, vast(dp(46)));
            float onder = b - filmH - (filmH > 0 ? dp(4) : rand);
            if (zij) {
                plek.set(l + Math.min(zijde, dp(150)), t + rand, r - Math.min(zijde, dp(150)), onder);
                kop.set(l + rand, t + rand, l + zijde - dp(6), t + (b - t) * .55f);
            } else {
                int kopH = dp(46), knop = hoog ? 0 : actie.getMeasuredWidth() + dp(8);
                plek.set(l + dp(6), t + rand + kopH + dp(6), r - dp(6), onder - (hoog ? dp(46) + rand : 0));
                kop.set(l + rand, t + rand, r - rand - sluit.getMeasuredWidth() - knop - dp(10), t + rand + kopH);
            }
        }
        private int vast(int n) {
            return MeasureSpec.makeMeasureSpec(Math.max(0, n), MeasureSpec.EXACTLY);
        }
        @Override
        protected void onLayout(boolean changed, int l0, int t0, int r0, int b0) {
            int w = r0 - l0, h = b0 - t0, l = getPaddingLeft(), t = getPaddingTop(), r = w - getPaddingRight(), b = h - getPaddingBottom(),
                rand = dp(10);
            tafel.layout(0, 0, w, h);
            int fh = filmScroll.getMeasuredHeight(), fw = filmScroll.getMeasuredWidth();
            filmScroll.layout((l + r - fw) / 2, b - fh, (l + r + fw) / 2, b);
            zet(sluit, r - rand - sluit.getMeasuredWidth(), t + rand);
            if (zij)
                zet(actie, r - rand - actie.getMeasuredWidth(), t + rand + sluit.getMeasuredHeight() + dp(8));
            else if (hoog)
                zet(actie, (l + r - actie.getMeasuredWidth()) / 2, b - fh - rand - actie.getMeasuredHeight());
            else
                zet(actie, sluit.getLeft() - dp(8) - actie.getMeasuredWidth(), t + rand);
            tafel.invalidate();
        }
        private void zet(View v, int x, int y) {
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }

    /** Draws the pile and takes the fingers. */
    final class Tafel extends View implements Stick.Draait {
        private int oud = -1, kant;
        private long sinds = -10000;
        private float vanX, dragX, downX, downY, lastX, lastY;
        private boolean dragging, geknepen, neer, stick;
        private long tik;
        private float tapX, tapY;
        private boolean zoomAtTap;
        private VelocityTracker velocity;
        private final ScaleGestureDetector knijp;
        float zoom = 1, zoomDoel = 1, panX, panY;
        private boolean zoomt;
        boolean doosje;
        private float draai, draaiDoel, kantel = Doos.KANTEL, kantelDoel = Doos.KANTEL, vaart;
        private long vorig;

        Tafel(Context ctx) {
            super(ctx);
            setFocusable(false);
            setClickable(true);
            setSoundEffectsEnabled(false);
            knijp = new ScaleGestureDetector(ctx, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector d) {
                    if (doosje)
                        return false;
                    vergroot(Math.max(1, Math.min(5, zoom * d.getScaleFactor())), d.getFocusX(), d.getFocusY(), false);
                    return true;
                }
                @Override
                public boolean onScaleBegin(ScaleGestureDetector d) {
                    geknepen = true;
                    dragX = 0;
                    dragging = false;
                    return !doosje;
                }
            });
        }
        /** A new photo lies on top. */
        void leg(boolean eerste) {
            sinds = SystemClock.uptimeMillis();
            if (eerste)
                oud = -1;
            zoom = zoomDoel = 1;
            zoomt = false;
            panX = panY = 0;
            doosje = false;
            setContentDescription(urls.size() > 1 ? title + T.ui(", foto " + (index + 1) + " van " + urls.size()) : title);
            invalidate();
        }
        /** The photo that lay on top slides off the pile. */
        void weg(int i, int dir) {
            oud = i;
            kant = dir;
            vanX = dragX;
            dragX = 0;
        }
        void wis() {
            if (velocity != null) {
                velocity.recycle();
                velocity = null;
            }
        }
        void zetDoos(boolean aan) {
            doosje = aan;
            zoom = zoomDoel = 1;
            zoomt = false;
            panX = panY = 0;
            draai = aan ? 0 : draai;
            kantel = 0;
            draaiDoel = Doos.DRAAI;
            kantelDoel = Doos.KANTEL;
            vaart = 0;
            vorig = SystemClock.uptimeMillis();
            oud = -1;
            if (!Motion.enabled()) {
                draai = draaiDoel;
                kantel = kantelDoel;
            }
            invalidate();
        }
        @Override
        public View gast() {
            return this;
        }
        @Override
        public boolean staat() {
            return doosje;
        }
        @Override
        public boolean kantelt() {
            return true;
        }
        /** How far the box is turned, in degrees. */
        float hoek() {
            return draai;
        }
        /** Whether the box has reached the way it was asked to stand. */
        boolean rust() {
            return Math.abs(draai - draaiDoel) <= .15f && Math.abs(kantel - kantelDoel) <= .1f && Math.abs(vaart) <= 4;
        }
        /** The right stick turns the box, just like on every other page; it stays the way it is let go. */
        @Override
        public void draai(float graden, float helling) {
            stick = true;
            draaiDoel = draai += graden;
            kantelDoel = kantel = Math.max(-28, Math.min(32, kantel - helling));
            vaart = 0;
        }
        @Override
        public void los() {
            stick = false;
            vorig = SystemClock.uptimeMillis();
        }
        /** Arrow keys on an enlarged photo; false when they are free to turn over. A box is turned with the right stick. */
        boolean stuur(int dx, int dy) {
            if (doosje)
                return false;
            zoomKlaar();
            if (zoom <= 1.01f)
                return false;
            panX -= dx * getWidth() * .16f;
            panY -= dy * getHeight() * .16f;
            binnen();
            invalidate();
            return true;
        }
        /** Finishes a zoom that is still on its way, so that what follows starts from the size that was asked for. */
        private void zoomKlaar() {
            if (!zoomt)
                return;
            zoomt = false;
            naarZoom(zoomDoel);
        }
        private void naarZoom(float naar) {
            float k = naar / zoom, mx = album.plek.centerX(), my = album.plek.centerY();
            zoom = naar;
            panX = (knX - mx) - (knX - mx - panX) * k;
            panY = (knY - my) - (knY - my - panY) * k;
            binnen();
            if (zoom <= 1.01f)
                panX = panY = 0;
        }
        void vergroot(float naar, float fx, float fy, boolean rustig) {
            zoomKlaar();
            knX = fx;
            knY = fy;
            zoomDoel = naar;
            if (rustig && Motion.enabled()) {
                zoomt = true;
                vorig = SystemClock.uptimeMillis();
            } else
                naarZoom(naar);
            zoomTekst();
            invalidate();
        }
        private float knX, knY;
        private void binnen() {
            RectF f = foto(index);
            float over = dp(24), mx = Math.max(0, f.width() * zoom / 2 - getWidth() / 2f + over),
                  my = Math.max(0, f.height() * zoom / 2 - getHeight() / 2f + over);
            panX = Math.max(-mx, Math.min(mx, panX));
            panY = Math.max(-my, Math.min(my, panY));
        }

        private float rand() {
            return Math.max(Papier.korrel * 2, Math.min(dp(9), album.plek.height() * .022f));
        }
        private float voet() {
            return urls.size() > 1 ? Math.max(dp(21), rand() * 2) : rand() * 1.6f;
        }
        /** The picture, or its small copy while the picture comes back out of the store. */
        private Bitmap zicht(int i) {
            Bitmap b = urls.isEmpty() ? null : echt(i);
            return b != null ? b : !urls.isEmpty() && mini[i] != null ? mini[i] : beeld(i);
        }
        /** Where photo i lies with its white edge around it. */
        private RectF foto(int i) {
            Bitmap b = zicht(i);
            float rand = rand(), voet = voet(), v = b == null ? 1.5f : b.getWidth() / (float) Math.max(1, b.getHeight());
            RectF p = album.plek;
            float bw = p.width() - rand * 2, bh = p.height() - rand - voet, h = Math.min(bh, bw / v), w = h * v;
            float cx = p.centerX(), cy = p.centerY();
            return new RectF(Math.round(cx - w / 2 - rand), Math.round(cy - (h + rand + voet) / 2),
                    Math.round(cx + w / 2 + rand), Math.round(cy + (h + rand + voet) / 2));
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0)
                return;
            long nu = SystemClock.uptimeMillis();
            boolean beweeg = Motion.enabled(), loopt = false;
            Papier.vel(c, 0, 0, w, h);
            kop(c);
            float t = !beweeg ? 1 : Math.min(1, (nu - sinds) / (float) WEG), e = Motion.easeOutCubic(t);
            if (doosje) {
                loopt = tekenDoos(c, nu, beweeg);
            } else {
                if (zoomt) {
                    float dt = Math.min(48, nu - vorig) / 1000f, z = zoomDoel + (zoom - zoomDoel) * (float) Math.exp(-dt * 16);
                    vorig = nu;
                    zoomt = Math.abs(z - zoomDoel) >= .01f;
                    naarZoom(zoomt ? z : zoomDoel);
                    loopt |= zoomt;
                }
                boolean schuift = oud >= 0 && t < 1 && oud < beelden.length;
                if (dragX != 0 && urls.size() > 1) {
                    // the neighbour lies ready below while the finger pulls this one away
                    int buur = Math.floorMod(index + (dragX < 0 ? 1 : -1), urls.size());
                    float deel = Math.min(1, Math.abs(dragX) / Math.max(1f, w * .6f));
                    loopt |= polaroid(c, buur, 0, 0, 2.2f * (1 - deel), .955f + .045f * deel);
                    loopt |= polaroid(c, index, dragX, Math.abs(dragX) * .04f, dragX / w * 9f, 1);
                } else if (schuift) {
                    loopt |= polaroid(c, index, 0, 0, (kant > 0 ? 2.2f : -2.2f) * (1 - e), .955f + .045f * e);
                    RectF f = foto(oud);
                    float ver = (w + f.width()) / 2 + dp(20), x = vanX + (-kant * ver - vanX) * e;
                    loopt |= polaroid(c, oud, x, Math.abs(x) * .04f, x / w * 9f, 1);
                    loopt = true;
                } else {
                    float in = oud < 0 && t < 1 ? 1 - e : 0;
                    if (urls.size() > 1 && zoom <= 1.01f) {
                        stapel(c, 1.7f);
                        stapel(c, -1.3f);
                    }
                    loopt |= polaroid(c, index, panX, panY, in * 3f, zoom * (1 + in * .07f));
                    loopt |= t < 1;
                }
            }
            if (urls.size() > 1 && m.controls.pad) {
                float ty = filmScroll.getTop() + filmScroll.getHeight() * .46f;
                c.save();
                c.scale(density, density);
                Papier.toets(c, "L1", filmScroll.getLeft() / density - 22, ty / density, 24, true);
                Papier.toets(c, "R1", filmScroll.getRight() / density + 22, ty / density, 24, true);
                c.restore();
            }
            if (loopt)
                postInvalidateOnAnimation();
        }
        private void kop(Canvas c) {
            if (title.isEmpty() || zoom > 1.01f)
                return;
            RectF k = album.kop;
            c.save();
            c.scale(density, density);
            float br = k.width() / density, ho = k.height() / density;
            if (br > 40)
                Papier.titel(c, title, k.left / density, k.top / density + (album.zij ? 0 : 4), br, album.zij ? ho : 40,
                        album.zij ? smal(br) : 22, 14, album.zij ? 9 : 2, 1);
            c.restore();
        }
        private float maat, voor;
        /** Beside a photo there is little width: the largest letters that need the fewest strips. */
        private float smal(float br) {
            if (voor == br)
                return maat;
            voor = br;
            int minst = 99;
            android.text.TextPaint t = new android.text.TextPaint(1);
            t.setTypeface(display);
            for (float m = 24; m >= 16; m--) {
                t.setTextSize(m);
                int n = android.text.StaticLayout.Builder.obtain(title, 0, title.length(), t, Math.max(1, (int) (br - 9 - m * .62f))).build().getLineCount();
                if (n < minst) {
                    minst = n;
                    maat = m;
                }
            }
            return maat;
        }
        /** Edge of a photo further down the pile. */
        private void stapel(Canvas c, float graden) {
            RectF f = foto(index);
            float px = Papier.korrel;
            c.save();
            c.rotate(graden, f.centerX(), f.centerY());
            c.drawRect(f.left + px, f.top + px, f.right + px, f.bottom + px, fill(Papier.schaduw));
            c.drawRect(f, fill(Papier.kaart));
            Papier.rand(c, f, 0, px / 2, Papier.zacht);
            c.restore();
        }
        /** One instant photo; its picture always keeps its own shape. Returns true while it still develops. */
        private boolean polaroid(Canvas c, int i, float x, float y, float graden, float schaal) {
            Bitmap b = zicht(i);
            RectF f = foto(i);
            float px = Papier.korrel, rand = rand();
            RectF in = new RectF(f.left + rand, f.top + rand, f.right - rand, f.bottom - voet());
            boolean loopt = false;
            c.save();
            c.translate(x, y);
            c.scale(schaal, schaal, f.centerX(), f.centerY());
            if (graden != 0)
                c.rotate(graden, f.centerX(), f.centerY());
            c.drawRect(f.left + px * 2, f.top + px * 2, f.right + px * 2, f.bottom + px * 2, fill(Papier.schaduw));
            c.drawRect(f, fill(fotopapier()));
            Papier.rand(c, new RectF(f.left + 1, f.top + 1, f.right - 1, f.bottom - 1), 0, px / 2, Papier.rand);
            if (b != null) {
                Paint p = new Paint();
                // small old screens keep hard pixels, larger pictures are smoothed
                p.setFilterBitmap(in.width() * schaal / b.getWidth() < 3f);
                c.drawBitmap(b, null, in, p);
            } else {
                c.drawRect(in, fill(FOTO_LEEG));
                c.save();
                c.clipRect(in);
                boolean kapot = !urls.isEmpty() && mislukt.contains(urls.get(i));
                float maat = Math.max(1, Math.round(in.height() * .26f / (16 * px))) * 16 * px;
                if (kapot) {
                    Papier.prent(c, "photo", in.centerX(), in.centerY() - maat * .3f, maat, FOTO_LIJN, Papier.accent, FOTO_GRIJS);
                    text(c, T.ui("Geen afbeelding"), in.centerX(), in.centerY() + maat * .55f, dp(17), in.width() * .9f, FOTO_PEN, bold, true);
                } else {
                    float voet = in.centerY() + maat * .5f;
                    shimmer(c, in);
                    c.drawRect(in.centerX() - maat * .8f, voet, in.centerX() + maat * .8f, voet + px, fill(FOTO_LIJN));
                    Dop.teken(c, false, Dop.REN, Dop.tik(Dop.STAP), in.centerX(), voet, maat / 16, false, FOTO_PEN, Papier.accent);
                    if (Motion.enabled())
                        Motion.straks(this, Dop.straks(Dop.STAP));
                }
                c.restore();
            }
            if (urls.size() > 1)
                text(c, (i + 1) + " / " + urls.size(), f.centerX(), (in.bottom + f.bottom) / 2, Math.min(dp(16), voet() * .74f), f.width() * .6f,
                        Papier.opAccent, display, true);
            c.restore();
            return loopt;
        }
        private boolean tekenDoos(Canvas c, long nu, boolean beweeg) {
            float dt = Math.min(48, Math.max(0, nu - vorig)) / 1000f;
            vorig = nu;
            boolean loopt = false;
            if (!dragging && !stick && beweeg) {
                if (Math.abs(vaart) > 4) {
                    draaiDoel += vaart * dt;
                    draai = draaiDoel;
                    vaart *= (float) Math.exp(-dt * 3.2f);
                    loopt = true;
                } else if (Math.abs(draai - draaiDoel) > .15f || Math.abs(kantel - kantelDoel) > .1f) {
                    float k = (float) Math.exp(-dt * 9);
                    draai = draaiDoel + (draai - draaiDoel) * k;
                    kantel = kantelDoel + (kantel - kantelDoel) * k;
                    loopt = true;
                }
            }
            RectF p = album.plek;
            Bitmap b = beeld(index);
            float hoek = ((draai + 180) % 360 + 360) % 360 - 180;
            // the side of a wide box comes far forward halfway a turn, and is larger there
            float breed = b == null ? .7f : b.getWidth() / (float) Math.max(1, b.getHeight()), hoog = Math.min(.84f, 1.05f - .22f * breed);
            Doos.teken(c, game, b, p.centerX(), p.bottom - p.height() * .10f, p.width() * .86f, p.height() * hoog, hoek, kantel, 1, true);
            c.save();
            c.scale(density, density);
            String s = (urls.size() > 1 ? (index + 1) + " / " + urls.size() + "  ·  " : "") + (m.controls.pad ? "Draai met R3" : "Sleep om te draaien");
            float br = Papier.etiketBreed(null, s, 26);
            Papier.etiket(c, null, s, p.centerX() / density - br / 2, p.bottom / density - 14, 26, Papier.kaart, Papier.inkt, br);
            c.restore();
            return loopt;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                wis();
                zoomKlaar();
                velocity = VelocityTracker.obtain();
                downX = lastX = e.getX();
                downY = lastY = e.getY();
                dragX = 0;
                dragging = geknepen = false;
                neer = true;
                vaart = 0;
            }
            if (velocity != null)
                velocity.addMovement(e);
            if (!doosje)
                knijp.onTouchEvent(e);
            if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) {
                // go on with the finger that stays
                int blijft = action == MotionEvent.ACTION_POINTER_UP && e.getActionIndex() == 0 ? 1 : 0;
                lastX = e.getX(blijft);
                lastY = e.getY(blijft);
                return true;
            }
            float slop = dp(14), dx = e.getX() - downX, dy = e.getY() - downY;
            if (action == MotionEvent.ACTION_MOVE) {
                boolean vrij = doosje || zoom > 1.01f;
                if (!dragging && !geknepen && (vrij ? Math.hypot(dx, dy) > slop * .5f
                        : urls.size() > 1 && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.1f))
                    dragging = true;
                if (doosje && dragging) {
                    draai += (e.getX() - lastX) / density * .55f;
                    kantel = Math.max(-28, Math.min(32, kantel - (e.getY() - lastY) / density * .3f));
                    draaiDoel = draai;
                    kantelDoel = kantel;
                } else if (zoom > 1.01f && (dragging || geknepen) && !knijp.isInProgress()) {
                    panX += e.getX() - lastX;
                    panY += e.getY() - lastY;
                    binnen();
                } else if (dragging && !vrij)
                    dragX = dx;
                lastX = e.getX();
                lastY = e.getY();
                if (dragging || geknepen)
                    invalidate();
                return true;
            }
            if (action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL)
                return true;
            float vx = 0;
            if (velocity != null) {
                velocity.computeCurrentVelocity(1000);
                vx = velocity.getXVelocity();
            }
            wis();
            boolean los = action == MotionEvent.ACTION_UP;
            if (doosje && dragging) {
                vaart = los && Motion.enabled() ? Math.max(-700, Math.min(700, vx / density * .55f)) : 0;
                vorig = SystemClock.uptimeMillis();
            } else if (dragging && zoom <= 1.01f && !geknepen) {
                float threshold = getWidth() * .16f;
                if (los && (Math.abs(dragX) > threshold || Math.abs(vx) > dp(420)))
                    step((Math.abs(dragX) >= threshold ? dragX < 0 : vx < 0) ? 1 : -1);
                else {
                    // not far enough: it slides back onto the pile
                    ValueTerug.start(this, dragX);
                }
            } else if (los && !geknepen && !dragging && neer && Math.hypot(dx, dy) <= slop) {
                long nu = SystemClock.uptimeMillis();
                if (!doosje && nu - tik < 320) {
                    tik = 0;
                    tapX = e.getX();
                    tapY = e.getY();
                    zoomAtTap = true;
                    try {
                        performClick();
                    } finally {
                        zoomAtTap = false;
                    }
                } else
                    tik = nu;
            }
            dragging = false;
            neer = false;
            invalidate();
            return true;
        }

        @Override
        public boolean performClick() {
            if (doosje || !isShown() || !isEnabled() || m.lightbox != MediaLightbox.this) return false;
            super.performClick();
            vergroot(zoomDoel > 1.01f ? 1 : GROOT, zoomAtTap ? tapX : getWidth() * .5f,
                    zoomAtTap ? tapY : getHeight() * .5f, true);
            return true;
        }
    }

    /** Lets a photo that was not pulled far enough glide back. */
    private static final class ValueTerug {
        static void start(Tafel t, float van) {
            if (!Motion.enabled()) {
                t.dragX = 0;
                return;
            }
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(van, 0).setDuration(200);
            a.setInterpolator(Motion.EMPHASIZED);
            a.addUpdateListener(v -> {
                if (t.neer || t.oud >= 0 && SystemClock.uptimeMillis() - t.sinds < WEG) {
                    v.cancel();
                    return;
                }
                t.dragX = (Float) v.getAnimatedValue();
                t.invalidate();
            });
            a.start();
        }
    }

    // ---- Contact print ----

    private void maakFilm() {
        film.removeAllViews();
        thumbs.clear();
        for (int i = 0; i < urls.size(); i++) {
            final int pos = i;
            View cel = new View(m) {
                private final RectF tekenvak = new RectF();
                @Override
                protected void onDraw(Canvas c) {
                    float w = getWidth(), h = getHeight(), px = Papier.korrel;
                    boolean hot = pos == index;
                    float in = hot ? px * 1.5f : px * 2;
                    RectF r = tekenvak;
                    r.set(in, in, w - in, h - in);
                    Bitmap b = klein(pos, w, h);
                    c.drawRect(r, fill(FOTO_LEEG));
                    if (b != null) {
                        c.save();
                        c.clipRect(r);
                        c.drawBitmap(b, null, fillCrop(b, r), bitmapPaint);
                        if (!hot)
                            c.drawRect(r, fill(0x50101533));
                        c.restore();
                    } else
                        Papier.prent(c, "photo", w / 2, h / 2, Math.min(w, h) * .55f, FOTO_LIJN, Papier.accent, FOTO_GRIJS);
                    if (hot) {
                        RectF k = tekenvak;
                        k.set(0, 0, w, h);
                        c.drawRect(0, 0, w, px, fill(Papier.opAccent));
                        c.drawRect(0, h - px, w, h, fill(Papier.opAccent));
                        c.drawRect(0, 0, px, h, fill(Papier.opAccent));
                        c.drawRect(w - px, 0, w, h, fill(Papier.opAccent));
                        Papier.kniplijn(c, k, Papier.accent, Motion.enabled() ? SystemClock.uptimeMillis() / 110 % 6 / 6f : 0);
                        if (Motion.enabled())
                            Motion.sier(this, 110);
                    }
                }
            };
            cel.setContentDescription(T.ui("Foto " + (i + 1) + " van " + urls.size()));
            cel.setFocusable(false);
            cel.setSoundEffectsEnabled(false);
            Motion.pressable(cel, .93f);
            cel.setOnClickListener(v -> jumpTo(pos));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(74), -1);
            lp.leftMargin = i > 0 ? dp(4) : 0;
            film.addView(cel, lp);
            thumbs.add(cel);
            haal(i, 0);
        }
    }
    /** A strip of film: dark, with a row of holes along both edges. */
    static final class Film extends LinearLayout {
        Film(Context ctx) {
            super(ctx);
            setWillNotDraw(false);
            setClipChildren(false);
            float px = Papier.korrel;
            setPadding(Math.round(px * 3), Math.round(px * 4), Math.round(px * 3), Math.round(px * 4));
        }
        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), px = Papier.korrel;
            c.drawRect(0, 0, w, h, fill(night ? Papier.map : Papier.strook));
            Paint gat = fill(Papier.papier);
            for (float x = px * 2; x < w - px * 2; x += px * 4) {
                c.drawRect(x, px, x + px * 2, px * 3, gat);
                c.drawRect(x, h - px * 3, x + px * 2, h - px, gat);
            }
        }
    }

    /** A thick paper button that shows its key when there is a controller. */
    static final class Knop extends View {
        private final RectF tekenvak = new RectF(), kader = new RectF();
        private final android.text.TextPaint liniaal = new android.text.TextPaint(1);
        private String tekst, prent, toets;
        final boolean hoofd;

        Knop(Context ctx, String tekst, String toets, String prent) {
            this(ctx, tekst, toets, prent, false);
        }
        Knop(Context ctx, String tekst, String toets, String prent, boolean hoofd) {
            super(ctx);
            this.toets = toets;
            this.hoofd = hoofd;
            setSoundEffectsEnabled(false);
            setClickable(true);
            zet(tekst, prent);
        }
        void zet(String t, String p) {
            t = T.ui(t);
            if (t.equals(tekst) && p.equals(prent))
                return;
            tekst = t;
            prent = p;
            setContentDescription(tekst);
            requestLayout();
            invalidate();
        }
        /** The key that does the same; null when there is no controller. */
        void toets(String t) {
            if (Objects.equals(t, toets))
                return;
            toets = t;
            requestLayout();
            invalidate();
        }
        private float breed() {
            android.text.TextPaint t = liniaal;
            t.setTypeface(bold);
            t.setTextSize(17);
            return t.measureText(tekst) + 14 + 24 + 12;
        }
        @Override
        protected void onMeasure(int ws, int hs) {
            float d = getResources().getDisplayMetrics().density;
            int w = Math.round(breed() * d), h = MeasureSpec.getMode(hs) == MeasureSpec.UNSPECIFIED ? Math.round(46 * d) : MeasureSpec.getSize(hs);
            if (MeasureSpec.getMode(ws) == MeasureSpec.EXACTLY)
                w = MeasureSpec.getSize(ws);
            else if (MeasureSpec.getMode(ws) == MeasureSpec.AT_MOST)
                w = Math.min(w, MeasureSpec.getSize(ws));
            setMeasuredDimension(w, h);
        }
        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density, w = getWidth() / d, h = getHeight() / d;
            c.scale(d, d);
            boolean hot = isFocused();
            int vul = hoofd ? Papier.accent : hot ? Papier.strook : Papier.kaart, kleur = hoofd ? Papier.opAccent : hot ? Papier.strookTekst : Papier.inkt;
            RectF in = tekenvak;
            in.set(0, 0, w, h);
            Papier.drukknop(c, in, 10, vul, 2, isPressed() ? 1 : 0);
            if (hoofd && hot) {
                kader.set(in.left + 3, in.top + 3, in.right - 3, in.bottom - 3);
                Papier.kniplijn(c, kader, Papier.opAccent, 0);
            }
            float inhoud = Math.min(w - 8, breed() - 14), x = (w - inhoud) / 2, cy = in.centerY();
            // a narrow button writes a little smaller before it leaves letters out
            android.text.TextPaint t = liniaal;
            t.setTypeface(bold);
            float maat = 17;
            t.setTextSize(maat);
            while (maat > 13 && t.measureText(tekst) > w - x - 33) t.setTextSize(maat -= .5f);
            if (toets != null)
                Papier.toets(c, toets, x + 11, cy, 21, !hot && !hoofd || hoofd);
            else
                icon(c, prent, x + 11, cy, 20, kleur);
            text(c, tekst, x + 29, cy, maat, w - x - 32, kleur, bold, false);
        }
    }
}
