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
            t.ok(stream != null && refresh.urls.subList(2, 5).equals(Arrays.asList(exact, WebDav.BASE + "refresh", exact)),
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
        Catalog.Game raw = new Catalog.Game("Example", "GB", "Raw");
        raw.link = "https://raw.githubusercontent.com/example/repo/main/Puzzle%20A.gb";
        t.ok(raw.unsupported(), "Raw GitHub host marked unsupported");
        t.ok(new Updates.Release(Advanced.release(10, 4).put("tag_name", "v2.4.1")).newer("2.4"),
             "OTA recognizes patch after 2.4");

        // Long (>64-char) ROM filenames bypass downloads/search HTTP 422 limit via myitem?id=...
        String longName = "Legend of Zelda, The - A Link to the Past (USA, Europe) (Rev 1) (Extended).sfc";
        String longFile = "{name:'" + longName + "',id:9,size:4}";
        String longItem = "{id:12,name:'ZeldaPack',download_present:true,download_finished:true,files:["
                + "{name:'ZeldaPack/" + longName + "',id:9,size:4}]}";
        Fake longPass = new Fake(ticket(), result(longItem), bytes("SNES"));
        try (Reply stream = new Box(new Net(longPass), FAKE).open(
                     new Box.Ref(false, 12), new Box.Item(new JSONObject(longFile)))) {
            t.ok("SNES".equals(new String(read(stream.in, 8), "UTF-8"))
                         && longPass.urls.get(1).contains("torrents/myitem?id=12&files=true&bypass_cache=true")
                         && longPass.urls.get(2).startsWith(WebDav.BASE + "ZeldaPack/"),
                 "long ROM filename routes via myitem fallback without hitting search 422");
        }
        // Short filename falling back to myitem if downloads/search rejects with 422
        Fake fallback422 = new Fake(ticket(), status(422, null), result(ROW), bytes("GAME"));
        try (Reply stream = open(fallback422)) {
            t.ok("GAME".equals(new String(read(stream.in, 8), "UTF-8"))
                         && fallback422.urls.get(2).contains("webdl/myitem?id=4&files=true&bypass_cache=true"),
                 "search HTTP 422 falls back cleanly to myitem");
        }
        // Unsafe myitem payload still fails closed before touching WebDAV
        Fake badLong = new Fake(ticket(), result(longItem.replace("present:true", "present:false")));
        t.rejected("unsafe myitem fallback rejected",
                   () -> new Box(new Net(badLong), FAKE).open(
                           new Box.Ref(false, 12), new Box.Item(new JSONObject(longFile))));
        t.ok(badLong.urls.size() == 2, "unsafe myitem never reaches WebDAV");
    }
}
