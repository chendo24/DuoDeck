# Bronnen en downloadroute (DuoShop 0.7.0.6)

## Vijf ingebouwde ROM-bronnen (los aan/uit te zetten)

Onder **Instellingen › Bronnen** schakel je elke bron afzonderlijk **Aan** of **Uit** (zonder API-sleutel):

1. **BlueRoms** (`www.blueroms.ws`) — 24 consoles · Magnets, scores, genre, uitgever, screenshots en verwante titels. `/download/` wordt nooit in bulk gecrawld; pas bij een expliciete downloadactie wordt één token opgehaald en de opgeschoonde BTIH (zonder trackers/passkeys) verwerkt.
2. **HexRom** (`hexrom.com`) — 3DS, Wii, GameCube, PS2, PSP, Vita, GBA, NDS, N64, SNES, NES, Dreamcast, Mega Drive, Xbox/360 e.a. · Directe `s*.hexrom.com` ZIP-links met HTTP 206 Range-ondersteuning.
3. **ConsoleROMs** (`www.consoleroms.com`) — 51 consoles · Directe `downloads.consoleroms.com/roms/*.zip`-links met hoge doorvoersnelheid en HTTP 206 Range.
4. **Retrostic** (`www.retrostic.com`) — 26 consoles · Directe `downloads.retrostic.com/roms/*.zip`-links met HTTP 206 Range.
5. **PS2 CHD** (`ps2chd.com`) — PlayStation 2 · Compacte directe `download.ps2chd.com/chdps2emu/*.chd`-bestanden (direct speelbaar).

Standaard kiest DuoShop automatisch de beste bron en toont die duidelijk op de downloadknop (`Direct Turbo · Via ConsoleROMs`, `Via BlueRoms`, enz.). Zet je **Instellingen › Bronnen › Bron kiezen bij downloaden** aan, dan doorzoekt DuoShop alle ingeschakelde bronnen parallel en toont per spel alle gevonden bronnen met bestandsgrootte.

## Aanvullende titellijsten: No-Intro & Redump

Via **Systemen** (of als aanvulling in het raster) haalt DuoShop op aanvraag openbare titellijsten op uit [Libretro Database](https://github.com/libretro/libretro-database/tree/master/metadat) voor **85 systemen** (`assets/indexes.txt`). Bladeren start nooit een download.

## Drie strakke downloadmethodes, achtergrond-engine & native C++ `.7z`

Onder **Instellingen › Downloadmethode** kies je je standaard downloadroute (of zet **Methode kiezen bij downloaden** aan om per spel te kiezen):

1. **Automatisch (Aanbevolen)**:
   - Directe ROM-bronnen (HexRom, ConsoleROMs, Retrostic, PS2 CHD) gebruiken direct **Direct Turbo HTTPS** (4 parallelle HTTP 206 Range-stromen + automatisch hervatten, geen account nodig!).
   - Voor BlueRoms-magnets gebruikt DuoShop eerst **TorBox** als het spel gecachet is — en schakelt bij een ongecachete magnet (of als TorBox niet gekoppeld is) automatisch over op een snelle directe spiegel van je actieve bronnen!
2. **Direct (Turbo HTTPS — zonder account)**: 4-stromen parallelle Range-download met automatisch hervatten bij wifi-dipjes, uitsluitend op strikt toegestane HTTPS-443 hosts met publieke-IP SSRF-controle (`DirectDownloader`).
3. **TorBox** (`api.torbox.app` + `*.tb-cdn.{cx,io,pw,sh,st,to,earth}` + `webdav.torbox.app`): magnets, webdl, persoonlijke bibliotheek, live seeders/peers en beschikbare downloadslots.

### Achtergrond-downloads, persistente wachtrij & zero-copy `.zip`/`.7z`

- **Overleeft Home & wegswipen zonder dubbele taken**: `DownloadService` (`foregroundServiceType="dataSync"`, `stopWithTask="false"`, `START_NOT_STICKY`) met `PARTIAL_WAKE_LOCK` + `WifiLock`, atomaire actieve-key deduplicatie en `DownloadQueue` op schijf (zonder enige tokens/sleutels) houdt downloads, zwaar uitpakken en de wachtrij actief op Android 11–16 — zonder dat een spel ooit twee keer gedownload of uitgepakt wordt.
- **5–10× sneller `.7z`- en zero-copy `.zip`-uitpakken**: `lib7-Zip-JBinding.so` (native C++ 7-Zip `16.02-2.4`, 16 KiB-uitgelijnd voor `arm64-v8a` & `x86_64`) + 2-thread 1 MiB gebufferde SAF-schrijfpijplijn + zero-copy hergebruik van Turbo-downloads voor zowel `.zip` als `.7z` (met zuivere Java-fallback via Apache Commons Compress & Tukaani XZ). Altijd met bescherming tegen zip-slip, verboden extensies en overschrijven; arcadesystemen bewaren hun `.zip` standaard intact.

## Bibliotheek, strenge ROM-filtering & automatische metadata

Via **Bibliotheek** op de onderste balk scant `OwnedRoms.scanAll` je ingestelde ROM-mappen met strenge spel-only filtering: systeem-, emulator- en hulpmappen (`BIOS`, `sysdata`, `gpu_drivers`, `firmware`, `keys`, `nand`, `saves`, `shaders`, `textures`), Turnip/Adreno/Vulkan-driver `.zip`-bestanden en dubbele multi-track `.bin`-bestanden worden automatisch uitgesloten, met per-console extensiecontrole. Herkende spellen worden automatisch verrijkt met **spelhoes, console-icoon, score, genre, releasejaar, emulator-tip en gameplay-screenshots** (via actieve winkeldata, lokale `lib_meta.json`-cache en gedoseerde vervolgdeel-veilige achtergrond-matching op BlueRoms/HexRom/ConsoleROMs/Libretro). Verwijderen via **Spel verwijderen uit map** wist na bevestiging uitsluitend het geselecteerde spelbestand via Android SAF (en weigert systeem- of hoofdmappen te verwijderen), waardoor het spel ook direct uit launchers zoals Cocoon of ES-DE verdwijnt.

## Afbeeldingen, lettertypen en privacy

Hoezen en screenshots van de vijf ondersteunde bronnen worden lokaal gecachet (op spel-ID én URL-sleutel) zonder omleidingen en met strikte limiet op host, pad, bestandsgrootte en pixels. Je optionele TorBox API-sleutel staat uitsluitend versleuteld in Android Keystore (`Vault`) en verlaat nooit `api.torbox.app` / `webdav.torbox.app`. Back-up van appdata staat uit. **Chakra Petch** is lokaal meegeleverd onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`).

## App-updates

`chendo24/DuoDeck` is publiek, dus **Instellingen › Updates › Controleren op updates** werkt direct zonder GitHub-token en ondersteunt volledige 4-delige versienummers (`0.7.0.6` → nieuwer). DuoShop streamt de APK direct naar schijf (zonder geheugenpiek), zoekt primair naar `DuoShop.apk` (met terugval op `DuoDeck.apk` voor oudere releases) en controleert repository-ID (`1507707308`), eigenaar (`29347681`), stabiele release-tag, exact één `release-assets.githubusercontent.com`-redirect, SHA-256 en de persoonlijke APK-ondertekening (`a68ae2e5…`).
