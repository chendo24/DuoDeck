# DuoDeck 2.6.3 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.6.3`, `versionCode 15`, omvang **353.131 bytes** en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.6.2 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `6c5ccc4c896f0707b236ea65ee12c9e8600939af0fefe2a5c97ed50bff6b3f6d`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`6c5ccc4c…`)

| Proef | Resultaat |
| --- | --- |
| [Twee displays (`Deck36`, `emulator-5676`)](tests/resultaten.txt) | **OK 518 tests** (`-e dual yes -e saf yes -e flow yes -e bluelive yes -e github yes`), inclusief `PASS 349–350` (updates zonder token + optioneel token), `PASS 365–368` (4 live BlueRoms-checks) en `PASS 369` (**live tokenloze GitHub-OTA-check**: download, SHA-256 & handtekening). `base.apk` readback bytegelijk. |
| [Eén display (`Deck36`, `emulator-5676`)](tests/resultaten-enkel.txt) | **OK 502 tests** (`-e saf yes -e flow yes`). Volle breedte, eigen spelpagina, menu's, editor, SAF-opslag en touch. |
| [Telefoon (`DuoSolo26`, `emulator-5680`)](tests/resultaten-telefoon.txt) | **OK 25 tests** (`-e phone yes`) op 1080 × 2400 portret: 2-koloms rooster, full-screen `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, zichtbare `ChipBar` met `Alle spellen`, `Home`-tab, scrollen, long-press favoriet, rotatie, korte lijsten, `Meer`/`Begin` en Torznab-invoer. `base.apk` readback bytegelijk. |
| Live GitHub-OTA zonder token | `PASS 369`: haalde anoniem de nieuwste stabiele release (`v2.6.2`) op van het publieke `chendo24/DuoDeck`, volgde de geverifieerde `release-assets.githubusercontent.com`-redirect, controleerde SHA-256 en certificaat (`a68ae2e5…`). |
| Live BlueRoms metadata | 4 live controles geslaagd: GBA-browse met scores & paginering, publieke `/game/`-pagina zonder `/download/`-crawl, cover-decode (JPEG-bytes onder `image/png`) en platform-gebonden zoekopdracht. |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 systemen, 101 ES-DE, 85 DAT-indexen, Fredoka & Silkscreen aanwezig, oude bundels en oude fonts afwezig). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |
| [Online catalogusaudit](tests/catalogi-resultaat.txt) | `tests/catalogi.py --online`: 115 systemen, 101 ES-DE-koppelingen, 183 ES-DE-mappen gecontroleerd, 85 indexen, 27.297 vermeldingen geïnspecteerd, `errors []`. |

## Upgrade / OTA opmerking

Op `DeckPack22` (`emulator-5678`) zijn eerder de echte Android `PackageInstaller`-upgrades **2.6 → 2.6.1** en **2.5 (met Startpakket) → 2.6.1** geslaagd met exacte SHA-256-readback (`Match=True`) en schone bronmigratie op de eerdere 2.6.1-kandidaat `a43744586622671fc42a2c5f919bfac5d786b2e98f4ca87026f81c1739333413`. Na snapshot-herstel (`deckpack261`) ging `emulator-5678` offline, waardoor de PackageInstaller-OTA niet opnieuw op de definitieve build `7da33afc…` is gedraaid (zie ook [tests/update.txt](tests/update.txt)).

## Visueel gecontroleerde schermopnamen (2.6.3)

- [telefoon.png](screenshots/telefoon.png) — staande telefoon edge-to-edge met 2 grote kolommen, `Zoeken`, `ChipBar` (`Alle`, `DS`, `3DS`, `GBA`, …) en rode `Home`-tab
- [duo.png](screenshots/duo.png) (`boven.png` + `onder.png`) — licht Nintendo eShop Classic thema op twee schermen met compacte zoekknop en `Home`-tab
- [duo-donker.png](screenshots/duo-donker.png) (`boven-donker.png` + `onder-donker.png`) — OLED-donker thema op twee schermen
- [enkel.png](screenshots/enkel.png) en [enkel-donker.png](screenshots/enkel-donker.png) — landschap één scherm, licht en OLED-donker, met vrijstaande compacte zoekknop naast `Alle spellen`
- [spel-enkel.png](screenshots/spel-enkel.png) en [telefoon-spel.png](screenshots/telefoon-spel.png) — landschap en telefoon spelpagina met tweeregelige `/game/`-metadata (vastgelegd op `2.6.1`)
- [schermmodus.png](screenshots/schermmodus.png), [zichtbare-platformen.png](screenshots/zichtbare-platformen.png), [instellingen-boven.png](screenshots/instellingen-boven.png) en [instellingen-onder.png](screenshots/instellingen-onder.png) — instellingen en consolebadges (vastgelegd op `2.6.1`)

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
