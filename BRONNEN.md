# Bronnen, metadata en downloadroute (DuoShop 0.9.1.0)

## Tien ingebouwde ROM-bronnen

Onder **Instellingen › Downloads & bronnen** staan alle download- en broninstellingen overzichtelijk op één plek: **TorBox als reserve (Aan/Uit)**, **Alleen via Wi-Fi**, **Regio-voorkeur** (*Automatisch*, *USA 60Hz NTSC*, *Europa / NL PAL* of *Japan*) en elke ingebouwde bron los **Aan** of **Uit** (zonder API-sleutel):

1. **BlueRoms** (`www.blueroms.ws`) — 24 consoles · Magnets, scores, genre, uitgever, screenshots en verwante titels. `/download/` wordt nooit in bulk gecrawld; pas bij een expliciete downloadactie wordt één token opgehaald en de opgeschoonde BTIH (zonder trackers/passkeys) verwerkt.
2. **ROMSFUN** (`romsfun.com`) — 62 systemen · Catalogus via de openbare WordPress REST-API (`/wp-json/wp/v2/rom` met dynamische console-taxonomie, `_embed=wp:featuredmedia`, `orderby=id&order=asc` en titelzoekopdracht zodat officiële uitgaven vóór ROM-hacks staan), zonder downloadverzoek tijdens het bladeren. Bij downloaden: spellink → regio-gewogen publieke variant (niet-ondersteunde `.rar`-varianten worden overgeslagen) → korte annuleerbare ticketstap → tijdelijke signed link op `sto.romsfast.com` of `statics.romsfun.com` (met strikte `data-ajax-url` SSRF-controle).
3. **HexRom** (`hexrom.com`) — 3DS, Wii, GameCube, PS2, PSP, Vita, GBA, NDS, N64, SNES, NES, Dreamcast, Mega Drive, Xbox/360 e.a. · Directe `s*.hexrom.com` ZIP-links met HTTP 206 Range-ondersteuning.
4. **ConsoleROMs** (`www.consoleroms.com`) — 37 consoles · Directe `downloads.consoleroms.com/roms/*.zip`-links met hoge doorvoersnelheid en HTTP 206 Range.
5. **Retrostic** (`www.retrostic.com`) — 26 consoles · Directe `downloads.retrostic.com/roms/*.zip`-links met cookie-veilige sessie en HTTP 206 Range.
6. **PS2 CHD** (`ps2chd.com`) — PlayStation 2 · Compacte directe `download.ps2chd.com/chdps2emu/*.chd`-bestanden (direct speelbaar, met begrensde lettercache).
7. **Edge Emulation** (`edgeemu.net`) — 45+ retroconsoles · Directe same-host `.zip`/`.7z`-downloads met HTTP 206 Range en server-side zoekfunctie (zonder CAPTCHA of Cloudflare, automatische BIOS-/emulatorfiltering).
8. **RomsPure** (`romspure.cc`) — 27 retro- en moderne consoles · Live AJAX-catalogus met regio-gewogen variantkeuze en directe HTTP 206 Range-downloads via `statics.romsfun.com` / `sto.romsfast.com` met strikte host-allowlist en veilige `Referer`-doorgifte (automatisch gewist bij hostwissel).
9. **MDK Arcade** (`mdk.cab`) — MAME arcade-archief · Directe `.zip`/`.7z`-downloads (`split`/`standalone`) met HTTP 206 Range (max. 2 parallelle stromen) en strikte uitsluiting van BIOS- en artwork-pakketten.
10. **Internet Archive** (`archive.org`) — 20 No-Intro-collecties (reserve, met backup-collecties per systeem) · Streaming JSON-parser op `/metadata/<collectie>/files` (begrensd op 48 MiB en 30.000 regels), alleen originele archieven (zonder `[BIOS]` of afgeleide bestanden), directe `archive.org/download/...`-links en zes uur metadata-cache.

Alle tien ingebouwde bronnen lopen via één modulair bronregister (`RomSources.Spec`) en één uitbreidbare `Addons.Provider`-architectuur voor Updates & DLC. Op het spelscherm geldt overal één helder 2-knops principe: **`Download`** start met één klik automatisch via de beste en snelste bron, en **`Andere bestanden`** toont alle bronnen, regio's en versies en volgt na jouw keuze 100% strikt die exacte bron — zonder spiegel-race of stiekeme overstap (kies je daar **BlueRoms**, dan gaat de download direct via BlueRoms → TorBox, ook als *TorBox als reserve* uitstaat; ook bij **Probeer opnieuw** blijft je gekozen bron vast staan). Ook zonder BlueRoms of met **Filter › Alleen directe downloads** laadt de winkel nu soepel vervolgpagina's van je actieve directe bronnen.

## Onbeperkte gratis metadata (4-laags, nul API-sleutel)

DuoShop verrijkt spellen uit alle bronnen, No-Intro/Redump-titellijsten en je lokale **Bibliotheek** automatisch en zonder sleutel of limiet via vier opvolgende lagen:

