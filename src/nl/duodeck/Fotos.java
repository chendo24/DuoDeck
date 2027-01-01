package nl.duodeck;

import android.content.Context;
import android.util.LruCache;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import nl.duodeck.Catalog.Game;

/**
 * Unified free metadata & picture resolver across ALL consoles and ROM sources:
 * BlueRoms (when available) + LaunchBox GamesDB (100+ consoles, zero API key, persistent disk cache)
 * + Libretro Thumbnails fallback (boxarts, gameplay snaps & title screens).
 */
final class Fotos {
    static final String VOOR = "Voorkant", ACHTER = "Achterkant", SPEL = "Schijf of cartridge", FLYER = "Arcadeflyer";
    static boolean front(BlueRoms.Details d, String url) {
        String kind = d.soort.getOrDefault(url, VOOR);
        return VOOR.equals(kind) || FLYER.equals(kind);
    }
    private static final Pattern STIL = Pattern.compile("(?i)\\b(?:titles?|menus?|select(?:ion)?|loading|logos?|intro(?:duction)?"
            + "|language|options?|settings?|credits|copyright|splash|start screen|legal|cut-?scene|briefing|password"
            + "|high ?scores?|game over|ending|press start|prologue|publisher|developer|name entry|configuration)\\b");
    /** Enriched metadata by title key (for any source) and by "@identity" (for BlueRoms offers). */
    private static final LruCache<String, BlueRoms.Details> gevonden = new LruCache<>(1200);
    /** Until when a game is not asked for again (bounded to prevent unbounded growth in long sessions). */
    private static final int MAX_WACHT = 1024;
    private static final Map<String, Long> wacht = new ConcurrentHashMap<>();
    private static final Set<String> onderweg = ConcurrentHashMap.newKeySet();
    private Fotos() {}

    private static void zetWacht(String key, long untilMs) {
        if (key == null || key.isEmpty())
            return;
        if (wacht.size() >= MAX_WACHT && !wacht.containsKey(key)) {
            long now = System.currentTimeMillis();
            wacht.entrySet().removeIf(e -> e.getValue() <= now);
            if (wacht.size() >= MAX_WACHT) {
                List<Map.Entry<String, Long>> entries = new ArrayList<>(wacht.entrySet());
                entries.sort(Comparator.comparingLong(Map.Entry::getValue));
                int drop = entries.size() - (MAX_WACHT * 3 / 4);
                for (int i = 0; i < drop && i < entries.size(); i++)
                    wacht.remove(entries.get(i).getKey());
            }
        }
        wacht.put(key, untilMs);
    }

