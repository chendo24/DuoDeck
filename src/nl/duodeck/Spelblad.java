package nl.duodeck;

import static nl.duodeck.Scene.*;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.*;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import nl.duodeck.Catalog.Game;

/**
 * The parts of a game page: the road that is drawn as far as the download has come, the big button, the yellow
 * notes and the paper buttons. The lower screen of a dual device, a handheld with one screen and a
 * phone all use these same parts; only the arrangement differs.
 */
final class Spelblad {
    static final int RUST = 0, LOOPT = 1, KLAAR = 2, PAUZE = 3, WACHT = 4, RIJ = 5, FOUT = 6, KIES = 7, DICHT = 8;
    private static final int DONKER = 0xff10142a;

    // ---- What is going on with this game, once, for every form of the page ----
    static final class Stand {
        int soort = DICHT;
        /** 0..1, or -1 while the end is not known. */
        float deel;
        String spel = "", kop = "", regel = "", maat = "", prent = "download", fase = "", cijfers = "", rest = "";
        /** What went wrong, in full; it gets a note of its own. */
        String fout = "";
        /** Which level Dop runs: every download has its own; 0 = whatever he is in. */
        long level;
        /** Bytes a second of what is coming in; 0 = not known. */
        long snel;
        /** The download came in while this page stood open. */
        boolean binnen;
        boolean loopt() {
            return soort == LOOPT;
        }
    }
    private static final Pattern IN_WACHTRIJ = Pattern.compile("\\s*·\\s*in wachtrij zetten$"),
            MAAT_SPATIE = Pattern.compile("(?<=\\d) (?=(?:kB|MB|GB|TB)\\b)"), AF = Pattern.compile(".*[%….]"),
            DELEN = Pattern.compile("  ·  "), STAART = Pattern.compile("[ ·]+$"), KOP = Pattern.compile("^[ ·]+");
    static Stand stand(Main m) {
        Stand s = new Stand();
        Store st = m.store;
        Game g = m.currentGame;
        if (st == null || g == null)
            return s;
        s.spel = st.base.key();
        String knop = st.button();
        s.kop = knop;
        s.regel = netjes(st.downloadSubtitle());
        s.maat = Main.maat(g.bytes);
        BackgroundRunner.Active bg = BackgroundRunner.active;
        Transfer.Task t = Transfer.current;
        if (st.assigned()) {
            s.soort = LOOPT;
            s.deel = -1;
            s.kop = "Bekijk of stop download";
            if (bg != null && st.matches(bg.entry)) {
                s.level = Weg.zaad(bg.entry.id);
                boolean cijfers = "Downloaden".equals(bg.phase) || "Uitpakken".equals(bg.phase) || "Opslaan".equals(bg.phase);
                voortgang(s, bg.phase, bg.indeterminate() ? -1 : bg.progress, bg.doneBytes, bg.totalBytes, cijfers ? bg.currentSpeed() : 0);
                String naam = !bg.fileName.isEmpty() ? bg.fileName : bg.entry.title;
                s.regel = naam.isEmpty() ? s.regel : naam + "  ·  " + s.regel;
            } else if (t != null) {
                s.level = Weg.zaad(t.file.name + System.identityHashCode(t));
                boolean snel = "Downloaden".equals(t.phase) || "Uitpakken".equals(t.phase);
                voortgang(s, t.phase, t.progress, t.doneBytes, t.totalBytes, snel ? t.speedBytesPerSec : 0);
                s.regel = t.file.name;
            } else if (m.job != null && m.job.retry) {
                s.soort = FOUT;
                s.kop = knop;
                s.prent = "refresh";
                s.fout = m.job.status;
                s.regel = "";
            } else
                s.fase = netjes(knop);
            return s;
        }
        DownloadQueue.Entry qe = null;
        for (DownloadQueue.Entry e : DownloadQueue.all(m))
            if (st.matches(e)) {
                qe = e;
                break;
            }
        if (qe != null) {
            boolean wifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
            boolean net = BackgroundRunner.waitsForInternet(m);
            s.soort = qe.paused ? PAUZE : wifi || net ? WACHT : RIJ;
            s.prent = qe.paused ? "pause" : wifi || net ? "wifi" : "list";
            // the heading already says that it waits or stands still
            int punt = s.regel.indexOf(" · ");
            if (s.soort != WACHT && punt > 0)
                s.regel = s.regel.substring(punt + 3, punt + 4).toUpperCase(Locale.ROOT) + s.regel.substring(punt + 4);
            if (net && !qe.paused)
                s.regel = BackgroundRunner.WAITS_FOR_INTERNET;
            long bewaard = DirectDownloader.savedPartialBytes(DownloadQueue.partialFile(m, qe.id));
            if (qe.expectedBytes > 0 && bewaard > 0)
                s.deel = Math.min(1, bewaard / (float) qe.expectedBytes);
            return s;
        }
        if (st.saved()) {
            if (!st.gelukt && st.haaltAndere()) {
                s.soort = RUST;
                s.regel = "Komt naast " + netjes(st.fileLine());
                if (!st.issue.isEmpty()) {
                    // that other release did not come in; the page is the only one that tells
                    s.soort = FOUT;
                    s.prent = "refresh";
                    s.fout = st.issue;
                }
                return s;
            }
            s.soort = KLAAR;
            s.binnen = st.gelukt;
            s.deel = 1;
            s.prent = "check";
            if (st.gelukt)
                s.regel = Store.IN_BIEB + "  ·  " + s.regel;
            return s;
        }
        switch (knop) {
            case "Probeer opnieuw":
                s.soort = FOUT;
                s.prent = "refresh";
                s.fout = st.issue;
                break;
            case "Download":
            case "Inloggen & Download":
            case "In wachtrij zetten":
                s.soort = RUST;
                // the heading of the button already says so
                s.regel = IN_WACHTRIJ.matcher(s.regel).replaceFirst("");
                break;
            case "Platform verborgen":
            case "Alleen info":
                s.prent = "Alleen info".equals(knop) ? "info" : "lock";
                s.regel = st.missed.size() > 2 && st.message().startsWith("Niet bereikbaar")
                        ? "Niet bereikbaar  ·  " + st.missed.size() + " bronnen" : netjes(st.message());
                s.maat = "";
                if (st.platformBlocked()) {
                    s.fout = m.platformReason(st.base.system);
                    s.regel = "Open Zichtbare platformen";
                }
                break;
            case "Andere bestanden":
                s.soort = KIES;
                s.prent = "search";
                s.regel = netjes(st.message());
                s.maat = "";
                break;
            case "Downloads & bronnen":
                s.soort = KIES;
                s.prent = "boeken";
                s.regel = netjes(st.message());
                s.maat = "";
                break;
            default:
                boolean bezig = knop.endsWith("…");
                s.soort = bezig ? DICHT : KIES;
                s.prent = bezig || knop.startsWith("Zoek") ? "search" : knop.startsWith("Bronnen") ? "refresh" : "list";
                s.regel = netjes(st.message());
                s.maat = "";
        }
        return s;
    }
    private static String netjes(String tekst) {
        return MAAT_SPATIE.matcher(tekst.replace("\n", "  ·  ").replace("   ·   ", "  ·  ")).replaceAll("\u00a0").trim();
    }
    private static void voortgang(Stand s, String fase, int procent, long klaar, long totaal, long snel) {
        s.fase = fase;
        s.snel = snel;
        s.deel = procent < 0 ? -1 : Math.min(100, procent) / 100f;
        if (procent < 0)
            return;
        List<String> stuk = new ArrayList<>();
        if (totaal >= 100_000L && klaar > 0)
            stuk.add(Main.maat(klaar) + " / " + Main.maat(totaal));
        String v = Transfer.Task.formatSpeed(snel);
        if (!v.isEmpty())
            stuk.add(v);
        s.cijfers = String.join("  ·  ", stuk);
        if (snel > 0 && totaal > klaar && klaar > 0) {
            long sec = Math.max(1, (totaal - klaar) / snel);
            s.rest = sec < 60 ? "nog " + sec + " sec" : sec < 3600 ? "nog " + (sec + 30) / 60 + " min"
                                                                   : "nog " + sec / 3600 + " u " + sec % 3600 / 60 + " min";
        }
    }
    /** Only measures, and only on the thread that draws the pages. */
    private static final TextPaint meet = new TextPaint(1);
    static float breed(String tekst, float maat, Typeface letter) {
        TextPaint t = Scene.tekent() ? meet : new TextPaint(1);
        t.setTypeface(letter);
        t.setTextSize(maat);
        return t.measureText(tekst);
    }

