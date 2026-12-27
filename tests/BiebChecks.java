package nl.duodeck;

import android.content.Context;
import android.graphics.Bitmap;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** The library page and its metadata, without a running activity and without network. */
final class BiebChecks {
    private final Checks t;
    BiebChecks(Checks t) {
        this.t = t;
    }
    private static Net.Reply antwoord(int status) {
        return antwoord(status, "<html><body><div id=\"__nuxt\">LaunchBox GamesDB</div></body></html>");
    }
    private static Net.Reply antwoord(int status, String html) {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        return new Net.Reply(status, null, "text/html; charset=utf-8", bytes.length, new ByteArrayInputStream(bytes));
    }
    /** null when the lookup failed, else whether it gave "no data". */
    private static Boolean vraag(Checks.Fake net) {
        try {
            return LaunchBoxMeta.lookup(new Net(net), "SNES", "Zeespel") == null;
        } catch (Exception e) {
            return null;
        }
    }
    private static BlueRoms.Details details(List<String> covers, Map<String, String> soort) {
        BlueRoms.Details d = new BlueRoms.Details("Racing", "Maker", "Uitgever", "8.0", "2001-01-01", "",
                "", "", "", "", "", 0L, Collections.emptyList(), covers, new ArrayList<>(), Collections.emptyList());
        d.soort.putAll(soort);
        return d;
    }

    void unit(Context c) throws Exception {
        File cache = new File(c.getFilesDir(), "meta_cache.json");
        byte[] bewaard = cache.isFile() ? java.nio.file.Files.readAllBytes(cache.toPath()) : null;
        LaunchBoxMeta.nietVoor = 0L;
        try {
            launchBox();
            oudeTreffers(c);
            offlineAndMedia(c);
            hoezen();
            paneel();
            bibliotheek();
        } finally {
            LaunchBoxMeta.nietVoor = 0L;
            if (bewaard == null)
                cache.delete();
            else
                try (FileOutputStream out = new FileOutputStream(cache)) {
                    out.write(bewaard);
                }
            Fotos.vergeet();
        }
    }

    private void launchBox() {
        t.ok(Boolean.TRUE.equals(vraag(new Checks.Fake(antwoord(200)))), "LaunchBox without a hit answers no data");
        t.ok(Boolean.TRUE.equals(vraag(new Checks.Fake(antwoord(404)))), "LaunchBox 404 answers no data");
        t.ok(vraag(new Checks.Fake(antwoord(500))) == null && LaunchBoxMeta.nietVoor == 0L,
                "another LaunchBox error is a failed question without a pause");
        for (int status : new int[] {429, 403, 503}) {
            LaunchBoxMeta.nietVoor = 0L;
            t.ok(vraag(new Checks.Fake(antwoord(status))) == null && LaunchBoxMeta.nietVoor > System.currentTimeMillis(),
                    "LaunchBox " + status + " fails and starts a pause");
        }
        Checks.Fake stil = new Checks.Fake(antwoord(200));
        t.ok(vraag(stil) == null && stil.urls.isEmpty(), "during the pause LaunchBox is not asked and nothing counts as a miss");
        LaunchBoxMeta.nietVoor = 1L;
        t.ok(Boolean.TRUE.equals(vraag(stil)) && LaunchBoxMeta.nietVoor == 0L, "an answer after the pause resets it");

        // HTTP 200 Cloudflare challenge, unexpected maintenance HTML, and missing __NUXT_DATA__ must throw + pause (never poison 12h miss)
        LaunchBoxMeta.nietVoor = 0L;
        String cf200 = "<html><head><title>Just a moment...</title></head><body><script>window._cf_chl_opt={};</script></body></html>";
        t.ok(vraag(new Checks.Fake(antwoord(200, cf200))) == null && LaunchBoxMeta.nietVoor > System.currentTimeMillis(),
                "HTTP 200 Cloudflare challenge throws and starts backoff instead of returning null");

        LaunchBoxMeta.nietVoor = 0L;
        t.ok(vraag(new Checks.Fake(antwoord(200, "<html><body>Under maintenance</body></html>"))) == null
                        && LaunchBoxMeta.nietVoor > System.currentTimeMillis(),
                "HTTP 200 unrecognized HTML throws and starts backoff instead of poisoning miss cache");

        LaunchBoxMeta.nietVoor = 0L;
        String hitSearch = "<a href=\"/games/details/132-zeespel\"><h3>Zeespel</h3><p>Super Nintendo Entertainment System</p></a>";
        t.ok(vraag(new Checks.Fake(antwoord(200, hitSearch), antwoord(200, "<html><body>No nuxt here</body></html>"))) == null
                        && LaunchBoxMeta.nietVoor > System.currentTimeMillis(),
                "LaunchBox detail page missing __NUXT_DATA__ throws and pauses instead of caching a miss");
        LaunchBoxMeta.nietVoor = 0L;

        // LaunchBox subpath artwork allowlist
        t.ok(LaunchBoxMeta.picture("https://images.launchbox-app.com/abc.jpg")
                        && LaunchBoxMeta.picture("https://images.launchbox-app.com/boxart/2026/abc_1.webp")
                        && !LaunchBoxMeta.picture("https://images.launchbox-app.com/../secret.png")
                        && !LaunchBoxMeta.picture("https://images.launchbox-app.com/box/%2e%2e/x.png")
                        && !LaunchBoxMeta.picture("https://images.launchbox-app.com/box//x.png")
                        && !LaunchBoxMeta.picture("https://images.launchbox-app.com/abc.jpg?token=1")
                        && !LaunchBoxMeta.picture("https://evil.example/box/abc.jpg"),
                "LaunchBoxMeta.picture allows safe CDN subpaths while blocking traversal, queries and off-host URLs");
    }

