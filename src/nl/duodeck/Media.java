package nl.duodeck;
import static nl.duodeck.Net.*;
import static nl.duodeck.Catalog.Game;
import android.content.Context;
import android.graphics.*;
import android.util.LruCache;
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
    static JSONObject pins;
    static boolean retry;
    static final ThreadPoolExecutor pool = new ThreadPoolExecutor(3, 3, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(64), new ThreadPoolExecutor.AbortPolicy());
    static final LruCache<String, Bitmap> images = new LruCache<String, Bitmap>(32 * MB) {
        protected int sizeOf(String k, Bitmap b) {
            return b.getAllocationByteCount();
        }
    };
    static final Map<String, Long> requests = new ConcurrentHashMap<>();
    static void init(Context c) {
        if (pins != null)
            return;
        try (InputStream in = c.getAssets().open("media.json")) {
            pins = new JSONObject(new String(read(in, MB), "UTF-8"));
        } catch (Exception e) {
            pins = new JSONObject();
        }
    }
    static String universal(String repo, String link) {
        if (link.startsWith("https://db.universal-team.net/assets/images/images/")
                || link.startsWith("https://db.universal-team.net/assets/images/icons/")
                || repo.matches("[A-Za-z0-9._-]+/[A-Za-z0-9_.-]+")
                        && link.startsWith("https://raw.githubusercontent.com/" + repo + "/"))
            return link;
        return "";
    }
    static URI validate(String link) throws Exception {
        URI u = https(link);
        if (link.startsWith(Makers.ART) && Makers.reviewed.containsKey(link.substring(Makers.ART.length())))
            return u;
        require((u.getHost().equals("raw.githubusercontent.com")
                        || u.getHost().equals("db.universal-team.net")
                                && u.getPath().startsWith("/assets/images/"))
                        && u.getRawQuery() == null && u.getPort() == -1 && !u.getPath().contains("..")
                        && !u.getRawPath().matches("(?i).*%(2f|5c).*")
                        && u.getPath().matches(
                                "(?i)/[a-z0-9_ ()+/.,!'\\[\\]$@%~-]{1,430}\\.(png|jpe?g|gif|webp)"),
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
        if (g.mediaId == null)
            g.mediaId = digest(utf(
                    new JSONArray(Arrays.asList(g.system, g.title, g.source, g.version, g.file, g.crc32,
                                          g.md5, g.sha1, g.ref == null ? g.link : g.ref.path() + g.ref.id))
                            .toString()));
        return g.mediaId;
    }
    static String key(Game g) {
        return id(g) + "_" + Scraper.info(g).id;
    }
    static Bitmap get(Game g) {
        if (g == null)
            return null;
        Bitmap image = images.get(key(g));
        return image != null ? image : images.get(id(g) + "_0");
    }
    static Bitmap decode(Reply r) throws Exception {
        require(r.status == 200 && r.size <= 3 * MB && r.type.matches("image/(png|jpeg|gif|webp)"),
                "Ongeldige afbeelding.");
        byte[] b = read(r.in, 3 * MB);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        require(r.type.equals(o.outMimeType) && o.outWidth > 0 && o.outHeight > 0 && o.outWidth <= 4096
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
        if (m.current != null)
            m.current.getWindow().getDecorView().invalidate();
        if (m.primary.getChildAt(0) instanceof ContextCard)
            m.primary.getChildAt(0).invalidate();
        if (m.second != null)
            m.second.invalidate();
    }
    static void load(Main m, Game g) {
        if (g == null)
            return;
        String k = key(g);
        if (images.get(k) != null)
            return;
        String url = g.guide && Guide.all.containsKey(g.system) ? Guide.all.get(g.system).thumbnail(g.edition)
                                                                : pins.optString(g.link, g.picture);
        boolean remote = !g.offline && !url.isEmpty() && Scraper.info(g).id == 0;
        String task = k + (remote ? "_net" : "_local");
        if (requests.getOrDefault(task, 0L) > System.currentTimeMillis())
            return;
        requests.put(task, Long.MAX_VALUE);
        try {
            pool.execute(() -> {
                try {
                    File f = file(m, k);
                    Bitmap b = f.isFile() ? BitmapFactory.decodeFile(f.getPath()) : null;
                    if (b == null && remote) {
                        try (Reply r = Net.HTTPS.send(validate(url), null, null, null)) {
                            b = decode(r);
                        }
                        store(m, k, b);
                    }
                    if (b != null) {
                        images.put(k, b);
                        m.ui.post(() -> redraw(m));
                        requests.remove(task);
                        return;
                    }
                } catch (Exception ignored) {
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
}
