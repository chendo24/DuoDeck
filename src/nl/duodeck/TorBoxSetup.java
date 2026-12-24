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
 * Frictionless 1-screen TorBox login: open TorBox Account Settings in an in-app Custom Tab,
 * tap "Copy API Key", return to DuoDeck where the clipboard key is auto-detected & ready to connect.
 * Zero clunky device-code approval pages, zero QR codes, 100% on-device.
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
        extras.putInt("android.support.customtabs.extra.TOOLBAR_COLOR", dark ? 0xff0e121b : 0xffd91e2a);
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

    static void open(Main m, Runnable onLinked) {
        int id = ++m.authGeneration;
        Sheets ui = m.sheets;
        float dp = ui.density;

        ScrollView scroller = new ScrollView(m);
        LinearLayout root = ui.line(true);
        root.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(10));
        scroller.addView(root, new ViewGroup.LayoutParams(-1, -2));

        TextView intro = ui.label(
                "Koppel TorBox in twee seconden met je API-sleutel — zonder omslachtige koppelcodes of goedkeuringsschermen.",
                body, 14, soft);
        intro.setLineSpacing(dp * 2, 1f);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.bottomMargin = ui.dp(12);
        root.addView(intro, ip);

        // Simple 2-step card with direct 1-tap button to TorBox Settings
        LinearLayout steps = ui.line(true);
        steps.setBackground(ui.shape(surface, 14, border));
        steps.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        String[][] stepItems = {
            {"1", "Open TorBox Instellingen", "Log in (als dat nog nodig is) en tik op \"Copy API Key\"."},
            {"2", "Kom terug naar DuoShop", "DuoShop vult je sleutel automatisch in — tik op Koppelen!"}
        };
        for (int s = 0; s < stepItems.length; s++) {
            LinearLayout row = ui.line(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView num = ui.label(stepItems[s][0], black, 13, WHITE);
            num.setGravity(Gravity.CENTER);
            num.setBackground(ui.shape(s == 0 ? 0xff6d5bd0 : OK, 13, 0));
            row.addView(num, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
            LinearLayout copy = ui.line(true);
            copy.setPadding(ui.dp(11), 0, 0, 0);
            copy.addView(ui.label(stepItems[s][1], black, 14, ink), -1, -2);
            TextView sub = ui.label(stepItems[s][2], body, 12, soft);
            sub.setPadding(0, ui.dp(2), 0, 0);
            copy.addView(sub, -1, -2);
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.bottomMargin = ui.dp(10);
            steps.addView(row, rp);
        }
        TextView openSettings = ui.label("TorBox Instellingen openen  ›", black, 14, WHITE);
        openSettings.setTag("tbTopOpen");
        openSettings.setGravity(Gravity.CENTER);
        openSettings.setMinHeight(ui.dp(48));
        openSettings.setMinimumHeight(ui.dp(48));
        openSettings.setSoundEffectsEnabled(false);
        android.graphics.drawable.StateListDrawable osBg = new android.graphics.drawable.StateListDrawable();
        osBg.addState(new int[] {android.R.attr.state_focused}, ui.shape(0xff5b47c5, 14, GOLD));
        osBg.addState(new int[] {android.R.attr.state_pressed}, ui.shape(0xff4c38b0, 14, 0));
        osBg.addState(new int[0], ui.shape(0xff6d5bd0, 14, 0));
        openSettings.setBackground(osBg);
        openSettings.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        Motion.pressable(openSettings, .96f);
        steps.addView(openSettings, new LinearLayout.LayoutParams(-1, ui.dp(48)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.bottomMargin = ui.dp(12);
        root.addView(steps, sp);

        // Live status badge (lights up green when key is detected from clipboard)
        TextView statusBadge = ui.label("Plak hieronder je API-sleutel:", bold, 13, ink);
        statusBadge.setTag("tbStatusBadge");
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(-1, -2);
        sbLp.bottomMargin = ui.dp(6);
        root.addView(statusBadge, sbLp);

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
        inputRow.addView(field, new LinearLayout.LayoutParams(0, -2, 1));

        TextView pasteBtn = ui.label("Plakken", black, 14, WHITE);
        pasteBtn.setTag("tbTopPaste");
        pasteBtn.setGravity(Gravity.CENTER);
        pasteBtn.setMinHeight(ui.dp(48));
        pasteBtn.setMinimumHeight(ui.dp(48));
        pasteBtn.setSoundEffectsEnabled(false);
        pasteBtn.setBackground(ui.choices(true));
        pasteBtn.setPadding(ui.dp(16), 0, ui.dp(16), 0);
        Motion.pressable(pasteBtn, .95f);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, ui.dp(53));
        pp.leftMargin = ui.dp(8);
        inputRow.addView(pasteBtn, pp);
        LinearLayout.LayoutParams irLp = new LinearLayout.LayoutParams(-1, -2);
        irLp.bottomMargin = ui.dp(10);
        root.addView(inputRow, irLp);

        // Subtle helper link to create a TorBox account inside the same Custom Tab
        TextView signup = ui.label("Nog geen TorBox-account? Gratis aanmaken ›", bold, 13, tint);
        signup.setTag("tbTopSignup");
        signup.setGravity(Gravity.CENTER);
        signup.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));
        signup.setFocusable(true);
        signup.setSoundEffectsEnabled(false);
        android.graphics.drawable.StateListDrawable suBg = new android.graphics.drawable.StateListDrawable();
        suBg.addState(new int[] {android.R.attr.state_focused},
                ui.shape(night ? 0xff29171d : 0xffffe4e6, 12, tint));
        suBg.addState(new int[] {android.R.attr.state_pressed},
                ui.shape(night ? 0xff2e1920 : 0xfffde8ea, 12, SEA));
        suBg.addState(new int[0], ui.shape(0x00000000, 12, 0));
        signup.setBackground(suBg);
        signup.setOnClickListener(v -> launchInApp(m, SIGNUP_URL));
        root.addView(signup, new LinearLayout.LayoutParams(-1, -2));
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
                statusBadge.setText("✓ API-sleutel automatisch ingevuld — tik op Koppelen!");
                statusBadge.setTextColor(OK);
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

    static void openSettingsFrom(Main m, TextView statusBadge) {
        if (statusBadge != null) {
            statusBadge.setText("Tik bij TorBox op \"Copy API Key\" en keer terug naar DuoShop…");
            statusBadge.setTextColor(0xff6d5bd0);
        }
        launchInApp(m, SETTINGS_URL);
    }

    static void pasteInto(Main m, EditText field, TextView statusBadge) {
        if (m == null || field == null)
            return;
        try {
            ClipboardManager cm = m.getSystemService(ClipboardManager.class);
            ClipData clip = cm == null ? null : cm.getPrimaryClip();
            CharSequence raw = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
            if (raw != null && raw.toString().trim().length() >= 12 && raw.length() <= 512) {
                String val = raw.toString().trim();
                field.setText(val);
                field.setSelection(val.length());
                if (statusBadge != null) {
                    statusBadge.setText("✓ API-sleutel geplakt — tik op Koppelen!");
                    statusBadge.setTextColor(OK);
                }
                m.playSfx(SoundEngine.FAV_ON);
                m.toast("API-sleutel geplakt — druk op Koppelen ✓");
            } else {
                m.toast("Klembord bevat nog geen TorBox API-sleutel.");
            }
        } catch (Exception ignored) {
            m.toast("Klembord kon niet worden gelezen.");
        }
    }
}
