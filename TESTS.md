# DuoShop 0.9.1.5 · bouw en verificatie

De geteste versie is **0.9.1.5** met versiecode 52 en Android-pakket `nl.duodeck`. [Meetwaarden per proef](tests/audit-0.9.1.5.txt) · [Praktijkproef](AUDIT-0.9.1.5.md) · [Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt)

## Android 16

In **54 proeven slaagden 9.886 controles**. Dit is een telling inclusief overlappende proeven, herhalingen en controles op de uitgangsversies. In het meetbestand staan de exacte argumenten van elke instrumentatieproef voor `nl.duodeck.tests/nl.duodeck.Checks`. Gebruik een apart emulatorprofiel zonder persoonlijke accounts, met lege testmappen.

| Proef | Instrumentatie | Waarop gelet |
| --- | --- | --- |
| [ROM-mappen](tests/RomFolderChecks.java) | `-e variants folders -e saf yes -e complete yes` | 279 controles per volledige proef. Naamherkenning, onzekere keuzes, overslaan, veranderen van mappen, bestaande locaties, automatische aanleg, behoud van bestanden en veilige afbakening |
| [Downloads](tests/DeliveryChecks.java) | `-e variants delivery -e saf yes` | 75 controles per volledige proef. Favorieten, opslagruimte, taaknummers, pauzeren, fouten, volle opslag, statistieken, TorBox-beperking, losse bestanden en ZIP via Android |
| [Bestandsversies](tests/VariantChecks.java) | `-e variants unit` en apart `-e variants rf`, `-e variants rp`, `-e variants hx` | Regio en revisie, links, meerdere uitgaven en openbare metadata voor vier spellen op drie systemen |
| Telefoon | `-e phone yes`, `-e variants ui`, `-e variants shop -e combined yes` | 900 × 1600, uitgaven kiezen, niet-beschikbare USA, teruggaan zonder te downloaden |
| Duo en controller | `-e variants shop -e combined yes -e wide yes -e nav yes -e dual yes -e capture yes` | Acht DS-bronnen. Aantallen op spelpagina en lijst, groepen openen en sluiten, focus op de laatste rij en terug zonder taak |
| Catalogi en index | `-e catalogues full`, `-e index unit`, `-e index capacity`, `-e index store`, `-e searchperf yes` | Bronnen, eerste en tweede pagina, zoekvragen, lokale kaartjes en opnieuw vullen van de index |
| Volledige navigatie en opslag | `-e flow yes` en `-e flow yes -e dual yes -e saf yes` | 1.581 en 1.787 controles, waaronder regio van uitgepakte testbestanden, herstel, annuleren en omgang met een verse OTA-APK |
| Talen | `-e language all`, ook met `-e dual yes` en `-e swap yes` | Alle 22 talen in de app, wisselen zonder verlies van map of favoriet, terug naar het juiste menu |
| Bestaande installatie | `-e variants seed50` op 0.9.1.3, `-e variants upgraded` op 0.9.1.5. Voeg bij beide stappen `-e prior14 yes` toe voor 0.9.1.4 | 6 + 6 en 7 + 6 controles. Lege emulator in vliegtuigstand, vervang alleen de app met `adb install -r` en behoud de gegevens |

`flow` veronderstelt een liggend scherm van 1920 × 1080 met minstens drie kolommen en twee rijen. Voor Duo is het onderste scherm 1280 × 960. De andere proeven met `-e saf yes` gebruiken de toegekende lokale testmap `Documents/DuoDeckTest`. De mapproef beperkt bestandsbewerkingen tot een unieke submap. De afzonderlijke proef `-e folderReopen direct` controleert de voorbereide verzameling in `Documents/ROMs` na een koude herstart. Gebruik de [stappen uit het praktijkverslag](AUDIT-0.9.1.5.md) om deze te reproduceren.

### De echte Android-installatie controleren

De normale bouwopdracht staat verderop. Gebruik de officiële oude app en een eigen, gelijk ondertekende opvolger. Voer op een **lege, offline emulator** de voorbereidingsproef `-e variants seed50` uit. Bouw dan alleen de test-APK met `.\build.ps1 -OnlyTests -OtaFixture 'dist/DuoShop.apk'`. Installeer deze test-APK en geef DuoShop alleen op die emulator toestemming om de installer te openen. Start de instrumentatie met `-e ota yes -e tag v0.9.1.5` en bevestig achtereenvolgens in DuoShop en Android. De test vervangt het netwerk met proefantwoorden, inclusief de originele bytes van de opvolger. De app voert de controles uit. De installatie stopt het oude proces, inclusief de instrumentatie. Controleer daarom daarna de geïnstalleerde versie, de bytes van `base.apk` en het resultaat van `-e variants upgraded`. De instrumentatie met ingebedde APK hoort nooit in een uitgave.

