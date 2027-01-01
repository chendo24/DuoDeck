package nl.duodeck;

import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import static nl.duodeck.Checks.*;

/** No real downloads. Only "live" / "shop" ask for public title and version metadata. */
final class VariantChecks {
    final Checks t;
    VariantChecks(Checks checks) { t = checks; }

    static Reply html(String s) {
        return new Reply(200, null, "text/html; charset=utf-8", -1, new ByteArrayInputStream(utf(s)));
    }
    private static String row(int i, String label, String fmt, String size) {
        return "<tr><td><a href='/download/night-flight-91/" + i + "/'> " + label
                + " <svg><path/></svg></a></td><td class='type'>" + fmt + "</td><td>" + size + "</td></tr>";
    }
    static final String TITLE = "Night Flight", EU = TITLE + " (Europe) (EnFrDeEsIt)", US = TITLE + " (USA)";
    static final String RF = row(1, EU, "No-Intro", "62.63 M")
            + row(2, TITLE + " (USA Australia)", "No-Intro", "50.86 M")
            + row(3, US + " (Demo) (Kiosk)", "Demo", "27.1 MB")
            + row(4, US, "No-Intro", "50.86 M")
            + row(5, US + " (Rev 1)", "No-Intro", "51 M")
            + row(6, TITLE + " (Japan)", "", "53 M")
            + row(7, TITLE + " (Japan) (Rev 1)", "No-Intro", "52.25 M")
            + row(8, TITLE + " (USA) (Update)", "", "2 M")
            + row(9, TITLE + " (USA) (DLC)", "", "2 M")
            + row(10, TITLE + " UNDUB", "", "2 M")
            + row(11, TITLE + " (EU)", "No-Intro", "44 M")
            + row(4, US, "No-Intro", "50.86 M")
            + row(41, US, "", "").replace("night-flight-", "other-")
            + row(42, US, "", "").replace("href='/download", "href='https://invalid.example/download");
    static final String RP_PAGE = "<a href='https://romspure.cc/download/night-flight-81'>Files</a>";
    static final String RP = "<a href='/download/night-flight-81/1'><div>" + EU
            + "</div><span>62.63 M</span> · <span>No-Intro</span></a>"
            + "<a href='/download/night-flight-81/4'><div>" + US
            + "</div><span>50.86 M</span> · <span>No-Intro</span></a>"
            + "<a href='/download/wrong-81/2'>Wrong (USA)</a>"
            + "<a href='/download/night-flight-82/7'>Wrong (USA)</a>";
    private static final String HX = "<a href=\"https://s1.hexrom.com/rom/ds/Flight%20(EU).zip\">Download</a>"
            + "<a href=\"https://s1.hexrom.com/rom/ds/Flight%20(USA).zip\">Download</a>"
            + "<a href=\"https://s2.hexrom.com/rom/ds/Flight%20(USA).zip\">Download</a>"
            + "<a href=\"https://s2.hexrom.com/rom/ds/Flight%20(USA)%20(Rev%202).zip\">Download</a>"
            + "<a href=\"https://s2.hexrom.com/rom/ds/Flight%20(USA)%20(Demo).zip\">Download</a>"
            + "<a href=\"https://s2.hexrom.com/rom/ds/Flight%20(USA).gba\">Download</a>"
            + "<a href=\"https://evil.example/rom/ds/Flight%20(USA).nds\">Download</a>";
    static Game rf() {
        return new RomSources.Offer(RomSources.ROMSFUN, TITLE, "DS", "night-flight-91", "",
                0, "", "", "—", "", "", "", "", "").game();
    }
    static Game rp() {
        return new RomSources.Offer(RomSources.ROMSPURE, TITLE, "DS", "id:81|/roms/nintendo-ds/night-flight/",
                "", 0, "", "", "—", "", "", "", "", "").game();
    }
    static Game hx() {
        return new HexRom.Offer(TITLE, "DS", "night-flight", "", "").game();
    }
    static Game eu() {
        return new Retrostic.Offer(TITLE, "DS", "nds", "night-flight-123", "", "Europe").game();
    }
    static Fake rfTicket(String rows, String filename) {
        return new Fake(html(rows), html("<div data-rf-key=\"test\" data-countdown=\"0\"></div>"),
                json("{\"success\":true,\"data\":{\"ticket\":\"mock\",\"wait\":0}}"),
                json("{\"success\":true,\"data\":{\"download_url\":\"https://sto.romsfast.com/roms/" + filename + "\"}}"));
    }
    private void roundtrip(Game game, Fake resolver, String expected) throws Exception {
        game.gekozen = true;
        DownloadQueue.Entry q = DownloadQueue.Entry.fromGame(game, TITLE, "DS", game.key(), DownloadMethod.AUTO, true, "");
        t.ok(q.pinned && q.link.isEmpty() && q.variant.length() == 64 && q.variant.equals(game.variant),
                "pinned without ephemeral URL " + game.source);
        DownloadQueue.Entry r = DownloadQueue.Entry.fromJson(q.withPaused(true, 8192).withId("next").toJson());
        t.ok(q.sameSource(r) && r.toDisplayGame().variant.equals(q.variant)
                && r.toDisplayGame().edition.equals(game.edition) && r.pinned, "serialized choice " + game.source);
        BackgroundRunner.ResolvedDirect d = BackgroundRunner.resolveEntryDirectUrl(new Net(resolver), prefs, r, null, null);
        t.ok(d.fileName.contains(expected) && d.sourceName.equals(game.source), "picked edition survives queue " + game.source);
    }
    private SharedPreferences prefs;
    private void unit(Context c) throws Exception {
        prefs = c.getSharedPreferences("region-isolated", 0);
        prefs.edit().clear().putInt("regionPref", RegionPref.EUROPE).commit();
        for (String yes : new String[]{"USA", "US", "(U)", "(USA, Europe)", "(NTSC-U)", "(United States)", "(U.S.)"}) {
            Game g = new Game("Test", "DS", "Test");
            g.region = ReleaseFiles.region(yes);
            t.ok(RegionPref.confirmed(g, RegionPref.USA), "explicit US code " + yes);
        }
        for (String no : new String[]{"(EU)", "(E)", "[EUR]", "The Last of Us", "World of Us",
                "(En,Fr,Nl)", "(World)", "(Japan)", "(Wii U)", "(Europe) (En,Fr,De,Es,It,Nl)"}) {
            Game g = new Game(no, "DS", "Test");
            g.region = ReleaseFiles.region(no);
            t.ok(!RegionPref.confirmed(g, RegionPref.USA), "not an American edition " + no);
        }
        t.ok(RegionPref.isEurope("(EU)") && !RegionPref.isUsa("(EU)") && RegionPref.isUsa("(UE)"),
                "EU is Europe, UE still recognized as multi-region");
        t.ok(!RegionPref.confirmed(new Game("Night Flight (USA) (En,Fr,Nl)", "DS", ""), RegionPref.EUROPE),
                "Dutch language cannot change the release region");
        Game parent = RomsFun.search(new Net(new Fake(json("[{id:91,slug:'night-flight',title:{rendered:'Night Flight'},"
                + "console:[3],class_list:['region-usa','region-europe']}]"))), TITLE, "DS").get(0).game();
        t.ok(RegionPref.matchesGameFilter(parent, RegionPref.USA)
                && RegionPref.matchesGameFilter(parent, RegionPref.EUROPE)
                && !RegionPref.matchesGameFilter(parent, RegionPref.JAPAN)
                && !RegionPref.confirmed(parent, RegionPref.USA), "WP list hints enable filtering, not automatic downloads");
        Fake list = new Fake(html(RF));
        List<Game> files = ReleaseFiles.expand(new Net(list), parent, null);
        t.ok(files.size() == 7 && list.urls.size() == 1 && list.forms.get(0).equals("null "),
                "one metadata request, 7 distinct rows with no demo, duplicate, foreign title, URL, update or DLC");
        t.ok(files.stream().map(g -> g.variant).distinct().count() == 7
                && files.stream().allMatch(g -> g.key().equals(parent.key())), "distinct selectors, one stable favourite key");
        t.ok(files.get(0).language.equals("En, Fr, De, Es, It") && files.get(0).bytes > 60_000_000L
                && files.get(0).variantFormat.equals("No-Intro"), "format, size and compact language tags are separate fields");
        t.ok(files.get(1).region.equals("USA, Australia"), "retain both countries");
        Game us = files.get(2), revision = files.get(3), europe = files.get(0);
        DownloadQueue.Entry strict = DownloadQueue.Entry.fromGame(us, TITLE, "DS", us.key(), DownloadMethod.AUTO,
                true, "", RegionPref.USA);
        String endpoint = "https://sto.romsfast.com/roms/";
        Files.Progress validate = new Files.Progress() {
            public void update(int n) {}
            public boolean allowsRelease(String filename) {
                return BackgroundRunner.acceptsEntryName(strict, filename);
            }
        };
        Fake moved = new Fake(redirect(endpoint + "Night%20Flight%20(EU).zip"));
        t.rejected("same-provider filename changed to EU on redirect",
                () -> DirectDownloader.open(c, new Net(moved), endpoint + "Night%20Flight%20(US).zip", false, validate, null));
        t.ok(moved.urls.size() == 1, "wrong region redirect not followed");
        DirectDownloader.checkRelease(java.net.URI.create(endpoint + "Night%20Flight%20(USA).zip?q=(Europe)"), validate);
        t.rejected("no EU file masquerading as US in query parameters",
                () -> DirectDownloader.checkRelease(java.net.URI.create(endpoint + "Flight_EUR.nds?q=(USA)"), validate));
        DownloadQueue.Entry prefOnly = DownloadQueue.Entry.fromGame(new Game(TITLE, "DS", "test"),
                TITLE, "DS", us.key(), DownloadMethod.AUTO, true, "", RegionPref.USA);
        BackgroundRunner.putPrefetchedMirror(prefOnly.key,
                new BackgroundRunner.ResolvedDirect(endpoint + "Flight_EU.nds", "Flight_EU.nds", "Example"));
        t.ok(!prefOnly.pinned && BackgroundRunner.mirrorFor(prefOnly) == null
                        && BackgroundRunner.takePrefetchedMirror(prefOnly.key) == null,
                "do not reuse a URL cached for the title before choosing USA");
        Box.Item a = new Box.Item(new org.json.JSONObject().put("id",1).put("name",EU + ".nds").put("size",81920));
        Box.Item b = new Box.Item(new org.json.JSONObject().put("id",2).put("name",US + ".nds").put("size",8192));
        Box.Item mixed = new Box.Item(new org.json.JSONObject().put("id",3).put("name",TITLE + " (USA, Australia).nds").put("size",8200));
        t.ok(BackgroundRunner.pickBestTorBoxItem(Arrays.asList(a, mixed, b), strict) == b,
                "one server task: prefer explicit USA over larger Europe or mixed release");
        t.ok(BackgroundRunner.pickBestTorBoxItem(Collections.singletonList(a), strict) == null,
                "do not substitute an EU-only task");
        t.ok(BackgroundRunner.pickBestTorBoxItem(Arrays.asList(b, b), strict) == null,
                "ambiguous task must not be resolved by directory order");
        t.ok(BackgroundRunner.chooseTaskFile(Arrays.asList(a.name, mixed.name, b.name + "\nTest"), strict, true) == 2,
                "background extraction chooses the American edition");
        t.ok(BackgroundRunner.chooseTaskFile(Arrays.asList(a.name, "Night Flight 2 (USA).nds"), strict, true) < 0,
                "no match instead of guessing on a sequel");
        t.ok(!BackgroundRunner.acceptsEntryName(strict, TITLE + " (U) (Disc 2).nds")
                        && !BackgroundRunner.acceptsEntryName(strict, TITLE + " (U) (Demo).nds")
                        && BackgroundRunner.acceptsEntryName(strict, "night.nds"), "check disc and demo inside the archive");
        t.ok(RegionPref.matchesGameFilter(rp(), RegionPref.USA) && !RegionPref.confirmed(rp(), RegionPref.USA),
                "keep a parent with hidden region discoverable but never select it as US");
        List<Game> ranked = new ArrayList<>(files);
        ranked.add(eu());
        ranked.sort(Store.offerOrder(TITLE, RegionPref.USA));
        t.ok(ranked.get(0) == us && ranked.get(1) == revision && ranked.get(2) == files.get(1),
                "exact region before mixed region before faster European host");
        ranked.sort(Store.offerOrder(TITLE, RegionPref.JAPAN));
        t.ok(ranked.get(0).region.equals("Japan"), "Japan first");
        ranked.sort(Store.offerOrder(TITLE, RegionPref.EUROPE));
        t.ok(ranked.get(0).region.equals("Europe"), "Europe first");
        Fake chosen = rfTicket(RF, "Night%20Flight%20(USA)%20(Rev%201).zip");
        roundtrip(revision, chosen, "(USA) (Rev 1)");
        t.ok(chosen.urls.get(1).endsWith("/5"), "manual RF click resolves its own row id");
        DownloadQueue.Entry q = DownloadQueue.Entry.fromGame(revision, TITLE, "DS", us.key(), DownloadMethod.AUTO, true, "");
        t.ok(!q.sameSource(DownloadQueue.Entry.fromGame(us, TITLE, "DS", us.key(), DownloadMethod.AUTO, true, "")),
                "never reuse partial bytes from a different revision");
        Fake stale = new Fake(html(RF.replace("(Rev 1)", "(Rev 2)")));
        t.rejected("reused row id rejected", () -> BackgroundRunner.resolveEntryDirectUrl(new Net(stale), prefs, q, null, null));
        t.ok(stale.urls.size() == 1, "changed row does not request a ticket");
        Fake wrong = rfTicket(RF, "Night%20Flight%20(Europe).zip");
        t.rejected("contradictory CDN region refused before file transfer", () ->
                BackgroundRunner.resolveEntryDirectUrl(new Net(wrong), prefs, q, null, null));
        t.ok(wrong.urls.size() == 4, "only catalog and test ticket used");
        Fake locked = new Fake(html(RF), html("<p>closed</p>"));
        t.rejected("blocked release never falls back to another", () ->
                BackgroundRunner.resolveEntryDirectUrl(new Net(locked), prefs, q, null, null));
        t.ok(locked.urls.size() == 2, "no alternative attempted");
        Fake noUS = new Fake(html(row(1, EU, "", "23 M")));
        t.rejected("no default to Europe", () -> RomsFun.resolveDownload(new Net(noUS), rf(), RegionPref.USA, null, null));
        t.ok(noUS.urls.size() == 1, "no request to a European entry");
        Fake auto = rfTicket(RF, "Night%20Flight%20(USA).zip");
        RomsFun.resolveDownload(new Net(auto), rf(), RegionPref.USA, null, null);
        t.ok(auto.urls.get(1).endsWith("/4"), "automatic RF selected USA from real table shape");
        List<Game> rp = ReleaseFiles.expand(new Net(new Fake(html(RP_PAGE), html(RP))), rp(), null);
        t.ok(rp.size() == 2 && rp.get(1).edition.equals(US) && rp.get(1).bytes > 0
                && rp.get(1).variantFormat.equals("No-Intro"), "RP nested cards, exact parent only");
        Fake pick = new Fake(html(RP_PAGE), html(RP), json("{success:true,data:{nonce:'fake'}}"),
                json("{success:true,data:{url:'https://statics.romsfun.com/DS/Night%20Flight%20(USA).zip'}}"));
        roundtrip(rp.get(1), pick, "(USA)");
        t.ok(pick.forms.get(3).contains("index=4"), "RP preserves the non-default index");
        t.rejected("RP refuses a different post id", () ->
                ReleaseFiles.expand(new Net(new Fake(html(RP_PAGE.replace("81", "82")))), rp(), null));
        List<Game> hex = ReleaseFiles.expand(new Net(new Fake(html(HX))), hx(), null);
        t.ok(hex.size() == 3 && hex.get(2).version.equals("Rev 2"), "HexRom filters duplicate server, demos, wrong systems and hosts");
        roundtrip(hex.get(2), new Fake(html(HX)), "(USA) (Rev 2)");
        t.rejected("HexRom stops if a selected file disappears", () -> HexRom.resolveDownload(
                new Net(new Fake(html(HX.replace("Rev%202", "Rev%203")))), hex.get(2), RegionPref.USA));
        t.ok(!RegionPref.confirmed(europe, RegionPref.USA), "expanded Europe no longer inherits parent flags");
        for (String country : new String[]{"Canada", "Australia", "World", "United Kingdom", "Japan", "Asia", "Brazil"}) {
            Game other = new Game(TITLE, "DS", "Test");
            other.file = TITLE + " (" + country + ").nds";
            other.region = "USA";
            t.ok(!RegionPref.confirmed(other, RegionPref.USA)
                    && RegionPref.conflicts(other.file, RegionPref.USA), "explicit file wins over stale region " + country);
        }
        Game tags = new Game("Night Flight (Europe)", "DS", "Test");
        tags.region = "Europe";
        tags.file = "Night Flight (USA) (En, Fr, De, Nl).nds";
        t.ok(RegionPref.confirmed(tags, RegionPref.USA)
                && !RegionPref.confirmed(tags, RegionPref.EUROPE)
                && Uitgave.regio(tags) == RegionPref.USA && Store.releaseRegion(tags).equals("USA"),
                "file and display ignore stale shelf fields and language lists");
        for (String usCode : new String[]{"Flight - USA.zip", "Flight_USA.nds", "Flight.USA.zip", "Flight (U).zip", "Flight [US].zip"})
            t.ok(RegionPref.includes(RegionPref.tagsOf(usCode), RegionPref.USA), "file region suffix " + usCode);
        t.ok(RegionPref.conflicts("Flight (EU) (En,Fr,De,Es,It,Nl).zip", RegionPref.USA)
                && !RegionPref.conflicts("Flight (USA).zip", RegionPref.USA)
                && !RegionPref.conflicts("Flight (USA) (En,Fr,Nl).zip", RegionPref.USA), "conflicting area blocks a mirror");
        Fake retained = rfTicket(RF, "Night%20Flight%20(USA)%20(Rev%201).zip");
        String reordered = RF.substring(RF.indexOf("<tr>", 4)) + row(1, EU, "No-Intro", "62.63 M");
        retained.replies.set(0, html(reordered));
        roundtrip(revision, retained, "(USA) (Rev 1)");
        t.ok(retained.urls.get(1).endsWith("/5"), "reordering leaves the same explicit row");
        t.rejected("changed revision on the final host refused", () -> RomsFun.resolveDownload(
                new Net(rfTicket(RF, "Night%20Flight%20(USA)%20(Rev%202).zip")), revision, RegionPref.USA, null, null));
        t.rejected("world is not an explicit US release", () -> RomsFun.resolveDownload(
                new Net(rfTicket(RF, "Night%20Flight%20(World).zip")), revision, RegionPref.USA, null, null));
        t.rejected("a different disc never replaces the selected one", () -> RomsFun.resolveDownload(
                new Net(rfTicket(RF, "Night%20Flight%20(USA)%20(Disc%202).zip")), revision, RegionPref.USA, null, null));
        t.rejected("malformed file selector cannot fall through to automatic", () -> {
            Game bad = rf();
            bad.variant = "x";
            ReleaseFiles.ordered(bad, RomsFun.parseRows(RF, "night-flight-91"), RegionPref.USA);
        });
        String sheet = "<a href=\"https://romspure.cc/roms/nintendo-ds/night-flight/\"><img alt=\"Night Flight\"/></a>";
        Fake catalogue = new Fake(html(sheet + sheet.replace("nintendo-ds", "sony-playstation-2")
                + sheet.replace("romspure.cc", "foreign.example") + sheet.replace(" href=", " data-href=")));
        List<Game> fromPublic = RomSources.fetch(new Net(catalogue), RomsPure.TYPE, TITLE, "DS", 1);
        t.ok(fromPublic.size() == 1 && fromPublic.get(0).title.equals(TITLE) && catalogue.urls.size() == 1
                && catalogue.forms.get(0).equals("null "), "one anonymous RP search, ignores other consoles, foreign and data links");
        t.ok(ReleaseFiles.pageKey(fromPublic.get(0)).equals(ReleaseFiles.pageKey(rp())),
                "old search key and new public card represent the same file list");
        Fake promoted = new Fake(html("<a href='/download/different-title-82'>Other</a>" + RP_PAGE), html(RP));
        t.ok(!ReleaseFiles.expand(new Net(promoted), fromPublic.get(0), null).isEmpty()
                && promoted.urls.get(1).endsWith("night-flight-81"), "RP ignores an unrelated file list on the same page");
        Fake unrelated = new Fake(html("<a href='/download/different-title-81'>Unrelated</a>"));
        t.rejected("RP needs its own file list", () -> ReleaseFiles.expand(new Net(unrelated), fromPublic.get(0), null));
        t.ok(unrelated.urls.size() == 1, "unrelated list is never requested");
        t.ok(RomsFun.parseRows(row(1, US, "", "").replace(" href=", " data-href="), "night-flight-91").isEmpty(),
                "data-href never used as file link");
        t.ok(RegionPref.effective(RegionPref.USA, prefs) == RegionPref.USA
                && RegionPref.effective(0, prefs) == RegionPref.EUROPE, "temporary shelf filter and saved preference");
        t.ok(!DownloadQueue.Entry.fromGame(rf(), TITLE, "DS", us.key(), DownloadMethod.AUTO, true, "", RegionPref.USA)
                .sameSource(DownloadQueue.Entry.fromGame(rf(), TITLE, "DS", us.key(), DownloadMethod.AUTO, true, "", RegionPref.AUTO)),
                "do not splice an older automatic partial into a new USA task");
        prefs.edit().clear().commit();
    }

