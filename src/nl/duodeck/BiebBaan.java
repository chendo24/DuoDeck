package nl.duodeck;

import android.graphics.*;
import android.os.SystemClock;

/** A download as a race on a ruler: Dop runs to the finish while the ruler fills behind him. */
final class BiebBaan {
    static final int RENT = 0, WACHT = 1, SLAAPT = 2, VALT = 3, KLAAR = 4;

    static int kleur(int stand) {
        return stand == VALT ? Papier.MIS : stand == KLAAR ? Papier.GOED : stand == SLAAPT ? Papier.GOUD : Papier.accent;
    }
    /**
     * Fills r: the ruler along the bottom, dik high, the runner and the flag on top of it. deel 0..1, or
     * below 0 while the length is not known yet. Returns the milliseconds until the next frame.
     */
    static long teken(Canvas c, RectF r, float dik, float deel, int stand, boolean loper) {
        return teken(c, r, dik, deel, stand, loper, false);
    }
    /** donker = on the negative of a chosen row. */
    static long teken(Canvas c, RectF r, float dik, float deel, int stand, boolean loper, boolean donker) {
        float px = Papier.px(c), rug = px * 2;
        RectF lat = new RectF(r.left, r.bottom - dik - rug, r.right - rug, r.bottom - rug);
        long nu = SystemClock.uptimeMillis();
        boolean leeft = Motion.enabled();
        lat(c, lat, deel, kleur(stand), !donker);
        // The small running sprite rises one cell over the standing frame. Keep the same
        // pixel-aligned scale for every pose, with clear space between Dop and the flag.
        float schaal = Papier.schaal(c), voet = Papier.stipY(lat.top);
        float cel = cel(voet - r.top, lat.width(), schaal);
        if (cel <= 0)
            return leeft && deel < 0 ? 90 - nu % 90 : 0;
        float maat = Dop.KLEIN * cel;
        float vlag = Papier.stipX(lat.right - maat);
        Bitmap b = Papier.prent("vlag", donker ? Papier.strookTekst : Papier.inkt, Papier.accent, donker ? Papier.strook : Papier.kaart);
        if (b != null)
            Papier.punten(c, b, vlag, voet - maat, vlag + maat, voet, null);
        if (!loper)
            return deel < 0 && leeft ? 90 - nu % 90 : 0;
        float van = lat.left + cel * 8, tot = vlag - cel * 11;
        float waar = stand == KLAAR ? 1 : stand == WACHT || stand == VALT && deel <= 0 ? 0
                : deel < 0 ? leeft ? nu % 3400 / 3400f : .3f : Math.min(1, deel);
        float x = Math.max(van, Math.min(tot, deel < 0 && stand == RENT ? van + waar * (tot - van) : lat.left + waar * lat.width()));
        if (stand == KLAAR)
            x = tot;
        String pose;
        int nr = leeft ? (int) (nu / 100 % 60000) : 0;
        long straks = 0;
        switch (stand) {
            case RENT:
                pose = Dop.REN;
                // every track on the screen takes its step at the same moment
                straks = 100 - nu % 100;
                break;
            case SLAAPT:
                pose = Dop.SLAAP;
                nr = leeft ? (int) (nu / 600 % 2) * 10 : 0;
                break;
            case VALT:
                pose = Dop.VAL;
                break;
            case KLAAR:
                pose = Dop.ZWAAI;
                nr = 0;
                break;
            default:
                pose = leeft && nu % 3600 < 180 ? Dop.DICHT : Dop.RUST;
                nr = 0;
                straks = nu % 3600 < 180 ? 180 - nu % 3600 : 3600 - nu % 3600;
        }
        int pen = donker ? Papier.strookTekst : Papier.inkt;
        int pen2 = donker ? Papier.rijTekst2(true) : Papier.inkt2;
        Dop.teken(c, false, pose, nr, Papier.stipX(x), voet, cel, false, pen, Papier.accent);
        if (stand == SLAAPT && x + maat * 1.6f < vlag) {
            int n = leeft ? (int) (nu / 600 % 3) + 1 : 2;
            for (int i = 0; i < n; i++)
                Scene.text(c, "z", x + maat * (.55f + i * .25f), voet - maat * (.48f + i * .13f), maat * .24f, maat * .28f, pen2,
                        Scene.pixel, true);
            straks = 600 - nu % 600;
        } else if (stand == RENT && deel != 0) {
            // two dashes of speed behind him
            Paint p = Scene.fill(pen2);
            float s = nu / 130 % 2 * px * 2, l = x - maat * .5f;
            if (l - px * 6 > lat.left) {
                c.drawRect(l - px * 5 - s, lat.top - maat * .62f, l - s, lat.top - maat * .62f + px, p);
                c.drawRect(l - px * 7 + s, lat.top - maat * .3f, l - px * 2 + s, lat.top - maat * .3f + px, p);
            }
        }
        return leeft ? straks : 0;
    }
    /** Seventeen cells for the highest step, one for air. Reserve the entire flag on short tracks. */
    static float cel(float ruimte, float breed, float schaal) {
        float maat = Math.min(ruimte / (Dop.KLEIN + 2), breed / 40);
        return (float) Math.floor(maat * schaal) / schaal;
    }
    /** The ruler itself, filled up to deel. Also reads well when it is only a few pixels high. */
    static void lat(Canvas c, RectF r, float deel, int kleur, boolean schaduw) {
        float px = Papier.px(c), h = r.height();
        if (schaduw)
            c.drawRect(r.left + px * 2, r.top + px * 2, r.right + px * 2, r.bottom + px * 2, Scene.fill(Papier.schaduw));
        c.drawRect(r, Scene.fill(Papier.rand));
        RectF in = new RectF(r.left + px, r.top + px, r.right - px, r.bottom - px);
        if (in.height() < px)
            in.set(r);
        c.drawRect(in, Scene.fill(Papier.kaart));
        Paint inkt = Scene.fill(kleur);
        if (deel < 0) {
            // four squares that walk along until the length is known
            float hok = Math.max(px * 3, in.height()), n = Math.max(1, (float) Math.floor(in.width() / hok));
            hok = in.width() / n;
            int loop = Motion.enabled() ? (int) (SystemClock.uptimeMillis() / 90 % (long) (n + 4)) : 4;
            for (int i = Math.max(0, loop - 3); i <= loop && i < n; i++)
                c.drawRect(in.left + i * hok, in.top, in.left + (i + 1) * hok - px, in.bottom, inkt);
        } else if (deel > 0) {
            float x = in.left + in.width() * Math.min(1, deel);
            c.drawRect(in.left, in.top, x, in.bottom, inkt);
            if (deel < 1)
                c.drawRect(x, in.top, Math.min(in.right, x + px), in.bottom, Scene.fill(Papier.rand));
        }
        // a hundred steps, or as many as fit
        float ruim = in.width() / 100;
        int stap = ruim >= px * 2.6f ? 1 : ruim >= px * 1.3f ? 2 : 5;
        boolean cijfers = h >= 21 && in.width() > 200;
        int streep = Papier.op(kleur);
        for (int i = stap; i < 100; i += stap) {
            float x = in.left + i * ruim, d = i % 10 == 0 ? .46f : i % 5 == 0 ? .34f : .2f;
            boolean vol = deel >= 0 && i / 100f <= deel;
            c.drawRect(x, in.top, x + px * .75f, in.top + Math.max(px, in.height() * d), Scene.fill(vol ? streep : Papier.rand));
            if (cijfers && i % 10 == 0)
                Scene.text(c, "" + i, x, in.bottom - Math.max(6f, h * .24f), Math.max(11, h * .42f), 40, vol ? streep : Papier.inkt2, Scene.pixel, true);
        }
    }
}
