# DuoDeck 2.5 · bouw en verificatie

De geïnstalleerde APK heeft pakketnaam `nl.duodeck`, versionCode 11 en dezelfde persoonlijke releasesleutel als 1.0 tot en met 2.4.1. De APK is gecontroleerd met apksigner, aapt2 en zipalign. De SHA-256 is `01970cc10a89e54c5abcdffef643fb2bb4171b1b47f9e78ce1236ee8c6de75b3`.

[Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [Hoofdtest](tests/Checks.java) · [Winkel en bronnen](tests/StoreChecks.java) · [Opslag en integraties](tests/Advanced.java) · [WebDAV](tests/DavChecks.java)

## Android 16 op geïsoleerde testemulators

| Proef | Resultaat |
| --- | --- |
| [Twee displays](tests/resultaten.txt) | 457 controles geslaagd. Twee Android-display-ID’s met een scherm van 1920 × 1080 en een bedienbaar scherm van 1280 × 960 via Presentation. |
| [Eén display](tests/resultaten-enkel.txt) | 446 controles geslaagd. De gedeelde controles komen in beide runs voor. |
| Bediening | Getest met D-pad, A/B, X, Start, Select, L2/R2 en touch. De focus keert met B terug naar de gekozen rij. Vasthouden van A en een tik voeren elk slechts één actie uit. De laatste rij, het dock en de positie na een instelling wijzigen zijn gecontroleerd. |
| Zoeken na herstart | De [volledige lijst](screenshots/voor-zoekproef.png) had 324 titels. De actieve [zoekopdracht Delve](screenshots/na-herstart-zoekproef.png) binnen DS werd na een koude start hersteld. Twee keer B gaf eerst de [5.298 DS-titels](screenshots/nds-onder.png) en daarna [alle 324 titels](screenshots/na-zoekproef.png). De systeemzoekterm gaat daarbij niet naar externe indexers. |
| [Schermverlies](screenshots/schermverlies.png) | Tekst bij het zoeken bleef na het verwijderen van het tweede scherm behouden. Na opnieuw aansluiten werkte het losse aanraakscherm weer. [Boven](screenshots/zoeken-boven.png) en [onder](screenshots/zoeken-onder.png) zijn los vastgelegd. |
| Bronlink | [Plakken](screenshots/plus-plakken.png), [voorbeeld](screenshots/plus-import.png) en [bevestigen](screenshots/na-import.png) voegden acht bronnen toe. De [koude herstart via de pakketlink](screenshots/plus-bekend.png) herkende het pakket. Herhalen en ongeldige invoer wijzigen de instellingen niet. |
| Offline en herstel | [Offline](screenshots/offline.png) bleven de drie treffers voor Cheman zichtbaar met informatiestatus. [Na herstel](screenshots/online.png) kwam de bestandsstatus terug bij dezelfde zoekopdracht. Ook de lokale cache bij een lege of falende bron is gecontroleerd. |
| Integraties | [Nieuwsgroepen uitgegrijsd](screenshots/duo-integraties.png) zonder bevestigd Pro. Met gesimuleerde geldige Pro-gegevens werd de optie beschikbaar. De [lege zoekopdracht](screenshots/duo-geentreffer.png) gaf een directe route naar de juiste regel in Integraties. Teruggaan startte geen opdracht. Getest met Free, Essential, Standard, Pro, verlopen en onvolledige accounts. De proef controleerde ook Prowlarr-import, Torznab, Newznab, lokale NZB, categorieën, onveilige adressen en scheiding van sleutels. |
| Spelinformatie | ScreenScraper met testantwoorden voor systeem, bestandsnaam, controlegetal, meerdere kandidaten, taal, onthouden, wissen en geweigerde omleidingen. De publieke omslagen en screenshots zijn via de echte catalogi opgehaald. |
| Opslag | 113 systeemkeuzes, 101 koppelingen aan de ES-DE-template en 79 bekende ScreenScraper-systeemnummers. Getest met een hoofdmap, een afwijkende map voor GB, bestaande mappen, onduidelijke extensies, een eigen systeem en een ontbrekende bestemming. |
| ZIP | Standaard uitpakken, bewaren als globale instelling, systeemuitzondering, meerdere spellen, CUE + BIN, submappen en intact arcade-archief. Afwijzing van beschadiging, verkeerde console, symlink, onveilige paden, dubbele namen, extreme compressie en overschrijven. |
| Afgebroken overdracht | Een geplande bestandsoverdracht bleef na het verlaten van beide schermen actief. Stoppen ruimde het tijdelijke bestand op. Een oude melding kon geen nieuwe taak afbreken. Hervatten gebruikt dezelfde online taak met een nieuw downloadticket. |

## Online catalogi

De [controle op openbare gegevens](tests/catalogi.py) en [uitvoer](tests/catalogi-resultaat.txt) vergelijken de mapnamen met de 183 mappen uit de aangeleverde [ES-DE-versie](https://github.com/retrogamecorps/ES-DE-Directories/tree/956e8d9eadbf787a16942fcc7edff0c30d075918/ROMs). De 85 openbare No-Intro- en Redump-lijsten leverden 139.001 vermeldingen inclusief regio’s, revisies en meerdelige spellen. Die vermelding bewijst alleen dat de uitgave is beschreven.

Op Android bevatte de DS-lijst 7.547 uitgaven in 5.259 titelgroepen. De app doorzocht ze op Mario en controleerde de bijbehorende afbeelding en herkenningsgegevens. De [weergave met de andere actieve DS-bronnen](screenshots/nds-onder.png) telde 5.298 groepen. In de NES-webmap van Libretro vond de app 26 kandidaatbestanden, inclusief tests en demo’s. Er is geen spelbestand voor deze cataloguscontroles opgehaald.

Homebrew Hub, Universal-DB, OpenEmu, CHIP-8 Archive, de eigen selecties en de nieuwe Mojon Twins-bron zijn afzonderlijk gecontroleerd. Startpakket en Homebrew Plus gaven respectievelijk 171 en 103 titelgroepen per systeem. Met de 50 extra kandidaten van Mojon Twins waren dat 324 groepen. Het filter [Met bestand](screenshots/duo-donker.png) liet er in deze meting 246 over. De controles voor Mojon Twins vergeleken maker, distributievoorwaarden, bestandsnaam, grootte en SHA-1 bij alle 50 uitgaven voor vijf systemen. Dit zijn momentopnamen. De optionele anonieme GitHub-versiecontrole per maker is in deze twee runs niet aangezet.

## Van Download naar de echte opslag

De proeven met 2.5 gebruikten testantwoorden van de account-, zoek- en bestandsdiensten en synthetische proefbestanden. Het keuzemenu, de achtergrondtaak, het uitpakken en de Android-opslag via SAF waren echt. Het openen van een titel bevroeg alleen de ingeschakelde zoekbron. Na één druk op **Download** volgden één Usenet-opdracht, een controle van de status, één bestandsticket en een geverifieerde CDN-route. Na uitpakken stond het verwachte [DS-bestand in de submap `nds`](screenshots/duo-opgeslagen.png). Ook na een andere mapinstelling bleef de oorspronkelijke locatie zichtbaar. De test las de bytes terug en controleerde de afwezigheid van de ZIP. Een losse GB-ROM ging naar de eigen map. [De opname van de proef](screenshots/duo-voortgang.png) toont de voortgang van een synthetische download.

Onjuiste namen en groottes, dubbele treffers, een nog ontbrekend bestand en verzamelingen konden geen automatische overdracht starten. Weigerproeven omvatten onder meer een sleutel in de URL, omleidingen naar vreemde hosts, ongeldige WebDAV-treffers, verkeerde taaknummers en quota. Er is tijdens deze versieproef geen persoonlijke TorBox-opdracht gestart. De eerdere echte downloadproeven met 2.4.1 zijn geen onderdeel van de testcijfers voor 2.5.

## Upgrade en OTA

Een los profiel met de originele getekende 2.4.1 kreeg via de bestaande updater de werkelijke 2.5-APK met gesimuleerde GitHub-antwoorden. De Android-installer toonde [het updatevenster](screenshots/android-update.png). Bij bevestiging stopte Android het vervangen app-proces inclusief de instrumentatie. Die afzonderlijke proef eindigde daardoor met `Process crashed` en is niet in beide aantallen opgenomen. Android meldde daarna versie 2.5 met code 11. Het crashlog bevatte geen fatale appfout. Heropenen werkte met [het startpakket en Homebrew Plus](screenshots/na-update.png), de [bewaarde favoriet](screenshots/na-update-favoriet.png) en de [eerder gekozen hoofdmap](screenshots/na-update-map.png). Twee andere emulatorprofielen kregen de update via adb. Alle drie teruggelezen APK’s kwamen byte voor byte overeen met de distributie.

Voor herhaling van de aparte OTA-proef is een oudere, gelijk getekende build met de updater nodig. Bouw de test-APK voor de oudere versie met `./build.ps1 -OnlyTests -OtaFixture dist/DuoDeck.apk` en de nieuwe doel-APK als invoer. Installeer op een geïsoleerd profiel de test-APK naast de oudere versie, geef DuoDeck het installatierecht en start de instrumentatie met `-e ota yes`. Controleer daarna de APK en versie via adb. De gewone app bevat geen tweede APK. De reguliere testen weigeren een verkeerde SHA-256, versie, certificaat, pakketnaam, eigenaar, zichtbaarheid of omleiding.

## Grenzen van de proef

Geen fysieke Retroid, echte SD-kaart, live privé-indexer, aangemeld ScreenScraper- of TorBox-account of GitHub-token in Android gebruikt voor 2.5. De echte beschikbaarheid van een spel, koppeling aan een persoonlijke zoekdienst en het verbruik van een Pro-abonnement zijn daarmee onbevestigd. Er is geen willekeurige commerciële ROM-site ingelezen. De alternatieve tweede Activity op apparaten zonder Presentation, Android 11–15, de meldingsdialoog, een echte grote disc en kaartuitval midden in een schrijfactie zijn niet opnieuw op hardware beproefd. Bij kaartuitval kan de tijdelijke map pas na terugkeer van de kaart worden opgeruimd.

De [schermopnamen](screenshots/) komen uit de emulator. De [lichte](screenshots/duo.png) en [donkere](screenshots/duo-donker.png) previews, [spelkeuze](screenshots/duo-download.png), [integraties](screenshots/duo-integraties.png) en [ROM-map](screenshots/duo-map.png) plaatsen telkens twee gelijktijdige schermen verkleind onder elkaar. Het bovenste scherm is vastgelegd met Android CLI en het onderste met Android screencap via de afzonderlijke display-ID.

## Bouwen op Windows

De app gebruikt de Android-framework-API’s rechtstreeks. Alle Java-code staat in [src/nl/duodeck](src/nl/duodeck/). De bron van de Windows-hulp is [overdracht.py](install/overdracht.py). De meegeleverde, ongewijzigde [Segno 1.6.6](https://pypi.org/project/segno/1.6.6/) Python-wheel bevat de BSD-licentie onder `segno-1.6.6.dist-info/licenses/LICENSE` en wordt alleen voor de optionele lokale QR-code gebruikt.

Voor dit project volstaan PowerShell 7, JDK 17, Android SDK-platform 36 en Build Tools 36.0.0. Op deze pc staan ze onder `$HOME/Android`. Open PowerShell in de projectmap.

```powershell
$env:ANDROID_HOME = "$HOME/Android"
$env:JAVA_HOME = "$env:ANDROID_HOME/jdk17"
./build.ps1 -Tests
python -I -B tests/pakket.py
python -I -B tests/catalogi.py --online --all-indexes --all-makers
python -I -B install/overdracht.py --selftest
```

[build.ps1](build.ps1) gebruikt aapt2, javac, d8, zipalign en apksigner. Zonder `-Tests` wordt alleen DuoDeck gebouwd. De eerste build genereert een persoonlijk ondertekeningscertificaat in `%LOCALAPPDATA%\DuoDeckSigning` met een via Windows DPAPI beschermd wachtwoord. Bewaar dit materiaal privé voor updates. Op een andere pc ontstaat bij een nieuwe sleutel een ander certificaat. Een APK met een afwijkende handtekening kan de bestaande installatie niet bijwerken. Een nieuwe build kan een andere hash hebben. De meegeleverde controlebestanden en installatiebundel horen bij de geleverde build.

## Herhalen op een eigen testemulator

Gebruik een lege testemulator met een eigen AVD-map en een vrije poort. De gebruikte instellingen staan hieronder. Ze laten een bestaand standaard-AVD en aangesloten telefoons ongemoeid.

```powershell
$sdk = $env:ANDROID_HOME
$env:ANDROID_EMULATOR_HOME = "$env:TEMP/DuoDeck-$([guid]::NewGuid())"
$env:ANDROID_AVD_HOME = "$env:ANDROID_EMULATOR_HOME/avd"
New-Item -ItemType Directory -Force $env:ANDROID_AVD_HOME
android --sdk=$sdk sdk install system-images/android-36/default/x86_64
'no' | & "$sdk/cmdline-tools/latest/bin/avdmanager.bat" create avd -n Deck36 -k 'system-images;android-36;default;x86_64' -p "$env:ANDROID_AVD_HOME/Deck36.avd"
$config = "$env:ANDROID_AVD_HOME/Deck36.avd/config.ini"
$lines = Get-Content $config
foreach ($value in @("hw.lcd.height=1080","hw.lcd.width=1920","hw.lcd.density=320","hw.gpu.enabled=yes","hw.keyboard=yes","hw.display1.width=1280","hw.display1.height=960","hw.display1.density=240","hw.initialOrientation=landscape")) {
    $key = '^'+[regex]::Escape($value.Split('=')[0])+'=.*'
    if ($lines -match $key) { $lines = $lines -replace $key,$value } else { $lines += $value }
}
$lines | Set-Content $config -Encoding ascii
Start-Process -FilePath "$sdk/emulator/emulator.exe" -WindowStyle Hidden -ArgumentList "-avd Deck36 -port 5676 -no-snapshot -no-boot-anim -no-audio -gpu swiftshader -cores 4 -memory 4096"
```

Het uitgevoerde experiment gebruikte ook `-no-window`, zodat het op de achtergrond draaide. Voor handmatige interactie kun je een eigen emulatorvenster openen. Wacht tot Android is opgestart. Controleer met `adb -s emulator-5676 emu avd name` dat het gekozen serienummer bij Deck36 hoort.

```powershell
$s = 'emulator-5676'
adb -s $s install -r dist/DuoDeck.apk
adb -s $s install -r dist/Tests.apk
adb -s $s shell pm grant nl.duodeck android.permission.POST_NOTIFICATIONS
adb -s $s shell am instrument -w nl.duodeck.tests/nl.duodeck.Checks
```

Voor de volledige test maak je op deze testemulator een lege map `Documents/DuoDeckTest` en kies je deze in DuoDeck bij **Instellingen › Opslag en uitpakken › Per systeem › Game Boy › Eigen ROM-map kiezen**. Selecteer het startpakket, voeg Homebrew Plus toe en laat het account ongekoppeld. `-e plus yes` test de reeds toegevoegde bronnen. `-e github yes` voegt de anonieme versiecontrole toe aan de live tests. Die kunnen mislukken bij een GitHub-limiet, een gewijzigde index of veranderde titelaantallen. De opslagtest controleert de exacte testmap en verwijdert uitsluitend zijn zelfgemaakte testbestanden. De integratietest verwacht dit lege accountprofiel. Voeg `-e live yes` toe voor de openbare metadatacontroles, `-e saf yes` voor de gekozen map en `-e flow yes` voor de volledige gesimuleerde download en navigatie. Gebruik `-e dual yes` in combinatie met `-e flow yes` voor de extra controles van schermresolutie, tweede scherm en welkomstdialoog met de standaard schermindeling. Met `-e pauseProgress yes` blijft de proef even op een herkenbaar percentage staan voor de schermafbeelding. Met `-e pauseReceipt yes` kan ook de geslaagde opslag worden vastgelegd. De afzonderlijke proef met `-e pauseSources yes` toont het advies na een lege zoekopdracht. De integratietest gebruikt tijdelijke testsleutels in de geïsoleerde app en wist ze na afloop.

```powershell
adb -s $s shell am instrument -w -e live yes -e plus yes -e saf yes -e flow yes -e dual yes -e pauseProgress yes -e pauseReceipt yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $s shell am start -n nl.duodeck/.Main
adb -s $s emu multidisplay del 1
Start-Sleep -Seconds 2
adb -s $s shell am instrument -w -e live yes -e plus yes -e saf yes -e flow yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $s shell am start -n nl.duodeck/.Main
adb -s $s emu multidisplay add 1 1280 960 240 1739
adb -s $s shell dumpsys display
adb -s $s logcat -b crash -d
adb -s $s emu kill
```
