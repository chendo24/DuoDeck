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
 * The parts of a game page: the ruler on which Dop walks to the finish, the big button, the yellow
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
            if (bg != null && s.spel.equals(bg.entry.key)) {
                boolean cijfers = "Downloaden".equals(bg.phase) || "Uitpakken".equals(bg.phase) || "Opslaan".equals(bg.phase);
                voortgang(s, bg.phase, bg.indeterminate() ? -1 : bg.progress, bg.doneBytes, bg.totalBytes, cijfers ? bg.speedBps : 0);
                String naam = !bg.fileName.isEmpty() ? bg.fileName : bg.entry.title;
                s.regel = naam.isEmpty() ? s.regel : naam + "  ·  " + s.regel;
            } else if (t != null) {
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
            if (s.spel.equals(e.key)) {
                qe = e;
                break;
            }
        if (qe != null) {
            boolean wifi = BackgroundRunner.wifiOnlyEnabled(m) && !BackgroundRunner.isWifiOrUnmetered(m);
            s.soort = qe.paused ? PAUZE : wifi ? WACHT : RIJ;
            s.prent = qe.paused ? "pause" : wifi ? "wifi" : "list";
            // the heading already says that it waits or stands still
            int punt = s.regel.indexOf(" · ");
            if (s.soort != WACHT && punt > 0)
                s.regel = s.regel.substring(punt + 3, punt + 4).toUpperCase(Locale.ROOT) + s.regel.substring(punt + 4);
            if (qe.expectedBytes > 0 && qe.pausedBytes > 0)
                s.deel = Math.min(1, qe.pausedBytes / (float) qe.expectedBytes);
            return s;
        }
        if (st.saved()) {
            s.soort = KLAAR;
            s.deel = 1;
            s.kop = st.gelukt ? knop : "Al in je ROM-map";
            s.prent = "check";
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
            default:
                boolean bezig = knop.endsWith("…");
                s.soort = bezig ? DICHT : KIES;
                s.prent = bezig || knop.startsWith("Zoek") ? "search" : knop.startsWith("Lijst") ? "refresh" : "list";
                s.regel = knop.startsWith("Zoek op") ? "Kijkt of je dit spel daar kunt downloaden." : netjes(st.message());
                s.maat = "";
        }
        return s;
    }
    private static String netjes(String tekst) {
        return MAAT_SPATIE.matcher(tekst.replace("\n", "  ·  ").replace("   ·   ", "  ·  ")).replaceAll("\u00a0").trim();
    }
    private static void voortgang(Stand s, String fase, int procent, long klaar, long totaal, long snel) {
        s.fase = fase;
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

    // ---- The ruler ----
    /** Shared between every ruler of one game, so a rebuilt page never makes Dop start again. */
    private static String loper = "";
    private static float waar = -1;
    private static int vorigeSoort = -1;
    private static long sprong, sinds;

    /** Dop jumps the moment a download is asked for. */
    static void spring() {
        sprong = SystemClock.uptimeMillis();
    }

    static final class Baan extends View {
        private static final String[][] SPUL = {{}, {"slijper"}, {"gum", "boeken"}, {"gum", "inktpot", "boeken"}, {"gum", "slijper", "inktpot", "boeken"}};
        private static final float[][] VAST = {{}, {.5f}, {.24f, .78f}, {.15f, .5f, .85f}, {.13f, .37f, .62f, .87f}};
        /** The things on the ruler; a short ruler holds fewer. */
        private String[] ding = SPUL[4];
        private float[] waarDing = VAST[4];
        private static final Map<String, float[]> vorm = new HashMap<>();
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
        private long tik, frame;
        /** The words of the hint and their width. */
        private String hintTekst = "", hintVan = "";
        private float hintBreed, hintMaat;
        /** Where the little stars stand, as parts of the sky. */
        private static final float[][] STERREN = {{.05f, .42f}, {.24f, .47f}, {.55f, .42f}, {.70f, .53f}, {.80f, .22f}, {.965f, .52f}};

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
                vorigeSoort = -1;
                sprong = 0;
            }
            if (nieuw.soort != vorigeSoort) {
                // a download that starts begins at the flag; one that was already going is met on the way
                if (nieuw.soort == LOOPT && vorigeSoort >= 0 && vorigeSoort != PAUZE)
                    waar = 0;
                sinds = vorigeSoort < 0 ? 0 : SystemClock.uptimeMillis();
                vorigeSoort = nieuw.soort;
            }
            s = nieuw;
            setContentDescription(s.loopt() ? (s.deel < 0 ? "" : Math.round(s.deel * 100) + " procent, ") + s.fase
                            + (s.cijfers.isEmpty() ? "" : ", " + s.cijfers) + (s.rest.isEmpty() ? "" : ", " + s.rest)
                    : s.soort == KLAAR ? s.kop : "Dop de viltstift");
            invalidate();
        }
        /** Left, top, right and bottom of the drawing inside a picture, as parts of its size. */
        private static float[] vorm(String naam) {
            float[] v = vorm.get(naam);
            if (v != null)
                return v;
            Bitmap b = Papier.prent(naam, DONKER, Papier.accent, 0xffffffff);
            v = new float[] {0, 0, 1, 1};
            if (b != null) {
                int l = 99, t = 99, r = 0, o = 0, n = b.getWidth();
                for (int y = 0; y < b.getHeight(); y++)
                    for (int x = 0; x < n; x++)
                        if (b.getPixel(x, y) >>> 24 != 0) {
                            l = Math.min(l, x);
                            t = Math.min(t, y);
                            r = Math.max(r, x + 1);
                            o = Math.max(o, y + 1);
                        }
                if (r > l)
                    v = new float[] {l / (float) n, t / (float) n, r / (float) n, o / (float) n};
            }
            vorm.put(naam, v);
            return v;
        }
        private float begin, eind, maat, dm;
        private float plek(int i) {
            return begin + maat * .9f + (eind - begin - maat * 1.8f) * waarDing[i];
        }
        /** Where Dop can stand still: on the ruler or on top of a thing, never half in the air. */
        private float rust(float x) {
            for (int i = 0; i < ding.length; i++) {
                float[] v = vorm(ding[i]);
                float p = plek(i), half = (v[2] - v[0]) * dm / 2, a = maat * .62f, ver = Math.abs(x - p);
                if (ver > half * .7f && ver < half + a)
                    return ver < half + a * .5f ? p + Math.signum(x - p) * half * .5f : p + Math.signum(x - p) * (half + a);
            }
            return x;
        }
        private float hoogte(float x) {
            for (int i = 0; i < ding.length; i++) {
                float[] v = vorm(ding[i]);
                float half = (v[2] - v[0]) * dm / 2, a = maat * .62f, ver = Math.abs(x - plek(i)), top = (v[3] - v[1]) * dm;
                if (ver <= half * .7f)
                    return top;
                if (ver < half + a) {
                    float t = (ver - half * .7f) / (half * .3f + a);
                    return top * (1 - t) + maat * .42f * 4 * t * (1 - t);
                }
            }
            return 0;
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.px(c), w = getWidth(), h = getHeight(), lh = px * 6, ly = Math.round((h - lh - px * 3) / px) * px;
            if (h < px * 24)
                return;
            long nu = SystemClock.uptimeMillis();
            boolean leef = Motion.enabled(), loopt = s.loopt();
            float vak = 16 * px, ruim = ly - px * 2;
            maat = vak * (ruim >= vak * 2 + 34 * d ? 2 : ruim >= vak * 1.5f + 10 * d ? 1.5f : 1);
            dm = maat >= vak * 2 ? vak * 1.5f : vak;
            float van0 = vrij > 0 && ly - maat * 1.3f < laag ? vrij : 0;
            begin = van0 + maat * 1.15f;
            eind = w - maat * 1.25f;
            float strook = (eind - begin - maat * 1.8f) / dm;
            int past = strook < 0 ? 0 : strook < 2.5f ? 1 : strook < 3.9f ? 2 : strook < 5.6f ? 3 : 4;
            ding = SPUL[past];
            waarDing = VAST[past];
            lucht(c, w, ly, px, !loopt ? 0 : rechts(w, begin + (eind - begin) * Math.max(0, waar)) ? 1 : -1);

            // the ruler, coloured as far as the download has come
            float r = w - px * 3, deel = s.soort == KLAAR ? 1 : Math.max(0, s.deel);
            Papier.liniaal(c, 0, ly, r, lh);
            float van = px, tot = px + (r - px * 2) * deel;
            if (loopt && s.deel < 0) {
                float stuk = (r - px * 2) * .22f, t = leef ? nu % 2400 / 2400f : .3f;
                van = Math.max(px, Math.round((px - stuk + (r + stuk) * t) / px) * px);
                tot = Math.min(r - px, van + stuk);
            }
            if (tot > van + px) {
                int kleur = s.soort == KLAAR ? Papier.GOED : s.soort == PAUZE || s.soort == WACHT ? Papier.GOUD : Papier.accent;
                c.drawRect(van, ly + px, tot, ly + lh - px, fill(kleur));
                Paint streep = fill(DONKER);
                int i = 0;
                for (float x = px * 4; x < tot - px; x += px * 4, i++)
                    if (x >= van)
                        c.drawRect(x, ly + px, x + px * .75f, ly + px + (i % 5 == 0 ? px * 3 : px * 1.5f), streep);
                if (tot < r - px * 2)
                    c.drawRect(tot, ly + px, tot + px, ly + lh - px, fill(Papier.rand));
            }

            // flags and the things in the way
            Papier.prent(c, "start", van0 + maat * .36f, ly - vak * .75f, vak * 1.5f);
            Papier.prent(c, "vlag", w - maat * .40f, ly - vak * .75f, vak * 1.5f);
            for (int i = 0; i < ding.length; i++) {
                float[] v = vorm(ding[i]);
                Papier.prent(c, ding[i], plek(i) + ((v[0] + v[2]) / 2 - .5f) * -dm, ly - dm / 2 + (1 - v[3]) * dm, dm);
            }

            // Dop
            float doel = s.soort == KLAAR ? eind : loopt && s.deel < 0 ? rust(begin + (eind - begin) * Math.max(0, waar)) : rust(begin + (eind - begin) * Math.max(0, s.deel));
            boolean glijdt = false, links = false;
            if (waar < 0 || !leef)
                waar = w <= 0 ? -1 : (doel - begin) / Math.max(1, eind - begin);
            else {
                float x = begin + (eind - begin) * waar, ver = doel - x, dt = Math.min(200, nu - frame) / 1000f;
                float stap = Math.max(130 * d, Math.abs(ver) * 2.4f) * dt;
                if (Math.abs(ver) > px * .5f) {
                    links = ver < 0;
                    x += Math.abs(ver) <= stap ? ver : Math.signum(ver) * stap;
                    glijdt = Math.abs(doel - x) > px * .5f;
                    waar = (x - begin) / Math.max(1, eind - begin);
                }
            }
            frame = nu;
            float kx = begin + (eind - begin) * waar, hoog = hoogte(kx), t = (nu - sprong) / 460f;
            boolean feest = s.soort == KLAAR && !glijdt && nu - sinds < 9000 && sinds > 0;
            String pose = leef && nu % 3400 < 150 ? Dop.DICHT : Dop.RUST;
            int nr = 0;
            int volgende = leef ? (int) (nu % 3400 < 150 ? 150 - nu % 3400 : 3400 - nu % 3400) : 0;
            if (leef && sprong > 0 && t < 1) {
                hoog += Math.round((float) Math.sin(Math.min(1, t * 1.15f) * Math.PI) * maat * .55f / px) * px;
                pose = t > .87f ? Dop.LAND : Dop.LUCHT;
                volgende = 16;
            } else if (glijdt) {
                pose = hoogte(kx) > 0 && hoogte(kx + px) != hoogte(kx) ? Dop.LUCHT : Dop.REN;
                nr = Dop.tik(70);
                volgende = 16;
            } else if (loopt) {
                pose = Dop.REN;
                nr = Dop.tik(Dop.STAP);
                volgende = Dop.straks(Dop.STAP);
            } else if (s.soort == KLAAR) {
                pose = feest ? Dop.JUICH : Dop.ZWAAI;
                nr = feest ? (int) ((nu - sinds) / Dop.STAP) : 0;
                volgende = feest ? Dop.STAP : 0;
            } else if (s.soort == PAUZE || s.soort == WACHT) {
                pose = Dop.SLAAP;
                volgende = 0;
            } else if (s.soort == FOUT) {
                pose = Dop.VAL;
                volgende = 0;
            }
            float voet = ly - Math.round(hoog / px) * px;
            Dop.teken(c, pose, nr, Math.round(kx / px) * px, voet, maat, links);
            if (feest)
                snippers(c, kx, ly, px, nu);
            if (s.soort == PAUZE || s.soort == WACHT)
                Papier.prent(c, s.soort == PAUZE ? "pause" : "wifi", kx + maat * .72f, voet - maat * .95f, vak);
            if (loopt)
                cijfers(c, w, ly, kx);
            else if (hint && s.soort != PAUZE && s.soort != WACHT && (s.soort != KLAAR || !feest))
                uitleg(c, w, ly, px);
            if (leef && volgende > 0 && isShown())
                if (volgende <= 16)
                    postInvalidateOnAnimation();
                else
                    Motion.stap(this, volgende);
        }
        /** Clouds and stars; kant = the side that is needed for words: 1 right, -1 left. */
        private void lucht(Canvas c, float w, float ly, float px, int kant) {
            if (ly < 60 * d)
                return;
            float vak = 16 * px;
            int kaart = Papier.kaart, lijn = Papier.zacht;
            if (kant >= 0 && vrij == 0 && (w > 460 * d || kant > 0))
                Papier.prent(c, "wolk", w * .13f, ly * .25f, vak * 1.5f, lijn, kaart, kaart);
            if (kant <= 0)
                Papier.prent(c, "wolk", w * .90f, ly * .30f, vak, lijn, kaart, kaart);
            if (!kort)
                Papier.prent(c, "wolk", w * .45f, ly * .56f, vak, lijn, kaart, kaart);
            for (float[] p : STERREN) {
                if (kant != 0 && p[0] < .5f == kant < 0)
                    continue;
                float x = Math.round(p[0] * w / px) * px, y = Math.round(p[1] * ly / px) * px;
                c.drawRect(x - px, y, x + px * 2, y + px, fill(lijn));
                c.drawRect(x, y - px, x + px, y + px * 2, fill(lijn));
            }
        }
        /** Square paper snippets that fall while he cheers. */
        private void snippers(Canvas c, float x, float y, float px, long nu) {
            int[] kleur = {Papier.accent, Papier.GOUD, Papier.GOED, Papier.inkt2};
            for (int i = 0; i < 14; i++) {
                float t = ((nu - sinds) / 1500f + i * .173f) % 1f, sx = x + ((i * 37) % 100 / 50f - 1) * maat * 1.3f;
                float sy = y - maat * 2 + t * maat * 1.9f;
                if (sy < 0)
                    continue;
                sx = Math.round((sx + (float) Math.sin(t * 9 + i) * px * 2) / px) * px;
                sy = Math.round(sy / px) * px;
                c.drawRect(sx, sy, sx + px * (1 + i % 2), sy + px, fill(kleur[i % 4]));
            }
        }
        private boolean rechts(float w, float kx) {
            return w - 6 * d - kx > kx - vrij;
        }
        /** Progress in words, on the side where Dop is not. */
        private void cijfers(Canvas c, float w, float ly, float kx) {
            boolean rechts = rechts(w, kx);
            float l = rechts ? Math.max(vrij > 0 ? vrij : w * .46f, kx + maat * .8f) : vrij > 0 ? vrij : 4 * d, max = (rechts ? w - 6 * d : kx - maat * .8f) - l;
            boolean onbekend = s.deel < 0;
            float hoog = Math.min(ly - 6 * d, 74 * d), groot = Math.min(36, hoog / d * .50f) * d, y = 5 * d + groot / 2;
            float x = l, fm = (onbekend ? 22 : 18) * d;
            if (!onbekend) {
                String p = Math.round(s.deel * 100) + "%";
                float b = breed(p, groot, display);
                text(c, p, x, y, groot, b + 4, Papier.inkt, display, false);
                x += b + 9 * d;
            }
            while (onbekend && fm > 15 * d && breed(s.fase, fm, black) > max) fm -= d;
            boolean past = breed(s.fase, fm, black) <= max - (x - l) + 2;
            String[] fase = past || !onbekend ? new String[] {s.fase} : breek(s.fase, fm, max);
            if (past || onbekend)
                text(c, fase[0], x, y + (onbekend ? 0 : groot * .06f), fm, max - (x - l), Papier.accentTekst, black, false);
            y += groot / 2 + 9 * d;
            List<String> deel = new ArrayList<>();
            if (onbekend)
                deel.add(fase.length < 2 ? "Even geduld…" : AF.matcher(fase[1]).matches() ? fase[1] : fase[1] + "…");
            else {
                if (!past && !s.fase.startsWith("Downl"))
                    deel.add(s.fase);
                if (!kort && !s.cijfers.isEmpty())
                    deel.addAll(Arrays.asList(DELEN.split(s.cijfers)));
                if (!s.rest.isEmpty())
                    deel.add(s.rest);
            }
            // as many on a line as fit, as many lines as stay clear of the flags and the things on the ruler
            float rij = 18 * d, letter = 15.5f * d, bodem = ly - 24 * Papier.px(c);
            String regel = "";
            for (int i = 0; i <= deel.size(); i++) {
                String erbij = i == deel.size() ? null : regel.isEmpty() ? deel.get(i) : regel + "  ·  " + deel.get(i);
                if (erbij != null && (regel.isEmpty() || breed(erbij, letter, bold) <= max)) {
                    regel = erbij;
                    continue;
                }
                if (!regel.isEmpty())
                    text(c, regel, l, y, letter, max, Papier.inkt, bold, false);
                y += rij;
                if (erbij == null || y + rij * .3f > bodem)
                    break;
                regel = deel.get(i);
            }
        }
        private void uitleg(Canvas c, float w, float ly, float px) {
            String waar = !m.dual() ? "" : m.swapped ? "onder " : "boven ";
            String van = m.controls.pad ? "pad" + waar : waar;
            float maatT = 15.5f * d;
            if (!van.equals(hintVan) || maatT != hintMaat) {
                hintVan = van;
                hintMaat = maatT;
                hintTekst = m.controls.pad ? "Veeg " + waar + "over het doosje of duw de rechterstick opzij"
                        : "Veeg " + waar + "over het doosje en het draait mee";
                hintBreed = breed(hintTekst, maatT, bold);
            }
            String t = hintTekst;
            float b = hintBreed, ic = 16 * px * (px * 16 < 15 * d ? 1.5f : px * 16 > 30 * d ? .5f : 1);
            float l = Math.max(vrij, (w - b - ic) / 2 - 4 * d), y = Math.max(Math.max(12 * d, ic / 2), Math.min(24 * d, (ly - maat - dm) * .5f));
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
            titel = s.kop.replace("   ·   ", " · ");
            regel = s.regel;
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
            this.titel = titel;
            this.regel = regel;
            this.toets = toets;
            gekozen = kies;
            vul = Papier.kaart;
            kleur = Papier.inkt;
            setContentDescription(titel + ". " + regel);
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
            RectF in = Papier.knop(c, new RectF(0, 0, w, h), 7 * d, bodem, dik, druk);
            if (kies) {
                RectF q = new RectF(in);
                if (om) {
                    Papier.rand(c, new RectF(in.left + px / 2, in.top + px / 2, in.right - px / 2, in.bottom - px / 2), 6 * d, px, Papier.accent);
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
        final float d;
        final String prent, tekst;
        /** The words on more than one line; null when one line will do. */
        private android.text.StaticLayout blok;
        private float maat;
        Briefje(Context c, String prent, String tekst) {
            super(c);
            this.prent = prent;
            this.tekst = tekst;
            d = c.getResources().getDisplayMetrics().density;
            setFocusable(false);
            setSoundEffectsEnabled(false);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription(tekst);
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
                TextPaint t = new TextPaint(1);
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
        /** [Bronnen] Spelinfo, ROM-map & opties: each stands here only once. The heart is on the other page. */
        final Knop[] tegels = new Knop[3];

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
            LayoutParams hp = new LayoutParams(-1, dp(86));
            hp.topMargin = dp(10);
            addView(hoofd, hp);
            LinearLayout rij = new LinearLayout(c);
            for (int i = 0; i < 3; i++) {
                int vak = i + 1;
                tegels[i] = new Knop(c, vak);
                tegels[i].setOnClickListener(v -> kies.accept(vak));
                LayoutParams p = new LayoutParams(0, -1, 1);
                p.leftMargin = i == 0 ? 0 : dp(10);
                rij.addView(tegels[i], p);
            }
            LayoutParams rp = new LayoutParams(-1, dp(68));
            rp.topMargin = dp(10);
            addView(rij, rp);
            Motion.noFocusHighlight(this);
        }
        private int dp(float n) {
            return Math.round(n * d);
        }
        @Override
        protected void onMeasure(int ws, int hs) {
            // Keep hero CTA + bento tile row intact on compact Duo screens even with a long error note!
            if (MeasureSpec.getMode(hs) != MeasureSpec.UNSPECIFIED)
                briefjes.maxHoogte = Math.max(dp(44), MeasureSpec.getSize(hs) - dp(192));
            else
                briefjes.maxHoogte = 0;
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
                tegels[i].tegel("search", "Bronnen · " + st.offers.size(), "Kies bestand", "", aan && vak == 1);
                i++;
            }
            tegels[i].tegel("info", "Spelinfo", "Foto's en details", "", aan && vak == i + 1);
            i++;
            tegels[i].tegel("folder", "ROM-map & opties", map, "", aan && vak == i + 1);
            tegels[2].setVisibility(i == 2 ? VISIBLE : GONE);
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
            this.opschrift = opschrift;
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
            RectF in = Papier.knop(c, new RectF(0, 0, getWidth(), getHeight()), 6 * d, actief ? Papier.strook : Papier.kaart, 2, druk);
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
            float maat = naam.startsWith("sys:") ? s * .74f : naam.startsWith("badge:") ? s * .62f : s >= vak ? vak : s >= vak * .75f ? vak * .75f : s;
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
