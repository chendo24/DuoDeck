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
 * Isolated, bounded bitmap cache. Only built-in feeds can populate picture.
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
    /** A second name for a picture in images, so that one picture takes up its room only once. */
    private static final Map<String, String> ook = new ConcurrentHashMap<>();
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
        if (g.picture != null && !g.picture.isEmpty()) {
            String uk = urlKey(g.picture);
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
        if (Long.valueOf(Long.MAX_VALUE).equals(requests.get(k + "_net"))
                || Long.valueOf(Long.MAX_VALUE).equals(requests.get(k + "_local")))
            return true;
        if (g.picture != null && !g.picture.isEmpty()) {
            String uk = urlKey(g.picture);
            if (Long.valueOf(Long.MAX_VALUE).equals(requests.get(uk + "_net"))
                    || Long.valueOf(Long.MAX_VALUE).equals(requests.get(uk + "_url"))
                    || Long.valueOf(Long.MAX_VALUE).equals(requests.get(uk + "_local")))
                return true;
        }
        return false;
    }

    static boolean loadingUrl(String url) {
        if (url == null || url.isEmpty() || getUrl(url) != null)
            return false;
        Long t = requests.get(urlKey(url) + "_url");
        return t != null && t == Long.MAX_VALUE;
    }
    static URI validate(String link) throws Exception {
        URI u = https(link);
        if (BlueRoms.picture(link) || BlueRoms.screenshot(link)
                || HexRom.picture(link) || ConsoleRoms.picture(link)
                || Retrostic.picture(link) || Ps2Chd.picture(link))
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
                    : g.ref == null ? g.link : g.ref.path() + g.ref.id;
            g.mediaId = digest(utf(new JSONArray(Arrays.asList(g.system, g.title, g.source, g.version,
                    g.file, g.crc32, g.md5, g.sha1, identity)).toString()));
        }
        return g.mediaId;
    }
    static String key(Game g) {
        return id(g) + "_0";
    }
    static Bitmap get(Game g) {
        if (g == null)
            return null;
        // its cover may have changed since a picture was kept under its own name
        Bitmap image = g.picture != null && !g.picture.isEmpty() ? images.get(urlKey(g.picture)) : null;
        return image != null ? image : beeld(key(g));
    }
    static Bitmap decode(Reply r) throws Exception {
        require(r.status == 200 && r.size <= 3 * MB && r.type.matches("image/(png|jpe?g|gif|webp)"),
                "Ongeldige afbeelding.");
        byte[] b = read(r.in, 3 * MB);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        require(o.outMimeType != null && o.outMimeType.matches("image/(png|jpeg|gif|webp)")
                        && o.outWidth > 0 && o.outHeight > 0 && o.outWidth <= 4096
                        && o.outHeight <= 4096 && (long) o.outWidth * o.outHeight <= 6000000,
                "Geen ondersteund spelbeeld.");
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 960) o.inSampleSize *= 2;
        Bitmap image = BitmapFactory.decodeByteArray(b, 0, b.length, o);
        require(image != null, "Onleesbaar spelbeeld.");
        return image;
    }
    static File file(Context c, String key) {
        return new File(new File(c.getCacheDir(), "beelden"), key + ".png");
    }
    /** Holds the key of the picture that belongs to this second name: a picture is kept only once. */
    private static File verwijzing(Context c, String key) {
        return new File(new File(c.getCacheDir(), "beelden"), key + ".zie");
    }
    /** A picture from the disk, by its own or by its second name. */
    private static Bitmap lees(Context c, String key) {
        File f = file(c, key), zie = verwijzing(c, key);
        long nu = System.currentTimeMillis();
        if (!f.isFile() && zie.isFile()) {
            String echt = "";
            try (InputStream in = new FileInputStream(zie)) {
                echt = new String(read(in, 200), java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception ignored) {
            }
            f = file(c, echt.matches("url_[0-9a-f]{64}") ? echt : key);
            if (f.isFile())
                zie.setLastModified(nu);
            else
                zie.delete();
        }
        if (!f.isFile())
            return null;
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b != null)
            f.setLastModified(nu);
        return b;
    }
    /** Keeps a picture that is already on the screen, and under its second name when it has one. */
    private static void bewaar(Context c, String key, Bitmap b, String ook) {
        inpakker.execute(() -> {
            try {
                if (b != null)
                    store(c, key, b);
                if (ook != null)
                    storeAlias(c, key, ook);
            } catch (Exception ignored) {
            }
        });
    }
    private static long opSchijf = -1;
    static synchronized void store(Context c, String key, Bitmap b) throws Exception {
        File f = file(c, key), dir = f.getParentFile();
        dir.mkdirs();
        File tmp = File.createTempFile("pic", ".tmp", dir);
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                require(b.compress(Bitmap.CompressFormat.PNG, 95, out), "Beeld niet bewaard.");
            }
            require(tmp.renameTo(f), "Beeld niet bewaard.");
            opSchijf = opSchijf < 0 ? KAST + 1 : opSchijf + f.length();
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
        if (Main.live != m)
            return;
        wacht = null;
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
        for (Game g : nieuw)
            for (Game d : daar)
                if (d != null && (id(d).equals(id(g)) || !g.picture.isEmpty() && g.picture.equals(d.picture)))
                    return true;
        return false;
    }
    /** Only the rows that draw a picture are drawn again; building all rows anew is kept for when something else changed. */
    private static void rijen(Main m, ListView lijst, boolean vol) {
        if (vol || mist(m, lijst)) {
            lijst.invalidateViews();
            return;
        }
        for (int i = 0; i < lijst.getChildCount(); i++)
            if (lijst.getChildAt(i) instanceof BiebRij)
                lijst.getChildAt(i).invalidate();
    }
    /** A library row asks for its missing cover while it is built, so then it has to be built again. */
    private static boolean mist(Main m, ListView lijst) {
        if (m.libraryMgr == null || !m.libraryMgr.visible())
            return false;
        for (int i = 0; i < lijst.getChildCount(); i++) {
            Library.Item it = m.libraryMgr.selectedItem(lijst.getFirstVisiblePosition() + i);
            Game g = it == null ? null : it.resolved;
            if (g != null && !g.picture.isEmpty() && get(g) == null)
                return true;
        }
        return false;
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
        try (Reply r = Net.HTTPS.send(initial, null, null, null)) {
            if (r.status == 200)
                return decode(r);
            throw new Problem("Afbeelding niet beschikbaar (HTTP " + r.status + ").");
        }
    }
    static synchronized void storeAlias(Context c, String srcKey, String dstKey) throws IOException {
        File zie = verwijzing(c, dstKey);
        if (srcKey.equals(dstKey) || zie.isFile() || file(c, dstKey).isFile() || !file(c, srcKey).isFile())
            return;
        try (FileOutputStream out = new FileOutputStream(zie)) {
            out.write(utf(srcKey));
        }
    }
    static void load(Main m, Game g) {
        if (g == null)
            return;
        String k = key(g);
        if (get(g) != null)
            return;
        String url = g.guide && Guide.all.containsKey(g.system) ? Guide.all.get(g.system).thumbnail(g.edition)
                                                                : g.picture;
        boolean remote = !g.offline && !url.isEmpty();
        boolean useUrlKey = !g.picture.isEmpty() && !g.guide && !g.offline;
        String cacheKey = useUrlKey ? urlKey(url) : k;
        String task = cacheKey + (remote ? "_net" : "_local");
        long state = requests.getOrDefault(task, 0L);
        if (state > System.currentTimeMillis()) {
            if (state == Long.MAX_VALUE)
                naarVoren(task);
            return;
        }
        requests.put(task, Long.MAX_VALUE);
        try {
            pool.execute(new Taak(task, () -> {
                Main target = Main.live != null ? Main.live : m;
                try {
                    Bitmap b = lees(m, cacheKey);
                    if (b == null && !cacheKey.equals(k))
                        b = lees(m, k);
                    if (b == null && !url.isEmpty() && !cacheKey.equals(urlKey(url)))
                        b = lees(m, urlKey(url));
                    boolean vers = b == null && remote;
                    if (vers)
                        b = fetchImage(validate(url));
                    if (b != null) {
                        b.prepareToDraw();
                        // here, so that the first frame with this cover does not have to
                        Kleuren.meetVast(g, b);
                        recordLoaded(cacheKey, b);
                        String tweede = cacheKey.equals(k) ? null : k;
                        if (tweede != null) {
                            ook.put(k, cacheKey);
                            loadedAt.put(k, SystemClock.uptimeMillis());
                        }
                        requests.remove(task);
                        target.ui.post(() -> redraw(target, g));
                        if (vers || tweede != null)
                            bewaar(m, cacheKey, vers ? b : null, tweede);
                        return;
                    }
                } catch (Throwable ignored) {
                }
                requests.put(task, System.currentTimeMillis() + 90000);
                // the home made cover takes its place
                target.ui.post(() -> {
                    if (Main.live != target)
                        return;
                    target.redrawShelves();
                    if (target.primary.mobile() && target.primary.solo.phone != null)
                        target.primary.solo.phone.redraw();
                });
            }, () -> requests.remove(task)));
        } catch (RejectedExecutionException closed) {
            requests.remove(task);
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
                om = Math.max(om, nu + requests.getOrDefault(urlKey(url) + "_url", 0L) - System.currentTimeMillis());
            }
            Motion.straks(v, om - nu + 20);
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
        String task = k + "_url";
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
        requests.put(task, Long.MAX_VALUE);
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
                requests.put(task, System.currentTimeMillis() + 90000);
                firePending(m, task);
            }, () -> {
                requests.put(task, System.currentTimeMillis() + 1000);
                firePending(m, task);
            }));
            return true;
        } catch (RejectedExecutionException closed) {
            requests.put(task, System.currentTimeMillis() + 1000);
            firePending(m, task);
            return false;
        }
    }
}
