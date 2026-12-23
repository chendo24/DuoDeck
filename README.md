# DuoDeck 2.8.1 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.8.1/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.8.1) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Telefoon](screenshots/telefoon.png) · [Telefoon Rij](screenshots/telefoon-rij.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [Eén scherm Rij](screenshots/enkel-rij.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 2.8.1?

- **Geen lege balk meer onderaan op echte telefoons**: de onderste navigatiebalk (`DeckView`) schildert voortaan door tot helemaal onderin het scherm achter de Android gebaren- of 3-knopsbalk — de lege beige strook op moderne edge-to-edge telefoons is volledig verdwenen. De statusbalk gebruikt nu altijd strakke witte iconen op de rode/donkere kopbalk.
- **Werkende `Bronnen`-knop op elke spelpagina**: tikken op **Bronnen** opent voortaan altijd een volledig actieblad (**Bronnen voor dit spel**) met de actieve bron & bestandsnaam, direct zoeken naar andere uitgaven (met live melding), **Bronnen beheren & toevoegen** en **Eigen magnet of link gebruiken**. Ook tikt **Opslagmap** in *Over dit spel* direct door naar de 1-tik ROM-mapwizard zolang nog geen map is gekozen.
- **Strakke telefoon- & landschap-uitlijning**: uniforme linkse en rechtse uitlijningsas voor kopbalk, `ChipBar` (`Alle`-pil strak links), de `Stap 1/2` / `Stap 2/2`-banner, kaarten en knoppen; de `+`-knop heeft exact dezelfde hoogte en afronding als de zoekbalk; **`[▦ | ☰]`** en **`Filter ▾`** zijn twee gelijke, rustige `32dp` pill-knoppen met rand; en op enkel-scherm landschap staat de telling (`58 spellen · 1 / 8 +`) rustig onderin naast de paginastippen.
- **Volledige knoppen-, scroll- & stabiliteitsaudit**: `A–Z`-lettersprong scrolt voortaan ook op aanraaktelefoons direct naar de gekozen letter (`Browser.letters`), verticaal gestapelde 3-knopsdialogen op smalle telefoons gebruiken volle `48dp`-breedte (`Sheets`), lange koppen in subpagina's breken nooit meer achter de Super Famicom-streep (`SoloPage`), en `Main.loadMoreBlue()` negeert achteraf binnengekomen pagina-2-antwoorden als BlueRoms tussentijds is uitgeschakeld of verwijderd.

## Belangrijkste functies (2.6.1–2.8.1)

- **Dynamische schermweergave & 1-tik `Raster` / `Rij`-schakelaar**: op het onderste 4:3-scherm van de **Retroid Pocket Duo** (`1280 × 960`) toont **Raster** grote **3 × 2 kaarten** (en **4 × 2** op 16:9-handhelds, **2 kolommen** op staande telefoons). Met één tik op **`[▦ | ☰]`** (of via **Instellingen › Beeld en bediening › Weergave**) wissel je direct naar volle horizontale **Rijen** onder elkaar.
- **Retroid Pocket Duo Enterprise Retro Store**: 16:9-bovenscherm met live **TorBox**- en **ROM-map**-statuspills, CRT-kopbalk, Super Famicom-streep en **3 live gameplay-schermafbeeldingen** bij geopende BlueRoms-spellen; onderaan een volle rode **Download**-CTA met live MB/s-voortgang.
- **Eén uniform retro lettertype (`Chakra Petch`) & consistente `48dp`-knoppen**: de hele app gebruikt uitsluitend **Chakra Petch** (Medium, SemiBold, Bold), `48dp` knoppen met `14dp` afronding (`54dp` voor de rode Download-CTA), ongeclipte dialoogknoppen, warm keramisch licht (`#F3F0E8`) en arcade OLED-donker (`#090C14`).
- **Kogelvrije TorBox + BlueRoms + WebDAV download-engine**: automatische `myitem`-fallback bij lange ROM-bestandsnamen, BlueRoms-grootte-tolerantie, slimme polling met live MB/s-snelheid, recente downloadgeschiedenis en automatische consolemap-hulp bij een lege ROM-map.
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
