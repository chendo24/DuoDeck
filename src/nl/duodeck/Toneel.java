package nl.duodeck;

import android.graphics.*;
import android.os.SystemClock;
import android.view.*;

/**
 * The pop-up page of one game: scenery that unfolds from the paper with the box standing in front.
 * Everything plays inside the rectangle it is given, so it works on the upper screen of a dual device,
 * on one half of a single screen and at the head of a phone page. Nothing leaves that rectangle.
 */
final class Toneel implements Stick.Draait {
    private static final long DICHT = 150, WACHT = 90, RUST = 120, OPEN = 460, WIEG = 14000;
    private Catalog.Game nu, vorig;
    private String sleutel = "";
    private long sinds, vouw, open;
    private Decor decor, oud;
    /** Degrees the box is turned by hand. */
    float extra;
    /** How far the scenery sways, -1 to 1. */
    float kijk;
    private float vaart;
    private long laatst, gevraagd;
    private boolean vast;
    /** The view that shows this page now; it hears it when new scenery has been cut out. */
    private View gast;
    /** Where the box ended up, for taps. */
    final RectF doos = new RectF();

    /** The view this page was drawn in last. */
    @Override
    public View gast() {
        return gast;
    }
    @Override
    public boolean staat() {
        return !doos.isEmpty();
    }
    @Override
    public boolean kantelt() {
        return false;
    }
    @Override
    public void draai(float graden, float helling) {
        draai(graden);
    }
    /** The game that stands here now. */
    Catalog.Game spel() {
        return nu;
    }
    /** Chooses the game on this page. The box changes at once; the scenery waits until the choice rests. */
    void toon(Catalog.Game g) {
        String k = g == null ? "" : Media.key(g);
        if (k.equals(sleutel) && g != null == (nu != null)) {
            nu = g;
            return;
        }
        if (nu != null && g != null && nu.system.equals(g.system) && Store.normalize(nu.title).equals(Store.normalize(g.title))) {
            // another edition of the game that stands here already: the page stays open
            nu = g;
            sleutel = k;
            return;
        }
        vorig = nu;
        oud = decor != null ? decor : oud;
        decor = null;
        nu = g;
        sleutel = k;
        sinds = vouw = SystemClock.uptimeMillis();
        open = 0;
        extra = 0;
        extraDoel = 0;
        vaart = 0;
    }
    private float extraDoel;
    /** Turns the box by hand; degrees. */
    void draai(float graden) {
        vast = true;
        extra += graden;
        extraDoel = extra > 90 ? 180 : extra < -90 ? -180 : 0;
        vaart = graden;
        laatst = SystemClock.uptimeMillis();
    }
    @Override
    public void los() {
        vast = false;
        // a stick can turn it round and round; it comes to rest the short way
        extra -= Math.round(extra / 360) * 360;
        extraDoel = extra > 90 ? 180 : extra < -90 ? -180 : 0;
        laatst = SystemClock.uptimeMillis();
    }
    /** Half a turn, to look at the back — animates smoothly to the opposite face. */
    void keerOm() {
        vast = false;
        extra -= Math.round(extra / 360) * 360;
        extraDoel = Math.abs(extra) < 90 ? 180 : 0;
        vaart = extraDoel - extra;
        laatst = SystemClock.uptimeMillis();
    }

