package nl.duodeck;

import android.content.Context;
import android.graphics.*;
import java.util.*;

/** The road on the waiting pages: Dop stays on it, jumps the hole, and nothing is drawn outside its own part. */
final class WegChecks {
    private final Checks t;
    WegChecks(Checks t) {
        this.t = t;
    }
    void unit(Context c) {
        int laagst = 99, hoogst = 0, hoogsteVoet = 0, sprong = 0, gaten = 0;
        boolean draagt = true, stil = true, plaats = true, herhaald = false;
        Set<Integer> soorten = new HashSet<>(), werelden = new HashSet<>();
        Set<String> rijen = new HashSet<>();
        for (int z = 0; z < 60; z++) {
            Weg.Level lv = new Weg.Level(Weg.zaad("level " + z)), zelfde = new Weg.Level(Weg.zaad("level " + z));
            werelden.add(lv.wereld(1));
            StringBuilder rij = new StringBuilder().append(lv.wereld(1));
            for (int b = -2; b < 24; b++) {
                int soort = lv.soort(b);
                soorten.add(soort);
                rij.append(' ').append(soort);
                stil &= soort == zelfde.soort(b) && lv.wereld(b) == zelfde.wereld(b);
                herhaald |= b > 1 && soort != 0 && (soort == lv.soort(b - 1) || b % 4 == 3 && soort == lv.soort(b - 2));
                for (int p : Weg.PLEKKEN[soort])
                    for (int x = b * Weg.BLOK + p - 9; x <= b * Weg.BLOK + p + 9; x++) plaats &= lv.hoogte(x) == lv.hoogte(b * Weg.BLOK + p);
                for (int w = b * Weg.BLOK; w < (b + 1) * Weg.BLOK; w++) {
                    int h = lv.hoogte(w), v = lv.voet(w);
                    if (h == Weg.GAT) {
                        gaten++;
                        draagt &= lv.springt(w) && v > 2;
                    } else {
                        laagst = Math.min(laagst, h);
                        hoogst = Math.max(hoogst, h);
                        draagt &= v >= h && (lv.springt(w) || v <= Math.max(h, lv.hoogte(w + 4)));
                    }
                    hoogsteVoet = Math.max(hoogsteVoet, v);
                    sprong = Math.max(sprong, Math.abs(lv.voet(w + 2) - v));
                    draagt &= !lv.vlak(w, 0) || !lv.springt(w) && h != Weg.GAT;
                }
            }
            rijen.add(rij.toString());
        }
        t.ok(draagt && gaten > 0, "Dop walks on the road, jumps where there is none, and never stops above a hole");
        t.ok(plaats, "everything along the road stands on a flat part of it");
        t.ok(laagst == 0 && hoogst == 16 && hoogsteVoet <= 24 && sprong <= 5, "the road goes on without a leap, " + laagst + " " + hoogst + " " + hoogsteVoet + " " + sprong);
        t.ok(stil && rijen.size() == 60 && !herhaald, "every level has an order of its own, and the same level is always the same");
        t.ok(soorten.size() == Weg.SOORTEN && werelden.size() == Weg.WERELDEN, "all kinds of road and all worlds are used " + soorten + " " + werelden);
        Weg.Level ver = new Weg.Level(5);
        t.ok(ver.hoogte(-1) == 0 && ver.soort(0) == 0 && ver.soort(4_000_000_000L) == 0 && ver.rust(Weg.START) && ver.rust(480 + Weg.START) && !ver.rust(Weg.BLOK + Weg.START),
                "a level starts flat and has a resting place every fourth piece, however long you wait");
        wissel();
        boolean[] goed = {true, true, true};
        t.runOnMainSync(() -> {
            Papier.laad(c);
            // width and height of the part the run gets, as on the pages that show it
            for (int[] maat : new int[][] {{350, 194}, {620, 230}, {300, 120}, {130, 110}, {900, 200}, {64, 30}}) {
                int rand = 40;
                Bitmap b = Bitmap.createBitmap(maat[0] * 2 + rand * 2, maat[1] * 2 + rand * 2, Bitmap.Config.ARGB_8888);
                Canvas k = new Canvas(b);
                k.scale(2, 2);
                int[] p = new int[b.getWidth() * b.getHeight()];
                for (int beeld = 7; beeld < 700; beeld += 17) {
                    b.eraseColor(0);
                    Weg.teken(k, new RectF(rand / 2f, rand / 2f, rand / 2f + maat[0], rand / 2f + maat[1]), beeld);
                    b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
                    int wit = 0;
                    for (int i = 0; i < p.length; i++) {
                        int x = i % b.getWidth(), y = i / b.getWidth();
                        if (p[i] != 0 && (x < rand || y < rand || x >= b.getWidth() - rand || y >= b.getHeight() - rand))
                            goed[0] = false;
                        // the first row is only for clouds and stars, the cap of Dop never touches it
                        if (y == rand && p[i] == 0xff10142a)
                            goed[1] = false;
                        if (p[i] != 0)
                            wit++;
                    }
                    goed[2] &= wit > 60;
                }
                b.recycle();
            }
        });
        t.ok(goed[0], "the run stays inside its own part, whatever the size");
        t.ok(goed[1] && goed[2], "Dop fits under the edge, also on top of a jump");
        baan(c);
    }
    /** The same road on a page of a game, where it tells how far a download is. */
    private void baan(Context c) {
        float vorig = -1;
        boolean stijgt = true, vast = true;
        for (int i = 0; i <= 100; i++) {
            float x = Spelblad.Baan.doel(stand(Spelblad.LOOPT, i / 100f), 15, 200, 240, false);
            stijgt &= x > vorig && x >= 15 && x <= 200;
            vorig = x;
            vast &= Spelblad.Baan.doel(stand(Spelblad.LOOPT, i / 100f), 15, 200, 240, true) == 52;
        }
        t.ok(stijgt && vorig == 200, "without animations his place on the page is how far the download is");
        t.ok(vast, "with animations the road moves and he stays in his column");
        boolean[] goed = {true, true, true, true, true, true};
        String[] waar = {""};
        StringBuilder onvlak = new StringBuilder(), stilstand = new StringBuilder();
        t.runOnMainSync(() -> {
            float d = c.getResources().getDisplayMetrics().density;
            long ms = 1_000_000_000L;
            // width, height, and the room for a button of the page
            for (int[] maat : new int[][] {{600, 185, 0, 0}, {600, 145, 0, 0}, {585, 181, 135, 56}, {500, 112, 0, 0}, {450, 80, 0, 0}, {330, 128, 0, 0}, {200, 60, 0, 0}, {40, 20, 0, 0}}) {
                int w = Math.round(maat[0] * d), h = Math.round(maat[1] * d), rand = 30;
                Bitmap b = Bitmap.createBitmap(w + rand * 2, h + rand * 2, Bitmap.Config.ARGB_8888);
                Canvas k = new Canvas(b);
                k.translate(rand, rand);
                int[] p = new int[b.getWidth() * b.getHeight()];
                Spelblad.Baan v = new Spelblad.Baan(c, null);
                v.vrij = maat[2] * d;
                v.laag = maat[3] * d;
                v.layout(0, 0, w, h);
                float[] deel = {0, -1, 0, .3f, .5f, .8f, .8f, .8f, .95f, 0, 0};
                int[] soort = {Spelblad.RUST, Spelblad.LOOPT, Spelblad.LOOPT, Spelblad.LOOPT, Spelblad.LOOPT, Spelblad.LOOPT, Spelblad.PAUZE, Spelblad.WACHT,
                        Spelblad.LOOPT, Spelblad.KLAAR, Spelblad.FOUT};
                for (int i = 0; i < soort.length; i++) {
                    Spelblad.Stand s = stand(soort[i], deel[i]);
                    if (soort[i] == Spelblad.LOOPT)
                        s.level = 77 + maat[0];
                    v.bind(s);
                    long begin = Spelblad.plek;
                    boolean rent = loopt(s);
                    // Returning from the finish to the left column can require more than
                    // 144 steps at three cells per step on a very wide, low-density road.
                    int frames = 48;
                    if (i > 0 && soort[i - 1] == Spelblad.KLAAR && soort[i] == Spelblad.FOUT) {
                        float px = Papier.px(k);
                        float u = h >= Weg.KRAP * px ? px : LoadingOverlay.cel(k, w, h, 62, Weg.KRAP);
                        frames += (int) Math.ceil(w / u / 9f);
                    }
                    for (int n = 0; n < frames; n++, ms += Spelblad.Baan.STAP * 3) {
                        boolean kijk = n % 24 == 5 || n == 47 || n == frames - 1;
                        if (kijk)
                            b.eraseColor(0);
                        long voor = Spelblad.plek;
                        v.teken(k, ms);
                        boolean groot = w >= 62 * d && h >= 24 * d;
                        // the first picture only takes the time
                        if (groot && rent && n > 0)
                            goed[4] &= Spelblad.plek == voor + 3 * Weg.VAART;
                        // the flag is not in the picture until he sprints to it
                        if (groot && soort[i] == Spelblad.KLAAR && n == 0)
                            goed[5] &= Spelblad.vlag - Spelblad.plek > (1 - Spelblad.waar) * w / Papier.px(k) - 40 && Spelblad.level.finish == Weg.Level.stuk(Spelblad.vlag);
                        else if (groot && soort[i] != Spelblad.KLAAR)
                            goed[5] &= Spelblad.vlag == Weg.GEEN;
                        if (!kijk)
                            continue;
                        b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
                        for (int q = 0; q < p.length; q++) {
                            int x = q % b.getWidth(), y = q / b.getWidth();
                            if (p[q] != 0 && (x < rand || y < rand || x >= b.getWidth() - rand || y >= b.getHeight() - rand)) {
                                goed[0] = false;
                                waar[0] = maat[0] + "x" + maat[1] + " " + soort[i] + " " + deel[i];
                                break;
                            }
                        }
                    }
                    if (w < 62 * d || h < 24 * d)
                        continue;
                    if (rent) {
                        boolean actief = Spelblad.rent && Spelblad.level.zaad == 77 + maat[0] && Spelblad.plek > begin;
                        if (!actief && stilstand.length() == 0)
                            stilstand.append(" size=").append(w).append("x").append(h).append(" d=").append(d)
                                    .append(" px=").append(Papier.px(k)).append(" animation=").append(Motion.enabled())
                                    .append(" run=").append(Spelblad.rent).append(" seed=").append(Spelblad.level.zaad)
                                    .append(" before=").append(begin).append(" after=").append(Spelblad.plek).append(" state=").append(i);
                        goed[1] &= actief;
                    } else if (Spelblad.rent || !Spelblad.level.vlak(Spelblad.plek, 0)) {
                        goed[2] = false;
                        onvlak.append(' ').append(maat[0]).append('x').append(maat[1]).append(" state=").append(soort[i])
                                .append(" road=").append(Spelblad.plek).append(" running=").append(Spelblad.rent);
                    }
                    if (soort[i] == Spelblad.KLAAR)
                        goed[3] &= Spelblad.level.vlak(Spelblad.plek, Weg.FINISH) && Spelblad.plek + Weg.FINISH == Spelblad.vlag && Spelblad.waar > .5f;
                }
                b.recycle();
            }
        });
        t.ok(goed[0], "the road stays inside its part of the page " + waar[0]);
        t.ok(goed[1], "he keeps running as long as the download runs" + stilstand);
        t.ok(goed[2], "waiting, getting ready, paused, done or fallen he is on level road" + onvlak);
        t.ok(goed[3], "a finished download ends at the flag");
        t.ok(goed[4], "he never stands still during a download, however slowly the megabytes come");
        t.ok(goed[5], "the flag stays out of the picture until everything is in");
        t.runOnMainSync(this::halverwege);
        daden();
        t.runOnMainSync(() -> {
            wacht(c);
            warmt(c);
            werk(c);
            handen(c);
            stilstaand(c);
        });
    }
    private static boolean loopt(Spelblad.Stand s) {
        Spelblad.Daad d = Spelblad.Baan.daad(s);
        return d == Spelblad.Daad.LOOP || d == Spelblad.Daad.ZOEK || d == Spelblad.Daad.PAK || d == Spelblad.Daad.BEWAAR;
    }