    private void offlineAndMedia(Context c) throws Exception {
        // Offline.safe preserves long hyphenated PS2 CHD & underscored ROM filenames while rejecting real secrets
        String longChd = "grand-theft-auto-san-andreas-special-edition.chd";
        String longUnderscore = "Super_Mario_World_2_Yoshis_Island_USA_Rev_1.sfc";
        String switchTid = "The_Legend_of_Zelda_TOTK_[0100F2C0115B6000].nsp";
        t.ok(longChd.equals(Offline.safe(longChd, 150))
                        && longUnderscore.equals(Offline.safe(longUnderscore, 150))
                        && switchTid.equals(Offline.safe(switchTid, 150))
                        && Offline.safe("deadbeef0123456789abcdef0123456789abcdef", 150).isEmpty()
                        && Offline.safe("abcdefghijklmnopqrstuvwxyz0123456789abcd", 150).isEmpty()
                        && Offline.safe("12345678-1234-4123-8123-1234567890ab", 150).isEmpty()
                        && Offline.safe("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.sig", 150).isEmpty()
                        && Offline.safe("ghp_1234567890abcdef1234567890abcdef1234", 150).isEmpty()
                        && Offline.safe("https://example.org/file.zip", 150).isEmpty()
                        && Offline.safe("magnet:?xt=urn:btih:abc", 150).isEmpty(),
                "Offline.safe keeps 44-char hyphenated/underscored ROM filenames while rejecting hashes, UUIDs, JWTs and URLs");

        // Fotos.haal BlueRoms Tier-1 failure falls back cleanly to cached disk metadata
        LaunchBoxMeta.clearMemoryCache();
        Catalog.Game br = new Catalog.Game("Biebproef BlueFallback", "GBA", BlueRoms.NAME);
        br.blue = new BlueRoms.Offer("Biebproef BlueFallback", "GBA", "/download/tok", "gba/biebproef", "", "", "", 0L);
        String brKey = Fotos.sleutel(br);
        LaunchBoxMeta.putCached(c, brKey, details(new ArrayList<>(), new HashMap<>()), RegionPref.AUTO);
        Net.Transport down = (URI uri, String key, String type, byte[] body) -> {
            throw new IOException("blueroms down");
        };
        BlueRoms.Details brFallback = Fotos.haal(c, new Net(down), br, true, RegionPref.AUTO);
        t.ok(brFallback != null && "Maker".equals(brFallback.developer),
                "Fotos.haal falls back to meta_cache.json when BlueRoms.details fails");

        // Media WebP lossy (opaque) vs PNG (alpha) disk cache round-trip
        String kOpaque = "bieb_webp_" + System.nanoTime();
        String kAlpha = "bieb_png_" + System.nanoTime();
        File fOpaque = new File(new File(c.getCacheDir(), "beelden"), kOpaque + ".webp");
        File fAlpha = new File(new File(c.getCacheDir(), "beelden"), kAlpha + ".png");
        try {
            Bitmap opaque = Bitmap.createBitmap(48, 64, Bitmap.Config.ARGB_8888);
            opaque.eraseColor(0xff204080);
            Media.store(c, kOpaque, opaque);
            byte[] wHdr = java.nio.file.Files.readAllBytes(fOpaque.toPath());
            Bitmap wBack = Media.readStored(c, kOpaque);
            boolean isWebp = wHdr.length >= 12 && wHdr[0] == 'R' && wHdr[1] == 'I' && wHdr[2] == 'F' && wHdr[3] == 'F'
                    && wHdr[8] == 'W' && wHdr[9] == 'E' && wHdr[10] == 'B' && wHdr[11] == 'P';

            Bitmap trans = Bitmap.createBitmap(48, 64, Bitmap.Config.ARGB_8888);
            trans.eraseColor(0x00000000);
            trans.setPixel(24, 32, 0xffff0000);
            Media.store(c, kAlpha, trans);
            byte[] pHdr = java.nio.file.Files.readAllBytes(fAlpha.toPath());
            Bitmap pBack = Media.readStored(c, kAlpha);
            boolean isPng = pHdr.length >= 4 && (pHdr[0] & 0xff) == 0x89 && pHdr[1] == 'P' && pHdr[2] == 'N' && pHdr[3] == 'G';
            t.ok(isWebp && wBack != null && wBack.getWidth() == 48 && wBack.getHeight() == 64
                            && isPng && pBack != null && (pBack.getPixel(0, 0) >>> 24) == 0,
                    "Media.store saves opaque covers as WebP lossy and preserves PNG for transparent cutouts");

            // Media.fetchImage follows <= 2 validated same-host redirects and rejects cross-host / > 2 hops
            ByteArrayOutputStream pngBuf = new ByteArrayOutputStream();
            opaque.compress(Bitmap.CompressFormat.PNG, 90, pngBuf);
            byte[] pngBytes = pngBuf.toByteArray();
            URI start = Media.validate("https://images.launchbox-app.com/old.png");
            Checks.Fake sameHostRedir = new Checks.Fake(
                    new Net.Reply(302, "/v2/new.png", "text/plain", 0, new ByteArrayInputStream(new byte[0])),
                    new Net.Reply(200, null, "image/png", pngBytes.length, new ByteArrayInputStream(pngBytes)));
            Bitmap redirBmp = Media.fetchImage(sameHostRedir, start);
            t.ok(redirBmp != null && redirBmp.getWidth() == 48 && sameHostRedir.urls.size() == 2,
                    "Media.fetchImage follows validated same-host redirect cleanly");

            URI libStart = Media.validate("https://raw.githubusercontent.com/libretro-thumbnails/Nintendo_-_SNES/master/Named_Boxarts/Old.png");
            Checks.Fake unencodedRedir = new Checks.Fake(
                    new Net.Reply(302, "/libretro-thumbnails/Nintendo_-_SNES/master/Named_Boxarts/Super Mario World (USA) [!].png",
                            "text/plain", 0, new ByteArrayInputStream(new byte[0])),
                    new Net.Reply(200, null, "image/png", pngBytes.length, new ByteArrayInputStream(pngBytes)));
            Bitmap unencBmp = Media.fetchImage(unencodedRedir, libStart);
            t.ok(unencBmp != null && unencBmp.getWidth() == 48 && unencodedRedir.urls.size() == 2,
                    "Media.fetchImage encodes spaces and brackets in same-host redirect Location cleanly");

            Checks.Fake badSyntaxRedir = new Checks.Fake(
                    new Net.Reply(302, "https://images.launchbox-app.com/bad^host\\x.png",
                            "text/plain", 0, new ByteArrayInputStream(new byte[0])));
            t.rejected("Media.fetchImage wraps malformed redirect Location as Problem",
                    () -> Media.fetchImage(badSyntaxRedir, start));

            Checks.Fake crossHost = new Checks.Fake(
                    new Net.Reply(302, "https://hexrom.com/wp-content/uploads/evil.png", "text/plain", 0,
                            new ByteArrayInputStream(new byte[0])));
            t.rejected("Media.fetchImage rejects cross-host image redirect",
                    () -> Media.fetchImage(crossHost, start));

            Checks.Fake tooMany = new Checks.Fake(
                    new Net.Reply(302, "/h1.png", "text/plain", 0, new ByteArrayInputStream(new byte[0])),
                    new Net.Reply(302, "/h2.png", "text/plain", 0, new ByteArrayInputStream(new byte[0])),
                    new Net.Reply(302, "/h3.png", "text/plain", 0, new ByteArrayInputStream(new byte[0])));
            t.rejected("Media.fetchImage caps redirects at 2 hops",
                    () -> Media.fetchImage(tooMany, start));
        } finally {
            fOpaque.delete();
            fAlpha.delete();
        }
    }

