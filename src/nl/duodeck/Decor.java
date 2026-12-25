package nl.duodeck;

import android.graphics.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * The paper scenery behind a box, for any game at all. The kind of scenery follows from the genre and
 * from ordinary words in the title, the colours come from the cover, and the title seeds the dice, so
 * the same game always gets the same page.
 */
final class Decor {
    /** One page under construction. All coordinates are paper pixels. */
    static final class Vel {
        /** hemel hangs from the top; ver, midden and voor stand up from the fold. */
        final Stip lucht, hemel, ver, midden, voor;
        final int w, h, grond, doos, doosB;
        final Kleuren k;
        final boolean nacht;
        final Random r;
        final String systeem;
        Vel(int w, int h, int doos, int doosB, Kleuren k, boolean nacht, String zaad, String systeem) {
            this.w = w;
            this.h = h;
            this.doos = doos;
            this.doosB = doosB;
            this.k = k;
            this.nacht = nacht;
            this.systeem = systeem;
            grond = Math.round(h * GROND);
            r = Stip.dobbel(zaad);
            lucht = new Stip(w, h);
            hemel = new Stip(w, h);
            ver = new Stip(w, h);
            midden = new Stip(w, h);
            voor = new Stip(w, h);
        }
        /** A natural colour, drawn a little towards the cover and dimmed at night. */
        int kl(int natuur) {
            return kl(natuur, .16f);
        }
        int kl(int natuur, float naarHoes) {
            int q = Scene.mix(natuur, k.basis, naarHoes);
            return nacht ? Scene.mix(q, 0xff0b1030, .42f) : q;
        }
        int donker(int kleur, float q) {
            return Scene.mix(kleur, nacht ? 0xff05081c : k.diep, q);
        }
        int lichter(int kleur, float q) {
            return Scene.mix(kleur, nacht ? k.bleek : 0xffffffff, nacht ? q * .5f : q);
        }
        int kies(int a, int b) {
            return a + r.nextInt(Math.max(1, b - a));
        }
    }
    interface Maker {
        void maak(Vel v);
    }
    static final float GROND = .74f;
    static final int RUIM = 10;
    private static final Map<String, Maker> SOORTEN = new HashMap<>();
    static {
        SOORTEN.put("stad", Decor::stad);
        SOORTEN.put("bureau", Decor::bureau);
        SOORTEN.put("winkel", DecorWinkel::winkel);
        DecorBuiten.voegToe(SOORTEN);
        DecorBinnen.voegToe(SOORTEN);
        DecorSpel.voegToe(SOORTEN);
        DecorTocht.voegToe(SOORTEN);
        DecorWerk.voegToe(SOORTEN);
    }

