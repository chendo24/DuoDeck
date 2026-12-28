package nl.duodeck;

import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import static nl.duodeck.InternetArchive.*;

/**
 * Only bounded fields from reviewed, public item records. Never store a user's query, arbitrary
 * identifiers, a URL, response body or credentials here. SQLite is the local search layer.
 */
final class ArchiveCache {
    private static volatile File root;
    private static final int MAGIC = 0x49410002;
    private static final int MAX_FILE = 8 * Net.MB;
    private static final long MAX_ALL = 40L * Net.MB;
    private static boolean migrated;
    static synchronized void init(File cacheDir) {
        File dir = new File(cacheDir, "archive-catalogue-v1");
        if (!dir.equals(root)) {
            root = dir;
            migrated = false;
        }
    }

    /** 0.9.1.2 used position numbers. A new registry order must never bind a cached item
     * to a different source. Read only the old header here, then check the full CRC in read(). */
    private static void migrate() {
        if (migrated || root == null)
            return;
        migrated = true;
        File[] old = root.listFiles((d, name) -> name.matches("ia-[0-9]+[.]bin"));
        if (old == null)
            return;
        for (File f : old) {
            String id = "";
            try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
                if (in.readInt() == MAGIC)
                    id = in.readUTF();
            } catch (IOException ignored) {
                // Incomplete or unrecognised old cache.
            }
            if (ArchiveSets.ITEMS.contains(id)) {
                File target = file(id).getBaseFile();
                if (!target.exists() && f.renameTo(target))
                    continue;
            }
            new AtomicFile(f).delete();
        }
    }
    private static AtomicFile file(String id) {
        migrate();
        if (ArchiveSets.ITEMS.contains(id))
            return new AtomicFile(new File(root, "ia-v2-" + Integer.toHexString(id.hashCode()) + ".bin"));
        throw new IllegalArgumentException();
    }

    /** Exact age from the header. AtomicFile protects an older list during a refresh. */
    static synchronized void remove(String id) {
        if (root != null && ArchiveSets.ITEMS.contains(id))
            file(id).delete();
    }

    static synchronized Snapshot read(String id, AtomicBoolean cancel) throws InterruptedIOException {
        check(cancel);
        if (root == null || !ArchiveSets.ITEMS.contains(id))
            return null;
        AtomicFile file = file(id);
        if (!file.getBaseFile().isFile())
            return null;
        CRC32 crc = new CRC32();
        try (FileInputStream stream = file.openRead();
                DataInputStream in = new DataInputStream(new CheckedInputStream(new BufferedInputStream(stream, 32768), crc))) {
            if (stream.getChannel().size() > MAX_FILE || in.readInt() != MAGIC || !in.readUTF().equals(id))
                throw new IOException();
            long at = in.readLong();
            int size = in.readInt();
            if (!valid(at) || size <= 0 || size > LIMIT)
                throw new IOException();
            List<IaFile> rows = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                if ((i & 63) == 0)
                    check(cancel);
                IaFile f = record(id, in.readUTF(), in.readLong(), in.readUTF(), in.readUTF(), in.readUTF());
                if (f == null || f.bytes <= 0)
                    throw new IOException();
                rows.add(f);
            }
            if (crc.getValue() != in.readLong() || in.read() != -1)
                throw new IOException();
            return new Snapshot(rows, at, true);
        } catch (InterruptedIOException stopped) {
            throw stopped;
        } catch (IOException | RuntimeException e) {
            file.delete();
            return null;
        }
    }

    static synchronized void write(String id, Snapshot data) {
        if (root == null || !data.live || !ArchiveSets.ITEMS.contains(id)
                || !valid(data.at) || data.rows.isEmpty() || data.rows.size() > LIMIT)
            return;
        AtomicFile file = file(id);
        FileOutputStream stream = null;
        try {
            stream = file.startWrite();
            CRC32 crc = new CRC32();
            DataOutputStream out = new DataOutputStream(new CheckedOutputStream(new BufferedOutputStream(stream, 32768), crc));
            out.writeInt(MAGIC);
            out.writeUTF(id);
            out.writeLong(data.at);
            out.writeInt(data.rows.size());
            for (IaFile f : data.rows) {
                if (!id.equals(f.collectionId) || f.bytes <= 0 || f.name.length() > 512)
                    throw new IOException();
                out.writeUTF(f.name);
                out.writeLong(f.bytes);
                out.writeUTF(f.md5);
                out.writeUTF(f.crc32);
                out.writeUTF(f.sha1);
            }
            out.writeLong(crc.getValue());
            out.flush();
            if (out.size() > MAX_FILE)
                throw new IOException();
            file.finishWrite(stream);
            stream = null;
            trim(false);
        } catch (IOException | RuntimeException ignored) {
            if (stream != null)
                file.failWrite(stream);
        }
    }

    static synchronized void trim(boolean clear) {
        if (root == null)
            return;
        migrate();
        File[] files = root.listFiles((dir, n) -> n.matches("ia-v2-[0-9a-f]+[.]bin"));
        if (files == null)
            return;
        long stored = 0;
        for (File f : files)
            stored += f.length();
        if (!clear && stored <= MAX_ALL)
            return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        long size = 0;
        for (File f : files)
            if (clear || !valid(f.lastModified()) || (size += f.length()) > MAX_ALL)
                new AtomicFile(f).delete();
    }
}
