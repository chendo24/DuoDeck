package nl.duodeck;

import android.content.Context;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.InternetArchive.*;
import static nl.duodeck.Net.*;

/** Tests of the production metadata reader, paging windows and search. No ROM requests. */
final class ArchiveChecks {
    final Checks t;
    ArchiveChecks(Checks t) {
        this.t = t;
    }

    static final List<String> SYSTEMS = Arrays.asList("32X", "A800", "AtariST", "VIC20", "Coleco", "Plus4", "ChannelF");
    static final String ONE = ArchiveSets.SYSTEMS.get("32X").get(0);
    static String row(String file, int size) {
        return "{\"name\":\"" + file + "\",\"source\":\"original\",\"size\":" + size + "}";
    }
    static String document(String id, String content) {
        return "{\"files\":[" + content + "],\"metadata\":{\"identifier\":\"" + id + "\",\"mediatype\":\"software\"}}";
    }
    static String games(String name, int n) {
        StringJoiner j = new StringJoiner(",");
        for (int i = 1; i <= n; i++) {
            j.add(row(name + " " + (10000 + i) + " (USA).zip", 100 + i));
            if (i % 3 == 0) {
                j.add(row(name + " " + (10000 + i) + " (Europe).zip", 200 + i));
                j.add(row(name + " " + (10000 + i) + " (Europe).zip", 200 + i));
            }
        }
        return j.toString();
    }

