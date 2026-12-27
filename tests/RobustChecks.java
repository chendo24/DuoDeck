package nl.duodeck;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static nl.duodeck.DirectDownloader.*;
import static nl.duodeck.Net.*;
import static nl.duodeck.RomSources.*;

final class RobustChecks {
    final Checks t;
    RobustChecks(Checks t) {
        this.t = t;
    }

    private static Reply html(String value) {
        byte[] bytes = utf(value);
        return new Reply(200, null, "text/html; charset=UTF-8", bytes.length, new ByteArrayInputStream(bytes));
    }

    void unit(Context c) throws Exception {
        SearchCost.changed(t);
        headers(c);
        responses();
        Set<String> all = new HashSet<>();
        for (Spec s : SPECS)
            all.add(s.type);
        SourceCoverage full = new SourceCoverage(all);
        int combined = 0, pairs = 0;
        for (String code : Systems.all) {
            if (full.active(code))
                combined++;
            for (String type : all)
                if (supported(type, code))
                    pairs++;
        }
        t.ok(combined == 104 && pairs == 357 && full.matches(all), "104 catalogued systems and 357 combinations");
        for (Spec s : SPECS) {
            int amount = systemCount(s.type);
            if (amount > 1)
                t.ok(s.shortInfo().startsWith(amount + (s.type.equals(IA) ? " systemen · " : " consoles · ")) && s.shortInfo().length() <= 30,
                        "compact and accurate source count for " + s.type + " equals " + amount);
        }
        all.remove(RETROSTIC);
        SourceCoverage subset = new SourceCoverage(all);
        t.ok(!full.matches(all) && full.active("CPS2") && !subset.active("CPS2")
                        && subset.count("CPS2").equals("Bronnen uit") && full.count("CPS2").equals("1 bron")
                        && full.description("CPS2").equals(Retrostic.NAME),
                "disabling a provider changes the visible systems and label independently of the current shelf");
        ConsoleIcons.init(c);
        t.ok(ConsoleIcons.get("BBCMicro") != null && ConsoleIcons.get("Model2") != null
                        && ConsoleIcons.get("Model3") != null && !ConsoleIcons.get("Model2").sameAs(ConsoleIcons.get("Model3"))
                        && !Scene.shortCode("Model2").equals(Scene.shortCode("Model3")),
                "three new systems have distinct local stamps and device labels");
        try {
            pages();
        } finally {
            InternetArchive.trimCache();
            EdgeEmu.trimCache();
            Ps2Chd.trimCache();
            MdkArcade.trimCache();
            RomsPure.trimCache();
        }
    }

