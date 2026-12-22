# DuoDeck 2.1 voor de Retroid Pocket Duo

**[Open de APK](dist/DuoDeck.apk)** · [Lokale overdracht vanaf Windows](Naar-Retroid.cmd) · [Voorbeeldpakket](assets/start.json) · [Testverslag](TESTS.md)

DuoDeck is een persoonlijke, Nederlandstalige catalogus voor eigen spellen en toegestane homebrew. Je kiest zelf de bronnen. Alleen je eigen TorBox-account verwerkt downloads. De app bevat geen ROM’s en start geen emulator.

![DuoDeck op twee Android-schermen](screenshots/duo.png)

## Installeren of bijwerken

Heb je DuoDeck 1.0 of 2.0 van deze pc al? Open de nieuwe APK, kies **Bijwerken** en laat de oude installatie staan. De ondertekening is gelijk en de bestaande bronnen, sleutels, mappen en favorieten blijven in de appgegevens.

1. **Op dezelfde vertrouwde thuiswifi** kun je op deze pc dubbelklikken op `Naar-Retroid.cmd`. Open op de Retroid de getoonde tijdelijke link of scan de QR-code met je telefoon en geef de link privé door. Kies bij meerdere netwerkadressen het adres van de pc op je thuisnetwerk.
2. Open `DuoDeck.apk` en kies **Installeren**. Geef zo nodig alleen de gebruikte browser of bestandsbeheerder tijdelijk toestemming voor installatie uit deze bron. Je kunt die na installatie weer intrekken.
3. Start DuoDeck en kies **Startpakket**. Je krijgt vijf open games en twee online catalogi. Een TorBox-account is pas nodig als je een bestand opvraagt.

Ook zonder wifi-overdracht kun je [DuoDeck.apk](dist/DuoDeck.apk) via USB naar Downloads kopiëren en op de Retroid openen. Alleen deze APK is nodig. `Tests.apk` is uitsluitend voor de testemulator.

De Windows-hulp gebruikt de aanwezige Python 3 met Tk en een meegeleverde lokale QR-bibliotheek. Na handmatig starten deelt deze alleen de APK gedurende maximaal tien minuten via een willekeurig lokaal HTTP-adres. Er is geen upload. Sluit het venster om eerder te stoppen. Gebruik dit uitsluitend op vertrouwde privéwifi. Windows Firewall of wifi-isolatie kan de koppeling blokkeren. Gebruik dan USB. [SHA-256 van het originele bestand](dist/DuoDeck.apk.sha256).

## Een spel bewaren

