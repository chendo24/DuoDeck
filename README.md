# DuoDeck 2.5 voor de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.5/DuoDeck.apk) · [Privérelease en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.5) · [Eén scherm](screenshots/enkel.png) · [Donker thema](screenshots/duo-donker.png)

![Een winkel op twee Android-schermen](screenshots/duo.png)

[Spel kiezen](screenshots/duo-download.png) · [Tijdens downloaden](screenshots/duo-voortgang.png) · [Na uitpakken](screenshots/duo-opgeslagen.png) · [Integraties](screenshots/duo-integraties.png) · [ES-DE-map](screenshots/duo-map.png)

## Van spel naar ROM-map

1. Open de privérelease met je GitHub-account. Installeer **DuoDeck.apk** over je bestaande versie. Zo behoud je mappen, koppelingen, bronnen en favorieten. Geef Android zo nodig tijdelijk toestemming voor installatie vanuit de browser of bestandsbeheerder.
2. Kies bij een nieuwe installatie **Startpakket**. Je eigen bronnen blijven bij een update staan.
3. Open **Instellingen › Integraties › TorBox**. Koppel je account één keer met een apparaatcode of je persoonlijke sleutel.
4. Open **Instellingen › Opslag en uitpakken › Hoofdmap**. Selecteer de map `ROMs` van ES-DE op de handheld of op de SD-kaart. Laat de afzonderlijke systeemmappen op hun standaardinstelling.
5. Kies onderaan een spel of open **Systemen** en kies bijvoorbeeld **Nintendo DS**. Je ziet boven de titel, de afbeelding en wat er over de uitgave bekend is. Open het spel en kies **Download**. Bij een duidelijke match volgt het opslaan automatisch. Een losse DS-ROM komt in `ROMs/nds/`. Een ZIP met één passend spel wordt uitgepakt en opgeruimd.

Je ziet in de winkel eerst de spellen waarvoor al een bestand is gevonden. Wil je alleen die spellen zien, tik dan boven het raster op de actieve lijst en kies **Met bestand**. Dit filter laat ook treffers uit een zoekopdracht door. Een toegestane bronlink garandeert nog geen geslaagde overdracht.

**Download** start de opdracht. Openen, zoeken, een uitgave kiezen en een favoriet markeren halen geen spel op. Ontbreekt het account, koppel dat dan eerst en kies opnieuw **Download**. Android kan om maptoegang of meldingen vragen. Bij meerdere mogelijke bestanden of een onbekend systeem vraagt DuoDeck om een keuze. Er loopt één lokale download tegelijk.

Via **Downloads** zie je de overdracht en kun je lokaal stoppen. Tijdens het wachten op verwerking houd je DuoDeck vooraan. Een begonnen bestandsoverdracht kan vanaf Android 14 op de achtergrond doorgaan. Houd voor een ZIP-keuze en op Android 11–13 de app open. Bij een onderbreking kun je de bestaande opdracht opnieuw controleren en een vers ticket opvragen. De lokale overdracht begint dan bij nul. Als de online map achterloopt, kan het tot ongeveer 15 minuten duren voordat de selectie zichtbaar is.

Na het uitpakken laat **Opgeslagen** de werkelijke naam en map van het spel zien. Ook als je later een andere hoofdmap kiest, blijft de oude locatie herkenbaar zolang het bestand toegankelijk is.

Je kunt de APK ook via USB overzetten. Voor overdracht met Windows pak je de hele Windows-zip uit en open je **Naar-Retroid.cmd** met Python 3 en Tk beschikbaar. Gebruik een vertrouwd privénetwerk. Alleen de APK is maximaal tien minuten via het getoonde willekeurige lokale HTTP-adres bereikbaar. Sluit het venster om eerder te stoppen.

## Welke bronnen heb je nodig?