De online controle `-e github yes -e expectedTag v0.9.1.3` controleerde vóór publicatie de stabiele versie op GitHub. Kies bij herhalen de werkelijke laatste tag. De spelproeven gebruiken publieke metagegevens en gesimuleerde netwerkinhoud voor bestandsverkeer. Er is geen commercieel spel opgehaald en er is geen persoonlijk spelaccount, fysieke handheld of fysieke SD-kaart gebruikt.

Bij de pakketcontrole zijn ook de uitlijning op 16 KiB, de Windows-overdracht op de eigen machine, 118 systemen, 85 indexen en 41.916 taalinvoeren in 21 vertalingen naast de Nederlandse brontekst gecontroleerd.

[Vorige lokale meting voor 0.9.1.4](tests/audit-0.9.1.4.txt) · [Regio-onderzoek 0.9.1.4](AUDIT-0.9.1.4.md)


## Eerdere metingen van 0.9.1.3

[Meetwaarden 0.9.1.3](tests/audit-0.9.1.3.txt) · [Catalogi](tests/meting-0.9.1.3.txt) · [Internet Archive](tests/archief-0.9.1.3.txt) · [Auditverslag](AUDIT-0.9.1.3.md)

De **7.903 geslaagde controles in 38 proeven** overlappen. Zo bevat de navigatieproef ook de basiscontroles. De twee overdrachtsproeven gebruiken gesimuleerde netwerkantwoorden. De online catalogusproeven lezen publieke metadata. De online updatecontrole controleert het bestaande installatiebestand van GitHub.

| Situatie | Argumenten voor Checks | Geslaagd |
| --- | --- | ---: |
| Update in vliegtuigstand met behouden hoofdmap, voorkeuren en favoriet | `-e index migrated` | 19 |
| Zoekdatabase, privacy, uitgaveherkenning en foutpaden | `-e index unit` | 95 |
| Internet Archive met lege cache en alle pagina’s | `-e archive cold` | 73 |
| Internet Archive na herstart met gevulde zoekdatabase | `-e archive live` | 73 |
| Zelfde zoektermen, uitgaven en volgorde in beide routes | `-e index measure` | 49 |
| Zeer brede zoekvragen en eerste kaartjes | `-e index broad` | 10 |
| Android-taak, schakelaar en beëindigen bij uitschakelen | `-e index job` | 12 |
| Winkel met actieve internetverbinding en systeemfilter | `-e index screen` | 7 |
| Winkel en meer laden in vliegtuigstand | `-e index offline` | 8 |
| Zoekopdrachten en instellingsmenu op twee schermen | `-e index screen -e capture yes -e menu yes` | 7 |
| Tijdelijk geblokkeerde website en exacte hercontrole van de gekozen titel | `-e index store` | 4 |
| Dertigduizend kunstmatige titelkaarten | `-e index capacity` | 15 |
| Negen online pagina’s vergeleken met lokale titels | `-e index sites` | 2 |
| Archive-filter, onderbreken, sorteren en cache | `-e archive unit` | 63 |
| Archive zoeken, deelstoring en herstel in de winkel | `-e archive ui` | 11 |
| 6.001 testtitels over 101 pagina’s | `-e archive stress` | 2 |
| Cataloguscontracten en foutpaden | `-e romsources yes` | 244 |
| Zoekgedrag met meerdere termen | `-e searchperf yes` | 5 |
| Losse onderdelen, contracten en foutpaden | geen | 1.220 |
| Duo, controller, testaccount met testdubbel, SAF en annuleren | `-e flow yes -e saf yes -e dual yes` | 1.771 |
| Eén liggend scherm, controller en overdracht met testdubbel | `-e flow yes` | 1.576 |
| Aanraking, rotaties en controller op 900 × 1600 | `-e phone yes` | 35 |
| Dezelfde telefoonproef op 1080 × 2400 | `-e phone yes` | 35 |
| 22 talen op één scherm en de Engelse instellingen | `-e language all` | 300 |
| 22 talen in Duo, bediening op onderste scherm | `-e language all -e dual yes -e capture yes` | 301 |
| 22 talen in Duo met verwisselde schermrollen | `-e language all -e dual yes -e swap yes` | 301 |
| Mapstructuren en opslag met twee echte mapmachtigingen | `-e extra yes -e saf yes -e extraCustom yes` | 59 |
| Bibliotheek naar winkel, uitbreidingen, bronuitval en Dop | `-e extraUI yes -e capture yes` | 13 |
| Spellijst en opslagindex op één scherm | `-e lijst yes` | 91 |
| Spellijst en opslagindex met twee schermen | `-e lijst yes` | 112 |
| Deelstoring en terugnavigatie op de telefoon | `-e sourceUI isolated` | 23 |
| Dezelfde bronproef in Duo | `-e sourceUI isolated` | 23 |
| Tien openbare bronnen verversen en offline herlezen | `-e sourceUI live` | 44 |
| Eerste pagina, volgende pagina en zoekopdracht per bron | `-e catalogues full` | 31 |
| Een voorbeeldafbeelding per bron geopend, één verzamelcontrole | `-e catalogues covers` | 1 |
| Spelinformatie en afbeelding bij LaunchBox | `-e catalogues metadata` | 6 |
| 31 systemen met precies één gekoppelde bron | `-e catalogues reach -e systems …` | 32 |
| Publieke catalogi en controle van de vorige GitHub-APK | `-e live yes -e github yes` | 1.230 |

