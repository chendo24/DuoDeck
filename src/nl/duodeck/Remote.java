package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/**
 * Lower screen controls. The original framework dialog owns focus and validation,
 * and becomes visible in place when the secondary display disconnects.
 */
final class Remote extends FrameLayout {
    final AlertDialog dialog;
    final float density;
    int position;
    AdapterView.OnItemSelectedListener selection;
    ListView choices;
    BaseAdapter adapter;
    ViewTreeObserver.OnGlobalFocusChangeListener listener;
    final java.util.Map<Button, TextView> buttons = new java.util.HashMap<>();
    static void sync(Main m, boolean upper) {
        AlertDialog d = m.current;
        Window w = d.getWindow();
        boolean hide = upper && d.getListView() != null;
        WindowManager.LayoutParams p = w.getAttributes();
        w.getDecorView().setAlpha(hide ? 0 : 1);
        p.dimAmount = upper ? 0 : .43f;
        if (hide)
            p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else
            p.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        w.setAttributes(p);
        if (d.getListView() == null) {
            for (int i = -3; i < 0; i++) {
                Button b = d.getButton(i);
                if (b != null && b.getVisibility() == VISIBLE) {
                    b.setAlpha(upper ? 0 : 1);
                    b.setOnTouchListener(upper ? (v, e) -> true : null);
                }
            }
        }
    }
    int dp(int n) {
        return Math.round(n * density);
    }
    Remote(Context context, AlertDialog d) {
        super(context);
        dialog = d;
        density = context.getResources().getDisplayMetrics().density;
        setClickable(true);
        setBackgroundColor(night ? 0xff0a1525 : 0xffe6f4fb);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(12));
        box.setBackground(round(panel, 32));
        LayoutParams layout = new LayoutParams(-1, d.getListView() == null ? dp(246) : -1, Gravity.CENTER);
        layout.setMargins(dp(24), dp(20), dp(24), dp(20));
        addView(box, layout);
        ListView list = d.getListView();
        TextView header = label("", ink, 19);
        box.addView(header, -1, dp(38));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        if (list != null && list.getCount() > 0) {
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setFocusableInTouchMode(true);
            requestFocus();
            position = Math.max(0, list.getSelectedItemPosition());
            header.setText(counter(position, list.getCount()));
            choices = new ListView(context);
            choices.setDivider(null);
            choices.setDividerHeight(dp(4));
            choices.post(() -> {
                if (adapter != null)
                    adapter.notifyDataSetChanged();
            });
            choices.setSelector(android.R.color.transparent);
            adapter = new BaseAdapter() {
                public int getCount() {
                    return list.getCount();
                }
                public long getItemId(int i) {
                    return i;
                }
                public Object getItem(int i) {
                    return list.getItemAtPosition(i);
                }
                public View getView(int i, View unused, ViewGroup parent) {
                    String[] parts = getItem(i).toString().split("\n", 2);
                    boolean hot = i == position && !buttons.keySet().stream().anyMatch(Button::hasFocus);
                    LinearLayout line = new LinearLayout(context);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    int count = getCount();
                    int free = context.getResources().getDisplayMetrics().heightPixels - dp(194);
                    if (choices.getHeight() > 0)
                        free = choices.getHeight();
                    int rows = Math.max(1, Math.min(count, free / dp(62)));
                    int cell = (free - (rows - 1) * dp(4)) / rows;
                    line.setMinimumHeight(Math.max(dp(56), Math.min(dp(114), cell)));
                    line.setPadding(dp(14), dp(9), dp(14), dp(9));
                    GradientDrawable shape = round(hot ? (night ? 0xff144c4d : 0xffd5fff1) : surface, 19);
                    if (hot)
                        shape.setStroke(dp(2), tint);
                    line.setBackground(shape);
                    String action = parts[0].replace("＋   ", "").replace("☆   ", "").replace("★   ", "");
                    if (Main.live != null && Main.live.currentGame != null
                            && (Main.live.versions == null || Main.live.versions.size() == 1) && i == 0)
                        action = action.split("   ·   ")[0];
                    String kind = Sheets.symbol(action);
                    View glyph = new View(context) {
                        protected void onDraw(android.graphics.Canvas c) {
                            int mid = getWidth() / 2;
                            c.drawCircle(mid, mid, mid - 1, fill(Sheets.tone(kind)));
                            icon(c, kind, mid, mid, mid * 1.14f, WHITE);
                        }
                    };
                    line.addView(glyph, dp(38), dp(38));
                    TextView v = label(action, ink, 18);
                    v.setPadding(dp(15), 0, dp(6), 0);
                    v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    v.setMaxLines(3);
                    v.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    line.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
                    line.addView(label("›", hot ? tint : soft, 22), dp(30), dp(34));
                    return line;
                }
            };
            choices.setAdapter(adapter);
            choices.setOnScrollListener(new AbsListView.OnScrollListener() {
                public void onScroll(AbsListView v, int first, int visible, int total) {
                }
                public void onScrollStateChanged(AbsListView view, int state) {
                    if (state != SCROLL_STATE_IDLE || !valid() || view.getChildCount() == 0)
                        return;
                    int first = view.getFirstVisiblePosition(), last = view.getLastVisiblePosition();
                    if (view.getChildAt(0).getTop() < 0)
                        first++;
                    if (view.getChildAt(view.getChildCount() - 1).getBottom() > view.getHeight())
                        last--;
                    if (position < first || position > last) {
                        int target = Math.max(first, Math.min(last, position));
                        if (target < view.getCount())
                            Sheets.selectRow(list, target);
                    }
                }
            });
            choices.setOnItemClickListener((v, child, i, id) -> {
                if (!valid())
                    return;
                if (i != position) {
                    Sheets.selectRow(list, i);
                    setPosition(i, header);
                } else
                    activate();
            });
            box.addView(choices, new LinearLayout.LayoutParams(-1, 0, 1));
            selection = new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> v) {
                }
                public void onItemSelected(AdapterView<?> v, View child, int i, long id) {
                    if (i >= 0 && i < list.getCount())
                        setPosition(i, header);
                }
            };
            list.setOnItemSelectedListener(selection);
        } else {
            header.setText("Jouw keuze");
            String title = Main.live.currentTitle;
            TextView mid = label(title.startsWith("Zoek") ? "Voer je zoekopdracht in."
                            : title.startsWith("Welkom")
                            ? "Begin met het startpakket of voeg je eigen bron toe."
                            : title.startsWith("Lokaal") ? "Controleer de map en bestandsnaam boven."
                            : title.contains("toegang")  ? "Controleer de rechten voordat je verdergaat."
                                                         : "Bevestig of ga terug.",
                    soft, 18);
            mid.setTypeface(body);
            if (title.startsWith("Zoek") && Main.live.editor != null) {
                header.setText("Zoekopdracht");
                EditText edit = Main.live.editor;
                layout.height = -1;
                box.setLayoutParams(layout);
                for (String letters :
                        new String[] {"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM", "⌫␣×"}) {
                    LinearLayout keys = new LinearLayout(context);
                    keys.setGravity(Gravity.CENTER);
                    box.addView(keys, new LinearLayout.LayoutParams(-1, 0, 1));
                    for (int i = 0; i < letters.length(); i++) {
                        String k = letters.substring(i, i + 1);
                        button(keys,
                                k.equals("⌫")           ? "⌫"
                                        : k.equals("␣") ? "Spatie"
                                        : k.equals("×") ? "Wissen"
                                                        : k,
                                false, () -> {
                                    int end = edit.getText().length();
                                    if (k.equals("×"))
                                        edit.setText("");
                                    else if (k.equals("⌫")) {
                                        if (end > 0)
                                            edit.getText().delete(
                                                    Character.offsetByCodePoints(edit.getText(), end, -1),
                                                    end);
                                    } else if (end < 80)
                                        edit.append(
                                                k.equals("␣") ? " " : k.toLowerCase(java.util.Locale.ROOT));
                                });
                    }
                }
            } else
                box.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));
            android.view.View msg = d.findViewById(android.R.id.message);
            if (msg != null && msg.getParent() instanceof ScrollView) {
                ScrollView scroll = (ScrollView) msg.getParent();
                LinearLayout arrows = new LinearLayout(context);
                arrows.setGravity(Gravity.CENTER);
                box.addView(arrows, -1, dp(57));
                button(arrows, "▲   Lees terug", false, () -> scroll.pageScroll(FOCUS_UP));
                button(arrows, "▼   Lees verder", false, () -> scroll.pageScroll(FOCUS_DOWN));
                scroll.post(()
                                    -> arrows.setVisibility(
                                            scroll.canScrollVertically(-1) || scroll.canScrollVertically(1)
                                                    ? VISIBLE
                                                    : GONE));
            }
        }
        box.addView(row, -1, dp(67));
        for (int id : new int[] {-3, -2, -1}) {
            Button b = d.getButton(id);
            if (b != null && b.getVisibility() == VISIBLE)
                buttons.put(b,
                        button(row, (choices != null && id == -2 ? "B   " : "") + b.getText().toString(),
                                id == -1, () -> b.performClick()));
        }
        if (choices != null)
            button(row, "A   Bevestigen", true, this::activate);
        listener = (before, after) -> focus();
        dialog.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(listener);
        focus();
    }
    void focus() {
        for (Button b : buttons.keySet()) {
            TextView v = buttons.get(b);
            boolean yes = b == dialog.getButton(-1);
            GradientDrawable bg = round(yes ? SEA : Scene.button, 26);
            if (b.hasFocus())
                bg.setStroke(dp(3), yes ? MINT : tint);
            v.setBackground(bg);
        }
        if (adapter != null)
            adapter.notifyDataSetChanged();
    }
    boolean valid() {
        return dialog.isShowing() && Main.live != null && Main.live.current == dialog;
    }
    void activate() {
        if (!valid())
            return;
        ListView list = dialog.getListView();
        if (position < choices.getFirstVisiblePosition() || position > choices.getLastVisiblePosition()) {
            choices.setSelection(position);
            return;
        }
        choices.setEnabled(false);
        list.performItemClick(list.getChildAt(position - list.getFirstVisiblePosition()), position,
                list.getAdapter().getItemId(position));
    }
    String counter(int i, int count) {
        Main m = Main.live;
        String t = m.currentGame != null                ? "Spelacties"
                : m.currentTitle.equals("DuoDeck")      ? "Instellingen"
                : m.currentTitle.startsWith("Systemen") ? "Systeemkeuze"
                : m.currentTitle.startsWith("Updates")  ? "App bijwerken"
                : m.currentTitle.contains("bestand")    ? "Bestanden"
                                                        : "Opties";
        if (m.currentTitle.startsWith("Systemen   ·") || m.currentTitle.startsWith("Kies systeem   ·"))
            return "Systeemkeuze";
        return t + "    ·    " + (i + 1) + " / " + count;
    }
    void setPosition(int i, TextView header) {
        if (!valid())
            return;
        position = i;
        Main.live.option = i;
        Main.live.primary.invalidate();
        if (Main.live.primary.getChildAt(0) instanceof ContextCard)
            Main.live.primary.getChildAt(0).invalidate();
        header.setText(counter(i, choices.getCount()));
        if (i <= choices.getFirstVisiblePosition() || i >= choices.getLastVisiblePosition())
            choices.setSelectionFromTop(i, 0);
        adapter.notifyDataSetChanged();
    }
    protected void onDetachedFromWindow() {
        ListView list = dialog.getListView();
        if (list != null && list.getOnItemSelectedListener() == selection)
            list.setOnItemSelectedListener(null);
        ViewTreeObserver o = dialog.getWindow().getDecorView().getViewTreeObserver();
        if (o.isAlive())
            o.removeOnGlobalFocusChangeListener(listener);
        super.onDetachedFromWindow();
    }
    TextView button(LinearLayout row, String title, boolean yes, Runnable action) {
        TextView v = label(title, yes ? WHITE : ink, 16);
        v.setMaxLines(2);
        v.setBackground(round(yes ? SEA : Scene.button, 26));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(52), 1);
        p.setMargins(dp(5), 0, dp(5), 0);
        row.addView(v, p);
        v.setOnClickListener(x -> {
            if (valid())
                action.run();
        });
        return v;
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
