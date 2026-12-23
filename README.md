# DuoDeck 2.6.3 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.6.3/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.6.3) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 2.6.3?

- **Echt schermvullend (edge-to-edge)**: de witte balken boven- en onderin op telefoons met uitsparing of gebarenbalk zijn verdwenen. DuoDeck tekent nu door tot achter de status- en navigatiebalk (`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, transparante systeembalken) met veilige opvulling voor tikdoelen.
- **Grotere 2-koloms kaarten op telefoon**: staande telefoons tonen 2 ruime kaarten naast elkaar met grotere hoezen, duidelijkere **Fredoka**-titels, leesbare consolebadges en gouden pixelscores.
- **Vaste `Home`-knop overal**: de rode **Home**-tab staat nu linksonder op de navigatiebalk (telefoon, landschap én Duo) en brengt je met één tik terug naar `Alle spellen` met lege zoekopdracht en bovenaan de lijst.
- **Sneller zoeken & consolebalk (`ChipBar`)**: bovenaan op telefoons staat een vaste **`Zoeken`**-knop met daaronder een horizontaal schuifbare consolebalk (`Alle`, optioneel `A–Z`, je actieve consoles in eigen kleur en `Meer…`). In landschap en Duo staat een compacte zoekknop direct naast het filter.

## Belangrijkste functies (2.6.1–2.6.3)

- **1-klik updates zonder GitHub-token**: `chendo24/DuoDeck` is openbaar, waardoor **Instellingen › Updates › Controleren op updates** direct zonder token controleert op de nieuwste stabiele release, de SHA-256 en handtekening verifieert en de Android-installatie opent. Een eigen GitHub-token blijft optioneel voor het geval je ooit de anonieme GitHub-limiet raakt.

- **BlueRoms als hoofdwinkel** (standaard aan, zonder API-sleutel): blader en zoek direct per platform op de openbare index van `www.blueroms.ws` met paginering, hoesjes, scores en releasedatums.
- **Automatische spelinformatie via `/game/`**: bij het openen van een BlueRoms-spel (wanneer ScreenScraper niet is gekoppeld) haalt DuoDeck automatisch genre, ontwikkelaar, uitgever, score en een vers `/download/`-token op van de publieke `/game/<platform>/<slug>`-pagina.
- **No-Intro & Redump als aanvulling**: ontbreekt een titel of platform bij BlueRoms, dan vullen de openbare Libretro-titellijsten (85 systemen) onderaan aan zonder duplicaten en zonder DAT-hashes aan BlueRoms-uitgaven toe te schrijven.
- **Zichtbare platformen & hoofdmap volgen**: na het kiezen van je `ROMs`-hoofdmap toont DuoDeck standaard alleen de bekende directe ES-DE-submappen die daar echt staan (`nds`, `n3ds`, `gba`, `psx`, …), met duidelijke `Aan`/`Uit`-schakelaars en conflictmeldingen. `Switch 2` en `PS5` blijven zichtbaar als metadata-platformen, zonder download of gegokte map.
- **Nintendo eShop Classic UI & retro-typografie**: warm keramisch licht thema (`#F5F3EE`) met Nintendo-rood accent (`#D91E2A`), eShop-goud voor scores (`#F59E0B`), smaragdgroen voor `Aan`/`Op apparaat` (`#0F9D6E`), een strak OLED-donker thema (`#0E121B`), eigen consolekleuren met pixel-badges (`PS2`, `N64`, `GBA`, `DS`, `3DS`, `SNES`, `GC`, `WII`, …) en cartridge-illustraties wanneer er geen hoes beschikbaar is.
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

De meegeleverde lettertypen **Fredoka** en **Silkscreen** komen van [Google Fonts](https://github.com/google/fonts/tree/main/ofl) onder de SIL Open Font License (`assets/fredoka-OFL.txt` en `assets/silkscreen-OFL.txt`). DuoDeck bevat geen ROM's en start of installeert geen spellen.
