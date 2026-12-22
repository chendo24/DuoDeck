# Bronnen en downloadroute

## Homebrew Plus

Open `duodeck://packs/homebrew-plus` vanaf versie 2.3 of kies **Start → Bronnen → Bron toevoegen → Homebrew Plus**. [Bekijk de acht bronnen, controle en herkomst per titel](HOMEBREW-PLUS.md). De brontypen `openemu` en `chip8` hebben een vaste naam en een ingebouwd adres. Het pakket kan deze adressen niet instellen. De app verstuurt geen sleutel naar deze indexen.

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
        "link": "https://raw.githubusercontent.com/gbdev/database/master/entries/pocket-dragster/PocketDragster.gb"
      }
    ]}
  ]
}
```

- Een pakket heeft versie 1 en 1–12 bronnen. Er passen maximaal 24 bronnen in de app. Bestaande bronnen worden herkend aan type en endpoint, lokale lijsten aan type en naam. Verwijder een lokale lijst vóór het importeren van een bijgewerkte versie met dezelfde naam.
- Voor een eigen dynamische lijst gebruik je `{"type":"catalog","name":"Mijn games","url":"https://voorbeeld.invalid/games.json"}`. Vervang het voorbeeldadres door je eigen endpoint. Het antwoord is `{"version":1,"games":[…]}`. De inhoud van `games` volgt het voorbeeld hierboven. Zo’n catalogus is ook rechtstreeks te importeren. Een lokaal bestand wordt als lokale lijst bewaard.
- Torznab gebruikt `{"type":"torznab","name":"Mijn index","url":"https://voorbeeld.invalid/torznab/api"}` met een eigen publiek bereikbaar HTTPS-endpoint en losse sleutel. Een expliciete zoekopdracht vraagt `t=search`, `q`, `limit=50` en `apikey` op. Alleen echte magnetverwijzingen in `magneturl`, `link` of `enclosure` worden gebruikt. DuoDeck opent geen torrent-URL’s uit RSS. De index kan zijn eigen API-parameters loggen.
- `title` en `system` zijn verplicht. Optioneel zijn `author`, `description`, `license`, `region`, `language`, `art`, `version`, `size` in bytes en `link`. Zonder link is de titel informatief. Het oude veld `art` wordt genegeerd. Geef voor bestandsherkenning desgewenst `crc32`, `md5` of `sha1` mee als hexadecimale tekst van respectievelijk 8, 32 of 40 tekens. De grootte en controlesommen moeten bij de opgegeven bestandsnaam horen.
- Gebruik de eerste kolom van [de systemenlijst](assets/platforms.txt), een bekende alias of een eerder aangemaakt eigen systeem. Een lijst bevat 1–2000 titels. Titel en systeem bepalen de groep. Exact gelijke links worden één keer getoond. Regio en taal verschijnen alleen wanneer de bron ze levert.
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

## Afbeeldingen en privacy

De [beeldkoppelingen](assets/media.json) horen bij de vaste bestanden. Voor Universal-DB controleren we het eigen beeldpad of het bijbehorende GitHub-project. Voor Homebrew Hub volgen we de eerste screenshotnaam uit de manifestgegevens van dezelfde inzending. De bronnen en makers behouden hun rechten. Voor makercredits en eventuele afzonderlijke licenties van graphics zie [Homebrew Plus](HOMEBREW-PLUS.md) en voor de vijf starters de koppelingen hierboven. De beelden op de schermopnamen documenteren de app in gebruik. Het zijn geen losse assets voor hergebruik.

De publieke beelden van zichtbare titels komen van raw.githubusercontent.com of db.universal-team.net. De host ziet daarbij het opgevraagde beeldpad en je IP-adres. Er gaan geen sleutels mee. Zelf geïmporteerde JSON kan geen eigen afbeeldingadres instellen. DuoDeck volgt geen omleidingen en accepteert alleen een passende rasterafbeelding van maximaal 3 MiB en 6 miljoen pixels. Het bewaart opnieuw gecodeerde beelden in een lokale cache van circa 56 MiB. Een missende of geweigerde afbeelding laat de teksttegel intact.

ScreenScraper ontvangt uitsluitend op verzoek je eigen toegang en de gekozen zoekvelden. De app bewaart een bevestigde koppeling met titel en beschrijving lokaal. De instellingen voor toegang en de handmatige koppeling zijn afzonderlijk te wissen. GitHub- en ScreenScraper-gegevens worden met Android Keystore versleuteld. De GitHub-updater accepteert alleen de twee vaste releasebestanden van de persoonlijke privérepo. De autorisatieheader gaat uitsluitend naar api.github.com. Voor de APK is bij een 302 alleen het releasebestandspad onder het juiste repository-ID op release-assets.githubusercontent.com toegestaan. Appupdates gebruiken uitsluitend de installer van Android en schrijven nooit in een ROM-map.

## Downloadroute

1. Alleen de gekozen bron ontvangt een catalogusvraag. Voor de eigen index gaat de eigen indexsleutel mee. Bronsleutels en de accountcredential staan per functie en exact endpoint gescheiden, versleuteld met AES-GCM met een sleutel uit Android Keystore. Accountinvoer en koppelcode gebruiken een beveiligd venster. Back-up is uitgeschakeld. Brondefinities, favorieten, zoekterm, mapverwijzingen, laatste resultaat en taaknummer zijn lokale appvoorkeuren. Wis een koppeling via de instellingen en trek desgewenst ook de sleutel bij de aanbieder in.
2. [Authenticatie](https://api-docs.torbox.app/docs/authentication) gebruikt de eigen sleutel of `user/auth/device/start` en `user/auth/device/token`, gevolgd door `user/me`. De app gebruikt `https://api.torbox.app/v1/api/` voor het account. Alleen bij `requestdl` gaat de sleutel als `token` in de API-query mee. Er zijn geen ingebouwde inloggegevens, externe downloadapp of lokale BitTorrent-engine.
3. Voor [torrents](https://api-docs.torbox.app/docs/torrents) gaat alleen een gekozen btih-magnet of lokaal torrentbestand van maximaal 4 MiB naar `createtorrent` via multipart. De cachecontrole gebruikt slechts de geselecteerde 40-cijferige hex-hash. Bij base32 is de cache vooraf onbekend. Geen DHT, trackers, peers of magnet-intents op het toestel. Voor [webdownloads](https://api-docs.torbox.app/docs/web-downloads) gaat de gekozen directe bestandslink als formulierveld `link` naar `webdl/createwebdownload`.
4. De [publieke hosterlijst van TorBox](https://api.torbox.app/v1/api/webdl/hosters) noemt afzonderlijke GitHub-releasebestanden en de [wijzigingsgeschiedenis](https://api-docs.torbox.app/docs/changelog) bevestigt ondersteuning van deze hoster. Vanaf 2.3 gaat het gecontroleerde adres `https://github.com/owner/repo/releases/download/tag/bestand` rechtstreeks als opdracht naar die hoster via de TorBox-API. DuoDeck opent de release-URL zelf ook niet meer met HEAD. Een releasepagina, laatste-releasepagina of bronarchief is geen toegestane spelkeuze. Generieke links moeten volgens de [webdownloadregels](https://api-docs.torbox.app/docs/web-downloads) direct naar een bestand wijzen. Bij weigering door TorBox stopt de app. GitHub Raw bleek in de praktijktest niet ondersteund. Deze vermeldingen blijven zichtbaar als informatie.
5. Na `myitem` met juiste taaknummer, gevulde bestandslijst en zowel `download_finished` als `download_present` kiest de gebruiker één bestand met positief bekende grootte. Wachtstatus wordt op de voorgrond ongeveer elke 15 seconden bijgewerkt. Bij een fout of limiet stopt automatisch opnieuw proberen. Een HTTP 429 blokkeert TorBox-aanroepen gedurende `Retry-After` in seconden. Alleen de eindtijd wordt bewaard. Een nieuwe opslagpoging vraagt altijd een nieuw ticket op. Alleen `file_id` met `zip_link=false` en `redirect=false` wordt gebruikt. De app maakt geen gecombineerd ZIP-bestand. Een los opgegeven archief vraagt aparte bevestiging.
6. Het eerste CDN-adres en elke volgende omleiding moeten HTTPS gebruiken op een subdomein van `tb-cdn.cx`, `.io`, `.pw`, `.sh`, `.st`, `.to` of `.earth` uit de [officiële domeinenlijst](https://support.torbox.app/en/articles/13181686-accessing-torbox-with-nextdns). Maximaal vier omleidingen. Andere hosts, HTTP, gebruikersinfo of een accounttoken in het adres blokkeren dat adres. Er gaat geen API-header naar het CDN. Bij een nieuwe of onbekende TorBox-host blijft de overdracht geblokkeerd.
7. Alleen als het oorspronkelijke antwoord van `requestdl` op een geverifieerde CDN-host de eigen accountsleutel als enige `token`-parameter bevat, vernietigt de app de link en controleert ze de selectie afzonderlijk via `downloads/search`. Bij een omleiding wordt dit nooit geprobeerd. Er moet één exacte match zijn voor type, taak, bestand, naam, pad, gereedstatus en grootte. Onvolledige, ambigue en te lange resultaatlijsten worden geweigerd. De app opent geen mappenlijst via WebDAV.
8. Voor die match gebruikt DuoDeck [TorBox WebDAV](https://support.torbox.app/en/articles/14662867-torbox-webdav) met Basic-authenticatie in de HTTPS-header, de vaste gebruikersnaam `torbox` en de eigen API-sleutel. Dit gebeurt uitsluitend op `https://webdav.torbox.app`. Geen omleidingen of andere poorten, geen sleutel naar een CDN. Een 404 mag één keer de TorBox-mapcache verversen via `/refresh`. Een 303 naar `/` bij die actie wordt alleen als ontvangstbevestiging behandeld. De app bezoekt de bestemming nooit en herhaalt alleen het oorspronkelijke bestandsverzoek. De respons moet HTTP 200, een veilig type en exact de bekende grootte hebben. Bij een mislukte match, aangepaste mapstructuur, onbereikbare server of verouderde cache stopt de app. Probeer na ongeveer 15 minuten via **Downloads** opnieuw op te slaan.
9. Alleen lokale Android-opslag en een SD-kaart via de systeemkiezer worden ondersteund. De app controleert naam, bestandstype, signalen voor infectie of ingepakte items, vrije ruimte waar gemeld en exact aantal bytes. Een willekeurig tijdelijk `.part`-bestand wordt na voltooiing hernoemd. Bij afgevangen fouten volgt opruimen. Bij terugkeer na procesbeëindiging verwijdert DuoDeck de eigen geregistreerde tijdelijke bestanden zodra de gekozen map weer toegankelijk is. Een nieuwe poging begint bij nul. Op Android 14+ start alleen het expliciet goedgekeurde bestand een Android-overdracht op de achtergrond. Een onderbroken taak vraagt opnieuw om bevestiging. Er is geen virusscanner, installatie van games of automatische verzameling van meerdelige discsets.

De vierde kolom van [platforms.txt](assets/platforms.txt) bevat de formaten per systeem. ZIP en 7z zijn archiefopties. Een CUE wordt alleen geaccepteerd met bijbehorende tracks in een ZIP. Losse GDI-bestanden zijn uitgesloten. Dit beschrijft de opslagondersteuning. Controleer zelf wat de gekozen emulator kan openen.

Het gebruik is persoonlijk en gebonden aan de [TorBox-ontwikkelaarsvoorwaarden](https://torbox.app/policies/api-developer-terms) en [limieten](https://api-docs.torbox.app/docs/rate-limits). De app doorzoekt uitsluitend de [eigen bibliotheek](https://api-docs.torbox.app/docs/filtering) en indexeert geen TorBox-corpus. Gebruik uitsluitend toegestane bronnen en bestanden.
