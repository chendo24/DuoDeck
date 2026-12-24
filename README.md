# DuoShop 0.7.0.3 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.7.0.3/DuoShop.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.7.0.3) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 0.7.0.3?

- **Portret-telefoon `Raster ↔ Rij` zonder achterblijvende tegels**: bij het wisselen tussen tegelweergave (`Raster`) en lijstweergave (`Rij`) op telefoon (licht én donker) wordt de oude 2-koloms `TouchShelf` direct netjes verwijderd zodat er nooit meer tegels achter de lijst blijven staan.
- **Grote multi-agent full-app bugrun (75+ geverifieerde fixes door heel de app)**:
  - **UI, focus, thema & Duo/telefoon**: volledige ondersteuning voor omgekeerde Duo (`swapped`) boven-animaties & verversingen, `ChipBar` toont alle actieve bronconsoles (incl. NES, GB, GBC, SMS, GG, Atari), gerecyclede rijen & Duo `Remote` werken direct mee bij thema- of rotatiewissel (geen witte tekst op wit of afgesneden tekstvakken), zichtbare Light Mode `Filter •`-pil en enkel-scherm D-pad focusringen op `Downloads`, `Bibliotheek`, `DisplayChoice` en `TorBoxSetup`, geen dubbele Android-systeemklikgeluiden meer, en slimme *"Misschien ook leuk"*-kop wanneer verwante spellen over meerdere consoles gaan.
  - **Download-engine, achtergronddienst, SAF & `.zip`/`.7z`-archieven**: geen Android 14/15/16 `ForegroundService` heraanroepen elke 350 ms of uit `onTaskRemoved()`, voorkomt `Transfer.recover()`-race tijdens lopende achtergronddownloads, herstelt SD-kaart volume-root (`XXXX-XXXX:`), voorkomt ringbuffer-deadlocks bij afbreken en valse PE/`MZ`-afwijzing bij ROM's met leading NUL-bytes, verifieert SHA-1 ook bij zero-copy Turbo-bestanden, decodeert UTF-8 BOM in `.cue`-sheets, codeert spaties/haakjes in CDN-redirects, streamt OTA-updates direct naar schijf zonder RAM-piek, en telt bij TorBox Pro alle actieve slots (torrents + webdl + usenet) mee.
  - **Bronnen, zoeken, `Bibliotheek` & audio**: strenge cross-source subtitel- & vervolgdeelbescherming (bijv. *Budokai 3* vs *Budokai Tenkaichi 3* en *Super Mario World* vs *Yoshi's Island* worden nooit meer door elkaar gehaald), `OwnedRoms` behoudt echte spellen zoals *Driver (USA).zip* en *Romance of the Three Kingdoms.bin* terwijl `[UPD]`/`[DLC]`, losse `track01.bin` en utility-archieven worden uitgefilterd (en eigen submappen veilig per los bestand worden gescand zonder hele mappen te kunnen verwijderen), `Offline.cleanupLegacy()` behoudt voortaan alle ingebouwde broncaches (*HexRom*, *ConsoleROMs*, *PS2 CHD*), apostrof- & meerwoord-zoeken (`luigis mansion`, `mario gba`), gefixte `HexRom` `Xbox360` & `ConsoleROMs` `MegaCD`, en betrouwbare `SoundEngine`-audiofocus zonder wegvallende muziek of vastlopende `Media`-callbacks.
  - **Stabiliteit, lifecycle & Windows-overdracht**: geen dubbele hoofdmap-scan bij terugkeer uit SAF-kiezer, niet-blokkerend pagineren (`loadMoreBlue`), `BadTokenException`-beveiliging bij schermwissel/afsluiten, vloeiend 1-frame `ListGlide`-scrollen, `L1`/`R1` laadt direct DAT-lijsten mee, en robuust chunked 64 KiB streamen in `install/overdracht.py`.

> **Direct bijwerken:** vanaf `0.7.0.2` haalt **Instellingen › Updates › Controleren op updates** voortaan direct `DuoShop.apk` op met behoud van al je mappen, favorieten en TorBox-koppeling.

## Van spel naar ROM-map

1. Installeer `dist/DuoShop.apk` (`versionCode 28`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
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
