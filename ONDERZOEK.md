# Onderzoek DuoDeck

## Bronnen-uitbreiding (december 2026)

- **Drie nieuwe keyless bronnen toegevoegd**: **ROMSFUN** (71 systemen; WordPress REST-catalogus + publieke variant/ticket/signed-link-flow), **Edge Emulation** (46 systemen; één formulier-POST, directe ZIP-links) en **Internet Archive** (20 No-Intro-collecties; metadata-API, alleen originele archieven, directe bestandslinks en zes uur cache). Samen met BlueRoms en de vier bestaande directe bronnen zijn er nu **acht** ingebouwde bronnen.
- **Eén bronregister (`RomSources`)**: systeemtabellen, officiële namen, zoeken, `browseMany` en `resolveDownload` staan per bron op één plek. `Catalog.Source`, `Store`, `DownloadMethod`, `Main` en `BackgroundRunner` gebruiken dit register, zodat nieuwe bronnen niet op meerdere plaatsen hardcoded hoeven te worden.
- **Live controles hielden twee verouderde parsers tegen**: HexRom-padden rond de platformnaam in zoekkaarten met veel witruimte, waardoor `HexRom.fetch` live nul treffers gaf; Retrostic gebruikt in zoekresultaten inmiddels een gewone tabel zonder schema.org-attributen. Beide parsers accepteren nu zowel de oude als de live markup.
- **Wachtrij en achtergrond**: nieuwe bronnen reizen als `kind = romsource` met bron-ID, offer-sleutel en directe URL door de persistente wachtrij; `BackgroundRunner` lost ze via hetzelfde register op. Ook de BlueRoms-magnetfallback (`findDirectMirror`) probeert nu ROMSFUN, Edge en Internet Archive mee naast de vier oudere directe bronnen. Bestaande wachtrij-items van HexRom, ConsoleROMs, Retrostic en PS2 CHD blijven werken.
- **Downloadbeveiliging**: `DirectDownloader` accepteert naast de bestaande hosts nu ook `sto.romsfast.com`, `edgeemu.net`, `www.edgeemu.net`, `archive.org` en `*.archive.org`, steeds via HTTPS-443 en publieke-IP-controle.
- **Onderzocht maar (nog) niet ingebouwd**: Vimm's Lair (Cloudflare/rate-limit), Myrient (stopt per 31 maart 2026), Minerva (archief-API), NPS (Google Sheets + torrents), Emuparadise (verborgen links/anti-bot), LoveROMs/LoveRetro (Cloudflare). Bronnen met verplichte captcha of onstabiele anti-bot zijn bewust niet als keyless bron toegevoegd.

## Versie 0.9.0.0 (ruitjespapier)

- **Waarom papier**: de winkels en menu's uit de DS-tijd voelden tastbaar door dikke randen, harde schaduwen, knoppen die echt indrukken en twee schermen met elk een eigen taak. DuoShop neemt dat gevoel over met eigen vormen: schriftpapier, linialen, tabbladen, plakband en een eigen figuurtje. Er zitten geen logo's, figuren, muziek of letters van Nintendo in.
- **Eén korrel**: `Papier.px` rekent uit hoe groot een papieren pixel is op dit scherm; randen, prenten en schaduwen vallen op hele pixels. Letters schuiven naar de dichtstbijzijnde maat waarop hun streepjes hele schermpixels zijn (`Scene.scherp`).
- **Diepte zonder 3D-motor**: `Doos` tekent voorkant, rug en achterkant met een perspectiefmatrix; `Decor` knipt vijf lagen per spel en schuift ze ten opzichte van elkaar als het doosje draait. Een decor wordt op een eigen draad gemaakt en bewaard.
- **Decor kiezen** (`Decor.soort`): het genre van de bron gaat voor, woorden en reeksnamen in de titel verfijnen dat of vullen het aan. Zegt niets iets, dan komt het papieren winkeltje (`DecorWinkel`), met de titel als zaad voor wat er op de planken staat. Kleuren komen van de hoes (`Kleuren.van`), of van de console als er geen hoes is.
- **Rust**: elk scherm vraagt hooguit één volgende tekenbeurt aan (`Motion.straks`), de kniplijn loopt op 9 beelden per seconde en ligt na 25 seconden zonder invoer stil.

