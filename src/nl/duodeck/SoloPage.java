package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

/**
 * A single-window destination: an open notebook. On a wide screen the page at the left tells which game
 * or which page this is and the page at the right is the work; on a phone they stand above each other.
 * The *original* ListView moves with its dialog, so Android still owns focus, accessibility, scrolling,
 * item activation and disabled rows. No shadow copy of the actions.
 */
final class SoloPage extends ViewGroup {
    final Main m;
    final Sheets ui;
    final AlertDialog dialog;
    final ListView list;
    final ViewGroup parent, content;
    final ViewGroup.LayoutParams spec;
    final int index;
    final View original;
    final Spelblad.Toetsknop back;
    /** The pop-up page of a game, or the page that explains a list. One of the two, or none on a phone. */
    final Summary summary;
    final Zijblad uitleg;
    final Zijblad.Kop kop;
    final StoreDetail detail;
    final Spelblad.Baan baan;
    final Spelblad.Briefjes briefjes;
    /** The download button that stays in sight on a phone. */
    final Spelblad.Knop vast;
    final View fav;
    final Motion.ListGlide listGlide;
    final boolean game;
    /**
     * The game stands on the other screen (two screens, swapped): this page is the work alone, without a
     * pop-up page and without anything that is told there.
     */
    final boolean alleen;
    int desk, high, rowHeight, gap;
    boolean compact, small, phone;
    /** Side margin of the work page, the fold, and where the bar at the foot begins. */
    int marge, vouw, balk;
    private boolean omslag;

    static BaseAdapter unwrap(ListView list) {
        ListAdapter a = list == null ? null : list.getAdapter();
        if (a instanceof HeaderViewListAdapter)
            a = ((HeaderViewListAdapter) a).getWrappedAdapter();
        return a instanceof BaseAdapter ? (BaseAdapter) a : null;
    }

