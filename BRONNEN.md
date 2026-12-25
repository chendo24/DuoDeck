# Bronnen, metadata en downloadroute (DuoShop 0.9.0.4)

## Acht ingebouwde ROM-bronnen (los aan/uit te zetten)

Onder **Instellingen › Bronnen** schakel je elke bron afzonderlijk **Aan** of **Uit** (zonder API-sleutel) en kies je eventueel je **Regio-voorkeur** (*Automatisch*, *USA 60Hz NTSC*, *Europa / NL PAL* of *Japan*):

1. **BlueRoms** (`www.blueroms.ws`) — 24 consoles · Magnets, scores, genre, uitgever, screenshots en verwante titels. `/download/` wordt nooit in bulk gecrawld; pas bij een expliciete downloadactie wordt één token opgehaald en de opgeschoonde BTIH (zonder trackers/passkeys) verwerkt.
2. **ROMSFUN** (`romsfun.com`) — 62 systemen · Catalogus via de openbare WordPress REST-API (`/wp-json/wp/v2/rom` met `_embed=wp:featuredmedia` voor directe hoezen, genres en uitgever in één verzoek), zonder downloadverzoek tijdens het bladeren. Bij downloaden: spellink → regio-gewogen publieke variant (niet-ondersteunde `.rar`-varianten worden overgeslagen) → korte annuleerbare ticketstap → tijdelijke signed link op `sto.romsfast.com` (met strikte `data-ajax-url` SSRF-controle).
3. **Edge Emulation** (`edgeemu.net`) — 45 klassieke systemen (Atari, Nintendo, Sega, Neo Geo, PC Engine e.a.) · Eén formulier-POST voor zoeken, directe `edgeemu.net/download/*.zip`-links en directe No-Intro/Libretro-spelhoezen.
4. **Internet Archive** (`archive.org`) — 20 No-Intro-collecties · Streaming JSON-parser op `/metadata/<collectie>/files` (begrensd op 48 MiB en 30.000 regels), alleen originele archieven (zonder `[BIOS]` of afgeleide bestanden), directe `archive.org/download/...`-links en zes uur metadata-cache.
5. **HexRom** (`hexrom.com`) — 3DS, Wii, GameCube, PS2, PSP, Vita, GBA, NDS, N64, SNES, NES, Dreamcast, Mega Drive, Xbox/360 e.a. · Directe `s*.hexrom.com` ZIP-links met HTTP 206 Range-ondersteuning.
6. **ConsoleROMs** (`www.consoleroms.com`) — 37 consoles · Directe `downloads.consoleroms.com/roms/*.zip`-links met hoge doorvoersnelheid en HTTP 206 Range.
7. **Retrostic** (`www.retrostic.com`) — 26 consoles · Directe `downloads.retrostic.com/roms/*.zip`-links met HTTP 206 Range.
8. **PS2 CHD** (`ps2chd.com`) — PlayStation 2 · Compacte directe `download.ps2chd.com/chdps2emu/*.chd`-bestanden (direct speelbaar).

Alle acht bronnen lopen via één bronregister (`RomSources`): zoeken, systeemondersteuning, officiële naam en downloadresolutie staan per bron op één plek. Daardoor werken alle directe en magnet-bronnen via dezelfde downloadroute en blijven bestaande wachtrij-items werken.

Standaard kiest DuoShop automatisch de beste bron (met weging voor je gekozen **Regio-voorkeur**) en toont die duidelijk op de downloadknop (`Direct Turbo · Via ConsoleROMs`, `Via BlueRoms`, enz.). Via **Filter › Alleen directe downloads** filter je desgewenst direct op spellen van directe bronnen. Zet je **Instellingen › Bronnen › Bron kiezen bij downloaden** aan, dan doorzoekt DuoShop alle ingeschakelde bronnen parallel en toont per spel alle gevonden bronnen met bestandsgrootte.

## Onbeperkte gratis metadata (4-laags, nul API-sleutel)

DuoShop verrijkt spellen uit alle 8 ROM-bronnen, No-Intro/Redump-titellijsten en je lokale **Bibliotheek** automatisch en zonder sleutel of limiet via vier opvolgende lagen:

