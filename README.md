# DuoDeck 2.7.0 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.7.0/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.7.0) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Speldetails telefoon](screenshots/telefoon-spel-details.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 2.7.0?

- **Volledige retro game-store redesign**: warm keramisch licht thema (`#F3F0E8`) en arcade OLED-donker (`#090C14`) met Nintendo eShop-rode / donkere kopbalken, subtiele CRT-scanlines, de 4-kleurige Super Famicom-streep en donkere console-artbays met cartridge-bevel.
- **Eén strak, uniform retro lettertype (`Chakra Petch`)**: de hele app gebruikt nu uitsluitend **Chakra Petch** (Medium, SemiBold en Bold) voor logo, koppen, speltitels, consolebadges (`PS2`, `N64`, `SNES`, `DS`, `GBA`), scores (`★ 10.0`), chips, knoppen, spec-tabellen en navigatie — zonder gemixte lettertypen.
- **Consistente knoppen & Material Design 3 navigatiebalk**: alle standaardknoppen zijn gelijkgetrokken op **`48dp` hoogte** met **`14dp` afronding** (inclusief `Terug`, `Meer`, `♡`, `Favoriet`, `Bronnen`, `Map & opties`, dialoogknoppen, `Plakken` en de lightbox). De oude kleine `TorBox inloggen`-pil is vervangen door een brede, overzichtelijke **`48dp` actiebalk** op het startscherm. De onderste navigatiebalk volgt Material Design 3 (`80dp` grondbalk op telefoon met `24`-unit iconen, actieve pil-indicator en leesbare labels; ruimere docks in landschap en Duo). Alleen de hoofdactie **`Inloggen & Download`** / **`Download`** gebruikt `54dp` nadruk.
- **Echte spelwinkel-pagina (`StoreDetail`)**: sfeervolle donkere Hero Band met hoes, badges en ontwikkelaar, één brede rode downloadknop, 4-koloms Highlights-balk (Score, Grootte, Regio, Jaar op één baseline), veegbare `Schermafbeeldingen`-carrousel met schermvullende lightbox, compacte snelacties (`Favoriet`, `Bronnen`, `Map & opties`), volledige `Over dit spel`-specificatietabel (met tikbare `Opslagmap`, `Emulator-tip` en `Downloadroute`) en een klikbare `Meer op <Platform>`-carrousel.
- **100% op je eigen apparaat inloggen bij TorBox (geen QR-code)**: een 2-stappen-wizard opent direct binnen DuoDeck een Chrome Custom Tab naar `torbox.app/oauth/device` met je code alvast ingevuld, controleert automatisch op de achtergrond en keert vanzelf terug. Inclusief 1-tik **`Plakken`** voor API-sleutels en een duidelijke ROM-map-uitleg.

## Belangrijkste functies (2.6.1–2.7.0)

- **1-klik updates zonder GitHub-token**: `chendo24/DuoDeck` is openbaar, waardoor **Instellingen › Updates › Controleren op updates** direct zonder token controleert op de nieuwste stabiele release, de SHA-256 en handtekening verifieert en de Android-installatie opent. Een eigen GitHub-token blijft optioneel voor het geval je ooit de anonieme GitHub-limiet raakt.