    // ---- Which page belongs to a game ----
    // Series that everybody knows by name but whose title says nothing about where they take place. Only
    // used while a source gives no genre or a broad one. Every other file from somebody's own library stands in the shop:
    // a page that always fits beats a guess that is sometimes wrong.
    private static final String[][] REEKSEN = {
            {"heuvels", "super mario", "mario bros", "mario land", "mario world", "luigi", "yoshi", "kirby", "sonic", "crash bandicoot",
                    "spyro", "rayman", "banjo", "wario land", "littlebigplanet", "pikmin", "pokemon"},
            {"jungle", "donkey kong", "uncharted", "tomb raider", "pitfall", "jurassic park", "turok", "dino crisis"},
            {"kasteel", "zelda", "fire emblem", "chrono trigger", "xenoblade", "elder scrolls", "dark souls", "golden sun", "suikoden",
                    "final fantasy", "dragon quest", "prince of persia", "medievil", "kid icarus", "breath of fire", "secret of mana"},
            {"arena", "tekken", "soulcalibur", "smash bros", "virtua fighter", "dead or alive", "guilty gear", "street fighter",
                    "mortal kombat", "king of fighters", "bloody roar", "marvel vs capcom", "capcom vs", "power stone", "fatal fury", "budokai"},
            {"ruimte", "metroid", "halo", "mass effect", "star fox", "starfox", "f zero", "ratchet", "star wars", "star trek", "r type",
                    "gradius", "ikaruga", "thunder force", "galaga", "darius"},
            {"leger", "goldeneye", "perfect dark", "medal of honor", "call of duty", "metal gear", "splinter cell", "counter strike",
                    "socom", "metal slug", "gears of war", "battlefield", "contra"},
            {"race", "burnout", "ridge racer", "forza", "wipeout", "outrun", "excitebike", "gran turismo", "need for speed", "mario kart"},
            {"sport", "tony hawk", "ssx", "punch out", "madden", "wii sports", "virtua tennis"},
            {"voetbal", "fifa", "pro evolution", "winning eleven"},
            {"stad", "grand theft auto", "gta", "spider man", "batman", "driver", "mafia", "saints row", "true crime", "sleeping dogs"},
            {"woestijn", "red dead"},
            {"spook", "castlevania", "luigi s mansion", "silent hill", "resident evil", "doom", "quake", "dead rising", "dead space",
                    "fatal frame"},
            {"podium", "donkey konga", "guitar hero", "rock band", "dance dance revolution", "singstar", "just dance"},
            {"bloesem", "shinobi", "ninja gaiden", "onimusha", "tenchu", "goemon", "persona", "yakuza", "naruto", "okami"},
            {"toekomst", "mega man", "megaman", "phantasy star", "deus ex", "cyberpunk", "astro boy"},
            {"slagveld", "god of war", "golden axe", "dynasty warriors", "samurai warriors", "gladiator"},
            {"zee", "wave race", "ecco", "sly cooper pirates", "endless ocean"},
            {"kermis", "mario party", "warioware", "rabbids", "rayman raving rabbids"},
            {"museum", "ace attorney", "phoenix wright"},
            {"boerderij", "animal crossing", "stardew valley", "harvest moon", "nintendogs", "tamagotchi", "farming simulator"},
            {"wolken", "ace combat", "pilotwings"},
            {"blokken", "tetris", "lumines", "dr mario", "puyo", "picross", "brain age", "brain training"},
            {"kaart", "advance wars", "age of empires", "civilization", "command conquer"}};
    // Words that say more than a genre does and mean only one thing. First hit wins.
    private static final String[][] WOORDEN = {
            {"voetbal", "soccer", "football", "fifa"},
            {"sport", "nba", "nfl", "nhl", "mlb", "tennis", "golf", "basketball", "baseball", "hockey", "volleyball",
                    "olympic", "sports", "athletics", "bowling", "wrestling", "skateboarding", "bmx"},
            {"sneeuw", "snowboard", "snowboarding", "ski", "skiing", "snowboard kids", "winter olympics"},
            {"race", "racing", "racer", "kart", "rally", "turismo", "grand prix", "f1", "formula", "motocross", "nascar"},
            {"zee", "ocean", "pirate", "pirates", "fishing", "submarine"},
            {"ruimte", "galaxy", "galactic", "space invaders", "asteroids"},
            {"spook", "horror", "zombie", "zombies", "haunted", "vampire"},
            {"casino", "poker", "casino", "blackjack", "roulette", "slots"},
            {"speelhal", "pinball"},
            {"blokken", "puzzle", "puzzles", "tetris", "chess", "mahjong", "sudoku", "solitaire"},
            {"doolhof", "maze", "labyrinth"},
            {"podium", "karaoke"},
            {"arena", "boxing"},
            {"boerderij", "farm", "farming"}};
    // Every genre the sources use has a page. First hit wins, so the word that says most stands first:
    // "Action Arcade" is a hall full of machines and "Simulation Strategy" is a map.
    private static final String[][] GENRES = {
            {"voetbal", "soccer", "football"}, {"sport", "sport", "wrestling", "golf", "tennis"},
            {"race", "racing", "driving", "race", "rally", "kart"},
            {"arena", "fight", "beat", "versus", "vecht"}, {"podium", "music", "rhythm", "dance"},
            {"casino", "gambling", "casino"}, {"speelhal", "pinball"}, {"doolhof", "maze", "labyrinth"},
            {"blokken", "puzzle", "board", "card", "trivia", "quiz"},
            {"spook", "horror"}, {"ruimte", "shoot em", "shoot 'em", "shoot-em", "shmup", "space"},
            {"leger", "shoot", "fps", "war", "military", "stealth"},
            {"wolken", "flight", "vlieg"}, {"boerderij", "farm", "virtual life", "life sim"},
            {"kaart", "strateg", "tactic", "turn-based", "real-time", "tower defen"},
            {"kasteel", "role", "rpg", "fantasy"}, {"heuvels", "platform"},
            {"woestijn", "western"}, {"slagveld", "hack and slash", "hack-and-slash", "hack & slash"},
            {"overleven", "survival"}, {"toekomst", "sci-fi", "science fiction", "cyberpunk"},
            {"speeltuin", "sandbox"}, {"stad", "open world", "open-world", "crime"},
            {"bloesem", "anime", "visual novel"}, {"kermis", "party", "family"}, {"klas", "education", "edutainment"},
            {"museum", "compilation", "special edition", "dlc", "add-on"},
            {"werkbank", "homemade", "homebrew", "fan-made", "fan made", "hack", "bios"},
            {"modelbaan", "simulat"}, {"speelhal", "arcade"}, {"avontuur", "adventure"}, {"actie", "action"}};
    // whole words only: the names are searched for between spaces, made ready once
    static {
        for (String[][] tabel : new String[][][] {REEKSEN, WOORDEN})
            for (String[] rij : tabel)
                for (int i = 1; i < rij.length; i++)
                    rij[i] = " " + rij[i] + " ";
    }
    // These say what one does and not where it is: a name that says more goes first.
    private static final Set<String> BREED = new HashSet<>(Arrays.asList("", "sport", "race", "stad", "heuvels", "kasteel", "actie",
            "avontuur", "speelhal", "modelbaan", "museum", "werkbank", "kermis", "speeltuin", "overleven", "slagveld", "toekomst", "bloesem", "kaart", "leger"));

