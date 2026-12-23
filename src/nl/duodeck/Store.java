package nl.duodeck;

import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import android.app.AlertDialog;
import android.widget.BaseAdapter;
import java.util.*;
import org.json.*;

/** One detail page from choosing a title through saving it. Provider actions stay in Settings. */
final class Store {
    final Main m;
    final Group group;
    final List<Game> offers = new ArrayList<>();
    final List<String> labels = new ArrayList<>();
    final List<Runnable> actions = new ArrayList<>();
    final Set<String> seen = new HashSet<>();
    final List<String> missed = new ArrayList<>();
    final Game base;
    Game selected, edition, cacheHit;
    AlertDialog dialog;
    int pending, request, alternatives = -1;
    boolean tried, chosen, blueLoading;
    String issue = "", cache = "";
    Store(Main m, Group group) {
        this.m = m;
        this.group = group;
        base = edition = group.first();
        for (Game g : group.choices)
            if (g.available() && !g.unsupported())
                add(g);
        if (!offers.isEmpty()) {
            selected = offers.get(0);
            edition = selected;
            chosen = true;
        }
    }
    boolean visible() {
        return Main.live == m && m.current == dialog && dialog != null && dialog.isShowing();
    }
    boolean assigned() {
        return m.job != null && m.job.key.equals(base.key());
    }
    boolean hasSources() {
        return m.libraryEnabled() || m.links.count(false) + m.links.count(true) + BlueRoms.enabled(m) > 0;
    }
    boolean platformBlocked() {
        return !Systems.UNKNOWN.equals(base.system) && !m.platformVisible(base.system);
    }
    boolean unsupportedBlue() {
        return selected != null && selected.blue != null && !BlueRoms.playable(base.system);
    }
    boolean saved() {
        return m.local.contains(base.key());
    }
    static String normalize(String title) {
        String folded = java.text.Normalizer.normalize(title.toLowerCase(Locale.ROOT),
                                       java.text.Normalizer.Form.NFD)
                                .replaceAll("\\p{M}+", "");
        return PUNCT.matcher(folded).replaceAll("");
    }
    static String stem(String name) {
        return Files.supported(name) ? name.substring(0, name.lastIndexOf('.')) : name;
    }
    static boolean sameName(Game base, Game result) {
        String target = normalize(base.title);
        String filename = result.file.isEmpty() ? result.title : result.file;
        String cleaned = stem(filename).replace('.', ' ').replace('_', ' ').trim();
        if (target.isEmpty())
            return false;
        if (target.equals(normalize(Guide.title(cleaned))))
            return true;
        String simpler =
                cleaned.replaceFirst("(?i)[ -]+(?:USA|EUR|Europe|Japan|World|PAL|NTSC|USA EU|EU|JPN)$", "");
        for (String token :
                new String[] {base.system, Systems.folder(base.system), Systems.label(base.system)}) {
            String name =
                    simpler.replaceFirst("(?i)(?:^|[ -]+)" + java.util.regex.Pattern.quote(token) + "$", "");
            if (normalize(Guide.title(name)).equals(target))
                return true;
        }
        return false;
    }
    Game identified(Game result) {
        if (group.choices.contains(result))
            return result;
        String file = result.file.isEmpty() ? result.title : result.file;
        String name = stem(file);
        for (Game g : group.choices)
            if (g.guide
                    && (!g.file.isEmpty() && g.file.equalsIgnoreCase(file)
                            || g.edition.equalsIgnoreCase(name)))
                return g;
        return null;
    }
    boolean exact(Game result) {
        if (group.choices.contains(result))
            return true;
        if (!base.system.equals(result.system))
            return false;
        if (!result.file.isEmpty() && !Systems.fits(base.system, result.file))
            return false;
        return sameName(base, result);
    }
    boolean automatic(Game result) {
        if (!exact(result))
            return false;
        // A console category confirms the system, not a particular release. Ask when a region
        // or revision would have to be guessed, including generic .zip or scene names.
        return !base.guide
                || identified(result) != null && (!explicitEdition || identified(result) == edition);
    }
    boolean explicitEdition;
    void add(Game g) {
        String id = g.blue != null ? "blue:" + g.blue.identity
                : g.ref != null ? g.ref.path() + g.ref.id + "/" + g.file
                : g.indexer != null
                ? g.indexer.sourceId + "/" + (g.indexer.guid == null ? g.indexer.link : g.indexer.guid)
                : g.link;
        if (!id.isEmpty() && seen.add(id))
            offers.add(g);
    }
    boolean userSearched;
    void result(List<Game> hits, String failed, int gen) {
        if (m.store != this || gen != request || Main.live != m)
            return;
        if (failed != null)
            missed.add(failed);
        int before = offers.size();
        for (Game g : hits)
            if (g.available() && !g.unsupported()
                    && (g.system.equals(base.system) || g.system.equals(Systems.UNKNOWN))
                    && sameName(base, g))
                add(g);
        if (--pending == 0) {
            if (!chosen && offers.size() == 1 && automatic(offers.get(0)))
                select(offers.get(0));
            if (!chosen && offers.size() > 1)
                offers.sort(Comparator.comparingInt(g
                        -> g.ref != null                              ? 0
                                : g.indexer != null && g.indexer.news ? 2
                                                                      : 1));
            boolean notifyUser = userSearched;
            userSearched = false;
            refresh();
            if (notifyUser) {
                if (offers.size() > before && offers.size() > 1 && visible())
                    versions();
                else if (offers.size() > before)
                    m.toast("Nieuwe uitgave gevonden!");
                else
                    m.toast("Geen andere uitgave gevonden in je actieve bronnen.");
            }
        }
    }
    void select(Game offer) {
        selected = offer;
        chosen = true;
        cache = "";
        cacheHit = null;
        issue = "";
        Game known = identified(offer);
        if (known != null)
            edition = known;
        else if (offer.blue != null) {
            edition = offer;
        } else {
            // Avoid attributing a reference hash or region to a different file.
            edition = new Game(base.title, base.system, provider(offer));
            edition.file = offer.file;
            edition.bytes = offer.bytes;
            edition.guide = base.guide;
            edition.description = "Controleer de bestandsnaam. Deze uitgave is niet bevestigd.";
        }
        if (visible()) {
            m.currentGame = edition;
            Scraper.auto(m, edition);
        }
        loadBlueDetails();
        availability();
    }
    static Group singleGroup(Game g) {
        Group grp = new Group();
        grp.choices.add(g);
        return grp;
    }
    void loadBlueDetails() {
        Game target = edition;
        if (target == null || target.blue == null || target.offline || target.blue.details != null)
            return;
        BlueRoms.Offer offer = target.blue;
        blueLoading = true;
        m.async(() -> {
            BlueRoms.Details details = null;
            try {
                details = BlueRoms.details(m.net, offer);
            } catch (Exception ignored) {
                // Public metadata enrichment is optional and never blocks browsing or downloading.
            }
            BlueRoms.Details loaded = details;
            m.ui.post(() -> {
                if (Main.live != m || m.store != this || edition != target)
                    return;
                blueLoading = false;
                if (loaded != null) {
                    BlueRoms.applyDetails(target, loaded);
                    if (target.available()) {
                        add(target);
                        if (!chosen) {
                            selected = target;
                            chosen = true;
                        }
                    }
                    // Preload first 3 screenshots for Duo top-screen Showcase & StoreDetail
                    for (int i = 0; i < Math.min(3, loaded.screenshots.size()); i++)
                        Media.loadUrl(m, loaded.screenshots.get(i), () -> Media.redraw(m));
                }
                if (visible() && m.currentGame == target) {
                    android.view.View v = m.current.getWindow().getDecorView().findViewWithTag("summary");
                    if (v instanceof android.widget.TextView && !target.description.isEmpty()) {
                        ((android.widget.TextView) v).setText(target.description);
                        v.setVisibility(android.view.View.VISIBLE);
                    }
                    SoloPage page = SoloPage.get(dialog);
                    if (page != null && page.summary != null)
                        page.summary.update();
                    if (page != null && page.detail != null)
                        page.detail.bind();
                    refresh();
                    Media.redraw(m);
                }
            });
        });
    }
    void query() {
        if (pending > 0 || !hasSources() || platformBlocked())
            return;
        tried = true;
        missed.clear();
        int gen = ++request;
        String term = base.title;
        for (Source source : new ArrayList<>(m.sources)) {
            if (!source.searchable() || !m.enabled(source) || source.indexer() && !m.vault.has(source.id))
                continue;
            if (BlueRoms.is(source) && !BlueRoms.playable(base.system))
                continue;
            pending++;
            m.async(() -> {
                try {
                    List<Game> hits = m.fetch(source, term, base.system);
                    m.ui.post(()
                                      -> result(m.sources.contains(source) && m.enabled(source)
                                                      ? hits
                                                      : Collections.emptyList(),
                                              null, gen));
                } catch (Exception e) {
                    m.ui.post(() -> result(Collections.emptyList(), source.name, gen));
                }
            });
        }
        if (m.libraryEnabled()) {
            int auth = m.authGeneration;
            pending++;
            m.async(() -> {
                try {
                    List<Game> hits = new ArrayList<>();
                    JSONArray tasks = m.accountBox().matches(term);
                    for (int i = 0; i < tasks.length(); i++) {
                        JSONObject j = tasks.getJSONObject(i);
                        String kind = j.optString("download_type");
                        if (kind.equals("torrent") || kind.equals("webdl")
                                || kind.equals("usenet") && m.links.pro())
                            hits.addAll(Catalog.library(
                                    new JSONArray().put(j), kind.equals("webdl"), kind.equals("usenet")));
                    }
                    m.ui.post(()
                                      -> result(m.libraryEnabled() && auth == m.authGeneration
                                                      ? hits
                                                      : Collections.emptyList(),
                                              null, gen));
                } catch (Exception e) {
                    m.ui.post(() -> result(Collections.emptyList(), "Bibliotheek", gen));
                }
            });
        }
        refresh();
    }
    void availability() {
        if (selected == null || !selected.link.startsWith("magnet:") || !m.vault.has(Vault.ACCOUNT))
            return;
        Game current = selected;
        m.async(() -> {
            try {
                Boolean hit = m.accountBox().cached(current.link);
                m.ui.post(() -> {
                    if (current == selected && hit != null && !assigned()) {
                        cacheHit = hit ? current : null;
                        cache = hit ? "Direct beschikbaar" : "Eerst ophalen";
                        refresh();
                    }
                });
            } catch (Exception ignored) {
            }
        });
    }
    boolean nothingFound() {
        return tried && pending == 0 && offers.isEmpty() && missed.isEmpty() && !base.offline;
    }
    String connectHint() {
        if (m.links.pro() && m.links.count(true) == 0)
            return "Je kunt een zoekbron voor nieuwsgroepen toevoegen.";
        return "Kies een zoekbron bij Integraties.";
    }
    String receipt = "", savedFolder = "Op apparaat", savedFile = "";
    void readReceipt() {
        String record = m.prefs.getString("local:" + base.key(), "");
        if (record.equals(receipt))
            return;
        receipt = record;
        savedFolder = "Op apparaat";
        savedFile = "";
        try {
            JSONArray rows = new JSONArray(record);
            boolean group = rows.optJSONArray(0) != null;
            JSONArray item = group ? rows.getJSONArray(0) : rows;
            android.net.Uri uri = android.net.Uri.parse(item.getString(0));
            Files.directory(uri);
            String path = Files.parentId(uri);
            String name = item.getString(2);
            if (path.endsWith("/" + name)) {
                savedFolder = Systems.location(path.substring(0, path.length() - name.length() - 1));
                savedFile = group ? rows.length() + " bestanden" : name + Main.size(item.getLong(1));
            }
        } catch (Exception ignored) {
            // A missing receipt never implies that the current folder contains a previous download.
        }
    }
    String destination() {
        if (saved()) {
            readReceipt();
            return savedFolder;
        }
        String system = assigned() ? m.job.system : base.system;
        String where;
        if (!m.vault.has(Vault.ACCOUNT))
            where = "Eenmalig inloggen in DuoDeck · alles gaat automatisch";
        else if (system.equals(Systems.UNKNOWN))
            where = "Kies bij Download het juiste systeem";
        else if (!m.prefs.contains("map." + system) && !m.prefs.contains("map." + Systems.ROOT))
            where = "Kies eenmalig je ROM-hoofdmap";
        else
            where = Systems.path(m.prefs, system);
        if (!cache.isEmpty() && !assigned() && m.vault.has(Vault.ACCOUNT))
            where = cache + "   ·   " + where;
        if (selected != null && !system.equals(Systems.UNKNOWN) && Systems.ext(selected.file).equals("zip"))
            where += Systems.keep(m.prefs, system) ? "\nZIP bewaren" : "\nZIP uitpakken en opruimen";
        return where;
    }
    String button() {
        if (assigned())
            return m.job.retry ? "Bekijk download" : m.job.status;
        if (saved())
            return "Opgeslagen";
        if (m.job != null)
            return "Lopende download";
        if (platformBlocked())
            return "Platform verborgen";
        if (unsupportedBlue())
            return "Alleen info";
        if (selected != null)
            return !issue.isEmpty() ? "Probeer opnieuw"
                    : !m.vault.has(Vault.ACCOUNT) ? "Inloggen & Download"
                    : "Download";
        if (blueLoading)
            return "Spelgegevens laden…";
        if (pending > 0)
            return "Bestanden zoeken…";
        if (!offers.isEmpty())
            return "Kies bestand   ·   " + offers.size();
        if (base.offline)
            return "Lijst verversen";
        if (nothingFound())
            return "Zoekbron toevoegen";
        if (hasSources())
            return tried ? "Opnieuw zoeken" : "Bestanden zoeken";
        return "Zoekbron koppelen";
    }
    static String provider(Game g) {
        return g.ref != null ? "Mijn bibliotheek" : g.source;
    }
    String message() {
        if (assigned())
            return m.job.retry ? m.job.status : "Bekijk je download of stop de overdracht.";
        if (saved())
            return destination() + "\n" + fileLine();
        if (m.job != null)
            return "Bekijk de huidige taak. Je kunt één spel tegelijk opslaan.";
        if (platformBlocked())
            return m.platformReason(base.system) + " Tik om Zichtbare platformen te openen.";
        if (unsupportedBlue())
            return "Nog geen ondersteund opslagformaat voor " + Systems.label(base.system) + ".";
        if (!issue.isEmpty())
            return issue;
        if (selected != null) {
            String file = selected.file;
            String detail = file.isEmpty()
                    ? provider(selected) + Main.size(selected.bytes)
                    : provider(selected) + "   ·   " + file + Main.size(selected.bytes);
            return detail + "\n" + destination();
        }
        if (blueLoading)
            return "Gegevens en downloadlink worden opgehaald van BlueRoms…";
        if (pending > 0)
            return "Je eigen gekoppelde bronnen worden gecontroleerd.";
        if (!offers.isEmpty())
            return "Controleer de uitgave voordat je downloadt.";
        if (base.offline)
            return "Alleen informatie uit je offline lijst.";
        if (!missed.isEmpty())
            return "Niet bereikbaar   ·   " + String.join(", ", missed);
        if (nothingFound())
            return "Geen passend bestand. " + connectHint();
        if (base.unsupported())
            return "Deze host wordt niet ondersteund. Gebruik een andere bron.";
        if (hasSources())
            return "Zoek op spel en systeem in je bronnen.";
        return "Alleen spelinformatie. " + connectHint();
    }
    String fileLine() {
        if (saved()) {
            readReceipt();
            return savedFile;
        }
        if (selected == null)
            return edition.guide ? "" : edition.file + Main.size(edition.bytes);
        return (selected.file.isEmpty() ? selected.title : selected.file) + Main.size(selected.bytes);
    }
    String otherLabel() {
        if (pending > 0)
            return "Andere bestanden zoeken…\nJe gekoppelde bronnen worden gecontroleerd.";
        if (offers.size() > 1)
            return "Andere uitgave   ·   " + offers.size() + "\nBekijk de verschillende bestanden.";
        return "Andere bestanden zoeken\n"
                + (!tried                          ? "Doorzoek je gekoppelde bronnen."
                                : missed.isEmpty() ? "Controleer opnieuw op andere uitgaven."
                                                   : "Niet bereikbaar   ·   " + String.join(", ", missed));
    }
    void alternatives() {
        if (offers.size() > 1)
            versions();
        else {
            userSearched = true;
            m.toast("Zoeken in actieve bronnen…");
            query();
            show();
        }
    }
    void sourcesSheet() {
        if (offers.size() > 1) {
            versions();
            return;
        }
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        if (selected != null) {
            opts.add("Actieve bron   ·   " + provider(selected) + "\n"
                    + (fileLine().isEmpty() ? "Klaar voor download via TorBox." : fileLine()));
            acts.add(() -> m.confirm("Actieve uitgave",
                    base.title + "\nBron: " + provider(selected)
                            + (fileLine().isEmpty() ? "" : "\nBestand: " + fileLine())
                            + "\n\nAlle bestanden worden veilig opgehaald via TorBox.",
                    "Sluiten", () -> {}));
        }
        if (hasSources()) {
            opts.add("Andere uitgaven zoeken\nDoorzoek BlueRoms en je gekoppelde indexers op alternatieve versies.");
            acts.add(this::alternatives);
        }
        opts.add("Bronnen beheren & toevoegen\nBekijk BlueRoms of voeg Torznab, Prowlarr of Newznab toe.");
        acts.add(m::sourcesMenu);
        if (!Systems.UNKNOWN.equals(base.system) && Systems.hasFolder(base.system)) {
            opts.add("Eigen magnet of link gebruiken\nDownload dit spel via je eigen magnet-, torrent- of HTTPS-link.");
            acts.add(() -> m.manual(base.system));
        }
        m.page("Bronnen voor dit spel", opts, Collections.emptySet(),
                i -> acts.get(i).run(), this::sourcesSheet);
    }
    void refresh() {
        if (!visible())
            return;
        String state = button() + "\n" + message();
        String other = otherLabel();
        if (state.equals(labels.get(0)) && (alternatives == -1 || other.equals(labels.get(alternatives))))
            return;
        labels.set(0, state);
        if (alternatives >= 0)
            labels.set(alternatives, other);
        BaseAdapter base = SoloPage.unwrap(dialog.getListView());
        if (base != null)
            base.notifyDataSetChanged();
        SoloPage page = SoloPage.get(dialog);
        if (page != null && page.detail != null)
            page.detail.bind();
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).focus();
        Media.redraw(m);
    }
    void action(String label, Runnable run) {
        labels.add(label);
        actions.add(run);
    }
    void open() {
        m.store = this;
        loadBlueDetails();
        if (selected == null && !saved() && !platformBlocked() && m.links.auto())
            query();
        availability();
        show();
    }
    void show() {
        m.store = this;
        labels.clear();
        actions.clear();
        action(button() + "\n" + message(), this::primary);
        alternatives = -1;
        boolean pureTouchStore = !m.dual() && !m.controls.pad;
        if (chosen && !platformBlocked() && (offers.size() > 1 || !pureTouchStore && hasSources() && !saved())) {
            alternatives = labels.size();
            action(otherLabel(), this::alternatives);
        }
        if (!pureTouchStore) {
            action((m.stars.contains(base.key()) ? "In favorieten" : "Bewaar als favoriet")
                            + "\nSnelle toegang via het hartje.",
                    () -> {
                        m.favorite(base);
                        show();
                    });
            action("Bestand, map & opties\n" + Systems.path(m.prefs, base.system) + " · ZIP · ScreenScraper", this::info);
        }
        dialog = m.choices(Scene.displayTitle(edition), edition, labels, Collections.emptySet(),
                i -> actions.get(i).run(), this::show);
        Scraper.auto(m, edition);
    }
    void versions() {
        List<Game> list = new ArrayList<>(offers);
        List<String> labels = new ArrayList<>();
        for (Game g : list) {
            String name = g.file.isEmpty() ? g.title : g.file;
            labels.add(name + g.release() + "\n" + provider(g) + Main.size(g.bytes)
                    + (exact(g) ? ""
                                : "\nSysteem niet bevestigd. Controleer of dit " + base.system + " is."));
        }
        m.choices("Kies bestand", edition, labels, Collections.emptySet(), n -> {
            Game game = list.get(n);
            select(game);
            show();
        }, this::versions);
        m.versions = list;
    }
    void info() {
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        opts.add("Bekijk gegevens\nVolledige bestandsnaam, herkomst en opslag.");
        acts.add(() -> {
            Scraper.Match match = Scraper.info(edition);
            String summary = match.text.isEmpty() ? edition.description : match.text;
            m.confirm("Spelgegevens",
                    base.title + "\n" + Systems.label(base.system) + edition.locale() + "\n"
                            + (selected == null ? edition.source : provider(selected)) + edition.release()
                            + "\n" + fileLine() + "\n" + Systems.path(m.prefs, base.system) + "\nZIP   ·   "
                            + (Systems.keep(m.prefs, base.system) ? "Bewaren" : "Automatisch uitpakken")
                            + (edition.licence.equals("Niet opgegeven") ? "" : "\n" + edition.licence)
                            + (match.id == 0 ? "" : "\nScreenScraper   ·   " + match.title)
                            + (summary.isEmpty() ? "" : "\n\n" + summary),
                    "Sluiten", () -> {});
        });
        if (edition.guide && group.choices.size() > 1) {
            opts.add("Uitgaven   ·   " + group.choices.size() + "\nRegio, taal en versies in de titellijst");
            acts.add(() -> {
                List<String> editions = new ArrayList<>();
                for (Game v : group.choices) editions.add(v.edition + "\n" + v.file + Main.size(v.bytes));
                m.menu("Uitgaven", editions, i -> {
                    edition = group.choices.get(i);
                    explicitEdition = true;
                    if (chosen && identified(selected) != edition) {
                        selected = null;
                        chosen = false;
                        cache = "";
                        issue = "";
                    }
                    show();
                });
            });
        }
        opts.add("Spel koppelen\nBekijk of wijzig de koppeling met ScreenScraper.");
        acts.add(() -> Scraper.pick(m, edition));
        opts.add("ROM-map en ZIP\n" + Systems.path(m.prefs, base.system));
        acts.add(() -> m.platforms.details(base.system));
        if (hasSources() && (alternatives == -1 || offers.size() > 1)) {
            opts.add("Andere bestanden zoeken\nDoorzoek je eigen bronnen.");
            acts.add(() -> {
                query();
                show();
            });
        }
        if (!saved() && (selected == null || !issue.isEmpty() || selected.link.startsWith("magnet:"))) {
            opts.add("Zoekbronnen beheren\n" + connectHint());
            acts.add(this::connect);
        }
        m.page("Spelinformatie", opts, Collections.emptySet(), i -> acts.get(i).run(), this::info);
    }
    void connect() {
        tried = false;
        missed.clear();
        m.links.findSource();
    }
    void primary() {
        if (m.job != null) {
            m.downloads();
        } else if (saved()) {
            m.confirm("Opgeslagen",
                    base.title + "\n" + destination() + "\n" + fileLine()
                            + "\n\nControleer de bestanden bij een verwisselde SD-kaart.",
                    "Sluiten", () -> {});
        } else if (platformBlocked()) {
            m.platforms.visibleMenu("");
        } else if (unsupportedBlue()) {
            m.confirm("Alleen informatie",
                    "Voor " + Systems.label(base.system) + " is nog geen ondersteunde systeemmap "
                            + "of opslagformaat ingesteld.",
                    "Sluiten", () -> {});
        } else if (selected != null) {
            if (!m.vault.has(Vault.ACCOUNT)) {
                m.account(() -> {
                    if (m.store == this) {
                        show();
                        primary();
                    }
                });
                return;
            }
            if (base.system.equals(Systems.UNKNOWN)) {
                m.systems(code -> {
                    require(!Systems.UNKNOWN.equals(code), "Kies het systeem van dit spel.");
                    require(m.platformVisible(code), m.platformReason(code));
                    if (!selected.file.isEmpty())
                        require(Systems.fits(code, selected.file), "Bestand past niet bij dit systeem.");
                    begin(code);
                });
            } else
                begin(base.system);
        } else if (pending > 0)
            show();
        else if (!offers.isEmpty())
            versions();
        else if (base.offline)
            m.reload(true);
        else if (!nothingFound() && hasSources()) {
            query();
            show();
        } else
            connect();
    }
    void begin(String system) {
        if (m.job != null || m.store != this || !m.vault.has(Vault.ACCOUNT))
            return;
        if (!Systems.hasFolder(system) || !m.platformVisible(system)) {
            issue = m.platformReason(system);
            show();
            return;
        }
        if (!m.prefs.contains("map." + system) && !m.prefs.contains("map." + Systems.ROOT)) {
            m.folderGuide(() -> {
                if (m.store == this) {
                    if (m.platformVisible(system))
                        begin(system);
                    else
                        show();
                }
            });
            return;
        }
        if (selected == null || !selected.available() || selected.unsupported())
            return;
        issue = "";
        Main.Job task = m.new Job(selected);
        task.title = base.title;
        task.system = system;
        task.key = base.key();
        // Pin only a single-file reference from the identified edition. A ZIP has a different hash.
        if (edition.guide && identified(selected) == edition && edition.sha1.matches("(?i)[0-9a-f]{40}")
                && !edition.file.isEmpty() && !Systems.ext(edition.file).matches("zip|7z|cue|gdi")
                && Systems.fits(system, edition.file))
            task.romSha1 = edition.sha1;
        task.automatic = true;
        task.approxSize = selected.blue != null;
        task.cacheHit = cacheHit == selected;
        m.job = task;
        show();
        task.start(selected, null);
    }
}
