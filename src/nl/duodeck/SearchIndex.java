package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.InternetArchive.*;

/**
 * Disposable, app-private catalogue data. Never receives a user search string on a write.
 * Network truth, a past result and a title from the APK are three different things.
 * No table contains a URL, secret, personal file, cookie, magnet or account record.
 */
final class SearchIndex extends SQLiteOpenHelper {
    private static volatile SearchIndex instance;
    static final int MAX_CARDS = 30000;
    static final long DAY = 86400000L, MAX_AGE = 30 * DAY;
    private static final String ENABLED = "on.";
    final SharedPreferences prefs;
    final ArchiveIndex archive = new ArchiveIndex(this);

    static void withdraw(String id) {
        SearchIndex active = instance;
        if (active != null)
            active.archive.remove(id);
    }

    static SearchIndex of(Context c) {
        SearchIndex current = instance;
        if (current != null)
            return current;
        synchronized (SearchIndex.class) {
            if (instance == null)
                instance = new SearchIndex(c.getApplicationContext(), "duoshop-search.db");
            return instance;
        }
    }

    boolean isAppIndex() {
        return instance == this;
    }

    SearchIndex(Context c, String name) {
        super(c, new File(c.getNoBackupFilesDir(), name).getAbsolutePath(), null, 2);
        prefs = Transfer.prefs(c);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE state(k TEXT PRIMARY KEY, v INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE visit(source TEXT, scope TEXT, stamp INTEGER NOT NULL, depth INTEGER NOT NULL,"
                + " PRIMARY KEY(source,scope))");
        db.execSQL("CREATE TABLE card(source TEXT NOT NULL, system TEXT NOT NULL, ident TEXT NOT NULL,"
                + " title TEXT NOT NULL, words TEXT NOT NULL, media TEXT, genre TEXT, region TEXT,"
                + " stamp INTEGER NOT NULL, hints INTEGER NOT NULL DEFAULT 0, UNIQUE(source,system,ident))");
        db.execSQL("CREATE INDEX card_scan ON card(system,source,words)");
        db.execSQL("CREATE INDEX card_age ON card(stamp)");
        ArchiveIndex.create(db);
    }

    @Override public void onOpen(SQLiteDatabase db) {
        if (!db.isReadOnly())
            db.setMaximumSize(96L * Net.MB);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion == 1 && newVersion == 2) {
            // Previous shelves stay searchable offline. Only fresh metadata adds region hints.
            db.execSQL("ALTER TABLE card ADD COLUMN hints INTEGER NOT NULL DEFAULT 0");
            return;
        }
        // Search data is reconstructible. User settings, favourites and receipts live elsewhere.
        for (String table : Arrays.asList("edition", "part", "seed", "card", "visit", "state"))
            db.execSQL("DROP TABLE IF EXISTS " + table);
        onCreate(db);
    }

    boolean enabled(String type) {
        return RomSources.isBuiltin(type) && prefs.getBoolean(ENABLED + RomSources.id(type), true);
    }

    static boolean recent(long at, long now) {
        return at > 0 && at <= now && now - at < MAX_AGE;
    }

    static String params(int n) {
        return String.join(",", Collections.nCopies(n, "?"));
    }