| Je wilt | Ga naar |
| --- | --- |
| Titels van een systeem doorzoeken | **Systemen** op de onderste balk. De eerste keer wordt voor dat systeem de beschikbare titellijst opgehaald. |
| Een eerder geladen lijst verversen | Tik op de systeemnaam boven aan het raster en kies **Ververs**. Bij lange lijsten is hier ook **Ga naar letter** te vinden. |
| Meer vrijgegeven spellen | **Instellingen › Catalogus en bronnen › Bron toevoegen**. Kies [Homebrew Plus](HOMEBREW-PLUS.md), **Mojon Twins** of **Webmap scannen**. |
| Eigen bibliotheek en zoekdiensten verbinden | **Instellingen › Integraties**. Kies TorBox voor je bibliotheek, Torznab voor torrentzoekers, Newznab voor nieuwsgroepen of Prowlarr voor meerdere indexers. |
| Extra spelinformatie en hoezen | **Instellingen › Integraties › ScreenScraper**. De ingebouwde bronnen hebben ook eigen spelbeelden waarvoor geen sleutel nodig is. |

**Titel of bestand?** De openbare lijsten van [No-Intro en Redump bij Libretro](https://github.com/libretro/libretro-database) bieden metadata voor 85 systemen. De gecontroleerde momentopname bevatte 139.001 vermeldingen inclusief regio’s, revisies en meerdelige spellen. DuoDeck groepeert verwante uitgaven. Per systeem staan eigen spelbronnen vooraan. Er bestaat geen bron die voor elke titel een beschikbaar bestand garandeert. De winkel bevat geen ROM’s en start of installeert geen spellen.

Kies je een titel zonder bestand, dan zoekt DuoDeck bij het openen in je ingestelde indexers en je ingeschakelde bibliotheek. Dat kun je bij **Automatisch zoeken** uitzetten. Als er alleen informatie is, zie je **Zoekbron koppelen**, **Bestanden zoeken** of het resultaat van de controle. Vinden je bronnen geen passend bestand, dan opent **Zoekbron toevoegen** meteen de juiste regel in Integraties. Met een actief Pro-account kun je daar ook een nieuwsgroepbron toevoegen. Bij twijfel kies je eerst **Kies bestand**. Bij een bestaand aanbod kun je via **Andere bestanden zoeken** of **Spelinformatie** alternatieven vinden. Controleer herkomst, systeem en uitgave. Gebruik alleen bestanden die je mag downloaden.

Het geteste startpakket plus Homebrew Plus leverde samen 274 groepen van titel en systeem op. De nieuwe **Mojon Twins**-bron voegde 50 groepen toe voor vijf systemen. In die combinatie toonde **Met bestand** 246 van de 324 titelgroepen. De aantallen kunnen veranderen. **Webmap scannen** leest één niveau van een gekozen openbare HTTPS-bestandslijst. Het Libretro-voorbeeld bevat ook demo’s en testprogramma’s. Er wordt geen willekeurige website doorzocht. [Meer over de echte bronformaten](BRONNEN.md).

Je kunt [acht extra bronnen](HOMEBREW-PLUS.md) ook met `duodeck://packs/homebrew-plus` toevoegen. Open de link of plak hem bij **Bron toevoegen › Plak een bronlink**. Controleer de lijst en kies **Toevoegen**. Een herhaalde import laat bestaande keuzes staan.

### Integraties

- **TorBox** is de enige route voor spelbestanden. DuoDeck maakt geen verbinding met peers, trackers of NNTP-servers. De oorspronkelijke website kan catalogusgegevens en spelbeelden leveren. Indexers leveren beschrijvingen. TorBox verwerkt de gekozen opdracht. Bij een ontbrekend of onveilig resultaat stopt DuoDeck.
- **Nieuwsgroepen** is alleen beschikbaar na controle van een actief Pro-abonnement. Koppel een eigen Newznab-zoekdienst of kies Prowlarr. TorBox doet de verwerking. Je hebt in DuoDeck geen NNTP-instellingen nodig. Zelf een NZB kiezen kan ook via **Downloads › Toevoegen**. Het abonnement geeft geen toegang tot alle indexers.
- **ScreenScraper** vereist eigen, geautoriseerde toegang. Vraag via de [officiële site](https://www.screenscraper.fr/webapi2.php) ontwikkelaarstoegang en toestemming voor privégebruik. Vul je ontwikkelaars-ID en wachtwoord in, gevolgd door je persoonlijke gebruikersnaam en wachtwoord. Kies **Verbinding testen**. Als **Automatisch ophalen** aan staat, zoekt de app bij het openen op systeem en waar mogelijk op bestand en controlesom. Bij meerdere treffers wordt niets stilzwijgend gekozen. Via **Spelinformatie › Spel koppelen** kun je handmatig kiezen of wissen. Een gemiste match blokkeert de download niet.
- Gebruik voor elke dienst een eigen sleutel. Voer die alleen in het juiste veld in de app in. Android Keystore beschermt de lokale opslag. Controleer voordat je zoekt welke diensten je hebt ingeschakeld.

## Mappen en archieven

De 113 systeemkeuzes inclusief **Overig** hebben elk een eigen mapinstelling. Daarvan volgen 101 de aangeleverde [ES-DE-mappenlijst van Retro Game Corps](https://github.com/retrogamecorps/ES-DE-Directories/tree/main/ROMs). Voor de overige twaalf blijft de eigen systeemcode beschikbaar. Je kunt zelf extra systemen toevoegen met de formaten van een bestaand systeem. Voor 79 keuzes is een ScreenScraper-systeemnummer bekend.

| Systeem | Automatische map binnen `ROMs` |
| --- | --- |
| Nintendo DS, Nintendo 3DS | `nds`, `n3ds` |
| Game Boy, Color, Advance | `gb`, `gbc`, `gba` |
| GameCube, Wii U | `gc`, `wiiu` |
| PlayStation, PlayStation 2 | `psx`, `ps2` |
| Mega Drive | `megadrive`, ook een bestaande `genesis` wordt herkend |

Eigen systeemmappen gaan altijd voor. Bestaande bestanden in bijvoorbeeld een oude map `DS` worden niet verplaatst. Heb je zo’n map zelf gekoppeld, maak die uitzondering dan bij **Opslag en uitpakken › Per systeem** los om automatisch `nds` te gebruiken. Bij verloren toestemming of een ontbrekende kaart kies je de map opnieuw.

**Opslag en uitpakken › ZIP uitpakken** staat standaard aan. Per systeem kun je een uitzondering instellen of teruggaan naar de standaard. Een ingeschakelde arcade-uitzondering blijft behouden.

- **ZIP uitpakken** zet een enkel spel direct in de systeemmap. Je kiest één bestand als er meerdere passende spellen zijn. Een enkele CUE met bijbehorende BIN-, ISO- of IMG-tracks uit dezelfde map blijft samen in een eigen submap. Onveilige verwijzingen en bij elkaar horende bestanden met dubbele namen worden geweigerd.
- **ZIP bewaren** houdt de gecontroleerde ZIP intact. Dit is onder meer de standaard voor arcade. 7z blijft altijd een archief. Kies bij een onduidelijk formaat als ZIP, ISO of BIN zelf een systeem wanneer de bron dat niet opgeeft.
- Voor ZIP is tijdelijke vrije ruimte op de interne opslag nodig. De bovengrens is net onder 4 GiB gecomprimeerd en maximaal 8 GiB aan leden. De app weigert onder meer ZIP64, versleutelde of geneste archieven, meer dan 256 vermeldingen, verdachte compressie en onbekende bestandscombinaties. Uitpakken accepteert maximaal 64 spelbestanden. Meerdere CUE's, losse CUE/GDI en complexe multidiscsets vallen buiten deze versie. Grote losse discbestanden kunnen wel rechtstreeks vanuit TorBox naar de gekozen map stromen.
- **Op apparaat** verschijnt na succesvolle opslag. De app controleert geregistreerde bestanden op naam en omvang. Bij een fout of een bestaande naam stopt de opslag. Een vinkje is geen controle van de emuleerbaarheid.

## Updates in de app

Open **Instellingen › Updates**. Vanaf 2.4 zijn beide routes beschikbaar, ook zonder gekoppeld TorBox-account.

- **Handmatig bijwerken** opent de [laatste privérelease](https://github.com/chendo24/DuoDeck/releases/latest) in je browser. Meld je aan bij GitHub, kies DuoDeck.apk en bevestig in Android. Een token in DuoDeck is dan overbodig.
- **Token maken in browser** opent [de instellingen van GitHub](https://github.com/settings/personal-access-tokens/new?name=DuoDeck%20OTA&target_name=chendo24&contents=read). Kies de eigenaar chendo24 en **Only select repositories → DuoDeck**. Geef alleen **Contents → Read** plus de automatisch toegekende metadatarechten. Kies een vervaldatum en voer het token uitsluitend in via **GitHub-token instellen**.
- Kies **Controleren op updates** om de laatste stabiele versie en release-opmerkingen te bekijken. Geef DuoDeck zo nodig installatierecht in Android en controleer opnieuw. Na **Downloaden** controleert DuoDeck de SHA-256, pakketnaam, versie en ondertekening. **Installeren** opent de bevestiging van Android. De app installeert nooit stilzwijgend. Een eigen build met een andere sleutel kan de persoonlijke ondertekende uitgave niet bijwerken.

## Schermen en bediening

Onder kies je een tegel, menu of actie. Boven zie je informatie bij de selectie. Het pad boven de knoppen laat zien waar je bent. Eén tik opent de gekozen tegel of actie. In een menu brengt **B** je terug naar de vorige keuze. Op het raster sluit je met **B** eerst een zoekopdracht en daarna de systeemlijst. Bij lange lijsten toont de teller je positie.

Activeer zo nodig het tweede scherm in de Retroid-snelinstellingen. **Instellingen › Beeld en bediening › Schermen** kiest detecteren, een ander display, omwisselen of één scherm. Bij schermverlies blijft het actieve venster op het overgebleven scherm beschikbaar. **Thema** biedt licht, donker en systeem. Het onderste toetsenbord stuurt invoer rechtstreeks naar het veld op het hoofdscherm. Android verzorgt de systeemkiezer.

| Knop | Functie |
| --- | --- |
| D-pad, A, B | Selecteren, openen en terug |
| X, Y | Zoeken en favoriet wijzigen |
| L/R, L2/R2 | Systeem of pagina wisselen |
| Start, Select | Instellingen of downloads |

| Onderdeel | Boven | Onder |
| --- | --- | --- |
| Instellingen | [Toelichting](screenshots/instellingen-boven.png) | [Categorieën](screenshots/instellingen-onder.png) |
| Integraties | [Gegevens](screenshots/integraties-boven.png) | [Diensten](screenshots/integraties-onder.png) |
| Spel | [Spelbeeld](screenshots/spel-boven.png) | [Acties](screenshots/spel-onder.png) |
| Zoeken | [Invoer](screenshots/zoeken-boven.png) | [Toetsen](screenshots/zoeken-onder.png) |
| Systemen | [Details](screenshots/systemen-boven.png) | [Lijst](screenshots/systemen-onder.png) |
| Opslag | [Map en formaten](screenshots/rommap-boven.png) | [Opties](screenshots/rommap-onder.png) |
| ScreenScraper | [Gegevens](screenshots/screenscraper-boven.png) | [Instellen](screenshots/screenscraper-onder.png) |
| Updates | [Versie](screenshots/updates-boven.png) | [Acties](screenshots/updates-onder.png) |
| TorBox | [Account](screenshots/torbox-boven.png) | [Koppelen](screenshots/torbox-onder.png) |

[Eigen bronnen en TorBox-route](BRONNEN.md) · [Onderzoek](ONDERZOEK.md) · [Tests en zelf bouwen](TESTS.md)

DuoDeck is onafhankelijk ontwikkeld voor persoonlijk gebruik. Beelden in de opnamen zijn van de betreffende makers en bronnen. De lettertypen Nunito en Lilita One komen van [Google Fonts](https://github.com/google/fonts/tree/main/ofl). De SIL Open Font Licenses staan bij de [assets](assets/) en in de APK.
