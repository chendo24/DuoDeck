# DuoShop 0.7.0.0 voor Android en de Retroid Pocket Duo

[Download de ondertekende APK](https://github.com/chendo24/DuoDeck/releases/download/v0.7.0.0/DuoDeck.apk) · [Release en SHA-256](https://github.com/chendo24/DuoDeck/releases/tag/v0.7.0.0) · [Duo Rij-weergave](screenshots/onder-rij.png) · [Duo spel boven](screenshots/duo-spel-boven.png) · [Duo Store Command Deck](screenshots/duo-spel-onder.png) · [Telefoon](screenshots/telefoon.png) · [Spelpagina telefoon](screenshots/telefoon-spel.png) · [Eén scherm](screenshots/enkel.png) · [OLED-donker](screenshots/enkel-donker.png) · [Duo donker](screenshots/duo-donker.png)

![DuoShop op twee Android-schermen](screenshots/duo.png)

[Spelpagina landschap](screenshots/spel-enkel.png) · [Schermmodus & Weergave](screenshots/schermmodus.png) · [Zichtbare platformen](screenshots/zichtbare-platformen.png) · [Instellingen boven](screenshots/instellingen-boven.png) · [Instellingen onder](screenshots/instellingen-onder.png)

## Wat is er nieuw in 0.7.0.0?

- **Snellere & slimmere downloadmethodes (ook zonder account!)**: onder **Instellingen › Downloadmethode** kies je naadloos tussen **Automatisch (Aanbevolen)**, **Direct (Turbo HTTPS — 4 parallelle stromen + hervatten, geen account nodig)**, **TorBox**, **Real-Debrid** en **AllDebrid** (met 1-scherm API-sleutelwizard onder **Instellingen › Cloud-accounts**). In *Automatisch* pakt DuoShop direct Turbo HTTPS voor directe ROM-sites en schakelt bij een ongecachete BlueRoms-magnet of zonder cloud-account automatisch naar een snelle directe spiegel! Via **Methode kiezen bij downloaden** (opt-in) kun je ook per spel kiezen.
- **5–10× sneller native C++ `.7z`-uitpakken**: echte native C++ 7-Zip (`7-Zip-JBinding-4Android 16.02-2.4`, 16 KiB uitgelijnd voor `arm64-v8a` & `x86_64`) gecombineerd met een 2-thread 1 MiB SAF-schrijfpijplijn en zero-copy hergebruik van Turbo-downloads — grote PS2/GC/Wii `.7z`-archieven pakken razendsnel uit zonder haperingen.
- **Onverstoorbare achtergrond-engine & echte wachtrij**: een aparte Foreground Service (`DownloadService`, `dataSync`, `stopWithTask="false"`) met `PARTIAL_WAKE_LOCK`, `WifiLock` en schijf-gebaseerde wachtrij (`DownloadQueue`) zorgt dat downloads, zwaar `.7z`-uitpakken én de volledige wachtrij gewoon doorlopen als je naar Home gaat, je scherm uitdoet of DuoShop wegswipt uit Recents. **In wachtrij zetten** zet spellen direct in de wachtrij (geen *"Al een download bezig"*-blokkade meer).
- **Spelhoes behouden + vernieuwde Downloads-weergave**: voltooide downloads bewaren voortaan hun spelhoes, rating, genre, bron en gebruikte methode (direct uit de snelle beeldcache op zowel boven- als onderscherm). De Downloads-lijst onderaan heeft een grotere, krachtige Hero-kaart, duidelijkere badges en een snelle *Downloadmethode*-balk met achtergrondstatus.
- **Zwarte fading-lijnen & overloop opgelost**: de donkere lijnen boven/onder lijsten in *Bronnen*, *Sorteren & filteren* en alle andere lijsten zijn overal weggehaald; lijsten tot 8 items passen strak zonder scrollen en zonder over de header of regenboogstreep heen te tekenen.
- **Toetsenbord, geluid & Light Mode polish**:
  - **Geen `Spatie`-overlap meer** en duidelijke dynamische controller-labels op de speciale toetsen (**`[Y] ⌫ Wis`**, **`[X] Spatie`**, **`[L2] Leeg`** — past zich automatisch aan op Retro vs. Xbox). **`B`** sluit het toetsenbord altijd netjes af.
  - **Dubbele UI-klik verholpen** (Android-systeemklikgeluiden uitgeschakeld + debounce in `SoundEngine`).
  - **Light Mode onderste balk gefixt**: de actieve knoptekst (zoals **Downloads**) is in lichte modus nu haarscherp rood op lichte achtergrond in plaats van onzichtbaar wit.
  - **D-pad scroll-guard**: touch-scroll listener verstoort nooit meer D-pad navigatie op lange lijsten.

> **Direct bijwerken vanaf 0.6.0.2:** open **Instellingen › Updates › Controleren op updates** en tik één keer op bijwerken — DuoShop haalt `0.7.0.0` direct van GitHub op, controleert SHA-256 en handtekening en behoudt al je mappen, koppelingen en favorieten.

## Van spel naar ROM-map

1. Installeer `dist/DuoDeck.apk` (of update in-app via *Instellingen › Updates* — `versionCode 25`, dezelfde persoonlijke ondertekeningssleutel behoudt je mappen, koppelingen en favorieten).
2. **BlueRoms**, **HexRom**, **ConsoleROMs**, **Retrostic** en **PS2 CHD** staan direct klaar als ROM-bronnen; via **Instellingen › Bronnen** schakel je elke bron naar wens **Aan** of **Uit**, en bepaal je of je bij het downloaden zelf een bron wilt kiezen.
3. Kies je voorkeur onder **Instellingen › Downloadmethode** (standaard **Automatisch** — **Direct Turbo HTTPS** werkt meteen zonder account!) of koppel optioneel **TorBox**, **Real-Debrid** of **AllDebrid** in één scherm onder **Instellingen › Cloud-accounts**.
4. Kies eenmalig je `ROMs`-hoofdmap. Is de map nog leeg, dan maakt DuoShop met één tik alle benodigde consolemappen automatisch aan en herkent direct welke ROM's je al hebt.
5. Blader met **`L1`/`R1`** (consoles), **`L2`/`R2`** (pagina's naast het raster), **Filter** (`L3`), **Systemen** of in **Raster** / oneindige **Rij**-weergave, open een spel en tik op **Download** (of zet meerdere spellen direct in de wachtrij — ook op de achtergrond!).

**Downloadbeveiliging:** directe Turbo-downloads accepteren uitsluitend strikt toegestane HTTPS-443 hosts (`s*.hexrom.com`, `downloads.consoleroms.com`, `downloads.retrostic.com`, `download.ps2chd.com`) met SSRF/publieke-IP-controle. Cloud-routes versturen je API-sleutel uitsluitend naar de bijbehorende officiële API (`api.torbox.app`, `api.real-debrid.com`, `api.alldebrid.com`) en nooit naar CDN's of ROM-bronnen; wachtrij- en offline caches bevatten nooit tokens of geheimen.

Voor overdracht vanaf Windows pak je `dist/DuoDeck-Windows.zip` uit en start je **Naar-Retroid.cmd** (vereist Python 3). Beide apparaten op dezelfde vertrouwde wifi zetten: alleen de APK is maximaal tien minuten bereikbaar via een willekeurig lokaal HTTP-adres.

## Snel naar de juiste plek

| Je wilt | Ga naar |
| --- | --- |
| Downloadmethode kiezen (Auto, Direct Turbo, TorBox, Real-Debrid, AllDebrid) | **Instellingen › Downloadmethode** (of direct vanuit **Downloads**) |
| TorBox, Real-Debrid of AllDebrid koppelen of controleren | **Instellingen › Cloud-accounts** |
| Door alle consoles bladeren | **`L1` / `R1`** in de bovenbalk of **Systemen** op de onderste balk (retro console-icoontjes) |
| Sorteren op rating, naam, grootte of genre | **Filter** rechtsboven (of druk op **`L3`**) |
| Naar vorige/volgende pagina spellen | **`L2` / `R2`** (of `‹` / `›`) direct naast het spellenraster |
| ROM-bronnen aan/uit zetten of bronkeuze inschakelen | **Instellingen › Bronnen** (*BlueRoms*, *HexRom*, *ConsoleROMs*, *Retrostic*, *PS2 CHD*, *Bron kiezen bij downloaden*) |
| Retro- of Xbox-knoppenindeling aanpassen | **Instellingen › Beeld en bediening › Knoppenindeling** (*Automatisch*, *Retro*, *Xbox*) |
| Screenshots op volledig scherm bekijken | Tik op een screenshot (of druk op **`X`** / **`Y`**) → blader met **`L1` / `R1`**, D-pad of swipe |
| Wisselen tussen Raster en oneindige Rij | 1-tik **`[▦ | ☰]`** in de bovenbalk (of D-pad omhoog) of **Instellingen › Beeld en bediening › Weergave** |
| Actieve achtergrond-downloads, spelhoes & wachtrij bekijken | **Downloads** op de onderste balk (of `Select`) |
| Geluid, crossfade-muziek of eigen muziek instellen | **Instellingen › Beeld en bediening › Geluid en muziek** |
| Zichtbare consoles of ROM-hoofdmap beheren | **Instellingen › Opslag en uitpakken** |
| Direct bijwerken naar de nieuwste versie | **Instellingen › Updates › Controleren op updates** |

## Verwijzingen

[Bronnen en downloadroute](BRONNEN.md) · [Tests en zelf bouwen](TESTS.md) · [Onderzoek](ONDERZOEK.md)

De meegeleverde lettertypefamilie **Chakra Petch** (Medium, SemiBold en Bold) komt van [Google Fonts](https://github.com/google/fonts/tree/main/ofl/chakrapetch) onder de SIL Open Font License (`assets/chakrapetch-OFL.txt`). De 114 retro console-icoontjes vallen onder CC-BY-4.0 (`assets/console-icons-LICENSE.txt`). Native C++ `.7z`-ondersteuning gebruikt 7-Zip-JBinding-4Android (LGPL-2.1+), met zuivere Java-fallback via Apache Commons Compress (Apache-2.0) en Tukaani XZ for Java (Public Domain). DuoShop bevat geen ROM's en start of installeert geen spellen.
