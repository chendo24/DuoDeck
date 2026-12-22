# DuoDeck 2.1 · bouw en verificatie

Getest op 22 december 2026 met een apart, tijdelijk Android 16 AVD (API 36, AOSP x86_64). De test heeft geen persoonlijk apparaat gebruikt. De installatie kreeg updates van 1.0 naar 2.0 en van 2.0 naar 2.1 via `adb install -r`. De selectie, de drie voorbeeldbronnen en de maptoestemming waren daarna nog beschikbaar. De eerdere controles van de eerste start, vliegtuigstand en de Android-bestandskiezer zijn met versie 2.0 uitgevoerd. De focuscontroles, volledige instrumentatie en de installatiecontrole zijn met 2.1 herhaald. Er is geen persoonlijk account gekoppeld.

## Resultaat

**122 instrumentatiecontroles geslaagd op twee schermen**. Daarnaast slaagden de [112 toepasselijke controles op één scherm](tests/resultaten-enkel.txt) op dezelfde APK. De meeste controles overlappen. Zie [testuitvoer](tests/resultaten.txt), [testbron](tests/Checks.java), [manifestcontrole](tests/manifest.txt), [handtekening](tests/ondertekening.txt) en [APK-hash](dist/DuoDeck.apk.sha256).

| Onderdeel | Wat werkelijk is getest |
|---|---|
| Android | `nl.duodeck`, minimum 30, doel 36, alleen INTERNET, aanraakscherm optioneel. Installatie vanuit de gebouwde APK en eerste start op API 36. |
| Ondertekening | Eigen lokaal gegenereerd zelfondertekend releasecertificaat, RSA 3072, APK Signature Scheme v3. Het certificaat van 1.0, 2.0 en 2.1 heeft dezelfde SHA-256-vingerafdruk. [Installatiecontrole](tests/update.txt). |
| Twee schermen | Twee afzonderlijke Android-displays van 1920×1080 en 1280×960. Aanraakselectie op het tweede scherm, details op het eerste. Fysieke display-ID’s niet verondersteld. De emulator gebruikte logische ID’s 0 en 2 en na opnieuw aansluiten ID’s tot en met 7. Alle drie knoppen van de eerste start zijn op het tweede scherm aangeraakt. De volgorde en acties zijn op beide schermen gecontroleerd. |
| Herstel | Scherm verwijderd met een open bestandskeuze, doorgegaan op één scherm en het scherm opnieuw toegevoegd. Na slaap en hervatten bleven zoekterm en favoriet behouden. Beide rollen zijn omgewisseld. Na een tik op de tegel en schermverlies bleef de [eerste regel zichtbaar geselecteerd](screenshots/schermverlies.png). Eén A opende de TorBox-koppeling. B sloot deze zonder een opdracht te starten. De Presentation-route werkte op de emulator. De alternatieve tweede activiteit is niet op hardware getest. |
| Navigatie | ADB-invoer met D-pad, A/B, L1/R1, L2/R2, X, Y, Start en aanrakingen per display. Zoeken op Waternet, filteren op systeem en favorieten, selectiemarkering en menu’s. Pagina 3 toont aparte DS- en 3DS-labels voor Wordle. Op pagina 12 met vijf spellen is de knoppenbalk bereikbaar. De instrumentatie controleert ook een synthetische laatste rij met twee plaatsen, alle vijf knoppen, Select en terugkeer naar het raster. |
| Bronnen | Startpakket met 170 gegroepeerde titels bij die meting. In vliegtuigstand bleven de 5 lokale vermeldingen zichtbaar en verschenen twee onafhankelijke foutmeldingen. Na opnieuw proberen waren de 170 titels weer zichtbaar. De losse Universal-DB-link en het lokale bestand `Documents/start.json` via de Android-bestandskiezer toonden de juiste voorbeelden. Ook tests met afgeschermde JSON-bron, Torznab-XML, gevaarlijke velden en dubbele links. |
| Externe metadata | Live Universal-DB, Homebrew Hub zoeken en tweede pagina. Live HEAD van een openbare GitHub-release vanuit Android. Geen echte ROM opgehaald. |
| TorBox | Lokale testdoubles voor account, apparaatcode met wachtantwoord, magnet met cachetreffer en -misser, torrentupload, webdownload, bestand-ID 0, bestanden in eigen bibliotheek, wachtrij, limieten, verkeerde redirect en opslag. Test door de app zelf vanaf de gekozen titel via nagebootste sleutelkoppeling, expliciet bevestigen, bestand kiezen, opnieuw bevestigen, CDN-omleiding en uitlezen van vier synthetische bytes in de gekozen map. |
| Opslag | Werkelijke Android Storage Access Framework-toestemming voor `Documents/DuoDeckTest`. Schrijven, hernoemen, teruglezen, annulering, bestaand bestand beschermen, onvolledig antwoord, 5 GiB-grootte als metadata en onvoldoende ruimte als testinvoer. Geen echte overdracht van 5 GiB. |
| Installatiehulp | QR-generatie en Tk-afbeelding gecontroleerd. Testserver uitsluitend op loopback, onbekende paden 404, HEAD zonder lichaam en GET met byte-identieke release-APK. Geen overdracht over wifi naar een fysiek toestel. |

