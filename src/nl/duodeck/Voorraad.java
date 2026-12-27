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
    /** The folders that the list speaks of, in words; null while no whole round stands here, and then nothing goes to disk. */
    private String mappen;
    /** The cards that were not there in that round. */
    private Set<String> afwezig = new HashSet<>();
    /** What stands on disk; the same objects as long as nothing changed. */
    private List<OwnedRoms.Entry> geschreven;
    private Addons.ScanResult geschrevenAddons;
    private String geschrevenMappen;
    private Set<String> geschrevenAfwezig = Collections.emptySet();
    private AtomicInteger opdracht = new AtomicInteger();
    /** The round along all folders that is under way, 0 for none, and who waits for its outcome. */
    private final AtomicInteger onderweg = new AtomicInteger();
    private final List<Runnable> wachters = new ArrayList<>();
    /** The last time that something in the folders, or the choice of folders, was changed here. */
    volatile int verandering;

    /** What one round along all folders found; spellen is null when it broke off. */
    static final class Ronde {
        final int nr;
        final String mappen;
        final List<OwnedRoms.Entry> spellen;
        final Addons.ScanResult addons;
        /** The receipts of the shop whose files stand there; null when nobody looked. */
        final Set<String> bonnen;
        /** The cards that were not there: what is on them is not gone. */
        final Set<String> afwezig;
        Ronde(int nr, String mappen, List<OwnedRoms.Entry> spellen, Addons.ScanResult addons, Set<String> bonnen, Set<String> afwezig) {
            this.nr = nr;
            this.mappen = mappen;
            this.spellen = spellen;
            this.addons = addons;
            this.bonnen = bonnen;
            this.afwezig = afwezig;
        }
    }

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

    /** After a start: what the last round found stands there at once. Call this before the first round begins. */
    void haalOp() {
        Context app = m.getApplicationContext();
        int nr = begin();
        m.async(() -> {
            Ronde bewaard = VoorraadBoek.lees(app, Transfer.prefs(app), nr);
            if (bewaard == null)
                return;
            // the names and covers of the rows
            Library.loadMetaCache(app);
            m.ui.post(() -> {
                if (Main.live != m || alles > nr)
                    return;
                boolean zuiver = addons <= nr;
                for (int g : gezien.values())
                    if (g >= nr)
                        zuiver = false;
                Set<String> eerderWeg = afwezig;
                over(bewaard);
                if (zuiver) {
                    staatEr();
                } else {
                    afwezig.addAll(eerderWeg);
                    geschreven = null;
                    bewaar();
                }
                m.bezitVeranderd();
            });
        });
    }
    /** Reads all folders; not on the thread of the screen. */
    Ronde lees(Context app, SharedPreferences sp) {
        int nr = begin();
        onderweg.accumulateAndGet(nr, Math::max);
        String zo = VoorraadBoek.mappen(sp);
        try (Mappen ronde = new Mappen(app)) {
            List<OwnedRoms.Entry> spellen = OwnedRoms.scanAll(ronde, sp, null);
            Addons.ScanResult erbij = Addons.scanAll(ronde, sp);
            Set<String> bonnen = Transfer.local(app, ronde);
            return new Ronde(nr, zo, ronde.gebroken() ? null : spellen, erbij, bonnen, ronde.afwezig());
        } catch (RuntimeException | OutOfMemoryError e) {
            // who waits for this round must hear that it is over
            return new Ronde(nr, zo, null, null, null, new HashSet<>());
        }
    }
    /** Takes over a whole round. */
    void neemRonde(Ronde r) {
        if (r.spellen != null && Main.live == m) {
            over(r);
            bewaar();
        }
        if (onderweg.compareAndSet(r.nr, 0)) {
            List<Runnable> nu = new ArrayList<>(wachters);
            wachters.clear();
            for (Runnable w : nu)
                w.run();
        }
    }
    private void over(Ronde r) {
        if (r.bonnen != null)
            zetLokaal(r.bonnen, r.nr);
        zetAddons(r.addons, r.nr);
        zet(r.spellen, null, r.nr);
        if (r.nr == alles) {
            mappen = r.mappen;
            afwezig = r.afwezig;
        }
    }
    /**
     * Is a round along all folders under way, then klaar runs when its outcome stands here; two at once only wait for
     * each other. A round that began before the last change may have missed it, and is no good for that.
     */
    boolean meelopen(Runnable klaar) {
        return onderweg.get() > verandering && wachters.add(klaar);
    }
    /** Something in the folders, or the choice of folders, was changed here. */
    int veranderd() {
        return verandering = begin();
    }
    /** Puts the list on disk when it is another one than stands there. */
    private void bewaar() {
        // A newly remounted empty volume can change only the hidden part of the index.
        if (mappen == null || lijst() == geschreven && m.ownedAddons == geschrevenAddons
                && mappen.equals(geschrevenMappen) && afwezig.equals(geschrevenAfwezig))
            return;
        staatEr();
        List<OwnedRoms.Entry> spellen = geschreven;
        Addons.ScanResult erbij = geschrevenAddons;
        String zo = geschrevenMappen;
        Set<String> weg = geschrevenAfwezig;
        Context app = m.getApplicationContext();
        AtomicInteger reeks = opdracht;
        int nr = reeks.incrementAndGet();
        Main.catalogIO.execute(() -> {
            if (nr != reeks.get())
                return;
            try {
                VoorraadBoek.schrijf(app, zo, spellen, erbij.all, weg);
            } catch (Exception vol) {
                // Let the next complete scan retry the index even if the collection did not change.
                m.ui.post(() -> {
                    if (Main.live == m && reeks == opdracht && nr == reeks.get())
                        geschreven = null;
                });
            }
        });
    }
    private void staatEr() {
        // Only coalesce consecutive saves with the same set of mounted volumes. The first
        // save after a card disappears merges with the last *complete* one on this serial queue.
        if (!afwezig.equals(geschrevenAfwezig)) {
            opdracht = new AtomicInteger();
            geschrevenAfwezig = new HashSet<>(afwezig);
        }
        geschreven = lijst();
        geschrevenAddons = m.ownedAddons;
        geschrevenMappen = mappen;
    }

    /** A download put a file down: that console is looked at right away; the round along all folders takes longer. */
    void erbij(String key, String system, boolean spel) {
        if (!key.isEmpty())
            m.local.add(key);
        lokaal = veranderd();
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
            List<OwnedRoms.Entry> gevonden;
            Set<String> weg;
            boolean gebroken;
            try (Mappen mappen = new Mappen(app)) {
                gevonden = OwnedRoms.scanAll(mappen, Transfer.prefs(app), alleen);
                weg = mappen.afwezig();
                gebroken = mappen.gebroken();
            }
            if (gebroken)
                return;
            m.ui.post(() -> {
                // a card that was taken out since the last round
                if (afwezig.addAll(weg))
                    geschreven = null;
                if (Main.live == m && zet(gevonden, alleen, nr)) {
                    bewaar();
                    m.bezitVeranderd();
                } else if (Main.live == m && m.libraryMgr != null)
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
        gezien.put(rom.system, veranderd());
        bewaar();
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
        addons = veranderd();
        bewaar();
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