## Versie 2.9.0

### Ambient game-cover presentatie, vloeiende scroll-fades, M3 Motion & knoppen-opschoning

Op basis van UI/UX-onderzoek naar Material Design 3 Motion Physics (Spatial vs. Effects specs), game-store box-art presentatie (PlayStation Store, Nintendo eShop, Steam) en Android scroll-edge compositing zijn vier grote kwaliteitsverbeteringen doorgevoerd:

- **Ambient Gaussian-blur box-art (`Media.makeAmbient` + `Scene.drawArt`)**: voorheen werden staande en brede hoezen gecentreerd op een effen blauw vlak met scanlines over het artwork heen. Nu genereert `Media.makeAmbient()` per hoes een snelle 3-pass separable `36 × 36` bokeh-blur (met lichte verzadigingsboost, ~5 KB per hoes in `LruCache`). `Scene.drawArt()` klipt strak binnen `bay` (`clipRect(bay)`), vult alleen nagenoeg identieke beeldverhoudingen (`ratioDiff <= 1.12`) rand-tot-rand en plaatst alle overige staande/brede hoezen volledig en ongecropt met afgeronde hoeken, meerlaagse schaduw en subtiele glasrand over de zachte geblurde ambient-achtergrond. Scanlines blijven beperkt tot de retro kopbalken en liggen niet langer over gamehoezen. Ook de `SoloPage`-hero en het `Showcase`-bovenscherm gebruiken de subtiele ambient-blur van het actieve spel.
- **Geen harde scroll cut-offs**: `DeckView.dispatchDraw()` tekent dynamische multi-stop boven- en onderfades (`Motion.drawEdgeFade` + `Motion.drawEdgeShadow`) die proportioneel meeschalen met `TouchShelf.scrollOffsetPx()` (met behoud van `TouchShelf.paddingTop == 0` voor de exacte `-28px` scrollcontracten in `PhoneChecks` en `18dp` onderpadding). `ChipBar`, `SoloPage.list`, `StoreDetail`-carrousels (met padding op de binnenste rij i.p.v. de `HorizontalScrollView` zodat de fade exact aan de rechterrand uitloopt), `Sheets`-lijsten en `Remote.choices` gebruiken native fading edges en Android stretch-overscroll.
- **Material Design 3 animaties (`Motion.java` + `res/anim/sheet_enter.xml` / `sheet_exit.xml`)**:
  - Native vensterovergangen (`DeckSheetAnim`: `250ms` Emphasized Decelerate enter met `3.5%` glide + `0.975 → 1.0` schaal; `160ms` exit) in plaats van `setWindowAnimations(0)` op enkel scherm/telefoon, en vloeiende `enterSubtle`-overgangen op dual-screen `Remote`/`ContextCard`.
  - Tactile press-scale (`Motion.pressable`: `85ms` naar `0.95–0.97`, `220ms` `OvershootInterpolator` terug) op tegels, chips, screenshots, gerelateerde kaarten en actieknoppen.
  - Geanimeerde focusring met vloeiende exponentiële interpolatie + subtiele `1.024×` kaartlift, horizontale paginawissel-slide (`230ms`), schuivende `[▦ | ☰]`-togglepil (`200ms`) en kritisch gedempte `220ms` cubic ease-out fade-in (`Media.alpha`) + zachte diagonal shimmer bij laden van hoezen. Respecteert overal `ValueAnimator.areAnimatorsEnabled()`.
- **Overbodige knoppen opgeruimd**: de nutteloze `↓ Meer` / `↑ Begin`-knop op spelpagina's (`SoloPage` wanneer `game == true`) is verwijderd zodat **‹ Terug naar de winkel** altijd de volle breedte gebruikt; de dubbele `♡ Favoriet`-knop in `StoreDetail` is verwijderd (één vaste hartknop in de hero); en `Store.info()` (**Map & opties**) bevat geen dubbele bronacties meer.

## Versie 2.8.1

### Telefoon-insets, volledige knoppenaudit & productiekwaliteit

Na praktijkfeedback op een echte Android-telefoon (`media_1798034077126_26a57c82.jpg`) is een volledige UI-, inset- en knoppenaudit uitgevoerd op telefoon, landschap en Retroid Pocket Duo:

