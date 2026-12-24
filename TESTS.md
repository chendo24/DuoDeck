# DuoShop 0.7.0.4 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.7.0.4`, `versionCode 29`, omvang **35.555.031 bytes (33,91 MB)** (inclusief geïntegreerd `R3`-rechtercompartiment in de onderste menubalk op Duo én één-scherm handhelds met extra lijsthoogte en naadloze randvervaging, 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, alle 75+ fixes uit de 4-agent full-app bugrun, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.7.0.3 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `3277ee7e787bb854d259dd46df36c32858393da153e9d6d94ddee8402017bf69`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.7.0.4`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 642 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief `R3` Menu/Lijst-dockintegratie, alle 75+ bugrun-regressietests, echte SAF-operaties, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 540 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd en daarna hersteld). Bevestigt `navStep > 50` op alle 7 resoluties incl. het geïntegreerde `R3`-dockcompartiment, `Spelgegevens` `L1`/`R1`, `Bibliotheek`, `Downloads`, native C++ 7-Zip en live BlueRoms. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 26 tests** (`-e phone yes` op de definitieve binary `3277ee7e…`, 1080 × 2400 portret): exact 1 `TouchShelf` bij `Raster ↔ Rij` zonder achterblijvende tegels, randloos `Spelgegevens`, volledige 48dp `Sluiten`-knop en 6-knops dock. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **2 native 7-Zip `.so` (`arm64-v8a` & `x86_64`, `ZIP_STORED`)**, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, `0.7.0.4` / `versionCode 29`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.7.0.4 op Duo)

- **Duo Home (`Rij` & `Raster`, Donker & Licht, `1280 × 960`)**: het nieuwe geïntegreerde `R3`-rechtercompartiment zit strak in de onderste menubalk naast **Instellingen** met subtiele scheidingslijn, tactiele keycap en richtings-chevron (**`R3 ⌄ Menu`** op spellen, karmozijn **`R3 ⌃ Lijst`** in het menu); 4 volle spelkaarten met nul overlap op de `★ 9.8`-badge.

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
