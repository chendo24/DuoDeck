# DuoShop 0.6.0.2 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.6.0.2`, `versionCode 24`, omvang **3.540.538 bytes** (inclusief native `.7z`-uitpakondersteuning via Apache Commons Compress 1.27.1 & Tukaani XZ 1.10, adaptief winkeltas-app-icoon, 114 retro console-icoontjes, 7 UI-geluidseffecten en naadloze crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.6.0.1 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `bec76f7a13c10d6dbcf9f737c56b05cc3254e04c7c23e265081b49540819eea6`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`bec76f7a…`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 546 tests** (`-e flow yes -e dual yes -e bluelive yes -e github yes`), inclusief **5 ROM-bronnen (`BlueRoms`, `HexRom`, `ConsoleROMs`, `Retrostic`, `PS2 CHD`, nul Internet Archive / nul Usenet)**, **native `.7z`-uitpaktest (`Archives.unpack7z` + SAF-readback)**, **dynamische Retro vs Xbox controller-indeling (`Controls`)**, **Sorteren & filteren (`L3` / top-right `Filter`)**, **multi-game `downloadQueue`**, **live TorBox seeders/peers/snelheid + active/free downloadslots (`Box.slots` + `MagnetChecks` + `StoreChecks`)**, **Rij-modus `R1`/`L1` crash-regressie vanuit *Alle spellen***, **Duo controller-toetsenbord met D-pad+A/`R1`/`L1`**, **`OwnedRoms`**, 5 live BlueRoms-checks én live tokenloze GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 509 tests** (`-e flow yes -e bluelive yes`, tweede virtuele display verwijderd; live GitHub-OTA op dezelfde binary bevestigd in de Dual-run). Bevestigt volledige werking van enkel scherm, `Filter`, 6-rijen `Beeld en bediening` incl. `Knoppenindeling`, `OwnedRoms`, `.7z`-uitpakken, TorBox-slots, live BlueRoms en SAF-opslag. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 22 tests** (`-e phone yes`) op 1080 × 2400 portret: `ChipBar`, 2-koloms `Raster` & 1-koloms `Rij`, `SoloPage` `RowHolder`-recycling + touch-safe `ListGlide`, 1-scherm TorBox API-sleutelwizard (`FLAG_SECURE`), rotatie en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`, `0.6.0.2` / `versionCode 24`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.6.0.2)

- **Duo Home (`DuoShop › Winkel`, boven + onder)**: vloeiend zwevend selectieframe zonder sterretjes, hartje strak binnen de rechterbovenhoek zonder overlapping, **`[Y] ♡`** rechtsboven op het bovenscherm en **`Filter`**-knop rechtsboven op het onderscherm
- **Duo Controller-toetsenbord (`Winkel › Zoek in de winkel`, onder)**: live tekstbalk met dynamische sneltoets-legende (`Y ⌫ · R1 ␣ · Start ✓`) en heldere focus-highlight bij D-pad + `A` typen
- **Duo `Sorteren & filteren` (onder)**: *Populair*, *Hoogste rating (`★`)*, *Naam (`A → Z`)*, *Kleinste/Grootste eerst*, *Genre* en *Alleen nog niet in ROM-map* passen volledig op één scherm
- **Duo `Instellingen › Bronnen` (onder)**: *BlueRoms*, *HexRom*, *ConsoleROMs*, *Retrostic*, *PS2 CHD*, *Bron kiezen bij downloaden* en *Bronnen verversen* volledig zichtbaar zonder scrollen en zonder Internet Archive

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
