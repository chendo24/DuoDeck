package nl.duodeck;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;

/** The list of files in the ROM folders, and the way from the page of a game to its row in the Bibliotheek. */
final class VoorraadChecks {
    private final Checks t;
    VoorraadChecks(Checks t) {
        this.t = t;
    }
    private static final String BOOM = "content://com.android.externalstorage.documents/tree/primary%3AROMs";
    private static String id(String system, String name) {
        return "primary:ROMs/" + system.toLowerCase(Locale.ROOT) + "/" + name;
    }
    private static Uri doc(String system, String name) {
        return Uri.parse(BOOM + "/document/" + Uri.encode(id(system, name)));
    }
    private static OwnedRoms.Entry rom(String system, String name, Uri... erbij) {
        return new OwnedRoms.Entry(system, name, "Roms › " + system.toLowerCase(Locale.ROOT), 1000 + name.length(),
                Uri.parse(BOOM), doc(system, name), id(system, name), "primary:ROMs/" + system.toLowerCase(Locale.ROOT),
                false, 1700000000000L, Arrays.asList(erbij));
    }
    private static String namen(Main m) {
        StringBuilder b = new StringBuilder();
        for (OwnedRoms.Entry e : m.voorraad.lijst())
            b.append(e.name.charAt(0));
        return b.toString();
    }

    /** Call this without any ROM folder in the settings, so that no real scan comes in between. */
    void live(Main m) {
        Map<String, OwnedRoms.Entry> bezit = m.owned;
        Set<String> lokaal = m.local;
        Addons.ScanResult addons = m.ownedAddons;
        try {
            t.runOnMainSync(() -> volgorde(m));
            boek(m);
            landKrimp(m);
            naarSpel(m);
            opKomst(m, "");
            naElkaar(m, "");
            halfWeg(m, "");
            if (m.dual())
                gewisseld(m);
        } finally {
            t.runOnMainSync(() -> {
                m.owned = bezit;
                m.local = lokaal;
                m.voorraad.zetAddons(addons, m.voorraad.begin());
            });
        }
    }

    private void volgorde(Main m) {
        Voorraad v = m.voorraad;
        Set<String> gba = Collections.singleton("GBA");
        OwnedRoms.Entry a = rom("GBA", "Appel (USA).gba"), b = rom("GBA", "Beer (USA).gba"), n = rom("NES", "Noot (USA).nes");
        t.ok(v.zet(Arrays.asList(a, n), null, v.begin()) && namen(m).equals("NA") | namen(m).equals("AN") && m.owned.size() == 2,
                "a scan of all folders fills the list and its index");
        String vol = namen(m);
        Map<String, OwnedRoms.Entry> kaart = m.owned;
        t.ok(!v.zet(Arrays.asList(rom("GBA", a.name), rom("NES", n.name)), null, v.begin()) && m.owned == kaart,
                "a scan that finds the same files changes nothing");

        int traag = v.begin(), snel = v.begin();
        t.ok(v.zet(Arrays.asList(a, b), gba, snel) && m.owned.size() == 3 && m.owned.containsKey(n.sleutel()),
                "the quick look at one console adds the new game and leaves the others");
        t.ok(!v.zet(Arrays.asList(a, n), null, traag) && m.owned.containsKey(b.sleutel()),
                "a scan that began before the download cannot take the new game away again");

        int oud = v.begin();
        v.weg(b);
        t.ok(!m.owned.containsKey(b.sleutel()) && !v.zet(Arrays.asList(a, b), gba, oud) && namen(m).equals(vol),
                "a scan that began before a removal cannot bring the game back");
        t.ok(v.zet(Arrays.asList(a, b, n), null, v.begin()) && m.owned.containsKey(b.sleutel()),
                "a later scan is believed again");

        OwnedRoms.Entry kopie = rom("GBA", "Beer (Europe).gba");
        v.zet(Arrays.asList(b, kopie), gba, v.begin());
        boolean samen = v.lijst().size() == 3 && m.owned.size() == 2;
        v.weg(kopie);
        t.ok(samen && m.owned.get(b.sleutel()) == b, "a second copy that goes leaves the first one owned");

        int bon = v.begin();
        m.local = new HashSet<>();
        v.erbij("GBA nieuw", "Bestaat niet", true);
        v.zetLokaal(new HashSet<>(), bon);
        boolean blijft = m.local.contains("GBA nieuw");
        v.zetLokaal(new HashSet<>(), v.begin());
        t.ok(blijft && m.local.isEmpty() && !v.wacht(), "receipts read before a download do not hide it");

        Uri schijf = doc("GBA", "Beer (Disc 1).bin");
        OwnedRoms.Entry lijst = rom("GBA", "Beer.m3u", schijf);
        String een = "[\"" + schijf + "\",12,\"Beer (Disc 1).bin\"]";
        t.ok(OwnedRoms.hoortBij(lijst, OwnedRoms.bonBestanden(een)) && OwnedRoms.hoortBij(lijst, OwnedRoms.bonBestanden("[" + een + "]"))
                        && !OwnedRoms.hoortBij(a, OwnedRoms.bonBestanden(een)) && OwnedRoms.bonBestanden("stuk").isEmpty()
                        && !OwnedRoms.hoortBij(lijst, OwnedRoms.bonBestanden("")),
                "a receipt finds the row of its file, also when that lies inside a playlist");
        OwnedRoms.Entry mappen = rom("GBA", "Beer.m3u", doc("GBA", "Beer (Disc 1)"), doc("GBA", "Beer (Disc 2)"));
        Set<String> tweede = OwnedRoms.bonBestanden("[[\"" + doc("GBA", "Beer (Disc 2)/Beer (Disc 2).cue") + "\",12,\"Beer (Disc 2).cue\"]]");
        t.ok(OwnedRoms.hoortBij(mappen, tweede) && !OwnedRoms.hoortBij(rom("GBA", "Beer.m3u", doc("GBA", "Beer (Disc 1)")), tweede),
                "and when the disc has a folder of its own");

        // the same file through another folder that was allowed: the old way in may be closed by now
        OwnedRoms.Entry ander = new OwnedRoms.Entry("GBA", a.name, a.folder, a.size, a.treeUri,
                Uri.parse(doc("GBA", a.name).toString().replace("tree/primary%3AROMs/", "tree/primary%3AROMs%2Fgba/")), a.docId,
                a.consoleFolderId, false, a.lastModified);
        v.zet(Collections.singletonList(a), gba, v.begin());
        t.ok(v.zet(Collections.singletonList(ander), gba, v.begin()) && m.owned.get(a.sleutel()) == ander,
                "a file that is reached through another folder now is taken over");

        // a removal halfway: the look that is thrown away does not take the wait for the new game with it
        v.verwacht.put("GBA", v.begin());
        int halverwege = v.begin();
        v.weg(ander);
        boolean eerst = !v.zet(Collections.singletonList(b), gba, halverwege) && v.wacht();
        t.ok(eerst && v.zet(Collections.singletonList(b), gba, v.begin()) && !v.wacht(), "a look that does not count leaves the wait for the new game");
    }

