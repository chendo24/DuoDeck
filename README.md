# DuoDeck 2.8.0 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.8.0/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.8.0) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Telefoon](screenshots/telefoon.png) · [Telefoon Rij](screenshots/telefoon-rij.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [Eén scherm Rij](screenshots/enkel-rij.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 2.8.0?

- **Dynamische schermweergave & 1-tik `Raster` / `Rij`-schakelaar**: het raster past zich nu logisch aan de werkelijke schermgrootte aan — op het onderste 4:3-scherm van de **Retroid Pocket Duo** (`1280 × 960`) toont **Raster** nu **3 × 2 grote, haarscherpe kaarten** (ruim 4× groter dan voorheen, incl. hoes, consolebadge, gouden score, platform en bestandsgrootte) en op 16:9-handhelds **4 × 2 grote kaarten** (en tot 5 × 3 op tablets). Met één tik op **`[▦ | ☰]`** in de bovenbalk (of via **Instellingen › Beeld en bediening › Weergave**) wissel je direct tussen **Raster** en **Rij** (volle horizontale rijen onder elkaar op Duo, enkel scherm én telefoon).
- **Retroid Pocket Duo Enterprise Retro Store**: het 16:9-bovenscherm toont voortaan live **TorBox**- en **ROM-map**-statuspills, een Super Famicom-kleurstreep met CRT-kopbalk en **3 live gameplay-schermafbeeldingen** wanneer een BlueRoms-spel openstaat; het onderste Duo-scherm toont een volle rode **Download**-CTA met bestandsgrootte en live MB/s-voortgangsbalk.
- **Dialoog-, header- en ademruimte-fixes**: opgelost dat lange dialoogknoppen (zoals `Sluiten` bij `Geen nieuwere versie`) onderaan werden afgesneden (`AlertDialogLayout` reserveert nu altijd volledige `78dp` knopruimte); ruime `16dp` ademruimte onder de Super Famicom-kopbalk op alle instellingen- en updatepagina's; rustige, geankerde onderste `Terug`-balk; en schone, leesbare opsommingen in update-notities zonder ruwe Markdown of losse backslashes.
- **Kogelvrije TorBox + BlueRoms + WebDAV download-engine** (live end-to-end geverifieerd):
  - Automatische `myitem?id=…&files=true&bypass_cache=true`-fallback wanneer lange ROM-bestandsnamen (>64 tekens) de HTTP 422-limiet van `downloads/search` zouden raken, plus `600 ms` rusttijd na een WebDAV `/refresh`.
  - Slimme BlueRoms-grootte-tolerantie (voor afgeronde weergavegroottes op `/game/`) terwijl SHA-1-gepinde en overige bronnen 100% byte-exact blijven.
  - Snellere slimme polling (`2s → 3s → 5s → 8s → 12s → 15s`), live downloadsnelheid (**MB/s & kB/s**) in de app en Android-melding, recente downloadgeschiedenis (laatste 20 spellen) en een 1-tik dialoog om automatisch consolemappen aan te maken wanneer een gebruiker een lege ROM-map kiest.
  - Bugfixes: `TouchShelf` AOSP `GridView`-crash bij kolomwissel (`Raster` ↔ `Rij`) opgelost, synchrone heropbouw bij schermrotatie, `blueLoading`-status op gerelateerde spellen en `blueLoadingMore`-opruiming bij netwerkfouten.

## Belangrijkste functies (2.6.1–2.8.0)

