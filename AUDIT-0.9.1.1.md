# DuoShop 0.9.1.1 · controle van bronnen, bediening en opslag

**27 december 2026 · Android 16 · versiecode 48**

Alle tien ingebouwde bronnen leverden leesbare catalogi op Android 16. In de eerste steekproef faalden vier van de dertig controles op zoeken en doorbladeren. Na de correcties slaagden dezelfde dertig controles. Op basis van deze metingen is de grootste resterende beperking dat 26 systemen afhankelijk zijn van één catalogus.

[DuoShop 0.9.1.1 op GitHub](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.1) bevat de geteste Android-update, de SHA-256 en het Windows-pakket met het interactieve bronoverzicht.

## Probeer dit als eerste

1. Pak op een computer het [Windows-pakket](https://github.com/chendo24/DuoDeck/releases/download/v0.9.1.1/DuoShop-Windows.zip) uit en open `dist/Bronscan-0.9.1.1.html`. Zet een bron uit om te zien wat er wegvalt. Zoek bijvoorbeeld op `nds` en klap Nintendo DS open. Het overzicht werkt zonder internet en verandert geen instellingen van de app.
2. Open in de app **Instellingen › Downloads & bronnen › Bronnen testen**. Je ziet per actieve bron welk systeem is gelezen, hoeveel titels de pagina gaf en hoelang de controle duurde. Kies een regel voor een nieuwe controle van één bron. De app test hier geen spelbestand.
3. Bij **Systemen** zie je het aantal actieve catalogi voor de console. Bij een ontbrekende bron maakt DuoShop onderscheid tussen bronnen die uitstaan, een titellijst en ondersteuning voor je eigen bestanden.

[APK](https://github.com/chendo24/DuoDeck/releases/download/v0.9.1.1/DuoShop.apk) · [SHA-256](https://github.com/chendo24/DuoDeck/releases/download/v0.9.1.1/DuoShop.apk.sha256) · [Windows-pakket met CSV-bestanden](https://github.com/chendo24/DuoDeck/releases/download/v0.9.1.1/DuoShop-Windows.zip) · [Meetgegevens](tests/meting-0.9.1.1.txt)

## Wat was stuk?

| Onderdeel | Wat ik op Android zag | Na de correctie |
| --- | --- | --- |
| ConsoleROMs | De tweede GBA-pagina herhaalde alle 16 titels | 16 nieuwe vermeldingen op de tweede pagina |
| Edge Emulation | De uitgelichte selectie had geen bruikbaar vervolg | De genummerde en alfabetische indexen werken mee. De GBA-proef gaf 49 nieuwe resultaten |
| Internet Archive | Doorbladeren stopte na de eerste selectie | De tweede pagina bij NES gaf 23 nieuwe resultaten |
| HexRom | Een zoekopdracht voor GBA vond niets wanneer het resultaat pas op een volgende algemene pagina stond | Eén passende treffer, met een begrensd aantal vervolgpagina’s |
| Retrostic | Verschillende schrijfwijzen van vervolgkoppelingen leverden een herhaling of te vroege stop op | Alleen hetzelfde domein en de verwachte volgende pagina worden gevolgd |
| PS2 CHD en MDK Arcade | Er konden titels midden in een lettergroep worden overgeslagen | PS2 bladert per pagina. MDK bewaart ook de positie binnen een letter |
| RomsPure | Bij Wii U werden kaarten met een afwijkende consoleaanduiding volledig weggefilterd | De beide gecontroleerde schrijfwijzen leveren nu hetzelfde platform op |
| ROMSFUN | Twee oude categorieën hadden geen inhoud | Lege verwijzingen voor Switch en Satellaview vervallen. Beide hebben nog een andere catalogus |
| Eén dienst faalt | Een mislukte of lege lijst kon een bruikbaar overzicht verdringen | De laatste bruikbare lijst blijft als offline informatie aanwezig. Andere bronnen kunnen doorgaan |
| SD-kaart wisselt tijdens opslaan | Een afwezige kaart kon haar laatste index kwijtraken. Na terugkeer met een lege kaart kon een oude vermelding blijven staan | Wijzigingen in kaartstatus krijgen een eigen schrijfronde. Twee gerichte regressietests slagen op beide Android-emulators |

Bij een nieuw scherm of een andere zoekopdracht stopt het oude werk. De app negeert late antwoorden. De tests controleren ook dubbel tikken, annulering tijdens een verzoek, lege zoekresultaten, time-outs en een gelijktijdige HTTP 503 bij één bron.

### Wat is er echt gelezen?

De hoofdscan las **292 van 292** geregistreerde combinaties van bron en systeem op Android. Elke meting vereiste bruikbare catalogusregels, het juiste systeem en een herkende kandidaat. De metingen zijn in fasen gedaan tijdens de correcties. De eindbuild herhaalde de brede steekproef van tien bronnen, de tien beeldproeven en afzonderlijk alle 26 systemen met precies één bron. De [meetgegevens](tests/meting-0.9.1.1.txt) zijn ontdaan van adressen en persoonlijke gegevens.

| Dekking | Resultaat |
| --- | ---: |
| Geregistreerde systeemcodes, inclusief Overig | 118 |
| Met een gekoppelde ES-DE-map | 104 |
| Met minstens twee ingebouwde bronnen | 57 |
| Met precies één ingebouwde bron | 26 |
| Met ES-DE-map en alleen een DAT-titellijst | 17 |
| Met ES-DE-map en alleen eigen bestanden | 4 |
| Zonder gekoppelde ES-DE-map | 14 |

**Voor de volgende uitbreiding** zijn Acorn Archimedes, Amstrad CPC, Atomiswave en FinalBurn Neo het meest aangewezen. Deze vier hebben al een map, maar nog geen aangesloten catalogus of DAT-lijst. Bij de 26 systemen met één bron rusten er 12 op ROMSFUN, 9 op Edge Emulation, 4 op Retrostic en 1 op BlueRoms. De andere zes aanbieders bieden overlap of verschillende uitgaven en formaten. Een tweede onafhankelijke, toegestane bron zou de beschikbaarheid beter beschermen. In deze versie zijn de tien bestaande aanbieders uitgebreid. Er zijn geen nieuwe externe diensten of accounts toegevoegd.

Nieuwe systemen zijn **Acorn BBC Micro**, **Sega Model 2** en **Sega Model 3**. Retrostic herkent nu veertien extra systemen en de nieuwe BBC Micro. Het aantal systemen met een catalogus ging van 77 naar 83. Alle actieve mapnamen en alternatieven zijn vergeleken met de [vastgelegde ES-DE-directories](https://github.com/retrogamecorps/ES-DE-Directories/tree/956e8d9eadbf787a16942fcc7edff0c30d075918/ROMs). Nintendo DS gebruikt `nds`.

De eerste pagina’s bevatten 7.577 vermeldingen met 7.529 geaccepteerde beeldadressen. Daarin zitten verschillende regio’s, uitgaven en dubbelingen tussen bronnen. Per bron is ten minste één afbeelding door Android geopend. Bij MDK Arcade vielen twee te kleine beelden af voordat de derde bruikbaar bleek. De [brontabel](BRONNEN.md) bevat de uitsplitsing per aanbieder.

De controle van [Libretro Database](https://github.com/libretro/libretro-database) las 85 van 85 titellijsten met samen 139.001 uitgaven. Dit zijn naslaggegevens. Voor aanvullende informatie zijn 97 LaunchBox-platformcodes ingesteld. De vijf proefmatches omvatten Chrono Trigger, Mario Kart DS, Daytona USA, Scud Race en Thrust. In alle vijf gevallen klopten platform en titel en waren beschrijving, datum, genre en een leesbaar beeld aanwezig. Voor [Daytona USA](https://gamesdb.launchbox-app.com/games/images/131808-daytona-usa) gebruikte de app een herkenbare arcadeflyer. Voor [Model 2](https://gamesdb.launchbox-app.com/platforms/details/88-sega-model-2) en [Model 3](https://gamesdb.launchbox-app.com/platforms/details/94-sega-model-3) wordt het systeem apart gecontroleerd.

## Zonder internet en na terugkeer

Bij een koude start met tien bronnen waren eerder 366 spellen op de startpagina en 193 DS-spellen opnieuw zichtbaar. In de eindbuild herstelde een koude start met vijf actieve bronnen op de Duo 89 van 89 DS-titels. Op de telefoon kwam de broncontrole na het uitzetten van wifi én mobiele data op **Geen netwerk**. Na opnieuw verbinden en één tik stonden alle vijf bronnen weer op groen.

De laatste liveproef met alle tien bronnen vergeleek het antwoord van elke aanbieder direct met zijn opgeslagen lijst. De startpagina gaf 366 van 366 terug, DS eerst 191 van 191, na handmatig verversen 193 van 193 en na vier vervolgstappen 328 van 328. Bij verversen wisselde de uitgelichte selectie van Edge Emulation alle tien uitgaven. De overlap met andere aanbieders verklaart waarom twee nieuwe metingen verschillende totalen kunnen geven. Bij automatisch herstel bleef de geselecteerde game op zijn plaats. Een geforceerde processtop kan de selectie op de eerste tegel zetten.

Dit gedrag volgt de principes van [Android voor offline gegevens](https://developer.android.com/topic/architecture/data-layer/offline-first) en [netwerkstatus](https://developer.android.com/develop/connectivity/network-ops/reading-network-state). Oude gegevens blijven herkenbaar als **Offline lijst**. Een verouderde vermelding kan geen download starten. Eerdere systeemlijsten hebben een begrensde bewaarruimte en kunnen na veel verschillende bezoeken worden vervangen.

## Bediening en vormgeving

- De titel staat onder de hoes. Ook bij lange namen blijft het verschil tussen uitgaven waar mogelijk zichtbaar. In een gemengde lijst helpt een klein systeemlabel. De bovenzijde houdt de grote weergave en de spelgegevens.
- De telefoon toont volledig passende consoletabs, grotere aanraakvlakken en een bladerknop. Het schuifteken staat in een eigen marge. Voor de aanraakvlakken zijn de [Android-richtlijnen voor aanraakdoelen](https://support.google.com/accessibility/android/answer/7101858?hl=en) gebruikt.
- Bij broncontrole laat het bovenscherm de status van de hele selectie zien. Onder kies je de bron. Tijdens het wegvallen van het tweede scherm bleef de laatste aangeklikte regel geselecteerd. In liggende éénschermmodus past de status naast de uitleg.
- De tests omvatten bediening met aanraking, D-pad en schouderknoppen, rotatie, donkere en lichte weergave en het omschakelen van de schermrollen. De afbeeldingen zijn echte schermafdrukken uit de emulator.

[Broncontrole op de twee schermen](screenshots/broncontrole-0.9.1.1.png)

Op een telefoon staan de uitslagen direct onder de naam van de bron. In Duo-modus toont het bovenste scherm de uitleg bij de geselecteerde regel.

## Prestaties op dezelfde emulator

Voor de zoekproef zijn 3.000 synthetische rijen, acht zoektermen en zeven herhalingen na twee opwarmrondes gebruikt. Elk van de twee varianten draaide in drie afzonderlijke processen op dezelfde telefoonemulator. Dit meet uitsluitend het lokaal filteren en rangschikken van al geladen rijen. Een eerste laadactie, netwerkreacties en het tekenen van het scherm vallen buiten deze meting.

| Proef | Mediaan per proces | 95e percentiel per proces |
| --- | --- | --- |
| Direct voor de zoekoptimalisatie | 63,58 / 65,24 / 63,43 ms | 68,85 / 71,35 / 68,82 ms |
| Na de zoekoptimalisatie | 0,69 / 0,67 / 0,66 ms | 1,14 / 1,10 / 1,10 ms |

Alle acht aantallen treffers bleven gelijk. De app hergebruikt de samengevoegde zoektekst zolang auteur, bestandsnaam en systeemgegevens gelijk blijven. Daarbij zijn ook 320 combinaties van tekens met de oorspronkelijke Unicode-verwerking vergeleken.

Voor tekenen is [Android frameprofilering](https://developer.android.com/topic/performance/vitals/render) gebruikt. Dezelfde 24 D-pad-stappen met vijf bronnen gaven eerst 4 haperende frames op 1.264. De eindbuild gaf in twee metingen 3 op 1.150 en 5 op 1.211. De variatie is te groot voor een algemene snelheidsclaim over het tekenen of de fysieke Retroid.

## Grenzen en veiligheid

- De app ondersteunt in deze projectversie rechtstreekse HTTPS-overdracht en een optionele TorBox-reserve. Een zelf gekozen BlueRoms-bestand loopt via TorBox. Zie [downloadroute en instellingen](BRONNEN.md). Deze ronde heeft geen echte spelbestanden van websites opgehaald en geen persoonlijk account gebruikt.
- De live controles toetsen catalogus, zoekresultaten, vervolgpagina’s, openbare beelden en metadata. Ze bewijzen geen gebruiksrecht, bestandstoegang, inhoud of beschikbaarheid bij de aanbieder. Voor daadwerkelijke overdracht en uitpakken zijn synthetische bestanden, nagebootste netwerkantwoorden en een echte Android-testmap gebruikt.
- De netwerklaag houdt rekening met de [TorBox-limieten](https://api-docs.torbox.app/docs/rate-limits) en [Retry-After](https://www.rfc-editor.org/rfc/rfc9110.html#section-10.2.3). Bij gedeeltelijke overdracht controleert de app de grenzen, grootte en versie van het antwoord en gebruikt hij alleen een sterke ETag voor [If-Range](https://www.rfc-editor.org/rfc/rfc9110.html#section-13.1.5). Vermelding van een tijdelijke bestandslink is niet nodig in nieuwe hervatgegevens. Blokkades en ongeldige doorverwijzingen geven een fout.
- Beide emulators draaien Android 16. Het gaat om gesimuleerde schermen, opslag en kaartwisselingen. De fysieke Retroid, een echte externe SD-kaart, batterijverbruik en een live TorBox-download zijn buiten deze controle gebleven.
- Voor publicatie is de updatecontrole getest met de toen gepubliceerde release. De nieuwe versie is in deze meetronde met dezelfde ondertekenaar via `adb install -r` geïnstalleerd en op beide emulators teruggelezen.

## Installatiebestanden

- `dist/DuoShop.apk` is de gecontroleerde update van 35.915.895 bytes. De bijbehorende SHA-256 is `e7c7d6cec587e785d2375643eab500b75d4c48aca78b6a7fef5f71f1a208721c`.
- [Windows-overdracht](https://github.com/chendo24/DuoDeck/releases/download/v0.9.1.1/DuoShop-Windows.zip) bevat de APK en controlesom, de instructies, de lokale overdrachtshulp en het offline bronoverzicht. Alle negen bestanden zijn na uitpakken vergeleken. De lokale HTTP- en QR-proef is opnieuw geslaagd vanuit de uitgepakte map.
- De [broncode van deze versie](https://github.com/chendo24/DuoDeck/tree/v0.9.1.1) bevat het bouwscript, alle Java-code, assets, testcode en opgeschoonde bronmetingen. De ondertekeningssleutel blijft buiten Git. Een aparte herbouw uit de broncodebundel met dezelfde lokale sleutel gaf dezelfde inhoud voor alle 148 APK-onderdelen. Vier tijdstempels in het ZIP-formaat verschilden, waardoor deze herbouw een andere APK-hash heeft. Gebruik voor installatie de hierboven genoemde APK.

Zie [de testmatrix en instructies](TESTS.md) en [de losse meetresultaten](tests/audit-0.9.1.1.txt).
