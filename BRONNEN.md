# Bronnen en downloadroute (DuoShop 0.7.0.0)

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

## Vijf downloadmethodes, achtergrond-engine & native C++ `.7z`

Onder **Instellingen › Downloadmethode** kies je je standaard downloadroute (of zet **Methode kiezen bij downloaden** aan om per spel te kiezen):

1. **Automatisch (Aanbevolen)**:
   - Directe ROM-bronnen (HexRom, ConsoleROMs, Retrostic, PS2 CHD) gebruiken direct **Direct Turbo HTTPS** (4 parallelle HTTP 206 Range-stromen + automatisch hervatten, geen account nodig!).
   - Voor BlueRoms-magnets gebruikt DuoShop eerst je gekoppelde cloud-service (TorBox, Real-Debrid of AllDebrid) als het spel gecachet is — en schakelt bij een ongecachete magnet (of als je geen cloud-account hebt gekoppeld) automatisch over op een snelle directe spiegel van je actieve bronnen!
2. **Direct (Turbo HTTPS — zonder account)**: 4-stromen parallelle Range-download met automatisch hervatten bij wifi-dipjes, uitsluitend op strikt toegestane HTTPS-443 hosts met publieke-IP SSRF-controle (`DirectDownloader`).
3. **TorBox** (`api.torbox.app` + `*.tb-cdn.{cx,io,pw,sh,st,to,earth}` + `webdav.torbox.app`): magnets, webdl, persoonlijke bibliotheek, live seeders/peers en beschikbare downloadslots.
4. **Real-Debrid** (`api.real-debrid.com/rest/1.0` + `*.real-debrid.com` / `*.rdb.so` / `*.rdeb.io`): 1-scherm API-tokenkoppeling met zeer grote torrent-cache.
5. **AllDebrid** (`api.alldebrid.com` + `*.alldebrid.com` / `*.alldebrid.org` / `*.debrid.it`): 1-scherm API-sleutelkoppeling als snel alternatief.

### Achtergrond-downloads, persistente wachtrij & native C++ `.7z`

- **Overleeft Home & wegswipen**: `DownloadService` (`foregroundServiceType="dataSync"`, `stopWithTask="false"`, `START_STICKY`) met `PARTIAL_WAKE_LOCK` + `WifiLock` en `DownloadQueue` op schijf (zonder enige tokens/sleutels) houdt downloads, zwaar uitpakken en de wachtrij actief op Android 11–16.
- **5–10× sneller `.7z`-uitpakken**: `lib7-Zip-JBinding.so` (native C++ 7-Zip `16.02-2.4`, 16 KiB-uitgelijnd voor `arm64-v8a` & `x86_64`) + 2-thread 1 MiB gebufferde SAF-schrijfpijplijn + zero-copy hergebruik van Turbo-`.7z`-bestanden (met zuivere Java-fallback via Apache Commons Compress & Tukaani XZ). Altijd met bescherming tegen zip-slip, verboden extensies en overschrijven; arcadesystemen bewaren hun `.zip` standaard intact.

## Afbeeldingen, lettertypen en privacy

Hoezen en screenshots van de vijf ondersteunde bronnen worden lokaal gecachet (op spel-ID én URL-sleutel, zodat voltooide downloads direct hun spelhoes blijven tonen) zonder omleidingen en met strikte limiet op host, pad, bestandsgrootte en pixels. API-sleutels staan uitsluitend versleuteld in Android Keystore (`Vault`) en verlaten nooit hun eigen API-host. Back-up van appdata staat uit. **Chakra Petch** is lokaal meegeleverd onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`).

## App-updates

`chendo24/DuoDeck` is publiek, dus **Instellingen › Updates › Controleren op updates** werkt direct zonder GitHub-token en ondersteunt volledige 4-delige versienummers (`0.6.0.2` → `0.7.0.0`). DuoShop controleert repository-ID (`1507707308`), eigenaar (`29347681`), stabiele release-tag, exact één `release-assets.githubusercontent.com`-redirect, SHA-256 en de persoonlijke APK-ondertekening (`a68ae2e5…`).
