# Bronnen, metadata en opslag in DuoShop 0.9.1.2

## Welke bron werkt voor mijn console?

Ga naar **Instellingen › Downloads & bronnen › Bronnen testen**. De controle gebruikt de ingebouwde cataloguskoppelingen. DuoShop test per ingeschakelde bron een zichtbare console. Internet Archive kan daarvoor meerdere gekoppelde lijsten lezen. Waar mogelijk gebruikt hij je huidige systeem, anders een ander zichtbaar systeem dat de bron ondersteunt.

- **OK** betekent dat de app bruikbare vermeldingen van het aangegeven systeem kon lezen. Duur en aantal gaan over die ene controle.
- De controle slaat uitgeschakelde bronnen over. Een bron zonder passend zichtbaar systeem kan worden overgeslagen.
- Tik bij uitval op de betreffende rij. Is de server overbelast, laat dan eerst de wachttijd verlopen. De test doet maximaal twee controles tegelijk. Na 20 seconden per controle (34 bij Internet Archive) of 48 seconden voor de reeks geeft de app de resterende status terug. Bij teruggaan stopt de controle.
- Op het tweede scherm bedien je de lijst. Boven zie je wat de gekozen regel betekent en hoe de andere bronnen ervoor staan. Op een telefoon staan de uitslagen direct in de lijst.

### Meting van 27 december 2026

De tien catalogi zijn ingebouwd. Je kunt ze afzonderlijk aan- en uitzetten. Elke combinatie in onderstaande tabel is minimaal één keer op Android gelezen. Internet Archive is opnieuw gemeten voor deze versie. De andere negen rijen zijn de metingen van 0.9.1.1 van dezelfde dag. De twee laatste kolommen tellen vermeldingen op de bemonsterde eerste pagina’s. De volgorde en inhoud van een pagina kunnen veranderen.

| Catalogus | Systemen | Vermeldingen | Geaccepteerde beeldadressen |
| --- | ---: | ---: | ---: |
| BlueRoms | 22 | 1.089 | 1.089 |
| ROMSFUN | 62 | 2.244 | 2.225 |
| HexRom | 36 | 425 | 417 |
| Edge Emulation | 45 | 427 | 427 |
| ConsoleROMs | 37 | 547 | 544 |
| Retrostic | 41 | 1.137 | 1.136 |
| PS2 CHD | 1 | 10 | 10 |
| MDK Arcade | 1 | 100 | 84 |
| RomsPure | 27 | 482 | 481 |
| Internet Archive | 85 | 6.613 | 5.933 |
| **Totaal** | **357 combinaties** | **13.074** | **12.346** |

De rijen overlappen en de vermeldingen kunnen verschillende versies van spellen bevatten. Samen beslaan de bronnen 104 systemen met een bekende ES-DE-map. Een geaccepteerd beeldadres doorstaat de adrescontrole. Geen van deze metingen garandeert toegang tot een spel of toestemming voor het gebruik ervan.

### Waarom zag ik maar 49 titels?

De oude selectie gebruikte een kleine groep lijsten. De eerste pagina telde bestandsvermeldingen, zodat meerdere regio's van hetzelfde spel minder zichtbare tegels opleverden. De nieuwe versie groepeert eerst de uitgaven per spel en systeem. De winkel toont per keer maximaal 60 van die titels. Op de telefoon laadt het volgende deel zodra je het einde nadert. Je kunt ook de teller gebruiken. Op de handheld blader je met de paginaknoppen.

