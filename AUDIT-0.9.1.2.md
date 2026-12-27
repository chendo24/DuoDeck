# DuoShop 0.9.1.2 · controle van de winkel en de bibliotheek

27 december 2026 · [Versie en meetwaarden](tests/audit-0.9.1.2.txt) · [Testinstructies](TESTS.md) · [Installeerbare update](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.2)

## Van 49 tegels naar een doorzoekbare catalogus

De oude eerste pagina was een selectie bestandsvermeldingen. Bij groeperen van edities bleven minder tegels over. Ook was maar een deel van de systemen gekoppeld. De nieuwe versie groepeert titels binnen ieder systeem voordat een pagina wordt geteld. Regio's en alternatieve versies blijven bereikbaar onder **Andere bestanden**. Op de telefoon laadt de winkel meer rijen zodra je het einde nadert. De teller en de bediening per pagina blijven beschikbaar.

| Controle | Uitkomst |
| --- | ---: |
| Systemen met Internet Archive | 85, voorheen 20 |
| Verschillende openbare Archive-items | 173 |
| Koppelingen van een item aan een systeem | 178 |
| Titels geteld per systeem, opgeteld | 42.869 |
| Bestandsvermeldingen over alle pagina's | 78.818 |
| Pagina's gecontroleerd | 758 |
| Nintendo DS | 4.993 titels |
| Game Boy Advance | 2.402 titels |
| Game Boy | 1.648 titels |

Zie de [metingen per console](tests/archief-0.9.1.2.txt). Een spel dat op verschillende consoles is uitgebracht, kan op elk systeem meetellen. De 173 items omvatten 127 lijsten en 46 afzonderlijk gekoppelde homebrew-items. Het aantal geeft dus ook geen aantal onafhankelijke websites aan. Een deel van de lijsten wordt voor meer dan één systeem gebruikt. De titels, bestandsnamen en groottes zijn uit catalogusgegevens afgeleid. Alleen openbaar leesbare metadata is onderzocht. Controleer voor elk bestand afzonderlijk de rechten, de uitgave en de beschikbaarheid.

### Welke zoekopdracht doet wat?