    /** What a picture of the package shows, from the words the source writes with it; empty for what does not belong here. */
    static String soort(String bijschrift) {
        if (bijschrift == null)
            return "";
        String s = bijschrift.toLowerCase(Locale.ROOT);
        return s.contains("front") ? VOOR : s.contains("back") ? ACHTER : s.contains("media") ? SPEL : "";
    }
    /** Is somebody playing here, or is it a title, a menu or a list of names? */
    static boolean spelend(String bijschrift) {
        return bijschrift == null || !STIL.matcher(bijschrift).find();
    }
    static String sleutel(Game g) {
        if (g == null)
            return "";
        if (g.fotoSleutel == null) {
            String t = OwnedRoms.titleKey(g.title);
            g.fotoSleutel = t.isEmpty() || g.system == null || Systems.UNKNOWN.equals(g.system)
                    ? "" : g.system + " " + t;
        }
        return g.fotoSleutel;
    }
    /** The richest known metadata for this game: its own BlueRoms details, or cached/LaunchBox/BlueRoms details by title. */
    static BlueRoms.Details van(Game g) {
        if (g == null)
            return null;
        BlueRoms.Details eigen = g.blue == null ? null : g.blue.details;
        if (eigen == null && !adres(g).isEmpty())
            eigen = gevonden.get("@" + adres(g));
        String k = sleutel(g);
        BlueRoms.Details ander = k.isEmpty() ? null : gevonden.get(k);
        if (eigen != null && (!eigen.screenshots.isEmpty() || ander == null || ander.screenshots.isEmpty()))
            return eigen;
        return ander != null ? ander : eigen;
    }
    static List<String> spelfotos(Game g) {
        BlueRoms.Details d = van(g);
        return d == null ? Collections.<String>emptyList() : d.screenshots;
    }
    /** Front of the box, then the game itself, then the rest of the package. */
    static List<String> stapel(Game g) {
        if (g == null)
            return new ArrayList<>();
        LinkedHashSet<String> uit = new LinkedHashSet<>();
        BlueRoms.Details d = van(g);
        String primaryCover = Media.coverUrl(g);
        if (!primaryCover.isEmpty())
            uit.add(primaryCover);
        else if (d != null) {
            for (String c : d.covers) {
                if (uit.isEmpty() && front(d, c))
                    uit.add(c);
            }
        }
        boolean voor = !uit.isEmpty();
        if (d != null) {
            uit.addAll(d.screenshots);
            for (String c : d.covers) {
                // one front is enough; those of other countries only look like a mistake
                String kind = d.soort.getOrDefault(c, VOOR);
                if (!voor || !VOOR.equals(kind))
                    uit.add(c);
            }
        }
        uit.remove("");
        uit.remove(null);
        return new ArrayList<>(uit);
    }
    /** What stands under a picture. */
    static String naam(Game g, String url) {
        if (g == null || url == null)
            return "Afbeelding";
        BlueRoms.Details d = van(g);
        if (d != null && FLYER.equals(d.soort.get(url)))
            return FLYER;
        String cover = Media.coverUrl(g);
        if (!cover.isEmpty() && url.equals(cover))
            return Media.generalCover(g) ? "Algemene spelhoes" : "Spelhoes";
        if (d != null && d.screenshots.contains(url))
            return "Schermafbeelding";
        String s = d == null ? null : d.soort.get(url);
        if (s == null && d != null && !d.covers.isEmpty() && url.equals(d.covers.get(0)))
            return "Spelhoes";
        return s == null ? "Andere hoes" : VOOR.equals(s) ? "Spelhoes" : s;
    }
    private static String adres(Game g) {
        return g == null || g.blue == null || g.blue.identity == null ? "" : g.blue.identity;
    }
    /** Under what this game is asked for: its own address when it has one, or else its title. */
    private static String vraag(Game g) {
        return adres(g).isEmpty() ? sleutel(g) : "@" + adres(g);
    }
    /** A fresh list brings the same game anew: what its page told before still holds. True when it took something over. */
    static boolean neemOver(Game g) {
        if (g == null)
            return false;
        if (!adres(g).isEmpty()) {
            if (g.blue.details == null) {
                BlueRoms.Details d = gevonden.get("@" + adres(g));
                if (d != null) {
                    g.blue.details = d;
                    if (g.blue.download == null || g.blue.download.isEmpty())
                        g.blue.freshDownload = d.download;
                    BlueRoms.applyDetails(g, d);
                    return true;
                }
            }
            return false;
        }
        String k = sleutel(g);
        if (!k.isEmpty()) {
            BlueRoms.Details d = gevonden.get(k);
            if (d != null)
                return applyMetaToGame(g, d);
        }
        return false;
    }
    /** Applies safe game-level metadata (genre, developer, cover fallback) without overwriting release-specific fields. */
    static boolean applyMetaToGame(Game g, BlueRoms.Details d) {
        if (g == null || d == null)
            return false;
        boolean changed = false;
        if ((g.genre == null || g.genre.isEmpty()) && !d.genre.isEmpty()) {
            g.genre = d.genre;
            changed = true;
        }
        if ((g.author == null || g.author.isEmpty()) && (!d.developer.isEmpty() || !d.publisher.isEmpty())) {
            g.author = !d.developer.isEmpty() ? d.developer : d.publisher;
            changed = true;
        }
        if ((g.picture == null || g.picture.isEmpty()) && !d.covers.isEmpty()) {
            String first = Media.detailsCover(g, d);
            if (!first.isEmpty()) {
                g.picture = first;
                changed = true;
            }
        }
        return changed;
    }
    private static boolean compleet(Game g) {
        if (g == null)
            return true;
        // BlueRoms games with loaded details are complete even if BlueRoms had 0 screenshots
        if (!adres(g).isEmpty() && g.blue.details != null)
            return true;
        BlueRoms.Details d = van(g);
        if (d == null)
            return false;
        return !d.screenshots.isEmpty() || (!d.genre.isEmpty() && (!d.developer.isEmpty() || !d.publisher.isEmpty()));
    }
    private static boolean blueEnabled(Main m) {
        if (m == null)
            return false;
        for (Catalog.Source s : m.sources)
            if (BlueRoms.is(s))
                return m.enabled(s);
        return false;
    }
    private static boolean kan(Main m, Game g) {
        // Synthetic test transports answer only what they were programmed for
        if (g == null || m == null || m.net.transport != Net.HTTPS || g.system == null
                || Systems.UNKNOWN.equals(g.system) || compleet(g) || sleutel(g).isEmpty()
                || wacht.getOrDefault(vraag(g), 0L) > System.currentTimeMillis())
            return false;
        if (!adres(g).isEmpty())
            return true;
        return LaunchBoxMeta.supported(g.system)
                || Guide.all.containsKey(g.system)
                || (BlueRoms.supported(g.system) && blueEnabled(m));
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
    /** Looks once for free metadata & pictures when missing; returns true if async fetch started. */
    static boolean zoek(Main m, Game g, Runnable klaar) {
        if (!kan(m, g))
            return false;
        String k = vraag(g);
        String titleKey = sleutel(g);
        BlueRoms.Offer eigen = adres(g).isEmpty() ? null : g.blue;
        Context app = m.getApplicationContext();
        boolean allowBlue = blueEnabled(m);
        int regionPref = Media.artRegion(g) != RegionPref.AUTO ? Media.artRegion(g)
                : RegionPref.effective(m.regionFilter, m.prefs);
        zetWacht(k, System.currentTimeMillis() + 30 * 60000);
        onderweg.add(k);
        m.async(() -> {
            BlueRoms.Details d = null;
            try {
                d = haal(app, m.net, g, allowBlue, regionPref);
            } catch (Exception weg) {
                // metadata is an extra; a moment without network retries after 60 s
                zetWacht(k, System.currentTimeMillis() + 60000);
            }
            BlueRoms.Details binnen = d;
            if (binnen != null) {
                bewaar(g, binnen);
                boolean hasRichMeta = !binnen.genre.isEmpty() || !binnen.developer.isEmpty()
                        || !binnen.publisher.isEmpty() || !binnen.score.isEmpty()
                        || !binnen.date.isEmpty() || !binnen.overview.isEmpty();
                // what came from disk keeps its own age and region
                if (!titleKey.isEmpty() && hasRichMeta && !binnen.bewaard)
                    LaunchBoxMeta.putCached(app, titleKey, binnen, regionPref);
            }
            onderweg.remove(k);
            m.ui.post(() -> {
                if (Main.live != m)
                    return;
                if (binnen != null) {
                    if (eigen != null && g.blue == eigen) {
                        if (!binnen.bewaard && (!binnen.download.isEmpty() || !binnen.files.isEmpty()
                                || !binnen.related.isEmpty() || !binnen.torrentName.isEmpty()))
                            eigen.details = binnen;
                        BlueRoms.applyDetails(g, binnen);
                    } else {
                        applyMetaToGame(g, binnen);
                    }
                    if (g.picture != null && !g.picture.isEmpty() && Media.get(g) == null)
                        Media.load(m, g);
                }
                if (klaar != null)
                    klaar.run();
            });
        });
        return true;
    }

    /** Backwards-compatible overload used by unit/integration tests. */
    static BlueRoms.Details haal(Net net, Game g) throws Exception {
        return haal(Main.live == null ? null : Main.live.getApplicationContext(), net, g, true, RegionPref.AUTO);
    }

    /**
     * Multi-tier 100% free metadata lookup:
     * 1. Persistent disk cache (meta_cache.json, 0 ms offline).
     * 2. BlueRoms direct /game/ page when game already has a BlueRoms identity.
     * 3. LaunchBox GamesDB (100+ consoles, zero API key: genre, dev, pub, date, rating, overview, boxart & snaps).
     * 4. BlueRoms title match fallback (when enabled & supported, also gives related games).
     * 5. Libretro Thumbnails deterministic snap + title screen probe (when No-Intro/Redump edition is known).
     */
    static BlueRoms.Details haal(Context app, Net net, Game g, boolean allowBlue, int regionPref) throws Exception {
        if (g == null || net == null)
            return null;
        String titleKey = sleutel(g);
        BlueRoms.Offer bo = adres(g).isEmpty() ? null : g.blue;

        // Tier 0: Disk cache hit for non-BlueRoms games (BlueRoms needs its own related/files/token)
        if (bo == null && app != null && !titleKey.isEmpty()) {
            BlueRoms.Details cached = LaunchBoxMeta.getCached(app, titleKey, regionPref);
            if (cached != null)
                return cached;
        }

        boolean anyNetworkOk = false;
        boolean anyNetError = false;

        // Tier 1: Direct BlueRoms /game/ page when this game IS a BlueRoms offer
        if (bo != null) {
            try {
                BlueRoms.Details d = BlueRoms.details(net, bo);
                anyNetworkOk = true;
                if (d != null) {
                    gevonden.put("@" + bo.identity, d);
                    if (!titleKey.isEmpty())
                        gevonden.put(titleKey, d);
                    return d;
                }
            } catch (Exception ignored) {
                anyNetError = true;
                // BlueRoms failed/offline: fall back gracefully to fresh disk cache before trying LaunchBox/Libretro
                if (app != null && !titleKey.isEmpty()) {
                    BlueRoms.Details cached = LaunchBoxMeta.getCached(app, titleKey, regionPref);
                    if (cached != null)
                        return cached;
                }
            }
        }

        boolean lbKan = net.transport == Net.HTTPS && LaunchBoxMeta.supported(g.system);
        boolean lbOk = false, lbFout = false;

        // Tier 2: BlueRoms title match when enabled & supported (gives screenshots + related games + emulator tip)
        if (bo == null && allowBlue && BlueRoms.supported(g.system)) {
            String vraag = BlueRoms.query(Guide.title(g.title));
            if (vraag.length() > 1) {
                try {
                    Game zelfde = Library.bestMatch(g.system, g.title, BlueRoms.browse(net, vraag, g.system, 1).games);
                    anyNetworkOk = true;
                    if (zelfde != null && zelfde.blue != null) {
                        BlueRoms.Details d = BlueRoms.details(net, zelfde.blue);
                        if (d != null) {
                            if (zelfde.blue.identity != null && !zelfde.blue.identity.isEmpty())
                                gevonden.put("@" + zelfde.blue.identity, d);
                            if (!d.screenshots.isEmpty() || net.transport != Net.HTTPS)
                                return d;
                            // BlueRoms had metadata but no screenshots -> merge LaunchBox visuals/overview into BlueRoms!
                            if (LaunchBoxMeta.supported(g.system)) {
                                try {
                                    BlueRoms.Details lb = LaunchBoxMeta.lookup(net, g.system, g.title, regionPref);
                                    if (lb != null)
                                        return mergeBlueWithLaunchBox(d, lb);
                                } catch (Exception ignored) {
                                    // BlueRoms itself answered; its words are enough for now
                                }
                            }
                            return d;
                        }
                    }
                } catch (Exception ignored) {
                    anyNetError = true;
                }
            }
        }

        // Tier 3: LaunchBox GamesDB (100% free, zero API key, 75+ consoles — covers all non-BlueRoms systems & fallbacks!)
        if (lbKan
                && (app == null || !LaunchBoxMeta.isCachedMiss(app, titleKey))) {
            try {
                BlueRoms.Details lb = LaunchBoxMeta.lookup(net, g.system, g.title, regionPref);
                anyNetworkOk = true;
                lbOk = true;
                if (lb != null)
                    return lb;
            } catch (Exception ignored) {
                anyNetError = true;
                lbFout = true;
            }
        }

        // a question failed: an old answer is better than none
        if (anyNetError && app != null && !titleKey.isEmpty()) {
            BlueRoms.Details oud = LaunchBoxMeta.getOud(app, titleKey);
            if (oud != null)
                return oud;
        }

        // Tier 4: Deterministic Libretro Thumbnails (Named_Boxarts + Named_Snaps + Named_Titles)
        BlueRoms.Details libretro = net.transport == Net.HTTPS ? probeLibretroThumbs(app, net, g) : null;
        if (libretro != null)
            return libretro;

        if (lbFout || !anyNetworkOk && anyNetError)
            throw new java.io.IOException("Metadata tijdelijk onbereikbaar.");
        // a miss is what LaunchBox itself says; without LaunchBox for this system, what BlueRoms says
        if ((lbKan ? lbOk : anyNetworkOk) && app != null && !titleKey.isEmpty())
            LaunchBoxMeta.putMiss(app, titleKey);
        return null;
    }

    private static BlueRoms.Details mergeBlueWithLaunchBox(BlueRoms.Details blue, BlueRoms.Details lb) {
        List<String> covers = new ArrayList<>(blue.covers);
        Map<String, String> soort = new HashMap<>(blue.soort);
        for (String c : lb.covers) {
            if (!covers.contains(c)) {
                covers.add(c);
                String s = lb.soort.get(c);
                if (s != null)
                    soort.put(c, s);
            }
        }
        List<String> shots = !blue.screenshots.isEmpty() ? blue.screenshots : lb.screenshots;
        BlueRoms.Details merged = new BlueRoms.Details(
                !blue.genre.isEmpty() ? blue.genre : lb.genre,
                !blue.developer.isEmpty() ? blue.developer : lb.developer,
                !blue.publisher.isEmpty() ? blue.publisher : lb.publisher,
                !blue.score.isEmpty() ? blue.score : lb.score,
                !blue.date.isEmpty() ? blue.date : lb.date,
                blue.download,
                blue.region, blue.torrentName, blue.languages, blue.revision,
                blue.emulator, blue.bytes,
                blue.files, covers, shots, blue.related);
        merged.overview = !blue.overview.isEmpty() ? blue.overview : lb.overview;
        merged.thema = !blue.thema.isEmpty() ? blue.thema : lb.thema;
        merged.soort.clear();
        merged.soort.putAll(soort);
        merged.coverRegions.putAll(blue.coverRegions);
        merged.coverRegions.putAll(lb.coverRegions);
        return merged;
    }

    private static BlueRoms.Details probeLibretroThumbs(Context app, Net net, Game g) {
        Guide guide = g.system == null ? null : Guide.all.get(g.system);
        if (guide == null)
            return null;
        String edition = !g.edition.isEmpty() ? g.edition
                : (!g.file.isEmpty() ? OwnedRoms.stripExt(g.file) : "");
        if (edition.isEmpty() || !edition.contains("("))
            return null;
        List<String> covers = new ArrayList<>();
        List<String> shots = new ArrayList<>();
        String boxUrl = guide.thumbnail(edition);
        String snapUrl = guide.snap(edition);
        String titleUrl = guide.titleScreen(edition);
        if (fetchAndCacheThumb(app, net, snapUrl))
            shots.add(snapUrl);
        if (fetchAndCacheThumb(app, net, titleUrl))
            shots.add(titleUrl);
        if ((g.picture == null || g.picture.isEmpty()) && fetchAndCacheThumb(app, net, boxUrl))
            covers.add(boxUrl);
        if (covers.isEmpty() && shots.isEmpty())
            return null;
        BlueRoms.Details d = new BlueRoms.Details(
                g.genre == null ? "" : g.genre, "", "", "", "", "",
                "", "", "", "", "", 0L,
                Collections.emptyList(), covers, shots, Collections.emptyList());
        for (String c : covers)
            d.soort.put(c, VOOR);
        return d;
    }

    /** Fetches, validates, decodes and caches a Libretro thumbnail once so Media.loadUrl never downloads it twice. */
    private static boolean fetchAndCacheThumb(Context app, Net net, String url) {
        if (url == null || url.isEmpty())
            return false;
        if (Media.getUrl(url) != null)
            return true;
        try {
            java.net.URI u = Media.validate(url);
            try (Net.Reply r = net.transport.send(u, null, null, null)) {
                if (r.status != 200 || !r.type.startsWith("image/"))
                    return false;
                android.graphics.Bitmap b = Media.decode(r);
                if (b == null)
                    return false;
                b.prepareToDraw();
                String uk = Media.urlKey(url);
                Media.recordLoaded(uk, b);
                if (app != null)
                    Media.cacheBitmapAsync(app, uk, b);
                return true;
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    static void bewaar(Game g, BlueRoms.Details d) {
        if (g == null || d == null)
            return;
        String id = adres(g);
        if (!id.isEmpty())
            gevonden.put("@" + id, d);
        String k = sleutel(g);
        if (!k.isEmpty())
            gevonden.put(k, d);
    }

    static void vergeet() {
        gevonden.evictAll();
        wacht.clear();
        onderweg.clear();
        LaunchBoxMeta.clearMemoryCache();
    }
}
