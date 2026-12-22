# Homebrew Plus · pakket 1

## Eén link

`duodeck://packs/homebrew-plus`

Installeer op de Retroid [DuoDeck 2.3](https://github.com/chendo24/DuoDeck/releases/tag/v2.3). Kies **DuoDeck.apk** en laat de oude installatie staan. Je hebt voor de release toegang tot de privérepo nodig. Het pakket zelf is ingebouwd en vraagt geen GitHub-account.

1. Open de koppeling met DuoDeck. Slikt een chat-app de koppeling in, kies dan **Start → Bronnen → Bron toevoegen → Plak een bronlink**. Je kunt in dat menu ook direct **Homebrew Plus** kiezen.
2. Bekijk de [bronnen](screenshots/plus-import.png) en kies **Toevoegen**. De knop **Terug** annuleert. Dezelfde link nogmaals openen laat alle bestaande bronnen, sleutels en uitgeschakelde bronnen intact.
3. Zoek met **X** of blader met de schouderknoppen. Voor downloaden koppel je zelf TorBox. Controleer de voorwaarden en bevestig het spel en later de opslag van één bestand.

[QR voor de lokale pakketlink](screenshots/homebrew-plus-qr.png) · [Pakket als JSON](assets/homebrew-plus.json) · [Plakken](screenshots/plus-plakken.png) · [Twee schermen](screenshots/homebrew-plus.png) · [Eén scherm](screenshots/plus-enkel.png)

Sommige browsers, scanners en chats openen alleen https-adressen. Dit is een lokale Android-koppeling. Een andere app kan zich ook voor dit soort koppelingen aanmelden. Kies DuoDeck of plak de tekst rechtstreeks in DuoDeck. De exacte koppeling bevat geen geheim. De app accepteert voor dit pakket uitsluitend de vaste URI zonder extra pad, query of fragment. De [Android-handleiding](https://developer.android.com/training/app-links/create-deeplinks) beschrijft de afhandeling van VIEW-intents. De APK bevat het versie-1-manifest. Er is geen externe pakketserver en er wordt geen code ingelezen.

## Wat er bij komt

Meting op 22 december 2026 met de standaard bladerpagina van Homebrew Hub, zonder extra filters of eigen bronnen. De aantallen zijn een momentopname van catalogusgegevens. Geen enkele vermelding bewijst dat TorBox deze op een bepaald account kan ophalen.

| Bron in DuoDeck | Werking | Spel en systeem |
|---|---|---:|
| DS Makers | GitHub-selectie | 7 |
| 3DS Makers | GitHub-selectie | 4 |
| Game Boy Makers | GitHub-selectie voor GB en GBC | 7 |
| GBA Makers | GitHub-selectie | 3 |
| NES Makers | GitHub-selectie | 5 |
| Willems Davy | Vier spellen op DS, 3DS, GBA en N64 | 16 |
| OpenEmu | XML-index met gecontroleerde GBA- en NES-paden | 6 |
| CHIP-8 Archive | JSON-index voor CHIP-8, Super-CHIP en XO-CHIP | 55 |
| **Totaal** | **8 bronnen, 8 systeemfilters** | **103** |

DuoDeck groepeert op genormaliseerde titel plus systeem. [Alleen Plus](screenshots/plus-alleen.png) gaf 103 tegels en 90 verschillende titelnamen. Vier spellen hebben elk vier uitvoeringen. 2048 heeft een DS- en NES-versie. Flight Arcade en Archer’s Arcade tellen als één cartridge per titel. Met het startpakket ging de werkelijke lijst van 170 naar [273 tegels](screenshots/plus-onder.png). De 103 toevoegingen bestaan uit 48 consolebestanden en 55 CHIP-8-bestanden. Een passende emulator voor de vermelde CHIP-8-variant is nodig. Niet elke emulator opent `.3dsx`.

Voor de overlap zijn de titels vergeleken met [Universal-DB](https://db.universal-team.net/data/full.json) en de padnamen in de drie databases voor [GB en GBC](https://github.com/gbdev/database), [GBA](https://github.com/gbadev-org/games) en [NES](https://github.com/nesdev-org/homebrew-db). Onder meer uCity, Big2Small, Skyland, Wyrmhole en Thwaite bleven daarom buiten Plus. Titels op een ander systeem, afwijkende namen en latere bronwijzigingen kunnen alsnog overlap geven. Dit is geen vergelijking op ROM-inhoud. De [Retrobrews-voorwaarden](https://github.com/retrobrews/gbc-games) beperken de distributie tot hun project. Die verzameling is niet opgenomen. Er waren geen betrouwbare officiële magnets nodig.

## Hoe de indexen werken

De zes makerselecties bevatten gecontroleerde verwijzingen naar 42 losse releasebestanden in 30 projecten. De selectie zelf verandert pas bij een pakketupdate. [Nieuwste versie zoeken](screenshots/plus-release.png) vraagt voor het geselecteerde project één keer anoniem [de actuele GitHub-release](https://docs.github.com/en/rest/releases/releases#get-the-latest-release) op. De app controleert project, releasepagina, tag, status, bestandsnaam, systeem en grootte. Alleen dezelfde naam of een herkenbare vervanging van het versienummer komt in aanmerking. Een passende andere versie verschijnt in de geopende lijst en vereist de gewone bevestiging. Controleer bij een nieuwe versie ook de actuele voorwaarden van de maker. Geen permanente opslag van die nieuwe link. [GitHub vermeldt een limiet](https://docs.github.com/en/rest/using-the-rest-api/rate-limits-for-the-rest-api) van 60 anonieme API-aanvragen per IP-adres per uur. Bij het starten, zoeken en verversen van de catalogi gebruikt DuoDeck geen van deze aanvragen.

Bij het openen van de winkel en bij verversen leest DuoDeck voor iedere ingeschakelde online index één openbaar metadatabestand. Alleen de gecontroleerde selectie uit [plus-selectie.json](assets/plus-selectie.json) komt in aanmerking. Verdwenen of gewijzigde koppelingen vallen weg. Bij uitval of een geheel lege geldige selectie blijft de laatste geslaagde kopie als offline informatie beschikbaar. De twee indexen zijn onafhankelijk. Onbekende titels worden pas na beoordeling in een volgende selectie toegelaten.

- [OpenEmu games.xml](https://github.com/OpenEmu/OpenEmu-Update/blob/master/games.xml) levert de titel, maker, console en bestandsverwijzing. Alle vier moeten overeenkomen. De mapstructuur is gecontroleerd tegen de [bestandsboom](https://github.com/OpenEmu/OpenEmu-Update/tree/32b90379253b3af3cb76f175949a4e21455f3ebf/Homebrew). Het gaat om [Anguna](https://www.tolberts.net/anguna/), Motocross Challenge van DHG Games (vrijgave vermeld in de index), [Waimanu](https://disjointedstudio.blogspot.com/p/games.html) en [Shiru’s Alter Ego, Lawn Mower en Zooming Secretary](https://shiru.untergrund.net/software.shtml). Bedoeld om zelf te spelen. Gratis uitgave betekent geen algemene toestemming tot herpublicatie.
- [CHIP-8 Archive](https://github.com/JohnEarnest/chip8Archive) plaatst de inzendingen onder CC0. De [index](https://github.com/JohnEarnest/chip8Archive/blob/master/programs.json) levert programmanaam, auteurs en emulatorvariant. De [bestandsboom](https://github.com/JohnEarnest/chip8Archive/tree/761e3ffc63f43e6a849e80714122feff2afca208/roms) leverde bestaan en grootte van de 55 gekozen `.ch8`-bestanden. De namen en auteurs staan bij elke verwijzing in de selectie. Onder meer titelkaarten, muziekvoorbeelden en tools zijn uitgesloten.

## Waar TorBox over beslist

De [TorBox-hosterlijst](https://api.torbox.app/v1/api/webdl/hosters) gaf GitHub als actief en noemt losse releasebestanden expliciet. De [wijzigingsgeschiedenis](https://api-docs.torbox.app/docs/changelog) bevestigt de GitHub-integratie. Daarom ontvangt de TorBox-API het exacte openbare releaseadres en voert DuoDeck geen HEAD of GET uit op het spelbestand. Een [gewone webdownload](https://api-docs.torbox.app/docs/web-downloads) moet direct bereikbaar zijn. De 61 paden van de twee andere indexen verwijzen naar `raw.githubusercontent.com`. Dat domein staat niet afzonderlijk in de geverifieerde hosterlijst. Deze kandidaten kunnen door TorBox geweigerd worden. Bij een weigering, fout of onbekende downloadserver stopt de app. [De volledige route](BRONNEN.md) gebruikt voor spelbytes alleen gecontroleerde TorBox-CDN-adressen, ook bij elke omleiding. De app installeert of start geen spel.

## Makers en herkomst

De titellinks openen de gecontroleerde releasepagina. De laatste kolom verwijst naar de voorwaarden of credits bij de maker. Code, afbeeldingen en geluid kunnen elk hun eigen voorwaarden hebben. De app en het pakket bevatten alleen verwijzingen en beschrijvingen. Er zijn geen spelbestanden gekopieerd.

| Titel | Systeem | Project en vrijgave |
|---|---|---|
| [Delve](https://github.com/pandymic/delve-nds/releases/tag/v2.5.1) | DS | [MIT · media CC0 of publiek domein](https://github.com/pandymic/delve-nds) |
| [Missile Defender DS](https://github.com/HenriVSL/Missile-Defender-DS/releases/tag/v1.0) | DS | [MIT](https://github.com/HenriVSL/Missile-Defender-DS) |
| [Traffic Escape DS](https://github.com/Warioware64/Traffic-Escape-DS/releases/tag/v1.2) | DS | [Apache-2.0 · lettertype OFL](https://github.com/Warioware64/Traffic-Escape-DS) |
| [JamClown](https://github.com/lorenzolanglois/JamClown/releases/tag/v1.0) | DS | [MIT](https://github.com/lorenzolanglois/JamClown) |
| [2048](https://github.com/mdmrk/2048-nds/releases/tag/v1.0.2) | DS | [MIT](https://github.com/mdmrk/2048-nds) |
| [SnakeDS](https://github.com/Farmer-Markus/SnakeDS/releases/tag/0.0.1) | DS | [MIT](https://github.com/Farmer-Markus/SnakeDS) |
| [Runner](https://github.com/Asiern/Runner/releases/tag/1.0) | DS | [GPL-3.0](https://github.com/Asiern/Runner) |
| [Emberclutch](https://github.com/RedLynx101/emberclutch/releases/tag/v1.0.2) | 3DS | [MIT · beeld CC BY-SA 4.0 · muziek apart](https://github.com/RedLynx101/emberclutch) |
| [Minimalist Quest](https://github.com/Ryuzaki-MrL/MinimalistQuest3DS/releases/tag/1.0) | 3DS | [GPL-3.0](https://github.com/Ryuzaki-MrL/MinimalistQuest3DS) |
| [EggStrike](https://github.com/PrevolveCodes/EggStrike3DS/releases/tag/v1.0.0) | 3DS | [MIT](https://github.com/PrevolveCodes/EggStrike3DS) |
| [ChessQuest](https://github.com/LunaSkyx/ChessQuest3ds/releases/tag/v0.9.1) | 3DS | [GPL-3.0](https://github.com/LunaSkyx/ChessQuest3ds) |
| [Moonwake](https://github.com/sdiaoune/moonwake/releases/tag/v2.0.0) | GBC | [MIT · beeld en geluid CC BY 4.0](https://github.com/sdiaoune/moonwake) |
| [Starfall Salvage](https://github.com/steph4n-gh/starfall-salvage/releases/tag/v1.2) | GBC | [Gratis voor persoonlijk spel](https://github.com/steph4n-gh/starfall-salvage) |
| [Kakuro](https://github.com/ifilot/kakuro-gb/releases/tag/v1.0.0) | GB | [GPL-3.0](https://github.com/ifilot/kakuro-gb) |
| [Yatzy](https://github.com/danielg0/yatzy-gb/releases/tag/v1.1) | GB | [MIT](https://github.com/danielg0/yatzy-gb) |
| [Code Breach](https://github.com/NorbertRuff/code-breach-gameboy/releases/tag/v1.0) | GB | [MIT · media apart](https://github.com/NorbertRuff/code-breach-gameboy) |
| [Flight Arcade](https://github.com/dmfenton/flight-arcade/releases/tag/v0.1.0) | GBC | [MIT](https://github.com/dmfenton/flight-arcade) |
| [Archer’s Arcade](https://github.com/boyuchengz/archers-arcade/releases/tag/v3.2) | GBC | [MIT](https://github.com/boyuchengz/archers-arcade) |
| [Blind Jump](https://github.com/evanbowman/blind-jump-portable/releases/tag/2021.11.20.0) | GBA | [GPL · media voor privégebruik](https://github.com/evanbowman/blind-jump-portable) |
| [Pentris](https://github.com/andrewbailey/Pentris/releases/tag/v1.0) | GBA | [MIT](https://github.com/andrewbailey/Pentris) |
| [Space Rocks](https://github.com/ExStefenGR/SpaceRocks/releases/tag/1.2) | GBA | [MIT](https://github.com/ExStefenGR/SpaceRocks) |
| [2048](https://github.com/G42makes/nes_2048/releases/tag/0.1) | NES | [Gratis · credits intact houden](https://github.com/G42makes/nes_2048) |
| [Void Lancer](https://github.com/Riyoway/void-lancer-nes/releases/tag/v1.0.0) | NES | [MIT](https://github.com/Riyoway/void-lancer-nes) |
| [Ghosts and Graves](https://github.com/AnthonyBongers/GhostsAndGraves/releases/tag/release_1.0.3) | NES | [Unlicense](https://github.com/AnthonyBongers/GhostsAndGraves) |
| [File Fixers](https://github.com/wendelscardua/file-fixers/releases/tag/0.1.0) | NES | [MIT](https://github.com/wendelscardua/file-fixers) |
| [Stallar](https://github.com/wendelscardua/stallar/releases/tag/0.1.0) | NES | [MIT](https://github.com/wendelscardua/stallar) |
| [Mazethingie](https://github.com/joyrider3774/mazethingie_embedded/releases/tag/v1.1) | 3DS, DS, GBA, N64 | [MIT · zie makerscredits](https://github.com/joyrider3774/mazethingie_embedded) |
| [Rubido](https://github.com/joyrider3774/rubido_embedded/releases/tag/v1.1) | 3DS, DS, GBA, N64 | [MIT · zie makerscredits](https://github.com/joyrider3774/rubido_embedded) |
| [Sokoban](https://github.com/joyrider3774/sokoban_embedded/releases/tag/v1.1) | 3DS, DS, GBA, N64 | [MIT · aparte assetlicenties](https://github.com/joyrider3774/sokoban_embedded) |
| [Puztrix](https://github.com/joyrider3774/puztrix_embedded/releases/tag/v1.1) | 3DS, DS, GBA, N64 | [MIT · zie makerscredits](https://github.com/joyrider3774/puztrix_embedded) |

## Losse bestanden

`python -I -B tests/pakket.py` maakt de QR-code en beide importbestanden in `dist`. Voor 2.3 kan het volledige JSON-bestand ook via de Android-bestandskiezer worden ingelezen. DuoDeck 2.2 kan [de kleinere variant](screenshots/plus-22.png) `homebrew-plus-22.json` als zeven lokale lijsten inlezen met 48 combinaties zonder automatische indexverversing, pakketlink of CHIP-8. De makerselecties worden bij latere import van Plus overgeslagen als ze al bestaan. Verwijder dan desgewenst de oude vaste lijst **OpenEmu 2.2**. Voor een nieuwe installatie is de ene pakketlink in 2.3 voldoende.
