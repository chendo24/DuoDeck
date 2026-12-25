package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Two explicit targets in one setting. The saved preference is independent of panel availability. */
final class DisplayChoice {
    static boolean bind(Main m, AlertDialog d, int index, LinearLayout row, boolean companion) {
        return bind(m, d, index, row, companion, 0);
    }
    /** breed is the width of the row in pixels; 0 when the row is as wide as its screen. */
    static boolean bind(Main m, AlertDialog d, int index, LinearLayout row, boolean companion, int breed) {
        if (m == null || d == null || d != m.modeDialog || (index != 0 && index != 1))
            return false;
        boolean viewRow = index == 1;
        Context c = row.getContext();
        float dp = c.getResources().getDisplayMetrics().density;
        android.content.res.Configuration beeld = c.getResources().getConfiguration();
        // beside a side page the list is much narrower than its screen; a low screen has no height to stack them
        float ruimte = breed > 0 ? breed / dp : beeld.screenWidthDp;
        boolean smal = ruimte < (breed > 0 ? 480 : 565), naast = smal && breed > 0 && ruimte > 340 && beeld.screenHeightDp < 440;
        boolean slim = smal && !naast;
        boolean secondSelected = viewRow ? m.listView() : m.duoMode();
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        row.setOrientation(slim ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(c);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView label = new TextView(c);
        label.setText(viewRow ? "Weergave" : "Schermmodus");
        label.setTextColor(ink);
        label.setTypeface(black);
        label.setTextSize(smal ? 16 : 18);
        label.setIncludeFontPadding(false);
        // beside the two blocks there is a fixed room for the name: smaller rather than broken in two
        while (naast && label.getTextSize() > 11.5f * dp && label.getPaint().measureText(label.getText().toString()) > 107 * dp)
            label.setTextSize(TypedValue.COMPLEX_UNIT_PX, label.getTextSize() - dp / 2);
        names.addView(label, -1, -2);
        String uitleg = !viewRow && !companion && secondSelected && !m.dual() ? "Zet je tweede scherm aan voor Duo."
                : viewRow ? "Past zich dynamisch aan je scherm aan." : "";
        if (!uitleg.isEmpty()) {
            TextView detail = new TextView(c);
            detail.setTypeface(body);
            detail.setTextColor(soft);
            detail.setTextSize(naast ? 13 : 14);
            detail.setIncludeFontPadding(false);
            detail.setPadding(0, Math.round(2 * dp), 0, 0);
            detail.setText(uitleg);
            names.addView(detail, -1, -2);
        }
        if (slim) {
            names.setPadding(0, 0, 0, Math.round(7 * dp));
            row.addView(names, -1, -2);
        } else {
            names.setPadding(0, 0, Math.round(8 * dp), 0);
            row.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout control = new LinearLayout(c);
        for (int i = 0; i < 2; i++) {
            boolean target = i == 1;
            Blokje part = new Blokje(c, viewRow ? (target ? "list" : "grid") : (target ? "duo" : "screen")) {
                @Override
                public void setSelected(boolean selected) {
                    // ListView propagates its focus to every child. Only the chosen segment is selected.
                    super.setSelected(target == secondSelected);
                }
            };
            part.setText(viewRow ? (target ? "Rij" : "Raster") : (target ? "Duo" : "Eén scherm"));
            part.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            part.setTypeface(black);
            part.setMinHeight(Math.round((companion ? 45 : 46) * dp));
            part.setSoundEffectsEnabled(false);
            part.setSelected(target == secondSelected);
            part.rust = target == secondSelected ? 1 : 0;
            part.stand(target == secondSelected, false, false);
            part.setStateDescription(target == secondSelected ? "Gekozen" : "Niet gekozen");
            part.setOnClickListener(v -> {
                if (d == m.current && d == m.modeDialog && d.isShowing()) {
                    boolean cur = viewRow ? m.listView() : m.duoMode();
                    if (target != cur) {
                        m.playSfx(SoundEngine.TAB);
                        if (viewRow)
                            m.setListView(target);
                        else
                            m.setDuo(target);
                    }
                }
            });
            part.setFocusable(false);
            part.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.leftMargin = i == 0 ? 0 : Math.round(8 * dp);
            control.addView(part, lp);
        }
        row.addView(control, slim ? -1 : naast ? breed - row.getPaddingLeft() - row.getPaddingRight() - Math.round(116 * dp)
                : Math.round((companion ? 300 : 286) * dp), -2);
        return true;
    }
    /** The row is written in negative while it has the cursor. */
    static void kleur(View row, boolean gekozen) {
        if (!(row instanceof ViewGroup) || !(((ViewGroup) row).getChildAt(0) instanceof ViewGroup))
            return;
        ViewGroup names = (ViewGroup) ((ViewGroup) row).getChildAt(0);
        for (int i = 0; i < names.getChildCount(); i++)
            if (names.getChildAt(i) instanceof TextView)
                ((TextView) names.getChildAt(i)).setTextColor(i == 0 ? Papier.rijTekst(gekozen) : Papier.rijTekst2(gekozen));
    }
    /** One of two blocks; the chosen one is pushed in and coloured. */
    static class Blokje extends Schrift.Knop {
        private final String prent;
        Blokje(Context c, String prent) {
            super(c);
            this.prent = prent;
        }
        @Override
        void inhoud(Canvas c, RectF r, int kleur, int grond) {
            float d = getResources().getDisplayMetrics().density, maat = Math.min(20 * d, r.height() * .6f), gat = 6 * d;
            android.text.TextPaint p = new android.text.TextPaint(getPaint());
            String s = getText().toString();
            float ruim = r.width() - maat - gat - 10 * d, px = Papier.px(c);
            while (p.getTextSize() > 11.5f * d && p.measureText(s) > ruim) p.setTextSize(p.getTextSize() - d / 2);
            float breed = p.measureText(s), x = r.centerX() - (breed + maat + gat) / 2;
            if (prent.equals("duo")) {
                float h = Math.round(maat * .46f / px) * px;
                for (int i = 0; i < 2; i++) {
                    float t = Papier.stipY(r.centerY() + (i == 0 ? -h - px / 2 : px / 2));
                    c.drawRect(x, t, x + maat, t + h, fill(kleur));
                    c.drawRect(x + px, t + px, x + maat - px, t + h - px, fill(grond == Papier.accent ? Papier.accent : Papier.kaart));
                }
            } else
                Scene.icon(c, prent, x + maat / 2, r.centerY(), maat, kleur);
            p.setTextAlign(Paint.Align.LEFT);
            p.setColor(kleur);
            c.drawText(s, x + maat + gat, r.centerY() - (p.ascent() + p.descent()) / 2, p);
        }
    }
    static boolean key(Main m, AlertDialog d, int code, KeyEvent event) {
        if (d != m.modeDialog || d != m.current
                || code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT)
            return false;
        ListView list = d.getListView();
        int pos = list.getSelectedItemPosition();
        if (!list.hasFocus() || (pos != 0 && pos != 1) || list.getSelectedView() == null)
            return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            boolean want = code == KeyEvent.KEYCODE_DPAD_RIGHT;
            boolean cur = pos == 1 ? m.listView() : m.duoMode();
            if (want != cur) {
                m.playSfx(SoundEngine.TAB);
                if (pos == 1)
                    m.setListView(want);
                else
                    m.setDuo(want);
            }
        }
        return true;
    }
}
