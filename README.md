# DuoShop 0.8.0.0 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.8.0.0/DuoShop.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.8.0.0) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 0.8.0.0?

- **BIOS-sectie (`18` consoles)**: lokale alleen-lezen Android SAF-scanner die direct toont welke vereiste of optionele BIOS-bestanden in je ROM- of eigen BIOS-map aanwezig zijn (met exacte bestandsnamen en emulator-tips). Bevat, downloadt en linkt nooit BIOS-bestanden. Bereikbaar via **Bibliotheek**, **Instellingen › Opslag en uitpakken** en **Map & opties** op het spel-detailscherm.
- **Lokale Back-up & herstel (zonder geheimen)**: exporteer en importeer al je favorieten en app-instellingen als één lokaal JSON-bestand via **Instellingen › Opslag en uitpakken › Back-up & herstel** — strikt zonder API-sleutels, tokens of map-URI's.
- **Bibliotheek opslagtools & vrije-ruimtewaarschuwing**: sorteer je **Bibliotheek** op *Console*, *Grootste eerst*, *A–Z* of *Nieuwste eerst* (via **`L3`** of sorteerrij), bekijk het GB-totaal per console en krijg vóór het downloaden direct een waarschuwing als je gekozen ROM-map (ook op microSD) bijna vol is.
- **Automatische multi-disc `.m3u`-afspeellijsten**: maakt en werkt automatisch `<Spel (Regio)>.m3u` bij zodra een tweede disc van een CD/DVD-systeem wordt opgeslagen (o.a. PS1, PS2, PS3, Dreamcast, Saturn, GameCube, PSP, Mega-CD, 3DO), met strikte regioscheiding en een 1-tik knop **Multi-disc .m3u maken** in **Bibliotheek**.
- **Pauzeren/Hervatten, wachtrij-prioriteit & Alleen via Wi-Fi**: pauzeer en hervat directe Turbo-downloads precies waar je gebleven was (HTTP 206 Range chunk-cursors), schuif wachtrij-items direct naar voren en zet **Instellingen › Downloadmethode › Alleen via Wi-Fi** aan zodat netwerkdownloads buiten wifi automatisch pauzeren en weer hervatten zodra wifi terug is.
- **Regio-voorkeur & regio-filter**: stel onder **Instellingen › Bronnen › Regio-voorkeur** je voorkeur in (*Automatisch*, *USA 60Hz NTSC*, *Europa / NL PAL* of *Japan*) voor automatische regio-sortering bij spellen en spiegels, of filter direct op regio via **Filter (`L3`)**.
- **Sneller zoeken & ontdekken**: laatste 6 recente zoekopdrachten als snelkeuze-chips in **Zoeken**, **Verras me!** in het Filter-menu, een crisp witte bliksem-badge (`⚡`) op direct downloadbare spellen en het filter **Alleen directe downloads (`⚡`)**.

> **Direct bijwerken:** open **Instellingen › Updates › Controleren op updates** om direct naar `0.8.0.0` bij te werken met behoud van al je mappen, favorieten en TorBox-koppeling.

## Van spel naar ROM-map

