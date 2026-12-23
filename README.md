# DuoShop 0.7.0.1 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.7.0.1/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.7.0.1) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 0.7.0.1?

- **`R1`-crash in `Rij`-modus volledig verholpen**: op de Retroid Pocket Duo kon één keer op `R1` drukken vanuit *Alle spellen* in lijstmodus (`Rij`) de app laten crashen (`FrameLayout.layoutChildren` NPE doordat `ListShelf` tijdens layout een synchrone paginaverversing startte). Opgelost op 4 lagen (`DeckView.isInLayout()`-guard, geposte `ListShelf`/`TouchShelf` paginering en strikte `canLoadMoreBlue()`-guard) — live geverifieerd met nul crashes.
- **Dubbel downloaden & dubbel uitpakken opgelost**:
  - `Archives.unpack()` (`.zip`) hergebruikt voortaan zero-copy het al gedownloade Turbo-bestand (`Reply.localFile`) zonder een tweede keer `Downloaden 0% → 100%` te draaien; losse bestanden tonen keurig `Opslaan` in plaats van een tweede `Downloaden`-ronde.
  - `BackgroundRunner.enqueue()` en `Store.begin()` blokkeren atomair dubbele opdrachten voor een spel dat al actief downloadt of start, en een `AtomicBoolean`-lock voorkomt ooit twee parallelle worker-loops. Voortgangspercentages lopen strikt monotoon op.
- **Nieuwe `Bibliotheek` in de winkel (6-knops onderste balk)**: open **Bibliotheek** direct vanaf de onderste balk (`Home | Systemen | Bibliotheek | Favorieten | Downloads | Instellingen`). Bekijk al je geïnstalleerde spellen met spelhoes, console-filter (`L1`/`R1`) en bestandsgrootte, en verwijder een spel na duidelijke bevestiging rechtstreeks uit je ROM-map — waardoor het ook meteen automatisch uit Cocoon / ES-DE verdwijnt (beveiligd tegen verwijderen van systeemmappen).
- **Echte Dual-Screen `Spelgegevens` met fotogalerij (`GameInfo`)**: het oude tekstvenster is vervangen door een volledige dubbelscherm-presentatie. Boven zie je de geselecteerde screenshot of spelhoes groot op een warme bokeh-achtergrond met een uitgebreid speldossier (maker, uitgever, genre, regio, talen, emulator-tip, ROM-map); onder blader je live met **`◀ / ▶`** of **`L1 / R1`** door alle foto's, lees je de samenvatting & pakketinhoud en open je direct verwante spellen of **`[X] Volledig scherm`**.
- **Alle knop-hints zichtbaar én 100% werkend + fotostrip-fix**:
  - Op het spel-detailscherm werkt **`Y`** (Retro) / **`X`** (Xbox) rechtsboven nu daadwerkelijk direct om favorieten live aan/uit te zetten (op zowel Duo als één scherm), én **`[X] Foto's`** staat nu duidelijk zichtbaar op zowel de spelhoes boven als in de bovenbalk onder.
  - In de fotoviewer (`MediaLightbox`) schuift **foto #1 (`1/11`)** niet meer links uit beeld — de eerste thumbnail staat altijd keurig volledig in beeld met gouden selectierand.
- **Opgeruimde `Downloads`, werkende `Terug`-navigatie & top-bar voortgang**:
  - **Real-Debrid** en **AllDebrid** zijn volledig verwijderd: je kiest strak uit **Automatisch (Aanbevolen)**, **Direct (Turbo HTTPS)** en **TorBox** (direct onder **Instellingen › TorBox**).
  - De *Downloadmethode*-regel is uit **Downloads** gehaald (hoort uitsluitend in *Instellingen*), en op **Terug (`B`)** drukken bij *"Voltooide downloads wissen?"* (of *"Spel verwijderen?"* in *Bibliotheek*) brengt je altijd keurig terug naar het vorige scherm in plaats van naar Home.
  - Op de Retroid Pocket Duo staat de **live voortgangsbalk tijdens downloaden nu boven in de topbalk naast de vrije schijfruimte** (tikken opent *Downloads*), zodat **Zoeken**, **Raster/Rij** en **Filter** op het onderste scherm altijd 100% beschikbaar blijven!

