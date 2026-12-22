# Onderzoek DuoDeck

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