- **Laag 0 — Lokale schijfcache & No-Intro/Redump-parsing**: schone titel-, regio-, taal- en revisie-extractie + persistente `meta_cache.json` (7 dagen voor treffers, 12 uur voor missers) zodat eerder bekeken spellen in 0 ms offline laden.
- **Laag 1 & 2 — BlueRoms (`/game/`)**: voor ondersteunde consoles rijke metadata inclusief emulator-tips, verwante spellen en screenshots; als BlueRoms geen screenshots heeft worden beeldmateriaal en samenvatting automatisch aangevuld vanuit LaunchBox.
- **Laag 3 — LaunchBox GamesDB (`LaunchBoxMeta`)**: 75+ consoles volledig gratis zonder API-sleutel via publieke `__NUXT_DATA__`-gegevens (genres, ontwikkelaar, uitgever, releasedatum/jaar, communityscore, samenvatting, regio-gewogen voor-/achterkant/disc/cartridge-hoezen en tot 8 gameplay-screenshots), met strikte sequel- en hack-filter zodat officiële releases nooit op ROM-hacks of vervolgdelen matchen.
- **Laag 4 — Libretro Thumbnails**: deterministische `Named_Boxarts`, `Named_Snaps` en `Named_Titles` met automatische terugval op LaunchBox-hoezen wanneer een Libretro-hoes 404 geeft.

## Aanvullende titellijsten: No-Intro & Redump