Niet getest met een echte Retroid Pocket Duo, echte TorBox-credentials, een echte Torznab-index, een echte SD-kaart of een privéserver. Een accountplan, externe host, apparaatfirmware of andere downloadserver kan effect hebben op beschikbaarheid. De app weigert onbekende downloadservers ook wanneer een legitieme dienst van domein wisselt. Er is niets geüpload of publiek gedeeld.

## Focus in versie 2.1

In 2.0 liet Android bij het openen vanuit touch de markering soms weg. Met de pijlen op het tweede scherm kon wel een concrete regel worden gekozen. In 2.1 vraagt de primaire lijst bij openen en bij een pijltik de native focus via [View.requestFocusFromTouch](https://developer.android.com/reference/android/view/View#requestFocusFromTouch%28%29). De bediening op het andere scherm heeft één focuspunt en geeft de toetsen door aan de echte dialoog. De lijst verwerkt A zelf. De wijziging is beperkt tot keuzelijsten. Bevestigingsknoppen, tekstvelden en toetsenbord krijgen geen voorgekozen actie.

- De [derde optie boven](screenshots/focus.png) en de [derde optie onder](screenshots/focus-onder.png) kwamen overeen. Een druk op A opende ROM-mappen. Na loskoppelen en opnieuw aansluiten van het tweede scherm bleef deze derde optie geselecteerd. Met omgewisselde schermrollen is de tegel op de hoofdweergave en vervolgens de actie op de andere weergave getest. In beide gevallen opende één druk op A de TorBox-koppeling. Een lange druk op A vanuit de spelkeuze stopte bij de accountkeuze.
- De geautomatiseerde test begint in aanraakmodus, kiest de tweede optie en stuurt een echte Android-toetsgebeurtenis met herhaling door de invoerlaag. Een teller verifieert dat precies één actie is uitgevoerd. Een tweede teller bevestigt dat de vervolgactie na B nog op nul staat.
- Een vroege ontwikkeltest riep de gebeurtenisafhandeling rechtstreeks aan en controleerde onmiddellijk de teller. De test faalde. De definitieve test injecteert gebeurtenissen via de invoerlaag en wacht op de actie. De emulatorcontrole via ADB is onafhankelijk daarvan uitgevoerd.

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

De schermafbeeldingen onder [screenshots](screenshots/) komen uit de geïnstalleerde app. Hoofdschermen, keuzelijsten, focus, zoeken, schermwissel en schermverlies zijn opnieuw vastgelegd met 2.1. Ongewijzigde weergaven zoals welkom, offline en de paginavoorbeelden zijn afkomstig van 2.0. Het bovenste scherm is vastgelegd met Android CLI en het onderste met Android screencap op het door SurfaceFlinger gemelde display. Het zijn afzonderlijke schermopnamen. De [samengestelde preview](screenshots/duo.png) zet de twee verkleinde opnamen onder elkaar. Deze compositie geeft geen fysieke afmetingen van de Duo weer.
