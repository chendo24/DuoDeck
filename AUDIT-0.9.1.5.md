# DuoShop 0.9.1.5 · ROM-mappen en downloadkeuzes

Gecontroleerd op 1 januari 2027 met twee geïsoleerde Android 16-emulators. De APK heeft versiecode 52. [Download de update](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.5) · [Gebruiksaanwijzing](ZO-BEGIN-JE.txt) · [Meetwaarden per proef](tests/audit-0.9.1.5.txt)

## Eén hoofdmap voor je verzameling

Bij de eerste download en onder **Instellingen › Opslag en uitpakken › Hoofdmap** kun je kiezen tussen het koppelen van een bestaande verzameling en het aanmaken van een nieuwe. Op een al ingesteld toestel kun je daar ook **Mappen koppelen** openen.

<img src="screenshots/rommap-0.9.1.5.png" width="235" alt="Kiezen tussen bestaande en nieuwe ROM-map"> <img src="screenshots/mapnieuw-0.9.1.5.png" width="235" alt="Voorvertoning van ROMs op de gekozen locatie"> <img src="screenshots/mapadvies-0.9.1.5.png" width="235" alt="Nintendo DS heeft twee kandidaten, GBA Specials en Pocket Classics wachten op een keuze">

### Nieuwe verzameling

In de Android-mapkiezer is `Documents/DuoShop` aangewezen. Bij het bekijken van de indeling bleef de locatie leeg. Na bevestiging zijn alle namen hoofdlettergevoelig vergeleken met [platforms.txt](assets/platforms.txt). Android gaf precies 103 mapnamen onder `Documents/DuoShop/ROMs` terug. Nintendo DS kreeg `nds`, 3DS kreeg `n3ds` en PlayStation kreeg `psx`. Neo Geo MVS en AES gebruiken dezelfde map. Na een volledige processtop waren alle koppelingen opnieuw beschikbaar.