    /**
     * Draws the page into vak. x = centre of the box and breed = room for the box, both as part of the
     * width; hoog = height of the box as part of the height. Returns true while something still moves.
     */
    boolean teken(Canvas c, RectF vak, View host, float x, float breed, float hoog) {
        long nuTijd = SystemClock.uptimeMillis();
        boolean beweeg = Motion.enabled();
        float schaal = Papier.schaal(c);
        int keer = Math.max(1, Math.round(vak.height() * schaal / 150f));
        int w = Math.max(40, (int) Math.ceil(vak.width() * schaal / keer)), h = Math.max(40, (int) Math.ceil(vak.height() * schaal / keer));
        float hh = vak.height() * hoog, ww = vak.width() * breed;
        float voet = vak.top + vak.height() * .865f, cx = vak.left + vak.width() * x;
        float deelB = Math.min(ww, hh * .82f) / vak.width();
        gast = host;
        // asked every time: day and night, the ink and the size of the page change under it as well. Only while
        // someone walks along the shelf no scenery is cut out for the games he passes
        Decor nieuw = nu != null && decor == null && beweeg && nuTijd - sinds < RUST ? null : Decor.van(nu, w, h, x, deelB, () -> {
            if (gast != null)
                gast.postInvalidateOnAnimation();
        });
        if (nu != null && Main.live != null)
            Fotos.rust(Main.live, nu, nuTijd - sinds, host);
        if (nieuw != null && nieuw != decor && !(decor == null && nuTijd - sinds < 2200 && Decor.onzeker(nu))) {
            boolean anders = decor != null && !decor.soort.equals(nieuw.soort);
            if (anders) {
                // the details arrived and tell another story: fold this page and open the right one
                oud = decor;
                vouw = nuTijd;
            }
            decor = nieuw;
            if (anders || open == 0)
                open = Math.max(nuTijd, vouw + DICHT + (anders ? 0 : WACHT));
        } else if (nieuw != null && nieuw != decor && host != null)
            Motion.straks(host, 120);
        boolean loopt = false;
        long t = nuTijd - sinds;
        RectF heel = new RectF(vak);
        c.save();
        c.clipRect(vak);
        float dicht = !beweeg ? 1 : Math.min(1, (nuTijd - vouw) / (float) DICHT);
        float op = decor == null || open == 0 ? 0 : !beweeg ? 1 : Math.max(0, Math.min(1, (nuTijd - open) / (float) OPEN));
        Decor achter = op > 0 ? decor : oud;
        float stand = op > 0 ? op : 1 - dicht;
        float wieg = wieg(nuTijd, beweeg), hoek = hoek(nuTijd, beweeg) + wieg;
        // the scenery only sways by itself: a hand on the box does not touch it
        kijk = (float) Math.sin(Math.toRadians(wieg)) * 2.67f;
        if (achter == null || achter.h != h || achter.w < w || !achter.dicht)
            Papier.vel(c, vak.left, vak.top, vak.right, vak.bottom);
        if (achter != null && achter.h == h)
            achter.teken(c, heel, stand, kijk, 0, false);
        if (beweeg && (op < 1 && decor != null || dicht < 1))
            loopt = true;
        if (nu != null) {
            float val = !beweeg ? 1 : Math.min(1, t / 120f), rijs = !beweeg ? 1 : Math.max(0, Math.min(1, (t - 90) / 420f));
            Bitmap hoes = Media.get(nu);
            if (hoes == null && Main.live != null && nuTijd - Math.max(gevraagd, sinds) > 1500) {
                // the covers on a full shelf may have pushed this one out
                gevraagd = nuTijd;
                Media.load(Main.live, nu);
            }
            float[] m = Doos.maat(hoes, ww, hh);
            if (rijs <= 0 && vorig != null)
                Doos.teken(c, vorig, Media.get(vorig), cx, voet + val * hh * .10f, ww, hh, hoek, Doos.KANTEL + val * val * 62, 1 - val * .9f, false);
            else {
                float q = veer(rijs);
                Doos.teken(c, nu, hoes, cx, voet + (1 - Math.min(1, rijs * 2.4f)) * hh * .12f, ww, hh, hoek + (1 - q) * 46, Doos.KANTEL - (1 - q) * 58,
                        Math.min(1, rijs * 5), true);
            }
            doos.set(cx - m[0] / 2, voet - m[1], cx + m[0] / 2, voet);
            if (rijs < 1 || beweeg && (vast || t < WIEG || Math.abs(extra - extraDoel) > .3f))
                loopt = true;
        } else
            doos.setEmpty();
        if (achter != null && achter.h == h)
            achter.teken(c, heel, stand, kijk, 0, true);
        c.restore();
        if (loopt && host != null) {
            if (op >= 1 && !vast && t > 700 && Math.abs(vaart) < .5f)
                Motion.straks(host, 90);
            else
                Motion.beeld(host);
        }
        return loopt;
    }
    private float hoek(long nuTijd, boolean beweeg) {
        if (!vast && extra != extraDoel) {
            // spring smoothly toward the target face
            float doel = extraDoel, dt = Math.min(48, nuTijd - laatst) / 1000f;
            laatst = nuTijd;
            extra = beweeg ? doel + (extra - doel) * (float) Math.exp(-dt * 7) : doel;
            vaart = extra - doel;
            if (Math.abs(vaart) < .2f) {
                extra = doel;
                vaart = 0;
            }
        }
        return Doos.DRAAI + extra;
    }
    /** Degrees the page sways when it has just been opened. */
    private float wieg(long nuTijd, boolean beweeg) {
        long t = nuTijd - sinds;
        return !beweeg || t > WIEG ? 0 : (float) Math.sin(t / 1150.0) * 7f * Math.min(1, (WIEG - t) / 1500f);
    }
    private static float veer(float t) {
        if (t >= 1)
            return 1;
        return 1 - (float) (Math.exp(-6.2 * t) * Math.cos(9.5 * t));
    }
    /** Milliseconds since this game was chosen. */
    long leeftijd() {
        return SystemClock.uptimeMillis() - sinds;
    }
}
