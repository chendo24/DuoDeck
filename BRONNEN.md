# Bronnen, metadata en opslag in DuoShop 0.9.1.6

## Welke bron werkt voor mijn console?

Ga naar **Instellingen › Downloads & bronnen › Bronnen testen**. De controle gebruikt de ingebouwde cataloguskoppelingen. DuoShop test per ingeschakelde bron een zichtbare console. Internet Archive kan daarvoor meerdere gekoppelde lijsten lezen. Waar mogelijk gebruikt hij je huidige systeem, anders een ander zichtbaar systeem dat de bron ondersteunt.

- **OK** betekent dat de app bruikbare vermeldingen van het aangegeven systeem kon lezen. Duur en aantal gaan over die ene controle.
- De controle slaat uitgeschakelde bronnen over. Een bron zonder passend zichtbaar systeem kan worden overgeslagen.
- Tik bij uitval op de betreffende rij. Is de server overbelast, laat dan eerst de wachttijd verlopen. De test doet maximaal twee controles tegelijk. Na 20 seconden per controle (34 bij Internet Archive) of 48 seconden voor de reeks geeft de app de resterende status terug. Bij teruggaan stopt de controle.
- Op het tweede scherm bedien je de lijst. Boven zie je wat de gekozen regel betekent en hoe de andere bronnen ervoor staan. Op een telefoon staan de uitslagen direct in de lijst.

### Meting van 28 december 2026

De tien catalogi zijn ingebouwd. Je kunt ze afzonderlijk aan- en uitzetten. Elke combinatie in onderstaande tabel is minimaal één keer op Android gelezen. Alle tien koppelingen zijn opnieuw gemeten tijdens de bouw van 0.9.1.3. De [metingen en keuzes per bron](AUDIT-0.9.1.3.md) laten zien welke gegevens lokaal bewaard worden. De twee laatste kolommen tellen vermeldingen op de bemonsterde eerste pagina’s. De volgorde en inhoud van een pagina kunnen veranderen.

| Catalogus | Systemen | Vermeldingen | Geaccepteerde beeldadressen |
| --- | ---: | ---: | ---: |
| BlueRoms | 22 | 1.089 | 1.089 |
| ROMSFUN | 62 | 2.244 | 2.225 |
| HexRom | 36 | 425 | 417 |
| Edge Emulation | 45 | 428 | 428 |
| ConsoleROMs | 37 | 547 | 544 |
| Retrostic | 41 | 1.137 | 1.136 |
| PS2 CHD | 1 | 10 | 10 |
| MDK Arcade | 1 | 100 | 84 |
| RomsPure | 27 | 482 | 481 |
| Internet Archive | 69 | 4.749 | 4.292 |
| **Totaal** | **341 combinaties** | **11.211** | **10.706** |

De rijen overlappen en de vermeldingen kunnen verschillende versies van spellen bevatten. Samen beslaan de bronnen 102 van de 104 systemen met een bekende ES-DE-map. Voor Arduboy en Nintendo 64DD kun je eigen bestanden gebruiken. Een geaccepteerd beeldadres doorstaat de adrescontrole. Geen van deze metingen garandeert toegang tot een spel of toestemming voor het gebruik ervan.

### Waarom zag ik maar 49 titels?

De oude selectie gebruikte een kleine groep lijsten. De eerste pagina telde bestandsvermeldingen, zodat meerdere regio's van hetzelfde spel minder zichtbare tegels opleverden. De nieuwe versie groepeert eerst de uitgaven per spel en systeem. De winkel toont per keer maximaal 60 van die titels. Op de telefoon laadt het volgende deel zodra je het einde nadert. Je kunt ook de teller gebruiken. Op de handheld blader je met de paginaknoppen.