    /** The list on disk: what a start makes of it, and when it holds its tongue. */
    private void boek(Main m) {
        Context c = m.getApplicationContext();
        Uri mag = null;
        for (UriPermission p : c.getContentResolver().getPersistedUriPermissions())
            if (p.isReadPermission() && p.isWritePermission())
                mag = p.getUri();
        Uri boom = mag;
        AtomicFile f = new AtomicFile(new File(c.getNoBackupFilesDir(), "voorraad.v1"));
        SharedPreferences sp = c.getSharedPreferences("voorraad-proef", 0);
        Voorraad v = m.voorraad;
        byte[] was = null;
        try {
            // volgorde() removes two simulated entries on the UI thread. Finish its queued writes
            // before directly replacing voorraad.v1, otherwise the two test cases race each other.
            waitForBook();
            was = f.getBaseFile().exists() ? f.readFully() : null;
            t.ok(Mappen.aanwezig(c, "primary:ROMs") && !Mappen.aanwezig(c, "FFFF-FFFF:ROMs"), "a card that is not there is known as such");

            // the main folder stands on a card that is not there: nothing of it is found, and nothing is forgotten
            String kaart = "content://com.android.externalstorage.documents/tree/FFFF-FFFF%3AROMs";
            sp.edit().clear().putString("map.Hoofdmap", kaart).commit();
            OwnedRoms.Entry los = new OwnedRoms.Entry("GBA", "Kaartspel (USA).gba", "Roms › gba", 12, Uri.parse(kaart),
                    Uri.parse(kaart + "/document/" + Uri.encode("FFFF-FFFF:ROMs/gba/Kaartspel (USA).gba")), "FFFF-FFFF:ROMs/gba/Kaartspel (USA).gba",
                    "FFFF-FFFF:ROMs/gba", false, 5L);
            VoorraadBoek.schrijf(c, VoorraadBoek.mappen(sp), Arrays.asList(los, rom("NES", "Hierspel (USA).nes")), Collections.emptyList(),
                    Collections.emptySet());
            Voorraad.Ronde weg = v.lees(c, sp);
            t.runOnMainSync(() -> {
                v.zet(Collections.singletonList(rom("NES", "Oud (USA).nes")), null, weg.nr - 1);
                v.neemRonde(weg);
            });
            Main.catalogIO.submit(() -> {}).get();
            String op = new String(f.readFully(), java.nio.charset.StandardCharsets.UTF_8);
            t.ok(weg.spellen.isEmpty() && weg.afwezig.equals(Collections.singleton("FFFF-FFFF")) && op.contains("Kaartspel")
                    && !op.contains("Hierspel"), "a round without the card keeps what stood on it in the list on disk, and only that");
            t.ok(VoorraadBoek.lees(c, sp, 1).spellen.isEmpty(), "but a start without the card does not show it");

            // a granted folder on a missing card is remembered in afwezig so a primary mutation never wipes it
            sp.edit().putString("map.NES", BOOM).commit();
            OwnedRoms.Entry nes1 = rom("NES", "Hierspel1 (USA).nes"), nes2 = rom("NES", "Hierspel2 (USA).nes");
            VoorraadBoek.schrijf(c, VoorraadBoek.mappen(sp), Arrays.asList(los, nes1, nes2), Collections.emptyList(),
                    Collections.emptySet());
            Voorraad.Ronde dicht = VoorraadBoek.lees(c, sp, 1);
            Voorraad.Ronde open = VoorraadBoek.lees(c, sp, v.begin(), new VoorraadBoek.Toegang(c, u -> true));
            t.ok(dicht != null && dicht.afwezig.isEmpty() && open != null && open.spellen.size() == 2
                            && open.afwezig.equals(Collections.singleton("FFFF-FFFF")),
                    "startup cache records absent cards only for granted folders");
            t.runOnMainSync(() -> {
                v.neemRonde(open);
                v.weg(nes1);
            });
            Main.catalogIO.submit(() -> {}).get();
            String naWeg = new String(f.readFully(), java.nio.charset.StandardCharsets.UTF_8);
            t.ok(naWeg.contains("Kaartspel") && naWeg.contains("Hierspel2") && !naWeg.contains("Hierspel1"),
                    "removing a primary game after startup keeps absent SD card entries in voorraad.v1");
            sp.edit().remove("map.NES").commit();

            // Delay the disk queue on purpose. The UI can finish a new scan and then lose the
            // removable volume while catalogue pages are still being saved on the same executor.
            String roots = VoorraadBoek.mappen(sp);
            java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
            Main.catalogIO.execute(() -> {
                try {
                    gate.await(12, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                }
            });
            try {
                t.runOnMainSync(() -> {
                    v.neemRonde(new Voorraad.Ronde(v.begin(), roots, Collections.singletonList(los),
                            Addons.ScanResult.EMPTY, null, new HashSet<>()));
                    v.neemRonde(new Voorraad.Ronde(v.begin(), roots, Collections.emptyList(),
                            Addons.ScanResult.EMPTY, null, new HashSet<>(Collections.singleton("FFFF-FFFF"))));
                });
            } finally {
                gate.countDown();
            }
            waitForBook();
            t.ok(v.lijst().isEmpty() && new String(f.readFully(), java.nio.charset.StandardCharsets.UTF_8).contains("Kaartspel"),
                    "last complete SD scan survives a queued write followed by loss of the card");
            // If that same card is present but empty a later start must not bring a stale row back.
            t.runOnMainSync(() -> v.neemRonde(new Voorraad.Ronde(v.begin(), roots, Collections.emptyList(),
                    Addons.ScanResult.EMPTY, null, new HashSet<>())));
            waitForBook();
            t.ok(!new String(f.readFully(), java.nio.charset.StandardCharsets.UTF_8).contains("Kaartspel"),
                    "an empty remounted card clears the dormant entry even when the visible list is unchanged");

            // Mappen cache key normalizes bare tree URIs and tree-document URIs to the same folder
            Uri boomUri = Uri.parse(BOOM);
            Uri subDoc = DocumentsContract.buildDocumentUriUsingTree(boomUri, "primary:ROMs/switch");
            Uri addonDir = DocumentsContract.buildDocumentUriUsingTree(boomUri, "primary:ROMs/_addons/switch/Updates");
            t.ok(Mappen.sleutel(boomUri, "primary:ROMs/switch").equals(Mappen.sleutel(subDoc, "primary:ROMs/switch"))
                            && Mappen.sleutel(boomUri, "primary:ROMs/_addons/switch/Updates")
                                    .equals(Mappen.sleutel(addonDir, "primary:ROMs/_addons/switch/Updates"))
                            && !Mappen.sleutel(boomUri, "primary:ROMs/switch").equals(Mappen.sleutel(boomUri, "primary:ROMs/gba"))
                            && Mappen.sleutel(Uri.parse("invalid://uri"), "x").equals("invalid://uri\nx"),
                    "Mappen shares its folder cache between bare tree URIs and tree-document URIs");

            // an interrupted scan marks Mappen broken, preserves the interrupt flag, and stops reading
            try (Mappen afgebroken = new Mappen(c)) {
                Thread.currentThread().interrupt();
                try {
                    List<Mappen.Rij> leeg = afgebroken.lees(boomUri, "primary:ROMs/gba");
                    boolean behouden = Thread.interrupted();
                    t.ok(leeg == null && afgebroken.gebroken() && behouden,
                            "Mappen.lees breaks cleanly on an interrupted thread without clearing the interrupt flag");
                    t.ok(afgebroken.lees(boomUri, "primary:ROMs/nes") == null && afgebroken.gebroken(),
                            "a broken Mappen short-circuits subsequent reads");
                } finally {
                    Thread.interrupted();
                }
            }

            // who comes along waits for the last round that began
            int[] keer = new int[1];
            Voorraad.Ronde een = v.lees(c, sp), twee = v.lees(c, sp);
            t.runOnMainSync(() -> {
                boolean mee = v.meelopen(() -> keer[0]++);
                v.neemRonde(een);
                boolean wacht = keer[0] == 0;
                v.neemRonde(twee);
                t.ok(mee && wacht && keer[0] == 1 && !v.meelopen(() -> keer[0]++),
                        "one round along the folders at a time: a second one waits for the outcome");
            });
            Voorraad.Ronde drie = v.lees(c, sp);
            t.runOnMainSync(() -> {
                v.veranderd();
                t.ok(!v.meelopen(() -> keer[0]++), "a round that began before a change is no good to wait for");
                v.neemRonde(drie);
            });
            if (boom == null)
                return;

            String root = DocumentsContract.getTreeDocumentId(boom);
            java.util.function.Function<String, Uri> doc = n -> DocumentsContract.buildDocumentUriUsingTree(boom, root + "/" + n);
            List<OwnedRoms.Entry> spellen = new ArrayList<>(Arrays.asList(
                    new OwnedRoms.Entry("GBA", "Één & twee (USA).gba", "Roms › gba", 12, boom, doc.apply("gba/Één & twee (USA).gba"),
                            root + "/gba/Één & twee (USA).gba", root + "/gba", false, 5L),
                    new OwnedRoms.Entry("PS1", "Lijst.m3u", "Roms › psx", 34, boom, doc.apply("psx/Lijst.m3u"), root + "/psx/Lijst.m3u",
                            root + "/psx", false, 6L, Arrays.asList(doc.apply("psx/A (Disc 1).cue"), doc.apply("psx/A (Disc 2).cue"))),
                    new OwnedRoms.Entry("PS1", "Map", "Roms › psx › Map", 56, boom, doc.apply("psx/Map"), root + "/psx/Map",
                            root + "/psx", true, 7L, Collections.emptyList(), "Map/Map.cue")));
            OwnedRoms.sorteer(spellen);
            Uri inMap = doc.apply("switch/Updates & DLC");
            List<Addons.LocalFile> erbij = Collections.singletonList(new Addons.LocalFile("Switch", Addons.UPDATE,
                    "Proef [0100ABCD12340800][v65536].nsp", "Roms › switch", 78, 8L, inMap, doc.apply("switch/Updates & DLC/Proef [0100ABCD12340800][v65536].nsp"),
                    root + "/switch/Updates & DLC/Proef [0100ABCD12340800][v65536].nsp", root + "/switch/Updates & DLC"));
            sp.edit().clear().putString("map.Hoofdmap", boom.toString()).commit();
            List<OwnedRoms.Entry> metVreemd = new ArrayList<>(spellen);
            metVreemd.add(rom("NES", "Mag niet meer (USA).nes"));
            VoorraadBoek.schrijf(c, VoorraadBoek.mappen(sp), metVreemd, erbij, Collections.emptySet());
            Voorraad.Ronde terug = VoorraadBoek.lees(c, sp, 1);
            t.runOnMainSync(() -> {
                v.zet(spellen, null, v.begin());
                t.ok(!v.zet(terug.spellen, null, v.begin()) && terug.spellen.size() == 3,
                        "the list comes back from disk as it was, without the game in a folder that may not be opened");
                v.zetAddons(new Addons.ScanResult(erbij), v.begin());
                Addons.ScanResult nu = m.ownedAddons;
                v.zetAddons(terug.addons, v.begin());
                t.ok(m.ownedAddons == nu && nu.all.size() == 1 && terug.bonnen == null,
                        "and so do the updates; the receipts wait until the files were looked at");
            });

            byte[] heel = f.readFully();
            boolean stil = true;
            for (int n : new int[] {0, 3, 40, heel.length / 2, heel.length - 1}) {
                FileOutputStream uit = f.startWrite();
                uit.write(heel, 0, n);
                f.finishWrite(uit);
                stil &= VoorraadBoek.lees(c, sp, 1) == null;
            }
            t.ok(stil, "a list that was cut short is not believed");

            VoorraadBoek.schrijf(c, VoorraadBoek.mappen(sp), spellen, erbij, Collections.emptySet());
            sp.edit().putString("map.GB", boom.toString()).commit();
            boolean ander = VoorraadBoek.lees(c, sp, 1) == null;
            sp.edit().clear().commit();
            t.ok(ander && VoorraadBoek.lees(c, sp, 1) == null, "a list of other folders is not shown");

            // the start itself
            m.prefs.edit().putString("map.GB", boom.toString()).commit();
            VoorraadBoek.schrijf(c, VoorraadBoek.mappen(m.prefs), spellen, erbij, Collections.emptySet());
            t.runOnMainSync(() -> {
                v.zet(Collections.emptyList(), null, v.begin());
                v.haalOp();
            });
            t.awaitUi(() -> v.lijst().size() == 3 && m.owned.size() == 3, "after a start the last known list stands there before any folder was read");
            t.runOnMainSync(() -> {
                v.haalOp();
                v.zet(spellen.subList(0, 1), null, v.begin());
            });
            android.os.SystemClock.sleep(600);
            t.runOnMainSync(() -> t.ok(v.lijst().size() == 1, "what was really read is never replaced by the list on disk"));

            // a live single-console update beating haalOp() must still be persisted to voorraad.v1
            OwnedRoms.Entry nieuwGb = new OwnedRoms.Entry("GB", "Vers (USA).gb", "Roms › gb", 99, boom,
                    doc.apply("gb/Vers (USA).gb"), root + "/gb/Vers (USA).gb", root + "/gb", false, 9L);
            VoorraadBoek.schrijf(c, VoorraadBoek.mappen(m.prefs), spellen, erbij, Collections.emptySet());
            t.runOnMainSync(() -> {
                v.zet(Collections.emptyList(), null, v.begin());
                v.haalOp();
                v.zet(Collections.singletonList(nieuwGb), Collections.singleton("GB"), v.begin());
            });
            t.awaitUi(() -> v.lijst().size() == 4, "haalOp merges a newer single-console scan with cached consoles");
            Main.catalogIO.submit(() -> {}).get();
            Voorraad.Ronde samengevoegd = VoorraadBoek.lees(c, m.prefs, 1);
            boolean heeftVers = false;
            if (samengevoegd != null)
                for (OwnedRoms.Entry e : samengevoegd.spellen)
                    heeftVers |= "Vers (USA).gb".equals(e.name);
            t.ok(samengevoegd != null && samengevoegd.spellen.size() == 4 && heeftVers,
                    "haalOp writes the merged list to disk when live changes beat cache load");

            // and the round writes down what it finds
            Voorraad.Ronde echt = v.lees(c, m.prefs);
            t.runOnMainSync(() -> v.neemRonde(echt));
            Main.catalogIO.submit(() -> {}).get();
            Voorraad.Ronde bewaard = VoorraadBoek.lees(c, m.prefs, 1);
            t.runOnMainSync(() -> t.ok(echt.afwezig.isEmpty() && bewaard != null && bewaard.spellen.size() == echt.spellen.size()
                            && !v.zet(bewaard.spellen, null, v.begin()),
                    "a round puts its outcome on disk for the next start"));
            long tijd = f.getBaseFile().lastModified();
            Voorraad.Ronde weer = v.lees(c, m.prefs);
            t.runOnMainSync(() -> v.neemRonde(weer));
            Main.catalogIO.submit(() -> {}).get();
            t.ok(f.getBaseFile().lastModified() == tijd, "and does not write when nothing changed");
            verwijder(m, boom, v);
        } catch (Exception e) {
            throw new AssertionError(e);
        } finally {
            m.prefs.edit().remove("map.GB").commit();
            waitForBook();
            c.deleteSharedPreferences("voorraad-proef");
            f.delete();
            if (was != null)
                try {
                    FileOutputStream uit = f.startWrite();
                    uit.write(was);
                    f.finishWrite(uit);
                } catch (IOException ignored) {
                }
        }
    }

    private static void waitForBook() {
        try {
            Main.catalogIO.submit(() -> {}).get(12, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new AssertionError("library writer did not finish", e);
        }
    }

    /** The button itself, with a real file: a row may come from the list of last time. */
    private void verwijder(Main m, Uri boom, Voorraad v) throws Exception {
        String naam = "Verwijderproef (USA).gb";
        Uri doc = DocumentsContract.createDocument(m.getContentResolver(), Files.directory(boom), "application/octet-stream", naam);
        try {
            try (OutputStream uit = m.getContentResolver().openOutputStream(doc, "w")) {
                uit.write(Net.utf("proef"));
            }
            OwnedRoms.Entry rom = gb(m, naam);
            OwnedRoms.Entry kopie = new OwnedRoms.Entry("GB", "Verwijderproef (USA).zip", rom.folder, 5, boom, rom.docUri,
                    rom.docId.replace(".gb", ".zip"), rom.consoleFolderId, false, 5L);
            t.runOnMainSync(() -> {
                v.zet(Arrays.asList(rom, kopie), null, v.begin());
                Library.open(m);
            });
            int voorVeranderd = v.verandering;
            druk(m, rom, kopie);
            t.awaitUi(() -> m.notice.equals(Library.VERANDERD) && m.libraryMgr.visible(), "he is told that nothing was removed");
            t.ok(v.verandering > voorVeranderd, "a rejected delete invalidates any in-flight scan round");
            t.ok(gb(m, naam) != null, "a duplicate stays when the copy that would be left is gone");
            t.awaitUi(() -> !v.lijst().contains(kopie), "and the list is read again");
            druk(m, rom, null);
            t.awaitUi(() -> m.notice.contains("verwijderd ✓") && m.libraryMgr.visible(), "the game itself is removed");
            t.ok(gb(m, naam) == null, "a game that stands there goes");
            t.runOnMainSync(() -> t.press(m, 97));
            t.awaitUi(() -> m.current == null, "back from the Bibliotheek");
        } finally {
            try {
                DocumentsContract.deleteDocument(m.getContentResolver(), doc);
            } catch (Exception weg) {
                // removed by the test itself
            }
        }
    }
    private static OwnedRoms.Entry gb(Main m, String naam) {
        for (OwnedRoms.Entry e : OwnedRoms.scanAll(m, m.prefs, Collections.singleton("GB")))
            if (e.name.equals(naam))
                return e;
        return null;
    }
    private void druk(Main m, OwnedRoms.Entry rom, OwnedRoms.Entry houd) {
        AlertDialog[] was = new AlertDialog[1];
        t.runOnMainSync(() -> {
            was[0] = m.current;
            m.libraryMgr.confirmDelete(new Library.Item(rom, "Verwijderproef", null, ""), houd);
        });
        t.awaitUi(() -> m.current != null && m.current != was[0] && m.current.getButton(-1) != null
                && "Verwijderen".contentEquals(m.current.getButton(-1).getText()), "question before removing");
        t.runOnMainSync(() -> m.current.getButton(-1).performClick());
    }

    /** A list that shrinks below landt before the first pre-draw never leaves landt stuck true. */
    private void landKrimp(Main m) {
        int[] count = {40};
        boolean[] begonnen = {false};
        Motion.ListGlide[] glide = new Motion.ListGlide[1];
        AlertDialog[] dlg = new AlertDialog[1];
        try {
            t.runOnMainSync(() -> {
                android.widget.ListView lv = new android.widget.ListView(m);
                android.widget.BaseAdapter ad = new android.widget.BaseAdapter() {
                    public int getCount() {
                        return count[0];
                    }
                    public Object getItem(int i) {
                        return i;
                    }
                    public long getItemId(int i) {
                        return i;
                    }
                    public android.view.View getView(int i, android.view.View cv, android.view.ViewGroup p) {
                        android.widget.TextView tv = cv instanceof android.widget.TextView
                                ? (android.widget.TextView) cv : new android.widget.TextView(m);
                        tv.setText("Rij " + i);
                        return tv;
                    }
                };
                lv.setAdapter(ad);
                dlg[0] = new AlertDialog.Builder(m).setView(lv).show();
                glide[0] = new Motion.ListGlide(lv, null);
                glide[0].landen(30, () -> begonnen[0] = true);
                count[0] = 5;
                ad.notifyDataSetChanged();
            });
            t.awaitUi(() -> !glide[0].landt() && begonnen[0],
                    "shrinking a list before pre-draw clears landt and calls begonnen");
        } finally {
            t.runOnMainSync(() -> {
                if (dlg[0] != null && dlg[0].isShowing())
                    dlg[0].dismiss();
            });
        }
    }

    private static Library.Row rij(Main m) {
        return m.option >= 0 && m.option < m.libraryMgr.rows.size() ? m.libraryMgr.rows.get(m.option) : null;
    }
    private void naarSpel(Main m) {
        Catalog.Game g = new Catalog.Game("Spel 31", "GBA", "BlueRoms");
        g.file = "Spel 31 (USA).gba";
        t.runOnMainSync(() -> {
            List<OwnedRoms.Entry> alles = new ArrayList<>();
            for (int i = 10; i < 50; i++)
                alles.add(rom("GBA", "Spel " + i + " (USA).gba"));
            m.voorraad.zet(alles, null, m.voorraad.begin());
            new Store(m, Store.singleGroup(g)).open();
        });
        t.awaitUi(() -> m.store != null && m.store.visible(), "page of a game that is there");
        t.runOnMainSync(() -> {
            t.ok(m.store.button().equals(Store.IN_BIEB) && Spelblad.stand(m).kop.equals(Store.IN_BIEB)
                            && Sheets.symbol(m.store.button()).equals("check"),
                    "the button of a game that is there says that it stands in the Bibliotheek");
            m.store.primary();
        });
        t.awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible() && m.current.getListView() != null
                && m.current.getListView().getHeight() > 0, "the button opens the Bibliotheek");
        t.waitForIdleSync();
        t.runOnMainSync(() -> {
            Library.Row r = rij(m);
            t.ok(r != null && !r.child && r.item != null && r.item.rom.name.equals(g.file) && m.libraryMgr.expandedId == null,
                    "it opens at that very game, and leaves it folded: " + m.option + " " + (r == null || r.item == null ? null : r.item.rom.name) + " " + m.libraryMgr.expandedId);
            t.ok(opScherm(m, m.option), "the row of the game is in sight at once");
        });
        t.awaitUi(() -> plek(m) > .25f && plek(m) < .55f, "and comes to rest a little above the middle of the page");
        android.os.SystemClock.sleep(700);
        // a scan that finds more games above it: the row he looks at does not move
        t.runOnMainSync(() -> {
            float was = plek(m);
            int rij = m.option;
            List<OwnedRoms.Entry> meer = new ArrayList<>();
            for (int i = 0; i < 3; i++)
                meer.add(rom("GBA", "Aap " + i + " (USA).gba"));
            for (int i = 10; i < 50; i++)
                meer.add(rom("GBA", "Spel " + i + " (USA).gba"));
            m.voorraad.zet(meer, null, m.voorraad.begin());
            m.libraryMgr.vernieuwd();
            plekken[0] = was;
            plekken[1] = rij;
        });
        t.waitForIdleSync();
        t.runOnMainSync(() -> {
            Library.Row r = rij(m);
            t.ok(r != null && r.item != null && r.item.rom.name.equals(g.file) && m.option == plekken[1] + 3 && Math.abs(plek(m) - plekken[0]) < .02f,
                    "new games above it do not move the row he looks at, " + plekken[0] + " " + plek(m) + " " + plekken[1] + " " + m.option
                            + " " + (r == null || r.item == null ? null : r.item.rom.name));
            t.press(m, 97);
        });
        t.awaitUi(() -> m.store != null && m.store.visible(), "B goes straight back to the page of the game");
        t.runOnMainSync(() -> m.store.primary());
        t.awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible(), "again to the Bibliotheek");
        t.runOnMainSync(() -> {
            boolean dicht = m.libraryMgr.expandedId == null;
            m.libraryMgr.handleClick(m.option);
            Library.Row r = rij(m);
            t.ok(dicht && r != null && r.child && !"delete_rom".equals(r.actionId) && r.item.id.equals(m.libraryMgr.expandedId) && r.item.rom.name.equals(g.file),
                    "he unfolds the row himself, and does not stand on the button that deletes");
            t.press(m, 97);
            t.ok(m.libraryMgr != null && m.libraryMgr.visible() && m.libraryMgr.expandedId == null,
                    "after that B first folds the row up, as for every other game");
            t.press(m, 97);
        });
        t.awaitUi(() -> m.store != null && m.store.visible(), "and then goes back to the game");

        // from the Bibliotheek to the game, and with its button to the Bibliotheek again: every B is one step back
        t.runOnMainSync(() -> {
            t.press(m, 97);
            Library.open(m);
            for (int i = 0; i < m.libraryMgr.rows.size(); i++)
                if (m.libraryMgr.rows.get(i).item != null && m.libraryMgr.rows.get(i).item.rom.name.equals(g.file)) {
                    m.libraryMgr.handleClick(i);
                    break;
                }
        });
        t.waitForIdleSync();
        for (int ronde = 0; ronde < 3; ronde++) {
            t.runOnMainSync(() -> {
                m.nav.page.row = m.option;
                m.nav.selected(m.nav.page, m.option, n -> new Store(m, Store.singleGroup(g)).open());
            });
            t.awaitUi(() -> m.store != null && m.store.visible(), "from the Bibliotheek to the page of the game");
            t.runOnMainSync(() -> m.store.primary());
            t.awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible(), "and to the Bibliotheek once more");
        }
        t.runOnMainSync(() -> {
            int diep = 0;
            for (Nav.Page p = m.nav.page; p != null; p = p.parent) diep++;
            t.ok(diep == 3, "going round makes no longer way back, " + diep);
            t.press(m, 97);
        });
        t.awaitUi(() -> m.store != null && m.store.visible(), "B from there is the page of the game, not the shop");
        t.runOnMainSync(() -> t.press(m, 97));
        t.awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible(), "and B after that the Bibliotheek he began in");
        t.runOnMainSync(() -> {
            m.current.cancel();
            new Store(m, Store.singleGroup(g)).open();
        });
        t.awaitUi(() -> m.store != null && m.store.visible(), "the page of the game again");
        // he picks another release by hand
        t.runOnMainSync(() -> {
            Catalog.Game was = m.store.selected, ander = new Catalog.Game(g.title, g.system, "BlueRoms");
            ander.file = "Spel 31 (Europe).zip";
            ander.gekozen = true;
            m.store.selected = ander;
            boolean vraagt = m.store.haaltAndere() && m.store.button().equals("Andere versie ophalen") && Spelblad.stand(m).soort == Spelblad.RUST;
            m.store.issue = "Geen verbinding.";
            Spelblad.Stand mis = Spelblad.stand(m);
            t.ok(vraagt && m.store.button().equals("Probeer opnieuw") && mis.soort == Spelblad.FOUT && mis.fout.equals(m.store.issue),
                    "another release is asked for, and the page tells when that failed");
            m.store.issue = "";
            // a source without a file name: only the title says that it is the same game
            ander.file = "";
            t.ok(!m.store.haaltAndere(), "a release without a file name is not taken for another one");
            m.store.selected = was;
        });

        // the file is gone: the list says so and the page of the game does not promise it any longer
        t.runOnMainSync(() -> {
            m.local = new HashSet<>(Collections.singleton(g.key()));
            m.voorraad.zet(new ArrayList<>(), null, m.voorraad.begin());
            t.ok(m.store.button().equals(Store.IN_BIEB), "a receipt alone keeps the button");
            m.store.primary();
            t.ok(m.libraryMgr.visible() && m.libraryMgr.expandedId == null, "a file that is nowhere opens no row");
        });
        t.awaitUi(() -> !m.local.contains(g.key()), "the receipts are read again when the file is gone");
        t.runOnMainSync(() -> t.press(m, 97));
        t.awaitUi(() -> m.store != null && m.store.visible() && !m.store.button().equals(Store.IN_BIEB),
                "the page of the game offers a download again");
        t.runOnMainSync(() -> m.current.dismiss());
        t.awaitUi(() -> m.current == null, "back in the shop");
    }
    private static List<OwnedRoms.Entry> roms(String extra, int aantal) {
        List<OwnedRoms.Entry> uit = new ArrayList<>();
        for (int i = 0; i < aantal; i++)
            uit.add(rom("GBA", extra + " " + i + " (USA).gba"));
        for (int i = 10; i < 50; i++)
            uit.add(rom("GBA", "Spel " + i + " (USA).gba"));
        return uit;
    }
    /**
     * The game he came for is only found while the Bibliotheek already stands there; the list goes to it. And when it is
     * known at once, no picture shows another part of the list first.
     */
    private void opKomst(Main m, String hoe) {
        Catalog.Game g = new Catalog.Game("Spel 38", "GBA", "BlueRoms");
        g.file = "Spel 38 (USA).gba";
        t.runOnMainSync(() -> {
            List<OwnedRoms.Entry> zonder = roms("Aap", 0);
            zonder.removeIf(e -> e.name.equals(g.file));
            m.voorraad.zet(zonder, null, m.voorraad.begin());
            Library.open(m);
        });
        t.awaitUi(() -> lijst(m) != null && lijst(m).getChildCount() > 0, "the Bibliotheek without the new game" + hoe);
        t.waitForIdleSync();
        boolean onder = m.dual() && !m.swapped;
        if (!onder) {
            // his finger was on the list; the system tells the window a moment later
            t.setInTouchMode(true);
            t.awaitUi(() -> lijst(m).isInTouchMode(), "the finger is noticed" + hoe);
        }
        t.runOnMainSync(() -> {
            m.libraryMgr.doel = g;
            m.voorraad.zet(roms("Aap", 0), null, m.voorraad.begin());
            m.libraryMgr.vernieuwd();
            Library.Row r = rij(m);
            t.ok(r != null && r.item != null && r.item.rom.name.equals(g.file) && m.libraryMgr.expandedId == null,
                    "a game that is found later is chosen as soon as it is there" + hoe);
        });
        t.awaitUi(() -> plek(m) > .2f && plek(m) < .55f, "and the list goes to it" + hoe);
        android.os.SystemClock.sleep(600);
        // open and shut: the row of the game itself is never away, and nothing starts with a jump
        int[] weg = new int[2];
        int kop = m.option;
        t.runOnMainSync(() -> {
            android.widget.ListView l = lijst(m);
            t.ok(onder || l.getSelectedItemPosition() == kop, "its row is marked, also after a finger" + hoe);
            int top = l.getChildAt(kop - l.getFirstVisiblePosition()).getTop();
            l.getViewTreeObserver().addOnDrawListener(() -> {
                if (m.libraryMgr == null || !m.libraryMgr.visible() || l.getChildCount() == 0)
                    return;
                android.view.View v = l.getChildAt(kop - l.getFirstVisiblePosition());
                if (weg[0]++ == 0 && !onder && (v == null || Math.abs(v.getTop() - top) > 2) || v == null || v.getTop() < 0)
                    weg[1]++;
            });
            m.libraryMgr.handleClick(kop);
        });
        t.waitForIdleSync();
        android.os.SystemClock.sleep(900);
        t.runOnMainSync(() -> {
            Library.Row r = rij(m);
            int laatste = kop;
            while (laatste + 1 < m.libraryMgr.rows.size() && m.libraryMgr.rows.get(laatste + 1).child)
                laatste++;
            t.ok(weg[0] > 0 && weg[1] == 0 && opScherm(m, kop), "unfolding never takes the row of the game away" + hoe + ", " + weg[1] + " of " + weg[0]);
            t.ok(r.child && opScherm(m, m.option) && laatste > kop && (onder || lijst(m).getSelectedItemPosition() == m.option),
                    "and the chosen button is in sight" + hoe);
            plekken[0] = lijst(m).getChildAt(kop - lijst(m).getFirstVisiblePosition()).getTop();
            t.ok(m.libraryMgr.collapseIfExpanded(), "it folds up again" + hoe);
        });
        t.waitForIdleSync();
        android.os.SystemClock.sleep(500);
        t.runOnMainSync(() -> {
            android.view.View v = lijst(m).getChildAt(kop - lijst(m).getFirstVisiblePosition());
            t.ok(m.option == kop && weg[1] == 0 && v != null && (onder || Math.abs(v.getTop() - plekken[0]) <= 2),
                    "and then its row stays where it was" + hoe + ", " + plekken[0] + " " + (v == null ? null : v.getTop()));
            m.current.cancel();
        });
        t.awaitUi(() -> m.current == null, "the shop again" + hoe);
        int[] beelden = new int[2];
        t.runOnMainSync(() -> {
            Library.open(m, g);
            android.widget.ListView l = lijst(m);
            l.getViewTreeObserver().addOnDrawListener(() -> {
                if (l.getChildCount() == 0 || m.libraryMgr == null || !m.libraryMgr.visible())
                    return;
                beelden[0]++;
                if (plek(m) < 0)
                    beelden[1]++;
            });
        });
        t.awaitUi(() -> plek(m) > .2f && plek(m) < .55f, "it opens at that game" + hoe);
        android.os.SystemClock.sleep(700);
        t.runOnMainSync(() -> t.ok(beelden[1] == 0, "and never shows another part of the list first" + hoe + ", " + beelden[1] + " of " + beelden[0]));
        t.runOnMainSync(() -> m.current.cancel());
        t.awaitUi(() -> m.current == null, "and the shop" + hoe);
    }
    /** One game is open, and he goes on with the buttons to the next one and opens that: the first folds up above it. */
    private void naElkaar(Main m, String hoe) {
        t.setInTouchMode(false);
        t.runOnMainSync(() -> {
            m.voorraad.zet(roms("Aap", 0), null, m.voorraad.begin());
            Catalog.Game g = new Catalog.Game("Spel 25", "GBA", "BlueRoms");
            g.file = "Spel 25 (USA).gba";
            Library.open(m, g);
        });
        t.awaitUi(() -> plek(m) > .2f && plek(m) < .55f, "it opens in the middle of the list" + hoe);
        android.os.SystemClock.sleep(500);
        t.runOnMainSync(() -> m.libraryMgr.handleClick(m.option));
        for (int ronde = 0; ronde < 3; ronde++) {
            android.os.SystemClock.sleep(600);
            for (int k = 0; k < 6 && rij(m).child; k++) {
                t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_DPAD_DOWN));
                android.os.SystemClock.sleep(160);
            }
            android.os.SystemClock.sleep(400);
            String wie = "Spel " + (26 + ronde) + " (USA).gba";
            t.runOnMainSync(() -> {
                t.ok(!rij(m).child && rij(m).item.rom.name.equals(wie) && opScherm(m, m.option), "down goes on to the next game" + hoe);
                m.libraryMgr.handleClick(m.option);
            });
            t.waitForIdleSync();
            android.os.SystemClock.sleep(700);
            t.runOnMainSync(() -> {
                int kop = m.option, laatste = m.option;
                while (kop > 0 && m.libraryMgr.rows.get(kop).child)
                    kop--;
                while (laatste + 1 < m.libraryMgr.rows.size() && m.libraryMgr.rows.get(laatste + 1).child)
                    laatste++;
                android.widget.ListView l = lijst(m);
                t.ok(rij(m).child && rij(m).item.rom.name.equals(wie) && opScherm(m, kop) && opScherm(m, m.option) && opScherm(m, laatste),
                        "the next game unfolds with all its buttons in sight" + hoe + ", " + kop + " " + m.option + " " + laatste + " of "
                                + l.getFirstVisiblePosition() + "-" + l.getLastVisiblePosition());
            });
        }
        t.runOnMainSync(() -> m.current.cancel());
        t.awaitUi(() -> m.current == null, "the shop after two games" + hoe);
    }
    /** The row of the open game has half gone past an edge of the list; folded up it is chosen, and whole again. */
    private void halfWeg(Main m, String hoe) {
        t.setInTouchMode(false);
        for (boolean boven : new boolean[] {true, false}) {
            String rand = (boven ? ", at the top" : ", at the bottom") + hoe;
            t.runOnMainSync(() -> {
                Catalog.Game g = new Catalog.Game("Spel 25", "GBA", "BlueRoms");
                g.file = "Spel 25 (USA).gba";
                Library.open(m, g);
            });
            t.awaitUi(() -> plek(m) > .2f && plek(m) < .55f, "it opens in the middle of the list" + rand);
            android.os.SystemClock.sleep(500);
            int kop = m.option;
            t.runOnMainSync(() -> m.libraryMgr.handleClick(kop));
            android.os.SystemClock.sleep(600);
            for (int k = 0; k < 6 && !boven && m.option >= kop; k++) {
                t.runOnMainSync(() -> t.press(m, android.view.KeyEvent.KEYCODE_DPAD_UP));
                android.os.SystemClock.sleep(160);
            }
            android.os.SystemClock.sleep(300);
            t.runOnMainSync(() -> {
                android.widget.ListView l = lijst(m);
                android.view.View v = l.getChildAt(kop - l.getFirstVisiblePosition());
                l.scrollListBy(boven ? v.getTop() + v.getHeight() / 2 : v.getTop() + v.getHeight() / 2 - l.getHeight());
            });
            android.os.SystemClock.sleep(200);
            t.runOnMainSync(() -> {
                android.widget.ListView l = lijst(m);
                t.ok(l.getChildAt(kop - l.getFirstVisiblePosition()) != null && !opScherm(m, kop), "the row of the game stands half out of sight" + rand);
                t.ok(m.libraryMgr.collapseIfExpanded(), "it folds up from there" + rand);
            });
            t.waitForIdleSync();
            android.os.SystemClock.sleep(600);
            t.runOnMainSync(() -> {
                t.ok(m.option == kop && !rij(m).child && opScherm(m, kop), "and then the row is whole again" + rand);
                m.current.cancel();
            });
            t.awaitUi(() -> m.current == null, "the shop after folding" + rand);
        }
    }
    /** Upper and lower exchanged: the list is then the ordinary one of the page, on the upper screen. */
    private void gewisseld(Main m) {
        boolean vooraf = m.swapped;
        try {
            wissel(m, true);
            opKomst(m, ", with the screens exchanged");
            naElkaar(m, ", with the screens exchanged");
            halfWeg(m, ", with the screens exchanged");
            Catalog.Game g = new Catalog.Game("Spel 31", "GBA", "BlueRoms");
            g.file = "Spel 31 (USA).gba";
            t.runOnMainSync(() -> Library.open(m, g));
            t.awaitUi(() -> plek(m) > .2f && plek(m) < .55f, "exchanged: it opens at another game");
            t.waitForIdleSync();
            t.runOnMainSync(() -> {
                plekken[0] = plek(m);
                plekken[1] = m.option;
                t.ok(lijst(m).getSelectedItemPosition() == m.option, "exchanged: the cursor stands on it");
                m.voorraad.zet(roms("Aap", 3), null, m.voorraad.begin());
                m.libraryMgr.vernieuwd();
            });
            t.waitForIdleSync();
            t.runOnMainSync(() -> {
                t.ok(m.option == plekken[1] + 3 && Math.abs(plek(m) - plekken[0]) < .02f,
                        "exchanged: new games above it do not move its row, " + plekken[0] + " " + plek(m));
                m.current.cancel();
            });
            t.awaitUi(() -> m.current == null, "exchanged: back in the shop");
        } finally {
            wissel(m, vooraf);
        }
    }
    private void wissel(Main m, boolean om) {
        t.runOnMainSync(() -> {
            if (m.current != null)
                m.current.cancel();
            m.swapped = om;
            m.primary.rebuild();
            if (m.second != null)
                m.second.rebuild();
        });
        t.waitForIdleSync();
    }
    private final float[] plekken = new float[2];
    private static android.widget.ListView lijst(Main m) {
        boolean onder = m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote;
        return onder ? ((Remote) m.second.getChildAt(0)).choices : m.current.getListView();
    }
    /** How far down the page the chosen row stands: 0 is the top, 1 the bottom; below 0 when it is not in sight. */
    private static float plek(Main m) {
        android.widget.ListView l = lijst(m);
        android.view.View v = l == null ? null : l.getChildAt(m.option - l.getFirstVisiblePosition());
        return v == null ? -1 : (v.getTop() + v.getBottom()) / 2f / l.getHeight();
    }
    /** Is this row whole on the screen that shows the list? */
    private static boolean opScherm(Main m, int rij) {
        android.widget.ListView l = lijst(m);
        android.view.View v = l == null ? null : l.getChildAt(rij - l.getFirstVisiblePosition());
        return v != null && v.getTop() >= 0 && v.getBottom() <= l.getHeight();
    }
}
