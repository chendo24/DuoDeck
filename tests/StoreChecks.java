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
    void contracts(Context c) throws Exception {
        t.ok(Guide.all.size() == 85 && Systems.entries.size() >= 113, "system and DAT catalogues loaded");
        t.ok("nds".equals(Systems.folder("DS")) && "n3ds".equals(Systems.folder("3DS"))
                        && "psx".equals(Systems.folder("PS1")) && "megadrive".equals(Systems.folder("MD"))
                        && "gc".equals(Systems.folder("GC")) && "DS".equals(Systems.canonical("NDS")),
                "canonical ES-DE folders and aliases");
        t.ok(Systems.entries.values().stream().filter(s -> !s.dirs.isEmpty()).count() == 101,
                "101 platforms mapped to the supported directory template");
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
                        && a.bytes == 400 && a.crc32.equals("DEADBEEF") && Scraper.hasHash(a)
                        && !a.available(),
                "DAT identity, edition, checksums and region are metadata only");
        t.ok(!a.key().equals(new Game(a.title, a.system, "Other").key()),
                "same name never inherits a reference hash");
        t.rejected("truncated DAT", () -> ds.parse(utf(raw.substring(0, raw.length() - 2))));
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
        Scraper.Match x = new Scraper.Match(), y = new Scraper.Match();
        x.id = 1;
        y.id = 2;
        x.title = y.title = a.title;
        t.ok(Scraper.exact(Collections.singletonList(x), a) == null,
                "a known hash cannot fall back to a name");
        x.verified = true;
        t.ok(Scraper.exact(Collections.singletonList(x), a) == x, "one verified file can be linked");
        Game flat = new Game("Title", "DS", "Test");
        t.ok(Scraper.exact(Arrays.asList(x, y), flat) == null
                        && Scraper.exact(Collections.singletonList(y), flat) == y,
                "only a unique exact name, never ambiguous");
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
        String root = "https://search.example/prowlarr";
        String inventory =
                "[{\"id\":1,\"name\":\"Open\",\"enable\":true,\"protocol\":\"torrent\",\"fields\":["
                + "{\"name\":\"hidden\",\"value\":\"ignore-me\"}]},{\"id\":2,\"name\":\"Feed\",\"enable\":"
                + "true,"
                + "\"protocol\":\"usenet\"},{\"id\":4,\"name\":\"Other\",\"protocol\":\"usenet\",\"enable\":"
                + "false},"
                + "{\"id\":5,\"protocol\":\"torrent\",\"enable\":true,\"supportsSearch\":false}]";
        Fake host = new Fake(json(inventory));
        List<Source> linked = Prowlarr.discover(new Net(host), root + "/", PASS);
        t.ok(host.urls.size() == 1 && host.urls.get(0).equals(root + "/api/v1/indexer")
                        && host.bearers.get(0).equals(PASS) && linked.size() == 2
                        && linked.get(0).type.equals("torznab") && linked.get(1).type.equals("newznab")
                        && linked.get(1).url.equals(root + "/2/api")
                        && !linked.get(0).data.toString().contains("hidden"),
                "read only enabled searchable Prowlarr endpoints");
        for (String invalid : new String[] {"http://indexer.example", "https://u@search.example",
                     "https://indexer.example?a=x", "https://api.torbox.app", "https://cdn.tb-cdn.io",
                     "https://indexer.example/../root"})
            t.rejected("unknown or insecure Prowlarr base", () -> Prowlarr.base(invalid));
        t.rejected("no Prowlarr key to redirect",
                () -> Prowlarr.discover(new Net(new Fake(redirect("https://bad.example"))), root, PASS));
        Reply intact = bytes("abc");
        intact.expectedSha1 = "a9993e364706816aba3e25717850c26c9cd0d89d";
        Files.copy(intact, 3, new ByteArrayOutputStream(), pcent -> {}, "test.gb");
        t.ok(true, "pinned maker digest accepts matching test bytes");
        Reply altered = bytes("abd");
        altered.expectedSha1 = intact.expectedSha1;
        t.rejected("pinned maker digest rejects same-size change",
                () -> Files.copy(altered, 3, new ByteArrayOutputStream(), pcent -> {}, "test.gb"));
        String html = "<!doctype html><a href='Demo%20(Europe).nes'>Demo</a><a href=\"Other.zip\">Other</a>"
                + "<a href='Demo%20(Europe).nes'>Repeated</a><a href='other.gb'>wrong system</a>"
                + "<a href='../up.nes'>Outside</a><a href='/other/file.nes'>Elsewhere</a>"
                + "<a href='//other.example/target.nes'>External</a><a href='javascript:alert(1)'>No</a>"
                + "<a href='nested%2ffile.zip'>Hidden directory</a><a "
                + "href='x.nes?token=forbidden'>Private</a>";
        Fake listing = new Fake(
                new Reply(200, null, "text/html", html.length(), new ByteArrayInputStream(utf(html))));
        Source web = WebFolder.source("https://homebrew.example/nes/", "NES");
        List<Game> page = web.fetch(new Net(listing), null, "");
        t.ok(page.size() == 2 && page.get(0).region.equals("Europe") && page.get(0).title.equals("Demo")
                        && page.get(1).file.equals("Other.zip")
                        && listing.urls.equals(Collections.singletonList(web.url))
                        && listing.bearers.get(0) == null,
                "scan one public page without contacting any game link");
        for (String invalid : new String[] {"https://site.test/a.nes", "https://site.test/a.nes/",
                     "https://site.test/archive.zip?x=/", "https://site.test/a%2fb/",
                     "https://api.torbox.app/", "https://a.tb-cdn.io/"})
            t.rejected("not an allowed public web directory", () -> WebFolder.folder(invalid));
        t.rejected("scanner refuses arbitrary redirect",
                () -> web.fetch(new Net(new Fake(redirect("https://bad.example/"))), null, ""));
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
        t.ok(Makers.reviewed.size() == 50
                        && Makers.reviewed.values().stream().filter(g -> g.file.endsWith(".zip")).count()
                                == 13,
                "50 reviewed maker files, 13 ZIPs");
        t.rejected("unknown maker thumbnail", () -> Media.validate(Makers.ART + "other"));
        t.rejected("maker metadata permission lost",
                ()
                        -> Makers.reviewed.get("NES-Cheman")
                                .verify(new Net(new Fake(json("{metadata:{creator:'other'}}")))));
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
            t.ok(Media.decode(cover).getHeight() > 50 && Scraper.hasHash(book),
                    "live label-specific box art and identification hashes");
        }
        Net net = new Net(Net.HTTPS);
        List<Game> html = WebFolder.source(WebFolder.NES, "NES").fetch(net, null, "");
        t.ok(html.size() > 10 && html.stream().anyMatch(g -> g.title.equals("Super Tilt Bro"))
                        && html.stream().allMatch(
                                g -> g.link.startsWith(WebFolder.NES) && Systems.fits("NES", g.file)),
                "live Libretro HTML NES listing, same directory candidates only");
        t.log.append("\nINFO Libretro NES files ").append(html.size());
        List<Game> makers = Makers.fetch(net);
        t.ok(makers.size() == 50 && makers.stream().map(g -> g.system).distinct().count() == 5
                        && makers.stream().allMatch(
                                g -> g.available() && g.archive != null && g.link.startsWith(Makers.LINK)),
                "live Creative Commons maker search, five systems and 50 reviewed candidates");
        for (String id : new String[] {"NES-Cheman", "NES-SgtHelmetTrainingDay", "C64-UwolQuest"}) {
            Makers maker = Makers.reviewed.get(id);
            maker.verify(net);
            t.ok(true, "live creator, permission, exact asset, size and digest: " + id);
        }
        try (Reply picture = Net.HTTPS.send(Media.validate(Makers.ART + "NES-Cheman"), null, null, null)) {
            t.ok(Media.decode(picture).getWidth() > 32, "live licensed maker preview");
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
                m.filter = "DS";
                t.ok(m.searchScope().isEmpty(), "restored console search stays local before list is loaded");
                m.filter = "Alles";
                t.ok(m.searchScope().equals("Delve"), "store search reaches configured sources");
                m.query = "";
                t.ok(m.searchScope().isEmpty(), "leaving search restores the full browsing query");
            } finally {
                m.filter = filter;
                m.query = query;
            }
        });
        t.runOnMainSync(m::settings);
        t.awaitUi(() -> t.visibleRow(m, 0), "settings focused");
        t.tapChoice(m, 0);
        t.awaitUi(() -> "Integraties".equals(m.currentTitle) && t.visibleRow(m, 0), "integrations");
        t.ok(m.nav.trail(m.nav.page, true).equals("Winkel   ›   Instellingen   ›   Integraties"),
                "stable three-level breadcrumbs");
        t.ok(!m.current.getListView().getAdapter().isEnabled(3), "news disabled with no Pro verification");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.currentTitle.equals("ScreenScraper"), "open ScreenScraper settings");
        back(m);
        t.awaitUi(
                () -> m.currentTitle.equals("Integraties") && t.visibleRow(m, 1), "restore integrations row");
        t.ok(true, "back restores selected settings item");
        back(m);
        t.awaitUi(() -> m.currentTitle.equals("Instellingen") && t.visibleRow(m, 0), "return to settings");
        t.tapChoice(m, 2);
        t.awaitUi(() -> m.currentTitle.startsWith("Opslag"), "storage preferences");
        boolean old = m.prefs.getBoolean("unzip", true), had = m.prefs.contains("unzip");
        try {
            t.tapChoice(m, 1);
            t.awaitUi(()
                              -> m.prefs.getBoolean("unzip", true) != old && t.visibleRow(m, 1),
                    "toggle extraction");
            t.ok(m.currentTitle.startsWith("Opslag"), "global ZIP switch keeps row and location");
        } finally {
            if (had)
                m.prefs.edit().putBoolean("unzip", old).apply();
            else
                m.prefs.edit().remove("unzip").apply();
        }
        back(m);
        t.awaitUi(() -> m.currentTitle.equals("Instellingen") && t.visibleRow(m, 2), "return to storage row");
        back(m);
        t.awaitUi(() -> m.current == null, "close settings");
        Game one = new Game("Example", "DS", "Demo");
        Game two = new Game("Example", "DS", "Demo");
        one.file = "Example-a.nds";
        two.file = "Example-b.nds";
        one.link = "https://example.test/Example-a.nds";
        two.link = "https://example.test/Example-b.nds";
        Group versions = group(one);
        versions.choices.add(two);
        Store store = new Store(m, versions);
        t.runOnMainSync(store::open);
        t.awaitUi(() -> store.visible() && t.visibleRow(m, 0), "store page");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && t.visibleRow(m, 0), "versions");
        t.ok(m.nav.page.label.equals("Kies bestand") && m.nav.page.parent.label.equals("Spel"),
                "file chooser is a child page");
        back(m);
        t.awaitUi(() -> store.visible() && t.visibleRow(m, 1), "restore version picker row");
        t.ok(store.selected == one && m.job == null, "back does not confirm the first version");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && t.visibleRow(m, 0), "reopen versions");
        t.tapChoice(m, 1);
        t.awaitUi(() -> store.visible() && store.selected == two, "selected second version");
        t.ok(m.job == null && store.fileLine().startsWith(two.file),
                "file selection updates page, no download until Download");
        back(m);
        t.awaitUi(() -> m.current == null, "close example game");
    }
    void missing(Main m, Box.Plan pro) throws Exception {
        Source src = new Source(new JSONObject()
                                        .put("name", "Testbron")
                                        .put("type", "torznab")
                                        .put("url", "https://torrent.example/8/api"));
        if (m.vault.has(src.id))
            throw new AssertionError("isolated search profile required");
        Fake empty = new Fake(xml("<rss><channel/></rss>"));
        Game g = new Game("Proefspel", "DS", "Testbron");
        try {
            m.vault.put(src.id, PASS);
            t.runOnMainSync(() -> {
                m.links.account(pro);
                m.net = new Net(empty);
                m.sources.add(src);
                new Store(m, group(g)).open();
            });
            t.awaitUi(() -> m.store.visible() && m.store.nothingFound() && t.visibleRow(m, 0),
                    "no file after index lookup");
            t.ok(m.store.button().equals("Zoekbron toevoegen")
                            && m.store.message().contains("nieuwsgroepen") && empty.urls.size() == 1,
                    "empty search suggests a news source only for verified Pro");
            if ("yes".equals(t.opts.getString("pauseSources"))) {
                android.os.Bundle stage = new android.os.Bundle();
                stage.putString("step", "sources");
                t.sendStatus(2, stage);
                android.os.SystemClock.sleep(18000);
            }
            t.tapChoice(m, 0);
            t.awaitUi(() -> "Integraties".equals(m.currentTitle) && t.visibleRow(m, 3),
                    "go directly to the news setting");
            t.ok(m.current.getListView().getAdapter().isEnabled(3), "Pro suggestion focuses enabled news row");
            back(m);
            t.awaitUi(() -> m.store.visible() && m.store.button().equals("Bestanden zoeken"),
                    "retry after returning from integrations");
            t.ok(empty.urls.size() == 1 && m.job == null, "back to game without submitting anything");
            back(m);
            t.awaitUi(() -> m.current == null, "return to grid");
            Box.Plan normal = new Box.Plan(new JSONObject("{plan:3,is_subscribed:true}"));
            Fake check = new Fake(result("[]"));
            Game magnet = new Game("Voorbeeld", "DS", "Testbron");
            magnet.candidate(MAG);
            t.runOnMainSync(() -> {
                m.links.account(normal);
                m.net = new Net(check);
                new Store(m, group(magnet)).open();
            });
            t.awaitUi(() -> m.store.visible() && m.store.labels.get(0).contains("Eerst ophalen"),
                    "cache status in active detail view");
            t.ok(!m.store.connectHint().contains("nieuwsgroepen") && m.job == null && check.urls.size() == 1
                            && check.urls.get(0).contains("torrents/checkcached"),
                    "cache miss shown without triggering an order or suggesting unavailable news");
            back(m);
            t.awaitUi(() -> m.current == null, "close cache result");
        } finally {
            t.runOnMainSync(() -> {
                m.sources.remove(src);
                m.vault.remove(src.id);
                m.links.reset();
            });
        }
    }
    void auto(Context c, Main m, Uri tree) throws Exception {
        SharedPreferences prefs = Transfer.prefs(c);
        String root = prefs.getString("map.Hoofdmap", null);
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
            prefs.edit().putString("map.Hoofdmap", tree.toString()).commit();
            missing(m, pro);
            m.vault.put(source.id, PASS);
            t.runOnMainSync(() -> {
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
            t.tapChoice(m, 0);
            t.awaitUi(()
                              -> m.job == null && prefs.contains("local:" + g.key()),
                    "one tap NZB to extracted SAF");
            t.ok(m.store.visible() && m.store.button().equals("Opgeslagen"),
                    "same detail page from Download to saved status");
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
                m.sources.remove(source);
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
            prefs.edit()
                    .putString("map.Hoofdmap", root)
                    .remove("local:" + g.key())
                    .remove("child.DS")
                    .commit();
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
