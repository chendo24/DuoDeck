package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import java.net.URI;
import java.util.*;
import org.json.*;

/**
 * Lightweight persistent per-host throughput (MB/s EMA) and recent-failure tracker.
 * Lets DuoShop's Direct-First mirror race prefer proven high-throughput CDNs and ready-to-play .chd
 * hosts over merely low-ping but throttled servers, while automatically recovering from temporary
 * server hiccups after FAILURE_TTL_MS.
 */
final class HostSpeed {
    private static final String PREF_KEY = "hostSpeedsV1";
    private static final int MAX_HOSTS = 32;
    private static final long FAILURE_TTL_MS = 15L * 60L * 1000L;
    static final long SINGLE_STREAM_TTL_MS = 15L * 60L * 1000L;
    private static final long MIN_MEASURE_BYTES = 256L * 1024L;
    private static final long MIN_MEASURE_MS = 300L;

    static final class Stat {
        long bps;
        int fails;
        long failAt;
        long updatedAt;
        long singleStreamUntil;

        Stat(long bps, int fails, long failAt, long updatedAt) {
            this(bps, fails, failAt, updatedAt, 0L);
        }

        Stat(long bps, int fails, long failAt, long updatedAt, long singleStreamUntil) {
            this.bps = Math.max(0L, bps);
            this.fails = Math.max(0, fails);
            this.failAt = failAt;
            this.updatedAt = updatedAt;
            this.singleStreamUntil = Math.max(0L, singleStreamUntil);
        }

        int activeFails(long now) {
            return fails > 0 && now - failAt < FAILURE_TTL_MS ? fails : 0;
        }

        boolean preferSingleStream(long now) {
            return singleStreamUntil > now;
        }
    }

    private static final Map<String, Stat> cache = new LinkedHashMap<>();
    private static boolean loaded;

    private static synchronized void ensureLoaded(Context app) {
        if (loaded || app == null)
            return;
        loaded = true;
        try {
            SharedPreferences sp = Transfer.prefs(app);
            String raw = sp.getString(PREF_KEY, "");
            if (raw == null || raw.isEmpty())
                return;
            JSONObject o = new JSONObject(raw);
            Iterator<String> keys = o.keys();
            while (keys.hasNext()) {
                String h = keys.next();
                JSONObject s = o.optJSONObject(h);
                if (s == null || h.isEmpty())
                    continue;
                cache.put(h.toLowerCase(Locale.ROOT), new Stat(
                        s.optLong("bps", 0L),
                        s.optInt("fails", 0),
                        s.optLong("failAt", 0L),
                        s.optLong("ts", 0L),
                        s.optLong("ssUntil", 0L)));
            }
        } catch (Exception ignored) {
        }
    }

