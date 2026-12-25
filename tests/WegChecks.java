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
                    for (int n = 0; n < 48; n++, ms += Spelblad.Baan.STAP * 3) {
                        boolean kijk = n % 24 == 5 || n == 47;
                        if (kijk)
                            b.eraseColor(0);
                        long voor = Spelblad.plek;
                        v.teken(k, ms);
                        boolean groot = w >= 62 * d && h >= 24 * d;
                        // the first picture only takes the time
                        if (groot && loopt(soort[i]) && n > 0)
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
                    if (loopt(soort[i]))
                        goed[1] &= Spelblad.rent && Spelblad.level.zaad == 77 + maat[0] && Spelblad.plek > begin;
                    else if (soort[i] != Spelblad.RUST)
                        goed[2] &= !Spelblad.rent && Spelblad.level.vlak(Spelblad.plek, 0);
                    if (soort[i] == Spelblad.KLAAR)
                        goed[3] &= Spelblad.level.vlak(Spelblad.plek, Weg.FINISH) && Spelblad.plek + Weg.FINISH == Spelblad.vlag && Spelblad.waar > .5f;
                }
                b.recycle();
            }
        });
        t.ok(goed[0], "the road stays inside its part of the page " + waar[0]);
        t.ok(goed[1], "he keeps running as long as the download runs");
        t.ok(goed[2], "paused, waiting, done or fallen he is on level road");
        t.ok(goed[3], "a finished download ends at the flag");
        t.ok(goed[4], "he never stands still during a download, however slowly the megabytes come");
        t.ok(goed[5], "the flag stays out of the picture until everything is in");
        t.runOnMainSync(this::halverwege);
    }
    private static boolean loopt(int soort) {
        return soort == Spelblad.LOOPT;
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
        s.fase = deel < 0 ? "Bestand opzoeken" : "Downloaden";
        s.kop = "Download gelukt!";
        s.cijfers = deel < 0 ? "" : "638 MB / 2,58 GB  ·  5,4 MB/s";
        s.rest = deel < 0 ? "" : "nog 6 min";
        return s;
    }
}
