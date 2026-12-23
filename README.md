# DuoDeck 2.10.2 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v2.10.2/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v2.10.2) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoDeck op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 2.10.2?

- **Extra FMHY ROM-bronnen + nieuw `Instellingen › Bronnen`-tabblad**: naast **BlueRoms** (24 consoles, magnets + screenshots, standaard AAN) bevat DuoDeck nu ook **Retrostic** (26 retro consoles zoals NES, GB, GBC, SNES, N64, GBA, DS, GC, Wii, PS1/2/3, PSP, Mega Drive, Saturn, Dreamcast, MAME en Neo Geo via directe ZIP-downloads, standaard AAN) en **Internet Archive** (officiële Archive.org JSON-API met directe ZIP-bestanden, optioneel aan/uit te zetten). In **Instellingen › Bronnen** zet je elke ROM-bron met één tik **Aan** of **Uit** (zonder CAPTCHA- of anti-bot-omzeiling; alle bestanden lopen veilig via TorBox).
- **Boterzacht 60/120Hz scrollen overal**: vloeiende kritisch-gedempte `ListGlide`-animaties, lichte Android touch-fling frictie en echte `ViewHolder`-hergebruik in alle lijsten (`Remote`, `ListShelf`, `TouchShelf`, `SoloPage`, `Sheets` en `ChipBar`).
- **Cinematische controller-vriendelijke foto- & screenshotviewer (`MediaLightbox`)**: geen krappe dialoogvensters meer! Volledig scherm met zachte vervaagde achtergrond, vloeiend vinger-swipen én directe controller-navigatie met **`L1` / `R1`**, D-pad links/rechts, **`B`** (sluiten) vanaf beide schermen, vooraf ingeladen volgende/vorige afbeeldingen, klikbare filmstrip onderaan en een **`X`**-sneltoets op het Duo Store Command Deck.
- **Geen zwarte schermflits meer bij Favorieten**: toevoegen of verwijderen van favorieten ververst de knoppen en sterretjes direct in-place zonder het venster te sluiten of opnieuw op te bouwen.
- **Creatief 2-schermen combo laadscherm + nieuw 1-scherm laadscherm (`LoadingOverlay`)**:
  - **Op Duo (2 schermen)**: een gesynchroniseerde cross-hinge animatie waarbij een zwevende retro cartridge-zender met 4-kleuren sonar op het **bovenscherm** gloeiende Super Famicom-pakketjes dwars door het scharnier naar beneden straalt, rechtstreeks in een verende, vonkende **DuoDeck-winkeltas** op het **onderscherm**.
  - **Op één scherm**: een verhoogde retro eShop-theaterkaart waar 4-kleuren vonkjes in een boogje in de verende winkeltas springen boven een vloeiende komeetbalk.
- **Alles past strak in beeld op de Duo-UI zonder onnodig scrollen**: compactere marges en adaptieve rijdichtheid zorgen dat menu's tot en met 6 rijen (*Instellingen*, *Bronnen*, *Updates*, *Downloads* uitgeklapt, *Store Command Deck*) volledig in beeld passen zonder afgeknipte tekst, met hoog-contrast rode waarschuwingstekst en zonder wit blokje bij lege downloads.
- **Overduidelijke focus op `B Terug` en `A Bevestigen`**: de actieve onderste knop wordt opgetild (`1,03×`) met een lichtgevend goud-wit dubbel kader terwijl niet-geselecteerde knoppen rustig naar de achtergrond zakken.
- **Duidelijke `L1`/`R1` én compacte `L2`/`R2` naast de spellen**: de bovenste filterpil toont nu **`L1`** en **`R1`** (voor console-wissel) en compacte **`L2` / `R2`** paginaknoppen staan direct links en rechts naast het spellenraster — nooit meer naast het onderste menu.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` over je bestaande versie (dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten). Of update in één tik via **Instellingen › Updates › Controleren op updates**.
2. **BlueRoms** en **Retrostic** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron (inclusief **Internet Archive**) naar wens **Aan** of **Uit**.
3. Tik op **TorBox** rechtsboven (of via **Instellingen › TorBox**), open *TorBox Instellingen*, tik op *Copy API Key* en keer terug — DuoDeck vult je sleutel automatisch in.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoDeck met één tik alle benodigde consolemappen automatisch aan.
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **Systemen** of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download**.

**Downloadbeveiliging:** alle spelbytes komen uitsluitend via de TorBox-API (`api.torbox.app`), geverifieerde CDN-domeinen (`*.tb-cdn.{cx,io,pw,sh,st,to,earth}`) en `webdav.torbox.app`. DuoDeck downloadt nooit rechtstreeks spelbestanden van ROM-sites, gebruikt geen P2P/trackers/DHT, volgt geen onbekende redirects, stuurt geen API-sleutels naar ROM-bronnen of CDN's en slaat geen magnets of tokens op schijf op.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Door alle consoles bladeren | **`L1` / `R1`** in de bovenbalk of **Systemen** op de onderste balk (34 consoles met retro icoontjes) |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| ROM-bronnen aan- of uitzetten | **Instellingen › Bronnen** (*BlueRoms*, *Retrostic*, *Internet Archive*) |
| Screenshots op volledig scherm bekijken | Tik op een screenshot (of druk op **`X`**) → blader met **`L1` / `R1`**, D-pad of swipe |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| TorBox koppelen of account controleren | **TorBox** rechtsboven (of `L3`) of **Instellingen › TorBox** |
| Voortgang bekijken of voltooide downloads wissen | **Downloads** op de onderste balk (of `Select`) |
| Geluid, achtergrondmuziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). DuoDeck bevat geen ROM's en start of installeert geen spellen.