    private void oudeTreffers(Context c) throws Exception {
        LaunchBoxMeta.clearMemoryCache();
        Catalog.Game g = new Catalog.Game("Biebproef Zeespel", "GBA", "HexRom");
        String k = Fotos.sleutel(g);
        BlueRoms.Details d = details(new ArrayList<>(), new HashMap<>());
        LaunchBoxMeta.putCached(c, k, d);
        t.ok(LaunchBoxMeta.getCached(c, k, RegionPref.JAPAN) != null, "a kept hit without a region counts for every region");
        LaunchBoxMeta.putCached(c, k, d, RegionPref.USA);
        t.ok(LaunchBoxMeta.getCached(c, k, RegionPref.USA) != null && LaunchBoxMeta.getCached(c, k, RegionPref.JAPAN) == null
                        && LaunchBoxMeta.getCached(c, k) != null,
                "a hit made under another region preference counts as expired");
        Net.Transport weg = (URI uri, String key, String type, byte[] body) -> {
            throw new IOException("offline");
        };
        BlueRoms.Details oud = Fotos.haal(c, new Net(weg), g, true, RegionPref.JAPAN);
        t.ok(oud != null && "Maker".equals(oud.developer) && oud.bewaard, "an expired hit is used when the network fails");
        Catalog.Game nieuw = new Catalog.Game("Biebproef Onbekend", "GBA", "HexRom");
        t.rejected("without an old hit a failed network stays a failure",
                () -> Fotos.haal(c, new Net(weg), nieuw, true, RegionPref.JAPAN));
        t.ok(!LaunchBoxMeta.isCachedMiss(c, Fotos.sleutel(nieuw)), "a failed question is not kept as a miss");
    }

