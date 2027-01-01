# DuoShop 0.9.1.6 voor Android en de Retroid Pocket Duo

DuoShop combineert spelcatalogi, titelinformatie en je eigen ROM-mappen. Op een telefoon blader je met je vinger. In Duo-modus toont het bovenste scherm de geselecteerde game of uitleg en gebruik je het onderste scherm om te kiezen.

**1 januari 2027** · Android 11 of hoger · pakket `nl.duodeck` · versiecode 53. [Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.9.1.6/DuoShop.apk) en kies **Bijwerken**. De bestaande installatie en instellingen blijven behouden. De [uitgave op GitHub](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.6) bevat ook de controlesom en het Windows-pakket.

[Controle 0.9.1.6](AUDIT-0.9.1.6.md) · [Snel beginnen](ZO-BEGIN-JE.txt) · [Bronnen en opslag](BRONNEN.md) · [Zelf bouwen en testen](TESTS.md)

## Je ROM-map instellen

Tik in de winkel op **Instellen** of open **Instellingen › ROM-mappen**. Je krijgt dezelfde twee knoppen als je voor het eerst iets downloadt zonder ingestelde map.

- **Mijn mappen herkennen** → kies je verzameling in Android. DuoShop herkent ook namen als `03 - Nintendo DS [NDS]`, `Nintendo DS` en `NDS`. De app bewaart duidelijke koppelingen direct. Zijn er twee DS-mappen? Tik op de juiste. Je kunt twijfelgevallen ook later instellen.
- **Laat DuoShop mappen maken** → kies waar `ROMs` mag staan en geef Android toestemming. DuoShop maakt op een nieuw profiel **103 mappen voor 104 systemen**. Neo Geo MVS en AES delen `neogeo`. Een bestaande map `ROMs` wordt hergebruikt.

De groene melding **ROM-map klaar** bevestigt je keuze. Je bestanden blijven waar ze staan. Je kunt opnieuw scannen met **Mijn mappen herkennen**, een andere locatie kiezen via **ROM-map wijzigen** en een losse koppeling aanpassen via **Meer opties › Mappen aanpassen**.

<img src="screenshots/rommap-0.9.1.6.png" width="246" alt="De twee opties in de winkel"> <img src="screenshots/rommap-klaar-0.9.1.6.png" width="246" alt="ROM-mappen met de gekozen locatie en de optie Alleen mijn systemen">

[Bij twee DS-mappen op de Duo zie je boven de uitleg](screenshots/mapkeuze-boven-0.9.1.6.png) en [onder de keuzes](screenshots/mapkeuze-onder-0.9.1.6.png).

## Wat is er verder veranderd?

- **Instellingen › Downloads & bronnen** heeft nu zeven keuzes. In **Bronnen beheren** vind je de tien bronknoppen en automatisch verversen.
- Op een kleine telefoon zijn de knoppen beter te raken. Bij risicovolle bevestigingen begint de controller op **Terug**. De spelpagina onthoudt waar je las.
- Bij volle opslag, een verdwenen map of een afgebroken overdracht krijg je een fout. Een taak met **Alleen via TorBox** houdt die beperking ook bij hervatten.

## Welke uitgave download ik?

Kies **Instellingen › Downloads & bronnen › Regio-voorkeur › USA**. Je hoeft geen extra filter aan te zetten. Open je spel en kies **Andere bestanden**. Je ziet de regio, bron, uitgavenaam en waar bekend het formaat, de revisie en de grootte. Een bron kan meerdere bestanden voor dezelfde titel tonen. Bij overeenkomende versies opent **Kies bron** de afzonderlijke aanbieders. Tik op het gewenste bestand of druk op A om die versie te downloaden.

- **USA × 4** betekent dat vier vermeldingen USA noemen. De app zoekt een bijpassende regionale hoes. **Algemene spelhoes** betekent dat de afgebeelde hoes geen bewijs van de gekozen regio is. Uitgaven met alleen USA krijgen voorrang op gecombineerde uitgaven van hetzelfde spel.
- **USA · ?** betekent dat de controle nog onvolledig is. Open de lijst opnieuw om de ontbrekende gegevens op te vragen.
- **USA · niet beschikbaar** laat je zelf een alternatief kiezen. Teruggaan start geen download.

Wil je tijdelijk een andere regio, kies die in het winkelfilter. Met **Alle regio's** gebruik je weer de vaste voorkeur. Een bewust gekozen bestand behoudt zijn eigen regio in de wachtrij. De app weigert een gewijzigde vermelding of een bestand dat een andere regio meldt. [Meer over de bestandskeuze](BRONNEN.md#hoe-kies-ik-een-amerikaanse-uitgave)

## Tijdens en na het downloaden

- **Downloads** houdt uitgaven apart. Je kunt verschillende regio’s, revisies of schijven van dezelfde titel in de wachtrij zetten. Pauzeren of opnieuw proberen geldt voor de gekozen opdracht. De bestandsgegevens komen van de downloadopdracht, ook als de hoes elders is gevonden.
- **Favorieten** controleert ontbrekende spellen eerst op uitgave en regio. Bekijk de voorgestelde bestanden voordat je de reeks bevestigt. Twijfelgevallen worden overgeslagen.
- **Bibliotheek** geeft rechtstreeks toegang tot **Updates & DLC**. De app onderscheidt bestanden op het toestel van aanbiedingen die een bron nog moet bevestigen.
- **Instellingen › Downloads & bronnen › Downloadkwaliteit** toont de resultaten van je overdrachten op dit apparaat. Je kunt die statistieken wissen.

