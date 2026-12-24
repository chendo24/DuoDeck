package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Lower screen controls on Retroid Pocket Duo / dual-screen Android devices.
 * Owns deterministic D-pad scrolling with silky 60/120Hz ListGlide physics, adaptive
 * fit-all-in-view menu density (zero unnecessary scroll on compact Duo screens), unmistakable
 * luminous double-ring focus on footer buttons, retro console icon plates, live accordion
 * Downloads rows, and a proportional Nintendo eShop / Steam Deck Store Command Deck.
 */
final class Remote extends FrameLayout {
    final AlertDialog dialog;
    final boolean nightTheme = night;
    final float density;
    int position;
    int buttonFocus = -1;
    AdapterView.OnItemSelectedListener selection;
    ListView choices;
    Motion.ListGlide choicesGlide;
    int lastListHeight;
    TextView header;
    TextView accept;
    TextView mediaPill;
    boolean autoFooterFocus;
    BaseAdapter adapter;
    ViewTreeObserver.OnGlobalFocusChangeListener listener;
    final Map<Button, TextView> buttons = new HashMap<>();
    final List<Button> actionOrder = new ArrayList<>();
    ScrollView topScroll;
    View.OnLayoutChangeListener topScrollLayoutListener;
    EditText activeEdit;

    // Controller-navigable tactile keyboard state (for Duo Search & text inputs)
    final List<List<TextView>> kbGrid = new ArrayList<>();
    LinearLayout kbBox;
    TextView kbPreview;
    android.text.TextWatcher kbWatcher;
    int kbRow = -1, kbCol = 0, kbMode = 0, kbLetterStart = 0;
    boolean kbSearch;

    // Bespoke Store Command Deck & Dual-Screen GameInfo state
    boolean storeDeck;
    boolean gameInfoDeck;
    int storeSlot = 0; // 0 = Hero CTA, 1 = Favoriet, 2 = Bronnen/Spelinfo, 3 = Map & opties
    int storeBackingRow = -1;
    LinearLayout storeBody;
    View heroCard;
    final View[] bentoCards = new View[3];

    static final class ChoiceHolder {
        final LinearLayout root;
        final ChoiceGlyph glyph;
        final TextView title, sub, pill, chev;
        ChoiceHolder(LinearLayout r, ChoiceGlyph g, TextView t, TextView s, TextView p, TextView c) {
            root = r;
            glyph = g;
            title = t;
            sub = s;
            pill = p;
            chev = c;
        }
    }

    static final class ChoiceGlyph extends View {
        String kind = "grid";
        ChoiceGlyph(Context ctx) {
            super(ctx);
            setFocusable(false);
            setDefaultFocusHighlightEnabled(false);
        }
        void setKind(String next) {
            if (!Objects.equals(kind, next)) {
                kind = next;
                invalidate();
            }
        }
        @Override
        protected void onDraw(Canvas c) {
            float s = getWidth();
            if (s <= 0f)
                return;
            if (kind.startsWith("sys:") && ConsoleIcons.get(kind.substring(4)) != null) {
                int col = Sheets.tone(kind);
                RectF boxR = new RectF(1f, 1f, s - 1f, s - 1f);
                c.drawRoundRect(boxR, s * .28f, s * .28f,
                        fill(night ? mix(0xff1e273c, col, .22f) : mix(WHITE, col, .10f)));
                stroke(c, boxR, s * .28f, Math.max(1.2f, s * .045f),
                        mix(col, WHITE, night ? .20f : .35f));
                ConsoleIcons.draw(c, kind.substring(4), s / 2f, s / 2f, s * .76f);
            } else {
                float mid = s / 2f;
                c.drawRoundRect(0, 0, s, s, mid * .55f, mid * .55f, fill(Sheets.tone(kind)));
                icon(c, kind, mid, mid, mid * 1.16f, WHITE);
            }
        }
    }

    static void sync(Main m, boolean upper) {
        AlertDialog d = m.current;
        SoloPage.sync(m);
        Window w = d.getWindow();
        boolean richDuo = m.gameInfoMgr != null && m.gameInfoMgr.visible();
        boolean hide = upper && (d.getListView() != null || richDuo);
        WindowManager.LayoutParams p = w.getAttributes();
        w.getDecorView().setAlpha(hide ? 0 : 1);
        p.dimAmount = upper || SoloPage.get(d) != null ? 0 : .43f;
        if (hide)
            p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else
            p.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        w.setAttributes(p);
        if (d.getListView() == null) {
            boolean soloFullInfo = m.gameInfoMgr != null && m.gameInfoMgr.visible()
                    && m.gameInfoMgr.soloFullScreenMounted;
            if (soloFullInfo) {
                if (!upper)
                    m.gameInfoMgr.mountSoloFullScreen();
                return;
            }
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

    int dp(float n) {
        return Math.round(n * density);
    }

    int listGapPx(int count) {
        if (Main.live != null && ((Main.live.downloadsMgr != null && Main.live.downloadsMgr.visible())
                || (Main.live.libraryMgr != null && Main.live.libraryMgr.visible())))
            return dp(3);
        return count >= 5 ? dp(4) : dp(6);
    }

    Remote(Context context, AlertDialog d) {
        super(context);
        dialog = d;
        density = context.getResources().getDisplayMetrics().density;
        setClickable(true);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setDefaultFocusHighlightEnabled(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setBackgroundColor(night ? 0xff090c14 : 0xfff3f0e8);

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(true);
        box.setClipToPadding(true);
        box.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable boxBg = round(panel, 18);
        boxBg.setStroke(dp(1.2f), border);
        box.setBackground(boxBg);

        Main m = Main.live;
        boolean isGameInfo = m != null && m.gameInfoMgr != null && m.gameInfoMgr.visible();
        int screenH = context.getResources().getDisplayMetrics().heightPixels;
        int confirmH = Math.min(dp(236), Math.max(dp(180), screenH - dp(24)));
        LayoutParams layout = new LayoutParams(-1, d.getListView() == null && !isGameInfo ? confirmH : -1, Gravity.CENTER);
        layout.setMargins(dp(10), dp(8), dp(10), dp(8));
        addView(box, layout);

        ListView list = d.getListView();
        LinearLayout headerBar = new LinearLayout(context);
        headerBar.setOrientation(LinearLayout.HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        header = label("", ink, 14.5f);
        header.setSingleLine(true);
        header.setEllipsize(TextUtils.TruncateAt.START);
        header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), 0, dp(6), dp(2));
        headerBar.addView(header, new LinearLayout.LayoutParams(0, dp(26), 1));
        box.addView(headerBar, -1, dp(28));

        View stripe = new View(context) {
            protected void onDraw(Canvas c) {
                famicomStripe(c, 0, 0, getWidth(), getHeight());
            }
        };
        LinearLayout.LayoutParams stripeLp = new LinearLayout.LayoutParams(-1, dp(2.5f));
        stripeLp.bottomMargin = dp(6);
        box.addView(stripe, stripeLp);

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        row.setClipToPadding(false);

        boolean isStore = !isGameInfo && list != null && list.getCount() > 0 && m != null
                && m.store != null && m.currentGame != null && m.versions == null
                && m.store.edition == m.currentGame
                && !"Kies bestand".equals(m.currentTitle) && !"Kies bron".equals(m.currentTitle);

        if (isStore || isGameInfo) {
            // Visible, clickable dynamic controller shortcut pill ([X] Foto's / [Y] Foto's) right in the header!
            mediaPill = label(m.controls.mediaLabel() + "  Foto's",
                    night ? WHITE : SEA, 11.5f);
            mediaPill.setPadding(dp(9), dp(2), dp(9), dp(2));
            GradientDrawable mpBg = round(night ? 0xff2b161c : 0xffffeef0, 10);
            mpBg.setStroke(dp(1), night ? 0xff6b2633 : 0xfff3aeb6);
            mediaPill.setBackground(mpBg);
            mediaPill.setSoundEffectsEnabled(false);
            Motion.pressable(mediaPill, .94f);
            mediaPill.setOnClickListener(v -> {
                if (isGameInfo && m.gameInfoMgr != null)
                    m.gameInfoMgr.openLightbox();
                else
                    MediaLightbox.openForGame(m, m.currentGame);
            });
            headerBar.addView(mediaPill, -2, dp(24));
        }

        if (isGameInfo) {
            gameInfoDeck = true;
            header.setText("Winkel   ›   " + Systems.label(m.gameInfoMgr.store.base.system) + "   ›   Spelgegevens");
            box.addView(m.gameInfoMgr.buildDuoPanel(context), new LinearLayout.LayoutParams(-1, 0, 1));
        } else if (isStore) {
            storeDeck = true;
            position = Math.max(0, Math.min(list.getCount() - 1, Math.max(m.option, list.getSelectedItemPosition())));
            storeBackingRow = position;
            storeSlot = position == 0 && m.store.lastDuoSlot == 2 ? 2 : listRowToStoreSlot(position);
            header.setText("Winkel   ›   " + Systems.label(m.currentGame.system));
            storeBody = new LinearLayout(context);
            storeBody.setOrientation(LinearLayout.VERTICAL);
            storeBody.setGravity(Gravity.CENTER_VERTICAL);
            storeBody.setPadding(dp(2), dp(2), dp(2), dp(4));
            box.addView(storeBody, new LinearLayout.LayoutParams(-1, 0, 1));
            rebuildStoreDeck();
            selection = new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> v) {
                }
                public void onItemSelected(AdapterView<?> v, View child, int i, long id) {
                    if (i >= 0 && i < list.getCount() && valid()) {
                        position = i;
                        m.option = i;
                        if (m.nav.page != null)
                            m.nav.page.row = i;
                        if (i != storeBackingRow) {
                            storeBackingRow = i;
                            storeSlot = listRowToStoreSlot(i);
                            rebuildStoreDeck();
                        }
                        redrawTop();
                    }
                }
            };
            list.setOnItemSelectedListener(selection);
        } else if (list != null && list.getCount() > 0) {
            position = Math.max(0, Math.min(list.getCount() - 1,
                    Math.max(m != null ? m.option : 0, list.getSelectedItemPosition())));
            header.setText(counter(position, list.getCount()));
            choices = new ListView(context) {
                @Override
                protected void dispatchDraw(Canvas c) {
                    super.dispatchDraw(c);
                    int w = getWidth(), h = getHeight();
                    if (w <= 0 || h <= 0)
                        return;
                    if (canScrollVertically(-1))
                        Motion.drawEdgeFade(c, 0, 0, w, dp(14), panel, true, .90f);
                    if (canScrollVertically(1))
                        Motion.drawEdgeFade(c, 0, h - dp(16), w, dp(16), panel, false, .92f);
                }
            };
            choices.setDivider(null);
            choices.setDividerHeight(listGapPx(list.getCount()));
            choices.setPadding(dp(2), dp(2), dp(2), dp(4));
            choices.setClipChildren(true);
            choices.setClipToPadding(true);
            choices.setVerticalFadingEdgeEnabled(false);
            choices.setHorizontalFadingEdgeEnabled(false);
            choices.setSoundEffectsEnabled(false);
            choices.setSelector(android.R.color.transparent);
            choicesGlide = new Motion.ListGlide(choices, this::updateVisibleHighlights);
            choices.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int nh = b - t;
                if (nh > 0 && nh != lastListHeight && valid() && adapter != null) {
                    lastListHeight = nh;
                    choices.setDividerHeight(listGapPx(adapter.getCount()));
                    adapter.notifyDataSetChanged();
                    scrollChoiceIntoView(position, true);
                }
            });

