package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Contracts for the unified ROM source layer, hardened Web session, LaunchBox free metadata & regression fixes. */
final class RomSourcesChecks {
    final Checks t;

    RomSourcesChecks(Checks tests) {
        t = tests;
    }

    private static Net.Reply html(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        return new Net.Reply(200, null, "text/html; charset=utf-8", bytes.length, new ByteArrayInputStream(bytes));
    }

    private static Net.Reply json(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        return new Net.Reply(200, null, "application/json; charset=utf-8", bytes.length, new ByteArrayInputStream(bytes));
    }

    void unit(Context c) throws Exception {
        // 1. Registry: one place owns names, IDs (all colon-suffixed), roles and order for all 7 built-in sources.
        t.ok(RomSources.SPECS.size() == 7
                        && "blueroms".equals(RomSources.SPECS.get(0).type) && "blueroms:".equals(RomSources.id(RomSources.SPECS.get(0).type))
                        && "romsfun".equals(RomSources.SPECS.get(1).type) && "romsfun:".equals(RomSources.id(RomSources.SPECS.get(1).type))
                        && "Primair".equals(RomSources.SPECS.get(1).role)
                        && "hexrom".equals(RomSources.SPECS.get(2).type) && "hexrom:".equals(RomSources.id(RomSources.SPECS.get(2).type))
                        && "consoleroms".equals(RomSources.SPECS.get(3).type) && "consoleroms:".equals(RomSources.id(RomSources.SPECS.get(3).type))
                        && "retrostic".equals(RomSources.SPECS.get(4).type) && "retrostic:".equals(RomSources.id(RomSources.SPECS.get(4).type))
                        && "ps2chd".equals(RomSources.SPECS.get(5).type) && "ps2chd:".equals(RomSources.id(RomSources.SPECS.get(5).type))
                        && "internetarchive".equals(RomSources.SPECS.get(6).type) && "internetarchive:".equals(RomSources.id(RomSources.SPECS.get(6).type))
                        && "Fallback".equals(RomSources.SPECS.get(6).role)
                        && !RomSources.is("edgeemu")
                        && !DirectDownloader.isAllowedDirectHost("edgeemu.net")
                        && Catalog.RETIRED_BUILTIN.contains("edgeemu"),
                "source registry lists all seven built-in catalogues with colon IDs in priority order and retires edgeemu");
        List<org.json.JSONObject> legacyDropped = new ArrayList<>();
        List<Catalog.Source> migratedSources = Catalog.loadSources(
                "[{\"type\":\"blueroms\",\"name\":\"BlueRoms\"},{\"type\":\"edgeemu\",\"name\":\"Edge Emulation\"}]",
                legacyDropped);
        t.ok(migratedSources.size() == 1 && "blueroms".equals(migratedSources.get(0).type) && legacyDropped.isEmpty(),
                "Catalog.loadSources silently retires saved edgeemu entries without polluting legacySources");
        t.ok(RomSources.supported(RomSources.ROMSFUN, "GBA") && RomSources.supported(RomSources.HEXROM, "N64")
                        && RomSources.supported(RomSources.IA, "SNES") && !RomSources.supported(RomSources.ROMSFUN, "UnknownSystem"),
                "registry routes each source to its own supported-system table");

        // 2. ROMSFUN catalogue: single-call _embedded media + class_list genres/publisher, AND fallback media lookup.
        String rfList = "[{\"id\":123,\"slug\":\"pokemon-emerald\",\"link\":\"https://romsfun.com/roms/game-boy-advance/pokemon-emerald\","
                + "\"title\":{\"rendered\":\"Pokemon Emerald &#8211; USA\"},\"featured_media\":55,\"console\":[4]}]";
        String rfMedia = "[{\"id\":55,\"source_url\":\"https://romsfun.com/wp-content/uploads/2024/01/pokemon-emerald.jpg\"}]";
        Checks.Fake rfSearch = new Checks.Fake(json(rfList), json(rfMedia));
        List<RomSources.Offer> rf = RomsFun.search(new Net(rfSearch), "pokemon", "GBA");
        t.ok(rf.size() == 1 && "Pokemon Emerald – USA".equals(rf.get(0).title) && "GBA".equals(rf.get(0).system)
                        && "pokemon-emerald-123".equals(rf.get(0).key)
                        && "https://romsfun.com/wp-content/uploads/2024/01/pokemon-emerald.jpg".equals(rf.get(0).cover)
                        && rfSearch.urls.get(0).contains("console=4") && rfSearch.urls.get(0).contains("search=pokemon")
                        && rfSearch.urls.get(0).contains("search_columns=post_title")
                        && rfSearch.urls.get(0).contains("orderby=id&order=asc")
                        && rfSearch.urls.get(0).contains("_embed=wp:featuredmedia")
                        && rfSearch.urls.get(1).contains("include=55") && rfSearch.urls.size() == 2,
                "ROMSFUN search queries post_title in id-asc order and falls back to media lookup when _embedded is absent");

        String rfEmbed = "[{\"id\":124,\"slug\":\"metroid-fusion\",\"link\":\"https://romsfun.com/roms/game-boy-advance/metroid-fusion\","
                + "\"title\":{\"rendered\":\"Metroid Fusion\"},\"featured_media\":88,\"console\":[4],"
                + "\"class_list\":[\"roms\",\"genre-action\",\"genre-adventure\",\"pub-nintendo\"],"
                + "\"_embedded\":{\"wp:featuredmedia\":[{\"source_url\":\"https://romsfun.com/wp-content/uploads/2024/02/metroid-fusion.jpg\"}]}}]";
        Checks.Fake rfEmbedFake = new Checks.Fake(json(rfEmbed));
        List<RomSources.Offer> rfE = RomsFun.search(new Net(rfEmbedFake), "metroid", "GBA");
        t.ok(rfE.size() == 1 && rfEmbedFake.urls.size() == 1
                        && "https://romsfun.com/wp-content/uploads/2024/02/metroid-fusion.jpg".equals(rfE.get(0).cover)
                        && "Action, Adventure".equals(rfE.get(0).genre)
                        && "Nintendo".equals(rfE.get(0).publisher),
                "ROMSFUN _embedded resolves cover, genres and publisher in a single HTTP request");

        // ROMSFUN falls back once without search_columns=post_title when page 1 title search has 0 matches
        Checks.Fake rfFallbackFake = new Checks.Fake(json("[]"), json(rfEmbed));
        List<RomSources.Offer> rfFb = RomsFun.search(new Net(rfFallbackFake), "samus", "GBA", 1);
        t.ok(rfFb.size() == 1 && rfFallbackFake.urls.size() == 2
                        && rfFallbackFake.urls.get(0).contains("search_columns=post_title")
                        && !rfFallbackFake.urls.get(1).contains("search_columns=post_title"),
                "ROMSFUN falls back once to full-text search when page-1 title search returns empty");

        // ROMSFUN stably ranks official retail titles and region-tagged releases ahead of pure hacks/homebrew
        String rfRankJson = "["
                + "{\"id\":10,\"slug\":\"mario-kaizo\",\"link\":\"https://romsfun.com/roms/nintendo-64/mario-kaizo\","
                + "\"title\":{\"rendered\":\"Super Mario 64 Kaizo\"},\"featured_media\":0,\"console\":[9],"
                + "\"class_list\":[\"roms\",\"type-hack\"]},"
                + "{\"id\":20,\"slug\":\"super-mario-64-mix\",\"link\":\"https://romsfun.com/roms/nintendo-64/super-mario-64-mix\","
                + "\"title\":{\"rendered\":\"Super Mario 64 Mix\"},\"featured_media\":0,\"console\":[9],"
                + "\"class_list\":[\"roms\",\"region-usa\",\"type-hack\"]},"
                + "{\"id\":30,\"slug\":\"super-mario-64\",\"link\":\"https://romsfun.com/roms/nintendo-64/super-mario-64\","
                + "\"title\":{\"rendered\":\"Super Mario 64\"},\"featured_media\":0,\"console\":[9],"
                + "\"class_list\":[\"roms\",\"region-usa\"]}"
                + "]";
        List<RomSources.Offer> rfRanked = RomsFun.search(new Net(new Checks.Fake(json(rfRankJson))), "super mario 64", "N64");
        t.ok(rfRanked.size() == 3
                        && "Super Mario 64".equals(rfRanked.get(0).title)
                        && "Super Mario 64 Mix".equals(rfRanked.get(1).title)
                        && "Super Mario 64 Kaizo".equals(rfRanked.get(2).title),
                "ROMSFUN ranks official retail games first, region-tagged variants second, and pure hacks last without hiding them");

        Checks.Fake rfPage = new Checks.Fake(json("[]"));
        RomsFun.search(new Net(rfPage), "", "GBA", 2);
        t.ok(rfPage.urls.get(0).contains("console=4") && rfPage.urls.get(0).contains("page=2")
                        && rfPage.urls.get(0).contains("orderby=id&order=asc")
                        && !rfPage.urls.get(0).contains("search_columns="),
                "ROMSFUN shelf paging keeps the console filter and requests original catalog entries first");

        // ROMSFUN download: main page -> public variant -> ticket -> signed link, AND SSRF rejection on evil data-ajax-url.
        String main = "<a href=\"https://romsfun.com/download/pokemon-emerald-123/456\">Pokemon Emerald (USA)</a>";
        String variant = "<button data-rf-key=\"abc\" data-ajax-url=\"https://romsfun.com/wp-admin/admin-ajax.php\" data-countdown=\"0\">Download</button>";
        Checks.Fake rfResolve = new Checks.Fake(html(main), html(variant),
                json("{\"success\":true,\"data\":{\"ticket\":\"t1\",\"wait\":0}}"),
                json("{\"success\":true,\"data\":{\"download_url\":\"https://sto.romsfast.com/roms/pokemon-emerald.zip\"}}"));
        Catalog.Game rfGame = rf.get(0).game();
        String rfUrl = RomSources.resolveDownload(new Net(rfResolve), rfGame);
        t.ok("https://sto.romsfast.com/roms/pokemon-emerald.zip".equals(rfUrl)
                        && rfResolve.urls.get(0).equals("https://romsfun.com/download/pokemon-emerald-123")
                        && rfResolve.urls.get(1).equals("https://romsfun.com/download/pokemon-emerald-123/456")
                        && rfResolve.forms.get(2).contains("action=k_get_download")
                        && rfResolve.forms.get(3).contains("ticket=t1"),
                "ROMSFUN resolves the public variant through ticket and signed-link requests");

        t.ok(RomsFun.isDownloadHost("sto.romsfast.com") && RomsFun.isDownloadHost("statics.romsfun.com")
                        && !RomsFun.isDownloadHost("evil.romsfun.com")
                        && DirectDownloader.isAllowedDirectHost("statics.romsfun.com")
                        && !DirectDownloader.isAllowedDirectHost("evil.romsfun.com"),
                "ROMSFUN and DirectDownloader allowlist both sto.romsfast.com and statics.romsfun.com without wildcards");

        String evilVariant = "<button data-rf-key=\"abc\" data-ajax-url=\"https://evil.example/wp-admin/admin-ajax.php\" data-countdown=\"0\">Download</button>";
        t.rejected("ROMSFUN rejects off-host data-ajax-url (SSRF protection)",
                () -> RomSources.resolveDownload(new Net(new Checks.Fake(html(main), html(evilVariant))), rf.get(0).game()));

        // 3. TLS certificate error detection & Dutch user-facing message (without misclassifying Wi-Fi drops).
        javax.net.ssl.SSLHandshakeException expiredTls = new javax.net.ssl.SSLHandshakeException("Chain validation failed");
        expiredTls.initCause(new java.security.cert.CertificateExpiredException("NotAfter expired"));
        javax.net.ssl.SSLHandshakeException droppedTls = new javax.net.ssl.SSLHandshakeException("Connection reset");
        droppedTls.initCause(new java.net.SocketException("Connection reset by peer"));
        t.ok(Net.message(expiredTls).contains("certificaat")
                        && Net.message(new javax.net.ssl.SSLPeerUnverifiedException("Hostname mismatch")).contains("certificaat")
                        && !Net.message(new javax.net.ssl.SSLHandshakeException("Handshake failed")).contains("certificaat")
                        && !Net.message(droppedTls).contains("certificaat"),
                "Net.message blames the certificate only when the certificate was turned down");

        // 4. Internet Archive: streaming /metadata/<id>/files parser, [BIOS] filter, clean title + Libretro cover + cache.
        InternetArchive.trimCache();
        String ia = "{\"result\":[{\"name\":\"Super Mario Bros. (USA).zip\",\"source\":\"original\",\"size\":\"40960\","
                + "\"md5\":\"0123456789abcdef0123456789abcdef\",\"crc32\":\"deadbeef\","
                + "\"sha1\":\"0123456789abcdef0123456789abcdef01234567\"},"
                + "{\"name\":\"[BIOS] NES Test (USA).zip\",\"source\":\"original\",\"size\":\"1024\"},"
                + "{\"name\":\"Super Mario Bros. (USA).zip\",\"source\":\"derivative\",\"size\":\"1\"},"
                + "{\"name\":\"_meta.xml\",\"source\":\"original\",\"size\":\"1\"}]}";
        Checks.Fake iaFake = new Checks.Fake(json(ia));
        List<RomSources.Offer> iaOffers = InternetArchive.search(new Net(iaFake), "mario", "NES");
        t.ok(iaOffers.size() == 1 && "Super Mario Bros.".equals(iaOffers.get(0).title)
                        && "USA".equals(iaOffers.get(0).region)
                        && iaOffers.get(0).cover.startsWith("https://raw.githubusercontent.com/libretro-thumbnails/")
                        && iaOffers.get(0).bytes == 40960
                        && "0123456789abcdef0123456789abcdef".equals(iaOffers.get(0).md5)
                        && "deadbeef".equals(iaOffers.get(0).crc32)
                        && "0123456789abcdef0123456789abcdef01234567".equals(iaOffers.get(0).sha1)
                        && "https://archive.org/download/No-Intro_NES/Super%20Mario%20Bros.%20%28USA%29.zip".equals(iaOffers.get(0).downloadUrl)
                        && iaFake.urls.get(0).endsWith("/metadata/No-Intro_NES/files"),
                "Internet Archive streams /metadata/<id>/files, filters [BIOS]/derivatives, parses clean metadata & Libretro cover");
        List<RomSources.Offer> cached = InternetArchive.search(new Net(new Checks.Fake()), "mario", "NES");
        t.ok(cached.size() == 1, "Internet Archive metadata is reused from the bounded cache");

        SharedPreferences mirrorPrefs = c.getSharedPreferences("romsources-mirror", Context.MODE_PRIVATE);
        mirrorPrefs.edit().clear()
                .putBoolean("on." + ConsoleRoms.ID, false)
                .putBoolean("on." + Ps2Chd.ID, false)
                .putBoolean("on." + Retrostic.ID, false)
                .putBoolean("on." + HexRom.ID, false)
                .putBoolean("on." + RomsFun.ID, false)
                .putBoolean("on." + InternetArchive.ID, true).commit();
        BackgroundRunner.ResolvedDirect mirror = BackgroundRunner.findDirectMirror(c, new Net(new Checks.Fake()),
                mirrorPrefs, "Super Mario Bros.", "NES", null);
        t.ok(mirror != null && "Internet Archive".equals(mirror.sourceName)
                        && "https://archive.org/download/No-Intro_NES/Super%20Mario%20Bros.%20%28USA%29.zip".equals(mirror.url),
                "BlueRoms magnet fallback uses Internet Archive with colon-suffixed preference key");

        // 5. Shared offer round-trip through the persistent download queue (including region/crc32/md5/sha1/pinned).
        Catalog.Game offerGame = iaOffers.get(0).game();
        DownloadQueue.Entry entry = DownloadQueue.Entry.fromGame(offerGame, offerGame.title, offerGame.system,
                offerGame.key(), DownloadMethod.AUTO, false, "");
        DownloadQueue.Entry roundTripped = DownloadQueue.Entry.fromJson(entry.toJson());
        Catalog.Game restored = roundTripped.toDisplayGame();
        t.ok("romsource".equals(roundTripped.kind) && "internetarchive".equals(roundTripped.arg1)
                        && roundTripped.arg2.equals(iaOffers.get(0).key)
                        && "USA".equals(roundTripped.region) && "deadbeef".equals(roundTripped.crc32)
                        && "0123456789abcdef0123456789abcdef".equals(roundTripped.md5)
                        && !roundTripped.pinned && !restored.gekozen
                        && restored.offer != null && "USA".equals(restored.region)
                        && "deadbeef".equals(restored.crc32) && "0123456789abcdef0123456789abcdef01234567".equals(restored.sha1),
                "ROM source offers preserve region, CRC32, MD5, SHA-1 and unpinned flag across DownloadQueue JSON round-trip");
        offerGame.gekozen = true;
        DownloadQueue.Entry pinnedEntry = DownloadQueue.Entry.fromGame(offerGame, offerGame.title, offerGame.system,
                offerGame.key(), DownloadMethod.AUTO, false, "");
        org.json.JSONObject pinnedJson = pinnedEntry.toJson();
        DownloadQueue.Entry pinnedBack = DownloadQueue.Entry.fromJson(pinnedJson);
        org.json.JSONObject legacyJson = pinnedEntry.toJson();
        legacyJson.remove("pinned");
        t.ok(pinnedEntry.pinned && pinnedJson.optBoolean("pinned", false)
                        && pinnedBack.pinned && pinnedBack.toDisplayGame().gekozen
                        && pinnedEntry.withPaused(true, 128L).pinned
                        && pinnedEntry.withId("other-id").pinned
                        && pinnedEntry.withTorBoxRef(new Box.Ref(false, 99L)).pinned
                        && !DownloadQueue.Entry.fromJson(legacyJson).pinned,
                "DownloadQueue.Entry.pinned round-trips through JSON, helpers and toDisplayGame with safe false default");
        offerGame.gekozen = false;

        // Box.submit MUST reject direct ROM-site CDN URLs before touching TorBox API (prevents TorBox-on-ROMSFUN bug)
        String[] directCdnUrls = {
                "https://sto.romsfast.com/PS2/gta-sa.zip",
                "https://statics.romsfun.com/PS2/gta-sa.7z",
                "https://s1.hexrom.com/rom/ps2/gta-sa.zip",
                "https://downloads.consoleroms.com/roms/gta-sa.zip",
                "https://downloads.retrostic.com/roms/gta-sa.zip",
                "https://download.ps2chd.com/chdps2emu/gta-sa.chd",
                "https://archive.org/download/No-Intro_NES/game.zip",
                "https://ia800100.us.archive.org/1/items/No-Intro_NES/game.zip"
        };
        for (String cdnUrl : directCdnUrls) {
            Checks.Fake noCall = new Checks.Fake();
            t.rejected("Box.submit blocks direct ROM CDN URL (" + cdnUrl + ")",
                    () -> new Box(new Net(noCall), Checks.FAKE).submit(cdnUrl, null));
            t.ok(noCall.urls.isEmpty(), "Box.submit never contacts TorBox API for direct ROM CDN URL (" + cdnUrl + ")");
        }

        // findFastDirectMirrors races Tier-0/1 ONLY and never falls into Tier-2 (ROMSFUN/IA)
        List<BackgroundRunner.ResolvedDirect> fastOnlyEmpty = BackgroundRunner.findFastDirectMirrors(
                c, new Net(new Checks.Fake()), mirrorPrefs, "Super Mario Bros.", "NES", "Super Mario Bros.",
                RegionPref.AUTO, null, "");
        t.ok(fastOnlyEmpty.isEmpty(),
                "findFastDirectMirrors ignores Tier-2 Internet Archive when Tier-0/1 sources are disabled");
        SharedPreferences ps2FastPrefs = c.getSharedPreferences("romsources-fast-ps2", Context.MODE_PRIVATE);
        ps2FastPrefs.edit().clear()
                .putBoolean("on." + Ps2Chd.ID, true)
                .putBoolean("on." + ConsoleRoms.ID, false)
                .putBoolean("on." + HexRom.ID, false)
                .putBoolean("on." + Retrostic.ID, false)
                .putBoolean("on." + RomsFun.ID, true)
                .putBoolean("on." + InternetArchive.ID, false).commit();
        Checks.Fake ps2FastFake = new Checks.Fake(
                html("<article class=\"gcard\"><a href=\"https://ps2chd.com/action/gta-sa\">"
                        + "<span class=\"size\">2.4GB</span><h3 class=\"gt\">Grand Theft Auto: San Andreas</h3></a></article>"),
                html("<article class=\"gcard\"></article>"),
                html("<a href=\"https://download.ps2chd.com/chdps2emu/gta-sa.chd\">Download</a>"));
        List<BackgroundRunner.ResolvedDirect> fastPs2 = BackgroundRunner.findFastDirectMirrors(
                c, new Net(ps2FastFake), ps2FastPrefs, "Grand Theft Auto: San Andreas", "PS2",
                "Grand Theft Auto: San Andreas", RegionPref.AUTO, null, "");
        t.ok(fastPs2.size() == 1 && Ps2Chd.NAME.equals(fastPs2.get(0).sourceName) && fastPs2.get(0).isChd()
                        && ps2FastFake.urls.stream().noneMatch(u -> u.contains("romsfun.com")),
                "findFastDirectMirrors finds PS2 CHD ready-to-play .chd without querying Tier-2 ROMSFUN");
        ps2FastPrefs.edit().clear().commit();

        Catalog.Game oud = DownloadQueue.Entry.fromJson(entry.toJson().put("arg1", "edgeemu")).toDisplayGame();
        t.ok(oud.offer == null && !oud.available() && oud.title.equals(restored.title),
                "an old download from a source that was dropped offers nothing, so its page asks the other sources");
        t.ok(RomSources.resolveDownload(new Net(new Checks.Fake()), offerGame).equals(iaOffers.get(0).downloadUrl),
                "Internet Archive offers resolve without another network request");

        // 6. LaunchBox GamesDB free metadata engine (search matcher + __NUXT_DATA__ parser + URL validation + disk cache).
        String lbSearchHtml = "<a href=\"/games/details/999-super-mario-world-hack\"><div class=\"card-body\">"
                + "<h3>Super Mario World (Kaizo Hack)</h3><p>Super Nintendo Entertainment System</p></div></a>"
                + "<a href=\"/games/details/132-super-mario-world\"><div class=\"card-body\">"
                + "<h3>Super Mario World</h3><p>Super Nintendo Entertainment System</p></div></a>"
                + "<a href=\"/games/details/555-super-mario-world-2\"><div class=\"card-body\">"
                + "<h3>Super Mario World 2: Yoshi's Island</h3><p>Super Nintendo Entertainment System</p></div></a>";
        String lbNuxt = "<html><head><script type=\"application/json\" id=\"__NUXT_DATA__\">"
                + "[{\"data\":1},{\"game\":2},{\"overview\":3,\"releaseDate\":4,\"communityRating\":5,\"totalVotes\":6,"
                + "\"gameDevelopers\":7,\"gamePublishers\":10,\"gameGenres\":13,\"gameImages\":18},"
                + "\"Mario and Luigi travel to Dinosaur Land to rescue Princess Toadstool.\","
                + "\"1990-11-21T00:00:00Z\",4.6,42,"
                + "[8],{\"name\":9},\"Nintendo EAD\","
                + "[11],{\"name\":12},\"Nintendo\","
                + "[14,16],{\"name\":15},\"Platform\",{\"name\":17},\"Action\","
                + "[19,23,27],"
                + "{\"imageTypeName\":20,\"imageFileName\":21,\"regionName\":22},\"Box - Front\",\"box-front.jpg\",\"North America\","
                + "{\"imageTypeName\":24,\"imageFileName\":25,\"regionName\":26},\"Box - Back\",\"box-back.jpg\",\"North America\","
                + "{\"imageTypeName\":28,\"imageFileName\":29,\"regionName\":30},\"Screenshot - Gameplay\",\"shot1.png\",\"North America\"]"
                + "</script></head></html>";
        Checks.Fake lbFake = new Checks.Fake(html(lbSearchHtml), html(lbNuxt));
        BlueRoms.Details lb = LaunchBoxMeta.lookup(new Net(lbFake), "SNES", "Super Mario World");
        t.ok(lb != null
                        && "Platform, Action".equals(lb.genre)
                        && "Nintendo EAD".equals(lb.developer)
                        && "Nintendo".equals(lb.publisher)
                        && "1990-11-21".equals(lb.date)
                        && "9.2".equals(lb.score)
                        && lb.overview.contains("Dinosaur Land")
                        && lb.covers.contains("https://images.launchbox-app.com/box-front.jpg")
                        && lb.covers.contains("https://images.launchbox-app.com/box-back.jpg")
                        && lb.screenshots.contains("https://images.launchbox-app.com/shot1.png")
                        && lbFake.urls.get(1).equals("https://gamesdb.launchbox-app.com/games/details/132-super-mario-world"),
                "LaunchBoxMeta matches exact SNES game (ignoring hacks & sequels) and parses full __NUXT_DATA__ metadata"
                        + (lb == null ? " [lb=null urls=" + lbFake.urls + "]"
                                : " [genre=" + lb.genre + " dev=" + lb.developer + " pub=" + lb.publisher
                                        + " date=" + lb.date + " score=" + lb.score
                                        + " covers=" + lb.covers + " shots=" + lb.screenshots + "]"));

        t.ok(LaunchBoxMeta.picture("https://images.launchbox-app.com/abc.jpg")
                        && !LaunchBoxMeta.picture("https://evil.example/abc.jpg")
                        && Media.validate("https://images.launchbox-app.com/abc.jpg") != null
                        && Media.validate("https://romsfun.com/wp-content/uploads/2024/01/cover.jpg") != null,
                "Media.validate accepts allowlisted LaunchBox and ROMSFUN cover URLs and rejects off-host URLs");

        LaunchBoxMeta.putCached(c, "SNES supermarioworld", lb);
        BlueRoms.Details lbCached = LaunchBoxMeta.getCached(c, "SNES supermarioworld");
        t.ok(lbCached != null && "9.2".equals(lbCached.score) && "Nintendo EAD".equals(lbCached.developer)
                        && lbCached.overview.contains("Dinosaur Land"),
                "LaunchBoxMeta persistent disk cache round-trips metadata cleanly");

        // 7. Web session security: redirect allowlist + cross-host cookie isolation + cross-origin 307 POST block.
        Checks.Fake ssrfFake = new Checks.Fake(new Net.Reply(302, "https://evil.example/secret", "text/plain", 0,
                new ByteArrayInputStream(new byte[0])));
        Web guardedWeb = new Web(new Net(ssrfFake), Web.BROWSER_UA, h -> "romsfun.com".equals(h));
        t.rejected("Web blocks redirect to host outside allowHost predicate",
                () -> guardedWeb.get("https://romsfun.com/start", null));

        Checks.Fake post307Fake = new Checks.Fake(new Net.Reply(307, "https://other.romsfun.com/leak", "text/plain", 0,
                new ByteArrayInputStream(new byte[0])));
        Web post307Web = new Web(new Net(post307Fake), Web.BROWSER_UA, h -> h.endsWith("romsfun.com"));
        t.rejected("Web blocks cross-origin 307 POST redirect",
                () -> post307Web.post("https://romsfun.com/form", "a=1", "https://romsfun.com/"));

        // 8. Regression checks: OwnedRoms, Doos, DecorTocht, Guide language/region/version parsing.
        t.ok(OwnedRoms.titleKey("Pokemon - Emerald Version (USA, Europe).gba")
                        .equals(OwnedRoms.titleKey("Pokemon Emerald")),
                "OwnedRoms.titleKey matches No-Intro 'Version' titles cleanly");
        t.ok(OwnedRoms.isRomFile("PS2", "Save the Homeland (USA).zip", 1024)
                        && OwnedRoms.isRomFile("PS1", "BioShock (USA).bin", 1024)
                        && !OwnedRoms.isRomFile("PS1", "bios.bin", 1024)
                        && !OwnedRoms.isRomFile("PS2", "saves-backup.zip", 1024),
                "OwnedRoms keeps genuine games like Save the Homeland & BioShock while excluding BIOS/saves");
        t.ok(Doos.diepte("Xbox360") < .10f && Doos.kunststof("Xbox360") == 0xff7cc142
                        && Doos.diepte("MegaCD") < .10f && Doos.kunststof("MegaCD") == 0xff2b2e39,
                "Doos uses canonical Xbox360 and MegaCD case geometry and plastic color");
        Decor tinySlagveld = Decor.maak("slagveld", Kleuren.systeem("GBA"), false, "Fire Emblem", "GBA", 80, 40, 60, 20);
        t.ok(tinySlagveld != null && tinySlagveld.h == 40,
                "DecorTocht slagveld renders safely on compact 40px height without IllegalArgumentException");
        t.ok("USA".equals(Guide.parseRegion("Super Mario 64 (USA) (En,Fr) (Rev 1).z64"))
                        && "En, Fr".equals(Guide.parseLanguage("Super Mario 64 (USA) (En,Fr) (Rev 1).z64"))
                        && "Rev 1".equals(Guide.parseVersion("Super Mario 64 (USA) (En,Fr) (Rev 1).z64")),
                "Guide parses No-Intro region, language and revision cleanly");

        // 9. Registry delegation for the other direct sources (incl. HexRom parenthesized labels & emulator filtering).
        String hrCard = "<div class=\"custom-card\"><div class=\"tag\">Platform</div>"
                + "<img src=\"https://hexrom.com/images/icon/n/Super Mario 64.jpg\" />"
                + "<h2>Super Mario 64</h2><p>\n                                            Nintendo 64                                         </p>"
                + "<a href=\"https://hexrom.com/super-mario-64/\"></a></div>"
                + "<div class=\"custom-card\"><div class=\"tag\">Platform</div>"
                + "<img src=\"https://hexrom.com/images/icon/n/Super Mario 64 DS.jpg\" />"
                + "<h2>Super Mario 64 DS</h2><p>Nintendo DS (NDS)</p>"
                + "<a href=\"https://hexrom.com/super-mario-64-ds/\"></a></div>"
                + "<div class=\"custom-card\"><div class=\"tag\">Emulator</div>"
                + "<h2>Snes9x</h2><p>Emulators Super Nintendo (SNES) Emulators</p>"
                + "<a href=\"https://hexrom.com/snes9x-emulator/\"></a></div>"
                + "<div class=\"custom-card\"><div class=\"tag\">BIOS</div>"
                + "<h2>PS2 BIOS</h2><p>PlayStation 2 (PS2)</p>"
                + "<a href=\"https://hexrom.com/ps2-bios/\"></a></div>";
        List<HexRom.Offer> hrParsed = HexRom.parse(hrCard, null, false);
        t.ok(hrParsed.size() == 2 && "N64".equals(hrParsed.get(0).system) && "DS".equals(hrParsed.get(1).system)
                        && "Wii".equals(HexRom.resolveSystem("Nintendo Wii (WII)", ""))
                        && "NES".equals(HexRom.resolveSystem("Nintendo (NES)", ""))
                        && "GB".equals(HexRom.resolveSystem("Gameboy (GB)", ""))
                        && "A2600".equals(HexRom.resolveSystem("Atari 2600 (A2600)", ""))
                        && "C64".equals(HexRom.resolveSystem("Commodore 64 (C64)", ""))
                        && HexRom.resolveSystem("Emulators Super Nintendo (SNES) Emulators", "").isEmpty()
                        && HexRom.resolveSystem("BIOS", "").isEmpty()
                        && HexRom.resolveSystem("PlayStation 2 BIOS (PS2)", "").isEmpty()
                        && HexRom.resolveSystem("PlayStation (BIOS)", "").isEmpty()
                        && HexRom.resolveSystem("BIOS(PS2)", "").isEmpty(),
                "HexRom resolves parenthesized console labels (NDS/WII/NES/GB/A2600/C64) and skips emulator/BIOS cards");
        Catalog.Game hrGame = hrParsed.get(0).game();
        String hrUrl = RomSources.resolveDownload(new Net(new Checks.Fake(
                html("<a href=\"https://s2.hexrom.com/rom/n64/Super%20Mario%2064%20(USA)_hexrom.com.zip\">DL</a>"))), hrGame);
        t.ok(RomSources.isDirect(hrGame) && hrUrl.startsWith("https://s2.hexrom.com/"),
                "registry resolves a HexRom game through the shared download entry point");

        String crCard = "<div class=\"thumbnail-home\"><a href=\"/roms/gba/pokemon-emerald\">"
                + "<img src=\"https://www.consoleroms.com/img/roms/thumbs/pokemon-emerald-thumb.jpg\" alt=\"Pokemon Emerald\"></a></div>";
        Catalog.Game crGame = ConsoleRoms.parse(crCard, "GBA").get(0).game();
        String crUrl = RomSources.resolveDownload(new Net(new Checks.Fake(
                html("<a href=\"https://downloads.consoleroms.com/roms/Pokemon Emerald (USA).zip\">click</a>"))), crGame);
        t.ok(RomSources.isDirect(crGame) && crUrl.startsWith("https://downloads.consoleroms.com/"),
                "registry resolves a ConsoleROMs game through the shared download entry point");

        String rsHtml = "<table><tr itemscope itemtype=\"https://schema.org/VideoGame\">"
                + "<meta itemprop=\"gameLocation\" content=\"US\">"
                + "<a href=\"/roms/n64/super-mario-64-83299\"><img data-src=\"/img/screenshots/super-mario-64-thumb.jpg\">"
                + "<span itemprop=\"name\">Super Mario 64</span></a></tr></table>";
        Catalog.Game rsGame = Retrostic.parse(rsHtml, "N64").get(0).game();
        String rsUrl = RomSources.resolveDownload(new Net(new Checks.Fake(
                html("<form action=\"/roms/n64/super-mario-64-83299/download\"><input type=\"hidden\" name=\"session\" value=\"123456\"></form>"),
                html("<a href=\"https://downloads.retrostic.com/roms/Super%20Mario%2064%20%28U%29.zip\">Download</a>"))), rsGame);
        t.ok(RomSources.isDirect(rsGame) && rsUrl.startsWith("https://downloads.retrostic.com/"),
                "registry resolves a Retrostic game through the shared download entry point");

        String rsSearch = "<table><tr><td><a href=\"/roms/snes/super-mario-kart-full-g-81982\" title=\"Super Mario Kart Rom\">"
                + "<p><img width=\"208\" src=\"/img/screenshots/super-mario-kart-thumb.jpg\" alt=\"Super Mario KartRom\"></p></a></td>"
                + "<td><a href=\"/roms/snes/super-mario-kart-full-g-81982\"><img src=\"/img/screenshots/super-mario-kart-thumb.jpg\"></a></td>"
                + "<td><a href=\"/roms/snes/super-mario-kart-full-g-81982\">Super Mario Kart</a></td><td>SNES</td></tr></table>";
        List<Retrostic.Offer> rsPlain = Retrostic.parse(rsSearch, null);
        t.ok(rsPlain.size() == 1 && "Super Mario Kart".equals(rsPlain.get(0).title) && "SNES".equals(rsPlain.get(0).system)
                        && "https://www.retrostic.com/img/screenshots/super-mario-kart-thumb.jpg".equals(rsPlain.get(0).cover),
                "Retrostic parses the plain search-results table as well as schema.org browse rows");

        String pcCard = "<article class=\"gcard\"><a href=\"https://ps2chd.com/action-adventure/mafia\">"
                + "<img src=\"https://ps2chd.com/output/mafia/cover-sm.webp\">"
                + "<span class=\"size\">3.5GB</span><h3 class=\"gt\">Mafia</h3></a></article>";
        Catalog.Game pcGame = Ps2Chd.parse(pcCard).get(0).game();
        String pcUrl = RomSources.resolveDownload(new Net(new Checks.Fake(
                html("<a href=\"https://download.ps2chd.com/chdps2emu/mafia.chd\">Download</a>"))), pcGame);
        t.ok(RomSources.isDirect(pcGame) && "Action Adventure".equals(Main.genreOf(pcGame))
                        && pcUrl.startsWith("https://download.ps2chd.com/"),
                "registry resolves a PS2 CHD game and preserves formatted multi-word genre");

        // 10. Pass-2 & Pass-3 hardening regressions (region parsing, dates, hack rejection, filenames, Ps2Chd, RomsFun pagination/variants, ZIP ratio, Fotos ratings)
        t.ok("—".equals(Guide.parseRegion("Super Mario World"))
                        && "—".equals(Guide.parseRegion("The Last of Us"))
                        && "—".equals(Guide.parseRegion("Animal Crossing - Wild World"))
                        && "—".equals(Guide.parseRegion("Tactics Ogre - Let Us Cling Together"))
                        && "—".equals(Guide.parseRegion("Call of Duty - World at War"))
                        && "USA".equals(Guide.parseRegion("Pokemon Emerald – USA"))
                        && "USA".equals(Guide.parseRegion("Super Mario 64 - U.S."))
                        && "Europe".equals(Guide.parseRegion("Metroid Fusion (Europe)")),
                "Guide.parseRegion inspects only tags and strict region dash suffixes (never subtitles like Wild World or Let Us)");

        t.ok("1996".equals(BlueRoms.formatDate("1996"))
                        && BlueRoms.formatDate("1996-06-23").contains("1996"),
                "BlueRoms.formatDate preserves year-only dates alongside ISO YYYY-MM-DD");

        String onlyHackHtml = "<a href=\"/games/details/999-super-mario-world-kaizo\">"
                + "<h3>Super Mario World (Kaizo Hack)</h3><p>Super Nintendo Entertainment System</p></a>";
        t.ok(LaunchBoxMeta.searchBestPath(onlyHackHtml, "SNES", "Super Mario World") == null,
                "LaunchBoxMeta hard-rejects hacks even when no official match is present");
        Catalog.Game hackCand = new Catalog.Game("Super Mario World (Kaizo Hack)", "SNES", "BlueRoms");
        t.ok(Library.bestMatch("SNES", "Super Mario World (USA).sfc", Collections.singletonList(hackCand)) == null,
                "Library.bestMatch hard-rejects ROM hacks when matching an official ROM");

        String yearOnlyNuxt = "<script id=\"__NUXT_DATA__\" type=\"application/json\">"
                + "[{\"communityRating\":1,\"totalVotes\":2,\"releaseDate\":3,\"releaseYear\":4,\"gameImages\":5,\"gameGenres\":6},"
                + "4.2,15,\"\",1994,[],[]]</script>";
        BlueRoms.Details yrMeta = LaunchBoxMeta.parseDetails(yearOnlyNuxt, RegionPref.AUTO);
        t.ok(yrMeta != null && "1994".equals(yrMeta.date) && "8.4".equals(yrMeta.score),
                "LaunchBoxMeta falls back to numeric releaseYear when releaseDate is blank");

        t.ok(Ps2Chd.picture("https://ps2chd.com/output/okami/cover%20(1).webp")
                        && !Ps2Chd.picture("https://ps2chd.com/output/%2e%2e/secret.png")
                        && !Ps2Chd.picture("https://ps2chd.com/output/a..b/c.png"),
                "Ps2Chd.picture accepts percent-encoded names while blocking traversal");

        String longBad = "Super:Mario*World?" + "x".repeat(160) + ".chd";
        String sanitized = HexRom.sanitizeFileName(longBad);
        t.ok(!sanitized.isEmpty() && sanitized.endsWith(".chd") && sanitized.length() <= 148
                        && !sanitized.contains(":") && !sanitized.contains("*"),
                "HexRom.sanitizeFileName strips forbidden chars and truncates preserving extension");

        // RomsFun page > 1 end-of-catalog HTTP 400 rest_post_invalid_page_number -> empty list (no error!)
        List<RomSources.Offer> rfEnd = RomsFun.search(new Net(new Checks.Fake(
                new Net.Reply(400, null, "application/json", -1,
                        new ByteArrayInputStream("{\"code\":\"rest_post_invalid_page_number\"}".getBytes(StandardCharsets.UTF_8))))),
                "mario", "GBA", 5);
        t.ok(rfEnd.isEmpty(), "ROMSFUN treats WP-JSON rest_post_invalid_page_number on page>1 as clean end-of-list");

        // RomsFun skips unsupported .rar variant and moves on to supported .zip variant
        Catalog.Game rfRar = new RomSources.Offer(RomSources.ROMSFUN, "Test", "GBA", "test-rar-123",
                "https://romsfun.com/roms/game-boy-advance/test-rar.html", 0L, "", "", "USA", "", "",
                "", "", "").game();
        String rfResolved = RomsFun.resolveDownload(new Net(new Checks.Fake(
                html("<a href=\"https://romsfun.com/download/test-rar-123/1\">USA</a>"
                        + "<a href=\"https://romsfun.com/download/test-rar-123/2\">Europe</a>"),
                html("<div data-rf-key=\"k1\" data-countdown=\"0\"></div>"),
                json("{\"success\":true,\"data\":{\"ticket\":\"t1\",\"wait\":0}}"),
                json("{\"success\":true,\"data\":{\"download_url\":\"https://sto.romsfast.com/GBA/test.rar\"}}"),
                html("<div data-rf-key=\"k2\" data-countdown=\"0\"></div>"),
                json("{\"success\":true,\"data\":{\"ticket\":\"t2\",\"wait\":0}}"),
                json("{\"success\":true,\"data\":{\"download_url\":\"https://sto.romsfast.com/GBA/test.zip\"}}"))),
                rfRar, RegionPref.USA, null, null);
        t.ok(rfResolved.endsWith("/test.zip"), "ROMSFUN skips unsupported .rar variant and resolves next supported .zip");

        // Main.scoreOf / dateOf / ratingOf read LaunchBox metadata stored via Fotos.bewaar for non-BlueRoms games
        Catalog.Game iaGame = new Catalog.Game("Super Metroid", "SNES", RomSources.name(RomSources.IA));
        BlueRoms.Details smMeta = new BlueRoms.Details("Action", "Nintendo R&D1", "Nintendo", "9.6", "1994-03-19", "");
        Fotos.bewaar(iaGame, smMeta);
        t.ok("9.6".equals(Main.scoreOf(iaGame)) && "1994-03-19".equals(Main.dateOf(iaGame))
                        && Math.abs(Main.ratingOf(iaGame) - 9.6) < 0.01,
                "Main.scoreOf/dateOf/ratingOf surface LaunchBox metadata on non-BlueRoms games");

        // Archives.inspect enforces archiveBytes ceiling against compressedSize/expansion spoofing
        java.io.File tinyZip = new java.io.File(c.getCacheDir(), "inspect-test.zip");
        try {
            try (java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(tinyZip))) {
                zos.putNextEntry(new java.util.zip.ZipEntry("game.gba"));
                zos.write(new byte[4096]);
                zos.closeEntry();
            }
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(tinyZip)) {
                boolean rejected = false;
                try {
                    Archives.inspect(zf, 1, 1L, false); // archiveBytes=1 smaller than entry compressedSize -> reject!
                } catch (Net.Problem expected) {
                    rejected = true;
                }
                t.ok(rejected, "Archives.inspect rejects entry whose compressedSize exceeds archiveBytes");
            }
        } finally {
            tinyZip.delete();
        }

        // 11. Direct-First, Smart .chd & Fastest-Mirror ranking (TorBox strictly last resort)
        Catalog.Game gBlue = new Catalog.Game("Super Mario 64", "N64", BlueRoms.NAME);
        gBlue.blue = new BlueRoms.Offer("Super Mario 64", "N64", "/download/1", "n64/sm64", "", "", "9.8", 8_000_000);
        Catalog.Game gRf = new RomSources.Offer(RomSources.ROMSFUN, "Super Mario 64", "N64", "sm64-1", "", 8_000_000,
                "sm64.zip", "", "USA", "", "", "", "", "").game();
        Catalog.Game gIa = new RomSources.Offer(RomSources.IA, "Super Mario 64", "N64", "ia/sm64", "", 8_000_000,
                "sm64.zip", "", "USA", "", "", "", "", "").game();
        Catalog.Game gCr = new ConsoleRoms.Offer("Super Mario 64", "N64", "n64", "sm64", "").game();
        Catalog.Game gHr = new HexRom.Offer("Super Mario 64", "N64", "super-mario-64", "", "Platform").game();
        Catalog.Game gChd = new Ps2Chd.Offer("Mafia", "action", "mafia-usa", "", 1_400_000_000L).game();
        t.ok(Store.directSpeedTier(gChd) == 0 && Store.directSpeedTier(gCr) == 1 && Store.directSpeedTier(gHr) == 1
                        && Store.directSpeedTier(gRf) == 2 && Store.directSpeedTier(gIa) == 3
                        && Store.directSpeedTier(gBlue) == 4,
                "Store.directSpeedTier puts ready-to-play .chd first, fast Direct Turbo next, countdown/IA after, and TorBox/BlueRoms dead last");

        // raceMirrorsRanked prefers Range-capable Turbo mirror with lowest latency over non-Range or slower mirrors
        HostSpeed.clearForTests(c);
        DirectDownloader.Probe noRange = new DirectDownloader.Probe(
                java.net.URI.create("https://archive.org/download/No-Intro_N64/a.zip"), 10_000_000, false, "application/zip", "ia1");
        DirectDownloader.Probe slowTurbo = new DirectDownloader.Probe(
                java.net.URI.create("https://downloads.retrostic.com/roms/a.zip"), 10_000_000, true, "application/zip", "r1");
        DirectDownloader.Probe fastTurbo = new DirectDownloader.Probe(
                java.net.URI.create("https://downloads.consoleroms.com/roms/a.zip"), 10_000_000, true, "application/zip", "c1");
        List<java.util.concurrent.Callable<BackgroundRunner.ResolvedDirect>> raceTasks = Arrays.asList(
                () -> new BackgroundRunner.ResolvedDirect("https://archive.org/download/No-Intro_N64/a.zip", "a.zip", "Internet Archive", noRange, 40L),
                () -> { Thread.sleep(60L); return new BackgroundRunner.ResolvedDirect("https://downloads.retrostic.com/roms/a.zip", "a.zip", "Retrostic", slowTurbo, 320L); },
                () -> { Thread.sleep(80L); return new BackgroundRunner.ResolvedDirect("https://downloads.consoleroms.com/roms/a.zip", "a.zip", "ConsoleROMs", fastTurbo, 95L); });
        List<BackgroundRunner.ResolvedDirect> ranked = BackgroundRunner.raceMirrorsRanked(raceTasks, null, 5, true);
        t.ok(ranked.size() == 3
                        && "ConsoleROMs".equals(ranked.get(0).sourceName)
                        && "Retrostic".equals(ranked.get(1).sourceName)
                        && "Internet Archive".equals(ranked.get(2).sourceName),
                "raceMirrorsRanked picks fastest live Range-capable Turbo mirror first while keeping backups for failover");

        // 12. HostSpeed EMA throughput, failure/slow-mirror penalty, recovery & .chd priority
        HostSpeed.clearForTests(c);
        HostSpeed.recordSuccess(c, "https://downloads.retrostic.com/roms/a.zip", 20_000_000L, 1000L); // 20 MB/s
        HostSpeed.recordSuccess(c, "https://downloads.consoleroms.com/roms/a.zip", 1_000_000L, 1000L); // 1 MB/s
        long scoreFast = HostSpeed.score(c, "https://downloads.retrostic.com/roms/a.zip", false, true, 300L);
        long scoreSlow = HostSpeed.score(c, "https://downloads.consoleroms.com/roms/a.zip", false, true, 50L);
        t.ok(scoreFast > scoreSlow,
                "HostSpeed prefers proven 20 MB/s host over lower-ping 1 MB/s host");
        HostSpeed.recordFailure(c, "https://downloads.retrostic.com/roms/a.zip", true);
        long scoreAfterFail = HostSpeed.score(c, "https://downloads.retrostic.com/roms/a.zip", false, true, 50L);
        t.ok(scoreAfterFail < scoreSlow,
                "HostSpeed strongly deprioritizes host after slow-mirror/HTTP failure");
        HostSpeed.recordSuccess(c, "https://downloads.retrostic.com/roms/a.zip", 15_000_000L, 1000L);
        t.ok(HostSpeed.score(c, "https://downloads.retrostic.com/roms/a.zip", false, true, 100L) > scoreSlow,
                "HostSpeed resets failure penalty after subsequent successful transfer");
        long scoreChd = HostSpeed.score(c, "https://download.ps2chd.com/mafia.chd", true, true, 250L);
        long scoreZip = HostSpeed.score(c, "https://downloads.retrostic.com/mafia.zip", false, true, 30L);
        t.ok(scoreChd > scoreZip,
                "HostSpeed ranks ready-to-play .chd ahead of compressed .zip on disc consoles");
        // Verify raceMirrorsRanked honors waitForChd + .chd priority
        DirectDownloader.Probe chdProbe = new DirectDownloader.Probe(
                java.net.URI.create("https://download.ps2chd.com/mafia.chd"), 1_200_000_000L, true, "application/octet-stream", "chd1");
        List<java.util.concurrent.Callable<BackgroundRunner.ResolvedDirect>> chdRace = Arrays.asList(
                () -> new BackgroundRunner.ResolvedDirect("https://downloads.retrostic.com/mafia.zip", "mafia.zip", "Retrostic", slowTurbo, 30L),
                () -> { Thread.sleep(450L); return new BackgroundRunner.ResolvedDirect("https://download.ps2chd.com/mafia.chd", "Mafia (USA).chd", Ps2Chd.NAME, chdProbe, 220L); });
        List<BackgroundRunner.ResolvedDirect> chdRanked = BackgroundRunner.raceMirrorsRanked(
                c, chdRace, null, new java.util.concurrent.atomic.AtomicBoolean(false), 5, true, true);
        t.ok(chdRanked.size() == 2 && Ps2Chd.NAME.equals(chdRanked.get(0).sourceName) && chdRanked.get(0).isChd(),
                "raceMirrorsRanked waits briefly for .chd and ranks ready-to-play .chd #1 ahead of .zip");
        HostSpeed.clearForTests(c);

        // 13. SlowMirrorException & Store-to-BackgroundRunner prefetched mirror handoff
        DirectDownloader.SlowMirrorException sme = new DirectDownloader.SlowMirrorException(120_000L);
        t.ok(sme.measuredBps == 120_000L && sme.getMessage().contains("120 kB/s"),
                "SlowMirrorException exposes measured speed and clear Dutch diagnostic");
        BackgroundRunner.ResolvedDirect handoffSample = new BackgroundRunner.ResolvedDirect(
                "https://downloads.consoleroms.com/roms/a.zip", "a.zip", "ConsoleROMs", fastTurbo, 85L);
        BackgroundRunner.putPrefetchedMirror("N64|sm64", handoffSample);
        BackgroundRunner.ResolvedDirect taken1 = BackgroundRunner.takePrefetchedMirror("N64|sm64");
        BackgroundRunner.ResolvedDirect taken2 = BackgroundRunner.takePrefetchedMirror("N64|sm64");
        t.ok(taken1 == handoffSample && taken2 == null && taken1.probeBytes() == 10_000_000L,
                "BackgroundRunner prefetched mirror handoff is single-use and carries probed size");

        // 14. Transfer.Task.formatEta smooth formatting & edge cases
        t.ok("~45s".equals(Transfer.Task.formatEta(45_000_000L, 1_000_000L))
                        && "~2m 15s".equals(Transfer.Task.formatEta(135_000_000L, 1_000_000L))
                        && "~1u 12m".equals(Transfer.Task.formatEta(4_320_000_000L, 1_000_000L))
                        && Transfer.Task.formatEta(0L, 1_000_000L).isEmpty()
                        && Transfer.Task.formatEta(10_000_000L, 5_000L).isEmpty()
                        && Transfer.Task.formatEta(200_000_000_000L, 1_000_000L).isEmpty(),
                "Transfer.Task.formatEta formats seconds, minutes, hours and suppresses invalid/extreme ETAs");

        // 15. OwnedRoms.findDuplicates (catches real duplicates, strictly guards multi-disc, .m3u & sequels)
        List<OwnedRoms.Entry> dupSample = Arrays.asList(
                new OwnedRoms.Entry("GBA", "Pokemon - Emerald Version (USA).zip", "gba", 6_500_000L),
                new OwnedRoms.Entry("GBA", "Pokemon - Emerald Version (USA).gba", "gba", 16_777_216L),
                new OwnedRoms.Entry("PS2", "God of War (USA).iso", "ps2", 4_300_000_000L),
                new OwnedRoms.Entry("PS2", "God of War (USA).chd", "ps2", 2_400_000_000L),
                new OwnedRoms.Entry("PS1", "Final Fantasy VII (USA) (Disc 1).chd", "psx", 420_000_000L),
                new OwnedRoms.Entry("PS1", "Final Fantasy VII (USA) (Disc 2).chd", "psx", 430_000_000L),
                new OwnedRoms.Entry("PS1", "Final Fantasy VII (USA).m3u", "psx", 120L),
                new OwnedRoms.Entry("PS1", "Final Fantasy VIII (USA) (Disc 1).chd", "psx", 450_000_000L),
                new OwnedRoms.Entry("NDS", "Mario Kart DS (USA).nds", "nds", 33_554_432L),
                new OwnedRoms.Entry("NDS", "Mario Kart DS (Europe).nds", "nds", 33_554_432L));
        List<OwnedRoms.DuplicateGroup> dupsEu = OwnedRoms.findDuplicates(dupSample, RegionPref.EUROPE);
        t.ok(dupsEu.size() == 3,
                "findDuplicates finds exactly 3 duplicate groups and never flags Disc 1 vs Disc 2, .m3u, or FFVII vs FFVIII (got "
                        + dupsEu.size() + ")");
        t.ok("PS2".equals(dupsEu.get(0).system) && dupsEu.get(0).keep.name.endsWith(".chd")
                        && dupsEu.get(0).reclaimableBytes == 4_300_000_000L,
                "findDuplicates sorts largest reclaimable space first and keeps .chd over .iso");
        boolean keptGba = false, keptEuDs = false;
        for (OwnedRoms.DuplicateGroup dg : dupsEu) {
            if ("GBA".equals(dg.system))
                keptGba = dg.keep.name.endsWith(".gba") && dg.reclaimableBytes == 6_500_000L;
            if ("NDS".equals(dg.system))
                keptEuDs = dg.keep.name.contains("(Europe)");
        }
        t.ok(keptGba && keptEuDs,
                "findDuplicates keeps unpacked .gba over .zip and respects RegionPref.EUROPE");
        List<OwnedRoms.DuplicateGroup> dupsUs = OwnedRoms.findDuplicates(dupSample, RegionPref.USA);
        boolean keptUsDs = false;
        for (OwnedRoms.DuplicateGroup dg : dupsUs)
            if ("NDS".equals(dg.system))
                keptUsDs = dg.keep.name.contains("(USA)");
        t.ok(keptUsDs, "findDuplicates respects RegionPref.USA when choosing recommended copy");

        // Same-disc duplicate (.zip + .chd for Disc 1) IS caught while Disc 2 stays untouched
        List<OwnedRoms.Entry> sameDiscSample = Arrays.asList(
                new OwnedRoms.Entry("PS1", "Metal Gear Solid (USA) (Disc 1).chd", "psx", 380_000_000L),
                new OwnedRoms.Entry("PS1", "Metal Gear Solid (USA) (Disc 1).zip", "psx", 410_000_000L),
                new OwnedRoms.Entry("PS1", "Metal Gear Solid (USA) (Disc 2).chd", "psx", 390_000_000L));
        List<OwnedRoms.DuplicateGroup> sameDiscDups = OwnedRoms.findDuplicates(sameDiscSample, RegionPref.USA);
        t.ok(sameDiscDups.size() == 1 && sameDiscDups.get(0).entries.size() == 2
                        && sameDiscDups.get(0).keep.name.endsWith("(Disc 1).chd"),
                "findDuplicates catches same-disc .zip/.chd duplicate without touching Disc 2");

        // Retail beats Demo/Beta even if Demo is .chd; hacks/translations/undubs & multi-tape NEVER collide!
        List<OwnedRoms.Entry> edgeDupsSample = Arrays.asList(
                new OwnedRoms.Entry("PS1", "Crash Bandicoot (USA).iso", "psx", 500_000_000L),
                new OwnedRoms.Entry("PS1", "Crash Bandicoot (USA) (Demo).chd", "psx", 200_000_000L),
                new OwnedRoms.Entry("GBA", "Mother 3 (Japan).gba", "gba", 33_554_432L),
                new OwnedRoms.Entry("GBA", "Mother 3 (Japan) [T+Eng1.2].gba", "gba", 33_554_432L),
                new OwnedRoms.Entry("SNES", "Super Mario World (USA).sfc", "snes", 524_288L),
                new OwnedRoms.Entry("SNES", "Super Mario World (USA) [h1].sfc", "snes", 524_288L),
                new OwnedRoms.Entry("PS2", "Persona 3 FES (USA).chd", "ps2", 2_500_000_000L),
                new OwnedRoms.Entry("PS2", "Persona 3 FES (USA) [Undub].chd", "ps2", 2_500_000_000L),
                new OwnedRoms.Entry("C64", "Last Ninja (Europe) (Tape 1 of 2).t64", "c64", 65_000L),
                new OwnedRoms.Entry("C64", "Last Ninja (Europe) (Tape 2 of 2).t64", "c64", 65_000L));
        List<OwnedRoms.DuplicateGroup> edgeDups = OwnedRoms.findDuplicates(edgeDupsSample, RegionPref.USA);
        t.ok(edgeDups.size() == 1 && edgeDups.get(0).keep.name.equals("Crash Bandicoot (USA).iso"),
                "findDuplicates keeps retail .iso over Demo .chd and never flags [T+Eng1.2]/[h1]/[Undub]/(Tape 1 of 2 vs 2 of 2) as duplicates");

        // 16. UserSources ("paste 1 https:// and done"), RomSources SPI, Net HostCooldown, Ps2Chd cache, RomsFun taxonomy & Archives ZIP64
        phase2Checks(c);
    }

    private static void putLe16(java.io.ByteArrayOutputStream o, int v) {
        o.write(v & 0xff);
        o.write((v >>> 8) & 0xff);
    }

    private static void putLe32(java.io.ByteArrayOutputStream o, long v) {
        o.write((int) (v & 0xff));
        o.write((int) ((v >>> 8) & 0xff));
        o.write((int) ((v >>> 16) & 0xff));
        o.write((int) ((v >>> 24) & 0xff));
    }

    private static void putLe64(java.io.ByteArrayOutputStream o, long v) {
        putLe32(o, v & 0xffffffffL);
        putLe32(o, v >>> 32);
    }

    private static byte[] buildZip64(String name, byte[] data, int extAttrs, boolean multiVol, boolean truncateExtra) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        byte[] nb = name.getBytes(StandardCharsets.UTF_8);
        java.util.zip.CRC32 crc32 = new java.util.zip.CRC32();
        crc32.update(data);
        long crc = crc32.getValue();
        // Local File Header with ZIP64 extra field
        putLe32(o, 0x04034b50L);
        putLe16(o, 45);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe32(o, crc);
        putLe32(o, 0xffffffffL);
        putLe32(o, 0xffffffffL);
        putLe16(o, nb.length);
        putLe16(o, 20);
        o.write(nb, 0, nb.length);
        putLe16(o, 0x0001);
        putLe16(o, 16);
        putLe64(o, data.length);
        putLe64(o, data.length);
        o.write(data, 0, data.length);
        long cdStart = o.size();
        // Central Directory Header with 0xffffffff sentinels + ZIP64 extra field
        putLe32(o, 0x02014b50L);
        putLe16(o, (3 << 8) | 45);
        putLe16(o, 45);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe32(o, crc);
        putLe32(o, 0xffffffffL);
        putLe32(o, 0xffffffffL);
        putLe16(o, nb.length);
        putLe16(o, truncateExtra ? 12 : 28);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe32(o, extAttrs & 0xffffffffL);
        putLe32(o, 0xffffffffL);
        o.write(nb, 0, nb.length);
        putLe16(o, 0x0001);
        putLe16(o, truncateExtra ? 8 : 24);
        putLe64(o, data.length);
        if (!truncateExtra) {
            putLe64(o, data.length);
            putLe64(o, 0L);
        }
        long z64EocdOff = o.size();
        long cdSize = z64EocdOff - cdStart;
        // ZIP64 EOCD Record (56 bytes)
        putLe32(o, 0x06064b50L);
        putLe64(o, 44L);
        putLe16(o, (3 << 8) | 45);
        putLe16(o, 45);
        putLe32(o, 0L);
        putLe32(o, 0L);
        putLe64(o, 1L);
        putLe64(o, 1L);
        putLe64(o, cdSize);
        putLe64(o, cdStart);
        // ZIP64 EOCD Locator (20 bytes)
        putLe32(o, 0x07064b50L);
        putLe32(o, 0L);
        putLe64(o, z64EocdOff);
        putLe32(o, multiVol ? 2L : 1L);
        // Standard EOCD (22 bytes)
        putLe32(o, 0x06054b50L);
        putLe16(o, 0);
        putLe16(o, 0);
        putLe16(o, 0xffff);
        putLe16(o, 0xffff);
        putLe32(o, 0xffffffffL);
        putLe32(o, 0xffffffffL);
        putLe16(o, 0);
        return o.toByteArray();
    }

    private void phase2Checks(Context c) throws Exception {
        SharedPreferences up = c.getSharedPreferences("user-sources-test", Context.MODE_PRIVATE);
        up.edit().clear().commit();
        UserSources.clearForTests();
        Net.clearHostCooldowns();
        try {
            // A. UserSources: Archive.org auto-detection (inferred GBA & ambiguous needsSystem)
            InternetArchive.trimCache();
            String iaGbaJson = "{\"result\":[{\"name\":\"Metroid Fusion (USA).zip\",\"source\":\"original\",\"size\":\"8388608\"}]}";
            UserSources.ProbeResult iaProbe = UserSources.probe(
                    new Net(new Checks.Fake(json(iaGbaJson))), "https://archive.org/details/No-Intro_GBA");
            t.ok(iaProbe.source != null && UserSources.KIND_IA.equals(iaProbe.source.kind)
                            && "GBA".equals(iaProbe.source.singleSystem) && !iaProbe.needsSystem
                            && iaProbe.detectedItems == 1,
                    "UserSources auto-detects Archive.org collection and infers GBA");

            String iaAmbJson = "{\"result\":[{\"name\":\"Mystery Game (USA).zip\",\"source\":\"original\",\"size\":\"1048576\"}]}";
            UserSources.ProbeResult iaAmb = UserSources.probe(
                    new Net(new Checks.Fake(json(iaAmbJson))), "https://archive.org/download/custom_pack_2026/");
            t.ok(iaAmb.source != null && iaAmb.needsSystem && iaAmb.source.singleSystem.isEmpty()
                            && "N64".equals(iaAmb.source.withSingleSystem("N64").singleSystem),
                    "UserSources flags ambiguous Archive.org collection as needsSystem for 1-tap console choice");

            // B. UserSources: Multi-console HTTPS directory mirror (same-host scoped, blocks ../, evil host, bios/,
            //    and verifies live ROM files in candidate console folders during probe while warming DIR_CACHE)
            String multiDirHtml = "<html><head><title>Index of /roms/</title></head><body>"
                    + "<a href=\"../\">Parent Directory</a>"
                    + "<a href=\"Nintendo%20-%20Game%20Boy%20Advance/\">Nintendo - Game Boy Advance/</a>"
                    + "<a href=\"Sony%20-%20PlayStation%202/\">Sony - PlayStation 2/</a>"
                    + "<a href=\"bios/\">bios/</a>"
                    + "<a href=\"https://evil.example/gba/\">Evil/</a>"
                    + "</body></html>";
            String gbaSubHtml = "<html><body>"
                    + "<a href=\"Pokemon%20-%20Emerald%20Version%20(USA).zip\">Pokemon - Emerald Version (USA).zip</a> 6.5M\n"
                    + "<a href=\"[BIOS]%20GBA.zip\">[BIOS] GBA.zip</a> 16K\n"
                    + "</body></html>";
            String ps2SubHtml = "<html><body>"
                    + "<a href=\"Mafia%20(USA).chd\">Mafia (USA).chd</a> 2.1G\n"
                    + "</body></html>";
            UserSources.ProbeResult multiProbe = UserSources.probe(
                    new Net(new Checks.Fake(html(multiDirHtml), html(gbaSubHtml), html(ps2SubHtml))),
                    "https://mirror.example/roms/");
            t.ok(multiProbe.source != null && UserSources.KIND_DIR.equals(multiProbe.source.kind)
                            && !multiProbe.needsSystem
                            && multiProbe.source.systems.size() == 2
                            && multiProbe.source.systems.containsKey("GBA")
                            && multiProbe.source.systems.containsKey("PS2"),
                    "UserSources classifies and live-verifies multi-console HTTPS directory mirror, ignoring parent/bios/off-host links");

            // Add user source -> dynamic allowlist + path-prefix scoping + warm probe cache + lazy re-fetch + instant revocation
            UserSources.UserSource addedDir = UserSources.add(up, multiProbe.source);
            t.ok(RomSources.is(addedDir.id) && RomSources.isAnyDirectDownloadHost("mirror.example")
                            && DirectDownloader.isAllowedDirectHost("mirror.example")
                            && RomSources.isAnyApiHost("mirror.example")
                            && !RomSources.badge(addedDir.id).isEmpty()
                            && RomSources.badgeColorIndex(RomSources.badge(addedDir.id)) >= 0
                            && RomSources.uiHint(addedDir.id).contains("mirror.example")
                            && RomSources.hasAnySupported(addedDir.id, Arrays.asList("GBA", "SNES")),
                    "RomSources SPI exposes active UserSource hosts, badge, color, uiHint and supported systems dynamically");
            DirectDownloader.validateUrl("https://mirror.example/roms/Nintendo%20-%20Game%20Boy%20Advance/Emerald%20(USA).zip", false);
            t.rejected("DirectDownloader blocks out-of-scope path on user directory host",
                    () -> DirectDownloader.validateUrl("https://mirror.example/private/secret.zip", false));

            List<Catalog.Game> dirWarm = RomSources.fetch(new Net(new Checks.Fake()), addedDir.id, "emerald", "GBA", 1);
            UserSources.trimCache();
            Checks.Fake subFake = new Checks.Fake(html(gbaSubHtml));
            List<Catalog.Game> dirHits = RomSources.fetch(new Net(subFake), addedDir.id, "emerald", "GBA", 1);
            List<Catalog.Game> dirCached = RomSources.fetch(new Net(new Checks.Fake()), addedDir.id, "emerald", "GBA", 1);
            t.ok(dirWarm.size() == 1 && dirHits.size() == 1 && dirCached.size() == 1
                            && "Pokemon - Emerald Version".equals(dirHits.get(0).title)
                            && "USA".equals(dirHits.get(0).region)
                            && RomSources.speedTier(dirHits.get(0)) == RomSources.TIER_FAST
                            && RomSources.resolveDownload(new Net(new Checks.Fake()), dirHits.get(0))
                                    .equals("https://mirror.example/roms/Nintendo%20-%20Game%20Boy%20Advance/Pokemon%20-%20Emerald%20Version%20(USA).zip"),
                    "UserSources warms DIR_CACHE during probe, filters [BIOS], lazily re-fetches after trim, and resolves direct URLs in 0ms");

            // C. Single-console HTTPS directory (inferred from path vs needsSystem on generic path)
            String singleDirHtml = "<html><body><a href=\"Super%20Metroid%20(USA).zip\">Super Metroid (USA).zip</a></body></html>";
            UserSources.ProbeResult inferredDir = UserSources.probe(
                    new Net(new Checks.Fake(html(singleDirHtml))), "https://single.example/roms/snes/");
            UserSources.ProbeResult genericDir = UserSources.probe(
                    new Net(new Checks.Fake(html(singleDirHtml))), "https://single.example/files/");
            t.ok(inferredDir.source != null && "SNES".equals(inferredDir.source.singleSystem) && !inferredDir.needsSystem
                            && genericDir.source != null && genericDir.needsSystem && genericDir.source.singleSystem.isEmpty(),
                    "UserSources infers console from path when present and requests 1-tap console choice on generic folders");

            // D. JSON catalog (same-host enforcement) & source bundle
            String jsonCat = "{\"name\":\"Retro Vault\",\"games\":["
                    + "{\"title\":\"Chrono Trigger\",\"system\":\"SNES\",\"url\":\"https://json.example/roms/ct.zip\",\"bytes\":4194304},"
                    + "{\"title\":\"Bad Cross Host\",\"system\":\"SNES\",\"url\":\"https://evil.example/roms/bad.zip\"}]}";
            UserSources.ProbeResult jsonProbe = UserSources.probe(
                    new Net(new Checks.Fake(json(jsonCat))), "https://json.example/catalog.json");
            t.ok(jsonProbe.source != null && UserSources.KIND_JSON.equals(jsonProbe.source.kind)
                            && "Retro Vault".equals(jsonProbe.source.name)
                            && "SNES".equals(jsonProbe.source.singleSystem)
                            && jsonProbe.detectedItems == 1,
                    "UserSources parses JSON catalog and drops off-host download URLs");

            String bundleJson = "{\"sources\":[{\"url\":\"https://a.example/roms/\"},{\"url\":\"http://bad.example/\"},\"https://b.example/list.json\"]}";
            UserSources.ProbeResult bundleProbe = UserSources.probe(
                    new Net(new Checks.Fake(json(bundleJson))), "https://bundle.example/sources.json");
            t.ok(bundleProbe.isBundle() && bundleProbe.bundleUrls.size() == 2
                            && "https://a.example/roms/".equals(bundleProbe.bundleUrls.get(0))
                            && "https://b.example/list.json".equals(bundleProbe.bundleUrls.get(1)),
                    "UserSources parses JSON source bundle and filters out non-HTTPS entries");

            // E. Honest rejection of non-ROM HTML sites (including WordPress ROM blogs like romslab.com) + SSRF/scheme rejection
            t.ok("GBA".equals(UserSources.inferSystemFromDirName("Nintendo - Game Boy Advance"))
                            && "PS2".equals(UserSources.inferSystemFromDirName("Sony - PlayStation 2"))
                            && "MD".equals(UserSources.inferSystemFromDirName("Sega - Mega Drive - Genesis"))
                            && "GBA".equals(UserSources.inferSystemFromDirName("No-Intro_GBA"))
                            && "SNES".equals(UserSources.inferSystemFromDirName("nointro.snes"))
                            && "PS2".equals(UserSources.inferSystemFromDirName("ps2-chd"))
                            && "N64".equals(UserSources.inferSystemFromDirName("Nintendo 64 ROMs"))
                            && "Switch".equals(UserSources.inferSystemFromDirName("switch"))
                            && UserSources.inferSystemFromDirName("animal-crossing-new-horizons-free-download-switch-nsp").isEmpty()
                            && UserSources.inferSystemFromDirName("super-mario-bros-wonder-switch").isEmpty()
                            && UserSources.inferSystemFromDirName("Animal Crossing - Switch").isEmpty()
                            && UserSources.inferSystemFromDirName("top-10-best-switch-games").isEmpty()
                            && UserSources.inferSystemFromDirName("free-download-gba").isEmpty(),
                    "UserSources.inferSystemFromDirName matches clean console folders and rejects WordPress blog slugs");
            t.rejected("UserSources honestly rejects regular HTML websites without direct ROM links", () -> {
                try {
                    UserSources.probe(new Net(new Checks.Fake(html("<html><body><h1>Welcome</h1><a href=\"/about\">About</a></body></html>"))),
                            "https://blog.example/");
                } catch (Net.Problem p) {
                    if (!UserSources.REJECT_HTML_MSG.equals(p.getMessage()))
                        throw new AssertionError("unexpected msg: " + p.getMessage());
                    throw p;
                }
            });
            // Exact romslab.com regression: WordPress blog with both game-post slugs AND /switch/ category page (0 direct ROMs)
            String romsLabHome = "<html><head><title>ROMSLAB</title></head><body>"
                    + "<a href=\"/animal-crossing-new-horizons-free-download-switch-nsp/\">Animal Crossing New Horizons Free Download Switch NSP</a>"
                    + "<a href=\"/super-mario-bros-wonder-switch/\">Super Mario Bros. Wonder - Switch</a>"
                    + "<a href=\"/switch/\">Switch</a>"
                    + "</body></html>";
            String romsLabSwitchCat = "<html><body>"
                    + "<a href=\"/super-mario-bros-wonder-switch/\">Super Mario Bros. Wonder</a>"
                    + "<a href=\"https://datanodes.to/abc/Super_Mario_Wonder.rar\">Download Here</a>"
                    + "</body></html>";
            Checks.Fake romsLabApi = new Checks.Fake(html(romsLabHome), html(romsLabSwitchCat));
            t.rejected("UserSources rejects WordPress ROM blog (romslab.com) whose /switch/ category has zero direct ROM files", () -> {
                try {
                    UserSources.probe(new Net(romsLabApi), "https://romslab.example/");
                } catch (Net.Problem p) {
                    if (!UserSources.REJECT_HTML_MSG.equals(p.getMessage()))
                        throw new AssertionError("unexpected msg: " + p.getMessage());
                    throw p;
                }
            });
            t.ok(romsLabApi.urls.size() == 2 && "https://romslab.example/switch/".equals(romsLabApi.urls.get(1)),
                    "UserSources ignores romslab.com blog-post slugs and probes only the /switch/ candidate before rejecting");
            // Multi-category WordPress blog with 5 console links: probes at most 3 subdirs and rejects cleanly
            String multiFakeBlog = "<html><body>"
                    + "<a href=\"/switch/\">Switch</a><a href=\"/ps2/\">PS2</a><a href=\"/gba/\">GBA</a>"
                    + "<a href=\"/3ds/\">3DS</a><a href=\"/n64/\">N64</a></body></html>";
            Checks.Fake boundedProbeApi = new Checks.Fake(
                    html(multiFakeBlog), html(romsLabSwitchCat), html(romsLabSwitchCat), html(romsLabSwitchCat));
            t.rejected("UserSources caps subdir verification probes at 3 and rejects empty multi-category blog", () -> {
                try {
                    UserSources.probe(new Net(boundedProbeApi), "https://fakeblog.example/");
                } catch (Net.Problem p) {
                    if (!UserSources.REJECT_HTML_MSG.equals(p.getMessage()))
                        throw new AssertionError("unexpected msg: " + p.getMessage());
                    throw p;
                }
            });
            t.ok(boundedProbeApi.urls.size() == 4,
                    "UserSources subdir verification made exactly 1 homepage + 3 bounded subdir probes (got="
                            + boundedProbeApi.urls.size() + ")");
            t.rejected("UserSources rejects http:// URLs",
                    () -> UserSources.probe(new Net(new Checks.Fake()), "http://mirror.example/roms/"));
            t.rejected("UserSources rejects loopback IP URLs",
                    () -> UserSources.probe(new Net(new Checks.Fake()), "https://127.0.0.1/roms/"));
            t.rejected("UserSources rejects RFC1918 IP URLs",
                    () -> UserSources.probe(new Net(new Checks.Fake()), "https://192.168.1.5/roms/"));
            t.rejected("UserSources rejects credential-bearing URLs",
                    () -> UserSources.probe(new Net(new Checks.Fake()), "https://user:pass@mirror.example/roms/"));

            // F. Secret-free exportJson / importJson round-trip + instant revocation on remove()
            UserSources.add(up, jsonProbe.source);
            org.json.JSONArray exported = UserSources.exportJson();
            t.ok(exported.length() == 2, "UserSources.exportJson exports all active custom sources");
            t.ok(UserSources.remove(up, addedDir.id)
                            && !DirectDownloader.isAllowedDirectHost("mirror.example")
                            && !RomSources.is(addedDir.id),
                    "UserSources.remove immediately revokes custom host from DirectDownloader allowlist");
            t.rejected("resolveDownload blocks removed user source immediately",
                    () -> RomSources.resolveDownload(new Net(new Checks.Fake()), dirHits.get(0)));
            UserSources.clearForTests();
            up.edit().clear().commit();
            int imported = UserSources.importJson(up, exported);
            t.ok(imported == 2 && UserSources.all().size() == 2
                            && DirectDownloader.isAllowedDirectHost("mirror.example")
                            && DirectDownloader.isAllowedDirectHost("json.example"),
                    "UserSources.importJson cleanly restores exported sources and re-enables host allowlists");

            // G. RomSources SPI checks on built-in specs
            t.ok("BR".equals(RomSources.badge("BlueRoms")) && "RF".equals(RomSources.badge("ROMSFUN"))
                            && "PC".equals(RomSources.badge("PS2 CHD")) && "IA".equals(RomSources.badge("Internet Archive"))
                            && RomSources.badgeColorIndex("badge:BR") == 6
                            && RomSources.badgeColorIndex("RF") == 1
                            && RomSources.skipAllBrowse(RomSources.IA) && !RomSources.skipAllBrowse(RomSources.ROMSFUN)
                            && "romsfun-cdn".equals(RomSources.hostFamily("sto.romsfast.com"))
                            && "romsfun-cdn".equals(RomSources.hostFamily("statics.romsfun.com"))
                            && "hexrom.com".equals(RomSources.hostFamily("s2.hexrom.com"))
                            && RomSources.isValidCoverUrl("https://ps2chd.com/output/mafia/cover.webp")
                            && !RomSources.isValidCoverUrl("https://evil.example/output/mafia/cover.webp"),
                    "RomSources SPI returns authoritative badges, colors, host families, skipAllBrowse and cover validation");

            // H. Net HostCooldown: 429 Retry-After, Cloudflare 403 Cf-Mitigated, and TorBox exclusion
            Net.recordHostCooldown("romsfun.com", 429, "45", null);
            long rem429 = Net.hostCooldownRemainingMs("romsfun.com");
            t.ok(rem429 > 35_000L && rem429 <= 46_000L, "Net HostCooldown honors 429 Retry-After seconds");
            t.rejected("Net.checkHostCooldown blocks requests while host is cooling down",
                    () -> Net.checkHostCooldown("romsfun.com"));
            Net.clearHostCooldown("romsfun.com");
            Net.recordHostCooldown("romsfun.com", 403, null, null);
            t.ok(Net.hostCooldownRemainingMs("romsfun.com") == 0L,
                    "plain HTTP 403 without Cf-Mitigated does not trigger Cloudflare host cooldown");
            Net.recordHostCooldown("romsfun.com", 403, null, "challenge");
            t.ok(Net.hostCooldownRemainingMs("romsfun.com") > 100_000L,
                    "Cloudflare HTTP 403 Cf-Mitigated triggers polite host cooldown");
            Net.recordHostCooldown("api.torbox.app", 429, "60", null);
            t.ok(Net.hostCooldownRemainingMs("api.torbox.app") == 0L,
                    "TorBox API uses dedicated Net.quota rather than generic HostCooldown");
            Net.clearHostCooldowns();

            // I. Ps2Chd letter cache & RomsFun dynamic WP taxonomy refresh
            Ps2Chd.trimCache();
            String ps2Html = "<article class=\"gcard\"><a href=\"https://ps2chd.com/action/mafia\">"
                    + "<span class=\"size\">2.1GB</span><h3 class=\"gt\">Mafia</h3></a></article>";
            List<Ps2Chd.Offer> p1 = Ps2Chd.fetchLetterCached(new Net(new Checks.Fake(html(ps2Html))), "M");
            List<Ps2Chd.Offer> p2 = Ps2Chd.fetchLetterCached(new Net(new Checks.Fake()), "M");
            t.ok(p1.size() == 1 && p2.size() == 1 && "Mafia".equals(p2.get(0).title),
                    "Ps2Chd caches letter directory pages in bounded LRU cache");
            Ps2Chd.trimCache();

            RomsFun.trimCache();
            boolean refreshed = RomsFun.refreshTaxonomy(new Net(new Checks.Fake(
                    json("[{\"id\":7777,\"slug\":\"game-boy-advance\"}]"))));
            Checks.Fake dynRf = new Checks.Fake(json("[]"));
            RomsFun.search(new Net(dynRf), "", "GBA", 1);
            t.ok(refreshed && dynRf.urls.get(0).contains("console=7777"),
                    "RomsFun.refreshTaxonomy dynamically updates WP console term IDs");
            RomsFun.trimCache();

            // J. Archives ZIP64 header parsing + security rejections (multi-volume, symlink, truncated extra)
            java.io.File z64Good = new java.io.File(c.getCacheDir(), "test-zip64-good.zip");
            java.io.File z64Multi = new java.io.File(c.getCacheDir(), "test-zip64-multi.zip");
            java.io.File z64Sym = new java.io.File(c.getCacheDir(), "test-zip64-sym.zip");
            java.io.File z64Trunc = new java.io.File(c.getCacheDir(), "test-zip64-trunc.zip");
            try {
                byte[] payload = "GAME".getBytes(StandardCharsets.UTF_8);
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(z64Good)) {
                    fos.write(buildZip64("test.gb", payload, 0100644 << 16, false, false));
                }
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(z64Multi)) {
                    fos.write(buildZip64("test.gb", payload, 0100644 << 16, true, false));
                }
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(z64Sym)) {
                    fos.write(buildZip64("test.gb", payload, 0120777 << 16, false, false));
                }
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(z64Trunc)) {
                    fos.write(buildZip64("test.gb", payload, 0100644 << 16, false, true));
                }
                int z64Count = Archives.directory(z64Good);
                int zfSize;
                try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(z64Good)) {
                    zfSize = zf.size();
                }
                t.ok(z64Count == 1 && zfSize == 1,
                        "Archives.directory accepts valid bounded ZIP64 archive with 0x0001 extra field");
                t.rejected("Archives.directory rejects multi-volume ZIP64", () -> Archives.directory(z64Multi));
                t.rejected("Archives.directory rejects symlink inside ZIP64", () -> Archives.directory(z64Sym));
                t.rejected("Archives.directory rejects truncated ZIP64 extra field", () -> Archives.directory(z64Trunc));
                // Signed-long overflow on z64EocdOff must throw clean Net.Problem(BAD), never EOFException
                java.io.File z64Overflow = new java.io.File(c.getCacheDir(), "test-zip64-overflow.zip");
                try {
                    byte[] ov = buildZip64("test.gb", payload, 0100644 << 16, false, false);
                    int locOffPos = ov.length - 22 - 12; // z64EocdOff field inside 20-byte ZIP64 EOCD Locator
                    long badOff = Long.MAX_VALUE - 10L;
                    for (int b = 0; b < 8; b++)
                        ov[locOffPos + b] = (byte) ((badOff >>> (b * 8)) & 0xff);
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(z64Overflow)) {
                        fos.write(ov);
                    }
                    t.rejected("Archives.directory rejects overflowing z64EocdOff cleanly with Net.Problem", () -> {
                        try {
                            Archives.directory(z64Overflow);
                        } catch (Net.Problem p) {
                            throw p;
                        } catch (Exception other) {
                            throw new AssertionError("expected Net.Problem, got " + other);
                        }
                    });
                } finally {
                    z64Overflow.delete();
                }
            } finally {
                z64Good.delete();
                z64Multi.delete();
                z64Sym.delete();
                z64Trunc.delete();
            }

            // K. Security hardening regressions (#53): traversal in allowsDownloadUrl/JSON, JSON depth guard,
            //    cold-start ensureLoaded, strict badge prefix boundary, and Addon AUTO method preservation.
            t.rejected("UserSources blocks %2e%2e traversal on user directory download URL",
                    () -> DirectDownloader.validateUrl(
                            "https://mirror.example/roms/Nintendo%20-%20Game%20Boy%20Advance/%2e%2e/%2e%2e/private/file.zip", false));
            t.rejected("UserSources blocks literal .. traversal on user directory download URL",
                    () -> DirectDownloader.validateUrl(
                            "https://mirror.example/roms/Nintendo%20-%20Game%20Boy%20Advance/../../private/file.zip", false));
            t.rejected("UserSources blocks %2e%2e traversal on user JSON host",
                    () -> DirectDownloader.validateUrl("https://json.example/roms/%2e%2e/secret.zip", false));
            String deepJson = "[".repeat(40) + "1" + "]".repeat(40);
            t.rejected("UserSources rejects deeply nested JSON before recursive parser StackOverflowError",
                    () -> UserSources.probe(new Net(new Checks.Fake(json(deepJson))), "https://deep.example/bad.json"));
            UserSources.checkJsonDepth("{\"name\":\"{{{{{{{{{{{{{{{{{{{{{{\"}", 16);

            // Cold-start ensureLoaded restores saved UserSources when process restarts in background
            UserSources.resetLoadedForTests();
            t.ok(UserSources.all().isEmpty() && !DirectDownloader.isAllowedDirectHost("mirror.example"),
                    "resetLoadedForTests clears in-memory state simulating OS process restart");
            UserSources.ensureLoaded(up);
            t.ok(UserSources.all().size() == 2 && DirectDownloader.isAllowedDirectHost("mirror.example"),
                    "UserSources.ensureLoaded restores saved custom sources on background cold-start");

            // Short custom source name ("A", "Rom") never hijacks built-in UI labels
            UserSources.UserSource shortSrc = new UserSources.UserSource("user:00001111", UserSources.KIND_DIR, "Rom",
                    "https://short.example/roms/", "short.example", "GBA", Collections.emptyMap(),
                    Collections.singleton("short.example"), 1L);
            UserSources.add(up, shortSrc);
            t.ok(RomSources.badge("ROM-map & opties").isEmpty()
                            && RomSources.uiHint("ROM-map & opties").isEmpty()
                            && "RO".equals(RomSources.badge("Rom"))
                            && "RO".equals(RomSources.badge("Rom   ·   Aan\n...")),
                    "RomSources badge/uiHint require exact or separator boundary so short custom names never hijack built-in rows");

            // Addon forAddon preserves AUTO method so TorBox reserve failover stays reachable
            Catalog.Game swBase = new Catalog.Game("Switch Game", "Switch", "ROMSFUN");
            Addons.Offer rfUpd = new Addons.Offer(Addons.UPDATE, "Update v1.1", "game_v1.1.nsp", "ROMSFUN",
                    "romsource", RomSources.ROMSFUN, "sw-1", "https://romsfun.com/download/sw-1/2", 1024L, true);
            DownloadQueue.Entry autoAddon = DownloadQueue.Entry.forAddon(swBase, rfUpd, DownloadMethod.AUTO);
            DownloadQueue.Entry dirAddon = DownloadQueue.Entry.forAddon(swBase, rfUpd, DownloadMethod.DIRECT);
            t.ok(DownloadMethod.AUTO.equals(autoAddon.method) && DownloadMethod.DIRECT.equals(dirAddon.method)
                            && "alt.nsp".equals(autoAddon.withAddonFile("alt.nsp").addonFile),
                    "DownloadQueue.Entry.forAddon preserves AUTO/DIRECT method and withAddonFile updates failover target");
        } finally {
            Net.clearHostCooldowns();
            RomsFun.trimCache();
            Ps2Chd.trimCache();
            UserSources.clearForTests();
            up.edit().clear().commit();
        }
    }

    /** Live smoke test against all 7 public ROM sources + LaunchBox GamesDB free metadata. */
    void live() throws Exception {
        Net net = new Net(Net.HTTPS);

        // 1. ROMSFUN live (official retail titles first + embedded cover + ticket download)
        List<RomSources.Offer> rf = RomsFun.search(net, "pokemon", "GBA");
        t.ok(!rf.isEmpty(), "live ROMSFUN search returns GBA titles (" + rf.size() + ")");
        t.ok(!rf.get(0).cover.isEmpty(), "live ROMSFUN returns cover URL (" + rf.get(0).cover + ")");
        List<RomSources.Offer> rfSm64 = RomsFun.search(net, "super mario 64", "N64");
        boolean hasOfficialSm64 = false;
        for (int i = 0; i < Math.min(3, rfSm64.size()); i++)
            if ("Super Mario 64".equalsIgnoreCase(rfSm64.get(i).title))
                hasOfficialSm64 = true;
        t.ok(hasOfficialSm64, "live ROMSFUN N64 search ranks official Super Mario 64 in top 3 (top="
                + (rfSm64.isEmpty() ? "none" : rfSm64.get(0).title) + ")");
        String resolved = "";
        Exception last = null;
        for (int i = 0; i < Math.min(3, rf.size()) && resolved.isEmpty(); i++) {
            try {
                resolved = RomSources.resolveDownload(net, rf.get(i).game());
            } catch (Exception e) {
                last = e;
            }
        }
        t.ok(!resolved.isEmpty() && RomsFun.isDownloadHost(java.net.URI.create(resolved).getHost()),
                "live ROMSFUN ticket flow returns a signed download URL (" + resolved + ")"
                        + (last == null ? "" : " (" + last.getMessage() + ")"));

        // 2. Internet Archive live
        InternetArchive.trimCache();
        List<RomSources.Offer> ia = InternetArchive.search(net, "mario", "NES");
        t.ok(!ia.isEmpty() && ia.get(0).downloadUrl.startsWith("https://archive.org/download/")
                        && !ia.get(0).cover.isEmpty(),
                "live Internet Archive streaming search returns NES downloads with Libretro cover (" + ia.size() + ")");

        // 3. LaunchBox GamesDB live metadata across 3 distinct console eras (NES, GBA, PS2)
        BlueRoms.Details lbNes = LaunchBoxMeta.lookup(net, "NES", "Super Mario Bros. 3");
        t.ok(lbNes != null && !lbNes.developer.isEmpty() && !lbNes.genre.isEmpty()
                        && !lbNes.date.isEmpty() && !lbNes.covers.isEmpty() && !lbNes.screenshots.isEmpty(),
                "live LaunchBox GamesDB returns full NES metadata (dev="
                        + (lbNes == null ? "null" : lbNes.developer + ", score=" + lbNes.score
                                + ", shots=" + lbNes.screenshots.size()) + ")");

        BlueRoms.Details lbGba = LaunchBoxMeta.lookup(net, "GBA", "Metroid Fusion");
        t.ok(lbGba != null && !lbGba.developer.isEmpty() && !lbGba.overview.isEmpty()
                        && !lbGba.covers.isEmpty() && !lbGba.screenshots.isEmpty(),
                "live LaunchBox GamesDB returns full GBA metadata (dev="
                        + (lbGba == null ? "null" : lbGba.developer + ", score=" + lbGba.score
                                + ", shots=" + lbGba.screenshots.size()) + ")");

        BlueRoms.Details lbPs2 = LaunchBoxMeta.lookup(net, "PS2", "Shadow of the Colossus");
        t.ok(lbPs2 != null && !lbPs2.genre.isEmpty() && !lbPs2.covers.isEmpty(),
                "live LaunchBox GamesDB returns full PS2 metadata (genre="
                        + (lbPs2 == null ? "null" : lbPs2.genre + ", score=" + lbPs2.score) + ")");

        // 4. All other built-in ROM sources live through the unified registry
        List<Catalog.Game> hex = RomSources.fetch(net, "hexrom", "super mario 64", null);
        boolean hexHasN64 = false, hexHasDs = false;
        for (Catalog.Game g : hex) {
            if ("N64".equals(g.system)) hexHasN64 = true;
            if ("DS".equals(g.system)) hexHasDs = true;
        }
        t.ok(hexHasN64 && hexHasDs,
                "live HexRom search parses both N64 and parenthesized Nintendo DS (NDS) cards (" + hex.size() + ")");
        if (!hex.isEmpty())
            t.ok(RomSources.resolveDownload(net, hex.get(0)).startsWith("https://"),
                    "live HexRom game resolves its download URL through the registry");

        List<Catalog.Game> cr = RomSources.fetch(net, "consoleroms", "mario", null);
        t.ok(!cr.isEmpty(), "live ConsoleROMs search through the registry returns titles (" + cr.size() + ")");
        if (!cr.isEmpty())
            t.ok(RomSources.resolveDownload(net, cr.get(0)).startsWith("https://"),
                    "live ConsoleROMs game resolves its download URL through the registry");

        List<Catalog.Game> rs = RomSources.fetch(net, "retrostic", "mario", null);
        t.ok(!rs.isEmpty(), "live Retrostic search through the registry returns titles (" + rs.size() + ")");
        if (!rs.isEmpty())
            t.ok(RomSources.resolveDownload(net, rs.get(0)).startsWith("https://"),
                    "live Retrostic game resolves its download URL through the registry");

        List<Catalog.Game> pc = RomSources.fetch(net, "ps2chd", "mafia", "PS2");
        t.ok(!pc.isEmpty(), "live PS2 CHD search through the registry returns PS2 titles (" + pc.size() + ")");
        if (!pc.isEmpty())
            t.ok(RomSources.resolveDownload(net, pc.get(0)).startsWith("https://"),
                    "live PS2 CHD game resolves its download URL through the registry");

        // 6. Live Direct-First speed race (fastest live Range-capable direct mirror wins, TorBox untouched)
        SharedPreferences racePrefs = t.getTargetContext().getSharedPreferences("live-race-check", 0);
        racePrefs.edit().clear().commit();
        HostSpeed.clearForTests(t.getTargetContext());
        List<BackgroundRunner.ResolvedDirect> liveRanked = BackgroundRunner.findDirectMirrors(
                t.getTargetContext(), net, racePrefs, "Super Mario 64", "N64", null, "");
        t.ok(!liveRanked.isEmpty() && liveRanked.get(0).probe != null && liveRanked.get(0).probeMs > 0,
                "live Direct-First mirror race picks fastest verified HTTPS server ("
                        + (liveRanked.isEmpty() ? "none"
                                : liveRanked.get(0).sourceName + " " + liveRanked.get(0).probeMs + "ms range="
                                        + liveRanked.get(0).turboCapable() + " / " + liveRanked.size() + " mirrors")
                        + ")");

        // 7. Live PS2 smart .chd preference race (Ps2Chd wins #1 when available)
        List<BackgroundRunner.ResolvedDirect> livePs2 = BackgroundRunner.findDirectMirrors(
                t.getTargetContext(), net, racePrefs, "Mafia", "PS2", null, "");
        t.ok(!livePs2.isEmpty() && livePs2.get(0).isChd(),
                "live PS2 mirror race prefers ready-to-play .chd ("
                        + (livePs2.isEmpty() ? "none"
                                : livePs2.get(0).sourceName + " " + livePs2.get(0).fileName + " "
                                        + livePs2.get(0).probeMs + "ms")
                        + ")");
    }
}
