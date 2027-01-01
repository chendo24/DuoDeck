package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Checks.*;
import static nl.duodeck.Net.*;
import static android.provider.DocumentsContract.*;
import android.content.*;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import org.json.*;

final class Advanced {
    Checks t;
    Advanced(Checks t) {
        this.t = t;
    }
    static String repo = "{id:1507707308,full_name:'chendo24/"
            + "DuoDeck',private:false,visibility:'public',owner:{id:29347681,login:'chendo24'}}";
    static String redirectURL =
            "https://release-assets.githubusercontent.com/github-production-release-asset/1507707308/"
            + "12345678-9abc-4def-9123-456789012345?sig=test";
    static JSONObject asset(int i, String name, long size) throws Exception {
        return new JSONObject()
                .put("name", name)
                .put("size", size)
                .put("id", i)
                .put("url", Updates.API + "/releases/assets/" + i)
                .put("state", "uploaded");
    }
    static JSONObject release(int size, int sum) throws Exception {
        return new JSONObject("{draft:false,prerelease:false,tag_name:'v2.4',body:'Update'}")
                .put("assets",
                        new JSONArray()
                                .put(asset(20, "DuoShop.apk", size))
                                .put(asset(21, "DuoShop.apk.sha256", sum)));
    }
    static Reply data(byte[] b) {
        return new Reply(200, null, "application/octet-stream", b.length, new ByteArrayInputStream(b));
    }
    static String sum(byte[] b) {
        return Media.digest(b) + "  DuoShop.apk";
    }
    void transaction(Context c, Main m, Uri tree) throws Exception {
        String id = "cart-" + UUID.randomUUID();
        byte[] zip = zip("set/first.gb", "OTHER", "set/" + id + ".gb", "ZIPGOOD");
        Fake source = new Fake(
                result("'https://a.tb-cdn.io/test'"), redirect("https://b.tb-cdn.to/file"), data(zip));
        Box.Item item =
                new Box.Item(new JSONObject().put("name", id + ".zip").put("size", zip.length).put("id", 9));
        Game cart = new Game(id, "GB", "Test");
        t.runOnMainSync(() -> {
            m.net = new Net(source);
            m.job = m.new Job(cart);
            m.job.ref = new Box.Ref(true, 3);
            m.job.store(item);
        });
        t.waitForIdleSync();
        t.ok(source.urls.isEmpty(), "no ZIP ticket before confirmation");
        t.runOnMainSync(() -> m.current.getButton(-1).performClick());
        t.awaitUi(()
                          -> m.current != null && m.currentTitle.startsWith("ZIP")
                        && m.current.getListView() != null,
                "ZIP choice");
        t.ok(source.urls.size() == 3 && source.urls.get(0).contains("zip_link=false")
                        && source.bearers.get(1) == null && source.bearers.get(2) == null,
                "TorBox ZIP only, selected file ID and anonymous CDN hop");
        t.tapChoice(m, 1);
        t.awaitUi(() -> Transfer.current == null && m.job == null, "unpack finished");
        Uri saved = buildDocumentUriUsingTree(tree, Files.parentId(tree) + "/" + id + ".gb");
        try (InputStream in = c.getContentResolver().openInputStream(saved)) {
            t.ok(Arrays.equals(utf("ZIPGOOD"), read(in, 10)) && Transfer.local(c).contains(cart.key()),
                    "background ZIP choice to SAF, readback and authentic local marker");
            Files.checkDestinationName(c.getContentResolver(), tree, id + ".zip");
            t.ok(true, "no ZIP left on storage");
        } finally {
            deleteDocument(c.getContentResolver(), saved);
            Transfer.prefs(c).edit().remove("local:" + cart.key()).commit();
        }
    }
    void run(Context c) throws Exception {
        File update = File.createTempFile("update-", ".apk", c.getCacheDir());
        try {
            Transfer.recover(c);
            t.ok(update.isFile(), "library recovery leaves a freshly verified OTA file alone");
        } finally {
            update.delete();
        }
        t.ok(Sheets.symbol("Bewaar als favoriet").equals("liked")
                        && Sheets.symbol("Verwijder uit favorieten").equals("liked")
                        && Sheets.symbol("Verder via TorBox").equals("download")
                        && Sheets.symbol("Ververs voor beschikbaarheid").equals("search")
                        && Sheets.symbol("Spelinfo").equals("info")
                        && Sheets.symbol("Andere bestanden").equals("search")
                        && Sheets.symbol("Downloads & bronnen").equals("boeken")
                        && Sheets.symbol("BlueRoms").equals("badge:BR")
                        && Sheets.symbol("Edge Emulation").equals("badge:EE")
                        && Sheets.symbol("RomsPure").equals("badge:RP")
                        && Sheets.symbol("MDK Arcade").equals("badge:MK")
                        && Sheets.tone("badge:BR") == Papier.INKTEN[6],
                "distinct action icons and registry-driven source badges for single and dual controls");
        t.ok(Systems.entries.size() >= 113,
                "113+ console categories including Overig");
        t.ok("GC".equals(Systems.canonical("GameCube")) && "PS1".equals(Systems.canonical("PSX"))
                        && "MD".equals(Systems.canonical("Genesis")),
                "canonical aliases");
        t.ok("Overig".equals(Files.system("A.bin")) && "Overig".equals(Files.system("A.zip"))
                        && Systems.fits("GB", "a.gb") && !Systems.fits("NES", "a.gb"),
                "ambiguous files and incompatible console");
        t.ok(!Files.supported("loose.cue") && !Files.supported("track.gdi") && !Files.supported("game.apk"),
                "no standalone descriptors or APK");
        t.ok(Systems.keep(Transfer.prefs(c), "MAME") && !Systems.keep(Transfer.prefs(c), "GBA"),
                "arcade default preserved");
        t.ok(new Box.State(new JSONObject(READY.replace("test.gb", "single.zip"))).files.size() == 1,
                "real ZIP allowed, TorBox whole-pack ZIP excluded");
        Game g = new Game("Example", "Game Boy", "test");
        g.file = "Example.gb";
        g.bytes = 4;
        g.crc32 = "1234ABCD";
        Game v = new Game("Example", "GB", "test");
        t.ok(!Media.id(g).equals(Media.id(v))
                        && Media.id(g).equals(Media.id(Offline.snapshot(Arrays.asList(g)).get(0))),
                "identity scoped by release and retained offline");
        t.rejected("image URI cannot reach file",
                () -> Media.validate("https://raw.githubusercontent.com/a/b/main/title.gb"));
        t.rejected("wrong image host", () -> Media.validate("https://example.com/image.png"));
        t.rejected("encoded image traversal",
                () -> Media.validate("https://raw.githubusercontent.com/a/%2e%2e/b.jpg"));
        t.rejected("no image redirects", () -> Media.decode(redirect("https://example.org")));
        t.rejected("no fake bitmap",
                ()
                        -> Media.decode(
                                new Reply(200, null, "image/png", 4, new ByteArrayInputStream(utf("TEST")))));
        t.rejected("oversized bitmap", () -> Media.decode(new Reply(200, null, "image/png", 5 * MB, null)));
        byte[] file = utf("TEST");
        String sum = sum(file);
        JSONObject rel = release(4, sum.length());
        Fake anonFake = new Fake(
                json(repo), json(rel.toString()), json(repo), bytes(sum), redirect(redirectURL), data(file));
        Net anonNet = new Net(anonFake);
        Updates.Release anonRel = Updates.latest(anonNet, null);
        t.ok(anonRel.newer("2.3") && !anonRel.newer("2.4") && !anonRel.newer("2.11"),
                "stable upgrade version order");
        Updates.Release fourPart = new Updates.Release(release(4, sum.length()).put("tag_name", "v0.7.0.5"));
        t.ok(fourPart.newer("0.7.0.4") && !fourPart.newer("0.7.0.5") && !fourPart.newer("0.7.1.0")
                        && !fourPart.newer("?"),
                "4-part semantic versions (0.7.0.4 -> 0.7.0.5) accepted and invalid current version rejected");
        // Verify backward compatibility with legacy DuoDeck.apk release assets as well as DuoShop.apk
        Updates.Release legacyRel = new Updates.Release(
                new JSONObject(rel.toString().replace("DuoShop.apk", "DuoDeck.apk")));
        t.ok("DuoDeck.apk".equals(legacyRel.apk.optString("name"))
                        && "DuoShop.apk".equals(fourPart.apk.optString("name")),
                "Updates prefers DuoShop.apk while staying compatible with legacy DuoDeck.apk releases");
        // 0.7.0.1 Download Engine Contracts: DirectDownloader, DownloadMethod (Auto/Direct/TorBox only), DownloadQueue & native C++ 7z
        t.ok(DirectDownloader.isAllowedDirectHost("downloads.consoleroms.com")
                        && DirectDownloader.isAllowedDirectHost("s2.hexrom.com")
                        && DirectDownloader.isAllowedDirectHost("downloads.retrostic.com")
                        && DirectDownloader.isAllowedDirectHost("download.ps2chd.com")
                        && !DirectDownloader.isAllowedDirectHost("evil.example")
                        && !DirectDownloader.isAllowedDirectHost("downloads.consoleroms.com.evil.org")
                        && !DirectDownloader.isAllowedDirectHost("127.0.0.1"),
                "DirectDownloader enforces strict ROM host allowlist and rejects untrusted/loopback hosts");
        t.ok(DirectDownloader.parseTotalFromRange("bytes 0-0/1442100") == 1442100L
                        && DirectDownloader.parseTotalFromRange("bytes 0-1023/*") == -1L
                        && DirectDownloader.parseTotalFromRange(null) == -1L,
                "DirectDownloader parses HTTP 206 Content-Range totals accurately");
        t.ok(DownloadMethod.ALL.size() == 3 && DownloadMethod.STRICT.equals(DownloadMethod.ALL.get(2))
                        && DownloadMethod.AUTO.equals(DownloadMethod.ALL.get(0))
                        && DownloadMethod.DIRECT.equals(DownloadMethod.ALL.get(1)),
                "DownloadMethod exposes AUTO, DIRECT and strict TorBox-only modes");
        SharedPreferences dmPrefs = c.getSharedPreferences("dm-test-fixture", 0);
        dmPrefs.edit().clear().commit();
        try {
            t.ok(DownloadMethod.AUTO.equals(DownloadMethod.current(dmPrefs))
                            && DownloadMethod.torboxReserve(dmPrefs),
                    "DownloadMethod defaults to AUTO with TorBox reserve enabled");
            DownloadMethod.setTorboxReserve(dmPrefs, false);
            t.ok(DownloadMethod.DIRECT.equals(DownloadMethod.current(dmPrefs))
                            && !DownloadMethod.torboxReserve(dmPrefs),
                    "DownloadMethod.setTorboxReserve(false) persists DIRECT-only mode");
            dmPrefs.edit().putString("downloadMethod", DownloadMethod.TORBOX).commit();
            t.ok(DownloadMethod.strict(dmPrefs) && !DownloadMethod.torboxReserve(dmPrefs),
                    "legacy TorBox preference never grants direct downloads");
            DownloadMethod.set(dmPrefs, DownloadMethod.TORBOX);
            t.ok(DownloadMethod.STRICT.equals(dmPrefs.getString("downloadMethod", "")),
                    "DownloadMethod.set normalizes legacy TORBOX to STRICT");
            dmPrefs.edit().putString("downloadMethod", "unknown").commit();
            t.ok(DownloadMethod.strict(dmPrefs), "unknown delivery preference fails closed");
            dmPrefs.edit().putInt("downloadMethod", 123).commit();
            t.ok(DownloadMethod.strict(dmPrefs), "malformed delivery preference fails closed");
            Vault cleanVault = new Vault(c);
            Game directGame = new Game("Mario", "N64", "ConsoleROMs");
            directGame.link = "https://downloads.consoleroms.com/roms/Mario.zip";
            t.ok(DownloadMethod.isDirectSource(directGame)
                            && !DownloadMethod.needsAccount(DownloadMethod.AUTO, directGame, cleanVault)
                            && !DownloadMethod.needsAccount(DownloadMethod.DIRECT, directGame, cleanVault),
                    "Direct ROM sources require zero cloud account in AUTO and DIRECT modes");
        } finally {
            dmPrefs.edit().clear().commit();
        }
        t.ok(Archives.native7zReady(),
                "Native C++ 7-Zip (lib7-Zip-JBinding.so, 16 KiB aligned) loads cleanly on Android ABI");
        // 0.7.0.5 Hardening Regression Checks (OwnedRoms, Files, Box, Scrapers, Catalog, Media, Scene, Guide, Systems)
        t.ok(OwnedRoms.isRomFile("Switch", "Zelda [01007EF00011E000][v65536].nsp")
                        && !OwnedRoms.isRomFile("Switch", "Zelda [01007EF00011E800][v65536].nsp")
                        && !OwnedRoms.isRomFile("Switch", "Zelda DLC [01007EF00011E001][v0].nsp"),
                "OwnedRoms keeps revised Switch base ...000 games and excludes ...800 updates & ...001 DLCs");
        t.ok(OwnedRoms.isRomFile("Switch", "Turnip Boy Commits Tax Evasion.nsp")
                        && OwnedRoms.isRomFile("C64", "Kickstart.d64")
                        && !OwnedRoms.isRomFile("Switch", "mesa_turnip_v25.1.0.zip")
                        && !OwnedRoms.isRomFile("Amiga", "kickstart.rom"),
                "OwnedRoms scopes GPU driver & BIOS keywords without false-blocking real game titles");
        t.ok("supermarioworld".equals(OwnedRoms.titleKey("Super Mario World (USA) [!].sfc"))
                        && "Final Fantasy X".equals(OwnedRoms.stripExt("Final Fantasy X.iso.gz"))
                        && "Super Mario World".equals(new OwnedRoms.Entry("SNES", "Super Mario World (USA) [!].sfc", "", 1).displayTitle()),
                "OwnedRoms strips bracket tags and compound .iso.gz extensions cleanly");
        t.ok("2600".equals(Scene.shortCode("A2600")) && "5200".equals(Scene.shortCode("A5200"))
                        && "7800".equals(Scene.shortCode("A7800")) && "X360".equals(Scene.shortCode("Xbox360")),
                "Scene.shortCode displays crisp 4-char console badges (A2600 -> 2600, Xbox360 -> X360)");
        t.ok(Systems.fits("PS2", "Metal Gear.m3u") && Systems.fits("WiiU", "Mario.rpx")
                        && Systems.fits("Xbox360", "Halo.xex") && Systems.fits("GBA", "Zelda.agb"),
                "Systems supports m3u, rpx, xex and agb ROM extensions");
        Files.validate(new byte[] {'P', 'K', 3, 4}, 4, "game.vpk");
        Files.validate(new byte[] {'P', 'K', 3, 4}, 4, "game.arduboy");
        t.ok("new-geo".equals(ConsoleRoms.SCOPES.get("NeoGeo"))
                        && "NeoGeo".equals(ConsoleRoms.PLATFORMS.get("new-geo"))
                        && "NeoGeo".equals(ConsoleRoms.PLATFORMS.get("neo-geo")),
                "ConsoleRoms preserves live /roms/new-geo scope and parses both new-geo and neo-geo");
        String hexSearchHtml = "<div class=\"custom-card\"><a href=\"https://hexrom.com/untagged-game/\">"
                + "<h2>Untagged Game</h2></a></div>";
        t.ok(HexRom.parse(hexSearchHtml, "GBA", false).isEmpty()
                        && HexRom.parse(hexSearchHtml, "GBA", true).size() == 1,
                "HexRom search mode never misassigns untagged games to scope while browse mode keeps them");
        t.ok("A – B 'C' é ™".equals(BlueRoms.unescape("A &ndash; B &rsquo;C&rsquo; &eacute; &trade;")),
                "BlueRoms.unescape decodes common typographic & accented HTML entities");
        Game p1 = new Game("Pokémon Emerald", "GBA", "BlueRoms");
        p1.link = "https://example.org/a.zip";
        Game p2 = new Game("Pokemon Emerald", "GBA", "HexRom");
        p2.link = "https://example.org/b.zip";
        List<Group> mergedPokemon = Catalog.filter(
                Arrays.asList(Arrays.asList(p1, p2)), "", "GBA", Collections.emptySet());
        t.ok(mergedPokemon.size() == 1 && mergedPokemon.get(0).choices.size() == 2,
                "Catalog.filter merges accent-folded titles (Pokémon + Pokemon) into one multi-source group");
        Media.validate("https://raw.githubusercontent.com/libretro-thumbnails/Nintendo_-_Game_Boy_Advance/master/Named_Boxarts/Pok%C3%A9mon%20Emerald%20%231.png");
        t.ok(!Media.loadUrl(null, "https://evil.example/a.png", null),
                "Media.loadUrl returns false cleanly for invalid URLs without spinning");
        t.ok(!Guide.all.get("GBA").thumbnail("Game \"Special\" Edition").contains("\""),
                "Guide.thumbnail sanitizes quotes cleanly");
        t.ok(new Box(new Net(new Fake(json("{success:true,data:null}"))), FAKE).library(false, 0).length() == 0,
                "Box safely handles JSONObject.NULL data responses without throwing JSONException");
        // Pass 2 Hardening Regression Checks (BackgroundRunner UIDT deadlock, DownloadQueue.prepend, SoundEngine focus)
        DownloadQueue.clear(c);
        BackgroundRunner.running = true;
        BackgroundRunner.startingKey = "uidt-deadlock-key";
        t.ok(!BackgroundRunner.canStartFromJob(c) && !BackgroundRunner.running
                        && BackgroundRunner.startingKey.isEmpty(),
                "BackgroundRunner.canStartFromJob clears stale UIDT state when queue was emptied");
        DownloadQueue.Entry q1 = new DownloadQueue.Entry("q1", "First Game", "GBA", "gba:first", "BlueRoms",
                DownloadMethod.AUTO, "direct", "", "", "", "first.gba", 1024, true, "", "", false, false, -1,
                "", "", "", "", "", 1L);
        DownloadQueue.Entry q2 = new DownloadQueue.Entry("q2", "Paused Game", "GBA", "gba:paused", "BlueRoms",
                DownloadMethod.AUTO, "direct", "", "", "", "paused.gba", 1024, true, "", "", false, false, -1,
                "", "", "", "", "", 2L);
        DownloadQueue.add(c, q1);
        DownloadQueue.prepend(c, q2);
        List<DownloadQueue.Entry> qList = DownloadQueue.all(c);
        t.ok(qList.size() == 2 && "gba:paused".equals(qList.get(0).key) && "gba:first".equals(qList.get(1).key),
                "DownloadQueue.prepend re-inserts system-paused item at head ahead of queued entries");
        BackgroundRunner.running = true;
        BackgroundRunner.startingKey = "gba:paused";
        DownloadQueue.remove(c, "gba:paused");
        t.ok(DownloadQueue.size(c) == 1 && "gba:first".equals(BackgroundRunner.startingKey),
                "DownloadQueue.remove shifts deferred startingKey to new head entry without blocking removed game");
        DownloadQueue.remove(c, "gba:first");
        t.ok(DownloadQueue.size(c) == 0 && !BackgroundRunner.running && BackgroundRunner.startingKey.isEmpty(),
                "DownloadQueue.remove clears idle UIDT scheduling state when last queued entry is removed");

        // 0.8.0.1 Feature Suite Regression Checks:
        // 1. Backup JSON round-trip + STRICT zero-secret verification
        SharedPreferences bp1 = c.getSharedPreferences("isolated-backup-1", 0);
        SharedPreferences bp2 = c.getSharedPreferences("isolated-backup-2", 0);
        try {
            bp1.edit().clear()
                    .putBoolean("unzip", false)
                    .putInt("regionPref", RegionPref.USA)
                    .putString("downloadMethod", DownloadMethod.DIRECT)
                    .putInt("controllerLayout", Controls.LAYOUT_XBOX)
                    .putBoolean("wifiOnly", true)
                    .putInt("theme", 1)
                    .putInt("inktkleur", 7)
                    .putInt("libSort", 2)
                    .putBoolean("keep.PS1", true)
                    .putBoolean("hide.WiiU", true)
                    .putBoolean("on." + HexRom.ID, false)
                    .putBoolean("on." + EdgeEmu.ID, false)
                    .putString("star.GBA zelda", "{\"title\":\"Zelda\",\"system\":\"GBA\"}")
                    .putString("recentSearches", "[\"zelda\",\"mario\"]")
                    .putString("map.Hoofdmap", "content://secret-root/tree/primary:ROMs")
                    .putString("map.GB", "content://secret-gb/tree/primary:GB")
                    .putString("torbox_key", "tb_super_secret_token_999")
                    .commit();
            Set<String> srcStars = new HashSet<>(Arrays.asList("GBA zelda", "PS1 mgs"));
            JSONObject exported = Backup.buildJson(c, bp1, srcStars);
            String jsonText = exported.toString();
            t.ok(!jsonText.contains("secret-root") && !jsonText.contains("secret-gb")
                            && !jsonText.contains("tb_super_secret_token_999")
                            && !jsonText.contains("map.Hoofdmap") && !jsonText.contains("torbox_key")
                            && !jsonText.contains("askMethod") && !jsonText.contains("askSource")
                            && exported.optJSONArray("userSources") == null,
                    "Backup.buildJson strictly excludes SAF URIs, API keys, secret prefs, and removed userSources");
            Backup.Summary parsed = Backup.parse(jsonText);
            t.ok(parsed.favorites == 2 && parsed.settings >= 10, "Backup.parse validates schema & counts");
            bp2.edit().clear().commit();
            Set<String> dstStars = new HashSet<>(Collections.singleton("SNES chrono"));
            int totalFavs = Backup.apply(bp2, dstStars, parsed);
            t.ok(totalFavs == 3 && dstStars.contains("GBA zelda") && dstStars.contains("PS1 mgs")
                            && dstStars.contains("SNES chrono")
                            && !bp2.getBoolean("unzip", true)
                            && bp2.getInt("regionPref", 0) == RegionPref.USA
                            && DownloadMethod.DIRECT.equals(DownloadMethod.current(bp2))
                            && bp2.getInt("controllerLayout", 0) == Controls.LAYOUT_XBOX
                            && bp2.getBoolean("wifiOnly", false)
                            && bp2.getInt("theme", 2) == 1
                            && bp2.getInt("inktkleur", 0) == 7
                            && bp2.getInt("libSort", 0) == 2
                            && bp2.getBoolean("keep.PS1", false)
                            && bp2.getBoolean("hide.WiiU", false)
                            && !bp2.getBoolean("on." + HexRom.ID, true)
                            && !bp2.getBoolean("on." + EdgeEmu.ID, true)
                            && !bp2.contains("map.Hoofdmap") && !bp2.contains("torbox_key"),
                    "Backup.apply merges favorites and restores built-in source toggles, downloadMethod, controllerLayout, and non-secret prefs cleanly");
            // Legacy backup with dlMethod="torbox", userSources, and removed askMethod/askSource migrates cleanly
            JSONObject legacyJson = new JSONObject(jsonText);
            legacyJson.put("userSources", new org.json.JSONArray()
                    .put(new JSONObject().put("id", "user:ab12cd34").put("name", "Legacy Mirror")));
            legacyJson.getJSONObject("preferences")
                    .put("dlMethod", "torbox").put("askMethod", true).put("askSource", true);
            Backup.apply(bp2, dstStars, Backup.parse(legacyJson.toString()));
            t.ok(DownloadMethod.strict(bp2)
                            && !bp2.contains("askMethod") && !bp2.contains("askSource"),
                    "legacy backup protects TorBox-only preference and ignores retired options");
            DownloadMethod.set(bp2, DownloadMethod.AUTO);
            DownloadMethod.set(bp1, DownloadMethod.STRICT);
            SourceHealth.record(bp1, "ROMSFUN", "Direct", true, 1_000_000L, 400L);
            String policy = Backup.buildJson(c, bp1, srcStars).toString();
            Backup.Summary linked = Backup.parse(policy);
            t.ok(!policy.contains(SourceHealth.PREFIX) && Backup.wouldChangeRoute(bp2, linked),
                    "only download preference is transferable, never device statistics");
            Backup.apply(bp2, dstStars, linked);
            t.ok(DownloadMethod.strict(bp2) && !Backup.wouldChangeRoute(bp2, parsed),
                    "TorBox-only preference survives backup and restore");
            Backup.apply(bp2, dstStars, parsed);
            t.ok(DownloadMethod.strict(bp2), "an earlier backup cannot silently allow direct downloads");
            t.rejected("Backup.parse rejects non-DuoShop JSON", () -> Backup.parse("{\"format\":\"other\",\"version\":1}"));
            t.rejected("Backup.parse rejects future schema version", () -> Backup.parse("{\"format\":\"duoshop-backup\",\"version\":99}"));
            t.rejected("Backup.parse rejects invalid JSON", () -> Backup.parse("{not-json"));
            StringBuilder deepJson = new StringBuilder();
            for (int di = 0; di < 40; di++) deepJson.append('[');
            for (int di = 0; di < 40; di++) deepJson.append(']');
            t.rejected("Backup.parse rejects deeply nested JSON before StackOverflow", () -> Backup.parse(deepJson.toString()));
        } finally {
            bp1.edit().clear().commit();
            bp2.edit().clear().commit();
        }

        // 3. RegionPref ranking & filtering
        Game rUsa = new Game("Super Metroid", "SNES", "BlueRoms");
        rUsa.region = "USA";
        Game rEur = new Game("Super Metroid", "SNES", "BlueRoms");
        rEur.region = "Europe";
        Game rJpn = new Game("Super Metroid", "SNES", "BlueRoms");
        rJpn.region = "Japan";
        t.ok(RegionPref.rank(rUsa, RegionPref.USA) < RegionPref.rank(rEur, RegionPref.USA)
                        && RegionPref.rank(rEur, RegionPref.EUROPE) < RegionPref.rank(rUsa, RegionPref.EUROPE)
                        && RegionPref.rank(rJpn, RegionPref.JAPAN) < RegionPref.rank(rUsa, RegionPref.JAPAN)
                        && RegionPref.rank(rEur, RegionPref.AUTO) < RegionPref.rank(rJpn, RegionPref.AUTO),
                "RegionPref.rank orders USA/Europe/Japan accurately per user preference");
        Group gUsaOnly = new Group();
        gUsaOnly.choices.add(rUsa);
        Group gEurOnly = new Group();
        gEurOnly.choices.add(rEur);
        t.ok(RegionPref.matchesFilter(gUsaOnly, RegionPref.USA)
                        && !RegionPref.matchesFilter(gEurOnly, RegionPref.USA)
                        && RegionPref.matchesFilter(gEurOnly, RegionPref.EUROPE)
                        && !RegionPref.matchesFilter(gUsaOnly, RegionPref.JAPAN),
                "RegionPref.matchesFilter filters USA/Europe/Japan game groups accurately");
        Game dukeUsa = new Game("Duke Nukem 3D", "N64", "BlueRoms");
        dukeUsa.region = "USA";
        Game musashiJp = new Game("Brave Fencer Musashi", "PS1", "BlueRoms");
        musashiJp.region = "Japan";
        Group gDuke = new Group(); gDuke.choices.add(dukeUsa);
        Group gMusashi = new Group(); gMusashi.choices.add(musashiJp);
        t.ok(!RegionPref.matchesFilter(gDuke, RegionPref.EUROPE)
                        && !RegionPref.matchesFilter(gMusashi, RegionPref.USA),
                "RegionPref word boundaries never misclassify 'Duke' as UK/Europe or 'Musashi' as USA");

        // 4. Playlists multi-disc parsing, region isolation, format priority & dotfile defense
        t.ok(Playlists.discNumber("Final Fantasy VII (USA) (Disc 1).chd") == 1
                        && Playlists.discNumber("Final Fantasy VII (USA) (Disc 2 of 3).chd") == 2
                        && Playlists.discNumber("Metal Gear Solid (Europe) (CD 1).cue") == 1
                        && Playlists.discNumber("Super Mario 64 (USA).z64") == -1
                        && Playlists.extPriority("game.cue") < Playlists.extPriority("game.img")
                        && Playlists.baseWithoutDisc("(Disc 1) .hidden.chd").isEmpty()
                        && !Playlists.isSafePlaylistName("..m3u")
                        && Systems.fits("GC", "Resident Evil 4.m3u")
                        && Systems.fits("PSP", "Trails.m3u")
                        && OwnedRoms.isRomFile("GC", "Resident Evil 4.m3u"),
                "Playlists parses (Disc N of M), prioritizes .cue over .img, blocks dotfiles, and supports GC/PSP/PS3 .m3u");
        String bUsa = Playlists.baseWithoutDisc("Final Fantasy VII (USA) (Disc 1).chd");
        String bUsa2 = Playlists.baseWithoutDisc("Final Fantasy VII (USA) (Disc 2).chd");
        String bEur = Playlists.baseWithoutDisc("Final Fantasy VII (Europe) (Disc 1).chd");
        t.ok(bUsa.equals(bUsa2) && !bUsa.equals(bEur) && bUsa.contains("USA") && bEur.contains("Europe"),
                "Playlists.baseWithoutDisc groups same-region discs and NEVER mixes USA with Europe");

        // 5. DownloadQueue pause/resume, moveToFront & DirectDownloader partial .meta round-trip
        DownloadQueue.clear(c);
        DownloadQueue.Entry dq1 = new DownloadQueue.Entry("dq1", "Alpha", "GBA", "gba:alpha", "HexRom",
                DownloadMethod.DIRECT, "direct", "", "", "", "alpha.zip", 10_000_000, true, "", "", false, false, -1,
                "", "", "", "", "", 1L);
        DownloadQueue.Entry dq2 = new DownloadQueue.Entry("dq2", "Beta", "GBA", "gba:beta", "HexRom",
                DownloadMethod.DIRECT, "direct", "", "", "", "beta.zip", 10_000_000, true, "", "", false, false, -1,
                "", "", "", "", "", 2L);
        DownloadQueue.Entry dq3 = new DownloadQueue.Entry("dq3", "Gamma", "GBA", "gba:gamma", "HexRom",
                DownloadMethod.DIRECT, "direct", "", "", "", "gamma.zip", 10_000_000, true, "", "", false, false, -1,
                "", "", "", "", "", 3L);
        DownloadQueue.add(c, dq1);
        DownloadQueue.add(c, dq2);
        DownloadQueue.add(c, dq3);
        t.ok(DownloadQueue.moveToFront(c, "gba:gamma")
                        && "gba:gamma".equals(DownloadQueue.all(c).get(0).key),
                "DownloadQueue.moveToFront promotes queued entry to #1 priority");
        DownloadQueue.prepend(c, dq1.withPaused(true, 4_000_000L));
        t.ok(DownloadQueue.size(c) == 3 && DownloadQueue.unpausedSize(c) == 2,
                "DownloadQueue distinguishes paused items from unpaused queued count");
        DownloadQueue.Entry popped = DownloadQueue.popNext(c);
        t.ok(popped != null && "gba:gamma".equals(popped.key) && DownloadQueue.size(c) == 2,
                "DownloadQueue.popNext skips paused entries and pops first unpaused entry");
        t.ok(DownloadQueue.resume(c, "gba:alpha")
                        && !DownloadQueue.all(c).get(0).paused
                        && "gba:alpha".equals(DownloadQueue.all(c).get(0).key),
                "DownloadQueue.resume unpauses entry and moves it to #1 priority");
        File pFile = DownloadQueue.partialFile(c, "dq1");
        try {
            try (RandomAccessFile raf = new RandomAccessFile(pFile, "rw")) {
                raf.setLength(1000L);
            }
            String srcId = "downloads.consoleroms.com/rom.zip|etag-123";
            try (FileWriter fw = new FileWriter(DirectDownloader.metaFile(pFile))) {
                fw.write("v2\n1000\n2\n" + srcId + "\n0:250:499\n500:700:999\n");
            }
            long savedPart = DirectDownloader.savedPartialBytes(pFile);
            long[] curRes = DirectDownloader.loadResumeCursors(pFile, 1000L, srcId, new long[] {0L, 500L}, new long[] {499L, 999L});
            t.ok(savedPart == 450L && curRes != null && curRes[0] == 250L && curRes[1] == 700L
                            && DirectDownloader.loadResumeCursors(pFile, 2000L, srcId, new long[] {0L, 500L}, new long[] {499L, 999L}) == null
                            && DirectDownloader.loadResumeCursors(pFile, 1000L, "other.host/other.zip", new long[] {0L, 500L}, new long[] {499L, 999L}) == null,
                    "DirectDownloader v2 .meta binds resume cursors to source identity & rejects size/mirror mismatches");
            for (String malformed : Arrays.asList("0:600:599\n500:700:999", "0:250:399\n500:700:999",
                    "0:500:499\n500:700:750", "0:501:499\n500:700:999")) {
                try (FileWriter fw = new FileWriter(DirectDownloader.metaFile(pFile))) {
                    fw.write("v3\n1000\n2\n" + Media.digest(utf(srcId)) + "\n" + malformed + "\n");
                }
                t.ok(DirectDownloader.savedPartialBytes(pFile, 1000L, srcId) == 0L,
                        "overlaps, gaps, >100% progress and broken resume cursor ranges are ignored");
            }
        } finally {
            DownloadQueue.clear(c);
        }
        t.ok(!pFile.exists() && !DirectDownloader.metaFile(pFile).exists(),
                "DownloadQueue.clear deletes paused partial and .meta files cleanly");

        // 6. 0.8.0.3 Bugrun regression suite: SSRF, RegionPref, Store matching, OwnedRoms, Playlists, DownloadQueue, Updates
        t.ok(!Net.isPublicAddress(java.net.InetAddress.getByName("100.64.0.1"))
                        && !Net.isPublicAddress(java.net.InetAddress.getByName("0.0.0.1"))
                        && !Net.isPublicAddress(java.net.InetAddress.getByName("198.18.0.1"))
                        && !Net.isPublicAddress(java.net.InetAddress.getByName("224.0.0.1"))
                        && !Net.isPublicAddress(java.net.InetAddress.getByName("240.0.0.1"))
                        && !Net.isPublicAddress(java.net.InetAddress.getByName("2001:db8::1"))
                        && !Net.isPublicAddress(java.net.InetAddress.getByName("2002:0a00:0001::1"))
                        && !Net.isPublicAddress(java.net.InetAddress.getByName("2001:0000:4136:e378::1"))
                        && Net.isPublicAddress(java.net.InetAddress.getByName("1.1.1.1")),
                "Net.isPublicAddress blocks CGNAT, 0/8, benchmark, multicast, reserved, 6to4, Teredo & doc IPv6");
        t.ok(Net.containsSecret("https://x.example/?k=Ab%2531cD", "ab1cd")
                        && !Net.containsSecret("https://x.example/100%25%20Super%20Mario.zip", "secret123")
                        && !Net.containsSecret("https://x.example/?k=safe", "secret123"),
                "Net.containsSecret catches multi-encoded case-insensitive secret leaks without rejecting literal %25");
        String hexHash = HexRom.encodePathSpaces("https://s1.hexrom.com/rom/Game #1 [!] (USA).zip");
        t.ok(hexHash.contains("%23") && hexHash.contains("%5B") && hexHash.contains("%5D")
                        && Net.https(hexHash).getHost().equals("s1.hexrom.com"),
                "HexRom.encodePathSpaces encodes '#' and bracket chars in ROM paths cleanly");
        t.ok(RegionPref.rankFileName("https://s1.hexrom.com/rom/Super Mario World (Japan) (Rev 1).zip", RegionPref.AUTO)
                        > RegionPref.rankFileName("https://s1.hexrom.com/rom/Super Mario World (USA).zip", RegionPref.AUTO),
                "RegionPref.rankFileName never mistakes 'World' in game title for a World region tag");
        Catalog.Game smwEur = new Catalog.Game("Super Mario World (Europe)", "SNES", "BlueRoms");
        Catalog.Game wiiuEur = new Catalog.Game("Mario Kart 8 (Wii U) (Europe)", "WiiU", "BlueRoms");
        Catalog.Game nlGame = new Catalog.Game("Professor Layton (NL)", "DS", "HexRom");
        Catalog.Game usGame = new Catalog.Game("Metroid Fusion (US)", "GBA", "HexRom");
        Catalog.Game worldGame = new Catalog.Game("Tetris (World)", "GB", "BlueRoms");
        t.ok(!RegionPref.matchesGameFilter(smwEur, RegionPref.USA)
                        && RegionPref.matchesGameFilter(smwEur, RegionPref.EUROPE)
                        && !RegionPref.matchesGameFilter(wiiuEur, RegionPref.USA)
                        && RegionPref.matchesGameFilter(wiiuEur, RegionPref.EUROPE)
                        && RegionPref.matchesGameFilter(nlGame, RegionPref.EUROPE)
                        && RegionPref.matchesGameFilter(usGame, RegionPref.USA)
                        && RegionPref.matchesGameFilter(worldGame, RegionPref.JAPAN),
                "RegionPref avoids title & (Wii U) false hits, handles (NL)/(US), and includes (World) for Japan");
        t.ok(!Store.sameTitleMatch(new Catalog.Game("Grand Theft Auto", "PS1", ""),
                                new Catalog.Game("Grand Theft Auto: San Andreas", "PS2", ""))
                        && !Store.sameTitleMatch(new Catalog.Game("Super Mario World", "SNES", ""),
                                new Catalog.Game("Super Mario World 2: Yoshi's Island", "SNES", ""))
                        && Store.sameTitleMatch(new Catalog.Game("The Legend of Zelda: The Minish Cap", "GBA", ""),
                                new Catalog.Game("Legend of Zelda, The - The Minish Cap (Europe)", "GBA", "")),
                "Store.sameTitleMatch rejects subtitled spin-offs/sequels while matching genuine editions");
        t.ok(OwnedRoms.isRomFile("Switch", "Turnip_Boy_Commits_Tax_Evasion.nsp")
                        && OwnedRoms.isRomFile("PS2", "God of War.zso")
                        && Systems.fits("PS2", "God of War.zso")
                        && !OwnedRoms.isRomFile("Switch", "Game [Update 1.3.0].nsp")
                        && !OwnedRoms.isRomFile("Switch", "Game (DLC Pack).nsp"),
                "OwnedRoms keeps Turnip Boy and PS2 .zso while filtering Update/DLC variants");
        t.ok(Playlists.discOrder("Game (Disc 1) (Side A).cue") < Playlists.discOrder("Game (Disc 1) (Side B).cue")
                        && Playlists.discOrder("Game (Disc 1) (Side B).cue") < Playlists.discOrder("Game (Disc 2) (Side A).cue")
                        && Playlists.formatM3u(Arrays.asList(
                                        new Playlists.DiscRef("Sub/Disc 1.cue", 10),
                                        new Playlists.DiscRef("Sub/Disc 2.cue", 20)))
                                .equals("Sub/Disc 1.cue\nSub/Disc 2.cue\n")
                        && Playlists.formatM3u(Collections.singletonList(
                                        new Playlists.DiscRef("../escape.cue", 10))).isEmpty(),
                "Playlists preserves multi-side disc ordering & safe subfolder CUE paths while rejecting traversal");
        Catalog.Game magGame = new Catalog.Game("MagnetTest", "GBA", "BlueRoms");
        magGame.link = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&tr=https://priv.tracker/passkey=TOPSECRET";
        DownloadQueue.Entry magEntry = DownloadQueue.Entry.fromGame(
                magGame, "MagnetTest", "GBA", "gba:mag", DownloadMethod.TORBOX, true, "");
        DownloadQueue.Entry withRef = magEntry.withTorBoxRef(new Box.Ref(false, false, 777L));
        DownloadQueue.Entry roundTrip = DownloadQueue.Entry.fromJson(withRef.toJson());
        t.ok(!magEntry.link.contains("TOPSECRET") && magEntry.link.startsWith("magnet:?xt=urn:btih:0123456789abcdef")
                        && "torbox_ref".equals(roundTrip.kind) && roundTrip.refId == 777L,
                "DownloadQueue strips magnet trackers/passkeys and persists TorBox refs across resume");
        try {
            DownloadQueue.add(c, dq1);
            DownloadQueue.add(c, dq2);
            DownloadQueue.clearExcept(c, dq1.id);
            t.ok(DownloadQueue.size(c) == 1 && dq1.id.equals(DownloadQueue.all(c).get(0).id),
                    "DownloadQueue.clearExcept preserves active entry while clearing queued items");
        } finally {
            DownloadQueue.clear(c);
        }
        t.rejected("oversized release tag rejected",
                () -> new Updates.Release(release(4, 77).put("tag_name", "v999999999999.0")));
        t.ok(!anonRel.newer("999999999999.0") && !anonRel.newer("2147483648.0"),
                "Updates.Release.newer handles oversized version numbers without NumberFormatException");
        Catalog.Game pkY = new Catalog.Game("Pokemon Y", "3DS", "BlueRoms");
        t.ok(Library.bestMatch("3DS", "Pokemon X (USA).3ds", Collections.singletonList(pkY)) == null,
                "Library.bestMatch never cross-matches single-letter sequels (Pokemon X vs Pokemon Y)");
        t.ok(Arrays.equals(Updates.download(anonNet, null, anonRel), file) && anonFake.urls.size() == 6
                        && anonFake.bearers.get(0) == null && anonFake.bearers.get(4) == null
                        && anonFake.bearers.get(5) == null,
                "tokenless public release flow sends no Authorization header");
        Fake f = new Fake(
                json(repo), json(rel.toString()), json(repo), bytes(sum), redirect(redirectURL), data(file));
        Net net = new Net(f);
        Updates.Release r = Updates.latest(net, FAKE);
        t.ok(Arrays.equals(Updates.download(net, FAKE, r), file) && f.urls.size() == 6
                        && f.bearers.get(5) == null && FAKE.equals(f.bearers.get(4)),
                "optional token release flow and anonymous redirected asset");
        t.rejected("bad SHA256",
                () -> Updates.download(new Net(new Fake(json(repo), bytes(sum), bytes("FAIL"))), null, r));
        Updates.owner(new JSONObject(repo).put("private", true).put("visibility", "private"));
        Updates.owner(new JSONObject(repo).put("private", false).put("visibility", "public"));
        t.rejected("different owner", () -> Updates.owner(new JSONObject(repo.replace("29347681", "1"))));
        t.rejected("repo alias",
                () -> Updates.owner(new JSONObject(repo.replace("chendo24/DuoDeck", "otherapp"))));
        t.rejected("release prerelease", () -> new Updates.Release(release(4, 77).put("prerelease", true)));
        t.rejected("release asset alias",
                ()
                        -> new Updates.Release(
                                new JSONObject(rel.toString().replace("DuoShop.apk", "Alias.apk"))));
        t.rejected("redirect different repo",
                () -> Updates.redirect(redirectURL.replace("1507707308", "123"), FAKE));
        t.rejected("redirect host boundary",
                () -> Updates.redirect(redirectURL.replace(".com/", ".com.test/"), FAKE));
        t.rejected("release redirect chain",
                ()
                        -> Updates.asset(new Net(new Fake(redirect(redirectURL), redirect(redirectURL))),
                                FAKE, r.apk));
        Signature[] a = {new Signature(utf("A"))}, b = {new Signature(utf("B"))};
        t.rejected("wrong package", () -> Updates.verify("other", "v2.4", "2.4", 5, 7, a, a));
        t.rejected(
                "wrong signing certificate", () -> Updates.verify("nl.duodeck", "v2.4", "2.4", 5, 7, a, b));
        t.rejected("wrong version code", () -> Updates.verify("nl.duodeck", "v2.4", "2.4", 7, 7, a, a));
        t.rejected("wrong version name", () -> Updates.verify("nl.duodeck", "v2.4", "2.5", 5, 7, a, a));
        t.rejected("invalid APK", () -> Updates.stage(c, "v2.4", file));
        try (InputStream in = new FileInputStream(c.getApplicationInfo().sourceDir)) {
            byte[] apk = read(in, Updates.CAP);
            t.rejected("identical signed app refused", () -> Updates.stage(c, "v" + Updates.version(c), apk));
        }
    }
    void githubLive(Context c) throws Exception {
        Net net = new Net(Net.HTTPS);
        Updates.Release rel = Updates.latest(net, null);
        String expected = t.opts.getString("expectedTag");
        if (expected != null)
            t.ok(expected.equals(rel.tag), "LIVE GitHub latest tag matches expected version");
        byte[] apk = Updates.download(net, null, rel);
        File tmp = File.createTempFile("live-gh-", ".apk", c.getCacheDir());
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(apk);
                out.getFD().sync();
            }
            android.content.pm.PackageManager pm = c.getPackageManager();
            android.content.pm.PackageInfo cur = pm.getPackageInfo(
                    c.getPackageName(), android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
            android.content.pm.PackageInfo live = pm.getPackageArchiveInfo(
                    tmp.getPath(), android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
            Signature[] a = cur.signingInfo.getApkContentsSigners();
            Signature[] b = live == null || live.signingInfo == null ? null
                    : live.signingInfo.getApkContentsSigners();
            t.ok(live != null && "nl.duodeck".equals(live.packageName)
                            && rel.tag.equals("v" + live.versionName)
                            && b != null && a.length == 1 && b.length == 1 && a[0].equals(b[0]),
                    "LIVE GitHub tokenless OTA: latest release downloads, verifies SHA-256 and matches signing cert");
        } finally {
            tmp.delete();
        }
    }
    void ota(Context c) throws Exception {
        String installed = Updates.version(c);
        if (!Checks.emulator() || (!installed.equals("2.5") && !installed.equals("2.6")
                && !installed.equals("0.9.1.3") && !installed.equals("0.9.1.4") && !installed.equals("0.9.1.5"))
                || new Vault(c).has(Vault.ACCOUNT) || c.getSystemService(android.net.ConnectivityManager.class)
                        .getActiveNetwork() != null)
            throw new AssertionError("emulator fixture only, got " + installed);
        try (InputStream in = t.getContext().getAssets().open("upgrade.apk")) {
            byte[] apk = read(in, Updates.CAP);
            String sum = sum(apk);
            String tag = t.opts.getString("tag", "v0.9.1.6");
            Net net = new Net(new Fake(json(repo),
                    json(release(apk.length, sum.length()).put("tag_name", tag).toString()), json(repo),
                    bytes(sum), redirect(redirectURL), data(apk)));
            // Use the installed updater, including both app confirmations. Only
            // the transport to the release API and file server is substituted.
            Main m = (Main) t.startActivitySync(
                    new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            t.awaitUi(() -> m.active && m.current == null && m.started, "OTA foreground");
            t.ok(m.getPackageManager().canRequestPackageInstalls(), "installer allowed on disposable emulator");
            t.runOnMainSync(() -> {
                m.net = new Net((u, k, ty, body) -> {
                    if (!"api.github.com".equals(u.getHost()) && !"release-assets.githubusercontent.com".equals(u.getHost()))
                        throw new IOException("offline");
                    return net.transport.send(u, k, ty, body);
                });
                Updates.menu(m);
            });
            t.tapChoice(m, 0);
            t.awaitUi(() -> m.current != null && m.current.isShowing()
                    && ("DuoShop " + tag + " beschikbaar").equals(m.currentTitle), "OTA release details");
            t.runOnMainSync(() -> m.current.getButton(-1).performClick());
            t.awaitUi(() -> m.current != null && m.current.isShowing()
                    && ("DuoShop " + tag).equals(m.currentTitle), "verified APK prompt");
            // The operator must explicitly proceed in the app and then Android.
            // Successful installation replaces this instrumentation process.
            Thread.sleep(120000);
            throw new AssertionError("installation was not confirmed in time");
        }
    }
    static byte[] zip(String... parts) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buf)) {
            for (int i = 0; i < parts.length; i += 2) {
                ZipEntry e = new ZipEntry(parts[i]);
                byte[] data = utf(parts[i + 1]);
                CRC32 crc = new CRC32();
                crc.update(data);
                e.setMethod(ZipEntry.STORED);
                e.setSize(data.length);
                e.setCrc(crc.getValue());
                zip.putNextEntry(e);
                zip.write(data);
                zip.closeEntry();
            }
        }
        return buf.toByteArray();
    }
    static Archives.Saved save(Context c, Uri tree, byte[] pack, String system, Files.Progress p,
            boolean keep) throws Exception {
        Box.Item f = new Box.Item(new JSONObject()
                        .put("name", "test-" + UUID.randomUUID() + ".zip")
                        .put("id", 0)
                        .put("size", pack.length));
        return Archives.unpack(c, tree, f, data(pack), p, system, keep);
    }
    static Uri uri(Archives.Saved s, int i) throws Exception {
        return Uri.parse(s.rows.getJSONArray(i).getString(0));
    }
    void storage(Context c, Uri tree) throws Exception {
        Files.Progress p = n -> {};
        ContentResolver cr = c.getContentResolver();
        String id = "zip-" + UUID.randomUUID();
        String name = id + ".gb";
        byte[] pack = zip("release/" + name, "TEST", "notes.txt", "ignored");
        Box.Item item = new Box.Item(
                new JSONObject().put("name", "sample.zip").put("id", 9).put("size", pack.length));
        Reply modified = data(pack);
        modified.romSha1 = "abcdefabcdefabcdefabcdefabcdefabcdefabcd";
        t.rejected("wrong reference game hash in valid ZIP",
                () -> Archives.unpack(c, tree, item, modified, p, "GB", false));
        Files.checkDestinationName(cr, tree, name);
        Reply verified = data(pack);
        verified.romSha1 = "984816fd329622876e14907634264e6f332e9fb3";
        Archives.Saved s = Archives.unpack(c, tree, item, verified, p, "GB", false);
        t.ok(s.name.equals(name), "matching SHA-1 over extracted game, not over ZIP");
        try (InputStream in = cr.openInputStream(uri(s, 0))) {
            t.ok(s.name.equals(name) && Arrays.equals(read(in, 10), utf("TEST")),
                    "single ZIP flattened and SAF readback");
            t.rejected("no overwriting extracted ROM", () -> save(c, tree, pack, "GB", p, false));
        } finally {
            deleteDocument(cr, uri(s, 0));
        }
        t.rejected("wrong system", () -> save(c, tree, pack, "N64", p, false));
        // A Mega Drive payload and the package's documentation both use .md.
        String cartridge = "\0".repeat(256) + "SEGA MEGA DRIVE " + "M".repeat(1024);
        String manual = "# README\n" + "Usage notes. ".repeat(120);
        s = save(c, tree, zip("README.md", manual, id + ".md", cartridge), "MD", p, false);
        try (InputStream in = cr.openInputStream(uri(s, 0))) {
            t.ok(s.name.equals(id + ".md") && Arrays.equals(read(in, 2048), utf(cartridge)),
                    "Mega Drive .md round trip excludes Markdown documentation");
        } finally {
            deleteDocument(cr, uri(s, 0));
        }
        t.rejected("documentation is not a Mega Drive game", () -> save(c, tree, zip("README.md", manual), "MD", p, true));
        Reply keptWrong = data(pack);
        keptWrong.romSha1 = modified.romSha1;
        Box.Item keptZip = new Box.Item(new JSONObject().put("name", id + ".zip").put("id", 1).put("size", pack.length));
        t.rejected("wrong inner game digest in kept ZIP", () -> Archives.unpack(c, tree, keptZip, keptWrong, p, "GB", true));
        Reply keptGood = data(pack);
        keptGood.romSha1 = verified.romSha1;
        s = Archives.unpack(c, tree, keptZip, keptGood, p, "GB", true);
        try (InputStream in = cr.openInputStream(uri(s, 0))) {
            t.ok(Arrays.equals(read(in, 1024 * 1024), pack), "matching inner game digest keeps the ZIP intact");
        } finally {
            deleteDocument(cr, uri(s, 0));
        }
        Catalog.Game us = new Catalog.Game(id, "GB", "Test");
        DownloadQueue.Entry wanted = DownloadQueue.Entry.fromGame(us, id, "GB", us.key(), DownloadMethod.AUTO,
                false, "", RegionPref.USA);
        Files.Progress regional = new Files.Progress() {
            public void update(int n) {}
            public boolean allowsRelease(String filename) {
                return BackgroundRunner.acceptsEntryName(wanted, filename);
            }
            public int choose(List<String> games) {
                return BackgroundRunner.chooseTaskFile(games, wanted, true);
            }
        };
        String europe = id + " (Europe).gb", america = id + " (USA).gb";
        t.rejected("USA ZIP with only European content is refused before SAF write",
                () -> save(c, tree, zip(europe, "EU"), "GB", regional, false));
        Files.checkDestinationName(cr, tree, europe);
        // Keep mode must enforce the same platform and version checks as extraction.
        // Delete a mistakenly accepted synthetic archive even if this regression fails.
        t.rejected("kept ZIP with Europe only must not fulfill a USA order", () -> {
            Archives.Saved unexpected = save(c, tree, zip(europe, "EU"), "GB", regional, true);
            deleteDocument(cr, uri(unexpected, 0));
        });
        t.rejected("kept GBA ZIP cannot be written as a DS game",
                () -> save(c, tree, zip(id + ".gba", "TEST"), "DS", p, true));
        s = save(c, tree, zip("s/" + america, "US", "notes.txt", "test"), "GB", regional, true);
        try (InputStream in = cr.openInputStream(uri(s, 0))) {
            t.ok(in.read() == 'P' && in.read() == 'K', "requested USA archive kept unchanged");
        } finally {
            deleteDocument(cr, uri(s, 0));
        }
        s = save(c, tree, zip(europe, "EU", "dir/" + america, "US"), "GB", regional, false);
        try (InputStream in = cr.openInputStream(uri(s, 0))) {
            t.ok(s.name.equals(america) && Arrays.equals(read(in, 10), utf("US")), "regional ZIP index and SAF bytes");
            Files.checkDestinationName(cr, tree, europe);
        } finally {
            deleteDocument(cr, uri(s, 0));
        }
        byte[] multi = zip("one.gb", "FIRST", name, "GAME2");
        t.rejected("multi-game explicit choice required", () -> save(c, tree, multi, "GB", p, false));
        s = save(c, tree, multi, "GB", new Files.Progress() {
            public void update(int n) {
            }
            public int choose(List<String> games) {
                return 1;
            }
        }, false);
        try (InputStream in = cr.openInputStream(uri(s, 0))) {
            t.ok(s.name.equals(name) && Arrays.equals(read(in, 10), utf("GAME2")), "only chosen ZIP member");
        } finally {
            deleteDocument(cr, uri(s, 0));
        }
        byte[] cue = zip("set/" + id + ".cue",
                "FILE \"track.bin\" BINARY\n  TRACK 01 MODE1/2352\n  INDEX 01 00:00:00", "set/track.bin",
                "DATA");
        s = save(c, tree, cue, "PS1", p, false);
        try (InputStream in = cr.openInputStream(uri(s, 1))) {
            t.ok(s.rows.length() == 2 && Arrays.equals(read(in, 10), utf("DATA"))
                            && getDocumentId(uri(s, 1)).endsWith("/" + id + "/track.bin"),
                    "CUE and BIN together in published directory");
        } finally {
            deleteDocument(cr, buildDocumentUriUsingTree(tree, Files.parentId(tree) + "/" + id));
        }
        t.rejected("cue escape",
                ()
                        -> save(c, tree,
                                zip(id + ".cue", "FILE \"../track.bin\" BINARY", "track.bin", "DATA"), "PS1",
                                p, false));
        t.rejected("duplicate name", () -> save(c, tree, zip("a.gb", "X", "A.gb", "Y"), "GB", p, false));
        // Native C++ 7-Zip (lib7-Zip-JBinding.so) extraction + zero-copy localFile reuse + SAF readback!
        File tmp7 = File.createTempFile("test7z-", ".7z", c.getCacheDir());
        try {
            try (org.apache.commons.compress.archivers.sevenz.SevenZOutputFile out7 =
                    new org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(tmp7)) {
                org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry e7 =
                        new org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry();
                e7.setName("folder/" + id + "-seven.gb");
                out7.putArchiveEntry(e7);
                out7.write(utf("SEVENZ-ROM"));
                out7.closeArchiveEntry();
            }
            byte[] pack7 = read(new FileInputStream(tmp7), 1024 * 1024);
            Box.Item item7 = new Box.Item(
                    new JSONObject().put("name", "sample.7z").put("id", 10).put("size", pack7.length));
            t.ok(Archives.native7zReady(), "Native C++ 7-Zip ready before SAF .7z extraction");
            Box.Item kept7 = new Box.Item(new JSONObject().put("name", id + ".7z")
                    .put("id", 1).put("size", pack7.length));
            t.rejected("kept GB 7Z cannot be written as a DS game",
                    () -> Archives.unpack7z(c, tree, kept7, data(pack7), p, "DS", true));
            t.rejected("kept 7Z requires an allowed game release",
                    () -> Archives.unpack7z(c, tree, kept7, data(pack7), new Files.Progress() {
                        public void update(int n) {}
                        public boolean allowsRelease(String filename) { return false; }
                    }, "GB", true));
            Reply wrong7 = data(pack7);
            wrong7.romSha1 = keptWrong.romSha1;
            t.rejected("wrong inner game digest in kept 7Z", () -> Archives.unpack7z(c, tree, kept7, wrong7, p, "GB", true));
            Archives.Saved kept = Archives.unpack7z(c, tree, kept7, data(pack7), p, "GB", true);
            try (InputStream in = cr.openInputStream(uri(kept, 0))) {
                t.ok(Arrays.equals(read(in, 1024 * 1024), pack7), "kept 7Z round trip");
            } finally {
                deleteDocument(cr, uri(kept, 0));
            }
            Archives.Saved s7 = Archives.unpack7z(c, tree, item7, data(pack7), p, "GB", false);
            try (InputStream in = cr.openInputStream(uri(s7, 0))) {
                t.ok(s7.name.equals(id + "-seven.gb") && Arrays.equals(read(in, 20), utf("SEVENZ-ROM")),
                        "native C++ 7-Zip extracted, flattened and SAF readback verified");
            } finally {
                deleteDocument(cr, uri(s7, 0));
            }
            t.rejected("last-chunk native 7Z cancellation does not publish", () -> Archives.unpack7z(
                    c, tree, item7, data(pack7), new Files.Progress() {
                        boolean extracting, cancel;
                        public void phase(String label) { extracting = label.equals("Uitpakken"); }
                        public void update(int pct) { if (extracting && pct == 100) cancel = true; }
                        public void check() throws Exception { if (cancel) throw new InterruptedIOException(); }
                    }, "GB", false));
            Files.checkDestinationName(cr, tree, id + "-seven.gb");
            // Also verify zero-copy Reply.localFile reuse (Turbo Direct -> Native C++ 7-Zip!)
            Reply localReply = new Reply(200, null, "application/x-7z-compressed", tmp7.length(),
                    new ByteArrayInputStream(new byte[0]));
            localReply.localFile = tmp7;
            Archives.Saved s7Local = Archives.unpack7z(c, tree, item7, localReply, p, "GB", false);
            try (InputStream in = cr.openInputStream(uri(s7Local, 0))) {
                t.ok(s7Local.name.equals(id + "-seven.gb") && Arrays.equals(read(in, 20), utf("SEVENZ-ROM")),
                        "zero-copy localFile .7z extracted via native C++ 7-Zip directly to SAF");
            } finally {
                deleteDocument(cr, uri(s7Local, 0));
            }
            // Verify Windows-separator (\) subfolder CUE+BIN .7z archive extracts cleanly!
            File tmp7Cue = File.createTempFile("test7zcue-", ".7z", c.getCacheDir());
            try {
                String cueId = "wincue-" + id.substring(4, 12);
                try (org.apache.commons.compress.archivers.sevenz.SevenZOutputFile outCue =
                        new org.apache.commons.compress.archivers.sevenz.SevenZOutputFile(tmp7Cue)) {
                    org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry ce =
                            new org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry();
                    ce.setName("WinDir\\" + cueId + ".cue");
                    outCue.putArchiveEntry(ce);
                    outCue.write(utf("FILE \"track.bin\" BINARY\n  TRACK 01 MODE1/2352\n  INDEX 01 00:00:00"));
                    outCue.closeArchiveEntry();
                    org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry be =
                            new org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry();
                    be.setName("WinDir\\track.bin");
                    outCue.putArchiveEntry(be);
                    outCue.write(utf("WIN7Z-TRACK"));
                    outCue.closeArchiveEntry();
                }
                byte[] pack7Cue = read(new FileInputStream(tmp7Cue), 1024 * 1024);
                Box.Item item7Cue = new Box.Item(
                        new JSONObject().put("name", "wincue.7z").put("id", 11).put("size", pack7Cue.length));
                Archives.Saved s7Cue = Archives.unpack7z(c, tree, item7Cue, data(pack7Cue), p, "PS1", false);
                try (InputStream in = cr.openInputStream(uri(s7Cue, 1))) {
                    t.ok(s7Cue.rows.length() == 2 && Arrays.equals(read(in, 20), utf("WIN7Z-TRACK")),
                            "Windows-backslash subfolder CUE+BIN .7z extracts cleanly to SAF");
                } finally {
                    deleteDocument(cr, buildDocumentUriUsingTree(tree, Files.parentId(tree) + "/" + cueId));
                }
            } finally {
                tmp7Cue.delete();
            }
        } finally {
            tmp7.delete();
        }
        for (String bad : new String[] {"../a.gb", "/a.gb", "C:/a.gb", "a\\b.gb", ".hidden/a.gb", "game.apk",
                     "game.zip", "a%2fb.gb"})
            t.rejected("blocked member " + bad, () -> save(c, tree, zip(bad, "TEST"), "GB", p, false));
        ByteArrayOutputStream bomb = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bomb)) {
            z.putNextEntry(new ZipEntry(name));
            z.write(new byte[2 * MB]);
            z.closeEntry();
        }
        t.rejected("compression bomb rejected", () -> save(c, tree, bomb.toByteArray(), "GB", p, false));
        byte[] broken = pack.clone(), link = pack.clone();
        for (int i = 0; i < pack.length - 5; i++) {
            if (pack[i] == 'T' && pack[i + 1] == 'E' && pack[i + 2] == 'S')
                broken[i] = 0;
            if (pack[i] == 80 && pack[i + 1] == 75 && pack[i + 2] == 1 && pack[i + 3] == 2)
                link[i + 41] = (byte) 0xa0;
        }
        t.rejected("CRC mismatch", () -> save(c, tree, broken, "GB", p, false));
        t.rejected("Unix symlink", () -> save(c, tree, link, "GB", p, false));
        t.rejected("cancel during extraction", () -> save(c, tree, pack, "GB", new Files.Progress() {
            boolean extract;
            public void phase(String s) {
                extract = s.equals("Uitpakken");
            }
            public void update(int n) throws Exception {
                if (extract && n > 0)
                    throw new InterruptedIOException();
            }
        }, false));
        Files.checkDestinationName(cr, tree, name);
        t.ok(true, "cancel and corruption did not publish");
        s = save(c, tree, zip("rom.12", "DATA"), "MAME", p, true);
        try (InputStream in = cr.openInputStream(uri(s, 0))) {
            t.ok(in.read() == 'P' && in.read() == 'K', "arcade ZIP kept intact");
        } finally {
            deleteDocument(cr, uri(s, 0));
        }
        // Verify unknown-length streaming ZIP (r.size == -1L, Transfer-Encoding: chunked) extracts cleanly!
        Box.Item chunkedItem = new Box.Item(new JSONObject().put("name", id + "-chunked.zip").put("size", pack.length).put("id", 7));
        Archives.Saved sChunked = Archives.unpack(c, tree, chunkedItem,
                new Reply(200, null, "application/zip", -1L, new ByteArrayInputStream(pack)), p, "GB", false);
        try (InputStream in = cr.openInputStream(uri(sChunked, 0))) {
            t.ok(Arrays.equals(read(in, 16), utf("TEST")), "unknown-length chunked ZIP stream extracts cleanly");
        } finally {
            deleteDocument(cr, uri(sChunked, 0));
        }
        SharedPreferences prefs = c.getSharedPreferences("isolated-maps", 0);
        prefs.edit()
                .clear()
                .putString("map.Hoofdmap", tree.toString())
                .putString("map.GB", tree.toString())
                .putBoolean("followRoot", false)
                .commit();
        t.ok(Systems.destination(c, prefs, "GB").equals(tree), "console override before root");
        prefs.edit().putBoolean("followRoot", true).commit();
        if (!Files.parentId(tree).endsWith("/DuoDeckTest"))
            throw new AssertionError("isolated test folder");
        Files.checkDestinationName(cr, tree, "megadrive");
        Files.checkDestinationName(cr, tree, "GENESIS");
        Uri alias = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, "GENESIS");
        if (alias == null || !getDocumentId(alias).equals(Files.parentId(tree) + "/GENESIS"))
            throw new AssertionError("test folder not created");
        try {
            t.ok(Systems.destination(c, prefs, "MD").equals(alias)
                            && Systems.path(prefs, "MD").endsWith(" › GENESIS"),
                    "reuse existing regional ES-DE directory with different casing");
            Files.checkDestinationName(cr, tree, "megadrive");
        } finally {
            try (android.database.Cursor contents =
                            cr.query(buildChildDocumentsUriUsingTree(tree, getDocumentId(alias)),
                                    new String[] {"document_id"}, null, null, null)) {
                if (contents != null && !contents.moveToFirst())
                    deleteDocument(cr, alias);
            }
        }
        String code = "Test" + id.substring(4, 12);
        Systems.create(prefs, code, "NES");
        t.rejected("missing custom folder blocked while followRoot is on",
                () -> Systems.destination(c, prefs, code));
        prefs.edit().putBoolean("followRoot", false).commit();
        Uri child = Systems.destination(c, prefs, code);
        try {
            t.ok(Systems.destination(c, prefs, code).equals(child)
                            && Files.parentId(child).endsWith("/" + code),
                    "root creates and reuses system directory when followRoot is off");
            Archives.Saved nested = save(c, child, zip("game.nes", "TEST"), code, p, false);
            try (InputStream in = cr.openInputStream(uri(nested, 0))) {
                t.ok(Arrays.equals(utf("TEST"), read(in, 10)),
                        "custom console inherits NES formats and stores in subdirectory");
            }
        } finally {
            deleteDocument(cr, child);
            prefs.edit().clear().commit();
        }
        // Pass 2 OwnedRoms SAF Multi-Disc & Cross-Region Companion Isolation Regression Test
        Uri psxDir = createDocument(cr, Files.directory(tree), Document.MIME_TYPE_DIR, "psx");
        if (psxDir == null)
            throw new AssertionError("psx test dir not created");
        SharedPreferences ownPrefs = c.getSharedPreferences("isolated-owned", 0);
        try {
            String[] testFiles = {
                "FF7 (USA) (Disc 1).cue", "FF7 (USA) (Disc 1).bin",
                "FF7 (USA) (Disc 2).cue", "FF7 (USA) (Disc 2).bin",
                "RE (USA).cue", "RE (USA).bin",
                "RE (Europe).cue", "RE (Europe).bin",
                "track01.bin"
            };
            for (String fn : testFiles) {
                Uri f = createDocument(cr, psxDir, "application/octet-stream", fn);
                try (OutputStream os = cr.openOutputStream(f, "w")) {
                    os.write(utf("DATA-" + fn));
                }
            }
            ownPrefs.edit().clear().putString("map.Hoofdmap", tree.toString()).commit();
            List<OwnedRoms.Entry> inv = OwnedRoms.scanAll(c, ownPrefs);
            OwnedRoms.Entry d1 = null, d2 = null, reUs = null, reEu = null;
            for (OwnedRoms.Entry e : inv) {
                if (!"PS1".equals(e.system))
                    continue;
                if ("FF7 (USA) (Disc 1).cue".equals(e.name)) d1 = e;
                else if ("FF7 (USA) (Disc 2).cue".equals(e.name)) d2 = e;
                else if ("RE (USA).cue".equals(e.name)) reUs = e;
                else if ("RE (Europe).cue".equals(e.name)) reEu = e;
            }
            t.ok(d1 != null && d2 != null && reUs != null && reEu != null
                            && d1.extraDocUris.size() == 1 && d2.extraDocUris.size() == 1
                            && reUs.extraDocUris.size() == 1 && reEu.extraDocUris.size() == 1,
                    "OwnedRoms isolates companion .bin tracks per exact disc & region without grabbing track01.bin");
            OwnedRoms.deleteEntry(c, d1);
            List<OwnedRoms.Entry> afterDel = OwnedRoms.scanAll(c, ownPrefs);
            boolean hasD1 = false, hasD2 = false, hasReUs = false, hasReEu = false, hasTrack01 = false;
            for (OwnedRoms.Entry e : afterDel) {
                if (!"PS1".equals(e.system))
                    continue;
                if ("FF7 (USA) (Disc 1).cue".equals(e.name)) hasD1 = true;
                else if ("FF7 (USA) (Disc 2).cue".equals(e.name) && e.extraDocUris.size() == 1) hasD2 = true;
                else if ("RE (USA).cue".equals(e.name) && e.extraDocUris.size() == 1) hasReUs = true;
                else if ("RE (Europe).cue".equals(e.name) && e.extraDocUris.size() == 1) hasReEu = true;
                else if ("track01.bin".equals(e.name)) hasTrack01 = true;
            }
            t.ok(!hasD1 && hasD2 && hasReUs && hasReEu && hasTrack01,
                    "OwnedRoms.delete removes only Disc 1 + its .bin without destroying Disc 2, other regions, or track01.bin");
            // 0.8.0.0 SAF Multi-Disc .m3u Auto-Creation & Region Isolation Regression Test
            String[] m3uTestFiles = {
                "Metal Gear Solid (USA) (Disc 1).chd",
                "Metal Gear Solid (USA) (Disc 2).chd",
                "Metal Gear Solid (Europe) (Disc 1).chd"
            };
            for (String fn : m3uTestFiles) {
                Uri f = createDocument(cr, psxDir, "application/octet-stream", fn);
                try (OutputStream os = cr.openOutputStream(f, "w")) {
                    os.write(utf("CHD-" + fn));
                }
            }
            String createdM3u = Playlists.autoCreateIfMultiDisc(c, psxDir, "PS1",
                    "Metal Gear Solid (USA) (Disc 2).chd");
            t.ok("Metal Gear Solid (USA).m3u".equals(createdM3u),
                    "Playlists.autoCreateIfMultiDisc creates USA .m3u when 2nd USA disc is saved");
            String m3uContent = "";
            try (android.database.Cursor cur = cr.query(
                    buildChildDocumentsUriUsingTree(psxDir, getDocumentId(psxDir)),
                    new String[] {"document_id", "_display_name"}, null, null, null)) {
                while (cur != null && cur.moveToNext()) {
                    if ("Metal Gear Solid (USA).m3u".equals(cur.getString(1))) {
                        Uri u = buildDocumentUriUsingTree(psxDir, cur.getString(0));
                        try (InputStream is = cr.openInputStream(u)) {
                            m3uContent = new String(read(is, 4096), "UTF-8");
                        }
                    }
                }
            }
            t.ok(m3uContent.contains("Metal Gear Solid (USA) (Disc 1).chd")
                            && m3uContent.contains("Metal Gear Solid (USA) (Disc 2).chd")
                            && !m3uContent.contains("Europe"),
                    "Generated .m3u lists USA Disc 1 & Disc 2 in order without mixing Europe disc");
        } finally {
            deleteDocument(cr, psxDir);
            ownPrefs.edit().clear().commit();
        }
        t.rejected("lost tree grant", () -> Systems.destination(c, prefs, "GB"));
    }
}
