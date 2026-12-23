# DuoShop 0.6.0.2 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.6.0.2/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.6.0.2) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 0.6.0.2?

- **Strakker selectieframe & netter favoriet-hartje**: de sterretjes rondom het selectieframe zijn verwijderd en vervangen door een vloeiend, lichtgevend zwevend frame met soepele spring-animatie. Het favoriet-hartje zit nu netjes binnen de rechterbovenhoek van elke spelkaart, zonder overlapping met het selectieframe of aangrenzende kaarten.
- **Vijf zorgvuldig geselecteerde ROM-bronnen (zonder Internet Archive & zonder Usenet)**: naast **BlueRoms** en **Retrostic** zijn **HexRom** (3DS, Wii, GC, PS2, PSP, GBA, N64 e.a.), **ConsoleROMs** (51 consoles) en **PS2 CHD** (compacte PlayStation 2 `.chd`-bestanden) los toegevoegd en per bron aan/uit te schakelen onder **Instellingen › Bronnen**.
- **Parallelle bronkeuze voor elk spel**: wanneer *Bron kiezen bij downloaden* aanstaat, doorzoekt DuoShop nu alle ingeschakelde ROM-bronnen parallel en toont direct alle gevonden bronnen met bestandsgrootte.
- **Sorteren & filteren rechtsboven**: de overbodige *TorBox*-knop rechtsboven is vervangen door **Filter** (ook bereikbaar via **`L3`**) om direct te sorteren op *Populair*, *Hoogste rating (`★`)*, *Naam (`A → Z`)*, *Kleinste/Grootste eerst*, te filteren op **Genre** en spellen die al in je ROM-map staan te verbergen.
- **Dynamische Retro / Xbox controller-layout door de hele UI**: DuoShop herkent automatisch of je controller op **Retro** (`Y` = favoriet, `X` = zoeken/foto's) of **Xbox** (`X` = favoriet, `Y` = zoeken/foto's) staat — inclusief handmatige keuze onder **Instellingen › Beeld en bediening › Knoppenindeling** en een duidelijke **`[Y] ♡`** / **`[X] ♡`**-knopaanwijzing naast het hartje op het bovenscherm.
- **Volledig controller-toetsenbord met voelbare feedback**: het zoektoetsenbord op Duo werkt nu volledig met D-pad + **`A`** (typen), **`L1`** / favorietknop (wissen), **`R1`** (spatie) en **`Start`** (zoeken), compleet met live tekstbalk, vloeiende toets-highlight en subtiele trilling (`VIBRATE`).
- **Meerdere games in de wachtrij + rijke Downloads-weergave**: start gerust extra downloads terwijl er al een spel bezig is — DuoShop zet ze netjes in de **wachtrij** en start de volgende automatisch zodra de huidige klaar is. Op het bovenscherm zie je nu ook direct de spelhoes, bron, rating, genre/jaar, live TorBox-**seeders/peers**, TorBox-snelheid en beschikbare **TorBox-downloadslots** (ook bij uncached torrents en onder *Account controleren*).
- **Volledige native `.7z`-ondersteuning**: naast `.zip` pakt DuoShop nu ook **`.7z`**-archieven (LZMA, LZMA2, Deflate, Copy, BCJ, inclusief CUE+BIN) volledig automatisch uit in je juiste ES-DE consolemap.
- **Naadloze crossfade-achtergrondmuziek**: de winkelmuziek loopt nu met een zachte 4,5-seconden crossfade in elkaar over zodat je nooit een harde overgang hoort.
- **Bugfixes**: crash bij **`R1`** vanuit *Alle spellen* in de **Rij**-weergave verholpen, duidelijke focusring op de **`Alle spellen`**-knop bij lege favorieten, foute ondertitel bij *TorBox-account gecontroleerd ✓* hersteld en thread-pool deadlock bij parallelle bronnen voorkomen.

> **Direct bijwerken vanaf 0.6.0.1:** open **Instellingen › Updates › Controleren op updates** en tik één keer op bijwerken — DuoShop haalt `0.6.0.2` direct van GitHub op, controleert SHA-256 en handtekening en behoudt al je mappen, koppelingen en favorieten.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` (of update in-app via *Instellingen › Updates* — `versionCode 24`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
2. **BlueRoms**, **HexRom**, **ConsoleROMs**, **Retrostic** en **PS2 CHD** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron naar wens **Aan** of **Uit**, en bepaal je of je bij het downloaden zelf een bron wilt kiezen.
3. Tik op **TorBox koppelen** (indien nog niet gekoppeld, of via **Instellingen › TorBox**), open *TorBox Instellingen*, tik op *Copy API Key* en keer terug — DuoShop vult je sleutel automatisch in.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoShop met één tik alle benodigde consolemappen automatisch aan en herkent direct welke ROM's je al hebt.
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **Filter** (`L3`), **Systemen** of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download** (of zet meerdere spellen direct in de wachtrij).

**Downloadbeveiliging:** alle spelbytes komen uitsluitend via de TorBox-API (`api.torbox.app`), geverifieerde CDN-domeinen (`*.tb-cdn.{cx,io,pw,sh,st,to,earth}`) en `webdav.torbox.app`. DuoShop downloadt nooit rechtstreeks spelbestanden van ROM-sites, gebruikt geen P2P/trackers/DHT, volgt geen onbekende redirects, stuurt geen API-sleutels naar ROM-bronnen of CDN's en slaat geen magnets of tokens op schijf op.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Door alle consoles bladeren | **`L1` / `R1`** in de bovenbalk of **Systemen** op de onderste balk (retro console-icoontjes) |
| Sorteren op rating, naam, grootte of genre | **Filter** rechtsboven (of druk op **`L3`**) |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| ROM-bronnen aan/uit zetten of bronkeuze inschakelen | **Instellingen › Bronnen** (*BlueRoms*, *HexRom*, *ConsoleROMs*, *Retrostic*, *PS2 CHD*, *Bron kiezen bij downloaden*) |
| Retro- of Xbox-knoppenindeling aanpassen | **Instellingen › Beeld en bediening › Knoppenindeling** (*Automatisch*, *Retro*, *Xbox*) |
| Screenshots op volledig scherm bekijken | Tik op een screenshot (of druk op **`X`** / **`Y`**) → blader met **`L1` / `R1`**, D-pad of swipe |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| TorBox koppelen, account of downloadslots controleren | **Instellingen › TorBox › Account controleren** |
| Actieve downloads, seeders/peers en wachtrij bekijken | **Downloads** op de onderste balk (of `Select`) |
| Geluid, crossfade-muziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). Native `.7z`-ondersteuning gebruikt Apache Commons Compress (Apache-2.0) en Tukaani XZ for Java (Public Domain). DuoShop bevat geen ROM's en start of installeert geen spellen.
