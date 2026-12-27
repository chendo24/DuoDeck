package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Coordinates are expressed in local artwork units, with real Android child views for touch and
 * accessibility.
 */
final class DeckView extends FrameLayout implements Delen.Gast {
    final Main m;
    final boolean secondary;
    int mode = -1, oldW, oldH;
    boolean padProfile, listProfile;
    int cols = 3, lines = 2, first;
    float scale, width, height;
    final SoloGrid solo = new SoloGrid(this);
    final Werkblad blad;
    /** The pop-up page beside the shelf when there is one screen. */
    Podium podium;
    /** What a finger holds down right now: the name of a button or the place of a game. */
    String druk;
    int drukTegel = -1;
    ListShelf listShelf;
    final Showcase.HitMap topHits = new Showcase.HitMap();
    float topScale = 1f;
    private final Veeg veeg = new Veeg();
    List<Catalog.Group> known;
    final Set<String> ambiguous = new HashSet<>();
    final String[] tools = {"home", "pad", "library", "liked", "download", "gear"};
    final String[] names = {"Home", "Systemen", "Bibliotheek", "Favorieten", "Downloads", "Instellingen"};
    float downX, downY;
    boolean swiping, hasBanner, needsFrame;
    // Clocks for turning a page, the view switch and the cover that turns over
    float toggleFrom, toggleTo;
    long pageSlideAt, toggleAt, liftFrameMs;
    int activeHotIdx = -1, prevHotIdx = -1;
    float activeLift, prevLift;
    boolean pendingRefresh;
    static final int TOGGLE_MS = 200;

