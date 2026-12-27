package nl.duodeck;

import android.os.SystemClock;
import java.util.*;

import static nl.duodeck.Catalog.*;
import static nl.duodeck.RomSources.*;

/** Public catalogue requests only. No account, resolver, download, torrent, ticket or Range request. */
final class CatalogueProbe {
    private final Checks t;
    private final Net net = new Net(Net.HTTPS);
    private int failures;
    private SourcePage.Cursor next;
    private final Set<String> coverage = new LinkedHashSet<>();

    CatalogueProbe(Checks t) {
        this.t = t;
    }

    /** No-Intro/Redump descriptions only. Never write into a player's library or open an entry. */
    void indexes(String systems) {
        List<String> filter = systems == null ? null : Arrays.asList(systems.split(","));
        int tested = 0, ok = 0, total = 0;
        long bytes = 0;
        for (Guide g : Guide.all.values()) {
            if (filter != null && !filter.contains(g.code))
                continue;
            if (Net.hostCooldownRemainingMs("raw.githubusercontent.com") > 0) {
                t.log.append("\nISSUE deferred, provider cooldown in effect");
                break;
            }
            tested++;
            try {
                byte[] body = g.fetch(net);
                List<Game> games = g.parse(body);
                boolean valid = !games.isEmpty();
                for (Game item : games)
                    if (!item.guide || item.available() || !item.system.equals(g.code) || item.title.isEmpty())
                        valid = false;
                t.log.append("\nINDEX ").append(g.code).append(" ").append(g.kind)
                        .append(" count=").append(games.size()).append(" bytes=").append(body.length);
                if (valid) {
                    t.ok(true, "complete reference metadata without download targets for " + g.code);
                    ok++;
                    total += games.size();
                    bytes += body.length;
                }
            } catch (Exception e) {
                t.log.append("\nISSUE ").append(g.code).append(" ").append(e.getClass().getSimpleName());
            }
            SystemClock.sleep(1200);
        }
        t.log.append("\nINFO reference lists=").append(tested).append(" ok=").append(ok)
                .append(" entries=").append(total).append(" bytes=").append(bytes);
        t.ok(ok > 0 && ok == tested && ok == (filter == null ? Guide.all.size() : filter.size()),
                "all requested DAT indexes are metadata only");
    }

    /** Public images only. Keep neither artwork nor URLs. A missing first image remains visible in the report. */
    void covers(String only) {
        int sources = 0, decoded = 0;
        for (Spec spec : SPECS) {
            if (only != null && !only.isEmpty() && !Arrays.asList(only.split(",")).contains(spec.type))
                continue;
            sources++;
            String system = spec.type.equals(IA) ? "NES" : spec.type.equals(MDK) ? "MAME"
                    : spec.type.equals(PS2CHD) ? "PS2" : "GBA";
            int tried = 0;
            boolean found = false;
            String failure = "";
            try {
                SourcePage page = SourcePage.read(net, spec.type, "", Collections.singletonList(system),
                        SourcePage.FIRST, null);
                for (Game g : page.games) {
                    if (tried >= 3)
                        break;
                    if (g.picture == null || g.picture.isEmpty())
                        continue;
                    tried++;
                    try {
                        android.graphics.Bitmap image = Media.fetchImage(Media.validate(g.picture));
                        int width = image.getWidth(), height = image.getHeight();
                        image.recycle();
                        if (width > 24 && height > 24) {
                            found = true;
                            decoded++;
                            t.log.append("\nIMAGE ").append(spec.type).append(" try=").append(tried)
                                    .append(" size=").append(width).append('x').append(height);
                            break;
                        }
                        t.log.append("\nSKIPIMAGE ").append(spec.type).append(" size=").append(width).append('x').append(height);
                    } catch (Exception e) {
                        failure = e.getClass().getSimpleName();
                        t.log.append("\nSKIPIMAGE ").append(spec.type).append(" ").append(failure);
                        if (e instanceof Net.Problem && e.getMessage() != null
                                && e.getMessage().matches("[\\p{L}0-9 ,'.()…!?-]{1,140}"))
                            t.log.append(" ").append(e.getMessage());
                    }
                    SystemClock.sleep(400);
                }
            } catch (Exception e) {
                failure = e.getClass().getSimpleName();
            }
            if (!found)
                t.log.append("\nNOIMAGE ").append(spec.type).append(" tried=").append(tried).append(" type=").append(failure);
            SystemClock.sleep(550);
        }
        t.log.append("\nINFO cover providers=").append(decoded).append(" tested=").append(sources);
        t.ok(sources > 0 && decoded == sources, "first three cover candidates contain a usable image per source");
    }

