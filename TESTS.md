# DuoDeck 2.9.0 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.9.0`, `versionCode 19`, omvang **390.158 bytes** en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.8.1 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `28e9b7e1af76c1b5153173effe65762c4000c52d1a938347d745815828f0496a`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`28e9b7e1…`)

| Proef | Resultaat |
| --- | --- |
| [Twee displays (`Deck36`, `emulator-5676`)](tests/resultaten.txt) | **OK 537 tests** (`-e dual yes -e saf yes -e flow yes -e bluelive yes -e github yes`), inclusief dynamische **3 × 2 Duo-kaarten** op `1280 × 960`, **4 × 2** op `1920 × 1080`, Gaussian-geblurde ambient box-art, glijdende focusring, geanimeerde paginawissel & `[▦ | ☰]`-pil, `Main.loadMoreBlue()` race-bescherming, 5 live BlueRoms-checks én live tokenloze GitHub-OTA-check. `base.apk` readback bytegelijk. |
| [Eén display (`Deck36`, `emulator-5676`)](tests/resultaten-enkel.txt) | **OK 520 tests** (`-e saf yes -e flow yes`, tweede virtuele display verwijderd). Ambient box-art zonder kleurlek naar het tekstvlak, dynamische 4 × 2 kaarten, `Rij`-weergave, fading edges, native M3 vensterovergangen en SAF-opslag. |
| [Telefoon (`DuoSolo26`, `emulator-5680`)](tests/resultaten-telefoon.txt) | **OK 27 tests** (`-e phone yes`) op 1080 × 2400 portret: 2-koloms `Raster` én 1-koloms `Rij`, zachte scroll-edge fades zonder harde cut-offs, regressietest voor afwezigheid van de zinloze `↓ Meer`-knop op spelpagina's, `Media.makeAmbient()` 36×36 blur-check, werkende `Bronnen`-knop, rotatie, lange lijsten (`Zichtbare platformen`), Torznab-invoer en in-app TorBox-loginwizard (`FLAG_SECURE`, geen QR). `base.apk` readback bytegelijk. |
| Volledige telefoon-knoppenaudit & mid-scroll verificatie (`DuoSolo26`) | Elke zichtbare telefoonknop met echte tikken geverifieerd (`+`, `[▦ | ☰]`, `Filter ▾`, `Systemen`, `Downloads`, `Instellingen › Updates › Controleren op updates`, spelpagina `Bronnen` en `< Terug naar de winkel`) + visuele mid-scroll opname voor zachte boven- en onderfades. |
| Live TorBox + BlueRoms + WebDAV end-to-end | Volledige keten geverifieerd met tijdelijke sessiesleutel (0 opslag op schijf/emulator): BlueRoms SNES-ROM → opgeschoonde 40-tekens BTIH-magnet → TorBox `createtorrent` → `myitem?id=…&files=true&bypass_cache=true` → `webdav.torbox.app` `HTTP 200` (exact 702.882 B, `PK\x03\x04`) → geldig `.sfc`-ROM (1.048.576 B) uitgepakt → direct verwijderd met `controltorrent` (`delete: true`). |
| Live GitHub-OTA zonder token | Live geslaagd op `Deck36` (`PASS 382`) tegen het publieke `chendo24/DuoDeck` (incl. `release-assets.githubusercontent.com`-redirect, SHA-256 en certificaat `a68ae2e5…`). |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 systemen, 101 ES-DE, 85 DAT-indexen, uitsluitend `Chakra Petch` aanwezig; 0 oude bundels). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |
| [Online catalogusaudit](tests/catalogi-resultaat.txt) | `tests/catalogi.py --online`: 115 systemen, 101 ES-DE-koppelingen, 183 ES-DE-mappen gecontroleerd, 85 indexen, 27.297 vermeldingen geïnspecteerd, `errors []`. |

## Visueel gecontroleerde schermopnamen (2.9.0)

- [telefoon.png](screenshots/telefoon.png) & [telefoon-rij.png](screenshots/telefoon-rij.png) — staande telefoon met ongecropte afgeronde box-art op geblurde ambient-achtergrond, gladde randfades op `ChipBar` en onderste navigatiebalk
- [telefoon-spel.png](screenshots/telefoon-spel.png) & [telefoon-spel-details.png](screenshots/telefoon-spel-details.png) — spelpagina met ambient-geblurde hero, vloeiende rechter fading-edge op `Schermafbeeldingen` en `Meer op PlayStation 2`, volle `< Terug naar de winkel`-knop (zonder `↓ Meer`) en 2-knops `Bronnen | Map & opties`-balk
- [enkel.png](screenshots/enkel.png), [enkel-donker.png](screenshots/enkel-donker.png), [enkel-rij.png](screenshots/enkel-rij.png) & [spel-enkel.png](screenshots/spel-enkel.png) — landschap één scherm met ambient box-art, scherpe witte/donkere labelvlakken en vloeiende fades
- [duo.png](screenshots/duo.png) (`boven.png` + `onder.png`), [duo-donker.png](screenshots/duo-donker.png), [onder-rij.png](screenshots/onder-rij.png), [duo-spel-boven.png](screenshots/duo-spel-boven.png) & [duo-spel-onder.png](screenshots/duo-spel-onder.png) — Retroid Pocket Duo licht & donker met subtiele ambient-gloed boven en 3 × 2 ambient box-art kaarten beneden
- [schermmodus.png](screenshots/schermmodus.png), [zichtbare-platformen.png](screenshots/zichtbare-platformen.png), [instellingen-boven.png](screenshots/instellingen-boven.png) & [instellingen-onder.png](screenshots/instellingen-onder.png) (`Updates · 2.9.0`)
- Plus lokaal visueel geverifieerde mid-scroll opname op telefoon (zachte boven- en onderfade zonder harde cut-offs) en **Bronnen voor dit spel**

## Grenzen van de proef

Geen fysieke Retroid Pocket Duo, geen fysieke SD-kaart en geen live privé-indexer gebruikt tijdens deze geautomatiseerde tests. De tijdelijke TorBox-verificatie is volledig buiten het toestel/repo uitgevoerd en direct opgeruimd; op de emulators is geen echte API-sleutel opgeslagen.

## Zelf bouwen op Windows

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python tests\pakket.py
```