- **Geen lege beige balk meer onder de onderste navigatiebalk**: op echte telefoons met Android gebaren- of 3-knopsnavigatie past `DeckView.safe()` `paddingBottom` toe voor de systeem-insets, waardoor het canvas onder de witte `80dp` Material 3-dock voorheen de beige achtergrond (`bg`) liet doorschemeren. `DeckView.onDraw()` schildert de `surface`-dock en `1dp`-bovenlijn nu full-bleed vanaf `fullH - getPaddingBottom() - 82 * scale` tot `fullH`, en `Main.fullscreen()` houdt de statusbalkiconen altijd wit op de rode/donkere kopbalk terwijl de navigatiebalk-pil donker blijft op de lichte dock.
- **Werkende `Bronnen`-knop op de spelpagina (`Store.sourcesSheet()`)**: voorheen riep de `Bronnen`-knop op `StoreDetail` `Store.alternatives()` aan, wat op telefoons met één uitgave stilzwijgend niets deed omdat `Store.show()` in `pureTouchStore`-modus het oude label verborg. `Store.sourcesSheet()` opent nu altijd het directe actieblad **Bronnen voor dit spel** (actieve bron & bestand, *Andere uitgaven zoeken* met live status-toast, *Bronnen beheren & toevoegen* en *Eigen magnet of link gebruiken*). Daarnaast opent *Opslagmap* in *Over dit spel* direct `m.folderGuide(...)` zodra er nog geen hoofdmap is gekozen.
- **Uniforme marges, ritme & gelijke knoppen (`SoloGrid` + `ChipBar`)**: één vaste zijmarge (`edge = min(w * 0.032, 14)`) lijnt `DuoDeck`, `ChipBar` (`setEdgePx`), de `Stap 1/2` / `Stap 2/2`-banner, de sub-balk en de kaarten exact op elkaar uit met `8`-unit ritme. De `+`-knop gebruikt nu exact dezelfde hoogte (`36`) en afronding (`12`) als het zoekveld; **`[▦ | ☰]`** (`64 × 32`) en **`Filter ▾`** (`74 × 32`) zijn gelijke `surface`-pillen met `10`-radius rand; en enkel-scherm landschap plaatst de spellentelling (`58 spellen · 1 / 8 +`) rustig onderin naast de paginastippen.
- **Overige audit-fixes**: `Browser.letters()` geeft nu `scroll = true` door zodat de `A–Z`-sprong `TouchShelf` op telefoons echt meescrolt; `Sheets.style()` rekt verticaal gestapelde 3-knopsdialogen op smalle telefoons netjes naar `MATCH_PARENT` bij `48dp`; `SoloPage` houdt de `!game`-kop strak op één regel (`setSingleLine(true)`) boven de Super Famicom-streep; en `Main.loadMoreBlue()` controleert bij aankomst van pagina 2 nu ook `sources.contains(blue) && enabled(blue)` zodat een uitgeschakelde of verwijderde bron nooit meer door een laat netwerkantwoord kan terugkomen.

## Versie 2.8.0

### Dynamische schermweergave (`Raster` / `Rij`) voor Retroid Pocket Duo & Android

Na praktijkfeedback op de leesbaarheid van het onderste 4:3-scherm van de **Retroid Pocket Duo** (`4,5"`, `1280 × 960`) en **Retroid Pocket Mini** (`3,7"`, `1280 × 960`) bleek een vast `5 × 3`-raster (15 tegels van ~13 mm) fysiek te klein. Daarom is de hele raster- en UI-layout dynamisch gemaakt:

- **Ergonomische kaartmaten per schermformaat**:
  - `DeckView` (`mode == 2`) en `SoloGrid` (`mode == 0`) berekenen kolommen en rijen dynamisch uit beschikbare breedte/hoogte en schermgrootte (`minCardW ≈ 132–136`, `minCardH ≈ 104–116`): `3 × 2` grote kaarten op 4:3 handhelds (>4× groter oppervlak per kaart!), `4 × 2` op 16:9 handhelds, `5 × 2` op 20:9 brede telefoons, `2 × 2` op 1:1 vierkante handhelds, `2` kolommen op portret-telefoons en `5 × 3` op 10"+ tablets.
  - **1-tik `Raster` ↔ `Rij`-schakelaar (`Scene.viewToggle` + `Scene.listCard` + `DisplayChoice`)**: overal (Duo, enkel scherm én telefoon) direct wisselbaar met `[▦ | ☰]` in de kopbalk of via **Instellingen › Beeld en bediening › Weergave**. In `Rij`-modus verschijnen volle horizontale kaarten onder elkaar (4 op Duo/16:9, 1-koloms op telefoon) en bladeren D-pad links/rechts per pagina.
