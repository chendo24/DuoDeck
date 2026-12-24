package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Tactile 1-tap horizontal console & quick-jump chip strip for portrait touch browsing. */
final class ChipBar extends Motion.FadingHScroll {
    final Main m;
    final LinearLayout strip;
    String signature = "";
    int edgePx = -1;
    void setEdgePx(int px) {
        if (edgePx != px) {
            edgePx = px;
            signature = "";
        }
    }
    private static final List<String> PRIORITY = Arrays.asList(
            "DS", "3DS", "GBA", "GBC", "GB", "NES", "SNES", "N64", "GC",
            "Wii", "WiiU", "Switch", "PS1", "PS2", "PS3", "PSP", "Vita", "DC", "Saturn", "MD");

    ChipBar(Context c, Main owner) {
        super(c, 0, 24f);
        m = owner;
        setHorizontalScrollBarEnabled(false);
        setHorizontalFadingEdgeEnabled(false);
        setSoundEffectsEnabled(false);
        setSmoothScrollingEnabled(true);
        setClipToPadding(false);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        strip = new LinearLayout(c);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        addView(strip, new LayoutParams(-2, -1));
    }

    int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    GradientDrawable pill(int bg, int strokeCol) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(14));
        if (strokeCol != 0)
            d.setStroke(dp(1.2f), strokeCol);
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
        String nextSig = night + "|" + m.filter + "|" + m.query + "|" + letters + "|"
                + String.join(",", shown);
        if (nextSig.equals(signature))
            return;
        signature = nextSig;
        strip.removeAllViews();
        int pad = edgePx >= 0 ? Math.max(0, edgePx - dp(4)) : dp(10);
        strip.setPadding(pad, 0, pad, 0);
        View activeView = null;

        boolean homeActive = "Alles".equals(m.filter) && m.query.isEmpty();
        TextView all = chip("Alle", "Alle spellen", homeActive, SEA, 0, null, m::goHome);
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

        if (visible.size() > shown.size() || visible.size() > 0) {
            TextView more = chip("Meer…", "Alle systemen", false, NAVY, 0, null, () -> m.platforms.browse(""));
            strip.addView(more, chipLp());
        }

        final View target = activeView;
        if (target != null)
            post(() -> {
                if (target.getParent() == strip) {
                    int x = Math.max(0, target.getLeft() - getWidth() / 2 + target.getWidth() / 2);
                    smoothScrollTo(x, 0);
                }
            });
    }

    LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.setMargins(dp(4), 0, dp(4), 0);
        return lp;
    }

    TextView chip(String label, String desc, boolean active, int color, int dotColor, String sysCode,
            Runnable action) {
        TextView tv = new TextView(getContext());
        tv.setText(label);
        tv.setContentDescription(desc);
        tv.setTypeface(active ? black : bold);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setPadding(dp(14), 0, dp(14), 0);
        android.graphics.drawable.Drawable lead = sysCode != null
                ? ConsoleIcons.drawable(getContext(), sysCode, dp(20)) : null;
        if (lead != null) {
            tv.setCompoundDrawablesRelative(lead, null, null, null);
            tv.setCompoundDrawablePadding(dp(6));
            tv.setPadding(dp(10), 0, dp(13), 0);
        } else if (!active && dotColor != 0) {
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(dotColor);
            dot.setSize(dp(8), dp(8));
            tv.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);
            tv.setCompoundDrawablePadding(dp(7));
            tv.setPadding(dp(12), 0, dp(14), 0);
        }
        tv.setMinWidth(dp(56));
        tv.setTextColor(active ? WHITE : ink);
        tv.setBackground(pill(active ? color : surface, active ? 0 : border));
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
