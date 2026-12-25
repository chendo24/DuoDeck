package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.*;

/** Updates, DLC and duplicate copies: the app must never advise deleting an only copy. */
final class DubbelChecks {
    private final Checks t;
    DubbelChecks(Checks t) {
        this.t = t;
    }

    private static final long MB = 1_000_000L;

    /** system, then names that are a whole game or a bundle with the game in it */
    private static final String[][] BASE_NAMES = {
            {"Switch", "Animal Crossing New Horizons (v2.0.6) (Base+Update+DLC).xci", "Hollow Knight (USA) + Update + DLC.xci",
                    "Fire Emblem Warriors (USA) (All DLC included).xci", "Super Mario Party (Incl. Update 1.1.0).nsp",
                    "Luigi's Mansion 3 [Base + DLC].xci", "Mario Kart 8 Deluxe (Game + Update v3.0.5 + DLC).nsz",
                    "Stardew Valley [v131072].xci", "Hogwarts Legacy [UPD+DLC].nsp", "Hollow Knight [0100633007D48000][1.5][US][UPD+DLC].xci",
                    "DLC Quest (USA).nsp", "DLC Quest + Update.nsp", "Pokemon Sword + Expansion Pass.nsp", "Pokemon Sword (Expansion Pass Included).xci",
                    "Xenoblade Chronicles 2 + Expansion Pass (USA).xci", "Mario Kart 8 Deluxe + Booster Course Pass.nsp",
                    "Hades (v1.38290 + Update + DLC).xci", "The Witcher 3 + DLC.nsp", "Hollow Knight (Base+Update+DLC).nsz",
                    "Splatoon 3 v9.2.0.nsp", "Splatoon 3 (World) (v9.2.0) (eShop).nsp", "NSP Base + Update", "Base Game + DLC"},
            {"WiiU", "The Legend of Zelda Breath of the Wild (USA) (Game + Update + DLC).wua", "Mario Kart 8 (USA) (Update v64) (DLC v80).wua",
                    "Super Smash Bros. for Wii U [Base+Update+DLC].wua", "Breath of the Wild (v208) (DLC v80).wua",
                    "Splatoon (USA) (v272).wua", "Breath of the Wild [v208 + DLC v80].wua", "Mario Kart 8 [0005000010101D00].wua"},
            {"3DS", "Animal Crossing - New Leaf - Welcome amiibo (USA) (Update 1.5).3ds", "Fire Emblem Fates - Special Edition (USA) + DLC.3ds",
                    "Pokemon Omega Ruby (USA) [Update 1.4 + DLC].cci", "Pokemon X (USA) + DLC [Decrypted].cci", "Pokemon Sun (USA) [0004000000164800].cia"},
            {"Xbox360", "Fallout 3 - Game Add-On Pack - Broken Steel and Point Lookout (USA).iso", "Borderlands - Double Game Add-On Pack (USA).iso",
                    "Elder Scrolls V, The - Skyrim - Legendary Edition (USA) (Disc 1).iso"},
            {"PSP", "WipEout Pure (USA) (All DLC).iso", "Patapon 2 (USA) [DLC].iso", "Patapon 3 (USA) (DLC Included).iso", "LocoRoco (USA) (Undub).iso"},
            {"PS3", "Rock Band 3 (USA) (Disc 1) (Season Pass).iso", "LittleBigPlanet 2 - Extras Edition (USA).iso", "Uncharted GOTY + DLC.iso"},
            {"Vita", "Gravity Rush (All DLC).vpk"},
    };

    private static final String[][] UPDATE_NAMES = {
            {"Switch", "Mario Kart 8 Deluxe Patch v3.0.5.nsp", "Pokemon Violet Update1.2.0.nsp", "Zelda TOTK UPDATE.nsp", "Zelda TOTK [UPD 1.2.1].nsp",
                    "Zelda TOTK (Update) (1.2.1).nsp", "Zelda TOTK - Update 1.1.0.nsp", "Mario Kart 8 Deluxe (v3.0.5) (Update).nsp"},
            {"3DS", "0004000E00164800 Pokemon Sun (CTR-U-BNDE) (USA).cia", "Pokemon Sun (USA) [0004000E00164800].cia", "0004000E00164800.cia",
                    "Pokemon Sun Update 1.2 (USA).cia"},
            {"WiiU", "Mario Kart 8 [0005000E10101D00].wua", "Mario Kart 8 (Update).rpx"},
            {"Xbox360", "Halo 3 (USA) (Title Update 5).zip", "Halo 3 TU5.zip"},
    };

