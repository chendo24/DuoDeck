# Bronnen en downloadroute

## Homebrew Plus

Open `duodeck://packs/homebrew-plus` in versie 2.3 of kies **Start → Bronnen → Bron toevoegen → Homebrew Plus**. [Bekijk de acht bronnen, controle en herkomst per titel](HOMEBREW-PLUS.md). De brontypen `openemu` en `chip8` hebben een vaste naam en een ingebouwd adres. Het pakket kan deze adressen niet instellen. De app verstuurt geen sleutel naar deze indexen.

## Een pakket delen met je eigen toestellen

Gebruik [het meegeleverde JSON-bestand](assets/start.json) direct in de app of plaats je eigen kopie op een door jou beheerde HTTPS-server. Een ongewijzigd bestand op een directe URL die eindigt op `.json` werkt als importlink. Geen eigen server nodig voor het ingebouwde startpakket. Er is geen publiek pakket geüpload.

```json
{
  "version": 1,
  "sources": [
    {"type": "homebrew", "name": "Homebrew Hub"},
    {"type": "universal", "name": "Universal-DB"},
    {"type": "inline", "name": "Mijn selectie", "games": [
      {
        "system": "GB",
        "title": "Pocket Dragster",
        "author": "Jaensche",
        "version": "1.1",
        "license": "GPL-3.0-only",
        "art": "speed",
        "link": "https://raw.githubusercontent.com/gbdev/database/master/entries/pocket-dragster/PocketDragster.gb"
      }
    ]}
  ]
}
```

- Een pakket heeft versie 1 en 1–12 bronnen. Er passen maximaal 24 bronnen in de app. Bestaande bronnen worden herkend aan type en endpoint, lokale lijsten aan type en naam. Verwijder een lokale lijst vóór het importeren van een bijgewerkte versie met dezelfde naam.
- Voor een eigen dynamische lijst gebruik je `{"type":"catalog","name":"Mijn games","url":"https://voorbeeld.invalid/games.json"}`. Vervang het voorbeeldadres door je eigen endpoint. Het antwoord is `{"version":1,"games":[…]}`. De inhoud van `games` volgt het voorbeeld hierboven. Zo’n catalogus is ook rechtstreeks te importeren. Een lokaal bestand wordt als lokale lijst bewaard.
- Torznab gebruikt `{"type":"torznab","name":"Mijn index","url":"https://voorbeeld.invalid/torznab/api"}` met een eigen publiek bereikbaar HTTPS-endpoint en losse sleutel. Een expliciete zoekopdracht vraagt `t=search`, `q`, `limit=50` en `apikey` op. Alleen echte magnetverwijzingen in `magneturl`, `link` of `enclosure` worden gebruikt. DuoDeck opent geen torrent-URL’s uit RSS. De index kan zijn eigen API-parameters loggen.
- `title` en `system` zijn verplicht. Optioneel zijn `author`, `description`, `license`, `region`, `language`, `art`, `version`, `size` in bytes en `link`. Zonder link is de titel informatief. Gebruik voor `art` een lokaal motief uit `speed, ruins, water, moon, blocks, orbit, dusk, isle`. De pixelillustraties zijn originele themabeelden en geen screenshots van de spellen.
- Beschikbare systemen zijn `GB, GBC, GBA, NES, SNES, N64, DS, 3DS, MD, PSP, PS1, CHIP-8, Overig`. Een lijst bevat 1–2000 titels. Titel en systeem bepalen de groep. Exact gelijke links worden één keer getoond. Regio en taal verschijnen alleen wanneer de bron ze levert.
- Kies vertrouwde aanbieders. Schema- en veldcontrole bewijzen geen eigendom, auteurschap of veiligheid. Pakketten bevatten uitsluitend gegevens. Onbekende velden, programma’s, scripts, omleidingen bij bronimport en afwijkende versies worden geweigerd. Geen gewone webpagina’s of film-add-ons. Gebruik publieke HTTPS-hostnamen op poort 443, zonder gebruikersinfo, query of fragment voor broneindpunten. Lokale en private IP-adressen zijn niet ondersteund. JSON-import is begrensd op 1 MiB, overige catalogusantwoorden op 6 MiB. Gebruik geen geheimen in JSON of links.

## Catalogi en herkomst

