# DuoDeck 2.10.1 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.10.1`, `versionCode 21`, omvang **2.786.874 bytes** (inclusief adaptief winkeltas-app-icoon, 114 retro console-icoontjes, 7 UI-geluidseffecten en naadloos herhalende OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.10.0 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `458cd2d8562e3fdcfec1c4d61e586740f24d19e5c4a3a53a2cadf0afa6260bb8`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`458cd2d8…`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 502 tests** (`-e flow yes -e dual yes -e bluelive yes -e github yes`), inclusief **echte `InputDispatcher` `DPAD_DOWN`-scroll in `Bladeren`** (`pos=10, top=606, inView=1`), **Duo bevestigingsdialoog (*Handmatig bijwerken*) `Terug ↔ Browser` zonder grijze focuswaas**, **holle retro focuscursor**, **logische `L1`/`R1`-systeemcyclus** (`DS → 3DS → GBA → SNES → N64 → GC` over alle 22 BlueRoms-consoles zonder krimpen), **geïsoleerde lopende achtergronddownload** (nooit *"Lopende download"* op andere spellen), **60fps `Downloads.SmoothBar`** + **Uit lijst verwijderen** & **Voltooide downloads wissen**, **`LoadingOverlay` op beide schermen**, **4-rij BlueRoms + TorBox `Instellingen`**, 5 live BlueRoms-checks én live tokenloze GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 478 tests** (`-e flow yes -e bluelive yes -e github yes`, tweede virtuele display verwijderd). Bevestigt volledige werking van enkel scherm, landschap-`ListShelf`, 1-scherm TorBox-wizard, uitklapbare Downloads met `SmoothBar`, `LoadingOverlay`, logische `L1`/`R1`, live BlueRoms, live GitHub-OTA en SAF-opslag. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 22 tests** (`-e phone yes`) op 1080 × 2400 portret: `ChipBar` met BlueRoms console-icoontjes, vernieuwd vectorhartje op `SoloPage`, 2-koloms `Raster` & 1-koloms `Rij` met zachte scrollfades, `Spelgegevens`-knop, 1-scherm TorBox API-sleutelwizard (`FLAG_SECURE`), rotatie en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (2.10.1)

- **Android app-drawer (`DuoSolo26`)**: nieuw adaptief **eShop-stijl winkeltas-icoon** met D-pad en Super Famicom-knoppen
- **Duo-onderscherm `Bladeren` (`10 / 27`)**: `Nintendo 64` na 9× echte `input keyevent 20` fysiek in beeld gescrold en rood uitgelicht
- **Duo-onderscherm `Handmatig bijwerken`**: na `DPAD_LEFT`/`DPAD_RIGHT` kraakheldere gouden focusring op `Browser` met nul grijze waas
- **Duo-onderscherm `Instellingen`**: strakke 4-rij indeling (`TorBox`, `Opslag en uitpakken`, `Beeld en bediening`, `Updates · 2.10.1`) zonder ScreenScraper of extra bronnen
- **Duo-onderscherm spellenraster**: nieuwe **100% holle crimson-gouden retro viewfinder-focuscursor** met 4 hoekbeugels (nul wit vlak)

## Grenzen van de proef

Geen fysieke Retroid Pocket Duo en geen fysieke SD-kaart gebruikt tijdens deze geautomatiseerde tests. Op de emulators is geen echte TorBox API-sleutel opgeslagen.

## Zelf bouwen op Windows

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python tests\pakket.py
```
