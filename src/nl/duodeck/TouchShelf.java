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
    final Motion.ListGlide glide;
    List<Group> data = Collections.emptyList();
    List<Group> sourceRef;
    int offset, columns, first, last, cellHeight, thumbVersie = -1;
    int pendingPos = -1, pendingTop;
    boolean scrolling, bound, hasPending, adjustingLayout;
    String firstKey = "";
    TouchShelf(SoloGrid grid) {
        super(grid.v.getContext());
        layout = grid;
        host = grid.v;
        m = host.m;
        setFocusable(false);
        setFocusableInTouchMode(false);
        setSoundEffectsEnabled(false);
        setSelector(android.R.color.transparent);
        setVerticalScrollBarEnabled(true);
        setStretchMode(STRETCH_COLUMN_WIDTH);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClipToPadding(false);
        setPadding(0, 0, 0, Math.round(18 * grid.v.getResources().getDisplayMetrics().density));
        setScrollBarStyle(SCROLLBARS_INSIDE_OVERLAY);
        thumbVersie = Papier.versie;
        setVerticalScrollbarThumbDrawable(new Papier.Blad(Papier.strook, 0, 0, 0));
        glide = new Motion.ListGlide(this, () -> {
            snapshot();
            randen();
        });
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
            public void onScroll(AbsListView parent, int start, int count, int total) {
                randen();
                if (count > 0)
                    nearEnd(start + count - 1);
            }
            public void onScrollStateChanged(AbsListView parent, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL)
                    glide.cancel();
                scrolling = state != SCROLL_STATE_IDLE;
                if (!scrolling) {
                    remember();
                    host.invalidate();
                    nearEnd(last);
                }
            }
        });
    }
    // FLING does not always return to IDLE at the very last row. Watch the actual viewport
    // as well and verify it once outside layout. Never page a detached or replaced shelf.
    private boolean scheduled;
    private int scheduledGeneration;
    private List<Group> scheduledRows;
    private void nearEnd(int bottom) {
        if (scheduled || !bound || adjustingLayout || hasPending || columns <= 0 || data.isEmpty()
                || bottom < data.size() - 3 * columns || m.laadMis || m.shiftPending
                || sourceRef != m.rows || !m.canLoadMoreBlue())
            return;
        scheduled = true;
        scheduledGeneration = m.generation;
        scheduledRows = sourceRef;
        postDelayed(checkEdge, scrolling ? 120 : 32);
    }

    private final Runnable checkEdge = this::pageAtEdge;
    private void pageAtEdge() {
        scheduled = false;
        List<Group> expected = scheduledRows;
        scheduledRows = null;
        if (!bound || !isAttachedToWindow() || !isShown() || !m.active || m.shiftPending
                || m.current != null && m.current.isShowing()
                || m.laadMis || scheduledGeneration != m.generation || sourceRef != expected
                || expected != m.rows || hasPending || !valid(getFirstVisiblePosition()) || !m.canLoadMoreBlue())
            return;
        int bottom = getLastVisiblePosition();
        if (bottom < data.size() - 3 * columns)
            return;
        // Avoid a cascade on an initial, very short list. A tap on the count remains possible.
        if (getFirstVisiblePosition() == 0 && scrollOffsetPx() == 0 && !canScrollDown())
            return;
        snapshot();
        m.loadMoreBlue();
    }

    private void cancelEdge() {
        removeCallbacks(checkEdge);
        scheduled = false;
        scheduledRows = null;
    }
    /** Which edges of the page had more beyond them; -1 before the first look. */
    private int randen = -1;
    /** The tiles move by themselves; the page under them only changes with the hard lines above and below. */
    private void randen() {
        int nu = (scrollOffsetPx() > 0 ? 1 : 0) + (canScrollDown() ? 2 : 0);
        if (nu != randen) {
            randen = nu;
            host.invalidate();
        }
    }
    int scrollOffsetPx() {
        if (getChildCount() == 0 || cellHeight <= 0 || columns <= 0)
            return 0;
        int firstPos = getFirstVisiblePosition();
        int top = getChildAt(0).getTop();
        return Math.max(0, (firstPos / columns) * cellHeight - top);
    }
    boolean canScrollDown() {
        if (getChildCount() == 0 || data.isEmpty())
            return false;
        int lastVis = getLastVisiblePosition();
        if (lastVis < data.size() - 1)
            return true;
        View tail = getChildAt(getChildCount() - 1);
        return tail != null && tail.getBottom() > getHeight() - 2;
    }
    boolean valid(int i) {
        return getParent() == host && host.mobile() && i >= 0 && i < data.size()
                && (m.current == null || !m.current.isShowing())
                && MediaLightbox.active == null;
    }
    void snapshot() {
        if (getChildCount() == 0 || !bound || hasPending)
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
        // a short shelf shows exactly three rows: rounding up would push the last one off the screen
        int row = layout.spacious ? (int) (layout.row * host.scale) : Math.round(layout.row * host.scale);
        boolean identical = data.size() == m.rows.size()
                && (data.isEmpty() || data.get(0).first().key().equals(m.rows.get(0).first().key()));
        boolean wasDetached = getParent() != host || !isAttachedToWindow();
        if (!wasDetached)
            snapshot();
        boolean sameOrigin = first < m.rows.size() && first >= 0
                && !firstKey.isEmpty()
                && m.rows.get(first).first().key().equals(firstKey);
        boolean sameGrid = n == columns && row == cellHeight;
        if (!wasDetached && sourceRef == m.rows && data.size() == m.rows.size() && sameGrid && !hasPending) {
            int left = Math.round(layout.edge * host.scale);
            int wPx = host.oldW - left * 2;
            int hPx = Math.round((layout.bottom - layout.top) * host.scale);
            int topPx = Math.round(layout.top * host.scale);
            ViewGroup.LayoutParams cur = getLayoutParams();
            if (!(cur instanceof FrameLayout.LayoutParams)
                    || cur.width != wPx || cur.height != hPx
                    || ((FrameLayout.LayoutParams) cur).leftMargin != left
                    || ((FrameLayout.LayoutParams) cur).topMargin != topPx) {
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(wPx, hPx);
                lp.leftMargin = left;
                lp.topMargin = topPx;
                setLayoutParams(lp);
            }
            if (layout.chipBar != null)
                layout.chipBar.sync();
            redraw();
            bound = true;
            haalIn();
            return;
        }
        if (wasDetached || !(identical || sameOrigin) || !sameGrid)
            glide.cancel();
        cancelEdge();
        bound = false;
        scrolling = false;
        sourceRef = m.rows;
        data = new ArrayList<>(m.rows);
        int clamped = Math.max(0, Math.min(Math.max(0, data.size() - 1), m.index));
        int target = Math.max(0, clamped - clamped % n - n);
        int dy = 0;
        if ((identical || sameOrigin) && sameGrid
                && (clamped >= first && clamped <= last || first > 0 || offset < 0)) {
            target = Math.min(first, Math.max(0, data.size() - 1));
            dy = offset;
        }
        columns = n;
        cellHeight = row;
        if (getNumColumns() != n)
            setNumColumns(n);
        int left = Math.round(layout.edge * host.scale);
        int wPx = host.oldW - left * 2;
        int hPx = Math.round((layout.bottom - layout.top) * host.scale);
        int topPx = Math.round(layout.top * host.scale);
        if (getParent() != host) {
            if (getParent() instanceof ViewGroup)
                ((ViewGroup) getParent()).removeView(this);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(wPx, hPx);
            lp.leftMargin = left;
            lp.topMargin = topPx;
            host.addView(this, lp);
        } else {
            ViewGroup.LayoutParams cur = getLayoutParams();
            if (!(cur instanceof FrameLayout.LayoutParams)
                    || cur.width != wPx || cur.height != hPx
                    || ((FrameLayout.LayoutParams) cur).leftMargin != left
                    || ((FrameLayout.LayoutParams) cur).topMargin != topPx) {
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(wPx, hPx);
                lp.leftMargin = left;
                lp.topMargin = topPx;
                setLayoutParams(lp);
            }
        }
        if (layout.chipBar != null)
            layout.chipBar.sync();
        if (wasDetached) {
            setAdapter(adapter);
            setSelectionFromTop(target, dy);
        } else {
            adapter.notifyDataSetChanged();
            if (hasPending || (!identical && !sameOrigin) || !sameGrid)
                setSelectionFromTop(target, dy);
        }
        bound = true;
        haalIn();
    }
    private void scrollToRow(int position, int y) {
        if (getChildCount() == 0 || getHeight() <= 1 || cellHeight <= 0 || columns <= 0 || data.isEmpty())
            return;
        int clamped = Math.max(0, Math.min(data.size() - 1, position));
        int targetRow = clamped - clamped % columns;
        if (Math.abs(targetRow - getFirstVisiblePosition()) > columns * 8) {
            setSelection(targetRow);
            if (y != 0) {
                final int ny = y;
                post(() -> {
                    if (getParent() == host && getChildCount() > 0 && getFirstVisiblePosition() == targetRow)
                        scrollListBy(-ny);
                });
            }
            return;
        }
        int targetY = (targetRow / columns) * cellHeight - y;
        int maxStep = Math.max(1, getHeight() / 2);
        for (int guard = 0; guard < 500; guard++) {
            int currentY = (getFirstVisiblePosition() / columns) * cellHeight - getChildAt(0).getTop();
            int delta = targetY - currentY;
            if (delta == 0)
                break;
            int step = delta > 0 ? Math.min(delta, maxStep) : Math.max(delta, -maxStep);
            int beforePos = getFirstVisiblePosition();
            int beforeTop = getChildAt(0).getTop();
            scrollListBy(step);
            if (getChildCount() == 0
                    || getFirstVisiblePosition() == beforePos && getChildAt(0).getTop() == beforeTop) {
                // Fallback to native GridView.setSelection if scrollListBy was blocked by Android's layout pass
                if (getFirstVisiblePosition() != targetRow) {
                    setSelection(targetRow);
                    if (y != 0) {
                        final int ny = y;
                        post(() -> {
                            if (getParent() == host && getChildCount() > 0 && getFirstVisiblePosition() == targetRow)
                                scrollListBy(-ny);
                        });
                    }
                }
                break;
            }
        }
    }
    @Override
    public void setSelectionFromTop(int position, int y) {
        glide.cancel();
        if (getChildCount() > 0 && getHeight() > 1 && cellHeight > 0 && columns > 0 && !isLayoutRequested()) {
            hasPending = false;
            scrollToRow(position, y);
            return;
        }
        int clamped = Math.max(0, Math.min(Math.max(0, data.size() - 1), position));
        pendingPos = columns > 0 ? clamped - clamped % columns : clamped;
        pendingTop = y;
        hasPending = true;
        if (!data.isEmpty())
            setSelection(pendingPos);
        requestLayout();
    }
    /** A place was asked for; the next layout goes there. */
    private boolean gevraagd;
    @Override
    public void setSelection(int position) {
        gevraagd = true;
        super.setSelection(position);
    }
    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        // with a controller Android lays the grid out around the last place asked for, however far he scrolled since
        int plek = -1, boven = 0;
        if (bound && !gevraagd && !hasPending && !isInTouchMode() && getChildCount() > 0
                && getFirstVisiblePosition() < data.size()) {
            plek = getFirstVisiblePosition();
            boven = getChildAt(0).getTop();
            super.setSelection(plek);
        }
        gevraagd = false;
        super.onLayout(changed, l, t, r, b);
        if (plek >= 0 && !adjustingLayout && getChildCount() > 0) {
            adjustingLayout = true;
            try {
                scrollToRow(plek, boven);
            } finally {
                adjustingLayout = false;
            }
        }
        if (hasPending && !adjustingLayout && getChildCount() > 0 && getHeight() > 1 && cellHeight > 0 && columns > 0) {
            hasPending = false;
            adjustingLayout = true;
            try {
                scrollToRow(pendingPos, pendingTop);
            } finally {
                adjustingLayout = false;
            }
        }
        nearEnd(getLastVisiblePosition());
    }
    /** A choice made in a window: the shelf follows as soon as that window is gone. */
    private boolean tegoed;
    private void haalIn() {
        if (!tegoed || !valid(m.index))
            return;
        tegoed = false;
        if (getChildCount() == 0 || m.index < getFirstVisiblePosition() || m.index >= getLastVisiblePosition())
            setSelectionFromTop(m.index, 0);
    }
    void reveal(int pos) {
        tegoed = m.current != null && m.current.isShowing();
        if (!valid(pos) || scrolling)
            return;
        glide.reveal(pos, Math.round(24 * host.getResources().getDisplayMetrics().density));
    }
    void relabel() {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v instanceof Tile) {
                int position = ((Tile) v).position;
                if (position >= 0 && position < data.size())
                    v.setContentDescription(host.label(data.get(position).first()));
            }
        }
    }
    void redraw() {
        if (thumbVersie != Papier.versie) {
            thumbVersie = Papier.versie;
            setVerticalScrollbarThumbDrawable(new Papier.Blad(Papier.strook, 0, 0, 0));
        }
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).invalidate();
        // A running search may acquire enough matches for another page while the finger is still.
        if (m.archiveFlow != null && m.archiveFlow.more())
            nearEnd(getLastVisiblePosition());
    }
    protected void onDetachedFromWindow() {
        cancelEdge();
        glide.cancel();
        snapshot();
        bound = false;
        hasPending = false;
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
            tile.animate().cancel();
            tile.setScaleX(1f);
            tile.setScaleY(1f);
            tile.setAlpha(1f);
            tile.position = i;
            Game g = getItem(i).first();
            tile.setContentDescription(host.label(g));
            ViewGroup.LayoutParams lp = tile.getLayoutParams();
            if (lp instanceof GridView.LayoutParams) {
                if (lp.height != cellHeight) {
                    lp.height = cellHeight;
                    tile.setLayoutParams(lp);
                }
            } else {
                tile.setLayoutParams(new GridView.LayoutParams(-1, cellHeight));
            }
            Media.load(m, g);
            tile.invalidate();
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
            Game g = group.first();
            c.scale(host.scale, host.scale);
            host.needsFrame = false;
            layout.card(c, g, getWidth() / host.scale, getHeight() / host.scale,
                    m.controls.keys && m.focus < 0 && m.topFocus < 0 && m.index == position,
                    group.available());
            // needsFrame: this tile still waits for its turn to make a cover of its own
            if (Motion.enabled() && (host.needsFrame || Media.alpha(g) < 255))
                postInvalidateOnAnimation();
            else if (Media.loading(g) && !host.stil())
                Motion.straks(this, 60);
        }
        @Override
        protected void dispatchSetPressed(boolean pressed) {
            if (!Motion.enabled()) {
                setAlpha(pressed ? .84f : 1f);
                return;
            }
            animate().cancel();
            if (pressed)
                animate().scaleX(.965f).scaleY(.965f).alpha(.93f)
                        .setDuration(85).setInterpolator(Motion.STANDARD).start();
            else
                animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .setDuration(220).setInterpolator(Motion.SPRING).start();
        }
    }
}