    private void hoezen() {
        Fotos.vergeet();
        Catalog.Game g = new Catalog.Game("Biebproef Doos", "PS4", "HexRom");
        String achter = "https://images.launchbox-app.com/biebproef-achter.jpg";
        String voor = "https://images.launchbox-app.com/biebproef-voor.jpg";
        Map<String, String> soort = new HashMap<>();
        soort.put(achter, Fotos.ACHTER);
        soort.put(voor, Fotos.VOOR);
        Fotos.bewaar(g, details(new ArrayList<>(Collections.singletonList(achter)), soort));
        t.ok(Media.coverUrl(g).isEmpty() && Fotos.stapel(g).contains(achter),
                "a back cover never becomes the cover but stays among the pictures");
        Fotos.bewaar(g, details(new ArrayList<>(Arrays.asList(achter, voor)), soort));
        t.ok(voor.equals(Media.coverUrl(g)), "the front cover is the cover, wherever it stands in the list");
        g.picture = "https://hexrom.com/images/icon/n/biebproef.jpg";
        String primary = Media.urlKey(g.picture), alt = Media.urlKey(voor);
        try {
            t.ok(g.picture.equals(Media.coverUrl(g)), "a working primary picture wins");
            Media.requests.put(primary, Long.MAX_VALUE);
            t.ok(g.picture.equals(Media.coverUrl(g)), "an in-flight image is not a failure");
            Media.requests.put(primary, System.currentTimeMillis() + 90000L);
            t.ok(voor.equals(Media.coverUrl(g)), "a failed catalogue picture can use the matched front cover");
            Catalog.Game other = new Catalog.Game(g.title, "PS3", "HexRom");
            other.picture = g.picture;
            t.ok(g.picture.equals(Media.coverUrl(other)), "a cover never leaks into another console");
            Media.requests.put(alt, System.currentTimeMillis() + 90000L);
            t.ok(g.picture.equals(Media.coverUrl(g)), "two failed images cannot start a cycle or choose the back");
        } finally {
            Media.requests.remove(primary);
            Media.requests.remove(alt);
        }
    }

