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
final class DeckView extends FrameLayout {
    final Main m;
    final boolean secondary;
    int mode = -1, oldW, oldH;
    boolean padProfile, listProfile;
    int cols = 3, lines = 2, first;
    float scale, width, height;
    final SoloGrid solo = new SoloGrid(this);
    ListShelf listShelf;
    final Showcase.HitMap topHits = new Showcase.HitMap();
    float topScale = 1f;
    float colStep, rowStep, cardW, cardH, top, left, dockY, dockStep, dockLeft;
    float dockBoxLeft, dockBoxRight, dockR3Left, dockR3W;
    List<Catalog.Group> known;
    final Set<String> ambiguous = new HashSet<>();
    final String[] tools = {"home", "pad", "library", "liked", "download", "menu"};
    final String[] names = {"Home", "Systemen", "Bibliotheek", "Favorieten", "Downloads", "Instellingen"};
    final int[] colors = {0xffd91e2a, 0xff0f9d6e, 0xff2563eb, 0xffe11d48, 0xff6d5bd0, 0xff3b4a66};
    float downX, downY;
    boolean swiping, hasBanner, needsFrame;
    // Fluid M3 animations: page slide, view-toggle pill glide, and critically-damped luminous select frame
    static final float CARD_LIFT = 1.018f;
    float pageSlideFrom, toggleFrom, toggleTo;
    long pageSlideAt, toggleAt, focusFrameMs, liftFrameMs, focusGlideAt;
    float focusX, focusY, focusW, focusH;
    float focusVx, focusVy, focusVw, focusVh;
    int activeHotIdx = -1, prevHotIdx = -1;
    float activeLift, prevLift;
    final float[] springTmp = new float[2];
    boolean focusReady, pendingRefresh;
    static final int PAGE_SLIDE_MS = 230, TOGGLE_MS = 200, FOCUS_GLEAM_MS = 950;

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
        if (!Motion.enabled() || dir == 0)
            return;
        pageSlideFrom = dir > 0 ? 44f : -44f;
        pageSlideAt = SystemClock.uptimeMillis();
        resetFocusRing();
    }
    float pageSlideX() {
        if (!Motion.enabled() || pageSlideAt == 0)
            return 0f;
        long dt = SystemClock.uptimeMillis() - pageSlideAt;
        if (dt >= PAGE_SLIDE_MS) {
            pageSlideAt = 0;
            return 0f;
        }
        needsFrame = true;
        return pageSlideFrom * (1f - Motion.emphasized(dt / (float) PAGE_SLIDE_MS));
    }
    int pageSlideAlpha() {
        if (!Motion.enabled() || pageSlideAt == 0)
            return 255;
        long dt = SystemClock.uptimeMillis() - pageSlideAt;
        if (dt >= PAGE_SLIDE_MS)
            return 255;
        return Math.round(255f * (0.58f + 0.42f * Motion.easeOutCubic(dt / (float) PAGE_SLIDE_MS)));
    }
    void resetFocusRing() {
        focusReady = false;
        focusVx = focusVy = focusVw = focusVh = 0f;
        activeHotIdx = prevHotIdx = -1;
        activeLift = prevLift = 0f;
        focusGlideAt = 0L;
    }
    private static void stepSpring(float cur, float vel, float target, float dt, float omega, float[] out) {
        float d = cur - target;
        float e = (float) Math.exp(-omega * dt);
        float c2 = vel + omega * d;
        float nx = target + (d + c2 * dt) * e;
        float nv = (vel - omega * c2 * dt) * e;
        if (Math.abs(nx - target) < 0.08f && Math.abs(nv) < 0.6f) {
            out[0] = target;
            out[1] = 0f;
        } else {
            out[0] = nx;
            out[1] = nv;
        }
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
            focusGlideAt = now;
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
    void drawAnimatedFocus(Canvas c, float tx, float ty, float tw, float th, float r) {
        long now = SystemClock.uptimeMillis();
        if (!Motion.enabled() || !focusReady) {
            focusX = tx;
            focusY = ty;
            focusW = tw;
            focusH = th;
            focusVx = focusVy = focusVw = focusVh = 0f;
            focusReady = true;
            focusFrameMs = now;
            if (Motion.enabled() && focusGlideAt == 0L)
                focusGlideAt = now;
        } else {
            float dt = Math.max(0.001f, Math.min(0.050f, (now - focusFrameMs) / 1000f));
            focusFrameMs = now;
            float omega = 28f;
            stepSpring(focusX, focusVx, tx, dt, omega, springTmp);
            focusX = springTmp[0];
            focusVx = springTmp[1];
            stepSpring(focusY, focusVy, ty, dt, omega, springTmp);
            focusY = springTmp[0];
            focusVy = springTmp[1];
            stepSpring(focusW, focusVw, tw, dt, omega, springTmp);
            focusW = springTmp[0];
            focusVw = springTmp[1];
            stepSpring(focusH, focusVh, th, dt, omega, springTmp);
            focusH = springTmp[0];
            focusVh = springTmp[1];
            if (focusX != tx || focusY != ty || focusW != tw || focusH != th
                    || focusVx != 0f || focusVy != 0f || focusVw != 0f || focusVh != 0f)
                needsFrame = true;
        }
        float sweepDeg = -36f;
        float glowBoost = 1f;
        if (Motion.enabled() && focusGlideAt > 0L) {
            long elapsed = now - focusGlideAt;
            if (elapsed < FOCUS_GLEAM_MS) {
                float t = elapsed / (float) FOCUS_GLEAM_MS;
                sweepDeg = -36f + 180f * (1f - Motion.easeOutCubic(t));
                glowBoost = 1f + 0.26f * (float) Math.sin(t * Math.PI);
                needsFrame = true;
            }
        }
        RectF dst = new RectF(focusX - focusW / 2, focusY - focusH / 2,
                focusX + focusW / 2, focusY + focusH / 2);
        ring(c, dst, r, sweepDeg, glowBoost);
    }
    DeckView(Context c, Main m, boolean secondary) {
        super(c);
        this.m = m;
        this.secondary = secondary;
        setWillNotDraw(false);
        setFocusable(false);
        setDefaultFocusHighlightEnabled(false);
        setBackgroundColor(panel);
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
        float fieldW = listProfile ? width - 24f : width - 64f;
        float fieldH = listProfile ? height - 114f : height - 134f;
        if (listProfile) {
            cols = 1;
            lines = Math.max(3, Math.min(7, Math.round(fieldH / 58f)));
            colStep = fieldW;
            rowStep = fieldH / lines;
            cardW = fieldW;
            cardH = rowStep - 6f;
        } else {
            cols = Math.max(2, Math.min(5, (int) (fieldW / 128f)));
            lines = Math.max(2, Math.min(4, (int) (fieldH / 104f)));
            colStep = fieldW / cols;
            rowStep = fieldH / lines;
            cardW = colStep - 10f;
            cardH = Math.min(rowStep - 11f, cardW * .94f);
        }
        top = (listProfile ? 51f : 56f) + (fieldH - rowStep * lines) * .5f;
        left = (width - colStep * cols) * .5f;
        dockY = height - 30f;
        boolean dockHasR3 = m.controls.pad || m.dual();
        dockR3W = dockHasR3 ? 58f : 0f;
        float dockPad = Math.min(12f, width * .025f);
        dockStep = Math.min(68f, (width - dockPad * 2f - dockR3W) / tools.length);
        float dockTotalW = dockStep * tools.length + dockR3W;
        dockBoxLeft = (width - dockTotalW) * .5f;
        dockLeft = dockBoxLeft + dockStep * .5f;
        dockR3Left = dockBoxLeft + dockStep * tools.length;
        dockBoxRight = dockR3Left + dockR3W;
        first = page() * per();
        refresh();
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
        setBackgroundColor(panel);
        if (mode == 0 && (solo.list != m.listView() || solo.narrow && solo.spacious != solo.shortShelf(oldW, oldH)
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
        Media.load(m, m.game());
        if (grid())
            for (int i = first; i < Math.min(first + per(), m.rows.size()); i++)
                Media.load(m, m.rows.get(i).first());
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getTag() instanceof Integer)
                v.setSelected((int) v.getTag() == m.index && m.focus < 0);
        }
        invalidate();
    }
    View hit(float x, float y, float w, float h, String label, Runnable action) {
        View v = new View(getContext());
        v.setContentDescription(label);
        v.setFocusable(false);
        v.setSoundEffectsEnabled(false);
        v.setDefaultFocusHighlightEnabled(false);
        v.setOnClickListener(t -> {
            if ((m.current == null || !m.current.isShowing())
                    && (m.busyDialog == null || !m.busyDialog.isShowing()))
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
    float startX() {
        return left + Math.max(0, cols - (m.rows.size() - first)) * colStep * .5f;
    }
    float startY() {
        int occupied = Math.min(lines, (m.rows.size() - first + cols - 1) / cols);
        return listProfile ? top : top + (lines - occupied) * rowStep * .5f;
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
                boolean sameGameShowcase = m.currentGame != null && m.store != null
                        && !"Kies bestand".equals(m.currentTitle) && !"Kies bron".equals(m.currentTitle);
                if (!sameGameShowcase)
                    Motion.enterSubtle(card, 10f);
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
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View ch = getChildAt(i);
            if ((keepList && ch == listShelf) || (keepPhone && ch == solo.phone)
                    || (keepChips && ch == solo.chipBar))
                continue;
            removeViewAt(i);
        }
        if (companion) {
            Remote rem = new Remote(getContext(), m.current);
            addView(rem, -1, -1);
            Motion.enterSubtle(rem, 12f);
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
        gridHit(5, 2, 42, 45, "Vorig systeem", () -> m.shift(-1));
        gridHit(47, 2, 95, 45, filterName(), m::filterMenu);
        gridHit(142, 2, 42, 45, "Volgend systeem", () -> m.shift(1));
        // Header controls (Search, Raster/Rij, Filter) stay 100% visible & clickable at ALL times —
        // downloads, catalog loading, errors & notices show compactly in Top Screen & middle status slot!
        hasBanner = false;
        boolean padHint = m.controls.pad || m.dual();
        if (m.query.isEmpty()) {
            float searchW = padHint ? 54f : 38f;
            float togLeft = 186f + searchW + 4f;
            float midLeft = togLeft + 60f;
            gridHit(186, 2, searchW, 45, "Zoeken", m::search);
            gridHit(togLeft, 2, 29, 45, "Weergave: Raster", () -> m.setListView(false));
            gridHit(togLeft + 29, 2, 29, 45, "Weergave: Rij", () -> m.setListView(true));
            gridHit(midLeft, 2, Math.max(16, width - 96 - midLeft), 45, "Status", () -> {
                if (!m.banner().isEmpty())
                    m.statusMenu();
                else
                    m.filterMenu();
            });
            gridHit(width - 96, 2, 96, 45, "Sorteren & filteren", m::sortFilterMenu);
        } else {
            float togLeft = width - 160f;
            float clearLeft = togLeft - 32f;
            gridHit(186, 2, Math.max(36, clearLeft - 186), 45, "Zoekopdracht wijzigen", m::search);
            gridHit(clearLeft, 2, 32, 45, "Zoekopdracht wissen", () -> {
                m.focus = -1;
                m.topFocus = -1;
                m.query = "";
                m.playSfx(SoundEngine.BACK);
                m.renderScope();
            });
            gridHit(togLeft, 2, 29, 45, "Weergave: Raster", () -> m.setListView(false));
            gridHit(togLeft + 29, 2, 29, 45, "Weergave: Rij", () -> m.setListView(true));
            gridHit(width - 96, 2, 96, 45, "Sorteren & filteren", m::sortFilterMenu);
        }
        if (m.rows.isEmpty()) {
            gridHit(0, top, width, height - 119, "BlueRoms of zoeken", m::emptyAction);
        } else if (listScroll()) {
            if (listShelf == null)
                listShelf = new ListShelf(this);
            int lx = Math.round(7f * scale);
            int ty = Math.round(50f * scale);
            int lw = Math.max(10, oldW - lx * 2);
            int lh = Math.max(40, Math.round((dockY - 32f - 50f) * scale));
            int rowPx = Math.max(48, Math.round(62f * scale));
            listShelf.attach(lx, ty, lw, lh, rowPx);
        } else {
            for (int i = first; i < Math.min(first + per(), m.rows.size()); i++) {
                tile(i, startX() + (i - first) % cols * colStep, startY() + (i - first) / cols * rowStep,
                        colStep, rowStep);
            }
        }
        for (int i = 0; i < tools.length; i++) {
            int action = i;
            gridHit(dockLeft + (i - .5f) * dockStep, dockY - 29, dockStep, 58, names[i], () -> {
                m.focus = -1;
                m.topFocus = -1;
                m.tool(action);
            });
        }
        if (padHint && dockR3W > 0f)
            gridHit(dockR3Left, dockY - 28f, dockR3W, 56f, "R3 Menu", m::toggleDockFocus);
        if (!listScroll() && !m.rows.isEmpty()) {
            int pages = Math.max(1, (m.rows.size() + per() - 1) / per());
            if (pages > 1 || m.canLoadMoreBlue()) {
                float railW = Math.max(26f, left);
                if (page() > 0)
                    gridHit(0, top, railW, lines * rowStep, "Vorige pagina", () -> m.pageBy(-1));
                if (page() + 1 < pages || m.canLoadMoreBlue())
                    gridHit(width - railW, top, railW, lines * rowStep, "Volgende pagina", () -> m.pageBy(1));
            }
        }
        if (busy != null) {
            addView(busy, -1, -1);
            busy.invalidate();
        }
    }
    String label(Game g) {
        return g.title + " · " + g.system + (m.stars.contains(g.key()) ? " · Favoriet" : "")
                + (m.isOwned(g) ? " · Opgeslagen" : "");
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
        slot.setTag(item);
        slot.setOnLongClickListener(v -> {
            hold(item);
            return true;
        });
        if (mode == 0 && !m.controls.pad) {
            android.graphics.drawable.GradientDrawable mask = m.sheets.shape(WHITE, 14, 0);
            slot.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x36e60012), null, mask));
        }
    }
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
            m.controls.touch();
        return super.dispatchTouchEvent(event);
    }
    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!grid() || mobile() || listScroll() || m.current != null
                || (m.busyDialog != null && m.busyDialog.isShowing()))
            return false;
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            swiping = false;
        } else if (a == MotionEvent.ACTION_MOVE) {
            float localDownY = downY - getPaddingTop();
            if (mode == 0 && (localDownY < solo.top * scale || localDownY > solo.bottom * scale))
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
        boolean queryOn = !m.query.isEmpty();
        if (mode == 2) {
            if (queryOn)
                return new int[] {0, 1, 2, 3, 4};
            return new int[] {0, 1, 2, 3};
        }
        if (mode == 0 && !solo.scroll) {
            List<Integer> slots = new ArrayList<>(5);
            if (queryOn) {
                if (solo.narrow) {
                    slots.add(0);
                    slots.add(1);
                    slots.add(2);
                } else {
                    slots.add(1);
                    slots.add(2);
                    slots.add(0);
                }
                float togRight = solo.w - solo.edge - solo.sourceWidth() - 6;
                if (togRight - 56 >= solo.infoX)
                    slots.add(3);
                slots.add(4);
            } else {
                slots.add(0);
                float togRight = solo.w - solo.edge - solo.sourceWidth() - 6;
                float searchW = solo.gamepad ? 52f : 38f;
                boolean showSearch = !solo.narrow && solo.infoX + searchW <= togRight - 60;
                if (showSearch)
                    slots.add(1);
                float countLeft = showSearch ? solo.infoX + searchW + 6 : solo.infoX;
                if (togRight - 56 >= countLeft)
                    slots.add(2);
                slots.add(3);
            }
            int[] out = new int[slots.size()];
            for (int i = 0; i < slots.size(); i++)
                out[i] = slots.get(i);
            return out;
        }
        return new int[] {0};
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
        if (mode == 0) {
            c.drawRect(0, 0, fullW, fullH, gradient(0, 0, fullW * .35f, fullH,
                    night ? 0xff090c14 : 0xfff3f0e8,
                    night ? 0xff0f1524 : 0xffe9e4d9));
            float bandH = getPaddingTop() + solo.target * scale;
            c.drawRect(0, 0, fullW, bandH, gradient(0, 0, fullW, bandH,
                    night ? 0xff121828 : 0xffe60012,
                    night ? 0xff0d1220 : 0xffc8001d));
            scanlines(c, 0, 0, fullW, bandH, Math.max(3f, 2.5f * scale), 0x16000000);
            float sh = Math.max(3f, 2.4f * scale);
            famicomStripe(c, 0, bandH - sh, fullW, sh);
            if (solo.scroll) {
                float dockTop = fullH - getPaddingBottom() - 82f * scale;
                c.drawRect(0, dockTop, fullW, fullH, fill(surface));
                c.drawRect(0, dockTop, fullW, dockTop + Math.max(1f, scale), fill(border));
            }
        } else if (mode == 1)
            Showcase.backdrop(c, m.game(), fullW, fullH, fullW < fullH * 1.28f);
        else
            c.drawColor(night ? 0xff090c14 : 0xfff3f0e8);
        c.save();
        c.translate(getPaddingLeft(), getPaddingTop());
        if (m.dual() && m.current != null && m.current.isShowing()) {
            c.drawRect(0, 0, oldW, oldH,
                    gradient(0, 0, oldW, oldH, panel, mix(surface, 0xff13b7a3, night ? .14f : .24f)));
            c.restore();
            return;
        }
        if (mode == 1) {
            boolean slim = oldW < oldH * 1.28f;
            float s = Math.min(oldW / (slim ? 485f : 630f), oldH / 355f);
            topScale = s;
            c.scale(s, s);
            float w = oldW / s, h = oldH / s;
            Showcase.backdrop(c, m.game(), w, h, slim);
            Showcase.draw(c, m, m.game(), w, h, 1, slim, topHits);
            if (m.game() != null && (Media.alpha(m.game()) < 255 || Media.loading(m.game())))
                needsFrame = true;
        } else {
            c.scale(scale, scale);
            c.clipRect(0, 0, width, height);
            if (mode == 0)
                solo.draw(c);
            else
                paintGrid(c);
        }
        c.restore();
        if (needsFrame && Motion.enabled())
            postInvalidateOnAnimation();
    }
    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        // Silky dynamic top & bottom edge fades over scrolling TouchShelf & infinite ListShelf — zero hard cut-offs!
        if (listScroll() && listShelf != null && listShelf.getParent() == this && !m.rows.isEmpty()) {
            float density = getResources().getDisplayMetrics().density;
            int fullW = getWidth();
            float shelfTop = listShelf.getTop();
            float shelfBottom = listShelf.getBottom();
            int scrollPx = listShelf.scrollOffsetPx();
            float topStrength = Math.min(1f, scrollPx / (22f * density));
            if (topStrength > 0.01f) {
                int topCol = night ? 0xff090c14 : 0xfff3f0e8;
                Motion.drawEdgeFade(c, 0, shelfTop - 1f, fullW, 28f * density, topCol, true, topStrength);
            }
            if (listShelf.canScrollDown()) {
                int botCol = mode == 2 ? (night ? 0xff090c14 : 0xfff3f0e8)
                        : (night ? 0xff0e1422 : 0xffebe6dc);
                float fadeH = 34f * density;
                Motion.drawEdgeFade(c, 0, shelfBottom - fadeH, fullW, fadeH, botCol, false, .98f);
            }
        } else if (mode == 0 && solo.scroll && solo.phone != null && solo.phone.getParent() == this
                && !m.rows.isEmpty()) {
            float density = getResources().getDisplayMetrics().density;
            int fullW = getWidth(), fullH = getHeight();
            float shelfTop = getPaddingTop() + solo.top * scale;
            float dockTop = fullH - getPaddingBottom() - 82f * scale;
            int scrollPx = solo.phone.scrollOffsetPx();
            float topStrength = Math.min(1f, scrollPx / (26f * density));
            if (topStrength > 0.01f) {
                int topCol = night ? 0xff0a0e18 : 0xfff1ede4;
                Motion.drawEdgeFade(c, 0, shelfTop - 1f, fullW, 22f * density, topCol, true, topStrength);
                Motion.drawEdgeShadow(c, 0, shelfTop, fullW, 6f * density, true, topStrength * .65f, night);
            }
            if (solo.phone.canScrollDown()) {
                int botCol = night ? 0xff0d1220 : 0xffebe6dc;
                float fadeH = 26f * density;
                Motion.drawEdgeFade(c, 0, dockTop - fadeH, fullW, fadeH, botCol, false, .94f);
                Motion.drawEdgeShadow(c, 0, dockTop - 8f * density, fullW, 8f * density, false, .85f, night);
            }
        }
    }
    void headerFocusRing(Canvas c, RectF r, float radius) {
        headerFocusRing(c, r, radius, false);
    }
    void headerFocusRing(Canvas c, RectF r, float radius, boolean onLight) {
        RectF rim = new RectF(r);
        rim.inset(-2.2f, -2.2f);
        float rr = radius + 2.2f;
        Paint aura = new Paint(Paint.ANTI_ALIAS_FLAG);
        aura.setStyle(Paint.Style.STROKE);
        aura.setStrokeJoin(Paint.Join.ROUND);
        aura.setStrokeWidth(4.8f);
        aura.setColor(onLight ? 0x2ee60012 : (night ? 0x36ff4763 : 0x42ffffff));
        c.drawRoundRect(rim, rr, rr, aura);
        stroke(c, rim, rr, 2.1f, onLight ? SEA : WHITE);
    }
    void paintGrid(Canvas c) {
        int a = accent(m.game());
        c.drawRect(0, 0, width, height,
                gradient(0, 0, width * .5f, height,
                        night ? mix(0xff090c14, a, .10f) : 0xfff3f0e8,
                        night ? 0xff0f1524 : 0xffe9e4d9));
        // Clean crimson / obsidian top strip with CRT scanlines & Super Famicom 4-color stripe
        c.drawRect(0, 0, width, 49, gradient(0, 0, width, 49,
                night ? 0xff121828 : 0xffe60012,
                night ? 0xff0d1220 : 0xffc8001d));
        scanlines(c, 0, 0, width, 49, 3f, 0x16000000);
        famicomStripe(c, 0, 46.5f, width, 2.5f);
        RectF filterBox = new RectF(12, 9, 182, 40);
        c.drawRoundRect(filterBox, 12, 12, fill(night ? 0xff1b2438 : WHITE));
        if (night)
            stroke(c, filterBox, 12, 1f, 0xff2b3854);
        if (m.controls.pad) {
            keycap(c, "L1", 28, 24.5f);
            keycap(c, "R1", 166, 24.5f);
        } else
            arrows(c, 28, 166, 24.5f, 15);
        text(c, filterName(), 97, 24.5f, 14f, 104, ink, black, true);
        if (m.topFocus == 0)
            headerFocusRing(c, filterBox, 12);
        boolean padHint = m.controls.pad || m.dual();
        float srcLeft = width - 96;
        if (!m.query.isEmpty()) {
            float togLeft = width - 160f;
            float qRight = togLeft - 6f;
            RectF qBox = new RectF(188, 9, qRight, 40);
            c.drawRoundRect(qBox, 12, 12, fill(night ? 0xff1b2438 : WHITE));
            if (night)
                stroke(c, qBox, 12, 1f, 0xff2b3854);
            icon(c, "search", 203, 24.5f, 14.5f, tint);
            float cx = qRight - 16f;
            text(c, m.query, 216, 24.5f, 12.8f, Math.max(24f, cx - 230f), ink, bold, false);
            c.drawCircle(cx, 24.5f, 9.8f, fill(button));
            c.save();
            c.rotate(45, cx, 24.5f);
            icon(c, "add", cx, 24.5f, 13.5f, ink);
            c.restore();
            if (m.topFocus == 1)
                headerFocusRing(c, new RectF(188, 9, cx - 14f, 40), 12);
            else if (m.topFocus == 2)
                headerFocusRing(c, new RectF(cx - 12, 12.5f, cx + 12, 36.5f), 12);
            RectF togBox = new RectF(togLeft, 9, togLeft + 58, 40);
            viewToggle(c, togBox, togglePos(), true);
            if (m.topFocus == 3)
                headerFocusRing(c, togBox, 11);
            RectF filterPill = new RectF(srcLeft, 9, width - 12, 40);
            boolean filtOn = m.hasActiveSortOrFilter();
            boolean pillLight = m.topFocus == 4 || (filtOn && !night);
            c.drawRoundRect(filterPill, 11, 11, fill(pillLight ? WHITE
                    : filtOn ? SEA : (night ? 0xff1b2438 : 0x26ffffff)));
            stroke(c, filterPill, 11, 1f, pillLight ? WHITE : filtOn ? SEA : (night ? 0xff2b3854 : 0x44ffffff));
            if (m.controls.pad)
                keycap(c, "L3", srcLeft + 16, 24.5f);
            else
                icon(c, "menu", srcLeft + 15, 24.5f, 14, pillLight ? SEA : WHITE);
            text(c, filtOn ? "Filter •" : "Filter", srcLeft + (m.controls.pad ? 54 : 51), 24.5f, 11.8f, 52,
                    pillLight ? SEA : WHITE, black, true);
            if (m.topFocus == 4)
                headerFocusRing(c, filterPill, 11);
        } else {
            // ALWAYS visible & navigable: [X] Search pill + [Raster|Rij] toggle + compact middle status/count + [L3] Filter!
            float searchW = padHint ? 52f : 34f;
            RectF searchBtn = new RectF(188, 9, 188 + searchW, 40);
            c.drawRoundRect(searchBtn, 11, 11, fill(m.topFocus == 1 ? WHITE : (night ? 0xff1b2438 : 0x26ffffff)));
            stroke(c, searchBtn, 11, 1f, night ? 0xff2b3854 : 0x44ffffff);
            if (padHint) {
                keycap(c, m.controls.mediaLabel(), 202.5f, 24.5f);
                icon(c, "search", 227f, 24.5f, 14.5f, m.topFocus == 1 ? SEA : (night ? tint : WHITE));
            } else {
                icon(c, "search", searchBtn.centerX(), 24.5f, 15, m.topFocus == 1 ? SEA : (night ? tint : WHITE));
            }
            if (m.topFocus == 1)
                headerFocusRing(c, searchBtn, 11);
            float togLeft = searchBtn.right + 6f;
            RectF togBox = new RectF(togLeft, 9, togLeft + 58, 40);
            viewToggle(c, togBox, togglePos(), true);
            if (m.topFocus == 2)
                headerFocusRing(c, togBox, 11);
            int total = m.rows.size();
            int pages = (total + per() - 1) / per();
            float midLeft = togBox.right + 4f;
            float countSpace = srcLeft - midLeft - 4f;
            if (countSpace >= 46f) {
                boolean isLoading = m.pending > 0 || m.blueLoadingMore || (m.browser.here() && m.browser.loading);
                boolean hasErr = !isLoading && !m.errors.isEmpty();
                if (isLoading) {
                    float pulse = Motion.enabled()
                            ? (0.45f + 0.55f * (float) Math.abs(Math.sin(SystemClock.uptimeMillis() / 360.0)))
                            : 1f;
                    int dotAlpha = Math.round(255 * pulse);
                    float cx = midLeft + countSpace * .5f;
                    c.drawCircle(cx - 23f, 24.5f, 3.2f, fill((dotAlpha << 24) | (night ? 0x38bdf8 : 0xffffff)));
                    text(c, "Laden…", cx + 4f, 24.5f, 11.2f, countSpace - 18f,
                            night ? soft : 0xf0ffffff, bold, true);
                    if (Motion.enabled())
                        needsFrame = true;
                } else if (hasErr) {
                    text(c, "! " + m.errors.size() + " offline", midLeft + countSpace / 2, 24.5f, 11.0f,
                            countSpace - 4f, night ? 0xfffcd34d : 0xfffff4d7, black, true);
                } else {
                    String note = listScroll()
                            ? String.format(java.util.Locale.forLanguageTag("nl-NL"), "%,d", total)
                                    + (total == 1 ? " spel" : " spellen")
                                    + (m.canLoadMoreBlue() ? " +" : "")
                            : pages > 1
                                    ? (page() + 1) + " / " + pages + (m.canLoadMoreBlue() ? " +" : "")
                                    : total + (total == 1 ? " spel" : " spellen");
                    if (!listScroll() && countSpace >= 125)
                        note = String.format(java.util.Locale.forLanguageTag("nl-NL"), "%,d", total)
                                + (total == 1 ? " spel" : " spellen")
                                + (pages > 1 ? "  ·  " + (page() + 1) + "/" + pages : "");
                    text(c, note, midLeft + countSpace / 2, 24.5f, 11.5f, countSpace - 4f,
                            night ? soft : 0xe6ffffff, bold, true);
                }
            }
            RectF filterPill = new RectF(srcLeft, 9, width - 12, 40);
            boolean filtOn = m.hasActiveSortOrFilter();
            boolean pillLight = m.topFocus == 3 || (filtOn && !night);
            c.drawRoundRect(filterPill, 11, 11, fill(pillLight ? WHITE
                    : filtOn ? SEA : (night ? 0xff1b2438 : 0x26ffffff)));
            stroke(c, filterPill, 11, 1f, pillLight ? WHITE : filtOn ? SEA : (night ? 0xff2b3854 : 0x44ffffff));
            if (m.controls.pad)
                keycap(c, "L3", srcLeft + 16, 24.5f);
            else
                icon(c, "menu", srcLeft + 15, 24.5f, 14, pillLight ? SEA : WHITE);
            text(c, filtOn ? "Filter •" : "Filter", srcLeft + (m.controls.pad ? 54 : 51), 24.5f, 11.8f, 52,
                    pillLight ? SEA : WHITE, black, true);
            if (m.topFocus == 3)
                headerFocusRing(c, filterPill, 11);
        }
        if (!listScroll()) {
            float slideX = pageSlideX();
            int slideAlpha = pageSlideAlpha();
            int layer = slideAlpha < 255
                    ? c.saveLayerAlpha(0, top - 12, width, dockY - 34, slideAlpha) : c.save();
            if (slideX != 0f)
                c.translate(slideX, 0);
            int hotIdx = -1;
            float hotX = 0, hotY = 0;
            int settleIdx = -1;
            float settleX = 0, settleY = 0;
            int pageEnd = Math.min(m.rows.size(), first + per());
            for (int i = first; i < pageEnd; i++) {
                if (m.focus < 0 && m.topFocus < 0 && m.index == i) {
                    hotIdx = i;
                    break;
                }
            }
            advanceCardLift(hotIdx);
            for (int i = first; i < pageEnd; i++) {
                int pos = i - first;
                float x = startX() + (pos % cols + .5f) * colStep;
                float y = startY() + (pos / cols + .5f) * rowStep;
                if (i == hotIdx) {
                    hotX = x;
                    hotY = y;
                    continue;
                }
                if (i == prevHotIdx && prevLift > 0.01f) {
                    settleIdx = i;
                    settleX = x;
                    settleY = y;
                    continue;
                }
                solo.card(c, m.rows.get(i).first(), x, y, false, m.rows.get(i).available(),
                        Main.hasDirectOffer(m.rows.get(i)), cardW, cardH);
            }
            if (settleIdx >= 0) {
                float sLift = 1f + (CARD_LIFT - 1f) * prevLift;
                c.save();
                c.scale(sLift, sLift, settleX, settleY);
                solo.card(c, m.rows.get(settleIdx).first(), settleX, settleY, false,
                        m.rows.get(settleIdx).available(), Main.hasDirectOffer(m.rows.get(settleIdx)), cardW, cardH);
                c.restore();
            }
            if (hotIdx >= 0) {
                Game hg = m.rows.get(hotIdx).first();
                float r = Math.min(12f, Math.min(cardW, cardH) * .12f);
                float lift = Motion.enabled() ? 1f + (CARD_LIFT - 1f) * activeLift : 1f;
                c.save();
                if (lift != 1f)
                    c.scale(lift, lift, hotX, hotY);
                solo.card(c, hg, hotX, hotY, true, m.rows.get(hotIdx).available(),
                        Main.hasDirectOffer(m.rows.get(hotIdx)), cardW, cardH);
                c.restore();
                float targetLift = Motion.enabled() ? CARD_LIFT : 1f;
                drawAnimatedFocus(c, hotX, hotY, cardW * targetLift, cardH * targetLift, r * targetLift);
            } else {
                resetFocusRing();
            }
            c.restoreToCount(layer);
            drawSidePageTriggers(c);
        }
        if (m.rows.isEmpty())
            empty(c);
        dock(c);
    }
    /** Compact L2 / R2 (or ‹ / ›) page-flip cues placed cleanly BESIDE the games, never beside the bottom menu! */
    void drawSidePageTriggers(Canvas c) {
        if (m.rows.isEmpty())
            return;
        int total = Math.max(1, (m.rows.size() + per() - 1) / per());
        if (total <= 1 && !m.canLoadMoreBlue())
            return;
        boolean canPrev = page() > 0;
        boolean canNext = page() + 1 < total || m.canLoadMoreBlue();
        float midY = top + lines * rowStep * .5f;
        float lx = Math.max(15f, left * .5f);
        float rx = width - lx;
        int dimCol = night ? 0xff495670 : 0xffb8b1a3;
        if (m.controls.pad) {
            // Left L2 mini trigger beside games
            int lLayer = !canPrev ? c.saveLayerAlpha(lx - 18, midY - 24, lx + 18, midY + 26, 110) : c.save();
            keycap(c, "L2", lx, midY - 4f);
            c.save();
            c.rotate(180, lx, midY + 14f);
            icon(c, "next", lx, midY + 14f, 11f, canPrev ? tint : dimCol);
            c.restore();
            c.restoreToCount(lLayer);

            // Right R2 mini trigger beside games
            int rLayer = !canNext ? c.saveLayerAlpha(rx - 18, midY - 24, rx + 18, midY + 26, 110) : c.save();
            keycap(c, "R2", rx, midY - 4f);
            icon(c, "next", rx, midY + 14f, 11f, canNext ? tint : dimCol);
            c.restoreToCount(rLayer);
        } else {
            // Touch mode compact side arrows beside games
            c.drawCircle(lx, midY, 13.5f, fill(surface));
            stroke(c, new RectF(lx - 13.5f, midY - 13.5f, lx + 13.5f, midY + 13.5f), 13.5f, 1f, border);
            c.save();
            c.rotate(180, lx, midY);
            icon(c, "next", lx, midY, 14f, canPrev ? tint : dimCol);
            c.restore();

            c.drawCircle(rx, midY, 13.5f, fill(surface));
            stroke(c, new RectF(rx - 13.5f, midY - 13.5f, rx + 13.5f, midY + 13.5f), 13.5f, 1f, border);
            icon(c, "next", rx, midY, 14f, canNext ? tint : dimCol);
        }
    }
    void empty(Canvas c) {
        float x = width / 2, y = height * .46f;
        boolean rootWait = Systems.follows(m.prefs) && (m.rootState == null || m.rootState.loading);
        boolean rootIssue = Systems.follows(m.prefs) && m.rootState != null && !m.rootState.loading
                && (!m.rootState.ready || m.visiblePlatforms().isEmpty());
        boolean noSource = m.activeRomSourceCount() == 0 && !m.libraryEnabled() && !m.browser.here(),
                star = m.filter.equals("★");
        boolean busy = rootWait || m.pending > 0 || m.shiftPending || m.browser.here() && m.browser.loading;
        if (busy) {
            LoadingOverlay.drawGameParade(c, x, y - 22, 118);
            needsFrame = true;
            String busyTitle = rootWait ? "ROM-map scannen…"
                    : Systems.entries.containsKey(m.filter) ? Systems.label(m.filter) + " laden…"
                    : "Spellen ophalen…";
            text(c, busyTitle, x, y + 54, 19, width - 36, ink, display, true);
            text(c, m.activeRomSummary(), x, y + 76, 12.5f, width - 36, soft, bold, true);
            return;
        }
        c.drawCircle(x, y - 38, 34, fill(surface));
        Paint medallion = fill(border);
        medallion.setStyle(Paint.Style.STROKE);
        medallion.setStrokeWidth(1.5f);
        c.drawCircle(x, y - 38, 34, medallion);
        icon(c, rootIssue || noSource ? "folder" : star ? "liked" : "search", x, y - 38, 38,
                star ? 0xffe11d48 : tint);
        spark(c, x + 35, y - 65, 8, GOLD);
        spark(c, x - 37, y - 22, 6, 0xff1d6fe2);
        String label = rootIssue ? "Geen zichtbare platformen"
                : noSource       ? "Je winkel begint hier"
                : star           ? "Nog geen favorieten"
                                 : "Geen spellen gevonden";
        text(c, label, x, y + 14, 22, width - 36, ink, display, true);
        text(c,
                rootIssue ? m.platformEmptyReason()
                        : noSource  ? "Zet minstens één ROM-bron aan bij Instellingen › Bronnen."
                        : star ? (m.controls.pad || m.dual())
                                ? "Markeer een spel met " + m.controls.favLabel() + "."
                                : "Open een spel en tik op het hartje."
                        : Systems.entries.containsKey(m.filter) && m.query.isEmpty()
                        ? "Kies een ander systeem met L1 / R1."
                        : "Probeer een andere titel of een ander systeem.",
                x, y + 39, 13, width - 30, soft, bold, true);
        RectF cta = new RectF(x - 78, y + 57, x + 78, y + 87);
        boolean ctaHot = m.focus < 0 && m.topFocus < 0 && (m.dual() || m.controls.pad || m.controls.keys);
        c.drawRoundRect(cta, 16, 16, fill(SEA));
        text(c,
                rootIssue                                                                    ? "Platformen kiezen"
                        : noSource                                                           ? "Bronnen openen"
                        : star || Main.WITH_FILE.equals(m.filter)                            ? "Alle spellen"
                        : Systems.entries.containsKey(m.filter) && m.query.isEmpty()         ? "Systeem beheren"
                                                                                             : "Opnieuw zoeken",
                x, y + 72, 13, 140, WHITE, black, true);
        if (ctaHot)
            ring(c, cta, 16f, -36f, 1f);
    }
    void sourcePill(Canvas c, float mid, float y, float w) {
        RectF r = new RectF(mid - w / 2, y - 16, mid + w / 2, y + 16);
        c.drawRoundRect(r, 16, 16, fill(night ? 0xff3b1820 : 0xfffde8ea));
        stroke(c, r, 16, 1f, night ? 0xff7f2330 : 0xfff6c0c5);
        if (m.controls.pad)
            keycap(c, "L3", mid - w * .323f, y);
        else
            icon(c, "add", mid - w * .318f, y, 15, tint);
        text(c, "Bronnen", mid + w * (m.controls.pad ? .141f : .087f), y, 12.5f,
                w * (m.controls.pad ? .62f : .67f), tint, black, true);
    }
    void keycap(Canvas c, String label, float x, float y) {
        pill(c, x - 11.5f, y - 7f, 23, 17, 5, night ? 0xff111622 : 0xffc8c2b4);
        pill(c, x - 11.5f, y - 9f, 23, 17, 5, night ? 0xff2b354b : 0xffebe7de);
        text(c, label, x, y - .5f, 9.5f, 20, ink, pixel, true);
    }
    /**
     * Sleek 1-piece luminous floating OLED/console selection frame: precision concentric air-gap,
     * feather-soft ambient aura, and a liquid-silk pearl-crimson SweepGradient rim (zero clutter or sparkles).
     */
    void ring(Canvas c, RectF dst, float radius, float sweepDeg, float glowBoost) {
        RectF rim = new RectF(dst);
        rim.inset(-2.3f, -2.3f);
        float rr = radius + 2.3f;

        // 1. Feather-soft atmospheric outer bloom (tight footprint — never collides with neighbor cards or header)
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeJoin(Paint.Join.ROUND);
        int bloomRgb = night ? 0x00ff4763 : 0x00e60012;
        RectF outer = new RectF(rim);
        outer.inset(-1.3f, -1.3f);
        glow.setStrokeWidth(5.0f);
        glow.setColor((Math.min(255, Math.round((night ? 0x1d : 0x14) * glowBoost)) << 24) | bloomRgb);
        c.drawRoundRect(outer, rr + 1.3f, rr + 1.3f, glow);

        glow.setStrokeWidth(3.3f);
        glow.setColor((Math.min(255, Math.round((night ? 0x3a : 0x26) * glowBoost)) << 24) | bloomRgb);
        c.drawRoundRect(rim, rr, rr, glow);

        // 2. Razor-crisp 1-piece seamless SweepGradient silk ring (pearl-white <-> DuoShop crimson)
        int[] cols = night
                ? new int[] {0xffffffff, 0xffffdce4, 0xffff4560, 0xffd91e3a, 0xffff5470, 0xffffe5eb, 0xffffffff}
                : new int[] {0xffff6b78, 0xffe60012, 0xffb80010, 0xffe60012, 0xffff8066, 0xffff6b78};
        float[] stops = night
                ? new float[] {0f, 0.14f, 0.34f, 0.56f, 0.76f, 0.90f, 1f}
                : new float[] {0f, 0.22f, 0.50f, 0.74f, 0.90f, 1f};
        SweepGradient sweep = new SweepGradient(rim.centerX(), rim.centerY(), cols, stops);
        Matrix mRot = new Matrix();
        mRot.setRotate(sweepDeg, rim.centerX(), rim.centerY());
        sweep.setLocalMatrix(mRot);
        Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2.25f);
        borderPaint.setStrokeJoin(Paint.Join.ROUND);
        borderPaint.setShader(sweep);
        c.drawRoundRect(rim, rr, rr, borderPaint);

        // 3. Subtle luminous glass edge highlight right along the card's own rounded border (clean floating air-gap!)
        stroke(c, dst, radius, 0.9f, night ? 0x58ffffff : 0x38ffffff);
    }
    void arrows(Canvas c, float left, float right, float y, float side) {
        icon(c, "next", right, y, side, tint);
        c.save();
        c.rotate(180, left, y);
        icon(c, "next", left, y, side, tint);
        c.restore();
    }
    /**
     * Integrated right-end dock compartment for the R3 jump shortcut (Games <-> Bottom Menu).
     * Shares exact icon/label baselines with the navigation tabs inside one seamless dock capsule.
     */
    void drawDockR3(Canvas c, float leftX, float rightX, float cy) {
        float wSec = rightX - leftX;
        if (wSec < 36f)
            return;
        // Subtle hairline divider between the 6 tabs and the integrated R3 quick-jump compartment
        c.drawRect(leftX, cy - 17f, leftX + 1f, cy + 17f, fill(border));
        boolean inDock = m.focus >= 0;
        float cx = (leftX + rightX) * .5f;
        float capW = Math.min(44f, wSec - 12f);
        RectF cap = new RectF(cx - capW * .5f, cy - 20f, cx + capW * .5f, cy + 2f);
        if (inDock) {
            c.drawRoundRect(cap, 11f, 11f, fill(SEA));
            RectF rim = new RectF(cap);
            rim.inset(-1.2f, -1.2f);
            stroke(c, rim, 12.2f, 1.3f, night ? 0x80ffffff : SEA);
        } else {
            // Subtle tactile 3D controller keycap bevel matching the dock theme
            c.drawRoundRect(cap.left, cap.top + 1.4f, cap.right, cap.bottom + 1.4f,
                    11f, 11f, fill(night ? 0xff090e1a : 0xffd5cec0));
            c.drawRoundRect(cap, 11f, 11f, fill(night ? 0xff1f2a42 : 0xffefeae0));
            stroke(c, cap, 11f, 1f, border);
        }
        // Keycap text "R3" + tiny directional chevron (up when returning to list/games, down when entering menu)
        text(c, "R3", cx - 5.5f, cy - 9.2f, 9.6f, 22f, inDock ? WHITE : ink, pixel, true);
        Paint chev = new Paint(Paint.ANTI_ALIAS_FLAG);
        chev.setStyle(Paint.Style.STROKE);
        chev.setStrokeWidth(1.85f);
        chev.setStrokeCap(Paint.Cap.ROUND);
        chev.setStrokeJoin(Paint.Join.ROUND);
        chev.setColor(inDock ? WHITE : tint);
        float ax = cx + 11.5f, ay = cy - 9.2f;
        Path arrow = new Path();
        if (inDock) {
            arrow.moveTo(ax - 3.6f, ay + 1.8f);
            arrow.lineTo(ax, ay - 2.0f);
            arrow.lineTo(ax + 3.6f, ay + 1.8f);
        } else {
            arrow.moveTo(ax - 3.6f, ay - 1.8f);
            arrow.lineTo(ax, ay + 2.0f);
            arrow.lineTo(ax + 3.6f, ay - 1.8f);
        }
        c.drawPath(arrow, chev);
        String r3Lbl = inDock ? (listScroll() ? "Lijst" : "Spellen") : "Menu";
        int labelFg = inDock ? (night ? WHITE : SEA) : soft;
        text(c, r3Lbl, cx, cy + 15f, 10.4f, wSec - 6f, labelFg, inDock ? black : bold, true);
    }
    void dock(Canvas c) {
        float y = dockY, x = dockLeft;
        boolean hasR3 = (m.controls.pad || m.dual()) && dockR3W > 0f;
        RectF box = new RectF(dockBoxLeft, y - 28, hasR3 ? dockBoxRight : dockR3Left, y + 28);
        shadow(c, box, 16, 2.5f, night ? 0x65000000 : 0x1e0f172a);
        c.drawRoundRect(box, 16, 16, fill(surface));
        stroke(c, box, 16, 1f, border);
        for (int i = 0; i < tools.length; i++) {
            boolean hot = m.focus == i;
            boolean activeSection = i == 0 && m.filter.equals("Alles") && m.query.isEmpty()
                    || i == 1 && Systems.entries.containsKey(m.filter)
                    || i == 3 && m.filter.equals("★");
            if (hot || activeSection) {
                RectF ind = new RectF(x - 22, y - 21, x + 22, y + 3);
                c.drawRoundRect(ind, 12, 12, fill(hot ? SEA : (night ? 0xff36141e : 0xfffde8ea)));
                if (hot) {
                    RectF rim = new RectF(ind);
                    rim.inset(-1.8f, -1.8f);
                    stroke(c, rim, 13.8f, 1.8f, night ? WHITE : SEA);
                }
            }
            int iconFg = hot ? WHITE : activeSection ? tint : soft;
            int labelFg = hot ? (night ? WHITE : SEA) : activeSection ? tint : soft;
            icon(c, tools[i], x, y - 9, 19.5f, iconFg);
            if (i == 4 && m.hasActiveDownload())
                c.drawCircle(x + 12, y - 16, 4.5f, fill(GOLD));
            text(c, names[i], x, y + 15, 10.4f, dockStep - 3,
                    labelFg, hot || activeSection ? black : bold, true);
            x += dockStep;
        }
        if (hasR3)
            drawDockR3(c, dockR3Left, dockBoxRight, y);
        if (listScroll())
            return;
        float barY = y - 36f;
        int total = Math.max(1, (m.rows.size() + per() - 1) / per());
        if (m.focus < 0 && total > 1) {
            float at = width / 2 - Math.min(total, 7) * 5f + 5;
            int idx = page() - Math.max(0, Math.min(total - 7, page() - 3));
            for (int i = 0; i < Math.min(total, 7); i++, at += 10)
                c.drawCircle(at, barY, i == idx ? 3.2f : 2.1f,
                        fill(i == idx ? tint : night ? 0xff495670 : 0xffbdb7aa));
        }
    }
}