1. Selecteer een titel en open een versie. **Verder via TorBox** opent de koppeling of bevestiging. **Nog te controleren** betekent dat de bron een mogelijke link heeft. **Alleen info** betekent dat er geen bruikbare link is. **Mijn TorBox** zijn beschikbare bestanden uit je eigen bibliotheek.
2. Kies bij de eerste download **Met apparaatcode**. Open [tor.box/link](https://tor.box/link) op je telefoon en voer de getoonde code in. Of voer je persoonlijke API-sleutel uitsluitend lokaal in DuoDeck in. Na het koppelen verschijnt de gekozen titel opnieuw.
3. Controleer herkomst, licentie, versie en grootte. Kies **Naar TorBox** als je toestemming hebt. Een magnet met een hexadecimale btih-hash krijgt vooraf een gerichte cachecontrole. Bij een cachemisser wacht DuoDeck op TorBox. Een directe bestandslink is pas bevestigd na verwerking door TorBox.
4. Kies **één** bestand. Kies bij de eerste keer een lokale ROM-map voor het systeem, bijvoorbeeld `ROMs/GBA` op een SD-kaart. Controleer de map en grootte en druk op **Opslaan**. Een bestaand bestand blijft behouden.
5. Houd de app open tot de bevestiging verschijnt. **Select** of de paarse downloadknop opent de taak. Na onderbreking kun je de TorBox-status opnieuw opvragen of de lokale overdracht opnieuw starten. Er is één lokale taak tegelijk. Stoppen verwijdert niets bij TorBox.

Bij **Start → TorBox** kun je je account controleren, je eigen bibliotheek zichtbaar maken of de koppeling wissen. In **Start → ROM-mappen** kun je een andere bestemming instellen. Gebruik in je emulator dezelfde map. Bij **+** kun je zelf een magnet, directe HTTPS-bestandslink of lokaal `.torrent`-bestand kiezen.

## Beide schermen

Boven zie je de illustratie, titel, console, bron en acties. Onder blader je op de Duo door 5 × 3 spellen per pagina. Tik op een tegel om die te selecteren en nogmaals om de versies te openen. Lang indrukken opent direct. Veeg om te bladeren. Met de systeemnaam linksboven kies je een filter.

Als het hoofdscherm een venster toont, kun je ook op het andere scherm met de pijltjes een optie aanwijzen en met **Kiezen** of **Terug** bedienen. Bevestigingen gebruiken dezelfde knoppen op beide schermen. Tekst en sleutels voer je op het hoofdscherm in. De secundaire bediening toont geen invoer of koppelcode. In 2.1 blijft de gekozen rij in een keuzelijst ook na een tik op de pijltjes gemarkeerd. Eén druk op **A** kiest de zichtbare rij. Als er geen markering staat, wijs dan eerst met de D-pad een rij aan. Controleer het volgende venster voordat je een actie bevestigt.

Schakel zo nodig het tweede scherm in de Retroid-snelinstellingen in. Ga naar **Start → Schermen** voor automatisch detecteren, handmatig kiezen, omwisselen of één scherm. Bij schermverlies blijft de app op één scherm bruikbaar. De app gebruikt Android DisplayManager en een interactieve Presentation, met een tweede activiteit als alternatief op geschikte schermen. Android en de handheldfirmware bepalen welke schermen en aanraakgebeurtenissen beschikbaar zijn.

| Knop | Functie |
|---|---|
| D-pad | Door het raster bewegen. Omhoog vanaf de eerste rij opent de systeemkeuze. Omlaag vanaf de onderste bezette rij bereikt de knoppen. |
| ← → bij de knoppen | Zoeken, favorieten, eigen bestand, downloads en instellingen |
| L1 / R1 | Systeem of favorieten kiezen |
| L2 / R2 | Vorige of volgende pagina |
| A / B | Openen / terug, zoekopdracht of filter wissen |
| X / Y | Zoeken / favoriet aan- of uitzetten |
| Start / Select | Instellingen / downloads |

## Eigen bronnen

Ga naar **Start → Bronnen → Bron toevoegen → Plak een bronlink**. Plak bijvoorbeeld [Universal-DB](https://db.universal-team.net/data/full.json). Hetzelfde veld herkent een DuoDeck-pakket, losse catalogus en Torznab-URL. Of kies **Lokaal JSON-bestand** en open [start.json](assets/start.json). Controleer het overzicht vóór toevoegen. Een pakket met bekende bronnen slaat die over.

Tik in **Bronnen** op een bron om te controleren, in of uit te schakelen, te verwijderen of een aparte sleutel in te voeren. Gebruik bij een afgeschermde catalogus een eigen Bearer-sleutel. Voor Torznab voer je een eigen indexsleutel in en zoek je op een titel. Voor meer spellen kies je **Start → Meer resultaten laden**. Tik rechtsboven op een bronmelding voor details en opnieuw proberen. Met de controller kan dit ook via **Start → Bronnen → Bronmeldingen**. Bij uitval van beide catalogi blijven de vijf ingebouwde vermeldingen van het startpakket beschikbaar.

[Bronformaat, beperkingen, licenties en netwerkroute](BRONNEN.md) · [Broncode](src/nl/duodeck/) · [Bouwen en testen](TESTS.md)

## Opnamen van de Android 16-emulator

[Boven 1920×1080](screenshots/boven.png) · [Onder 1280×960](screenshots/onder.png) · [Bestandskeuze](screenshots/keuze.png) · [Menu met focus](screenshots/dialoog.png) · [Eén scherm](screenshots/enkel.png)

[Welkom](screenshots/welkom.png) · [Bronimport](screenshots/import.png) · [TorBox](screenshots/torbox.png) · [Pagina 3](screenshots/pagina3.png) · [Laatste pagina](screenshots/laatste.png) · [Offline](screenshots/offline.png)

## Vormgeving

De scheiding tussen spelbeeld en tegelraster is geïnspireerd op [Cocoon Shell](https://cocoon-shell.com/), [de openbare projectpagina](https://github.com/KansoMirai/CocoonFE/) en [een voorbeeld met twee schermen](https://pocketretrogamer.com/blog/cocoon-3-android-frontend-dual-screen). DuoDeck gebruikt een eigen beeldmerk en eigen, met beeldgeneratie gemaakte illustraties. Dit zijn herkenningsbeelden voor de winkel. Ze zijn geen officiële hoezen of screenshots van de spellen. Alle afbeeldingen zitten lokaal in de APK. Bij onbekende titels maakt DuoDeck een tegel met een pictogram, een eigen kleur, een patroon en de korte naam. Bij dezelfde verkorte naam op verschillende consoles verschijnt een systeemlabel.

De lettertypen Nunito, Lilita One en Racing Sans One zijn afkomstig van [Google Fonts](https://github.com/google/fonts/tree/main/ofl). De SIL Open Font Licenses staan bij de [assets](assets/) en in de APK.

DuoDeck 2.1 is onafhankelijk ontwikkeld voor persoonlijk gebruik en wordt lokaal geleverd. De fysieke Duo, een echt account, een particuliere Torznab-server en de overdracht op jouw wifi zijn nog niet getest.