    private static int bestanden(int n) {
        StringBuilder lijst = new StringBuilder();
        for (int i = 0; i < n; i++)
            lijst.append("<li><span class=\"file-name\">Zeespel [DLC ").append(i)
                    .append("] met een flink lange naam zodat het paneel groot wordt.nsp</span>")
                    .append("<span class=\"file-size\">1 MiB</span></li>");
        String paneel = "<div class=\"panel panel-default\"><div class=\"panel-heading\"><h3>Game Files Information</h3></div>"
                + "<div class=\"panel-body\"><ul class=\"file-list\">" + lijst + "</ul></div></div>";
        String pagina = BlueRomsChecks.detailPage("Action", "Maker", "Uitgever", "8.0", "2001-01-01",
                BlueRomsChecks.GBA_TOKEN).replace("</body>", paneel + "</body>");
        return BlueRoms.parseDetails(pagina).files.size();
    }

    private void paneel() {
        t.ok(bestanden(40) == 40, "all 40 files of a BlueRoms package are read");
        t.ok(bestanden(300) == 256, "a package list stops at 256 files");
    }

    private static OwnedRoms.DuplicateGroup groep(String systeem) {
        OwnedRoms.Entry e = new OwnedRoms.Entry(systeem, "Spel.zip", "", 1L);
        return new OwnedRoms.DuplicateGroup(systeem, "Spel", Arrays.asList(e, e), e, 1L);
    }

    private void bibliotheek() {
        List<OwnedRoms.DuplicateGroup> alle = Arrays.asList(groep("PS2"), groep("GBA"));
        List<OwnedRoms.DuplicateGroup> ps2 = Library.voorConsole(alle, "PS2");
        t.ok(Library.voorConsole(alle, "Alles").size() == 2 && ps2.size() == 1 && "PS2".equals(ps2.get(0).system)
                        && Library.voorConsole(alle, "SNES").isEmpty(),
                "duplicates follow the console filter");
        t.ok("Spel verwijderen?".equals(Library.verwijderVraag("")) && Library.verwijderSlot("").contains("Cocoon")
                        && "Spel verwijderd ✓".equals(Library.verwijderMelding("Spel", "")),
                "removing a game says the game goes");
        t.ok("Dubbele kopie verwijderen?".equals(Library.verwijderVraag("Spel.chd"))
                        && "Deze kopie blijft staan: Spel.chd".equals(Library.verwijderSlot("Spel.chd"))
                        && "Dubbele kopie verwijderd ✓".equals(Library.verwijderMelding("Spel", "Spel.chd")),
                "removing a duplicate names the copy that stays");
        t.ok("Spel verwijderd ✓".equals(Library.addonMelding("Spel", 1, 1))
                        && "3 updates/DLC verwijderd ✓".equals(Library.addonMelding("Spel", 3, 3))
                        && "1 van 2 updates/DLC verwijderd".equals(Library.addonMelding("Spel", 1, 2)),
                "a partly failed removal of updates and DLC is not reported as done");
        // A disabled provider must not look like the user's selected primary. Keep its real role in
        // routing. The compact line in the list shows coverage and the archive format instead.
        t.ok(RomSources.shortInfo(RomSources.ROMSFUN).equals("62 consoles · ZIP")
                        && RomSources.shortInfo(RomSources.IA).equals(ArchiveSets.SYSTEMS.size() + " systemen · "
                                + ArchiveSets.ITEMS.size() + " lijsten")
                        && !RomSources.skipAllBrowse(RomSources.ROMSFUN) && !RomSources.skipAllBrowse(RomSources.IA)
                        && RomSources.uiHint(RomSources.IA).contains("ingeschakeld")
                        && RomSources.uiHint(RomSources.BLUEROMS).contains("TorBox"),
                "source texts are Dutch and name the right archive");
    }
}
