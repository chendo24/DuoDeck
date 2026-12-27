package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;

/**
 * TorBox login on one page: open the TorBox account settings in a browser tab inside the app, tap
 * "Copy API Key" and come back; the key is taken from the clipboard and only has to be confirmed.
 */
final class TorBoxSetup {
    static final String SETTINGS_URL = "https://torbox.app/settings?section=account";
    static final String SIGNUP_URL = "https://torbox.app/login";

    static String verifyUrl(String code) throws Exception {
        Net.require(code != null && code.matches("[0-9]{6}"), "Ongeldige koppelcode.");
        return "https://torbox.app/oauth/device?app=DuoShop&code=" + code;
    }

    static Intent inAppIntent(String url, boolean dark) throws Exception {
        Net.require(url != null && url.startsWith("https://torbox.app/"), "Onveilig TorBox-adres.");
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        Bundle extras = new Bundle();
        extras.putBinder("android.support.customtabs.extra.SESSION", null);
        extras.putInt("android.support.customtabs.extra.TOOLBAR_COLOR", dark ? 0xff000000 : Papier.accent);
        extras.putInt("android.support.customtabs.extra.TITLE_VISIBILITY", 1);
        extras.putBoolean("android.support.customtabs.extra.ENABLE_URLBAR_HIDING", true);
        extras.putInt("androidx.browser.customtabs.extra.COLOR_SCHEME", dark ? 2 : 1);
        intent.putExtras(extras);
        return intent;
    }

    static void launchInApp(Main m, String url) {
        try {
            m.startActivity(inAppIntent(url, Scene.night));
        } catch (Exception e) {
            m.toast("Geen browser beschikbaar.");
        }
    }

    static boolean looksLikeApiKey(String raw) {
        if (raw == null)
            return false;
        String s = raw.trim();
        return s.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || s.matches("[A-Za-z0-9._~-]{24,128}");
    }

