# DuoShop 0.9.1.6 · controle van de uitgave

1 januari 2027 · `nl.duodeck` · versiecode 53 · minimaal Android 11

**77 geslaagde proeven met 16.431 controles.** Dezelfde controle kan op verschillende Android-versies of schermen voorkomen. De drie uitgangsversies tellen mee. De losse proeven met de Android-mapkiezer en het installeren via het updatemenu staan apart. [Aantallen en argumenten per proef](tests/audit-0.9.1.6.txt) · [Testinstructies](TESTS.md) · [Installaties](tests/update.txt)

SHA-256 van de geteste APK is `418117f33a0bddc518dddc51e0ebb1f1bc4fd1bc2e1c0f474942a8722e8f7d58`. De ondertekenaar is dezelfde als bij 0.9.1.5. Er zijn geen nieuwe appmachtigingen.

## Android-mapkiezer

In de winkel geeft **Instellen** twee knoppen. Dezelfde keuze staat bij **Instellingen › ROM-mappen** en bij de eerste download zonder ingestelde map. De bestandskiezer van Android blijft nodig om de locatie te kiezen en toegang toe te staan. [Android over toegang tot mappen](https://developer.android.com/training/data-storage/shared/documents-files)

<img src="screenshots/rommap-0.9.1.6.png" width="216" alt="De twee mapknoppen op een telefoon"> <img src="screenshots/mapvraag-0.9.1.6.png" width="216" alt="Twee Nintendo DS-mappen gevonden"> <img src="screenshots/rommap-klaar-0.9.1.6.png" width="216" alt="Instellingen na de eerste inrichting">

1. **Maken** — Op een verse, offline installatie de lege map `Documents/Spelcomputer` gekozen. Er kwam precies één submap `ROMs` met 103 verschillende namen. Alle namen op de schijf kwamen inclusief hoofdletters overeen met de 104 gekoppelde systemen. Neo Geo AES en MVS delen dezelfde bestemming. De aparte opslagproeven maten 1.144 en 1.241 milliseconden voor het aanmaken in de emulator. De online controle keek 183 vermeldingen in de [vastgelegde ES-DE-lijst](https://github.com/retrogamecorps/ES-DE-Directories/tree/956e8d9eadbf787a16942fcc7edff0c30d075918/ROMs) na. DuoShop kent in totaal 118 platforms.
2. **Herkennen en kiezen** — In de aparte testboom `Documents/ROMs` stonden de 103 normale mappen plus `Nintendo DS`, `GBA Specials` en `Pocket Classics`. Na selectie van `Documents` vroeg de app bij de twee DS-mappen om een keuze. `Nintendo DS` gekozen. Via **Meer opties › Mappen aanpassen** de lege map `GBA Specials` aan Game Boy Advance gekoppeld en `Pocket Classics` overgeslagen. Daarna `ROMs` zelf opnieuw geselecteerd. Na stoppen en heropenen bevestigde `folderReopen direct` de twee bestemmingen, de overgeslagen map en het vrijgeven van de eerdere bredere toestemming. Alle 106 mappen bleven staan.
3. **Opnieuw openen** — Voor `folderReopen created` op Android 11 is de bovenliggende map `Documents` gekozen voor het maken van `ROMs`. Bij herstart zijn toegang, de complete mappenlijst en vijf bestemmingen opnieuw gecontroleerd.
4. **Bij twijfel** — Extra proeven dekken twee mogelijke hoofdmappen, een te diep gekozen consolemap, nummering en fabrikantnamen, alleen lokaal bekeken bestandsextensies, gemengde of veranderde inhoud, een verdwenen locatie, dubbele namen en een bestand dat een map blokkeert. De scan leest hiervoor geen ROM-inhoud. Een niet-eenduidige map is geen geldige automatische bestemming.
5. **Eerste download** — Met een gesimuleerd resultaat van de mapkiezer en echte Android-maptoestemming kwam vóór de keuze geen downloadopdracht. Na de keuze volgde één gesimuleerde bestelling. De ZIP werd uitgepakt in `nds` en de bekende testbytes werden daar teruggelezen.

<img src="screenshots/mapkeuze-boven-0.9.1.6.png" width="432" alt="Boven staat het gevolg van de keuze"> <img src="screenshots/mapkeuze-onder-0.9.1.6.png" width="324" alt="Onder kies je de DS-map">

## Navigatie en bediening

- Op de telefoon staan alle zes categorieën in beeld. **Downloads & bronnen** ging van zeventien naar zeven opties. **Bronnen beheren** bevat de bronknoppen en de automatische verversing.
- Teruggaan uit spelinfo is gecontroleerd op Android 11, 15 en 16. De test bewaakt de rij en de pixelpositie. Verdwijnt de laadregel, dan mag de positie alleen verschuiven zover de pagina korter werd en uitsluitend aan het aantoonbare einde van de lijst. Dit verklaarde een verschil van 127 pixels op de telefoon. De fout op Android 11 waarbij de leespositie ook zonder krimp veranderde, is verholpen.
- Op Android 15 met 320 dp schermbreedte en 200% tekstgrootte konden de knoppen uit beeld raken. De nieuwe plaatsing en minimale aanraakhoogte zijn gemeten. Bij zeven risicovolle bevestigingen voert de eerste druk op bevestigen standaard de veilige terugactie uit. Expliciet kiezen voert de bedoelde testactie één keer uit.
- Op Android 16 zijn terugnavigatie, onderste bediening, omgewisselde schermrollen en verlies en herstel van het extra scherm tijdens een bevestiging getest. De activiteit en het tweede venster gebruiken de Android-terugkoppeling voor nieuwe versies. De oudere terugknop blijft bruikbaar.
- De taalcontrole vergeleek 2.025 vermeldingen in elk van de 21 woordenboeken met de APK. Ook de Nederlandse uitgangstaal en het wisselen van taal in de app zijn getest. Dit is geen taalkundige beoordeling door 21 moedertaalsprekers.

[Toegankelijke bediening in Android](https://developer.android.com/guide/topics/ui/accessibility/apps) · [Terugnavigatie](https://developer.android.com/guide/navigation/custom-back/predictive-back-gesture) · [Android 16](https://developer.android.com/about/versions/16/behavior-changes-16) · [Knoppenbalk in Android 15](https://github.com/aosp-mirror/platform_frameworks_base/blob/android15-release/core/java/com/android/internal/widget/ButtonBarLayout.java)

<img src="screenshots/instellingen-0.9.1.6.png" width="219" alt="Zes categorieën in Instellingen"> <img src="screenshots/downloads-onder-0.9.1.6.png" width="395" alt="De zeven downloadinstellingen op de Duo"> <img src="screenshots/bevestigen-0.9.1.6.png" width="180" alt="Veilige focus bij grote tekst">

## Downloads en opslag

- Voorheen kon een ZIP met uitsluitend een Europese versie toch worden opgeslagen voor een USA-opdracht wanneer uitpakken uitstond. Een extra proef reproduceerde dit. Nu worden platform, toegestane uitgave en een eventuele controlewaarde van het spel ook bij bewaren van ZIP en 7Z gecontroleerd. De tests controleren afwijzen, succesvol ongewijzigd bewaren en behoud van arcade-ZIP met ondoorzichtige chipnamen. Een bestandsnaam zonder regio bewijst geen herkomst.
- Mega Drive-bestanden met `.md` werden automatisch overgeslagen als documentatie. De regressieproef zet een synthetisch spel en een `README.md` in dezelfde ZIP. Alleen het spel hoort in de map. Naam en grootte van documenten zijn aanwijzingen, geen volledige formaatcontrole.
- De controle van de schrijfroutine gebruikte 12.583.009 bytes, verschillende leesgroottes en een onafhankelijke CRC32 na teruglezen. Er zijn zes herbruikbare overdrachtsbuffers plus de eerste leesbuffer. Extra proeven dekken korte antwoorden, onderbreken tijdens de laatste schrijfopdracht, onvoldoende ruimte, geen overschrijving, herstel van tijdelijke bestanden en onveilige namen. De Java-lezer voor 7Z begrenst het geheugen voor ondersteunde compressiemethoden.
- De ingestelde route **Alleen via TorBox** blijft gelden bij een oudere wachtrijopdracht, hervatten en terugzetten van instellingen. Oude expliciete TorBox-voorkeuren en onleesbare voorkeuren vallen terug op de strikte keuze. Een onbekende taakmethode mag niet starten. De publieke versie behoudt **Automatisch** als standaard voor nieuwe installaties. Die keuze kan direct via HTTPS downloaden. Zie [Downloadroute](BRONNEN.md).
- Een mislukte sleutelopslag herstelt de eerdere versleutelde voorkeur. De test gebruikt proefgegevens. Android-back-ups en toesteloverdracht zijn uitgesloten met de regels voor nieuwe en oudere Android-versies.

[Android over archiefpaden](https://developer.android.com/privacy-and-security/risks/zip-path-traversal) · [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/apidocs/org/apache/commons/compress/archivers/sevenz/SevenZFile.Builder.html) · [Android-back-ups](https://developer.android.com/about/versions/12/behavior-changes-12#backup-restore)

## Catalogi en zoekfunctie

De tien catalogi gaven antwoord bij een steekproef van twee pagina's en een zoekopdracht per bron. Op vier spelpagina's maakten de adapters 8, 10, 4 en 6 uitgaven zichtbaar. Bij de gecombineerde DS-proef waren er 16 groepen uit acht bronnen. Zeven groepen vermeldden USA, drie uitsluitend USA. Geen spelbestand is daarvoor gedownload. Dit is een momentopname van openbare informatie. De proef zegt niets over iedere titel of de kwaliteit en beschikbaarheid van een specifieke download.

- Lokale zoekproef met 3.000 kaarten en 56 opdrachten op een emulator. De mediaan bedroeg 0,789 ms en het 95e percentiel 1,233 ms. Dit betreft alleen de zoekbewerking.
- Bij 30.000 proefkaarten duurde vullen 4.507 ms. De brede zoekvraag duurde 19 ms en de specifieke 4 ms. Van 13 eerder online gevonden kaarten kwamen er 13 terug uit de index. Alleen vers bevestigde resultaten kregen een actieve downloadactie.
- De gesimuleerde archiefproef doorliep 6.001 titels in 101 pagina's met één metadata-aanvraag. Geen dubbele of overgeslagen resultaten. De inhoud van alle gekoppelde archieven is niet opnieuw online geïnventariseerd.
- De pakketcontrole vond 91 archieflijsten voor 69 systemen, 48.107 uitgavesleutels en 39.360 labels. Vijf van de 85 DAT-verwijzingen zijn online gecontroleerd met samen 27.611 vermeldingen.

## Bouw en beperkingen

Ondertekeningscontrole met één v3-ondertekenaar, 16 KiB-uitlijning van APK en native bibliotheken, negen ongewijzigde machtigingen en vergelijking van de geïnstalleerde APK op alle vier de profielen. De Windows-overdracht is met de lokale testserver beproefd. De drie oudere versies zijn afzonderlijk bijgewerkt. Ook de installatie vanuit het updatemenu van 0.9.1.5 is beproefd met nagebootste GitHub-antwoorden en de echte APK. Android meldde `nl.duodeck` als installer. De oude instrumentatie werd daarbij door het vervangen van het proces gestopt. Alle zes controles in het nieuwe proces slaagden.

De strenge Java-compilatie slaagde. De 424 gecompileerde appklassen uit die controle kwamen overeen met de bouw. Android Lint gaf **0 fouten en 55 waarschuwingen**.

| Melding | Aantal | Beoordeling |
| --- | ---: | --- |
| ViewConstructor | 28 | Deze weergaven worden door code gemaakt. Inflatie vanuit XML is niet getest. |
| ApplySharedPref | 12 | Op deze plekken wordt het resultaat van de schrijfactie of de volgorde van opslaan bewaakt. |
| ClickableViewAccessibility | 8 | Onder meer aanraakgebieden in getekende weergaven en listeners die bewegingen volgen. Volledige TalkBack-bediening is niet aangetoond. |
| UsableSpace | 5 | De controles gebruiken vrij beschikbare ruimte. Een opslagprovider kan aanvullende beperkingen hebben. |
| OldTargetApi | 1 | Deze editie bouwt voor Android 16, API 36. |
| UnusedAttribute | 1 | De terugnavigatie-instelling geldt vanaf Android 13. Oudere systemen gebruiken de eerdere afhandeling. |

Geen fysieke Retroid Pocket Duo, echte verwijderbare SD-kaart, persoonlijk spelaccount of live overdracht van commerciële spellen getest. De bestandstests gebruiken synthetische inhoud en nagebootste netwerkantwoorden. Gegevens van andere gebruikers, sleutels en spellen horen niet in het distributiepakket.
