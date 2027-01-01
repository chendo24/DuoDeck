package nl.duodeck;
import static nl.duodeck.Net.*;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;

final class Files {
    static final long MAX = Long.MAX_VALUE / 100;
    static volatile List<String> SYSTEMS = Collections.emptyList();
    static String system(String name) {
        return Systems.formats.get(Systems.ext(name));
    }
    private static final java.util.regex.Pattern UNSAFE_FILE = java.util.regex.Pattern.compile("[\\\\:*?\"<>|\\p{Cntrl}\\p{Cf}]");
    static boolean supported(String name) {
        String ext = Systems.ext(name);
        return !ext.isEmpty() && Systems.formats.get(ext) != null && !ext.equals("cue") && !ext.equals("gdi");
    }
    static String safe(String path) throws Problem {
        String name = path.substring(path.lastIndexOf('/') + 1).trim();
        require(!name.startsWith(".") && name.length() <= 150
                        && !UNSAFE_FILE.matcher(name).find() && supported(name),
                "Onveilig of niet ondersteund bestandsformaat.");
        return name;
    }
    static Uri directory(Uri tree) throws Exception {
        require(tree != null && "content".equals(tree.getScheme())
                        && "com.android.externalstorage.documents".equals(tree.getAuthority())
                        && DocumentsContract.isTreeUri(tree),
                "Kies een lokale map op het toestel of de SD-kaart.");
        List<String> path = tree.getPathSegments();
        require((path.size() == 2 || path.size() == 4 && "document".equals(path.get(2)))
                        && tree.getEncodedQuery() == null && tree.getEncodedFragment() == null,
                "Onveilige map.");
        String root = DocumentsContract.getTreeDocumentId(tree), id = parentId(tree);
        String prefix = root.endsWith(":") || root.endsWith("/") ? root : root + "/";
        require((id.equals(root) || id.startsWith(prefix)) && localId(root) && localId(id),
                "Onveilige map.");
        return DocumentsContract.buildDocumentUriUsingTree(tree, id);
    }
    /** Local ExternalStorageProvider IDs consist of a volume and a relative path. */
    private static boolean localId(String id) {
        int colon = id.indexOf(':');
        if (colon <= 0 || colon != id.lastIndexOf(':') || id.contains("\\") || id.indexOf('\0') >= 0
                || id.substring(0, colon).contains("/")) return false;
        String suffix = id.substring(colon + 1);
        if (suffix.isEmpty()) return true;
        for (String part : suffix.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }
    static String parentId(Uri tree) {
        return tree.getPathSegments().size() == 4 ? DocumentsContract.getDocumentId(tree)
                                                  : DocumentsContract.getTreeDocumentId(tree);
    }
    interface Progress {
        void update(int p) throws Exception;
        default void transferred(long done, long total) throws Exception {
        }
        default void check() throws Exception {
        }
        default int choose(List<String> games) throws Exception {
            throw new Problem("Kies één spel.");
        }
        default boolean allowsRelease(String filename) {
            return true;
        }
        default void phase(String label) throws Exception {
        }
        default void prepare(Uri tree, String name) throws Exception {
        }
        default void commit() throws Exception {
        }
        default void complete() {
        }
    }
    static void validate(byte[] bytes, int n, String name) throws Exception {
        if (n < 2)
            return;
        String suffix = name.toLowerCase(Locale.ROOT);
        boolean pe = bytes[0] == 'M' && bytes[1] == 'Z' && !suffix.endsWith(".bin");
        boolean dex = n >= 4 && bytes[0] == 'd' && bytes[1] == 'e' && bytes[2] == 'x' && bytes[3] == '\n';
        String header = new String(bytes, 0, Math.min(n, 256), java.nio.charset.StandardCharsets.ISO_8859_1)
                                .trim()
                                .toLowerCase(Locale.ROOT);
        require(!(pe || dex || header.startsWith("<html") || header.startsWith("<!doctype html")
                        || header.startsWith("<?xml")),
                "Onverwacht bestandsformaat. Niets bewaard.");
        boolean zip = n >= 4 && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
        boolean seven = n >= 6 && bytes[0] == 55 && bytes[1] == 122 && bytes[2] == (byte) 188
                && bytes[3] == (byte) 175 && bytes[4] == 39 && bytes[5] == 28;
        boolean zipContainer = suffix.endsWith(".zip") || suffix.endsWith(".vpk") || suffix.endsWith(".arduboy");
        require(zip == zipContainer && seven == suffix.endsWith(".7z"),
                "Onverwacht archief of beschadigd bestand.");
    }
    // At most six slabs per active stream, including the ones being read and
    // written. The producer never touches a slab before the writer returns it.
    private static final class Slab {
        final byte[] bytes;
        int length;
        Slab(int cap) { bytes = new byte[cap]; }
    }
    private static void checkWriter(java.util.concurrent.atomic.AtomicReference<Throwable> error)
            throws Exception {
        Throwable failure = error.get();
        if (failure instanceof Exception) throw (Exception) failure;
        if (failure != null) throw new IOException(failure);
    }
    static void copy(Reply reply, long expected, OutputStream out, Progress progress, String name)
            throws Exception {
        copy(reply, expected, MAX, out, progress, name);
    }
    static void copy(Reply reply, long expected, long maxUnknown, OutputStream out, Progress progress, String name)
            throws Exception {
        long cap = Math.min(MAX, maxUnknown > 0 ? maxUnknown : DirectDownloader.MAX_DIRECT_BYTES);
        if (expected < 0 && reply.size >= 0) {
            require(reply.size <= cap, "Bestand groter dan gemeld.");
            expected = reply.size;
        }
        boolean unknownLen = expected < 0;
        long limit = unknownLen ? cap : expected;
        require((unknownLen || (expected > 0 && expected <= MAX))
                        && (reply.size < 0 || unknownLen || reply.size == expected),
                "Bestandsgrootte wijkt af. Opslag gestopt.");
        final int chunkCap = (unknownLen || expected >= 2L * 1024L * 1024L) ? 524288 : 131072;
        byte[] head = new byte[256];
        java.security.MessageDigest digest =
                reply.expectedSha1.isEmpty() ? null : java.security.MessageDigest.getInstance("SHA-1");
        BufferedInputStream stream = new BufferedInputStream(reply.in, chunkCap);
        stream.mark(256);
        int got = 0;
        int headTarget = (int) Math.min(256, limit);
        while (got < headTarget) {
            progress.check();
            int r = stream.read(head, got, headTarget - got);
            if (r < 0)
                break;
            got += r;
        }
        validate(head, got, name);
        stream.reset();

        // For files >= 2 MiB (or unknown chunked length): 2-thread producer-consumer 512 KiB ring + 1 MiB BufferedOutputStream
        // overlaps CPU decompression (LZMA2/Deflate) with SAF/SD-card flash I/O and cuts syscalls 16x!
        if (unknownLen || expected >= 2L * 1024L * 1024L) {
            final Slab end = new Slab(0);
            final int maxSlabs = 6;
            final java.util.concurrent.ArrayBlockingQueue<Slab> queue =
                    new java.util.concurrent.ArrayBlockingQueue<>(maxSlabs);
            final java.util.concurrent.ArrayBlockingQueue<Slab> free =
                    new java.util.concurrent.ArrayBlockingQueue<>(maxSlabs);
            final java.util.concurrent.atomic.AtomicReference<Throwable> writeErr =
                    new java.util.concurrent.atomic.AtomicReference<>();
            final java.util.concurrent.atomic.AtomicBoolean abort =
                    new java.util.concurrent.atomic.AtomicBoolean(false);
            Thread writer = new Thread(() -> {
                try {
                    BufferedOutputStream bos = new BufferedOutputStream(out, 1024 * 1024);
                    while (true) {
                        Slab chunk = queue.take();
                        if (chunk == end)
                            break;
                        if (abort.get())
                            break;
                        bos.write(chunk.bytes, 0, chunk.length);
                        free.add(chunk);
                    }
                    if (!abort.get())
                        bos.flush();
                } catch (Throwable t) {
                    writeErr.compareAndSet(null, t);
                }
            }, "SafPipedWriter");
            writer.setDaemon(true);
            writer.start();
            long total = 0;
            int last = -1;
            try {
                int allocated = 0;
                for (;;) {
                    progress.check();
                    checkWriter(writeErr);
                    Slab next = free.poll();
                    if (next == null && allocated < maxSlabs) {
                        next = new Slab(chunkCap);
                        allocated++;
                    }
                    while (next == null) {
                        progress.check();
                        checkWriter(writeErr);
                        next = free.poll(150, java.util.concurrent.TimeUnit.MILLISECONDS);
                    }
                    int n = stream.read(next.bytes);
                    if (n < 0) break;
                    total += n;
                    require(total <= limit, "Bestand groter dan gemeld.");
                    if (digest != null)
                        digest.update(next.bytes, 0, n);
                    next.length = n;
                    queue.add(next); // At least this slab was outside the queue.
                    progress.transferred(total, unknownLen ? -1L : expected);
                    if (!unknownLen) {
                        int pct = (int) (total * 100 / expected);
                        if (last != pct) {
                            last = pct;
                            progress.update(pct);
                        }
                    }
                }
                while (writeErr.get() == null && writer.isAlive()
                        && !queue.offer(end, 150, java.util.concurrent.TimeUnit.MILLISECONDS))
                    progress.check();
                while (writer.isAlive()) {
                    progress.check();
                    writer.join(150);
                }
            } catch (Throwable t) {
                abort.set(true);
                writer.interrupt();
                queue.clear();
                queue.offer(end);
                try {
                    out.close();
                } catch (Exception ignored) {
                }
                try {
                    writer.join(5000);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                if (t instanceof Exception) throw (Exception) t;
                throw new IOException(t);
            }
            checkWriter(writeErr);
            require(unknownLen ? total > 0 : total == expected, "Onvolledig bestand. Probeer opnieuw.");
            if (digest != null)
                require(reply.expectedSha1.equalsIgnoreCase(String.format(
                                java.util.Locale.ROOT, "%040x", new java.math.BigInteger(1, digest.digest()))),
                        "Bestand komt niet overeen met de gecontroleerde uitgave. Niets opgeslagen.");
            return;
        }

        // Compact single-threaded buffered copy for small files (< 2 MiB)
        byte[] buf = new byte[chunkCap];
        BufferedOutputStream bos = new BufferedOutputStream(out, chunkCap);
        int n, last = -1;
        long total = 0;
        while ((n = stream.read(buf)) != -1) {
            progress.check();
            total += n;
            require(total <= expected, "Bestand groter dan gemeld.");
            if (digest != null)
                digest.update(buf, 0, n);
            bos.write(buf, 0, n);
            progress.transferred(total, expected);
            int pct = (int) (total * 100 / expected);
            if (last != pct) {
                last = pct;
                progress.update(pct);
            }
        }
        require(total == expected, "Onvolledig bestand. Probeer opnieuw.");
        if (digest != null)
            require(reply.expectedSha1.equalsIgnoreCase(String.format(
                            java.util.Locale.ROOT, "%040x", new java.math.BigInteger(1, digest.digest()))),
                    "Bestand komt niet overeen met de gecontroleerde uitgave. Niets opgeslagen.");
        bos.flush();
    }
    static void space(long size, long free) throws Exception {
        require(free < 0 || size <= free, "Te weinig vrije opslagruimte. Kies een andere map.");
    }
    static void checkSpace(ContentResolver cr, Uri tree, long size) throws Exception {
        if (size > 0)
            space(size, available(cr, tree));
    }

    /** COLUMN_AVAILABLE_BYTES is optional, and the roots query may need
     * privileges which a user-selected tree does not confer. Unknown = -1. */
    static long available(ContentResolver cr, Uri tree) {
        if (tree == null || !"com.android.externalstorage.documents".equals(tree.getAuthority()))
            return -1;
        String root;
        try {
            root = DocumentsContract.getTreeDocumentId(tree).split(":", 2)[0];
        } catch (RuntimeException badTree) {
            return -1;
        }
        String id = DocumentsContract.Root.COLUMN_ROOT_ID;
        String free = DocumentsContract.Root.COLUMN_AVAILABLE_BYTES;
        try (Cursor c = cr.query(DocumentsContract.buildRootsUri(tree.getAuthority()),
                new String[]{id, free}, null, null, null)) {
            int volume = c == null ? -1 : c.getColumnIndex(id);
            int bytes = c == null ? -1 : c.getColumnIndex(free);
            if (volume >= 0 && bytes >= 0)
                while (c.moveToNext())
                    if (root.equalsIgnoreCase(c.getString(volume)) && !c.isNull(bytes)
                            && c.getLong(bytes) >= 0L)
                        return c.getLong(bytes);
        } catch (RuntimeException unavailable) {
            // Access to a directory does not imply access to the full root.
        }
        try {
            File vol = "primary".equalsIgnoreCase(root)
                    ? android.os.Environment.getExternalStorageDirectory()
                    : root.matches("(?i)[a-f0-9-]{4,40}") ? new File("/storage", root) : null;
            if (vol != null && vol.exists())
                return new android.os.StatFs(vol.getAbsolutePath()).getAvailableBytes();
        } catch (RuntimeException unavailable) {
            // fstatvfs on the actual SAF descriptor remains the final check.
        }
        return -1L;
    }

    static void checkDestination(ContentResolver cr, Uri tree, Box.Item item) throws Exception {
        directory(tree);
        try {
            checkSpace(cr, tree, item.size);
            checkDestinationName(cr, tree, item.name);
        } catch (Problem p) {
            throw p;
        } catch (Exception e) {
            throw new Problem("ROM-map niet bereikbaar. Controleer de SD-kaart of kies de map opnieuw.");
        }
    }
    static void checkDestinationName(ContentResolver cr, Uri tree, String name) throws Exception {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId(tree));
        String[] cols = {DocumentsContract.Document.COLUMN_DISPLAY_NAME};
        try (Cursor list = cr.query(children, cols, null, null, null)) {
            require(list != null, "Kan map niet lezen.");
            while (list.moveToNext())
                require(!name.equalsIgnoreCase(list.getString(0)),
                        "Bestand bestaat al. Kies een andere map.");
        }
    }
    static Uri save(ContentResolver cr, Uri tree, Box.Item item, Reply reply, Progress progress)
            throws Exception {
        return saveAs(cr, tree, item.name, item.size, reply, progress);
    }
    static Uri saveAs(ContentResolver cr, Uri tree, String target, long expected, Reply reply,
            Progress progress) throws Exception {
        Uri parent = directory(tree);
        require(target != null && !target.isEmpty() && target.equals(target.trim()) && !target.startsWith(".")
                && !target.endsWith(".") && !target.contains("/") && !UNSAFE_FILE.matcher(target).find()
                && target.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 255 && supported(target),
                "Onveilig of niet ondersteund bestandsformaat.");
        checkSpace(cr, tree, expected < 0 ? reply.size : expected);
        checkDestinationName(cr, tree, target);
        progress.check();
        String name = "DuoShop-" + UUID.randomUUID() + ".part";
        progress.prepare(tree, name);
        Uri part = DocumentsContract.createDocument(cr, parent, "application/octet-stream", name);
        require(part != null, "Kan tijdelijk bestand niet maken.");
        boolean done = false;
        try {
            try (OutputStream out = cr.openOutputStream(part, "w")) {
                require(out != null, "Geen schrijftoegang.");
                if (out instanceof FileOutputStream) {
                    android.system.StructStatVfs stat =
                            android.system.Os.fstatvfs(((FileOutputStream) out).getFD());
                    space(expected, stat.f_bavail * stat.f_frsize);
                }
                copy(reply, expected, out, progress, target);
            }
            checkDestinationName(cr, tree, target);
            progress.commit();
            Uri saved = DocumentsContract.renameDocument(cr, part, target);
            require(saved != null, "De map ondersteunt hernoemen niet.");
            done = true;
            progress.complete();
            return saved;
        } finally {
            if (!done) {
                boolean removed = false;
                try {
                    removed = DocumentsContract.deleteDocument(cr, part);
                } catch (java.io.FileNotFoundException gone) {
                    removed = true;
                } catch (Exception ignored) {
                }
                if (!removed) {
                    try (Cursor check = cr.query(part, new String[] {"document_id"}, null, null, null)) {
                        if (check == null || !check.moveToFirst())
                            removed = true;
                    } catch (IllegalArgumentException gone) {
                        removed = true;
                    } catch (Exception ignored) {
                    }
                }
                if (removed)
                    progress.complete();
            }
        }
    }
}
