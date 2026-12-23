package nl.duodeck;

import static nl.duodeck.Net.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/**
 * Official Real-Debrid REST API v1.0 client (https://api.real-debrid.com/rest/1.0).
 * Supports 1-tap API token verification, massive cached torrent pool (addMagnet -> selectFiles -> unrestrict),
 * and direct hoster unrestriction. Bearer token is strictly confined to api.real-debrid.com.
 */
final class RealDebrid {
    static final String API = "https://api.real-debrid.com/rest/1.0/";
    static final String TOKEN_URL = "https://real-debrid.com/apitoken";

    final Net net;
    final String key;

    RealDebrid(Net net, String key) {
        this.net = net;
        this.key = key;
    }

    static boolean isCdnHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.matches("(?:[a-z0-9-]+\\.)*real-debrid\\.com")
                || h.matches("(?:[a-z0-9-]+\\.)*rdb\\.so")
                || h.matches("(?:[a-z0-9-]+\\.)*rdeb\\.io");
    }

    static final class Account {
        final String username, email, type, expiration;
        final long premiumSeconds;
        Account(JSONObject j) {
            username = j.optString("username", "").trim();
            email = j.optString("email", "").trim();
            type = j.optString("type", "").trim();
            premiumSeconds = Math.max(0L, j.optLong("premium", 0L));
            expiration = j.optString("expiration", "").trim();
        }
        boolean premium() {
            return "premium".equalsIgnoreCase(type) || premiumSeconds > 0;
        }
        String statusText() {
            if (!premium())
                return "Gratis (Premium vereist voor torrents)";
            long days = premiumSeconds / 86400L;
            return days > 0 ? "Premium · nog " + days + " dagen" : "Premium actief ✓";
        }
    }

    static final class TorrentFile {
        final int id;
        final String path;
        final long bytes;
        TorrentFile(JSONObject j) {
            id = j.optInt("id", -1);
            path = j.optString("path", "");
            bytes = Math.max(0L, j.optLong("bytes", 0L));
        }
    }

    static final class TorrentInfo {
        final String id, filename, status;
        final int progress, seeders;
        final long speed;
        final List<TorrentFile> files = new ArrayList<>();
        final List<String> links = new ArrayList<>();
        TorrentInfo(JSONObject j) {
            id = j.optString("id", "");
            filename = j.optString("filename", "");
            status = j.optString("status", "").toLowerCase(Locale.ROOT);
            progress = (int) Math.max(0, Math.min(100, Math.round(j.optDouble("progress", 0.0))));
            seeders = j.has("seeders") && !j.isNull("seeders") ? j.optInt("seeders", -1) : -1;
            speed = Math.max(0L, j.optLong("speed", 0L));
            JSONArray fa = j.optJSONArray("files");
            if (fa != null) {
                for (int i = 0; i < fa.length(); i++) {
                    JSONObject fo = fa.optJSONObject(i);
                    if (fo != null)
                        files.add(new TorrentFile(fo));
                }
            }
            JSONArray la = j.optJSONArray("links");
            if (la != null) {
                for (int i = 0; i < la.length(); i++) {
                    String l = la.optString(i, "");
                    if (!l.isEmpty())
                        links.add(l);
                }
            }
        }
        boolean ready() {
            return "downloaded".equals(status) && !links.isEmpty();
        }
        boolean needsSelection() {
            return "waiting_files_selection".equals(status);
        }
        boolean failed() {
            return "magnet_error".equals(status) || "error".equals(status)
                    || "virus".equals(status) || "dead".equals(status);
        }
    }

    static final class Unrestricted {
        final String filename, downloadUrl;
        final long fileSize;
        Unrestricted(JSONObject j) throws Problem {
            filename = Files.safe(j.optString("filename", "game.bin"));
            fileSize = Math.max(0L, j.optLong("filesize", 0L));
            downloadUrl = j.optString("download", "").trim();
            require(!downloadUrl.isEmpty(), "Real-Debrid gaf geen downloadlink terug.");
            DirectDownloader.validateUrl(downloadUrl, true);
        }
    }

    private String callRaw(String path, String formBody) throws Exception {
        require(key != null && key.matches("[A-Za-z0-9._~-]{12,512}"),
                "Koppel eerst je Real-Debrid API-token.");
        String ct = formBody != null ? "application/x-www-form-urlencoded" : null;
        byte[] body = formBody != null ? utf(formBody) : null;
        try (Reply r = net.transport.send(https(API + path), key, ct, body)) {
            require(r.status < 300 || r.status >= 400, "Real-Debrid omleiding geweigerd.");
            require(r.status != 401 && r.status != 403,
                    "Real-Debrid weigert toegang. Controleer je API-token en abonnement.");
            require(r.status != 429, "Real-Debrid limiet bereikt. Wacht even en probeer opnieuw.");
            require(r.status < 500, "Real-Debrid is tijdelijk onbereikbaar.");
            String raw = new String(read(r.in, 4 * MB), StandardCharsets.UTF_8);
            if (r.status >= 400) {
                String msg = "Real-Debrid weigert deze aanvraag (HTTP " + r.status + ").";
                try {
                    String err = new JSONObject(raw).optString("error", "");
                    if (!err.isEmpty())
                        msg = "Real-Debrid: " + err;
                } catch (Exception ignored) {
                }
                throw new Problem(msg);
            }
            return raw;
        }
    }

    Account verify() throws Exception {
        return new Account(new JSONObject(callRaw("user", null)));
    }

    String addMagnet(String magnet) throws Exception {
        require(Box.magnet(magnet), "Ongeldige magnet-link.");
        JSONObject j = new JSONObject(callRaw("torrents/addMagnet", "magnet=" + enc(magnet)));
        String id = j.optString("id", "").trim();
        require(!id.isEmpty(), "Real-Debrid gaf geen taak-ID terug.");
        return id;
    }

    TorrentInfo info(String id) throws Exception {
        require(id != null && id.matches("[A-Za-z0-9_-]{3,40}"), "Ongeldig Real-Debrid ID.");
        return new TorrentInfo(new JSONObject(callRaw("torrents/info/" + id, null)));
    }

    void selectFiles(String id, String filesSpec) throws Exception {
        require(id != null && id.matches("[A-Za-z0-9_-]{3,40}"), "Ongeldig Real-Debrid ID.");
        callRaw("torrents/selectFiles/" + id, "files=" + enc(filesSpec));
    }

    Unrestricted unrestrict(String link) throws Exception {
        JSONObject j = new JSONObject(callRaw("unrestrict/link", "link=" + enc(link)));
        return new Unrestricted(j);
    }

    /** Picks the single best ROM/archive file ID from a Real-Debrid torrent to avoid downloading bloat. */
    static String pickBestFileIds(List<TorrentFile> files, String system) {
        if (files.isEmpty())
            return "all";
        TorrentFile best = null;
        for (TorrentFile f : files) {
            String name = f.path;
            int sl = name.lastIndexOf('/');
            if (sl >= 0) name = name.substring(sl + 1);
            if (Systems.fits(system, name) && (best == null || f.bytes > best.bytes))
                best = f;
        }
        return best != null && best.id > 0 ? String.valueOf(best.id) : "all";
    }
}