1. Installeer `dist/DuoShop.apk` (`versionCode 32`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
2. **BlueRoms**, **HexRom**, **ConsoleROMs**, **Retrostic** en **PS2 CHD** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron naar wens **Aan** of **Uit**, kies je je **Regio-voorkeur** en bepaal je of je bij het downloaden zelf een bron wilt kiezen.
3. Kies je voorkeur onder **Instellingen › Downloadmethode** (standaard **Automatisch** — **Direct Turbo HTTPS** werkt meteen zonder account!, optioneel **Alleen via Wi-Fi**) of koppel optioneel **TorBox** in één scherm onder **Instellingen › TorBox**.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoShop met één tik alle benodigde consolemappen automatisch aan en herkent direct welke ROM's en lokale BIOS-bestanden je al hebt (beheer je spellen daarna in **Bibliotheek** met opslagoverzicht, multi-disc `.m3u` en veilig verwijderen).
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **`X`** (Zoeken met recente chips), **`L3`** (Filter & *Verras me!*), **`R3`** (snel naar onderste menubalk) of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download** (of zet meerdere spellen direct in de wachtrij — ook op de achtergrond, met pauzeren en hervatten!).

**Downloadbeveiliging:** directe Turbo-downloads accepteren uitsluitend strikt toegestane HTTPS-443 hosts (`s*.hexrom.com`, `downloads.consoleroms.com`, `downloads.retrostic.com`, `download.ps2chd.com`) met SSRF/publieke-IP-controle. De optionele TorBox-route verstuurt je API-sleutel uitsluitend naar `api.torbox.app` / `webdav.torbox.app` en nooit naar CDN's of ROM-bronnen; wachtrij-, offline- en back-upbestanden bevatten nooit tokens, sleutels of map-URI's.

Voor overdracht vanaf Windows pak je `dist/DuoShop-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Geïnstalleerde spellen bekijken, sorteren (`L3`), multi-disc `.m3u` maken of verwijderen | **Bibliotheek** op de onderste balk (`L1`/`R1` per console, `L3` sorteert op console/grootte/A–Z/nieuwste) |
| Controleren welke lokale BIOS-bestanden aanwezig zijn (18 consoles) | **Bibliotheek › BIOS-sectie**, **Instellingen › Opslag en uitpakken › BIOS-sectie** of **Map & opties** |
| Favorieten & instellingen lokaal back-uppen of herstellen (zonder geheimen) | **Instellingen › Opslag en uitpakken › Back-up & herstel** |
| Vanuit een lange spellenlijst direct naar de onderste balk springen | Druk op **`R3`** (`[R3] Menu` / `[R3] Lijst`) |
| Snel zoeken met de controller (incl. recente zoekchips) | Druk op **`X`** (Retro) / **`Y`** (Xbox) op Home of tik op **`[X] 🔍`** |
| Sorteren, op regio of directe downloads (`⚡`) filteren of een willekeurig spel kiezen | **Filter** rechtsboven (of druk op **`L3`**, inclusief **Verras me!**) |
| Downloads pauzeren/hervatten, wachtrij prioriteren of voortgang volgen | **Downloads** op de onderste balk (of `Select`, of tik op de voortgangspil bovenin) |
| Downloadmethode of **Alleen via Wi-Fi** instellen | **Instellingen › Downloadmethode** |
| ROM-bronnen, **Regio-voorkeur** of bronkeuze instellen | **Instellingen › Bronnen** (*BlueRoms*, *HexRom*, *ConsoleROMs*, *Retrostic*, *PS2 CHD*) |
| Uitgebreide spelinfo & fotogalerij bekijken | Open een spel › **Spelinfo** (`L1`/`R1` wisselt foto's, **`X`** opent volledig scherm) |
| Screenshots op volledig scherm bekijken | Druk op **`X`** (Retro) / **`Y`** (Xbox) of tik op een foto (veeg of gebruik `L1`/`R1`) |
| Favoriet schakelen vanaf het spel-detailscherm of Home | Druk op **`Y`** (Retro) / **`X`** (Xbox) of tik op het hartje |
| TorBox koppelen of account & slots controleren | **Instellingen › TorBox** |
| Door alle consoles bladeren | **`L1` / `R1`** in de bovenbalk of **Systemen** op de onderste balk |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| Thema aanpassen (standaard Systeem) of Retro/Xbox-indeling kiezen | **Instellingen › Beeld en bediening** |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| Geluid, crossfade-muziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). Native C++ `.7z`-ondersteuning gebruikt 7-Zip-JBinding-4Android (LGPL-2.1+), met zuivere Java-fallback via Apache Commons Compress (Apache-2.0) en Tukaani XZ for Java (Public Domain). DuoShop bevat geen ROM's of BIOS-bestanden en start of installeert geen spellen.