De [zoekmeting](tests/SearchTrial.java) vergelijkt SQLite met dezelfde gefilterde lijst zonder SQLite. De extra [lokale zoekproef](tests/SearchCost.java) gebruikt 3.000 testregels en 56 zoekopdrachten na opwarming. De Archive-stresstest doorloopt de volledige winkelweergave met één gesimuleerde metadatabron. De meting over alle 69 systemen staat apart van deze stresstest. Snelheden op een emulator zijn geen voorspelling voor de Retroid.

Bij de [brede bronmeting](tests/meting-0.9.1.3.txt) is voor deze versie de eerste pagina van alle 341 combinaties gecontroleerd. Voor de negen gewone bronnen gebeurde dit tijdens de bouw. Van Internet Archive zijn op de definitieve APK ook alle vervolgpagina’s doorlopen. Alle tien koppelingen hebben op de definitieve APK opnieuw de gerichte proeven uit de tabel doorstaan. De offline bronscan is op twee breedtes gecontroleerd met 33 browsercontroles per breedte. De [taalcontrole](tests/talen.py) vergelijkt 21 taalbestanden byte voor byte met de APK en controleert per bestand 1.959 invoerregels. Nederlands is de brontaal.

### Proeven met een lokale zoekdatabase

Begin voor `-e index migrated` met de voorgaande uitgave in een schoon emulatorprofiel. Kies Engels, zet ZIP uit, schakel alleen Archive in, open de GBA- en DS-lijsten, bewaar de eerste 007-titel op GBA als favoriet en volg een eigen Android-testmap met de submappen `gba` en `nds`. Installeer de update met behoud van gegevens en voer de proef uit in vliegtuigstand. Deze controle verwacht de bekende testselectie.

Gebruik daarna `-e archive cold`, `-e archive live`, `-e index measure` en `-e index broad` in deze volgorde op een testemulator met internet. Alleen de eerste van deze vier opdrachten wist expres de testcache. Laat de database gevuld voor `-e index job`, op een staand scherm met een verbinding zonder datalimiet. De proef laat Android de taak eerder starten, maakt één lijst verouderd en controleert de status vóór en na een echte metadatavernieuwing. Gebruik `-e index screen` eerst met verbinding en daarna `-e index offline` in vliegtuigstand. Herstel de verbinding na afloop.

Voor de [generator van het uitgavefilter](tests/retail.py) zijn uitsluitend de openbare referentielijsten en de bijbehorende JSON-metadatalijsten nodig. Gebruik `python -I -B tests/retail.py DATMAP METADATAMAP` om met eigen kopieën te tellen. De optie `--fetch` haalt ontbrekende referentiebestanden bij de vastgelegde bronversies op. Namen in METADATAMAP volgen het patroon `collectie-id.json` per toegestane collectie uit [ArchiveSets](src/nl/duodeck/ArchiveSets.java). Alleen `--write` vervangt het ingepakte referentiebestand. De gewone appbuild gebruikt de ingepakte versie zonder deze stap.

## Zelf bouwen en controleren op Windows

Gebruik de lokale Android SDK met platform 36, Build Tools 36.0.0 en JDK 17. Dit project gebruikt `build.ps1`. Voor een update over een bestaande installatie moet de oorspronkelijke ondertekeningssleutel aanwezig zijn. Het script kan anders nieuw lokaal sleutelmateriaal maken. De broncodebundel bevat geen ondertekeningssleutel. Een eigen herbouw kan een andere ondertekenaar hebben.

```powershell
$sdk = "$HOME\Android"
$env:ANDROID_HOME = $sdk
$env:JAVA_HOME = "$sdk\jdk17"
$env:Path = "$env:JAVA_HOME\bin;$sdk\build-tools\36.0.0;$sdk\platform-tools;$env:Path"
.\build.ps1 -Tests
python -I -B tests\pakket.py
python -I -B tests\catalogi.py
python -I -B tests\talen.py --apk
python -I -B tests\bronscan.py
python -I -B install\overdracht.py --selftest
apksigner verify --verbose --print-certs dist\DuoShop.apk
zipalign -c -P 16 4 dist\DuoShop.apk
```

