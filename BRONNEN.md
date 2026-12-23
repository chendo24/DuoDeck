# Bronnen en downloadroute (DuoShop 0.6.0.2)

## Vijf ingebouwde ROM-bronnen (los aan/uit te zetten)

Onder **Instellingen › Bronnen** schakel je elke bron afzonderlijk **Aan** of **Uit** (zonder API-sleutel):

1. **BlueRoms** (`www.blueroms.ws`) — 24 consoles · Magnets, scores, genre, uitgever, screenshots en verwante titels. `/download/` wordt nooit in bulk gecrawld; pas bij een expliciete downloadactie wordt één token opgehaald en de opgeschoonde BTIH (zonder trackers/passkeys) uitsluitend naar TorBox gestuurd.
2. **HexRom** (`hexrom.com`) — 3DS, Wii, GameCube, PS2, PSP, Vita, GBA, NDS, N64, SNES, NES, Dreamcast, Mega Drive, Xbox/360 e.a. · Directe `s*.hexrom.com` ZIP-links worden pas bij download opgelost en via TorBox `webdl` opgehaald.
3. **ConsoleROMs** (`www.consoleroms.com`) — 51 consoles · Directe `downloads.consoleroms.com/roms/*.zip`-links worden pas bij download opgelost en via TorBox `webdl` opgehaald.
4. **Retrostic** (`www.retrostic.com`) — 26 consoles · Directe `downloads.retrostic.com/roms/*.zip`-links worden pas bij download opgelost en via TorBox `webdl` opgehaald.
5. **PS2 CHD** (`ps2chd.com`) — PlayStation 2 · Compacte directe `download.ps2chd.com/chdps2emu/*.chd`-bestanden, pas bij download opgelost en via TorBox `webdl` opgehaald.

Standaard kiest DuoShop automatisch de beste bron en toont die duidelijk op de downloadknop (`Via BlueRoms`, `Via HexRom`, enz.). Zet je **Instellingen › Bronnen › Bron kiezen bij downloaden** aan, dan doorzoekt DuoShop alle ingeschakelde bronnen parallel en toont per spel alle gevonden bronnen met bestandsgrootte.

## Aanvullende titellijsten: No-Intro & Redump

Via **Systemen** (of als aanvulling in het raster) haalt DuoShop op aanvraag openbare titellijsten op uit [Libretro Database](https://github.com/libretro/libretro-database/tree/master/metadat) voor **85 systemen** (`assets/indexes.txt`). Bladeren start nooit een download.

## TorBox-only downloadroute, slots & native `.7z`

1. **TorBox is de enige bron voor spelbytes**: `https://api.torbox.app/v1/api/` voor opdrachten (`createtorrent`, `webdl/createwebdownload`, `requestdl`, `checkcached`, `mylist`, `myitem`), gevolgd door geverifieerde HTTPS-CDN-domeinen (`*.tb-cdn.cx`, `.io`, `.pw`, `.sh`, `.st`, `.to`, `.earth`, max. 4 redirects, geen API-header).
2. **Live seeders, peers & downloadslots**: tijdens actieve TorBox-taken toont DuoShop live `seeds`, `peers`, `download_speed` en beschikbare slots (`X van Y vrij`, op basis van abonnement + `additional_concurrent_slots` en actieve taken). Bij uncached magnets zie je vooraf hoeveel slots vrij zijn.
3. **Wachtrij voor meerdere games**: extra downloads worden automatisch in een wachtrij geplaatst en starten zodra de lopende taak klaar is.
4. **WebDAV-route**: als een `requestdl`-link op een geverifieerde CDN-host de eigen accountsleutel als enige `token`-parameter bevat, wordt die geweigerd en gaat de app uitsluitend via `https://webdav.torbox.app` met Basic-auth op exact één gematcht bestand (zonder redirects).
5. **Veilige lokale opslag + native `.zip` & `.7z` uitpakken**: alleen via Android Storage Access Framework (`ROMs`-hoofdmap of eigen systeemmap). Bestanden worden eerst als `.part` geschreven en gecontroleerd. Zowel **`.zip`** als **`.7z`** (via Apache Commons Compress & Tukaani XZ) worden veilig en automatisch uitgepakt met bescherming tegen zip-slip, verboden extensies en overschrijven; voor arcadesystemen blijft het archief standaard intact.

## Afbeeldingen, lettertypen en privacy

Hoezen en screenshots van de vijf ondersteunde bronnen worden lokaal gecachet zonder omleidingen en met strikte limiet op host, pad, bestandsgrootte en pixels. Back-up van appdata staat uit. **Chakra Petch** is lokaal meegeleverd onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`).

## App-updates

`chendo24/DuoDeck` is publiek, dus **Instellingen › Updates › Controleren op updates** werkt direct zonder GitHub-token en ondersteunt volledige 4-delige versienummers (`0.6.0.1` → `0.6.0.2`). DuoShop controleert repository-ID (`1507707308`), eigenaar (`29347681`), stabiele release-tag, exact één `release-assets.githubusercontent.com`-redirect, SHA-256 en de persoonlijke APK-ondertekening (`a68ae2e5…`).
