package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;

/** Personal, non-commercial selection. No arbitrary Archive.org identifier, file, query or login. */
final class Makers {
    static final String NAME = "Mojon Twins";
    static final String LINK = "https://archive.org/download/";
    static final String INFO = "https://archive.org/metadata/";
    static final String ART = "https://archive.org/services/img/";
    static final Map<String, Makers> reviewed = new LinkedHashMap<>();
    final String id, file, sha1, code;
    final long bytes;
    Makers(String[] fields) {
        id = fields[0];
        file = fields[1];
        bytes = Long.parseLong(fields[2]);
        sha1 = fields[3];
        code = id.split("-")[0];
        if (!id.matches("(?:NES|C64|CPC|MD|ZX)-[a-zA-Z0-9-]+") || !file.matches("[A-Za-z0-9_.()-]+")
                || file.contains("..") || !sha1.matches("[0-9a-f]{40}") || !Systems.fits(code, file))
            throw new IllegalStateException();
    }
    static synchronized void init(Context c) {
        if (!reviewed.isEmpty())
            return;
        try (BufferedReader r =
                        new BufferedReader(new InputStreamReader(c.getAssets().open("mojon.txt"), "UTF-8"))) {
            for (String line; (line = r.readLine()) != null;) {
                Makers item = new Makers(line.split("\\|"));
                reviewed.put(item.id, item);
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
    static Source source() throws Exception {
        return new Source(new JSONObject().put("name", NAME).put("type", "mojon"));
    }
    static JSONObject data(Net net, String url) throws Exception {
        try (Reply reply = net.transport.send(https(url), null, null, null)) {
            require(reply.status == 200 && reply.location == null && reply.type.equals("application/json"),
                    "Archiefgegevens niet bereikbaar.");
            return new JSONObject(new String(read(reply.in, MB), "UTF-8"));
        }
    }
    static boolean released(JSONObject m) {
        return NAME.equals(m.optString("creator"))
                && m.optString("licenseurl")
                           .matches("https?://creativecommons[.]org/licenses/by-nc-sa/3[.]0/")
                && !m.optBoolean("access-restricted-item") && !m.optBoolean("is_dark");
    }
    static List<Game> fetch(Net net) throws Exception {
        String query =
                "collection:spahomebrew AND mediatype:software AND creator:\"Mojon Twins\" AND licenseurl:*";
        JSONObject response = data(net,
                "https://archive.org/advancedsearch.php?q=" + enc(query)
                        + "&fl%5B%5D=identifier%2Ccreator%2Ctitle%2Clicenseurl&rows=150&output=json");
        JSONArray records = response.getJSONObject("response").getJSONArray("docs");
        List<Game> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (int i = 0; i < Math.min(records.length(), 150); i++) {
            JSONObject record = records.optJSONObject(i);
            if (record == null || !released(record))
                continue;
            Makers maker = reviewed.get(record.optString("identifier"));
            if (maker == null || !used.add(maker.id))
                continue;
            String name = clean(record.optString("title"), 100).replaceFirst(" \\[[^]]+\\]$", "");
            if (name.isEmpty() || name.contains("://"))
                continue;
            Game g = new Game(name, maker.code, NAME);
            g.file = maker.file;
            g.bytes = maker.bytes;
            if (!g.file.endsWith(".zip"))
                g.sha1 = maker.sha1;
            g.licence = "CC BY-NC-SA 3.0";
            g.author = "Mojon Twins";
            g.archive = maker;
            g.picture = ART + maker.id;
            g.candidate(LINK + maker.id + "/" + enc(g.file));
            if (g.available())
                out.add(g);
        }
        out.sort(Comparator.comparing(g -> g.title, String.CASE_INSENSITIVE_ORDER));
        require(!out.isEmpty(), "Geen gecontroleerde makersuitgaven gevonden.");
        return out;
    }
    void verify(Net net) throws Exception {
        JSONObject full = data(net, INFO + id), item = full.getJSONObject("metadata");
        String error = "De uitgave is gewijzigd of niet meer vrij beschikbaar. Geen download gestart.";
        require(released(item) && id.equals(item.optString("identifier")) && !full.optBoolean("is_dark")
                        && "software".equals(item.optString("mediatype")),
                error);
        JSONArray files = full.getJSONArray("files");
        int exact = 0;
        for (int i = 0; i < files.length(); i++) {
            JSONObject f = files.getJSONObject(i);
            if (!file.equals(f.optString("name")))
                continue;
            require("original".equals(f.optString("source")) && !f.optBoolean("private")
                            && bytes == f.optLong("size") && sha1.equalsIgnoreCase(f.optString("sha1")),
                    error);
            exact++;
        }
        require(exact == 1, error);
    }
}