    // Substring matching, including tokens in the middle of a word. SQL wildcards, punctuation
    // and accents must mean exactly the same thing as in Catalog.filter. Only bind placeholders.
    static String condition(List<String> values, String[] words, String column) {
        StringBuilder sql = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty())
                continue;
            sql.append(" AND instr(").append(column).append(",?)>0");
            values.add(word);
            if (values.size() >= 700)
                break; // caller rechecks the full query before rendering
        }
        return sql.toString();
    }

    void warm() {
        try {
            SQLiteDatabase db = getWritableDatabase();
            for (RomSources.Spec spec : RomSources.SPECS)
                if (!enabled(spec.type))
                    forget(spec.type);
            prune(db, System.currentTimeMillis());
            if (enabled(TYPE))
                archive.seed();
        } catch (IOException | RuntimeException ignored) {
            // A full disk or unavailable index must never disable the network reader.
        }
    }

    void forget(String type) {
        if (!RomSources.isBuiltin(type))
            return;
        try {
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransactionNonExclusive();
            try {
                db.delete("visit", "source=?", new String[]{type});
                db.delete("card", "source=?", new String[]{type});
                if (TYPE.equals(type)) {
                    archive.evict();
                    db.delete("part", null, null);
                    db.delete("seed", null, null);
                    db.delete("state", "k='seed'", null);
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (RuntimeException ignored) {
            // Reads independently check the enabled source and visible console set.
        }
    }

    /** A result is a title, never a saved offer. Only already-anonymised built-in metadata
     * qualifies. A paginated visit is refreshed by its public scope, never by replaying a query. */
    void recordCards(String type, String scope, int depth, List<Game> rows, long stamp) {
        if (!enabled(type) || TYPE.equals(type) || rows.isEmpty() || depth < 0
                || !scope.isEmpty() && !RomSources.supported(type, scope)
                || !recent(stamp, System.currentTimeMillis()))
            return;
        try {
            List<Game> safe = Offline.snapshot(rows);
            if (safe.isEmpty())
                return;
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransactionNonExclusive();
            try (SQLiteStatement card = db.compileStatement("INSERT INTO card VALUES(?,?,?,?,?,?,?,?,?,?)"
                    + " ON CONFLICT(source,system,ident) DO UPDATE SET title=excluded.title, words=excluded.words,"
                    + " media=COALESCE(NULLIF(excluded.media,''),card.media),genre=excluded.genre,"
                    + " region=excluded.region,stamp=excluded.stamp,"
                    + " hints=CASE WHEN excluded.stamp=card.stamp THEN (card.hints | excluded.hints) ELSE excluded.hints END"
                    + " WHERE excluded.stamp>=card.stamp")) {
                int kept = 0;
                for (Game g : safe) {
                    if (!RomSources.supported(type, g.system) || !Systems.enabled(prefs, g.system)
                            || !scope.isEmpty() && !scope.equals(g.system)
                            || !RomSources.name(type).equals(g.source))
                        continue;
                    card.bindString(1, type);
                    card.bindString(2, g.system);
                    card.bindString(3, g.groep());
                    card.bindString(4, g.title);
                    card.bindString(5, searchText(g.title));
                    card.bindString(6, g.mediaId == null || !g.mediaId.matches("[0-9a-f]{64}") ? "" : g.mediaId);
                    card.bindString(7, g.genre);
                    card.bindString(8, g.region);
                    card.bindLong(9, stamp);
                    card.bindLong(10, g.listedRegions);
                    card.execute();
                    kept++;
                }
                if (kept == 0 || !enabled(type))
                    return;
                if (depth > 0)
                    db.execSQL("INSERT INTO visit VALUES(?,?,?,?) ON CONFLICT(source,scope) DO UPDATE SET"
                            + " stamp=excluded.stamp,depth=max(visit.depth,excluded.depth) WHERE excluded.stamp>=visit.stamp",
                            new Object[]{type, scope, stamp, Math.min(3, depth)});
                long over = DatabaseUtils.queryNumEntries(db, "card") - MAX_CARDS;
                if (over > 0)
                    db.execSQL("DELETE FROM card WHERE rowid IN (SELECT rowid FROM card ORDER BY stamp LIMIT ?)",
                            new Object[]{over});
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (RuntimeException ignored) {
            // Best effort, leave previous records intact when the transaction fails.
        }
    }

    private void prune(SQLiteDatabase db, long now) {
        String[] times = {String.valueOf(now - MAX_AGE), String.valueOf(now)};
        for (String table : Arrays.asList("visit", "card", "part"))
            db.delete(table, "stamp<=? OR stamp>?", times);
    }

    static final class Visit {
        final String type, system;
        final int depth;
        Visit(String type, String system, int depth) {
            this.type = type;
            this.system = system;
            this.depth = depth;
        }
    }

    List<Visit> due(Collection<String> visible, long now) {
        List<Visit> visits = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT source,scope,depth FROM visit"
                + " WHERE stamp<=? AND stamp>? ORDER BY stamp LIMIT 500",
                new String[]{String.valueOf(now - DAY), String.valueOf(now - MAX_AGE)})) {
            while (c.moveToNext()) {
                String type = c.getString(0), code = c.getString(1);
                if (enabled(type) && !TYPE.equals(type) && (code.isEmpty() || visible.contains(code)
                        && RomSources.supported(type, code)))
                    visits.add(new Visit(type, code, Math.min(3, c.getInt(2))));
            }
        }
        return visits;
    }

    /** Recheck a cached label on selection. A local card cannot carry a download link. */
    static Game card(String title, String code, String type) {
        Game g = new Game(title, code, RomSources.name(type));
        g.offline = true;
        g.indexSource = type;
        return g;
    }

    List<Game> cards(Collection<String> targets, Collection<String> types, String query, int limit,
            AtomicBoolean cancel) throws InterruptedIOException {
        List<Game> out = new ArrayList<>();
        String term = searchText(query);
        if (term.isEmpty() || targets.isEmpty() || types.isEmpty() || limit <= 0)
            return out;
        try {
            String[] words = term.split(" ");
            List<String> args = new ArrayList<>(targets);
            List<String> allow = new ArrayList<>();
            for (String type : types)
                if (enabled(type) && !TYPE.equals(type))
                    allow.add(type);
            if (allow.isEmpty())
                return out;
            args.addAll(allow);
            long now = System.currentTimeMillis();
            args.add(String.valueOf(now - MAX_AGE));
            args.add(String.valueOf(now));
            String sql = "SELECT source,system,title,media,genre,region,stamp,hints FROM card WHERE system IN ("
                    + params(targets.size()) + ") AND source IN (" + params(allow.size()) + ")"
                    + " AND stamp>? AND stamp<=?" + condition(args, words, "words")
                    + " ORDER BY (words=?) DESC,(instr(words,?)=1) DESC, stamp DESC, rowid LIMIT ?";
            args.add(term);
            args.add(term);
            args.add(String.valueOf(Math.min(MAX_CARDS, limit)));
            check(cancel);
            try (Cursor c = getReadableDatabase().rawQuery(sql, args.toArray(new String[0]))) {
                while (c.moveToNext()) {
                    check(cancel);
                    String type = c.getString(0), system = c.getString(1);
                    if (!enabled(type) || !Systems.enabled(prefs, system) || !RomSources.supported(type, system))
                        continue;
                    Game g = card(c.getString(2), system, type);
                    g.mediaId = c.getString(3);
                    g.genre = c.getString(4);
                    g.region = c.getString(5);
                    g.indexStamp = c.getLong(6);
                    g.listedRegions = c.getInt(7) & RegionPref.MASK;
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
