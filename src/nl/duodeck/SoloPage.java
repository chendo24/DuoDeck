package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;

/**
 * A single-window destination. The *original* ListView moves with its dialog, so Android still owns
 * focus, accessibility, scrolling, item activation and disabled rows. No shadow copy of the actions.
 */
final class SoloPage extends LinearLayout {
    final Main m;
    final Sheets ui;
    final AlertDialog dialog;
    final ListView list;
    final ViewGroup parent, content;
    final ViewGroup.LayoutParams spec;
    final int index;
    final View original;
    final LinearLayout bar, trail, thumb;
    final TextView back, path, title, more;
    final Summary summary;
    final StoreDetail detail;
    final View fav;
    final Motion.ListGlide listGlide;
    final boolean game;
    int desk, high, rowHeight, gap;
    boolean compact, small, phone;
    int nextPage = -1;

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
        if (m.dual()) {
            if (page != null)
                page.release();
        } else if (page == null && d.getListView() != null) {
            ViewGroup content = d.findViewById(android.R.id.content);
            if (content != null && content.getChildCount() == 1
                    && d.getListView().getParent() instanceof ViewGroup)
                new SoloPage(m, d, content);
        }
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
        game = m.currentGame != null && !"Kies bestand".equals(m.currentTitle)
                && !"Kies bron".equals(m.currentTitle);
        int selected = list.getSelectedItemPosition() >= 0 ? list.getSelectedItemPosition()
                : m.nav.page != null ? m.nav.page.row : m.option;
        setWillNotDraw(false);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setDefaultFocusHighlightEnabled(false);
        setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = DeckView.safe(insets, !m.controls.pad);
            setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        bar = ui.line(false);
        if (!game)
            bar.setPadding(0, ui.dp(2), 0, ui.dp(8));
        back = ui.label("", black, 14, ink);
        back.setBackground(ui.choices(false));
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> {
            if (m.current == d && d.isShowing())
                d.cancel();
        });
        Motion.pressable(back, .95f);
        back.setFocusable(false);
        back.setSoundEffectsEnabled(false);
        back.setContentDescription(d.getButton(-2).getText());
        back.setText((m.controls.pad ? "B   " : "‹   ") + d.getButton(-2).getText());
        bar.addView(back, ui.dp(100), ui.dp(48));
        trail = ui.line(true);
        trail.setPadding(ui.dp(17), 0, 0, 0);
        String location = game && m.currentGame != null
                ? "Winkel   ›   " + Systems.label(m.currentGame.system)
                : m.nav.trail(m.nav.page, game);
        if (!game && m.currentGame != null)
            location += "   ›   " + displayTitle(m.currentGame);
        path = ui.label(location, bold, game ? 16 : 13, tint);
        path.setSingleLine(true);
        path.setEllipsize(TextUtils.TruncateAt.START);
        trail.addView(path, -1, -2);
        title = ui.label(m.currentTitle, display, 26, ink);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setAccessibilityHeading(true);
        if (!game)
            trail.addView(title, -1, -2);
        bar.addView(trail, new LayoutParams(0, -2, 1));
        more = ui.label("", black, 14, tint);
        more.setGravity(Gravity.CENTER);
        more.setVisibility(GONE);
        more.setOnClickListener(v -> {
            if (dialog == m.current && dialog.isShowing() && nextPage >= 0) {
                int target = nextPage;
                if (list.canScrollVertically(1) && list.getChildCount() == 1
                        && list.getChildAt(0).getBottom() > list.getHeight()) {
                    list.smoothScrollBy(Math.max(1, list.getHeight() * 4 / 5), 240);
                    return;
                }
                boolean hadFocus = !list.isInTouchMode();
                listGlide.toTop(target, list.getPaddingTop(), hadFocus ? () -> {
                    if (dialog == m.current && dialog.isShowing() && !list.isInTouchMode()
                            && target < list.getCount() && list.getAdapter().isEnabled(target))
                        Sheets.selectRow(list, target);
                } : null);
            }
        });
        more.setFocusable(false);
        more.setSoundEffectsEnabled(false);
        Motion.pressable(more, .95f);
        bar.addView(more, ui.dp(88), ui.dp(48));
        fav = game ? new View(owner) {
            @Override
            protected void onDraw(Canvas c) {
                if (m.currentGame == null)
                    return;
                Game keyGame = m.store != null ? m.store.base : m.currentGame;
                boolean starred = m.stars.contains(keyGame.key());
                float w = getWidth(), h = getHeight(), cy = h / 2f;
                if (m.controls.pad && w >= h * 1.25f) {
                    float r = h * .28f, kx = w * .30f;
                    c.drawCircle(kx, cy, r, fill(starred ? 0xffe11d48 : 0x33ffffff));
                    text(c, m.controls.favLabel(), kx, cy - .5f, r * 1.05f, r * 1.8f, WHITE, pixel, true);
                    icon(c, starred ? "liked" : "heart", w * .72f, cy, h * .48f, starred ? 0xffff4554 : WHITE);
                } else {
                    icon(c, starred ? "liked" : "heart", w / 2f, cy, Math.min(w, h) * .54f,
                            starred ? 0xffff4554 : WHITE);
                }
            }
        } : null;
        if (fav != null) {
            fav.setFocusable(false);
            fav.setSoundEffectsEnabled(false);
            Motion.pressable(fav, .91f);
            fav.setBackground(ui.shape(0x26ffffff, 14, 0x44ffffff));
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
            bar.addView(fav, ui.dp(m.controls.pad ? 72 : 48), ui.dp(48));
            updateFav();
        }
        addView(bar, -1, -2);
        summary = game ? new Summary(owner) : null;
        if (summary != null)
            addView(summary, -1, -2);
        parent.removeView(list);
        original.setVisibility(GONE);
        list.setSelector(android.R.color.transparent);
        list.setDivider(null);
        list.setPadding(0, ui.dp(game ? 12 : 16), 0, ui.dp(18));
        list.setClipToPadding(false);
        list.setVerticalFadingEdgeEnabled(false);
        list.setSoundEffectsEnabled(false);
        detail = game ? new StoreDetail(owner) : null;
        if (detail != null)
            list.addFooterView(detail, null, false);
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> v) {}
            public void onItemSelected(AdapterView<?> v, View child, int i, long id) {
                if (m.current == dialog && i >= 0 && m.nav.page != null)
                    m.nav.page.row = m.option = i;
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
                if (game)
                    return;
                boolean partial = view.getChildAt(count - 1).getBottom() > view.getHeight();
                boolean further = start + count < total || partial;
                boolean moved = start > 0 || view.getChildAt(0).getTop() < 0;
                int next = further ? Math.min(total - 1, start + Math.max(1, count - (partial ? 1 : 0)))
                        : moved ? 0 : -1;
                if (next == nextPage)
                    return;
                nextPage = next;
                // onScroll can fire inside the list's first layout, after the thumb bar has
                // measured its children. Apply changes on the next UI turn for real tap bounds.
                more.post(() -> {
                    if (dialog != m.current || nextPage != next)
                        return;
                    more.setText(next == 0 ? "↑  Begin" : "↓  Meer");
                    more.setVisibility(next < 0 ? GONE : VISIBLE);
                    more.requestLayout();
                });
            }
        });
        addView(list, new LayoutParams(-1, 0, 1));
        thumb = ui.line(false);
        thumb.setPadding(0, ui.dp(10), 0, ui.dp(10));
        thumb.setVisibility(GONE);
        addView(thumb, -1, ui.dp(68));
        content.addView(this, -1, -1);
        Motion.noFocusHighlight(this);
        Window window = d.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setLayout(-1, -1);
        Main.fullscreen(window);
        colors();
        reselect(selected, m.nav.restoring != null || (m.nav.page != null && m.nav.page.hasScroll));
    }
    void updateFav() {
        if (fav == null || m.currentGame == null)
            return;
        Game keyGame = m.store != null ? m.store.base : m.currentGame;
        boolean starred = m.stars.contains(keyGame.key());
        fav.setContentDescription(starred ? "Verwijder uit favorieten" : "Bewaar als favoriet");
        fav.invalidate();
    }
    void profile() {
        desk = 0;
        if (fav != null && fav.getLayoutParams() != null) {
            int wantW = ui.dp(m.controls.pad ? 72 : 48);
            if (fav.getLayoutParams().width != wantW) {
                fav.getLayoutParams().width = wantW;
                fav.requestLayout();
            }
            fav.invalidate();
        }
        requestApplyInsets();
        requestLayout();
        if (detail != null)
            detail.bind();
        BaseAdapter base = unwrap(list);
        if (base != null)
            base.notifyDataSetChanged();
    }
    void positionActions(boolean handheld, int width) {
        phone = handheld;
        LinearLayout owner = (LinearLayout) back.getParent();
        if (owner != null)
            owner.removeView(back);
        if (more.getParent() instanceof ViewGroup)
            ((ViewGroup) more.getParent()).removeView(more);
        thumb.setVisibility(phone ? VISIBLE : GONE);
        String action = dialog.getButton(-2).getText().toString();
        int buttonHeight = ui.dp(48);
        trail.setPadding(ui.dp(phone ? 4 : 17), 0, 0, 0);
        if (phone) {
            thumb.getLayoutParams().width = width;
            thumb.addView(back, new LayoutParams(0, buttonHeight, 1));
            if (!game) {
                LayoutParams params = new LayoutParams(ui.dp(108), buttonHeight);
                params.leftMargin = ui.dp(9);
                thumb.addView(more, params);
            } else {
                more.setVisibility(GONE);
            }
            if (!m.controls.pad && "Terug".equals(action) && m.nav.page != null && m.nav.page.parent == null)
                action = "Terug naar de winkel";
        } else {
            bar.addView(back, 0, new LayoutParams(ui.dp(action.length() > 5 ? 119 : 100), buttonHeight));
            if (!game) {
                LayoutParams moreLp = new LayoutParams(ui.dp(88), buttonHeight);
                moreLp.leftMargin = ui.dp(8);
                bar.addView(more, moreLp);
            } else {
                more.setVisibility(GONE);
            }
        }
        back.setText((m.controls.pad ? "B   " : "‹   ") + action);
        back.setContentDescription(action);
        if (phone) {
            back.setTextColor(ink);
            back.setBackground(ui.choices(false));
        } else {
            back.setTextColor(WHITE);
            back.setBackground(ui.shape(0x26ffffff, 14, 0x44ffffff));
        }
        more.setTextColor(phone ? tint : WHITE);
        more.setBackground(phone ? ui.shape(surface, 14, border) : ui.shape(0x26ffffff, 14, 0x44ffffff));
    }
    void colors() {
        path.setTextColor(0xddffffff);
        more.setTextColor(phone ? tint : WHITE);
        more.setBackground(phone ? ui.shape(surface, 14, border) : ui.shape(0x26ffffff, 14, 0x44ffffff));
        title.setTextColor(WHITE);
        if (phone) {
            back.setTextColor(ink);
            back.setBackground(ui.choices(false));
        } else {
            back.setTextColor(WHITE);
            back.setBackground(ui.shape(0x26ffffff, 14, 0x44ffffff));
        }
        if (fav != null) {
            fav.setBackground(ui.shape(0x26ffffff, 14, 0x44ffffff));
            updateFav();
        }
        BaseAdapter base = unwrap(list);
        if (base != null)
            base.notifyDataSetChanged();
        if (summary != null)
            summary.invalidate();
        if (detail != null) {
            detail.resetSignature();
            detail.bind();
        }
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
                if (m.controls.pad && !list.hasFocus())
                    list.requestFocusFromTouch();
                list.setSelectionFromTop(savedPos, savedOffset);
                // Re-apply once after StoreDetail footer finishes measuring if returning to a scrolled game page
                if (detail != null) {
                    list.post(() -> {
                        if (m.current == dialog && dialog.isShowing() && savedPos < list.getCount())
                            list.setSelectionFromTop(savedPos, savedOffset);
                    });
                }
                return;
            }
            if (restoreListY && at < list.getCount() && list.getAdapter().isEnabled(at)) {
                if (list.requestFocusFromTouch())
                    list.setSelectionFromTop(at, savedListY);
                else
                    Sheets.selectRow(list, at);
                return;
            }
            // Reparenting leaves ListView's old selected index intact even when focus has moved to
            // the dialog's back button. Restore the visible highlight, not only the numeric index.
            if (at >= 0 && at < list.getCount()
                    && list.getAdapter().isEnabled(at) && (!list.hasFocus()
                            || list.getSelectedItemPosition() < 0 || list.getSelectedView() == null))
                Sheets.selectRow(list, at);
        });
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
    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws) - getPaddingLeft() - getPaddingRight();
        int h = MeasureSpec.getSize(hs) - getPaddingTop() - getPaddingBottom();
        compact = w < ui.dp(560);
        small = h < ui.dp(440);
        int pad = compact ? ui.dp(14) : small ? ui.dp(23) : Math.min(w / 13, ui.dp(62));
        int width = Math.min(w - 2 * pad, ui.dp(960));
        boolean handheld = h > w * 1.04f && h > ui.dp(510);
        int head = ui.dp(game ? small || handheld ? 52 : 60 : small ? 62 : handheld ? 60 : 70);
        int tail = ui.dp(handheld ? 68 : small ? 9 : 16);
        int story = game ? (handheld ? Math.min(ui.dp(172), (h - head - tail) * 28 / 100)
                : Math.min(ui.dp(168), (h - head - tail) * 34 / 100)) : 0;
        int available = Math.max(0, h - head - story - tail - ui.dp(game ? 28 : 32));
        BaseAdapter base = unwrap(list);
        int number = Math.max(1, base == null ? list.getCount() : base.getCount());
        int space = ui.dp(small ? 6 : game ? 8 : 10);
        int min = ui.dp(small && !game ? 49 : game ? 46 : compact ? 72 : 64);
        int visible = Math.max(1, Math.min(number, (available + space) / (min + space)));
        int ideal = (available + space) / visible - space;
        int cell = Math.min(ui.dp(game ? 50 : 105), Math.max(min, ideal));
        if (desk != w || high != h || gap != space || rowHeight != cell) {
            desk = w;
            high = h;
            gap = space;
            rowHeight = cell;
            bar.getLayoutParams().width = width;
            bar.getLayoutParams().height = head;
            if (!game)
                bar.setPadding(0, ui.dp(small ? 1 : 2), 0, ui.dp(small ? 3 : 8));
            positionActions(handheld, width);
            if (!game && number > visible) {
                more.setVisibility(VISIBLE);
                more.setText(nextPage == 0 ? "↑  Begin" : "↓  Meer");
            }
            title.setTextSize(compact || small ? 21 : 26);
            path.setTextSize(game ? 15 : 13);
            if (summary != null) {
                summary.getLayoutParams().height = Math.max(ui.dp(small ? 86 : 124), story);
                summary.getLayoutParams().width = width;
            }
            LayoutParams params = (LayoutParams) list.getLayoutParams();
            params.width = width;
            params.bottomMargin = tail - (phone ? thumb.getLayoutParams().height : 0);
            list.setDividerHeight(space);
            if (base != null)
                base.notifyDataSetChanged();
        }
        super.onMeasure(ws, hs);
    }
    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        c.drawRect(0, 0, w, h, gradient(0, 0, w * .35f, h,
                night ? 0xff090c14 : 0xfff3f0e8,
                night ? 0xff0f1524 : 0xffe9e4d9));
        if (game) {
            int tone = accent(m.currentGame);
            // Match exact summary bottom boundary so scrolling list items NEVER bleed across the dark hero or Famicom stripe!
            float heroBottom = summary != null ? summary.getBottom() : bar.getBottom();
            Bitmap amb = Media.ambient(m.currentGame);
            if (amb != null) {
                c.save();
                c.clipRect(0, 0, w, heroBottom);
                RectF heroBox = new RectF(0, 0, w, heroBottom);
                c.drawBitmap(amb, null, fillCrop(amb, heroBox), bitmapPaint);
                // Atmospheric dark console-tinted scrim so white typography & cover pop
                c.drawRect(0, 0, w, heroBottom, gradient(0, 0, 0, heroBottom,
                        (0xb4 << 24) | (mix(0xff0b1020, tone, .34f) & 0x00ffffff),
                        (0xde << 24) | (mix(0xff070b16, tone, .22f) & 0x00ffffff)));
                c.restore();
            } else {
                c.drawRect(0, 0, w, heroBottom, gradient(0, 0, w, heroBottom,
                        mix(0xff111728, tone, .42f),
                        mix(0xff0a0f1c, tone, .22f)));
            }
            scanlines(c, 0, 0, w, heroBottom, Math.max(3f, ui.dp(3)), 0x12000000);
            famicomStripe(c, 0, heroBottom - ui.dp(3), w, ui.dp(3));
        } else {
            float headBottom = getPaddingTop() + bar.getHeight();
            c.drawRect(0, 0, w, headBottom, gradient(0, 0, w, headBottom,
                    night ? 0xff121828 : 0xffe60012,
                    night ? 0xff0d1220 : 0xffc8001d));
            scanlines(c, 0, 0, w, headBottom, Math.max(3f, ui.dp(3)), 0x16000000);
            famicomStripe(c, 0, headBottom - ui.dp(3), w, ui.dp(3));
        }
        if (phone && thumb.getVisibility() == VISIBLE && thumb.getHeight() > 0) {
            float barTop = thumb.getTop();
            c.drawRect(0, barTop, w, h, fill(surface));
            c.drawRect(0, barTop, w, barTop + ui.dp(1), fill(border));
        }
    }
    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        int w = getWidth();
        if (list != null && list.getHeight() > 0) {
            int fadeTopCol = night ? 0xff0b0f1a : 0xfff0ece3;
            int fadeBotCol = night ? 0xff0e1422 : 0xffebe6dc;
            if (list.canScrollVertically(-1)) {
                Motion.drawEdgeFade(c, 0, list.getTop(), w, ui.dp(18), fadeTopCol, true, .92f);
                Motion.drawEdgeShadow(c, 0, list.getTop(), w, ui.dp(7), true, .70f, night);
            }
            if (phone && thumb.getVisibility() == VISIBLE && list.canScrollVertically(1)) {
                Motion.drawEdgeFade(c, 0, thumb.getTop() - ui.dp(20), w, ui.dp(20), fadeBotCol, false, .94f);
                Motion.drawEdgeShadow(c, 0, thumb.getTop() - ui.dp(8), w, ui.dp(8), false, .75f, night);
            }
        }
    }
    // The A badge follows the actual native ListView selection, never an inferred first action.
    final class Cue extends View {
        Cue() {
            super(m);
        }
        protected void onDraw(Canvas c) {
            float x = getWidth() / 2f, y = getHeight() / 2f;
            if (isSelected()) {
                c.drawCircle(x, y, x, fill(SEA));
                text(c, "A", x, y - .5f, x * .88f, x * 1.6f, WHITE, pixel, true);
            } else
                icon(c, "next", x, y, x * 1.3f, soft);
        }
    }
    static final class RowHolder {
        final LinearLayout root;
        final Remote.ChoiceGlyph glyph;
        final TextView name, detail, state, chev;
        final Cue cue;
        boolean dark;
        RowHolder(LinearLayout r, Remote.ChoiceGlyph g, TextView n, TextView d, TextView s, Cue q, TextView c,
                boolean isDark) {
            root = r;
            glyph = g;
            name = n;
            detail = d;
            state = s;
            cue = q;
            chev = c;
            dark = isDark;
        }
    }
    private StateListDrawable rowSelector() {
        StateListDrawable style = new StateListDrawable();
        int hover = night ? 0xff2b161c : 0xfffde8ea;
        style.addState(new int[] {android.R.attr.state_pressed}, ui.shape(hover, 14, tint));
        style.addState(new int[] {android.R.attr.state_selected}, ui.shape(hover, 14, SEA));
        style.addState(new int[0], ui.shape(surface, 14, border));
        return style;
    }
    View row(int i, String label, boolean enabled, View recycled) {
        String[] parts = label.split("\n", 2);
        String action = parts[0].replace("＋   ", "").replace("★   ", "").replace("☆   ", "");
        boolean primary = game && i == 0;
        BackgroundRunner.Active bgAct = BackgroundRunner.active;
        Transfer.Task t = Transfer.current;
        boolean bgMatch = bgAct != null && m.store != null && m.store.base.key().equals(bgAct.entry.key);
        boolean progress = primary && m.store != null && m.store.assigned()
                && (t != null || bgMatch);
        boolean isDownload = primary && ("Download".equals(action) || "Inloggen & Download".equals(action)
                || "In wachtrij zetten".equals(action) || "Probeer opnieuw".equals(action));
        boolean isSaved = primary && "Opgeslagen".equals(action);

        if (progress) {
            LinearLayout card = ui.line(true);
            card.setBackground(ui.shape(surface, 14, SEA));
            card.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
            LinearLayout top = ui.line(false);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(ui.new Glyph("Download", null), ui.dp(36), ui.dp(36));
            LinearLayout copy = ui.line(true);
            copy.setPadding(ui.dp(12), 0, ui.dp(8), 0);
            String liveSum = bgMatch ? bgAct.summary() : t.summaryLine();
            String liveFile = bgMatch
                    ? (!bgAct.fileName.isEmpty() ? bgAct.fileName : bgAct.entry.title)
                    : t.file.name;
            int livePct = bgMatch ? bgAct.progress : t.progress;
            boolean liveIndet = bgMatch && bgAct.indeterminate();
            TextView liveTitle = ui.label(liveSum, black, 15, ink);
            liveTitle.setSingleLine(true);
            liveTitle.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(liveTitle, -1, -2);
            TextView liveSub = ui.label(liveFile, body, 12, soft);
            liveSub.setSingleLine(true);
            liveSub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            liveSub.setPadding(0, ui.dp(2), 0, 0);
            copy.addView(liveSub, -1, -2);
            top.addView(copy, new LayoutParams(0, -2, 1));
            TextView stopPill = ui.label("Stoppen", black, 12, WHITE);
            stopPill.setGravity(Gravity.CENTER);
            stopPill.setBackground(ui.shape(SEA, 12, 0));
            stopPill.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
            top.addView(stopPill, -2, -2);
            card.addView(top, -1, -2);
            Downloads.SmoothBar barProg = new Downloads.SmoothBar(m);
            barProg.update(livePct, liveIndet);
            LayoutParams bp = new LayoutParams(-1, ui.dp(8));
            bp.topMargin = ui.dp(10);
            card.addView(barProg, bp);
            return card;
        }
        // True Play Store / Nintendo eShop full-width solid primary CTA for Download / Opgeslagen
        if (primary && (isDownload || isSaved)) {
            LinearLayout wrap = ui.line(true);
            wrap.setPadding(0, ui.dp(4), 0, ui.dp(4));
            wrap.setAlpha(enabled ? 1f : .58f);

            LinearLayout cta = new LinearLayout(m) {
                @Override
                protected void dispatchSetPressed(boolean pressed) {
                    super.dispatchSetPressed(pressed);
                    if (!Motion.enabled())
                        return;
                    animate().cancel();
                    if (pressed)
                        animate().scaleX(.97f).scaleY(.97f)
                                .setDuration(85).setInterpolator(Motion.STANDARD).start();
                    else
                        animate().scaleX(1f).scaleY(1f)
                                .setDuration(220).setInterpolator(Motion.SPRING).start();
                }
            };
            cta.setOrientation(LinearLayout.HORIZONTAL);
            cta.setDuplicateParentStateEnabled(true);
            cta.setMinimumHeight(ui.dp(54));
            cta.setGravity(Gravity.CENTER);
            cta.setPadding(ui.dp(18), ui.dp(10), ui.dp(18), ui.dp(10));
            StateListDrawable bg = new StateListDrawable();
            int baseCol = isSaved ? OK : SEA;
            int pressCol = isSaved ? 0xff0b7a55 : 0xffb31620;
            bg.addState(new int[] {android.R.attr.state_pressed}, ui.shape(pressCol, 14, 0));
            bg.addState(new int[] {android.R.attr.state_selected}, ui.shape(baseCol, 14, GOLD));
            bg.addState(new int[0], ui.shape(baseCol, 14, 0));
            cta.setBackground(bg);

            View glyph = new View(m) {
                protected void onDraw(Canvas c) {
                    icon(c, isSaved ? "check" : "download", getWidth() / 2f, getHeight() / 2f,
                            Math.min(getWidth(), getHeight()) * .9f, WHITE);
                }
            };
            cta.addView(glyph, ui.dp(24), ui.dp(24));

            TextView ctaLabel = ui.label(isSaved ? "Al in je ROM-map" : action, black, 17, WHITE);
            ctaLabel.setGravity(Gravity.CENTER);
            ctaLabel.setPadding(ui.dp(10), 0, ui.dp(6), 0);
            ctaLabel.setSingleLine(true);
            ctaLabel.setEllipsize(TextUtils.TruncateAt.END);
            cta.addView(ctaLabel, new LayoutParams(-2, -2));

            if (isDownload && m.currentGame != null && m.currentGame.bytes > 0) {
                String sz = Main.size(m.currentGame.bytes).replaceFirst("^[\\s·]+", "");
                TextView sizePill = ui.label(sz, bold, 12, WHITE);
                sizePill.setBackground(ui.shape(0x33000000, 12, 0));
                sizePill.setPadding(ui.dp(9), ui.dp(3), ui.dp(9), ui.dp(3));
                LayoutParams sp = new LayoutParams(-2, -2);
                sp.leftMargin = ui.dp(8);
                cta.addView(sizePill, sp);
            }
            if (m.controls.pad && enabled) {
                LayoutParams bp = new LayoutParams(ui.dp(26), ui.dp(26));
                bp.leftMargin = ui.dp(8);
                cta.addView(new Cue(), bp);
            }
            wrap.addView(cta, new LayoutParams(-1, -2));

            if (parts.length > 1) {
                String[] lines = parts[1].split("\n");
                String subLine = (lines.length > 1 ? lines[lines.length - 1] : lines[0])
                        .replace("   ·   ", " · ")
                        .replaceAll("(?<=\\d) (?=(?:kB|MB|GB|TB)\\b)", "\u00a0");
                TextView cap = ui.label(subLine, bold, 12, soft);
                cap.setGravity(Gravity.CENTER);
                cap.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(2));
                cap.setMaxLines(2);
                cap.setEllipsize(TextUtils.TruncateAt.END);
                wrap.addView(cap, new LayoutParams(-1, -2));
            }
            return wrap;
        }

        if (dialog == m.modeDialog && (i == 0 || i == 1)) {
            LinearLayout row = ui.line(false);
            row.setMinimumHeight(rowHeight);
            int px = ui.dp(compact || small ? 12 : 16);
            int py = ui.dp(small ? 4 : 9);
            row.setPadding(px, py, px, py);
            row.setAlpha(enabled ? 1f : .52f);
            if (DisplayChoice.bind(m, dialog, i, row, false)) {
                row.setBackground(rowSelector());
                return row;
            }
        }

        RowHolder h;
        if (recycled != null && recycled.getTag() instanceof RowHolder) {
            h = (RowHolder) recycled.getTag();
            if (h.dark != night) {
                h.dark = night;
                h.root.setBackground(rowSelector());
                h.chev.setTextColor(soft);
            }
        } else {
            LinearLayout row = ui.line(false);
            row.setBackground(rowSelector());

            Remote.ChoiceGlyph glyph = new Remote.ChoiceGlyph(m);
            row.addView(glyph, ui.dp(38), ui.dp(38));

            LinearLayout copy = ui.line(true);
            copy.setPadding(ui.dp(compact ? 11 : 14), 0, ui.dp(8), 0);
            TextView name = ui.label("", black, 17, ink);
            name.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(name, -1, -2);
            TextView detail = ui.label("", body, 13, soft);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(detail, -1, -2);
            row.addView(copy, new LayoutParams(0, -2, 1));

            TextView state = ui.label("", black, 13, WHITE);
            state.setGravity(Gravity.CENTER);
            state.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            state.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(state, -2, ui.dp(32));

            Cue cue = new Cue();
            LayoutParams bp = new LayoutParams(ui.dp(28), ui.dp(28));
            bp.leftMargin = ui.dp(6);
            row.addView(cue, bp);

            TextView chev = ui.label("›", black, 20, soft);
            row.addView(chev, ui.dp(15), -2);

            h = new RowHolder(row, glyph, name, detail, state, cue, chev, night);
            row.setTag(h);
        }

        h.root.setMinimumHeight(game && !primary ? ui.dp(46) : rowHeight);
        int px = ui.dp(compact || small ? 12 : 16);
        int py = ui.dp(game && !primary ? 7 : small ? 4 : game ? 7 : 9);
        h.root.setPadding(px, py, px, py);
        h.root.setAlpha(enabled ? 1f : .52f);

        int side = ui.dp(game && !primary ? 30 : small ? 32 : compact ? 35 : game ? 38 : 40);
        ViewGroup.LayoutParams glp = h.glyph.getLayoutParams();
        if (glp.width != side) {
            glp.width = side;
            glp.height = side;
            h.glyph.setLayoutParams(glp);
        }
        String glyphKind = Sheets.symbol(action);
        if ("grid".equals(glyphKind) && parts.length > 1) {
            String subKind = Sheets.symbol(parts[1]);
            if (!"grid".equals(subKind))
                glyphKind = subKind;
        }
        h.glyph.setKind(glyphKind);

        boolean choice = ("Zichtbare platformen".equals(m.currentTitle)
                || "Bronnen".equals(m.currentTitle)
                || "Downloadmethode".equals(m.currentTitle)
                || "Sorteren & filteren".equals(m.currentTitle))
                && (action.endsWith("   ·   Aan") || action.endsWith("   ·   Uit"));
        boolean on = choice && action.endsWith("   ·   Aan");
        String headline = choice ? action.split("   ·   ", 2)[0] : action;
        h.name.setText(headline);
        h.name.setTextColor(ink);
        h.name.setTextSize(game && !primary ? 15 : small ? 16 : compact ? 17 : 18);
        h.name.setContentDescription(choice ? action : null);
        h.name.setMaxLines(primary ? 3 : game ? 1 : 4);

        if (parts.length > 1 && (!game || primary || rowHeight >= ui.dp(46))) {
            String line = parts[1];
            if (primary)
                line = line.replace("   ·   ", " · ").replaceAll("(?<=\\d) (?=(?:kB|MB|GB|TB)\\b)", "\u00a0");
            h.detail.setText(line);
            h.detail.setTextColor(soft);
            h.detail.setTextSize(game && !primary ? 12 : small ? 13 : 14);
            h.detail.setPadding(0, ui.dp(game && !primary ? 1 : 2), 0, 0);
            h.detail.setMaxLines(primary ? 4 : game ? 1 : 4);
            h.detail.setVisibility(VISIBLE);
        } else {
            h.detail.setVisibility(GONE);
        }

        if (choice) {
            h.state.setText(on ? "Aan" : "Uit");
            h.state.setTextColor(on ? WHITE : soft);
            h.state.setBackground(ui.shape(on ? OK : button, 18, 0));
            h.state.setVisibility(VISIBLE);
        } else {
            h.state.setVisibility(GONE);
        }
        h.cue.setVisibility(m.controls.pad && enabled ? VISIBLE : GONE);
        h.chev.setVisibility(!m.controls.pad && !choice && enabled ? VISIBLE : GONE);
        return h.root;
    }
}
