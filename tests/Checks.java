package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.URI;
import java.util.*;
import org.json.*;

public final class Checks extends Instrumentation {
    int count = 0;
    Bundle opts;
    StringBuilder log = new StringBuilder();
    interface Task {
        void run() throws Exception;
    }
    void ok(boolean result, String name) {
        if (!result)
            throw new AssertionError(name);
        log.append("\nPASS ").append(++count).append("  ").append(name);
    }
    void rejected(String name, Task task) throws Exception {
        try {
            task.run();
        } catch (Exception expected) {
            ok(true, name);
            return;
        }
        throw new AssertionError(name);
    }
    public void onCreate(Bundle b) {
        super.onCreate(b);
        opts = b;
        start();
    }
    public void onStart() {
        try {
            Context c = getTargetContext();
            checkCatalog(c);
            checkBox();
            checkStorage(c);
            if ("yes".equals(opts.getString("live")))
                checkOnline();
            if ("yes".equals(opts.getString("flow")))
                checkFlow(c);
            Bundle b = new Bundle();
            b.putString("stream", log + "\nOK " + count + " tests\n");
            finish(-1, b);
        } catch (Throwable failure) {
            Bundle b = new Bundle();
            b.putString("stream",
                    log + "\nFAILED " + failure.getClass().getSimpleName() + " at "
                            + failure.getStackTrace()[0]
                            + (failure instanceof AssertionError ? " " + failure.getMessage() : ""));
            finish(1, b);
        }
    }
    static final String FAKE = "test-only-placeholder", HASH = "0123456789012345678901234567890123456789",
                        MAG = "magnet:?xt=urn:btih:" + HASH;
    static final String ASSET = "https://github.com/example/game/releases/download/v1/test.nds";
    static final String TEMP =
            "https://release-assets.githubusercontent.com/github-production-release-asset/42/"
            + "ab123456-abcd-abcd-abcd-abcd12345678?response-content-disposition=attachment%3B%20filename%"
            + "3Dtest.nds&sig=dummy&spr=https&se=2099-12-01T10%3A00%3A00Z";
    static final String FILE = "{id:0,name:'dir/test.gb',size:4}";
    static final String READY = "{id:3,progress:1,download_present:true,download_finished:true,files:[" + FILE
            + (",{id:1,name:'bad.apk',size:34},{id:2,name:'bad.gb',infected:true,size:45},{id:3,name:'bad."
                    + "zip',zipped:true,size:123}]}");
    static Reply bytes(String s) {
        return new Reply(
                200, null, "application/octet-stream", utf(s).length, new ByteArrayInputStream(utf(s)));
    }
    static Reply json(String s) {
        return new Reply(200, null, "application/json", -1, new ByteArrayInputStream(utf(s)));
    }
    static Reply result(String data) {
        return json("{success:true,data:" + data + "}");
    }
    static Reply redirect(String s) {
        return new Reply(302, s, null, 0, new ByteArrayInputStream(new byte[0]));
    }
    static final class Fake implements Transport {
        List<String> urls = new ArrayList<>(), bearers = new ArrayList<>(), forms = new ArrayList<>();
        List<Reply> replies = new ArrayList<>();
        Fake(Reply... r) {
            Collections.addAll(replies, r);
        }
        public Reply send(URI u, String key, String type, byte[] body) throws Exception {
            urls.add(u.toString());
            bearers.add(key);
            forms.add(type + " " + (body == null ? "" : new String(body, "UTF-8")));
            if (replies.isEmpty())
                throw new AssertionError("Unexpected network request");
            return replies.remove(0);
        }
    }
    void checkCatalog(Context c) throws Exception {
        List<Source> src;
        try (InputStream in = c.getAssets().open("start.json")) {
            src = pack(new String(read(in, MB), "UTF-8"));
        }
        ok(src.size() == 3, "multi-source package");
        Fake fail = new Fake(redirect("https://example.org/game.gb"));
        Net isolated = new Net(fail);
        List<Game> offline = src.get(0).fetch(isolated, null, "");
        rejected("unavailable source", () -> src.get(1).fetch(isolated, null, ""));
        ok(fail.urls.size() == 1 && offline.size() == 5 && offline.get(0).available(),
                "other source remains usable, no redirect");
        List<Group> groups =
                filter(Arrays.asList(offline, offline), "wATer", "Alles", Collections.emptySet());
        ok(groups.size() == 1 && groups.get(0).choices.size() == 1,
                "case insensitive search and exact URL deduplication");
        Game another = new Game("Waternet", "GBC", "Independent");
        another.link = "https://test.example/different.gbc";
        ok(filter(Arrays.asList(offline, Arrays.asList(another)), "Waternet", "Alles", Collections.emptySet())
                                .get(0)
                                .choices.size()
                        == 2,
                "distinct versions retained");
        String url = "https://catalog.example/test.json";
        String catalog = "{version:1,games:[{title:'test',system:'GB'}]}";
        ok(detect(isolated, UDB, null).get(0).type.equals("universal"), "detect universal link");
        ok(detect(isolated, "https://catalog.example/api", null).get(0).type.equals("torznab"),
                "detect Torznab before connection");
        ok(detect(new Net(new Fake(json(catalog))), url, null).get(0).type.equals("catalog"),
                "detect online catalogue");
        ok(detect(new Net(new Fake(json("{version:1,sources:[{type:'homebrew',name:'hub'}]}"))), url, null)
                        .get(0)
                        .type.equals("homebrew"),
                "detect online source pack");
        ok(detect(isolated, null, catalog).get(0).type.equals("inline"), "detect local catalogue");
        ok(filter(Arrays.asList(offline), "", "NES", Collections.emptySet()).size() == 1, "system filter");
        ok(filter(Arrays.asList(offline), "", "★", Collections.singleton(offline.get(0).key())).size() == 1,
                "favorites");
        for (String invalid :
                new String[] {"{version:2,sources:[]}", "{version:1,sources:[{type:'run',name:'x'}]}",
                        "{version:1,sources:[{type:'homebrew',name:'x',script:'x'}]}",
                        "{version:1,sources:[{type:'catalog',name:'x',url:'https://test.org/file.nds'}]}",
                        "{version:1,sources:[{type:'catalog',name:'x',url:'https://test.org/"
                                + "games.json?key=x'}]}"})
            rejected("invalid package", () -> pack(invalid));
        rejected("reject ROM type from metadata endpoint",
                ()
                        -> new Net(new Fake(bytes("game")))
                                   .meta("https://test.example/games.json", null, "", false));
        Fake custom = new Fake(json("{version:1,games:[{title:'test',system:'NES',link:'" + MAG + "'}]}"));
        Source customSource = pack("{version:1,sources:[{type:'catalog',name:'Private',url:'https://"
                + "catalog.example/test.json'}]}")
                                      .get(0);
        ok(customSource.fetch(new Net(custom), "source-only", "").get(0).link.equals(MAG)
                        && custom.bearers.get(0).equals("source-only"),
                "private catalogue with own bearer");
        String xml = "<rss "
                + "xmlns:torznab='urn:t'><channel><item><title>A</title><link>https://x.test/file.torrent</"
                + "link></item><item><title>B</title><torznab:attr name='magneturl' value='" + MAG
                + "'/></item></channel></rss>";
        List<Game> games = torznab(xml, "Source");
        ok(games.size() == 1 && games.get(0).title.equals("B"), "Torznab accepts magnets only");
        rejected("no external entities", () -> torznab("<!DOCTYPE foo>" + xml, "Source"));
        Vault v = new Vault(c);
        String id = "catalog:https://tests.invalid/test.json";
        try {
            v.put(id, "test-value");
            ok("test-value".equals(v.get(id))
                            && !c.getSharedPreferences("private", 0).getString(id, "").contains("test-value"),
                    "Android Keystore encrypted round trip");
            ok(v.get("catalog:https://tests.invalid/other.json") == null, "origin and path isolation");
        } finally {
            v.remove(id);
        }
    }
    void checkBox() throws Exception {
        for (String invalid :
                new String[] {"http://x.test/a.gb", "https://x.test/", "https://github.com/x/y/file.nds",
                        "https://x.test/file.exe", "https://x.test/file.apk", "https://x.test/file.torrent",
                        "magnet:?xt=urn:btih:1", "file:///a.gb", "https://user@x.test/file.gb"}) {
            Fake f = new Fake();
            rejected("unsupported link before submission",
                    () -> new Box(new Net(f), FAKE).submit(invalid, null));
            if (!f.urls.isEmpty())
                throw new AssertionError();
        }
        Fake f = new Fake(result("{}"), result("[{hash:'" + HASH + "'}]"), result("[]"),
                result("{torrent_id:3}"),
                result("{id:3,progress:0.31,download_finished:false,download_present:false}"), result(READY),
                result("'https://a.tb-cdn.io/test'"), redirect("https://b.tb-cdn.earth/game.gb"),
                bytes("TEST"));
        Box b = new Box(new Net(f), FAKE);
        b.verify();
        ok(f.urls.get(0).startsWith(API + "user/me?") && f.bearers.get(0).equals(FAKE),
                "validate account only at API");
        ok(b.cached(MAG) && !b.cached(MAG), "single selected magnet cache hit and miss");
        Box.Ref ref = b.submit(MAG, null);
        ok(!ref.web && ref.id == 3 && f.forms.get(3).contains("multipart/form-data")
                        && f.forms.get(3).contains(MAG),
                "multipart torrent submission");
        Box.State st = b.state(ref);
        ok(!st.ready && st.percent == 31, "uncached waiting state");
        st = b.state(ref);
        ok(st.ready && st.files.size() == 1 && st.files.get(0).id == 0,
                "single safe file, excludes infected, zipped and APK");
        Box.Item item = st.files.get(0);
        try (Reply file = b.open(ref, item)) {
            ok(new String(read(file.in, 10), "UTF-8").equals("TEST"), "two verified CDN hosts");
        }
        ok(f.urls.get(6).contains("torrent_id=3&file_id=0&zip_link=false&redirect=false&token=")
                        && f.bearers.get(6) == null,
                "file-specific ticket");
        ok(f.bearers.get(7) == null && f.bearers.get(8) == null && !f.urls.get(7).contains(FAKE)
                        && !f.urls.get(8).contains(FAKE),
                "no bearer or token on CDN");
        for (String suffix : new String[] {"cx", "io", "pw", "sh", "st", "to", "earth"})
            ok(cdn("https://test.tb-cdn." + suffix + "/file", FAKE) != null, "verified suffix " + suffix);
        for (String bad : new String[] {"http://a.tb-cdn.io/file", "https://a.tb-cdn.io.example.org/file",
                     "https://a.tb-cdn.io@evil.com/file", "https://eviltb-cdn.io/file",
                     "https://a.tb-cdn.io:8080/file", "https://api.torbox.app/file",
                     "https://example.com/file", "https://a.tb-cdn.io/file?token=" + FAKE}) {
            Fake r = new Fake(result("'https://a.tb-cdn.sh/file'"), redirect(bad));
            rejected("redirect blocked", () -> new Box(new Net(r), FAKE).open(ref, item));
            if (r.urls.size() != 2)
                throw new AssertionError();
        }
        Fake first = new Fake(result("'https://example.org/other.gb'"));
        rejected("untrusted first hop", () -> new Box(new Net(first), FAKE).open(ref, item));
        Fake ar = new Fake(redirect("https://a.tb-cdn.io/file"));
        rejected("API redirect never followed", () -> new Box(new Net(ar), FAKE).open(ref, item));
        Fake wrong = new Fake(result("'https://a.tb-cdn.sh/file'"), json("{}"));
        rejected("no JSON as ROM", () -> new Box(new Net(wrong), FAKE).open(ref, item));
        Fake down = new Fake(new Reply(429, null, null, 0, new ByteArrayInputStream(new byte[0])));
        rejected("rate limit and no fallback",
                () -> new Box(new Net(down), FAKE).submit("https://example.com/test.gb", null));
        Fake web = new Fake(result("{webdownload_id:3}"), result(READY), result("'https://x.tb-cdn.cx/path'"),
                bytes("WEB!"));
        Box w = new Box(new Net(web), FAKE);
        Box.Ref wr = w.submit("https://example.com/game.gb", null);
        ok(wr.web && web.forms.get(0).startsWith("application/x-www-form-urlencoded link=https%3A")
                        && web.urls.size() == 1,
                "direct candidate submitted only to API");
        try (Reply file = w.open(wr, w.state(wr).files.get(0))) {
            ok(web.urls.get(2).contains("webdl/requestdl?web_id=3&file_id=0") && file.size == 4,
                    "webdownload_id to web_id");
        }
        Fake torrent = new Fake(result("{torrent_id:3}"));
        new Box(new Net(torrent), FAKE).submit("", utf("d4:infodee"));
        ok(torrent.forms.get(0).contains("name=\"file\"") && torrent.urls.size() == 1,
                "local torrent upload only to API");
        Fake git = new Fake(result("{webdownload_id:7}"));
        List<String> heads = new ArrayList<>();
        new Box(new Net(git, u -> {
            heads.add(u.toString());
            return TEMP;
        }), FAKE).submit(ASSET, null);
        ok(heads.equals(Collections.singletonList(ASSET)) && git.urls.size() == 1
                        && git.urls.get(0).startsWith(API) && git.forms.get(0).contains(enc(TEMP)),
                "GitHub HEAD metadata only, signed link to TorBox");
        for (String bad :
                new String[] {TEMP.replace("githubusercontent.com", "githubusercontent.com.evil.test"),
                        TEMP.replace("2099", "2000"), TEMP.replace("test.nds", "test.exe")}) {
            rejected("invalid or expired asset",
                    () -> new Box(new Net(new Fake(), u -> bad), FAKE).submit(ASSET, null));
        }
        Fake auth = new Fake(result("{code:'123456'}"), json("{success:false,error:'DEVICE_CODE_NOT_USED'}"),
                result("{access_token:'test'}"));
        Box device = new Box(new Net(auth), null);
        ok(device.start().getString("code").equals("123456") && device.redeem("device") == null
                        && device.redeem("device").equals("test"),
                "device code flow with pending answer");
        Fake lib = new Fake(result("[" + READY + "]"));
        List<Game> personal = library(new Box(new Net(lib), FAKE).library(true, 100), true);
        ok(personal.size() == 1 && personal.get(0).ref.web && lib.urls.get(0).endsWith("offset=100"),
                "personal library page and file");
    }
    void checkStorage(Context c) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        Files.copy(bytes("TEST"), 4, o, p -> {}, "sample.gb");
        ok(o.size() == 4, "exact length");
        rejected("unexpected ZIP", () -> Files.validate(new byte[] {80, 75, 3, 4}, 4, "game.gb"));
        rejected("HTML response", () -> Files.validate(utf("<html>"), 6, "game.gb"));
        rejected("wrong size", () -> Files.copy(bytes("TEST"), 8, o, p -> {}, "sample.gb"));
        rejected("short unknown-length stream",
                ()
                        -> Files.copy(new Reply(200, null, null, -1, new ByteArrayInputStream(utf("xy"))), 4,
                                o, p -> {}, "sample.gb"));
        rejected("low storage", () -> Files.space(400, 200));
        rejected("remote tree", () -> Files.directory(Uri.parse("content://cloud.test/tree/123")));
        ok(new Box.Item(new JSONObject("{name:'Disc.iso',size:5368709120,id:1}")).size > Integer.MAX_VALUE,
                "5 GiB disc size");
        if ("yes".equals(opts.getString("saf"))) {
            String path = c.getSharedPreferences("deck", 0).getString("map.GB", "");
            Uri tree = Uri.parse(path);
            if (!"primary:Documents/DuoDeckTest".equals(
                        android.provider.DocumentsContract.getTreeDocumentId(tree)))
                throw new AssertionError("test folder only");
            String name = "test-" + UUID.randomUUID() + ".gb";
            Box.Item item = new Box.Item(new JSONObject().put("name", name).put("size", 4).put("id", 0));
            ContentResolver cr = c.getContentResolver();
            Files.checkSpace(cr, tree, 4);
            rejected("cancelled SAF transfer",
                    () -> Files.save(cr, tree, item, bytes("TEST"), p -> { throw new IOException(); }));
            Files.save(cr, tree, item, bytes("TEST"), p -> {});
            Uri saved = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                    tree, "primary:Documents/DuoDeckTest/" + name);
            try (InputStream in = cr.openInputStream(saved)) {
                ok(Arrays.equals(read(in, 10), utf("TEST")), "SAF write, rename and readback");
                rejected("no overwrite", () -> Files.save(cr, tree, item, bytes("TEST"), p -> {}));
            } finally {
                android.provider.DocumentsContract.deleteDocument(cr, saved);
            }
        }
    }
    void awaitUi(java.util.function.BooleanSupplier ready, String stage) {
        long end = SystemClock.elapsedRealtime() + 8000;
        while (SystemClock.elapsedRealtime() < end) {
            boolean[] yes = {false};
            runOnMainSync(() -> yes[0] = ready.getAsBoolean());
            if (yes[0])
                return;
            SystemClock.sleep(80);
        }
        throw new AssertionError(stage);
    }
    void tapChoice(Main m, int i) {
        runOnMainSync(() -> {
            android.widget.ListView l = m.current.getListView();
            l.performItemClick(l.getChildAt(i), i, l.getAdapter().getItemId(i));
        });
        waitForIdleSync();
    }
    void press(Main m, int code) {
        m.key(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
        m.key(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
    }
    boolean visibleRow(Main m, int i) {
        if (m.current == null || !m.current.isShowing())
            return false;
        android.widget.ListView l = m.current.getListView();
        return l != null && l.hasFocus() && l.getSelectedItemPosition() == i && l.getSelectedView() != null
                && l.getSelectedView().isShown();
    }
    void checkDialogFocus(Main m) {
        // Use the real framework dialogs and keys, with no side effects on user data.
        int[] picked = {-1, 0, 0};
        setInTouchMode(true);
        runOnMainSync(() -> m.menu("Test", Arrays.asList("Eerste", "Tweede", "Derde"), i -> {
            picked[0] = i;
            picked[1]++;
            m.confirm("Controle", "Alleen voor deze test", "Bevestigen", () -> picked[2]++);
        }));
        awaitUi(() -> visibleRow(m, 0), "first row visible after touch");
        ok(true, "touch-mode list gets visible focus before A");
        if (m.dual()) {
            runOnMainSync(() -> {
                Remote r = (Remote) m.second.getChildAt(0);
                ok(r.isFocusableInTouchMode() && r.isFocused(), "companion keeps key focus");
                android.view.ViewGroup card = (android.view.ViewGroup) r.getChildAt(0);
                android.view.ViewGroup arrows = (android.view.ViewGroup) card.getChildAt(1);
                arrows.getChildAt(2).performClick();
            });
        } else
            runOnMainSync(() -> press(m, 20));
        awaitUi(() -> visibleRow(m, 1), "row two selected");
        runOnMainSync(() -> {
            ok(!m.dual() || ((Remote) m.second.getChildAt(0)).position == 1,
                    "list and controller agree on second option");
        });
        // Inject through the actual input dispatcher, including ViewRoot's touch-mode transition.
        long t = SystemClock.uptimeMillis();
        sendKeySync(new android.view.KeyEvent(t, t, android.view.KeyEvent.ACTION_DOWN, 96, 0));
        sendKeySync(new android.view.KeyEvent(
                t, SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_DOWN, 96, 1));
        sendKeySync(new android.view.KeyEvent(
                t, SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_UP, 96, 0));
        awaitUi(() -> picked[1] != 0, "A activated selected item");
        waitForIdleSync();
        ok(picked[0] == 1 && picked[1] == 1,
                "one A gesture with repeat activates precisely the visible row once");
        runOnMainSync(() -> {
            ok(m.current != null && m.current.isShowing() && m.current.getListView() == null
                            && picked[2] == 0,
                    "no implicit confirmation of follow-up dialog");
            press(m, 97);
        });
        waitForIdleSync();
        runOnMainSync(() -> ok(m.current == null && picked[2] == 0, "B dismisses without confirming"));
        setInTouchMode(true);
        runOnMainSync(m::search);
        waitForIdleSync();
        runOnMainSync(() -> {
            ok(m.current.getCurrentFocus() instanceof android.widget.EditText,
                    "input retains editor focus in touch mode");
            press(m, 97);
        });
        waitForIdleSync();
    }
    void checkWelcome(Main m) {
        runOnMainSync(m::welcome);
        waitForIdleSync();
        runOnMainSync(() -> {
            AlertDialog d = m.current;
            ok(d.getButton(-3).getLeft() < d.getButton(-2).getLeft()
                            && d.getButton(-2).getLeft() < d.getButton(-1).getLeft(),
                    "primary welcome order");
            android.view.ViewGroup remote = (android.view.ViewGroup) m.second.getChildAt(0);
            android.view.ViewGroup card = (android.view.ViewGroup) remote.getChildAt(0);
            android.view.ViewGroup actions =
                    (android.view.ViewGroup) card.getChildAt(card.getChildCount() - 1);
            for (int i = 0; i < 3; i++) {
                android.widget.TextView button = (android.widget.TextView) actions.getChildAt(i);
                ok(button.getText().equals(d.getButton(i - 3).getText()),
                        "same welcome action on both screens #" + (i + 1));
            }
            actions.getChildAt(1).performClick();
        });
        waitForIdleSync();
        runOnMainSync(() -> ok(m.current == null, "Later via second screen dismisses welcome"));
    }
    void checkNavigation(Main m) {
        runOnMainSync(() -> {
            List<Group> old = m.rows;
            int index = m.index;
            String saved = m.prefs.getString("last", null);
            if (m.current != null)
                m.current.dismiss();
            try {
                DeckView grid = m.shelf();
                int count = grid.per();
                ok(grid.grid() && grid.cols >= 4 && grid.lines >= 2, "real grid measured");
                if ("yes".equals(opts.getString("dual"))) {
                    ok(m.dual()
                                    && m.second.getDisplay().getDisplayId()
                                            != m.primary.getDisplay().getDisplayId(),
                            "distinct Android displays");
                    ok(grid.oldW == 1280 && grid.oldH == 960 && count == 15,
                            "1280 x 960 grid has 5 x 3 tiles");
                    ok(m.primary.oldW == 1920 && m.primary.oldH == 1080 && m.primary.mode == 1,
                            "1920 x 1080 detail screen");
                }
                List<Game> games = new ArrayList<>();
                games.add(new Game("Same DS", "DS", "Test"));
                games.add(new Game("Same 3DS", "3DS", "Test"));
                for (int i = 2; i < count * 9 + grid.cols + 2; i++)
                    games.add(new Game("Test " + i, "GB", "Test"));
                m.rows =
                        Catalog.filter(Collections.singletonList(games), "", "Alles", Collections.emptySet());
                m.focus = -1;
                m.index = 0;
                grid.refresh();
                ok(grid.ambiguous.contains("same"), "display console on matching shortened titles");
                press(m, 22);
                press(m, 20);
                ok(m.index == grid.cols + 1, "right, down by number of columns");
                press(m, 19);
                press(m, 21);
                ok(m.index == 0, "up, left to first tile");
                press(m, 104);
                press(m, 21);
                ok(m.index == 0 && m.focus == -1, "first page remains valid");
                for (int i = 0; i < 9; i++) press(m, 105);
                ok(m.index == 9 * count && grid.first == 9 * count, "page ten reached using R2");
                m.pick(9 * count + grid.cols - 1, false);
                press(m, 20);
                ok(m.index == m.rows.size() - 1 && m.focus == -1,
                        "down from edge clamps to last tile in short row");
                press(m, 105);
                press(m, 22);
                ok(m.index == m.rows.size() - 1, "cannot select empty tile beyond last result");
                press(m, 20);
                Set<Integer> dock = new HashSet<>();
                for (int i = 0; i < 5; i++) {
                    dock.add(m.focus);
                    press(m, 22);
                }
                ok(dock.equals(new HashSet<>(Arrays.asList(0, 1, 2, 3, 4))),
                        "entire bottom toolbar accessible from partial last row");
                press(m, 19);
                ok(m.focus == -1 && m.index == games.size() - 1, "up restores previous tile");
                press(m, 20);
                press(m, 97);
                ok(m.focus == -1, "B leaves toolbar");
                press(m, 104);
                ok(grid.page() == 8, "L2 returns to previous page");
                press(m, 96);
                ok(m.current != null && m.current.isShowing() && m.current.getListView() != null,
                        "A opens game versions");
                if (m.dual())
                    ok(m.second.getChildAt(0) instanceof Remote, "touch companion bound to game selection");
                press(m, 97);
                ok(!m.current.isShowing(), "B closes game sheet");
                press(m, 99);
                ok(m.current.isShowing() && m.current.getButton(-1) != null, "X opens search input");
                press(m, 97);
                press(m, 109);
                ok(m.current.isShowing() && m.current.getButton(-1) != null, "Select opens downloads");
                press(m, 97);
                press(m, 108);
                ok(m.current.isShowing() && m.current.getListView().getCount() >= 7, "Start opens settings");
                press(m, 97);
                Game g = games.get(0);
                g.version = "1.1";
                ok("v1.1".equals(g.release().split("·")[1].trim()) && Main.size(32768).contains("32,77 kB"),
                        "Dutch size and version in game selection");
                g.version = "v2.0";
                ok(!g.release().contains("vv"), "version prefix not duplicated");
            } finally {
                if (m.current != null)
                    m.current.dismiss();
                m.rows = old;
                m.index = index;
                m.focus = -1;
                m.prefs.edit().putString("last", saved).apply();
                m.primary.refresh();
                if (m.dual())
                    m.second.refresh();
            }
        });
        waitForIdleSync();
    }
    void checkFlow(Context c) throws Exception {
        if (!android.os.Build.MODEL.contains("SDK"))
            throw new AssertionError("emulator only");
        SharedPreferences pref = c.getSharedPreferences("deck", 0);
        Uri tree = Uri.parse(pref.getString("map.GB", ""));
        if (!"primary:Documents/DuoDeckTest".equals(
                    android.provider.DocumentsContract.getTreeDocumentId(tree))
                || pref.contains("jobId") || new Vault(c).has(Vault.ACCOUNT))
            throw new AssertionError("dedicated test profile required");
        String history = pref.getString("history", null);
        String testName = "flow-" + UUID.randomUUID() + ".gb";
        String answer = READY.replace("test.gb", testName);
        Fake f = new Fake(result("{}"), result("{webdownload_id:3}"), result(answer),
                result("'https://a.tb-cdn.io/test'"), redirect("https://b.tb-cdn.to/file"), bytes("TEST"));
        Main m = (Main) startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            awaitUi(() -> m.pending == 0 && m.started, "catalogue ready");
            checkNavigation(m);
            checkDialogFocus(m);
            if ("yes".equals(opts.getString("dual")))
                checkWelcome(m);
            Game g = new Game("Flow", "GB", "Test");
            g.link = "https://example.org/test.gb";
            runOnMainSync(() -> {
                m.net = new Net(f);
                m.candidate(g, null);
            });
            awaitUi(() -> m.current != null && m.current.getListView() != null, "choose login");
            tapChoice(m, 1);
            awaitUi(()
                            -> m.current != null
                            && m.current.getCurrentFocus() instanceof android.widget.EditText,
                    "input");
            runOnMainSync(() -> {
                ((android.widget.EditText) m.current.getCurrentFocus()).setText(FAKE);
                m.current.getButton(-1).performClick();
            });
            awaitUi(()
                            -> m.vault.has(Vault.ACCOUNT) && m.current != null
                            && m.current.getButton(-1).getText().toString().equals("Naar TorBox"),
                    "resume and confirm");
            ok(f.urls.size() == 1 && f.urls.get(0).contains("user/me"),
                    "account linked, choice resumed without automatic submission");
            runOnMainSync(() -> m.current.getButton(-1).performClick());
            awaitUi(()
                            -> m.job != null && m.job.ready != null && m.current != null
                            && m.current.getListView() != null,
                    "file selection");
            ok(f.urls.size() == 3, "explicit action, then create and status only");
            tapChoice(m, 0);
            awaitUi(()
                            -> m.current != null
                            && "Opslaan".contentEquals(m.current.getButton(-1).getText()),
                    "save confirmation");
            ok(f.urls.size() == 3, "no requestdl before confirming save");
            runOnMainSync(() -> m.current.getButton(-1).performClick());
            awaitUi(()
                            -> m.job == null && pref.getString("history", "").contains(testName),
                    "download complete");
            Uri saved = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                    tree, "primary:Documents/DuoDeckTest/" + testName);
            try (InputStream in = c.getContentResolver().openInputStream(saved)) {
                ok(Arrays.equals(read(in, 10), utf("TEST")) && f.urls.size() == 6 && f.bearers.get(5) == null,
                        "complete flow, CDN redirect through to SAF readback");
            } finally {
                android.provider.DocumentsContract.deleteDocument(c.getContentResolver(), saved);
            }
        } finally {
            runOnMainSync(() -> {
                if (m.job != null)
                    m.job.clear();
                m.vault.remove(Vault.ACCOUNT);
                pref.edit().putString("history", history).commit();
                m.finish();
            });
        }
    }
    void checkOnline() throws Exception {
        Net net = new Net(Net.HTTPS);
        List<Game> ud = universal(new JSONArray(net.meta(UDB, null, "", false)), "DB");
        ok(ud.size() > 80, "live Universal-DB metadata");
        ok(net.resolveRelease(https("https://github.com/0rientd/2048-port-3ds/releases/download/v1.1.1/"
                                      + "2048-port-3ds.3dsx"))
                        .startsWith("https://release-assets.githubusercontent.com/"),
                "live GitHub HEAD metadata only");
        List<Game> hh = hub(new JSONObject(net.meta(HUB, null, "Waternet", false)), "HH");
        ok(!hh.isEmpty() && hh.get(0).available(), "live Homebrew Hub search");
        JSONObject page = new JSONObject(net.meta(HUB, null, "", false, 2));
        ok(page.getInt("page_current") == 2, "live Homebrew Hub page 2");
    }
}
