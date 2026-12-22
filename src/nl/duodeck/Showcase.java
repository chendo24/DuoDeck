package nl.duodeck;
import static nl.duodeck.Scene.*;
import static nl.duodeck.Catalog.Game;
import android.graphics.*;

final class Showcase {
    static String console(String platform) {
        return Systems.label(platform);
    }
    static void backdrop(Canvas c, Game g, float w, float h, boolean slim) {
        int a = accent(g);
        c.drawRect(0, 0, w, h, gradient(0, 0, w, h, panel, mix(surface, a, night ? .13f : .22f)));
        c.drawCircle(w * .94f, h * .8f, w * .525f, fill(mix(surface, a, night ? .22f : .36f)));
        c.drawCircle(w * .79f, h * .08f, w * .27f, fill(night ? 0x0cffffff : 0x50ffffff));
        for (int x = 5; x < w; x += 11)
            for (int y = 3; y < h; y += 11) c.drawCircle(x, y, .8f, fill(night ? 0x13ffffff : 0x10063157));
    }
    static void draw(Canvas c, Main m, Game g, float w, float h, float t, boolean slim) {
        int a = accent(g);
        float x = w * .236f, width = w * .405f;
        pill(c, 20, 18, 24, 11, 4, SEA);
        pill(c, 20, 31, 24, 11, 4, night ? 0xff456180 : NAVY);
        pill(c, 24, 21, 14, 4, 2, WHITE);
        c.drawCircle(38, 36, 2, fill(0xffffb947));
        text(c, "DuoDeck", 51, 30, 20, 110, ink, display, false);
        float boxW = w * .49f;
        Bitmap image = Media.get(g);
        float nx = w * .724f, ny = h * .46f;
        RectF frame = new RectF(nx - boxW / 2, h * .103f, nx + boxW / 2, h * .817f);
        c.save();
        float s = .947f + .053f * t;
        c.scale(s, s, nx, ny);
        if (image != null) {
            RectF photo = fit(image, frame);
            frame.set(photo);
            frame.inset(-8, -8);
            shadow(c, frame, 18, 5, 0x5421314d);
            c.drawRoundRect(frame, 18, 18, fill(surface));
            Path clip = new Path();
            clip.addRoundRect(photo, 10, 10, Path.Direction.CW);
            c.clipPath(clip);
            c.drawBitmap(image, null, photo, bitmapPaint);
        } else {
            shadow(c, frame, 23, 5, 0x4221314d);
            c.drawRoundRect(frame, 23, 23, fill(surface));
            icon(c, "pad", nx, ny - 34, 54, tint);
            text(c, g == null ? "DuoDeck" : g.system, nx, ny + 20, 26, boxW - 25, ink, black, true);
            text(c, g == null ? "Je eigen gamewinkel" : "Geen spelbeeld beschikbaar", nx, ny + 52, 14,
                    boxW - 18, soft, bold, true);
        }
        c.restore();
        float y = h * .218f;
        String sys = g == null ? "Bibliotheek" : console(g.system);
        float sw = Math.min(width, sys.length() * 8 + 42);
        pill(c, x - sw / 2, y - 14, sw, 28, 14, mix(surface, a, .18f));
        text(c, sys, x, y, 14, sw - 14, ink, black, true);
        if (g == null) {
            lines(c, m.sources.isEmpty() ? "Welkom!" : "Geen spellen", x, h * .445f, width, h * .25f, 40, 2,
                    ink, display);
            lines(c, m.sources.isEmpty() ? "Voeg je eerste bron toe" : "Pas de filters of zoekopdracht aan",
                    x, h * .68f, width, 55, 17, 2, soft, bold);
            return;
        }
        Scraper.Match info = Scraper.info(g);
        lines(c, displayTitle(g), x, h * .421f, width, h * .26f, 40, 3, ink, display);
        text(c, g.source + g.release(), x, h * .59f, 15, width, ink, black, true);
        String by = info.id > 0 ? "ScreenScraper · " + info.title : g.author;
        String loc = by + g.locale();
        text(c, loc.startsWith("  ·  ") ? loc.substring(5) : loc, x, h * .661f, 13, width, soft, bold, true);
        String summary = info.text.isEmpty() ? g.description : info.text;
        if (!summary.isEmpty())
            lines(c, summary, x, h * .801f, width, h * .18f, 14, 3, ink, body);
        if (!g.file.isEmpty())
            text(c, g.file + Main.size(g.bytes), x, h * .935f, 12, width, soft, bold, true);
        String state = m.local.contains(g.key()) ? "Op apparaat"
                : g.available() && g.ref == null && !g.unsupported() ? "TorBox controleren"
                                                 : g.status();
        pill(c, nx - 87, h * .922f - 15, 174, 30, 16, 0xee222c44);
        icon(c, "box", nx - 70, h * .922f, 16, MINT);
        text(c, state, nx + 9, h * .922f, 13, 142, WHITE, bold, true);
        if (m.stars.contains(g.key()))
            icon(c, "liked", w - 25, 24, 22, 0xffff4883);
    }
}
