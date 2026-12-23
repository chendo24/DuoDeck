package nl.duodeck;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;

/** 100% on-device TorBox login via an in-app Chrome Custom Tab overlay, auto-polling and auto-return. */
final class TorBoxSetup {
    static final String SIGNUP_URL = "https://torbox.app/login";

    static String verifyUrl(String code) throws Exception {
        Net.require(code != null && code.matches("[0-9]{6}"), "Ongeldige koppelcode.");
        return "https://torbox.app/oauth/device?app=DuoDeck&code=" + code;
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

    static void open(Main m, Runnable onLinked) {
        int id = ++m.authGeneration;
        Sheets ui = m.sheets;
        float dp = ui.density;

        ScrollView scroller = new ScrollView(m);
        LinearLayout root = ui.line(true);
        root.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(10));
        scroller.addView(root, new ViewGroup.LayoutParams(-1, -2));

        TextView intro = ui.label(
                "Log eenmalig in bij TorBox om spellen op te slaan. De code wordt automatisch voor je ingevuld — je blijft gewoon in DuoDeck.",
                body, 14, soft);
        intro.setLineSpacing(dp * 2, 1f);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.bottomMargin = ui.dp(12);
        root.addView(intro, ip);

        // Simple 2-step card (no QR, no second device)
        LinearLayout steps = ui.line(true);
        steps.setBackground(ui.shape(surface, 14, border));
        steps.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        String[][] stepItems = {
            {"1", "Tik op \"Inloggen met TorBox\"", "Opent direct in DuoDeck met je code al ingevuld."},
            {"2", "Tik op \"Toestaan\"", "DuoDeck koppelt vanzelf en gaat direct verder!"}
        };
        for (int s = 0; s < stepItems.length; s++) {
            LinearLayout row = ui.line(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView num = ui.label(stepItems[s][0], black, 13, WHITE);
            num.setGravity(Gravity.CENTER);
            num.setBackground(ui.shape(s == 0 ? SEA : OK, 13, 0));
            row.addView(num, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
            LinearLayout copy = ui.line(true);
            copy.setPadding(ui.dp(11), 0, 0, 0);
            copy.addView(ui.label(stepItems[s][1], black, 14, ink), -1, -2);
            TextView sub = ui.label(stepItems[s][2], body, 12, soft);
            sub.setPadding(0, ui.dp(2), 0, 0);
            copy.addView(sub, -1, -2);
            row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            if (s == 0)
                rp.bottomMargin = ui.dp(10);
            steps.addView(row, rp);
        }
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.bottomMargin = ui.dp(12);
        root.addView(steps, sp);

        // Compact live status card
        FrameLayout card = new FrameLayout(m);
        card.setBackground(ui.shape(surface, 14, border));
        card.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.bottomMargin = ui.dp(10);
        root.addView(card, cp);

        // Subtle helper link to create a TorBox account inside the same Custom Tab
        TextView signup = ui.label("Nog geen TorBox-account? Gratis aanmaken ›", bold, 13, tint);
        signup.setGravity(Gravity.CENTER);
        signup.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(4));
        signup.setOnClickListener(v -> launchInApp(m, SIGNUP_URL));
        root.addView(signup, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog d = m.show(
                m.dialog("Inloggen bij TorBox")
                        .setView(scroller)
                        .setPositiveButton("Inloggen met TorBox", (x, i) -> {})
                        .setNeutralButton("Sleutel", (x, i) -> {})
                        .setNegativeButton("Terug", (x, i) -> x.cancel()),
                true);

        Button openBtn = d.getButton(-1);
        Button keyBtn = d.getButton(-3);
        if (openBtn != null)
            openBtn.setEnabled(false);

        final TextView[] statusRef = {null};
        final Runnable[] pollHolder = {null};
        final boolean[] polling = {false};

        if (keyBtn != null)
            keyBtn.setOnClickListener(v -> {
                m.authResume = null;
                d.dismiss();
                m.input("Persoonlijke TorBox-sleutel", "", "Plak je TorBox API-sleutel", true,
                        key -> m.connect(key, ++m.authGeneration, onLinked));
            });

        d.setOnDismissListener(x -> {
            if (m.authResume == pollHolder[0])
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

        Runnable[] startFetch = new Runnable[1];
        startFetch[0] = () -> {
            card.removeAllViews();
            if (openBtn != null)
                openBtn.setEnabled(false);
            LinearLayout loadBox = ui.line(false);
            loadBox.setGravity(Gravity.CENTER);
            loadBox.setMinimumHeight(ui.dp(56));
            ProgressBar pb = new ProgressBar(m);
            pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(tint));
            loadBox.addView(pb, ui.dp(24), ui.dp(24));
            TextView wait = ui.label("Verbinding met TorBox voorbereiden…", bold, 13, ink);
            wait.setPadding(ui.dp(10), 0, 0, 0);
            loadBox.addView(wait, -2, -2);
            card.addView(loadBox, new FrameLayout.LayoutParams(-1, -2));

            m.async(() -> {
                try {
                    JSONObject j = new Box(m.net, null).start();
                    String code = j.getString("code");
                    String url = verifyUrl(code);
                    String token = j.getString("device_code");
                    long interval = Math.max(5, j.optLong("interval", 5)) * 1000L;
                    long expires = SystemClock.elapsedRealtime()
                            + Math.min(1800, j.optLong("expires_in", 600)) * 1000L;
                    m.ui.post(() -> {
                        if (id != m.authGeneration || !d.isShowing())
                            return;
                        card.removeAllViews();

                        LinearLayout box = ui.line(true);
                        LinearLayout topRow = ui.line(false);
                        topRow.setGravity(Gravity.CENTER_VERTICAL);
                        TextView ready = ui.label("✓ Klaar om in te loggen", black, 14, OK);
                        topRow.addView(ready, new LinearLayout.LayoutParams(0, -2, 1));

                        String spaced = code.substring(0, 3) + " " + code.substring(3);
                        TextView codePill = ui.label("Code " + spaced + " · Kopieer", bold, 11, soft);
                        codePill.setBackground(ui.shape(button, 12, border));
                        codePill.setPadding(ui.dp(9), ui.dp(4), ui.dp(9), ui.dp(4));
                        codePill.setOnClickListener(v -> copyCode(m, code));
                        topRow.addView(codePill, -2, -2);
                        box.addView(topRow, -1, -2);

                        TextView status = ui.label("● Wachten op goedkeuring…", bold, 12, 0xff6d5bd0);
                        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(-1, -2);
                        stLp.topMargin = ui.dp(6);
                        box.addView(status, stLp);
                        statusRef[0] = status;

                        card.addView(box, new FrameLayout.LayoutParams(-1, -2));

                        if (openBtn != null) {
                            openBtn.setEnabled(true);
                            openBtn.setOnClickListener(v -> {
                                copyCode(m, code);
                                if (statusRef[0] != null) {
                                    statusRef[0].setText("● Inlogvenster geopend · Tik op Toestaan");
                                    statusRef[0].setTextColor(OK);
                                }
                                launchInApp(m, url);
                            });
                        }

                        Runnable[] loop = new Runnable[1];
                        Runnable pollNow = () -> {
                            if (id != m.authGeneration || !d.isShowing() || m.isFinishing()
                                    || m.isDestroyed() || polling[0])
                                return;
                            if (SystemClock.elapsedRealtime() >= expires) {
                                if (m.authResume == pollHolder[0])
                                    m.authResume = null;
                                d.dismiss();
                                m.toast("Inlogsessie verlopen. Probeer opnieuw.");
                                return;
                            }
                            polling[0] = true;
                            m.async(() -> {
                                try {
                                    String k = new Box(m.net, null).redeem(token);
                                    m.ui.post(() -> {
                                        polling[0] = false;
                                        if (id != m.authGeneration)
                                            return;
                                        if (k == null) {
                                            if (d.isShowing() && !m.isFinishing() && !m.isDestroyed()) {
                                                m.ui.removeCallbacks(loop[0]);
                                                m.ui.postDelayed(loop[0], interval);
                                            }
                                        } else {
                                            if (m.authResume == pollHolder[0])
                                                m.authResume = null;
                                            boolean background = !m.active;
                                            d.dismiss();
                                            if (background && !m.isFinishing() && !m.isDestroyed()) {
                                                try {
                                                    m.startActivity(new Intent(m, Main.class)
                                                            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP
                                                                    | Intent.FLAG_ACTIVITY_CLEAR_TOP));
                                                } catch (Exception ignored) {
                                                }
                                            }
                                            m.connect(k, ++m.authGeneration, onLinked);
                                        }
                                    });
                                } catch (Exception e) {
                                    m.ui.post(() -> {
                                        polling[0] = false;
                                        if (id == m.authGeneration) {
                                            if (m.authResume == pollHolder[0])
                                                m.authResume = null;
                                            d.dismiss();
                                            m.toast(Net.message(e));
                                        }
                                    });
                                }
                            });
                        };
                        pollHolder[0] = pollNow;
                        m.authResume = pollNow;
                        status.setOnClickListener(v -> pollNow.run());
                        loop[0] = () -> {
                            if (id != m.authGeneration || !d.isShowing() || m.isFinishing()
                                    || m.isDestroyed())
                                return;
                            pollNow.run();
                        };
                        m.ui.postDelayed(loop[0], interval);
                    });
                } catch (Exception e) {
                    m.ui.post(() -> {
                        if (id != m.authGeneration || !d.isShowing())
                            return;
                        card.removeAllViews();
                        LinearLayout err = ui.line(true);
                        err.setGravity(Gravity.CENTER);
                        TextView msg = ui.label(Net.message(e), body, 13, soft);
                        msg.setGravity(Gravity.CENTER);
                        err.addView(msg, -1, -2);
                        TextView retry = ui.label("Opnieuw proberen", black, 14, WHITE);
                        retry.setGravity(Gravity.CENTER);
                        retry.setMinHeight(ui.dp(48));
                        retry.setMinimumHeight(ui.dp(48));
                        retry.setBackground(ui.shape(SEA, 14, 0));
                        retry.setPadding(ui.dp(16), 0, ui.dp(16), 0);
                        retry.setOnClickListener(v -> startFetch[0].run());
                        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
                        rp.topMargin = ui.dp(10);
                        err.addView(retry, rp);
                        card.addView(err, new FrameLayout.LayoutParams(-1, -2));
                    });
                }
            });
        };
        startFetch[0].run();
    }

    private static void copyCode(Main m, String code) {
        try {
            ClipboardManager cm = m.getSystemService(ClipboardManager.class);
            if (cm != null)
                cm.setPrimaryClip(ClipData.newPlainText("TorBox koppelcode", code));
            m.toast("Code " + code + " gekopieerd");
        } catch (Exception ignored) {
        }
    }
}