## Zoeken en verversen

- **Lokaal zoeken** laat al bekende titels meteen zien. De winkel vult de lijst aan met actuele resultaten. Bij een lokale vermelding controleert DuoShop de bron, het systeem en de titel voor het een bestand aanbiedt.
- **Automatisch verversen** staat standaard aan bij **Instellingen › Downloads & bronnen › Bronnen beheren**. Android kiest het moment op een verbinding zonder datalimiet, bij voldoende batterij en opslag. Je ziet wanneer de zoekindex is bijgewerkt. Zet het uit als je zelf wilt verversen.
- **Internet Archive** toont alleen herkende speluitgaven. Kioskversies, demo’s, prototypes, bekende hacks, onofficiële uitgaven en hulpprogramma’s worden uitgefilterd. Bij twijfel kan ook een echte titel ontbreken. De [controle van alle pagina’s](tests/archief-0.9.1.3.txt) leverde **27.765 titels op 69 systemen** op. De koppeling is gebaseerd op metadata. DuoShop kan de herkomst van de inhoud van een archiefbestand hiermee niet garanderen.

<img src="screenshots/zoekindex-boven-0.9.1.3.png" width="510" alt="Op het bovenscherm staat uitleg over automatisch verversen."> <img src="screenshots/zoekindex-onder-0.9.1.3.png" width="382" alt="Het onderste scherm met de schakelaar Automatisch verversen.">

[Dezelfde instelling op een telefoon](screenshots/zoekindex-telefoon-0.9.1.3.png) · [Metingen en brononderzoek](AUDIT-0.9.1.3.md)

### Ook in de winkel

