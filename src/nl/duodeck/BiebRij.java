package nl.duodeck;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.Arrays;

/**
 * One row of the library or the download list, drawn on paper. The list around it keeps focus,
 * selection and clicks; this view only draws and passes on taps on its own tabs.
 */
final class BiebRij extends View {
    interface Tekenaar {
        /** Draws in dp. Returns the milliseconds until the next frame, or 0 when nothing moves. */
        long teken(Canvas c, float w, float h, boolean hot);
    }
    interface Tik {
        /** A tap at this place in dp; false = the row itself was tapped. */
        boolean tik(float x, float y);
    }
    private final float hoog, eenheid;
    private final boolean vast;
    private boolean hot, was;
    private float downX, downY, vorigX;
    private boolean sleept;
    private static boolean vinger;
    private static long los;
    /** True while a finger rests on such a list, and just after: the list passes a tap on a moment later. New rows would swallow it. */
    static boolean vinger() {
        return vinger || android.os.SystemClock.uptimeMillis() - los < 120;
    }
    /** A new list: whatever lay on the one before has nothing to do with it. */
    static void los() {
        vinger = false;
        los = 0;
    }
    private static void let(MotionEvent e) {
        boolean ligt = e.getActionMasked() != MotionEvent.ACTION_UP && e.getActionMasked() != MotionEvent.ACTION_CANCEL;
        if (vinger && !ligt)
            los = android.os.SystemClock.uptimeMillis();
        vinger = ligt;
    }
    /** A row without places of its own leaves the finger to the list. */
    private static final View.OnTouchListener OP_LIJST = (v, e) -> {
        let(e);
        return false;
    };
    Tekenaar tekenaar;
    Tik tik;
    /** Runs when this row becomes the chosen one. */
    Runnable gekozen;
    /** True while a running download is drawn here. */
    boolean levend;
    /** Sideways scroll of the tabs, in dp. */
    float schuif, bereik;
    /** What this row was built from; with the same it is taken again. */
    private Object[] merk;
    private final int versie = Papier.versie;
    private final float korrel = Papier.korrel;
    /** The last picture asked for another one, or started one. */
    private boolean beweegt;

    /** The row in oud when it was built from exactly this, else null. */
    static BiebRij weer(View oud, Context ctx, Object... merk) {
        if (!(oud instanceof BiebRij))
            return null;
        BiebRij v = (BiebRij) oud;
        if (v.getContext() != ctx || v.versie != Papier.versie || v.korrel != Papier.korrel || v.eenheid != eenheid(ctx)
                || !Arrays.equals(v.merk, merk))
            return null;
        // as a new row would: the chosen one starts its dashes again, a moving one goes on
        if (v.beweegt || v.hot())
            v.invalidate();
        return v;
    }
    BiebRij merk(Object... nieuw) {
        merk = nieuw;
        return this;
    }

