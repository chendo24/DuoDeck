# DuoDeck 2.8.1 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.8.1`, `versionCode 18`, omvang **381.827 bytes** en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.8.0 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `b7a3b246eaf767466fb8d8713426a9185d69de1e24dfcb17d2457d4d9afa165b`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`b7a3b246…`)

| Proef | Resultaat |
| --- | --- |
| [Twee displays (`Deck36`, `emulator-5676`)](tests/resultaten.txt) | **OK 536 tests** (`-e dual yes -e saf yes -e flow yes -e bluelive yes`), inclusief dynamische **3 × 2 Duo-kaarten** op `1280 × 960`, **4 × 2** op `1920 × 1080`, **Weergave (`Raster` / `Rij`)**-schakelaar, `Main.loadMoreBlue()` source-race-bescherming, lange ROM-bestandsnaam `myitem`-WebDAV-fallback & 422-fallback, BlueRoms `approxSize`-tolerantie, `Updates.formatNotes()`, `Transfer.Task.formatSpeed()` en 5 live BlueRoms-checks. `base.apk` readback bytegelijk. |
| [Eén display (`Deck36`, `emulator-5676`)](tests/resultaten-enkel.txt) | **OK 520 tests** (`-e saf yes -e flow yes`, tweede virtuele display verwijderd). Dynamische 4 × 2 kaarten, 1-koloms `Rij`-weergave, strakke onderste paginatelling, retro winkelpagina, uniforme `48dp`-knoppen, SAF-opslag en touch. |
| [Telefoon (`DuoSolo26`, `emulator-5680`)](tests/resultaten-telefoon.txt) | **OK 26 tests** (`-e phone yes`) op 1080 × 2400 portret: 2-koloms `Raster` én 1-koloms `Rij`, edge-to-edge zonder lege onderbalk, `ChipBar`, `Home`-tab, regressietest voor werkende spelpagina-**Bronnen**-knop (`Store.sourcesSheet()`), rotatie zonder race, korte lijsten, `Meer`/`Begin`, Torznab-invoer en in-app TorBox-loginwizard (`FLAG_SECURE`, geen QR). `base.apk` readback bytegelijk. |
| Volledige telefoon-knoppenaudit & gebaren-insets (`DuoSolo26`) | Elke zichtbare telefoonknop met echte tikken geverifieerd: `+` (`Bronnen`), `[▦ | ☰]` (`Rij`/`Raster`), `Filter ▾` (`Bladeren`), `Systemen`, `Downloads`, `Instellingen › Updates › Controleren op updates` én spelpagina **`Bronnen`** (`Bronnen voor dit spel`, 1-regelige kop boven Super Famicom-streep). Met echte Android gesture-navigatiebalk + punch-hole uitsparing visueel geverifieerd: **0 lege beige balk** onderaan. |
| Live TorBox + BlueRoms + WebDAV end-to-end | Volledige keten geverifieerd met tijdelijke sessiesleutel (0 opslag op schijf/emulator): BlueRoms SNES-ROM → opgeschoonde 40-tekens BTIH-magnet → TorBox `createtorrent` → `myitem?id=…&files=true&bypass_cache=true` → `webdav.torbox.app` `HTTP 200` (exact 702.882 B, `PK\x03\x04`) → geldig `.sfc`-ROM (1.048.576 B) uitgepakt → direct verwijderd met `controltorrent` (`delete: true`). |
| Live GitHub-OTA zonder token | Geverifieerd tegen het publieke `chendo24/DuoDeck` (incl. `release-assets.githubusercontent.com`-redirect, SHA-256 en certificaat `a68ae2e5…`). |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 systemen, 101 ES-DE, 85 DAT-indexen, uitsluitend `Chakra Petch` aanwezig; 0 oude bundels). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |
| [Online catalogusaudit](tests/catalogi-resultaat.txt) | `tests/catalogi.py --online`: 115 systemen, 101 ES-DE-koppelingen, 183 ES-DE-mappen gecontroleerd, 85 indexen, 27.297 vermeldingen geïnspecteerd, `errors []`. |

## Visueel gecontroleerde schermopnamen (2.8.1)

- [telefoon.png](screenshots/telefoon.png) & [telefoon-rij.png](screenshots/telefoon-rij.png) — staande telefoon met strakke uitlijningsas (`DuoDeck`, `ChipBar`, `Stap 1/2`-banner, kaarten), gelijke `32dp` **`[▦ | ☰]`** & **`Filter ▾`** pill-knoppen, `+`-knop op gelijke hoogte en doorlopende witte navigatiebalk zonder lege onderbalk
- [telefoon-spel.png](screenshots/telefoon-spel.png) & [telefoon-spel-details.png](screenshots/telefoon-spel-details.png) — spelwinkel-pagina op telefoon met werkende **`Bronnen`**-knop, 1-tik `Opslagmap`-wizard, gameplay-screenshots en gerelateerde titels
- [enkel.png](screenshots/enkel.png), [enkel-donker.png](screenshots/enkel-donker.png) & [enkel-rij.png](screenshots/enkel-rij.png) — landschap één scherm met **4 × 2 grote kaarten** (licht & OLED-donker), **Rij**-modus en rustige paginatelling (`58 spellen · 1 / 8 +`) onderin
- [duo.png](screenshots/duo.png) (`boven.png` + `onder.png`), [duo-donker.png](screenshots/duo-donker.png), [onder-rij.png](screenshots/onder-rij.png), [duo-spel-boven.png](screenshots/duo-spel-boven.png) & [duo-spel-onder.png](screenshots/duo-spel-onder.png) — Retroid Pocket Duo licht & donker in **3 × 2 Raster** en **Rij**
- [schermmodus.png](screenshots/schermmodus.png), [zichtbare-platformen.png](screenshots/zichtbare-platformen.png), [instellingen-boven.png](screenshots/instellingen-boven.png) & [instellingen-onder.png](screenshots/instellingen-onder.png) (`Updates · 2.8.1`)
- Plus lokaal visueel geverifieerde opnamen van **Bronnen voor dit spel** (1-regelige kop zonder clipping), echte gesture-navigatiebalk + punch-hole cutout (0 lege beige strook), `Updates · 2.8.1` en `Geen nieuwere versie` (`48dp` ongeclipte knop)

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
