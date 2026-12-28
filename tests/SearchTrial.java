package nl.duodeck;

import android.app.job.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.InternetArchive.*;

final class SearchTrial {
    final Checks t;
    SearchTrial(Checks t) { this.t = t; }

    private void log(String s) { t.log.append('\n').append(s); }
    private static long now() { return SystemClock.elapsedRealtime(); }
    private static String on(String type) { return "on." + RomSources.id(type); }
    private static int size(SearchIndex db, String table) {
        return (int) DatabaseUtils.queryNumEntries(db.getReadableDatabase(), table);
    }
    private static Game game(String name, String code, String type) {
        return new Game(name, code, RomSources.name(type));
    }

    void run(Context c, String mode) throws Exception {
        SharedPreferences p = Transfer.prefs(c);
        if (!Build.MODEL.contains("SDK") || new Vault(c).has(Vault.ACCOUNT) || p.contains("jobId"))
            throw new AssertionError("requires isolated emulator without account or transfer");
        ArchiveCache.init(c.getCacheDir());
        if (mode.equals("migrated")) {
            upgrade(c, p);
            return;
        }
        Map<String, ?> old = p.getAll();
        SharedPreferences.Editor start = p.edit(), restore = p.edit();
        Set<String> keys = new HashSet<>(Arrays.asList(IndexRefresh.AUTO, "followRoot", "introDone",
                "catalogues", "filter", "query", "uiLanguage", "swap", "single", "directOnly",
                IndexRefresh.LAST, IndexRefresh.MISSED));
        for (String code : Systems.all)
            keys.add("hide." + code);
        for (RomSources.Spec spec : RomSources.SPECS)
            keys.add(on(spec.type));
        for (String key : keys) {
            Object value = old.get(key);
            if (value instanceof Boolean)
                restore.putBoolean(key, (Boolean) value);
            else if (value instanceof Long)
                restore.putLong(key, (Long) value);
            else if (value instanceof Integer)
                restore.putInt(key, (Integer) value);
            else if (value instanceof String)
                restore.putString(key, (String) value);
            else
                restore.remove(key);
        }
        boolean ui = mode.equals("screen") || mode.equals("offline");
        boolean job = mode.equals("job");
        for (RomSources.Spec spec : RomSources.SPECS)
            start.putBoolean(on(spec.type), mode.equals("store") ? spec.type.equals(RomSources.ROMSFUN)
                    : !ui && !job || spec.type.equals(TYPE));
        for (String code : Systems.all)
            start.putBoolean("hide." + code, job && !"32X".equals(code) || mode.equals("store") && !"GBA".equals(code));
        if (job)
            start.remove(IndexRefresh.LAST).remove(IndexRefresh.MISSED);
        start.putBoolean("introDone", true).putBoolean("catalogues", false).putBoolean("followRoot", false)
                .putBoolean(IndexRefresh.AUTO, mode.equals("unit")).putString("query", "").putString("filter", "Alles")
                .putString("uiLanguage", "nl").putBoolean("swap", false).putBoolean("directOnly", false).commit();
        try {
            if (mode.equals("unit"))
                checks(c, p);
            else if (mode.equals("measure"))
                measure(c);
            else if (mode.equals("broad"))
                broad(c);
            else if (mode.equals("capacity"))
                capacity(c);
            else if (mode.equals("sites"))
                sites(c);
            else if (mode.equals("store"))
                shop(c);
            else if (job)
                job(c, p);
            else if (ui)
                screen(c, mode.equals("offline"));
            else
                throw new AssertionError("unknown index test");
        } finally {
            restore.commit();
            trimCache();
        }
    }

    /** Set up the release before the update using the previous version's real settings and a
     * temporary Android Documents folder. This test never changes the installation's preferences. */
    private void upgrade(Context c, SharedPreferences p) throws Exception {
        android.net.ConnectivityManager cm = c.getSystemService(android.net.ConnectivityManager.class);
        t.ok(cm.getActiveNetwork() == null, "upgrade verification runs without network");
        t.ok("en".equals(p.getString(T.KEY, "")) && !p.getBoolean("unzip", true)
                && p.getStringSet("stars", Collections.emptySet()).size() == 1, "language, ZIP setting and favorite preserved");
        t.ok(Systems.follows(p) && new HashSet<>(IndexRefresh.scope(c, p)).equals(new HashSet<>(Arrays.asList("DS", "GBA"))),
                "two ES-DE folders recognized under the same retained SAF permission");
        for (RomSources.Spec spec : RomSources.SPECS)
            t.ok(p.getBoolean(on(spec.type), true) == spec.type.equals(TYPE), "old switch " + spec.type);
        java.io.File dir = new java.io.File(c.getCacheDir(), "archive-catalogue-v1");
        String[] old = dir.list((d, n) -> n.matches("ia-[0-9]+[.]bin"));
        t.ok(old != null && old.length >= 5, "old numbered metadata cache present");
        Net net = new Net(Net.HTTPS).catalogue(false, true);
        SearchIndex db = net.index = SearchIndex.of(c);
        db.warm();
        for (String code : Arrays.asList("DS", "GBA")) {
            SourcePage page = SourcePage.read(net, TYPE, "", Collections.singletonList(code), SourcePage.FIRST, null);
            t.ok(page.totalTitles > 1500 && page.failedParts == 0
                    && page.games.stream().allMatch(g -> g.offline && !g.available() && g.offer == null && g.system.equals(code)),
                    "re-indexed " + code + " after upgrade without network");
        }
        String[] left = dir.list((d, n) -> n.matches("ia-[0-9]+[.]bin"));
        t.ok(left != null && left.length == 0, "retired cache names cleared");
        Set<String> approved = new HashSet<>(SETS.get("DS"));
        approved.addAll(SETS.get("GBA"));
        t.ok(db.archive.stamps().keySet().equals(approved), "only retained collections imported");
        SourcePage starred = SourcePage.read(net, TYPE, "007 everything", Arrays.asList("GBA"), SourcePage.FIRST, null);
        t.ok(starred.games.stream().anyMatch(g -> p.getStringSet("stars", Collections.emptySet()).contains(g.key())),
                "old favorite matches its new filtered offline title");
        log("UPGRADE old=" + old.length + " retained=" + approved.size() + " obsolete=" + (old.length - approved.size()));
    }

