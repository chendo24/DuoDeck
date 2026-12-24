# DuoShop 0.7.0.5 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.7.0.5/DuoShop.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.7.0.5) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 0.7.0.5?

- **Volledige 4-pass zero-bug stabiliteits- & engine-hardening (120+ opgeloste bugs)**: grondige audit en fixes door de hele app — achtergrond-downloads & Android 14–16 UIDT/ForegroundService-wachtrij (geen deadlocks, geen verloren pauze-taken bij OS-timeout, nul `NullPointerException`-races op voltooide overdrachten), directe Turbo HTTPS-hervatting en `.zip`/`.7z`-uitpakken (incl. Windows-padscheiding in CUE+BIN `.7z`).
- **Veiligere Bibliotheek & ROM-beheer (`OwnedRoms`)**: exacte per-disc en per-regio isolatie voor `.cue`/`.gdi`/`.m3u` + `.bin` companion-bestanden (verwijderen van Disc 1 of USA raakt nooit Disc 2, andere regio's of losse `track01.bin`), slimme Switch base-game vs update/DLC-herkenning (`...000` vs `...800`/`...001`), nauwkeurige BIOS/GPU-driver-filtering en selectiebehoud bij herscannen.
- **Vloeiendere audio, hoesjes & navigatie**: crash- en lekvrije crossfade-BGM (`SoundEngine` audio-focus & post-seek scheduling), offline cover-caching zonder 60 fps spin-loops (`Media`), stabiele `Spelgegevens` / gerelateerde-spellen back-stack (`Nav`/`GameInfo`/`Store`), foutloze `Panel`-levenscyclus op dual-screen en scherpere UI-afwerking op Duo, Swapped Duo, één scherm en telefoon (o.a. strakke `2600`/`X360`-badges, volledige 2-regelige lege-staat en `Favorieten`-header, juiste `7Z`/`ZIP`-aanduiding zonder dubbele bestandsrij en helder thema-contrast bij live wisselen).

> **Direct bijwerken:** open **Instellingen › Updates › Controleren op updates** om direct naar `0.7.0.5` bij te werken met behoud van al je mappen, favorieten en TorBox-koppeling.

## Van spel naar ROM-map

1. Installeer `dist/DuoShop.apk` (`versionCode 30`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
2. **BlueRoms**, **HexRom**, **ConsoleROMs**, **Retrostic** en **PS2 CHD** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron naar wens **Aan** of **Uit**, en bepaal je of je bij het downloaden zelf een bron wilt kiezen.
3. Kies je voorkeur onder **Instellingen › Downloadmethode** (standaard **Automatisch** — **Direct Turbo HTTPS** werkt meteen zonder account!) of koppel optioneel **TorBox** in één scherm onder **Instellingen › TorBox**.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoShop met één tik alle benodigde consolemappen automatisch aan en herkent direct welke ROM's je al hebt (beheer ze daarna in **Bibliotheek** met rijke metadata & veilig verwijderen).
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **`X`** (Zoeken), **`L3`** (Filter), **`R3`** (snel naar onderste menubalk) of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download** (of zet meerdere spellen direct in de wachtrij — ook op de achtergrond!).

**Downloadbeveiliging:** directe Turbo-downloads accepteren uitsluitend strikt toegestane HTTPS-443 hosts (`s*.hexrom.com`, `downloads.consoleroms.com`, `downloads.retrostic.com`, `download.ps2chd.com`) met SSRF/publieke-IP-controle. De optionele TorBox-route verstuurt je API-sleutel uitsluitend naar `api.torbox.app` / `webdav.torbox.app` en nooit naar CDN's of ROM-bronnen; wachtrij- en offline caches bevatten nooit tokens of geheimen.

Voor overdracht vanaf Windows pak je `dist/DuoShop-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Geïnstalleerde spellen met spelhoes & metadata bekijken of verwijderen | **Bibliotheek** op de onderste balk (`L1`/`R1` filtert per console) |
| Vanuit een lange spellenlijst direct naar de onderste balk springen | Druk op **`R3`** (`[R3] Menu` / `[R3] Lijst`) |
| Snel zoeken met de controller | Druk op **`X`** (Retro) / **`Y`** (Xbox) op Home of tik op **`[X] 🔍`** |
| Uitgebreide spelinfo & fotogalerij bekijken | Open een spel › **Spelinfo** (`L1`/`R1` wisselt foto's, **`X`** opent volledig scherm) |
| Screenshots op volledig scherm bekijken | Druk op **`X`** (Retro) / **`Y`** (Xbox) of tik op een foto (veeg of gebruik `L1`/`R1`) |
| Favoriet schakelen vanaf het spel-detailscherm of Home | Druk op **`Y`** (Retro) / **`X`** (Xbox) of tik op het hartje |
| Downloadmethode kiezen (Automatisch, Direct Turbo, TorBox) | **Instellingen › Downloadmethode** |
| TorBox koppelen of account & slots controleren | **Instellingen › TorBox** |
| Door alle consoles bladeren | **`L1` / `R1`** in de bovenbalk of **Systemen** op de onderste balk |
| Sorteren op rating, naam, grootte of genre | **Filter** rechtsboven (of druk op **`L3`**) |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| ROM-bronnen aan/uit zetten of bronkeuze inschakelen | **Instellingen › Bronnen** (*BlueRoms*, *HexRom*, *ConsoleROMs*, *Retrostic*, *PS2 CHD*) |
| Thema aanpassen (standaard Systeem) of Retro/Xbox-indeling kiezen | **Instellingen › Beeld en bediening** |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| Actieve achtergrond-downloads, spelhoes & wachtrij bekijken | **Downloads** op de onderste balk (of `Select`, of tik op de voortgangspil bovenin) |
| Geluid, crossfade-muziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). Native C++ `.7z`-ondersteuning gebruikt 7-Zip-JBinding-4Android (LGPL-2.1+), met zuivere Java-fallback via Apache Commons Compress (Apache-2.0) en Tukaani XZ for Java (Public Domain). DuoShop bevat geen ROM's en start of installeert geen spellen.
