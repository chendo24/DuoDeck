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
    static boolean supported(String name) {
        return name.contains(".") && system(name) != null && !Systems.ext(name).matches("cue|gdi");
    }
    static String safe(String path) throws Problem {
        String name = path.substring(path.lastIndexOf('/') + 1).trim();
        require(!name.startsWith(".") && name.length() <= 150
                        && !name.matches("(?s).*[\\\\:*?\"<>|\\p{Cntrl}\\p{Cf}].*") && supported(name),
                "Onveilig of niet ondersteund bestandsformaat.");
        return name;
    }
    static Uri directory(Uri tree) throws Exception {
        require("content".equals(tree.getScheme())
                        && "com.android.externalstorage.documents".equals(tree.getAuthority())
                        && DocumentsContract.isTreeUri(tree),
                "Kies een lokale map op het toestel of de SD-kaart.");
        String root = DocumentsContract.getTreeDocumentId(tree), id = parentId(tree);
        require((id.equals(root) || id.startsWith(root + "/")) && !id.contains("/../") && !id.endsWith("/.."),
                "Onveilige map.");
        return DocumentsContract.buildDocumentUriUsingTree(tree, id);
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
        String header = new String(bytes, 0, Math.min(n, 256), java.nio.charset.StandardCharsets.ISO_8859_1)
                                .trim()
                                .toLowerCase(Locale.ROOT);
        require(!(header.startsWith("<html") || header.startsWith("<!doctype html")
                        || header.startsWith("<?xml") || header.startsWith("dex\n")
                        || header.startsWith("mz")),
                "Onverwacht bestandsformaat. Niets bewaard.");
        boolean zip = n >= 4 && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
        boolean seven = n >= 6 && bytes[0] == 55 && bytes[1] == 122 && bytes[2] == (byte) 188
                && bytes[3] == (byte) 175 && bytes[4] == 39 && bytes[5] == 28;
        require(zip == suffix.endsWith(".zip") && seven == suffix.endsWith(".7z"),
                "Onverwacht archief of beschadigd bestand.");
    }
    static void copy(Reply reply, long expected, OutputStream out, Progress progress, String name)
            throws Exception {
        require(expected > 0 && expected <= MAX && (reply.size < 0 || reply.size == expected),
                "Bestandsgrootte wijkt af. Opslag gestopt.");
        byte[] buf = new byte[65536];
        int n, last = -1;
        long total = 0;
        java.security.MessageDigest digest =
                reply.expectedSha1.isEmpty() ? null : java.security.MessageDigest.getInstance("SHA-1");
        BufferedInputStream stream = new BufferedInputStream(reply.in, 65536);
        stream.mark(256);
        int got = 0;
        while (got < Math.min(256, expected)) {
            int r = stream.read(buf, got, (int) Math.min(256, expected) - got);
            if (r < 0)
                break;
            got += r;
        }
        validate(buf, got, name);
        stream.reset();
        while ((n = stream.read(buf)) != -1) {
            progress.check();
            total += n;
            require(total <= expected, "Bestand groter dan gemeld.");
            if (digest != null)
                digest.update(buf, 0, n);
            out.write(buf, 0, n);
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
        out.flush();
    }
    static void space(long size, long free) throws Exception {
        require(free < 0 || size <= free, "Te weinig vrije opslagruimte. Kies een andere map.");
    }
    static void checkSpace(ContentResolver cr, Uri tree, long size) throws Exception {
        String root = DocumentsContract.getTreeDocumentId(tree).split(":")[0];
        String[] cols = {
                DocumentsContract.Root.COLUMN_ROOT_ID, DocumentsContract.Root.COLUMN_AVAILABLE_BYTES};
        try (Cursor c = cr.query(
                     DocumentsContract.buildRootsUri(tree.getAuthority()), cols, null, null, null)) {
            if (c != null)
                while (c.moveToNext())
                    if (root.equalsIgnoreCase(c.getString(0)) && !c.isNull(1))
                        space(size, c.getLong(1));
        } catch (SecurityException | IllegalArgumentException ignored) {
        }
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
        checkSpace(cr, tree, expected);
        checkDestinationName(cr, tree, target);
        progress.check();
        String name = "DuoDeck-" + UUID.randomUUID() + ".part";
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
            if (!done)
                try {
                    if (DocumentsContract.deleteDocument(cr, part))
                        progress.complete();
                } catch (Exception ignored) {
                }
        }
    }
}
