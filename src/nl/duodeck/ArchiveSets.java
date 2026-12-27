package nl.duodeck;

import java.util.*;

/** Reviewed metadata items, in preference order. Parts are additive, never a lottery of mirrors. */
final class ArchiveSets {
    static final Map<String, List<String>> SYSTEMS = new LinkedHashMap<>();
    static final Set<String> ITEMS = new LinkedHashSet<>();
    static final Set<String> SHARED = new HashSet<>();
    private static final Map<String, String> TITLES = new HashMap<>();
    private static final Map<String, List<String>> MEMBERS = new HashMap<>();
    private static void add(String system, String... ids) {
        SYSTEMS.computeIfAbsent(system, unused -> new ArrayList<>()).addAll(Arrays.asList(ids));
        for (String id : ids)
            if (!ITEMS.add(id))
                SHARED.add(id);
    }
    private static void single(String system, String id, String title, String... members) {
        add(system, id);
        TITLES.put(id, title);
        MEMBERS.put(id, Arrays.asList(members));
    }
    static String title(String id, String raw) {
        if (raw != null && id.equals("my-ps2-demo-collection"))
            return "PlayStation 2 Demo Disc " + raw.replace('_', ' ');
        if (raw != null && id.equals("OpenBOR-Packs"))
            return raw.replace('_', ' ');
        return TITLES.getOrDefault(id, raw);
    }
    /** A curated individual upload contains exactly this title. Don't fetch it for unrelated searches. */
    static boolean relevant(String id, String[] words) {
        String title = TITLES.get(id);
        return words.length == 0 || title == null || Catalog.matchesWords(Catalog.searchText(title), words);
    }
    static {
        add("NES", "No-Intro_NES", "ef_nintendo_entertainment_-system_-no-intro_2024-04-23", "nes-romhacking.net-homebrew");
        add("SNES", "nointro-snes", "No-Intro_Super_Nintendo_SNES");
        add("N64", "No-Intro_N64_Collection", "ef_nintendo_64_no-intro_2024-02-10");
        add("DS", "No-Intro_DS_Collection", "No-Intro_DS_Collection_Part_2", "No-Intro_DS_Collection_Part_3", "ds-kiosk-demos-usa-europe-japan");
        add("GBA", "ef_gba_no-intro_2024-02-21", "inheritors-of-the-oubliette", "No-Intro_GBA", "retrocollection-1g1r-nintendo-gba-other");
        add("VB", "NoIntroNintendo", "ni-n-vb");
        add("GB", "No-Intro_GB", "public-domain-game-boy-color-games", "ef_Nintendo_Gameboy_No-Intro_2024-04-23");
        add("GBC", "No-Intro_GBC", "public-domain-game-boy-color-games", "ef_GBC_No-Intro");
        add("MD", "nointro.md", "mega-drive-no-intro-romset-2026-01-09");
        add("GG", "nointro.gg", "game-gear-no-intro-romset-2025-07-29", "deeaporama-sms-1.0");
        add("SMS", "nointro.ms-mkiii", "master-system-no-intro-romset-2025-06-06", "deeaporama-sms-1.0");
        add("PCE", "nointro.tg-16", "ef_pce_No-Intro_2024");
        add("SuperGrafx", "nointro.sg");
        add("32X", "nointro.32x");
        add("A2600", "nointro.atari-2600", "No-Intro_AA2600-A", "atari-2600-no-intro-romset-2026-05-29");
        add("A7800", "nointro.atari-7800", "No-Intro_AA7800-A78-A", "No-Intro_AA7800-B");
        add("WS", "nointro.ws", "ef_bandai_wonderswan_no-intro_2024-04-08");
        add("WSC", "nointro.wsc", "No-Intro_BWC-A");
        add("C64", "nointro.c64", "No-Intro_CC64-T", "No-Intro_CC64-A");
        add("Amiga", "nointro.ca", "commodore-amiga-games-public-domain-adf");
        add("Archimedes", "No-Intro_AA", "20240825_20240825_0053");
        add("A5200", "No-Intro_AA5200", "atari_5200_rom_homebrew");
        add("A800", "No-Intro_A8-BF");
        add("Jaguar", "No-Intro_AAJ-J", "No-Intro_AAJ-J-A");
        add("Lynx", "No-Intro_AAL-LYX", "No-Intro_AAL-L-A");
        add("AtariST", "No-Intro_AAS");
        add("Arduboy", "arduboy-no-intro-romset-2023-05-28");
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
        add("Intellivision", "No-Intro_M-I", "No-Intro_M-I-A");
        add("MSX", "No-Intro_M-MSX", "No-Intro_M-MSX-A");
        add("MSX2", "No-Intro_M-MSX2", "No-Intro_M-MSX-AF");
        add("Odyssey2", "No-Intro_M-O2");
        add("PokeMini", "pokemon-mini-myrient");
        add("GameCom", "Tiger-Electronics-Game.com");
        add("VSmile", "vtech-v.smile-no-intro-rom-collection");
        add("Satellaview", "ni-n-sat");
        add("SG1000", "ni-se-sg1000", "SG-1000brewgames", "deeaporama-sms-1.0");
        add("NGP", "ef_snk_neogeo_Pocket_neogeo_pocket_color_no-intro_2024");
        add("NGPC", "ef_snk_neogeo_Pocket_neogeo_pocket_color_no-intro_2024");
        add("DC", "dc_homebrew_games", "noaen-tosec-iso-sega-dreamcast-homebrew", "sega-dreamcast-demos-a-few");
        add("3DO", "3dohomebrews");
        add("Wii", "WiiHB2", "wiihomebrewgamevol1");
        add("JaguarCD", "ants-usa-unl");
        add("Sufami", "ni-n-st");
        add("Videopac", "trans-american-rally-europe");
        add("ZX", "foust_202610");
        add("CPC", "games-summer-edition-e-the-disk-1-b", "Amstrad-CPC-1", "Amstrad-CPC-2", "Amstrad-CPC-3");
        add("BBCMicro", "Acorn-BBC-Micro-1", "Acorn-BBC-Micro-2", "Acorn-BBC-Micro-3", "Acorn-BBC-Micro-4");
        add("PC98", "no-intro-nec-pc-98");
        add("X68000", "X68K_Arquivista");
        add("PCFX", "efnec_pcfx_and_fxga_chd");
        add("FBNeo", "cylums-final-burn-neo-rom-collection");
        add("Atomiswave", "kofxi_202009", "sega-naomi-naomi2");
        add("CD32", "20260417_20260417_0853");
        add("CDTV", "xenon-2-megablast-europe-en-fr-de-it");
        add("Naomi", "sega-naomi-naomi2");
        add("Naomi2", "naomi-2");
        add("N64DD", "64dd-betas-protos-and-demos");
        add("CreatiVision", "crvision-rom-pack-batocera-202609");
        add("MegaCD", "samurai-shodown-europe-demo");
        add("Saturn", "sega-saturn-demos-a-few");
        add("GC", "gamecube-kiosk-demos-interactive-multi-game-demo-discs-rvz-format");
        add("PSP", "random-psp-homebrew");

        add("PS1", "official-us-playstation-magazine-ps1-demo-collection");
        add("PS2", "my-ps2-demo-collection");
        add("CDi", "cd-i-no-dvc-games");
        add("PCECD", "PCECD_Arquivista");
        add("NeoCD", "neocd_lr_bkp");
        add("OpenBOR", "Openborgamepaks", "OpenBOR-Packs");
        add("FMTowns", "FMT-1G1R-MattB258");
        add("Model2", "model2_202609");
        add("Model3", "model-3-romset-2020");

        // Individual releases. Never advertise unrelated attachments (source, desktop builds, patches).
        single("Supervision", "aerial_svision", "Aerial", "aerial.bin");
        single("Supervision", "antiair_svision", "AntiAir", "antiair.bin");
        single("Supervision", "ascend_svision", "Ascend", "ascend.bin");
        single("Supervision", "cracky_svision", "Cracky", "cracky.bin");
        single("Supervision", "hopman_svision", "Hopman", "hopman.bin");
        single("Supervision", "osotos_svision", "Osotos", "osotos.bin");
        single("Supervision", "uchotos_svision", "Uchotos", "uchotos.bin");
        single("Vita", "hebdomad-seven-vigils-playstation-vita", "Hebdomad - Seven Vigils (v1.1.0)", "hebdomad v1.1.0.vpk");
        single("Vita", "bloxicon-ps-vita", "Bloxicon (v1.2)", "Bloxicon v1.2.vpk");
        single("Vita", "psvitaalive-contract-demon-vita", "Contract Demon", "contract-demon-vita.vpk");
        single("Vita", "psvitaalive-demons-down", "Demons Down", "demons-down.vpk");
        single("3DS", "po-pip.-3dsx", "PoPip", "PoPip.3dsx");
        single("NES", "NES-Bootee", "Bootèe", "mojon-twins--bootee.nes");
        single("NES", "NES-Cheman", "Cheman", "mojon-twins--cheman.nes");
        single("NES", "NES-Cadaverion", "Cadàveriön", "mojon-twins--cadaverion.nes");
        single("NES", "NES-CherilPerilsClassic", "Cheril Perils Classic", "mojon-twins--cheril-perils-classic.nes");
        single("NES", "NES-CherilWriter", "Cheril the Writer", "mojon-twins--cheril-the-writer.zip");
        single("NES", "NES-EspitenenHerrPimponen", "Espitenen und Herr Pimponen", "mojon-twins--espitenen-und-herr-pimponen.zip");
        single("NES", "NES-JetPaco", "Jet-Paco, Hyper Special Space Agent!", "mojon-twins--jet-paco.zip");
        single("NES", "NES-JourneyCenterAlien", "Journey to the Center of the Alien", "mojon-twins--journey-gnrom-EN.nes", "mojon-twins--journey-gnrom-ES.nes");
        single("NES", "NES-LalaTheMagical", "Lala the Magical", "mojon-twins--lala-the-magical-(gnrom).nes");
        single("NES", "NES-SgtHelmetTrainingDay", "Sgt. Helmet Training Day", "mojon-twins--sgt.helmet-training-day--NES.zip");
        single("NES", "NES-SirAbabolRemasteredEdition", "Sir Ababol Remastered Edition", "mojon-twins--sir-ababol-remaster.nes");
        single("NES", "NES-WoXiangNiao", "Wo Xiang Niao Niao (v1.3e)", "mojon-twins--wo-xiang-niao-niao--v1.3e.nes");
        single("NES", "NES-Yun", "Yun", "mojon-twins--yun.nes");
        single("MSX", "MSX-Destroyer", "Destroyer", "DESTROYER.rom");
        single("MSX", "MSX-Jinj2", "Jinj 2 - Belmonte's Revenge", "jinj2.rom");
        single("MSX", "MSX-Gommy", "Gommy - Defensor Medieval", "RW005-Gommy-Medieval-Defender-CE-MSX.zip", "gommy_msx_msxdev.zip");
        single("MSX", "MSX-Genesis", "Genesis - Dawn of a New Day", "genesis_msx.zip");
        single("MSX", "MSX-Teodoro", "Teodoro no sabe volar", "TeodoroNSV_msx.zip");
        single("MSX2", "MSX-SwordOfIanna", "The Sword of Ianna (v1.2)", "ianna-msx2-1_2.zip", "ianna-msx2-1_2_french.zip");
        single("MSX2", "MSX-LosAmoresDeBrunilda", "Los Amores de Brunilda (v1.01)", "RWBrunildaMSX2_v1_01.zip");
        single("NGP", "aerial_ngp", "Aerial", "aerial.ngp");
        single("NGP", "antiair_ngp", "AntiAir", "antiair.ngp");
        single("NGP", "ascend_ngp", "Ascend", "ascend.ngp");
        single("NGP", "cracky_ngp", "Cracky", "cracky.ngp");
        single("NGP", "hopman_ngp", "Hopman", "hopman.ngp");
        single("NGP", "osotos_ngp", "Osotos", "osotos.ngp");
        single("NGP", "uchotos_ngp", "Uchotos", "uchotos.ngp");
        single("NGPC", "aerial_ngpc", "Aerial", "aerial.ngpc");
        single("NGPC", "antiair_ngpc", "AntiAir", "antiair.ngpc");
        single("NGPC", "ascend_ngpc", "Ascend", "ascend.ngpc");
        single("NGPC", "cracky_ngpc", "Cracky", "cracky.ngpc");
        single("NGPC", "hopman_ngpc", "Hopman", "hopman.ngpc");
        single("NGPC", "osotos_ngpc", "Osotos", "osotos.ngpc");
        single("NGPC", "uchotos_ngpc", "Uchotos", "uchotos.ngpc");
        SYSTEMS.replaceAll((code, ids) -> Collections.unmodifiableList(ids));
    }

