package nl.duodeck;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.HttpsURLConnection;

/**
 * Hardened HTTPS session for public ROM catalogues and free metadata providers.
 * Enforces HTTPS-443, public-IP SSRF validation and optional host allowlisting on EVERY hop,
 * domain/path/expiry-scoped cookies (never leaked cross-host), safe redirect method downgrading,
 * magic-byte-checked GZIP decoding, polite per-host cooldown, and shared cooperative cancellation.
 */
final class Web {
    static final String BROWSER_UA = Net.USER_AGENT;
    private static final int MAX_COOKIES = 64;
    private static final int MAX_HOPS = 6;

    static final class Response {
        final int status;
        final String url, type, body, retryAfter, cfMitigated;

        Response(int status, String url, String type, String body) {
            this(status, url, type, body, null, null);
        }

        Response(int status, String url, String type, String body, String retryAfter, String cfMitigated) {
            this.status = status;
            this.url = url;
            this.type = type == null ? "" : type.toLowerCase(Locale.ROOT);
            this.body = body == null ? "" : body;
            this.retryAfter = retryAfter == null ? "" : retryAfter;
            this.cfMitigated = cfMitigated == null ? "" : cfMitigated;
        }
    }

    static final class BinaryResponse {
        final int status;
        final String url, type, retryAfter, cfMitigated;
        final byte[] data;

        BinaryResponse(int status, String url, String type, byte[] data) {
            this(status, url, type, data, null, null);
        }

        BinaryResponse(int status, String url, String type, byte[] data, String retryAfter, String cfMitigated) {
            this.status = status;
            this.url = url;
            this.type = type == null ? "" : type.toLowerCase(Locale.ROOT);
            this.data = data == null ? new byte[0] : data;
            this.retryAfter = retryAfter == null ? "" : retryAfter;
            this.cfMitigated = cfMitigated == null ? "" : cfMitigated;
        }
    }

    private static final class CookieEntry {
        final String name, value, domain, path;
        final boolean hostOnly;
        final long expiresAt;

        CookieEntry(String name, String value, String domain, String path, boolean hostOnly, long expiresAt) {
            this.name = name;
            this.value = value;
            this.domain = domain;
            this.path = path;
            this.hostOnly = hostOnly;
            this.expiresAt = expiresAt;
        }

        boolean matches(String host, String reqPath, long now) {
            if (expiresAt > 0 && expiresAt <= now)
                return false;
            String h = host.toLowerCase(Locale.ROOT);
            boolean hostOk = hostOnly ? h.equals(domain) : (h.equals(domain) || h.endsWith("." + domain));
            if (!hostOk)
                return false;
            String p = reqPath == null || reqPath.isEmpty() ? "/" : reqPath;
            return p.equals(path) || (p.startsWith(path) && (path.endsWith("/") || p.charAt(path.length()) == '/'));
        }
    }

    private final Map<String, CookieEntry> cookies = new LinkedHashMap<>();
    private final String userAgent;
    private final Net net;
    private final Predicate<String> allowHost;
    private final AtomicBoolean cancelFlag;

    Web() {
        this(null, BROWSER_UA, null, null);
    }

    Web(String ua) {
        this(null, ua, null, null);
    }

    Web(Net net) {
        this(net, BROWSER_UA, null, null);
    }

    Web(Net net, String ua) {
        this(net, ua, null, null);
    }

    Web(Net net, String ua, Predicate<String> allowHost) {
        this(net, ua, allowHost, null);
    }

    Web(Net net, String ua, Predicate<String> allowHost, AtomicBoolean cancelFlag) {
        this.net = net;
        this.userAgent = ua == null || ua.isEmpty() ? BROWSER_UA : ua;
        this.allowHost = allowHost;
        this.cancelFlag = cancelFlag;
    }

    Response get(String url) throws Exception {
        return get(url, null, 8 * Net.MB);
    }

    Response get(String url, String referer) throws Exception {
        return get(url, referer, 8 * Net.MB);
    }