    // ---- The road ----
    /** Shared between every road of one game, so a rebuilt page never makes Dop start again. */
    private static String loper = "";
    /** What Dop is doing for the status of the game. */
    enum Daad { AFWACHTEN, ZIT, WARM, LOOP, ZOEK, PAK, BEWAAR, KLAAR, SLAAP, VAL }
    /** What he does now, and since which picture. */
    private static Daad nuDaad;
    private static long daadSinds;
    /** What he has with him, what he is still putting away, and since which picture. */
    static int vast, weg;
    private static long wissel;
    /** What is in his hands in the last picture: which, how far unfolded, and how many cells it still has to drop. */
    static int houdt, val;
    static float uitgeklapt;
    /** Cells the pencil is ahead of him; below 0 = not put down yet. */
    static float vooruit = -1;
    /** A fast line makes him take longer steps. */
    static boolean vlug;
    /** Another status may send him to another column; a page of another size just puts him there. */
    private static boolean verhuis;
    /** Where Dop is on the page, as a part of its width; below 0 = not put down yet. */
    static float waar = -1;
    /** Where he is on the road, how many pictures he has run, and since which picture he runs or stands. */
    static long plek = Weg.START, gelopen, vorige, staat;
    /** The level he is in, and where its flag stands. */
    static Weg.Level level = new Weg.Level(1);
    static long vlag = Weg.GEEN;
    static boolean rent;
    private static int vorigeSoort = -1;
    /** When he was asked to jump, and when he reached the finish just now. */
    private static long sprong, feest;

    /** Dop jumps the moment a download is asked for. */
    static void spring() {
        sprong = SystemClock.uptimeMillis();
    }

    /**
     * Dop and the pencil that draws his road. He waits at the start until something is asked of him. Every download is
     * a level of its own: while it is being got ready he warms up and the pencil draws ahead, then he runs through it
     * for as long as it takes, checking, unpacking and saving on the way. Only when everything is in does the flag come
     * into the picture, and he sprints to it. The land slides by underneath in whole paper pixels, one picture every
     * STAP. Without animations his place on the page tells how far the download is.
     */
    static final class Baan extends View {
        static final int STAP = Dop.STAP;
        /** Cells he sprints with every picture, and steps in a level: that far along he is when a page opens halfway. */
        private static final int SPRINT = 6, LANG = 2400;
        /** Cells the pencil waits ahead of him before there is anything to do. */
        static final int RUSTPUNT = 15;
        /** Pictures he still runs on when the download falls back to getting ready: often it is over at once. */
        private static final int GEDULD = 10;
        /** Pictures it takes to put something away; a box drops in DALEN, the rest unfolds in UITKLAP. */
        private static final int WEGDOEN = 3, UITKLAP = 4;
        private static final int[] DALEN = {16, 9, 3, 0, 0};
        /** From so many bytes a second he stretches his legs, and below so many he stops doing that. */
        private static final long VLUG_VANAF = 6_000_000L, VLUG_TOT = 4_000_000L;
        /** Cells he needs on his left, and on his right for the pencil. */
        private static final int LINKS = 15, RECHTS = Weg.VOOR + 8;
        private static final int[] HUP = {5, 9, 11, 11, 9, 5};
        final Main m;
        final float d;
        /** Tells that the box itself can be turned; vrij = room at the upper left for a button of the page. */
        boolean hint;
        /** Little room: only how far and how long; the amounts stand in the button. */
        boolean kort;
        float vrij, laag;
        /** Asked after the box has turned, so the page with the box draws again. */
        Runnable mee = () -> {};
        /** What a tap does while a download runs. */
        Runnable open = () -> {};
        Stand s = new Stand();
        private final int slop;
        private float x0, y0;
        private long tik;
        /** The words of the hint and their width. */
        private String hintTekst = "", hintVan = "";
        private float hintBreed, hintMaat;
        /** How far down the words of the progress came the last time; the clouds stay below them. */
        private float onder;
        /** Shows the still picture, as with animations off. */
        boolean stil;
        /** How many cells the pencil may be ahead: a good part of the level when the words are high enough. */
        private int ruimte = Weg.VOOR;

