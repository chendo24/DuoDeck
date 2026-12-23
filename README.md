# DuoDeck 2.10.1 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.10.1/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.10.1) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 2.10.1?

- **100% pure BlueRoms + TorBox ervaring**: ScreenScraper, Prowlarr, Torznab, Newznab en losse niet-downloadbare titellijsten zijn volledig uit de winkel en instellingen verwijderd. **Instellingen** is nu superstrak met 4 duidelijke opties (**TorBox**, **Opslag en uitpakken**, **Beeld en bediening**, **Updates**) en de knop rechtsboven in de balk brengt je direct naar **TorBox**.
- **Alle Retroid Pocket Duo UI- & focusbugs definitief opgelost**:
  - **Geen grijs vastgelopen scherm meer bij dialoogvensters** (zoals *Handmatig bijwerken*, *Updates*, *Account controleren* of bevestigingen): Android's grijze `defaultFocusHighlight`-waas is overal in de app uitgeschakeld en `Remote` beheert D-pad links/rechts/A/B én scrollen voor elk dialoogtype deterministisch met een duidelijke gouden focusrand.
  - **Echte hardware D-pad scrolling op `Bladeren` & `Systemen`**: fysieke gamepad-toetsen worden direct op het actieve dialoogvenster afgevangen en zichtbare rijen worden in-place gehighlight (zonder AOSP `notifyDataSetChanged()`-terugsprong naar rij 0), zodat de lijst altijd vloeiend meescrolt tot aan de laatste console.
  - **Geen lelijk wit blok meer tijdens het navigeren tussen spellen**: de oude witgevulde selectiering is vervangen door een **100% holle, oplichtende retro crimson-gouden viewfinder-cursor met 4 hoekbeugels** bovenop de tegels — de spelhoezen eronder blijven tijdens het glijden altijd kraakhelder zichtbaar.
- **Logische `L1` / `R1`-systeemnavigatie door alle 22 BlueRoms-consoles**: `L1` en `R1` bladeren nu vloeiend en in vaste familievolgorde door **Alle spellen** en alle zichtbare BlueRoms-systemen (`DS → 3DS → GBA → SNES → N64 → GC → Wii → Wii U → Switch → PS1 → PS2 → PS3 → PS4 → PSP → Vita → Dreamcast → Saturn → Mega Drive → MAME → Neo Geo → Xbox → Xbox 360`) zonder ooit terug te krimpen, inclusief 220ms-debounce bij snel doortikken.
- **Vloeiende 60fps download-voortgangsbalk & voltooide downloads wissen**:
  - De schokkerige/terugspringende Android `ProgressBar` is vervangen door een boterzachte **60fps wandklok-`SmoothBar`** (glijdende komeet tijdens voorbereiden en vloeiende balk tijdens downloaden) die nooit terugspringt bij live statusupdates.
  - Voltooide/oude downloads kun je nu zowel per stuk (**Uit lijst verwijderen**) als in één keer (**Voltooide downloads wissen**) uit je downloadlijst halen, terwijl je opgeslagen ROM-bestanden veilig blijven staan.
  - Een lopende achtergronddownload wordt niet meer verwarrend als *"Lopende download"* op andere spellen getoond; elk ander spel toont gewoon zijn eigen status.
- **Geanimeerd retro laadscherm overal (`LoadingOverlay`)**: tijdens *TorBox-account controleren*, *TorBox koppelen*, *Controleren op updates*, *Update downloaden* en laden van spellen toont DuoDeck een strakke 4-kleuren Super Famicom-laadanimatie (op beide schermen in Duo-modus).
- **Nieuw Nintendo eShop-stijl winkeltas app-icoon**: adaptief retro winkeltas-icoon met D-pad en 4-kleuren actieknoppen op de voorzijde.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` over je bestaande versie (dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten). Of update in één tik via **Instellingen › Updates › Controleren op updates**.
2. **BlueRoms** staat bij een nieuwe installatie direct klaar als hoofdwinkel.
3. Tik op **TorBox** rechtsboven (of via **Instellingen › TorBox**), open *TorBox Instellingen*, tik op *Copy API Key* en keer terug — DuoDeck vult je sleutel automatisch in.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoDeck met één tik alle benodigde consolemappen automatisch aan.
5. Blader met `L1`/`R1`, **Systemen** of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download**.

**Downloadbeveiliging:** alle spelbytes komen uitsluitend via de TorBox-API (`api.torbox.app`), geverifieerde CDN-domeinen (`*.tb-cdn.{cx,io,pw,sh,st,to,earth}`) en `webdav.torbox.app`. DuoDeck downloadt nooit rechtstreeks spelbestanden van BlueRoms, gebruikt geen P2P/trackers/DHT, volgt geen onbekende redirects, stuurt geen API-sleutels naar BlueRoms of CDN's en slaat geen magnets of tokens op schijf op.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Door alle consoles bladeren | **`L1` / `R1`** of **Systemen** op de onderste balk (22 BlueRoms-consoles met retro icoontjes) |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| TorBox koppelen of account controleren | **TorBox** rechtsboven (of `L3`) of **Instellingen › TorBox** |
| Voortgang bekijken of voltooide downloads wissen | **Downloads** op de onderste balk (of `Select`) |
| Geluid, achtergrondmuziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). DuoDeck bevat geen ROM's en start of installeert geen spellen.
