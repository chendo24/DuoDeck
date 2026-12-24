package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Two explicit targets in one setting. The saved preference is independent of panel availability. */
final class DisplayChoice {
    static boolean bind(Main m, AlertDialog d, int index, LinearLayout row, boolean companion) {
        if (m == null || d == null || d != m.modeDialog || (index != 0 && index != 1))
            return false;
        boolean viewRow = index == 1;
        Context c = row.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        boolean slim = c.getResources().getConfiguration().screenWidthDp < 565;
        boolean secondSelected = viewRow ? m.listView() : m.duoMode();
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        row.setOrientation(slim ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(c);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView label = new TextView(c);
        label.setText(viewRow ? "Weergave" : "Schermmodus");
        label.setTextColor(ink);
        label.setTypeface(black);
        label.setTextSize(slim ? 15 : 17);
        names.addView(label, -1, -2);
        if (!viewRow && !companion && secondSelected && !m.dual()) {
            TextView detail = new TextView(c);
            detail.setTypeface(body);
            detail.setTextColor(soft);
            detail.setTextSize(14);
            detail.setText("Zet je tweede scherm aan voor Duo.");
            names.addView(detail, -1, -2);
        } else if (viewRow) {
            TextView detail = new TextView(c);
            detail.setTypeface(body);
            detail.setTextColor(soft);
            detail.setTextSize(13);
            detail.setText("Past zich dynamisch aan je scherm aan.");
            names.addView(detail, -1, -2);
        }
        if (slim) {
            names.setPadding(0, 0, 0, Math.round(7 * dp));
            row.addView(names, -1, -2);
        } else
            row.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout control = new LinearLayout(c);
        GradientDrawable track = round(button, dp, 14);
        track.setStroke(Math.round(dp), border);
        control.setBackground(track);
        int gap = Math.round(4 * dp);
        control.setPadding(gap, gap, gap, gap);
        for (int i = 0; i < 2; i++) {
            boolean target = i == 1;
            TextView part = new TextView(c) {
                public void setSelected(boolean selected) {
                    // ListView propagates its focus to every child. Only the chosen segment is selected.
                    super.setSelected(target == secondSelected);
                }
            };
            part.setText(viewRow ? (target ? "Rij" : "Raster") : (target ? "Duo" : "Eén scherm"));
            part.setTextColor(target == secondSelected ? WHITE : ink);
            part.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            part.setTypeface(black);
            part.setGravity(Gravity.CENTER);
            part.setMinHeight(Math.round(48 * dp));
            part.setBackground(round(target == secondSelected ? SEA : android.graphics.Color.TRANSPARENT, dp, 11));
            part.setSelected(target == secondSelected);
            part.setStateDescription(target == secondSelected ? "Gekozen" : "Niet gekozen");
            part.setSoundEffectsEnabled(false);
            part.setOnClickListener(v -> {
                if (d == m.current && d == m.modeDialog && d.isShowing()) {
                    m.playSfx(SoundEngine.TAB);
                    if (viewRow)
                        m.setListView(target);
                    else
                        m.setDuo(target);
                }
            });
            part.setFocusable(false);
            part.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            control.addView(part, new LinearLayout.LayoutParams(0, -1, 1));
        }
        row.addView(control, slim ? -1 : Math.round((companion ? 320 : 274) * dp), -2);
        return true;
    }
    static GradientDrawable round(int color, float dp, float radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(radius * dp);
        return bg;
    }
    static boolean key(Main m, AlertDialog d, int code, KeyEvent event) {
        if (d != m.modeDialog || d != m.current
                || code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT)
            return false;
        ListView list = d.getListView();
        int pos = list.getSelectedItemPosition();
        if (!list.hasFocus() || (pos != 0 && pos != 1) || list.getSelectedView() == null)
            return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            m.playSfx(SoundEngine.TAB);
            if (pos == 1)
                m.setListView(code == KeyEvent.KEYCODE_DPAD_RIGHT);
            else
                m.setDuo(code == KeyEvent.KEYCODE_DPAD_RIGHT);
        }
        return true;
    }
}
