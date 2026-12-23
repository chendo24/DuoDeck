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
                                .put(asset(20, "DuoDeck.apk", size))
                                .put(asset(21, "DuoDeck.apk.sha256", sum)));
    }
    static Reply data(byte[] b) {
        return new Reply(200, null, "application/octet-stream", b.length, new ByteArrayInputStream(b));
    }
    static String sum(byte[] b) {
        return Media.digest(b) + "  DuoDeck.apk";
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
        t.ok(Sheets.symbol("Bewaar als favoriet").equals("liked")
                        && Sheets.symbol("Verwijder uit favorieten").equals("liked")
                        && Sheets.symbol("Verder via TorBox").equals("download")
                        && Sheets.symbol("Ververs voor beschikbaarheid").equals("search")
                        && Sheets.symbol("Spelinfo").equals("screen"),
                "distinct action icons for single and dual controls");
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
        Updates.Release fourPart = new Updates.Release(release(4, sum.length()).put("tag_name", "v0.7.0.0"));
        t.ok(fourPart.newer("0.6.0.2") && !fourPart.newer("0.7.0.0") && !fourPart.newer("0.7.1.0"),
                "4-part semantic versions (0.6.0.2 -> 0.7.0.0) accepted and ordered accurately");
        // 0.7.0.0 Multi-Engine Contracts: DirectDownloader, RealDebrid, AllDebrid, DownloadMethod, DownloadQueue & native C++ 7z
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
        t.ok(RealDebrid.isCdnHost("m12.download.real-debrid.com")
                        && RealDebrid.isCdnHost("s1.rdb.so")
                        && !RealDebrid.isCdnHost("evil.example")
                        && AllDebrid.isCdnHost("s4.alldebrid.com")
                        && AllDebrid.isCdnHost("dl.debrid.it")
                        && !AllDebrid.isCdnHost("evil.example"),
                "RealDebrid and AllDebrid enforce strict HTTPS CDN host allowlists");
        Fake rdFake = new Fake(
                json("{username:'tester',type:'premium',premium:86400}"),
                json("{id:'RD123'}"),
                json("{id:'RD123',status:'downloaded',progress:100,files:[{id:1,path:'/Game.gb',bytes:4}],links:['https://real-debrid.com/d/ABC']}"),
                json("{download:'https://m12.download.real-debrid.com/d/ABC/Game.gb',filename:'Game.gb',filesize:4}"));
        RealDebrid rd = new RealDebrid(new Net(rdFake), FAKE);
        t.ok("tester".equals(rd.verify().username)
                        && "RD123".equals(rd.addMagnet(MAG))
                        && rd.info("RD123").ready()
                        && rd.unrestrict("https://real-debrid.com/d/ABC").downloadUrl.contains("real-debrid.com")
                        && rdFake.bearers.stream().allMatch(FAKE::equals),
                "RealDebrid REST v1.0 verify, addMagnet, info and unrestrict flow cleanly");
        Fake adFake = new Fake(
                json("{status:'success',data:{user:{username:'aduser',isPremium:true}}}"),
                json("{status:'success',data:{magnets:[{id:77}]}}"),
                json("{status:'success',data:{magnets:{id:77,status:'Ready',statusCode:4,links:[{link:'https://alldebrid.com/f/1',filename:'Game.gb',size:4}]}}}"),
                json("{status:'success',data:{link:'https://s4.alldebrid.com/dl/Game.gb',filename:'Game.gb',filesize:4}}"));
        AllDebrid ad = new AllDebrid(new Net(adFake), FAKE);
        t.ok("aduser".equals(ad.verify().username)
                        && ad.uploadMagnet(MAG) == 77L
                        && ad.status(77L).ready()
                        && ad.unlock("https://alldebrid.com/f/1").downloadUrl.contains("alldebrid.com"),
                "AllDebrid v4/v4.1 verify, uploadMagnet, status and unlock flow cleanly");
        SharedPreferences dmPrefs = c.getSharedPreferences("dm-test-fixture", 0);
        dmPrefs.edit().clear().commit();
        try {
            t.ok(DownloadMethod.AUTO.equals(DownloadMethod.current(dmPrefs))
                            && !DownloadMethod.askOnDownload(dmPrefs),
                    "DownloadMethod defaults to AUTO with opt-in askOnDownload off");
            DownloadMethod.set(dmPrefs, DownloadMethod.DIRECT);
            DownloadMethod.setAskOnDownload(dmPrefs, true);
            t.ok(DownloadMethod.DIRECT.equals(DownloadMethod.current(dmPrefs))
                            && DownloadMethod.askOnDownload(dmPrefs),
                    "DownloadMethod persists selected delivery method and opt-in prompt toggle");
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
                                new JSONObject(rel.toString().replace("DuoDeck.apk", "Alias.apk"))));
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
        if (!Build.MODEL.contains("SDK") || (!installed.equals("2.5") && !installed.equals("2.6")))
            throw new AssertionError("emulator fixture only, got " + installed);
        try (InputStream in = t.getContext().getAssets().open("upgrade.apk")) {
            byte[] apk = read(in, Updates.CAP);
            String sum = sum(apk);
            String tag = t.opts.getString("tag", "v2.6.1");
            Net net = new Net(new Fake(json(repo),
                    json(release(apk.length, sum.length()).put("tag_name", tag).toString()), json(repo),
                    bytes(sum), redirect(redirectURL), data(apk)));
            Updates.Release r = Updates.latest(net, FAKE);
            t.ok(r.newer(installed), "OTA is a newer patch");
            File file = Updates.stage(c, r.tag, Updates.download(net, FAKE, r));
            Main m = (Main) t.startActivitySync(
                    new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            t.awaitUi(() -> m.active && m.current == null, "OTA foreground");
            Updates.install(c, file);
            t.awaitUi(() -> !m.active, "installer displayed");
            Thread.sleep(80000);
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
            Archives.Saved s7 = Archives.unpack7z(c, tree, item7, data(pack7), p, "GB", false);
            try (InputStream in = cr.openInputStream(uri(s7, 0))) {
                t.ok(s7.name.equals(id + "-seven.gb") && Arrays.equals(read(in, 20), utf("SEVENZ-ROM")),
                        "native C++ 7-Zip extracted, flattened and SAF readback verified");
            } finally {
                deleteDocument(cr, uri(s7, 0));
            }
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
        t.rejected("lost tree grant", () -> Systems.destination(c, prefs, "GB"));
    }
}
