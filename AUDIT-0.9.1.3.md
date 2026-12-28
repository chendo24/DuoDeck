# DuoShop 0.9.1.3 · zoeken, actualiteit en selectie

Onderzoek en metingen op 28 december 2026. De [controle per bron en systeem](tests/meting-0.9.1.3.txt), de [volledige Archive-telling](tests/archief-0.9.1.3.txt) en de [proefresultaten](tests/audit-0.9.1.3.txt) horen bij dit verslag.

## Wat de speler merkt

Bij het zoeken verschijnt de plaatselijke lijst alvast. De winkel werkt daarna de gegevens per bron bij. Een vroege titelkaart biedt geen bestand aan. Bij openen moet dezelfde bron een actuele overeenkomst op systeem en spel opleveren. Een offline kaart, een opgeheven vermelding of een verouderde lijst kan geen oude downloadlink activeren.

**Instellingen › Downloads & bronnen › Automatisch verversen** staat standaard aan. Je kunt dit uitzetten en handmatig blijven zoeken of **Bronnen verversen** kiezen. Android plant de achtergrondcontrole op een verbinding zonder datalimiet als de batterij en opslag dat toelaten. De [praktische werking en grenzen](BRONNEN.md) gelden ook als je alleen consoles uit de hoofdmap toont.

## Welke techniek helpt per bron?

