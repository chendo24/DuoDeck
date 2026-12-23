package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.util.JsonReader;
import java.io.*;
import java.util.*;
import org.json.*;

/** One read-only discovery request. Pull only display and routing fields, never indexer configuration. */
final class Prowlarr {
    static String base(String raw) throws Exception {
        String root = raw.trim().replaceFirst("/+$", "").replaceFirst("/api/v1(?:/indexer)?$", "");
        metadata(root + "/api", true);
        return root;
    }
    static List<Source> discover(Net net, String input, String secret) throws Exception {
        String root = base(input);
        require(secret != null && secret.matches("[a-zA-Z0-9._~-]{8,256}"),
                "Controleer je Prowlarr-sleutel.");
        List<Source> list = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        try (Reply reply = net.transport.send(https(root + "/api/v1/indexer"), secret, null, null)) {
            require(reply.status == 200 && reply.type.equals("application/json") && reply.location == null,
                    "Prowlarr niet bereikbaar. Controleer adres en sleutel. Gebruik HTTPS zonder omleiding.");
            byte[] data = read(reply.in, 4 * MB);
            try (JsonReader r =
                            new JsonReader(new InputStreamReader(new ByteArrayInputStream(data), "UTF-8"))) {
                r.beginArray();
                while (r.hasNext() && list.size() < 128) {
                    int id = 0;
                    boolean enabled = false, searchable = true;
                    String name = "", protocol = "";
                    r.beginObject();
                    while (r.hasNext()) {
                        switch (r.nextName()) {
                            case "id":
                                id = r.nextInt();
                                break;
                            case "enable":
                                enabled = r.nextBoolean();
                                break;
                            case "supportsSearch":
                                searchable = r.nextBoolean();
                                break;
                            case "name":
                                name = r.nextString();
                                break;
                            case "protocol":
                                protocol = r.nextString();
                                break;
                            default:
                                r.skipValue();
                        }
                    }
                    r.endObject();
                    if (id <= 0 || !enabled || !searchable || !ids.add(id)
                            || (!"torrent".equals(protocol) && !"usenet".equals(protocol)))
                        continue;
                    if (name.isEmpty() || name.contains(secret) || name.contains("://") || name.contains("="))
                        name = "Prowlarr " + id;
                    Source src = new Source(new JSONObject()
                                    .put("name", clean(name, 38))
                                    .put("url", root + "/" + id + "/api")
                                    .put("type", protocol.equals("torrent") ? "torznab" : "newznab"));
                    list.add(src);
                }
            } finally {
                Arrays.fill(data, (byte) 0);
            }
        }
        require(!list.isEmpty(), "Geen ingeschakelde zoekindexers gevonden.");
        return list;
    }
    static void link(Main m) {
        m.input("Prowlarr", "", "https://zoek.example of https://zoek.example/prowlarr", false, raw -> {
            String root = base(raw);
            m.input("Sleutel voor " + https(root).getHost(), "", "Persoonlijke Prowlarr API-sleutel", true,
                    key -> {
                        require(!key.equals(m.vault.get(Vault.ACCOUNT)),
                                "Gebruik de eigen Prowlarr-sleutel.");
                        m.toast("Indexers controleren…");
                        m.doWork(() -> discover(m.net, root, key), hits -> preview(m, hits, key));
                    });
        });
    }
    static void preview(Main m, List<Source> found, String key) {
        List<Source> add = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int existing = 0, hidden = 0;
        for (Source s : m.missing(found)) {
            if (s.type.equals("newznab") && !m.links.pro()) {
                hidden++;
                continue;
            }
            if (m.vault.has(s.id))
                continue;
            add.add(s);
            text.append("\n").append(s.name).append(
                    s.type.equals("newznab") ? "   ·   Nieuwsgroepen" : "   ·   Torrent");
        }
        existing = found.size() - hidden - add.size();
        String info = add.size() + " nieuw   ·   " + existing + " al bekend"
                + (hidden > 0 ? "\n" + hidden + " overgeslagen   ·   Pro nodig" : "");
        if (add.isEmpty()) {
            m.confirm("Prowlarr", info, "Sluiten", () -> {});
            return;
        }
        if (add.size() + m.sources.size() > 24) {
            m.confirm("Prowlarr",
                    info + "\n\nEr is ruimte voor " + (24 - m.sources.size())
                            + " zoekbronnen. Kies een losse indexer via de URL tot en met /api.",
                    "Sluiten", () -> {});
            return;
        }
        m.confirm("Indexers toevoegen?",
                info + "\n" + text
                        + ("\n\nJe sleutel blijft bij je Prowlarr-server. Bij een zoekopdracht ontvangt deze "
                                + "je speltitel.")
                        + " Controleer dat je deze bronnen mag gebruiken.",
                "Toevoegen", () -> {
                    List<String> stored = new ArrayList<>();
                    try {
                        require(m.missing(add).size() == add.size() && add.size() + m.sources.size() <= 24,
                                "Controleer je bronnen opnieuw.");
                        for (Source s : add) {
                            require(!m.vault.has(s.id) && (!s.type.equals("newznab") || m.links.pro()),
                                    "Controleer je abonnement en bestaande bronnen opnieuw.");
                            m.vault.put(s.id, key);
                            stored.add(s.id);
                        }
                    } catch (Exception problem) {
                        for (String id : stored) m.vault.remove(id);
                        m.toast(message(problem));
                        return;
                    }
                    m.sources.addAll(add);
                    m.saveSources();
                    m.reload(false);
                    m.links.menu();
                });
    }
}