    private static final String[][] DLC_NAMES = {
            {"Switch", "Super Smash Bros. Ultimate - Challenger Pack 1.nsp", "Mario Kart 8 Deluxe - Season Pass.nsp", "Splatoon 3 - Expansion Pass.nsp",
                    "Update v1.2.1 + DLC", "NSP Update v1.2.1 + DLC", "All DLC pack", "Update v1.2 incl. DLC", "Super Smash Bros Ultimate - All DLC.nsp",
                    "Mario Kart 8 Deluxe - DLC.nsp", "Pokemon Sword - Isle of Armor (World) (DLC).nsp"},
            {"3DS", "0004008C000A0500 (Fire Emblem Awakening).cia"},
            {"WiiU", "Mario Kart 8 [0005000C10101D00].wua"},
    };

    private void kinds(String[][] table, String kind, String what) {
        for (String[] row : table)
            for (int i = 1; i < row.length; i++)
                t.ok(kind.equals(Addons.classify(row[0], row[i])), what + ": " + row[0] + " " + row[i]);
    }

    private static OwnedRoms.Entry e(String system, String name, long size) {
        return new OwnedRoms.Entry(system, name, "map", size);
    }

    /** A .cue/.gdi with the tracks that were collapsed under it. */
    private static OwnedRoms.Entry sheet(String system, String name, long size) {
        return new OwnedRoms.Entry(system, name, "map", size, null, null, "", "", false, 0L,
                Collections.singletonList(Uri.parse("content://x/track")));
    }

    private static List<OwnedRoms.DuplicateGroup> dups(int pref, OwnedRoms.Entry... entries) {
        return OwnedRoms.findDuplicates(Arrays.asList(entries), pref);
    }

    /** system, two or more names of different releases or parts; equal sizes */
    private static final String[][] NEVER = {
            {"PS1", "EBOOT.PBP", "EBOOT.PBP", "EBOOT.PBP"},
            {"DC", "disc.gdi", "disc.gdi"},
            {"GC", "game.iso", "game.iso", "disc2.iso"},
            {"Xbox360", "default.xex", "default.xex"},
            {"PS1", "Wipeout XL (USA) (Track 1).bin", "Wipeout XL (USA) (Track 2).bin", "Wipeout XL (USA) (Track 3).bin"},
            {"PS2", "God of War II (USA).7z", "God of War II (USA) (Bonus Disc).iso"},
            {"GC", "Prince of Persia - Warrior Within (USA).iso", "Prince of Persia - Warrior Within (USA) (Bonus Disc).rvz"},
            {"Xbox360", "Forza Motorsport 3 (USA) (Play Disc).iso", "Forza Motorsport 3 (USA) (Install Disc).iso"},
            {"PS1", "Resident Evil 2 (USA) (Disc 1 - Leon).chd", "Resident Evil 2 (USA) (Disc 2 - Claire).chd"},
            {"PS1", "Resident Evil 2 (USA) (Disc 1) (Leon).chd", "Resident Evil 2 (USA) (Disc 2) (Claire).chd"},
            {"C64", "Maniac Mansion (Disk 1 of 2 Side A).d64", "Maniac Mansion (Disk 1 of 2 Side B).d64", "Maniac Mansion (Disk 2 of 2 Side A).d64"},
            {"C64", "Game (Disk 1 Side A).d64", "Game (Disk 1 Side B).d64"},
            {"C64", "Game (Tape 1 Side A).t64", "Game (Tape 1 Side B).t64"},
            {"C64", "Game (Disk E).d64", "Game (Disk F).d64"},
            {"C64", "Pirates! (Program Disk).d64", "Pirates! (Data Disk).d64"},
            {"C64", "Game (Disc One).d64", "Game (Disc Two).d64"},
            {"C64", "Game (1 of 2).d64", "Game (2 of 2).d64"},
            {"C64", "Last Ninja (Europe) (Tape 1 of 2).t64", "Last Ninja (Europe) (Tape 2 of 2).t64"},
            {"NES", "Super Mario Bros. 2 (USA).nes", "Super Mario Bros. 2 (Japan).fds"},
            {"NES", "Super Mario Bros. 2.nes", "Super Mario Bros. 2.fds"},
            {"SNES", "Final Fantasy III (USA).sfc", "Final Fantasy III (Japan).sfc"},
            {"NES", "Tetris (USA).nes", "Tetris (USA) (Tengen) (Unl).nes"},
            {"NES", "Ms. Pac-Man (USA) (Namco).nes", "Ms. Pac-Man (USA) (Tengen).nes"},
            {"NES", "Indiana Jones and the Last Crusade (USA) (Taito).nes", "Indiana Jones and the Last Crusade (USA) (UBI Soft).nes"},
            {"PS2", "Kingdom Hearts II (USA).iso", "Kingdom Hearts II (USA) (Final Mix).iso"},
            {"GBA", "Pokemon Emerald (USA).gba", "Pokemon Emerald (USA) (Randomized).gba"},
            {"GBA", "Mother 3 (Japan).gba", "Mother 3 (Japan) (English).gba", "Mother 3 [En].gba"},
            {"SNES", "Final Fantasy IV (Japan).sfc", "Final Fantasy IV (Japan) (Retranslated).sfc"},
            {"3DS", "Pokemon Sun (USA).zip", "Pokemon Sun (USA) (v1.2).cia"},
            {"Switch", "Mario Kart 8 Deluxe.7z", "Mario Kart 8 Deluxe (v9.2.0) (eShop).nsp"},
    };

