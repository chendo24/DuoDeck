package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Checks.*;
import static nl.duodeck.Net.*;
import static android.provider.DocumentsContract.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.json.*;

final class StoreChecks {
    final Checks t;
    StoreChecks(Checks checks) {
        t = checks;
    }
    static final String
            PASS = "only-for-local-tests",
            NEWS = "https://news.example/28/api",
            PRO = "{plan:2,is_subscribed:true,premium_expires_at:'2099-01-01T00:00:00Z'}",
            NZB = "<?xml version='1.0'?><nzb><file subject='test'><groups><group>example</group></groups>"
            + "<segments><segment bytes='4' number='1'>example@local</segment></segments></file></nzb>";
    static Reply xml(String data) {
        return new Reply(200, null, "application/xml", -1, new ByteArrayInputStream(utf(data)));
    }
    static String hit(String title, String info) {
        return "<rss xmlns:newznab='urn:newznab'><channel><item><title>" + title + "</title>"
                + "<newznab:attr name='category' value='1010'/><newznab:attr name='size' value='404'/>"
                + info + "</item></channel></rss>";
    }
    static Source news() throws Exception {
        return new Source(new JSONObject().put("type", "newznab").put("name", "Testindex").put("url", NEWS));
    }
    static Group group(Game g) {
        Group row = new Group();
        row.choices.add(g);
        return row;
    }
    /** Colours measured by the loader, and fades that are over. */
    private void beelden() throws Exception {
        android.graphics.Bitmap rood = vlak(0xffc03020), blauw = vlak(0xff2050c0);
        Game g = new Game("Kleurproef " + System.nanoTime(), "GBA", "Toets");
        Thread lader = new Thread(() -> Kleuren.meetVast(g, rood));
        lader.start();
        lader.join();
        Kleuren hier = Kleuren.meet(rood, Scene.systemColor(g.system)), daar = Kleuren.van(g);
        t.ok(daar.basis == hier.basis && daar.tweede == hier.tweede && daar.fel == hier.fel,
                "a cover measured by the loader gives the same colours as on the main thread");
        Kleuren.meetVast(g, blauw);
        t.ok(Kleuren.van(g) == daar && !rood.isRecycled(), "the first measurement of a cover stays");
        String k = "toets_" + System.nanoTime();
        Media.recordLoaded(k, rood);
        t.ok(!Motion.enabled() || Media.alphaForKey(k) < 255, "a picture that just came in still fades");
        Thread.sleep(Media.FADE_MS + 50);
        t.ok(Media.alphaForKey(k) == 255 && !Media.loadedAt.containsKey(k), "a finished fade is forgotten");
        Media.images.remove(k);
    }
    private static android.graphics.Bitmap vlak(int kleur) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(60, 80, android.graphics.Bitmap.Config.ARGB_8888);
        b.eraseColor(kleur);
        return b;
    }
    void contracts(Context c) throws Exception {
        beelden();
        t.ok(Guide.all.size() == 85 && Systems.entries.size() >= 118, "system and DAT catalogues loaded");
        t.ok("nds".equals(Systems.folder("DS")) && "n3ds".equals(Systems.folder("3DS"))
                        && "psx".equals(Systems.folder("PS1")) && "megadrive".equals(Systems.folder("MD"))
                        && "gc".equals(Systems.folder("GC")) && "DS".equals(Systems.canonical("NDS")),
                "canonical ES-DE folders and aliases");
        t.ok(Systems.entries.values().stream().filter(s -> !s.dirs.isEmpty()).count() == 104,
                "104 platforms mapped to the supported directory template");
        boolean aliases = true;
        for (Systems platform : Systems.entries.values())
            for (String folder : platform.dirs) {
                String code = Systems.canonical(folder);
                aliases &= code != null && Systems.entries.get(code).dirs.contains(folder);
            }
        t.ok(aliases && "N64DD".equals(Systems.canonical("n64dd")) && "DOS".equals(Systems.canonical("pc")),
                "every template folder resolves to an equivalent platform");
        t.ok(Systems.fits("N64DD", "image.d64") && Systems.fits("C64", "image.d64")
                        && Systems.UNKNOWN.equals(Files.system("image.d64")),
                "ambiguous .d64 asks for a system");
        SharedPreferences p = c.getSharedPreferences("zip-policy-fixture", 0);
        p.edit().clear().commit();
        t.ok("BBCMicro".equals(Systems.canonical("bbcmicro")) && "BBCMicro".equals(Files.system("demo.ssd"))
                        && Systems.fits("BBCMicro", "demo.dsd") && Systems.fits("BBCMicro", "demo.img")
                        && !Systems.fits("BBCMicro", "demo.nds") && !Systems.keep(p, "BBCMicro")
                        && Retrostic.supported("BBCMicro"), "BBC Micro uses the verified ES-DE disk formats");
        for (String code : Arrays.asList("Model2", "Model3"))
            t.ok(code.equals(Systems.canonical("Sega " + code)) && Systems.keep(p, code)
                            && Systems.fits(code, "game.zip") && Systems.fits(code, "game.7z")
                            && !Systems.fits(code, "game.bin") && RomsFun.supported(code),
                    code + " arcade archives stay intact by default");
        p.edit().putBoolean("keep.Model2", false).putBoolean("keep.Model3", false).putBoolean("keep.J2ME", false).apply();
        t.ok(Systems.keep(p, "Model2") && Systems.keep(p, "Model3") && Systems.keep(p, "J2ME"),
                "no unsupported automatic extraction for an archive-only platform, even with a legacy override");
        t.ok(!RomsFun.supported("Switch") && BlueRoms.playable("Switch")
                        && !RomsFun.supported("Satellaview") && EdgeEmu.supported("Satellaview"),
                "empty categories are not advertised where another provider covers the console");
        t.ok(!Systems.keep(p, "DS") && Systems.keep(p, "MAME"),
                "automatic extraction defaults except arcade");
        p.edit().putBoolean("unzip", false).putBoolean("keep.DS", false).apply();
        t.ok(Systems.keep(p, "GB") && !Systems.keep(p, "DS"), "global off and explicit extraction override");
        p.edit().putBoolean("unzip", true).putBoolean("keep.DS", true).apply();
        t.ok(!Systems.keep(p, "GB") && Systems.keep(p, "DS"), "per-system keep overrides default");
        Guide ds = Guide.all.get("DS");
        String raw = "clrmamepro (\n name \"Nintendo - Nintendo DS\"\n)\n"
                + "game (\n name \"Title (Europe) (En,Nl) (Rev 1)\"\n region \"Europe\"\n"
                + " rom ( name \"Title.nds\" size 400 crc DEADBEEF sha1 " + HASH + " )\n)\n";
        Game a = ds.parse(utf(raw)).get(0);
        t.ok(a.title.equals("Title") && a.guide && a.version.equals("Rev 1") && a.region.equals("Europe")
                        && a.language.equals("En, Nl") && a.file.equals("Title.nds") && a.sha1.equals(HASH)
                        && a.bytes == 400 && a.crc32.equals("DEADBEEF")
                        && !a.available(),
                "DAT identity, edition, checksums and region are metadata only");
        t.ok(!a.key().equals(new Game(a.title, a.system, "Other").key()),
                "same name never inherits a reference hash");
        t.rejected("truncated DAT", () -> ds.parse(utf(raw.substring(0, raw.length() - 2))));
        t.rejected("missing game terminator cannot merge two DAT entries", () ->
                ds.parse(utf(raw.replace("game (", "game (\n name \"Interrupted\"\ngame ("))));
        t.rejected("a complete first entry cannot replace the last known list after a partial network read", () ->
                ds.fetch(new Net(new Checks.Fake(new Net.Reply(200, null, "text/plain", utf(raw).length + 45,
                        new java.io.ByteArrayInputStream(utf(raw)))))));
        t.rejected("HTML is not a DAT file", () -> ds.parse(utf("<html>error</html>")));
        t.ok(ds.parse(utf(raw.replace("Title.nds", "../Title.nds"))).get(0).file.isEmpty(),
                "unsafe reference file omitted");
        Guide.pin(p, a, true);
        t.ok(Guide.pins(p, Collections.singleton(a.key())).get(0).sha1.equals(HASH),
                "metadata favourite restored");
        Guide.pin(p, a, false);
        t.ok(Guide.pins(p, Collections.singleton(a.key())).isEmpty(), "metadata favourite cleared");
        Group first = group(ds.entry("Test Drive (Europe)", "Europe")),
              second = group(ds.entry("Testing", "")), third = group(ds.entry("Test", ""));
        t.ok(Main.rank(Arrays.asList(second, first, third), "test")
                        .equals(Arrays.asList(third, first, second)),
                "exact and whole words before substrings");
        Game available = new Game("Available", "DS", "Demo");
        available.link = "https://example.test/available.nds";
        Group real = group(available);
        List<Group> mixed = new ArrayList<>(Arrays.asList(first, real, third));
        Main.prioritize(mixed, false);
        t.ok(mixed.equals(Arrays.asList(real, first, third)),
                "shop puts file candidates first in stable order");
        Main.prioritize(mixed, true);
        t.ok(mixed.equals(Collections.singletonList(real)), "with-file filter excludes reference entries");
        t.ok(Store.sameName(a, new Game("Title (Europe).nds", "DS", "Index"))
                        && !Store.sameName(a, new Game("Title 2.nds", "DS", "Index")),
                "no silent substitution of a sequel");
        // 0.7.0.3 multi-agent audit regression tests
        t.ok(!Store.sameTitleMatch(new Game("Dragon Ball Z: Budokai 3", "PS2", "BlueRoms"),
                        new Game("Dragon Ball Z: Budokai Tenkaichi 3", "PS2", "HexRom"))
                        && !Store.sameTitleMatch(new Game("Pokemon: Ruby Version", "GBA", "BlueRoms"),
                                new Game("Pokemon: Sapphire Version", "GBA", "HexRom"))
                        && Store.sameTitleMatch(new Game("The Legend of Zelda: The Minish Cap", "GBA", "BlueRoms"),
                                new Game("Legend of Zelda, The - The Minish Cap (Europe)", "GBA", "ConsoleROMs")),
                "cross-source title match rejects different subtitles while matching region/article variants");
        Game smw = new Game("Super Mario World", "SNES", "BlueRoms");
        Game smwYoshi = new Game("Super Mario World: Yoshi's Island", "SNES", "BlueRoms");
        t.ok(Library.bestMatch("SNES", "Super Mario World (USA).sfc",
                        Collections.singletonList(smwYoshi)) == null
                        && Library.bestMatch("SNES", "Super Mario World (USA).sfc",
                                Arrays.asList(smwYoshi, smw)) == smw,
                "Library.bestMatch rejects subtitle spinoff mismatch and matches exact game");
        t.ok(Catalog.searchText("Luigi's Mansion").equals("luigis mansion")
                        && Catalog.matchesWords("super mario world gba", new String[] {"mario", "gba"})
                        && !Catalog.matchesWords("super mario world gba", new String[] {"zelda", "gba"}),
                "searchText folds apostrophes cleanly and matchesWords supports multi-word queries");
        t.ok(HexRom.supported("Xbox360") && ConsoleRoms.supported("MegaCD"),
                "HexRom Xbox360 and ConsoleROMs MegaCD use canonical system codes");
        t.ok(OwnedRoms.isRomFile("PS1", "Driver (USA).zip")
                        && !OwnedRoms.isRomFile("PS1", "turnip-v24.3.0-driver.zip")
                        && !OwnedRoms.isRomFile("Switch", "Zelda [UPD].nsp")
                        && !OwnedRoms.isRomFile("Switch", "Zelda [DLC].nsp")
                        && OwnedRoms.isRomFile("PS1", "Romance of the Three Kingdoms.bin")
                        && !OwnedRoms.isRomFile("PS1", "rom0.bin")
                        && !OwnedRoms.isNonGameDir("driver")
                        && OwnedRoms.isNonGameDir("gpu_drivers")
                        && OwnedRoms.isNonGameDir("bios"),
                "OwnedRoms keeps authentic games (Driver, Romance) while filtering drivers, updates, DLC and BIOS");
        t.ok("1234-5678:".equals(android.provider.DocumentsContract.getDocumentId(
                        Files.directory(Uri.parse("content://com.android.externalstorage.documents/tree/1234-5678%3A")))),
                "Files.directory preserves SD-card root volume IDs ending with ':'");
        byte[] romWithLeadingNullsAndMz = new byte[] {0, 0, 0, 0, 'M', 'Z', 0x10, 0x20};
        Files.validate(romWithLeadingNullsAndMz, romWithLeadingNullsAndMz.length, "cart.gb");
        byte[] peHeader = new byte[] {'M', 'Z', 0x90 - 256, 0};
        t.rejected("Files.validate still rejects PE executable header at offset 0",
                () -> Files.validate(peHeader, peHeader.length, "cart.gb"));
        String encUrl = DirectDownloader.encodeRedirectLocation("https://s1.hexrom.com/rom/Game [USA] (Rev 1).zip");
        t.ok(encUrl.contains("%20") && encUrl.contains("%5B") && encUrl.contains("%5D")
                        && new java.net.URI(encUrl).getHost().equals("s1.hexrom.com"),
                "DirectDownloader encodes spaces and brackets in redirect Location headers");
        for (String data :
                new String[] {"{}", "{plan:0}", "{plan:1,is_subscribed:true}", "{plan:3,is_subscribed:true}",
                        "{plan:'2',is_subscribed:true}", "{plan:2,is_subscribed:false}",
                        "{plan:2,is_subscribed:true,premium_expires_at:'yesterday'}",
                        "{plan:2,is_subscribed:true,premium_expires_at:'2020-01-01T00:00:00Z'}"})
            t.ok(!new Box.Plan(new JSONObject(data)).pro(),
                    "Pro not inferred for absent, invalid or inactive plan");
        t.ok(new Box.Plan(new JSONObject(PRO)).pro(), "active plan 2 is Pro");
        Fake inactive = new Fake(result("{plan:3}"));
        t.rejected("no NZB on Standard", () -> new Box(new Net(inactive), FAKE).news(utf(NZB), false));
        t.ok(inactive.urls.size() == 1 && inactive.urls.get(0).startsWith(API + "user/me?"),
                "no POST attempted");
        Fake nt = new Fake(result(PRO), result("{usenetdownload_id:9}"),
                result(READY.replace("id:3,", "id:9,")), result("'https://a.tb-cdn.io/test'"),
                redirect("https://example.net/leak"));
        Box box = new Box(new Net(nt), FAKE);
        t.ok(Catalog.searchText("Pokémon—Puzzel: Deluxe!").equals("pokemon puzzel deluxe")
                        && !Catalog.searchText("パズル").isEmpty(),
                "accent and punctuation tolerant shop search");
        Fake preserved = new Fake(result(PRO), result("{usenetdownload_id:12}"));
        new Box(new Net(preserved), FAKE).news(utf(NZB), true);
        t.ok(preserved.forms.get(1).contains("post_processing\"\r\n\r\n1\r\n"),
                "keeping ZIP asks for repair without extraction");
        Box.Ref ref = box.news(utf(NZB), false);
        t.ok(nt.forms.get(1).contains("post_processing\"\r\n\r\n-1\r\n"),
                "automatic mode requests default extraction and cleanup");
        Box.State state = box.state(ref);
        t.ok(ref.id == 9 && ref.usenet && !ref.web && state.ready && state.files.size() == 1
                        && nt.urls.get(1).equals(API + "usenet/createusenetdownload")
                        && nt.forms.get(1).contains("game.nzb") && nt.forms.get(1).contains(NZB)
                        && nt.urls.get(2).startsWith(API + "usenet/myitem?id=9&files=true&"),
                "official Usenet create, item readiness and files");
        t.rejected("no off-domain redirect via the news route", () -> box.open(ref, state.files.get(0)));
        t.ok(nt.urls.size() == 5
                        && nt.urls.get(3).startsWith(
                                API + "usenet/requestdl?usenet_id=9&file_id=0&zip_link=false&redirect=false")
                        && nt.bearers.get(4) == null && !nt.urls.get(4).contains(FAKE),
                "news ticket uses usenet_id and an anonymous CDN connection");
        for (String nzb : new String[] {"<!DOCTYPE nzb SYSTEM 'https://bad.example/x'><nzb/>",
                     "<nzb><file/></nzb>", "<html>bad</html>", NZB.replace("segment ", "element "),
                     NZB.replace("example@local", "")})
            t.rejected("invalid XML or unsafe NZB", () -> Indexer.checkNzb(utf(nzb)));
        Indexer.checkNzb(utf(NZB));
        Reply intact = bytes("abc");
        intact.expectedSha1 = "a9993e364706816aba3e25717850c26c9cd0d89d";
        Files.copy(intact, 3, new ByteArrayOutputStream(), pcent -> {}, "test.gb");
        t.ok(true, "pinned digest accepts matching test bytes");
        Reply altered = bytes("abd");
        altered.expectedSha1 = intact.expectedSha1;
        t.rejected("pinned digest rejects same-size change",
                () -> Files.copy(altered, 3, new ByteArrayOutputStream(), pcent -> {}, "test.gb"));
        Source news = news();
        String sample = hit("Title", "<guid>doc_123</guid>");
        for (String id : new String[] {"2000", "3010", "5030", "6000", "7020"}) {
            t.ok(Indexer.parse(sample.replace("1010", id), news, "News").isEmpty(),
                    "ignore unrelated result category " + id);
        }
        t.ok(Indexer.parse(sample.replace("1010", "4050"), news, "News").size() == 1,
                "PC game category preserved");
        Fake ns = new Fake(
                xml(hit("Title", "<guid>doc_123</guid><link>https://evil.example/forged.nzb</link>")),
                xml(NZB));
        Game offer = news.fetch(new Net(ns), PASS, "Title").get(0);
        t.ok(offer.system.equals("DS") && offer.indexer.news && offer.bytes == 404 && offer.link.isEmpty(),
                "Newznab category and size; untrusted enclosure ignored");
        t.ok(Arrays.equals(utf(NZB), offer.indexer.descriptor(new Net(ns), news, PASS))
                        && ns.urls.get(1).startsWith(NEWS + "?t=get&id=doc_123&apikey=")
                        && ns.urls.stream().allMatch(u -> u.startsWith(NEWS + "?") && !u.contains(FAKE)),
                "only the configured API gets its own search key");
        t.ok(Indexer.from(news, null, "https://news.example.evil.org/28/api?t=get&id=a") == null
                        && Indexer.from(news, null, "https://news.example/21/api?t=get&id=a") == null
                        && Indexer.from(news, "../etc", null) == null,
                "no cross-host, sibling index or path-as-id");
        Fake redirected = new Fake(redirect("https://evil.example"));
        t.rejected("no indexer redirect", () -> offer.indexer.descriptor(new Net(redirected), news, PASS));
        t.ok(redirected.urls.size() == 1, "no second NZB host");
        t.rejected("reflected indexer credential never uploaded",
                ()
                        -> offer.indexer.descriptor(
                                new Net(new Fake(xml(NZB.replace("example@local", PASS)))), news, PASS));
        t.rejected("Newznab rejects arbitrary entities",
                () -> Indexer.parse("<!DOCTYPE x><rss/>", news, "Test"));
        t.ok(Indexer.parse(hit("A", "<link>https://bad.example/game.zip</link>"), news, "Test").isEmpty(),
                "ordinary game link never treated as descriptor");
        t.ok(Indexer.from(
                     news, null, "https://news.example/28/download?apikey=other&link=AbCDeF123&file=Test.nzb")
                        != null,
                "Prowlarr path supported");
        Source tor = new Source(new JSONObject()
                        .put("type", "torznab")
                        .put("name", "Torrent")
                        .put("url", "https://t.example/api"));
        Game torGame = Indexer.parse(hit("Title", "<guid>t_12</guid>"), tor, "Test").get(0);
        t.ok(!torGame.indexer.news
                        && torGame.indexer
                                        .descriptor(
                                                new Net(new Fake(bytes("d4:infod4:name1:xee"))), tor, PASS)
                                        .length
                                > 0,
                "Torznab supports a constrained torrent descriptor");
        t.rejected("binary game cannot be an index descriptor",
                () -> torGame.indexer.descriptor(new Net(new Fake(bytes("ROMDATA"))), tor, PASS));
        t.rejected("metadata cannot switch indexers", () -> offer.indexer.descriptor(new Net(ns), tor, PASS));
        t.rejected(
                "DAT thumbnail may not specify binary path", () -> Media.validate(ds.thumbnail("../wrong")));
    }
    void online(Context c) throws Exception {
        Guide ds = Guide.all.get("DS");
        List<Game> games = ds.refresh(c, new Net(Net.HTTPS));
        t.ok(games.size() > 6000 && games.size() == ds.local(c).size(),
                "live Nintendo DS DAT and local list agree");
        List<Group> rows = Catalog.filter(Collections.singleton(games), "", "DS", Collections.emptySet());
        t.ok(rows.size() > 4000 && rows.size() < games.size() && rows.stream().noneMatch(Group::available),
                "real regional editions grouped, no download claim for a DAT");
        Group result =
                Main.rank(Catalog.filter(Collections.singleton(games), "Mario", "DS", Collections.emptySet()),
                            "Mario")
                        .get(0);
        t.ok(result.first().title.startsWith("Mario ") && result.first().system.equals("DS"),
                "live search for Mario on DS ranks a full word above substrings");
        t.log.append("\nINFO DS editions ").append(games.size()).append(" title groups ").append(rows.size());
        Game book = games.stream()
                            .filter(g -> g.edition.equals("100 Classic Book Collection (Europe)"))
                            .findFirst()
                            .get();
        try (Reply cover = Net.HTTPS.send(Media.validate(ds.thumbnail(book.edition)), null, null, null)) {
            t.ok(Media.decode(cover).getHeight() > 50 && book.bytes > 0 && !book.sha1.isEmpty(),
                    "live label-specific box art and identification hashes");
        }
    }
    void back(Main m) {
        t.runOnMainSync(() -> t.press(m, 97));
        t.waitForIdleSync();
    }
    void navigation(Main m) throws Exception {
        t.runOnMainSync(() -> {
            String filter = m.filter, query = m.query;
            try {
                m.query = "Delve";
                m.filter = "Alles";
                t.ok(m.searchScope().equals("Delve"), "store search reaches BlueRoms");
                m.query = "";
                t.ok(m.searchScope().isEmpty(), "leaving search restores the full browsing query");
            } finally {
                m.filter = filter;
                m.query = query;
            }
        });
        t.runOnMainSync(m::settings);
        t.awaitUi(() -> t.visibleRow(m, 0), "settings focused");
        t.tapChoice(m, 2);
        t.awaitUi(() -> Platforms.STORAGE.equals(m.currentTitle), "storage preferences");
        t.ok(m.nav.trail(m.nav.page, true).equals("Winkel   ›   Instellingen   ›   ROM-mappen"),
                "stable three-level breadcrumbs");
        boolean old = m.prefs.getBoolean("unzip", true), had = m.prefs.contains("unzip");
        try {
            t.tapChoice(m, 2);
            t.awaitUi(()
                              -> m.prefs.getBoolean("unzip", true) != old && t.visibleRow(m, 2),
                    "toggle extraction");
            t.ok(Platforms.STORAGE.equals(m.currentTitle), "global ZIP switch keeps row and location");
        } finally {
            if (had)
                m.prefs.edit().putBoolean("unzip", old).commit();
            else
                m.prefs.edit().remove("unzip").commit();
        }
        back(m);
        t.awaitUi(() -> m.currentTitle.equals("Instellingen") && t.visibleRow(m, 2), "return to storage row");
        back(m);
        t.awaitUi(() -> m.current == null, "close settings");
        Game one = new Game("Example", "GB", "ConsoleROMs");
        Game two = new Game("Example", "GB", "ConsoleROMs");
        one.file = "Example-a.zip";
        two.file = "Example-b.zip";
        one.link = "https://downloads.consoleroms.com/roms/Example-a.zip";
        two.link = "https://downloads.consoleroms.com/roms/Example-b.zip";
        Group versions = group(one);
        versions.choices.add(two);
        Store store = new Store(m, versions);
        store.sourceSearched = true;
        t.runOnMainSync(store::open);
        t.awaitUi(() -> store.visible() && t.visibleRow(m, 0), "store page");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && t.visibleRow(m, 0), "other files picker");
        t.ok(m.nav.page.label.equals("Andere bestanden") && m.nav.page.parent.label.equals("Spel"),
                "Andere bestanden chooser is a child page");
        back(m);
        t.awaitUi(() -> store.visible() && t.visibleRow(m, 1), "restore Andere bestanden row");
        t.ok(store.selected == one && m.job == null, "back does not start download of first file");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && t.visibleRow(m, 0), "reopen Andere bestanden");
        Main.Job hold = m.new Job();
        hold.title = "Hold";
        hold.system = "GB";
        hold.key = "GB hold";
        hold.status = "Downloaden 50 %";
        try {
            t.runOnMainSync(() -> m.job = hold);
            t.tapChoice(m, 1);
            t.awaitUi(() -> store.visible() && store.selected == two, "picked second file starts download");
            t.ok(two.gekozen && m.queueIndex(one.key()) >= 0 && store.fileLine().startsWith(two.file),
                    "picking a file in Andere bestanden pins it and immediately queues/starts download");
        } finally {
            t.runOnMainSync(() -> {
                DownloadQueue.clear(m);
                m.job = null;
            });
        }
        back(m);
        t.awaitUi(() -> m.current == null, "close example game");
        // Partial-failure retry in Store.openOtherFiles(): failed source does not lock sourceSearched and retries cleanly
        Net prevNet = m.net;
        List<Source> prevSources = new ArrayList<>(m.sources);
        Source crSrc = ConsoleRoms.source();
        Source rsSrc = Retrostic.source();
        boolean hadCr = m.prefs.contains("on." + crSrc.id), oldCr = m.prefs.getBoolean("on." + crSrc.id, true);
        boolean hadRs = m.prefs.contains("on." + rsSrc.id), oldRs = m.prefs.getBoolean("on." + rsSrc.id, true);
        try {
            final boolean[] failSecond = {true};
            Game baseG = new BlueRoms.Offer("Partial Retry Game", "GBA", BlueRomsChecks.GBA_TOKEN,
                    "gba/partial", "", "", "9.0", 4096).game();
            Store retryStore = new Store(m, group(baseG));
            t.runOnMainSync(() -> {
                m.sources.clear();
                m.sources.add(crSrc);
                m.sources.add(rsSrc);
                m.prefs.edit().putBoolean("on." + crSrc.id, true).putBoolean("on." + rsSrc.id, true).commit();
                m.net = new Net((url, key, type, body) -> {
                    if (failSecond[0] && url.toString().contains("retrostic"))
                        throw new IOException("simulated timeout");
                    return new Reply(200, null, "text/html; charset=utf-8", -1,
                            new ByteArrayInputStream(utf("<html><body></body></html>")));
                });
                retryStore.open();
            });
            t.awaitUi(() -> retryStore.visible(), "open partial retry store");
            t.runOnMainSync(retryStore::openOtherFiles);
            t.awaitUi(() -> "Andere bestanden".equals(m.currentTitle) && retryStore.otherFailedCount == 1,
                    "partial failure records failed count without locking out retry");
            t.ok(!retryStore.sourceSearched && retryStore.searchedTypes.contains(ConsoleRoms.TYPE)
                            && !retryStore.searchedTypes.contains(Retrostic.TYPE),
                    "openOtherFiles caches succeeded source and keeps failed source eligible for retry");
            failSecond[0] = false;
            back(m);
            t.awaitUi(() -> retryStore.visible(), "return from partial Andere bestanden");
            t.runOnMainSync(retryStore::openOtherFiles);
            t.awaitUi(() -> "Andere bestanden".equals(m.currentTitle)
                            && retryStore.sourceSearched && retryStore.otherFailedCount == 0,
                    "reopening Andere bestanden retries only the previously failed source and completes");
            t.ok(retryStore.searchedTypes.contains(Retrostic.TYPE),
                    "retried source recorded after clean completion");
            back(m);
            t.awaitUi(() -> retryStore.visible(), "back to retry store");
            back(m);
            t.awaitUi(() -> m.current == null, "close partial retry store");
        } finally {
            t.runOnMainSync(() -> {
                while (m.current != null && m.current.isShowing())
                    m.current.dismiss();
                m.net = prevNet;
                m.sources.clear();
                m.sources.addAll(prevSources);
                SharedPreferences.Editor ed = m.prefs.edit();
                if (hadCr) ed.putBoolean("on." + crSrc.id, oldCr); else ed.remove("on." + crSrc.id);
                if (hadRs) ed.putBoolean("on." + rsSrc.id, oldRs); else ed.remove("on." + rsSrc.id);
                ed.commit();
            });
        }
    }
    void missing(Main m, Box.Plan pro) throws Exception {
        Source blue = BlueRoms.source();
        Fake empty = new Fake(new Reply(200, null, "text/html; charset=utf-8", -1,
                new ByteArrayInputStream(utf("<html><body></body></html>"))));
        Game g = new Game("Proefspel", "DS", "BlueRoms");
        List<Source> oldSources = new ArrayList<>(m.sources);
        try {
            t.runOnMainSync(() -> {
                m.sources.clear();
                m.links.account(pro);
                m.net = new Net(empty);
                m.sources.add(blue);
                new Store(m, group(g)).open();
            });
            t.awaitUi(() -> m.store.visible() && m.store.nothingFound() && t.visibleRow(m, 0),
                    "no file after BlueRoms lookup");
            t.ok(m.store.button().equals("Alleen info")
                            && m.store.message().contains("BlueRoms") && empty.urls.size() == 1,
                    "empty lookup shows clean BlueRoms info without legacy source clutter");
            t.tapChoice(m, 0);
            t.awaitUi(() -> GameInfo.TITLE.equals(m.currentTitle),
                    "opens game details cleanly");
            back(m);
            t.awaitUi(() -> m.store.visible(), "return from details to game");
            t.ok(empty.urls.size() == 1 && m.job == null, "back to game without submitting anything");
            back(m);
            t.awaitUi(() -> m.current == null, "return to grid");
            Box.Plan normal = new Box.Plan(new JSONObject("{plan:3,is_subscribed:true}"));
            Fake check = new Fake(result("[]"), result("[{id:1,active:true}]"), result("[]"));
            Game magnet = new Game("Voorbeeld", "DS", "BlueRoms");
            magnet.candidate(MAG);
            t.runOnMainSync(() -> {
                m.links.account(normal);
                m.net = new Net(check);
                new Store(m, group(magnet)).open();
            });
            t.awaitUi(() -> m.store.visible() && m.store.labels.get(0).contains("Eerst ophalen"),
                    "cache status in active detail view");
            t.ok(m.job == null && check.urls.get(0).contains("torrents/checkcached")
                            && m.store.cache.contains("4/5 slots vrij")
                            && check.urls.stream().noneMatch(u -> u.contains("create")),
                    "cache miss shows live TorBox slot count (4/5) without triggering an order");
            back(m);
            t.awaitUi(() -> m.current == null, "close cache result");
        } finally {
            t.runOnMainSync(() -> {
                m.sources.clear();
                m.sources.addAll(oldSources);
                m.links.reset();
            });
        }
    }
    void auto(Context c, Main m, Uri tree) throws Exception {
        SharedPreferences prefs = Transfer.prefs(c);
        String root = prefs.getString("map.Hoofdmap", null);
        boolean first = "yes".equals(t.opts.getString("first"));
        Map<String, ?> before = prefs.getAll();
        boolean hadFollow = prefs.contains("followRoot"), oldFollow = prefs.getBoolean("followRoot", true);
        List<Source> oldSources = new ArrayList<>(m.sources);
        String name = "Proefspel-" + UUID.randomUUID().toString().substring(0, 6);
        Source source = news();
        Game g = Guide.all.get("DS").entry(name + " (Europe)", "Europe");
        Box.Plan pro = new Box.Plan(new JSONObject(PRO));
        g.picture = "";
        byte[] zip = Advanced.zip("game/" + name + ".nds", "PLAY", "readme.txt", "ignored");
        String state = "{id:42,progress:1,download_present:true,download_finished:true,files:[{id:7,name:'"
                + name + ".zip',size:" + zip.length + "}]}";
        Store exact = new Store(m, group(g));
        Game unknown = new Game(name, "DS", "Test");
        t.ok(!exact.automatic(unknown) && exact.exact(unknown), "unconfirmed region needs a choice");
        Game region = new Game(name + " (Europe)", "DS", "Test");
        t.ok(exact.automatic(region) && exact.identified(region) == g, "verified system and edition");
        Game other = new Game(name + " (USA)", "DS", "Test");
        t.ok(!exact.automatic(other), "do not substitute other releases");
        Fake news = new Fake(xml(hit(g.edition, "<guid>demo001</guid>")), xml(NZB), result(PRO),
                result("{usenetdownload_id:42}"), result(state), result("'https://a.tb-cdn.io/test'"),
                redirect("https://b.tb-cdn.to/file"), Advanced.data(zip));
        Uri saved = buildDocumentUriUsingTree(tree, Files.parentId(tree) + "/nds/" + name + ".nds");
        Uri nds = buildDocumentUriUsingTree(tree, Files.parentId(tree) + "/nds");
        boolean delete = false;
        if (prefs.contains("map.DS") || m.vault.has(source.id)
                || !Checks.FAKE.equals(m.vault.get(Vault.ACCOUNT)))
            throw new AssertionError("isolated emulator profile required");
        try {
            Files.checkDestinationName(c.getContentResolver(), tree, "nds");
            delete = true;
        } catch (Exception existing) {
            // A present folder is never deleted by these tests.
        }
        try {
            prefs.edit().putString("map.Hoofdmap", tree.toString()).putBoolean("followRoot", false).commit();
            missing(m, pro);
            m.vault.put(source.id, PASS);
            t.runOnMainSync(() -> {
                m.sources.clear();
                m.links.account(pro);
                m.net = new Net(news);
                m.sources.add(source);
                m.links.menu();
            });
            t.waitForIdleSync();
            t.ok(m.current.getListView().getAdapter().isEnabled(3), "Pro enables the news integration");
            back(m);
            t.awaitUi(() -> m.current == null, "close connections");
            t.runOnMainSync(() -> new Store(m, group(g)).open());
            t.awaitUi(() -> m.store.visible() && m.store.pending == 0, "live page with automatic search");
            t.ok(m.store.selected != null && m.store.selected.indexer.news
                            && m.store.button().equals("Download") && news.urls.size() == 1
                            && news.urls.get(0).startsWith(NEWS + "?t=search"),
                    "open title performs only a scoped index lookup");
            if (first) {
                if (!Checks.emulator()
                        || !Files.parentId(tree).equals("primary:Documents/DuoDeckTest"))
                    throw new AssertionError("only the disposable emulator tree");
                if (delete) RomRoot.createChild(c.getContentResolver(), tree, "nds");
                prefs.edit().remove(RomRoot.ROOT_KEY).remove(FolderMatch.KEY).commit();
            }
            t.tapChoice(m, 0);
            if (first) {
                t.awaitUi(() -> RomSetup.MENU.equals(m.currentTitle)
                        && m.current != null && m.current.getListView().getCount() == 2, "first download asks for setup once");
                t.ok(news.urls.size() == 1 && m.job == null, "no download request before folder selection");
                // Deliver a previously granted emulator tree through the Android framework.
                // The system picker UI itself is tested separately by real taps.
                android.app.Instrumentation.ActivityMonitor picker = t.addMonitor(
                        new IntentFilter(Intent.ACTION_OPEN_DOCUMENT_TREE),
                        new android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_OK,
                                new Intent().setData(tree)), true);
                try {
                    t.tapChoice(m, 0);
                    t.awaitUi(() -> picker.getHits() == 1 && prefs.contains(RomRoot.ROOT_KEY),
                            "Android picker delivered one grant and the app resumed the pending choice");
                    t.ok(news.urls.size() >= 1 && picker.getHits() == 1, "no repeated setup on the same download");
                } finally {
                    t.removeMonitor(picker);
                }
            }
            t.awaitUi(()
                              -> m.job == null && prefs.contains("local:" + g.key()),
                    "one tap NZB to extracted SAF");
            t.ok(m.store.visible() && m.store.button().equals("Download gelukt!")
                            && Spelblad.stand(m).kop.equals("Download gelukt!"),
                    "same detail page goes from Download to Download gelukt!");
            t.ok(news.urls.size() == 8 && news.urls.get(1).startsWith(NEWS + "?t=get&id=demo001")
                            && news.urls.get(3).endsWith("usenet/createusenetdownload")
                            && news.forms.get(3).contains(NZB) && !news.forms.get(3).contains(PASS)
                            && news.urls.get(5).contains("usenet_id=42&file_id=7")
                            && news.urls.get(7).equals("https://b.tb-cdn.to/file")
                            && news.bearers.get(7) == null,
                    "one POST, selected Usenet file, ticket and anonymous verified CDN only");
            t.ok(!news.urls.get(0).contains(FAKE) && !news.urls.get(1).contains(FAKE)
                            && news.bearers.get(0) == null && news.bearers.get(1) == null,
                    "no account key crosses to the NZB index");
            try (InputStream in = c.getContentResolver().openInputStream(saved)) {
                t.ok(Arrays.equals(read(in, 30), utf("PLAY")) && Systems.path(prefs, "DS").endsWith(" › nds"),
                        "unpacked to the exact ES-DE nds directory and read back");
            }
            Files.checkDestinationName(c.getContentResolver(), nds, name + ".zip");
            t.ok(Transfer.local(c).contains(g.key()), "no archive left and local state verified");
            t.ok(m.store.destination().endsWith(" › nds") && m.store.fileLine().startsWith(name + ".nds")
                            && Sheets.symbol(m.store.button()).equals("check"),
                    "receipt shows actual extracted filename and saved confirmation");
            if ("yes".equals(t.opts.getString("pauseReceipt"))) {
                android.os.Bundle stage = new android.os.Bundle();
                stage.putString("step", "receipt");
                t.sendStatus(2, stage);
                android.os.SystemClock.sleep(18000);
            }
            prefs.edit().remove("map.Hoofdmap").commit();
            Store reopened = new Store(m, group(g));
            t.ok(reopened.message().contains(" › nds") && reopened.message().contains(name + ".nds"),
                    "saved path is independent of later folder settings");
            prefs.edit().putString("map.Hoofdmap", tree.toString()).commit();
            back(m);
            t.awaitUi(() -> m.current == null, "back after completed job");
            t.runOnMainSync(() -> new Store(m, group(g)).open());
            t.awaitUi(() -> m.store.visible(), "opened again after the download");
            t.ok(m.store.button().equals(Store.IN_BIEB) && Spelblad.stand(m).kop.equals(Store.IN_BIEB),
                    "leaving the page and coming back says that the game is in the Bibliotheek");
            // the scan that follows a download may still be on its way: the list then looks for the file itself
            Net bezig = m.net;
            t.runOnMainSync(() -> {
                // the list looks for posters in the background
                m.net = new Net((u, key, type, body) -> {
                    throw new java.io.IOException("offline");
                });
                m.owned = Collections.emptyMap();
                m.store.primary();
                Library.Row eerste = m.libraryMgr.rows.isEmpty() ? null : m.libraryMgr.rows.get(0);
                t.ok(m.libraryMgr.visible() && eerste != null && "scanning".equals(eerste.actionId),
                        "a game that is not in the list yet is looked for before anything else");
            });
            t.awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible() && m.option < m.libraryMgr.rows.size()
                    && m.libraryMgr.rows.get(m.option).item != null, "the new game appears by itself");
            t.runOnMainSync(() -> {
                Library.Row r = m.libraryMgr.rows.get(m.option);
                t.ok(!r.child && m.libraryMgr.expandedId == null && r.item.rom.name.equals(name + ".nds"),
                        "the Bibliotheek opens at the file that was just saved");
            });
            t.awaitUi(() -> m.libraryMgr != null && !m.libraryMgr.scanning, "the round along all folders is done");
            t.runOnMainSync(() -> {
                Library.Row r = m.libraryMgr.rows.get(m.option);
                t.ok(r.item != null && r.item.rom.name.equals(name + ".nds") && !"scanning".equals(m.libraryMgr.rows.get(0).actionId),
                        "the full scan leaves him at his game and takes the message away");
            });
            back(m);
            t.awaitUi(() -> m.store != null && m.store.visible(), "B from the Bibliotheek is the page of the game");
            t.runOnMainSync(() -> m.net = bezig);
            t.runOnMainSync(() -> {
                m.store.gelukt("iets anders");
                boolean ander = m.store.gelukt;
                m.store.gelukt(g.key());
                t.ok(!ander && m.store.gelukt, "only the download of this very game is good news here");
                m.store.infoDetails();
            });
            t.awaitUi(() -> !m.store.visible(), "game information over the page");
            back(m);
            t.awaitUi(() -> m.store.visible(), "back on the page of the game");
            t.ok(Spelblad.stand(m).kop.equals(Store.IN_BIEB), "the good news is over after a look at another page");
            back(m);
            t.awaitUi(() -> m.current == null, "back after a second look");
            Main.Job check = m.new Job(g);
            check.automatic = true;
            check.ready = new Box.State(new JSONObject(state));
            check.expected = "other.zip";
            t.ok(check.match() == null, "mismatched file cannot start automatically");
            check.expected = name + ".zip";
            check.expectedBytes = zip.length + 1;
            t.ok(check.match() == null, "mismatched size cannot start automatically");
            check.ready = new Box.State(new JSONObject(
                    state.replace("}]", "},{id:8,name:'" + name + ".zip',size:" + zip.length + "}]")));
            check.expectedBytes = zip.length;
            t.ok(check.match() == null, "duplicate filename needs a file choice");
            check.expected = "";
            t.ok(check.match() == null, "never auto-pick a multi-file torrent or news task");
            runDirect(c, m, tree);
        } finally {
            t.runOnMainSync(() -> {
                if (m.current != null)
                    m.current.dismiss();
                if (m.job != null)
                    m.job.clear();
                m.sources.clear();
                m.sources.addAll(oldSources);
                m.links.reset();
                m.vault.remove(source.id);
            });
            try {
                deleteDocument(c.getContentResolver(), saved);
            } catch (Exception ignored) {
            }
            if (delete && Files.parentId(nds).endsWith("/DuoDeckTest/nds")) {
                try (android.database.Cursor contents = c.getContentResolver().query(
                             buildChildDocumentsUriUsingTree(tree, Files.parentId(nds)),
                             new String[] {"document_id"}, null, null, null)) {
                    if (contents != null && !contents.moveToFirst())
                        deleteDocument(c.getContentResolver(), nds);
                } catch (Exception ignored) {
                }
            }
            SharedPreferences.Editor ed = prefs.edit()
                    .putString("map.Hoofdmap", root)
                    .remove("local:" + g.key())
                    .remove("child.DS");
            if (first) {
                Set<String> keys = new HashSet<>(Arrays.asList(FolderMatch.KEY, FolderMatch.PENDING, FolderMatch.CONFLICTS));
                for (String code : Systems.all) keys.add("child." + code);
                for (String key : keys) {
                    Object value = before.get(key);
                    if (value instanceof Integer) ed.putInt(key, (Integer) value);
                    else if (value instanceof String) ed.putString(key, (String) value);
                    else if (value instanceof Set<?>) {
                        Set<String> values = new HashSet<>();
                        for (Object item : (Set<?>) value) values.add((String) item);
                        ed.putStringSet(key, values);
                    } else ed.remove(key);
                }
            }
            if (hadFollow)
                ed.putBoolean("followRoot", oldFollow);
            else
                ed.remove("followRoot");
            ed.commit();
        }
    }
    void runDirect(Context c, Main m, Uri tree) throws Exception {
        Game g = new Game("Direct" + UUID.randomUUID().toString().substring(0, 8), "GB", "Test");
        g.file = g.title + ".gb";
        g.bytes = 4;
        g.link = "https://example.org/" + g.file;
        Fake api = new Fake(result("{webdownload_id:3}"), result(READY.replace("test.gb", g.file)),
                result("'https://cdn.tb-cdn.sh/result'"), bytes("GAME"));
        Uri file = buildDocumentUriUsingTree(tree, Files.parentId(tree) + "/" + g.file);
        try {
            t.runOnMainSync(() -> {
                m.net = new Net(api);
                new Store(m, group(g)).open();
            });
            t.awaitUi(() -> m.store.visible() && t.visibleRow(m, 0), "direct download selected");
            t.ok(api.urls.isEmpty(), "no network request for a file before pressing Download");
            t.tapChoice(m, 0);
            t.awaitUi(() -> m.job == null && m.local.contains(g.key()), "single tap direct save");
            try (InputStream in = c.getContentResolver().openInputStream(file)) {
                t.ok(Arrays.equals(utf("GAME"), read(in, 8)) && api.urls.size() == 4
                                && api.urls.get(0).endsWith("createwebdownload")
                                && api.urls.stream().noneMatch(s -> s.contains("example.org")),
                        "one tap to uncompressed GB override, source never contacted");
            }
        } finally {
            try {
                deleteDocument(c.getContentResolver(), file);
            } catch (Exception ignored) {
            }
            Transfer.prefs(c).edit().remove("local:" + g.key()).commit();
        }
    }
}
