# DuoDeck 2.8.0 · bouw en verificatie

De definitieve APK heeft pakketnaam `nl.duodeck`, `versionName 2.8.0`, `versionCode 17`, omvang **381.827 bytes** en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 2.7.0 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoDeck.apk` is `dc43b8b5949428e6cb051f9cd62374cdb770a599d4ee6938fff510bb4c0a74c4`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`dc43b8b5…`)

| Proef | Resultaat |
| --- | --- |
| [Twee displays (`Deck36`, `emulator-5676`)](tests/resultaten.txt) | **OK 537 tests** (`-e dual yes -e saf yes -e flow yes -e bluelive yes -e github yes`), inclusief dynamische **3 × 2 Duo-kaarten** op `1280 × 960`, **4 × 2** op `1920 × 1080`, **Weergave (`Raster` / `Rij`)**-schakelaar, lange ROM-bestandsnaam `myitem`-WebDAV-fallback & 422-fallback, BlueRoms `approxSize`-tolerantie, `Updates.formatNotes()` Markdown-opschoning, `Transfer.Task.formatSpeed()`, 5 live BlueRoms-checks en live tokenloze GitHub-OTA-check. `base.apk` readback bytegelijk. |
| [Eén display (`Deck36`, `emulator-5676`)](tests/resultaten-enkel.txt) | **OK 520 tests** (`-e saf yes -e flow yes`). Dynamische 4 × 2 kaarten, 1-koloms `Rij`-weergave, retro winkelpagina, uniforme `48dp`-knoppen, SAF-opslag en touch. |
| [Telefoon (`DuoSolo26`, `emulator-5680`)](tests/resultaten-telefoon.txt) | **OK 26 tests** (`-e phone yes`) op 1080 × 2400 portret: 2-koloms `Raster` én 1-koloms `Rij` (incl. `TouchShelf` AOSP `GridView`-fix), edge-to-edge, `ChipBar`, `Home`-tab, rotatie zonder race, korte lijsten, `Meer`/`Begin`, Torznab-invoer en in-app TorBox-loginwizard (`FLAG_SECURE`, geen QR). `base.apk` readback bytegelijk. |
| Live TorBox + BlueRoms + WebDAV end-to-end | Volledige keten geverifieerd met tijdelijke sessiesleutel (0 opslag op schijf/emulator): BlueRoms SNES-ROM → opgeschoonde 40-tekens BTIH-magnet → TorBox `createtorrent` → `myitem?id=…&files=true&bypass_cache=true` (32 bestanden gefilterd naar 1 veilige ROM van 702.882 B) → `webdav.torbox.app` `HTTP 200` (exact 702.882 B, `PK\x03\x04`) → geldig `.sfc`-ROM (1.048.576 B) uitgepakt → direct verwijderd met `controltorrent` (`delete: true`). |
| Live GitHub-OTA zonder token | Haalde anoniem de nieuwste stabiele release op van het publieke `chendo24/DuoDeck`, volgde de geverifieerde `release-assets.githubusercontent.com`-redirect en controleerde SHA-256 en certificaat (`a68ae2e5…`). |
| Pakket- & scriptchecks | `tests/pakket.py`: **OK** (115 systemen, 101 ES-DE, 85 DAT-indexen, uitsluitend `Chakra Petch` aanwezig; 0 oude bundels). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 -v 4`: **OK**. |
| [Online catalogusaudit](tests/catalogi-resultaat.txt) | `tests/catalogi.py --online`: 115 systemen, 101 ES-DE-koppelingen, 183 ES-DE-mappen gecontroleerd, 85 indexen, 27.297 vermeldingen geïnspecteerd, `errors []`. |

## Visueel gecontroleerde schermopnamen (2.8.0)

- [duo.png](screenshots/duo.png) (`boven.png` + `onder.png`) & [duo-donker.png](screenshots/duo-donker.png) (`boven-donker.png` + `onder-donker.png`) — licht en arcade OLED-donker op Retroid Pocket Duo met **3 × 2 grote kaarten**, live TorBox/ROM-map-pills, 3 live gameplay-screenshots op het bovenscherm en `[▦ | ☰]`-schakelaar
- [onder-rij.png](screenshots/onder-rij.png) — Retroid Pocket Duo 4:3-onderscherm in **Rij**-weergave (4 volle, ruim leesbare horizontale rijen)
- [duo-spel-boven.png](screenshots/duo-spel-boven.png) & [duo-spel-onder.png](screenshots/duo-spel-onder.png) — open spel in Duo met live gameplay-screenshots boven en egale rode Download-CTA beneden
- [enkel.png](screenshots/enkel.png), [enkel-donker.png](screenshots/enkel-donker.png) & [enkel-rij.png](screenshots/enkel-rij.png) — landschap één scherm met **4 × 2 grote kaarten** (licht & donker) en **Rij**-modus
- [telefoon.png](screenshots/telefoon.png) & [telefoon-rij.png](screenshots/telefoon-rij.png) — staande telefoon met `Stap 1/2 · Log in bij TorBox`, 2-koloms `Raster` én 1-koloms `Rij`
- [telefoon-spel.png](screenshots/telefoon-spel.png), [telefoon-spel-details.png](screenshots/telefoon-spel-details.png) & [spel-enkel.png](screenshots/spel-enkel.png) — spelwinkel-pagina op telefoon en landschap (incl. `8dp` tussenruimte bij `♡` en `↓ Meer`)
- [schermmodus.png](screenshots/schermmodus.png), [zichtbare-platformen.png](screenshots/zichtbare-platformen.png), [instellingen-boven.png](screenshots/instellingen-boven.png) & [instellingen-onder.png](screenshots/instellingen-onder.png) — instellingen incl. `Schermmodus` (`Eén scherm | Duo`) én `Weergave` (`Raster | Rij`)
- Plus lokaal visueel geverifieerde opnamen van `Updates · 2.8.0` (`16dp` ademruimte onder kopbalk + geankerde `Terug`-balk) en `Geen nieuwere versie` (ongeclipte `48dp` `Sluiten`-knop + schone opsommingen zonder Markdown)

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