    Response get(String url, String referer, int maxBytes) throws Exception {
        BinaryResponse br = requestBytes(url, null, null, referer, maxBytes, false, false);
        return asText(br);
    }

    Response post(String url, String form, String referer) throws Exception {
        return post(url, form, referer, 8 * Net.MB);
    }

    Response post(String url, String form, String referer, int maxBytes) throws Exception {
        BinaryResponse br = requestBytes(url, form, "application/x-www-form-urlencoded; charset=UTF-8",
                referer, maxBytes, true, false);
        return asText(br);
    }

    Response postForm(String url, String form, String referer, int maxBytes) throws Exception {
        BinaryResponse br = requestBytes(url, form, "application/x-www-form-urlencoded",
                referer, maxBytes, false, false);
        return asText(br);
    }

    BinaryResponse getBytes(String url, int maxBytes) throws Exception {
        Media.validate(url);
        return requestBytes(url, null, null, null, maxBytes, false, true);
    }

    private static final java.util.regex.Pattern INTERSTITIAL = java.util.regex.Pattern.compile(
            "(?is)<title[^>]{0,160}>\\s*(?:just a moment|attention required|access denied|403 forbidden"
            + "|502 bad gateway|503 service unavailable|checking your browser|ddos-guard)"
            + "|(?:window\\.)?_cf_chl_opt\\s*=|enable javascript and cookies to continue");

    private Response asText(BinaryResponse r) throws Exception {
        checkCancelled();
        String text = new String(r.data, StandardCharsets.UTF_8);
        if (r.status == 200 && r.type.contains("html")
                && INTERSTITIAL.matcher(text).region(0, Math.min(16384, text.length())).find()) {
            if (net == null || net.transport == Net.HTTPS)
                Net.recordHostCooldown(Net.https(r.url).getHost(), 200, r.retryAfter, "challenge");
            throw new Net.Problem("De bron toont een controlepagina. Probeer het later opnieuw.");
        }
        return new Response(r.status, r.url, r.type, text, r.retryAfter, r.cfMitigated);
    }

    /** Reject a binary redirect before reading its body. Only getBytes reads image responses. */
    static void validateBody(int status, String mime, boolean image, String mitigation) throws Net.Problem {
        Net.require(!Net.challenge(status, mitigation), "De bron vraagt om een browsercontrole. Probeer later opnieuw.");
        if (status != 200)
            return;
        String t = mime == null ? "" : mime.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        Net.require(image ? t.matches("image/(png|jpe?g|gif|webp)") : t.startsWith("text/") || t.equals("application/json")
                        || t.endsWith("+json") || t.equals("application/xhtml+xml") || t.equals("application/javascript"),
                "Onverwacht antwoord van de bron.");
    }

    // WordPress uses a structured HTTP 400 to mark the end of a catalogue. Keep this one
    // diagnostic response bounded. Never read arbitrary attachments, 206 or generic error pages.
    private static boolean pageError(int status, String mime, boolean image) {
        if (image || status != 400 || mime == null)
            return false;
        String t = mime.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        return "application/json".equals(t) || t.endsWith("+json");
    }

    private void checkAllowed(URI uri) throws Net.Problem {
        if (allowHost != null) {
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            Net.require(allowHost.test(host), "Niet-toegestane server geblokkeerd: " + host);
        }
    }

    private static URI resolveHop(URI base, String location) throws Net.Problem {
        try {
            String encoded = DirectDownloader.encodeRedirectLocation(location);
            URI next = base.resolve(new URI(encoded));
            return Net.https(next.toString());
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw new Net.Problem("Ongeldige omleiding.");
        }
    }

    private AtomicBoolean effectiveCancel() {
        return cancelFlag != null ? cancelFlag : Net.currentCancel();
    }

    private void checkCancelled() throws InterruptedIOException {
        AtomicBoolean eff = effectiveCancel();
        if (Thread.currentThread().isInterrupted() || (eff != null && eff.get()))
            throw new InterruptedIOException();
    }