    private static synchronized void persistLocked(Context app) {
        if (app == null)
            return;
        try {
            while (cache.size() > MAX_HOSTS) {
                String oldest = null;
                long oldestTs = Long.MAX_VALUE;
                for (Map.Entry<String, Stat> e : cache.entrySet()) {
                    if (e.getValue().updatedAt < oldestTs) {
                        oldestTs = e.getValue().updatedAt;
                        oldest = e.getKey();
                    }
                }
                if (oldest == null)
                    break;
                cache.remove(oldest);
            }
            JSONObject o = new JSONObject();
            for (Map.Entry<String, Stat> e : cache.entrySet()) {
                Stat st = e.getValue();
                o.put(e.getKey(), new JSONObject()
                        .put("bps", st.bps)
                        .put("fails", st.fails)
                        .put("failAt", st.failAt)
                        .put("ts", st.updatedAt)
                        .put("ssUntil", st.singleStreamUntil));
            }
            Transfer.prefs(app).edit().putString(PREF_KEY, o.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    static String hostOf(String url) {
        if (url == null || url.isEmpty())
            return "";
        try {
            URI u = URI.create(url);
            String h = u.getHost();
            return h == null ? "" : h.toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {
            return "";
        }
    }

    /** Records an authentic completed transfer speed (EMA-smoothed) and clears any failure streak. */
    static synchronized void recordSuccess(Context app, String urlOrHost, long bytes, long elapsedMs) {
        String host = urlOrHost != null && urlOrHost.contains("://") ? hostOf(urlOrHost)
                : (urlOrHost == null ? "" : urlOrHost.toLowerCase(Locale.ROOT).trim());
        if (host.isEmpty())
            return;
        ensureLoaded(app);
        long now = System.currentTimeMillis();
        Stat prev = cache.get(host);
        long measured = bytes >= MIN_MEASURE_BYTES && elapsedMs >= MIN_MEASURE_MS
                ? Math.min(250_000_000L, bytes * 1000L / elapsedMs)
                : 0L;
        long nextBps = prev == null ? measured
                : (measured > 0L ? (prev.bps > 0L ? (prev.bps * 3L + measured * 7L) / 10L : measured) : prev.bps);
        long nextSs = prev != null && prev.singleStreamUntil > now ? prev.singleStreamUntil : 0L;
        cache.put(host, new Stat(nextBps, 0, 0L, now, nextSs));
        persistLocked(app);
    }

    /** Records that this host limits parallel chunk connections (HTTP 403/429), preferring 1 stream for 15 min. */
    static synchronized void recordSingleStreamHint(Context app, String urlOrHost) {
        String host = urlOrHost != null && urlOrHost.contains("://") ? hostOf(urlOrHost)
                : (urlOrHost == null ? "" : urlOrHost.toLowerCase(Locale.ROOT).trim());
        if (host.isEmpty())
            return;
        ensureLoaded(app);
        long now = System.currentTimeMillis();
        Stat prev = cache.get(host);
        long until = now + SINGLE_STREAM_TTL_MS;
        cache.put(host, new Stat(
                prev == null ? 0L : prev.bps,
                prev == null ? 0 : prev.activeFails(now),
                prev == null ? 0L : prev.failAt,
                now,
                prev != null ? Math.max(prev.singleStreamUntil, until) : until));
        persistLocked(app);
    }

    static synchronized boolean preferSingleStream(Context app, String urlOrHost) {
        Stat st = stat(app, urlOrHost);
        return st != null && st.preferSingleStream(System.currentTimeMillis());
    }

    /** Records a remote HTTP/slow-mirror failure so mirror races deprioritize this host temporarily. */
    static synchronized void recordFailure(Context app, String urlOrHost) {
        recordFailure(app, urlOrHost, false);
    }

    static synchronized void recordFailure(Context app, String urlOrHost, boolean slowMirror) {
        String host = urlOrHost != null && urlOrHost.contains("://") ? hostOf(urlOrHost)
                : (urlOrHost == null ? "" : urlOrHost.toLowerCase(Locale.ROOT).trim());
        if (host.isEmpty())
            return;
        ensureLoaded(app);
        long now = System.currentTimeMillis();
        Stat prev = cache.get(host);
        int nextFails = (prev == null ? 0 : prev.activeFails(now)) + 1;
        long nextBps = prev == null ? 0L : prev.bps;
        long nextSs = prev != null && prev.singleStreamUntil > now ? prev.singleStreamUntil : 0L;
        // a slow attempt counts as a failure that expires; the measured speed is left as it was
        cache.put(host, new Stat(nextBps, Math.min(5, nextFails), now, now, nextSs));
        persistLocked(app);
    }

    static synchronized Stat stat(Context app, String urlOrHost) {
        String host = urlOrHost != null && urlOrHost.contains("://") ? hostOf(urlOrHost)
                : (urlOrHost == null ? "" : urlOrHost.toLowerCase(Locale.ROOT).trim());
        if (host.isEmpty())
            return null;
        ensureLoaded(app);
        return cache.get(host);
    }

    /**
     * Higher score = better mirror.
     * Priority hierarchy:
     * 1. Healthy hosts over recently failed hosts (15 min decay).
     * 2. Ready-to-play .chd on disc consoles (zero extraction, ~40% smaller).
     * 3. HTTP 206 Range-capable (4-stream Direct Turbo) over single-stream.
     * 4. Proven historical MB/s throughput (when measured), with live probeMs latency tie-breaker.
     */
    static long score(Context app, String url, boolean chd, boolean rangeSupported, long probeMs) {
        long now = System.currentTimeMillis();
        Stat st = stat(app, url);
        int activeFails = st == null ? 0 : st.activeFails(now);
        long s = 0L;
        s -= activeFails * 100_000_000L;
        if (chd)
            s += 30_000_000L;
        if (rangeSupported)
            s += 10_000_000L;
        long bps = st == null ? 0L : st.bps;
        if (bps > 0L) {
            // Up to +5_000_000 points for proven 25+ MB/s throughput; strongly penalize proven < 400 KB/s hosts!
            long kbps = Math.min(25_000L, bps / 1000L);
            s += kbps * 200L;
            if (bps < 400_000L)
                s -= 4_000_000L;
        }
        long clampedMs = probeMs <= 0L || probeMs == Long.MAX_VALUE ? 1500L : Math.min(10_000L, probeMs);
        s += Math.max(0L, 10_000L - clampedMs) * 50L;
        return s;
    }

    static synchronized void clearForTests(Context app) {
        cache.clear();
        loaded = false;
        if (app != null)
            Transfer.prefs(app).edit().remove(PREF_KEY).apply();
    }
}
