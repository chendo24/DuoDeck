# DuoShop 0.7.0.1 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.7.0.1`, `versionCode 26`, omvang **35.522.263 bytes (33,88 MB)** (inclusief 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, zero-copy ZIP/7Z-uitpakken zonder dubbele downloads, in-app **Bibliotheek** met veilig verwijderen uit ROM-mappen, dubbelscherm **`Spelgegevens`** met interactieve fotogalerij, 4-laags `R1`-lijstmodus crashfix, top-bar downloadvoortgang op Duo, volledig werkende **`[Y]`/`[X]`** knop-hints, `MediaLightbox` filmstrip-fix, opgeschoonde **Automatisch / Direct Turbo / TorBox**-route zonder Real-Debrid/AllDebrid, 114 retro console-icoontjes, 7 UI-geluidseffecten en naadloze crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.7.0.0 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `904be8880468a9e9440462f3e81f29baa454b3b94d6f85e2c2f0e664e44a9aec`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.7.0.1`)

| Proef | Resultaat |
| --- | --- |
| Live `Rij` + `6× R1` crash-repro (`Deck36`, `emulator-5676`) | **PASS (0 crashes)** met echte live BlueRoms-catalogus op *Alle spellen* in `Rij`-lijstmodus gevolgd door 6 snelle `R1`-drukken (`adb shell input keyevent 103`), proces-PID stabiel en lege Android crash-buffer. |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 629 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief **echte SAF `OwnedRoms.scanAll` + `OwnedRoms.deleteEntry` + consolemap-beveiliging**, **`R1` in `Rij`-modus regressie**, **Store `Y` favoriet-sneltoets**, **async `Terug (B)` in `Downloads` → terug naar `Downloads`**, **6-knops dock + `Bibliotheek` (`Terug` na verwijder-prompt → `Bibliotheek`)**, **dubbelscherm `GameInfo` (`Spelgegevens` `L1`/`R1` fotogalerij + `B` → `Store`)**, **`BackgroundRunner` actieve-key deduplicatie**, **Duo `shelfBanner` laat Filter/Raster-Rij zichtbaar tijdens download**, **schone `Downloads` zonder Downloadmethode-clutter**, **alleen Automatisch / Direct Turbo / TorBox (geen Real-Debrid/AllDebrid)**, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 526 tests** (`-e flow yes -e bluelive yes`, tweede HW-display verwijderd). Bevestigt volledige werking van enkel scherm, 6-knops dock (`navStep > 50` op alle 7 resoluties), `Bibliotheek`, `GameInfo`, `Downloads` `Terug`-navigatie, native C++ 7-Zip, live BlueRoms en schone `Transfer`-annulering. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 22 tests** (`-e phone yes` op de definitieve binary `904be888…`, 1080 × 2400 portret): 6-knops onderste balk, `Spelgegevens` (`GameInfo`), `ChipBar`, `Raster` & `Rij`, 1-scherm TorBox-wizard (`FLAG_SECURE`), rotatie en lange lijsten. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 platformen, 101 ES-DE, 85 DAT-indexen, **2 native 7-Zip `.so` (`arm64-v8a` & `x86_64`, `ZIP_STORED`)**, **114 console-icoontjes**, **8 ongecomprimeerde audio-assets (`ZIP_STORED`)**, nul Windows-backslashes in de APK ZIP-directory, uitsluitend `Chakra Petch`, `0.7.0.1` / `versionCode 26`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Visueel gecontroleerde schermopnamen (0.7.0.1 op Duo)

- **Home 6-knops dock (Donker & Licht)**: `Home | Systemen | Bibliotheek | Favorieten | Downloads | Instellingen` strak gecentreerd, scherp nieuw boekenplank-icoontje, foutloze licht/donker contrasten
- **Store Command Deck (boven + onder)**: **`[Y] ♥`** rechtsboven, **`[X] Foto's · 9`** op de spelhoes én **`X Foto's`** rechtsboven in de onderbalk, **`Y · Bewaar`** op de Favoriet-tegel, **`Spelinfo (Foto's & info)`** en rustige `Map: n64 · uitpakken`-pil onder de hoes
- **`MediaLightbox` (boven, `1/11`)**: **thumbnail #1 volledig zichtbaar** aan de linkerrand met complete gouden selectierand (nul afsnijding)
- **Dubbelscherm `Spelgegevens` (`GameInfo`, boven + onder)**: grote cinemafoto op bokeh-achtergrond + gestructureerd speldossier + **`[X] Volledig scherm`** boven; synchrone fotostrip + infokaart + snelle opties (`Volledig scherm`, `Favoriet`, `ROM-map & ZIP`) onder
- **`Bibliotheek` (boven + onder)**: echte ROM (`Metroid Fusion (USA).gba`) automatisch herkend met originele spelhoes boven en uitklapbare **`Spel verwijderen uit map`** (incl. Cocoon-melding) onder
- **`Downloads`, `Instellingen` & `Downloadmethode`**: schone `Downloads` zonder instellingen-rommel, 6 strakke rijen onder `Instellingen` (`Downloadmethode | TorBox | Bronnen | Opslag | Beeld | Updates · 0.7.0.1`) en exact 3 methodes (`Automatisch`, `Direct (Turbo HTTPS)`, `TorBox`) + opt-in schakelaar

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