[Reverse API Engineer](https://github.com/kalil0321/reverse-api-engineer) kan bij onderzoek op een computer browserverkeer analyseren en clientcode genereren. De [documentatie](https://reverseapi.dev/docs/) en de [uitleg over uitvoer](https://reverseapi.dev/docs/configuration/output/) zijn doorgenomen. Opnamen kunnen sessiegegevens bevatten. De tool is niet geïnstalleerd of meegeleverd en er zijn geen browsersessies, sleutels of privéverzoeken opgenomen. Een gegenereerde client zou alleen sneller zijn als hij minder werk of minder netwerkverkeer nodig maakt. Voor de openbare leesfuncties volstonden de bestaande adapters en directe tests van de publieke antwoorden.

| Bron en code | Wat de adapter gebruikt | Waarde van extra browseranalyse en gekozen aanpak |
| --- | --- | --- |
| [BlueRoms](src/nl/duodeck/BlueRoms.java) | HTML per console en zoekpagina | Voor de gebruikte lijsten volstaat de openbare pagina. Geen gedocumenteerde kleinere vervanger gevonden. Hergebruik van titels per systeem. |
| [ROMSFUN](src/nl/duodeck/RomsFun.java) | WordPress REST met afzonderlijke consolegegevens | De API is al bekend. Vraag bij achtergrondwerk alleen relevante velden op en laat ingesloten media weg. |
| [HexRom](src/nl/duodeck/HexRom.java) | HTML met gepagineerde resultaten | Alleen zinvol om bij een toekomstige sitewijziging te zien of er dan een lichtere openbare lijst is. Nu bezochte titels lokaal. |
| [Edge Emulation](src/nl/duodeck/EdgeEmu.java) | Zoekformulier via POST met HTML als antwoord | De formulieraanvraag is al direct. De achtergrondtaak herhaalt geen zoektermen. |
| [ConsoleROMs](src/nl/duodeck/ConsoleRoms.java) | HTML per overzicht | Geen gedocumenteerde API voor de gebruikte pagina’s gevonden. Indexeer bekende namen zonder detailpagina’s op te halen. |
| [Retrostic](src/nl/duodeck/Retrostic.java) | Pagina’s met consoles en titels | Bij gewijzigde paginering eventueel opnieuw onderzoeken. Gebruik de bestaande paginalezers met de lokale zoeklijst. |
| [PS2 CHD](src/nl/duodeck/Ps2Chd.java) | Gestructureerde zoekrespons en een HTML-overzicht | De zoekopdracht gebruikt al een API. Houd het systeem beperkt tot PS2. |
| [MDK Arcade](src/nl/duodeck/MdkArcade.java) | Zoekformulier met varianten voor naam en code | Geen extra browserstap nodig. Behoud de controle op het arcadesysteem bij lokale treffers. |
| [RomsPure](src/nl/duodeck/RomsPure.java) | HTML en WordPress AJAX | De actieve sessie kan nodig zijn om te zoeken. Behoud de toegestane aanvraag in de adapter. Geen sessiegegevens in de index. |
| [Internet Archive](src/nl/duodeck/InternetArchive.java) | Officiële [Metadata Read API](https://archive.org/developers/md-read.html) | De winst zit in het doorzoeken van veel openbare lijsten tegelijk. Indexeer per collectie, controleer de uitgave en actualiseer alleen wat verlopen is. |

De andere koppelingen hebben een ander doel. [LaunchBox](src/nl/duodeck/LaunchBoxMeta.java) levert aanvullende metadata bij een selectie. De openbare [Libretro-lijsten](https://docs.libretro.com/guides/databases/) zijn gestructureerde naslaggegevens. Voor overdracht en app-updates blijven de [TorBox-API](https://api-docs.torbox.app/) en [GitHub Releases](https://docs.github.com/en/rest/releases/releases) gescheiden van de zoekindex.

De [WordPress-optie voor veldselectie](https://developer.wordpress.org/rest-api/using-the-rest-api/global-parameters/) en [ingesloten informatie](https://developer.wordpress.org/rest-api/using-the-rest-api/linking-and-embedding/) zijn apart getest. Op twee openbare pagina’s met elk 40 resultaten bleven de gebruikte titelvelden gelijk. Het gecomprimeerde antwoord ging van 9.913 naar 2.800 bytes en van 11.051 naar 2.821 bytes. Dat scheelt respectievelijk 72% en 74% voor deze pagina’s. De winkel kan op de voorgrond nog steeds hoesjes opvragen.

## Internet Archive strenger selecteren

Het vertrekpunt is nu een overeenkomst met een bekende uitgave voor hetzelfde systeem. De [No-Intro-naamgeving](https://wiki.no-intro.org/index.php?title=Naming_Convention), de [uitleg over aftermarket-uitgaven](https://wiki.no-intro.org/index.php?title=Aftermarket_Guide), de [Libretro-database](https://github.com/libretro/libretro-database/tree/a5a2ece03e18ee4eab3bf176f24e86797524c7b4/metadat) en de [MAME-lijsten voor Acorn](https://github.com/mamedev/mame/tree/0f01d0bd37176e5b88af28268755737c12d66188/hash) zijn als referentie gebruikt. Onder meer demo’s, kioskversies, prototypes, bekende niet-uitgebrachte of onofficiële varianten, trainers en hulpprogramma’s vallen af. Aanduidingen als ‘Alpha’ in de eigenlijke titel zijn op zichzelf geen reden voor uitsluiting.

De [generator](tests/retail.py) maakt 48.107 korte controlesleutels van systeem en uitgavenaam en een startlijst van 39.360 namen per bronlijst. Verschillende lijsten kunnen dezelfde uitgave bevatten. Zie de [naamsvermelding en licentie](assets/archive-LICENSE.txt). De [controle in de app](src/nl/duodeck/Retail.java) wordt opnieuw toegepast bij inlezen van openbare gegevens, migratie en zoekopdrachten. Dezelfde selectie geldt bij bladeren en offline zoeken.

| Archive | 0.9.1.2 | 0.9.1.3 |
| --- | ---: | ---: |
| Systemen met gekoppelde lijsten | 85 | 69 |
| Koppelingen tussen systeem en lijst | 178 | 93 |
| Gegroepeerde titels per systeem, samen | 42.869 | 27.765 |
| Tegels voor ‘layton’ | 31 | 30 |

Van de 91 afzonderlijke openbare lijsten worden er enkele voor meerdere systemen gebruikt. Alle 503 pagina’s zijn doorlopen met 47.709 bestandsvermeldingen over 27.765 spelgroepen. Nintendo DS telt 4.725 titels op 79 pagina’s. De extra Layton-tegel bleek een kioskversie van *The Curious Village*. De reguliere titel bleef staan. Systemen met uitsluitend twijfelachtige of communitylijsten kunnen hun Archive-vermeldingen kwijtraken. Je eigen ROM-mappen en andere aanbieders blijven intact.

Op CDTV bevatten reguliere uitgavelijsten ook naslagwerken, softwarebundels en boeken. Na vergelijking met de [spelcatalogus van Lemon Amiga](https://www.lemonamiga.com/games/list.php?list_hardware=CDTV), [Team Yankee](https://www.mobygames.com/game/6240/team-yankee/) en de [softwarelijst van het Centre for Computing History](https://www.computinghistory.org.uk/cgi/archive.pl?platform=Commodore+CDTV&type=Software) zijn 20 van de 45 groepen als spellen behouden. Op CD32 blijven er 140 van de 146 over. Onder meer de [tijdschrift-cd van Amiga Power](https://gamesdb.launchbox-app.com/games/details/168403-amiga-power-49-techno-nation-game-massive-the-essential-cd32-collection-volume-1) en de [Communicator voor koppeling met een andere computer](https://bigbookofamigahardware.com/bboah/product.aspx?id=695) vallen buiten de selectie.

Een overeenkomst op metadata bewijst geen licentie en controleert de inhoud van een spelbestand niet. Een echte uitgave met afwijkende spelling, collectienaam of regiocode kan ontbreken. Omgekeerd kan verkeerd benoemd materiaal nog steeds door de controle komen. Er zijn voor dit onderzoek geen spellen opgehaald.

## Hoeveel sneller is het?

De [vergelijkingsproef op Android 16](tests/SearchTrial.java) doorloopt op dezelfde APK alle resultaten voor dezelfde 69 systemen met en zonder de nieuwe SQLite-laag. Beide routes hebben dezelfde regels voor titelherkenning en dezelfde lokale brongegevens. Per zoekterm wisselt de volgorde gedurende acht paren. Het eerste paar warmt de code op. De tabel toont de mediaan van de overige zeven. Alle 48 paren gaven dezelfde uitgaven in dezelfde volgorde.

| Zoekterm | Uitgaven | Lijsten doorlopen | SQLite | Korter |
| --- | ---: | ---: | ---: | ---: |
| layton | 37 | 84 ms | 19 ms | 77% |
| super | 1.948 | 159 ms | 111 ms | 30% |
| troid | 52 | 86 ms | 18 ms | 79% |
| pokemon | 341 | 105 ms | 40 ms | 62% |
| zelda legend | 85 | 89 ms | 20 ms | 78% |
| unmatchablezzzz | 0 | 83 ms | 11 ms | 87% |

**Eerste keer.** Met een lege database en lege Archive-cache kostte het vullen van de startlijst eenmalig 1.538 ms. Na het starten van de opdracht kwamen de eerste plaatselijke namen binnen na 25 ms, de eerste actuele resultaten na 6,94 s en de hele netwerkronde na 73,17 s. De oudere versie had 108,50 s nodig met een ruimere en andere lijst. Door het verschil in dekking en netwerkcondities is alleen de tabel hierboven een zuivere vergelijking van de twee zoekmethoden.

**Opnieuw openen.** Na herstart met dezelfde gevulde database duurde openen 7 ms en de zoekopdracht ‘layton’ 48 ms. Een herhaling duurde 14 ms. De database telde 50.985 bronregels in 13.912 KiB, inclusief overlappende lijsten. In de echte winkel met actuele index verschenen alle 30 Layton-tegels binnen 172 ms in de meetlus. In vliegtuigstand duurde dat 127 ms. Deze controle meet de lijst in de app. De laadtijd van alle externe afbeeldingen komt daar bovenop.

**Brede opdracht.** Voor de losse letter ‘a’ zijn er 46.969 kandidaatregels. De eerste maximaal 60 titelkaarten gingen na 54 ms naar de weergave. Na 2,71 s waren alle 25.452 spelgroepen verwerkt. Een nauwkeuriger opdracht als ‘ma’ duurde 504 ms voor alle 5.018 groepen. De eerste kaarten kunnen dus veel eerder worden getoond dan de volledige telling.

## Andere websites en betrouwbaarheid

Op Android is per bron één online zoekopdracht vergeleken met een plaatselijke zoekopdracht op dezelfde openbare titels. De zoekopdracht was ‘mario’ op GBA, ‘mafia’ op PS2 en ‘pac-man’ op MAME. De negen verzamelingen gaven elk exact dezelfde groepen terug. Het ophalen van de openbare pagina omvat de verbinding en het verwerken van de gegevens. De lokale meting is de mediaan van zeven opvragingen van de eerder opgebouwde kaarten, zonder controle van de actuele beschikbaarheid. Deze twee taken leveren andere informatie op.

| Catalogus | Titelgroepen | Openbare pagina | Opgeslagen titels |
| --- | ---: | ---: | ---: |
| BlueRoms | 14 | 390 ms | 1,135 ms |
| ROMSFUN | 24 | 977 ms | 1,265 ms |
| HexRom | 1 | 2.695 ms | 0,147 ms |
| Edge Emulation | 32 | 1.583 ms | 0,859 ms |
| ConsoleROMs | 4 | 1.614 ms | 0,240 ms |
| Retrostic | 1 | 1.024 ms | 0,158 ms |
| PS2 CHD | 1 | 1.195 ms | 0,177 ms |
| MDK Arcade | 28 | 1.178 ms | 1,103 ms |
| RomsPure | 12 | 1.341 ms | 0,336 ms |

- Bij 30.000 synthetische kaarten kostte een specifieke lokale treffer 3 ms en de eerste 240 veelvoorkomende resultaten 17 ms. Het vullen kostte 4,20 s.
- In de winkel bleven na een nagebootste HTTP 429 alle 13 eerder gevonden ROMSFUN-groepen zichtbaar. Pas een nieuwe overeenkomende bronreactie maakte een actie mogelijk. Er volgde geen bestandsoverdracht.
- Bij een verlopen Archive-lijst is op Android 16 de echte [JobService](src/nl/duodeck/IndexRefresh.java) gestart. De test vervroegde het startmoment via Android. Alleen de ene toegestane 32X-lijst kreeg nieuwe openbare metadata. De overige tijdstempels bleven gelijk. Uitzetten verwijderde beide geplande taken.
- Een tik op de vernieuwingsschakelaar kon in een lange lijst onbedoeld een andere knop onder de vinger schuiven. Vier opeenvolgende tikken op dezelfde positie op een gesimuleerde 1080 × 2400-telefoon hielden de rij op dezelfde hoogte. Ook na scrollen bleef de aangeraakte bron op zijn plek.
- De definitieve APK is zonder netwerk over 0.9.1.2 geplaatst. Alle tien bronschakelaars, de Engelse taal, een favoriet, de ZIP-optie en de toegang tot de mappen gba en nds bleven intact. Vijf bruikbare oude metadataoverzichten zijn opnieuw geïndexeerd en drie vervallen testlijsten zijn opgeruimd.

## Grenzen van de meting

Het [Android-advies voor lokale data](https://developer.android.com/topic/architecture/data-layer/offline-first) en de [SQLite-aanbevelingen](https://developer.android.com/topic/performance/sqlite-performance-best-practices) zijn toegepast op de [zoekdatabase](src/nl/duodeck/SearchIndex.java) en de [Archive-tabellen](src/nl/duodeck/ArchiveIndex.java). Het zijn herbouwbare indexen in de privéopslag. De namen uit de startlijst zijn direct doorzoekbaar na het eerste vullen. Bij de overige aanbieders groeit de dekking naarmate je meer lijsten gebruikt. De gewone zoekopdracht kan op de voorgrond nog extra resultaten vinden.

De meetwaarden komen van x86_64-emulators. Tijdens de proef met twee schermen en een opnieuw op te bouwen index waren de eerste treffers er na 178 ms. De volledige zoekopdracht was na 3,22 s klaar. De normale achtergrondplanning kan door [Android](https://developer.android.com/reference/android/app/job/JobInfo.Builder) worden uitgesteld. Er is geen vaste herhaaltermijn op een echte handheld gemeten. Bij uitval blijven recente namen bruikbaar zolang de lokale gegevens beschikbaar zijn. Een bron kan later zijn pagina’s of toegangsvoorwaarden wijzigen. De meting omvat geen spelinhoud of persoonlijke accounts.