    private static String readClipboardKey(Main m) {
        try {
            ClipboardManager cm = m.getSystemService(ClipboardManager.class);
            ClipData clip = cm == null ? null : cm.getPrimaryClip();
            CharSequence raw = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
            if (raw == null)
                return "";
            String text = raw.toString().trim();
            return looksLikeApiKey(text) ? text : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    /** Paper button inside the form; it takes the cursor like any other view. */
    private static Schrift.Knop knop(Main m, String tekst, boolean hoofd) {
        Schrift.Knop k = new Schrift.Knop(m) {
            @Override
            protected void onFocusChanged(boolean aan, int richting, android.graphics.Rect vorige) {
                super.onFocusChanged(aan, richting, vorige);
                stand(this.hoofd, aan, false);
            }
        };
        k.hoofd = hoofd;
        k.setText(T.ui(tekst));
        k.setTypeface(black);
        k.setTextSize(16);
        k.setTextColor(ink);
        k.setFocusable(true);
        k.setSoundEffectsEnabled(false);
        k.setMinHeight(m.sheets.dp(48));
        k.setPadding(m.sheets.dp(12), 0, m.sheets.dp(12), 0);
        return k;
    }
    /** Greeting, steps and key above each other, or the steps beside the rest when the window is wide. */
    static final class Koppelkaart extends ViewGroup {
        private final int gat, naast;
        /** Everything that is written on the card, so it can change along with day, night and ink. */
        final java.util.List<TextView> tekst = new java.util.ArrayList<>(), tekst2 = new java.util.ArrayList<>(), nummers = new java.util.ArrayList<>();
        View vak;
        TextView stand, link;
        /** 0 = asks for the key, 1 = waits for you to come back, 2 = the key is in. */
        int fase;
        Koppelkaart(Main m) {
            super(m);
            gat = m.sheets.dp(8);
            naast = m.sheets.dp(540);
        }
        void kleur(Sheets ui) {
            for (TextView v : tekst) v.setTextColor(ink);
            for (TextView v : tekst2) v.setTextColor(soft);
            for (TextView v : nummers) {
                v.setTextColor(Papier.strookTekst);
                v.setBackground(ui.shape(Papier.strook, 6, 0));
            }
            vak.setBackground(ui.shape(Papier.papier, 8, Papier.zacht));
            vak.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            stand.setTextColor(fase == 0 ? ink : fase == 1 ? tint : night ? Papier.GOED : Papier.leesbaar(Papier.GOED, Papier.kaart));
            // in negative with the cursor on it, like everything else
            android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
            bg.addState(new int[] {android.R.attr.state_focused}, Papier.rij(true));
            bg.addState(new int[] {android.R.attr.state_pressed}, new Papier.Blad(Papier.map, Papier.rand, ui.dp(8), 0));
            bg.addState(new int[0], new Papier.Blad(0, 0, 0, 0));
            link.setBackground(bg);
            link.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            link.setTextColor(new android.content.res.ColorStateList(
                    new int[][] {{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}}, new int[] {Papier.strookTekst, ink, tint}));
        }
        void stand(String tekst, int fase, Sheets ui) {
            this.fase = fase;
            stand.setText(T.ui(tekst));
            kleur(ui);
        }
        @Override
        protected void onMeasure(int bs, int hs) {
            int w = MeasureSpec.getSize(bs), ruim = w - getPaddingLeft() - getPaddingRight();
            boolean twee = w >= naast;
            int kolom = twee ? (ruim - gat * 2) / 2 : ruim, hoog = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                v.measure(MeasureSpec.makeMeasureSpec(kolom, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (!twee || i != 1)
                    hoog += v.getMeasuredHeight() + (hoog == 0 ? 0 : gat);
            }
            if (twee)
                hoog = Math.max(hoog, getChildAt(1).getMeasuredHeight());
            setMeasuredDimension(w, resolveSize(hoog + getPaddingTop() + getPaddingBottom(), hs));
        }
        @Override
        protected void onLayout(boolean anders, int l, int t, int r, int b) {
            boolean twee = r - l >= naast;
            int x = getPaddingLeft(), y = getPaddingTop();
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                int w = v.getMeasuredWidth(), h = v.getMeasuredHeight();
                if (twee && i == 1) {
                    v.layout(x, getPaddingTop(), x + w, getPaddingTop() + h);
                    continue;
                }
                int links = twee ? x + w + gat * 2 : x;
                v.layout(links, y, links + w, y + h);
                y += h + gat;
            }
        }
    }

    static void open(Main m, Runnable onLinked) {
        int id = ++m.authGeneration;
        Sheets ui = m.sheets;
        float dp = ui.density;

        ScrollView scroller = new ScrollView(m);
        scroller.setTag("breed");
        Koppelkaart root = new Koppelkaart(m);
        root.setPadding(ui.dp(18), ui.dp(8), ui.dp(18), ui.dp(4));
        scroller.addView(root, new ViewGroup.LayoutParams(-1, -2));

        TextView intro = ui.label(
                "Koppel TorBox in twee seconden met je API-sleutel — zonder omslachtige koppelcodes of goedkeuringsschermen.",
                body, 16, ink);
        intro.setLineSpacing(dp * 2, 1f);
        root.addView(intro);
        root.tekst.add(intro);

        // Simple 2-step card with direct 1-tap button to TorBox Settings
        LinearLayout steps = ui.line(true);
        root.vak = steps;
        String[][] stepItems = {
            {"1", "Open TorBox Instellingen", "Log in (als dat nog nodig is) en tik op \"Copy API Key\"."},
            {"2", "Kom terug naar DuoShop", "DuoShop vult je sleutel automatisch in — tik op Koppelen!"}
        };
        for (int s = 0; s < stepItems.length; s++) {
            LinearLayout row = ui.line(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView num = ui.label(stepItems[s][0], black, 16, Papier.strookTekst);
            num.setGravity(Gravity.CENTER);
            root.nummers.add(num);
            row.addView(num, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
            LinearLayout copy = ui.line(true);
            copy.setPadding(ui.dp(11), 0, 0, 0);
            TextView stap = ui.label(stepItems[s][1], black, 16, ink);
            root.tekst.add(stap);
            copy.addView(stap, -1, -2);
            TextView sub = ui.label(stepItems[s][2], body, 15, soft);
            sub.setPadding(0, ui.dp(2), 0, 0);
            root.tekst2.add(sub);
            copy.addView(sub, -1, -2);
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.bottomMargin = ui.dp(7);
            steps.addView(row, rp);
        }
        Schrift.Knop openSettings = knop(m, "TorBox Instellingen openen  ›", false);
        openSettings.setTag("dubbel");
        openSettings.setId(View.generateViewId());
        steps.addView(openSettings, new LinearLayout.LayoutParams(-1, ui.dp(48)));
        root.addView(steps);
        LinearLayout sleutel = ui.line(true);
        root.addView(sleutel);

        // Live status badge (lights up green when key is detected from clipboard)
        TextView statusBadge = root.stand = ui.label("Plak hieronder je API-sleutel:", black, 15, ink);
        statusBadge.setTag("tbStatusBadge");
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, -2);
        sbLp.bottomMargin = ui.dp(6);
        sleutel.addView(statusBadge, sbLp);

        // Direct API key input + big tactile Plakken button
        LinearLayout inputRow = ui.line(false);
        EditText field = new EditText(m);
        field.setTag("input");
        field.setHint("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx");
        field.setSingleLine(true);
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        ui.styleInput(field);
        // also when the steps stand beside the field instead of above it
        field.setNextFocusUpId(openSettings.getId());
        field.setId(View.generateViewId());
        openSettings.setNextFocusRightId(field.getId());
        inputRow.addView(field, new LinearLayout.LayoutParams(0, -2, 1));

        Schrift.Knop pasteBtn = knop(m, "Plakken", false);
        pasteBtn.setTag("dubbel");
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ui.dp(98), ui.dp(54));
        pp.leftMargin = ui.dp(8);
        inputRow.addView(pasteBtn, pp);
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(-1, -2);
        irLp.bottomMargin = ui.dp(3);
        sleutel.addView(inputRow, irLp);

        // Subtle helper link to create a TorBox account inside the same Custom Tab
        TextView signup = root.link = ui.label("Nog geen TorBox-account? Gratis aanmaken ›", black, 15, tint);
        signup.setTag("dubbel");
        signup.setGravity(Gravity.CENTER);
        signup.setFocusable(true);
        signup.setSoundEffectsEnabled(false);
        root.kleur(ui);
        signup.setOnClickListener(v -> launchInApp(m, SIGNUP_URL));
        sleutel.addView(signup, new LinearLayout.LayoutParams(-1, -2));
        Motion.noFocusHighlight(scroller);

        AlertDialog d = m.show(
                m.dialog("Inloggen bij TorBox")
                        .setView(scroller)
                        .setPositiveButton("Koppelen", (x, i) -> {})
                        .setNegativeButton("Terug", (x, i) -> x.cancel()),
                true);
        field.requestFocus();

        Runnable submit = () -> {
            String key = field.getText().toString().trim();
            if (key.length() < 12) {
                String clip = readClipboardKey(m);
                if (!clip.isEmpty()) {
                    field.setText(clip);
                    field.setSelection(clip.length());
                    key = clip;
                } else {
                    m.toast("Plak eerst je TorBox API-sleutel of open TorBox Instellingen.");
                    return;
                }
            }
            field.setText("");
            m.authResume = null;
            Nav.Page back = m.nav.parent();
            d.dismiss();
            Nav.Page prev = m.nav.through;
            m.nav.through = back;
            try {
                m.connect(key, ++m.authGeneration, onLinked);
            } finally {
                m.nav.through = prev;
            }
        };

        Button connectBtn = d.getButton(-1);
        if (connectBtn != null)
            connectBtn.setOnClickListener(v -> submit.run());

        field.setOnEditorActionListener((v, a, e) -> {
            if (d == m.current && d.isShowing()
                    && (e == null || e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0))
                submit.run();
            return true;
        });

        Runnable checkClipboard = () -> {
            if (id != m.authGeneration || !d.isShowing())
                return;
            String found = readClipboardKey(m);
            if (!found.isEmpty() && field.getText().toString().trim().isEmpty()) {
                field.setText(found);
                field.setSelection(found.length());
                root.stand("✓ API-sleutel automatisch ingevuld — tik op Koppelen!", 2, ui);
                m.playSfx(SoundEngine.FAV_ON);
            }
        };

        pasteBtn.setOnClickListener(v -> pasteInto(m, field, statusBadge));

        openSettings.setOnClickListener(v -> openSettingsFrom(m, statusBadge));

        Runnable resumeCheck = () -> field.postDelayed(checkClipboard, 220);
        m.authResume = resumeCheck;
        View decor = d.getWindow() != null ? d.getWindow().getDecorView() : null;
        ViewTreeObserver.OnWindowFocusChangeListener focusCheck = hasFocus -> {
            if (hasFocus)
                field.post(checkClipboard);
        };
        if (decor != null && decor.getViewTreeObserver().isAlive())
            decor.getViewTreeObserver().addOnWindowFocusChangeListener(focusCheck);
        field.post(checkClipboard);

        d.setOnDismissListener(x -> {
            if (decor != null && decor.getViewTreeObserver().isAlive())
                decor.getViewTreeObserver().removeOnWindowFocusChangeListener(focusCheck);
            field.setText("");
            if (m.authResume == resumeCheck)
                m.authResume = null;
            if (m.current == d) {
                m.current = null;
                m.currentGame = null;
                m.versions = null;
                m.nav.page = null;
                m.primary.refresh();
                if (m.second != null)
                    m.second.refresh();
            }
            if (id == m.authGeneration)
                m.authGeneration++;
        });
    }

    /** Tells on the card itself how far you are, whichever screen the button was on. */
    private static void stand(Main m, TextView badge, String tekst, int fase) {
        for (ViewParent p = badge == null ? null : badge.getParent(); p != null; p = p.getParent())
            if (p instanceof Koppelkaart)
                ((Koppelkaart) p).stand(tekst, fase, m.sheets);
    }

    static void openSettingsFrom(Main m, TextView statusBadge) {
        stand(m, statusBadge, "Tik bij TorBox op \"Copy API Key\" en keer terug naar DuoShop…", 1);
        launchInApp(m, SETTINGS_URL);
    }

    /** True when the clipboard held a key and it is now in the field. */
    static boolean pasteInto(Main m, EditText field, TextView statusBadge) {
        if (m == null || field == null)
            return false;
        try {
            ClipboardManager cm = m.getSystemService(ClipboardManager.class);
            ClipData clip = cm == null ? null : cm.getPrimaryClip();
            CharSequence raw = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
            if (raw != null && raw.toString().trim().length() >= 12 && raw.length() <= 512) {
                String val = raw.toString().trim();
                field.setText(val);
                field.setSelection(val.length());
                stand(m, statusBadge, "✓ API-sleutel geplakt — tik op Koppelen!", 2);
                m.playSfx(SoundEngine.FAV_ON);
                return true;
            }
            m.toast("Klembord bevat nog geen TorBox API-sleutel.");
        } catch (Exception ignored) {
            m.toast("Klembord kon niet worden gelezen.");
        }
        return false;
    }
}
