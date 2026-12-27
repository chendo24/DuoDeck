package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Checks.*;
import static nl.duodeck.Net.*;
import static android.provider.DocumentsContract.*;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** BlueRoms contracts use local fixtures. Only live() touches allowed public metadata endpoints. */
final class BlueRomsChecks {
    final Checks t;
    BlueRomsChecks(Checks tests) {
        t = tests;
    }
    static final String GBA_TOKEN = "/download/gAAAAABrTEST_token_1234567890%3D%3D";
    static final String GBA_FRESH_TOKEN = "/download/gAAAAABrFRESH_token_ABCDEFGHIJ%3D%3D";
    static final String SNES_TOKEN = "/download/gAAAAABrTEST_token_ABCDEFGHIJKLMNOP%3D%3D";
    static final String PS5_TOKEN = "/download/gAAAAABrTEST_token_PS5_1234567890%3D%3D";
    static final String HASH_A = "513174fd5ad43bb3619e2e87b690e0e5605acc80";
    static final String HASH_B = "3a7e9caf3b6f11ad5ccfd4e1732384543fae5d30";
    static final String RAW_A = "magnet:?xt=urn:btih:" + HASH_A
            + "&xt=urn:btmh:1220b904af96f2161a3bcadf336b220b57e3d472a6d9f59a7c5745b9d2e3f9830f2c"
            + "&dn=Pokemon Emerald (USA, Europe) [Rev 1]&tr=udp://tracker.opentrackr.org:1337/announce"
            + "&tr=javascript:evil&ws=https://untrusted.example/seed";
    static final String CLEAN_A = "magnet:?xt=urn:btih:" + HASH_A;
    static final String RAW_B = "magnet:?xt=urn:btih:" + HASH_B + "&dn=Super Mario World (USA)"
            + "&tr=udp://tracker.torrent.eu.org:451/announce";
    static final String CLEAN_B = "magnet:?xt=urn:btih:" + HASH_B;
    static String b64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
    static Reply html(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        return new Reply(200, null, "text/html; charset=utf-8", bytes.length, new ByteArrayInputStream(bytes));
    }
    static String card(String platform, String slug, String title, String size, String token) {
        return card(platform, slug, title, size, token, "/static/game/686/imgs/covers/cover1.png", "8.7");
    }
    static String card(String platform, String slug, String title, String size, String token,
            String cover, String score) {
        return "<div class=\"col-xs-12 col-sm-6\"><div class=\"card\" style=\"margin-bottom:20px\">"
                + "<div class=\"card-image\"><a href=\"/game/" + platform + "/" + slug
                + "\"><img src=\"" + cover + "\" alt=\"cover\"></a></div>"
                + "<div class=\"card-body\"><h4 class=\"card-title\" style=\"font-size:16px\">"
                + "<a href=\"/game/" + platform + "/" + slug + "\">" + title + "</a></h4>"
                + "<p class=\"card-text\" style=\"margin:0\"><strong>Platform:</strong> <a href=\"/" + platform
                + "\">Platform label</a><br><strong>Size:</strong> " + size
                + "<br><strong>Release Date:</strong> 2005-05-01<br><strong>Score:</strong> " + score
                + "</p></div>"
                + "<div class=\"card-footer\"><a href=\"" + token
                + "\" class=\"btn btn-sm btn-primary\" title=\"Download Now\"></a></div></div></div>";
    }
    static String search(boolean next, String... cards) {
        return "<!DOCTYPE html><html><body><h2>Search results</h2>" + String.join("", cards)
                + "<ul class=\"pagination\">"
                + (next ? "<li><a href=\"/search?page=2&amp;q=&amp;g=0&amp;p=0&amp;ord=desc&amp;at=score\">2</a></li>" : "")
                + "</ul></body></html>";
    }
    static String search(String... cards) {
        return search(false, cards);
    }
    static String detailPage(String genre, String dev, String pub, String score, String date, String token) {
        return "<!DOCTYPE html><html><body><div class=\"panel panel-default\">"
                + "<div class=\"panel-body\">"
                + "<strong>Platform:</strong> <br>Game Boy Advance"
                + "<strong>Release date:</strong> <br>" + date
                + "<strong>Genre:</strong> <br>" + genre
                + "<strong>Publisher:</strong> <br>" + pub
                + "<strong>Developer:</strong> <br>" + dev
                + "<span class=\"score-value\">" + score + "</span>"
                + "<hr><a href=\"" + token + "\" class=\"btn btn-lg btn-primary\">Download Now</a>"
                + "</div></div><!-- <div class=\"panel-body\"><strong>Genre:</strong> Commented</div> --></body></html>";
    }
    private static String plaat(String soort, int nr, String woorden) {
        String u = "/static/game/77/imgs/" + soort + nr + ".png";
        return "<a href=\"" + u + "\" data-fancybox=\"g\" data-caption=\"" + woorden + "\"><img src=\"" + u + "\" alt=\"" + woorden + "\"></a>";
    }
    private static String paneel(String kop, String... platen) {
        return "<div class=\"panel panel-default\"><div class=\"panel-heading\"><h3>" + kop + "</h3></div><div class=\"panel-body\">"
                + String.join("", platen) + "</div></div>";
    }
    /** A page as the source really writes it: the disc before the front, the title screen before the game. */
    static String fotoPagina(String genre, String verhaal) {
        return detailPage(genre, "Maker", "Uitgever", "8.0", "2001-01-01", GBA_FRESH_TOKEN).replace("</body>",
                "<!-- <h3 class=\"panel-title\">Game description</h3>--><!-- " + verhaal + "-->" + paneel("How to Play", "x")
                        + paneel("Covers", plaat("covers/cover", 1, "Media"), plaat("covers/cover", 2, "Back Cover"),
                                plaat("covers/cover", 3, "Front Cover"), plaat("covers/cover", 4, "Manual"))
                        + paneel("Screenshots", plaat("screenshots/screenshot", 1, "Title screen"), plaat("screenshots/screenshot", 2, "Main Menu"),
                                plaat("screenshots/screenshot", 3, "Jumping over a shark"), plaat("screenshots/screenshot", 4, "It&#39;s a trap!"))
                        + "</body>");
    }
    private void fotos() throws Exception {
        String b = "https://www.blueroms.ws/static/game/77/imgs/";
        String zee = "A dolphin swims through the <i>oceans</i> to find its family.";
        BlueRoms.Details d = BlueRoms.parseDetails(fotoPagina("Action", zee));
        t.ok(d.covers.equals(Arrays.asList(b + "covers/cover3.png", b + "covers/cover2.png", b + "covers/cover1.png")),
                "the front of the box comes first and the booklet is no cover");
        t.ok(d.screenshots.equals(Arrays.asList(b + "screenshots/screenshot3.png", b + "screenshots/screenshot4.png",
                        b + "screenshots/screenshot1.png", b + "screenshots/screenshot2.png")),
                "photos of the game itself come before its title and its menus");
        Game leeg = new BlueRoms.Offer("Zeespel", "GBA", "", "gba/zeespel", "", "", "", 0).game();
        leeg.blue.details = d;
        BlueRoms.applyDetails(leeg, d);
        t.ok(leeg.picture.equals(b + "covers/cover3.png") && Fotos.naam(leeg, b + "covers/cover2.png").equals(Fotos.ACHTER)
                        && Fotos.naam(leeg, b + "covers/cover1.png").equals(Fotos.SPEL),
                "a game without a cover gets its front, and every other picture is called what it is");
        t.ok(MediaLightbox.buildGallery(leeg).equals(Arrays.asList(b + "covers/cover3.png", b + "screenshots/screenshot3.png",
                        b + "screenshots/screenshot4.png", b + "screenshots/screenshot1.png", b + "screenshots/screenshot2.png",
                        b + "covers/cover2.png", b + "covers/cover1.png")),
                "the pile starts with the front, then the game, then the rest of the package");
        t.ok("zee".equals(d.thema) && "zee".equals(Decor.soort(leeg)), "an action game about the ocean stands in the sea");
        t.ok("".equals(BlueRoms.parseDetails(fotoPagina("Sports", zee)).thema), "a match stays a match, whatever the story says");
        t.ok("actie".equals(Decor.soort(speel("Zomaar iets", "Action", "Nobody knows."))), "without a clue an action game keeps its own page");

        t.ok(!Decor.onzeker(null) && !Fotos.komt(null) && MediaLightbox.aantal(null) == 0, "an empty shelf waits for nothing");

        // a game from another source borrows the photos of the same title on the same system
        Game elders = new Game("Zeespel (Europe)", "GBA", "HexRom");
        elders.hexrom = new HexRom.Offer("Zeespel", "GBA", "zeespel", "", "Action");
        elders.picture = "https://elders.example/voor.png";
        t.ok(MediaLightbox.aantal(elders) == 0, "another source has no photos of its own");
        Fake net = new Fake(html("<html><body>" + card("gba", "zeespel_2", "Zeespel 2", "8MiB", GBA_TOKEN)
                        + card("gba", "zeespel", "Zeespel", "8MiB", GBA_TOKEN) + "</body></html>"), html(fotoPagina("Action", zee)));
        BlueRoms.Details geleend = Fotos.haal(new Net(net), elders);
        t.ok(geleend != null && net.urls.size() == 2 && net.urls.get(1).endsWith("/game/gba/zeespel"),
                "photos are looked for under the same title, never under its sequel");
        Fotos.bewaar(elders, geleend);
        List<String> stapel = MediaLightbox.buildGallery(elders);
        t.ok(stapel.get(0).equals(elders.picture) && stapel.get(1).equals(b + "screenshots/screenshot3.png")
                        && !stapel.contains(b + "covers/cover3.png") && elders.blue == null && "zee".equals(Decor.soort(elders)),
                "borrowed photos leave its own cover, its own download and nothing twice");
        // the kept list came first and brought the photos in; the fresh list then has the same game anew
        Game vers = new BlueRoms.Offer("Zeespel", "GBA", GBA_TOKEN, "gba/zeespel", "", "", "", 0).game();
        t.ok(MediaLightbox.aantal(vers) > 0 && Main.genreOf(vers).isEmpty() && Fotos.neemOver(vers)
                        && "Action".equals(Main.genreOf(vers)) && !Fotos.neemOver(vers),
                "a game from a fresh list also takes over its genre and region");
        Game ander = new BlueRoms.Offer("Zeespel", "GBA", GBA_TOKEN, "gba/zeespel_jp", "", "", "", 0).game();
        t.ok(!Fotos.neemOver(ander), "never the facts of another release");
        Fotos.vergeet();
        t.ok(Library.bestMatch("GBA", "Mega Man Battle Network 3 Blue Version (USA).gba",
                        Collections.singletonList(new Game("Mega Man Battle Network 3 White Version", "GBA", "BlueRoms"))) == null,
                "one other word in a long title is another game with another cover");
    }
    private static Game speel(String titel, String genre, String verhaal) {
        Game g = new BlueRoms.Offer(titel, "GBA", "", "gba/iets", "", "", "", 0).game();
        g.blue.details = BlueRoms.parseDetails(fotoPagina(genre, verhaal).replace("a shark", "it"));
        return g;
    }
    static String landing(String magnet) {
        return "<!DOCTYPE html><html><body><div class=\"magnet-box\" data-link=\"" + b64(magnet)
                + "\"><div class=\"magnet-actions\"><button id=\"magnet-button\">Open</button></div></div></body></html>";
    }
    void unit(Context c) throws Exception {
        Source blue = BlueRoms.source();
        t.ok(blue.type.equals("blueroms") && blue.id.equals(BlueRoms.ID) && blue.url.isEmpty()
                        && blue.searchable() && !blue.indexer()
                        && blue.info().equals(BlueRoms.DESC),
                "BlueRoms is a keyless, URL-less built-in search source");
        List<Source> packed = Catalog.pack("{version:1,sources:[{type:'blueroms',name:'BlueRoms'}]}");
        t.ok(packed.size() == 1 && packed.get(0).id.equals(blue.id), "official BlueRoms source can be stored");
        t.rejected("BlueRoms source rejects unknown fields",
                () -> Catalog.pack("{version:1,sources:[{type:'blueroms',name:'BlueRoms',url:'https://evil.example/'}]}"));
        t.rejected("BlueRoms source requires the official label",
                () -> Catalog.pack("{version:1,sources:[{type:'blueroms',name:'Other'}]}"));
        t.ok(Offline.allowed(blue.id), "BlueRoms public browse metadata can be cached offline");
        t.ok(BlueRoms.PLATFORMS.values().stream().allMatch(code -> Systems.entries.containsKey(code)),
                "every BlueRoms platform maps to a known DuoDeck system");
        Map<String, String> expected = new LinkedHashMap<>();
        for (String pair : new String[] {"gba=GBA", "snes=SNES", "n64=N64", "nds=DS", "3ds=3DS", "gamecube=GC",
                     "wii=Wii", "wiiu=WiiU", "switch=Switch", "switch2=Switch2", "genesis=MD", "ps1=PS1", "ps2=PS2",
                     "ps3=PS3", "ps4=PS4", "ps5=PS5", "psp=PSP", "psvita=Vita", "saturn=Saturn", "dreamcast=DC",
                     "neogeo=NeoGeo", "xbox=Xbox", "xbox360=Xbox360", "arcade=MAME"}) {
            String[] bits = pair.split("=");
            expected.put(bits[0], bits[1]);
        }
        t.ok(expected.equals(BlueRoms.PLATFORMS), "BlueRoms path codes map explicitly, keeping Switch 2 and PS5 separate");
        t.ok(!BlueRoms.playable("Switch2") && !BlueRoms.playable("PS5") && BlueRoms.playable("Switch")
                        && BlueRoms.playable("PS4"),
                "Switch 2 and PS5 remain info-only until storage formats exist");
        t.ok(BlueRoms.query(" Pokémon - Emerald Version (USA, Europe) ").equals("pokemon emerald version")
                        && BlueRoms.query("The Legend of Zelda: The Minish Cap").equals("the legend of zelda the minish cap")
                        && BlueRoms.query("Yoshi's Island [Rev 1]").equals("yoshis island")
                        && BlueRoms.query(" (USA) ").isEmpty(),
                "search terms are accent-folded words without punctuation or region tags");
        t.ok(BlueRoms.searchUrl("pokemon emerald", "GBA", 1)
                        .equals("https://www.blueroms.ws/search?page=1&q=pokemon%20emerald&g=0&p=gba&ord=desc&at=date")
                        && BlueRoms.searchUrl("", "GBA", 1)
                        .equals("https://www.blueroms.ws/search?page=1&q=&g=0&p=gba&ord=desc&at=score")
                        && BlueRoms.searchUrl("mario", "", 2).contains("page=2&q=mario&g=0&p=0&"),
                "browse uses score order, search uses date order, pagination encoded");
        t.ok(BlueRoms.picture("https://www.blueroms.ws/static/game/686/imgs/covers/cover1.png")
                        && !BlueRoms.picture("https://www.blueroms.ws/static/game/686/imgs/covers/../evil.png")
                        && Media.validate("https://www.blueroms.ws/static/game/686/imgs/covers/cover1.png") != null,
                "only strict BlueRoms cover paths pass Media.validate");

        String page = search(true,
                card("gba", "pokemon_emerald_version", "Pok&#233;mon &amp; &#39;Emerald&#39;", "6.7MiB", GBA_TOKEN),
                card("snes", "super_mario_world", "Super Mario World", "768.0KiB", SNES_TOKEN),
                card("ps5", "future_title", "Future Title", "40.0GiB", PS5_TOKEN),
                card("unknown", "future_console_game", "Future Game", "1.0GiB", GBA_TOKEN),
                card("gba", "bad_token", "Bad Token", "1.0MiB", "/download/../evil"));
        List<BlueRoms.Offer> offers = BlueRoms.parse(page);
        t.ok(offers.size() == 4 && offers.get(0).title.equals("Pokémon & 'Emerald'")
                        && offers.get(0).system.equals("GBA") && offers.get(0).score.equals("8.7")
                        && offers.get(0).bytes > 7_000_000 && offers.get(0).bytes < 7_100_000
                        && offers.get(0).cover.equals("https://www.blueroms.ws/static/game/686/imgs/covers/cover1.png")
                        && offers.get(1).system.equals("SNES") && offers.get(1).bytes == 768L * 1024
                        && offers.get(2).system.equals("PS5") && !offers.get(2).canRequest()
                        && offers.get(3).download.isEmpty() && !offers.get(3).canRequest(),
                "cards parse safely per card; invalid tokens and PS5 cannot request downloads");

        t.ok(BlueRoms.magnet(RAW_A).equals(CLEAN_A) && Box.magnet(CLEAN_A) && Box.magnet(CLEAN_B),
                "magnet keeps only the bare validated 40-hex btih, dropping trackers/names/webseeds");
        t.ok(BlueRoms.hexHash("MFRGGZDFMZTWQ2LKNNWG23TPOBYXE43U").equals("6162636465666768696a6b6c6d6e6f7071727374"),
                "Base32 btih is converted to 40-char hex");
        for (String bad : new String[] {"magnet:?dn=NoHash&tr=udp://tracker.example:80/announce",
                     "magnet:?xt=urn:btih:1234", "magnet:?xt=urn:btih:" + HASH_A + "&xt=urn:btih:" + HASH_B, "https://x"})
            t.rejected("invalid BlueRoms magnet ignored", () -> BlueRoms.magnet(bad));
        t.ok(BlueRoms.pageMagnet(landing(RAW_A)).equals(CLEAN_A)
                        && BlueRoms.pageMagnet(landing(RAW_B).replace(b64(RAW_B), b64(RAW_B).replace("=", "")))
                        .equals(CLEAN_B),
                "base64 magnet read from landing page with or without padding");
        t.rejected("multiple magnet boxes rejected",
                () -> BlueRoms.pageMagnet(landing(RAW_A) + landing(RAW_B)));

        // Detail page parsing
        BlueRoms.Details parsed = BlueRoms.parseDetails(
                detailPage("Racing / Driving", "Rockstar Leeds Ltd.", "Rockstar Games, Inc.",
                        "9.4", "2009-03-17", GBA_FRESH_TOKEN));
        t.ok("Racing · Driving".equals(parsed.genre) && "Rockstar Leeds Ltd.".equals(parsed.developer)
                        && "Rockstar Games, Inc.".equals(parsed.publisher) && "9.4".equals(parsed.score)
                        && "2009-03-17".equals(parsed.date) && GBA_FRESH_TOKEN.equals(parsed.download),
                "detail page extracts genre, developer, publisher, score, date and fresh token while ignoring comments");

        // Full BlueRoms /game/ page: files, region, languages, revision, emulator, covers, screenshots, related
        String richHtml = detailPage("Role-playing (RPG)", "Game Freak", "Nintendo", "9.6", "2004-09-16", GBA_FRESH_TOKEN)
                .replace("</body>",
                        "<div class=\"panel panel-default\"><div class=\"panel-heading\"><h3>How to Play</h3></div>"
                        + "<div class=\"panel-body\"><div class=\"emulator-info\">Recommended Emulator: <a href=\"https://mgba.io/\">RetroArch</a> (core: mgba), great accuracy.<br>BIOS info</div></div></div>"
                        + "<div class=\"panel panel-default\"><div class=\"panel-heading\"><h3>Game Files Information</h3></div>"
                        + "<div class=\"panel-body\"><strong>Torrent Name:</strong> <br>Pokemon - Emerald Version (USA, Europe) (En,Fr,De,Es,It) (Rev 1)"
                        + "<strong>Region:</strong> <br>USA"
                        + "<strong>Files Size:</strong> <br>6.7MiB"
                        + "<ul class=\"file-list\"><li><span class=\"file-name\">Pokemon - Emerald Version (USA, Europe).zip</span></li></ul></div></div>"
                        + "<div class=\"panel panel-default\"><div class=\"panel-heading\"><h3>Covers</h3></div>"
                        + "<div class=\"panel-body\"><img src=\"/static/game/686/imgs/covers/cover1.jpg\">"
                        + "<img src=\"/static/game/686/imgs/covers/cover2.png\"></div></div>"
                        + "<div class=\"panel panel-default\"><div class=\"panel-heading\"><h3>Screenshots</h3></div>"
                        + "<div class=\"panel-body\"><img src=\"/static/game/686/imgs/screenshots/screenshot1.png\">"
                        + "<img src=\"/static/game/686/imgs/screenshots/screenshot2.jpg\">"
                        + "<img src=\"/static/game/686/imgs/screenshots/../evil.png\"></div></div>"
                        + "<div class=\"related-games-heading text-center\"><h3 class=\"related-games-title\">You May Also Like</h3></div>"
                        + "<div class=\"card\"><div class=\"card-image\"><a href=\"/game/gba/pokemon_ruby\"><img src=\"/static/game/687/imgs/covers/cover1.jpg\"></a></div>"
                        + "<div class=\"card-body\"><h5 class=\"card-title\"><a href=\"/game/gba/pokemon_ruby\">Pok&#233;mon Ruby</a></h5></div></div>"
                        + "</body>");
        BlueRoms.Details rich = BlueRoms.parseDetails(richHtml);
        t.ok("USA".equals(rich.region) && rich.torrentName.contains("Emerald Version")
                        && "En, Fr, De, Es, It".equals(rich.languages) && "Rev 1".equals(rich.revision)
                        && rich.bytes > 7_000_000 && rich.files.size() == 1
                        && rich.emulator.contains("RetroArch (core: mgba)")
                        && rich.covers.size() == 2 && rich.screenshots.size() == 2
                        && rich.related.size() == 1 && "Pokémon Ruby".equals(rich.related.get(0).title)
                        && "GBA".equals(rich.related.get(0).system),
                "rich /game/ page extracts region, languages, revision, files, emulator, covers, screenshots and related games");
        fotos();
        t.ok(BlueRoms.screenshot("https://www.blueroms.ws/static/game/686/imgs/screenshots/screenshot1.png")
                        && !BlueRoms.screenshot("https://www.blueroms.ws/static/game/686/imgs/screenshots/../evil.png")
                        && Media.validate("https://www.blueroms.ws/static/game/686/imgs/screenshots/screenshot2.jpg") != null,
                "only strict BlueRoms screenshot paths pass Media.validate");

        // Lazy browse makes zero /download/ requests
        Checks.Fake lazyBrowse = new Checks.Fake(html(search(true,
                card("gba", "pokemon_emerald_version", "Pokémon Emerald Version", "6.7MiB", GBA_TOKEN))));
        BlueRoms.Page browsed = BlueRoms.browse(new Net(lazyBrowse), "", "GBA", 1);
        Game emerald = browsed.games.get(0);
        t.ok(browsed.games.size() == 1 && browsed.next && emerald.link.isEmpty() && emerald.blue != null
                        && emerald.available() && lazyBrowse.urls.size() == 1
                        && lazyBrowse.urls.get(0).contains("at=score")
                        && emerald.description.contains("Score 8,7"),
                "browse loads public card metadata without touching /download/");

        // Auto detail enrichment applies cleanly
        Checks.Fake detailsFetch = new Checks.Fake(html(
                detailPage("Role-playing (RPG)", "Game Freak", "Nintendo", "9.6", "2004-09-16", GBA_FRESH_TOKEN)));
        BlueRoms.Details d = BlueRoms.details(new Net(detailsFetch), emerald.blue);
        BlueRoms.applyDetails(emerald, d);
        t.ok("Game Freak".equals(emerald.author) && emerald.description.contains("Role-playing (RPG)")
                        && emerald.description.contains("Score 9,6") && emerald.description.contains("Uitgever: Nintendo")
                        && GBA_FRESH_TOKEN.equals(emerald.blue.freshDownload)
                        && detailsFetch.urls.get(0).equals("https://www.blueroms.ws/game/gba/pokemon_emerald_version")
                        && detailsFetch.bearers.get(0) == null,
                "public game page enriches author, genre, publisher and score without credentials");

        // Selected magnet resolution with single token refresh on expiry
        Game freshCard = BlueRoms.parse(search(card("gba", "pokemon_emerald_version", "Pokémon Emerald Version",
                "6.7MiB", GBA_TOKEN))).get(0).game();
        Checks.Fake refresh = new Checks.Fake(
                new Reply(404, null, "text/html", 0, new ByteArrayInputStream(new byte[0])),
                html(detailPage("RPG", "Game Freak", "Nintendo", "9.6", "2004-09-16", GBA_FRESH_TOKEN)),
                html(landing(RAW_A)));
        String resolved = BlueRoms.selected(new Net(refresh), freshCard);
        t.ok(CLEAN_A.equals(resolved) && freshCard.link.isEmpty() && refresh.urls.size() == 3
                        && refresh.urls.get(0).endsWith(GBA_TOKEN)
                        && refresh.urls.get(1).endsWith("/game/gba/pokemon_emerald_version")
                        && refresh.urls.get(2).endsWith(GBA_FRESH_TOKEN)
                        && refresh.bearers.stream().allMatch(Objects::isNull),
                "expired download token refreshes once via /game/ page and never persists magnet on Game");

        // Offline snapshot strips offer/token/magnet and preserves display metadata + mediaId
        String beforeMediaId = Media.id(emerald);
        Game snap = Offline.snapshot(Collections.singletonList(emerald)).get(0);
        t.ok(snap.offline && !snap.available() && snap.blue == null && snap.link.isEmpty()
                        && snap.bytes == emerald.bytes && Media.id(snap).equals(beforeMediaId)
                        && snap.description.contains("Score 9,6"),
                "offline BlueRoms snapshot removes actionable links while keeping metadata and cover ID");

        // browseMany interleaves <=6 selected systems and falls back when >6 page 1 misses all selected
        Checks.Fake multi = new Checks.Fake(
                html(search(true, card("nds", "ds_one", "DS One", "16.0MiB", GBA_TOKEN))),
                html(search(false, card("gba", "gba_one", "GBA One", "8.0MiB", SNES_TOKEN))));
        BlueRoms.Page interleaved = BlueRoms.browseMany(new Net(multi), "", Arrays.asList("DS", "GBA"), 1, null);
        t.ok(interleaved.games.size() == 2 && interleaved.next
                        && "DS".equals(interleaved.games.get(0).system)
                        && "GBA".equals(interleaved.games.get(1).system)
                        && multi.urls.size() == 2,
                "browseMany queries each selected platform and interleaves results");

        // Test >6 platforms where page 1 p=0 has only hidden systems -> falls back to first 4 selected
        List<String> seven = Arrays.asList("DS", "GBA", "PS1", "N64", "SNES", "GC", "Wii");
        Checks.Fake fallback = new Checks.Fake(
                html(search(true, card("ps4", "other_game", "Other Game", "20.0GiB", GBA_TOKEN))),
                html(search(false, card("nds", "ds_two", "DS Two", "16.0MiB", GBA_TOKEN))),
                html(search(false)),
                html(search(false)),
                html(search(false)));
        BlueRoms.Page rescued = BlueRoms.browseMany(new Net(fallback), "", seven, 1, null);
        t.ok(rescued.games.size() == 1 && "DS".equals(rescued.games.get(0).system)
                        && fallback.urls.get(0).contains("&p=0&") && fallback.urls.size() == 5,
                "when global page 1 has zero visible platforms, browseMany falls back to visible platforms");

        // Distinct BlueRoms offers without g.link must not collapse in Catalog.filter or Store.add
        Game altA = BlueRoms.parse(search(card("gba", "emerald_eu", "Emerald", "6.7MiB", GBA_TOKEN))).get(0).game();
        Game altB = BlueRoms.parse(search(card("gba", "emerald_us", "Emerald", "6.8MiB", SNES_TOKEN))).get(0).game();
        List<Group> grouped = Catalog.filter(Collections.singletonList(Arrays.asList(altA, altB)),
                "", "GBA", Collections.emptySet());
        t.ok(grouped.size() == 1 && grouped.get(0).choices.size() == 2,
                "distinct BlueRoms releases stay separate choices despite empty g.link");

        // Refused redirects and bad URLs
        t.rejected("search redirects are refused",
                () -> BlueRoms.browse(new Net(new Checks.Fake(redirect("https://evil.example/"))), "mario", "", 1));
        t.rejected("game page outside fixed host rejected",
                () -> BlueRoms.get(new Net(new Checks.Fake()), "https://evil.example/game/gba/x"));
        t.rejected("non-HTML search answer refused",
                () -> BlueRoms.browse(new Net(new Checks.Fake(new Reply(200, null, "application/json", -1,
                        new ByteArrayInputStream(utf("{}"))))), "mario", "", 1));
        t.rejected("source fetch rejects a key", () -> blue.fetch(new Net(new Checks.Fake()), Checks.FAKE, "mario"));
        t.ok(Store.sameName(new Game("Pokemon - Emerald Version", "GBA", "No-Intro"), emerald),
                "guide matching accepts BlueRoms accents and punctuation differences");

        // Retrostic (FMHY) unit checks: source registration, HTML parsing, cover validation, lazy ZIP resolution
        Source rs = Retrostic.source();
        t.ok(Retrostic.is(rs) && Offline.allowed(rs.id) && rs.builtinRomSite(),
                "Retrostic is an official keyless FMHY ROM source");
        String rsHtml = "<table><tr itemscope itemtype=\"https://schema.org/VideoGame\">"
                + "<meta itemprop=\"gameLocation\" content=\"US\">"
                + "<a href=\"/roms/n64/super-mario-64-83299\"><img data-src=\"/img/screenshots/super-mario-64-thumb.jpg\">"
                + "<span itemprop=\"name\">Super Mario 64</span></a></tr></table>";
        List<Retrostic.Offer> rsOffers = Retrostic.parse(rsHtml, "N64");
        t.ok(rsOffers.size() == 1 && "Super Mario 64".equals(rsOffers.get(0).title)
                        && "N64".equals(rsOffers.get(0).system) && "USA".equals(rsOffers.get(0).region)
                        && Retrostic.picture(rsOffers.get(0).cover)
                        && Media.validate(rsOffers.get(0).cover) != null,
                "Retrostic parses game rows, region, and validated thumbnail paths");
        Checks.Fake rsFake = new Checks.Fake(
                html("<form action=\"/roms/n64/super-mario-64-83299/download\"><input type=\"hidden\" name=\"session\" value=\"123456\"></form>"),
                html("<a href=\"https://downloads.retrostic.com/roms/Super%20Mario%2064%20%28U%29.zip\">Download</a>"));
        String rsUrl = Retrostic.resolveDownload(new Net(rsFake), rsOffers.get(0).game());
        t.ok(rsUrl.equals("https://downloads.retrostic.com/roms/Super%20Mario%2064%20%28U%29.zip"),
                "Retrostic resolves verified direct downloads.retrostic.com ZIP URL lazily");

        // HexRom unit checks: custom-card parsing + lazy direct s*.hexrom.com ZIP resolution
        Source hr = HexRom.source();
        t.ok(HexRom.is(hr) && Offline.allowed(hr.id) && hr.builtinRomSite()
                        && !hr.info().toLowerCase(java.util.Locale.ROOT).contains("fmhy"),
                "HexRom is an official keyless ROM source without FMHY branding");
        String hrCard = "<div class=\"custom-card\"><div class=\"tag\">Platform</div>"
                + "<img src=\"https://hexrom.com/images/icon/n/Super Mario 64.jpg\" />"
                + "<h2>Super Mario 64</h2><p>Nintendo 64</p>"
                + "<a href=\"https://hexrom.com/super-mario-64/\"></a></div>";
        List<HexRom.Offer> hrOffers = HexRom.parse(hrCard, "N64");
        t.ok(hrOffers.size() == 1 && "N64".equals(hrOffers.get(0).system)
                        && HexRom.picture(hrOffers.get(0).cover)
                        && Media.validate(hrOffers.get(0).cover) != null,
                "HexRom parses search cards, genre, system and percent-encoded thumbnail URL");
        Checks.Fake hrFake = new Checks.Fake(
                html("<a href=\"https://s2.hexrom.com/rom/n64/Super%20Mario%2064%20(USA)_hexrom.com.zip\">DL</a>"));
        String hrUrl = HexRom.resolveDownload(new Net(hrFake), hrOffers.get(0).game());
        t.ok(hrUrl.equals("https://s2.hexrom.com/rom/n64/Super%20Mario%2064%20(USA)_hexrom.com.zip"),
                "HexRom resolves verified direct s*.hexrom.com ZIP URL lazily");

        // ConsoleROMs unit checks: thumbnail-home card parsing + direct downloads.consoleroms.com ZIP
        Source cr = ConsoleRoms.source();
        t.ok(ConsoleRoms.is(cr) && Offline.allowed(cr.id) && cr.builtinRomSite(),
                "ConsoleROMs is an official keyless ROM source");
        String crCard = "<div class=\"thumbnail-home\"><a href=\"/roms/gba/pokemon-emerald\">"
                + "<img src=\"https://www.consoleroms.com/img/roms/thumbs/pokemon-emerald-thumb.jpg\" alt=\"Pokemon Emerald\"></a></div>";
        List<ConsoleRoms.Offer> crOffers = ConsoleRoms.parse(crCard, "GBA");
        t.ok(crOffers.size() == 1 && "GBA".equals(crOffers.get(0).system)
                        && ConsoleRoms.picture(crOffers.get(0).cover)
                        && Media.validate(crOffers.get(0).cover) != null,
                "ConsoleROMs parses cards and validated thumbnail URLs");
        Checks.Fake crFake = new Checks.Fake(
                html("<a href=\"https://downloads.consoleroms.com/roms/Pokemon Emerald (USA).zip\">click</a>"));
        String crUrl = ConsoleRoms.resolveDownload(new Net(crFake), crOffers.get(0).game());
        t.ok(crUrl.equals("https://downloads.consoleroms.com/roms/Pokemon%20Emerald%20(USA).zip"),
                "ConsoleROMs resolves verified direct downloads.consoleroms.com ZIP URL with safe percent-encoding");

        // PS2 CHD unit checks: gcard parsing + direct download.ps2chd.com .chd resolution
        Source pc = Ps2Chd.source();
        t.ok(Ps2Chd.is(pc) && Offline.allowed(pc.id) && pc.builtinRomSite() && Ps2Chd.supported("PS2"),
                "PS2 CHD is an official keyless PlayStation 2 CHD source");
        String pcCard = "<article class=\"gcard\"><a href=\"https://ps2chd.com/action/mafia\">"
                + "<img src=\"https://ps2chd.com/output/mafia/cover-sm.webp\">"
                + "<span class=\"size\">3.5GB</span><h3 class=\"gt\">Mafia</h3></a></article>";
        List<Ps2Chd.Offer> pcOffers = Ps2Chd.parse(pcCard);
        t.ok(pcOffers.size() == 1 && pcOffers.get(0).bytes > 3_000_000_000L
                        && Ps2Chd.picture(pcOffers.get(0).cover)
                        && Media.validate(pcOffers.get(0).cover) != null,
                "PS2 CHD parses game cards, GB sizes and validated cover URLs");
        Checks.Fake pcFake = new Checks.Fake(
                html("<a href=\"https://download.ps2chd.com/chdps2emu/mafia.chd\">Download</a>"));
        String pcUrl = Ps2Chd.resolveDownload(new Net(pcFake), pcOffers.get(0).game());
        t.ok(pcUrl.equals("https://download.ps2chd.com/chdps2emu/mafia.chd"),
                "PS2 CHD resolves verified direct download.ps2chd.com .chd URL lazily");

        // TorBox Plan slots & State seeders/peers/speed parsing checks
        Box.Plan proPlan = new Box.Plan(new org.json.JSONObject()
                .put("plan", 2).put("is_subscribed", true).put("additional_concurrent_slots", 2));
        t.ok(proPlan.totalSlots() == 12, "TorBox Plan sums base plan slots + additional_concurrent_slots");
        Box.State swarmState = new Box.State(new org.json.JSONObject()
                .put("download_state", "downloading").put("progress", 0.25)
                .put("seeds", 7).put("peers", 3).put("download_speed", 2500000L).put("active", true));
        t.ok(swarmState.seeds == 7 && swarmState.peers == 3 && swarmState.speed == 2500000L && swarmState.active,
                "TorBox State exposes live seeds, peers, download_speed and active slot flag");
    }
    /** Metadata-only live check: /search, /game/... and one cover image. Never touches /download/. */
    void live() throws Exception {
        Net net = new Net(Net.HTTPS);
        BlueRoms.Page page = BlueRoms.browse(net, "", "GBA", 1);
        t.ok(!page.games.isEmpty() && page.next && page.games.stream().allMatch(g -> "GBA".equals(g.system)),
                "LIVE BlueRoms: GBA browse returns scored list with pagination");
        Game first = page.games.get(0);
        BlueRoms.Details d = BlueRoms.details(net, first.blue);
        t.ok(!d.genre.isEmpty() || !d.developer.isEmpty() || !d.publisher.isEmpty() || !d.score.isEmpty(),
                "LIVE BlueRoms: public /game/ page exposes metadata without visiting /download/");
        t.ok(!d.region.isEmpty() || !d.files.isEmpty() || !d.screenshots.isEmpty(),
                "LIVE BlueRoms: public /game/ page exposes region, files or screenshots");
        if (!first.picture.isEmpty()) {
            try (Reply cover = Net.HTTPS.send(Media.validate(first.picture), null, null, null)) {
                t.ok(Media.decode(cover).getWidth() > 30, "LIVE BlueRoms: public cover image decodes cleanly");
            }
        }
        BlueRoms.Page zelda = BlueRoms.browse(net, "The Legend of Zelda: The Minish Cap", "GBA", 1);
        t.ok(!zelda.games.isEmpty() && zelda.games.stream().allMatch(g -> "GBA".equals(g.system)),
                "LIVE BlueRoms: scoped search stays within the chosen platform");
    }
    /** Runs against the real Main activity without touching saved sources; network is a fake transport. */
    void navigation(Main m) throws Exception {
        Source blue = BlueRoms.source();
        boolean added = m.sources.stream().noneMatch(s -> s.id.equals(blue.id));
        boolean pref = m.prefs.contains("on." + blue.id), prefValue = m.prefs.getBoolean("on." + blue.id, true);
        String filter = m.filter, query = m.query, restore = m.restore, loaded = m.blueLoaded;
        Systems.RootState oldRoot = m.rootState;
        Net net = m.net;
        boolean follow = m.followFirst;
        Checks.Fake fake =
                new Checks.Fake(html(search(card("gba", "pokemon_emerald_version", "Pokémon Emerald Version", "6.7MiB", GBA_TOKEN))));
        boolean[] states = {false}, fetched = {false}, deduped = {false};
        Throwable[] problem = {null};
        t.runOnMainSync(() -> {
            try {
                if (added)
                    m.sources.add(blue);
                m.prefs.edit().putBoolean("on." + blue.id, true).commit();
                m.filter = "DS";
                m.query = "Delve";
                String ds = m.blueState();
                m.filter = "GBA";
                m.query = "Pokémon Emerald Version";
                String gba = m.blueState();
                m.filter = "Overig";
                m.query = "mario";
                String other = m.blueState();
                states[0] = ds.startsWith("delve\nDS\nDS") && gba.startsWith("pokemon emerald version\nGBA\nGBA")
                        && other.startsWith("mario\n\n");
                boolean verborgen = m.prefs.getBoolean("hide.GBA", false), stond = m.prefs.contains("hide.GBA");
                m.prefs.edit().putBoolean("hide.GBA", false).commit();
                boolean voor = m.platformVisible("GBA");
                m.prefs.edit().putBoolean("hide.GBA", true).commit();
                states[0] &= !m.platformVisible("GBA") && !m.visiblePlatforms().contains("GBA");
                m.prefs.edit().putBoolean("hide.GBA", false).commit();
                states[0] &= m.platformVisible("GBA") == voor;
                if (stond)
                    m.prefs.edit().putBoolean("hide.GBA", verborgen).commit();
                else
                    m.prefs.edit().remove("hide.GBA").commit();
                m.net = new Net(fake);
                List<Game> hits = m.fetch(blue, "Pokémon Emerald Version (USA, Europe)", "GBA");
                fetched[0] = hits.size() == 1 && hits.get(0).system.equals("GBA") && hits.get(0).available()
                        && hits.get(0).link.isEmpty() && fake.urls.size() == 1
                        && fake.urls.get(0).contains("&p=gba&") && fake.bearers.stream().allMatch(Objects::isNull);

                // Verify Browser.combine suppresses No-Intro duplicates of BlueRoms titles
                Game guideDup = Guide.all.get("GBA").entry("Pokemon Emerald Version (Europe)", "Europe");
                Game guideMissing = Guide.all.get("GBA").entry("Unique Homebrew (Europe)", "Europe");
                String prevCode = m.browser.code;
                List<Group> prevItems = m.browser.items;
                boolean prevCat = m.prefs.getBoolean("catalogues", false), hadCat = m.prefs.contains("catalogues");
                try {
                    m.prefs.edit().putBoolean("catalogues", true).commit();
                    m.filter = "GBA";
                    m.browser.code = "GBA";
                    m.browser.items = Arrays.asList(StoreChecks.group(guideDup), StoreChecks.group(guideMissing));
                    m.browser.filtered = null;
                    List<Group> combined = m.browser.combine(Collections.singletonList(StoreChecks.group(hits.get(0))), "");
                    deduped[0] = combined.size() == 2
                            && combined.get(0).first().blue != null
                            && combined.get(1).first().guide
                            && "Unique Homebrew".equals(combined.get(1).first().title);
                } finally {
                    if (hadCat)
                        m.prefs.edit().putBoolean("catalogues", prevCat).commit();
                    else
                        m.prefs.edit().remove("catalogues").commit();
                    m.browser.code = prevCode;
                    m.browser.items = prevItems;
                    m.browser.filtered = null;
                }
            } catch (Throwable e) {
                problem[0] = e;
            } finally {
                m.net = net;
                m.rootState = oldRoot;
                m.filter = filter;
                m.query = query;
                m.restore = restore;
                m.blueLoaded = loaded;
                m.followFirst = follow;
                if (added)
                    m.sources.removeIf(s -> s.id.equals(blue.id));
                if (pref)
                    m.prefs.edit().putBoolean("on." + blue.id, prefValue).commit();
                else
                    m.prefs.edit().remove("on." + blue.id).commit();
            }
        });
        if (problem[0] != null)
            throw new AssertionError("BlueRoms Main integration failed", problem[0]);
        t.ok(states[0], "Main tracks BlueRoms query and visible platform scope accurately");
        t.ok(fetched[0], "Main.fetch sends a keyless scoped BlueRoms search with zero /download/ crawl");
        t.ok(deduped[0], "Browser.combine keeps BlueRoms on top and adds only missing No-Intro/Redump titles");
    }
    /** Isolates the activity's feed list, loads one scoped query through reload() and restores all state. */
    void reload(Main m) throws Exception {
        Source blue = BlueRoms.source();
        Checks.Fake fake = new Checks.Fake(
                html(search(card("gba", "pokemon_emerald_version", "Pok&#233;mon Emerald Version", "6.7MiB", GBA_TOKEN))));
        List<Source> sources = new ArrayList<>(m.sources);
        Map<String, List<Game>> feeds = new LinkedHashMap<>(m.feeds);
        Map<String, String> errors = new LinkedHashMap<>(m.errors);
        List<Group> rows = m.rows;
        int pending = m.pending, generation = m.generation, index = m.index;
        String filter = m.filter, query = m.query, restore = m.restore, loaded = m.blueLoaded,
               sourceQuery = m.sourceQuery, platformsLoaded = m.bluePlatformsLoaded;
        boolean follow = m.followFirst;
        Net net = m.net;
        boolean[] shown = {false};
        t.runOnMainSync(() -> {
            m.sources.clear();
            m.sources.add(blue);
            m.net = new Net(fake);
            m.filter = "GBA";
            m.query = "Pokémon Emerald Version";
            m.restore = "";
            m.followFirst = true;
            m.reload(true);
        });
        t.awaitUi(() -> m.pending == 0 && !m.feeds.getOrDefault(blue.id, Collections.emptyList()).isEmpty(),
                "scoped BlueRoms feed loaded in a system filter");
        t.runOnMainSync(() -> {
            List<Game> hits = m.feeds.getOrDefault(blue.id, Collections.emptyList());
            shown[0] = hits.size() == 1 && hits.get(0).system.equals("GBA") && hits.get(0).available()
                    && hits.get(0).link.isEmpty() && fake.urls.size() == 1
                    && fake.urls.get(0).contains("q=pokemon%20emerald%20version&g=0&p=gba&")
                    && m.rows.stream().anyMatch(g -> g.first().system.equals("GBA")
                            && g.first().title.equals("Pokémon Emerald Version"));
            m.sources.clear();
            m.sources.addAll(sources);
            m.feeds.clear();
            m.feeds.putAll(feeds);
            m.errors.clear();
            m.errors.putAll(errors);
            m.pending = pending;
            m.generation = generation;
            m.rows = rows;
            m.index = index;
            m.filter = filter;
            m.query = query;
            m.restore = restore;
            m.blueLoaded = loaded;
            m.bluePlatformsLoaded = platformsLoaded;
            m.sourceQuery = sourceQuery;
            m.followFirst = follow;
            m.net = net;
            m.render();
        });
        t.ok(shown[0], "reload feeds BlueRoms with the real query and GBA scope and shows the result in the shop");
    }
    /** End-to-end synthetic BlueRoms -> TorBox -> SAF download proving no key leaks and no direct game bytes. */
    void transferFlow(Context c, Main m, Uri tree) throws Exception {
        if (!FAKE.equals(m.vault.get(Vault.ACCOUNT)) || !Files.parentId(tree).equals("primary:Documents/DuoDeckTest"))
            throw new AssertionError("isolated emulator profile required");
        String title = "BlueDemo" + UUID.randomUUID().toString().substring(0, 6);
        // No per-console override or explicit root filter. The first store download must create gba.
        String filename = title + ".gba";
        ContentResolver cr = c.getContentResolver();
        Systems.Folders before = Systems.scan(cr, tree);
        if (before.direct.containsKey("gba") || before.conflicts.contains("GBA"))
            throw new AssertionError("an empty isolated GBA destination is required");
        byte[] zip = Advanced.zip("game/" + filename, "PLAY");
        String ready = "{id:55,progress:1,download_present:true,download_finished:true,files:["
                + "{id:8,name:'" + title + "/" + title + ".zip',size:" + zip.length + "}]}";
        Fake fake = new Fake(
                html(detailPage("Platform", "Demo Dev", "Demo Pub", "9.1", "2004-01-01", GBA_TOKEN)),
                html(landing(RAW_A)),
                result("{torrent_id:55}"),
                result(ready),
                result("'https://a.tb-cdn.io/test'"),
                redirect("https://b.tb-cdn.earth/final"),
                Advanced.data(zip));
        BlueRoms.Offer offer = new BlueRoms.Offer(title, "GBA", GBA_TOKEN, "gba/" + title.toLowerCase(Locale.ROOT),
                "", "2004-01-01", "9.1", zip.length + 18);
        Game game = offer.game();
        String target = Systems.childId(Files.parentId(tree), "gba");
        Uri saved = buildDocumentUriUsingTree(tree, target + "/" + filename);
        SharedPreferences p = m.prefs;
        String oldGba = p.getString("map.GBA", null), history = p.getString("history", null);
        String root = p.getString("map.Hoofdmap", null), child = p.getString("child.GBA", null);
        boolean hadFollow = p.contains("followRoot"), oldFollow = p.getBoolean("followRoot", false);
        try {
            p.edit().remove("map.GBA").remove("child.GBA").putString("map.Hoofdmap", tree.toString())
                    .remove("followRoot").commit();
            t.runOnMainSync(() -> {
                m.net = new Net(fake);
                new Store(m, StoreChecks.group(game)).open();
            });
            t.awaitUi(() -> m.store.visible() && game.blue.details != null && t.visibleRow(m, 0),
                    "BlueRoms detail page loaded");
            t.ok(fake.urls.size() == 1 && fake.urls.get(0).contains("/game/gba/")
                            && fake.bearers.get(0) == null && game.author.equals("Demo Dev")
                            && !m.store.blueLoading,
                    "opening BlueRoms title fetches only public /game/ metadata without credentials");
            t.tapChoice(m, 0);
            t.awaitUi(() -> m.job == null && m.local.contains(game.key()), "BlueRoms game saved via TorBox");
            t.ok(fake.urls.size() == 7
                            && fake.urls.get(1).endsWith(GBA_TOKEN)
                            && fake.urls.get(2).endsWith("torrents/createtorrent")
                            && fake.forms.get(2).contains(CLEAN_A)
                            && fake.bearers.get(1) == null
                            && FAKE.equals(fake.bearers.get(2))
                            && fake.bearers.get(6) == null
                            && fake.urls.get(6).equals("https://b.tb-cdn.earth/final"),
                    "only TorBox delivers bytes; no secret goes to BlueRoms or CDN; trackers stripped");
            try (InputStream in = cr.openInputStream(saved)) {
                t.ok(Arrays.equals(read(in, 10), utf("PLAY")) && game.link.isEmpty(),
                        "BlueRoms ZIP unpacked to SAF and magnet never persisted on Game");
            }
            t.ok("gba".equals(Systems.scan(cr, tree).known.get("GBA"))
                            && Systems.path(p, "GBA").endsWith(" › gba") && !p.contains("map.GBA"),
                    "store download created the ES-DE folder on demand");
            try (android.database.Cursor contents = cr.query(buildChildDocumentsUriUsingTree(tree, target),
                        new String[] {Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                t.ok(contents != null && contents.moveToFirst() && filename.equals(contents.getString(0))
                                && !contents.moveToNext(), "auto-created gba contains only the extracted game, no ZIP");
            }
        } finally {
            t.runOnMainSync(() -> {
                if (m.current != null)
                    m.current.dismiss();
                if (m.job != null)
                    m.job.clear();
            });
            if ("gba".equals(Systems.scan(cr, tree).known.get("GBA"))) {
                try { deleteDocument(cr, saved); } catch (FileNotFoundException ignored) {}
                try (android.database.Cursor contents = cr.query(buildChildDocumentsUriUsingTree(tree, target),
                            new String[] {Document.COLUMN_DOCUMENT_ID}, null, null, null)) {
                    if (contents != null && !contents.moveToFirst())
                        deleteDocument(cr, buildDocumentUriUsingTree(tree, target));
                }
            }
            SharedPreferences.Editor ed = p.edit().putString("history", history).remove("local:" + game.key())
                    .putString("map.Hoofdmap", root).putString("child.GBA", child);
            if (oldGba != null)
                ed.putString("map.GBA", oldGba);
            else
                ed.remove("map.GBA");
            if (hadFollow)
                ed.putBoolean("followRoot", oldFollow);
            else
                ed.remove("followRoot");
            ed.commit();
        }
    }
}
