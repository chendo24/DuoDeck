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
    int pending, request, blueDetailsGen, alternatives = -1, infoIndex = -1, lastDuoSlot = 0;
    boolean tried, chosen, blueLoading, sourceSearched;
    String issue = "", cache = "";
    private boolean preferDirectOffers() {
        String method = DownloadMethod.current(m.prefs);
        return m.directOnly || DownloadMethod.DIRECT.equals(method)
                || (DownloadMethod.AUTO.equals(method) && !m.vault.has(Vault.ACCOUNT));
    }
    Store(Main m, Group group) {
        this.m = m;
        this.group = group;
        base = edition = group.first();
        for (Game g : group.choices)
            if (g.available() && !g.unsupported())
                add(g);
        if (offers.size() > 1) {
            int pref = RegionPref.current(m.prefs);
            boolean directFirst = preferDirectOffers();
            offers.sort(directFirst
                    ? Comparator.comparingInt((Game g) -> DownloadMethod.isDirectSource(g) ? 0 : 1)
                            .thenComparingInt(g -> RegionPref.rank(g, pref))
                    : Comparator.comparingInt((Game g) -> RegionPref.rank(g, pref))
                            .thenComparingInt(g -> DownloadMethod.isDirectSource(g) ? 0 : 1));
        }
        if (!offers.isEmpty()) {
            selected = offers.get(0);
            edition = selected;
            chosen = true;
            zelfdeHoes();
        }
    }
    /** A game keeps the cover it has on the shelf, whichever source its file comes from; only BlueRoms shows the box of each release. */
    private void zelfdeHoes() {
        if (edition != base) {
            if (base.picture != null && !base.picture.isEmpty()
                    && (edition.blue == null || edition.picture == null || edition.picture.isEmpty()))
                edition.picture = base.picture;
            else if ((base.picture == null || base.picture.isEmpty())
                    && edition.picture != null && !edition.picture.isEmpty())
                base.picture = edition.picture;
        }
    }
    boolean visible() {
        return Main.live == m && m.current == dialog && dialog != null && dialog.isShowing();
    }
    /** A download in the background broke; true when this page is in sight and says why, with "Probeer opnieuw". */
    boolean mislukt(String key, String why) {
        if (!base.key().equals(key))
            return false;
        issue = why;
        refresh();
        return visible() && selected != null && MediaLightbox.active == null;
    }
    /** True from the moment a download came in while this page stood open, until he leaves the page. */
    boolean gelukt;
    void gelukt(String key) {
        if (base.key().equals(key) && visible())
            gelukt = true;
    }
    boolean assigned() {
        return (m.job != null && m.job.key.equals(base.key()))
                || BackgroundRunner.isActiveKey(base.key());
    }
    boolean hasSources() {
        return m.libraryEnabled() || m.links.count(false) + m.links.count(true) + m.activeRomSourceCount() > 0;
    }
    boolean platformBlocked() {
        return !Systems.UNKNOWN.equals(base.system) && !m.platformVisible(base.system);
    }
    boolean unsupportedBlue() {
        return selected != null && selected.blue != null && !BlueRoms.playable(base.system);
    }
    boolean saved() {
        return m.isOwned(base);
    }
    OwnedRoms.Entry ownedEntry() {
        return m.ownedFile(base);
    }
    private static final java.util.regex.Pattern ACCENTEN = java.util.regex.Pattern.compile("\\p{M}+");
    static String normalize(String title) {
        String klein = title.toLowerCase(Locale.ROOT);
        int n = klein.length(), i = 0;
        while (i < n && klein.charAt(i) < 0x80)
            i++;
        if (i == n) {
            // plain ASCII has no accents to fold, and only its letters and digits stay
            StringBuilder uit = new StringBuilder(n);
            for (i = 0; i < n; i++) {
                char c = klein.charAt(i);
                if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9')
                    uit.append(c);
            }
            return uit.toString();
        }
        String folded = ACCENTEN.matcher(java.text.Normalizer.normalize(klein, java.text.Normalizer.Form.NFD))
                                .replaceAll("");
        return PUNCT.matcher(folded).replaceAll("");
    }
    static String stem(String name) {
        return Files.supported(name) ? name.substring(0, name.lastIndexOf('.')) : name;
    }
    static boolean sameName(Game base, Game result) {
        String target = normalize(base.title);
        if (target.isEmpty())
            return false;
        String[] candidates = result.file.isEmpty() || result.file.equalsIgnoreCase(result.title)
                ? new String[] {result.title}
                : new String[] {result.file, result.title};
        for (String filename : candidates) {
            String cleaned = stem(filename).replace('.', ' ').replace('_', ' ').trim();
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
                : g.hexrom != null ? "hexrom:" + g.hexrom.identity()
                : g.consoleroms != null ? "consoleroms:" + g.consoleroms.identity()
                : g.retrostic != null ? "retrostic:" + g.retrostic.identity()
                : g.ps2chd != null ? "ps2chd:" + g.ps2chd.identity()
                : g.offer != null ? "offer:" + g.offer.identity()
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
                    && sameTitleMatch(base, g))
                add(g);
        if (--pending == 0) {
            if (!chosen && offers.size() == 1 && automatic(offers.get(0)))
                select(offers.get(0));
            if (!chosen && offers.size() > 1) {
                int pref = RegionPref.current(m.prefs);
                boolean directFirst = preferDirectOffers();
                offers.sort(Comparator
                        .comparingInt((Game g) -> g.ref != null ? 0
                                : g.indexer != null && g.indexer.news ? 2 : 1)
                        .thenComparingInt(g -> directFirst ? (DownloadMethod.isDirectSource(g) ? 0 : 1) : 0)
                        .thenComparingInt(g -> RegionPref.rank(g, pref))
                        .thenComparingInt(g -> DownloadMethod.isDirectSource(g) ? 0 : 1));
            }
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
        blueLoading = false;
        cache = "";
        cacheHit = null;
        issue = "";
        Game known = identified(offer);
        if (known != null) {
            edition = known;
            zelfdeHoes();
        } else if (offer.blue != null || offer.hexrom != null || offer.consoleroms != null
                || offer.retrostic != null || offer.ps2chd != null || offer.offer != null) {
            edition = offer;
            zelfdeHoes();
        } else {
            // Avoid attributing a reference hash or region to a different file.
            edition = new Game(base.title, base.system, provider(offer));
            edition.file = offer.file;
            edition.bytes = offer.bytes;
            edition.picture = base.picture;
            edition.guide = base.guide;
            edition.description = "Controleer de bestandsnaam. Deze uitgave is niet bevestigd.";
        }
        if (visible())
            m.currentGame = edition;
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
        if (target == null)
            return;
        // Also for direct-source / kept games: reuse sibling BlueRoms details if present, or fetch free metadata via Fotos (LaunchBox + BlueRoms + Libretro)!
        if (target.offline || target.blue == null || target.blue.details != null) {
            if (target.blue == null && !target.offline && Fotos.van(target) == null) {
                BlueRoms.Offer peer = null;
                for (Game c : group.choices) {
                    if (c.blue != null && c.blue.details != null) {
                        Fotos.bewaar(target, c.blue.details);
                        Fotos.applyMetaToGame(target, c.blue.details);
                        beeldenBinnen(target);
                        return;
                    }
                    if (peer == null && c.blue != null && !c.blue.identity.isEmpty())
                        peer = c.blue;
                }
                if (peer != null) {
                    final BlueRoms.Offer sib = peer;
                    final int gen = ++blueDetailsGen;
                    blueLoading = true;
                    m.async(() -> {
                        BlueRoms.Details d = null;
                        try {
                            d = BlueRoms.details(m.net, sib);
                        } catch (Exception ignored) {
                        }
                        if (d == null && m.net.transport == Net.HTTPS && LaunchBoxMeta.supported(target.system)) {
                            try {
                                d = LaunchBoxMeta.lookup(m.net, target.system, target.title, RegionPref.current(m.prefs));
                            } catch (Exception ignored) {
                            }
                        }
                        BlueRoms.Details loaded = d;
                        m.ui.post(() -> {
                            if (gen == blueDetailsGen && edition == target)
                                blueLoading = false;
                            if (Main.live != m)
                                return;
                            if (loaded != null) {
                                if (sib.details == null && loaded.download != null && !loaded.download.isEmpty())
                                    sib.details = loaded;
                                Fotos.bewaar(target, loaded);
                                Fotos.applyMetaToGame(target, loaded);
                            }
                            if (m.store == this && gen == blueDetailsGen && edition == target)
                                beeldenBinnen(target);
                            else if (m.store != null && m.store.edition == target)
                                m.store.beeldenBinnen(target);
                        });
                    });
                    return;
                }
            }
            final int gen = blueDetailsGen + 1;
            if (Fotos.zoek(m, target, () -> {
                if (gen == blueDetailsGen && edition == target)
                    blueLoading = false;
                if (m.store == this && gen == blueDetailsGen && edition == target)
                    beeldenBinnen(target);
            })) {
                blueDetailsGen = gen;
                blueLoading = true;
            }
            return;
        }
        BlueRoms.Offer offer = target.blue;
        final int gen = ++blueDetailsGen;
        blueLoading = true;
        m.async(() -> {
            BlueRoms.Details details = null;
            try {
                details = BlueRoms.details(m.net, offer);
            } catch (Exception ignored) {
                // Public metadata enrichment is optional and never blocks browsing or downloading.
            }
            if (details == null && m.net.transport == Net.HTTPS && LaunchBoxMeta.supported(target.system)) {
                try {
                    details = LaunchBoxMeta.lookup(m.net, target.system, target.title, RegionPref.current(m.prefs));
                } catch (Exception ignored) {
                }
            }
            BlueRoms.Details loaded = details;
            m.ui.post(() -> {
                // also when another page lies on top or the user navigated away: never discard fetched details!
                if (gen == blueDetailsGen && edition == target)
                    blueLoading = false;
                if (Main.live != m)
                    return;
                if (loaded != null) {
                    BlueRoms.applyDetails(target, loaded);
                    Fotos.bewaar(target, loaded);
                    if (m.store == this && target.available()) {
                        add(target);
                        if (!chosen) {
                            selected = target;
                            chosen = true;
                        }
                    }
                }
                if (m.store == this && gen == blueDetailsGen && edition == target)
                    beeldenBinnen(target);
                else if (m.store != null && m.store.edition == target)
                    m.store.beeldenBinnen(target);
            });
        });
    }
    /** Words and pictures of this game came in: every page that shows it takes them over. */
    private void beeldenBinnen(Game target) {
        List<String> fotos = Fotos.spelfotos(target);
        for (int i = 0; i < Math.min(3, fotos.size()); i++)
            Media.loadUrl(m, fotos.get(i), () -> Media.redraw(m));
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible())
            m.gameInfoMgr.onDetailsLoaded();
        if (!visible() || m.currentGame != target)
            return;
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
        // the number of photos on its button, also when the rows stay the same
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).rebuildStoreDeck();
        Media.redraw(m);
    }
    void query() {
        if (pending > 0 || !hasSources() || platformBlocked())
            return;
        tried = true;
        missed.clear();
        int gen = ++request;
        String term = searchQuery(base.title);
        for (Source source : new ArrayList<>(m.sources)) {
            if (!source.searchable() || !m.enabled(source) || source.indexer() && !m.vault.has(source.id))
                continue;
            if (RomSources.is(source) && !RomSources.supported(source.type, base.system))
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
                Box box = m.accountBox();
                Boolean hit = box.cached(current.link);
                Box.Slots slotInfo = null;
                if (Boolean.FALSE.equals(hit)) {
                    try {
                        Box.Plan plan = m.links.plan != null ? m.links.plan : box.verify();
                        if (m.links.plan == null && plan != null)
                            m.links.plan = plan;
                        slotInfo = box.slots(plan);
                        m.links.slots = slotInfo;
                    } catch (Exception ignored) {
                    }
                }
                Box.Slots finalSlots = slotInfo;
                m.ui.post(() -> {
                    if (current == selected && hit != null && !assigned()) {
                        cacheHit = hit ? current : null;
                        if (hit)
                            cache = "Direct beschikbaar";
                        else if (finalSlots != null)
                            cache = finalSlots.free() > 0
                                    ? "Eerst ophalen · " + finalSlots.free() + "/" + finalSlots.total + " slots vrij"
                                    : "Geen vrije slots (0/" + finalSlots.total + ") · wachtrij";
                        else
                            cache = "Eerst ophalen";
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
    private String singleActiveSourceName() {
        String only = null;
        for (Source s : m.sources) {
            if (s.builtinRomSite() && m.enabled(s)) {
                if (only != null)
                    return "";
                only = s.name;
            }
        }
        return only == null ? "" : only;
    }
    String connectHint() {
        String one = singleActiveSourceName();
        return one.isEmpty() ? "Niet beschikbaar in je actieve bronnen." : "Niet beschikbaar op " + one + ".";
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
            if (m.local.contains(base.key())) {
                readReceipt();
                return savedFolder;
            }
            OwnedRoms.Entry oe = ownedEntry();
            if (oe != null && !oe.folder.isEmpty())
                return oe.folder;
            return "In je ROM-map";
        }
        BackgroundRunner.Active bgAct = BackgroundRunner.active;
        String system = assigned()
                ? (m.job != null ? m.job.system
                        : bgAct != null ? bgAct.entry.system : base.system)
                : base.system;
        String where;
        if (selected != null && DownloadMethod.needsAccount(DownloadMethod.current(m.prefs), selected, m.vault))
            where = "Eenmalig koppelen in DuoShop";
        else if (system.equals(Systems.UNKNOWN))
            where = "Kies bij Download het juiste systeem";
        else if (!m.prefs.contains("map." + system) && !m.prefs.contains("map." + Systems.ROOT))
            where = "Kies eenmalig je ROM-map";
        else
            where = Systems.path(m.prefs, system);
        if (!cache.isEmpty() && !assigned() && m.vault.has(Vault.ACCOUNT))
            where = cache + "   ·   " + where;
        return where;
    }
    String sourceLabel() {
        return selected != null ? provider(selected) : provider(edition);
    }
    private DownloadQueue.Entry queuedEntry() {
        for (DownloadQueue.Entry qe : DownloadQueue.all(m))
            if (base.key().equals(qe.key))
                return qe;
        return null;
    }
    private int unpausedQueueRank() {
        BackgroundRunner.Active bg = BackgroundRunner.active;
        String activeId = bg != null ? bg.entry.id : "";
        int rank = 0;
        for (DownloadQueue.Entry qe : DownloadQueue.all(m)) {
            if (qe.paused || (!activeId.isEmpty() && activeId.equals(qe.id)))
                continue;
            rank++;
            if (base.key().equals(qe.key))
                return rank;
        }
        return -1;
    }
    String downloadSubtitle() {
        if (assigned()) {
            BackgroundRunner.Active bg = BackgroundRunner.active;
            if (bg != null && base.key().equals(bg.entry.key))
                return bg.methodBadge + " · " + bg.sourceUsed;
            return m.job != null && m.job.retry ? m.job.status : "Bekijk voortgang";
        }
        DownloadQueue.Entry qe = queuedEntry();
        if (qe != null) {
            if (qe.paused)
                return "Gepauzeerd · open Downloads om te hervatten";
            int rank = unpausedQueueRank();
            boolean waitWifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
            return waitWifi ? "Wacht op Wi-Fi · hervat automatisch"
                    : "Wachtrij #" + Math.max(1, rank) + " · start automatisch op de achtergrond";
        }
        if (saved()) {
            OwnedRoms.Entry oe = ownedEntry();
            return oe != null && !m.local.contains(base.key())
                    ? "Gevonden in " + oe.folder : destination();
        }
        if (selected != null) {
            String method = DownloadMethod.current(m.prefs);
            String via;
            if (selected.ref != null) {
                via = "Via Mijn bibliotheek · TorBox";
            } else if (DownloadMethod.isDirectSource(selected)
                    && (DownloadMethod.AUTO.equals(method) || DownloadMethod.DIRECT.equals(method))) {
                via = "Direct Turbo · Via " + provider(selected);
            } else {
                String badge = DownloadMethod.AUTO.equals(method)
                        ? (DownloadMethod.hasAnyCloud(m.vault)
                                ? DownloadMethod.shortBadge(DownloadMethod.preferredCloud(m.prefs, m.vault)) + " / Direct"
                                : "Direct Turbo")
                        : DownloadMethod.shortBadge(method);
                via = "Via " + provider(selected) + " · " + badge;
            }
            if (m.askSourceOnDownload())
                via += "  ·  kies bron";
            if (DownloadMethod.askOnDownload(m.prefs))
                via += "  ·  kies methode";
            if (DownloadMethod.needsAccount(method, selected, m.vault))
                return via + "  ·  1× koppelen";
            if (m.hasActiveDownload())
                return via + "  ·  in wachtrij zetten";
            if (!cache.isEmpty())
                return via + "  ·  " + cache;
            return via;
        }
        return message();
    }
    String button() {
        if (assigned()) {
            BackgroundRunner.Active bg = BackgroundRunner.active;
            if (bg != null && base.key().equals(bg.entry.key))
                return bg.summaryLine();
            if (m.job != null)
                return m.job.retry ? "Bekijk download" : m.job.status;
            return "Voorbereiden…";
        }
        DownloadQueue.Entry qe = queuedEntry();
        if (qe != null) {
            if (qe.paused)
                return "Gepauzeerd";
            int rank = unpausedQueueRank();
            return "In wachtrij (#" + Math.max(1, rank) + ")";
        }
        if (saved())
            return gelukt ? "Download gelukt!" : "Opgeslagen";
        if (platformBlocked())
            return "Platform verborgen";
        if (unsupportedBlue())
            return "Alleen info";
        if (selected != null) {
            String method = DownloadMethod.current(m.prefs);
            return !issue.isEmpty() ? "Probeer opnieuw"
                    : DownloadMethod.needsAccount(method, selected, m.vault) ? "Inloggen & Download"
                    : m.hasActiveDownload() ? "In wachtrij zetten"
                    : "Download";
        }
        if (blueLoading)
            return "Spelgegevens laden…";
        if (pending > 0)
            return "Bronnen zoeken…";
        if (!offers.isEmpty())
            return "Kies bestand   ·   " + offers.size();
        if (base.offline)
            return "Lijst verversen";
        if (hasSources() && !tried)
            return "Zoek in bronnen";
        return "Alleen info";
    }
    static String provider(Game g) {
        return g.ref != null ? "Mijn bibliotheek" : g.source;
    }
    String message() {
        if (assigned()) {
            BackgroundRunner.Active bg = BackgroundRunner.active;
            if (bg != null && base.key().equals(bg.entry.key))
                return bg.methodBadge + " · " + bg.sourceUsed + " · actief op de achtergrond";
            return m.job != null && m.job.retry ? m.job.status : "Bekijk je download of stop de overdracht.";
        }
        DownloadQueue.Entry qe = queuedEntry();
        if (qe != null) {
            if (qe.paused)
                return "Gepauzeerd · tik om Downloads te openen";
            int rank = unpausedQueueRank();
            boolean waitWifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
            return waitWifi ? "Wacht op Wi-Fi · hervat automatisch"
                    : "Wachtrij #" + Math.max(1, rank) + " · start automatisch op de achtergrond";
        }
        if (saved())
            return destination() + "\n" + fileLine();
        if (platformBlocked())
            return m.platformReason(base.system) + " Tik om Zichtbare platformen te openen.";
        if (unsupportedBlue())
            return "Nog geen ondersteund opslagformaat voor " + Systems.label(base.system) + ".";
        if (!issue.isEmpty())
            return issue;
        if (selected != null) {
            return downloadSubtitle();
        }
        if (blueLoading)
            return "Gegevens en schermafbeeldingen worden opgehaald…";
        if (pending > 0)
            return "Actieve bronnen worden doorzocht…";
        if (!offers.isEmpty())
            return "Controleer de uitgave voordat je downloadt.";
        if (base.offline)
            return "Alleen informatie uit je offline lijst.";
        if (!missed.isEmpty())
            return "Niet bereikbaar   ·   " + String.join(", ", missed);
        if (nothingFound())
            return connectHint();
        if (base.unsupported())
            return "Deze link wordt niet ondersteund.";
        if (hasSources())
            return "Zoek dit spel in je actieve bronnen.";
        return connectHint();
    }
    String fileLine() {
        if (saved()) {
            if (m.local.contains(base.key())) {
                readReceipt();
                return savedFile;
            }
            OwnedRoms.Entry oe = ownedEntry();
            return oe != null ? oe.fileLine() : "";
        }
        if (selected == null)
            return edition.guide ? "" : edition.file + Main.size(edition.bytes);
        return (selected.file.isEmpty() ? selected.title : selected.file) + Main.size(selected.bytes);
    }
    String otherLabel() {
        if (pending > 0)
            return "Bronnen zoeken…\nBeschikbare bronnen worden gecontroleerd.";
        if (offers.size() > 1)
            return "Andere bron   ·   " + offers.size() + "\nKies uit de beschikbare bestanden.";
        return "Spelinformatie\nBekijk details, bestanden en regio.";
    }
    void alternatives() {
        if (offers.size() > 1)
            versions();
        else
            infoDetails();
    }
    void sourcesSheet() {
        if (offers.size() > 1)
            versions();
        else
            infoDetails();
    }
    String lastEnvSig = "";
    void refresh() {
        if (!visible())
            return;
        if (alternatives == -1 && chosen && !platformBlocked() && offers.size() > 1) {
            // the new row comes in above the others, so the cursor moves down with its own row
            if (m.nav.page != null && m.nav.page.row > 0)
                m.nav.page.row++;
            show();
            return;
        }
        String state = button() + "\n" + message();
        String other = otherLabel();
        String envSig = m.storageWarning(edition) + "|" + edition.bytes + "|" + edition.file
                + "|" + edition.region + "|" + edition.version + "|" + Main.genreOf(edition)
                + "|" + (Fotos.van(edition) != null);
        boolean labelsSame = state.equals(labels.get(0)) && (alternatives == -1 || other.equals(labels.get(alternatives)));
        boolean envSame = envSig.equals(lastEnvSig);
        if (labelsSame && envSame)
            return;
        lastEnvSig = envSig;
        if (!labelsSame) {
            labels.set(0, state);
            if (alternatives >= 0)
                labels.set(alternatives, other);
            BaseAdapter base = SoloPage.unwrap(dialog.getListView());
            if (base != null)
                base.notifyDataSetChanged();
        }
        SoloPage page = SoloPage.get(dialog);
        if (page != null && page.detail != null) {
            page.detail.bind();
            // the ruler and the button at the foot stay in sight while the rows are scrolled away
            page.bind();
        }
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
    /** Toggles favorite completely in-place — NEVER dismisses or recreates the active dialog (zero black flash!). */
    void toggleFavorite() {
        m.favorite(base);
        if (!visible())
            return;
        SoloPage page = SoloPage.get(dialog);
        if (page != null)
            page.updateFav();
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).rebuildStoreDeck();
        m.invalidateTop(false);
        Media.redraw(m);
    }
    void show() {
        // back from another page: the good news is old by now
        if (!visible())
            gelukt = false;
        m.store = this;
        labels.clear();
        actions.clear();
        action(button() + "\n" + message(), this::primary);
        alternatives = -1;
        infoIndex = -1;
        if (chosen && !platformBlocked() && offers.size() > 1) {
            alternatives = labels.size();
            action(otherLabel(), this::alternatives);
        }
        // the page under the hinge has a button for this; everywhere else this row is the one way to it
        if (!m.dual() || m.swapped) {
            infoIndex = labels.size();
            action("Spelinfo\nBekijk foto's, details en bestanden.", this::infoDetails);
        }
        // Favourite stands once: the heart at the top right, with its own key
        action("ROM-map & opties\n" + Systems.path(m.prefs, base.system)
                + " · " + (Systems.keep(m.prefs, base.system) ? "ZIP bewaren" : "ZIP uitpakken"), this::info);
        dialog = m.choices(Scene.displayTitle(edition), edition, labels, Collections.emptySet(),
                i -> actions.get(i).run(), this::show);
        android.widget.ListView lv = dialog.getListView();
        if (lv != null) {
            final Nav.Page storePage = m.nav.page;
            lv.setOnItemClickListener((av, view, idx, id) -> {
                if (m.current != dialog || idx < 0 || idx >= actions.size())
                    return;
                long tok = m.sound != null ? m.sound.lastPlayToken() : 0L;
                m.nav.selected(storePage, idx, i -> actions.get(i).run());
                if (m.sound != null && m.sound.lastPlayToken() == tok)
                    m.playSfx(SoundEngine.SELECT);
            });
        }
    }
    /** False when a screen came or went: the open page then has a row it no longer needs, or misses one. */
    boolean passend() {
        return infoIndex >= 0 == (!m.dual() || m.swapped);
    }
    void versions() {
        m.store = this;
        List<Game> list = new ArrayList<>(offers);
        List<String> labels = new ArrayList<>();
        for (Game g : list) {
            String name = g.file.isEmpty() ? g.title : g.file;
            // most files carry their version in the name already
            labels.add(name + (name.contains("v" + g.version + ")") || name.contains("(" + g.version + ")") ? "" : g.release()) + "\n" + provider(g) + Main.size(g.bytes)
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
        m.store = this;
        if (!(edition.guide && group.choices.size() > 1)) {
            m.platforms.details(base.system);
            return;
        }
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        opts.add("ROM-map en ZIP\n" + Systems.path(m.prefs, base.system)
                + " · " + (Systems.keep(m.prefs, base.system) ? "ZIP bewaren" : "ZIP uitpakken"));
        acts.add(() -> m.platforms.details(base.system));
        opts.add("Versies   ·   " + group.choices.size() + "\nRegio, taal en versies");
        acts.add(() -> {
            List<String> editions = new ArrayList<>();
            for (Game v : group.choices) editions.add(v.edition + "\n" + v.file + Main.size(v.bytes));
            m.menu("Versies", editions, i -> {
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
        m.page("ROM-map & opties", opts, Collections.emptySet(), i -> acts.get(i).run(), this::info);
    }
    void infoDetails() {
        GameInfo.open(m, this);
    }
    void connect() {
        infoDetails();
    }
    void primary() {
        if (assigned() || m.queueIndex(base.key()) >= 0) {
            m.downloads();
        } else if (saved()) {
            OwnedRoms.Entry oe = ownedEntry();
            boolean external = oe != null && !m.local.contains(base.key());
            String body = base.title + "\n" + destination()
                    + (fileLine().isEmpty() ? "" : "\n" + fileLine())
                    + (external ? "\n\nAutomatisch gevonden in je ROM-map." : "");
            if (selected != null && !platformBlocked() && !unsupportedBlue()) {
                m.confirm(external ? "Al in je ROM-map" : "Al opgeslagen", body,
                        "Opnieuw downloaden", () -> startChosenDownload(false));
            } else {
                m.confirm(external ? "Al in je ROM-map" : "Opgeslagen", body, "Sluiten", () -> {});
            }
        } else if (platformBlocked()) {
            m.platforms.visibleMenu("");
        } else if (unsupportedBlue()) {
            m.confirm("Alleen informatie",
                    "Voor " + Systems.label(base.system) + " is nog geen ondersteunde systeemmap "
                            + "of opslagformaat ingesteld.",
                    "Sluiten", () -> {});
        } else if (selected != null) {
            startChosenDownload(true);
        } else if (pending > 0)
            show();
        else if (!offers.isEmpty())
            versions();
        else if (base.offline) {
            if (dialog != null && dialog.isShowing())
                dialog.dismiss();
            // back at the same game when the list is in
            m.restore = m.game() == null ? "" : m.game().key();
            m.reload(true);
        }
        else if (!nothingFound() && hasSources()) {
            query();
            show();
        } else
            connect();
    }
    void startChosenDownload(boolean allowSourcePrompt) {
        if (selected == null)
            return;
        if (assigned() || m.queueIndex(base.key()) >= 0) {
            m.downloads();
            return;
        }
        if (allowSourcePrompt && DownloadMethod.askOnDownload(m.prefs) && selected.ref == null) {
            chooseMethodToDownload(allowSourcePrompt);
            return;
        }
        continueWithMethod(DownloadMethod.current(m.prefs), allowSourcePrompt);
    }
    void chooseMethodToDownload(boolean allowSourcePrompt) {
        m.store = this;
        List<String> opts = new ArrayList<>();
        List<String> methods = new ArrayList<>();
        opts.add("Automatisch (Aanbevolen)\nSnelste route: Direct Turbo HTTPS of gecachete TorBox");
        methods.add(DownloadMethod.AUTO);
        opts.add("Direct (Turbo HTTPS)\nGeen account nodig · 4-stromen + hervatten");
        methods.add(DownloadMethod.DIRECT);
        opts.add("TorBox   ·   " + (m.vault.has(Vault.ACCOUNT) ? "Gekoppeld" : "Koppelen")
                + "\nVia TorBox cloud-CDN");
        methods.add(DownloadMethod.TORBOX);
        m.page("Kies downloadmethode", opts, Collections.emptySet(), i -> {
            String picked = methods.get(i);
            continueWithMethod(picked, allowSourcePrompt);
        }, () -> chooseMethodToDownload(allowSourcePrompt));
    }
    String chosenMethod = "";
    void continueWithMethod(String method, boolean allowSourcePrompt) {
        if (selected == null)
            return;
        chosenMethod = method;
        if (DownloadMethod.needsAccount(method, selected, m.vault)) {
            Runnable resume = () -> {
                if (m.store == this) {
                    show();
                    continueWithMethod(method, allowSourcePrompt);
                }
            };
            m.account(resume);
            return;
        }
        if (allowSourcePrompt && m.askSourceOnDownload()) {
            chooseSourceToDownload();
            return;
        }
        beginForSelected();
    }
    void beginForSelected() {
        if (selected == null)
            return;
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
    }
    /** Clean search query stripped of region tags and punctuation that breaks site search engines. */
    static String searchQuery(String title) {
        if (title == null)
            return "";
        String s = title.replaceAll("\\s*[(\\[][^)\\]]*[)\\]]", " ")
                .replaceAll("[:/—–|•]+", " ")
                .replaceAll("\\s+-\\s+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return s.isEmpty() ? title.trim() : s;
    }

    private static final java.util.regex.Pattern TRAILING_NUM =
            java.util.regex.Pattern.compile("([0-9]+)$");

    private static String trailingNumber(String s) {
        java.util.regex.Matcher m = TRAILING_NUM.matcher(s);
        return m.find() ? m.group(1) : "";
    }

    private static final java.util.regex.Pattern TRIVIAL_EDITION_SUFFIX =
            java.util.regex.Pattern.compile("^(?:version|edition|the game|game|rom|hd|remastered)$");

    /** Normalized cross-source title match (tolerates regions/punctuation/articles while strictly guarding sequels & subtitles). */
    static boolean sameTitleMatch(Game base, Game cand) {
        if (sameName(base, cand))
            return true;
        String bk = OwnedRoms.titleKey(base.title);
        String ck = OwnedRoms.titleKey(cand.title);
        if (bk.isEmpty() || ck.isEmpty())
            return false;
        if (bk.equals(ck))
            return true;
        // Only tolerate trivial trailing edition words (e.g. "Pokemon Emerald" vs "Pokemon Emerald: Version"),
        // NEVER match a base title to a subtitled sequel/spin-off like "Grand Theft Auto" vs "Grand Theft Auto: San Andreas"!
        String[] bParts = base.title.split("[:\\-–—]", 2);
        String[] cParts = cand.title.split("[:\\-–—]", 2);
        String baseCore = OwnedRoms.titleKey(bParts[0]);
        String candCore = OwnedRoms.titleKey(cParts[0]);
        boolean basePlain = bk.equals(baseCore);
        boolean candPlain = ck.equals(candCore);
        if (baseCore.length() >= 6 && baseCore.equals(candCore) && (basePlain ^ candPlain)) {
            String extra = basePlain ? (cParts.length > 1 ? OwnedRoms.titleKey(cParts[1]) : "")
                    : (bParts.length > 1 ? OwnedRoms.titleKey(bParts[1]) : "");
            if (!extra.isEmpty() && TRIVIAL_EDITION_SUFFIX.matcher(extra).matches()
                    && trailingNumber(bk).equals(trailingNumber(ck))
                    && Library.sequelTokens(base.title).equals(Library.sequelTokens(cand.title)))
                return true;
        }
        return false;
    }

    static String sourceTypeOf(Game g) {
        if (g.blue != null) return BlueRoms.TYPE;
        if (g.hexrom != null) return HexRom.TYPE;
        if (g.consoleroms != null) return ConsoleRoms.TYPE;
        if (g.retrostic != null) return Retrostic.TYPE;
        if (g.ps2chd != null) return Ps2Chd.TYPE;
        if (g.offer != null) return g.offer.type;
        return "";
    }

    /** Opt-in source chooser ("Bron kiezen bij downloaden"): queries ALL enabled ROM sources in parallel! */
    void chooseSourceToDownload() {
        List<Source> extra = new ArrayList<>();
        if (!sourceSearched && !base.offline) {
            Set<String> haveTypes = new HashSet<>();
            for (Game o : offers) {
                String t = sourceTypeOf(o);
                if (!t.isEmpty())
                    haveTypes.add(t);
            }
            for (Source s : new ArrayList<>(m.sources)) {
                if (!s.builtinRomSite() || !m.enabled(s) || haveTypes.contains(s.type))
                    continue;
                if (RomSources.is(s) && !RomSources.supported(s.type, base.system))
                    continue;
                extra.add(s);
            }
        }
        if (extra.isEmpty()) {
            showSourcePicker();
            return;
        }
        String term = searchQuery(base.title);
        String sys = base.system;
        m.doWork("Alle bronnen doorzoeken…", Scene.displayTitle(base), () -> {
            List<java.util.concurrent.Future<List<Game>>> futs = new ArrayList<>();
            java.util.concurrent.atomic.AtomicInteger completedOk = new java.util.concurrent.atomic.AtomicInteger(0);
            for (Source s : extra) {
                futs.add(m.subPool.submit(() -> {
                    List<Game> matched = new ArrayList<>();
                    try {
                        List<Game> hits = m.fetch(s, term, sys);
                        completedOk.incrementAndGet();
                        for (Game g : hits) {
                            if (g.available() && !g.unsupported()
                                    && (g.system.equals(sys) || g.system.equals(Systems.UNKNOWN))
                                    && sameTitleMatch(base, g)) {
                                matched.add(g);
                                if (matched.size() >= 2)
                                    break;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                    return matched;
                }));
            }
            List<Game> found = new ArrayList<>();
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(11);
            for (java.util.concurrent.Future<List<Game>> f : futs) {
                try {
                    long rem = Math.max(1L, deadline - System.nanoTime());
                    found.addAll(f.get(rem, java.util.concurrent.TimeUnit.NANOSECONDS));
                } catch (Exception ignored) {
                    f.cancel(true);
                }
            }
            return new Object[] {found, completedOk.get() > 0};
        }, res -> {
            if (m.store != this)
                return;
            @SuppressWarnings("unchecked")
            List<Game> found = (List<Game>) res[0];
            if ((Boolean) res[1])
                sourceSearched = true;
            for (Game g : found)
                add(g);
            showSourcePicker();
        });
    }
    void showSourcePicker() {
        m.store = this;
        List<Game> list = new ArrayList<>(offers);
        if (list.isEmpty()) {
            beginForSelected();
            return;
        }
        List<String> rows = new ArrayList<>();
        for (Game g : list) {
            String src = provider(g);
            String fmt = g.ps2chd != null ? "CHD"
                    : !g.file.isEmpty() && g.file.contains(".")
                            ? g.file.substring(g.file.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT)
                            : g.blue != null ? "Magnet" : "ZIP";
            String sz = Main.maat(g.bytes);
            String head = src + "   ·   " + (sz.isEmpty() ? fmt : sz + " · " + fmt);
            String detail = !g.region.equals("—") && !g.region.isEmpty() ? g.region
                    : !g.file.isEmpty() ? g.file : Systems.label(g.system);
            rows.add(head + "\n" + detail);
        }
        m.choices("Kies bron", edition, rows, Collections.emptySet(), n -> {
            select(list.get(n));
            beginForSelected();
        }, this::showSourcePicker);
        m.versions = list;
    }
    void begin(String system) {
        if (m.store != this)
            return;
        if (assigned() || m.queueIndex(base.key()) >= 0) {
            m.downloads();
            return;
        }
        String method = chosenMethod.isEmpty() ? DownloadMethod.current(m.prefs) : chosenMethod;
        if (DownloadMethod.needsAccount(method, selected, m.vault)) {
            m.account(() -> {
                if (m.store == this)
                    begin(system);
            });
            return;
        }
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
        String romSha1 = "";
        // Pin only a single-file reference from the identified edition. A ZIP/7Z has a different hash.
        if (edition.guide && identified(selected) == edition && edition.sha1.matches("(?i)[0-9a-f]{40}")
                && !edition.file.isEmpty() && !Systems.ext(edition.file).matches("zip|7z|cue|gdi")
                && Systems.fits(system, edition.file))
            romSha1 = edition.sha1;
        boolean approx = selected.blue != null || selected.hexrom != null
                || selected.consoleroms != null || selected.retrostic != null || selected.ps2chd != null
                || selected.offer != null;
        // If another download is active -> ALWAYS enqueue cleanly into persistent DownloadQueue!
        if (m.hasActiveDownload()) {
            int pos = m.enqueueDownload(selected, base.title, system, base.key(), method, approx, romSha1);
            m.playSfx(SoundEngine.FAV_ON);
            m.toast(Scene.displayTitle(base) + " in wachtrij (#" + pos + ")");
            show();
            return;
        }
        // On real device HTTPS (or Direct Turbo method): run inside autonomous
        // ForegroundService + BackgroundRunner so downloads, extraction & queue survive Home & swipe-away!
        boolean useBgEngine = m.net.transport == Net.HTTPS
                || DownloadMethod.DIRECT.equals(method)
                || DownloadMethod.isDirectSource(selected);
        if (useBgEngine) {
            final String pinnedSha1 = romSha1;
            m.notificationOption(() -> {
                if (m.store != this || Main.live != m)
                    return;
                m.enqueueDownload(selected, base.title, system, base.key(), method, approx, pinnedSha1);
                m.playSfx(SoundEngine.SELECT);
                if (visible())
                    refresh();
                else
                    show();
            });
            return;
        }
        Main.Job task = m.new Job(selected);
        task.title = base.title;
        task.system = system;
        task.key = base.key();
        task.romSha1 = romSha1;
        task.automatic = true;
        task.approxSize = approx;
        task.cacheHit = cacheHit == selected;
        m.job = task;
        show();
        task.start(selected, null);
    }
}
