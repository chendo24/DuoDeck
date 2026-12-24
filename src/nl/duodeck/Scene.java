package nl.duodeck;
import static nl.duodeck.Catalog.Game;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.io.*;
import java.util.*;

/** Render verified game images or retro cartridge fallbacks, never substitute art by title. */
final class Scene {
    // Retro flagship store palette: warm SNES/Game Boy ceramic light, arcade obsidian OLED dark, eShop crimson.
    static final int NAVY = 0xff0f172a, MUTED = 0xff5a667a, SEA = 0xffe60012, MINT = 0xffff4554,
                     GOLD = 0xfff59e0b, OK = 0xff0f9d6e, WHITE = Color.WHITE;
    // The artwork palette stays fixed. Only surfaces, type and controls follow the theme.
    static boolean night;
    static int ink = NAVY, soft = MUTED, panel = 0xfff3f0e8, surface = WHITE, tint = SEA,
               button = 0xffe6e1d5, border = 0xffd8d2c4;
    static boolean dark(int mode, android.content.res.Configuration config) {
        return mode == 1
                || mode == 2
                && (config.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    static void theme(boolean dark) {
        night = dark;
        ink = dark ? 0xfff4f6fb : NAVY;
        soft = dark ? 0xff94a3b8 : MUTED;
        panel = dark ? 0xff090c14 : 0xfff3f0e8;
        surface = dark ? 0xff141b2b : WHITE;
        tint = dark ? 0xffff3b4e : SEA;
        button = dark ? 0xff1e273c : 0xffe6e1d5;
        border = dark ? 0xff26324b : 0xffd8d2c4;
    }
    static void scanlines(Canvas c, float x, float y, float w, float h, float step, int color) {
        Paint p = new Paint();
        p.setColor(color);
        p.setStrokeWidth(1f);
        for (float yy = y + step; yy < y + h; yy += step)
            c.drawLine(x, yy, x + w, yy, p);
    }
    static void famicomStripe(Canvas c, float x, float y, float w, float h) {
        int[] cols = {0xffe60012, 0xfff59e0b, 0xff0f9d6e, 0xff1d6fe2};
        float seg = w / 4f;
        for (int i = 0; i < 4; i++)
            c.drawRect(x + i * seg, y, x + (i == 3 ? w : (i + 1) * seg + .5f), y + h, fill(cols[i]));
    }
    /** Draws DuoShop's signature retro eShop shopping bag logo (matching the adaptive launcher icon). */
    static void shopLogo(Canvas c, float cx, float cy, float size) {
        float half = size * .5f;
        float r = size * .26f;
        RectF badge = new RectF(cx - half, cy - half, cx + half, cy + half);
        c.drawRoundRect(badge, r, r, gradient(badge.left, badge.top, badge.right, badge.bottom, 0xffff2638, 0xffb80010));
        stroke(c, badge, r, Math.max(1f, size * .038f), 0x44ffffff);

        // Curved white shopping bag handle arch
        Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
        handle.setStyle(Paint.Style.STROKE);
        handle.setStrokeWidth(Math.max(1.4f, size * .078f));
        handle.setStrokeCap(Paint.Cap.ROUND);
        handle.setColor(WHITE);
        RectF arch = new RectF(cx - size * .17f, cy - size * .37f, cx + size * .17f, cy - size * .05f);
        c.drawArc(arch, 180f, 180f, false, handle);

        // Ceramic-white shopping bag body
        RectF bag = new RectF(cx - size * .32f, cy - size * .19f, cx + size * .32f, cy + size * .35f);
        c.drawRoundRect(bag, size * .10f, size * .10f, fill(0xfffffdf9));

        // Handle anchor grommets
        float gy = cy - size * .09f;
        float gr = Math.max(1f, size * .038f);
        c.drawCircle(cx - size * .16f, gy, gr, fill(SEA));
        c.drawCircle(cx + size * .16f, gy, gr, fill(SEA));

        // Left mini retro D-pad
        float dx = cx - size * .135f, dy = cy + size * .125f, arm = size * .115f, thick = size * .045f;
        c.drawRoundRect(dx - arm, dy - thick, dx + arm, dy + thick, thick * .5f, thick * .5f, fill(0xff141b2b));
        c.drawRoundRect(dx - thick, dy - arm, dx + thick, dy + arm, thick * .5f, thick * .5f, fill(0xff141b2b));

        // Right Super Famicom 4-color button diamond
        float bx = cx + size * .145f, by = cy + size * .125f, step = size * .076f, dot = Math.max(1.1f, size * .042f);
        c.drawCircle(bx, by - step, dot, fill(0xff1d6fe2)); // top blue
        c.drawCircle(bx - step, by, dot, fill(0xff0f9d6e)); // left green
        c.drawCircle(bx + step, by, dot, fill(0xffe60012)); // right red
        c.drawCircle(bx, by + step, dot, fill(0xfff59e0b)); // bottom gold
    }
    static final int[] colors = {0xffd91e2a, 0xff1d6fe2, 0xff0f9d6e, 0xff6c5ce7, 0xffea580c, 0xff009ac7,
            0xffc93384, 0xff2b8a57, 0xff5342b8, 0xffd97706, 0xff0066b2, 0xff475569};
    static Typeface body, bold, black, display, pixel;

    static final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    static void fonts(Context c) {
        if (body != null)
            return;
        body = Typeface.createFromAsset(c.getAssets(), "chakrapetch-medium.ttf");
        bold = Typeface.createFromAsset(c.getAssets(), "chakrapetch-semibold.ttf");
        black = Typeface.createFromAsset(c.getAssets(), "chakrapetch-bold.ttf");
        display = black;
        pixel = black;
    }
    static void load(Main m) {
        fonts(m);
        ConsoleIcons.init(m);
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
                String ascii = system.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
                if (ascii.isEmpty())
                    return "ROM";
                return ascii.length() > 4 ? ascii.substring(0, 4) : ascii;
        }
    }
    static int accent(Game g) {
        return g == null ? SEA : systemColor(g.system);
    }
    static int mix(int from, int to, float part) {
        return Color.rgb((int) (Color.red(from) * (1 - part) + Color.red(to) * part),
                (int) (Color.green(from) * (1 - part) + Color.green(to) * part),
                (int) (Color.blue(from) * (1 - part) + Color.blue(to) * part));
    }
    static void stroke(Canvas c, RectF r, float radius, float width, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawRoundRect(r, radius, radius, p);
    }
    static void starIcon(Canvas c, float x, float y, float r, int color) {
        Path p = new Path();
        for (int i = 0; i < 10; i++) {
            double ang = Math.toRadians(i * 36 - 90);
            float rad = i % 2 == 0 ? r : r * .46f;
            float px = x + (float) Math.cos(ang) * rad;
            float py = y + (float) Math.sin(ang) * rad;
            if (i == 0)
                p.moveTo(px, py);
            else
                p.lineTo(px, py);
        }
        p.close();
        c.drawPath(p, fill(color));
    }
    static float consoleTagWidth(String system, float h) {
        String code = shortCode(system);
        TextPaint t = new TextPaint(1);
        t.setTypeface(pixel);
        t.setTextSize(h * .55f);
        return Math.max(h * 1.45f, t.measureText(code) + h * .76f);
    }
    static float consoleTag(Canvas c, String system, float x, float y, float h) {
        String code = shortCode(system);
        float w = consoleTagWidth(system, h);
        RectF r = new RectF(x, y, x + w, y + h);
        int col = systemColor(system);
        shadow(c, r, h / 2, 1.2f, 0x38000000);
        c.drawRoundRect(r, h / 2, h / 2, fill(col));
        RectF rim = new RectF(r);
        rim.inset(.5f, .5f);
        stroke(c, rim, h / 2, 1f, 0x99ffffff);
        text(c, code, r.centerX(), r.centerY(), h * .55f, w - 4, WHITE, pixel, true);
        return w;
    }
    static void scoreChip(Canvas c, String rawScore, float right, float bottom, float h) {
        String score = formatBadgeScore(rawScore);
        if (score.isEmpty())
            return;
        TextPaint t = new TextPaint(1);
        t.setTypeface(pixel);
        t.setTextSize(h * .53f);
        float tw = t.measureText(score);
        float w = tw + h * 1.12f;
        RectF r = new RectF(right - w, bottom - h, right, bottom);
        c.drawRoundRect(r, h / 2, h / 2, fill(night ? 0xe61a2030 : 0xf2fffbeb));
        stroke(c, r, h / 2, .9f, night ? 0xffb45309 : 0xfff59e0b);
        starIcon(c, r.left + h * .46f, r.centerY(), h * .24f, GOLD);
        text(c, score, r.left + h * .78f + tw / 2, r.centerY(), h * .53f, tw + 2,
                night ? 0xfffcd34d : 0xff92400e, pixel, true);
    }
    static String formatBadgeScore(String raw) {
        if (raw == null || raw.isEmpty())
            return "";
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
    static void cartridge(Canvas c, String system, float cx, float cy, float size) {
        int col = systemColor(system);
        float w = size * .88f, h = size;
        RectF bodyRect = new RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
        shadow(c, bodyRect, size * .14f, size * .06f, 0x38000000);
        c.drawRoundRect(bodyRect, size * .14f, size * .14f,
                gradient(bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.bottom,
                        mix(col, WHITE, .14f), mix(col, NAVY, .22f)));
        // Top grip ridges
        for (int i = -2; i <= 2; i++) {
            float rx = cx + i * size * .11f;
            pill(c, rx - size * .025f, bodyRect.top + size * .08f, size * .05f, size * .11f,
                    size * .02f, 0x33000000);
        }
        // White cartridge label strip stamped with pixel system code
        RectF labelRect = new RectF(bodyRect.left + w * .12f, bodyRect.top + h * .28f,
                bodyRect.right - w * .12f, bodyRect.bottom - h * .18f);
        c.drawRoundRect(labelRect, size * .08f, size * .08f, fill(WHITE));
        pill(c, labelRect.left, labelRect.top, labelRect.width(), labelRect.height() * .24f,
                size * .04f, mix(col, WHITE, .08f));
        text(c, shortCode(system), labelRect.centerX(), labelRect.top + labelRect.height() * .64f,
                size * .20f, labelRect.width() - 4, NAVY, pixel, true);
        // Bottom notch
        pill(c, cx - w * .22f, bodyRect.bottom - size * .09f, w * .44f, size * .05f,
                size * .02f, 0x33000000);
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
    /** Subtle diagonal glass shimmer while artwork is actively downloading. */
    static void shimmer(Canvas c, RectF box) {
        if (!Motion.enabled())
            return;
        float phase = (android.os.SystemClock.uptimeMillis() % 1350L) / 1350f;
        float sweep = box.width() * 1.9f;
        float cx = box.left - box.width() * 0.45f + sweep * phase;
        float band = Math.max(18f, box.width() * 0.34f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(cx - band, box.top, cx + band, box.bottom,
                new int[] {0x00ffffff, 0x1cffffff, 0x00ffffff},
                new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(box, p);
    }
    /**
     * AAA store artwork stage: eliminates ugly flat letterbox sidebars across mixed box-art shapes.
     * Close aspect matches fill edge-to-edge; taller/wider boxes float on a creamy Gaussian-blurred
     * ambient cover backdrop with soft drop shadow, rounded corners and a subtle glass rim.
     */
    static void drawArt(Canvas c, Bitmap cover, Bitmap ambient, String system, RectF bay,
            float insetFrac, int alpha, boolean loading, boolean bottomScrim) {
        c.save();
        c.clipRect(bay);
        int tone = systemColor(system);
        // Base console-tinted dark stage (visible while fading in or on cartridge fallback)
        c.drawRect(bay, gradient(bay.left, bay.top, bay.right, bay.bottom,
                mix(0xff131b2e, tone, .34f), mix(0xff090d18, tone, .18f)));
        if (cover == null) {
            // Soft centered radial spotlight behind retro cartridge
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setShader(new RadialGradient(bay.centerX(), bay.centerY(),
                    Math.max(10f, Math.max(bay.width(), bay.height()) * .62f),
                    (0x38 << 24) | (mix(tone, WHITE, .22f) & 0x00ffffff), 0x00000000,
                    Shader.TileMode.CLAMP));
            c.drawRect(bay, glow);
            if (loading)
                shimmer(c, bay);
            cartridge(c, system, bay.centerX(), bay.centerY(),
                    Math.min(Math.min(bay.width(), bay.height()) * .72f, 44f));
            c.restore();
            return;
        }
        Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (alpha < 255)
            imgPaint.setAlpha(alpha);
        float cw = Math.max(1f, cover.getWidth()), ch = Math.max(1f, cover.getHeight());
        float bw = Math.max(1f, bay.width()), bh = Math.max(1f, bay.height());
        float ratioDiff = Math.max((cw / ch) / (bw / bh), (bw / bh) / (cw / ch));
        if (ratioDiff <= 1.12f) {
            // Virtually identical aspect ratio: crisp edge-to-edge full-bleed cover with zero text cropped!
            RectF dst = fillCrop(cover, bay);
            c.drawBitmap(cover, null, dst, imgPaint);
            // Subtle top specular sheen so cover feels glossy and crisp
            c.drawRect(bay.left, bay.top, bay.right, bay.top + bh * .20f,
                    gradient(0, bay.top, 0, bay.top + bh * .20f, 0x22ffffff, 0x00ffffff));
        } else {
            // Layer 1: Creamy full-bleed Gaussian-blurred ambient cover bokeh backdrop
            Bitmap bg = ambient != null ? ambient : cover;
            RectF bgDst = fillCrop(bg, bay);
            c.drawBitmap(bg, null, bgDst, imgPaint);
            // Layer 2: Soft atmospheric depth scrim so the crisp box art leaps forward
            c.drawRect(bay, gradient(0, bay.top, 0, bay.bottom, 0x36080c16, 0x6c080c16));
            // Layer 3: Crisp floating full box art with rounded corners, soft shadow and glass rim
            float padX = Math.max(4.5f, bw * Math.max(insetFrac, .052f));
            float padY = Math.max(4.5f, bh * Math.max(insetFrac, .056f));
            RectF inner = new RectF(bay.left + padX, bay.top + padY, bay.right - padX, bay.bottom - padY);
            RectF photo = fit(cover, inner);
            float artR = Math.max(3.5f, Math.min(7.5f, Math.min(photo.width(), photo.height()) * .085f));
            if (alpha > 40)
                shadow(c, photo, artR, Math.max(1.8f, bh * .026f),
                        (Math.round(0x88 * (alpha / 255f)) << 24));
            c.save();
            Path artClip = new Path();
            artClip.addRoundRect(photo, artR, artR, Path.Direction.CW);
            c.clipPath(artClip);
            c.drawBitmap(cover, null, photo, imgPaint);
            // Subtle top glossy highlight on the game case itself
            c.drawRect(photo.left, photo.top, photo.right, photo.top + photo.height() * .16f,
                    gradient(0, photo.top, 0, photo.top + photo.height() * .16f, 0x26ffffff, 0x00ffffff));
            c.restore();
            stroke(c, photo, artR, .95f, (Math.round(0x52 * (alpha / 255f)) << 24) | 0x00ffffff);
        }
        if (bottomScrim) {
            float sh = Math.min(20f, bh * .24f);
            c.drawRect(bay.left, bay.bottom - sh, bay.right, bay.bottom,
                    gradient(0, bay.bottom - sh, 0, bay.bottom, 0x00080c16, 0x52080c16));
        }
        c.restore();
    }
    static void text(Canvas c, String label, float x, float y, float size, float width, int color,
            Typeface font, boolean center) {
        TextPaint t = new TextPaint(1);
        t.setTypeface(font);
        t.setTextSize(size);
        t.setColor(color);
        String s = TextUtils.ellipsize(label, t, Math.max(1, width), TextUtils.TruncateAt.END).toString();
        t.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
        c.drawText(s, x, y - (t.ascent() + t.descent()) * .5f, t);
    }
    static Paint fill(int col) {
        Paint p = new Paint(1);
        p.setColor(col);
        return p;
    }
    static Paint gradient(float x, float y, float x1, float y1, int a, int b) {
        Paint p = fill(WHITE);
        p.setShader(new LinearGradient(x, y, x1, y1, a, b, Shader.TileMode.CLAMP));
        return p;
    }
    static void pill(Canvas c, float x, float y, float w, float h, float r, int col) {
        c.drawRoundRect(x, y, x + w, y + h, r, r, fill(col));
    }
    static void shadow(Canvas c, RectF rect, float radius, float dy, int col) {
        Paint p = fill(col);
        for (int i = 4; i >= 1; i--) {
            float b = i * dy * .55f;
            p.setAlpha(Color.alpha(col) / 5);
            c.drawRoundRect(rect.left - b, rect.top + dy - b, rect.right + b, rect.bottom + dy + b,
                    radius + b, radius + b, p);
        }
    }
    static void spark(Canvas c, float x, float y, float r, int color) {
        Path s = new Path();
        s.moveTo(x, y - r);
        s.quadTo(x + r * .16f, y - r * .14f, x + r, y);
        s.quadTo(x + r * .16f, y + r * .14f, x, y + r);
        s.quadTo(x - r * .16f, y + r * .14f, x - r, y);
        s.quadTo(x - r * .16f, y - r * .14f, x, y - r);
        c.drawPath(s, fill(color));
    }

    private static final java.util.regex.Pattern SUFFIX =
            java.util.regex.Pattern.compile("(?i)([- ](3ds|nds|ds)( port)?| portable)$");
    static String displayTitle(Game g) {
        String title = g.title;
        String suffix = g.system.equals("3DS") ? "3ds" : g.system.equals("DS") ? "(?:n?ds)" : null;
        if (suffix != null) {
            String shortened = title.replaceFirst("(?i)[ _-]+" + suffix + "$", "");
            if (!shortened.isEmpty())
                return shortened;
        }
        return title;
    }
    static String compactName(String title) {
        return SUFFIX.matcher(title).replaceFirst("");
    }
    static void cover(Canvas c, Game g, RectF dst, float radius) {
        c.save();
        c.translate(dst.left, dst.top);
        c.scale(dst.width() / 100, dst.height() / 100);
        Path path = new Path();
        path.addRoundRect(0, 0, 100, 100, 20, 20, Path.Direction.CW);
        c.clipPath(path);
        Bitmap b = Media.get(g);
        if (b != null) {
            drawArt(c, b, Media.ambient(g), g.system, new RectF(0, 0, 100, 69), .055f,
                    Media.alpha(g), false, true);
            c.drawRect(0, 69, 100, 100, fill(surface));
            c.drawRect(0, 69, 100, 70.2f, fill(border));
            lines(c, displayTitle(g), 50, 84.5f, 86, 28, 13.5f, 2, ink, black);
        } else {
            drawArt(c, null, null, g.system, new RectF(0, 0, 100, 62), .06f, 255, Media.loading(g), false);
            c.drawRect(0, 62, 100, 100, fill(surface));
            c.drawRect(0, 62, 100, 63.2f, fill(border));
            lines(c, displayTitle(g), 50, 81, 86, 32, 13.5f, 2, ink, black);
        }
        c.restore();
    }
    static void icon(Canvas c, String key, float x, float y, float width, int color) {
        if (key.startsWith("badge:")) {
            String initials = key.substring(6);
            text(c, initials, x, y, width * (initials.length() == 3 ? .52f : .66f), width * 1.42f,
                    color, pixel, true);
            return;
        }
        if (key.startsWith("sys:")) {
            String sysCode = key.substring(4);
            if (ConsoleIcons.draw(c, sysCode, x, y, width * 1.32f))
                return;
            String code = shortCode(sysCode);
            float size = code.length() >= 4 ? .38f : code.length() == 3 ? .46f : .58f;
            text(c, code, x, y, width * size, width * 1.44f, color, pixel, true);
            return;
        }
        if (key.equals("star")) {
            starIcon(c, x, y, width * .46f, color);
            return;
        }
        c.save();
        c.translate(x - width / 2, y - width / 2);
        c.scale(width / 32, width / 32);
        Paint p = fill(color);
        p.setStrokeWidth(3.2f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.STROKE);
        Path a = new Path();
        switch (key) {
            case "moon":
                a.moveTo(20, 3);
                a.cubicTo(2, 0, 0, 26, 16, 28);
                a.cubicTo(23, 29, 28, 23, 29, 18);
                a.cubicTo(17, 24, 10, 9, 20, 3);
                a.close();
                c.drawPath(a, p);
                spark(c, 25, 8, 4, color);
                break;
            case "search":
                c.drawCircle(13.5f, 13.5f, 9, p);
                c.drawLine(20, 20, 28, 28, p);
                break;
            case "add":
                c.drawLine(5, 16, 27, 16, p);
                c.drawLine(16, 5, 16, 27, p);
                break;
            case "check":
                a.moveTo(5, 16);
                a.lineTo(13, 24);
                a.lineTo(27, 8);
                c.drawPath(a, p);
                break;
            case "download":
                c.drawLine(16, 4, 16, 20, p);
                c.drawLine(9, 14, 16, 21, p);
                c.drawLine(23, 14, 16, 21, p);
                c.drawLine(6, 27, 26, 27, p);
                break;
            case "menu":
                for (int i = 0; i < 3; i++) {
                    float k = 7 + i * 9, j = i == 1 ? 21 : 11;
                    c.drawLine(4, k, j - 3, k, p);
                    c.drawLine(j + 3, k, 28, k, p);
                    c.drawCircle(j, k, 3, p);
                }
                break;
            case "filter":
                // Crisp funnel icon strictly for Filter & Sorteren (distinct from Instellingen gear!)
                a.moveTo(4, 6);
                a.lineTo(28, 6);
                a.lineTo(19, 16.5f);
                a.lineTo(19, 25);
                a.lineTo(13, 27.5f);
                a.lineTo(13, 16.5f);
                a.close();
                c.drawPath(a, p);
                break;
            case "settings":
                // Clean 8-tooth console settings cog icon (distinct from Filter funnel!)
                c.drawCircle(16, 16, 4.6f, p);
                c.drawCircle(16, 16, 9.5f, p);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4.0;
                    float x1 = 16f + (float) Math.cos(ang) * 9.5f;
                    float y1 = 16f + (float) Math.sin(ang) * 9.5f;
                    float x2 = 16f + (float) Math.cos(ang) * 13.0f;
                    float y2 = 16f + (float) Math.sin(ang) * 13.0f;
                    c.drawLine(x1, y1, x2, y2, p);
                }
                break;
            case "next":
                c.drawLine(12, 7, 21, 16, p);
                c.drawLine(21, 16, 12, 25, p);
                break;
            case "heart":
            case "liked":
                // Lush, rounded Material/Nintendo heart with symmetrical plump lobes & glossy highlight
                a.moveTo(16f, 27.6f);
                a.cubicTo(14.8f, 26.6f, 3.2f, 19.6f, 3.2f, 11.4f);
                a.cubicTo(3.2f, 6.4f, 7.1f, 3.4f, 11.4f, 3.4f);
                a.cubicTo(13.8f, 3.4f, 15.3f, 4.7f, 16f, 6.4f);
                a.cubicTo(16.7f, 4.7f, 18.2f, 3.4f, 20.6f, 3.4f);
                a.cubicTo(24.9f, 3.4f, 28.8f, 6.4f, 28.8f, 11.4f);
                a.cubicTo(28.8f, 19.6f, 17.2f, 26.6f, 16f, 27.6f);
                a.close();
                if (key.equals("liked")) {
                    p.setStyle(Paint.Style.FILL);
                    c.drawPath(a, p);
                    // Subtle glossy sheen dot on upper-left lobe
                    Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
                    shine.setColor(0x55ffffff);
                    shine.setStyle(Paint.Style.STROKE);
                    shine.setStrokeCap(Paint.Cap.ROUND);
                    shine.setStrokeWidth(2.2f);
                    Path arc = new Path();
                    arc.moveTo(7.4f, 10.6f);
                    arc.quadTo(7.8f, 7.2f, 11.0f, 6.7f);
                    c.drawPath(arc, shine);
                } else {
                    p.setStrokeWidth(2.8f);
                    c.drawPath(a, p);
                }
                break;
            case "sound":
                a.moveTo(5f, 12.5f);
                a.lineTo(10.5f, 12.5f);
                a.lineTo(17.5f, 6.5f);
                a.lineTo(17.5f, 25.5f);
                a.lineTo(10.5f, 19.5f);
                a.lineTo(5f, 19.5f);
                a.close();
                c.drawPath(a, p);
                c.drawArc(18.5f, 11f, 24.5f, 21f, -52f, 104f, false, p);
                c.drawArc(20.5f, 7f, 29f, 25f, -52f, 104f, false, p);
                break;
            case "folder":
                a.moveTo(3, 7);
                a.lineTo(12, 7);
                a.lineTo(16, 11);
                a.lineTo(29, 11);
                a.lineTo(29, 26);
                a.lineTo(3, 26);
                a.close();
                c.drawPath(a, p);
                break;
            case "link":
                c.drawArc(2, 10, 19, 23, 75, 210, false, p);
                c.drawArc(12, 10, 30, 23, -100, 205, false, p);
                c.drawLine(10, 16, 22, 16, p);
                break;
            case "screen":
                c.drawRoundRect(3, 5, 29, 22, 3, 3, p);
                c.drawLine(11, 27, 21, 27, p);
                break;
            case "box":
                a.moveTo(16, 3);
                a.lineTo(28, 10);
                a.lineTo(28, 23);
                a.lineTo(16, 29);
                a.lineTo(4, 23);
                a.lineTo(4, 10);
                a.close();
                c.drawPath(a, p);
                c.drawLine(4, 10, 16, 16, p);
                c.drawLine(28, 10, 16, 16, p);
                c.drawLine(16, 16, 16, 28, p);
                break;
            case "grid":
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 4; i++) {
                    int left = 3 + i % 2 * 14, top = 3 + i / 2 * 14;
                    c.drawRoundRect(left, top, left + 11, top + 11, 3, 3, p);
                }
                break;
            case "list":
                p.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 3; i++) {
                    float yy = 7 + i * 9;
                    c.drawRoundRect(3, yy - 2.3f, 8.5f, yy + 2.3f, 2, 2, p);
                    c.drawRoundRect(11.5f, yy - 2.1f, 29, yy + 2.1f, 2, 2, p);
                }
                break;
            case "info":
                c.drawCircle(16, 16, 12, p);
                c.drawLine(16, 15, 16, 22, p);
                c.drawPoint(16, 10, p);
                break;
            case "lock":
                c.drawRoundRect(5, 13, 27, 28, 3, 3, p);
                c.drawArc(10, 3, 22, 23, 180, 180, false, p);
                c.drawLine(16, 19, 16, 22, p);
                break;
            case "home":
                a.moveTo(4, 15);
                a.lineTo(16, 5);
                a.lineTo(28, 15);
                c.drawPath(a, p);
                a.reset();
                a.moveTo(7, 13.5f);
                a.lineTo(7, 26);
                a.lineTo(13, 26);
                a.lineTo(13, 19);
                a.lineTo(19, 19);
                a.lineTo(19, 26);
                a.lineTo(25, 26);
                a.lineTo(25, 13.5f);
                c.drawPath(a, p);
                break;
            case "library":
                // Clean retro game-case shelf icon (3 cases standing on a shelf)
                c.drawRoundRect(4, 6, 10.5f, 23, 1.8f, 1.8f, p);
                c.drawRoundRect(13, 6, 19.5f, 23, 1.8f, 1.8f, p);
                a.moveTo(22.5f, 7);
                a.lineTo(27.5f, 22.5f);
                c.drawPath(a, p);
                c.drawLine(3, 27, 29, 27, p);
                break;
            case "trash":
                c.drawLine(5, 8, 27, 8, p);
                c.drawLine(12, 5, 20, 5, p);
                a.moveTo(8, 8);
                a.lineTo(9.5f, 26);
                a.lineTo(22.5f, 26);
                a.lineTo(24, 8);
                c.drawPath(a, p);
                c.drawLine(13.5f, 13, 13.5f, 21.5f, p);
                c.drawLine(18.5f, 13, 18.5f, 21.5f, p);
                break;
            case "photo":
                c.drawRoundRect(3, 6, 29, 26, 3.5f, 3.5f, p);
                c.drawCircle(11, 13, 2.2f, p);
                a.moveTo(5.5f, 23);
                a.lineTo(13.5f, 16);
                a.lineTo(19, 20.5f);
                a.lineTo(23, 17);
                a.lineTo(27, 23);
                c.drawPath(a, p);
                break;
            default:
                c.drawRoundRect(2, 7, 30, 25, 7, 7, p);
                c.drawLine(7, 16, 13, 16, p);
                c.drawLine(10, 13, 10, 19, p);
                c.drawPoint(21, 18, p);
                c.drawPoint(25, 14, p);
        }
        c.restore();
    }
    static void viewToggle(Canvas c, RectF box, boolean list, boolean onHeader) {
        viewToggle(c, box, list ? 1f : 0f, onHeader);
    }
    static void viewToggle(Canvas c, RectF box, float pos, boolean onHeader) {
        float t = Math.max(0f, Math.min(1f, pos));
        float r = Math.min(11f, box.height() * .38f);
        int bg = onHeader ? (night ? 0xff1b2438 : 0x26ffffff) : surface;
        int st = onHeader ? (night ? 0xff2b3854 : 0x44ffffff) : border;
        c.drawRoundRect(box, r, r, fill(bg));
        stroke(c, box, r, 1f, st);
        float pad = 2.5f;
        float half = box.width() * .5f;
        float pillW = half - pad - 1f;
        float leftX = box.left + pad + t * (half - 1.5f);
        RectF active = new RectF(leftX, box.top + pad, leftX + pillW, box.bottom - pad);
        int activeBg = onHeader ? (night ? SEA : WHITE) : SEA;
        c.drawRoundRect(active, Math.max(4f, r - 2.5f), Math.max(4f, r - 2.5f), fill(activeBg));
        float iconS = Math.min(14.5f, box.height() * .50f);
        int activeFg = onHeader ? (night ? WHITE : SEA) : WHITE;
        int idleFg = onHeader ? (night ? soft : 0xd8ffffff) : soft;
        icon(c, "grid", box.left + half * .5f, box.centerY(), iconS, mix(activeFg, idleFg, t));
        icon(c, "list", box.left + half * 1.5f, box.centerY(), iconS, mix(idleFg, activeFg, t));
    }
    static void listCard(Canvas c, Main m, Game g, RectF frame, boolean hot, boolean available) {
        float h = frame.height(), r = Math.min(12f, h * .22f);
        if (hot) {
            shadow(c, frame, r, 2.8f, night ? 0x70000000 : 0x330f172a);
        } else {
            c.drawRoundRect(frame.left, frame.top + 2.2f, frame.right, frame.bottom + 2.2f,
                    r, r, fill(night ? 0xff05070c : 0xffcbc4b4));
            RectF rim = new RectF(frame);
            rim.inset(-1, -1);
            c.drawRoundRect(rim, r + 1, r + 1, fill(border));
        }
        int bg = hot ? mix(surface, tint, night ? .11f : .04f) : surface;
        c.drawRoundRect(frame, r, r, fill(bg));
        if (hot) {
            RectF rim = new RectF(frame);
            rim.inset(-1.8f, -1.8f);
            float rr = r + 1.8f;
            RectF outer = new RectF(rim);
            outer.inset(-1.2f, -1.2f);
            stroke(c, outer, rr + 1.2f, 4.2f, night ? 0x22ff4763 : 0x18e60012);
            Paint ringP = new Paint(Paint.ANTI_ALIAS_FLAG);
            ringP.setStyle(Paint.Style.STROKE);
            ringP.setStrokeWidth(2.1f);
            ringP.setStrokeJoin(Paint.Join.ROUND);
            ringP.setShader(new LinearGradient(rim.left, rim.top, rim.right, rim.bottom,
                    night ? new int[] {0xffffffff, 0xffffdce4, 0xffff4560, 0xffffe5eb}
                          : new int[] {0xffff6b78, 0xffe60012, 0xffc8001d, 0xffff6b78},
                    new float[] {0f, 0.25f, 0.70f, 1f}, Shader.TileMode.CLAMP));
            c.drawRoundRect(rim, rr, rr, ringP);
            stroke(c, frame, r, 0.9f, night ? 0x48ffffff : 0x28ffffff);
        }
        int tone = accent(g);
        float pad = Math.max(5f, h * .10f);
        float artS = h - pad * 2f;
        RectF art = new RectF(frame.left + pad, frame.top + pad, frame.left + pad + artS, frame.bottom - pad);
        float ar = Math.min(9f, artS * .19f);
        c.save();
        Path clip = new Path();
        clip.addRoundRect(art, ar, ar, Path.Direction.CW);
        c.clipPath(clip);
        Bitmap cover = Media.get(g);
        drawArt(c, cover, Media.ambient(g), g.system, art, .05f, Media.alpha(g), Media.loading(g), false);
        c.restore();
        stroke(c, art, ar, .9f, night ? 0x33ffffff : border);

        // Right-side indicators (chevron, score pill, saved, fav)
        float rightCursor = frame.right - 10f;
        icon(c, "next", rightCursor - 4f, frame.centerY(), Math.min(16f, h * .28f), hot ? tint : soft);
        rightCursor -= 18f;

        String score = g.blue != null && !g.blue.score.isEmpty() ? formatBadgeScore(g.blue.score) : "";
        if (!score.isEmpty()) {
            float sh = Math.min(20f, h * .36f);
            TextPaint sp = new TextPaint(1);
            sp.setTypeface(pixel);
            sp.setTextSize(sh * .54f);
            float sw = sp.measureText(score) + sh * 1.45f;
            RectF sr = new RectF(rightCursor - sw, frame.centerY() - sh / 2, rightCursor, frame.centerY() + sh / 2);
            c.drawRoundRect(sr, sh / 2, sh / 2, fill(night ? 0xff3a2c12 : 0xfffef3c7));
            stroke(c, sr, sh / 2, 1f, night ? 0xffb45309 : GOLD);
            starIcon(c, sr.left + sh * .52f, sr.centerY(), sh * .27f, GOLD);
            text(c, score, sr.left + sh * .90f + (sw - sh * 1.05f) / 2, sr.centerY(),
                    sh * .54f, sw, night ? 0xfffcd34d : 0xff92400e, pixel, true);
            rightCursor -= sw + 7f;
        }
        if (m.isOwned(g)) {
            c.drawCircle(rightCursor - 8f, frame.centerY(), 8.5f, fill(OK));
            icon(c, "check", rightCursor - 8f, frame.centerY(), 11f, WHITE);
            rightCursor -= 22f;
        }
        if (m.stars.contains(g.key())) {
            icon(c, "liked", rightCursor - 8f, frame.centerY(), 14f, 0xffe11d48);
            rightCursor -= 22f;
        }

        float textX = art.right + 10f;
        float textW = Math.max(40f, rightCursor - textX - 4f);
        float titleSize = Math.max(12.2f, Math.min(15.2f, h * .26f));
        float topY = frame.top + h * .34f;
        text(c, displayTitle(g), textX, topY, titleSize, textW, ink, black, false);

        // Bottom metadata row: colored console pill + non-redundant region/year + crimson size (NO "[PS2] PlayStation 2" echo!)
        float subY = frame.top + h * .71f;
        float pillH = Math.max(14f, Math.min(17.5f, h * .30f));
        String code = shortCode(g.system);
        TextPaint cp = new TextPaint(1);
        cp.setTypeface(pixel);
        cp.setTextSize(pillH * .58f);
        float pillW = Math.max(24f, cp.measureText(code) + 11f);
        RectF pillR = new RectF(textX, subY - pillH / 2, textX + pillW, subY + pillH / 2);
        c.drawRoundRect(pillR, pillH * .45f, pillH * .45f, fill(systemColor(g.system)));
        text(c, code, pillR.centerX(), subY, pillH * .58f, pillW - 4, WHITE, pixel, true);

        float metaX = pillR.right + 7f;
        String sz = g.bytes > 0 ? Main.size(g.bytes).replaceFirst("^[\\s·]+", "") : "";
        String year = g.blue != null && g.blue.date != null && g.blue.date.length() >= 4
                ? g.blue.date.substring(0, 4) : "";
        String reg = !g.region.equals("—") && !g.region.isEmpty() ? g.region : "";
        String meta = !available && g.guide && m.browser.here()
                ? "Titellijst"
                : (!reg.isEmpty() && !year.isEmpty()) ? reg + " · " + year
                : !reg.isEmpty() ? reg
                : !year.isEmpty() ? year
                : (sz.isEmpty() ? Systems.label(g.system) : "");
        float subSize = Math.max(10.5f, Math.min(12.5f, h * .21f));
        if (!sz.isEmpty() && !meta.isEmpty() && textX + textW - metaX > 90f) {
            String szLabel = "·  " + sz;
            TextPaint szP = new TextPaint(1);
            szP.setTypeface(black);
            szP.setTextSize(subSize);
            float szW = szP.measureText(szLabel) + 4f;
            float metaAvail = Math.max(30f, textX + textW - metaX - szW - 6f);
            text(c, meta, metaX, subY, subSize, metaAvail, soft, bold, false);
            TextPaint sp2 = new TextPaint(1);
            sp2.setTypeface(bold);
            sp2.setTextSize(subSize);
            float realMetaW = Math.min(metaAvail, sp2.measureText(meta));
            float szLeft = metaX + realMetaW + 6f;
            float szMaxW = Math.max(1f, textX + textW - szLeft);
            text(c, szLabel, szLeft, subY, subSize, szMaxW, tint, black, false);
        } else if (!sz.isEmpty()) {
            text(c, sz, metaX, subY, subSize, Math.max(30f, textX + textW - metaX), tint, black, false);
        } else {
            text(c, meta, metaX, subY, subSize, Math.max(30f, textX + textW - metaX), soft, bold, false);
        }
    }
}
