# Bronnen, metadata en opslag in DuoShop 0.9.1.1

## Welke bron werkt voor mijn console?

Ga naar **Instellingen › Downloads & bronnen › Bronnen testen**. De controle gebruikt de ingebouwde cataloguskoppelingen. Voor elke actieve bron vraagt de app één openbare lijst op. Waar mogelijk gebruikt hij je huidige systeem, anders een ander zichtbaar systeem dat de bron ondersteunt.

- **OK** betekent dat de app bruikbare vermeldingen van het aangegeven systeem kon lezen. Duur en aantal gaan over die ene controle.
- De controle slaat uitgeschakelde bronnen over. Een bron zonder passend zichtbaar systeem kan worden overgeslagen.
- Tik bij uitval op de betreffende rij. Is de server overbelast, laat dan eerst de wachttijd verlopen. De test doet maximaal twee controles tegelijk. Na 20 seconden per controle of 48 seconden voor de reeks geeft de app de resterende status terug. Bij teruggaan stopt de controle.
- Op het tweede scherm bedien je de lijst. Boven zie je wat de gekozen regel betekent en hoe de andere bronnen ervoor staan. Op een telefoon staan de uitslagen direct in de lijst.

### Meting van 27 december 2026

De tien catalogi zijn ingebouwd. Je kunt ze afzonderlijk aan- en uitzetten. Elke combinatie in onderstaande tabel is minimaal één keer op Android gelezen. De twee laatste kolommen tellen vermeldingen op de bemonsterde eerste pagina’s. De volgorde en inhoud van een pagina kunnen veranderen.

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
| Internet Archive | 20 | 1.116 | 1.116 |
| **Totaal** | **292 combinaties** | **7.577** | **7.529** |

De tabellen overlappen. Het gaat om 83 verschillende systemen. De 7.577 vermeldingen bevatten verschillende versies van spellen. Een geaccepteerd beeldadres voldoet aan de adrescontrole. Bij een aparte laadproef is voor alle tien bronnen minstens één afbeelding echt geopend en door Android gedecodeerd. De aantallen geven geen garanties over latere downloads, toestemming voor een spel of de volledigheid van een catalogus.

De startpagina gebruikt een selectie per bron. Internet Archive wordt bij een brede, ongefilterde startpagina overgeslagen. Kies een systeem of zoek gericht om deze bron mee te nemen. Sommige bronnen gebruiken alfabetische indexen en sommige tonen eerst een wisselende selectie. Bij doorbladeren krijgt elke actieve bron met vervolgresultaten een beurt. Een kortere pagina hoeft dus niet het einde van een lijst te zijn.

## Waar blijft de lijst bij een storing?

De app bewaart recente openbare lijsten per bron en systeem op het apparaat. De laatst gelezen voorbeeldlijst kan bij een storing of een koude start meteen worden getoond. Tijdens het bijwerken blijft de gekozen titel zo mogelijk geselecteerd. Een mislukking bij één aanbieder laat de andere resultaten staan.

De nieuwe systeembestanden zijn begrensd tot samen 16 MiB en maximaal 96 lijsten. Het snelle geheugen bewaart hoogstens 48 lijsten met samen 10.000 regels. Oudere systemen kunnen uit de cache verdwijnen. Alleen geschikte openbare beschrijvingen en identificatiegegevens worden hierin bewaard. Een offline regel bevat geen actieve downloadkandidaat, persoonlijke collectie, zoekopdracht, sleutel of tijdelijke bestandslink. Hoezen en andere beelddata hebben een afzonderlijke cache.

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

De [ES-DE-mappenlijst](https://github.com/retrogamecorps/ES-DE-Directories/tree/956e8d9eadbf787a16942fcc7edff0c30d075918/ROMs) bepaalt de bekende namen en alternatieven. Nintendo DS gebruikt `nds`. Voor een afwijkende indeling kies je per systeem een eigen map via de Android-mapkiezer. Bij verloren toegang of een vervangen SD-kaart kan het nodig zijn de map opnieuw te kiezen.

ZIP en 7Z worden alleen waar ondersteund en volgens je voorkeur uitgepakt. Systemen die het archief nodig hebben, zoals Sega Model 2 en Model 3, houden het archief intact. Beperkte ZIP64-ondersteuning, native 7-Zip-JBinding voor ARM64 en x86-64 en een Java-terugval zijn aanwezig. Beschadigde, risicovolle of te grote archieven kunnen worden geweigerd. Vrije ruimte in de tijdelijke opslag én op het doel blijft nodig.

De bibliotheek leest lokale spellen, bijbehorende schijfdelen en waar passend `.m3u`-speellijsten. Onbereikbare kaarten worden tijdelijk verborgen. Bij een wisseling van kaartstatus bewaart DuoShop de laatst volledige index. Een later aangesloten, lege kaart wordt ook als leeg opgeslagen.

## Privacy, back-up en updates

**Instellingen › Opslag en uitpakken › Back-up & herstel** exporteert favorieten en ondersteunde voorkeuren. Sleutels en Android-mapmachtigingen blijven buiten de back-up. TorBox-inloggegevens worden via Android Keystore beschermd en horen bij de officiële API of de geverifieerde WebDAV-koppeling. Een openbare broncontrole gebruikt geen account.

Via **Instellingen › Updates › Controleren op updates** zoekt DuoShop naar de laatste stabiele release. De updater controleert project en eigenaar, de versietag, het bestand, de SHA-256 en de handtekening van de APK. Handmatig installeren kan via de [GitHub-release](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.1). Zie ook [het auditverslag](AUDIT-0.9.1.1.md) en [de tests](TESTS.md).