Via **Systemen** (of als aanvulling in het raster) haalt DuoShop op aanvraag openbare titellijsten op uit [Libretro Database](https://github.com/libretro/libretro-database/tree/master/metadat) voor **85 systemen** (`assets/indexes.txt`). Bladeren start nooit een download.

## Drie strakke downloadmethodes, pauzeren/hervatten, Wi-Fi-only & native C++ `.7z`

Onder **Instellingen › Downloadmethode** kies je je standaard downloadroute, schakel je **Alleen via Wi-Fi** aan/uit of zet je **Methode kiezen bij downloaden** aan om per spel te kiezen:

1. **Automatisch (Aanbevolen — Direct eerst, TorBox als laatste keuze)**:
   - Alle directe ROM-bronnen (PS2 CHD, ConsoleROMs, HexRom, Edge Emulation, Retrostic, ROMSFUN, Internet Archive) gaan direct via **Direct Turbo HTTPS** (4 parallelle HTTP 206 Range-stromen vanaf 2 MiB + pauzeren/hervatten met `.meta` v2 chunk-cursors, geen account nodig!). Bij een serverfout schakelt DuoShop automatisch over naar de snelste werkende backup-spiegel.
   - Ook voor BlueRoms-titels zoekt DuoShop **eerst** parallel de snelste live HTTP 206 Range-capabele directe spiegel (op basis van gemeten responstijd + jouw **Regio-voorkeur**). Pas als **geen enkele** directe spiegel beschikbaar is, valt DuoShop terug op **TorBox als laatste keuze**.
2. **Direct (Turbo HTTPS — zonder account)**: uitsluitend directe 4-stromen parallelle Range-downloads met hervatten op exact dezelfde byte-offset (`.meta` v2 gebonden aan `host + pad` en `ETag`/`Last-Modified`), op strikt toegestane HTTPS-443 hosts met publieke-IP SSRF-controle (`DirectDownloader`).
3. **TorBox (laatste keuze)** (`api.torbox.app` + `*.tb-cdn.{cx,io,pw,sh,st,to,earth}` + `webdav.torbox.app`): magnets, webdl, persoonlijke bibliotheek, live seeders/peers en beschikbare downloadslots.

### Achtergrond-downloads, pauzeren/hervatten, wachtrij-prioriteit & zero-copy `.zip`/`.7z`

- **Overleeft Home & wegswipen zonder dubbele taken**: `DownloadService` (`foregroundServiceType="dataSync"`, `stopWithTask="false"`, `START_NOT_STICKY`) met `PARTIAL_WAKE_LOCK` + `WifiLock`, atomaire actieve-key deduplicatie en `DownloadQueue` op schijf (zonder enige tokens/sleutels) houdt downloads, zwaar uitpakken en de wachtrij actief op Android 11–16 — inclusief pauzeren/hervatten, wachtrij-items direct naar voren schuiven en automatische Wi-Fi-only pauze/hervatting via `ConnectivityManager.NetworkCallback` (zonder lokaal uitpakken ooit af te breken).
- **5–10× sneller `.7z`- en zero-copy `.zip`-uitpakken**: `lib7-Zip-JBinding.so` (native C++ 7-Zip `16.02-2.4`, 16 KiB-uitgelijnd voor `arm64-v8a` & `x86_64`) + 2-thread 1 MiB gebufferde SAF-schrijfpijplijn + zero-copy hergebruik van Turbo-downloads voor zowel `.zip` als `.7z` (met zuivere Java-fallback via Apache Commons Compress & Tukaani XZ). Altijd met bescherming tegen zip-slip, verboden extensies en overschrijven; arcadesystemen bewaren hun `.zip` standaard intact.

## Bibliotheek & multi-disc `.m3u`

- **Altijd bij (`Voorraad`)**: na elke download, verwijdering of andere map weet DuoShop welke console opnieuw gelezen moet worden. Open je de **Bibliotheek** terwijl een nieuwe download er nog niet tussen staat, dan leest hij eerst en toont hij zolang dat hij bezig is.
- **Bibliotheek, sortering & opslagwaarschuwing**: via **Bibliotheek** op de onderste balk scant `OwnedRoms.scanAll` je ingestelde ROM-mappen met strenge spel-only filtering: systeem-, emulator- en hulpmappen (`BIOS`, `sysdata`, `gpu_drivers`, `firmware`, `keys`, `nand`, `saves`, `shaders`, `textures`), Turnip/Adreno/Vulkan-driver `.zip`-bestanden en dubbele multi-track `.bin`-bestanden worden automatisch uitgesloten, met per-console extensiecontrole. Je sorteert direct op *Console*, *Grootste eerst*, *A–Z* of *Nieuwste eerst* (`L3`), ziet het GB-totaal per console en krijgt vóór het downloaden een Android SAF-vrije-ruimtewaarschuwing (`Root.COLUMN_AVAILABLE_BYTES`, microSD-veilig). Herkende spellen worden automatisch verrijkt met **spelhoes, console-icoon, score, genre, releasejaar, emulator-tip en gameplay-screenshots**. Verwijderen via **Spel verwijderen uit map** wist na bevestiging uitsluitend het geselecteerde spelbestand via Android SAF (en weigert systeem- of hoofdmappen te verwijderen), waardoor het spel ook direct uit launchers zoals Cocoon of ES-DE verdwijnt.
- **Automatische multi-disc `.m3u`-afspeellijsten (`Playlists`)**: bij het opslaan van een tweede of volgende disc op CD/DVD-systemen (o.a. PS1, PS2, PS3, Dreamcast, Saturn, GameCube, PSP, Mega-CD, PC Engine CD, 3DO, Neo Geo CD, PC-FX, CD-i en CD32) maakt of ververst DuoShop automatisch `<Spel (Regio)>.m3u` met strikte regioscheiding en formaatprioriteit (`chd > cue > gdi > ... > img`), plus een 1-tik knop **Multi-disc .m3u maken** in **Bibliotheek**.

## Back-up, afbeeldingen, lettertypen en privacy

- **Geheimvrije lokale Back-up & herstel (`Backup`)**: onder **Instellingen › Opslag en uitpakken › Back-up & herstel** exporteer en importeer je favorieten en niet-geheime voorkeuren via Android SAF naar/vanuit JSON. `Backup` raakt nooit `Vault`, API-sleutels, tokens of Android SAF `map.*`-URI's aan en beschermt tegen diep geneste JSON of controlekarakters.
- Hoezen en screenshots van de acht ondersteunde bronnen, LaunchBox GamesDB (`images.launchbox-app.com`) en Libretro Thumbnails (`raw.githubusercontent.com/libretro-thumbnails/`) worden lokaal gecachet (op spel-ID én URL-sleutel) zonder omleidingen en met strikte limiet op host, pad, bestandsgrootte en pixels. Alle publieke HTTP-sessies (`Web`) handhaven HTTPS-443, publieke-IP SSRF-validatie op elke hop, RFC 6265 cookie-scoping en directe socket-annulering. Je optionele TorBox API-sleutel staat uitsluitend versleuteld in Android Keystore (`Vault`) en verlaat nooit `api.torbox.app` / `webdav.torbox.app`. Back-up van appdata naar de cloud staat uit. De letters (**Duo Schrift**, bewerkt uit Jersey en Handjet) zijn lokaal meegeleverd onder de SIL Open Font License (`assets/schrift-OFL.txt`).

## App-updates

`chendo24/DuoDeck` is publiek, dus **Instellingen › Updates › Controleren op updates** werkt direct zonder GitHub-token en ondersteunt volledige 4-delige versienummers (`0.9.0.4` → nieuwer). DuoShop streamt de APK direct naar schijf (zonder geheugenpiek), zoekt primair naar `DuoShop.apk` (met terugval op `DuoDeck.apk` voor oudere releases) en controleert repository-ID (`1507707308`), eigenaar (`29347681`), stabiele release-tag, exact één `release-assets.githubusercontent.com`-redirect, SHA-256 en de persoonlijke APK-ondertekening (`a68ae2e5…`).
