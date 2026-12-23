# DuoShop 0.7.0.0 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.7.0.0`, `versionCode 25`, omvang **35.505.879 bytes (33,86 MB)** (inclusief 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, 2-thread 1 MiB SAF-pijplijn, autonome `DownloadService` + `BackgroundRunner`, multi-engine `DirectDownloader`/`RealDebrid`/`AllDebrid`/`TorBox`, adaptief winkeltas-app-icoon, 114 retro console-icoontjes, 7 UI-geluidseffecten en naadloze crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.6.0.2 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `77220d5ff89b33eaa9af0bf9cba17a7651ed1160c840db8d3f32713f3ec7c125`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`77220d5f…`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 609 tests** (`-e saf yes -e flow yes -e dual yes -e bluelive yes -e github yes`), inclusief **native C++ 7-Zip (`Archives.native7zReady()`, `unpack7zNative` + zero-copy `Reply.localFile` SAF-readback)**, **`DirectDownloader` host-allowlist & HTTP 206 Range-parsing**, **`RealDebrid` REST v1.0 & `AllDebrid` v4/v4.1 contracten & CDN-allowlists**, **`DownloadMethod`-beleid**, **persistente `DownloadQueue` + `Store` wachtrij zonder *"Al een download bezig"*-blokkade**, **6-rijen Instellingen (`Downloadmethode`, `Cloud-accounts`, `Bronnen`, `Opslag`, `Beeld`, `Updates`)**, **behoud van spelhoes/score/genre/methode op voltooide downloads**, **Duo toetsenbord (`X`/`R1` spatie, `Y`/`L1` wissen, `L2` leeg, `B` sluiten)**, **5 ROM-bronnen**, **`OwnedRoms`**, 5 live BlueRoms-checks én live tokenloze GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 521 tests** (`-e flow yes -e bluelive yes`, tweede virtuele display verwijderd; live GitHub-OTA op dezelfde binary bevestigd in de Dual-run). Bevestigt volledige werking van enkel scherm, 6-rijen `Instellingen`, `DownloadMethod`, `DownloadQueue`, `RealDebrid`/`AllDebrid`/`DirectDownloader`, native C++ 7-Zip, live BlueRoms en schone `Transfer`-annulering. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 22 tests** (`-e phone yes`) op 1080 × 2400 portret: `ChipBar`, 2-koloms `Raster` & 1-koloms `Rij`, `SoloPage` `RowHolder`-recycling + touch-safe `ListGlide`, 1-scherm TorBox API-sleutelwizard (`FLAG_SECURE`), rotatie en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **2 native 7-Zip `.so` (`arm64-v8a` & `x86_64`, `ZIP_STORED`)**, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`, `0.7.0.0` / `versionCode 25`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.7.0.0)

- **Light Mode Home (`Downloads` gefocust in onderste dock)**: haarscherpe rode **`Downloads`**-tekst op lichte balk (voorheen onzichtbaar wit) met dubbele focusring
- **Duo `Downloads` (voltooide PS2-download met echte hoes, boven + onder)**: volledige *FIFA Street* box art + warme bokeh-achtergrond boven én scherpe spelhoes-thumbnail onder, met `Direct Turbo` + `PS2` badges en snelle *Downloadmethode*-balk (`Achtergrond-downloads actief ✓`)
- **Duo `Instellingen › Downloadmethode` (onder)**: alle 6 opties (`Automatisch`, `Direct (Turbo HTTPS)`, `TorBox`, `Real-Debrid` (`RD`), `AllDebrid` (`AD`) en `Methode kiezen bij downloaden`) met eigen kleurrijke badges, volledig op één scherm zonder scrollen
- **Duo `Instellingen › Bronnen` & `Sorteren & filteren` (onder)**: alle 7 rijen haarscherp zonder zwarte fading-lijnen en met volledig zichtbare header + regenboogstreep
- **Duo Controller-toetsenbord (`Winkel › Zoek in de winkel`, onder)**: **`[Y] ⌫ Wis`**, **`[X] Spatie`**, **`[L2] Leeg`** zonder enige overlap en met heldere toets-legende in de bovenbalk

## Grenzen van de proef

Geen fysieke Retroid Pocket Duo en geen fysieke SD-kaart gebruikt tijdens deze geautomatiseerde tests. Op de emulators is geen echte TorBox-, Real-Debrid- of AllDebrid-sleutel opgeslagen.

## Zelf bouwen op Windows

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python tests\pakket.py
```