    // ---- What he does for every status ----
    private void daden() {
        int[] soort = {Spelblad.RUST, Spelblad.KIES, Spelblad.DICHT, Spelblad.RIJ, Spelblad.WACHT, Spelblad.PAUZE, Spelblad.FOUT, Spelblad.KLAAR};
        Spelblad.Daad[] daad = {Spelblad.Daad.AFWACHTEN, Spelblad.Daad.AFWACHTEN, Spelblad.Daad.AFWACHTEN, Spelblad.Daad.ZIT, Spelblad.Daad.ZIT,
                Spelblad.Daad.SLAAP, Spelblad.Daad.VAL, Spelblad.Daad.KLAAR};
        String mis = "";
        for (int i = 0; i < soort.length; i++)
            if (Spelblad.Baan.daad(stand(soort[i], 0)) != daad[i])
                mis += " " + soort[i];
        String[][] fasen = {{"WARM", "Voorbereiden…", "TorBox voorbereiden", "Magnet ophalen…", "ROMSFUN aftellen (12 s)…", "Downloadlink ophalen…",
                                    "Direct mislukt · TorBox als laatste keuze…", "Snelste directe download zoeken…", "NZB ophalen…", "In de cloud"},
                {"LOOP", "Downloaden"}, {"ZOEK", "ZIP controleren", "7Z controleren"}, {"PAK", "Uitpakken"}, {"BEWAAR", "Opslaan", "ZIP bewaren", "7Z bewaren"},
                {"AFWACHTEN", "Kies één spel"}};
        for (String[] rij : fasen)
            for (int i = 1; i < rij.length; i++)
                if (!Spelblad.Baan.daad(met(rij[i])).name().equals(rij[0]))
                    mis += " " + rij[i];
        t.ok(mis.isEmpty(), "every status and every step of a download has its own act" + mis);
    }
    private static Spelblad.Stand met(String fase) {
        Spelblad.Stand s = stand(Spelblad.LOOPT, .4f);
        s.fase = fase;
        return s;
    }
    /** A page that is driven picture by picture, without a screen. */
    private static final class Proef {
        final Spelblad.Baan v;
        final Canvas k;
        long ms = 2_000_000_000L / Spelblad.Baan.STAP * Spelblad.Baan.STAP;
        Proef(Context c) {
            Papier.laad(c);
            float d = c.getResources().getDisplayMetrics().density;
            int w = Math.round(600 * d), h = Math.round(185 * d);
            v = new Spelblad.Baan(c, null);
            v.layout(0, 0, w, h);
            k = new Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888));
        }
        void zet(Spelblad.Stand s, String spel) {
            s.spel = spel;
            v.bind(s);
        }
        void beeld() {
            v.teken(k, ms);
            ms += Spelblad.Baan.STAP;
        }
        void beelden(int n) {
            for (int i = 0; i < n; i++) beeld();
        }
    }
    /** Nothing moves before he is asked to. */
    private void wacht(Context c) {
        Proef p = new Proef(c);
        boolean stil = true;
        for (int soort : new int[] {Spelblad.RUST, Spelblad.KIES, Spelblad.DICHT, Spelblad.RIJ}) {
            p.zet(stand(soort, 0), "wacht " + soort);
            for (int n = 0; n < 700; n++) {
                p.beeld();
                stil &= Spelblad.plek == Weg.START && !Spelblad.rent && Spelblad.vooruit == Spelblad.Baan.RUSTPUNT;
            }
        }
        t.ok(stil, "before the download he waits at the start, and the land does not move");
    }
    /** Getting ready is the level being drawn. */
    private void warmt(Context c) {
        Proef p = new Proef(c);
        p.zet(stand(Spelblad.RUST, 0), "warm");
        p.beelden(5);
        p.zet(met("Voorbereiden…"), "warm");
        boolean goed = true;
        float eerder = Spelblad.vooruit;
        for (int n = 0; n < 100; n++) {
            p.beeld();
            goed &= Spelblad.plek == Weg.START && !Spelblad.rent && Spelblad.vooruit >= eerder && Spelblad.vooruit - eerder <= 1;
            eerder = Spelblad.vooruit;
        }
        t.ok(goed && eerder >= Weg.VOOR, "while it gets ready he stays put and the pencil draws ahead, " + eerder);

        p.zet(stand(Spelblad.RUST, 0), "lang gelezen");
        p.beelden(5);
        p.ms += 400 * Spelblad.Baan.STAP;
        p.zet(met("Voorbereiden…"), "lang gelezen");
        p.beeld();
        float eerste = Spelblad.vooruit;
        p.beelden(60);
        t.ok(eerste <= Spelblad.Baan.RUSTPUNT + 3 && Spelblad.vooruit >= Weg.VOOR,
                "after a long read the pencil still starts where it lay, " + eerste);

        p.zet(stand(Spelblad.RUST, 0), "andere versie");
        p.beelden(5);
        Spelblad.Stand terug = stand(Spelblad.KLAAR, 1);
        terug.binnen = false;
        p.zet(terug, "andere versie");
        boolean stil = true;
        for (int n = 0; n < 60; n++) {
            p.beeld();
            stil &= !Spelblad.rent;
        }
        t.ok(stil, "a game that was there already is no reason for a party");
    }
    /** Downloading, checking, unpacking and saving flow into each other without a leap. */
    private void werk(Context c) {
        Proef p = new Proef(c);
        p.zet(stand(Spelblad.RUST, 0), "werk");
        p.beelden(5);
        boolean vloeit = true;
        float kol = 600 * c.getResources().getDisplayMetrics().density / Papier.px(p.k);
        for (String fase : new String[] {"Downloaden", "ZIP controleren", "Uitpakken", "Opslaan", "Downloaden", "Voorbereiden…", "Downloaden"}) {
            p.zet(met(fase), "werk");
            // a mirror that fails is over at once
            for (int n = 0, tot = fase.startsWith("Voor") ? 5 : 30; n < tot; n++) {
                long plek = Spelblad.plek;
                float waar = Spelblad.waar;
                p.beeld();
                vloeit &= Spelblad.rent && Spelblad.plek - plek == Weg.VAART && Math.abs(Spelblad.waar - waar) * kol <= 4;
            }
        }
        t.ok(vloeit, "one step of the download flows into the next, and he runs on");
        long[] snel = {5_000_000, 7_000_000, 5_000_000, 3_000_000, 5_000_000, 9_000_000, 0};
        int[] stap = {2, 3, 3, 2, 2, 3, 2};
        boolean tempo = true;
        for (int i = 0; i < snel.length; i++) {
            Spelblad.Stand s = met("Downloaden");
            s.snel = snel[i];
            p.zet(s, "werk");
            for (int n = 0; n < 6; n++) {
                long plek = Spelblad.plek;
                p.beeld();
                tempo &= Spelblad.plek - plek == stap[i];
            }
        }
        t.ok(tempo, "a fast line makes him take longer steps, without flickering in between");
        p.zet(met("Voorbereiden…"), "werk");
        p.beelden(400);
        long plek = Spelblad.plek;
        p.beelden(20);
        t.ok(!Spelblad.rent && Spelblad.plek == plek && Spelblad.level.vlak(plek, 0), "when it keeps getting ready he stops on level road");
        p.zet(met("Downloaden"), "werk");
        p.beelden(60);
        p.zet(stand(Spelblad.RUST, 0), "werk");
        p.beelden(400);
        plek = Spelblad.plek;
        p.beelden(100);
        t.ok(!Spelblad.rent && Spelblad.plek == plek && Spelblad.level.vlak(plek, 0) && Spelblad.vooruit == Spelblad.Baan.RUSTPUNT,
                "a cancelled download lets him run on to level road, and there he waits");
    }
    /** What he carries comes, changes and goes. */
    private void handen(Context c) {
        Proef p = new Proef(c);
        p.zet(met("Downloaden"), "handen");
        p.beelden(20);
        t.ok(Spelblad.houdt == 0, "downloading his hands are empty");
        p.zet(met("ZIP controleren"), "handen");
        p.beeld();
        boolean klein = Spelblad.houdt == Weg.LOEP && Spelblad.uitgeklapt < 1;
        p.beelden(20);
        t.ok(klein && Spelblad.houdt == Weg.LOEP && Spelblad.uitgeklapt == 1, "checking he unfolds a glass");
        p.zet(met("Uitpakken"), "handen");
        p.beeld();
        boolean dicht = Spelblad.houdt == Weg.LOEP && Spelblad.uitgeklapt < 1;
        p.beelden(3);
        boolean boven = Spelblad.houdt == Weg.DOOS && Spelblad.val > 8;
        p.beelden(20);
        t.ok(dicht && boven && Spelblad.houdt == Weg.DOOS && Spelblad.val == 0 && Spelblad.uitgeklapt == 1, "the glass folds away and a box drops onto his hands");
        p.zet(met("7Z bewaren"), "handen");
        p.beeld();
        dicht = Spelblad.houdt == Weg.DOOS && Spelblad.uitgeklapt < 1;
        p.beelden(3);
        boolean open = Spelblad.houdt == Weg.MAP && Spelblad.uitgeklapt < 1;
        p.beelden(20);
        t.ok(dicht && open && Spelblad.houdt == Weg.MAP && Spelblad.uitgeklapt == 1, "the box folds down and a folder folds up");
        p.zet(stand(Spelblad.KLAAR, 1), "handen");
        p.beeld();
        dicht = Spelblad.houdt == Weg.MAP && Spelblad.uitgeklapt < 1;
        p.beelden(6);
        boolean leeg = Spelblad.houdt == 0;
        p.beelden(200);
        t.ok(dicht && leeg && Spelblad.houdt == 0 && Spelblad.vast == 0, "at the finish it folds away and nothing is left");
        p.zet(stand(Spelblad.RUST, 0), "handen");
        p.beeld();
        t.ok(Spelblad.plek == Weg.START && !Spelblad.rent && Spelblad.vlag == Weg.GEEN, "when the game is removed again he is back at a start, without running");
        p.zet(met("Uitpakken"), "halfweg uitpakken");
        p.beeld();
        t.ok(Spelblad.houdt == Weg.DOOS && Spelblad.val == 0 && Spelblad.uitgeklapt == 1 && Spelblad.rent,
                "a page that opens halfway unpacking has the box at once");
    }
    /** Animations off: one picture for every act. */
    private void stilstaand(Context c) {
        Proef p = new Proef(c);
        p.v.stil = true;
        boolean goed = true;
        String[] fasen = {"Voorbereiden…", "Downloaden", "ZIP controleren", "Uitpakken", "Opslaan"};
        int[] vast = {0, 0, Weg.LOEP, Weg.DOOS, Weg.MAP};
        float eerder = 0;
        for (int i = 0; i < fasen.length; i++) {
            Spelblad.Stand s = met(fasen[i]);
            s.deel = i * .2f;
            p.zet(s, "stilstaand");
            p.beeld();
            goed &= Spelblad.houdt == vast[i] && (vast[i] == 0 || Spelblad.uitgeklapt == 1 && Spelblad.val == 0) && !Spelblad.rent && Spelblad.plek == Weg.START
                    && (i == 0 || Spelblad.waar > eerder);
            eerder = i == 0 ? 0 : Spelblad.waar;
        }
        t.ok(goed, "without animations every act is a still picture, at the place of the progress");
    }
    /** Another download makes another level, but only of what nobody has seen yet. */
    private void wissel() {
        Weg.Level lv = new Weg.Level(3);
        StringBuilder voor = new StringBuilder(), na = new StringBuilder(), ander = new StringBuilder(), fris = new StringBuilder();
        for (int b = 0; b < 9; b++) voor.append(lv.soort(b)).append(lv.wereld(b)).append(' ');
        lv.verder(4, 300, 1000);
        for (int b = 0; b < 9; b++) na.append(lv.soort(b)).append(lv.wereld(b)).append(' ');
        lv.verder(5, 400, 1100);
        boolean wacht = lv.zaad == 4;
        lv.verder(5, 9 * Weg.BLOK, 9 * Weg.BLOK + 400);
        for (int b = 9; b < 40; b++) {
            ander.append(lv.soort(b)).append(' ');
            fris.append(new Weg.Level(5).soort(b)).append(' ');
        }
        t.ok(voor.toString().equals(na.toString()) && wacht && lv.zaad == 5 && ander.substring(20).equals(fris.substring(20)),
                "a new download changes only the road past the picture, one level at a time");
        long vlag = lv.plant(7777);
        t.ok(vlag > 7777 && vlag - 7777 < 2 * Weg.BLOK && lv.vlak(vlag - Weg.FINISH, Weg.FINISH) && (vlag - Weg.FINISH) % Weg.VAART == 0,
                "the flag stands on level road just past the picture");
    }
    /** A page that opens during a download shows the level it was in, and not its start. */
    private void halverwege() {
        Spelblad.Baan v = new Spelblad.Baan(t.getTargetContext(), null);
        Spelblad.Stand s = stand(Spelblad.LOOPT, .5f);
        s.level = 99;
        s.spel = "halverwege";
        v.bind(s);
        long eerst = Spelblad.plek;
        s.spel = "ander spel";
        v.bind(s);
        s.spel = "halverwege";
        v.bind(s);
        t.ok(eerst > 10 * Weg.BLOK && Spelblad.plek == eerst && Spelblad.level.zaad == 99 && eerst % Weg.VAART == 0,
                "a page that opens halfway a download carries on in the same level");
    }
    private static Spelblad.Stand stand(int soort, float deel) {
        Spelblad.Stand s = new Spelblad.Stand();
        s.spel = "wegproef";
        s.soort = soort;
        s.deel = deel;
        s.binnen = soort == Spelblad.KLAAR;
        s.fase = deel < 0 ? "Bestand opzoeken" : "Downloaden";
        s.kop = "Download gelukt!";
        s.cijfers = deel < 0 ? "" : "638 MB / 2,58 GB  ·  5,4 MB/s";
        s.rest = deel < 0 ? "" : "nog 6 min";
        return s;
    }
}
