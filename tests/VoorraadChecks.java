package nl.duodeck;

import android.net.Uri;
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
        try {
            t.runOnMainSync(() -> volgorde(m));
            naarSpel(m);
        } finally {
            t.runOnMainSync(() -> {
                m.owned = bezit;
                m.local = lokaal;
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
            t.ok(r != null && r.child && r.item.rom.name.equals(g.file) && !"delete_rom".equals(r.actionId),
                    "it opens at that very game, unfolded, and not on the button that deletes");
            t.ok(opScherm(m, m.option), "the row of the game is in sight at once");
            t.press(m, 97);
        });
        t.awaitUi(() -> m.store != null && m.store.visible(), "B goes straight back to the page of the game");
        t.runOnMainSync(() -> m.store.primary());
        t.awaitUi(() -> m.libraryMgr != null && m.libraryMgr.visible(), "again to the Bibliotheek");
        t.runOnMainSync(() -> {
            Library.Row r = rij(m);
            int kop = m.option;
            while (kop > 0 && m.libraryMgr.rows.get(kop).child)
                kop--;
            m.libraryMgr.handleClick(kop);
            boolean dicht = m.libraryMgr.expandedId == null;
            m.libraryMgr.handleClick(kop);
            t.ok(r != null && r.child && dicht && m.libraryMgr.expandedId != null, "his row folds up and opens again");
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
    /** Is this row whole on the screen that shows the list? */
    private static boolean opScherm(Main m, int rij) {
        boolean onder = m.dual() && !m.swapped && m.second != null && m.second.getChildAt(0) instanceof Remote;
        android.widget.ListView l = onder ? ((Remote) m.second.getChildAt(0)).choices : m.current.getListView();
        android.view.View v = l == null ? null : l.getChildAt(rij - l.getFirstVisiblePosition());
        return v != null && v.getTop() >= 0 && v.getBottom() <= l.getHeight();
    }
}
