# DuoShop 0.9.0.0 · bouw en verificatie

De APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.9.0.0`, `versionCode 37`, en gebruikt dezelfde persoonlijke ondertekeningssleutel als alle versies tot en met 0.8.0.4. `build.ps1` bouwt en ondertekent hem en schrijft `dist/DuoShop.apk.sha256`; omvang en SHA-256 staan bij de [release](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.0.0). Compileren met `javac -Xlint:all,-serial,-deprecation,-options -Werror` geeft **0 waarschuwingen**.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Versie `0.9.0.0`

De tests uit `tests/` zijn gedraaid in Robolectric (Android 16, zonder toestel en zonder netwerk): twee schermen, één scherm en telefoon, plus alle groepen zonder scherm. De tests die internet, echte SAF-mappen of een GitHub-update nodig hebben zijn daarbij overgeslagen; draai die met `build.ps1 -Tests` op een emulator of toestel. Snelheid, aanraken en scherpte op de echte Retroid Pocket Duo zijn nog niet gemeten.

## Vorige release: verificatiematrix op Android 16 (`0.8.0.4`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 705 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief alle nieuwe `0.8.0.4` *één knop, één functie*-regressietests (`Spelgegevens` `A` op filmstrip opent geen dubbele lightbox + nul fallback-duplicaten, Duo Store 2-tegel single-offer & 3-tegel multi-offer Bento zonder dubbele Favoriet/A Bevestigen, Duo-toetsenbord zonder dubbele `L1`/`R1`, welkomstscherm met exact 2 unieke knoppen, opgeruimd `Bladeren`), SAF, native C++ 7-Zip, 5 live BlueRoms-checks, live GitHub-OTA-check en live boven+onderscherm visuele inspectie. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 599 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld op `1280×960`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 portret) + 150-event `monkey`-stresstest (**0 crashes**) + live visuele QA-inspectie van Home, Spelpagina (boven & gescrold) en Instellingen (`0.8.0.4`). |
| Lint- & pakketchecks | `javac -Xlint:all,-serial,-deprecation,-options -Werror`: **0 waarschuwingen**. `tests/pakket.py`: **OK** (`0.8.0.4` / `versionCode 36`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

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
