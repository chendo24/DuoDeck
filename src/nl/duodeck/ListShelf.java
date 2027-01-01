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
    List<Group> sourceRef;
    int cellHeight, firstPos, lastPos, firstOffset;
    boolean bound, scrolling, loadMorePosted;
    String firstKey = "";
    final Runnable loadMoreLater;

    ListShelf(DeckView view) {
        super(view.getContext());
        host = view;
        m = view.m;
        loadMoreLater = () -> {
            loadMorePosted = false;
            if (bound && !m.shiftPending && getParent() == host)
                m.haalVooruit(getLastVisiblePosition());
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
            randen();
        });
        setAdapter(adapter);
        setOnItemClickListener((parent, child, pos, id) -> {
            if (valid(pos))
                host.choose(pos);
            else if (pos == data.size() && m.canLoadMoreBlue())
                m.loadMoreBlue();
        });
        setOnItemLongClickListener((parent, child, pos, id) -> {
            if (!valid(pos))
                return false;
            host.hold(pos);
            return true;
        });
        setOnScrollListener(new OnScrollListener() {
            public void onScroll(AbsListView view, int first, int visible, int total) {
                randen();
                if (total > 0)
                    vooruit(first + visible - 1);
            }
            public void onScrollStateChanged(AbsListView view, int state) {
                if (state == SCROLL_STATE_TOUCH_SCROLL) {
                    glide.cancel();
                    m.wilVerder = false;
                }
                scrolling = state != SCROLL_STATE_IDLE;
                if (!scrolling) {
                    snapshot();
                    volg();
                    host.invalidate();
                    vooruit(getLastVisiblePosition());
                }
            }
        });
    }

    /** The next page is fetched after this scroll or layout, not in the middle of it. */
    private void vooruit(int tot) {
        if (!bound || m.shiftPending || loadMorePosted || !m.magVooruit(tot))
            return;
        loadMorePosted = true;
        post(loadMoreLater);
    }

    /** A finger moved the list: the pop-up page beside it shows a game that is still in sight. */
    private void volg() {
        if (m.controls.pad || m.dual() || !host.solo.podium() || data.isEmpty() || !valid(firstPos))
            return;
        int eerste = Math.min(lastPos, firstPos + (firstOffset < -cellHeight * .35f ? 1 : 0));
        View rij = getChildAt(m.index - firstPos);
        if (m.index < eerste || m.index > lastPos || rij != null && rij.getTop() > getHeight() - cellHeight * .5f)
            m.pick(eerste, false);
    }

    /** Which edges of the page had more beyond them; -1 before the first look. */
    private int randen = -1;
    /** The rows move by themselves; the page under them only changes with the hard lines above and below. */
    private void randen() {
        int nu = (scrollOffsetPx() > 0 ? 1 : 0) + (canScrollDown() ? 2 : 0);
        if (nu != randen) {
            randen = nu;
            host.invalidate();
        }
    }

    int scrollOffsetPx() {
        if (getChildCount() == 0 || cellHeight <= 0)
            return 0;
        return Math.max(0, getFirstVisiblePosition() * cellHeight - getChildAt(0).getTop());
    }

    @Override
    public void setSelection(int position) {
        if (glide != null && !glide.hopping)
            glide.cancel();
        gevraagd = true;
        super.setSelection(position);
    }
    @Override
    public void setSelectionFromTop(int position, int y) {
        if (glide != null && !glide.hopping)
            glide.cancel();
        gevraagd = true;
        super.setSelectionFromTop(position, y);
    }
    /** A place was asked for; the next layout goes there. */
    private boolean gevraagd;
    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        // with a controller Android lays the list out around the last place asked for, however far he scrolled since
        if (bound && !gevraagd && !isInTouchMode() && getChildCount() > 0 && getFirstVisiblePosition() < data.size())
            super.setSelectionFromTop(getFirstVisiblePosition(), getChildAt(0).getTop() - getPaddingTop());
        gevraagd = false;
        super.onLayout(changed, l, t, r, b);
    }

    boolean canScrollDown() {
        if (getChildCount() == 0 || data.isEmpty())
            return false;
        if (getLastVisiblePosition() < getCount() - 1)
            return true;
        View tail = getChildAt(getChildCount() - 1);
        return tail != null && tail.getBottom() > getHeight() - 2;
    }

    boolean valid(int pos) {
        return getParent() == host && pos >= 0 && pos < data.size()
                && (m.current == null || !m.current.isShowing())
                && MediaLightbox.current() == null;
    }

    void snapshot() {
        if (getChildCount() == 0 || !bound)
            return;
        firstPos = getFirstVisiblePosition();
        lastPos = getLastVisiblePosition();
        firstOffset = getChildAt(0).getTop();
        firstKey = firstPos >= 0 && firstPos < data.size() ? data.get(firstPos).first().key() : "";
    }

    void attach(int leftPx, int topPx, int widthPx, int heightPx, int rowPx) {
        removeCallbacks(loadMoreLater);
        loadMorePosted = false;
        boolean identical = data.size() == m.rows.size()
                && (data.isEmpty() || data.get(0).first().key().equals(m.rows.get(0).first().key()));
        boolean wasDetached = getParent() != host || !isAttachedToWindow();
        if (!wasDetached)
            snapshot();
        boolean sameOrigin = firstPos >= 0 && firstPos < m.rows.size()
                && !firstKey.isEmpty()
                && m.rows.get(firstPos).first().key().equals(firstKey);
        int nextCellH = Math.max(40, rowPx);
        boolean sameScale = nextCellH == cellHeight;
        boolean strook = m.laadtNog() || m.canLoadMoreBlue() || m.rows.size() > host.lines;
        int topPad = Math.round(6 * host.getResources().getDisplayMetrics().density);
        int vPad = Math.round(14 * host.getResources().getDisplayMetrics().density);
        if (!wasDetached && sourceRef == m.rows && data.size() == m.rows.size() && sameScale) {
            if (getPaddingTop() != topPad || getPaddingBottom() != vPad)
                setPadding(0, topPad, 0, vPad);
            ViewGroup.LayoutParams cur = getLayoutParams();
            if (!(cur instanceof FrameLayout.LayoutParams)
                    || cur.width != widthPx || cur.height != heightPx
                    || ((FrameLayout.LayoutParams) cur).leftMargin != leftPx
                    || ((FrameLayout.LayoutParams) cur).topMargin != topPx) {
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(widthPx, heightPx);
                lp.leftMargin = leftPx;
                lp.topMargin = topPx;
                setLayoutParams(lp);
            }
            if (voet != strook) {
                voet = strook;
                adapter.notifyDataSetChanged();
            }
            redraw();
            bound = true;
            haalIn();
            return;
        }
        // more games came in and another one stands in this row now: the rows themselves stay where they are
        sameOrigin |= m.vultAan && !wasDetached && sameScale && m.index >= firstPos && m.index <= lastPos && m.rows.size() > lastPos;
        if (wasDetached || !(identical || sameOrigin) || !sameScale)
            glide.cancel();
        bound = false;
        scrolling = false;
        sourceRef = m.rows;
        data = new ArrayList<>(m.rows);
        voet = strook;
        cellHeight = nextCellH;
        if (getPaddingTop() != topPad || getPaddingBottom() != vPad)
            setPadding(0, topPad, 0, vPad);
        if (getParent() != host) {
            if (getParent() instanceof ViewGroup)
                ((ViewGroup) getParent()).removeView(this);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(widthPx, heightPx);
            lp.leftMargin = leftPx;
            lp.topMargin = topPx;
            host.addView(this, lp);
        } else {
            ViewGroup.LayoutParams cur = getLayoutParams();
            if (!(cur instanceof FrameLayout.LayoutParams)
                    || cur.width != widthPx || cur.height != heightPx
                    || ((FrameLayout.LayoutParams) cur).leftMargin != leftPx
                    || ((FrameLayout.LayoutParams) cur).topMargin != topPx) {
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(widthPx, heightPx);
                lp.leftMargin = leftPx;
                lp.topMargin = topPx;
                setLayoutParams(lp);
            }
        }
        int target = Math.max(0, Math.min(Math.max(0, data.size() - 1), m.index));
        int dy = Math.max(0, (heightPx - rowPx) / 3);
        int maxVis = Math.max(lastPos, firstPos + Math.max(2, heightPx / Math.max(1, rowPx)));
        if ((identical || sameOrigin) && sameScale
                && (target >= firstPos && target <= maxVis
                        || identical && (firstPos > 0 || firstOffset != getPaddingTop()))) {
            target = Math.min(firstPos, Math.max(0, data.size() - 1));
            dy = firstOffset;
        }
        // Re-binding setAdapter after detach guarantees AbsListView's DataSetObserver & mItemCount
        // never desync; when already attached in-place, notifyDataSetChanged preserves exact pixel scroll!
        if (wasDetached) {
            setAdapter(adapter);
            setSelectionFromTop(target, dy - getPaddingTop());
        } else {
            adapter.notifyDataSetChanged();
            if (!sameOrigin && !identical) {
                firstPos = target;
                firstOffset = dy;
                firstKey = target < data.size() ? data.get(target).first().key() : "";
                setSelectionFromTop(target, Math.max(0, dy - getPaddingTop()));
            }
        }
        bound = true;
        haalIn();
    }

    /** A choice made in a window: the list follows as soon as that window is gone. */
    private boolean tegoed;
    private void haalIn() {
        if (!tegoed || !valid(m.index))
            return;
        tegoed = false;
        if (getChildCount() == 0 || m.index <= getFirstVisiblePosition() && m.index > 0 || m.index >= getLastVisiblePosition())
            setSelectionFromTop(m.index, Math.max(0, (getHeight() - cellHeight) / 3));
    }
    void reveal(int pos) {
        tegoed = m.current != null && m.current.isShowing();
        if (!valid(pos) || scrolling)
            return;
        int lookahead = Math.max(cellHeight / 2, Math.round(20 * host.getResources().getDisplayMetrics().density));
        // the last game comes with the strip under it
        glide.reveal(pos, voet && pos == data.size() - 1 ? voetHoog() + getDividerHeight() + getPaddingBottom() : lookahead);
        vooruit(pos);
    }

    void relabel() {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v instanceof RowView) {
                int position = ((RowView) v).position;
                if (position >= 0 && position < data.size())
                    v.setContentDescription(host.label(data.get(position).first()));
            }
        }
    }
    void redraw() {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            v.invalidate();
            if (v instanceof Voet)
                v.setContentDescription(T.ui(((Voet) v).tekst()));
        }
    }
    private int voetHoog() {
        return Math.round(cellHeight * .74f);
    }

    @Override
    protected void onDetachedFromWindow() {
        glide.cancel();
        removeCallbacks(loadMoreLater);
        loadMorePosted = false;
        snapshot();
        bound = false;
        super.onDetachedFromWindow();
    }

    final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() {
            return data.size() + (voet && !data.isEmpty() ? 1 : 0);
        }
        public int getViewTypeCount() {
            return 2;
        }
        public int getItemViewType(int i) {
            return i < data.size() ? 0 : 1;
        }
        public boolean areAllItemsEnabled() {
            return !voet;
        }
        public boolean isEnabled(int i) {
            return i < data.size() || m.canLoadMoreBlue();
        }
        public Group getItem(int i) {
            return i < data.size() ? data.get(i) : null;
        }
        public long getItemId(int i) {
            return i;
        }
        public View getView(int i, View convert, ViewGroup parent) {
            if (i >= data.size()) {
                Voet v = convert instanceof Voet ? (Voet) convert : new Voet();
                int hoog = voetHoog();
                if (v.getLayoutParams() == null || v.getLayoutParams().height != hoog)
                    v.setLayoutParams(new AbsListView.LayoutParams(-1, hoog));
                v.setContentDescription(T.ui(v.tekst()));
                v.invalidate();
                return v;
            }
            RowView rv = convert instanceof RowView ? (RowView) convert : new RowView();
            rv.animate().cancel();
            rv.setScaleX(1f);
            rv.setScaleY(1f);
            rv.setAlpha(1f);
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
            rv.invalidate();
            return rv;
        }
    };

    /** The strip under the last game: whether more is on its way, and otherwise that this was all of it. */
    boolean voet;
    final class Voet extends View {
        private final RectF tekenvak = new RectF();
        Voet() {
            super(host.getContext());
        }
        String tekst() {
            return m.laadtNog() ? "Nieuwe spellen halen…" : !m.canLoadMoreBlue() ? "Einde van de lijst"
                    : m.laadMis ? "Halen lukte niet · Opnieuw" : "Meer spellen halen";
        }
        @Override
        protected void onDraw(Canvas c) {
            c.scale(host.scale, host.scale);
            float w = getWidth() / host.scale, h = getHeight() / host.scale, px = Papier.px(c), cy = h / 2;
            boolean haalt = m.laadtNog(), loopt = haalt && Motion.enabled();
            String tekst = T.ui(tekst());
            if (!haalt && !m.canLoadMoreBlue()) {
                float b = Math.min(w - 60, Plank.breed(tekst, 14) + 20), l = 6 + px * 4, r = w - l;
                c.drawRect(l, cy - px / 2, w / 2 - b / 2, cy + px / 2, fill(Papier.punt));
                c.drawRect(w / 2 + b / 2, cy - px / 2, r, cy + px / 2, fill(Papier.punt));
                text(c, tekst, w / 2, cy, 14, b, Papier.inkt2, bold, true);
                return;
            }
            // the place of the next game, still empty: Dop runs where its cover comes
            RectF vak = tekenvak;
            vak.set(6, 3, w - 6, h - 3);
            Papier.kniplijn(c, vak, haalt ? Papier.accent : Papier.zacht, 0);
            float maat = 16 * px * Math.max(1, Math.round((h - 12) / (16 * px))), x = vak.left + 28;
            Dop.klein(c, haalt ? Dop.REN : Dop.RUST, loopt ? Dop.tik(Dop.STAP) : 0, x, vak.bottom - px * 2, maat, false);
            float tx = vak.left + 58, eind = vak.right - 12;
            if (haalt) {
                // blocks that fill one after the other
                int aan = loopt ? (int) (android.os.SystemClock.uptimeMillis() / 220 % 4) : 3;
                for (int i = 0; i < 3; i++) {
                    float bx = eind - (3 - i) * px * 7;
                    c.drawRect(bx, cy - px * 2, bx + px * 4, cy + px * 2, fill(i < aan ? Papier.accent : Papier.punt));
                }
                eind -= px * 21 + 8;
            } else if (m.controls.pad)
                eind -= Papier.toets(c, "▼", eind - 11, cy, 20, true) + 8;
            text(c, tekst, tx, cy, 17, eind - tx, Papier.inkt, bold, false);
            if (loopt)
                Motion.straks(this, Dop.straks(Dop.STAP));
        }
    }

    final class RowView extends View {
        private final RectF tekenvak = new RectF();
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
            RectF card = tekenvak;
            card.set(6f, 4.5f, lw - 6f, lh - 4.5f);
            boolean hot = m.focus < 0 && m.topFocus < 0 && m.index == position
                    && (m.dual() || m.controls.pad || m.controls.keys);
            listCard(c, m, g, card, hot, group.available());
            if (!hot && host.solo.podium() && m.index == position && m.focus < 0 && m.topFocus < 0) {
                // touch only: which row is open on the page beside it
                card.inset(-2, -2);
                Papier.kniplijn(c, card, Papier.inkt, 0);
            }
            if (Motion.enabled() && Media.alpha(g) < 255)
                postInvalidateOnAnimation();
            else if (Media.loading(g) && !host.stil())
                Motion.straks(this, 60);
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