- **Dialoog- en ademruimte-fixes**:
  - Android's `AlertDialogLayout` reserveert voor `buttonPanel` eerst `resolveMinimumHeight(buttonPanel)` vóórdat `contentPanel` de resterende hoogte krijgt; door `buttonPanel` én `ButtonBarLayout` minimaal `78dp` (en dynamisch hoger bij verticaal gestapelde knoppen) te geven met `clipChildren=false`/`clipToPadding=false`, wordt de `Sluiten`-knop op lange meldingen nooit meer afgesneden.
  - `SoloPage` gebruikt nu `16dp` boven-/onderpadding met `clipToPadding=false` en een geankerde `surface`-onderbalk met `1dp`-scheiding voor `Terug`.
  - `Updates.formatNotes()` verwijdert ruwe Markdown (`##`, `**`, backticks, backslashes) met behoud van nette `•`-opsommingen.
  - `TouchShelf`: AOSP `GridView.setSelectionFromTop()` veroorzaakt in touch-modus `IndexOutOfBoundsException: -1` bij een verse kolomwissel; `TouchShelf` vernieuwt de `GridView`-instantie bij kolomwissel en vertrouwt op `requestLayout()` + `scrollToRow()` in `onLayout()`.
- **Live geverifieerde TorBox + BlueRoms + WebDAV-verbeteringen**:
  - Live API-tests toonden aan dat TorBox `requestdl` vrijwel altijd `?token=` op `*.tb-cdn.st` retourneert (waardoor downloads via `webdav.torbox.app` lopen) en dat `downloads/search?query=` HTTP 422 geeft boven ~80 tekens. `Box.open()` valt nu bij >64 tekens of HTTP 422 veilig terug op `myitem?id=…&files=true&bypass_cache=true` (met behoud van alle `WebDav.target()`-padcontroles) en wacht `600 ms` na `/refresh`.
  - `Main.Job.match()` hanteert voor BlueRoms (`approxSize = true`) een ruime afrondingstolerantie (±12,5% / ±256 KiB) omdat BlueRoms-HTML afgeronde groottes toont, terwijl SHA-1-gepinde en overige bronnen 100% byte-exact blijven.

## Versie 2.7.0

### Retro game-store redesign, uniforme typografie & Material Design 3 maatvoering

Na praktijkfeedback op `2.6.3` zijn de winkel, spelpagina en TorBox-koppeling grondig herwerkt:

- **Eén uniforme retro-lettertypefamilie (`Chakra Petch`)**: eerder gemixte lettertypen (`Pixelify Sans` + `Silkscreen` + `Chakra Petch`) zijn vervangen door uitsluitend **Chakra Petch** (`chakrapetch-medium.ttf`, `chakrapetch-semibold.ttf`, `chakrapetch-bold.ttf` onder SIL OFL), zodat koppen, titels, consolebadges, scores, knoppen en navigatielabels één geheel vormen. De APK slonk daarmee van 414.875 naar **369.539 bytes**.
- **Material Design 3 knoppen- & navigatiemaatvoering**:
  - Alle standaardknoppen (`ChipBar`-strip, `Terug`/`Meer`/`♡`, `Favoriet`/`Bronnen`/`Map & opties`, dialoogknoppen, `Plakken`, retry en lightbox) volgen nu één **`48dp`**-hoogtestandaard met **`14dp`** afronding; alleen de primaire **`Inloggen & Download`**-actie gebruikt **`54dp`** nadruk.
  - De kleine `TorBox inloggen ›`-pil op het telefoonscherm is vervangen door een brede **`48dp` actiebalk** met icoon, subtekst en **`Inloggen ›`**-knop.
  - De onderste navigatiebalk volgt Material Design 3: `80dp` grondbalk op portret-telefoons met `23.5`-unit iconen, afgeronde actieve pil-indicator en `11.8`-unit labels (plus ruimere docks op landschap en Duo).