De optionele bronnen zijn [Universal-DB](https://db.universal-team.net/data/full.json) voor DS/3DS en [Homebrew Hub](https://github.com/gbdev/homebrewhub/blob/main/API.md) voor GB, GBC, GBA en NES. Universal-DB wordt lokaal doorzocht. Homebrew Hub krijgt de zoekterm, levert maximaal tien items per pagina en gebruikt voor de bestandskandidaten de [bijbehorende projectrepositories](https://github.com/gbdev/homebrewhub/blob/main/DATABASES.md). De app filtert op spellen en ondersteunde bestanden. Bestandsnamen of paden kunnen veranderen. Mijn TorBox leest op verzoek 100 persoonlijke webdownloads en 100 torrents per pagina. Bij meer laden worden oudere resultaten toegevoegd. Een mislukte bron verhindert het tonen van andere, geslaagde bronnen niet.

De vijf titels uit het startpakket hebben alleen beschrijvingen en verwijzingen. De licentievermeldingen zijn overgenomen uit de titelmetadata. Controleer per release ook de voorwaarden voor muziek en afbeeldingen.

| Titel en project | Systeem | Licentie volgens de bron |
|---|---|---|
| [Pocket Dragster](https://github.com/Jaensche/PocketDragster) | GB | GPL-3.0-only |
| [Annalog](https://github.com/mdsteele/annalog) | NES | GPL-3.0-or-later |
| [Waternet](https://github.com/joyrider3774/waternet) | GBC | MIT |
| [GRIMLIGHT](https://github.com/retroromrunner/grimlight) | GBA | MIT |
| [GBAtris](https://github.com/jtsiomb/gbatris) | GBA | GPL-3.0-or-later |

## Downloadroute

1. Alleen de gekozen bron ontvangt een catalogusvraag. Voor de eigen index gaat de eigen indexsleutel mee. Bronsleutels en de accountcredential staan per functie en exact endpoint gescheiden, versleuteld met AES-GCM met een sleutel uit Android Keystore. Accountinvoer en koppelcode gebruiken een beveiligd venster. Back-up is uitgeschakeld. Brondefinities, favorieten, zoekterm, mapverwijzingen, laatste resultaat en taaknummer zijn lokale appvoorkeuren. Wis een koppeling via de instellingen en trek desgewenst ook de sleutel bij de aanbieder in.
2. [Authenticatie](https://api-docs.torbox.app/docs/authentication) gebruikt de eigen sleutel of `user/auth/device/start` en `user/auth/device/token`, gevolgd door `user/me`. De app gebruikt uitsluitend `https://api.torbox.app/v1/api/` voor het account. Alleen bij `requestdl` gaat de sleutel als `token` in de API-query mee. Er zijn geen ingebouwde inloggegevens, externe downloadapp of lokale BitTorrent-engine.
3. Voor [torrents](https://api-docs.torbox.app/docs/torrents) gaat alleen een gekozen btih-magnet of lokaal torrentbestand van maximaal 4 MiB naar `createtorrent` via multipart. De cachecontrole gebruikt slechts de geselecteerde 40-cijferige hex-hash. Bij base32 is de cache vooraf onbekend. Geen DHT, trackers, peers of magnet-intents op het toestel. Voor [webdownloads](https://api-docs.torbox.app/docs/web-downloads) gaat de gekozen directe bestandslink als formulierveld `link` naar `webdl/createwebdownload`.
4. De [publieke hosterlijst van TorBox](https://api.torbox.app/v1/api/webdl/hosters) noemt afzonderlijke GitHub-releasebestanden en de [wijzigingsgeschiedenis](https://api-docs.torbox.app/docs/changelog) bevestigt ondersteuning van deze hoster. Vanaf 2.3 gaat het gecontroleerde adres `https://github.com/owner/repo/releases/download/tag/bestand` rechtstreeks als opdracht naar die hoster via de TorBox-API. DuoDeck opent de release-URL zelf ook niet meer met HEAD. Een releasepagina, laatste-releasepagina of bronarchief is geen toegestane spelkeuze. Generieke links moeten volgens de [webdownloadregels](https://api-docs.torbox.app/docs/web-downloads) direct naar een bestand wijzen. Bij weigering door TorBox stopt de app.
5. Na `myitem` met juiste taaknummer, gevulde bestandslijst en zowel `download_finished` als `download_present` kiest de gebruiker één bestand met positief bekende grootte. Wachtstatus wordt op de voorgrond ongeveer elke 15 seconden bijgewerkt. Bij een fout of limiet stopt automatisch opnieuw proberen. Een HTTP 429 blokkeert TorBox-aanroepen gedurende `Retry-After` in seconden. Alleen de eindtijd wordt bewaard. Een nieuwe opslagpoging vraagt altijd een nieuw ticket op. Alleen `file_id` met `zip_link=false` en `redirect=false` wordt gebruikt. De app maakt geen gecombineerd ZIP-bestand. Een los opgegeven archief vraagt aparte bevestiging.
6. Het eerste downloadadres en elke volgende omleiding moeten HTTPS gebruiken op een subdomein van `tb-cdn.cx`, `.io`, `.pw`, `.sh`, `.st`, `.to` of `.earth` uit de [officiële domeinenlijst](https://support.torbox.app/en/articles/13181686-accessing-torbox-with-nextdns). Maximaal vier omleidingen. Andere hosts, HTTP, gebruikersinfo of een accounttoken in het adres stoppen de download. Er gaat geen API-header naar het CDN. Bij een nieuwe of onbekende TorBox-host blijft de overdracht geblokkeerd.
7. Alleen lokale Android-opslag en een SD-kaart via de systeemkiezer worden ondersteund. De app controleert naam, bestandstype, signalen voor infectie of ingepakte items, vrije ruimte waar gemeld en exact aantal bytes. Een willekeurig tijdelijk `.part`-bestand wordt na voltooiing hernoemd. Bij afgevangen fouten volgt opruimen. Bij terugkeer na procesbeëindiging verwijdert DuoDeck de eigen geregistreerde tijdelijke bestanden zodra de gekozen map weer toegankelijk is. Een nieuwe poging begint bij nul. Op Android 14+ start alleen het expliciet goedgekeurde bestand een Android-overdracht op de achtergrond. Een onderbroken taak vraagt opnieuw om bevestiging. Er is geen virusscanner, installatie van games, archiefextractie of automatische verzameling van meerdelige discsets.

Geaccepteerde bestandsextensies zijn `gb gbc gba ch8 nes sfc smc z64 n64 v64 nds 3ds 3dsx cia md gen cso pbp chd cue zip 7z iso bin pce sms gg ngp ws wsc a26 rom`. Dit beschrijft de opslagondersteuning. Controleer zelf wat de gekozen emulator kan openen.

Het gebruik is persoonlijk en gebonden aan de [TorBox-ontwikkelaarsvoorwaarden](https://torbox.app/policies/api-developer-terms) en [limieten](https://api-docs.torbox.app/docs/rate-limits). De app doorzoekt uitsluitend de [eigen bibliotheek](https://api-docs.torbox.app/docs/filtering) en indexeert geen TorBox-corpus. Gebruik uitsluitend toegestane bronnen en bestanden.
