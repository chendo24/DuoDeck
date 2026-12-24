# DuoShop 0.8.0.3 · bouw en verificatie

De definitieve APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.8.0.3`, `versionCode 35`, omvang **35.604.183 bytes (33,95 MB)** (volledige 3-ronde adversarial bugrun met 50+ fixes over downloadengine, wachtrij-persistentie, concurrency/TOCTOU, `.7z`/`.zip`/`.cue`/`.m3u`, regio-/titelherkenning, SSRF/geheimbeveiliging, audiofocus/crossfade en Duo/Single/Phone UI & controllerbediening, `0` compilerwaarschuwingen onder `javac -Xlint:all,-serial,-deprecation,-options -Werror`, 16 KiB-uitgelijnde native C++ 7-Zip bibliotheken voor `arm64-v8a` & `x86_64`, 114 retro console-icoontjes, 7 UI-geluidseffecten en crossfade OGG Vorbis achtergrondmuziek) en dezelfde persoonlijke ondertekeningssleutel als 1.0 t/m 0.8.0.2 (`a68ae2e5a30738bb2da38c8e6e097ee824cbe8d5197832150557cfaf63c3612d`, APK Signature Scheme v3). De SHA-256 van `dist/DuoShop.apk` is `b6fc3a1fc532289a91d4a5c01f8a25d77c3c042e869924510e7915527601c8ee`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 verificatiematrix (`0.8.0.3`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 702 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief alle 13 nieuwe `0.8.0.3`-regressietests (`Net.isPublicAddress` CGNAT/0-8/198.18/6to4/Teredo/IPv6-doc, `Net.containsSecret` dubbel-gecodeerd + `%25`-veilig, `HexRom.encodePathSpaces` `#`/`[`, `RegionPref.rankFileName` & `(Wii U)`/`(NL)`/`(US)`/`(World)`, `Store.sameTitleMatch`, `OwnedRoms` *Turnip Boy* / PS2 `.zso` / `[0100…000][v65536]`, `Playlists` multi-side + submap-`.cue`, `DownloadQueue` magnet-strip / TorBox-ref / `clearExcept`, `Updates.Release.newer` overflow, `Library.bestMatch` *Pokemon X/Y*), SAF, native C++ 7-Zip, 5 live BlueRoms-checks en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 595 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld op `1280×960`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 31 tests** (`-e phone yes`, 1080 × 2400 portret) + 150-event `monkey`-stresstest (**0 crashes**) + live visuele QA-inspectie van Home, Filter, Instellingen (`0.8.0.3`) en Spelpagina. |
| Lint- & pakketchecks | `javac -Xlint:all,-serial,-deprecation,-options -Werror`: **0 waarschuwingen**. `tests/pakket.py`: **OK** (`0.8.0.3` / `versionCode 35`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Ruitjespapier (broncode bovenop `0.8.0.3`)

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