- **Volledige spelwinkel-pagina (`StoreDetail`) & uitgebreidere BlueRoms `/game/`-parser**: de publieke `/game/<platform>/<slug>`-pagina levert nu regio, torrentnaam, talen, revisie, aanbevolen emulator, grootte, bestandsnamen (max. 16), hoezen (max. 6), schermafbeeldingen (max. 8) en gerelateerde titels (max. 8 onder `class="related-games-heading"`). `Media.validate()` accepteert uitsluitend strikte BlueRoms-screenshotpaden.
- **100% op het apparaat zelf inloggen bij TorBox (geen QR-code)**: `TorBoxSetup` opent de vooringevulde, vastgecodeerde `https://torbox.app/oauth/device?app=DuoDeck&code=<code>` URL in een in-app **Chrome Custom Tab** (ruwe `Intent`-extras zonder extra AndroidX-afhankelijkheid), pollt automatisch op de achtergrond én direct bij `onResume()` (`m.authResume`), en keert na goedkeuring vanzelf terug naar de download.
- **`TouchShelf` touch-mode scroll-fix**: in AOSP slaat `GridView.setSelectionFromTop()` in touch-mode soms `setNextSelectedPositionInt()` over. `TouchShelf` gebruikt nu een begrensde `scrollListBy()`-lus (`scrollToRow()`) bij `setSelectionFromTop()` en `onLayout()`, zodat programmatisch scrollen en `PhoneChecks` (`OK 26 tests`) altijd op de exacte rij en offset uitkomen.

## Versie 2.6.3

### Schermvullend en telefoonnavigatie

Na praktijkfeedback op `2.6.2` met een smalle moderne telefoon (`media_1798025608795_d25388c2.jpg`) zijn vier gerichte verbeteringen doorgevoerd:

- **Edge-to-edge weergave**: `android:windowLayoutInDisplayCutoutMode=always` met transparante status- en navigatiebalken en `setDecorFitsSystemWindows(false)` haalt de witte letterbox-balken weg; `DeckView.onDraw()` schildert de achtergrond over het volledige venster voordat insets/padding worden toegepast, terwijl `!touch` dual-screen presentaties (`1280 × 960`) exact zonder systeembalk-padding blijven.
- **2-koloms telefoonkaarten**: staande telefoons (`w < 540 dp`) gebruiken 2 ruime kolommen in plaats van 3 krappe kaarten, met grotere hoezen, `Fredoka`-titels en gouden pixelscores.
- **Universele `Home`-tab**: het linkse dock-item is overal (`telefoon`, `landschap`, `Duo`) `Home` en reset filter, zoekopdracht, open browserweergave en scrollpositie in één tik naar `Alle spellen`.
- **Top `Zoeken` & `ChipBar`**: op staande telefoons staan `Zoeken` bovenin en een schuifbare consolebalk (`Alle`, `A–Z`, max. 24 geprioriteerde consoles in eigen kleur en `Meer…`) direct onder de kop; in landschap en Duo staat een vrijstaande compacte zoekknop naast het filter.

## Versie 2.6.2

### Updates zonder GitHub-token

