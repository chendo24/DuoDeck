# DuoShop 0.9.1.4 · bestandskeuze en regio

Op 1 januari 2027 gecontroleerd met de ondertekende app op Android 16. Bij **Regio-voorkeur › USA** staat een bevestigde Amerikaanse uitgave vooraan. Selecteer **Andere bestanden** om ook de andere regio’s en revisies per bron te bekijken. Voor een afwijkende versie is een bewuste keuze nodig.

## Waardoor kwam toch Europa in beeld?

- De zoekresultaten van sommige aanbieders zijn titelkaarten. De daadwerkelijke bestanden staan pas in een tweede lijst. DuoShop gebruikte de kaart als bestandskeuze. Eerdere zoeklogica kon een bron overslaan zodra er al een kaart van was of stoppen na drie treffers.
- De snelheid van een bron kon vóór de regio komen. Daarnaast kon de app de U van **EU** lezen als USA, of een taalcode verwarren met een land. **EU** telt nu als Europa. **(U)** en **NTSC-U** zijn Amerikaanse vermeldingen. **World**, **Canada** en een ontbrekende regio tellen niet als afzonderlijke USA-uitgave.
- De eerdere zoekaanvraag van RomsPure gaf tijdens de controle HTTP 403. De app gebruikt voor zoeken de openbare paginalijst van de aanbieder, beperkt tot de toegestane website, console en titel. De afzonderlijke bestandsdienst kan nog steeds weigeren.
- Een klaargezette link op titel of een verkeerde bijlage uit een archief kon de zorgvuldige selectie alsnog tenietdoen. De wachtrij bewaart bij een individuele versie de bestandskeuze en de regio. De controles gelden ook bij een hervatting, een bekende bestandsnaam in een omleiding, een taak met meerdere bestanden en het kiezen van een spel uit een ZIP of 7Z.

## Praktijkproef met openbare metadata

De bredere controle van de tien cataloguskoppelingen telde in totaal 167 zoekresultaten in de tien zoekproeven op de gekozen platforms. Dit betreft titelkaarten. Alleen de controle op spelniveau hieronder toetst de bijbehorende bestandskeuzes.

De tabel telt de beschikbare keuzes in de bestandslijsten. USA omvat ook uitgaven die meer dan één land noemen. Dezelfde versie kan bij verschillende aanbieders staan.

| Testtitel | Systeem | Bron | Opties | Met USA |
| --- | --- | --- | ---: | ---: |
| Professor Layton and the Curious Village | Nintendo DS | ROMSFUN | 8 | 2 |
| Tekken 5 | PlayStation 2 | ROMSFUN | 10 | 2 |
| Kingdom Hearts Re Chain of Memories | PlayStation 2 | RomsPure | 4 | 2 |
| Kingdom Hearts Dream Drop Distance | Nintendo 3DS | HexRom | 6 | 2 |

Met **alle acht ingeschakelde DS-bronnen** vond de app bij *Professor Layton and the Curious Village* **20 bestandsopties**. Drie vermeldden alleen USA en vier USA en Australië. Alle zeven stonden boven de Europese uitgaven. Er ontbrak geen bronantwoord.

| Bron | Bestandsopties | Alleen USA | USA en Australië |
| --- | ---: | ---: | ---: |
| ROMSFUN | 8 | 1 | 1 |
| RomsPure | 3 | 1 | 1 |
| Retrostic | 2 | 1 | 0 |
| Internet Archive | 2 | 0 | 1 |
| ConsoleROMs | 2 | 0 | 0 |
| Edge Emulation | 1 | 0 | 1 |
| HexRom | 1 | 0 | 0 |
| BlueRoms | 1 | 0 | 0 |
| **Totaal** | **20** | **3** | **4** |

De eerste berekening op de spelpagina kende alleen acht direct herkenbare bestandsregels. Daar kwamen twaalf regels uit de onderliggende lijsten bij. DuoShop toont het aantal pas na het controleren van de lijsten. De spelpagina en de geopende lijst gaven in de eindcontrole allebei 20. In de eerste keuzeregel vermeldde de bron een Amerikaanse uitgave met de code **(U)** en gebruikte de app een Nederlandstalige hoes bij de titel. De regio van een bestand staat los van de illustratie.

Bij het DS-spel verschenen met drie bronnen samen **12 keuzes**. ROMSFUN gaf er 8, RomsPure 3 en HexRom 1. De eerste twee noemden alleen USA, de volgende twee USA en Australië. Europa bleef handmatig bereikbaar. De teller **USA × 4** klopte met de lijst. In de eerste ROMSFUN-lijst stonden ook twee kioskvermeldingen en een gewijzigde uitgave. Die staan buiten de acht basisspelkeuzes.

De proef is uitgevoerd met alleen de vaste USA-voorkeur en ook met een actief USA-winkelfilter. De controller kon alle twaalf bestandsregels bereiken en het bovenscherm volgde de selectie. Het pijltje dat aangeeft dat er nog meer regels zijn, staat rechts bij de andere pijlen. De volledige bestandsgrootte bleef bij het bladeren leesbaar. Aanwijzen en teruggaan hebben geen spelopdracht aangemaakt. Met de drie ingeschakelde bronnen verscheen de Amerikaanse bestandskeuze na het openen van de al gevonden titel na 1.045 ms op de staande telefoon, na 914 ms op één liggend scherm en na 948 ms op twee schermen. Dit zijn afzonderlijke metingen op de emulator. De tijd verschilt per verbinding, cache en aanbieder. De eerste keuze kan er al zijn voordat de volledige lijst geladen is.

## Grenzen van de controle

- De online proef gebruikt titel- en bestandsmetadata. Er zijn geen commerciële spelbestanden opgehaald, geen accounts gekoppeld en geen fysieke apparaten aangepast. Beschikbaarheid van een bestandsserver, licentie, speelbaarheid en de werkelijke inhoud van een niet-opgehaald bestand zijn hiermee niet aangetoond.
- Een opgeslagen regiovoorkeur beperkt automatisch kiezen. Een expliciete andere keuze is toegestaan. Bronnen zonder landinformatie kunnen onder **Regio ?** staan. Het tijdelijke regioveld in het winkelfilter kan de vaste instelling voor het huidige overzicht vervangen.
- Per spel kijkt de app naar ingeschakelde, passende catalogi. Eerst komen bekende titelpagina’s aan de beurt. De zoekronde heeft een gezamenlijke wachttijd van negen seconden, maximaal drie zoekstappen per bron en maximaal 512 vermeldingen per gecontroleerde titelpagina. Websites met andere namen, afwijkende indelingen of een storing kunnen uitgaven missen. Succesvolle deelresultaten blijven staan. Bij een onvolledige controle kun je **Andere bestanden** opnieuw openen.
- De app controleert voor een specifieke keuze opnieuw de positie, omschrijving, het formaat en de vermelde grootte voor zover de bron die informatie geeft. Volledig verschillende releases achter dezelfde metadata zijn zo niet met zekerheid te herkennen. Een adres zonder herkenbare bestandsnaam of alleen een taalcode bewijst geen regio.
- De overdracht, bestandsomleidingen, TorBox-taken en archieven zijn met testantwoorden en zelfgemaakte testbestanden gecontroleerd. De Android-mapmachtiging en het lezen van de uitgepakte testinhoud zijn echt. Het oudere volledige brondossier van 28 december 2026 blijft afzonderlijk gedateerd.

[Meetoverzicht](tests/audit-0.9.1.4.txt) · [Testinstructies](TESTS.md) · [Gebruiksaanwijzing](BRONNEN.md)
