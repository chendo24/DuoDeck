package nl.duodeck;

import android.content.Context;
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
        byte[] bytes = "<html></html>".getBytes(StandardCharsets.UTF_8);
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
        t.ok(RomSources.shortInfo(RomSources.ROMSFUN).startsWith("Primair")
                        && RomSources.shortInfo(RomSources.ROMSFUN).endsWith("ZIP")
                        && RomSources.shortInfo(RomSources.IA).startsWith("Reserve")
                        && RomSources.shortInfo(RomSources.IA).endsWith("ZIP of 7Z"),
                "source texts are Dutch and name the right archive");
    }
}
