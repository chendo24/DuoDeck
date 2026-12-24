# DuoShop 0.8.0.3 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.8.0.3/DuoShop.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.8.0.3) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Nieuw in de broncode: ruitjespapier

De hele app is opnieuw getekend als een schrift uit de DS-tijd. Dit zit in de broncode en nog niet in de release hieronder; bouw hem zelf met `build.ps1` (zie [Tests en zelf bouwen](TESTS.md)).

- **Uitklapboek met diepte**: het gekozen spel staat als echt doosje op een pop-uppagina met lagen papier erachter en ervoor. Sleep over het doosje en het draait mee, ook naar de achterkant.
- **Decor voor elk spel**: genre en titel bepalen de omgeving (stad met palmen voor *San Andreas*, een kasteel, een circuit, een ruimteschip en meer), de kleuren komen van de hoes. Is het genre niet bekend, zoals bij veel eigen ROM's, dan staat het doosje in een papieren winkeltje met een markies in de kleur van zijn console. Dat gaat vanzelf, ook bij honderden ROM's.
- **Elk scherm beweegt voor zichzelf**: er loopt geen animatie over het scharnier. Bladzijden klappen, letters rollen uit en potloodje **Krabbel** loopt binnen één scherm.
- **Eén scherm hoort er helemaal bij**: op een liggende of vierkante handheld staat de pop-uppagina naast de plank, op een telefoon met controller erboven. Met alleen aanraken werkt alles hetzelfde.
- **Niets dubbel**: wat boven staat, staat onder niet nog een keer. De gekozen hoes draait om en laat zien wat **A** en de favorietknop doen.
- **Voortgang als liniaal**: bij een download loopt Krabbel over de centimeters naar de finish.
- **Inktkleur** kiezen onder **Instellingen › Beeld en bediening**, voor dag en nacht.
- Alles valt stil als je animaties in Android uitzet, en de plank rust vanzelf als je even niets doet.

## Wat is er nieuw in 0.8.0.3?

- **Grote 3-ronde volledige bugrun (50+ echte bugs verholpen over engine, opslag, beveiliging, audio en UI)**:
  - **Betrouwbaardere achtergronddownloads, wachtrij & pauzeren/hervatten**: actieve downloads blijven op schijf bewaard tot echte voltooiing/stop zodat OS-kills of Android 15/16 `onTimeout()` geen opdrachten kwijtraken; expliciete `stoppedByUser`-beveiliging voorkomt dat gestopte downloads ooit terugkomen bij Wi-Fi-only; TorBox-referenties worden direct na aanmaken opgeslagen (geen dubbele opdrachten bij hervatten); directe spiegels racen nu via `ExecutorCompletionService` zonder head-of-line blokkade; wachtrijrangnummers en live-status in **Winkel** en **Downloads** lopen exact synchroon zonder race-condities of NPE's.
  - **Snellere en veiligere `.7z`-, `.zip`-, `.cue`- en `.m3u`-verwerking**: eenmalige sequentiële `SevenZFile`-doorloop (lost O(N²) solid-block vertraging op), hoofdletterongevoelige `.cue`-trackkoppeling, veilige `.part`-hernoeming zodat Android geen `.bin` achter `.iso`-tracks plakt, multi-side discvolgorde (`(Disc 1) (Side A/B)`), PS2/PSP `.zso`-ondersteuning en strikt gerichte `.m3u`-verwijdering zonder losse backups aan te raken.
  - **Scherpere regio- & titelherkenning**: geen valse regio-hits meer op titels zoals *Super Mario World*, *Tour de France* of `(Wii U)`, betere herkenning van `(NL)`/`(US)`/`(World)`, geen spin-off/sequel-verwisselingen meer (*Grand Theft Auto* vs *San Andreas*, *Pokemon X* vs *Pokemon Y*), en *Turnip Boy* / herziene Switch-basis-ROM's (`[0100…000][v65536]`) blijven veilig zichtbaar in **Bibliotheek**.
  - **Verharde netwerkbeveiliging & stabielere audio**: uitgebreide SSRF-blokkade (`0/8`, CGNAT/Tailscale `100.64/10`, `198.18/15`, multicast, reserved, 6to4, Teredo, IPv6-doc), meervoudig gedecodeerde hoofdletterongevoelige geheimdetectie (met behoud van geldige `%25`-bestandsnamen), transportlaag-blokkade tegen gelekte headers naar CDN/ROM-hosts, en vloeiende crossfade zonder audiofocus- of EOF-glitches.
  - **Strakkere UI, toetsenbord & controllerbediening (Duo, Eén scherm & Telefoon)**: afgekaderde chips tegen overlap op spelhoezen, werkende broodkruimel-tap, geen scrollsprongen bij pagineren of wisselen van instellingen, vloeiende herhaalde D-pad/L1/R1-navigatie en luie fotolading (`#13+`) in **Spelgegevens**, hoog contrast voor het favorietenhartje in lichte modus, controller-navigeerbare recente zoekchips met automatische scroll, exact één UI-klik zonder dubbele tikken of stille rijen, en betrouwbare klemborddetectie bij TorBox-koppeling op Android 10–16.

