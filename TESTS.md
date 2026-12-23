# DuoDeck 2.10.0 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.10.0`, `versionCode 20`, omvang **2.794.926 bytes** (inclusief 114 retro console-icoontjes, 7 UI-geluidseffecten en naadloos herhalende OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.9.0 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `8909c2c14529c7be845998cb28b3e8f47bc6f725496186a0b48ef43c073055f8`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`8909c2c1…`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 514 tests** (`-e flow yes -e dual yes -e bluelive yes -e github yes`), inclusief **Top-Header Focus Bar** (`Alle spellen` → `Zoeken` → `[▦ | ☰]` → `+ Bronnen`), **horizontale navigatie op dezelfde rij met paginawissel**, oneindig verticaal scrollende **`ListShelf` Rij-modus**, **Store Command Deck** (Hero CTA + 3 Bento-tegels + 1-klik `Terug`), **`Systemen` 12+ rijen D-pad-scroll**, **1-klik `DPAD_DOWN` vanaf laatste rij (*Prowlarr koppelen*) naar `Terug`**, uitklapbare **Accordion `Downloads`**, 1-scherm **TorBox API-sleutelwizard**, **`Account controleren`-dialoog**, 114 **`ConsoleIcons`**, **`SoundEngine`**, 5 live BlueRoms-checks én live tokenloze GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 494 tests** (`-e flow yes -e bluelive yes -e github yes`, tweede virtuele display verwijderd). Bevestigt volledige werking van enkel scherm, landschap-`ListShelf`, 1-scherm TorBox-wizard, uitklapbare Downloads, ScreenScraper, live BlueRoms, live GitHub-OTA en SAF-opslag. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 27 tests** (`-e phone yes`) op 1080 × 2400 portret: `ChipBar` met retro console-icoontjes, vernieuwd vectorhartje op `SoloPage`, 2-koloms `Raster` & 1-koloms `Rij` met zachte scrollfades, 1-scherm TorBox API-sleutelwizard (`FLAG_SECURE`), rotatie, lange lijsten en Torznab-invoer. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (2.10.0)

- Duo-onderscherm met **gouden focusring op de bovenbalk** (`Zoeken` / `[▦ | ☰]` / `+ Bronnen`)
- Duo-onderscherm in **oneindig verticaal scrollende `Rij`-weergave** met zachte boven- en onderfade in het niets
- Duo-onderscherm **Store Command Deck** (rode Hero Download-CTA + 3 ongeclipte Bento-tegels `Favoriet | Bronnen | Map & opties` + `TorBox / ROM-map`-pills + strakke `< Terug`-balk)
- Duo-bovenscherm met **N64-hardwareicoon**, vernieuwd hartjeslogo, aanraakbare `TorBox koppelen` / `ROM-map kiezen` pills, 3 gameplay-screenshots en scherpe PAL-hoes
- Telefoon (`1080 × 2400`): **`ChipBar` met retro handheld-icoontjes** (`DS`, `3DS`, `GBA`, `GBC`) en vernieuwd vectorhartje op de spelpagina

## Grenzen van de proef

Geen fysieke Retroid Pocket Duo, geen fysieke SD-kaart en geen live privé-indexer gebruikt tijdens deze geautomatiseerde tests. Op de emulators is geen echte TorBox API-sleutel opgeslagen.

## Zelf bouwen op Windows

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python tests\pakket.py
```
