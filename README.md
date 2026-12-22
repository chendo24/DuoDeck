# DuoDeck 2.3 voor de Retroid Pocket Duo

**[Installeer DuoDeck 2.3 via de privérelease](https://github.com/chendo24/DuoDeck/releases/tag/v2.3)** · [Lokale overdracht vanaf Windows](Naar-Retroid.cmd) · [Voorbeeldpakket](assets/start.json) · [Testverslag](TESTS.md)

DuoDeck is een persoonlijke, Nederlandstalige catalogus voor eigen spellen en toegestane homebrew. Je kiest zelf de bronnen. Alleen je eigen TorBox-account verwerkt downloads. De app bevat geen ROM’s en start geen emulator.

![DuoDeck op twee Android-schermen](screenshots/duo.png)

## Installeren of bijwerken

Open op de Retroid de [release van 2.3](https://github.com/chendo24/DuoDeck/releases/tag/v2.3) en meld je zo nodig aan met je eigen GitHub-account met leestoegang. Open onder **Assets** het bestand **DuoDeck.apk**. De SHA-256 staat daar apart. De bronarchieven zijn bedoeld voor ontwikkelaars.

Heb je DuoDeck 1.0, 2.0, 2.1 of 2.2 van deze pc al? Open de nieuwe APK, kies **Bijwerken** en laat de oude installatie staan. De ondertekening is gelijk en de bestaande bronnen, sleutels, mappen en favorieten blijven in de appgegevens.

1. **Als alternatief op dezelfde vertrouwde thuiswifi** kun je op deze pc dubbelklikken op `Naar-Retroid.cmd`. Open op de Retroid de getoonde tijdelijke link of scan de QR-code met je telefoon en geef de link privé door. Kies bij meerdere netwerkadressen het adres van de pc op je thuisnetwerk.
2. Open `DuoDeck.apk` en kies **Installeren**. Geef zo nodig alleen de gebruikte browser of bestandsbeheerder tijdelijk toestemming voor installatie uit deze bron. Je kunt die na installatie weer intrekken.
3. Start DuoDeck en kies **Startpakket**. Je krijgt vijf open games en twee online catalogi. Een TorBox-account is pas nodig als je een bestand opvraagt.

Ook zonder wifi-overdracht kun je `DuoDeck.apk` via USB naar Downloads kopiëren en op de Retroid openen. Alleen deze APK is nodig. `Tests.apk` is uitsluitend voor de testemulator.

Gebruik voor de Windows-hulp het lokaal meegeleverde zipbestand of plaats de release-APK na het klonen in `dist/DuoDeck.apk`. De Windows-hulp gebruikt de aanwezige Python 3 met Tk en een meegeleverde lokale QR-bibliotheek. Na handmatig starten deelt deze alleen de APK gedurende maximaal tien minuten via een willekeurig lokaal HTTP-adres. Er is geen upload. Sluit het venster om eerder te stoppen. Gebruik dit uitsluitend op vertrouwde privéwifi. Windows Firewall of wifi-isolatie kan de koppeling blokkeren. Gebruik dan USB. [SHA-256 bij de release](https://github.com/chendo24/DuoDeck/releases/tag/v2.3).

## Acht bronnen in één keer

Kopieer `duodeck://packs/homebrew-plus` naar **Start → Bronnen → Bron toevoegen → Plak een bronlink** en kies **Toevoegen**. Je kunt op diezelfde plek ook direct **Homebrew Plus** kiezen. Vanuit een andere Android-app kan de exacte koppeling het overzicht openen. Er wordt nooit vanzelf een bron ingeschakeld of een spel opgehaald.

Bij de meting leverden zes makerselecties, OpenEmu en CHIP-8 Archive samen 103 combinaties van spel en systeem. Het startpakket groeide van 170 naar 273 tegels. Bij de makerselecties controleert **Nieuwste versie zoeken** desgewenst één GitHub-project. De twee overige indexen worden bij het verversen uitgelezen. Voor elke download is toestemming nodig en moet TorBox de link accepteren. [Bekijk de selectie en voorwaarden](HOMEBREW-PLUS.md) · [Pakketbestand](assets/homebrew-plus.json) · [QR-code](screenshots/homebrew-plus-qr.png) · [Schermen](screenshots/homebrew-plus.png)

## Een spel bewaren

1. Selecteer een titel en open een versie. **Verder via TorBox** opent de koppeling of bevestiging. **Nog te controleren** betekent dat de bron een mogelijke link heeft. **Alleen info** betekent dat er geen bruikbare link is. **Mijn TorBox** zijn beschikbare bestanden uit je eigen bibliotheek.
2. Kies bij de eerste download **Met apparaatcode**. Open [tor.box/link](https://tor.box/link) op je telefoon en voer de getoonde code in. Of voer je persoonlijke API-sleutel uitsluitend lokaal in DuoDeck in. Na het koppelen verschijnt de gekozen titel opnieuw.
3. Controleer herkomst, licentie, versie en grootte. Kies **Naar TorBox** als je toestemming hebt. Een magnet met een hexadecimale btih-hash krijgt vooraf een gerichte cachecontrole. Bij een cachemisser wacht DuoDeck op TorBox. Een directe bestandslink is pas bevestigd na verwerking door TorBox.
4. Kies **één** bestand. Kies bij de eerste keer een lokale ROM-map voor het systeem, bijvoorbeeld `ROMs/GBA` op een SD-kaart. Controleer de map en grootte en druk op **Opslaan**. Een bestaand bestand blijft behouden.
5. Op de Duo kan een bevestigde overdracht op de achtergrond doorgaan. **Select** of de paarse downloadknop toont de voortgang. Geef optioneel toestemming voor de melding met **Stoppen**. Die knop stopt de lokale overdracht en laat de opdracht bij TorBox staan.
6. Als de overdracht is onderbroken, open je **Downloads** en kies je opnieuw één bestand. DuoDeck gebruikt het bestaande taaknummer en vraagt na bevestiging een vers ticket aan. Lokale overdrachten beginnen dan opnieuw bij nul. Op Android 11–13 houd je de app tijdens het opslaan open.

Een groen vinkje op de tegel en **Op apparaat** betekenen dat er voor de titel een gecontroleerd bestand in de ROM-map staat. De app controleert de naam en grootte opnieuw bij terugkeer. Een andere versie van hetzelfde spel kan verschillen.

Bij **Start → TorBox** kun je je account controleren, je eigen bibliotheek zichtbaar maken of de koppeling wissen. In **Start → ROM-mappen** kun je een andere bestemming instellen. Gebruik in je emulator dezelfde map. Bij **+** kun je zelf een magnet, directe HTTPS-bestandslink of lokaal `.torrent`-bestand kiezen.

## Beide schermen

Kies **Start → Thema** voor **Licht**, **Donker** of **Systeem**. Standaard is de winkel licht. De keuze wordt lokaal onthouden. [Bekijk de donkere weergave](screenshots/duo-donker.png).

Boven zie je de illustratie, titel, console, bron en acties. Onder blader je op de Duo door 5 × 3 spellen per pagina. Tik op een tegel om die te selecteren en nogmaals om de versies te openen. Lang indrukken opent direct. Veeg om te bladeren. Met de systeemnaam linksboven kies je een filter.

Als het hoofdscherm een venster toont, kun je ook op het andere scherm met de pijltjes een optie aanwijzen en met **Kiezen** of **Terug** bedienen. Bevestigingen gebruiken dezelfde knoppen op beide schermen. Tekst en sleutels voer je op het hoofdscherm in. De secundaire bediening toont geen invoer of koppelcode. Sinds 2.1 blijft de gekozen rij in een keuzelijst ook na een tik op de pijltjes gemarkeerd. Eén druk op **A** kiest de zichtbare rij. Als er geen markering staat, wijs dan eerst met de D-pad een rij aan. Controleer het volgende venster voordat je een actie bevestigt.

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

Tik in **Bronnen** op een bron om te controleren, in of uit te schakelen, te verwijderen of een aparte sleutel in te voeren. Gebruik bij een afgeschermde catalogus een eigen Bearer-sleutel. Voor Torznab voer je een eigen indexsleutel in en zoek je op een titel. Voor meer spellen kies je **Start → Meer resultaten laden**. Tik rechtsboven op een bronmelding voor details en opnieuw proberen. Met de controller kan dit ook via **Start → Bronnen → Bronmeldingen**. Na een geslaagde online verversing kun je de laatst bewaarde bladerlijst ook offline doorzoeken. Onder **Bronnen** zie je per openbare bron hoe oud de gegevens zijn. **Offline info** bevat geen downloadlink. Kies **Verversen** of tik rechtsboven op **Details → Opnieuw** als je weer verbinding hebt. Bij uitschakelen of verwijderen wordt de kopie gewist. De vijf spellen uit het startpakket staan ook zonder eerdere verversing al in de lijst.

De kopie is beperkt tot Universal-DB, de geladen bladerpagina’s van Homebrew Hub, OpenEmu en CHIP-8 Archive. Een nieuwe geslaagde verversing van Homebrew Hub begint bij pagina één. Eigen JSON-pakketten met ingebouwde titels staan al lokaal. Andere externe catalogi, privébronnen en Mijn TorBox blijven online. [Technische keuzes en onderzoek](ONDERZOEK.md).

[Bronformaat, beperkingen, licenties en netwerkroute](BRONNEN.md) · [Broncode](src/nl/duodeck/) · [Bouwen en testen](TESTS.md)

## Opnamen van de Android 16-emulator

[Boven 1920×1080](screenshots/boven.png) · [Onder 1280×960](screenshots/onder.png) · [Bestandskeuze](screenshots/keuze.png) · [Menu met focus](screenshots/dialoog.png) · [Eén scherm](screenshots/enkel.png)

[Welkom](screenshots/welkom.png) · [Bronimport](screenshots/import.png) · [TorBox](screenshots/torbox.png) · [Pagina 3](screenshots/pagina3.png) · [Laatste pagina](screenshots/laatste.png) · [Offline](screenshots/offline.png) · [Nachtmodus](screenshots/duo-donker.png) · [Thema kiezen](screenshots/thema.png) · [Donker op één scherm](screenshots/enkel-donker.png) · [Bronstatus](screenshots/bronfout.png)

## Vormgeving

De scheiding tussen spelbeeld en tegelraster is geïnspireerd op [Cocoon Shell](https://cocoon-shell.com/), [de openbare projectpagina](https://github.com/KansoMirai/CocoonFE/) en [een voorbeeld met twee schermen](https://pocketretrogamer.com/blog/cocoon-3-android-frontend-dual-screen). DuoDeck gebruikt een eigen beeldmerk en eigen, met beeldgeneratie gemaakte illustraties. Dit zijn herkenningsbeelden voor de winkel. Ze zijn geen officiële hoezen of screenshots van de spellen. Alle afbeeldingen zitten lokaal in de APK. Bij onbekende titels maakt DuoDeck een tegel met een pictogram, een eigen kleur, een patroon en de korte naam. Bij dezelfde verkorte naam op verschillende consoles verschijnt een systeemlabel.

De lettertypen Nunito, Lilita One en Racing Sans One zijn afkomstig van [Google Fonts](https://github.com/google/fonts/tree/main/ofl). De SIL Open Font Licenses staan bij de [assets](assets/) en in de APK.

DuoDeck 2.3 is onafhankelijk ontwikkeld voor persoonlijk gebruik en wordt lokaal geleverd. De fysieke Duo, een echt account, een particuliere Torznab-server en de overdracht op jouw wifi zijn nog niet getest.
