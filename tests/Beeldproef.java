package nl.duodeck;

import android.os.*;
import java.io.*;
import java.util.*;

/**
 * A picture of every kind of page on every screen, so that two builds can be laid side by side pixel by
 * pixel. With "vers" each page is also drawn once more without anything that was kept from before: that must
 * give the same picture. Only means something with animations off. The pictures are taken by
 * tests/foto.sh and compared with tests/beeldverschil.py, see TESTS.md.
 */
final class Beeldproef {
    private final Checks t;
    private final Main m;
    private final String map;
    private final boolean vers;
    private int nr;
    final List<String> anders = new ArrayList<>();
    Beeldproef(Checks t, Main m, String map, boolean vers) {
        this.t = t;
        this.m = m;
        this.map = map;
        this.vers = vers;
    }
    private String sh(String opdracht) throws IOException {
        ParcelFileDescriptor p = t.getUiAutomation().executeShellCommand(opdracht);
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new ParcelFileDescriptor.AutoCloseInputStream(p)))) {
            StringBuilder uit = new StringBuilder();
            for (String r; (r = in.readLine()) != null;)
                uit.append(r).append('\n');
            return uit.toString().trim();
        }
    }
    private boolean rust() {
        if (m.pending > 0 || m.shiftPending || m.browser.here() && m.browser.loading)
            return false;
        for (Long l : Media.requests.values())
            if (l == Long.MAX_VALUE)
                return false;
        return true;
    }
    /** Waits until lists, covers and scenery are in, and takes the picture. */
    private void foto(String naam) throws Exception {
        long eind = SystemClock.uptimeMillis() + 9000;
        int goed = 0;
        while (goed < 5 && SystemClock.uptimeMillis() < eind) {
            boolean[] r = {false};
            t.runOnMainSync(() -> r[0] = rust());
            goed = r[0] ? goed + 1 : 0;
            SystemClock.sleep(110);
        }
        String id = String.format(Locale.ROOT, "%02d-%s", ++nr, naam);
        sh("sh /data/local/tmp/foto.sh " + map + " " + id);
        if (!vers)
            return;
        t.runOnMainSync(() -> { zonder(true); alles(); });
        SystemClock.sleep(350);
        String uit = sh("sh /data/local/tmp/foto.sh " + map + "/vers " + id + " " + map);
        if (!uit.isEmpty())
            anders.add(id + " " + uit);
        t.runOnMainSync(() -> { zonder(false); alles(); });
    }
    private static void zonder(boolean aan) {
        try {
            Class.forName("nl.duodeck.Laag").getDeclaredField("uit").setBoolean(null, aan);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
    private void alles() {
        for (android.view.View v : new android.view.View[] {m.primary, m.second, m.current == null ? null : m.current.getWindow().getDecorView()})
            if (v != null)
                opnieuw(v);
    }
    private static void opnieuw(android.view.View v) {
        v.invalidate();
        if (v instanceof android.view.ViewGroup)
            for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++)
                opnieuw(((android.view.ViewGroup) v).getChildAt(i));
    }
    private void doe(Runnable r) {
        t.runOnMainSync(r);
        t.waitForIdleSync();
        SystemClock.sleep(120);
    }
    private void toets(int... codes) {
        for (int c : codes)
            doe(() -> t.press(m, c));
    }
    private void dicht() {
        for (int i = 0; i < 6; i++) {
            boolean[] open = {false};
            t.runOnMainSync(() -> {
                open[0] = m.current != null;
                if (open[0])
                    m.current.dismiss();
            });
            t.waitForIdleSync();
            SystemClock.sleep(150);
            if (!open[0])
                return;
        }
    }
    void loop() throws Exception {
        for (int thema = 0; thema < 2; thema++) {
            String k = thema == 0 ? "licht" : "donker";
            int kies = thema;
            doe(() -> {
                m.prefs.edit().putInt("theme", kies).commit();
                m.applyTheme();
                m.setListView(false);
                m.changeFilter("Alles");
                m.pick(0, true);
            });
            foto(k + "-plank");
            doe(() -> m.pick(Math.min(m.rows.size() - 1, m.shelf().cols + 1), true));
            foto(k + "-tweede-rij");
            toets(20, 20);
            foto(k + "-onderbalk");
            toets(19, 19);
            doe(() -> m.pick(Math.min(m.rows.size() - 1, m.shelf().per() * 2 + 1), true));
            foto(k + "-derde-blad");
            doe(() -> m.pick(m.rows.size() - 1, true));
            foto(k + "-laatste-blad");
            toets(103);
            foto(k + "-ander-systeem");
            doe(() -> m.changeFilter("★"));
            foto(k + "-favorieten");
            doe(() -> {
                m.changeFilter("Alles");
                m.setListView(true);
                m.pick(1, true);
            });
            foto(k + "-lijst");
            toets(20, 20, 20, 20, 20, 20, 20);
            foto(k + "-lijst-verder");
            doe(() -> {
                m.setListView(false);
                m.pick(0, true);
                m.open();
            });
            foto(k + "-spel");
            toets(20, 20);
            foto(k + "-spel-verder");
            doe(() -> GameInfo.open(m, m.store));
            foto(k + "-info");
            toets(22);
            foto(k + "-info-verder");
            dicht();
            doe(m::settings);
            foto(k + "-instellingen");
            toets(20, 20, 20, 20);
            foto(k + "-instellingen-verder");
            doe(m::sourcesSettings);
            foto(k + "-bronnen");
            dicht();
            doe(() -> Inktdoos.open(m, () -> {}));
            foto(k + "-inkt");
            toets(22, 22, 22);
            foto(k + "-inkt-verder");
            dicht();
            doe(() -> Library.open(m));
            foto(k + "-bibliotheek");
            toets(20, 20);
            foto(k + "-bibliotheek-verder");
            dicht();
            doe(() -> Downloads.open(m));
            foto(k + "-downloads");
            dicht();
            doe(() -> m.confirm("Vraag", "Een vraag met een antwoord", "Goed", () -> {}));
            foto(k + "-vraag");
            dicht();
            LoadingOverlay.Handle[] h = {null};
            doe(() -> h[0] = LoadingOverlay.show(m, "Bron controleren…", "BlueRoms wordt bekeken"));
            foto(k + "-laden");
            doe(() -> h[0].dismiss());
            doe(() -> m.pick(2, true));
            foto(k + "-terug");
        }
        doe(() -> {
            m.prefs.edit().putInt("theme", 2).commit();
            m.applyTheme();
            m.pick(0, true);
        });
    }
}
