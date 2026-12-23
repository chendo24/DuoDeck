# DuoDeck 2.10.2 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.10.2`, `versionCode 22`, omvang **2.811.450 bytes** (inclusief adaptief winkeltas-app-icoon, 114 retro console-icoontjes, 7 UI-geluidseffecten en naadloos herhalende OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.10.1 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `c8016a925ad8fff9ce08fe0ff35ac8544b51f05118c715d284a4fae00d27fb0f`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`c8016a92…`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 516 tests** (`-e flow yes -e dual yes -e bluelive yes -e github yes`), inclusief **5-rij `Instellingen` met `Bronnen`-tabblad** (*BlueRoms*, *Retrostic*, *Internet Archive* toggles), **Retrostic & Internet Archive (FMHY) unit-checks & lazy directe ZIP-resolutie**, **nul-flits in-place Favorieten toggle**, **cinematische `MediaLightbox` met `L1`/`R1`/D-pad/`B`**, **2-schermen combo `LoadingOverlay` (die ook `second.refresh()` overleeft)**, **opgetilde goud-witte `B Terug ↔ A Bevestigen` focusrand**, **34-console `L1`/`R1`-cyclus**, **`L2`/`R2` naast het spellenraster**, **60/120Hz `ListGlide`-scrolling**, 5 live BlueRoms-checks én live tokenloze GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 489 tests** (`-e flow yes -e bluelive yes`, tweede virtuele display verwijderd; live GitHub-OTA op dezelfde binary bevestigd in de Dual-run). Bevestigt volledige werking van enkel scherm, `SoloLoaderView`, `MediaLightbox`, `ListGlide`, `Bronnen`-toggles, live BlueRoms en SAF-opslag. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 22 tests** (`-e phone yes`) op 1080 × 2400 portret: `ChipBar`, 2-koloms `Raster` & 1-koloms `Rij`, `SoloPage` `RowHolder`-recycling + touch-safe `ListGlide`, 1-scherm TorBox API-sleutelwizard (`FLAG_SECURE`), rotatie en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (2.10.2)

- **Duo 2-schermen combo laadscherm (boven + onder tegelijk)**: zwevende blauwe retro ROM-cartridge met 4-kleuren sonar en neergaande lichtstraal op het bovenscherm + bijpassende opvangstraal, gloeiend gouden pakketje, verende **DuoDeck-winkeltas** en komeetbalk op het onderscherm
- **Duo `MediaLightbox` fotoviewer (boven)**: volledig scherm donker theater, haarscherpe screenshot, zijpijlen, teller + sluitknop en klikbare/scrollbare filmstrip onderaan
- **Duo `Store Command Deck` (onder) + Spelpagina (boven)**: alles past strak zonder scrollen in één beeld, inclusief gouden focusrand op de hoofdknop
- **Duo `Instellingen` & `Bronnen` (boven + onder)**: alle 5 instellingenrijen passen zonder scrollen; `Bronnen` toont `BR`/`RS`/`IA`-badges met groene `Aan` / grijze `Uit`-pillen en consistente 24-consoletelling
- **Duo-startscherm (onder)**: zijwaartse paginaknoppen naast de spellen (weg van de onderste dock), holle viewfinder-cursor en compacte 5-tab dock
- **Duo `Downloads` (onder)**: symmetrische randen, console-icoontjes en hoog-contrast rode verwijderactie zonder afknippen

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
