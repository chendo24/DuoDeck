# DuoShop 0.7.0.5 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.7.0.5`, `versionCode 30`, omvang **35.555.031 bytes (33,91 MB)** (na een volledige 4-pass multi-agent zero-bug convergentie-audit met 120+ opgeloste engine-, opslag-, audio-, media-, navigatie-, lifecycle- en UI-bugs, `0` compilerwaarschuwingen onder `javac -Xlint:all,-serial,-deprecation -Werror`, 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.7.0.4 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `f29edb76ecd75482fa669ef538014f748374908263b859351ed419eebc908d2e`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.7.0.5`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 662 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief echte SAF multi-disc/regio `OwnedRoms`-isolatie, Windows-backslash `.7z` CUE+BIN, `BackgroundRunner` UIDT-herstel, `R3`-dock, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 556 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld). Bevestigt alle 7 resoluties incl. `R3`-dockcompartiment, `Spelgegevens` `L1`/`R1`, `Bibliotheek`, `Downloads`, native C++ 7-Zip en live BlueRoms. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 26 tests** (`-e phone yes` op de definitieve binary `f29edb76…`, 1080 × 2400 portret): exact 1 `TouchShelf` bij `Raster ↔ Rij`, automatisch Systeem-thema (Licht/Donker), randloos `Spelgegevens`, volledige 48dp `Sluiten`-knop en 6-knops dock. |
| Stress-, lint- & pakketchecks | `javac -Xlint:all,-serial,-deprecation -Werror`: **0 waarschuwingen**. Monkey-stresstest (350 events op zowel `emulator-5676` als `emulator-5680`): **0 crashes / 0 ANR's**. `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **2 native 7-Zip `.so` (`arm64-v8a` & `x86_64`, `ZIP_STORED`)**, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, `0.7.0.5` / `versionCode 30`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.7.0.5 op Duo & Telefoon)

- **Duo Home, Favorieten & Instellingen (Donker & Licht, `1920 × 1080` + `1280 × 960`)**: juiste `Favorieten`-badge en `Nog geen favorieten / Markeer een spel met Y` op het bovenste Duo-scherm, strak `R3`-menucompartiment, heldere `2600`/`X360`-badges en schone contrasten.
- **Telefoon Home & Spelpagina (Systeem Donker & Licht, `1080 × 2400`)**: automatisch systeem-donkermodus, juiste `7Z uitpakken`-aanduiding zonder dubbele bestandsrij en vloeiende randvervaging.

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
