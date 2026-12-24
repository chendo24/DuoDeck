package nl.duodeck;

import android.util.LruCache;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import nl.duodeck.Catalog.Game;

/** Which pictures belong to a game, what each of them shows and in which order they lie on the table. */
final class Fotos {
    static final String VOOR = "Voorkant", ACHTER = "Achterkant", SPEL = "Schijf of cartridge";
    private static final Pattern STIL = Pattern.compile("(?i)\\b(?:titles?|menus?|select(?:ion)?|loading|logos?|intro(?:duction)?"
            + "|language|options?|settings?|credits|copyright|splash|start screen|legal|cut-?scene|briefing|password"
            + "|high ?scores?|game over|ending|press start|prologue|publisher|developer|name entry|configuration)\\b");
    /** What BlueRoms told, by title for games whose own source has no pictures and by its own address. */
    private static final LruCache<String, BlueRoms.Details> gevonden = new LruCache<>(240);
    /** Until when a game is not asked for again. */
    private static final Map<String, Long> wacht = new ConcurrentHashMap<>();
    private static final Set<String> onderweg = ConcurrentHashMap.newKeySet();
    private Fotos() {}

    /** What a picture of the package shows, from the words the source writes with it; empty for what does not belong here. */
    static String soort(String bijschrift) {
        String s = bijschrift.toLowerCase(Locale.ROOT);
        return s.contains("front") ? VOOR : s.contains("back") ? ACHTER : s.contains("media") ? SPEL : "";
    }
    /** Is somebody playing here, or is it a title, a menu or a list of names? */
    static boolean spelend(String bijschrift) {
        return !STIL.matcher(bijschrift).find();
    }
    private static String sleutel(Game g) {
        if (g.fotoSleutel == null) {
            String t = OwnedRoms.titleKey(g.title);
            g.fotoSleutel = t.isEmpty() || Systems.UNKNOWN.equals(g.system) ? "" : g.system + " " + t;
        }
        return g.fotoSleutel;
    }
    /** The details the pictures come from: its own, or those of the same game at BlueRoms. */
    static BlueRoms.Details van(Game g) {
        if (g == null)
            return null;
        BlueRoms.Details d = g.blue == null ? null : g.blue.details;
        if (d != null && !d.screenshots.isEmpty())
            return d;
        BlueRoms.Details ander = gevonden.get(sleutel(g));
        return ander == null || d != null && ander.screenshots.isEmpty() ? d : ander;
    }
    static List<String> spelfotos(Game g) {
        BlueRoms.Details d = van(g);
        return d == null ? Collections.<String>emptyList() : d.screenshots;
    }
    /** Front of the box, then the game itself, then the rest of the package. */
    static List<String> stapel(Game g) {
        LinkedHashSet<String> uit = new LinkedHashSet<>();
        BlueRoms.Details d = van(g);
        if (g == null)
            return new ArrayList<>();
        if (g.picture != null && !g.picture.isEmpty())
            uit.add(g.picture);
        else if (d != null)
            for (String c : d.covers)
                if (uit.isEmpty() && VOOR.equals(d.soort.get(c)))
                    uit.add(c);
        boolean voor = !uit.isEmpty();
        if (d != null) {
            uit.addAll(d.screenshots);
            for (String c : d.covers)
                // one front is enough; those of other countries only look like a mistake
                if (!voor || !VOOR.equals(d.soort.get(c)))
                    uit.add(c);
        }
        uit.remove("");
        uit.remove(null);
        return new ArrayList<>(uit);
    }
    /** What stands under a picture. */
    static String naam(Game g, String url) {
        BlueRoms.Details d = van(g);
        if (url.equals(g.picture))
            return "Spelhoes";
        if (d != null && d.screenshots.contains(url))
            return "Schermafbeelding";
        String s = d == null ? null : d.soort.get(url);
        return s == null ? "Andere hoes" : VOOR.equals(s) ? "Spelhoes" : s;
    }
    private static String adres(Game g) {
        return g.blue == null || g.blue.identity == null ? "" : g.blue.identity;
    }
    /** Under what this game is asked for: its own address when it has one, or else its title. */
    private static String vraag(Game g) {
        return adres(g).isEmpty() ? sleutel(g) : "@" + adres(g);
    }
    /** A fresh list brings the same game anew: what its page told before still holds. True when it took something over. */
    static boolean neemOver(Game g) {
        if (g == null || adres(g).isEmpty() || g.blue.details != null)
            return false;
        BlueRoms.Details d = gevonden.get("@" + adres(g));
        if (d == null)
            return false;
        g.blue.details = d;
        // the list is newer than that page, so its own way to the file goes first
        if (g.blue.download == null || g.blue.download.isEmpty())
            g.blue.freshDownload = d.download;
        BlueRoms.applyDetails(g, d);
        return true;
    }
    /** Pictures borrowed by title do not tell the year, genre and region of the game itself. */
    private static boolean compleet(Game g) {
        return !spelfotos(g).isEmpty() && (adres(g).isEmpty() || g.blue.details != null);
    }
    private static boolean kan(Main m, Game g) {
        // a borrowed network answers only what it was set up for
        if (g == null || m.net.transport != Net.HTTPS || g.system == null || !BlueRoms.supported(g.system) || compleet(g)
                || sleutel(g).isEmpty() || wacht.getOrDefault(vraag(g), 0L) > System.currentTimeMillis())
            return false;
        if (!adres(g).isEmpty())
            return true;
        // who switched this source off does not want to hear from it here either
        for (Catalog.Source s : m.sources)
            if (BlueRoms.is(s))
                return m.enabled(s);
        return false;
    }
    /** Are words and pictures of this game still on their way? */
    static boolean komt(Game g) {
        return g != null && Main.live != null && (onderweg.contains(vraag(g)) || kan(Main.live, g));
    }
    /** Somebody lingers at this game: then what is known about it may come. Cheap enough to ask on every frame. */
    static void rust(Main m, Game g, long sinds, android.view.View gast) {
        if (neemOver(g))
            Media.redraw(m);
        if (!kan(m, g))
            return;
        if (sinds < 450) {
            if (gast != null)
                Motion.straks(gast, 460 - sinds);
        } else
            zoek(m, g, () -> Media.redraw(m));
    }
    /** Looks once for pictures from the game itself when there are none; klaar runs when something came in. */
    static void zoek(Main m, Game g, Runnable klaar) {
        if (!kan(m, g))
            return;
        String k = vraag(g);
        BlueRoms.Offer eigen = adres(g).isEmpty() ? null : g.blue;
        wacht.put(k, System.currentTimeMillis() + 30 * 60000);
        onderweg.add(k);
        m.async(() -> {
            BlueRoms.Details d = null;
            try {
                d = haal(m.net, g);
            } catch (Exception weg) {
                // pictures are an extra; a moment without network does not count
                wacht.put(k, System.currentTimeMillis() + 60000);
            }
            BlueRoms.Details binnen = d;
            if (binnen != null)
                bewaar(g, binnen);
            onderweg.remove(k);
            m.ui.post(() -> {
                if (Main.live != m)
                    return;
                if (binnen != null && eigen != null && g.blue == eigen)
                    BlueRoms.applyDetails(g, binnen);
                klaar.run();
            });
        });
    }
    /** What BlueRoms knows about this game: at its own address, or else by its name; null when it is not there. */
    static BlueRoms.Details haal(Net net, Game g) throws Exception {
        BlueRoms.Offer bo = adres(g).isEmpty() ? null : g.blue;
        String vraag = BlueRoms.query(Guide.title(g.title));
        if (bo == null && vraag.length() > 1) {
            Game zelfde = Library.bestMatch(g.system, g.title, BlueRoms.browse(net, vraag, g.system, 1).games);
            bo = zelfde == null ? null : zelfde.blue;
        }
        if (bo == null)
            return null;
        BlueRoms.Details d = BlueRoms.details(net, bo);
        if (d != null && bo.identity != null && !bo.identity.isEmpty())
            gevonden.put("@" + bo.identity, d);
        return d;
    }
    static void bewaar(Game g, BlueRoms.Details d) {
        gevonden.put(sleutel(g), d);
    }
    static void vergeet() {
        gevonden.evictAll();
        wacht.clear();
        onderweg.clear();
    }
}