    /** vast = the owner says whether the row is chosen; otherwise the list's own selection counts. */
    BiebRij(Context ctx, float hoog, boolean vast, boolean hot, String tekst) {
        super(ctx);
        this.hoog = hoog;
        this.vast = vast;
        this.hot = hot;
        eenheid = eenheid(ctx);
        setContentDescription(T.ui(tekst));
        setFocusable(false);
        setDefaultFocusHighlightEnabled(false);
        setSoundEffectsEnabled(false);
    }
    /** One dp, a little larger for owners who enlarge their text. */
    static float eenheid(Context ctx) {
        float letter = ctx.getResources().getConfiguration().fontScale;
        return ctx.getResources().getDisplayMetrics().density * Math.max(1f, Math.min(1.3f, letter));
    }
    boolean hot() {
        return vast ? hot : isSelected() || isPressed();
    }
    void hot(boolean nu) {
        if (hot != nu) {
            hot = nu;
            invalidate();
        }
    }
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getParent() instanceof ListView)
            ((ListView) getParent()).setOnTouchListener(OP_LIJST);
    }
    @Override
    protected void onDetachedFromWindow() {
        if (tik != null)
            vinger = false;
        super.onDetachedFromWindow();
    }
    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        boolean nu = hot();
        if (nu != was) {
            was = nu;
            invalidate();
            if (nu && gekozen != null)
                gekozen.run();
        }
    }
    @Override
    protected void onMeasure(int ws, int hs) {
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), ws), Math.round(hoog * eenheid));
    }
    @Override
    protected void onDraw(Canvas c) {
        if (tekenaar == null || getWidth() < 1)
            return;
        c.save();
        c.scale(eenheid, eenheid);
        long straks = tekenaar.teken(c, getWidth() / eenheid, getHeight() / eenheid, hot());
        c.restore();
        beweegt = straks > 0;
        if (straks > 0 && Motion.enabled())
            Motion.stap(this, straks);
    }
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (MediaLightbox.current() != null)
            return true;
        if (tik == null)
            return super.onTouchEvent(e);
        float x = e.getX() / eenheid, y = e.getY() / eenheid;
        let(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = vorigX = x;
                downY = y;
                sleept = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!sleept && bereik > 0 && Math.abs(x - downX) > 8 && Math.abs(x - downX) > Math.abs(y - downY)) {
                    sleept = true;
                    vorigX = x;
                    if (getParent() != null)
                        getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (sleept) {
                    schuif = Math.max(0, Math.min(bereik, schuif - (x - vorigX)));
                    vorigX = x;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!sleept && Math.hypot(x - downX, y - downY) < 14 && !tik.tik(x, y))
                    performClick();
                return true;
            default:
                return true;
        }
    }
    /** The tap was not meant for a tab: let the list handle it as usual. */
    @Override
    public boolean performClick() {
        if (!isShown() || !isEnabled() || MediaLightbox.current() != null) return false;
        if (getParent() instanceof ListView) {
            ListView lijst = (ListView) getParent();
            int i = lijst.getPositionForView(this);
            if (!lijst.isEnabled() || i < 0 || i >= lijst.getCount() || lijst.getAdapter() == null
                    || !lijst.getAdapter().isEnabled(i)) return false;
            if (super.performClick()) return true;
            return lijst.performItemClick(this, i, lijst.getItemIdAtPosition(i));
        }
        return super.performClick();
    }

    /** Glides until an opened row and the buttons under it are all in sight; a long group starts at the top. */
    static void toonGroep(Main m, android.app.AlertDialog d, int kop, int laatste) {
        boolean onder = m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote;
        Remote r = onder ? (Remote) m.second.getChildAt(0) : null;
        SoloPage p = onder ? null : SoloPage.get(d);
        ListView l = onder ? r.choices : d == null ? null : d.getListView();
        if (l == null || laatste <= kop)
            return;
        Motion.ListGlide g = onder ? r.choicesGlide : p == null ? null : p.listGlide;
        float een = eenheid(m);
        if (g == null)
            l.smoothScrollToPosition(laatste);
        else if ((100 + (laatste - kop) * 62) * een < l.getHeight())
            g.reveal(laatste, Math.round(12 * een));
        else
            g.toTop(kop, l.getPaddingTop(), null);
    }

    // ---- Pieces that both lists share ----

    /** Paper of a row. The chosen one is written in negative with an edge in the owner's colour. */
    static void vel(Canvas c, RectF r, boolean hot, boolean open) {
        float px = Papier.px(c);
        if (hot) {
            Papier.kaart(c, r, 9, Papier.accent, 0, 1);
            RectF in = new RectF(r);
            in.inset(px * 2, px * 2);
            Papier.vlak(c, in, 7, Papier.strook);
        } else {
            Papier.kaart(c, r, 9, Papier.kaart, Papier.rand, open ? 2 : 1);
            // the lower edge is a ruler: the box stands on it
            Paint p = Scene.fill(Papier.punt);
            int i = 0;
            for (float x = r.left + px * 5; x < r.right - px * 4; x += px * 4, i++)
                c.drawRect(x, r.bottom - px * (i % 5 == 0 ? 4 : 2.5f), x + px, r.bottom - px, p);
        }
    }
    /** Heading of a group, on the same row as its first member. */
    static void kop(Canvas c, String prent, String naam, String telling, float w, float hoog) {
        float cy = hoog / 2 - 1, x = 4, px = Papier.px(c);
        if (prent != null) {
            if (prent.startsWith("sys:"))
                console(c, prent.substring(4), x + 12, cy, 18, Scene.night);
            else
                Scene.icon(c, prent, x + 12, cy, 18, Papier.inkt);
            x += 32;
        }
        float lijn = hoog - px * 4, van = 4, tot = w - px * 2;
        c.drawRect(van, lijn, tot, lijn + px, Scene.fill(Papier.rand));
        int i = 0;
        for (float tx = van; tx < tot; tx += px * 4, i++)
            c.drawRect(tx, lijn + px, tx + px, lijn + px * (i % 5 == 0 ? 3 : 2), Scene.fill(i % 5 == 0 ? Papier.rand : Papier.punt));
        float tel = rechts(c, T.ui(telling), w - 6, cy - 2, 14, Papier.inkt2, Scene.bold);
        Scene.text(c, T.ui(naam), x, cy - 2, 17, Math.max(40, w - 16 - tel - x), Papier.inkt, Scene.display, false);
    }
    private static final int LETTERS = Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG;
    /** Only measures, and only on the thread that draws the pages. */
    private static final android.text.TextPaint meet = new android.text.TextPaint(LETTERS);
    static float breed(String tekst, float maat, Typeface font) {
        android.text.TextPaint t = Scene.tekent() ? meet : new android.text.TextPaint(LETTERS);
        t.setTypeface(font);
        t.setTextSize(maat);
        return t.measureText(tekst);
    }
    /** A small console picture; on a dark ground it lies on a slip of paper, for most consoles are black. */
    static void console(Canvas c, String code, float cx, float cy, float maat, boolean donker) {
        if (donker) {
            float r = maat * .68f;
            Papier.vlak(c, cx - r, cy - r, cx + r, cy + r, 4, Scene.fill(Scene.night ? Scene.mix(Papier.kaart, Papier.strook, .42f) : Papier.kaart));
        }
        Scene.icon(c, "sys:" + code, cx, cy, maat, Papier.inkt);
    }
    private static android.text.StaticLayout blok(String tekst, float ruim, float maat, int regels, int kleur, Typeface font) {
        tekst = T.ui(tekst);
        android.text.TextPaint t = new android.text.TextPaint(1);
        t.setTypeface(font);
        t.setTextSize(maat);
        t.setColor(kleur);
        return android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, Math.max(1, (int) ruim))
                .setIncludePad(false).setMaxLines(regels).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
    }
    static float hoogte(String tekst, float ruim, float maat, int regels, Typeface font) {
        return blok(tekst, ruim, maat, regels, 0, font).getHeight();
    }
    /** A few lines from x to the right, together centred on cy. */
    static void regels(Canvas c, String tekst, float x, float cy, float ruim, float maat, int regels, int kleur, Typeface font) {
        android.text.StaticLayout b = blok(tekst, ruim, maat, regels, kleur, font);
        c.save();
        c.translate(x, cy - b.getHeight() / 2f);
        b.draw(c);
        c.restore();
    }
    /** The same, starting at y; returns the y below the last line. */
    static float alinea(Canvas c, String tekst, float x, float y, float ruim, float maat, int regels, int kleur, Typeface font) {
        android.text.StaticLayout b = blok(tekst, ruim, maat, regels, kleur, font);
        c.save();
        c.translate(x, y);
        b.draw(c);
        c.restore();
        return y + b.getHeight();
    }
    /** The title of a row: a little smaller before it is cut off. */
    static void titel(Canvas c, String tekst, float x, float cy, float ruim, int kleur) {
        float maat = 18;
        while (maat > 15 && breed(tekst, maat, Scene.black) > ruim) maat -= 1;
        Scene.text(c, tekst, x, cy, maat, ruim, kleur, Scene.black, false);
    }
    /** The title of the chosen row: large on one line, or smaller on two. */
    static void kopregel(Canvas c, String tekst, float x, float cy, float ruim, int kleur) {
        float maat = 21;
        while (maat > 18 && breed(tekst, maat, Scene.black) > ruim) maat -= 1;
        boolean past = breed(tekst, maat, Scene.black) <= ruim;
        regels(c, tekst, x, cy, ruim, past ? maat : 16.5f, 2, kleur, Scene.black);
    }
    /** Text that ends at x; returns its width. */
    static float rechts(Canvas c, String tekst, float x, float cy, float maat, int kleur, Typeface font) {
        float b = breed(tekst, maat, font);
        Scene.text(c, tekst, x - b, cy, maat, b + 2, kleur, font, false);
        return b;
    }
    /** What A does with the chosen row, at the right-hand end. Returns the room it took. */
    static float knop(Canvas c, String tekst, float rechts, float cy, boolean toets) {
        tekst = T.ui(tekst);
        float b = breed(tekst, 15, Scene.black), x = rechts - b;
        Scene.text(c, tekst, x, cy, 15, b + 2, Papier.strookTekst, Scene.black, false);
        if (toets)
            Papier.toets(c, "A", x - 16, cy, 19, false);
        else
            Scene.icon(c, "next", x - 13, cy, 14, Papier.strookTekst);
        return b + 32;
    }
    /** Small mark that says a row can be opened or closed. */
    static void hoek(Canvas c, float cx, float cy, boolean open, int kleur) {
        float px = Papier.px(c);
        Paint p = Scene.fill(kleur);
        for (int i = 0; i < 4; i++) {
            float y = open ? cy + px * (1.5f - i) : cy - px * (1.5f - i);
            c.drawRect(cx - px * (4 - i), y - px / 2, cx + px * (4 - i), y + px / 2, p);
        }
    }

    /** The largest size at which this fits, but never below the least. */
    private static float krimp(String tekst, float maat, float minst, float ruim, Typeface font) {
        while (maat > minst && breed(tekst, maat, font) > ruim) maat -= .5f;
        return maat;
    }

    static final int GEWOON = 0, HOOFD = 1, WEG = 2;
    /** A button under an opened row, or one of the tools above and below a list. */
    static BiebRij actie(View oud, Context ctx, boolean vast, boolean hot, boolean toetsen, boolean kind,
            String prent, String name, String detail, int soort) {
        String label = T.ui(name), uitleg = T.ui(detail);
        Object[] merk = {"actie", vast, toetsen, kind, prent, label, uitleg, soort};
        BiebRij zelfde = weer(oud, ctx, merk);
        if (zelfde != null) {
            if (vast)
                zelfde.hot(hot);
            return zelfde;
        }
        // the one big button of a page is worth a whole finger
        float hoog = uitleg != null && !uitleg.isEmpty() ? 54 : soort == HOOFD && !kind ? 58 : 46;
        BiebRij v = new BiebRij(ctx, hoog, vast, hot, uitleg == null ? label : label + ". " + uitleg);
        v.tekenaar = (c, w, h, aan) -> {
            float px = Papier.px(c), l = kind ? 40 : px;
            if (kind) {
                // a hook from the opened row to this button
                Paint p = Scene.fill(Papier.rand);
                float m = h / 2;
                c.drawRect(18, 4, 18 + px, m, p);
                c.drawRect(18, m - px, l - 5, m, p);
                for (int i = 1; i <= 2; i++)
                    c.drawRect(l - 5 - px * (i + 1), m - px * (1 + i), l - 5 - px * i, m + px * i, p);
            }
            RectF r = new RectF(l, 2, w - px, h - 2);
            boolean hoofd = soort == HOOFD, weg = soort == WEG;
            int vul = hoofd ? Papier.accent : aan ? weg ? Papier.MIS : Papier.strook : Papier.kaart;
            int tekst = hoofd ? Papier.opAccent : aan ? weg ? Papier.op(Papier.MIS) : Papier.strookTekst
                    : weg ? Papier.leesbaar(Papier.MIS, Papier.kaart) : Papier.inkt;
            if (Scene.night && weg && !aan)
                tekst = Scene.mix(Papier.MIS, 0xffffffff, .35f);
            RectF in = Papier.knop(c, r, 9, vul, 3, aan ? .55f : 0);
            if (aan && hoofd) {
                Motion.sier(v, 110);
                RectF k = new RectF(in);
                k.inset(px * 1.5f, px * 1.5f);
                Papier.kniplijn(c, k, tekst, fase());
            }
            float cy = in.centerY(), x = in.left + 12, rand = in.right - 12;
            if (!hoofd && !aan) {
                RectF vak = new RectF(x - 3, cy - 14, x + 25, cy + 14);
                Papier.vlak(c, vak, 6, weg ? Scene.mix(Papier.MIS, Papier.kaart, .78f) : Papier.papier);
            }
            Scene.icon(c, prent, x + 11, cy, 20, weg && !aan ? Papier.inkt : tekst);
            x += 36;
            if (aan && toetsen)
                rand -= Papier.toets(c, "A", rand - 9, cy, 19, false) + 10;
            int bij = hoofd || aan ? Scene.mix(tekst, vul, .18f) : Papier.inkt2;
            // a little smaller before it is cut off
            float groot = krimp(label, 16, 14, rand - x, Scene.black);
            if (uitleg == null || uitleg.isEmpty())
                Scene.text(c, label, x, cy, groot, rand - x, tekst, Scene.black, false);
            else {
                Scene.text(c, label, x, cy - 9, groot, rand - x, tekst, Scene.black, false);
                Scene.text(c, uitleg, x, cy + 9, krimp(uitleg, 14, 13, rand - x, Scene.body), rand - x, bij, Scene.body, false);
            }
            return 0;
        };
        return v.merk(merk);
    }
    /** Where the walking cutting line is now. */
    static float fase() {
        return Motion.enabled() ? android.os.SystemClock.uptimeMillis() % 880 / 880f : 0;
    }
}
