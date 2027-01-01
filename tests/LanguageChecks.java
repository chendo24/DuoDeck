package nl.duodeck;

import android.app.AlertDialog;
import android.content.*;
import android.os.*;
import android.view.*;
import android.graphics.Bitmap;
import java.io.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import android.widget.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.json.JSONObject;

/** Walk the production language picker and dialogs. No download, search or account is required. */
final class LanguageChecks {
    final Checks t;
    LanguageChecks(Checks tests) { t = tests; }

    private static String text(View v) {
        if (v instanceof TextView)
            return ((TextView) v).getText().toString();
        StringBuilder all = new StringBuilder();
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++)
                all.append(text(group.getChildAt(i))).append('\n');
        }
        return all.toString();
    }
    private static boolean here(Main m, String title) {
        return m.current != null && m.current.isShowing() && title.equals(m.currentTitle)
                && m.current.getListView() != null && m.current.getListView().getChildCount() != 0;
    }
    private void choose(Main m, int i) {
        t.runOnMainSync(() -> {
            ListView list = m.current.getListView();
            list.performItemClick(null, i, i);
        });
    }
    private String row(Main m, int position) {
        AtomicReference<String> result = new AtomicReference<>();
        t.runOnMainSync(() -> {
            ListView list = m.current.getListView();
            result.set(text(list.getAdapter().getView(position, null, list)));
        });
        return result.get();
    }
    /** Read actual application windows, so the emulator's floating display never hides the top one. */
    void capture(Main m, String label) throws Exception {
        if (!m.dual() || m.swapped || !"yes".equals(t.opts.getString("capture")))
            return;
        t.waitForIdleSync();
        SystemClock.sleep(650);
        for (String part : new String[]{"boven", "onder"}) {
            CountDownLatch ready = new CountDownLatch(1);
            AtomicInteger result = new AtomicInteger(-1);
            AtomicReference<Bitmap> pixels = new AtomicReference<>();
            t.runOnMainSync(() -> {
                Window window = "boven".equals(part) ? m.getWindow() : m.presentation.getWindow();
                View view = window.getDecorView();
                Bitmap b = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
                pixels.set(b);
                PixelCopy.request(window, b, status -> {
                    result.set(status);
                    ready.countDown();
                }, new Handler(Looper.getMainLooper()));
            });
            if (!ready.await(5, TimeUnit.SECONDS) || result.get() != PixelCopy.SUCCESS)
                throw new AssertionError("PixelCopy " + label + " " + part + " " + result.get());
            File file = new File(m.getExternalFilesDir(null), label + "-" + part + ".png");
            Bitmap b = pixels.get();
            try (OutputStream out = new FileOutputStream(file)) {
                if (!b.compress(Bitmap.CompressFormat.PNG, 100, out))
                    throw new AssertionError("Window recording failed");
                t.log.append("\nWINDOW ").append(label).append(" ").append(part).append(" ")
                        .append(b.getWidth()).append("x").append(b.getHeight());
            } finally {
                b.recycle();
            }
        }
    }
    private void submenu(Main m, int index, String title, String... words) {
        choose(m, index);
        t.awaitUi(() -> m.currentTitle != null && m.currentTitle.startsWith(title)
                && here(m, m.currentTitle), "settings submenu " + title);
        int n = m.current.getListView().getCount();
        StringBuilder all = new StringBuilder();
        for (int j = 0; j < n; j++)
            all.append(row(m, j)).append('\n');
        for (String word : words)
            t.ok(all.indexOf(word) >= 0, "English setting " + word);
        t.runOnMainSync(m::back);
        t.awaitUi(() -> here(m, "Instellingen"), "back from " + title);
    }

    private void englishSettings(Main m) {
        submenu(m, 0, "Downloads & bronnen", "Wi-Fi only", "Region preference", "Test sources", "Internet Archive");
        submenu(m, 2, "Opslag en uitpakken", "Root folder", "Visible platforms", "System folders", "Backup & restore",
                m.prefs.contains(RomRoot.ROOT_KEY) ? "first download" : "Set up ROM folder");
        submenu(m, 3, "Beeld en bediening", "Sound & music", "Button layout", "Theme", "Controls");
        submenu(m, 4, "Updates", "Check for updates", "Update manually", "GitHub");
        // No key, clipboard, browser, connection attempt or automatic confirmation.
        choose(m, 1);
        t.awaitUi(() -> "Inloggen bij TorBox".equals(m.currentTitle) && m.current != null
                && m.current.getButton(-1) != null, "account form");
        t.runOnMainSync(() -> {
            t.ok("Connect".contentEquals(m.current.getButton(-1).getText())
                    && "Back".contentEquals(m.current.getButton(-2).getText()), "English account dialog actions");
            m.back();
        });
        t.awaitUi(() -> here(m, "Instellingen"), "back from account form");
    }

    private void check(Context c, Main m, int i) throws Exception {
        String tag = T.CODES[i];
        choose(m, 5);
        t.awaitUi(() -> here(m, "Taal"), "language picker " + tag);
        t.ok(m.current.getListView().getCount() == T.CODES.length && row(m, i).contains(T.NAMES[i]),
                tag + " native name, same list of languages");
        if (i == 1)
            capture(m, "Taal");
        final long start = SystemClock.elapsedRealtime();
        choose(m, i);
        t.awaitUi(() -> here(m, "Instellingen") && tag.equals(T.code()), "returned to settings " + tag);
        t.log.append("\nLANG ").append(tag).append(" ms=").append(SystemClock.elapsedRealtime() - start);
        t.ok(tag.equals(m.prefs.getString(T.KEY, "nl")) && tag.equals(T.locale().toLanguageTag())
                && T.name().equals(T.NAMES[i]), tag + " persisted selection");
        String label = T.ui("Taal");
        for (String phrase : Arrays.asList("Downloadroute", DownloadMethod.label(DownloadMethod.STRICT),
                DownloadMethod.BLOCKED, SourceHealth.TITLE, "Favorieten controleren", StorageBudget.SHARED,
                "Algemene spelhoes", "Wachtrij opslaan mislukt", "ROM-map instellen", "Systeem toewijzen",
                    "Nieuwe ROM-map maken", "Bestaande ROM-map kiezen", "Ontbrekende systeemmappen maken"))
            t.ok(!T.ui(phrase).isEmpty() && (i == 0 || !T.ui(phrase).equals(phrase)),
                    tag + " translated download setting: " + phrase);
        t.ok(T.ui("Downloadroute   ·   Alleen via TorBox").contains(T.ui("Alleen via TorBox"))
                && T.ui(DownloadMethod.BLOCKED).contains("TorBox"), tag + " full download-route row");
        t.ok((i == 0) == T.ui(Systems.AUTO_FOLDERS).equals(Systems.AUTO_FOLDERS)
                && T.ui(Systems.AUTO_FOLDERS).contains("DuoShop"), tag + " automatic system folder help");
        t.ok(!label.isEmpty() && (i == 0 || !label.equals("Taal")) && row(m, 5).contains(label)
                && row(m, 5).contains(T.name()) && row(m, 2).contains(T.ui("Opslag en uitpakken")),
                tag + " translated settings, storage and active language");
        t.ok(T.ui("60 van 2402").equals("60 " + T.ui("van") + " 2402")
                && T.ui("60 titels · 4 lijsten").equals("60 " + T.ui("titels") + " · 4 " + T.ui("lijsten")),
                tag + " counts and punctuation");
        AtomicReference<String> clipped = new AtomicReference<>("");
        t.runOnMainSync(() -> {
            for (String name : m.primary.names) {
                String labelText = Plank.dockLabel(name, 49, 9.7f);
                if (Scene.breed(labelText, 8.5f, Scene.black) > 52f * 1.25f)
                    clipped.set(name + " / " + labelText);
            }
        });
        t.ok(clipped.get().isEmpty(), tag + " six phone dock labels fit at 336 dp: " + clipped.get());
        String file = "Spel van de Sterren (NL) (Update).nsp";
        String path = " › ROMs › Updates en DLC's › switch › Spel van de Sterren › Updates";
        String relative = path.substring(path.indexOf(Addons.ROOT_ADDONS_DIR));
        t.ok(T.ui(relative).equals(relative) && file.equals(T.ui(file)) && T.ui("Interne opslag" + path).equals(T.ui("Interne opslag") + path)
                && T.ui("https://example.invalid/van?t=Taal").equals("https://example.invalid/van?t=Taal"),
                tag + " paths, filenames and URLs untouched");
        String actualGame = "Spel van de Sterren · Extra";
        t.ok(T.ui("Update opgeslagen ✓ · " + actualGame).equals(T.ui("Update opgeslagen ✓") + " · " + actualGame)
                && T.ui("DLC opgeslagen ✓ · " + actualGame).endsWith(" · " + actualGame)
                && T.ui("Opgeslagen ✓  ·  " + file).endsWith("  ·  " + file),
                tag + " saved confirmation preserves original game and file names");
        String help = Schrift.help("A   Openen / kiezen     B   Terug\n"
                + "Y   Zoeken (winkel) · Foto's (spel)     X   Favoriet\n"
                + "Start   Instellingen     Select   Downloads");
        t.ok(help.contains("Y   " + T.ui("Zoeken (winkel) · Foto's (spel)") + "     X   " + T.ui("Favoriet"))
                && help.contains("Start   " + T.ui("Instellingen") + "     Select   " + T.ui("Downloads"))
                && T.ui("Taal\nhttps://example.invalid/Taal\n\nTerug").equals(T.ui("Taal")
                        + "\nhttps://example.invalid/Taal\n\n" + T.ui("Terug")), tag + " controller labels and dialog lines");
        if (i == 1) {
            capture(m, "Settings");
            englishSettings(m);
            t.ok("Extracting  42 %".equals(T.phase("Uitpakken  42 %")) && "Saving".equals(T.phase("Opslaan"))
                    && "Save".equals(T.ui("Opslaan")), "English phase and command are distinct");
            boolean pad = m.controls.pad;
            t.runOnMainSync(() -> {
                m.controls.pad = true;
                m.controls();
            });
            t.waitForIdleSync();
            t.awaitUi(() -> "Bediening".equals(m.currentTitle) && m.current != null && m.current.isShowing(),
                    "controller help in English");
            AtomicReference<String> instructions = new AtomicReference<>();
            t.runOnMainSync(() -> {
                instructions.set(text(m.current.findViewById(android.R.id.message)));
                m.controls.pad = pad;
                m.back();
            });
            t.ok(instructions.get().contains("A   Open / Select     B   Back")
                    && instructions.get().contains("L1 / R1   System · Screenshot     L2 / R2   Page")
                    && instructions.get().contains("L3   Filter / Sort     R3   Menu")
                    && instructions.get().contains("Search (store) · Screenshots (game)")
                    && instructions.get().contains("Tap a game to open its store page."), "English controls: " + instructions.get());
            t.awaitUi(() -> here(m, "Instellingen"), "back from controller help");
            t.ok("Downloads & sources".equals(T.ui("Downloads & bronnen"))
                    && T.ui("In de wachtrij").equals("Queued")
                    && T.ui("Bibliotheek   ›   Spel bekijken in winkel").equals("Library   ›   View game in store")
                    && T.ui("Update opgeslagen ✓").startsWith("Update saved")
                    && T.ui("Downloaden 42 %").equals("Downloading 42 %")
                    && T.ui("Optioneel GitHub-token instellen").startsWith("Set up ")
                    && T.ui("Optioneel GitHub-token wijzigen").startsWith("Change "), "English breadcrumbs and phases");
            SharedPreferences p = c.getSharedPreferences("languageCheck", 0);
            try {
                p.edit().putString(T.KEY, tag).commit();
                JSONObject data = Backup.buildJson(c, p, new HashSet<>());
                p.edit().clear().commit();
                Backup.apply(p, new HashSet<>(), Backup.parse(data.toString()));
                t.ok(p.getString(T.KEY, "").equals(tag), "language backup round trip");
                data.getJSONObject("preferences").put(T.KEY, "../en");
                Backup.apply(p, new HashSet<>(), Backup.parse(data.toString()));
                t.ok(p.getString(T.KEY, "").equals(tag), "unknown tag cannot change language on import");
            } finally {
                p.edit().clear().commit();
            }
        }
        AtomicBoolean clicked = new AtomicBoolean();
        t.runOnMainSync(() -> m.confirm("Spel verwijderen?", "Spel verwijderen uit map", "Verwijderen",
                () -> clicked.set(true)));
        t.waitForIdleSync();
        t.awaitUi(() -> m.current != null && m.current.getButton(-1) != null
                && (!m.dual() || m.swapped || m.second.getChildAt(0) instanceof Remote), "confirmation " + tag);
        AtomicBoolean safe = new AtomicBoolean(), translated = new AtomicBoolean();
        t.runOnMainSync(() -> {
            AlertDialog dialog = m.current;
            Button del = dialog.getButton(-1);
            translated.set("Verwijderen".equals(T.action(del)) && T.ui("Verwijderen").contentEquals(del.getText()));
            if (m.dual() && !m.swapped) {
                Remote r = (Remote) m.second.getChildAt(0);
                safe.set(r.buttonFocus >= 0 && r.buttonFocus < r.actionOrder.size() && r.actionOrder.get(r.buttonFocus) != del);
            } else {
                safe.set(dialog.getButton(-2) != null && !del.hasFocus());
            }
        });
        t.ok(translated.get(), tag + " translated delete label keeps action identity");
        t.ok(safe.get(), tag + " destructive action is not the default");
        t.runOnMainSync(m::back);
        t.awaitUi(() -> here(m, "Instellingen"), "back from confirmation " + tag);
        t.ok(!clicked.get(), tag + " back never confirms a deletion");
    }

    void run(Context c, String mode) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        if (!Build.MODEL.contains("SDK") || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId"))
            throw new AssertionError("isolated emulator only");
        t.ok(new HashSet<>(Arrays.asList(T.CODES)).size() == 22 && T.CODES.length == T.NAMES.length
                && T.index(null) == -1 && T.index("../../en") == -1 && !T.load(c, -1) && !T.load(c, T.CODES.length),
                "only 22 distinct, built-in languages");
        if (mode.startsWith("set-")) {
            int index = T.index(mode.substring(4));
            t.ok(index >= 0 && T.load(c, index) && p.edit().putString(T.KEY, T.CODES[index]).commit(), "test language");
            return;
        }
        SharedPreferences.Editor start = p.edit(), restore = p.edit();
        List<String> keys = new ArrayList<>(Arrays.asList("introDone", "followRoot", "catalogues", "sfx", "bgm", "swap"));
        for (RomSources.Spec spec : RomSources.SPECS)
            keys.add("on." + RomSources.id(spec.type));
        for (String key : keys) {
            if (p.contains(key)) restore.putBoolean(key, p.getBoolean(key, false));
            else restore.remove(key);
            start.putBoolean(key, key.equals("introDone")
                    || key.equals("swap") && "yes".equals(t.opts.getString("swap")));
        }
        restore.putString(T.KEY, p.getString(T.KEY, null));
        String oldMap = p.getString("map.GB", "");
        Set<String> stars = new HashSet<>(p.getStringSet("stars", Collections.emptySet()));
        Main[] activity = {null};
        try {
            start.putString(T.KEY, "nl").commit();
            Main m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            activity[0] = m;
            t.awaitUi(() -> m.started && m.current == null && m.pending == 0, "test shelf");
            t.runOnMainSync(m::settings);
            t.awaitUi(() -> here(m, "Instellingen"), "settings");
            if ("yes".equals(t.opts.getString("dual")))
                t.ok(m.dual() && m.swapped == "yes".equals(t.opts.getString("swap")), "two displays with requested roles");
            for (int i = 0; i < ("all".equals(mode) ? T.CODES.length : 2); i++)
                check(c, m, i);
            check(c, m, 0);
            t.ok(oldMap.equals(p.getString("map.GB", "")) && stars.equals(p.getStringSet("stars", Collections.emptySet()))
                    && !m.hasActiveDownload(), "no favorite, map or download side effects");
        } finally {
            if (activity[0] != null)
                t.runOnMainSync(activity[0]::finish);
            t.waitForIdleSync();
            restore.commit();
            T.init(c, p);
        }
    }
}
