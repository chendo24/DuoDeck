# DuoShop 0.6.0.1 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.6.0.1`, `versionCode 23`, omvang **2.815.546 bytes** (inclusief adaptief winkeltas-app-icoon, 114 retro console-icoontjes, 7 UI-geluidseffecten en naadloos herhalende OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.10.2 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `a5e563b7813ca1d35292a8d483e54949c2cabec8ebe8f5dfea8b843263e80d31`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`a5e563b7…`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 529 tests** (`-e flow yes -e dual yes -e bluelive yes -e github yes`), inclusief **Store Command Deck `Map & opties` → `DPAD_LEFT` → `Spelinfo`** echte asynchrone regressietest, **`OwnedRoms` SAF-scanner & titelnormalisatie (zonder sequel-botsingen)**, **bron op downloadknop (`Via BlueRoms`) & opt-in `Bron kiezen bij downloaden` (`Kies bron`)**, **4-delige updater-versievergelijking (`0.6.0.1 < 0.6.0.2 < 0.6.1.0`)**, **uniforme `DuoShop › <Sectie>` bovenbalk met winkeltaslogo & ontbrekende-setup-only chips**, **speelse spel-laadanimatie (`drawGameParade`)**, 5 live BlueRoms-checks én live tokenloze GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 495 tests** (`-e flow yes -e bluelive yes`, tweede virtuele display verwijderd; live GitHub-OTA op dezelfde binary bevestigd in de Dual-run). Bevestigt volledige werking van enkel scherm, links-naar-rechts bovenbalkfocus, `SoloPage` zonder `Kies bron`-botsing, `OwnedRoms`, live BlueRoms en SAF-opslag. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 22 tests** (`-e phone yes`) op 1080 × 2400 portret: `ChipBar`, 2-koloms `Raster` & 1-koloms `Rij`, `SoloPage` `RowHolder`-recycling + touch-safe `ListGlide`, 1-scherm TorBox API-sleutelwizard (`FLAG_SECURE`), rotatie en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`, `0.6.0.1` / `versionCode 23`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.6.0.1)

- **Duo Home (`DuoShop › Winkel`, boven)**: scherp winkeltaslogo + `DuoShop › Winkel`, geen overbodige `"Uitgave"`-pil of groene vinkjes, uitsluitend nuttige status- en opslaginfo
- **Duo Speldetail (`DuoShop › PlayStation 2`, boven + onder)**: bestandsformaatpil (`7Z`), rustige genre/jaar-regel, 3 screenshots, **`Via BlueRoms · 1× TorBox`** op de downloadknop en gouden focus op **`Spelinfo`** na echte hardware-`DPAD_LEFT` vanaf **`Map & opties`**
- **Duo `Systemen` (`DuoShop › Systemen`, boven + onder)**: uniforme bovenbalk gelijk aan de startpagina, nul `"1 spel geladen"`-ruis, nul afgeknipte tekst
- **Duo `Instellingen › Bronnen` (onder)**: alle 5 rijen passen zonder scrollen inclusief `Bron kiezen bij downloaden · Uit`
- **Duo spel-laadanimatie (`drawGameParade`, onder)**: 3 vrolijke tuimelende retro-cartridges springend in de verende **DuoShop-winkeltas** met sterrenvonkjes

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
