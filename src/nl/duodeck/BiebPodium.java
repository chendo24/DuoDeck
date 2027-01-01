package nl.duodeck;

import android.app.AlertDialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;

/**
 * The page beside the list on a device with one screen: the left half of the notebook when the screen lies
 * down, above the list when it stands. The list page keeps its own view and only makes room.
 */
final class BiebPodium extends View {
    private final RectF tekenvak = new RectF();
    interface Maker {
        /** Draws the chosen thing in v (dp). Returns the milliseconds until the next frame, or 0. */
        long teken(Canvas c, RectF v, View host, Showcase.HitMap hits);
        /** The game on the page, for taps on its box. */
        Catalog.Game spel();
        Toneel toneel();
    }
    final Main m;
    final AlertDialog venster;
    final FrameLayout vloer;
    final Maker maker;
    private final Showcase.HitMap hits = new Showcase.HitMap();
    private Insets rand = Insets.NONE;
    private SoloPage lijst;
    private boolean liggend = true, sleept;
    /** Height of the labels along the top edge: the name of the page and the free space. */
    float balk;
    /** Height of the strip along the foot that belongs to the gesture bar (dp). */
    float onderrand;
    private float downX, downY, vorigX;

    /** Keeps such a page beside every list page this dialog gets, also after a screen comes or goes. */
    static BiebPodium hang(Main m, AlertDialog d, Maker maker) {
        View v = d == null ? null : d.findViewById(android.R.id.content);
        if (!(v instanceof FrameLayout))
            return null;
        // the rows draw their own selection
        if (d.getListView() != null)
            d.getListView().setSelector(android.R.color.transparent);
        BiebPodium p = new BiebPodium(m, d, (FrameLayout) v, maker);
        p.vloer.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            public void onChildViewAdded(View ouder, View kind) {
                if (kind instanceof SoloPage)
                    p.vloer.post(p::schik);
            }
            public void onChildViewRemoved(View ouder, View kind) {
                if (kind == p.lijst) {
                    p.lijst = null;
                    if (p.getParent() == p.vloer)
                        p.vloer.removeView(p);
                }
            }
        });
        p.vloer.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot)
                p.vloer.post(p::schik);
        });
        p.schik();
        return p;
    }
    private BiebPodium(Main m, AlertDialog d, FrameLayout vloer, Maker maker) {
        super(m);
        this.m = m;
        venster = d;
        this.vloer = vloer;
        this.maker = maker;
        setFocusable(false);
        setSoundEffectsEnabled(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setOnApplyWindowInsetsListener((v, in) -> {
            zetRand(DeckView.safe(in, !m.controls.pad));
            invalidate();
            return in;
        });
    }
    /** Height of this page on a screen that stands, 0 when the list below it would keep too little. */
    static int hoogte(int w, int h, float dp) {
        return w < 320 * dp || h < 680 * dp ? 0 : Math.round(Math.max(210 * dp, Math.min(340 * dp, h * .295f)));
    }
    private void zetRand(Insets nu) {
        if (!nu.equals(rand)) {
            rand = nu;
            vloer.post(this::schik);
        }
    }
    private void schik() {
        SoloPage p = null;
        for (int i = 0; i < vloer.getChildCount(); i++)
            if (vloer.getChildAt(i) instanceof SoloPage)
                p = (SoloPage) vloer.getChildAt(i);
        lijst = p;
        if (p == null)
            return;
        int w = vloer.getWidth() > 0 ? vloer.getWidth() : m.primary.getWidth();
        int h = vloer.getHeight() > 0 ? vloer.getHeight() : m.primary.getHeight();
        if (w < 1 || h < 1)
            return;
        float dp = getResources().getDisplayMetrics().density;
        int vrijB = w - rand.left - rand.right, vrijH = h - rand.top - rand.bottom;
        // the same border between lying and standing as the list page has
        liggend = vrijH <= vrijB * 1.04f;
        // lying down this page takes the place of the left page, up to the same fold
        int maat = !liggend ? hoogte(w, vrijH, dp) : w < 560 * dp || h < 300 * dp ? 0 : rand.left + Summary.maat(m, vrijB, vrijH, true);
        if (!liggend && maat > 0)
            maat += rand.top;
        int boven = liggend ? 0 : maat;
        balk = liggend ? 27 : 0;
        FrameLayout.LayoutParams naast = (FrameLayout.LayoutParams) p.getLayoutParams();
        if (naast.topMargin != boven) {
            naast.topMargin = boven;
            p.setLayoutParams(naast);
        }
        if (p.uitleg != null)
            p.uitleg.setVisibility(maat > 0 ? GONE : VISIBLE);
        SoloPage bij = p;
        // this page already stays clear of the camera on the edge that the two share
        p.setOnApplyWindowInsetsListener((v, in) -> {
            Insets s = DeckView.safe(in, !m.controls.pad);
            bij.setPadding(s.left, getParent() == vloer && !liggend ? 0 : s.top, s.right, s.bottom);
            zetRand(s);
            return in;
        });
        if (maat == 0) {
            if (getParent() == vloer)
                vloer.removeView(this);
        } else {
            FrameLayout.LayoutParams hier = new FrameLayout.LayoutParams(liggend ? maat : -1, liggend ? -1 : maat);
            if (getParent() == null)
                vloer.addView(this, hier);
            else
                setLayoutParams(hier);
        }
        vloer.requestApplyInsets();
        p.invalidate();
        if (p.list != null)
            p.list.invalidateViews();
    }
    boolean zichtbaar() {
        return getParent() == vloer;
    }
    /** True when the page is too low to show the folder as well. */
    boolean krap() {
        return zichtbaar() && liggend && getHeight() < 430 * schaal();
    }
    /** The row that the page belongs to. */
    int keuze() {
        ListView l = venster.getListView();
        int n = l == null ? -1 : l.getSelectedItemPosition();
        return n >= 0 ? n : Math.max(0, m.option);
    }
    private float schaal() {
        return getResources().getDisplayMetrics().density;
    }
    @Override
    protected void onDraw(Canvas c) {
        float s = schaal(), w = getWidth() / s, h = getHeight() / s;
        if (w < 2 || h < 2)
            return;
        hits.clear();
        c.save();
        c.scale(s, s);
        Papier.vel(c, 0, 0, w, h);
        // the edge shared with the list needs no room, the others stay clear of the camera and the gesture bar
        RectF v = tekenvak;
        v.set(rand.left / s, rand.top / s, liggend ? w : w - rand.right / s, liggend ? h - rand.bottom / s : h);
        onderrand = h - v.bottom;
        long straks = maker.teken(c, v, this, hits);
        if (onderrand > 0) {
            // the binding runs on to the edge of the glass
            float rug = Papier.px(c) * 8;
            c.drawRect(v.left, v.bottom, v.left + rug, h, Scene.fill(Papier.accent));
            c.drawRect(v.left + rug, v.bottom, v.left + rug + Papier.px(c), h, Scene.fill(Papier.rand));
        }
        if (balk > 0) {
            // the left page tells where you are, like the upper screen of a dual device
            String naam = Zijblad.titel(m.currentTitle)[0], vrij = m.freeSpaceLabel();
            float x = v.left + Papier.px(c) * 16, cy = v.top + 17, rechts = w - 8;
            x += Papier.etiket(c, "Downloads".equals(naam) ? "download" : "tas", naam, x, cy, 20, Papier.strook, Papier.strookTekst, w - x - 8) + 8;
            float b = Papier.etiketBreed(null, vrij, 20);
            if (!vrij.isEmpty() && x + b <= rechts)
                Papier.etiket(c, null, vrij, rechts - b, cy, 20, Papier.kaart, Papier.inkt2, b);
        }
        // the edge of this page lies on top of the list page
        float px = Papier.px(c);
        if (liggend)
            c.drawRect(w - px, 0, w, h, Scene.fill(Papier.rand));
        else
            c.drawRect(0, h - px, w, h, Scene.fill(Papier.rand));
        c.restore();
        if (straks > 0 && Motion.enabled())
            Motion.stap(this, straks);
    }
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float s = schaal(), x = e.getX() / s, y = e.getY() / s;
        Toneel t = maker.toneel();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = vorigX = x;
                downY = y;
                sleept = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!sleept && Math.abs(x - downX) > 8 && t != null && !t.doos.isEmpty())
                    sleept = true;
                if (sleept && t != null) {
                    t.draai((x - vorigX) * .9f);
                    vorigX = x;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (sleept && t != null)
                    t.los();
                else if (!sleept && Math.hypot(x - downX, y - downY) < 14)
                    Showcase.handleTap(m, hits, maker.spel(), x, y);
                sleept = false;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (sleept && t != null)
                    t.los();
                sleept = false;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
