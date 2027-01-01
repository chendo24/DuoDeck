package nl.duodeck;
import static android.provider.DocumentsContract.*;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.storage.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Predicate;

/**
 * One round along the ROM folders. The storage takes its time for every folder it is asked for, so each folder is
 * read once, whoever asks for it, and those of the next steps are read ahead, a few at a time. What was read only
 * holds for this round: a new round is a new one of these.
 */
final class Mappen implements AutoCloseable {
    static final class Rij {
        final String id, naam;
        final boolean map;
        /** -1 when the storage does not say. */
        final long maat;
        final long tijd;
        Rij(String id, String naam, boolean map, long maat, long tijd) {
            this.id = id;
            this.naam = naam;
            this.map = map;
            this.maat = maat;
            this.tijd = tijd;
        }
    }
    private static final int TEGELIJK = 4, BESTANDEN = 20000;
    final ContentResolver cr;
    private final Context app;
    private final Map<String, FutureTask<List<Rij>>> gelezen = new ConcurrentHashMap<>();
    private final Map<Uri, Systems.Folders> hoofdmappen = new HashMap<>();
    private ExecutorService hulp;
    private final Set<String> afwezig = ConcurrentHashMap.newKeySet();
    private volatile boolean klaar, gebroken;

    Mappen(Context c) {
        app = c.getApplicationContext() == null ? c : c.getApplicationContext();
        cr = app.getContentResolver();
    }
    /** The cards that are not there although a folder stands on them: what is on those is not gone. */
    Set<String> afwezig() {
        return new HashSet<>(afwezig);
    }
    /** True when the round was cut short: what it found is not all there is. */
    boolean gebroken() {
        return gebroken;
    }

    /** Everything in this folder, in the order of the storage; null when it cannot be read. */
    List<Rij> lees(Uri tree, String id) {
        if (gebroken)
            return null;
        if (Thread.currentThread().isInterrupted()) {
            gebroken = true;
            return null;
        }
        FutureTask<List<Rij>> t = taak(tree, id);
        // does nothing when somebody else already began on it
        t.run();
        try {
            return t.get();
        } catch (Exception e) {
            // the app stops, or there was no memory left
            if (e instanceof InterruptedException)
                Thread.currentThread().interrupt();
            gebroken = true;
            return null;
        }
    }
    /** Begins on a folder whose turn comes later; verder chooses the folders in it that are needed after that. */
    void vooruit(Uri tree, String id, Predicate<Rij> verder) {
        if (klaar)
            return;
        synchronized (this) {
            if (hulp == null)
                hulp = Executors.newFixedThreadPool(TEGELIJK);
        }
        try {
            hulp.execute(() -> {
                List<Rij> rijen = klaar ? null : lees(tree, id);
                if (rijen != null && verder != null)
                    for (Rij r : rijen)
                        if (r.map && r.id != null && r.naam != null && verder.test(r))
                            vooruit(tree, r.id, null);
            });
        } catch (RejectedExecutionException voorbij) {
            // the round ended in the meantime
        }
    }
    /** Does this file stand in its folder, with this name and size? False when that is not known here. */
    boolean heeft(Uri doc, String naam, long maat) {
        String id = getDocumentId(doc);
        int streep = id.lastIndexOf('/');
        List<Rij> rijen = lees(buildTreeDocumentUri(doc.getAuthority(), getTreeDocumentId(doc)),
                id.substring(0, streep < 0 ? id.indexOf(':') + 1 : streep));
        if (rijen != null)
            for (Rij r : rijen)
                if (!r.map && id.equals(r.id))
                    return maat == r.maat && naam.equals(r.naam);
        return false;
    }
    static String sleutel(Uri tree, String id) {
        String boom;
        try {
            boom = tree.getAuthority() + "\n" + getTreeDocumentId(tree);
        } catch (Exception e) {
            boom = String.valueOf(tree);
        }
        return boom + "\n" + id;
    }
    private FutureTask<List<Rij>> taak(Uri tree, String id) {
        return gelezen.computeIfAbsent(sleutel(tree, id), k -> new FutureTask<>(() -> vraag(tree, id)));
    }
    private List<Rij> vraag(Uri tree, String id) {
        try (Cursor c = cr.query(buildChildDocumentsUriUsingTree(tree, id),
                new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
                        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED},
                null, null, null)) {
            if (c != null) {
                List<Rij> rijen = new ArrayList<>(c.getCount());
                int bestanden = 0;
                while (c.moveToNext()) {
                    boolean map = Document.MIME_TYPE_DIR.equals(c.getString(2));
                    if (map || ++bestanden <= BESTANDEN)
                        rijen.add(new Rij(c.getString(0), c.getString(1), map,
                                c.isNull(3) ? -1L : c.getLong(3), c.isNull(4) ? 0L : c.getLong(4)));
                }
                return rijen;
            }
        } catch (Exception ignored) {
        }
        gemist(id);
        return null;
    }
    /** The console folders in the main folder. */
    Systems.Folders hoofdmap(Uri tree, SharedPreferences prefs) throws Exception {
        Systems.Folders f = hoofdmappen.get(tree);
        if (f == null) {
            try {
                f = Systems.scan(cr, tree, prefs);
            } catch (Exception e) {
                gemist(Files.parentId(tree));
                throw e;
            }
            hoofdmappen.put(tree, f);
        }
        return f;
    }

    private void gemist(String id) {
        if (!aanwezig(app, id))
            afwezig.add(schijf(id));
    }
    static String schijf(String id) {
        return id.substring(0, Math.max(0, id.indexOf(':')));
    }
    /** Is the storage that this folder stands on there? */
    static boolean aanwezig(Context app, String id) {
        String schijf = schijf(id);
        if (schijf.equals("primary") || schijf.equals("home"))
            return true;
        try {
            for (StorageVolume v : app.getSystemService(StorageManager.class).getStorageVolumes())
                if (schijf.equalsIgnoreCase(v.getUuid()))
                    return Environment.MEDIA_MOUNTED.equals(v.getState());
        } catch (Exception ignored) {
        }
        return false;
    }
    @Override
    public void close() {
        klaar = true;
        synchronized (this) {
            if (hulp != null)
                hulp.shutdown();
        }
    }
}
