# DuoDeck 2.2 · bouw en verificatie

Getest op 22 december 2026 op een geïsoleerde Android 16-emulator (AOSP x86_64, API 36). **156 controles geslaagd met twee schermen** en **146 geslaagd met één scherm** op dezelfde APK. Deze reeksen overlappen. Na de laatste test was de crashbuffer leeg.

[Beide schermen](tests/resultaten.txt) · [Eén scherm](tests/resultaten-enkel.txt) · [Testbron](tests/Checks.java) · [Manifest](tests/manifest.txt) · [Handtekening](tests/ondertekening.txt) · [Installatie en SHA-256](tests/update.txt) · [Privérelease](https://github.com/chendo24/DuoDeck/releases/tag/v2.2)

## Wat gecontroleerd is

| Onderdeel | Resultaat |
|---|---|
| Update | `adb install -r` van 2.1 naar 2.2 hield de drie bronnen, de favoriet Pocket Dragster en de Game Boy-maptoegang intact. De eerste installatietijd bleef gelijk. De geïnstalleerde APK en de uitgeleverde APK hebben dezelfde SHA-256. Zelfondertekend RSA-certificaat van 3072 bits, APK Signature Scheme v3. Dezelfde certificaatvingerafdruk voor 1.0, 2.0, 2.1 en 2.2. |
| Android | `nl.duodeck`, versiecode 4, minimum 30, doel 36. Internet, netwerkstatus, door de gebruiker gestarte overdrachten en optionele meldingen. De service en stopontvanger zijn intern. Alleen toegang tot gekozen lokale mappen. |
| Offline | Na online laden en opnieuw starten in vliegtuigstand bleven alle [170 titels](screenshots/offline.png) uit deze meting beschikbaar. Een proefversie sloeg drie namen met een schuine streep over. Dat is hersteld en afgedekt met een test. Informatie over [bronuitval en ouderdom](screenshots/bronfout.png) blijft apart zichtbaar. Universal-DB uitschakelen en offline weer inschakelen liet acht titels over. Na netwerkherstel en opnieuw laden waren het er weer 170. |
| Bronbeheer | Gecontroleerd met echte openbare metadata van Universal-DB, zoeken en pagina twee van Homebrew Hub en alleen de HEAD-respons voor een GitHub-release. Daarnaast JSON, Torznab, foutieve of lege antwoorden, duplicaten, verwijderen, zoeken en geïsoleerde opslag van sleutels. De offline lijst bevat geen downloadkandidaten of privésleutels. Een eigen beveiligde catalogus en Mijn TorBox blijven buiten die kopie. |
| Schermen | Afzonderlijke Android-displays van 1920×1080 en 1280×960, met een raster van 5×3 onder. Na een tik onderaan en [schermverlies tijdens de spelkeuze](screenshots/schermverlies.png) bleef de rij zichtbaar geselecteerd. B sloot de keuze. Bij heraansluiten herkende de app het nieuwe logische ID. Licht, donker en systeem zijn doorlopen met behoud van selectie. Nachtstand aan en uit via Android, herstart en één scherm ook gecontroleerd. |
| Bediening | Aanraakmodus, D-pad, A/B, X, Start, Select, bladertoetsen, favoriet, focus, tekstinvoer, laatste gedeeltelijke rij en alle vijf onderste knoppen. De welkomstknoppen hebben op beide schermen dezelfde volgorde. Eén A met toetsherhaling activeert één rij. Het volgende venster krijgt geen automatische bevestiging. |
| TorBox | Lokale testdoubles voor account, apparaatcode, magnet met en zonder cachetreffer, torrentupload, webdownload en persoonlijke bibliotheek. `download_finished=true` met `download_present=false` en vervolgens `files=null` blijft wachten. Pas na aanwezigheid en de bestandslijst komt de keuze. Statuscontrole herhaalt geen aanmaakopdracht. Ook verkeerd ID, definitieve fout, HTTP 429 met wachttijd en een verlopen ticket met een nieuwe aanvraag zijn getest. |
| Netwerkroute | Geen downloadticket vóór de bevestigde opslag. Alleen de TorBox-API ontvangt de accountsleutel. Getest met toegestane CDN-hosts, een doorgestuurde download, onbekende eerste bestemming, misleidende domeinnamen, onveilige omleidingen, verboden bestandstypen, HTML, ZIP en afgebroken overdracht. Geen alternatieve downloadroute. |
| Achtergrond | De werkelijke Android JobService op API 36 zette een gesimuleerde overdracht voort terwijl de app op de achtergrond stond. De stopontvanger negeerde een verouderd commando. Het juiste commando stopte de overdracht zonder tweede aanvraag of definitief bestand. De test stuurde het commando rechtstreeks naar de ontvanger. De meldingsrechten waren verleend op de testemulator. |
| Opslag | De integratietest doorliep de app van spelkeuze en gesimuleerde koppeling tot expliciete bevestiging, omleiding en vier teruggelezen testbytes via het Android Storage Access Framework in `Documents/DuoDeckTest`. De lokale markering verdween na verwijdering van het testbestand. Annuleren, beschermen van bestaande bestanden en opruimen van een gesimuleerd achtergebleven tijdelijk bestand met behoud van een vreemde `.part` slaagden. Onvoldoende ruimte en een schijfgrootte van 5 GiB waren testinvoer. |
| Windows-hulp | QR-code en venster getest op de lokale computer. Zelftest op het loopbackadres met een onbekend pad, HEAD zonder inhoud en GET met byte-identieke APK. |

De handmatige proeven met de Android-bestandskiezer voor JSON-import, slaapstand en omgewisselde schermrollen zijn uitgevoerd bij 2.0 en 2.1. De nieuwe versie herhaalt de automatische controles van bronherkenning, bediening en focus. Zie ook het [onderzoek](ONDERZOEK.md).

## Grenzen van de proef

Geen fysiek apparaat, echte TorBox-opdracht, werkelijk spelbestand, persoonlijke index, echte SD-kaart of overdracht via thuiswifi gebruikt. De onderbreking door procesverlies is nagebootst met een geregistreerd tijdelijk bestand. Een werkelijke systeemstop midden in een grote download, de tik op de Android-melding en de meldingstoestemmingsvraag zijn niet afzonderlijk getest. Alleen de Presentation-route en API 36 zijn op een emulator beproefd. Werkelijke firmware, accountplan en hostbeschikbaarheid kunnen verschillen. Onbekende downloadservers blijven geblokkeerd.


## Bouwen op Windows

De app gebruikt de Android-framework-API’s rechtstreeks. Alle Java-code staat in [src/nl/duodeck](src/nl/duodeck/). De bron van de Windows-hulp is [overdracht.py](install/overdracht.py). De meegeleverde, ongewijzigde [Segno 1.6.6](https://pypi.org/project/segno/1.6.6/) Python-wheel bevat de BSD-licentie onder `segno-1.6.6.dist-info/licenses/LICENSE` en wordt alleen voor de optionele lokale QR-code gebruikt.

Voor dit project volstaan PowerShell 7, JDK 17, Android SDK-platform 36 en Build Tools 36.0.0. Op deze pc staan ze onder `$HOME/Android`. Open PowerShell in de projectmap.

```powershell
$env:ANDROID_HOME = "$HOME/Android"
$env:JAVA_HOME = "$env:ANDROID_HOME/jdk17"
./build.ps1 -Tests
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

Voor de volledige test maak je op deze testemulator een lege map `Documents/DuoDeckTest` en kies je deze in DuoDeck bij **Start → ROM-mappen → Game Boy**. Selecteer het startpakket en laat het account ongekoppeld. De opslagtest controleert de exacte testmap en verwijdert uitsluitend zijn zelfgemaakte testbestanden. De integratietest verwacht dit lege accountprofiel. Voeg `-e live yes` toe voor de openbare metadatacontroles, `-e saf yes` voor de gekozen map en `-e flow yes` voor de volledige gesimuleerde download en navigatie. Gebruik `-e dual yes` in combinatie met `-e flow yes` voor de extra controles van schermresolutie, tweede scherm en welkomstdialoog met de standaard schermindeling. De laatste test gebruikt een tijdelijke testsleutel in de geïsoleerde app en wist die na afloop.

```powershell
adb -s $s shell am instrument -w -e live yes -e saf yes -e flow yes -e dual yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $s shell am start -n nl.duodeck/.Main
adb -s $s emu multidisplay del 1
Start-Sleep -Seconds 2
adb -s $s shell am instrument -w -e live yes -e saf yes -e flow yes nl.duodeck.tests/nl.duodeck.Checks
adb -s $s shell am start -n nl.duodeck/.Main
adb -s $s emu multidisplay add 1 1280 960 240 0
adb -s $s shell dumpsys display
adb -s $s logcat -b crash -d
adb -s $s emu kill
```

De schermafbeeldingen onder [screenshots](screenshots/) komen uit de geïnstalleerde app. De hoofdschermen in licht en donker, de themakeuze, offline gegevens, bronmeldingen, schermverlies en pagina drie komen uit 2.2. Eerdere voorbeelden van onder meer de eerste start, zoeken, import en focus zijn afkomstig uit 2.0 en 2.1. Het bovenste scherm is vastgelegd met Android CLI en het onderste met Android screencap op het door SurfaceFlinger gemelde display. Het zijn afzonderlijke schermopnamen. De [samengestelde preview](screenshots/duo.png) zet de twee verkleinde opnamen onder elkaar. Deze compositie geeft geen fysieke afmetingen van de Duo weer.