    /** Public descriptive fields only. An unavailable provider must not be reported as a successful match. */
    void metadata() {
        int count = 0;
        String[][] targets = {{"SNES", "Chrono Trigger"}, {"DS", "Mario Kart DS"},
                {"Model2", "Daytona USA"}, {"Model3", "Scud Race"}, {"BBCMicro", "Thrust"}};
        for (String[] target : targets) {
            if (LaunchBoxMeta.nietVoor > System.currentTimeMillis())
                break;
            try {
                BlueRoms.Details d = LaunchBoxMeta.lookup(net, target[0], target[1]);
                t.log.append("\nMETADATA ").append(target[0]).append(" match=").append(d != null);
                if (d != null) {
                    int pictures = 0;
                    for (String picture : d.covers)
                        if (Media.validate(picture) != null)
                            pictures++;
                    t.log.append(" covers=").append(pictures).append(" screenshots=").append(d.screenshots.size())
                            .append(" date=").append(!d.date.isEmpty()).append(" genre=").append(!d.genre.isEmpty());
                    if (pictures > 0 && !d.date.isEmpty() && !d.genre.isEmpty()) {
                        String first = d.covers.get(0);
                        android.graphics.Bitmap image = Media.fetchImage(Media.validate(first));
                        t.ok(image != null && image.getWidth() >= 24 && image.getHeight() >= 24 && Fotos.front(d, first),
                                "LaunchBox " + target[0] + " matching platform, game, details and decoded "
                                        + d.soort.get(first));
                        image.recycle();
                        count++;
                    }
                }
            } catch (Exception e) {
                t.log.append("\nMETADATA issue ").append(target[0]).append(" ").append(e.getClass().getSimpleName())
                        .append(" paused=").append(LaunchBoxMeta.nietVoor > System.currentTimeMillis());
            }
            SystemClock.sleep(1200);
        }
        t.ok(count == targets.length, "all public metadata matches");
    }

    /** Extra sample on other systems. Only one first page per system, no file links followed. */
    void span(String only) {
        int n = 0;
        for (String code : Systems.all) {
            List<String> providers = new ArrayList<>();
            for (Spec spec : SPECS)
                if (supported(spec.type, code))
                    providers.add(spec.type);
            t.log.append("\nSYSTEM ").append(code).append(" folder=").append(Systems.hasFolder(code))
                    .append(" providers=").append(String.join(",", providers));
        }
        if ("none".equals(only)) {
            t.ok(true, "local catalogue matrix only");
            return;
        }
        for (Spec spec : SPECS) {
            if (only != null && !only.isEmpty() && !Arrays.asList(only.split(",")).contains(spec.type))
                continue;
            List<String> other = spec.type.equals(IA)
                    ? Arrays.asList("GB", "SNES", "GBC")
                    : Arrays.asList("DS", "SNES", "PS2", "N64", "PS1", "3DS", "MAME", "GBC", "GB");
            int checked = 0;
            for (String code : other) {
                if (checked >= 4 || spec.type.equals(MDK) || spec.type.equals(PS2CHD))
                    break;
                if (!supported(spec.type, code))
                    continue;
                if (!probe(spec.type, code, "", 1, new HashSet<>())
                        && Net.hostCooldownRemainingMs("archive.org") > 0 && spec.type.equals(IA))
                    break;
                n++;
                checked++;
                SystemClock.sleep(900);
            }
        }
        t.log.append("\nINFO additional sample=").append(n).append(" issues=").append(failures);
        t.ok(n > 0 && failures == 0, "additional console lists");
    }

    /** One public list for each remaining console. Skip the systems covered by full, span and extra.
     * Pace the reads and spread them across providers. Never fan out a console after an error. */
    void reach(String only, String codes) {
        Set<String> selected = new LinkedHashSet<>();
        if (codes != null && !codes.isEmpty())
            selected.addAll(Arrays.asList(codes.split(",")));
        else {
            selected.addAll(Systems.all);
            selected.removeAll(Arrays.asList("GB", "GBC", "GBA", "NES", "DS", "SNES", "PS2", "N64", "MAME",
                    "3DO", "Jaguar", "AtariST", "CDi", "CPS1", "CPS2", "CPS3", "Naomi",
                    "NGP", "X68000", "VB", "WS", "WSC", "ZX"));
        }
        int total = 0, missing = 0;
        Map<String, Integer> use = new HashMap<>(), errors = new HashMap<>();
        String last = "";
        for (String code : selected) {
            String type = "";
            int cost = Integer.MAX_VALUE;
            boolean found = false;
            for (Spec spec : SPECS) {
                String id = spec.type;
                if (only != null && !only.isEmpty() && !only.equals(id) || !supported(id, code))
                    continue;
                found = true;
                if (errors.getOrDefault(id, 0) >= 2)
                    continue;
                int score = use.getOrDefault(id, 0) + (id.equals(last) ? 5 : 0);
                if (score < cost) {
                    type = id;
                    cost = score;
                }
            }
            if (!found)
                continue;
            if (type.isEmpty()) {
                t.log.append("\nDEFER ").append(code);
                missing++;
                continue;
            }
            if (total++ != 0)
                SystemClock.sleep(2100);
            boolean valid = probe(type, code, "", 1, new HashSet<>());
            use.put(type, 1 + use.getOrDefault(type, 0));
            errors.put(type, valid ? 0 : 1 + errors.getOrDefault(type, 0));
            last = type;
        }
        t.log.append("\nINFO extra coverage=").append(total).append(" issues=").append(failures)
                .append(" deferred=").append(missing);
        t.ok(total > 0 && failures == 0 && missing == 0, "additional console coverage");
    }