De app vraagt via de [Android-mapkiezer](https://developer.android.com/training/data-storage/shared/documents-files) toestemming voor de gekozen locatie. Als de gebruiker de bovenliggende map aanwijst, blijft `ROMs` de grens voor het verzamelen en plaatsen van spelbestanden. Android kan de opslaghoofdmap en `Download` uitsluiten. Kies dan een beschrijfbare submap of een map op een SD-kaart.

### Herkenning en veranderende indeling

Voor de proef met een bestaande collectie zijn aan de 103 normale systeemmappen drie mappen toegevoegd. De onderstaande antwoorden zijn handmatig gekozen en na een koude herstart met `-e folderReopen direct` gecontroleerd.

| Voorbeeld op het apparaat | Reactie en resultaat |
| --- | --- |
| `nds` naast `Nintendo DS` | Beide blijven bestaan. DuoShop vraagt welke map nieuwe downloads krijgt. De keuze voor `Nintendo DS` bleef bewaard. |
| `GBA Specials` naast `gba` | De naam geeft een suggestie. De app vraagt om bevestiging voor het veranderen van de bestemming. Beide mappen bleven staan. |
| `Pocket Classics` | De map werd overgeslagen en blijft bereikbaar via **Overgeslagen**. |
| Andere locatie met dezelfde namen | Handmatige antwoorden gelden alleen binnen de gekozen verzameling. De app laat een vervallen keuze opnieuw controleren. |

<img src="screenshots/maptip-0.9.1.5.png" width="234" alt="Een voorstel met vraagteken voor Game Boy Advance"> <img src="screenshots/volg-0.9.1.5.png" width="234" alt="Drie keuzes na een upgrade, met 103 zichtbare platformen"> <img src="screenshots/hersteld-0.9.1.5.png" width="234" alt="Na bevestiging zijn alle 104 platformen weer zichtbaar">

De tweede proef begon op 0.9.1.3 met een al gekoppelde verzameling en **Hoofdmap volgen** aan. Na bijwerken bleef die voorkeur aan. De drie extra mappen vroegen om een keuze. Er waren 103 systemen zichtbaar totdat de dubbele DS-bestemming was opgelost. Daarna waren het er weer 104. Bij uitschakelen van een platform blijft die keuze gelden. Een afzonderlijk ingestelde systeemmap heeft voorrang voor het opslaan.

De volledige opslagproef maakt een eigen tijdelijke map binnen een specifiek aangewezen testlocatie. Android leest de gemaakte mappen en een synthetisch DS-testbestand terug. Ook de bibliotheek, de gescheiden update- en DLC-paden, een eerder overgeslagen map, een nieuwe naam na herlezing en het verdwijnen van een gekozen map worden gecontroleerd. De proef weigert buiten de gekozen Android-locatie te treden en weigert een gewoon bestand met de naam `ROMs`. Bij onderbreking mag de gebruiker de aanleg hervatten. Achtergebleven lege mappen worden daarbij hergebruikt.

Bij de bediening met de fysieke terugknop kon één druk twee keer naar het vorige menu gaan. De app handelt de toets eenmalig af en controleert of het actieve menu nog hetzelfde is. Een nieuwe proef met de [Android-terugactie](https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture), touch en de B-knop bracht de gebruiker weer één stap terug.

## Van bestandslijst naar wachtrij

De live proef gebruikte de opgeslagen USA-voorkeur, zonder tijdelijk regiofilter. De tien catalogi beantwoordden de geteste eerste pagina en zoekopdracht. De proef met alle acht DS-bronnen gebruikte één gevonden titel. De aantallen gaan over de meting op 1 januari 2027 en kunnen wijzigen.

| Proef | Resultaat |
| --- | --- |
| DS, ROMSFUN | 8 bestandsopties, waarvan 2 met USA |
| PS2, ROMSFUN | 10 opties, waarvan 2 met USA |
| PS2, RomsPure | 4 opties, waarvan 2 met USA |
| 3DS, HexRom | 6 opties, waarvan 2 met USA |
| DS, drie bronnen | 12 opties in 9 groepen, 4 met USA |
| DS, alle acht aangesloten bronnen | 20 opties in 16 groepen. Eerst 3 uitsluitend Amerikaanse, daarna de overige passende opties. 7 vermeldden USA. |

Met **Andere bestanden** en daarna **Kies bron** bleven alle opties bereikbaar. De bron, gekozen regio en versie bleven in de opdracht staan bij wisselen van afbeelding, pauzeren, hervatten en opnieuw proberen. Een algemene hoes krijgt een label. De proef wees een ZIP met uitsluitend Europese inhoud af bij een Amerikaanse keuze en las de geselecteerde testinhoud terug vanuit de Android-map.

De favorietenproef controleerde onder meer een eerste bron met alleen Europa, een tweede passende Amerikaanse aanbieding, teruggaan vóór de bevestiging en het overslaan van ongeschikte titels. Meerdere regio’s, revisies of schijven van hetzelfde spel kunnen apart in de wachtrij. Dezelfde herkenbare uitgave via een andere aanbieder wordt binnen de wachtrij samengenomen, behalve bij strijdige bekende controlesommen. Oude taken zonder bruikbare bestandsinformatie worden voorzichtig op titel en systeem behandeld.

<img src="screenshots/wachtrij-boven-0.9.1.5.png" width="510" alt="Boven toont de geselecteerde Amerikaanse uitgave en doelmap"> <img src="screenshots/wachtrij-onder-0.9.1.5.png" width="382" alt="Onder staan de Amerikaanse en Europese opdracht voor Night Flight apart">

## Tijd, ruimte en downloadroute

- In 12 meetparen voor 50 opdrachten daalde de mediaan van 185,5 ms bij apart bewaren naar 5 ms bij één gezamenlijke schrijfactie. Dit meet alleen de tijd voor het opslaan van de wachtrij op de emulator.
- De vrije ruimte voor tijdelijke bestanden en de doelmap wordt gecontroleerd. De app houdt rekening met een gedeeld opslagvolume en al bruikbare tijdelijke bytes. De omvang na uitpakken hoeft vooraf nog niet bekend te zijn. De test omvatte een volle doelmap, te weinig interne opslag, ontbrekende ruimtegegevens en een mislukte schrijfactie van de wachtrij.
- **Downloadkwaliteit** bewaart lokale tellers en een snelheidsschatting. De test maakte onderscheid tussen bevestigde opslag, bronfouten, pauzes, annuleren en een opslagfout.
- Standaard kan DuoShop direct via HTTPS downloaden. In **Alleen via TorBox** zijn rechtstreekse overdrachten geblokkeerd, ook voor eerder aangemaakte taken en uitbreidingen. Er waren geen netwerkverzoeken voor ongeschikte taken in de voorcontrole. De proef met een nagebootste TorBox-API en bestandsserver weigerde een omleiding naar een andere host. De app stuurde geen accountsleutel naar de bestandsserver. Zowel een los bestand als een ZIP is via die proefroute opgeslagen en op Android teruggelezen.

<img src="screenshots/routes-boven-0.9.1.5.png" width="510" alt="Boven staat het gevolg van de gekozen downloadroute"> <img src="screenshots/routes-onder-0.9.1.5.png" width="382" alt="De instelling Alleen via TorBox is ingeschakeld">

## Installatie

Op de tweede Android 16-emulator in vliegtuigstand is de update vanaf 0.9.1.3 en de lokale 0.9.1.4 afzonderlijk getest via `adb install -r`. De gegevensproef behield de regio, taal, favoriet, bronkeuze, index en gepauzeerde opdracht. De versiegebonden bestandskeuze uit 0.9.1.4 bleef intact.

De update vanuit de app is ook apart uitgevoerd. Een eerste proef liet zien dat herstel van een onderbroken speloverdracht een vers gecontroleerde APK kon wissen. De opruiming van oude installatiebestanden gebeurt nu op leeftijd bij de start. Het herstel van de wachtrij laat recente installatiebestanden met rust. De hertest gebruikte het echte menu van 0.9.1.3 en een lokaal nagebootste GitHub-release met de ondertekende 0.9.1.5. Na controle in de app en bevestiging in Android verving de installer het oude proces. De registratie van het oude testproces eindigde daarmee. De versie, de installer, de geïnstalleerde bytes en zes afzonderlijke controles op de bewaarde gegevens bevestigden de installatie.

<img src="screenshots/ota1-0.9.1.5.png" width="239" alt="DuoShop heeft versie, controlesom en ondertekening gecontroleerd"> <img src="screenshots/ota2-0.9.1.5.png" width="239" alt="Android vraagt de gebruiker expliciet om de update te bevestigen">

De teruggelezen installatiebestanden op beide emulators waren bytegelijk aan de geteste APK. Er zijn geen nieuwe appmachtigingen. SHA-256 van de APK is `48c043b6750c7b1558746da55cd367b3ef96ba12a7f5378e60277cf3b383002a`.

## Grenzen van de meting

De speloverdrachten gebruikten testantwoorden en synthetische bestanden. Er is geen commercieel spel opgehaald en er is geen persoonlijk TorBox-account gebruikt. Een zichtbare aanbieding garandeert geen werkende download of gebruiksrecht. Gebruik alleen bestanden waarvoor je toestemming hebt. Opslag op een fysieke SD-kaart en echte Retroid-hardware is niet beproefd. De taalanalyse controleert de structuur en aanwezigheid van 41.916 vertalingen. Er is geen onafhankelijke taalredactie uitgevoerd voor elke zin.

[Herhalen van de proeven](TESTS.md) · [Meer over bronnen en mappen](BRONNEN.md)
