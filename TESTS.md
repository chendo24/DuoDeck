# DuoShop 0.7.0.6 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.7.0.6`, `versionCode 31`, omvang **35.571.415 bytes (33,92 MB)** (met 0 px scroll-stabiliteit bij openen en sluiten van spellen in Lijst- én Tegel-modus op één scherm én dual screen, flitsvrije Duo top-screen overgang, alle 120+ fixes uit de 4-pass zero-bug audit, `0` compilerwaarschuwingen onder `javac -Xlint:all,-serial,-deprecation -Werror`, 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.7.0.5 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `72d544ddc346da87aee4fafe174c120dcb7a3e25977e03e71b5dab46bb99c355`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.7.0.6`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 663 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief exacte 0px `ListShelf`-hersteltest na sluiten van Store, echte SAF multi-disc/regio `OwnedRoms`-isolatie, Windows-backslash `.7z` CUE+BIN, `BackgroundRunner` UIDT-herstel, `R3`-dock, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 558 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld). Bevestigt o.a. 0px `ListShelf`-stabiliteit tijdens openen én na sluiten van Store, alle 7 resoluties incl. `R3`-dock, `Spelgegevens`, `Bibliotheek`, `Downloads`, native C++ 7-Zip en live BlueRoms. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes` op de definitieve binary `72d544dd…`, 1080 × 2400 portret): expliciete 0px scroll-checks in zowel **Rij** (`pos=0 top=-123`) als **Raster** (`pos=0 top=-313`) bij openen én sluiten van een Store-item, exact 1 `TouchShelf`, Systeem-thema, randloos `Spelgegevens`, 48dp `Sluiten`-knop en 6-knops dock. |
| Lint-, video- & pakketchecks | `javac -Xlint:all,-serial,-deprecation -Werror`: **0 waarschuwingen**. Frame-voor-frame 12–15 fps video-verificatie op telefoon (Raster & Rij) en Duo top-screen bevestigt 0 px beweging en 0 donkere flitsframes. `tests/pakket.py`: **OK** (`0.7.0.6` / `versionCode 31`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde opnamen (0.7.0.6 op Duo & Telefoon)

- **Telefoon (`Raster` & `Rij`, 12 fps video)**: halverwege gescrolde tegels en lijstkaarten blijven bij tikken op een spel 100% op exact dezelfde pixel staan zonder omlaag/omhoog te schieten.
- **Duo bovenste scherm (15 fps video)**: directe, naadloze overgang naar de spelpagina zonder 1-frame donkere flits of verticale dip.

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