    void headers(Context c) throws Exception {
        t.ok(checkedRange("bytes 0-0/1234", 0, 0, -1, 1) == 1234
                        && checkedRange("bytes 42-49/50", 42, -1, 50, -1) == 50
                        && checkedRange("BYTES 12-33/14000000000", 12, 33, 14000000000L, 22) == 14000000000L,
                "partial response must agree on first, last, total and length, including large media");
        for (String bad : Arrays.asList(null, "bytes */16", "bytes 1-3/16", "bytes 2-4/16", "bytes 2-3/18",
                "bytes 2-3/3", "bytes -2-3/16", "bytes 2-3/*", "bytes 2-3/16, bytes 4-5/16", "bytes 2-3/16 extra"))
            t.rejected("inconsistent range denied", () -> checkedRange(bad, 2, 3, 16, 2));
        t.rejected("range length denied", () -> checkedRange("bytes 2-3/16", 2, 3, 16, 3));
        t.rejected("oversized file denied at probe", () -> checkedRange("bytes 0-0/40000000000", 0, 0, -1, 1));
        t.rejected("short resume denied", () -> checkedRange("bytes 2-3/16", 2, -1, 16, 2));
        t.ok(strongTag("item|\"A\"").equals("\"A\"") && strongTag("item|W/\"A\"").isEmpty()
                        && strongTag("item|\"bad\r\n\"").isEmpty() && strongTag("item|\"bad\"more\"").isEmpty()
                        && strongTag("item|" + "x".repeat(4096)).isEmpty(),
                "If-Range only reflects strong, bounded entity tags");
        sameVersion("item|\"A\"", "\"A\"", null, false);
        sameVersion("item|\"A\"", null, null, true);
        t.rejected("file changed during transfer", () -> sameVersion("item|\"A\"", "\"B\"", null, true));
        t.rejected("strong tag disappeared on full response", () -> sameVersion("item|\"A\"", null, null, false));
        t.rejected("strong tag became weak", () -> sameVersion("item|\"A\"", "W/\"A\"", null, true));
        t.rejected("modified date changed", () -> sameVersion("item|Mon, 14 Dec 2026 10:00:00 GMT",
                null, "Tue, 15 Dec 2026 10:00:00 GMT", true));
        checkEncoding(null);
        checkEncoding("identity");
        t.rejected("compressed byte stream denied", () -> checkEncoding("gzip"));
        for (String type : Arrays.asList("text/plain", "image/png", "image/webp", "application/javascript",
                "application/pdf", "application/vnd.android.package-archive", "application/json"))
            t.ok(!binary(new Reply(200, null, type, 3, null)), "unexpected game response rejected " + type);
        AtomicBoolean closed = new AtomicBoolean();
        Reply body = new Reply(200, null, "application/zip", 12, new ByteArrayInputStream(new byte[0]) {
            @Override public void close() {
                closed.set(true);
            }
        });
        t.rejected("storage preflight error propagates", () -> DirectDownloader.open(c, new Net(new Checks.Fake(body)),
                "https://s2.hexrom.com/rom/fixture.zip", false, null, null, n -> {
                    throw new IOException("test");
                }, false));
        t.ok(closed.get(), "failure before reading bytes closes stream");
        t.ok(credentialEndpoint(URI.create("https://api.torbox.app/v1/api/user/me"), false)
                        && credentialEndpoint(URI.create("https://webdav.torbox.app/Folder%20One/File"), false)
                        && credentialEndpoint(URI.create("https://api.github.com/repos/chendo24/DuoDeck/releases/latest"), false)
                        && credentialEndpoint(URI.create("https://api.github.com/repos/chendo24/DuoDeck/releases/assets/1245"), false),
                "only expected account API, DAV and updater endpoints accept authentication");
        for (String path : Arrays.asList("https://example.org/v1/api/user/me", "https://api.torbox.app.example.org/v1/api/",
                "https://api.torbox.app:8443/v1/api/user/me", "http://api.torbox.app/v1/api/user/me",
                "https://guest@api.torbox.app/v1/api/user/me", "https://api.torbox.app/v1/api/../other",
                "https://api.torbox.app/v1/api/%2e%2e/other", "https://webdav.torbox.app/%2e%2e/file",
                "https://cdn.tb-cdn.io/v1/api/user/me", "https://api.github.com/repos/other/DuoDeck/releases/latest",
                "https://api.github.com/repos/chendo24/DuoDeck/releases/latest?other=1"))
            t.ok(!credentialEndpoint(URI.create(path), false), "outside the credential boundary");
        t.ok(!credentialEndpoint(URI.create("https://api.github.com/repos/chendo24/DuoDeck"), true)
                        && !credentialEndpoint(URI.create("https://webdav.torbox.app/f"), true),
                "read-only authenticated endpoints cannot POST");
    }