    /** system, recommended copy, size in MB, other copy, size in MB */
    private static final String[][] COPIES = {
            {"NDS", "Mario Kart DS (Europe).nds", "33", "Mario Kart DS (USA).nds", "33"},
            {"GBA", "Metroid Fusion (USA, Europe) (En,Fr,De).gba", "8", "Metroid Fusion (USA).gba", "8"},
            {"SNES", "Zelda (USA) (Rev 1).sfc", "2", "Zelda (USA).sfc", "1"},
            {"PS2", "God of War (USA).chd", "2400", "God of War (USA).iso", "4300"},
            {"GBA", "Pokemon Emerald (USA).gba", "16", "Pokemon Emerald (USA).zip", "7"},
            {"GBA", "Metroid Fusion (U).gba", "8", "Metroid Fusion (U) [b1].gba", "8"},
            {"SNES", "Chrono Trigger (U) [!].smc", "4", "Chrono Trigger (U) [o1].smc", "6"},
            {"GBA", "Metroid Fusion (U) [!].gba", "8", "Metroid Fusion (U) [b1].gba", "8"},
            {"SNES", "Chrono Trigger (U) [!].smc", "4", "Chrono Trigger (U).smc", "4"},
            {"SNES", "Chrono Trigger (U).smc", "4", "Chrono Trigger (U) [a1].smc", "4"},
            {"PS1", "Crash Bandicoot (USA).iso", "500", "Crash Bandicoot (USA) (Demo).chd", "200"},
            {"PS1", "Metal Gear Solid (USA) (Disc 1).chd", "380", "Metal Gear Solid (USA) (Disc 1).zip", "410"},
            {"Switch", "Hades (Europe).nsp", "9000", "Hades (USA).nsp", "9000"},
    };