    private void checks(Context c, SharedPreferences prefs) throws Exception {
        String item = SETS.get("32X").get(0);
        String ds = SETS.get("DS").get(0);
        IaFile accepted = record(item, "Blackthorne (USA).zip", 51, "", "", "");
        IaFile second = record(item, "BC Racers (USA).zip", 49, "", "", "");
        t.ok(Retail.match("32X", accepted) != null && Retail.match("32X", second) != null,
                "reference edition in the matching system");
        for (String unwanted : Arrays.asList("Demo", "Beta 1", "Kiosk", "Proto", "Unl", "Aftermarket",
                "Trainer", "Alpha", "Pirate", "Hack", "Sample", "Homebrew", "Update", "Bad Dump",
                "Translation", "Not for resale", "Firmware", "Program", "Video", "BIOS", "DLC", "Unknown"))
            t.ok(Retail.match("32X", record(item, "Blackthorne (USA) (" + unwanted + ").zip", 99, "", "", "")) == null,
                    "exclude " + unwanted);
        t.ok(Retail.match("32X", record(item, "ClayFighter 2 (USA) (Proto).zip", 13, "", "", "")) == null
                && Retail.match("32X", record(item, "Hacks/Blackthorne (USA).zip", 51, "", "", "")) == null
                && Retail.match("32X", record(item, "Unknown title (USA).zip", 44, "", "", "")) == null
                && Retail.match("DS", accepted) == null, "exact name, path and system proof required");
        String gb = SETS.get("GB").get(0), gbc = SETS.get("GBC").get(0);
        t.ok(Retail.match("GB", record(gb, "Game Boy Aging Cartridge (World).zip", 80, "", "", "")) == null,
                "an official hardware diagnostic is not a game");
        t.ok(Retail.match("GBC", record(gbc, "Test Drive 6 (USA) (GB Compatible).zip", 100, "", "", "")) != null,
                "a word in the title is not a diagnostic tag");
        String arm = SETS.get("Archimedes").get(0);
        t.ok(Retail.match("Archimedes", record(arm, "Air Supremacy (United Kingdom).7z", 300, "", "", "")) != null
                && Retail.match("Archimedes", record(arm, "Air Supremacy (United Kingdom) (Demo).7z", 300, "", "", "")) == null
                && Retail.match("Archimedes", record(arm, "ALPS Support Disc (United Kingdom).7z", 300, "", "", "")) == null,
                "Acorn games require a matching original release, no tools or demos");
        String bbc = SETS.get("BBCMicro").get(0);
        t.ok(Retail.match("BBCMicro", record(bbc, "Arcadians (1982)(Acornsoft).zip", 300, "", "", "")) != null
                && Retail.match("BBCMicro", record(bbc, "Arcadians (1982)(Unknown).zip", 300, "", "", "")) == null,
                "BBC Micro title and publisher both agree with the MAME disk list");
        for (String example : Arrays.asList("A7800|Atari 7800 Development Card (USA)", "Lynx|LCD Tester Vers. 0.90 (USA)",
                "GBC|GB Memory Multi Menu (Japan)", "FDS|FMC Disk Card Checker Ver 1.3 (Japan)",
                "SNES|Super NES Control Deck Tester (USA)", "N64|EEPROM & SRAM Erase Program (USA)",
                "DS|100 Classic Books (USA)", "DS|Korg DS-10 Synthesizer (USA)",
                "DS|1000 Cooking Recipes from Elle a Table (Europe) (En,Fr,De,Es,It) (NDSi Enhanced)",
                "GBC|Pocket Music (Europe) (En,Fr,De,Es,It)", "CD32|Video Creator (Europe)",
                "PCECD|1552 Tenka Tairan (JP) (Unknown)")) {
            int split = example.indexOf('|');
            String code = example.substring(0, split);
            t.ok(Retail.match(code, record(SETS.get(code).get(0), example.substring(split + 1) + ".zip",
                    100, "", "", "")) == null, "exclude hardware, media and unknown edition " + code);
        }
        String cdtv = SETS.get("CDTV").get(0), cd32 = SETS.get("CD32").get(0);
        t.ok(Retail.match("CDTV", record(cdtv, "Garden Fax - Garden Plants (USA).zip", 100, "", "", "")) == null
                && Retail.match("CDTV", record(cdtv, "Welcome to CDTV Multimedia (USA).zip", 100, "", "", "")) == null
                && Retail.match("CDTV", record(cdtv, "17 Bit - Continuation Disc (Europe).zip", 100, "", "", "")) == null,
                "reference discs and utility compilations are not CDTV games");
        t.ok(Retail.match("CDTV", record(cdtv, "Lemmings (Europe).zip", 100, "", "", "")) != null
                && Retail.match("CDTV", record(cdtv, "Defender of the Crown II (Europe).zip", 100, "", "", "")) != null,
                "reviewed CDTV games remain visible");
        t.ok(Retail.match("CD32", record(cd32, "Communicator (Germany) (En,De).chd", 100, "", "", "")) == null
                && Retail.match("CD32", record(cd32, "CD Micro French (Europe).chd", 100, "", "", "")) == null
                && Retail.match("CD32", record(cd32, "Worms (Europe) (En,Fr,De).chd", 100, "", "", "")) != null,
                "CD32 hardware and language software stay separate from actual games");
        t.ok(Retail.match("PCECD", record(SETS.get("PCECD").get(0), "1552 Tenka Tairan (JP).7z",
                100, "", "", "")) != null, "reviewed short edition remains allowed");
        t.ok(Retail.match("DS", record(SETS.get("DS").get(0), "Cooking Mama (USA).zip",
                100, "", "", "")) != null, "an actual cooking game remains visible");
        String testName = "search-trial.db";
        SQLiteDatabase.deleteDatabase(new java.io.File(c.getNoBackupFilesDir(), testName));
        try (SearchIndex db = new SearchIndex(c, testName)) {
            long from = now();
            db.warm();
            log("SEED rows=" + size(db, "seed") + " loadMs=" + (now() - from));
            t.ok(size(db, "seed") > 30000 && db.getReadableDatabase().isWriteAheadLoggingEnabled(), "seed and WAL");
            List<Game> hint = db.archive.preview(Arrays.asList("DS"), "layton", 60, null);
            t.ok(hint.size() >= 5 && hint.stream().allMatch(g -> g.offline && !g.available()
                    && g.system.equals("DS") && g.offer == null && g.indexSource.equals(TYPE)), "starter titles are labels only");
            t.ok(db.archive.preview(Arrays.asList("32X"), "layton", 60, null).isEmpty(), "scope applies to starter list");
            t.ok(db.archive.preview(Arrays.asList("DS"), "korg", 60, null).isEmpty()
                    && db.archive.preview(Arrays.asList("DS"), "1000 cooking recipes", 60, null).isEmpty(),
                    "non-game labels do not reappear during first synchronization");
            long stamp = System.currentTimeMillis() - 1500;
            Snapshot a = new Snapshot(Arrays.asList(accepted, second), stamp, true);
            t.ok(db.archive.put(item, a, null) && size(db, "edition") == 2, "atomic two-row snapshot");
            t.ok(!db.archive.put(item, new Snapshot(a.rows, stamp + 50, false), null)
                    && !db.archive.put("unknown", a, null)
                    && !db.archive.put(item, new Snapshot(Collections.emptyList(), stamp + 50, true), null),
                    "no test transport, unreviewed id or empty replacement");
            t.rejected("cancelled index insert", () -> db.archive.put(item,
                    new Snapshot(a.rows, stamp + 200, true), new AtomicBoolean(true)));
            t.ok(db.archive.stamps().get(item) == stamp && size(db, "edition") == 2, "prior data survives cancellation");
            t.ok(!db.archive.put(item, new Snapshot(Collections.singletonList(second), stamp - 1, true), null),
                    "older response cannot replace newer item");
            List<String> scope = Arrays.asList("32X");
            Map<String, ArchiveIndex.Slice> hit = db.archive.read(Arrays.asList(item),
                    new String[]{"thorn", "black"}, false, null);
            t.ok(hit.get(item).rows.size() == 1 && hit.get(item).rows.get(0).name.equals(accepted.name),
                    "non-prefix and unordered words find the full edition");
            t.ok(db.archive.read(Arrays.asList(item), new String[]{"x' OR 1=1 --"}, true, null).get(item).rows.isEmpty(),
                    "bound SQL never interprets the term");
            Net net = new Net(Net.HTTPS);
            net.index = db;
            SourcePage live = SourcePage.read(net, TYPE, "thorne", scope, SourcePage.FIRST, null);
            t.ok(live.totalTitles == 1 && live.games.get(0).available(), "current validated row keeps its edition");
            Game label = SearchIndex.card("Blackthorne", "32X", TYPE);
            t.ok(Store.indexMatch(label, live.games.get(0))
                    && !Store.indexMatch(SearchIndex.card("Blackthorne", "SNES", TYPE), live.games.get(0))
                    && !Store.indexMatch(SearchIndex.card("Blackthorne II", "32X", TYPE), live.games.get(0))
                    && !Store.indexMatch(SearchIndex.card("Blackthorne", "32X", HexRom.TYPE), live.games.get(0)),
                    "activating an index card requires the exact source, system and game");
            SQLiteDatabase sql = db.getWritableDatabase();
            // Change only one field of a hit that was just read from SQLite. The in-memory
            // validation cache cannot ever substitute a different file for a current row.
            sql.execSQL("UPDATE edition SET bytes=0 WHERE name=?", new Object[]{accepted.name});
            t.ok(db.archive.read(Arrays.asList(item), new String[]{"thorn"}, true, null).isEmpty(),
                    "a cached match cannot hide invalid bytes on disk");
            sql.execSQL("UPDATE edition SET bytes=?,crc='facedbad' WHERE name=?", new Object[]{accepted.bytes, accepted.name});
            t.ok(db.archive.read(Arrays.asList(item), new String[]{"thorn"}, true, null).get(item)
                    .rows.get(0).crc32.equals("facedbad"), "a changed checksum must replace the prior match");
            sql.execSQL("UPDATE edition SET crc=? WHERE name=?", new Object[]{accepted.crc32, accepted.name});
            sql.execSQL("UPDATE part SET stamp=?", new Object[]{stamp - CACHE_TTL});
            t.ok(db.archive.read(Arrays.asList(item), new String[]{"black"}, false, null).isEmpty(), "expired not live");
            SourcePage stale = SourcePage.read(net.catalogue(false, true), TYPE, "Black", scope, SourcePage.FIRST, null);
            t.ok(stale.totalTitles == 1 && stale.games.get(0).offline && !stale.games.get(0).available()
                    && stale.games.get(0).offer == null && stale.games.get(0).indexStamp == stamp - CACHE_TTL,
                    "stale offline results carry zero download capability");
            t.rejected("missing offline item cannot open a connection", () ->
                    SourcePage.read(net.catalogue(false, true), TYPE, "", Arrays.asList("DS"), SourcePage.FIRST, null));
            t.ok(db.archive.put(item, new Snapshot(Arrays.asList(second), stamp, true), null)
                    && size(db, "edition") == 1 && db.archive.read(Arrays.asList(item), new String[]{"thorne"}, true, null)
                            .get(item).rows.isEmpty(), "replacement drops obsolete rows and commits as a unit");
            sql.execSQL("UPDATE edition SET name='https://invalid.invalid/unknown.zip'");
            t.ok(db.archive.read(Arrays.asList(item), new String[0], true, null).isEmpty(), "malformed restored row excluded");
            db.archive.remove(item);
            t.ok(size(db, "edition") == 0 && !db.archive.stamps().containsKey(item)
                    && !db.archive.retained(item, stamp), "withdrawal cascades to editions and fallback titles");
            sql.execSQL("CREATE TRIGGER reject_insert BEFORE INSERT ON edition BEGIN SELECT raise(ABORT,'disk'); END");
            t.ok(!db.archive.put(item, a, null) && size(db, "part") == 0, "storage failure cannot publish incomplete header");
            sql.execSQL("DROP TRIGGER reject_insert");
            t.ok(db.archive.put(item, a, null), "restore after failure");
            IaFile tool = record(item, "Blackthorne (USA) (Demo).zip", 30, "", "", "");
            Snapshot replaced = new Snapshot(Arrays.asList(tool), stamp + 50, true);
            t.ok(!db.archive.put(item, replaced, null) && !db.archive.retained(item, stamp)
                    && size(db, "edition") == 0, "source with only non-game files drops old confirmed rows");
            t.ok(db.archive.put(item, a, null), "current item usable after replacement");
            cards(db, prefs, stamp);
            refresh(c, db, prefs, item, ds);
            prefs.edit().putBoolean(on(TYPE), false).commit();
            t.ok(db.archive.read(Arrays.asList(item), new String[0], true, null).isEmpty()
                    && db.archive.preview(Arrays.asList("DS"), "layton", 60, null).isEmpty(), "disabled Archive immediately excluded");
            db.forget(TYPE);
            t.ok(size(db, "seed") + size(db, "edition") + size(db, "part") == 0, "source deletion also clears startup hints");
        } finally {
            SQLiteDatabase.deleteDatabase(new java.io.File(c.getNoBackupFilesDir(), testName));
        }
    }

