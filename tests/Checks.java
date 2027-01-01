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
    static boolean emulator() {
        return ("ranchu".equals(Build.HARDWARE) || "goldfish".equals(Build.HARDWARE))
                && Build.MODEL.toUpperCase(java.util.Locale.ROOT).contains("SDK");
    }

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
            Systems.init(c);
            if (opts.containsKey("folderReopen")) {
                RomFolderChecks.retainedRoot(this, c);
                finishPassed();
                return;
            }
            if ("restore".equals(opts.getString("safFixture"))) {
                SharedPreferences p = Transfer.prefs(c);
                if (!Checks.emulator() || new Vault(c).has(Vault.ACCOUNT)
                        || p.contains("jobId") || p.contains("map.GB"))
                    throw new AssertionError("isolated empty test mapping required");
                // A failed instrumentation process can die before the fixture's finally block.
                // Restore only the existing grant for this exact emulator test folder.
                Uri test = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FDuoDeckTest");
                Systems.granted(c.getContentResolver(), test);
                log.append("\nFIXTURE nonemptyQuery=").append(!p.getString("query", "").isEmpty());
                ok(p.edit().putString("map.GB", test.toString()).commit(), "restored dedicated emulator test folder");
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("ota"))) {
                new Advanced(this).ota(c);
                return;
            }
            Guide.init(c);
            ArchiveOrder.init(c.getAssets());
            if (opts.containsKey("variants")) {
                new VariantChecks(this).run(c, opts.getString("variants"));
                finishPassed();
                return;
            }
            if (opts.containsKey("language")) {
                new LanguageChecks(this).run(c, opts.getString("language"));
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("extraUI"))) {
                new ExtraTrial(this).test(c);
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("extra"))) {
                ExtraChecks folders = new ExtraChecks(this);
                folders.unit(c);
                if ("yes".equals(opts.getString("saf"))) {
                    Uri testRoot = Uri.parse(Transfer.prefs(c).getString("map.GB", ""));
                    new PlatformChecks(this).saf(c, testRoot);
                    folders.saf(c, testRoot);
                }
                finishPassed();
                return;
            }
            if (opts.containsKey("index")) {
                new SearchTrial(this).run(c, opts.getString("index"));
                finishPassed();
                return;
            }
            if (opts.containsKey("archive")) {
                if ("unit".equals(opts.getString("archive")))
                    new ArchiveChecks(this).unit(c);
                else
                    new ArchiveTrial(this).run(c, opts.getString("archive"));
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("searchperf"))) {
                new SearchCost(this).run();
                finishPassed();
                return;
            }
            if (opts.containsKey("catalogues")) {
                CatalogueProbe probe = new CatalogueProbe(this);
                if ("indexes".equals(opts.getString("catalogues")))
                    probe.indexes(opts.getString("systems"));
                else if ("covers".equals(opts.getString("catalogues")))
                    probe.covers(opts.getString("oneSource"));
                else if ("reach".equals(opts.getString("catalogues")))
                    probe.reach(opts.getString("oneSource"), opts.getString("systems"));
                else if ("metadata".equals(opts.getString("catalogues")))
                    probe.metadata();
                else if ("extra".equals(opts.getString("catalogues")))
                    probe.extra();
                else if ("span".equals(opts.getString("catalogues")))
                    probe.span(opts.getString("oneSource"));
                else
                    probe.run(opts.getString("oneSource"), "full".equals(opts.getString("catalogues")));
                finishPassed();
                return;
            }
            if (opts.containsKey("sourceUI")) {
                new SourceFlow(this).run(c, "live".equals(opts.getString("sourceUI")));
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("blueroms"))) {
                new BlueRomsChecks(this).unit(c);
                if ("yes".equals(opts.getString("bluelive")))
                    new BlueRomsChecks(this).live();
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("blueromsui"))) {
                Main m = (Main) startActivitySync(
                        new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                awaitUi(() -> m.started && m.prefs != null && m.pending == 0, "app ready for BlueRoms integration");
                new BlueRomsChecks(this).unit(c);
                new BlueRomsChecks(this).navigation(m);
                new BlueRomsChecks(this).reload(m);
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("romsources"))) {
                RomSourcesChecks rs = new RomSourcesChecks(this);
                rs.unit(c);
                new RobustChecks(this).unit(c);
                if ("yes".equals(opts.getString("romsourceslive")))
                    rs.live();
                finishPassed();
                return;
            }
            if (Checks.emulator()) {
                SharedPreferences sp = Transfer.prefs(c);
                SharedPreferences.Editor ed = sp.edit()
                        .putBoolean("on." + BlueRoms.ID, true)
                        .putBoolean("on." + HexRom.ID, true)
                        .putBoolean("on." + ConsoleRoms.ID, true)
                        .putBoolean("on." + Retrostic.ID, true)
                        .putBoolean("on." + Ps2Chd.ID, true)
                        .putBoolean("on." + RomsFun.ID, false)
                        .putBoolean("on." + InternetArchive.ID, false)
                        .putBoolean("on." + EdgeEmu.ID, false)
                        .putBoolean("on." + RomsPure.ID, false)
                        .putBoolean("on." + MdkArcade.ID, false)
                        .putString("downloadMethod", DownloadMethod.AUTO)
                        .putBoolean("hideOwned", false)
                        .putBoolean("wifiOnly", false)
                        .putBoolean("listView", false)
                        .putBoolean("unzip", true)
                        .remove("keep.GBA")
                        .remove("keep.MAME")
                        .putInt("regionPref", 0)
                        .putInt("libSort", 0)
                        .putInt("sort", 0)
                        .putInt("theme", 2)
                        .putInt("inktkleur", 0)
                        .putString("recentSearches", "[]")
                        .putString("genreFilter", "")
                        .putString("filter", "Alles");
                if (sp.getString("map.GB", "").contains("DuoDeckTest")) {
                    if (FAKE.equals(new Vault(c).get(Vault.ACCOUNT)))
                        new Vault(c).remove(Vault.ACCOUNT);
                    if (!new Vault(c).has(Vault.ACCOUNT))
                        ed.remove("jobId").remove("local:GB flow");
                }
                ed.commit();
                Transfer.recover(c);
            }
            if (opts.getString("beeld") != null) {
                Main m = (Main) startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                // slow sources may take their time here: the pictures need the full shelf
                for (int i = 0; i < 160 && !(m.started && m.pending == 0 && !m.rows.isEmpty()); i++)
                    SystemClock.sleep(250);
                awaitUi(() -> m.started && m.prefs != null && m.pending == 0 && !m.rows.isEmpty(), "app ready for pictures");
                Beeldproef b = new Beeldproef(this, m, opts.getString("beeld"), "yes".equals(opts.getString("vers")));
                b.loop();
                ok(b.anders.size() < 12, "pictures taken; to compare with their /vers: " + b.anders);
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("lijst"))) {
                // only the list of the shop and the way to the Bibliotheek, to try one thing quickly
                Main m = (Main) startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                String gb = Transfer.prefs(c).getString("map.GB", null), map = Transfer.prefs(c).getString("map." + Systems.ROOT, null);
                // a source that is down only gives up after a while
                for (int i = 0; i < 160 && !(m.started && m.pending == 0); i++)
                    SystemClock.sleep(250);
                awaitUi(() -> m.started && m.current == null && m.pending == 0, "app ready for the list");
                try {
                    m.prefs.edit().remove("map.GB").remove("map." + Systems.ROOT).commit();
                    new LijstChecks(this).live(m);
                    new VoorraadChecks(this).live(m);
                } finally {
                    m.prefs.edit().putString("map.GB", gb).putString("map." + Systems.ROOT, map).commit();
                }
                finishPassed();
                return;
            }
            if ("yes".equals(opts.getString("phone"))) {
                new PhoneChecks(this).run(c);
                finishPassed();
                return;
            }
            new StoreChecks(this).contracts(c);
            new PlatformChecks(this).unit(c);
            new WegChecks(this).unit(c);
            new UitgaveChecks(this).unit();
            new PaginaChecks(this).unit(c);
            new BiebChecks(this).unit(c);
            new DubbelChecks(this).unit(c);
            new MotorChecks(this).unit(c);
            new MagnetChecks(this).contracts();
            new BlueRomsChecks(this).unit(c);
            new RomSourcesChecks(this).unit(c);
            new RobustChecks(this).unit(c);
            new ArchiveChecks(this).unit(c);
            checkCatalog(c);
            checkAddonsUnit(c);
            new ExtraChecks(this).unit(c);
            checkPrenten(c);
            checkBox();
            DavChecks.run(this);
            checkNew(c);
            checkStorage(c);
            new Advanced(this).run(c);
            if ("yes".equals(opts.getString("live")))
                checkOnline();
            if ("yes".equals(opts.getString("bluelive")))
                new BlueRomsChecks(this).live();
            if ("yes".equals(opts.getString("github")))
                new Advanced(this).githubLive(c);
            if ("yes".equals(opts.getString("flow")))
                checkFlow(c);
            finishPassed();
        } catch (Throwable failure) {
            Bundle b = new Bundle();
            b.putString("stream",
                    log + "\nFAILED " + failure.getClass().getSimpleName() + " at "
                            + failure.getStackTrace()[0]
                            + (failure.getMessage() != null ? " " + failure.getMessage() : "")
                            + (failure.getCause() == null ? ""
                                                          : " cause " + failure.getCause().getClass().getSimpleName()
                                                                  + " " + failure.getCause().getMessage()
                                                                  + " at "
                                                                  + (failure.getCause().getStackTrace().length == 0
                                                                                ? "?"
                                                                                : failure.getCause().getStackTrace()[0])));
            finish(1, b);
        }
    }
    void finishPassed() {
        Bundle b = new Bundle();
        b.putString("stream", log + "\nOK " + count + " tests\n");
        finish(-1, b);
    }
    static final String FAKE = "test-only-placeholder", HASH = "0123456789012345678901234567890123456789",
                        MAG = "magnet:?xt=urn:btih:" + HASH;
    static final String ASSET = "https://github.com/example/game/releases/download/v1/test.nds";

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
        Game one = new Game("Waternet", "GB", "BlueRoms");
        one.link = "https://test.example/one.gb";
        Game two = new Game("Waternet", "GBC", "Independent");
        two.link = "https://test.example/two.gbc";
        Game nes = new Game("Solar", "NES", "Test");
        nes.link = "https://test.example/solar.nes";
        List<Game> offline = Arrays.asList(one, nes);
        List<Group> groups =
                filter(Arrays.asList(offline, offline), "wATer", "Alles", Collections.emptySet());
        ok(groups.size() == 1 && groups.get(0).choices.size() == 1,
                "case insensitive search and exact URL deduplication");
        Game another = new Game("Waternet", "GB", "Independent");
        another.link = "https://test.example/different.gb";
        ok(filter(Arrays.asList(offline, Arrays.asList(another)), "Waternet", "Alles", Collections.emptySet())
                        .get(0).choices.size() == 2,
                "distinct versions retained");
        ok(filter(Arrays.asList(offline), "", "NES", Collections.emptySet()).size() == 1, "system filter");
        ok(filter(Arrays.asList(offline), "", "★", Collections.singleton(one.key())).size() == 1,
                "favorites");
        // every genre that the sources use has a page of its own; only "Misc" and "Other" say nothing
        for (String rij : new String[] {"Action:actie", "Adventure:avontuur", "Action · Adventure:avontuur", "Compilation:museum",
                     "DLC · Add-on:museum", "Special edition:museum", "Educational:klas", "Gambling:casino", "Puzzle:blokken",
                     "Racing · Driving:race", "Role-playing (RPG):kasteel", "Simulation:modelbaan", "Simulator:modelbaan", "Sports:sport",
                     "Strategy · tactics:kaart", "Simulation Strategy:kaart", "Arcade:speelhal", "Action Arcade:speelhal", "Pinball:speelhal",
                     "Beat \u2019em Up:arena", "Fighting:arena", "Board Game:blokken", "Card Game:blokken", "Fan-made:werkbank", "Hack:werkbank",
                     "Homemade:werkbank", "Horror:spook", "Maze:doolhof", "Music:podium", "Rhythm:podium", "Open world:stad", "Open-world:stad",
                     "Platformer:heuvels", "Shooter:leger", "Stealth:leger", "Anime:bloesem", "Family:kermis", "Party:kermis", "Fantasy:kasteel",
                     "Flight:wolken", "Hack-and-slash:slagveld", "Sandbox:speeltuin", "Sci-fi:toekomst", "Survival:overleven", "Wrestling:sport",
                     "Misc:winkel", "Other:winkel"}) {
            Game spel = new Game("Xyzzy", "PS2", "Test");
            int punt = rij.lastIndexOf(':');
            spel.hexrom = new HexRom.Offer("Xyzzy", "PS2", "xyzzy", "", rij.substring(0, punt));
            ok(Decor.soort(spel).equals(rij.substring(punt + 1)), "scenery for the genre " + rij);
        }
        Game later = new Game("Xyzzy", "PS2", "Test");
        String eerst = Decor.soort(later);
        later.hexrom = new HexRom.Offer("Xyzzy", "PS2", "xyzzy", "", "Racing");
        ok("winkel".equals(eerst) && "race".equals(Decor.soort(later)), "scenery follows details that arrive later");
        for (String titel : new String[] {"", "???", "The Legend of Zelda: Link's Awakening", "Pok\u00e9mon \u00c9meraude (Europe) [!]",
                     "FINAL FANTASY VII - Disc 2 of 3", "Assassin\u2019s Creed III", "Stra\u00dfe & \u00d6l_2.0",
                     "\u30dd\u30b1\u30c3\u30c8\u30e2\u30f3\u30b9\u30bf\u30fc \u30d4\u30ab\u30c1\u30e5\u30a6", "\u0130stanbul Kebab",
                     "Kelvin \u212a and \u2167", "\uff26\uff15\uff11 \u00bd", "Tab\there\u00a0there", "A-Train `99 'n' more"})
            ok(Store.normalize(titel).equals(java.text.Normalizer
                            .normalize(titel.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                            .replaceAll("\\p{M}+", "").replaceAll("[^\\p{L}\\p{N}]", "")),
                    "title folding unchanged for " + titel);
        SharedPreferences rijPrefs = c.getSharedPreferences("deck", 0);
        String rijWas = rijPrefs.getString("downloadQueueV2", null);
        try {
            rijPrefs.edit().remove("downloadQueueV2").commit();
            DownloadQueue.add(c, DownloadQueue.Entry.fromGame(one, one.title, one.system, "memo:one", DownloadMethod.AUTO, true, ""));
            List<DownloadQueue.Entry> gelezen = DownloadQueue.all(c);
            gelezen.clear();
            ok(DownloadQueue.all(c).size() == 1 && DownloadQueue.size(c) == 1,
                    "changing a returned queue does not change the queue that is kept");
            rijPrefs.edit().putString("downloadQueueV2", "[]").commit();
            ok(DownloadQueue.all(c).isEmpty() && !DownloadQueue.hasUnpaused(c), "a queue written elsewhere is read again");
        } finally {
            if (rijWas == null)
                rijPrefs.edit().remove("downloadQueueV2").commit();
            else
                rijPrefs.edit().putString("downloadQueueV2", rijWas).commit();
        }
        for (String invalid : new String[] {"{version:2,sources:[]}",
                "{version:1,sources:[{type:'run',name:'x'}]}",
                "{version:1,sources:[{type:'universal',name:'x'}]}",
                "{version:1,sources:[{type:'blueroms',name:'BlueRoms',script:'x'}]}",
                "{version:1,sources:[{type:'torznab',name:'x',url:'https://test.org/api?key=x'}]}"})
            rejected("invalid package", () -> pack(invalid));
        rejected("reject ROM type from metadata endpoint",
                () -> new Net(new Fake(bytes("game")))
                        .meta("https://test.example/games.json", null, "", false));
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
            // Model a failed preference write which already changed the in-memory map.
            java.util.concurrent.atomic.AtomicInteger writes = new java.util.concurrent.atomic.AtomicInteger();
            Vault full = new Vault(new ContextWrapper(c) {
                @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                    SharedPreferences real = super.getSharedPreferences(name, mode);
                    return (SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                            new Class<?>[]{SharedPreferences.class}, (proxy, method, parameters) -> {
                                Object result = method.invoke(real, parameters);
                                if (!"edit".equals(method.getName())) return result;
                                return java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                                        new Class<?>[]{SharedPreferences.Editor.class}, (editor, op, args) -> {
                                            Object answer = op.invoke(result, args);
                                            if ("commit".equals(op.getName()) && writes.incrementAndGet() == 1) return false;
                                            return answer == result ? editor : answer;
                                        });
                            });
                }
            });
            rejected("failed secure storage write reports the error", () -> full.put(id, "changed-value"));
            ok(writes.get() == 2 && "test-value".equals(v.get(id)), "failed credential change retains previous value");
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
        new Box(new Net(git), FAKE).submit(ASSET, null);
        ok(git.urls.size() == 1 && git.urls.get(0).equals(API + "webdl/createwebdownload")
                        && git.forms.get(0).endsWith("link=" + enc(ASSET)),
                "single GitHub asset URL goes only to TorBox, no source connection");
        for (String bad : new String[] {ASSET.replace("test.nds", "test.apk"), ASSET.replace("/v1/", "/../"),
                     ASSET + "?unsafe=1", ASSET.replace("github.com", "user@github.com")})
            rejected("invalid release", () -> new Box(new Net(new Fake()), FAKE).submit(bad, null));
        Fake refused = new Fake(json("{success:false,error:'UNSUPPORTED_SITE'}"));
        rejected("GitHub hoster failure", () -> new Box(new Net(refused), FAKE).submit(ASSET, null));
        ok(refused.urls.size() == 1 && refused.urls.get(0).startsWith(API), "no alternate release route");
        Fake auth = new Fake(result("{code:'123456'}"), json("{success:false,error:'DEVICE_CODE_NOT_USED'}"),
                result("{access_token:'test'}"));
        Box device = new Box(new Net(auth), null);
        ok(device.start().getString("code").equals("123456") && device.redeem("device") == null
                        && device.redeem("device").equals("test"),
                "device code flow with pending answer");
        ok(TorBoxSetup.verifyUrl("123456")
                        .equals("https://torbox.app/oauth/device?app=DuoShop&code=123456"),
                "TorBox in-app URL prefills validated 6-digit code on hardcoded host");
        rejected("invalid TorBox code rejected", () -> TorBoxSetup.verifyUrl("12a456"));
        Intent tab = TorBoxSetup.inAppIntent("https://torbox.app/oauth/device?app=DuoShop&code=123456", false);
        ok(tab.getExtras() != null
                        && tab.getExtras().containsKey("android.support.customtabs.extra.SESSION")
                        && Intent.ACTION_VIEW.equals(tab.getAction()),
                "TorBox login uses an in-app Custom Tab overlay intent");
        rejected("untrusted TorBox redirect rejected",
                () -> TorBoxSetup.inAppIntent("https://evil.example/oauth/device?code=123456", false));
        Fake lib = new Fake(result("[" + READY + "]"));
        List<Game> personal = library(new Box(new Net(lib), FAKE).library(true, 100), true);
        ok(personal.size() == 1 && personal.get(0).ref.web && lib.urls.get(0).endsWith("offset=100"),
                "personal library page and file");
        String cleaned = Updates.formatNotes("## DuoShop 0.7.0.2\n> Direct *bijwerken*\n- **Retro UI** (\\#F3F0E8\\) & `Chakra Petch`\n* Tweede punt");
        ok(!cleaned.contains("##") && !cleaned.contains("**") && !cleaned.contains("`") && !cleaned.contains("\\")
                        && !cleaned.contains("> ") && !cleaned.contains("*bijwerken*")
                        && cleaned.contains("DuoShop 0.7.0.2\n\nDirect bijwerken\n• Retro UI (#F3F0E8) & Chakra Petch\n• Tweede punt"),
                "update notes strip raw Markdown, blockquotes, italics and stray escapes while preserving bullets");
        // Regression 0.7.0.2: Strict Bibliotheek ROM filter (excludes GPU drivers, BIOS, sysdata, saves, shaders)
        ok(OwnedRoms.isNonGameDir("sysdata") && OwnedRoms.isNonGameDir("BIOS")
                        && OwnedRoms.isNonGameDir("GPU drivers") && OwnedRoms.isNonGameDir("Turnip Drivers")
                        && OwnedRoms.isNonGameDir("shader_cache") && OwnedRoms.isNonGameDir("saves")
                        && OwnedRoms.isNonGameDir("nand") && !OwnedRoms.isNonGameDir("Final Fantasy VII"),
                "OwnedRoms excludes sysdata, BIOS, GPU drivers, shaders, saves and nand directories");
        ok(!OwnedRoms.isRomFile("3DS", "Turnip-24.3.0.adpkg.zip")
                        && !OwnedRoms.isRomFile("Switch", "mesa-turnip-v25.0.0.zip")
                        && !OwnedRoms.isRomFile("Switch", "Firmware 19.0.1.zip")
                        && !OwnedRoms.isRomFile("3DS", "boot9.bin")
                        && !OwnedRoms.isRomFile("DS", "bios7.bin")
                        && !OwnedRoms.isRomFile("GBA", "gba_bios.bin")
                        && !OwnedRoms.isRomFile("PS2", "scph-39001.bin")
                        && !OwnedRoms.isRomFile("GC", "IPL.bin")
                        && OwnedRoms.isRomFile("PS1", "Driver (USA).chd")
                        && OwnedRoms.isRomFile("PS2", "FIFA Street (USA).iso")
                        && OwnedRoms.isRomFile("3DS", "The Legend of Zelda - Ocarina of Time 3D (Europe).3ds")
                        && OwnedRoms.isRomFile("Switch", "Super Mario Bros Wonder.nsp")
                        && OwnedRoms.isRomFile("GBA", "Pokemon - Emerald Version (USA).gba"),
                "OwnedRoms blocks GPU drivers, BIOS and firmware while accepting authentic console ROMs (including Driver game)");
        // Regression 0.7.0.2: Library strict metadata matcher (never cross-matches sequels!)
        Game sm64 = new Game("Super Mario 64", "N64", "BlueRoms");
        sm64.picture = "https://www.blueroms.ws/static/game/1/imgs/covers/cover1.jpg";
        Game sm64ds = new Game("Super Mario 64 DS", "N64", "BlueRoms");
        Game fifa1 = new Game("FIFA Street", "PS2", "BlueRoms");
        fifa1.picture = "https://www.blueroms.ws/static/game/2/imgs/covers/cover1.jpg";
        Game fifa2 = new Game("FIFA Street 2", "PS2", "BlueRoms");
        ok(Library.bestMatch("N64", "Super Mario 64 (USA).z64", Arrays.asList(sm64ds, sm64)) == sm64
                        && Library.bestMatch("PS2", "FIFA Street (USA).iso", Arrays.asList(fifa2, fifa1)) == fifa1
                        && Library.bestMatch("PS2", "FIFA Street (USA).iso", Collections.singletonList(fifa2)) == null,
                "Library.bestMatch matches exact titles with cover metadata while guarding against sequel mismatches");
        ok(Transfer.Task.formatSpeed(0).isEmpty()
                        && "450 kB/s".equals(Transfer.Task.formatSpeed(450_000L))
                        && Transfer.Task.formatSpeed(16_200_000L).contains("16,2 MB/s"),
                "transfer speed formats cleanly in kB/s and MB/s");
    }
    void checkStorage(Context c) throws Exception {
        new StreamChecks(this).run();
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
            checkRecovery(c, tree);
            new StreamChecks(this).storage(cr, tree);
            new Advanced(this).storage(c, tree);
            new PlatformChecks(this).saf(c, tree);
            new ExtraChecks(this).saf(c, tree);
            String chip = "test-" + UUID.randomUUID() + ".ch8";
            Box.Item ch8 = new Box.Item(new JSONObject().put("name", chip).put("size", 4).put("id", 1));
            Uri chipUri = Files.save(cr, tree, ch8, bytes("TEST"), p -> {});
            try (InputStream in = cr.openInputStream(chipUri)) {
                ok(Arrays.equals(read(in, 10), utf("TEST")), "CHIP-8 SAF write, rename and readback");
            } finally {
                android.provider.DocumentsContract.deleteDocument(cr, chipUri);
            }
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
                ok(!r.isFocusableInTouchMode() && !r.getDefaultFocusHighlightEnabled(),
                        "companion blocks Android gray focus highlight while routing keys cleanly");
                r.choices.performItemClick(r.choices.getChildAt(1), 1, 1);
            });
            awaitUi(() -> picked[1] == 1, "touch selects a different visible row once");
            ok(picked[0] == 1 && picked[2] == 0, "one tap opens the intended action only");
            runOnMainSync(() -> press(m, 97));
            awaitUi(() -> visibleRow(m, 1), "back restores selected row");
            picked[1] = 0;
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
        awaitUi(() -> visibleRow(m, 1), "return from confirmation to selected row");
        ok(picked[2] == 0, "B returns to parent without confirming");
        runOnMainSync(() -> press(m, 97));
        awaitUi(() -> m.current == null, "back to shop");
        if (!m.dual()) {
            // the library looks for its rows while the page is already open
            boolean[] pad = {false};
            runOnMainSync(() -> {
                pad[0] = m.controls.pad;
                m.controls.pad = true;
                Library.open(m);
            });
            awaitUi(() -> {
                android.widget.ListView l = m.current == null ? null : m.current.getListView();
                return m.libraryMgr != null && !m.libraryMgr.scanning && l != null && l.getSelectedView() != null && l.getSelectedView().isSelected();
            }, "library shows its cursor before the first key");
            ok(true, "library shows its cursor before the first key");
            runOnMainSync(() -> {
                m.current.dismiss();
                m.controls.pad = pad[0];
            });
            awaitUi(() -> m.current == null, "back to shop from the library");
        }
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
    /** A key as the lower screen gets it after a touch there. */
    void onder(Main m, int code) {
        runOnMainSync(() -> {
            for (int actie : new int[] {android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP}) {
                android.view.KeyEvent e = new android.view.KeyEvent(actie, code);
                if (m.presentation != null)
                    m.presentation.dispatchKeyEvent(e);
                else
                    m.key(e);
            }
        });
        waitForIdleSync();
    }
    /** Upper and lower exchanged: the page stands on the upper screen while the lower one holds the keys. */
    void checkGewisseld(Main m) {
        boolean vooraf = m.swapped;
        int[] gekozen = {-1, 0};
        setInTouchMode(false);
        try {
            runOnMainSync(() -> {
                m.swapped = true;
                m.primary.rebuild();
                m.second.rebuild();
                m.menu("Gewisseld", Arrays.asList("Eerste", "Tweede", "Derde"), i -> {
                    gekozen[0] = i;
                    m.confirm("Controle", "Alleen voor deze test", "Bevestigen", () -> gekozen[1]++);
                });
            });
            awaitUi(() -> visibleRow(m, 0) && !(m.second.getChildAt(0) instanceof Remote),
                    "swapped list stands on the upper screen");
            onder(m, 20);
            awaitUi(() -> visibleRow(m, 1), "swapped: D-pad down through the lower screen moves one row");
            onder(m, 96);
            awaitUi(() -> gekozen[0] == 1 && m.current != null && m.current.getListView() == null,
                    "swapped: A through the lower screen opens the chosen row");
            ok(gekozen[1] == 0, "swapped: one press of A opens one page and confirms nothing");
            runOnMainSync(() -> m.current.getButton(-1).requestFocus());
            onder(m, 21);
            awaitUi(() -> m.current.getCurrentFocus() == m.current.getButton(-2),
                    "swapped: D-pad left reaches Terug");
            onder(m, 22);
            awaitUi(() -> m.current.getCurrentFocus() == m.current.getButton(-1),
                    "swapped: D-pad right returns to the action");
            onder(m, 96);
            awaitUi(() -> gekozen[1] == 1, "swapped: A presses the button with the focus");
            ok(gekozen[0] == 1, "swapped: lists and buttons follow keys from the lower screen");
        } finally {
            runOnMainSync(() -> {
                if (m.current != null)
                    m.current.cancel();
                m.swapped = vooraf;
                m.primary.rebuild();
                if (m.second != null)
                    m.second.rebuild();
            });
            waitForIdleSync();
        }
        runOnMainSync(() -> {
            if (m.current != null)
                m.current.cancel();
        });
        awaitUi(() -> m.current == null, "back to shop after swapped screens");
    }
    /** One stroke of a finger over the large page, in steps; dx and dy as part of the width of the box. */
    private void streek(Main m, Toneel t, float dx, float dy, boolean los, float[] uit) {
        android.view.View top = Showcase.gastheer(m);
        boolean kaart = top instanceof ContextCard;
        float s = kaart ? ((ContextCard) top).lastScale : m.topDeck().topScale;
        float x = t.doos.centerX() * s + (kaart ? 0 : top.getPaddingLeft()), y = t.doos.centerY() * s + (kaart ? 0 : top.getPaddingTop());
        long nu = SystemClock.uptimeMillis();
        for (int i = 0; i <= 6; i++) {
            android.view.MotionEvent e = android.view.MotionEvent.obtain(nu, nu + i * 16, i == 0 ? 0 : 2,
                    x + t.doos.width() * s * dx * i / 6, y + t.doos.width() * s * dy * i / 6, 0);
            top.dispatchTouchEvent(e);
            e.recycle();
        }
        uit[0] = t.extra;
        if (los) {
            android.view.MotionEvent e = android.view.MotionEvent.obtain(nu, nu + 112, 1,
                    x + t.doos.width() * s * dx, y + t.doos.width() * s * dy, 0);
            top.dispatchTouchEvent(e);
            e.recycle();
        }
    }
    /** The box on the upper screen follows a finger that goes over it, and such a stroke is never a tap. */
    void checkVeeg(Main m, String waar, java.util.function.Supplier<Toneel> toneel) {
        awaitUi(() -> toneel.get() != null && !toneel.get().doos.isEmpty() && toneel.get().leeftijd() > 700, waar + ": box stands");
        float[] ver = {0};
        runOnMainSync(() -> {
            AlertDialog open = m.current;
            Toneel t = toneel.get();
            float vooraf = t.extra;
            streek(m, t, 0, .7f, true, ver);
            ok(Math.abs(ver[0] - vooraf) < .5f, waar + ": a stroke down leaves the box alone");
            streek(m, t, .7f, 0, true, ver);
            ok(ver[0] - vooraf > 30, waar + ": the box follows a finger to the right");
            ok(m.current == open && MediaLightbox.current() == null, waar + ": turning the box opens nothing");
        });
        awaitUi(() -> Math.abs(toneel.get().extra) < .5f || Math.abs(Math.abs(toneel.get().extra) - 180) < .5f,
                waar + ": the box comes to rest on its front or its back");
        runOnMainSync(() -> {
            Toneel t = toneel.get();
            float vooraf = t.extra;
            streek(m, t, -.7f, 0, true, ver);
            ok(ver[0] - vooraf < -30, waar + ": and back to the left");
        });
        waitForIdleSync();
    }
    void checkDoosDraaien(Main m) {
        checkVeeg(m, "Home", () -> m.toneel);
        Game g = new Game("Draaidoos", "GB", "Test");
        g.link = "https://example.org/draai.gb";
        runOnMainSync(() -> new Store(m, Store.singleGroup(g)).open());
        awaitUi(() -> m.store.visible() && Showcase.gastheer(m) instanceof ContextCard, "game page with the box on the upper screen");
        checkVeeg(m, "Spelpagina", () -> m.toneel);
        runOnMainSync(() -> press(m, 97));
        awaitUi(() -> m.current == null, "back to shop after turning the box");
        checkStick(m);
        checkWisselen(m);
        checkVasthouden(m);
        checkZonderFlits(m);
        checkPlekInRij(m);
        checkDop(m);
        checkDownloadbalk(m);
        checkStartplek(m);
    }
    /** While the sources come in one by one the best game stays in front; who walked on himself keeps his page. */
    void checkStartplek(Main m) {
        runOnMainSync(() -> {
            Map<String, List<Game>> feeds = new LinkedHashMap<>(m.feeds);
            List<Group> rows = m.rows;
            String filter = m.filter, query = m.query, restore = m.restore;
            int index = m.index, pending = m.pending, sort = m.sortMode;
            boolean follow = m.followFirst;
            try {
                m.filter = "Alles";
                m.query = m.restore = "";
                m.sortMode = 0;
                m.pending = 2;
                m.followFirst = true;
                m.feeds.clear();
                m.feeds.put("best", Collections.emptyList());
                m.feeds.put("rest", spellen("Rest", 40));
                m.vulAan();
                boolean eerst = m.index == 0 && m.game().title.equals("Rest 0");
                m.feeds.put("best", spellen("Beste", 60));
                m.pending = 1;
                m.vulAan();
                ok(eerst && m.index == 0 && m.game().title.equals("Beste 0"), "the best game stays chosen while everything loads");
                m.feeds.put("best", Collections.emptyList());
                m.vulAan();
                m.pick(2, false);
                m.feeds.put("best", spellen("Beste", 60));
                m.pending = 0;
                m.vulAan();
                ok(m.index == 2 && m.game().title.equals("Beste 2"), "who walks along while it loads is not carried off to a page further on");
                m.pick(3, false);
                m.render();
                ok(m.game().title.equals("Beste 3"), "an ordinary redraw keeps his own game");
            } finally {
                m.feeds.clear();
                m.feeds.putAll(feeds);
                m.filter = filter;
                m.query = query;
                m.restore = restore;
                m.sortMode = sort;
                m.pending = pending;
                m.rows = rows;
                m.index = index;
                m.render();
                m.followFirst = follow;
            }
        });
    }
    private static List<Game> spellen(String naam, int n) {
        List<Game> uit = new ArrayList<>();
        for (int i = 0; i < n; i++)
            uit.add(new Game(naam + " " + i, "GBA", "Proef"));
        return uit;
    }
    /** Dop really goes to the chosen game: along the ruler and over the rope, never in one jump. */
    void checkDop(Main m) {
        if (!Motion.enabled())
            return;
        boolean lijst = m.listView();
        int plek = m.index;
        Werkblad[] w = {null};
        runOnMainSync(() -> {
            m.setListView(false);
            w[0] = m.shelf().blad;
        });
        awaitUi(() -> !m.shelf().listScroll() && m.rows.size() > m.shelf().cols * 2 && m.shelf().lines > 1, "two shelves for Dop");
        runOnMainSync(() -> m.pick(0, true));
        float[] was = {0, 0, 0, 0};
        java.util.function.BooleanSupplier staat = () -> {
            boolean stil = w[0].kRij == was[0] && w[0].kx == was[1];
            was[0] = w[0].kRij;
            was[1] = w[0].kx;
            return stil;
        };
        SystemClock.sleep(300);
        awaitUi(() -> staat.getAsBoolean() && w[0].kRij == 0, "Dop stands at the first game");
        float van = was[1];
        int doel = m.shelf().cols + 1;
        runOnMainSync(() -> m.pick(doel, true));
        int[] tussen = {0, 0};
        long eind = SystemClock.uptimeMillis() + 6000;
        boolean[] er = {false};
        while (!er[0] && SystemClock.uptimeMillis() < eind) {
            runOnMainSync(() -> {
                was[2] = Math.max(was[2], Math.abs(w[0].kRij - was[0]));
                if (w[0].kRij > 0 && w[0].kRij < 1)
                    tussen[1]++;
                else if (w[0].kRij == 0 && w[0].kx > van + 2)
                    tussen[0]++;
                er[0] = w[0].kRij == 1 && staat.getAsBoolean();
                was[0] = w[0].kRij;
                was[1] = w[0].kx;
            });
            SystemClock.sleep(12);
        }
        ok(er[0] && was[1] > van + 20, "Dop arrives at the game on the next shelf");
        ok(tussen[0] > 0 && tussen[1] > 1 && was[2] < .8f, "he runs there and takes the rope, " + tussen[0] + " " + tussen[1] + " " + was[2]);
        runOnMainSync(() -> {
            m.pick(plek, true);
            m.setListView(lijst);
        });
    }
    /** The running download is a label like the ones beside it: same top, same foot, and ink as far as it is. */
    void checkDownloadbalk(Main m) {
        runOnMainSync(() -> {
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(1200, 180, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(b);
            c.scale(3, 3);
            // every step Dop takes, he bobs up and down
            for (int i = 0; i < Dop.aantal(false, Dop.REN); i++) {
                Showcase.vulling(c, m, "45 % · God of War II", 10, 25, 23, 214, .45f);
                SystemClock.sleep(100);
            }
            Papier.etiket(c, null, "417,11 GB vrij", 250, 25, 23, Papier.kaart, Papier.inkt2, 120);
            int[][] rand = {{99999, -1}, {99999, -1}};
            for (int y = 0; y < b.getHeight(); y++)
                for (int x = 0; x < b.getWidth(); x++)
                    if (b.getPixel(x, y) != 0) {
                        int[] r = rand[x < 720 ? 0 : 1];
                        r[0] = Math.min(r[0], y);
                        r[1] = Math.max(r[1], y);
                    }
            ok(rand[0][0] == rand[1][0] && rand[0][1] == rand[1][1], "the download stands in line with the labels beside it");
            int boven = Math.round((25 - 9.5f) * 3);
            ok(b.getPixel(3 * (10 + 90), boven) != Papier.kaart && b.getPixel(3 * (10 + 110), boven) == Papier.kaart, "its ink reaches as far as the download");
        });
    }
    void checkStick(Main m) {
        java.util.function.BooleanSupplier rust = () -> Math.abs(m.toneel.extra) < .5f || Math.abs(Math.abs(m.toneel.extra) - 180) < .5f;
        awaitUi(() -> !m.toneel.doos.isEmpty() && m.toneel.leeftijd() > 700 && rust.getAsBoolean(), "box stands for the right stick");
        float[] was = {0};
        runOnMainSync(() -> {
            was[0] = m.toneel.extra;
            m.stick.zet(.15f, 0);
        });
        SystemClock.sleep(90);
        runOnMainSync(() -> {
            ok(Math.abs(m.toneel.extra - was[0]) < .5f, "a stick that hangs a little does nothing");
            m.stick.zet(1, 0);
        });
        awaitUi(() -> m.toneel.extra - was[0] > 60, "the right stick gets hold of the box");
        float[] verst = {0};
        awaitUi(() -> {
            verst[0] = Math.max(verst[0], Math.abs(m.toneel.kijk));
            return m.toneel.extra - was[0] > 400;
        }, "the right stick turns the box round and round");
        ok(verst[0] < .34f, "the scenery sways on by itself while the box turns, " + verst[0]);
        runOnMainSync(() -> m.stick.zet(0, 0));
        awaitUi(rust, "without the stick the box comes to rest on its front or its back");
        runOnMainSync(() -> {
            was[0] = m.toneel.extra;
            m.stick.zet(-1, 0);
        });
        awaitUi(() -> m.toneel.extra - was[0] < -40, "and to the left it turns the other way");
        runOnMainSync(() -> {
            MediaLightbox.open(m, Collections.singletonList("https://www.blueroms.ws/static/game/1/imgs/covers/cover1.png"), 0, "Stick", null);
            ok(m.toneelNu() == null, "under the photos no box turns");
            ok(m.draaitNu() == null, "a flat photo is not turned by the right stick");
            if (m.dual())
                ok(m.second.getForeground() != null && m.second.getAlpha() == 1, "the lower screen goes dark under the photos, not white");
            MediaLightbox.current().dismiss();
        });
        awaitUi(() -> MediaLightbox.current() == null && (m.second == null || m.second.getForeground() == null), "after the photos the lower screen is light again");
        runOnMainSync(() -> m.stick.zet(0, 0));
        awaitUi(rust, "box at rest again");
        // the enlarged cover, stood up as a box, turns with the same stick
        String[] twee = {"https://www.blueroms.ws/static/game/1/imgs/covers/cover1.png", "https://www.blueroms.ws/static/game/1/imgs/screenshots/s1.png"};
        runOnMainSync(() -> {
            MediaLightbox.open(m, Arrays.asList(twee), 0, "Stick", null);
            MediaLightbox.current().tafel.zetDoos(true);
        });
        awaitUi(() -> m.draaitNu() == MediaLightbox.current().tafel && MediaLightbox.current().tafel.rust(), "the enlarged box stands");
        runOnMainSync(() -> {
            was[0] = MediaLightbox.current().tafel.hoek();
            verst[0] = m.toneel.extra;
            m.stick.zet(1, 0);
        });
        awaitUi(() -> MediaLightbox.current().tafel.hoek() - was[0] > 200, "the right stick turns the enlarged box");
        runOnMainSync(() -> m.stick.zet(-1, 0));
        awaitUi(() -> MediaLightbox.current().tafel.hoek() < was[0], "and back again the other way");
        runOnMainSync(() -> m.stick.zet(0, 0));
        SystemClock.sleep(60);
        runOnMainSync(() -> was[0] = MediaLightbox.current().tafel.hoek());
        SystemClock.sleep(200);
        runOnMainSync(() -> {
            MediaLightbox groot = MediaLightbox.current();
            ok(Math.abs(groot.tafel.hoek() - was[0]) < .5f, "the enlarged box stays the way the stick left it");
            ok(Math.abs(m.toneel.extra - verst[0]) < .5f, "the box on the page behind it does not turn along");
            groot.handleKey(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
            ok(groot.index == 1 && !groot.tafel.doosje && m.draaitNu() == null, "the arrows turn over to the next photo, as everywhere");
            groot.dismiss();
        });
        awaitUi(() -> MediaLightbox.current() == null, "photos closed again");
    }
    private void teken(DeckView v) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(v.getWidth(), v.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
        v.draw(new android.graphics.Canvas(b));
        b.recycle();
    }
    /** L1 and R1: the open tab keeps its place, the others go past it from the side of the key. */
    /** One press is one step; held down it walks on along the consoles and stops where he lets go. */
    void checkVasthouden(Main m) {
        List<String> ring = m.cycleFilters();
        if (ring.size() < 6)
            return;
        String vooraf = m.filter;
        int[] van = {0};
        runOnMainSync(() -> {
            van[0] = Math.max(0, ring.indexOf(m.filter));
            m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN, 103, 0));
            ok(m.filter.equals(ring.get((van[0] + 1) % ring.size())) && m.houd.vast() && !m.houd.loopt(), "R1 first makes one step");
            for (int i = 1; i < 6; i++)
                m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN, 103, i));
            ok(m.filter.equals(ring.get((van[0] + 1) % ring.size())), "the repeats of Android itself do not count");
        });
        awaitUi(() -> m.filter.equals(ring.get((van[0] + 4) % ring.size())), "held down R1 goes on by itself");
        String[] hier = {""};
        runOnMainSync(() -> {
            m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_UP, 103, 0));
            hier[0] = m.filter;
            ok(!m.houd.vast(), "letting go stops it");
        });
        SystemClock.sleep(700);
        runOnMainSync(() -> ok(m.filter.equals(hier[0]) && !m.shiftPending, "it stays at the console where he let go and fetches its list"));
        runOnMainSync(() -> {
            press(m, 102);
            m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN, 102, 0));
            m.audioSettings();
        });
        awaitUi(() -> m.current != null && m.current.isShowing() && !m.houd.vast(), "a page that opens stops it as well");
        runOnMainSync(() -> {
            m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_UP, 102, 0));
            m.current.cancel();
            while (m.current != null && m.current.isShowing())
                m.current.cancel();
            m.changeFilter(vooraf);
        });
        awaitUi(() -> m.current == null && m.filter.equals(vooraf), "back at the first console");

        // L2 and R2 held down in Tegelmodus page smoothly at the exact same pace as L1/R1 without blocking console rail
        boolean wasList = m.listView();
        int[] pageStep = {0};
        runOnMainSync(() -> {
            if (wasList)
                m.setListView(false);
            m.pick(0, false);
            pageStep[0] = m.shelf().per();
        });
        if (pageStep[0] > 0 && m.rows.size() >= pageStep[0] * 4) {
            int per = pageStep[0];
            runOnMainSync(() -> {
                m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN,
                        android.view.KeyEvent.KEYCODE_BUTTON_R2, 0));
                ok(m.index == per && !m.houd.vast() && !m.houd.loopt(),
                        "R2 first press flips one tile page without tripping L1/R1 console hold state");
                for (int i = 1; i < 6; i++)
                    m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN,
                            android.view.KeyEvent.KEYCODE_BUTTON_R2, i));
                ok(m.index == per, "Android OS repeats on R2 do not double-flip tile pages");
            });
            awaitUi(() -> m.index >= per * 3, "holding R2 smoothly repeats across multiple tile pages");
            int[] gestopt = {0};
            runOnMainSync(() -> {
                m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_BUTTON_R2, 0));
                gestopt[0] = m.index;
            });
            SystemClock.sleep(500);
            runOnMainSync(() -> ok(m.index == gestopt[0], "releasing R2 stops paging immediately"));
            runOnMainSync(() -> m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_DOWN,
                    android.view.KeyEvent.KEYCODE_BUTTON_L2, 0)));
            awaitUi(() -> m.index == 0, "holding L2 smoothly pages back to page 0 and stops at wall");
            runOnMainSync(() -> {
                m.key(new android.view.KeyEvent(0, 0, android.view.KeyEvent.ACTION_UP,
                        android.view.KeyEvent.KEYCODE_BUTTON_L2, 0));
                if (wasList)
                    m.setListView(true);
            });
        } else if (wasList) {
            runOnMainSync(() -> m.setListView(true));
        }
    }
    void checkWisselen(Main m) {
        String vooraf = m.filter;
        Werkblad b = m.shelf().blad;
        runOnMainSync(() -> teken(m.shelf()));
        float[] plek = {b.tab.left, b.tab.width()};
        if (m.cycleFilters().size() < 3 || b.tabs.size() < 2) {
            ok(true, "too few consoles to go along");
            return;
        }
        runOnMainSync(() -> {
            boolean links = false, rechts = false;
            for (android.graphics.RectF r : b.tabVak) {
                links |= r.centerX() < b.tab.left;
                rechts |= r.centerX() > b.tab.right;
            }
            ok(links && rechts, "tabs on both sides show where L1 and R1 lead");
            press(m, 103);
            ok(!m.filter.equals(vooraf), "R1 goes to the next console");
            ok(!Motion.enabled() || b.schuif > 0, "after R1 everything comes from the right");
            teken(m.shelf());
            ok(Math.abs(b.tab.left - plek[0]) < 1 && Math.abs(b.tab.width() - plek[1]) < 1, "the open tab stays where it is");
        });
        awaitUi(() -> {
            teken(m.shelf());
            return b.schuif == 0;
        }, "the tabs come to rest");
        runOnMainSync(() -> {
            press(m, 102);
            ok(m.filter.equals(vooraf), "L1 goes back");
            ok(!Motion.enabled() || b.schuif < 0, "after L1 everything comes from the left");
        });
        awaitUi(() -> {
            teken(m.shelf());
            return b.schuif == 0;
        }, "and rests again");
        SystemClock.sleep(400);
        awaitUi(() -> !m.shiftPending && m.pending == 0, "the shelf is complete");
        if (m.feeds.isEmpty() || m.rows.isEmpty())
            return;
        List<String> stond = new ArrayList<>();
        runOnMainSync(() -> {
            for (Group g : m.rows) stond.add(g.first().key());
            press(m, 103);
        });
        awaitUi(() -> !m.shiftPending && m.pending == 0, "the next console is complete");
        runOnMainSync(() -> {
            press(m, 102);
            List<String> staat = new ArrayList<>();
            for (Group g : m.rows) staat.add(g.first().key());
            ok(!m.shiftPending && m.pending == 0 && staat.equals(stond), "a console that was just here stands ready at once, in the same order");
        });
    }
    /** A page takes the place of another without a moment of bare paper on either screen. */
    /** With a controller the list view stays where he scrolled it when it is laid out again. */
    void checkPlekInRij(Main m) {
        boolean was = m.listView();
        List<Group> rijen = m.rows;
        int stond = m.index;
        List<Game> veel = new ArrayList<>();
        for (int i = 0; i < 60; i++)
            veel.add(new Game("Rij " + i, "GB", "Test"));
        runOnMainSync(() -> {
            m.rows = Catalog.filter(Collections.singletonList(veel), "", "Alles", Collections.emptySet());
            m.index = 0;
            m.setListView(true);
            m.shelf().refresh();
        });
        ListShelf[] l = {null};
        awaitUi(() -> {
            l[0] = m.shelf().listShelf;
            return l[0] != null && l[0].isAttachedToWindow() && l[0].getChildCount() > 2 && !l[0].isLayoutRequested();
        }, "list view");
        setInTouchMode(false);
        awaitUi(() -> !l[0].isInTouchMode(), "controller in use");
        runOnMainSync(() -> l[0].setSelectionFromTop(40, 0));
        awaitUi(() -> l[0].getFirstVisiblePosition() >= 38 && !l[0].isLayoutRequested(), "list further down");
        int[] plek = {0, 0};
        runOnMainSync(() -> {
            for (int i = 0; i < 8; i++)
                l[0].scrollListBy(-l[0].getHeight() / 2);
            plek[0] = l[0].getFirstVisiblePosition();
            plek[1] = l[0].getChildAt(0).getTop();
            l[0].requestLayout();
        });
        awaitUi(() -> !l[0].isLayoutRequested(), "laid out again");
        runOnMainSync(() -> {
            ok(plek[0] < 30 && l[0].getFirstVisiblePosition() == plek[0] && l[0].getChildAt(0).getTop() == plek[1],
                    "a new layout leaves the list where he scrolled it, also with a controller");
            m.setListView(was);
            m.rows = rijen;
            m.index = Math.max(0, Math.min(stond, rijen.size() - 1));
            m.shelf().refresh();
        });
    }
    void checkZonderFlits(Main m) {
        runOnMainSync(() -> {
            String doos = "https://www.blueroms.ws/static/game/77/imgs/covers/cover1.png";
            Group dubbel = new Group();
            dubbel.choices.add(new BlueRoms.Offer("Hoesspel", "DS", "", "ds/hoesspel", doos, "", "", 0).game());
            Game elders = new ConsoleRoms.Offer("Hoesspel", "DS", "nintendo-ds", "hoesspel",
                    "https://www.consoleroms.com/img/reclame.jpg").game();
            dubbel.choices.add(elders);
            Store winkel = new Store(m, dubbel);
            ok(winkel.selected == elders && winkel.edition.picture.equals(doos) && Fotos.stapel(winkel.edition).get(0).equals(doos),
                    "a game keeps the cover of the shelf, also when its file comes from another source");
        });
        AlertDialog[] was = {null};
        boolean geluid = m.sound != null && m.sound.sfxEnabled();
        if (m.sound == null)
            return;
        runOnMainSync(() -> {
            m.appearance();
            m.audioSettings();
        });
        awaitUi(() -> "Geluid en muziek".equals(m.currentTitle) && m.current.isShowing(), "sound page");
        SystemClock.sleep(400);
        runOnMainSync(() -> {
            was[0] = m.current;
            press(m, 96);
            ok(m.sound.sfxEnabled() != geluid && m.current != was[0], "A switches the sound");
            ok(was[0].isShowing(), "the page that was here stays until the new one is on the glass");
            if (m.dual())
                for (DeckView v : new DeckView[] {m.primary, m.second}) {
                    android.view.View kind = v.getChildAt(0);
                    ok(v.getAlpha() == 1 && (kind == null || kind.getAlpha() == 1), "no page starts see-through");
                }
        });
        awaitUi(() -> !was[0].isShowing() && m.current.isShowing(), "then the old page goes");
        runOnMainSync(() -> {
            press(m, 96);
            ok(m.sound.sfxEnabled() == geluid, "the sound is as it was");
        });
        SystemClock.sleep(400);
        runOnMainSync(() -> press(m, 97));
        awaitUi(() -> "Beeld en bediening".equals(m.currentTitle) && m.current.isShowing(), "B leads to the page before");
        SystemClock.sleep(400);
        runOnMainSync(() -> press(m, 97));
        SystemClock.sleep(400);
        runOnMainSync(() -> {
            while (m.current != null && m.current.isShowing())
                press(m, 97);
        });
        awaitUi(() -> m.current == null, "shop after the sound page");
    }
    void checkWelcome(Main m) {
        runOnMainSync(m::welcome);
        waitForIdleSync();
        runOnMainSync(() -> {
            AlertDialog d = m.current;
            ok(d.getButton(-2).getVisibility() == android.view.View.VISIBLE
                            && d.getButton(-1).getVisibility() == android.view.View.VISIBLE
                            && d.getButton(-3).getVisibility() != android.view.View.VISIBLE,
                    "primary welcome has exactly 2 non-duplicate buttons (TorBox koppelen + Starten)");
            android.view.ViewGroup remote = (android.view.ViewGroup) m.second.getChildAt(0);
            android.view.ViewGroup card = (android.view.ViewGroup) remote.getChildAt(0);
            android.view.ViewGroup actions =
                    (android.view.ViewGroup) card.getChildAt(card.getChildCount() - 1);
            ok(actions.getChildCount() == 2, "Duo welcome mirrors exactly 2 non-duplicate actions");
            android.widget.TextView btn0 = (android.widget.TextView) actions.getChildAt(0);
            android.widget.TextView btn1 = (android.widget.TextView) actions.getChildAt(1);
            ok(btn0.getLeft() < btn1.getLeft()
                            && btn0.getText().toString().equals(d.getButton(-2).getText().toString())
                            && btn1.getText().toString().equals(d.getButton(-1).getText().toString()),
                    "same welcome actions mirrored cleanly on Duo without false B prefix on TorBox koppelen");
            btn1.performClick();
        });
        waitForIdleSync();
        runOnMainSync(() -> ok(m.current == null, "Starten via second screen dismisses welcome"));
    }
    void checkNavigation(Main m) {
        final boolean soundEffects = m.prefs.getBoolean("sfx", true);
        final boolean music = m.prefs.getBoolean("bgm", true);
        runOnMainSync(() -> {
            List<Group> old = m.rows;
            int index = m.index, oldPending = m.pending;
            String oldNotice = m.notice, oldQuery = m.query;
            Map<String, String> oldErrors = new LinkedHashMap<>(m.errors);
            m.pending = 0;
            m.notice = "";
            m.query = "";
            m.errors.clear();
            if (m.current != null)
                m.current.dismiss();
            try {
                if (m.listView())
                    m.setListView(false);
                DeckView grid = m.shelf();
                int count = grid.per();
                ok(grid.grid() && grid.cols >= 3 && grid.lines >= 2, "real grid measured");
                if ("yes".equals(opts.getString("dual"))) {
                    ok(m.dual()
                                    && m.second.getDisplay().getDisplayId()
                                            != m.primary.getDisplay().getDisplayId(),
                            "distinct Android displays");
                    ok(grid.oldW == 1280 && grid.oldH == 960 && grid.cols == 4 && grid.lines == 2
                                    && count == 8,
                            "1280 x 960 Duo shelf holds 4 x 2 covers on two rulers");
                    android.graphics.Insets cutout = m.primary.getRootWindowInsets()
                            .getInsets(android.view.WindowInsets.Type.displayCutout());
                    ok(m.primary.getWidth() == 1920 && m.primary.getHeight() == 1080 && m.primary.mode == 1
                                    && m.primary.oldW == 1920 - cutout.left - cutout.right
                                    && m.primary.oldH == 1080 - cutout.top - cutout.bottom,
                            "1920 x 1080 detail screen, measured " + m.primary.oldW + " x " + m.primary.oldH
                                    + ", mode " + m.primary.mode);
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
                if (m.dual())
                    ok(grid.ambiguous.contains("same"), "display console on matching shortened titles");
                else {
                    String ds = grid.solo.systemLabel(games.get(0), true, 10, grid.solo.cardW - 8);
                    String three = grid.solo.systemLabel(games.get(1), true, 10, grid.solo.cardW - 8);
                    ok(ds.contains("DS") && three.contains("3DS") && !ds.equals(three),
                            "single screen always labels games with their platform");
                }
                press(m, 22);
                press(m, 20);
                ok(m.index == grid.cols + 1, "right, down by number of columns");
                press(m, 19);
                press(m, 21);
                ok(m.index == 0, "up, left to first tile");
                // Top Header Focus Bar navigation (DPAD_UP from top row highlights header, never jumps straight into menu)
                press(m, 19);
                ok(m.topFocus == 0 && m.current == null, "up from top row focuses top header bar");
                press(m, 22);
                ok(m.topFocus == 1, "header right moves to Zoeken");
                press(m, 22);
                ok(m.topFocus == 2, "header right moves to Raster/Rij toggle");
                press(m, 22);
                ok(m.topFocus == 3, "header right moves to Filter");
                press(m, 20);
                ok(m.topFocus == -1 && m.index == 0, "down from top header returns cleanly to shelf");
                // Same-row horizontal grid page flip (stay on row 0, flip directly to page 2 at right edge!)
                for (int c = 0; c < grid.cols; c++)
                    press(m, 22);
                ok(m.index == count, "right past row 0 end flips directly to row 0 of next page");
                press(m, 21);
                ok(m.index == grid.cols - 1, "left from row 0 col 0 returns to row 0 right edge of previous page");
                m.pick(0, false);
                press(m, 104);
                press(m, 21);
                ok(m.index == 0 && m.focus == -1, "first page remains valid");
                // Infinite vertical Rij ListShelf verification + 10-step smooth downward scroll regression (NEVER jump back up at step 4 or 8!)
                m.setListView(true);
                ok(grid.listScroll() && grid.listShelf != null && grid.listShelf.data.size() == m.rows.size(),
                        "infinite vertical Rij ListShelf active with all games");
                ListShelf shelfRef = grid.listShelf;
                int prevScroll = shelfRef.scrollOffsetPx();
                boolean monotonic = true;
                for (int step = 1; step <= Math.min(10, m.rows.size() - 1); step++) {
                    press(m, 20);
                    int curScroll = shelfRef.scrollOffsetPx();
                    if (curScroll < prevScroll || shelfRef.getParent() != grid)
                        monotonic = false;
                    prevScroll = Math.max(prevScroll, curScroll);
                }
                ok(m.index == Math.min(10, m.rows.size() - 1) && monotonic && grid.listShelf == shelfRef,
                        "Rij downward scroll across 10 items stays strictly monotonic with zero jump-back at step 4/8");
                // Regression 0.7.0.2: R3 (KEYCODE_BUTTON_THUMBR) jumps straight to bottom dock menu without opening a game!
                press(m, android.view.KeyEvent.KEYCODE_BUTTON_THUMBR);
                ok(m.focus >= 0 && m.current == null,
                        "R3 in Rij list jumps directly to bottom dock menu without opening the game");
                press(m, android.view.KeyEvent.KEYCODE_BUTTON_THUMBR);
                ok(m.focus == -1 && m.current == null,
                        "second R3 returns smoothly from bottom dock menu back to Rij list");
                m.pick(0, true);
                press(m, 19);
                ok(m.topFocus == 0, "Rij up from item 0 enters top header bar");
                press(m, 20);
                // Regression: Rij (List) mode R1 from "Alle spellen" across consoles must NEVER crash ListShelf!
                press(m, 103); // R1
                m.render();
                press(m, 103); // R1 again
                m.render();
                press(m, 102); // L1
                press(m, 102); // L1 back to Alles
                m.render();
                m.ui.removeCallbacks(m.shiftReload);
                m.shiftPending = false;
                ok(grid.listScroll() && (m.rows.isEmpty() || grid.listShelf != null),
                        "Rij mode R1/L1 console cycle from Alle spellen survives adapter changes with zero crash");
                m.setListView(false);
                m.filter = "Alles";
                m.rows = Catalog.filter(Collections.singletonList(games), "", "Alles", Collections.emptySet());
                m.focus = -1;
                m.topFocus = -1;
                m.index = 0;
                grid.refresh();
                ok(!grid.listScroll() && grid.cols >= 3, "Raster view restored cleanly after Rij");
                // Verify retro console icons + sound engine initialized cleanly
                String iconState = "N64=" + (ConsoleIcons.get("N64") != null)
                        + " PS2=" + (ConsoleIcons.get("PS2") != null)
                        + " Switch=" + (ConsoleIcons.get("Switch") != null)
                        + " GBA=" + (ConsoleIcons.get("GBA") != null)
                        + " 3DS=" + (ConsoleIcons.get("3DS") != null);
                ok(ConsoleIcons.get("N64") != null && ConsoleIcons.get("PS2") != null
                                && ConsoleIcons.get("Switch") != null && ConsoleIcons.get("GBA") != null
                                && ConsoleIcons.get("3DS") != null,
                        "retro console hardware icons loaded from assets/systems (" + iconState + ")");
                ok(m.sound != null && m.sound.sfxEnabled() == soundEffects && m.sound.bgmEnabled() == music,
                        "SoundEngine honours the original effects and music preferences");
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
                for (int i = 0; i < 6; i++) {
                    dock.add(m.focus);
                    press(m, 22);
                }
                ok(dock.equals(new HashSet<>(Arrays.asList(0, 1, 2, 3, 4, 5))),
                        "entire 6-tab bottom toolbar (incl. Bibliotheek) accessible from partial last row");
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
                if (m.dual()) {
                    Remote sr = (Remote) m.second.getChildAt(0);
                    ok(sr.storeDeck && sr.storeSlot == 0, "Duo bottom screen renders bespoke Store Command Deck");
                    // Regression #81: Pressing Y (favKeyCode) on Store detail screen toggles favorite live!
                    String favKey = m.store.base.key();
                    boolean beforeFav = m.stars.contains(favKey);
                    press(m, m.controls.favKeyCode());
                    ok(m.stars.contains(favKey) != beforeFav && m.store.visible(),
                            "Y (favKey) shown in Store detail top-right toggles favorite live without closing Store");
                    press(m, m.controls.favKeyCode());
                    ok(m.stars.contains(favKey) == beforeFav,
                            "second Y press restores favorite cleanly in Store detail");
                    press(m, 20);
                    ok(sr.storeSlot == 1, "Store Command Deck down moves from Hero CTA to Spelinfo (no duplicate Favoriet tile)");
                    press(m, 22);
                    ok(sr.storeSlot == 2, "Store Command Deck right moves to ROM-map & opties Bento tile");
                    press(m, 21);
                    ok(sr.storeSlot == 1, "Store Command Deck left from ROM-map & opties returns cleanly to Spelinfo");
                    press(m, 22);
                    ok(sr.storeSlot == 2, "Store Command Deck right returns to ROM-map & opties");
                    press(m, 20);
                    ok(sr.buttonFocus == 0 && sr.actionOrder.size() == 1,
                            "single down from Bento focuses sole B Terug footer button (no redundant A Bevestigen)");
                    press(m, 19);
                    ok(sr.buttonFocus == -1 && sr.storeSlot == 2, "single up returns from footer to ROM-map & opties");
                }
                press(m, 97);
                ok(!m.current.isShowing(), "B closes game sheet");
                // Regression #78: R1 in Rij (list) mode from Alle spellen with blueHasMore=true MUST NEVER crash!
                m.setListView(true);
                m.filter = "Alles";
                m.blueHasMore = true;
                m.blueLoaded = m.blueState();
                m.pending = 0;
                grid.refresh();
                press(m, 103); // R1 -> shifts Alles -> first system while ListShelf lays out
                ok(!"Alles".equals(m.filter) && m.shiftPending,
                        "R1 in Rij list mode from Alle spellen switches console smoothly without layout crash");
                m.setListView(false);
                m.ui.removeCallbacks(m.shiftReload);
                m.shiftPending = false;
                m.blueLoadingMore = false;
                m.filter = "Alles";
                m.blueLoaded = m.blueState();
                boolean winkelMeer = m.canLoadMoreBlue();
                m.filter = "★";
                ok(winkelMeer && m.blueLoaded.equals(m.blueState()) && !m.canLoadMoreBlue(),
                        "favourites never offer a next page of the shop");
                m.blueHasMore = false;
                m.blueLoadingMore = false;
                m.browser.close();
                m.filter = "Alles";
                m.pending = 0;
                m.notice = "";
                m.errors.clear();
                m.render();
                grid.refresh();
                press(m, 99);
                ok(m.current.isShowing() && m.current.getButton(-1) != null, "X opens search input");
                press(m, 97);
                press(m, 109);
                ok(m.current.isShowing() && m.downloadsMgr != null && m.downloadsMgr.visible(),
                        "Select opens accordion Downloads manager");
                press(m, 97);
                press(m, 108);
                ok(m.current.isShowing() && m.current.getListView().getCount() == 6
                                && "Instellingen".equals(m.currentTitle)
                                && m.current.getListView().getItemAtPosition(0).toString().startsWith("Downloads & bronnen")
                                && m.current.getListView().getItemAtPosition(1).toString().startsWith("TorBox")
                                && m.current.getListView().getItemAtPosition(2).toString().startsWith(Platforms.STORAGE)
                                && m.current.getListView().getItemAtPosition(5).toString().startsWith("Taal"),
                        "Start opens six settings rows with Downloads & bronnen and Taal");
                press(m, 97);
                // Centralized Downloads & bronnen tab lists TorBox reserve, Wi-Fi-only, Regio-voorkeur, all 10 built-in ROM sources (no + Bron toevoegen), and refresh
                m.sourcesSettings();
                int srcRowCount = m.current != null && m.current.getListView() != null ? m.current.getListView().getCount() : 0;
                List<String> srcRows = new ArrayList<>();
                for (int si = 0; si < srcRowCount; si++)
                    srcRows.add(m.current.getListView().getItemAtPosition(si).toString());
                ok("Downloads & bronnen".equals(m.currentTitle) && srcRowCount == 7
                                && srcRows.get(4).startsWith(QuickFolders.SOURCES) && srcRows.get(5).contains("Downloadkwaliteit")
                                && srcRows.get(6).contains("Bronnen verversen"), "Short downloads settings and source manager");
                m.manageSources();
                List<String> providers = new ArrayList<>();
                for (int i = 0; i < m.current.getListView().getCount(); i++)
                    providers.add(m.current.getListView().getItemAtPosition(i).toString());
                String joinedBuiltIns = String.join("\n", providers);
                boolean hasAddRow = false;
                for (String sr : providers)
                    if (sr.contains("Bron toevoegen"))
                        hasAddRow = true;
                ok(QuickFolders.SOURCES.equals(m.currentTitle) && providers.size() == 11
                                && providers.get(0).startsWith("Automatisch verversen")
                                && srcRows.get(3).startsWith("Bronnen testen")
                                && srcRows.get(0).contains("Downloadroute")
                                && srcRows.get(1).contains("Alleen via Wi-Fi")
                                && srcRows.get(2).contains("Regio-voorkeur")
                                && joinedBuiltIns.contains("BlueRoms")
                                && joinedBuiltIns.contains("ROMSFUN")
                                && joinedBuiltIns.contains("HexRom")
                                && joinedBuiltIns.contains("ConsoleROMs")
                                && joinedBuiltIns.contains("Retrostic")
                                && joinedBuiltIns.contains("PS2 CHD")
                                && joinedBuiltIns.contains("Internet Archive")
                                && joinedBuiltIns.contains("Edge Emulation")
                                && joinedBuiltIns.contains("RomsPure")
                                && joinedBuiltIns.contains("MDK Arcade")
                                && !hasAddRow
                                && srcRows.get(srcRowCount - 1).contains("Bronnen verversen"),
                        "Downloads & bronnen centralizes TorBox reserve, Wi-Fi-only, Regio-voorkeur, all 10 built-in ROM sources and refresh with no + Bron toevoegen");
                boolean wasReserve = DownloadMethod.torboxReserve(m.prefs);
                DownloadMethod.setTorboxReserve(m.prefs, !wasReserve);
                ok(DownloadMethod.torboxReserve(m.prefs) != wasReserve,
                        "TorBox als reserve toggles cleanly between AUTO and DIRECT");
                DownloadMethod.setTorboxReserve(m.prefs, wasReserve);
                // Verify Edge Emulation, RomsPure, and MDK Arcade are first-class built-in sources with badges & clean toggles
                {
                    String[] newTypes = {EdgeEmu.TYPE, RomsPure.TYPE, MdkArcade.TYPE};
                    String[] newNames = {EdgeEmu.NAME, RomsPure.NAME, MdkArcade.NAME};
                    boolean[] prevOn = new boolean[newTypes.length];
                    boolean[] hadKey = new boolean[newTypes.length];
                    try {
                        for (int ni = 0; ni < newTypes.length; ni++) {
                            Source found = null;
                            for (Source s : m.sources)
                                if (newTypes[ni].equals(s.type))
                                    found = s;
                            ok(found != null && newNames[ni].equals(found.name)
                                            && Sheets.symbol(newNames[ni]).startsWith("badge:"),
                                    newNames[ni] + " is registered as a first-class built-in source with dynamic badge");
                            String key = "on." + found.id;
                            hadKey[ni] = m.prefs.contains(key);
                            prevOn[ni] = m.prefs.getBoolean(key, true);
                            boolean next = !m.enabled(found);
                            m.prefs.edit().putBoolean(key, next).commit();
                            ok(m.enabled(found) == next, newNames[ni] + " toggles cleanly on/off");
                        }
                    } finally {
                        SharedPreferences.Editor ed = m.prefs.edit();
                        for (int ni = 0; ni < newTypes.length; ni++) {
                            String key = "on." + RomSources.id(newTypes[ni]);
                            if (hadKey[ni])
                                ed.putBoolean(key, prevOn[ni]);
                            else
                                ed.remove(key);
                        }
                        ed.commit();
                    }
                }
                if (m.current != null && m.current.isShowing())
                    press(m, 97);
                if (m.current != null && m.current.isShowing()) {
                    ok("Downloads & bronnen".equals(m.currentTitle), "Back from sources restores downloads");
                    press(m, 97);
                }
                // Generic non-BlueRoms shelf pagination + Showcase.leeg single-console error retry checks
                {
                    boolean prevDirect = m.directOnly, prevBlueMore = m.blueHasMore,
                            prevBlueLoad = m.blueLoadingMore, prevShift = m.shiftPending;
                    SourcePages prevPages = m.directPages;
                    String prevExtra = m.extraLoaded, prevFilter = m.filter, prevQuery = m.query;
                    String rfId = RomSources.id(RomSources.ROMSFUN);
                    List<Game> prevRf = m.feeds.get(rfId);
                    String rfPrefKey = "on." + RomSources.id(RomSources.ROMSFUN);
                    boolean hadRfPref = m.prefs.contains(rfPrefKey), prevRfPref = m.prefs.getBoolean(rfPrefKey, true);
                    int prevPending = m.pending;
                    List<Group> prevRows = m.rows;
                    Map<String, String> prevErrors = new LinkedHashMap<>(m.errors);
                    try {
                        m.prefs.edit().putBoolean(rfPrefKey, true).commit();
                        m.pending = 0;
                        m.shiftPending = false;
                        m.blueLoadingMore = false;
                        m.directOnly = true;
                        m.blueHasMore = false;
                        m.filter = "Alles";
                        m.query = "";
                        m.feeds.putIfAbsent(rfId, Collections.emptyList());
                        m.directPages = new SourcePages();
                        m.directPages.register(rfId, new SourcePage.Cursor(2, 0));
                        m.extraLoaded = m.extraState();
                        ok(m.canLoadMoreDirect() && m.canLoadMoreBlue(),
                                "Generic shelf pagination activates for direct sources when directOnly is enabled");
                        m.filter = "★";
                        ok(!m.canLoadMoreBlue(), "Generic shelf pagination stays off on favourites");
                        m.directOnly = false;
                        m.filter = "PS2";
                        m.rows = Collections.emptyList();
                        m.errors.clear();
                        m.errors.put(RomSources.id(RomSources.ROMSFUN), "Timeout");
                        String[] errEmpty = Showcase.leeg(m);
                        ok("Bronnen niet bereikbaar".equals(errEmpty[0]) && "Opnieuw proberen".equals(errEmpty[2]),
                                "Showcase.leeg shows Bronnen niet bereikbaar + Opnieuw proberen when a console view has source errors");
                    } finally {
                        if (hadRfPref)
                            m.prefs.edit().putBoolean(rfPrefKey, prevRfPref).commit();
                        else
                            m.prefs.edit().remove(rfPrefKey).commit();
                        m.directOnly = prevDirect;
                        m.directPages = prevPages;
                        if (prevRf == null)
                            m.feeds.remove(rfId);
                        m.blueHasMore = prevBlueMore;
                        m.blueLoadingMore = prevBlueLoad;
                        m.extraLoaded = prevExtra;
                        m.filter = prevFilter;
                        m.query = prevQuery;
                        m.pending = prevPending;
                        m.shiftPending = prevShift;
                        m.rows = prevRows;
                        m.errors.clear();
                        m.errors.putAll(prevErrors);
                    }
                }
                m.platforms.home();
                ok(Platforms.STORAGE.equals(m.currentTitle) && m.current.getListView().getItemAtPosition(2)
                                .toString().startsWith("ZIP uitpakken"), "storage setup precedes extraction options");
                m.platforms.advanced();
                boolean hasBiosOpt = false, hasBackupOpt = false;
                for (int pi = 0; pi < m.current.getListView().getCount(); pi++) {
                    String s = m.current.getListView().getItemAtPosition(pi).toString();
                    if (s.contains("BIOS-sectie")) hasBiosOpt = true;
                    if (s.contains("Back-up & herstel")) hasBackupOpt = true;
                }
                ok(QuickFolders.ADVANCED.equals(m.currentTitle) && !hasBiosOpt && hasBackupOpt,
                        "Advanced storage exposes Back-up & herstel without BIOS-sectie");
                press(m, 97);
                if (m.current != null && m.current.isShowing()) {
                    ok(Platforms.STORAGE.equals(m.currentTitle), "Back from advanced restores storage");
                    press(m, 97);
                }
                StorageBudget.Snapshot savedFree = m.storage;
                m.storage = new StorageBudget.Snapshot(new StorageBudget.Volume(100L << 20, true), -1, Collections.emptyMap());
                Game bigZip = new Game("Big Disc Game", "PS2", "BlueRoms");
                bigZip.file = "Big.zip";
                bigZip.bytes = 500L * 1024L * 1024L;
                ok(!m.storageWarning(bigZip).isEmpty(), "Main.storageWarning warns when free space < download+unpack size");
                m.storage = new StorageBudget.Snapshot(new StorageBudget.Volume(50L << 30, true), -1, Collections.emptyMap());
                ok(m.storageWarning(bigZip).isEmpty(), "Main.storageWarning stays silent when plenty of free space exists");
                m.storage = savedFree;
                m.clearRecentSearches();
                for (String rs : new String[] {"zelda", "mario", "metroid", "kirby", "castlevania", "pokemon", "chrono", "Zelda"})
                    m.recordSearch(rs);
                List<String> recent = m.recentSearches();
                ok(recent.size() == 6 && "Zelda".equals(recent.get(0)) && !"mario".equals(recent.get(5)),
                        "Recent searches deduplicate case-insensitively and cap cleanly at 6 chips");
                m.clearRecentSearches();
                // Regression #5a: Dynamic Retro vs Xbox controller layout + Sort/Filter + Verras me! + multi-game downloadQueue!
                ok(!Controls.isXboxDescriptor("Retroid Pocket Controller", 0x057e)
                                && Controls.isXboxDescriptor("Xbox Wireless Controller", 0x045e)
                                && "Y".equals(m.controls.favLabel()) && "X".equals(m.controls.mediaLabel()),
                        "Controls dynamically classifies Retro vs Xbox descriptors and defaults Retro to Y/X");
                m.controls.setLayoutMode(Controls.LAYOUT_XBOX);
                ok("X".equals(m.controls.favLabel()) && "Y".equals(m.controls.mediaLabel())
                                && m.controls.isFavKey(android.view.KeyEvent.KEYCODE_BUTTON_X)
                                && m.controls.isMediaKey(android.view.KeyEvent.KEYCODE_BUTTON_Y),
                        "Xbox controller layout switches UI labels & keys dynamically to X=fav / Y=search+media");
                m.controls.setLayoutMode(Controls.LAYOUT_AUTO);
                m.sortFilterMenu();
                boolean hasSurprise = false, hasRegFilter = false, hasDirectToggle = false;
                for (int fi = 0; fi < m.current.getListView().getCount(); fi++) {
                    String s = m.current.getListView().getItemAtPosition(fi).toString();
                    if (s.startsWith("Verras me!")) hasSurprise = true;
                    if (s.startsWith("Regio")) hasRegFilter = true;
                    if (s.contains("Alleen directe downloads")) hasDirectToggle = true;
                }
                ok("Sorteren & filteren".equals(m.currentTitle) && m.current.getListView().getCount() >= 10
                                && hasSurprise && hasRegFilter && hasDirectToggle,
                        "Top-right Filter opens Sorteren & filteren with Verras me!, Regio, and Alleen directe downloads");
                press(m, 97);
                if (!m.rows.isEmpty()) {
                    m.surpriseMe();
                    ok(m.store != null && m.store.visible(), "Verras me! picks a game and opens its Store page");
                    press(m, 97);
                }
                // Regression #5a-2: Multi-game persistent DownloadQueue while active download runs (NEVER blocks with "Al een download bezig"!)
                Main.Job holdJob = m.new Job();
                holdJob.title = "Active Runner";
                holdJob.system = "GB";
                holdJob.key = "GB active-runner";
                holdJob.status = "Downloaden 50 %";
                m.job = holdJob;
                try {
                    // Regression 0.7.0.2: Neither active downloads NOR "Catalogi laden…" may EVER hide Search, Raster/Rij, or Filter!
                    m.notice = "";
                    m.pending = 2;
                    m.errors.clear();
                    m.blueLoadingMore = false;
                    grid.refresh();
                    String sb = m.shelfBanner(), bn = m.banner();
                    int[] tfOrder = grid.topFocusOrder();
                    boolean hasSearchHit = false, hasRasterHit = false, hasListHit = false, hasFilterHit = false;
                    for (int ci = 0; ci < grid.getChildCount(); ci++) {
                        CharSequence cd = grid.getChildAt(ci).getContentDescription();
                    if (cd == null) continue;
                        if ("Zoeken".contentEquals(cd)) hasSearchHit = true;
                        else if ("Weergave: Raster".contentEquals(cd)) hasRasterHit = true;
                        else if ("Weergave: Rij".contentEquals(cd)) hasListHit = true;
                        else if ("Sorteren & filteren".contentEquals(cd)) hasFilterHit = true;
                    }
                    ok(sb.isEmpty() && !bn.isEmpty() && tfOrder.length >= 3
                                    && hasRasterHit && hasListHit && hasFilterHit && hasSearchHit,
                            "Header controls (Zoeken, Raster/Rij, Filter) stay 100% present during active download AND Catalogi laden");
                    m.pending = 0;
                    // Regression #83: BackgroundRunner.enqueue MUST refuse duplicating an already-active key!
                    BackgroundRunner.startingKey = "GB active-runner";
                    try {
                        DownloadQueue.Entry dup = new DownloadQueue.Entry("dup1", "Active Runner", "GB",
                                "GB active-runner", "BlueRoms", DownloadMethod.AUTO, "direct",
                                "https://downloads.consoleroms.com/roms/a.zip", "", "",
                                "a.zip", 100, true, "", "", false, false, -1, "", "", "", "", "", 0L);
                        ok(BackgroundRunner.enqueue(m, dup, null) == 0 && DownloadQueue.size(m) == 0,
                                "BackgroundRunner refuses re-enqueuing an actively downloading game (prevents double download/unpack)");
                    } finally {
                        BackgroundRunner.startingKey = "";
                    }
                    int q1 = m.enqueueDownload(m.rows.get(0).first(), "Queue Test 1", "GB", "GB queuetest1", true, "");
                    int q2 = m.enqueueDownload(m.rows.get(0).first(), "Queue Test 2", "GB", "GB queuetest2", true, "");
                    ok(q1 == 1 && q2 == 2 && m.queueIndex("GB queuetest2") == 1
                                    && DownloadQueue.size(m) == 2,
                            "Multi-game persistent DownloadQueue tracks multiple queued titles cleanly while active");
                    // Regression #65: Clicking "In wachtrij zetten" in Store enqueues directly — never shows "Al een download bezig"!
                    Game qGame = new Game("Queue Store Game", "GB", "ConsoleROMs");
                    qGame.link = "https://downloads.consoleroms.com/roms/QueueStore.zip";
                    Store qStore = new Store(m, Store.singleGroup(qGame));
                    qStore.open();
                    ok("In wachtrij zetten".equals(qStore.button()),
                            "Store button shows In wachtrij zetten while another download is active");
                    qStore.primary();
                    ok(!"Al een download bezig".equals(m.currentTitle)
                                    && m.queueIndex(qGame.key()) == 2
                                    && "In wachtrij (#3)".equals(qStore.button()),
                            "In wachtrij zetten adds directly to persistent queue without Al een download bezig popup");
                    press(m, 97);
                } finally {
                    m.removeQueued("GB queuetest1");
                    m.removeQueued("GB queuetest2");
                    DownloadQueue.clear(m);
                    m.job = null;
                }
                // Regression #5c: Strict 1-button-1-function Duo keyboard: D-pad+A types, X=space, Y=backspace, L2=clear, B=exit (NO L1/R1 duplicates!)
                if (m.dual()) {
                    m.search();
                    ok(m.current != null && m.second != null && m.second.getChildAt(0) instanceof Remote,
                            "Search opens controller keyboard on Duo lower screen");
                    Remote kr = (Remote) m.second.getChildAt(0);
                    press(m, 96); // A -> types 'q'
                    press(m, 22); // DPAD_RIGHT -> 'w'
                    press(m, 96); // A -> types 'w'
                    press(m, 99); // X (mediaKey) -> space
                    press(m, 100); // Y (favKey) -> backspace
                    ok(kr.activeEdit != null && "qw".equals(kr.activeEdit.getText().toString()),
                            "Duo controller keyboard types via D-pad+A, X space, and Y backspace");
                    press(m, 103); // R1 -> must NOT double-bind space
                    press(m, 102); // L1 -> must NOT double-bind backspace
                    ok(kr.activeEdit != null && "qw".equals(kr.activeEdit.getText().toString()),
                            "L1/R1 do not duplicate Y/X bindings in Duo keyboard");
                    press(m, 104); // L2 -> clear all
                    ok(kr.activeEdit != null && kr.activeEdit.getText().toString().isEmpty(),
                            "L2 clears search text in Duo keyboard");
                    press(m, 96); // A -> 'w'
                    press(m, 97); // B -> MUST exit keyboard, NOT backspace!
                    ok(m.current == null || !m.current.isShowing(),
                            "B always exits Duo keyboard instead of acting as backspace");
                }
                // Regression #5b: OwnedRoms smart title normalization + zero sequel false positives + opt-in source subtitle!
                ok(OwnedRoms.key("3DS", "Legend of Zelda, The - Ocarina of Time 3D (USA) (Rev 1).3ds")
                                .equals(OwnedRoms.key("3DS", "The Legend of Zelda: Ocarina of Time 3D"))
                                && OwnedRoms.key("PS2", "Grand Theft Auto - San Andreas (USA) (v3.00).iso")
                                        .equals(OwnedRoms.key("PS2", "Grand Theft Auto: San Andreas"))
                                && !OwnedRoms.key("SNES", "Final Fantasy II (USA).sfc")
                                        .equals(OwnedRoms.key("SNES", "Final Fantasy III (USA).sfc"))
                                && !OwnedRoms.key("NES", "Super Mario Bros. (World).nes")
                                        .equals(OwnedRoms.key("NES", "Super Mario Bros. 3 (USA).nes")),
                        "OwnedRoms matches external ROM filenames across articles/tags with zero sequel collisions");
                Map<String, OwnedRoms.Entry> prevOwned = m.owned;
                try {
                    Game zelda3ds = new Game("The Legend of Zelda: Ocarina of Time 3D", "3DS", "BlueRoms");
                    zelda3ds.link = "https://example.test/oot.3ds";
                    String zk = OwnedRoms.key("3DS", "Legend of Zelda, The - Ocarina of Time 3D (USA).3ds");
                    m.owned = Collections.singletonMap(zk,
                            new OwnedRoms.Entry("3DS", "Legend of Zelda, The - Ocarina of Time 3D (USA).3ds",
                                    "SD > Roms > n3ds", 536870912L));
                    Store ownedStore = new Store(m, Store.singleGroup(zelda3ds));
                    ok(m.isOwned(zelda3ds) && ownedStore.saved() && Store.IN_BIEB.equals(ownedStore.button())
                                    && ownedStore.fileLine().contains("Ocarina of Time 3D"),
                            "externally copied ROM automatically detected in Store to prevent double downloads");
                    m.owned = Collections.emptyMap();
                    Store freshStore = new Store(m, Store.singleGroup(zelda3ds));
                    ok(freshStore.downloadSubtitle().contains("Via BlueRoms"),
                            "Download button clearly shows active source (Via BlueRoms)");
                    Game naamloos = new Game("Onbekend spel", "3DS", "BlueRoms");
                    boolean niet = m.ownedFile(naamloos) == null;
                    m.owned = Collections.singletonMap(zk, new OwnedRoms.Entry("3DS", "oot.3ds", "SD", 1L));
                    boolean nogNiet = m.ownedFile(naamloos) == null && m.isOwned(zelda3ds);
                    naamloos.file = "Legend of Zelda, The - Ocarina of Time 3D (USA).3ds";
                    boolean wel = m.ownedFile(naamloos) != null;
                    m.owned = Collections.emptyMap();
                    ok(niet && nogNiet && wel && m.ownedFile(naamloos) == null && !m.isOwned(zelda3ds),
                            "the owned answer follows a new scan and a file name filled in later");
                } finally {
                    m.owned = prevOwned;
                }
                // Unified 2-button Store checks: clean 1-click Download + Andere bestanden picker + BlueRoms login button + mislukt/gelukt issue hygiene + pin/guide regression checks
                {
                    Game g1 = new BlueRoms.Offer("Super Mario 64", "N64", BlueRomsChecks.GBA_TOKEN,
                            "n64/sm64", "", "", "9.8", 8388608).game();
                    Game g2 = new ConsoleRoms.Offer("Super Mario 64", "N64", "nintendo-64", "super-mario-64", "").game();
                    g2.bytes = 8100000;
                    Group dualOffers = Store.singleGroup(g1);
                    dualOffers.choices.add(g2);
                    Store altStore = new Store(m, dualOffers);
                    altStore.sourceSearched = true;
                    ok(altStore.selected == g2
                                    && !altStore.downloadSubtitle().contains("kies bron")
                                    && !altStore.downloadSubtitle().contains("kies methode")
                                    && altStore.hasOtherFiles()
                                    && altStore.otherLabel().startsWith("Andere bestanden"),
                            "2-button Store selects fastest Direct source automatically and exposes Andere bestanden");
                    altStore.showOtherFiles();
                    String otherBlueRow = m.current != null && m.current.getListView() != null
                            && m.current.getListView().getCount() > 1
                            ? m.current.getListView().getItemAtPosition(1).toString() : "";
                    ok("Andere bestanden".equals(m.currentTitle) && m.current != null
                                    && m.current.getListView() != null && m.current.getListView().getCount() == 2
                                    && m.current.getListView().getItemAtPosition(0).toString().contains("ConsoleROMs")
                                    && otherBlueRow.contains("BlueRoms")
                                    && (otherBlueRow.contains("via TorBox") || otherBlueRow.contains("TorBox koppelen"))
                                    && !otherBlueRow.contains("TorBox (reserve)"),
                            "Andere bestanden lists matching sources sorted Direct-first and labels BlueRoms honestly as TorBox");
                    press(m, 97);
                    // Reopening shared Group clears stale gekozen pin from an earlier Andere bestanden pick
                    g2.gekozen = true;
                    Store reopened = new Store(m, dualOffers);
                    ok(!g2.gekozen && reopened.selected == g2 && !reopened.selected.gekozen,
                            "Reopening a shared catalog Group resets stale gekozen pin state");
                    // BlueRoms without mirror + TorBox reserve enabled aligns CTA & subtitle with TorBox login state
                    boolean prevReserve = DownloadMethod.torboxReserve(m.prefs);
                    Store prevStore = m.store;
                    Main.Job prevJob = m.job;
                    try {
                        DownloadMethod.setTorboxReserve(m.prefs, true);
                        Store blueOnly = new Store(m, Store.singleGroup(g1));
                        blueOnly.mirrorChecked = true;
                        blueOnly.preResolvedMirror = null;
                        boolean hasTb = m.vault.has(Vault.ACCOUNT);
                        ok(hasTb
                                        ? "Download".equals(blueOnly.button()) && blueOnly.downloadSubtitle().contains("TorBox (reserve)")
                                        : "Inloggen & Download".equals(blueOnly.button()) && blueOnly.downloadSubtitle().contains("koppel TorBox"),
                                "BlueRoms with no direct mirror aligns CTA and subtitle with TorBox reserve login state");
                        // When TorBox reserve is OFF and no direct mirror exists, CTA guides to Downloads & bronnen (no doomed Download)
                        DownloadMethod.setTorboxReserve(m.prefs, false);
                        Game prevCurGame = m.currentGame;
                        m.store = blueOnly;
                        m.currentGame = g1;
                        ok("Downloads & bronnen".equals(blueOnly.button())
                                        && blueOnly.downloadSubtitle().contains("zet bron of reserve aan")
                                        && "boeken".equals(Spelblad.stand(m).prent),
                                "BlueRoms with no mirror and TorBox reserve OFF offers Downloads & bronnen instead of a doomed Download");
                        m.currentGame = prevCurGame;
                        DownloadMethod.setTorboxReserve(m.prefs, true);
                        // Background mislukt when Store not visible never plants stale issue; gelukt clears issue
                        ok(!blueOnly.mislukt(g1.key(), "Stale error") && blueOnly.issue.isEmpty(),
                                "Store.mislukt ignores non-visible Store without planting stale error banner");
                        blueOnly.issue = "Eerdere fout";
                        blueOnly.gelukt(g1.key());
                        ok(blueOnly.issue.isEmpty(), "Store.gelukt clears previous error banner");
                        // The same Store retains an explicit user choice across retries and primary presses.
                        Main.Job hold = m.new Job();
                        hold.title = "Hold Pin Check";
                        hold.system = "GB";
                        hold.key = "GB hold-pin-check";
                        hold.status = "Downloaden 50 %";
                        m.job = hold;
                        Game pinGame = new Game("Pin Retry Check", "GB", "ConsoleROMs");
                        pinGame.link = "https://downloads.consoleroms.com/roms/PinRetry.zip";
                        Store pinStore = new Store(m, Store.singleGroup(pinGame));
                        pinStore.open();
                        pinGame.gekozen = true;
                        pinStore.issue = "Verbinding verbroken";
                        pinStore.primary();
                        List<DownloadQueue.Entry> retryQ = DownloadQueue.all(m);
                        ok(pinGame.gekozen && !retryQ.isEmpty() && retryQ.get(retryQ.size() - 1).pinned,
                                "Probeer opnieuw preserves pinned Andere bestanden selection into DownloadQueue");
                        DownloadQueue.clear(m);
                        pinGame.gekozen = true;
                        pinStore.issue = "";
                        pinStore.primary();
                        List<DownloadQueue.Entry> freshQ = DownloadQueue.all(m);
                        ok(pinGame.gekozen && !freshQ.isEmpty() && freshQ.get(freshQ.size() - 1).pinned,
                                "Current detail page keeps the explicit file selection");
                        press(m, 97);
                        // Pinned Andere bestanden hotfix regressions: zero mirror hijack, TorBox login gate & retry hygiene
                        String prevAccount;
                        try {
                            prevAccount = m.vault.get(Vault.ACCOUNT);
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                        String prevMapGba = m.prefs.getString("map.GBA", null);
                        Game gBlueGba = new BlueRoms.Offer("Pin Blue GBA", "GBA", BlueRomsChecks.GBA_TOKEN,
                                "gba/pinblue", "", "", "9.2", 4096).game();
                        Game gRomsFunGb = new RomSources.Offer(RomSources.ROMSFUN, "Pin RomsFun GB", "GB",
                                "gameboy/pin-rf", "https://romsfun.com/download/pin-rf-1", 4096,
                                "PinRomsFun.zip", "", "USA", "", "", "", "", "").game();
                        BackgroundRunner.ResolvedDirect fakeMirror = new BackgroundRunner.ResolvedDirect(
                                "https://downloads.consoleroms.com/roms/fake-hijack.zip",
                                "fake-hijack.zip", "ConsoleROMs");
                        try {
                            if (prevMapGba == null)
                                m.prefs.edit().putString("map.GBA", m.prefs.getString("map.GB",
                                        "content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fgba")).commit();
                            // 1) Pinned BlueRoms WITHOUT TorBox account and TorBox reserve OFF -> prompts login, never hijacks
                            m.vault.remove(Vault.ACCOUNT);
                            DownloadMethod.setTorboxReserve(m.prefs, false);
                            Store pinBlueUnlinked = new Store(m, Store.singleGroup(g1));
                            pinBlueUnlinked.open();
                            pinBlueUnlinked.preResolvedMirror = fakeMirror;
                            pinBlueUnlinked.preResolvedAtMs = SystemClock.elapsedRealtime();
                            BackgroundRunner.putPrefetchedMirror(g1.key(), fakeMirror);
                            pinBlueUnlinked.pickOtherFile(g1);
                            ok(g1.gekozen && pinBlueUnlinked.preResolvedMirror == null && !pinBlueUnlinked.mirrorSearching
                                            && pinBlueUnlinked.needsTorboxLogin()
                                            && "Inloggen bij TorBox".equals(m.currentTitle)
                                            && BackgroundRunner.takePrefetchedMirror(g1.key()) == null,
                                    "Pinned BlueRoms without TorBox clears mirror and opens TorBox login even with reserve OFF");
                            press(m, 97); // cancel TorBox login -> back on Store; pin stays intact
                            ok(g1.gekozen && "Inloggen & Download".equals(pinBlueUnlinked.button())
                                            && pinBlueUnlinked.downloadSubtitle().contains("Via BlueRoms · TorBox koppelen")
                                            && !pinBlueUnlinked.downloadSubtitle().contains("1× koppelen")
                                            && !pinBlueUnlinked.downloadSubtitle().contains("snelste bron"),
                                    "Canceling TorBox login keeps pinned BlueRoms CTA & honest TorBox subtitle");
                            pinBlueUnlinked.primary();
                            ok(g1.gekozen && "Inloggen bij TorBox".equals(m.currentTitle),
                                    "Tapping Inloggen & Download preserves pinned BlueRoms choice and reopens login");
                            if (m.current != null && m.current.isShowing())
                                press(m, 97); // close TorBoxSetup (do not press B again when no dialog is showing)
                            // 2) Pinned BlueRoms WITH TorBox account and TorBox reserve OFF -> queues TORBOX + pinned, zero mirror handoff
                            try {
                                m.vault.put(Vault.ACCOUNT, FAKE);
                            } catch (Exception e) {
                                throw new RuntimeException(e);
                            }
                            DownloadMethod.setTorboxReserve(m.prefs, false);
                            DownloadQueue.clear(m);
                            Store pinBlueLinked = new Store(m, Store.singleGroup(gBlueGba));
                            pinBlueLinked.open();
                            pinBlueLinked.preResolvedMirror = fakeMirror;
                            pinBlueLinked.preResolvedAtMs = SystemClock.elapsedRealtime();
                            BackgroundRunner.putPrefetchedMirror(gBlueGba.key(), fakeMirror);
                            pinBlueLinked.pickOtherFile(gBlueGba);
                            List<DownloadQueue.Entry> blueQ = DownloadQueue.all(m);
                            DownloadQueue.Entry blueE = blueQ.isEmpty() ? null : blueQ.get(blueQ.size() - 1);
                            ok(gBlueGba.gekozen && pinBlueLinked.preResolvedMirror == null && !pinBlueLinked.mirrorSearching
                                            && !pinBlueLinked.needsTorboxLogin()
                                            && BackgroundRunner.takePrefetchedMirror(gBlueGba.key()) == null
                                            && blueE != null && blueE.pinned
                                            && "blueroms".equals(blueE.kind)
                                            && DownloadMethod.TORBOX.equals(blueE.method)
                                            && "TorBox".equals(Downloads.entryBadge(blueE)),
                                    "Pinned BlueRoms with TorBox queues pinned TORBOX entry with zero prefetched mirror handoff");
                            DownloadQueue.clear(m);
                            ok(pinBlueLinked.downloadSubtitle().startsWith("Via BlueRoms · TorBox")
                                            && !pinBlueLinked.downloadSubtitle().contains("Direct Turbo")
                                            && !pinBlueLinked.downloadSubtitle().contains("snelste bron"),
                                    "Pinned BlueRoms subtitle honestly shows Via BlueRoms · TorBox");
                            if (m.current != null && m.current.isShowing())
                                press(m, 97);
                            // 3) Pinned Tier-2 Direct source (ROMSFUN) -> never replaced by prefetched Tier-1 mirror
                            Store pinRfStore = new Store(m, Store.singleGroup(gRomsFunGb));
                            pinRfStore.open();
                            pinRfStore.preResolvedMirror = fakeMirror;
                            pinRfStore.preResolvedAtMs = SystemClock.elapsedRealtime();
                            BackgroundRunner.putPrefetchedMirror(gRomsFunGb.key(), fakeMirror);
                            ok(Store.isTier2Direct(gRomsFunGb)
                                            && pinRfStore.downloadSubtitle().contains("ConsoleROMs"),
                                    "Unpinned Tier-2 Direct source can auto-upgrade to faster prefetched mirror");
                            pinRfStore.pickOtherFile(gRomsFunGb);
                            List<DownloadQueue.Entry> rfQ = DownloadQueue.all(m);
                            DownloadQueue.Entry rfE = rfQ.isEmpty() ? null : rfQ.get(rfQ.size() - 1);
                            ok(gRomsFunGb.gekozen && pinRfStore.preResolvedMirror == null && !pinRfStore.mirrorSearching
                                            && BackgroundRunner.takePrefetchedMirror(gRomsFunGb.key()) == null
                                            && rfE != null && rfE.pinned
                                            && "romsource".equals(rfE.kind) && RomSources.ROMSFUN.equals(rfE.arg1),
                                    "Pinned Tier-2 Direct source clears mirror and queues pinned exact source");
                            DownloadQueue.clear(m);
                            ok(pinRfStore.downloadSubtitle().startsWith("USA · Direct Turbo · Via ROMSFUN")
                                            && !pinRfStore.downloadSubtitle().contains("ConsoleROMs"),
                                    "Pinned Tier-2 Direct source subtitle shows chosen source, never prefetched mirror");
                            if (m.current != null && m.current.isShowing())
                                press(m, 97);
                            // 4) Retrying a failed pinned BlueRoms download from Downloads keeps pinned + TORBOX and drops stale mirror
                            DownloadQueue.Entry failedPinned = DownloadQueue.Entry.fromGame(
                                    gBlueGba, gBlueGba.title, "GBA", gBlueGba.key(), DownloadMethod.TORBOX, true, "");
                            Downloads.mislukt(failedPinned, "TorBox tijdelijk niet bereikbaar");
                            BackgroundRunner.putPrefetchedMirror(gBlueGba.key(), fakeMirror);
                            m.downloads();
                            Downloads dmgr = m.downloadsMgr;
                            int failRow = -1;
                            String failBadge = "";
                            if (dmgr != null) {
                                for (int ri = 0; ri < dmgr.rows.size(); ri++) {
                                    Downloads.Row rr = dmgr.rows.get(ri);
                                    if (!rr.child && rr.entry != null && gBlueGba.key().equals(rr.entry.key)) {
                                        failRow = ri;
                                        failBadge = rr.entry.methodBadge;
                                        break;
                                    }
                                }
                            }
                            ok(failRow >= 0 && "TorBox".equals(failBadge),
                                    "Downloads lists failed pinned BlueRoms entry with TorBox badge");
                            dmgr.handleClick(failRow);
                            int retryRow = -1;
                            for (int ri = 0; ri < dmgr.rows.size(); ri++) {
                                Downloads.Row rr = dmgr.rows.get(ri);
                                if (rr.child && "retry_failed".equals(rr.actionId)
                                        && rr.entry != null && gBlueGba.key().equals(rr.entry.key)) {
                                    retryRow = ri;
                                    break;
                                }
                            }
                            ok(retryRow >= 0, "Expanding failed pinned row reveals retry_failed action");
                            dmgr.handleClick(retryRow);
                            List<DownloadQueue.Entry> retryBlueQ = DownloadQueue.all(m);
                            DownloadQueue.Entry retryBlueE = retryBlueQ.isEmpty() ? null : retryBlueQ.get(retryBlueQ.size() - 1);
                            ok(Downloads.misluktVan(gBlueGba.key()) == null
                                            && BackgroundRunner.takePrefetchedMirror(gBlueGba.key()) == null
                                            && retryBlueE != null && retryBlueE.pinned
                                            && "blueroms".equals(retryBlueE.kind)
                                            && DownloadMethod.TORBOX.equals(retryBlueE.method)
                                            && "TorBox".equals(Downloads.entryBadge(retryBlueE)),
                                    "Retrying failed pinned BlueRoms from Downloads strips stale mirror and preserves pinned TORBOX order");
                            if (m.current != null && m.current.isShowing())
                                press(m, 97);
                        } finally {
                            Downloads.vergeet(gBlueGba.key());
                            BackgroundRunner.takePrefetchedMirror(gBlueGba.key());
                            BackgroundRunner.takePrefetchedMirror(gRomsFunGb.key());
                            BackgroundRunner.takePrefetchedMirror(g1.key());
                            DownloadQueue.clear(m);
                            if (prevMapGba == null)
                                m.prefs.edit().remove("map.GBA").commit();
                            else
                                m.prefs.edit().putString("map.GBA", prevMapGba).commit();
                            if (prevAccount == null)
                                m.vault.remove(Vault.ACCOUNT);
                            else {
                                try {
                                    m.vault.put(Vault.ACCOUNT, prevAccount);
                                } catch (Exception e) {
                                    throw new RuntimeException(e);
                                }
                            }
                        }
                        // Guide multi-edition group retains all Guide editions in Andere bestanden even after non-guide offer,
                        // and result() respects explicitEdition without snapping back to another region
                        Guide dsGuide = Guide.all.get("DS");
                        Game eu = dsGuide.entry("GuideCheck (Europe)", "Europe");
                        Game us = dsGuide.entry("GuideCheck (USA)", "USA");
                        Group guideGroup = Store.singleGroup(eu);
                        guideGroup.choices.add(us);
                        Store gs = new Store(m, guideGroup);
                        gs.sourceSearched = true;
                        Game genericOffer = new ConsoleRoms.Offer("GuideCheck", "DS", "nintendo-ds", "guidecheck", "").game();
                        gs.add(genericOffer);
                        gs.select(genericOffer);
                        ok(!gs.edition.guide && gs.hasOtherFiles(),
                                "Guide group keeps Andere bestanden enabled after non-guide offer selection");
                        gs.showOtherFiles();
                        ok("Andere bestanden".equals(m.currentTitle) && m.current != null
                                        && m.current.getListView() != null && m.current.getListView().getCount() == 3,
                                "Andere bestanden keeps Guide editions visible even when edition switched to non-guide offer");
                        press(m, 97);
                        gs.pending = 1;
                        gs.pickOtherFile(eu);
                        ok(!gs.blueLoading && gs.edition == eu && gs.explicitEdition && gs.selected == null,
                                "pickOtherFile to unavailable Guide edition clears stale blueLoading and pins edition");
                        Game usOffer = new Game("GuideCheck (USA)", "DS", "ConsoleROMs");
                        usOffer.file = "GuideCheck (USA).nds";
                        usOffer.link = "https://downloads.consoleroms.com/roms/GuideCheck-USA.nds";
                        gs.result(Collections.singletonList(usOffer), null, gs.request);
                        ok(gs.edition == eu && gs.selected == null && !gs.blueLoading && "Andere bestanden".equals(gs.button()),
                                "result() never snaps explicit Guide edition back to an unrelated region");
                        Game euOffer = new Game("GuideCheck (Europe)", "DS", "ConsoleROMs");
                        euOffer.file = "GuideCheck (Europe).nds";
                        euOffer.link = "https://downloads.consoleroms.com/roms/GuideCheck-EU.nds";
                        gs.pending = 1;
                        gs.result(Collections.singletonList(euOffer), null, gs.request);
                        ok(gs.edition == eu && gs.selected == euOffer,
                                "result() selects the matching offer for an explicit Guide edition");
                        press(m, 97);
                    } finally {
                        DownloadQueue.clear(m);
                        m.job = prevJob;
                        m.store = prevStore;
                        DownloadMethod.setTorboxReserve(m.prefs, prevReserve);
                    }
                }
                // Regression #6: Zero-flash favorite toggle keeps the EXACT same AlertDialog instance open!
                if (!m.rows.isEmpty()) {
                    m.open();
                    android.app.AlertDialog storeDlg = m.current;
                    boolean wasStar = m.stars.contains(m.store.base.key());
                    m.store.toggleFavorite();
                    ok(m.current == storeDlg && m.current.isShowing()
                                    && m.stars.contains(m.store.base.key()) != wasStar,
                            "toggling favorite updates UI in-place with zero dialog recreation or black flash");
                    m.store.toggleFavorite(); // restore original star state
                    press(m, 97);
                }
                // Regression #7: Cinematic MediaLightbox responds to L1/R1 and B from controller
                MediaLightbox.open(m, Arrays.asList(
                        "https://www.blueroms.ws/static/game/1/imgs/screenshots/screenshot1.png",
                        "https://www.blueroms.ws/static/game/1/imgs/screenshots/screenshot2.png",
                        "https://www.blueroms.ws/static/game/1/imgs/screenshots/screenshot3.png"),
                        0, "Lightbox Check", null);
                ok(MediaLightbox.current() != null && MediaLightbox.current().index == 0,
                        "MediaLightbox opens edge-to-edge on index 0");
                press(m, 103);
                ok(MediaLightbox.current() != null && MediaLightbox.current().index == 1,
                        "R1 steps forward in MediaLightbox");
                press(m, 102);
                ok(MediaLightbox.current() != null && MediaLightbox.current().index == 0,
                        "L1 steps backward in MediaLightbox");
                press(m, 97);
                ok(MediaLightbox.current() == null, "B dismisses MediaLightbox cleanly");
                if (m.dual()) {
                    // Duo Regression #1: Systemen list scrolls past 12+ rows via DPAD_DOWN
                    m.platforms.browse("");
                    Remote sysR = (Remote) m.second.getChildAt(0);
                    ok(sysR != null && sysR.choices != null && sysR.choices.getCount() > 20,
                            "Systemen opened with full console list on Duo");
                    for (int s = 0; s < 12; s++)
                        press(m, 20);
                    ok(sysR.position == 12, "Systemen D-pad scrolls smoothly to item 12+");
                    press(m, 97);
                    // Duo Regression #2: 1 single DPAD_DOWN from last row (Updates) reaches sole B Terug button (NO redundant A Bevestigen)!
                    boolean prevPad = m.controls.pad;
                    try {
                        m.controls.pad = true;
                        m.settings();
                        Remote setR = (Remote) m.second.getChildAt(0);
                        int lastIdx = setR.choices.getCount() - 1;
                        setR.moveTo(lastIdx);
                        press(m, 20);
                        ok(setR.buttonFocus == 0 && setR.actionOrder.size() == 1,
                                "single DPAD_DOWN from last row immediately focuses sole B Terug button");
                        press(m, 19);
                        ok(setR.buttonFocus == -1 && setR.position == lastIdx,
                                "single DPAD_UP returns immediately from Terug to last row");
                        press(m, 97);
                    } finally {
                        m.controls.pad = prevPad;
                    }
                    // The box of pencils: D-pad shows a colour, A keeps it, B returns to the list.
                    int inktVooraf = m.prefs.getInt("inktkleur", 0);
                    try {
                        m.appearance();
                        Inktdoos.open(m, m::appearance);
                        Remote doos = (Remote) m.second.getChildAt(0);
                        int plek = Math.floorMod(inktVooraf, 8);
                        ok(doos.inktdoos != null && doos.buttonFocus == -1 && Inktdoos.proef() == Papier.INKTEN[inktVooraf],
                                "Inktkleur opens on the lower screen at the colour in use");
                        press(m, 22);
                        press(m, 20);
                        int nieuw = (plek + 1) % 8 + 8;
                        ok(Inktdoos.proef() == Papier.INKTEN[nieuw] && m.prefs.getInt("inktkleur", 0) == inktVooraf,
                                "D-pad only previews a colour");
                        press(m, 96);
                        ok(m.prefs.getInt("inktkleur", 0) == nieuw && Papier.accent == Papier.INKTEN[nieuw]
                                        && m.current != null && m.second.getChildAt(0) == doos,
                                "A keeps the colour and colours the shop at once");
                        press(m, 20);
                        ok(doos.buttonFocus == 0, "D-pad down leaves the pencils for Terug");
                        ok(m.nav.page.parent != null && m.nav.page.parent.reopen != null
                                        && m.nav.page.parent.label.startsWith("Beeld en bediening"),
                                "B returns from Inktkleur to the settings page");
                        press(m, 97);
                    } finally {
                        m.prefs.edit().putInt("inktkleur", inktVooraf).commit();
                        m.applyTheme();
                    }
                    // Duo Regression #3: Confirm dialog (Handmatig bijwerken) switches Terug <-> Browser without gray focus freeze!
                    m.confirm("Handmatig bijwerken", "Testtekst", "Browser", () -> {});
                    Remote cfmR = (Remote) m.second.getChildAt(0);
                    ok(cfmR != null && cfmR.actionOrder.size() == 2 && cfmR.buttonFocus == 1
                                    && !cfmR.hasFocus() && !cfmR.getDefaultFocusHighlightEnabled(),
                            "Duo confirm dialog focuses primary button cleanly with zero gray highlight");
                    press(m, 21);
                    ok(cfmR.buttonFocus == 0 && !cfmR.hasFocus(), "DPAD_LEFT switches confirm focus to Terug");
                    press(m, 22);
                    ok(cfmR.buttonFocus == 1 && !cfmR.hasFocus(), "DPAD_RIGHT switches confirm focus back to Browser");
                    press(m, 97);
                }
                // Regression #4: Active background download NEVER shows "Lopende download" on OTHER games!
                Main.Job fakeJob = m.new Job();
                fakeJob.title = "Zelda 3DS";
                fakeJob.system = "3DS";
                fakeJob.key = "3DS/zelda";
                fakeJob.status = "Voorbereiden 1 %";
                m.job = fakeJob;
                String oldHist = m.prefs.getString("historyList", null);
                try {
                    Game otherGame = new Game("4-in-1 Fun Pak", "GB", "No-Intro");
                    otherGame.guide = true;
                    Store otherStore = new Store(m, Store.singleGroup(otherGame));
                    ok(!otherStore.button().equals("Lopende download")
                                    && !otherStore.message().contains("Bekijk de huidige taak"),
                            "other game never displays Lopende download while a different game downloads");
                    // Regression #4b: Downloads SmoothBar parses preparing/active % cleanly, preserves completed cover art, shows method row, AND allows deleting completed downloads!
                    m.prefs.edit().putString("historyList",
                            "[{\"title\":\"Ocarina of Time 3D\",\"system\":\"3DS\",\"file\":\"oot.3ds\",\"path\":\"Roms > n3ds\",\"key\":\"3DS/oot\",\"size\":536870912,\"picture\":\"https://www.blueroms.ws/static/game/99/imgs/covers/oot.png\",\"source\":\"BlueRoms\",\"score\":\"9.9\",\"genre\":\"Adventure\",\"method\":\"Direct Turbo\",\"time\":1700000000000}]")
                            .commit();
                    Downloads.open(m);
                    ok(m.downloadsMgr != null && m.downloadsMgr.visible()
                                    && m.downloadsMgr.activeProgressPct() == 1
                                    && m.downloadsMgr.activeIndeterminate(),
                            "Downloads SmoothBar uses smooth indeterminate wave at 1% preparing");
                    // Verify completed download entry preserves persisted cover art & metadata!
                    Downloads.Entry histEntry = m.downloadsMgr.entries.size() > 1 ? m.downloadsMgr.entries.get(1) : null;
                    ok(histEntry != null && histEntry.resolved != null
                                    && "https://www.blueroms.ws/static/game/99/imgs/covers/oot.png".equals(histEntry.resolved.picture)
                                    && "Direct Turbo".equals(histEntry.methodBadge),
                            "Completed download preserves cover art URL, score, genre and method badge");
                    fakeJob.status = "Downloaden 42 %";
                    ok(m.downloadsMgr.activeProgressPct() == 42 && !m.downloadsMgr.activeIndeterminate(),
                            "Downloads SmoothBar switches smoothly to determinate at 42%");
                    boolean hasClearAll = false, hasMethodRow = false;
                    for (Downloads.Row r : m.downloadsMgr.rows) {
                        if ("clear_history".equals(r.actionId))
                            hasClearAll = true;
                        if ("method_settings".equals(r.actionId))
                            hasMethodRow = true;
                    }
                    ok(hasClearAll && !hasMethodRow,
                            "Downloads exposes Voltooide downloads wissen cleanly with zero Downloadmethode clutter");
                    // Expand completed download row (index 1) and verify Uit lijst verwijderen action
                    m.downloadsMgr.handleClick(1);
                    boolean hasRemoveOne = false;
                    for (Downloads.Row r : m.downloadsMgr.rows)
                        if ("remove_history".equals(r.actionId))
                            hasRemoveOne = true;
                    ok(hasRemoveOne, "expanding completed download exposes Uit lijst verwijderen action");
                    press(m, 97); // collapse
                    press(m, 97); // close Downloads
                } finally {
                    m.job = null;
                    if (oldHist == null)
                        m.prefs.edit().remove("historyList").remove("history").commit();
                    else
                        m.prefs.edit().putString("historyList", oldHist).commit();
                }
                // Regression #5: LoadingOverlay shows synchronized Duo combo & Solo theatre without disturbing m.current!
                LoadingOverlay.Handle lh = LoadingOverlay.show(m, "Test laden…", "Even geduld");
                if (m.dual() && m.second != null)
                    m.second.refresh(); // Verify DeckView.buttons() preserves busyOverlay when a menu dialog dismisses!
                ok(m.busyDialog != null && m.busyDialog.isShowing()
                                && (m.current == null || !m.current.isShowing())
                                && (!m.dual() || m.second.findViewWithTag("busyOverlay") instanceof LoadingOverlay.DuoBottomLoaderView),
                        "LoadingOverlay displays synchronized Duo combo (and survives second.refresh()) without modifying m.current");
                m.shelf().tikOm = 0;
                m.shelf().straks(5000);
                ok(m.shelf().tikOm == 0 || !m.dual(), "the shelf stands still under the waiting pages of two screens");
                lh.dismiss();
                m.shelf().straks(5000);
                ok(m.shelf().tikOm > 0 || !Motion.enabled(), "and moves on when they are gone");
                ok(m.busyDialog == null && (!m.dual() || m.second.findViewWithTag("busyOverlay") == null),
                        "LoadingOverlay dismisses cleanly on both screens");
                // Regression #6: L1 / R1 cycles logically through all visible consoles without shrinking!
                String origFilter = m.filter;
                Map<String, Boolean> origSourceOn = new HashMap<>();
                try {
                    for (Source src : m.sources) {
                        if (src.builtinRomSite()) {
                            origSourceOn.put(src.id, m.prefs.getBoolean("on." + src.id, true));
                            m.prefs.edit().putBoolean("on." + src.id, true).commit();
                        }
                    }
                    m.filter = "Alles";
                    m.render();
                    int totalSystems = m.cycleFilters().size();
                    ok(totalSystems >= 20, "L1/R1 cycle includes all visible consoles (" + totalSystems + ")");
                    List<String> visited = new ArrayList<>();
                    for (int step = 0; step < 6; step++) {
                        press(m, 103); // R1
                        visited.add(m.filter);
                    }
                    ok(visited.equals(Arrays.asList("DS", "3DS", "GBA", "GBC", "GB", "NES"))
                                    && m.cycleFilters().size() == totalSystems,
                            "R1 cycles logically DS -> 3DS -> GBA -> GBC -> GB -> NES without shrinking (" + visited + ")");
                    for (int step = 0; step < 6; step++)
                        press(m, 102); // L1
                    ok("Alles".equals(m.filter), "L1 reverses cleanly back to Alles");
                } finally {
                    for (Map.Entry<String, Boolean> e : origSourceOn.entrySet())
                        m.prefs.edit().putBoolean("on." + e.getKey(), e.getValue()).commit();
                    m.ui.removeCallbacks(m.shiftReload);
                    m.shiftPending = false;
                    m.browser.close();
                    m.filter = origFilter;
                    m.render();
                }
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
                m.pending = oldPending;
                m.notice = oldNotice;
                m.query = oldQuery;
                m.errors.clear();
                m.errors.putAll(oldErrors);
                m.focus = -1;
                m.primary.refresh();
                if (m.dual())
                    m.second.refresh();
            }
        });
        waitForIdleSync();
        // Real async Looper Regression #80: Terug (B) on "Voltooide downloads wissen?" inside Downloads MUST return to Downloads (never Home)!
        String prevHistAsync = m.prefs.getString("historyList", null);
        try {
            runOnMainSync(() -> {
                m.prefs.edit().putString("historyList",
                        "[{\"title\":\"Nav Test ROM\",\"system\":\"GBA\",\"file\":\"nav.gba\",\"size\":1024,\"path\":\"Roms > gba\"}]")
                        .commit();
                m.downloads();
            });
            awaitUi(() -> m.downloadsMgr != null && m.downloadsMgr.visible(), "Downloads opens cleanly with history");
            if (m.dual()) {
                runOnMainSync(() -> {
                    m.option = 0;
                    while (m.option < m.downloadsMgr.rows.size() - 1 && m.downloadsMgr.toneel(m.option) == null) m.option++;
                    m.invalidateTop(false);
                });
                checkVeeg(m, "Downloads", () -> m.downloadsMgr.toneel(m.option));
            }
            runOnMainSync(() -> {
                int clearIdx = -1;
                for (int ri = 0; ri < m.downloadsMgr.rows.size(); ri++)
                    if ("clear_history".equals(m.downloadsMgr.rows.get(ri).actionId))
                        clearIdx = ri;
                ok(clearIdx >= 0, "Downloads displays Voltooide downloads wissen row");
                m.downloadsMgr.handleClick(clearIdx);
            });
            awaitUi(() -> "Voltooide downloads wissen?".equals(m.currentTitle),
                    "Voltooide downloads wissen opens confirmation prompt");
            runOnMainSync(() -> press(m, 97)); // B / Terug -> async OnCancelListener restores Downloads!
            awaitUi(() -> m.downloadsMgr != null && m.downloadsMgr.visible() && "Downloads".equals(m.currentTitle),
                    "Terug (B) on confirm prompt inside Downloads returns directly to Downloads (never Home)");
            runOnMainSync(() -> press(m, 97));
            awaitUi(() -> m.current == null || !m.current.isShowing(), "B closes Downloads back to Home");
        } finally {
            runOnMainSync(() -> {
                if (prevHistAsync == null)
                    m.prefs.edit().remove("historyList").commit();
                else
                    m.prefs.edit().putString("historyList", prevHistAsync).commit();
                if (m.current != null && m.current.isShowing())
                    m.current.dismiss();
            });
            waitForIdleSync();
        }
        // Real async Looper Regression #77: Bibliotheek (tab 2) lists installed ROMs and cancelling delete returns to Bibliotheek!
        Map<String, OwnedRoms.Entry> savedOwnedAsync = m.owned;
        String savedMapGb = m.prefs.getString("map.GB", null);
        String savedMapRoot = m.prefs.getString("map." + Systems.ROOT, null);
        try {
            runOnMainSync(() -> {
                m.prefs.edit().remove("map.GB").remove("map." + Systems.ROOT).commit();
                OwnedRoms.Entry mockRom = new OwnedRoms.Entry("GBA", "Metroid Fusion (USA).gba",
                        "Roms > gba", 8388608L, Uri.parse("content://mock/tree"), Uri.parse("content://mock/doc/1"),
                        "primary:Roms/gba/Metroid.gba", "primary:Roms/gba", false, 0L);
                m.owned = Collections.singletonMap(OwnedRoms.key("GBA", mockRom.name), mockRom);
                m.tool(2);
            });
            awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible() && "Bibliotheek".equals(m.currentTitle),
                    "Dock tab 2 opens Bibliotheek screen");
            if (m.dual()) {
                runOnMainSync(() -> {
                    m.option = 0;
                    while (m.libraryMgr.toneel(m.option) == null) m.option++;
                    m.invalidateTop(false);
                });
                checkVeeg(m, "Bibliotheek", () -> m.libraryMgr.toneel(m.option));
            }
            runOnMainSync(() -> {
                int itemRow = -1;
                for (int li = 0; li < m.libraryMgr.rows.size(); li++)
                    if (m.libraryMgr.rows.get(li).item != null) {
                        itemRow = li;
                        break;
                    }
                ok(itemRow >= 0, "Bibliotheek displays installed ROM item");
                m.libraryMgr.handleClick(itemRow);
                int delRow = -1;
                for (int li = 0; li < m.libraryMgr.rows.size(); li++)
                    if ("delete_rom".equals(m.libraryMgr.rows.get(li).actionId))
                        delRow = li;
                ok(delRow >= 0, "Expanding Bibliotheek game reveals Spel verwijderen uit map action");
                m.libraryMgr.handleClick(delRow);
            });
            awaitUi(() -> "Spel verwijderen?".equals(m.currentTitle),
                    "Spel verwijderen opens clear confirmation prompt");
            runOnMainSync(() -> press(m, 97));
            awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible() && "Bibliotheek".equals(m.currentTitle),
                    "Cancelling delete prompt returns cleanly to Bibliotheek");
            runOnMainSync(() -> {
                Library.Row r = m.libraryMgr.rows.get(m.option);
                ok(r.child && "delete_rom".equals(r.actionId), "the row of the game is still open, on the button he came from");
                press(m, 97);
                ok(m.libraryMgr.expandedId == null, "B folds the row up first");
                press(m, 97);
            });
            awaitUi(() -> m.current == null || !m.current.isShowing(), "B closes Bibliotheek cleanly");
            new VoorraadChecks(this).live(m);
            new LijstChecks(this).live(m);

            // Updates & DLC live UI verification: Library pills + per-game cleanup sheet + Store Updates & DLC page!
            Addons.ScanResult savedAddons = m.ownedAddons;
            try {
                runOnMainSync(() -> {
                    Uri fakeTree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs");
                    OwnedRoms.Entry mk8Rom = new OwnedRoms.Entry("Switch",
                            "Mario Kart 8 Deluxe [0100152000022000][v0].nsp", "Interne opslag › ROMs › switch",
                            7_200_000_000L, fakeTree,
                            Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fswitch%2FMK8.nsp"),
                            "primary:ROMs/switch/MK8.nsp", "primary:ROMs/switch", false, 1700000000000L);
                    Map<String, OwnedRoms.Entry> swMap = new LinkedHashMap<>();
                    swMap.put(OwnedRoms.key("Switch", mk8Rom.name), mk8Rom);
                    m.owned = swMap;
                    Addons.LocalFile updFile = new Addons.LocalFile("Switch", Addons.UPDATE,
                            "Mario Kart 8 Deluxe (World) (v1376256) (v3.0.5) (Update).nsp",
                            "Interne opslag › ROMs › _addons › switch › Updates", 2_710_000_000L, 1700000001000L,
                            fakeTree,
                            Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2F_addons%2Fswitch%2FUpdates%2FMK8_upd.nsp"),
                            "primary:ROMs/_addons/switch/Updates/MK8_upd.nsp", "primary:ROMs/_addons/switch/Updates");
                    Addons.LocalFile dlcFile = new Addons.LocalFile("Switch", Addons.DLC,
                            "Mario Kart 8 Deluxe - Wave 1-6 (World) (DLC Unlocker) (eShop).nsp",
                            "Interne opslag › ROMs › _addons › switch › DLC", 132_000L, 1700000002000L,
                            fakeTree,
                            Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2F_addons%2Fswitch%2FDLC%2FMK8_dlc.nsp"),
                            "primary:ROMs/_addons/switch/DLC/MK8_dlc.nsp", "primary:ROMs/_addons/switch/DLC");
                    m.ownedAddons = new Addons.ScanResult(Arrays.asList(updFile, dlcFile));
                    Library.open(m);
                });
                awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible() && !m.libraryMgr.allItems.isEmpty(),
                        "Bibliotheek opens with Switch game and attached Updates & DLC");
                runOnMainSync(() -> {
                    int mkRow = -1;
                    for (int li = 0; li < m.libraryMgr.rows.size(); li++)
                        if (m.libraryMgr.rows.get(li).item != null
                                && m.libraryMgr.rows.get(li).item.rom.name.contains("Mario Kart 8")) {
                            mkRow = li;
                            break;
                        }
                    ok(mkRow >= 0 && m.libraryMgr.rows.get(mkRow).item.updateCount == 1
                                    && m.libraryMgr.rows.get(mkRow).item.dlcCount == 1,
                            "Bibliotheek item attaches 1 Update + 1 DLC pill to Mario Kart 8 Deluxe");
                    m.libraryMgr.handleClick(mkRow);
                    int cleanRow = -1;
                    for (int li = 0; li < m.libraryMgr.rows.size(); li++)
                        if ("clean_game_addons".equals(m.libraryMgr.rows.get(li).actionId)) {
                            cleanRow = li;
                            break;
                        }
                    ok(cleanRow >= 0, "Expanding game with addons reveals Updates & DLC verwijderen action");
                    m.libraryMgr.handleClick(cleanRow);
                });
                awaitUi(() -> m.current != null && m.currentTitle.startsWith("Updates & DLC")
                                && m.current.getListView() != null && m.current.getListView().getCount() == 3,
                        "Per-game Updates & DLC cleanup sheet lists Alle verwijderen + Update v3.0.5 + DLC Wave 1-6");
                runOnMainSync(() -> {
                    android.widget.ListView lv = m.current.getListView();
                    ok(lv.getItemAtPosition(0).toString().contains("Alle updates & DLC verwijderen")
                                    && lv.getItemAtPosition(1).toString().contains("v3.0.5")
                                    && lv.getItemAtPosition(2).toString().contains("Wave 1-6"),
                            "Cleanup sheet shows bulk delete + individual selectable Update & DLC items");
                    press(m, 97);
                });
                awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible(), "B returns from addon cleanup to Bibliotheek");
                runOnMainSync(() -> {
                    press(m, 97);
                    press(m, 97);
                });
                awaitUi(() -> m.current == null || !m.current.isShowing(), "B closes Bibliotheek");

                // Store Updates & DLC integration: multi-file Switch BlueRoms + sibling offer tests 4-tile 2x2 Bento + Updates & DLC page!
                Store[] addonStoreBox = {null};
                runOnMainSync(() -> {
                    Game swGame = new Game("Mario Kart 8 Deluxe", "Switch", "BlueRoms");
                    swGame.bytes = 7_200_000_000L;
                    BlueRoms.Offer bo = new BlueRoms.Offer("Mario Kart 8 Deluxe", "Switch",
                            "/download/abc12345678901234567", "switch/mario_kart_8_deluxe",
                            "", "2017-04-28", "9.6", swGame.bytes);
                    bo.details = new BlueRoms.Details("Racing", "Nintendo", "Nintendo", "9.6",
                            "2017-04-28", "/download/abc12345678901234567", "World", "MK8", "EN,NL", "",
                            "Eden", swGame.bytes,
                            Arrays.asList(
                                    "Mario Kart 8 Deluxe (World) (Rev 4).7z",
                                    "Mario Kart 8 Deluxe (World) (v1376256) (v3.0.5) (Update).nsp",
                                    "Mario Kart 8 Deluxe - Wave 1-6 (World) (DLC Unlocker) (eShop).7z"),
                            Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
                    swGame.blue = bo;
                    Game swAlt = new Game("Mario Kart 8 Deluxe", "Switch", "BlueRoms");
                    swAlt.bytes = 7_100_000_000L;
                    swAlt.file = "Mario Kart 8 Deluxe (USA).nsp";
                    swAlt.blue = new BlueRoms.Offer("Mario Kart 8 Deluxe", "Switch",
                            "/download/xyz98765432109876543", "switch/mario_kart_8_deluxe_alt",
                            "", "2017-04-28", "9.6", swAlt.bytes);
                    Catalog.Group swGrp = new Catalog.Group();
                    swGrp.choices.add(swGame);
                    swGrp.choices.add(swAlt);
                    addonStoreBox[0] = new Store(m, swGrp);
                    addonStoreBox[0].open();
                });
                awaitUi(() -> addonStoreBox[0] != null && addonStoreBox[0].visible()
                                && addonStoreBox[0].alternatives >= 0
                                && addonStoreBox[0].addonsIndex >= 0 && addonStoreBox[0].addons.size() == 2,
                        "Store detects Switch Update + DLC alongside Andere bestanden and exposes 4-tile Bento");
                if (m.dual() && !m.swapped) {
                    runOnMainSync(() -> {
                        Remote rem = (Remote) m.second.getChildAt(0);
                        ok(rem != null && rem.werkblad != null
                                        && rem.werkblad.rij1.getChildCount() == 2
                                        && rem.werkblad.rij2.getChildCount() == 2
                                        && rem.werkblad.rij2.getVisibility() == android.view.View.VISIBLE,
                                "Duo 4-tile Store renders crisp 2x2 Bento grid with zero truncation");
                        rem.handleKey(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_DOWN));
                        int s1 = rem.storeSlot;
                        rem.handleKey(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
                        int s2 = rem.storeSlot;
                        rem.handleKey(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_DOWN));
                        int s4 = rem.storeSlot;
                        rem.handleKey(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_LEFT));
                        int s3 = rem.storeSlot;
                        rem.handleKey(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_UP));
                        int s1Back = rem.storeSlot;
                        rem.handleKey(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_UP));
                        int s0Back = rem.storeSlot;
                        ok(s1 == 1 && s2 == 2 && s4 == 4 && s3 == 3 && s1Back == 1 && s0Back == 0,
                                "2x2 Bento D-pad navigation cycles 0->1->2->4->3->1->0 deterministically (got "
                                        + s1 + "," + s2 + "," + s4 + "," + s3 + "," + s1Back + "," + s0Back + ")");
                    });
                }
                runOnMainSync(() -> addonStoreBox[0].openAddons());
                awaitUi(() -> "Updates & DLC".equals(m.currentTitle) && m.current != null
                                && m.current.getListView() != null && m.current.getListView().getCount() >= 3,
                        "Store Updates & DLC page lists Update v3.0.5, DLC Wave 1-6, and folder setup row");
                runOnMainSync(() -> {
                    android.widget.ListView lv = m.current.getListView();
                    boolean hasUpd = false, hasDlc = false, hasMap = false;
                    for (int ai = 0; ai < lv.getCount(); ai++) {
                        String txt = lv.getItemAtPosition(ai).toString();
                        if (txt.contains("Update v3.0.5") && txt.contains("Opgeslagen")) hasUpd = true;
                        if (txt.contains("Wave 1-6") && txt.contains("Opgeslagen")) hasDlc = true;
                        if (txt.startsWith("Update- & DLC-map")) hasMap = true;
                    }
                    ok(hasUpd && hasDlc && hasMap,
                            "Store Updates & DLC page reflects locally saved status for Update v3.0.5 & DLC Wave 1-6 + folder row");
                    press(m, 97);
                });
                awaitUi(() -> addonStoreBox[0] != null && addonStoreBox[0].visible(),
                        "B returns from Updates & DLC back to Store cleanly");
                // a row that comes or goes opens the page anew; the old one stays on the glass until the new one is drawn
                runOnMainSync(() -> {
                    Store s = addonStoreBox[0];
                    android.widget.ListView oud = s.dialog.getListView();
                    int rijen = oud.getCount();
                    Object eerste = oud.getItemAtPosition(1);
                    List<Game> hadOffers = new ArrayList<>(s.offers);
                    s.offers.clear();
                    s.chosen = false;
                    s.show();
                    ok(s.dialog.getListView() != oud && s.dialog.getListView().getCount() == rijen - 1,
                            "the game page opens anew with one row less");
                    ok(oud.getCount() == rijen && oud.getAdapter().getCount() == rijen
                                    && eerste.equals(oud.getAdapter().getItem(1)),
                            "the page that makes way keeps its own rows, so a tap cannot crash it");
                    int slot = m.nav.page.row;
                    oud.performItemClick(null, 1, 1);
                    ok(m.current == s.dialog && m.nav.page.row == slot,
                            "a tap on the page that makes way opens nothing of the new one");
                    s.offers.addAll(hadOffers);
                    s.chosen = true;
                    s.show();
                });
                awaitUi(() -> addonStoreBox[0].visible() && addonStoreBox[0].alternatives >= 0,
                        "the game page has all its rows again");
                runOnMainSync(() -> press(m, 97));
                awaitUi(() -> m.current == null || !m.current.isShowing(), "B closes Store cleanly");

                // Pagination regression (user-reported 17/17+ -> 24/24+): advancing from last loaded page when
                // newly loaded higher-rated games sort above the tail game MUST land on page 18/24 (never jump to 24/24)!
                runOnMainSync(() -> {
                    Map<String, List<Game>> savedFeeds = new LinkedHashMap<>(m.feeds);
                    int savedSort = m.sortMode;
                    String savedFilter = m.filter;
                    String savedQuery = m.query;
                    int savedIndex = m.index;
                    boolean savedHasMore = m.blueHasMore;
                    boolean savedLoadingMore = m.blueLoadingMore;
                    int savedBladWens = m.bladWens;
                    try {
                        DeckView sh = m.shelf();
                        int per = Math.max(1, sh.per());
                        if (!sh.listScroll()) {
                            m.filter = "Alles";
                            m.query = "";
                            m.sortMode = 1; // Hoogste rating: new higher-rated batch sorts ABOVE old page-17 tail!
                            m.feeds.clear();
                            List<Game> batch1 = new ArrayList<>();
                            int p17Count = 17 * per;
                            for (int bi = 0; bi < p17Count; bi++) {
                                Game g = new Game("Page17Game " + bi, "GBA", "BlueRoms");
                                g.blue = new BlueRoms.Offer(g.title, "GBA", "/download/p17_" + bi,
                                        "gba/p17_" + bi, "", "2004-01-01",
                                        bi == p17Count - 1 ? "5.0" : "8.0", 8_000_000L);
                                batch1.add(g);
                            }
                            m.feeds.put("test_page17", batch1);
                            m.blueHasMore = true;
                            m.blueLoadingMore = false;
                            m.bladWens = 0;
                            m.render();
                            // Stand on page 17 (0-indexed 16), specifically on the lowest-rated tail game
                            ok(m.rows.size() == p17Count, "all synthetic page-17 entries visible before selection");
                            m.index = p17Count - 1;
                            int pageBefore = sh.page() + 1;
                            // Simulate user pressing Next Page on 17/17+ -> triggers load-more with bladWens = 17 (page 18)
                            m.bladWens = sh.page() + 1;
                            m.blueLoadingMore = true;
                            // Now simulate loadMoreBlue() arriving with 7 new pages of HIGHER-rated (9.5) games!
                            List<Game> combined = new ArrayList<>(batch1);
                            for (int ni = 0; ni < 7 * per; ni++) {
                                Game g = new Game("NewTopGame " + ni, "GBA", "BlueRoms");
                                g.blue = new BlueRoms.Offer(g.title, "GBA", "/download/new_" + ni,
                                        "gba/new_" + ni, "", "2005-01-01", "9.5", 8_000_000L);
                                combined.add(g);
                            }
                            m.feeds.put("test_page17", combined);
                            m.blueLoadingMore = false;
                            m.restore = "";
                            m.followFirst = false;
                            m.vulAan();
                            int pageAfter = sh.page() + 1;
                            int totalPagesAfter = (m.rows.size() + per - 1) / per;
                            ok(pageBefore == 17 && totalPagesAfter == 24 && pageAfter == 18,
                                    "Next page from 17/17+ advances cleanly to 18/24 (not 24/24): before="
                                            + pageBefore + " after=" + pageAfter + "/" + totalPagesAfter);
                        }
                    } finally {
                        m.feeds.clear();
                        m.feeds.putAll(savedFeeds);
                        m.sortMode = savedSort;
                        m.filter = savedFilter;
                        m.query = savedQuery;
                        m.blueHasMore = savedHasMore;
                        m.blueLoadingMore = savedLoadingMore;
                        m.bladWens = savedBladWens;
                        m.render();
                        m.index = Math.max(0, Math.min(savedIndex, Math.max(0, m.rows.size() - 1)));
                    }
                });
            } finally {
                runOnMainSync(() -> {
                    m.ownedAddons = savedAddons;
                    if (m.current != null && m.current.isShowing()) {
                        m.nav.page = null;
                        m.current.dismiss();
                    }
                });
            }
        } finally {
            runOnMainSync(() -> {
                SharedPreferences.Editor ed = m.prefs.edit();
                if (savedMapGb != null) ed.putString("map.GB", savedMapGb);
                if (savedMapRoot != null) ed.putString("map." + Systems.ROOT, savedMapRoot);
                ed.commit();
                m.owned = savedOwnedAsync;
                if (m.current != null && m.current.isShowing())
                    m.current.dismiss();
            });
            waitForIdleSync();
        }
        // Real async Looper Regression #79: Dual-screen GameInfo (Spelgegevens) photo gallery cycles L1/R1 & B returns to Store!
        Store[] infoStoreBox = {null};
        try {
            runOnMainSync(() -> {
                Game infoGame = new Game("Sly Cooper", "PS2", "BlueRoms");
                infoGame.link = "https://example.test/sly.7z";
                infoGame.bytes = 2400000000L;
                infoGame.picture = "https://media.blueroms.ws/covers/sly.jpg";
                BlueRoms.Offer slyOffer = new BlueRoms.Offer("Sly Cooper", "PS2", "", "https://example.test/sly.7z",
                        infoGame.picture, "2002-09-23", "9.0", infoGame.bytes);
                BlueRoms.Details slyDet = new BlueRoms.Details("Platformer", "Sucker Punch", "Sony", "9.0",
                        "2002-09-23", "", "USA", "Sly.7z", "EN", "", "NetherSX2", infoGame.bytes,
                        Collections.singletonList("Sly.iso"),
                        Collections.singletonList("https://media.blueroms.ws/covers/sly.jpg"),
                        Arrays.asList("https://media.blueroms.ws/screenshots/sly1.jpg",
                                "https://media.blueroms.ws/screenshots/sly2.jpg"),
                        Collections.emptyList());
                slyOffer.details = slyDet;
                infoGame.blue = slyOffer;
                infoStoreBox[0] = new Store(m, Store.singleGroup(infoGame));
                infoStoreBox[0].open();
            });
            awaitUi(() -> infoStoreBox[0] != null && infoStoreBox[0].visible(), "Store open for Spelgegevens test");
            runOnMainSync(() -> infoStoreBox[0].infoDetails());
            awaitUi(() -> m.gameInfoMgr != null && m.gameInfoMgr.visible()
                            && GameInfo.TITLE.equals(m.currentTitle) && m.gameInfoMgr.photos.size() == 3,
                    "Spelgegevens opens rich dual-screen photo dossier with screenshots + cover");
            runOnMainSync(() -> {
                press(m, 103); // R1 -> photo 1
                ok(m.gameInfoMgr.photoIndex == 1, "R1 advances Spelgegevens cinema photo to index 1");
                press(m, 102); // L1 -> photo 0
                ok(m.gameInfoMgr.photoIndex == 0, "L1 steps Spelgegevens cinema photo back to index 0");
                // Regression 0.8.0.4: 1-button-1-function in Spelgegevens!
                // Pressing A on the photo filmstrip MUST NOT duplicate [X] Volledig scherm, and no duplicate fallback quickCards exist!
                ok(m.gameInfoMgr.quickCards.isEmpty(),
                        "Spelgegevens without related games adds zero duplicate Volledig scherm / Favoriet / Map quick cards");
                press(m, 96); // A on photo filmstrip
                ok(MediaLightbox.current() == null,
                        "A on Spelgegevens photo filmstrip does NOT duplicate [X] Volledig scherm");
                press(m, m.controls.mediaKeyCode()); // X -> opens fullscreen lightbox cleanly!
                ok(MediaLightbox.current() != null,
                        "X (mediaKey) is the single controller shortcut that opens MediaLightbox from Spelgegevens");
                press(m, 97); // B -> closes lightbox
                ok(MediaLightbox.current() == null && m.gameInfoMgr.visible(),
                        "B closes MediaLightbox cleanly back to Spelgegevens");
                press(m, 97); // B -> async restore Store!
            });
            awaitUi(() -> infoStoreBox[0].visible(), "B from Spelgegevens returns cleanly to Store page");
            runOnMainSync(() -> press(m, 97));
            awaitUi(() -> m.current == null || !m.current.isShowing(), "B closes Store cleanly");
        } finally {
            runOnMainSync(() -> {
                if (m.current != null && m.current.isShowing())
                    m.current.dismiss();
            });
            waitForIdleSync();
        }
        // Real async layout regression: Store Command Deck downloadable single-offer & multi-offer 3-tile Bento (Andere bestanden, Spelinfo, ROM-map & opties)!
        if (m.dual()) {
            Game soloOffer = new Game("Metal Gear Solid 2", "PS2", "BlueRoms");
            soloOffer.link = "https://example.test/mgs2.iso";
            runOnMainSync(() -> new Store(m, Store.singleGroup(soloOffer)).open());
            awaitUi(() -> m.current != null && m.second != null
                            && m.second.getChildAt(0) instanceof Remote
                            && ((Remote) m.second.getChildAt(0)).storeDeck,
                    "Store Command Deck open for async D-pad test");
            try {
                Remote[] box = {null};
                runOnMainSync(() -> {
                    box[0] = (Remote) m.second.getChildAt(0);
                    press(m, 20); // Hero -> Andere bestanden (1)
                });
                waitForIdleSync();
                ok(box[0].storeSlot == 1 && m.store.alternatives >= 0,
                        "async downloadable single-offer Store Command Deck lands on Andere bestanden (slot 1)");
                runOnMainSync(() -> press(m, 22)); // Andere bestanden (1) -> Spelinfo (2)
                waitForIdleSync();
                ok(box[0].storeSlot == 2,
                        "async DPAD_RIGHT moves to Spelinfo (slot 2)");
                runOnMainSync(() -> press(m, 22)); // Spelinfo (2) -> ROM-map & opties (3)
                waitForIdleSync();
                ok(box[0].storeSlot == 3,
                        "async DPAD_RIGHT moves to ROM-map & opties (slot 3)");
                runOnMainSync(() -> press(m, 21)); // ROM-map & opties (3) -> Spelinfo (2)
                waitForIdleSync();
                ok(box[0].storeSlot == 2,
                        "async DPAD_LEFT from ROM-map & opties returns to Spelinfo (slot 2)");
                runOnMainSync(() -> press(m, 21)); // Spelinfo (2) -> Andere bestanden (1)
                waitForIdleSync();
                runOnMainSync(() -> press(m, 21)); // Andere bestanden (1) -> ROM-map & opties (3) wrap
                waitForIdleSync();
                ok(box[0].storeSlot == 3, "async DPAD_LEFT from Andere bestanden wraps cleanly to ROM-map & opties (slot 3)");
            } finally {
                runOnMainSync(() -> {
                    if (m.current != null)
                        m.current.dismiss();
                });
                waitForIdleSync();
            }
            // Also verify multi-offer Store Command Deck exposes all 3 non-overlapping tiles: Andere bestanden (1), Spelinfo (2), ROM-map & opties (3)!
            Game m1 = new Game("Metal Gear Solid 2", "PS2", "BlueRoms");
            m1.link = "https://example.test/mgs2-a.iso";
            Game m2 = new Game("Metal Gear Solid 2", "PS2", "Retrostic");
            m2.link = "https://example.test/mgs2-b.iso";
            Group multiGroup = Store.singleGroup(m1);
            multiGroup.choices.add(m2);
            runOnMainSync(() -> new Store(m, multiGroup).open());
            awaitUi(() -> m.current != null && m.second != null
                            && m.second.getChildAt(0) instanceof Remote
                            && ((Remote) m.second.getChildAt(0)).storeDeck,
                    "Multi-offer Store Command Deck open");
            try {
                Remote[] box = {null};
                runOnMainSync(() -> {
                    box[0] = (Remote) m.second.getChildAt(0);
                    press(m, 20); // Hero -> Andere bestanden (1)
                });
                waitForIdleSync();
                ok(box[0].storeSlot == 1, "multi-offer Store lands on Andere bestanden (slot 1)");
                runOnMainSync(() -> press(m, 22)); // -> Spelinfo (2)
                waitForIdleSync();
                ok(box[0].storeSlot == 2, "multi-offer Store keeps Spelinfo directly accessible (slot 2)");
                runOnMainSync(() -> press(m, 22)); // -> ROM-map & opties (3)
                waitForIdleSync();
                ok(box[0].storeSlot == 3, "multi-offer Store reaches ROM-map & opties (slot 3)");
            } finally {
                runOnMainSync(() -> {
                    if (m.current != null)
                        m.current.dismiss();
                });
                waitForIdleSync();
            }
        }
        // Regression: clicking a Store item in ListShelf (Rij) mode on BOTH Dual-Screen & Single-Screen Landscape
        // NEVER jumps scroll position on open OR on return!
        boolean prevListMode = m.listView();
        try {
            runOnMainSync(() -> {
                m.setListView(true);
                m.render();
            });
            awaitUi(() -> {
                DeckView sh = m.shelf();
                return sh != null && sh.listShelf != null && sh.listShelf.getParent() == sh
                        && sh.listShelf.getChildCount() > 1;
            }, "ListShelf ready for zero-jump store click check");
            int[] beforeList = new int[2];
            int[] clickPos = new int[1];
            runOnMainSync(() -> {
                ListShelf ls = m.shelf().listShelf;
                ls.scrollListBy(ls.cellHeight / 2);
                ls.snapshot();
                beforeList[0] = ls.getFirstVisiblePosition();
                beforeList[1] = ls.getChildAt(0).getTop();
                clickPos[0] = Math.min(ls.getLastVisiblePosition(), beforeList[0] + 1);
            });
            waitForIdleSync();
            runOnMainSync(() -> {
                ListShelf ls = m.shelf().listShelf;
                beforeList[0] = ls.getFirstVisiblePosition();
                beforeList[1] = ls.getChildAt(0).getTop();
                m.shelf().choose(clickPos[0]);
            });
            awaitUi(() -> m.store != null && m.store.visible(),
                    "Store opens from scrolled ListShelf");
            runOnMainSync(() -> {
                if (!m.dual()) {
                    ListShelf ls = m.shelf().listShelf;
                    ok(ls != null && ls.getParent() == m.shelf() && ls.getChildCount() > 0
                                    && ls.getFirstVisiblePosition() == beforeList[0]
                                    && ls.getChildAt(0).getTop() == beforeList[1],
                            "Single-screen ListShelf stays attached with 0px jump while Store is open");
                }
                press(m, 97);
            });
            awaitUi(() -> m.current == null && m.shelf().listShelf != null
                            && m.shelf().listShelf.getParent() == m.shelf()
                            && m.shelf().listShelf.getChildCount() > 0,
                    "B closes Store back to ListShelf");
            runOnMainSync(() -> {
                ListShelf ls = m.shelf().listShelf;
                ok(ls.getFirstVisiblePosition() == beforeList[0]
                                && ls.getChildAt(0).getTop() == beforeList[1],
                        "ListShelf restores exact 0px scroll offset after closing Store item ("
                                + ls.getFirstVisiblePosition() + "/" + ls.getChildAt(0).getTop()
                                + " vs " + beforeList[0] + "/" + beforeList[1] + ")");
            });
        } finally {
            runOnMainSync(() -> {
                if (m.current != null && m.current.isShowing())
                    m.current.dismiss();
                m.setListView(prevListMode);
                m.render();
            });
            waitForIdleSync();
        }
    }
    void checkOfflineStorage(Context c) throws Exception {
        File folder = new File(c.getCacheDir(), "test-" + UUID.randomUUID());
        if (!folder.mkdir())
            throw new AssertionError("cache sandbox");
        Context isolated = new ContextWrapper(c) {
            @Override
            public File getNoBackupFilesDir() {
                return folder;
            }
        };
        Source publicFeed = BlueRoms.source();
        Game g = new Game("A/B", "DS", BlueRoms.NAME);
        g.link = "https://test.example/file.nds?token=hidden";
        g.description = "magnet:?xt=urn:btih:example";
        g.author = "Maker";
        g.bytes = 123456;
        long stamp = System.currentTimeMillis();
        try {
            Offline.put(isolated, publicFeed.id, Collections.singletonList(g), stamp);
            Offline copy = Offline.get(isolated, publicFeed);
            ok(copy != null && copy.time == stamp && copy.games.get(0).title.equals("A/B")
                            && copy.games.get(0).bytes == 123456,
                    "cold cache retains title, size and update time");
            ok(!copy.games.get(0).available()
                            && filter(Collections.singletonList(copy.games), "maker", "DS",
                                       Collections.emptySet())
                                            .size()
                                    == 1,
                    "offline search works without download candidates");
            File stored = folder.listFiles()[0];
            try (InputStream input = new FileInputStream(stored)) {
                String data = new String(read(input, MB), "UTF-8");
                ok(!data.contains("magnet:") && !data.contains("test.example") && !data.contains("token"),
                        "no URLs, magnets or credentials persisted");
            }
            rejected("empty response preserves last good catalogue",
                    () -> Offline.put(isolated, publicFeed.id, Collections.emptyList(), stamp));
            ok(Offline.get(isolated, publicFeed).games.size() == 1,
                    "prior snapshot readable after bad refresh");
            Game second = new Game("Test Delta", "DS", BlueRoms.NAME);
            second.link = "https://test.example/fixture.nds?abc=def";
            Game other = new Game("Another platform", "GBA", BlueRoms.NAME);
            Offline.put(isolated, publicFeed.id, "DS", Arrays.asList(g, second, other), stamp + 1);
            Offline systemCopy = Offline.get(isolated, publicFeed, "DS");
            ok(systemCopy != null && systemCopy.games.size() == 2 && systemCopy.time == stamp + 1
                            && systemCopy.games.get(1).offline && !systemCopy.games.get(1).available()
                            && systemCopy.games.get(1).link.isEmpty()
                            && Offline.get(isolated, publicFeed).games.size() == 1
                            && Offline.get(isolated, publicFeed, "GBA") == null,
                    "per-system fallback is scoped, metadata-only and separate from the home list");
            rejected("empty result cannot wipe a good system cache", () ->
                    Offline.put(isolated, publicFeed.id, "DS", Collections.singletonList(other), stamp + 2));
            ok(Offline.get(isolated, publicFeed, "DS").games.size() == 2, "scoped copy survives an empty replacement");
            rejected("a search string cannot be a disk key", () ->
                    Offline.put(isolated, publicFeed.id, "../DS", Collections.singletonList(g), stamp + 3));
            Offline.forget(isolated, publicFeed.id);
            ok(Offline.get(isolated, publicFeed) == null && Offline.get(isolated, publicFeed, "DS") == null
                            && folder.listFiles().length == 0,
                    "removed source leaves no cache behind");
            Offline.Recent recent = new Offline.Recent();
            for (int i = 0; i < 50; i++)
                recent.put("r" + i, copy);
            ok(recent.size() == 48 && !recent.containsKey("r1") && recent.containsKey("r2"),
                    "memory preview bound evicts oldest lists");
            recent.clear();
            Offline deep = new Offline(Collections.nCopies(4800, g), stamp);
            recent.put("older", deep);
            recent.put("view", deep);
            recent.get("older");
            recent.put("deep", new Offline(Collections.nCopies(5000, g), stamp));
            ok(recent.size() == 2 && recent.containsKey("older") && !recent.containsKey("view"),
                    "deep preview bound keeps the most recently viewed systems");
            recent.put("older", copy);
            recent.put("added", deep);
            ok(recent.size() == 3, "replacing a deep list releases the memory budget");
            Offline.put(isolated, "torznab:", Collections.singletonList(g), stamp);
            ok(folder.listFiles().length == 0, "private feed ignored by disk cache");
        } finally {
            Offline.forget(isolated, publicFeed.id);
            folder.delete();
        }
    }
    void checkNew(Context c) throws Exception {
        checkOfflineStorage(c);
        Game g = new Game("Raptor DS/3DS", "3DS", "Public");
        g.link = "https://example.org/a.3ds?token=hidden";
        g.description = "https://example.org/a?apikey=hidden";
        g.author = "magnet:?xt=urn:btih:example";
        g.file = "game.3ds";
        g.version = "2";
        Game snap = Offline.snapshot(Collections.singletonList(g)).get(0);
        ok(snap.offline && !snap.available() && snap.link.isEmpty() && snap.ref == null,
                "offline record cannot initiate a transfer");
        ok(snap.description.isEmpty() && snap.author.isEmpty() && snap.title.equals(g.title),
                "no credential/link text in snapshot, slash in title retained");
        ok(Offline.allowed(BlueRoms.ID) && !Offline.allowed("universal:")
                        && !Offline.allowed("catalog:https://test.org") && !Offline.allowed("torznab:")
                        && !Offline.allowed("Mijn torrents"),
                "only BlueRoms public browse metadata can be cached");
        Game user = new Game("My item", "GB", "TorBox");
        user.ref = new Box.Ref(false, 81);
        ok(Offline.snapshot(Collections.singletonList(user)).isEmpty(), "exclude personal library");
        Game roll = new Game("RollTheDice_3DS", "3DS", "Test");
        ok(Scene.displayTitle(roll).equals("RollTheDice") && roll.title.endsWith("_3DS")
                        && roll.key().endsWith("3ds"),
                "presentation-only title cleanup");
        ok("Mario Kart DS".equals(Scene.displayTitle(new Game("Mario Kart DS", "DS", "Test")))
                        && "Super Mario 64 DS".equals(Scene.displayTitle(new Game("Super Mario 64 DS", "DS", "Test")))
                        && "Example 3DS".equals(Scene.displayTitle(new Game("Example 3DS", "3DS", "Test")))
                        && "Demo".equals(Scene.displayTitle(new Game("Demo_NDS", "DS", "Test"))),
                "official names keep their platform suffix while file-style tags stay hidden");
        android.content.res.Configuration config = new android.content.res.Configuration();
        config.uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES;
        ok(Scene.dark(2, config) && !Scene.dark(0, config),
                "night setting follows system, light stays light");
        config.uiMode = android.content.res.Configuration.UI_MODE_NIGHT_NO;
        ok(!Scene.dark(2, config) && Scene.dark(1, config), "system day and explicit dark");
        Fake wait = new Fake(result("{id:3,download_finished:true,download_present:false,files:null}"),
                result("{id:3,download_finished:true,download_present:true,files:null}"), result(READY));
        Box b = new Box(new Net(wait), FAKE);
        Box.Ref ref = new Box.Ref(false, 3);
        ok(!b.state(ref).ready && !b.state(ref).ready && b.state(ref).ready,
                "wait for presence, completion and file list");
        ok(wait.urls.stream().allMatch(url -> url.contains("myitem?id=3") && !url.contains("requestdl")),
                "status retry never repeats creation or downloads early");
        rejected("wrong task status id", () -> new Box(new Net(new Fake(result("{id:5}"))), FAKE).state(ref));
        rejected("terminal TorBox failure", () -> new Box.State(new JSONObject("{download_state:'failed'}")));
        Reply busy = new Reply(429, null, null, 0, new ByteArrayInputStream(new byte[0]));
        busy.retryAfter = "120";
        Fake traffic = new Fake(busy);
        Box throttled = new Box(new Net(traffic), FAKE);
        rejected("429 starts Retry-After", () -> throttled.state(ref));
        rejected("second attempt blocked before network", () -> throttled.state(ref));
        ok(traffic.urls.size() == 1, "Retry-After respected");
        Box.Item item = new Box.Item(new JSONObject(FILE));
        Fake retry = new Fake(result("'https://a.tb-cdn.io/expired'"),
                new Reply(403, null, null, 0, new ByteArrayInputStream(new byte[0])),
                result("'https://a.tb-cdn.io/fresh'"), bytes("TEST"));
        Box ticket = new Box(new Net(retry), FAKE);
        rejected("expired download stays closed", () -> ticket.open(ref, item));
        try (Reply r = ticket.open(ref, item)) {
            ok(r != null && retry.urls.size() == 4 && retry.urls.get(0).contains("requestdl")
                            && retry.urls.get(2).contains("requestdl") && retry.urls.get(3).endsWith("fresh"),
                    "retry requests a fresh verified link without a create call");
        }
    }
    void checkRecovery(Context c, Uri tree) throws Exception {
        SharedPreferences store = Transfer.prefs(c);
        String partial = "DuoDeck-" + UUID.randomUUID() + ".part",
               other = "DuoDeck-" + UUID.randomUUID() + ".part";
        ContentResolver cr = c.getContentResolver();
        Uri p = android.provider.DocumentsContract.createDocument(
                cr, Files.directory(tree), "application/octet-stream", partial);
        Uri unrelated = android.provider.DocumentsContract.createDocument(
                cr, Files.directory(tree), "application/octet-stream", other);
        try {
            store.edit().putString("tmp:" + partial, tree.toString()).commit();
            Transfer.recover(c);
            ok(!store.contains("tmp:" + partial), "process-death journal replayed");
            Files.checkDestinationName(cr, tree, partial);
            ok(true, "journalled part removed");
            try (android.database.Cursor row = cr.query(unrelated, null, null, null, null)) {
                ok(row != null && row.moveToFirst(), "unrelated part untouched");
            }
        } finally {
            if (store.contains("tmp:" + partial))
                Transfer.recover(c);
            android.provider.DocumentsContract.deleteDocument(cr, unrelated);
        }
    }
    static class Slow extends InputStream {
        int sent;
        volatile boolean preview, paused;
        boolean closed;
        public int read() throws IOException {
            throw new IOException();
        }
        public int read(byte[] b, int off, int len) throws IOException {
            if (closed || sent >= 4194304)
                return -1;
            if (preview && sent >= 1572864) {
                paused = true;
                for (int i = 0; i < 250 && preview && !closed; i++) SystemClock.sleep(100);
            }
            SystemClock.sleep(120);
            int n = Math.min(Math.min(131072, len), 4194304 - sent);
            Arrays.fill(b, off, off + n, (byte) 83);
            sent += n;
            return n;
        }
        public void close() {
            closed = true;
        }
    }
    void checkCancel(Context c, Main m, Uri tree) throws Exception {
        String name = "Proefspel-" + UUID.randomUUID().toString().substring(0, 6) + ".gb";
        Box.Item file = new Box.Item(new JSONObject().put("id", 0).put("name", name).put("size", 4194304));
        Slow stream = new Slow();
        boolean preview = "yes".equals(opts.getString("pauseProgress"));
        stream.preview = preview;
        Fake f = new Fake(result(READY.replace("test.gb", name).replace("size:4}", "size:4194304}")),
                result("'https://a.tb-cdn.io/file'"),
                new Reply(200, null, "application/octet-stream", file.size, stream));
        Game g = new Game("Proefdownload", "GB", "Testbron");
        g.description = "Controle van de voortgang met lokale testgegevens.";
        g.ref = new Box.Ref(true, 3);
        g.file = name;
        g.bytes = file.size;
        Store store = new Store(m, StoreChecks.group(g));
        runOnMainSync(() -> {
            m.net = new Net(f);
            store.open();
        });
        awaitUi(() -> store.visible() && visibleRow(m, 0), "download action available");
        tapChoice(m, 0);
        awaitUi(()
                        -> Transfer.current != null && Transfer.current.progress > 0 && store.visible()
                        && store.button().startsWith("Downloaden"),
                "real user-initiated worker progress");
        ok(store.labels.get(0).contains("%") && m.job.automatic, "visible percentage in the download action");
        if (preview) {
            awaitUi(() -> stream.paused, "preview barrier");
            android.os.Bundle stage = new android.os.Bundle();
            stage.putString("step", "preview");
            sendStatus(2, stage);
            SystemClock.sleep(19000);
            stream.preview = false;
        }
        if (Build.VERSION.SDK_INT >= 34) {
            runOnMainSync(() -> m.moveTaskToBack(true));
            awaitUi(() -> !m.started, "activity in the background");
            int[] prior = {-1};
            runOnMainSync(() -> prior[0] = Transfer.current.progress);
            awaitUi(()
                            -> Transfer.current != null && Transfer.current.progress > prior[0],
                    "job kept transferring in background");
            ok(true, "UIDT continues while both app windows are in the background");
        }
        boolean[] ran = {false, false};
        runOnMainSync(() -> {
            Transfer.Task t = Transfer.current;
            ran[0] = Build.VERSION.SDK_INT < 34 || t.service != null;
            new Transfer.Stop().onReceive(c, new Intent("wrong"));
            ran[1] = !t.cancelled;
            new Transfer.Stop().onReceive(c, new Intent(t.run));
        });
        ok(ran[0], "Android UIDT service started on API 34+");
        ok(ran[1], "stale notification cannot cancel another transfer");
        awaitUi(() -> Transfer.current == null && m.job != null && !m.job.running, "worker stopped");
        ok(f.urls.size() == 3 && f.urls.get(1).contains("requestdl"), "cancel never opens another download");
        ok(Transfer.prefs(c).getAll().keySet().stream().noneMatch(k -> k.startsWith("tmp:")),
                "clean cancel removes part marker");
        Files.checkDestination(c.getContentResolver(), tree, file);
        ok(true, "cancelled file never published");
        runOnMainSync(() -> m.job.clear());
    }
    void checkFlow(Context c) throws Exception {
        if (!Checks.emulator())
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
        Fake f = new Fake(result("{plan:2,is_subscribed:true,email:'user@example.test'}"),
                result("{webdownload_id:3}"), result(answer),
                result("'https://a.tb-cdn.io/test'"), redirect("https://b.tb-cdn.to/file"), bytes("TEST"),
                result("{plan:2,is_subscribed:true,email:'user@example.test'}"),
                result("[{id:1,active:true},{id:2,active:false}]"), result("[]"), result("[]"));
        Main m = (Main) startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            awaitUi(() -> m.pending == 0 && m.started, "catalogue ready");
            checkNavigation(m);
            new BlueRomsChecks(this).navigation(m);
            new BlueRomsChecks(this).reload(m);
            new PlatformChecks(this).ui(m);
            new ScreenChecks(this, m).run();
            new StoreChecks(this).navigation(m);
            checkDialogFocus(m);
            if ("yes".equals(opts.getString("dual"))) {
                checkWelcome(m);
                checkGewisseld(m);
                checkDoosDraaien(m);
            }
            Game g = new Game("Flow", "GB", "Test");
            g.link = "https://example.org/test.gb";
            runOnMainSync(() -> {
                m.net = new Net(f);
                m.candidate(g, null);
            });
            awaitUi(() -> m.current != null && m.current.getButton(-1) != null
                            && "Koppelen".contentEquals(m.current.getButton(-1).getText())
                            && m.current.getWindow().getDecorView().findViewWithTag("input") instanceof android.widget.EditText,
                    "1-screen TorBox API-key wizard ready");
            ok(f.urls.isEmpty(), "new TorBox wizard requires zero clunky device-code approval requests");
            runOnMainSync(() -> {
                android.widget.EditText ed = m.current.getWindow().getDecorView().findViewWithTag("input");
                ed.setText(FAKE);
                m.current.getButton(-1).performClick();
            });
            awaitUi(()
                            -> m.vault.has(Vault.ACCOUNT) && m.current != null
                            && m.current.getButton(-1).getText().toString().equals("Download"),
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
                ok(Transfer.local(c).contains(g.key()), "saved marker verified against SAF size and name");
            } finally {
                android.provider.DocumentsContract.deleteDocument(c.getContentResolver(), saved);
            }
            ok(!Transfer.local(c).contains(g.key()), "missing file no longer marked as saved");
            // Verify Accordion Downloads expands & collapses cleanly on completed entry
            runOnMainSync(m::downloads);
            awaitUi(() -> m.downloadsMgr != null && m.downloadsMgr.visible() && m.downloadsMgr.rows.size() >= 2,
                    "accordion Downloads lists saved game");
            int baseCount = m.downloadsMgr.rows.size();
            runOnMainSync(() -> m.downloadsMgr.handleClick(0));
            awaitUi(() -> m.downloadsMgr != null && m.downloadsMgr.expandedId != null
                            && m.downloadsMgr.rows.size() > baseCount,
                    "clicking download expands inline sub-actions");
            runOnMainSync(() -> press(m, 97));
            awaitUi(() -> m.downloadsMgr != null && m.downloadsMgr.visible()
                            && m.downloadsMgr.expandedId == null && m.downloadsMgr.rows.size() == baseCount,
                    "B collapses expanded download before leaving Downloads");
            runOnMainSync(() -> press(m, 97));
            awaitUi(() -> m.current == null, "second B exits Downloads");
            // Verify direct Account controleren shows explicit confirmation feedback dialog
            runOnMainSync(() -> m.links.check(true));
            awaitUi(() -> m.current != null && "TorBox-account gecontroleerd ✓".equals(m.currentTitle),
                    "Account controleren shows explicit connected plan summary dialog");
            ok(m.links.slots != null && m.links.slots.used == 1 && m.links.slots.free() == 9
                            && m.links.slots.total == 10,
                    "Account controleren reads live TorBox active/free download slots");
            runOnMainSync(() -> m.current.dismiss());
            awaitUi(() -> m.current == null, "account check dialog dismissed");
            new Advanced(this).transaction(c, m, tree);
            new StoreChecks(this).auto(c, m, tree);
            new BlueRomsChecks(this).transferFlow(c, m, tree);
            MagnetChecks checks = new MagnetChecks(this);
            checks.transfer(c, m, tree, true, false);
            checks.transfer(c, m, tree, false, false);
            checks.transfer(c, m, tree, true, true);
            checks.transfer(c, m, tree, true, false, true, false);
            checkCancel(c, m, tree);
        } finally {
            runOnMainSync(() -> {
                if (m.job != null)
                    m.job.clear();
                m.vault.remove(Vault.ACCOUNT);
                pref.edit().putString("history", history).remove("local:GB flow").commit();
                m.finish();
            });
        }
    }
    void checkAddonsUnit(Context c) throws Exception {
        ok(Addons.supported("Switch") && Addons.supported("3DS") && Addons.supported("WiiU")
                        && !Addons.supported("GBA") && !Addons.supported("SNES"),
                "Addons.supported enables modern Update/DLC consoles and keeps retro systems clean");
        ok(Addons.BASE.equals(Addons.classify("Switch", "Mario Kart 8 Deluxe (World) (Rev 4).7z"))
                        && Addons.UPDATE.equals(Addons.classify("Switch",
                                "Mario Kart 8 Deluxe (World) (v1376256) (v3.0.5) (Update).nsp"))
                        && Addons.DLC.equals(Addons.classify("Switch",
                                "Mario Kart 8 Deluxe - Wave 1-6 (World) (DLC Unlocker) (eShop).7z"))
                        && Addons.DLC.equals(Addons.classify("Switch",
                                "Legend of Zelda, The - Breath of the Wild - DLC Pack 1 (World) (DLC).7z"))
                        && Addons.UPDATE.equals(Addons.classify("Switch",
                                "Hades_II_Update_v1.0.131497_NSW-VENOM/v-hades_ii_v262144.nsp")),
                "Addons.classify separates Base, Update, and DLC files across real Switch scene/No-Intro names");
        ok(Addons.BASE.equals(Addons.classify("Switch", "Game [0100152000022000][v0].nsp"))
                        && Addons.UPDATE.equals(Addons.classify("Switch", "[0100152000022800][v1376256].nsp"))
                        && Addons.DLC.equals(Addons.classify("Switch", "[0100152000022001][v0].nsp")),
                "Addons.classify strictly honors Switch 16-hex Title ID suffixes (000=base, 800=update, other=DLC)");
        ok("Update v3.0.5".equals(Addons.shortLabel(Addons.UPDATE,
                        "Mario Kart 8 Deluxe (World) (v1376256) (v3.0.5) (Update).nsp", "Mario Kart 8 Deluxe"))
                        && "DLC · Wave 1-6".equals(Addons.shortLabel(Addons.DLC,
                                "Mario Kart 8 Deluxe - Wave 1-6 (World) (DLC Unlocker) (eShop).7z", "Mario Kart 8 Deluxe")),
                "Addons.shortLabel extracts crisp human-readable Update version & DLC pack labels");
        String mkKey = OwnedRoms.key("Switch", "Mario Kart 8 Deluxe");
        String botwKey = OwnedRoms.key("Switch", "The Legend of Zelda: Breath of the Wild");
        ok(mkKey.equals(Addons.gameKeyForAddon("Switch",
                        "Mario Kart 8 Deluxe - Wave 1-6 (World) (DLC Unlocker) (eShop).nsp"))
                        && mkKey.equals(Addons.gameKeyForAddon("Switch",
                                "Mario Kart 8 Deluxe (World) (v1376256) (v3.0.5) (Update).nsp"))
                        && botwKey.equals(Addons.gameKeyForAddon("Switch",
                                "Legend of Zelda, The - Breath of the Wild - DLC Pack 2 (World) (DLC) (eShop).nsp")),
                "Addons.gameKeyForAddon matches Update & DLC filenames back to their base game key");
        // BlueRoms multi-file extraction + Direct-over-TorBox dedup merge
        Game sw = new Game("Mario Kart 8 Deluxe", "Switch", "BlueRoms");
        sw.blue = new BlueRoms.Offer("Mario Kart 8 Deluxe", "Switch", "/download/abcdefghijklmnop1234",
                "switch/mario_kart_8_deluxe", "", "2017-04-28", "9.6", 7000000000L);
        BlueRoms.Details det = new BlueRoms.Details("Racing", "Nintendo", "Nintendo", "9.6", "2017-04-28",
                "/download/abcdefghijklmnop1234", "World", "MK8", "EN", "", "Eden", 7000000000L,
                Arrays.asList(
                        "Mario Kart 8 Deluxe (World) (Rev 4).7z",
                        "Mario Kart 8 Deluxe (World) (v1376256) (v3.0.5) (Update).nsp",
                        "Mario Kart 8 Deluxe - Wave 1-6 (World) (DLC Unlocker) (eShop).7z",
                        "readme.nfo"),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        List<Addons.Offer> blueOffers = Addons.fromBlueRoms(sw, det);
        ok(blueOffers.size() == 2 && Addons.UPDATE.equals(blueOffers.get(0).kind)
                        && Addons.DLC.equals(blueOffers.get(1).kind),
                "Addons.fromBlueRoms extracts only playable Update & DLC files (Updates sorted first)");
        Addons.Offer directUpd = new Addons.Offer(Addons.UPDATE, "Update v3.0.5",
                "Mario Kart 8 Deluxe (World) (v1376256) (v3.0.5) (Update).nsp", "ROMSFUN", "romsource",
                RomSources.ROMSFUN, "mario-kart-8-deluxe-123",
                "https://romsfun.com/download/mario-kart-8-deluxe-123/999", 0L, true);
        @SuppressWarnings("unchecked")
        List<Addons.Offer> merged = Addons.mergeOffers(Collections.singletonList(directUpd), blueOffers);
        ok(merged.size() == 2 && merged.get(0).direct && "ROMSFUN".equals(merged.get(0).sourceName),
                "Addons.mergeOffers deduplicates identical Update offers preferring Direct HTTPS over TorBox");
        // DownloadQueue.Entry.forAddon JSON round-trip
        DownloadQueue.Entry qEntry = DownloadQueue.Entry.forAddon(sw, merged.get(0), DownloadMethod.DIRECT);
        DownloadQueue.Entry qRound = DownloadQueue.Entry.fromJson(qEntry.toJson());
        ok(qRound.isAddon() && Addons.UPDATE.equals(qRound.addonKind)
                        && qRound.addonFile.equals(merged.get(0).fileName)
                        && "Update v3.0.5".equals(qRound.addonLabel)
                        && !qRound.key.equals(sw.key()),
                "DownloadQueue.Entry.forAddon round-trips addon fields cleanly with distinct queue key");
        // ScanResult Title ID fallback matching + LocalFile.canDelete safety guards
        Uri fakeTree = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs");
        Addons.LocalFile tidUpd = new Addons.LocalFile("Switch", Addons.UPDATE,
                "[0100152000022800][v1376256].nsp", "Updates", 2000000L, 1L,
                fakeTree, Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fupd.nsp"),
                "primary:ROMs/upd.nsp", "primary:ROMs");
        Addons.LocalFile badMarker = new Addons.LocalFile("Switch", Addons.UPDATE,
                "noload.txt", "Updates", 0L, 1L,
                fakeTree, Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fnoload.txt"),
                "primary:ROMs/noload.txt", "primary:ROMs");
        Addons.ScanResult scanRes = new Addons.ScanResult(Collections.singletonList(tidUpd));
        List<Addons.LocalFile> matchedByTid = scanRes.forGame("Switch", "Mario Kart 8 Deluxe",
                "Mario Kart 8 Deluxe [0100152000022000].nsp");
        ok(matchedByTid.size() == 1 && tidUpd.canDelete() && !badMarker.canDelete(),
                "Addons.ScanResult matches Title-ID-only Switch updates and LocalFile.canDelete protects noload.txt");
        // Pass-1 audit regression suite: Switch HOS bit-12 DLC TID, false-positive guards, scene prefixes, queueKey hashing, strict matchLocalAddon, icon precedence
        ok("0100152000022000".equals(Addons.switchBaseTid("0100152000023001"))
                        && "0100152000022000".equals(Addons.switchBaseTid("0100152000022800"))
                        && Addons.DLC.equals(Addons.classify("Switch", "[0100152000023001][v0].nsp")),
                "Switch HOS bit-12 AOC DLC Title ID maps cleanly to Base Title ID");
        Addons.LocalFile bit12Dlc = new Addons.LocalFile("Switch", Addons.DLC,
                "[0100152000023001][v0].nsp", "DLC", 131072L, 2L,
                fakeTree, Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fdlc12.nsp"),
                "primary:ROMs/dlc12.nsp", "primary:ROMs");
        Addons.ScanResult bothScan = new Addons.ScanResult(Arrays.asList(tidUpd, bit12Dlc));
        List<Addons.LocalFile> matchedBoth = bothScan.forGame("Switch", "Mario Kart 8 Deluxe",
                "Mario Kart 8 Deluxe [0100152000022000].nsp");
        Addons.ScanResult afterDrop = bothScan.withoutDocIds(Collections.singleton("primary:ROMs/dlc12.nsp"));
        ok(matchedBoth.size() == 2 && afterDrop.all.size() == 1
                        && afterDrop.forGame("Switch", "Mario Kart 8 Deluxe", "Mario Kart 8 Deluxe [0100152000022000].nsp").size() == 1,
                "ScanResult links bit-12 Switch DLC TID and withoutDocIds removes deleted addons synchronously");
        ok(Addons.BASE.equals(Addons.classify("Switch", "DLC Quest (USA).nsp"))
                        && Addons.BASE.equals(Addons.classify("Switch", "Pokemon Sword + Expansion Pass [0100ABF008968000][v0].nsp"))
                        && Addons.BASE.equals(Addons.classify("Switch", "Super Smash Bros Ultimate [01006A800016E000] (Update).nsp"))
                        && !OwnedRoms.isNonGameFile("Switch", "DLC Quest (USA).nsp", 100_000_000L)
                        && OwnedRoms.isNonGameFile("Switch", "Mario Kart 8 Deluxe (v3.0.5) (Update).nsp", 2_000_000_000L),
                "Authoritative Switch base TID and strict DLC regex protect DLC Quest and Expansion Pass base games");
        ok("Update v1.0.131497".equals(Addons.shortLabel(Addons.UPDATE,
                        "Hades_II_Update_v1.0.131497_NSW-VENOM/v-hades_ii_v262144.nsp", "Hades II"))
                        && OwnedRoms.key("Switch", "Hades II").equals(
                                Addons.gameKeyForAddon("Switch", "v-hades_ii_v262144.nsp"))
                        && botwKey.equals(Addons.gameKeyForAddon("Switch", "The Legend of Zelda - Breath of the Wild DLC Pack 1.nsp"))
                        && mkKey.equals(Addons.gameKeyForAddon("Switch", "Mario Kart 8 Deluxe v3.0.5 Update.nsp")),
                "shortLabel uses full archive path and gameKeyForAddon handles scene prefixes, pre-Update semver & un-dashed DLC");
        String longPrefix = "Super_Smash_Bros_Ultimate_World_Fighter_Pass_Character_Costume_Music_Bundle_Edition_";
        Addons.Offer qDlc1 = new Addons.Offer(Addons.DLC, "DLC-pakket", longPrefix + "Pack_01.nsp",
                "BlueRoms", "blueroms", "id", "/dl/1", "", 1000L, false);
        Addons.Offer qDlc2 = new Addons.Offer(Addons.DLC, "DLC-pakket", longPrefix + "Pack_02.nsp",
                "BlueRoms", "blueroms", "id", "/dl/2", "", 1000L, false);
        ok(!qDlc1.queueKey("Switch|ssbu").equals(qDlc2.queueKey("Switch|ssbu")),
                "Offer.queueKey hashes full addon identity so long filenames never collide");
        Addons.LocalFile oldUpd = new Addons.LocalFile("Switch", Addons.UPDATE,
                "Mario Kart 8 Deluxe [0100152000022800] (v2.0.0) (Update).nsp", "Updates", 1000L, 1L,
                fakeTree, Uri.parse("content://x/d1"), "d1", "p");
        Addons.LocalFile genericDlc = new Addons.LocalFile("Switch", Addons.DLC,
                "Some Other Costume Pack (DLC).nsp", "DLC", 1000L, 1L,
                fakeTree, Uri.parse("content://x/d2"), "d2", "p");
        Addons.Offer newUpdOffer = new Addons.Offer(Addons.UPDATE, "Update v3.0.5",
                "Mario Kart 8 Deluxe [0100152000022800] (v3.0.5) (Update).nsp", "BlueRoms", "blueroms", "id", "/dl/u", "", 2000L, false);
        ok(Store.matchLocalAddon(newUpdOffer, Collections.singletonList(oldUpd)) == null
                        && Store.matchLocalAddon(qDlc1, Collections.singletonList(genericDlc)) == null
                        && Store.matchLocalAddon(merged.get(0), Collections.singletonList(
                                new Addons.LocalFile("Switch", Addons.UPDATE, "MK8 (v3.0.5) (Update).nsp",
                                        "Updates", 2000L, 1L, fakeTree, Uri.parse("content://x/d3"), "d3", "p"))) != null,
                "Store.matchLocalAddon strictly separates distinct Update versions and generic DLC labels");
        ok("folder".equals(Sheets.symbol("Update- & DLC-map"))
                        && "folder".equals(Sheets.symbol("Updates & DLC-map"))
                        && "trash".equals(Sheets.symbol("Updates & DLC verwijderen · 2"))
                        && "download".equals(Sheets.symbol("Updates & DLC · 2"))
                        && "refresh".equals(Sheets.symbol("Updates"))
                        && "search".equals(Sheets.symbol("Andere bestanden"))
                        && "boeken".equals(Sheets.symbol("Downloads & bronnen"))
                        && Sheets.symbol("Edge Emulation").startsWith("badge:")
                        && Sheets.symbol("RomsPure").startsWith("badge:")
                        && Sheets.symbol("MDK Arcade").startsWith("badge:")
                        && "info".equals(Sheets.symbol("Spelinfo"))
                        && "folder".equals(Zijblad.symbool("Update- & DLC-map"))
                        && "download".equals(Zijblad.symbool("Updates & DLC · 2"))
                        && "refresh".equals(Zijblad.symbool("Updates"))
                        && "search".equals(Zijblad.symbool("Andere bestanden"))
                        && "boeken".equals(Zijblad.symbool("Downloads & bronnen"))
                        && "info".equals(Zijblad.symbool("Spelinfo")),
                "Sheets.symbol and Zijblad.symbool map Updates & DLC, Andere bestanden, Downloads & bronnen, Spelinfo, built-in badges, and app Updates icons cleanly");
        // Pass-2 audit regressions: standalone DLC, leaf-first classify, bundle dirs, hyphenated titles, Switch Update TID+ver dedupe, custom folder safety
        ok(Addons.DLC.equals(Addons.classify("Switch", "Mario Kart 8 Deluxe - DLC.nsp"))
                        && Addons.DLC.equals(Addons.classify("Switch", "Super Smash Bros Ultimate - All DLC.nsp"))
                        && Addons.DLC.equals(Addons.classify("Switch", "Super_Smash_Bros_Ultimate_DLC_NSW-VENOM/v-ssbu_dlc.nsp"))
                        && Addons.DLC.equals(Addons.classify("3DS", "Fire Emblem Awakening - DLC.cia"))
                        && Addons.DLC.equals(Addons.classify("Switch", "Switch · DLC"))
                        && Addons.BASE.equals(Addons.classify("Switch", "DLC Quest (USA).nsp"))
                        && Addons.BASE.equals(Addons.classify("Switch", "DLC_Quest.nsp"))
                        && Addons.BASE.equals(Addons.classify("Switch", "DLC-Quest (USA).nsp"))
                        && "Mario Kart 8 Deluxe".equals(Downloads.baseTitleOf(
                                "Switch|mk8|addon:dlc:abc", "Mario Kart 8 Deluxe · DLC · Wave 1-6")),
                "Addons.DLC_PAT detects standalone DLC while protecting DLC Quest variants & Downloads.baseTitleOf strips multi-dot DLC labels");
        ok(Addons.UPDATE.equals(Addons.classify("Switch",
                        "Mario_Kart_8_Deluxe_[0100152000022000]/Mario Kart 8 Deluxe [0100152000022800][v1376256].nsp"))
                        && Addons.UPDATE.equals(Addons.classify("Switch",
                                "Zelda BOTW (DLC) + Update/Zelda BOTW Update v1.6.0.nsp")),
                "Addons.classify evaluates leaf TID & markers before parent directory");
        BlueRoms.Details bundleDet = new BlueRoms.Details("Adventure", "Nintendo", "Nintendo", "9.7",
                "2017-03-03", "/download/bundle12345678901234", "World", "BOTW", "EN", "", "Eden", 15000000000L,
                Arrays.asList(
                        "Zelda BOTW (DLC) + Update/Zelda BOTW (World).nsp",
                        "Zelda BOTW (DLC) + Update/Zelda BOTW Update v1.6.0.nsp",
                        "Zelda BOTW (DLC) + Update/Zelda BOTW DLC Pack 1.nsp"),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        List<Addons.Offer> bundleOffers = Addons.fromBlueRoms(sw, bundleDet);
        ok(bundleOffers.size() == 2 && Addons.UPDATE.equals(bundleOffers.get(0).kind)
                        && Addons.DLC.equals(bundleOffers.get(1).kind),
                "Addons.fromBlueRoms never misclassifies base ROM inside a mixed (DLC) + Update bundle directory");
        ok(OwnedRoms.key("Switch", "Pac-Man World Re-PAC").equals(
                        Addons.gameKeyForAddon("Switch", "Pac-Man World Re-PAC (Update v1.0.2).nsp"))
                        && OwnedRoms.key("Switch", "F-Zero 99").equals(
                                Addons.gameKeyForAddon("Switch", "F-Zero 99 (Update v1.5.0).nsp"))
                        && OwnedRoms.key("Switch", "R-Type Final 2").equals(
                                Addons.gameKeyForAddon("Switch", "R-Type Final 2 (Update v1.0.9).nsp")),
                "Addons.gameKeyForAddon preserves real hyphenated titles (Pac-Man, F-Zero, R-Type)");
        Addons.Offer upd304 = new Addons.Offer(Addons.UPDATE, "Update v3.0.4",
                "MK8 [0100152000022800][v1310720].nsp", "BlueRoms", "blueroms", "id", "/dl/1", "", 1000L, false);
        Addons.Offer upd305 = new Addons.Offer(Addons.UPDATE, "Update v3.0.5",
                "MK8 [0100152000022800][v1376256].nsp", "BlueRoms", "blueroms", "id", "/dl/2", "", 2000L, false);
        ok(!upd304.dedupeKey().equals(upd305.dedupeKey()),
                "Addons.Offer.dedupeKey keeps distinct Switch update versions sharing the same 800 Update TID");
        SharedPreferences testSp = c.getSharedPreferences("addon_val_test", Context.MODE_PRIVATE);
        testSp.edit().clear().putString("map." + Systems.ROOT,
                "content://com.android.externalstorage.documents/tree/primary%3AROMs").commit();
        boolean rejectedVolRoot = false, rejectedOtherSys = false, acceptedGood = false;
        try {
            Addons.validateCustomFolder(testSp, "Switch",
                    Uri.parse("content://com.android.externalstorage.documents/tree/primary%3A"));
        } catch (Exception expected) { rejectedVolRoot = true; }
        try {
            Addons.validateCustomFolder(testSp, "Switch",
                    Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fn3ds"));
        } catch (Exception expected) { rejectedOtherSys = true; }
        try {
            Addons.validateCustomFolder(testSp, "Switch",
                    Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs%2F_addons%2Fswitch"));
            acceptedGood = true;
        } catch (Exception ignored) {}
        testSp.edit().clear().commit();
        ok(rejectedVolRoot && rejectedOtherSys && acceptedGood,
                "Addons.validateCustomFolder blocks volume root & other consoles' ROM folders while accepting _addons");
        ok("folder".equals(Zijblad.prent("Update- & DLC-map   ·   Nintendo Switch"))
                        && "trash".equals(Zijblad.prent("Updates & DLC · Mario Kart 8 Deluxe"))
                        && "search".equals(Zijblad.prent("Andere bestanden"))
                        && "boeken".equals(Zijblad.prent("Downloads & bronnen")),
                "Zijblad.prent maps Update- & DLC-map, per-game cleanup, Andere bestanden and Downloads & bronnen headers accurately");
    }

    void checkPrenten(Context c) {
        Papier.laad(c);
        String fout = "";
        for (Map.Entry<String, String> e : Papier.prenten.entrySet())
            if (!e.getValue().matches("[.kabweposghduy]{256}"))
                fout += ' ' + e.getKey();
        ok(Papier.prenten.size() > 20 && fout.isEmpty(), "every pixel picture is sixteen by sixteen and has only known colours" + fout);
        // in the dark the lines are light: his eyes must stay dark
        android.graphics.Bitmap logo = Papier.prent("logo", 0xffc9ffe9, 0xffff6242, 0xfffcfdfe);
        ok(logo != null && logo.getPixel(4, 7) == 0xff10142a && logo.getPixel(6, 7) == 0xfffcfdfe && logo.getPixel(4, 3) == 0xffff6242
                        && logo.getPixel(1, 14) == 0xff2f6fd0 && logo.getPixel(0, 0) == 0,
                "the shop's mark is Dop behind his handheld, with eyes that show in the dark too");
    }

    void checkOnline() throws Exception {
        new StoreChecks(this).online(getTargetContext());
        new BlueRomsChecks(this).live();
    }
}
