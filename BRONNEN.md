# Bronnen en downloadroute (2.6.2)

## Hoofdwinkel: BlueRoms

Vanaf **2.6.1** is **BlueRoms** (`www.blueroms.ws`) de standaard hoofdwinkel van DuoDeck, zonder API-sleutel of indexerkoppeling:

- **Bladeren en zoeken**: DuoDeck bevraagt alleen de openbare `/search`-pagina's (60 kaarten per pagina, gesorteerd op score of relevantie) en toont paginering met `+` wanneer er meer resultaten op BlueRoms beschikbaar zijn. Bij ≤6 geselecteerde platformen worden die parallel opgevraagd en gemengd; bij >6 platformen gebruikt de app `p=0` met fallback op zichtbare platformen als pagina 1 geen zichtbare platformen bevat.
- **Speldetails via `/game/`**: bij het openen van een BlueRoms-spel (wanneer ScreenScraper niet gekoppeld is) haalt DuoDeck automatisch de toegestane publieke `/game/<platform>/<slug>`-pagina op voor genre, ontwikkelaar, uitgever, score en een vers `/download/`-token. HTML-commentaarblokken worden vooraf verwijderd.
- **Hoezen**: publieke cover-URL's worden streng gevalideerd op `/static/game/<id>/imgs/covers/cover<n>.(png|jpg|jpeg|webp)`. Omdat BlueRoms JPEG-bytes soms met `Content-Type: image/png` levert, valideert `Media.decode()` het daadwerkelijk gedecodeerde beeldformaat (`image/(png|jpeg|gif|webp)`) binnen de grootte- en pixellimieten.
- **Respect voor `robots.txt`**: `/download/`, `/direct_download/` en `/tool_download/` worden nooit in bulk gecrawld. Alleen bij een expliciete **Download**-actie door de gebruiker mag de app één geselecteerd `/download/`-token ophalen (en bij een verlopen token eenmalig verversen via `/game/<platform>/<slug>`). De daaruit verkregen BTIH wordt opgeschoond (trackers/passkeys/webseeds gestript) en uitsluitend aan TorBox aangeboden.
- **Platformen zonder map**: `Switch 2` en `PS5` hebben bewust geen ES-DE-mapkolom in `assets/platforms.txt` en blijven daarom `Alleen info`, zodat een PS5- of Switch 2-uitgave nooit per ongeluk in `ps4` of `switch` terechtkomt.
- **Offline cache**: alleen opgeschoonde publieke browse-metadata van BlueRoms (zonder `/download/`-tokens, magnets of links) mag in `blueroms.catalogue-v1` worden bewaard.

## Aanvullende titellijsten: No-Intro & Redump

Via **Systemen** (of als aanvulling in het raster) haalt DuoDeck op aanvraag openbare titellijsten op uit [Libretro Database](https://github.com/libretro/libretro-database/tree/master/metadat) voor **85 systemen** (`assets/indexes.txt`).

- In `Browser.combine()` staat **BlueRoms altijd bovenaan**. No-Intro/Redump vult alleen ontbrekende titels aan (deduplicatie met accent-gevouwen `system + Store.normalize(title)`), zonder DAT-hashes aan BlueRoms-uitgaven toe te schrijven.
- Bladeren door een titellijst start nooit een download.

## Eigen zoekdiensten en migratie

- **Torznab & Newznab**: alleen openbare HTTPS-API's op poort 443 tot en met `/api`, zonder sleutel of query in de URL. De sleutel staat afzonderlijk en versleuteld in Android Keystore. Nieuwsgroepen vereisen een geverifieerd actief TorBox Pro-abonnement (`plan == 2`).
- **Prowlarr koppelen**: leest alleen actieve zoekbare indexers uit via `GET /api/v1/indexer` met `X-Api-Key`.
- **Mijn TorBox**: optionele weergave van je persoonlijke bibliotheek (webdownloads, torrents en met Pro ook Usenet).
- **Lokaal JSON-pakket**: alleen `blueroms`, `torznab` en `newznab` worden nog actief geladen (maximaal 24 bronnen).
- **Migratie vanaf 2.5 / 2.6**: oude ingebouwde bundels (Startpakket, Homebrew Plus, Magnetbronnen, Universal-DB, Homebrew Hub, OpenEmu, CHIP-8, Mojon Twins en Webmap) zijn verwijderd. Eventuele eerdere eigen bronnen worden veilig onder `legacySources` (read-only) bewaard. Voor favorieten uit oude bronnen bewaart `Offline.cleanupLegacy()` uitsluitend `{title, system}` voordat verouderde `*.catalogue-v1`-bestanden worden verwijderd.

## TorBox-only downloadroute

1. **TorBox is de enige bron voor spelbytes**: `https://api.torbox.app/v1/api/` voor opdrachten (`createtorrent`, `webdl/createwebdownload`, `usenet/createusenetdownload`, `requestdl`), gevolgd door geverifieerde HTTPS-CDN-domeinen (`*.tb-cdn.cx`, `.io`, `.pw`, `.sh`, `.st`, `.to`, `.earth`, max. 4 redirects, geen API-header).
2. **WebDAV-route**: als een `requestdl`-link op een geverifieerde CDN-host de eigen accountsleutel als enige `token`-parameter bevat, wordt die link geweigerd en gaat de app uitsluitend via `https://webdav.torbox.app` met Basic-auth op exact één gematcht bestand (zonder redirects).
3. **Strikt gescheiden sleutels**: geen enkele API-sleutel gaat naar BlueRoms, een CDN of een andere dienst. Bij HTTP 429 wordt `Retry-After` gerespecteerd.
4. **Veilige lokale opslag**: alleen via Android Storage Access Framework (`ROMs`-hoofdmap of eigen systeemmap). Bestanden worden eerst als `.part` geschreven, op grootte en (bij bekende losse ROM) SHA-1 gecontroleerd en daarna atomisch hernoemd. Onbekende hosts, zip-slip, versleutelde archieven en dubbele namen blokkeren de opslag.

## Afbeeldingen en privacy

Publieke BlueRoms-covers en optionele ScreenScraper-beelden worden lokaal gecachet zonder omleidingen en met strikte limiet op bestandsgrootte en pixels. Voor ScreenScraper is eigen officiële API-toegang vereist; bij gekoppeld ScreenScraper-account overschrijft dat de automatische BlueRoms `/game/`-verrijking. Back-up van appdata staat uit.

De lettertypen **Fredoka** en **Silkscreen** zijn lokaal meegeleverd onder de SIL Open Font License (`assets/fredoka-OFL.txt` en `assets/silkscreen-OFL.txt`).

## App-updates (2.6.2)

Vanaf **2.6.2** is `chendo24/DuoDeck` publiek en werkt **Instellingen › Updates › Controleren op updates** direct zonder GitHub-token. DuoDeck controleert repository-ID (`1507707308`), eigenaar (`29347681`), stabiele release-tag, exact één `release-assets.githubusercontent.com`-redirect, SHA-256 en de persoonlijke APK-ondertekening (`a68ae2e5…`). Een eigen fijnmazig token blijft optioneel bij HTTP 403/429 (anonieme GitHub-limiet).
