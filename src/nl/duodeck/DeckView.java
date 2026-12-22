package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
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
    int cols = 5, lines = 3, first;
    float scale, width, height, heroW, heroH, gridX, gridY;
    float step, side, top, pad, left, dockY, dockStep, dockLeft;
    String last = "";
    final Set<String> ambiguous = new HashSet<>();
    float phase = 1;
    ValueAnimator animator;
    final String[] tools = {"search", "liked", "add", "download", "menu"};
    final String[] names = {"Zoeken", "Favorieten", "Link toevoegen", "Downloads", "Instellingen"};
    final int[] colors = {0xff478af3, 0xfffa6282, 0xff09b599, 0xff8364e5, 0xff304769};
    float downX, downY;
    boolean swiping, hasBanner;
    DeckView(Context c, Main m, boolean secondary) {
        super(c);
        this.m = m;
        this.secondary = secondary;
        setWillNotDraw(false);
        setBackgroundColor(0xffeff8fc);
        setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets a = insets.getInsets(WindowInsets.Type.displayCutout());
            setPadding(a.left, a.top, a.right, a.bottom);
            return insets;
        });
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
        post(this::rebuild);
    }
    void rebuild() {
        int w = getWidth() - getPaddingLeft() - getPaddingRight(),
            h = getHeight() - getPaddingTop() - getPaddingBottom();
        if (w <= 0 || h <= 0)
            return;
        int next = !m.dual() ? 0 : m.swapped == secondary ? 1 : 2;
        if (next == mode && w == oldW && h == oldH) {
            refresh();
            return;
        }
        oldW = w;
        oldH = h;
        mode = next;
        boolean wide = w > h * 1.25;
        gridX = mode == 0 && wide ? w * .525f : 0;
        gridY = mode == 0 && !wide ? Math.min(h * .45f, w * .62f) : 0;
        heroW = gridX > 0 ? gridX : w;
        heroH = gridY > 0 ? gridY : h;
        int cw = (int) (w - gridX), ch = (int) (h - gridY);
        scale = Math.min(cw / 480f, ch / 360f);
        width = cw / scale;
        height = ch / scale;
        float ratio = width / height;
        cols = ratio > 1.55f ? 6 : ratio > 1.14f ? 5 : 4;
        lines = ratio < .87f ? 4 : ratio > 1.73f ? 2 : 3;
        float fieldH = height - 119;
        step = Math.min((width - 30) / cols, fieldH / lines);
        side = step * .782f;
        pad = (fieldH - step * lines) * .5f;
        top = 50 + pad;
        left = (width - step * cols) / 2;
        dockY = height - 32;
        dockStep = Math.min(53, (width - 128) / tools.length);
        dockLeft = (width - dockStep * (tools.length - 1)) * .5f;
        first = page() * per();
        refresh();
    }
    void refresh() {
        if (mode < 0)
            return;
        first = page() * per();
        ambiguous.clear();
        Map<String, String> platforms = new HashMap<>();
        if (grid())
            for (Catalog.Group row : m.rows) {
                Game g = row.first();
                String title = compactName(displayTitle(g)).toLowerCase(Locale.ROOT);
                String system = platforms.put(title, g.system);
                if (system != null && !system.equals(g.system))
                    ambiguous.add(title);
            }
        buttons();
        selection(false);
    }
    void status() {
        if (grid() && hasBanner != !m.banner().isEmpty())
            buttons();
        invalidate();
    }
    void selection(boolean scroll) {
        if (mode < 0)
            return;
        if (first != page() * per()) {
            first = page() * per();
            buttons();
        }
        Media.load(m, m.game());
        if (grid())
            for (int i = first; i < Math.min(first + per(), m.rows.size()); i++)
                Media.load(m, m.rows.get(i).first());
        String key = (m.game() == null ? "_" : m.game().key()) + "_" + m.focus;
        if (!key.equals(last)) {
            last = key;
            if (animator != null)
                animator.cancel();
            animator = ValueAnimator.ofFloat(0, 1);
            animator.setDuration(190);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(v -> {
                phase = (float) v.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getTag() instanceof Integer)
                v.setSelected((int) v.getTag() == m.index && m.focus < 0);
            else if ("hero".equals(v.getTag()))
                v.setContentDescription(m.game() == null
                                ? "Open DuoDeck"
                                : m.game().title + "  " + m.game().details() + "  " + m.game().status());
        }
        invalidate();
    }
    @Override
    protected void onDetachedFromWindow() {
        if (animator != null)
            animator.cancel();
        super.onDetachedFromWindow();
    }
    View hit(float x, float y, float w, float h, String label, Runnable action) {
        View v = new View(getContext());
        v.setContentDescription(label);
        v.setFocusable(false);
        v.setOnClickListener(t -> {
            if (m.current == null || !m.current.isShowing())
                action.run();
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(w), Math.round(h));
        lp.leftMargin = Math.round(x);
        lp.topMargin = Math.round(y);
        addView(v, lp);
        return v;
    }
    View gridHit(float x, float y, float w, float h, String label, Runnable r) {
        return hit(gridX + x * scale, gridY + y * scale, w * scale, h * scale, label, r);
    }
    float startX() {
        return left + Math.max(0, cols - (m.rows.size() - first)) * step * .5f;
    }
    float startY() {
        int occupied = Math.min(lines, (m.rows.size() - first + cols - 1) / cols);
        return top + (lines - occupied) * step * .5f;
    }
    void buttons() {
        boolean opened = m.current != null && m.current.isShowing();
        boolean split = m.dual() && opened;
        boolean companion = split && secondary && mode == 2;
        if (!secondary && opened)
            Remote.sync(m, split && mode == 1);
        if (split && mode == 1 && (m.current.getListView() != null || secondary)) {
            if (!(getChildAt(0) instanceof ContextCard) || ((ContextCard) getChildAt(0)).d != m.current) {
                removeAllViews();
                addView(new ContextCard(getContext(), m), -1, -1);
            }
            return;
        }
        if (companion && getChildAt(0) instanceof Remote && ((Remote) getChildAt(0)).dialog == m.current)
            return;
        removeAllViews();
        if (companion) {
            addView(new Remote(getContext(), m.current), -1, -1);
            return;
        }
        if (mode == 0) {
            hit(0, 0, heroW, heroH, "Bekijk spel", m::open).setTag("hero");
            hit(heroW * .805f, 0, heroW * .195f, heroH * .22f, "Favoriet aan of uit", m::favorite);
            hit(heroW * .67f, heroH * .80f, heroW * .33f, heroH * .2f, "Beschikbaarheid", () -> {
                if (m.job != null)
                    m.downloads();
                else
                    m.open();
            });
        }
        if (!grid())
            return;
        gridHit(5, 2, 47, 45, "Vorig systeem", () -> m.shift(-1));
        gridHit(52, 2, 117, 45, filterName(), m::filterMenu);
        gridHit(169, 2, 45, 45, "Volgend systeem", () -> m.shift(1));
        gridHit(216, 2, width - 216, 45, "Zoekopdracht wijzigen", m::search);
        if (m.rows.isEmpty()) {
            gridHit(0, top, width, height - 119, "Bronnen of zoeken", m::emptyAction);
        }
        for (int i = first; i < Math.min(first + per(), m.rows.size()); i++) {
            final int item = i;
            Game g = m.rows.get(i).first();
            View slot = gridHit(startX() + (i - first) % cols * step, startY() + (i - first) / cols * step,
                    step, step, g.title + " · " + g.system, () -> {
                        boolean open = m.index == item && m.focus < 0;
                        m.focus = -1;
                        m.pick(item, false);
                        if (open)
                            m.open();
                    });
            slot.setTag(i);
            slot.setOnLongClickListener(v -> {
                m.focus = -1;
                m.pick(item, false);
                m.open();
                return true;
            });
        }
        for (int i = 0; i < tools.length; i++) {
            int action = i;
            gridHit(dockLeft + (i - .5f) * dockStep, dockY - 26, dockStep, 52, names[i], () -> {
                m.focus = -1;
                m.tool(action);
            });
        }
        gridHit(0, dockY - 28, dockLeft - dockStep * .5f, 56, "Vorige pagina", () -> m.pageBy(-1));
        gridHit(width - dockLeft + dockStep * .5f, dockY - 28, dockLeft - dockStep * .5f, 56,
                "Volgende pagina", () -> m.pageBy(1));
        hasBanner = !m.banner().isEmpty();
        if (hasBanner)
            gridHit(213, 0, width - 213, 45, "Status", m::statusMenu);
    }
    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!grid() || m.current != null)
            return false;
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            swiping = false;
        } else if (a == MotionEvent.ACTION_MOVE && downX >= gridX && downY >= gridY) {
            float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
            if (Math.max(dx, dy) > 9 * scale) {
                swiping = true;
                return true;
            }
        }
        return super.onInterceptTouchEvent(e);
    }
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP && swiping) {
            swiping = false;
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if (Math.max(Math.abs(dx), Math.abs(dy)) > 24 * scale)
                m.pageBy((Math.abs(dx) > Math.abs(dy) ? dx : dy) < 0 ? 1 : -1);
        }
        return true;
    }
    String filterName() {
        return m.filter.equals("Alles") ? "Alle spellen" : m.filter.equals("★") ? "Favorieten" : m.filter;
    }
    @Override
    protected void onDraw(Canvas c) {
        if (mode < 0)
            return;
        c.save();
        c.translate(getPaddingLeft(), getPaddingTop());
        if (m.dual() && m.current != null && m.current.isShowing()) {
            c.drawRect(0, 0, oldW, oldH,
                    gradient(0, 0, oldW, oldH, panel, mix(surface, 0xff13b7a3, night ? .14f : .24f)));
            c.restore();
            return;
        }
        if (mode != 2) {
            c.save();
            c.clipRect(0, 0, heroW, heroH);
            boolean slim = heroW / heroH < 1.28f;
            float s = Math.min(heroW / (slim ? 485f : 630f), heroH / 355f);
            c.scale(s, s);
            float w = heroW / s, h = heroH / s;
            Showcase.backdrop(c, m.game(), w, h, slim);
            Showcase.draw(c, m, m.game(), w, h, phase, slim);
            c.restore();
        }
        if (grid()) {
            c.translate(gridX, gridY);
            c.scale(scale, scale);
            c.clipRect(0, 0, width, height);
            paintGrid(c);
        }
        c.restore();
    }
    void paintGrid(Canvas c) {
        int a = accent(m.game());
        c.drawRect(0, 0, width, height,
                gradient(0, 0, width * .6f, height, night ? mix(0xff101825, a, .089f) : mix(WHITE, a, .095f),
                        night ? 0xff070e19 : 0xffe6f4fb));
        Paint dots = fill(night ? 0x117599ca : 0x0e2e537c);
        for (int y = 3; y < height; y += 10)
            for (int x = 5; x < width; x += 10) c.drawCircle(x, y, .76f, dots);
        Paint bubble = fill(night ? 0x06adbcff : 0x66ffffff);
        c.drawCircle(-8, height + 23, 123, bubble);
        c.drawCircle(width + 52, -50, 182, bubble);
        c.drawCircle(width - 85, height + 84, 160, fill(night ? 0x06ffffff : 0x17ffffff));
        String banner = m.banner();
        pill(c, 14, 9, 191, 31, 16, surface);
        keycap(c, "L", 32, 24.5f);
        keycap(c, "R", 187, 24.5f);
        text(c, filterName(), 109, 24, 15, 115, ink, black, true);
        if (!banner.isEmpty()) {
            boolean err = !m.errors.isEmpty() && m.job == null && m.notice.isEmpty();
            pill(c, 216, 8, width - 227, 33, 17, err ? (night ? 0xff4c3525 : 0xfffff4d7) : surface);
            icon(c, m.job == null ? "info" : "download", 233, 24, 17,
                    err ? (night ? 0xffffc471 : 0xff935126) : tint);
            text(c, banner, 248, Transfer.current == null ? 24 : 21, 12.5f, width - 270, ink, bold, false);
            if (Transfer.current != null) {
                float track = width - 278;
                pill(c, 247, 32, track, 3, 2, button);
                pill(c, 247, 32, track * Transfer.current.progress / 100f, 3, 2, tint);
            }
        } else {
            if (!m.query.isEmpty()) {
                icon(c, "search", width - 137, 24, 15, soft);
                text(c, m.query, width - 122, 24, 14, 112, ink, bold, false);
            } else {
                int total = m.rows.size();
                int pages = (total + per() - 1) / per();
                String note = total + (total == 1 ? " spel" : " spellen")
                        + (pages > 1 ? "   ·   " + (page() + 1) + " / " + pages : "");
                text(c, note, width - 92, 24, 13, 167, soft, bold, true);
            }
        }
        for (int i = first; i < Math.min(m.rows.size(), first + per()); i++) {
            int pos = i - first;
            float x = startX() + (pos % cols + .5f) * step, y = startY() + (pos / cols + .5f) * step;
            Game g = m.rows.get(i).first();
            boolean hot = m.focus < 0 && m.index == i;
            float s = side * (hot ? 1 + .047f * phase : 1);
            RectF dst = new RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2);
            float r = s * .215f;
            if (hot)
                ring(c, dst, r);
            else {
                shadow(c, dst, r, 2.4f, 0x52273b62);
                pill(c, dst.left - 1.6f, dst.top - 1.6f, s + 3.2f, s + 3.2f, r + 1.6f,
                        night ? 0xff5b6d84 : WHITE);
            }
            cover(c, g, dst, r);
            if (Media.get(g) != null && !ambiguous.isEmpty()
                    && ambiguous.contains(compactName(displayTitle(g)).toLowerCase(Locale.ROOT))) {
                float w = s * Math.min(.84f, .20f + .097f * g.system.length()), h = s * .233f;
                pill(c, dst.left + 1, dst.top + 1, w, h, h / 2, WHITE);
                pill(c, dst.left + 2, dst.top + 2, w - 2, h - 2, h / 2, NAVY);
                text(c, g.system, dst.left + 1 + w * .5f, dst.top + 1 + h * .5f, h * .63f, w - 4, WHITE,
                        black, true);
            }
            if (hot && !m.stars.contains(g.key())) {
                spark(c, dst.right + 2, dst.top + 3, 6 + phase * 2, WHITE);
                spark(c, dst.right - 6, dst.top - 5, 3.8f, 0xffffd463);
            }
            if (m.local.contains(g.key())) {
                float px = dst.right, py = dst.top + 24;
                c.drawCircle(px, py, 9, fill(WHITE));
                c.drawCircle(px, py, 7.6f, fill(SEA));
                Paint stroke = fill(WHITE);
                stroke.setStrokeWidth(1.7f);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(px - 3.1f, py, px - .8f, py + 2.6f, stroke);
                c.drawLine(px - .8f, py + 2.6f, px + 3.4f, py - 2.6f, stroke);
            }
            if (m.stars.contains(g.key())) {
                c.drawCircle(dst.right, dst.top + 3, 9, fill(WHITE));
                icon(c, "liked", dst.right, dst.top + 3, 12, 0xfff54e79);
            }
        }
        if (m.rows.isEmpty())
            empty(c);
        dock(c);
    }
    void empty(Canvas c) {
        float x = width / 2, y = height * .46f;
        boolean noSource = m.sources.isEmpty() && !m.libraryEnabled(), star = m.filter.equals("★");
        c.drawCircle(x, y - 38, 34, fill(WHITE));
        icon(c, noSource ? "folder" : star ? "liked" : "search", x, y - 38, 38, star ? 0xffea6688 : SEA);
        spark(c, x + 35, y - 65, 8, 0xffffb041);
        spark(c, x - 37, y - 22, 6, 0xff65aaf3);
        String label = m.pending > 0 ? "Even laden…"
                : noSource           ? "Je winkel begint hier"
                : star               ? "Nog geen favorieten"
                                     : "Geen spellen gevonden";
        text(c, label, x, y + 14, 22, width - 36, ink, display, true);
        text(c,
                noSource       ? "Voeg je eigen bronnen toe of kies het startpakket."
                        : star ? "Markeer een spel met Y."
                        : Systems.entries.containsKey(m.filter) && m.query.isEmpty()
                        ? "Open systeembeheer en voeg een eigen bron toe."
                        : "Probeer een andere titel of een ander systeem.",
                x, y + 39, 13, width - 30, soft, bold, true);
        pill(c, x - 68, y + 57, 136, 30, 16, SEA);
        text(c,
                noSource       ? "Bronnen kiezen"
                        : star ? "Alle spellen"
                               : "Opnieuw zoeken",
                x, y + 72, 13, 121, WHITE, black, true);
    }
    void keycap(Canvas c, String label, float x, float y) {
        pill(c, x - 11, y - 8.5f, 22, 17, 5, night ? 0xff2b3b56 : 0xffdce6ee);
        text(c, label, x, y, 11, 20, soft, black, true);
    }
    void ring(Canvas c, RectF dst, float radius) {
        float depth = 6;
        RectF frame = new RectF(dst);
        frame.inset(-depth, -depth);
        shadow(c, frame, radius + depth, 3.2f, 0x7600bd99);
        c.drawRoundRect(frame, radius + depth, radius + depth,
                gradient(dst.left, dst.top, dst.right, dst.bottom, 0xff58efa4, 0xff00b8b2));
        frame.inset(4.5f, 4.5f);
        c.drawRoundRect(frame, radius + 1.5f, radius + 1.5f, fill(WHITE));
    }
    void dock(Canvas c) {
        float y = dockY, x = dockLeft;
        float size = Math.min(34, dockStep * .68f);
        RectF box = new RectF(x - dockStep * .56f, y - 24, width - x + dockStep * .56f, y + 24);
        shadow(c, box, 24, 2.7f, 0x372d4b68);
        c.drawRoundRect(box, 24, 24, fill(surface));
        for (int i = 0; i < tools.length; i++) {
            boolean hot = m.focus == i;
            float s = size * (hot ? 1.06f : 1);
            RectF dst = new RectF(x - s / 2, y - s / 2, x + s / 2, y + s / 2);
            if (hot)
                ring(c, dst, s / 2);
            int color = night && i == 4 ? 0xff58779a : colors[i];
            c.drawCircle(x, y + 1, s / 2, fill(mix(color, NAVY, .28f)));
            c.drawCircle(
                    x, y - 1, s / 2, gradient(x, y - s / 2, x, y + s / 2, mix(color, WHITE, .14f), color));
            icon(c, tools[i], x, y - 1, s * .57f, WHITE);
            if (i == 3 && m.job != null)
                c.drawCircle(x + 12, y - 13, 5, fill(0xffffb51c));
            if (hot) {
                pill(c, x - 51, y - 48, 102, 19, 10, NAVY);
                text(c, names[i], x, y - 38, 11, 95, WHITE, bold, true);
            }
            x += dockStep;
        }
        float room = dockLeft - dockStep * .55f, leftX = room * .50f;
        int total = Math.max(1, (m.rows.size() + per() - 1) / per());
        if (room > 70) {
            keycap(c, "L2", leftX - 14, y);
            keycap(c, "R2", width - leftX + 14, y);
            icon(c, "next", width - leftX - 9, y, 15, soft);
            c.save();
            c.rotate(180, leftX + 9, y);
            icon(c, "next", leftX + 9, y, 15, soft);
            c.restore();
        } else {
            keycap(c, "L2", leftX, y);
            keycap(c, "R2", width - leftX, y);
        }
        if (m.focus < 0 && total > 1) {
            float at = width / 2 - Math.min(total, 7) * 5f + 5;
            int idx = page() - Math.max(0, Math.min(total - 7, page() - 3));
            for (int i = 0; i < Math.min(total, 7); i++, at += 10)
                c.drawCircle(at, y - 33, i == idx ? 3.2f : 2.1f, fill(i == idx ? tint : 0xff9aaec4));
        }
    }
}
