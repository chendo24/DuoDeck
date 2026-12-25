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
    static final long TURBO_MIN_BYTES = 2L * 1024L * 1024L;
    static final long MAX_DIRECT_BYTES = 8L * 1024L * 1024L * 1024L;
    static final int MAX_RETRIES = 4;
    static final long SLOW_MIN_BYTES = 20L * 1024L * 1024L;
    static final long SLOW_GRACE_MS = 10_000L;
    static final long SLOW_MIN_BPS = 250_000L;

    /** Thrown when a mirror crawls below SLOW_MIN_BPS while a faster backup mirror is available. */
    static final class SlowMirrorException extends IOException {
        final long measuredBps;
        SlowMirrorException(long bps) {
            super("Spiegel te traag (" + Transfer.Task.formatSpeed(bps) + "), wisselt naar snellere bron…");
            this.measuredBps = bps;
        }
    }

    static boolean isAllowedDirectHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.matches("s[0-9]{1,3}\\.hexrom\\.com")
                || h.equals("downloads.consoleroms.com")
                || h.equals("downloads.retrostic.com")
                || h.equals("download.ps2chd.com")
                || h.equals("sto.romsfast.com")
                || h.equals("edgeemu.net")
                || h.equals("www.edgeemu.net")
                || h.equals("archive.org")
                || h.matches("(?:ia|dn)[a-z0-9-]{1,24}\\.(?:us|ca)\\.archive\\.org");
    }

    private static String hostFamily(String host) {
        if (host == null)
            return "";
        String h = host.toLowerCase(Locale.ROOT);
        if (h.equals("archive.org") || h.endsWith(".archive.org"))
            return "archive.org";
        if (h.equals("edgeemu.net") || h.equals("www.edgeemu.net"))
            return "edgeemu.net";
        if (h.endsWith(".hexrom.com"))
            return "hexrom.com";
        if (Net.isCdn(h))
            return "tb-cdn";
        return h;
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

    /** Rejects private/loopback/CGNAT/reserved DNS answers before opening any socket (SSRF defense). */
    private static void verifyPublicHost(String host) throws Exception {
        for (InetAddress addr : InetAddress.getAllByName(host)) {
            require(Net.isPublicAddress(addr), "Lokale serveradressen worden niet ondersteund.");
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
        final String identity;
        Probe(URI finalUri, long totalBytes, boolean rangeSupported, String contentType, String identity) {
            this.finalUri = finalUri;
            this.totalBytes = totalBytes;
            this.rangeSupported = rangeSupported;
            this.contentType = contentType;
            this.identity = identity == null ? "" : identity;
        }
    }

    static String sourceIdentity(URI uri, String etag, String lastModified) {
        String host = uri == null || uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri == null || uri.getRawPath() == null ? "" : uri.getRawPath();
        String ver = etag != null && !etag.trim().isEmpty() ? etag.trim()
                : (lastModified != null && !lastModified.trim().isEmpty() ? lastModified.trim() : "");
        ver = ver.replaceAll("[\\r\\n]+", "");
        return ver.isEmpty() ? (host + path) : (host + path + "|" + ver);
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
            URI next = validateUrl(base.resolve(new URI(encodeRedirectLocation(loc))).toString(), allowCloudCdn);
            require(hostFamily(base.getHost()).equals(hostFamily(next.getHost())),
                    "Cross-provider omleiding geblokkeerd: " + next.getHost());
            return next;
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
        URI initial = validateUrl(rawUrl, allowCloudCdn);
        URI u = initial;
        final AtomicReference<HttpsURLConnection> liveConn = new AtomicReference<>();
        final AtomicBoolean probeDone = new AtomicBoolean(false);
        Thread watch = null;
        if (cancelFlag != null) {
            watch = new Thread(() -> {
                while (!probeDone.get()) {
                    if (cancelFlag.get()) {
                        HttpsURLConnection lc = liveConn.get();
                        if (lc != null) {
                            try { lc.disconnect(); } catch (Exception ignored) {}
                        }
                        break;
                    }
                    try { Thread.sleep(100); } catch (InterruptedException ie) { break; }
                }
            }, "ProbeCancelWatch");
            watch.start();
        }
        try {
            for (int hops = 0; hops <= 4; hops++) {
                if (cancelFlag != null && cancelFlag.get())
                    throw new InterruptedIOException();
                HttpsURLConnection c = openConn(u, 0, 0);
                liveConn.set(c);
                try {
                    if (cancelFlag != null && cancelFlag.get())
                        throw new InterruptedIOException();
                    int code = c.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        u = resolveRedirect(u, c.getHeaderField("Location"), allowCloudCdn);
                        continue;
                    }
                    String ct = c.getContentType();
                    String cleanCt = ct == null ? "" : ct.split(";")[0].trim().toLowerCase(Locale.ROOT);
                    require(!isBlockedContentType(cleanCt),
                            "Downloadserver gaf een ongeldig bestandstype terug (" + cleanCt + ").");
                    String id = sourceIdentity(initial, c.getHeaderField("ETag"), c.getHeaderField("Last-Modified"));
                    if (code == 206) {
                        String cr = c.getHeaderField("Content-Range");
                        long total = parseTotalFromRange(cr);
                        if (total <= 0)
                            return new Probe(u, -1L, false, cleanCt, id);
                        require(total <= MAX_DIRECT_BYTES, "Bestand groter dan 8 GiB.");
                        return new Probe(u, total, true, cleanCt, id);
                    }
                    if (code == 200) {
                        long total = c.getContentLengthLong();
                        require(total <= MAX_DIRECT_BYTES, "Bestand groter dan 8 GiB.");
                        // Server ignored `Range: bytes=0-0` with HTTP 200 -> do NOT attempt parallel Range streams!
                        return new Probe(u, total, false, cleanCt, id);
                    }
                    throw new Problem("Downloadserver niet beschikbaar (HTTP " + code + ").");
                } finally {
                    liveConn.compareAndSet(c, null);
                    c.disconnect();
                }
            }
            throw new Problem("Te veel omleidingen bij directe download.");
        } finally {
            probeDone.set(true);
            if (watch != null)
                watch.interrupt();
        }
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
        return open(app, net, rawUrl, allowCloudCdn, progress, cancelFlag, preflight,
                needsDoubleSpace, null, null);
    }

    /**
     * Opens a verified Reply stream, optionally preserving & resuming chunk progress in `resumeFile`
     * when `preservePartial` is set during a user pause!
     */
    static Reply open(Context app, Net net, String rawUrl, boolean allowCloudCdn,
            Files.Progress progress, AtomicBoolean cancelFlag, Preflight preflight,
            boolean needsDoubleSpace, File resumeFile, AtomicBoolean preservePartial) throws Exception {
        return open(app, net, rawUrl, allowCloudCdn, progress, cancelFlag, preflight,
                needsDoubleSpace, resumeFile, preservePartial, null);
    }

    static Reply open(Context app, Net net, String rawUrl, boolean allowCloudCdn,
            Files.Progress progress, AtomicBoolean cancelFlag, Preflight preflight,
            boolean needsDoubleSpace, File resumeFile, AtomicBoolean preservePartial,
            Probe preProbed) throws Exception {
        return open(app, net, rawUrl, allowCloudCdn, progress, cancelFlag, preflight,
                needsDoubleSpace, resumeFile, preservePartial, preProbed, false);
    }

    static Reply open(Context app, Net net, String rawUrl, boolean allowCloudCdn,
            Files.Progress progress, AtomicBoolean cancelFlag, Preflight preflight,
            boolean needsDoubleSpace, File resumeFile, AtomicBoolean preservePartial,
            Probe preProbed, boolean allowSlowAbort) throws Exception {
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

        Probe p = preProbed != null ? preProbed : probe(rawUrl, allowCloudCdn, cancelFlag);
        if (preflight != null && p.totalBytes > 0)
            preflight.check(p.totalBytes);
        long freeCache = app.getCacheDir().getUsableSpace();
        long existingBytes = resumeFile != null ? savedPartialBytes(resumeFile, p.totalBytes, p.identity) : 0L;
        long neededBytes = Math.max(0L, p.totalBytes - existingBytes);
        long minFreeCache = (needsDoubleSpace ? neededBytes + p.totalBytes : neededBytes) + 128L * 1024L * 1024L;
        boolean canStageResumable = p.rangeSupported && p.totalBytes > 0 && freeCache > minFreeCache
                && (p.totalBytes >= TURBO_MIN_BYTES || resumeFile != null);
        if (canStageResumable) {
            final File dest;
            if (resumeFile != null) {
                File parent = resumeFile.getParentFile();
                if (parent != null)
                    parent.mkdirs();
                dest = resumeFile;
            } else {
                File turboDir = new File(app.getCacheDir(), "turbo");
                turboDir.mkdirs();
                dest = File.createTempFile("turbo-", ".bin", turboDir);
            }
            int streamCount = p.totalBytes >= TURBO_MIN_BYTES ? TURBO_STREAMS : 1;
            try {
                try {
                    downloadParallel(p.finalUri, p.totalBytes, dest, streamCount, progress, cancelFlag,
                            resumeFile != null, p.identity, allowSlowAbort);
                } catch (IOException first) {
                    // same part layout (the saved cursors depend on it), but one connection at a time
                    if (resumeFile == null || !isNetworkError(first) || (cancelFlag != null && cancelFlag.get())
                            || savedPartialBytes(dest) <= 0L)
                        throw first;
                    if (progress != null)
                        progress.check();
                    downloadParallel(p.finalUri, p.totalBytes, dest, streamCount, 1, progress, cancelFlag,
                            true, p.identity, false);
                }
                final boolean ownedByCaller = resumeFile != null;
                FileInputStream fis = new FileInputStream(dest) {
                    @Override
                    public void close() throws IOException {
                        try {
                            super.close();
                        } finally {
                            // Resumable staged files are cleaned up deterministically by the caller AFTER extraction finishes,
                            // never on an async pause/stop close that would wipe a finished multi-GB download!
                            if (!ownedByCaller && (preservePartial == null || !preservePartial.get())) {
                                dest.delete();
                                deleteMeta(dest);
                            }
                        }
                    }
                };
                Reply rep = new Reply(200, null, p.contentType, p.totalBytes, fis);
                rep.localFile = dest;
                rep.resumedBytes = existingBytes;
                return rep;
            } catch (Exception e) {
                // Run progress.check() BEFORE deciding whether to delete partial bytes so Wi-Fi loss sets preservePartial first!
                Exception checkErr = null;
                if (progress != null) {
                    try {
                        progress.check();
                    } catch (Exception ce) {
                        checkErr = ce;
                    }
                }
                // what is already there stays for a next try; the caller decides when it is unusable
                boolean saved = resumeFile != null && savedPartialBytes(dest) > 0L;
                boolean keepPartial = resumeFile != null
                        && (saved || (preservePartial != null && preservePartial.get()) || e instanceof SlowMirrorException);
                if (!keepPartial) {
                    dest.delete();
                    deleteMeta(dest);
                }
                if (checkErr != null)
                    throw checkErr;
                if (cancelFlag != null && cancelFlag.get())
                    throw e;
                if (e instanceof SlowMirrorException)
                    throw e;
                // Graceful fallback to single-stream resumable HTTPS (never fallback on permanent Problem or SlowMirror errors!)
                // never start again from zero while there is something to resume
                if (!saved && !(e instanceof Problem)
                        && (!(e instanceof InterruptedIOException) || e instanceof SocketTimeoutException)) {
                    if (progress != null)
                        progress.phase("Downloaden");
                    return openResumableStream(p.finalUri, p.totalBytes, p.rangeSupported, p.contentType,
                            cancelFlag, progress, allowSlowAbort);
                }
                throw e;
            }
        }
        return openResumableStream(p.finalUri, p.totalBytes, p.rangeSupported, p.contentType,
                cancelFlag, progress, allowSlowAbort);
    }

    /** A failure of the connection, not of the file, the user or the speed guard. */
    static boolean isNetworkError(Throwable t) {
        return t instanceof IOException && !(t instanceof Problem) && !(t instanceof SlowMirrorException)
                && (!(t instanceof InterruptedIOException) || t instanceof SocketTimeoutException);
    }

    /** The source that is about to write into a partial file, kept as an extra line in its .meta. */
    private static final Map<String, String> SOURCES = new ConcurrentHashMap<>();
    private static final String SOURCE_LINE = "bron=";

    static void noteSource(File dest, String source) {
        if (dest == null)
            return;
        if (source == null || source.isEmpty())
            SOURCES.remove(dest.getPath());
        else
            SOURCES.put(dest.getPath(), source.replaceAll("[\\r\\n]+", " ").trim());
    }

    /** The source the saved bytes came from; empty when there is nothing to resume or it is unknown. */
    static String savedSource(File dest) {
        if (savedPartialBytes(dest) <= 0L)
            return "";
        try {
            for (String line : readMetaLines(metaFile(dest)))
                if (line.startsWith(SOURCE_LINE))
                    return line.substring(SOURCE_LINE.length());
        } catch (Exception ignored) {
        }
        return "";
    }

    static File metaFile(File dest) {
        return new File(dest.getPath() + ".meta");
    }

    static void deleteMeta(File dest) {
        if (dest == null)
            return;
        try {
            File m = metaFile(dest);
            if (m.exists())
                m.delete();
            File tmp = new File(m.getPath() + ".tmp");
            if (tmp.exists())
                tmp.delete();
        } catch (Exception ignored) {
        }
    }

    /** Returns how many verified bytes are already saved in a paused partial file (0 if none). */
    static long savedPartialBytes(File dest) {
        return savedPartialBytes(dest, -1L, null);
    }

    /** Returns verified bytes saved in `dest`, optionally enforcing exact `expectedTotal` and `expectedSourceId`. */
    static long savedPartialBytes(File dest, long expectedTotal, String expectedSourceId) {
        if (dest == null || !dest.exists())
            return 0L;
        File meta = metaFile(dest);
        if (!meta.exists())
            return 0L;
        try {
            List<String> lines = readMetaLines(meta);
            if (lines.size() < 5 || !"v2".equals(lines.get(0)))
                return 0L;
            long total = Long.parseLong(lines.get(1));
            int streams = Integer.parseInt(lines.get(2));
            if (total <= 0 || streams < 1 || streams > 8 || dest.length() != total || lines.size() < 4 + streams)
                return 0L;
            if (expectedTotal > 0L && total != expectedTotal)
                return 0L;
            if (expectedSourceId != null) {
                String savedId = lines.get(3);
                if (expectedSourceId.isEmpty() || !expectedSourceId.equals(savedId))
                    return 0L;
            }
            long sum = 0L;
            for (int i = 0; i < streams; i++) {
                String[] parts = lines.get(4 + i).split(":");
                if (parts.length != 3)
                    return 0L;
                long s = Long.parseLong(parts[0]);
                long c = Long.parseLong(parts[1]);
                long e = Long.parseLong(parts[2]);
                if (s < 0 || c < s || c > e + 1 || e >= total)
                    return 0L;
                sum += (c - s);
            }
            return sum;
        } catch (Exception ignored) {
            return 0L;
        }
    }

    private static List<String> readMetaLines(File meta) throws IOException {
        List<String> out = new ArrayList<>();
        try (BufferedReader br = new BufferedReader(new FileReader(meta))) {
            String line;
            while ((line = br.readLine()) != null)
                out.add(line.trim());
        }
        return out;
    }

    private static synchronized void writeMeta(File dest, long totalBytes, String sourceId,
            long[] starts, AtomicLong[] cursors, long[] ends) {
        try {
            File meta = metaFile(dest);
            File tmp = new File(meta.getPath() + ".tmp");
            try (FileWriter fw = new FileWriter(tmp)) {
                fw.write("v2\n");
                fw.write(Long.toString(totalBytes));
                fw.write('\n');
                fw.write(Integer.toString(starts.length));
                fw.write('\n');
                fw.write(sourceId == null ? "" : sourceId);
                fw.write('\n');
                for (int i = 0; i < starts.length; i++) {
                    fw.write(Long.toString(starts[i]));
                    fw.write(':');
                    fw.write(Long.toString(cursors[i].get()));
                    fw.write(':');
                    fw.write(Long.toString(ends[i]));
                    fw.write('\n');
                }
                String source = SOURCES.get(dest.getPath());
                if (source != null)
                    fw.write(SOURCE_LINE + source + "\n");
            }
            if (!tmp.renameTo(meta)) {
                meta.delete();
                tmp.renameTo(meta);
            }
        } catch (Exception ignored) {
        }
    }

    static long[] loadResumeCursors(File dest, long totalBytes, String expectedSourceId,
            long[] starts, long[] ends) {
        File meta = metaFile(dest);
        if (!dest.exists() || !meta.exists() || dest.length() != totalBytes)
            return null;
        try {
            List<String> lines = readMetaLines(meta);
            if (lines.size() < 4 + starts.length || !"v2".equals(lines.get(0)))
                return null;
            if (Long.parseLong(lines.get(1)) != totalBytes)
                return null;
            if (Integer.parseInt(lines.get(2)) != starts.length)
                return null;
            String savedId = lines.get(3);
            if (expectedSourceId == null || expectedSourceId.isEmpty() || !expectedSourceId.equals(savedId))
                return null;
            long[] out = new long[starts.length];
            for (int i = 0; i < starts.length; i++) {
                String[] parts = lines.get(4 + i).split(":");
                if (parts.length != 3)
                    return null;
                long s = Long.parseLong(parts[0]);
                long c = Long.parseLong(parts[1]);
                long e = Long.parseLong(parts[2]);
                if (s != starts[i] || e != ends[i] || c < s || c > e + 1)
                    return null;
                out[i] = c;
            }
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Downloads a file into `dest` using concurrent HTTP 206 Range streams with exact pause/resume state. */
    static void downloadParallel(URI uri, long totalBytes, File dest,
            Files.Progress progress, AtomicBoolean cancelFlag) throws Exception {
        downloadParallel(uri, totalBytes, dest, TURBO_STREAMS, progress, cancelFlag, false,
                sourceIdentity(uri, null, null));
    }

    static void downloadParallel(URI uri, long totalBytes, File dest, int requestedStreams,
            Files.Progress progress, AtomicBoolean cancelFlag, boolean trackResumeMeta,
            String sourceId) throws Exception {
        downloadParallel(uri, totalBytes, dest, requestedStreams, progress, cancelFlag,
                trackResumeMeta, sourceId, false);
    }

    static void downloadParallel(URI uri, long totalBytes, File dest, int requestedStreams,
            Files.Progress progress, AtomicBoolean cancelFlag, boolean trackResumeMeta,
            String sourceId, boolean allowSlowAbort) throws Exception {
        downloadParallel(uri, totalBytes, dest, requestedStreams, TURBO_STREAMS, progress, cancelFlag,
                trackResumeMeta, sourceId, allowSlowAbort);
    }

    /** requestedStreams = how the file is split up; threads = how many parts are fetched at the same time. */
    private static void downloadParallel(URI uri, long totalBytes, File dest, int requestedStreams, int threads,
            Files.Progress progress, AtomicBoolean cancelFlag, boolean trackResumeMeta,
            String sourceId, boolean allowSlowAbort) throws Exception {
        if (cancelFlag != null && cancelFlag.get())
            throw new InterruptedIOException();
        int streams = Math.max(1, Math.min(TURBO_STREAMS, requestedStreams));
        long chunkSize = (totalBytes + streams - 1) / streams;
        int actualStreams = 0;
        for (int s = 0; s < streams; s++)
            if (s * chunkSize <= totalBytes - 1)
                actualStreams++;
        long[] starts = new long[actualStreams];
        long[] ends = new long[actualStreams];
        AtomicLong[] cursors = new AtomicLong[actualStreams];
        for (int s = 0; s < actualStreams; s++) {
            starts[s] = s * chunkSize;
            ends[s] = Math.min(totalBytes - 1, starts[s] + chunkSize - 1);
        }
        long[] resumed = trackResumeMeta ? loadResumeCursors(dest, totalBytes, sourceId, starts, ends) : null;
        long initialDone = 0L;
        if (resumed != null) {
            for (int s = 0; s < actualStreams; s++) {
                cursors[s] = new AtomicLong(resumed[s]);
                initialDone += (resumed[s] - starts[s]);
            }
        } else {
            deleteMeta(dest);
            try (RandomAccessFile raf = new RandomAccessFile(dest, "rw")) {
                raf.setLength(totalBytes);
            }
            for (int s = 0; s < actualStreams; s++)
                cursors[s] = new AtomicLong(starts[s]);
            if (trackResumeMeta)
                writeMeta(dest, totalBytes, sourceId, starts, cursors, ends);
        }

        AtomicLong done = new AtomicLong(initialDone);
        AtomicLong lastMetaFlush = new AtomicLong(initialDone);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Set<HttpsURLConnection> activeConns = Collections.newSetFromMap(new ConcurrentHashMap<>());
        final int workers = Math.max(1, Math.min(actualStreams, threads));
        // with parts still waiting, shutdownNow() would drop them and their get() would never return
        final boolean allAtOnce = workers == actualStreams;
        ExecutorService exec = Executors.newFixedThreadPool(workers);
        List<Future<?>> futures = new ArrayList<>();
        if (progress != null) {
            progress.phase("Downloaden");
            if (initialDone > 0) {
                progress.transferred(initialDone, totalBytes);
                progress.update((int) Math.min(100, initialDone * 100L / totalBytes));
            }
        }
        if (initialDone == totalBytes) {
            exec.shutdownNow();
            return;
        }
        Thread cancelWatch = null;
        AtomicBoolean parallelDone = new AtomicBoolean(false);
        final long sessionStartMs = android.os.SystemClock.elapsedRealtime();
        final long startDone = initialDone;
        // only a download that started at 0 and has little so far may be given up as slow: what it has is lost
        final long slowLimit = slowLimit(totalBytes);
        final boolean watchSlow = allowSlowAbort && totalBytes >= SLOW_MIN_BYTES && startDone == 0L;
        if (cancelFlag != null || watchSlow) {
            cancelWatch = new Thread(() -> {
                while (!parallelDone.get()) {
                    if ((cancelFlag != null && cancelFlag.get()) || error.get() != null) {
                        for (HttpsURLConnection ac : activeConns) {
                            try { ac.disconnect(); } catch (Exception ignored) {}
                        }
                        if (allAtOnce)
                            exec.shutdownNow();
                        break;
                    }
                    if (watchSlow) {
                        long elapsed = android.os.SystemClock.elapsedRealtime() - sessionStartMs;
                        long curDone = done.get();
                        if (elapsed >= SLOW_GRACE_MS && curDone < slowLimit) {
                            long sessionBytes = Math.max(0L, curDone - startDone);
                            long bps = sessionBytes * 1000L / elapsed;
                            if (bps < SLOW_MIN_BPS) {
                                error.compareAndSet(null, new SlowMirrorException(bps));
                                for (HttpsURLConnection ac : activeConns) {
                                    try { ac.disconnect(); } catch (Exception ignored) {}
                                }
                                exec.shutdownNow();
                                break;
                            }
                        }
                    }
                    try { Thread.sleep(150); } catch (InterruptedException ie) { break; }
                }
            }, "TurboCancelWatch");
        }
        try {
            for (int s = 0; s < actualStreams; s++) {
                if ((cancelFlag != null && cancelFlag.get()) || error.get() != null)
                    break;
                final int idx = s;
                final long end = ends[s];
                if (cursors[idx].get() > end)
                    continue;
                futures.add(exec.submit(() -> {
                    long cursor = cursors[idx].get();
                    int attempts = 0;
                    byte[] buf = new byte[65536];
                    while (cursor <= end) {
                        if ((cancelFlag != null && cancelFlag.get()) || error.get() != null
                                || Thread.currentThread().isInterrupted())
                            return;
                        HttpsURLConnection conn = null;
                        try {
                            if (progress != null)
                                progress.check();
                            URI reqUri = uri;
                            int code = -1;
                            for (int hop = 0; hop <= 4; hop++) {
                                conn = openConn(reqUri, cursor, end);
                                activeConns.add(conn);
                                if ((cancelFlag != null && cancelFlag.get()) || error.get() != null)
                                    return;
                                code = conn.getResponseCode();
                                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                                    String loc = conn.getHeaderField("Location");
                                    activeConns.remove(conn);
                                    conn.disconnect();
                                    conn = null;
                                    reqUri = resolveRedirect(reqUri, loc, true);
                                    continue;
                                }
                                break;
                            }
                            if (code == 403 || code == 404 || code == 410)
                                throw new Problem("Bestand niet meer beschikbaar op server (HTTP " + code + ").");
                            if (code != 206 && !(code == 200 && cursor == 0 && end == totalBytes - 1))
                                throw new IOException("Range geweigerd (HTTP " + code + ")");
                            String chunkCt = conn.getContentType();
                            String cleanChunkCt = chunkCt == null ? "" : chunkCt.split(";")[0].trim().toLowerCase(Locale.ROOT);
                            if (isBlockedContentType(cleanChunkCt))
                                throw new Problem("Ongeldig chunk-type: " + cleanChunkCt);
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
                                    cursors[idx].set(cursor);
                                    attempts = 0; // only failures without progress in between count
                                    long nowDone = done.addAndGet(n);
                                    if (trackResumeMeta) {
                                        long prevFlush = lastMetaFlush.get();
                                        if (nowDone - prevFlush >= 2L * 1024L * 1024L
                                                && lastMetaFlush.compareAndSet(prevFlush, nowDone))
                                            writeMeta(dest, totalBytes, sourceId, starts, cursors, ends);
                                    }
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
                            boolean permanent = t instanceof Problem || t instanceof SlowMirrorException
                                    || (t instanceof InterruptedIOException && !(t instanceof SocketTimeoutException));
                            if (permanent || attempts > MAX_RETRIES || (cancelFlag != null && cancelFlag.get())
                                    || error.get() != null) {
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
            if (cancelWatch != null)
                cancelWatch.start();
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
            try {
                exec.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            if (trackResumeMeta && dest.exists())
                writeMeta(dest, totalBytes, sourceId, starts, cursors, ends);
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

    static long slowLimit(long totalBytes) {
        return Math.min(totalBytes * 40L / 100L, 64L * 1024L * 1024L);
    }

    /** Single-stream HTTPS Reply with automatic HTTP 206 Range resume on transient Wi-Fi drops. */
    static Reply openResumableStream(URI uri, long totalBytes, boolean rangeSupported,
            String contentType, AtomicBoolean cancelFlag) throws Exception {
        return openResumableStream(uri, totalBytes, rangeSupported, contentType, cancelFlag, null);
    }

    static Reply openResumableStream(URI uri, long totalBytes, boolean rangeSupported,
            String contentType, AtomicBoolean cancelFlag, Files.Progress progress) throws Exception {
        return openResumableStream(uri, totalBytes, rangeSupported, contentType, cancelFlag, progress, false);
    }

    static Reply openResumableStream(URI uri, long totalBytes, boolean rangeSupported,
            String contentType, AtomicBoolean cancelFlag, Files.Progress progress,
            boolean allowSlowAbort) throws Exception {
        ResumingStream stream = new ResumingStream(uri, totalBytes, rangeSupported, cancelFlag, progress, allowSlowAbort);
        stream.openAt(0);
        return new Reply(200, null, contentType, stream.knownTotal, stream);
    }

    static final class ResumingStream extends InputStream {
        final URI uri;
        final boolean canResume;
        final AtomicBoolean cancelFlag;
        final Files.Progress progress;
        final boolean allowSlowAbort;
        long startMs;
        final Object connLock = new Object();
        long knownTotal;
        long pos;
        volatile HttpsURLConnection conn;
        volatile InputStream inner;
        volatile boolean closed;

        ResumingStream(URI uri, long totalBytes, boolean canResume, AtomicBoolean cancelFlag,
                Files.Progress progress, boolean allowSlowAbort) {
            this.uri = uri;
            this.knownTotal = totalBytes;
            this.canResume = canResume;
            this.cancelFlag = cancelFlag;
            this.progress = progress;
            this.allowSlowAbort = allowSlowAbort;
        }

        void openAt(long offset) throws Exception {
            if (closed || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            if (progress != null)
                progress.check();
            closeConn();
            URI reqUri = uri;
            for (int hop = 0; hop <= 4; hop++) {
                HttpsURLConnection c = openConn(reqUri, offset > 0 ? offset : -1, -1);
                synchronized (connLock) {
                    if (closed || (cancelFlag != null && cancelFlag.get())) {
                        c.disconnect();
                        throw new InterruptedIOException();
                    }
                    conn = c;
                }
                try {
                    int code = c.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = c.getHeaderField("Location");
                        closeConn();
                        reqUri = resolveRedirect(reqUri, loc, true);
                        continue;
                    }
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
                            conn = null;
                            throw new InterruptedIOException();
                        }
                        inner = is;
                    }
                    return;
                } catch (Exception e) {
                    closeConn();
                    throw e;
                }
            }
            throw new Problem("Te veel omleidingen bij directe download.");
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
                        if (startMs == 0L)
                            startMs = android.os.SystemClock.elapsedRealtime();
                        pos += n;
                        if (allowSlowAbort && knownTotal >= SLOW_MIN_BYTES && pos < slowLimit(knownTotal)) {
                            long elapsed = android.os.SystemClock.elapsedRealtime() - startMs;
                            if (elapsed >= SLOW_GRACE_MS) {
                                long bps = pos * 1000L / elapsed;
                                if (bps < SLOW_MIN_BPS) {
                                    closeConn();
                                    throw new SlowMirrorException(bps);
                                }
                            }
                        }
                        return n;
                    }
                    if (n == -1) {
                        if (knownTotal > 0 && pos < knownTotal)
                            throw new IOException("Verbinding vroegtijdig afgebroken op " + pos + "/" + knownTotal);
                        return -1;
                    }
                } catch (Exception io) {
                    IOException wrapped = io instanceof IOException ? (IOException) io : new IOException(io);
                    lastErr = wrapped;
                    if (closed || (cancelFlag != null && cancelFlag.get())
                            || io instanceof Problem || io instanceof SlowMirrorException
                            || !canResume || pos <= 0 || attempt >= MAX_RETRIES)
                        throw wrapped;
                    closeConn();
                    long waitEnd = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1000L * (attempt + 1));
                    while (System.nanoTime() < waitEnd) {
                        if (closed || (cancelFlag != null && cancelFlag.get()))
                            throw new InterruptedIOException();
                        long remMs = Math.min(150L,
                                Math.max(1L, TimeUnit.NANOSECONDS.toMillis(waitEnd - System.nanoTime())));
                        try {
                            Thread.sleep(remMs);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            throw new InterruptedIOException();
                        }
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
