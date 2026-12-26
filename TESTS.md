# DuoShop 0.9.1.0 · bouw en verificatie

De APK heet `dist/DuoShop.apk` met pakketnaam `nl.duodeck`, app-naam **DuoShop**, `versionName 0.9.1.0`, `versionCode 47`, en gebruikt dezelfde persoonlijke ondertekeningssleutel als alle versies tot en met 0.9.0.9. `build.ps1` bouwt en ondertekent hem en schrijft `dist/DuoShop.apk.sha256`; omvang en SHA-256 staan bij de [release](https://github.com/chendo24/DuoDeck/releases/tag/v0.9.1.0). Compileren met `javac -Xlint:all,-serial,-deprecation,-options -Werror` geeft **0 waarschuwingen**.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [Bronnen-checks](tests/RomSourcesChecks.java) · [BlueRoms-checks](tests/BlueRomsChecks.java) · [PlatformChecks](tests/PlatformChecks.java) · [Hoofdtest](tests/Checks.java) · [Schermmodus](tests/ScreenChecks.java) · [Telefoon](tests/PhoneChecks.java) · [Weg en levels](tests/WegChecks.java) · [Downloadmotor](tests/MotorChecks.java) · [Bibliotheek](tests/BiebChecks.java) · [Voorraad](tests/VoorraadChecks.java) · [Lijst en bijladen](tests/LijstChecks.java) · [Dubbele ROM's](tests/DubbelChecks.java) · [Bladeren](tests/PaginaChecks.java) · [Uitgave en regio](tests/UitgaveChecks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Verificatiematrix op Android 16 (`0.9.1.0`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.521 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Verifieert de 10 ingebouwde bronnen in `Instellingen › Downloads & bronnen` (inclusief nieuw ingebouwde **Edge Emulation**, **RomsPure** en **MDK Arcade** zonder `+ Bron toevoegen`), automatische opschoning van oude eigen-bron-voorkeuren, `DirectDownloader` met eerlijke `Net.USER_AGENT`, cross-host Referer-opschoning en `maxStreams`-begrenzing, en volledige strikte pin-respectering bij `Andere bestanden`. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.327 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1` en hersteld op `1280 × 960`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 128 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 24 tegen de echte bronnen (0 overgeslagen): **Edge Emulation** (HTTP 206 Range + live spiegelrace), **RomsPure** (HTTP 206 Range), **MDK Arcade** (HTTP 206 Range), ROMSFUN, HexRom, ConsoleROMs, Retrostic, PS2 CHD, Internet Archive en LaunchBox GamesDB. BlueRoms wordt live getest in de proeven op één en twee displays. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 971 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Niet getest: deze versie op een echte Retroid Pocket Duo (0.9.0.3 is daar wel nagelopen), een echte SD-kaart, en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.9`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.535 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn end-to-end regressietests voor strikte pin-respectering bij handmatige keuzes onder `Andere bestanden` (BlueRoms/TorBox met en zonder gekoppeld account of reserve, Tier-2 directe bronnen zonder vooraf opgehaalde spiegelovername, opnieuw proberen vanuit `Downloads` met behoud van `pinned` + `TORBOX`-badge en schone foutmeldingen zonder stille failover) en voor de strengere live ROM-bestandscontrole van `UserSources.probe()` die HTML-blogs/WordPress-sites afwijst. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.341 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1` en hersteld op `1280 × 960`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 142 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 18 tegen de echte bronnen (0 overgeslagen): ROMSFUN, HexRom, ConsoleROMs, Retrostic, PS2 CHD, Internet Archive en LaunchBox GamesDB. BlueRoms wordt live getest in de proeven op één en twee displays. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 986 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Niet getest: deze versie op een echte Retroid Pocket Duo (0.9.0.3 is daar wel nagelopen), een echte SD-kaart, en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.8`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.511 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn tests voor het 1-principe op het spelscherm (`Download` + `Andere bestanden`), gecentraliseerde `Downloads & bronnen`, eigen `https://`-bronnen (`+ Bron toevoegen`, auto-detectie, pad- en JSON-dieptebeveiliging, beheer en back-up), de blokkade tegen TorBox WebDL op directe ROM-links, beleefde `429`/Cloudflare-`403` cooldown, `4→1` stroom-terugval, tussentijdse ticket-verversing, ZIP64 tot 8 GiB, generieke paginering zonder BlueRoms, WebP-hoescache, LaunchBox miss-beveiliging, `Addons.Provider` en de 5 `0.9.0.6`–`0.9.0.7` regressies. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.317 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1` en hersteld op `1280 × 960`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 137 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 18 tegen de echte bronnen (0 overgeslagen): ROMSFUN, HexRom, ConsoleROMs, Retrostic, PS2 CHD, Internet Archive en LaunchBox GamesDB. BlueRoms wordt live getest in de proeven op één en twee displays. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 973 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Met het oog bekeken | Nieuwe `Downloads & bronnen` (incl. `TorBox als reserve` en `+ Bron toevoegen`), het plak-venster voor eigen `https://`-bronnen en het nieuwe spelscherm (`Download` + `Andere bestanden`) op `DuoSolo26`. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Niet getest: deze versie op een echte Retroid Pocket Duo (0.9.0.3 is daar wel nagelopen), een echte SD-kaart, en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.7`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.387 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn tests voor de onthouden lijst van de Bibliotheek (terug van schijf, andere mappen, kapot bestand, kaart weg), voor één ronde langs de mappen tegelijk, en voor verwijderen als er in de map iets veranderd is. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.194 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 79 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 18 tegen de echte bronnen. Een eerdere poging brak af op een weggevallen netwerkverbinding; de herhaling slaagde helemaal. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 879 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Willekeurig tikken met `monkey` | 4 rondes van 1.500 tikken en bewegingen (`--pct-syskeys 0 --pct-flip 0 --throttle 60`, telefoon en Duo): **0 crashes, 0 ANR's van DuoShop**. |
| Bibliotheek na opnieuw starten (`emulator-5676`) | Met 1.994 proefspellen staat de lijst er 0,4 tot 0,5 seconde na het openen. Zonder onthouden lijst, dus de allereerste keer, is dat ongeveer 4 seconden. In 0.9.0.6 was het ongeveer 11 seconden met 1.680 proefspellen, bij elke start. |
| Eén ronde langs de mappen (`emulator-5676`) | 268 mappen met 1.680 proefspellen: 2,2 seconde, tegen 7,7 seconde in 0.9.0.6. De uitkomst van de oude en de nieuwe ronde is regel voor regel gelijk (4.063 regels, drie manieren om de mappen te kiezen). |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Niet getest: deze versie op een echte Retroid Pocket Duo (0.9.0.3 is daar wel nagelopen), een echte SD-kaart, en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.6`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.369 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn tests voor het wachten onderaan de lijst, de strook onder het laatste spel, de vaste volgorde bij het bijladen, de weg naar een spel in de Bibliotheek en het uitklappen daar, ook met boven en onder gewisseld. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.180 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 79 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 18 tegen de echte bronnen (0 overgeslagen): ROMSFUN, HexRom, ConsoleROMs, Retrostic, PS2 CHD, Internet Archive en LaunchBox GamesDB. BlueRoms wordt live getest in de proeven op één en twee displays. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 879 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Willekeurig tikken met `monkey` | 4 rondes van 1.500 tikken en bewegingen (`--pct-syskeys 0 --pct-flip 0 --throttle 60`, telefoon en Duo): **0 crashes, 0 ANR's van DuoShop**. |
| Openen van een grote Bibliotheek (`emulator-5680`) | Met 1.500 spellen ongeveer 0,2 seconde, tegen ongeveer 0,5 seconde ervoor. |
| Met het oog bekeken | De strook en de weg naar de Bibliotheek op twee schermen, in licht en donker, ook met een netwerk dat niets doorlaat. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Alleen de lijst en de weg naar de Bibliotheek proberen kan met `-e lijst yes`; dat duurt ongeveer een halve minuut.

Niet getest: deze versie op een echte Retroid Pocket Duo (0.9.0.3 is daar wel nagelopen), en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.5`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.301 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.133 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 78 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 18 tegen de echte bronnen (zes ROM-bronnen en LaunchBox GamesDB, 0 overgeslagen): ROMSFUN officiële uitgaven eerst + live `statics.romsfun.com`-ticket, HexRom-labels met haakjes (`NDS`/`WII`/`NES`/`GB`/`A2600`/`C64`) + BIOS/emulator-filter, TLS-certificaatmelding, schone migratie zonder Edge Emulation, ConsoleROMs, Retrostic, PS2 CHD, Internet Archive en LaunchBox GamesDB. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 878 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Niet getest: deze versie op een echte Retroid Pocket Duo (0.9.0.3 is daar wel nagelopen), en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.4`)

Het enige verschil met 0.9.0.3 is het logo in de kop van de telefoonweergave.

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.296 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn tests voor het logo en voor de kleuren en maat van alle pixelprenten. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.128 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). Het logo is er met het oog bekeken in licht en donker. |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 72 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 17 tegen de echte bronnen. De live-test van **Edge Emulation** is overgeslagen: het certificaat van edgeemu.net is op 25 december 2026 om 15:42 GMT verlopen en DuoShop weigert die verbinding. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 873 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Willekeurig tikken met `monkey` | 3 rondes van 1.500 tikken en bewegingen (`--pct-syskeys 0 --pct-flip 0 --throttle 60`, telefoon en Duo): **0 crashes, 0 ANR's van DuoShop**. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Niet getest: deze versie op een echte Retroid Pocket Duo (0.9.0.3 is daar wel nagelopen), en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.3`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.294 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn onder meer tests voor de weg van de spelpagina naar de Bibliotheek en terug, het opnieuw lezen na een download, Dop per stap en het draaien van een vergrote hoes. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.126 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 72 tests** (`-e romsources yes -e romsourceslive yes`), waarvan 17 tegen de echte bronnen. De live-test van **Edge Emulation** is niet gelukt: het certificaat van edgeemu.net is op 25 december 2026 om 15:42 GMT verlopen en DuoShop weigert die verbinding. Die test is daarna overgeslagen om de andere zeven bronnen te kunnen nagaan. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 871 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Willekeurig tikken met `monkey` | 7 volledige rondes van 1.500 tikken en bewegingen (`--pct-syskeys 0 --pct-flip 0 --throttle 60`, telefoon en Duo): **0 crashes, 0 ANR's van DuoShop**. Een extra ronde brak af toen de schermafdruk-hulp van Android zelf crashte. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |
| Echte Retroid Pocket Duo | geïnstalleerd als update over 0.9.0.2 en met de hand nagelopen: winkel, Bibliotheek, van de spelpagina naar de Bibliotheek en terug, en een vergrote hoes. Geen crash, en alle spellen en mappen bleven staan. Het draaien met de echte rechterstick en een echte download zijn daar niet nagegaan. |

Niet getest: downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.2`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 1.248 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn onder meer tests voor de levels, Updates & DLC, de downloadmotor, dubbele ROM's, het bladeren en de keuze van de uitgave. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 1.084 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand). |
| Alle 8 ROM-bronnen (`DuoSolo26`, `emulator-5680`) | **OK 73 tests** (`-e romsources yes -e romsourceslive yes`), tegen de echte bronnen. |
| Losse onderdelen (`DuoSolo26`, `emulator-5680`) | **OK 854 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`). Deze zitten ook in de proeven op één en twee displays. |
| Willekeurig tikken met `monkey` | 6 rondes van 1.500 tikken en bewegingen (`--pct-syskeys 0 --pct-flip 0 --throttle 60`, telefoon en Duo): **0 crashes, 0 ANR's**. Een eerdere ronde vond een crash bij een tik terwijl de spelpagina ververste; die is hersteld en heeft een eigen test. |
| Haperende verbinding (`emulator-5680`) | Eigen testserver: een verbinding die elke MB breekt, een server die halverwege wegvalt, pauzeren en verdergaan, en netwerk uit en aan met zeven opdrachten in de wachtrij. Elk bestand kwam compleet binnen met de juiste controlesom. Gedaan op een eerdere bouw van deze versie; de downloadmotor is daarna niet meer veranderd. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op app en tests: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

