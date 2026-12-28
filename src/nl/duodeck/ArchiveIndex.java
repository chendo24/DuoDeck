package nl.duodeck;

import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.InternetArchive.*;

/** Per-item, all-or-nothing snapshots. A missing item differs from an item with zero matches.
 * Never turn a title from the starter list or an expired record into a current download offer. */
final class ArchiveIndex {
    private final SearchIndex index;
    // Keep only a small working set for repeated or refined searches. A hit never
    // short-circuits the database, expiry, item membership or the current source toggle.
    private static final int VALIDATED = 3072;
    private final android.util.LruCache<String, IaFile> checked = new android.util.LruCache<>(VALIDATED);

    void evict() {
        checked.evictAll();
    }

    private IaFile verify(String code, String item, Cursor c, boolean searching) {
        String name = c.getString(2), md5 = c.getString(4), crc = c.getString(5), sha = c.getString(6);
        long bytes = c.getLong(3);
        if (bytes <= 0 || name == null || md5 == null || crc == null || sha == null)
            return null;
        String key = searching ? code + '\n' + item + '\n' + name : null;
        if (key != null) {
            IaFile known = checked.get(key);
            if (known != null && known.bytes == bytes && known.name.equals(name)
                    && known.collectionId.equals(item) && known.md5.equals(md5)
                    && known.crc32.equals(crc) && known.sha1.equals(sha))
                return known;
        }
        IaFile file = Retail.match(code, record(item, name, bytes, md5, crc, sha));
        if (file != null && key != null)
            checked.put(key, file);
        return file;
    }

    ArchiveIndex(SearchIndex index) {
        this.index = index;
    }

    static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE part(item TEXT PRIMARY KEY,stamp INTEGER NOT NULL,systems TEXT NOT NULL,n INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE edition(item TEXT REFERENCES part(item) ON DELETE CASCADE,"
                + "system TEXT NOT NULL,words TEXT NOT NULL,name TEXT NOT NULL,bytes INTEGER NOT NULL,"
                + "md5 TEXT,crc TEXT,sha TEXT)");
        // Cover the substring test without scanning full filenames and checksums or doing
        // per-list round trips. FTS prefix matching would miss e.g. 'troid' in 'Metroid'.
        db.execSQL("CREATE INDEX edition_words ON edition(item,words)");
        db.execSQL("CREATE TABLE seed(item TEXT NOT NULL,system TEXT NOT NULL,title TEXT NOT NULL,words TEXT NOT NULL)");
        db.execSQL("CREATE INDEX seed_item ON seed(item)");
    }

