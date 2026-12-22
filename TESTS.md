# DuoDeck 2.4.1 · bouw en verificatie

De definitieve APK heeft versionCode 10, pakketnaam `nl.duodeck` en dezelfde persoonlijke releasesleutel als 1.0 tot en met 2.4. [Manifest](tests/manifest.txt) · [Ondertekening](tests/ondertekening.txt) · [Installatievergelijking](tests/update.txt) · [Testcode](tests/Checks.java) en [uitbreiding](tests/Advanced.java) en [WebDAV-proeven](tests/DavChecks.java).

## Android 16 op de geïsoleerde emulator

| Proef | Resultaat |
| --- | --- |
| [Twee displays](tests/resultaten.txt) | 325 controles geslaagd. Boven 1920 × 1080, onderste interactief 1280 × 960. Twee werkelijke Android-display-ID's met Presentation. |
| [Eén display](tests/resultaten-enkel.txt) | 315 controles geslaagd. Lijst, spelacties, toetsen, account- en opslagflow. |
| Bronnen | Live startpakket 171 groepen, Homebrew Plus 103, samen 274 inclusief informatie zonder download. Homebrew Hub toont nu ook bestanden onder `files/`. De beelddekking is voor deze patch niet volledig opnieuw gemeten. |
| Schermwissel en invoer | Toetsen van [het onderste zoekscherm](screenshots/zoeken-onder.png) gaven [del in het invoerveld](screenshots/zoeken-boven.png). Dezelfde [tekst na schermverlies](screenshots/schermverlies.png). In de proefversie ook verdwijnen van het tweede scherm met ScreenScraper geselecteerd, toets A opende eenmaal de juiste rij. Schermrollen handmatig omgewisseld en hersteld. |
| Koude start | Het startpakket bleef na de update van 2.4 aanwezig. De emulator liet 171 titels zien. De uitgebreide [offlinetest](screenshots/offline.png), [pakketlink met bevestiging](screenshots/plus-import.png) en [handmatige herhaling](screenshots/plus-herhaald.png) zijn van 2.4. Op 2.4.1 zijn herhaalde import en offlinegedrag opnieuw getest met instrumentatie. |
| Systemen | 88 inclusief Overig, 79 geregistreerde systeemnummers. Eigen systeem op basis van NES, hergebruik submap, Game Boy-override, ontbrekende map, aliassen en ambigue extensies. |
| ZIP en SAF | Synthetische gegevens via nagebootste TorBox-API en CDN tot werkelijke Android-map. Eén gekozen spel uit meerdere, geen resterend archief, teruglezen en lokale markering. Ook submappen, CUE + BIN, intact arcade-archief, CRC, dubbele namen, symlink, traversal, te hoge compressie, onjuiste console, annuleren en overschrijven. |
| TorBox | Praktijktest met drie toegestane makerbestanden via de officiële WebDAV-dienst. Voor standaard- en batchtickets gaf de API een URL met volledige sleutel terug. De CDN-aanvraag bleef geblokkeerd. Testdubbels verifiëren o.a. dubbelzinnige of ontbrekende treffers, omleidingen, status, quota, cache, grootte, foutieve paden, mislukte verversing, hervatten zonder opnieuw toevoegen, achtergrondvoortgang en annulering. |
| ScreenScraper | Gesimuleerde zoekactie met aparte testgegevens, verkeerde host/redirect, systeem, CRC, naam, grootte, meerdere resultaten, taalvoorkeur, media-ID en bewaren/wissen gecontroleerd. De openbare rasterbeelden zijn zonder account getest. |
| OTA | Testantwoorden voor de privé-API met gecontroleerde en vervalste bestandsmetadata, SHA-256, pakket, certificaat, versie, eigenaar, zichtbaarheid en redirects. De officiële GitHub-API gaf bij de oude SHA-bijlage een 302 met de verwachte host en repository-ID. De geauthenticeerde CLI bleef buiten Android. |

De runs overlappen en worden afzonderlijk geteld. De optionele anonieme GitHub-controle van de nieuwste makerrelease (`-e github yes`) was begrensd door HTTP 403 en nul resterende aanvragen. De eindruns zijn zonder deze optionele externe controle uitgevoerd. De simulaties voor makerreleases en de live Homebrew Hub-, Universal-DB-, OpenEmu- en CHIP-8-data bleven ingeschakeld.

## Praktijkcontrole van de downloadroute

De gerichte proef begon met de echte bronadapters op Android 16. Na selectie van een ZIP uit Universal-DB meldde TorBox een downloadbaar bestand. De oude app stopte terecht bij de sleutel in de CDN-link. De patch kon dezelfde taak via WebDAV bewaren, veilig uitpakken en de DS-ROM teruglezen. Een afzonderlijke Game Boy-release uit Homebrew Plus belandde in een eigen map. Beide bestanden startten in systeememulators en reageerden op invoer. Op de definitieve APK zijn beide bestaande taken nogmaals zonder aanmaak uitgelezen en vergeleken. De bytes kwamen overeen.

Een 3DS-homebrewrelease doorliep op de definitieve APK het hele traject vanuit een live zoekresultaat, inclusief één cacheverversing na HTTP 404. Na het 303-antwoord werd alleen het geverifieerde bestand opnieuw opgevraagd. De app las het bestand van de juiste grootte terug uit de automatische submap. De interne structuur is afzonderlijk gecontroleerd. De praktijktest telt niet mee in de automatische aantallen. De lokale proeven, spelbestanden en accountgegevens worden niet meegeleverd.

