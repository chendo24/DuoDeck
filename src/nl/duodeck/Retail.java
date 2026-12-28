package nl.duodeck;

import android.content.res.AssetManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import static nl.duodeck.InternetArchive.*;

/** Positive edition matches from reference DATs. Never infer a licence from a region tag or
 * from the upload's label. The signatures compare metadata, not the contents of a game. */
final class Retail {
    private static volatile AssetManager assets;
    private static volatile Retail data;
    private static final Set<String> ALIAS = new HashSet<>(Arrays.asList(
            "Model2", "Model3", "Naomi", "Naomi2", "Atomiswave", "FBNeo"));

    static boolean usesAlias(String code) {
        return ALIAS.contains(code);
    }

    private static final Pattern BAD = Pattern.compile(
            "(?i)(?:^|[(/\\[ _-])(?:unl|unlicensed|unofficial|aftermarket|bootleg|bad dump|overdump|rom hack|"
            + "hack(?:ed|s)?|homebrew|proto(?:type)?s?|alpha|beta|demo(?:s|nstration)?|kiosk|trial|"
            + "test program|test cart|sample|preview|taikenban|not for resale|debug|bios|firmware|"
            + "trainer|public domain|pd|shareware|freeware|sw|fw|translation|translated|patch|"
            + "utility|compilation of demos|save data|unreleased|diagnostic|cheat codes?|"
            + "prototype|taiken|cracked|corrupt|trainers|patches|un-worked|restoration|"
            + "multiboot|multicart|multigame|prototype|pirated|bad rom|romset)\\b"
            + "|[(\\[]\\s*(?:pirate|program|tool|video|music|update|dlc|soundtrack|magazine|ebook|application)\\b"
            + "|\\[(?:[abfhoptu]\\d*|cr|tr|m|t\\+)(?:\\s|])");
    private static final ThreadLocal<MessageDigest> DIGEST = ThreadLocal.withInitial(() -> {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException(missing);
        }
    });
    private static final int MAGIC = 0x44535201, WIDTH = 12;
    private final byte[] keys;
    private final Map<Integer, String> labels = new HashMap<>();

    static void init(AssetManager source) {
        assets = source;
    }

    private static String text(DataInputStream in) throws IOException {
        int n = in.readUnsignedShort();
        if (n > 1024)
            throw new IOException();
        byte[] raw = new byte[n];
        in.readFully(raw);
        return new String(raw, StandardCharsets.UTF_8);
    }

    private Retail(DataInputStream in, int n) throws IOException {
        keys = new byte[n * WIDTH];
        for (int i = 0; i < n; i++) {
            in.readFully(keys, i * WIDTH, WIDTH);
            String label = text(in);
            if (!label.isEmpty())
                labels.put(i, label);
        }
    }

    interface Seed {
        void add(String item, String system, String title);
    }

    /** The APK includes only labels for first use. These never contain download targets. */
    static synchronized void read(Seed seed) throws IOException {
        if (assets == null)
            throw new IOException();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(assets.open("archive-retail.gz"), 65536), 65536))) {
            int magic = in.readInt(), n = in.readInt(), count = in.readInt();
            if (magic != MAGIC || n <= 0 || n > 200000 || count <= 0 || count > 100000)
                throw new IOException();
            Retail ready = new Retail(in, n);
            data = ready;
            if (seed != null) {
                for (int i = 0; i < count; i++) {
                    String item = text(in), system = text(in), title = text(in);
                    if (SETS.getOrDefault(system, Collections.emptyList()).contains(item)
                            && !title.isEmpty() && title.length() <= 100)
                        seed.add(item, system, title);
                }
                if (in.read() != -1)
                    throw new IOException();
            }
        }
    }

    private static Retail get() {
        Retail ready = data;
        if (ready != null)
            return ready;
        synchronized (Retail.class) {
            if (data == null)
                try {
                    read(null);
                } catch (IOException missing) {
                    throw new IllegalStateException("Titellijst niet geladen.", missing);
                }
            return data;
        }
    }

    private int find(String code, String name) {
        String normal = Normalizer.normalize(name.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        StringBuilder text = new StringBuilder(code.length() + normal.length() + 1).append(code).append('\t');
        for (int j = 0; j < normal.length();) {
            int cp = normal.codePointAt(j);
            if (Character.isLetterOrDigit(cp))
                text.appendCodePoint(cp);
            j += Character.charCount(cp);
        }
        byte[] value = DIGEST.get().digest(text.toString().getBytes(StandardCharsets.UTF_8));
        int lo = 0, hi = keys.length / WIDTH - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1, diff = 0;
            for (int i = 0; i < WIDTH && diff == 0; i++)
                diff = (value[i] & 255) - (keys[mid * WIDTH + i] & 255);
            if (diff == 0)
                return mid;
            if (diff < 0)
                hi = mid - 1;
            else
                lo = mid + 1;
        }
        return -1;
    }

    static IaFile match(String code, IaFile file) {
        if (file == null || !ArchiveSets.accepts(code, file.collectionId, file.name))
            return null;
        // A word in a real title (for example Alpha or Prototype) is not an edition flag.
        int slash = file.name.lastIndexOf('/');
        int tag = file.title.indexOf('('), bracket = file.title.indexOf('[');
        if (bracket >= 0 && (tag < 0 || bracket < tag))
            tag = bracket;
        if (slash >= 0 && BAD.matcher(file.name.substring(0, slash + 1)).find()
                || tag >= 0 && BAD.matcher(file.title.substring(tag)).find())
            return null;
        Retail reference = get();
        int i = reference.find(code, file.title);
        if (i < 0)
            return null;
        String label = reference.labels.get(i);
        return label == null ? file : new IaFile(file.collectionId, file.name, label, file.bytes,
                file.md5, file.crc32, file.sha1);
    }
}
