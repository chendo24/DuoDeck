package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class Main extends Activity implements DisplayManager.DisplayListener {
    static Main live;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newFixedThreadPool(5);
    Net net = new Net(Net.HTTPS);
    SharedPreferences prefs;
    Vault vault;
    DisplayManager dm;
    DeckView primary, second;
    Presentation presentation;
    Panel panel;
    int screen = -1, blocked = -1, focus = -1, index;
    boolean swapped, active, started;
    AlertDialog current;
    String currentTitle = "";
    Game currentGame;
    List<Game> versions;
    int option;
    Sheets sheets;
    static final ExecutorService catalogIO = Executors.newSingleThreadExecutor();
    final Map<String, Offline> copies = new HashMap<>();
    final Map<String, Long> updated = new HashMap<>();
    final List<Source> sources = new ArrayList<>();
    final Map<String, List<Game>> feeds = new LinkedHashMap<>();
    final Map<String, String> errors = new LinkedHashMap<>();
    List<Group> rows = new ArrayList<>();
    List<String> filters = new ArrayList<>();
    String query = "", filter = "Alles";
    Set<String> stars;
    int generation, pending, authGeneration;
    String restore = "";
    String folderSystem;
    Runnable afterFolder;
    Job job;
    Set<String> local = new HashSet<>();
    Runnable afterNotifications;
    void refreshLocal() {
        Context app = getApplicationContext();
        Transfer.io.execute(() -> {
            Transfer.recover(app);
            Set<String> saved = Transfer.local(app);
            ui.post(() -> {
                if (live == this) {
                    local = saved;
                    status();
                }
            });
        });
    }
    void notificationOption(Runnable begin) {
        if (Build.VERSION.SDK_INT >= 34 && !prefs.getBoolean("asked", false)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) {
            afterNotifications = begin;
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 45);
        } else
            begin.run();
    }
    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] grants) {
        super.onRequestPermissionsResult(code, names, grants);
        if (code == 45 && afterNotifications != null) {
            Runnable start = afterNotifications;
            afterNotifications = null;
            start.run();
        }
    }
    String notice = "";
    int noticeId;

    static void fullscreen(Window w) {
        w.setDecorFitsSystemWindows(false);
        WindowInsetsController c = w.getInsetsController();
        if (c != null) {
            c.hide(WindowInsets.Type.systemBars());
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }
    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        File[] obsolete = getCacheDir().listFiles((dir, n) -> n.matches("update-[0-9-]+[.]apk"));
        if (obsolete != null)
            for (File f : obsolete)
                if (System.currentTimeMillis() - f.lastModified() > 3600000)
                    f.delete();
        Intent incoming = getIntent();
        boolean view = Intent.ACTION_VIEW.equals(incoming.getAction());
        if (view && !Plus.accepts(incoming)) {
            finish();
            return;
        }
        live = this;
        prefs = getSharedPreferences("deck", 0);
        Systems.init(this);
        net.prefs = prefs;
        vault = new Vault(this);
        applyTheme();
        dm = getSystemService(DisplayManager.class);
        swapped = prefs.getBoolean("swap", false);
        stars = new HashSet<>(prefs.getStringSet("stars", Collections.emptySet()));
        filter = prefs.getString("filter", "Alles");
        query = prefs.getString("query", "");
        restore = prefs.getString("last", "");
        folderSystem = prefs.getString("picker", null);
        try {
            Plus.init(this);
        } catch (Exception e) {
            toast("Homebrew Plus kon niet worden geopend.");
        }
        try {
            JSONArray a = new JSONArray(prefs.getString("sources", "[]"));
            for (int i = 0; i < a.length(); i++) sources.add(new Source(a.getJSONObject(i)));
        } catch (Exception e) {
            toast(message(e));
        }
        Scene.load(this);
        sheets = new Sheets(this);
        primary = new DeckView(this, this, false);
        setContentView(primary);
        fullscreen(getWindow());
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        if (prefs.contains("jobId") && vault.has(Vault.ACCOUNT))
            job = new Job();
        reload(true);
        if (view && (incoming.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) {
            setIntent(new Intent(this, Main.class));
            primary.post(this::plus);
        } else if (sources.isEmpty() && !libraryEnabled())
            primary.post(this::welcome);
    }
    @Override
    protected void onNewIntent(Intent incoming) {
        super.onNewIntent(incoming);
        if (!Plus.accepts(incoming))
            return;
        if (current != null && current.isShowing() && current != greeting) {
            toast("Sluit het venster en open de pakketlink opnieuw.");
            return;
        }
        plus();
    }
    AlertDialog greeting;
    void plus() {
        try {
            preview(Plus.bundle());
        } catch (Exception e) {
            toast(message(e));
        }
    }
    @Override
    public void onStart() {
        super.onStart();
        started = true;
        dm.registerDisplayListener(this, ui);
        sync();
    }
    @Override
    public void onResume() {
        super.onResume();
        active = true;
        refreshLocal();
        blocked = -1;
        sync();
        if (job != null)
            job.resume();
    }
    @Override
    public void onPause() {
        active = false;
        super.onPause();
    }
    @Override
    public void onStop() {
        started = false;
        dm.unregisterDisplayListener(this);
        disconnect();
        super.onStop();
    }
    @Override
    public void onDestroy() {
        if (live == this)
            live = null;
        generation++;
        authGeneration++;
        if (current != null)
            current.dismiss();
        disconnect();
        ui.removeCallbacksAndMessages(null);
        pool.shutdownNow();
        super.onDestroy();
    }
    @Override
    public void onWindowFocusChanged(boolean b) {
        super.onWindowFocusChanged(b);
        if (b)
            fullscreen(getWindow());
    }
    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        applyTheme();
        ui.post(this::sync);
    }
    public void onDisplayAdded(int id) {
        blocked = -1;
        ui.post(this::sync);
    }
    public void onDisplayRemoved(int id) {
        if (id == screen)
            disconnect();
        ui.post(this::sync);
    }
    public void onDisplayChanged(int id) {
        ui.post(this::sync);
    }
    boolean dual() {
        return second != null;
    }
    void disconnect() {
        screen = -1;
        second = null;
        if (presentation != null) {
            Presentation old = presentation;
            presentation = null;
            old.dismiss();
        }
        if (panel != null) {
            Panel old = panel;
            panel = null;
            old.finishAndRemoveTask();
        }
        if (primary != null)
            primary.rebuild();
    }
    void attach(Panel p) {
        if (p.target != screen)
            return;
        panel = p;
        second = p.deck;
        primary.rebuild();
        second.rebuild();
    }
    void detach(Panel p) {
        if (p == panel) {
            blocked = screen;
            panel = null;
            disconnect();
        }
    }
    void sync() {
        if (!started || isDestroyed())
            return;
        int local = getDisplay().getDisplayId(), preferred = prefs.getInt("display", -1);
        Display target = null;
        for (Display d : dm.getDisplays()) {
            int id = d.getDisplayId();
            if (id == local || !d.isValid() || d.getState() != Display.STATE_ON || preferred == -2)
                continue;
            if (id == preferred) {
                target = d;
                break;
            }
            if ((d.getFlags() & Display.FLAG_PRIVATE) != 0)
                continue;
            if (target == null || id == 2)
                target = d;
        }
        if (target == null || target.getDisplayId() == blocked) {
            if (screen != -1)
                disconnect();
            return;
        }
        if (screen == target.getDisplayId())
            return;
        disconnect();
        screen = target.getDisplayId();
        int id = screen;
        try {
            Presentation p = new Presentation(this, target, android.R.style.Theme_Material_NoActionBar) {
                @Override
                public boolean dispatchKeyEvent(KeyEvent e) {
                    return key(e) || super.dispatchKeyEvent(e);
                }
                @Override
                public void onBackPressed() {
                    back();
                }
            };
            DeckView other = new DeckView(p.getContext(), this, true);
            p.setContentView(other);
            p.setOnDismissListener(d -> {
                if (presentation == p) {
                    presentation = null;
                    disconnect();
                    ui.postDelayed(this::sync, 400);
                }
            });
            p.show();
            fullscreen(p.getWindow());
            presentation = p;
            second = other;
            if (Build.VERSION.SDK_INT >= 33)
                p.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
            primary.rebuild();
            other.rebuild();
        } catch (RuntimeException e) {
            if (presentation != null) {
                presentation.dismiss();
                presentation = null;
            }
            second = null;
            try {
                Intent i =
                        new Intent(this, Panel.class)
                                .putExtra("screen", id)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
                startActivity(i, ActivityOptions.makeBasic().setLaunchDisplayId(id).toBundle());
                ui.postDelayed(() -> {
                    if (screen == id && second == null) {
                        blocked = id;
                        disconnect();
                        toast("Gebruik één scherm of activeer het tweede in Android.");
                    }
                }, 2200);
            } catch (RuntimeException denied) {
                blocked = id;
                disconnect();
                toast("Android laat alleen één scherm toe.");
            }
        }
    }
    void screens() {
        ArrayList<String> labels = new ArrayList<>(
                Arrays.asList("Automatisch detecteren", "Eén scherm", "Boven en onder wisselen"));
        ArrayList<Integer> ids = new ArrayList<>();
        for (Display d : dm.getDisplays())
            if (d.getDisplayId() != getDisplay().getDisplayId()) {
                ids.add(d.getDisplayId());
                labels.add("Gebruik " + d.getName() + "  ·  " + d.getDisplayId());
            }
        menu("Schermen  ·  " + (dual() ? "gekoppeld" : "enkel"), labels, i -> {
            if (i == 2) {
                swapped = !swapped;
                prefs.edit().putBoolean("swap", swapped).apply();
                primary.rebuild();
                if (dual())
                    second.rebuild();
            } else {
                prefs.edit().putInt("display", i == 0 ? -1 : i == 1 ? -2 : ids.get(i - 3)).apply();
                blocked = -1;
                disconnect();
                sync();
            }
            if (!dual())
                toast("Activeer zo nodig het tweede scherm via de Retroid-snelinstellingen.");
        });
    }

    interface Choose {
        void at(int i);
    }
    interface Receive<T> {
        void got(T value) throws Exception;
    }
    void async(Runnable work) {
        if (!pool.isShutdown())
            pool.submit(work);
    }
    <T> void doWork(Callable<T> work, Receive<T> done) {
        async(() -> {
            try {
                T result = work.call();
                ui.post(() -> {
                    if (live == this)
                        try {
                            done.got(result);
                        } catch (Exception e) {
                            toast(message(e));
                        }
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (live == this)
                        toast(message(e));
                });
            }
        });
    }
    void toast(String msg) {
        notice = msg;
        int n = ++noticeId;
        if (primary != null)
            status();
        ui.postDelayed(() -> {
            if (n == noticeId) {
                notice = "";
                status();
            }
        }, 4500);
    }
    AlertDialog show(AlertDialog.Builder b, boolean secure) {
        if (current != null)
            current.dismiss();
        AlertDialog d = b.create();
        current = d;
        currentTitle = sheets.title;
        currentGame = sheets.game;
        versions = null;
        option = 0;
        if (secure)
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.setOnDismissListener(x -> {
            if (current == d) {
                current = null;
                primary.refresh();
                if (second != null)
                    second.refresh();
            }
        });
        d.setOnKeyListener((dlg, code, event) -> {
            if (code == KeyEvent.KEYCODE_BUTTON_A && event.getRepeatCount() > 0)
                return true;
            if (code == KeyEvent.KEYCODE_BUTTON_B) {
                if (event.getAction() == KeyEvent.ACTION_DOWN)
                    dlg.cancel();
                return true;
            }
            return false;
        });
        d.show();
        sheets.style(d);
        primary.refresh();
        if (second != null)
            second.refresh();
        return d;
    }
    AlertDialog.Builder dialog(String title) {
        return sheets.builder(title, null);
    }
    void menu(String title, List<String> items, Choose action) {
        show(dialog(title).setAdapter(sheets.rows(items, false), (d, i) -> action.at(i)), false);
    }
    void confirm(String title, String detail, String ok, Runnable action) {
        AlertDialog.Builder b =
                dialog(title).setMessage(detail).setPositiveButton(ok, (d, i) -> action.run());
        if (ok.equals("Sluiten"))
            b.setNegativeButton(null, null);
        show(b, false);
    }
    EditText editor;
    void input(String title, String initial, String hint, boolean secret, Receive<String> done) {
        EditText edit = new EditText(this);
        editor = secret ? null : edit;
        edit.setSingleLine();
        edit.setHint(hint);
        edit.setText(initial);
        edit.setSelection(initial.length());
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_TEXT_VARIATION_URI));
        edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        edit.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        edit.setSaveEnabled(false);
        sheets.styleInput(edit);
        FrameLayout wrap = new FrameLayout(this);
        int margin = (int) (getResources().getDisplayMetrics().density * 20);
        wrap.setPadding(margin, 0, margin, 0);
        wrap.addView(edit, -1, -2);
        String button = title.startsWith("Zoek") ? "Zoeken"
                : title.startsWith("Plak")       ? "Controleren"
                                                 : "Verder";
        AlertDialog d = show(dialog(title).setView(wrap).setPositiveButton(button, (x, i) -> {
            String value = edit.getText().toString().trim();
            edit.setText("");
            try {
                done.got(value);
            } catch (Exception e) {
                toast(message(e));
            }
        }), secret);
        edit.setOnEditorActionListener((v, a, e) -> {
            d.getButton(-1).performClick();
            return true;
        });
        edit.requestFocus();
        editor = null;
    }
    void welcome() {
        greeting = show(
                dialog("Welkom bij DuoDeck")
                        .setMessage("Kies het startpakket voor vijf open spellen en twee online catalogi, "
                                + "Homebrew Hub en Universal-DB. Of voeg je eigen bron toe.\n\nDownload "
                                + "alleen spellen die je mag gebruiken. Dat gaat altijd via je eigen "
                                + "TorBox-account.")
                        .setPositiveButton("Startpakket", (d, i) -> starter(false))
                        .setNeutralButton("Eigen bron", (d, i) -> addSource())
                        .setNegativeButton("Later", null),
                false);
    }
    void starter(boolean preview) {
        doWork(
                ()
                        -> {
                    try (InputStream in = getAssets().open("start.json")) {
                        return pack(new String(read(in, MB), "UTF-8"));
                    }
                },
                list -> {
                    if (preview)
                        preview(list);
                    else
                        install(list);
                });
    }
    void addSource() {
        menu("Bron toevoegen",
                Arrays.asList("Plak een bronlink\nPakket, catalogus, Universal-DB of Torznab",
                        "Lokaal JSON-bestand", "Startpakket bekijken", "Universal-DB", "Homebrew Hub",
                        "Homebrew Plus\nAcht extra bronnen · bekijk het pakket"),
                i -> {
                    if (i == 0)
                        input("Plak je bronlink", "", "duodeck://packs/homebrew-plus of https://…", false,
                                v -> doWork(() -> detect(net, v, null), this::preview));
                    if (i == 1)
                        picker(11);
                    if (i == 2)
                        starter(true);
                    if (i == 5)
                        plus();
                    if (i == 3 || i == 4)
                        doWork(() -> detect(net, i == 3 ? UDB : HUB, null), this::preview);
                });
    }
    List<Source> missing(List<Source> list) {
        List<Source> add = new ArrayList<>();
        for (Source s : list)
            if (sources.stream().noneMatch(a -> a.id.equals(s.id)))
                add.add(s);
        return add;
    }
    void preview(List<Source> list) {
        List<Source> add = missing(list);
        boolean plus = Plus.original(list);
        if (add.isEmpty()) {
            confirm(plus ? "Homebrew Plus staat al klaar" : "Bronnen al bekend",
                    "Alle bronnen staan in je lijst. Uitgeschakelde bronnen blijven uit.", "Sluiten",
                    () -> {});
            return;
        }
        if (add.size() + sources.size() > 24) {
            confirm("Te weinig plek",
                    "Maak eerst ruimte voor " + add.size() + " bronnen. Je kunt maximaal 24 bronnen bewaren.",
                    "Sluiten", () -> {});
            return;
        }
        if (plus) {
            StringBuilder names = new StringBuilder();
            for (Source s : add) {
                if (names.length() > 0)
                    names.append("  ·  ");
                names.append(s.name);
            }
            String count = add.size() == 1 ? "1 nieuwe bron" : add.size() + " nieuwe bronnen";
            String extra = add.size() == 8 ? "   ·   8 systemen" : "";
            confirm("Homebrew Plus",
                    count + extra + "\n\n" + names
                            + "\n\nHet pakket bevat zes selecties van makers en twee online indexen. "
                            + ("Bestaande keuzes blijven staan. Spellen komen alleen via TorBox, na jouw "
                               + "bevestiging."),
                    "Toevoegen", () -> install(list));
            return;
        }
        StringBuilder text =
                new StringBuilder("Controleer de herkomst. Reeds aanwezige bronnen worden overgeslagen.\n");
        for (Source s : list)
            text.append("\n")
                    .append(s.name)
                    .append("  ·  ")
                    .append(s.type)
                    .append("\n")
                    .append(s.info())
                    .append("\n");
        confirm("Bronnen controleren", text.toString(), "Toevoegen", () -> install(list));
    }
    void install(List<Source> list) {
        List<Source> add = missing(list);
        int n = add.size();
        if (n == 0 || sources.size() + n > 24) {
            toast(n == 0 ? "Deze bronnen zijn al bekend." : "Te weinig plek voor dit pakket.");
            return;
        }
        sources.addAll(add);
        saveSources();
        filter = "Alles";
        query = "";
        reload(true);
        toast(n == 1 ? "1 bron toegevoegd" : n + " bronnen toegevoegd");
    }
    void saveSources() {
        JSONArray a = new JSONArray();
        for (Source s : sources) a.put(s.data);
        prefs.edit().putString("sources", a.toString()).apply();
    }
    boolean enabled(Source s) {
        return prefs.getBoolean("on." + s.id, true);
    }
    boolean libraryEnabled() {
        return vault.has(Vault.ACCOUNT) && prefs.getBoolean("library", false);
    }
    void sourcesMenu() {
        List<String> list = new ArrayList<>(Arrays.asList("＋   Bron toevoegen",
                errors.isEmpty() ? "Alle actieve bronnen verversen"
                                 : "Bronmeldingen bekijken en opnieuw proberen"));
        for (Source s : sources) {
            boolean on = enabled(s);
            String line = !on ? "Uitgeschakeld"
                    : errors.containsKey(s.id)
                    ? (copies.containsKey(s.id) ? "Offline lijst" : "Controle nodig")
                    : feeds.containsKey(s.id) ? feeds.get(s.id).size() + " resultaten"
                                              : "Zoeken op titel";
            if (on && updated.containsKey(s.id))
                line += "  ·  " + Offline.age(updated.get(s.id));
            list.add(s.name + "\n" + line);
        }
        menu("Bronnen", list, i -> {
            if (i == 0)
                addSource();
            else if (i == 1) {
                if (errors.isEmpty())
                    reload(true);
                else
                    statusMenu();
            } else
                source(sources.get(i - 2));
        });
    }
    void source(Source s) {
        List<String> list = new ArrayList<>(Arrays.asList(
                enabled(s) ? "Uitschakelen" : "Inschakelen", "Controleren en voorbeeld", "Verwijderen"));
        if (!s.url.isEmpty()) {
            list.add("Eigen sleutel instellen");
            if (vault.has(s.id))
                list.add("Sleutel wissen");
        }
        menu(s.name + "  ·  " + (s.type.equals("inline") ? "Lokaal" : "Online"), list, i -> {
            if (i == 0) {
                prefs.edit().putBoolean("on." + s.id, !enabled(s)).apply();
                if (!enabled(s))
                    forget(s);
                reload(true);
            }
            if (i == 1) {
                if (s.type.equals("torznab") && query.isEmpty()) {
                    toast("Zoek eerst op een titel.");
                    return;
                }
                String q = query;
                doWork(() -> fetch(s, q), hits -> {
                    StringBuilder b = new StringBuilder(s.info() + "\n\n" + hits.size() + " resultaten\n");
                    for (Game g : hits.subList(0, Math.min(5, hits.size())))
                        b.append("\n").append(g.title).append("  ·  ").append(g.system);
                    confirm(s.name, b.toString(), "Sluiten", () -> {});
                });
            }
            if (i == 2)
                confirm("Bron verwijderen?", s.info(), "Verwijderen", () -> {
                    sources.remove(s);
                    forget(s);
                    saveSources();
                    prefs.edit().remove("on." + s.id).apply();
                    vault.remove(s.id);
                    reload(true);
                });
            if (i == 3)
                input("Alleen voor " + s.url, "", "Eigen bronsleutel", true, v -> doWork(() -> {
                    vault.put(s.id, v);
                    return true;
                }, ok -> reload(true)));
            if (i == 4) {
                vault.remove(s.id);
                reload(true);
            }
        });
    }
    List<Game> fetch(Source s, String q) throws Exception {
        String key = s.url.isEmpty() ? null : vault.get(s.id);
        require(key == null || !key.equals(vault.get(Vault.ACCOUNT)), "Gebruik een aparte bronsleutel.");
        List<Game> list = s.fetch(net, key, q);
        if (s.type.equals("inline"))
            for (Game game : list) Plus.identify(game);
        if (key != null)
            for (Game game : list)
                if (Uri.decode(game.link).contains(key))
                    game.link = "";
        return list;
    }
    void forget(Source s) {
        copies.remove(s.id);
        updated.remove(s.id);
        Context app = getApplicationContext();
        if (Offline.allowed(s.id))
            catalogIO.execute(() -> Offline.forget(app, s.id));
    }
    void cache(Source s, List<Game> hits, long stamp) {
        if (!Offline.allowed(s.id))
            return;
        Context app = getApplicationContext();
        catalogIO.execute(() -> {
            try {
                Offline.put(app, s.id, hits, stamp);
                Offline copy = new Offline(Offline.snapshot(hits), stamp);
                ui.post(() -> {
                    if (live == this && sources.contains(s) && enabled(s)
                            && updated.getOrDefault(s.id, 0L) == stamp)
                        copies.put(s.id, copy);
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (live == this && sources.contains(s) && enabled(s))
                        toast("Offline bewaren van " + s.name + " is niet gelukt.");
                });
            }
        });
    }
    void feed(String id, int gen, Callable<List<Game>> load) {
        Source source = sources.stream().filter(s -> s.id.equals(id)).findFirst().orElse(null);
        boolean shared = source != null && Offline.allowed(id);
        boolean browse = shared && (!id.equals("homebrew:") || query.isEmpty());
        Offline local = shared ? copies.get(id) : null;
        feeds.put(id, local != null ? local.games : Collections.emptyList());
        pending++;
        Runnable request = () -> async(() -> {
            List<Game> hits = new ArrayList<>();
            String failure = "";
            try {
                hits = load.call();
                if (browse)
                    require(!hits.isEmpty(), "Bron gaf geen titels terug.");
            } catch (Exception e) {
                failure = message(e);
            }
            List<Game> result = hits;
            String msg = failure;
            ui.post(() -> {
                if (gen != generation || live != this)
                    return;
                if (msg.isEmpty()) {
                    feeds.put(id, result);
                    if (browse) {
                        long stamp = System.currentTimeMillis();
                        updated.put(id, stamp);
                        cache(source, result, stamp);
                    }
                } else
                    errors.put(id, msg);
                pending--;
                render();
            });
        });
        if (shared && local == null) {
            Context app = getApplicationContext();
            catalogIO.execute(() -> {
                Offline copy = Offline.get(app, source);
                if (copy != null)
                    ui.post(() -> {
                        if (gen != generation || live != this || !enabled(source)
                                || !sources.contains(source))
                            return;
                        copies.put(id, copy);
                        updated.put(id, copy.time);
                        feeds.put(id, copy.games);
                        render();
                    });
                request.run();
            });
        } else
            request.run();
    }
    void reload(boolean all) {
        if (game() != null && restore.isEmpty())
            restore = game().key();
        int gen = ++generation;
        pending = 0;
        hubPage = 1;
        if (all)
            libraryPage = 0;
        Map<String, List<Game>> old = new HashMap<>(feeds);
        feeds.clear();
        errors.clear();
        String q = query;
        for (Source s : sources)
            if (enabled(s)) {
                if (s.type.equals("torznab") && q.isEmpty())
                    continue;
                if (!all && !s.type.equals("torznab") && !s.type.equals("homebrew") && old.containsKey(s.id)
                        && !old.get(s.id).isEmpty() && !old.get(s.id).get(0).offline)
                    feeds.put(s.id, old.get(s.id));
                else
                    feed(s.id, gen, () -> fetch(s, q));
            }
        if (libraryEnabled())
            for (boolean web : new boolean[] {false, true}) {
                String key = web ? "Mijn webdownloads" : "Mijn torrents";
                if (!all && old.containsKey(key) && !old.get(key).isEmpty())
                    feeds.put(key, old.get(key));
                else
                    feed(key, gen, () -> Catalog.library(accountBox().library(web, 0), web));
            }
        render();
    }
    void render() {
        String previous = !restore.isEmpty() ? restore : game() == null ? "" : game().key();
        filters = new ArrayList<>(Arrays.asList("Alles", "★"));
        Set<String> used = new LinkedHashSet<>();
        for (List<Game> l : feeds.values())
            for (Game g : l) used.add(g.system);
        filters.addAll(used);
        if (!filters.contains(filter) && Systems.entries.containsKey(filter))
            filters.add(filter);
        if (!filters.contains(filter) && pending == 0)
            filter = "Alles";
        rows = Catalog.filter(feeds.values(), query, filter, stars);
        index = 0;
        for (int i = 0; i < rows.size(); i++)
            if (rows.get(i).first().key().equals(previous)) {
                index = i;
                break;
            }
        if (pending == 0)
            restore = "";
        prefs.edit().putString("filter", filter).putString("query", query).apply();
        primary.refresh();
        if (dual())
            second.refresh();
    }
    Game game() {
        return rows.isEmpty() ? null : rows.get(index).first();
    }
    void status() {
        primary.status();
        if (dual())
            second.status();
    }
    String banner() {
        if (!notice.isEmpty())
            return notice;
        if (job != null)
            return "↓   " + job.status + "   ·   " + job.title;
        if (pending > 0)
            return "Catalogi laden…   " + pending + " resterend";
        if (!errors.isEmpty() && errors.keySet().stream().anyMatch(copies::containsKey))
            return "Offline lijst   ·   " + rows.size() + "   ·   Details";
        if (!errors.isEmpty())
            return errors.size() == 1 ? "1 bron offline   ·   Details"
                                      : "Bronmeldingen (" + errors.size() + ")   ·   Details";
        return "";
    }
    void statusMenu() {
        if (job != null) {
            downloads();
            return;
        }
        if (errors.isEmpty()) {
            if (!notice.isEmpty())
                show(dialog("Melding").setMessage(notice), false);
            else if (pending == 0)
                search();
            return;
        }
        StringBuilder msg = new StringBuilder();
        errors.forEach((k, v) -> {
            String name = sources.stream().filter(s -> s.id.equals(k)).map(s -> s.name).findFirst().orElse(k);
            msg.append(name).append("\n");
            if (copies.containsKey(k))
                msg.append("Laatst bijgewerkt ")
                        .append(Offline.age(copies.get(k).time))
                        .append(". Alleen informatie.\n");
            msg.append(v).append("\n\n");
        });
        confirm("Bronmeldingen", msg.toString(), "Opnieuw", () -> reload(true));
    }
    void pick(int next, boolean scroll) {
        restore = "";
        if (!rows.isEmpty())
            index = Math.max(0, Math.min(rows.size() - 1, next));
        if (game() != null)
            prefs.edit().putString("last", game().key()).apply();
        primary.selection(scroll);
        if (dual())
            second.selection(scroll);
    }
    void search() {
        input("Zoek in actieve bronnen", query, "Titel, maker of systeem", false, v -> {
            query = clean(v, 80);
            filter = "Alles";
            reload(false);
        });
    }
    void changeFilter(String value) {
        focus = -1;
        filter = value;
        render();
    }
    void shift(int n) {
        changeFilter(filters.get(Math.floorMod(filters.indexOf(filter) + n, filters.size())));
    }
    void favorite() {
        if (game() == null)
            return;
        if (!stars.add(game().key()))
            stars.remove(game().key());
        prefs.edit().putStringSet("stars", new HashSet<>(stars)).apply();
        render();
    }
    DeckView shelf() {
        return dual() && !swapped ? second : primary;
    }
    void pageBy(int delta) {
        int per = shelf().per(), next = index / per + delta;
        focus = -1;
        if (next >= 0 && next * per < rows.size())
            pick(Math.min(next * per + index % per, rows.size() - 1), true);
        else
            pick(index, false);
    }
    void filterMenu() {
        List<String> options = new ArrayList<>(filters);
        options.set(0, "Alle spellen");
        options.set(1, "Favorieten");
        options.add(2, "Alle systemen   ·   " + Systems.all.size() + "\nZoeken, mappen en ZIP-opties");
        menu("Kies een systeem", options, i -> {
            if (i == 2)
                platforms.list("", null);
            else
                changeFilter(i == 0 ? "Alles" : i == 1 ? "★" : options.get(i));
        });
    }
    final Platforms platforms = new Platforms(this);
    void emptyAction() {
        if (Systems.entries.containsKey(filter) && query.isEmpty()) {
            platforms.details(filter);
            return;
        }
        if (sources.isEmpty() && !libraryEnabled())
            addSource();
        else if (filter.equals("★"))
            changeFilter("Alles");
        else
            search();
    }
    void tool(int which) {
        focus = -1;
        pick(index, false);
        switch (which) {
            case 0:
                search();
                break;
            case 1:
                changeFilter(filter.equals("★") ? "Alles" : "★");
                break;
            case 2:
                manual();
                break;
            case 3:
                downloads();
                break;
            default:
                settings();
        }
    }
    @Override
    public void onBackPressed() {
        back();
    }
    void back() {
        if (current != null && current.isShowing()) {
            current.cancel();
            return;
        }
        if (focus != -1) {
            focus = -1;
            pick(index, false);
        } else if (!query.isEmpty()) {
            query = "";
            reload(false);
        } else if (!filter.equals("Alles"))
            changeFilter("Alles");
        else
            moveTaskToBack(true);
    }
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        return key(e) || super.dispatchKeyEvent(e);
    }
    boolean key(KeyEvent e) {
        if (current != null && current.isShowing()) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) {
                if (e.getAction() == KeyEvent.ACTION_DOWN)
                    current.cancel();
                return true;
            }
            return current.dispatchKeyEvent(e);
        }
        int k = e.getKeyCode();
        if (e.getAction() != KeyEvent.ACTION_DOWN)
            return false;
        if (e.getRepeatCount() > 0 && (k < 19 || k > 22))
            return false;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (focus >= 0) {
                    focus = -1;
                    pick(index, true);
                } else if (index < shelf().cols)
                    filterMenu();
                else
                    pick(index - shelf().cols, true);
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (focus < 0) {
                    if (index - index % shelf().cols + shelf().cols >= rows.size()
                            || index % shelf().per() >= shelf().per() - shelf().cols) {
                        focus = Math.min(4, Math.round(index % shelf().cols * 4f / (shelf().cols - 1)));
                        pick(index, false);
                    } else
                        pick(index + shelf().cols, true);
                }
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                int delta = k == 21 ? -1 : 1;
                if (focus >= 0) {
                    focus = Math.floorMod(focus + delta, 5);
                    pick(index, false);
                } else
                    pick(index + delta, true);
                break;
            case KeyEvent.KEYCODE_BUTTON_L1:
                shift(-1);
                break;
            case KeyEvent.KEYCODE_BUTTON_R1:
                shift(1);
                break;
            case KeyEvent.KEYCODE_BUTTON_L2:
                pageBy(-1);
                break;
            case KeyEvent.KEYCODE_BUTTON_R2:
                pageBy(1);
                break;
            case KeyEvent.KEYCODE_BUTTON_X:
                search();
                break;
            case KeyEvent.KEYCODE_BUTTON_Y:
                favorite();
                break;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
                back();
                break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_MENU:
                settings();
                break;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                downloads();
                break;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                if (focus >= 0)
                    tool(focus);
                else
                    open();
                break;
            default:
                return false;
        }
        return true;
    }

    int hubPage = 1, libraryPage = 0;
    void more() {
        ArrayList<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (sources.stream().anyMatch(s -> enabled(s) && s.type.equals("homebrew"))) {
            labels.add("Homebrew Hub  ·  pagina " + (hubPage + 1));
            actions.add(() -> {
                int gen = generation, next = hubPage + 1;
                String q = query;
                doWork(() -> new JSONObject(net.meta(HUB, null, q, false, next)), j -> {
                    if (gen != generation || next != hubPage + 1)
                        return;
                    if (next > j.optInt("page_total", next) || j.optInt("page_current", next) != next) {
                        toast("Dit was de laatste pagina.");
                        return;
                    }
                    List<Game> extra = Catalog.hub(j, "Homebrew Hub");
                    List<Game> result = new ArrayList<>(feeds.get("homebrew:"));
                    result.addAll(extra);
                    int before = rows.size();
                    feeds.put("homebrew:", result);
                    if (q.isEmpty() && !errors.containsKey("homebrew:")) {
                        long stamp = System.currentTimeMillis();
                        updated.put("homebrew:", stamp);
                        for (Source s : sources)
                            if (enabled(s) && s.type.equals("homebrew"))
                                cache(s, result, stamp);
                    }
                    hubPage = next;
                    render();
                    toast("Pagina " + next + " geladen  ·  " + Math.max(0, rows.size() - before)
                            + " nieuwe titels");
                });
            });
        }
        if (libraryEnabled()) {
            labels.add("Mijn TorBox  ·  volgende 100 per type");
            actions.add(() -> {
                int gen = generation, next = libraryPage + 1;
                doWork(()
                                -> new JSONArray[] {accountBox().library(false, next * 100),
                                        accountBox().library(true, next * 100)},
                        pages -> {
                            if (gen != generation || next != libraryPage + 1)
                                return;
                            if (pages[0].length() + pages[1].length() == 0) {
                                toast("Einde van de bibliotheek.");
                                return;
                            }
                            for (int i = 0; i < 2; i++) {
                                String id = i == 0 ? "Mijn torrents" : "Mijn webdownloads";
                                List<Game> result = new ArrayList<>(feeds.get(id));
                                result.addAll(Catalog.library(pages[i], i == 1));
                                feeds.put(id, result);
                            }
                            libraryPage = next;
                            render();
                            toast("Bibliotheek aangevuld");
                        });
            });
        }
        if (labels.isEmpty()) {
            toast("Geen actieve bron met meer pagina’s.");
            return;
        }
        if (pending > 0) {
            toast("Wacht tot de bronnen geladen zijn.");
            return;
        }
        menu("Meer laden", labels, i -> actions.get(i).run());
    }
    static final String[] THEMES = {"Licht", "Donker", "Systeem"};
    int themeIndex() {
        return Math.max(0, Math.min(2, prefs.getInt("theme", 0)));
    }
    void applyTheme() {
        Scene.theme(Scene.dark(themeIndex(), getResources().getConfiguration()));
        if (primary != null)
            primary.invalidate();
        if (second != null)
            second.invalidate();
    }
    void chooseTheme() {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < THEMES.length; i++)
            names.add(THEMES[i] + (i == themeIndex() ? "  ·  Actief" : ""));
        menu("Thema", names, i -> {
            prefs.edit().putInt("theme", i).apply();
            applyTheme();
        });
    }
    void settings() {
        menu("DuoDeck",
                Arrays.asList("Bronnen   ·   " + sources.size(),
                        "TorBox   ·   " + (vault.has(Vault.ACCOUNT) ? "gekoppeld" : "koppelen"), "ROM-mappen",
                        "Schermen", "Thema   ·   " + THEMES[themeIndex()], "Meer resultaten laden",
                        "Eigen magnet, link of .torrent", "Downloads", "Bediening en formaten",
                                "ScreenScraper", "Updates   ·   DuoDeck " + Updates.version(this)),
                i -> {
                    switch (i) {
                        case 0:
                            sourcesMenu();
                            break;
                        case 1:
                            account();
                            break;
                        case 2:
                            platforms.home();
                            break;
                        case 3:
                            screens();
                            break;
                        case 4:
                            chooseTheme();
                            break;
                        case 5:
                            more();
                            break;
                        case 6:
                            manual();
                            break;
                        case 7:
                            downloads();
                            break;
                        case 9:
                            Scraper.settings(this);
                            break;
                        case 10:
                            Updates.menu(this);
                            break;
                        case 8:
                            confirm("Bediening",
                                    "D-pad   Kies een spel of ga omlaag naar de knoppen\nA   Open    B   "
                                            + "Terug    X   Zoek    Y   Favoriet\nL / R   Systeem    L2 / R2 "
                                            + "  Volgende of vorige "
                                            + "pagina\nStart   Menu    Select   Downloads\n\nBronnen: "
                                            + "DuoDeck JSON "
                                            + "v1, Homebrew Plus, Universal-DB, Homebrew Hub, Torznab met "
                                              + "magnets en "
                                            + "Mijn "
                                            + "TorBox. Geen gewone websites of film-add-ons.\n\nBestanden: "
                                            + "Zie ROM-mappen → systeem → Formaten. ZIP wordt standaard "
                                              + "veilig uitgepakt. 7z blijft een archief. DuoDeck voert "
                                              + "niets uit.",
                                    "Sluiten", () -> {});
                            break;
                    }
                });
    }
    Box accountBox() throws Exception {
        return new Box(net, vault.get(Vault.ACCOUNT));
    }
    void account() {
        account(null);
    }
    void account(Runnable onLinked) {
        if (!vault.has(Vault.ACCOUNT)) {
            menu("TorBox koppelen", Arrays.asList("Met apparaatcode", "Persoonlijke API-sleutel invoeren"),
                    i -> {
                        int id = ++authGeneration;
                        if (i == 0)
                            doWork(() -> new Box(net, null).start(), j -> device(j, id, onLinked));
                        else
                            input("Persoonlijke TorBox-sleutel", "", "Alleen voor api.torbox.app", true,
                                    v -> connect(v, id, onLinked));
                    });
            return;
        }
        menu("Mijn TorBox",
                Arrays.asList("Account controleren",
                        libraryEnabled() ? "Bibliotheek verbergen" : "Toon mijn bestanden in de catalogus",
                        "Meer resultaten laden", "Account loskoppelen"),
                i -> {
                    if (i == 0)
                        doWork(() -> {
                            accountBox().verify();
                            return true;
                        }, ok -> toast("TorBox-account gecontroleerd"));
                    if (i == 1) {
                        prefs.edit().putBoolean("library", !libraryEnabled()).apply();
                        reload(true);
                    }
                    if (i == 2)
                        more();
                    if (i == 3 && Transfer.current != null) {
                        downloads();
                        return;
                    }
                    if (i == 3)
                        confirm("Account loskoppelen?",
                                "De lokale sleutel en taak worden gewist. Opdrachten op TorBox zelf blijven "
                                        + "bestaan.",
                                "Loskoppelen", () -> {
                                    if (job != null)
                                        job.clear();
                                    authGeneration++;
                                    vault.remove(Vault.ACCOUNT);
                                    prefs.edit().remove("library").remove("history").apply();
                                    reload(true);
                                    toast("Losgekoppeld");
                                });
                });
    }
    void device(JSONObject j, int id, Runnable onLinked) throws Exception {
        if (id != authGeneration)
            return;
        String code = j.getString("code");
        require(code.matches("[0-9]{6}"), "Ongeldige koppelcode.");
        String token = j.getString("device_code");
        long interval = Math.max(5, j.getLong("interval")) * 1000L;
        long expires = SystemClock.elapsedRealtime() + Math.min(1800, j.getLong("expires_in")) * 1000L;
        AlertDialog d = show(
                dialog("Koppelcode   " + code)
                        .setMessage("Open https://tor.box/link op je telefoon en voer deze code in. Deel de "
                                + "code met niemand. DuoDeck controleert de koppeling automatisch."),
                true);
        d.setOnDismissListener(x -> {
            if (current == d) {
                current = null;
                primary.refresh();
                if (second != null)
                    second.refresh();
            }
            if (id == authGeneration)
                authGeneration++;
        });
        ui.postDelayed(new Runnable() {
            public void run() {
                if (id != authGeneration || !d.isShowing())
                    return;
                if (SystemClock.elapsedRealtime() >= expires) {
                    d.dismiss();
                    toast("Code verlopen.");
                    return;
                }
                if (!active) {
                    ui.postDelayed(this, interval);
                    return;
                }
                async(() -> {
                    try {
                        String k = new Box(net, null).redeem(token);
                        ui.post(() -> {
                            if (id != authGeneration)
                                return;
                            if (k == null)
                                ui.postDelayed(this, interval);
                            else {
                                d.dismiss();
                                connect(k, ++authGeneration, onLinked);
                            }
                        });
                    } catch (Exception e) {
                        ui.post(() -> {
                            if (id == authGeneration) {
                                d.dismiss();
                                toast(message(e));
                            }
                        });
                    }
                });
            }
        }, interval);
    }
    void connect(String key, int gen, Runnable onLinked) {
        doWork(
                ()
                        -> {
                    new Box(net, key).verify();
                    return true;
                },
                ok -> {
                    if (gen != authGeneration)
                        return;
                    vault.put(Vault.ACCOUNT, key);
                    toast("TorBox gekoppeld");
                    if (onLinked != null) {
                        onLinked.run();
                        return;
                    }
                    confirm("Mijn TorBox",
                            "Ook je eigen beschikbare spelbestanden tussen de resultaten tonen?", "Tonen",
                            () -> {
                                prefs.edit().putBoolean("library", true).apply();
                                reload(true);
                            });
                });
    }
    void systems(Receive<String> action) {
        platforms.list("", action);
    }
    void folder(String system) {
        folderSystem = system;
        prefs.edit().putString("picker", system).apply();
        picker(13);
    }
    void picker(int request) {
        Intent i = new Intent(request == 13 ? Intent.ACTION_OPEN_DOCUMENT_TREE : Intent.ACTION_OPEN_DOCUMENT);
        if (request != 13)
            i.setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        try {
            startActivityForResult(i, request);
        } catch (Exception e) {
            toast("Android-bestandskiezer ontbreekt.");
        }
    }
    @Override
    public void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Runnable cont = afterFolder;
        afterFolder = null;
        if (result != RESULT_OK || data == null || data.getData() == null)
            return;
        Uri uri = data.getData();
        try {
            require("content".equals(uri.getScheme()), "Kies een lokaal bestand.");
            if (request == 13) {
                Files.directory(uri);
                int rw = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(uri, rw);
                String old = prefs.getString("map." + folderSystem, null);
                prefs.edit().putString("map." + folderSystem, uri.toString()).remove("picker").apply();
                if (old != null && !prefs.getAll().containsValue(old))
                    try {
                        getContentResolver().releasePersistableUriPermission(Uri.parse(old), rw);
                    } catch (Exception ignored) {
                    }
                toast(folderSystem.equals(Systems.ROOT) ? "Hoofdmap ingesteld"
                                                        : "Map voor " + folderSystem + " ingesteld");
                if (cont != null)
                    cont.run();
                return;
            }
            doWork(
                    ()
                            -> {
                        try (android.database.Cursor cursor = getContentResolver().query(uri,
                                     new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null,
                                     null)) {
                            require(cursor != null && cursor.moveToFirst()
                                            && cursor.getString(0)
                                                    .toLowerCase(Locale.ROOT)
                                                    .endsWith(request == 11 ? ".json" : ".torrent"),
                                    "Onjuist bestandstype.");
                        }
                        try (InputStream in = getContentResolver().openInputStream(uri)) {
                            return read(in, request == 11 ? MB : 4 * MB);
                        }
                    },
                    bytes -> {
                        if (request == 11)
                            preview(detect(net, null, new String(bytes, "UTF-8")));
                        else if (torrentSystem != null)
                            candidate(new Game("Eigen torrent", torrentSystem, "Lokaal"), bytes);
                        else
                            systems(system -> candidate(new Game("Eigen torrent", system, "Lokaal"), bytes));
                    });
        } catch (Exception e) {
            toast(message(e));
        }
    }
    void manual() {
        manual(null);
    }
    String torrentSystem;
    void manual(String preset) {
        menu("Eigen bestand",
                Arrays.asList("Magnet of directe HTTPS-bestandslink", "Lokaal .torrent-bestand"), i -> {
                    if (i == 1) {
                        torrentSystem = preset;
                        picker(12);
                        return;
                    }
                    input("Alleen via TorBox", "", "magnet:?xt=urn:btih:… of https://…/spel.gb", true, v -> {
                        boolean magnet = Box.magnet(v);
                        String file = magnet ? "Eigen magnet" : Files.safe(https(v).getPath());
                        Receive<String> add = system -> {
                            Game g = new Game(file, system, "Eigen link");
                            g.link = v;
                            g.file = magnet ? "" : file;
                            require(magnet || Systems.fits(system, file),
                                    "Dit bestand past niet bij je systeem.");
                            candidate(g, null);
                        };
                        if (preset == null)
                            systems(add);
                        else
                            add.got(preset);
                    });
                });
    }
    void open() {
        if (rows.isEmpty()) {
            emptyAction();
            return;
        }
        Group group = rows.get(index);
        Game first = group.first();
        List<String> variants = new ArrayList<>();
        for (Game g : group.choices)
            variants.add((g.offline                      ? "Ververs voor beschikbaarheid"
                                         : g.ref != null ? "Kies uit Mijn TorBox"
                                         : g.unsupported() ? "Host niet ondersteund"
                                         : g.available() ? "Verder via TorBox"
                                                         : "Alleen informatie")
                    + g.release() + "\n" + g.source
                    + (g.ref != null || !g.available() ? "" : "   ·   " + g.status())
                    + (g.file.isEmpty() && g.bytes <= 0 ? "" : "\n" + g.file + size(g.bytes)));
        Game release = group.choices.stream().filter(g -> !g.project.isEmpty()).findFirst().orElse(null);
        if (release != null)
            variants.add("Nieuwste versie zoeken\nGitHub   ·   " + release.project);
        variants.add(
                stars.contains(first.key()) ? "★   Verwijder uit favorieten" : "☆   Bewaar als favoriet");
        variants.add("ScreenScraper\nSpelgegevens koppelen of wissen");
        show(sheets.builder(Scene.displayTitle(first), first)
                        .setAdapter(sheets.rows(variants, true),
                                (d, i) -> {
                                    if (i < group.choices.size())
                                        candidate(group.choices.get(i), null);
                                    else if (release != null && i == group.choices.size())
                                        latest(release, group);
                                    else if (i == variants.size() - 1) {
                                        if (group.choices.size() == 1)
                                            Scraper.pick(this, first);
                                        else {
                                            List<String> options = new ArrayList<>();
                                            for (Game g : group.choices)
                                                options.add(g.source + g.release() + "\n" + g.file);
                                            menu("Kies versie", options,
                                                    n -> Scraper.pick(this, group.choices.get(n)));
                                        }
                                    } else
                                        favorite();
                                }),
                false);
        versions = group.choices;
    }
    void latest(Game base, Group group) {
        int gen = generation;
        toast("GitHub-release controleren…");
        doWork(() -> Plus.latest(net, base), found -> {
            if (gen != generation || current != null || !active || rows.isEmpty() || rows.get(index) != group)
                return;
            if (group.links.add(found.link)) {
                group.choices.add(0, found);
                toast("Nieuwe versie gevonden  ·  " + found.version);
            } else
                toast("De nieuwste versie staat in de lijst");
            open();
        });
    }
    static String size(long n) {
        if (n <= 0)
            return "";
        String[] units = {"B", "kB", "MB", "GB", "TB", "PB", "EB"};
        int i = 0;
        double size = n;
        while (size >= 1000 && i < units.length - 1) {
            size /= 1000;
            i++;
        }
        java.text.NumberFormat fmt = java.text.NumberFormat.getInstance(Locale.forLanguageTag("nl-NL"));
        fmt.setMaximumFractionDigits(2);
        return "   ·   " + fmt.format(size) + " " + units[i];
    }
    void candidate(Game g, byte[] torrent) {
        if (g.offline) {
            confirm(g.title,
                    "Offline informatie van " + g.source
                            + ". Controleer de bron opnieuw voor actuele bestanden en licenties.",
                    "Verversen", () -> reload(true));
            return;
        }
        if (g.unsupported() && torrent == null) {
            confirm(g.title, g.details() + "\n" + g.file
                            + "\n\nTorBox ondersteunt deze GitHub Raw-link niet. Kies een andere versie "
                            + "of een bestand uit Mijn TorBox. Er is niets aangevraagd.",
                    "Sluiten", () -> {});
            return;
        }
        if (!g.available() && torrent == null) {
            confirm(g.title,
                    g.details() + "\n" + g.licence + "\n\n" + g.description
                            + "\n\nGeen ondersteunde bestandslink.",
                    "Sluiten", () -> {});
            return;
        }
        if (!vault.has(Vault.ACCOUNT)) {
            account(() -> candidate(g, torrent));
            return;
        }
        if (job != null) {
            downloads();
            return;
        }
        if (g.link.startsWith("magnet:")) {
            toast("TorBox-cache controleren…");
            doWork(()
                            -> accountBox().cached(g.link),
                    hit
                    -> review(g, null,
                            hit == null   ? "Cache onbekend"
                                    : hit ? "In TorBox-cache"
                                          : "Niet in cache · TorBox moet dit eerst ophalen"));
        } else
            review(g, torrent, g.ref == null ? "Beschikbaarheid nog niet bevestigd" : "In Mijn TorBox");
    }
    void review(Game g, byte[] torrent, String state) {
        String origin = g.ref != null          ? "Mijn TorBox"
                : torrent != null              ? "Lokaal .torrent-bestand"
                : g.link.startsWith("magnet:") ? "Magnet"
                                               : Uri.parse(g.link).getHost();
        String text = g.details() + g.locale() + "\n" + origin + (g.file.isEmpty() ? "" : "\n" + g.file)
                + size(g.bytes) + "\n" + state + "\nMap   " + Systems.path(prefs, g.system) + "\nZIP   "
                + (Systems.keep(prefs, g.system) ? "Bewaren" : "Veilig uitpakken")
                + "\nLicentie: " + g.licence + "\n\n"
                + "Alleen voor eigen of toegestane bestanden. "
                + (g.ref == null ? "TorBox ontvangt de gekozen link of torrent en kan hiervoor "
                                        + "accountlimieten gebruiken. "
                                 : "")
                + "Je kiest daarna zelf één bestand.";
        confirm(g.title, text, g.ref == null ? "Naar TorBox" : "Kies bestand", () -> {
            if (job != null) {
                downloads();
                return;
            }
            job = new Job(g);
            job.start(g, torrent);
        });
    }
    void downloads() {
        if (job == null) {
            confirm("Downloads",
                    prefs.getString("history", "Je hebt nog geen spellen opgeslagen.")
                            + "\n\nKies een spel in de winkel of voeg hier een eigen link of .torrent toe.",
                    "Toevoegen", this::manual);
            return;
        }
        Job j = job;
        if (Transfer.current != null) {
            Transfer.Task t = Transfer.current;
            AlertDialog d = show(dialog("Download via TorBox")
                                         .setMessage(t.file.name + size(t.file.size) + "\n\n" + j.status)
                                         .setPositiveButton("Stoppen", (x, i) -> t.cancel()),
                    false);
            ui.post(new Runnable() {
                public void run() {
                    if (!d.isShowing())
                        return;
                    if (Transfer.current != t) {
                        d.dismiss();
                        return;
                    }
                    d.setMessage(t.file.name + size(t.file.size) + "\n\n" + j.status);
                    ui.postDelayed(this, 500);
                }
            });
            return;
        }
        List<String> options = new ArrayList<>();
        if (j.ready != null && !j.running)
            options.add(j.retry ? "Opnieuw opslaan" : "Bestand kiezen");
        else if (!j.running && j.ref != null)
            options.add("Status controleren");
        options.add("ROM-map wijzigen");
        options.add("Lokale taak stoppen");
        menu(j.title + "\n" + j.status, options, i -> {
            if (job != j)
                return;
            if (i == options.size() - 1)
                confirm("Lokaal stoppen?",
                        "TorBox verwerkt de opdracht mogelijk verder. De app verwijdert niets uit je "
                                + "account.",
                        "Stoppen", j::clear);
            else if (i == options.size() - 2)
                folder(j.system);
            else if (j.ready != null)
                j.choose();
            else
                j.poll();
        });
    }
    final class Job {
        String title, system, status = "TorBox verbinden…", detail = "";
        volatile boolean cancelled;
        boolean running, retry;
        Box.Ref ref;
        Box.State ready;
        String key;
        Job(Game g) {
            key = g.key();
            title = g.title;
            system = g.system;
            detail = g.source + g.release() + g.locale();
        }
        Job() {
            key = prefs.getString("jobKey", "");
            running = Transfer.current != null;
            if (running)
                status = "Opslaan  " + Transfer.current.progress + " %";
            title = prefs.getString("jobTitle", "TorBox");
            detail = prefs.getString("jobDetail", "");
            system = prefs.getString("jobSystem", "Overig");
            ref = new Box.Ref(prefs.getBoolean("jobWeb", false), prefs.getLong("jobId", -1));
        }
        void update(String s) {
            status = s;
            if (job == this)
                Main.this.status();
        }
        void clear() {
            cancelled = true;
            if (job != this)
                return;
            job = null;
            prefs.edit()
                    .remove("jobId")
                    .remove("jobTitle")
                    .remove("jobDetail")
                    .remove("jobSystem")
                    .remove("jobWeb")
                    .remove("jobKey")
                    .apply();
            Main.this.status();
        }
        void fail(Exception e) {
            ui.post(() -> {
                if (job == this && live == Main.this) {
                    running = false;
                    update(message(e));
                    toast(status);
                    if (ref == null)
                        clear();
                }
            });
        }
        void start(Game g, byte[] torrent) {
            running = true;
            update(status);
            async(() -> {
                try {
                    Box.Ref id = g.ref == null ? accountBox().submit(g.link, torrent) : g.ref;
                    ui.post(() -> {
                        if (job != this || live != Main.this)
                            return;
                        ref = id;
                        running = false;
                        prefs.edit()
                                .putLong("jobId", id.id)
                                .putString("jobKey", key)
                                .putBoolean("jobWeb", id.web)
                                .putString("jobTitle", title)
                                .putString("jobDetail", detail)
                                .putString("jobSystem", system)
                                .apply();
                        poll();
                    });
                } catch (Exception e) {
                    fail(e);
                }
            });
        }
        void resume() {
            if (!running && ready == null && ref != null)
                poll();
        }
        void poll() {
            if (job != this || running || !started || ref == null)
                return;
            running = true;
            update("Status opvragen…");
            async(() -> {
                try {
                    Box.State st = accountBox().state(ref);
                    ui.post(() -> {
                        if (job != this || live != Main.this)
                            return;
                        running = false;
                        if (st.ready) {
                            if (st.files.isEmpty()) {
                                update("Geen ondersteund los bestand");
                                toast(status);
                                return;
                            }
                            ready = st;
                            update("Klaar voor bestandskeuze");
                            if (active && current == null)
                                choose();
                        } else {
                            update(st.label + "  " + st.percent + " %");
                            ui.postDelayed(() -> {
                                if (active && job == this)
                                    resume();
                            }, 15000);
                        }
                    });
                } catch (Exception e) {
                    fail(e);
                }
            });
        }
        void choose() {
            List<String> options = new ArrayList<>();
            for (Box.Item f : ready.files) options.add(f.name + size(f.size));
            menu("Eén bestand kiezen", options, i -> {
                Box.Item item = ready.files.get(i);
                String detected = Files.system(item.name);
                if (!Systems.fits(system, item.name) || system.equals("Overig"))
                    system = detected;
                if (system.equals("Overig"))
                    systems(s -> {
                        require(Systems.fits(s, item.name), "Bestandsformaat past niet bij dit systeem.");
                        system = s;
                        store(item);
                    });
                else
                    store(item);
            });
        }
        void store(Box.Item file) {
            if (job != this)
                return;
            if (!prefs.contains("map." + system) && !prefs.contains("map." + Systems.ROOT)) {
                afterFolder = () -> store(file);
                folder(system);
                return;
            }
            String archive = Systems.ext(file.name).equals("zip")
                    ? (Systems.keep(prefs, system)
                                      ? "\nZIP bewaren voor dit systeem"
                                      : "\nZIP automatisch uitpakken. Bij meerdere spellen kies je er één.")
                    : Systems.ext(file.name).equals("7z") ? "\n7z blijft een archief."
                                                          : "";
            confirm("Lokaal bewaren?",
                    title + "   ·   " + system + "\n" + detail + "\n" + file.name + size(file.size)
                            + "\nVia TorBox   →   " + Systems.path(prefs, system) + archive
                            + (Build.VERSION.SDK_INT >= 34 && !prefs.getBoolean("asked", false)
                                                    && checkSelfPermission(
                                                               android.Manifest.permission.POST_NOTIFICATIONS)
                                                            != 0
                                            ? "\n\nMeldingen zijn optioneel. Hiermee kun je voortgang zien "
                                                    + "en stoppen buiten de app."
                                            : ""),
                    "Opslaan", () -> {
                        if (job != this || running)
                            return;
                        running = true;
                        update("Wachten op verbinding…");
                        prefs.edit().putString("jobSystem", system).apply();
                        notificationOption(() -> {
                            if (job != this || live != Main.this)
                                return;
                            try {
                                Transfer.start(Main.this, ref, file, null, key, system);
                            } catch (Exception e) {
                                fail(e);
                            }
                        });
                    });
        }
    }
}