> **Direct bijwerken vanaf 0.7.0.0:** open **Instellingen › Updates › Controleren op updates** en tik één keer op bijwerken — DuoShop haalt `0.7.0.1` direct van GitHub op, controleert SHA-256 en handtekening en behoudt al je mappen, koppelingen en favorieten.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` (of update in-app via *Instellingen › Updates* — `versionCode 26`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
2. **BlueRoms**, **HexRom**, **ConsoleROMs**, **Retrostic** en **PS2 CHD** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron naar wens **Aan** of **Uit**, en bepaal je of je bij het downloaden zelf een bron wilt kiezen.
3. Kies je voorkeur onder **Instellingen › Downloadmethode** (standaard **Automatisch** — **Direct Turbo HTTPS** werkt meteen zonder account!) of koppel optioneel **TorBox** in één scherm onder **Instellingen › TorBox**.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoShop met één tik alle benodigde consolemappen automatisch aan en herkent direct welke ROM's je al hebt (beheer ze daarna in **Bibliotheek**).
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **Filter** (`L3`), **Systemen** of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download** (of zet meerdere spellen direct in de wachtrij — ook op de achtergrond!).

**Downloadbeveiliging:** directe Turbo-downloads accepteren uitsluitend strikt toegestane HTTPS-443 hosts (`s*.hexrom.com`, `downloads.consoleroms.com`, `downloads.retrostic.com`, `download.ps2chd.com`) met SSRF/publieke-IP-controle. De optionele TorBox-route verstuurt je API-sleutel uitsluitend naar `api.torbox.app` / `webdav.torbox.app` en nooit naar CDN's of ROM-bronnen; wachtrij- en offline caches bevatten nooit tokens of geheimen.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Geïnstalleerde spellen bekijken of uit je ROM-map verwijderen | **Bibliotheek** op de onderste balk (`L1`/`R1` filtert per console) |
| Uitgebreide spelinfo & fotogalerij op twee schermen bekijken | Open een spel › **Spelinfo** (`L1`/`R1` wisselt foto's, **`X`** opent volledig scherm) |
| Screenshots op volledig scherm bekijken | Druk op **`X`** (Retro) / **`Y`** (Xbox) of tik op **`X Foto's`** op het detailscherm |
| Favoriet schakelen vanaf het spel-detailscherm of Home | Druk op **`Y`** (Retro) / **`X`** (Xbox) of tik op het hartje |
| Downloadmethode kiezen (Automatisch, Direct Turbo, TorBox) | **Instellingen › Downloadmethode** |
| TorBox koppelen of account & slots controleren | **Instellingen › TorBox** |
| Door alle consoles bladeren | **`L1` / `R1`** in de bovenbalk of **Systemen** op de onderste balk |
| Sorteren op rating, naam, grootte of genre | **Filter** rechtsboven (of druk op **`L3`**) |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| ROM-bronnen aan/uit zetten of bronkeuze inschakelen | **Instellingen › Bronnen** (*BlueRoms*, *HexRom*, *ConsoleROMs*, *Retrostic*, *PS2 CHD*) |
| Retro- of Xbox-knoppenindeling aanpassen | **Instellingen › Beeld en bediening › Knoppenindeling** (*Automatisch*, *Retro*, *Xbox*) |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| Actieve achtergrond-downloads, spelhoes & wachtrij bekijken | **Downloads** op de onderste balk (of `Select`, of tik op de voortgangsbalk bovenin) |
| Geluid, crossfade-muziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). Native C++ `.7z`-ondersteuning gebruikt 7-Zip-JBinding-4Android (LGPL-2.1+), met zuivere Java-fallback via Apache Commons Compress (Apache-2.0) en Tukaani XZ for Java (Public Domain). DuoShop bevat geen ROM's en start of installeert geen spellen.
