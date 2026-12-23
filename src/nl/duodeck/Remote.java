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
    TextView accept;
    BaseAdapter adapter;
    ViewTreeObserver.OnGlobalFocusChangeListener listener;
    final java.util.Map<Button, TextView> buttons = new java.util.HashMap<>();
    static void sync(Main m, boolean upper) {
        AlertDialog d = m.current;
        SoloPage.sync(m);
        Window w = d.getWindow();
        boolean hide = upper && d.getListView() != null;
        WindowManager.LayoutParams p = w.getAttributes();
        w.getDecorView().setAlpha(hide ? 0 : 1);
        p.dimAmount = upper || SoloPage.get(d) != null ? 0 : .43f;
        if (hide)
            p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else
            p.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        w.setAttributes(p);
        if (d.getListView() == null) {
            EditText field = w.getDecorView().findViewWithTag("input");
            if (field != null) {
                m.sheets.form(d, field, upper);
                if (field.getShowSoftInputOnFocus() == upper) {
                    field.setShowSoftInputOnFocus(!upper);
                    if (upper && field.getWindowInsetsController() != null)
                        field.getWindowInsetsController().hide(WindowInsets.Type.ime());
                    else if (!upper)
                        Sheets.keyboard(field);
                }
            }
            android.util.DisplayMetrics metrics = m.getResources().getDisplayMetrics();
            int available = m.getWindowManager().getCurrentWindowMetrics().getBounds().width();
            int width = Math.min(Math.round(metrics.density * (upper ? 648 : 504)),
                    available - Math.round(metrics.density * 32));
            if (w.getAttributes().width != width)
                w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            TextView message = d.findViewById(android.R.id.message);
            if (message != null)
                message.setTextSize(upper ? 18 : 15);
            for (int i = -3; i < 0; i++) {
                Button b = d.getButton(i);
                if (b != null && b.getVisibility() == VISIBLE) {
                    b.setAlpha(upper ? 0 : 1);
                    b.setOnTouchListener(upper ? (v, e) -> true : null);
                    // The button panel stays focusable for controller and B, including after display loss.
                    View panel = b;
                    while (panel.getParent() instanceof ViewGroup) {
                        ViewGroup parent = (ViewGroup) panel.getParent();
                        if (parent == w.getDecorView() || parent.findViewById(android.R.id.message) != null
                                || parent.findViewWithTag("input") != null
                                || parent.findViewWithTag("summary") != null)
                            break;
                        panel = parent;
                    }
                    panel.setAlpha(upper ? 0 : 1);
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
        setBackgroundColor(night ? 0xff090c14 : 0xfff3f0e8);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable boxBg = round(panel, 20);
        boxBg.setStroke(dp(1), border);
        box.setBackground(boxBg);
        LayoutParams layout = new LayoutParams(-1, d.getListView() == null ? dp(248) : -1, Gravity.CENTER);
        layout.setMargins(dp(20), dp(16), dp(20), dp(16));
        addView(box, layout);
        ListView list = d.getListView();
        TextView header = label("", ink, 16);
        header.setSingleLine(true);
        header.setEllipsize(android.text.TextUtils.TruncateAt.START);
        header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), 0, dp(4), dp(6));
        box.addView(header, -1, dp(34));
        View stripe = new View(context) {
            protected void onDraw(android.graphics.Canvas c) {
                famicomStripe(c, 0, 0, getWidth(), getHeight());
            }
        };
        LinearLayout.LayoutParams stripeLp = new LinearLayout.LayoutParams(-1, dp(3));
        stripeLp.bottomMargin = dp(10);
        box.addView(stripe, stripeLp);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        if (list != null && list.getCount() > 0) {
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setFocusableInTouchMode(true);
            requestFocus();
            position = Math.max(Main.live.option, list.getSelectedItemPosition());
            header.setText(counter(position, list.getCount()));
            choices = new ListView(context);
            choices.setDivider(null);
            choices.setDividerHeight(dp(8));
            choices.setPadding(0, dp(2), 0, dp(8));
            choices.setClipToPadding(false);
            choices.setVerticalFadingEdgeEnabled(true);
            choices.setFadingEdgeLength(dp(22));
            choices.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
            choices.post(() -> {
                if (adapter != null)
                    adapter.notifyDataSetChanged();
            });
            choices.setSelector(android.R.color.transparent);
            adapter = new BaseAdapter() {
                public boolean isEnabled(int i) {
                    return list.getAdapter().isEnabled(i);
                }
                public boolean areAllItemsEnabled() {
                    return list.getAdapter().areAllItemsEnabled();
                }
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
                    boolean hot = isEnabled(i) && i == position
                            && !buttons.keySet().stream().anyMatch(Button::hasFocus);
                    LinearLayout line = new LinearLayout(context);
                    line.setGravity(Gravity.CENTER_VERTICAL);
                    line.setAlpha(isEnabled(i) ? 1f : .52f);
                    int count = getCount();
                    int free = context.getResources().getDisplayMetrics().heightPixels - dp(212);
                    if (choices.getHeight() > 0)
                        free = choices.getHeight() - dp(10);
                    int rows = Math.max(1, Math.min(count, (free + dp(8)) / dp(60)));
                    int cell = (free - (rows - 1) * dp(8)) / rows;
                    line.setMinimumHeight(Math.max(dp(52), Math.min(dp(count == 3 ? 128 : 108), cell)));
                    int pad = Math.max(dp(6), Math.min(dp(10), (cell - dp(38)) / 2));
                    line.setPadding(dp(14), pad, dp(14), pad);
                    String action = parts[0].replace("＋   ", "").replace("☆   ", "").replace("★   ", "");
                    boolean primary = i == 0 && Main.live != null && Main.live.store != null
                            && Main.live.store.visible();
                    boolean isProgress = primary && Main.live.store.assigned() && Transfer.current != null;
                    boolean isDownload = primary && !isProgress && ("Download".equals(action)
                            || "Inloggen & Download".equals(action) || "Probeer opnieuw".equals(action));
                    boolean isSaved = primary && !isProgress && "Opgeslagen".equals(action);
                    if (isDownload || isSaved) {
                        int baseBg = isSaved ? OK : SEA;
                        GradientDrawable shape = round(baseBg, 14);
                        shape.setStroke(dp(hot ? 2 : 0), hot ? GOLD : baseBg);
                        line.setBackground(shape);
                    } else {
                        GradientDrawable shape = round(hot ? (night ? 0xff2b161c : 0xfffff1f2) : surface, 14);
                        shape.setStroke(dp(hot ? 2 : 1), hot ? tint : border);
                        line.setBackground(shape);
                    }
                    if (DisplayChoice.bind(Main.live, dialog, i, line, true))
                        return line;
                    boolean choice = Main.live != null && "Zichtbare platformen".equals(Main.live.currentTitle)
                            && (action.endsWith("   ·   Aan") || action.endsWith("   ·   Uit"));
                    boolean on = choice && action.endsWith("   ·   Aan");
                    String headline = choice ? action.split("   ·   ", 2)[0]
                            : isProgress ? Transfer.current.summaryLine()
                            : isSaved ? "Opgeslagen op apparaat"
                            : action;
                    String kind = isProgress ? "download" : Sheets.symbol(action);
                    boolean solid = isDownload || isSaved;
                    View glyph = new View(context) {
                        protected void onDraw(android.graphics.Canvas c) {
                            int mid = getWidth() / 2;
                            c.drawRoundRect(0, 0, getWidth(), getHeight(), mid * .55f, mid * .55f,
                                    fill(solid ? 0x33000000 : Sheets.tone(kind)));
                            icon(c, kind, mid, mid, mid * 1.16f, WHITE);
                        }
                    };
                    line.addView(glyph, dp(38), dp(38));
                    LinearLayout copy = new LinearLayout(context);
                    copy.setOrientation(LinearLayout.VERTICAL);
                    copy.setPadding(dp(14), 0, dp(6), 0);
                    TextView v = label(headline, solid ? WHITE : ink, solid ? 18 : 16);
                    v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    v.setMaxLines(parts.length > 1 && cell >= dp(62) ? 1 : 2);
                    v.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    copy.addView(v, -1, -2);
                    if (parts.length > 1 && cell >= dp(62) && !isProgress) {
                        TextView sub = label(parts[1].replace("\n", "  ·  "), solid ? 0xe6ffffff : soft, 12);
                        sub.setTypeface(body);
                        sub.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        sub.setSingleLine(true);
                        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
                        sub.setPadding(0, dp(2), 0, 0);
                        copy.addView(sub, -1, -2);
                    }
                    if (isProgress) {
                        ProgressBar track =
                                new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
                        track.setProgress(Transfer.current.progress);
                        track.setProgressTintList(android.content.res.ColorStateList.valueOf(SEA));
                        LinearLayout.LayoutParams spec = new LinearLayout.LayoutParams(-1, dp(8));
                        spec.setMargins(0, dp(6), dp(14), 0);
                        copy.addView(track, spec);
                    }
                    line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
                    if (choice) {
                        TextView pill = label(on ? "Aan" : "Uit", on ? WHITE : soft, 12);
                        pill.setBackground(round(on ? OK : Scene.button, 12));
                        pill.setPadding(dp(10), 0, dp(10), 0);
                        line.addView(pill, -2, dp(30));
                    } else if (isDownload && Main.live.currentGame != null && Main.live.currentGame.bytes > 0) {
                        String sz = Main.size(Main.live.currentGame.bytes).replaceFirst("^[\\s·]+", "");
                        TextView szPill = label(sz, WHITE, 12);
                        szPill.setBackground(round(0x33000000, 12));
                        szPill.setPadding(dp(10), 0, dp(10), 0);
                        line.addView(szPill, -2, dp(30));
                    } else if (isProgress) {
                        TextView stop = label("Stoppen", WHITE, 12);
                        stop.setBackground(round(SEA, 12));
                        stop.setPadding(dp(10), 0, dp(10), 0);
                        line.addView(stop, -2, dp(30));
                    } else
                        line.addView(label("›", solid ? WHITE : hot ? tint : soft, 22), dp(30), dp(34));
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
                        while (target <= last && !adapter.isEnabled(target)) target++;
                        if (target > last) {
                            target = last;
                            while (target >= first && !adapter.isEnabled(target)) target--;
                        }
                        if (target >= first && target <= last && target < view.getCount())
                            Sheets.selectRow(list, target);
                    }
                }
            });
            choices.setOnItemClickListener((v, child, i, id) -> {
                if (!valid())
                    return;
                if (adapter.isEnabled(i) && choices.isEnabled()) {
                    position = i;
                    activate();
                }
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
            header.setText(Main.live.nav.trail(Main.live.nav.page, true));
            String title = Main.live.currentTitle;
            TextView mid = label(title.startsWith("Zoek") ? "Voer je zoekopdracht in."
                            : title.contains("TorBox")
                            ? "Tik op Inloggen met TorBox om direct op dit apparaat te koppelen."
                            : title.equals("Welkom bij DuoDeck")
                            ? "BlueRoms staat klaar. Log één keer in bij TorBox."
                            : title.equals("Bronnen controleren") || title.equals("BlueRoms")
                            ? "Je voegt alleen de lijst toe. Een spel download je zelf vanuit de winkel."
                            : title.startsWith("Lokaal") ? "Controleer de map en bestandsnaam boven."
                            : title.contains("toegang")  ? "Controleer de rechten voordat je verdergaat."
                                                         : "Bevestig of ga terug.",
                    soft, 18);
            mid.setTypeface(body);
            EditText edit = d.getWindow().getDecorView().findViewWithTag("input");
            if (edit != null) {
                layout.height = -1;
                box.setLayoutParams(layout);
                keys(context, box, edit, 0, title.startsWith("Zoek"));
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
        box.addView(row, -1, dp(62));
        for (int id : new int[] {-3, -2, -1}) {
            Button b = d.getButton(id);
            if (b != null && b.getVisibility() == VISIBLE)
                buttons.put(b,
                        button(row, (choices != null && id == -2 ? "B   " : "") + b.getText().toString(),
                                id == -1, () -> b.performClick()));
        }
        if (choices != null) {
            accept = button(row, "A   Bevestigen", true, this::activate);
            profile();
        }
        listener = (before, after) -> focus();
        dialog.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(listener);
        focus();
    }
    /** Only keystrokes travel to the primary field. No copy of the value on the companion. */
    void keys(Context context, LinearLayout box, EditText edit, int mode, boolean search) {
        while (box.getChildCount() > 2 && "keys".equals(box.getChildAt(2).getTag())) box.removeViewAt(2);
        String[] letters = mode == 2
                ? new String[] {"1234567890", ":/-_.~?@#%", "!$&+*=;(),'", "[]{}|^\\<>\"", "⇧␣⚭⌫×"}
                : new String[] {"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM", search ? "⌫␣×" : "⇧␣⚭⌫×"};
        int n = 2;
        for (String line : letters) {
            LinearLayout row = new LinearLayout(context);
            row.setTag("keys");
            row.setGravity(Gravity.CENTER);
            box.addView(row, n++, new LinearLayout.LayoutParams(-1, 0, 1));
            for (int i = 0; i < line.length(); i++) {
                String k = line.substring(i, i + 1);
                String title = k.equals("⌫") ? "⌫"
                        : k.equals("␣")      ? "Spatie"
                        : k.equals("×")      ? "Wissen"
                        : k.equals("⚭")      ? (mode == 2 ? "ABC" : "!@#")
                        : k.equals("⇧")      ? (mode == 1 ? "abc" : "ABC")
                                             : k;
                if (!search && mode == 0 && k.matches("[A-Z]"))
                    title = k.toLowerCase(java.util.Locale.ROOT);
                TextView key = button(row, title, false, () -> {
                    if (k.equals("⇧") || k.equals("⚭")) {
                        keys(context, box, edit, k.equals("⇧") ? (mode == 0 ? 1 : 0) : (mode == 2 ? 0 : 2),
                                search);
                        return;
                    }
                    android.text.Editable value = edit.getText();
                    int start = Math.max(0, edit.getSelectionStart()),
                        end = Math.max(start, edit.getSelectionEnd());
                    if (k.equals("×"))
                        value.clear();
                    else if (k.equals("⌫")) {
                        if (end > start)
                            value.delete(start, end);
                        else if (start > 0)
                            value.delete(Character.offsetByCodePoints(value, start, -1), start);
                    } else if (value.length() < (search ? 80 : 8192))
                        value.replace(start, end,
                                k.equals("␣")       ? " "
                                        : mode == 0 ? k.toLowerCase(java.util.Locale.ROOT)
                                                    : k);
                });
                LinearLayout.LayoutParams spec = (LinearLayout.LayoutParams) key.getLayoutParams();
                spec.height = -1;
                spec.setMargins(dp(3), dp(3), dp(3), dp(3));
                key.setLayoutParams(spec);
                key.setTextSize(line.length() > 10 ? 14 : 16);
            }
        }
        if (!search) {
            LinearLayout row = new LinearLayout(context);
            row.setTag("keys");
            row.setGravity(Gravity.CENTER);
            box.addView(row, n, new LinearLayout.LayoutParams(-1, 0, 1));
            TextView paste = button(row, "Plakken", false, () -> {
                android.content.ClipboardManager clipboard =
                        Main.live.getSystemService(android.content.ClipboardManager.class);
                android.content.ClipData clip = clipboard.getPrimaryClip();
                CharSequence raw =
                        clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
                if (raw != null && raw.length() <= 8192) {
                    edit.setText(raw.toString().trim());
                    edit.setSelection(edit.length());
                }
            });
            LinearLayout.LayoutParams spec = (LinearLayout.LayoutParams) paste.getLayoutParams();
            spec.height = -1;
            spec.setMargins(dp(3), dp(3), dp(3), dp(3));
            paste.setLayoutParams(spec);
        }
    }
    void profile() {
        if (accept == null || !valid())
            return;
        boolean pad = Main.live.controls.pad;
        accept.setVisibility(pad ? VISIBLE : GONE);
        Button back = dialog.getButton(-2);
        if (buttons.containsKey(back))
            buttons.get(back).setText((pad ? "B   " : "‹   ") + back.getText());
    }
    void focus() {
        for (Button b : buttons.keySet()) {
            TextView v = buttons.get(b);
            boolean yes = b == dialog.getButton(-1);
            GradientDrawable bg = round(yes ? SEA : Scene.button, 14);
            bg.setStroke(dp(b.hasFocus() ? 2 : 1), b.hasFocus() ? (yes ? 0xffffb020 : tint) : (yes ? SEA : border));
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
        if (!choices.isEnabled() || !adapter.isEnabled(position))
            return;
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
        String trail = m.nav.trail(m.nav.page, true);
        if (count < 8)
            return trail;
        ListView list = dialog.getListView();
        int skip = 0;
        if (list != null && list.getItemAtPosition(0).toString().startsWith("Zoek systeem"))
            skip = list.getItemAtPosition(1).toString().equals("Alle systemen") ? 2 : 1;
        String suffix = i < skip ? (count - skip) + " systemen" : (i - skip + 1) + " / " + (count - skip);
        return trail + "     ·     " + suffix;
    }
    void setPosition(int i, TextView header) {
        if (!valid())
            return;
        position = i;
        Main.live.option = i;
        if (Main.live.nav.page != null)
            Main.live.nav.page.row = i;
        Main.live.primary.invalidate();
        if (Main.live.primary.getChildAt(0) instanceof ContextCard)
            Main.live.primary.getChildAt(0).invalidate();
        header.setText(counter(i, choices.getCount()));
        int first = choices.getFirstVisiblePosition();
        View item = choices.getChildAt(i - first);
        if (item != null) {
            if (item.getTop() < 0)
                choices.scrollListBy(item.getTop());
            else if (item.getBottom() > choices.getHeight())
                choices.scrollListBy(item.getBottom() - choices.getHeight());
        } else if (i > first && choices.getChildCount() > 0) {
            choices.setSelectionFromTop(
                    i, Math.max(0, choices.getHeight() - choices.getChildAt(0).getHeight()));
        } else {
            choices.setSelectionFromTop(i, 0);
        }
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
        TextView v = label(title, yes ? WHITE : ink, 15);
        v.setMaxLines(2);
        GradientDrawable bg = round(yes ? SEA : Scene.button, 14);
        if (!yes)
            bg.setStroke(dp(1), border);
        v.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
        p.setMargins(dp(5), 0, dp(5), 0);
        row.addView(v, p);
        Motion.pressable(v, .95f);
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