    private static final Set<String> SPEELS = new HashSet<>(Arrays.asList("heuvels", "jungle", "kasteel"));

    /** True while the title says nothing and the words of the source, that would tell, are still on their way. */
    static boolean onzeker(Catalog.Game g) {
        return Fotos.van(g) == null && VAAG.contains(soort(g)) && Fotos.komt(g);
    }
    private static final Set<String> VAAG = new HashSet<>(Arrays.asList("winkel", "actie", "avontuur", "museum", "modelbaan"));
    /** The page of a genre, or nothing when the genre says nothing. */
    static String vanGenre(String genre) {
        String klein = genre.toLowerCase(Locale.ROOT);
        for (String[] rij : GENRES)
            for (int i = 1; i < rij.length; i++)
                if (klein.contains(rij[i]))
                    return rij[0];
        return "";
    }
    /** A broad genre leaves room for what the words of the source say; a race and a match stay what they are. */
    static String thema(String genre, String tekst) {
        String uit = vanGenre(genre);
        return BREED.contains(uit) && !uit.equals("sport") && !uit.equals("race") && !uit.equals("kaart") ? DecorThema.kies(uit, tekst) : "";
    }
    /** The last kind of page of one game, with what it was worked out from; the title never changes. */
    static final class Keuze {
        final String genre, thema, soort;
        final BlueRoms.Details details;
        Keuze(String genre, BlueRoms.Details details, String thema, String soort) {
            this.genre = genre;
            this.details = details;
            this.thema = thema;
            this.soort = soort;
        }
    }
    static String soort(Catalog.Game g) {
        if (g == null)
            return "winkel";
        // asked on every frame; details arrive later, so those are looked at every time
        String genre = Main.genreOf(g);
        BlueRoms.Details d = Fotos.van(g);
        String thema = d == null ? "" : d.thema;
        Keuze k = g.keuze;
        if (k == null || k.details != d || k.thema != thema || !k.genre.equals(genre))
            g.keuze = k = new Keuze(genre, d, thema, kies(g.title, genre, d, thema));
        return k.soort;
    }
    private static String kies(String naam, String genre, BlueRoms.Details d, String thema) {
        String titel = DecorThema.schoon(naam);
        if (genre.isEmpty() && d != null)
            genre = d.genre;
        String uitTitel = "", uitGenre = vanGenre(genre);
        // A clear genre wins from a name; a name says more than a broad genre or none at all.
        boolean spel = uitGenre.equals("sport") || uitGenre.equals("race");
        boolean breed = BREED.contains(uitGenre);
        // The longest series name wins, so "Donkey Konga" is music and "Donkey Kong" is not.
        int lang = 0;
        for (String[] rij : breed ? REEKSEN : new String[0][])
            // whoever is driving or playing, a race and a match stay what they are
            for (int i = 1; i < rij.length && !(spel && SPEELS.contains(rij[0])); i++)
                if (rij[i].length() > lang && titel.contains(rij[i])) {
                    uitTitel = rij[0];
                    lang = rij[i].length();
                }
        for (String[] rij : WOORDEN) {
            // a race stays a race, whoever is driving
            boolean sterk = rij[0].equals("race") || rij[0].equals("voetbal") || rij[0].equals("sport");
            if (!uitTitel.isEmpty() && !sterk)
                continue;
            for (int i = 1; i < rij.length; i++)
                if (titel.contains(rij[i])) {
                    uitTitel = rij[0];
                    break;
                }
            if (sterk && uitTitel.equals(rij[0]))
                break;
        }
        String uit = breed && !uitTitel.isEmpty() ? uitTitel : breed && !spel && !thema.isEmpty() ? thema : uitGenre;
        return SOORTEN.containsKey(uit) ? uit : "winkel";
    }

