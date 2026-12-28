package nl.duodeck;

import java.util.*;

/** Reviewed metadata items, in preference order. Parts are additive, never a lottery of mirrors. */
final class ArchiveSets {
    static final Map<String, List<String>> SYSTEMS = new LinkedHashMap<>();
    static final Set<String> ITEMS = new LinkedHashSet<>();
    static final Set<String> SHARED = new HashSet<>();
    private static void add(String system, String... ids) {
        SYSTEMS.computeIfAbsent(system, unused -> new ArrayList<>()).addAll(Arrays.asList(ids));
        for (String id : ids)
            if (!ITEMS.add(id))
                SHARED.add(id);
    }
    static {
        add("NES", "No-Intro_NES", "ef_nintendo_entertainment_-system_-no-intro_2024-04-23");
        add("SNES", "nointro-snes", "No-Intro_Super_Nintendo_SNES");
        add("N64", "No-Intro_N64_Collection", "ef_nintendo_64_no-intro_2024-02-10");
        add("DS", "No-Intro_DS_Collection", "No-Intro_DS_Collection_Part_2", "No-Intro_DS_Collection_Part_3");
        add("GBA", "ef_gba_no-intro_2024-02-21", "No-Intro_GBA");
        add("VB", "NoIntroNintendo", "ni-n-vb");
        add("GB", "No-Intro_GB", "ef_Nintendo_Gameboy_No-Intro_2024-04-23");
        add("GBC", "No-Intro_GBC", "ef_GBC_No-Intro");
        add("MD", "nointro.md", "mega-drive-no-intro-romset-2026-01-09");
        add("GG", "nointro.gg", "game-gear-no-intro-romset-2025-07-29");
        add("SMS", "nointro.ms-mkiii", "master-system-no-intro-romset-2025-06-06");
        add("PCE", "nointro.tg-16", "ef_pce_No-Intro_2024");
        add("SuperGrafx", "nointro.sg");
        add("32X", "nointro.32x");
        add("A2600", "nointro.atari-2600", "atari-2600-no-intro-romset-2026-05-29");
        add("A7800", "nointro.atari-7800", "No-Intro_AA7800-B");
        add("WS", "nointro.ws", "ef_bandai_wonderswan_no-intro_2024-04-08");
        add("WSC", "nointro.wsc");
        add("C64", "nointro.c64", "No-Intro_CC64-T");
        add("Amiga", "nointro.ca");
        add("A5200", "No-Intro_AA5200");
        add("Archimedes", "No-Intro_AA");
        add("BBCMicro", "Acorn-BBC-Micro-1", "Acorn-BBC-Micro-2", "Acorn-BBC-Micro-3", "Acorn-BBC-Micro-4");
        add("A800", "No-Intro_A8-BF");
        add("Jaguar", "No-Intro_AAJ-J");
        add("Lynx", "No-Intro_AAL-LYX");
        add("AtariST", "No-Intro_AAS");
        add("PV1000", "No-Intro_C-PV-1000");
        add("VIC20", "No-Intro_C-VIC-20");
        add("Coleco", "No-Intro_CC");
        add("Plus4", "No-Intro_CP4");
        add("SCV", "No-Intro_E-SCV");
        add("Arcadia", "No-Intro_EA-2001");
        add("ChannelF", "No-Intro_F-CF");
        add("SuperACan", "No-Intro_F-SA");
        add("FDS", "No-Intro_FDS");
        add("Vectrex", "No-Intro_GCE-V");
        add("GameMaster", "No-Intro_H-GM");
        add("Intellivision", "No-Intro_M-I");
        add("MSX", "No-Intro_M-MSX");
        add("MSX2", "No-Intro_M-MSX2");
        add("Odyssey2", "No-Intro_M-O2");
        add("PokeMini", "pokemon-mini-myrient");
        add("GameCom", "Tiger-Electronics-Game.com");
        add("VSmile", "vtech-v.smile-no-intro-rom-collection");
        add("Satellaview", "ni-n-sat");
        add("SG1000", "ni-se-sg1000");
        add("NGP", "ef_snk_neogeo_Pocket_neogeo_pocket_color_no-intro_2024");
        add("NGPC", "ef_snk_neogeo_Pocket_neogeo_pocket_color_no-intro_2024");
        add("Sufami", "ni-n-st");
        add("Videopac", "trans-american-rally-europe");
        add("ZX", "foust_202610");
        add("CPC", "games-summer-edition-e-the-disk-1-b", "Amstrad-CPC-1", "Amstrad-CPC-2", "Amstrad-CPC-3");
        add("PC98", "no-intro-nec-pc-98");
        add("X68000", "X68K_Arquivista");
        add("PCFX", "efnec_pcfx_and_fxga_chd");
        add("FBNeo", "cylums-final-burn-neo-rom-collection");
        add("Atomiswave", "kofxi_202009", "sega-naomi-naomi2");
        add("CD32", "20260417_20260417_0853");
        add("CDTV", "xenon-2-megablast-europe-en-fr-de-it");
        add("Naomi", "sega-naomi-naomi2");
        add("Naomi2", "naomi-2");
        add("CreatiVision", "crvision-rom-pack-batocera-202609");
        add("CDi", "cd-i-no-dvc-games");
        add("PCECD", "PCECD_Arquivista");
        add("NeoCD", "neocd_lr_bkp");
        add("FMTowns", "FMT-1G1R-MattB258");
        add("Model2", "model2_202609");
        add("Model3", "model-3-romset-2020");
        SYSTEMS.replaceAll((code, ids) -> Collections.unmodifiableList(ids));
    }

