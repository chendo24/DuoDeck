package nl.duodeck;
import static nl.duodeck.Net.*;
import static nl.duodeck.Catalog.Game;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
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
    static boolean retry;
    static final ThreadPoolExecutor pool = new ThreadPoolExecutor(3, 3, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(64), new ThreadPoolExecutor.AbortPolicy());
    /** Room for every cover on a full shelf, the box above it and its pictures. */
    private static final int RUIMTE = (int) Math.max(32 * MB, Math.min(72 * MB, Runtime.getRuntime().maxMemory() / 4));
    static final LruCache<String, Bitmap> images = new LruCache<String, Bitmap>(RUIMTE) {
        protected int sizeOf(String k, Bitmap b) {
            return b.getAllocationByteCount();
        }
    };
    static final LruCache<String, Bitmap> blurs = new LruCache<>(96);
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
        images.put(key, b);
        loadedAt.put(key, SystemClock.uptimeMillis());
        try {
            Bitmap amb = makeAmbient(b);
            if (amb != null)
                blurs.put(key, amb);
        } catch (Throwable ignored) {
        }
    }

    /** Fast 3-pass separable Gaussian-like bokeh backdrop (36x36) with subtle saturation boost. */
    static Bitmap makeAmbient(Bitmap src) {
        if (src == null || src.isRecycled() || src.getWidth() < 4 || src.getHeight() < 4)
            return null;
        final int w = 36, h = 36;
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        if (small.getConfig() != Bitmap.Config.ARGB_8888) {
            Bitmap copy = small.copy(Bitmap.Config.ARGB_8888, true);
            if (small != src)
                small.recycle();
            small = copy;
        }
        if (small == null)
            return null;
        int[] pix = new int[w * h];
        int[] tmp = new int[w * h];
        small.getPixels(pix, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            // Horizontal 5-tap blur
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    int r = 0, g = 0, b = 0;
                    for (int k = -2; k <= 2; k++) {
                        int sx = Math.max(0, Math.min(w - 1, x + k));
                        int c = pix[row + sx];
                        r += (c >> 16) & 0xff;
                        g += (c >> 8) & 0xff;
                        b += c & 0xff;
                    }
                    tmp[row + x] = 0xff000000 | ((r / 5) << 16) | ((g / 5) << 8) | (b / 5);
                }
            }
            // Vertical 5-tap blur
            for (int x = 0; x < w; x++) {
                for (int y = 0; y < h; y++) {
                    int r = 0, g = 0, b = 0;
                    for (int k = -2; k <= 2; k++) {
                        int sy = Math.max(0, Math.min(h - 1, y + k));
                        int c = tmp[sy * w + x];
                        r += (c >> 16) & 0xff;
                        g += (c >> 8) & 0xff;
                        b += c & 0xff;
                    }
                    pix[y * w + x] = 0xff000000 | ((r / 5) << 16) | ((g / 5) << 8) | (b / 5);
                }
            }
        }
        // Subtle saturation & rich atmospheric depth so foreground box art pops cleanly.
        for (int i = 0; i < pix.length; i++) {
            int c = pix[i];
            float r = ((c >> 16) & 0xff) / 255f;
            float g = ((c >> 8) & 0xff) / 255f;
            float b = (c & 0xff) / 255f;
            float luma = 0.299f * r + 0.587f * g + 0.114f * b;
            r = Math.max(0f, Math.min(1f, (luma + (r - luma) * 1.24f) * 0.84f));
            g = Math.max(0f, Math.min(1f, (luma + (g - luma) * 1.24f) * 0.84f));
            b = Math.max(0f, Math.min(1f, (luma + (b - luma) * 1.24f) * 0.84f));
            pix[i] = 0xff000000 | ((int) (r * 255f) << 16) | ((int) (g * 255f) << 8) | (int) (b * 255f);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(pix, 0, w, 0, 0, w, h);
        if (small != src)
            small.recycle();
        return out;
    }

    static Bitmap ambient(Game g) {
        if (g == null)
            return null;
        String uk = g.picture != null && !g.picture.isEmpty() ? urlKey(g.picture) : null;
        if (uk != null) {
            Bitmap ub = blurs.get(uk);
            if (ub != null)
                return ub;
        }
        String k = key(g);
        Bitmap b = blurs.get(k);
        if (b != null)
            return b;
        Bitmap cover = get(g);
        if (cover == null)
            return null;
        b = makeAmbient(cover);
        if (b != null)
            blurs.put(uk != null ? uk : k, b);
        return b;
    }

    static Bitmap ambientUrl(String url) {
        if (url == null || url.isEmpty())
            return null;
        String k = urlKey(url);
        Bitmap b = blurs.get(k);
        if (b != null)
            return b;
        Bitmap cover = images.get(k);
        if (cover == null)
            return null;
        b = makeAmbient(cover);
        if (b != null)
            blurs.put(k, b);
        return b;
    }

    static int alphaForKey(String k) {
        if (!Motion.enabled())
            return 255;
        Long t = loadedAt.get(k);
        if (t == null)
            return 255;
        long dt = SystemClock.uptimeMillis() - t;
        if (dt >= FADE_MS)
            return 255;
        if (dt <= 0)
            return 0;
        return Math.max(0, Math.min(255, Math.round(255f * Motion.easeOutCubic(dt / (float) FADE_MS))));
    }

    static int alpha(Game g) {
        if (g == null)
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
        return url == null || url.isEmpty() ? 255 : alphaForKey(urlKey(url));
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
        Bitmap image = beeld(key(g));
        if (image != null)
            return image;
        image = images.get(id(g) + "_0");
        if (image != null)
            return image;
        return g.picture != null && !g.picture.isEmpty() ? images.get(urlKey(g.picture)) : null;
    }
    static Bitmap decode(Reply r) throws Exception {
        require(r.status == 200 && r.size <= 3 * MB && r.type.matches("image/(png|jpeg|gif|webp)"),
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
    static synchronized void store(Context c, String key, Bitmap b) throws Exception {
        File f = file(c, key), dir = f.getParentFile();
        dir.mkdirs();
        File tmp = File.createTempFile("pic", ".tmp", dir);
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                require(b.compress(Bitmap.CompressFormat.PNG, 95, out), "Beeld niet bewaard.");
            }
            require(tmp.renameTo(f), "Beeld niet bewaard.");
            File[] files = dir.listFiles();
            if (files != null) {
                Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
                long n = 0;
                for (File item : files)
                    if ((n += item.length()) > 56 * MB)
                        item.delete();
            }
        } finally {
            tmp.delete();
        }
    }
    static void redraw(Main m) {
        if (Main.live != m)
            return;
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
            page.list.invalidateViews();
        if (m.current != null)
            m.current.getWindow().getDecorView().invalidate();
        m.invalidateTop(false);
        if (m.second != null) {
            m.second.invalidate();
            if (m.second.listShelf != null)
                m.second.listShelf.redraw();
            if (m.second.getChildAt(0) instanceof Remote) {
                Remote rem = (Remote) m.second.getChildAt(0);
                if (rem.choices != null)
                    rem.choices.invalidateViews();
            }
        }
    }
    static Bitmap fetchImage(URI initial) throws Exception {
        try (Reply r = Net.HTTPS.send(initial, null, null, null)) {
            if (r.status == 200)
                return decode(r);
            throw new Problem("Afbeelding niet beschikbaar (HTTP " + r.status + ").");
        }
    }
    static synchronized void storeAlias(Context c, String srcKey, String dstKey, Bitmap b) {
        if (srcKey == null || dstKey == null || srcKey.equals(dstKey))
            return;
        File dst = file(c, dstKey);
        if (dst.isFile())
            return;
        File src = file(c, srcKey);
        if (src.isFile()) {
            try {
                dst.getParentFile().mkdirs();
                android.system.Os.link(src.getPath(), dst.getPath());
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            store(c, dstKey, b);
        } catch (Exception ignored) {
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
        if (requests.getOrDefault(task, 0L) > System.currentTimeMillis())
            return;
        requests.put(task, Long.MAX_VALUE);
        try {
            pool.execute(() -> {
                try {
                    File f = file(m, cacheKey);
                    Bitmap b = f.isFile() ? BitmapFactory.decodeFile(f.getPath()) : null;
                    if (b == null && !cacheKey.equals(k)) {
                        File kf = file(m, k);
                        if (kf.isFile())
                            b = BitmapFactory.decodeFile(kf.getPath());
                    }
                    if (b == null && !url.isEmpty() && !cacheKey.equals(urlKey(url))) {
                        File uf = file(m, urlKey(url));
                        if (uf.isFile())
                            b = BitmapFactory.decodeFile(uf.getPath());
                    }
                    if (b == null && remote) {
                        b = fetchImage(validate(url));
                        try {
                            store(m, cacheKey, b);
                        } catch (Exception ignored) {
                        }
                    }
                    if (b != null) {
                        recordLoaded(cacheKey, b);
                        if (!cacheKey.equals(k)) {
                            ook.put(k, cacheKey);
                            loadedAt.put(k, SystemClock.uptimeMillis());
                            storeAlias(m, cacheKey, k, b);
                        }
                        Main target = Main.live != null ? Main.live : m;
                        target.ui.post(() -> redraw(target));
                        requests.remove(task);
                        return;
                    }
                } catch (Throwable ignored) {
                }
                requests.put(task, System.currentTimeMillis() + 90000);
            });
        } catch (RejectedExecutionException full) {
            requests.remove(task);
            if (!retry) {
                retry = true;
                m.ui.postDelayed(() -> {
                    retry = false;
                    if (m == Main.live)
                        m.shelf().selection(false);
                }, 1000);
            }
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
    static String urlKey(String url) {
        return "url_" + digest(utf(url));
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
        final URI checked;
        try {
            checked = validate(url);
        } catch (Exception invalid) {
            return false;
        }
        String k = urlKey(url);
        if (images.get(k) != null) {
            if (onReady != null)
                m.ui.post(() -> { if (Main.live == m) onReady.run(); });
            return true;
        }
        String task = k + "_url";
        long state = requests.getOrDefault(task, 0L);
        if (state == Long.MAX_VALUE) {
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
            pool.execute(() -> {
                try {
                    File f = file(m, k);
                    Bitmap b = f.isFile() ? BitmapFactory.decodeFile(f.getPath()) : null;
                    if (b == null) {
                        b = fetchImage(checked);
                        try {
                            store(m, k, b);
                        } catch (Exception ignored) {
                        }
                    }
                    if (b != null) {
                        recordLoaded(k, b);
                        requests.remove(task);
                        firePending(m, task);
                        return;
                    }
                } catch (Throwable ignored) {
                }
                requests.put(task, System.currentTimeMillis() + 90000);
                firePending(m, task);
            });
            return true;
        } catch (RejectedExecutionException full) {
            requests.put(task, System.currentTimeMillis() + 1000);
            pendingCallbacks.remove(task);
            return false;
        }
    }
}
