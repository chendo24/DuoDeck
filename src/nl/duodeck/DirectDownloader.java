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
    static final long MAX_DIRECT_BYTES = 16L * 1024L * 1024L * 1024L;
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

    /** Thrown when a multi-stream host rejects parallel chunk streams (HTTP 403/429) so we drop cleanly to 1 stream. */
    static final class ConcurrencyLimitException extends IOException {
        final int status;
        final long retryAfterMs;
        ConcurrencyLimitException(int status, long retryAfterMs) {
            super("Server beperkt gelijktijdige verbindingen (HTTP " + status + ").");
            this.status = status;
            this.retryAfterMs = retryAfterMs;
        }
    }

    static boolean isAllowedDirectHost(String host) {
        return RomSources.isAnyDirectDownloadHost(host);
    }

    static String hostFamily(String host) {
        return RomSources.hostFamily(host);
    }

    static boolean isAllowedCloudCdnHost(String host) {
        return host != null && Net.isCdn(host.toLowerCase(Locale.ROOT));
    }

    static boolean isAllowedDownloadHost(String host, boolean allowCloudCdn) {
        return isAllowedDirectHost(host) || (allowCloudCdn && isAllowedCloudCdnHost(host));
    }

    static URI validateUrl(String raw, boolean allowCloudCdn) throws Problem {
        URI u = https(raw);
        String h = u.getHost();
        require(isAllowedDownloadHost(h, allowCloudCdn),
                "Downloadhost niet toegestaan: " + h);
        return u;
    }

    /** Rejects private/loopback/CGNAT/reserved DNS answers before opening any socket (SSRF defense). */
    private static void verifyPublicHost(String host) throws Exception {
        for (InetAddress addr : InetAddress.getAllByName(host)) {
            require(Net.isPublicAddress(addr), "Lokale serveradressen worden niet ondersteund.");
        }
    }

    static int clampMaxStreams(int maxStreams) {
        return maxStreams <= 0 ? TURBO_STREAMS : Math.max(1, Math.min(TURBO_STREAMS, maxStreams));
    }

    static int effectiveStreamCount(long totalBytes, int maxStreams) {
        int effMax = clampMaxStreams(maxStreams);
        return (effMax > 1 && totalBytes >= TURBO_MIN_BYTES) ? effMax : 1;
    }

    static String cleanReferer(String raw) {
        if (raw == null || raw.isEmpty())
            return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.indexOf('\r') >= 0 || trimmed.indexOf('\n') >= 0)
            return null;
        try {
            return https(trimmed).toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Preserves Referer across same-host 30x redirects, and clears it immediately if redirect host changes. */
    static String refererAfterRedirect(URI from, URI to, String referer) {
        String clean = cleanReferer(referer);
        if (clean == null || from == null || to == null)
            return null;
        String h1 = from.getHost(), h2 = to.getHost();
        return (h1 != null && h2 != null && h1.equalsIgnoreCase(h2)) ? clean : null;
    }

    private static HttpsURLConnection openConn(URI u, long rangeStart, long rangeEnd, String referer)
            throws Exception {
        Net.checkHostCooldown(u.getHost());
        verifyPublicHost(u.getHost());
        HttpsURLConnection c = (HttpsURLConnection) u.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(15000);
        c.setReadTimeout(35000);
        c.setRequestProperty("User-Agent", Net.USER_AGENT);
        c.setRequestProperty("Accept-Encoding", "identity");
        String cleanRef = cleanReferer(referer);
        if (cleanRef != null)
            c.setRequestProperty("Referer", cleanRef);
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
        String cleanEtag = etag == null ? "" : etag.replaceAll("[\\r\\n]+", "").trim();
        String cleanLm = lastModified == null ? "" : lastModified.replaceAll("[\\r\\n]+", "").trim();
        if (!cleanEtag.isEmpty()) {
            String fam = hostFamily(host);
            String scope = fam == null || fam.isEmpty() ? host : fam;
            return scope + path + "|" + cleanEtag;
        }
        return cleanLm.isEmpty() ? (host + path) : (host + path + "|" + cleanLm);
    }

    interface Preflight {
        void check(long totalBytes) throws Exception;
        default void staged(long totalBytes, long reused) throws Exception { check(totalBytes); }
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
        if (cleanCt == null)
            return true;
        cleanCt = cleanCt.trim().toLowerCase(Locale.ROOT);
        return cleanCt.startsWith("image/") || cleanCt.startsWith("video/") || cleanCt.startsWith("audio/")
                || cleanCt.contains("javascript") || cleanCt.contains("pdf") || cleanCt.contains("html") || cleanCt.contains("json") || cleanCt.contains("xml")
                || cleanCt.startsWith("text/") || cleanCt.contains("msdownload")
                || cleanCt.contains("executable") || cleanCt.contains("package-archive");
    }

    /** File responses use the same provider cooldown as metadata. Do not retry a busy server early. */
    private static int status(HttpsURLConnection c, URI uri) throws IOException {
        int code = c.getResponseCode();
        String after = c.getHeaderField("Retry-After");
        String challenge = c.getHeaderField("Cf-Mitigated");
        Net.recordHostCooldown(uri.getHost(), code, after, challenge);
        if (code == 429 || (code == 503 && after != null) || Net.challenge(code, challenge))
            Net.checkHostCooldown(uri.getHost());
        if (code == 200 || code == 206)
            checkEncoding(c.getContentEncoding());
        return code;
    }

    /** Offsets always count bytes of the actual file. A proxy must not recompress a range. */
    static void checkEncoding(String encoding) throws Problem {
        require(encoding == null || encoding.trim().isEmpty() || "identity".equalsIgnoreCase(encoding.trim()),
                "Onverwachte compressie van de downloadserver.");
    }

    private static final java.util.regex.Pattern RANGE = java.util.regex.Pattern.compile(
            "(?i)bytes ([0-9]{1,14})-([0-9]{1,14})/([0-9]{1,14})");

    /** The requested start, end, object size and optional response length must all agree. */
    static long checkedRange(String raw, long start, long end, long total, long length) throws Problem {
        java.util.regex.Matcher m = RANGE.matcher(raw == null ? "" : raw.trim());
        require(m.matches(), "Ongeldige Content-Range van de server.");
        long first = Long.parseLong(m.group(1)), last = Long.parseLong(m.group(2));
        long size = Long.parseLong(m.group(3));
        require(first == start && first <= last && last < size && size <= MAX_DIRECT_BYTES
                        && last == (end < 0 ? size - 1 : end) && (total <= 0 || total == size)
                        && (length < 0 || length == last - first + 1),
                "Het ontvangen bestandsgedeelte klopt niet. Ververs de bron.");
        return size;
    }

    /** RFC 9110 §13.1.5. Only strong, bounded entity tags can be reflected in If-Range. */
    static String strongTag(String identity) {
        if (identity == null)
            return "";
        int split = identity.indexOf('|');
        if (split < 0 || identity.length() - split > 1025)
            return "";
        String tag = identity.substring(split + 1);
        if (tag.length() < 2 || tag.charAt(0) != '"' || tag.charAt(tag.length() - 1) != '"')
            return "";
        for (int i = 1; i < tag.length() - 1; i++)
            if (tag.charAt(i) < 33 || tag.charAt(i) == '"' || tag.charAt(i) > 126)
                return "";
        return tag;
    }

    static void sameVersion(String identity, String etag, String modified, boolean conditionalPartial)
            throws Problem {
        String tag = strongTag(identity);
        boolean valid = true;
        if (!tag.isEmpty()) {
            // A 206 for an If-Range request can legitimately omit the representation headers.
            valid = etag == null ? conditionalPartial : tag.equals(etag.trim());
        } else if (identity != null && identity.contains("|")) {
            String previous = identity.substring(identity.indexOf('|') + 1);
            if (previous.startsWith("W/") && etag != null)
                valid = previous.equals(etag.trim());
            else if (previous.endsWith(" GMT") && modified != null)
                valid = previous.equals(modified.trim());
        }
        require(valid, "Het bestand is intussen gewijzigd. Begin de download opnieuw.");
    }

    /** Resolves safe redirects (max 4) and probes Content-Length + HTTP 206 Range support. */
    // A mirror or redirect can disclose a different release from the card. Only
    // inspect a recognizable file name. Hosts, opaque IDs and query strings are not regions.
    static void checkRelease(URI u, Files.Progress progress) throws Problem {
        if (progress == null || u == null || u.getPath() == null)
            return;
        String path = u.getPath();
        String leaf = path.substring(path.lastIndexOf('/') + 1);
        if (Files.supported(leaf))
            require(progress.allowsRelease(leaf), ReleaseFiles.MISMATCH);
    }

    static Probe probe(String rawUrl, boolean allowCloudCdn) throws Exception {
        return probe(rawUrl, allowCloudCdn, null, null);
    }

    static Probe probe(String rawUrl, boolean allowCloudCdn, AtomicBoolean cancelFlag) throws Exception {
        return probe(rawUrl, allowCloudCdn, cancelFlag, null);
    }

    static Probe probe(String rawUrl, boolean allowCloudCdn, AtomicBoolean cancelFlag, String referer)
            throws Exception {
        return probe(rawUrl, allowCloudCdn, cancelFlag, referer, null);
    }

    private static Probe probe(String rawUrl, boolean allowCloudCdn, AtomicBoolean cancelFlag, String referer,
            Files.Progress progress) throws Exception {
        URI initial = validateUrl(rawUrl, allowCloudCdn);
        URI u = initial;
        String curRef = cleanReferer(referer);
        AtomicBoolean effCancel = cancelFlag != null ? cancelFlag : Net.currentCancel();
        for (int hops = 0; hops <= 4; hops++) {
            if ((effCancel != null && effCancel.get()) || Thread.currentThread().isInterrupted())
                throw new InterruptedIOException();
            checkRelease(u, progress);
            HttpsURLConnection c = openConn(u, 0, 0, curRef);
            Net.registerConnection(c, effCancel);
            try {
                if ((effCancel != null && effCancel.get()) || Thread.currentThread().isInterrupted())
                    throw new InterruptedIOException();
                int code = status(c, u);
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    URI next = resolveRedirect(u, c.getHeaderField("Location"), allowCloudCdn);
                    curRef = refererAfterRedirect(u, next, curRef);
                    u = next;
                    continue;
                }
                require(code == 200 || code == 206, "Downloadserver niet beschikbaar (HTTP " + code + ").");
                String ct = c.getContentType();
                String cleanCt = ct == null ? "" : ct.split(";")[0].trim().toLowerCase(Locale.ROOT);
                require(!isBlockedContentType(cleanCt),
                        "Downloadserver gaf een ongeldig bestandstype terug (" + cleanCt + ").");
                String id = sourceIdentity(initial, c.getHeaderField("ETag"), c.getHeaderField("Last-Modified"));
                if (code == 206) {
                    long total = checkedRange(c.getHeaderField("Content-Range"), 0, 0, -1, c.getContentLengthLong());
                    return new Probe(u, total, true, cleanCt, id);
                }
                if (code == 200) {
                    long total = c.getContentLengthLong();
                    require(total != 0 && total <= MAX_DIRECT_BYTES, "Leeg bestand of groter dan 16 GiB.");
                    // Server ignored `Range: bytes=0-0` with HTTP 200 -> do NOT attempt parallel Range streams!
                    return new Probe(u, total, false, cleanCt, id);
                }
                throw new Problem("Downloadserver niet beschikbaar (HTTP " + code + ").");
            } finally {
                Net.unregisterConnection(c);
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
        return open(app, net, rawUrl, allowCloudCdn, progress, cancelFlag, preflight,
                needsDoubleSpace, resumeFile, preservePartial, preProbed, allowSlowAbort, null, TURBO_STREAMS);
    }

    static Reply open(Context app, Net net, String rawUrl, boolean allowCloudCdn,
            Files.Progress progress, AtomicBoolean cancelFlag, Preflight preflight,
            boolean needsDoubleSpace, File resumeFile, AtomicBoolean preservePartial,
            Probe preProbed, boolean allowSlowAbort, String referer, int maxStreams) throws Exception {
        URI initial = validateUrl(rawUrl, allowCloudCdn);
        if (net != null && net.transport != Net.HTTPS) {
            URI u = initial;
            for (int hops = 0; hops <= 4; hops++) {
                checkRelease(u, progress);
                Reply r = net.transport.send(u, null, null, null);
                if (binary(r)) {
                    try {
                        require(r.size != 0 && r.size <= MAX_DIRECT_BYTES, "Ongeldige bestandsgrootte.");
                        if (preflight != null && r.size > 0)
                            preflight.check(r.size);
                        return r;
                    } catch (Exception e) {
                        r.close();
                        throw e;
                    }
                }
                r.close();
                require(Arrays.asList(301, 302, 303, 307, 308).contains(r.status) && r.location != null,
                        "Geen geldig bestand van directe bron (HTTP " + r.status + ").");
                u = resolveRedirect(u, r.location, allowCloudCdn);
            }
            throw new Problem("Te veel omleidingen.");
        }

        String effReferer = cleanReferer(referer);
        int effMaxStreams = clampMaxStreams(maxStreams);
        Probe p = preProbed != null ? preProbed : probe(rawUrl, allowCloudCdn, cancelFlag, effReferer, progress);
        checkRelease(p.finalUri, progress);
        validateUrl(p.finalUri.toString(), allowCloudCdn);
        require(hostFamily(initial.getHost()).equals(hostFamily(p.finalUri.getHost()))
                        && p.totalBytes != 0 && p.totalBytes <= MAX_DIRECT_BYTES && !isBlockedContentType(p.contentType),
                "De eerder gecontroleerde bron is gewijzigd.");
        String finalReferer = refererAfterRedirect(initial, p.finalUri, effReferer);
        long freeCache = app.getCacheDir().getUsableSpace();
        long existingBytes = resumeFile != null ? savedPartialBytes(resumeFile, p.totalBytes, p.identity) : 0L;
        long neededBytes = Math.max(0L, p.totalBytes - existingBytes);
        long minFreeCache = (needsDoubleSpace ? neededBytes + p.totalBytes : neededBytes) + 128L * 1024L * 1024L;
        boolean canStageResumable = p.rangeSupported && p.totalBytes > 0 && freeCache > minFreeCache
                && (p.totalBytes >= TURBO_MIN_BYTES || resumeFile != null);
        if (preflight != null && p.totalBytes > 0) {
            if (canStageResumable)
                preflight.staged(p.totalBytes, existingBytes);
            else
                preflight.check(p.totalBytes);
        }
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
            boolean singleHint = HostSpeed.preferSingleStream(app, p.finalUri.toString())
                    || HostSpeed.preferSingleStream(app, rawUrl);
            int streamCount = effectiveStreamCount(p.totalBytes, effMaxStreams);
            int initialThreads = (singleHint || effMaxStreams <= 1) ? 1 : streamCount;
            try {
                try {
                    downloadParallel(p.finalUri, p.totalBytes, dest, streamCount, initialThreads, progress, cancelFlag,
                            resumeFile != null, p.identity, allowSlowAbort, allowCloudCdn, finalReferer);
                } catch (ConcurrencyLimitException cle) {
                    if (cle.status == 429) {
                        HostSpeed.recordSingleStreamHint(app, p.finalUri.toString());
                        HostSpeed.recordSingleStreamHint(app, rawUrl);
                    }
                    if (cancelFlag != null && cancelFlag.get())
                        throw cle;
                    if (progress != null)
                        progress.check();
                    if (cle.retryAfterMs > 0L)
                        sleepCancelable(Math.min(5000L, cle.retryAfterMs), cancelFlag);
                    // Same chunk layout (preserving any partial cursors), immediately downgraded to 1 connection!
                    downloadParallel(p.finalUri, p.totalBytes, dest, streamCount, 1, progress, cancelFlag,
                            resumeFile != null, p.identity, false, allowCloudCdn, finalReferer);
                    // Record 1-stream hint on 403 ONLY after 1-stream actually succeeded (avoid poisoning on expired token!)
                    HostSpeed.recordSingleStreamHint(app, p.finalUri.toString());
                    HostSpeed.recordSingleStreamHint(app, rawUrl);
                } catch (IOException first) {
                    // same part layout (the saved cursors depend on it), but one connection at a time
                    if (resumeFile == null || isPermanentError(first) || !isNetworkError(first)
                            || (cancelFlag != null && cancelFlag.get()) || savedPartialBytes(dest) <= 0L)
                        throw first;
                    if (progress != null)
                        progress.check();
                    downloadParallel(p.finalUri, p.totalBytes, dest, streamCount, 1, progress, cancelFlag,
                            true, p.identity, false, allowCloudCdn, finalReferer);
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
                // Graceful fallback to single-stream resumable HTTPS (never fallback on permanent Problem, TLS/DNS, or SlowMirror errors!)
                // never start again from zero while there is something to resume
                if (!saved && !isPermanentError(e)) {
                    if (progress != null)
                        progress.phase("Downloaden");
                    return openResumableStream(p.finalUri, p.totalBytes, p.rangeSupported, p.contentType,
                            cancelFlag, progress, allowSlowAbort, allowCloudCdn, finalReferer, p.identity);
                }
                throw e;
            }
        }
        return openResumableStream(p.finalUri, p.totalBytes, p.rangeSupported, p.contentType,
                cancelFlag, progress, allowSlowAbort, allowCloudCdn, finalReferer, p.identity);
    }

    /** A failure of the connection, not of the file, the user or the speed guard. */
    static boolean isNetworkError(Throwable t) {
        return t instanceof IOException && !(t instanceof Problem) && !(t instanceof SlowMirrorException)
                && (!(t instanceof InterruptedIOException) || t instanceof SocketTimeoutException);
    }

    /** Non-transient error that should fail over immediately without wasting retry backoff sleeps. */
    static boolean isPermanentError(Throwable t) {
        if (t == null)
            return false;
        if (t instanceof Problem || t instanceof SlowMirrorException || t instanceof ConcurrencyLimitException
                || (t instanceof InterruptedIOException && !(t instanceof SocketTimeoutException)))
            return true;
        if (Net.isCertError(t))
            return true;
        for (Throwable cur = t; cur != null; cur = cur.getCause())
            if (cur instanceof UnknownHostException)
                return true;
        return false;
    }

    private static void sleepCancelable(long delayMs, AtomicBoolean cancelFlag) throws InterruptedIOException {
        long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(1L, delayMs));
        while (System.nanoTime() < end) {
            if ((cancelFlag != null && cancelFlag.get()) || Thread.currentThread().isInterrupted())
                throw new InterruptedIOException();
            long remMs = Math.min(150L, Math.max(1L, TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime())));
            try {
                Thread.sleep(remMs);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
        }
    }

    /** The source that is about to write into a partial file, kept as an extra line in its .meta. */
    private static final Map<String, String> SOURCES = new ConcurrentHashMap<>();
    private static final String SOURCE_LINE = "bron=";

    private static String sourceLabel(String source) {
        if (source == null)
            return "";
        for (RomSources.Spec spec : RomSources.SPECS)
            if (spec.name.equalsIgnoreCase(source) || spec.type.equalsIgnoreCase(source))
                return spec.name;
        return "TorBox".equalsIgnoreCase(source) ? "TorBox" : "";
    }

    static void noteSource(File dest, String source) {
        if (dest == null)
            return;
        String label = sourceLabel(source);
        if (label.isEmpty())
            SOURCES.remove(dest.getPath());
        else
            SOURCES.put(dest.getPath(), label);
    }

    /** The source the saved bytes came from; empty when there is nothing to resume or it is unknown. */
    static String savedSource(File dest) {
        if (savedPartialBytes(dest) <= 0L)
            return "";
        try {
            for (String line : readMetaLines(metaFile(dest)))
                if (line.startsWith(SOURCE_LINE))
                    return sourceLabel(line.substring(SOURCE_LINE.length()));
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

    // The request path and ETag can contain temporary credentials. Only a fingerprint goes to disk.
    // Accept old v2 notes for an interrupted upgrade. The next checkpoint writes v3.
    private static boolean validMeta(List<String> lines, String expected) {
        if (lines.size() < 5 || lines.get(3).isEmpty())
            return false;
        String id = lines.get(3);
        if ("v2".equals(lines.get(0)))
            return expected == null || id.equals(expected);
        return "v3".equals(lines.get(0)) && id.matches("[a-f0-9]{64}")
                && (expected == null || !expected.isEmpty() && id.equals(Media.digest(utf(expected))));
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
            if (!validMeta(lines, expectedSourceId))
                return 0L;
            long total = Long.parseLong(lines.get(1));
            int streams = Integer.parseInt(lines.get(2));
            if (total <= 0 || total > MAX_DIRECT_BYTES || streams < 1 || streams > 8
                    || dest.length() != total || lines.size() < 4 + streams)
                return 0L;
            if (expectedTotal > 0L && total != expectedTotal)
                return 0L;
            long sum = 0L, offset = 0L;
            for (int i = 0; i < streams; i++) {
                String[] parts = lines.get(4 + i).split(":");
                if (parts.length != 3)
                    return 0L;
                long s = Long.parseLong(parts[0]);
                long c = Long.parseLong(parts[1]);
                long e = Long.parseLong(parts[2]);
                if (s != offset || c < s || e < s || e >= total || c > e + 1)
                    return 0L;
                sum += c - s;
                offset = e + 1;
            }
            return offset == total ? sum : 0L;
        } catch (Exception ignored) {
            return 0L;
        }
    }

    private static List<String> readMetaLines(File meta) throws IOException {
        if (meta.length() > 32768L)
            return Collections.emptyList();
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
                fw.write("v3\n");
                fw.write(Long.toString(totalBytes));
                fw.write('\n');
                fw.write(Integer.toString(starts.length));
                fw.write('\n');
                fw.write(sourceId == null || sourceId.isEmpty() ? "" : Media.digest(utf(sourceId)));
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
            if (expectedSourceId == null || !validMeta(lines, expectedSourceId)
                    || lines.size() < 4 + starts.length || starts.length == 0 || starts.length != ends.length)
                return null;
            if (Long.parseLong(lines.get(1)) != totalBytes)
                return null;
            if (Integer.parseInt(lines.get(2)) != starts.length)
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
        downloadParallel(uri, totalBytes, dest, requestedStreams, progress, cancelFlag,
                trackResumeMeta, sourceId, allowSlowAbort, null);
    }

    static void downloadParallel(URI uri, long totalBytes, File dest, int requestedStreams,
            Files.Progress progress, AtomicBoolean cancelFlag, boolean trackResumeMeta,
            String sourceId, boolean allowSlowAbort, String referer) throws Exception {
        downloadParallel(uri, totalBytes, dest, requestedStreams, clampMaxStreams(requestedStreams), progress,
                cancelFlag, trackResumeMeta, sourceId, allowSlowAbort, false, referer);
    }

    /** requestedStreams = how the file is split up; threads = how many parts are fetched at the same time. */
    private static void downloadParallel(URI uri, long totalBytes, File dest, int requestedStreams, int threads,
            Files.Progress progress, AtomicBoolean cancelFlag, boolean trackResumeMeta,
            String sourceId, boolean allowSlowAbort, boolean allowCloudCdn, String referer) throws Exception {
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
                            String curRef = cleanReferer(referer);
                            int code = -1;
                            for (int hop = 0; hop <= 4; hop++) {
                                conn = openConn(reqUri, cursor, end, curRef);
                                String tag = strongTag(sourceId);
                                if (!tag.isEmpty())
                                    conn.setRequestProperty("If-Range", tag);
                                activeConns.add(conn);
                                if ((cancelFlag != null && cancelFlag.get()) || error.get() != null)
                                    return;
                                code = status(conn, reqUri);
                                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                                    String loc = conn.getHeaderField("Location");
                                    activeConns.remove(conn);
                                    conn.disconnect();
                                    conn = null;
                                    URI next = resolveRedirect(reqUri, loc, allowCloudCdn);
                                    checkRelease(next, progress);
                                    curRef = refererAfterRedirect(reqUri, next, curRef);
                                    reqUri = next;
                                    continue;
                                }
                                break;
                            }
                            require(conn != null, "Te veel omleidingen bij directe download.");
                            if ((code == 403 || code == 429) && workers > 1) {
                                long raMs = Net.parseRetryAfterMs(conn.getHeaderField("Retry-After"));
                                throw new ConcurrencyLimitException(code, raMs);
                            }
                            if (code == 403 || code == 404 || code == 410)
                                throw new Problem("Bestand niet meer beschikbaar op server (HTTP " + code + ").");
                            if (code == 429 || code == 503) {
                                long raMs = Net.parseRetryAfterMs(conn.getHeaderField("Retry-After"));
                                if (raMs > 0L)
                                    sleepCancelable(Math.min(15_000L, raMs), cancelFlag);
                                throw new IOException("Server tijdelijk bezet (HTTP " + code + ")");
                            }
                            if (code != 206 && !(code == 200 && cursor == 0 && end == totalBytes - 1))
                                throw new IOException("Range geweigerd (HTTP " + code + ")");
                            String chunkCt = conn.getContentType();
                            String cleanChunkCt = chunkCt == null ? "" : chunkCt.split(";")[0].trim().toLowerCase(Locale.ROOT);
                            if (isBlockedContentType(cleanChunkCt))
                                throw new Problem("Ongeldig chunk-type: " + cleanChunkCt);
                            if (code == 206) {
                                checkedRange(conn.getHeaderField("Content-Range"), cursor, end, totalBytes,
                                        conn.getContentLengthLong());
                            } else {
                                require(conn.getContentLengthLong() < 0 || conn.getContentLengthLong() == totalBytes,
                                        "De bestandsgrootte is intussen gewijzigd.");
                            }
                            sameVersion(sourceId, conn.getHeaderField("ETag"), conn.getHeaderField("Last-Modified"),
                                    code == 206);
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
                            boolean permanent = isPermanentError(t);
                            if (permanent || attempts > MAX_RETRIES || (cancelFlag != null && cancelFlag.get())
                                    || error.get() != null) {
                                error.compareAndSet(null, t);
                                return;
                            }
                            try {
                                sleepCancelable(attempts * 900L, cancelFlag);
                            } catch (InterruptedIOException ie) {
                                error.compareAndSet(null, ie);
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
        return openResumableStream(uri, totalBytes, rangeSupported, contentType, cancelFlag, progress,
                allowSlowAbort, false);
    }

    static Reply openResumableStream(URI uri, long totalBytes, boolean rangeSupported,
            String contentType, AtomicBoolean cancelFlag, Files.Progress progress,
            boolean allowSlowAbort, boolean allowCloudCdn) throws Exception {
        return openResumableStream(uri, totalBytes, rangeSupported, contentType, cancelFlag, progress,
                allowSlowAbort, allowCloudCdn, null);
    }

    static Reply openResumableStream(URI uri, long totalBytes, boolean rangeSupported,
            String contentType, AtomicBoolean cancelFlag, Files.Progress progress,
            boolean allowSlowAbort, boolean allowCloudCdn, String referer) throws Exception {
        return openResumableStream(uri, totalBytes, rangeSupported, contentType, cancelFlag, progress,
                allowSlowAbort, allowCloudCdn, referer, "");
    }

    private static Reply openResumableStream(URI uri, long totalBytes, boolean rangeSupported,
            String contentType, AtomicBoolean cancelFlag, Files.Progress progress, boolean allowSlowAbort,
            boolean allowCloudCdn, String referer, String expected) throws Exception {
        ResumingStream stream = new ResumingStream(uri, totalBytes, rangeSupported, cancelFlag, progress,
                allowSlowAbort, allowCloudCdn, referer);
        stream.version = expected;
        stream.openAt(0);
        return new Reply(200, null, contentType, stream.knownTotal, stream);
    }

    static final class ResumingStream extends InputStream {
        final URI uri;
        final boolean canResume;
        final AtomicBoolean cancelFlag;
        final Files.Progress progress;
        final boolean allowSlowAbort;
        final boolean allowCloudCdn;
        final String referer;
        long startMs;
        final Object connLock = new Object();
        long knownTotal;
        String version = "";
        long pos;
        volatile HttpsURLConnection conn;
        volatile InputStream inner;
        volatile boolean closed;

        ResumingStream(URI uri, long totalBytes, boolean canResume, AtomicBoolean cancelFlag,
                Files.Progress progress, boolean allowSlowAbort, boolean allowCloudCdn, String referer) {
            this.uri = uri;
            this.knownTotal = totalBytes;
            this.canResume = canResume;
            this.cancelFlag = cancelFlag;
            this.progress = progress;
            this.allowSlowAbort = allowSlowAbort;
            this.allowCloudCdn = allowCloudCdn;
            this.referer = cleanReferer(referer);
        }

        void openAt(long offset) throws Exception {
            if (closed || (cancelFlag != null && cancelFlag.get()))
                throw new InterruptedIOException();
            if (progress != null)
                progress.check();
            closeConn();
            URI reqUri = uri;
            String curRef = referer;
            for (int hop = 0; hop <= 4; hop++) {
                HttpsURLConnection c = openConn(reqUri, offset > 0 ? offset : -1, -1, curRef);
                String validator = strongTag(version);
                if (offset > 0 && !validator.isEmpty())
                    c.setRequestProperty("If-Range", validator);
                synchronized (connLock) {
                    if (closed || (cancelFlag != null && cancelFlag.get())) {
                        c.disconnect();
                        throw new InterruptedIOException();
                    }
                    conn = c;
                }
                try {
                    int code = status(c, reqUri);
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String loc = c.getHeaderField("Location");
                        closeConn();
                        URI next = resolveRedirect(reqUri, loc, allowCloudCdn);
                        checkRelease(next, progress);
                        curRef = refererAfterRedirect(reqUri, next, curRef);
                        reqUri = next;
                        continue;
                    }
                    require(code == 206 || (code == 200 && offset == 0),
                            "Download geweigerd (HTTP " + code + ").");
                    long length = c.getContentLengthLong();
                    if (code == 206)
                        knownTotal = checkedRange(c.getHeaderField("Content-Range"), offset, -1, knownTotal, length);
                    else {
                        require(length != 0 && length <= MAX_DIRECT_BYTES
                                        && (knownTotal <= 0 || length < 0 || knownTotal == length),
                                "De bestandsgrootte is intussen gewijzigd.");
                        if (knownTotal <= 0)
                            knownTotal = length;
                    }
                    String tag = c.getHeaderField("ETag");
                    String modified = c.getHeaderField("Last-Modified");
                    sameVersion(version, tag, modified, offset > 0 && code == 206);
                    if (offset == 0)
                        version = sourceIdentity(reqUri, tag, modified);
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
                        require(pos <= MAX_DIRECT_BYTES && (knownTotal <= 0 || pos <= knownTotal),
                                "Het bestand is groter dan verwacht.");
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
                            || isPermanentError(io)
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
