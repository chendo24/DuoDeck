# DuoDeck 2.4.1 voor de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.4.1/DuoDeck.apk) · [Privérelease en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.4.1) · [Eén scherm](screenshots/enkel.png) · [Donker thema](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

## Nieuw in 2.4.1

TorBox geeft soms een downloadlink met je volledige accountsleutel terug. DuoDeck stuurt deze link nergens heen. Het controleert of precies één bestand bij je gekozen taak past en vraagt dat dan op bij de [officiële TorBox WebDAV-dienst](https://support.torbox.app/en/articles/14662867-torbox-webdav). Deze gebruikt dezelfde TorBox-sleutel via een beveiligde inlogheader. Als de map nog achterloopt, ververst DuoDeck één keer. Blijft het bestand afwezig, wacht dan ongeveer 15 minuten en kies in **Downloads** opnieuw opslaan. Zo ontstaat er geen tweede opdracht.

**Alleen info** betekent dat die versie geen bruikbare downloadroute heeft. TorBox weigerde GitHub Raw-links in de praktijk. De app toont wel de titel en herkomst. Kies waar beschikbaar een andere versie, bijvoorbeeld een afzonderlijk bestand uit een GitHub-release. In [Homebrew Plus](HOMEBREW-PLUS.md) is Kakuro voor Game Boy een getest voorbeeld. Alles blijft via TorBox gaan.

## Beginnen

1. Meld je met toegang tot de privérepo aan op GitHub. Kies **DuoDeck.apk** en bevestig de Android-installatie. Geef de browser of bestandsbeheerder zo nodig tijdelijk toestemming om apps te installeren. Laat je bestaande versie staan om instellingen, mappen, bronnen en favorieten te behouden.
2. Kies bij een nieuwe installatie **Startpakket**. Voeg voor [acht extra bronnen](HOMEBREW-PLUS.md) de link `duodeck://packs/homebrew-plus` toe in **Start → Bronnen → Bron toevoegen → Plak een bronlink**. Controleer het overzicht en kies **Toevoegen**. Het keuzemenu bevat ook **Homebrew Plus**. Een herhaalde import laat bestaande keuzes staan.
3. Kies **Start → ROM-mappen → Hoofdmap kiezen**. Maak bijvoorbeeld een lokale map Games op het apparaat of de SD-kaart. Bij het bewaren maakt DuoDeck zo nodig Games/GB, Games/DS enzovoort. Kies **Alle systemen** voor een aparte map of ZIP-voorkeur. Een eigen systeemmap krijgt altijd voorrang. Geef de map opnieuw vrij als Android de toegang verliest.
4. Koppel je persoonlijke account via **Start → TorBox**. Kies een spel en controleer de versie en het bestand. Bevestig eerst de opdracht aan TorBox en daarna de lokale opslag. Alleen eigen of toegestane bestanden. Bij een niet-ondersteunde link of host stopt de app.
5. Bij een onderbreking kies je in **Downloads** opnieuw een bestand. DuoDeck vraagt een nieuw ticket op voor de bestaande opdracht. Lokale overdrachten beginnen dan bij nul. Op Android 14 en hoger kan de bevestigde overdracht op de achtergrond doorgaan. Laat de app voor ZIP-keuzes open. Houd op Android 11–13 de app tijdens het opslaan open.

Een alternatief voor installatie is USB of de losse Windows-zip. Pak de hele zip uit en open **Naar-Retroid.cmd** met Python 3 en Tk beschikbaar. Gebruik een vertrouwd privénetwerk. Alleen de APK is maximaal tien minuten via het getoonde willekeurige lokale HTTP-adres bereikbaar. Sluit het venster om eerder te stoppen. De overdrachtshulp is alleen voor de app.

## Je spellen herkennen

In de test gaven het startpakket en Homebrew Plus samen 274 unieke combinaties van titel en systeem, inclusief titels die alleen informatie bieden. Voor een deel kon de emulator zonder account een echt spelbeeld openen. De overige tegels tonen de titel en het systeem. Iedere afbeelding komt uit de betreffende bron of het makerproject. Het gaat om een mix van schermafbeeldingen, titelschermen, pictogrammen en hoezen. Het aantal kan veranderen. De app bevat geen ROM's of gegenereerde spelillustraties.

**Start → ScreenScraper** biedt aanvullende metadata met eigen, geautoriseerde toegang. Vraag via het [ScreenScraper-forum](https://www.screenscraper.fr/webapi2.php) ontwikkelaarstoegang en toestemming voor privégebruik. Vul in de app je ontwikkelaars-ID en wachtwoord in, gevolgd door je persoonlijke gebruikersnaam en wachtwoord. Kies **Verbinding testen**. De gegevens worden versleuteld op het toestel bewaard.

Kies een spel → **ScreenScraper** → de juiste versie. Zoek op naam of, bij bekende bestandsgrootte en controlesom, op bestand. Controleer de spelnaam, het systeem en de vermelde identificatie. Bevestig de gewenste match of ga terug. Met **Koppeling wissen** herstel je de bronweergave. Een koppeling hoort bij die versie. De oorspronkelijke titel, de bestandsnaam en je favorieten blijven intact. Er is geen achtergrondscan van je ROM-mappen.

## Systemen en archieven

Er zijn 87 benoemde systemen en **Overig**. Alle 88 categorieën zijn doorzoekbaar, ook zonder spelbron. Je kunt zelf een systeem met de formaten van een bestaand systeem toevoegen. Bij 79 categorieën is een ScreenScraper-nummer bekend. De indeling geeft geen garantie dat er voor elk systeem spellen beschikbaar zijn of dat ze op de handheld draaien. DuoDeck voert niets uit.

- **ZIP uitpakken** zet een enkel spel direct in de systeemmap. Je kiest één bestand als er meerdere passende spellen zijn. Een enkele CUE met bijbehorende BIN-, ISO- of IMG-tracks uit dezelfde map blijft samen in een eigen submap. Onveilige verwijzingen en bij elkaar horende bestanden met dubbele namen worden geweigerd.
- **ZIP bewaren** houdt de gecontroleerde ZIP intact. Dit is onder meer de standaard voor arcade. 7z blijft altijd een archief. Kies bij een onduidelijk formaat als ZIP, ISO of BIN zelf een systeem wanneer de bron dat niet opgeeft.
- Voor ZIP is tijdelijke vrije ruimte op de interne opslag nodig. De bovengrens is net onder 4 GiB gecomprimeerd en maximaal 8 GiB aan leden. De app weigert onder meer ZIP64, versleutelde of geneste archieven, meer dan 256 vermeldingen, verdachte compressie en onbekende bestandscombinaties. Uitpakken accepteert maximaal 64 spelbestanden. Meerdere CUE's, losse CUE/GDI en complexe multidiscsets vallen buiten deze versie. Grote losse discbestanden kunnen wel rechtstreeks vanuit TorBox naar de gekozen map stromen.
- **Op apparaat** verschijnt na succesvolle opslag. De app controleert geregistreerde bestanden op naam en omvang. Bij een fout of een bestaande naam stopt de opslag. Een vinkje is geen controle van de emuleerbaarheid.

## Updates in de app

Open **Start → Updates**. Vanaf 2.4 zijn beide routes beschikbaar, ook zonder gekoppeld TorBox-account.

- **Handmatig bijwerken** opent de [laatste privérelease](https://github.com/chendo24/DuoDeck/releases/latest) in je browser. Meld je aan bij GitHub, kies DuoDeck.apk en bevestig in Android. Een token in DuoDeck is dan overbodig.
- **Token maken in browser** opent [de instellingen van GitHub](https://github.com/settings/personal-access-tokens/new?name=DuoDeck%20OTA&target_name=chendo24&contents=read). Kies de eigenaar chendo24 en **Only select repositories → DuoDeck**. Geef alleen **Contents → Read** plus de automatisch toegekende metadatarechten. Kies een vervaldatum en voer het token uitsluitend in via **GitHub-token instellen**.
- Kies **Controleren op updates** om de laatste stabiele versie en release-opmerkingen te bekijken. Geef DuoDeck zo nodig installatierecht in Android en controleer opnieuw. Na **Downloaden** controleert DuoDeck de SHA-256, pakketnaam, versie en ondertekening. **Installeren** opent de bevestiging van Android. De app installeert nooit stilzwijgend. Een eigen build met een andere sleutel kan de persoonlijke ondertekende uitgave niet bijwerken.

## Schermen en bediening

Activeer zo nodig het tweede scherm in de Retroid-snelinstellingen. **Start → Schermen** kiest automatisch detecteren, een display, omwisselen of één scherm. Bij schermverlies blijft het actieve venster op het overgebleven scherm beschikbaar. Android beheert de beveiligde tekstvelden en systeemkiezer. **Start → Thema** biedt licht, donker en systeem.

| Knop | Functie |
| --- | --- |
| D-pad, A, B | Selecteren, openen en terug |
| X, Y | Zoeken en favoriet wijzigen |
| L/R, L2/R2 | Systeem of pagina wisselen |
| Start, Select | Instellingen of downloads |

Tik in een keuzelijst op een rij om de details boven te zien. Tik op de gemarkeerde rij of kies **Bevestigen**. Met één scherm gebruik je de gewone Android-keuzelijst.

| Onderdeel | Boven | Onder |
| --- | --- | --- |
| Spel | [Spelbeeld](screenshots/spel-boven.png) | [Acties](screenshots/spel-onder.png) |
| Zoeken | [Invoer](screenshots/zoeken-boven.png) | [Toetsen](screenshots/zoeken-onder.png) |
| Systemen | [Details](screenshots/systemen-boven.png) | [Lijst](screenshots/systemen-onder.png) |
| Opslag | [Map en formaten](screenshots/rommap-boven.png) | [Opties](screenshots/rommap-onder.png) |
| ScreenScraper | [Gegevens](screenshots/screenscraper-boven.png) | [Instellen](screenshots/screenscraper-onder.png) |
| Updates | [Versie](screenshots/updates-boven.png) | [Acties](screenshots/updates-onder.png) |
| TorBox | [Account](screenshots/torbox-boven.png) | [Koppelen](screenshots/torbox-onder.png) |

[Eigen bronnen en TorBox-route](BRONNEN.md) · [Onderzoek](ONDERZOEK.md) · [Tests en zelf bouwen](TESTS.md)

DuoDeck is onafhankelijk ontwikkeld voor persoonlijk gebruik. Beelden in de opnamen zijn van de betreffende makers en bronnen. De lettertypen Nunito en Lilita One komen van [Google Fonts](https://github.com/google/fonts/tree/main/ofl). De SIL Open Font Licenses staan bij de [assets](assets/) en in de APK.