    void animateToggle(boolean toList) {
        float cur = togglePos();
        toggleFrom = cur;
        toggleTo = toList ? 1f : 0f;
        toggleAt = SystemClock.uptimeMillis();
        invalidate();
    }
    float togglePos() {
        float target = m.listView() ? 1f : 0f;
        if (!Motion.enabled() || toggleAt == 0)
            return target;
        long dt = SystemClock.uptimeMillis() - toggleAt;
        if (dt >= TOGGLE_MS) {
            toggleAt = 0;
            return target;
        }
        needsFrame = true;
        return toggleFrom + (toggleTo - toggleFrom) * Motion.emphasized(dt / (float) TOGGLE_MS);
    }
    void startPageSlide(int dir) {
        if (Motion.enabled() && dir != 0)
            pageSlideAt = SystemClock.uptimeMillis();
    }
    /** When this page draws itself again, 0 = no plans. */
    long tikOm;
    private final Runnable tik = () -> {
        tikOm = 0;
        tik();
    }, beeld = this::tik;
    /** What stands on the pop-up page here, in parts that can be shown again. */
    private final Delen delen = new Delen(this);
    /** Something on this page asked for another picture. */
    boolean gevraagd;
    @Override
    public void tik() {
        if (m.bedekt() || m.wacht())
            return;
        delen.tik();
        blad.tik();
        super.invalidate();
    }
    /** Redraws this page only, later. The pop-up page beside it keeps its own time. */
    void straks(int ms) {
        long nu = SystemClock.uptimeMillis(), wanneer = nu + ms;
        gevraagd |= Motion.enabled();
        if (!Motion.enabled() || tikOm > nu && tikOm <= wanneer || m.bedekt() || m.wacht())
            return;
        removeCallbacks(tik);
        tikOm = wanneer;
        postDelayed(tik, ms);
    }
    @Override
    public void invalidate() {
        // the constructor of View calls this as well
        if (blad != null) {
            delen.vuil();
            blad.vuil();
        }
        if (m != null && m.bedekt())
            return;
        super.invalidate();
        if (podium != null)
            podium.invalidate();
    }
    /** Nobody has touched anything for a while, or a window has the attention: the paper may lie still. */
    boolean stil() {
        return !Motion.enabled() || SystemClock.uptimeMillis() - m.laatsteInvoer > 25000
                || m.current != null && m.current.isShowing();
    }
    /** The cutting line around the one thing that is chosen; it walks at the pace of a pixel picture. */
    void kniplijn(Canvas c, RectF r, int kleur) {
        boolean stil = stil();
        Papier.kniplijn(c, r, kleur, stil ? 0 : SystemClock.uptimeMillis() / 110 % 4 / 4f);
        if (!stil)
            straks(110);
    }
    void advanceCardLift(int hotIdx) {
        long now = SystemClock.uptimeMillis();
        if (!Motion.enabled()) {
            activeHotIdx = hotIdx;
            prevHotIdx = -1;
            activeLift = hotIdx >= 0 ? 1f : 0f;
            prevLift = 0f;
            liftFrameMs = now;
            return;
        }
        if (hotIdx != activeHotIdx) {
            if (activeHotIdx >= 0 && activeLift > 0.02f) {
                prevHotIdx = activeHotIdx;
                prevLift = activeLift;
            }
            activeHotIdx = hotIdx;
            activeLift = 0f;
            liftFrameMs = now;
        }
        float dt = Math.max(0.001f, Math.min(0.050f, (now - liftFrameMs) / 1000f));
        liftFrameMs = now;
        float k = 1f - (float) Math.exp(-dt * 21f);
        if (activeHotIdx >= 0 && activeLift < 0.996f) {
            activeLift += (1f - activeLift) * k;
            if (activeLift >= 0.996f)
                activeLift = 1f;
            else
                needsFrame = true;
        }
        if (prevHotIdx >= 0 && prevLift > 0.004f) {
            prevLift *= (1f - k);
            if (prevLift <= 0.004f) {
                prevLift = 0f;
                prevHotIdx = -1;
            } else {
                needsFrame = true;
            }
        }
    }
    DeckView(Context c, Main m, boolean secondary) {
        super(c);
        this.m = m;
        this.secondary = secondary;
        blad = new Werkblad(this);
        setWillNotDraw(false);
        setFocusable(false);
        setDefaultFocusHighlightEnabled(false);
        setBackgroundColor(Papier.papier);
        setOnApplyWindowInsetsListener((v, insets) -> {
            Insets a = safe(insets, !m.dual() && !m.controls.pad);
            if (getPaddingLeft() != a.left || getPaddingTop() != a.top
                    || getPaddingRight() != a.right || getPaddingBottom() != a.bottom) {
                setPadding(a.left, a.top, a.right, a.bottom);
                post(this::rebuild);
            }
            return insets;
        });
    }
    static Insets safe(WindowInsets insets, boolean touch) {
        Insets safe = insets.getInsets(WindowInsets.Type.displayCutout());
        if (!touch)
            return safe;
        Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
        Insets gestures = insets.getInsets(WindowInsets.Type.mandatorySystemGestures());
        // The hidden three-button bar still reports a mandatory gesture area on some devices.
        // Leave room for the bottom gesture handle only, never for a hidden side bar.
        Insets buttons = insets.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement());
        return Insets.of(Math.max(safe.left, bars.left), Math.max(safe.top, bars.top),
                Math.max(safe.right, bars.right),
                Math.max(Math.max(safe.bottom, bars.bottom), buttons.bottom == 0 ? gestures.bottom : 0));
    }
    boolean mobile() {
        return mode == 0 && solo.scroll;
    }
    boolean listScroll() {
        return listProfile && (mode == 2 || (mode == 0 && !solo.scroll));
    }
    boolean grid() {
        return mode >= 0 && mode != 1;
    }
    int per() {
        return cols * lines;
    }
    int page() {
        return m.index / per();
    }
    @Override
    public void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (mode == 0 && oldW > 0 && oldH > 0 && (w > h) != (oldW > oldH) && !isInLayout())
            rebuild();
        else
            post(this::rebuild);
    }
    /** Existing rows are recycled in place. Refresh their accessible text without moving focus. */
    void relabel() {
        if (solo.phone != null)
            solo.phone.relabel();
        if (listShelf != null)
            listShelf.relabel();
    }
    void rebuild() {
        int w = getWidth() - getPaddingLeft() - getPaddingRight(),
            h = getHeight() - getPaddingTop() - getPaddingBottom();
        if (w <= 0 || h <= 0)
            return;
        int next = !m.dual() ? 0 : m.swapped == secondary ? 1 : 2;
        boolean wantList = m.listView();
        if (next == mode && w == oldW && h == oldH && padProfile == m.controls.pad
                && listProfile == wantList) {
            refresh();
            return;
        }
        oldW = w;
        oldH = h;
        mode = next;
        padProfile = m.controls.pad;
        listProfile = wantList;
        requestApplyInsets();
        if (mode == 0) {
            solo.measure(w, h);
            refresh();
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        float minDimDp = Math.min(w, h) / Math.max(1f, density);
        float targetShort = minDimDp >= 720f ? 480f : 360f;
        scale = Math.min(w / (targetShort * 1.3333f), h / targetShort);
        width = w / scale;
        height = h / scale;
        blad.meet(0, 0, width, height, 45, true, listProfile);
        first = page() * per();
        refresh();
    }
    /** Title of the page that lay on the lower screen last. */
    private String vorigBlad = "";
    /**
     * With two screens: a window that is really in sight lies over this one. What was here then stays as it
     * is, so no bare paper shows while that window comes or goes.
     */
    private boolean toegedekt() {
        return !secondary && m.dual() && m.current != null && m.current.isShowing()
                && (mode != 1 || m.current.getListView() == null && (m.gameInfoMgr == null || !m.gameInfoMgr.visible()));
    }
    void refresh() {
        if (mode < 0)
            return;
        if (isInLayout()) {
            if (!pendingRefresh) {
                pendingRefresh = true;
                post(() -> {
                    pendingRefresh = false;
                    refresh();
                });
            }
            return;
        }
        if (toegedekt()) {
            Remote.sync(m, mode == 1);
            return;
        }
        setBackgroundColor(Papier.papier);
        if (mode == 0 && (solo.list != m.listView() || solo.narrow && solo.spacious != solo.wantSpacious(oldW, oldH)
                || solo.scroll && solo.setupVisible != solo.showSetupBar()))
            solo.measure(oldW, oldH);
        first = page() * per();
        if (mode == 2 && known != m.rows) {
            known = m.rows;
            ambiguous.clear();
            Map<String, String> platforms = new HashMap<>();
            for (Catalog.Group row : m.rows) {
                Game g = row.first();
                String title = compactName(displayTitle(g)).toLowerCase(Locale.ROOT);
                String system = platforms.put(title, g.system);
                if (system != null && !system.equals(g.system))
                    ambiguous.add(title);
            }
        }
        buttons();
        selection(false);
    }
    void status() {
        invalidate();
    }
    /** Whether the line with news on this shelf can show a message to the end. */
    boolean meldingPast(String s) {
        return mode != 0 || (solo.scroll ? solo.meldRuimte() >= 92 && Plank.past(s, solo.meldRuimte(), 32) : Plank.past(s, blad.b - 26, 19));
    }
    void selection(boolean scroll) {
        if (mode < 0)
            return;
        int nextFirst = page() * per();
        if (first != nextFirst) {
            int dir = nextFirst > first ? 1 : -1;
            first = nextFirst;
            if (!mobile() && !listScroll()) {
                startPageSlide(dir);
                buttons();
            }
        }
        if (mobile()) {
            if (solo.phone != null) {
                if (scroll)
                    solo.phone.reveal(m.index);
                solo.phone.redraw();
            }
            invalidate();
            return;
        }
        if (listScroll()) {
            Media.load(m, m.game());
            if (listShelf != null) {
                if (scroll)
                    listShelf.reveal(m.index);
                listShelf.redraw();
            }
            invalidate();
            return;
        }
        // the last one asked for comes first: the chosen game, and after it the shelf from the top
        if (grid())
            for (int i = Math.min(first + per(), m.rows.size()) - 1; i >= first; i--)
                Media.load(m, m.rows.get(i).first());
        Media.load(m, m.game());
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getTag() instanceof Integer)
                v.setSelected((int) v.getTag() == m.index && m.focus < 0);
        }
        invalidate();
    }
    View hit(float x, float y, float w, float h, String label, Runnable action) {
        View v = new View(getContext()) {
            @Override
            public void setPressed(boolean aan) {
                if (aan != isPressed()) {
                    druk = aan ? label : null;
                    drukTegel = aan && getTag() instanceof Integer ? (int) getTag() : -1;
                    DeckView.this.invalidate();
                }
                super.setPressed(aan);
            }
        };
        v.setContentDescription(label.startsWith("Zoeken · ")
                ? T.ui("Zoeken") + label.substring("Zoeken".length()) : T.ui(label));
        v.setFocusable(false);
        v.setSoundEffectsEnabled(false);
        v.setDefaultFocusHighlightEnabled(false);
        v.setOnClickListener(t -> {
            if ((m.current == null || !m.current.isShowing())
                    && (m.busyDialog == null || !m.busyDialog.isShowing())
                    && MediaLightbox.active == null)
                action.run();
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(w), Math.round(h));
        lp.leftMargin = Math.round(x);
        lp.topMargin = Math.round(y);
        addView(v, lp);
        return v;
    }
    View gridHit(float x, float y, float w, float h, String label, Runnable r) {
        return hit(x * scale, y * scale, w * scale, h * scale, label, r);
    }
    void buttons() {
        if (isInLayout()) {
            if (!pendingRefresh) {
                pendingRefresh = true;
                post(() -> {
                    pendingRefresh = false;
                    refresh();
                });
            }
            return;
        }
        View busy = findViewWithTag("busyOverlay");
        if (busy != null && (m.busyDialog == null || !m.busyDialog.isShowing()))
            busy = null;
        boolean opened = m.current != null && m.current.isShowing();
        boolean split = m.dual() && opened;
        boolean companion = split && secondary && mode == 2;
        if (!secondary && opened)
            Remote.sync(m, split && mode == 1);
        boolean richDuo = m.gameInfoMgr != null && m.gameInfoMgr.visible();
        if (split && mode == 1 && (m.current.getListView() != null || secondary || richDuo)) {
            if (!(getChildAt(0) instanceof ContextCard) || ((ContextCard) getChildAt(0)).d != m.current) {
                removeAllViews();
                ContextCard card = new ContextCard(getContext(), m);
                addView(card, -1, -1);
                if (busy != null) {
                    addView(busy, -1, -1);
                    busy.invalidate();
                }
            } else if (busy != null) {
                busy.bringToFront();
            }
            return;
        }
        if (companion && getChildAt(0) instanceof Remote && ((Remote) getChildAt(0)).dialog == m.current
                && ((Remote) getChildAt(0)).nightTheme == night) {
            if (busy != null)
                busy.bringToFront();
            return;
        }
        if (solo.phone != null && solo.phone.getParent() == this)
            solo.phone.snapshot();
        if (listShelf != null && listShelf.getParent() == this)
            listShelf.snapshot();
        boolean keepList = !split && grid() && listScroll() && !m.rows.isEmpty()
                && listShelf != null && listShelf.getParent() == this;
        boolean keepPhone = !split && mode == 0 && solo.scroll && !m.rows.isEmpty()
                && solo.phone != null && solo.phone.getParent() == this
                && (solo.phone.columns <= 0 || solo.phone.columns == cols);
        boolean keepChips = !split && mode == 0 && solo.scroll
                && solo.chipBar != null && solo.chipBar.getParent() == this;
        boolean keepPodium = !split && podium != null && podium.getParent() == this && mode == 0 && solo.podium();
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View ch = getChildAt(i);
            if (keepPodium && ch == podium || (keepList && ch == listShelf) || (keepPhone && ch == solo.phone)
                    || (keepChips && ch == solo.chipBar))
                continue;
            removeViewAt(i);
        }
        if (companion) {
            Remote rem = new Remote(getContext(), m.current);
            addView(rem, -1, -1);
            // a switch on the same page only changes what it says; the paper itself never moves
            if (!m.currentTitle.equals(vorigBlad) && m.currentGame == null)
                Motion.enterSubtle(rem.getChildAt(0), 8f);
            vorigBlad = m.currentTitle;
            if (busy != null) {
                addView(busy, -1, -1);
                busy.invalidate();
            }
            return;
        }
        // In Swapped Duo when a modal dialog is open on the primary display, onDraw paints only the
        // modal backdrop; never re-attach interactive shelf/grid children underneath the dialog.
        if (split && mode == 2) {
            if (busy != null) {
                addView(busy, -1, -1);
                busy.invalidate();
            }
            return;
        }
        if (mode == 0) {
            solo.buttons();
            if (busy != null) {
                addView(busy, -1, -1);
                busy.invalidate();
            }
            return;
        }
        if (!grid()) {
            if (busy != null) {
                addView(busy, -1, -1);
                busy.invalidate();
            }
            return;
        }
        blad.raakvlakken();
        if (busy != null) {
            addView(busy, -1, -1);
            busy.invalidate();
        }
    }
    String label(Game g) {
        return g.title + " · " + g.system + (m.stars.contains(g.key()) ? " · " + T.ui("Favoriet") : "")
                + (m.isOwned(g) ? " · " + T.ui("Opgeslagen") : "");
    }
    void choose(int item) {
        m.focus = -1;
        m.topFocus = -1;
        m.playSfx(SoundEngine.SELECT);
        m.pick(item, false);
        m.open();
    }
    void hold(int item) {
        m.focus = -1;
        m.pick(item, false);
        if (mode == 0 && !m.controls.pad) {
            Game game = m.game();
            if (game != null) {
                m.favorite(game);
                m.toast(m.stars.contains(game.key()) ? "Bewaard als favoriet" : "Uit favorieten gehaald");
            }
        }
    }
    void tile(int item, float x, float y, float w, float h) {
        Game g = m.rows.get(item).first();
        View slot = gridHit(x, y, w, h, label(g), () -> choose(item));
        // A game title can itself be a valid interface word, such as "Start".
        slot.setContentDescription(label(g));
        slot.setTag(item);
        slot.setOnLongClickListener(v -> {
            hold(item);
            return true;
        });
    }
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        m.invoer();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
            m.controls.touch();
        return super.dispatchTouchEvent(event);
    }
    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        m.invoer();
        return super.dispatchGenericMotionEvent(event);
    }
    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!grid() || mobile() || listScroll() || m.current != null
                || MediaLightbox.active != null
                || (m.busyDialog != null && m.busyDialog.isShowing()))
            return false;
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            swiping = false;
        } else if (a == MotionEvent.ACTION_MOVE) {
            float localDownY = downY - getPaddingTop();
            if (localDownY < blad.top * scale || localDownY > blad.onder * scale
                    || downX - getPaddingLeft() < blad.ox * scale)
                return false;
            float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
            if ((mode != 0 || dx > dy) && Math.max(dx, dy) > 9 * scale) {
                swiping = true;
                return true;
            }
        }
        return super.onInterceptTouchEvent(e);
    }
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (m.busyDialog != null && m.busyDialog.isShowing())
            return true;
        if (mode == 1 && (m.current == null || !m.current.isShowing())) {
            int a = e.getActionMasked();
            if (topScale > 0f && veeg.volg(e, (e.getX() - getPaddingLeft()) / topScale, (e.getY() - getPaddingTop()) / topScale,
                        ViewConfiguration.get(getContext()).getScaledTouchSlop() / topScale, m.toneelNu(), this))
                return true;
            if (a == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                return true;
            }
            if (a == MotionEvent.ACTION_UP) {
                float slop = 18f * getResources().getDisplayMetrics().density;
                if (Math.hypot(e.getX() - downX, e.getY() - downY) <= slop && topScale > 0f) {
                    float ax = (e.getX() - getPaddingLeft()) / topScale;
                    float ay = (e.getY() - getPaddingTop()) / topScale;
                    Showcase.handleTap(m, topHits, m.game(), ax, ay);
                }
            }
            return true;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_UP && swiping) {
            swiping = false;
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if ((mode != 0 || Math.abs(dx) > Math.abs(dy))
                    && Math.max(Math.abs(dx), Math.abs(dy)) > 24 * scale)
                m.pageBy((Math.abs(dx) > Math.abs(dy) ? dx : dy) < 0 ? 1 : -1);
        }
        return true;
    }
    int[] topFocusOrder() {
        if (mobile())
            return new int[] {0};
        int baseLen = m.query.isEmpty() ? 4 : 5;
        boolean st = m.dualTopHasStatus();
        boolean mp = m.dualTopHasMapOrCloud();
        int[] out = new int[baseLen + (st ? 1 : 0) + (mp ? 1 : 0)];
        for (int i = 0; i < baseLen; i++)
            out[i] = i;
        int idx = baseLen;
        if (st)
            out[idx++] = Main.TOP_STATUS;
        if (mp)
            out[idx] = Main.TOP_MAP;
        return out;
    }
    String filterName() {
        if (m.filter.equals("Alles"))
            return "Alle spellen";
        if (Systems.entries.containsKey(m.filter)) {
            String full = Systems.label(m.filter);
            return full.length() <= 14 ? full : m.filter;
        }
        return m.nav.crumb();
    }
    @Override
    protected void onDraw(Canvas c) {
        if (mode < 0)
            return;
        needsFrame = false;
        // Full-bleed edge-to-edge background covering cutout and gesture areas with zero letterbox bars.
        int fullW = getWidth(), fullH = getHeight();
        boolean rand = getPaddingLeft() + getPaddingTop() + getPaddingRight() + getPaddingBottom() > 0;
        if (m.dual() && m.current != null && m.current.isShowing()) {
            // a page of its own lies over this paper
            Papier.vel(c, 0, 0, fullW, fullH);
            return;
        }
        if (mode == 1) {
            // the page fills the screen by itself, up to the camera
            if (rand)
                papier(c);
            delen.begin(c);
            try {
                c.save();
                c.translate(getPaddingLeft(), getPaddingTop());
                boolean slim = oldW < oldH * 1.28f;
                float s = Math.min(oldW / (slim ? 485f : 630f), oldH / 355f);
                topScale = s;
                c.scale(s, s);
                Showcase.draw(c, m, m.game(), oldW / s, oldH / s, 1, slim, topHits);
                c.restore();
            } finally {
                delen.eind();
            }
        } else if (mode == 0 && solo.scroll) {
            papier(c);
            c.save();
            zet(c);
            solo.draw(c);
            c.restore();
        } else
            blad.beeld(c, fullW, fullH);
        if (needsFrame && Motion.enabled() && !m.bedekt()) {
            removeCallbacks(beeld);
            postOnAnimation(beeld);
        }
    }
    /** From screen pixels to the units of this page. */
    void zet(Canvas c) {
        c.translate(getPaddingLeft(), getPaddingTop());
        c.scale(scale, scale);
        c.clipRect(0, 0, width, height);
    }
    /** The bare paper up to the very edges. */
    void papier(Canvas c) {
        int fullW = getWidth(), fullH = getHeight();
        if (mode == 1)
            Showcase.backdrop(c, fullW, fullH);
        else {
            Papier.vel(c, 0, 0, fullW, fullH);
            // the coloured edge of the folder runs on under a camera or a rounded corner
            boolean tel = mode == 0 && solo.scroll;
            float l = tel ? 0 : getPaddingLeft() + blad.ox * scale, t = getPaddingTop();
            if (tel || blad.oy == 0)
{
                float kop = t + (tel ? solo.target : blad.kop) * scale;
                c.drawRect(l, 0, fullW, kop, fill(Papier.map));
                // and so does the ink line under the tabs
                c.drawRect(l, kop - Papier.korrel, fullW, kop, fill(Papier.rand));
            }
            float dock = fullH - getPaddingBottom() - (tel ? SoloGrid.DOCK : height - blad.dockT + 4) * scale;
            c.drawRect(l, dock, fullW, fullH, fill(Papier.map));
            c.drawRect(l, dock, fullW, dock + Papier.korrel, fill(Papier.rand));
        }
    }
    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        // The page slides under the edge of the head and of the dock: a hard line, only when there is more.
        View lijst = listScroll() ? listShelf : mode == 0 && solo.scroll ? solo.phone : null;
        if (lijst == null || lijst.getParent() != this || m.rows.isEmpty())
            return;
        boolean boven = lijst == listShelf ? listShelf.scrollOffsetPx() > 0 : solo.phone.scrollOffsetPx() > 0;
        boolean onder = lijst == listShelf ? listShelf.canScrollDown() : solo.phone.canScrollDown();
        float px = Papier.korrel, l = lijst == listShelf ? getPaddingLeft() + blad.ox * scale : 0, r = getWidth();
        if (boven && (lijst != listShelf || blad.kop <= 0)) {
            c.drawRect(l, lijst.getTop(), r, lijst.getTop() + px, fill(Papier.rand));
            c.drawRect(l, lijst.getTop() + px, r, lijst.getTop() + px * 2, fill(Papier.schaduw));
        } else if (boven)
            c.drawRect(l, lijst.getTop(), r, lijst.getTop() + px, fill(Papier.schaduw));
        if (onder && lijst == listShelf)
            c.drawRect(l, lijst.getBottom() - px, r, lijst.getBottom(), fill(Papier.zacht));
    }
}