    // ---- Making and keeping pages ----
    /** A see-through layer cut down to what is on it, and where that lies on the page. */
    private static final class Knipsel {
        final Bitmap beeld;
        final int x, y;
        private Knipsel(Bitmap beeld, int x, int y) {
            this.beeld = beeld;
            this.x = x;
            this.y = y;
        }
        /** One empty pixel stays around it, so the edges are drawn as before; null when there is nothing on it. */
        static Knipsel uit(Stip s) {
            int l = s.w, t = s.h, r = -1, b = -1;
            for (int y = 0; y < s.h; y++)
                for (int x = 0; x < s.w; x++)
                    if (s.v[y * s.w + x] >>> 24 != 0) {
                        l = Math.min(l, x);
                        r = Math.max(r, x);
                        t = Math.min(t, y);
                        b = y;
                    }
            if (r < 0)
                return null;
            l = Math.max(0, l - 1);
            t = Math.max(0, t - 1);
            r = Math.min(s.w, r + 2);
            b = Math.min(s.h, b + 2);
            return new Knipsel(Bitmap.createBitmap(s.v, t * s.w + l, s.w, r - l, b - t, Bitmap.Config.ARGB_8888), l, t);
        }
    }
    private final Bitmap lucht;
    private final Knipsel hemel, ver, midden, voor;
    final int w, h;
    final String soort;
    final int luchtKleur;
    /** The sky covers everything behind it. */
    final boolean dicht;
    private Decor(Vel v, String soort) {
        lucht = v.lucht.beeld();
        // only a sky without a single see-through pixel may skip the blending
        boolean vol = true;
        for (int i = 0; vol && i < v.lucht.v.length; i++)
            vol = v.lucht.v[i] >>> 24 == 255;
        dicht = vol;
        if (dicht)
            lucht.setHasAlpha(false);
        hemel = Knipsel.uit(v.hemel);
        ver = Knipsel.uit(v.ver);
        midden = Knipsel.uit(v.midden);
        voor = Knipsel.uit(v.voor);
        w = v.w;
        h = v.h;
        this.soort = soort;
        luchtKleur = v.lucht.v[0];
    }
    private static final ExecutorService tekenaar = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "decor");
        t.setPriority(Thread.MIN_PRIORITY + 1);
        t.setDaemon(true);
        return t;
    });
    private static final android.util.LruCache<String, Decor> boek = new android.util.LruCache<>(10);
    private static final java.util.concurrent.ConcurrentHashMap<String, List<Runnable>> bezig =
            new java.util.concurrent.ConcurrentHashMap<>();
    /** What was asked for last and under which name it is kept: a page at rest asks the same on every frame. */
    private static final class Vraag {
        Catalog.Game spel;
        String soort, id;
        int w, h, doosPx, doosBPx, accent;
        boolean nacht, hoes;
    }
    private static Vraag laatst;

    /** The page for this game, or null while it is still being cut out. klaar runs on the UI thread. */
    static Decor van(Catalog.Game g, int w, int h, float doos, float doosB, Runnable klaar) {
        boolean hoes = g != null && Media.get(g) != null;
        String soort = soort(g);
        int doosPx = Math.round(w * doos), doosBPx = Math.round(w * doosB);
        Vraag q = laatst;
        if (q == null || q.spel != g || !q.soort.equals(soort) || q.w != w || q.h != h
                || q.doosPx != doosPx || q.doosBPx != doosBPx
                || q.nacht != Scene.night || q.hoes != hoes
                || g == null && q.accent != Papier.accent) {
            q = new Vraag();
            q.spel = g;
            q.soort = soort;
            q.w = w;
            q.h = h;
            q.doosPx = doosPx;
            q.doosBPx = doosBPx;
            q.nacht = Scene.night;
            q.hoes = hoes;
            q.accent = Papier.accent;
            q.id = (g == null ? "" + q.accent : Media.key(g)) + soort + w + 'x' + h
                    + '@' + doosPx + ',' + doosBPx + q.nacht + hoes;
            laatst = q;
        }
        String id = q.id;
        Decor d = boek.get(id);
        if (d != null)
            return d;
        List<Runnable> wachters = Collections.synchronizedList(new ArrayList<>());
        if (klaar != null)
            wachters.add(klaar);
        List<Runnable> bestaand = bezig.putIfAbsent(id, wachters);
        if (bestaand != null) {
            if (klaar != null)
                bestaand.add(klaar);
            return null;
        }
        Kleuren k = Kleuren.van(g);
        boolean nacht = Scene.night;
        android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        tekenaar.execute(() -> {
            Decor nieuw = null;
            try {
                nieuw = maak(soort, k, nacht, g == null ? "" : g.title, g == null ? "" : g.system, w, h,
                        doosPx, doosBPx);
                boek.put(id, nieuw);
            } finally {
                List<Runnable> lijst = bezig.remove(id);
                if (nieuw != null && lijst != null && !lijst.isEmpty()) {
                    List<Runnable> kopie;
                    synchronized (lijst) {
                        kopie = new ArrayList<>(lijst);
                    }
                    ui.post(() -> {
                        for (Runnable r : kopie)
                            r.run();
                    });
                }
            }
        });
        return null;
    }
    static Decor maak(String soort, Kleuren k, boolean nacht, String zaad, String systeem, int w, int h, int doos,
            int doosB) {
        Vel v = new Vel(w + RUIM * 2, h, doos + RUIM, doosB, k, nacht, zaad, systeem);
        ondergrond(v);
        try {
            SOORTEN.get(soort).maak(v);
        } catch (RuntimeException e) {
            // a page of an odd size keeps its floor and sky
            android.util.Log.w("DuoShop", "Decor " + soort + " past niet op " + w + "x" + h, e);
        }
        if (w < h * 1.2f)
            vrij(v);
        int knip = nacht ? 0xffe9f3ff : 0xffffffff;
        v.hemel.knip(knip);
        v.ver.knip(knip);
        v.midden.knip(knip);
        v.voor.knip(knip);
        return new Decor(v, soort);
    }
    /** On a narrow page the box stands in front: only its foot may disappear behind the foremost layer. */
    private static void vrij(Vel v) {
        int l = v.doos - v.doosB / 2 - 3, r = v.doos + v.doosB / 2 + 5;
        v.voor.vlak(l, 0, r - l, Math.round(v.h * .885f), 0);
    }
    /** Tinted squared paper for the sky and a floor of squares that runs to the fold. */
    private static void ondergrond(Vel v) {
        float t = Kleuren.tint(v.k.basis);
        int vel = v.nacht ? Kleuren.hsv(t, .55f, .15f) : Kleuren.hsv(t, .13f, .955f);
        int lijn = v.nacht ? Kleuren.hsv(t, .5f, .23f) : Kleuren.hsv(t, .2f, .87f);
        int vloer = v.nacht ? Kleuren.hsv(t, .5f, .26f) : Scene.mix(v.k.basis, 0xffffffff, .5f);
        int voeg = v.nacht ? Kleuren.hsv(t, .5f, .36f) : Scene.mix(v.k.basis, 0xffffffff, .2f);
        Stip s = v.lucht;
        s.vlak(0, 0, v.w, v.h, vel);
        for (int x = v.doos % 11; x < v.w; x += 11) s.vlak(x, 0, 1, v.grond, lijn);
        for (int y = v.grond % 11; y < v.grond; y += 11) s.vlak(0, y, v.w, 1, lijn);
        s.vlak(0, v.grond, v.w, v.h - v.grond, vloer);
        int diep = v.h - v.grond;
        for (double q = .06, i = 0; q < 1; q *= 1.52, i++) s.vlak(0, v.grond + (int) Math.round(q * diep), v.w, 1, voeg);
        for (int i = -30; i <= 30; i++)
            s.lijn(v.doos + i * v.w * .035, v.grond, v.doos + i * v.w * .115, v.h, 1, voeg);
        s.vlak(0, v.grond, v.w, 1, v.nacht ? lijn : Scene.mix(v.k.basis, 0xffffffff, .05f));
    }

    // ---- Shared scissors work ----
    static void zon(Vel v, int cx, int cy, int r, boolean gestreept) {
        int a = v.nacht ? 0xfff6efc8 : Scene.mix(v.k.fel, 0xffffd24a, .55f), b = v.nacht ? 0xffcfd3e8 : Scene.mix(a, v.k.basis, .3f);
        v.hemel.rond(cx, cy, r, a);
        if (v.nacht) {
            v.hemel.rond(cx - r * .3, cy - r * .2, r * .2, b);
            v.hemel.rond(cx + r * .35, cy + r * .3, r * .28, b);
            v.hemel.rond(cx + r * .1, cy - r * .55, r * .12, b);
        } else if (gestreept) {
            for (int i = 0; i < 6; i++) {
                int y = cy + r * i / 6, d = 1 + i / 2;
                for (int x = cx - r; x <= cx + r; x++)
                    for (int yy = y; yy < y + d; yy++)
                        if (v.hemel.lees(x, yy) == a)
                            v.hemel.zet(x, yy, b);
            }
        } else {
            for (int y = cy; y <= cy + r; y++)
                for (int x = cx - r; x <= cx + r; x++)
                    if (v.hemel.lees(x, y) == a && ((x + y) & 1) == 0 && Math.hypot(x - cx + r * .3, y - cy + r * .3) > r * .95)
                        v.hemel.zet(x, y, b);
        }
    }
    /** A cloud on a thread, as in a paper theatre. */
    static void wolk(Vel v, int x, int y, int b) {
        int wit = v.nacht ? 0xff5b6a94 : 0xfffdfeff, zij = v.nacht ? 0xff46537a : Scene.mix(0xffdfe8f4, v.k.basis, .1f), hb = Math.max(3, b / 6);
        v.hemel.vlak(x + b / 2, 0, 1, y, v.nacht ? 0xff6f7ea8 : 0xff8b93ad);
        v.hemel.vlak(x, y + hb, b, hb * 2, wit);
        v.hemel.vlak(x + b / 6, y, b / 2, hb, wit);
        v.hemel.vlak(x + b / 3, y - hb, b / 3, hb, wit);
        v.hemel.vlak(x + b / 8, y + hb * 2, b - b / 8, hb, zij);
    }
    static void sterren(Vel v, int n) {
        for (int i = 0; i < n; i++) {
            int x = v.kies(4, v.w - 6), y = v.kies(3, v.grond * 3 / 4), k = i % 4 == 0 ? 0xffffd95a : v.nacht ? 0xffe6ecff : Scene.mix(v.k.fel, 0xffffc02e, .5f);
            v.lucht.vlak(x, y - 1, 1, 3, k);
            v.lucht.vlak(x - 1, y, 3, 1, k);
        }
    }
    static void palm(Stip s, Vel v, int x, int voet, int hoog, int helling) {
        int stam = v.kl(0xffa8693a), stam2 = v.donker(stam, .3f), blad = v.kl(0xff2fa85a), blad2 = v.donker(blad, .3f);
        int top = voet - hoog;
        for (int i = 0; i <= hoog; i++) {
            int xx = x + (int) Math.round(helling * Math.pow(i / (double) hoog, 1.7));
            s.vlak(xx - 1, voet - i, 3, 1, i % 4 == 0 ? stam2 : stam);
            s.zet(xx + 2, voet - i, stam2);
        }
        int cx = x + helling, r = Math.max(9, hoog * 2 / 5);
        for (int a = 0; a < 7; a++) {
            double hoek = Math.PI * (a / 6.0) + Math.PI, dx = Math.cos(hoek), dy = Math.sin(hoek) * .75;
            for (int i = 0; i <= r; i++) {
                double q = i / (double) r;
                int px = cx + (int) Math.round(dx * i), py = top + (int) Math.round(dy * i * .8 + q * q * r * .75);
                int d = Math.max(1, (int) Math.round(4 * (1 - q) + 1));
                s.vlak(px - 1, py - d / 2, 2, d, a % 2 == 0 ? blad : blad2);
            }
        }
        s.vlak(cx - 2, top, 2, 2, v.kl(0xff7a4a28));
        s.vlak(cx + 1, top + 1, 2, 2, v.kl(0xff7a4a28));
    }
    static void boom(Stip s, Vel v, int x, int voet, int hoog, int groen) {
        int k = v.kl(groen), d = v.donker(k, .28f), stam = v.kl(0xff8a5a34);
        s.vlak(x - 2, voet - hoog / 2, 4, hoog / 2, stam);
        s.vlak(x + 1, voet - hoog / 2, 1, hoog / 2, v.donker(stam, .35f));
        int r = hoog * 2 / 5;
        s.rond(x, voet - hoog + r, r, k);
        s.rond(x - r * .7, voet - hoog + r * 1.5, r * .7, k);
        s.rond(x + r * .7, voet - hoog + r * 1.5, r * .7, d);
        s.rond(x + r * .25, voet - hoog + r * 1.25, r * .62, d);
        s.rond(x - r * .2, voet - hoog + r * .85, r * .62, k);
        s.vlak(x - r / 2, voet - hoog + r / 2, 2, 2, v.lichter(k, .4f));
    }
    static void gras(Vel v, int groen) {
        int k = v.kl(groen), d = v.donker(k, .25f), y = v.h - 5;
        v.voor.vlak(0, y, v.w, 5, k);
        for (int x = 0; x < v.w; x += 5) {
            int q = 2 + v.r.nextInt(4);
            v.voor.vlak(x, y - q, 2, q, k);
            if (v.r.nextInt(3) == 0)
                v.voor.vlak(x + 2, y - q / 2, 1, q / 2, d);
        }
        v.voor.raster(0, v.h - 2, v.w, 2, d);
    }

    // ---- Two pages that live here ----
    /** Skyline, palms, a street lamp and a parked car. */
    private static void stad(Vel v) {
        zon(v, v.doos, Math.round(v.grond * .52f), Math.round(v.h * .33f), true);
        wolk(v, v.w / 10 + v.r.nextInt(20), v.h / 7, 34);
        wolk(v, v.w - 48 - v.r.nextInt(10), v.h / 9, 28);
        int[] gevel = {v.kl(v.k.basis, 0), v.kl(v.k.tweede, .1f), v.donker(v.kl(v.k.basis, 0), .35f), v.donker(v.kl(v.k.tweede, 0), .4f),
                v.lichter(v.kl(v.k.basis, 0), .3f)};
        int raam = v.nacht ? 0xffffe27a : 0xfffff3c4;
        for (int rij = 0; rij < 2; rij++) {
            int x = -4;
            while (x < v.w) {
                int b = 14 + v.r.nextInt(15), ho = Math.round(v.h * (rij == 0 ? .34f : .20f)) + v.r.nextInt(Math.round(v.h * .18f));
                int k = gevel[v.r.nextInt(gevel.length)];
                if (rij == 0)
                    k = Scene.mix(k, v.lucht.v[0], .42f);
                int y = v.grond - ho;
                v.ver.vlak(x, y, b, ho + 2, k);
                v.ver.vlak(x + b - 3, y, 3, ho + 2, v.donker(k, .25f));
                switch (v.r.nextInt(4)) {
                    case 0:
                        v.ver.vlak(x + 3, y - 4, b - 6, 4, k);
                        v.ver.vlak(x + b / 2, y - 11, 1, 7, v.donker(k, .4f));
                        break;
                    case 1:
                        v.ver.vlak(x + 2, y - 3, 5, 3, v.donker(k, .3f));
                        break;
                    case 2:
                        for (int i = 0; i < b / 2; i++) v.ver.vlak(x + i, y - i / 2 - 1, b - i * 2, 1, k);
                        break;
                    default:
                }
                for (int yy = y + 4; yy < v.grond - 5; yy += 5)
                    for (int xx = x + 3; xx < x + b - 5; xx += 4)
                        if (v.r.nextInt(5) > (v.nacht ? 1 : 2))
                            v.ver.vlak(xx, yy, 2, 3, rij == 0 ? Scene.mix(raam, k, .45f) : raam);
                x += b + (v.r.nextInt(5) == 0 ? 3 : 0);
            }
        }
        int stoep = v.grond + 5, l = v.doos - v.doosB / 2, r = v.doos + v.doosB / 2;
        palm(v.midden, v, l - 20, stoep, Math.round(v.h * .52f), -9);
        palm(v.midden, v, r + 22, stoep + 2, Math.round(v.h * .58f), 8);
        palm(v.midden, v, v.w / 12 + v.r.nextInt(12), stoep, Math.round(v.h * .40f), 6);
        int lamp = v.donker(v.kl(0xff4a5068), .2f), lx = l - 54;
        v.midden.vlak(lx, stoep - 46, 2, 46, lamp);
        v.midden.vlak(lx, stoep - 47, 11, 2, lamp);
        v.midden.vlak(lx + 8, stoep - 45, 5, 3, raam);
        v.midden.vlak(lx - 2, stoep - 2, 6, 3, lamp);
        auto(v.midden, v, r + 10, stoep + 6, v.kl(v.k.fel, 0));
        gras(v, 0xff57b85c);
        palm(v.voor, v, v.w - RUIM - 6, v.h + 6, Math.round(v.h * .40f), 10);
    }
    static void auto(Stip s, Vel v, int x, int voet, int k) {
        int d = v.donker(k, .3f), glas = v.nacht ? 0xff34456f : 0xffbfe6ff, band = 0xff20243a;
        s.vlak(x + 2, voet - 12, 46, 8, k);
        s.vlak(x, voet - 10, 50, 5, k);
        s.veelhoek(k, x + 10, voet - 12, x + 17, voet - 20, x + 34, voet - 20, x + 41, voet - 12);
        s.veelhoek(glas, x + 14, voet - 12, x + 19, voet - 18, x + 25, voet - 18, x + 25, voet - 12);
        s.veelhoek(glas, x + 27, voet - 12, x + 27, voet - 18, x + 33, voet - 18, x + 37, voet - 12);
        s.vlak(x + 1, voet - 6, 48, 2, d);
        s.vlak(x + 47, voet - 10, 3, 3, 0xffffe27a);
        s.vlak(x, voet - 10, 2, 3, 0xffff5a5a);
        s.vlak(x + 26, voet - 12, 1, 6, d);
        for (int w : new int[] {x + 11, x + 38}) {
            s.rond(w, voet - 3, 5, band);
            s.rond(w, voet - 3, 2, 0xffd4dbe8);
        }
    }
    /** For games about which nothing is known: the desk where the console itself stands. */
    private static void bureau(Vel v) {
        sterren(v, 9);
        zon(v, v.doos + v.doosB / 3, Math.round(v.grond * .46f), Math.round(v.h * .27f), false);
        wolk(v, v.w / 8, v.h / 6, 36);
        int a = v.kl(v.k.basis, 0), b = v.kl(v.k.tweede, 0);
        v.ver.heuvels(v.grond - 14, 26, 38, v.r.nextDouble() * 6, v.lichter(b, .35f), v.lichter(b, .15f), v.grond + 2);
        v.ver.heuvels(v.grond - 2, 20, 27, v.r.nextDouble() * 6, v.lichter(a, .2f), a, v.grond + 3);
        // pencils and a pile of books on both sides of the box
        int voet = v.grond + 6, l = v.doos - v.doosB / 2, r = v.doos + v.doosB / 2;
        int[] inkt = {v.kl(v.k.fel, 0), v.kl(v.k.tweede, 0), v.kl(v.k.basis, 0), v.kl(0xffffc62e, .1f)};
        for (int i = 0; i < 4; i++) {
            int x = r + 10 + i * 11, ho = Math.round(v.h * .40f) + (i * 37 % 23), k = inkt[i];
            v.midden.vlak(x, voet - ho, 8, ho, k);
            v.midden.vlak(x + 5, voet - ho, 3, ho, v.donker(k, .3f));
            v.midden.vlak(x + 2, voet - ho, 1, ho, v.lichter(k, .4f));
            v.midden.veelhoek(v.kl(0xfff3c78c, .05f), x, voet - ho, x + 4, voet - ho - 9, x + 8, voet - ho);
            v.midden.vlak(x + 3, voet - ho - 9, 2, 3, v.donker(k, .3f));
            v.midden.vlak(x, voet - 6, 8, 3, v.kl(0xffc9d2df, .05f));
        }
        int y = voet;
        for (int i = 0; i < 4; i++) {
            int bw = 52 - i * 5, bh = 9, x = l - 66 + i * 3 + v.r.nextInt(5), k = inkt[(i + 1) % 4];
            v.midden.vlak(x, y - bh, bw, bh, k);
            v.midden.vlak(x + 2, y - bh + 2, bw - 2, bh - 4, v.kl(0xfff7f4ea, .03f));
            v.midden.vlak(x, y - bh, 7, bh, v.donker(k, .2f));
            v.midden.vlak(x + 2, y - bh + 3, 3, 3, v.lichter(k, .5f));
            y -= bh;
        }
        Bitmap c = Papier.consolePixels(v.systeem);
        if (c != null) {
            int s = 2, bw = c.getWidth(), x = l - 40 - bw * s / 2;
            int onder = 0;
            for (int yy = 0; yy < c.getHeight(); yy++)
                for (int xx = 0; xx < bw; xx++)
                    if (c.getPixel(xx, yy) != 0)
                        onder = yy;
            for (int yy = 0; yy < c.getHeight(); yy++)
                for (int xx = 0; xx < bw; xx++) {
                    int p = c.getPixel(xx, yy);
                    if (p != 0)
                        v.midden.vlak(x + xx * s, y - (onder + 1 - yy) * s, s, s, v.nacht ? Scene.mix(p, 0xff0b1030, .3f) : p);
                }
        }
        gras(v, Scene.mix(v.k.tweede, 0xff57b85c, .5f));
    }

    // ---- Standing the page up ----
    /**
     * Draws the page into vak. open 0 = every layer flat on the table, 1 = upright. kijk shifts the
     * layers sideways for depth (-1..1).
     */
    void teken(Canvas c, RectF vak, float open, float kijk, long sinds, boolean voorgrond) {
        float s = vak.height() / h, x0 = vak.left - RUIM * s;
        if (!voorgrond) {
            laag(c, lucht, 0, 0, x0, vak.top, s, 1, kijk * 1.5f * s, 0, vak);
            float zak = 1 - deel(open, 0);
            laag(c, hemel, x0, vak.top - zak * h * s * .5f, s, 1, kijk * 3 * s, 0, vak);
            laag(c, ver, x0, vak.top, s, deel(open, 0), kijk * 5 * s, GROND, vak);
            laag(c, midden, x0, vak.top, s, deel(open, 1), kijk * 7.5f * s, GROND + .04f, vak);
        } else
            laag(c, voor, x0, vak.top, s, deel(open, 2), kijk * 9.5f * s, 1f, vak);
    }
    private void laag(Canvas c, Knipsel k, float x, float y, float s, float op, float dx, float scharnier, RectF vak) {
        if (k != null)
            laag(c, k.beeld, k.x, k.y, x, y, s, op, dx, scharnier, vak);
    }
    /** Layers follow each other; each one shoots a little past upright and falls back. */
    private static float deel(float open, int i) {
        float q = Math.max(0, Math.min(1, open * 1.5f - i * .22f));
        if (q >= 1 || q <= 0)
            return q;
        float t = q - 1;
        return 1 + 2.4f * t * t * t + 1.4f * t * t;
    }
    /** ox and oy: where this bitmap lies on the page; the fold is always that of the whole page. */
    private void laag(Canvas c, Bitmap b, int ox, int oy, float x, float y, float s, float op, float dx, float scharnier,
            RectF vak) {
        if (op <= .01f)
            return;
        Paint p = new Paint();
        p.setFilterBitmap(false);
        c.save();
        c.clipRect(vak);
        Matrix m = new Matrix();
        if (op == 1f || scharnier == 0) {
            m.setScale(s, s);
            m.postTranslate(x + dx, y);
        } else {
            // turn around the fold: the top edge comes towards the reader while the paper lies down
            float voet = y + h * s * scharnier, b0 = w * s, hoog = h * s * scharnier;
            double a = Math.min(1.25, op) * Math.PI / 2;
            float sin = (float) Math.sin(a), cos = (float) Math.cos(a), breed = 1 + cos * .35f, cx = x + dx + b0 / 2;
            float top = voet - hoog * sin / breed;
            float[] bron = {0, 0, w, 0, w, h * scharnier, 0, h * scharnier};
            float[] doel = {cx - b0 / 2 * breed, top, cx + b0 / 2 * breed, top, cx + b0 / 2, voet, cx - b0 / 2, voet};
            if (!m.setPolyToPoly(bron, 0, doel, 0, 4)) {
                c.restore();
                return;
            }
        }
        c.concat(m);
        c.drawBitmap(b, ox, oy, p);
        c.restore();
    }
}