Niet getest: een echte Retroid Pocket Duo met deze versie, en downloaden via een TorBox-account.

## Vorige release: verificatiematrix op Android 16 (`0.9.0.1`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 900 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief alle `0.9.0.1`-regressies, echte SAF-mappen, native C++ 7-Zip, live BlueRoms en live GitHub-OTA-check. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 743 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1` en hersteld op `1280×960`). |
| Alle 8 ROM-bronnen & gratis metadata (`DuoSolo26`, `emulator-5680`) | **OK 55 tests** (`-e romsources yes -e romsourceslive yes`): 39 offline contract- en beveiligingstests + 16 live controles voor **ROMSFUN** (REST + embedded covers + live signed `sto.romsfast.com`-ticketflow), **Edge Emulation**, **Internet Archive** (streaming), **HexRom**, **ConsoleROMs**, **Retrostic**, **PS2 CHD** en live **LaunchBox GamesDB** over NES, GBA en PS2. |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand) + 500 willekeurige tikken/bewegingen met `monkey` (**0 crashes, 0 ANR's**). |
| Visuele UI-inspectie & 6-pass audit | Live schermafbeeldingen gecontroleerd op Telefoon (Licht/Donker: Home, Winkel, Spelgegevens, Instellingen, Bronnen) en Duo (boven + onder, Licht/Donker: Home, Winkel, Spelgegevens, MediaLightbox met heldere `Terug`-knop). Zes opeenvolgende adversariële code-audits geconvergeerd naar **0 open bugs**. |
| Pakket & lint | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op de app: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. Totaal **1.728 / 1.728** tests geslaagd. |

## Vorige release: verificatiematrix op Android 16 (`0.9.0.0`)

| Proef | Resultaat |
| --- | --- |
| Bronregister & nieuwe bronnen (`emulator-5680`) | **OK 28 tests** (`-e romsources yes -e romsourceslive yes`): 16 offline contracttests (inclusief de BlueRoms-magnetfallback via Edge) + 12 live controles voor ROMSFUN, Edge, Internet Archive, HexRom, ConsoleROMs, Retrostic en PS2 CHD. **OK 63 tests** (`-e blueroms yes`) en **OK 67 tests** (`-e blueromsui yes`). |
| Standaard regressiesuite (`emulator-5680`) | **OK 482 tests** (`am instrument -w nl.duodeck.tests/nl.duodeck.Checks`) na de bronregister-refactor en de nieuwe magnetfallback. |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 861 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), met echte SAF-mappen, live bronnen en de live GitHub-update. Nieuw zijn onder meer tests voor de weg van Dop, het draaien van het doosje, vasthouden van `L1`/`R1`, de volgorde van foto's en het begin bij het best beoordeelde spel. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 704 tests** (`-e flow yes -e bluelive yes`, tweede scherm tijdelijk weg met `emu multidisplay del 1`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 staand) + 150 willekeurige tikken met `monkey` (**0 crashes**). |
| Pakket | `javac -Xlint:all,-serial,-deprecation,-options -Werror` op de app: **0 waarschuwingen**. `tests/pakket.py`: **OK**. `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |
| Snelheid op de emulator | Rekenwerk per beeld 49 tot 69% lager dan vóór het lichter maken van deze versie. Het laadscherm op twee schermen kost 57% minder rekenwerk. |

Op een echte Retroid Pocket Duo is de app geïnstalleerd en met de hand gebruikt. De laadanimatie van de laatste build en de snelheid zijn daar niet gemeten.

## Vorige release: verificatiematrix op Android 16 (`0.8.0.4`)

| Proef | Resultaat |
| --- | --- |
| Twee displays (`Deck36`, `emulator-5676`) | **OK 705 tests** (`-e saf yes -e flow yes -e dual yes -e live yes -e bluelive yes -e github yes`), inclusief alle nieuwe `0.8.0.4` *één knop, één functie*-regressietests (`Spelgegevens` `A` op filmstrip opent geen dubbele lightbox + nul fallback-duplicaten, Duo Store 2-tegel single-offer & 3-tegel multi-offer Bento zonder dubbele Favoriet/A Bevestigen, Duo-toetsenbord zonder dubbele `L1`/`R1`, welkomstscherm met exact 2 unieke knoppen, opgeruimd `Bladeren`), SAF, native C++ 7-Zip, 5 live BlueRoms-checks, live GitHub-OTA-check en live boven+onderscherm visuele inspectie. |
| Eén display (`Deck36`, `emulator-5676`) | **OK 599 tests** (`-e flow yes -e bluelive yes`, tweede HW-display tijdelijk verwijderd via `emu multidisplay del 1` en daarna hersteld op `1280×960`). |
| Telefoon (`DuoSolo26`, `emulator-5680`) | **OK 30 tests** (`-e phone yes`, 1080 × 2400 portret) + 150-event `monkey`-stresstest (**0 crashes**) + live visuele QA-inspectie van Home, Spelpagina (boven & gescrold) en Instellingen (`0.8.0.4`). |
| Lint- & pakketchecks | `javac -Xlint:all,-serial,-deprecation,-options -Werror`: **0 waarschuwingen**. `tests/pakket.py`: **OK** (`0.8.0.4` / `versionCode 36`). `install/overdracht.py --selftest`: **OK**. `zipalign -c -P 16 4`: **OK**. |

## Foto's vergelijken

Zo controleer je dat een wijziging niets aan het uiterlijk verandert. De proef maakt 48 bladzijden op elk scherm, licht en donker, met de animaties uit.

```powershell
adb push tests/foto.sh /data/local/tmp/foto.sh
adb shell settings put global animator_duration_scale 0
adb shell am instrument -w -e beeld voor nl.duodeck.tests/nl.duodeck.Checks
# de nieuwe versie installeren; "vers" tekent elke bladzijde ook nog eens helemaal opnieuw
adb shell am instrument -w -e beeld na -e vers yes nl.duodeck.tests/nl.duodeck.Checks
adb shell settings put global animator_duration_scale 1
adb pull /data/local/tmp/beeld
python tests/beeldverschil.py beeld/voor beeld/na
python tests/beeldverschil.py beeld/na/vers beeld/na
```

Een punt dat de kleur van zijn buurpunt kreeg, is een afronding van de grafische chip. Een bladzijde met een uitroepteken moet je zelf bekijken: meestal waren de foto's van het spel nog onderweg.

## Grenzen van de proef

De geautomatiseerde tests draaien op emulators, niet op een Retroid Pocket Duo of een fysieke SD-kaart. Op de emulators is geen echte TorBox-sleutel opgeslagen.

## Zelf bouwen op Windows

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python tests\pakket.py
```