- **Bibliotheek › Spel bekijken in winkel** opent de winkelpagina met beschikbare bestanden, updates en DLC. De app zoekt de bijbehorende uitgaven opnieuw als je lokale bibliotheek alleen het basisspel en de hoes kent. De app meldt het als een bron tijdelijk onbereikbaar is.
- **Ontbrekende systeemmappen** worden bij de eerste download aangevuld als **Alleen mijn systemen** uit staat. DuoShop gebruikt de [standaardnamen van ES-DE](https://github.com/retrogamecorps/ES-DE-Directories/tree/main/ROMs), bijvoorbeeld `ROMs/nds` en `ROMs/psx`. Herkende bestaande mapnamen en je eigen mapkeuzes blijven behouden.
- **Updates en DLC** kunnen automatisch per spel in je ROM-hoofdmap of in een eigen map per systeem. Bij de eerste update of DLC maakt DuoShop in de automatische indeling beide submappen aan. Bestaande bestanden blijven staan. Lees [hoe de mapkeuze werkt](BRONNEN.md#updates-en-dlc).
- **Downloads** geeft Dop meer ruimte boven de voortgangsbalk, ook bij het rennen en de finish. De korte melding na het opslaan houdt de hoes vrij.
- **Instellingen › Taal** geeft je 22 talen. Kies bijvoorbeeld **English**. De menu's, dialoogvensters, knopaanwijzingen en downloadmeldingen schakelen om. De voorkeur blijft bewaard op het apparaat.

<img src="screenshots/taal-onder-0.9.1.2.png" width="430" alt="De taalkiezer op het aanraakscherm met de taalnamen in hun eigen schrift."> <img src="screenshots/instellingen-en-0.9.1.2.png" width="430" alt="Settings op het onderste scherm na de keuze voor Engels.">

### English quick start

Install the signed `dist/DuoShop.apk` over the existing app. Open **Instellingen › Taal › English**. To switch again, open **Settings › Language** and choose a language by its native name. Language files are bundled. **Settings › Downloads & sources** lets you toggle automatic search index updates. Only recognized game releases are shown for Internet Archive. Unverified editions may be missing.

Set **Settings › Downloads & sources › Region preference** to **USA** and leave the temporary region filter at **All regions**. Choose **Other files** to see separate releases from a single provider. The store prioritizes the selected region and asks you to choose if no confirmed match is available.

Go to **Settings › Storage & extraction › Root folder**. Choose **Create new ROM folder** to pick a parent directory and preview the 103 folders. Choose **Choose existing ROM folder** to reuse your collection. Check the matches, assign unknown folders or skip them. You can reopen **Match folders** later. Missing folders such as `nds` for Nintendo DS can also be created on the first download. Turn on **Visible platforms › Follow root folder** to limit the store to systems already present. Open **Settings › Downloads & sources › Test sources** to check your active catalogs. Search under **All** or select one system. File and folder names stay exactly as stored. Only use games you have permission to download.

### Zo gebruik je de catalogus

1. Open **Instellingen › Downloads & bronnen › Bronnen testen**. De controle gebruikt een zichtbaar systeem. Bij Internet Archive zie je het aantal titels van de gekoppelde lijsten voor dat systeem. Selecteer de rij om opnieuw te controleren.
2. Bekijk bij **Systemen** hoeveel actieve bronnen de console ondersteunen. Van de 104 systemen met een ES-DE-map hadden er 102 minstens één catalogus. Voor Arduboy en Nintendo 64DD kun je eigen bestanden gebruiken. De app kent ook 14 platformen zonder gekoppelde map. De aantallen bij een bron zeggen niets over de toestemming of beschikbaarheid van een specifiek bestand.
3. Open **Instellingen › ROM-mappen**. Zet na het kiezen van een map **Alleen mijn systemen** aan als je alleen consoles met bekende systeemmappen wilt zien. Een eerder expliciet ingeschakelde keuze blijft aan.

[Broncontrole op de telefoon](screenshots/broncontrole-0.9.1.2.png) · [Dop op het bovenscherm tijdens een testdownload](screenshots/dop-0.9.1.2.png) · [Bovenscherm bij taalkeuze](screenshots/taal-boven-0.9.1.2.png)

### Installeren en gebruiken

Open `DuoShop.apk` op je Android-apparaat en kies **Bijwerken**. De ondertekenaar is dezelfde als bij 0.9.1.3 en 0.9.1.4. Laat de bestaande installatie staan. Stop bij een waarschuwing over de handtekening of een oudere versie.

Pak voor overdracht vanaf Windows `DuoShop-Windows.zip` uit en start **Naar-Retroid.cmd** met Python 3. Zet beide apparaten op dezelfde vertrouwde wifi. Alleen de APK is maximaal tien minuten bereikbaar op een willekeurig lokaal HTTP-adres. USB kan ook.

**Downloadroute in deze projectversie**

Kies onder **Instellingen › Downloads & bronnen › Downloadroute** de optie **Alleen via TorBox** als je rechtstreeks ophalen wilt uitsluiten. Zonder passende koppeling of geschikte aanbieding stopt de download. Dit geldt ook voor hervatten, updates en DLC. De app blijft voor zoekopdrachten en afbeeldingen bij catalogi aankloppen.

De standaardinstelling **Automatisch** kan rechtstreeks via toegestane HTTPS-hosts werken. Een gekoppeld TorBox-account is optioneel als automatische reserve. Kies je zelf BlueRoms bij **Andere bestanden**, dan gebruikt juist die keuze TorBox. Het uitschakelen van de reserve verandert die handmatige keuze niet. Gebruik alleen materiaal dat je mag downloaden. DuoShop bevat geen spelbestanden. Zie [Bronnen](BRONNEN.md) voor de beperkingen.

Open in het uitgepakte Windows-pakket `dist/Bronscan-0.9.1.3.html` om zonder internet de bronkeuze en ontbrekende systemen te bekijken. Met `python tests/bronscan.py` maak je het overzicht en de drie CSV-bestanden opnieuw uit de meetgegevens.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| De menutaal wijzigen | **Instellingen › Taal** · **Settings › Language** |
| Een lokaal spel met zijn uitbreidingen bekijken | **Bibliotheek › Spel bekijken in winkel** |
| Opslag voor updates en DLC kiezen | **Update- & DLC-map** bij het systeem of bij het spel |
| Geïnstalleerde spellen bekijken, sorteren (`L3`), multi-disc `.m3u` maken of verwijderen | **Bibliotheek** op de onderste balk, of tik bij een spel op **Staat in Bibliotheek** (`L1`/`R1` per console, `L3` sorteert op console/grootte/A–Z/nieuwste) |
| Favorieten & instellingen lokaal back-uppen of herstellen (zonder geheimen) | **Instellingen › ROM-mappen › Meer opties › Back-up & herstel** |
| Vanuit een lange spellenlijst direct naar de onderste balk springen | Druk op **`R3`** (`[R3] Menu` / `[R3] Lijst`) |
| Snel zoeken met de controller (incl. recente zoekchips) | Druk op **`X`** (Retro) / **`Y`** (Xbox) op Home of tik op **`[X] 🔍`** |
| Sorteren, op regio of directe downloads filteren of een willekeurig spel kiezen | **Filter** rechtsboven (of druk op **`L3`**, inclusief **Verras me!**) |
| Downloads pauzeren/hervatten, wachtrij prioriteren of voortgang volgen | **Downloads** op de onderste balk (of `Select`, of tik op de voortgangspil bovenin) |
| Een bron controleren | **Instellingen › Downloads & bronnen › Bronnen testen** |
| **Automatisch verversen**, wifi, regio en bronnen instellen | **Instellingen › Downloads & bronnen** (*BlueRoms*, *ROMSFUN*, *HexRom*, *ConsoleROMs*, *Retrostic*, *PS2 CHD*, *Edge Emulation*, *RomsPure*, *MDK Arcade*, *Internet Archive*) |
| Andere bron, regio of versie voor één spel kiezen | Open een spel › **Andere bestanden** (start direct en blijft 100% strikt bij jouw gekozen bron) |
| Uitgebreide spelinfo & fotogalerij bekijken | Open een spel › **Spelinfo** (`L1`/`R1` wisselt foto's, **`X`** opent volledig scherm) |
| Screenshots op volledig scherm bekijken | Druk op **`X`** (Retro) / **`Y`** (Xbox) of tik op een foto (veeg of gebruik `L1`/`R1`) |
| Favoriet schakelen vanaf het spel-detailscherm of Home | Druk op **`Y`** (Retro) / **`X`** (Xbox) of tik op het hartje |
| TorBox koppelen of account & slots controleren | **Instellingen › TorBox** |
| Door alle consoles bladeren | **`L1` / `R1`**, of vasthouden om door te lopen, in de bovenbalk of **Systemen** op de onderste balk |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| Thema aanpassen (standaard Systeem) of Retro/Xbox-indeling kiezen | **Instellingen › Beeld en bediening** |
| Wisselen tussen Raster en oneindige Rij | De schakelaar **`[▦ \| ☰]`** boven de plank. Op brede schermen kom je er ook met D-pad omhoog |
| Het doosje draaien, ook bij vergrote foto's | Duw de rechterstick (`R3`) opzij, of veeg erover |
| Geluid, crossfade-muziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › ROM-mappen** |
| Gepubliceerde updates zoeken | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde letters **Duo Schrift Titel** en **Duo Schrift Knop** zijn aangepaste versies van [Jersey](https://github.com/scfried/soft-type-jersey) (The Soft Type Project Authors), **Duo Schrift Tekst** is een aangepaste versie van [Handjet](https://github.com/rosettatype/Handjet) (The Handjet Project Authors), alle drie onder de SIL Open Font License (`assets/schrift-OFL.txt`). De pixelprenten in `assets/prenten.txt` en alle decors zijn eigen werk. De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). Native C++ `.7z`-ondersteuning gebruikt 7-Zip-JBinding-4Android (LGPL-2.1+), met zuivere Java-fallback via Apache Commons Compress & Apache Commons IO (Apache-2.0) en Tukaani XZ for Java (Public Domain). De Windows-overdrachtshulp gebruikt Segno (BSD-3-Clause) voor lokale QR-codes. DuoShop bevat geen ROM's en start of installeert geen spellen.

<details>
<summary>Oudere versies en eerdere schermafbeeldingen</summary>

Hieronder staan de toenmalige functies en metingen. Voor de huidige werking gelden de uitleg hierboven en het gekoppelde testrapport.

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

<sub>De schermafbeeldingen hierboven zijn getekend door de app zelf in een testomgeving, niet gefotografeerd op een toestel.</sub>

## Wat was er nieuw in 0.9.1.2?

In deze versie zijn het doorzoeken van meerdere systemen, automatische ES-DE-mappen, de mapindeling voor updates en DLC en de 22 ingebouwde talen toegevoegd. De [eerdere meting](AUDIT-0.9.1.2.md) bevat ook de destijds toegelaten demo’s en homebrew.

## Wat was er nieuw in 0.9.1.1?

Deze versie voegde de broncontrole, de laatst bekeken offline lijsten per systeem, sneller zoeken en drie platformen toe. Het [eerdere meetrapport](AUDIT-0.9.1.1.md) beschrijft de toenmalige dekking.

## Wat was er nieuw in 0.9.1.0?

- **Drie nieuwe ingebouwde Direct Turbo ROM-bronnen (10 bronnen in totaal)**: **Edge Emulation** (45+ retroconsoles met snelle same-host `.zip`/`.7z`-downloads en vernieuwd TLS-certificaat), **RomsPure** (27 retro- en moderne consoles met regio-gewogen variantkeuze) en **MDK Arcade** (MAME arcade-archief zonder BIOS-/artwork-ruis) zijn volledig ingebouwd en per bron **Aan** of **Uit** te schakelen onder **Instellingen › Downloads & bronnen**.
- **Betrouwbaardere directe downloads (`statics.romsfun.com`)**: `DirectDownloader` gebruikt voortaan onze eerlijke app-UA (`DuoShop/0.9.1.0`) in plaats van een browser-UA, waarmee Cloudflare-`403` op `statics.romsfun.com` voor zowel **ROMSFUN** als **RomsPure** is verholpen; inclusief veilige `Referer`-doorgifte (automatisch gewist bij hostwissel) en per-bron stroomlimieten.
- **Opgeruimde, stabiele bronnenlijst**: `+ Bron toevoegen` en aangepaste URL-code zijn volledig verwijderd ten gunste van 10 geteste ingebouwde bronnen. Oude eigen-broninstellingen uit `0.9.0.8`–`0.9.0.9` worden bij de eerste start stil opgeschoond.


## Wat was er nieuw in 0.9.0.9?

- **`Andere bestanden` volgt nu 100% strikt jouw gekozen bron**: kies je daar **BlueRoms**, dan gaat DuoShop direct via **BlueRoms → TorBox** (zonder *"Snelste directe download zoeken"* of stiekem overstappen naar ROMSFUN, ook als *TorBox als reserve* uitstaat); kies je een andere directe bron, dan blijft hij strikt bij die bron zonder automatische overstap. De hoofdknop **`Download`** blijft automatisch de snelste bron racen.
- **`+ Bron toevoegen` verifieert nu echt downloadbare ROM-bestanden**: WordPress-/blogsites met losse downloadpagina's, reclame-links of `.rar`-hosters (zoals `romslab.com`) worden niet meer onterecht goedgekeurd als lege *"1 console · direct"*-bron, maar direct eerlijk geweigerd.


## Wat was er nieuw in 0.9.0.8?

- **Eén helder 2-knops principe op het spelscherm (Duo, Eén scherm & Telefoon)**: **`Download`** start altijd met één klik automatisch via de beste en snelste bron; **`Andere bestanden`** laat alle bronnen, regio's en versies zien en start direct zodra je er één kiest (naast **Spelinfo**, **ROM-map & opties** en **Updates & DLC**).
- **Alles rondom downloaden op één plek (`Instellingen › Downloads & bronnen`)**: de losse menu's *Downloadmethode* en *Bronnen* zijn samengevoegd tot één overzichtelijke lijst met **TorBox als reserve (Aan/Uit)**, **Alleen via Wi-Fi**, **Regio-voorkeur**, alle 7 ingebouwde bronnen en **`+ Bron toevoegen`**.
- **Eigen bron toevoegen met één `https://`-link (`+ Bron toevoegen`)**: plak één link van een openbare HTTPS-ROM-mirror, Archive.org-collectie of JSON-catalogus (met 1-tik **Plakken** op telefoon/enkel scherm en controller-klembord op Duo). DuoShop herkent de indeling zelf, zet de bron direct in je winkel (met eigen badge en 1-tik aan/uit of verwijderen), en neemt eigen bronnen geheimvrij mee in **Back-up & herstel**.
- **Opgeloste ROMSFUN → TorBox-fout**: directe ROM-links (zoals ROMSFUN of Internet Archive) worden nooit meer naar TorBox WebDL gestuurd; bij een mislukte directe download blijft de echte foutmelding zichtbaar, en TorBox wordt uitsluitend nog als reserve gebruikt via een BlueRoms-magnet.
- **Toekomstbestendige motor & betrouwbaarheid**:
  - **Modulaire `RomSources`- en `Addons.Provider`-architectuur**: badges, kleuren, snelheidslagen, host-allowlists, hoezen en Updates/DLC komen uit één centraal register.
  - **Beleefder & sneller netwerk**: per-host cooldown bij HTTP `429 Retry-After` en Cloudflare `403`, gedeelde socket-annulering zonder extra threads, directe 4→1 stroom-terugval bij hostlimieten, automatische eenmalige ticket-verversing tijdens hervatten, en direct overschakelen bij TLS-/DNS-fouten.
  - **Grote spellen & soepel bladeren**: veilige **ZIP64**-ondersteuning tot **8 GiB** en losse ROM's tot **16 GiB**, generieke vervolgpagina's op de plank ook zonder BlueRoms of met *Alleen directe downloads*, 3–5× meer ruimte in de lokale **WebP**-hoescache, LaunchBox-beveiliging tegen 12-uurs fout-caching, en herstel van vijf regressies uit `0.9.0.6`–`0.9.0.7` (`Voorraad`, `VoorraadBoek`, `Mappen`, `Motion`, `Library`).


## Wat was er nieuw in 0.9.0.7?

- **Je Bibliotheek staat er meteen**: DuoShop onthoudt wat er in je ROM-mappen staat. Sluit je de app helemaal af en start je hem opnieuw, dan zie je je hele Bibliotheek direct. Daarna kijkt DuoShop op de achtergrond je mappen na en werkt de lijst bij als er iets veranderd is.
- **Mappen lezen gaat sneller**: elke map wordt nog maar één keer gelezen, een paar tegelijk. In onze proef met bijna 1.700 spellen duurt dat ongeveer 2 in plaats van bijna 8 seconden. Dat merk je de eerste keer, na een download en als je zelf vernieuwt.
- **Wat er niet meer is, blijft niet staan**: kies je andere mappen, dan begint de lijst opnieuw. Zit de SD-kaart er niet in, dan laat DuoShop die spellen weg tot de kaart terug is.
- **Verwijderen kijkt eerst nog een keer**: vlak voor DuoShop iets wist, leest het die map opnieuw. Is er iets veranderd, of is de dubbele kopie die zou blijven er niet meer, dan wordt er niets verwijderd.


## Wat was er nieuw in 0.9.0.6?

- **De lijst wacht op nieuwe spellen**: ga je in de weergave **Rij** heel snel naar beneden, dan spring je niet meer naar **Home**. Je blijft bij het laatste spel staan, en in een strookje daaronder zie je dat er nieuwe spellen binnenkomen. Zodra ze er zijn, ga je vanzelf verder. Naar het menu ga je met `R3`. Veeg je met je vinger op een telefoon, dan staat die melding boven de lijst.
- **Nieuwe spellen komen onderaan**: wat je al gezien hebt, blijft staan waar het stond. Dat geldt voor de gewone volgorde. Kies je zelf een sortering, dan houdt DuoShop zich daaraan.
- **Eerder bijladen**: DuoShop haalt de volgende spellen op ruim voordat je onderaan bent, dus meestal zie je het strookje niet eens. Lukt het ophalen niet, dan kun je het daar opnieuw proberen.
- **Rustiger naar je Bibliotheek**: met **Staat in Bibliotheek** ga je naar het spel zelf, midden in beeld en niet uitgeklapt. Druk op `A` om het uit te klappen; de rij van het spel blijft dan op haar plek. De lijst verspringt ook niet meer als DuoShop intussen je ROM-map leest. Een grote Bibliotheek opent bovendien sneller.
- **Betere foutmelding**: DuoShop noemt het certificaat alleen nog als het certificaat van een bron echt is afgekeurd.
- **Oude downloads van Edge Emulation**: open je zo'n download opnieuw, dan zoekt DuoShop het spel bij de andere bronnen.


## Wat was er nieuw in 0.9.0.5?

- **ROMSFUN toont officiële spellen eerst en herstelt oudere klassiekers**: de catalogus zoekt op titel en sorteert officiële uitgaven vóór pure ROM-hacks (hacks blijven gewoon vindbaar als je erop zoekt). Daarnaast staat `statics.romsfun.com` nu naast `sto.romsfast.com` op de strikte download-allowlist, zodat ook klassiekers zoals *Pokémon FireRed / LeafGreen / Emerald* en *Super Mario 64* direct via ROMSFUN binnenkomen.
- **HexRom vindt meer consoles en filtert ruis weg**: consolelabels met haakjes (`Nintendo DS (NDS)`, `Nintendo Wii (WII)`, `Nintendo (NES)`, `Gameboy (GB)`, `Atari 2600 (A2600)`, `Commodore 64 (C64)`) worden nu herkend, terwijl emulator- en BIOS-kaarten worden overgeslagen.
- **Edge Emulation opgeruimd (7 gezonde ROM-bronnen)**: `edgeemu.net` is verwijderd omdat het beveiligingscertificaat is verlopen. Bij bijwerken vanaf een eerdere versie ruimt DuoShop oude Edge-instellingen stil op met behoud van je favorieten en mappen. Tien consoles hadden alleen deze bron en staan daarom niet meer in de winkel: Atari ST, Atari Jaguar CD, ColecoVision, Amiga CD32, Commodore Plus/4, VIC-20, Fairchild Channel F, Vectrex, ZX Spectrum en Watara Supervision.
- **Duidelijke certificaatmelding**: bij een verlopen of ongeldig TLS-certificaat geeft DuoShop voortaan een heldere melding in plaats van een algemene wifi-/opslagfout.


## Wat was er nieuw in 0.9.0.4?

- **Dop is nu ook het logo in de app**: in de kop staat hij achter zijn spelcomputer, net als op het app-icoon, in plaats van het rode tasje. Je ziet die kop op een telefoon die je rechtop houdt. Op de Retroid Pocket Duo verandert er niets.


## Wat was er nieuw in 0.9.0.3?

- **Van het spel naar je Bibliotheek**: heb je een spel al, dan staat er op de spelpagina **Staat in Bibliotheek**. Tik erop en de **Bibliotheek** opent precies bij dat spel, uitgeklapt. Je kunt het daar meteen verwijderen of aanpassen, en met `B` ben je weer terug bij het spel.
- **Nieuwe downloads staan er meteen tussen**: open je de **Bibliotheek**, dan kijkt DuoShop of je nieuwste downloads al in de lijst staan. Zo niet, dan leest hij eerst je ROM-map opnieuw, en je ziet dat hij bezig is.
- **Dop wacht op jou**: hij staat klaar aan het begin van zijn level en begint pas als je op **Download** tikt.
- **Elke stap ziet er anders uit**: Dop warmt op bij het voorbereiden, rent tijdens het downloaden, loopt met een vergrootglas langs de weg bij het controleren, maakt een doos open bij het uitpakken en draagt je spel weg bij het opslaan. In de wachtrij gaat hij zitten. De ene beweging loopt over in de andere.
- **Ook vergrote hoezen draai je met `R3`**: maak je van een hoes een 3D-doosje, dan duw je de rechterstick opzij om het te draaien, net als overal. Met de pijltjes ga je naar de volgende foto.
- **Nieuw app-icoon**: Dop duikt op achter een spelcomputer.
- **Niets dubbel meer**: knoppen en instellingen die op meer plekken stonden, hebben nu één vaste plek en overal dezelfde naam. Wisselen tussen **Raster** en **Rij** doe je bijvoorbeeld alleen nog met de schakelaar boven de plank.


## Wat was er nieuw in 0.9.0.2?

- **Downloaden is een level geworden**: op de spelpagina rent Dop tijdens het downloaden over een lange weg die een potlood voor hem tekent. De finish is eerst niet te zien. Er zijn trappen, gaten, heuvels, schansen, hekjes en bruggen, in acht werelden: dorp, bureau, strand, winter, woestijn, ruimte, stad en kasteel. Elke download krijgt een eigen level. Ook bij een klein spel rent hij door, en als het bestand binnen is zet hij een sprint in naar de vlag.
- **Updates & DLC**: bij spellen voor Switch, 3DS, Wii U, PS3, PS4, Vita, PSP en Xbox 360 staat er een knop **Updates & DLC** als de bron ze heeft. Haal ze los binnen of zet alles in één keer in de wachtrij. Ze komen standaard in een map naast je spellen, zodat je frontend ze niet als losse spellen toont. In je **Bibliotheek** zie je met `UPD` en `DLC` wat je hebt, en je ruimt ze daar ook op.
- **Direct downloaden gaat altijd voor**: DuoShop kiest eerst een directe bron en pas daarna TorBox. Het onthoudt welke bronnen snel zijn en stapt over als er een vastloopt.
- **Een haperende verbinding kost je niets meer**: valt het internet weg, dan wacht de wachtrij en gaat hij vanzelf verder. Wat al binnen is, blijft bewaard als de bron dat toelaat.
- **De juiste uitgave**: DuoShop let beter op regio, versie en schijf, zodat je minder snel een hack, een demo of een ander deel krijgt.
- **Dubbele ROM's opruimen**: heb je een spel twee keer, bijvoorbeeld als `.iso` en als `.chd`, dan wijst de **Bibliotheek** ze aan en raadt hij aan welke je houdt. Schijf 1 en schijf 2 horen bij elkaar en blijven staan.
- **Alle favorieten in één keer**: zet elke favoriet die je nog niet hebt met één knop in de wachtrij.
- **`L2`/`R2` vasthouden** bladert door de pagina's, net zoals `L1`/`R1` door de consoles.

**Ook hersteld**

- Komen er tijdens het bladeren nieuwe spellen bij, dan ga je naar de volgende pagina en niet meer ineens een heel stuk verder.
- Lijsten in de instellingen schuiven rustig en springen niet meer terug.
- Pauzeren, verdergaan, stoppen en **Probeer opnieuw** doen in **Downloads** precies wat er staat, ook bij updates en DLC.
- Een tik terwijl de spelpagina net ververst, laat de app niet meer crashen.


## Wat was er nieuw in 0.9.0.1?

- **Onbeperkte, 100% gratis en nauwkeurige metadata voor elk spel**: nieuwe 4-laags metadata-pijplijn zonder API-sleutel met lokale schijfcache (`meta_cache.json`). Naast **BlueRoms** haalt DuoShop nu rechtstreeks van **LaunchBox GamesDB** (75+ consoles: genre, ontwikkelaar, uitgever, releasedatum/jaar, communityscore, samenvatting, voor-/achterkant/disc/cartridge-hoezen en gameplay-screenshots met automatische hack-filter) én **Libretro Thumbnails** (`Named_Boxarts`, `Named_Snaps`, `Named_Titles`). Scores, jaartallen en afbeeldingen verschijnen overal op de plank, in de winkelpagina, in **Spelinfo** en in je **Bibliotheek**.
- **Alle 8 ingebouwde ROM-bronnen live geverifieerd op Android 16**: **BlueRoms**, **ROMSFUN** (volledig natieve Android-REST-catalogus + embedded covers + regio-gewogen ticketflow naar `sto.romsfast.com` met automatische `.rar`-skip), **Edge Emulation** (45 klassieke systemen met directe Libretro-hoezen), **Internet Archive** (streaming JSON-parser met 48 MiB-limiet), **HexRom**, **ConsoleROMs**, **Retrostic** en **PS2 CHD** werken allemaal stabiel via het uniforme `RomSources`-register.
- **Zes rondes aan bug-, beveiligings- en UI-audits tot nul open bugs**:
  - **UI & Dual/Single/Telefoon**: ongedimde, heldere **`Terug`**-knop bovenop de lightbox-dimmer op Duo; D-pad-navigatie naar de bovenste status-/map-chips op Duo; geen dubbel hartje meer op **Spelgegevens**; foutmeldingen op `Spelblad` en in `Downloads` breken netjes af zonder knoppen of titels te overlappen; `Wachtrij legen` vraagt bevestiging en laat gepauzeerde downloads veilig staan; schone Dual↔Single-overgangen voor `GameInfo`, zoekvensters en thema/inktwissels.
  - **Engine, netwerk & beveiliging**: strikte RFC 6265 cookie-scope en `Expires`/`Max-Age`-verwerking in `Web` met directe socket-annulering; ZIP-bomb `archiveBytes`-ratio-bescherming in `Archives`; waterdichte Wi-Fi-only afhandeling zonder lokaal uitpakken als Wi-Fi-pauze te zien; strikte regioherkenning zonder valse positieven op subtitels (zoals *Wild World* of *Let Us*).


## Wat was er nieuw in 0.9.0.0? Ruitjespapier

De hele app is opnieuw getekend als een schrift uit de DS-tijd, met alles van 0.8.0.3 en 0.8.0.4 erin en een grote ronde reparaties.

- **Uitklapboek met diepte**: het gekozen spel staat als echt doosje op een pop-uppagina met lagen papier erachter en ervoor. Veeg met je vinger over het doosje en het draait mee, ook naar de achterkant. Of duw de rechterstick opzij. Het landschap erachter beweegt rustig door. Dat kan op Home, bij een spel, in de Bibliotheek en in Downloads.
- **Decor voor elk spel**: ruim dertig omgevingen, van een speelhal en een circus tot een Japanse straat vol bloesem. Titel, genre en de beschrijving van de bron kiezen samen: een spel over een dolfijn staat in zee, ook als de bron het "Action" noemt. De kleuren komen van de hoes. Is er niets bekend, zoals bij veel eigen ROM's, dan staat het doosje in een papieren winkeltje met een markies in de kleur van zijn console. Dat gaat vanzelf, ook bij honderden ROM's.
- **Elk scherm beweegt voor zichzelf**: er loopt geen animatie over het scharnier. Bladzijden klappen, letters rollen uit en viltstift **Dop** loopt binnen één scherm.
- **Eén scherm hoort er helemaal bij**: op een liggende of vierkante handheld staat de pop-uppagina naast de plank, op een telefoon met controller erboven. Met alleen aanraken werkt alles hetzelfde.
- **Niets dubbel**: wat boven staat, staat onder niet nog een keer. De gekozen hoes blijft zichtbaar, komt iets omhoog en krijgt een strookje dat zegt wat **A** en de favorietknop doen.
- **Consoles wisselen kun je volgen**: met `L1`/`R1` blijft de open tab op zijn plek en schuiven de andere tabs en de hoezen langs, van de kant waar je heen gaat. Een console waar je net was, staat er meteen weer. Houd `L1` of `R1` vast en hij loopt vanzelf door, tot je loslaat.
- **Foto's van het spel zelf**: de hoes ligt vooraan, dan komen beelden van het spelen, dan pas titelschermen en menu's. Achterkant en schijf of cartridge heten ook zo. Een spel houdt overal dezelfde hoes, ook als het bestand van een andere bron komt. Heeft een bron geen foto's, dan zoekt DuoShop ze bij hetzelfde spel op BlueRoms, als die bron aanstaat. Blijf je even op een spel staan, dan komen ze ook op Home.
- **Dop, de nieuwe mascotte**: een viltstift met zijn dop als hoed. Heeft hij even niets te doen, dan blaast hij een ballon van inkt. Hij staat ook op het app-icoon en in de meldingen.
- **Voortgang in één regel**: een download staat als label tussen de andere labels. Inkt vult het van links naar rechts langs een liniaal, en Dop rent mee.
- **Eigen weg, de nieuwe laadanimatie**: een potlood tekent de weg vlak voor de voeten van Dop, met trappen, een sprong en heuvels. Huizen en bomen klappen omhoog uit het papier. Op het onderscherm tekent hetzelfde potlood één voor één de consoles.
- **Dop gaat zelf naar je keuze**: in het raster rent hij over de plank en neemt hij een touw naar een andere rij. Ben je snel, dan zet hij een sprint in.
- **Inktkleur** kiezen onder **Instellingen › Beeld en bediening**, voor dag en nacht.
- Alles valt stil als je animaties in Android uitzet, en de plank rust vanzelf als je even niets doet.
- **Alles van 0.8.0.3 en 0.8.0.4 zit erin**: elke reparatie en elke keuze uit *één knop, één functie* hieronder werkt ook in het schrift. Alleen de tekening verschilt; een schakelaar is hier bijvoorbeeld een papieren schuifje.

**Ook hersteld en verbeterd**

- **Je begint bij het best beoordeelde spel**: ook als alle bronnen en ROM's één voor één binnenkomen, blijf je bovenaan staan tot je zelf iets kiest.
- **Veel lichter**: wat stilstaat, wordt één keer getekend en daarna hergebruikt. Het ziet er precies zo uit als eerst.
- **Sneller met veel ROM's**: de bibliotheek, hoezen en wachtrij rekenen niet meer bij elke tik of elk beeld alles opnieuw uit. De hoes die je het laatst opvraagt, komt als eerste.
- **Rust voor de accu**: na 25 seconden zonder aanraking staat alles stil, behalve een lopende download of een laadscherm. Een plank onder een open pagina of laadscherm tekent niet door.
- **Hoezen en foto's blijven niet meer leeg**: wat één keer niet laadt, wordt opnieuw gevraagd.
- **Geen flits meer** bij het openen van een pagina of het omzetten van een schakelaar, licht of donker.
- **Foto's kijken zonder fel licht**: het onderscherm wordt donker zolang de foto's openstaan.
- **"Download gelukt!"** staat er zolang je op de pagina blijft; kom je later terug, dan staat er "Staat in Bibliotheek".
- **Meldingen zijn altijd helemaal te lezen**, ook als er een pagina openstaat of als de tekst lang is.
- **Een mislukte download raakt niet kwijt**: hij blijft in **Downloads** staan met de reden en **Probeer opnieuw**.
- **Kleine, vierkante en liggende schermen**: ruim twintig plekken waar tekst of knoppen niet pasten zijn goed gezet.
- **Snel bladeren** met `L1`/`R1` en meteen `L2`/`R2` verliest geen toets meer, en de plank schuift mee naar de letter die je kiest.


## Nieuw in 0.8.0.4

- **Volledige *Één knop, één functie*-opschoning door de hele app (Duo boven+onder, Eén scherm & Telefoon)**:
  - **Spelgegevens (`Spelinfo`) op Duo & Eén scherm**: dubbele **`X Foto's`**-pil in de onderbalk, dubbele fallback-tegels (*Volledig scherm*, *Favoriet*, *ROM-map & ZIP*) en dubbele fototeller weggehaald; **`L1 / R1`** (of tikken op een miniatuur) kiest nu uitsluitend de getoonde foto, terwijl **`[X] Volledig scherm`** de enige directe weg naar de lightbox is (`A` op de filmstrip opent geen dubbel volledig scherm meer).
  - **Winkelpagina (`Store`) op Duo, Eén scherm & Telefoon**: op Duo staat favoriet nu één keer als **`[Y] ♥`** rechtsboven en foto's één keer als **`[X] Foto's`** op de hoes; de Bento-rij bevat uitsluitend unieke acties (**`Bronnen · N`**, **`Spelinfo`**, **`ROM-map & opties`**) zonder dubbele Favoriet-tegel, onderbalk-setupchips of dubbele statuspillen. Op Telefoon en Eén scherm zijn de dubbele snelknoppen (*Spelgegevens* / *Map & opties* / *Bronnen*), de dubbele favorietenrij, klikbare spec-rijen en driedubbele grootte-/score-badges opgeruimd.
  - **Strakkere Duo-bediening, TorBox-koppeling, toetsenbord & lightbox**: overbodige **`A Bevestigen`** / **`A Openen`**-voetknop verwijderd (drukken op `A` activeert de geselecteerde rij al direct, alleen **`B Terug`** blijft over); TorBox-login op Duo verbergt dubbele knoppen op het bovenscherm en vervangt het 5-rijige QWERTY-toetsenbord door een overzichtelijke 3-knops bediening onderin; het Duo-toetsenbord heeft één vaste knop per functie (**`Y`** Wis, **`X`** Spatie, **`L2`** Leeg, **`Start`** Zoeken, **`B`** Terug — zonder dubbele `L1`/`R1` of dubbele hintbalk); `MediaLightbox` toont één `Sluiten`-knop en dimt het onderscherm; `TorBox-account gecontroleerd ✓` toont alleen **Sluiten** i.p.v. *Terug* + *OK*; het welkomstscherm heeft exact 2 duidelijke knoppen (**TorBox koppelen** en **Starten**).
  - **Uniforme navigatie, unieke iconen & opgeruimde lijsten**: eigen **trechtericoon** voor **Filter** en **tandwielicoon** voor **Instellingen**; dubbele **`Bladeren`**-acties, dubbele **`↓ Meer`**-knop op telefoonlijsten, altijd zichtbare **`Meer…`**-chip, klikbare **`R3 Menu`**-tab en dubbele **`[PS2] PlayStation 2`**-labels weggehaald; **`Downloads`** en **`Bibliotheek`** gebruiken overal dezelfde labels (**`ROM-map & opties`** en **`Spel bekijken in winkel`**), controller-hints worden alleen getoond met aangesloten controller, en alle Aan/Uit-schakelaars (ook bij *Geluid en muziek* en *Opslag en uitpakken*) gebruiken dezelfde groene/grijze toggle-pil.

</details>
