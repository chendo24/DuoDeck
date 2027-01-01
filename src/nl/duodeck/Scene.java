package nl.duodeck;
import static nl.duodeck.Catalog.Game;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.*;

/** Shared drawing: verified game images on squared paper, never substitute art by title. */
final class Scene {
    static final int NAVY = 0xff151a35, MUTED = 0xff434b72, GOLD = Papier.GOUD, OK = Papier.GOED, WHITE = Color.WHITE;
    // The artwork palette stays fixed. Only surfaces, type and controls follow the theme.
    static boolean night;
    static int SEA = Papier.accent;
    static int ink = NAVY, soft = MUTED, panel = Papier.papier, tint = Papier.accentTekst;
    static boolean dark(int mode, android.content.res.Configuration config) {
        return mode == 1
                || mode == 2
                && (config.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    static void theme(boolean dark) {
        night = dark;
        Papier.thema(dark);
        SEA = Papier.accent;
        ink = Papier.inkt;
        soft = Papier.inkt2;
        panel = Papier.papier;
        tint = Papier.accentTekst;
    }
    /** The shop's own mark, the same as the app icon: Dop comes up from behind a handheld, with a cap in the owner's ink. */
    static void shopLogo(Canvas c, float cx, float cy, float size) {
        Papier.prent(c, "logo", cx, cy, size, Papier.inkt, Papier.accent, 0xfffcfdfe);
    }
    static final int[] colors = {0xffd91e2a, 0xff1d6fe2, 0xff0f9d6e, 0xff6c5ce7, 0xffea580c, 0xff009ac7,
            0xffc93384, 0xff2b8a57, 0xff5342b8, 0xffd97706, 0xff0066b2, 0xff475569};
    static Typeface body, bold, black, display, pixel;

    static final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    static void fonts(Context c) {
        if (body != null)
            return;
        body = Typeface.createFromAsset(c.getAssets(), "schrift-tekst.ttf");
        bold = Typeface.createFromAsset(c.getAssets(), "schrift-knop.ttf");
        black = Typeface.createFromAsset(c.getAssets(), "schrift-titel.ttf");
        display = black;
        pixel = black;
    }
    static void load(Main m) {
        fonts(m);
        ConsoleIcons.init(m);
        tekenaar = android.os.Looper.getMainLooper().getThread();
        Papier.laad(m);
    }
    static int systemColor(String system) {
        if (system == null || system.isEmpty())
            return SEA;
        switch (system) {
            case "GB":
                return 0xff2b8a57;
            case "GBC":
                return 0xffc93384;
            case "GBA":
                return 0xff5b4fcf;
            case "DS":
                return 0xffd91e2a;
            case "3DS":
                return 0xffe02438;
            case "Switch":
            case "Switch2":
                return 0xffe60012;
            case "VB":
                return 0xffb91c1c;
            case "NES":
            case "FDS":
                return 0xffc81d25;
            case "SNES":
                return 0xff6c5ce7;
            case "N64":
                return 0xff1d6fe2;
            case "GC":
                return 0xff5342b8;
            case "Wii":
                return 0xff009ac7;
            case "WiiU":
                return 0xff0093d0;
            case "PS1":
                return 0xff4a69bd;
            case "PS2":
                return 0xff1c5bd6;
            case "PS3":
                return 0xff2563eb;
            case "PS4":
            case "PS5":
                return 0xff00439c;
            case "PSP":
                return 0xff2f55a4;
            case "Vita":
                return 0xff0ea5e9;
            case "MD":
            case "SMS":
            case "CD":
            case "32X":
            case "Saturn":
                return 0xff0066b2;
            case "GG":
                return 0xff2563eb;
            case "DC":
                return 0xffea580c;
            case "Xbox":
            case "X360":
                return 0xff107c10;
            case "PCE":
            case "PCECD":
            case "TG16":
                return 0xffdc4c2e;
            case "NGP":
            case "NGPC":
            case "NeoGeo":
            case "MAME":
            case "FBNeo":
            case "Arcade":
                return 0xffd97706;
            case "Atari":
            case "Atari2600":
            case "Atari5200":
            case "Atari7800":
            case "2600":
            case "7800":
            case "Lynx":
            case "Jaguar":
                return 0xffc2410c;
            case "WS":
            case "WSC":
                return 0xff0d9488;
            case "MSX":
            case "MSX2":
            case "C64":
            case "Amiga":
            case "DOS":
            case "ScummVM":
                return 0xff475569;
            default:
                return colors[Math.floorMod(system.hashCode(), colors.length)];
        }
    }
    static String shortCode(String system) {
        if (system == null || system.isEmpty())
            return "ROM";
        switch (system) {
            case "Switch":
                return "NSW";
            case "Switch2":
                return "SW2";
            case "WiiU":
                return "WIIU";
            case "Saturn":
                return "SAT";
            case "NeoGeo":
                return "NEO";
            case "Arcade":
                return "ARC";
            case "Model2":
                return "MDL2";
            case "Model3":
                return "MDL3";
            case "BBCMicro":
                return "BBC";
            case "Overig":
                return "ROM";
            case "Atari2600":
            case "A2600":
                return "2600";
            case "Atari5200":
            case "A5200":
                return "5200";
            case "Atari7800":
            case "A7800":
                return "7800";
            case "Xbox360":
                return "X360";
            case "MegaCD":
                return "MCD";
            case "PCECD":
                return "PCCD";
            case "Jaguar":
                return "JAG";
            case "AtariST":
                return "ST";
            case "ScummVM":
                return "SCUM";
            case "Amiga":
                return "AMIG";
            default:
                String kort = codes.get(system);
                if (kort != null)
                    return kort;
                String ascii = system.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
                kort = ascii.isEmpty() ? "ROM" : ascii.length() > 4 ? ascii.substring(0, 4) : ascii;
                codes.put(system, kort);
                return kort;
        }
    }
    static int mix(int from, int to, float part) {
        return Color.rgb((int) (Color.red(from) * (1 - part) + Color.red(to) * part),
                (int) (Color.green(from) * (1 - part) + Color.green(to) * part),
                (int) (Color.blue(from) * (1 - part) + Color.blue(to) * part));
    }
    static float consoleTagWidth(String system, float h) {
        String code = shortCode(system);
        TextPaint t = new TextPaint(1);
        t.setTypeface(pixel);
        t.setTextSize(h * .55f);
        return Math.max(h * 1.45f, t.measureText(code) + h * .76f);
    }
    static float consoleTag(Canvas c, String system, float x, float y, float h) {
        float w = consoleTagWidth(system, h);
        int col = systemColor(system);
        Papier.vlak(c, x, y, x + w, y + h, h * .28f, fill(Papier.rand));
        float px = Papier.px(c);
        Papier.vlak(c, x + px, y + px, x + w - px, y + h - px, h * .2f, fill(col));
        text(c, shortCode(system), x + w / 2, y + h / 2, h * .62f, w - 4, Papier.op(col), pixel, true);
        return w;
    }
    private static final android.util.LruCache<String, String> cijfers = new android.util.LruCache<>(256), codes = new android.util.LruCache<>(256);
    static String formatBadgeScore(String raw) {
        if (raw == null || raw.isEmpty())
            return "";
        String s = cijfers.get(raw);
        if (s == null)
            cijfers.put(raw, s = cijfer(raw));
        return s;
    }
    private static String cijfer(String raw) {
        String clean = raw.trim().replace(',', '.');
        try {
            double v = Double.parseDouble(clean);
            if (v <= 0 || v > 10)
                return "";
            return String.format(Locale.US, "%.1f", v);
        } catch (NumberFormatException ignored) {
            return clean.matches("[0-9.]{1,4}") ? clean : "";
        }
    }
    /** Stand-in where a cover is still missing: the console itself, in pixels. */
    static void cartridge(Canvas c, String system, float cx, float cy, float size) {
        if (!Papier.console(c, system, cx, cy, size))
            text(c, shortCode(system), cx, cy, size * .4f, size * 1.5f, ink, pixel, true);
    }
    static void lines(Canvas c, String name, float x, float y, float max, float height, float size, int count,
            int color, Typeface face) {
        TextPaint t = new TextPaint(1);
        t.setColor(color);
        t.setTypeface(face);
        android.text.StaticLayout block;
        float min = size * .63f;
        t.setTextSize(size);
        for (String word : name.split("\\s+"))
            if (!word.isEmpty()) {
                float measured = t.measureText(word);
                if (measured > max - 1)
                    size = Math.max(min, Math.min(size, t.getTextSize() * (max - 1) / measured));
            }
        do {
            t.setTextSize(size);
            block = android.text.StaticLayout.Builder
                            .obtain(name, 0, name.length(), t, (int) Math.max(max, 1))
                            .setAlignment(android.text.Layout.Alignment.ALIGN_CENTER)
                            .setIncludePad(false)
                            .setMaxLines(count)
                            .setEllipsize(TextUtils.TruncateAt.END)
                            .build();
            if (block.getHeight() <= height && block.getEllipsisCount(block.getLineCount() - 1) == 0)
                break;
            size *= .92f;
        } while (size > min);
        c.save();
        c.translate(x - max / 2, y - block.getHeight() / 2f);
        block.draw(c);
        c.restore();
    }
    static RectF fit(Bitmap b, RectF box) {
        float s = Math.min(box.width() / b.getWidth(), box.height() / b.getHeight());
        RectF r = new RectF(box.centerX(), box.centerY(), box.centerX(), box.centerY());
        r.inset(-s * b.getWidth() / 2, -s * b.getHeight() / 2);
        return r;
    }
    static RectF fillCrop(Bitmap b, RectF box) {
        float s = Math.max(box.width() / b.getWidth(), box.height() / b.getHeight());
        RectF r = new RectF(box.centerX(), box.centerY(), box.centerX(), box.centerY());
        r.inset(-s * b.getWidth() / 2, -s * b.getHeight() / 2);
        return r;
    }
    /** Pixels that fill in one after another while a picture is on its way. */
    static void shimmer(Canvas c, RectF box) {
        if (!Motion.enabled())
            return;
        float px = Papier.px(c) * 2;
        int kol = Math.max(1, (int) (box.width() / px)), rij = Math.max(1, (int) (box.height() / px));
        int stap = (int) (android.os.SystemClock.uptimeMillis() / 60 % (kol + rij + 8));
        Paint p = fill((night ? 0x50 : 0x70) << 24 | Papier.accent & 0xffffff);
        for (int d = 0; d < 4; d++)
            for (int y = 0; y < rij; y++) {
                int x = stap - d * 2 - y;
                if (x >= 0 && x < kol && ((x * 7 + y * 13) & 3) != d)
                    c.drawRect(box.left + x * px, box.top + y * px, box.left + (x + 1) * px, box.top + (y + 1) * px, p);
            }
    }
    /** A cover standing on squared paper; its full shape is always visible. */
    static void drawArt(Canvas c, Bitmap cover, Bitmap ambient, String system, RectF bay,
            float insetFrac, int alpha, boolean loading, boolean bottomScrim) {
        c.save();
        c.clipRect(bay);
        c.drawRect(bay, Papier.ruitjes(c, mix(Papier.kaart, systemColor(system), .16f),
                mix(Papier.kaart, systemColor(system), .28f), mix(Papier.kaart, systemColor(system), .4f), 0, bay.left, bay.top));
        if (cover == null) {
            if (loading)
                shimmer(c, bay);
            cartridge(c, system, bay.centerX(), bay.centerY(), Math.min(bay.width(), bay.height()) * .72f);
            c.restore();
            return;
        }
        float cw = cover.getWidth(), ch = cover.getHeight(), px = Papier.px(c);
        float verschil = Math.max(cw / ch / (bay.width() / bay.height()), bay.width() / bay.height() / (cw / ch));
        Paint verf = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        verf.setAlpha(alpha);
        if (verschil <= 1.06f)
            c.drawBitmap(cover, null, fillCrop(cover, bay), verf);
        else {
            float in = Math.max(px, Math.min(bay.width(), bay.height()) * insetFrac);
            RectF plek = new RectF(bay.left + in, bay.top + in, bay.right - in - px, bay.bottom - in - px);
            RectF foto = fit(cover, plek);
            if (alpha > 40)
                c.drawRect(foto.left + px, foto.top + px, foto.right + px, foto.bottom + px, fill(0x66101533));
            c.drawBitmap(cover, null, foto, verf);
        }
        c.restore();
    }
    static void text(Canvas c, String label, float x, float y, float size, float width, int color,
            Typeface font, boolean center) {
        TextPaint t = tekent() ? pen : new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(font);
        float scherp = scherp(c, size, font);
        t.setTextSize(scherp);
        t.setColor(color);
        t.setTextAlign(Paint.Align.LEFT);
        float lang = t.measureText(label);
        if (scherp > size && lang > width) {
            t.setTextSize(size);
            lang = t.measureText(label);
        }
        // only what does not fit has to be shortened
        String s = lang <= Math.max(1, width) ? label : TextUtils.ellipsize(label, t, Math.max(1, width), TextUtils.TruncateAt.END).toString();
        t.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
        c.drawText(s, x, y - (t.ascent() + t.descent()) * .5f, t);
    }
    /** Width of a word the way text() writes it. */
    static float breed(String tekst, float maat, Typeface letter) {
        TextPaint t = tekent() ? pen : new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
        t.setTypeface(letter);
        t.setTextSize(maat);
        return t.measureText(tekst);
    }
    /** The nearest size at which the strokes of a pixel letter are whole screen pixels, if that is close by. */
    static float scherp(Canvas c, float maat, Typeface font) {
        float streep = (font == body ? .064f : .14f) * maat * Papier.schaal(c), heel = Math.round(streep), k = heel / streep;
        return heel >= 1 && k > .93f && k < 1.08f ? maat * k : maat;
    }
    /** Only this thread shares its paint; scenery and covers are also drawn on others. */
    private static Thread tekenaar;
    private static final android.util.SparseArray<Paint> verven = new android.util.SparseArray<>();
    private static final TextPaint pen = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
    static boolean tekent() {
        return Thread.currentThread() == tekenaar;
    }
    /** Plain paint of one colour. It is shared, so nobody may change it: whoever wants another colour asks again. */
    static Paint fill(int col) {
        Paint p = tekent() ? verven.get(col) : null;
        if (p != null)
            return p;
        p = new Paint(1);
        p.setColor(col);
        if (tekent()) {
            if (verven.size() > 200)
                verven.clear();
            verven.put(col, p);
        }
        return p;
    }

    private static final java.util.regex.Pattern SUFFIX =
            java.util.regex.Pattern.compile("(?i)([- ](3ds|nds|ds)( port)?| portable)$");
    // A real release can end in “DS” or “3DS”. Only hide obvious file-style suffixes.
    private static final java.util.regex.Pattern STAART_3DS = java.util.regex.Pattern.compile("(?i)[_-]+3ds$"),
                                                 STAART_DS = java.util.regex.Pattern.compile("(?i)[_-]+(?:n?ds)$");
    private static final java.util.regex.Pattern DOWNLOAD_LABEL = java.util.regex.Pattern.compile(
            "(?i)\\s+(?:roms?|iso)\\s+(.{1,60}?)\\s+download\\s*$");
    static String displayTitle(Game g) {
        String title = g.title;
        // Only a provider's presentation suffix with the exact same platform.
        // Leave titles, files, release matching and saved favourites unchanged.
        if (title.length() > 14 && title.regionMatches(true, title.length() - 8, "download", 0, 8)) {
            java.util.regex.Matcher m = DOWNLOAD_LABEL.matcher(title);
            if (m.find() && m.start() > 0 && g.system.equals(Systems.canonical(m.group(1))))
                title = title.substring(0, m.start());
        }
        java.util.regex.Pattern suffix = g.system.equals("3DS") ? STAART_3DS : g.system.equals("DS") ? STAART_DS : null;
        if (suffix != null) {
            String shortened = suffix.matcher(title).replaceFirst("");
            if (!shortened.isEmpty())
                return shortened;
        }
        return title;
    }
    static String compactName(String title) {
        return SUFFIX.matcher(title).replaceFirst("");
    }
    static void cover(Canvas c, Game g, RectF dst, float radius) {
        Bitmap b = Media.get(g);
        if (b == null)
            b = Doos.hoes(g);
        float px = Papier.px(c);
        RectF r = fit(b, new RectF(dst.left, dst.top, dst.right - px * 2, dst.bottom - px * 2));
        c.drawRect(r.left + px * 2, r.top + px * 2, r.right + px * 2, r.bottom + px * 2, fill(Papier.schaduw));
        c.drawBitmap(b, null, r, bitmapPaint);
        Papier.rand(c, r, 0, px, Papier.rand);
    }
    /**
     * Pixel picture by name. The colour is that of the outline; on paper the inside takes the owner's
     * ink, on a coloured button it stays light.
     */
    static void icon(Canvas c, String key, float x, float y, float width, int color) {
        if (FolderArt.icon(key)) {
            FolderArt.draw(c, key, x, y, width);
            return;
        }
        if (key.equals("heart")) {
            // only an outline, whatever lies under it: an empty heart must never look filled
            Papier.prent(c, key, x, y, width, color, 0, 0);
            return;
        }
        if (key.startsWith("badge:")) {
            String initials = key.substring(6);
            text(c, initials, x, y, width * (initials.length() == 3 ? .6f : .74f), width * 1.42f, color, pixel, true);
            return;
        }
        if (key.startsWith("sys:")) {
            String sysCode = key.substring(4);
            if (Papier.console(c, sysCode, x, y, width * 1.32f))
                return;
            String code = shortCode(sysCode);
            float size = code.length() >= 4 ? .44f : code.length() == 3 ? .54f : .66f;
            text(c, code, x, y, width * size, width * 1.44f, color, pixel, true);
            return;
        }
        if (key.equals("dop")) {
            Dop.klein(c, Dop.RUST, 0, x, y + width / 2, width, false);
            return;
        }
        String prent = Papier.heeft(key) ? key : "pad";
        boolean papier = color == Papier.inkt || color == Papier.inkt2 || color == Papier.rand;
        int vul, wit;
        if (key.equals("liked")) {
            vul = papier ? Papier.accent : color == Papier.opAccent ? WHITE : color;
            wit = vul;
            color = papier ? color : color == Papier.opAccent ? color : Papier.inkt;
        } else if (papier) {
            vul = Papier.accent;
            wit = night ? Papier.zacht : WHITE;
        } else {
            boolean donker = Papier.licht(color) < .35;
            vul = donker ? 0xd0ffffff : mix(color, 0xff10142a, .55f);
            wit = donker ? 0xffffffff : mix(color, 0xff10142a, .75f);
        }
        Papier.prent(c, prent, x, y, width, color, vul, wit);
    }
    static void viewToggle(Canvas c, RectF box, boolean list, boolean onHeader) {
        viewToggle(c, box, list ? 1f : 0f, onHeader);
    }
    static void viewToggle(Canvas c, RectF box, float pos, boolean onHeader) {
        float t = Math.max(0f, Math.min(1f, pos)), px = Papier.px(c), half = box.width() / 2, r = box.height() * .28f;
        Papier.kaart(c, box, r, Papier.kaart, Papier.rand, 1);
        RectF blok = new RectF(box.left + px + t * (half - px), box.top + px, box.left + half + t * (half - px), box.bottom - px);
        Papier.vlak(c, blok, Math.max(0, r - px), Papier.strook);
        float maat = Math.min(16, box.height() * .62f);
        icon(c, "grid", box.left + half * .5f, box.centerY(), maat, t < .5f ? Papier.strookTekst : Papier.inkt);
        icon(c, "list", box.left + half * 1.5f, box.centerY(), maat, t < .5f ? Papier.inkt : Papier.strookTekst);
    }
    /** One row of the list. The chosen row is written in negative, so it needs no second marker. */
    static void listCard(Canvas c, Main m, Game g, RectF frame, boolean hot, boolean available) {
        float h = frame.height(), px = Papier.px(c), r = Math.min(8f, h * .16f);
        int tekst = hot ? Papier.strookTekst : Papier.inkt, bij = hot ? mix(Papier.strookTekst, Papier.strook, .28f) : Papier.inkt2;
        Papier.kaart(c, frame, r, hot ? Papier.strook : Papier.kaart, Papier.rand, hot ? 2 : 1);
        float pad = px * 2, artS = h - pad * 2;
        RectF art = new RectF(frame.left + pad, frame.top + pad, frame.left + pad + artS, frame.bottom - pad);
        drawArt(c, Media.get(g), null, g.system, art, .04f, Media.alpha(g), Media.loading(g), false);
        float rechts = frame.right - h * .22f, midden = frame.centerY(), textX = art.right + h * .2f;
        boolean bewaard = m.stars.contains(g.key());
        // the other page already tells everything about the chosen game: here only its name and the keys
        boolean elders = (hot || g == m.game() && m.focus < 0 && m.topFocus < 0)
                && (m.dual() || m.primary != null && m.primary.solo.podium());
        if (hot && m.controls.pad) {
            float t = h * .42f;
            rechts -= Papier.toets(c, "A", rechts - t / 2, midden, t, false) + h * .14f;
            if (elders) {
                String y = m.controls.favLabel();
                float w = Papier.toetsBreed(y, t * .86f);
                Papier.toets(c, y, rechts - w / 2, midden, t * .86f, false);
                rechts -= w + h * .05f;
                icon(c, bewaard ? "liked" : "heart", rechts - h * .16f, midden, h * .32f, Papier.strookTekst);
                rechts -= h * .40f;
            }
        }
        if (elders) {
            android.text.StaticLayout naam = regels(displayTitle(g), tekst, Math.max(40f, rechts - textX - 4f), h * .33f, h * .86f);
            c.save();
            c.translate(textX, midden - naam.getHeight() / 2f);
            naam.draw(c);
            c.restore();
            return;
        }
        String rawScore = Main.scoreOf(g);
        String score = !rawScore.isEmpty() ? formatBadgeScore(rawScore) : "";
        if (!score.isEmpty()) {
            float sh = h * .38f, sw = Papier.etiketBreed("star", score, sh);
            Papier.etiket(c, "star", score, rechts - sw, midden, sh, Papier.GOUD, 0xff10142a, sw);
            rechts -= sw + h * .12f;
        }
        if (m.isOwned(g)) {
            icon(c, "check", rechts - h * .17f, midden, h * .34f, hot ? Papier.strookTekst : Papier.GOED);
            rechts -= h * .46f;
        }
        // on the page with favourites every row would carry the same heart
        if (bewaard && !"★".equals(m.filter)) {
            icon(c, "liked", rechts - h * .17f, midden, h * .34f, hot ? Papier.strookTekst : Papier.inkt);
            rechts -= h * .46f;
        }
        float textW = Math.max(40f, rechts - textX - 4f);
        android.text.StaticLayout naam = regels(displayTitle(g), tekst, textW, h * .33f, h * .62f);
        float bijH = h * .28f, kop = frame.top + (h - naam.getHeight() - bijH - px) / 2;
        c.save();
        c.translate(textX, kop);
        naam.draw(c);
        c.restore();
        String sz = g.bytes > 0 ? Main.maat(g.bytes) : "";
        String rawDate = Main.dateOf(g);
        String jaar = rawDate.length() >= 4 ? rawDate.substring(0, 4) : "";
        String regio = g.region.equals("—") ? "" : g.region;
        float subY = kop + naam.getHeight() + px + bijH / 2, maat = Math.min(16, h * .26f), ix = textX;
        TextPaint t = new TextPaint(1);
        t.setTypeface(bold);
        t.setTextSize(maat * 1.05f);
        // the picture already names the console, so the line says what the picture cannot
        // below a name of two lines the picture stays inside its own line, clear of the edge of the card
        if (Papier.console(c, g.system, textX + maat * .62f, subY, naam.getLineCount() > 1 ? Math.min(bijH, maat * 1.24f) : maat * 1.24f))
            ix += maat * 1.6f;
        else {
            String code = shortCode(g.system) + "  ";
            text(c, code, ix, subY, maat, textX + textW - ix, bij, bold, false);
            ix += t.measureText(code);
        }
        String regel = "";
        if (!available && g.guide && m.browser.here())
            regel = "Titellijst";
        else
            // the size is what you choose by: the year goes first, then the region
            for (String[] delen : new String[][] {{regio, jaar, sz}, {regio, sz}, {sz}}) {
                StringBuilder q = new StringBuilder();
                for (String deel : delen)
                    if (!deel.isEmpty())
                        q.append(q.length() == 0 ? "" : " · ").append(deel);
                regel = q.toString();
                if (t.measureText(regel) <= textX + textW - ix)
                    break;
            }
        if (regel.isEmpty())
            regel = !regio.isEmpty() ? regio : !jaar.isEmpty() ? jaar : Systems.label(g.system);
        text(c, regel, ix, subY, maat, textX + textW - ix, bij, bold, false);
    }
    private static final android.util.LruCache<String, android.text.StaticLayout> namen = new android.util.LruCache<>(80);
    /** A title for one row in one of two sizes: large on one line, or a little smaller on two. */
    private static android.text.StaticLayout regels(String naam, int kleur, float breed, float maat, float hoog) {
        String id = kleur + "/" + (int) breed + "/" + (int) (maat * 10) + "/" + (int) hoog + "/" + naam;
        android.text.StaticLayout uit = namen.get(id);
        if (uit != null)
            return uit;
        TextPaint t = new TextPaint(TextPaint.ANTI_ALIAS_FLAG | TextPaint.SUBPIXEL_TEXT_FLAG);
        t.setColor(kleur);
        t.setTypeface(display);
        t.setTextSize(maat);
        int regels = 1;
        if (t.measureText(naam) > breed - 1) {
            regels = 2;
            t.setTextSize(Math.max(11, Math.min(maat, hoog / 2.6f)));
        }
        // two parts of one series often differ only at the end, so the end has to be there
        while (true) {
            uit = android.text.StaticLayout.Builder.obtain(naam, 0, naam.length(), t, Math.max(1, (int) Math.ceil(breed)))
                          .setIncludePad(false).setMaxLines(regels).setEllipsize(TextUtils.TruncateAt.END).build();
            if (uit.getEllipsisCount(uit.getLineCount() - 1) == 0 || t.getTextSize() <= 13)
                break;
            t.setTextSize(Math.max(13, t.getTextSize() - 1));
        }
        namen.put(id, uit);
        return uit;
    }
}
