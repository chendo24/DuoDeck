package nl.duodeck;

import android.view.KeyEvent;
import java.util.*;
import java.util.concurrent.*;

/** The list and the next page of the shop: down waits at the last game, and what comes in goes under it. */
final class LijstChecks {
    private final Checks t;
    LijstChecks(Checks t) {
        this.t = t;
    }
    /** The shop answers for a page only when its door is open; no answer is a page that fails. */
    private volatile CountDownLatch deur, deur3;
    private volatile String antwoord, antwoord3;
    private volatile int vragen;

    private static List<Catalog.Game> spellen(String naam, int aantal, String bron) {
        List<Catalog.Game> uit = new ArrayList<>();
        for (int i = 0; i < aantal; i++) {
            Catalog.Game g = new Catalog.Game(naam + " " + (char) ('A' + i / 26) + (char) ('a' + i % 26), "GBA", bron);
            if (bron.equals("BlueRoms"))
                g.blue = new BlueRoms.Offer(g.title, "GBA", BlueRomsChecks.GBA_TOKEN, "gba/" + naam + i, "", "2004-01-01", "8.0", 8_000_000L);
            else
                g.link = "https://example.org/" + naam + i;
            uit.add(g);
        }
        return uit;
    }
    private static String pagina(String naam, int aantal, int volgende) {
        String[] kaarten = new String[aantal];
        for (int i = 0; i < aantal; i++)
            kaarten[i] = BlueRomsChecks.card("gba", naam.toLowerCase(Locale.ROOT) + i, naam + " " + (char) ('A' + i / 26) + (char) ('a' + i % 26),
                    "8.0MiB", BlueRomsChecks.GBA_TOKEN);
        return BlueRomsChecks.search(volgende > 0, kaarten).replace("/search?page=2", "/search?page=" + volgende);
    }
    private static List<String> namen(Main m, int tot) {
        List<String> uit = new ArrayList<>();
        for (Catalog.Group g : m.rows.subList(0, Math.min(tot, m.rows.size())))
            uit.add(g.first().title);
        return uit;
    }
    private static void omlaag(Main m, int keer) {
        for (int i = 0; i < keer; i++)
            m.key(new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, i));
        m.key(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN));
    }
    private static ListShelf.Voet strook(Main m) {
        ListShelf l = m.shelf().listShelf;
        android.view.View v = l == null || l.getChildCount() == 0 ? null : l.getChildAt(l.getChildCount() - 1);
        return v instanceof ListShelf.Voet ? (ListShelf.Voet) v : null;
    }
    /** The strip stands whole in the list, right under the last game. */
    private static boolean heel(Main m) {
        ListShelf.Voet v = strook(m);
        return v != null && v.getTop() >= 0 && v.getBottom() <= m.shelf().listShelf.getHeight();
    }

    private static boolean rij(Main m, int i) {
        ListShelf l = m.shelf().listShelf;
        android.view.View v = l == null ? null : l.getChildAt(i - l.getFirstVisiblePosition());
        return v instanceof ListShelf.RowView && v.getTop() >= 0 && v.getBottom() <= l.getHeight();
    }

    void live(Main m) {
        Map<String, List<Catalog.Game>> feeds = new LinkedHashMap<>(m.feeds);
        Map<String, Integer> lading = new HashMap<>(m.lading);
        Net net = m.net;
        String filter = m.filter, geladen = m.blueLoaded, query = m.query;
        int sort = m.sortMode, index = m.index, blad = m.bluePage, wacht = m.pending;
        Set<String> lokaal = m.local;
        boolean weg = m.hideOwned, lijst = m.listView(), meer = m.blueHasMore, pad = m.controls.pad, direct = m.directOnly;
        Catalog.Source blauw = m.blueSource();
        // the buttons of the pad do this by themselves, the keys of this test do not
        t.setInTouchMode(false);
        try {
            t.runOnMainSync(() -> {
                m.net = new Net((u, key, type, body) -> {
                    if (!u.getPath().equals("/search"))
                        throw new java.io.IOException("offline");
                    vragen++;
                    boolean derde = u.getQuery().contains("page=3");
                    (derde ? deur3 : deur).await(20, TimeUnit.SECONDS);
                    String zegt = derde ? antwoord3 : antwoord;
                    if (zegt == null)
                        throw new java.io.IOException("offline");
                    return BlueRomsChecks.html(zegt);
                });
                deur = new CountDownLatch(1);
                deur3 = new CountDownLatch(1);
                // one of the new ones stands in his list already, through another source
                antwoord = BlueRomsChecks.search(true, pagina("Citroen", 10, 0), BlueRomsChecks.card("gba", "boot7", "Boot Ah", "8.0MiB", BlueRomsChecks.GBA_TOKEN))
                                   .replace("/search?page=2", "/search?page=3");
                vragen = 0;
                m.local = new HashSet<>(lokaal);
                m.hideOwned = false;
                m.query = "";
                m.directOnly = false;
                m.controls.pad = true;
                m.sortMode = 0;
                m.filter = "GBA";
                m.pending = 0;
                m.feeds.clear();
                m.lading.clear();
                m.feeds.put(blauw.id, spellen("Aap", 30, "BlueRoms"));
                m.feeds.put("proef", spellen("Boot", 10, "Proef"));
                m.bluePage = 1;
                m.blueLoaded = m.blueState();
                m.blueHasMore = true;
                m.blueLoadingMore = m.laadMis = m.wilVerder = false;
                m.focus = m.topFocus = -1;
                m.restore = "";
                m.setListView(true);
                m.render();
                m.pick(0, false);
            });
            t.waitForIdleSync();
            List<String> voor = new ArrayList<>();
            t.runOnMainSync(() -> {
                t.ok(m.canLoadMoreBlue() && m.rows.size() == 40 && vragen == 0, "forty games, and more in the shop");
                voor.addAll(namen(m, 40));
                omlaag(m, 60); // far more than there are games
                t.ok(m.focus == -1 && m.topFocus == -1 && m.index == 39 && m.blueLoadingMore && m.wilVerder,
                        "however fast he goes down, he waits at the last game and not in the menu");
                t.ok(!m.banner().contains("pagina"), "only the strip under the list tells that more is on its way");
            });
            t.awaitUi(() -> heel(m), "the strip comes into view under the last game");
            t.runOnMainSync(() -> {
                t.ok(strook(m).tekst().equals("Nieuwe spellen halen…") && vragen == 1, "it says that games are being fetched, asked for once");
                t.press(m, KeyEvent.KEYCODE_BUTTON_THUMBR);
                boolean menu = m.focus >= 0;
                t.press(m, KeyEvent.KEYCODE_BUTTON_THUMBR);
                t.ok(menu && m.focus == -1 && m.index == 39, "R3 still goes to the menu and back");
                omlaag(m, 1);
                deur.countDown();
            });
            t.awaitUi(() -> m.bluePage == 2, "the next page is there");
            t.runOnMainSync(() -> {
                t.ok(m.rows.size() == 50 && namen(m, 40).equals(voor), "what he already passed keeps its place");
                t.ok(m.index == 40 && m.focus == -1 && m.rows.get(40).first().title.startsWith("Citroen"),
                        "the new games are under it, and he goes on with the first of them");
            });
            t.awaitUi(() -> rij(m, 40), "the first new game stands whole in the list");
            t.runOnMainSync(() -> {
                // the button for the next page, while that page is still on its way
                m.pick(41, true);
                m.haalVooruit(49);
                m.pageBy(1);
                m.pageBy(1);
                m.pageBy(1);
                t.ok(m.blueLoadingMore && m.index == 49 && m.bladWens > 0 && m.focus == -1, "the next page of the list stops at the last game too");
            });
            t.awaitUi(() -> heel(m), "with the strip under it");
            t.runOnMainSync(() -> {
                m.pick(45, true);
                m.haalVooruit(45);
                t.ok(m.blueLoadingMore, "the third page is asked for before he is there");
                // two games he has are out of his sight while the last page comes in
                m.local.add(m.rows.get(3).first().key());
                m.local.add(m.rows.get(41).first().key());
                deur3.countDown();
            });
            t.awaitUi(() -> !m.blueLoadingMore, "and does not come");
            t.runOnMainSync(() -> {
                t.ok(m.laadMis && m.index == 45, "a page that fails moves nothing");
                int eerst = vragen;
                m.haalVooruit(m.rows.size() - 1);
                omlaag(m, 1);
                omlaag(m, 1);
                t.ok(vragen == eerst && !m.blueLoadingMore, "it is not asked for again by itself");
                voor.clear();
                voor.addAll(namen(m, 50));
                m.pick(49, true);
            });
            t.awaitUi(() -> heel(m), "the strip after a page that failed");
            t.runOnMainSync(() -> {
                t.ok(strook(m).tekst().contains("Opnieuw"), "the strip offers to try again");
                deur3 = new CountDownLatch(1);
                antwoord3 = pagina("Druif", 5, 0);
                omlaag(m, 1);
                t.ok(m.blueLoadingMore && m.wilVerder && m.index == 49, "down at the last game tries again");
                t.press(m, KeyEvent.KEYCODE_DPAD_UP);
                t.ok(!m.wilVerder && m.index == 48, "who goes up again does not want to go on any more");
                m.hideOwned = true;
                m.render();
                t.ok(m.rows.size() == 48 && m.index == 46, "two games less while a filter hides what he has");
                deur3.countDown();
            });
            t.awaitUi(() -> !m.blueLoadingMore, "the last page is there");
            t.runOnMainSync(() -> {
                t.ok(m.rows.size() == 53 && m.index == 46, "the last page came in under the filter");
                m.hideOwned = false;
                m.render();
                t.ok(m.rows.size() == 55 && m.index == 48 && !m.blueHasMore, "his game is still the chosen one");
                t.ok(namen(m, 50).equals(voor), "without the filter the hidden games stand where they stood");
                m.pick(54, true);
                omlaag(m, 3);
                t.ok(m.focus == -1 && m.index == 54, "at the end of everything he stays at the last game");
            });
            t.awaitUi(() -> heel(m), "the strip at the end of the list");
            t.runOnMainSync(() -> {
                t.ok(strook(m).tekst().equals("Einde van de lijst") && !m.shelf().listShelf.adapter.isEnabled(55), "and it says that this was all");
                m.controls.pad = false;
                omlaag(m, 1);
                t.ok(m.focus == 0, "with only keys down still leads to the menu");
                m.controls.pad = true;
                m.focus = -1;
                // the first page: one source is there, another one still busy
                m.pending = 2;
                m.pick(54, true);
                omlaag(m, 2);
                m.feeds.put("later", spellen("Eend", 5, "Proef"));
                m.vulAan();
                t.ok(m.index == 55 && m.rows.get(55).first().title.startsWith("Eend") && !m.wilVerder,
                        "he goes on with the first source that has more, without waiting for the slowest");
                // a page that comes in while he is already somewhere else leaves the order of this console alone
                m.pending = 0;
                m.lading.clear();
                m.render();
                List<String> gewoon = namen(m, m.rows.size());
                String ster = m.rows.get(20).first().key();
                boolean had = !m.stars.add(ster);
                m.filter = "★";
                m.legVast("GBA");
                m.filter = "GBA";
                m.render();
                t.ok(m.lading.size() == gewoon.size() && namen(m, gewoon.size()).equals(gewoon),
                        "a page that comes in among the favourites keeps the order of the console it was asked for");
                if (!had)
                    m.stars.remove(ster);
                // a search with one game so far, and two sources still to come
                m.lading.clear();
                m.feeds.clear();
                m.feeds.put("een", spellen("Fuut", 1, "Proef"));
                m.pending = 3;
                m.restore = "van de vorige lijst";
                m.followFirst = true;
                m.render();
                omlaag(m, 1);
                m.pending = 2;
                m.feeds.put("later", spellen("Eend", 5, "Proef"));
                m.vulAan();
                String hier = m.game().key();
                boolean verder = m.index == 1;
                m.pending = 1;
                m.feeds.put("nog", spellen("Gans", 3, "Proef"));
                m.vulAan();
                t.ok(verder && m.index == 1 && m.game().key().equals(hier), "and he stays there when yet another source comes in");
                m.feeds.clear();
                m.render();
                omlaag(m, 2);
                t.ok(m.rows.isEmpty() && m.focus == -1, "an empty page that is loading does not lead to the menu either");
                m.pending = 0;
                m.sortMode = 2;
                m.feeds.put(blauw.id, spellen("Aap", 3, "BlueRoms"));
                m.render();
                t.ok(m.rows.size() == 3, "a short list");
            });
        } finally {
            for (CountDownLatch d : new CountDownLatch[] {deur, deur3})
                if (d != null)
                    d.countDown();
            t.runOnMainSync(() -> {
                m.net = net;
                m.local = lokaal;
                m.hideOwned = weg;
                m.query = query;
                m.directOnly = direct;
                m.controls.pad = pad;
                m.feeds.clear();
                m.feeds.putAll(feeds);
                m.lading.clear();
                m.lading.putAll(lading);
                m.filter = filter;
                m.blueLoaded = geladen;
                m.sortMode = sort;
                m.bluePage = blad;
                m.pending = wacht;
                m.blueHasMore = meer;
                m.blueLoadingMore = m.laadMis = m.wilVerder = false;
                m.focus = -1;
                m.setListView(lijst);
                m.render();
                m.index = Math.max(0, Math.min(index, m.rows.size() - 1));
            });
        }
        t.waitForIdleSync();
    }
}
