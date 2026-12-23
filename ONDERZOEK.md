# Onderzoek DuoDeck

## Versie 2.5

### Plaats in de winkel

De gevraagde indeling van [ES-DE Directories](https://github.com/retrogamecorps/ES-DE-Directories/tree/main/ROMs) is vastgelegd op [de gecontroleerde revisie](https://github.com/retrogamecorps/ES-DE-Directories/tree/956e8d9eadbf787a16942fcc7edff0c30d075918/ROMs). Het project bevat 183 submappen met systeeminformatie. Die omvatten ook varianten, andere bestandsformaten en systemen waarvoor DuoDeck geen gelijkwaardige opslagfunctie heeft. Alle namen in het zevende veld van [platforms.txt](assets/platforms.txt) zijn hiermee vergeleken. Het eerste pad is de standaard. Een bestaande gelijkwaardige map wordt hergebruikt. Daarmee krijgt bijvoorbeeld de zoeknaam DS de map `nds`. Er is geen reden om de spelidentiteit of de Android-toestemming te wijzigen. Het [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files) verzorgt blijvende maptoegang. Geen algemene opslagtoegang.

Op de Pocket Duo geeft één vaste bediening onderaan rust. Het bovenste scherm laat de selectie en toelichting zien. De gemarkeerde onderliggende regel blijft bij teruggaan bewaard. Een nieuwe lijst krijgt geen vensteranimatie en er loopt geen doorlopende animatie bij selecteren. Android houdt de eigenaar van het invoerveld en het dialoogvenster op het primaire display. Bij schermverlies blijft dat venster bestaan.

### Welke zoekvraag hoort waar?

De [Libretro-database](https://github.com/libretro/libretro-database) bevat systeemlijsten voor iedere ondersteunde uitgave. De upstream-bestanden zijn naam- en hashinformatie. Het bijbehorende [voorbeeld voor DS-hoezen](https://github.com/libretro-thumbnails/Nintendo_-_Nintendo_DS) gebruikt de naam van de betreffende uitgave. Elke lijst wordt pas geladen bij openen van het systeem. Spelinhoud komt er niet uit. De [ScreenScraper API](https://www.screenscraper.fr/webapi2.php) kan met eigen toegang de selectie verfijnen. Een automatische match vereist het juiste systeem met bekende bestandidentificatie of één exacte naamtreffer zonder tegenstrijdige gegevens.

Voor nieuwe echte kandidaatbestanden is gekozen voor door de makers vrijgegeven uitgaven. [Cheman van Mojon Twins](https://www.mojontwins.com/juegos_mojonos/cheman/) en [het NES-item bij Internet Archive](https://archive.org/details/NES-Cheman) zijn voorbeelden. De [metadata-API](https://archive.org/developers/md-read.html) maakt een controle per uitgave mogelijk zonder een ROM-bestand op te vragen. De bijgeleverde vaste lijst begrenst de resultaten van een live auteurszoekopdracht. Ook de [Libretro-NES-webmap](https://buildbot.libretro.com/assets/cores/Nintendo%20-%20Nintendo%20Entertainment%20System/) is getest door uitsluitend de HTML en linknamen te lezen.

De [Newznab-specificatie](https://torznab.github.io/spec-1.3-draft/external/newznab/api.html), [Prowlarr-zoekdocumentatie](https://wiki.servarr.com/en/prowlarr/search) en [Prowlarr OpenAPI](https://github.com/Prowlarr/Prowlarr/blob/develop/src/Prowlarr.Api.V1/openapi.json) onderscheiden het zoekresultaat van de bijbehorende beschrijving. De app laat de indexer zoekwerk doen. Een descriptor blijft gebonden aan de gekozen indexer. Bij dubbelzinnige categorie of editie vraagt DuoDeck om een gebruikerskeuze.

### Abonnement en bestand

Volgens [TorBox user/me](https://api-docs.torbox.app/operations/get_user_data) is 2 het Pro-abonnement en is 3 Standard. Een vergelijking als “2 of hoger” zou de verkeerde opties vrijgeven. De app controleert actuele geldigheid. [De Usenet-API](https://api-docs.torbox.app/docs/usenet) en [createusenetdownload](https://api-docs.torbox.app/operations/create_usenet_download) beschrijven de NZB-upload, accountvoorwaarden en serververwerking. Voor ZIP bewaren blijft reparatie ingeschakeld. Een nieuw ticket voor een los bestand wordt pas na gereedmelding aangevraagd. De [TorBox-hosters](https://api.torbox.app/v1/api/webdl/hosters) vermeldden Archive.org als actief voor publiek bereikbare bestanden. Alleen een geslaagde taak en een gecontroleerde overdracht kunnen de daadwerkelijke beschikbaarheid bevestigen.

## Versie 2.4.1

In de praktijktest bevatten zowel een gewone als een batchlink van TorBox de volledige accountsleutel in de query. De [API-documentatie](https://api-docs.torbox.app/docs/authentication) adviseert dergelijke links even vertrouwelijk te behandelen als de sleutel. Daarom blijft de CDN-blokkade actief. De [officiële WebDAV-handleiding](https://support.torbox.app/en/articles/14662867-torbox-webdav) beschrijft toegang met de API-sleutel en een cache van 15 minuten. We hebben een leesverzoek voor precies één geverifieerd bestand beproefd. Voor het verversen werkte `/refresh` met antwoord 303 naar de hoofdmap, die de app nooit volgt. De variant met een afsluitende slash gaf in deze proef HTTP 404. [Details van de controle](BRONNEN.md).

[Homebrew Hub](https://github.com/gbdev/homebrewhub/blob/main/API.md) geeft soms een speelbaar bestand in `files/` op. De app herkent dit specifieke pad vanaf deze versie. GitHub Raw werd door TorBox geweigerd. De [officiële GitHub-integratie](https://api-docs.torbox.app/docs/changelog) werkte wel voor afzonderlijke makerreleases.

## Versie 2.4

- [Nintendo 3DS HOME Menu, blz. 24–25](https://www.nintendo.com/eu/media/downloads/support_1/new_nintendo_3ds/NewNintendo3DS_NewNintendo3DSXL_OperationsManual_UKV.pdf#page=13) en [Cocoon 3](https://cocoon-shell.com/news/cocoon-3/) laten zien hoe een softwarekeuze op het aanraakscherm samengaat met informatie op het andere scherm. DuoDeck plaatst de informatie en de bestemming boven, de tegels en bediening onder. Bij één scherm komt het bedieningsvenster terug met dezelfde selectie.
- De [systemenindex van ROMsFun](https://romsfun.com/roms/) leverde 64 platformrubrieken als navigatiereferentie. Ook de [aanvullende index](https://romsfun.me/roms) is meegenomen. De winkel importeert geen catalogus, hoesjes of bestanden van deze websites. In [platforms.txt](assets/platforms.txt) staan achtereenvolgens code, naam, [ScreenScraper-systeemnummer](https://www.screenscraper.fr/webapi2.php), extensies, referentienaam en aliassen. Nul betekent geen gecontroleerde koppeling. `!arcade` geeft aan dat ZIP standaard intact blijft.
- De [ScreenScraper API v2](https://www.screenscraper.fr/webapi2.php) beschrijft ontwikkelaarstoegang, gebruiksvoorwaarden, quota en de parameters voor naam- en ROM-identificatie. De app gebruikt één aanvraag tegelijk op uitdrukkelijk verzoek. Afbeeldingen worden opnieuw opgevraagd met gecontroleerde media- en spelidentificatoren op dezelfde API. De ontvangen URL kan inloggegevens bevatten en blijft ongebruikt.
- [Universal-DB](https://github.com/Universal-Team/db), [Homebrew Hub](https://github.com/gbdev/homebrewhub/blob/main/API.md), [OpenEmu](https://github.com/OpenEmu/OpenEmu-Update/blob/master/games.xml) en [CHIP-8 Archive](https://github.com/JohnEarnest/chip8Archive/blob/master/programs.json) beschrijven eigen beelden per titel. De beeldkeuze in [media.json](assets/media.json) verwijst naar exact dezelfde release, invoer of hetzelfde makerproject. Het raster haalt kleine rasterbeelden op wanneer ze in beeld komen. Geen avatars of automatisch gevonden illustraties.
- [Android document trees](https://developer.android.com/training/data-storage/shared/documents-files) en [ZIP path traversal](https://developer.android.com/privacy-and-security/risks/zip-path-traversal) onderbouwen de lokale systeemkiezer, blijvende toegang en veilige naamcontrole. Alle schrijfacties starten in een gecontroleerde map. Bij een onderbreking is het oorspronkelijke bestand in de ROM-map nooit het doel van een overschrijving.
- [GitHub-releasebestanden](https://docs.github.com/en/rest/releases/assets) kunnen via een 200 of 302 binnenkomen. De privérelease 2.3 gaf voor de checksum een 302 naar release-assets.githubusercontent.com onder het verwachte repository-ID. [Fijnmazige tokens](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/managing-your-personal-access-tokens) bieden aparte leestoegang. [PackageInstaller](https://developer.android.com/reference/android/content/pm/PackageInstaller.Session) laat Android de update bevestigen en verifiëren. De gebruiker moet DuoDeck eerst toestemming geven voor deze vorm van installatie.

## Versie 2.3

De [bronnen en controle van Homebrew Plus](HOMEBREW-PLUS.md) beschrijven de actuele indexen, persoonlijke koppeling, licenties, GitHub- en TorBox-controles en het verschil tussen de geteste versies.

## Versie 2.2 · keuzes voor dagelijks gebruik

Geraadpleegd op 22 december 2026. De koppelingen hieronder zijn de gebruikte referenties.

## Zoeken als de verbinding wegvalt

[Android Developers over offline gegevens](https://developer.android.com/topic/architecture/data-layer/offline-first) adviseert lokaal beschikbare gegevens direct te tonen en de netwerkversie afzonderlijk bij te werken. In 2.1 verdween de lijst bij verversen. Na een koude start in vliegtuigstand bleven alleen de vijf ingebouwde spellen over.

DuoDeck bewaart nu per actieve openbare bron een begrensde, atomisch geschreven momentopname in de privémap van de app. De kopie bevat alleen opgeschoonde titelgegevens van Universal-DB en de geladen bladerpagina’s van Homebrew Hub. Een online zoekopdracht vervangt die bladerlijst niet. Eigen inline catalogi blijven lokaal zoals voorheen. Torznab, Mijn TorBox en aangepaste externe catalogi krijgen geen extra schijfkopie. Links, magnets, tickets, accountgegevens en volledige netwerkantwoorden ontbreken in de momentopname. Offline resultaten zijn informatief. Eerst verversen om een actuele bestandskandidaat te krijgen.

De proef in de emulator liet zien dat drie titels een schuine streep in de naam hebben. De controle voor links sloeg daardoor aanvankelijk ook gewone titels over. De titelcontrole is aangepast. De bestandsnaamcontrole blijft apart.

## Weergave

[Retroid](https://www.goretroid.com/products/retroid-pocket-duo-handheld) beschrijft twee AMOLED-schermen. [Cocoon 3](https://cocoon-shell.com/news/cocoon-3/) toont een lichte en donkere weergave van dezelfde tegelindeling. [Android Developers](https://developer.android.com/develop/ui/views/theming/darktheme) beschrijft nachtmodus en wijzigingen van de systeemconfiguratie. Licht blijft de standaard. Een eigen palet geeft de panelen, tekst, focus en aanraakbediening hun nachtkleuren. De illustraties worden ongewijzigd getekend.

## Ophalen en opslaan

- [TorBox SDK’s](https://api-docs.torbox.app/docs/sdks), [één torrent](https://api-docs.torbox.app/operations/get_torrent) en [één webdownload](https://api-docs.torbox.app/operations/get_web_download) beschrijven `myitem` voor de actuele taak. DuoDeck controleert het ID en wacht tot `download_finished` en `download_present` beide waar zijn en er een bestandslijst is. De [praktijkmelding over vertraagde aanwezigheid](https://github.com/calibrain/shelfmark/issues/1403) is meegenomen als testgeval.
- [Webdownload aanmaken](https://api-docs.torbox.app/operations/create_web_download), [downloadlinks](https://api-docs.torbox.app/docs/torrents) en [webdownloads](https://api-docs.torbox.app/docs/web-downloads) maken onderscheid tussen de opdracht en het tijdelijke bestandsticket. De gekozen map wordt vooraf gecontroleerd. De app vraagt voor elke opslagpoging een nieuw ticket voor één bestand en controleert iedere CDN-bestemming. Bij fouten volgt geen alternatieve route.
- [API-limieten](https://api-docs.torbox.app/docs/rate-limits) beschrijven `Retry-After` in seconden. Op HTTP 429 wacht DuoDeck minstens die termijn, standaard 60 seconden als de waarde ontbreekt. De blokkering is lokaal voor het hele account. Een nieuwe poging dient de opdracht nooit automatisch opnieuw in.
- [Android UIDT](https://developer.android.com/develop/background-work/background-tasks/uidt) is bedoeld voor expliciet gestarte langere overdrachten. Vanaf Android 14 plant de app alleen het bevestigde bestand als gebruikertaak. Het systeem kan het proces beëindigen zonder `onStopJob`. Daarom noteert DuoDeck de unieke tijdelijke naam vóór aanmaak, verifieert de lengte en hernoemt pas na sluiten. Bij de volgende start ruimt de app alleen de eigen geregistreerde tijdelijke bestanden op voor zover de map bereikbaar is.
- [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files) geeft toegang tot de gekozen map. Bij ontbrekende SD-kaart of ingetrokken rechten kan de app geen aanwezigheid garanderen. Alleen gecontroleerde, nog leesbare bestanden met de geregistreerde naam en grootte krijgen een vinkje. Dit is geen inhoudscontrole of bewijs van een licentie.

## Privé installeren

[GitHub Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases) zijn toegankelijk voor lezers van de repository. Voor 2.2 zijn de APK en SHA-256 toegevoegd. Bij 2.3 staat ook het JSON-pakket. GitHub maakt zelf bronarchieven bij de tag. De persoonlijke ondertekeningssleutel blijft buiten de repository en de release.
