# DuoShop 0.7.0.2 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.7.0.2`, `versionCode 27`, omvang **35.538.647 bytes (33,89 MB)** (inclusief 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, niet-blokkerende status-/downloadpils op Duo én één scherm, 4-laags vloeiende `Rij`-scrolling zonder 4-items terugsprong, dynamische **`[X]`**-zoekhint & **`R3`**-snelkoppeling naar de onderste balk, strenge spel-only `OwnedRoms`-filtering + rijke `Bibliotheek`-metadata & cache, standaard **`Systeem`**-thema incl. `values-night` donker opstartvenster, volledige telefoon- & enkel-scherm UI-polijstronde met `Motion.FadingHScroll`, randloze `Spelgegevens`, niet-afgesneden `Sluiten`/`Terug`-dialoogknoppen en scrollpositie-herstel bij `Terug`, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.7.0.1 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `a946d44bc9579e1524dfe683b35aac36c391a328b8aa981900b3e8efd1b242bb`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.7.0.2`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 634 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief **10-staps vloeiende `Rij`-scroll zonder 4-items terugsprong**, **`R3` (`KEYCODE_BUTTON_THUMBR`) naar/van onderste balk**, **nooit verborgen header-knoppen tijdens `pending > 0` en actieve downloads**, **strenge `OwnedRoms` niet-spel filtering (`BIOS`, `sysdata`, Turnip/Adreno GPU-drivers, multi-track `.bin` vs echte `Driver.chd`)**, **vervolgdeel-veilige `Library.bestMatch` metadata-matching**, **echte SAF `OwnedRoms.scanAll` + `deleteEntry`**, **`Duo ↔ Enkel` focusoverdracht (`ScreenChecks.handoff`)**, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 532 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd en daarna hersteld). Bevestigt volledige werking van enkel scherm, 6-knops dock (`navStep > 50` op alle 7 resoluties), scrollpositie- én rijfocus-herstel bij `Terug`, `Bibliotheek`, `GameInfo`, `Downloads`, native C++ 7-Zip, live BlueRoms en schone `Transfer`-annulering. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 24 tests** (`-e phone yes` op de definitieve binary `a946d44b…`, 1080 × 2400 portret): randloos **`Spelgegevens`** zonder afgesneden popup-knop, volledige 48dp **`Sluiten`**-knop netjes binnen dialoogranden (`btnB=2091 < dlgB=2127`), 6-knops onderste balk, `ChipBar`, `Raster` & `Rij`, 1-scherm TorBox-wizard (`FLAG_SECURE`), rotatie + scroll-herstel en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **2 native 7-Zip `.so` (`arm64-v8a` & `x86_64`, `ZIP_STORED`)**, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`, `DuoShop.apk`, `0.7.0.2` / `versionCode 27`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.7.0.2 op Duo & Telefoon)

- **Duo Home (`Raster` & `Rij` + `R3`-dock)**: **`[X] 🔍`**, **`[▦ | ☰]`** en **`[L3] Filter`** altijd zichtbaar (ook tijdens laden/downloaden); 6+ stappen omlaag in `Rij`-modus scrolt in één vloeiende lijn met randvervaging; **`[R3] Menu`** springt direct op de onderste balk en wisselt naar **`[R3] Lijst`**.
- **Telefoon Home (1080 × 2400 portret)**: enkelvoudige brede zoekbalk zonder dubbel filter-icoon rechtsboven, `ChipBar` met zachte randvervaging, één heldere **`Filter`**-knop naast `[▦ | ☰]`, en geen overbodige TorBox-banner bij *Automatisch/Direct*.
- **Telefoon Spelpagina (`StoreDetail` + `SoloPage`)**: strakke Famicom-kleurenbalk zonder doorlopende tekst, onafgesneden screenshots met vloeiende randvervaging, volledige labelweergave (`Methode`) zonder rare woordafbreking, en vloeiende rechter-vervaging op *Meer op \<Platform\>*.
- **Telefoon `Spelgegevens` & `Updates`-dialoog**: `Spelgegevens` vult randloos het volledige scherm met brede `‹ Terug`-balk; `Updates` en alle `AlertDialog`-vensters tonen een volle 48dp **`Sluiten`**-knop zonder ooit onderaan af te snijden.

## Grenzen van de proef

Geen fysieke Retroid Pocket Duo en geen fysieke SD-kaart gebruikt tijdens deze geautomatiseerde tests. Op de emulators is geen echte TorBox-sleutel opgeslagen.

## Zelf bouwen op Windows

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python tests\pakket.py
```
