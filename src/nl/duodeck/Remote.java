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
    int backingTarget = -1;
    long backingSyncAt;
    AdapterView.OnItemSelectedListener selection;
    ListView choices;
    Motion.ListGlide choicesGlide;
    int lastListHeight;
    TextView header;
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
    int kbRow = -1, kbCol = 0, kbMode = 0, kbLetterStart = 0;
    boolean kbSearch;
    Inktdoos inktdoos;

    // Bespoke Store Command Deck & Dual-Screen GameInfo state
    boolean storeDeck;
    boolean gameInfoDeck;
    int storeSlot = 0; // 0 = Hero CTA, 1..storeBentoCount() = Bento tiles ([Andere bestanden], [Updates & DLC], Spelinfo, ROM-map & opties)
    int storeBackingRow = -1;
    LinearLayout storeBody;
    /** Tells how to read on when the text above does not fit. */
    LinearLayout scrollCue;
    Spelblad.Dek werkblad;

    static final class ChoiceHolder {
        final LinearLayout root;
        final ChoiceGlyph glyph;
        final TextView title, sub, chev;
        final Schrift.Schakel pill;
        final Schrift.Merk merk;
        /** The colours and state this row was dressed in last. */
        int stempel = -1;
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
        w.getDecorView().setImportantForAccessibility(hide ? IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        p.dimAmount = upper || SoloPage.get(d) != null || m.sheets.pagina(d) ? 0 : .43f;
        if (hide)
            p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else
            p.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        w.setAttributes(p);
        if (d.getListView() == null) {
            if (richDuo) {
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
                    b.setImportantForAccessibility(upper ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                    b.setOnTouchListener(upper ? (v, e) -> true : null);
                }
            }
        } else
            m.sheets.blad(d, upper);
        float wantDim = upper || SoloPage.get(d) != null || m.sheets.pagina(d) ? 0 : .43f;
        if (Math.abs(w.getAttributes().dimAmount - wantDim) > .01f)
            w.setDimAmount(wantDim);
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

        boolean fileChoices = m != null && ("Andere bestanden".equals(m.currentTitle)
                || "Kies bestand".equals(m.currentTitle) || "Kies bron".equals(m.currentTitle));
        boolean isStore = !isGameInfo && list != null && list.getCount() > 0 && m != null
                && m.store != null && m.currentGame != null && m.versions == null
                && m.store.edition == m.currentGame && !fileChoices;

        if (isGameInfo) {
            gameInfoDeck = true;
            header.setText(android.text.TextUtils.join("   ›   ", new String[]{T.ui("Winkel"), Systems.label(m.gameInfoMgr.store.base.system), T.ui(GameInfo.TITLE)}));
            box.addView(m.gameInfoMgr.buildDuoPanel(context), new LinearLayout.LayoutParams(-1, 0, 1));
        } else if (isStore) {
            storeDeck = true;
            position = Math.max(0, Math.min(list.getCount() - 1, Math.max(m.option, list.getSelectedItemPosition())));
            storeBackingRow = position;
            int maxSlot = storeBentoCount();
            storeSlot = Math.min(maxSlot, position == 0 && m.store.lastDuoSlot > 0 ? m.store.lastDuoSlot : listRowToStoreSlot(position));
            // the console stands on the pop-up page above, so this path only tells where you are
            header.setText(T.ui(m.nav.trail(m.nav.page, true)));
            storeBody = new LinearLayout(context);
            storeBody.setOrientation(LinearLayout.VERTICAL);
            storeBody.setGravity(Gravity.CENTER_VERTICAL);
            storeBody.setPadding(0, 0, 0, dp(6));
            box.addView(storeBody, new LinearLayout.LayoutParams(-1, 0, 1));
            rebuildStoreDeck();
            if (Spelblad.nieuw(m)) {
                // the page turns inside its own screen; everything on it already works
                Spelblad.slaOm(storeBody);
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
            // 0 = none, 1 = pending initial restore, 2 = restored (prevent second callback from clobbering)
            final int[] restoreScroll = {
                m != null && m.nav.page != null && m.nav.page.hasScroll
                        && m.nav.page.scrollPos == position && m.nav.page.scrollTop >= 0 ? 1 : 0
            };
            final int restoreScrollTop = restoreScroll[0] == 1 ? m.nav.page.scrollTop : 0;
            header.setText(counter(position, list.getCount()));
            choices = new ListView(context) {
                private boolean gevraagd;
                @Override
                public void setSelection(int pos) {
                    if (choicesGlide != null && !choicesGlide.hopping)
                        choicesGlide.cancel();
                    gevraagd = true;
                    super.setSelection(pos);
                }
                @Override
                public void setSelectionFromTop(int pos, int y) {
                    if (choicesGlide != null && !choicesGlide.hopping)
                        choicesGlide.cancel();
                    gevraagd = true;
                    super.setSelectionFromTop(pos, y);
                }
                @Override
                protected void onLayout(boolean changed, int l, int t, int r, int b) {
                    // With a controller (!isInTouchMode()), Android's ListView re-anchors around its stale
                    // mSelectedPosition on every requestLayout(), jumping far up the list. Anchor on the first
                    // visible ENABLED row so AOSP's lookForSelectablePosition() never shifts disabled top rows away.
                    if (!gevraagd && !isInTouchMode() && getChildCount() > 0) {
                        ListAdapter ad = getAdapter();
                        int first = getFirstVisiblePosition();
                        int count = getCount();
                        int padTop = getPaddingTop();
                        for (int k = 0; k < getChildCount() && first + k < count; k++) {
                            if (ad == null || ad.isEnabled(first + k)) {
                                super.setSelectionFromTop(first + k, getChildAt(k).getTop() - padTop);
                                break;
                            }
                        }
                    }
                    gevraagd = false;
                    super.onLayout(changed, l, t, r, b);
                }
                @Override
                protected void dispatchDraw(Canvas c) {
                    super.dispatchDraw(c);
                    if (getWidth() > 0 && getHeight() > 0)
                        Schrift.meer(c, getWidth(), getHeight(), canScrollVertically(-1), canScrollVertically(1), fileChoices);
                }
            };
            choices.setFocusable(false);
            choices.setFocusableInTouchMode(false);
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
                    final boolean firstMeasure = lastListHeight == 0;
                    lastListHeight = nh;
                    // Post outside performLayout() so setSelectionFromTop's requestLayout() is never dropped by ViewRootImpl!
                    choices.post(() -> {
                        if (!valid() || adapter == null)
                            return;
                        // filling a list again that opens at a row would show its beginning for a moment
                        if (!choicesGlide.landt()) {
                            choices.setDividerHeight(listGapPx(adapter.getCount()));
                            adapter.notifyDataSetChanged();
                        }
                        if ((restoreScroll[0] == 1 || (firstMeasure && restoreScroll[0] == 2))
                                && position < choices.getCount()) {
                            restoreScroll[0] = 2;
                            choices.setSelectionFromTop(position, restoreScrollTop);
                            choices.post(this::updateVisibleHighlights);
                        } else {
                            restoreScroll[0] = 0;
                            if (!choicesGlide.landt())
                                scrollChoiceIntoView(position, true);
                        }
                    });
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
                    if (Main.live != null && dialog == Main.live.modeDialog && i == 0)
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
                        View dv = Main.live.downloadsMgr.buildRowView(context, i, hot, true, convert);
                        dv.setTag(i);
                        return dv;
                    }
                    if (type == 3) {
                        View lv = Main.live.libraryMgr.buildRowView(context, i, hot, true, convert);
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
                    // the row with blocks needs the height of a button, the others share what is left
                    int vast = Main.live != null && dialog == Main.live.modeDialog ? 1 : 0, blok = dp(50);
                    if (vast > 0) {
                        free -= vast * (blok + gap);
                        count -= vast;
                    }
                    if (count <= 8) {
                        int fitCell = (free - Math.max(0, count - 1) * gap) / Math.max(1, count);
                        visibleRows = fitCell >= dp(36) ? count : Math.max(1, (free + gap) / (dp(44) + gap));
                    } else {
                        // Fill the viewport with whole rows. A hard 52dp cap used to expose
                        // half a label under the bottom button on the Duo at this density.
                        visibleRows = Math.max(1, Math.min(count, (free + gap) / (dp(54) + gap)));
                    }
                    int rawCell = (free - Math.max(0, visibleRows - 1) * gap) / Math.max(1, visibleRows);
                    int maxCap = count > 8 ? rawCell : dp(count <= 3 ? 96 : count == 4 ? 76 : count <= 6 ? 62 : 56);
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
                    if (fileChoices && !kind.startsWith("badge:"))
                        kind = "download";

                    h.root.setAlpha(isEnabled(i) ? 1f : .6f);
                    h.root.setMinimumHeight(cell);
                    int vPad = Math.max(dp(compactRow ? 1 : 3), Math.min(dp(8), (cell - dp(compactRow ? 38 : cell >= dp(58) ? 50 : 42)) / 2));
                    h.root.setPadding(dp(12), vPad, dp(10), vPad);
                    h.root.setBackground(Papier.rij(hot));

                    boolean quick = FolderArt.setup(action);
                    if (quick && RomSetup.MENU.equals(Main.live.currentTitle)) {
                        cell = Math.max(cell, Math.min(dp(154), rawCell));
                        h.root.setMinimumHeight(cell);
                    }
                    boolean ruim = cell >= dp(72), rustig = cell >= dp(58);
                    int iconSz = quick ? Math.max(dp(32), Math.min(dp(92), cell - dp(14)))
                            : dp(compactRow ? 32 : ruim ? 52 : rustig ? 42 : 38);
                    ViewGroup.LayoutParams glp = h.glyph.getLayoutParams();
                    if (glp.width != iconSz) {
                        glp.width = iconSz;
                        glp.height = iconSz;
                        h.glyph.setLayoutParams(glp);
                    }
                    h.glyph.setKind(kind);

                    boolean showSub = parts.length > 1 && cell >= dp(41);
                    h.title.setText(T.title(Main.live.currentTitle, headline));
                    h.title.setTextSize(compactRow ? 15.5f : quick && cell >= dp(110) ? 24f : ruim ? 21f : rustig ? 18.5f : 17f);
                    h.title.setMaxLines(showSub && !quick ? 1 : 2);
                    if (showSub) {
                        h.sub.setText(T.folderDetail(Main.live.currentTitle, action, parts[1].replace("\n", "  ·  ")));
                        h.sub.setTextSize(compactRow ? 13f : ruim ? 17f : rustig ? 15.5f : 14f);
                        h.sub.setVisibility(VISIBLE);
                        LinearLayout.LayoutParams slp = (LinearLayout.LayoutParams) h.sub.getLayoutParams();
                        // eight rows have to fit without scrolling, so tight rows pull their lines together
                        slp.topMargin = compactRow ? dp(-3) : 0;
                    } else {
                        h.sub.setVisibility(GONE);
                    }

                    int check = m != null && m.check != null && m.check.dialog == dialog
                            ? m.check.state(i) : SourceCheck.IDLE;
                    h.merk.stand(check);
                    h.merk.setVisibility(actief || check != SourceCheck.IDLE ? VISIBLE : GONE);
                    h.pill.setVisibility(choice ? VISIBLE : GONE);
                    if (choice)
                        h.pill.toon(headline, on);
                    kleur(h, hot);
                    return h.root;
                }
            };
            choices.setAdapter(adapter);
            if (m != null && m.nav.page != null && m.nav.page.land) {
                Nav.Page hier = m.nav.page;
                choicesGlide.landen(position, () -> hier.land = false);
            }
            choices.post(() -> {
                if (valid()) {
                    if (restoreScroll[0] == 1 && choices.getHeight() > 1 && position < choices.getCount()) {
                        restoreScroll[0] = 2;
                        choices.setSelectionFromTop(position, restoreScrollTop);
                    } else if (restoreScroll[0] == 0 && !choicesGlide.landt()) {
                        scrollChoiceIntoView(position, true);
                    }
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
                            syncBacking(list, target);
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
                    if (backingTarget >= 0) {
                        if (i == backingTarget) {
                            backingTarget = -1;
                            return;
                        }
                        if (android.os.SystemClock.uptimeMillis() - backingSyncAt < 400L)
                            return;
                        backingTarget = -1;
                    }
                    if (i >= 0 && i < list.getCount() && i != position)
                        setPosition(i, header);
                }
            };
            list.setOnItemSelectedListener(selection);
        } else {
            // the question itself stands on the page above, so this path only tells where it came from
            header.setText(T.ui(Main.live.nav.trail(Main.live.nav.page, false)));
            String title = Main.live.currentTitle;
            TextView mid = label(T.ui(title.startsWith("Zoek") ? "Voer je zoekopdracht in."
                            : "Inloggen bij TorBox".equals(title)
                            ? "Open TorBox Instellingen, kopieer je API-sleutel en keer terug."
                            : title.startsWith("TorBox-account gecontroleerd")
                            ? "Je TorBox-account is actief en klaar voor gebruik."
                            : title.startsWith("TorBox-controle")
                            ? "Wat wil je doen?"
                            : title.equals("Welkom bij DuoShop")
                            ? "Koppel TorBox of start direct met Direct Turbo HTTPS."
                            : title.startsWith("Lokaal") ? "Controleer de map en bestandsnaam boven."
                            : title.contains("toegang")  ? "Controleer de rechten voordat je verdergaat."
                            : knoppen(d) < 2             ? "Klaar met lezen? Sluit dit dan."
                                                         : "Bevestig of ga terug."),
                    soft, 16);
            mid.setTypeface(body);
            mid.setTextSize(23);
            mid.setTextColor(ink);
            mid.setPadding(dp(26), dp(20), dp(26), dp(24));
            EditText edit = d.getWindow().getDecorView().findViewWithTag("input");
            activeEdit = edit;
            if (edit != null) {
                if ("Inloggen bij TorBox".equals(title)) {
                    // three ways to a key, each with its own button; the page above shows the steps
                    TextView topStatus = d.getWindow().getDecorView().findViewWithTag("tbStatusBadge");
                    LinearLayout tbWrap = new LinearLayout(context);
                    tbWrap.setOrientation(LinearLayout.VERTICAL);
                    tbWrap.setGravity(Gravity.CENTER);
                    tbWrap.setPadding(dp(4), dp(6), dp(4), dp(4));
                    LinearLayout row1 = new LinearLayout(context);
                    row1.setGravity(Gravity.CENTER);
                    TextView openTb = button(row1, "TorBox Instellingen  ›", true,
                            () -> TorBoxSetup.openSettingsFrom(Main.live, topStatus));
                    openTb.setTag("quickTb");
                    TextView pasteTb = button(row1, "Sleutel plakken", false, () -> {
                        if (!TorBoxSetup.pasteInto(Main.live, edit, topStatus))
                            return;
                        // the key is in, so the next step gets the cursor
                        buttonFocus = actionOrder.size() - 1;
                        updateKbHighlights();
                        focus();
                    });
                    pasteTb.setTag("quick");
                    LinearLayout.LayoutParams r1lp = new LinearLayout.LayoutParams(-1, dp(64));
                    r1lp.bottomMargin = dp(10);
                    tbWrap.addView(row1, r1lp);

                    LinearLayout row2 = new LinearLayout(context);
                    row2.setGravity(Gravity.CENTER);
                    TextView signupTb = button(row2, "Nog geen account? Gratis aanmaken  ›", false,
                            () -> TorBoxSetup.launchInApp(Main.live, TorBoxSetup.SIGNUP_URL));
                    signupTb.setTag("quick");
                    tbWrap.addView(row2, new LinearLayout.LayoutParams(-1, dp(52)));

                    openTb.setTextSize(20);
                    pasteTb.setTextSize(20);
                    kbGrid.clear();
                    kbGrid.add(Arrays.asList(openTb, pasteTb));
                    kbGrid.add(Collections.singletonList(signupTb));
                    kbLetterStart = 0;
                    box.addView(tbWrap, new LinearLayout.LayoutParams(-1, 0, 1));
                } else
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
                scrollCue = new LinearLayout(context);
                scrollCue.setGravity(Gravity.CENTER);
                box.addView(scrollCue, -1, dp(50));
                scrollCue();
                Runnable syncCue = () -> scrollCue.setVisibility(
                        scroll.canScrollVertically(-1) || scroll.canScrollVertically(1) ? VISIBLE : GONE);
                // the upper page gets its size a moment later than this one
                topScrollLayoutListener = (v, l, t, r, b, ol, ot, or, ob) -> scroll.post(syncCue);
                scroll.addOnLayoutChangeListener(topScrollLayoutListener);
                scroll.post(syncCue);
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
                TextView v = button(row, T.action(b), id == -1, b::performClick);
                // the photos on the other screen block this page, but going back closes them
                if (id == -2)
                    v.setOnClickListener(x -> {
                        if (leeft() && !sluitFotos())
                            b.performClick();
                    });
                v.setTextSize(vraag ? 20 : 17);
                buttons.put(b, v);
                voet(b, v);
            }
        }
        if (choices != null || storeDeck || gameInfoDeck) {
            profile();
            // Skip leading disabled rows cleanly; if every row is disabled (e.g. empty Downloads) or empty GameInfo, focus Terug directly!
            if (gameInfoDeck && Main.live != null && Main.live.gameInfoMgr != null
                    && Main.live.gameInfoMgr.photos.isEmpty() && Main.live.gameInfoMgr.quickCards.isEmpty()
                    && !actionOrder.isEmpty()) {
                buttonFocus = 0;
                autoFooterFocus = true;
            } else if (choices != null && adapter != null && !adapter.isEnabled(position)) {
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
            // If an on-screen controller keyboard or TorBox action grid is active, start focus right at the first key/button!
            if (activeEdit != null && !kbGrid.isEmpty()) {
                buttonFocus = -1;
                boolean isTorBox = Main.live != null && "Inloggen bij TorBox".equals(Main.live.currentTitle);
                kbRow = isTorBox ? 0 : Math.min(kbLetterStart + 1, kbGrid.size() - 1);
                kbCol = 0;
                updateKbHighlights();
            } else {
                // Confirm / info dialogs on Duo own deterministic button focus (never leak to Presentation!).
                int def = actionOrder.size() - 1;
                int safe = actionOrder.indexOf(Sheets.safeButton(d));
                if (safe >= 0)
                    def = safe;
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

    private int storeBentoCount() {
        Main m = Main.live;
        if (m == null || m.store == null)
            return 2;
        int n = 2;
        if (m.store.alternatives >= 0) n++;
        if (m.store.addonsIndex >= 0) n++;
        return n;
    }

    private int listRowToStoreSlot(int listRow) {
        Main m = Main.live;
        if (m == null || m.store == null || listRow <= 0)
            return 0;
        Store st = m.store;
        int slot = 1;
        if (st.alternatives >= 0) {
            if (st.alternatives == listRow)
                return slot;
            slot++;
        }
        if (st.addonsIndex >= 0) {
            if (st.addonsIndex == listRow)
                return slot;
            slot++;
        }
        if (st.infoIndex == listRow)
            return slot;
        return slot + 1;
    }

    private int storeSlotToListRow(int slot) {
        Main m = Main.live;
        if (m == null || m.store == null || slot <= 0)
            return 0;
        Store st = m.store;
        int total = Math.max(1, st.labels.size());
        int cur = 1;
        if (st.alternatives >= 0) {
            if (slot == cur)
                return st.alternatives;
            cur++;
        }
        if (st.addonsIndex >= 0) {
            if (slot == cur)
                return st.addonsIndex;
            cur++;
        }
        if (slot == cur)
            return Math.max(0, st.infoIndex);
        if (slot == cur + 1)
            return total - 1;
        return 0;
    }

    private void syncStoreSelection(int slot) {
        storeSlot = Math.max(0, Math.min(storeBentoCount(), slot));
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
            return;
        }
        m.playSfx(SoundEngine.OPEN);
        int cur = 1;
        if (st.alternatives >= 0) {
            if (slot == cur) {
                st.alternatives();
                return;
            }
            cur++;
        }
        if (st.addonsIndex >= 0) {
            if (slot == cur) {
                st.openAddons();
                return;
            }
            cur++;
        }
        if (slot == cur)
            st.infoDetails();
        else if (slot == cur + 1)
            st.info();
    }

    void rebuildStoreDeck() {
        Main m = Main.live;
        if (!storeDeck || storeBody == null || m == null || m.store == null || m.currentGame == null)
            return;
        storeSlot = Math.min(storeSlot, storeBentoCount());
        if (werkblad == null) {
            werkblad = new Spelblad.Dek(getContext(), m, slot -> {
                if (!valid())
                    return;
                syncStoreSelection(slot);
                activateStoreSlot(slot);
            });
            storeBody.addView(werkblad, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        werkblad.zet(storeSlot, buttonFocus < 0);
    }

    // -------------------------------------------------------------------------
    // Deterministic D-pad Navigation for ALL Duo Dialogs (Lists, Store Deck,
    // Confirmations, Info/Release Notes & Inputs — ZERO leaked Presentation focus!)
    // -------------------------------------------------------------------------

    private int footerCount() {
        return actionOrder.size();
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
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                    m.libraryMgr.cycleSystem(k == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
                return true;
            }
            if (k == KeyEvent.KEYCODE_BUTTON_THUMBL) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                    m.libraryMgr.cycleSort();
                return true;
            }
        }
        // Controller-first tactile keyboard handling (strictly 1-button-1-function: Y=Wis, X=Spatie, L2=Leeg, Start=Submit, B=Terug!)
        if (choices == null && !storeDeck && activeEdit != null && !kbGrid.isEmpty()) {
            boolean isTorBoxDeck = m != null && "Inloggen bij TorBox".equals(m.currentTitle);
            boolean isKbDpad = k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                    || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
            boolean isKbConfirm = k == KeyEvent.KEYCODE_BUTTON_A || k == KeyEvent.KEYCODE_DPAD_CENTER
                    || (k == KeyEvent.KEYCODE_ENTER && buttonFocus >= 0);
            boolean isKbSubmit = k == KeyEvent.KEYCODE_BUTTON_START
                    || (k == KeyEvent.KEYCODE_ENTER && buttonFocus < 0);
            boolean isKbBacksp = !isTorBoxDeck && m != null && m.controls.isFavKey(k);
            boolean isKbSpace = !isTorBoxDeck && m != null && m.controls.isMediaKey(k);
            boolean isKbClear = !isTorBoxDeck && k == KeyEvent.KEYCODE_BUTTON_L2;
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
            int maxBento = storeBentoCount();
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
                } else if (maxBento == 4 && (storeSlot == 1 || storeSlot == 2)) {
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(storeSlot + 2);
                } else {
                    focusButton(0);
                }
                return true;
            }
            if (k == KeyEvent.KEYCODE_DPAD_UP) {
                if (buttonFocus >= 0) {
                    m.playSfx(SoundEngine.MOVE);
                    if (maxBento == 4)
                        syncStoreSelection(storeSlot == 3 || storeSlot == 4 ? storeSlot : 3);
                    else
                        syncStoreSelection(storeSlot == 0 ? 1 : Math.min(maxBento, storeSlot));
                } else if (maxBento == 4 && (storeSlot == 3 || storeSlot == 4)) {
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(storeSlot - 2);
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
                } else if (maxBento == 4 && storeSlot >= 1 && storeSlot <= 4) {
                    int next = (storeSlot % 2 == 1) ? storeSlot + 1 : storeSlot - 1;
                    m.playSfx(SoundEngine.MOVE);
                    syncStoreSelection(next);
                } else if (storeSlot >= 1 && storeSlot <= maxBento) {
                    int next = 1 + Math.floorMod((storeSlot - 1) + delta, maxBento);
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
            // Handle DisplayChoice segmented row directly on Duo (Schermmodus)
            if (m != null && dialog == m.modeDialog) {
                boolean want = delta > 0;
                if (position == 0) {
                    if (want != m.duoMode()) {
                        m.playSfx(SoundEngine.TAB);
                        m.setDuo(want);
                    }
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
            // a glide asks this for every row on every frame; only a row that changes is drawn again
            if (child.getTag() instanceof ChoiceHolder
                    && ((ChoiceHolder) child.getTag()).stempel == stempel((ChoiceHolder) child.getTag(), hot))
                continue;
            child.setBackground(Papier.rij(hot));
            if (child.getTag() instanceof ChoiceHolder)
                kleur((ChoiceHolder) child.getTag(), hot);
            else
                DisplayChoice.kleur(child, hot);
        }
    }
    private static int stempel(ChoiceHolder h, boolean hot) {
        return Papier.versie * 8 + (Main.live.controls.pad ? 4 : 0) + (h.pill.getVisibility() == VISIBLE ? 2 : 0) + (hot ? 1 : 0);
    }
    private static void kleur(ChoiceHolder h, boolean hot) {
        h.stempel = stempel(h, hot);
        h.title.setTextColor(Papier.rijTekst(hot));
        h.sub.setTextColor(Papier.rijTekst2(hot));
        // A switch leads nowhere: beside it only the key that turns it.
        // Keep INVISIBLE (never GONE) in pad mode so focus changes never trigger requestLayout() or shift text.
        boolean isSwitch = h.pill.getVisibility() == VISIBLE;
        boolean pad = Main.live != null && Main.live.controls.pad;
        int wantChev = isSwitch ? (pad ? (hot ? VISIBLE : INVISIBLE) : GONE) : VISIBLE;
        if (h.chev.getVisibility() != wantChev)
            h.chev.setVisibility(wantChev);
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

    private void syncBacking(ListView backing, int i) {
        if (backing == null || i < 0 || i >= backing.getCount())
            return;
        if (backing.getSelectedItemPosition() != i) {
            backingTarget = i;
            backingSyncAt = android.os.SystemClock.uptimeMillis();
        }
        Sheets.selectRow(backing, i);
    }

    void moveTo(int i) {
        if (!valid() || choices == null || adapter == null)
            return;
        int count = adapter.getCount();
        if (i < 0 || i >= count)
            return;
        kies(i);
        scrollChoiceIntoView(i, false);
        focus();
        redrawTop();
    }
    private void kies(int i) {
        buttonFocus = -1;
        position = i;
        Main m = Main.live;
        if (m != null) {
            m.option = i;
            if (m.nav.page != null)
                m.nav.page.row = i;
        }
        syncBacking(dialog.getListView(), i);
        header.setText(counter(i, adapter.getCount()));
    }

    void jumpTo(int i) {
        if (valid() && choices != null && adapter != null && adapter.getCount() > 0)
            moveTo(Math.max(0, Math.min(adapter.getCount() - 1, i)));
    }

    /** Rows came in above the chosen one, or went there: it has another number now and keeps its place on the screen. */
    private int schoof;
    void schuif(int naar) {
        schoof += naar - position;
        position = naar;
    }
    /** The list goes to this row, and that comes to rest in the middle. */
    void land(int rij) {
        if (!valid() || choices == null || adapter == null || rij < 0 || rij >= adapter.getCount())
            return;
        kies(rij);
        choicesGlide.landen(rij, null);
        focus();
        redrawTop();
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
            boolean landt = choicesGlide != null && choicesGlide.landt();
            if (choicesGlide != null && !landt)
                choicesGlide.cancel();
            int first = choices.getFirstVisiblePosition();
            int anchorPos = first;
            int anchorTop = choices.getChildCount() > 0 ? choices.getChildAt(0).getTop() - choices.getPaddingTop() : 0;
            View gekozen = schoof == 0 ? null : choices.getChildAt(position - schoof - first);
            schoof = 0;
            if (gekozen != null) {
                anchorPos = position;
                anchorTop = gekozen.getTop() - choices.getPaddingTop();
            } else for (int k = 0; k < choices.getChildCount() && first + k < adapter.getCount(); k++) {
                if (adapter.isEnabled(first + k)) {
                    anchorPos = first + k;
                    anchorTop = choices.getChildAt(k).getTop() - choices.getPaddingTop();
                    break;
                }
            }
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
                    syncBacking(dialog.getListView(), position);
                }
                if (landt) {
                    choicesGlide.verder(position);
                    if (choices.getChildCount() > 0)
                        choicesGlide.zet(Math.min(anchorPos, count - 1), anchorTop);
                } else if (gekozen == null && (position < first || position > choices.getLastVisiblePosition()))
                    scrollChoiceIntoView(position, true);
                else
                    choices.setSelectionFromTop(Math.min(anchorPos, count - 1), anchorTop);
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
        int padTop = choices.getPaddingTop();
        int padBot = choices.getPaddingBottom();
        int innerH = Math.max(1, choices.getHeight() - padTop - padBot);
        int rowH = Math.max(dp(44), choices.getChildAt(0).getHeight());
        // Always reveal ~1 full neighbor row ahead when scrolling up or down
        int lookahead = Math.min(Math.round(rowH * 1.15f), Math.max(dp(14), (innerH - rowH) / 3));
        if (!instant && choicesGlide != null && Motion.enabled()) {
            choicesGlide.reveal(clamped, lookahead);
            return;
        }
        if (choicesGlide != null)
            choicesGlide.cancel();
        int first = choices.getFirstVisiblePosition();
        int last = choices.getLastVisiblePosition();
        int margin = dp(6);
        if (clamped >= first && clamped <= last) {
            View child = choices.getChildAt(clamped - first);
            if (child != null) {
                if (child.getTop() < padTop + margin)
                    choices.scrollListBy(child.getTop() - (padTop + margin));
                else if (child.getBottom() > choices.getHeight() - padBot - margin)
                    choices.scrollListBy(child.getBottom() - (choices.getHeight() - padBot - margin));
            }
            return;
        }
        int y = clamped > last
                ? Math.max(margin, innerH - rowH - margin - dp(4))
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

    /** Controller-navigable tactile keyboard with haptics and a flash for every key. */
    void keys(Context context, LinearLayout box, EditText edit, int mode, boolean search) {
        kbBox = box;
        kbMode = mode;
        kbSearch = search;
        kbGrid.clear();
        for (int idx = box.getChildCount() - 1; idx >= 0; idx--)
            if ("keys".equals(box.getChildAt(idx).getTag()))
                box.removeViewAt(idx);

        // the typed text itself stands large on the page above; here are only the keys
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
                TextView clr = label(T.ui("Wis lijst"), soft, 15);
                clr.setTag("recentWis");
                clr.setContentDescription(T.ui("Recente zoektermen wissen"));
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

        boolean pad = Main.live != null && Main.live.controls.pad;
        String favLbl = Main.live != null ? Main.live.controls.favLabel() : "Y";
        String spLbl = Main.live != null ? Main.live.controls.mediaLabel() : "X";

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
                    key.setContentDescription(T.ui(title.equals("abc") ? "Kleine letters" : title.equals("ABC") ? "Hoofdletters" : "Leestekens"));
                LinearLayout.LayoutParams spec = (LinearLayout.LayoutParams) key.getLayoutParams();
                spec.height = -1;
                spec.weight = k.equals("␣") ? 1.8f : isSpecial ? 1.22f : 1f;
                spec.setMargins(dp(3f), dp(2.5f), dp(3f), dp(2.5f));
                key.setLayoutParams(spec);
                key.setTextSize(isSpecial ? 16 : 22);
                if (key instanceof Schrift.Knop) {
                    // the one key on the controller that does the same
                    ((Schrift.Knop) key).toets = !pad ? "" : k.equals("⌫") ? favLbl : k.equals("␣") ? spLbl : k.equals("×") ? "L2" : "";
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

    /** Words and key of a button of the window on its mirror down here. Keys only show with a controller. */
    private void voet(Button b, TextView v) {
        Main m = Main.live;
        boolean pad = m != null && m.controls.pad;
        String tekst = T.action(b);
        boolean terug = b == dialog.getButton(-2) && ("Terug".equals(tekst) || "Annuleren".equals(tekst));
        v.setText(android.text.TextUtils.concat(terug ? pad ? "B   " : "‹   " : "", T.ui(tekst)));
        v.setContentDescription(T.ui(tekst));
        if (v instanceof Schrift.Knop) {
            Schrift.Knop k = (Schrift.Knop) v;
            k.metA = pad;
            k.toets = pad && b == dialog.getButton(-1) && activeEdit != null && !kbGrid.isEmpty()
                    && !"Inloggen bij TorBox".equals(m.currentTitle) ? "START" : "";
        }
    }
    /** A long text above: the D-pad reads on, without a controller two buttons do. */
    private void scrollCue() {
        if (scrollCue == null)
            return;
        scrollCue.removeAllViews();
        if (Main.live != null && Main.live.controls.pad) {
            TextView tip = label(T.ui("↕   Lees verder met de D-pad"), soft, 15);
            tip.setTypeface(bold);
            scrollCue.addView(tip, -2, -2);
        } else {
            button(scrollCue, "▲   Lees terug", false, () -> topScroll.pageScroll(FOCUS_UP));
            button(scrollCue, "▼   Lees verder", false, () -> topScroll.pageScroll(FOCUS_DOWN));
        }
    }

    void profile() {
        if (!leeft())
            return;
        if (activeEdit != null && kbBox != null)
            keys(getContext(), kbBox, activeEdit, kbMode, kbSearch);
        buttons.forEach(this::voet);
        scrollCue();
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

    /** Closes the photos that stand open above; false when there are none. */
    private static boolean sluitFotos() {
        MediaLightbox box = MediaLightbox.current();
        if (box == null) return false;
        box.m.playSfx(SoundEngine.BACK);
        box.dismiss();
        return true;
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
        if (storeDeck)
            rebuildStoreDeck();
        if (gameInfoDeck && Main.live != null && Main.live.gameInfoMgr != null)
            Main.live.gameInfoMgr.updateDuoFocusVisuals();
        if (choices != null)
            updateVisibleHighlights();
        if (inktdoos != null)
            inktdoos.invalidate();
    }

    /** The "Terug" button on the lower screen, kept un-dimmed while MediaLightbox covers the upper screen. */
    TextView terugKnop() {
        Button b = dialog.getButton(-2);
        return b == null ? null : buttons.get(b);
    }

    /** This page still belongs to the window that is open. */
    private boolean leeft() {
        return dialog.isShowing() && Main.live != null && Main.live.current == dialog;
    }
    /** And it may be used: not while a photo lies over the other screen. */
    boolean valid() {
        return leeft() && MediaLightbox.current() == null;
    }

    void activate() {
        if (!valid())
            return;
        if (gameInfoDeck && Main.live != null && Main.live.gameInfoMgr != null) {
            GameInfo gi = Main.live.gameInfoMgr;
            if (gi.focusZone == 1 && gi.cardIndex >= 0 && gi.cardIndex < gi.quickCards.size())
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
        String trail = T.ui(m.nav.trail(m.nav.page, true));
        if ("Andere bestanden".equals(m.currentTitle) && m.store != null && !m.store.fileHint.isEmpty())
            trail += "     ·     " + m.store.fileHint;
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
        return trail + "     ·     " + T.ui(suffix);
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
        v.setText(T.ui(title));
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
}
