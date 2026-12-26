package nl.duodeck;

import android.net.Uri;
import java.util.*;

/** Fixes on the game page and the shelf that can be checked without a running activity. */
final class PaginaChecks {
    private final Checks t;
    PaginaChecks(Checks t) {
        this.t = t;
    }
    private static Addons.Offer update(String bestand) {
        return new Addons.Offer(Addons.UPDATE, "Update", bestand, "BlueRoms", "blueroms", "id", "/dl", "", 1L, false);
    }
    private static boolean staat(String aanbod, String bestand) {
        Uri boom = Uri.parse("content://com.android.externalstorage.documents/tree/primary%3AROMs");
        Addons.LocalFile f = new Addons.LocalFile("Switch", Addons.UPDATE, bestand, "Updates", 1L, 1L,
                boom, Uri.parse("content://x/d"), "d", "p");
        return Store.matchLocalAddon(update(aanbod), Collections.singletonList(f)) != null;
    }
    private static Catalog.Game spel(String naam) {
        Catalog.Game g = new Catalog.Game(Guide.title(naam), "PS1", "ConsoleROMs");
        g.edition = naam;
        return g;
    }
    void unit(android.content.Context c) {
        String tid = " [0100152000022800]";
        t.ok(staat("Spel" + tid + " (v3.0.5).nsp", "Spel" + tid + "[v1376256].nsp")
                        && !staat("Spel" + tid + " (v3.0.5).nsp", "Spel" + tid + " (v2.0.0).nsp")
                        && !staat("Spel" + tid + " [v1441792].nsp", "Spel" + tid + " [v1376256].nsp"),
                "update versions are only compared when both are of the same sort");

        t.ok(Main.nietOpStart(RomSources.IA, "", 2) && Main.nietOpStart(RomSources.IA, "", 30)
                        && !Main.nietOpStart(RomSources.IA, "zelda", 30) && !Main.nietOpStart(RomSources.IA, "", 1)
                        && !Main.nietOpStart(RomSources.ROMSFUN, "", 30),
                "only Internet Archive is left out of the unsearched page with all consoles");

        Catalog.Game zLive = new Catalog.Game("The Legend of Zelda: The Minish Cap", "GBA", "BlueRoms");
        Catalog.Game zGuide = new Catalog.Game("Legend of Zelda, The - The Minish Cap", "GBA", "No-Intro");
        zGuide.guide = true;
        t.ok(zLive.groep().equals(zGuide.groep()),
                "Catalog.Game.groep deduplicates leading vs trailing article variants for Browser.combine");

        List<String> namen = new ArrayList<>(Arrays.asList("b", "c", "a"));
        int[] gevraagd = {0};
        Main.opWaarde(namen, s -> {
            gevraagd[0]++;
            return "c".equals(s) ? 2 : 1;
        }, true, Comparator.naturalOrder());
        boolean hoog = namen.equals(Arrays.asList("c", "a", "b")) && gevraagd[0] == 3;
        Main.opWaarde(namen, s -> "c".equals(s) ? 2 : 1, false, Comparator.naturalOrder());
        t.ok(hoog && namen.equals(Arrays.asList("a", "b", "c")),
                "the shelf is sorted on values that are asked once per game");

        List<Catalog.Game> aanbod = new ArrayList<>(Arrays.asList(
                spel("Spel (Europe) (Beta)"), spel("Spel (USA) (Disc 2)"), spel("Spel (USA)")));
        aanbod.sort(Store.opUitgave("Spel", (a, b) -> 0));
        t.ok(aanbod.size() == 3 && aanbod.get(0).edition.equals("Spel (USA)")
                        && aanbod.get(1).edition.equals("Spel (Europe) (Beta)"),
                "a beta or a later disc is offered after the game itself and stays in the list");

        t.ok(Store.andereUitgave(spel("Spel (USA) (Disc 2)"), "Spel (USA) (Disc 1).chd") && !Store.andereUitgave(spel("Spel (USA) (Disc 1).chd"), "Spel (USA) (Disc 1).chd (1,2 GB)")
                        && Store.andereUitgave(spel("Spel (Europe).zip"), "Spel (USA).zip"),
                "a second disc picked by hand can still be fetched next to the first");

        t.ok(Store.bundelRegel(true, 1, "Update v3.0.5").equals("Basisspel + Update v3.0.5 achter elkaar")
                        && Store.bundelRegel(true, 2, "x").equals("Basisspel + 2 updates/DLC's direct achter elkaar")
                        && Store.bundelRegel(false, 2, "x").equals("Alle 2 ontbrekende updates & DLC's achter elkaar"),
                "one missing update is named instead of counted in the plural");

        t.ok(Store.verschoven(0, true, true, 2) == 0 && Store.verschoven(1, false, true, 1) == 2
                        && Store.verschoven(1, true, true, 2) == 3 && Store.verschoven(1, false, true, 2) == 1
                        && Store.bundelVerschoven(2, true, false) == 1 && Store.bundelVerschoven(0, true, false) == 0
                        && Store.bundelVerschoven(0, false, true) == 1 && Store.bundelVerschoven(3, true, true) == 3,
                "the cursor stays on its row when rows come or go above it");
    }
}
