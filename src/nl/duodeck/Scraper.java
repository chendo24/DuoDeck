package nl.duodeck;
import static nl.duodeck.Net.*;
import static nl.duodeck.Catalog.*;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import java.io.*;
import java.util.*;
import org.json.*;

/**
 * ScreenScraper v2 is opt-in. The API's media URLs can include secrets.
 * Build every request from IDs, never follow those URLs or persist a raw reply.
 */
final class Scraper {
    static final String[] fields = {"devid", "devpassword", "ssid", "sspassword"};
    static final String[] labels = {
            "Ontwikkelaars-ID", "Ontwikkelaarswachtwoord", "Gebruikersnaam", "Wachtwoord"};
    static String key(int i) {
        return fields[i] + "@api.screenscraper.fr";
    }
    static final class Match {
        int id;
        String title = "", text = "", media = "", year = "";
        boolean verified;
        String summary() {
            return title + (year.isEmpty() ? "" : "   ·   " + year) + "\n"
                    + (verified ? "Bestand gecontroleerd" : "Zelf controleren") + "   ·   #" + id;
        }
    }
    static SharedPreferences matches;
    static final Map<String, Match> cache = new HashMap<>();
    static void init(Main m) {
        matches = m.getSharedPreferences("metadata", 0);
        cache.clear();
        attempted.clear();
    }
    static Match info(Game g) {
        String id = Media.id(g);
        Match x = cache.get(id);
        if (x == null) {
            x = new Match();
            try {
                JSONObject o = new JSONObject(matches.getString(id, "{}"));
                x.title = o.optString("title");
                x.text = o.optString("text");
                x.year = o.optString("year");
                x.verified = o.optBoolean("verified");
                x.id = o.optInt("id");
            } catch (Exception ignored) {
            }
            cache.put(id, x);
        }
        return x;
    }
    static void save(Main m, Game g, Match match) throws Exception {
        String id = Media.id(g);
        SharedPreferences.Editor ed = matches.edit();
        if (match == null)
            ed.remove(id).putBoolean("manual." + id, true);
        else
            ed.remove("manual." + id)
                    .putString(id,
                            new JSONObject()
                                    .put("id", match.id)
                                    .put("title", match.title)
                                    .put("text", match.text)
                                    .put("verified", match.verified)
                                    .put("year", match.year)
                                    .toString());
        require(ed.commit(), "Koppeling niet bewaard.");
        cache.remove(id);
        Media.load(m, g);
        Media.redraw(m);
    }
    static int system(Game g) throws Exception {
        Systems s = Systems.entries.get(g.system);
        require(s != null && s.scraper > 0, "Geen gecontroleerd ScreenScraper-nummer voor dit systeem.");
        return s.scraper;
    }
    static boolean hasHash(Game g) {
        return g.bytes > 0 && !g.file.isEmpty()
                && (!g.crc32.isEmpty() || !g.sha1.isEmpty() || !g.md5.isEmpty());
    }
    static boolean check(Game g, JSONArray roms) {
        for (int i = 0; roms != null && i < roms.length(); i++) {
            JSONObject r = roms.optJSONObject(i);
            if (r != null && g.file.equalsIgnoreCase(r.optString("romfilename"))
                    && g.bytes == r.optLong("romsize")
                    && (g.crc32.isEmpty() || g.crc32.equalsIgnoreCase(r.optString("romcrc")))
                    && (g.md5.isEmpty() || g.md5.equalsIgnoreCase(r.optString("rommd5")))
                    && (g.sha1.isEmpty() || g.sha1.equalsIgnoreCase(r.optString("romsha1"))))
                return true;
        }
        return false;
    }
    static String localized(JSONArray a, String key, String prefs, int limit) {
        if (a == null)
            return "";
        for (String locale : prefs.split(" "))
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x != null && (locale.equals("*") || locale.equalsIgnoreCase(x.optString(key)))) {
                    String value = clean(x.optString("text", ""), limit);
                    if (!value.isEmpty() && !value.contains("://") && !value.contains("sspassword="))
                        return value;
                }
            }
        return "";
    }
    static List<Match> parse(JSONObject response, Game g, boolean verify) throws Exception {
        int sys = system(g);
        List<Match> result = new ArrayList<>();
        JSONArray games =
                verify ? new JSONArray().put(response.optJSONObject("jeu")) : response.optJSONArray("jeux");
        for (int i = 0; games != null && i < Math.min(games.length(), 30); i++) {
            JSONObject o = games.optJSONObject(i);
            if (o == null || o.optJSONObject("systeme") == null
                    || o.optJSONObject("systeme").optInt("id") != sys)
                continue;
            Match x = new Match();
            x.id = o.optInt("id");
            x.title = localized(o.optJSONArray("noms"), "region", "nl eu wor us *", 110);
            if (x.id <= 0 || x.title.isEmpty()
                    || verify && (!hasHash(g) || !check(g, o.optJSONArray("roms"))))
                continue;
            x.verified = verify;
            x.text = localized(o.optJSONArray("synopsis"), "langue", "nl en fr de", 460);
            x.year = localized(o.optJSONArray("dates"), "region", "eu wor us *", 4);
            if (!x.year.matches("[0-9]{4}"))
                x.year = "";
            JSONArray pics = o.optJSONArray("medias");
            if (pics != null) {
            outer:
                for (String kind : new String[] {"box-2D", "ss", "sstitle", "box-3D"})
                    for (String region : new String[] {"nl", "eu", "wor", "us", "jp", ""})
                        for (int j = 0; j < pics.length(); j++) {
                            JSONObject p = pics.optJSONObject(j);
                            if (p != null && kind.equals(p.optString("type"))
                                    && region.equals(p.optString("region", ""))) {
                                x.media = kind + (region.isEmpty() ? "" : "(" + region + ")");
                                break outer;
                            }
                        }
            }
            result.add(x);
        }
        return result;
    }
    static long next;
    static synchronized Object call(Main m, String op, String params) throws Exception {
        require(op.matches("ssuserInfos|jeuInfos|jeuRecherche|mediaJeu"), "Onbekende zoekactie.");
        require(m.prefs.getLong("ssUntil", 0) <= System.currentTimeMillis(),
                "ScreenScraper-limiet bereikt. Probeer later.");
        String url = "https://api.screenscraper.fr/api2/" + op + ".php?softname=DuoDeck";
        for (int i = 0; i < 4; i++) {
            String secret = m.vault.get(key(i));
            require(secret != null && !secret.equals(m.vault.get(Vault.ACCOUNT)),
                    "Controleer je eigen ScreenScraper-gegevens.");
            url += "&" + fields[i] + "=" + enc(secret);
        }
        boolean picture = op.equals("mediaJeu");
        if (!picture)
            url += "&output=json";
        long now = System.currentTimeMillis();
        require(next - now <= 2200, "Wacht even voor de volgende aanvraag.");
        if (next > now)
            Thread.sleep(next - now);
        next = System.currentTimeMillis() + 1100;
        try (Reply r = m.net.transport.send(https(url + params), null, null, null)) {
            if (r.status == 429 || r.status == 430 || r.status == 431)
                m.prefs.edit().putLong("ssUntil", System.currentTimeMillis() + 60000).apply();
            require(r.status == 200, "ScreenScraper niet beschikbaar. Controleer toegang en quota.");
            if (picture)
                return Media.decode(r);
            JSONObject response =
                    new JSONObject(new String(read(r.in, 4 * MB), "UTF-8")).getJSONObject("response");
            JSONObject user = response.optJSONObject("ssuser");
            require(!response.has("erreur") && user != null
                            && (user.optInt("numid") > 0
                                    || m.vault.get(key(2)).equalsIgnoreCase(user.optString("id"))),
                    "Geen geldige ScreenScraper-toegang.");
            int limit = user.optInt("maxrequestsperday"), bad = user.optInt("maxrequestskoperday");
            if (limit > 0 && user.optInt("requeststoday") >= limit
                    || bad > 0 && user.optInt("requestskotoday") >= bad)
                m.prefs.edit().putLong("ssUntil", System.currentTimeMillis() + 3600000).apply();
            int per = user.optInt("maxrequestspermin", user.optInt("maxrequestsperdmin"));
            if (per > 0)
                next = Math.max(next, System.currentTimeMillis() + 60000 / per);
            return response;
        }
    }
    static List<Match> search(Main m, Game g, boolean hash, String term) throws Exception {
        String params = "&systemeid=" + system(g);
        if (hash) {
            require(hasHash(g), "Geen bestand met controlegetal.");
            params += "&romnom=" + enc(g.file) + "&romtype=rom&romtaille=" + g.bytes;
            if (!g.crc32.isEmpty())
                params += "&crc=" + enc(g.crc32);
            if (!g.md5.isEmpty())
                params += "&md5=" + enc(g.md5);
            if (!g.sha1.isEmpty())
                params += "&sha1=" + enc(g.sha1);
        } else
            params += "&recherche=" + enc(term);
        return parse((JSONObject) call(m, hash ? "jeuInfos" : "jeuRecherche", params), g, hash);
    }
    static final Map<String, Long> attempted = new HashMap<>();
    static Match exact(List<Match> matches, Game g) {
        Match found = null;
        for (Match hit : matches) {
            if (hasHash(g) ? !hit.verified : !hit.title.trim().equalsIgnoreCase(g.title.trim()))
                continue;
            if (found != null && found.id != hit.id)
                return null;
            found = hit;
        }
        return found;
    }
    static boolean picture(Main m, Game g, Match x) {
        if (x.media.isEmpty())
            return false;
        try {
            Bitmap b = (Bitmap) call(
                    m, "mediaJeu", "&systemeid=" + system(g) + "&jeuid=" + x.id + "&media=" + enc(x.media));
            String k = Media.id(g) + "_" + x.id;
            Media.store(m, k, b);
            Media.images.put(k, b);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
    static void auto(Main m, Game g) {
        String id = Media.id(g);
        if (!m.prefs.getBoolean("ssAuto", true) || !m.vault.has(key(3)) || info(g).id > 0
                || matches.getBoolean("manual." + id, false)
                || attempted.getOrDefault(id, 0L) > System.currentTimeMillis()
                || !Systems.entries.containsKey(g.system) || Systems.entries.get(g.system).scraper == 0)
            return;
        attempted.put(id, System.currentTimeMillis() + 300000);
        m.async(() -> {
            try {
                Match hit = exact(search(m, g, hasHash(g), g.title), g);
                if (hit == null || m != Main.live || !m.prefs.getBoolean("ssAuto", true))
                    return;
                picture(m, g, hit);
                m.ui.post(() -> {
                    if (m != Main.live || info(g).id > 0 || !m.vault.has(key(3))
                            || !m.prefs.getBoolean("ssAuto", true)
                            || matches.getBoolean("manual." + id, false))
                        return;
                    try {
                        save(m, g, hit);
                        if (m.currentGame == g && m.current != null) {
                            android.view.View v =
                                    m.current.getWindow().getDecorView().findViewWithTag("summary");
                            if (v instanceof android.widget.TextView && !hit.text.isEmpty()) {
                                ((android.widget.TextView) v).setText(hit.text);
                                v.setVisibility(android.view.View.VISIBLE);
                            }
                        }
                    } catch (Exception ignored) {
                    }
                });
            } catch (Exception unavailable) {
                // A failed optional lookup never blocks or changes the chosen file.
            }
        });
    }
    static void settings(Main m) {
        boolean ready = m.vault.has(key(3));
        List<String> rows = new ArrayList<>();
        rows.add("Eigen toegang instellen\nOntwikkelaars-ID en persoonlijk account");
        if (ready) {
            rows.add("Verbinding testen\nControleer je daglimiet");
            rows.add("Automatisch ophalen   ·   " + (m.prefs.getBoolean("ssAuto", true) ? "Aan" : "Uit")
                    + "\nZoek bij openen één exacte overeenkomst. Je kunt later zelf kiezen.");
            rows.add("Inloggegevens verwijderen");
        }
        rows.add("Hoe werkt koppelen?");
        m.page("ScreenScraper", rows, Collections.emptySet(), i -> {
            if (i == 0)
                m.confirm("Toegang nodig",
                        "Gebruik alleen eigen, toegestane gegevens. Vraag ontwikkelaarstoegang via het "
                                + "ScreenScraper-forum. Voor een privé-app is toestemming nodig. De vier "
                                + "velden "
                                + "worden lokaal versleuteld. Bij het openen van een spel zoekt DuoDeck op "
                                + "titel of controlegetal. Je kunt dit uitschakelen.",
                        "Invoeren", () -> credentials(m, new String[4], 0));
            else if (i == rows.size() - 1)
                m.confirm("Koppelen",
                        "Bij het openen van een spel zoekt DuoDeck met het systeem en een controlegetal of "
                                + "exacte titel. Meerdere treffers blijven ongekoppeld. Via Spelinformatie → "
                                + "Spel koppelen "
                                + "kun je zelf kiezen. Schakel Automatisch ophalen uit voor handmatige "
                                + "controle.",
                        "Sluiten", () -> {});
            else if (i == 1)
                m.doWork(() -> (JSONObject) call(m, "ssuserInfos", ""), r -> {
                    JSONObject user = r.getJSONObject("ssuser");
                    m.confirm("Verbonden",
                            "Aanvragen vandaag   " + user.optInt("requeststoday") + " / "
                                    + user.optString("maxrequestsperday", "onbekend"),
                            "Sluiten", () -> {});
                });
            else if (i == 2) {
                m.prefs.edit().putBoolean("ssAuto", !m.prefs.getBoolean("ssAuto", true)).apply();
                settings(m);
            } else
                m.confirm("Toegang wissen?", "Opgeslagen koppelingen blijven staan.", "Wissen", () -> {
                    for (int n = 0; n < 4; n++) m.vault.remove(key(n));
                });
        }, () -> settings(m));
    }
    static void credentials(Main m, String[] fields, int i) {
        m.input("ScreenScraper   ·   " + (i + 1) + " / 4", "", labels[i], true, v -> {
            require(v.matches("[!-~]{1,512}") && !v.equals(m.vault.get(Vault.ACCOUNT)),
                    "Controleer je invoer.");
            fields[i] = v;
            if (i < 3)
                credentials(m, fields, i + 1);
            else {
                m.vault.remove(key(3));
                for (int n = 0; n < 4; n++) m.vault.put(key(n), fields[n]);
                Arrays.fill(fields, null);
                settings(m);
            }
        });
    }
    static void pick(Main m, Game g) {
        Match current = info(g);
        List<String> opts = new ArrayList<>();
        opts.add("Zoek op naam\n" + g.title + "   ·   " + g.system);
        if (hasHash(g))
            opts.add("Zoek op bestand\n" + g.file + Main.size(g.bytes));
        if (current.id > 0)
            opts.add("Koppeling wissen\n" + current.title);
        opts.add("ScreenScraper instellen");
        m.menu("Spel koppelen", opts, i -> {
            if (i == opts.size() - 1) {
                settings(m);
                return;
            }
            if (current.id > 0 && i == opts.size() - 2) {
                m.confirm("Koppeling wissen?", current.title, "Wissen", () -> {
                    try {
                        String k = Media.key(g);
                        save(m, g, null);
                        Media.images.remove(k);
                        Media.file(m, k).delete();
                    } catch (Exception e) {
                        m.toast(message(e));
                    }
                });
                return;
            }
            if (!m.vault.has(key(3))) {
                settings(m);
                return;
            }
            if (i == 0)
                m.input("Zoek bij ScreenScraper", g.title, g.system, false, v -> {
                    if (!v.isEmpty())
                        results(m, g, false, v);
                });
            else
                results(m, g, true, "");
        });
    }
    static void results(Main m, Game g, boolean hash, String term) {
        m.toast("ScreenScraper raadplegen…");
        m.doWork(() -> search(m, g, hash, term), list -> {
            if (list.isEmpty()) {
                m.toast("Geen passende match voor " + g.system + ".");
                return;
            }
            List<String> rows = new ArrayList<>();
            for (Match item : list) rows.add(item.summary());
            m.menu("ScreenScraper   ·   " + g.system, rows, i -> {
                Match x = list.get(i);
                m.confirm("Klopt dit spel?",
                        g.title + "   ·   " + g.system + "\n" + g.file + "\n\n" + x.summary() + "\n" + x.text,
                        "Koppelen", () -> {
                            m.doWork(() -> picture(m, g, x), image -> {
                                save(m, g, x);
                                m.toast(image ? "Spel en beeld gekoppeld"
                                              : "Tekst gekoppeld · geen spelbeeld");
                            });
                        });
            });
        });
    }
}
