package nl.duodeck;

import static nl.duodeck.Net.*;

import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/**
 * Official AllDebrid v4 / v4.1 API client (https://api.alldebrid.com).
 * Supports 1-tap API key verification, magnet upload + status polling + link unlocking.
 * API key is strictly confined to api.alldebrid.com.
 */
final class AllDebrid {
    static final String API = "https://api.alldebrid.com/";
    static final String KEY_URL = "https://alldebrid.com/apikeys/";

    final Net net;
    final String key;

    AllDebrid(Net net, String key) {
        this.net = net;
        this.key = key;
    }

    static boolean isCdnHost(String host) {
        if (host == null)
            return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.matches("(?:[a-z0-9-]+\\.)*alldebrid\\.com")
                || h.matches("(?:[a-z0-9-]+\\.)*alldebrid\\.org")
                || h.matches("(?:[a-z0-9-]+\\.)*debrid\\.it");
    }

    static final class Account {
        final String username, email;
        final boolean premium, trial;
        final long premiumUntil;
        Account(JSONObject j) {
            username = j.optString("username", "").trim();
            email = j.optString("email", "").trim();
            premium = j.optBoolean("isPremium", false);
            trial = j.optBoolean("isTrial", false);
            premiumUntil = Math.max(0L, j.optLong("premiumUntil", 0L)) * 1000L;
        }
        String statusText() {
            if (!premium)
                return trial ? "Proefaccount" : "Gratis account";
            if (premiumUntil > System.currentTimeMillis()) {
                long days = (premiumUntil - System.currentTimeMillis()) / 86_400_000L;
                return "Premium · nog " + Math.max(1, days) + " dagen";
            }
            return "Premium actief ✓";
        }
    }

    static final class MagnetLink {
        final String link, filename;
        final long size;
        MagnetLink(JSONObject j) {
            link = j.optString("link", "").trim();
            filename = j.optString("filename", "").trim();
            size = Math.max(0L, j.optLong("size", 0L));
        }
    }

    static final class MagnetStatus {
        final long id, size, downloaded, speed;
        final int statusCode, seeders;
        final String status, filename;
        final List<MagnetLink> links = new ArrayList<>();
        MagnetStatus(JSONObject j) {
            id = j.optLong("id", -1L);
            filename = j.optString("filename", "");
            size = Math.max(0L, j.optLong("size", 0L));
            downloaded = Math.max(0L, j.optLong("downloaded", 0L));
            speed = Math.max(0L, j.optLong("downloadSpeed", 0L));
            statusCode = j.optInt("statusCode", 0);
            seeders = j.has("seeders") && !j.isNull("seeders") ? j.optInt("seeders", -1) : -1;
            status = j.optString("status", "");
            JSONArray la = j.optJSONArray("links");
            if (la != null) {
                for (int i = 0; i < la.length(); i++) {
                    JSONObject o = la.optJSONObject(i);
                    if (o != null && !o.optString("link", "").isEmpty())
                        links.add(new MagnetLink(o));
                }
            }
        }
        boolean ready() {
            return statusCode == 4 && !links.isEmpty();
        }
        boolean failed() {
            return statusCode >= 5;
        }
        int percent() {
            if (ready()) return 100;
            if (size <= 0) return 0;
            return (int) Math.max(0, Math.min(99, downloaded * 100L / size));
        }
    }

    static final class Unlocked {
        final String filename, downloadUrl;
        final long fileSize;
        Unlocked(JSONObject j) throws Problem {
            filename = Files.safe(j.optString("filename", "game.bin"));
            fileSize = Math.max(0L, j.optLong("filesize", 0L));
            downloadUrl = j.optString("link", "").trim();
            require(!downloadUrl.isEmpty(), "AllDebrid gaf geen downloadlink terug.");
            DirectDownloader.validateUrl(downloadUrl, true);
        }
    }

    private JSONObject callData(String path, String formBody) throws Exception {
        require(key != null && key.matches("[A-Za-z0-9._~-]{12,512}"),
                "Koppel eerst je AllDebrid API-sleutel.");
        String sep = path.contains("?") ? "&" : "?";
        String url = API + path + sep + "agent=DuoShop";
        String ct = formBody != null ? "application/x-www-form-urlencoded" : null;
        byte[] body = formBody != null ? utf(formBody) : null;
        try (Reply r = net.transport.send(https(url), key, ct, body)) {
            require(r.status < 300 || r.status >= 400, "AllDebrid omleiding geweigerd.");
            require(r.status != 401 && r.status != 403,
                    "AllDebrid weigert toegang. Controleer je API-sleutel.");
            require(r.status < 500, "AllDebrid is tijdelijk onbereikbaar.");
            JSONObject root = new JSONObject(new String(read(r.in, 4 * MB), StandardCharsets.UTF_8));
            if (!"success".equalsIgnoreCase(root.optString("status"))) {
                JSONObject err = root.optJSONObject("error");
                String msg = err != null ? err.optString("message", "") : "";
                throw new Problem(msg.isEmpty() ? "AllDebrid weigert deze aanvraag." : "AllDebrid: " + msg);
            }
            JSONObject data = root.optJSONObject("data");
            require(data != null, "Onverwacht antwoord van AllDebrid.");
            return data;
        }
    }

    Account verify() throws Exception {
        JSONObject data = callData("v4/user", null);
        JSONObject user = data.optJSONObject("user");
        require(user != null, "Geen geldig AllDebrid-account.");
        return new Account(user);
    }

    long uploadMagnet(String magnet) throws Exception {
        require(Box.magnet(magnet), "Ongeldige magnet-link.");
        JSONObject data = callData("v4/magnet/upload", "magnets[]=" + enc(magnet));
        JSONArray arr = data.optJSONArray("magnets");
        require(arr != null && arr.length() > 0, "AllDebrid kon deze magnet niet toevoegen.");
        JSONObject first = arr.getJSONObject(0);
        if (first.has("error")) {
            JSONObject e = first.optJSONObject("error");
            throw new Problem("AllDebrid: " + (e != null ? e.optString("message", "mislukt") : "mislukt"));
        }
        long id = first.optLong("id", -1L);
        require(id > 0, "Geen AllDebrid magnet-ID ontvangen.");
        return id;
    }

    MagnetStatus status(long id) throws Exception {
        JSONObject data = callData("v4.1/magnet/status", "id=" + id);
        Object m = data.opt("magnets");
        if (m instanceof JSONObject)
            return new MagnetStatus((JSONObject) m);
        if (m instanceof JSONArray && ((JSONArray) m).length() > 0)
            return new MagnetStatus(((JSONArray) m).getJSONObject(0));
        throw new Problem("AllDebrid magnet-status niet gevonden.");
    }

    Unlocked unlock(String link) throws Exception {
        return new Unlocked(callData("v4/link/unlock", "link=" + enc(link)));
    }

    static MagnetLink pickBestLink(List<MagnetLink> links, String system) {
        if (links.isEmpty())
            return null;
        MagnetLink best = null;
        for (MagnetLink l : links) {
            if (Systems.fits(system, l.filename) && (best == null || l.size > best.size))
                best = l;
        }
        return best != null ? best : links.get(0);
    }
}
