package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.*;

import android.net.Uri;
import android.util.Xml;
import java.io.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.xmlpull.v1.XmlPullParser;

/**
 * RSS is data only. Reconstruct descriptor requests from the configured endpoint.
 * Do not follow arbitrary enclosure, comments, guid, or mirror URLs.
 */
final class Indexer {
    final String sourceId;
    final boolean news;
    final String guid, link, filename;
    Indexer(Source source, String guid, String link, String filename) {
        this.sourceId = source.id;
        this.news = source.type.equals("newznab");
        this.guid = guid;
        this.link = link;
        this.filename = filename;
    }
    static String category(String id) {
        switch (id == null ? "" : id.trim()) {
            case "1010":
                return "DS";
            case "1020":
                return "PSP";
            case "1030":
            case "1060":
                return "Wii";
            case "1040":
                return "Xbox";
            case "1050":
            case "1070":
                return "Xbox360";
            case "1080":
                return "PS3";
            case "1110":
                return "3DS";
            case "1120":
                return "Vita";
            case "1130":
                return "WiiU";
            case "1140":
                return "XboxOne";
            case "1180":
                return "PS4";
            default:
                return null;
        }
    }
    static boolean unrelatedCategory(String value) {
        // Standard Newznab media categories, including movies, music, TV and books. Custom IDs are not
        // standard IDs.
        return value != null && value.trim().matches("(?:[23567]\\d{3}|40[123467]0)");
    }
    static boolean id(String s) {
        return s != null && s.matches("[A-Za-z0-9_-]{1,160}");
    }
    static Indexer from(Source source, String guid, String enclosure) {
        if (source == null)
            return null;
        if (enclosure != null) {
            try {
                URI u = https(enclosure), api = metadata(source.url, true);
                Uri query = Uri.parse(enclosure);
                if (api.getHost().equalsIgnoreCase(u.getHost()) && u.getRawPath().equals(u.getPath())) {
                    if (u.getPath().equals(api.getPath()) && "get".equals(query.getQueryParameter("t"))
                            && id(query.getQueryParameter("id")))
                        return new Indexer(source, query.getQueryParameter("id"), null, null);
                    // Prowlarr's documented indexer proxy. Import neither credentials nor URL.
                    if (u.getPath().equals(api.getPath().replaceFirst("api/?$", "download"))) {
                        String proxy = query.getQueryParameter("link"),
                               file = query.getQueryParameter("file");
                        if (proxy != null && proxy.matches("[A-Za-z0-9_.=~-]{8,4096}") && file != null
                                && file.matches("[^/\\\\?&#\\p{Cntrl}]{1,180}"))
                            return new Indexer(source, null, proxy, file);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return id(guid) ? new Indexer(source, guid, null, null) : null;
    }
    byte[] descriptor(Net net, Source source, String secret) throws Exception {
        require(source.id.equals(sourceId) && secret != null && !secret.isEmpty(),
                "Controleer je indexer in Integraties.");
        metadata(source.url, true);
        String url = guid != null ? source.url + "?t=get&id=" + enc(guid)
                                  : source.url.replaceFirst("api/?$", "download") + "?link=" + enc(link)
                        + "&file=" + enc(filename);
        try (Reply reply = net.transport.send(https(url + "&apikey=" + enc(secret)), null, null, null)) {
            require(reply.status == 200 && reply.location == null && reply.size <= 4 * MB
                            && (reply.type.equals("application/octet-stream")
                                    || (news ? reply.type.matches("application/(x-nzb|nzb|xml)|text/xml")
                                             : reply.type.equals("application/x-bittorrent"))),
                    "De indexer geeft geen bruikbaar bestandsoverzicht. Omleiding geweigerd.");
            byte[] data = read(reply.in, 4 * MB);
            String raw = new String(data, StandardCharsets.ISO_8859_1);
            require(!raw.contains(secret) && !raw.contains(enc(secret)),
                    "Indexersleutel in resultaat geweigerd.");
            if (news)
                checkNzb(data);
            else
                require(data.length > 12 && data[0] == 'd' && data[data.length - 1] == 'e'
                                && raw.contains("4:infod") && raw.contains("4:name"),
                        "Geen geldig torrentoverzicht.");
            return data;
        }
    }
    static XmlPullParser xml(String body) throws Exception {
        require(!body.contains("<!DOCTYPE") && !body.contains("<!ENTITY") && !body.contains("\0"),
                "Onveilig XML-document.");
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        p.setInput(new StringReader(body));
        return p;
    }
    static void checkNzb(byte[] bytes) throws Exception {
        require(bytes != null && bytes.length > 20 && bytes.length <= 4 * MB, "NZB ontbreekt of te groot.");
        // Standard NZB 1.0/1.1 public declaration only. Nothing is fetched or expanded.
        String body =
                new String(bytes, StandardCharsets.UTF_8)
                        .replaceFirst("^\uFEFF", "")
                        .replaceFirst(
                                "<!DOCTYPE\\s+nzb\\s+PUBLIC\\s+[\"']-//newzBin//DTD NZB 1\\.[01]//EN[\"']"
                                        + "\\s+[\"']https?://www\\.newzbin\\.com/DTD/(?:20[0-9-]+/"
                                        + ")?nzb(?:-1\\.[01])?\\.dtd[\"']\\s*>",
                                "");
        require(!body.contains("\uFFFD") && !body.contains("<?xml-stylesheet")
                        && !body.toLowerCase(Locale.ROOT).contains("encoding=\"utf-16"),
                "Ongeldige NZB.");
        XmlPullParser p = xml(body);
        int files = 0, segments = 0;
        for (int e = p.next(); e != XmlPullParser.END_DOCUMENT; e = p.next()) {
            if (e != XmlPullParser.START_TAG)
                continue;
            String name = p.getName();
            int d = p.getDepth();
            require(d == 1 && name.equals("nzb") || d == 2 && (name.equals("file") || name.equals("head"))
                            || d == 3
                                    && (name.equals("meta") || name.equals("groups")
                                            || name.equals("segments"))
                            || d == 4 && (name.equals("group") || name.equals("segment")),
                    "Onbekende NZB-indeling.");
            if (name.equals("file"))
                require(++files <= 1024, "Te veel bestanden in de NZB.");
            if (name.equals("segment"))
                require(++segments <= 60000 && p.nextText().trim().matches("[^\\s<>]{1,600}"),
                        "Ongeldig NZB-segment.");
        }
        require(files > 0 && segments > 0, "Geen berichten in de NZB.");
    }
    static long size(String s) {
        try {
            long n = Long.parseLong(s);
            return n > 0 && n <= Files.MAX ? n : 0;
        } catch (Exception invalid) {
            return 0;
        }
    }
    static List<Game> parse(String body, Source source, String label) throws Exception {
        boolean news = source != null && source.type.equals("newznab");
        XmlPullParser p = xml(body);
        List<Game> list = new ArrayList<>();
        String title = null, guid = null, magnet = null, href = null, platform = null;
        long bytes = 0;
        boolean unrelated = false;
        for (int e = p.getEventType(); e != XmlPullParser.END_DOCUMENT; e = p.next()) {
            String tag = p.getName();
            if (e == XmlPullParser.START_TAG) {
                require(p.getDepth() <= 16 && !"error".equals(tag), "Controleer je indexer en sleutel.");
                if ("item".equals(tag)) {
                    title = "";
                    guid = magnet = href = platform = null;
                    bytes = 0;
                    unrelated = false;
                }
                if (title == null)
                    continue;
                if ("title".equals(tag))
                    title = clean(p.nextText(), 100);
                else if ("guid".equals(tag))
                    guid = p.nextText().trim();
                else if ("size".equals(tag))
                    bytes = size(p.nextText());
                else if ("category".equals(tag)) {
                    String raw = p.nextText();
                    String cat = category(raw);
                    if (cat != null)
                        platform = cat;
                    unrelated |= unrelatedCategory(raw);
                } else if ("attr".equals(tag)) {
                    String key = p.getAttributeValue(null, "name"), v = p.getAttributeValue(null, "value");
                    if ("magneturl".equals(key))
                        magnet = v;
                    if ("size".equals(key))
                        bytes = size(v);
                    if ("category".equals(key)) {
                        if (category(v) != null)
                            platform = category(v);
                        unrelated |= unrelatedCategory(v);
                    }
                } else if ("link".equals(tag) || "enclosure".equals(tag)) {
                    boolean enclosed = "enclosure".equals(tag);
                    String u = enclosed ? p.getAttributeValue(null, "url") : p.nextText().trim();
                    if (u != null && u.startsWith("magnet:?"))
                        magnet = u;
                    else if (enclosed || href == null)
                        href = u;
                    if (enclosed && bytes == 0)
                        bytes = size(p.getAttributeValue(null, "length"));
                }
            } else if (e == XmlPullParser.END_TAG && "item".equals(tag)) {
                if (!unrelated && title != null && !title.isEmpty()
                        && !title.matches("(?i).*(?:https?://|apikey=|magnet:).*")) {
                    String format = Files.system(title);
                    String code = format == null || format.equals(Systems.UNKNOWN) ? platform : format;
                    if (code != null && platform != null && !code.equals(platform))
                        code = Systems.UNKNOWN;
                    Game g = new Game(title, code == null ? Systems.UNKNOWN : code, label);
                    g.bytes = bytes;
                    if (!news && magnet != null && magnet.startsWith("magnet:?"))
                        g.candidate(magnet);
                    if (g.link.isEmpty())
                        g.indexer = from(source, guid, href);
                    if (g.available())
                        list.add(g);
                }
                title = null;
                if (list.size() >= 50)
                    break;
            }
        }
        return list;
    }
}
