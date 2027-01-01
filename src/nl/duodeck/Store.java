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
    /** The rows of the page that is open now. Every page gets lists of its own, see show(). */
    List<String> labels = new ArrayList<>();
    List<Runnable> actions = new ArrayList<>();
    final Set<String> seen = new HashSet<>();
    final List<String> missed = new ArrayList<>();
    final List<Addons.Offer> addons = new ArrayList<>();
    LibraryStore library;
    private final Map<String, List<Addons.Offer>> netAddons = new LinkedHashMap<>();
    private final Set<String> addonsFetchedKeys = new HashSet<>();
    private final Set<String> addonsFetchingKeys = new HashSet<>();
    final Set<String> searchedTypes = new HashSet<>();
    final Map<String, Game> expandedPages = new LinkedHashMap<>();
    private ReleaseLookup lookup;
    private boolean warmed, choosingFiles;
    String fileHint = "";
    List<List<Game>> fileGroups = Collections.emptyList();
    boolean missingRegion;
    final Game base;
    Game selected, edition, cacheHit;
    AlertDialog dialog;
    int pending, request, blueDetailsGen, alternatives = -1, addonsIndex = -1, infoIndex = -1, lastDuoSlot = 0, otherFailedCount;
    boolean tried, chosen, blueLoading, sourceSearched;
    String issue = "", cache = "";
    BackgroundRunner.ResolvedDirect preResolvedMirror;
    long preResolvedAtMs;
    boolean mirrorSearching, mirrorChecked;
    int mirrorGen;
    java.util.concurrent.atomic.AtomicBoolean mirrorCancel;
    Runnable pendingMirrorLookup;

    /** Dedicated pool for interactive game-detail lookups (Andere bestanden, prefetch, addons) isolated from bulk shelf reloads. */
    private static final java.util.concurrent.ExecutorService INTERACTIVE_POOL =
            java.util.concurrent.Executors.newFixedThreadPool(4);

    private static final class CachedMirror {
        final BackgroundRunner.ResolvedDirect mirror;
        final long atMs;
        CachedMirror(BackgroundRunner.ResolvedDirect mirror, long atMs) {
            this.mirror = mirror;
            this.atMs = atMs;
        }
    }
    private static final long MIRROR_CACHE_TTL_MS = 5L * 60L * 1000L;
    private static final Map<String, CachedMirror> MIRROR_CACHE =
            new LinkedHashMap<String, CachedMirror>(32, 0.75f, true) {
                private static final long serialVersionUID = 1;
                @Override protected boolean removeEldestEntry(Map.Entry<String, CachedMirror> e) {
                    return size() > 32;
                }
            };

    /** Speed-first tier ordering: ready-to-play .chd first, then zero-wait Direct Turbo, TorBox/magnets strictly last. */
    static int directSpeedTier(Game g) {
        return g == null ? 5 : RomSources.speedTier(g);
    }

    /** Releases that may not stand in for the title (beta, demo, hack, another disc) go last; they stay to be chosen. */
    static Comparator<Game> opUitgave(String gevraagd, Comparator<Game> daarna) {
        return Comparator.comparingInt((Game g) -> Uitgave.past(gevraagd, Uitgave.naam(g)) ? 0 : 1)
                .thenComparing(daarna);
    }

    int preference() {
        return RegionPref.effective(m.regionFilter, m.prefs);
    }

    /** A fast server cannot upgrade a European release into an American one. */
    static Comparator<Game> offerOrder(String title, int pref) {
        Comparator<Game> speed = Comparator.comparingInt(Store::directSpeedTier)
                .thenComparingInt(g -> g.ref != null ? 0 : g.indexer != null && g.indexer.news ? 2 : 1);
        Comparator<Game> region = Comparator.comparingInt(g -> RegionPref.rank(g, pref));
        Comparator<Game> order = pref == RegionPref.AUTO ? speed.thenComparing(region)
                : Comparator.comparingInt((Game g) -> RegionPref.confirmed(g, pref) ? 0
                        : ReleaseFiles.parent(g) ? 1 : 2).thenComparing(region).thenComparing(speed);
        return opUitgave(title, order.thenComparingInt(g -> Uitgave.disc(Uitgave.naam(g)))
                .thenComparing(g -> g.source, String.CASE_INSENSITIVE_ORDER));
    }

    Store(Main m, Group group) {
        this.m = m;
        this.group = group;
        base = edition = group.first();
        for (Game g : group.choices) {
            g.gekozen = false;
            if (g.available() && !g.unsupported())
                add(g);
        }
        if (offers.size() > 1) {
            offers.sort(offerOrder(base.title, preference()));
        }
        if (!offers.isEmpty()) {
            selected = offers.get(0);
            edition = selected;
            chosen = true;
            zelfdeHoes();
        }
    }
    private void zelfdeHoes() {
        // A generic source illustration should not make a neutral shelf cover
        // flash on and off. A real region or hand-picked file always takes priority.
        if (edition != null && edition != base && !edition.gekozen && edition.blue == null
                && edition.variant.isEmpty() && base.picture != null && !base.picture.isEmpty()
                && Editions.area(edition).isEmpty() && Editions.area(base).isEmpty())
            edition.picture = base.picture;
        Media.borrowCover(edition, base);
        if (selected != null && edition != selected)
            Media.borrowCover(selected, edition);
    }
    boolean visible() {
        return Main.live == m && m.current == dialog && dialog != null && dialog.isShowing();
    }
    /** A download in the background broke; true when this page is in sight and says why, with "Probeer opnieuw". */
    boolean mislukt(String key, String why) {
        if (!base.key().equals(key) || !visible())
            return false;
        issue = why;
        preResolvedMirror = null;
        preResolvedAtMs = 0L;
        mirrorChecked = false;
        refresh();
        return selected != null && m.lightbox == null;
    }
    /** True from the moment a download came in while this page stood open, until he leaves the page. */
    boolean gelukt;
    void gelukt(String key) {
        if (base.key().equals(key)) {
            issue = "";
            if (visible())
                gelukt = true;
        }
    }
    boolean matches(DownloadQueue.Entry order) {
        return order != null && order.matches(base.key(), selected);
    }

    private boolean openExisting() {
        DownloadQueue.Entry q = queuedEntry();
        if (q == null && !assigned())
            return false;
        Downloads.open(m, q == null ? base.key() : q.id);
        return true;
    }

    boolean assigned() {
        if (selected != null && selected.gekozen) {
            BackgroundRunner.Active active = BackgroundRunner.active;
            return (active != null && matches(active.entry)) || (active == null
                    && BackgroundRunner.isActiveKey(base.key()) && matches(DownloadQueue.peekNextUnpaused(m)))
                    || m.job != null && m.job.key.equals(base.key());
        }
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
        return identified(group, result);
    }

    static Game identified(Group group, Game result) {
        if (group.choices.contains(result))
            return result;
        String file = !result.file.isEmpty() ? result.file
                : !result.variant.isEmpty() ? result.edition : result.title;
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
    private final Set<String> unpackedOffers = new HashSet<>();
    private boolean routeBlocked;
    private boolean unavailableRoute() {
        return DownloadMethod.strict(m.prefs) && (selected != null
                ? !DownloadMethod.viaTorBox(selected)
                : routeBlocked && pending <= 0 && offers.isEmpty());
    }

    void add(Game g) {
        if (DownloadMethod.strict(m.prefs) && !DownloadMethod.viaTorBox(g)) {
            routeBlocked = true;
            return;
        }
        if (ReleaseFiles.parent(g) && expandedPages.containsKey(ReleaseFiles.pageKey(g)))
            return;
        if (g.blue != null) {
            String key = "blue:" + g.blue.identity;
            if (unpackedOffers.contains(key))
                return;
            List<Game> members = ReleaseFiles.members(g);
            if (!members.isEmpty()) {
                unpackedOffers.add(key);
                seen.add(key);
                offers.removeIf(old -> old.blue != null && old.blue.identity.equals(g.blue.identity));
                members.sort(offerOrder(base.title, preference()));
                offers.addAll(members);
                if (selected != null && selected.blue == g.blue && !selected.gekozen) {
                    selected = members.get(0);
                    if (edition == g) {
                        edition = selected;
                        if (visible())
                            m.currentGame = selected;
                    }
                }
                return;
            }
        }
        String id = !g.variant.isEmpty() ? "row:" + g.variant
                : g.blue != null ? "blue:" + g.blue.identity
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
    private boolean matchesExplicitEdition(Game offer) {
        if (offer == null || edition == null)
            return false;
        Game known = identified(offer);
        if (known != null)
            return known == edition;
        if (!Uitgave.past(Uitgave.naam(edition), Uitgave.naam(offer)))
            return false;
        int wantRegio = Uitgave.regio(edition);
        return wantRegio == RegionPref.AUTO || Uitgave.regio(offer) == wantRegio;
    }
    private Game matchingExplicitOffer() {
        Game fallback = null;
        for (Game o : offers) {
            if (identified(o) == edition)
                return o;
            if (fallback == null && matchesExplicitEdition(o))
                fallback = o;
        }
        return fallback;
    }
    void result(List<Game> hits, String failed, int gen) {
        if (m.store != this || gen != request || Main.live != m)
            return;
        if (failed != null)
            missed.add(failed);
        for (Game g : hits)
            if (g.available() && !g.unsupported()
                    && (g.system.equals(base.system) || g.system.equals(Systems.UNKNOWN))
                    && (base.indexSource.isEmpty() ? sameTitleMatch(base, g) : indexMatch(base, g)))
                add(g);
        if (--pending == 0) {
            if (!chosen && offers.size() > 1) {
                int pref = explicitEdition && edition != null && Uitgave.regio(edition) != RegionPref.AUTO
                        ? Uitgave.regio(edition)
                        : preference();
                String wens = explicitEdition && edition != null ? Uitgave.naam(edition) : base.title;
                Comparator<Game> order = offerOrder(wens, pref);
                if (explicitEdition && edition != null)
                    order = Comparator.comparingInt((Game g) -> identified(g) == edition ? 0
                                    : matchesExplicitEdition(g) ? 1 : 2)
                            .thenComparing(order);
                offers.sort(order);
            }
            if (!chosen && !offers.isEmpty()) {
                if (explicitEdition && edition != null) {
                    Game match = matchingExplicitOffer();
                    if (match != null)
                        select(match);
                } else {
                    select(offers.get(0));
                }
            }
            refresh();
            warmPreference();
        }
    }
    void select(Game offer) {
        selected = offer;
        chosen = true;
        blueLoading = false;
        blueDetailsGen++;
        cache = "";
        cacheHit = null;
        issue = "";
        Game known = identified(offer);
        if (known != null) {
            edition = known;
            zelfdeHoes();
        } else if (explicitEdition && edition != null && edition.guide && matchesExplicitEdition(offer)) {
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
            edition.region = offer.region;
            edition.version = offer.version;
            edition.language = offer.language;
            edition.edition = offer.edition;
            Media.borrowCover(edition, offer);
            Media.borrowCover(edition, base);
            edition.guide = base.guide;
            edition.description = "Controleer de bestandsnaam. Deze uitgave is niet bevestigd.";
        }
        if (visible())
            m.currentGame = edition;
        loadBlueDetails();
        availability();
        startMirrorPrefetch();
    }

    void cancelMirrorPrefetch() {
        mirrorGen++;
        if (pendingMirrorLookup != null) {
            m.ui.removeCallbacks(pendingMirrorLookup);
            pendingMirrorLookup = null;
        }
        if (mirrorCancel != null) {
            mirrorCancel.set(true);
            mirrorCancel = null;
        }
        mirrorSearching = false;
    }

    private String enabledDirectSig() {
        StringBuilder sb = new StringBuilder();
        for (RomSources.Spec s : RomSources.SPECS)
            if (s.direct)
                sb.append(m.prefs.getBoolean("on." + RomSources.id(s.type), true) ? '1' : '0');
        return sb.toString();
    }

    private boolean isMirrorHealthy(BackgroundRunner.ResolvedDirect mirror) {
        if (mirror == null || mirror.url == null || mirror.url.isEmpty())
            return false;
        HostSpeed.Stat st = HostSpeed.stat(m.getApplicationContext(), mirror.url);
        return st == null || st.activeFails(System.currentTimeMillis()) == 0;
    }

    static boolean isTier2Direct(Game g) {
        int tier = RomSources.speedTier(g);
        return tier == RomSources.TIER_SLOW || tier == RomSources.TIER_ARCHIVE;
    }

    private static boolean isTier01Mirror(BackgroundRunner.ResolvedDirect d) {
        if (d == null)
            return false;
        if (d.isChd())
            return true;
        for (RomSources.Spec s : RomSources.directSpecsByTier(RomSources.TIER_CHD, RomSources.TIER_FAST))
            if (s.name.equalsIgnoreCase(d.sourceName))
                return true;
        return false;
    }

    /** Silently pre-resolves the fastest direct mirror after 350ms on the Store page so clicking Download starts in 0 ms! */
    void startMirrorPrefetch() {
        cancelMirrorPrefetch();
        preResolvedMirror = null;
        preResolvedAtMs = 0L;
        mirrorChecked = false;
        Game target = selected;
        if (DownloadMethod.strict(m.prefs) || !visible() || target == null || target.gekozen || !target.variant.isEmpty()
                || preference() != RegionPref.AUTO || m.net.transport != Net.HTTPS)
            return;
        boolean blueTarget = target.blue != null;
        boolean upgradeTier2 = isTier2Direct(target);
        if (!blueTarget && !upgradeTier2)
            return;
        if (saved() || assigned() || platformBlocked() || unsupportedBlue() || queuedEntry() != null)
            return;
        final String cacheKey = (upgradeTier2 ? "u|" : "b|") + target.key() + "|" + Uitgave.naam(target)
                + (target.gekozen ? "!" : "|") + RegionPref.current(m.prefs) + "|" + enabledDirectSig();
        synchronized (MIRROR_CACHE) {
            CachedMirror cm = MIRROR_CACHE.get(cacheKey);
            if (cm != null && cm.mirror != null
                    && android.os.SystemClock.elapsedRealtime() - cm.atMs < MIRROR_CACHE_TTL_MS) {
                if (isMirrorHealthy(cm.mirror) && (!upgradeTier2 || isTier01Mirror(cm.mirror))) {
                    preResolvedMirror = cm.mirror;
                    preResolvedAtMs = cm.atMs;
                    mirrorChecked = true;
                    refresh();
                    return;
                }
                MIRROR_CACHE.remove(cacheKey);
            }
        }
        if (blueTarget) {
            mirrorSearching = true;
            refresh();
        }
        final int gen = ++mirrorGen;
        final String exclude = upgradeTier2 ? provider(target) : "";
        Runnable job = () -> {
            pendingMirrorLookup = null;
            if (Main.live != m || m.store != this || !visible() || gen != mirrorGen || selected != target) {
                if (gen == mirrorGen)
                    mirrorSearching = false;
                return;
            }
            java.util.concurrent.atomic.AtomicBoolean cancel = new java.util.concurrent.atomic.AtomicBoolean(false);
            mirrorCancel = cancel;
            INTERACTIVE_POOL.execute(() -> {
                List<BackgroundRunner.ResolvedDirect> mirrors = upgradeTier2
                        ? BackgroundRunner.findFastDirectMirrors(
                                m.getApplicationContext(), m.net, m.prefs, target.title, target.system,
                                Uitgave.naam(target), RegionPref.AUTO, cancel, exclude)
                        : BackgroundRunner.findDirectMirrors(
                                m.getApplicationContext(), m.net, m.prefs, target.title, target.system,
                                Uitgave.naam(target),
                                target.gekozen ? Uitgave.regio(target) : RegionPref.AUTO, cancel, exclude);
                BackgroundRunner.ResolvedDirect best = mirrors.isEmpty() ? null : mirrors.get(0);
                if (upgradeTier2 && !isTier01Mirror(best))
                    best = null;
                long nowMs = android.os.SystemClock.elapsedRealtime();
                if (!cancel.get() && best != null) {
                    synchronized (MIRROR_CACHE) {
                        MIRROR_CACHE.put(cacheKey, new CachedMirror(best, nowMs));
                    }
                }
                final BackgroundRunner.ResolvedDirect picked = best;
                m.ui.post(() -> {
                    if (Main.live != m || m.store != this || gen != mirrorGen || selected != target)
                        return;
                    mirrorSearching = false;
                    mirrorChecked = true;
                    preResolvedMirror = picked;
                    preResolvedAtMs = picked != null ? nowMs : 0L;
                    refresh();
                });
            });
        };
        pendingMirrorLookup = job;
        m.ui.postDelayed(job, 350L);
    }
    static Group singleGroup(Game g) {
        Group grp = new Group();
        grp.choices.add(g);
        return grp;
    }
    private BlueRoms.Details cachedOrLookupLaunchBox(Game target) {
        if (target == null || m.net.transport != Net.HTTPS || !LaunchBoxMeta.supported(target.system))
            return null;
        android.content.Context app = m.getApplicationContext();
        int regPref = RegionPref.current(m.prefs);
        String key = Fotos.sleutel(target);
        BlueRoms.Details cached = key.isEmpty() ? null : LaunchBoxMeta.getCached(app, key, regPref);
        if (cached != null)
            return cached;
        if (!key.isEmpty() && LaunchBoxMeta.isCachedMiss(app, key))
            return null;
        try {
            BlueRoms.Details lb = LaunchBoxMeta.lookup(m.net, target.system, target.title, regPref);
            if (!key.isEmpty()) {
                if (lb != null)
                    LaunchBoxMeta.putCached(app, key, lb, regPref);
                else
                    LaunchBoxMeta.putMiss(app, key);
            }
            return lb;
        } catch (Exception ignored) {
            return key.isEmpty() ? null : LaunchBoxMeta.getOud(app, key);
        }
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
                        if (d == null)
                            d = cachedOrLookupLaunchBox(target);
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
            if (details == null)
                details = cachedOrLookupLaunchBox(target);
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
        refreshAddons();
        refresh();
        // the number of photos on its button, also when the rows stay the same
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).rebuildStoreDeck();
        Media.redraw(m);
    }
    /** Discovers available Updates & DLCs via registered {@link Addons.Provider}s across all candidate offers. */
    void refreshAddons() {
        if (!Addons.supported(base.system)) {
            addons.clear();
            return;
        }
        List<Game> candidates = new ArrayList<>();
        if (edition != null) candidates.add(edition);
        if (selected != null) candidates.add(selected);
        candidates.addAll(offers);
        candidates.addAll(group.choices);
        List<Addons.Offer> localList = Addons.collectLocal(candidates);
        List<Addons.Offer> networkList = new ArrayList<>();
        for (List<Addons.Offer> batch : netAddons.values())
            networkList.addAll(batch);
        if (library != null)
            library.collect(networkList);
        @SuppressWarnings("unchecked")
        List<Addons.Offer> merged = Addons.mergeOffers(networkList, localList);
        addons.clear();
        addons.addAll(merged);
        if (library != null || base.offline || m.net.transport != Net.HTTPS)
            return;
        for (Addons.Provider p : Addons.providers()) {
            if (!p.needsNetwork())
                continue;
            Game cand = null;
            for (Game g : candidates) {
                if (g != null && p.supports(g)) {
                    cand = g;
                    break;
                }
            }
            if (cand == null)
                continue;
            final String fetchKey = p.sourceType() + "|"
                    + (cand.offer != null ? cand.offer.identity() : cand.key());
            if (addonsFetchedKeys.contains(fetchKey) || addonsFetchingKeys.contains(fetchKey))
                continue;
            addonsFetchingKeys.add(fetchKey);
            final Game targetCand = cand;
            final Addons.Provider provider = p;
            INTERACTIVE_POOL.execute(() -> {
                try {
                    List<Addons.Offer> found = provider.list(m.net, targetCand);
                    m.ui.post(() -> {
                        addonsFetchingKeys.remove(fetchKey);
                        addonsFetchedKeys.add(fetchKey);
                        if (Main.live != m || m.store != this || found == null || found.isEmpty())
                            return;
                        netAddons.put(fetchKey, found);
                        refreshAddons();
                        refresh();
                    });
                } catch (Exception ignored) {
                    // Transient error: clear in-flight flag without locking out future retries.
                    m.ui.post(() -> addonsFetchingKeys.remove(fetchKey));
                }
            });
        }
    }
    boolean hasAddonSection() {
        return !platformBlocked() && !unsupportedBlue() && (!addons.isEmpty() || library != null
                || Addons.supported(base.system) && !m.addonsFor(base).isEmpty());
    }
    String addonsHeading() {
        return addons.isEmpty() ? "Updates & DLC" : "Updates & DLC   ·   " + addons.size();
    }
    String addonsLabel() {
        return addonsHeading() + "\n" + addonsShortSub();
    }

    /** Count confirmed offers, not a guessed catalogue total; a missing or
     * offline source is never evidence that every extra has been installed. */
    String addonsShortSub() {
        List<Addons.LocalFile> local = m.addonsFor(base);
        Set<String> present = new HashSet<>(), pending = new HashSet<>();
        for (Addons.LocalFile item : local)
            present.add(item.docId);
        for (DownloadQueue.Entry q : DownloadQueue.all(m))
            if (q.isAddon()) pending.add(q.key);
        int available = 0, queued = 0, blocked = 0;
        for (Addons.Offer o : addons) {
            String key = o.queueKey(base.key());
            if (matchLocalAddon(o, local) != null)
                continue;
            if (m.local.contains(key)) present.add(key);
            else if (pending.contains(key) || BackgroundRunner.isActiveKey(key)) queued++;
            else if (o.direct && DownloadMethod.strict(m.prefs)) blocked++;
            else available++;
        }
        List<String> info = new ArrayList<>();
        if (!present.isEmpty()) info.add(present.size() + " al in map");
        if (available > 0) info.add(available + " " + T.ui("Beschikbaar"));
        if (queued > 0) info.add(queued + " " + T.ui("In wachtrij"));
        if (blocked > 0 && available == 0) info.add(T.ui("Geen TorBox-optie"));
        if (library != null && (library.trouble() || library.busy() || info.isEmpty()))
            info.add(T.ui(library.state()));
        return info.isEmpty() ? "Updates & DLC" : String.join(" · ", info);
    }

    static Addons.LocalFile matchLocalAddon(Addons.Offer o, List<Addons.LocalFile> locals) {
        if (o == null || locals == null || locals.isEmpty())
            return null;
        String oTid = Addons.switchTitleId(o.fileName);
        String oStem = Store.normalize(OwnedRoms.stripExt(o.fileName));
        String oVer = Addons.UPDATE.equals(o.kind)
                ? Addons.versionToken(o.fileName.isEmpty() ? o.label : o.fileName) : "";
        String oPack = Addons.DLC.equals(o.kind)
                ? Addons.dlcPackToken(o.fileName.isEmpty() ? o.label : o.fileName) : "";
        String oLabel = Store.normalize(o.label);
        boolean specificLabel = !oLabel.isEmpty() && !"update".equals(oLabel)
                && !"dlc".equals(oLabel) && !"dlcpakket".equals(oLabel) && !"dlcunlocker".equals(oLabel)
                // the name of a pass without a number stands for all of its packs
                && !oLabel.matches("dlc(?:boostercoursepass|expansionpass|seasonpass|fighterspass)");
        for (Addons.LocalFile lf : locals) {
            if (!o.kind.equals(lf.kind))
                continue;
            String lVer = Addons.UPDATE.equals(o.kind)
                    ? Addons.versionToken(lf.name.isEmpty() ? lf.label : lf.name) : "";
            // Updates with two distinct explicit versions NEVER match each other (even with same Switch Update TID);
            // a dotted version and a version number say nothing about each other
            if (Addons.versionClash(oVer, lVer))
                continue;
            // 1. Authoritative Switch Title ID match
            if (!oTid.isEmpty()) {
                String lTid = Addons.switchTitleId(lf.name);
                if (!lTid.isEmpty()) {
                    if (oTid.equals(lTid))
                        return lf;
                    continue; // Distinct explicit Switch TIDs never match each other
                }
            }
            // 2. Exact normalized filename stem match
            String lStem = Store.normalize(OwnedRoms.stripExt(lf.name));
            if (!oStem.isEmpty() && oStem.equals(lStem))
                return lf;
            // 3. Exact version token match for Updates (e.g. v3.0.5 or v1376256)
            if (!oVer.isEmpty() && oVer.equals(lVer))
                return lf;
            // 4. Exact non-generic DLC pack identifier match (e.g. wave16, dlcpack1)
            if (!oPack.isEmpty()) {
                String lPack = Addons.dlcPackToken(lf.name.isEmpty() ? lf.label : lf.name);
                if (!lPack.isEmpty() && oPack.equals(lPack))
                    return lf;
            }
            // 5. Exact non-generic label match (NEVER generic "update" or "dlcpakket")
            if (specificLabel && oLabel.equals(Store.normalize(lf.label)))
                return lf;
        }
        return null;
    }
    /** The add-ons page as it was last opened, and the text of its rows then. */
    AlertDialog addonsDialog;
    private String addonsStand = "";
    void openAddons() {
        m.store = this;
        refreshAddons();
        if (!hasAddonSection()) {
            m.toast("Geen updates of DLC gevonden voor dit spel.");
            return;
        }
        List<String> opts = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        addonRijen(opts, acts);
        addonsStand = String.join("\n\n", opts);
        addonsDialog = m.choices("Updates & DLC", null, opts, Collections.emptySet(), i -> acts.get(i).run(),
                this::openAddons);
    }
    /** A download moved on while the add-ons page is in sight: open it anew, the cursor on the same row. */
    private void verversAddons() {
        // not from inside a click or a finished piece of work: that one is about to open its own page
        if (addonsDialog == null || Main.live != m || m.store != this || m.current != addonsDialog
                || !addonsDialog.isShowing() || m.nav.through != null)
            return;
        refreshAddons();
        if (!hasAddonSection())
            return;
        List<String> opts = new ArrayList<>();
        addonRijen(opts, new ArrayList<>());
        if (String.join("\n\n", opts).equals(addonsStand))
            return;
        if (m.nav.page != null)
            m.nav.page.row = bundelVerschoven(m.nav.page.row, addonsStand.startsWith(ALLES),
                    opts.get(0).startsWith(ALLES));
        openAddons();
    }
    private static final String ALLES = "Alles in wachtrij";
    /** The row of the cursor when "Alles in wachtrij" came or went on top of the list. */
    static int bundelVerschoven(int rij, boolean had, boolean heeft) {
        if (had == heeft)
            return rij;
        return heeft ? rij + 1 : Math.max(0, rij - 1);
    }
    static String bundelRegel(boolean metBasis, int aantal, String eerste) {
        if (!metBasis)
            return "Alle " + aantal + " ontbrekende updates & DLC's achter elkaar";
        return aantal == 1 ? "Basisspel + " + eerste + " achter elkaar"
                : "Basisspel + " + aantal + " updates/DLC's direct achter elkaar";
    }
    private void addonRijen(List<String> opts, List<Runnable> acts) {
        List<Addons.LocalFile> locals = m.addonsFor(base);
        Set<String> shown = new HashSet<>();
        List<Addons.Offer> missing = new ArrayList<>();
        for (Addons.Offer o : addons) {
            String qk = o.queueKey(base.key());
            boolean queuedOrActive = BackgroundRunner.isActiveKey(qk) || m.queueIndex(qk) >= 0;
            if (matchLocalAddon(o, locals) == null && !m.local.contains(qk) && !queuedOrActive
                    && !(o.direct && DownloadMethod.strict(m.prefs)))
                missing.add(o);
        }
        boolean canQueueBase = !saved() && !assigned() && queuedEntry() == null
                && selected != null && !unavailableRoute() && !needsRegionChoice() && !platformBlocked() && !unsupportedBlue();
        if (missing.size() >= 2 || (canQueueBase && !missing.isEmpty())) {
            opts.add(ALLES + "   ·   " + (missing.size() + (canQueueBase ? 1 : 0)) + "\n"
                    + bundelRegel(canQueueBase, missing.size(), missing.get(0).label));
            acts.add(() -> downloadAddons(new ArrayList<>(missing), canQueueBase));
        }
        for (Addons.Offer o : addons) {
            Addons.LocalFile have = matchLocalAddon(o, locals);
            if (have != null)
                shown.add(have.docId);
            String qk = o.queueKey(base.key());
            // a receipt of an earlier download counts, also when the file is not recognised by its name
            boolean stored = have != null || m.local.contains(qk);
            boolean active = BackgroundRunner.isActiveKey(qk);
            int qIdx = m.queueIndex(qk);
            String badge = stored ? "Opgeslagen ✓"
                    : active ? "Bezig met downloaden"
                    : qIdx >= 0 ? "In wachtrij"
                    : o.direct && DownloadMethod.strict(m.prefs) ? "Geen TorBox-optie"
                    : o.direct ? T.ui("Beschikbaar") + " · Direct Turbo" : T.ui("Beschikbaar") + " · " + T.ui("Via TorBox");
            String detail = have != null
                    ? (have.size > 0L ? Main.maat(have.size) + " · " : "") + have.folder
                    : (o.bytes > 0L ? Main.maat(o.bytes) + " · " : "") + o.sourceName
                            + (o.fileName.isEmpty() ? "" : " · " + o.fileName);
            opts.add(o.label + "   ·   " + badge + "\n" + detail);
            acts.add(() -> {
                if (active || qIdx >= 0) {
                    m.downloads();
                } else if (stored) {
                    if (saved())
                        Library.open(m, base);
                    else
                        Library.open(m, base.system);
                } else {
                    downloadAddons(Collections.singletonList(o), false);
                }
            });
        }
        for (Addons.LocalFile file : locals)
            if (shown.add(file.docId)) {
                opts.add(file.label + "   ·   Opgeslagen ✓\n" + file.folder);
                acts.add(() -> Library.open(m, base));
            }
        if (library != null && (addons.isEmpty() || library.trouble() || library.busy())) {
            String state = library.state();
            if (library.busy()) {
                opts.add("Beschikbaarheid\n" + state);
                acts.add(() -> m.toast(state));
            } else if (library.canRetry()) {
                opts.add("Opnieuw controleren\n" + state);
                acts.add(() -> { library.check(); verversAddons(); });
            } else {
                opts.add("Downloads & bronnen\n" + state);
                acts.add(m::sourcesSettings);
            }
        }
        opts.add("Update- & DLC-map\n" + Addons.displayPath(m.prefs, base.system, Scene.displayTitle(base), ""));
        acts.add(() -> m.addonFolderSetup(base.system, this::openAddons));
    }
    private void downloadAddons(List<Addons.Offer> list, boolean includeBase) {
        if (list == null || list.isEmpty())
            return;
        String system = base.system;
        if (!Addons.supported(system) || !m.platformVisible(system)) {
            m.toast(m.platformReason(system));
            return;
        }
        if (DownloadMethod.strict(m.prefs) && (list.stream().anyMatch(o -> o.direct)
                || includeBase && unavailableRoute())) {
            m.toast(DownloadMethod.BLOCKED);
            return;
        }
        boolean needsTb = false;
        for (Addons.Offer o : list)
            if (!o.direct) {
                needsTb = true;
                break;
            }
        // the game itself goes along with the current method, which may need the account on its own
        if (includeBase && selected != null
                && (needsTorboxLogin() || DownloadMethod.needsAccount(DownloadMethod.current(m.prefs), selected, m.vault)))
            needsTb = true;
        if (needsTb && !m.vault.has(Vault.ACCOUNT)) {
            m.account(() -> {
                if (m.store == this)
                    downloadAddons(list, includeBase);
            });
            return;
        }
        if (includeBase && FolderMatch.needsChoice(m.prefs, system)) {
            QuickFolders.fix(m, system, () -> {
                if (m.store == this) downloadAddons(list, true);
            });
            return;
        }
        if (includeBase && !m.prefs.contains("map." + system) && !m.prefs.contains("map." + Systems.ROOT)) {
            QuickFolders.start(m, system, () -> {
                if (m.store == this)
                    downloadAddons(list, includeBase);
            });
            return;
        }
        boolean needUpd = false, needDlc = false;
        for (Addons.Offer o : list) {
            if (Addons.UPDATE.equals(o.kind)) needUpd = true;
            if (Addons.DLC.equals(o.kind)) needDlc = true;
        }
        final boolean reqUpd = needUpd, reqDlc = needDlc;
        android.content.Context app = m.getApplicationContext();
        m.doWork("Update- & DLC-map controleren…", Systems.label(system), () ->
                Addons.ready(app, m.prefs, system, reqUpd, reqDlc),
                ready -> {
                    if (ready) {
                        enqueueAddonsReady(list, includeBase);
                    } else {
                        m.addonFolderSetup(system, () -> enqueueAddonsReady(list, includeBase));
                    }
                });
    }
    private void enqueueAddonsReady(List<Addons.Offer> list, boolean includeBase) {
        if (m.store != this || Main.live != m)
            return;
        m.notificationOption(() -> {
            if (m.store != this || Main.live != m)
                return;
            List<DownloadQueue.Entry> orders = new ArrayList<>();
            boolean bezig = m.hasActiveDownload();
            String naam = "";
            if (includeBase && selected != null && !saved() && !assigned() && queuedEntry() == null) {
                String method = selected.gekozen && !DownloadMethod.isDirectSource(selected)
                        ? DownloadMethod.TORBOX : DownloadMethod.current(m.prefs);
                boolean approx = selected.blue != null || selected.hexrom != null
                        || selected.consoleroms != null || selected.retrostic != null || selected.ps2chd != null
                        || selected.offer != null;
                // a mirror left from an earlier choice must not come along
                BackgroundRunner.takePrefetchedMirror(base.key());
                orders.add(DownloadQueue.Entry.fromGame(selected, base.title, base.system, base.key(),
                        DownloadMethod.forOrder(m.prefs, method), approx, "", preference()));
                naam = Scene.displayTitle(base);
            }
            for (Addons.Offer o : list) {
                String qk = o.queueKey(base.key());
                if (!BackgroundRunner.isActiveKey(qk) && m.queueIndex(qk) < 0) {
                    orders.add(DownloadQueue.Entry.forAddon(base, o,
                            DownloadMethod.forOrder(m.prefs, o.direct ? DownloadMethod.DIRECT : DownloadMethod.TORBOX)));
                    naam = o.label;
                }
            }
            String label = naam;
            m.submitOrders(orders, added -> {
                if (added > 0) m.playSfx(SoundEngine.FAV_ON);
                if (added > 1 || added == 1 && orders.size() > 1)
                    m.toast(added + " bestanden in downloadwachtrij gezet ✓");
                else if (added == 1)
                    m.toast(label + (bezig ? " in wachtrij gezet ✓" : " gestart ✓"));
                if (m.store == this)
                    openAddons();
            });
        });
    }

    /** A local label can only become actionable after an exact match on its platform.
     * Never ask an account, probe a download host or silently pick a similarly named sequel. */
    void checkIndex() {
        if (pending != 0 || !base.offline || base.indexSource.isEmpty() || platformBlocked())
            return;
        if (!m.network.online()) {
            issue = "Geen netwerkverbinding. Je kunt je offline lijst gebruiken.";
            return;
        }
        Source source = m.sourceById(RomSources.id(base.indexSource));
        if (source == null || !source.builtinRomSite() || !m.enabled(source)
                || !RomSources.supported(source.type, base.system))
            return;
        tried = true;
        issue = "";
        missed.clear();
        int gen = ++request;
        pending++;
        m.async(() -> {
            List<Game> matched = new ArrayList<>();
            boolean failed = false;
            try {
                String term = searchQuery(base.title);
                if (term.isEmpty())
                    term = base.title;
                SourcePage page = SourcePage.read(m.net, source.type, term, Collections.singletonList(base.system),
                        SourcePage.FIRST, m.subPool);
                for (Game g : page.games)
                    if (indexMatch(base, g))
                        matched.add(g);
            } catch (Exception unavailable) {
                failed = true;
            }
            boolean error = failed;
            m.ui.post(() -> {
                if (m.store != this || gen != request || Main.live != m)
                    return;
                if (!m.sources.contains(source) || !m.enabled(source) || platformBlocked())
                    matched.clear();
                if (matched.isEmpty())
                    issue = error ? "Niet bereikbaar   ·   " + source.name : "Niet beschikbaar in je actieve bronnen.";
                result(matched, error ? source.name : null, gen);
                if (selected != null && selected.blue != null)
                    loadBlueDetails();
            });
        });
    }
    static boolean indexMatch(Game label, Game hit) {
        return hit != null && !label.indexSource.isEmpty() && hit.available() && !hit.offline && !hit.unsupported()
                && label.system.equals(hit.system) && label.groep().equals(hit.groep())
                && label.indexSource.equals(sourceTypeOf(hit));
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
    /** The names of the files on the receipt, and of the folders they stand in. */
    private final Set<String> bonNamen = new LinkedHashSet<>();
    /** The release he asked for last on this page, and the receipt of that moment. */
    private Game besteld;
    private String bonToen = "";
    void readReceipt() {
        String record = m.prefs.getString("local:" + base.key(), "");
        if (record.equals(receipt))
            return;
        receipt = record;
        savedFolder = "Op apparaat";
        savedFile = "";
        bonNamen.clear();
        for (String id : OwnedRoms.bonBestanden(record)) {
            String[] deel = id.split("/");
            for (int i = Math.max(0, deel.length - 2); i < deel.length; i++)
                bonNamen.add(deel[i]);
        }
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
    private boolean noDirectNoReserve() {
        return !DownloadMethod.strict(m.prefs) && selected != null && !selected.gekozen && selected.blue != null && mirrorChecked
                && preResolvedMirror == null && !DownloadMethod.torboxReserve(m.prefs);
    }
    boolean needsTorboxLogin() {
        if (selected == null)
            return false;
        if (selected.gekozen && !DownloadMethod.isDirectSource(selected))
            return !m.vault.has(Vault.ACCOUNT);
        String method = DownloadMethod.current(m.prefs);
        if (DownloadMethod.needsAccount(method, selected, m.vault))
            return true;
        return selected.blue != null && mirrorChecked && preResolvedMirror == null
                && DownloadMethod.torboxReserve(m.prefs) && !m.vault.has(Vault.ACCOUNT);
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
        if (needsTorboxLogin())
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
            if (matches(qe))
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
            if (matches(qe))
                return rank;
        }
        return -1;
    }
    String downloadSubtitle() {
        if (assigned()) {
            BackgroundRunner.Active bg = BackgroundRunner.active;
            if (bg != null && matches(bg.entry))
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
                    : BackgroundRunner.waitsForInternet(m) ? BackgroundRunner.WAITS_FOR_INTERNET
                    : "Wachtrij #" + Math.max(1, rank) + " · start automatisch op de achtergrond";
        }
        if (saved()) {
            OwnedRoms.Entry oe = ownedEntry();
            return oe != null && !m.local.contains(base.key())
                    ? "Gevonden in " + oe.folder : destination();
        }
        if (unavailableRoute())
            return DownloadMethod.BLOCKED;
        if (selected != null) {
            if (needsRegionChoice())
                return areaLabel(preference()) + " · " + (sourceSearched
                        ? "Deze uitgave niet gevonden · kies een ander bestand."
                        : otherFailedCount > 0 ? "Beschikbaarheid nog niet bevestigd" : "Beschikbaarheid controleren");
            boolean tbReserve = DownloadMethod.torboxReserve(m.prefs);
            boolean hasTb = DownloadMethod.hasAnyCloud(m.vault);
            String via;
            if (selected.ref != null) {
                via = "Via Mijn TorBox";
            } else if (DownloadMethod.strict(m.prefs)) {
                via = hasTb ? "Via TorBox" : "TorBox koppelen";
            } else if (DownloadMethod.isDirectSource(selected)) {
                if (!selected.gekozen && isTier2Direct(selected) && preResolvedMirror != null) {
                    long pBytes = preResolvedMirror.probeBytes();
                    String sz = pBytes > 0L ? " · " + Main.maat(pBytes) : "";
                    via = "Direct Turbo · Via " + preResolvedMirror.sourceName + sz
                            + (preResolvedMirror.vreemd ? " · andere regio" : "");
                } else {
                    via = "Direct Turbo · Via " + provider(selected);
                }
            } else if (selected.blue != null) {
                if (selected.gekozen) {
                    via = hasTb ? "Via BlueRoms · TorBox" : "Via BlueRoms · TorBox koppelen";
                } else if (preResolvedMirror != null) {
                    long pBytes = preResolvedMirror.probeBytes();
                    String sz = pBytes > 0L ? " · " + Main.maat(pBytes) : "";
                    via = "Direct Turbo · Via " + preResolvedMirror.sourceName + sz
                            + (preResolvedMirror.vreemd ? " · andere regio" : "");
                } else if (mirrorSearching) {
                    via = "Direct Turbo · snelste bron zoeken…";
                } else if (mirrorChecked) {
                    via = tbReserve && hasTb
                            ? "Via BlueRoms · TorBox (reserve)"
                            : !tbReserve
                                    ? "Geen directe spiegel · zet bron of reserve aan"
                                    : "Geen directe spiegel · koppel TorBox";
                } else {
                    via = tbReserve && hasTb
                            ? "Direct Turbo · snelste bron (TorBox reserve)"
                            : "Direct Turbo · snelste bron";
                }
            } else if (selected.gekozen) {
                via = hasTb ? "Via " + provider(selected) + " · TorBox"
                        : "Via " + provider(selected) + " · TorBox koppelen";
            } else {
                String badge = tbReserve && hasTb ? "Direct / TorBox" : "Direct Turbo";
                via = "Via " + provider(selected) + " · " + badge;
            }
            if (selected.gekozen || preference() != RegionPref.AUTO || !selected.variant.isEmpty()) {
                String area = releaseRegion(selected);
                if (!area.isEmpty())
                    via = area + " · " + via;
            }
            if (needsTorboxLogin() && !via.contains("koppel TorBox") && !via.contains("TorBox koppelen"))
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
            if (bg != null && matches(bg.entry))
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
            return gelukt ? "Download gelukt!" : !haaltAndere() ? IN_BIEB : issue.isEmpty() ? "Andere versie ophalen" : "Probeer opnieuw";
        if (platformBlocked())
            return "Platform verborgen";
        if (unsupportedBlue())
            return "Alleen info";
        if (unavailableRoute())
            return "Downloads & bronnen";
        if (needsRegionChoice() && (sourceSearched || otherFailedCount != 0))
            return "Kies bestand";
        if (selected != null) {
            return !issue.isEmpty() ? "Probeer opnieuw"
                    : noDirectNoReserve() ? "Downloads & bronnen"
                    : needsTorboxLogin() ? "Inloggen & Download"
                    : m.hasActiveDownload() ? "In wachtrij zetten"
                    : "Download";
        }
        if (blueLoading)
            return "Spelgegevens laden…";
        if (pending > 0)
            return "Bronnen zoeken…";
        if (!offers.isEmpty())
            return explicitEdition ? "Andere bestanden" : "Download";
        if (!base.indexSource.isEmpty())
            return "Beschikbaarheid controleren";
        if (base.offline)
            return "Bronnen verversen";
        if (hasSources() && !tried)
            return "Zoek in bronnen";
        return "Alleen info";
    }
    static String provider(Game g) {
        return g.ref != null ? "Mijn TorBox" : g.source;
    }
    String message() {
        if (assigned()) {
            BackgroundRunner.Active bg = BackgroundRunner.active;
            if (bg != null && matches(bg.entry))
                return bg.methodBadge + " · " + bg.sourceUsed + " · actief op de achtergrond";
            return m.job != null && m.job.retry ? m.job.status : "Bekijk je download of stop de overdracht.";
        }
        if (queuedEntry() != null)
            return downloadSubtitle();
        if (saved())
            return destination() + "\n" + fileLine();
        if (platformBlocked())
            return m.platformReason(base.system) + " Tik om Zichtbare platformen te openen.";
        if (unsupportedBlue())
            return "Nog geen ondersteund opslagformaat voor " + Systems.label(base.system) + ".";
        if (unavailableRoute())
            return DownloadMethod.BLOCKED;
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
            return explicitEdition
                    ? "Deze uitgave niet gevonden · kies een ander bestand."
                    : "Controleer de uitgave voordat je downloadt.";
        if (!base.indexSource.isEmpty())
            return "Lokale zoekresultaten" + (base.indexStamp > 0 ? " · " + Offline.age(base.indexStamp) : "");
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
        return uitgaveNaam(selected) + Main.size(selected.bytes);
    }
    boolean hasOtherFiles() {
        return !platformBlocked() && !unsupportedBlue() && (!base.offline || !offers.isEmpty())
                && (chosen || !offers.isEmpty() || base.guide || library != null && hasSources());
    }
    /** Show a total only once the detail lists have been checked. The shelf can
     * contain eight direct files plus several title pages with many more files. */
    String otherHeading() {
        int count = fileCount();
        return sourceSearched && count > 1 ? "Andere bestanden · " + count : "Andere bestanden";
    }

    String otherLabel() {
        if (pending > 0)
            return "Bronnen zoeken…\nBeschikbare bronnen worden gecontroleerd.";
        return otherHeading() + (fileCount() > 1
                ? "\nKies een andere bron, regio of versie."
                : "\nZoek andere bronnen, regio's of versies.");
    }
    /** Opens the page of a game that comes from a list of files instead of the shelf. */
    static void bekijk(Main m, Game g) {
        // no BlueRoms offer without an identity, and no empty details: the page then looks the game up itself
        if (g.blue != null && (g.blue.identity == null || g.blue.identity.isEmpty())) {
            Game kaal = new Game(g.title, g.system, g.source);
            kaal.file = g.file;
            kaal.bytes = g.bytes;
            kaal.picture = g.picture;
            g = kaal;
        } else if (g.blue != null && g.blue.details != null && g.blue.details.developer.isEmpty()
                && g.blue.details.files.isEmpty() && g.blue.details.screenshots.isEmpty()) {
            Game vers = new Game(g.title, g.system, g.source);
            vers.file = g.file;
            vers.bytes = g.bytes;
            vers.picture = g.picture;
            vers.blue = new BlueRoms.Offer(g.title, g.system, g.blue.download, g.blue.identity, g.picture, g.blue.date, g.blue.score, g.bytes);
            g = vers;
        }
        new Store(m, singleGroup(g)).open();
    }
    void alternatives() {
        openOtherFiles();
    }
    String lastEnvSig = "";
    void refresh() {
        if (!visible()) {
            verversAddons();
            return;
        }
        refreshAddons();
        boolean wantAddons = hasAddonSection();
        boolean addAlt = alternatives == -1 && hasOtherFiles();
        boolean addAddons = addonsIndex == -1 && wantAddons;
        if (addAlt || addAddons) {
            // a new page would close the photos; MediaLightbox calls again when they are shut
            if (m.lightbox != null)
                return;
            show();
            return;
        }
        String state = button() + "\n" + message();
        String other = otherLabel();
        String addonsStr = addonsIndex >= 0 && wantAddons ? addonsLabel() : "";
        String envSig = m.storageWarning(edition) + "|" + edition.bytes + "|" + edition.file
                + "|" + edition.region + "|" + edition.version + "|" + Main.genreOf(edition)
                + "|" + (Fotos.van(edition) != null) + "|" + addonsStr
                + "|" + downloadSubtitle() + "|" + issue;
        boolean labelsSame = state.equals(labels.get(0))
                && (alternatives == -1 || other.equals(labels.get(alternatives)))
                && (addonsIndex == -1 || addonsStr.equals(labels.get(addonsIndex)));
        boolean envSame = envSig.equals(lastEnvSig);
        if (labelsSame && envSame)
            return;
        lastEnvSig = envSig;
        if (!labelsSame) {
            labels.set(0, state);
            if (alternatives >= 0)
                labels.set(alternatives, other);
            if (addonsIndex >= 0 && addonsIndex < labels.size() && !addonsStr.isEmpty())
                labels.set(addonsIndex, addonsStr);
            BaseAdapter base = SoloPage.unwrap(dialog.getListView());
            if (base != null)
                base.notifyDataSetChanged();
        }
        SoloPage page = SoloPage.get(dialog);
        if (page != null) {
            if (page.detail != null)
                page.detail.bind();
            // the ruler, error notes and the button at the foot stay in sight while the rows are scrolled away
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
        if (m.store != null && m.store != this) {
            m.store.cancelMirrorPrefetch();
            m.store.stopLookup();
        }
        m.store = this;
        if (library != null)
            library.check();
        if (library == null || group.choices.stream().noneMatch(g -> g.blue != null))
            loadBlueDetails();
        if (library == null && selected == null && !saved() && !platformBlocked()) {
            if (!base.indexSource.isEmpty()) {
                if (m.network.online())
                    checkIndex();
            } else if (m.links.auto())
                query();
        }
        availability();
        show();
        warmPreference();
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
        refreshAddons();
        boolean eerder = !labels.isEmpty();
        int oudAlt = alternatives, oudAddons = addonsIndex;
        // the page before stays on the glass until this one is drawn: a tap there with other rows under it crashes the list
        labels = new ArrayList<>();
        actions = new ArrayList<>();
        final List<Runnable> doen = actions;
        action(button() + "\n" + message(), this::primary);
        alternatives = -1;
        addonsIndex = -1;
        infoIndex = -1;
        if (hasOtherFiles()) {
            alternatives = labels.size();
            action(otherLabel(), this::alternatives);
        }
        if (hasAddonSection()) {
            addonsIndex = labels.size();
            action(addonsLabel(), this::openAddons);
        }
        // the page under the hinge has a button for this; everywhere else this row is the one way to it
        if (!m.dual() || m.swapped) {
            infoIndex = labels.size();
            action("Spelinfo\nBekijk foto's, details en bestanden.", this::infoDetails);
        }
        // Favourite stands once: the heart at the top right, with its own key
        action("ROM-map & opties\n" + Systems.path(m.prefs, base.system)
                + " · " + (Systems.keep(m.prefs, base.system) ? "ZIP bewaren" : "ZIP uitpakken"), this::info);
        if (eerder)
            houdPlek(oudAlt == -1 && alternatives >= 0, oudAddons == -1 && addonsIndex >= 0);
        dialog = m.choices(Scene.displayTitle(edition), edition, labels, Collections.emptySet(),
                i -> doen.get(i).run(), this::show);
        final AlertDialog blad = dialog;
        android.widget.ListView lv = dialog.getListView();
        if (lv != null) {
            final Nav.Page storePage = m.nav.page;
            lv.setOnItemClickListener((av, view, idx, id) -> {
                if (m.current != blad || idx < 0 || idx >= doen.size())
                    return;
                long tok = m.sound != null ? m.sound.lastPlayToken() : 0L;
                m.nav.selected(storePage, idx, i -> doen.get(i).run());
                if (m.sound != null && m.sound.lastPlayToken() == tok)
                    m.playSfx(SoundEngine.SELECT);
            });
        }
        if (preResolvedMirror != null
                && (android.os.SystemClock.elapsedRealtime() - preResolvedAtMs >= MIRROR_CACHE_TTL_MS
                        || !isMirrorHealthy(preResolvedMirror))) {
            preResolvedMirror = null;
            preResolvedAtMs = 0L;
            mirrorChecked = false;
        }
        if (!mirrorChecked && !mirrorSearching && preResolvedMirror == null)
            startMirrorPrefetch();
    }
    /** Rows came in above the others: the cursor and the Duo tile stay on the same thing. */
    private void houdPlek(boolean altErbij, boolean addonsErbij) {
        if (!altErbij && !addonsErbij)
            return;
        int addonsOp = alternatives >= 0 ? 2 : 1;
        lastDuoSlot = verschoven(lastDuoSlot, altErbij, addonsErbij, addonsOp);
        // the page Nav.begin() is about to take the row from
        Nav.Page page = m.nav.restoring;
        if (page == null)
            for (page = m.nav.parent(); page != null; page = page.parent)
                if ("Spel".equals(page.label) && page.gameKey.equals(base.key()))
                    break;
        if (page != null)
            page.row = verschoven(page.row, altErbij, addonsErbij, addonsOp);
    }
    static int verschoven(int rij, boolean altErbij, boolean addonsErbij, int addonsOp) {
        if (altErbij && rij >= 1)
            rij++;
        if (addonsErbij && rij >= addonsOp)
            rij++;
        return rij;
    }
    /** False when a screen came or went: the open page then has a row it no longer needs, or misses one. */
    boolean passend() {
        return infoIndex >= 0 == (!m.dual() || m.swapped);
    }
    void info() {
        m.store = this;
        m.platforms.details(base.system);
    }
    void infoDetails() {
        GameInfo.open(m, this);
    }
    void connect() {
        infoDetails();
    }
    private static String uitgaveNaam(Game g) {
        return !g.file.isEmpty() ? g.file : g.edition != null && !g.edition.isEmpty() ? g.edition : g.title;
    }
    /** Is a release picked by hand another file than the one that is there, such as disc 2? Then both can stand side by side. */
    static boolean andereUitgave(Game g, String aanwezig) {
        // a source that does not name its file can only be recognised by its title
        if (g.file.isEmpty() && (g.edition == null || g.edition.isEmpty()) && !g.title.isEmpty()
                && OwnedRoms.titleKey(g.title).equals(OwnedRoms.titleKey(aanwezig)))
            return false;
        String nieuw = normalize(uitgaveNaam(g).replaceFirst("(?i)\\.(?:[a-z0-9]{2,4})$", "")), oud = normalize(aanwezig);
        return !oud.isEmpty() && !nieuw.isEmpty() && !oud.startsWith(nieuw);
    }
    /** What every page says of a game that is there already; the button leads to it. */
    static final String IN_BIEB = "Staat in Bibliotheek";
    /** The game is there, and he picked another release of it by hand. */
    boolean haaltAndere() {
        if (selected == null || !selected.gekozen || platformBlocked() || unsupportedBlue())
            return false;
        Set<String> aanwezig = new LinkedHashSet<>();
        if (m.local.contains(base.key())) {
            readReceipt();
            // what came in since he asked for it is this very release, whatever its file is called
            if (selected == besteld && !receipt.equals(bonToen))
                return false;
            aanwezig.addAll(bonNamen);
        }
        OwnedRoms.Entry oe = ownedEntry();
        if (oe != null) {
            aanwezig.add(oe.name);
            for (android.net.Uri u : oe.extraDocUris)
                aanwezig.add(String.valueOf(u.getLastPathSegment()).replaceFirst(".*/", ""));
        }
        for (String naam : aanwezig)
            if (!andereUitgave(selected, naam))
                return false;
        return !aanwezig.isEmpty();
    }
    void primary() {
        if (openExisting()) {
            return;
        } else if (saved()) {
            // saving over a stored file is refused, so the way to change it is its row in the Bibliotheek
            if (gelukt || !haaltAndere())
                Library.open(m, base);
            else
                m.confirm("Andere versie ophalen", fileLine() + "\nstaat al in je ROM-map.\n\nErbij komt:\n" + uitgaveNaam(selected),
                        "Toch downloaden", () -> {
                            issue = "";
                            beginForSelected();
                        });
        } else if (platformBlocked()) {
            m.platforms.visibleMenu("");
        } else if (unsupportedBlue()) {
            m.confirm("Alleen informatie",
                    "Voor " + Systems.label(base.system) + " is nog geen ondersteunde systeemmap "
                            + "of opslagformaat ingesteld.",
                    "Sluiten", () -> {});
        } else if (unavailableRoute()) {
            m.sourcesSettings();
        } else if (selected != null) {
            if (needsRegionChoice()) {
                findFiles(true);
                return;
            }
            if (noDirectNoReserve()) {
                m.sourcesSettings();
                return;
            }
            issue = "";
            beginForSelected();
        } else if (pending > 0)
            show();
        else if (!offers.isEmpty()) {
            if (explicitEdition) {
                openOtherFiles();
            } else {
                select(offers.get(0));
                selected.gekozen = false;
                issue = "";
                beginForSelected();
            }
        } else if (!base.indexSource.isEmpty()) {
            checkIndex();
            refresh();
        } else if (base.offline) {
            if (dialog != null && dialog.isShowing())
                dialog.dismiss();
            // back at the same game when the list is in
            m.restore = m.game() == null ? "" : m.game().key();
            m.refreshCatalogues();
        } else if (!nothingFound() && hasSources()) {
            query();
            show();
        } else
            connect();
    }
    static String verifiedHash(Game reference, String system) {
        if (reference == null || !reference.guide || !reference.sha1.matches("(?i)[0-9a-f]{40}")
                || reference.file.isEmpty() || Systems.ext(reference.file).matches("zip|7z|cue|gdi")
                || !Systems.fits(system, reference.file))
            return "";
        return reference.sha1;
    }

    void beginForSelected() {
        if (selected == null)
            return;
        if (needsRegionChoice()) {
            findFiles(true);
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
        if (g == null) return "";
        if (g.offer != null) return g.offer.type;
        if (g.blue != null) return BlueRoms.TYPE;
        if (g.hexrom != null) return HexRom.TYPE;
        if (g.consoleroms != null) return ConsoleRoms.TYPE;
        if (g.retrostic != null) return Retrostic.TYPE;
        if (g.ps2chd != null) return Ps2Chd.TYPE;
        return "";
    }

    /** File counts exclude unexpanded title pages and guide-only references. */
    int fileCount() {
        int n = 0;
        for (Game g : offers)
            if (!ReleaseFiles.parent(g))
                n++;
        return n;
    }

    private boolean needsRegionChoice() {
        return selected != null && !selected.gekozen && preference() != RegionPref.AUTO
                && (selected.offer != null || selected.blue != null || base.guide || !base.indexSource.isEmpty())
                && (!RegionPref.confirmed(selected, preference())
                        || !Uitgave.past(base.title, Uitgave.naam(selected)));
    }

    private ReleaseLookup lookup() {
        for (Game g : new ArrayList<>(offers))
            if (g.blue != null && g.blue.details != null && g.file.isEmpty())
                add(g);
        if (lookup != null && !lookup.applied)
            return lookup;
        List<Source> sources = new ArrayList<>();
        if (!sourceSearched && !platformBlocked() && (!base.offline || !offers.isEmpty()))
            for (Source s : new ArrayList<>(m.sources))
                if (s.builtinRomSite() && m.enabled(s) && !searchedTypes.contains(s.type)
                        && (!DownloadMethod.strict(m.prefs) || BlueRoms.TYPE.equals(s.type))
                        && RomSources.supported(s.type, base.system))
                    sources.add(s);
        // The known title should not be waiting behind four unrelated searches.
        String first = sourceTypeOf(selected);
        Set<String> known = new HashSet<>();
        for (Game g : offers)
            if (ReleaseFiles.parent(g))
                known.add(g.offer.type);
        sources.sort(Comparator.comparingInt(s -> s.type.equals(first) ? 0 : known.contains(s.type) ? 1 : 2));
        return lookup = new ReleaseLookup(this, sources, INTERACTIVE_POOL);
    }

    void stopLookup() {
        ReleaseLookup busy = lookup;
        if (busy != null && !busy.applied) {
            lookup = null;
            m.async(busy::stop);
        }
    }

    private boolean checkOnOpen() {
        if (selected == null || selected.gekozen || explicitEdition || preference() == RegionPref.AUTO)
            return false;
        if (needsRegionChoice())
            return true;
        // A matching file at another site does not mean all the title rows have been seen.
        // An unexpanded page can also have a pure USA edition before a mixed USA/Australia file.
        for (Game g : offers)
            if (ReleaseFiles.parent(g))
                return true;
        return false;
    }

    /** A preference is checked in the background on the open public store page only.
     * Opening the file picker while this runs shares the requests and the time budget. */
    private void warmPreference() {
        if (warmed || choosingFiles || sourceSearched || !checkOnOpen() || library != null
                || base.guide || sourceTypeOf(selected).isEmpty() || m.net.transport != Net.HTTPS)
            return;
        warmed = true;
        m.ui.postDelayed(() -> {
            if (m.store != this || !visible() || choosingFiles || assigned() || saved() || queuedEntry() != null
                    || !checkOnOpen() || platformBlocked() || !m.network.online())
                return;
            ReleaseLookup active = lookup();
            m.async(() -> {
                active.await();
                m.ui.post(() -> {
                    if (m.store == this && Main.live == m && visible() && !choosingFiles
                            && active == lookup && !assigned() && queuedEntry() == null) {
                        mergeFiles(active);
                        refresh();
                    }
                });
            });
        }, 240L);
    }

    private void mergeFiles(ReleaseLookup active) {
        if (active.applied || active != lookup)
            return;
        active.applied = true;
        otherFailedCount = 0;
        for (ReleaseLookup.Result result : active.results) {
            Source source = result.source;
            if (!m.sources.contains(source) || !m.enabled(source) || platformBlocked())
                continue;
            synchronized (result) {
                // A retry can replace a page, including rows which have been removed
                // since the first read. Keep other sources and failed pages untouched.
                if (!result.expanded.isEmpty()) {
                    expandedPages.putAll(result.expanded);
                    offers.removeIf(g -> !g.variant.isEmpty() && result.expanded.containsKey(ReleaseFiles.pageKey(g))
                            && seen.remove("row:" + g.variant));
                }
                if (result.error)
                    otherFailedCount++;
                else
                    searchedTypes.add(source.type);
                for (Game g : result.files)
                    add(g);
            }
        }
        sourceSearched = otherFailedCount == 0;
        offers.removeIf(g -> ReleaseFiles.parent(g) && expandedPages.containsKey(ReleaseFiles.pageKey(g))
                || !g.variant.isEmpty() && !m.prefs.getBoolean("on." + RomSources.id(g.offer.type), true));
        if (selected != null && !selected.variant.isEmpty() && !selected.gekozen && !offers.contains(selected)) {
            Game original = expandedPages.get(ReleaseFiles.pageKey(selected));
            if (original != null) {
                selected = edition = original;
                if (visible())
                    m.currentGame = original;
            }
        }
        int pref = preference();
        offers.sort(offerOrder(base.title, pref));
        if (selected != null && selected.gekozen || explicitEdition || saved())
            return;
        for (Game g : offers) {
            if (ReleaseFiles.parent(g) || !RegionPref.confirmed(g, pref)
                    || !base.system.equals(g.system) || !Uitgave.past(base.title, Uitgave.naam(g)))
                continue;
            if (g != selected)
                select(g);
            return;
        }
    }

    void openOtherFiles() {
        findFiles(false);
    }

    private void findFiles(boolean autoDownload) {
        if (choosingFiles || platformBlocked())
            return;
        m.store = this;
        ReleaseLookup active = lookup();
        if (active.empty()) {
            finishFiles(active, autoDownload);
            return;
        }
        choosingFiles = true;
        m.doWork("Andere bestanden zoeken…", Scene.displayTitle(base), false, () -> {
            active.await();
            return active;
        }, done -> {
            choosingFiles = false;
            finishFiles(done, autoDownload);
        }, () -> choosingFiles = false);
    }

    private void finishFiles(ReleaseLookup active, boolean autoDownload) {
        if (Main.live != m || m.store != this || lookup != active || platformBlocked())
            return;
        mergeFiles(active);
        if (autoDownload && selected != null && !needsRegionChoice() && !selected.gekozen
                && !ReleaseFiles.parent(selected) && !saved()) {
            issue = "";
            beginForSelected();
            return;
        }
        if (autoDownload && needsRegionChoice())
            m.toast(RegionPref.shortLabel(preference()) + " · Deze uitgave niet gevonden · kies een ander bestand.");
        showOtherFiles();
    }

    static String areaLabel(int pref) {
        return pref == RegionPref.USA ? "USA" : RegionPref.shortLabel(pref);
    }

    static String releaseRegion(Game g) {
        String region = ReleaseFiles.region(g.file);
        if ("—".equals(region))
            region = g.region;
        if (region == null || region.isEmpty() || region.equals("—")) {
            String name = !g.file.isEmpty() ? g.file : !g.edition.isEmpty() ? g.edition : g.title;
            region = ReleaseFiles.region(name);
        }
        return "—".equals(region) ? "" : region;
    }

    void showOtherFiles() {
        m.store = this;
        List<Game> list = new ArrayList<>();
        for (Game g : offers)
            if (!ReleaseFiles.parent(g))
                list.add(g);
        int pref = preference();
        list.sort(offerOrder(base.title, pref));
        if (base.guide && group.choices.size() > 1) {
            Set<Game> covered = new HashSet<>();
            for (Game o : list) {
                Game id = identified(o);
                if (id != null)
                    covered.add(id);
            }
            for (Game v : group.choices)
                if (!covered.contains(v) && !list.contains(v))
                    list.add(v);
        }
        if (list.isEmpty()) {
            m.toast(otherFailedCount > 0
                    ? "Bronnen reageerden niet · probeer opnieuw."
                    : "Geen andere bestanden gevonden.");
            show();
            return;
        }
        if (otherFailedCount > 0) {
            m.toast(otherFailedCount == 1
                    ? "1 bron reageerde niet · open opnieuw voor nieuwe poging"
                    : otherFailedCount + " bronnen reageerden niet · open opnieuw voor nieuwe poging");
        }
        // Keep the preferred region visible even after a short notice has disappeared.
        int matches = 0;
        for (Game g : list)
            if (g.available() && RegionPref.confirmed(g, pref))
                matches++;
        missingRegion = pref != RegionPref.AUTO && matches == 0;
        fileHint = pref == RegionPref.AUTO ? "" : T.ui(areaLabel(pref)) + (matches > 0
                ? " × " + matches : otherFailedCount > 0 ? " · ?" : " · " + T.ui("niet beschikbaar"));
        fileGroups = Editions.group(list);
        showReleaseRows(fileGroups, false);
    }

    private void showLocations(List<Game> choices) {
        List<List<Game>> locations = new ArrayList<>();
        for (Game g : choices)
            locations.add(Collections.singletonList(g));
        showReleaseRows(locations, true);
    }

    private void showReleaseRows(List<List<Game>> groups, boolean locations) {
        List<String> rows = new ArrayList<>();
        List<Game> list = new ArrayList<>();
        int pref = preference();
        for (List<Game> files : groups) {
            Game g = files.get(0);
            list.add(g);
            if (!g.available()) {
                String label = !g.edition.isEmpty() ? g.edition : g.title;
                rows.add(label + "\nUitgave" + (g.file.isEmpty() ? "" : " · " + g.file) + Main.size(g.bytes));
                continue;
            }
            boolean more = files.size() > 1;
            LinkedHashSet<String> sites = new LinkedHashSet<>();
            for (Game site : files)
                sites.add(provider(site));
            String src = more ? files.size() + " × " + String.join(" / ", sites) : provider(g);
            String name = uitgaveNaam(g);
            String area = releaseRegion(g);
            String fmt = !g.variantFormat.isEmpty() ? g.variantFormat
                    : g.ps2chd != null ? "CHD" : ReleaseFiles.formatOf(g.file);
            String sz = Main.maat(g.bytes).replace(' ', '\u00a0');
            // Put distinguishing details first. Long names used to hide the region
            // and format after an ellipsis, especially on the lower screen.
            List<String> bits = new ArrayList<>();
            if (!area.isEmpty())
                bits.add(area);
            else if (pref != RegionPref.AUTO)
                bits.add(T.ui("Regio") + " ?");
            if (!more)
                bits.add(src);
            if (!fmt.isEmpty())
                bits.add(fmt);
            if (!g.version.isEmpty() && !fmt.contains(g.version))
                bits.add(g.version);
            if (more)
                bits.add(src + "  ›");
            else if (!sz.isEmpty())
                bits.add(sz);
            String head = String.join(" · ", bits);
            String detail = name;
            if (!more && !DownloadMethod.isDirectSource(g) && g.ref == null)
                detail = (DownloadMethod.hasAnyCloud(m.vault) ? "via TorBox" : "TorBox koppelen") + " · " + detail;
            if (!exact(g))
                detail += "\nSysteem niet bevestigd. Controleer of dit " + base.system + " is.";
            rows.add(head + "\n" + detail);
        }
        m.choices(locations ? "Kies bron" : "Andere bestanden", edition, rows, Collections.emptySet(), n -> {
            List<Game> files = groups.get(n);
            if (files.size() > 1)
                showLocations(files);
            else
                pickOtherFile(files.get(0));
        }, () -> showReleaseRows(groups, locations));
        m.versions = list;
    }
    void pickOtherFile(Game picked) {
        if (picked == null)
            return;
        if (!picked.available()) {
            edition = picked;
            explicitEdition = true;
            zelfdeHoes();
            Game match = matchingExplicitOffer();
            if (match != null) {
                picked = match;
            } else {
                selected = null;
                chosen = false;
                blueLoading = false;
                blueDetailsGen++;
                cache = "";
                cacheHit = null;
                issue = "";
                cancelMirrorPrefetch();
                if (hasSources())
                    query();
                show();
                return;
            }
        } else {
            explicitEdition = false;
        }
        for (Game o : offers)
            o.gekozen = false;
        picked.gekozen = true;
        cancelMirrorPrefetch();
        preResolvedMirror = null;
        preResolvedAtMs = 0L;
        mirrorChecked = false;
        BackgroundRunner.takePrefetchedMirror(base.key());
        select(picked);
        if (openExisting()) {
            return;
        }
        if (saved()) {
            if (haaltAndere()) {
                m.confirm("Andere versie ophalen",
                        fileLine() + "\nstaat al in je ROM-map.\n\nErbij komt:\n" + uitgaveNaam(selected),
                        "Toch downloaden", () -> {
                            issue = "";
                            beginForSelected();
                        });
            } else {
                m.toast("Staat al in je ROM-map");
                Library.open(m, base);
            }
            return;
        }
        issue = "";
        beginForSelected();
    }
    void begin(String system) {
        if (m.store != this)
            return;
        if (openExisting()) {
            return;
        }
        if (unavailableRoute()) {
            m.toast(DownloadMethod.BLOCKED);
            return;
        }
        String method = selected != null && selected.gekozen && !DownloadMethod.isDirectSource(selected)
                ? DownloadMethod.TORBOX : DownloadMethod.current(m.prefs);
        if (needsTorboxLogin()) {
            m.account(() -> {
                if (m.store == this && m.vault.has(Vault.ACCOUNT))
                    begin(system);
            });
            return;
        }
        if (!Systems.hasFolder(system) || !m.platformVisible(system)) {
            issue = m.platformReason(system);
            show();
            return;
        }
        if (FolderMatch.needsChoice(m.prefs, system)) {
            QuickFolders.fix(m, system, () -> {
                if (m.store == this) {
                    if (FolderMatch.needsChoice(m.prefs, system)) show();
                    else begin(system);
                }
            });
            return;
        }
        if (!m.prefs.contains("map." + system) && !m.prefs.contains("map." + Systems.ROOT)) {
            QuickFolders.start(m, system, () -> {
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
        lastDuoSlot = 0;
        besteld = selected;
        bonToen = m.prefs.getString("local:" + base.key(), "");
        // Pin only a single-file reference from the identified edition. A ZIP/7Z has a different hash.
        String romSha1 = identified(selected) == edition ? verifiedHash(edition, system) : "";
        boolean approx = selected.blue != null || selected.hexrom != null
                || selected.consoleroms != null || selected.retrostic != null || selected.ps2chd != null
                || selected.offer != null;
        // only the mirror found for this choice may go along; a manually pinned choice from Andere bestanden NEVER gets replaced
        BackgroundRunner.takePrefetchedMirror(base.key());
        if (!DownloadMethod.strict(m.prefs) && preResolvedMirror != null
                && !selected.gekozen && selected.variant.isEmpty() && preference() == RegionPref.AUTO
                && android.os.SystemClock.elapsedRealtime() - preResolvedAtMs < MIRROR_CACHE_TTL_MS
                && isMirrorHealthy(preResolvedMirror))
            BackgroundRunner.putPrefetchedMirror(base.key(), preResolvedMirror, preResolvedAtMs);
        // If another download is active -> ALWAYS enqueue cleanly into persistent DownloadQueue!
        if (m.hasActiveDownload()) {
            int pos = m.enqueueDownload(selected, base.title, system, base.key(), method, approx, romSha1);
            if (pos < 0) return;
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
                if (m.enqueueDownload(selected, base.title, system, base.key(), method, approx, pinnedSha1) < 0)
                    return;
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