    void seed() throws IOException {
        SQLiteDatabase db = index.getWritableDatabase();
        if (DatabaseUtils.queryNumEntries(db, "state", "k='seed'") != 0)
            return;
        db.beginTransactionNonExclusive();
        try (SQLiteStatement s = db.compileStatement("INSERT INTO seed VALUES(?,?,?,?)")) {
            if (DatabaseUtils.queryNumEntries(db, "state", "k='seed'") != 0)
                return;
            Retail.read((item, system, title) -> {
                s.bindString(1, item);
                s.bindString(2, system);
                s.bindString(3, title);
                s.bindString(4, searchText(title));
                s.executeInsert();
            });
            if (!index.enabled(TYPE))
                return;
            db.execSQL("DELETE FROM seed WHERE item IN (SELECT item FROM part)");
            db.execSQL("INSERT INTO state VALUES('seed',1)");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    static final class Slice {
        final long stamp;
        final Set<String> systems;
        final List<IaFile> rows = new ArrayList<>();
        final int count;
        Slice(long stamp, String codes, int count) {
            this.stamp = stamp;
            systems = new HashSet<>(Arrays.asList(codes.split(",")));
            this.count = count;
        }
    }

    Map<String, Long> stamps() {
        Map<String, Long> times = new HashMap<>();
        try (Cursor c = index.getReadableDatabase().rawQuery("SELECT item,stamp FROM part", null)) {
            while (c.moveToNext())
                times.put(c.getString(0), c.getLong(1));
        }
        return times;
    }

    /** Revalidate the system binding for every row. The same item can feed several platforms. */
    boolean put(String item, Snapshot data, AtomicBoolean cancel) throws InterruptedIOException {
        if (!data.live || !index.enabled(TYPE) || !ArchiveSets.ITEMS.contains(item) || data.rows.isEmpty()
                || data.rows.size() > LIMIT || !valid(data.at))
            return false;
        try {
            List<String> codes = new ArrayList<>();
            for (Map.Entry<String, List<String>> e : SETS.entrySet())
                if (e.getValue().contains(item))
                    codes.add(e.getKey());
            Map<String, List<IaFile>> accepted = new LinkedHashMap<>();
            int n = 0;
            for (IaFile file : data.rows) {
                check(cancel);
                if (!item.equals(file.collectionId) || file.bytes <= 0)
                    return false;
                for (String code : codes) {
                    IaFile f = Retail.match(code, file);
                    if (f != null) {
                        accepted.computeIfAbsent(code, k -> new ArrayList<>()).add(f);
                        n++;
                    }
                }
            }
            if (n > LIMIT)
                return false;
            SQLiteDatabase db = index.getWritableDatabase();
            db.beginTransactionNonExclusive();
            try (SQLiteStatement s = db.compileStatement("INSERT INTO edition VALUES(?,?,?,?,?,?,?,?)")) {
                if (!index.enabled(TYPE) || DatabaseUtils.longForQuery(db,
                        "SELECT coalesce(max(stamp),0) FROM part WHERE item=?", new String[]{item}) >= data.at)
                    return false;
                db.delete("part", "item=?", new String[]{item});
                db.delete("seed", "item=?", new String[]{item});
                // The provider can replace the last valid edition with non-game files.
                // Keep neither a past offer nor a bundled label for the withdrawn game.
                if (n == 0) {
                    check(cancel);
                    if (index.enabled(TYPE))
                        db.setTransactionSuccessful();
                    return false;
                }
                db.execSQL("INSERT INTO part VALUES(?,?,?,?)",
                        new Object[]{item, data.at, String.join(",", accepted.keySet()), n});
                s.bindString(1, item);
                for (Map.Entry<String, List<IaFile>> e : accepted.entrySet()) {
                    s.bindString(2, e.getKey());
                    for (IaFile f : e.getValue()) {
                        check(cancel);
                        s.bindString(3, searchText(f.title));
                        s.bindString(4, f.name);
                        s.bindLong(5, f.bytes);
                        s.bindString(6, f.md5);
                        s.bindString(7, f.crc32);
                        s.bindString(8, f.sha1);
                        s.executeInsert();
                    }
                }
                check(cancel);
                if (!index.enabled(TYPE))
                    return false;
                db.setTransactionSuccessful();
                return true;
            } finally {
                db.endTransaction();
            }
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Also upgrade a valid pre-SQLite cache without a network connection. The old
     * per-item header, CRC and fields are checked before applying the new edition filter. */
    void importOffline(Collection<String> items, AtomicBoolean cancel) throws InterruptedIOException {
        if (!index.isAppIndex() || !index.enabled(TYPE))
            return;
        try {
            Map<String, Long> existing = stamps();
            for (String id : items) {
                check(cancel);
                if (existing.containsKey(id) || !ArchiveSets.ITEMS.contains(id))
                    continue;
                if (!index.enabled(TYPE))
                    return;
                Snapshot snapshot = ArchiveCache.read(id, cancel);
                if (snapshot != null)
                    put(id, snapshot, cancel);
            }
        } catch (RuntimeException unavailable) {
            // Still try the committed parts on a read-only volume.
        }
    }

    boolean retained(String item, long stamp) {
        if (!index.enabled(TYPE) || !SearchIndex.recent(stamp, System.currentTimeMillis()))
            return false;
        try {
            return DatabaseUtils.queryNumEntries(index.getReadableDatabase(), "part", "item=? AND stamp=?",
                    new String[]{item, Long.toString(stamp)}) == 1;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** Explicitly restricted/withdrawn metadata must also disappear from title-only hints. */
    void remove(String item) {
        if (!ArchiveSets.ITEMS.contains(item))
            return;
        evict();
        try {
            SQLiteDatabase db = index.getWritableDatabase();
            db.beginTransactionNonExclusive();
            try {
                db.delete("part", "item=?", new String[]{item});
                db.delete("seed", "item=?", new String[]{item});
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (RuntimeException ignored) {
            // Access checks at the source still apply even when a device is out of space.
        }
    }

    /** One read across all eligible items, with no interpolation of a search, title or identifier.
     * Each query sees a committed snapshot. If a stamp changed between reads, ignore that part. */
    Map<String, Slice> read(Collection<String> items, String[] words, boolean includeStale,
            AtomicBoolean cancel) throws InterruptedIOException {
        return read(items, words, includeStale, cancel, Collections.emptySet(), null);
    }

    Map<String, Slice> read(Collection<String> items, String[] words, boolean includeStale,
            AtomicBoolean cancel, Set<String> visible, ArchiveShelf.Progress progress) throws InterruptedIOException {
        check(cancel);
        Map<String, Slice> result = new LinkedHashMap<>();
        if (items.isEmpty() || !index.enabled(TYPE))
            return result;
        try {
            SQLiteDatabase db = index.getReadableDatabase();
            long now = System.currentTimeMillis();
            try (Cursor c = db.rawQuery("SELECT item,stamp,systems,n FROM part", null)) {
                while (c.moveToNext()) {
                    String k = c.getString(0);
                    long at = c.getLong(1);
                    if (items.contains(k) && ArchiveSets.ITEMS.contains(k) && c.getInt(3) > 0 && c.getInt(3) <= LIMIT
                            && (includeStale ? SearchIndex.recent(at, now) : valid(at)))
                        result.put(k, new Slice(at, c.getString(2), c.getInt(3)));
                }
            }
            if (result.isEmpty())
                return result;
            List<String> args = new ArrayList<>(result.keySet());
            String sql = "SELECT e.item,e.system,e.name,e.bytes,e.md5,e.crc,e.sha,p.stamp"
                    + " FROM edition e INDEXED BY edition_words JOIN part p ON p.item=e.item"
                    + " WHERE e.item IN (" + SearchIndex.params(args.size()) + ")"
                    + SearchIndex.condition(args, words, "e.words") + " ORDER BY e.rowid";
            check(cancel);
            try (Cursor c = db.rawQuery(sql, args.toArray(new String[0]))) {
                int count = c.getCount();
                boolean remember = words.length > 0 && count <= VALIDATED;
                // With tens of thousands of matches, publish just one bounded page of
                // individually validated, non-actionable labels while ranking continues.
                // A very broad query must not evict the entire recent validation cache.
                Map<String, Game> first = progress != null && words.length > 0 && count > 512
                        ? new LinkedHashMap<>() : null;
                while (c.moveToNext()) {
                    check(cancel);
                    String item = c.getString(0), code = c.getString(1);
                    Slice s = result.get(item);
                    if (s == null)
                        continue;
                    IaFile f;
                    if (s.stamp != c.getLong(7) || !s.systems.contains(code) || s.rows.size() >= s.count
                            || (f = verify(code, item, c, remember)) == null) {
                        result.remove(item);
                        continue;
                    }
                    s.rows.add(f);
                    if (first != null && visible.contains(code)) {
                        Game label = SearchIndex.card(display(f.title), code, TYPE);
                        // Game enforces a 100-character display limit. The matched words
                        // must still be visible on a provisional, title-only card.
                        if (matchesWords(searchText(label.title), words)) {
                            label.indexStamp = s.stamp;
                            first.putIfAbsent(label.groep(), label);
                            if (first.size() == ArchiveShelf.PAGE) {
                                check(cancel);
                                if (index.enabled(TYPE))
                                    progress.local(new ArrayList<>(first.values()));
                                first = null;
                            }
                        }
                    }
                }
            }
            if (words.length == 0)
                result.values().removeIf(s -> s.rows.size() != s.count);
            if (!index.enabled(TYPE))
                result.clear();
        } catch (RuntimeException ignored) {
            result.clear();
        }
        return result;
    }

    /** Provisional names for the items that have not yet been fetched.
     * The ordering in the returned list is not the final shelf order. */
    List<Game> preview(List<String> codes, String term, int limit, AtomicBoolean cancel) throws InterruptedIOException {
        List<Game> out = new ArrayList<>();
        if (term.isEmpty() || codes.isEmpty() || !index.enabled(TYPE))
            return out;
        try {
            LinkedHashSet<String> ids = new LinkedHashSet<>();
            for (String code : codes)
                ids.addAll(SETS.getOrDefault(code, Collections.emptyList()));
            if (ids.isEmpty())
                return out;
            String[] words = term.split(" ");
            List<String> args = new ArrayList<>(ids);
            args.addAll(codes);
            String query = "SELECT system,title FROM seed WHERE item IN (" + SearchIndex.params(ids.size())
                    + ") AND system IN (" + SearchIndex.params(codes.size()) + ")"
                    + SearchIndex.condition(args, words, "words")
                    + " GROUP BY system,title ORDER BY (words=?) DESC,(instr(words,?)=1) DESC,title LIMIT ?";
            args.add(term);
            args.add(term);
            args.add(String.valueOf(limit));
            check(cancel);
            try (Cursor c = index.getReadableDatabase().rawQuery(query, args.toArray(new String[0]))) {
                while (c.moveToNext()) {
                    check(cancel);
                    Game g = SearchIndex.card(c.getString(1), c.getString(0), TYPE);
                    g.groep();
                    g.searchFields();
                    out.add(g);
                }
            }
        } catch (RuntimeException ignored) {
            out.clear();
        }
        return out;
    }
}
