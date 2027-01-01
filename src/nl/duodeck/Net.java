package nl.duodeck;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Net {
    static final String API = "https://api.torbox.app/v1/api/";
    static final String USER_AGENT = "DuoShop/0.9.1.6 Android personal";
    static final int MB = 1024 * 1024;
    static final long COOLDOWN_MIN_MS = 15_000L;
    static final long COOLDOWN_DEFAULT_429_MS = 60_000L;
    static final long COOLDOWN_CF_403_MS = 120_000L;
    static final long COOLDOWN_MAX_MS = 86_400_000L;
    static final class PrivateSource extends IOException {}
    static final class Problem extends IOException {
        Problem(String text) {
            super(text);
        }
    }
    static void require(boolean ok, String msg) throws Problem {
        if (!ok)
            throw new Problem(msg);
    }
    static String message(Throwable t) {
        if (t instanceof PrivateSource)
            return "Toegang geweigerd. Controleer je bronsleutel.";
        if (t instanceof Problem)
            return t.getMessage();
        if (isCertError(t))
            return "Beveiligingscertificaat van deze bron is verlopen of ongeldig. Probeer een andere bron.";
        if (t instanceof JSONException)
            return "Onverwachte gegevens. Controleer het bronformaat.";
        if (t instanceof SecurityException)
            return "Geen toegang meer. Kies opnieuw een lokale map of bestand.";
        if (t instanceof InterruptedIOException)
            return "Verbinding onderbroken. Probeer later opnieuw.";
        return "Geen verbinding of toegang. Controleer wifi, bron en opslag.";
    }
    /** Only when the certificate itself was turned down; a server that breaks off for another reason is just out of reach. */
    static boolean isCertError(Throwable t) {
        Throwable cur = t;
        for (int depth = 0; cur != null && depth < 6; depth++, cur = cur.getCause())
            if (cur instanceof java.security.cert.CertificateException
                    || cur instanceof java.security.cert.CertPathValidatorException
                    || cur instanceof javax.net.ssl.SSLPeerUnverifiedException)
                return true;
        return false;
    }
    static String enc(String v) {
        return android.net.Uri.encode(v);
    }
    static byte[] utf(String v) {
        return v.getBytes(StandardCharsets.UTF_8);
    }
    static URI https(String raw) throws Problem {
        try {
            URI u = new URI(raw);
            String h = u.getHost();
            require(raw.length() <= 8192 && "https".equals(u.getScheme()) && h != null
                            && h.matches("(?i)[a-z0-9.-]+\\.[a-z]{2,}") && !h.contains("..")
                            && (u.getPort() == -1 || u.getPort() == 443) && u.getRawUserInfo() == null
                            && u.getRawFragment() == null
                            && u.getRawAuthority().equals(h + (u.getPort() < 0 ? "" : ":443"))
                            && !raw.contains("\\") && !raw.matches("(?i).*%(00|0a|0d|5c).*"),
                    "Alleen een geldige HTTPS-link op poort 443 is toegestaan.");
            return u;
        } catch (URISyntaxException e) {
            throw new Problem("Ongeldige link.");
        }
    }
    static URI metadata(String raw, boolean torznab) throws Problem {
        URI u = https(raw);
        String h = u.getHost().toLowerCase(Locale.ROOT);
        require(!h.equals("torbox.app") && !h.endsWith(".torbox.app") && !isCdn(h) && u.getQuery() == null
                        && u.getPath().matches(
                                torznab ? "/[a-zA-Z0-9_./-]*api/?" : "/[a-zA-Z0-9_./-]+\\.json")
                        && u.getRawPath().equals(u.getPath()) && !u.getPath().contains(".."),
                torznab ? "Gebruik de indexer-URL tot en met /api, zonder sleutel."
                        : "Gebruik een HTTPS-link naar een .json-bestand zonder parameters.");
        return u;
    }
    static boolean isCdn(String h) {
        return h.toLowerCase(Locale.ROOT).matches("(?:[a-z0-9-]+\\.)+tb-cdn\\.(cx|io|pw|sh|st|to|earth)");
    }
    /** Percent-decodes UTF-8 octets strictly without converting '+' to space; throws Problem on malformed '%'. */
    static String decodePercent(String s) throws Problem {
        if (s == null || s.indexOf('%') < 0)
            return s == null ? "" : s;
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '%') {
                require(i + 2 < s.length(), "Ongeldige link.");
                int hi = Character.digit(s.charAt(i + 1), 16);
                int lo = Character.digit(s.charAt(i + 2), 16);
                require(hi >= 0 && lo >= 0, "Ongeldige link.");
                out.write((hi << 4) | lo);
                i += 2;
            } else {
                byte[] utf8 = String.valueOf(ch).getBytes(StandardCharsets.UTF_8);
                out.write(utf8, 0, utf8.length);
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
    /** Decodes valid %XX sequences while preserving literal '%' characters (used for pass-2 secret scan). */
    private static String decodePercentLenient(String s) {
        if (s == null || s.indexOf('%') < 0)
            return s == null ? "" : s;
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '%' && i + 2 < s.length()) {
                int hi = Character.digit(s.charAt(i + 1), 16);
                int lo = Character.digit(s.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    out.write((hi << 4) | lo);
                    i += 2;
                    continue;
                }
            }
            byte[] utf8 = String.valueOf(ch).getBytes(StandardCharsets.UTF_8);
            out.write(utf8, 0, utf8.length);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
    /** Case-insensitive multi-pass secret leak detector (catches raw, percent-encoded, and double-encoded secrets). */
    static boolean containsSecret(String raw, String secret) throws Problem {
        if (raw == null || secret == null || secret.isEmpty())
            return false;
        String needle = secret.toLowerCase(Locale.ROOT);
        if (raw.toLowerCase(Locale.ROOT).contains(needle))
            return true;
        String once = decodePercent(raw);
        if (once.toLowerCase(Locale.ROOT).contains(needle))
            return true;
        String twice = decodePercentLenient(once);
        return twice.toLowerCase(Locale.ROOT).contains(needle);
    }
    static URI cdn(String raw, String key) throws Exception {
        URI u = https(raw);
        require(isCdn(u.getHost()) && !containsSecret(raw, key),
                "Onbekende downloadserver of onveilige link. Download geblokkeerd.");
        return u;
    }
    /** Strict SSRF check: allows only globally routable public IPv4/IPv6 addresses. */
    static boolean isPublicAddress(InetAddress addr) {
        if (addr == null || addr.isAnyLocalAddress() || addr.isLoopbackAddress()
                || addr.isSiteLocalAddress() || addr.isLinkLocalAddress() || addr.isMulticastAddress())
            return false;
        byte[] b = addr.getAddress();
        if (b == null)
            return false;
        if (b.length == 4) {
            int b0 = b[0] & 0xff, b1 = b[1] & 0xff, b2 = b[2] & 0xff;
            if (b0 == 0 || b0 == 10 || b0 == 127 || b0 >= 224)
                return false;
            if (b0 == 100 && (b1 & 0xc0) == 64) // 100.64.0.0/10 CGNAT / Tailscale
                return false;
            if (b0 == 169 && b1 == 254)
                return false;
            if (b0 == 172 && (b1 & 0xf0) == 16)
                return false;
            if (b0 == 192 && b1 == 0 && (b2 == 0 || b2 == 2)) // 192.0.0.0/24, 192.0.2.0/24
                return false;
            if (b0 == 192 && b1 == 168)
                return false;
            if (b0 == 198 && (b1 & 0xfe) == 18) // 198.18.0.0/15 benchmark
                return false;
            if (b0 == 198 && b1 == 51 && b2 == 100) // 198.51.100.0/24 TEST-NET-2
                return false;
            if (b0 == 203 && b1 == 0 && b2 == 113) // 203.0.113.0/24 TEST-NET-3
                return false;
            return true;
        }
        if (b.length == 16) {
            int b0 = b[0] & 0xff, b1 = b[1] & 0xff, b2 = b[2] & 0xff, b3 = b[3] & 0xff;
            if ((b0 & 0xfe) == 0xfc) // fc00::/7 ULA
                return false;
            if ((b0 & 0xe0) != 0x20) // Must be global unicast 2000::/3 (blocks ::/96, ::ffff:0:0/96, 64:ff9b::/96, etc.)
                return false;
            if (b0 == 0x20 && b1 == 0x02) // 6to4 2002::/16
                return false;
            if (b0 == 0x20 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) // Teredo 2001::/32
                return false;
            if (b0 == 0x20 && b1 == 0x01 && b2 == 0x0d && b3 == 0xb8) // Documentation 2001:db8::/32
                return false;
            return true;
        }
        return false;
    }
    static byte[] read(InputStream in, int max) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        AtomicBoolean cancel = currentCancel();
        while (true) {
            if (Thread.currentThread().isInterrupted() || (cancel != null && cancel.get()))
                throw new InterruptedIOException();
            n = in.read(buf);
            if (n < 0)
                break;
            require(n <= max - out.size(), "Bestand of antwoord is te groot.");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
    private long waitUntil;
    android.content.SharedPreferences prefs;
    synchronized void checkQuota() throws Problem {
        long reset = Math.max(waitUntil, prefs == null ? 0 : prefs.getLong("boxUntil", 0));
        long remaining = reset - System.currentTimeMillis();
        if (remaining > 0) {
            long seconds = 1 + (remaining - 1) / 1000;
            throw new Problem("TorBox-limiet. Wacht "
                    + (seconds >= 120 ? (seconds + 59) / 60 + " min" : seconds + " s")
                    + " en probeer opnieuw.");
        }
    }
    synchronized void quota(Reply r) throws Problem {
        if (r.status != 429 && !(r.status == 503 && r.retryAfter != null))
            return;
        long ms = parseRetryAfterMs(r.retryAfter);
        long delay = ms < 0 ? 60_000L : Math.min(COOLDOWN_MAX_MS, Math.max(1000L, ms));
        long existing = prefs == null ? 0 : prefs.getLong("boxUntil", 0);
        waitUntil = Math.max(Math.max(existing, waitUntil), System.currentTimeMillis() + delay);
        if (prefs != null)
            prefs.edit().putLong("boxUntil", waitUntil).apply();
        checkQuota();
    }
    // ---- Polite per-host cooldown (HTTP 429 Retry-After / Cloudflare 403 Cf-Mitigated) ----
    private static final class CooldownEntry {
        final long untilMs;
        final int status;
        final String reason;
        CooldownEntry(long untilMs, int status, String reason) {
            this.untilMs = untilMs;
            this.status = status;
            this.reason = reason;
        }
    }
    private static final int MAX_COOLDOWN_HOSTS = 64;
    private static final Map<String, CooldownEntry> HOST_COOLDOWNS =
            new LinkedHashMap<String, CooldownEntry>(32, .75f, true) {
                private static final long serialVersionUID = 1;
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CooldownEntry> eldest) {
                    return size() > MAX_COOLDOWN_HOSTS;
                }
            };

    static long parseRetryAfterMs(String retryAfter) {
        if (retryAfter == null)
            return -1L;
        String s = retryAfter.trim();
        if (s.isEmpty())
            return -1L;
        try {
            long sec = Long.parseLong(s);
            if (sec >= 0)
                return Math.min(sec, COOLDOWN_MAX_MS / 1000L) * 1000L;
        } catch (NumberFormatException ignored) {
        }
        try {
            long target = ZonedDateTime.parse(s, DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.US))
                    .toInstant().toEpochMilli();
            long delta = target - System.currentTimeMillis();
            if (delta > 0L)
                return delta;
        } catch (Exception ignored) {
        }
        return -1L;
    }

    static long hostCooldownRemainingMs(String host) {
        if (host == null || host.isEmpty())
            return 0L;
        String key = host.toLowerCase(Locale.ROOT);
        synchronized (HOST_COOLDOWNS) {
            CooldownEntry e = HOST_COOLDOWNS.get(key);
            if (e == null)
                return 0L;
            long rem = e.untilMs - System.currentTimeMillis();
            if (rem <= 0L) {
                HOST_COOLDOWNS.remove(key);
                return 0L;
            }
            return rem;
        }
    }

    static void checkHostCooldown(String host) throws Problem {
        if (host == null || host.isEmpty())
            return;
        String key = host.toLowerCase(Locale.ROOT);
        CooldownEntry e;
        long rem;
        synchronized (HOST_COOLDOWNS) {
            e = HOST_COOLDOWNS.get(key);
            if (e == null)
                return;
            rem = e.untilMs - System.currentTimeMillis();
            if (rem <= 0L) {
                HOST_COOLDOWNS.remove(key);
                return;
            }
        }
        long sec = 1L + (rem - 1L) / 1000L;
        String wait = sec < 120 ? sec + " s" : ((sec + 59) / 60) + " min";
        throw new Problem(e.reason + " Wacht " + wait + ".");
    }

    static boolean challenge(int status, String mitigation) {
        return mitigation != null && "challenge".equalsIgnoreCase(mitigation.trim())
                && (status == 403 || status == 200 || status == 503);
    }
    static void recordHostCooldown(String host, int status, String retryAfter, String cfMitigated) {
        if (host == null || host.isEmpty())
            return;
        String key = host.toLowerCase(Locale.ROOT);
        if (isHostOrSub(key, "torbox.app") || isCdn(key))
            return;
        boolean cfChallenge = challenge(status, cfMitigated);
        boolean rateLimited = status == 429;
        boolean busyRetry = status == 503 && retryAfter != null && !retryAfter.trim().isEmpty();
        if (!cfChallenge && !rateLimited && !busyRetry)
            return;
        long parsed = parseRetryAfterMs(retryAfter);
        long waitMs;
        if (parsed > 0L)
            waitMs = Math.max(COOLDOWN_MIN_MS, Math.min(COOLDOWN_MAX_MS, parsed));
        else if (cfChallenge)
            waitMs = COOLDOWN_CF_403_MS;
        else
            waitMs = COOLDOWN_DEFAULT_429_MS;
        String reason = cfChallenge
                ? "Bron vraagt om een browsercontrole (HTTP " + status + ")."
                : "Bron vraagt even te wachten (HTTP " + status + ").";
        long until = System.currentTimeMillis() + waitMs;
        synchronized (HOST_COOLDOWNS) {
            CooldownEntry prev = HOST_COOLDOWNS.get(key);
            if (prev == null || until > prev.untilMs)
                HOST_COOLDOWNS.put(key, new CooldownEntry(until, status, reason));
        }
    }

    static void clearHostCooldown(String host) {
        if (host == null || host.isEmpty())
            return;
        synchronized (HOST_COOLDOWNS) {
            HOST_COOLDOWNS.remove(host.toLowerCase(Locale.ROOT));
        }
    }

    static void clearHostCooldowns() {
        synchronized (HOST_COOLDOWNS) {
            HOST_COOLDOWNS.clear();
        }
    }

    // ---- Shared cooperative socket-cancellation registry (1 lazy daemon, zero per-request threads) ----
    private static final ThreadLocal<AtomicBoolean> CURRENT_CANCEL = new ThreadLocal<>();

    static final class CancelScope implements AutoCloseable {
        private final AtomicBoolean prev;
        CancelScope(AtomicBoolean next) {
            this.prev = CURRENT_CANCEL.get();
            if (next == null)
                CURRENT_CANCEL.remove();
            else
                CURRENT_CANCEL.set(next);
        }
        @Override
        public void close() {
            if (prev == null)
                CURRENT_CANCEL.remove();
            else
                CURRENT_CANCEL.set(prev);
        }
    }

    static CancelScope openCancelScope(AtomicBoolean cancelFlag) {
        return new CancelScope(cancelFlag);
    }

    static AtomicBoolean currentCancel() {
        return CURRENT_CANCEL.get();
    }

    private static final class WatchTarget {
        final AtomicBoolean flag;
        final Thread owner;
        WatchTarget(AtomicBoolean flag, Thread owner) {
            this.flag = flag;
            this.owner = owner;
        }
        boolean cancelled() {
            return (flag != null && flag.get()) || (owner != null && owner.isInterrupted());
        }
    }
    private static final Object WATCH_LOCK = new Object();
    private static final IdentityHashMap<HttpsURLConnection, WatchTarget> WATCHED = new IdentityHashMap<>();
    private static boolean watcherStarted;

    static void registerConnection(HttpsURLConnection c, AtomicBoolean cancelFlag) throws InterruptedIOException {
        if (c == null)
            return;
        AtomicBoolean eff = cancelFlag != null ? cancelFlag : CURRENT_CANCEL.get();
        if ((eff != null && eff.get()) || Thread.currentThread().isInterrupted()) {
            try { c.disconnect(); } catch (Exception ignored) {}
            throw new InterruptedIOException();
        }
        synchronized (WATCH_LOCK) {
            WATCHED.put(c, new WatchTarget(eff, Thread.currentThread()));
            if (!watcherStarted) {
                watcherStarted = true;
                Thread t = new Thread(Net::runCancelWatcher, "NetCancelWatch");
                t.setDaemon(true);
                t.start();
            }
            WATCH_LOCK.notifyAll();
        }
    }

    static void unregisterConnection(HttpsURLConnection c) {
        if (c == null)
            return;
        synchronized (WATCH_LOCK) {
            WATCHED.remove(c);
        }
    }

    static void cancelActive(AtomicBoolean cancelFlag) {
        if (cancelFlag != null)
            cancelFlag.set(true);
        synchronized (WATCH_LOCK) {
            if (!WATCHED.isEmpty())
                WATCH_LOCK.notifyAll();
        }
    }

    static int activeWatchedConnections() {
        synchronized (WATCH_LOCK) {
            return WATCHED.size();
        }
    }

    private static void runCancelWatcher() {
        List<HttpsURLConnection> toClose = new ArrayList<>();
        while (true) {
            toClose.clear();
            synchronized (WATCH_LOCK) {
                while (WATCHED.isEmpty()) {
                    try {
                        WATCH_LOCK.wait();
                    } catch (InterruptedException ignored) {
                    }
                }
                for (Iterator<Map.Entry<HttpsURLConnection, WatchTarget>> it = WATCHED.entrySet().iterator();
                        it.hasNext(); ) {
                    Map.Entry<HttpsURLConnection, WatchTarget> e = it.next();
                    if (e.getValue().cancelled()) {
                        toClose.add(e.getKey());
                        it.remove();
                    }
                }
            }
            for (HttpsURLConnection c : toClose) {
                try { c.disconnect(); } catch (Exception ignored) {}
            }
            synchronized (WATCH_LOCK) {
                if (!WATCHED.isEmpty()) {
                    try {
                        WATCH_LOCK.wait(80L);
                    } catch (InterruptedException ignored) {
                    }
                }
            }
        }
    }

    static class Reply implements AutoCloseable {
        String retryAfter;
        String cfMitigated;
        String expectedSha1 = "", romSha1 = "";
        File localFile;
        long resumedBytes;
        final int status;
        final String location, type;
        final long size;
        final InputStream in;
        Reply(int status, String location, String type, long size, InputStream in) {
            this.status = status;
            this.location = location;
            this.type = type == null ? "" : type.split(";")[0].trim().toLowerCase(Locale.ROOT);
            this.size = size;
            this.in = in;
        }
        public void close() throws IOException {
            in.close();
        }
    }
    interface Transport {
        Reply send(URI u, String bearer, String type, byte[] body) throws Exception;
    }
    /** Explicit credential destinations. The public catalogues and all redirects are anonymous. */
    static boolean credentialEndpoint(URI u, boolean hasBody) {
        if (u == null)
            return false;
        try {
            https(u.toString());
        } catch (Problem invalid) {
            return false;
        }
        if ("webdav.torbox.app".equalsIgnoreCase(u.getHost()))
            return !hasBody && WebDav.origin(u) && !Arrays.asList(u.getPath().split("/", -1)).contains("..");
        String path = u.getRawPath();
        if (path == null || path.contains("..") || path.contains("%"))
            return false;
        if ("api.torbox.app".equalsIgnoreCase(u.getHost()))
            return path.startsWith("/v1/api/");
        if (hasBody || u.getRawQuery() != null)
            return false;
        return "api.github.com".equalsIgnoreCase(u.getHost())
                && path.matches("/repos/chendo24/DuoDeck(?:/releases/(?:latest|assets/[0-9]+))?");
    }
    static final Transport HTTPS = (u, bearer, type, body) -> {
        String hostLow = u.getHost().toLowerCase(Locale.ROOT);
        if (bearer != null) {
            require(credentialEndpoint(u, body != null) && bearer.indexOf('\r') < 0 && bearer.indexOf('\n') < 0,
                    "Onveilige bestemming voor aanmeldgegevens geblokkeerd.");
        }
        if (!isHostOrSub(hostLow, "torbox.app") && !isCdn(hostLow))
            checkHostCooldown(hostLow);
        for (InetAddress addr : InetAddress.getAllByName(u.getHost())) {
            require(isPublicAddress(addr), "Lokale serveradressen worden niet ondersteund.");
        }
        HttpsURLConnection c = (HttpsURLConnection) u.toURL().openConnection();
        registerConnection(c, currentCancel());
        try {
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(12000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", USER_AGENT);
            c.setRequestProperty("Accept-Encoding", "identity");
            if ("api.github.com".equals(hostLow)
                    && u.getPath().matches("/repos/chendo24/DuoDeck/releases/assets/[0-9]+"))
                c.setRequestProperty("Accept", "application/octet-stream");
            if ("webdav.torbox.app".equals(hostLow)) {
                require(WebDav.origin(u) && body == null && type == null && bearer != null,
                        "Onveilig TorBox WebDAV-verzoek.");
                c.setRequestProperty(
                        "Authorization", "Basic " + Base64.getEncoder().encodeToString(utf("torbox:" + bearer)));
            } else if (bearer != null) {
                c.setRequestProperty("Authorization", "Bearer " + bearer);
            }
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", type);
                c.setFixedLengthStreamingMode(body.length);
                try (OutputStream o = c.getOutputStream()) {
                    o.write(body);
                }
            }
            int code = c.getResponseCode();
            String ra = c.getHeaderField("Retry-After");
            String cf = c.getHeaderField("Cf-Mitigated");
            recordHostCooldown(hostLow, code, ra, cf);
            InputStream input = code >= 400 ? c.getErrorStream() : code >= 300 ? null : c.getInputStream();
            return new Reply(code, c.getHeaderField("Location"), c.getContentType(), c.getContentLengthLong(),
                    input == null ? new ByteArrayInputStream(new byte[0]) : input) {
                {
                    retryAfter = ra;
                    cfMitigated = cf;
                }
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        unregisterConnection(c);
                        c.disconnect();
                    }
                }
            };
        } catch (Exception e) {
            unregisterConnection(c);
            c.disconnect();
            throw e;
        }
    };

    static boolean isHostOrSub(String hostLow, String domain) {
        return hostLow != null && (hostLow.equals(domain) || hostLow.endsWith("." + domain));
    }

    static boolean release(URI u) {
        return u.getRawAuthority().equals("github.com") && u.getRawQuery() == null
                && u.getRawPath().matches("/[\\w-]+/[\\w.-]+/releases/download/[\\w.+-]+/[\\w.+-]+")
                && !u.getRawPath().contains("..") && Files.supported(u.getPath());
    }
    final Transport transport;
    /** A user-requested diagnostic must call the actual catalogue, never count a cached page as reachable. */
    final boolean fresh;
    // Opt in only on the built-in public shelf, never a personal library, indexer or diagnostic.
    SearchIndex index;
    boolean localOnly, titlesOnly;
    Net catalogue(boolean bypass, boolean local) {
        Net scoped = new Net(transport, bypass);
        scoped.index = index;
        scoped.localOnly = local;
        scoped.titlesOnly = titlesOnly;
        return scoped;
    }
    Net(Transport t) {
        this(t, false);
    }
    Net(Transport t, boolean fresh) {
        transport = t;
        this.fresh = fresh;
    }
    String meta(String endpoint, String key, String query, boolean torznab) throws Exception {
        URI u = metadata(endpoint, torznab);
        if (torznab) {
            require(key != null, "Voer eerst de indexersleutel in.");
            u = https(endpoint + "?t=search&limit=50&apikey=" + enc(key) + "&q=" + enc(query));
            key = null;
        }
        try (Reply r = transport.send(u, key, null, null)) {
            if (r.status == 401 || r.status == 403)
                throw new PrivateSource();
            require(r.status == 200,
                    "Bron niet beschikbaar (HTTP " + r.status + "). Omleidingen zijn uitgeschakeld.");
            require(torznab ? r.type.contains("xml")
                            : Arrays.asList("application/json", "text/json", "text/plain").contains(r.type),
                    "Bron geeft geen catalogusdata terug.");
            return new String(read(r.in, 6 * MB), StandardCharsets.UTF_8);
        }
    }
    static boolean binary(Reply r) {
        return r.status == 200 && !DirectDownloader.isBlockedContentType(r.type);
    }
    // Only the API can issue a ticket. Never attach credentials, cookies or referrers here.
    Reply download(Box.Ticket ticket, String key) throws Exception {
        URI u = cdn(ticket.url, key);
        for (int hops = 0; hops <= 4; hops++) {
            Reply r = transport.send(u, null, null, null);
            if (r.status == 429 || r.status == 503) {
                try {
                    quota(r);
                } finally {
                    r.close();
                }
                throw new Problem("De TorBox-server is tijdelijk niet beschikbaar.");
            }
            if (binary(r))
                return r;
            r.close();
            require(Arrays.asList(301, 302, 303, 307, 308).contains(r.status) && r.location != null,
                    "Geen geldig bestand van TorBox (HTTP " + r.status + ").");
            try {
                u = cdn(u.resolve(new URI(DirectDownloader.encodeRedirectLocation(r.location))).toString(), key);
            } catch (java.net.URISyntaxException e) {
                throw new Problem("Ongeldige omleiding van TorBox.");
            }
        }
        throw new Problem("Te veel omleidingen.");
    }
}