- Met **Alle** zoekt Internet Archive in de gekoppelde systemen die in de app zichtbaar zijn. Een persoonlijke selectie van platforms en **Hoofdmap volgen** blijven gelden. Een zoekopdracht op een gekozen console blijft tot die console beperkt. Terugschakelen naar **Alle** bewaart je zoektekst.
- DuoShop vraagt maximaal twee Archive-lijsten tegelijk op, geeft al tijdens het zoeken voorlopige resultaten en stopt verouderde zoekopdrachten. De uiteindelijke volgorde ligt vast. Een trage of uitgevallen lijst krijgt een eigen foutstatus. Opnieuw proberen hoeft de goed geladen lijsten niet weg te gooien.
- De app leest de [Internet Archive Metadata Read API](https://archive.org/developers/md-read.html). Een [Archive-item](https://archive.org/developers/items.html) kan veel bestanden bevatten. Alleen [zoeken op de titel van het item](https://archive.org/developers/search.html) zou die bestanden missen. De koppelingen staan in [ArchiveSets](src/nl/duodeck/ArchiveSets.java). Ongeldige, besloten en onbruikbare vermeldingen worden geweigerd.
- Een kleine lokale index bepaalt de volgorde waarin kansrijke lijsten aan de beurt komen. Ook lijsten zonder aanwijzing voor een treffer worden gecontroleerd. Alle 127 algemene lijsten blijven in aanmerking komen. Bij de 46 vast benoemde losse spellen volstaat voor een niet-passende naam de bekende titel. De hints zijn [reproduceerbaar](tests/archiefvolgorde.py) uit openbare itemmetadata.
- De tijdelijke schijfindex bewaart hoogstens 40 MiB aan geselecteerde velden, maximaal zes uur. Hij bevat geen volledige downloadlinks, zoekopdrachten of sleutels. De afzonderlijke offline lijst kan kleiner zijn. Een oude of beschadigde index mag geen actuele beschikbaarheid bewijzen.
- Bij de eerste opdracht `layton` op alle 85 systemen met lege cache kreeg de test na 4,45 s voorlopige treffers. Het duurde 89,64 s voor de 31 titels definitief geteld waren. Alle lijsten bleven bereikbaar. De herhaling met gevulde cache duurde 93 ms. Een brede zoekopdracht `super` gaf 1.526 titels op 26 pagina’s. De wachttijd hangt sterk af van netwerk en bron. Specifiek één systeem kiezen verkleint de eerste aanvraag.

### Kruiscontrole van de zoekresultaten

Met dezelfde 173 eerder opgehaalde metadata-antwoorden en de code uit de geïnstalleerde APK gaf de algemene bladerlijst opnieuw alle 42.869 titels en 78.818 bestandsvermeldingen. De vijf zoekproeven op **Alle** gaven telkens precies de som van de losse consoles, inclusief de proef zonder treffers. Dit was een lokale herhaling met vastgehouden bronantwoorden. Er zijn geen spelbestanden opgehaald.

### Andere bronnen

De [bronmeting](tests/meting-0.9.1.2.txt) bevat 357 combinaties over tien catalogi. Alle 104 systemen met een bekende ES-DE-map hebben minstens één koppeling. Van de 118 bekende platformen hebben er 14 geen gekoppelde ES-DE-map of catalogus. De tabel combineert de nieuwe Archive-proef met de brede meting van de andere negen bronnen op 0.9.1.1 van dezelfde dag. De [eindproeven](TESTS.md) specificeren welke openbare lijsten en beelden nogmaals zijn opgevraagd.

In een afzonderlijke Android-proef kwamen bij het teruglezen uit de offline opslag de 426 titels van het beginscherm en de 343 titels van de doorgeladen DS-lijst terug. De opgeslagen vermeldingen hadden geen actieve downloadlink. Op alle tien bronnen lukte het een eerste pagina, een vervolgpagina en zoekresultaten te lezen. Ook het decoderen van een voorbeeldbeeld per bron lukte. Bij MDK Arcade leverden de eerste twee kandidaten geen ondersteund beeld op, de derde wel. LaunchBox gaf passende metadata en afbeeldingen voor vijf controles op verschillende systemen.

De offline bronscan is op 384 en 1.240 pixels breed gecontroleerd. Op beide breedtes slaagden 33 controles voor filteren, zoeken, aan- en uitzetten, het uitklappen van de DS-gegevens en het terugzetten van de selectie. De filters in dit rapport wijzigen de app niet.

## Systeemmappen bij de eerste download

Bij het instellen of lezen van de ROM-hoofdmap maakt DuoShop geen consolemappen aan. Pas wanneer een spel voor die console wordt opgehaald, maakt de app de ontbrekende submap. De [mapnamen](BRONNEN.md#rom-mappen-en-bibliotheek) komen uit de [ES-DE-Directories-lijst](https://github.com/retrogamecorps/ES-DE-Directories/tree/956e8d9eadbf787a16942fcc7edff0c30d075918/ROMs). De 104 koppelingen en hun alternatieve namen zijn vergeleken met 183 mappen die een `systeminfo.txt` hebben. De gebruiker kan nog steeds een andere map per systeem kiezen.

Het oude standaardfilter kon een console zonder map uit de winkel houden, waardoor de eerste download onbereikbaar bleef. **Hoofdmap volgen** is nu een bewuste keuze. Een eerder expliciet aangezette instelling blijft aan. Wie de winkel tot bestaande mappen wil beperken, kan dat instellen bij **Zichtbare platformen**.

De [opslagproef](tests/PlatformChecks.java) begon met een lege Android-map. Voor Nintendo DS verscheen `nds`. Twee gelijktijdige opdrachten voor 3DS gaven één `n3ds`. Bestaande mappen `GBA` en `Genesis` bleven in gebruik. Een eigen Game Boy-map kreeg voorrang, een verborgen console kreeg geen map en een blokkerend bestand `snes` werd ongemoeid gelaten. Een tweede [proef via de winkel](tests/BlueRomsChecks.java) liet Android een ZIP met testdata opslaan en uitpakken. In de nieuwe map `gba` stond daarna alleen het te verwachten bestand. De test heeft de inhoud teruggelezen.

## Bibliotheek, uitbreidingen en voortgang

Een lokale vermelding kon alleen basisinformatie en een hoes hebben. De winkel reconstrueert de groep nu uit het actuele aanbod voor het juiste systeem. Zo nodig vraagt de app gerichte informatie op bij de ingeschakelde bronnen voor uitbreidingen. **Spel bekijken in winkel** toont dezelfde acties als de gewone winkelpagina, inclusief vindbare updates en DLC. Bij uitval kun je opnieuw controleren. De gecontroleerde voorbeelden gebruiken fictieve aanbiedingen, inclusief een gelijknamig spel op een andere console.

Voor [de nieuwe indeling](BRONNEN.md#updates-en-dlc) kiest de gebruiker een persoonlijke doelmap of automatisch indelen per spel in de ROM-hoofdmap. Bij de eerste uitbreiding voor een titel worden de twee submappen samen gemaakt. De oude indeling wordt nog herkend. Het wijzigen van de taal of de voorkeur verplaatst geen bestand. De app stopt als de gekozen opslag niet toegankelijk is.

Een Android-proef heeft met de [systeemmapkiezer](https://developer.android.com/training/data-storage/shared/documents-files) verleende toegang gebruikt voor het schrijven en teruglezen van kleine testbestanden. Het basisspel blijft op zijn eigen plaats. [Cocoon](https://www.cocoon-shell.com/wiki/compatibility/) en [ES-DE](https://gitlab.com/es-de/emulationstation-de/-/blob/master/USERGUIDE.md) hebben eigen regels voor de bibliotheek. Wijs de consolemap met basisspellen aan. Stel de extra map niet als spelbibliotheek in. Sommige emulators vereisen daarna een aparte import van de uitbreiding.

Dop past op de voortgangsstrook, ook als hij rent of zwaait. De bevestiging gebruikt een korte titel. De bestandsnaam blijft bij de details. De [lopende download](screenshots/dop-0.9.1.2.png) en de [finish](screenshots/dop-finish-0.9.1.2.png) zijn door de Android-weergave getekend met een gesimuleerde overdracht. Er is geen commercieel spel opgehaald.

## Taal

De taalkeuze staat onder **Instellingen › Taal**, in het Engels **Settings › Language**. De app begint in het Nederlands. Elke taal blijft in de eigen schrijfwijze vindbaar. De voorkeur staat in de lokale instellingen en kan in de instellingenback-up mee. De app laadt de gekozen taal op beide schermen en bij een volgende start. De app gebruikt een eigen taalkiezer, los van de [Android-systeemtaal](https://developer.android.com/guide/topics/resources/app-languages).

Gekozen op basis van de [Steam-enquête over taalgebruik bij spelers](https://store.steampowered.com/hwsurvey/-Steam?platform=combined), met regionale varianten samengenomen, zijn er 22 talen. Deze selectie geeft een indruk van het gebruik bij spelers op Steam. Het gebruik op Retroid of onder alle wereldtalen kan afwijken.

Nederlands, Engels, Tsjechisch, Deens, Duits, Spaans, Fins, Frans, Hongaars, Indonesisch, Italiaans, Pools, Braziliaans Portugees, Zweeds, Turks, Vietnamees, Russisch, Oekraïens, Thais, Koreaans, vereenvoudigd Chinees en Japans.

De Nederlandse tekst vormt de basis. De Engelse teksten zijn afzonderlijk geschreven. Voor de twintig aanvullende talen zijn handmatige vertalingen gecombineerd met lokale conceptvertalingen met [MADLAD-400](https://huggingface.co/google/madlad400-3b-mt), controles met [LaBSE](https://huggingface.co/sentence-transformers/LaBSE) en gerichte correcties. Deze modellen draaien uitsluitend tijdens de ontwikkeling. In de APK zitten lokale tekstbestanden. Geen enkele menutekst hoeft voor vertaling naar een server.

De [taalcontrole](tests/talen.py) controleert alle 40.992 regels op onder andere ontbrekende labels, dubbele sleutels, ongeldige tekens, gewijzigde getallen, productnamen en verpakkingsfouten. De [Android-test](tests/LanguageChecks.java) kiest elke taal in het echte menu en controleert onder meer een veilige terugknop, opslagpaden en controllerhulp. Niet alle zinnen zijn door moedertaalsprekers beoordeeld. Externe spelbeschrijvingen en systeemvensters hebben hun eigen taal. Speltitels, bestandsnamen en mapnamen moeten hun werkelijke schrijfwijze houden.

## Grenzen van de controle

Android 16 is getest op een geïsoleerde emulator. Een fysieke Retroid, een echte externe SD-kaart, de import in individuele emulators en abonnementen van gebruikers vallen buiten deze meting. Overdrachten, uitpakfouten en TorBox-antwoorden zijn getest met lokale testgegevens. De openbare bronnen kunnen na de meting wijzigen. De bestaande downloadinstellingen van deze projectversie staan beschreven bij [Wat gebeurt er na Download?](BRONNEN.md#wat-gebeurt-er-na-download).