    private static Net titles() {
        Net result = new Net((u, bearer, type, body) -> {
            String path = u.getPath();
            if (bearer != null || !"https".equals(u.getScheme()) || u.getUserInfo() != null
                    || !Arrays.asList("romsfun.com", "romspure.cc", "hexrom.com").contains(u.getHost())
                    || path.matches(".*\\.(?:zip|rar|7z|nds|chd|iso|3ds)$")
                    || path.matches(".*/download/[^/]+/\\d+/?")
                    || body != null)
                throw new AssertionError("Only public catalogue metadata allowed");
            return Net.HTTPS.send(u, null, type, body);
        });
        result.titlesOnly = true;
        return result;
    }
    private void live(String source, String system, String query, String needle) throws Exception {
        Net net = titles();
        List<Game> found = RomSources.fetch(net, source, query, system, 1);
        Game parent = null;
        for (Game g : found)
            if (system.equals(g.system) && g.title.toLowerCase(Locale.ROOT).contains(needle)) {
                parent = g;
                break;
            }
        String id = source + " " + system + " " + needle;
        t.ok(parent != null && ReleaseFiles.parent(parent), "live title " + id + " in " + found.size() + " hits");
        List<Game> files = ReleaseFiles.expand(net, parent, null);
        int us = 0, eu = 0, jp = 0;
        for (Game g : files) {
            if (RegionPref.confirmed(g, RegionPref.USA)) us++;
            if (RegionPref.confirmed(g, RegionPref.EUROPE)) eu++;
            if (RegionPref.confirmed(g, RegionPref.JAPAN)) jp++;
        }
        t.ok(files.size() > 1 && us > 0, "live releases " + id + " total=" + files.size()
                + " USA=" + us + " EU=" + eu + " JP=" + jp);
        files.sort(Store.offerOrder(parent.title, RegionPref.USA));
        t.ok(RegionPref.confirmed(files.get(0), RegionPref.USA)
                && files.stream().allMatch(g -> g.link.isEmpty() && g.variant.length() == 64)
                && files.stream().map(g -> g.variant).distinct().count() == files.size(),
                "live US preferred, distinct release IDs and no links " + id);
    }
    private boolean wide() {
        return "yes".equals(t.opts.getString("wide"));
    }

