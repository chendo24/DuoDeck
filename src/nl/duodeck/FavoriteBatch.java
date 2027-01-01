package nl.duodeck;

import android.app.AlertDialog;
import java.util.*;
import java.util.concurrent.*;
import static nl.duodeck.Catalog.*;

/** A cancellable metadata check. Only the exact files the user reviews can be
 * queued. No torrent, ticket, game payload, or account secret is requested here. */
final class FavoriteBatch {
    private static final ExecutorService CHECKS = Executors.newFixedThreadPool(2);
    private static final ExecutorService LOOKUPS = Executors.newFixedThreadPool(4);

    static final class Pick {
        final Group group;
        final Game base;
        Game release;
        String verifiedHash = "";
        boolean auth, incomplete;
        Pick(Group group) { this.group = group; base = group.first(); }
    }

    private final Main m;
    final String method;
    final int pref;
    private final boolean cloud;
    private final List<Source> sources = new ArrayList<>();
    private final List<Group> groups;
    private final List<String> rows = new ArrayList<>();
    private final Set<Integer> disabled = new HashSet<>();
    private final Pick[] picks;
    private final Set<ReleaseLookup> running = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private AlertDialog dialog;
    private int done, next, ready;
    private volatile boolean stopped;

    FavoriteBatch(Main m, List<Group> todo) {
        this.m = m;
        method = DownloadMethod.current(m.prefs);
        pref = RegionPref.effective(m.regionFilter, m.prefs);
        cloud = DownloadMethod.hasAnyCloud(m.vault);
        groups = new ArrayList<>(todo);
        for (Source s : m.sources)
            if (m.enabled(s) && (!DownloadMethod.STRICT.equals(method) || !s.builtinRomSite()
                    || BlueRoms.TYPE.equals(s.type)))
                sources.add(s);
        picks = new Pick[groups.size()];
    }

    private boolean enabled(Game g) {
        if (DownloadMethod.STRICT.equals(method) && !DownloadMethod.viaTorBox(g))
            return false;
        String type = Store.sourceTypeOf(g);
        if (type.isEmpty() && g.indexer == null)
            return true;
        for (Source s : sources)
            if (g.indexer != null ? s.id.equals(g.indexer.sourceId) : type.equals(s.type))
                return true;
        return false;
    }

    private List<Game> allowed(Group group) {
        List<Game> list = new ArrayList<>();
        for (Game g : group.choices) {
            if (!g.available() || g.unsupported() || !enabled(g))
                continue;
            List<Game> members = g.blue == null ? Collections.emptyList() : ReleaseFiles.members(g);
            if (members.isEmpty())
                list.add(g);
            else
                list.addAll(members);
        }
        return list;
    }

    static boolean eligible(Game base, Game g, int pref) {
        if (g == null || !g.available() || g.unsupported() || ReleaseFiles.parent(g)
                || !g.system.equals(base.system) || !RegionPref.confirmed(g, pref)
                || !Uitgave.past(base.title, Uitgave.naam(g))
                || !Uitgave.sameRevision(base.title, Uitgave.naam(g))
                || !g.file.isEmpty() && !Systems.fits(base.system, g.file)
                || Addons.isAddonKind(Addons.classify(g.system, Editions.label(g), false)))
            return false;
        return base == g || Store.sameTitleMatch(base, g);
    }

    private void choose(Pick p, List<Game> offers) {
        offers.sort(Store.offerOrder(p.base.title, pref));
        for (Game g : offers) {
            if (!eligible(p.base, g, pref) || !enabled(g))
                continue;
            Game identified = Store.identified(p.group, g);
            if (p.base.guide && identified == null)
                continue;
            if (!cloud && !DownloadMethod.isDirectSource(g)) {
                p.auth = true;
                continue;
            }
            p.release = g;
            p.verifiedHash = Store.verifiedHash(identified, p.base.system);
            return;
        }
    }

