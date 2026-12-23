# DuoDeck 2.7.0 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.7.0`, `versionCode 16`, omvang **369.539 bytes** en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.6.3 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `50e452b96c06b2d93f06639058882202ea758810f8a2547df2216ecc5dabae83`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`50e452b9…`)

| Proef | Resultaat |
| --- | --- |
| [Twee displays (`Deck36`, `emulator-5676`)](tests/resultaten.txt) | **OK 526 tests** (`-e dual yes -e saf yes -e flow yes -e bluelive yes -e github yes`), inclusief `PASS 200–203` (in-app TorBox Custom Tab login & redirect checks), `PASS 355–356` (updates zonder token + optioneel token), `PASS 371–375` (5 live BlueRoms-checks incl. regio/bestanden/schermafbeeldingen) en `PASS 376` (**live tokenloze GitHub-OTA-check**: download, SHA-256 & handtekening). `base.apk` readback bytegelijk. |
| [Eén display (`Deck36`, `emulator-5676`)](tests/resultaten-enkel.txt) | **OK 509 tests** (`-e saf yes -e flow yes`). Volle breedte, retro winkelpagina, uniforme `48dp` knoppen, menu's, editor, SAF-opslag en touch. |
| [Telefoon (`DuoSolo26`, `emulator-5680`)](tests/resultaten-telefoon.txt) | **OK 26 tests** (`-e phone yes`) op 1080 × 2400 portret: 2-koloms rooster, full-screen `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, `ChipBar`, `Home`-tab, scrollen (`TouchShelf.scrollToRow()`), long-press favoriet, rotatie, korte lijsten, `Meer`/`Begin`, Torznab-invoer en in-app TorBox-loginwizard (`FLAG_SECURE`, geen QR). `base.apk` readback bytegelijk. |
| Live GitHub-OTA zonder token | `PASS 376`: haalde anoniem de nieuwste stabiele release (`v2.6.3`) op van het publieke `chendo24/DuoDeck`, volgde de geverifieerde `release-assets.githubusercontent.com`-redirect, controleerde SHA-256 en certificaat (`a68ae2e5…`). |
| Live BlueRoms metadata | 5 live controles geslaagd (`PASS 371–375`): GBA-browse met scores & paginering, publieke `/game/`-pagina zonder `/download/`-crawl, regio/bestanden/schermafbeeldingen, cover-decode en platform-gebonden zoekopdracht. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 systemen, 101 ES-DE, 85 DAT-indexen, uitsluitend `Chakra Petch` aanwezig; `Fredoka`, `Pixelify Sans`, `Silkscreen` en oude bundels afwezig). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |
| [Online catalogusaudit](tests/catalogi-resultaat.txt) | `tests/catalogi.py --online`: 115 systemen, 101 ES-DE-koppelingen, 183 ES-DE-mappen gecontroleerd, 85 indexen, 27.297 vermeldingen geïnspecteerd, `errors []`. |

## Upgrade / OTA opmerking

Op `DeckPack22` (`emulator-5678`) zijn eerder de echte Android `PackageInstaller`-upgrades **2.6 → 2.6.1** en **2.5 (met Startpakket) → 2.6.1** geslaagd met exacte SHA-256-readback (`Match=True`) en schone bronmigratie op de eerdere 2.6.1-kandidaat `a43744586622671fc42a2c5f919bfac5d786b2e98f4ca87026f81c1739333413`. Na snapshot-herstel (`deckpack261`) ging `emulator-5678` offline, waardoor de PackageInstaller-OTA niet opnieuw op de definitieve build `7da33afc…` is gedraaid (zie ook [tests/update.txt](tests/update.txt)).

## Visueel gecontroleerde schermopnamen (2.7.0)

- [telefoon.png](screenshots/telefoon.png) — staande telefoon met retro CRT-kopbalk, uniforme **Chakra Petch**-typografie, `ChipBar`, brede `48dp` **`Log in bij TorBox`**-balk, 2-koloms donkere kaarten en Material Design 3 `80dp` navigatiebalk
- [telefoon-spel.png](screenshots/telefoon-spel.png) — retro spelwinkel-pagina met donkere Hero Band, `54dp` rode `Inloggen & Download`-knop, 4-koloms Highlights-balk, `Schermafbeeldingen`-carrousel, `48dp` snelacties (`Favoriet`, `Bronnen`, `Map & opties`) en `↓ Meer`
- [telefoon-spel-details.png](screenshots/telefoon-spel-details.png) — doorgescrollde spelpagina met volledige `Over dit spel`-specificatietabel, `Emulator-tip`, tikbare `Opslagmap`/`Downloadroute`, `Meer op PlayStation 2`-carrousel en `↑ Begin`
- [spel-enkel.png](screenshots/spel-enkel.png) — landschap één scherm spelwinkel-pagina met geladen schermafbeeldingen en uniforme `48dp` kopknoppen
- [duo.png](screenshots/duo.png) (`boven.png` + `onder.png`) — licht thema op twee schermen met uniforme `Chakra Petch` en Material 3 active pill op de dock
- [duo-donker.png](screenshots/duo-donker.png) (`boven-donker.png` + `onder-donker.png`) — arcade OLED-donker thema op twee schermen
- [enkel.png](screenshots/enkel.png) en [enkel-donker.png](screenshots/enkel-donker.png) — landschap één scherm, licht en arcade OLED-donker, met 6 × 2 donkere kaarten en ruimere Material 3 dock
- [schermmodus.png](screenshots/schermmodus.png), [zichtbare-platformen.png](screenshots/zichtbare-platformen.png), [instellingen-boven.png](screenshots/instellingen-boven.png) en [instellingen-onder.png](screenshots/instellingen-onder.png) — eerdere instellingen-opnamen ter referentie

## Grenzen van de proef

Geen fysieke Retroid Pocket Duo, geen fysieke SD-kaart, geen live privé-indexer, geen ingelogd TorBox- of ScreenScraper-account gebruikt tijdens deze geautomatiseerde tests. Werkelijke beschikbaarheid en downloadsnelheid hangen af van de aanbieder, TorBox en de gekozen emulator.

## Zelf bouwen op Windows

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python tests\pakket.py
python tests\catalogi.py --online
python install\overdracht.py --selftest
```

`build.ps1` gebruikt `aapt2`, `javac`, `d8`, `zipalign` en `apksigner` en tekent met de persoonlijke sleutel in `%LOCALAPPDATA%\DuoDeckSigning`.

```powershell
$s = "emulator-5676"
adb -s $s install -r dist\DuoDeck.apk
adb -s $s install -r dist\Tests.apk
adb -s $s shell pm grant nl.duodeck android.permission.POST_NOTIFICATIONS
adb -s $s shell am instrument -w -e dual yes -e saf yes -e flow yes -e bluelive yes nl.duodeck.tests/nl.duodeck.Checks
```