    private BinaryResponse requestBytes(String raw, String form, String contentType, String referer,
            int maxBytes, boolean ajax, boolean image)
            throws Exception {
        checkCancelled();
        URI uri = Net.https(raw);
        checkAllowed(uri);
        if (net != null && net.transport != Net.HTTPS)
            return transportRequest(uri, form, contentType, maxBytes, image);

        byte[] body = form == null ? null : form.getBytes(StandardCharsets.UTF_8);
        String activeContentType = body == null ? null : contentType;
        String activeReferer = referer;
        String initialHost = uri.getHost().toLowerCase(Locale.ROOT);
        AtomicBoolean effCancel = effectiveCancel();

        for (int hop = 0; hop <= MAX_HOPS; hop++) {
            checkCancelled();
            checkAllowed(uri);
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            Net.checkHostCooldown(host);
            for (InetAddress addr : InetAddress.getAllByName(host))
                Net.require(Net.isPublicAddress(addr), "Lokale serveradressen worden niet ondersteund.");

            HttpsURLConnection c = (HttpsURLConnection) uri.toURL().openConnection();
            Net.registerConnection(c, effCancel);
            try {
                checkCancelled();
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                c.setConnectTimeout(12000);
                c.setReadTimeout(30000);
                c.setRequestProperty("User-Agent", userAgent);
                c.setRequestProperty("Accept",
                        image ? "image/webp,image/png,image/jpeg,image/gif"
                              : "text/html,application/xhtml+xml,application/json,text/plain;q=0.9,*/*;q=0.5");
                c.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
                c.setRequestProperty("Accept-Encoding", "gzip");
                if (activeReferer != null && !activeReferer.isEmpty())
                    c.setRequestProperty("Referer", activeReferer);
                String cookieHeader = buildCookieHeader(host, uri.getPath());
                if (!cookieHeader.isEmpty())
                    c.setRequestProperty("Cookie", cookieHeader);

                if (body != null) {
                    c.setDoOutput(true);
                    c.setRequestMethod("POST");
                    c.setRequestProperty("Content-Type", activeContentType);
                    if (ajax)
                        c.setRequestProperty("X-Requested-With", "XMLHttpRequest");
                    c.setRequestProperty("Origin", "https://" + host);
                    c.setFixedLengthStreamingMode(body.length);
                    try (OutputStream o = c.getOutputStream()) {
                        o.write(body);
                    }
                } else {
                    c.setRequestMethod("GET");
                }
                checkCancelled();
                int status = c.getResponseCode();
                String retryAfter = c.getHeaderField("Retry-After");
                String cfMitigated = c.getHeaderField("Cf-Mitigated");
                Net.recordHostCooldown(host, status, retryAfter, cfMitigated);
                collectCookies(c, host);
                String location = c.getHeaderField("Location");
                if (isRedirect(status) && location != null) {
                    URI next = resolveHop(uri, location);
                    checkAllowed(next);
                    if (image)
                        Media.validate(next.toString());
                    String nextHost = next.getHost().toLowerCase(Locale.ROOT);
                    boolean hostChanged = !nextHost.equals(host);
                    if (status == 303 || ((status == 301 || status == 302) && body != null)) {
                        body = null;
                        activeContentType = null;
                    } else if ((status == 307 || status == 308) && body != null && hostChanged) {
                        throw new Net.Problem("Cross-origin POST-omleiding geblokkeerd.");
                    }
                    if (hostChanged || !nextHost.equals(initialHost))
                        activeReferer = null;
                    uri = next;
                    continue;
                }
                validateBody(status, c.getContentType(), image, cfMitigated);
                boolean jsonError = pageError(status, c.getContentType(), image);
                InputStream rawIn = status == 200 ? c.getInputStream() : jsonError ? c.getErrorStream() : null;
                byte[] data;
                if (rawIn == null) {
                    data = new byte[0];
                } else {
                    InputStream stream = rawIn;
                    if ("gzip".equalsIgnoreCase(c.getContentEncoding())) {
                        PushbackInputStream pb = new PushbackInputStream(rawIn, 2);
                        byte[] sig = new byte[2];
                        int n = 0, rd;
                        while (n < 2 && (rd = pb.read(sig, n, 2 - n)) > 0)
                            n += rd;
                        if (n <= 0) {
                            try { pb.close(); } catch (Exception ignored) {}
                            stream = new ByteArrayInputStream(new byte[0]);
                        } else {
                            pb.unread(sig, 0, n);
                            stream = (n == 2 && (sig[0] & 0xff) == 0x1f && (sig[1] & 0xff) == 0x8b)
                                    ? new GZIPInputStream(pb) : pb;
                        }
                    }
                    try (InputStream input = stream) {
                        data = Net.read(input, jsonError ? Math.min(maxBytes, 32768) : maxBytes);
                    }
                }
                return new BinaryResponse(status, uri.toString(), c.getContentType(), data, retryAfter, cfMitigated);
            } finally {
                Net.unregisterConnection(c);
                c.disconnect();
            }
        }
        throw new Net.Problem("Te veel omleidingen.");
    }

