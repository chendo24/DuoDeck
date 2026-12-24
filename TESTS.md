# DuoShop 0.8.0.4 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.8.0.4`, `versionCode 36`, omvang **35.587.799 bytes (33,94 MB)** (volledige 4-agent UX-deduplicatie + 2-agent adversariële verificatie voor strikt *één knop, één functie* over Duo boven+onder, Eén scherm en Telefoon, `0` compilerwaarschuwingen onder `javac -Xlint:all,-serial,-deprecation,-options -Werror`, 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.8.0.3 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `123c07bd07d188eb9e08c057685bcd0fe0bc98d1e22aff8df3566573e8f59d0d`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.8.0.4`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 705 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief alle nieuwe `0.8.0.4` *één knop, één functie*-regressietests (`Spelgegevens` `A` op filmstrip opent geen dubbele lightbox + nul fallback-duplicaten, Duo Store 2-tegel single-offer & 3-tegel multi-offer Bento zonder dubbele Favoriet/A Bevestigen, Duo-toetsenbord zonder dubbele `L1`/`R1`, welkomstscherm met exact 2 unieke knoppen, opgeruimd `Bladeren`), SAF, native C++ 7-Zip, 5 live BlueRoms-checks, live GitHub-OTA-check en live boven+onderscherm visuele inspectie. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 599 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld op `1280×960`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 portret) + 150-event `monkey`-stresstest (**0 crashes**) + live visuele QA-inspectie van Home, Spelpagina (boven & gescrold) en Instellingen (`0.8.0.4`). |
| Lint- & pakketchecks | `javac -Xlint:all,-serial,-deprecation,-options -Werror`: **0 waarschuwingen**. `tests/pakket.py`: **OK** (`0.8.0.4` / `versionCode 36`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Ruitjespapier (broncode bovenop `0.8.0.4`)

De cijfers hierboven horen bij de uitgebrachte APK. Voor de nieuwe tekenlaag zijn dezelfde tests gedraaid in Robolectric (Android 16, zonder toestel en zonder netwerk): twee schermen, één scherm en telefoon, plus alle groepen zonder scherm. De tests die internet, echte SAF-mappen of een GitHub-update nodig hebben zijn daarbij overgeslagen; draai die met `build.ps1 -Tests` op een emulator of toestel. Snelheid, aanraken en scherpte op de echte Retroid Pocket Duo zijn nog niet gemeten.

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
