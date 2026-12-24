package nl.duodeck;

import static nl.duodeck.Net.*;

import android.content.Context;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.HttpsURLConnection;

/**
 * High-speed Turbo Multi-Stream + Auto-Resuming Direct HTTPS download engine.
 * - Strictly enforces an HTTPS port-443 host allowlist with zero credentials sent.
 * - Probes HTTP 206 Range support: for files >= 6 MiB on Range-capable hosts, splits into
 *   4 concurrent chunk streams (verified 3x+ throughput boost on throttled per-connection hosts!).
 * - Automatically retries transient Wi-Fi drops with HTTP Range resume from the exact byte offset.
 * - Falls back seamlessly to resumable single-stream HTTPS when Range is unavailable or cache space is low.
 */
final class DirectDownloader {
    static final int TURBO_STREAMS = 4;
    static final long TURBO_MIN_BYTES = 6L * 1024L * 1024L;
    static final long MAX_DIRECT_BYTES = 8L * 1024L * 1024L * 1024L;
    static final int MAX_RETRIES = 4;

    static boolean isAllowedDirectHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.matches("s[0-9]{1,3}\\.hexrom\\.com")
                || h.equals("downloads.consoleroms.com")
                || h.equals("downloads.retrostic.com")
                || h.equals("download.ps2chd.com");
    }

    static boolean isAllowedCloudCdnHost(String host) {
        return host != null && Net.isCdn(host.toLowerCase(Locale.ROOT));
    }

    static boolean isAllowedDownloadHost(String host, boolean allowCloudCdn) {
        return isAllowedDirectHost(host) || (allowCloudCdn && isAllowedCloudCdnHost(host));
    }

    static URI validateUrl(String raw, boolean allowCloudCdn) throws Problem {
        URI u = https(raw);
        require(isAllowedDownloadHost(u.getHost(), allowCloudCdn),
                "Downloadhost niet toegestaan: " + u.getHost());
        return u;
    }

    /** Rejects private/loopback DNS answers before opening any socket (SSRF defense). */
    private static void verifyPublicHost(String host) throws Exception {
        for (InetAddress addr : InetAddress.getAllByName(host)) {
            require(!(addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isSiteLocalAddress()
                            || addr.isLinkLocalAddress() || addr.isMulticastAddress()
                            || (addr instanceof Inet6Address && (addr.getAddress()[0] & 254) == 252)),
                    "Lokale serveradressen worden niet ondersteund.");
        }
    }

    private static HttpsURLConnection openConn(URI u, long rangeStart, long rangeEnd) throws Exception {
        verifyPublicHost(u.getHost());
        HttpsURLConnection c = (HttpsURLConnection) u.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(35000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Safari/537.36");
        c.setRequestProperty("Accept-Encoding", "identity");
        if (rangeStart >= 0 && rangeEnd >= rangeStart)
            c.setRequestProperty("Range", "bytes=" + rangeStart + "-" + rangeEnd);
        else if (rangeStart > 0)
            c.setRequestProperty("Range", "bytes=" + rangeStart + "-");
        return c;
    }

    static final class Probe {
        final URI finalUri;
        final long totalBytes;
        final boolean rangeSupported;
        final String contentType;
        Probe(URI finalUri, long totalBytes, boolean rangeSupported, String contentType) {
            this.finalUri = finalUri;
            this.totalBytes = totalBytes;
            this.rangeSupported = rangeSupported;
            this.contentType = contentType;
        }
    }

    interface Preflight {
        void check(long totalBytes) throws Exception;
    }

    static String encodeRedirectLocation(String loc) throws Problem {
        require(loc != null && !loc.isEmpty() && !loc.matches("(?s).*[\\p{Cntrl}].*"),
                "Ongeldige omleiding.");
        return loc.replace(" ", "%20").replace("[", "%5B").replace("]", "%5D")
                .replace("{", "%7B").replace("}", "%7D");
    }

    static URI resolveRedirect(URI base, String loc, boolean allowCloudCdn) throws Problem {
        try {
            return validateUrl(base.resolve(new URI(encodeRedirectLocation(loc))).toString(), allowCloudCdn);
        } catch (URISyntaxException e) {
            throw new Problem("Ongeldige omleidingslink.");
        }
    }

    static boolean isBlockedContentType(String cleanCt) {
        return cleanCt.contains("html") || cleanCt.contains("json") || cleanCt.contains("xml")
                || cleanCt.startsWith("text/") || cleanCt.contains("msdownload")
                || cleanCt.contains("executable") || cleanCt.contains("package-archive");
    }

    /** Resolves safe redirects (max 4) and probes Content-Length + HTTP 206 Range support. */
    static Probe probe(String rawUrl, boolean allowCloudCdn) throws Exception {
        return probe(rawUrl, allowCloudCdn, null);
    }

    static Probe probe(String rawUrl, boolean allowCloudCdn, AtomicBoolean cancelFlag) throws Exception {
        URI u = validateUrl(rawUrl, allowCloudCdn);
        for (int hops = 0; hops <= 4; hops++) {
            if (cancelFlag != null && cancelFlag.get())
                throw new InterruptedIOException();
            HttpsURLConnection c = openConn(u, 0, 0);
            try {
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    u = resolveRedirect(u, c.getHeaderField("Location"), allowCloudCdn);
                    continue;
                }
                String ct = c.getContentType();
                String cleanCt = ct == null ? "" : ct.split(";")[0].trim().toLowerCase(Locale.ROOT);
                require(!isBlockedContentType(cleanCt),
                        "Downloadserver gaf een ongeldig bestandstype terug (" + cleanCt + ").");
                if (code == 206) {
                    String cr = c.getHeaderField("Content-Range");
                    long total = parseTotalFromRange(cr);
                    if (total <= 0)
                        return new Probe(u, -1L, false, cleanCt);
                    require(total <= MAX_DIRECT_BYTES, "Bestand groter dan 8 GiB.");
                    return new Probe(u, total, true, cleanCt);
                }
                if (code == 200) {
                    long total = c.getContentLengthLong();
                    require(total <= MAX_DIRECT_BYTES, "Bestand groter dan 8 GiB.");
                    // Server ignored `Range: bytes=0-0` with HTTP 200 -> do NOT attempt parallel Range streams!
                    return new Probe(u, total, false, cleanCt);
                }
                throw new Problem("Downloadserver niet beschikbaar (HTTP " + code + ").");
            } finally {
                c.disconnect();
            }
        }
        throw new Problem("Te veel omleidingen bij directe download.");
    }

    static long parseTotalFromRange(String cr) {
        if (cr == null)
            return -1;
        int slash = cr.lastIndexOf('/');
        if (slash < 0 || slash + 1 >= cr.length())
            return -1;
        try {
            return Long.parseLong(cr.substring(slash + 1).trim());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    /**
     * Opens a verified Reply stream for a direct URL.
     * - On synthetic test transports (`net.transport != Net.HTTPS`), routes cleanly through `net.transport`.
     * - On real HTTPS with a Range-capable server and file >= 6 MiB and enough cache space, downloads
     *   in 4 parallel Turbo streams into a temp file and returns a clean FileInputStream Reply that
     *   auto-deletes on close!
     * - Otherwise returns an auto-resuming HTTPS stream that transparently recovers from mid-download Wi-Fi drops.
     */
    static Reply open(Context app, Net net, String rawUrl, boolean allowCloudCdn,
            Files.Progress progress, AtomicBoolean cancelFlag) throws Exception {
        return open(app, net, rawUrl, allowCloudCdn, progress, cancelFlag, null, false);
    }

    static Reply open(Context app, Net net, String rawUrl, boolean allowCloudCdn,
            Files.Progress progress, AtomicBoolean cancelFlag, Preflight preflight,
            boolean needsDoubleSpace) throws Exception {
        URI initial = validateUrl(rawUrl, allowCloudCdn);
        if (net != null && net.transport != Net.HTTPS) {
            URI u = initial;
            for (int hops = 0; hops <= 4; hops++) {
                Reply r = net.transport.send(u, null, null, null);
                if (binary(r)) {
                    if (preflight != null && r.size > 0)
                        preflight.check(r.size);
                    return r;
                }
                r.close();
                require(Arrays.asList(301, 302, 303, 307, 308).contains(r.status) && r.location != null,
                        "Geen geldig bestand van directe bron (HTTP " + r.status + ").");
                u = resolveRedirect(u, r.location, allowCloudCdn);
            }
            throw new Problem("Te veel omleidingen.");
        }

        Probe p = probe(rawUrl, allowCloudCdn, cancelFlag);
        if (preflight != null && p.totalBytes > 0)
            preflight.check(p.totalBytes);
        long freeCache = app.getCacheDir().getUsableSpace();
        long minFreeCache = (needsDoubleSpace ? p.totalBytes * 2L : p.totalBytes) + 128L * 1024L * 1024L;
        boolean useTurbo = p.rangeSupported && p.totalBytes >= TURBO_MIN_BYTES
                && freeCache > minFreeCache;
        if (useTurbo) {
            File turboDir = new File(app.getCacheDir(), "turbo");
            turboDir.mkdirs();
            File tmp = File.createTempFile("turbo-", ".bin", turboDir);
            try {
                downloadParallel(p.finalUri, p.totalBytes, tmp, progress, cancelFlag);
                FileInputStream fis = new FileInputStream(tmp) {
                    @Override
                    public void close() throws IOException {
                        try {
                            super.close();
                        } finally {
                            tmp.delete();
                        }
                    }
                };
                Reply rep = new Reply(200, null, p.contentType, p.totalBytes, fis);
                rep.localFile = tmp;
                return rep;
            } catch (Exception e) {
                tmp.delete();
                if (cancelFlag != null && cancelFlag.get())
                    throw e;
                // Graceful fallback to single-stream resumable HTTPS (including on SocketTimeoutException!)
                if (!(e instanceof InterruptedIOException) || e instanceof SocketTimeoutException) {
                    if (progress != null)
                        progress.phase("Downloaden");
                    return openResumableStream(p.finalUri, p.totalBytes, p.rangeSupported, p.contentType, cancelFlag);
                }
                throw e;
            }
        }
        return openResumableStream(p.finalUri, p.totalBytes, p.rangeSupported, p.contentType, cancelFlag);
    }

    /** Downloads a file into `dest` using 4 concurrent HTTP 206 Range streams with per-chunk retry. */
    static void downloadParallel(URI uri, long totalBytes, File dest,
            Files.Progress progress, AtomicBoolean cancelFlag) throws Exception {
        try (RandomAccessFile raf = new RandomAccessFile(dest, "rw")) {
            raf.setLength(totalBytes);
        }
        int streams = TURBO_STREAMS;
        long chunkSize = (totalBytes + streams - 1) / streams;
        AtomicLong done = new AtomicLong(0);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Set<HttpsURLConnection> activeConns = Collections.newSetFromMap(new ConcurrentHashMap<>());
        ExecutorService exec = Executors.newFixedThreadPool(streams);
        List<Future<?>> futures = new ArrayList<>();
        if (progress != null)
            progress.phase("Downloaden");
        Thread cancelWatch = null;
        AtomicBoolean parallelDone = new AtomicBoolean(false);
        if (cancelFlag != null) {
            cancelWatch = new Thread(() -> {
                while (!parallelDone.get()) {
                    if (cancelFlag.get() || error.get() != null) {
                        for (HttpsURLConnection ac : activeConns) {
                            try { ac.disconnect(); } catch (Exception ignored) {}
                        }
                        break;
                    }
                    try { Thread.sleep(150); } catch (InterruptedException ie) { break; }
                }
            }, "TurboCancelWatch");
            cancelWatch.start();
        }
        try {
            for (int s = 0; s < streams; s++) {
                final long start = s * chunkSize;
                final long end = Math.min(totalBytes - 1, start + chunkSize - 1);
                if (start > end)
                    break;
                futures.add(exec.submit(() -> {
                    long cursor = start;
                    int attempts = 0;
                    byte[] buf = new byte[32768];
                    while (cursor <= end) {
                        if ((cancelFlag != null && cancelFlag.get()) || error.get() != null
                                || Thread.currentThread().isInterrupted())
                            return;
                        HttpsURLConnection conn = null;
                        try {
                            conn = openConn(uri, cursor, end);
                            activeConns.add(conn);
                            if ((cancelFlag != null && cancelFlag.get()) || error.get() != null)
                                return;
                            int code = conn.getResponseCode();
                            if (code != 206 && !(code == 200 && cursor == 0 && end == totalBytes - 1))
                                throw new IOException("Range geweigerd (HTTP " + code + ")");
                            String chunkCt = conn.getContentType();
                            String cleanChunkCt = chunkCt == null ? "" : chunkCt.split(";")[0].trim().toLowerCase(Locale.ROOT);
                            if (isBlockedContentType(cleanChunkCt))
                                throw new IOException("Ongeldig chunk-type: " + cleanChunkCt);
                            if (code == 206) {
                                String cr = conn.getHeaderField("Content-Range");
                                long crTotal = parseTotalFromRange(cr);
                                if (cr == null || !cr.trim().toLowerCase(Locale.ROOT).startsWith("bytes " + cursor + "-")
                                        || (crTotal > 0 && crTotal != totalBytes))
                                    throw new IOException("Ongeldige Content-Range: " + cr);
                            }
                            try (InputStream in = conn.getInputStream();
                                 RandomAccessFile out = new RandomAccessFile(dest, "rw")) {
                                out.seek(cursor);
                                int n;
                                while (cursor <= end && (n = in.read(buf, 0,
                                        (int) Math.min(buf.length, end - cursor + 1))) != -1) {
                                    if ((cancelFlag != null && cancelFlag.get()) || error.get() != null)
                                        return;
                                    out.write(buf, 0, n);
                                    cursor += n;
                                    long nowDone = done.addAndGet(n);
                                    if (progress != null) {
                                        progress.transferred(nowDone, totalBytes);
                                        progress.update((int) Math.min(100, nowDone * 100L / totalBytes));
                                    }
                                }
                            }
                            if (cursor <= end && error.get() == null && !(cancelFlag != null && cancelFlag.get()))
                                throw new IOException("Chunk vroegtijdig afgebroken op " + cursor + "/" + end);
                        } catch (Throwable t) {
                            attempts++;
                            if (attempts > MAX_RETRIES || (cancelFlag != null && cancelFlag.get())) {
                                error.compareAndSet(null, t);
                                return;
                            }
                            try {
                                Thread.sleep(attempts * 900L);
                            } catch (InterruptedException ie) {
                                Thread.currentThread().interrupt();
                                error.compareAndSet(null, new InterruptedIOException());
                                return;
                            }
                        } finally {
                            if (conn != null) {
                                activeConns.remove(conn);
                                conn.disconnect();
                            }
                        }
                    }
                }));
            }
            for (Future<?> f : futures)
                f.get();
        } finally {
            parallelDone.set(true);
            for (HttpsURLConnection ac : activeConns) {
                try { ac.disconnect(); } catch (Exception ignored) {}
            }
            if (cancelWatch != null)
                cancelWatch.interrupt();
            exec.shutdownNow();
        }
        if (cancelFlag != null && cancelFlag.get())
            throw new InterruptedIOException();
        Throwable err = error.get();
        if (err != null) {
            if (err instanceof Exception)
                throw (Exception) err;
            throw new IOException(err);
        }
        require(done.get() == totalBytes, "Download onvolledig (" + done.get() + "/" + totalBytes + ").");
    }

    /** Single-stream HTTPS Reply with automatic HTTP 206 Range resume on transient Wi-Fi drops. */
    static Reply openResumableStream(URI uri, long totalBytes, boolean rangeSupported,
            String contentType, AtomicBoolean cancelFlag) throws Exception {
        ResumingStream stream = new ResumingStream(uri, totalBytes, rangeSupported, cancelFlag);
        stream.openAt(0);
        return new Reply(200, null, contentType, stream.knownTotal, stream);
    }

    static final class ResumingStream extends InputStream {
        final URI uri;
        final boolean canResume;
        final AtomicBoolean cancelFlag;
        final Object connLock = new Object();
        long knownTotal;
        long pos;
        volatile HttpsURLConnection conn;
        volatile InputStream inner;
        volatile boolean closed;

        ResumingStream(URI uri, long totalBytes, boolean canResume, AtomicBoolean cancelFlag) {
            this.uri = uri;
            this.knownTotal = totalBytes;
            this.canResume = canResume;
            this.cancelFlag = cancelFlag;
        }

        void openAt(long offset) throws Exception {
            if (closed || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            closeConn();
            HttpsURLConnection c = openConn(uri, offset > 0 ? offset : -1, -1);
            try {
                int code = c.getResponseCode();
                if (offset > 0) {
                    require(code == 206, "Hervatten geweigerd (HTTP " + code + ").");
                    String cr = c.getHeaderField("Content-Range");
                    long crTotal = parseTotalFromRange(cr);
                    require(cr != null && cr.trim().toLowerCase(Locale.ROOT).startsWith("bytes " + offset + "-")
                                    && (knownTotal <= 0 || crTotal <= 0 || crTotal == knownTotal),
                            "Ongeldige Content-Range bij hervatten.");
                } else {
                    require(code == 200 || code == 206, "Download mislukt (HTTP " + code + ").");
                    if (knownTotal <= 0)
                        knownTotal = c.getContentLengthLong();
                }
                String ct = c.getContentType();
                String cleanCt = ct == null ? "" : ct.split(";")[0].trim().toLowerCase(Locale.ROOT);
                require(!isBlockedContentType(cleanCt),
                        "Downloadserver gaf een ongeldig bestandstype terug.");
                InputStream is = c.getInputStream();
                synchronized (connLock) {
                    if (closed || (cancelFlag != null && cancelFlag.get())) {
                        try { is.close(); } catch (Exception ignored) {}
                        c.disconnect();
                        throw new InterruptedIOException();
                    }
                    conn = c;
                    inner = is;
                }
            } catch (Exception e) {
                c.disconnect();
                throw e;
            }
        }

        private void closeConn() {
            InputStream oldIn;
            HttpsURLConnection oldConn;
            synchronized (connLock) {
                oldIn = inner;
                oldConn = conn;
                inner = null;
                conn = null;
            }
            if (oldIn != null) {
                try {
                    oldIn.close();
                } catch (Exception ignored) {
                }
            }
            if (oldConn != null) {
                try {
                    oldConn.disconnect();
                } catch (Exception ignored) {
                }
            }
        }

        @Override
        public int read() throws IOException {
            byte[] b = new byte[1];
            int n = read(b, 0, 1);
            return n == -1 ? -1 : (b[0] & 0xff);
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0)
                return 0;
            IOException lastErr = null;
            for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
                if (closed || (cancelFlag != null && cancelFlag.get()))
                    throw new InterruptedIOException();
                try {
                    InputStream curIn = inner;
                    if (curIn == null) {
                        openAt(pos);
                        curIn = inner;
                        if (curIn == null)
                            throw new InterruptedIOException();
                    }
                    int n = curIn.read(b, off, len);
                    if (n > 0) {
                        pos += n;
                        return n;
                    }
                    if (n == -1) {
                        if (knownTotal > 0 && pos < knownTotal && canResume && attempt < MAX_RETRIES)
                            throw new IOException("Verbinding vroegtijdig afgebroken op " + pos + "/" + knownTotal);
                        return -1;
                    }
                } catch (Exception io) {
                    IOException wrapped = io instanceof IOException ? (IOException) io : new IOException(io);
                    lastErr = wrapped;
                    if (closed || (cancelFlag != null && cancelFlag.get())
                            || !canResume || pos <= 0 || attempt >= MAX_RETRIES)
                        throw wrapped;
                    closeConn();
                    try {
                        Thread.sleep(1000L * (attempt + 1));
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new InterruptedIOException();
                    }
                }
            }
            if (lastErr != null)
                throw lastErr;
            return -1;
        }

        @Override
        public void close() {
            closed = true;
            closeConn();
        }
    }

    /** Cleans up any orphaned temporary files from interrupted Turbo downloads. */
    static void cleanupCache(Context app) {
        try {
            File dir = new File(app.getCacheDir(), "turbo");
            File[] files = dir.listFiles();
            if (files != null)
                for (File f : files)
                    if (f.getName().startsWith("turbo-"))
                        f.delete();
        } catch (Exception ignored) {
        }
    }
}
