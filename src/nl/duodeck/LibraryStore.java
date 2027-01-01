package nl.duodeck;

import static nl.duodeck.Catalog.*;
import java.util.*;

/** Restore the actual shop group when entering from a local game. Library metadata does
 * not include an offer list. It must not be used as evidence that an expansion is absent. */
final class LibraryStore {
    private final Store store;
    private final Main m;
    private int generation, outstanding;
    private final Set<String> failed = new LinkedHashSet<>();
    private boolean checked;
    private final Map<String, List<Addons.Offer>> loaded = new LinkedHashMap<>();

    private LibraryStore(Store page) {
        store = page;
        m = page.m;
    }

    private static boolean sameGame(Game game, Game candidate) {
        return game.system.equals(candidate.system) && !candidate.offline && !candidate.unsupported()
                && (game.groep().equals(candidate.groep()) || Store.sameTitleMatch(game, candidate));
    }

    private static boolean allowed(Main m, Game candidate) {
        String type = Store.sourceTypeOf(candidate);
        if (!type.isEmpty()) {
            for (Source source : m.sources)
                if (type.equals(source.type) && m.enabled(source))
                    return true;
            return false;
        }
        if (candidate.ref != null)
            return m.libraryEnabled();
        if (candidate.indexer != null) {
            for (Source s : m.sources)
                if (candidate.indexer.sourceId.equals(s.id) && m.enabled(s))
                    return true;
            return false;
        }
        return true;
    }

    static Group group(Main m, Game game) {
        Group group = new Group();
        Set<Game> included = Collections.newSetFromMap(new IdentityHashMap<>());
        String key = game.groep();
        // Keep the shelf order and every edition of the matching game, including siblings
        // from the live feed when a filter leaves just one visible on the shelf.
        for (Group shelf : m.rows)
            if (!shelf.choices.isEmpty() && shelf.first().groep().equals(key)) {
                for (Game g : shelf.choices)
                    if (!g.offline && g.system.equals(game.system) && allowed(m, g) && included.add(g))
                        group.choices.add(g);
                break;
            }
        for (List<Game> feed : m.feeds.values())
            for (Game g : feed)
                if (g.system.equals(game.system) && g.groep().equals(key) && !g.offline && allowed(m, g) && included.add(g))
                    group.choices.add(g);
        if (!game.offline && allowed(m, game) && included.add(game)
                && (game.available() || game.blue != null && !game.blue.identity.isEmpty()))
            group.choices.add(game);
        if (group.choices.isEmpty()) {
            Game plain = new Game(game.title, game.system, "Op opslag");
            plain.picture = game.picture;
            plain.file = game.file;
            plain.bytes = game.bytes;
            plain.genre = game.genre;
            plain.author = game.author;
            plain.description = game.description;
            group.choices.add(plain);
        }
        return group;
    }

    static void open(Main m, Game game) {
        Store page = new Store(m, group(m, game));
        if (Addons.supported(game.system))
            page.library = new LibraryStore(page);
        page.open();
    }

    /** Same metadata and matching as the full store, straight to this game's extras. */
    static void extras(Main m, Game game) {
        Store page = new Store(m, group(m, game));
        if (m.store != null) {
            m.store.cancelMirrorPrefetch();
            m.store.stopLookup();
        }
        m.store = page;
        page.library = new LibraryStore(page);
        page.library.check();
        page.openAddons();
    }

    private List<Source> providers() {
        List<Source> list = new ArrayList<>();
        for (Source s : m.sources)
            if (s.builtinRomSite() && m.enabled(s) && Addons.providerFor(s.type) != null
                    && RomSources.supported(s.type, store.base.system))
                list.add(s);
        return list;
    }

    String state() {
        if (outstanding > 0) return "Bronnen controleren…";
        if (!failed.isEmpty()) return "Bron niet bereikbaar · " + String.join(", ", failed);
        if (!checked) return "Geen actieve bron voor extra's";
        return "Geen extra's gevonden";
    }

    boolean busy() { return outstanding > 0; }
    boolean trouble() { return !failed.isEmpty(); }
    boolean canRetry() { return checked && !busy(); }

    void collect(List<Addons.Offer> result) {
        for (List<Addons.Offer> batch : loaded.values())
            result.addAll(batch);
    }

    /** Request only public title metadata from enabled providers that actually expose add-ons.
     * No local paths, private indexers, account inventory or download resolution are involved. */
    void check() {
        if (busy() || store.platformBlocked())
            return;
        int now = ++generation;
        failed.clear();
        List<Source> enabled = providers();
        checked = !enabled.isEmpty();
        for (Source source : enabled) {
            String type = source.type;
            List<Game> known = new ArrayList<>();
            Set<String> refs = new HashSet<>();
            Addons.Provider provider = Addons.providerFor(type);
            if (provider == null)
                continue;
            for (Game g : store.group.choices)
                if (provider.supports(g) && refs.add(g.blue != null ? g.blue.identity : g.offer != null ? g.offer.identity() : g.key()))
                    known.add(g);
            for (Game g : store.offers)
                if (provider.supports(g) && refs.add(g.blue != null ? g.blue.identity : g.offer != null ? g.offer.identity() : g.key()))
                    known.add(g);
            outstanding++;
            m.async(() -> {
                List<Addons.Offer> batch = new ArrayList<>();
                List<Game> matches = new ArrayList<>();
                boolean error = false;
                try {
                    if (known.isEmpty()) {
                        String term = Store.searchQuery(Guide.title(store.base.title));
                        if (!term.isEmpty() && m.enabled(source))
                            for (Game candidate : m.fetch(source, term, store.base.system))
                                if (provider.supports(candidate) && sameGame(store.base, candidate)) {
                                    known.add(candidate);
                                    if (known.size() >= 3)
                                        break;
                                }
                    }
                    for (Game g : known) {
                        if (!m.enabled(source) || Thread.currentThread().isInterrupted())
                            break;
                        try {
                            // Even a rich artwork cache can have zero files. Only a fetched
                            // file list proves what's in this particular edition.
                            if (g.blue != null && (g.blue.details == null || g.blue.details.files.isEmpty()))
                                BlueRoms.details(m.net, g.blue);
                            matches.add(g);
                            batch.addAll(provider.list(m.net, g));
                        } catch (Exception unavailable) {
                            error = true;
                        }
                    }
                } catch (Exception unavailable) {
                    error = true;
                }
                boolean incomplete = error;
                m.ui.post(() -> {
                    if (now != generation)
                        return;
                    outstanding--;
                    if (Main.live != m || m.store != store)
                        return;
                    if (m.sources.contains(source) && m.enabled(source)) {
                        if (incomplete)
                            failed.add(source.name);
                        if (!batch.isEmpty() || !incomplete)
                            loaded.put(type, batch);
                        for (Game g : matches) {
                            if (g.available() && !g.unsupported())
                                store.add(g);
                            if (g.blue != null && g.blue.details != null) {
                                BlueRoms.applyDetails(g, g.blue.details);
                                Fotos.bewaar(g, g.blue.details);
                            }
                        }
                    }
                    store.refresh();
                });
            });
        }
    }
}