    private void cards(SearchIndex db, SharedPreferences prefs, long stamp) throws Exception {
        String type = BlueRoms.TYPE;
        List<String> visible = Arrays.asList("GBA"), types = Arrays.asList(type);
        Game g = game("Île d'Azur & Café", "GBA", type);
        g.link = "https://invalid.invalid/private?apikey=simulated";
        g.description = "token=simulated";
        g.file = "private?signature=simulated";
        db.recordCards(type, "GBA", 1, Arrays.asList(g, g, game("token=simulated", "GBA", type)), stamp);
        db.recordCards(type, "", 0, Arrays.asList(game("token=simulated", "GBA", type)), stamp);
        db.recordCards("torznab", "GBA", 1, Arrays.asList(g), stamp);
        db.recordCards("newznab", "GBA", 1, Arrays.asList(g), stamp);
        t.ok(size(db, "card") == 1 && size(db, "visit") == 1, "deduplicated, public built-ins only");
        List<Game> result = db.cards(visible, types, "café dazur ile", 10, null);
        t.ok(result.size() == 1 && result.get(0).offline && !result.get(0).available()
                && result.get(0).link.isEmpty(), "accents, apostrophes, multiword query");
        try (Cursor c = db.getReadableDatabase().rawQuery("SELECT * FROM card", null)) {
            t.ok(c.moveToNext(), "one sanitized record");
            for (int i = 0; i < c.getColumnCount(); i++)
                t.ok(!c.getString(i).contains("simulated"), "no session or token in " + c.getColumnName(i));
        }
        db.recordCards(type, "", 0, Arrays.asList(game("Second Entry", "GBA", type)), stamp);
        t.ok(size(db, "card") == 2 && size(db, "visit") == 1, "query results indexed without replaying queries");
        t.ok(db.cards(Arrays.asList("DS"), types, "cafe", 10, null).isEmpty(), "other system excluded");
        t.rejected("cancelled card search", () -> db.cards(visible, types, "cafe", 3, new AtomicBoolean(true)));
        prefs.edit().putBoolean(on(type), false).commit();
        t.ok(db.cards(visible, types, "cafe", 10, null).isEmpty(), "toggle immediately excludes local rows");
        db.forget(type);
        t.ok(size(db, "card") == 0 && size(db, "visit") == 0, "clear search and refresh plan when disabled");
        prefs.edit().putBoolean(on(type), true).commit();
    }