- **Alle** doorzoekt bij Internet Archive de aangesloten systemen die in je selectie zitten. De instelling **Hoofdmap volgen**, een handmatig verborgen systeem of een filter kan je resultaat verkleinen. Kies een console om alleen die te doorlopen. Een actieve bron zonder koppeling voor jouw systeem kan daar niets tonen.
- Bij alleen Internet Archive en zonder extra filters zie je het aantal geladen titels en het totaal zodra het bekend is. In een gemengde lijst geeft **geladen** aan hoeveel titels tot nu toe verzameld zijn. Nog niet alle bronnen hoeven klaar te zijn. Verschillende vermeldingen van hetzelfde spel kunnen in één tegel zitten.
- De app heeft 178 koppelingen naar 173 openbare archiefitems, verdeeld over 85 systemen. Sommige items zijn voor meer dan één systeem bruikbaar. De [meetlijst](tests/archief-0.9.1.2.txt) bevat 42.869 gegroepeerde titels bij 78.818 bestandsvermeldingen. Het hele Internet Archive is veel groter. Afgeschermde items, ongeschikte bestandsformaten en onveilige paden vallen buiten deze selectie.
- Eerst zie je de beschikbare resultaten. Een fout bij één lijst laat bruikbare resultaten uit de andere lijsten staan. Controleer de melding en probeer later opnieuw. Een eerste brede zoekopdracht kan tientallen seconden duren.

## Waar blijft de lijst bij een storing?

De app bewaart recente openbare lijsten per bron en systeem op het apparaat. De laatst gelezen voorbeeldlijst kan bij een storing of een koude start meteen worden getoond. Tijdens het bijwerken blijft de gekozen titel zo mogelijk geselecteerd. Een mislukking bij één aanbieder laat de andere resultaten staan.

De offline systeembestanden zijn begrensd tot samen 16 MiB en maximaal 96 lijsten. Het snelle geheugen bewaart hoogstens 48 lijsten met samen 10.000 regels. Oudere systemen kunnen uit de cache verdwijnen. Alleen geschikte openbare beschrijvingen en identificatiegegevens worden hierin bewaard. Een offline regel bevat geen actieve downloadkandidaat, persoonlijke collectie, zoekopdracht, sleutel of tijdelijke bestandslink. Hoezen en andere beelddata hebben een afzonderlijke cache.

Voor Internet Archive bewaart de app daarnaast maximaal zes uur een lokale catalogusindex. Die bevat alleen geselecteerde openbare velden en geen volledige URL's, accountgegevens of zoektermen. De schijfruimte is begrensd tot 40 MiB. Een verouderde of beschadigde index wordt geweigerd. Android kan cachebestanden verwijderen. Een volledige online lijst en een eerder opgeslagen offline selectie kunnen verschillen.

Wanneer de app open is en Android weer een bruikbare internetverbinding meldt, kan een onderbroken openbare lijst opnieuw worden ingelezen. Hiervoor worden geen persoonlijke zoektermen herhaald of downloads gestart. Gebruik **Bronnen verversen** voor een handmatige poging. Bij een handmatige verversing wordt de gewone korte paginacache overgeslagen. Een serverlimiet blijft gelden.

## Waar komen titels en beelden vandaan?