Om 1-klik updates in de app mogelijk te maken zonder een sleutel in de APK te plaatsen, is `chendo24/DuoDeck` publiek gemaakt (volledige git-historie van 7 commits gecontroleerd: 0 geheimen, 0 persoonlijke e-mailadressen, 0 keystores/ROM's/lokale paden). De bestaande `Updates.java`-beveiligingscontroles blijven volledig intact: exact repository-ID (`1507707308`), eigenaar (`29347681`), stabiele release-tag, exact één `release-assets.githubusercontent.com`-redirect, SHA-256 en identieke APK-handtekening (`a68ae2e5…`). Live geverifieerd met anonieme verzoeken (HTTP 200/302 zonder `Authorization`-header) en via `PASS 369` op `Deck36`.

## Versie 2.6.1

### BlueRoms-koppeling en `robots.txt`

Onderzoek van `www.blueroms.ws` bevestigde dat `/download/`, `/direct_download/` en `/tool_download/` in `robots.txt` zijn uitgesloten, terwijl `/search`, `/game/<platform>/<slug>` en `/static/game/...` coverafbeeldingen openbaar toegankelijk zijn. Daarom:

- haalt DuoDeck browse- en zoekresultaten uitsluitend van `/search` (60 kaarten per pagina, met `page=2` paginering);
- verrijkt DuoDeck geopende titels via `/game/<platform>/<slug>` (eerste `panel-body`, HTML-commentaar vooraf gestript) voor genre, ontwikkelaar, uitgever, `<span class="score-value">` en een vers `/download/`-token;
- wordt `/download/` uitsluitend eenmalig geraadpleegd bij een expliciete **Download**-actie door de gebruiker (met hooguit één tokenverversing via `/game/`), waarna de opgeschoonde BTIH uitsluitend via TorBox wordt verwerkt;
- bleek de live cover `cover1.png` soms geldige JFIF JPEG-bytes onder `Content-Type: image/png` terug te geven. `Media.decode()` controleert daarom het daadwerkelijk gedecodeerde MIME-type (`image/(png|jpeg|gif|webp)`) binnen de grootte- en pixellimieten;
- worden `Switch 2` en `PS5` in `assets/platforms.txt` expliciet als aparte metadata-platformen zonder mapkolom bijgehouden, zodat ze nooit in `switch` of `ps4` worden opgeslagen.

### Zichtbare platformen en SAF-submappen

Via `DocumentsContract` worden uitsluitend directe submappen van de gekozen `ROMs`-hoofdmap gescand. Bij SD-kaart-root-ID's (eindigend op `:`) bouwt `Systems.childId()` het juiste document-ID zonder extra slash. Bestanden met een mapnaam, dubbele hoofdlettervarianten en geneste mappen leiden tot conflicten in plaats van stille fouten. Bij `Hoofdmap volgen` aan blijft de winkel fail-closed wanneer een scan mislukt of de SD-kaart ontbreekt.

### Nintendo eShop Classic UI en retro-typografie

Om de leesbaarheid en retro/Nintendo-uitstraling flink te verbeteren zijn de oude lettertypen (`Nunito` en `Lilita One`) vervangen door twee officiële **SIL Open Font License**-lettertypen van Google Fonts:

- **Fredoka** (`assets/fredoka.ttf`, variabele `wght` 300–700 en `wdth` 75–125): afgeronde Nintendo 3DS / Switch eShop-stijl voor koppen, speltitels en alle Nederlandse teksten (volledige dekking van `éëïöü·—…‹›`).
- **Silkscreen Bold** (`assets/silkscreen.ttf`): strakke pixel-typografie uitsluitend voor korte ASCII-elementen (consolebadges als `PS2`, `N64`, `GBA`, `DS`, `3DS`, `SNES`, `GC`, `WII`, `BR`, controller-keycaps `A`/`B`/`X`/`Y`/`L`/`R`/`L2`/`R2`/`L3` en scores `10.0`).

Het palet is vernieuwd naar **Nintendo eShop Classic** (warm keramisch `#F5F3EE`, Nintendo-rood `#D91E2A`, eShop-goud `#F59E0B`, smaragdgroen `#0F9D6E` voor `Aan`/`Op apparaat`, eigen consolekleuren met cartridge-placeholders zonder hoes) met een contrastrijk **OLED-donker** thema (`#0E121B` achtergrond, `#181E2C` kaarten, `#2C364D` randen). De APK werd bovendien kleiner (**349.032 bytes** i.p.v. 373.605 bytes).

## Eerdere versies (samenvatting)

- **2.6 / 2.5**: introductie van `Eén scherm` / `Duo`, `InputManager`-controllerdetectie, ES-DE-mappenlijst (101 koppelingen over 183 gecontroleerde mappen), Libretro No-Intro/Redump-titellijsten (85 systemen), ScreenScraper API v2, Prowlarr/Torznab/Newznab (Pro `plan == 2`), Android UIDT-achtergrondoverdrachten en `webdav.torbox.app` als veilige fallback wanneer `requestdl` de accountsleutel in de CDN-query bevat. De eerdere experimentele Startpakket-, Homebrew Plus- en Magnetbronnen-bundels zijn in 2.6.1 bewust vervangen door de directe BlueRoms-koppeling.