- **Laag 0 — Lokale schijfcache & No-Intro/Redump-parsing**: schone titel-, regio-, taal- en revisie-extractie + gedeelde persistente `meta_cache.json` (7 dagen voor treffers, 12 uur voor missers — nu ook hergebruikt door **Bibliotheek** en **Store**) zodat eerder bekeken spellen in 0 ms offline laden.
- **Laag 1 & 2 — BlueRoms (`/game/`)**: voor ondersteunde consoles rijke metadata inclusief emulator-tips, verwante spellen en screenshots; als BlueRoms niet bereikbaar is of geen screenshots heeft, valt DuoShop geruisloos terug op de schijfcache en LaunchBox.
- **Laag 3 — LaunchBox GamesDB (`LaunchBoxMeta`)**: 75+ consoles volledig gratis zonder API-sleutel via publieke `__NUXT_DATA__`-gegevens (genres, ontwikkelaar, uitgever, releasedatum/jaar, communityscore, samenvatting, regio-gewogen voor-/achterkant/disc/cartridge-hoezen en tot 8 gameplay-screenshots), met strikte sequel-/hack-filter en beveiliging tegen HTTP 200-challenges zodat tijdelijke storingen nooit een 12-uurs misser in de cache zetten.
- **Laag 4 — Libretro Thumbnails**: deterministische `Named_Boxarts`, `Named_Snaps` en `Named_Titles` met directe WebP-caching zonder dubbel downloaden en automatische terugval op LaunchBox-hoezen.

## Aanvullende titellijsten: No-Intro & Redump