- **BlueRoms als hoofdwinkel** (standaard aan, zonder API-sleutel): blader en zoek direct per platform op de openbare index van `www.blueroms.ws` met paginering, hoesjes, scores en releasedatums.
- **Automatische spelinformatie via `/game/`**: bij het openen van een BlueRoms-spel (wanneer ScreenScraper niet is gekoppeld) haalt DuoDeck automatisch genre, ontwikkelaar, uitgever, score en een vers `/download/`-token op van de publieke `/game/<platform>/<slug>`-pagina.
- **No-Intro & Redump als aanvulling**: ontbreekt een titel of platform bij BlueRoms, dan vullen de openbare Libretro-titellijsten (85 systemen) onderaan aan zonder duplicaten en zonder DAT-hashes aan BlueRoms-uitgaven toe te schrijven.
- **Zichtbare platformen & hoofdmap volgen**: na het kiezen van je `ROMs`-hoofdmap toont DuoDeck standaard alleen de bekende directe ES-DE-submappen die daar echt staan (`nds`, `n3ds`, `gba`, `psx`, …), met duidelijke `Aan`/`Uit`-schakelaars en conflictmeldingen. `Switch 2` en `PS5` blijven zichtbaar als metadata-platformen, zonder download of gegokte map.
- **Retro game-store UI & uniforme typografie**: warm keramisch licht thema (`#F3F0E8`) met Nintendo-rood accent (`#E60012`), goud voor scores (`#F59E0B`), smaragdgroen voor `Aan`/`Op apparaat` (`#0F9D6E`), een strak arcade OLED-donker thema (`#090C14`), CRT-scanlines, Super Famicom-kleurstreep, eigen consolekleuren met cartridge-illustraties wanneer er geen hoes beschikbaar is en één uniform lettertype (**Chakra Petch**).
- **Oude bundels opgeruimd**: Startpakket, Homebrew Plus, Magnetbronnen en de `duodeck://packs/*` deeplinks zijn verwijderd. Eigen Torznab-, Newznab-, Prowlarr- en Mijn TorBox-koppelingen blijven veilig behouden onder **Instellingen › Integraties**.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` over je bestaande versie (dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen, eigen indexers en favorieten).
2. **BlueRoms** staat bij een nieuwe installatie direct klaar als hoofdwinkel.
3. Open **Instellingen › Integraties › TorBox** en koppel je eigen account met een apparaatcode of je persoonlijke API-sleutel.
4. Open **Instellingen › Opslag en uitpakken › Hoofdmap** en kies je ES-DE-map `ROMs`. DuoDeck herkent automatisch je directe systeemmappen; via **Zichtbare platformen** kun je consoles aan- of uitzetten of **Hoofdmap volgen** uitschakelen.
5. Kies een spel uit de winkel (of via **Systemen**). Open een tegel om de hoes, score, grootte, genre/uitgever en bestemming te bekijken. Alleen een tik op **Download** start een overdracht via TorBox.

**Downloadbeveiliging:** alle spelbytes komen uitsluitend via de TorBox-API (`api.torbox.app`), geverifieerde CDN-domeinen (`*.tb-cdn.{cx,io,pw,sh,st,to,earth}`) en de bestaande `webdav.torbox.app`-route. DuoDeck downloadt nooit rechtstreeks spelbestanden van BlueRoms, gebruikt geen P2P/trackers/DHT, volgt geen onbekende redirects, stuurt geen API-sleutels naar BlueRoms of CDN's en slaat geen magnets of tokens op schijf op.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Bronnen en integraties

| Je wilt | Ga naar |
| --- | --- |
| Bladeren en zoeken in BlueRoms | Hoofdscherm (`Alle spellen`), **Zoeken** of **+ Bronnen** |
| Alle titels van een platform zien | **Systemen** op de onderste balk (85 No-Intro/Redump-lijsten) |
| Zichtbare consoles of hoofdmap beheren | **Instellingen › Opslag en uitpakken › Zichtbare platformen** (of via het filtermenu) |
| Eigen Torznab, Newznab, Prowlarr of Mijn TorBox | **Instellingen › Integraties** |
| Extra metadata en hoezen | **Instellingen › Integraties › ScreenScraper** |

Zie [BRONNEN.md](BRONNEN.md) voor alle details over BlueRoms, `robots.txt`, bronformaten, archiefcontrole en de TorBox-route.

## Mappen en archieven

DuoDeck kent **115 systemen** inclusief **Overig**, waarvan **101** direct gekoppeld zijn aan de ES-DE-mappenlijst (`assets/platforms.txt`). `Switch2` en `PS5` hebben bewust geen mapkolom en blijven informatief tot er veilige opslagformaten zijn.

- **ZIP uitpakken** staat standaard aan: één los spel (of één CUE met bijbehorende BIN/ISO/IMG-tracks uit dezelfde map) wordt gecontroleerd uitgepakt en opgeruimd. Arcade en `7z` blijven standaard ingepakt.
- Limieten: ZIP net onder 4 GiB gecomprimeerd / maximaal 8 GiB aan leden / maximaal 256 vermeldingen; onveilige paden (zip-slip), versleutelde of geneste archieven en verdachte compressieratio's worden geweigerd.

## Schermen en bediening

- **Eén scherm** gebruikt de volle breedte edge-to-edge met op staande telefoons 2 ruime kolommen, een console-`ChipBar`, `Zoeken` bovenin en een eigen spelpagina met grote rode **Download**-knop binnen duimbereik.
- **Duo** toont op het bovenste scherm de hoes, consolebadge, pixel-scorechip, grootte en spelinfo, en op het onderste scherm het 5 × 3 tegelraster met compacte zoekknop, vaste **Home**-tab of touch-vriendelijke menukaarten met subtitels en `Aan`/`Uit`-pills.
- **Thema** biedt Licht (warm keramisch `#F5F3EE`), Donker (OLED `#0E121B`) en Systeem.
- **Controller**: wordt automatisch herkend via `InputManager` (D-pad, A/B, X/Y, L/R, L2/R2, L3 Bronnen, Start Instellingen, Select Downloads).

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). DuoDeck bevat geen ROM's en start of installeert geen spellen.