App en instrumentatie zijn ook rechtstreeks gecompileerd met `javac --release 11 -Xlint:all,-serial,-deprecation,-options -Werror`. Alle 124 appbestanden en 29 testbestanden slaagden zonder waarschuwingen. Met `python -I -B tests\catalogi.py --online` zijn de mapnamen vergeleken met de vastgelegde ES-DE-bron en vijf openbare DAT-bestanden nagekeken. De verpakkingscontrole verifieert onder meer de native bibliotheken, de SHA-256 en de afwezigheid van spelbestanden. De overdrachtshulp is getest op de lokale loopbackinterface.

### Instrumentatie alleen op een eigen testemulator

De tests kunnen voorkeuren en bestanden in de aangewezen testmap veranderen. Gebruik een geïsoleerd profiel zonder gekoppelde accounts. Selecteer de doelemulator expliciet. De opslagproef gebruikt een met de Android-mapkiezer toegekende lege map `Documents/DuoDeckTest` als Game Boy-map. Voor de extra test met een eigen map kies je `Documents/ExtraMapDuoShop` als eigen map voor de updates en DLC van Nintendo 3DS. Zorg dat het aantal beeldschermen overeenkomt met de gekozen test.

```powershell
adb devices
$test = "emulator-5694"  # Vervang dit door het nummer van je eigen testemulator.
adb -s $test install -r dist\DuoShop.apk
adb -s $test install -r dist\Tests.apk
adb -s $test shell pm grant nl.duodeck android.permission.POST_NOTIFICATIONS
adb -s $test shell am instrument -w -e romsources yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $test shell am instrument -w -e sourceUI isolated nl.duodeck.tests/nl.duodeck.Checks
adb -s $test shell am instrument -w -e searchperf yes nl.duodeck.tests/nl.duodeck.Checks
```

Controleer altijd de laatste uitvoerregel `OK … tests`. Een geslaagd adb-proces kan alsnog een fout uit de instrumentatie melden. Gebruik voor de overige proeven de argumenten in de tabel. De online proeven vragen openbare lijsten of beelden op. De controles voor het doorbladeren gebruiken geen bestandsresolvers. De normale updatercontrole vraagt wél een publieke APK op en controleert die. De meetreeks hierboven is vóór publicatie uitgevoerd.

Bij de hercontrole met één aanbieder was de waarde van `-e systems` als volgt.

```text
Switch,Naomi2,FBNeo,CPS1,CPS2,CPS3,Atomiswave,CPC,X1,NGage,J2ME,Win,Archimedes,Win3,OpenBOR,A800,Arcadia,CDTV,CreatiVision,GameCom,GameMaster,Intellivision,Odyssey2,PV1000,SCV,Sufami,Supervision,SuperACan,Videopac,VSmile,JaguarCD
```

### Afbakening en oudere resultaten

De account-, netwerkfout- en speldownloadproeven gebruiken nagebootste antwoorden en synthetische testbestanden. De mapkiezer, opslag, UI en het lezen van de aangemaakte bestanden draaien echt op Android. Er is geen commercieel spel opgehaald, geen persoonlijk account gebruikt en geen fysieke Retroid of SD-kaart getest. Zie [de beperkingen](AUDIT-0.9.1.5.md) voor de resterende risico’s.

<details>
<summary>Historische meetreeksen tot en met 0.9.1.0</summary>

Deze metingen en eerdere bestanden met de naam `resultaten*.txt` horen bij oudere versies. De actuele gegevens staan in [audit-0.9.1.1.txt](tests/audit-0.9.1.1.txt).

## Eerdere metingen op Android 16 (`0.9.1.0`)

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

</details>

## Foto's vergelijken

Zo controleer je dat een wijziging niets aan het uiterlijk verandert. De proef maakt 48 bladzijden op elk scherm, licht en donker, met de animaties uit.

```powershell
adb -s $test push tests/foto.sh /data/local/tmp/foto.sh
adb -s $test shell settings put global animator_duration_scale 0
adb -s $test shell am instrument -w -e beeld voor nl.duodeck.tests/nl.duodeck.Checks
# de nieuwe versie installeren; "vers" tekent elke bladzijde ook nog eens helemaal opnieuw
adb -s $test shell am instrument -w -e beeld na -e vers yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $test shell settings put global animator_duration_scale 1
adb -s $test pull /data/local/tmp/beeld
python tests/beeldverschil.py beeld/voor beeld/na
python tests/beeldverschil.py beeld/na/vers beeld/na
```

Een punt dat de kleur van zijn buurpunt kreeg, is een afronding van de grafische chip. Een bladzijde met een uitroepteken moet je zelf bekijken: meestal waren de foto's van het spel nog onderweg.