Via **Systemen** (of als aanvulling in het raster) haalt DuoShop op aanvraag openbare titellijsten op uit [Libretro Database](https://github.com/libretro/libretro-database/tree/master/metadat) voor **85 systemen** (`assets/indexes.txt`). Bladeren start nooit een download.

## Direct Turbo eerst + TorBox als reserve, pauzeren/hervatten, Wi-Fi-only & ZIP64 / native C++ `.7z`

Onder **Instellingen › Downloads & bronnen** schakel je **TorBox als reserve** en **Alleen via Wi-Fi** direct aan of uit:

1. **Direct Turbo HTTPS (altijd eerst, zonder account)**:
   - Alle directe ROM-bronnen (PS2 CHD, ConsoleROMs, HexRom, Retrostic, Edge Emulation, MDK Arcade, ROMSFUN, RomsPure en Internet Archive) gaan **uitsluitend** via **Direct Turbo HTTPS** (tot 4 parallelle HTTP 206 Range-stromen vanaf 2 MiB + pauzeren/hervatten met `.meta` v2 op `hostFamily + ETag`, losse ROM's tot **16 GiB**, directe ROM-links worden nooit naar TorBox WebDL gestuurd).
   - Bij `429 Retry-After` of Cloudflare-`403` houdt DuoShop een beleefde per-host cooldown aan; bij verbindingslimieten schakelt een download direct terug van 4 naar 1 stroom (`HostSpeed`), verlopen tijdelijke tickets worden tijdens het hervatten eenmalig ververst, en op TLS-/DNS-fouten schakelt DuoShop zonder wachttijd over naar de volgende snelle spiegel.
2. **TorBox als reserve (Aan/Uit)** (`api.torbox.app` + `*.tb-cdn.{cx,io,pw,sh,st,to,earth}` + `webdav.torbox.app`): voor BlueRoms-titels zoekt DuoShop eerst parallel de snelste directe spiegel; pas als er geen directe spiegel is en **TorBox als reserve** aanstaat, gebruikt DuoShop de BlueRoms-magnet via je gekoppelde TorBox-account. Zet je **TorBox als reserve** uit, dan gaat er nooit iets via TorBox.

### Achtergrond-downloads, pauzeren/hervatten, wachtrij-prioriteit & ZIP64 / native C++ `.7z`

- **Overleeft Home & wegswipen zonder dubbele taken**: `DownloadService` (`foregroundServiceType="dataSync"`, `stopWithTask="false"`, `START_NOT_STICKY`) met `PARTIAL_WAKE_LOCK` + `WifiLock`, atomaire actieve-key deduplicatie en `DownloadQueue` op schijf (zonder enige tokens/sleutels) houdt downloads, zwaar uitpakken en de wachtrij actief op Android 11–16 — inclusief pauzeren/hervatten, wachtrij-items direct naar voren schuiven en automatische Wi-Fi-only pauze/hervatting via `ConnectivityManager.NetworkCallback` (zonder lokaal uitpakken ooit af te breken).
- **ZIP64 tot 8 GiB + 5–10× sneller `.7z`- en zero-copy `.zip`-uitpakken**: `Archives` ondersteunt nu begrensde, overflow-veilige **ZIP64**-archieven tot **8 GiB** (voor grote PS2-/Switch-/PS3-spellen) naast `lib7-Zip-JBinding.so` (native C++ 7-Zip `16.02-2.4`, 16 KiB-uitgelijnd voor `arm64-v8a` & `x86_64`) + 2-thread 1 MiB gebufferde SAF-schrijfpijplijn + zero-copy hergebruik van Turbo-downloads (met zuivere Java-fallback via Apache Commons Compress & Tukaani XZ). Altijd met bescherming tegen zip-slip, symlinks, compressiebommen (220×/250×), verboden extensies en overschrijven; arcadesystemen bewaren hun `.zip` standaard intact.

## Bibliotheek & multi-disc `.m3u`

- **Altijd bij (`Voorraad`)**: na elke download, verwijdering of andere map weet DuoShop welke console opnieuw gelezen moet worden. Open je de **Bibliotheek** terwijl een nieuwe download er nog niet tussen staat, dan leest hij eerst en toont hij zolang dat hij bezig is.
- **Bibliotheek, sortering & opslagwaarschuwing**: via **Bibliotheek** op de onderste balk scant `OwnedRoms.scanAll` je ingestelde ROM-mappen met strenge spel-only filtering: systeem-, emulator- en hulpmappen (`BIOS`, `sysdata`, `gpu_drivers`, `firmware`, `keys`, `nand`, `saves`, `shaders`, `textures`), Turnip/Adreno/Vulkan-driver `.zip`-bestanden en dubbele multi-track `.bin`-bestanden worden automatisch uitgesloten, met per-console extensiecontrole. Je sorteert direct op *Console*, *Grootste eerst*, *A–Z* of *Nieuwste eerst* (`L3`), ziet het GB-totaal per console en krijgt vóór het downloaden een Android SAF-vrije-ruimtewaarschuwing (`Root.COLUMN_AVAILABLE_BYTES`, microSD-veilig). Herkende spellen worden automatisch verrijkt met **spelhoes, console-icoon, score, genre, releasejaar, emulator-tip en gameplay-screenshots**. Verwijderen via **Spel verwijderen uit map** wist na bevestiging uitsluitend het geselecteerde spelbestand via Android SAF (en weigert systeem- of hoofdmappen te verwijderen), waardoor het spel ook direct uit launchers zoals Cocoon of ES-DE verdwijnt.
- **Automatische multi-disc `.m3u`-afspeellijsten (`Playlists`)**: bij het opslaan van een tweede of volgende disc op CD/DVD-systemen (o.a. PS1, PS2, PS3, Dreamcast, Saturn, GameCube, PSP, Mega-CD, PC Engine CD, 3DO, Neo Geo CD, PC-FX, CD-i en CD32) maakt of ververst DuoShop automatisch `<Spel (Regio)>.m3u` met strikte regioscheiding en formaatprioriteit (`chd > cue > gdi > ... > img`), plus een 1-tik knop **Multi-disc .m3u maken** in **Bibliotheek**.

## Back-up, afbeeldingen, lettertypen en privacy

- **Geheimvrije lokale Back-up & herstel (`Backup`)**: onder **Instellingen › Opslag en uitpakken › Back-up & herstel** exporteer en importeer je favorieten en niet-geheime voorkeuren via Android SAF naar/vanuit JSON. `Backup` raakt nooit `Vault`, API-sleutels, tokens of Android SAF `map.*`-URI's aan en beschermt tegen diep geneste JSON of controlekarakters.
- Hoezen en screenshots van de ingebouwde bronnen, LaunchBox GamesDB (`images.launchbox-app.com`) en Libretro Thumbnails (`raw.githubusercontent.com/libretro-thumbnails/`) worden compact lokaal gecachet als WebP (3–5× meer ruimte binnen de 160 MB-limiet, PNG alleen bij transparantie) met strikte limiet op host, same-host redirects, pad, bestandsgrootte en pixels. Alle publieke HTTP-sessies (`Web`) handhaven HTTPS-443, publieke-IP SSRF-validatie op elke hop, RFC 6265 cookie-scoping, GZIP, beleefde per-host cooldown en gedeelde socket-annulering. Je optionele TorBox API-sleutel staat uitsluitend versleuteld in Android Keystore (`Vault`) en verlaat nooit `api.torbox.app` / `webdav.torbox.app`. Back-up van appdata naar de cloud staat uit. De letters (**Duo Schrift**, bewerkt uit Jersey en Handjet) zijn lokaal meegeleverd onder de SIL Open Font License (`assets/schrift-OFL.txt`).

## App-updates

`chendo24/DuoDeck` is publiek, dus **Instellingen › Updates › Controleren op updates** werkt direct zonder GitHub-token en ondersteunt volledige 4-delige versienummers (`0.9.1.0` → nieuwer). DuoShop streamt de APK direct naar schijf (zonder geheugenpiek), zoekt primair naar `DuoShop.apk` (met terugval op `DuoDeck.apk` voor oudere releases) en controleert repository-ID (`1507707308`), eigenaar (`29347681`), stabiele release-tag, exact één `release-assets.githubusercontent.com`-redirect, SHA-256 en de persoonlijke APK-ondertekening (`a68ae2e5…`).
