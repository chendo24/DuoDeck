package nl.duodeck;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Checks.*;
import static nl.duodeck.Net.*;
import static android.provider.DocumentsContract.*;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.json.*;

/** Transport, digest, controller and magnet handling contracts using synthetic fixtures only. */
final class MagnetChecks {
    final Checks t;
    MagnetChecks(Checks tests) {
        t = tests;
    }
    void contracts() throws Exception {
        t.ok(Transfer.downloadDigest("Demo.ZIP", HASH, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa").equals(HASH)
                        && Transfer.downloadDigest("Demo.gb", HASH, "").equals(HASH)
                        && Transfer.downloadDigest("Demo.gb", "", HASH).equals(HASH),
                "zip and game digests are independent while loose games stay pinned");
        t.rejected("conflicting digests stop the request",
                () -> Transfer.downloadDigest("Demo.gb", HASH, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"));
        controls();
    }
    void controls() {
        int pad = android.view.InputDevice.SOURCE_GAMEPAD;
        int joystick = android.view.InputDevice.SOURCE_JOYSTICK;
        int arrows = android.view.InputDevice.SOURCE_DPAD;
        t.ok(Controls.compatible(pad, false, true, false)
                        && Controls.compatible(joystick, false, true, false)
                        && Controls.compatible(arrows, false, true, true),
                "gamepad, joystick or D-pad with both face buttons can activate controller UI");
        t.ok(!Controls.compatible(pad, true, true, true) && !Controls.compatible(pad, false, false, true)
                        && !Controls.compatible(arrows | android.view.InputDevice.SOURCE_KEYBOARD, false, true, false)
                        && !Controls.compatible(android.view.InputDevice.SOURCE_TOUCHSCREEN, false, true, false),
                "ordinary keyboard, virtual or disabled device and touchscreen keep touch UI");
    }
    static String state(String file, long size, boolean twice) {
        String item = "{id:8,name:'DeckGame/" + file + "',size:" + size + "}";
        return "{id:71,progress:1,download_present:true,download_finished:true,files:"
                + "[{id:2,name:'unrelated.gb',size:4},{id:4,name:'source.zip',size:4},"
                + item + (twice ? "," + item.replace("id:8", "id:9") : "") + "]}";
    }
    void transfer(Context c, Main m, Uri tree, boolean cached, boolean duplicate) throws Exception {
        transfer(c, m, tree, cached, duplicate, false, false);
    }
    void transfer(Context c, Main m, Uri tree, boolean cached, boolean duplicate, boolean atari, boolean corrupt)
            throws Exception {
        if (!FAKE.equals(m.vault.get(Vault.ACCOUNT)) || !Files.parentId(tree).equals("primary:Documents/DuoDeckTest"))
            throw new AssertionError("isolated emulator profile required");
        String base = "MagnetTest-" + UUID.randomUUID().toString().substring(0, 9);
        String target = base + (atari ? ".bin" : ".gb");
        String filename = cached ? target : base + ".zip";
        byte[] response = cached ? utf("PLAY") : Advanced.zip("Game/" + base + ".gb", "PLAY", "readme.txt", "extra");
        String sha1 = Media.digest(utf(""));
        byte[] rawGame = utf("PLAY");
        sha1 = String.format(Locale.ROOT, "%040x",
                new java.math.BigInteger(1, java.security.MessageDigest.getInstance("SHA-1").digest(rawGame)));
        Game game = new Game(base, atari ? "A2600" : "GB", "Test");
        game.file = filename;
        game.bytes = response.length;
        game.candidate(MAG);
        if (corrupt)
            game.sha1 = sha1;
        boolean needPlan = !cached && m.links.plan == null;
        boolean proPlan = needPlan || (m.links.plan != null && m.links.plan.pro());
        Fake api = new Fake(result(cached ? "[{hash:'" + HASH + "'}]" : "[]"));
        if (!cached) {
            if (needPlan)
                api.replies.add(result("{plan:2,is_subscribed:true,email:'user@example.test'}"));
            api.replies.add(result("[{id:1,active:true}]"));
            api.replies.add(result("[]"));
            if (proPlan)
                api.replies.add(result("[]"));
        }
        api.replies.add(result("{torrent_id:71}"));
        api.replies.add(result(state(filename, game.bytes, duplicate)));
        if (!duplicate) {
            api.replies.add(result("'https://a.tb-cdn.io/test'"));
            api.replies.add(redirect("https://b.tb-cdn.earth/final"));
            api.replies.add(Advanced.data(corrupt ? utf("BAD!") : response));
        }
        Uri saved = buildDocumentUriUsingTree(tree, Files.parentId(tree) + "/" + target);
        SharedPreferences p = m.prefs;
        boolean had = p.contains("unzip"), keep = p.getBoolean("unzip", true);
        boolean hadFollow = p.contains("followRoot"), oldFollow = p.getBoolean("followRoot", true);
        String history = p.getString("history", null);
        String oldAtari = p.getString("map.A2600", null);
        Files.checkDestinationName(c.getContentResolver(), tree, target);
        try {
            if (atari)
                p.edit().putString("map.A2600", tree.toString()).commit();
            p.edit().putBoolean("unzip", true).putBoolean("followRoot", false).commit();
            t.runOnMainSync(() -> {
                m.net = new Net(api);
                new Store(m, StoreChecks.group(game)).open();
            });
            t.awaitUi(() -> m.store.visible() && t.visibleRow(m, 0) && !m.store.cache.isEmpty(), "cache check");
            int preCount = cached ? 1 : 3 + (needPlan ? 1 : 0) + (proPlan ? 1 : 0);
            t.ok(api.urls.size() == preCount && api.urls.get(0).contains("checkcached?")
                            && (cached ? m.store.cache.equals("Direct beschikbaar")
                                       : m.store.cache.startsWith("Eerst ophalen")
                                               && m.store.cache.contains("slots vrij"))
                            && api.urls.stream().noneMatch(v -> v.contains("create")),
                    "only cache and slot inquiry on game open, no creation");
            t.tapChoice(m, 0);
            t.awaitUi(() -> duplicate ? m.job != null && m.job.ready != null && !m.job.running
                                            && m.currentTitle.startsWith("Eén bestand")
                                      : m.job == null && m.local.contains(game.key()),
                    "magnet job settled");
            t.ok(api.urls.get(preCount).endsWith("torrents/createtorrent")
                            && api.urls.stream().filter(v -> v.contains("createtorrent")).count() == 1
                            && api.forms.get(preCount).contains(MAG)
                            && api.urls.stream().noneMatch(v -> v.contains("webdl/create") || v.contains(filename)),
                    "one torrent request, single game only, no fallback");
            int deliveryStart = preCount + 3;
            t.ok(FAKE.equals(api.bearers.get(preCount))
                            && api.bearers.subList(Math.min(api.bearers.size(), deliveryStart), api.bearers.size())
                                    .stream().allMatch(Objects::isNull),
                    "no secret sent to delivery server");
            if (duplicate) {
                t.ok(api.urls.size() == preCount + 2 && !p.contains("local:" + game.key()),
                        "ambiguous multi-file result stops before requestdl for manual choice");
            } else {
                try (InputStream stream = c.getContentResolver().openInputStream(saved)) {
                    t.ok(Arrays.equals(read(stream, 6), utf(corrupt ? "BAD!" : "PLAY"))
                                    && api.urls.get(preCount + 2).contains("file_id=8")
                                    && api.urls.get(preCount + 2).contains("zip_link=false")
                                    && api.urls.get(preCount + 4).equals("https://b.tb-cdn.earth/final"),
                            atari ? "verified .bin uses only the explicit Atari system folder"
                                   : cached ? "cached magnet to exact raw game, SAF verified"
                                   : "magnet ZIP to exact extracted game, SAF verified");
                }
            }
            Files.checkDestinationName(c.getContentResolver(), tree, base + ".zip");
            t.ok(api.replies.isEmpty(), "no unneeded archive was written or request left pending");
        } finally {
            t.runOnMainSync(() -> {
                if (m.current != null)
                    m.current.dismiss();
                if (m.job != null)
                    m.job.clear();
            });
            t.waitForIdleSync();
            if (p.contains("local:" + game.key()))
                deleteDocument(c.getContentResolver(), saved);
            SharedPreferences.Editor edit = p.edit().putString("history", history).remove("local:" + game.key());
            if (atari) {
                if (oldAtari != null)
                    edit.putString("map.A2600", oldAtari);
                else
                    edit.remove("map.A2600");
            }
            if (had)
                edit.putBoolean("unzip", keep);
            else
                edit.remove("unzip");
            if (hadFollow)
                edit.putBoolean("followRoot", oldFollow);
            else
                edit.remove("followRoot");
            edit.commit();
        }
    }
}
