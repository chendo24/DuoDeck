# DuoShop 0.7.0.3 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.7.0.3`, `versionCode 28`, omvang **35.555.031 bytes (33,91 MB)** (inclusief 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, volledige 4-agent full-app bugrun met 75+ proactieve fixes in UI/view-lifecycle, download-engine/FGS/SAF/DirectDownloader/archieven/OTA, ROM-bronnen/OwnedRoms/Bibliotheek/Media/SoundEngine en Main/build/overdracht, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.7.0.2 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `c88104124d2ee7d0b527f3d3d5d01fe29f391a35dca89239570c42a9edf451fd`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.7.0.3`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 642 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief alle nieuwe `0.7.0.3`-regressietests: cross-source subtitel-/vervolgdeelbeveiliging (`Budokai 3` vs `Budokai Tenkaichi 3`), `Library.bestMatch` spinoff-guard (`Super Mario World` vs `Yoshi's Island`), apostrof-/meerwoordzoeken (`Luigi's Mansion`, `mario gba`), `HexRom Xbox360` & `ConsoleROMs MegaCD`, `OwnedRoms` behoudt `Driver (USA).zip` & `Romance of the Three Kingdoms.bin` en filtert `[UPD]`/`[DLC]`/`rom0.bin`/`gpu_drivers`, SD-kaart volume-root `Files.directory("1234-5678:")`, leading-NUL `Files.validate`, `DirectDownloader` redirect-encoding, `Offline.cleanupLegacy` behoudt alle ingebouwde broncaches, Pro 3-endpoint slots (`torrents` + `webdl` + `usenet`), `Updates.newer("?")`, echte SAF-operaties, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 540 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd en daarna hersteld). Bevestigt volledige werking van enkel scherm, 6-knops dock, `Spelgegevens` `L1`/`R1` fotonavigatie, scrollpositie- én rijfocus-herstel bij `Terug`, `Bibliotheek`, `Downloads`, native C++ 7-Zip, live BlueRoms en schone `Transfer`-annulering. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 26 tests** (`-e phone yes` op de definitieve binary `c8810412…`, 1080 × 2400 portret): **exact 1 `TouchShelf` bij `Raster → Rij` én `Rij → Raster` zonder achterblijvende tegels**, randloos `Spelgegevens`, volledige 48dp `Sluiten`-knop binnen dialoogranden (`btnB=2091 < dlgB=2127`), 6-knops onderste balk, `ChipBar`, 1-scherm TorBox-wizard (`FLAG_SECURE`), rotatie + scroll-herstel en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **2 native 7-Zip `.so` (`arm64-v8a` & `x86_64`, `ZIP_STORED`)**, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`, `DuoShop.apk`, `0.7.0.3` / `versionCode 28`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.7.0.3 op Duo & Telefoon)

- **Telefoon Home (`Raster` & `Rij` in Licht én Donker, 1080 × 2400 portret)**: wisselen van `Raster` naar `Rij` toont uitsluitend de 1-koloms lijst op strak ivoor/obsidiaan zonder enige achterblijvende tegels erachter; `ChipBar` toont ook `GB`/`NES`/overige actieve bronconsoles.
- **Duo Home (`1920 × 1080` boven + `1280 × 960` onder)**: strakke **DuoShop › Winkel** bovenbalk, grote spelhoes + `Map: <sys> · uitpakken`, volledige bovenbalk (`Alle spellen`, `[X] 🔍`, `[▦ | ☰]`, `Filter`), dubbele focusring, `[R3] Menu` en 6-knops dock.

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
