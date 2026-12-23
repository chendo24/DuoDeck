package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Infinite vertically-scrolling Rij (list) shelf for Retroid Pocket Duo and landscape screens.
 * Smooth touch fling + deterministic D-pad scrolling + automatic BlueRoms pagination +
 * soft fade-into-nothing edge fades drawn by DeckView.dispatchDraw.
 */
final class ListShelf extends ListView {
    final DeckView host;
    final Main m;
    final Motion.ListGlide glide;
    List<Group> data = Collections.emptyList();
    int cellHeight, firstPos, firstOffset;
    int pendingPos = -1, pendingTop;
    boolean hasPending, bound, scrolling, loadMorePosted;
    String firstKey = "";
    final Runnable loadMoreLater;

    ListShelf(DeckView view) {
        super(view.getContext());
        host = view;
        m = view.m;
        loadMoreLater = () -> {
            loadMorePosted = false;
            if (bound && !m.shiftPending && getParent() == host && m.canLoadMoreBlue())
                m.loadMoreBlue();
        };
        setFocusable(false);
        setFocusableInTouchMode(false);
        setSelector(android.R.color.transparent);
        setDivider(null);
        setDividerHeight(0);
        setVerticalScrollBarEnabled(false);
        setVerticalFadingEdgeEnabled(false);
        setSoundEffectsEnabled(false);
        setClipToPadding(false);
        glide = new Motion.ListGlide(this, () -> {
            snapshot();
            host.invalidate();
        });
        setAdapter(adapter);
        setOnItemClickListener((parent, child, pos, id) -> {
            if (valid(pos))
                host.choose(pos);
        });
        setOnItemLongClickListener((parent, child, pos, id) -> {
            if (!valid(pos))
                return false;
            host.hold(pos);
            return true;
        });
        setOnScrollListener(new OnScrollListener() {
            int lastFadeBucket = -1;
            public void onScroll(AbsListView view, int first, int visible, int total) {
                int px = scrollOffsetPx();
                int bucket = Math.min(5, px / 12) * 2 + (canScrollDown() ? 1 : 0);
                if (bucket != lastFadeBucket) {
                    lastFadeBucket = bucket;
                    host.invalidate();
                }
                if (bound && !m.shiftPending && !loadMorePosted && total > 0
                        && first + visible >= total - 5 && m.canLoadMoreBlue()) {
                    loadMorePosted = true;
                    post(loadMoreLater);
                }
            }
            public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL)
                    glide.cancel();
                scrolling = state != SCROLL_STATE_IDLE;
                if (!scrolling) {
                    snapshot();
                    host.invalidate();
                    if (bound && !m.shiftPending && !loadMorePosted
                            && getLastVisiblePosition() >= data.size() - 5 && m.canLoadMoreBlue()) {
                        loadMorePosted = true;
                        post(loadMoreLater);
                    }
                }
            }
        });
    }

    int scrollOffsetPx() {
        if (getChildCount() == 0 || cellHeight <= 0)
            return 0;
        return Math.max(0, getFirstVisiblePosition() * cellHeight - getChildAt(0).getTop());
    }

    boolean canScrollDown() {
        if (getChildCount() == 0 || data.isEmpty())
            return false;
        if (getLastVisiblePosition() < data.size() - 1)
            return true;
        View tail = getChildAt(getChildCount() - 1);
        return tail != null && tail.getBottom() > getHeight() - 2;
    }

    boolean valid(int pos) {
        return getParent() == host && pos >= 0 && pos < data.size()
                && (m.current == null || !m.current.isShowing());
    }

    void snapshot() {
        if (getChildCount() == 0 || !bound)
            return;
        firstPos = getFirstVisiblePosition();
        firstOffset = getChildAt(0).getTop();
        firstKey = firstPos >= 0 && firstPos < data.size() ? data.get(firstPos).first().key() : "";
    }

    void attach(int leftPx, int topPx, int widthPx, int heightPx, int rowPx) {
        glide.cancel();
        removeCallbacks(loadMoreLater);
        loadMorePosted = false;
        boolean identical = data.size() == m.rows.size()
                && (data.isEmpty() || data.get(0).first().key().equals(m.rows.get(0).first().key()));
        boolean wasDetached = getParent() != host || !isAttachedToWindow();
        bound = false;
        scrolling = false;
        data = new ArrayList<>(m.rows);
        boolean sameOrigin = firstPos >= 0 && firstPos < data.size()
                && data.get(firstPos).first().key().equals(firstKey);
        int target = Math.max(0, Math.min(Math.max(0, data.size() - 1), m.index));
        int dy = Math.max(0, (heightPx - rowPx) / 3);
        if ((identical || sameOrigin) && rowPx == cellHeight
                && (target >= firstPos && target <= firstPos + Math.max(2, heightPx / Math.max(1, rowPx))
                        || identical && firstPos > 0)) {
            target = Math.min(firstPos, Math.max(0, data.size() - 1));
            dy = firstOffset;
        }
        cellHeight = Math.max(40, rowPx);
        int vPad = Math.round(14 * host.getResources().getDisplayMetrics().density);
        setPadding(0, Math.round(6 * host.getResources().getDisplayMetrics().density), 0, vPad);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(widthPx, heightPx);
        lp.leftMargin = leftPx;
        lp.topMargin = topPx;
        if (getParent() instanceof ViewGroup)
            ((ViewGroup) getParent()).removeView(this);
        host.addView(this, lp);
        // Re-binding setAdapter after detach guarantees AbsListView's DataSetObserver & mItemCount
        // never desync when switching consoles (e.g. pressing R1 from "Alle spellen" in Rij mode).
        if (wasDetached)
            setAdapter(adapter);
        else
            adapter.notifyDataSetChanged();
        setSelectionFromTop(target, dy);
        bound = true;
    }

    private void scrollToRow(int position, int y) {
        if (getChildCount() == 0 || getHeight() <= 1 || cellHeight <= 0 || data.isEmpty())
            return;
        int clamped = Math.max(0, Math.min(data.size() - 1, position));
        int targetY = clamped * cellHeight - y;
        int maxStep = Math.max(1, getHeight() / 2);
        for (int guard = 0; guard < 600; guard++) {
            int currentY = getFirstVisiblePosition() * cellHeight - getChildAt(0).getTop();
            int delta = targetY - currentY;
            if (Math.abs(delta) <= 1)
                break;
            int step = delta > 0 ? Math.min(delta, maxStep) : Math.max(delta, -maxStep);
            int bPos = getFirstVisiblePosition();
            int bTop = getChildAt(0).getTop();
            scrollListBy(step);
            if (getChildCount() == 0 || (getFirstVisiblePosition() == bPos && getChildAt(0).getTop() == bTop))
                break;
        }
        snapshot();
        host.invalidate();
    }

    @Override
    public void setSelectionFromTop(int position, int y) {
        if (getChildCount() > 0 && getHeight() > 1 && cellHeight > 0 && !isLayoutRequested()) {
            hasPending = false;
            scrollToRow(position, y);
            return;
        }
        pendingPos = Math.max(0, position);
        pendingTop = y;
        hasPending = true;
        requestLayout();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (hasPending && getChildCount() > 0 && getHeight() > 1 && cellHeight > 0) {
            hasPending = false;
            final int pPos = pendingPos, pTop = pendingTop;
            post(() -> {
                if (getParent() == host && getChildCount() > 0 && getHeight() > 1 && cellHeight > 0)
                    scrollToRow(pPos, pTop);
            });
        }
    }

    void reveal(int pos) {
        if (!valid(pos) || scrolling)
            return;
        int lookahead = Math.max(cellHeight / 2, Math.round(20 * host.getResources().getDisplayMetrics().density));
        glide.reveal(pos, lookahead);
        if (pos >= data.size() - 5 && m.canLoadMoreBlue())
            m.loadMoreBlue();
        redraw();
        host.invalidate();
    }

    void redraw() {
        for (int i = 0; i < getChildCount(); i++)
            getChildAt(i).invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        glide.cancel();
        removeCallbacks(loadMoreLater);
        loadMorePosted = false;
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
            RowView rv = convert instanceof RowView ? (RowView) convert : new RowView();
            rv.position = i;
            Game g = getItem(i).first();
            rv.setContentDescription(host.label(g));
            ViewGroup.LayoutParams lp = rv.getLayoutParams();
            if (lp instanceof AbsListView.LayoutParams) {
                if (lp.height != cellHeight) {
                    lp.height = cellHeight;
                    rv.setLayoutParams(lp);
                }
            } else {
                rv.setLayoutParams(new AbsListView.LayoutParams(-1, cellHeight));
            }
            Media.load(m, g);
            return rv;
        }
    };

    final class RowView extends View {
        int position;
        RowView() {
            super(host.getContext());
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        @Override
        protected void onDraw(Canvas c) {
            if (position < 0 || position >= data.size())
                return;
            Group group = data.get(position);
            Game g = group.first();
            c.scale(host.scale, host.scale);
            float lw = getWidth() / host.scale;
            float lh = getHeight() / host.scale;
            RectF card = new RectF(6f, 4.5f, lw - 6f, lh - 4.5f);
            boolean hot = m.focus < 0 && m.topFocus < 0 && m.index == position
                    && (m.dual() || m.controls.pad || m.controls.keys);
            listCard(c, m, g, card, hot, group.available());
            if (Motion.enabled() && (Media.alpha(g) < 255 || Media.loading(g)))
                postInvalidateOnAnimation();
        }
        @Override
        protected void dispatchSetPressed(boolean pressed) {
            if (!Motion.enabled()) {
                setAlpha(pressed ? .86f : 1f);
                return;
            }
            animate().cancel();
            if (pressed)
                animate().scaleX(.985f).scaleY(.985f).alpha(.94f)
                        .setDuration(75).setInterpolator(Motion.STANDARD).start();
            else
                animate().scaleX(1f).scaleY(1f).alpha(1f)
                        .setDuration(200).setInterpolator(Motion.SPRING).start();
        }
    }
}
