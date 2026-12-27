package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.content.Context;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Tactile 1-tap horizontal console & quick-jump chip strip for portrait touch browsing. */
final class ChipBar extends Motion.FadingHScroll {
    final Main m;
    final LinearLayout strip;
    String signature = "";
    int edgePx = -1, stride, pageSize;
    boolean paged;
    void sizeFor(int px, int viewport, boolean nextButton) {
        int pad = Math.max(0, px - dp(4));
        int available = viewport - pad - (nextButton ? 0 : pad);
        int slots = Math.max(2, Math.min(9, available / dp(71)));
        int next = available / slots;
        if (edgePx != px || next != stride || nextButton != paged || pageSize != slots) {
            edgePx = px;
            stride = next;
            pageSize = slots;
            paged = nextButton;
            signature = "";
        }
    }

    ChipBar(Context c, Main owner) {
        super(c, 0, 0f);
        m = owner;
        setHorizontalScrollBarEnabled(false);
        setHorizontalFadingEdgeEnabled(false);
        setSoundEffectsEnabled(false);
        setSmoothScrollingEnabled(true);
        setClipToPadding(true);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        strip = new LinearLayout(c);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        addView(strip, new LayoutParams(-2, -1));
    }

    int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    Papier.Blad pill(int bg, int strokeCol) {
        Papier.Blad d = new Papier.Blad();
        d.setColor(bg);
        d.setCornerRadius(dp(7));
        if (strokeCol != 0)
            d.setStroke(1, strokeCol);
        return d;
    }

    void sync() {
        List<String> visible = new ArrayList<>(m.visibleActiveSystems());
        visible.sort(Comparator
                .comparingInt((String s) -> Main.CONSOLE_ORDER.contains(s) ? Main.CONSOLE_ORDER.indexOf(s) : 50)
                .thenComparing(Systems::label, String.CASE_INSENSITIVE_ORDER));
        List<String> shown = new ArrayList<>(visible);
        if (Systems.entries.containsKey(m.filter) && !shown.contains(m.filter))
            shown.add(0, m.filter);
        boolean letters = (m.browser.here() || m.sortMode == 2) && m.rows.size() > 80;
        String nextSig = T.code() + "|" + night + "|" + m.filter + "|" + m.query + "|" + letters + "|"
                + String.join(",", shown);
        if (nextSig.equals(signature))
            return;
        signature = nextSig;
        strip.removeAllViews();
        int pad = edgePx >= 0 ? Math.max(0, edgePx - dp(4)) : dp(10);
        setPadding(pad, 0, paged ? 0 : pad, 0);
        View activeView = null;

        boolean homeActive = "Alles".equals(m.filter);
        TextView all = chip("Alle", "Alle spellen", homeActive, SEA, 0, null, () -> {
            if (m.query.isEmpty())
                m.goHome();
            else
                m.changeFilter("Alles");
        });
        strip.addView(all, chipLp());
        if (homeActive)
            activeView = all;

        if (letters) {
            TextView az = chip("A–Z", "Ga naar letter", false, NAVY, 0, null, m.browser::letters);
            strip.addView(az, chipLp());
        }

        for (String code : shown) {
            boolean active = code.equals(m.filter);
            String shortLabel = shortCode(code);
            int sysCol = systemColor(code);
            TextView c = chip(shortLabel, Systems.label(code), active, sysCol, sysCol, code,
                    () -> m.browser.enter(code));
            strip.addView(c, chipLp());
            if (active)
                activeView = c;
        }

        final View target = activeView;
        if (target != null)
            post(() -> {
                if (target.getParent() == strip) {
                    int current = strip.indexOfChild(target);
                    int x = Math.max(0, current - pageSize / 2) * stride;
                    if (Motion.enabled())
                        smoothScrollTo(x, 0);
                    else
                        scrollTo(x, 0);
                }
            });
    }

    /** Page by a whole number of destinations. The row can also be swiped as usual. */
    void next() {
        int end = Math.max(0, strip.getWidth() - getWidth() + getPaddingLeft() + getPaddingRight());
        if (end <= 1 || stride <= 0)
            return;
        int offset = getScrollX();
        int dest = offset >= end - dp(2) ? 0
                : Math.min(end, (Math.round(offset / (float) stride) + pageSize) * stride);
        m.playSfx(SoundEngine.TAB);
        if (Motion.enabled())
            smoothScrollTo(dest, 0);
        else
            scrollTo(dest, 0);
    }

    LinearLayout.LayoutParams chipLp() {
        // the whole height of the bar answers to a finger; the paper itself keeps its size
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(dp(48), stride - dp(8)), -1);
        lp.setMargins(dp(4), 0, dp(4), 0);
        return lp;
    }

    TextView chip(String label, String desc, boolean active, int color, int dotColor, String sysCode,
            Runnable action) {
        TextView tv = new TextView(getContext());
        tv.setText(sysCode == null || sysCode.isEmpty() ? T.ui(label) : label);
        tv.setContentDescription(sysCode == null || sysCode.isEmpty() ? T.ui(desc) : desc);
        tv.setTypeface(active ? black : bold);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        int kant = dp(4), eind = kant;
        if (sysCode != null && tv.getPaint().measureText(label) + dp(40) <= stride) {
            tv.setCompoundDrawablesRelative(new Plank.Icoon("sys:" + sysCode, dp(20), active ? Papier.strookTekst : Papier.inkt), null, null, null);
            tv.setCompoundDrawablePadding(dp(4));
            kant = dp(4);
            eind = dp(4);
        }
        tv.setMinWidth(dp(48));
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setAutoSizeTextTypeUniformWithConfiguration(11, 14, 1, TypedValue.COMPLEX_UNIT_SP);
        tv.setTextColor(active ? Papier.strookTekst : Papier.inkt);
        tv.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {pill(active ? Papier.strook : Papier.kaart, Papier.rand)}) {
            @Override
            protected void onBoundsChange(android.graphics.Rect r) {
                int rand = Math.max(0, (r.height() - dp(36)) / 2);
                setLayerInset(0, 0, rand, 0, rand);
                super.onBoundsChange(r);
            }
        });
        // the paper brings its own margins along, so these come last
        tv.setPadding(kant, 0, eind, 0);
        tv.setFocusable(false);
        tv.setSoundEffectsEnabled(false);
        Motion.pressable(tv, .93f);
        tv.setOnClickListener(v -> {
            if (m.current == null || !m.current.isShowing()) {
                m.playSfx(SoundEngine.TAB);
                action.run();
            }
        });
        return tv;
    }
}
