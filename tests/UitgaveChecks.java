package nl.duodeck;

import java.util.*;

/** Another source may only stand in for the release that was asked for. */
final class UitgaveChecks {
    private final Checks t;
    UitgaveChecks(Checks t) {
        this.t = t;
    }
    private static Catalog.Game spel(String naam, String systeem) {
        Catalog.Game g = new Catalog.Game(Guide.title(naam), systeem, "Edge Emulation");
        g.edition = naam;
        return g;
    }
    private static String beste(String gevraagd, int voorkeur, String... namen) {
        List<Catalog.Game> l = new ArrayList<>();
        for (String n : namen)
            l.add(spel(n, "PS1"));
        Catalog.Game g = Uitgave.beste(l, gevraagd, voorkeur);
        return g == null ? "" : g.edition;
    }
    void unit() {
        t.ok(Uitgave.disc("Spel (USA) (Disc 2)") == 2 && Uitgave.disc("Spel (Disk 1 Side B)") == 1 && Uitgave.disc("Spel (Side B)") == 2 && Uitgave.disc("Spel (Disc Two)") == 2
                        && Uitgave.disc("spel_disc_3.zip".replace('_', ' ')) == 3 && Uitgave.disc("Dark Side 2 (USA)") == 0 && Uitgave.disc("Spel (CD32)") == 0
                        && Uitgave.disc("Spel [NTSC-U] [Disc2of3] [SCUS-94164]") == 2 && Uitgave.disc("Spel (Disc 1 of 2)") == 1,
                "the disc is read from the name");
        t.ok(!Uitgave.past("Spel (USA) (Disc 2)", "Spel (USA) (Disc 1)") && !Uitgave.past("Spel (USA) (Disc 2)", "Spel (USA)") && !Uitgave.past("Spel (USA)", "Spel (USA) (Disc 2)")
                        && Uitgave.past("Spel (USA)", "Spel (USA) (Disc 1)") && Uitgave.past("Spel (USA) (Disc 1)", "Spel (USA)"),
                "never another disc than the one that was asked for");
        t.ok(!Uitgave.past("Spel (USA)", "Spel (USA) (Beta)") && !Uitgave.past("Spel", "Spel (Kaizo Hack)") && !Uitgave.past("Spel (USA) (Beta)", "Spel (USA)")
                        && Uitgave.past("Spel (Prototype)", "Spel (Proto)") && Uitgave.past(".hack Infection (USA)", ".hack Infection") && !Uitgave.past("Spel", "Spel (Bonus Disc)"),
                "never a trial version or a hack, unless that was the one");
        t.ok(beste("Spel (USA)", RegionPref.EUROPE, "Spel (Europe) (Beta)", "Spel (USA)").equals("Spel (USA)")
                        && beste("Spel", RegionPref.AUTO, "Spel (Europe) (Demo)", "Spel (Japan)").equals("Spel (Japan)")
                        && beste("Spel", RegionPref.AUTO, "Spel (Europe) (Demo)").isEmpty(),
                "a trial version from the right region does not win from the game");
        t.ok(beste("Spel (USA)", RegionPref.USA, "Spel (Europe)", "Spel (USA)").equals("Spel (USA)") && beste("Spel (USA) (Rev 1)", RegionPref.USA, "Spel (USA)", "Spel (USA) (Rev 1)").equals("Spel (USA) (Rev 1)"),
                "the preferred region first, and then the same revision");
        t.ok(beste("Spel", RegionPref.AUTO, "Spel (Shinra Archaeology Cut)", "Spel").equals("Spel") && beste("Spel", RegionPref.USA, "Spel (USA) (LodgeNet)", "Spel (USA) (En,Fr,De)").equals("Spel (USA) (En,Fr,De)")
                        && beste("Spel (Shindou Edition)", RegionPref.JAPAN, "Spel (Japan) (Shindou Edition)").equals("Spel (Japan) (Shindou Edition)")
                        && beste("Spel", RegionPref.USA, "Spel (Europe)", "Spel (USA) (LodgeNet)").equals("Spel (USA) (LodgeNet)"),
                "the plain game before a special release of the same region");
        t.ok(Uitgave.vreemd("Spel (Japan)", RegionPref.AUTO) && !Uitgave.vreemd("Spel (USA)", RegionPref.AUTO) && Uitgave.vreemd("Spel (USA)", RegionPref.EUROPE) && !Uitgave.vreemd("Spel (USA, Europe)", RegionPref.EUROPE)
                        && !Uitgave.vreemd("Spel (World)", RegionPref.JAPAN) && !Uitgave.vreemd("Spel.chd", RegionPref.EUROPE),
                "a name without a region is never held against a source");
        t.ok(Uitgave.regio(spel("Spel (USA)", "PS1")) == RegionPref.USA && Uitgave.regio(spel("Spel (Europe) (En,Fr)", "PS1")) == RegionPref.EUROPE && Uitgave.regio(spel("Spel (USA, Europe)", "PS1")) == RegionPref.AUTO
                        && Uitgave.regio(spel("Spel", "PS1")) == RegionPref.AUTO, "a release picked by hand brings its own region");
        Catalog.Game g = spel("Spel (USA)", "PS1");
        DownloadQueue.Entry e = DownloadQueue.Entry.fromGame(g, "Spel", "PS1", "PS1 spel", DownloadMethod.AUTO, true, "");
        g.gekozen = true;
        DownloadQueue.Entry h = DownloadQueue.Entry.fromGame(g, "Spel", "PS1", "PS1 spel", DownloadMethod.AUTO, true, "");
        try {
            t.ok(e.regio == RegionPref.AUTO && h.regio == RegionPref.USA && DownloadQueue.Entry.fromJson(h.withPaused(true, 5).toJson()).regio == RegionPref.USA, "the queue remembers which region was picked by hand");
        } catch (org.json.JSONException x) {
            t.ok(false, "the queue remembers which region was picked by hand");
        }
    }
}
