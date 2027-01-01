package nl.duodeck;

import android.view.*;
import android.widget.*;

/**
 * A message that has no line of its own to stand on: an open window can lie over the page that tells it, and
 * the line on the shelf of one screen is short. Then a slip hangs in the window on top, for as long as the message
 * lasts. A tap takes it away.
 */
final class Melding {
    private final Main m;
    private TextView strook;
    private String staat = "";
    private int versie = -1;

    Melding(Main m) {
        this.m = m;
    }
    /** The slip tells it; nothing else has to. */
    boolean hangt() {
        return strook != null;
    }
    private void weg() {
        if (strook != null && strook.getParent() instanceof ViewGroup)
            ((ViewGroup) strook.getParent()).removeView(strook);
        strook = null;
        staat = "";
    }
    /** Called when the message, or the window on top, is another one. */
    void bij() {
        // photos lie over everything, also over the page that would tell it otherwise
        MediaLightbox foto = m.lightbox;
        boolean blad = foto != null || m.current != null && m.current.isShowing();
        // two screens: the pop-up page tells it, unless a window without a list lies over it
        boolean duo = m.dual(), bedekt = foto != null || duo && blad && !m.swapped && m.current.getListView() == null
                && !(m.gameInfoMgr != null && m.gameInfoMgr.visible());
        boolean inline = blad && foto == null && Platforms.STORAGE.equals(m.currentTitle)
                && m.notice.startsWith(QuickFolders.READY + " ✓");
        if (inline || m.notice.isEmpty() || duo && !bedekt || m.primary == null || m.primary.getWidth() == 0 || m.isFinishing()
                || !blad && m.primary.meldingPast(m.notice)) {
            weg();
            return;
        }
        Window w = foto != null ? foto.dialog.getWindow() : blad ? m.current.getWindow() : m.getWindow();
        View d = w == null ? null : w.getDecorView();
        if (!(d instanceof FrameLayout))
            return;
        if (strook != null && strook.getParent() == d && staat.equals(m.notice) && versie == Papier.versie)
            return;
        boolean nieuw = !staat.equals(m.notice);
        weg();
        staat = m.notice;
        versie = Papier.versie;
        float dp = m.getResources().getDisplayMetrics().density;
        TextView t = new TextView(d.getContext());
        t.setText(T.ui(m.notice.replace("   ·   ", " · ")));
        t.setTypeface(Scene.bold);
        t.setTextSize(16);
        t.setTextColor(Papier.strookTekst);
        t.setBackground(new Papier.Blad(Papier.strook, Papier.rand, 7 * dp, 1));
        t.setPadding(Math.round(12 * dp), Math.round(9 * dp), Math.round(14 * dp), Math.round(11 * dp));
        t.setCompoundDrawablesRelative(new Plank.Icoon("info", Math.round(22 * dp), Papier.strookTekst), null, null, null);
        t.setCompoundDrawablePadding(Math.round(9 * dp));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMinHeight(Math.round(48 * dp));
        t.setFocusable(false);
        t.setSoundEffectsEnabled(false);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        t.setOnClickListener(v -> m.meldingWeg());
        // the window it hangs in may close before the message is over: then it goes on below
        t.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {}
            @Override
            public void onViewDetachedFromWindow(View v) {
                m.ui.post(() -> {
                    if (strook == v && !v.isAttachedToWindow() && !m.isFinishing() && !m.isDestroyed()) {
                        bij();
                        m.status();
                    }
                });
            }
        });
        DeckView p = m.primary;
        boolean staand = p.getHeight() > p.getWidth(), onder = !blad && p.mobile();
        int rand = Math.round(10 * dp), breed = p.getWidth() - p.getPaddingLeft() - p.getPaddingRight();
        // lying down, the page at the left explains and the one at the right is the work: hang on the left one
        int ruim = staand ? breed - rand * 2 : Math.round(breed * .365f) - rand * 2;
        t.setMaxWidth(ruim);
        // as wide as that page: a short message never covers half a title
        t.setMinWidth(ruim);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, onder ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
                : staand ? Gravity.TOP | Gravity.CENTER_HORIZONTAL : Gravity.TOP | (duo && foto == null ? Gravity.END : Gravity.START));
        lp.leftMargin = staand ? rand : p.getPaddingLeft() + rand * 2;
        lp.rightMargin = rand;
        // standing up the button that closes the photos stays free
        lp.topMargin = p.getPaddingTop() + rand + (foto != null && staand ? Math.round(54 * dp) : 0);
        lp.bottomMargin = p.getPaddingBottom() + Math.round(SoloGrid.DOCK * p.scale) + rand;
        ((FrameLayout) d).addView(t, lp);
        strook = t;
        if (nieuw && Motion.enabled()) {
            t.setTranslationY((onder ? 14 : -14) * dp);
            t.animate().translationY(0).setDuration(140).start();
        }
    }
}
