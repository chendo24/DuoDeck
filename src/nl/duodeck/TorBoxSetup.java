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
        return "https://torbox.app/oauth/device?app=DuoDeck&code=" + code;
    }

    static Intent inAppIntent(String url, boolean dark) throws Exception {
        Net.require(url != null && (url.startsWith("https://torbox.app/")
                        || url.startsWith("https://real-debrid.com/")
                        || url.startsWith("https://alldebrid.com/")),
                "Onveilig account-adres.");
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

    /** Frictionless 1-screen API-key linker for Real-Debrid or AllDebrid (mirrors TorBox 1-tap experience). */
    static void openDebrid(Main m, String serviceName, String settingsUrl, String vaultKey,
            int brandColor, Runnable onLinked) {
        int id = ++m.authGeneration;
        Sheets ui = m.sheets;
        float dp = ui.density;
        boolean isRd = Vault.REAL_DEBRID.equals(vaultKey);

        ScrollView scroller = new ScrollView(m);
        LinearLayout root = ui.line(true);
        root.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(10));
        scroller.addView(root, new ViewGroup.LayoutParams(-1, -2));

        TextView intro = ui.label(
                "Koppel " + serviceName + " met één klik via je API-sleutel — DuoShop vult hem automatisch in.",
                body, 14, soft);
        intro.setLineSpacing(dp * 2, 1f);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.bottomMargin = ui.dp(12);
        root.addView(intro, ip);

        LinearLayout steps = ui.line(true);
        steps.setBackground(ui.shape(surface, 14, border));
        steps.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        TextView openBtn = ui.label(serviceName + " sleutelpagina openen  ›", black, 14, WHITE);
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setMinHeight(ui.dp(48));
        openBtn.setMinimumHeight(ui.dp(48));
        openBtn.setBackground(ui.shape(brandColor, 14, 0));
        openBtn.setSoundEffectsEnabled(false);
        Motion.pressable(openBtn, .96f);
        steps.addView(openBtn, new LinearLayout.LayoutParams(-1, ui.dp(48)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.bottomMargin = ui.dp(12);
        root.addView(steps, sp);

        EditText field = new EditText(m);
        field.setTag("input");
        field.setHint("Plak hier je " + serviceName + " API-sleutel");
        field.setSingleLine(true);
        field.setSaveEnabled(false);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ui.styleInput(field);

        TextView pasteBtn = ui.label("Plakken", black, 14, WHITE);
        pasteBtn.setGravity(Gravity.CENTER);
        pasteBtn.setBackground(ui.shape(SEA, 14, 0));
        pasteBtn.setPadding(ui.dp(16), 0, ui.dp(16), 0);
        pasteBtn.setMinHeight(ui.dp(48));
        pasteBtn.setMinimumHeight(ui.dp(48));
        pasteBtn.setSoundEffectsEnabled(false);
        Motion.pressable(pasteBtn, .95f);

        LinearLayout fieldRow = ui.line(false);
        fieldRow.addView(field, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
        pp.leftMargin = ui.dp(8);
        fieldRow.addView(pasteBtn, pp);
        root.addView(fieldRow, -1, -2);

        TextView statusBadge = ui.label("Kopieer je sleutel op " + serviceName + " en keer terug.", bold, 13, soft);
        statusBadge.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
        root.addView(statusBadge, -1, -2);

        AlertDialog d = m.show(m.dialog("Koppel " + serviceName)
                .setView(scroller)
                .setPositiveButton("Koppelen", null), true);

        Runnable submit = () -> {
            String key = field.getText().toString().trim();
            if (key.isEmpty()) {
                String clip = readClipboardKey(m);
                if (!clip.isEmpty()) key = clip;
                else {
                    m.toast("Plak eerst je " + serviceName + " API-sleutel.");
                    return;
                }
            }
            String finalKey = key;
            field.setText("");
            m.authResume = null;
            d.dismiss();
            m.doWork(serviceName + " controleren…", "Account en geldigheid worden opgehaald", () -> {
                if (isRd) {
                    RealDebrid.Account acc = new RealDebrid(m.net, finalKey).verify();
                    m.vault.put(vaultKey, finalKey);
                    return acc.username + " · " + acc.statusText();
                } else {
                    AllDebrid.Account acc = new AllDebrid(m.net, finalKey).verify();
                    m.vault.put(vaultKey, finalKey);
                    return acc.username + " · " + acc.statusText();
                }
            }, info -> {
                m.playSfx(SoundEngine.FAV_ON);
                m.toast(serviceName + " gekoppeld ✓ (" + info + ")");
                if (onLinked != null) onLinked.run();
                else m.cloudAccountsMenu();
            });
        };
        Button connectBtn = d.getButton(-1);
        if (connectBtn != null)
            connectBtn.setOnClickListener(v -> submit.run());
        pasteBtn.setOnClickListener(v -> {
            String clip = readClipboardKey(m);
            if (!clip.isEmpty()) {
                field.setText(clip);
                field.setSelection(clip.length());
                statusBadge.setText("✓ Sleutel geplakt — tik op Koppelen!");
                statusBadge.setTextColor(OK);
                m.playSfx(SoundEngine.OPEN);
            } else {
                m.toast("Klembord bevat nog geen geldige API-sleutel.");
            }
        });
        openBtn.setOnClickListener(v -> {
            statusBadge.setText("Kopieer je API-sleutel op " + serviceName + " en keer terug…");
            statusBadge.setTextColor(brandColor);
            launchInApp(m, settingsUrl);
        });
        Runnable checkClip = () -> {
            if (id != m.authGeneration || !d.isShowing()) return;
            String clip = readClipboardKey(m);
            if (!clip.isEmpty() && field.getText().toString().trim().isEmpty()) {
                field.setText(clip);
                field.setSelection(clip.length());
                statusBadge.setText("✓ API-sleutel automatisch ingevuld — tik op Koppelen!");
                statusBadge.setTextColor(OK);
                m.playSfx(SoundEngine.FAV_ON);
            }
        };
        m.authResume = checkClip;
        field.post(checkClip);
        d.setOnDismissListener(x -> {
            field.setText("");
            if (m.authResume == checkClip) m.authResume = null;
            if (m.current == d) {
                m.current = null;
                m.primary.refresh();
                if (m.second != null) m.second.refresh();
            }
            if (id == m.authGeneration) m.authGeneration++;
        });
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
        openSettings.setGravity(Gravity.CENTER);
        openSettings.setMinHeight(ui.dp(48));
        openSettings.setMinimumHeight(ui.dp(48));
        openSettings.setBackground(ui.shape(0xff6d5bd0, 14, 0));
        openSettings.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        Motion.pressable(openSettings, .96f);
        steps.addView(openSettings, new LinearLayout.LayoutParams(-1, ui.dp(48)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.bottomMargin = ui.dp(12);
        root.addView(steps, sp);

        // Live status badge (lights up green when key is detected from clipboard)
        TextView statusBadge = ui.label("Plak hieronder je API-sleutel:", bold, 13, ink);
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
        pasteBtn.setGravity(Gravity.CENTER);
        pasteBtn.setMinHeight(ui.dp(48));
        pasteBtn.setMinimumHeight(ui.dp(48));
        pasteBtn.setBackground(ui.shape(SEA, 14, 0));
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
        signup.setGravity(Gravity.CENTER);
        signup.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(4));
        signup.setOnClickListener(v -> launchInApp(m, SIGNUP_URL));
        root.addView(signup, new LinearLayout.LayoutParams(-1, -2));
        Motion.noFocusHighlight(scroller);

        AlertDialog d = m.show(
                m.dialog("Inloggen bij TorBox")
                        .setView(scroller)
                        .setPositiveButton("Koppelen", (x, i) -> {})
                        .setNegativeButton("Terug", (x, i) -> x.cancel()),
                true);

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
            d.dismiss();
            m.connect(key, ++m.authGeneration, onLinked);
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

        pasteBtn.setOnClickListener(v -> {
            try {
                ClipboardManager cm = m.getSystemService(ClipboardManager.class);
                ClipData clip = cm == null ? null : cm.getPrimaryClip();
                CharSequence raw = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
                if (raw != null && raw.toString().trim().length() >= 12 && raw.length() <= 512) {
                    String val = raw.toString().trim();
                    field.setText(val);
                    field.setSelection(val.length());
                    statusBadge.setText("✓ API-sleutel geplakt — tik op Koppelen!");
                    statusBadge.setTextColor(OK);
                    m.playSfx(SoundEngine.OPEN);
                } else {
                    m.toast("Klembord bevat nog geen TorBox API-sleutel.");
                }
            } catch (Exception ignored) {
                m.toast("Klembord kon niet worden gelezen.");
            }
        });

        openSettings.setOnClickListener(v -> {
            statusBadge.setText("Tik bij TorBox op \"Copy API Key\" en keer terug naar DuoShop…");
            statusBadge.setTextColor(0xff6d5bd0);
            launchInApp(m, SETTINGS_URL);
        });

        m.authResume = checkClipboard;
        field.post(checkClipboard);

        d.setOnDismissListener(x -> {
            field.setText("");
            if (m.authResume == checkClipboard)
                m.authResume = null;
            if (m.current == d) {
                m.current = null;
                m.primary.refresh();
                if (m.second != null)
                    m.second.refresh();
            }
            if (id == m.authGeneration)
                m.authGeneration++;
        });
    }
}