    void unit(Context c) {
        kinds(BASE_NAMES, Addons.BASE, "a whole game or bundle stays a game");
        kinds(UPDATE_NAMES, Addons.UPDATE, "an update is recognised");
        kinds(DLC_NAMES, Addons.DLC, "DLC is recognised");
        t.ok(!OwnedRoms.isNonGameFile("Switch", "The Witcher 3 + DLC.nsp", 100 * MB) && !OwnedRoms.isNonGameFile("PSP", "Patapon 3 (USA) (DLC Included).iso", 100 * MB),
                "a bundle stays visible in the library");

        // folders only say something when the nearest one names no bundle
        t.ok(Addons.BASE.equals(Addons.classify("Switch", "Mario Kart 8 Deluxe [Base+Update+DLC]/Mario Kart 8 Deluxe.nsp"))
                        && Addons.BASE.equals(Addons.classify("Switch", "Zelda TOTK + Update + DLC/Base/Zelda TOTK.nsp"))
                        && Addons.BASE.equals(Addons.classify("Switch", "Game + DLC/Game.nsp"))
                        && Addons.BASE.equals(Addons.classify("Switch", "Super Mario Odyssey (World) (Base + Update)/Super Mario Odyssey (World).xci")),
                "a bundle folder never makes the game an add-on");
        t.ok(Addons.UPDATE.equals(Addons.classify("Switch", "Zelda TOTK/Update/Zelda.nsp"))
                        && Addons.DLC.equals(Addons.classify("Switch", "Spel_DLC_NSW-VENOM/spel.nsp"))
                        && Addons.UPDATE.equals(Addons.classify("Switch", "Zelda TOTK + Update + DLC/Update/Zelda TOTK Update v1.2.1.nsp")),
                "an Update or DLC folder still counts");

        Catalog.Game sw = new Catalog.Game("Zelda TOTK", "Switch", "BlueRoms");
        sw.blue = new BlueRoms.Offer("Zelda TOTK", "Switch", "/download/abcdefghijklmnop1234", "switch/zelda", "", "2023-05-12", "9.6", 7000 * MB);
        t.ok(offers(sw, "Zelda TOTK + Update + DLC/Base/Zelda TOTK.nsp", "Zelda TOTK + Update + DLC/Update/Zelda TOTK Update v1.2.1.nsp").size() == 1
                        && offers(sw, "Game + DLC/Game.nsp", "Game + DLC/Isle of Armor.nsp").isEmpty()
                        && offers(sw, "Super Mario Odyssey (World) (Base + Update)/Super Mario Odyssey (World).xci").isEmpty(),
                "BlueRoms never offers the base game as an add-on");
        t.ok(offers(sw, "Mario Kart 8 Deluxe - Booster Course Pass (Wave 1).nsp", "Mario Kart 8 Deluxe - Booster Course Pass (Wave 2).nsp",
                        "Mario Kart 8 Deluxe - Booster Course Pass (Wave 3).nsp").size() == 3
                        && offers(sw, "Xenoblade Chronicles 2 - Expansion Pass - DLC Pack 1.nsp", "Xenoblade Chronicles 2 - Expansion Pass - DLC Pack 2.nsp").size() == 2
                        && offers(sw, "Super Smash Bros. Ultimate - Fighters Pass - Challenger Pack 1 (World) (DLC).nsp",
                                "Super Smash Bros. Ultimate - Fighters Pass - Challenger Pack 2 (World) (DLC).nsp").size() == 2
                        && offers(sw, "Zelda TOTK - Update 1.1.0.nsp", "Zelda TOTK - Update 1.2.1.nsp").size() == 2,
                "separate DLC packs and versions stay separate offers");
        t.ok("wave2".equals(Addons.dlcPackToken("MK8 - Booster Course Pass (Wave 2).nsp")) && "dlcpack1".equals(Addons.dlcPackToken("XC2 - Expansion Pass - DLC Pack 1.nsp"))
                        && "challengerpack2".equals(Addons.dlcPackToken("SSBU - Fighters Pass Vol. 2 - Challenger Pack 2.nsp"))
                        && Addons.dlcPackToken("Pokemon Sword - Expansion Pass.nsp").isEmpty(),
                "the numbered pack identifies DLC, a bare pass name does not");
        t.ok("Update v1.2.1".equals(Addons.shortLabel(Addons.UPDATE, "Zelda TOTK - Update 1.2.1.nsp", "Zelda TOTK"))
                        && "v1.1".equals(Addons.versionToken("Game Update v1.1.nsp")) && "v1.1".equals(Addons.versionToken("Game (v1.1.0) (Update).nsp"))
                        && Addons.versionClash("v1.1", "v1.2") && !Addons.versionClash("v1.2.1", "v393216")
                        && Addons.versionClash(Addons.versionToken("a (v2.0.0).nsp"), Addons.versionToken("a (v3.0.5).nsp")),
                "versions are read without v and only compared with their own sort");

        t.ok(key("Hollow Knight").equals(Addons.altGameKeyForAddon("Switch", "Hollow Knight [DLC] Grimm Troupe.nsp"))
                        && Addons.altGameKeyForAddon("Switch", "Hollow Knight [DLC] [0100633007D49001].nsp").isEmpty()
                        && Addons.altGameKeyForAddon("Switch", "Hollow Knight [Update] (v1.5).nsp").isEmpty()
                        && Addons.altGameKeyForAddon("Switch", "[DLC] Grimm Troupe.nsp").isEmpty(),
                "a pack named after its tag still belongs to the game before it");
        t.ok(key("Pokemon Sword").equals(Addons.altGameKeyForAddon("Switch", "Pokemon Sword - Isle of Armor (World) (DLC).nsp"))
                        && key("Super Smash Bros. Ultimate").equals(Addons.gameKeyForAddon("Switch", "Super Smash Bros. Ultimate - Challenger Pack 1 (World) (DLC).nsp"))
                        && Addons.altGameKeyForAddon("Switch", "The Legend of Zelda - Breath of the Wild DLC Pack 1.nsp").isEmpty()
                        && Addons.altGameKeyForAddon("Switch", "Hades II DLC.nsp").isEmpty(),
                "Game - DLC name links to the game by its exact title only");
        Addons.ScanResult scan = new Addons.ScanResult(Collections.singletonList(new Addons.LocalFile("Switch", Addons.DLC,
                "Pokemon Sword - Isle of Armor (World) (DLC).nsp", "DLC", MB, 1L, null, null, "d1", "p")));
        t.ok(scan.forGame("Switch", "Pokemon Sword", "").size() == 1 && scan.forGame("Switch", "Pokemon", "").isEmpty(),
                "the downloaded DLC is found with its game");
        t.ok(!new Addons.LocalFile("3DS", Addons.UPDATE, "Pokemon Sun [0004000000164800].cia", "u", MB, 1L,
                        Uri.parse("content://x/t"), Uri.parse("content://x/d"), "d", "p").canDelete(),
                "a 3DS base Title ID is never deletable");

        List<String> bundle = new ArrayList<>(Arrays.asList("a/Spel [0100152000022000].nsp", "a/Spel [0100152000022800].nsp", "a/Isle of Armor.nsp"));
        Archives.dropBaseGames(bundle, s -> s, "Switch");
        List<String> alone = new ArrayList<>(Collections.singletonList("Spel [0100152000022000].nsp"));
        Archives.dropBaseGames(alone, s -> s, "Switch");
        t.ok(bundle.size() == 2 && !bundle.get(0).contains("22000]") && alone.size() == 1,
                "a bundle unpacked for DLC leaves the base game out, but never ends up empty");

        t.ok(!RomsFun.isBaseVariant("Switch", "Zelda", "NSP Update v1.2.1") && !RomsFun.isBaseVariant("Switch", "Zelda", "All DLC pack")
                        && RomsFun.isBaseVariant("Switch", "Zelda", "NSP Base + Update") && RomsFun.isBaseVariant("Switch", "Zelda", "XCI")
                        && !RomsFun.isBaseVariant("GBA", "Zelda", "Zelda (USA) (Beta)") && !RomsFun.isBaseVariant("GBA", "Zelda", "Zelda Hack")
                        && RomsFun.isBaseVariant("GBA", "Zelda (Proto)", "Zelda (Prototype)") && RomsFun.isBaseVariant("GBA", "Zelda", "Zelda (USA)"),
                "ROMSFUN never hands an add-on or trial version to the base game");

        for (String[] row : NEVER) {
            OwnedRoms.Entry[] all = new OwnedRoms.Entry[row.length - 1];
            for (int i = 1; i < row.length; i++)
                all[i - 1] = e(row[0], row[i], 500 * MB);
            for (int pref = RegionPref.AUTO; pref <= RegionPref.JAPAN; pref++)
                t.ok(dups(pref, all).isEmpty(), "never a duplicate: " + row[0] + " " + Arrays.toString(row));
        }
        for (String[] row : COPIES) {
            List<OwnedRoms.DuplicateGroup> g = dups(RegionPref.EUROPE, e(row[0], row[3], Long.parseLong(row[4]) * MB),
                    e(row[0], row[1], Long.parseLong(row[2]) * MB));
            t.ok(g.size() == 1 && g.get(0).keep.name.equals(row[1]), "duplicate, keep " + row[1] + " over " + row[3]);
        }

        t.ok(dups(RegionPref.AUTO, e("PS1", "Tekken 3 (USA).cue", 1000), e("PS1", "Tekken 3 (USA).img", 600 * MB)).isEmpty()
                        && dups(RegionPref.AUTO, e("MegaCD", "Sonic CD (USA).cue", 1000), e("MegaCD", "Sonic CD (USA).iso", 300 * MB)).isEmpty()
                        && dups(RegionPref.AUTO, e("PS1", "Tomba! (USA).cue", 1000), e("PS1", "Tomba!.bin", 600 * MB)).isEmpty()
                        && dups(RegionPref.AUTO, sheet("PS1", "Spel.cue", 600 * MB), e("PS1", "Spel.iso", 600 * MB)).isEmpty()
                        && dups(RegionPref.AUTO, e("PS1", "Spel.cue", 1000), e("PS1", "Spel.iso", 600 * MB), e("PS1", "Spel.chd", 300 * MB)).isEmpty(),
                "a sheet and its data files are never copies of each other");
        List<OwnedRoms.DuplicateGroup> chd = dups(RegionPref.AUTO, sheet("PS1", "Spel (USA).cue", 600 * MB), e("PS1", "Spel (USA).chd", 300 * MB));
        t.ok(chd.size() == 1 && chd.get(0).keep.name.endsWith(".chd"), "chd next to cue+bin is still a duplicate");

        t.ok(dups(RegionPref.AUTO, e("PS2", "Okami (USA).iso", 12 * MB), e("PS2", "Okami (USA).zip", 4200 * MB)).isEmpty()
                        && dups(RegionPref.AUTO, e("PS1", "Okami (USA).cue", 1000), e("PS1", "Okami (USA).zip", 420 * MB)).isEmpty()
                        && dups(RegionPref.AUTO, e("Switch", "Spel.xci", 8000 * MB), e("Switch", "Spel.nsp", 200 * MB)).isEmpty()
                        && dups(RegionPref.AUTO, e("3DS", "Spel.3ds", 40 * MB), e("3DS", "Spel.zip", 3200 * MB)).isEmpty(),
                "no advice when the sizes show the recommended copy may be incomplete");

        for (String dir : new String[] {"Updates & DLC", "DLC & Updates", "Updates and DLC", "Update and DLC", "DLC and Updates"})
            t.ok(OwnedRoms.isNonGameDir(dir), "not a game folder: " + dir);

        SharedPreferences sp = c.getSharedPreferences("dubbel_test", Context.MODE_PRIVATE);
        String tree = "content://com.android.externalstorage.documents/tree/primary%3A";
        sp.edit().clear().putString("map.Switch", tree + "Spellen%2FSwitch").commit();
        boolean parent = false, beside = true;
        try {
            Addons.validateCustomFolder(sp, "Switch", Uri.parse(tree + "Spellen"));
        } catch (Exception expected) {
            parent = true;
        }
        try {
            Addons.validateCustomFolder(sp, "Switch", Uri.parse(tree + "Updates"));
        } catch (Exception unexpected) {
            beside = false;
        }
        sp.edit().clear().commit();
        t.ok(parent && beside, "a folder above a game folder cannot be the Update and DLC folder");
    }

    private static List<Addons.Offer> offers(Catalog.Game game, String... files) {
        BlueRoms.Details d = new BlueRoms.Details("Adventure", "Nintendo", "Nintendo", "9.7", "2023-05-12", "/download/abcdefghijklmnop1234",
                "World", "X", "EN", "", "Eden", 1000 * MB, Arrays.asList(files), Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        return Addons.fromBlueRoms(game, d);
    }

    private static String key(String title) {
        return OwnedRoms.key("Switch", title);
    }
}