    /** The broad run includes slower sources at startup. Keep the usual UI timeout for other trials. */
    private void awaitShop(java.util.function.BooleanSupplier ready, String message) {
        if (!wide()) {
            t.awaitUi(ready, message);
            return;
        }
        long end = SystemClock.elapsedRealtime() + 45000L;
        while (SystemClock.elapsedRealtime() < end) {
            boolean[] match = {false};
            t.runOnMainSync(() -> match[0] = ready.getAsBoolean());
            if (match[0]) return;
            SystemClock.sleep(80);
        }
        throw new AssertionError(message);
    }

    private void screen(Context c, boolean live) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        boolean dual = "yes".equals(t.opts.getString("dual"));
        if (!Checks.emulator() || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId")
                || DownloadQueue.size(c) != 0)
            throw new AssertionError("requires isolated emulator without account or transfer");
        SharedPreferences.Editor start = p.edit(), restore = p.edit();
        Set<String> keys = new HashSet<>(Arrays.asList(IndexRefresh.AUTO, "followRoot", "introDone",
                "catalogues", "filter", "query", "uiLanguage", "swap", "display", "directOnly", "regionPref", "map.DS",
                "downloadMethod", "asked", "historyList", "misluktList"));
        if ("folders".equals(t.opts.getString("variants"))) {
            keys.add(RomRoot.ROOT_KEY);
            keys.add(FolderMatch.KEY);
            keys.add(FolderMatch.PENDING);
            keys.add(FolderMatch.CONFLICTS);
            for (String code : Systems.all)
                keys.add("child." + code);
        }
        for (String code : Systems.all)
            keys.add("hide." + code);
        for (RomSources.Spec spec : RomSources.SPECS)
            keys.add("on." + RomSources.id(spec.type));
        Map<String, ?> old = p.getAll();
        for (String key : keys) {
            Object value = old.get(key);
            if (value instanceof Boolean) restore.putBoolean(key, (Boolean) value);
            else if (value instanceof Integer) restore.putInt(key, (Integer) value);
            else if (value instanceof String) restore.putString(key, (String) value);
            else if (value instanceof Set<?>) restore.putStringSet(key, new HashSet<>(p.getStringSet(key, Collections.emptySet())));
            else restore.remove(key);
        }
        boolean combined = "yes".equals(t.opts.getString("combined"));
        for (RomSources.Spec spec : RomSources.SPECS)
            start.putBoolean("on." + RomSources.id(spec.type), live && (wide() || RomSources.ROMSFUN.equals(spec.type)
                    || combined && (RomSources.ROMSPURE.equals(spec.type) || RomSources.HEXROM.equals(spec.type))));
        for (String code : Systems.all)
            start.putBoolean("hide." + code, !code.equals("DS"));
        start.putBoolean("introDone", true).putBoolean("catalogues", false).putBoolean("followRoot", false)
                .putBoolean(IndexRefresh.AUTO, false).putString("query", "").putString("filter", "DS")
                .putString("uiLanguage", "en".equals(t.opts.getString("lang")) ? "en" : "nl")
                .putBoolean("swap", false).putBoolean("directOnly", false).putInt("display", dual ? -1 : -2)
                .putInt("regionPref", RegionPref.USA).commit();
        Main m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            awaitShop(() -> m.started && m.current == null && m.pending == 0 && m.dual() == dual, "opening store");
            if (live) shop(m);
            else if ("folders".equals(t.opts.getString("variants"))) new RomFolderChecks(this).run(m);
            else if ("delivery".equals(t.opts.getString("variants"))) new DeliveryChecks(this).test(m);
            else fixture(m);
        } finally {
            t.runOnMainSync(() -> {
                if (m.store != null) m.store.stopLookup();
                if (!live) {
                    DownloadQueue.clear(m);
                    m.job = null;
                }
                m.finish();
            });
            t.waitForIdleSync();
            restore.commit();
        }
    }
    void capture(Main m, String name) throws Exception {
        if (m.dual()) new LanguageChecks(t).capture(m, name);
        if (name.equals(t.opts.getString("hold"))) {
            try (FileOutputStream stream = new FileOutputStream(new File(m.getExternalFilesDir(null), "variant-ready"))) {
                stream.write(utf("ready"));
            }
            SystemClock.sleep(24000);
        }
    }
    private void shop(Main m) throws Exception {
        t.runOnMainSync(() -> {
            m.query = "curious village";
            m.filter = "DS";
            m.regionFilter = "yes".equals(t.opts.getString("combined")) ? RegionPref.AUTO : RegionPref.USA;
            m.reload(true);
        });
        awaitShop(() -> m.pending == 0 && m.rows.stream().anyMatch(g -> g.choices.stream()
                .anyMatch(a -> a.offer != null && a.system.equals("DS") && a.title.toLowerCase(Locale.ROOT).contains("curious village"))),
                "public query with USA preference");
        Group group = m.rows.stream().filter(g -> g.choices.stream()
                .anyMatch(a -> a.offer != null && a.system.equals("DS") && a.title.toLowerCase(Locale.ROOT).contains("curious village")))
                .findFirst().get();
        boolean combined = "yes".equals(t.opts.getString("combined"));
        boolean multi = "yes".equals(t.opts.getString("multi")) || combined;
        if (combined) {
            t.ok(m.regionFilter == RegionPref.AUTO && RegionPref.current(m.prefs) == RegionPref.USA
                            && group.choices.stream().map(Store::sourceTypeOf).distinct().count() > 1,
                    "multiple sources loaded from the start, saved USA setting only");
        } else if (multi) {
            List<Source> all = Arrays.asList(RomSources.source(RomSources.ROMSFUN),
                    RomSources.source(RomSources.ROMSPURE), RomSources.source(RomSources.HEXROM));
            t.runOnMainSync(() -> {
                m.sources.clear();
                m.sources.addAll(all);
                for (Source source : all)
                    m.prefs.edit().putBoolean("on." + source.id, true).apply();
            });
        }
        if (wide()) {
            Set<String> active = new TreeSet<>();
            for (Source src : m.sources)
                if (src.builtinRomSite() && m.enabled(src) && RomSources.supported(src.type, "DS"))
                    active.add(src.type);
            int supported = 0;
            for (RomSources.Spec spec : RomSources.SPECS)
                if (RomSources.supported(spec.type, "DS")) supported++;
            t.ok(active.size() == supported && supported > 3, "all DS sources enabled " + active);
        }
        long begin = SystemClock.elapsedRealtime();
        Store store = new Store(m, group);
        if (wide())
            t.ok(!store.sourceSearched && store.otherHeading().equals("Andere bestanden"),
                    "no preliminary shelf count advertised as final");
        t.runOnMainSync(store::open);
        awaitShop(() -> m.store == store && store.visible() && store.selected != null
                && (wide() ? RegionPref.confirmed(store.selected, RegionPref.USA)
                           : !store.selected.variant.isEmpty()), "public US availability on detail");
        t.log.append("\nDETAIL timeMs=").append(SystemClock.elapsedRealtime() - begin);
        t.ok((wide() ? RegionPref.confirmed(store.selected, RegionPref.USA) : store.selected.region.equalsIgnoreCase("USA"))
                        && store.downloadSubtitle().contains("USA"),
                "USA file selected and named on detail page");
        if (wide())
            awaitShop(() -> store.sourceSearched || store.otherFailedCount > 0, "expanded file rows on game detail");
        int advertised = store.fileCount();
        t.ok(advertised > 3 && store.sourceSearched && store.otherHeading().equals("Andere bestanden · " + advertised)
                        && store.otherLabel().startsWith(store.otherHeading() + "\n"),
                "displayed file count equals " + advertised);
        capture(m, "uitgave");
        t.tapChoice(m, 1);
        awaitShop(() -> m.versions != null && m.versions.size() == store.fileGroups.size(), "open actual picker");
        List<Game> allFiles = new ArrayList<>();
        for (List<Game> files : store.fileGroups) allFiles.addAll(files);
        t.ok(!allFiles.isEmpty() && allFiles.size() == store.fileCount(), "every underlying offer is reachable");
        if (wide())
            t.ok(advertised == allFiles.size(), "number on detail matches the picker with every source enabled");
        t.ok(m.versions.get(0).region.equals("USA") && m.versions.stream().anyMatch(g -> g.region.equals("Europe"))
                && m.versions.stream().anyMatch(g -> g.region.contains("Japan")), "USA first and manual regional alternatives");
        t.ok(m.versions.stream().allMatch(g -> !g.variant.isEmpty() || wide() && g.available() && !ReleaseFiles.parent(g))
                        && m.versions.size() == m.current.getListView().getCount(),
                "all versions selectable without a dummy parent");
        t.ok(!store.missingRegion && store.fileHint.startsWith("USA × "), "preferred count persists in the picker");
        if (multi) {
            Map<String, Integer> bySite = new TreeMap<>();
            for (Game g : allFiles) {
                String type = Store.sourceTypeOf(g);
                bySite.put(type, bySite.getOrDefault(type, 0) + 1);
            }
            if ("yes".equals(t.opts.getString("labels")))
                for (Game g : allFiles)
                    t.log.append("\nPUBLIC ").append(g.source).append(" | ").append(Editions.key(g).replace("\n", " | "));
            t.log.append("\nPUBLIC groups=").append(store.fileGroups.size());
            t.log.append("\nPUBLIC counts=").append(bySite).append(" missing=").append(store.otherFailedCount);
            int us = 0, single = 0;
            for (Game g : allFiles) {
                if (RegionPref.confirmed(g, RegionPref.USA)) us++;
                if (g.region.equals("USA")) single++;
            }
            t.log.append(" USA=").append(us).append(" only=").append(single);
            t.ok(us > 0 && single > 0 && store.fileHint.equals("USA × " + us)
                            && allFiles.subList(0, single).stream().allMatch(g -> g.region.equals("USA"))
                            && allFiles.subList(0, us).stream().allMatch(g -> RegionPref.confirmed(g, RegionPref.USA)),
                    "all pure USA versions first, then compatible mixed editions, count agrees");
            t.ok(bySite.size() >= 2 && bySite.getOrDefault(RomSources.ROMSFUN, 0) > 3
                    && allFiles.stream().map(g -> !g.variant.isEmpty() ? g.variant :
                            Store.sourceTypeOf(g) + "/" + (g.offer == null ? "" : g.offer.identity()) + "/" + g.file)
                            .distinct().count() == allFiles.size(),
                    "multiple active sources grouped without collapsing options");
        }
        capture(m, "bestanden");
        if (multi && "yes".equals(t.opts.getString("nav"))) {
            int groupRow = 0;
            while (groupRow < store.fileGroups.size() && store.fileGroups.get(groupRow).size() == 1) groupRow++;
            t.ok(groupRow < store.fileGroups.size(), "a shared edition is selectable");
            List<Game> expected = store.fileGroups.get(groupRow);
            t.tapChoice(m, groupRow);
            t.awaitUi(() -> "Kies bron".equals(m.currentTitle) && m.versions != null, "locations for a real edition");
            t.ok(m.versions.equals(expected) && m.versions.size() == m.current.getListView().getCount()
                    && DownloadQueue.size(m) == 0, "source picker keeps each item accessible without enqueue");
            capture(m, "aanbieders");
            t.runOnMainSync(m::back);
            t.awaitUi(() -> "Andere bestanden".equals(m.currentTitle) && m.versions != null, "return to full edition list");
            t.ok(m.option == groupRow && m.versions.size() == store.fileGroups.size(), "preserve selected release on back");
        }
        if (m.dual() && "yes".equals(t.opts.getString("nav"))) {
            int last = m.versions.size() - 1;
            for (int i = m.option + 1; i <= last; i++) {
                int position = i;
                t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_DPAD_DOWN));
                t.awaitUi(() -> m.option == position, "D-pad focus row " + position);
                if (i == last)
                    capture(m, "laatste");
            }
            t.ok(m.option == last && m.versions.get(last).region.equals("Japan"),
                    "D-pad reaches the final Japanese release below the screen boundary");
            t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_DPAD_UP));
            t.awaitUi(() -> m.option == last - 1, "D-pad moves back up");
            t.ok(!m.hasActiveDownload() && DownloadQueue.size(m) == 0, "selection focus only, no transfer");
        }
        t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_BUTTON_B));
        t.awaitUi(() -> m.store == store && store.visible(), "back to game");
        t.ok(DownloadQueue.size(m) == 0 && !m.hasActiveDownload(), "view and back do not enqueue");
    }
    /** Upgrade a copy of the preceding, URL-free card schema on a throwaway database. */
    private void index(Main m) throws Exception {
        File file = File.createTempFile("regions", ".db", m.getNoBackupFilesDir());
        String type = RomSources.ROMSFUN;
        long stamp = System.currentTimeMillis() - 3_000;
        List<String> visible = Collections.singletonList("DS"), types = Collections.singletonList(type);
        try {
            try (android.database.sqlite.SQLiteDatabase prior =
                    android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null)) {
                prior.execSQL("CREATE TABLE card(source TEXT NOT NULL, system TEXT NOT NULL, ident TEXT NOT NULL,"
                        + " title TEXT NOT NULL, words TEXT NOT NULL, media TEXT, genre TEXT, region TEXT,"
                        + " stamp INTEGER NOT NULL, UNIQUE(source,system,ident))");
                prior.execSQL("INSERT INTO card VALUES(?,?,?,?,?,?,?,?,?)", new Object[]{
                        type, "DS", "old", "Old Game", "old game", "", "", "Europe", stamp});
                prior.setVersion(1);
            }
            try (SearchIndex db = new SearchIndex(m, file.getName())) {
                List<Game> legacy = db.cards(visible, types, "old", 5, null);
                t.ok(legacy.size() == 1 && legacy.get(0).region.equals("Europe") && legacy.get(0).listedRegions == 0,
                        "catalogue v1 to v2 keeps local results and no guessed new regions");
                Game card = rf();
                card.listedRegions = (1 << RegionPref.USA) | (1 << RegionPref.EUROPE);
                db.recordCards(type, "", 0, Collections.singletonList(card), stamp);
                List<Game> stored = db.cards(visible, types, "night", 5, null);
                t.ok(stored.size() == 1 && RegionPref.matchesGameFilter(stored.get(0), RegionPref.USA)
                        && RegionPref.matchesGameFilter(stored.get(0), RegionPref.EUROPE)
                        && !RegionPref.matchesGameFilter(stored.get(0), RegionPref.JAPAN)
                        && !stored.get(0).available() && stored.get(0).variant.isEmpty(),
                        "multi-region hints survive indexing without persisting an actionable file");
                List<Game> actual = ReleaseFiles.expand(new Net(new Fake(html(RF))), card, null);
                db.recordCards(type, "", 0, actual, stamp + 1);
                stored = db.cards(visible, types, "night", 5, null);
                t.ok(stored.size() == 1 && stored.get(0).listedRegions == RegionPref.MASK, "one shelf card, all current regions");
                db.recordCards(type, "", 0, Collections.singletonList(actual.get(0)), stamp + 2);
                stored = db.cards(visible, types, "night", 5, null);
                t.ok(stored.size() == 1 && !RegionPref.matchesGameFilter(stored.get(0), RegionPref.USA)
                        && RegionPref.matchesGameFilter(stored.get(0), RegionPref.EUROPE), "fresh listings replace stale region hints");
            }
        } finally {
            android.database.sqlite.SQLiteDatabase.deleteDatabase(file);
        }
    }

    private void fixture(Main m) throws Exception {
        String[] data = {RF};
        Source source = RomSources.source(RomSources.ROMSFUN);
        java.util.concurrent.atomic.AtomicInteger reads = new java.util.concurrent.atomic.AtomicInteger();
        t.runOnMainSync(() -> {
            m.prefs.edit().putBoolean("on." + RomSources.id(RomSources.ROMSFUN), true)
                    .putString("map.DS", "content://com.android.externalstorage.documents/tree/primary%3ADuoDeckTest").apply();
            m.sources.clear();
            m.sources.add(source);
            m.net = new Net((u, bearer, type, body) -> {
                if (u.getPath().equals("/download/night-flight-91")) {
                    reads.incrementAndGet();
                    return html(data[0]);
                }
                if (u.getPath().startsWith("/wp-json/")) return json("[]");
                throw new AssertionError("only a catalogue page should be read");
            });
            Main.Job hold = m.new Job();
            hold.title = "Hold";
            hold.system = "GB";
            hold.key = "GB hold";
            hold.status = "Downloaden 50 %";
            m.job = hold;
        });
        index(m);
        Game blue = new BlueRoms.Offer(TITLE, "GBA", BlueRomsChecks.GBA_TOKEN, "gba/night-flight", "", "", 40000).game();
        blue.blue.details = new BlueRoms.Details("", "", "", "", "", "", "", "", "", "", "", 40000,
                Arrays.asList(EU + ".gba", US + ".gba", US + " (Rev 1).gba", "Night Flight 2 (USA).gba",
                        US + " (Demo).gba", "sub/" + US + " (Rev 2).gba", US + " (Rev 2).gba", "install.exe"),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        Store members = new Store(m, Store.singleGroup(blue));
        members.add(blue);
        t.ok(members.fileCount() == 3 && members.selected.file.equals(US + ".gba") && members.selected.bytes == 0,
                "one server task can list three individual releases, no bonus files, duplicate leaves or sequel");
        Game one = members.selected, two = members.offers.get(1);
        one.gekozen = two.gekozen = true;
        DownloadQueue.Entry q1 = DownloadQueue.Entry.fromGame(one, TITLE, "GBA", one.key(), DownloadMethod.AUTO, true, "");
        DownloadQueue.Entry q2 = DownloadQueue.Entry.fromGame(two, TITLE, "GBA", two.key(), DownloadMethod.AUTO, true, "");
        Box.Item first = new Box.Item(new org.json.JSONObject().put("id",1).put("name",one.file).put("size",4096));
        Box.Item second = new Box.Item(new org.json.JSONObject().put("id",2).put("name",two.file).put("size",8192));
        t.ok(!q1.sameSource(q2) && BackgroundRunner.pickBestTorBoxItem(Arrays.asList(first, second), q2) == second
                        && BackgroundRunner.pickBestTorBoxItem(Collections.singletonList(first), q2) == null,
                "pin exact task member across queue and retry even within USA");
        Store s = new Store(m, Store.singleGroup(rf()));
        t.runOnMainSync(s::open);
        t.awaitUi(s::visible, "test detail");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && m.versions.size() == 7, "picker with seven rows");
        t.ok(reads.get() == 1 && s.fileCount() == 7 && s.selected.region.equals("USA"), "before explicit choice exact US first");
        int idx = -1;
        for (int i = 0; i < m.versions.size(); i++)
            if (m.versions.get(i).region.equals("Europe")) { idx = i; break; }
        t.ok(idx > 0, "can override US with Europe");
        String picked = m.versions.get(idx).variant;
        t.tapChoice(m, idx);
        t.awaitUi(() -> DownloadQueue.size(m) == 1, "manual queue");
        DownloadQueue.Entry q = DownloadQueue.all(m).get(0);
        t.ok(q.pinned && q.variant.equals(picked) && q.regio == RegionPref.EUROPE && s.selected.gekozen,
                "one tap on Europe queued that file, not the American or fastest one");
        t.runOnMainSync(() -> DownloadQueue.clear(m));
        Store auto = new Store(m, Store.singleGroup(rf()));
        t.runOnMainSync(auto::open);
        t.awaitUi(auto::visible, "second detail");
        t.tapChoice(m, 0);
        t.awaitUi(() -> DownloadQueue.size(m) == 1, "automatic queue");
        q = DownloadQueue.all(m).get(0);
        t.ok(q.pinned && q.variant.equals(auto.selected.variant) && q.regio == RegionPref.USA && q.edition.equals(US),
                "one primary tap stores exact USA and no extra entry");
        t.runOnMainSync(() -> DownloadQueue.clear(m));
        data[0] = row(1, EU, "No-Intro", "62.63 M");
        Store no = new Store(m, Store.singleGroup(rf()));
        t.runOnMainSync(no::open);
        t.awaitUi(no::visible, "no USA");
        t.tapChoice(m, 0);
        t.awaitUi(() -> m.versions != null && m.versions.size() == 1, "manual choice if requested region is missing");
        t.ok(DownloadQueue.size(m) == 0 && m.versions.get(0).region.equals("Europe") && no.button().equals("Kies bestand"),
                "no match, no silent fallback to Europe");
        t.ok(no.missingRegion && no.fileHint.startsWith("USA · ") && !no.fileHint.endsWith("?"),
                "persistent no-match status after the notice disappears");
        capture(m, "geen-usa");
        t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_BUTTON_B));
        t.awaitUi(no::visible, "cancel alternative menu without selection");
        t.ok(DownloadQueue.size(m) == 0 && no.downloadSubtitle().contains("USA"), "missing USA release named on game page");
        java.util.concurrent.atomic.AtomicInteger parts = new java.util.concurrent.atomic.AtomicInteger();
        Store retry = new Store(m, Store.singleGroup(rf()));
        t.runOnMainSync(() -> {
            m.net = new Net((u, bearer, type, body) -> {
                if (u.getPath().equals("/download/night-flight-91"))
                    return html(row(1, parts.get() == 0 ? EU : US, "No-Intro", "62.63 M"));
                if (u.getPath().startsWith("/wp-json/")) {
                    if (parts.getAndIncrement() == 0)
                        throw new IOException("fixture partial response");
                    return json("[]");
                }
                throw new IOException("unrelated address");
            });
            retry.open();
        });
        t.awaitUi(retry::visible, "retry detail");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && m.versions.size() == 1, "partial result remains available");
        t.ok(!retry.sourceSearched && retry.otherFailedCount == 1 && retry.fileHint.endsWith("?")
                && m.versions.get(0).region.equals("Europe"), "partial source is not proof of missing USA");
        t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_BUTTON_B));
        t.awaitUi(retry::visible, "back before retry");
        t.tapChoice(m, 1);
        t.awaitUi(() -> m.versions != null && retry.sourceSearched, "recovered source");
        t.ok(retry.otherFailedCount == 0 && !retry.missingRegion && retry.selected.region.equals("USA")
                        && retry.fileCount() == 1 && m.versions.size() == 1 && m.versions.get(0) == retry.selected,
                "on retry a changed release replaces the old row instead of duplicating or retaining it");
    }
    /** Run seed50 on the actual previous APK, then upgraded on the replacement APK. */
    private void updateTrial(Context c, boolean seed) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        long code = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
        boolean prior15 = "yes".equals(t.opts.getString("prior15"));
        boolean prior14 = prior15 || "yes".equals(t.opts.getString("prior14"));
        if (!Checks.emulator() || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId")
                || code != (seed ? prior15 ? 52 : prior14 ? 51 : 50 : 53) || c.getSystemService(android.net.ConnectivityManager.class).getActiveNetwork() != null)
            throw new AssertionError("offline, isolated upgrade emulator required");
        String type = RomSources.ROMSFUN;
        Game card = rf();
        if (seed) {
            if (p.contains("introDone") || p.contains("stars") || DownloadQueue.size(c) > 0
                    || new File(c.getNoBackupFilesDir(), "duoshop-search.db").exists())
                throw new AssertionError("new installation required");
            t.ok(p.edit().putString("uiLanguage", "en").putBoolean("introDone", true)
                    .putBoolean(IndexRefresh.AUTO, false).putInt("regionPref", RegionPref.USA)
                    .putStringSet("stars", Collections.singleton(card.key()))
                    .putBoolean("on." + RomSources.id(type), true)
                    .putBoolean("on." + RomSources.id(RomSources.HEXROM), false).commit(), "write old settings");
            SearchIndex.of(c).recordCards(type, "", 0, Collections.singletonList(card), System.currentTimeMillis());
            if (prior14) {
                Game file = new ReleaseFiles.Row("4", US, "No-Intro", 1234567, "").game(card);
                file.gekozen = true;
                DownloadQueue.add(c, DownloadQueue.Entry.fromGame(file, TITLE, "DS", card.key(),
                        DownloadMethod.AUTO, true, "", RegionPref.USA).withPaused(true, 0));
            } else
                DownloadQueue.add(c, DownloadQueue.Entry.fromGame(card, TITLE, "DS", card.key(),
                        DownloadMethod.AUTO, true, "").withPaused(true, 0));
        }
        t.ok(RegionPref.current(p) == RegionPref.USA && "en".equals(p.getString("uiLanguage", ""))
                        && p.getStringSet("stars", Collections.emptySet()).contains(card.key()), "USA, language and favorite");
        t.ok(p.getBoolean("on." + RomSources.id(type), false) && !p.getBoolean("on." + RomSources.id(RomSources.HEXROM), true)
                        && !p.getBoolean(IndexRefresh.AUTO, true), "source choices and refresh setting");
        SearchIndex db = SearchIndex.of(c);
        t.ok(db.getReadableDatabase().getVersion() == (seed && !prior14 ? 1 : 2), "expected search index schema");
        List<Game> offline = db.cards(Collections.singletonList("DS"), Collections.singletonList(type), "flight", 5, null);
        t.ok(offline.size() == 1 && offline.get(0).title.equals(TITLE) && !offline.get(0).available(), "offline card retained");
        List<DownloadQueue.Entry> queue = DownloadQueue.all(c);
        t.ok(queue.size() == 1 && queue.get(0).paused && TITLE.equals(queue.get(0).title), "pause retained");
        if (prior14)
            t.ok(queue.get(0).pinned && queue.get(0).region.equals("USA") && queue.get(0).edition.equals(US)
                    && queue.get(0).variant.length() == 64, "existing release selection survives upgrade");
        else if (!seed)
            t.ok(queue.get(0).variant.isEmpty() && offline.get(0).listedRegions == 0
                    && !RegionPref.confirmed(offline.get(0), RegionPref.USA), "no synthetic release invented during migration");
    }

    void run(Context c, String mode) throws Exception {
        switch (mode) {
            case "seed50": updateTrial(c, true); break;
            case "upgraded": updateTrial(c, false); break;
            case "unit": unit(c); break;
            case "folders":
            case "delivery":
            case "ui": screen(c, false); break;
            case "shop": screen(c, true); break;
            case "rf":
                live(RomSources.ROMSFUN, "DS", "Curious Village", "curious village");
                live(RomSources.ROMSFUN, "PS2", "Tekken 5", "tekken 5");
                break;
            case "rp": live(RomSources.ROMSPURE, "PS2", "Kingdom Hearts", "chain of memories"); break;
            case "hx": live(RomSources.HEXROM, "3DS", "Kingdom Hearts", "dream drop distance"); break;
            default: throw new AssertionError("Unknown variant trial");
        }
    }
}