    private void find(Pick p, List<Game> choices, List<Source> selected, boolean search) {
        if (selected.isEmpty() || stopped)
            return;
        ReleaseLookup lookup = new ReleaseLookup(m, p.base, search ? Collections.emptyList() : choices,
                selected, LOOKUPS, search);
        running.add(lookup);
        try {
            if (stopped) {
                lookup.stop();
                return;
            }
            lookup.await();
            for (ReleaseLookup.Result result : lookup.results) {
                synchronized (result) {
                    p.incomplete |= result.error;
                    choices.addAll(result.files);
                }
            }
        } finally {
            running.remove(lookup);
        }
    }

    Pick check(Group group) {
        Pick p = new Pick(group);
        List<Game> choices = allowed(group);
        List<Source> known = new ArrayList<>(), more = new ArrayList<>();
        for (Source s : sources) {
            if (!s.builtinRomSite() || !RomSources.supported(s.type, p.base.system))
                continue;
            boolean found = false;
            for (Game g : choices)
                if (ReleaseFiles.parent(g) && s.type.equals(Store.sourceTypeOf(g))) {
                    found = true;
                    break;
                }
            if (found)
                known.add(s);
            else
                more.add(s);
        }
        // First expand all known title pages, exactly once per unique provider page.
        find(p, choices, known, false);
        choose(p, choices);
        // Missing or merely mixed US release? Other enabled sites may have a better file.
        if (p.release == null || pref != RegionPref.AUTO && RegionPref.rank(p.release, pref) > 1
                || pref == RegionPref.USA && RegionPref.rank(p.release, pref) != 0) {
            find(p, choices, more, true);
            choose(p, choices);
        }
        return p;
    }

    private boolean visible() {
        return !stopped && Main.live == m && m.current == dialog && dialog != null && dialog.isShowing();
    }

    private void stop() {
        stopped = true;
        m.async(() -> {
            for (ReleaseLookup lookup : running)
                lookup.stop();
        });
    }

    void open() {
        rows.add("");
        for (int i = 0; i < groups.size(); i++) {
            rows.add(Scene.displayTitle(groups.get(i).first()) + "\nIn de wachtrij");
            disabled.add(i + 1);
        }
        review();
        startNext();
        startNext();
        m.ui.postDelayed(this::watch, 200);
    }

    private void review() {
        header();
        dialog = m.choices("Favorieten controleren", null, rows, disabled, i -> {
            if (i > 0) {
                Pick p = picks[i - 1];
                if (p == null) return;
                String detail = rows.get(i).split("\n", 2)[1];
                if (p.release != null)
                    detail += "\n" + Systems.path(m.prefs, p.base.system);
                m.confirm(Scene.displayTitle(p.base), detail, "Sluiten", () -> {});
            } else if (done == groups.size() && ready > 0) confirm();
            else if (done == groups.size() && needsAccount())
                m.account(() -> m.confirmBatchFavorites(groups));
            else
                stop();
        }, () -> {
            if (done == groups.size()) review();
            else m.confirmBatchFavorites(groups);
        });
    }

    private void watch() {
        if (!visible()) stop();
        else if (done < groups.size()) m.ui.postDelayed(this::watch, 200);
    }

    private boolean needsAccount() {
        for (Pick p : picks)
            if (p != null && p.auth)
                return true;
        return false;
    }

    private void header() {
        String region = RegionPref.shortLabel(pref);
        String action = done < groups.size() ? "Stoppen" : ready > 0 ? "Alles in wachtrij"
                : needsAccount() ? "TorBox koppelen" : "Sluiten";
        String status = done < groups.size() ? done + " / " + groups.size()
                : ready + " / " + groups.size() + "  ·  " + T.ui("Beschikbaar");
        rows.set(0, T.ui(action) + "   ·   " + T.ui(region) + "\n" + status);
    }

