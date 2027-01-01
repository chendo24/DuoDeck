package nl.duodeck;

import android.content.SharedPreferences;
import android.net.Uri;
import java.util.*;
import java.util.regex.Pattern;
import org.json.*;
import static nl.duodeck.Systems.*;

/** Only names of direct system directories. Never examine files or guess a
 * platform from a partial title (DS, 3DS and 3DO are different systems). */
final class FolderMatch {
    static final String KEY = "romFolderChoices", PENDING = "romFolderReview", CONFLICTS = "romFolderConflicts";

    static int pending(SharedPreferences prefs) {
        return prefs.contains("map." + ROOT) ? prefs.getInt(PENDING, 0) : 0;
    }

    static boolean needsChoice(SharedPreferences prefs, String code) {
        return prefs.contains("map." + ROOT) && !prefs.contains("map." + code)
                && prefs.getStringSet(CONFLICTS, Collections.emptySet()).contains(code);
    }
    private static final Pattern UNSAFE = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}]");
    private static final Pattern DECORATION = Pattern.compile("(?i)^(?:roms?|games?)[ _.-]+|[ _.-]+(?:roms?|games?)$");
    private static final Pattern MANUFACTURER = Pattern.compile("(?i)^(?:nintendo|sega|sony|microsoft|atari|nec|snk|commodore|bandai|philips)[ _.-]+");
    private static final Set<String> AUX = new HashSet<>(Arrays.asList("roms", "games", "android", "lostdir",
            "updatesendlcs", "updatesdlcs", "update", "updates", "addons", "dlc", "dlcs", "savestates",
            "bios", "boot", "media", "emulators", "screenshots", "downloadedmedia", "thumbnails",
            "download", "downloads", "documents", "dcim", "music", "movies", "pictures", "systemvolumeinformation"));

    static boolean safeName(String name) {
        return name != null && !name.isEmpty() && name.length() <= 128 && name.equals(name.trim())
                && !name.startsWith(".") && !name.endsWith(".") && !UNSAFE.matcher(name).find();
    }
    static boolean assignable(String name) {
        return safeName(name) && !AUX.contains(norm(name)) && !OwnedRoms.isNonGameDir(name);
    }

    /** Settings have scope only inside the exact selected root, never in exports. */
    static final class Choices {
        final Map<String,String> picked = new LinkedHashMap<>();
        final Set<String> skip = new LinkedHashSet<>();

        void assign(String code, String name) {
            if (!hasFolder(code) || !assignable(name)) throw new IllegalArgumentException();
            String system = folder(code);
            skip.remove(name);
            picked.values().removeIf(name::equals);
            picked.put(system, name);
        }
        void ignore(String name) {
            picked.values().removeIf(name::equals);
            if (skip.size() < 512) skip.add(name);
        }
        String encode(Uri tree) throws JSONException {
            return new JSONObject().put("tree", tree.toString()).put("chosen", new JSONObject(picked))
                    .put("skip", new JSONArray(skip)).toString();
        }
    }

    static Choices read(SharedPreferences prefs, Uri tree) {
        Choices c = new Choices();
        if (prefs == null || tree == null) return c;
        try {
            String text = prefs.getString(KEY, "");
            if (text.isEmpty()) return c;
            JSONObject src = new JSONObject(text);
            // Reopening Documents/ROMs directly after creating it via Documents
            // changes the permission URI, but not the volume or the logical directory.
            Uri old = Uri.parse(src.getString("tree"));
            Files.directory(old);
            Files.directory(tree);
            if (!Files.parentId(old).equals(Files.parentId(tree))) return c;
            JSONArray skips = src.getJSONArray("skip");
            for (int i = 0; i < Math.min(512, skips.length()); i++)
                if (assignable(skips.optString(i))) c.ignore(skips.optString(i));
            JSONObject chosen = src.getJSONObject("chosen");
            for (String code : all) {
                String name = chosen.optString(folder(code));
                if (hasFolder(code) && assignable(name)) c.assign(code, name);
            }
            return c;
        } catch (Exception bad) {
            return new Choices();
        }
    }

    private static final Pattern LETTERS = Pattern.compile("[^\\p{L}\\p{Nd}]");
    private static String key(String name) {
        // Preserve other alphabets. "DS 日本" is a user folder and needs a
        // decision, not an automatically recognized folder named just "DS".
        String raw = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD);
        return LETTERS.matcher(raw.toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private static final class Names {
        final List<String> systems;
        final Map<String,Set<String>> exact = new HashMap<>(), other = new HashMap<>();
        final Map<String,List<String>> codes = new LinkedHashMap<>();
        Names(List<String> systems) {
            this.systems = systems;
            for (String code : systems) {
                if (!hasFolder(code)) continue;
                String dir = folder(code);
                codes.computeIfAbsent(dir, k -> new ArrayList<>()).add(code);
                Systems p = entries.get(code);
                add(exact, dir, dir);
                for (String s : p.dirs) add(exact, s, dir);
                add(other, code, dir);
                add(other, p.label, dir);
                for (String s : p.folderHints) add(other, s, dir);
                add(other, code + " " + p.label, dir);
                add(other, p.label + " " + code, dir);
                for (String alias : p.dirs) {
                    add(other, p.label + " " + alias, dir);
                    add(other, alias + " " + p.label, dir);
                }
            }
        }
        void add(Map<String,Set<String>> map, String s, String dir) {
            if (s.startsWith("!") || key(s).isEmpty()) return;
            map.computeIfAbsent(key(s), k -> new LinkedHashSet<>()).add(dir);
        }
        Set<String> names(String name) {
            String raw = key(name);
            if (exact.containsKey(raw)) return exact.get(raw);
            if (other.containsKey(raw)) return other.get(raw);
            return Collections.emptySet();
        }
        String identify(String name) {
            String s = DECORATION.matcher(name).replaceAll("");
            Set<String> options = names(name);
            if (options.isEmpty()) options = names(s);
            if (options.isEmpty()) {
                // Only remove a manufacturer when it agrees with the console.
                String plain = MANUFACTURER.matcher(s).replaceFirst("");
                options = names(plain);
                if (!plain.equals(s) && options.size() == 1) {
                    String prefix = norm(s.substring(0, s.length() - plain.length()));
                    String dir = options.iterator().next();
                    String code = codes.get(dir).get(0);
                    Systems entry = entries.get(code);
                    boolean fits = (prefix.equals("nintendo") && Arrays.asList("gb","gbc","gba","nds","n3ds","gc","wii","wiiu","switch","nes","snes","n64","fds","virtualboy","n64dd","pokemini","satellaview").contains(dir))
                            || (prefix.equals("sony") && Arrays.asList("psx","ps2","ps3","ps4","psvita","psp").contains(dir))
                            || (prefix.equals("sega") && Arrays.asList("megadrive","mastersystem","gamegear","sg-1000","sega32x","megacd","saturn","dreamcast","model2","model3","naomi","naomi2").contains(dir))
                            || (prefix.equals("microsoft") && (dir.startsWith("xbox") || dir.startsWith("windows")))
                            || norm(entry.label).startsWith(prefix);
                    if (!fits) return "";
                }
            }
            return options.size() == 1 ? options.iterator().next() : "";
        }
    }

    private static volatile Names dictionary;
    private static Names names() {
        Names n = dictionary;
        if (n == null || n.systems != all) dictionary = n = new Names(all);
        return n;
    }

    /** Automatic assignments never displace a user choice. Multiple plausible
     * destinations stay visible for reading but cannot be used for writes. */
    static void resolve(Folders f, Choices choice) {
        Names n = names();
        f.known.clear();
        f.conflicts.clear();
        f.possible.clear();
        f.unassigned.clear();
        f.manual.clear();
        f.broken.clear();
        Set<String> invalid = new HashSet<>();
        for (String bad : f.ambiguous) {
            String dir = n.identify(bad);
            if (!dir.isEmpty() && n.exact.containsKey(key(bad))) invalid.add(dir);
        }
        List<String> ordered = new ArrayList<>(f.direct.values());
        ordered.sort(String.CASE_INSENSITIVE_ORDER);
        for (String name : ordered) {
            if (!assignable(name) || f.ambiguous.contains(name.toLowerCase(Locale.ROOT))) continue;
            String dir = n.identify(name);
            if (dir.isEmpty()) {
                for (Map.Entry<String,String> pair : choice.picked.entrySet())
                    if (name.equalsIgnoreCase(pair.getValue()) && n.codes.containsKey(pair.getKey())) {
                        dir = pair.getKey();
                        break;
                    }
            }
            if (dir.isEmpty()) {
                if (!choice.skip.contains(name)) f.unassigned.add(name);
                continue;
            }
            f.possible.computeIfAbsent(dir, k -> new ArrayList<>()).add(name);
        }
        for (Map.Entry<String,List<String>> group : n.codes.entrySet()) {
            String dir = group.getKey();
            List<String> options = f.possible.getOrDefault(dir, Collections.emptyList());
            String selected = choice.picked.get(dir);
            String found = selected == null ? null : f.direct.get(selected.toLowerCase(Locale.ROOT));
            if (invalid.contains(dir)) {
                f.broken.add(dir);
                f.conflicts.addAll(group.getValue());
                continue;
            }
            if (found != null && options.contains(found)) {
                f.manual.add(dir);
            } else if (options.size() > 1 || selected != null) {
                f.conflicts.addAll(group.getValue());
                continue;
            } else if (options.size() == 1) {
                found = options.get(0);
            } else continue;
            for (String code : group.getValue()) f.known.put(code, found);
        }
    }

    static List<String> directories() {
        return new ArrayList<>(names().codes.keySet());
    }
    static String code(String dir) { return names().codes.get(dir).get(0); }
    static String recognized(String name) { return names().identify(name); }

    /** A complete alias inside a longer name may help the user find a
     * system. It never grants permission to use a folder for a download. */
    static String suggestion(String name) {
        String[] parts = name.split("[^\\p{L}\\p{Nd}]+");
        if (parts.length < 2 || parts.length > 10) return "";
        String candidate = "";
        for (int i = 0; i < parts.length;) {
            int end = parts.length;
            String found = "";
            for (; end > i; end--) {
                String phrase = String.join(" ", Arrays.copyOfRange(parts, i, end));
                if (phrase.length() < 3) break;
                found = recognized(phrase);
                if (!found.isEmpty()) break;
            }
            if (found.isEmpty()) { i++; continue; }
            if (!candidate.isEmpty() && !candidate.equals(found)) return "";
            candidate = found;
            i = end;
        }
        return candidate.isEmpty() ? "" : code(candidate);
    }

    static boolean authorized(SharedPreferences prefs, String code, String name) {
        if (!hasFolder(code) || !assignable(name)) return false;
        String dir = recognized(name);
        if (!dir.isEmpty()) return dir.equals(folder(code));
        String root = prefs.getString("map." + ROOT, null);
        return root != null && name.equalsIgnoreCase(read(prefs, Uri.parse(root)).picked.get(folder(code)));
    }
}
