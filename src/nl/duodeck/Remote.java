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
    View.OnLayoutChangeListener topScrollLayoutListener;
    EditText activeEdit;

    // Controller-navigable tactile keyboard state (for Duo Search & text inputs)
    final List<List<TextView>> kbGrid = new ArrayList<>();
    LinearLayout kbBox;
    TextView kbPreview;
    android.text.TextWatcher kbWatcher;
    int kbRow = -1, kbCol = 0, kbMode = 0, kbLetterStart = 0;
    boolean kbSearch;
    Inktdoos inktdoos;

    // Bespoke Store Command Deck & Dual-Screen GameInfo state
    boolean storeDeck;
    boolean gameInfoDeck;
    int storeSlot = 0; // 0 = Hero CTA, 1 = Favoriet, 2 = Bronnen/Spelinfo, 3 = Map & opties
    int storeBackingRow = -1;
    LinearLayout storeBody;
    Spelblad.Dek werkblad;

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
            // Foto's with the key that opens them, right in the header
            mediaPill = new Spelblad.Fotoknop(context, m);
            mediaPill.setOnClickListener(v -> {
                if (isGameInfo && m.gameInfoMgr != null)
                    m.gameInfoMgr.openLightbox();
                else
                    MediaLightbox.openForGame(m, m.currentGame);
            });
            headerBar.addView(mediaPill, -2, dp(28));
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
            // the console stands on the pop-up page above, so this path only tells where you are
            header.setText(m.nav.trail(m.nav.page, true));
            storeBody = new LinearLayout(context);
            storeBody.setOrientation(LinearLayout.VERTICAL);
            storeBody.setGravity(Gravity.CENTER_VERTICAL);
            storeBody.setPadding(0, 0, 0, dp(6));
            box.addView(storeBody, new LinearLayout.LayoutParams(-1, 0, 1));
            rebuildStoreDeck();
            if (Spelblad.nieuw(m)) {
                // the page turns inside its own screen; everything on it already works
                Spelblad.slaOm(storeBody);
                post(() -> {
                    animate().cancel();
                    setAlpha(1);
                    setTranslationY(0);
                });
            }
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
                            ? "Wat wil je doen?"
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
                    openTb.setTag("quickTb");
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
            while (rol != null && !(rol instanceof ScrollView)) rol = rol.getParent();
            if (rol != null) {
                ScrollView scroll = (ScrollView) rol;
                topScroll = scroll;
                LinearLayout arrows = new LinearLayout(context);
                arrows.setGravity(Gravity.CENTER);
                box.addView(arrows, -1, dp(50));
                button(arrows, "▲   Lees terug", false, () -> scroll.pageScroll(FOCUS_UP));
                button(arrows, "▼   Lees verder", false, () -> scroll.pageScroll(FOCUS_DOWN));
                Runnable syncArrows = () -> arrows.setVisibility(
                        scroll.canScrollVertically(-1) || scroll.canScrollVertically(1) ? VISIBLE : GONE);
                // the upper page gets its size a moment later than this one
                topScrollLayoutListener = (v, l, t, r, b, ol, ot, or, ob) -> scroll.post(syncArrows);
                scroll.addOnLayoutChangeListener(topScrollLayoutListener);
                scroll.post(syncArrows);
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
                        id == -1, () -> {
                            if (id != -2 || !sluitFotos())
                                b.performClick();
                        });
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
            accept = button(row, jaTekst(), true, () -> {
                if (MediaLightbox.active != null)
                    MediaLightbox.active.doeActie();
                else
                    activate();
            });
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
        if (m.store.infoIndex == listRow)
            return 2;
        int total = m.store.labels.size();
        if (listRow == (m.store.infoIndex > 0 ? m.store.infoIndex : total) - 1)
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
            return m.store.infoIndex > 0 ? m.store.infoIndex - 1 : total - 1;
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
        Spelblad.duw(slot);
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
        if (werkblad == null) {
            werkblad = new Spelblad.Dek(getContext(), m, slot -> {
                syncStoreSelection(slot);
                activateStoreSlot(slot);
            });
            storeBody.addView(werkblad, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        werkblad.zet(storeSlot, buttonFocus < 0);
        if (mediaPill instanceof Spelblad.Fotoknop)
            ((Spelblad.Fotoknop) mediaPill).bij();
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
        if (!leeft())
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
        if (!(tv instanceof Schrift.Knop)) {
            // a slip with a word that was searched for before
            tv.setBackground(focused || flash ? focusFrame(Papier.strook, 6, Papier.accent)
                    : new Papier.Blad(Papier.kaart, Papier.rand, dp(6), 1));
            tv.setTextColor(focused || flash ? Papier.strookTekst : "recentWis".equals(tv.getTag()) ? soft : ink);
            return;
        }
        Schrift.Knop k = (Schrift.Knop) tv;
        k.vul = special ? Papier.map : 0;
        if (flash || k.flits)
            k.flits(flash);
        // the button that opens TorBox stays the main one of its page, with or without the cursor
        k.stand("quickTb".equals(tv.getTag()), focused, false);
    }

    private static boolean isSpecialKey(Object tag) {
        return "⌫".equals(tag) || "␣".equals(tag) || "×".equals(tag)
                || "⚭".equals(tag) || "⇧".equals(tag) || "paste".equals(tag)
                || "quick".equals(tag) || "quickTb".equals(tag);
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
                    TextView chip = label(term, ink, 15);
                    chip.setTag("recent");
                    chip.setIncludeFontPadding(false);
                    chip.setPadding(dp(11), 0, dp(13), dp(2));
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
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(32));
                    if (ri > 0)
                        clp.leftMargin = dp(6);
                    strip.addView(chip, clp);
                    recentRow.add(chip);
                }
                TextView clr = label("Wis lijst", soft, 15);
                clr.setTag("recentWis");
                clr.setContentDescription("Recente zoektermen wissen");
                clr.setIncludeFontPadding(false);
                clr.setPadding(dp(11), 0, dp(13), dp(2));
                clr.setSingleLine(true);
                clr.setSoundEffectsEnabled(false);
                Motion.pressable(clr, .95f);
                clr.setOnClickListener(v -> {
                    if (!valid())
                        return;
                    Motion.haptic(clr, true);
                    Main.live.playSfx(SoundEngine.BACK);
                    Main.live.clearRecentSearches();
                    keys(context, box, edit, kbMode, search);
                    kbRow = Math.min(kbLetterStart + 1, kbGrid.size() - 1);
                    kbCol = 0;
                    updateKbHighlights();
                });
                styleKeycap(clr, false, false, true);
                LinearLayout.LayoutParams xlp = new LinearLayout.LayoutParams(-2, dp(32));
                xlp.leftMargin = dp(6);
                strip.addView(clr, xlp);
                recentRow.add(clr);
                kbGrid.add(recentRow);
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
                if (k.equals("⚭") || k.equals("⇧"))
                    key.setContentDescription(title.equals("abc") ? "Kleine letters" : title.equals("ABC") ? "Hoofdletters" : "Leestekens");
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
        // the page of TorBox already has a paste key of its own, above the keys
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
                } else if (Main.live != null)
                    Main.live.toast(raw == null ? "Klembord is leeg." : "Deze tekst is te lang om te plakken.");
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
        if (!leeft())
            return;
        Main m = Main.live;
        boolean pad = m.controls.pad;
        if (mediaPill != null)
            mediaPill.setText(m.controls.mediaLabel() + "  Foto's");
        if (activeEdit != null && kbBox != null)
            keys(getContext(), kbBox, activeEdit, kbMode, kbSearch);
        if (accept != null) {
            accept.setVisibility(pad ? VISIBLE : GONE);
        }
        if (buttonFocus >= footerCount())
            buttonFocus = footerCount() - 1;
        focus();
    }

    /** Edge around the one thing on the page that has the cursor. */
    private Drawable focusFrame(int fillColor, float radiusDp, int outerRing) {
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

    private String jaTekst() {
        return gameInfoDeck ? "A   Openen" : "A   Bevestigen";
    }
    /** Closes the photos that stand open above; false when there are none. */
    private static boolean sluitFotos() {
        if (MediaLightbox.active == null)
            return false;
        Main.live.playSfx(SoundEngine.BACK);
        MediaLightbox.active.dismiss();
        return true;
    }
    /** The photos above opened, closed or got another button: B and A belong to them for that time. */
    static void fotos(Main m) {
        if (m.second != null && m.second.getChildAt(0) instanceof Remote && ((Remote) m.second.getChildAt(0)).valid())
            ((Remote) m.second.getChildAt(0)).focus();
    }
    /** Puts on the buttons at the foot what B and A do right now. */
    private void voet() {
        if (accept == null)
            return;
        MediaLightbox foto = MediaLightbox.active;
        Button terug = dialog.getButton(-2);
        TextView back = buttons.get(terug);
        if (back != null)
            zet(back, (Main.live.controls.pad ? "B   " : "‹   ") + (foto != null ? "Sluiten" : terug.getText()));
        String doet = foto == null ? null : foto.actieTekst();
        zet(accept, foto == null ? jaTekst() : doet == null ? accept.getText().toString() : "A   " + doet);
        if (foto == null)
            return;
        for (TextView v : buttons.values())
            styleFooterButton(v, false, false, v != back);
        ((Schrift.Knop) accept).zonderA = false;
        styleFooterButton(accept, true, false, doet == null);
    }
    private static void zet(TextView v, String tekst) {
        if (!tekst.contentEquals(v.getText()))
            v.setText(tekst);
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
            if (accept instanceof Schrift.Knop && ((Schrift.Knop) accept).zonderA != (buttonFocus >= 0 && !acceptFocused)) {
                ((Schrift.Knop) accept).zonderA ^= true;
                accept.invalidate();
            }
            styleFooterButton(accept, true, acceptFocused, !enabled);
        }
        voet();
        if (storeDeck)
            rebuildStoreDeck();
        if (gameInfoDeck && Main.live != null && Main.live.gameInfoMgr != null)
            Main.live.gameInfoMgr.updateDuoFocusVisuals();
        if (choices != null)
            updateVisibleHighlights();
        if (inktdoos != null)
            inktdoos.invalidate();
    }

    /** This page still belongs to the window that is open. */
    private boolean leeft() {
        return dialog.isShowing() && Main.live != null && Main.live.current == dialog;
    }
    /** And it may be used: not while a photo lies over the other screen. */
    boolean valid() {
        return leeft() && MediaLightbox.active == null;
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
