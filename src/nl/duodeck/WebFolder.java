package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;
import java.net.URI;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;

/** One level of a public, explicitly selected HTML directory. Never parse by opening file links. */
final class WebFolder {
    static final String NES =
            "https://buildbot.libretro.com/assets/cores/Nintendo%20-%20Nintendo%20Entertainment%20System/";
    static final Pattern
            ANCHOR = Pattern.compile("(?is)<a\\s+([^<>]{1,2048})>"),
            HREF = Pattern.compile("(?is)(?:^|\\s)href\\s*=\\s*([\"'])([^\"'<>]{1,1400})\\1"),
            TAG = Pattern.compile(
                    "(?i)\\((Europe|Japan|USA|World|[Vv][0-9.]+|Demo|Prototype|Preview|Homebrew)\\)");
    static URI folder(String value) throws Exception {
        URI u = https(value);
        String host = u.getHost().toLowerCase(Locale.ROOT);
        String path = u.getPath();
        require(!host.equals("torbox.app") && !host.endsWith(".torbox.app") && !isCdn(host)
                        && u.getRawQuery() == null && path.startsWith("/") && path.endsWith("/")
                        && path.length() < 450 && !path.contains("..") && !path.contains("//")
                        && !path.matches("(?s).*[?#%\\\\\\p{Cntrl}].*")
                        && !u.getRawPath().matches("(?i).*%2f.*")
                        && (path.length() == 1 || !Files.supported(path.substring(0, path.length() - 1))),
                "Gebruik een openbare HTTPS-webmap die eindigt op / zonder sleutel of parameters.");
        return u;
    }
    static Source source(String path, String code) throws Exception {
        String host = folder(path).getHost();
        return new Source(new JSONObject()
                        .put("type", "folder")
                        .put("url", path)
                        .put("system", code)
                        .put("name", (path.equals(NES) ? "Libretro" : host) + "   ·   " + code));
    }
    static List<Game> fetch(Net net, Source source) throws Exception {
        URI root = folder(source.url);
        String system = Systems.canonical(source.data.getString("system"));
        String html;
        try (Reply r = net.transport.send(root, null, null, null)) {
            require(r.status == 200 && r.location == null && r.type.equals("text/html") && r.size <= MB,
                    "Geen gewone webmap gevonden. Gebruik een directe HTML-lijst zonder omleiding.");
            html = new String(read(r.in, MB), "UTF-8");
        }
        List<Game> games = new ArrayList<>();
        Set<String> used = new HashSet<>();
        Matcher anchors = ANCHOR.matcher(html);
        while (anchors.find()) {
            Matcher href = HREF.matcher(anchors.group(1));
            if (!href.find())
                continue;
            try {
                String relative = href.group(2).replace("&amp;", "&").replace(" ", "%20");
                if (relative.contains("..") || relative.startsWith("//"))
                    continue;
                URI u = https(root.resolve(relative).toASCIIString());
                String path = u.getPath();
                if (u.getQuery() != null || !root.getRawAuthority().equalsIgnoreCase(u.getRawAuthority())
                        || !path.startsWith(root.getPath())
                        || !path.substring(root.getPath().length()).matches("[^/%?#]+") || path.contains("..")
                        || u.getRawPath().matches("(?i).*%2f.*"))
                    continue;
                String file = Files.safe(path);
                if (!Systems.fits(system, file) || !used.add(file)
                        || file.toLowerCase(Locale.ROOT)
                                .matches(".*\\b(src|source|romset|collection|complete "
                                        + "set|bios|firmware)\\b.*"))
                    continue;
                String stem = Store.stem(file).replace('_', ' ').trim();
                String title = TAG.matcher(stem).replaceAll("").trim();
                if (title.isEmpty())
                    continue;
                Game g = new Game(title, system, source.name);
                g.file = file;
                g.candidate(u.toASCIIString());
                Matcher tag = TAG.matcher(stem);
                while (tag.find()) {
                    String part = tag.group(1);
                    if (part.matches("(?i)Europe|Japan|USA|World"))
                        g.region = part;
                    else
                        g.version = part;
                }
                if (g.available())
                    games.add(g);
            } catch (Exception invalid) {
                // A single malformed hyperlink is not a reason to drop the remaining entries.
            }
            if (games.size() >= 2500)
                break;
        }
        require(!games.isEmpty(),
                "Geen passende bestanden. Kies een webmap met losse, directe spelbestanden.");
        return games;
    }
    static void choose(Main m) {
        m.menu("Webmap scannen",
                Arrays.asList("Eigen webmap\nKies één systeem voor een openbare HTTPS-map met toegestane "
                                + "bestanden.",
                        "Libretro   ·   NES\nHomebrew, demo’s en testprogramma’s. Controleer de voorwaarden "
                                + "per titel."),
                i -> {
                    if (i == 1)
                        preview(m, NES, "NES");
                    else
                        m.input("Webmap", "", "https://voorbeeld.nl/spellen/nds/", false,
                                value -> setup(m, value));
                });
    }
    static void setup(Main m, String url) throws Exception {
        folder(url);
        m.systems(code -> preview(m, url, code));
    }
    static void preview(Main m, String url, String code) {
        m.toast("Webmap controleren…");
        m.doWork(
                ()
                        -> {
                    require(!Systems.UNKNOWN.equals(code), "Kies een specifiek systeem.");
                    Source src = source(url, code);
                    List<Game> found = fetch(m.net, src);
                    StringBuilder title = new StringBuilder(src.name + "\n" + found.size() + " bestanden\n");
                    for (Game g : found.subList(0, Math.min(4, found.size())))
                        title.append("\n").append(g.file);
                    return new Object[] {src, title.toString()};
                },
                value -> {
                    Source src = (Source) value[0];
                    if (m.missing(Collections.singletonList(src)).isEmpty()) {
                        m.toast("Deze webmap staat al in je winkel.");
                        return;
                    }
                    m.confirm("Webmap toevoegen?",
                            value[1] + "\n\nGebruik alleen toegestane bestanden. Een vermelding "
                                    + "garandeert niet dat je downloadaccount de host ondersteunt.",
                            "Toevoegen", () -> m.install(Collections.singletonList(src)));
                });
    }
}
