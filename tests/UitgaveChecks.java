package nl.duodeck;

import java.util.*;

/** Another source may only stand in for the release that was asked for. */
final class UitgaveChecks {
    private final Checks t;
    UitgaveChecks(Checks t) {
        this.t = t;
    }
    private static Catalog.Game spel(String naam, String systeem) {
        Catalog.Game g = new Catalog.Game(Guide.title(naam), systeem, "ConsoleROMs");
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

        // Unified hack/mod/translation tokens across Uitgave & LaunchBoxMeta
        t.ok(!Uitgave.past("Spel (USA)", "Spel (USA) (Undub)")
                        && !Uitgave.past("Spel (USA)", "Spel (USA) (Redux)")
                        && !Uitgave.past("Spel (USA)", "Spel (USA) (FastROM)")
                        && !Uitgave.past("Spel (USA)", "Spel (USA) (60fps)")
                        && !Uitgave.past("Spel (USA)", "Spel (USA) (Widescreen)")
                        && !Uitgave.past("Spel (USA)", "Spel (USA) [h1]")
                        && !Uitgave.past("Spel (USA)", "Spel (USA) [T+Eng]")
                        && Uitgave.past("Spel (USA) [T+Eng]", "Spel (USA) (Translated)")
                        && Uitgave.past("Jurassic Park: T-Rex (USA)", "Jurassic Park: T-Rex (USA)")
                        && LaunchBoxMeta.HACK_OR_EXTRA.matcher("Final Fantasy VI (Undub)").find()
                        && LaunchBoxMeta.HACK_OR_EXTRA.matcher("Super Mario World [h1]").find(),
                "unified mod/undub/redux/GoodTools tags never substitute for a retail release");

        // Expanded RegionPref vocabulary & Asia vs PAL/Europe vs NTSC/USA separation
        t.ok(RegionPref.isEurope("(United Kingdom)") && RegionPref.isEurope("(Sweden)")
                        && RegionPref.isEurope("(Scandinavia)") && RegionPref.isEurope("(Australia)")
                        && RegionPref.isEurope("(F)") && RegionPref.isEurope("(G)") && RegionPref.isEurope("(A)")
                        && !RegionPref.isEurope("(USA) [f]") && !RegionPref.isEurope("(USA) [a]")
                        && RegionPref.isUsa("(Canada)")
                        && RegionPref.isAsia("(Korea)") && RegionPref.isAsia("(China)")
                        && RegionPref.isAsia("(Taiwan)") && RegionPref.isAsia("(Asia)")
                        && RegionPref.isAsia("(K)") && RegionPref.isAsia("(C)")
                        && !RegionPref.isAsia("(USA) [c]") && !RegionPref.isAsia("(USA) (En,Zh-CN,Zh-TW)"),
                "RegionPref recognizes extended PAL/Canada/Asia/single-letter tags without dump or language false hits");
        t.ok(!Uitgave.vreemd("Spel (United Kingdom)", RegionPref.EUROPE)
                        && !Uitgave.vreemd("Spel (Sweden)", RegionPref.AUTO)
                        && !Uitgave.vreemd("Spel (Australia)", RegionPref.EUROPE)
                        && Uitgave.vreemd("Spel (United Kingdom)", RegionPref.USA)
                        && !Uitgave.vreemd("Spel (Canada)", RegionPref.USA)
                        && Uitgave.vreemd("Spel (Canada)", RegionPref.EUROPE)
                        && Uitgave.vreemd("Spel (Korea)", RegionPref.AUTO)
                        && Uitgave.vreemd("Spel (China)", RegionPref.USA)
                        && Uitgave.vreemd("Spel (Taiwan)", RegionPref.EUROPE)
                        && Uitgave.vreemd("Spel (Asia)", RegionPref.JAPAN)
                        && !Uitgave.vreemd("Spel (USA) (En,Zh-CN)", RegionPref.USA),
                "Uitgave.vreemd cleanly flags Asian-only releases and honors extended PAL/Canada tags");

        // Source-neutral Addons.Provider SPI & cross-provider offer matching
        t.ok(Addons.providerFor(BlueRoms.TYPE) != null && Addons.providerFor(RomSources.ROMSFUN) != null,
                "built-in BlueRoms and ROMSFUN addon providers register automatically");
        final String testType = "testaddonsrc";
        Addons.Provider custom = new Addons.Provider() {
            @Override public String sourceType() { return testType; }
            @Override public boolean needsNetwork() { return false; }
            @Override public boolean supports(Catalog.Game game) {
                return game != null && "Switch".equals(game.system) && game.offer != null && testType.equals(game.offer.type);
            }
            @Override public List<Addons.Offer> list(Net net, Catalog.Game game) {
                return Collections.singletonList(new Addons.Offer(Addons.UPDATE, "Update v2.0",
                        "Zelda [0100F2C0115B6800][v2.0].nsp", "TestMirror", "romsource",
                        testType, "zelda", "https://mirror.example/zelda-upd.nsp", 1234L, true));
            }
            @Override public String resolve(Net net, Addons.Offer offer, Catalog.Game game,
                    java.util.concurrent.atomic.AtomicBoolean cancelFlag, Files.Progress progress) {
                return offer.variantUrl;
            }
        };
        try {
            Addons.registerProvider(custom);
            Catalog.Game sw = new RomSources.Offer(testType, "Zelda", "Switch", "zelda",
                    "https://mirror.example/zelda.nsp", 0L, "zelda.nsp", "", "USA", "", "", "", "", "").game();
            List<Addons.Offer> collected = Addons.collectLocal(Collections.singletonList(sw));
            String resolved = collected.isEmpty() ? "" : Addons.resolveOffer(null, collected.get(0), sw, null, null);
            DownloadQueue.Entry qe = collected.isEmpty() ? null
                    : DownloadQueue.Entry.forAddon(sw, collected.get(0), DownloadMethod.DIRECT);
            Addons.Offer fromQ = Addons.Offer.fromQueueEntry(qe);
            Addons.Offer peerSame = new Addons.Offer(Addons.UPDATE, "Update v2.0",
                    "Zelda [0100F2C0115B6800][v2.0.0].nsp", BlueRoms.NAME, "blueroms", "switch/zelda", "/download/x", "", 0L, false);
            Addons.Offer peerDiffVer = new Addons.Offer(Addons.UPDATE, "Update v1.1",
                    "Zelda [0100F2C0115B6800][v1.1].nsp", BlueRoms.NAME, "blueroms", "switch/zelda", "/download/y", "", 0L, false);
            t.ok(collected.size() == 1
                            && "https://mirror.example/zelda-upd.nsp".equals(resolved)
                            && fromQ != null && Addons.providerForOffer(fromQ) == custom
                            && Addons.matchesOffer(collected.get(0), peerSame)
                            && !Addons.matchesOffer(collected.get(0), peerDiffVer),
                    "custom Addons.Provider plugs into collectLocal/resolveOffer/fromQueueEntry and matchesOffer guards versions");
        } catch (Exception ex) {
            t.ok(false, "custom Addons.Provider threw: " + ex);
        } finally {
            Addons.unregisterProvider(testType);
        }
    }
}
