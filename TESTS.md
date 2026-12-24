# DuoShop 0.8.0.1 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.8.0.1`, `versionCode 33`, omvang **35.587.799 bytes (33,94 MB)** (zonder BIOS-sectie, met geheimvrije **Back-up & herstel**, **Bibliotheek** opslagtools & SAF-vrije-ruimtewaarschuwing, automatische multi-disc `.m3u`-afspeellijsten, **Pauzeren/Hervatten** met HTTP 206 Range `.meta` v2 chunk-cursors, wachtrij-prioriteit & **Alleen via Wi-Fi**, **Regio-voorkeur** & regio-filter, recente zoekchips, **Verras me!** & `⚡`-directe-download badge/filter, `0` compilerwaarschuwingen onder `javac -Xlint:all,-serial,-deprecation -Werror`, 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.8.0.0 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `28097a46a46cb116cb09fb249ffbf0b3f74b7426f51a17f0dcf1da39b133851c`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.8.0.1`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 689 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief geheimvrije JSON `Backup`-export/import, multi-disc `.m3u`-generatie met regioscheiding en `OwnedRoms`-koppeling (`Playlists`), HTTP 206 Range `.meta` v2 chunk-resume & `DownloadQueue`-pauze/hervat/prioriteit, `RegionPref`-woordgrensdetectie, `Main.hasDirectOffer` / `surpriseMe` / recente zoekchips, verificatie dat BIOS-sectie volledig weg is, 0px scroll-stabiliteit, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 582 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld). Bevestigt o.a. `Backup`, `Playlists`, `RegionPref`, `Downloads` pauze/hervat, 0px `ListShelf`-stabiliteit, alle 7 resoluties incl. `R3`-dock, `Bibliotheek`, native C++ 7-Zip en live BlueRoms. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 31 tests** (`-e phone yes` op de definitieve binary `28097a46…`, 1080 × 2400 portret): 0px scroll-checks in zowel **Rij** als **Raster**, recente zoekchips, `Verras me!`, `⚡` directe-download badge, `SoloPage` toggle-pillen, Systeem-thema, randloos `Spelgegevens` en 6-knops dock. |
| Lint- & pakketchecks | `javac -Xlint:all,-serial,-deprecation -Werror`: **0 waarschuwingen**. `tests/pakket.py`: **OK** (`0.8.0.1` / `versionCode 33`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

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
