package nl.duodeck;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * What stands in the ROM folders. Scans overlap: one of everything takes seconds, and a download may land halfway.
 * So every scan and every change gets a number when it begins, and a console only takes the word of a scan that
 * began after its last change. Only begin() may be called from another thread than that of the screen.
 */
final class Voorraad {
    private final Main m;
    private final AtomicInteger klok = new AtomicInteger();
    private List<OwnedRoms.Entry> lijst = Collections.emptyList();
    /** The index that was made of lijst; another one in Main means that somebody put his own there. */
    private Map<String, OwnedRoms.Entry> kaart;
    private final Map<String, Integer> gezien = new HashMap<>();
    /** Consoles that a new download is still missing from, with the number of that download. */
    final Map<String, Integer> verwacht = new HashMap<>();
    private int alles, addons, lokaal;

    Voorraad(Main owner) {
        m = owner;
        kaart = m.owned;
    }
    int begin() {
        return klok.incrementAndGet();
    }
    /** Every file, second copies included, in the order of the Bibliotheek; the same list until something changes. */
    List<OwnedRoms.Entry> lijst() {
        if (kaart != m.owned) {
            lijst = new ArrayList<>(m.owned.values());
            OwnedRoms.sorteer(lijst);
            kaart = m.owned;
        }
        return lijst;
    }
    /** True while a file that was just saved is not in the list yet. */
    boolean wacht() {
        return !verwacht.isEmpty();
    }

    /** A download put a file down: that console is looked at right away; the round along all folders takes longer. */
    void erbij(String key, String system, boolean spel) {
        if (!key.isEmpty())
            m.local.add(key);
        lokaal = begin();
        if (spel && Systems.hasFolder(system)) {
            verwacht.put(system, begin());
            zoek(system);
        }
    }
    /** Reads the folders of one console. */
    void zoek(String system) {
        Context app = m.getApplicationContext();
        Set<String> alleen = Collections.singleton(system);
        m.async(() -> {
            int nr = begin();
            List<OwnedRoms.Entry> gevonden = OwnedRoms.scanAll(app, Transfer.prefs(app), alleen);
            m.ui.post(() -> {
                if (Main.live == m && zet(gevonden, alleen, nr))
                    m.bezitVeranderd();
                else if (Main.live == m && m.libraryMgr != null)
                    m.libraryMgr.vernieuwd();
            });
        });
    }

    /** Takes over what a scan found; alleen = the consoles it looked at, null for all. True when that changed anything. */
    boolean zet(List<OwnedRoms.Entry> gevonden, Set<String> alleen, int nr) {
        List<OwnedRoms.Entry> oud = lijst(), nieuw = new ArrayList<>(oud.size() + gevonden.size());
        Set<String> ids = new HashSet<>();
        for (OwnedRoms.Entry e : oud)
            if (!mag(e.system, alleen, nr)) {
                nieuw.add(e);
                ids.add(e.docId);
            }
        int blijft = nieuw.size();
        for (OwnedRoms.Entry e : gevonden)
            if (mag(e.system, alleen, nr) && (e.docId.isEmpty() || ids.add(e.docId)))
                nieuw.add(e);
        if (blijft > 0)
            OwnedRoms.sorteer(nieuw);
        // only a scan that was believed can have brought the new download
        verwacht.entrySet().removeIf(v -> v.getValue() < nr && mag(v.getKey(), alleen, nr));
        if (alleen == null)
            alles = Math.max(alles, nr);
        else
            for (String s : alleen)
                gezien.merge(s, nr, Math::max);
        if (gelijk(oud, nieuw))
            return false;
        neem(nieuw);
        return true;
    }
    private boolean mag(String system, Set<String> alleen, int nr) {
        return (alleen == null || alleen.contains(system)) && nr > Math.max(alles, gezien.getOrDefault(system, 0));
    }
    private void neem(List<OwnedRoms.Entry> nieuw) {
        Map<String, OwnedRoms.Entry> index = new HashMap<>(nieuw.size() * 2);
        for (OwnedRoms.Entry e : nieuw)
            if (!e.sleutel().isEmpty())
                index.put(e.sleutel(), e);
        lijst = nieuw;
        m.owned = kaart = index.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(index);
    }
    private static boolean gelijk(List<OwnedRoms.Entry> a, List<OwnedRoms.Entry> b) {
        if (a.size() != b.size())
            return false;
        for (int i = 0; i < a.size(); i++) {
            OwnedRoms.Entry x = a.get(i), y = b.get(i);
            if (x != y && (!x.docId.equals(y.docId) || !x.system.equals(y.system) || !x.name.equals(y.name)
                    || !Objects.equals(x.docUri, y.docUri) || !x.folder.equals(y.folder) || x.size != y.size || x.lastModified != y.lastModified
                    || !x.innerSheetPath.equals(y.innerSheetPath) || !x.extraDocUris.equals(y.extraDocUris)))
                return false;
        }
        return true;
    }
    /** A game was removed here; a scan that still saw it comes too late. */
    void weg(OwnedRoms.Entry rom) {
        List<OwnedRoms.Entry> nieuw = new ArrayList<>(lijst());
        nieuw.removeIf(e -> e == rom || e.docId.equals(rom.docId) && e.system.equals(rom.system) && e.name.equals(rom.name));
        neem(nieuw);
        gezien.put(rom.system, begin());
    }

    void zetLokaal(Set<String> bonnen, int nr) {
        if (nr <= lokaal)
            return;
        lokaal = nr;
        m.local = bonnen;
    }
    /** The receipts were changed on the screen; a scan that read them before that is too late. */
    void lokaalVeranderd() {
        lokaal = begin();
    }
    void zetAddons(Addons.ScanResult nieuw, int nr) {
        if (nr <= addons)
            return;
        addons = nr;
        if (!gelijk(m.ownedAddons, nieuw))
            m.ownedAddons = nieuw;
    }
    void addonsWeg(Set<String> docIds) {
        m.ownedAddons = m.ownedAddons.withoutDocIds(docIds);
        addons = begin();
    }
    private static boolean gelijk(Addons.ScanResult a, Addons.ScanResult b) {
        if (a.all.size() != b.all.size())
            return false;
        for (int i = 0; i < a.all.size(); i++) {
            Addons.LocalFile x = a.all.get(i), y = b.all.get(i);
            if (!x.docId.equals(y.docId) || !x.kind.equals(y.kind) || !x.system.equals(y.system)
                    || !Objects.equals(x.docUri, y.docUri) || !x.name.equals(y.name) || x.size != y.size)
                return false;
        }
        return true;
    }
}