    static final class Lists implements Transport {
        final Map<String, String> documents = new ConcurrentHashMap<>();
        final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        final AtomicInteger active = new AtomicInteger(), peak = new AtomicInteger();
        volatile int delay;
        void add(String system, String content) {
            for (String id : ArchiveSets.SYSTEMS.get(system))
                documents.put(id, document(id, content));
        }
        public Reply send(java.net.URI uri, String key, String type, byte[] body) throws Exception {
            String id = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1);
            if (!uri.toString().equals("https://archive.org/metadata/" + id) || !ArchiveSets.ITEMS.contains(id)
                    || key != null || type != null || body != null)
                throw new AssertionError("only anonymous Archive metadata is permitted");
            int n = active.incrementAndGet();
            peak.accumulateAndGet(n, Math::max);
            try {
                calls.add(id);
                if (delay != 0)
                    Thread.sleep(delay);
                String doc = documents.get(id);
                if (doc == null)
                    return new Reply(503, null, "application/json", 0, new ByteArrayInputStream(new byte[0]));
                return Checks.json(doc);
            } finally {
                active.decrementAndGet();
            }
        }
    }

    private static List<IaFile> parse(String json) throws Exception {
        return parseStream(new ByteArrayInputStream(utf(json)), ONE, true);
    }

    private void safety(Context c) throws Exception {
        File base = new File(c.getCacheDir(), "test-archive");
        ArchiveCache.init(base);
        ArchiveCache.trim(true);
        try {
            String good = row("Happy Day (USA).zip", 4096);
            String doc = document(ONE, good);
            List<IaFile> entries = parse(doc);
            t.ok(entries.size() == 1 && entries.get(0).bytes == 4096 && entries.get(0).collectionId.equals(ONE),
                    "live metadata identifies the public item even when files precede metadata");
            for (String invalid : Arrays.asList(
                    doc.replace(ONE, "unrelated-item"), doc.replace("software", "audio"),
                    doc.replace("\"metadata\":", "\"is_dark\":true,\"metadata\":"),
                    doc.replace("\"identifier\":", "\"access-restricted-item\":\"true\",\"identifier\":"),
                    doc.replace("\"files\":", "\"files_count\":2,\"files\":"),
                    doc.replace("\"files\":", "\"files\":[],\"files\":"),
                    doc.replace("\"name\":", "\"private\":\"1\",\"name\":"),
                    doc.replace("\"source\":", "\"access-restricted\":true,\"source\":"),
                    doc.replace("original", "derivative"), doc.replace("4096", "0"),
                    doc.replace("4096", "-6"), doc.replace("4096", "10000000000000000000"),
                    doc.replace("\"source\":\"original\",", ""), doc.replace("\"mediatype\":\"software\"", "\"other\":2"),
                    doc.substring(0, doc.length() - 3), doc + "{}"))
                t.rejected("private, mismatched, truncated or malformed Archive metadata rejected", () -> parse(invalid));
            List<String> blockers = Arrays.asList("../hidden.zip", "folder/../leak.zip", "/root.zip",
                    "Hello%2fother.zip", "Bad.zip?auth=invalid", "Other.zip#fragment", "a/.hidden.zip", "a//b.zip",
                    "x\\y.zip", "x\u202e.apk.zip", "apiKey=test.zip", "https://example.test/a.zip",
                    "file@domain.example.zip", "history/old.zip", "bios set.zip", "game.zip.zip",
                    "[BIOS] System.zip", "Firmware system.zip", "Complete romset.zip", "game [b].zip",
                    "Original.exe", "title.html", "aux.dat", "trailer.mp4", "playlist.m3u", "program.apk");
            int rejected = 0;
            for (String path : blockers)
                if (record(ONE, path, 90, "", "", "") == null)
                    rejected++;
            t.ok(rejected == blockers.size(), "private data, unsafe paths and unsupported Archive attachments excluded");
            String id = "ef_snk_neogeo_Pocket_neogeo_pocket_color_no-intro_2024";
            String mono = "SNK - NeoGeo Pocket (No-Intro 2024-04-18)/Orbit.zip";
            String color = "SNK - NeoGeo Pocket Color (No-Intro 2024-04-18)/Orbit.zip";
            t.ok(ArchiveSets.accepts("NGP", id, mono) && !ArchiveSets.accepts("NGP", id, color)
                    && ArchiveSets.accepts("NGPC", id, color) && !ArchiveSets.accepts("NGPC", id, mono),
                    "mixed monochrome and colour lists respect their own console");
            t.ok(!ArchiveSets.accepts("NES", "NES-Cheman", "cheman-master.zip")
                    && !ArchiveSets.accepts("NES", "NES-Cheman", "mojon-twins--cheman.nes")
                    && !ArchiveSets.accepts("Naomi2", "naomi-2", "naomi2.zip")
                    && !ArchiveSets.accepts("GBA", "retrocollection-1g1r-nintendo-gba-other", "Prototypes/other.gba")
                    && !ArchiveSets.accepts("Naomi", "sega-naomi-naomi2", "Sammy Atomiswave/Other.zip")
                    && ArchiveSets.accepts("Naomi", "sega-naomi-naomi2", "Sega Naomi/Other.zip"),
                    "individual titles, subfolders and arcade support files have scoped allowlists");
            t.ok(ArchiveSets.validType("NoIntroNintendo", "texts") && !ArchiveSets.validType(ONE, "texts")
                    && ArchiveSets.validType("nointro-snes", "data") && !ArchiveSets.validType(ONE, "data"),
                    "the two known item classification exceptions are local, never global");
            String magazine = "official-us-playstation-magazine-ps1-demo-collection";
            String issue = "Official US PlayStation Magazine Demo Disc #01 (SCUS-94189).7z";
            t.ok(!ArchiveSets.ITEMS.contains(magazine) && record(magazine, issue, 512, "", "", "") == null
                    && record(ONE, issue, 512, "", "", "") == null,
                    "magazine demo discs and literal URL fragments are blocked on every catalogue");
            long now = System.currentTimeMillis();
            t.ok(valid(now) && !valid(now - CACHE_TTL - 1) && !valid(now + 60000) && !valid(-1), "metadata has finite age");
            ArchiveCache.write(ONE, new Snapshot(entries, now, false));
            ArchiveCache.write("bad/id", new Snapshot(entries, now, true));
            t.ok(ArchiveCache.read(ONE, null) == null && ArchiveCache.read("bad/id", null) == null,
                    "test responses and unknown identifiers cannot enter the public cache");
            ArchiveCache.write(ONE, new Snapshot(entries, now, true));
            Snapshot hit = ArchiveCache.read(ONE, null);
            t.ok(hit != null && hit.live && hit.at == now && hit.rows.size() == 1
                    && hit.rows.get(0).name.equals(entries.get(0).name), "Archive disk index restores only reviewed fields");
            t.rejected("cancelled disk read stops promptly", () -> ArchiveCache.read(ONE, new AtomicBoolean(true)));
            t.ok(ArchiveCache.read(ONE, null) != null, "cancellation does not delete a good Archive index");
            File dir = new File(base, "archive-catalogue-v1");
            File[] files = dir.listFiles((d, name) -> name.endsWith(".bin"));
            t.ok(files != null && files.length == 1, "one private cache file per reviewed item");
            try (RandomAccessFile f = new RandomAccessFile(files[0], "rw")) {
                f.seek(f.length() - 1);
                int old = f.read();
                f.seek(f.length() - 1);
                f.write(old ^ 1);
            }
            t.ok(ArchiveCache.read(ONE, null) == null && !files[0].exists(), "damaged Archive index forces a clean read");
            ArchiveCache.write(ONE, new Snapshot(entries, now, true));
            t.rejected("an item becoming private is denied", () -> parse(doc.replace("\"files\":", "\"private\":true,\"files\":")));
            t.ok(ArchiveCache.read(ONE, null) == null, "a withdrawn list is also removed from disk");
        } finally {
            ArchiveCache.trim(true);
            ArchiveCache.init(c.getCacheDir());
            trimCache();
        }
    }

    private static SourcePage page(Net net, String query, List<String> scope, SourcePage.Cursor c) throws Exception {
        return SourcePage.read(net, TYPE, query, scope, c, null);
    }

    private Set<String> all(Net net, String query, List<String> scope, SourcePage p) throws Exception {
        Set<String> tiles = new LinkedHashSet<>(), editions = new HashSet<>();
        int count = 0;
        while (true) {
            List<Group> groups = filter(Collections.singletonList(p.games), query, "Alles", Collections.emptySet());
            if (groups.size() > ArchiveShelf.PAGE || ++count > 100)
                throw new AssertionError("invalid page, duplicate or endless cycle");
            for (Group g : groups) {
                if (!scope.contains(g.first().system) || !tiles.add(g.first().groep()))
                    throw new AssertionError("duplicate or foreign title");
                for (Game v : g.choices)
                    if (!editions.add(v.system + ":" + v.offer.identity()))
                        throw new AssertionError("edition repeated");
            }
            if (p.next == null)
                break;
            p = page(net, query, scope, p.next);
        }
        t.ok(p.totalTitles == tiles.size(), "reported Archive total equals distinct, reachable store tiles");
        return tiles;
    }

    void unit(Context c) throws Exception {
        safety(c);
        t.ok(ArchiveOrder.score("No-Intro_DS_Collection", new String[]{"layton"}) > 0
                || ArchiveOrder.score("No-Intro_DS_Collection_Part_2", new String[]{"layton"}) > 0,
                "packaged order hints can promote an early match without containing a title catalogue");
        t.ok(ArchiveSets.SYSTEMS.size() == 69 && ArchiveSets.ITEMS.size() == 91
                && ArchiveShelf.systems(Systems.all).size() == 69, "every mapped Archive console has an ES-DE folder");
        List<String> only = Collections.singletonList("32X");
        Lists lists = new Lists();
        Net net = new Net(lists);
        lists.add("32X", games("Orbit", 241));
        SourcePage start = page(net, "", only, SourcePage.FIRST);
        t.ok(start.totalTitles == 241 && start.games.size() == 80 && start.next.offset == 60
                && start.loadedParts == 1 && start.failedParts == 0, "60 tiles include all 80 editions, duplicates removed first");
        t.ok(all(net, "", only, start).size() == 241 && lists.calls.size() == 1,
                "every group after the old first page and 180-row ceilings can be reached without refetching");
        SourceCheck.Result diag = SourceCheck.read(net, TYPE, "32X");
        t.ok(diag.state == SourceCheck.OK && diag.text.startsWith("241 titels") && lists.calls.size() == 2,
                "fresh diagnostic counts the complete list instead of the first batch");
        lists.add("32X", games("New", 60));
        SourcePage fresh = page(new Net(lists, true), "", only, SourcePage.FIRST);
        t.ok(fresh.next == null && fresh.totalTitles == 60, "an exact last page has no speculative next page");
        SourcePage old = page(net, "", only, start.next);
        t.ok(old.totalTitles == 241 && old.games.get(0).title.startsWith("Orbit"),
                "an in-flight refresh does not change the pinned window");
        t.rejected("a cursor cannot jump to a different query", () -> page(net, "new", only, start.next));
        t.rejected("a cursor cannot jump to a different system", () -> page(net, "", Arrays.asList("A800"), start.next));
        trimCache();
        lists = new Lists();
        for (String code : SYSTEMS)
            lists.add(code, games("Orbit", 127));
        Net multi = new Net(lists);
        List<String> targets = new ArrayList<>(SYSTEMS);
        targets.add("32X");
        targets.add("unknown");
        lists.delay = 15;
        AtomicInteger last = new AtomicInteger(), published = new AtomicInteger();
        ArchiveShelf.Progress preview = new ArchiveShelf.Progress() {
            public int wanted() {
                return ArchiveShelf.PAGE;
            }
            public void publish(int done, int count, int hits, int n, List<Game> extra) {
                if (done <= last.get() || done >= count || count != SYSTEMS.size() || n > hits)
                    throw new AssertionError("invalid progress");
                last.set(done);
                published.addAndGet(extra.size());
            }
        };
        ExecutorService workers = Executors.newFixedThreadPool(3);
        try {
            SourcePage initial = SourcePage.read(multi, TYPE, "órBiT", targets, SourcePage.FIRST, workers, preview);
            t.ok(published.get() == 80 && last.get() > 0 && lists.peak.get() <= 2
                    && lists.calls.size() == SYSTEMS.size() && !lists.calls.contains(ArchiveSets.SYSTEMS.get("DS").get(0)),
                    "early results, bounded parallelism and no disabled, unknown or duplicate system reads");
            Set<String> found = all(multi, "órBiT", targets, initial);
            Set<String> separate = new HashSet<>();
            for (String system : SYSTEMS) {
                List<String> single = Collections.singletonList(system);
                separate.addAll(all(multi, "orbit", single, page(multi, "orbit", single, SourcePage.FIRST)));
            }
            t.ok(found.equals(separate) && found.size() == 127 * SYSTEMS.size() && lists.calls.size() == SYSTEMS.size(),
                    "global search equals all individual searches, including systems after the first three");
            trimCache();
            lists.calls.clear();
            SourcePage home = page(multi, "", targets, SourcePage.FIRST);
            t.ok(lists.calls.size() == 1 && home.totalTitles < 0 && home.next != null,
                    "opening Home reads one console and does not report a misleading total");
            t.ok(all(multi, "", targets, home).equals(found), "browsing rotates every console, including late partial pages");
            int requests = lists.calls.size();
            CancelScope scope = openCancelScope(new AtomicBoolean(true));
            try {
                t.rejected("switched-away search stops before a new request",
                        () -> SourcePage.read(multi, TYPE, "orbit", targets, SourcePage.FIRST, workers));
            } finally {
                scope.close();
            }
            t.ok(requests == lists.calls.size(), "cancelled search cannot enqueue extra metadata");
            trimCache();
            Lists colour = new Lists();
            String shared = "ef_snk_neogeo_Pocket_neogeo_pocket_color_no-intro_2024";
            colour.documents.put(shared, document(shared,
                    row("SNK - NeoGeo Pocket (No-Intro 2024-04-18)/Orbit Boy.zip", 40) + ","
                    + row("SNK - NeoGeo Pocket Color (No-Intro 2024-04-18)/Orbit Colour.zip", 80)));
            SourcePage dual = SourcePage.read(new Net(colour, true), TYPE, "orbit", Arrays.asList("NGP", "NGPC"),
                    SourcePage.FIRST, workers);
            t.ok(dual.games.size() == 2 && dual.totalTitles == 2 && dual.failedParts == 0 && dual.loadedParts == 2
                    && Collections.frequency(colour.calls, shared) == 1, "one read for a shared list, both platforms with distinct releases");
            trimCache();
            Lists parts = new Lists();
            List<String> ds = ArchiveSets.SYSTEMS.get("DS");
            String hash = ",\"sha1\":\"0123456789abcdef0123456789abcdef01234567\"}";
            parts.documents.put(ds.get(0), document(ds.get(0), row("Orbit (USA).zip", 505).replace("}", hash)));
            parts.documents.put(ds.get(2), document(ds.get(2), row("copy/Orbit (USA).zip", 505).replace("}", hash)
                    + "," + row("Orbit (Europe).zip", 506) + "," + row("Late Find (Europe).zip", 4096)));
            SourcePage dsPage = page(new Net(parts), "", Arrays.asList("DS"), SourcePage.FIRST);
            t.ok(dsPage.totalTitles == 2 && dsPage.games.size() == 3 && dsPage.failedParts == ds.size() - 2
                    && dsPage.loadedParts == 2, "a missing DS part cannot hide a later part or duplicate mirrored editions");
            t.ok(page(new Net(parts), "late find", Arrays.asList("DS"), SourcePage.FIRST).totalTitles == 1,
                    "search reads a late DS part even when the first part has no hits");
            t.ok(SourceCheck.read(new Net(parts), TYPE, "DS").state == SourceCheck.ISSUE,
                    "partial diagnostic is labelled separately from a successful full total");
            t.rejected("all unreachable Archive lists are an error, never a successful zero", () ->
                    page(new Net(new Lists(), true), "none", Arrays.asList("DS"), SourcePage.FIRST));
            Lists noHits = new Lists();
            SourcePage unrelated = page(new Net(noHits), "unrelated", Arrays.asList("Supervision"), SourcePage.FIRST);
            t.ok(unrelated.games.isEmpty() && unrelated.next == null,
                    "a removed homebrew-only system has no Archive catalogue");
            t.ok(noHits.calls.isEmpty(), "removed catalogues are not contacted");
        } finally {
            workers.shutdownNow();
            trimCache();
        }
    }
}