    void responses() throws Exception {
        String date = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC).plusSeconds(1200));
        long wait = parseRetryAfterMs(date);
        t.ok(wait > 1190000L && wait <= 1200000L && parseRetryAfterMs("1800") == 1800000L
                        && parseRetryAfterMs("-2") < 0 && parseRetryAfterMs("x") < 0
                        && parseRetryAfterMs("9223372036854775807") == 86400000L,
                "Retry-After dates, valid long waits and hostile values");
        try {
            recordHostCooldown("test.example", 503, "1200", null);
            recordHostCooldown("test.example", 429, "5", null);
            t.ok(hostCooldownRemainingMs("TEST.EXAMPLE") > 1190000L
                            && hostCooldownRemainingMs("other.example") == 0,
                    "shorter retry hints do not undo a long host-specific pause");
            t.rejected("retry is blocked at the request boundary", () -> checkHostCooldown("test.example"));
        } finally {
            clearHostCooldown("test.example");
        }
        AtomicBoolean stopped = new AtomicBoolean();
        Net.CancelScope token = Net.openCancelScope(stopped);
        try {
            Net.cancelActive(stopped);
            t.rejected("closed catalogue cancels body read", () -> Net.read(new ByteArrayInputStream(utf("abc")), 64));
        } finally {
            token.close();
        }
        t.ok(Net.currentCancel() == null && Net.read(new ByteArrayInputStream(utf("abc")), 64).length == 3,
                "unrelated requests remain usable on the same worker");
        for (String blocked : Arrays.asList("application/octet-stream", "application/zip", "image/png", "", "audio/mp3"))
            t.rejected("catalogue rejects binary MIME", () -> Web.validateBody(200, blocked, false, null));
        Web.validateBody(200, "application/json; charset=utf-8", false, null);
        Web.validateBody(200, "text/html", false, null);
        Web.validateBody(200, "image/webp", true, null);
        t.rejected("an SVG is not a decoded cover", () -> Web.validateBody(200, "image/svg+xml", true, null));
        Checks.Fake imageStart = new Checks.Fake();
        t.rejected("Web image requests also check their initial host", () ->
                new Web(new Net(imageStart)).getBytes("https://example.org/cover.png", 256));
        t.ok(imageStart.urls.isEmpty(), "unapproved image request never sends any bytes");
        t.rejected("image must not be html", () -> Web.validateBody(200, "text/html", true, null));
        t.rejected("mitigated 200 is not a working list", () -> Web.validateBody(200, "text/html", false, "challenge"));
        t.rejected("200 browser check is not a working list", () ->
                new Web(new Net(new Checks.Fake(html("<title>Just a moment...</title>"))))
                        .get("https://test.example/list"));
        Reply partial = new Reply(206, null, "application/octet-stream", 300, new InputStream() {
            @Override public int read() {
                throw new AssertionError("an unsolicited binary body was read");
            }
        });
        for (int[] shape : new int[][] {{1, 1}, {96, 8}, {96, 16}}) {
            android.graphics.Bitmap strip = android.graphics.Bitmap.createBitmap(shape[0], shape[1],
                    android.graphics.Bitmap.Config.ARGB_8888);
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            strip.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, data);
            strip.recycle();
            t.rejected("a tiny placeholder or LED strip is not a cover " + shape[0] + "x" + shape[1],
                    () -> Media.decodeBytes(data.toByteArray()));
        }
        Checks.Fake badImage = new Checks.Fake();
        t.rejected("media refuses an unapproved initial path before network work", () ->
                Media.fetchImage(badImage, URI.create("https://images.launchbox-app.com/file.zip")));
        t.ok(badImage.urls.isEmpty(), "no transport reached for invalid image");
        Checks.Fake misplaced = new Checks.Fake(new Reply(302, "/download/game.zip", "text/plain", 0,
                new ByteArrayInputStream(new byte[0])));
        t.rejected("in-host media hop must stay on an image path", () -> new Web(new Net(misplaced))
                .getBytes("https://romsfun.com/wp-content/uploads/2021/03/sample.jpg", 256));
        t.ok(misplaced.urls.size() == 1, "same-host image hop rejected before second request");
        t.ok(new Web(new Net(new Checks.Fake(partial))).get("https://test.example/list").body.isEmpty(),
                "no error/partial binary body read into catalogue parser");
        t.ok(SourceCheck.Result.from(new UnknownHostException("private.test")).text.equals("Geen verbinding")
                        && SourceCheck.Result.from(new SocketTimeoutException()).text.equals("Te traag")
                        && SourceCheck.Result.from(new Problem("HTTP 429 private.test")).text.equals("Bron is druk")
                        && !SourceCheck.Result.from(new Problem("private.test")).hint.contains("private.test"),
                "diagnostic failures distinguish DNS, timeout and quota without showing raw data");
    }

    private static SourcePage page(Checks.Fake net, String type, String system, String query, SourcePage.Cursor cursor)
            throws Exception {
        return SourcePage.read(new Net(net), type, query, Collections.singletonList(system), cursor, null);
    }

    private void pages() throws Exception {
        String cr = "<div class=\"thumbnail-home\"><a href=\"/roms/gba/fixture\">"
                + "<img src=\"https://www.consoleroms.com/img/roms/thumbs/fixture-thumb.jpg\" alt=\"Fixture\"></a></div>";
        Checks.Fake crFake = new Checks.Fake(html(cr));
        SourcePage p = page(crFake, CONSOLEROMS, "GBA", "", new SourcePage.Cursor(2, 0));
        t.ok(p.games.size() == 1 && crFake.urls.get(0).endsWith("/roms/gba/page/2"),
                "ConsoleROMs uses the actual page path and does not repeat page one");

        String hex = "<div class=\"custom-card\"><div class=\"tag\">Platform</div>"
                + "<img src=\"https://hexrom.com/images/icon/n/Fixture.jpg\" />"
                + "<h2>Fixture</h2><p>Nintendo 64</p><a href=\"https://hexrom.com/fixture/\"></a></div>";
        Checks.Fake hexFake = new Checks.Fake(html("<a href=\"https://foreign.example/page/2/?s=other\">2</a>"),
                html("<a href=\"/page/3/?s=fixture\">3</a>"), html(hex));
        SourcePage match = page(hexFake, HEXROM, "N64", "fixture", SourcePage.FIRST);
        t.ok(match.games.size() == 1 && match.next == null && hexFake.urls.size() == 3
                        && hexFake.urls.get(1).startsWith(HexRom.BASE + "/page/2/?s=fixture")
                        && hexFake.urls.get(2).startsWith(HexRom.BASE + "/page/3/?s=fixture"),
                "scoped HexRom search can pass two empty pages and only constructs first-party requests");
        Checks.Fake bounded = new Checks.Fake(html("/page/2/?s=x"), html("/page/3/?s=x"), html("/page/4/?s=x"));
        SourcePage limited = page(bounded, HEXROM, "N64", "x", SourcePage.FIRST);
        t.ok(limited.next != null && limited.next.page == 4 && limited.games.isEmpty() && bounded.urls.size() == 3,
                "scoped search is capped and retains a numeric cursor");
        String retro = "<table><tr itemscope itemtype=\"https://schema.org/VideoGame\">"
                + "<a href=\"/roms/n64/fixture-88000\"><img data-src=\"/img/screenshots/fixture-thumb.jpg\">"
                + "<span itemprop=\"name\">Fixture</span></a></tr></table>";
        Checks.Fake rsFake = new Checks.Fake(html("<a href=\"/search?currentpage=2&amp;search_term_string=fixture\">2</a>"),
                html(retro));
        SourcePage rs = page(rsFake, RETROSTIC, "N64", "fixture", SourcePage.FIRST);
        t.ok(rs.games.size() == 1 && rsFake.urls.get(1).endsWith("currentpage=2&search_term_string=fixture"),
                "Retrostic changes search page and preserves the original query");

        String single = "<li><a class='page-link bg-dark' href='/roms/n64/page/2'>2</a></li>";
        t.ok(page(new Checks.Fake(html(retro + single)), RETROSTIC, "N64", "", SourcePage.FIRST).next != null
                        && Retrostic.hasNext("<a href = \"https://www.retrostic.com/roms/gba/page/3/\">3</a>", "/roms/gba", 2),
                "Retrostic accepts both single and double quotes as served on real pages");
        for (String wrong : Arrays.asList("<a href='https://other.example/roms/n64/page/2'>",
                "<a href='/roms/n64/page/20'>", "<a href='/roms/gba/page/2'>",
                "<a data-href='/roms/n64/page/2'>", "<script>let url = '/roms/n64/page/2'</script>"))
            t.ok(!Retrostic.hasNext(wrong, "/roms/n64", 1), "only an actual next link for this console counts");

        for (String code : Arrays.asList("3DO", "Jaguar", "AtariST", "CDi", "CPS1", "CPS2", "CPS3", "Naomi",
                "NGP", "X68000", "VB", "WS", "WSC", "ZX")) {
            String slug = Retrostic.SCOPES.get(code);
            String link = "/roms/" + slug + "/page/2";
            Checks.Fake fixture = new Checks.Fake(html(retro + retro.replace("/n64/", "/" + slug + "/")
                    + "<a href=\"" + link + "\">2</a>"), html(retro.replace("/n64/", "/" + slug + "/")));
            SourcePage start = page(fixture, RETROSTIC, code, "", SourcePage.FIRST);
            t.ok(Systems.hasFolder(code) && start.games.size() == 1 && start.next != null
                            && code.equals(start.games.get(0).system)
                            && page(fixture, RETROSTIC, code, "", start.next).next == null
                            && fixture.urls.get(1).equals(Retrostic.BASE + link),
                    "Retrostic explicit ES-DE scope and final page for " + code);
        }
        String wiiUCard = "<a href=\"https://romspure.cc/roms/nintendo-wii-u/fixture/\">"
                + "<img alt=\"Item U\"/></a>";
        String wii = wiiUCard.replace("nintendo-wii-u", "nintendo-wii");
        List<Offer> items = RomsPure.parseBrowseHtml(wiiUCard + wii, "WiiU", "wii-u");
        t.ok(items.size() == 1 && items.get(0).system.equals("WiiU")
                && items.get(0).key.equals("/roms/nintendo-wii-u/fixture/")
                && RomsPure.parseBrowseHtml(wiiUCard, "Wii", "wii-u").isEmpty(),
                "Wii U uses its card alias without accepting original Wii results");
        String rp = "{\"success\":true,\"data\":{\"results\":[{\"id\":22,\"title\":\"Item U\","
                + "\"permalink\":\"https://romspure.cc/roms/nintendo-wii-u/item/\",\"console\":\"Wii U\"}]}}";
        t.ok(RomsPure.parseSearchJson(rp, "WiiU").size() == 1 && RomsPure.parseSearchJson(rp, "Wii").isEmpty(),
                "Wii U search path is unambiguous");
        for (String invalid : Arrays.asList(rp.replace("romspure.cc", "foreign.example"),
                rp.replace("/roms/", "/download/"), rp.replace("item/", "item%252fmore/"),
                rp.replace("item/", "item/?token=bad")))
            t.ok(RomsPure.parseSearchJson(invalid, null).isEmpty(), "ignore a misplaced search entry");

        URI metadata = URI.create("https://archive.org/metadata/audit-set/files");
        t.ok("www.archive.org".equals(InternetArchive.metadataHop(metadata,
                "https://www.archive.org/metadata/audit-set/files").getHost()),
                "archive metadata may stay at the same path on the trusted alias");
        for (String invalid : Arrays.asList("/download/audit-set/item.zip", "/metadata/another/files",
                "https://example.org/metadata/audit-set/files", "/metadata/audit-set/files?extra=yes"))
            t.rejected("archive metadata never follows a redirect into a different item or attachment",
                    () -> InternetArchive.metadataHop(metadata, invalid));
        String record = "{\"result\":[{\"name\":\"One.zip\",\"private\":true},"
                + "{\"name\":\"Two.zip\",\"private\":\"true\"},{\"name\":\"Three.zip\",\"private\":1},"
                + "{\"name\":\"Four.zip\",\"access-restricted-item\":true},{\"name\":\"../Other.zip\"},"
                + "{\"name\":\"%2Ffolder.zip\"},{\"name\":\".hidden/Game.zip\"},{\"name\":\"foo\\\\foo.zip\"},"
                + "{\"name\":\"Bad.zip\",\"size\":0},{\"name\":\"Wrong.zip\",\"size\":{}},"
                + "{\"name\":\"Allowed.zip\",\"source\":\"original\",\"private\":false,\"size\":100,\"sha1\":\"bad\"}]}";
        InternetArchive.trimCache();
        List<InternetArchive.IaFile> publicFiles = InternetArchive.fetchCollectionFiles(
                new Net(new Checks.Fake(Checks.json(record))), "audit-set", null);
        t.ok(publicFiles.size() == 1 && publicFiles.get(0).name.equals("Allowed.zip")
                        && publicFiles.get(0).sha1.isEmpty() && publicFiles.get(0).bytes == 100,
                "restricted, misplaced or malformed archive members do not hide a valid neighbour");
        StringBuilder ia = new StringBuilder("{\"result\":[");
        for (int i = 0; i < 65; i++)
            ia.append(i == 0 ? "" : ",").append("{\"name\":\"Demo ").append(i + 100)
                    .append(" (USA).zip\",\"source\":\"original\",\"size\":\"32\"}");
        InternetArchive.trimCache();
        String catalogue = ia.append("]}").toString();
        Checks.Fake iaFake = new Checks.Fake(Checks.json(catalogue), Checks.json(catalogue));
        SourcePage first = page(iaFake, IA, "N64", "", SourcePage.FIRST);
        SourcePage last = page(iaFake, IA, "N64", "", first.next);
        t.ok(first.games.size() == 60 && last.games.size() == 5 && last.next == null && iaFake.urls.size() == ArchiveSets.SYSTEMS.get("N64").size()
                        && first.totalTitles == 65 && last.totalTitles == 65,
                "Internet Archive exposes the rest of a cached collection on page two without refetching");
        t.rejected("fresh diagnostics must not present cached IA data as live", () ->
                SourceCheck.read(new Net((u, key, type, body) -> new Reply(503, null, "application/json", 0,
                        new ByteArrayInputStream(new byte[0]))), IA, "N64"));
        t.ok(page(iaFake, IA, "N64", "", first.next).games.size() == 5,
                "failed diagnostic leaves a good list untouched");

        String item = "<div class=\"item\"><details data-name=\"Example (USA).zip\"><summary>Example (USA)</summary>"
                + "<p><a href=\"/download/nintendo-gameboy-advance/Example%20%28USA%29.zip\">download</a> "
                + "(<span>2.0m, 1 DLs</span>)</p></details></div>";
        StringBuilder edge = new StringBuilder("<div class=\"grid\">");
        for (int i = 0; i < 63; i++)
            edge.append(item.replace("Example", "Example" + i));
        edge.append("</div>");
        EdgeEmu.trimCache();
        Checks.Fake edgeFake = new Checks.Fake(html(edge.toString()), html("<div class=\"grid\">" + item + "</div>"));
        SourcePage a = page(edgeFake, EDGEEMU, "GBA", "", SourcePage.FIRST);
        SourcePage b = page(edgeFake, EDGEEMU, "GBA", "", a.next);
        SourcePage d = page(edgeFake, EDGEEMU, "GBA", "", b.next);
        t.ok(a.games.size() == 60 && a.next.page == 1 && a.next.offset == 60 && b.games.size() == 3
                        && b.next.page == 2 && d.games.size() == 1 && edgeFake.urls.size() == 2
                        && edgeFake.urls.get(1).endsWith("/nintendo-gameboy-advance/1"),
                "Edge Emulation exhausts a long letter before proceeding to the next section");
        t.ok(EdgeEmu.parseItems(edge.toString(), "GB").isEmpty(), "an Edge row from another console cannot be relabelled");
        String row = "<details open data-name=\"testone\"><summary>Fixture One</summary>"
                + "<td>Genre</td><td>Run</td><img class=\"screenshot\" src=\"/img/snap/testone.png\"></details>";
        MdkArcade.trimCache();
        Checks.Fake mdk = new Checks.Fake(html(row + "<a href=\"/browse/s/2\">Next</a>"),
                html(row.replace("one", "two").replace("One", "Two")));
        SourcePage m = page(mdk, MDK, "MAME", "", SourcePage.FIRST);
        SourcePage n = page(mdk, MDK, "MAME", "", m.next);
        t.ok(n.games.size() == 1 && n.next.page == 2 && n.next.offset == 0 && mdk.urls.get(1).endsWith("/browse/s/2"),
                "MDK follows the second page within the same letter");

        String card = "<article class=\"gcard\"><a href=\"https://ps2chd.com/action/fixture\">"
                + "<span class=\"size\">1.1GB</span><h3 class=\"gt\">Fixture</h3></a></article>";
        Ps2Chd.trimCache();
        Checks.Fake pc = new Checks.Fake(html(card), html(card));
        t.ok(page(pc, PS2CHD, "PS2", "", new SourcePage.Cursor(2, 0)).games.size() == 1
                        && pc.urls.get(0).endsWith("/games/2"),
                "PS2 CHD uses the numbered game list");
        Ps2Chd.fetchPageCached(new Net(pc), 1);
        Checks.Fake online = new Checks.Fake(html(card));
        SourceCheck.Result r = SourceCheck.read(new Net(online), PS2CHD, "PS2");
        t.ok(r.state == SourceCheck.OK && r.text.startsWith("1 titel op p. 1 · ") && online.urls.size() == 1
                        && online.urls.get(0).endsWith("/games") && online.bearers.get(0) == null,
                "health check bypasses a warm cache and sends exactly one anonymous request to a game listing");
        Checks.Fake skip = new Checks.Fake();
        t.ok(SourceCheck.read(new Net(skip), PS2CHD, "GBA").state == SourceCheck.SKIP && skip.urls.isEmpty()
                        && SourceCheck.target(PS2CHD, "PS2", Arrays.asList("GB", "NES")).isEmpty()
                        && "DS".equals(SourceCheck.target(BLUEROMS, "DS", Arrays.asList("GBA", "DS"))),
                "health check uses a visible console only, preferring the current one and skipping incompatible sources");
        t.ok(page(skip, PS2CHD, "PS2", "", new SourcePage.Cursor(0, 0)).games.isEmpty()
                        && page(skip, PS2CHD, "PS2", "", new SourcePage.Cursor(1, -1)).games.isEmpty()
                        && page(skip, PS2CHD, "PS2", "", null).games.isEmpty() && skip.urls.isEmpty(),
                "invalid page state never does network work");
        String json = "{\"results\":[{\"title\":\"Fixture\", \"href\":\"https://ps2chd.com/action/fixture\"},"
                + "{\"title\":\"Fixture\", \"href\":\"https://foreign.example/action/fixture\"},"
                + "{\"title\":\"Fixture\", \"href\":\"https://ps2chd.com/download/x\"},"
                + "{\"title\":\"Other\", \"href\":\"https://ps2chd.com/action/other\"}]}";
        t.ok(Ps2Chd.searchResults(json, "fixture").size() == 1, "PS2 search enforces query, endpoint and game path");
        t.rejected("deep search response is rejected", () -> Ps2Chd.searchResults("[".repeat(128), "x"));
    }
}
