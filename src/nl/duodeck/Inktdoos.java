package nl.duodeck;

import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;

/**
 * A box with sixteen pencils, two rows of eight. The pencil under the cursor colours the example at
 * once; tapping it or pressing A makes it the ink of the whole shop.
 */
final class Inktdoos extends View {
    private final RectF tekenvak = new RectF(), plank = new RectF();
    static final String TITEL = "Inktkleur";
    static final int KOLOMMEN = 8;
    /** The pencil under the cursor, shared by the box and the example on the other screen. */
    private static int wijzer;
    private final Main m;
    /** The page that owns the cursor when this box stands on the lower screen. */
    private final Remote onder;
    private int kolom, rij;

    Inktdoos(Context c, Main m, Remote onder) {
        super(c);
        this.m = m;
        this.onder = onder;
        setFocusable(onder == null);
        setFocusableInTouchMode(onder == null);
        setDefaultFocusHighlightEnabled(false);
        setSoundEffectsEnabled(false);
        setTag("inktdoos");
        beschrijf();
    }
    static boolean open(Main m) {
        return m != null && m.current != null && TITEL.equals(m.currentTitle);
    }
    /** The colour to show in the example, or null when the box is closed. */
    static Integer proef() {
        return open(Main.live) ? Papier.INKTEN[wijzer] : null;
    }
    static String naam() {
        return Papier.INKTNAMEN[wijzer];
    }
    static String gekozen() {
        return Papier.INKTNAMEN[Math.floorMod(Papier.inktkleur, Papier.INKTEN.length)];
    }
    static void open(Main m, Runnable terug) {
        wijzer = Math.floorMod(Papier.inktkleur, Papier.INKTEN.length);
        LinearLayout kolom = new Kolom(m);
        kolom.setOrientation(LinearLayout.VERTICAL);
        kolom.setPadding(m.sheets.dp(18), m.sheets.dp(10), m.sheets.dp(18), m.sheets.dp(6));
        TextView uitleg = m.sheets.label("Kies een potlood. De knoppen, de rug van het schrift en Dop krijgen die kleur.",
                Scene.body, 16, Papier.inkt);
        uitleg.setTag("inktuitleg");
        kolom.addView(uitleg, -1, -2);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, m.sheets.dp(64));
        vp.topMargin = m.sheets.dp(10);
        kolom.addView(new Voorbeeld(m), vp);
        Inktdoos doos = new Inktdoos(m, m, null);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, 0, 1);
        dp.topMargin = m.sheets.dp(10);
        kolom.addView(doos, dp);
        m.show(m.dialog(TITEL).setView(kolom), false);
        if (m.nav.page != null)
            m.nav.page.reopen = () -> open(m, terug);
        doos.requestFocus();
    }

    /** On a low screen the pencils go first: the example gives way before they do, and then the explanation. */
    private static final class Kolom extends LinearLayout {
        private int proefH;
        Kolom(Context c) {
            super(c);
        }
        @Override
        protected void onMeasure(int bs, int hs) {
            View uitleg = findViewWithTag("inktuitleg"), proef = findViewWithTag("inktvoorbeeld"), doos = findViewWithTag("inktdoos");
            if (uitleg != null && proef != null && doos != null) {
                LayoutParams ul = (LayoutParams) uitleg.getLayoutParams(), pl = (LayoutParams) proef.getLayoutParams();
                if (pl.height > 0)
                    proefH = pl.height;
                ul.height = -2;
                pl.height = proefH;
                if (doos.getVisibility() != GONE && MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED) {
                    float d = getResources().getDisplayMetrics().density;
                    uitleg.measure(MeasureSpec.makeMeasureSpec(Math.max(0, MeasureSpec.getSize(bs) - getPaddingLeft() - getPaddingRight()), MeasureSpec.EXACTLY), 0);
                    float over = MeasureSpec.getSize(hs) - getPaddingTop() - getPaddingBottom() - 10 * d - uitleg.getMeasuredHeight();
                    if (proef.getVisibility() != GONE) {
                        if (over - proefH - 10 * d < 110 * d)
                            pl.height = 0;
                        else
                            over -= proefH + 10 * d;
                    }
                    if (over < 110 * d)
                        ul.height = 0;
                }
                pl.topMargin = pl.height == 0 ? 0 : Math.round(10 * getResources().getDisplayMetrics().density);
            }
            super.onMeasure(bs, hs);
        }
    }

    // ---- Choosing ----
    void naar(int plek) {
        if (plek < 0 || plek >= Papier.INKTEN.length || plek == wijzer)
            return;
        wijzer = plek;
        beschrijf();
        ververs();
    }
    void kies() {
        if (wijzer != Math.floorMod(Papier.inktkleur, Papier.INKTEN.length)) {
            m.prefs.edit().putInt("inktkleur", wijzer).apply();
            m.applyTheme();
        }
        beschrijf();
        ververs();
    }
    /** Returns false when the key leaves the box, so the buttons below can take over. */
    boolean toets(int code, boolean geluid) {
        int k = wijzer % KOLOMMEN, r = wijzer / KOLOMMEN;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (geluid)
                    m.playSfx(SoundEngine.MOVE);
                naar(r * KOLOMMEN + Math.floorMod(k + (code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1), KOLOMMEN));
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN: {
                int naar = r + (code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
                if (naar >= Papier.INKTEN.length / KOLOMMEN)
                    return false;
                if (naar < 0)
                    return true;
                if (geluid)
                    m.playSfx(SoundEngine.MOVE);
                naar(naar * KOLOMMEN + k);
                return true;
            }
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                if (geluid)
                    m.playSfx(SoundEngine.SELECT);
                kies();
                return true;
            default:
                return false;
        }
    }
    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        boolean kiezen = code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_DPAD_CENTER;
        if (kiezen && e.getRepeatCount() > 0)
            return true;
        return toets(code, false) || super.onKeyDown(code, e);
    }
    @Override
    protected void onFocusChanged(boolean focus, int richting, Rect vorige) {
        super.onFocusChanged(focus, richting, vorige);
        invalidate();
    }
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int plek = plek(e.getX(), e.getY());
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN || e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            if (onder != null && onder.buttonFocus >= 0) {
                onder.buttonFocus = -1;
                onder.focus();
            }
            naar(plek);
            return true;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            naar(plek);
            performClick();
        }
        return true;
    }
    @Override
    public boolean performClick() {
        super.performClick();
        m.playSfx(SoundEngine.SELECT);
        kies();
        return true;
    }
    /** A screen reader walks along the pencils with its volume or swipe gesture, a double tap takes one. */
    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, T.ui("deze kleur kiezen")));
    }
    @Override
    public boolean performAccessibilityAction(int actie, Bundle b) {
        boolean verder = actie == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
        if (verder || actie == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
            naar(Math.floorMod(wijzer + (verder ? 1 : -1), Papier.INKTEN.length));
            return true;
        }
        return actie == AccessibilityNodeInfo.ACTION_CLICK ? performClick() : super.performAccessibilityAction(actie, b);
    }
    private int plek(float x, float y) {
        int k = Math.max(0, Math.min(KOLOMMEN - 1, (int) (x / Math.max(1f, kolom)))), r = y < rij ? 0 : 1;
        return r * KOLOMMEN + k;
    }
    private void beschrijf() {
        setContentDescription(T.ui("Kleurdoos. " + naam() + (naam().equals(gekozen()) ? ", gekozen" : "")));
    }
    private void ververs() {
        invalidate();
        if (m.current != null && m.current.getWindow() != null) {
            View v = m.current.getWindow().getDecorView();
            v.invalidate();
            if (v.getBackground() != null)
                v.getBackground().invalidateSelf();
            for (String tag : new String[] {"inktvoorbeeld", "inktdoos"}) {
                View q = v.findViewWithTag(tag);
                if (q != null)
                    q.invalidate();
            }
        }
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).kleuren();
        m.invalidateTop(false);
    }

    // ---- The box ----
    @Override
    protected void onMeasure(int bs, int hs) {
        int w = MeasureSpec.getSize(bs), h = Math.round(w * .5f);
        if (MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED)
            h = MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(hs) : Math.min(h, MeasureSpec.getSize(hs));
        setMeasuredDimension(w, h);
    }
    @Override
    protected void onDraw(Canvas c) {
        float px = Papier.px(c), w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        if (w <= 0 || h <= 0)
            return;
        // the name of the pencil is printed on the front, so that never gets smaller than its letters
        float voor = Math.min(30 * d, Math.max(20 * d, h * .15f)), tussen = Math.min(10 * d, h * .04f);
        kolom = Math.round((w - px * 2) / KOLOMMEN);
        float rijH = (h - voor * 2 - tussen - px * 2) / 2;
        rij = Math.round(rijH + voor + tussen / 2);
        int gekozen = Math.floorMod(Papier.inktkleur, Papier.INKTEN.length);
        boolean actief = onder != null ? onder.buttonFocus < 0 : isFocused() || isInTouchMode();
        for (int r = 0; r < 2; r++) {
            float top = r * (rijH + voor + tussen), vloer = top + rijH;
            // the inside of the box
            c.drawRect(0, vloer - rijH * .5f, w - px * 2, vloer + px, Scene.fill(Papier.rand));
            c.drawRect(px, vloer - rijH * .5f + px, w - px * 3, vloer, Scene.fill(Scene.mix(Papier.map, 0xff10142a, .22f)));
            for (int k = 0; k < KOLOMMEN; k++) {
                int i = r * KOLOMMEN + k;
                float cx = kolom * (k + .5f);
                boolean hier = i == wijzer && actief;
                if (hier) {
                    RectF plaat = tekenvak;
                    plaat.set(cx - kolom / 2f + px / 2, top, cx + kolom / 2f - px / 2, vloer + px * 2);
                    Papier.vlak(c, plaat, px * 4, Papier.strook);
                    plaat.inset(px * 1.5f, px * 1.5f);
                    Papier.rand(c, plaat, px * 2, px, Papier.INKTEN[i]);
                }
                float uit = i == gekozen ? 0 : hier ? rijH * .10f : rijH * .20f;
                potlood(c, cx, top + rijH * .07f + uit, vloer, Math.round(kolom * .54f / px) * px, Papier.INKTEN[i], px);
            }
            RectF front = plank;
            front.set(0, vloer, w - px * 2, vloer + voor);
            Papier.kaart(c, front, px * 2, Papier.map, Papier.rand, 2);
            if (gekozen / KOLOMMEN == r) {
                // the check is stuck on the pencil itself, so it stays with it when the cursor moves on
                float cx = kolom * (gekozen % KOLOMMEN + .5f), maat = Math.round(kolom * .42f / px) * px, cy = vloer - maat * .75f;
                RectF v = tekenvak;
                v.set(cx - maat / 2, cy - maat / 2, cx + maat / 2, cy + maat / 2);
                Papier.vlak(c, v, px * 3, Papier.rand);
                v.inset(px, px);
                Papier.vlak(c, v, px * 2, 0xffffffff);
                Scene.icon(c, "check", cx, cy, maat * .8f, 0xff10142a);
            }
            if (wijzer / KOLOMMEN == r) {
                float cx = kolom * (wijzer % KOLOMMEN + .5f), hoog = voor * .82f, b = Papier.etiketBreed(null, naam(), hoog);
                Papier.etiket(c, null, naam(), Math.max(px * 3, Math.min(w - px * 5 - b, cx - b / 2)), front.centerY(), hoog, Papier.strook, Papier.strookTekst, b);
            }
        }
    }
    /** One pencil, point up, light from the left. */
    static void potlood(Canvas c, float cx, float top, float voet, float breed, int kleur, float px) {
        float l = cx - breed / 2, r = cx + breed / 2;
        int stappen = Math.max(2, Math.round(breed / px / 2)), punt = Math.max(1, stappen / 3);
        // a short pencil keeps enough of its colour above the edge of the box
        float stap = Math.min(px * 1.5f, (voet - top) * .4f / stappen);
        for (int i = 0; i < stappen; i++) {
            float b = px * (i + 1), y = top + i * stap;
            c.drawRect(cx - b, y, cx + b, y + stap, Scene.fill(Papier.rand));
            if (b > px)
                c.drawRect(cx - b + px, y, cx + b - px, y + stap, Scene.fill(i <= punt ? kleur : 0xfff3c78c));
        }
        float y = top + stappen * stap;
        c.drawRect(l, y, r, voet, Scene.fill(Papier.rand));
        float in = breed - px * 2, a = l + px;
        c.drawRect(a, y, r - px, voet, Scene.fill(kleur));
        c.drawRect(a, y, a + Math.max(px, Math.round(in * .28f / px) * px), voet, Scene.fill(Scene.mix(kleur, 0xffffffff, .45f)));
        c.drawRect(r - px - Math.max(px, Math.round(in * .28f / px) * px), y, r - px, voet, Scene.fill(Scene.mix(kleur, 0xff10142a, .28f)));
    }

    /** A few pieces of the shop in the colour of the pencil under the cursor. */
    static final class Voorbeeld extends View {
        private final RectF tekenvak = new RectF();
        Voorbeeld(Context c) {
            super(c);
            setTag("inktvoorbeeld");
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.px(c), w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
            if (h <= 0)
                return;
            int accent = Papier.accent;
            Integer proef = proef();
            if (proef != null)
                Papier.accent = proef;
            float hoog = Math.min(h - px * 2, 48 * d), cy = h / 2, x = 0, knop = Math.min(w * (w < 300 * d ? .5f : .36f), 150 * d);
            RectF v = tekenvak;
            v.set(0, cy - hoog / 2, knop, cy + hoog / 2);
            Papier.drukknop(c, v, px * 4, Papier.accent, 3, 0);
            float maat = Math.min(17 * d, hoog * .4f);
            Scene.icon(c, "download", v.left + v.width() * .17f, v.centerY(), maat * 1.2f, Papier.opAccent);
            Scene.text(c, T.ui("Download"), v.left + v.width() * .31f, v.centerY(), maat, v.width() * .66f, Papier.opAccent, Scene.black, false);
            x = knop + 14 * d;
            float straal = hoog * .5f;
            Papier.ster(c, x + straal, cy, straal, "9.4");
            x += straal * 2 + 14 * d;
            if (w - x > 60 * d) {
                tekenvak.set(x, cy - 7 * d, w - px * 2, cy + 7 * d);
                Papier.balk(c, tekenvak, .62f, Papier.accent);
                Dop.klein(c, Dop.REN, Dop.tik(120), x + (w - px * 2 - x) * .62f, cy - 7 * d + px,
                        Math.min(cy - 5 * d, 16 * px), false);
                if (Motion.enabled())
                    Motion.sier(this, 120);
            }
            Papier.accent = accent;
        }
    }
}
