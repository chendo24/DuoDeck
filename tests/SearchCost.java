package nl.duodeck;

import java.util.*;
import static nl.duodeck.Catalog.*;

/** A local timing probe. Never asserts an emulator speed, only the search results. */
final class SearchCost {
    private static final String[] QUERIES = {"cafe racer", "renee", "nds nord", "snes", "arcade 124", "color", "東京", "zzzz"};
    private final Checks t;

    SearchCost(Checks owner) {
        t = owner;
    }

    private static Game sample(int i) {
        String[] platforms = {"DS", "GB", "SNES", "GBC", "3DS", "PS2"};
        String[] names = {"Café Racer's Cup", "Mars & maan", "Pixel Arcade", "東京の夜", "Vuurtoren"};
        Game g = new Game(names[i % names.length] + " " + i, platforms[i % platforms.length], "Test");
        g.author = i % 4 == 0 ? "Renée" : "Luïs";
        g.file = "spel_" + i + ((i % 3 == 0) ? "-Nord" : "-Zuid") + ".zip";
        return g;
    }

    static void changed(Checks t) {
        Random random = new Random(91);
        boolean equivalent = true;
        for (int i = 0; i < 320; i++) {
            StringBuilder title = new StringBuilder(" 'A");
            for (int j = 0; j < 72; j++)
                title.append((char) random.nextInt(128));
            title.append(" --B'9");
            if (i % 7 == 0)
                title.append("Ōmō–東京 𝟡ᵗʰ");
            String s = title.toString();
            equivalent &= searchText(s).equals(unicodeSearchText(s));
        }
        t.ok(equivalent, "ASCII and mixed language searches preserve the original Unicode behavior (320 cases)");
        Game g = sample(0);
        List<List<Game>> feeds = Collections.singletonList(Collections.singletonList(g));
        t.ok(filter(feeds, "cafe racers renee nord nds", "Alles", Collections.emptySet()).size() == 1,
                "shop search combines accent, apostrophe, author, file and ES-DE folder");
        g.file = "ander-Zuid.zip";
        t.ok(filter(feeds, "nord", "Alles", Collections.emptySet()).isEmpty()
                        && filter(feeds, "zuid", "Alles", Collections.emptySet()).size() == 1,
                "a replacement file is searchable immediately");
        g.author = "João";
        t.ok(filter(feeds, "renee", "Alles", Collections.emptySet()).isEmpty()
                        && filter(feeds, "joao", "Alles", Collections.emptySet()).size() == 1,
                "a corrected author replaces the old one immediately");
    }

    void run() {
        changed(t);
        List<Game> tests = new ArrayList<>();
        int count = 3000;
        for (int i = 0; i < count; i++)
            tests.add(sample(i));
        int[] reference = new int[QUERIES.length];
        // Compute the expected sizes independently before measuring. Fixture names are unique.
        for (Game g : tests) {
            String plain = unicodeSearchText(g.title + " " + g.author + " " + g.file + " " + g.system + " "
                    + Systems.label(g.system) + " " + Systems.folder(g.system));
            for (int i = 0; i < QUERIES.length; i++)
                if (matchesWords(plain, QUERIES[i].split(" ")))
                    reference[i]++;
        }
        List<List<Game>> feeds = Collections.singletonList(tests);
        long[] times = new long[QUERIES.length * 7];
        int pos = 0;
        for (int round = -2; round < 7; round++) {
            for (int i = 0; i < QUERIES.length; i++) {
                String q = QUERIES[i];
                long start = System.nanoTime();
                List<Group> groups = Main.rank(filter(feeds, q, "Alles", Collections.emptySet()), q);
                long elapsed = System.nanoTime() - start;
                if (round >= 0)
                    times[pos++] = elapsed;
                if (groups.size() != reference[i])
                    throw new AssertionError("incorrect query " + i + " expected=" + reference[i] + " found=" + groups.size());
            }
        }
        Arrays.sort(times);
        t.log.append("\nSPEED rows=").append(count).append(" searches=").append(pos)
                .append(" p50_us=").append(times[pos / 2] / 1000)
                .append(" p95_us=").append(times[(int) Math.ceil(pos * .95) - 1] / 1000)
                .append(" hits=").append(Arrays.toString(reference));
        t.ok(pos == times.length && reference[0] == 600 && reference[7] == 0, "search sizes agree after every refresh");
    }
}