    /** Uses the injected transport in tests, so source parsing never needs the network. */
    private BinaryResponse transportRequest(URI uri, String form, String contentType, int maxBytes, boolean image) throws Exception {
        byte[] body = form == null ? null : form.getBytes(StandardCharsets.UTF_8);
        for (int hop = 0; hop <= MAX_HOPS; hop++) {
            checkCancelled();
            checkAllowed(uri);
            try (Net.Reply r = net.transport.send(uri, null, body == null ? null : contentType, body)) {
                if (isRedirect(r.status) && r.location != null) {
                    URI next = resolveHop(uri, r.location);
                    checkAllowed(next);
                    if (image)
                        Media.validate(next.toString());
                    boolean hostChanged = !next.getHost().equalsIgnoreCase(uri.getHost());
                    if (r.status == 303 || ((r.status == 301 || r.status == 302) && body != null))
                        body = null;
                    else if ((r.status == 307 || r.status == 308) && body != null && hostChanged)
                        throw new Net.Problem("Cross-origin POST-omleiding geblokkeerd.");
                    uri = next;
                    continue;
                }
                validateBody(r.status, r.type, image, r.cfMitigated);
                byte[] data = r.status == 200 ? Net.read(r.in, maxBytes)
                        : pageError(r.status, r.type, image) ? Net.read(r.in, Math.min(maxBytes, 32768))
                        : new byte[0];
                return new BinaryResponse(r.status, uri.toString(), r.type, data, r.retryAfter, r.cfMitigated);
            }
        }
        throw new Net.Problem("Te veel omleidingen.");
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private synchronized String buildCookieHeader(String host, String reqPath) {
        if (cookies.isEmpty())
            return "";
        long now = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder();
        for (Iterator<Map.Entry<String, CookieEntry>> it = cookies.entrySet().iterator(); it.hasNext(); ) {
            CookieEntry c = it.next().getValue();
            if (c.expiresAt > 0 && c.expiresAt <= now) {
                it.remove();
            } else if (c.matches(host, reqPath, now)) {
                if (sb.length() > 0)
                    sb.append("; ");
                sb.append(c.name).append('=').append(c.value);
            }
        }
        return sb.toString();
    }

    private synchronized void collectCookies(HttpsURLConnection c, String requestHost) {
        Map<String, List<String>> headers = c.getHeaderFields();
        if (headers == null)
            return;
        long now = System.currentTimeMillis();
        String reqHostLow = requestHost.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, List<String>> e : headers.entrySet()) {
            if (e.getKey() == null || !e.getKey().equalsIgnoreCase("Set-Cookie") || e.getValue() == null)
                continue;
            for (String header : e.getValue()) {
                if (header == null || header.length() > 4096)
                    continue;
                String[] parts = header.split(";");
                if (parts.length == 0)
                    continue;
                int eq = parts[0].indexOf('=');
                if (eq <= 0)
                    continue;
                String name = parts[0].substring(0, eq).trim();
                String val = parts[0].substring(eq + 1).trim();
                if (name.isEmpty())
                    continue;
                String domain = reqHostLow;
                String path = "/";
                boolean hostOnly = true;
                long expiresAt = 0; // session cookie
                boolean delete = false;
                boolean hasMaxAge = false;
                boolean reject = false;
                for (int i = 1; i < parts.length; i++) {
                    String attr = parts[i].trim();
                    int aeq = attr.indexOf('=');
                    String ak = (aeq < 0 ? attr : attr.substring(0, aeq)).trim().toLowerCase(Locale.ROOT);
                    String av = aeq < 0 ? "" : attr.substring(aeq + 1).trim();
                    if ("domain".equals(ak) && !av.isEmpty()) {
                        String d = av.toLowerCase(Locale.ROOT);
                        if (d.startsWith("."))
                            d = d.substring(1);
                        // Reject public-suffix or unrelated-domain cookie injection per RFC 6265 §5.3!
                        if (d.contains(".") && (reqHostLow.equals(d) || reqHostLow.endsWith("." + d))) {
                            domain = d;
                            hostOnly = false;
                        } else {
                            reject = true;
                            break;
                        }
                    } else if ("path".equals(ak) && av.startsWith("/")) {
                        path = av;
                    } else if ("max-age".equals(ak)) {
                        try {
                            long sec = Long.parseLong(av);
                            hasMaxAge = true;
                            if (sec <= 0) {
                                delete = true;
                            } else {
                                delete = false;
                                expiresAt = now + Math.min(sec, 86400L * 30L) * 1000L;
                            }
                        } catch (NumberFormatException ignored) {
                        }
                    } else if ("expires".equals(ak) && !hasMaxAge && !av.isEmpty()) {
                        long exp = parseCookieExpires(av);
                        if (exp != Long.MIN_VALUE) {
                            if (exp <= now)
                                delete = true;
                            else
                                expiresAt = Math.min(exp, now + 86400L * 30L * 1000L);
                        }
                    }
                }
                if (reject)
                    continue;
                String key = domain + "\n" + path + "\n" + name;
                if (delete) {
                    cookies.remove(key);
                } else {
                    if (cookies.size() >= MAX_COOKIES && !cookies.containsKey(key)) {
                        Iterator<String> it = cookies.keySet().iterator();
                        if (it.hasNext()) {
                            it.next();
                            it.remove();
                        }
                    }
                    cookies.put(key, new CookieEntry(name, val, domain, path, hostOnly, expiresAt));
                }
            }
        }
    }

    private static final java.util.regex.Pattern HYPHEN_COOKIE_DATE = java.util.regex.Pattern.compile(
            "^([A-Za-z]{3}),\\s*([0-9]{1,2})-([A-Za-z]{3})-([0-9]{2,4})\\s+([0-9]{2}:[0-9]{2}:[0-9]{2})\\s+([A-Za-z0-9+-]+)$");

    private static long parseCookieExpires(String raw) {
        String norm = raw.trim();
        java.util.regex.Matcher m = HYPHEN_COOKIE_DATE.matcher(norm);
        if (m.matches()) {
            String yr = m.group(4);
            if (yr.length() == 2) {
                int y = Integer.parseInt(yr);
                yr = Integer.toString(y >= 70 ? 1900 + y : 2000 + y);
            }
            norm = m.group(1) + ", " + m.group(2) + " " + m.group(3) + " " + yr + " " + m.group(5) + " " + m.group(6);
        }
        try {
            return java.time.ZonedDateTime.parse(norm,
                    java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.US))
                    .toInstant().toEpochMilli();
        } catch (Exception ignored) {
            return Long.MIN_VALUE;
        }
    }
}
