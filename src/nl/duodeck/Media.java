package nl.duodeck;
import static nl.duodeck.Net.*;
import static nl.duodeck.Catalog.Game;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.net.URI;
import org.json.*;

/**
 * Isolated, bounded bitmap cache. Only vetted built-in feeds & free metadata CDNs can supply images.
 * No raw response, executable data, source URL or credentials on disk.
 */
final class Media {
    /** What was asked for last is in sight now, so that goes first. */
    private static final class Rij extends LinkedBlockingDeque<Runnable> {
        private static final long serialVersionUID = 1;
        Rij() {
            super(64);
        }
        @Override
        public boolean offer(Runnable r) {
            return offerFirst(r);
        }
    }
    /** One picture to fetch; weg runs when it has to give way to newer ones before its turn came. */
    private static final class Taak implements Runnable {
        final String naam;
        final Runnable werk, weg;
        Taak(String naam, Runnable werk, Runnable weg) {
            this.naam = naam;
            this.werk = werk;
            this.weg = weg;
        }
        @Override
        public void run() {
            werk.run();
        }
    }
    private static final Rij rij = new Rij();
    static final ThreadPoolExecutor pool = new ThreadPoolExecutor(3, 3, 0, TimeUnit.MILLISECONDS, rij, (r, p) -> {
        // full: the one that has waited longest is long out of sight
        Runnable oud = rij.pollLast();
        if (oud instanceof Taak)
            ((Taak) oud).weg.run();
        if (p.isShutdown() || !rij.offerFirst(r))
            throw new RejectedExecutionException();
    });
    /** A picture that is asked for again while it waits, is in sight again. */
    private static void naarVoren(String taak) {
        for (Runnable r : rij)
            if (r instanceof Taak && ((Taak) r).naam.equals(taak)) {
                if (rij.remove(r) && !rij.offerFirst(r))
                    ((Taak) r).weg.run();
                return;
            }
    }
    /** Packing a picture for the disk takes longer than showing it, so that has a quiet thread of its own. */
    private static final ThreadPoolExecutor inpakker = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8), r -> {
                Thread t = new Thread(r, "beelden");
                t.setPriority(Thread.MIN_PRIORITY + 1);
                t.setDaemon(true);
                return t;
            }, new ThreadPoolExecutor.CallerRunsPolicy());
    /** Room on disk; the covers that were seen longest ago go first. */
    private static final long KAST = 160 * MB;
    /** Room for every cover on a full shelf, the box above it and its pictures. */
    private static final int RUIMTE = (int) Math.max(32 * MB, Math.min(72 * MB, Runtime.getRuntime().maxMemory() / 4));
    static final LruCache<String, Bitmap> images = new LruCache<String, Bitmap>(RUIMTE) {
        protected int sizeOf(String k, Bitmap b) {
            return b.getAllocationByteCount();
        }
    };
    static final Map<String, Long> loadedAt = new ConcurrentHashMap<>();
    /** Bounded alias map from game key -> url key, so one picture occupies RAM only once. */
    private static final LruCache<String, String> ook = new LruCache<>(1200);
    private static final int MAX_REQUESTS = 1024;
    static final Map<String, Long> requests = new ConcurrentHashMap<>();
    static final Map<String, List<Runnable>> pendingCallbacks = new ConcurrentHashMap<>();
    static final int FADE_MS = 220;

    private static Bitmap beeld(String key) {
        Bitmap b = images.get(key);
        if (b != null)
            return b;
        String echt = ook.get(key);
        return echt == null ? null : images.get(echt);
    }
    static void recordLoaded(String key, Bitmap b) {
        if (b == null)
            return;
        // pictures that were never drawn would keep their time for ever
        if (loadedAt.size() > 64)
            vergeet();
        images.put(key, b);
        loadedAt.put(key, SystemClock.uptimeMillis());
    }
    private static void vergeet() {
        long nu = SystemClock.uptimeMillis();
        loadedAt.values().removeIf(t -> nu - t >= FADE_MS);
    }
    private static void pruneRequests() {
        long now = System.currentTimeMillis();
        requests.entrySet().removeIf(e -> e.getValue() != Long.MAX_VALUE && e.getValue() <= now);
    }
    private static void putRequestState(String task, long state) {
        if (requests.size() >= MAX_REQUESTS && !requests.containsKey(task)) {
            pruneRequests();
            if (requests.size() >= MAX_REQUESTS) {
                List<Map.Entry<String, Long>> cooled = new ArrayList<>();
                for (Map.Entry<String, Long> e : requests.entrySet())
                    if (e.getValue() != Long.MAX_VALUE)
                        cooled.add(e);
                cooled.sort(Comparator.comparingLong(Map.Entry::getValue));
                int drop = Math.min(cooled.size(), requests.size() - (MAX_REQUESTS * 3 / 4));
                for (int i = 0; i < drop; i++)
                    requests.remove(cooled.get(i).getKey());
            }
        }
        requests.put(task, state);
    }

    private static boolean failedCover(String url) {
        Long state = requests.get(urlKey(url));
        return state != null && state != Long.MAX_VALUE && state > System.currentTimeMillis();
    }

    /** Prefer a verified regional front. Shared game art is only a fallback,
     * and cannot replace the file selection or its region. */
    static int artRegion(Game g) {
        if (g == null)
            return RegionPref.AUTO;
        if (g.artRelease != g.edition || g.artRegionText != g.region || g.artFilename != g.file) {
            g.artRelease = g.edition;
            g.artRegionText = g.region;
            g.artFilename = g.file;
            g.artRegion = Uitgave.regio(g);
            g.editionCover = null;
        }
        return g.artRegion;
    }

    private static String regionTag(Game g, String url, BlueRoms.Details details) {
        if (details != null && details.coverRegions.containsKey(url))
            return details.coverRegions.get(url);
        if (url == null || url.isEmpty())
            return "";
        if (!url.equals(g.artUrl)) {
            String name = android.net.Uri.decode(url.substring(url.lastIndexOf('/') + 1));
            String area = ReleaseFiles.region(name.replaceFirst("(?i)\\.(?:png|webp|jpe?g)$", ""));
            g.artRegionTag = "—".equals(area) ? "" : area;
            g.artUrl = url;
        }
        return g.artRegionTag;
    }

    static String detailsCover(Game g, BlueRoms.Details d) {
        if (d == null || d.covers.isEmpty())
            return "";
        int wanted = artRegion(g);
        String generic = "";
        for (String c : d.covers) {
            if (!Fotos.front(d, c) || failedCover(c))
                continue;
            if (wanted == RegionPref.AUTO)
                return c;
            String reg = regionTag(g, c, d);
            if (!reg.isEmpty() && RegionPref.includes("(" + reg + ")", wanted))
                return c;
            if (generic.isEmpty() && reg.isEmpty())
                generic = c;
        }
        return generic;
    }

    static void borrowCover(Game target, Game shelf) {
        if (target == null || shelf == null || target == shelf || !target.system.equals(shelf.system)
                || target.picture != null && !target.picture.isEmpty()
                || shelf.picture == null || shelf.picture.isEmpty())
            return;
        int wanted = artRegion(target);
        if (wanted != RegionPref.AUTO) {
            if (artRegion(shelf) != RegionPref.AUTO && wanted != artRegion(shelf))
                return;
            String area = regionTag(shelf, shelf.picture, Fotos.van(shelf));
            if (!area.isEmpty() && !RegionPref.includes("(" + area + ")", wanted))
                return;
        }
        target.picture = shelf.picture;
    }

    /** Only public built-in release labels may generate a thumbnail lookup.
     * Never send names from a private file, cloud order, indexer or history. */
    private static String exactPublicCover(Game g) {
        if (g.variant.isEmpty() || g.offer == null || !ReleaseFiles.expandable(g.offer.type)
                || g.edition.isEmpty() || artRegion(g) == RegionPref.AUTO)
            return "";
        if (g.editionCover == null) {
            Guide guide = Guide.all.get(g.system);
            String name = Store.stem(g.edition);
            g.editionCover = guide != null && name.contains("(") && !name.contains("/")
                    && !name.contains("\\") && !name.contains("?") && !name.contains("#")
                    && !name.contains("://") && name.length() <= 200
                    ? guide.thumbnail(name) : "";
        }
        return g.editionCover;
    }

    private static String bestDetailsCover(Game g) {
        return detailsCover(g, Fotos.van(g));
    }

    static boolean generalCover(Game g) {
        if (artRegion(g) == RegionPref.AUTO)
            return false;
        String url = coverUrl(g);
        return !url.isEmpty() && regionTag(g, url, Fotos.van(g)).isEmpty();
    }

    /** A working primary image wins. Don't borrow another system's box, a back cover or a failed URL. */
    private static boolean preferFront(String url, String alt) {
        if (url == null || alt == null || alt.isEmpty() || alt.equals(url)
                || images.get(urlKey(url)) != null || failedCover(alt))
            return false;
        if (url.startsWith("https://raw.githubusercontent.com/libretro-thumbnails/")
                && images.get(urlKey(alt)) != null)
            return true;
        return failedCover(url);
    }

    /** Returns the best validated cover URL for a game (direct picture, Libretro No-Intro thumbnail, or enriched front cover). */
    static String coverUrl(Game g) {
        if (g == null)
            return "";
        int wanted = artRegion(g);
        if (wanted != RegionPref.AUTO) {
            BlueRoms.Details info = Fotos.van(g);
            String regional = detailsCover(g, info);
            if (!regional.isEmpty() && !regionTag(g, regional, info).isEmpty())
                return regional;
            String exact = exactPublicCover(g);
            if (!exact.isEmpty() && !failedCover(exact))
                return exact;
            if (g.picture != null && !g.picture.isEmpty()) {
                String region = regionTag(g, g.picture, info);
                if (!region.isEmpty() && !RegionPref.includes("(" + region + ")", wanted))
                    return regional;
            }
        }
        if (g.picture != null && !g.picture.isEmpty()) {
            String alt = bestDetailsCover(g);
            if (preferFront(g.picture, alt))
                return alt;
            return g.picture;
        }
        String libretro = "";
        if (g.system != null && Guide.all.containsKey(g.system)) {
            if (g.guide && g.edition != null && !g.edition.isEmpty())
                libretro = Guide.all.get(g.system).thumbnail(g.edition);
            else if (g.offer != null && RomSources.IA.equals(g.offer.type)) {
                String ed = g.edition != null && !g.edition.isEmpty() ? g.edition
                        : (g.file != null && !g.file.isEmpty() ? OwnedRoms.stripExt(g.file) : "");
                if (!ed.isEmpty())
                    libretro = Guide.all.get(g.system).thumbnail(ed);
            }
        }
        if (!libretro.isEmpty()) {
            String alt = bestDetailsCover(g);
            if (preferFront(libretro, alt))
                return alt;
            return libretro;
        }
        return bestDetailsCover(g);
    }

    static int alphaForKey(String k) {
        // asked for every picture on every frame, long after the last one has faded in
        if (loadedAt.isEmpty())
            return 255;
        Long t = loadedAt.get(k);
        if (t == null)
            return 255;
        long dt = Motion.enabled() ? SystemClock.uptimeMillis() - t : FADE_MS;
        if (dt >= FADE_MS) {
            // only this time: a newer load of the same picture stays
            loadedAt.remove(k, t);
            return 255;
        }
        if (dt <= 0)
            return 0;
        return Math.max(0, Math.min(255, Math.round(255f * Motion.easeOutCubic(dt / (float) FADE_MS))));
    }

    static int alpha(Game g) {
        if (g == null || loadedAt.isEmpty())
            return 255;
        String url = coverUrl(g);
        if (!url.isEmpty()) {
            String uk = urlKey(url);
            if (images.get(uk) != null)
                return alphaForKey(uk);
        }
        String k = key(g);
        if (beeld(k) != null)
            return alphaForKey(k);
        return alphaForKey(id(g) + "_0");
    }

    static int alphaUrl(String url) {
        return url == null || url.isEmpty() || loadedAt.isEmpty() ? 255 : alphaForKey(urlKey(url));
    }

    static boolean loading(Game g) {
        if (g == null || get(g) != null)
            return false;
        String k = key(g);
        if (Long.valueOf(Long.MAX_VALUE).equals(requests.get(k + "_local")))
            return true;
        String url = coverUrl(g);
        if (!url.isEmpty()) {
            String uk = urlKey(url);
            if (Long.valueOf(Long.MAX_VALUE).equals(requests.get(uk)))
                return true;
        }
        return false;
    }

    static boolean loadingUrl(String url) {
        if (url == null || url.isEmpty() || getUrl(url) != null)
            return false;
        Long t = requests.get(urlKey(url));
        return t != null && t == Long.MAX_VALUE;
    }

    static URI validate(String link) throws Exception {
        URI u = https(link);
        if (RomSources.isValidCoverUrl(link) || LaunchBoxMeta.picture(link))
            return u;
        require(u.getHost().equals("raw.githubusercontent.com")
                        && u.getRawPath().startsWith("/libretro-thumbnails/")
                        && u.getRawQuery() == null && u.getPort() == -1 && !u.getPath().contains("..")
                        && !u.getRawPath().matches("(?i).*%(2f|5c).*")
                        && u.getPath().matches(
                                "(?i)/[\\p{L}\\p{N}_ ()+/.,!'\\[\\]$@%~#;=^-]{1,430}\\.(png|jpe?g|gif|webp)"),
                "Onbekende beeldbron.");
        return u;
    }

    static String digest(byte[] data) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(data);
            return String.format(Locale.ROOT, "%064x", new java.math.BigInteger(1, hash));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String id(Game g) {
        if (g.mediaId == null) {
            String identity = g.blue != null ? "blue:" + g.blue.identity
                    : g.hexrom != null ? "hexrom:" + g.hexrom.identity()
                    : g.consoleroms != null ? "consoleroms:" + g.consoleroms.identity()
                    : g.retrostic != null ? "retrostic:" + g.retrostic.identity()
                    : g.ps2chd != null ? "ps2chd:" + g.ps2chd.identity()
                    : g.offer != null ? "offer:" + g.offer.identity()
                    : g.ref == null ? g.link : g.ref.path() + g.ref.id;
            g.mediaId = digest(utf(new JSONArray(Arrays.asList(g.system, g.title, g.source, g.version,
                    g.file, g.crc32, g.md5, g.sha1, identity + (g.variant.isEmpty() ? "" : "|" + g.variant))).toString()));
        }
        return g.mediaId;
    }

    static String key(Game g) {
        return id(g) + "_0";
    }

    static Bitmap get(Game g) {
        if (g == null)
            return null;
        String url = coverUrl(g);
        Bitmap image = !url.isEmpty() ? images.get(urlKey(url)) : null;
        return image != null || !url.isEmpty() && !g.offline && !g.variant.isEmpty() ? image : beeld(key(g));
    }

    static Bitmap decode(Reply r) throws Exception {
        require(r.status == 200 && r.size <= 3 * MB && r.type.matches("image/(png|jpe?g|gif|webp)"),
                "Ongeldige afbeelding.");
        return decodeBytes(read(r.in, 3 * MB));
    }

    static Bitmap decodeBytes(byte[] b) throws Exception {
        require(b != null && b.length > 0 && b.length <= 3 * MB, "Ongeldige afbeelding.");
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        require(o.outMimeType != null && o.outMimeType.matches("image/(png|jpeg|gif|webp)")
                        && o.outWidth >= 24 && o.outHeight >= 24 && o.outWidth <= 4096
                        && o.outHeight <= 4096 && (long) o.outWidth * o.outHeight <= 6000000,
                "Geen ondersteund spelbeeld.");
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 960) o.inSampleSize *= 2;
        Bitmap image = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        require(image != null, "Onleesbaar spelbeeld.");
        return image;
    }

    private static File webpFile(Context c, String key) {
        return new File(new File(c.getCacheDir(), "beelden"), key + ".webp");
    }
    private static File pngFile(Context c, String key) {
        return new File(new File(c.getCacheDir(), "beelden"), key + ".png");
    }
    static File file(Context c, String key) {
        File w = webpFile(c, key);
        return w.isFile() ? w : pngFile(c, key);
    }
    private static File existingFile(Context c, String key) {
        File w = webpFile(c, key);
        if (w.isFile())
            return w;
        File p = pngFile(c, key);
        return p.isFile() ? p : null;
    }
    /** Holds the key of the picture that belongs to this second name: a picture is kept only once. */
    private static File verwijzing(Context c, String key) {
        return new File(new File(c.getCacheDir(), "beelden"), key + ".zie");
    }
    /** Fast check for meaningful transparency so opaque covers/snaps use compact WebP lossy and cutouts keep PNG. */
    static boolean hasMeaningfulAlpha(Bitmap b) {
        if (b == null || !b.hasAlpha())
            return false;
        int w = b.getWidth(), h = b.getHeight();
        if (w <= 0 || h <= 0)
            return false;
        int stepX = Math.max(1, w / 12), stepY = Math.max(1, h / 12);
        for (int y = 0; y < h; y += stepY) {
            for (int x = 0; x < w; x += stepX) {
                if ((b.getPixel(x, y) >>> 24) < 250)
                    return true;
            }
        }
        return (b.getPixel(w - 1, 0) >>> 24) < 250
                || (b.getPixel(0, h - 1) >>> 24) < 250
                || (b.getPixel(w - 1, h - 1) >>> 24) < 250;
    }
    /** A picture from the disk, by its own or by its second name. */
    static Bitmap readStored(Context c, String key) {
        return lees(c, key);
    }
    private static Bitmap lees(Context c, String key) {
        File f = existingFile(c, key), zie = verwijzing(c, key);
        long nu = System.currentTimeMillis();
        if (f == null && zie.isFile()) {
            String echt = "";
            try (InputStream in = new FileInputStream(zie)) {
                echt = new String(read(in, 200), java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception ignored) {
            }
            f = existingFile(c, echt.matches("url_[0-9a-f]{64}") ? echt : key);
            if (f != null)
                zie.setLastModified(nu);
            else
                zie.delete();
        }
        if (f == null)
            return null;
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b != null)
            f.setLastModified(nu);
        return b;
    }
    /** Asynchronously stores an already-decoded bitmap under its cache key (used by Fotos Libretro pre-fetch). */
    static void cacheBitmapAsync(Context c, String key, Bitmap b) {
        if (c != null && key != null && !key.isEmpty() && b != null)
            bewaar(c, key, b, null);
    }
    /** Keeps a picture that is already on the screen, and under its second name when it has one. */
    private static void bewaar(Context c, String key, Bitmap b, String ookKey) {
        inpakker.execute(() -> {
            try {
                if (b != null)
                    store(c, key, b);
                if (ookKey != null)
                    storeAlias(c, key, ookKey);
            } catch (Exception ignored) {
            }
        });
    }
    private static long opSchijf = -1;
    static synchronized void store(Context c, String key, Bitmap b) throws Exception {
        boolean alpha = hasMeaningfulAlpha(b);
        File target = alpha ? pngFile(c, key) : webpFile(c, key);
        File alt = alpha ? webpFile(c, key) : pngFile(c, key);
        File dir = target.getParentFile();
        dir.mkdirs();
        File tmp = File.createTempFile("pic", ".tmp", dir);
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                Bitmap.CompressFormat fmt = alpha ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.WEBP_LOSSY;
                int quality = alpha ? 95 : 85;
                require(b.compress(fmt, quality, out), "Beeld niet bewaard.");
            }
            require(tmp.renameTo(target), "Beeld niet bewaard.");
            if (alt.isFile()) {
                long oldLen = alt.length();
                if (alt.delete() && opSchijf >= oldLen)
                    opSchijf -= oldLen;
            }
            opSchijf = opSchijf < 0 ? KAST + 1 : opSchijf + target.length();
            if (opSchijf > KAST)
                ruimOp(dir);
        } finally {
            tmp.delete();
        }
    }
    /** Counts what there is and, when that is too much, makes room for a good while. */
    private static void ruimOp(File dir) {
        File[] files = dir.listFiles();
        if (files == null)
            return;
        long n = 0;
        for (File item : files)
            n += item.length();
        opSchijf = n;
        if (n <= KAST)
            return;
        Map<File, Long> gezien = new HashMap<>();
        for (File item : files)
            gezien.put(item, item.lastModified());
        Arrays.sort(files, Comparator.comparingLong((File item) -> gezien.get(item)));
        for (File item : files) {
            if (opSchijf <= KAST * 3 / 4)
                break;
            long groot = item.length();
            if (item.delete())
                opSchijf -= groot;
        }
    }
    /** What the redraw that is waiting has to take along; main thread only. */
    private static Main wacht;
    private static final List<Game> nieuw = new ArrayList<>();
    private static boolean alles;
    /** Something changed that any page and any row may show. */
    static void redraw(Main m) {
        redraw(m, null);
    }
    /** The cover of this game came in (null = anything). All that arrives before the main thread is free again shares one redraw. */
    static void redraw(Main m, Game geladen) {
        if (Main.live != m)
            return;
        if (geladen == null)
            alles = true;
        else
            nieuw.add(geladen);
        if (wacht != m) {
            wacht = m;
            m.ui.post(() -> teken(m));
        }
    }
    private static void teken(Main m) {
        if (wacht == m)
            wacht = null;
        if (Main.live != m) {
            alles = false;
            nieuw.clear();
            return;
        }
        boolean vol = alles;
        // on two screens the upper page shows one cover, so another game's cover can leave it alone
        DeckView stil = vol || !m.dual() || boven(m) ? null : m.topDeck();
        alles = false;
        nieuw.clear();
        if (stil == null || stil != m.primary)
            m.primary.invalidate();
        if (m.primary.mobile() && m.primary.solo.phone != null)
            m.primary.solo.phone.redraw();
        if (m.primary.listShelf != null)
            m.primary.listShelf.redraw();
        SoloPage page = SoloPage.get(m.current);
        if (page != null && page.summary != null)
            page.summary.update();
        if (page != null && page.detail != null)
            page.detail.bind();
        if (page != null && page.list != null)
            rijen(m, page.list, vol);
        if (m.current != null) {
            m.current.getWindow().getDecorView().invalidate();
            if (!vol)
                podium(m.current.getWindow().getDecorView());
        }
        if (stil == null)
            m.invalidateTop(false);
        if (m.second != null) {
            if (stil == null || stil != m.second)
                m.second.invalidate();
            if (m.second.listShelf != null)
                m.second.listShelf.redraw();
            if (m.second.getChildAt(0) instanceof Remote) {
                Remote rem = (Remote) m.second.getChildAt(0);
                if (rem.choices != null)
                    rijen(m, rem.choices, vol);
            }
        }
    }
    /** May the upper page show one of the pictures that came in? When in doubt it may. */
    private static boolean boven(Main m) {
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible() || m.libraryMgr != null && m.libraryMgr.visible()
                || m.downloadsMgr != null && m.downloadsMgr.visible())
            return true;
        List<Game> daar = new ArrayList<>();
        daar.add(m.toneel.spel());
        daar.add(m.game());
        daar.add(m.currentGame);
        if (m.versions != null)
            daar.addAll(m.versions);
        if (m.store != null) {
            daar.add(m.store.selected);
            daar.add(m.store.edition);
        }
        for (Game g : nieuw) {
            String gp = coverUrl(g);
            for (Game d : daar)
                if (d != null && (id(d).equals(id(g)) || (!gp.isEmpty() && gp.equals(coverUrl(d)))))
                    return true;
        }
        return false;
    }
    /** Only the rows that draw a picture are drawn again; building all rows anew is kept for when something else changed. */
    private static void rijen(Main m, ListView lijst, boolean vol) {
        if (vol) {
            lijst.invalidateViews();
            return;
        }
        for (int i = 0; i < lijst.getChildCount(); i++)
            if (lijst.getChildAt(i) instanceof BiebRij)
                lijst.getChildAt(i).invalidate();
    }
    /** The page above a single screen list shows the chosen cover; rebuilding the rows used to take it along. */
    private static void podium(View v) {
        if (v instanceof BiebPodium)
            v.invalidate();
        else if (v instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
                podium(((ViewGroup) v).getChildAt(i));
    }
    /**
     * Gives back what can be made again, and leaves what is in sight. Returns true when covers had to make room:
     * then the visible ones have to be asked for again when the player returns.
     */
    static boolean ruimOp(int level) {
        boolean weg = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN;
        if (!weg && level != ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
            return false;
        Main m = Main.live;
        // a page that is open keeps its desk and its pictures, so that it is still there when the player returns
        boolean dicht = m == null || m.current == null || !m.current.isShowing();
        vergeet();
        pruneRequests();
        RomSources.trimCaches();
        ConsoleIcons.ruimOp();
        if (dicht)
            Schrift.ruimOp();
        if (!weg)
            return false;
        Doos.ruimOp();
        if (!dicht)
            return false;
        images.trimToSize(24 * MB);
        return true;
    }

    static Bitmap fetchImage(URI initial) throws Exception {
        initial = validate(initial.toString());
        String host = initial.getHost() == null ? "" : initial.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("romsfun.com") || host.equals("www.romsfun.com")) {
            Web web = new Web(null, Web.BROWSER_UA, h -> h.equals("romsfun.com") || h.equals("www.romsfun.com"));
            Web.BinaryResponse br = web.getBytes(initial.toString(), 3 * MB);
            require(br.status == 200, "Afbeelding niet beschikbaar (HTTP " + br.status + ").");
            return decodeBytes(br.data);
        }
        return fetchImage(Net.HTTPS, initial);
    }

    /** Fetches an allowlisted image, following at most 2 validated same-host redirects. */
    static Bitmap fetchImage(Net.Transport transport, URI initial) throws Exception {
        initial = validate(initial.toString());
        String baseHost = initial.getHost() == null ? "" : initial.getHost().toLowerCase(Locale.ROOT);
        URI cur = initial;
        for (int hop = 0; hop <= 2; hop++) {
            try (Reply r = transport.send(cur, null, null, null)) {
                if (r.status == 200)
                    return decode(r);
                if ((r.status == 301 || r.status == 302 || r.status == 303 || r.status == 307 || r.status == 308)
                        && r.location != null && !r.location.trim().isEmpty() && hop < 2) {
                    URI resolved;
                    try {
                        resolved = cur.resolve(new URI(DirectDownloader.encodeRedirectLocation(r.location.trim())));
                    } catch (java.net.URISyntaxException bad) {
                        throw new Problem("Ongeldige afbeeldingsomleiding.");
                    }
                    URI next = validate(resolved.toString());
                    String nextHost = next.getHost() == null ? "" : next.getHost().toLowerCase(Locale.ROOT);
                    require(baseHost.equals(nextHost), "Afbeelding verwijst naar een andere server.");
                    cur = next;
                    continue;
                }
                throw new Problem("Afbeelding niet beschikbaar (HTTP " + r.status + ").");
            }
        }
        throw new Problem("Te veel omleidingen bij afbeelding.");
    }

    static synchronized void storeAlias(Context c, String srcKey, String dstKey) throws IOException {
        File zie = verwijzing(c, dstKey);
        if (srcKey.equals(dstKey) || zie.isFile() || existingFile(c, dstKey) != null
                || existingFile(c, srcKey) == null)
            return;
        try (FileOutputStream out = new FileOutputStream(zie)) {
            out.write(utf(srcKey));
        }
    }

    static void load(Main m, Game g) {
        if (m == null || g == null)
            return;
        if (get(g) != null)
            return;
        String k = key(g);
        String url = coverUrl(g);
        boolean remote = !g.offline && !url.isEmpty();
        URI checked = null;
        if (remote) {
            try {
                checked = validate(url);
            } catch (Exception invalid) {
                remote = false;
                url = "";
            }
        }
        boolean useUrlKey = !url.isEmpty() && !g.offline;
        String cacheKey = useUrlKey ? urlKey(url) : k;
        String task = useUrlKey ? cacheKey : (k + "_local");
        long state = requests.getOrDefault(task, 0L);
        if (state == Long.MAX_VALUE) {
            naarVoren(task);
            if (useUrlKey) {
                pendingCallbacks.compute(task, (tk, list) -> {
                    if (list == null) list = new ArrayList<>();
                    if (list.size() < 16)
                        list.add(() -> {
                            Main t = Main.live != null ? Main.live : m;
                            if (t != null) {
                                Bitmap b = images.get(cacheKey);
                                if (b != null && !cacheKey.equals(k)) {
                                    ook.put(k, cacheKey);
                                    Kleuren.meetVast(g, b);
                                }
                                redraw(t, g);
                            }
                        });
                    return list;
                });
                if (requests.getOrDefault(task, 0L) != Long.MAX_VALUE)
                    firePending(m, task);
            }
            return;
        }
        if (state > System.currentTimeMillis())
            return;
        putRequestState(task, Long.MAX_VALUE);
        final String finalUrl = url;
        final URI finalChecked = checked;
        final boolean isRemote = remote;
        try {
            pool.execute(new Taak(task, () -> {
                Main target = Main.live != null ? Main.live : m;
                try {
                    Bitmap b = lees(m, cacheKey);
                    if (b == null && !cacheKey.equals(k) && g.variant.isEmpty())
                        b = lees(m, k);
                    if (b == null && !finalUrl.isEmpty() && !cacheKey.equals(urlKey(finalUrl)))
                        b = lees(m, urlKey(finalUrl));
                    boolean vers = b == null && isRemote && finalChecked != null;
                    if (vers)
                        b = fetchImage(finalChecked);
                    if (b != null) {
                        b.prepareToDraw();
                        Kleuren.meetVast(g, b);
                        recordLoaded(cacheKey, b);
                        String tweede = cacheKey.equals(k) ? null : k;
                        if (tweede != null)
                            ook.put(k, cacheKey);
                        requests.remove(task);
                        target.ui.post(() -> redraw(target, g));
                        firePending(target, task);
                        if (vers || tweede != null)
                            bewaar(m, cacheKey, vers ? b : null, tweede);
                        return;
                    }
                } catch (Throwable ignored) {
                }
                putRequestState(task, System.currentTimeMillis() + 90000);
                firePending(target, task);
                target.ui.post(() -> {
                    if (Main.live != target)
                        return;
                    // A matching front from the same game's loaded metadata can replace a missing picture.
                    if (isRemote && !finalUrl.equals(coverUrl(g)) && !target.bedekt())
                        load(target, g);
                    target.redrawShelves();
                    if (target.primary.mobile() && target.primary.solo.phone != null)
                        target.primary.solo.phone.redraw();
                });
            }, () -> {
                requests.remove(task);
                firePending(m, task);
            }));
        } catch (RejectedExecutionException closed) {
            requests.remove(task);
            firePending(m, task);
        }
    }

    /**
     * One picture on one view. When it is neither here nor on its way it is asked for again: the queue may have
     * been full, the network away, or other pictures pushed it out. After a while it gives up.
     */
    static final class Weer {
        private int keer;
        private long om;
        /** For onDraw, as long as there is nothing to draw. */
        void vraag(Main m, View v, String url) {
            if (keer >= 8 || url == null || url.isEmpty() || getUrl(url) != null || loadingUrl(url))
                return;
            long nu = SystemClock.uptimeMillis();
            if (nu >= om) {
                om = nu + 1100L * ++keer;
                if (loadUrl(m, url, v::postInvalidateOnAnimation))
                    return;
                Long backoff = requests.get(urlKey(url));
                if (backoff == null) {
                    // Permanently invalid URL: stop retrying immediately
                    keer = 8;
                    return;
                }
                long waitMs = Math.max(0L, Math.min(15000L, backoff - System.currentTimeMillis()));
                om = Math.max(om, nu + waitMs);
            }
            Motion.straks(v, Math.min(15000L, Math.max(60L, om - nu + 20)));
        }
    }

    private static final LruCache<String, String> sleutels = new LruCache<>(1000);
    /** Every picture asks for its key several times per frame. */
    static String urlKey(String url) {
        String k = sleutels.get(url);
        if (k == null)
            sleutels.put(url, k = "url_" + digest(utf(url)));
        return k;
    }

    static Bitmap getUrl(String url) {
        return url == null || url.isEmpty() ? null : images.get(urlKey(url));
    }

    private static void firePending(Main m, String task) {
        List<Runnable> list = pendingCallbacks.remove(task);
        if (list == null || list.isEmpty())
            return;
        Main target = Main.live != null ? Main.live : m;
        if (target == null)
            return;
        target.ui.post(() -> {
            if (Main.live != target)
                return;
            for (Runnable r : list) {
                try {
                    r.run();
                } catch (Exception ignored) {
                }
            }
        });
    }

    /**
     * Loads a validated image URL asynchronously. Returns true when cached or queued/in-flight,
     * and false when the URL is invalid or currently in error backoff (never triggers a draw spin loop).
     */
    static boolean loadUrl(Main m, String url, Runnable onReady) {
        if (m == null || url == null || url.isEmpty())
            return false;
        String k = urlKey(url);
        String task = k;
        // a picture that failed is asked for on every frame: look at the waiting time before the address
        if (images.get(k) == null) {
            long wacht = requests.getOrDefault(task, 0L);
            if (wacht != Long.MAX_VALUE && wacht > System.currentTimeMillis())
                return false;
        }
        final URI checked;
        try {
            checked = validate(url);
        } catch (Exception invalid) {
            return false;
        }
        if (images.get(k) != null) {
            if (onReady != null)
                m.ui.post(() -> { if (Main.live == m) onReady.run(); });
            return true;
        }
        long state = requests.getOrDefault(task, 0L);
        if (state == Long.MAX_VALUE) {
            naarVoren(task);
            if (onReady != null) {
                pendingCallbacks.compute(task, (tk, list) -> {
                    if (list == null) list = new ArrayList<>();
                    if (list.size() < 16)
                        list.add(onReady);
                    return list;
                });
                // Guard against race where task finished right before compute()
                if (requests.getOrDefault(task, 0L) != Long.MAX_VALUE)
                    firePending(m, task);
            }
            return true;
        }
        if (state > System.currentTimeMillis())
            return false;
        if (onReady != null) {
            pendingCallbacks.compute(task, (tk, list) -> {
                if (list == null) list = new ArrayList<>();
                if (list.size() < 16)
                    list.add(onReady);
                return list;
            });
        }
        putRequestState(task, Long.MAX_VALUE);
        try {
            pool.execute(new Taak(task, () -> {
                try {
                    Bitmap b = lees(m, k);
                    boolean vers = b == null;
                    if (vers)
                        b = fetchImage(checked);
                    if (b != null) {
                        b.prepareToDraw();
                        recordLoaded(k, b);
                        requests.remove(task);
                        firePending(m, task);
                        if (vers)
                            bewaar(m, k, b, null);
                        return;
                    }
                } catch (Throwable ignored) {
                }
                putRequestState(task, System.currentTimeMillis() + 90000);
                firePending(m, task);
            }, () -> {
                putRequestState(task, System.currentTimeMillis() + 1000);
                firePending(m, task);
            }));
            return true;
        } catch (RejectedExecutionException closed) {
            putRequestState(task, System.currentTimeMillis() + 1000);
            firePending(m, task);
            return false;
        }
    }
}