- De openbare bronvermelding, uitgave, bestandsnaam en systeemcode blijven de basis. De app kan taal, regio, versie en andere gegevens uit titels of de uitgave halen.
- Voor 85 systemen kan DuoShop op aanvraag een [Libretro-titellijst](https://github.com/libretro/libretro-database) lezen. De controle las 62 No-Intro-lijsten met 78.395 uitgaven en 23 Redump-lijsten met 60.606 uitgaven. Een DAT-vermelding is een naslaggegeven.
- De aanvullende informatie komt waar beschikbaar van BlueRoms, [LaunchBox Games Database](https://gamesdb.launchbox-app.com/) en [Libretro Thumbnails](https://docs.libretro.com/guides/roms-playlists-thumbnails/). 97 systemen hebben in de app een LaunchBox-platformcode. De werkelijke match is afhankelijk van titel, platform, uitgave en de actuele bron. Bij arcade kan een bijbehorende promotieflyer als beeld dienen als de voorzijde ontbreekt.
- De app controleert host, pad, beeldtype, bestandsgrootte en afmetingen. Een ongeldige afbeelding, minuscule lichtkrant of tekstpagina wordt overgeslagen. Publieke diensten kunnen limieten of tijdelijke storingen hebben.

## Wat gebeurt er na Download?

**Dit project ondersteunt directe HTTPS-downloads.** De standaardroute kan een passende directe bron gebruiken. PS2 CHD gebruikt CHD, andere bronnen bieden onder meer ZIP en 7Z. Een gekoppeld TorBox-account is optioneel als automatische reserve. Bij **Andere bestanden** kies je expliciet één bron en uitgave. Een handmatig gekozen BlueRoms-bestand loopt via TorBox, ook als je de automatische reserve hebt uitgezet. **Alleen via Wi-Fi** regelt de bestandsoverdracht. Gebruik uitsluitend spellen waarvoor je toestemming hebt.

De directe route controleert de HTTPS-bestemmingen, omleidingen en bestandsantwoorden. Bij gesplitste overdrachten controleert de app de begin- en eindposities, totale grootte en lengte van HTTP-deelantwoorden. Een sterke ETag wordt waar mogelijk met `If-Range` meegestuurd. Bij een afwijkend bestand of ongeldige deelrespons stopt de overdracht. Een server zonder versiekenmerk biedt minder zekerheid dan een server met een sterke ETag. Nieuwe hervatgegevens gebruiken een vingerafdruk van de bestandsidentiteit. De app kan ook oude hervatgegevens lezen.

Een tijdelijke fout of serverlimiet kan een wachttijd opleveren. De app probeert een controlepagina of blokkade niet als een lijst of spel te behandelen. Onder **Downloads** kun je de wachtrij volgen, een taak pauzeren of hervatten. Android kan het achtergrondproces beëindigen. De wachtrij, vrije opslagruimte, maptoegang en ondersteuning voor deelantwoorden bepalen of je kunt doorgaan.

## ROM-mappen en bibliotheek

Kies één keer de map `ROMs` onder **Instellingen › Opslag en uitpakken › Hoofdmap**. Zodra je voor een console een spel downloadt, gebruikt DuoShop de bestaande systeemmap of maakt het de ontbrekende map aan. Bij het kiezen of scannen van een lege hoofdmap ontstaan dus geen lege mappen voor alle andere consoles.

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
- **Zichtbare platformen › Hoofdmap volgen** is standaard uit. Zet deze optie aan om alleen systemen uit herkende submappen te tonen. De winkel maakt dan geen ontbrekende mappen aan. Een expliciete voorkeur uit een vorige versie blijft gelden. Ook handmatig verborgen consoles blijven verborgen.
- Bij een dubbelzinnige naam, een gelijknamig bestand of ontbrekende toegang stopt de app. Koppel bij een vervangen SD-kaart de map opnieuw. De app hernoemt of verplaatst geen bestaande mappen.

[Opslag op de telefoon](screenshots/opslag-0.9.1.2.png) · [Automatisch aanmaken](screenshots/platformen-0.9.1.2.png) · [Beperken tot bestaande mappen](screenshots/hoofdmap-volgen-0.9.1.2.png)

ZIP en 7Z worden alleen waar ondersteund en volgens je voorkeur uitgepakt. Systemen die het archief nodig hebben, zoals Sega Model 2 en Model 3, houden het archief intact. Beperkte ZIP64-ondersteuning, native 7-Zip-JBinding voor ARM64 en x86-64 en een Java-terugval zijn aanwezig. Beschadigde, risicovolle of te grote archieven kunnen worden geweigerd. Vrije ruimte in de tijdelijke opslag én op het doel blijft nodig.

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

**Instellingen › Opslag en uitpakken › Back-up & herstel** exporteert favorieten en ondersteunde voorkeuren. Sleutels en Android-mapmachtigingen blijven buiten de back-up. TorBox-inloggegevens worden via Android Keystore beschermd en horen bij de officiële API of de geverifieerde WebDAV-koppeling. Een openbare broncontrole gebruikt geen account.

Via **Instellingen › Updates › Controleren op updates** zoekt DuoShop naar de laatste stabiele release. De updater controleert project en eigenaar, de versietag, het bestand, de SHA-256 en de handtekening van de APK. Handmatig installeren kan via de [GitHub-release](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.2). Zie ook [het auditverslag](AUDIT-0.9.1.2.md) en [de tests](TESTS.md).