    private void refresh(Context c, SearchIndex db, SharedPreferences prefs, String item, String ds) throws Exception {
        List<SearchIndex.Visit> plans = new ArrayList<>();
        for (int i = 0; i < 21; i++)
            plans.add(new SearchIndex.Visit(HexRom.TYPE, Integer.toString(i), 3));
        plans.add(new SearchIndex.Visit(BlueRoms.TYPE, "GBA", 1));
        plans.add(new SearchIndex.Visit(RomSources.ROMSFUN, "DS", 1));
        List<SearchIndex.Visit> order = IndexRefresh.rotate(plans);
        t.ok(order.size() == plans.size() && order.get(0) == plans.get(0) && order.get(1) == plans.get(21)
                && order.get(2) == plans.get(22) && order.get(3) == plans.get(1),
                "other public sites get a turn before the first site takes the entire budget");
        JobInfo job = IndexRefresh.job(c, true);
        t.ok(job.isPeriodic() && job.isRequireBatteryNotLow() && job.isRequireStorageNotLow()
                && job.getRequiredNetwork().hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                && !job.isPersisted(), "periodic refresh only with power, storage and unmetered network");
        long stamp = System.currentTimeMillis();
        List<String> calls = new ArrayList<>();
        IndexRefresh.Reader reader = new IndexRefresh.Reader() {
            @Override public List<Game> page(String type, List<String> systems, int pages) throws Exception {
                calls.add(type + "/" + systems.get(0));
                if (HexRom.TYPE.equals(type))
                    throw new java.io.IOException();
                return Arrays.asList(game("New title", "GBA", type));
            }
            @Override public boolean item(String id) { calls.add(id); return true; }
        };
        db.recordCards(HexRom.TYPE, "GBA", 1, Arrays.asList(game("Prior", "GBA", HexRom.TYPE)), stamp - SearchIndex.DAY - 500);
        db.recordCards(BlueRoms.TYPE, "GBA", 1, Arrays.asList(game("Prior", "GBA", BlueRoms.TYPE)), stamp - SearchIndex.DAY - 100);
        db.recordCards(BlueRoms.TYPE, "DS", 1, Arrays.asList(game("Prior", "DS", BlueRoms.TYPE)), stamp - SearchIndex.DAY * 2);
        List<String> selected = Arrays.asList("GBA", "32X");
        IndexRefresh.Counts counts = IndexRefresh.update(db, selected, stamp, new AtomicBoolean(), () -> true, reader);
        t.ok(counts.ok == 3 && counts.skipped == 1 && counts.failed == 1 && calls.size() == 4 && !calls.contains(item)
                && !calls.contains(ds) && !calls.contains(BlueRoms.TYPE + "/DS"), "skip fresh, isolate failing source and hidden system");
        t.ok(db.cards(selected, Arrays.asList(BlueRoms.TYPE), "new title", 10, null).size() == 1
                && db.cards(selected, Arrays.asList(HexRom.TYPE), "prior", 10, null).size() == 1, "new result and unchanged failed source");
        calls.clear();
        IndexRefresh.update(db, selected, stamp, new AtomicBoolean(), () -> false, reader);
        IndexRefresh.update(db, selected, stamp, new AtomicBoolean(true), () -> true, reader);
        t.ok(calls.isEmpty(), "blocked and cancelled jobs do not contact sources");
        prefs.edit().putBoolean(IndexRefresh.AUTO, false).commit();
        IndexRefresh.update(db, selected, stamp, new AtomicBoolean(), () -> true, reader);
        t.ok(calls.isEmpty(), "no automatic request with preference off");
    }