- **Alle** doorzoekt bij Internet Archive de aangesloten systemen die in je selectie zitten. De instelling **Alleen mijn systemen**, een handmatig verborgen systeem of een filter kan je resultaat verkleinen. Kies een console om alleen die te doorlopen. Een actieve bron zonder koppeling voor jouw systeem kan daar niets tonen.
- Bij alleen Internet Archive en zonder extra filters zie je het aantal geladen titels en het totaal zodra het bekend is. In een gemengde lijst geeft **geladen** aan hoeveel titels tot nu toe verzameld zijn. Nog niet alle bronnen hoeven klaar te zijn. Verschillende vermeldingen van hetzelfde spel kunnen in één tegel zitten.
- De 93 koppelingen verwijzen naar 91 openbare archiefitems voor 69 systemen. Sommige items zijn voor meer dan één systeem bruikbaar. De [meetlijst](tests/archief-0.9.1.3.txt) telt 27.765 gegroepeerde titels bij 47.709 bestandsvermeldingen op 503 pagina’s. De 4.725 DS-titels zijn bijvoorbeeld verdeeld over 79 pagina’s.
- **Welke spellen zie je?** Het systeem, het pad, de bestandsnaam en de uitgave moeten overeenkomen met de gekozen catalogus en een bekende speluitgave. Hiervoor gebruikt DuoShop [Libretro Database](https://github.com/libretro/libretro-database) en voor twee Acorn-systemen de [softwarelijsten van MAME](https://github.com/mamedev/mame/tree/0f01d0bd37176e5b88af28268755737c12d66188/hash). Een code zoals een arcadebestandsnaam wordt waar mogelijk vervangen door de bijbehorende speltitel.
- **Wat valt weg?** Onder meer losse homebrew, kioskdiscs, demo’s, prototypes, bekende hacks, onofficiële vertalingen, testcartridges, hulpmiddelen, firmware en niet-herkende uitgaven. Alleen deze bron krijgt dit filter. Een andere ingeschakelde bron of een aparte DAT-lijst kan dezelfde naam tonen. Je eigen bestanden, favorieten en systeemmappen blijven staan.
- **Waarom kan een titel ontbreken?** DuoShop filtert op de vermelding in de catalogus. Een spellenbestand met afwijkende naam kan daardoor ontbreken. Een verkeerd benoemd bestand kan toch door de controle komen. Ook regioversies met verschillende titels kunnen apart blijven. Deze telling bewijst geen herkomst, licentie of technische speelbaarheid.
- De eerste verbinding met alle bronnen kan ruim een minuut duren. Tijdens het laden zijn al namen zichtbaar. Bij uitval van één lijst blijven de andere resultaten staan.

## Zoeken en automatisch verversen

Ga naar **Instellingen › Downloads & bronnen › Bronnen beheren › Automatisch verversen**. De schakelaar staat standaard aan. Je ziet wanneer de achtergrondcontrole voor het laatst heeft gedraaid. Android plant deze bij voorkeur om de zes uur op een verbinding zonder datalimiet en bij voldoende batterij en opslag. Android kan het werk uitstellen. Een actieve overdracht krijgt voorrang. Na een herstart van het apparaat plant DuoShop de taak opnieuw wanneer je de app opent. Uitzetten stopt de geplande controles. Handmatig zoeken en verversen blijven werken.

De app gebruikt de zichtbare systemen en de actieve bronnen. Bij **Alleen mijn systemen** controleert DuoShop opnieuw welke mappen Android toegankelijk maakt. Als de gekozen opslag ontbreekt, breidt de achtergrondtaak de selectie niet uit. Voor Internet Archive slaat hij actuele collecties over en controleert hij ontbrekende of verouderde lijsten. Voor de overige bronnen worden eerder bezochte cataloguspagina’s na een dag opnieuw gelezen. Per ronde zijn dat maximaal 18 pagina’s met maximaal drie per overzicht. De bronnen komen om de beurt aan bod. De taak herhaalt geen persoonlijke zoekopdrachten.

De lokale SQLite-database staat in de privéopslag van de app buiten de Android-back-up. De database zelf heeft een limiet van 96 MiB. Tijdelijke transactiebestanden kunnen extra ruimte vragen. De app bewaart voor de negen andere bronnen maximaal 30.000 titelkaarten. Een lokale zoekopdracht kan daaruit maximaal 240 voorlopige vermeldingen tegelijk tonen. De winkel blijft de actieve bronnen zelf raadplegen. Bij een lokale kaart controleert DuoShop opnieuw de titel, de bron en het systeem. Alleen een bevestigde vermelding kan een downloadactie krijgen. Deze functie start geen overdracht.

## Waar blijft de lijst bij een storing?

De app bewaart recente openbare lijsten per bron en systeem op het apparaat. De laatst gelezen voorbeeldlijst kan bij een storing of een koude start meteen worden getoond. Tijdens het bijwerken blijft de gekozen titel zo mogelijk geselecteerd. Een mislukking bij één aanbieder laat de andere resultaten staan.

De offline systeembestanden zijn begrensd tot samen 16 MiB en maximaal 96 lijsten. Het snelle geheugen bewaart hoogstens 48 lijsten met samen 10.000 regels. Oudere systemen kunnen uit de cache verdwijnen. Alleen geschikte openbare beschrijvingen en identificatiegegevens worden hierin bewaard. Een offline regel bevat geen actieve downloadkandidaat, persoonlijke collectie, zoekopdracht, sleutel of tijdelijke bestandslink. Hoezen en andere beelddata hebben een afzonderlijke cache.

Bij Internet Archive zijn bevestigde openbare bestandsgegevens maximaal zes uur actueel. De app bewaart lokaal ook de gecontroleerde naam, de omvang en eventueel de door de catalogus gepubliceerde controlesommen. De zoekdatabase bewaart geen volledige downloadadressen, accounts of zoektermen. Bij uitval kunnen titels tot 30 dagen als informatie terugkomen. Expliciete intrekking of toegangsbeperking haalt de betrokken lijst uit de index. Daarnaast mag een afzonderlijke cache van maximaal 40 MiB recente catalogusgegevens bewaren. Android kan die cache wissen. Bij de overstap worden alleen herkenbare, nog geldige oude lijsten overgenomen en opnieuw gefilterd.

Wanneer de app open is en Android weer een bruikbare internetverbinding meldt, kan een onderbroken openbare lijst opnieuw worden ingelezen. Hiervoor worden geen persoonlijke zoektermen herhaald of downloads gestart. Gebruik **Bronnen verversen** voor een handmatige poging. Bij een handmatige verversing wordt de gewone korte paginacache overgeslagen. Een serverlimiet blijft gelden.

## Waar komen titels en beelden vandaan?

- De openbare bronvermelding, uitgave, bestandsnaam en systeemcode blijven de basis. De app kan taal, regio, versie en andere gegevens uit titels of de uitgave halen.
- Voor 85 systemen kan DuoShop op aanvraag een [Libretro-titellijst](https://github.com/libretro/libretro-database) lezen. De controle las 62 No-Intro-lijsten met 78.395 uitgaven en 23 Redump-lijsten met 61.126 uitgaven. Een DAT-vermelding is een naslaggegeven.
- De aanvullende informatie komt waar beschikbaar van BlueRoms, [LaunchBox Games Database](https://gamesdb.launchbox-app.com/) en [Libretro Thumbnails](https://docs.libretro.com/guides/roms-playlists-thumbnails/). 97 systemen hebben in de app een LaunchBox-platformcode. De werkelijke match is afhankelijk van titel, platform, uitgave en de actuele bron. Bij arcade kan een bijbehorende promotieflyer als beeld dienen als de voorzijde ontbreekt.
- De app controleert host, pad, beeldtype, bestandsgrootte en afmetingen. Een ongeldige afbeelding, minuscule lichtkrant of tekstpagina wordt overgeslagen. Publieke diensten kunnen limieten of tijdelijke storingen hebben.

## Hoe kies ik een Amerikaanse uitgave?

Kies **Instellingen › Downloads & bronnen › Regio-voorkeur › USA**. Laat de tijdelijke winkelinstelling **Filters › Regio** op **Alle regio's** staan. Met een ander tijdelijk filter gebruik je die regio zolang het filter actief is. Een nieuwe vaste voorkeur wist een eerder ingesteld, afwijkend regiofilter.

Open een spel en kies **Andere bestanden**. Eén tegel kan meerdere uitgaven per bron hebben. De eerste regel toont regio, bron en waar bekend formaat, versie en grootte. Daaronder staat de naam van de vermelding. Controleer die vóór je op de rij tikt. Tikken of bevestigen met A start de download van die versie. De keuze geldt ook bij pauzeren en hervatten. Bladeren en teruggaan veranderen de wachtrij niet.

| Aanduiding | Wat je kunt doen |
| --- | --- |
| **USA × 4** | Vier vermeldingen noemen USA. Bij dezelfde speluitgave gaan versies met alleen USA voor op versies met meerdere regio’s. |
| **USA · ?** | Geen bevestigde USA-uitgave en een bron is onvolledig. Open de lijst opnieuw om de ontbrekende gegevens op te vragen. |
| **USA · niet beschikbaar** | Geen gecontroleerde vermelding noemt USA. Kies zelf een alternatief of ga terug. |
| **Regio ?** | De aanbieder geeft geen bruikbaar regiokenmerk. De app rekent het bestand niet mee als Amerikaanse uitgave. |

Het aantal achter **Andere bestanden** verschijnt wanneer de controle klaar is en meer dan één bestandsoptie bekend is. Je kunt de lijst al openen als er nog geen getal staat. Een lange lijst kan ook meerdere aanbieders van dezelfde versie bevatten.

Een taal zoals Engels of Nederlands zegt niets over het land van uitgave. DuoShop zoekt een hoes bij de gekozen uitgave en bewaart die apart per regio. Bij **Algemene spelhoes** komt de afbeelding van de titel en is de regio van de hoes onbevestigd. Lees de regio op de downloadknop en bij de bestandsnaam. Een label **World** kan speelbaar zijn op jouw apparaat, maar bewijst geen aparte Amerikaanse versie. Twee identieke tegeleigenschappen uit verschillende bronnen kunnen hetzelfde spelbestand beschrijven. De teller geeft keuzemogelijkheden aan, geen aantal gegarandeerd werkende servers.

De app vraagt de bestandslijsten van ROMSFUN, RomsPure en HexRom op bij de geselecteerde titel. Bij BlueRoms kunnen meerdere duidelijk herkenbare uitgaven in een reeds bekende bestandslijst ook apart verschijnen. Internet Archive en bronnen met afzonderlijke bestandskaarten leveren hun eigen uitgaven. Bij een handmatige keuze controleert de app de vermelding opnieuw waar de bron dit ondersteunt. Is de bestandskeuze intussen gewijzigd, open het spel dan opnieuw. Alleen een klik op een titel of het bekijken van de lijst start geen overdracht.

Bij overeenkomstige bestandsnamen met dezelfde regio, taal, revisie en indeling kun je onder **Kies bron** alle aanbieders bekijken. Verschillende bekende controlesommen houden vermeldingen uit elkaar. Een overeenkomst in de metadata garandeert geen identieke inhoud. De wachtrij bewaart een afzonderlijk nummer per opdracht. Bij oude opdrachten zonder bestandsinformatie hanteert de app de ruimere herkenning op titel en systeem.

## Wat gebeurt er na Download?

Ga naar **Instellingen › Downloads & bronnen › Downloadroute**. Pauzeer een actieve download voordat je de route wijzigt.

| Keuze | Gedrag |
| --- | --- |
| Automatisch | De standaardroute probeert eerst de passende rechtstreekse HTTPS-bron. Een gekoppeld TorBox-account kan als reserve dienen. |
| Direct (Turbo HTTPS) | De automatische reserve staat uit. Expliciete keuzes voor TorBox blijven mogelijk. |
| Alleen via TorBox | Alleen geschikte aanbiedingen via TorBox kunnen starten. Een oude rechtstreekse opdracht, een tijdelijke overdracht of een DLC mag deze beperking niet omzeilen. Zonder bruikbare route stopt de app. Deze keuze zet eerder toegevoegde taken niet om. |

Een oudere voorkeur met de waarde `torbox` en een onleesbare routevoorkeur worden voorzichtig als **Alleen via TorBox** behandeld. Taken met een onbekende methode worden geblokkeerd. Controleer bij twijfel je route voordat je hervat.

De keuze gaat over spelbestanden. DuoShop gebruikt de gekozen catalogi nog steeds om namen, versies en afbeeldingen op te vragen. Een willekeurige directe bron kan niet automatisch in een TorBox-opdracht worden omgezet. Een opdracht die onder **Alleen via TorBox** is gemaakt, behoudt die beperking als je de algemene voorkeur later wijzigt.

De standaardroute kan een passende directe bron gebruiken. PS2 CHD gebruikt CHD, andere bronnen bieden onder meer ZIP en 7Z. Een gekoppeld TorBox-account is optioneel als automatische reserve. Bij **Andere bestanden** kies je expliciet één bron en uitgave. Een handmatig gekozen BlueRoms-bestand loopt via TorBox, ook als je de automatische reserve hebt uitgezet. **Alleen via Wi-Fi** regelt de bestandsoverdracht. Gebruik uitsluitend spellen waarvoor je toestemming hebt.

De directe route controleert de HTTPS-bestemmingen, omleidingen en bestandsantwoorden. Bij gesplitste overdrachten controleert de app de begin- en eindposities, totale grootte en lengte van HTTP-deelantwoorden. Een sterke ETag wordt waar mogelijk met `If-Range` meegestuurd. Bij een afwijkend bestand of ongeldige deelrespons stopt de overdracht. Een server zonder versiekenmerk biedt minder zekerheid dan een server met een sterke ETag. Nieuwe hervatgegevens gebruiken een vingerafdruk van de bestandsidentiteit. De app kan ook oude hervatgegevens lezen.

Een tijdelijke fout of serverlimiet kan een wachttijd opleveren. De app probeert een controlepagina of blokkade niet als een lijst of spel te behandelen. Onder **Downloads** kun je de wachtrij volgen, een taak pauzeren of hervatten. Android kan het achtergrondproces beëindigen. De wachtrij, vrije opslagruimte, maptoegang en ondersteuning voor deelantwoorden bepalen of je kunt doorgaan.

**Downloadkwaliteit** bewaart alleen lokale aantallen per ingebouwde bron of de verzamelroute TorBox. Een geslaagde overdracht telt na opslag, een herkenbare bronfout apart. Pauzeren, afbreken en opslagproblemen zijn geen bronfouten. De snelheid is een gewogen schatting op basis van recente geslaagde overdrachten vanaf 256 KiB en 250 ms. Bij het wissen van deze statistiek blijven de bestanden en de wachtrij staan. **Bronnen testen** controleert of catalogi reageren.

## ROM-mappen en bibliotheek

Kies **Instellen** in de winkel of open **Instellingen › ROM-mappen**. Ontbreekt bij de eerste download nog een map, dan stelt DuoShop deze vraag op dat moment. Een al gestarte opdracht wordt na een geslaagde keuze hervat.

### Je hebt al een verzameling

Kies **Mijn mappen herkennen** en geef Android toegang tot de map met je consoles. De naam van die map hoeft geen `ROMs` te zijn. Duidelijke keuzes worden direct opgeslagen. Als twee mappen bij hetzelfde systeem passen, kies je de bestemming. Via **Later instellen** kun je een twijfelgeval open laten. Voor die console blijft een veilige keuze nodig voordat de app er bestanden kan opslaan.

- DuoShop kijkt ook in veelgebruikte indelingen zoals `Emulation/roms` en `ES-DE/ROMs`. Bij meerdere mogelijke verzamelingen krijg je een keuze. Heb je per ongeluk één console geselecteerd? Kies in Android één niveau hoger. DuoShop kan zelf geen toegang tot de bovenliggende map nemen.
- Namen als `03 - Nintendo DS [NDS]` worden herkend. Bij onduidelijke namen kijkt DuoShop lokaal naar de extensies van bestanden. De app opent hiervoor geen spellen of archieven. Twee eenduidige bestanden van hetzelfde systeem kunnen een onbekende map herkenbaar maken. Eén bestand volstaat alleen met een passende naamaanwijzing. Gemengde formaten, ZIP en ISO zijn op zichzelf onvoldoende.
- De extra controle is begrensd tot 32 mappen en 256 items per map. DuoShop begint na ongeveer 1,8 seconden geen nieuwe bestandscontrole meer. Een trage opslagprovider kan langer bezig zijn. Algemene locaties zoals Documents worden niet op deze manier doorzocht. Gebruik bij twijfel **Meer opties › Mappen aanpassen** of **Meer opties › Systeemmappen**.
- Na het instellen scant **Mijn mappen herkennen** de huidige locatie opnieuw. **ROM-map wijzigen** opent de keuze tussen herkennen en maken. De app verplaatst, hernoemt of wist geen bestaande spellen tijdens de inrichting. Zelf gekozen mappen hebben voorrang. Een verdwenen of tegenstrijdige koppeling kan een nieuwe keuze vereisen.

### Je wilt mappen laten maken

Kies **Laat DuoShop mappen maken** en selecteer waar `ROMs` mag staan. Geef Android toegang, bijvoorbeeld tot een eigen map onder `Documents` of op de SD-kaart. Android beperkt op recente versies het kiezen van onder meer de opslaghoofdmap en `Download`. [Android over gedeelde mappen](https://developer.android.com/training/data-storage/shared/documents-files)

Bij een nieuw profiel maakt DuoShop 103 standaardmappen voor 104 ondersteunde systemen. Neo Geo MVS en AES delen `neogeo`. Voor systemen zonder bekende map wordt geen naam verzonnen. Eigen systemen met een geldige map kunnen het aantal verhogen. Een bestaande `ROMs` wordt hergebruikt. Een bestand met die naam blokkeert aanmaken. Bij onderbreking kunnen al gemaakte lege mappen blijven staan. Kies de locatie opnieuw om de rest aan te vullen.

De namen en alternatieven volgen de [ES-DE-mappenlijst](https://github.com/retrogamecorps/ES-DE-Directories/tree/956e8d9eadbf787a16942fcc7edff0c30d075918/ROMs). Er bestaat geen naam die elke emulator of elk archief gebruikt. Dit zijn enkele voorbeelden.

| Systeem | Nieuwe map |
| --- | --- |
| Nintendo DS | `ROMs/nds/` |
| Nintendo 3DS | `ROMs/n3ds/` |
| Game Boy Advance | `ROMs/gba/` |
| GameCube | `ROMs/gc/` |
| Nintendo Switch | `ROMs/switch/` |
| PlayStation | `ROMs/psx/` |
| PlayStation 2 | `ROMs/ps2/` |
| Mega Drive | `ROMs/megadrive/` |

- Bestaande schrijfwijzen zoals `NDS` blijven behouden. Een bekende alternatieve map zoals `Genesis` wordt voor Mega Drive gebruikt als er nog geen `megadrive` is. Een afwijkend benoemde map kun je via **Systeemmappen** zelf koppelen. Die keuze gaat voor bij het opslaan.
- **ROM-mappen › Alleen mijn systemen** is standaard uit. Zet deze optie aan om alleen systemen uit herkende submappen te tonen. De winkel maakt dan geen ontbrekende mappen aan. Een expliciete voorkeur uit een vorige versie blijft gelden. Ook handmatig verborgen consoles blijven verborgen.
- Bij een dubbelzinnige naam, een gelijknamig bestand of ontbrekende toegang stopt de app. Koppel bij een vervangen SD-kaart de map opnieuw. De app hernoemt of verplaatst geen bestaande mappen.

[De twee knoppen](screenshots/rommap-0.9.1.6.png) · [De gekozen ROM-map op een telefoon](screenshots/rommap-klaar-0.9.1.6.png)

Met **Instellingen › ROM-mappen › ZIP uitpakken** kies je wat er na het downloaden gebeurt. Bij **Meer opties › Systeemmappen** kun je per systeem een uitzondering kiezen. Ook als je een ZIP of 7Z bewaart, controleert DuoShop bij systemen met losse spelbestanden of de inhoud bij de console en gekozen uitgave past. Een bekende controlewaarde voor het spel wordt over het bestand binnen het archief berekend. Naamloze arcadechips krijgen geen verzonnen regio. Bestanden zonder regio-informatie geven geen zekerheid over de regio. De controles bewijzen niet dat een spel in elke emulator werkt.

ZIP en 7Z worden alleen waar ondersteund en volgens je voorkeur uitgepakt. Systemen die het archief nodig hebben, zoals Sega Model 2 en Model 3, houden het archief intact. Beperkte ZIP64-ondersteuning, native 7-Zip-JBinding voor ARM64 en x86-64 en een Java-terugval zijn aanwezig. Beschadigde, risicovolle of te grote archieven kunnen worden geweigerd. Bij bekende bestandsgrootte controleert DuoShop ruimte voor tijdelijke opslag en het doel. Delen die één volume, dan telt de app beide op en trekt ze al bruikbare tijdelijke bytes af. Bij uitpakken volgt een controle met de werkelijke benodigde ruimte. Android kan de [beschikbare ruimte](https://developer.android.com/reference/android/provider/DocumentsContract.Root#COLUMN_AVAILABLE_BYTES) op een SD-kaart soms niet melden. De schatting is geen reservering. Een volle of weggevallen kaart kan een download alsnog onderbreken.

De bibliotheek leest lokale spellen, bijbehorende schijfdelen en waar passend `.m3u`-speellijsten. Onbereikbare kaarten worden tijdelijk verborgen. Bij een wisseling van kaartstatus bewaart DuoShop de laatst volledige index. Een later aangesloten, lege kaart wordt ook als leeg opgeslagen.

## Updates en DLC

Open **Bibliotheek › Spel bekijken in winkel**. DuoShop koppelt het lokale spel aan de juiste console en titel in de winkel. Waar nodig zoekt het gericht bij ingeschakelde bronnen die losse uitbreidingen ondersteunen. Een hoes of lokale titel alleen zegt niets over het online aanbod. Controleer de uitgave, regio en versie voor je iets kiest. Bij een storing kun je de controle herhalen.

Onder **Update- & DLC-map** bij het systeem of het spel kies je tussen twee mogelijkheden.

1. Bij **Per spel in de hoofdmap** komen basisspellen in de normale consolemap. Bij het starten van de eerste uitbreiding maakt DuoShop de systeemmap, spelmap en beide submappen aan in de aparte boom. Het voorbeeld gebruikt de Switch.
2. Bij **Zelf een map kiezen** selecteer je via Android een afzonderlijke map voor de uitbreidingen van dit systeem. Die keuze gaat voor. Bij verloren toegang vraagt de app om een geldige bestemming.

```text
ROMs/
├── switch/
│   └── Voorbeeldspel.nsp
└── Updates en DLC's/
    └── switch/
        └── Voorbeeldspel/
            ├── Updates/
            └── DLC's/
```

DuoShop ondersteunt deze mapkeuze voor Switch, 3DS, Wii U, PS3, PS4, PS Vita, PSP en Xbox 360. Ondersteuning voor opslag is geen garantie dat er losse bestanden voor jouw spel bestaan. De mapnamen blijven gelijk in elke menutaal. Het eerdere **Binnen switch aanmaken** vervalt. Nieuwe automatische opslag gebruikt de indeling hierboven. Eerder gekozen persoonlijke mappen blijven gekoppeld. De app zoekt ook naar herkenbare oude bestanden onder `_addons` of de consolemap en verplaatst ze niet.

Laat de launcher de consolemap met basisspellen scannen. Koppel de aparte map met uitbreidingen niet als spelbibliotheek. De [compatibiliteitslijst van Cocoon](https://www.cocoon-shell.com/wiki/compatibility/) en [uitleg over emulatorinstellingen](https://cocoon-shell.com/wiki/emulator-setup/) beschrijven systemen en de koppeling met emulators. Of een emulator de update apart moet importeren, hangt af van die emulator. DuoShop slaat de bestanden op. De feitelijke installatie van DLC in een emulator blijft apart.

## Taal

Kies **Instellingen › Taal** of **Settings › Language**. De taalnamen blijven in hun eigen schrift zichtbaar. Je keuze werkt ook zonder internet en gaat mee in een instellingenback-up. Inhoud van een externe catalogus, namen van spellen, paden, bestandsnamen en Androids eigen bestandskiezer kunnen hun oorspronkelijke taal houden.

## Privacy, back-up en updates

**Instellingen › ROM-mappen › Meer opties › Back-up & herstel** exporteert favorieten en ondersteunde voorkeuren. Sleutels, Android-mapmachtigingen, lokale toewijzingen en de metingen van Downloadkwaliteit blijven buiten de back-up. Als je Alleen via TorBox hebt gekozen, kan herstellen van een back-up die keuze niet ongemerkt versoepelen. TorBox-inloggegevens worden via Android Keystore beschermd en horen bij de officiële API of de geverifieerde WebDAV-koppeling. Een openbare broncontrole gebruikt geen account.

Via **Instellingen › Updates › Controleren op updates** zoekt DuoShop naar de laatste stabiele release. De updater controleert project en eigenaar, de versietag, het bestand, de SHA-256 en de handtekening van de APK. Handmatig installeren kan via de [GitHub-release](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.6). Zie ook [het auditverslag](AUDIT-0.9.1.6.md) en [de tests](TESTS.md).