    // Two original catalogue items are categorised differently by their uploaders.
    // Their members still have to pass all public-item, origin, system and format checks.
    static boolean validType(String id, String type) {
        return "software".equals(type) || "nointro-snes".equals(id) && "data".equals(type)
                || "NoIntroNintendo".equals(id) && "texts".equals(type);
    }

    /** A literal issue number, never a URL fragment. Other item names containing '#' stay blocked. */
    static boolean issue(String id, String path) {
        return "official-us-playstation-magazine-ps1-demo-collection".equals(id)
                && path.matches("Official US PlayStation Magazine Demo Disc #[0-9]{2} (?:\\((?:No )?EDC\\) )?\\(SCUS-[0-9]{5}\\)\\.7z");
    }

    /** An item can cover more than one system. An ambiguous member must never inherit the selected console. */
    static boolean accepts(String system, String item, String path) {
        String ext = Systems.ext(path);
        if (MEMBERS.containsKey(item))
            return MEMBERS.get(item).contains(path) && Systems.fits(system, path);
        if ("PS1".equals(system))
            return issue(item, path);
        if ("PS2".equals(system))
            return path.matches("SCED_[0-9]{5}\\.ISO");
        if ("CDi".equals(system))
            return ext.equals("zip") && path.matches("[1-5]\\. [^/]+/.+");
        if ("OpenBOR".equals(system))
            return ext.equals("pak") && path.indexOf('/') < 0;
        if ("FMTowns".equals(system))
            return ext.equals("chd") && path.indexOf('/') < 0;
        if ("NeoCD".equals(system))
            return ext.equals("zip") && path.startsWith("neocdiso/");
        if ("Model2".equals(system) || "Model3".equals(system))
            return path.matches("[a-zA-Z0-9_-]+\\.zip") && !ARCADE_SUPPORT.contains(path.toLowerCase(Locale.ROOT));
        if ("PCECD".equals(system))
            return (ext.equals("zip") || ext.equals("7z")) && path.indexOf('/') < 0;
        if ("retrocollection-1g1r-nintendo-gba-other".equals(item))
            return ext.equals("gba") && path.startsWith("Homebrew/") && path.lastIndexOf('/') == 8;
        if ("nes-romhacking.net-homebrew".equals(item))
            return ext.equals("zip") && path.indexOf('/') < 0 && !path.equalsIgnoreCase("NES Romhacking.net Homebrew.zip");
        if ("wiihomebrewgamevol1".equals(item))
            return ext.equals("zip") && path.startsWith("Wii Homebrew Games/");
        if ("noaen-tosec-iso-sega-dreamcast-homebrew".equals(item))
            return ext.equals("7z") && (path.startsWith("Sega/Dreamcast/Homebrew/Games/[CDI]/")
                    || path.startsWith("Sega/Dreamcast/Homebrew/Games/[GDI]/"));
        if ("random-psp-homebrew".equals(item))
            return PSP_GAMES.contains(path);
        if ("sega-naomi-naomi2".equals(item)) {
            String prefix = "Naomi".equals(system) ? "Sega Naomi/" : "Sammy Atomiswave/";
            return ext.equals("zip") && path.startsWith(prefix) && path.lastIndexOf('/') == prefix.length() - 1
                    && !ARCADE_SUPPORT.contains(InternetArchive.leaf(path).toLowerCase(Locale.ROOT));
        }
        if ("naomi-2".equals(item))
            return ext.equals("zip") && path.indexOf('/') < 0 && !ARCADE_SUPPORT.contains(path.toLowerCase(Locale.ROOT));
        if ("64dd-betas-protos-and-demos".equals(item))
            return ext.equals("zip") && (path.contains("(Demo") || path.contains("(Proto") || path.contains("(Beta"));
        if ("ds-kiosk-demos-usa-europe-japan".equals(item) || "GC".equals(system))
            return ext.equals("7z") && path.indexOf('/') < 0;
        if ("public-domain-game-boy-color-games".equals(item))
            return "GB".equals(system) && ext.equals("gb") || "GBC".equals(system) && ext.equals("gbc");
        if ("deeaporama-sms-1.0".equals(item)) {
            String tag = "SG1000".equals(system) ? "SG" : system;
            return ext.equals("zip") && path.indexOf('/') < 0 && path.contains("-" + tag + "-");
        }
        if (item.startsWith("ef_snk_neogeo_Pocket_"))
            return ext.equals("zip") && ("NGP".equals(system)
                    ? path.startsWith("SNK - NeoGeo Pocket (No-Intro ")
                    : "NGPC".equals(system) && path.startsWith("SNK - NeoGeo Pocket Color (No-Intro "));
        if ("PC98".equals(system))
            return ext.equals("zip") && path.startsWith("NEC - PC-98/");
        if ("FBNeo".equals(system) || "Atomiswave".equals(system))
            return ext.equals("zip") && !ARCADE_SUPPORT.contains(InternetArchive.leaf(path).toLowerCase(Locale.ROOT));
        if ("3DO".equals(system) || "CD32".equals(system) || "PCFX".equals(system) || "ZX".equals(system)
                || "atari_5200_rom_homebrew".equals(item) || "SG-1000brewgames".equals(item))
            return !ext.equals("zip") && !ext.equals("7z") && Systems.fits(system, path);
        if ("inheritors-of-the-oubliette".equals(item))
            return ext.equals("gba") || "varooom-3d.zip".equals(path);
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
    private static final Set<String> PSP_GAMES = new HashSet<>(Arrays.asList(
            "Breakout.7z", "ChuckieEgg.7z", "FlappyPSP.7z", "Hangman.7z", "Kosmodrones.7z",
            "MegaDrops.7z", "MegaDrops2.7z", "NetHackPSP-1.0c.7z", "NetHackPSP-1.0d.7z",
            "OpenTyrianPSP_v1_0.zip", "Pong PSP.zip", "Ragdoll Cannon v2.1 (en).7z",
            "Ragdoll Cannon v2.11 (en).7z", "RunawayCar.7z", "Supertux.7z", "TrigWars.7z", "Xonergy.7z"));
    private static final Set<String> ARCADE_SUPPORT = new HashSet<>(Arrays.asList(
            "neogeo.zip", "qsound.zip", "qsound_hle.zip", "awbios.zip", "pgm.zip", "skns.zip", "neocdz.zip",
            "naomi.zip", "naomi2.zip", "decocass.zip", "f355bios.zip", "hod2bios.zip", "taitofx1.zip", "stvbios.zip",
            "ym2608.zip", "namcoc75.zip", "namco50.zip", "namco51.zip", "namco52.zip", "namco53.zip", "namco54.zip"));
}
