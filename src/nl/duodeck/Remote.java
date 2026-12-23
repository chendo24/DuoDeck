package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Lower screen controls on Retroid Pocket Duo / dual-screen Android devices.
 * Owns deterministic D-pad scrolling (no AOSP touch-mode list stalls), single-press focus
 * handoff to bottom buttons, retro console icon plates, live accordion Downloads rows, and a
 * bespoke Nintendo eShop / Steam Deck Store Command Deck for game detail pages.
 */
final class Remote extends FrameLayout {
    final AlertDialog dialog;
    final float density;
    int position;
    int buttonFocus = -1;
    AdapterView.OnItemSelectedListener selection;
    ListView choices;
    TextView header;
    TextView accept;
    BaseAdapter adapter;
    ViewTreeObserver.OnGlobalFocusChangeListener listener;
    final Map<Button, TextView> buttons = new HashMap<>();
    final List<Button> actionOrder = new ArrayList<>();
    ScrollView topScroll;
    EditText activeEdit;

    // Bespoke Store Command Deck state (active when viewing a game detail page on Duo)
    boolean storeDeck;
    int storeSlot = 0; // 0 = Hero CTA, 1 = Favoriet, 2 = Bronnen, 3 = Map & opties
    LinearLayout storeBody;
    View heroCard;
    final View[] bentoCards = new View[3];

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
        setFocusable(false);
        setFocusableInTouchMode(false);
        setDefaultFocusHighlightEnabled(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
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
        header = label("", ink, 16);
        header.setSingleLine(true);
        header.setEllipsize(TextUtils.TruncateAt.START);
        header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), 0, dp(4), dp(6));
        box.addView(header, -1, dp(34));
        View stripe = new View(context) {
            protected void onDraw(Canvas c) {
                famicomStripe(c, 0, 0, getWidth(), getHeight());
            }
        };
        LinearLayout.LayoutParams stripeLp = new LinearLayout.LayoutParams(-1, dp(3));
        stripeLp.bottomMargin = dp(10);
        box.addView(stripe, stripeLp);

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);

        Main m = Main.live;
        boolean isStore = list != null && list.getCount() > 0 && m != null
                && m.store != null && m.currentGame != null && m.versions == null
                && m.store.edition == m.currentGame
                && !"Kies bestand".equals(m.currentTitle);

        if (isStore) {
            storeDeck = true;
            position = Math.max(0, Math.min(list.getCount() - 1, Math.max(m.option, list.getSelectedItemPosition())));
            storeSlot = listRowToStoreSlot(position);
            header.setText("Winkel   ›   " + Systems.label(m.currentGame.system));
            storeBody = new LinearLayout(context);
            storeBody.setOrientation(LinearLayout.VERTICAL);
            storeBody.setGravity(Gravity.CENTER_VERTICAL);
            box.addView(storeBody, new LinearLayout.LayoutParams(-1, 0, 1));
            rebuildStoreDeck();
            selection = new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> v) {
                }
                public void onItemSelected(AdapterView<?> v, View child, int i, long id) {
                    if (i >= 0 && i < list.getCount() && valid()) {
                        position = i;
                        storeSlot = listRowToStoreSlot(i);
                        m.option = i;
                        if (m.nav.page != null)
                            m.nav.page.row = i;
                        rebuildStoreDeck();
                        redrawTop();
                    }
                }
            };
            list.setOnItemSelectedListener(selection);
        } else if (list != null && list.getCount() > 0) {
            position = Math.max(0, Math.min(list.getCount() - 1,
                    Math.max(m != null ? m.option : 0, list.getSelectedItemPosition())));
            header.setText(counter(position, list.getCount()));
            choices = new ListView(context);
            choices.setDivider(null);
            choices.setDividerHeight(dp(8));
            choices.setPadding(0, dp(2), 0, dp(10));
            choices.setClipToPadding(false);
            choices.setVerticalFadingEdgeEnabled(true);
            choices.setFadingEdgeLength(dp(24));
            choices.setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
            choices.setSelector(android.R.color.transparent);
            adapter = new BaseAdapter() {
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
                public View getView(int i, View unused, ViewGroup parent) {
                    boolean hot = isEnabled(i) && i == position && buttonFocus < 0;
                    if (Main.live != null && Main.live.downloadsMgr != null && Main.live.downloadsMgr.visible()) {
                        View dv = Main.live.downloadsMgr.buildRowView(context, i, hot, true);
                        dv.setTag(i);
                        return dv;
                    }
                    String[] parts = getItem(i).toString().split("\n", 2);
                    LinearLayout line = new LinearLayout(context);
                    line.setTag(i);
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
                    GradientDrawable shape = round(hot ? (night ? 0xff2b161c : 0xfffff1f2) : surface, 14);
                    shape.setStroke(dp(hot ? 2 : 1), hot ? tint : border);
                    line.setBackground(shape);
                    if (DisplayChoice.bind(Main.live, dialog, i, line, true))
                        return line;
                    boolean choice = Main.live != null && "Zichtbare platformen".equals(Main.live.currentTitle)
                            && (action.endsWith("   ·   Aan") || action.endsWith("   ·   Uit"));
                    boolean on = choice && action.endsWith("   ·   Aan");
                    String headline = choice ? action.split("   ·   ", 2)[0] : action;
                    String kind = Sheets.symbol(action);
                    View glyph = new View(context) {
                        protected void onDraw(Canvas c) {
                            float s = getWidth();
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
                    };
                    line.addView(glyph, dp(38), dp(38));
                    LinearLayout copy = new LinearLayout(context);
                    copy.setOrientation(LinearLayout.VERTICAL);
                    copy.setPadding(dp(14), 0, dp(6), 0);
                    TextView v = label(headline, ink, 16);
                    v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    v.setMaxLines(parts.length > 1 && cell >= dp(62) ? 1 : 2);
                    v.setEllipsize(TextUtils.TruncateAt.END);
                    copy.addView(v, -1, -2);
                    if (parts.length > 1 && cell >= dp(62)) {
                        TextView sub = label(parts[1].replace("\n", "  ·  "), soft, 12);
                        sub.setTypeface(body);
                        sub.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        sub.setSingleLine(true);
                        sub.setEllipsize(TextUtils.TruncateAt.END);
                        sub.setPadding(0, dp(2), 0, 0);
                        copy.addView(sub, -1, -2);
                    }
                    line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
                    if (choice) {
                        TextView pill = label(on ? "Aan" : "Uit", on ? WHITE : soft, 12);
                        pill.setBackground(round(on ? OK : Scene.button, 12));
                        pill.setPadding(dp(10), 0, dp(10), 0);
                        line.addView(pill, -2, dp(30));
                    } else {
                        TextView chev = label("›", hot ? tint : soft, 22);
                        chev.setTag("chev");
                        line.addView(chev, dp(30), dp(34));
                    }
                    return line;
                }
            };
            choices.setAdapter(adapter);
            choices.post(() -> {
                if (valid()) {
                    scrollChoiceIntoView(position);
                    updateVisibleHighlights();
                }
            });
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
                        if (target >= first && target <= last && target < view.getCount()) {
                            position = target;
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
                            : title.contains("TorBox")
                            ? "Open TorBox Instellingen of plak je API-sleutel boven."
                            : title.equals("Welkom bij DuoDeck")
                            ? "BlueRoms staat klaar. Koppel één keer je TorBox-sleutel."
                            : title.equals("Bronnen controleren") || title.equals("BlueRoms")
                            ? "Je voegt alleen de lijst toe. Een spel download je zelf vanuit de winkel."
                            : title.startsWith("Lokaal") ? "Controleer de map en bestandsnaam boven."
                            : title.contains("toegang")  ? "Controleer de rechten voordat je verdergaat."
                                                         : "Bevestig of ga terug.",
                    soft, 18);
            mid.setTypeface(body);
            EditText edit = d.getWindow().getDecorView().findViewWithTag("input");
            activeEdit = edit;
            if (edit != null) {
                layout.height = -1;
                box.setLayoutParams(layout);
                if ("Inloggen bij TorBox".equals(title)) {
                    LinearLayout quick = new LinearLayout(context);
                    quick.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, dp(50));
                    qlp.bottomMargin = dp(6);
                    box.addView(quick, qlp);
                    TextView openTb = button(quick, "TorBox Instellingen  ›", true,
                            () -> TorBoxSetup.launchInApp(Main.live, TorBoxSetup.SETTINGS_URL));
                    GradientDrawable tbBg = round(0xff6d5bd0, 14);
                    openTb.setBackground(tbBg);
                    button(quick, "Sleutel plakken", false, () -> {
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
                }
                keys(context, box, edit, 0, title.startsWith("Zoek"));
            } else
                box.addView(mid, new LinearLayout.LayoutParams(-1, 0, 1));
            View msg = d.findViewById(android.R.id.message);
            if (msg != null && msg.getParent() instanceof ScrollView) {
                ScrollView scroll = (ScrollView) msg.getParent();
                topScroll = scroll;
                LinearLayout arrows = new LinearLayout(context);
                arrows.setGravity(Gravity.CENTER);
                box.addView(arrows, -1, dp(57));
                button(arrows, "▲   Lees terug", false, () -> scroll.pageScroll(FOCUS_UP));
                button(arrows, "▼   Lees verder", false, () -> scroll.pageScroll(FOCUS_DOWN));
                scroll.post(() -> arrows.setVisibility(
                        scroll.canScrollVertically(-1) || scroll.canScrollVertically(1) ? VISIBLE : GONE));
            }
        }
        box.addView(row, -1, dp(60));
        for (int id : new int[] {-3, -2, -1}) {
            Button b = d.getButton(id);
            if (b != null && b.getVisibility() == VISIBLE) {
                actionOrder.add(b);
                buttons.put(b,
                        button(row, ((choices != null || storeDeck) && id == -2 ? "B   " : "") + b.getText().toString(),
                                id == -1, () -> b.performClick()));
            }
        }
        if (choices != null || storeDeck) {
            accept = button(row, "A   Bevestigen", true, this::activate);
            profile();
        } else if (!actionOrder.isEmpty()) {
            // Confirm / info / input dialogs on Duo own deterministic button focus (never leak to Presentation!).
            int def = actionOrder.size() - 1;
            String lastTxt = actionOrder.get(def).getText().toString();
            if (actionOrder.size() > 1 && ("Verwijderen".equals(lastTxt)
                    || "Loskoppelen".equals(lastTxt) || "Wissen".equals(lastTxt)))
                def = 0;
            buttonFocus = def;
        }
        Motion.noFocusHighlight(this);
        listener = (before, after) -> focus();
        dialog.getWindow().getDecorView().getViewTreeObserver().addOnGlobalFocusChangeListener(listener);
        focus();
    }

    // -------------------------------------------------------------------------
    // Store Command Deck (Bespoke Game Store UI for Duo Bottom 4:3 Screen)
    // -------------------------------------------------------------------------

    private int listRowToStoreSlot(int listRow) {
        Main m = Main.live;
        if (m == null || m.store == null || listRow <= 0)
            return 0;
        if (m.store.alternatives == listRow)
            return 2; // Bronnen / Uitgaven tile
        int total = m.store.labels.size();
        if (listRow == total - 1)
            return 3; // Map & opties tile
        return 1; // Favoriet tile
    }

    private int storeSlotToListRow(int slot) {
        Main m = Main.live;
        if (m == null || m.store == null || slot <= 0)
            return 0;
        int total = Math.max(1, m.store.labels.size());
        if (slot == 2)
            return m.store.alternatives >= 0 ? m.store.alternatives : Math.min(1, total - 1);
        if (slot == 3)
            return total - 1;
        // slot == 1 -> Favoriet
        return Math.max(0, total - 2);
    }

    private void syncStoreSelection(int slot) {
        storeSlot = Math.max(0, Math.min(3, slot));
        buttonFocus = -1;
        int rowIdx = storeSlotToListRow(storeSlot);
        position = rowIdx;
        Main m = Main.live;
        if (m != null) {
            m.option = rowIdx;
            if (m.nav.page != null)
                m.nav.page.row = rowIdx;
        }
        ListView list = dialog.getListView();
        if (list != null && rowIdx < list.getCount())
            Sheets.selectRow(list, rowIdx);
        rebuildStoreDeck();
        focus();
        redrawTop();
    }

    private void activateStoreSlot(int slot) {
        Main m = Main.live;
        if (!valid() || m == null || m.store == null)
            return;
        Store st = m.store;
        if (slot == 0) {
            m.playSfx(SoundEngine.SELECT);
            ListView list = dialog.getListView();
            if (list != null && list.getCount() > 0)
                list.performItemClick(list.getChildAt(0), 0, list.getAdapter().getItemId(0));
            else
                st.primary();
        } else if (slot == 1) {
            m.favorite(st.base);
            st.show();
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
        boolean isProgress = st.assigned() && Transfer.current != null;
        String btnText = st.button();
        boolean isSaved = !isProgress && "Opgeslagen".equals(btnText);
        boolean isDownload = !isProgress && !isSaved && ("Download".equals(btnText)
                || "Inloggen & Download".equals(btnText) || "Probeer opnieuw".equals(btnText));
        boolean heroHot = storeSlot == 0 && buttonFocus < 0;

        LinearLayout hero = new LinearLayout(ctx);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(16), dp(14), dp(16), dp(14));
        int heroBg = isProgress ? surface : isSaved ? OK : isDownload ? SEA : (night ? 0xff1b2438 : surface);
        boolean solidHero = isSaved || isDownload;
        GradientDrawable heroShape = round(heroBg, 16);
        if (heroHot)
            heroShape.setStroke(dp(3), solidHero ? GOLD : tint);
        else
            heroShape.setStroke(dp(1), solidHero ? heroBg : border);
        hero.setBackground(heroShape);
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
        heroTop.addView(heroIcon, dp(44), dp(44));

        LinearLayout heroCopy = new LinearLayout(ctx);
        heroCopy.setOrientation(LinearLayout.VERTICAL);
        heroCopy.setPadding(dp(14), 0, dp(8), 0);
        String headline = isProgress ? Transfer.current.summaryLine()
                : isSaved ? "Opgeslagen op apparaat" : btnText;
        TextView heroTitle = label(headline, solidHero ? WHITE : ink, 19);
        heroTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        heroTitle.setSingleLine(true);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroCopy.addView(heroTitle, -1, -2);

        String subLine = isProgress ? Transfer.current.file.name
                : st.destination().replace("\n", "  ·  ");
        TextView heroSub = label(subLine, solidHero ? 0xe6ffffff : soft, 12);
        heroSub.setTypeface(body);
        heroSub.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        heroSub.setSingleLine(true);
        heroSub.setEllipsize(TextUtils.TruncateAt.END);
        heroSub.setPadding(0, dp(2), 0, 0);
        heroCopy.addView(heroSub, -1, -2);
        heroTop.addView(heroCopy, new LinearLayout.LayoutParams(0, -2, 1));

        if (isProgress) {
            TextView stop = label("Stoppen", WHITE, 13);
            stop.setBackground(round(SEA, 12));
            stop.setPadding(dp(12), dp(6), dp(12), dp(6));
            heroTop.addView(stop, -2, -2);
        } else if (g.bytes > 0) {
            String sz = Main.size(g.bytes).replaceFirst("^[\\s·]+", "");
            TextView szPill = label(sz, solidHero ? WHITE : ink, 13);
            szPill.setBackground(round(solidHero ? 0x33000000 : Scene.button, 12));
            szPill.setPadding(dp(11), dp(5), dp(11), dp(5));
            heroTop.addView(szPill, -2, -2);
        }
        hero.addView(heroTop, -1, -2);

        if (isProgress) {
            Downloads.SmoothBar pb = new Downloads.SmoothBar(ctx);
            pb.update(Transfer.current.progress, false);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, dp(8));
            plp.topMargin = dp(10);
            hero.addView(pb, plp);
        }
        heroCard = hero;
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.bottomMargin = dp(12);
        storeBody.addView(hero, heroLp);

        // 2. 3-TILE HORIZONTAL BENTO ACTION GRID (Favoriet | Bronnen | Map & opties)
        LinearLayout bento = new LinearLayout(ctx);
        bento.setOrientation(LinearLayout.HORIZONTAL);
        boolean starred = m.stars.contains(st.base.key());
        String[][] tiles = {
            {starred ? "liked" : "heart", starred ? "In favorieten" : "Favoriet",
                    starred ? "Bewaard ♥" : "Bewaar spel", starred ? "0xffe11d48" : "0xffdb2777"},
            {st.offers.size() > 1 ? "search" : "screen",
                    st.offers.size() > 1 ? "Uitgaven · " + st.offers.size() : "Spelinfo",
                    st.offers.size() > 1 ? "Kies versie" : "BlueRoms · Specs",
                    "0xff2563eb"},
            {"folder", "Map & opties", Systems.folder(g.system) + " · ZIP", "0xffd97706"}
        };
        for (int i = 0; i < 3; i++) {
            final int slotIdx = i + 1;
            boolean hot = storeSlot == slotIdx && buttonFocus < 0;
            String iconKey = tiles[i][0];
            int accentCol = i == 0 ? 0xffe11d48 : i == 1 ? 0xff2563eb : 0xffd97706;

            LinearLayout tile = new LinearLayout(ctx);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(dp(8), dp(12), dp(8), dp(12));
            tile.setMinimumHeight(dp(118));
            int tileBg = hot ? (night ? 0xff2b161c : 0xfffff1f2)
                    : (i == 0 && starred ? (night ? 0xff24131c : 0xfffff5f7) : surface);
            GradientDrawable shape = round(tileBg, 16);
            shape.setStroke(dp(hot ? 2 : 1), hot ? tint : (i == 0 && starred ? 0xfff43f5e : border));
            tile.setBackground(shape);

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
            tile.addView(med, dp(40), dp(40));

            TextView tLabel = label(tiles[i][1], hot ? tint : ink, 14);
            tLabel.setSingleLine(true);
            tLabel.setEllipsize(TextUtils.TruncateAt.END);
            tLabel.setPadding(0, dp(7), 0, dp(2));
            tile.addView(tLabel, -1, -2);

            TextView tSub = label(tiles[i][2], soft, 11);
            tSub.setTypeface(body);
            tSub.setSingleLine(true);
            tSub.setEllipsize(TextUtils.TruncateAt.END);
            tile.addView(tSub, -1, -2);

            Motion.pressable(tile, .95f);
            tile.setOnClickListener(v -> {
                syncStoreSelection(slotIdx);
                activateStoreSlot(slotIdx);
            });
            bentoCards[i] = tile;
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0)
                tlp.leftMargin = dp(10);
            bento.addView(tile, tlp);
        }
        LinearLayout.LayoutParams bentoLp = new LinearLayout.LayoutParams(-1, -2);
        bentoLp.bottomMargin = dp(10);
        storeBody.addView(bento, bentoLp);

        // 3. COMPACT TAPPABLE STATUS STRIP (TorBox status + ROM-map shortcut)
        LinearLayout strip = new LinearLayout(ctx);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        boolean linked = m.vault.has(Vault.ACCOUNT);
        boolean hasFolder = m.prefs.contains("map." + g.system) || m.prefs.contains("map." + Systems.ROOT);

        TextView tbChip = label(linked ? "✓ TorBox · " + m.links.status() : "TorBox koppelen ›",
                linked ? OK : (night ? 0xffc4b5fd : 0xff5b47c5), 12);
        tbChip.setBackground(round(linked ? (night ? 0xff132a22 : 0xffe6f7f0)
                : (night ? 0xff221c3a : 0xffede9fe), 12));
        tbChip.setSingleLine(true);
        tbChip.setEllipsize(TextUtils.TruncateAt.END);
        tbChip.setPadding(dp(10), 0, dp(10), 0);
        Motion.pressable(tbChip, .96f);
        tbChip.setOnClickListener(v -> {
            m.playSfx(SoundEngine.OPEN);
            m.account();
        });
        strip.addView(tbChip, new LinearLayout.LayoutParams(0, dp(36), 1));

        TextView mapChip = label(hasFolder ? "✓ " + Systems.path(m.prefs, g.system) : "ROM-map kiezen ›",
                hasFolder ? ink : (night ? 0xfffcd34d : 0xff92400e), 12);
        mapChip.setBackground(round(hasFolder ? surface : (night ? 0xff352812 : 0xfffef3c7), 12));
        mapChip.setSingleLine(true);
        mapChip.setEllipsize(TextUtils.TruncateAt.END);
        mapChip.setPadding(dp(10), 0, dp(10), 0);
        Motion.pressable(mapChip, .96f);
        mapChip.setOnClickListener(v -> {
            m.playSfx(SoundEngine.OPEN);
            if (!hasFolder)
                m.folderGuide(null);
            else
                m.platforms.details(g.system);
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, dp(36), 1);
        mlp.leftMargin = dp(8);
        strip.addView(mapChip, mlp);
        storeBody.addView(strip, new LinearLayout.LayoutParams(-1, -2));
        Motion.noFocusHighlight(storeBody);
    }

    // -------------------------------------------------------------------------
    // Deterministic D-pad Navigation for ALL Duo Dialogs (Lists, Store Deck,
    // Confirmations, Info/Release Notes & Inputs — ZERO leaked Presentation focus!)
    // -------------------------------------------------------------------------

    boolean handleKey(KeyEvent e) {
        if (!valid())
            return false;
        int k = e.getKeyCode();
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

        Main m = Main.live;
        // 1. Confirmation / Info / Release-notes / Text-input dialogs (no ListView)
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
                if (buttonFocus >= 0 && buttonFocus < actionOrder.size()) {
                    m.playSfx(SoundEngine.BACK);
                    actionOrder.get(buttonFocus).performClick();
                } else {
                    activateStoreSlot(storeSlot);
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (buttonFocus >= 0)
                    return true;
                if (storeSlot == 0) {
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(1);
                } else {
                    focusButton(0);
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
                if (buttonFocus >= 0 && !actionOrder.isEmpty()) {
                    focusButton(Math.floorMod(buttonFocus + delta, actionOrder.size()));
                } else if (storeSlot >= 1 && storeSlot <= 3) {
                    int next = 1 + Math.floorMod((storeSlot - 1) + delta, 3);
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(next);
                }
                return true;
            }
            return false;
        }

        // Standard scrollable Duo list (Systemen, Integraties, Instellingen, Downloads, etc.)
        ListView backing = dialog.getListView();
        if (backing == null || adapter == null || adapter.getCount() == 0)
            return false;
        if (isConfirm) {
            if (buttonFocus >= 0 && buttonFocus < actionOrder.size()) {
                m.playSfx(SoundEngine.BACK);
                actionOrder.get(buttonFocus).performClick();
            } else {
                m.playSfx(SoundEngine.SELECT);
                activate();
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
            } else if (!actionOrder.isEmpty()) {
                // Single-press immediate transition from LAST enabled row straight to Terug!
                focusButton(0);
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_UP) {
            if (buttonFocus >= 0) {
                buttonFocus = -1;
                m.playSfx(SoundEngine.MOVE);
                int target = adapter.isEnabled(position) ? position : findEnabled(adapter.getCount() - 1, -1);
                if (target >= 0)
                    moveTo(target);
                else
                    focus();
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
            if (buttonFocus >= 0 && !actionOrder.isEmpty()) {
                focusButton(Math.floorMod(buttonFocus + delta, actionOrder.size()));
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
        if (idx < 0 || idx >= actionOrder.size())
            return;
        buttonFocus = idx;
        if (Main.live != null)
            Main.live.playSfx(SoundEngine.MOVE);
        Button b = actionOrder.get(idx);
        if (b != null)
            b.requestFocus();
        if (storeDeck)
            rebuildStoreDeck();
        focus();
    }

    /** Updates visible row highlight borders in-place WITHOUT calling notifyDataSetChanged() (which snaps ListView back to 0!). */
    void updateVisibleHighlights() {
        if (choices == null || adapter == null)
            return;
        boolean isDownloads = Main.live != null && Main.live.downloadsMgr != null && Main.live.downloadsMgr.visible();
        if (isDownloads) {
            int first = choices.getFirstVisiblePosition();
            int top = choices.getChildCount() > 0 ? choices.getChildAt(0).getTop() : 0;
            adapter.notifyDataSetChanged();
            if (choices.getCount() > 0)
                choices.setSelectionFromTop(Math.min(first, choices.getCount() - 1), top);
            return;
        }
        int first = choices.getFirstVisiblePosition();
        for (int c = 0; c < choices.getChildCount(); c++) {
            View child = choices.getChildAt(c);
            int idx = first + c;
            if (idx < 0 || idx >= adapter.getCount())
                continue;
            boolean hot = adapter.isEnabled(idx) && idx == position && buttonFocus < 0;
            GradientDrawable shape = round(hot ? (night ? 0xff2b161c : 0xfffff1f2) : surface, 14);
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
        scrollChoiceIntoView(i);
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
            int first = choices.getFirstVisiblePosition();
            int top = choices.getChildCount() > 0 ? choices.getChildAt(0).getTop() : 0;
            int count = adapter.getCount();
            if (position >= count && count > 0)
                position = count - 1;
            adapter.notifyDataSetChanged();
            if (count > 0) {
                if (position < first || position > choices.getLastVisiblePosition())
                    scrollChoiceIntoView(position);
                else
                    choices.setSelectionFromTop(Math.min(first, count - 1), top);
            }
            header.setText(counter(position, count));
        }
    }

    /**
     * Rock-solid scrolling on real Retroid Pocket Duo & Android 11-16:
     * Never followed by notifyDataSetChanged(), so ListView keeps exact scroll position!
     */
    private void scrollChoiceIntoView(int target) {
        if (choices == null || choices.getCount() == 0)
            return;
        int clamped = Math.max(0, Math.min(choices.getCount() - 1, target));
        if (choices.getHeight() <= 1 || choices.getChildCount() == 0) {
            choices.setSelectionFromTop(clamped, dp(10));
            choices.post(() -> {
                if (valid() && position == clamped) {
                    scrollChoiceIntoView(clamped);
                    updateVisibleHighlights();
                }
            });
            return;
        }
        int first = choices.getFirstVisiblePosition();
        int last = choices.getLastVisiblePosition();
        int margin = dp(10);
        int rowH = Math.max(dp(56), choices.getChildAt(0).getHeight());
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
                ? Math.max(margin, choices.getHeight() - rowH - margin - dp(6))
                : margin;
        choices.setSelectionFromTop(clamped, y);
        choices.post(this::updateVisibleHighlights);
    }

    private void redrawTop() {
        Main m = Main.live;
        if (m == null || m.primary == null)
            return;
        m.primary.invalidate();
        if (m.primary.getChildAt(0) instanceof ContextCard)
            m.primary.getChildAt(0).invalidate();
    }

    /** Only keystrokes travel to the primary field. No copy of the value on the companion. */
    void keys(Context context, LinearLayout box, EditText edit, int mode, boolean search) {
        while (box.getChildCount() > 2 && "keys".equals(box.getChildAt(box.getChildCount() - 1).getTag()))
            box.removeViewAt(box.getChildCount() - 1);
        for (int idx = box.getChildCount() - 1; idx >= 0; idx--)
            if ("keys".equals(box.getChildAt(idx).getTag()))
                box.removeViewAt(idx);
        String[] letters = mode == 2
                ? new String[] {"1234567890", ":/-_.~?@#%", "!$&+*=;(),'", "[]{}|^\\<>\"", "⇧␣⚭⌫×"}
                : new String[] {"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM", search ? "⌫␣×" : "⇧␣⚭⌫×"};
        int n = box.getChildCount();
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
                    title = k.toLowerCase(Locale.ROOT);
                TextView key = button(row, title, false, () -> {
                    if (Main.live != null)
                        Main.live.playSfx(SoundEngine.MOVE);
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
                                        : mode == 0 ? k.toLowerCase(Locale.ROOT)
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
        for (int i = 0; i < actionOrder.size(); i++) {
            Button b = actionOrder.get(i);
            TextView v = buttons.get(b);
            if (v == null)
                continue;
            boolean yes = b == dialog.getButton(-1);
            boolean focused = buttonFocus == i;
            int fillCol;
            int strokeCol;
            int strokeDp;
            int textCol;
            if (yes) {
                fillCol = focused ? SEA : (night ? 0xff7a1822 : 0xffb8232e);
                strokeCol = focused ? GOLD : (night ? 0x55ffffff : 0xff9e1c26);
                strokeDp = focused ? 3 : 1;
                textCol = focused ? WHITE : 0xe0ffffff;
            } else {
                fillCol = focused ? (night ? 0xff2b161c : 0xfffff1f2) : Scene.button;
                strokeCol = focused ? (night ? GOLD : SEA) : border;
                strokeDp = focused ? 3 : 1;
                textCol = focused ? ink : (night ? 0xffcbd5e1 : ink);
            }
            GradientDrawable bg = round(fillCol, 14);
            bg.setStroke(dp(strokeDp), strokeCol);
            v.setBackground(bg);
            v.setTextColor(textCol);
        }
        if (storeDeck)
            rebuildStoreDeck();
        if (choices != null)
            updateVisibleHighlights();
    }

    boolean valid() {
        return dialog.isShowing() && Main.live != null && Main.live.current == dialog;
    }

    void activate() {
        if (!valid())
            return;
        if (storeDeck) {
            activateStoreSlot(storeSlot);
            return;
        }
        ListView list = dialog.getListView();
        if (choices == null || list == null || !choices.isEnabled() || !adapter.isEnabled(position))
            return;
        if (position < choices.getFirstVisiblePosition() || position > choices.getLastVisiblePosition())
            scrollChoiceIntoView(position);
        boolean stayEnabled = Main.live != null && Main.live.downloadsMgr != null && Main.live.downloadsMgr.visible();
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
        if (list != null && list.getItemAtPosition(0).toString().startsWith("Zoek systeem"))
            skip = list.getCount() > 1 && list.getItemAtPosition(1).toString().equals("Alle systemen") ? 2 : 1;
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
        scrollChoiceIntoView(i);
        updateVisibleHighlights();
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
        v.setFocusable(false);
        v.setDefaultFocusHighlightEnabled(false);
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
