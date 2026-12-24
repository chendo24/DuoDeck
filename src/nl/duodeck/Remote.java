package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Lower screen controls on Retroid Pocket Duo / dual-screen Android devices.
 * One page of a squared notebook: the breadcrumb on a folder tab, every choice on its own strip of
 * paper, a keyboard of thick paper keys, and at the foot the buttons with the key that presses them.
 * Owns the D-pad on this screen, fits short menus in one view and glides through long ones.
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
    EditText activeEdit;

    // Controller-navigable tactile keyboard state (for Duo Search & text inputs)
    final List<List<TextView>> kbGrid = new ArrayList<>();
    LinearLayout kbBox;
    TextView kbPreview;
    android.text.TextWatcher kbWatcher;
    int kbRow = -1, kbCol = 0, kbMode = 0;
    boolean kbSearch;
    Inktdoos inktdoos;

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
        final TextView title, sub, chev;
        final Schrift.Schakel pill;
        final Schrift.Merk merk;
        ChoiceHolder(LinearLayout r, ChoiceGlyph g, TextView t, TextView s, Schrift.Schakel p, Schrift.Merk a, TextView c) {
            root = r;
            glyph = g;
            title = t;
            sub = s;
            pill = p;
            merk = a;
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
            if (getWidth() > 0)
                Schrift.vakje(c, kind, getWidth());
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
        p.dimAmount = upper || SoloPage.get(d) != null || m.sheets.pagina(d) ? 0 : .43f;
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
            m.sheets.blad(d, upper);
            for (int i = -3; i < 0; i++) {
                Button b = d.getButton(i);
                if (b != null && b.getVisibility() == VISIBLE) {
                    b.setAlpha(upper ? 0 : 1);
                    b.setOnTouchListener(upper ? (v, e) -> true : null);
                }
            }
        } else
            m.sheets.blad(d, upper);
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
        setBackground(new Schrift.Vel());

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(true);
        box.setClipToPadding(true);
        box.setPadding(Math.round(Papier.korrel * 13), dp(7), dp(12), dp(8));

        Main m = Main.live;
        boolean isGameInfo = m != null && m.gameInfoMgr != null && m.gameInfoMgr.visible();
        addView(box, new LayoutParams(-1, -1));

        ListView list = d.getListView();
        LinearLayout headerBar = new LinearLayout(context);
        headerBar.setOrientation(LinearLayout.HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        header = new Schrift.Tab(context);
        header.setTypeface(black);
        header.setTextColor(ink);
        header.setTextSize(15);
        header.setIncludeFontPadding(false);
        header.setSingleLine(true);
        header.setEllipsize(TextUtils.TruncateAt.START);
        header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), 0, dp(12), 0);
        headerBar.addView(header, new LinearLayout.LayoutParams(0, dp(28), 1));
        box.addView(headerBar, -1, dp(28));

        View stripe = new View(context) {
            @Override
            protected void onDraw(Canvas c) {
                c.drawRect(0, 0, getWidth(), getHeight(), fill(Papier.rand));
            }
        };
        LinearLayout.LayoutParams stripeLp = new LinearLayout.LayoutParams(-1, Math.round(Papier.korrel));
        stripeLp.bottomMargin = dp(7);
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
            Papier.Blad mpBg = round(night ? 0xff2b161c : 0xffffeef0, 10);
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
                    if (getWidth() > 0 && getHeight() > 0)
                        Schrift.meer(c, getWidth(), getHeight(), canScrollVertically(-1), canScrollVertically(1));
                }
            };
            choices.setDivider(null);
            choices.setDividerHeight(listGapPx(list.getCount()));
            choices.setPadding(0, dp(1), 0, dp(1));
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
                    // the two rows with blocks need the height of a button, the others share what is left
                    int vast = Main.live != null && dialog == Main.live.modeDialog ? 2 : 0, blok = dp(50);
                    if (vast > 0) {
                        free -= vast * (blok + gap);
                        count -= vast;
                    }
                    if (count <= 8) {
                        int fitCell = (free - Math.max(0, count - 1) * gap) / Math.max(1, count);
                        visibleRows = fitCell >= dp(36) ? count : Math.max(1, (free + gap) / (dp(44) + gap));
                    } else {
                        visibleRows = Math.max(4, Math.min(6, (free + gap) / (dp(48) + gap)));
                    }
                    int rawCell = (free - Math.max(0, visibleRows - 1) * gap) / Math.max(1, visibleRows);
                    int maxCap = dp(count <= 3 ? 96 : count == 4 ? 76 : count <= 6 ? 62 : 52);
                    int cell = Math.max(dp(36), Math.min(maxCap, rawCell));
                    if (type == 2)
                        cell = Math.max(blok, cell);
                    boolean compactRow = cell < dp(48);

                    if (type == 2) {
                        LinearLayout line = new LinearLayout(context);
                        line.setGravity(Gravity.CENTER_VERTICAL);
                        line.setMinimumHeight(cell);
                        int pad = Math.max(dp(2), Math.min(dp(8), (cell - dp(46)) / 2));
                        line.setPadding(dp(12), pad, dp(10), pad);
                        line.setBackground(Papier.rij(hot));
                        DisplayChoice.bind(Main.live, dialog, i, line, true);
                        DisplayChoice.kleur(line, hot);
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
                        TextView titleV = label("", ink, 17);
                        titleV.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        titleV.setEllipsize(TextUtils.TruncateAt.END);
                        titleV.setIncludeFontPadding(false);
                        copy.addView(titleV, -1, -2);
                        TextView subV = label("", soft, 14);
                        subV.setTypeface(body);
                        subV.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        subV.setSingleLine(true);
                        subV.setEllipsize(TextUtils.TruncateAt.END);
                        subV.setIncludeFontPadding(false);
                        subV.setPadding(0, dp(1.5f), 0, 0);
                        copy.addView(subV, -1, -2);
                        line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
                        Schrift.Merk merkV = new Schrift.Merk(context);
                        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-2, dp(26));
                        mlp.rightMargin = dp(6);
                        line.addView(merkV, mlp);
                        Schrift.Schakel pillV = new Schrift.Schakel(context);
                        pillV.setTypeface(black);
                        pillV.setTextSize(14);
                        line.addView(pillV, dp(72), dp(30));
                        Schrift.Pijl chevV = new Schrift.Pijl(context);
                        line.addView(chevV, dp(26), dp(26));
                        h = new ChoiceHolder(line, glyph, titleV, subV, pillV, merkV, chevV);
                        line.setTag(h);
                    }

                    String[] parts = getItem(i).toString().split("\n", 2);
                    String action = parts[0].replace("＋   ", "").replace("☆   ", "").replace("★   ", "");
                    boolean choice = schakelt(action), on = choice && action.endsWith("Aan"), actief = action.endsWith("·   Actief") || action.endsWith("·  Actief");
                    String headline = choice || actief ? action.substring(0, action.lastIndexOf('·')).trim() : action;
                    String kind = Sheets.symbol(action);

                    h.root.setAlpha(isEnabled(i) ? 1f : .6f);
                    h.root.setMinimumHeight(cell);
                    int vPad = Math.max(dp(compactRow ? 1 : 3), Math.min(dp(8), (cell - dp(compactRow ? 38 : cell >= dp(58) ? 50 : 42)) / 2));
                    h.root.setPadding(dp(12), vPad, dp(10), vPad);
                    h.root.setBackground(Papier.rij(hot));

                    boolean ruim = cell >= dp(72), rustig = cell >= dp(58);
                    int iconSz = dp(compactRow ? 32 : ruim ? 52 : rustig ? 42 : 38);
                    ViewGroup.LayoutParams glp = h.glyph.getLayoutParams();
                    if (glp.width != iconSz) {
                        glp.width = iconSz;
                        glp.height = iconSz;
                        h.glyph.setLayoutParams(glp);
                    }
                    h.glyph.setKind(kind);

                    boolean showSub = parts.length > 1 && cell >= dp(41);
                    h.title.setText(headline);
                    h.title.setTextSize(compactRow ? 15.5f : ruim ? 21f : rustig ? 18.5f : 17f);
                    h.title.setMaxLines(showSub ? 1 : 2);
                    if (showSub) {
                        h.sub.setText(parts[1].replace("\n", "  ·  "));
                        h.sub.setTextSize(compactRow ? 13f : ruim ? 17f : rustig ? 15.5f : 14f);
                        h.sub.setVisibility(VISIBLE);
                        LinearLayout.LayoutParams slp = (LinearLayout.LayoutParams) h.sub.getLayoutParams();
                        // eight rows have to fit without scrolling, so tight rows pull their lines together
                        slp.topMargin = compactRow ? dp(-3) : 0;
                    } else {
                        h.sub.setVisibility(GONE);
                    }

                    h.merk.setVisibility(actief ? VISIBLE : GONE);
                    h.pill.setVisibility(choice ? VISIBLE : GONE);
                    if (choice)
                        h.pill.toon(headline, on);
                    kleur(h, hot);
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
                            : knoppen(d) < 2             ? "Klaar met lezen? Ga dan terug."
                                                         : "Bevestig of ga terug.",
                    soft, 16);
            mid.setTypeface(body);
            mid.setTextSize(23);
            mid.setTextColor(ink);
            mid.setPadding(dp(26), dp(20), dp(26), dp(24));
            EditText edit = d.getWindow().getDecorView().findViewWithTag("input");
            activeEdit = edit;
            if (edit != null) {
                if ("Inloggen bij TorBox".equals(title)) {
                    LinearLayout quick = new LinearLayout(context);
                    quick.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(-1, dp(44));
                    qlp.bottomMargin = dp(6);
                    box.addView(quick, qlp);
                    TextView openTb = button(quick, "TorBox Instellingen  ›", true,
                            () -> TorBoxSetup.launchInApp(Main.live, TorBoxSetup.SETTINGS_URL));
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
                    openTb.setTag("quick");
                    pasteTb.setTag("quick");
                    quick.setTag("tbQuickRow");
                }
                keys(context, box, edit, 0, title.startsWith("Zoek"));
            } else if (Inktdoos.open(m)) {
                inktdoos = new Inktdoos(context, m, this);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(-1, 0, 1);
                ilp.setMargins(dp(4), dp(8), 0, dp(8));
                box.addView(inktdoos, ilp);
            } else {
                Schrift.Notitie plek = new Schrift.Notitie(context, !title.startsWith("Welkom"));
                plek.addView(mid, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
                box.addView(plek, new LinearLayout.LayoutParams(-1, 0, 1));
            }
            View msg = d.findViewById(android.R.id.message);
            // Android puts a layout between the text and the part that scrolls
            ViewParent rol = msg == null || msg.getVisibility() != VISIBLE ? null : msg.getParent();
            while (rol instanceof View && !(rol instanceof ScrollView)) rol = rol.getParent();
            if (rol instanceof ScrollView) {
                ScrollView scroll = (ScrollView) rol;
                topScroll = scroll;
                LinearLayout arrows = new LinearLayout(context);
                arrows.setGravity(Gravity.CENTER);
                box.addView(arrows, -1, dp(50));
                button(arrows, "▲   Lees terug", false, () -> scroll.pageScroll(FOCUS_UP));
                button(arrows, "▼   Lees verder", false, () -> scroll.pageScroll(FOCUS_DOWN));
                Runnable kijk = () -> arrows.setVisibility(
                        scroll.canScrollVertically(-1) || scroll.canScrollVertically(1) ? VISIBLE : GONE);
                scroll.post(kijk);
                // the upper page gets its size a moment later than this one
                scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> arrows.post(kijk));
            }
        }
        boolean vraag = choices == null && inktdoos == null && !storeDeck && !gameInfoDeck && activeEdit == null;
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, dp(vraag ? 64 : 48));
        rowLp.topMargin = dp(vraag ? 8 : 6);
        box.addView(row, rowLp);
        for (int id : new int[] {-3, -2, -1}) {
            Button b = d.getButton(id);
            if (b != null && b.getVisibility() == VISIBLE) {
                actionOrder.add(b);
                TextView v = button(row, ((choices != null || storeDeck || gameInfoDeck) && id == -2 ? "B   " : "") + b.getText().toString(),
                        id == -1, () -> b.performClick());
                buttons.put(b, v);
                if (choices == null && !storeDeck && !gameInfoDeck && v instanceof Schrift.Knop) {
                    v.setTextSize(vraag ? 20 : 17);
                    ((Schrift.Knop) v).metA = true;
                    if (id == -2)
                        ((Schrift.Knop) v).toets = "B";
                    else if (id == -1 && activeEdit != null)
                        ((Schrift.Knop) v).toets = "START";
                }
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
        } else if (inktdoos != null) {
            buttonFocus = -1;
        } else if (!actionOrder.isEmpty()) {
            // If an on-screen controller keyboard is active, start focus right on the keyboard (Q)!
            if (activeEdit != null && !kbGrid.isEmpty()) {
                buttonFocus = -1;
                kbRow = Math.min(1, kbGrid.size() - 1);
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
            m.playSfx(SoundEngine.SELECT);
            ListView list = dialog.getListView();
            if (list != null && list.getCount() > 0)
                list.performItemClick(list.getChildAt(0), 0, list.getAdapter().getItemId(0));
            else
                st.primary();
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
            Papier.Blad heroShape = round(heroBg, 15);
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
                Papier.vlak(c, 0, 0, s, s, s * .30f, s * .30f,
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
                Papier.Blad shape = round(tileBg, 14);
                shape.setStroke(dp(1), i == 0 && starred ? 0xfff43f5e : border);
                tile.setBackground(shape);
            }

            View med = new View(ctx) {
                protected void onDraw(Canvas c) {
                    float s = getWidth(), mid = s / 2f;
                    boolean fillHeart = iconKey.equals("liked");
                    int bgC = fillHeart ? 0xffe11d48
                            : iconKey.equals("heart") ? (night ? 0xff26324b : 0xffeae4d8) : accentCol;
                    Papier.vlak(c, 0, 0, s, s, s * .34f, s * .34f, fill(bgC));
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
            boolean selfSfx = storeDeck || gameInfoDeck
                    || (m != null && ((m.downloadsMgr != null && m.downloadsMgr.visible())
                            || (m.libraryMgr != null && m.libraryMgr.visible())));
            if (!selfSfx && m != null)
                m.playSfx(SoundEngine.SELECT);
            activate();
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
            boolean isKbConfirm = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER;
            boolean isKbSubmit = k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_BUTTON_START;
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

        // 0. The box of pencils: a grid of its own, with the buttons below it
        if (inktdoos != null) {
            if (buttonFocus < 0) {
                if (!inktdoos.toets(k, true))
                    focusButton(0);
            } else if (isConfirm)
                triggerFocusedFooter();
            else if (k == KeyEvent.KEYCODE_DPAD_UP) {
                buttonFocus = -1;
                m.playSfx(SoundEngine.MOVE);
                focus();
            } else if (k != KeyEvent.KEYCODE_DPAD_DOWN)
                focusButton(Math.floorMod(buttonFocus + (k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1), Math.max(1, footerCount())));
            return true;
        }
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
                boolean customList = (m.downloadsMgr != null && m.downloadsMgr.visible())
                        || (m.libraryMgr != null && m.libraryMgr.visible());
                if (!customList)
                    m.playSfx(SoundEngine.SELECT);
                activate();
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
            child.setBackground(Papier.rij(hot));
            if (child.getTag() instanceof ChoiceHolder)
                kleur((ChoiceHolder) child.getTag(), hot);
            else
                DisplayChoice.kleur(child, hot);
        }
    }
    private static void kleur(ChoiceHolder h, boolean hot) {
        h.title.setTextColor(Papier.rijTekst(hot));
        h.sub.setTextColor(Papier.rijTekst2(hot));
        h.chev.setVisibility(h.pill.getVisibility() == VISIBLE && !hot ? GONE : VISIBLE);
        if (h.chev instanceof Schrift.Pijl)
            ((Schrift.Pijl) h.chev).stand(hot);
    }
    private static int knoppen(AlertDialog d) {
        int n = 0;
        for (int i = -3; i < 0; i++)
            if (d.getButton(i) != null && d.getButton(i).getVisibility() == VISIBLE)
                n++;
        return n;
    }
    /** Rows that carry their own state are switches. */
    static boolean schakelt(String action) {
        return action.endsWith("   ·   Aan") || action.endsWith("   ·   Uit");
    }
    /** Another ink was picked: everything here reads its colours while drawing. */
    void kleuren() {
        header.invalidate();
        if (inktdoos != null)
            inktdoos.invalidate();
        focus();
        invalidate();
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
    }

    private void updateKbPreview() {
        if (kbPreview == null || activeEdit == null)
            return;
        CharSequence raw = activeEdit.getText();
        String s = raw == null ? "" : raw.toString();
        if (s.isEmpty()) {
            kbPreview.setText(kbSearch ? "Typ met D-pad en A, of tik…" : "Voer tekst in…");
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
        if (!(tv instanceof Schrift.Knop))
            return;
        Schrift.Knop k = (Schrift.Knop) tv;
        k.vul = special ? Papier.map : 0;
        if (flash || k.flits)
            k.flits(flash);
        k.stand(false, focused, false);
    }

    private static boolean isSpecialKey(Object tag) {
        return "⌫".equals(tag) || "␣".equals(tag) || "×".equals(tag)
                || "⚭".equals(tag) || "⇧".equals(tag) || "paste".equals(tag) || "quick".equals(tag);
    }

    private void updateKbHighlights() {
        for (int r = 0; r < kbGrid.size(); r++) {
            List<TextView> row = kbGrid.get(r);
            for (int c = 0; c < row.size(); c++) {
                TextView tv = row.get(c);
                boolean focused = buttonFocus < 0 && r == kbRow && c == kbCol;
                styleKeycap(tv, focused, false, isSpecialKey(tv.getTag()));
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

        // Recent search chips strip right above Duo keyboard ONLY for store game searches (preserves kbGrid indices!)
        if (search && Main.live != null && Main.live.currentTitle.startsWith("Zoek in ")) {
            List<String> rec = Main.live.recentSearches();
            if (!rec.isEmpty()) {
                HorizontalScrollView hs = new HorizontalScrollView(context);
                hs.setTag("keys");
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout strip = new LinearLayout(context);
                strip.setOrientation(LinearLayout.HORIZONTAL);
                strip.setGravity(Gravity.CENTER_VERTICAL);
                for (int ri = 0; ri < rec.size(); ri++) {
                    final String term = rec.get(ri);
                    TextView chip = label(term, ink, 15);
                    chip.setBackground(new Papier.Blad(Papier.kaart, Papier.rand, dp(6), 1));
                    chip.setIncludeFontPadding(false);
                    chip.setPadding(dp(11), 0, dp(13), dp(2));
                    chip.setSingleLine(true);
                    chip.setSoundEffectsEnabled(false);
                    Motion.pressable(chip, .95f);
                    chip.setOnClickListener(v -> {
                        if (!valid())
                            return;
                        edit.setText(term);
                        edit.setSelection(term.length());
                        Button pos = dialog.getButton(-1);
                        if (pos != null && pos.getVisibility() == VISIBLE)
                            pos.performClick();
                    });
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(32));
                    if (ri > 0)
                        clp.leftMargin = dp(6);
                    strip.addView(chip, clp);
                }
                hs.addView(strip, -2, dp(32));
                LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(-1, dp(32));
                hslp.bottomMargin = dp(6);
                box.addView(hs, insertAt++, hslp);
            }
        }

        LinearLayout bar = new LinearLayout(context);
        bar.setTag("keys");
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), 0, dp(12), dp(6));
        bar.setBackground(new Sheets.Regel());

        kbPreview = label("", soft, 26);
        kbPreview.setIncludeFontPadding(false);
        kbPreview.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        kbPreview.setSingleLine(true);
        kbPreview.setEllipsize(TextUtils.TruncateAt.START);
        bar.addView(kbPreview, new LinearLayout.LayoutParams(0, -1, 1));

        String favLbl = Main.live != null ? Main.live.controls.favLabel() : "Y";
        String spLbl = Main.live != null ? Main.live.controls.mediaLabel() : "X";

        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(52));
        barLp.bottomMargin = dp(5);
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
        int kbOffset = kbGrid.size();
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
                String title = k.equals("⌫") ? "Wis"
                        : k.equals("␣")      ? "Spatie"
                        : k.equals("×")      ? "Leeg"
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
                spec.setMargins(dp(3f), dp(2.5f), dp(3f), dp(2.5f));
                key.setLayoutParams(spec);
                key.setTextSize(isSpecial ? 16 : 22);
                if (key instanceof Schrift.Knop) {
                    // both keys that do the same are shown on the key itself
                    Schrift.Knop kn = (Schrift.Knop) key;
                    kn.toets = k.equals("⌫") ? favLbl : k.equals("␣") ? spLbl : k.equals("×") ? "L2" : "";
                    kn.ook = k.equals("⌫") ? "L1" : k.equals("␣") ? "R1" : "";
                }
                styleKeycap(key, false, false, isSpecial);
                rowKeys.add(key);
            }
        }
        if (!search) {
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
            spec.setMargins(dp(3f), dp(2.5f), dp(3f), dp(2.5f));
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

    /** Edge around the one thing on the page that has the cursor. */
    private Drawable focusFrame(int fillColor, float radiusDp, int outerRing, int gapColor) {
        Papier.Blad b = new Papier.Blad(fillColor, 0, dp(radiusDp), 0);
        b.setStroke(Math.round(Papier.korrel * 2), outerRing);
        return b;
    }

    private void styleFooterButton(TextView v, boolean isPrimary, boolean focused, boolean disabled) {
        if (v == null)
            return;
        if (v instanceof Schrift.Knop) {
            ((Schrift.Knop) v).stand(isPrimary, focused, disabled);
            return;
        }
        v.setBackground(Papier.knopBlad(focused, isPrimary));
        v.setTextColor(Papier.knopTekst(focused, isPrimary));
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
        if (inktdoos != null)
            inktdoos.invalidate();
    }

    boolean valid() {
        return dialog.isShowing() && Main.live != null && Main.live.current == dialog;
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
        String rij = adapter.getItem(position).toString().split("\n", 2)[0];
        if (schakelt(rij))
            Schrift.Schakel.gezet(rij.substring(0, rij.lastIndexOf('·')).trim(), rij.endsWith("Aan"));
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
        scrollChoiceIntoView(i, false);
        updateVisibleHighlights();
    }

    protected void onDetachedFromWindow() {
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
        Schrift.Knop v = new Schrift.Knop(getContext());
        v.setTypeface(black);
        v.setText(title);
        v.setTextSize(17);
        v.setTextColor(yes ? Papier.opAccent : ink);
        v.hoofd = yes;
        v.setMaxLines(2);
        v.setFocusable(false);
        v.setSoundEffectsEnabled(false);
        v.setDefaultFocusHighlightEnabled(false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        p.setMargins(dp(4), 0, dp(4), 0);
        row.addView(v, p);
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

    Papier.Blad round(int color, float radius) {
        Papier.Blad r = new Papier.Blad();
        r.setColor(color);
        r.setCornerRadius(dp(radius));
        return r;
    }
}
