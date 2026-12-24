# DuoShop 0.8.0.0 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.8.0.0`, `versionCode 32`, omvang **35.604.183 bytes (33,95 MB)** (met 18-console lokale **BIOS-sectie**, geheimvrije **Back-up & herstel**, **Bibliotheek** opslagtools & SAF-vrije-ruimtewaarschuwing, automatische multi-disc `.m3u`-afspeellijsten, **Pauzeren/Hervatten** met HTTP 206 Range `.meta` v2 chunk-cursors, wachtrij-prioriteit & **Alleen via Wi-Fi**, **Regio-voorkeur** & regio-filter, recente zoekchips, **Verras me!** & `⚡`-directe-download badge/filter, 32 opgeloste bevindingen uit een 2-pass multi-agent bugrun, `0` compilerwaarschuwingen onder `javac -Xlint:all,-serial,-deprecation -Werror`, 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.7.0.6 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `a6225d9ef8f05f357bf50e11d13cf64df34944c3967f5431bafdc68868a7bcde`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.8.0.0`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 696 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief alle nieuwe 0.8.0.0-tests: lokale SAF BIOS-scanner & PS1/PS2-scheiding (`BiosCheck`), geheimvrije JSON `Backup`-export/import (verifieert afwezigheid van API-sleutels, tokens en SAF-URI's + controlekarakter/dieptebescherming), multi-disc `.m3u`-generatie met regioscheiding en `OwnedRoms`-koppeling (`Playlists`), HTTP 206 Range `.meta` v2 chunk-resume & `DownloadQueue`-pauze/hervat/prioriteit, `RegionPref`-woordgrensdetectie, `Main.hasDirectOffer` / `surpriseMe` / recente zoekchips, 0px scroll-stabiliteit, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 588 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld). Bevestigt o.a. 1-scherm `BiosCheck`-accordeon, `Backup`, `Playlists`, `RegionPref`, `Downloads` pauze/hervat, 0px `ListShelf`-stabiliteit, alle 7 resoluties incl. `R3`-dock, `Bibliotheek`, native C++ 7-Zip en live BlueRoms. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 32 tests** (`-e phone yes` op de definitieve binary `a6225d9e…`, 1080 × 2400 portret): 0px scroll-checks in zowel **Rij** als **Raster**, 1-scherm `BiosCheck`-accordeon, `Verras me!`, `⚡` directe-download badge, `SoloPage` toggle-pillen, Systeem-thema, randloos `Spelgegevens` en 6-knops dock. + 150-event Android `monkey` rooktest met **0 crashes**. |
| Lint-, audit- & pakketchecks | 2-pass multi-agent bugrun (Beveiliging/Compliance, UI/Navigatie, Engine/Opslag + Pass-2 convergentie): **32 bugs gevonden en opgelost, 0 open**. `javac -Xlint:all,-serial,-deprecation -Werror`: **0 waarschuwingen**. `tests/pakket.py`: **OK** (`0.8.0.0` / `versionCode 32`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde opnamen (0.8.0.0 op Duo & Telefoon)

- **Telefoon (`1080 × 2400`)**: Home met crisp witte vector `⚡`-badge op direct downloadbare kaarten, Filter-menu met **Verras me!**, Instellingen (`Updates · 0.8.0.0`), Opslag en uitpakken met **BIOS-sectie** en **Back-up & herstel**, en uitgevouwen 3DO BIOS-accordeon.
- **Duo bovenste & onderste scherm**: boven `DuoShop › BIOS-sectie` met 3DO-dossier & hardware-medaillon; onder de 20-rijen BIOS-lijst met karmozijnrode focus en retro console-icoontjes.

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
