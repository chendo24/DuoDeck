package nl.duodeck;
import static nl.duodeck.Catalog.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** A virtualised, flingable portrait shelf. Only the visible games need views or image requests. */
final class TouchShelf extends GridView {
    final SoloGrid layout;
    final DeckView host;
    final Main m;
    List<Group> data = Collections.emptyList();
    int offset, columns, first, last, cellHeight;
    boolean scrolling, bound;
    String firstKey = "";
    TouchShelf(SoloGrid grid) {
        super(grid.v.getContext());
        layout = grid;
        host = grid.v;
        m = host.m;
        setFocusable(false);
        setFocusableInTouchMode(false);
        setSelector(android.R.color.transparent);
        setVerticalScrollBarEnabled(true);
        setStretchMode(STRETCH_COLUMN_WIDTH);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClipToPadding(false);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        setScrollBarStyle(SCROLLBARS_INSIDE_OVERLAY);
        setAdapter(adapter);
        setOnItemClickListener((v, child, i, id) -> {
            if (valid(i))
                host.choose(i);
        });
        setOnItemLongClickListener((v, child, i, id) -> {
            if (!valid(i))
                return false;
            host.hold(i);
            return true;
        });
        setOnScrollListener(new OnScrollListener() {
            public void onScroll(AbsListView parent, int start, int count, int total) {}
            public void onScrollStateChanged(AbsListView parent, int state) {
                scrolling = state != SCROLL_STATE_IDLE;
                if (!scrolling) {
                    remember();
                    if (last >= data.size() - columns * 2 && m.canLoadMoreBlue())
                        m.loadMoreBlue();
                }
            }
        });
    }
    boolean valid(int i) {
        return getParent() == host && host.mobile() && data == m.rows && i >= 0 && i < data.size()
                && (m.current == null || !m.current.isShowing());
    }
    void snapshot() {
        if (getChildCount() == 0 || !bound)
            return;
        first = getFirstVisiblePosition();
        last = getLastVisiblePosition();
        offset = getChildAt(0).getTop();
        firstKey = first >= 0 && first < data.size() ? data.get(first).first().key() : "";
    }
    void remember() {
        snapshot();
        if (!valid(first))
            return;
        int full = Math.min(last, first + (offset < -cellHeight * .35f ? columns : 0));
        if (m.index < full || m.index > last || getChildAt(m.index - first) != null
                && getChildAt(m.index - first).getTop() > getHeight() - cellHeight * .35f)
            m.pick(full, false);
    }
    void attach() {
        int n = host.cols;
        int row = Math.round(layout.row * host.scale);
        boolean identical = data == m.rows;
        bound = false;
        scrolling = false;
        data = m.rows;
        boolean sameOrigin = first < data.size() && first >= 0 && data.get(first).first().key().equals(firstKey);
        int target = Math.max(0, m.index - m.index % n - n);
        int dy = 0;
        if ((identical || sameOrigin) && n == columns && row == cellHeight && m.index >= first && m.index <= last) {
            target = first;
            dy = offset;
        }
        columns = n;
        cellHeight = row;
        setNumColumns(n);
        int left = Math.round(layout.edge * host.scale);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(host.oldW - left * 2,
                Math.round((layout.bottom - layout.top) * host.scale));
        lp.leftMargin = left;
        lp.topMargin = Math.round(layout.top * host.scale);
        host.addView(this, lp);
        if (layout.chipBar != null)
            layout.chipBar.sync();
        adapter.notifyDataSetChanged();
        setSelectionFromTop(target, dy);
        bound = true;
    }
    void reveal(int pos) {
        if (!valid(pos) || scrolling)
            return;
        View current = getChildAt(pos - getFirstVisiblePosition());
        if (current == null || current.getTop() < 0 || current.getBottom() > getHeight())
            setSelectionFromTop(Math.max(0, pos - pos % columns - columns), 0);
    }
    void redraw() {
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).invalidate();
    }
    protected void onDetachedFromWindow() {
        snapshot();
        bound = false;
        super.onDetachedFromWindow();
    }
    final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() {
            return data.size();
        }
        public Group getItem(int i) {
            return data.get(i);
        }
        public long getItemId(int i) {
            return i;
        }
        public View getView(int i, View convert, ViewGroup parent) {
            Tile tile = convert instanceof Tile ? (Tile) convert : new Tile();
            tile.position = i;
            Game g = getItem(i).first();
            tile.setContentDescription(host.label(g));
            tile.setLayoutParams(new GridView.LayoutParams(-1, cellHeight));
            Media.load(m, g);
            return tile;
        }
    };
    final class Tile extends View {
        int position;
        Tile() {
            super(host.getContext());
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        @Override
        protected void onDraw(Canvas c) {
            if (position >= data.size())
                return;
            Group group = data.get(position);
            c.scale(host.scale, host.scale);
            layout.card(c, group.first(), getWidth() / (2 * host.scale), getHeight() / (2 * host.scale),
                    m.controls.keys && m.focus < 0 && m.index == position, group.available());
        }
        @Override
        protected void dispatchSetPressed(boolean pressed) {
            setAlpha(pressed ? .70f : 1);
        }
    }
}
