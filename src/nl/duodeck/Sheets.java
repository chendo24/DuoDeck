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
    final float density;
    final int margin;
    java.lang.ref.WeakReference<View> welcomeArt = new java.lang.ref.WeakReference<>(null);
    Sheets(Main m) {
        this.m = m;
        density = m.getResources().getDisplayMetrics().density;
        margin = dp(21);
    }
    int dp(float value) {
        return Math.round(value * density);
    }
    static String symbol(String key) {
        String k = key.toLowerCase(Locale.ROOT);
        if (k.contains("favoriet"))
            return "liked";
        if (k.contains("zoek") || k.contains("controleren"))
            return "search";
        if (k.contains("sleutel") || k.contains("code"))
            return "lock";
        if (k.contains("thema"))
            return "moon";
        if (k.contains("scherm"))
            return "screen";
        if (k.contains("toevoegen"))
            return "add";
        if (k.contains("torbox") || k.contains("account") || k.contains("startpakket"))
            return "box";
        if (k.contains("link") || k.contains("magnet") || k.contains("torznab"))
            return "link";
        if (k.contains("bron") || k.contains("map") || k.contains("lokaal"))
            return "folder";
        if (k.contains("download") || k.contains("bestand") || k.contains("opslaan"))
            return "download";
        if (k.contains("bediening") || k.contains("systeem"))
            return "pad";
        if (k.contains("duodeck"))
            return "menu";
        return "grid";
    }
    static int tone(String s) {
        switch (s) {
            case "search":
            case "link":
                return 0xff417fe3;
            case "lock":
            case "box":
                return 0xff7060d8;
            case "folder":
                return 0xffe99124;
            case "liked":
                return 0xffec5076;
            case "screen":
            case "menu":
                return 0xff3f577a;
            default:
                return 0xff00a389;
        }
    }
    GradientDrawable shape(int color, float radius, int border) {
        GradientDrawable r = new GradientDrawable();
        r.setColor(color);
        r.setCornerRadius(dp(radius));
        if (border != 0)
            r.setStroke(dp(2), border);
        return r;
    }
    StateListDrawable choices(boolean primary) {
        StateListDrawable b = new StateListDrawable();
        int bg = primary ? SEA : button;
        b.addState(new int[] {android.R.attr.state_pressed},
                shape(primary ? 0xff006455 : (night ? 0xff1a5958 : 0xffb3efe1), 22, 0xff22cdb0));
        b.addState(new int[] {android.R.attr.state_focused},
                shape(primary ? 0xff00564e : (night ? 0xff154e50 : 0xffd0fff2), 22, 0xff14bc9a));
        b.addState(new int[0], shape(bg, 22, 0));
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
            else {
                int color = tone(iconName);
                c.drawRoundRect(
                        0, 0, s, s, s * .34f, s * .34f, gradient(0, 0, s, s, mix(color, WHITE, .14f), color));
                icon(c, iconName, s / 2, s / 2, s * .6f, WHITE);
            }
        }
    }
    View head(String title, Game g) {
        boolean welcome = title.startsWith("Welkom");
        LinearLayout container = line(true);
        container.setPadding(margin, dp(19), margin, dp(12));
        LinearLayout heading = line(false);
        container.addView(heading, -1, -2);
        if (welcome) {
            View art = new View(m) {
                @Override
                protected void onDraw(Canvas c) {
                    int s = getWidth();
                    for (int i = 0; i < 3; i++) {
                        Game game = new Game(
                                new String[] {"Annalog", "Pocket Dragster", "Waternet"}[i], "GB", "");
                        float x = dp(17 + i * 20), y = i == 1 ? dp(18) : dp(23);
                        float r = dp(15);
                        c.save();
                        c.rotate((i - 1) * 11, x, y);
                        pill(c, x - r - 3, y - r - 3, 2 * r + 6, 2 * r + 6, dp(7), WHITE);
                        cover(c, game, new RectF(x - r, y - r, x + r, y + r), dp(6));
                        c.restore();
                    }
                }
            };
            heading.addView(art, dp(76), dp(43));
            welcomeArt = new java.lang.ref.WeakReference<>(art);
        } else
            heading.addView(new Glyph(title, g), dp(g == null ? 38 : 68), dp(g == null ? 38 : 68));
        LinearLayout labels = line(true);
        labels.setPadding(dp(13), 0, 0, 0);
        TextView headingText = label(title, display, g == null ? 23 : 22, ink);
        headingText.setMaxLines(2);
        headingText.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(headingText, -1, -2);
        if (g != null) {
            String meta = Showcase.console(g.system);
            if (!g.region.equals("—"))
                meta += "   ·   " + g.region;
            if (!g.language.equals("—"))
                meta += "   ·   " + g.language;
            meta += "   ·   " + (g.licence.equals("Niet opgegeven") ? "Licentie onbekend" : g.licence);
            TextView detail = label(meta, bold, 13, soft);
            detail.setPadding(0, dp(5), 0, 0);
            detail.setMaxLines(2);
            labels.addView(detail, -1, -2);
        }
        heading.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        if (g != null && !g.description.isEmpty()) {
            TextView desc = label(g.description, body, 15, soft);
            desc.setMaxLines(3);
            desc.setEllipsize(TextUtils.TruncateAt.END);
            desc.setPadding(0, dp(13), 0, dp(2));
            container.addView(desc, -1, -2);
        }
        if (title.equals("TorBox koppelen") || title.equals("Bronnen")
                || title.equals("Zoek in actieve bronnen") || title.equals("Plak je bronlink")) {
            String info = title.startsWith("Plak")
                    ? "Plak een HTTPS-link of een DuoDeck-pakketlink. Je ziet eerst een voorbeeld."
                    : title.startsWith("TorBox") ? "Koppel je eigen account. Je bevestigt elke download zelf."
                    : title.startsWith("Zoek")   ? "Zoek op spel, maker of systeem."
                                                 : "Kies een bron om deze te testen of te beheren.";
            TextView sub = label(info, body, 15, soft);
            sub.setPadding(0, dp(12), 0, 0);
            container.addView(sub, -1, -2);
        }
        return container;
    }
    AlertDialog.Builder builder(String title, Game game) {
        return new AlertDialog
                .Builder(m,
                        night ? android.R.style.Theme_Material_Dialog_Alert
                              : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setCustomTitle(head(title, game))
                .setNegativeButton("Terug", null);
    }
    BaseAdapter rows(List<String> labels, boolean games) {
        return new BaseAdapter() {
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
                LinearLayout row = line(false);
                row.setPadding(dp(12), dp(7), dp(12), dp(7));
                row.setMinimumHeight(dp(48));
                String[] parts = labels.get(i).split("\n", 2);
                String name = parts[0].replace("＋   ", "").replace("★   ", "").replace("☆   ", "");
                String glyph = games && i < labels.size() - 1 && !name.contains("zoeken")
                            ? "download" : name;
                row.addView(new Glyph(glyph, null), dp(29), dp(29));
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
        w.setBackgroundDrawable(shape(panel, 25, night ? 0xff334763 : WHITE));
        w.setDimAmount(.43f);
        Rect frame = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        w.setLayout(Math.min(dp(504), frame.width() - dp(32)), WindowManager.LayoutParams.WRAP_CONTENT);
        TextView message = d.findViewById(android.R.id.message);
        if (message != null) {
            message.setTypeface(body);
            message.setTextSize(15);
            message.setTextColor(soft);
            message.setLineSpacing(dp(2), 1);
            message.setPadding(margin, dp(3), margin, dp(8));
        }
        ListView list = d.getListView();
        if (list != null) {
            list.setDivider(null);
            list.setSelector(shape(night ? 0xff144c4d : 0xffd5fff1, 15, night ? 0xff45e9c1 : 0xff11b798));
            list.setDrawSelectorOnTop(false);
            list.setPadding(dp(12), dp(2), dp(12), dp(3));
            list.setVerticalScrollBarEnabled(true);
            list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            list.setDividerHeight(dp(1));
            list.post(() -> {
                if (d == m.current && d.isShowing()
                        && (d.getCurrentFocus() == null
                                || (list.hasFocus()
                                        && list.getSelectedItemPosition() == AdapterView.INVALID_POSITION)))
                    selectRow(list, Math.max(0, list.getSelectedItemPosition()));
            });
        }
        for (int i = -3; i < 0; i++) {
            Button btn = d.getButton(i);
            if (btn == null || btn.getVisibility() != View.VISIBLE)
                continue;
            if (btn.getParent() instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) btn.getParent();
                group.setBackground(null);
                group.setPadding(dp(9), dp(7), dp(9), dp(8));
                group.setClipChildren(false);
                group.setMinimumHeight(dp(60));
            }
            btn.setStateListAnimator(null);
            btn.setAllCaps(false);
            btn.setTypeface(black);
            btn.setTextSize(14);
            btn.setTextColor(i == -1 ? WHITE : ink);
            btn.setBackground(choices(i == -1));
            btn.setPadding(dp(14), 0, dp(14), 0);
            btn.setMinimumWidth(dp(70));
            btn.setMinWidth(dp(70));
            btn.setMinHeight(dp(39));
            btn.setMinimumHeight(dp(39));
            if (btn.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btn.getLayoutParams();
                lp.setMargins(dp(4), 0, dp(4), 0);
                lp.height = dp(42);
                btn.setLayoutParams(lp);
            }
        }
    }
    void styleInput(EditText edit) {
        edit.setTextColor(ink);
        edit.setHintTextColor(night ? soft : 0xff5d7189);
        edit.setTextSize(16);
        edit.setTypeface(bold);
        edit.setBackground(shape(night ? 0xff0c1726 : 0xffeef6f7, 16, 0xff11b798));
        edit.setPadding(dp(15), dp(12), dp(15), dp(12));
        edit.setMinimumHeight(dp(53));
    }
}
