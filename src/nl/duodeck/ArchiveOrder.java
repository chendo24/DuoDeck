package nl.duodeck;

import android.content.res.AssetManager;
import android.util.Base64;
import java.io.*;
import java.util.*;

/**
 * A small optional word-presence map for request scheduling only. It never eliminates a request,
 * supplies a title or makes an offer available. Stale or missing hints only affect arrival order.
 */
final class ArchiveOrder {
    private static volatile AssetManager assets;
    private static volatile Map<String, byte[]> hints;

    static void init(AssetManager source) {
        assets = source;
    }

    private static Map<String, byte[]> read() {
        Map<String, byte[]> ready = hints;
        if (ready != null)
            return ready;
        if (assets == null)
            return Collections.emptyMap();
        synchronized (ArchiveOrder.class) {
            if (hints != null)
                return hints;
            Map<String, byte[]> loaded = new HashMap<>();
            try (BufferedReader input = new BufferedReader(new InputStreamReader(
                    assets.open("archive-order.txt"), java.nio.charset.StandardCharsets.US_ASCII))) {
                if (!"IA-order-1".equals(input.readLine()))
                    throw new IOException();
                for (String line; (line = input.readLine()) != null;) {
                    int sep = line.indexOf('\t');
                    if (sep <= 0 || !ArchiveSets.ITEMS.contains(line.substring(0, sep)))
                        continue;
                    byte[] bits = Base64.decode(line.substring(sep + 1), Base64.NO_WRAP);
                    if (bits.length >= 32 && bits.length <= 32768 && Integer.bitCount(bits.length) == 1)
                        loaded.put(line.substring(0, sep), bits);
                }
            } catch (IOException | RuntimeException ignored) {
                loaded.clear();
            }
            return hints = Collections.unmodifiableMap(loaded);
        }
    }

    private static boolean present(byte[] bits, String word) {
        int product = word.hashCode() * 0x9e3779b9;
        int mask = bits.length * 8 - 1;
        int ix = product & mask;
        int iy = Integer.rotateRight(product, 16) & mask;
        return (bits[ix / 8] & (1 << (ix & 7))) != 0 && (bits[iy / 8] & (1 << (iy & 7))) != 0;
    }

    static int score(String item, String[] words) {
        if (words.length == 0)
            return 0;
        if (ArchiveSets.title(item, null) != null)
            return 1 + 3 * words.length;
        byte[] bits = read().get(item);
        if (bits == null)
            return 0;
        int score = 0;
        for (String word : words) {
            if (word.length() > 2 && present(bits, word))
                score += 3;
            else if (word.length() > 3 && present(bits, word.substring(0, 3)))
                score++;
        }
        return score;
    }
}