    private static long median(List<Long> elapsed) {
        Collections.sort(elapsed);
        return elapsed.get(elapsed.size() / 2);
    }

    private Set<String> editions(Net net, String query, List<String> systems, ExecutorService pool) throws Exception {
        SourcePage.Cursor cursor = SourcePage.FIRST;
        Set<String> seen = new LinkedHashSet<>();
        do {
            SourcePage page = SourcePage.read(net, TYPE, query, systems, cursor, pool);
            if (page.failedParts != 0)
                throw new AssertionError("partial Archive data not comparable");
            for (Game g : page.games) {
                if (!g.available() || !seen.add(g.system + "\n" + g.offer.identity()))
                    throw new AssertionError("unavailable or duplicate edition");
            }
            cursor = page.next;
        } while (cursor != null);
        return seen;
    }

    /** Compare identical edition sets in one process. The control bypasses only SQLite.
     * This is not a comparison between the old and new list of allowed titles. */
    private void measure(Context c) throws Exception {
        SearchIndex index = SearchIndex.of(c);
        index.warm();
        Net fast = new Net(Net.HTTPS), scan = new Net(Net.HTTPS);
        fast.index = index;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Map<String, Long> stamps = index.archive.stamps();
            t.ok(stamps.size() == ArchiveSets.ITEMS.size() && stamps.values().stream().allMatch(InternetArchive::valid),
                    "all current Archive snapshots available for A/B comparison");
            List<String> scope = ArchiveShelf.systems(Systems.all);
            for (String term : Arrays.asList("layton", "super", "troid", "pokemon", "zelda legend", "unmatchablezzzz")) {
                List<Long> a = new ArrayList<>(), b = new ArrayList<>();
                int found = 0;
                for (int attempt = 0; attempt < 8; attempt++) {
                    boolean forward = attempt % 2 == 0;
                    long start = now();
                    Set<String> first = editions(forward ? scan : fast, term, scope, pool);
                    long mid = now();
                    Set<String> second = editions(forward ? fast : scan, term, scope, pool);
                    long end = now();
                    if (attempt > 0) {
                        a.add(forward ? mid - start : end - mid);
                        b.add(forward ? end - mid : mid - start);
                    }
                    t.ok(new ArrayList<>(first).equals(new ArrayList<>(second)), "same editions and order " + term);
                    found = second.size();
                }
                log("BENCH term=" + term + " systems=" + scope.size() + " editions=" + found
                        + " scanMs=" + median(a) + " sqliteMs=" + median(b));
            }
            log("INDEX dataKiB=" + (index.getReadableDatabase().getPageSize()
                    * DatabaseUtils.longForQuery(index.getReadableDatabase(), "PRAGMA page_count", null) / 1024)
                    + " rows=" + size(index, "edition") + " snapshots=" + size(index, "part"));
        } finally {
            pool.shutdownNow();
        }
    }

    /** Separate stress test with synthetic names. No network or files involved. */
    /** A single-letter search is the worst case for an infix index. Measure when
     * the first names appear separately from producing the final sorted counts. */
    private void broad(Context c) throws Exception {
        SearchIndex db = SearchIndex.of(c);
        db.warm();
        Net fast = new Net(Net.HTTPS);
        fast.index = db;
        List<String> scope = ArchiveShelf.systems(Systems.all);
        t.ok(db.archive.stamps().size() == ArchiveSets.ITEMS.size(), "broad test starts with local items");
        for (String term : Arrays.asList("super", "super", "ma", "a", "layton")) {
            long rows;
            try (android.database.Cursor cursor = db.getReadableDatabase().rawQuery(
                    "SELECT count(*) FROM edition WHERE instr(words,?)>0", new String[]{term})) {
                cursor.moveToFirst();
                rows = cursor.getLong(0);
            }
            long start = now();
            long[] times = {-1, -1};
            Set<String> interim = new HashSet<>();
            SourcePage result = SourcePage.read(fast, TYPE, term, scope, SourcePage.FIRST, null,
                    new ArchiveShelf.Progress() {
                        public int wanted() { return ArchiveShelf.PAGE; }
                        public void local(List<Game> labels) {
                            if (!labels.isEmpty() && times[0] < 0)
                                times[0] = now() - start;
                            for (Game g : labels) {
                                if (g.available() || !g.offline || !scope.contains(g.system))
                                    throw new AssertionError("incorrect capability or scope " + g.system);
                                if (!searchText(g.title).contains(term))
                                    throw new AssertionError("incorrect term " + term + " on " + g.system + " len=" + g.title.length());
                                if (!interim.add(g.groep()))
                                    throw new AssertionError("duplicate preview " + term + " after " + interim.size());
                            }
                        }
                        public void publish(int done, int count, int hits, int n, List<Game> extra) {
                            if (!extra.isEmpty() && times[1] < 0)
                                times[1] = now() - start;
                        }
                    });
            long end = now() - start;
            log("WIDE term=" + term + " candidates=" + rows + " titleGroups=" + result.totalTitles
                    + " labelMs=" + times[0] + " previewMs=" + times[1] + " endMs=" + end);
            t.ok(result.failedParts == 0 && result.totalTitles > 0 && result.totalTitles <= rows
                    && !result.games.isEmpty() && interim.size() <= ArchiveShelf.PAGE, "bounded first results " + term);
            if (rows > 1000)
                t.ok(interim.size() == ArchiveShelf.PAGE && times[0] >= 0 && times[0] <= times[1],
                        "preview appears before sorting all results " + term);
        }
    }

    private void capacity(Context c) throws Exception {
        String name = "index-capacity.db";
        SQLiteDatabase.deleteDatabase(new java.io.File(c.getNoBackupFilesDir(), name));
        try (SearchIndex db = new SearchIndex(c, name)) {
            long base = System.currentTimeMillis() - 15000;
            List<String> types = Arrays.asList(HexRom.TYPE, RomSources.ROMSFUN);
            List<String> targets = Arrays.asList("GBA", "DS");
            long started = now();
            for (int block = 0; block < 31; block++) {
                String type = types.get(block % types.size());
                List<Game> batch = new ArrayList<>();
                for (int i = 0; i < 1000; i++) {
                    int number = block * 1000 + i;
                    batch.add(game("Search test " + number, targets.get(i % 2), type));
                }
                db.recordCards(type, "", 0, batch, base + block);
            }
            t.ok(size(db, "card") == SearchIndex.MAX_CARDS && size(db, "visit") == 0,
                    "30k titles at capacity, no query history");
            long filled = now() - started;
            List<Long> common = new ArrayList<>(), rare = new ArrayList<>();
            for (int run = 0; run < 10; run++) {
                long t0 = now();
                List<Game> many = db.cards(Systems.all, types, "test", 240, null);
                long t1 = now();
                List<Game> few = db.cards(Systems.all, types, "30009", 240, null);
                long t2 = now();
                if (run > 0) {
                    common.add(t1 - t0);
                    rare.add(t2 - t1);
                }
                t.ok(many.size() == 240 && few.size() == 1 && few.get(0).system.equals("DS")
                        && few.get(0).offline && !few.get(0).available(), "bounded and precise results under load");
            }
            t.ok(db.cards(Arrays.asList("GBA"), types, "30009", 240, null).isEmpty(), "scope retained at capacity");
            t.ok(DatabaseUtils.queryNumEntries(db.getReadableDatabase(), "card", "stamp=?",
                    new String[]{Long.toString(base)}) == 0, "oldest block evicted first");
            log("CAPACITY rows=" + size(db, "card") + " fillMs=" + filled
                    + " commonMs=" + median(common) + " singleMs=" + median(rare));
            db.getWritableDatabase().execSQL("UPDATE card SET stamp=?", new Object[]{base - SearchIndex.MAX_AGE});
            t.ok(db.cards(targets, types, "test", 240, null).isEmpty(), "expired titles cannot leak into search");
            db.warm();
            t.ok(size(db, "card") == 0, "expired data pruned on open");
        } finally {
            SQLiteDatabase.deleteDatabase(new java.io.File(c.getNoBackupFilesDir(), name));
        }
    }

    private void sites(Context c) throws Exception {
        String name = "index-sites.db";
        SQLiteDatabase.deleteDatabase(new java.io.File(c.getNoBackupFilesDir(), name));
        try (SearchIndex db = new SearchIndex(c, name)) {
            Net net = new Net(Net.HTTPS);
            int hits = 0;
            for (RomSources.Spec spec : RomSources.SPECS) {
                String type = spec.type;
                if (TYPE.equals(type))
                    continue;
                String code = type.equals(Ps2Chd.TYPE) ? "PS2" : type.equals(MdkArcade.TYPE) ? "MAME" : "GBA";
                String term = type.equals(Ps2Chd.TYPE) ? "mafia" : type.equals(MdkArcade.TYPE) ? "pac-man" : "mario";
                long start = now();
                List<String> consoles = Collections.singletonList(code);
                try {
                    SourcePage page = SourcePage.read(net, type, term, consoles, SourcePage.FIRST, null);
                    long duration = now() - start;
                    db.recordCards(type, code, 0, page.games, System.currentTimeMillis());
                    List<Long> times = new ArrayList<>();
                    List<Game> labels = null;
                    for (int i = 0; i < 7; i++) {
                        long tick = SystemClock.elapsedRealtimeNanos();
                        labels = db.cards(consoles, Collections.singletonList(type), term, 240, null);
                        times.add((SystemClock.elapsedRealtimeNanos() - tick) / 1000);
                    }
                    Set<String> want = new HashSet<>(), got = new HashSet<>();
                    for (Group row : filter(Collections.singletonList(page.games), term, code, Collections.emptySet()))
                        want.add(row.first().groep());
                    for (Game g : labels) {
                        if (g.available() || !g.offline || !code.equals(g.system))
                            throw new AssertionError("unsafe index");
                        got.add(g.groep());
                    }
                    log("SITE type=" + type + " sourceMs=" + duration + " indexUs=" + median(times)
                            + " groups=" + want.size() + " local=" + got.size() + " matching=" + got.equals(want));
                    if (!want.isEmpty() && want.equals(got))
                        hits++;
                } catch (Exception offline) {
                    log("SITE type=" + type + " unavailable=" + offline.getClass().getSimpleName());
                }
            }
            t.ok(hits == RomSources.SPECS.size() - 1, "all other public sources return the same title groups");
            t.ok(size(db, "visit") == 0, "no search is added to background tasks");
        } finally {
            SQLiteDatabase.deleteDatabase(new java.io.File(c.getNoBackupFilesDir(), name));
        }
    }

    /** Use the public catalogue and the real store. Simulate a provider cooldown between
     * views. No automatic transfer, purchase, account, detail resolver or download. */
    private void shop(Context c) throws Exception {
        Main m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            t.awaitUi(() -> m.started && m.current == null && m.pending == 0, "source ready");
            t.runOnMainSync(() -> {
                m.query = "metroid";
                m.filter = "GBA";
                m.reload(true);
            });
            t.awaitUi(() -> m.pending == 0 && !m.rows.isEmpty(), "query against public source");
            Main.catalogIO.submit(() -> {}).get(12, TimeUnit.SECONDS);
            Set<String> keys = new HashSet<>();
            for (Group group : m.rows)
                if (group.available())
                    keys.add(group.first().groep());
            t.ok(!keys.isEmpty(), "public results stored before the cooldown");
            Net.recordHostCooldown("romsfun.com", 429, "30", null);
            long start = now();
            t.runOnMainSync(() -> {
                m.query = "troid";
                m.reload(true);
            });
            t.awaitUi(() -> m.pending == 0 && !m.errors.isEmpty() && m.rows.stream().anyMatch(group ->
                    RomSources.ROMSFUN.equals(group.first().indexSource)), "local infix after a real source search");
            Group pick = null;
            Set<String> local = new HashSet<>();
            for (Group group : m.rows) {
                Game g = group.first();
                if (RomSources.ROMSFUN.equals(g.indexSource)) {
                    local.add(g.groep());
                    if (g.title.equalsIgnoreCase("Metroid Fusion") || pick == null)
                        pick = group;
                }
            }
            t.ok(pick != null && local.containsAll(keys) && !pick.available(), "cached labels remain visible but not actionable");
            log("SHOP live=" + keys.size() + " restored=" + local.size() + " infixPollMs=" + (now() - start));
            Net.clearHostCooldown("romsfun.com");
            Store store = new Store(m, pick);
            t.runOnMainSync(store::open);
            t.awaitUi(() -> m.store == store && store.pending == 0, "selected game checked");
            t.ok(Store.indexMatch(pick.first(), store.selected) && store.selected.system.equals("GBA"),
                    "only an exact new live result enables the game action");
            t.ok(DownloadQueue.size(m) == 0 && !m.hasActiveDownload(), "no automatic file request");
        } finally {
            Net.clearHostCooldown("romsfun.com");
            t.runOnMainSync(m::finish);
        }
    }

    private void screen(Context c, boolean offline) throws Exception {
        Main m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            t.awaitUi(() -> m.started && m.current == null && m.pending == 0, "start");
            t.ok(m.network.online() != offline, "expected real Android network state");
            t.runOnMainSync(() -> {
                m.query = "layton";
                m.filter = "Alles";
                m.reload(true);
            });
            long start = now();
            t.awaitUi(() -> !m.rows.isEmpty(), "first shelf matches");
            long first = now() - start;
            t.awaitUi(() -> m.pending == 0 && m.archiveFlow == null, "completed Archive shelf");
            int all = m.rows.size();
            log("SHELF offline=" + offline + " firstPollMs=" + first + " endPollMs=" + (now() - start)
                    + " results=" + all + " matching=" + m.directPages.archiveTotal + " pending=" + m.pending);
            t.ok(all > 10 && all == m.directPages.archiveTotal, "search on the real shelf");
            t.ok(m.rows.stream().allMatch(row -> row.first().offline == offline && row.available() != offline),
                    "only validated connected offers actionable");
            t.ok((!m.errors.isEmpty()) == offline, "offline status matches network");
            if (offline) {
                Store entry = new Store(m, m.rows.get(0));
                t.runOnMainSync(entry::checkIndex);
                t.ok(entry.pending == 0 && entry.selected == null && entry.offers.isEmpty()
                        && entry.message().contains("Geen netwerkverbinding"),
                        "manual check in airplane mode cannot reactivate a recently verified offer");
            }
            t.runOnMainSync(() -> {
                m.query = "super";
                m.filter = "DS";
                m.reload(true);
            });
            t.awaitUi(() -> m.pending == 0 && m.rows.size() == ArchiveShelf.PAGE, "scoped index");
            t.ok(m.rows.stream().allMatch(row -> row.first().system.equals("DS")), "system filter on visible shelf");
            t.runOnMainSync(m::loadMoreBlue);
            t.awaitUi(() -> !m.blueLoadingMore && m.rows.size() > ArchiveShelf.PAGE, "more local results");
            t.ok(m.rows.stream().allMatch(g -> g.first().offline == offline)
                    && m.rows.stream().map(g -> g.first().groep()).distinct().count() == m.rows.size(),
                    "no duplicates or capability escalation when paging");
            t.runOnMainSync(() -> {
                m.query = "super";
                m.reload(true);
                m.query = "layton";
                m.reload(true);
                m.query = "blackthorne";
                m.filter = "32X";
                m.reload(true);
            });
            t.awaitUi(() -> m.pending == 0 && m.rows.size() == 1, "superseded searches terminate");
            t.ok("32X".equals(m.game().system) && m.game().title.equals("Blackthorne")
                    && m.game().offline == offline, "only last selection is shown");
            if ("yes".equals(t.opts.getString("capture"))) {
                t.runOnMainSync(() -> {
                    m.query = "layton";
                    m.filter = "Alles";
                    m.reload(true);
                });
                t.awaitUi(() -> m.pending == 0 && m.rows.size() == all, "capture shelf");
                SystemClock.sleep(2200);
                if (m.dual())
                    new LanguageChecks(t).capture(m, offline ? "index-offline" : "index-online");
                if ("yes".equals(t.opts.getString("menu"))) {
                    t.runOnMainSync(m::sourcesSettings);
                    t.awaitUi(() -> m.current != null, "source settings");
                    t.runOnMainSync(() -> m.current.getListView().setSelection(4));
                    if (m.dual())
                        new LanguageChecks(t).capture(m, "index-menu");
                }
                SystemClock.sleep(4500);
            }
        } finally {
            t.runOnMainSync(m::finish);
            t.waitForIdleSync();
        }
    }

    /** Real Android scheduler and real public metadata on one isolated system. Force only
     * the start time. The service's own connectivity, enablement and transfer gates still apply. */
    private void job(Context c, SharedPreferences prefs) throws Exception {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        SearchIndex db = SearchIndex.of(c);
        String item = SETS.get("32X").get(0);
        t.ok(IndexRefresh.suitable(c) && IndexRefresh.scope(c, prefs).equals(Arrays.asList("32X")),
                "unmetered Android test network and one visible system");
        Main m = (Main) t.startActivitySync(new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            t.awaitUi(() -> m.started && m.current == null && m.pending == 0, "job test shelf");
            Main.catalogIO.submit(() -> {}).get(5, TimeUnit.SECONDS);
            t.ok(jobs.getPendingJob(IndexRefresh.FIRST) == null && jobs.getPendingJob(IndexRefresh.PERIODIC) == null,
                    "no jobs with auto refresh off");
            Map<String,Long> previous = db.archive.stamps();
            Long stamp = previous.remove(item);
            t.ok(stamp != null && valid(stamp), "public list exists before simulating expiry");
            trimCache();
            ArchiveCache.remove(item);
            db.getWritableDatabase().execSQL("UPDATE part SET stamp=? WHERE item=?",
                    new Object[]{stamp - CACHE_TTL - 10, item});
            Net.recordHostCooldown("archive.org", 429, "30", null);
            try {
                SourcePage partial = SourcePage.read(m.net, TYPE, "black", Arrays.asList("32X"), SourcePage.FIRST, null);
                t.ok(partial.failedParts == 1 && !partial.games.isEmpty() && partial.games.stream()
                        .allMatch(g -> g.offline && !g.available() && g.offer == null && g.indexStamp > 0),
                        "a rate limit keeps expired labels usable without a stale transfer");
            } finally {
                Net.clearHostCooldown("archive.org");
            }
            t.runOnMainSync(m::sourcesSettings);
            t.awaitUi(() -> rowTop(m, 4) > 0, "automatic refresh preference");
            t.waitForIdleSync();
            int[] y = {-1};
            t.runOnMainSync(() -> y[0] = rowTop(m, 4));
            t.tapChoice(m, 4);
            t.awaitUi(() -> rowTop(m, 4) == y[0], "enabled switch stays under the fingertip");
            Main.catalogIO.submit(() -> {}).get(5, TimeUnit.SECONDS);
            t.ok(prefs.getBoolean(IndexRefresh.AUTO, false) && jobs.getPendingJob(IndexRefresh.PERIODIC) != null
                    && jobs.getPendingJob(IndexRefresh.FIRST) != null, "enable from the real settings menu");
            long started = System.currentTimeMillis();
            ParcelFileDescriptor fd = t.getUiAutomation().executeShellCommand(
                    "cmd jobscheduler run -f " + c.getPackageName() + " " + IndexRefresh.FIRST);
            try (java.io.BufferedReader input = new java.io.BufferedReader(new java.io.InputStreamReader(
                    new ParcelFileDescriptor.AutoCloseInputStream(fd)))) {
                String line = input.readLine();
                t.ok(line != null && line.startsWith("Running job"), "Android executes scheduled work");
            }
            long deadline = now() + 45000;
            while (prefs.getLong(IndexRefresh.LAST, 0) < started && now() < deadline)
                SystemClock.sleep(120);
            Map<String,Long> updated = db.archive.stamps();
            Long fresh = updated.remove(item);
            log("JOB stampUpdated=" + (fresh != null && fresh >= started) + " otherItemsUnchanged="
                    + previous.equals(updated) + " elapsedMs=" + (System.currentTimeMillis() - started)
                    + " missed=" + prefs.getInt(IndexRefresh.MISSED, -1));
            t.ok(fresh != null && fresh >= started && prefs.getLong(IndexRefresh.LAST, 0) >= started
                    && prefs.getInt(IndexRefresh.MISSED, -1) == 0, "the real JobService fetched and indexed public metadata");
            t.ok(updated.equals(previous), "background update limited to visible systems");
            t.runOnMainSync(() -> t.ok(y[0] > 0 && rowTop(m, 4) == y[0], "stable row during actual job"));
            t.tapChoice(m, 4);
            t.awaitUi(() -> rowTop(m, 4) == y[0], "disabled switch stays under the fingertip");
            t.waitForIdleSync();
            t.runOnMainSync(() -> t.ok(rowTop(m, 4) == y[0], "same position after second tap"));
            Main.catalogIO.submit(() -> {}).get(5, TimeUnit.SECONDS);
            t.ok(!prefs.getBoolean(IndexRefresh.AUTO, true) && jobs.getPendingJob(IndexRefresh.PERIODIC) == null
                    && jobs.getPendingJob(IndexRefresh.FIRST) == null, "turning refresh off removes both jobs");
            SourcePage online = SourcePage.read(m.net, TYPE, "blackthorne", Arrays.asList("32X"), SourcePage.FIRST, null);
            t.ok(online.totalTitles == 1 && online.games.get(0).available(), "recovered results only after fresh validation");
        } finally {
            jobs.cancel(IndexRefresh.PERIODIC);
            jobs.cancel(IndexRefresh.FIRST);
            t.runOnMainSync(m::finish);
        }
    }

    private static int rowTop(Main m, int row) {
        android.widget.ListView l = m.current == null ? null : m.current.getListView();
        android.view.View v = l == null ? null : l.getChildAt(row - l.getFirstVisiblePosition());
        return v == null ? -1 : v.getTop();
    }

}