    static SoloPage get(AlertDialog dialog) {
        ListView list = dialog == null ? null : dialog.getListView();
        return list != null && list.getParent() instanceof SoloPage ? (SoloPage) list.getParent() : null;
    }
    static void sync(Main m) {
        AlertDialog d = m.current;
        SoloPage page = get(d);
        boolean werk = !m.dual() || m.swapped && m.currentGame != null;
        if (page != null && (!werk || page.alleen != m.dual())) {
            page.release();
            page = null;
        }
        if (werk && page == null && d.getListView() != null) {
            ViewGroup content = d.findViewById(android.R.id.content);
            if (content != null && content.getChildCount() == 1
                    && d.getListView().getParent() instanceof ViewGroup)
                new SoloPage(m, d, content);
        }
        Store winkel = m.store;
        if (winkel != null && winkel.visible() && !winkel.passend())
            // the second screen came or went: "Spelinfo" stands as a button there and as a row here
            m.ui.post(() -> {
                if (winkel == m.store && winkel.visible() && !winkel.passend())
                    winkel.show();
            });
    }
    SoloPage(Main owner, AlertDialog d, ViewGroup container) {
        super(owner);
        m = owner;
        ui = owner.sheets;
        dialog = d;
        list = d.getListView();
        listGlide = new Motion.ListGlide(list, null);
        content = container;
        original = content.getChildAt(0);
        parent = (ViewGroup) list.getParent();
        spec = list.getLayoutParams();
        index = parent.indexOfChild(list);
        game = m.currentGame != null && !"Andere bestanden".equals(m.currentTitle)
                && !"Kies bestand".equals(m.currentTitle) && !"Kies bron".equals(m.currentTitle);
        alleen = m.dual();
        int selected = list.getSelectedItemPosition() >= 0 ? list.getSelectedItemPosition()
                : m.nav.page != null ? m.nav.page.row : m.option;
        setWillNotDraw(false);
        setClipToPadding(false);
        setDefaultFocusHighlightEnabled(false);
        setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = DeckView.safe(insets, !m.controls.pad);
            setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        boolean vanSpel = m.store != null && m.nav.page != null && !m.nav.page.gameKey.isEmpty()
                && m.nav.page.gameKey.equals(m.store.base.key())
                // this page keeps its own explanation beside it
                && !"Updates & DLC".equals(m.currentTitle);
        summary = !alleen && (m.currentGame != null || vanSpel) ? new Summary(owner, game) : null;
        uitleg = !alleen && summary == null ? new Zijblad(owner, this) : null;
        kop = game ? null : new Zijblad.Kop(owner, this);
        parent.removeView(list);
        original.setVisibility(GONE);
        list.setSelector(android.R.color.transparent);
        list.setDivider(null);
        // Keep the ruler and its scroll arrow in the margin, never on a partly visible label.
        list.setClipToPadding(!game);
        list.setVerticalFadingEdgeEnabled(false);
        list.setVerticalScrollBarEnabled(false);
        list.setSoundEffectsEnabled(false);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        detail = game ? new StoreDetail(owner) : null;
        if (detail != null)
            list.addFooterView(detail, null, false);
        addView(list);
        if (game) {
            Runnable hoofd = () -> {
                if (m.current == dialog && dialog.isShowing() && list.getCount() > 0) {
                    View row0 = list.getFirstVisiblePosition() == 0 ? list.getChildAt(0) : null;
                    list.performItemClick(row0, 0, list.getAdapter().getItemId(0));
                }
            };
            baan = new Spelblad.Baan(owner, m);
            baan.hint = true;
            baan.mee = this::doosDraait;
            baan.open = hoofd;
            briefjes = new Spelblad.Briefjes(owner, m);
            vast = new Spelblad.Knop(owner, 0);
            vast.setOnClickListener(v -> hoofd.run());
            addView(baan);
            addView(briefjes);
            addView(vast);
        } else {
            baan = null;
            briefjes = null;
            vast = null;
        }
        if (kop != null)
            addView(kop);
        if (summary != null)
            addView(summary);
        if (uitleg != null)
            addView(uitleg);
        back = new Spelblad.Toetsknop(owner);
        back.setOnClickListener(v -> {
            if (m.current == d && d.isShowing())
                m.terug(d);
        });
        addView(back);
        // The heart is drawn in the corner of the pop-up page; this is the place that answers to it.
        fav = game && !alleen ? new View(owner) : null;
        if (fav != null) {
            fav.setFocusable(false);
            fav.setSoundEffectsEnabled(false);
            fav.setDefaultFocusHighlightEnabled(false);
            fav.setOnClickListener(v -> {
                if (m.current == dialog && m.currentGame != null) {
                    if (m.store != null && m.store.visible())
                        m.store.toggleFavorite();
                    else {
                        m.favorite(m.currentGame);
                        updateFav();
                    }
                }
            });
            addView(fav);
            updateFav();
        }
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> v) {}
            public void onItemSelected(AdapterView<?> v, View child, int i, long id) {
                if (m.current == dialog && i >= 0 && m.nav.page != null)
                    m.nav.page.row = m.option = i;
                gekozen();
                if (game && !phone && m.controls.pad)
                    bovenaan();
            }
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            boolean wasTop, wasBot;
            public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL)
                    listGlide.cancel();
            }
            public void onScroll(AbsListView view, int start, int count, int total) {
                if (count < 1 || view.getHeight() == 0)
                    return;
                if (game && m.current == dialog && m.nav.page != null && view.isLaidOut()
                        && view.getParent() == SoloPage.this && view.getChildCount() > 0) {
                    int offset = view.getChildAt(0).getTop() - view.getPaddingTop();
                    m.nav.page.scrollPos = start;
                    m.nav.page.scrollTop = offset;
                    m.nav.page.hasScroll = start > 0 || offset < -ui.dp(6);
                }
                boolean canUp = view.canScrollVertically(-1);
                boolean canDown = view.canScrollVertically(1);
                if (canUp != wasTop || canDown != wasBot) {
                    wasTop = canUp;
                    wasBot = canDown;
                    SoloPage.this.invalidate();
                }
                if (phone && !game)
                    SoloPage.this.invalidate();
            }
        });
        knoppen();
        bind();
        content.addView(this, -1, -1);
        Motion.noFocusHighlight(this);
        Window window = d.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setLayout(-1, -1);
        Main.fullscreen(window);
        if (game) {
            // the page turns by itself, so the window does not have to slide in as well
            window.setWindowAnimations(0);
            omslag = Spelblad.nieuw(m);
        }
        colors();
        Nav.Page hier = m.nav.page;
        if (!game && hier != null && hier.land)
            listGlide.landen(selected, () -> hier.land = false);
        else
            reselect(selected, m.nav.restoring != null || (hier != null && hier.hasScroll));
    }
    /** The list goes to this row, and that comes to rest in the middle. */
    void land(int rij) {
        if (rij >= 0 && rij < list.getCount())
            listGlide.landen(rij, null);
    }
    /** The path you came along. */
    String pad() {
        return T.ui(m.nav.trail(m.nav.page, false)).replace("   ›   ", "  ›  ");
    }
    private void knoppen() {
        Button neg = dialog.getButton(-2);
        CharSequence naam = neg == null ? null : neg.getText();
        String action = naam == null || naam.length() == 0 ? T.ui("Terug") : T.ui(T.action(neg));
        back.setText(TextUtils.concat(m.controls.pad ? "B   " : "‹   ", action));
        back.setContentDescription(action);
        back.zet(m.controls.pad ? "" : "back", m.controls.pad ? "B" : "", action);
    }
    /** The box on the pop-up page turned over; draw it again, on whichever screen it stands. */
    private void doosDraait() {
        if (summary != null)
            summary.invalidate();
        else
            m.invalidateTop(true);
    }
    /** Everything on the page that is not a row. */
    void bind() {
        if (game && m.store != null) {
            Spelblad.Stand s = Spelblad.stand(m);
            baan.bind(s);
            if (briefjes.bind(s))
                // a row asks for this in the middle of a layout, which forgets a request made then
                post(() -> {
                    requestLayout();
                    // Rebinding a badge must not pull a touch reader back to the first button.
                    if (!phone && m.controls.pad)
                        bovenaan();
                });
            if (phone && list.getFirstVisiblePosition() == 0 && list.getChildCount() > 0
                    && list.getChildAt(0) instanceof Loopbaan)
                ((Loopbaan) list.getChildAt(0)).bind(s);
            vast.hoofd(s, phone && m.controls.pad && list.hasFocus() && list.getSelectedItemPosition() == 0, m.controls.pad, false);
        }
        if (uitleg != null)
            uitleg.bind();
    }
    private void gekozen() {
        bind();
        if (summary != null && !summary.detail)
            summary.update();
    }
    void updateFav() {
        if (summary != null)
            summary.invalidate();
        if (fav == null || m.currentGame == null)
            return;
        Catalog.Game keyGame = m.store != null ? m.store.base : m.currentGame;
        boolean starred = m.stars.contains(keyGame.key());
        fav.setContentDescription(T.ui(starred ? "Verwijder uit favorieten" : "Bewaar als favoriet"));
    }
    void profile() {
        desk = 0;
        knoppen();
        requestApplyInsets();
        requestLayout();
        if (detail != null)
            detail.bind();
        bind();
        if (summary != null)
            summary.invalidate();
        BaseAdapter base = unwrap(list);
        if (base != null)
            base.notifyDataSetChanged();
    }
    void colors() {
        BaseAdapter base = unwrap(list);
        if (base != null)
            base.notifyDataSetChanged();
        if (detail != null) {
            detail.resetSignature();
            detail.bind();
        }
        bind();
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).invalidate();
        if (content != null)
            for (int i = 0; i < content.getChildCount(); i++)
                content.getChildAt(i).invalidate();
        invalidate();
    }
    void reselect(int at, boolean allowScrollRestore) {
        BaseAdapter base = unwrap(list);
        if (base != null)
            base.notifyDataSetChanged();
        final boolean restoreGameScroll = allowScrollRestore && game && m.nav.page != null && m.nav.page.hasScroll
                && (m.nav.page.scrollPos > 0 || m.nav.page.scrollTop < -ui.dp(6));
        final int savedPos = restoreGameScroll ? m.nav.page.scrollPos : 0;
        final int savedOffset = restoreGameScroll ? m.nav.page.scrollTop : 0;
        final boolean restoreListY = allowScrollRestore && !game && m.nav.page != null && m.nav.page.hasScroll
                && at >= 0 && at == m.nav.page.scrollPos && m.nav.page.scrollTop >= 0;
        final int savedListY = restoreListY ? m.nav.page.scrollTop : 0;
        list.post(() -> {
            if (m.current != dialog || !dialog.isShowing())
                return;
            if (restoreGameScroll && savedPos < list.getCount()) {
                if (!m.controls.pad) {
                    // ListView may pin the selected row to the top when the window regains focus
                    // (Android 11). Align the actual row in the measured list before it is drawn.
                    // A non-selectable footer first needs an enabled neighbour as an anchor.
                    int anchor = savedPos;
                    while (anchor > 0 && !list.getAdapter().isEnabled(anchor)) anchor--;
                    list.setSelectionFromTop(anchor, anchor == savedPos ? savedOffset : 0);
                    Sheets.blijf(list, savedPos, () -> savedOffset + list.getPaddingTop(), () -> {});
                    return;
                }
                if (!list.hasFocus())
                    list.requestFocusFromTouch();
                list.setSelectionFromTop(savedPos, savedOffset);
                // Re-apply once after StoreDetail footer finishes measuring if returning to a scrolled game page
                if (detail != null) {
                    list.post(() -> {
                        if (m.current != dialog || !dialog.isShowing() || savedPos >= list.getCount())
                            return;
                        list.setSelectionFromTop(savedPos, savedOffset);
                        if (m.controls.pad && at != savedPos)
                            list.post(() -> opRij(at));
                    });
                }
                return;
            }
            if (restoreListY && at < list.getCount() && list.getAdapter().isEnabled(at)) {
                if (list.requestFocusFromTouch()) {
                    list.setSelectionFromTop(at, savedListY);
                    // The padding is assigned during measurement, after the first selection.
                    // Anchor once before drawing so consecutive taps never drift up the list.
                    Sheets.blijf(list, at, () -> savedListY + list.getPaddingTop(), () -> {});
                } else
                    Sheets.selectRow(list, at);
                return;
            }
            // Reparenting leaves ListView's old selected index intact even when focus has moved to
            // the dialog's back button. Restore the visible highlight, not only the numeric index.
            if (at >= 0 && at < list.getCount()
                    && list.getAdapter().isEnabled(at) && (!list.hasFocus()
                            || list.getSelectedItemPosition() < 0 || list.getSelectedView() == null))
                Sheets.selectRow(list, at);
            if (game && at > 0)
                bovenaan();
        });
    }
    /** Back where the page was scrolled to, the cursor returns to the row it left, without moving the page. */
    private void opRij(int at) {
        View rij = m.current != dialog ? null : list.getChildAt(at - list.getFirstVisiblePosition());
        if (rij != null && at < list.getCount() && list.getAdapter().isEnabled(at))
            list.setSelectionFromTop(at, rij.getTop() - list.getPaddingTop());
    }
    /** Selecting a row puts it at the very top; as long as the row fits, the page keeps its download button in sight. */
    private void bovenaan() {
        ViewTreeObserver kijk = list.getViewTreeObserver();
        kijk.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                (kijk.isAlive() ? kijk : list.getViewTreeObserver()).removeOnPreDrawListener(this);
                View rij = list.getSelectedView();
                if (rij == null || !list.canScrollVertically(-1) || list.getSelectedItemPosition() >= list.getCount() - list.getFooterViewsCount())
                    return true;
                int ruim = list.getHeight() - ui.dp(8) - rij.getBottom();
                if (ruim > 0)
                    list.scrollListBy(-ruim); // stops by itself at the first row
                return true;
            }
        });
        list.invalidate();
    }
    void release() {
        listGlide.cancel();
        int selected = list.getSelectedItemPosition();
        list.setOnItemSelectedListener(null);
        list.setOnScrollListener(null);
        if (detail != null)
            list.removeFooterView(detail);
        removeView(list);
        content.removeView(this);
        original.setVisibility(VISIBLE);
        parent.addView(list, index, spec);
        ui.style(dialog);
        reselect(selected >= 0 ? selected : m.option, false);
    }
    private void vast(View v, int l, int t, int w, int h) {
        if (v == null)
            return;
        v.measure(MeasureSpec.makeMeasureSpec(Math.max(0, w), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(0, h), MeasureSpec.EXACTLY));
        plek.put(v, new int[] {l, t});
    }
    private final java.util.Map<View, int[]> plek = new java.util.IdentityHashMap<>();
    /** Puts every part in its place. All numbers are inside the safe edges of the window. */
    private boolean settingsPage() {
        return !game && (Platforms.STORAGE.equals(m.currentTitle)
                || "Instellingen".equals(m.currentTitle) || "Downloads & bronnen".equals(m.currentTitle));
    }
    private void deel(int w, int h) {
        plek.clear();
        int ox = getPaddingLeft(), oy = getPaddingTop();
        boolean kop1 = kop != null && (phone || summary != null || alleen);
        if (kop != null)
            kop.setVisibility(kop1 ? VISIBLE : GONE);
        int knopH = ui.dp(small && !phone ? 44 : 48);
        int terug = Math.min(w / 2, (int) Math.ceil(back.wens()) + ui.dp(4));
        if (phone) {
            vouw = 0;
            marge = ui.dp(14);
            int boven = 0, balkH = ui.dp(game ? 80 : small ? 58 : 70);
            balk = oy + h - balkH;
            if (game) {
                boven = Summary.maat(m, w, h, false);
                vast(summary, ox, oy, w, boven);
                vast(fav, ox + w - ui.dp(60), oy, ui.dp(60), ui.dp(56));
                int hk = ui.dp(60), t = balk + (balkH - hk) / 2;
                vast(back, ox + marge, t + ui.dp(4), Math.max(terug, ui.dp(96)), hk - ui.dp(4));
                int l = marge + Math.max(terug, ui.dp(96)) + ui.dp(10);
                vast(vast, ox + l, t, w - l - marge, hk);
                // the ruler stands in the first row of the list here
                if (baan.getVisibility() != GONE) {
                    baan.setVisibility(GONE);
                    briefjes.setVisibility(GONE);
                }
                vast.setVisibility(VISIBLE);
            } else {
                boven = ui.dp(small ? 50 : 84);
                vast(kop, ox, oy, w, boven);
                int t = balk + (balkH - knopH) / 2;
                String actie = T.action(dialog.getButton(-2));
                int rest = w - marge * 2;
                if (!m.controls.pad && "Terug".equals(actie) && m.nav.page != null && m.nav.page.parent == null)
                    // the longest name that fits in full
                    for (String naam : new String[] {"Terug naar de winkel", "Naar de winkel", "Terug"}) {
                        back.zet("back", "", T.ui(naam));
                        if (back.wens() <= rest)
                            break;
                    }
                vast(back, ox + marge, t, rest, knopH);
            }
            list.setPadding(marge, ui.dp(game ? 10 : 12), marge, ui.dp(12));
            vast(list, ox, oy + boven, w, h - boven - balkH);
            return;
        }
        vouw = alleen ? Math.round(8 * Papier.korrel) : Summary.maat(m, w, h, true);
        marge = ui.dp(small ? 14 : 18);
        int l = ox + vouw, b = w - vouw;
        vast(summary, ox, oy, vouw, h);
        vast(uitleg, ox, oy, vouw, h);
        if (game) {
            vast(fav, ox + vouw - ui.dp(60), oy, ui.dp(60), ui.dp(small ? 48 : 56));
            vast.setVisibility(GONE);
            baan.setVisibility(VISIBLE);
            int laagst = ui.dp(112), baanH = Math.max(laagst, Math.min(ui.dp(196), Math.round(h * .335f))), t = ui.dp(small ? 7 : 12);
            int y = ui.dp(8), bh = 0;
            if (briefjes.getChildCount() > 0) {
                int maxNoteH = Math.max(ui.dp(44), h - y - laagst - ui.dp(small ? 116 : 140));
                briefjes.measure(MeasureSpec.makeMeasureSpec(b - marge * 2, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(maxNoteH, MeasureSpec.AT_MOST));
                bh = briefjes.getMeasuredHeight();
                // notes take their room from the ruler first, the rows below keep theirs
                int rijen = Math.max(0, list.getCount() - list.getFooterViewsCount());
                int nodig = (rijen - 1) * (rowHeight + ui.dp(4) + gap) + ui.dp(small ? 77 : 95);
                baanH = Math.max(laagst, Math.min(baanH, h - y - bh - ui.dp(4) - nodig));
            }
            y += baanH;
            baan.vrij = terug + ui.dp(12);
            baan.laag = t + knopH;
            baan.kort = small;
            vast(baan, l + marge, oy, b - marge * 2, baanH);
            vast(back, l + marge, oy + t, terug, knopH);
            briefjes.setVisibility(bh > 0 ? VISIBLE : GONE);
            if (bh > 0) {
                vast(briefjes, l + marge, oy + y, b - marge * 2, bh);
                y += bh + ui.dp(4);
            }
            balk = oy + h;
            list.setPadding(marge, ui.dp(5), marge, ui.dp(16));
            vast(list, l, oy + y, b, h - y);
            return;
        }
        int boven = kop1 ? ui.dp(small ? 50 : 88) : ui.dp(small ? 4 : 10), voet = knopH + ui.dp(small ? 14 : 24);
        if (kop1)
            vast(kop, l, oy, b, boven);
        balk = oy + h - voet;
        int t = balk + (voet - knopH) / 2 + ui.dp(small ? 1 : 2);
        vast(back, l + marge, t, Math.max(terug, ui.dp(110)), knopH);
        list.setPadding(marge, ui.dp(small ? 6 : 10), marge, ui.dp(10));
        vast(list, l, oy + boven, b, h - boven - voet);
    }
    @Override
    protected void onMeasure(int ws, int hs) {
        int fw = MeasureSpec.getSize(ws), fh = MeasureSpec.getSize(hs);
        int w = fw - getPaddingLeft() - getPaddingRight();
        int h = fh - getPaddingTop() - getPaddingBottom();
        compact = w < ui.dp(560);
        small = h < ui.dp(440);
        // a page of its own above this one (library, downloads) belongs to the same tall screen, and a list in
        // a narrow window has no room for a page beside it
        boolean handheld = !alleen && (((MarginLayoutParams) getLayoutParams()).topMargin > 0
                || h > w * 1.04f && h > ui.dp(510) || !game && w < ui.dp(460));
        BaseAdapter base = unwrap(list);
        int number = Math.max(1, base == null ? list.getCount() : base.getCount());
        boolean fitMenu = handheld && settingsPage() && number >= 5 && number <= 7;
        int space = ui.dp(small ? 6 : fitMenu ? 5 : 8), cell;
        if (game)
            cell = ui.dp(small ? 48 : 54);
        else {
            // a short list may grow into the room there is, a long one keeps a calm size
            int voet = ui.dp(small ? 58 : 72), kopH = ui.dp(handheld ? small ? 50 : 84 : summary != null || alleen ? small ? 50 : 88 : 10);
            int vrij = h - voet - kopH - ui.dp(fitMenu ? 28 : 22), min = ui.dp(fitMenu ? 52 : small ? 47 : compact ? 60 : 56);
            int zicht = Math.max(1, Math.min(number, (vrij + space) / (min + space)));
            cell = Math.max(min, Math.min(ui.dp(small ? 58 : 74), (vrij + space) / zicht - space));
        }
        boolean anders = desk != w || high != h || gap != space || rowHeight != cell || phone != handheld;
        desk = w;
        high = h;
        gap = space;
        rowHeight = cell;
        phone = handheld;
        if (anders) {
            list.setDividerHeight(space);
            if (base != null)
                base.notifyDataSetChanged();
            bind();
        }
        setMeasuredDimension(fw, fh);
        deel(w, h);
    }
    @Override
    protected void onLayout(boolean anders, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            int[] p = plek.get(v);
            if (p == null || v.getVisibility() == GONE)
                v.layout(0, 0, 0, 0);
            else
                v.layout(p[0], p[1], p[0] + v.getMeasuredWidth(), p[1] + v.getMeasuredHeight());
        }
    }
    @Override
    protected void onDraw(Canvas c) {
        float px = Papier.px(c), x = getPaddingLeft() + vouw;
        Papier.vel(c, 0, 0, getWidth(), getHeight());
        if (alleen)
            Papier.spiraal(c, getPaddingLeft(), 0, getHeight(), vouw);
        else if (vouw > 0)
            c.drawRect(x, 0, x + px, getHeight(), fill(Papier.schaduw));
        else if (!game)
            leegte(c, px);
    }
    /** A short list on a phone leaves room: Dop keeps it company on his ruler. */
    private void leegte(Canvas c, float px) {
        int n = list.getChildCount();
        float vak = 16 * px, ly = Math.round((balk - ui.dp(30)) / px) * px;
        if (n == 0 || list.getFirstVisiblePosition() > 0 || list.getLastVisiblePosition() < list.getCount() - 1
                || list.getTop() + list.getChildAt(n - 1).getBottom() > ly - vak * 2 - ui.dp(26))
            return;
        float l = getPaddingLeft() + marge, r = getWidth() - getPaddingRight() - marge;
        Papier.liniaal(c, l, ly, r - px, px * 5);
        // beside a page of its own (library, downloads) he already stands over there
        if (((MarginLayoutParams) getLayoutParams()).topMargin == 0 && (uitleg == null || uitleg.getVisibility() == VISIBLE))
            Dop.teken(c, Dop.RUST, 0, l + vak * 1.6f, ly, vak * 2, false);
        String prent = Zijblad.prent(Zijblad.titel(m.currentTitle)[0]);
        float maat = prent.startsWith("sys:") ? vak * 1.4f : vak * 2, voet = maat * (prent.startsWith("sys:") ? .5f : .44f);
        icon(c, prent, r - vak * 1.6f, ly - voet, maat, Papier.inkt);
        Papier.prent(c, "boeken", r - vak * 4f, ly - vak * .47f, vak);
    }
    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        float px = Papier.px(c), l = getPaddingLeft() + vouw, r = getWidth();
        // a ruler closes the list where it continues, instead of a fading edge
        if (!game || phone) {
            float y = balk;
            c.drawRect(l, y, r, y + px, fill(list.canScrollVertically(1) || phone ? Papier.rand : Papier.lijn));
        }
        if (!game) {
            // a small arrow at the edge says that the list goes on; it is a sign, not a button
            c.save();
            c.translate(l, list.getTop());
            c.clipRect(0, 0, r - l, list.getHeight());
            Schrift.meer(c, r - l, list.getHeight(), list.canScrollVertically(-1), list.canScrollVertically(1));
            c.restore();
        } else if (list.canScrollVertically(-1) && list.getTop() > 0)
            c.drawRect(l, list.getTop(), r, list.getTop() + px, fill(Papier.rand));
        if (omslag) {
            float t = Spelblad.bladStand();
            if (t < 1 && Motion.enabled()) {
                Spelblad.omslag(c, new RectF(l, 0, r, getHeight()), t, false);
                postInvalidateOnAnimation();
            } else
                omslag = false;
        }
    }
    static final class RowHolder {
        final LinearLayout root;
        final Spelblad.Prentje glyph, cue, chev;
        final TextView name, detail, state;
        boolean dark;
        int accent;
        RowHolder(LinearLayout r, Spelblad.Prentje g, TextView n, TextView d, TextView s, Spelblad.Prentje q, Spelblad.Prentje c) {
            root = r;
            glyph = g;
            name = n;
            detail = d;
            state = s;
            cue = q;
            chev = c;
        }
    }
    static StateListDrawable rowSelector() {
        StateListDrawable style = new StateListDrawable();
        style.addState(new int[] {android.R.attr.state_pressed}, Papier.rij(true));
        style.addState(new int[] {android.R.attr.state_selected}, Papier.rij(true));
        style.addState(new int[0], Papier.rij(false));
        return style;
    }
    /** Ink that turns over together with the row. */
    static ColorStateList inkt(boolean tweede) {
        int om = tweede ? Papier.rijTekst2(true) : Papier.rijTekst(true);
        return new ColorStateList(new int[][] {{android.R.attr.state_pressed}, {android.R.attr.state_selected}, {}},
                new int[] {om, om, tweede ? Papier.rijTekst2(false) : Papier.rijTekst(false)});
    }
    View row(int i, String label, boolean enabled, View recycled) {
        String[] parts = label.split("\n", 2);
        String action = parts[0].replace("＋   ", "").replace("★   ", "").replace("☆   ", "");
        if (game && i == 0) {
            Spelblad.Stand s = Spelblad.stand(m);
            if (isInLayout())
                post(this::bind);
            else
                bind();
            if (phone) {
                // the button itself stays in sight at the foot; this row is the ruler
                Loopbaan rij = recycled instanceof Loopbaan ? (Loopbaan) recycled : new Loopbaan();
                rij.bind(s);
                return rij;
            }
            Spelblad.Knop knop = recycled instanceof Spelblad.Knop ? (Spelblad.Knop) recycled : new Spelblad.Knop(m, 0);
            knop.setLayoutParams(new AbsListView.LayoutParams(-1, ui.dp(small ? 64 : 82)));
            if (small && s.loopt() && !s.cijfers.isEmpty())
                s.regel = s.cijfers;
            knop.hoofd(s, false, m.controls.pad, false);
            knop.toets = m.controls.pad && enabled ? "A" : "";
            knop.setAlpha(enabled ? 1 : .6f);
            return knop;
        }
        if (dialog == m.modeDialog && i == 0) {
            LinearLayout row = ui.line(false);
            row.setMinimumHeight(rowHeight);
            int px = ui.dp(compact || small ? 12 : 16);
            int py = ui.dp(small ? 4 : 8);
            row.setPadding(px, py, px, py);
            row.setAlpha(enabled ? 1f : .52f);
            if (DisplayChoice.bind(m, dialog, i, row, false, desk - vouw - marge * 2)) {
                row.setBackground(rowSelector());
                View namen = row.getChildAt(0);
                if (namen instanceof ViewGroup)
                    for (int k = 0; k < ((ViewGroup) namen).getChildCount(); k++)
                        if (((ViewGroup) namen).getChildAt(k) instanceof TextView)
                            ((TextView) ((ViewGroup) namen).getChildAt(k)).setTextColor(inkt(k > 0));
                return row;
            }
        }

        RowHolder h;
        if (recycled != null && recycled.getTag() instanceof RowHolder) {
            h = (RowHolder) recycled.getTag();
        } else {
            LinearLayout row = ui.line(false);
            Spelblad.Prentje glyph = new Spelblad.Prentje(m);
            row.addView(glyph, ui.dp(34), ui.dp(34));

            LinearLayout copy = ui.line(true);
            copy.setPadding(ui.dp(compact ? 11 : 14), 0, ui.dp(8), 0);
            TextView name = ui.label("", black, 18, ink);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED);
            copy.addView(name, -1, -2);
            TextView detail = ui.label("", bold, 14, soft);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(detail, -1, -2);
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));

            TextView state = ui.label("", black, 15, ink);
            state.setGravity(Gravity.CENTER);
            state.setMaxWidth(ui.dp(88));
            state.setSingleLine();
            state.setAutoSizeTextTypeUniformWithConfiguration(10, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            state.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            state.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(state, -2, ui.dp(30));

            Spelblad.Prentje cue = new Spelblad.Prentje(m);
            cue.toets = true;
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26));
            bp.leftMargin = ui.dp(8);
            row.addView(cue, bp);

            Spelblad.Prentje chev = new Spelblad.Prentje(m);
            chev.zet("next");
            row.addView(chev, ui.dp(20), ui.dp(20));

            h = new RowHolder(row, glyph, name, detail, state, cue, chev);
            row.setTag(h);
        }
        if (h.root.getBackground() == null || h.dark != night || h.accent != Papier.accent) {
            h.dark = night;
            h.accent = Papier.accent;
            h.root.setBackground(rowSelector());
            h.name.setTextColor(inkt(false));
            h.detail.setTextColor(inkt(true));
        }

        boolean quick = !game && FolderArt.setup(action);
        boolean dashboard = !game && "Instellingen".equals(m.currentTitle);
        boolean pair = quick && RomSetup.MENU.equals(m.currentTitle);
        boolean shortScreen = small || high < ui.dp(500);
        boolean fitMenu = phone && settingsPage();
        int target = fitMenu ? rowHeight : pair && !shortScreen ? ui.dp(phone ? 136 : 112) : quick && !shortScreen
                ? ui.dp(88) : rowHeight;
        h.root.setMinimumHeight(Math.max(rowHeight, target));
        // Give enlarged type the space of the decoration first. On narrow
        // phones a full-size icon can otherwise leave one letter on a line.
        int available = desk - vouw - marge * 2;
        boolean largeType = available < ui.dp(386)
                && getResources().getConfiguration().fontScale > 1.28f;
        int px = ui.dp(largeType ? 9 : compact || small ? 12 : 15), py = ui.dp(fitMenu ? 4 : small ? 5 : 7);
        h.root.setPadding(px, py, px, py);
        h.root.setAlpha(enabled ? 1f : .52f);

        String glyphKind = Zijblad.symbool(action);
        if ("grid".equals(glyphKind) && parts.length > 1) {
            String subKind = Sheets.symbol(parts[1]);
            if (!"grid".equals(subKind))
                glyphKind = subKind;
        }
        if (("Andere bestanden".equals(m.currentTitle) || "Kies bestand".equals(m.currentTitle)
                || "Kies bron".equals(m.currentTitle)) && !glyphKind.startsWith("badge:"))
            glyphKind = "download";
        h.glyph.zet(glyphKind);

        // every page has the same switch, just like the lower screen of a pair
        boolean choice = !game && (action.endsWith("   ·   Aan") || action.endsWith("   ·   Uit"));
        boolean on = choice && action.endsWith("   ·   Aan");
        String headline = choice ? action.split("   ·   ", 2)[0] : action.replace("   ·   ", " · ");
        // ".torrent" may start a new line; without this sign Android breaks it before its last letter
        h.name.setText(T.title(m.currentTitle, headline).replace(" .", " \u200b."));
        h.name.setTextSize(game || small ? 17 : pair ? 21 : 19);
        h.name.setContentDescription(choice ? T.ui(action) : null);
        // in a narrow window a row of the game takes a second line, rather than losing its last words
        boolean krap = game && desk - vouw - marge * 2 < ui.dp(300);
        int regels = !game ? 4 : largeType ? 3 : krap || !T.dutch() ? 2 : 1;
        boolean narrow = available < ui.dp(346);
        int prent = ui.dp(krap ? 24 : quick ? shortScreen || narrow ? 46 : pair ? 76 : 62
                : dashboard && !small ? 42 : 34);
        if (fitMenu) prent = Math.min(prent, Math.max(ui.dp(32), rowHeight - ui.dp(18)));
        if (largeType) prent = Math.min(prent, ui.dp(quick ? 36 : 28));
        if (largeType || quick && narrow) h.name.setTextSize(17);
        h.name.setMaxLines(regels);
        if (krap)
            h.name.setTextSize(16);
        ((View) h.name.getParent()).setPadding(ui.dp(krap || largeType ? 8 : compact ? 11 : 14), 0, ui.dp(krap || largeType ? 3 : 8), 0);
        if (h.glyph.getLayoutParams().width != prent)
            h.glyph.setLayoutParams(new LinearLayout.LayoutParams(prent, prent));

        if (parts.length > 1) {
            String uitleg = T.folderDetail(m.currentTitle, action, parts[1].replace("   ·   ", " · ")).replace(" .", " \u200b.");
            h.detail.setText(uitleg);
            h.detail.setTextSize(krap ? 13 : small || largeType ? 14 : pair && !narrow ? 16 : 15);
            h.detail.setPadding(0, ui.dp(2), 0, 0);
            h.detail.setMaxLines(!game && uitleg.contains(" › ") ? 8 : largeType ? game ? 4 : 6 : regels);
            h.detail.setVisibility(VISIBLE);
            if (game && regels == 1) {
                // a folder keeps its end: the first parts of the path give way
                float ruim = desk - vouw - marge * 2 - px * 2 - prent - ui.dp(compact ? 19 : 22)
                        - (enabled ? ui.dp(m.controls.pad ? 34 : 20) : 0);
                String kort = uitleg;
                for (int k = uitleg.indexOf(" › "); k > 0 && h.detail.getPaint().measureText(kort) > ruim; k = uitleg.indexOf(" › ", k + 1))
                    kort = "…" + uitleg.substring(k);
                if (!kort.equals(uitleg))
                    h.detail.setText(kort);
            }
        } else {
            h.detail.setVisibility(GONE);
        }

        int check = m.check != null && m.check.dialog == dialog ? m.check.state(i) : SourceCheck.IDLE;
        if (check != SourceCheck.IDLE) {
            h.state.setText(check == SourceCheck.OK ? "OK" : check == SourceCheck.SKIP ? "—" : "!");
            h.state.setContentDescription(T.ui(check == SourceCheck.OK ? "Leesbaar" : check == SourceCheck.SKIP
                    ? "Overgeslagen" : "Aandacht nodig"));
            h.state.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            h.state.setTextColor(0xff10142a);
            h.state.setBackground(new Papier.Blad(check == SourceCheck.OK ? Papier.GOED :
                    check == SourceCheck.SKIP ? 0xffb7c8dc : Papier.GOUD, Papier.rand, ui.dp(5), 0));
            h.state.setVisibility(VISIBLE);
        } else if (choice) {
            h.state.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            h.state.setText(T.ui(on ? "Aan" : "Uit"));
            h.state.setTextColor(on ? 0xff10142a : Papier.inkt2);
            h.state.setBackground(new Papier.Blad(on ? Papier.GOED : Papier.kaart, Papier.rand, ui.dp(5), 0));
            h.state.setVisibility(VISIBLE);
        } else {
            h.state.setVisibility(GONE);
        }
        h.cue.setVisibility(m.controls.pad && enabled ? VISIBLE : GONE);
        h.chev.setVisibility(!m.controls.pad && !choice && check == SourceCheck.IDLE && enabled ? VISIBLE : GONE);
        h.cue.invalidate();
        return h.root;
    }
    /** First row on a phone: the ruler, and any note that still needs an answer. */
    final class Loopbaan extends LinearLayout {
        final Spelblad.Baan loop = new Spelblad.Baan(m, m);
        final Spelblad.Briefjes nog = new Spelblad.Briefjes(m, m);
        Loopbaan() {
            super(m);
            setOrientation(VERTICAL);
            loop.hint = true;
            loop.mee = SoloPage.this::doosDraait;
            loop.open = () -> vast.performClick();
            addView(loop, -1, rulerHeight());
            LayoutParams p = new LayoutParams(-1, -2);
            p.topMargin = ui.dp(8);
            addView(nog, p);
        }
        private int rulerHeight() {
            // Reserve room for all three standard actions on a short phone, even when a
            // translated description wraps. Keep the whole running lane and its jump clearance.
            int available = high - Summary.maat(m, desk, high, false) - ui.dp(80);
            int actions = 3 * (rowHeight + gap + ui.dp(4)) + ui.dp(48);
            int minimum = Math.max(ui.dp(88), Math.round((Weg.KRAP + 8) * Papier.korrel));
            return Math.min(ui.dp(128), Math.max(minimum, available - actions));
        }
        void bind(Spelblad.Stand s) {
            int height = rulerHeight();
            if (loop.getLayoutParams().height != height) {
                loop.getLayoutParams().height = height;
                loop.requestLayout();
            }
            loop.bind(s);
            if (nog.bind(s))
                requestLayout();
        }
    }
}
