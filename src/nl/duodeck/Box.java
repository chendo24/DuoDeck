package nl.duodeck;
import static nl.duodeck.Net.*;

import java.io.*;
import java.util.*;
import org.json.*;

final class Box {
    final Net net;
    private final String key;
    Box(Net net, String key) {
        this.net = net;
        this.key = key;
    }
    static final class Ticket {
        final String url;
        private Ticket(String url) {
            this.url = url;
        }
    }
    static class Ref {
        final boolean web, usenet;
        final long id;
        Ref(boolean web, long id) {
            this(web, false, id);
        }
        Ref(boolean web, boolean usenet, long id) {
            if (web && usenet)
                throw new IllegalArgumentException();
            this.web = web;
            this.usenet = usenet;
            this.id = id;
        }
        String kind() {
            return usenet ? "usenet" : web ? "webdl" : "torrent";
        }
        String path() {
            return usenet ? "usenet/" : web ? "webdl/" : "torrents/";
        }
    }
    static class Item {
        final String name;
        final long size, id;
        Item(JSONObject j) throws Exception {
            id = j.getLong("id");
            size = j.optLong("size", -1);
            name = Files.safe(j.isNull("short_name") ? j.getString("name") : j.getString("short_name"));
            require(!j.optBoolean("infected") && !j.optBoolean("zipped") && id >= 0 && size > 0
                            && size <= Files.MAX,
                    "Geen veilig los bestand met bekende grootte.");
        }
    }
    static class State {
        final boolean ready, cached, active;
        final int percent, seeds, peers;
        final long speed, eta;
        final String label;
        final List<Item> files = new ArrayList<>();
        State(JSONObject j) throws Exception {
            String status = j.optString("download_state", "").toLowerCase(Locale.ROOT);
            require(!j.optBoolean("airlocked")
                            && !status.matches(".*(error|fail|dead|cancel|stall_timeout|deleted|expired).*"),
                    "TorBox kan deze opdracht niet verwerken. Controleer je account en de link.");
            boolean finished = Boolean.TRUE.equals(j.opt("download_finished"));
            ready = finished && Boolean.TRUE.equals(j.opt("download_present"))
                    && j.optJSONArray("files") != null;
            cached = Boolean.TRUE.equals(j.opt("cached"));
            active = Boolean.TRUE.equals(j.opt("active"));
            seeds = j.has("seeds") && !j.isNull("seeds") ? j.optInt("seeds", -1) : -1;
            peers = j.has("peers") && !j.isNull("peers") ? j.optInt("peers", -1) : -1;
            speed = Math.max(0L, j.optLong("download_speed", 0L));
            eta = Math.max(0L, j.optLong("eta", 0L));
            percent = (int) Math.max(0, Math.min(100, j.optDouble("progress", 0) * 100));
            label = ready                      ? "Beschikbaar"
                    : finished                 ? "Bestanden voorbereiden"
                    : status.contains("queue") ? "In de wachtrij"
                                               : "Voorbereiden";
            JSONArray a = j.optJSONArray("files");
            if (ready && a != null)
                for (int i = 0; i < a.length(); i++) try {
                        files.add(new Item(a.getJSONObject(i)));
                    } catch (Problem | JSONException ignored) {
                    }
        }
    }
    static final class Slots {
        final int used, total;
        Slots(int used, int total) {
            this.used = Math.max(0, used);
            this.total = Math.max(1, total);
        }
        int free() {
            return Math.max(0, total - used);
        }
        String label() {
            return free() + " / " + total + " vrij";
        }
    }
    private Object call(String path, String type, byte[] body) throws Exception {
        net.checkQuota();
        boolean device = path.startsWith("user/auth/device/");
        if (!device)
            require(key != null && key.matches("[A-Za-z0-9._~-]{12,512}"),
                    "Koppel je TorBox-account opnieuw.");
        boolean ticket = path.contains("/requestdl?");
        try (Reply r = net.transport.send(https(API + path + (ticket ? "&token=" + enc(key) : "")),
                     device || ticket ? null : key, type, body)) {
            require(r.status < 300 || r.status >= 400, "TorBox-omleiding geweigerd.");
            net.quota(r);
            require(r.status != 401 && r.status != 403,
                    "TorBox weigert toegang. Controleer je sleutel en abonnement.");
            require(r.status < 500, "TorBox is tijdelijk onbereikbaar.");
            String raw = new String(read(r.in, 12 * MB), "UTF-8");
            JSONObject j;
            try {
                j = new JSONObject(raw);
            } catch (JSONException e) {
                if (r.status >= 400)
                    throw new Problem("TorBox weigert deze aanvraag. Controleer link, bestand en account.");
                throw e;
            }
            String err = j.optString("error");
            if (device && err.equals("DEVICE_CODE_NOT_USED"))
                return null;
            if (!j.optBoolean("success") || r.status >= 400) {
                String msg = err.contains("HOST") || err.contains("LINK") || err.contains("URL")
                                || err.equals("UNSUPPORTED_SITE")
                        ? "TorBox ondersteunt deze link niet. Geen bestand opgehaald."
                        : err.contains("LIMIT")     ? "Limiet bereikt. Probeer het later opnieuw."
                        : err.contains("DUPLICATE") ? "Al toegevoegd. Kijk in Mijn TorBox."
                        : err.contains("DEVICE")
                        ? "Koppelcode verlopen of gebruikt. Start opnieuw."
                        : "TorBox weigert deze aanvraag. Controleer link, bestand en account.";
                throw new Problem(msg);
            }
            return j.get("data");
        }
    }
    static final class Plan {
        final int number, extraSlots;
        final long until;
        final String email;
        Plan(JSONObject data) {
            Object value = data.opt("plan");
            number = value instanceof Integer ? (int) value : -1;
            extraSlots = Math.max(0, data.optInt("additional_concurrent_slots", 0));
            String rawEmail = data.optString("email", "").trim();
            email = rawEmail.contains("@") ? rawEmail : "";
            long time = Boolean.TRUE.equals(data.opt("is_subscribed")) ? Long.MAX_VALUE : 0;
            if (!data.isNull("premium_expires_at")) {
                try {
                    time = java.time.OffsetDateTime.parse(data.getString("premium_expires_at"))
                                   .toInstant()
                                   .toEpochMilli();
                } catch (Exception malformed) {
                    time = 0;
                }
            }
            until = time;
        }
        boolean pro() {
            return number == 2 && until > System.currentTimeMillis();
        }
        boolean active() {
            return number == 0 || until > System.currentTimeMillis();
        }
        int totalSlots() {
            int base = number == 2 && pro() ? 10
                    : number == 3 && active() ? 5
                    : number == 1 && active() ? 3 : 1;
            return base + extraSlots;
        }
        String expiryText() {
            if (number == 0)
                return "Gratis account (geen vervaldatum)";
            if (until == Long.MAX_VALUE)
                return "Actief abonnement";
            if (until <= 0)
                return "Niet actief / verlopen";
            java.text.DateFormat df = java.text.DateFormat.getDateInstance(
                    java.text.DateFormat.MEDIUM, java.util.Locale.forLanguageTag("nl-NL"));
            return (until > System.currentTimeMillis() ? "Geldig t/m " : "Verlopen op ")
                    + df.format(new java.util.Date(until));
        }
        String name() {
            switch (number) {
                case 0:
                    return "Gratis";
                case 1:
                    return "Essential";
                case 2:
                    return pro() ? "Pro" : "Pro niet actief";
                case 3:
                    return "Standard";
                default:
                    return "Plan onbekend";
            }
        }
    }
    private JSONObject callObject(String path, String type, byte[] body) throws Exception {
        Object data = call(path, type, body);
        require(data instanceof JSONObject, "Onverwacht antwoord van TorBox.");
        return (JSONObject) data;
    }
    private JSONArray callArray(String path, String type, byte[] body) throws Exception {
        Object data = call(path, type, body);
        if (data == null || data == JSONObject.NULL)
            return new JSONArray();
        require(data instanceof JSONArray, "Onverwacht antwoord van TorBox.");
        return (JSONArray) data;
    }
    private String callString(String path, String type, byte[] body) throws Exception {
        Object data = call(path, type, body);
        require(data instanceof String, "Onverwacht antwoord van TorBox.");
        return (String) data;
    }
    Plan verify() throws Exception {
        Object data = call("user/me?settings=false&download_stats=false&referral=false", null, null);
        require(data instanceof JSONObject, "Geen geldig account.");
        return new Plan((JSONObject) data);
    }
    JSONObject start() throws Exception {
        return callObject("user/auth/device/start?app=DuoShop", null, null);
    }
    String redeem(String code) throws Exception {
        Object d = call("user/auth/device/token", "application/json",
                utf(new JSONObject().put("device_code", code).toString()));
        if (d == null || d == JSONObject.NULL)
            return null;
        require(d instanceof JSONObject, "Onverwacht antwoord van TorBox.");
        return ((JSONObject) d).getString("access_token");
    }
    static boolean magnet(String link) throws Exception {
        if (link.startsWith("magnet:?")) {
            require(link.length() <= 8192 && !link.matches("(?s).*[\\p{Cntrl} ].*")
                            && link.matches("(?i)magnet:\\?(?:[^#]*&)?xt=urn:btih:(?:[0-9a-f]{40}|[a-z2-7]{"
                                    + "32})(?:&[^#]*)?"),
                    "Gebruik een magnet met een geldige btih-hash.");
            return true;
        }
        java.net.URI u = https(link);
        if (release(u))
            return false;
        String p = u.getPath().toLowerCase(Locale.ROOT);
        String hostLow = u.getHost().toLowerCase(Locale.ROOT);
        require(!hostLow.equals("github.com") && Files.supported(p) && !p.contains("..")
                        && !p.contains("\\") && !hostLow.endsWith("torbox.app") && !isCdn(hostLow),
                "Gebruik een directe HTTPS-bestandslink. Geen webpagina, omleiding of .torrent-URL.");
        return false;
    }
    Ref submit(String link, byte[] torrent) throws Exception {
        net.checkQuota();
        boolean web = torrent == null && !magnet(link);
        JSONObject d;
        if (web) {
            String host = https(link).getHost();
            require(!DirectDownloader.isAllowedDirectHost(host),
                    "Directe ROM-links worden rechtstreeks gedownload, niet via TorBox.");
            // TorBox's GitHub hoster accepts individual public release assets.
            // Never contact the file URL here, including when TorBox refuses it.
            d = callObject(
                    "webdl/createwebdownload", "application/x-www-form-urlencoded", utf("link=" + enc(link)));
        } else {
            String b = "Deck" + UUID.randomUUID();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(utf("--" + b + "\r\nContent-Disposition: form-data; name="));
            if (torrent == null)
                o.write(utf("\"magnet\"\r\n\r\n" + link));
            else {
                require(torrent.length > 8 && torrent.length <= 4 * MB && torrent[0] == 'd'
                                && torrent[torrent.length - 1] == 'e',
                        "Geen geldig .torrent-bestand.");
                o.write(utf("\"file\"; filename=\"game.torrent\"\r\nContent-Type: "
                        + "application/x-bittorrent\r\n\r\n"));
                o.write(torrent);
            }
            o.write(utf("\r\n--" + b + "--\r\n"));
            d = callObject(
                    "torrents/createtorrent", "multipart/form-data; boundary=" + b, o.toByteArray());
        }
        long id = web ? d.optLong("webdownload_id", d.optLong("web_id", -1)) : d.optLong("torrent_id", -1);
        require(id > 0, "Geen taaknummer ontvangen. Controleer Mijn TorBox.");
        return new Ref(web, id);
    }
    /** The torrent of this magnet in the user's own list, when TorBox refuses it as added before; null if unknown. */
    Ref existing(String magnet) throws Exception {
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("(?i)[?&]xt=urn:btih:([0-9a-f]{40}|[a-z2-7]{32})(?:&|$)").matcher(magnet);
        if (!magnet.startsWith("magnet:?") || !m.find())
            return null;
        String hash = BlueRoms.hexHash(m.group(1));
        for (int offset = 0; offset < 500; offset += 100) {
            // not the cached list: the torrent may have been added a moment ago
            JSONArray list = callArray(
                    "torrents/mylist?files=false&limit=100&bypass_cache=true&offset=" + offset, null, null);
            for (int i = 0; i < list.length(); i++) {
                JSONObject row = list.optJSONObject(i);
                if (row != null && hash.equalsIgnoreCase(row.optString("hash", "")) && row.optLong("id", -1) > 0)
                    return new Ref(false, row.getLong("id"));
            }
            if (list.length() < 100)
                break;
        }
        return null;
    }
    Ref news(byte[] nzb, boolean preserve) throws Exception {
        Indexer.checkNzb(nzb);
        require(verify().pro(), "Nieuwsgroepen vereisen een actief Pro-abonnement.");
        String b = "Deck" + UUID.randomUUID();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(utf("--" + b + "\r\nContent-Disposition: form-data; name=\"post_processing\"\r\n\r\n"
                + (preserve ? "1" : "-1") + "\r\n--" + b
                + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"game.nzb\"\r\n"
                + "Content-Type: application/x-nzb\r\n\r\n"));
        o.write(nzb);
        o.write(utf("\r\n--" + b + "--\r\n"));
        JSONObject d = callObject(
                "usenet/createusenetdownload", "multipart/form-data; boundary=" + b, o.toByteArray());
        long id = d.optLong("usenetdownload_id", d.optLong("usenet_id", -1));
        require(id > 0, "Geen taaknummer ontvangen. Controleer je downloads.");
        return new Ref(false, true, id);
    }
    Boolean cached(String magnet) throws Exception {
        if (!magnet(magnet))
            return null;
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("(?i)[?&]xt=urn:btih:([0-9a-f]{40}|[a-z2-7]{32})(?:&|$)").matcher(magnet);
        if (!m.find())
            return null;
        String hash = BlueRoms.hexHash(m.group(1));
        Object result = call("torrents/checkcached?format=list&list_files=false&hash=" + hash, null, null);
        if (!(result instanceof JSONArray))
            return null;
        JSONArray list = (JSONArray) result;
        for (int i = 0; i < list.length(); i++) {
            JSONObject row = list.optJSONObject(i);
            if (row != null && hash.equalsIgnoreCase(row.optString("hash", "")))
                return true;
        }
        return false;
    }
    JSONArray library(boolean web, int offset) throws Exception {
        return callArray(
                (web ? "webdl" : "torrents") + "/mylist?files=true&limit=100&offset=" + offset, null, null);
    }
    /** Counts currently active TorBox download/seeding slots against the account's plan + add-on slot cap. */
    Slots slots(Plan plan) throws Exception {
        Plan info = plan != null ? plan : verify();
        int used = 0;
        List<String> kinds = new ArrayList<>();
        kinds.add("torrents");
        kinds.add("webdl");
        if (info.pro())
            kinds.add("usenet");
        for (String kind : kinds) {
            Object raw = call(kind + "/mylist?files=false&limit=100&offset=0&bypass_cache=true", null, null);
            if (raw instanceof JSONArray) {
                JSONArray arr = (JSONArray) raw;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item != null && Boolean.TRUE.equals(item.opt("active")))
                        used++;
                }
            }
        }
        return new Slots(used, info.totalSlots());
    }
    JSONArray newsLibrary(int offset) throws Exception {
        return callArray("usenet/mylist?files=true&limit=100&offset=" + offset, null, null);
    }
    State state(Ref ref) throws Exception {
        require(ref.id > 0, "Onjuist taaknummer.");
        JSONObject j = callObject(
                ref.path() + "myitem?id=" + ref.id + "&files=true&bypass_cache=true", null, null);
        require(j.getLong("id") == ref.id, "Onjuist taaknummer.");
        return new State(j);
    }
    JSONArray matches(String name) throws Exception {
        return callArray("downloads/search?query=" + enc(name) + "&files=true&limit=50", null, null);
    }
    JSONArray itemForDav(Ref ref) throws Exception {
        require(ref.id > 0, "Onjuist taaknummer.");
        JSONObject j = callObject(
                ref.path() + "myitem?id=" + ref.id + "&files=true&bypass_cache=true", null, null);
        require(j.getLong("id") == ref.id, "Onjuist taaknummer.");
        if (!j.has("download_type") || j.isNull("download_type"))
            j.put("download_type", ref.kind());
        return new JSONArray().put(j);
    }
    Reply open(Ref ref, Item choice) throws Exception {
        String path = ref.path() + "requestdl?"
                + (ref.usenet             ? "usenet_id"
                                : ref.web ? "web_id"
                                          : "torrent_id")
                + "=" + ref.id + "&file_id=" + choice.id + "&zip_link=false&redirect=false";
        require(ref.id > 0 && choice.id >= 0, "Onbekend bestand.");
        String url = callString(path, null, null);
        // The API can return the full account key in its initial CDN ticket.
        // Discard such a ticket. Never send or edit it, including on redirects.
        if (WebDav.privateTicket(url, key)) {
            JSONArray candidates;
            if (choice.name.length() <= 64) {
                try {
                    candidates = matches(choice.name);
                } catch (Problem searchFailed) {
                    candidates = itemForDav(ref);
                }
                if (candidates.length() >= 50)
                    candidates = itemForDav(ref);
            } else {
                candidates = itemForDav(ref);
            }
            return WebDav.open(net, key, ref, choice, candidates);
        }
        return net.download(new Ticket(url), key);
    }
}