            adapter = new BaseAdapter() {
                public int getViewTypeCount() {
                    return 4;
                }
                public int getItemViewType(int i) {
                    if (Main.live != null && Main.live.downloadsMgr != null && Main.live.downloadsMgr.visible())
                        return 1;
                    if (Main.live != null && Main.live.libraryMgr != null && Main.live.libraryMgr.visible())
                        return 3;
                    if (Main.live != null && dialog == Main.live.modeDialog && (i == 0 || i == 1))
                        return 2;
                    return 0;
                }
                public boolean isEnabled(int i) {
                    return i >= 0 && i < list.getCount() && list.getAdapter().isEnabled(i);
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
                public View getView(int i, View convert, ViewGroup parent) {
                    boolean hot = isEnabled(i) && i == position && buttonFocus < 0;
                    int type = getItemViewType(i);
                    if (type == 1) {
                        View dv = Main.live.downloadsMgr.buildRowView(context, i, hot, true);
                        dv.setTag(i);
                        return dv;
                    }
                    if (type == 3) {
                        View lv = Main.live.libraryMgr.buildRowView(context, i, hot, true);
                        lv.setTag(i);
                        return lv;
                    }
                    int count = getCount();
                    int gap = listGapPx(count);
                    int free = choices.getHeight() > dp(60)
                            ? choices.getHeight() - choices.getPaddingTop() - choices.getPaddingBottom()
                            : Math.max(dp(160), context.getResources().getDisplayMetrics().heightPixels - dp(122));
                    // Adaptive fit-all-in-view: menus with <= 8 items fit 100% cleanly on Duo without scrolling or clipped rows!
                    int visibleRows;
                    if (count <= 8) {
                        int fitCell = (free - Math.max(0, count - 1) * gap) / Math.max(1, count);
                        visibleRows = fitCell >= dp(36) ? count : Math.max(1, (free + gap) / (dp(44) + gap));
                    } else {
                        visibleRows = Math.max(4, Math.min(6, (free + gap) / (dp(48) + gap)));
                    }
                    int rawCell = (free - Math.max(0, visibleRows - 1) * gap) / Math.max(1, visibleRows);
                    int maxCap = dp(count <= 3 ? 96 : count == 4 ? 76 : count <= 6 ? 62 : 52);
                    int cell = Math.max(dp(36), Math.min(maxCap, rawCell));
                    boolean compactRow = cell < dp(48);

                    if (type == 2) {
                        LinearLayout line = new LinearLayout(context);
                        line.setGravity(Gravity.CENTER_VERTICAL);
                        line.setMinimumHeight(Math.max(dp(42), cell));
                        int pad = Math.max(dp(4), Math.min(dp(8), (cell - dp(32)) / 2));
                        line.setPadding(dp(12), pad, dp(12), pad);
                        GradientDrawable shape = round(hot ? (night ? 0xff2b161c : 0xfffff1f2) : surface, 13);
                        shape.setStroke(dp(hot ? 2 : 1), hot ? tint : border);
                        line.setBackground(shape);
                        DisplayChoice.bind(Main.live, dialog, i, line, true);
                        return line;
                    }

                    ChoiceHolder h;
                    if (convert != null && convert.getTag() instanceof ChoiceHolder) {
                        h = (ChoiceHolder) convert.getTag();
                    } else {
                        LinearLayout line = new LinearLayout(context);
                        line.setGravity(Gravity.CENTER_VERTICAL);
                        ChoiceGlyph glyph = new ChoiceGlyph(context);
                        line.addView(glyph, dp(34), dp(34));
                        LinearLayout copy = new LinearLayout(context);
                        copy.setOrientation(LinearLayout.VERTICAL);
                        copy.setPadding(dp(11), 0, dp(6), 0);
                        TextView titleV = label("", ink, 15);
                        titleV.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        titleV.setEllipsize(TextUtils.TruncateAt.END);
                        titleV.setIncludeFontPadding(false);
                        copy.addView(titleV, -1, -2);
                        TextView subV = label("", soft, 11.5f);
                        subV.setTypeface(body);
                        subV.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        subV.setSingleLine(true);
                        subV.setEllipsize(TextUtils.TruncateAt.END);
                        subV.setIncludeFontPadding(false);
                        subV.setPadding(0, dp(1.5f), 0, 0);
                        copy.addView(subV, -1, -2);
                        line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
                        TextView pillV = label("", WHITE, 11.5f);
                        pillV.setPadding(dp(9), 0, dp(9), 0);
                        line.addView(pillV, -2, dp(26));
                        TextView chevV = label("›", soft, 20);
                        chevV.setTag("chev");
                        line.addView(chevV, dp(24), dp(28));
                        h = new ChoiceHolder(line, glyph, titleV, subV, pillV, chevV);
                        line.setTag(h);
                    }

                    String[] parts = getItem(i).toString().split("\n", 2);
                    String action = parts[0].replace("＋   ", "").replace("☆   ", "").replace("★   ", "");
                    boolean choice = Main.live != null
                            && ("Zichtbare platformen".equals(Main.live.currentTitle)
                                    || "Bronnen".equals(Main.live.currentTitle)
                                    || "Downloadmethode".equals(Main.live.currentTitle)
                                    || "Sorteren & filteren".equals(Main.live.currentTitle))
                            && (action.endsWith("   ·   Aan") || action.endsWith("   ·   Uit"));
                    boolean on = choice && action.endsWith("   ·   Aan");
                    String headline = choice ? action.split("   ·   ", 2)[0] : action;
                    String kind = Sheets.symbol(action);

                    h.root.setAlpha(isEnabled(i) ? 1f : .52f);
                    h.root.setMinimumHeight(cell);
                    int vPad = Math.max(dp(3), Math.min(dp(8), (cell - dp(compactRow ? 26 : 34)) / 2));
                    h.root.setPadding(dp(12), vPad, dp(10), vPad);
                    GradientDrawable shape = round(hot ? (night ? 0xff2b161c : 0xfffff1f2) : surface, 13);
                    shape.setStroke(dp(hot ? 2 : 1), hot ? tint : border);
                    h.root.setBackground(shape);

                    int iconSz = dp(compactRow ? 28 : 34);
                    ViewGroup.LayoutParams glp = h.glyph.getLayoutParams();
                    if (glp.width != iconSz) {
                        glp.width = iconSz;
                        glp.height = iconSz;
                        h.glyph.setLayoutParams(glp);
                    }
                    h.glyph.setKind(kind);

                    boolean showSub = parts.length > 1 && cell >= dp(43);
                    h.title.setText(headline);
                    h.title.setTextColor(ink);
                    h.title.setTextSize(compactRow ? 13.5f : 15f);
                    h.title.setMaxLines(showSub ? 1 : 2);
                    if (showSub) {
                        h.sub.setText(parts[1].replace("\n", "  ·  "));
                        h.sub.setTextColor(soft);
                        h.sub.setTextSize(compactRow ? 10.5f : 11.5f);
                        h.sub.setVisibility(VISIBLE);
                    } else {
                        h.sub.setVisibility(GONE);
                    }

                    if (choice) {
                        h.pill.setText(on ? "Aan" : "Uit");
                        h.pill.setTextColor(on ? WHITE : soft);
                        h.pill.setBackground(round(on ? OK : Scene.button, 11));
                        h.pill.setVisibility(VISIBLE);
                        h.chev.setVisibility(GONE);
                    } else {
                        h.pill.setVisibility(GONE);
                        h.chev.setVisibility(VISIBLE);
                        h.chev.setTextColor(hot ? tint : soft);
                    }
                    return h.root;
                }
            };
            choices.setAdapter(adapter);
            choices.post(() -> {
                if (valid()) {
                    scrollChoiceIntoView(position, true);
                    updateVisibleHighlights();
                }
            });
            final boolean[] touchScrolling = {false};
            choices.setOnScrollListener(new AbsListView.OnScrollListener() {
                public void onScroll(AbsListView v, int first, int visible, int total) {
                }
                public void onScrollStateChanged(AbsListView view, int state) {
                    if (state == SCROLL_STATE_TOUCH_SCROLL) {
                        touchScrolling[0] = true;
                        if (choicesGlide != null)
                            choicesGlide.cancel();
                        return;
                    }
                    if (state != SCROLL_STATE_IDLE || !touchScrolling[0] || !valid() || view.getChildCount() == 0)
                        return;
                    touchScrolling[0] = false;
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
                        if (target >= first && target <= last && target < view.getCount()) {
                            position = target;
                            if (Main.live != null) {
                                Main.live.option = target;
                                if (Main.live.nav.page != null)
                                    Main.live.nav.page.row = target;
                            }
                            Sheets.selectRow(list, target);
                            header.setText(counter(target, list.getCount()));
                            updateVisibleHighlights();
                            redrawTop();
                        }
                    }
                }
            });
            choices.setOnItemClickListener((v, child, i, id) -> {
                if (!valid())
                    return;
                if (adapter.isEnabled(i) && choices.isEnabled()) {
                    buttonFocus = -1;
                    position = i;
                    activate();
                }
            });
            box.addView(choices, new LinearLayout.LayoutParams(-1, 0, 1));
            selection = new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> v) {
                }
                public void onItemSelected(AdapterView<?> v, View child, int i, long id) {
                    if (i >= 0 && i < list.getCount() && i != position)
                        setPosition(i, header);
                }
            };
            list.setOnItemSelectedListener(selection);
        } else {
            header.setText(Main.live.nav.trail(Main.live.nav.page, true));
            String title = Main.live.currentTitle;
            TextView mid = label(title.startsWith("Zoek") ? "Voer je zoekopdracht in."
                            : "Inloggen bij TorBox".equals(title)
                            ? "Open TorBox Instellingen of plak je API-sleutel boven."
                            : title.startsWith("TorBox-account gecontroleerd")
                            ? "Je TorBox-account is actief en klaar voor gebruik."
                            : title.startsWith("TorBox-controle")
                            ? "Controleer je verbinding of koppel je sleutel opnieuw."
                            : title.equals("Welkom bij DuoShop")
                            ? "Koppel één keer je TorBox-sleutel om direct te downloaden."
                            : title.equals("Bronnen controleren") || title.equals("BlueRoms")
                            ? "Je voegt alleen de lijst toe. Een spel download je zelf vanuit de winkel."
                            : title.startsWith("Lokaal") ? "Controleer de map en bestandsnaam boven."
                            : title.contains("toegang")  ? "Controleer de rechten voordat je verdergaat."
                                                         : "Bevestig of ga terug.",
                    soft, 16);
            mid.setTypeface(body);
            EditText edit = d.getWindow().getDecorView().findViewWithTag("input");
            activeEdit = edit;
            if (edit != null) {
                layout.height = -1;
                box.setLayoutParams(layout);
                if ("Inloggen bij TorBox".equals(title)) {
                    LinearLayout quick = new LinearLayout(context);
                    quick.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, dp(44));
                    qlp.bottomMargin = dp(4);
                    box.addView(quick, qlp);
                    TextView openTb = button(quick, "TorBox Instellingen  ›", true,
                            () -> TorBoxSetup.launchInApp(Main.live, TorBoxSetup.SETTINGS_URL));
                    GradientDrawable tbBg = round(0xff6d5bd0, 12);
                    openTb.setBackground(tbBg);
                    TextView pasteTb = button(quick, "Sleutel plakken", false, () -> {
                        try {
                            android.content.ClipboardManager cm =
                                    Main.live.getSystemService(android.content.ClipboardManager.class);
                            android.content.ClipData clip = cm == null ? null : cm.getPrimaryClip();
                            CharSequence raw = clip == null || clip.getItemCount() == 0
                                    ? null : clip.getItemAt(0).getText();
                            if (raw != null && raw.toString().trim().length() >= 12) {
                                String v = raw.toString().trim();
                                edit.setText(v);
                                edit.setSelection(v.length());
                                Main.live.playSfx(SoundEngine.FAV_ON);
                                Main.live.toast("API-sleutel geplakt — druk op Koppelen ✓");
                            } else {
                                Main.live.toast("Klembord bevat nog geen TorBox API-sleutel.");
                            }
                        } catch (Exception ignored) {
                            Main.live.toast("Klembord kon niet worden gelezen.");
                        }
                    });
                    openTb.setTag("quickTb");
                    pasteTb.setTag("quick");
                    quick.setTag("tbQuickRow");
                }
                keys(context, box, edit, 0, title.startsWith("Zoek"));
            } else
                box.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));
            View msg = d.findViewById(android.R.id.message);
            ScrollView scroll = null;
            for (ViewParent vp = msg == null ? null : msg.getParent(); vp != null; vp = vp.getParent()) {
                if (vp instanceof ScrollView) {
                    scroll = (ScrollView) vp;
                    break;
                }
            }
            if (scroll != null) {
                final ScrollView foundScroll = scroll;
                topScroll = foundScroll;
                LinearLayout arrows = new LinearLayout(context);
                arrows.setGravity(Gravity.CENTER);
                box.addView(arrows, -1, dp(48));
                button(arrows, "▲   Lees terug", false, () -> foundScroll.pageScroll(FOCUS_UP));
                button(arrows, "▼   Lees verder", false, () -> foundScroll.pageScroll(FOCUS_DOWN));
                Runnable syncArrows = () -> arrows.setVisibility(
                        foundScroll.canScrollVertically(-1) || foundScroll.canScrollVertically(1) ? VISIBLE : GONE);
                topScrollLayoutListener = (v, l, t, r, b, ol, ot, or, ob) -> foundScroll.post(syncArrows);
                foundScroll.addOnLayoutChangeListener(topScrollLayoutListener);
                foundScroll.post(syncArrows);
            }
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(48));
        rowLp.topMargin = dp(4);
        box.addView(row, rowLp);
        for (int id : new int[] {-3, -2, -1}) {
            Button b = d.getButton(id);
            if (b != null && b.getVisibility() == VISIBLE) {
                actionOrder.add(b);
                buttons.put(b,
                        button(row, ((choices != null || storeDeck || gameInfoDeck) && id == -2 ? "B   " : "") + b.getText().toString(),
                                id == -1, () -> b.performClick()));
            }
        }
        if (choices != null || storeDeck || gameInfoDeck) {
            accept = button(row, gameInfoDeck ? "A   Openen" : "A   Bevestigen", true, this::activate);
            profile();
            // Skip leading disabled rows cleanly; if every row is disabled (e.g. empty Downloads), focus Terug directly!
            if (choices != null && adapter != null && !adapter.isEnabled(position)) {
                int firstEn = findEnabled(position, 1);
                if (firstEn < 0)
                    firstEn = findEnabled(position - 1, -1);
                if (firstEn >= 0) {
                    position = firstEn;
                    autoFooterFocus = false;
                } else if (!actionOrder.isEmpty()) {
                    buttonFocus = 0;
                    autoFooterFocus = true;
                }
            }
        } else if (!actionOrder.isEmpty()) {
            // If an on-screen controller keyboard is active, start focus right on the keyboard (Q)!
            if (activeEdit != null && !kbGrid.isEmpty()) {
                buttonFocus = -1;
                boolean isTorBox = Main.live != null && "Inloggen bij TorBox".equals(Main.live.currentTitle);
                kbRow = isTorBox ? 0 : Math.min(kbLetterStart + 1, kbGrid.size() - 1);
                kbCol = 0;
                updateKbHighlights();
            } else {
                // Confirm / info dialogs on Duo own deterministic button focus (never leak to Presentation!).
                int def = actionOrder.size() - 1;
                String lastTxt = actionOrder.get(def).getText().toString();
                if (actionOrder.size() > 1 && ("Verwijderen".equals(lastTxt)
                        || "Loskoppelen".equals(lastTxt) || "Wissen".equals(lastTxt)))
                    def = 0;
                buttonFocus = def;
            }
        }
        Motion.noFocusHighlight(this);
        listener = (before, after) -> focus();
        dialog.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(listener);
        focus();
    }

    // -------------------------------------------------------------------------
    // Store Command Deck (Proportional Fit-All-In-View Game Store UI for Duo)
    // -------------------------------------------------------------------------

    private int listRowToStoreSlot(int listRow) {
        Main m = Main.live;
        if (m == null || m.store == null || listRow <= 0)
            return 0;
        if (m.store.alternatives == listRow)
            return 2;
        if (m.store.favIndex == listRow)
            return 1;
        int total = m.store.labels.size();
        if (listRow == total - 1)
            return 3;
        return 1;
    }

    private int storeSlotToListRow(int slot) {
        Main m = Main.live;
        if (m == null || m.store == null || slot <= 0)
            return 0;
        int total = Math.max(1, m.store.labels.size());
        if (slot == 1)
            return m.store.favIndex >= 0 ? m.store.favIndex : Math.min(1, total - 1);
        if (slot == 2)
            return m.store.alternatives >= 0 ? m.store.alternatives : 0;
        if (slot == 3)
            return total - 1;
        return 0;
    }

    private void syncStoreSelection(int slot) {
        storeSlot = Math.max(0, Math.min(3, slot));
        buttonFocus = -1;
        int rowIdx = storeSlotToListRow(storeSlot);
        storeBackingRow = rowIdx;
        position = rowIdx;
        Main m = Main.live;
        if (m != null) {
            m.option = rowIdx;
            if (m.store != null)
                m.store.lastDuoSlot = storeSlot;
            if (m.nav.page != null)
                m.nav.page.row = rowIdx;
        }
        ListView list = dialog.getListView();
        if (list != null && rowIdx >= 0 && rowIdx < list.getCount())
            Sheets.selectRow(list, rowIdx);
        focus();
        redrawTop();
    }

    private void activateStoreSlot(int slot) {
        Main m = Main.live;
        if (!valid() || m == null || m.store == null)
            return;
        Store st = m.store;
        if (slot == 0) {
            long tok = m.sound != null ? m.sound.lastPlayToken() : 0L;
            ListView list = dialog.getListView();
            if (list != null && list.getCount() > 0)
                list.performItemClick(list.getChildAt(0), 0, list.getAdapter().getItemId(0));
            else
                st.primary();
            if (m.sound != null && m.sound.lastPlayToken() == tok)
                m.playSfx(SoundEngine.SELECT);
        } else if (slot == 1) {
            st.toggleFavorite();
        } else if (slot == 2) {
            m.playSfx(SoundEngine.OPEN);
            if (st.offers.size() > 1)
                st.versions();
            else
                st.infoDetails();
        } else if (slot == 3) {
            m.playSfx(SoundEngine.OPEN);
            st.info();
        }
    }

    void rebuildStoreDeck() {
        Main m = Main.live;
        if (!storeDeck || storeBody == null || m == null || m.store == null || m.currentGame == null)
            return;
        Context ctx = getContext();
        Store st = m.store;
        Catalog.Game g = m.currentGame;
        storeBody.removeAllViews();

        // 1. HERO ACTION CARD (Full-width elevated Crimson/Emerald CTA or Live Progress)
        BackgroundRunner.Active bgAct = BackgroundRunner.active;
        Transfer.Task t = Transfer.current;
        boolean bgMatch = bgAct != null && st.base.key().equals(bgAct.entry.key);
        boolean isProgress = st.assigned() && (t != null || bgMatch);
        String btnText = st.button();
        boolean isSaved = !isProgress && "Opgeslagen".equals(btnText);
        boolean isDownload = !isProgress && !isSaved && ("Download".equals(btnText)
                || "Inloggen & Download".equals(btnText) || "In wachtrij zetten".equals(btnText)
                || "Probeer opnieuw".equals(btnText));
        boolean heroHot = storeSlot == 0 && buttonFocus < 0;

        LinearLayout hero = new LinearLayout(ctx);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(14), dp(10), dp(14), dp(10));
        int heroBg = isProgress ? surface : isSaved ? OK : isDownload ? SEA : (night ? 0xff1b2438 : surface);
        boolean solidHero = isSaved || isDownload;
        if (heroHot)
            hero.setBackground(focusFrame(heroBg, 15,
                    night ? WHITE : (solidHero ? 0xff0f172a : SEA),
                    night ? 0xff0c111d : WHITE));
        else {
            GradientDrawable heroShape = round(heroBg, 15);
            heroShape.setStroke(dp(1), solidHero ? heroBg : border);
            hero.setBackground(heroShape);
        }
        hero.setSoundEffectsEnabled(false);
        Motion.pressable(hero, .97f);
        hero.setOnClickListener(v -> {
            syncStoreSelection(0);
            activateStoreSlot(0);
        });

        LinearLayout heroTop = new LinearLayout(ctx);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        View heroIcon = new View(ctx) {
            protected void onDraw(Canvas c) {
                float s = getWidth(), mid = s / 2f;
                c.drawRoundRect(0, 0, s, s, s * .30f, s * .30f,
                        fill(solidHero ? 0x33000000 : Sheets.tone(isProgress ? "download" : Sheets.symbol(btnText))));
                icon(c, isProgress ? "download" : isSaved ? "check" : Sheets.symbol(btnText),
                        mid, mid, s * .56f, WHITE);
            }
        };
        heroTop.addView(heroIcon, dp(38), dp(38));

        LinearLayout heroCopy = new LinearLayout(ctx);
        heroCopy.setOrientation(LinearLayout.VERTICAL);
        heroCopy.setPadding(dp(12), 0, dp(8), 0);
        String headline = isProgress
                ? (bgMatch ? bgAct.summary() : t.summaryLine())
                : isSaved ? "Al in je ROM-map" : btnText;
        TextView heroTitle = label(headline, solidHero ? WHITE : ink, 17);
        heroTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        heroTitle.setSingleLine(true);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroCopy.addView(heroTitle, -1, -2);

        String subLine = isProgress
                ? (bgMatch ? (!bgAct.fileName.isEmpty() ? bgAct.fileName : bgAct.entry.title)
                        : t.file.name)
                : st.downloadSubtitle().replace("\n", "  ·  ");
        TextView heroSub = label(subLine, solidHero ? 0xe6ffffff : soft, 11.5f);
        heroSub.setTypeface(body);
        heroSub.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        heroSub.setSingleLine(true);
        heroSub.setEllipsize(TextUtils.TruncateAt.END);
        heroSub.setPadding(0, dp(1.5f), 0, 0);
        heroCopy.addView(heroSub, -1, -2);
        heroTop.addView(heroCopy, new LinearLayout.LayoutParams(0, -2, 1));

        if (isProgress) {
            TextView stop = label("Stoppen", WHITE, 12.5f);
            stop.setBackground(round(SEA, 11));
            stop.setPadding(dp(10), dp(5), dp(10), dp(5));
            heroTop.addView(stop, -2, -2);
        } else if (g.bytes > 0) {
            String sz = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
            TextView szPill = label(sz, solidHero ? WHITE : ink, 12.5f);
            szPill.setBackground(round(solidHero ? 0x33000000 : Scene.button, 11));
            szPill.setPadding(dp(10), dp(4), dp(10), dp(4));
            heroTop.addView(szPill, -2, -2);
        }
        hero.addView(heroTop, -1, -2);

        if (isProgress) {
            Downloads.SmoothBar pb = new Downloads.SmoothBar(ctx);
            pb.update(bgMatch ? bgAct.progress : t.progress, bgMatch && bgAct.indeterminate());
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, dp(7));
            plp.topMargin = dp(8);
            hero.addView(pb, plp);
        }
        heroCard = hero;
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.bottomMargin = dp(8);
        storeBody.addView(hero, heroLp);

        // 2. 3-TILE HORIZONTAL BENTO ACTION GRID (proportional weight=1 so it ALWAYS fits cleanly!)
        LinearLayout bento = new LinearLayout(ctx);
        bento.setOrientation(LinearLayout.HORIZONTAL);
        boolean starred = m.stars.contains(st.base.key());
        String favHint = m.controls.favLabel() + " · " + (starred ? "Bewaard ♥" : "Bewaar");
        String[][] tiles = {
            {starred ? "liked" : "heart", starred ? "In favorieten" : "Favoriet", favHint},
            {st.offers.size() > 1 ? "search" : "photo",
                    st.offers.size() > 1 ? "Bronnen · " + st.offers.size() : "Spelinfo",
                    st.offers.size() > 1 ? "Kies bron" : "Foto's & info"},
            {"folder", "Map & opties", Systems.folder(g.system)}
        };
        for (int i = 0; i < 3; i++) {
            final int slotIdx = i + 1;
            boolean hot = storeSlot == slotIdx && buttonFocus < 0;
            String iconKey = tiles[i][0];
            int accentCol = i == 0 ? 0xffe11d48 : i == 1 ? 0xff2563eb : 0xffd97706;

            LinearLayout tile = new LinearLayout(ctx);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(6), dp(8), dp(6), dp(8));
            int tileBg = hot ? (night ? 0xff2b161c : 0xfffff1f2)
                    : (i == 0 && starred ? (night ? 0xff24131c : 0xfffff5f7) : surface);
            if (hot)
                tile.setBackground(focusFrame(tileBg, 14,
                        night ? WHITE : SEA,
                        night ? 0xff0c111d : WHITE));
            else {
                GradientDrawable shape = round(tileBg, 14);
                shape.setStroke(dp(1), i == 0 && starred ? 0xfff43f5e : border);
                tile.setBackground(shape);
            }

            View med = new View(ctx) {
                protected void onDraw(Canvas c) {
                    float s = getWidth(), mid = s / 2f;
                    boolean fillHeart = iconKey.equals("liked");
                    int bgC = fillHeart ? 0xffe11d48
                            : iconKey.equals("heart") ? (night ? 0xff26324b : 0xffeae4d8) : accentCol;
                    c.drawRoundRect(0, 0, s, s, s * .34f, s * .34f, fill(bgC));
                    icon(c, iconKey, mid, mid, s * .56f,
                            iconKey.equals("heart") ? (night ? WHITE : 0xffe11d48) : WHITE);
                }
            };
            tile.addView(med, dp(34), dp(34));

            TextView tLabel = label(tiles[i][1], hot ? (night ? WHITE : SEA) : ink, 13);
            tLabel.setSingleLine(true);
            tLabel.setEllipsize(TextUtils.TruncateAt.END);
            tLabel.setPadding(0, dp(5), 0, dp(1));
            tile.addView(tLabel, -1, -2);

            TextView tSub = label(tiles[i][2], soft, 10.5f);
            tSub.setTypeface(body);
            tSub.setSingleLine(true);
            tSub.setEllipsize(TextUtils.TruncateAt.END);
            tile.addView(tSub, -1, -2);

            tile.setSoundEffectsEnabled(false);
            Motion.pressable(tile, .95f);
            tile.setOnClickListener(v -> {
                syncStoreSelection(slotIdx);
                activateStoreSlot(slotIdx);
            });
            bentoCards[i] = tile;
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -1, 1);
            if (i > 0)
                tlp.leftMargin = dp(8);
            bento.addView(tile, tlp);
        }
        LinearLayout.LayoutParams bentoLp = new LinearLayout.LayoutParams(-1, 0, 1);
        bentoLp.bottomMargin = dp(8);
        storeBody.addView(bento, bentoLp);

        // 3. COMPACT ACTION STRIP — render storage warning AND any missing setup chips (never hide setup behind warning!)
        boolean linked = !DownloadMethod.needsAccount(
                DownloadMethod.current(m.prefs), st.selected != null ? st.selected : g, m.vault);
        boolean hasFolder = m.prefs.contains("map." + g.system) || m.prefs.contains("map." + Systems.ROOT);
        String spaceWarn = m.storageWarning(g);
        if (!spaceWarn.isEmpty()) {
            TextView warnChip = label("⚠ " + spaceWarn,
                    night ? 0xfffcd34d : 0xff92400e, 11f);
            warnChip.setBackground(round(night ? 0xff352812 : 0xfffef3c7, 10));
            warnChip.setSingleLine(true);
            warnChip.setEllipsize(TextUtils.TruncateAt.END);
            warnChip.setPadding(dp(8), 0, dp(8), 0);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(-1, dp(26));
            if (!linked || !hasFolder)
                wlp.bottomMargin = dp(5);
            storeBody.addView(warnChip, wlp);
        }
        if (!linked || !hasFolder) {
            LinearLayout strip = new LinearLayout(ctx);
            strip.setOrientation(LinearLayout.HORIZONTAL);
            if (!linked) {
                TextView tbChip = label("TorBox koppelen ›",
                        night ? 0xffc4b5fd : 0xff5b47c5, 11.5f);
                tbChip.setBackground(round(night ? 0xff221c3a : 0xffede9fe, 11));
                tbChip.setSingleLine(true);
                tbChip.setEllipsize(TextUtils.TruncateAt.END);
                tbChip.setPadding(dp(8), 0, dp(8), 0);
                tbChip.setSoundEffectsEnabled(false);
                Motion.pressable(tbChip, .96f);
                tbChip.setOnClickListener(v -> {
                    m.playSfx(SoundEngine.OPEN);
                    m.account();
                });
                strip.addView(tbChip, new LinearLayout.LayoutParams(0, dp(30), 1));
            }
            if (!hasFolder) {
                TextView mapChip = label("ROM-map kiezen ›",
                        night ? 0xfffcd34d : 0xff92400e, 11.5f);
                mapChip.setBackground(round(night ? 0xff352812 : 0xfffef3c7, 11));
                mapChip.setSingleLine(true);
                mapChip.setEllipsize(TextUtils.TruncateAt.END);
                mapChip.setPadding(dp(8), 0, dp(8), 0);
                mapChip.setSoundEffectsEnabled(false);
                Motion.pressable(mapChip, .96f);
                mapChip.setOnClickListener(v -> {
                    m.playSfx(SoundEngine.OPEN);
                    m.folderGuide(null);
                });
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, dp(30), 1);
                if (!linked)
                    mlp.leftMargin = dp(8);
                strip.addView(mapChip, mlp);
            }
            storeBody.addView(strip, new LinearLayout.LayoutParams(-1, -2));
        }
        Motion.noFocusHighlight(storeBody);
    }

    // -------------------------------------------------------------------------
    // Deterministic D-pad Navigation for ALL Duo Dialogs (Lists, Store Deck,
    // Confirmations, Info/Release Notes & Inputs — ZERO leaked Presentation focus!)
    // -------------------------------------------------------------------------

    private boolean canAccept() {
        if (accept == null || accept.getVisibility() != VISIBLE)
            return false;
        if (storeDeck || gameInfoDeck)
            return true;
        return choices != null && adapter != null && position >= 0 && position < adapter.getCount()
                && adapter.isEnabled(position);
    }

    private int footerCount() {
        return actionOrder.size() + (canAccept() ? 1 : 0);
    }

    void triggerFooter() {
        triggerFocusedFooter();
    }

    void stepFooter(int delta) {
        if (footerCount() > 0)
            focusButton(Math.floorMod(buttonFocus + delta, footerCount()));
    }

    void enterFooter(int idx) {
        focusButton(idx);
    }

    private void triggerFocusedFooter() {
        Main m = Main.live;
        if (buttonFocus == actionOrder.size() && canAccept()) {
            long tok = m != null && m.sound != null ? m.sound.lastPlayToken() : 0L;
            activate();
            if (m != null && m.sound != null && m.sound.lastPlayToken() == tok)
                m.playSfx(SoundEngine.SELECT);
            return;
        }
        if (buttonFocus >= 0 && buttonFocus < actionOrder.size()) {
            Button target = actionOrder.get(buttonFocus);
            if (m != null)
                m.playSfx(target == dialog.getButton(-2) ? SoundEngine.BACK : SoundEngine.SELECT);
            target.performClick();
        }
    }

    boolean handleKey(KeyEvent e) {
        if (!valid())
            return false;
        int k = e.getKeyCode();
        Main m = Main.live;
        if (gameInfoDeck && m != null && m.gameInfoMgr != null && m.gameInfoMgr.visible())
            return m.gameInfoMgr.handleDuoKey(e, this);
        // Dynamic controller shortcuts on Game Detail screen: [Y] Favoriet & [X] Foto's!
        if (storeDeck && m != null) {
            if (m.controls.isMediaKey(k)) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                    MediaLightbox.openForGame(m, m.currentGame);
                return true;
            }
            if (m.controls.isFavKey(k)) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && m.store != null)
                    m.store.toggleFavorite();
                return true;
            }
        }
        // Library console-filter L1 / R1 cycling & L3 sort cycling directly on Duo
        if (m != null && m.libraryMgr != null && m.libraryMgr.visible()) {
            if (k == KeyEvent.KEYCODE_BUTTON_L1 || k == KeyEvent.KEYCODE_BUTTON_R1) {
                if (e.getAction() == KeyEvent.ACTION_DOWN)
                    m.libraryMgr.cycleSystem(k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
                return true;
            }
            if (k == KeyEvent.KEYCODE_BUTTON_THUMBL) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                    m.libraryMgr.cycleSort();
                return true;
            }
        }
        // Controller-first tactile keyboard handling (2D D-pad + Y/L1 backspace + X/R1 space + L2 clear + Start submit; B ALWAYS exits!)
        if (choices == null && !storeDeck && activeEdit != null && !kbGrid.isEmpty()) {
            boolean isKbDpad = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                    || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
            boolean isKbConfirm = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER
                    || (k == KeyEvent.KEYCODE_ENTER && buttonFocus >= 0);
            boolean isKbSubmit = k == KeyEvent.KEYCODE_BUTTON_START
                    || (k == KeyEvent.KEYCODE_ENTER && buttonFocus < 0);
            boolean isKbBacksp = k == KeyEvent.KEYCODE_BUTTON_L1
                    || (m != null && m.controls.isFavKey(k));
            boolean isKbSpace = k == KeyEvent.KEYCODE_BUTTON_R1
                    || (m != null && m.controls.isMediaKey(k));
            boolean isKbClear = k == KeyEvent.KEYCODE_BUTTON_L2;
            if (!isKbDpad && !isKbConfirm && !isKbSubmit && !isKbBacksp && !isKbSpace && !isKbClear)
                return false;
            if (e.getAction() != KeyEvent.ACTION_DOWN)
                return true;
            if ((isKbConfirm || isKbSubmit || isKbClear) && e.getRepeatCount() > 0)
                return true;
            if (isKbSubmit) {
                Button pos = dialog.getButton(-1);
                if (pos != null && pos.getVisibility() == VISIBLE) {
                    Motion.haptic(this, true);
                    if (m != null) m.playSfx(SoundEngine.SELECT);
                    pos.performClick();
                }
                return true;
            }
            if (isKbBacksp) {
                applyKbChar(activeEdit, "⌫", kbMode, kbSearch);
                flashKbSpecial("⌫");
                Motion.haptic(this, true);
                if (m != null) m.playSfx(SoundEngine.BACK);
                return true;
            }
            if (isKbSpace) {
                applyKbChar(activeEdit, "␣", kbMode, kbSearch);
                flashKbSpecial("␣");
                Motion.haptic(this, true);
                if (m != null) m.playSfx(SoundEngine.MOVE);
                return true;
            }
            if (isKbClear) {
                applyKbChar(activeEdit, "×", kbMode, kbSearch);
                flashKbSpecial("×");
                Motion.haptic(this, true);
                if (m != null) m.playSfx(SoundEngine.BACK);
                return true;
            }
            if (isKbConfirm) {
                if (buttonFocus >= 0 && buttonFocus < actionOrder.size()) {
                    Motion.haptic(this, true);
                    Button target = actionOrder.get(buttonFocus);
                    if (m != null) m.playSfx(target == dialog.getButton(-2) ? SoundEngine.BACK : SoundEngine.SELECT);
                    target.performClick();
                } else if (kbRow >= 0 && kbRow < kbGrid.size()
                        && kbCol >= 0 && kbCol < kbGrid.get(kbRow).size()) {
                    kbGrid.get(kbRow).get(kbCol).performClick();
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                int delta = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (buttonFocus >= 0 && !actionOrder.isEmpty()) {
                    buttonFocus = Math.floorMod(buttonFocus + delta, actionOrder.size());
                    Motion.haptic(this, false);
                    if (m != null) m.playSfx(SoundEngine.MOVE);
                    focus();
                } else if (kbRow >= 0 && kbRow < kbGrid.size()) {
                    int len = kbGrid.get(kbRow).size();
                    kbCol = Math.floorMod(kbCol + delta, len);
                    Motion.haptic(this, false);
                    if (m != null) m.playSfx(SoundEngine.MOVE);
                    updateKbHighlights();
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (buttonFocus >= 0)
                    return true;
                if (kbRow < 0)
                    kbRow = 0;
                int curLen = kbGrid.get(kbRow).size();
                if (kbRow + 1 < kbGrid.size()) {
                    int nextLen = kbGrid.get(kbRow + 1).size();
                    kbCol = projectCol(kbCol, curLen, nextLen);
                    kbRow++;
                    Motion.haptic(this, false);
                    if (m != null) m.playSfx(SoundEngine.MOVE);
                    updateKbHighlights();
                } else if (!actionOrder.isEmpty()) {
                    buttonFocus = projectCol(kbCol, curLen, actionOrder.size());
                    Motion.haptic(this, false);
                    if (m != null) m.playSfx(SoundEngine.MOVE);
                    updateKbHighlights();
                    focus();
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP) {
                if (buttonFocus >= 0) {
                    int fromIdx = buttonFocus;
                    int fromLen = Math.max(1, actionOrder.size());
                    buttonFocus = -1;
                    kbRow = kbGrid.size() - 1;
                    kbCol = projectCol(fromIdx, fromLen, kbGrid.get(kbRow).size());
                    Motion.haptic(this, false);
                    if (m != null) m.playSfx(SoundEngine.MOVE);
                    focus();
                    updateKbHighlights();
                } else if (kbRow > 0) {
                    int curLen = kbGrid.get(kbRow).size();
                    int prevLen = kbGrid.get(kbRow - 1).size();
                    kbCol = projectCol(kbCol, curLen, prevLen);
                    kbRow--;
                    Motion.haptic(this, false);
                    if (m != null) m.playSfx(SoundEngine.MOVE);
                    updateKbHighlights();
                }
                return true;
            }
            return true;
        }
        boolean isDpad = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
        boolean isConfirm = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_ENTER
                || k == KeyEvent.KEYCODE_DPAD_CENTER;
        if (!isDpad && !isConfirm)
            return false;
        if (e.getAction() != KeyEvent.ACTION_DOWN)
            return true;
        if (isConfirm && e.getRepeatCount() > 0)
            return true;

        // 1. Confirmation / Info / Release-notes dialogs (no ListView)
        if (choices == null && !storeDeck) {
            if (isConfirm) {
                if (activeEdit != null && k == KeyEvent.KEYCODE_ENTER) {
                    Button pos = dialog.getButton(-1);
                    if (pos != null && pos.getVisibility() == VISIBLE) {
                        m.playSfx(SoundEngine.SELECT);
                        pos.performClick();
                        return true;
                    }
                }
                if (!actionOrder.isEmpty()) {
                    int idx = buttonFocus >= 0 && buttonFocus < actionOrder.size()
                            ? buttonFocus : actionOrder.size() - 1;
                    Button target = actionOrder.get(idx);
                    m.playSfx(target == dialog.getButton(-2) ? SoundEngine.BACK : SoundEngine.SELECT);
                    target.performClick();
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (!actionOrder.isEmpty()) {
                    int delta = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                    int cur = buttonFocus >= 0 && buttonFocus < actionOrder.size() ? buttonFocus : 0;
                    int next = Math.floorMod(cur + delta, actionOrder.size());
                    if (next != buttonFocus) {
                        buttonFocus = next;
                        m.playSfx(SoundEngine.MOVE);
                        focus();
                    }
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (topScroll != null && (topScroll.canScrollVertically(-1) || topScroll.canScrollVertically(1))) {
                    topScroll.smoothScrollBy(0, k == KeyEvent.KEYCODE_DPAD_UP ? -dp(120) : dp(120));
                    m.playSfx(SoundEngine.MOVE);
                }
                return true;
            }
            return true;
        }
        if (storeDeck) {
            if (isConfirm) {
                if (buttonFocus >= 0)
                    triggerFocusedFooter();
                else
                    activateStoreSlot(storeSlot);
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (buttonFocus >= 0)
                    return true;
                if (storeSlot == 0) {
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(1);
                } else {
                    focusButton(storeSlot == 3 && canAccept() ? actionOrder.size() : 0);
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP) {
                if (buttonFocus >= 0) {
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(storeSlot == 0 ? 1 : storeSlot);
                } else if (storeSlot > 0) {
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(0);
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
                int delta = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (buttonFocus >= 0 && footerCount() > 0) {
                    focusButton(Math.floorMod(buttonFocus + delta, footerCount()));
                } else if (storeSlot >= 1 && storeSlot <= 3) {
                    int next = 1 + Math.floorMod((storeSlot - 1) + delta, 3);
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(next);
                }
                return true;
            }
            return false;
        }

        // Standard scrollable Duo list (Systemen, Instellingen, Downloads, etc.)
        ListView backing = dialog.getListView();
        if (backing == null || adapter == null || adapter.getCount() == 0)
            return false;
        if (isConfirm) {
            if (buttonFocus >= 0) {
                triggerFocusedFooter();
            } else if (adapter.isEnabled(position)) {
                long tok = m != null && m.sound != null ? m.sound.lastPlayToken() : 0L;
                activate();
                if (m != null && m.sound != null && m.sound.lastPlayToken() == tok)
                    m.playSfx(SoundEngine.SELECT);
            } else if (!actionOrder.isEmpty()) {
                buttonFocus = 0;
                triggerFocusedFooter();
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (buttonFocus >= 0)
                return true;
            int next = findEnabled(position + 1, 1);
            if (next >= 0) {
                m.playSfx(SoundEngine.MOVE);
                moveTo(next);
            } else if (footerCount() > 0) {
                // Single-press immediate transition from LAST enabled row straight to Terug!
                focusButton(0);
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP) {
            if (buttonFocus >= 0) {
                int target = adapter.isEnabled(position) ? position : findEnabled(adapter.getCount() - 1, -1);
                if (target >= 0) {
                    buttonFocus = -1;
                    m.playSfx(SoundEngine.MOVE);
                    moveTo(target);
                } else {
                    focus();
                }
                return true;
            }
            int prev = findEnabled(position - 1, -1);
            if (prev >= 0) {
                m.playSfx(SoundEngine.MOVE);
                moveTo(prev);
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            int delta = k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
            if (buttonFocus >= 0 && footerCount() > 0) {
                focusButton(Math.floorMod(buttonFocus + delta, footerCount()));
                return true;
            }
            // Handle DisplayChoice segmented rows directly on Duo (Schermmodus / Weergave)
            if (m != null && dialog == m.modeDialog) {
                if (position == 0) {
                    m.playSfx(SoundEngine.TAB);
                    m.setDuo(delta > 0);
                    return true;
                }
                if (position == 1) {
                    m.playSfx(SoundEngine.TAB);
                    m.setListView(delta > 0);
                    return true;
                }
            }
            return true;
        }
        return false;
    }

    private int findEnabled(int start, int step) {
        if (adapter == null)
            return -1;
        int n = adapter.getCount();
        for (int i = start; i >= 0 && i < n; i += step)
            if (adapter.isEnabled(i))
                return i;
        return -1;
    }

    private void focusButton(int idx) {
        int max = footerCount();
        if (idx < 0 || idx >= max)
            return;
        buttonFocus = idx;
        autoFooterFocus = false;
        if (Main.live != null)
            Main.live.playSfx(SoundEngine.MOVE);
        if (idx < actionOrder.size()) {
            Button b = actionOrder.get(idx);
            if (b != null)
                b.requestFocus();
        }
        focus();
    }

    /** Updates visible row highlight borders in-place WITHOUT calling notifyDataSetChanged(). */
    void updateVisibleHighlights() {
        if (choices == null || adapter == null)
            return;
        boolean isDownloads = Main.live != null && Main.live.downloadsMgr != null && Main.live.downloadsMgr.visible();
        boolean isLibrary = Main.live != null && Main.live.libraryMgr != null && Main.live.libraryMgr.visible();
        if (isDownloads || isLibrary) {
            int first = choices.getFirstVisiblePosition();
            for (int c = 0; c < choices.getChildCount(); c++) {
                View child = choices.getChildAt(c);
                int idx = first + c;
                if (idx >= 0 && idx < adapter.getCount()) {
                    boolean hot = adapter.isEnabled(idx) && idx == position && buttonFocus < 0;
                    if (isDownloads)
                        Main.live.downloadsMgr.applyHighlight(child, idx, hot);
                    else
                        Main.live.libraryMgr.applyHighlight(child, idx, hot);
                }
            }
            return;
        }
        int first = choices.getFirstVisiblePosition();
        for (int c = 0; c < choices.getChildCount(); c++) {
            View child = choices.getChildAt(c);
            int idx = first + c;
            if (idx < 0 || idx >= adapter.getCount())
                continue;
            boolean hot = adapter.isEnabled(idx) && idx == position && buttonFocus < 0;
            GradientDrawable shape = round(hot ? (night ? 0xff2b161c : 0xfffff1f2) : surface, 13);
            shape.setStroke(dp(hot ? 2 : 1), hot ? tint : border);
            child.setBackground(shape);
            View chev = child.findViewWithTag("chev");
            if (chev instanceof TextView)
                ((TextView) chev).setTextColor(hot ? tint : soft);
        }
    }

    void moveTo(int i) {
        if (!valid() || choices == null || adapter == null)
            return;
        int count = adapter.getCount();
        if (i < 0 || i >= count)
            return;
        buttonFocus = -1;
        position = i;
        Main m = Main.live;
        if (m != null) {
            m.option = i;
            if (m.nav.page != null)
                m.nav.page.row = i;
        }
        ListView backing = dialog.getListView();
        if (backing != null && i < backing.getCount())
            Sheets.selectRow(backing, i);
        header.setText(counter(i, count));
        scrollChoiceIntoView(i, false);
        focus();
        redrawTop();
    }

    void jumpTo(int i) {
        if (valid() && choices != null && adapter != null && adapter.getCount() > 0)
            moveTo(Math.max(0, Math.min(adapter.getCount() - 1, i)));
    }

    void refreshList() {
        if (!valid())
            return;
        if (storeDeck) {
            rebuildStoreDeck();
            focus();
            return;
        }
        if (adapter != null && choices != null) {
            if (choicesGlide != null)
                choicesGlide.cancel();
            int first = choices.getFirstVisiblePosition();
            int top = choices.getChildCount() > 0 ? choices.getChildAt(0).getTop() : 0;
            int count = adapter.getCount();
            if (position >= count && count > 0)
                position = count - 1;
            choices.setDividerHeight(listGapPx(count));
            adapter.notifyDataSetChanged();
            if (count > 0) {
                int firstEnabled = findEnabled(0, 1);
                if (firstEnabled < 0) {
                    if (!actionOrder.isEmpty()) {
                        buttonFocus = 0;
                        autoFooterFocus = true;
                    }
                } else {
                    if (!adapter.isEnabled(position)) {
                        int snap = findEnabled(position, 1);
                        if (snap < 0)
                            snap = findEnabled(position - 1, -1);
                        if (snap >= 0)
                            position = snap;
                    }
                    if (autoFooterFocus && buttonFocus >= 0) {
                        buttonFocus = -1;
                        autoFooterFocus = false;
                    }
                    Main m = Main.live;
                    if (m != null) {
                        m.option = position;
                        if (m.nav.page != null)
                            m.nav.page.row = position;
                    }
                    ListView backing = dialog.getListView();
                    if (backing != null && position >= 0 && position < backing.getCount())
                        Sheets.selectRow(backing, position);
                }
                if (position < first || position > choices.getLastVisiblePosition())
                    scrollChoiceIntoView(position, true);
                else
                    choices.setSelectionFromTop(Math.min(first, count - 1), top);
            }
            header.setText(counter(position, count));
            focus();
        }
    }

    /** Silky 60/120Hz critically-damped scrolling with lookahead on real Retroid Pocket Duo & Android 11-16. */
    private void scrollChoiceIntoView(int target, boolean instant) {
        if (choices == null || choices.getCount() == 0)
            return;
        int clamped = Math.max(0, Math.min(choices.getCount() - 1, target));
        if (choices.getHeight() <= 1 || choices.getChildCount() == 0) {
            choices.setSelectionFromTop(clamped, dp(6));
            choices.post(() -> {
                if (valid() && position == clamped) {
                    scrollChoiceIntoView(clamped, true);
                    updateVisibleHighlights();
                }
            });
            return;
        }
        int lookahead = Math.min(dp(44), Math.max(dp(10), choices.getHeight() / 5));
        if (!instant && choicesGlide != null && Motion.enabled()) {
            choicesGlide.reveal(clamped, lookahead);
            return;
        }
        if (choicesGlide != null)
            choicesGlide.cancel();
        int first = choices.getFirstVisiblePosition();
        int last = choices.getLastVisiblePosition();
        int margin = dp(6);
        int rowH = Math.max(dp(44), choices.getChildAt(0).getHeight());
        if (clamped >= first && clamped <= last) {
            View child = choices.getChildAt(clamped - first);
            if (child != null) {
                if (child.getTop() < margin)
                    choices.scrollListBy(child.getTop() - margin);
                else if (child.getBottom() > choices.getHeight() - margin)
                    choices.scrollListBy(child.getBottom() - (choices.getHeight() - margin));
            }
            return;
        }
        int y = clamped > last
                ? Math.max(margin, choices.getHeight() - rowH - margin - dp(4))
                : margin;
        choices.setSelectionFromTop(clamped, y);
        choices.post(this::updateVisibleHighlights);
    }

    private void redrawTop() {
        Main m = Main.live;
        if (m != null)
            m.invalidateTop(false);
    }

    private static int projectCol(int col, int fromLen, int toLen) {
        if (fromLen <= 1 || toLen <= 1)
            return 0;
        float ratio = (col + 0.5f) / fromLen;
        return Math.max(0, Math.min(toLen - 1, Math.round(ratio * toLen - 0.5f)));
    }

    private void applyKbChar(EditText edit, String k, int mode, boolean search) {
        android.text.Editable value = edit.getText();
        int rawStart = edit.getSelectionStart(), rawEnd = edit.getSelectionEnd();
        int start = rawStart < 0 ? value.length() : Math.min(rawStart, value.length());
        int end = rawEnd < 0 ? start : Math.max(start, Math.min(rawEnd, value.length()));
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
                            : mode == 0 ? k.toLowerCase(Locale.ROOT)
                                        : k);
    }

    private void updateKbPreview() {
        if (kbPreview == null || activeEdit == null)
            return;
        CharSequence raw = activeEdit.getText();
        String s = raw == null ? "" : raw.toString();
        if (s.isEmpty()) {
            kbPreview.setText(kbSearch ? "Typ met D-pad + A  of tik…" : "Voer tekst in…");
            kbPreview.setTextColor(soft);
        } else {
            boolean secret = !kbSearch && (activeEdit.getInputType()
                    & android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD) != 0;
            String shown = secret ? s.replaceAll(".", "•") : s;
            kbPreview.setText(shown + "▌");
            kbPreview.setTextColor(ink);
        }
    }

    private void styleKeycap(TextView tv, boolean focused, boolean flash, boolean special) {
        if (tv == null)
            return;
        // Wide special keys (Spatie, Wis, Leeg) NEVER scale up horizontally so they never bleed under neighbor keys!
        float focusScale = special ? 1.00f : 1.03f;
        tv.setTranslationZ(focused || flash ? dp(2) : 0f);
        if (flash) {
            GradientDrawable bg = round(SEA, 10);
            bg.setStroke(dp(1.8f), WHITE);
            tv.setBackground(bg);
            tv.setTextColor(WHITE);
            if (Motion.enabled()) {
                tv.animate().cancel();
                float dip = special ? 0.96f : 0.92f;
                tv.animate().scaleX(dip).scaleY(dip).setDuration(45)
                        .withEndAction(() -> tv.animate().scaleX(focused ? focusScale : 1f)
                                .scaleY(focused ? focusScale : 1f).setDuration(130)
                                .setInterpolator(Motion.SPRING).start())
                        .start();
            }
            return;
        }
        if (focused) {
            int fillCol = night ? 0xff3b1925 : 0xffffe8ec;
            tv.setBackground(focusFrame(fillCol, 10,
                    night ? WHITE : SEA, night ? 0xff0c111d : WHITE));
            tv.setTextColor(night ? WHITE : SEA);
            if (Motion.enabled()) {
                tv.animate().cancel();
                tv.animate().scaleX(focusScale).scaleY(focusScale)
                        .setDuration(85).setInterpolator(Motion.STANDARD).start();
            } else {
                tv.setScaleX(focusScale);
                tv.setScaleY(focusScale);
            }
        } else {
            boolean isTb = "quickTb".equals(tv.getTag());
            int fillCol = isTb ? 0xff6d5bd0
                    : special ? (night ? 0xff222e4a : 0xffe4dfd3)
                    : (night ? 0xff162036 : surface);
            GradientDrawable bg = round(fillCol, 10);
            bg.setStroke(dp(1f), isTb ? 0xff6d5bd0 : (special ? (night ? 0xff35466d : border) : border));
            tv.setBackground(bg);
            tv.setTextColor(isTb ? WHITE : (special ? (night ? 0xffe2e8f0 : ink) : ink));
            if (Motion.enabled()) {
                tv.animate().cancel();
                tv.animate().scaleX(1f).scaleY(1f)
                        .setDuration(95).setInterpolator(Motion.STANDARD).start();
            } else {
                tv.setScaleX(1f);
                tv.setScaleY(1f);
            }
        }
    }

    private static boolean isSpecialKey(Object tag) {
        return "⌫".equals(tag) || "␣".equals(tag) || "×".equals(tag)
                || "⚭".equals(tag) || "⇧".equals(tag) || "paste".equals(tag)
                || "quick".equals(tag) || "quickTb".equals(tag) || "recent".equals(tag);
    }

    private void updateKbHighlights() {
        for (int r = 0; r < kbGrid.size(); r++) {
            List<TextView> row = kbGrid.get(r);
            for (int c = 0; c < row.size(); c++) {
                TextView tv = row.get(c);
                boolean focused = buttonFocus < 0 && r == kbRow && c == kbCol;
                styleKeycap(tv, focused, false, isSpecialKey(tv.getTag()));
                if (focused && tv.getParent() instanceof View
                        && tv.getParent().getParent() instanceof HorizontalScrollView) {
                    final HorizontalScrollView hs = (HorizontalScrollView) tv.getParent().getParent();
                    final TextView targetTv = tv;
                    hs.post(() -> {
                        if (valid() && targetTv.getParent() instanceof View) {
                            int x = Math.max(0, targetTv.getLeft() - (hs.getWidth() - targetTv.getWidth()) / 2);
                            hs.smoothScrollTo(x, 0);
                        }
                    });
                }
            }
        }
    }

    private void flashKeycap(TextView tv, int r, int c) {
        if (tv == null)
            return;
        boolean special = isSpecialKey(tv.getTag());
        styleKeycap(tv, buttonFocus < 0 && r == kbRow && c == kbCol, true, special);
        tv.postDelayed(() -> {
            if (valid())
                styleKeycap(tv, buttonFocus < 0 && r == kbRow && c == kbCol, false, special);
        }, 130);
    }

    private void flashKbSpecial(String keyCode) {
        for (int r = 0; r < kbGrid.size(); r++) {
            List<TextView> row = kbGrid.get(r);
            for (int c = 0; c < row.size(); c++) {
                if (keyCode.equals(row.get(c).getTag())) {
                    flashKeycap(row.get(c), r, c);
                    return;
                }
            }
        }
    }

    /** Controller-navigable tactile keyboard with live preview, dynamic hints, haptics & key-flash! */
    void keys(Context context, LinearLayout box, EditText edit, int mode, boolean search) {
        kbBox = box;
        kbMode = mode;
        kbSearch = search;
        kbGrid.clear();
        for (int idx = box.getChildCount() - 1; idx >= 0; idx--)
            if ("keys".equals(box.getChildAt(idx).getTag()))
                box.removeViewAt(idx);

        // Live preview bar + dynamic controller shortcuts right above keys
        int insertAt = box.getChildCount();
        // Keep the bottom footer row at the very end when rebuilding keys on mode switch (⇧ / !@#)
        if (insertAt > 0 && !(box.getChildAt(insertAt - 1) instanceof TextView)
                && box.getChildAt(insertAt - 1).getTag() == null && !actionOrder.isEmpty())
            insertAt--;

        // Recent search chips strip right above Duo keyboard ONLY for store game searches (controller-navigable!)
        if (search && Main.live != null && Main.live.currentTitle.startsWith("Zoek in ")) {
            List<String> rec = Main.live.recentSearches();
            if (!rec.isEmpty()) {
                HorizontalScrollView hs = new HorizontalScrollView(context);
                hs.setTag("keys");
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout strip = new LinearLayout(context);
                strip.setOrientation(LinearLayout.HORIZONTAL);
                strip.setGravity(Gravity.CENTER_VERTICAL);
                List<TextView> recentRow = new ArrayList<>();
                for (int ri = 0; ri < rec.size(); ri++) {
                    final String term = rec.get(ri);
                    TextView chip = label(term, ink, 11.5f);
                    chip.setTypeface(bold);
                    chip.setTag("recent");
                    chip.setPadding(dp(10), dp(3), dp(10), dp(3));
                    chip.setSingleLine(true);
                    chip.setSoundEffectsEnabled(false);
                    Motion.pressable(chip, .95f);
                    chip.setOnClickListener(v -> {
                        if (!valid())
                            return;
                        Motion.haptic(chip, true);
                        Main.live.playSfx(SoundEngine.SELECT);
                        edit.setText(term);
                        edit.setSelection(term.length());
                        Button pos = dialog.getButton(-1);
                        if (pos != null && pos.getVisibility() == VISIBLE)
                            pos.performClick();
                    });
                    styleKeycap(chip, false, false, true);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(26));
                    if (ri > 0)
                        clp.leftMargin = dp(5);
                    strip.addView(chip, clp);
                    recentRow.add(chip);
                }
                TextView clr = label("×", soft, 11.5f);
                clr.setTag("recent");
                clr.setPadding(dp(9), dp(3), dp(9), dp(3));
                clr.setSingleLine(true);
                clr.setSoundEffectsEnabled(false);
                Motion.pressable(clr, .95f);
                clr.setOnClickListener(v -> {
                    if (!valid())
                        return;
                    Motion.haptic(clr, true);
                    Main.live.playSfx(SoundEngine.BACK);
                    Main.live.clearRecentSearches();
                    keys(context, box, edit, mode, search);
                    kbRow = Math.min(kbLetterStart + 1, kbGrid.size() - 1);
                    kbCol = 0;
                    updateKbHighlights();
                });
                styleKeycap(clr, false, false, true);
                LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(-2, dp(26));
                xlp.leftMargin = dp(5);
                strip.addView(clr, xlp);
                recentRow.add(clr);
                kbGrid.add(recentRow);
                hs.addView(strip, -2, dp(28));
                LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(-1, dp(28));
                hslp.bottomMargin = dp(3);
                box.addView(hs, insertAt++, hslp);
            }
        }

        LinearLayout bar = new LinearLayout(context);
        bar.setTag("keys");
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable barBg = round(night ? 0xff11192b : surface, 11);
        barBg.setStroke(dp(1.2f), border);
        bar.setBackground(barBg);

        kbPreview = label("", soft, 14f);
        kbPreview.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        kbPreview.setSingleLine(true);
        kbPreview.setEllipsize(TextUtils.TruncateAt.START);
        bar.addView(kbPreview, new LinearLayout.LayoutParams(0, -2, 1));

        String favLbl = Main.live != null ? Main.live.controls.favLabel() : "Y";
        String spLbl = Main.live != null ? Main.live.controls.mediaLabel() : "X";
        TextView hint = label(favLbl + "/L1 Wis  ·  " + spLbl + "/R1 Spatie  ·  Start ✓  ·  B Sluit",
                night ? 0xffcbd5e1 : soft, 10.5f);
        hint.setTypeface(bold);
        hint.setPadding(dp(8), 0, 0, 0);
        bar.addView(hint, -2, -2);

        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(34));
        barLp.bottomMargin = dp(4);
        box.addView(bar, insertAt++, barLp);

        if (kbWatcher != null)
            edit.removeTextChangedListener(kbWatcher);
        kbWatcher = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable s) {
                updateKbPreview();
            }
        };
        edit.addTextChangedListener(kbWatcher);
        updateKbPreview();

        View tbQuickRow = box.findViewWithTag("tbQuickRow");
        if (tbQuickRow instanceof LinearLayout) {
            LinearLayout qr = (LinearLayout) tbQuickRow;
            List<TextView> qRow = new ArrayList<>(qr.getChildCount());
            for (int qi = 0; qi < qr.getChildCount(); qi++)
                if (qr.getChildAt(qi) instanceof TextView)
                    qRow.add((TextView) qr.getChildAt(qi));
            if (!qRow.isEmpty())
                kbGrid.add(qRow);
        }
        String[] letters = mode == 2
                ? new String[] {"1234567890", ":/-_.~?@#%", "!$&+*=;(),'", "[]{}|^\\<>\"", "⇧␣⚭⌫×"}
                : new String[] {"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM", search ? "⌫␣×" : "⇧␣⚭⌫×"};
        kbLetterStart = kbGrid.size();
        int kbOffset = kbLetterStart;
        for (int rIdx = 0; rIdx < letters.length; rIdx++) {
            String line = letters[rIdx];
            LinearLayout row = new LinearLayout(context);
            row.setTag("keys");
            row.setGravity(Gravity.CENTER);
            box.addView(row, insertAt++, new LinearLayout.LayoutParams(-1, 0, 1));
            List<TextView> rowKeys = new ArrayList<>(line.length());
            kbGrid.add(rowKeys);
            final int rowNum = rIdx + kbOffset;
            for (int i = 0; i < line.length(); i++) {
                final int colNum = i;
                String k = line.substring(i, i + 1);
                boolean isSpecial = k.equals("⌫") || k.equals("␣") || k.equals("×")
                        || k.equals("⚭") || k.equals("⇧");
                String title = k.equals("⌫") ? ("[" + favLbl + "]  ⌫ Wis")
                        : k.equals("␣")      ? ("[" + spLbl + "]  Spatie")
                        : k.equals("×")      ? "[L2]  Leeg"
                        : k.equals("⚭")      ? (mode == 2 ? "abc" : "!@#")
                        : k.equals("⇧")      ? (mode == 1 ? "abc" : "ABC")
                                             : k;
                if (!search && mode == 0 && k.matches("[A-Z]"))
                    title = k.toLowerCase(Locale.ROOT);
                final TextView[] holder = new TextView[1];
                TextView key = button(row, title, false, () -> {
                    boolean leftFooter = buttonFocus >= 0;
                    kbRow = rowNum;
                    kbCol = colNum;
                    buttonFocus = -1;
                    if (leftFooter)
                        focus();
                    Motion.haptic(holder[0], true);
                    if (Main.live != null)
                        Main.live.playSfx(k.equals("⌫") || k.equals("×") ? SoundEngine.BACK : SoundEngine.MOVE);
                    if (k.equals("⇧") || k.equals("⚭")) {
                        int nextMode = k.equals("⇧") ? (mode == 1 ? 0 : 1) : (mode == 2 ? 0 : 2);
                        keys(context, box, edit, nextMode, search);
                        kbRow = Math.min(rowNum, kbGrid.size() - 1);
                        kbCol = Math.min(colNum, kbGrid.get(kbRow).size() - 1);
                        updateKbHighlights();
                        return;
                    }
                    applyKbChar(edit, k, mode, search);
                    updateKbHighlights();
                    flashKeycap(holder[0], rowNum, colNum);
                });
                holder[0] = key;
                key.setTag(k);
                LinearLayout.LayoutParams spec = (LinearLayout.LayoutParams) key.getLayoutParams();
                spec.height = -1;
                spec.weight = k.equals("␣") ? 1.8f : isSpecial ? 1.22f : 1f;
                spec.setMargins(dp(3.0f), dp(2.5f), dp(3.0f), dp(2.5f));
                key.setLayoutParams(spec);
                key.setTextSize(line.length() > 10 ? 12.5f : isSpecial ? 12.5f : 15.5f);
                styleKeycap(key, false, false, isSpecial);
                rowKeys.add(key);
            }
        }
        if (!search && tbQuickRow == null) {
            final int pasteRowIdx = kbGrid.size();
            LinearLayout row = new LinearLayout(context);
            row.setTag("keys");
            row.setGravity(Gravity.CENTER);
            box.addView(row, insertAt, new LinearLayout.LayoutParams(-1, 0, 1));
            List<TextView> pasteRow = new ArrayList<>(1);
            kbGrid.add(pasteRow);
            final TextView[] pHolder = new TextView[1];
            TextView paste = button(row, "Plakken uit klembord", false, () -> {
                boolean leftFooter = buttonFocus >= 0;
                kbRow = pasteRowIdx;
                kbCol = 0;
                buttonFocus = -1;
                if (leftFooter)
                    focus();
                Motion.haptic(pHolder[0], true);
                if (Main.live != null) Main.live.playSfx(SoundEngine.SELECT);
                android.content.ClipboardManager clipboard =
                        Main.live == null ? null : Main.live.getSystemService(android.content.ClipboardManager.class);
                android.content.ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
                CharSequence raw =
                        clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
                if (raw != null && raw.length() <= 8192) {
                    edit.setText(raw.toString().trim());
                    edit.setSelection(edit.length());
                    updateKbHighlights();
                    flashKeycap(pHolder[0], pasteRowIdx, 0);
                }
            });
            pHolder[0] = paste;
            paste.setTag("paste");
            LinearLayout.LayoutParams spec = (LinearLayout.LayoutParams) paste.getLayoutParams();
            spec.height = -1;
            spec.setMargins(dp(2.2f), dp(2.2f), dp(2.2f), dp(2.2f));
            paste.setLayoutParams(spec);
            styleKeycap(paste, false, false, true);
            pasteRow.add(paste);
        }
        if (kbRow >= 0) {
            kbRow = Math.min(kbRow, kbGrid.size() - 1);
            kbCol = Math.min(kbCol, kbGrid.get(kbRow).size() - 1);
            updateKbHighlights();
        }
    }

    void profile() {
        if (!valid())
            return;
        Main m = Main.live;
        boolean pad = m.controls.pad;
        if (mediaPill != null)
            mediaPill.setText(m.controls.mediaLabel() + "  Foto's");
        if (activeEdit != null && kbBox != null)
            keys(getContext(), kbBox, activeEdit, kbMode, kbSearch);
        if (accept != null) {
            accept.setVisibility(pad ? VISIBLE : GONE);
            Button back = dialog.getButton(-2);
            if (buttons.containsKey(back))
                buttons.get(back).setText((pad ? "B   " : "‹   ") + back.getText());
        }
        if (buttonFocus >= footerCount())
            buttonFocus = footerCount() - 1;
        focus();
    }

    /** Sleek luminous console focus frame: crisp outer ring + clean air-gap inset around the active surface. */
    private Drawable focusFrame(int fillColor, float radiusDp, int outerRing, int gapColor) {
        GradientDrawable outer = round(outerRing, radiusDp);
        GradientDrawable gap = round(gapColor, Math.max(4f, radiusDp - 1.8f));
        GradientDrawable core = round(fillColor, Math.max(4f, radiusDp - 3.0f));
        LayerDrawable layer = new LayerDrawable(new Drawable[] {outer, gap, core});
        int o = dp(2.0f);
        int in = dp(3.3f);
        layer.setLayerInset(1, o, o, o, o);
        layer.setLayerInset(2, in, in, in, in);
        return layer;
    }

    private void styleFooterButton(TextView v, boolean isPrimary, boolean focused, boolean disabled) {
        if (v == null)
            return;
        if (disabled) {
            GradientDrawable bg = round(night ? 0xff141b2a : 0xffe6e1d5, 13);
            bg.setStroke(dp(1), border);
            v.setBackground(bg);
            v.setTextColor(night ? 0xff55647c : 0xff94a3b8);
            v.setAlpha(0.42f);
            v.animate().cancel();
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        v.setAlpha(1f);
        if (focused) {
            int fillCol = isPrimary ? SEA : (night ? 0xff28385a : WHITE);
            v.setBackground(focusFrame(fillCol, 13,
                    night ? WHITE : (isPrimary ? 0xff0f172a : SEA),
                    night ? 0xff0c111d : WHITE));
            v.setTextColor(isPrimary ? WHITE : (night ? WHITE : SEA));
            if (Motion.enabled()) {
                v.animate().cancel();
                if (v.getScaleX() < 1.014f) {
                    v.setScaleX(1.014f);
                    v.setScaleY(1.014f);
                }
                v.animate().scaleX(1.028f).scaleY(1.028f)
                        .setDuration(100).setInterpolator(Motion.STANDARD).start();
            } else {
                v.setScaleX(1.028f);
                v.setScaleY(1.028f);
            }
        } else {
            // Calm recessed matte surface so the FOCUSED button pops unmistakably on OLED & LCD!
            int fillCol = isPrimary
                    ? (night ? 0xff31171f : 0xfffce4e7)
                    : (night ? 0xff151e30 : 0xffe8e3d8);
            int strokeCol = isPrimary
                    ? (night ? 0xff6b2633 : 0xfff3aeb6)
                    : border;
            GradientDrawable bg = round(fillCol, 13);
            bg.setStroke(dp(1.2f), strokeCol);
            v.setBackground(bg);
            v.setTextColor(isPrimary ? (night ? 0xffffa6b0 : 0xffb91c1c) : (night ? 0xffcbd5e1 : ink));
            if (Motion.enabled()) {
                v.animate().cancel();
                v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(120).setInterpolator(Motion.STANDARD).start();
            } else {
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
        }
    }

    void focus() {
        for (int i = 0; i < actionOrder.size(); i++) {
            Button b = actionOrder.get(i);
            TextView v = buttons.get(b);
            if (v == null)
                continue;
            boolean yes = b == dialog.getButton(-1);
            boolean focused = buttonFocus == i;
            styleFooterButton(v, yes, focused, false);
        }
        if (accept != null && accept.getVisibility() == VISIBLE) {
            boolean enabled = canAccept();
            boolean acceptFocused = enabled && buttonFocus == actionOrder.size();
            styleFooterButton(accept, true, acceptFocused, !enabled);
        }
        if (storeDeck)
            rebuildStoreDeck();
        if (gameInfoDeck && Main.live != null && Main.live.gameInfoMgr != null)
            Main.live.gameInfoMgr.updateDuoFocusVisuals();
        if (choices != null)
            updateVisibleHighlights();
    }

    boolean valid() {
        return dialog.isShowing() && Main.live != null && Main.live.current == dialog
                && MediaLightbox.active == null;
    }

    void activate() {
        if (!valid())
            return;
        if (gameInfoDeck && Main.live != null && Main.live.gameInfoMgr != null) {
            GameInfo gi = Main.live.gameInfoMgr;
            if (gi.focusZone == 0 && !gi.photos.isEmpty())
                gi.openLightbox();
            else if (gi.focusZone == 1 && gi.cardIndex >= 0 && gi.cardIndex < gi.quickCards.size())
                gi.quickCards.get(gi.cardIndex).action.run();
            return;
        }
        if (storeDeck) {
            activateStoreSlot(storeSlot);
            return;
        }
        ListView list = dialog.getListView();
        if (choices == null || list == null || !choices.isEnabled() || !adapter.isEnabled(position))
            return;
        if (position < choices.getFirstVisiblePosition() || position > choices.getLastVisiblePosition())
            scrollChoiceIntoView(position, true);
        boolean stayEnabled = Main.live != null && ((Main.live.downloadsMgr != null && Main.live.downloadsMgr.visible())
                || (Main.live.libraryMgr != null && Main.live.libraryMgr.visible()));
        if (!stayEnabled)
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
        Object firstItem = list != null && list.getCount() > 0 ? list.getItemAtPosition(0) : null;
        if (firstItem != null && firstItem.toString().startsWith("Zoek systeem")) {
            Object secondItem = list.getCount() > 1 ? list.getItemAtPosition(1) : null;
            skip = secondItem != null && secondItem.toString().startsWith("Alle ") ? 2 : 1;
        }
        String suffix = i < skip ? (count - skip) + " systemen" : (i - skip + 1) + " / " + (count - skip);
        return trail + "     ·     " + suffix;
    }

    void setPosition(int i, TextView headerView) {
        if (!valid() || choices == null || adapter == null)
            return;
        buttonFocus = -1;
        position = i;
        Main.live.option = i;
        if (Main.live.nav.page != null)
            Main.live.nav.page.row = i;
        redrawTop();
        headerView.setText(counter(i, choices.getCount()));
        scrollChoiceIntoView(i, false);
        updateVisibleHighlights();
    }

    protected void onDetachedFromWindow() {
        if (topScroll != null && topScrollLayoutListener != null)
            topScroll.removeOnLayoutChangeListener(topScrollLayoutListener);
        if (activeEdit != null && kbWatcher != null)
            activeEdit.removeTextChangedListener(kbWatcher);
        if (choicesGlide != null)
            choicesGlide.cancel();
        ListView list = dialog.getListView();
        if (list != null && list.getOnItemSelectedListener() == selection)
            list.setOnItemSelectedListener(null);
        ViewTreeObserver o = dialog.getWindow().getDecorView().getViewTreeObserver();
        if (o.isAlive())
            o.removeOnGlobalFocusChangeListener(listener);
        super.onDetachedFromWindow();
    }

    TextView button(LinearLayout row, String title, boolean yes, Runnable action) {
        TextView v = label(title, yes ? WHITE : ink, 14);
        v.setMaxLines(2);
        v.setFocusable(false);
        v.setSoundEffectsEnabled(false);
        v.setDefaultFocusHighlightEnabled(false);
        GradientDrawable bg = round(yes ? SEA : Scene.button, 13);
        if (!yes)
            bg.setStroke(dp(1), border);
        v.setBackground(bg);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(42), 1);
        p.setMargins(dp(5), 0, dp(5), 0);
        row.addView(v, p);
        Motion.pressable(v, .95f);
        v.setOnClickListener(x -> {
            if (valid())
                action.run();
        });
        return v;
    }

    TextView label(String name, int color, float size) {
        TextView v = new TextView(getContext());
        v.setTypeface(black);
        v.setText(name);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    GradientDrawable round(int color, float radius) {
        GradientDrawable r = new GradientDrawable();
        r.setColor(color);
        r.setCornerRadius(dp(radius));
        return r;
    }
}