    /** Sample the extra console mappings, checking the same path the user gets. */
    void extra() {
        int n = 0;
        for (String code : Arrays.asList("3DO", "Jaguar", "AtariST", "CDi", "CPS1", "CPS2", "CPS3", "Naomi",
                "NGP", "X68000", "VB", "WS", "WSC", "ZX")) {
            if (Net.hostCooldownRemainingMs("www.retrostic.com") > 0)
                break;
            probe(RETROSTIC, code, "", 1, new HashSet<>());
            n++;
            SystemClock.sleep(1200);
        }
        t.log.append("\nINFO extra systems=").append(n).append(" issues=").append(failures);
        t.ok(n == 14 && failures == 0, "extra console mappings");
    }

    void run(String only, boolean extended) {
        boolean found = false;
        int available = 0;
        for (String code : Systems.all)
            for (Spec spec : SPECS)
                if (supported(spec.type, code)) {
                    coverage.add(code);
                    break;
                }
        t.log.append("\nINFO systems mapped=").append(coverage.size()).append(" total=").append(Systems.all.size());
        for (Spec spec : SPECS) {
            if (only != null && !only.isEmpty() && !Arrays.asList(only.split(",")).contains(spec.type))
                continue;
            found = true;
            String platform = spec.type.equals(PS2CHD) ? "PS2" : spec.type.equals(MDK) ? "MAME"
                    : spec.type.equals(IA) ? "NES" : "GBA";
            int mapped = 0;
            for (String code : Systems.all)
                if (supported(spec.type, code))
                    mapped++;
            t.log.append("\nINFO ").append(spec.type).append(" supported=").append(mapped);
            Set<String> previous = new HashSet<>();
            if (probe(spec.type, platform, "", 1, previous)) {
                available++;
                if (extended) {
                    SystemClock.sleep(600);
                    probe(spec.type, platform, "", 2, previous);
                    SystemClock.sleep(600);
                    String term = spec.type.equals(PS2CHD) ? "mafia" : spec.type.equals(MDK) ? "pac-man"
                            : spec.type.equals(IA) ? "tetris" : "mario";
                    probe(spec.type, platform, term, 1, new HashSet<>());
                }
            }
        }
        t.log.append("\nINFO first pages returned=").append(available).append(" issues=").append(failures);
        t.ok(found && failures == 0, "metadata checks completed without empty or broken results");
    }

    private boolean probe(String type, String system, String query, int page, Set<String> previous) {
        long start = SystemClock.elapsedRealtime();
        String id = type + " " + system + " " + (query.isEmpty() ? "page" + page : "search");
        try {
            SourcePage result = SourcePage.read(net, type, query, Collections.singletonList(system),
                    page == 1 ? SourcePage.FIRST : next, null);
            next = result.next;
            List<Game> games = result.games;
            int wrong = 0, images = 0, matching = 0, invalid = 0, offers = 0;
            int before = previous.size();
            for (Game g : games) {
                if (!system.equals(g.system) || g.title.trim().isEmpty())
                    wrong++;
                if (!g.picture.isEmpty()) {
                    try {
                        Media.validate(g.picture);
                        images++;
                    } catch (Exception e) {
                        invalid++;
                    }
                }
                if (g.available())
                    offers++;
                if (query.isEmpty() || searchText(g.title).contains(searchText(query)))
                    matching++;
                previous.add(g.key());
            }
            int added = previous.size() - before;
            t.log.append("\nSAMPLE ").append(id).append(" rows=").append(games.size()).append(" new=")
                    .append(added).append(" covers=").append(images).append(" rejectedCovers=").append(invalid)
                    .append(" offers=").append(offers).append(" matches=").append(matching)
                    .append(" wrong=").append(wrong).append(" ms=").append(SystemClock.elapsedRealtime() - start);
            if (games.isEmpty() || wrong > 0 || matching == 0 || added == 0 || offers == 0) {
                failures++;
                return false;
            }
            t.ok(true, id + " valid scope, title, offer and new games");
            return true;
        } catch (Exception e) {
            // No URLs, HTTP payloads, headers or query strings.
            t.log.append("\nISSUE ").append(id).append(" ").append(e.getClass().getSimpleName())
                    .append(" ms=").append(SystemClock.elapsedRealtime() - start);
            if (e instanceof Net.Problem && e.getMessage() != null
                    && e.getMessage().matches("[\\p{L}0-9 ,'.()…!?-]{1,140}"))
                t.log.append(" ").append(e.getMessage());
            failures++;
            return false;
        }
    }
}