- **Eén uniform retro lettertype (`Chakra Petch`) & consistente `48dp`-knoppen**: de hele app gebruikt uitsluitend **Chakra Petch** (Medium, SemiBold, Bold), `48dp` knoppen met `14dp` afronding (`54dp` voor de rode Download-CTA), warm keramisch licht (`#F3F0E8`) en arcade OLED-donker (`#090C14`).
- **100% op je eigen apparaat inloggen bij TorBox (geen QR-code)**: een 2-stappen-wizard opent direct binnen DuoDeck een Chrome Custom Tab naar `torbox.app/oauth/device` met je code al ingevuld, controleert automatisch op de achtergrond en keert vanzelf terug.
- **1-klik updates zonder GitHub-token**: `chendo24/DuoDeck` is openbaar, waardoor **Instellingen › Updates › Controleren op updates** direct zonder token controleert op de nieuwste stabiele release, SHA-256 en handtekening verifieert en de Android-installatie opent.
- **BlueRoms als hoofdwinkel + No-Intro/Redump als aanvulling**: openbare index van `www.blueroms.ws` met automatische `/game/`-spelinformatie, hoezen, schermafbeeldingen en 85 Libretro-titellijsten als aanvulling.
- **Zichtbare platformen & hoofdmap volgen**: na het kiezen van je `ROMs`-hoofdmap herkent DuoDeck automatisch je directe ES-DE-submappen (en biedt bij een lege map met één tik aan om mappen automatisch aan te maken). `Switch 2` en `PS5` blijven zichtbaar als metadata-platformen zonder download of gegokte map.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` over je bestaande versie (dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen, eigen indexers en favorieten). Of update in één tik via **Instellingen › Updates › Controleren op updates**.
2. **BlueRoms** staat bij een nieuwe installatie direct klaar als hoofdwinkel.
3. Tik op **Stap 1/2 · Log in bij TorBox** (of ga naar **Instellingen › Integraties › TorBox**) en log direct in binnen DuoDeck.
4. Tik op **Stap 2/2 · Kies je ROM-map** (of **Instellingen › Opslag en uitpakken › Hoofdmap**) en selecteer je map `ROMs`. Is de map nog leeg, dan maakt DuoDeck met één tik alle benodigde consolemappen automatisch aan.
5. Kies een spel uit het **Raster** of de **Rij**-weergave. Alleen een tik op **Download** start een overdracht via TorBox.

**Downloadbeveiliging:** alle spelbytes komen uitsluitend via de TorBox-API (`api.torbox.app`), geverifieerde CDN-domeinen (`*.tb-cdn.{cx,io,pw,sh,st,to,earth}`) en `webdav.torbox.app`. DuoDeck downloadt nooit rechtstreeks spelbestanden van BlueRoms, gebruikt geen P2P/trackers/DHT, volgt geen onbekende redirects, stuurt geen API-sleutels naar BlueRoms of CDN's en slaat geen magnets of tokens op schijf op.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Bronnen en integraties

| Je wilt | Ga naar |
| --- | --- |
| Wisselen tussen Raster en Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk, **Bladeren** of **Instellingen › Beeld en bediening › Weergave** |
| Bladeren en zoeken in BlueRoms | Hoofdscherm (`Alle spellen`), **Zoeken** of **+ Bronnen** |
| Alle titels van een platform zien | **Systemen** op de onderste balk (85 No-Intro/Redump-lijsten) |
| Zichtbare consoles of hoofdmap beheren | **Instellingen › Opslag en uitpakken › Zichtbare platformen** |
| Eigen Torznab, Newznab, Prowlarr of Mijn TorBox | **Instellingen › Integraties** |
| Extra metadata en hoezen | **Instellingen › Integraties › ScreenScraper** |

Zie [BRONNEN.md](BRONNEN.md) voor alle details over BlueRoms, `robots.txt`, bronformaten, archiefcontrole en de TorBox-route.

## Mappen en archieven

DuoDeck kent **115 systemen** inclusief **Overig**, waarvan **101** direct gekoppeld zijn aan de ES-DE-mappenlijst (`assets/platforms.txt`). `Switch2` en `PS5` hebben bewust geen mapkolom en blijven informatief.

- **ZIP uitpakken** staat standaard aan: één los spel (of één CUE met bijbehorende BIN/ISO/IMG-tracks uit dezelfde map) wordt gecontroleerd uitgepakt en opgeruimd. Arcade en `7z` blijven standaard ingepakt.
- Limieten: ZIP net onder 4 GiB gecomprimeerd / maximaal 8 GiB aan leden / maximaal 256 vermeldingen; onveilige paden (zip-slip), versleutelde of geneste archieven en verdachte compressieratio's worden geweigerd.

## Schermen en bediening

- **Duo (Retroid Pocket Duo)**: 16:9-bovenscherm met hoes, badges, live TorBox/ROM-map-status en 3 gameplay-screenshots; 4:3-onderscherm met grote **3 × 2 Raster**-kaarten of **4 volle Rijen** onder elkaar, directe `[▦ | ☰]`-knop en grote rode **Download**-CTA.
- **Eén scherm (Retroid Pocket 5 / telefoon / tablet)**: schaalt dynamisch (`2` kolommen op portret-telefoon, `4 × 2` op 16:9, `5 × 2` op 20:9, `5 × 3` op tablets) én ondersteunt overal de 1-koloms **Rij**-weergave.
- **Controller**: automatische herkenning via `InputManager` (D-pad incl. links/rechts paginawissel in `Rij`-modus, A/B, X/Y, L/R, L2/R2, L3 Bronnen, Start Instellingen, Select Downloads).

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). DuoDeck bevat geen ROM's en start of installeert geen spellen.
