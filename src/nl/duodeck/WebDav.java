package nl.duodeck;
import static nl.duodeck.Net.*;

import java.net.URI;
import java.util.*;
import org.json.*;

/** Read one verified object from TorBox's read-only HTTPS WebDAV. Never enumerate the DAV root. */
final class WebDav {
    static final String BASE = "https://webdav.torbox.app/";
    static final String MATCH = "Geen unieke bestandsmatch in Mijn TorBox. Opslag gestopt.";
    static final String LATER = "Nog niet in TorBox WebDAV. Probeer over 15 minuten opnieuw op te slaan.";

    static boolean privateTicket(String raw, String key) throws Exception {
        URI u = https(raw);
        String q = u.getRawQuery();
        if (!isCdn(u.getHost()) || q == null || q.indexOf('&') >= 0 || key == null || key.isEmpty())
            return false;
        int eq = q.indexOf('=');
        if (eq <= 0)
            return false;
        String k = decodePercent(q.substring(0, eq));
        String v = decodePercent(q.substring(eq + 1));
        if (!"token".equalsIgnoreCase(k) || !v.equalsIgnoreCase(key))
            return false;
        String target = raw.substring(0, raw.indexOf('?'));
        cdn(target, key);
        return u.getRawPath().matches("/[a-zA-Z0-9._/-]{8,2048}") && !u.getPath().contains("..")
                && !u.getPath().contains("//");
    }

    static boolean origin(URI u) {
        return "https".equals(u.getScheme()) && "webdav.torbox.app".equals(u.getRawAuthority())
                && u.getRawQuery() == null && u.getRawFragment() == null && u.getPath().startsWith("/")
                && !u.getPath().contains("//") && !u.getPath().contains("\\");
    }

    static URI target(Box.Ref ref, Box.Item selected, JSONArray matches) throws Exception {
        require(matches.length() > 0 && matches.length() < 50, MATCH);
        String result = null;
        for (int i = 0; i < matches.length(); i++) {
            JSONObject task = matches.getJSONObject(i);
            JSONArray files = task.optJSONArray("files");
            if (files == null)
                continue;
            for (int n = 0; n < files.length(); n++) {
                JSONObject f = files.getJSONObject(n);
                String path = f.getString("name");
                String leaf = path.substring(path.lastIndexOf('/') + 1);
                if (!selected.name.equalsIgnoreCase(leaf)
                        && !selected.name.equalsIgnoreCase(f.optString("short_name")))
                    continue;
                require(result == null && task.getLong("id") == ref.id
                                && ref.kind().equals(task.getString("download_type"))
                                && new Box.State(task).ready&& f.getLong("id")
                                        == selected.id&& selected.name.equals(leaf)
                                && selected.name.equals(new Box.Item(f).name)
                                && selected.size == f.getLong("size"),
                        MATCH);
                String folder = task.getString("name");
                require(path.equals(folder) && files.length() == 1 || path.startsWith(folder + "/"), MATCH);
                String[] parts = path.split("/", -1);
                require(!folder.contains("/") && parts.length <= 8 && path.length() < 1024, MATCH);
                StringJoiner joined = new StringJoiner("/");
                for (String part : parts) {
                    require(!part.isEmpty() && !part.startsWith(".") && !part.endsWith(".")
                                    && part.equals(part.trim()) && part.length() <= 180
                                    && !part.matches("(?s).*[\\\\:*?\"<>|%#\\p{Cntrl}\\p{Cf}].*"),
                            MATCH);
                    joined.add(enc(part));
                }
                result = BASE + joined;
            }
        }
        require(result != null, MATCH);
        URI u = https(result);
        require(origin(u), MATCH);
        return u;
    }

    private static Reply get(Net net, URI u, String key) throws Exception {
        require(origin(u) && !containsSecret(u.getRawPath(), key), MATCH);
        net.checkQuota();
        Reply r = net.transport.send(u, key, null, null);
        try {
            net.quota(r);
            // A successful explicit refresh can answer 303 to the root. Do not visit it.
            boolean refreshed =
                    u.toString().equals(BASE + "refresh") && r.status == 303 && "/".equals(r.location);
            require(refreshed || r.location == null && (r.status < 300 || r.status >= 400),
                    "TorBox WebDAV-omleiding geblokkeerd.");
            require(r.status != 401 && r.status != 403,
                    "TorBox WebDAV weigert toegang. Controleer je account en abonnement.");
            return r;
        } catch (Exception e) {
            r.close();
            throw e;
        }
    }

    static Reply open(Net net, String key, Box.Ref ref, Box.Item choice, JSONArray matches) throws Exception {
        URI u = target(ref, choice, matches);
        Reply r = get(net, u, key);
        if (r.status == 404) {
            r.close();
            // The documented directory cache can lag by 15 minutes after a new job.
            try (Reply refresh = get(net, https(BASE + "refresh"), key)) {
                require(refresh.status == 200 || refresh.status == 204 || refresh.status == 303, LATER);
            }
            if (net.transport == Net.HTTPS)
                try {
                    Thread.sleep(600);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new java.io.InterruptedIOException("Onderbroken");
                }
            r = get(net, u, key);
        }
        if (binary(r) && r.size == choice.size)
            return r;
        r.close();
        throw new Problem(
                r.status == 404 ? LATER : "TorBox WebDAV gaf geen passend bestand. Opslag gestopt.");
    }
}