    private void startNext() {
        if (!visible() || next >= groups.size())
            return;
        final int index = next++;
        Group group = groups.get(index);
        rows.set(index + 1, Scene.displayTitle(group.first()) + "\nBeschikbaarheid controleren");
        CHECKS.execute(() -> {
            Pick result;
            try {
                result = check(group);
            } catch (RuntimeException unavailable) {
                result = new Pick(group);
                result.incomplete = true;
            }
            Pick checked = result;
            m.ui.post(() -> {
                if (!visible()) {
                    stop();
                    return;
                }
                picks[index] = checked;
                Game g = checked.release;
                done++;
                if (done == groups.size())
                    disabled.clear(); // Every reviewed row is reachable with a controller, also when skipped.
                if (g != null) ready++;
                String area = g == null || !ReleaseFiles.region(Editions.label(g)).equals("—")
                        ? "" : Editions.area(g);
                String detail = g != null ? (area.isEmpty() ? "" : area + " · ")
                        + String.join(" · ", Store.provider(g), Editions.label(g)) + Main.size(g.bytes)
                        : checked.auth ? "TorBox vereist" : checked.incomplete ? "Beschikbaarheid nog niet bevestigd"
                        : DownloadMethod.STRICT.equals(method) ? DownloadMethod.BLOCKED
                        : "Deze uitgave niet gevonden · kies een ander bestand.";
                rows.set(index + 1, (g != null ? "✓ " : "— ") + Scene.displayTitle(checked.base)
                        + "   ·   " + Scene.shortCode(checked.base.system) + "\n" + T.ui(detail));
                header();
                startNext();
                m.herlees();
            });
        });
    }

    private void confirm() {
        long estimate = 0;
        for (Pick p : picks)
            if (p.release != null && p.release.bytes > 0) {
                if (p.release.bytes > Long.MAX_VALUE - estimate) {
                    estimate = 0;
                    break;
                }
                estimate += p.release.bytes;
            }
        String body = T.ui("Regio-voorkeur") + "   ·   " + T.ui(RegionPref.shortLabel(pref))
                + "\n" + T.ui("Downloadroute") + "   ·   " + T.ui(DownloadMethod.label(method))
                + (estimate > 0 ? "\n" + T.ui("Geschatte grootte") + "   ·   ~" + Main.maat(estimate) : "")
                + (ready == groups.size() ? "" : "\n" + T.ui("Overgeslagen") + "   ·   " + (groups.size() - ready));
        String title = ready == 1 ? "1 ontbrekende favoriet downloaden?" : ready + " ontbrekende favorieten downloaden?";
        m.confirm(title, body, "Alles in wachtrij", () -> m.notificationOption(this::submit));
    }

    private void submit() {
        if (Main.live != m)
            return;
        if (RegionPref.effective(m.regionFilter, m.prefs) != pref || !DownloadMethod.current(m.prefs).equals(method)) {
            m.confirmBatchFavorites(groups);
            return;
        }
        List<DownloadQueue.Entry> orders = new ArrayList<>();
        for (Pick p : picks) {
            Game base = p.base, g = p.release;
            if (g == null || !m.stars.contains(base.key()) || !m.canAddFavorite(base)
                    || !m.prefs.contains("map." + Systems.ROOT) && !m.prefs.contains("map." + base.system)
                    || !DownloadMethod.isDirectSource(g) && !DownloadMethod.hasAnyCloud(m.vault))
                continue;
            boolean stillActive = Store.sourceTypeOf(g).isEmpty() && g.indexer == null;
            for (Source s : sources)
                if (m.sources.contains(s) && m.enabled(s)
                        && (g.indexer != null ? s.id.equals(g.indexer.sourceId) : s.type.equals(Store.sourceTypeOf(g))))
                    stillActive = true;
            if (stillActive)
                orders.add(DownloadQueue.Entry.fromGame(g, base.title, base.system, base.key(),
                        method, g.blue != null || g.offer != null || DownloadMethod.isDirectSource(g), p.verifiedHash, pref, true));
        }
        m.submitOrders(orders, added -> {
            if (added > 0) {
                m.playSfx(SoundEngine.FAV_ON);
                m.toast(added == 1 ? "1 favoriet in wachtrij gezet ✓" : added + " favorieten in wachtrij gezet ✓");
                m.downloads();
            } else if (added == 0) m.toast("Geen nieuwe favorieten toegevoegd.");
        });
    }
}
