package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/**
 * Companion controls on the secondary display. Only public button labels are mirrored.
 * All validation, text entry, secrets and confirmations remain in the original dialog.
 */
final class Remote extends FrameLayout {
    final AlertDialog dialog;
    final float density;
    int position;
    AdapterView.OnItemSelectedListener selection;
    int dp(int n) {
        return Math.round(n * density);
    }
    Remote(Context context, AlertDialog d) {
        super(context);
        dialog = d;
        density = context.getResources().getDisplayMetrics().density;
        setClickable(true);
        setBackgroundColor(night ? 0xaf040918 : 0x8831425a);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(15), dp(14), dp(14));
        box.setBackground(round(panel, 32));
        box.setElevation(dp(8));
        int max = context.getResources().getDisplayMetrics().widthPixels - dp(24);
        addView(box, new LayoutParams(Math.min(dp(490), max), -2, Gravity.CENTER));
        ListView list = d.getListView();
        TextView header =
                label(list == null ? "Bekijk het andere scherm" : "Kies op het andere scherm", ink, 18);
        box.addView(header, -1, dp(34));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        if (list != null && list.getCount() > 0) {
            // Keep the presentation's window focused across a touch-to-pad transition.
            // It forwards keys to the real dialog. Its buttons remain touch controls.
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setFocusableInTouchMode(true);
            requestFocus();
            String[] options = new String[list.getCount()];
            for (int i = 0; i < options.length; i++)
                options[i] = list.getAdapter()
                                     .getItem(i)
                                     .toString()
                                     .split("\n", 2)[0]
                                     .replace("＋   ", "")
                                     .replace("☆   ", "")
                                     .replace("★   ", "");
            TextView selected = label("", ink, 19);
            selected.setMaxLines(2);
            selected.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout arrows = new LinearLayout(context);
            arrows.setGravity(Gravity.CENTER);
            box.addView(arrows, -1, dp(80));
            Runnable update = () -> {
                header.setText("Optie " + (position + 1) + " van " + options.length);
                selected.setText(options[position]);
            };
            for (int step : new int[] {-1, 1}) {
                if (step == 1)
                    arrows.addView(selected, new LinearLayout.LayoutParams(0, -2, 1));
                TextView arrow = label(step < 0 ? "▲" : "▼", SEA, 19);
                arrow.setContentDescription(step < 0 ? "Vorige optie" : "Volgende optie");
                arrow.setBackground(round(0xffd3f7ef, 26));
                arrows.addView(arrow, dp(52), dp(52));
                arrow.setOnClickListener(v -> {
                    position = Math.floorMod(position + step, options.length);
                    Sheets.selectRow(list, position);
                    update.run();
                });
            }
            position = Math.max(0, list.getSelectedItemPosition());
            update.run();
            selection = new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> v) {}
                public void onItemSelected(AdapterView<?> v, View child, int index, long id) {
                    if (index >= 0 && index < options.length) {
                        position = index;
                        update.run();
                    }
                }
            };
            list.setOnItemSelectedListener(selection);
        }
        box.addView(row, -1, dp(69));
        for (int id : new int[] {-3, -2, -1}) {
            Button b = d.getButton(id);
            if (b != null && b.getVisibility() == VISIBLE)
                button(row, b.getText().toString(), id == -1, () -> b.performClick());
        }
        if (list != null && list.getCount() > 0)
            button(row, "Kiezen", true,
                    ()
                            -> list.performItemClick(
                                    list.getChildAt(position - list.getFirstVisiblePosition()), position,
                                    list.getAdapter().getItemId(position)));
    }
    @Override
    protected void onDetachedFromWindow() {
        ListView list = dialog.getListView();
        if (list != null && list.getOnItemSelectedListener() == selection)
            list.setOnItemSelectedListener(null);
        super.onDetachedFromWindow();
    }
    void button(LinearLayout row, String title, boolean primary, Runnable action) {
        TextView v = label(title, primary ? WHITE : ink, 16);
        v.setMaxLines(2);
        v.setBackground(round(primary ? SEA : Scene.button, 28));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(56), 1);
        p.setMargins(dp(4), 0, dp(4), 0);
        row.addView(v, p);
        v.setOnClickListener(x -> {
            if (dialog.isShowing() && Main.live != null && Main.live.current == dialog) {
                x.setEnabled(false);
                action.run();
            }
        });
    }
    TextView label(String name, int color, int size) {
        TextView v = new TextView(getContext());
        v.setTypeface(black);
        v.setText(name);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    GradientDrawable round(int color, int radius) {
        GradientDrawable r = new GradientDrawable();
        r.setColor(color);
        r.setCornerRadius(dp(radius));
        return r;
    }
}