        Baan(Context c, Main m) {
            super(c);
            this.m = m;
            d = c.getResources().getDisplayMetrics().density;
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
            setFocusable(false);
            setSoundEffectsEnabled(false);
            setDefaultFocusHighlightEnabled(false);
        }
        void bind(Stand nieuw) {
            if (!nieuw.spel.equals(loper)) {
                loper = nieuw.spel;
                waar = -1;
                level = new Weg.Level(nieuw.level != 0 ? nieuw.level : System.nanoTime());
                plek = Weg.START + (nieuw.loopt() && nieuw.deel > 0 ? Math.round(nieuw.deel * LANG) * (long) Weg.VAART : 0);
                vlag = Weg.GEEN;
                gelopen = staat = 0;
                rent = false;
                vorigeSoort = -1;
                sprong = feest = 0;
                nuDaad = null;
                vast = weg = houdt = val = 0;
                vooruit = -1;
                vlug = verhuis = false;
            }
            if (nieuw.soort != vorigeSoort) {
                // the game is gone again: he is back at the start of a level, instead of running there
                if (vorigeSoort == KLAAR && dichtbij(nieuw.soort)) {
                    plek = Weg.START;
                    vlag = Weg.GEEN;
                    waar = vooruit = -1;
                    rent = false;
                    nuDaad = null;
                }
                // only a download that came in on this page is a party
                feest = nieuw.soort == KLAAR && nieuw.binnen && vorigeSoort >= 0 ? -1 : 0;
                vorigeSoort = nieuw.soort;
            }
            s = nieuw;
            setContentDescription(T.ui(s.loopt() ? (s.deel < 0 ? "" : Math.round(s.deel * 100) + " procent, ") + s.fase
                            + (s.cijfers.isEmpty() ? "" : ", " + s.cijfers) + (s.rest.isEmpty() ? "" : ", " + s.rest)
                    : s.soort == KLAAR ? s.kop : "Dop de viltstift"));
            invalidate();
        }
        /** What he does for this status; the phase of a running download says which part of the work it is. */
        static Daad daad(Stand s) {
            switch (s.soort) {
                case LOOPT:
                    break;
                case KLAAR:
                    return Daad.KLAAR;
                case PAUZE:
                    return Daad.SLAAP;
                case FOUT:
                    return Daad.VAL;
                case RIJ:
                case WACHT:
                    return Daad.ZIT;
                default:
                    return Daad.AFWACHTEN;
            }
            String f = s.fase;
            if (f.startsWith("Downloaden"))
                return Daad.LOOP;
            if (f.toLowerCase(Locale.ROOT).contains("controleren"))
                return Daad.ZOEK;
            if (f.startsWith("Uitpakken"))
                return Daad.PAK;
            if (f.startsWith("Opslaan") || f.endsWith("bewaren"))
                return Daad.BEWAAR;
            // it is the user who has to do something now
            return f.startsWith("Kies ") ? Daad.AFWACHTEN : Daad.WARM;
        }
        private static boolean rennend(Daad d) {
            return d == Daad.LOOP || d == Daad.ZOEK || d == Daad.PAK || d == Daad.BEWAAR;
        }
        private static int hoortBij(Daad d) {
            return d == Daad.ZOEK ? Weg.LOEP : d == Daad.PAK ? Weg.DOOS : d == Daad.BEWAAR ? Weg.MAP : 0;
        }
        /** Before the start the pencil stays close beside him. */
        private static boolean dichtbij(int soort) {
            return soort == RUST || soort == KIES || soort == DICHT || soort == RIJ;
        }
        /** Takes something else in his hands: what he had folds away first. */
        private static void neem(int wil, long nu) {
            if (wil == vast)
                return;
            if (weg != 0 && nu - wissel < WEGDOEN) {
                // back to what he was still putting away: he simply keeps it
                if (wil == weg) {
                    weg = 0;
                    wissel = nu - 100;
                }
            } else {
                weg = vast;
                wissel = nu;
            }
            vast = wil;
        }
        /** The column where he wants to be; leef = the road moves, so it need not tell how far he is. */
        static float doel(Stand s, int links, int rechts, int kol, boolean leef) {
            if (s.soort == KLAAR)
                return Math.max(links, kol - Weg.FINISH - 17);
            boolean weet = !leef && (s.soort == LOOPT || s.soort == PAUZE || s.soort == WACHT) && s.deel >= 0;
            return links + (rechts - links) * (weet ? Math.min(1, s.deel) : .2f);
        }
        /** Brings the run and the pencil up to this picture. */
        private void loop(long nu, float doel, int kol) {
            int n = (int) Math.max(0, Math.min(3, nu - vorige));
            int pen = dichtbij(s.soort) ? RUSTPUNT : ruimte;
            if (rent)
                vooruit += Math.max(-Weg.VAART * n, Math.min(Weg.VAART * n, pen - vooruit));
            else if (dichtbij(s.soort))
                // back to him, rubbing out
                vooruit += Math.max(-3 * n, Math.min(n, pen - vooruit));
            else if (nuDaad == Daad.WARM)
                vooruit += Math.max(-n, Math.min(n, pen - vooruit));
            for (long bij = nu - n + 1; bij <= nu; bij++) {
                float ver = doel - waar * kol;
                if (s.soort == KLAAR) {
                    // the last stretch: he is at the flag when the picture has come to a stop
                    long rest = vlag - Weg.FINISH - plek, stap = Math.min(rest, SPRINT);
                    if (rest <= 0) {
                        waar = doel / kol;
                        if (rent) {
                            rent = false;
                            staat = bij;
                            if (feest < 0)
                                feest = nu * STAP;
                        }
                        break;
                    }
                    rent = true;
                    waar += ver * stap / rest / kol;
                    plek += stap;
                    gelopen++;
                    continue;
                }
                boolean door = rennend(nuDaad) || nuDaad == Daad.WARM && rent && bij - daadSinds < GEDULD;
                if (!rent && (door || verhuis && Math.abs(ver) >= 1))
                    rent = true;
                if (!rent)
                    break;
                // to a bed he goes twice as fast
                int stap = door ? vlug ? Weg.VAART + 1 : Weg.VAART
                        : s.soort == PAUZE || s.soort == WACHT || s.soort == FOUT ? Weg.VAART * 2 : Weg.VAART;
                plek += stap;
                gelopen++;
                float mag = Math.max(.6f, Math.abs(ver) * .06f);
                ver -= ver > 0 ? Math.min(ver, Math.min(mag, stap)) : Math.max(ver, -Math.min(mag, 3));
                waar = (doel - ver) / kol;
                // he does not stop with his hands still full
                if (!door && Math.abs(ver) < 1 && level.vlak(plek, 0) && (weg == 0 || bij - wissel >= WEGDOEN)) {
                    rent = false;
                    staat = bij;
                }
            }
            if (!rent && n > 0)
                verhuis = false;
            vorige = nu;
        }
        /** Makes the level fit what is going on. What is in the picture never changes; what comes after it may. */
        private void baken(int held, int kol) {
            long links = plek - held, rechts = links + kol;
            if (s.soort != KLAAR)
                vlag = Weg.GEEN;
            else if (vlag == Weg.GEEN && feest < 0)
                vlag = level.plant(rechts);
            else if (vlag == Weg.GEEN) {
                // it was finished before this page opened
                plek = Weg.START;
                vlag = plek + Weg.FINISH;
            }
            if (s.level != 0)
                level.verder(s.level, links, rechts);
        }
        @Override
        protected void onDraw(Canvas c) {
            teken(c, SystemClock.uptimeMillis());
        }
        /** Draws the page at this moment; every call goes on from the one before. */
        void teken(Canvas c, long ms) {
            float w = getWidth(), h = getHeight(), px = Papier.px(c);
            float u = h >= Weg.KRAP * px && w >= 62 * px ? px : LoadingOverlay.cel(c, w, h, 62, Weg.KRAP);
            int kol = (int) (w / u), rijen = (int) (h / u);
            // The compact lane has its own pixel scale. Test its room, including the jump.
            if (kol < 62 || rijen < Weg.KRAP)
                return;
            long nu = ms / STAP;
            boolean leef = Motion.enabled() && !stil, loopt = s.loopt();
            float l = Papier.stipX((w - kol * u) / 2), grond = Papier.stipY(h - Math.max(6, Math.min(10, rijen - Weg.KRAP + 6)) * u);
            // under a button of the page there is no room for his head
            int links = vrij > 0 && grond - laag < (Weg.KRAP - 6) * u ? Math.min(kol / 2, (int) Math.ceil(vrij / u) + LINKS) : LINKS;
            int rechts = Math.max(links, kol - RECHTS);
            float doel = doel(s, links, rechts, kol, leef);
            Daad daad = daad(s);
            // nobody has been looking: whatever he does, he is already at it
            boolean vers = waar < 0 || !leef || nu - vorige > 20 || nu < vorige;
            if (daad != nuDaad) {
                verhuis = nuDaad != null;
                nuDaad = daad;
                daadSinds = nu;
            }
            if (waar < 0 || !leef) {
                waar = doel / kol;
                vorige = nu;
                staat = nu - 100;
                rent = leef && rennend(daad);
                // nobody saw him run to it
                feest = Math.max(0, feest);
            } else if (!rent && !verhuis)
                waar = doel / kol;
            if (vers) {
                vast = hoortBij(daad);
                weg = 0;
                wissel = nu - 100;
            } else
                neem(daad == Daad.WARM && rent && nu - daadSinds < GEDULD ? vast : hoortBij(daad), nu);
            vlug = daad == Daad.LOOP && (vlug ? s.snel >= VLUG_TOT : s.snel > VLUG_VANAF);
            float hy = Math.max(12 * d, Math.min(24 * d, (grond - (Weg.KRAP - 6) * u) / 2));
            boolean uitleg = hint && !loopt && rijen >= Weg.KRAP + 6 && s.soort != PAUZE && s.soort != WACHT;
            ruimte = !leef || lucht(uitleg, hy, grond, u) < 42 ? Weg.VOOR : Math.max(Weg.VOOR, Math.round(kol * .42f));
            // a page that had gone to sleep while he waited was looked at all the time: the pencil goes on from where it lay
            boolean wakker = daadSinds == nu && (daad == Daad.WARM || rennend(daad));
            if (vooruit < 0 || !leef || vers && !wakker)
                vooruit = dichtbij(s.soort) ? RUSTPUNT : ruimte;
            baken(Math.round(waar * kol), kol);
            if (leef)
                loop(nu, doel, kol);
            else {
                plek = Weg.START;
                vlag = s.soort == KLAAR ? plek + Weg.FINISH : Weg.GEEN;
                rent = false;
                staat = nu - 100;
            }
            int held = Math.round(waar * kol), sinds = (int) Math.min(100, nu - staat);
            boolean klaar = s.soort == KLAAR && !rent, juicht = klaar && feest > 0 && ms - feest < 5000 && leef;
            // the pencil is ahead of him, and at the finish it draws the rest in one go
            int punt = held + Math.round(vooruit) + (klaar ? sinds * 9 : 0);
            boolean weetje = uitleg && !juicht && !(s.soort == KLAAR && feest != 0 && rent);
            int lucht = lucht(weetje, hy, grond, u);
            int kleur = s.soort == KLAAR ? Papier.GOED : s.soort == PAUZE || s.soort == WACHT ? Papier.GOUD : loopt && s.deel >= 0 ? Papier.accent : 0;

            // what is in his hands at this picture, and how far it is unfolded
            long al = nu - wissel;
            houdt = weg != 0 && al < WEGDOEN ? weg : vast;
            val = 0;
            long erbij = weg != 0 ? al - WEGDOEN : al;
            uitgeklapt = 1;
            if (weg != 0 && al < WEGDOEN)
                uitgeklapt = 1 - (al + 1) / (float) (WEGDOEN + 1);
            else if (houdt == Weg.DOOS && erbij < DALEN.length) {
                val = DALEN[(int) Math.max(0, erbij)];
                // a little give when it lands
                uitgeklapt = erbij == 3 ? .8f : erbij == 4 ? 1.1f : 1;
            } else if (houdt != 0 && erbij < UITKLAP)
                uitgeklapt = Weg.klap((erbij + 1) / (float) UITKLAP);
            boolean kistje = houdt == Weg.DOOS || houdt == Weg.MAP;

            // standing still, the pencil still has to get where it belongs: drawing ahead, or rubbing out on its way back
            int penDoel = dichtbij(s.soort) ? RUSTPUNT : daad == Daad.WARM ? ruimte : Math.round(vooruit);
            boolean tekent = leef && !rent && vooruit != penDoel;
            c.save();
            c.clipRect(l, 0, l + kol * u, h);
            Weg.land(c, level, l, grond, u, kol, lucht, plek, held, punt, gelopen, rent && !kistje, tekent ? nu : rent ? gelopen : -1,
                    tekent && vooruit > penDoel, kleur, vlag);
            long paal = Weg.START - 13 - (plek - held);
            if (s.soort != KLAAR && paal > -8 && paal < kol + 8)
                Weg.paal(c, l + paal * u, grond - level.hoogte(Weg.START - 13) * u, u);

            // Dop
            float x = l + held * u, voet = grond - level.voet(plek) * u;
            int hup = leef && sprong > 0 ? (int) Math.min(99, (ms - sprong) / STAP) : 99;
            if (rent || !leef && rennend(daad)) {
                int hoger = hup < HUP.length ? HUP[hup] : 0, stap = vlug ? Weg.VAART + 1 : Weg.VAART;
                int gang = Weg.gang(level, plek, stap, hoger);
                float y = Weg.voeten(level, grond, u, plek, hoger);
                // what flies out of the box stays behind him
                if (leef && kistje && weg != houdt && erbij >= DALEN.length)
                    Weg.strooi(c, houdt == Weg.DOOS, x + 3 * u, y - 35 * u, u, nu, erbij - DALEN.length, grond - lucht * u);
                Weg.loper(c, level, x, grond, u, plek, gelopen, hoger, stap, houdt);
                if (houdt != 0)
                    Weg.last(c, houdt, uitgeklapt, val, x, y, u, gang, gelopen);
                if (vlug)
                    strepen(c, x, y, u);
            } else if (hup <= HUP.length) {
                dop(c, hup < HUP.length ? Dop.LUCHT : Dop.LAND, 0, x, voet - (hup < HUP.length ? HUP[hup] : 0) * u, u);
                Motion.straks(this, Dop.straks(STAP));
            } else if (daad == Daad.VAL)
                dop(c, Dop.VAL, 0, x, voet, u);
            else if (daad == Daad.SLAAP) {
                dop(c, Dop.SLAAP, leef ? sinds + (int) (nu % 40) : 0, x, voet, u);
                if (leef)
                    Motion.sier(this, Dop.straks(STAP));
            } else if (daad == Daad.ZIT) {
                dop(c, Dop.ZIT, leef ? (int) ((nu - daadSinds) % 32000) : 0, x, voet, u);
                if (leef)
                    Motion.sier(this, Dop.straks(STAP));
            } else if (daad == Daad.WARM) {
                // without animations: stretched out
                dop(c, Dop.WARM, leef ? (int) ((nu - Math.max(staat, daadSinds)) % 36000) : 16, x, voet, u);
                if (leef)
                    Motion.straks(this, Dop.straks(STAP));
            } else
                Dop.leef(c, this, feest > 0 ? feest : (s.soort == KLAAR ? staat : Math.max(staat, daadSinds)) * STAP, juicht, x, voet, lucht * u, u,
                        false);
            if (juicht) {
                snippers(c, x, voet, px, ms - feest, u);
                Motion.straks(this, Dop.straks(STAP));
            }
            if (!rent && (s.soort == PAUZE || s.soort == WACHT))
                Papier.prent(c, s.soort == PAUZE ? "pause" : "wifi", x + 20 * u, voet - 27 * u, 16 * u);
            c.restore();
            if (loopt)
                cijfers(c, w, grond, x, u);
            else if (weetje)
                uitleg(c, w, hy, px);
            // on the move, about to be, or the pencil is at work
            if (leef && (rent || tekent || verhuis))
                Motion.straks(this, Dop.straks(STAP));
        }
        /** Lines in the wind behind him when the megabytes rush in. */
        private static void strepen(Canvas c, float x, float voet, float u) {
            Paint p = fill(Papier.inkt2);
            for (int i = 0; i < 3; i++) {
                float l = x - (19 - (gelopen + i) % 2 * 2) * u, y = voet - (5 + i * 6) * u;
                c.drawRect(l, y, l + (i == 1 ? 7 : 5) * u, y + u, p);
            }
        }
        /** Rows above the road that are free of words. */
        private int lucht(boolean weetje, float hy, float grond, float u) {
            float woorden = s.loopt() ? Math.min(Math.max(onder, 58 * d), grond - 30 * u) : weetje ? hy + 10 * d : 0;
            return (int) ((grond - woorden) / u);
        }
        private static void dop(Canvas c, String pose, int nr, float x, float voet, float u) {
            Dop.teken(c, true, pose, nr, x, voet, u, false, Papier.inkt, Papier.accent);
        }
        /** Square paper snippets that fall while he cheers. */
        private void snippers(Canvas c, float x, float y, float px, long duur, float u) {
            int[] kleur = {Papier.accent, Papier.GOUD, Papier.GOED, Papier.inkt2};
            for (int i = 0; i < 14; i++) {
                float t = (duur / 1500f + i * .173f) % 1f, sx = x + ((i * 37) % 100 / 50f - 1) * 32 * u, sy = y - 50 * u + t * 48 * u;
                if (sy < 0)
                    continue;
                sx = Math.round((sx + (float) Math.sin(t * 9 + i) * px * 2) / px) * px;
                sy = Math.round(sy / px) * px;
                c.drawRect(sx, sy, sx + px * (1 + i % 2), sy + px, fill(kleur[i % 4]));
            }
        }
        /** Progress in words, on the side with the most room: past the pencil, or behind Dop. */
        private void cijfers(Canvas c, float w, float ly, float kx, float u) {
            float voor = kx + Weg.VRIJ * u, na = kx - 20 * u;
            boolean rechts = w - 6 * d - voor > na - vrij;
            float l = rechts ? Math.max(vrij > 0 ? vrij : w * .46f, voor) : vrij > 0 ? vrij : 4 * d, max = (rechts ? w - 6 * d : na) - l;
            boolean onbekend = s.deel < 0;
            float hoog = Math.min(ly - 6 * d, 74 * d), groot = Math.min(36, hoog / d * .50f) * d, y = 5 * d + groot / 2;
            float x = l, fm = (onbekend ? 22 : 18) * d;
            if (!onbekend) {
                String p = Math.round(s.deel * 100) + "%";
                float b = breed(p, groot, display);
                text(c, p, x, y, groot, b + 4, Papier.inkt, display, false);
                x += b + 9 * d;
            }
            String phase = T.ui(s.fase);
            while (onbekend && fm > 15 * d && breed(phase, fm, black) > max) fm -= d;
            boolean past = breed(phase, fm, black) <= max - (x - l) + 2;
            String[] fase = past || !onbekend ? new String[] {phase} : breek(phase, fm, max);
            if (past || onbekend)
                text(c, fase[0], x, y + (onbekend ? 0 : groot * .06f), fm, max - (x - l), Papier.accentTekst, black, false);
            y += groot / 2 + 9 * d;
            List<String> deel = new ArrayList<>();
            if (onbekend)
                deel.add(fase.length < 2 ? T.ui("Even geduld…") : AF.matcher(fase[1]).matches() ? fase[1] : fase[1] + "…");
            else {
                if (!past && !s.fase.startsWith("Downl"))
                    deel.add(phase);
                if (!kort && !s.cijfers.isEmpty())
                    deel.addAll(Arrays.asList(DELEN.split(s.cijfers)));
                if (!s.rest.isEmpty())
                    deel.add(T.ui(s.rest));
            }
            // before him lies only the plan, behind him stand trees
            float rij = 18 * d, letter = 15.5f * d, bodem = ly - (rechts ? 20 : 34) * u;
            int ruim = Math.max(1, (int) Math.floor((bodem - y - rij * .3f) / rij) + 1);
            List<String> regels = regels(deel, letter, max);
            // too much: the time that is left is worth more than the amounts, which stand in Downloads as well
            while (deel.size() > 1 && (regels.size() > ruim || breed(deel.get(0), letter, bold) > max)) {
                deel.remove(0);
                regels = regels(deel, letter, max);
            }
            for (String regel : regels) {
                text(c, regel, l, y, letter, max, Papier.inkt, bold, false);
                y += rij;
            }
            onder = y - rij * .4f;
        }
        /** As many parts on a line as fit. */
        private static List<String> regels(List<String> deel, float letter, float max) {
            List<String> uit = new ArrayList<>();
            for (String s : deel) {
                String samen = uit.isEmpty() ? s : uit.get(uit.size() - 1) + "  ·  " + s;
                if (!uit.isEmpty() && breed(samen, letter, bold) <= max)
                    uit.set(uit.size() - 1, samen);
                else
                    uit.add(s);
            }
            return uit;
        }
        private void uitleg(Canvas c, float w, float y, float px) {
            String waar = !m.dual() ? "" : m.swapped ? "onder " : "boven ";
            String van = m.controls.pad ? "pad" + waar : waar;
            float maatT = 15.5f * d;
            if (!van.equals(hintVan) || maatT != hintMaat) {
                hintVan = van;
                hintMaat = maatT;
                hintTekst = m.controls.pad ? "Veeg " + waar + "over het doosje of duw de rechterstick opzij"
                        : "Veeg " + waar + "over het doosje en het draait mee";
                hintTekst = T.ui(hintTekst);
                hintBreed = breed(hintTekst, maatT, bold);
            }
            String t = hintTekst;
            float b = hintBreed, ic = 16 * px * (px * 16 < 15 * d ? 1.5f : px * 16 > 30 * d ? .5f : 1);
            float l = Math.max(vrij, (w - b - ic) / 2 - 4 * d);
            if (l + b + ic + 8 * d > w - 8 * d)
                return;
            icon(c, "box", l + ic / 2, y, ic, Papier.inkt2);
            text(c, t, l + ic + 8 * d, y, maatT, b + 4, Papier.inkt2, bold, false);
        }
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x0 = e.getX();
                    y0 = e.getY();
                    return true;
                case MotionEvent.ACTION_UP:
                    if (Math.hypot(e.getX() - x0, e.getY() - y0) < slop * 2)
                        performClick();
                    return true;
                default:
                    return true;
            }
        }
        @Override
        public boolean performClick() {
            super.performClick();
            if (s.loopt()) {
                open.run();
                return true;
            }
            long nu = SystemClock.uptimeMillis();
            if (nu - tik < 340) {
                m.toneel.keerOm();
                mee.run();
                tik = 0;
            } else {
                tik = nu;
                spring();
            }
            invalidate();
            return true;
        }
    }

    /** Leaves out the last parts of a line rather than breaking off in the middle of one. */
    static String inkorten(String s, float maat, float max) {
        for (int i = s.lastIndexOf(" · "); i > 0 && breed(s, maat, bold) > max; i = s.lastIndexOf(" · "))
            s = s.substring(0, i).trim();
        return s;
    }
    /** One line when it fits, else two; rather parted between two parts than in the middle of one. */
    static String[] breek(String s, float maat, float max) {
        int knip = -1;
        if (breed(s, maat, bold) <= max)
            return new String[] {s};
        for (int i = s.indexOf(' '); i > 0 && breed(s.substring(0, i), maat, bold) <= max; i = s.indexOf(' ', i + 1)) knip = i;
        if (knip < 1)
            return new String[] {s};
        int punt = s.lastIndexOf(" · ", knip);
        if (punt > 0 && breed(s.substring(punt + 3).trim(), maat, bold) <= max)
            knip = punt;
        return new String[] {STAART.matcher(s.substring(0, knip)).replaceAll(""), KOP.matcher(s.substring(knip)).replaceAll("")};
    }
    /** A picture that keeps an open heart open, also on dark paper. */
    static void beeld(Canvas c, String prent, float x, float y, float maat, int inkt, int bodem) {
        if ("heart".equals(prent))
            Papier.prent(c, prent, x, y, maat, inkt, inkt, bodem);
        else
            icon(c, prent, x, y, maat, inkt);
    }

    // ---- Buttons that really go down ----
    private static long geduwd;
    private static int geduwdVak = -1;
    /** Pushes a button from the outside: the A key has no finger. */
    static void duw(int vak) {
        geduwd = SystemClock.uptimeMillis();
        geduwdVak = vak;
        if (vak == 0)
            spring();
    }

    static class Knop extends View {
        private final RectF tekenvak = new RectF(), kader = new RectF();
        final float d;
        final int vak;
        String titel = "", regel = "", prent = "download", toets = "", maat = "";
        int vul = Papier.kaart, kleur = Papier.inkt;
        boolean hoofd, gekozen;
        private float druk;
        private long frame;
        /** The words as they were fitted last, and what they were fitted to. */
        private String pasTitel, pasRegel, pasKop, pasEen, pasTwee;
        private float pasRuim, pasHoog, pasGroot, pasKlein;
        private boolean pasHoofd, gebroken, onderregel;

        Knop(Context c, int vak) {
            super(c);
            this.vak = vak;
            d = c.getResources().getDisplayMetrics().density;
            setFocusable(false);
            setSoundEffectsEnabled(false);
            setDefaultFocusHighlightEnabled(false);
        }
        /** The one big action of this page. */
        void hoofd(Stand s, boolean kies, boolean toetsen, boolean metMaat) {
            hoofd = true;
            titel = T.ui(s.kop.replace("   ·   ", " · "));
            regel = T.ui(s.regel);
            prent = s.prent;
            maat = metMaat && !s.loopt() && s.soort != KLAAR ? s.maat : "";
            gekozen = kies;
            boolean warm = s.soort == RUST || s.soort == FOUT || s.soort == KIES;
            vul = warm ? Papier.accent : s.soort == KLAAR ? Papier.GOED : s.soort == PAUZE || s.soort == WACHT ? Papier.GOUD : Papier.kaart;
            kleur = warm ? Papier.opAccent : vul == Papier.kaart ? Papier.inkt : DONKER;
            toets = toetsen && kies ? "A" : "";
            setContentDescription(titel + (regel.isEmpty() ? "" : ". " + regel) + (maat.isEmpty() ? "" : ". " + maat));
            invalidate();
        }
        void tegel(String prent, String titel, String regel, String toets, boolean kies) {
            this.prent = prent;
            this.titel = T.ui(titel);
            this.regel = T.ui(regel);
            this.toets = toets;
            gekozen = kies;
            vul = Papier.kaart;
            kleur = Papier.inkt;
            setContentDescription(this.titel + ". " + this.regel);
            invalidate();
        }
        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            long nu = SystemClock.uptimeMillis();
            boolean leef = Motion.enabled(), kies = gekozen || isSelected();
            float doel = isPressed() || geduwdVak == vak && nu - geduwd < 120 ? 1 : 0;
            float stap = Math.min(40, nu - frame) / (doel > druk ? 45f : 110f);
            druk = !leef ? doel : druk < doel ? Math.min(doel, druk + stap) : Math.max(doel, druk - stap);
            frame = nu;
            float px = Papier.px(c), w = getWidth(), h = getHeight(), dik = hoofd ? h > 60 * d ? 4 : 3 : 2;
            boolean om = kies && vul == Papier.kaart;
            int bodem = om ? Papier.strook : vul, inkt = om ? Papier.strookTekst : kleur;
            int inkt2 = om ? mix(Papier.strookTekst, Papier.strook, .22f) : vul == Papier.kaart ? Papier.inkt2 : kleur;
            RectF in = tekenvak;
            in.set(0, 0, w, h);
            Papier.drukknop(c, in, 7 * d, bodem, dik, druk);
            if (kies) {
                RectF q = kader;
                q.set(in);
                if (om) {
                    q.inset(px / 2, px / 2);
                    Papier.rand(c, q, 6 * d, px, Papier.accent);
                } else {
                    q.inset(px * 1.5f, px * 1.5f);
                    Papier.kniplijn(c, q, inkt, leef ? nu / 110 % 6 / 6f : 0);
                    if (leef && isShown())
                        Motion.sier(this, 110);
                }
            }
            float vakje = 16 * Papier.korrel, ruimte = in.height(), ic = vakje * (ruimte >= vakje * 2f && w > 260 * d ? 1.5f : 1);
            if (ic > ruimte * .8f)
                ic = ruimte * .7f;
            float rand = hoofd ? 14 * d : 11 * d, x = in.left + rand + ic + (hoofd ? 14 : 10) * d, cy = in.centerY();
            beeld(c, prent, in.left + rand + ic / 2, cy, ic, inkt, bodem);
            float r = in.right - rand;
            if (!toets.isEmpty() && (kies || !hoofd)) {
                float th = Math.min(28 * d, ruimte * .5f);
                boolean licht = om || vul == Papier.kaart && Scene.night;
                Papier.toets(c, toets, r - Papier.toetsBreed(toets, th) / 2, cy, th, !licht);
                r -= Papier.toetsBreed(toets, th) + 9 * d;
            }
            if (!maat.isEmpty() && w > 300 * d) {
                float eh = 25 * d, b = Papier.etiketBreed(null, maat, eh);
                Papier.etiket(c, null, maat, r - b, cy, eh, Papier.kaart, Papier.inkt, b);
                r -= b + 10 * d;
            }
            if (r - x != pasRuim || ruimte != pasHoog || hoofd != pasHoofd || !titel.equals(pasTitel) || !regel.equals(pasRegel))
                pas(r - x, ruimte);
            float groot = pasGroot, klein = pasKlein;
            if (gebroken) {
                float top = cy - (groot + klein * 2 + 5 * d) / 2;
                text(c, pasKop, x, top + groot / 2, groot, r - x, inkt, black, false);
                top += groot + 3 * d + klein / 2;
                text(c, pasEen, x, top, klein, r - x, inkt2, bold, false);
                text(c, pasTwee, x, top + klein + 2 * d, klein, r - x, inkt2, bold, false);
                na(leef, doel, nu);
                return;
            }
            float som = groot + (onderregel ? klein + 3 * d : 0), y = cy - som / 2 + groot / 2;
            text(c, pasKop, x, y, groot, r - x, inkt, black, false);
            if (onderregel)
                text(c, pasEen, x, cy + som / 2 - klein / 2, klein, r - x, inkt2, bold, false);
            na(leef, doel, nu);
        }
        /** Sizes and breaks the words for this room: smaller is better than cut off. */
        private void pas(float ruim, float ruimte) {
            pasRuim = ruim;
            pasHoog = ruimte;
            pasHoofd = hoofd;
            pasTitel = titel;
            pasRegel = regel;
            float groot = (hoofd ? Math.max(20, Math.min(30, ruimte / d * .42f)) : Math.max(16, Math.min(19, ruimte / d * .30f))) * d;
            float klein = (hoofd ? 16 : 14.5f) * d;
            // where the whole name does not fit, the first thing to do says enough; the line below tells the rest
            String kop = hoofd && breed(titel, 16 * d, black) > ruim ? kort(titel) : titel;
            while (groot > (hoofd ? 14 : 13) * d && breed(kop, groot, black) > ruim)
                groot -= d / 2;
            pasKop = kop;
            float half = Math.min(klein, Math.max(13 * d, (ruimte - 36 * d) / 2));
            gebroken = false;
            if (hoofd && !regel.isEmpty() && 17 * d + half * 2 + 7 * d <= ruimte) {
                String[] breker = breek(regel, klein, ruim);
                if (breker.length > 1)
                    breker = breek(regel, half, ruim);
                if (breker.length > 1) {
                    // clear of the dashes along the edge
                    pasGroot = Math.min(groot, Math.max(17 * d, Math.min(24 * d, ruimte - half * 2 - 15 * d)));
                    pasKlein = half;
                    pasEen = breker[0];
                    pasTwee = inkorten(breker[1], half, ruim);
                    gebroken = true;
                    return;
                }
            }
            // a little smaller is better than cut off
            while (klein > (hoofd ? 13 : 12.5f) * d && breed(regel, klein, bold) > ruim) klein -= d / 2;
            pasGroot = groot;
            pasKlein = klein;
            onderregel = !regel.isEmpty() && groot + klein + 6 * d <= ruimte;
            pasEen = onderregel ? inkorten(regel, klein, ruim) : "";
        }
        private static String kort(String naam) {
            return naam.equals("Inloggen & Download") ? "Inloggen" : naam.equals("Bekijk of stop download") ? "Bekijk of stop" : naam;
        }
        private void na(boolean leef, float doel, long nu) {
            if (leef && (druk != doel || geduwdVak == vak && nu - geduwd < 160))
                postInvalidateOnAnimation();
        }
    }

    // ---- Yellow notes ----
    static final class Briefje extends View {
        private final TextPaint label = new TextPaint(1);
        final float d;
        final String prent, tekst;
        /** The words on more than one line; null when one line will do. */
        private android.text.StaticLayout blok;
        private float maat;
        Briefje(Context c, String prent, String tekst) {
            super(c);
            this.prent = prent;
            this.tekst = T.ui(tekst);
            d = c.getResources().getDisplayMetrics().density;
            setFocusable(false);
            setSoundEffectsEnabled(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(this.tekst);
        }
        private float ic(float h) {
            float ic = 16 * Papier.korrel;
            return ic > h * .9f ? h * .7f : ic;
        }
        @Override
        protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getSize(ws), h = Math.round(38 * d);
            int hMode = MeasureSpec.getMode(hs), maxH = hMode == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(hs);
            float max = w - Papier.korrel * 6 - ic(38 * d) - 19 * d;
            blok = null;
            maat = 15.5f * d;
            while (maat > 14 * d && breed(tekst, maat, bold) > max) maat -= d / 2;
            if (max > 60 * d && breed(tekst, maat, bold) > max) {
                maat = 15.5f * d;
                TextPaint t = label;
                t.setTypeface(bold);
                t.setTextSize(maat);
                t.setColor(DONKER);
                int maxLines = 12;
                blok = android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, (int) max).setIncludePad(false)
                               .setLineSpacing(2 * d, 1).setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
                if (blok.getLineCount() > 4) {
                    maat = 13.5f * d;
                    t.setTextSize(maat);
                    blok = android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, (int) max).setIncludePad(false)
                                   .setLineSpacing(2 * d, 1).setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
                }
                while (blok.getHeight() + Math.round(17 * d) > maxH && maat > 12f * d) {
                    maat -= .5f * d;
                    t.setTextSize(maat);
                    blok = android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, (int) max).setIncludePad(false)
                                   .setLineSpacing(2 * d, 1).setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
                }
                while (blok.getHeight() + Math.round(17 * d) > maxH && maxLines > 1) {
                    maxLines--;
                    blok = android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, (int) max).setIncludePad(false)
                                   .setLineSpacing(2 * d, 1).setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
                }
                h = Math.max(h, blok.getHeight() + Math.round(17 * d));
            }
            if (hMode == MeasureSpec.EXACTLY)
                h = maxH;
            else if (hMode == MeasureSpec.AT_MOST)
                h = Math.min(h, maxH);
            setMeasuredDimension(w, h);
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.px(c), vouw = px * 4, l = 0, t = 0, r = getWidth() - px * 2, o = getHeight() - px * 2;
            c.drawRect(px * 2, px * 2, r + px * 2, o + px * 2, fill(Papier.schaduw));
            c.drawRect(l, t, r - vouw, o, fill(DONKER));
            c.drawRect(r - vouw, t, r, o - vouw, fill(DONKER));
            c.drawRect(l + px, t + px, r - vouw - px, o - px, fill(Papier.GOUD));
            c.drawRect(r - vouw - px, t + px, r - px, o - vouw - px, fill(Papier.GOUD));
            // the folded corner
            c.drawRect(r - vouw - px, o - vouw - px, r - px, o - vouw, fill(DONKER));
            c.drawRect(r - vouw - px, o - vouw - px, r - vouw, o - px, fill(DONKER));
            for (int i = 1; i < 4; i++)
                c.drawRect(r - vouw, o - vouw, r - px * i, o - vouw + px * (4 - i), fill(mix(Papier.GOUD, DONKER, .25f)));
            float ic = ic(38 * d), cy = (t + o) / 2, x = l + 8 * d;
            icon(c, prent, x + ic / 2, cy, ic, DONKER);
            float eind = r - vouw - 4 * d;
            if (blok != null) {
                c.save();
                c.translate(x + ic + 7 * d, cy - blok.getHeight() / 2f);
                blok.draw(c);
                c.restore();
                return;
            }
            text(c, tekst, x + ic + 7 * d, cy, maat, eind - (x + ic + 7 * d), DONKER, bold, false);
        }
    }
    /**
     * What went wrong, or is about to, each on its own note. Linking an account and choosing a folder
     * have no note: the download button asks for them by itself.
     */
    static final class Briefjes extends LinearLayout {
        final Main m;
        final float d;
        private String sleutel = "";
        Briefjes(Context c, Main m) {
            super(c);
            this.m = m;
            d = c.getResources().getDisplayMetrics().density;
            setOrientation(VERTICAL);
        }
        boolean bind(Stand s) {
            Game g = m.currentGame;
            String krap = g == null ? "" : m.storageWarning(g), nieuw = krap + "|" + s.fout;
            if (nieuw.equals(sleutel))
                return false;
            sleutel = nieuw;
            removeAllViews();
            for (String t : new String[] {s.fout, krap})
                if (!t.isEmpty())
                    addView(new Briefje(getContext(), "info", t.replace("\n", " ")), rij());
            setVisibility(getChildCount() == 0 ? GONE : VISIBLE);
            return true;
        }
        private LayoutParams rij() {
            LayoutParams p = new LayoutParams(-1, -2);
            p.topMargin = getChildCount() == 0 ? 0 : Math.round(6 * d);
            return p;
        }
        int maxHoogte;
        @Override
        protected void onMeasure(int ws, int hs) {
            int cap = MeasureSpec.getMode(hs) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(hs);
            if (maxHoogte > 0)
                cap = Math.min(cap, maxHoogte);
            if (cap == Integer.MAX_VALUE || getChildCount() == 0) {
                super.onMeasure(ws, hs);
                return;
            }
            int w = MeasureSpec.getSize(ws), count = getChildCount(), gap = Math.round(6 * d);
            int used = 0;
            for (int i = 0; i < count; i++) {
                View ch = getChildAt(i);
                int margin = i == 0 ? 0 : gap;
                int left = Math.max(Math.round(38 * d), cap - used - margin - (count - 1 - i) * (Math.round(38 * d) + gap));
                ch.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(left, MeasureSpec.AT_MOST));
                used += margin + ch.getMeasuredHeight();
            }
            setMeasuredDimension(w, Math.min(cap, used));
        }
    }

    // ---- The whole page under the hinge ----
    static final class Dek extends LinearLayout {
        final Main m;
        final float d;
        final Baan baan;
        final Briefjes briefjes;
        final Knop hoofd;
        final LinearLayout rij1, rij2;
        final LayoutParams hoofdLp, rij1Lp, rij2Lp;
        /** [Andere bestanden] [Updates & DLC] Spelinfo, ROM-map & opties: 2–3 in one row, or crisp 2×2 grid when 4. */
        final Knop[] tegels = new Knop[4];
        private int layoutCount = -1;

        Dek(Context c, Main m, IntConsumer kies) {
            super(c);
            this.m = m;
            d = c.getResources().getDisplayMetrics().density;
            setOrientation(VERTICAL);
            setWillNotDraw(false);
            baan = new Baan(c, m);
            baan.hint = true;
            baan.mee = () -> m.invalidateTop(true);
            baan.open = () -> kies.accept(0);
            addView(baan, new LayoutParams(-1, 0, 1));
            briefjes = new Briefjes(c, m);
            LayoutParams bp = new LayoutParams(-1, -2);
            bp.topMargin = dp(8);
            addView(briefjes, bp);
            hoofd = new Knop(c, 0);
            hoofd.setOnClickListener(v -> kies.accept(0));
            hoofdLp = new LayoutParams(-1, dp(86));
            hoofdLp.topMargin = dp(10);
            addView(hoofd, hoofdLp);
            rij1 = new LinearLayout(c);
            rij1Lp = new LayoutParams(-1, dp(68));
            rij1Lp.topMargin = dp(10);
            addView(rij1, rij1Lp);
            rij2 = new LinearLayout(c);
            rij2Lp = new LayoutParams(-1, dp(60));
            rij2Lp.topMargin = dp(6);
            rij2.setVisibility(GONE);
            addView(rij2, rij2Lp);
            for (int i = 0; i < 4; i++) {
                int vak = i + 1;
                tegels[i] = new Knop(c, vak);
                tegels[i].setOnClickListener(v -> kies.accept(vak));
            }
            placeTiles(2);
            Motion.noFocusHighlight(this);
        }
        private void placeTiles(int count) {
            if (count == layoutCount)
                return;
            layoutCount = count;
            rij1.removeAllViews();
            rij2.removeAllViews();
            if (count == 4) {
                hoofdLp.height = dp(72);
                hoofdLp.topMargin = dp(8);
                rij1Lp.height = dp(60);
                rij1Lp.topMargin = dp(8);
                rij2Lp.height = dp(60);
                rij2Lp.topMargin = dp(6);
                for (int i = 0; i < 2; i++) {
                    LayoutParams p = new LayoutParams(0, -1, 1);
                    p.leftMargin = i == 0 ? 0 : dp(8);
                    rij1.addView(tegels[i], p);
                }
                for (int i = 2; i < 4; i++) {
                    LayoutParams p = new LayoutParams(0, -1, 1);
                    p.leftMargin = i == 2 ? 0 : dp(8);
                    rij2.addView(tegels[i], p);
                }
                rij2.setVisibility(VISIBLE);
            } else {
                hoofdLp.height = dp(86);
                hoofdLp.topMargin = dp(10);
                rij1Lp.height = dp(68);
                rij1Lp.topMargin = dp(10);
                for (int i = 0; i < count; i++) {
                    LayoutParams p = new LayoutParams(0, -1, 1);
                    p.leftMargin = i == 0 ? 0 : dp(8);
                    rij1.addView(tegels[i], p);
                }
                rij2.setVisibility(GONE);
            }
            hoofd.setLayoutParams(hoofdLp);
            rij1.setLayoutParams(rij1Lp);
            rij2.setLayoutParams(rij2Lp);
        }
        private int dp(float n) {
            return Math.round(n * d);
        }
        @Override
        protected void onMeasure(int ws, int hs) {
            // Keep hero CTA + bento tile row(s) intact on compact Duo screens even with a long error note!
            if (MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED) {
                int reserve = layoutCount == 4 ? dp(224) : dp(192);
                briefjes.maxHoogte = Math.max(dp(44), MeasureSpec.getSize(hs) - reserve);
            } else {
                briefjes.maxHoogte = 0;
            }
            super.onMeasure(ws, hs);
        }
        /** vak = the chosen button (0 is the big one), aan = false while the bar at the foot has the focus. */
        void zet(int vak, boolean aan) {
            Store st = m.store;
            Game g = m.currentGame;
            if (st == null || g == null)
                return;
            Stand s = stand(m);
            baan.bind(s);
            briefjes.bind(s);
            // the size stands on the screen above
            hoofd.hoofd(s, aan && vak == 0, m.controls.pad, false);
            // the last part of the path: the folder itself, or that there is none yet
            String map = Systems.path(m.prefs, g.system);
            map = map.substring(map.lastIndexOf('›') + 1).trim();
            int i = 0;
            if (st.alternatives >= 0) {
                tegels[i].tegel("search", st.otherHeading(), "Bron, regio of versie", "", aan && vak == i + 1);
                i++;
            }
            if (st.addonsIndex >= 0) {
                tegels[i].tegel("download", st.addonsHeading(), st.addonsShortSub(), "", aan && vak == i + 1);
                i++;
            }
            tegels[i].tegel("info", "Spelinfo", "Foto's en details", "", aan && vak == i + 1);
            i++;
            tegels[i].tegel("folder", "ROM-map & opties", map, "", aan && vak == i + 1);
            i++;
            placeTiles(i);
            for (int k = 0; k < tegels.length; k++)
                tegels[k].setVisibility(k < i ? VISIBLE : GONE);
        }
        /** Squared paper that joins the paper of the page around it. */
        @Override
        protected void onDraw(Canvas c) {
            float x = 0, y = 0;
            for (View v = this; v != null && !(v instanceof Remote); v = v.getParent() instanceof View ? (View) v.getParent() : null) {
                x += v.getLeft();
                y += v.getTop();
            }
            c.drawRect(0, 0, getWidth(), getHeight(), Papier.ruitjes(c, Papier.papier, Papier.lijn, Papier.punt, 0, -x, -y));
        }
    }

    // ---- Small parts ----
    /** A paper button with a picture or a controller key. The text of the TextView stays readable for others. */
    static class Toetsknop extends TextView {
        private final RectF tekenvak = new RectF();
        final float d;
        String prent = "", toets = "", opschrift = "";
        boolean actief;
        private float druk;
        private long frame;
        Toetsknop(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            setFocusable(false);
            setSoundEffectsEnabled(false);
            setDefaultFocusHighlightEnabled(false);
            setTypeface(bold);
        }
        void zet(String prent, String toets, String opschrift) {
            this.prent = prent;
            this.toets = toets;
            this.opschrift = T.ui(opschrift);
            requestLayout();
            invalidate();
        }
        private float hoog() {
            return getLayoutParams() != null && getLayoutParams().height > 0 ? getLayoutParams().height : Math.max(getHeight(), 40 * d);
        }
        private float ic() {
            return 16 * Papier.korrel * (hoog() < 36 * d ? .5f : hoog() < 44 * d ? .75f : 1);
        }
        private float letter() {
            return Math.min(18 * d, hoog() * .5f);
        }
        private float toetsHoog() {
            return Math.min(22 * d, hoog() * .6f);
        }
        float wens() {
            return 20 * d + (prent.isEmpty() ? 0 : ic() + 7 * d) + (toets.isEmpty() ? 0 : Papier.toetsBreed(toets, toetsHoog()) + 8 * d)
                    + (opschrift.isEmpty() ? 0 : breed(opschrift, letter(), bold));
        }
        @Override
        protected void onMeasure(int ws, int hs) {
            int w = MeasureSpec.getMode(ws) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(ws)
                    : (int) Math.ceil(wens());
            int h = MeasureSpec.getMode(hs) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(hs) : Math.round(48 * d);
            setMeasuredDimension(MeasureSpec.getMode(ws) == MeasureSpec.AT_MOST ? Math.min(w, MeasureSpec.getSize(ws)) : w, h);
        }
        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            long nu = SystemClock.uptimeMillis();
            float doel = isPressed() ? 1 : 0, stap = Math.min(40, nu - frame) / 60f;
            druk = !Motion.enabled() ? doel : druk < doel ? Math.min(doel, druk + stap) : Math.max(doel, druk - stap);
            frame = nu;
            RectF in = tekenvak;
            in.set(0, 0, getWidth(), getHeight());
            Papier.drukknop(c, in, 6 * d, actief ? Papier.strook : Papier.kaart, 2, druk);
            int inkt = actief ? Papier.strookTekst : Papier.inkt;
            float th = toetsHoog(), x = in.centerX() - (wens() - 20 * d) / 2, cy = in.centerY();
            x = Math.max(in.left + 8 * d, x);
            if (!toets.isEmpty() && prent.isEmpty()) {
                float b = Papier.toets(c, toets, x + Papier.toetsBreed(toets, th) / 2, cy, th, !actief);
                x += b + 8 * d;
            }
            if (!prent.isEmpty()) {
                icon(c, prent, x + ic() / 2, cy, ic(), inkt);
                x += ic() + 7 * d;
            }
            float b = breed(opschrift, letter(), bold);
            text(c, opschrift, x, cy, letter(), in.right - 5 * d - x, inkt, bold, false);
            if (!toets.isEmpty() && !prent.isEmpty())
                Papier.toets(c, toets, x + b + 8 * d + Papier.toetsBreed(toets, th) / 2, cy, th, !actief);
            if (druk != doel && Motion.enabled())
                postInvalidateOnAnimation();
        }
    }
    /** The picture in front of a row; writes itself in negative together with the row. */
    static final class Prentje extends View {
        String naam = "grid";
        boolean toets;
        Prentje(Context c) {
            super(c);
        }
        void zet(String prent) {
            if (!prent.equals(naam)) {
                naam = prent;
                invalidate();
            }
        }
        @Override
        protected void drawableStateChanged() {
            super.drawableStateChanged();
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), vak = 16 * Papier.korrel, s = Math.min(w, h);
            boolean om = isSelected() || isPressed();
            if (toets) {
                if (isSelected())
                    Papier.toets(c, "A", w / 2, h / 2, s * .92f, !om);
                return;
            }
            if (FolderArt.icon(naam)) {
                FolderArt.draw(c, naam, w / 2, h / 2, s);
                return;
            }
            if (naam.startsWith("badge:")) {
                // Use the same source-coloured paper squares on a phone as on the touch display.
                c.save();
                c.translate((w - s) * .5f, (h - s) * .5f);
                Schrift.vakje(c, naam, s);
                c.restore();
                return;
            }
            float maat = naam.startsWith("sys:") ? s * .74f : s >= vak ? vak : s >= vak * .75f ? vak * .75f : s;
            beeld(c, naam, w / 2, h / 2, maat, om ? Papier.strookTekst : Papier.inkt, om ? Papier.strook : Papier.kaart);
        }
    }

    // ---- A page that turns ----
    static final long BLAD = 240;
    /** The last game page that was opened; coming back to it does not turn the page again. */
    private static java.lang.ref.WeakReference<Store> laatst = new java.lang.ref.WeakReference<>(null);
    /** When the sheet was first seen; 0 = not yet. The page may be built anew while it turns. */
    private static long bladSinds;
    private static boolean bladOm;
    /** True for a game page that is opened from another page, until its sheet has turned. */
    static boolean nieuw(Main m) {
        Store oud = laatst.get(), st = m.store;
        if (st == null)
            return false;
        if (st != oud) {
            laatst = new java.lang.ref.WeakReference<>(st);
            bladOm = m.nav.restoring == null;
            bladSinds = 0;
        }
        return bladOm && Motion.enabled() && (bladSinds == 0 || SystemClock.uptimeMillis() - bladSinds < BLAD);
    }
    /** How far the sheet has turned, 0..1; it starts with the first picture, so slow opening costs nothing. */
    static float bladStand() {
        long nu = SystemClock.uptimeMillis();
        if (bladSinds == 0)
            bladSinds = nu;
        float t = (nu - bladSinds) / (float) BLAD;
        if (t >= 1)
            bladOm = false;
        return t;
    }
    /** An empty sheet that turns around its binding: at the left, or at the top for a tall page. t runs 0..1. */
    static void omslag(Canvas c, RectF v, float t, boolean boven) {
        float q = Motion.easeOutCubic(Math.max(0, Math.min(1, t))), hoek = q * 90, smal = (float) Math.cos(Math.toRadians(hoek));
        if (smal <= .01f)
            return;
        float px = Papier.px(c), lang = (boven ? v.height() : v.width()) * smal;
        c.save();
        c.clipRect(v);
        c.translate(v.left, v.top);
        float b = v.width(), h = v.height(), val = px * 14 * (1 - smal) + px * 2;
        if (boven)
            c.drawRect(0, lang, b, lang + val, fill(0x50101533));
        else
            c.drawRect(lang, 0, lang + val, h, fill(0x50101533));
        c.save();
        c.scale(boven ? 1 : smal, boven ? smal : 1);
        c.drawRect(0, 0, b, h, Papier.ruitjes(c, Papier.papier, Papier.lijn, Papier.punt, 12 * px, 0, 0));
        c.restore();
        // the sheet stands up: it gets darker towards the edge that leaves the page
        int stroken = 5;
        for (int i = 0; i < stroken; i++) {
            int a = Math.round(q * 26 * (i + 1));
            float x0 = lang * i / stroken, x1 = lang * (i + 1) / stroken;
            if (boven)
                c.drawRect(0, x0, b, x1, fill(a << 24 | 0x101533));
            else
                c.drawRect(x0, 0, x1, h, fill(a << 24 | 0x101533));
        }
        if (boven)
            c.drawRect(0, lang - px, b, lang, fill(Papier.rand));
        else
            c.drawRect(lang - px, 0, lang, h, fill(Papier.rand));
        c.restore();
    }
    /** Turns a blank page away over an existing view, without holding anything up. */
    static void slaOm(View v) {
        Drawable vel = new Drawable() {
            @Override
            public void draw(Canvas c) {
                float t = bladStand();
                if (t < 1) {
                    omslag(c, new RectF(0, 0, v.getWidth(), v.getHeight()), t, false);
                    v.postInvalidateOnAnimation();
                } else
                    v.post(() -> v.getOverlay().remove(this));
            }
            @Override
            public void setAlpha(int a) {}
            @Override
            public void setColorFilter(ColorFilter f) {}
            @Override
            @SuppressWarnings("deprecation")
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
        vel.setBounds(0, 0, 100000, 100000);
        // a group that never draws itself also skips what lies over it
        v.setWillNotDraw(false);
        v.getOverlay().add(vel);
        v.invalidate();
    }
}
