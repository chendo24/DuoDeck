package nl.duodeck;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Net {
    static final String API = "https://api.torbox.app/v1/api/";
    static final String UDB = "https://db.universal-team.net/data/full.json";
    static final String HUB = "https://hh3.gbdev.io/api/search";
    static final int MB = 1024 * 1024;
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
        if (t instanceof JSONException)
            return "Onverwachte gegevens. Controleer het bronformaat.";
        if (t instanceof SecurityException)
            return "Geen toegang meer. Kies opnieuw een lokale map of bestand.";
        if (t instanceof InterruptedIOException)
            return "Verbinding onderbroken. Probeer later opnieuw.";
        return "Geen verbinding of toegang. Controleer wifi, bron en opslag.";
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
                torznab ? "Gebruik de Torznab-URL tot en met /api, zonder sleutel."
                        : "Gebruik een HTTPS-link naar een .json-bestand zonder parameters.");
        return u;
    }
    static boolean isCdn(String h) {
        return h.toLowerCase(Locale.ROOT).matches("(?:[a-z0-9-]+\\.)+tb-cdn\\.(cx|io|pw|sh|st|to|earth)");
    }
    static URI cdn(String raw, String key) throws Exception {
        URI u = https(raw);
        require(isCdn(u.getHost()) && !raw.contains(key) && !URLDecoder.decode(raw, "UTF-8").contains(key),
                "Onbekende downloadserver of onveilige link. Download geblokkeerd.");
        return u;
    }
    static byte[] read(InputStream in, int max) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) {
            require(out.size() + n <= max, "Bestand of antwoord is te groot.");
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
        long seconds = 60;
        try {
            long n = Long.parseLong(r.retryAfter.trim());
            if (n >= 0 && n <= Integer.MAX_VALUE)
                seconds = Math.max(1, n);
        } catch (Exception ignored) {
        }
        waitUntil = Math.max(waitUntil, System.currentTimeMillis() + seconds * 1000);
        if (prefs != null)
            prefs.edit().putLong("boxUntil", waitUntil).apply();
        checkQuota();
    }
    static class Reply implements AutoCloseable {
        String retryAfter;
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
    static final Transport HTTPS = (u, bearer, type, body) -> {
        for (InetAddress addr : InetAddress.getAllByName(u.getHost())) {
            require(!(addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isSiteLocalAddress()
                            || addr.isLinkLocalAddress() || addr.isMulticastAddress()
                            || (addr instanceof Inet6Address && (addr.getAddress()[0] & 254) == 252)),
                    "Lokale serveradressen worden niet ondersteund.");
        }
        HttpsURLConnection c = (HttpsURLConnection) u.toURL().openConnection();
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(12000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "DuoDeck/2.2 Android personal");
        c.setRequestProperty("Accept-Encoding", "identity");
        if (bearer != null)
            c.setRequestProperty("Authorization", "Bearer " + bearer);
        try {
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
            InputStream input = code >= 400 ? c.getErrorStream() : code >= 300 ? null : c.getInputStream();
            return new Reply(code, c.getHeaderField("Location"), c.getContentType(), c.getContentLengthLong(),
                    input == null ? new ByteArrayInputStream(new byte[0]) : input) {
                { retryAfter = c.getHeaderField("Retry-After"); }
                public void close() throws IOException {
                    try {
                        super.close();
                    } finally {
                        c.disconnect();
                    }
                }
            };
        } catch (Exception e) {
            c.disconnect();
            throw e;
        }
    };
    interface Head {
        String location(URI url) throws Exception;
    }
    final Head head;
    static String githubHead(URI u) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) u.toURL().openConnection();
        c.setRequestMethod("HEAD");
        c.setInstanceFollowRedirects(false);
        c.setUseCaches(false);
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        try {
            require(c.getResponseCode() == 302, "Geen geldige GitHub-release gevonden.");
            return c.getHeaderField("Location");
        } finally {
            c.disconnect();
        }
    }
    static boolean release(URI u) {
        return u.getRawAuthority().equals("github.com") && u.getRawQuery() == null
                && u.getRawPath().matches("/[\\w-]+/[\\w.-]+/releases/download/[\\w.+-]+/[\\w.+-]+")
                && !u.getRawPath().contains("..") && Files.supported(u.getPath());
    }
    String resolveRelease(URI url) throws Exception {
        require(release(url), "Geen ondersteunde GitHub-release.");
        String loc = head.location(url);
        require(loc != null, "Geen tijdelijke bestandslink.");
        URI target = https(loc);
        String name = Files.safe(url.getPath());
        require(target.getRawAuthority().equals("release-assets.githubusercontent.com")
                        && target.getRawPath().matches(
                                "/github-production-release-asset/[0-9]+/[a-f0-9-]{36}")
                        && target.getRawQuery() != null,
                "Onbekende GitHub-bestemming.");
        android.net.Uri uri = android.net.Uri.parse(loc);
        String cd = uri.getQueryParameter("response-content-disposition");
        require(("attachment; filename=" + name).equals(cd) && uri.getQueryParameter("sig") != null
                        && "https".equals(uri.getQueryParameter("spr"))
                        && uri.getQueryParameters("se").size() == 1
                        && java.time.Instant.parse(uri.getQueryParameter("se"))
                                   .isAfter(java.time.Instant.now().plusSeconds(30)),
                "Bestandslink verlopen of ongeldig.");
        return loc;
    }
    final Transport transport;
    Net(Transport t) {
        this(t, Net::githubHead);
    }
    Net(Transport t, Head h) {
        transport = t;
        head = h;
    }
    String meta(String endpoint, String key, String query, boolean torznab) throws Exception {
        return meta(endpoint, key, query, torznab, 1);
    }
    String meta(String endpoint, String key, String query, boolean torznab, int page) throws Exception {
        URI u;
        if (endpoint.equals(HUB)) {
            require(key == null && !torznab, "Broninstelling ongeldig.");
            u = https(HUB + "?typetag=game&page=" + page + "&title=" + enc(query));
        } else {
            u = metadata(endpoint, torznab);
            if (torznab) {
                require(key != null, "Voer eerst de Torznab-sleutel in.");
                u = https(endpoint + "?t=search&limit=50&apikey=" + enc(key) + "&q=" + enc(query));
                key = null;
            }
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
            if (r.status == 200
                    && !(r.type.contains("html") || r.type.contains("json") || r.type.contains("xml")
                            || r.type.startsWith("text/") || r.type.contains("package-archive")
                            || r.type.contains("msdownload") || r.type.contains("executable")))
                return r;
            r.close();
            require(Arrays.asList(301, 302, 303, 307, 308).contains(r.status) && r.location != null,
                    "Geen geldig bestand van TorBox (HTTP " + r.status + ").");
            u = cdn(u.resolve(new URI(r.location)).toString(), key);
        }
        throw new Problem("Te veel omleidingen.");
    }
}
