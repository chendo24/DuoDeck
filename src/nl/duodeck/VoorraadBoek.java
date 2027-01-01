package nl.duodeck;
import static android.provider.DocumentsContract.*;

import android.content.*;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * The outcome of the last round along the ROM folders, on disk: after a start the Bibliotheek stands there at once
 * and the folders are read behind it. It only speaks of the folders it was made of, and keeps silent about those
 * that may no longer be opened or whose card is not there.
 */
final class VoorraadBoek {
    private static final String NAAM = "voorraad.v1";
    private static final int MERK = 0x44565231;

    private static AtomicFile bestand(Context c) {
        return new AtomicFile(new File(c.getNoBackupFilesDir(), NAAM));
    }
    /** The folders that are chosen now, as one line of text to compare. */
    static String mappen(SharedPreferences sp) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, ?> e : new TreeMap<>(sp.getAll()).entrySet())
            if (e.getKey().startsWith("map.") || e.getKey().startsWith("addonMap.") || e.getKey().equals(FolderMatch.KEY))
                b.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        return b.toString();
    }

    /** afwezig = the cards that were not there: what stood on them last time stays in the list on disk. */
    static synchronized void schrijf(Context c, String mappen, List<OwnedRoms.Entry> spellen, List<Addons.LocalFile> addons,
            Set<String> afwezig) throws IOException {
        Voorraad.Ronde oud = afwezig.isEmpty() ? null : ontleed(c, mappen, 0, null);
        if (oud != null) {
            // a card that was put in halfway already gave some of its files
            Set<String> al = new HashSet<>();
            for (OwnedRoms.Entry e : spellen)
                al.add(e.docId);
            for (Addons.LocalFile a : addons)
                al.add(a.docId);
            spellen = new ArrayList<>(spellen);
            for (OwnedRoms.Entry e : oud.spellen)
                if (afwezig.contains(Mappen.schijf(e.docId)) && al.add(e.docId))
                    spellen.add(e);
            addons = new ArrayList<>(addons);
            for (Addons.LocalFile a : oud.addons.all)
                if (afwezig.contains(Mappen.schijf(a.docId)) && al.add(a.docId))
                    addons.add(a);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1 << 16);
        Uit uit = new Uit(new DataOutputStream(bytes));
        uit.d.writeInt(MERK);
        uit.tekst(mappen);
        uit.d.writeInt(spellen.size());
        for (OwnedRoms.Entry e : spellen) {
            uit.vaak(e.system);
            uit.tekst(e.name);
            uit.vaak(e.folder);
            uit.d.writeLong(e.size);
            uit.vaak(String.valueOf(e.treeUri));
            uit.tekst(e.docId);
            uit.vaak(e.consoleFolderId);
            uit.d.writeBoolean(e.isFolder);
            uit.d.writeLong(e.lastModified);
            uit.tekst(e.innerSheetPath);
            uit.d.writeInt(e.extraDocUris.size());
            for (Uri u : e.extraDocUris)
                uit.tekst(getDocumentId(u));
        }
        uit.d.writeInt(addons.size());
        for (Addons.LocalFile a : addons) {
            uit.vaak(a.system);
            uit.vaak(a.kind);
            uit.tekst(a.name);
            uit.vaak(a.folder);
            uit.d.writeLong(a.size);
            uit.d.writeLong(a.lastModified);
            uit.vaak(String.valueOf(a.treeUri));
            uit.tekst(a.docId);
            uit.vaak(a.parentFolderId);
        }
        uit.d.writeInt(MERK);
        AtomicFile f = bestand(c);
        FileOutputStream out = f.startWrite();
        try {
            bytes.writeTo(out);
            f.finishWrite(out);
        } catch (IOException e) {
            f.failWrite(out);
            throw e;
        }
    }

    /** What was found last time, or null when there is nothing that holds for the folders of now. */
    static synchronized Voorraad.Ronde lees(Context c, SharedPreferences sp, int nr) {
        return lees(c, sp, nr, new Toegang(c));
    }
    static synchronized Voorraad.Ronde lees(Context c, SharedPreferences sp, int nr, Toegang mag) {
        String mappen = mappen(sp);
        return mappen.isEmpty() ? null : ontleed(c, mappen, nr, mag);
    }
    /** mag = null reads everything, also what cannot be reached now. */
    private static Voorraad.Ronde ontleed(Context c, String mappen, int nr, Toegang mag) {
        try {
            In in = new In(new DataInputStream(new ByteArrayInputStream(bestand(c).readFully())));
            if (in.d.readInt() != MERK || !in.tekst().equals(mappen))
                return null;
            List<OwnedRoms.Entry> spellen = new ArrayList<>();
            for (int i = in.d.readInt(); i > 0; i--) {
                String system = in.vaak(), name = in.tekst(), folder = in.vaak();
                long size = in.d.readLong();
                String tree = in.vaak(), docId = in.tekst(), console = in.vaak();
                boolean map = in.d.readBoolean();
                long tijd = in.d.readLong();
                String blad = in.tekst();
                Uri boom = mag == null ? Uri.parse(tree) : mag.boom(tree);
                List<Uri> erbij = new ArrayList<>();
                for (int n = in.d.readInt(); n > 0; n--) {
                    String id = in.tekst();
                    if (boom != null)
                        erbij.add(buildDocumentUriUsingTree(boom, id));
                }
                if (boom != null && Systems.entries.containsKey(system))
                    spellen.add(new OwnedRoms.Entry(system, name, folder, size, boom, buildDocumentUriUsingTree(boom, docId),
                            docId, console, map, tijd, erbij, blad));
            }
            List<Addons.LocalFile> addons = new ArrayList<>();
            for (int i = in.d.readInt(); i > 0; i--) {
                String system = in.vaak(), kind = in.vaak(), name = in.tekst(), folder = in.vaak();
                long size = in.d.readLong(), tijd = in.d.readLong();
                String tree = in.vaak(), docId = in.tekst(), ouder = in.vaak();
                Uri boom = mag == null ? Uri.parse(tree) : mag.boom(tree);
                if (boom != null && Systems.entries.containsKey(system))
                    addons.add(new Addons.LocalFile(system, kind, name, folder, size, tijd, boom,
                            buildDocumentUriUsingTree(boom, docId), docId, ouder));
            }
            if (in.d.readInt() != MERK)
                return null;
            for (OwnedRoms.Entry e : spellen)
                e.vooraf();
            OwnedRoms.sorteer(spellen);
            return new Voorraad.Ronde(nr, mappen, spellen, addons.isEmpty() ? Addons.ScanResult.EMPTY : new Addons.ScanResult(addons),
                    null, mag == null ? new HashSet<>() : new HashSet<>(mag.afwezig));
        } catch (Exception | OutOfMemoryError stuk) {
            // there is none yet, or it is no good: the round that follows makes a new one
            return null;
        }
    }

    /** Which folders may be opened; every file asks it, so each folder is only looked up once. */
    static final class Toegang {
        private final Context c;
        private final java.util.function.Predicate<Uri> toegestaan;
        private final Map<String, Uri> bomen = new HashMap<>();
        final Set<String> afwezig = new HashSet<>();
        Toegang(Context c) {
            this(c, u -> {
                try {
                    Systems.granted(c.getContentResolver(), u);
                    return true;
                } catch (Exception dicht) {
                    return false;
                }
            });
        }
        Toegang(Context c, java.util.function.Predicate<Uri> toegestaan) {
            this.c = c;
            this.toegestaan = toegestaan;
        }
        Uri boom(String tekst) {
            if (!bomen.containsKey(tekst)) {
                Uri u = Uri.parse(tekst);
                try {
                    // updates and DLC are found through a folder inside the one that was allowed
                    String map = getTreeDocumentId(u);
                    if (!toegestaan.test(buildTreeDocumentUri(u.getAuthority(), map)))
                        u = null;
                    else if (!Mappen.aanwezig(c, map)) {
                        afwezig.add(Mappen.schijf(map));
                        u = null;
                    }
                } catch (Exception dicht) {
                    u = null;
                }
                bomen.put(tekst, u);
            }
            return bomen.get(tekst);
        }
    }
    /** Text that comes back often is written once; after that only its number. */
    private static final class Uit {
        final DataOutputStream d;
        private final Map<String, Integer> eerder = new HashMap<>();
        Uit(DataOutputStream d) {
            this.d = d;
        }
        void tekst(String s) throws IOException {
            byte[] b = s.getBytes(StandardCharsets.UTF_8);
            d.writeInt(b.length);
            d.write(b);
        }
        void vaak(String s) throws IOException {
            Integer nr = eerder.get(s);
            d.writeInt(nr == null ? eerder.size() : nr);
            if (nr == null) {
                eerder.put(s, eerder.size());
                tekst(s);
            }
        }
    }
    private static final class In {
        final DataInputStream d;
        private final List<String> eerder = new ArrayList<>();
        In(DataInputStream d) {
            this.d = d;
        }
        String tekst() throws IOException {
            int n = d.readInt();
            if (n < 0 || n > d.available())
                throw new EOFException();
            byte[] b = new byte[n];
            d.readFully(b);
            return new String(b, StandardCharsets.UTF_8);
        }
        String vaak() throws IOException {
            int nr = d.readInt();
            if (nr == eerder.size())
                eerder.add(tekst());
            return eerder.get(nr);
        }
    }
}
