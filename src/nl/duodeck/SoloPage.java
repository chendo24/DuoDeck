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
    final boolean game;
    int desk, high, rowHeight, gap;
    boolean compact, small, phone;
    int nextPage = -1;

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
        content = container;
        original = content.getChildAt(0);
        parent = (ViewGroup) list.getParent();
        spec = list.getLayoutParams();
        index = parent.indexOfChild(list);
        game = m.currentGame != null && !"Kies bestand".equals(m.currentTitle);
        int selected = list.getSelectedItemPosition() >= 0 ? list.getSelectedItemPosition()
                : m.nav.page != null ? m.nav.page.row : m.option;
        setWillNotDraw(false);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setOnApplyWindowInsetsListener((view, insets) -> {
            Insets safe = DeckView.safe(insets, !m.controls.pad);
            setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        bar = ui.line(false);
        back = ui.label("", black, 15, ink);
        back.setBackground(ui.choices(false));
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> {
            if (m.current == d && d.isShowing())
                d.cancel();
        });
        back.setFocusable(false);
        back.setContentDescription(d.getButton(-2).getText());
        back.setText((m.controls.pad ? "B   " : "‹   ") + d.getButton(-2).getText());
        bar.addView(back, ui.dp(95), ui.dp(46));
        trail = ui.line(true);
        trail.setPadding(ui.dp(17), 0, 0, 0);
        String location = m.nav.trail(m.nav.page, game);
        if (!game && m.currentGame != null)
            location += "   ›   " + displayTitle(m.currentGame);
        path = ui.label(location, bold, game ? 16 : 13, tint);
        path.setSingleLine(true);
        path.setEllipsize(TextUtils.TruncateAt.START);
        trail.addView(path, -1, -2);
        title = ui.label(m.currentTitle, display, 26, ink);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMaxLines(2);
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
                    list.scrollListBy(Math.max(1, list.getHeight() * 4 / 5));
                    return;
                }
                if (list.getAdapter().isEnabled(target))
                    list.requestFocusFromTouch();
                list.setSelectionFromTop(target, 0);
            }
        });
        more.setFocusable(false);
        bar.addView(more, ui.dp(79), ui.dp(46));
        addView(bar, -1, -2);
        summary = game ? new Summary(owner) : null;
        if (summary != null)
            addView(summary, -1, -2);
        parent.removeView(list);
        original.setVisibility(GONE);
        list.setSelector(android.R.color.transparent);
        list.setDivider(null);
        list.setPadding(0, 0, 0, 0);
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> v) {}
            public void onItemSelected(AdapterView<?> v, View child, int i, long id) {
                if (m.current == dialog && i >= 0 && m.nav.page != null)
                    m.nav.page.row = m.option = i;
            }
        });
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            public void onScrollStateChanged(AbsListView view, int state) {}
            public void onScroll(AbsListView view, int start, int count, int total) {
                if (count < 1 || view.getHeight() == 0)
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
        thumb.setVisibility(GONE);
        addView(thumb, -1, ui.dp(68));
        content.addView(this, -1, -1);
        Window window = d.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setLayout(-1, -1);
        Main.fullscreen(window);
        colors();
        reselect(selected);
    }
    void profile() {
        desk = 0;
        requestApplyInsets();
        requestLayout();
        ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
    }
    void positionActions(boolean handheld, int width) {
        phone = handheld;
        LinearLayout owner = (LinearLayout) back.getParent();
        owner.removeView(back);
        owner.removeView(more);
        thumb.setVisibility(phone ? VISIBLE : GONE);
        String action = dialog.getButton(-2).getText().toString();
        int buttonHeight = ui.dp(48);
        trail.setPadding(ui.dp(phone ? 4 : 17), 0, 0, 0);
        if (phone) {
            thumb.getLayoutParams().width = width;
            thumb.addView(back, new LayoutParams(0, ui.dp(53), 1));
            LayoutParams params = new LayoutParams(ui.dp(103), ui.dp(53));
            params.leftMargin = ui.dp(9);
            thumb.addView(more, params);
            if (!m.controls.pad && "Terug".equals(action) && m.nav.page != null && m.nav.page.parent == null)
                action = "Terug naar de winkel";
        } else {
            bar.addView(back, 0, new LayoutParams(ui.dp(action.length() > 5 ? 119 : 91), buttonHeight));
            bar.addView(more, ui.dp(79), buttonHeight);
        }
        back.setText((m.controls.pad ? "B   " : "‹   ") + action);
        back.setContentDescription(action);
        back.setTextColor(phone ? WHITE : ink);
        back.setBackground(ui.choices(phone));
    }
    void colors() {
        path.setTextColor(tint);
        more.setTextColor(tint);
        more.setBackground(ui.shape(surface, 22, 0));
        title.setTextColor(ink);
        back.setTextColor(phone ? WHITE : ink);
        back.setBackground(ui.choices(phone));
        ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
        if (summary != null)
            summary.invalidate();
        invalidate();
    }
    void reselect(int at) {
        ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
        list.post(() -> {
            // Reparenting leaves ListView's old selected index intact even when focus has moved to
            // the dialog's back button. Restore the visible highlight, not only the numeric index.
            if (m.current == dialog && dialog.isShowing() && at >= 0 && at < list.getCount()
                    && list.getAdapter().isEnabled(at) && (!list.hasFocus()
                            || list.getSelectedItemPosition() < 0 || list.getSelectedView() == null))
                Sheets.selectRow(list, at);
        });
    }
    void release() {
        int selected = list.getSelectedItemPosition();
        list.setOnItemSelectedListener(null);
        list.setOnScrollListener(null);
        removeView(list);
        content.removeView(this);
        original.setVisibility(VISIBLE);
        parent.addView(list, index, spec);
        ui.style(dialog);
        reselect(selected >= 0 ? selected : m.option);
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
        int head = ui.dp(game ? small || handheld ? 52 : 64 : small ? 66 : 88);
        int tail = ui.dp(handheld ? 74 : small ? 9 : 16);
        int story = game ? Math.max(0, Math.min((h - head - tail) * 47 / 100,
                h - head - tail - ui.dp(small ? 166 : 218))) : 0;
        int available = Math.max(0, h - head - story - tail);
        int number = Math.max(1, list.getCount());
        int space = ui.dp(small ? 5 : game ? 6 : 8);
        int min = ui.dp(small && !game ? 49 : game ? 52 : compact ? 76 : 66);
        int visible = Math.max(1, Math.min(number, (available + space) / (min + space)));
        int ideal = (available + space) / visible - space;
        int cell = Math.min(ui.dp(game ? 89 : 105), Math.max(min, ideal));
        if (desk != w || high != h || gap != space || rowHeight != cell) {
            desk = w;
            high = h;
            gap = space;
            rowHeight = cell;
            bar.getLayoutParams().width = width;
            bar.getLayoutParams().height = head;
            positionActions(handheld, width);
            if (number > visible) {
                more.setVisibility(VISIBLE);
                more.setText(nextPage == 0 ? "↑  Begin" : "↓  Meer");
            }
            title.setTextSize(compact || small ? 21 : 26);
            path.setTextSize(game ? 16 : 13);
            if (summary != null) {
                // A ZIP adds a line, and large fonts can wrap a destination. Measure the real actions,
                // then give the heading the remaining space instead of cutting through a fourth button.
                int need = 0;
                for (int i = 0; i < Math.min(number, visible); i++) {
                    View item = list.getAdapter().getView(i, null, list);
                    item.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                    need += item.getMeasuredHeight() + (i == 0 ? 0 : space);
                }
                int flexible = Math.min(story, h - head - tail - need);
                summary.getLayoutParams().height = Math.max(Math.min(story, ui.dp(small ? 86 : 140)), flexible);
                summary.getLayoutParams().width = width;
            }
            LayoutParams params = (LayoutParams) list.getLayoutParams();
            params.width = width;
            params.bottomMargin = tail - (phone ? thumb.getLayoutParams().height : 0);
            list.setDividerHeight(space);
            ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
        }
        super.onMeasure(ws, hs);
    }
    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        int tone = game ? accent(m.currentGame) : SEA;
        c.drawRect(0, 0, w, h, gradient(0, 0, w * .5f, h,
                night ? mix(0xff0e121b, tone, .09f) : mix(0xfff5f3ee, tone, .05f),
                night ? 0xff141926 : 0xffeae7df));
        c.drawCircle(w, -h * .5f, h * 1.08f, fill(night ? 0x06ffffff : 0x45ffffff));
        c.drawCircle(w * .05f, h * 1.15f, h * .53f, fill(night ? 0x05ff4554 : 0x26ffffff));
        Paint dots = fill(night ? 0x0c9ea9bf : 0x0a1c2434);
        int gap = Math.max(ui.dp(18), 1);
        for (int y = gap / 2; y < h; y += gap)
            for (int x = gap / 2; x < w; x += gap) c.drawCircle(x, y, ui.dp(1), dots);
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
    View row(int i, String label, boolean enabled) {
        LinearLayout row = ui.line(false);
        row.setMinimumHeight(rowHeight);
        int px = ui.dp(compact || small ? 12 : 18), py = ui.dp(small ? 4 : game ? 7 : 9);
        row.setPadding(px, py, px, py);
        row.setAlpha(enabled ? 1f : .52f);
        if (DisplayChoice.bind(m, dialog, i, row, false)) {
            row.setBackground(ui.shape(surface, 18, border));
            return row;
        }
        String[] parts = label.split("\n", 2);
        String action = parts[0].replace("＋   ", "").replace("★   ", "").replace("☆   ", "");
        boolean primary = game && i == 0;
        boolean progress = primary && m.store != null && m.store.assigned() && Transfer.current != null;
        boolean isDownload = primary && ("Download".equals(action) || "Probeer opnieuw".equals(action));
        boolean isSaved = primary && "Opgeslagen".equals(action);
        StateListDrawable style = new StateListDrawable();
        int hover = night ? 0xff2b161c : 0xfffff1f2;
        int restBg = isDownload ? (night ? 0xff261419 : 0xfffff5f5)
                : isSaved ? (night ? 0xff10261e : 0xffecfdf5)
                : surface;
        int restBorder = isDownload ? SEA : isSaved ? OK : border;
        style.addState(new int[] {android.R.attr.state_pressed}, ui.shape(hover, 18, tint));
        style.addState(new int[] {android.R.attr.state_selected}, ui.shape(hover, 18, SEA));
        style.addState(new int[0], ui.shape(restBg, 18, restBorder));
        row.setBackground(style);
        String glyph = progress ? "Download" : action;
        int side = ui.dp(small ? 32 : compact ? 35 : game ? 38 : 40);
        row.addView(ui.new Glyph(glyph, null), side, side);
        LinearLayout copy = ui.line(true);
        copy.setPadding(ui.dp(compact ? 11 : 15), 0, ui.dp(8), 0);
        boolean choice = "Zichtbare platformen".equals(m.currentTitle)
                && (action.endsWith("   ·   Aan") || action.endsWith("   ·   Uit"));
        boolean on = choice && action.endsWith("   ·   Aan");
        String headline = choice ? action.split("   ·   ", 2)[0] : action;
        TextView name = ui.label(headline, black, small ? 16 : compact ? 17 : 18,
                isSaved ? OK : ink);
        if (choice)
            name.setContentDescription(action);
        name.setMaxLines(primary ? 3 : 4);
        name.setEllipsize(TextUtils.TruncateAt.END);
        boolean call = primary && !compact && !progress && parts.length > 1 && action.length() < 23;
        if (!call)
            copy.addView(name, -1, -2);
        if (parts.length > 1 && (!game || primary || rowHeight >= ui.dp(73))) {
            String line = parts[1];
            if (primary)
                line = line.replace("   ·   ", " · ").replaceAll("(?<=\\d) (?=(?:kB|MB|GB|TB)\\b)", "\u00a0");
            TextView detail = ui.label(line, call ? bold : body, small ? 13 : call ? 15 : 14,
                    call ? ink : soft);
            detail.setPadding(0, call ? 0 : ui.dp(2), 0, 0);
            detail.setMaxLines(primary ? 5 : 4);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(detail, -1, -2);
        }
        if (progress) {
            ProgressBar line = new ProgressBar(m, null, android.R.attr.progressBarStyleHorizontal);
            line.setProgressTintList(ColorStateList.valueOf(tint));
            line.setProgress(Transfer.current.progress);
            copy.addView(line, -1, ui.dp(9));
        }
        row.addView(copy, new LayoutParams(0, -2, 1));
        if (call) {
            name.setGravity(Gravity.CENTER);
            name.setTextColor(WHITE);
            name.setBackground(ui.shape(isSaved ? OK : SEA, 24, 0));
            name.setPadding(ui.dp(19), ui.dp(5), ui.dp(19), ui.dp(5));
            name.setMinHeight(ui.dp(small ? 40 : 48));
            name.setMinWidth(ui.dp(140));
            name.setMaxWidth(ui.dp(215));
            row.addView(name, -2, -2);
        } else if (isDownload && compact && !progress) {
            TextView go = ui.label("›", black, 20, WHITE);
            go.setGravity(Gravity.CENTER);
            go.setBackground(ui.shape(SEA, 16, 0));
            go.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(go, ui.dp(32), ui.dp(32));
        }
        if (choice) {
            TextView state = ui.label(on ? "Aan" : "Uit", black, 13, on ? WHITE : soft);
            state.setGravity(Gravity.CENTER);
            state.setBackground(ui.shape(on ? OK : button, 18, 0));
            state.setPadding(ui.dp(12), 0, ui.dp(12), 0);
            state.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(state, -2, ui.dp(32));
        }
        if (m.controls.pad && enabled) {
            LayoutParams badge = new LayoutParams(ui.dp(28), ui.dp(28));
            if (call || choice || (isDownload && compact && !progress))
                badge.leftMargin = ui.dp(9);
            row.addView(new Cue(), badge);
        } else if (!call && !choice && !(isDownload && compact && !progress) && enabled)
            row.addView(ui.label("›", black, 22, isSaved ? OK : soft), ui.dp(15), -2);
        return row;
    }
}
