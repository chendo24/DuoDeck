# DuoShop 0.6.0.1 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.6.0.1/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.6.0.1) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 0.6.0.1?

- **Overal DuoShop + uniform winkeltas-logo en bovenbalk**: elke sectie (*Winkel*, *Systemen*, *Instellingen*, *Bronnen*, *Downloads*, *Opslag*, *Updates*) deelt nu één uniforme bovenbalk met het **DuoShop**-winkeltaslogo, duidelijke breadcrumb (`DuoShop › <Sectie>`) en rustige, uniforme opmaak over de hele app.
- **Vaste controller- & D-pad-navigatie zonder overgeslagen knoppen**:
  - Op het **Store Command Deck** springt **D-pad links** vanaf *Map & opties* nu altijd netjes naar **Spelinfo** (en nooit meer over *Spelinfo* heen naar *Favoriet*).
  - Volledige navigatie-audit over alle schermen: `Weergave` (`Raster | Rij`) in *Beeld en bediening* ververst live bij `Links`/`Rechts`, bovenbalk-volgorde in enkel scherm loopt strikt van links naar rechts, uitgeschakelde beginrijen worden automatisch overgeslagen en gedeeltelijke laatste rijen pagineren vloeiend.
- **Automatische ROM-map scan (herkent spellen die je al hebt)**: DuoShop scant automatisch je ingestelde ES-DE ROM-mappen op de achtergrond (ook voor ROM's die je eerder via andere sites hebt geplaatst). Bestaande spellen krijgen direct een **`✓`** in het raster/de lijst en een groene **`Al in je ROM-map`**-status op de spelpagina met expliciete keuze voor *Opnieuw downloaden*, zodat je nooit per ongeluk dubbel downloadt.
- **Bron zichtbaar op de downloadknop + opt-in bronkeuze**: de downloadknop toont direct via welke bron je het spel binnenhaalt (bijv. **`Via BlueRoms`**, **`Via Retrostic`** of **`Via Internet Archive`**). Standaard kiest DuoShop automatisch de beste bron; onder **Instellingen › Bronnen › Bron kiezen bij downloaden** (standaard *Uit*) kun je dit aanzetten om per spel zelf uit alle beschikbare bronnen te kiezen.
- **Rustige, bruikbare winkelinformatie zonder ruis**:
  - Overbodige labels zoals **`Uitgave`**, **`1 spel geladen`**, dubbele padnamen en groene **`✓ TorBox` / `✓ ROM-map`**-vinkjes zijn weggehaald.
  - Setup-chips (*TorBox koppelen* / *ROM-map kiezen*) verschijnen alleen nog zolang iets ontbreekt; zodra alles klaarstaat zie je rechtsboven rustig hoeveel **vrije opslagruimte** je nog hebt (`XX GB vrij`).
  - Onder de hoes en op de spelkaart staat nu alleen wat echt helpt bij het downloaden van ROM's: bestandsformaat (`ZIP`/`7Z`/`ISO`/`3DS`), genre & jaar, eigen ROM-status, waarschuwing bij weinig ruimte en doelmap.
- **Nieuwe speelse spel-laadanimatie**: tijdens het inladen van een console of spellenlijst springen drie vrolijke retro-cartridges in regenboogboogjes rechtstreeks de verende, vonkende **DuoShop-winkeltas** in.
- **4-delige versienummers in de updater**: vanaf `0.6.0.1` ondersteunt *Instellingen › Updates › Controleren op updates* volledige 4-delige versies (`0.6.0.2`, `0.6.1.0`, enz.).

> **Eenmalige update vanaf 2.10.2 naar 0.6.0.1:** omdat de app-versienummering naar `0.6.0.1` is gegaan (met hogere interne `versionCode 23` en exact dezelfde ondertekeningssleutel), ziet versie `2.10.2` deze release niet automatisch als nieuwer. Installeer `0.6.0.1` daarom eenmalig via **Instellingen › Updates › Handmatig bijwerken** (of download `DuoDeck.apk` direct hierboven / via `Naar-Retroid.cmd`). Al je mappen, TorBox-koppeling en favorieten blijven 100% behouden — vanaf `0.6.0.1` werken automatische updates weer met één tik.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` over je bestaande versie (`versionCode 23`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
2. **BlueRoms** en **Retrostic** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron (inclusief **Internet Archive**) naar wens **Aan** of **Uit**, en bepaal je of je bij het downloaden zelf een bron wilt kiezen.
3. Tik op **TorBox koppelen** rechtsboven (of via **Instellingen › TorBox**), open *TorBox Instellingen*, tik op *Copy API Key* en keer terug — DuoShop vult je sleutel automatisch in.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoShop met één tik alle benodigde consolemappen automatisch aan en herkent direct welke ROM's je al hebt.
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **Systemen** of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download**.

**Downloadbeveiliging:** alle spelbytes komen uitsluitend via de TorBox-API (`api.torbox.app`), geverifieerde CDN-domeinen (`*.tb-cdn.{cx,io,pw,sh,st,to,earth}`) en `webdav.torbox.app`. DuoShop downloadt nooit rechtstreeks spelbestanden van ROM-sites, gebruikt geen P2P/trackers/DHT, volgt geen onbekende redirects, stuurt geen API-sleutels naar ROM-bronnen of CDN's en slaat geen magnets of tokens op schijf op.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Door alle consoles bladeren | **`L1` / `R1`** in de bovenbalk of **Systemen** op de onderste balk (34 consoles met retro icoontjes) |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| ROM-bronnen aan/uit zetten of bronkeuze inschakelen | **Instellingen › Bronnen** (*BlueRoms*, *Retrostic*, *Internet Archive*, *Bron kiezen bij downloaden*) |
| Screenshots op volledig scherm bekijken | Tik op een screenshot (of druk op **`X`**) → blader met **`L1` / `R1`**, D-pad of swipe |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| TorBox koppelen of account controleren | **TorBox koppelen** rechtsboven (indien nog niet gekoppeld) of **Instellingen › TorBox** |
| Voortgang bekijken of voltooide downloads wissen | **Downloads** op de onderste balk (of `Select`) |
| Geluid, achtergrondmuziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). DuoShop bevat geen ROM's en start of installeert geen spellen.
