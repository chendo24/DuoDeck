package nl.duodeck;
import static nl.duodeck.Checks.*;
import static nl.duodeck.Net.*;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.*;
import org.json.*;

final class DavChecks {
    static final String CDN = "https://a.tb-cdn.io/personal-ticket?token=" + FAKE;
    static final String NAME = "Puzzle A.gb", FILE = "{name:'Puzzle A.gb',id:7,size:4}",
                        ROW = "{id:4,name:'Puzzle A.gb',download_type:webdl,download_present:true,"
                              + "download_finished:true,files:[" + FILE + "]}";
    static final Box.Ref REF = new Box.Ref(true, 4);
    static Reply status(int code, String location) {
        return new Reply(code, location, null, 0, new ByteArrayInputStream(new byte[0]));
    }
    static Reply ticket() {
        return result(JSONObject.quote(CDN));
    }
    static Reply hits() {
        return result("[" + ROW + "]");
    }
    static Reply open(Fake net) throws Exception {
        return new Box(new Net(net), FAKE).open(REF, new Box.Item(new JSONObject(FILE)));
    }
    static void run(Checks t) throws Exception {
        Fake pass = new Fake(ticket(), hits(), bytes("GAME"));
        try (Reply stream = open(pass)) {
            t.ok("GAME".equals(new String(read(stream.in, 8), "UTF-8")), "WebDAV reads selected item");
        }
        String exact = WebDav.BASE + "Puzzle%20A.gb";
        t.ok(pass.urls.size() == 3 &&
                 pass.urls.get(1).startsWith(API + "downloads/search?query=Puzzle%20A.gb") &&
                 pass.urls.get(2).equals(exact) && pass.bearers.get(2).equals(FAKE) &&
                 pass.urls.stream().noneMatch(u -> u.contains("tb-cdn")),
             "secret CDN URL discarded, one exact WebDAV path");
        Fake refresh = new Fake(ticket(), hits(), status(404, null), status(303, "/"), bytes("GAME"));
        try (Reply stream = open(refresh)) {
            t.ok(refresh.urls.subList(2, 5).equals(Arrays.asList(exact, WebDav.BASE + "refresh", exact)),
                 "only refresh stale cache once, no redirect, no second create");
        }
        Fake stale = new Fake(ticket(), hits(), status(404, null), status(200, null), status(404, null));
        t.rejected("stale after bounded refresh", () -> open(stale));
        for (String location : new String[] {"https://evil.example/", "https://webdav.torbox.app/",
                                             "//webdav.torbox.app", "/selected", "/?token=invalid"}) {
            Fake other = new Fake(ticket(), hits(), status(404, null), status(303, location));
            t.rejected("refresh refuses redirect " + location, () -> open(other));
        }
        for (Reply failure : new Reply[] {redirect(exact), redirect("https://a.tb-cdn.io/file"),
                                          status(303, "/"), status(401, null), status(403, null),
                                          status(429, null), status(503, null), bytes("BAD"), json("GAME"),
                                          new Reply(200, null, "application/octet-stream", -1,
                                                    new ByteArrayInputStream(utf("GAME")))}) {
            Fake denied = new Fake(ticket(), hits(), failure);
            t.rejected("DAV redirect, access, quota, type or size rejected", () -> open(denied));
        }
        for (String rows : new String[] {
                 "", ROW + "," + ROW, ROW.replace("id:7", "id:1"), ROW.replace("id:4", "id:41"),
                 ROW.replace("size:4", "size:40"), ROW.replace("webdl", "torrent"),
                 ROW.replace("present:true", "present:false"), ROW.replace("finished:true", "finished:false"),
                 ROW.replace("size:", "infected:true,size:"), ROW.replace("id:7", "zipped:true,id:7"),
                 ROW.replace("Puzzle A", "Other"),
                 ROW.replace("name:'Puzzle A.gb',download", "name:'Other',download"),
                 ROW.replace("files:[" + FILE + "]", "files:null")}) {
            Fake bad = new Fake(ticket(), result("[" + rows + "]"));
            t.rejected("wrong, missing, ambiguous or unsafe TorBox match", () -> open(bad));
            if (bad.urls.size() != 2)
                throw new AssertionError("mismatch reached WebDAV");
        }
        for (String dir : new String[] {"..", ".hidden", "//example", "%2e%2e", "trailing ", "control#",
                                        "foo?", "folder\\other", "x:y"}) {
            JSONObject task = new JSONObject(ROW).put("name", dir);
            task.getJSONArray("files").getJSONObject(0).put("name", dir + "/" + NAME);
            t.rejected("unsafe DAV path", () -> open(new Fake(ticket(), result("[" + task + "]"))));
        }
        for (String bad :
             new String[] {"http://webdav.torbox.app/p", "https://webdav.torbox.app.fake/p",
                           "https://fake@webdav.torbox.app/p", "https://webdav.torbox.app:8443/p",
                           WebDav.BASE + "p?foo", WebDav.BASE + "p#fragment"})
            t.ok(!WebDav.origin(new URI(bad)), "DAV authority pinned");
        for (String bad : new String[] {CDN.replace(".io", ".io.example"), CDN + "&foo=x",
                                        CDN.replace("https:", "http:"), CDN.replace("personal-ticket", FAKE)})
            t.rejected("no alternate route on untrusted ticket",
                       () -> open(new Fake(result(JSONObject.quote(bad)))));
        String row = "{entries:[{title:Example,slug:test,typetag:game,files:[{playable:true,"
                     + "filename:'files/Puzzle A.gb'}]}]}";
        Catalog.Game game = Catalog.hub(new JSONObject(row), "HH").get(0);
        t.ok(game.file.equals(NAME) && game.link.endsWith("test/files/Puzzle%20A.gb") && game.unsupported(),
             "Homebrew Hub nested file visible, Raw host marked unsupported");
        t.ok(Catalog.hub(new JSONObject(row.replace("files/", "../")), "HH").isEmpty(), "reject traversal");
        t.ok(Catalog.hub(new JSONObject(row.replace("files/", "other/")), "HH").isEmpty(),
             "only files prefix");
        t.ok(new Updates.Release(Advanced.release(10, 4).put("tag_name", "v2.4.1")).newer("2.4"),
             "OTA recognizes patch after 2.4");
    }
}
