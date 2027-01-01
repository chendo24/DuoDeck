package nl.duodeck;

import android.content.Context;
import android.net.Uri;
import android.os.StatFs;
import android.provider.DocumentsContract;
import static nl.duodeck.Net.*;

/** Peak space at the time of download. An archive lives in the app's cache
 * until its selected output has safely reached SAF, even with "keep ZIP".
 * The exact selected output is checked again by Archives and the SAF writer. */
final class StorageBudget {
    static final String CACHE = "Te weinig interne opslagruimte voor het tijdelijke bestand.";
    static final String TARGET = "Te weinig opslagruimte in de gekozen ROM-map.";
    static final String SHARED = "Te weinig opslagruimte voor tijdelijk bestand en spel samen.";

    private StorageBudget() {}

    /** A read-only view for rendering. Query SAF on the inventory worker once
     * per volume. An unreadable SD card must never show internal free space. */
    static final class Volume {
        final long free;
        final boolean shared;
        Volume(long free, boolean shared) { this.free = free; this.shared = shared; }

        String label() {
            return free < 0 ? "" : (free == 0 ? "0 B" : Main.maat(free)) + " vrij";
        }
    }

    static final class Snapshot {
        final Volume root;
        final long cache;
        final java.util.Map<String,Volume> custom;
        Snapshot(Volume root, long cache, java.util.Map<String,Volume> custom) {
            this.root = root;
            this.cache = cache;
            this.custom = custom;
        }

        Volume forGame(Catalog.Game game) {
            return game == null ? root : custom.getOrDefault(game.system, root);
        }

        String warning(Catalog.Game game) {
            if (game == null || game.bytes <= 0) return "";
            String ext = Systems.ext(game.file);
            boolean archive = "zip".equals(ext) || "7z".equals(ext);
            Volume target = forGame(game);
            if (archive && cache >= 0 && cache < game.bytes)
                return CACHE;
            // Keep the estimate separate from the hard preflight. Even an
            // archive kept as-is is copied from private staging into SAF.
            long needed = archive && target.shared
                    ? (long) (game.bytes * 2.15) : (long) (game.bytes * 1.10);
            needed = Math.max(needed, Math.min(Long.MAX_VALUE - (64L << 20), game.bytes) + (64L << 20));
            return target.free < 0 || target.free >= needed ? ""
                    : "Weinig opslag: ~" + Main.maat(needed) + " nodig · nog " + target.label();
        }
    }

    static Snapshot empty() {
        return new Snapshot(new Volume(-1, true), -1, java.util.Collections.emptyMap());
    }

    static Snapshot snapshot(Context app, android.content.SharedPreferences prefs) {
        long cache = internal(app);
        java.util.Map<String,Volume> custom = new java.util.HashMap<>();
        java.util.Map<String,Volume> volumes = new java.util.HashMap<>();
        for (java.util.Map.Entry<String,?> entry : prefs.getAll().entrySet()) {
            if (!entry.getKey().startsWith("map.") || !(entry.getValue() instanceof String))
                continue;
            String system = entry.getKey().substring(4);
            try {
                Uri tree = Uri.parse((String) entry.getValue());
                String id = DocumentsContract.getTreeDocumentId(tree).split(":", 2)[0];
                String key = tree.getAuthority() + "/" + id;
                Volume vol = volumes.get(key);
                if (vol == null) {
                    vol = new Volume(Files.available(app.getContentResolver(), tree), shared(tree));
                    volumes.put(key, vol);
                }
                custom.put(system, vol);
            } catch (RuntimeException invalid) {
                custom.put(system, new Volume(-1, false));
            }
        }
        Volume root = custom.getOrDefault(Systems.ROOT, new Volume(cache, true));
        return new Snapshot(root, cache, java.util.Collections.unmodifiableMap(custom));
    }

    static boolean shared(Uri tree) {
        try {
            String id = DocumentsContract.getTreeDocumentId(tree);
            return "primary".equalsIgnoreCase(id.split(":", 2)[0]);
        } catch (RuntimeException unknown) {
            return true;
        }
    }

    static long internal(Context app) {
        try {
            return new StatFs(app.getCacheDir().getAbsolutePath()).getAvailableBytes();
        } catch (RuntimeException ignored) {
            return -1L;
        }
    }

    static void check(long cacheFree, long targetFree, boolean shared, long temporary, long output)
            throws Problem {
        long staging = Math.max(0, temporary), target = Math.max(0, output);
        require(cacheFree < 0 || cacheFree >= staging, CACHE);
        require(targetFree < 0 || targetFree >= target, TARGET);
        if (shared && staging > 0 && target > 0) {
            long free = targetFree < 0 ? cacheFree : cacheFree < 0 ? targetFree : Math.min(cacheFree, targetFree);
            require(free < 0 || free - staging >= target, SHARED);
        }
    }

    /** The archive size is a planning estimate, not the uncompressed size.
     * Never multiply by an arbitrary compression ratio or count reused bytes twice. */
    static void before(Context app, Uri tree, String name, long bytes, long reused, boolean staged)
            throws Exception {
        if (bytes <= 0)
            return;
        String ext = Systems.ext(name);
        boolean zip = "zip".equals(ext), seven = "7z".equals(ext);
        if (zip) require(bytes <= Archives.LIMIT, "ZIP groter dan 8 GiB.");
        if (seven) require(bytes <= Archives.TOTAL, "7Z groter dan 8 GiB.");
        long temporary = zip || seven || staged ? bytes - Math.max(0L, Math.min(bytes, reused)) : 0L;
        check(internal(app), Files.available(app.getContentResolver(), tree), shared(tree), temporary, bytes);
    }
}