> **Direct bijwerken:** open **Instellingen › Updates › Controleren op updates** om direct naar `0.8.0.3` bij te werken met behoud van al je mappen, favorieten en TorBox-koppeling.

## Van spel naar ROM-map

1. Installeer `dist/DuoShop.apk` (`versionCode 35`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
2. **BlueRoms**, **HexRom**, **ConsoleROMs**, **Retrostic** en **PS2 CHD** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron naar wens **Aan** of **Uit**, kies je je **Regio-voorkeur** en bepaal je of je bij het downloaden zelf een bron wilt kiezen.
3. Kies je voorkeur onder **Instellingen › Downloadmethode** (standaard **Automatisch** — **Direct Turbo HTTPS** werkt meteen zonder account!, optioneel **Alleen via Wi-Fi**) of koppel optioneel **TorBox** in één scherm onder **Instellingen › TorBox**.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoShop met één tik alle benodigde consolemappen automatisch aan en herkent direct welke ROM's je al hebt (beheer je spellen daarna in **Bibliotheek** met opslagoverzicht, multi-disc `.m3u` en veilig verwijderen).
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **`X`** (Zoeken met recente chips), **`L3`** (Filter & *Verras me!*), **`R3`** (snel naar onderste menubalk) of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download** (of zet meerdere spellen direct in de wachtrij — ook op de achtergrond, met pauzeren en hervatten!).

**Downloadbeveiliging:** directe Turbo-downloads accepteren uitsluitend strikt toegestane HTTPS-443 hosts (`s*.hexrom.com`, `downloads.consoleroms.com`, `downloads.retrostic.com`, `download.ps2chd.com`) met SSRF/publieke-IP-controle. De optionele TorBox-route verstuurt je API-sleutel uitsluitend naar `api.torbox.app` / `webdav.torbox.app` en nooit naar CDN's of ROM-bronnen; wachtrij-, offline- en back-upbestanden bevatten nooit tokens, sleutels of map-URI's.

Voor overdracht vanaf Windows pak je `dist/DuoShop-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Geïnstalleerde spellen bekijken, sorteren (`L3`), multi-disc `.m3u` maken of verwijderen | **Bibliotheek** op de onderste balk (`L1`/`R1` per console, `L3` sorteert op console/grootte/A–Z/nieuwste) |
| Favorieten & instellingen lokaal back-uppen of herstellen (zonder geheimen) | **Instellingen › Opslag en uitpakken › Back-up & herstel** |
| Vanuit een lange spellenlijst direct naar de onderste balk springen | Druk op **`R3`** (`[R3] Menu` / `[R3] Lijst`) |
| Snel zoeken met de controller (incl. recente zoekchips) | Druk op **`X`** (Retro) / **`Y`** (Xbox) op Home of tik op **`[X] 🔍`** |
| Sorteren, op regio of directe downloads filteren of een willekeurig spel kiezen | **Filter** rechtsboven (of druk op **`L3`**, inclusief **Verras me!**) |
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

De meegeleverde letters **Duo Schrift Titel** en **Duo Schrift Knop** zijn aangepaste versies van [Jersey](https://github.com/scfried/soft-type-jersey) (The Soft Type Project Authors), **Duo Schrift Tekst** is een aangepaste versie van [Handjet](https://github.com/rosettatype/Handjet) (The Handjet Project Authors), alle drie onder de SIL Open Font License (`assets/schrift-OFL.txt`). De pixelprenten in `assets/prenten.txt` en alle decors zijn eigen werk. De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). Native C++ `.7z`-ondersteuning gebruikt 7-Zip-JBinding-4Android (LGPL-2.1+), met zuivere Java-fallback via Apache Commons Compress (Apache-2.0) en Tukaani XZ for Java (Public Domain). DuoShop bevat geen ROM's en start of installeert geen spellen.
