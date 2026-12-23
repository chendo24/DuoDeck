# DuoDeck 2.10.0 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.10.0/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.10.0) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 2.10.0?

- **Retroid Pocket Duo D-pad navigatie volledig opgelost**:
  - **Lange lijsten (`Systemen` met 114 consoles, `Zichtbare platformen`, `Instellingen`)**: scrollen nu vloeiend mee met elke D-pad-druk in plaats van na het 2e item te blijven hangen.
  - **Geen dubbele klik meer naar `Terug`**: vanaf het laatste item in elke lijst (zoals *Prowlarr koppelen* in *Integraties*) ga je met **één enkele** druk omlaag direct naar `Terug` en met één druk omhoog weer terug.
  - **Zichtbare navigatie door de bovenbalk**: omhoog drukken vanaf de bovenste spellenrij licht nu duidelijk de bovenbalk uit met een gouden focusring (`Alle spellen` → `Zoeken` → `[▦ | ☰]` Raster/Rij → `+ Bronnen`) in plaats van direct het filtermenu te openen.
  - **Horizontale navigatie op dezelfde rij**: opzij drukken in het raster houdt je op dezelfde rij en slaat aan de rechter- of linkerrand direct om naar dezelfde rij op de volgende/vorige pagina.
- **Oneindig verticaal scrollende `Rij`-weergave met zachte randfades (`ListShelf`)**: in `Rij`-modus op de Retroid Pocket Duo en landschapsschermen scrol je oneindig naar beneden (zowel met vinger als D-pad), worden nieuwe BlueRoms-pagina's automatisch bijgeladen en vervagen spellen boven en onder vloeiend in het niets — zonder harde afsnijdingen.
- **Volledig aanraakbaar bovenscherm (`Showcase` & `ContextCard`)**: tikken op **`TorBox koppelen`**, **`ROM-map kiezen`**, het **hartjesicoon**, de **grote spelhoes** of een van de **3 gameplay-screenshots** op het 16:9-bovenscherm werkt nu direct (inclusief volledig-scherm hoes- en screenshot-lightbox met vorige/volgende!).
- **Originele Store Command Deck op het Duo-onderscherm**: het saaie 4-rijen-menu bij spellen op de Retroid Pocket Duo is vervangen door een echte gamewinkel-indeling met een grote rode **Download**-CTA-kaart (incl. bestandsgrootte en live MB/s-voortgangsbalk), **3 horizontale Bento-actietegels** (`Favoriet`, `Bronnen`, `Map & opties`), een snelle **TorBox / ROM-map**-statusbalk en één strakke `Terug`-balk.
- **114 open-source retro console-icoontjes (`ConsoleIcons`) & vernieuwd hartjeslogo**: elk platform krijgt zijn herkenbare retro hardware- of controllericoon in `Systemen`, `Zichtbare platformen`, de telefoon-`ChipBar`, het Duo-bovenscherm en `Downloads` (CC-BY-4.0, zie `assets/console-icons-LICENSE.txt`). Het hartjesicoon is vernieuwd naar een vol, afgerond vectorhartje op alle schermen.
- **UI-geluiden & naadloos doorlopende achtergrondmuziek (`SoundEngine`)**: subtiele Nintendo-stijl UI-geluidseffecten bij navigeren, selecteren, teruggaan en favorieten, plus maatgesneden, naadloos op de maat herhalende achtergrondmuziek (`OGG Vorbis`) zonder hoorbaar einde of pauze — volledig instelbaar (aan/uit, volume, of een eigen muziekbestand kiezen) onder **Instellingen › Beeld en bediening › Geluid en muziek**.
- **Vernieuwde uitklapbare `Downloads`-manager & Android-meldingen**:
  - Eén overzichtelijke lijst van actieve downloads (met live voortgangsbalk onderaan het item) en recent opgeslagen spellen; het Duo-bovenscherm toont groot de spelhoes met snelheid, grootte, doelmap en ZIP-beleid.
  - Druk op `A` of tik op een download om hem netjes **uit te klappen** met directe acties (*Download stoppen*, *ROM-map wijzigen*, *Spelpagina openen*, *Uit lijst verwijderen*); `B` of opnieuw tikken klapt hem weer in.
  - **Android-meldingen (Android 11 t/m 16)**: live voortgang, snelheid en `Stoppen`-knop in de notificatiebalk terwijl je uit de app bent, plus een duidelijke melding zodra je download helemaal klaar is.
- **Veel makkelijker TorBox koppelen, duidelijke `Account controleren`-feedback & eerlijke ScreenScraper-inlog**:
  - De omslachtige 6-cijferige koppelcode-goedkeuring is vervangen door een simpele 1-scherm API-sleutelwizard met 1-tik knop naar *TorBox Instellingen* en **automatische klembordherkenning** bij terugkeer.
  - **Account controleren** toont nu een duidelijk bevestigingsscherm met status, e-mailadres, abonnement, geldigheidsdatum en Usenet/Pro-status in plaats van stilletjes terug te keren.
  - **ScreenScraper** is samengevoegd tot één overzichtelijk inlogscherm met heldere uitleg dat hoezen, scores en screenshots voor BlueRoms al automatisch zonder ScreenScraper werken.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` over je bestaande versie (dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen, eigen indexers en favorieten). Of update in één tik via **Instellingen › Updates › Controleren op updates**.
2. **BlueRoms** staat bij een nieuwe installatie direct klaar als hoofdwinkel.
3. Tik op **TorBox koppelen** (of ga naar **Instellingen › Integraties › TorBox**), open *TorBox Instellingen*, tik op *Copy API Key* en kom terug — DuoDeck vult je sleutel automatisch in.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoDeck met één tik alle benodigde consolemappen automatisch aan.
5. Blader in **Raster** of de oneindige **Rij**-weergave, open een spel en tik op **Download**.

**Downloadbeveiliging:** alle spelbytes komen uitsluitend via de TorBox-API (`api.torbox.app`), geverifieerde CDN-domeinen (`*.tb-cdn.{cx,io,pw,sh,st,to,earth}`) en `webdav.torbox.app`. DuoDeck downloadt nooit rechtstreeks spelbestanden van BlueRoms, gebruikt geen P2P/trackers/DHT, volgt geen onbekende redirects, stuurt geen API-sleutels naar BlueRoms of CDN's en slaat geen magnets of tokens op schijf op.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Bronnen en integraties

| Je wilt | Ga naar |
| --- | --- |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of met D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| Geluid, achtergrondmuziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Bladeren en zoeken in BlueRoms | Hoofdscherm (`Alle spellen`), **Zoeken** of **+ Bronnen** |
| Alle titels van een platform zien | **Systemen** op de onderste balk (114 console-icoontjes, 85 No-Intro/Redump-lijsten) |
| Zichtbare consoles of hoofdmap beheren | **Instellingen › Opslag en uitpakken › Zichtbare platformen** |
| Eigen Torznab, Newznab, Prowlarr of Mijn TorBox | **Instellingen › Integraties** |
| Optionele extra metadata en hoezen | **Instellingen › Integraties › ScreenScraper** (niet nodig voor BlueRoms) |

Zie [BRONNEN.md](BRONNEN.md) voor alle details over BlueRoms, `robots.txt`, bronformaten, archiefcontrole en de TorBox-route.

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). DuoDeck bevat geen ROM's en start of installeert geen spellen.