## Installatieproef

Op een apart geïsoleerd profiel is de ongewijzigde getekende 2.4 geïnstalleerd en het startpakket gekozen. De test-APK leverde vervolgens de echte getekende 2.4.1 via een gesimuleerde privé-release aan de bestaande updater. De updater accepteerde de patch en toonde [Androids installatievenster](screenshots/android-update.png). Bij bevestiging verving Android het proces inclusief de instrumentatie, die daardoor `Process crashed` teruggaf. Deze overdracht telt niet mee in de aantallen. Pakketbeheer bevestigde daarna versie 2.4.1 met code 10. De geïnstalleerde APK was bytegelijk aan de distributie en startte met de bewaarde bronnen. Het tweeschermprofiel kreeg dezelfde update via adb met behoud van de ROM-map en beide bronpakketten.

Deze aparte installatieproef vereist een oudere, gelijk getekende proefbuild met de OTA-code en een hogere doelversie. Met `./build.ps1 -OnlyTests -OtaFixture dist/DuoDeck.apk` wordt de doel-APK uitsluitend in Tests.apk opgenomen. Installeer op de geïsoleerde testemulator de test-APK naast de oudere versie, geef DuoDeck het installatierecht en start de instrumentatie met `-e ota yes`. Controleer achteraf de versie en bytes via adb. De gewone release bevat geen test-APK of tweede app.

## Grenzen van de proef

Geen fysiek toestel, echte SD-kaart, geautoriseerde ScreenScraper-ontwikkelaarskoppeling of fijnmazig GitHub-token in Android gebruikt. Ongetest zijn onder meer de alternatieve tweede Activity op apparaten zonder Presentation, oudere Android-versies, kaartuitval midden in een schrijfactie, de toestemmingsdialoog bij meldingen en een volledig live privé-update met eigen token. Bij een kaartstoring kan de tijdelijke map pas na terugkeer van de kaart worden opgeruimd. De grootte- en vrijeruimtecontroles zijn met synthetische waarden getest. Een echte grote disc of volle kaart is niet nagebootst.

De [schermopnamen](screenshots/) komen uit de Android-emulator. De algemene afbeeldingen tonen de interface van 2.4. De bijgewerkte installatiebevestiging en éénschermweergave zijn van de updateproef. Het bovenste scherm is vastgelegd met Android CLI en het onderste met Android screencap op het door SurfaceFlinger gemelde display. De [lichte](screenshots/duo.png) en [donkere](screenshots/duo-donker.png) preview plaatsen beide beelden verkleind onder elkaar.


## Bouwen op Windows

De app gebruikt de Android-framework-API’s rechtstreeks. Alle Java-code staat in [src/nl/duodeck](src/nl/duodeck/). De bron van de Windows-hulp is [overdracht.py](install/overdracht.py). De meegeleverde, ongewijzigde [Segno 1.6.6](https://pypi.org/project/segno/1.6.6/) Python-wheel bevat de BSD-licentie onder `segno-1.6.6.dist-info/licenses/LICENSE` en wordt alleen voor de optionele lokale QR-code gebruikt.

Voor dit project volstaan PowerShell 7, JDK 17, Android SDK-platform 36 en Build Tools 36.0.0. Op deze pc staan ze onder `$HOME/Android`. Open PowerShell in de projectmap.

```powershell
$env:ANDROID_HOME = "$HOME/Android"
$env:JAVA_HOME = "$env:ANDROID_HOME/jdk17"
./build.ps1 -Tests
python -I -B tests/pakket.py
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
    $lines = $lines -replace ('^'+[regex]::Escape($value.Split('=')[0])+'=.*'), $value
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

Voor de volledige test maak je op deze testemulator een lege map `Documents/DuoDeckTest` en kies je deze in DuoDeck bij **Start → ROM-mappen → Alle systemen → Game Boy → Eigen ROM-map kiezen**. Selecteer het startpakket, voeg Homebrew Plus toe en laat het account ongekoppeld. `-e plus yes` test de reeds toegevoegde bronnen. `-e github yes` voegt de anonieme versiecontrole toe aan de live tests. Die kunnen mislukken bij een GitHub-limiet, een gewijzigde index of veranderde titelaantallen. De opslagtest controleert de exacte testmap en verwijdert uitsluitend zijn zelfgemaakte testbestanden. De integratietest verwacht dit lege accountprofiel. Voeg `-e live yes` toe voor de openbare metadatacontroles, `-e saf yes` voor de gekozen map en `-e flow yes` voor de volledige gesimuleerde download en navigatie. Gebruik `-e dual yes` in combinatie met `-e flow yes` voor de extra controles van schermresolutie, tweede scherm en welkomstdialoog met de standaard schermindeling. De laatste test gebruikt een tijdelijke testsleutel in de geïsoleerde app en wist die na afloop.

```powershell
adb -s $s shell am instrument -w -e live yes -e pictures yes -e plus yes -e saf yes -e flow yes -e dual yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $s shell am start -n nl.duodeck/.Main
adb -s $s emu multidisplay del 1
Start-Sleep -Seconds 2
adb -s $s shell am instrument -w -e live yes -e plus yes -e saf yes -e flow yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $s shell am start -n nl.duodeck/.Main
adb -s $s emu multidisplay add 1 1280 960 240 0
adb -s $s shell dumpsys display
adb -s $s logcat -b crash -d
adb -s $s emu kill
```
