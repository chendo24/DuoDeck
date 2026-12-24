package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;

/** One family of native dialogs. System focus, touch and input methods still work. */
final class Sheets {
    private final Main m;
    float density;
    int margin;

    Sheets(Main m) {
        this.m = m;
        metrics();
    }
    void metrics() {
        density = m.getResources().getDisplayMetrics().density;
        margin = dp(21);
    }
    int dp(float value) {
        return Math.round(value * density);
    }
    static String symbol(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.startsWith("bibliotheek")) return "library";
        if (k.startsWith("bios")) return "pad";
        if (k.startsWith("back-up") || k.startsWith("backup")) return "folder";
        if (k.startsWith("verras me")) return "star";
        if (k.startsWith("regio")) return "screen";
        if (k.startsWith("alleen via wi-fi") || k.startsWith("alleen directe")) return "download";
        if (k.startsWith("spel verwijderen") || k.contains("verwijderen uit map")) return "trash";
        if (k.startsWith("foto")) return "photo";
        if (k.startsWith("blueroms")) return "badge:BR";
        if (k.startsWith("hexrom")) return "badge:HR";
        if (k.startsWith("consoleroms")) return "badge:CR";
        if (k.startsWith("retrostic")) return "badge:RS";
        if (k.startsWith("ps2 chd")) return "badge:PC";
        if (k.startsWith("direct (turbo")) return "download";
        if (k.startsWith("automatisch")) return "star";
        if (k.startsWith("methode kiezen")) return "menu";
        if (k.startsWith("sorteren") || k.startsWith("populair") || k.startsWith("naam (")
                || k.startsWith("kleinste") || k.startsWith("grootste") || k.startsWith("genre")
                || k.startsWith("filter") || k.startsWith("alle filters")) return "menu";
        if (k.startsWith("hoogste rating")) return "star";
        if (k.startsWith("alleen nog niet")) return "check";
        if (k.startsWith("knoppenindeling")) return "pad";
        if (k.startsWith("zichtbare platform")) return "pad";
        if (k.startsWith("hoofdmap volgen") || k.startsWith("hoofdmap kiezen")) return "folder";
        if (k.contains("opnieuw scannen") || k.contains("opnieuw proberen")) return "search";
        if (k.contains("mapconflict") || k.contains("niet beschikbaar")) return "info";
        if (k.startsWith("magnet") || k.contains("torrent"))
            return "link";
        if (k.startsWith("prowlarr") || k.startsWith("integraties") || k.contains("indexer")
                || k.contains("newznab") || k.contains("nieuwsgroep"))
            return "link";
        if (k.equals("opgeslagen"))
            return "check";
        if (k.startsWith("opslag") || k.startsWith("hoofdmap"))
            return "folder";
        if (k.startsWith("catalog") || k.startsWith("blader"))
            return "grid";
        if (k.startsWith("spelinfo") || k.startsWith("spelgegevens"))
            return "screen";
        if (k.startsWith("verder via torbox") || k.startsWith("kies uit mijn torbox"))
            return "download";
        if (k.startsWith("ververs voor beschikbaarheid"))
            return "search";
        if (k.equals("alleen informatie"))
            return "info";
        if (k.contains("favoriet"))
            return "liked";
        if (k.contains("zoek") || k.contains("controleren"))
            return "search";
        if (k.contains("sleutel") || k.contains("code") || k.contains("token"))
            return "lock";
        if (k.contains("update") || k.contains("bijwerken"))
            return "download";
        if (k.contains("geluid") || k.contains("muziek") || k.contains("volume"))
            return "sound";
        if (k.contains("thema"))
            return "moon";
        if (k.contains("scherm") || k.startsWith("boven en onder"))
            return "screen";
        if (k.contains("toevoegen"))
            return "add";
        if (k.contains("torbox") || k.contains("account"))
            return "box";
        if (k.contains("link") || k.contains("magnet") || k.contains("torznab"))
            return "link";
        if (k.startsWith("bron kiezen"))
            return "search";
        if (k.contains("bron") || k.contains("map") || k.contains("lokaal"))
            return "folder";
        if (k.contains("download") || k.contains("bestand") || k.contains("opslaan"))
            return "download";
        if (k.contains("bediening") || k.contains("systeem"))
            return "pad";
        if (k.contains("duoshop") || k.contains("duodeck"))
            return "menu";
        String head = key.split("   ·   ", 2)[0].trim();
        String code = Systems.canonical(head);
        if (code != null)
            return "sys:" + code;
        return "grid";
    }
    static int tone(String s) {
        if (s.startsWith("sys:"))
            return systemColor(s.substring(4));
        switch (s) {
            case "badge:BR":
                return 0xff1c5bd6;
            case "badge:HR":
                return 0xff0ea5e9;
            case "badge:CR":
                return 0xff6d5bd0;
            case "badge:RS":
                return 0xff0f9d6e;
            case "badge:PC":
                return 0xff1c5bd6;
            case "library":
                return 0xff2563eb;
            case "trash":
                return SEA;
            case "photo":
                return 0xff0ea5e9;
            case "check":
                return OK;
            case "download":
                return SEA;
            case "search":
            case "link":
                return 0xff2563eb;
            case "lock":
            case "box":
                return 0xff6d5bd0;
            case "folder":
                return 0xffd97706;
            case "liked":
                return 0xffe11d48;
            case "screen":
            case "menu":
                return 0xff3b4a66;
            case "sound":
                return 0xff0ea5e9;
            default:
                return OK;
        }
    }
    GradientDrawable shape(int color, float radius, int border) {
        GradientDrawable r = new GradientDrawable();
        r.setColor(color);
        r.setCornerRadius(dp(radius));
        if (border != 0)
            r.setStroke(dp(1.5f), border);
        return r;
    }
    StateListDrawable choices(boolean primary) {
        StateListDrawable b = new StateListDrawable();
        int bg = primary ? SEA : button;
        b.addState(new int[] {android.R.attr.state_pressed},
                shape(primary ? 0xffb31620 : (night ? 0xff2e1920 : 0xfffde8ea), 14, SEA));
        b.addState(new int[] {android.R.attr.state_focused},
                shape(primary ? 0xffc41824 : (night ? 0xff29171d : 0xffffe4e6), 14, tint));
        b.addState(new int[0], shape(bg, 14, primary ? 0 : border));
        return b;
    }
    TextView label(String name, Typeface face, int size, int color) {
        TextView t = new TextView(m);
        t.setText(name);
        t.setTypeface(face);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);
        return t;
    }
    LinearLayout line(boolean vertical) {
        LinearLayout l = new LinearLayout(m);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setOrientation(vertical ? 1 : 0);
        return l;
    }
    class Glyph extends View {
        final String iconName;
        final Game g;
        Glyph(String name, Game game) {
            super(m);
            iconName = symbol(name);
            g = game;
        }
        @Override
        public void onDraw(Canvas c) {
            float s = getWidth();
            if (g != null)
                cover(c, g, new RectF(0, 0, s, s), s * .21f);
            else if (iconName.startsWith("sys:") && ConsoleIcons.get(iconName.substring(4)) != null) {
                int color = tone(iconName);
                RectF r = new RectF(1f, 1f, s - 1f, s - 1f);
                int plate = night ? mix(0xff1e273c, color, .22f) : mix(WHITE, color, .10f);
                c.drawRoundRect(r, s * .28f, s * .28f, fill(plate));
                stroke(c, r, s * .28f, Math.max(1.2f, s * .045f), mix(color, WHITE, night ? .20f : .35f));
                ConsoleIcons.draw(c, iconName.substring(4), s / 2f, s / 2f, s * .76f);
            } else {
                int color = tone(iconName);
                c.drawRoundRect(
                        0, 0, s, s, s * .34f, s * .34f, gradient(0, 0, s, s, mix(color, WHITE, .14f), color));
                icon(c, iconName, s / 2, s / 2, s * .6f, WHITE);
            }
        }
    }
    View head(String title, Game g) {
        LinearLayout container = line(true);
        container.setTag("heading");
        container.setPadding(margin, dp(19), margin, dp(12));
        Nav.Page previous = m.nav.parent();
        if (previous != null && previous.label.equals(Nav.label(title)))
            previous = previous.parent;
        if (previous != null || g != null) {
            TextView path = label(m.nav.trail(previous, true), bold, 12, night ? MINT : SEA);
            path.setTag("head_path");
            path.setSingleLine(true);
            path.setEllipsize(TextUtils.TruncateAt.START);
            path.setPadding(dp(1), 0, 0, dp(7));
            container.addView(path, -1, -2);
        }
        LinearLayout heading = line(false);
        container.addView(heading, -1, -2);
        {
            heading.addView(new Glyph(title, g), dp(g == null ? 38 : 68), dp(g == null ? 38 : 68));
        }
        LinearLayout labels = line(true);
        labels.setPadding(dp(13), 0, 0, 0);
        TextView headingText = label(title, display, g == null ? 23 : 22, ink);
        headingText.setTag("head_title");
        headingText.setMaxLines(2);
        headingText.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(headingText, -1, -2);
        if (g != null) {
            String meta = Showcase.console(g.system);
            if (!g.region.equals("—"))
                meta += "   ·   " + g.region;
            if (!g.language.equals("—"))
                meta += "   ·   " + g.language;
            if (!g.licence.equals("Niet opgegeven"))
                meta += "   ·   " + g.licence;
            TextView detail = label(meta, bold, 13, soft);
            detail.setTag("head_meta");
            detail.setPadding(0, dp(5), 0, 0);
            detail.setMaxLines(2);
            labels.addView(detail, -1, -2);
        }
        heading.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        if (g != null) {
            TextView desc = label(g.description, body, 15, soft);
            desc.setTag("summary");
            if (desc.getText().length() == 0)
                desc.setVisibility(View.GONE);
            desc.setMaxLines(3);
            desc.setEllipsize(TextUtils.TruncateAt.END);
            desc.setPadding(0, dp(13), 0, dp(2));
            container.addView(desc, -1, -2);
        }
        if (title.equals("TorBox koppelen") || title.equals("Bronnen")
                || title.equals("Zoek in actieve bronnen") || title.equals("Plak je bronlink")) {
            String info = title.startsWith("Plak")
                    ? "Plak een HTTPS-link of een pakketlink. Je ziet eerst een voorbeeld."
                    : title.startsWith("TorBox") ? "Koppel je eigen account. Je bevestigt elke download zelf."
                    : title.startsWith("Zoek")   ? "Zoek op spel, maker of systeem."
                                                 : "Kies een bron om deze te testen of te beheren.";
            TextView sub = label(info, body, 15, soft);
            sub.setTag("head_sub");
            sub.setPadding(0, dp(12), 0, 0);
            container.addView(sub, -1, -2);
        }
        View stripe = new View(m) {
            protected void onDraw(Canvas c) {
                famicomStripe(c, 0, 0, getWidth(), getHeight());
            }
        };
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(2.5f));
        sp.topMargin = dp(12);
        container.addView(stripe, sp);
        return container;
    }
    String title;
    Game game;
    AlertDialog.Builder builder(String title, Game game) {
        this.title = title;
        this.game = game;
        return new AlertDialog
                .Builder(m,
                        night ? android.R.style.Theme_Material_Dialog_Alert
                              : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setCustomTitle(head(title, game))
                .setNegativeButton("Terug", (dialog, which) -> dialog.cancel());
    }
    BaseAdapter rows(List<String> labels, boolean games) {
        return rows(labels, games, java.util.Collections.emptySet());
    }
    BaseAdapter rows(List<String> labels, boolean games, java.util.Set<Integer> disabled) {
        return new BaseAdapter() {
            public boolean areAllItemsEnabled() {
                return disabled.isEmpty();
            }
            public boolean isEnabled(int i) {
                return !disabled.contains(i);
            }
            public int getCount() {
                return labels.size();
            }
            public Object getItem(int i) {
                return labels.get(i);
            }
            public long getItemId(int i) {
                return i;
            }
            public View getView(int i, View recycled, ViewGroup root) {
                if (root.getParent() instanceof SoloPage)
                    return ((SoloPage) root.getParent()).row(i, labels.get(i), isEnabled(i), recycled);
                LinearLayout row = line(false);
                row.setPadding(dp(12), dp(7), dp(12), dp(7));
                row.setAlpha(isEnabled(i) ? 1f : .52f);
                row.setMinimumHeight(dp(48));
                if (DisplayChoice.bind(m, m.current, i, row, false))
                    return row;
                String[] parts = labels.get(i).split("\n", 2);
                String name = parts[0].replace("＋   ", "").replace("★   ", "").replace("☆   ", "");
                row.addView(new Glyph(name, null), dp(29), dp(29));
                LinearLayout copy = line(true);
                copy.setPadding(dp(11), 0, dp(6), 0);
                TextView caption = label(name, bold, 16, ink);
                caption.setMaxLines(3);
                caption.setEllipsize(TextUtils.TruncateAt.END);
                copy.addView(caption, -1, -2);
                if (parts.length > 1) {
                    TextView sub = label(parts[1], body, 14, soft);
                    sub.setPadding(0, dp(3), 0, 0);
                    sub.setMaxLines(3);
                    copy.addView(sub, -1, -2);
                }
                row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
                row.addView(label("›", black, 22, soft), dp(14), -2);
                return row;
            }
        };
    }
    // ListView.setSelection in touch mode only records a future selection. Move
    // focus to the list first, so Android draws its selector and handles A itself.
    static void selectRow(ListView list, int index) {
        if (index < 0 || index >= list.getCount() || !list.isAttachedToWindow())
            return;
        if (list.requestFocusFromTouch())
            list.setSelection(index);
    }
    void style(AlertDialog d) {
        Window w = d.getWindow();
        Motion.noFocusHighlight(w.getDecorView());
        w.setBackgroundDrawable(shape(panel, 20, border));
        w.setDimAmount(.46f);
        View headRoot = w.getDecorView().findViewWithTag("heading");
        if (headRoot != null) {
            View hp = headRoot.findViewWithTag("head_path");
            if (hp instanceof TextView)
                ((TextView) hp).setTextColor(night ? MINT : SEA);
            View ht = headRoot.findViewWithTag("head_title");
            if (ht instanceof TextView)
                ((TextView) ht).setTextColor(ink);
            View hm = headRoot.findViewWithTag("head_meta");
            if (hm instanceof TextView)
                ((TextView) hm).setTextColor(soft);
            View hs = headRoot.findViewWithTag("summary");
            if (hs instanceof TextView)
                ((TextView) hs).setTextColor(soft);
            View hb = headRoot.findViewWithTag("brief");
            if (hb instanceof TextView)
                ((TextView) hb).setTextColor(ink);
            View hsub = headRoot.findViewWithTag("head_sub");
            if (hsub instanceof TextView)
                ((TextView) hsub).setTextColor(soft);
        }
        View inp = w.getDecorView().findViewWithTag("input");
        if (inp instanceof EditText)
            styleInput((EditText) inp);
        Rect frame = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        w.setLayout(Math.min(dp(504), frame.width() - dp(32)), WindowManager.LayoutParams.WRAP_CONTENT);
        int maxBodyH = Math.max(dp(160), frame.height() * 54 / 100);
        // Clamp tall ScrollViews (both message contentPanel and customPanel) so the bottom button bar NEVER clips!
        TextView message = d.findViewById(android.R.id.message);
        if (message != null) {
            message.setTypeface(body);
            message.setTextSize(15);
            message.setTextColor(soft);
            message.setLineSpacing(dp(3), 1);
            message.setPadding(margin, dp(10), margin, dp(14));
            ViewParent mp = message.getParent();
            while (mp instanceof View && !(mp instanceof ScrollView))
                mp = mp.getParent();
            if (mp instanceof ScrollView) {
                final ScrollView msgScroll = (ScrollView) mp;
                msgScroll.setVerticalScrollBarEnabled(true);
                if (msgScroll.getLayoutParams() != null) {
                    msgScroll.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    msgScroll.requestLayout();
                }
                msgScroll.post(() -> {
                    if (d.isShowing() && msgScroll.getMeasuredHeight() > maxBodyH
                            && msgScroll.getLayoutParams() != null) {
                        msgScroll.getLayoutParams().height = maxBodyH;
                        msgScroll.requestLayout();
                    }
                });
            }
        }
        View customPanel = d.findViewById(android.R.id.custom);
        if (customPanel instanceof ViewGroup && ((ViewGroup) customPanel).getChildCount() > 0) {
            View child = ((ViewGroup) customPanel).getChildAt(0);
            if (child instanceof ScrollView) {
                if (child.getLayoutParams() != null) {
                    child.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    child.requestLayout();
                }
                child.post(() -> {
                    if (d.isShowing() && child.getMeasuredHeight() > maxBodyH && child.getLayoutParams() != null) {
                        child.getLayoutParams().height = maxBodyH;
                        child.requestLayout();
                    }
                });
            }
        }
        ListView list = d.getListView();
        if (list != null) {
            list.setDivider(null);
            list.setSelector(shape(night ? 0xff2b161c : 0xfffff1f2, 15, tint));
            list.setDrawSelectorOnTop(false);
            list.setPadding(dp(12), dp(6), dp(12), dp(6));
            list.setClipToPadding(false);
            list.setVerticalScrollBarEnabled(true);
            list.setVerticalFadingEdgeEnabled(false);
            list.setSoundEffectsEnabled(false);
            Motion.tuneScroll(list);
            list.setDividerHeight(dp(1));
            list.post(() -> {
                if (d == m.current && d.isShowing()
                        && (d.getCurrentFocus() == null
                                || (list.hasFocus()
                                        && list.getSelectedItemPosition() == AdapterView.INVALID_POSITION)))
                    selectRow(list, Math.max(0, list.getSelectedItemPosition()));
            });
        }
        // Build a guaranteed non-clipping, full-width / balanced-split footer bar inside AlertDialog's buttonPanel!
        ViewGroup buttonGroup = null;
        ViewGroup buttonPanel = null;
        List<Button> shownButtons = new ArrayList<>(3);
        // Display order: Neutral (-3), Negative (-2 "Terug"), Positive (-1 primary CTA)
        for (int i : new int[] {-3, -2, -1}) {
            Button btn = d.getButton(i);
            if (btn == null || btn.getVisibility() != View.VISIBLE)
                continue;
            shownButtons.add(btn);
            if (buttonGroup == null && btn.getParent() instanceof ViewGroup) {
                buttonGroup = (ViewGroup) btn.getParent();
                if (buttonGroup.getParent() instanceof ViewGroup)
                    buttonPanel = (ViewGroup) buttonGroup.getParent();
            }
        }
        if (buttonGroup != null) {
            // Hide Android's internal <Space android:layout_weight="1"> that shoves single buttons into the right corner!
            for (int ci = 0; ci < buttonGroup.getChildCount(); ci++) {
                View ch = buttonGroup.getChildAt(ci);
                if (!(ch instanceof Button))
                    ch.setVisibility(View.GONE);
            }
            if (buttonGroup instanceof LinearLayout) {
                LinearLayout ll = (LinearLayout) buttonGroup;
                ll.setOrientation(LinearLayout.HORIZONTAL);
                ll.setGravity(Gravity.CENTER_VERTICAL);
            }
            int barH = dp(72);
            buttonGroup.setBackground(null);
            buttonGroup.setPadding(dp(16), dp(12), dp(16), dp(12));
            buttonGroup.setMinimumHeight(barH);
            if (buttonGroup.getLayoutParams() != null) {
                buttonGroup.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
                buttonGroup.getLayoutParams().height = barH;
                buttonGroup.setLayoutParams(buttonGroup.getLayoutParams());
            }
            if (buttonPanel != null) {
                buttonPanel.setPadding(0, 0, 0, 0);
                buttonPanel.setMinimumHeight(barH);
                if (buttonPanel instanceof ScrollView)
                    ((ScrollView) buttonPanel).setFillViewport(true);
                if (buttonPanel.getLayoutParams() != null) {
                    buttonPanel.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
                    buttonPanel.getLayoutParams().height = barH;
                    buttonPanel.setLayoutParams(buttonPanel.getLayoutParams());
                }
            }
            for (int idx = 0; idx < shownButtons.size(); idx++) {
                Button btn = shownButtons.get(idx);
                boolean isPrimary = btn == d.getButton(-1);
                btn.setStateListAnimator(null);
                btn.setSoundEffectsEnabled(false);
                btn.setAllCaps(false);
                btn.setTypeface(black);
                btn.setTextSize(14);
                btn.setTextColor(isPrimary ? WHITE : ink);
                btn.setBackground(choices(isPrimary));
                btn.setGravity(Gravity.CENTER);
                btn.setSingleLine(true);
                btn.setEllipsize(TextUtils.TruncateAt.END);
                btn.setPadding(dp(12), 0, dp(12), 0);
                btn.setMinWidth(0);
                btn.setMinimumWidth(0);
                btn.setMinHeight(dp(48));
                btn.setMinimumHeight(dp(48));
                Motion.pressable(btn, .96f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1f);
                lp.leftMargin = idx > 0 ? dp(10) : 0;
                lp.rightMargin = 0;
                lp.topMargin = 0;
                lp.bottomMargin = 0;
                btn.setLayoutParams(lp);
            }
        }
    }
    // The IME can consume over half a short landscape window. Keep the action row on screen.
    void form(AlertDialog d, EditText edit, boolean upper) {
        View decor = d.getWindow().getDecorView();
        LinearLayout heading = decor.findViewWithTag("heading");
        if (heading == null)
            return;
        Rect bounds = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        boolean shortForm = !upper && bounds.height() < dp(468) && bounds.width() > bounds.height();
        TextView brief = heading.findViewWithTag("brief");
        if (brief == null && !shortForm || brief != null && (brief.getVisibility() == View.VISIBLE) == shortForm)
            return;
        if (brief == null) {
            brief = label(m.currentTitle, black, 15, ink);
            brief.setTag("brief");
            brief.setSingleLine(true);
            brief.setEllipsize(TextUtils.TruncateAt.END);
            brief.setAccessibilityHeading(true);
            heading.addView(brief, -1, -2);
        }
        for (int i = 0; i < heading.getChildCount(); i++) {
            View child = heading.getChildAt(i);
            child.setVisibility((child == brief) == shortForm ? View.VISIBLE : View.GONE);
        }
        heading.setPadding(margin, dp(shortForm ? 5 : 19), margin, dp(shortForm ? 3 : 12));
        edit.setPadding(dp(15), dp(shortForm ? 6 : 12), dp(15), dp(shortForm ? 6 : 12));
        edit.setMinimumHeight(dp(shortForm ? 44 : 53));
        Button button = d.getButton(-1);
        if (button != null && button.getParent() instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) button.getParent();
            int barH = dp(shortForm ? 56 : 72);
            group.setPadding(dp(12), dp(shortForm ? 4 : 12), dp(12), dp(shortForm ? 4 : 12));
            group.setMinimumHeight(barH);
            if (group.getLayoutParams() != null) {
                group.getLayoutParams().height = barH;
                group.setLayoutParams(group.getLayoutParams());
            }
            if (group.getParent() instanceof ViewGroup) {
                ViewGroup panel = (ViewGroup) group.getParent();
                panel.setMinimumHeight(barH);
                if (panel.getLayoutParams() != null) {
                    panel.getLayoutParams().height = barH;
                    panel.setLayoutParams(panel.getLayoutParams());
                }
            }
        }
    }
    static void keyboard(EditText edit) {
        edit.post(() -> {
            if (edit.isAttachedToWindow() && edit.hasWindowFocus() && edit.hasFocus()
                    && edit.getShowSoftInputOnFocus())
                edit.getContext().getSystemService(android.view.inputmethod.InputMethodManager.class)
                        .showSoftInput(edit, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
    }
    void styleInput(EditText edit) {
        edit.setTextColor(ink);
        edit.setHintTextColor(night ? soft : 0xff5d7189);
        edit.setTextSize(16);
        edit.setTypeface(bold);
        edit.setBackground(shape(night ? 0xff121722 : WHITE, 16, SEA));
        edit.setPadding(dp(15), dp(12), dp(15), dp(12));
        edit.setMinimumHeight(dp(53));
    }
}