    // Two original catalogue items are categorised differently by their uploaders.
    // Their members still have to pass all public-item, origin, system and format checks.
    static boolean validType(String id, String type) {
        return "software".equals(type) || "nointro-snes".equals(id) && "data".equals(type)
                || "NoIntroNintendo".equals(id) && "texts".equals(type);
    }

    /** An item can cover more than one system. An ambiguous member must never inherit the selected console. */
    static boolean accepts(String system, String item, String path) {
        String ext = Systems.ext(path);
        if (!SYSTEMS.getOrDefault(system, Collections.emptyList()).contains(item))
            return false;
        if ("CDi".equals(system))
            return ext.equals("zip") && path.matches("[1-5]\\. [^/]+/.+");
        if ("FMTowns".equals(system))
            return ext.equals("chd") && path.indexOf('/') < 0;
        if ("NeoCD".equals(system))
            return ext.equals("zip") && path.startsWith("neocdiso/");
        if ("Model2".equals(system) || "Model3".equals(system))
            return path.matches("[a-zA-Z0-9_-]+\\.zip") && !ARCADE_SUPPORT.contains(path.toLowerCase(Locale.ROOT));
        if ("PCECD".equals(system))
            return (ext.equals("zip") || ext.equals("7z")) && path.indexOf('/') < 0;
        if ("sega-naomi-naomi2".equals(item)) {
            String prefix = "Naomi".equals(system) ? "Sega Naomi/" : "Sammy Atomiswave/";
            return ext.equals("zip") && path.startsWith(prefix) && path.lastIndexOf('/') == prefix.length() - 1
                    && !ARCADE_SUPPORT.contains(InternetArchive.leaf(path).toLowerCase(Locale.ROOT));
        }
        if ("naomi-2".equals(item))
            return ext.equals("zip") && path.indexOf('/') < 0 && !ARCADE_SUPPORT.contains(path.toLowerCase(Locale.ROOT));
        if (item.startsWith("ef_snk_neogeo_Pocket_"))
            return ext.equals("zip") && ("NGP".equals(system)
                    ? path.startsWith("SNK - NeoGeo Pocket (No-Intro ")
                    : "NGPC".equals(system) && path.startsWith("SNK - NeoGeo Pocket Color (No-Intro "));
        if ("PC98".equals(system))
            return ext.equals("zip") && path.startsWith("NEC - PC-98/");
        if ("FBNeo".equals(system) || "Atomiswave".equals(system))
            return ext.equals("zip") && !ARCADE_SUPPORT.contains(InternetArchive.leaf(path).toLowerCase(Locale.ROOT));
        if ("CD32".equals(system) || "PCFX".equals(system) || "ZX".equals(system))
            return !ext.equals("zip") && !ext.equals("7z") && Systems.fits(system, path);
        if ("X68000".equals(system) && ext.equals("dim"))
            return true;
        return ext.equals("zip") || ext.equals("7z");
    }

    /** Reject maintenance files, aggregate archives and flagged bad dumps even if they have a game extension. */
    static boolean supportFile(String stem) {
        return stem.contains("[bios]") || stem.startsWith("bios ") || stem.contains(" bios)")
                || stem.endsWith("bios") || stem.contains("(bios)") || stem.contains("[firmware]")
                || stem.startsWith("firmware ") || stem.contains("firm update") || stem.contains("(firmware)")
                || stem.contains("(bios ") || stem.contains(" bios ") || stem.contains("bios set")
                || stem.contains("keygen") || stem.contains("cracked by") || stem.contains("fixes and cracks") || stem.contains("[bad dump]") || stem.contains("[b]")
                || stem.contains("(trainer)") || stem.startsWith("kickstart ") || stem.startsWith("kick400")
                || stem.endsWith(".zip") || stem.endsWith(".7z") || stem.contains("full romset")
                || stem.contains("complete romset") || stem.endsWith("_archive") || stem.equals("bios");
    }
    private static final Set<String> ARCADE_SUPPORT = new HashSet<>(Arrays.asList(
            "neogeo.zip", "qsound.zip", "qsound_hle.zip", "awbios.zip", "pgm.zip", "skns.zip", "neocdz.zip",
            "naomi.zip", "naomi2.zip", "decocass.zip", "f355bios.zip", "hod2bios.zip", "taitofx1.zip", "stvbios.zip",
            "ym2608.zip", "namcoc75.zip", "namco50.zip", "namco51.zip", "namco52.zip", "namco53.zip", "namco54.zip"));
}
