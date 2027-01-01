package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Button;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/**
 * Translates presentation text only. Menu identities and controller actions stay in the app's original
 * language. No game names, credentials, search terms or paths are stored or sent to a translation service.
 * Labels and the text surrounding a count are shared by the canvas, native views and notifications.
 */
final class T {
    static final String KEY = "uiLanguage";
    static final String[] CODES = {
        "nl", "en", "cs", "da", "de", "es", "fi", "fr", "hu", "id", "it",
        "pl", "pt-BR", "sv", "tr", "vi", "ru", "uk", "th", "ko", "zh-Hans", "ja"
    };
    static final String[] NAMES = {
        "Nederlands", "English", "Čeština", "Dansk", "Deutsch", "Español", "Suomi", "Français",
        "Magyar", "Bahasa Indonesia", "Italiano", "Polski", "Português (Brasil)", "Svenska", "Türkçe",
        "Tiếng Việt", "Русский", "Українська", "ไทย", "한국어", "简体中文", "日本語"
    };
    private static final String[] LABELS = {
        "Nederlands", "Engels", "Tsjechisch", "Deens", "Duits", "Spaans", "Fins", "Frans",
        "Hongaars", "Indonesisch", "Italiaans", "Pools", "Portugees (Brazilië)", "Zweeds", "Turks",
        "Vietnamees", "Russisch", "Oekraïens", "Thais", "Koreaans", "Chinees", "Japans"
    };
    private static final Pattern SPACE = Pattern.compile("[ \\t\\x{00a0}]{2,}|[\\t\\x{00a0}]");
    private static final Pattern BREAK = Pattern.compile(" +[·›•] +|\\t+");
    private static final String EDGE = " ·•›‹✅✓—–-…:↻→←+∙✔︎▪▾▲▼!⌄▶★☆＋";
    private static final T DUTCH = new T(0);
    private static volatile T current = DUTCH;
    private static volatile boolean initialized;
    final int index;
    final Locale locale;
    final Map<String, String> labels = new HashMap<>();
    // Index phrases by the first word. Longer labels win over shorter ones in compound status lines.
    private final Map<String, List<String>> phrases = new HashMap<>();

    private T(int i) {
        index = i;
        locale = Locale.forLanguageTag(CODES[i]);
    }
    static int index(String tag) {
        for (int i = 0; i < CODES.length; i++)
            if (CODES[i].equals(tag))
                return i;
        return -1;
    }
    static String name() {
        return NAMES[current.index];
    }
    static String code() {
        return CODES[current.index];
    }
    static Locale locale() {
        return current.locale;
    }
    static boolean dutch() {
        return current == DUTCH;
    }
    static void start(Context c) {
        if (!initialized)
            init(c, c.getSharedPreferences("deck", 0));
    }
    static synchronized void init(Context c, SharedPreferences prefs) {
        int i = index(prefs.getString(KEY, "nl"));
        if (!load(c, Math.max(0, i)))
            current = DUTCH;
        initialized = true;
    }
    static synchronized boolean load(Context c, int i) {
        if (i < 0 || i >= CODES.length)
            return false;
        if (current.index == i)
            return true;
        T t = DUTCH;
        if (i != 0) {
            t = new T(i);
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    c.getAssets().open("lang/" + CODES[i] + ".tsv"), StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null;) {
                    int split = line.indexOf('\t');
                    if (split <= 0 || split == line.length() - 1)
                        return false;
                    String key = line.substring(0, split);
                    if (t.labels.put(key, line.substring(split + 1)) != null)
                        return false;
                    if (!key.startsWith("#"))
                        t.phrases.computeIfAbsent(word(key, 0), k -> new ArrayList<>()).add(key);
                }
                if (!t.labels.containsKey("Taal") || !t.labels.containsKey("Terug"))
                    return false;
                for (List<String> keys : t.phrases.values())
                    keys.sort((a, b) -> b.length() - a.length());
            } catch (IOException e) {
                return false;
            }
        }
        current = t;
        return true;
    }

    /** The native name stays readable even when the previous choice was accidental. */
    static void choose(Main m) {
        List<String> options = new ArrayList<>();
        for (int i = 0; i < CODES.length; i++) {
            String label = ui(LABELS[i]);
            options.add(NAMES[i] + (i == current.index ? "   ·   Actief" : "")
                    + (label.equalsIgnoreCase(NAMES[i]) ? "" : "\n" + LABELS[i]));
        }
        m.nav.beginBij(current.index);
        m.page("Taal", options, Collections.emptySet(), i -> {
            if (i != current.index) {
                if (!load(m, i)) {
                    m.toast("Taalbestand ontbreekt.");
                    return;
                }
                m.prefs.edit().putString(KEY, CODES[i]).apply();
                changed(m);
            }
            m.terug(m.current);
        }, () -> choose(m));
    }
    static void changed(Main m) {
        Papier.versie++;
        if (m.primary != null) {
            m.primary.relabel();
            m.primary.rebuild();
        }
        if (m.second != null) {
            m.second.relabel();
            m.second.rebuild();
        }
        Transfer.ensureChannels(m);
    }
    /** The shorter name is only drawn when the full label does not fit the bottom bar. */
    static String compact(String s) {
        T t = current;
        if (t == DUTCH)
            return s.equals("Instellingen") ? "Instellen" : s;
        String shortForm = t.labels.get("#" + s);
        return shortForm == null ? ui(s) : shortForm;
    }
    static String folderDetail(String page, String action, String details) {
        if (page != null && page.startsWith(QuickFolders.WHAT + "   ·")
                && !action.equals(RomSetup.SKIP) && !action.equals(QuickFolders.LATER)) return details;
        if (page != null && page.startsWith(QuickFolders.WHICH + "   ·")
                && action.equals("Eigen map loskoppelen")) return details;
        return ui(details);
    }
    static String title(String page, String text) {
        // A real directory named, for example, "Taal" must not change its
        // spelling just because the store is currently displayed in English.
        if (page != null && (page.equals(QuickFolders.WHICH) || page.startsWith(QuickFolders.WHICH + "   ·"))
                && !text.equals(QuickFolders.LATER) && !text.equals(QuickFolders.AGAIN)
                && !text.equals("Eigen map loskoppelen")) return text;
        if (!"Taal".equals(page))
            return ui(text);
        int i = text.indexOf('·');
        return i < 0 ? text : text.substring(0, i) + "· " + ui("Actief");
    }
    static String languageCode(String name) {
        for (int i = 0; i < NAMES.length; i++)
            if (name.equals(NAMES[i]))
                return CODES[i].substring(0, 2).toUpperCase(Locale.ROOT);
        return "";
    }

    /** Button text is localized after the dialog is built. Keep its action independent of that text. */
    static String action(Button button) {
        Object tag = button.getTag();
        return tag instanceof Action ? ((Action) tag).label : button.getText().toString();
    }
    private static final class Action {
        final String label;
        Action(String s) { label = s; }
    }
    static void button(Button button) {
        String label = action(button);
        if (button.getTag() == null)
            button.setTag(new Action(label));
        button.setText(ui(label));
    }
    static String ui(String s) {
        T t = current;
        if (t == DUTCH || s == null || s.isEmpty())
            return s;
        return t.translate(s);
    }
    /** Status lines are separate from action labels. Keep the queue's original phase for all logic. */
    static String phase(String s) {
        if (dutch() || s == null)
            return s;
        if (s.equals("Uitpakken") || s.startsWith("Uitpakken "))
            return ui("Bezig met uitpakken") + ui(s.substring("Uitpakken".length()));
        if (s.equals("Opslaan") || s.startsWith("Opslaan "))
            return ui("Aan het opslaan") + ui(s.substring("Opslaan".length()));
        return ui(s);
    }
    private String translate(String s) {
        // One URL, path or selected file on a line must not suppress the other lines of a dialog.
        if (s.indexOf('\n') >= 0 && s.length() <= 8192) {
            String[] lines = s.split("\n", -1);
            for (int i = 0; i < lines.length; i++)
                lines[i] = line(lines[i]);
            return String.join("\n", lines);
        }
        return line(s);
    }
    private String line(String s) {
        String label = labels.get(s);
        if (label != null)
            return label;
        if (s.length() < 2 || s.length() > 8192 || s.contains("://"))
            return s;
        // The text after a completion label is the literal game title or saved filename.
        // In particular a title such as "Spel van de Sterren" must not become "Game of the Sterren".
        if (s.startsWith("Update opgeslagen ✓") || s.startsWith("DLC opgeslagen ✓") || s.startsWith("Opgeslagen ✓")) {
            int divider = s.indexOf('·');
            if (divider >= 0)
                return fragment(s.substring(0, divider)) + s.substring(divider);
        }
        // Exact labels were checked above. A single number, platform code or unknown word is data.
        int plain = 0;
        while (plain < s.length() && Character.isLetterOrDigit(s.charAt(plain)))
            plain++;
        if (plain == s.length())
            return s;
        // A whole contextual sentence is preferable to its separate fragments.
        if (s.indexOf('\t') < 0) {
            label = labels.get(normalize(s));
            if (label != null)
                return label;
        }
        Matcher m = BREAK.matcher(s);
        int start = 0;
        StringBuilder out = new StringBuilder(s.length() + 16);
        boolean path = false;
        while (m.find()) {
            String part = s.substring(start, m.start());
            String sep = m.group();
            // The folder name is literal even if it is also a label in the selected language.
            boolean directory = sep.indexOf('›') >= 0 && part.trim().equals(Addons.ROOT_ADDONS_DIR);
            out.append(path || directory ? part : fragment(part));
            out.append(sep);
            if (sep.indexOf('›') >= 0) {
                path = path || part.endsWith("Interne opslag") || part.startsWith("SD ")
                        || part.equals("ROMs") || directory;
            } else if (path) {
                // A folder may itself contain a middle dot. Never translate such a name.
                path = s.indexOf(" › ", m.end()) >= 0;
            }
            start = m.end();
        }
        String last = s.substring(start);
        return out.append(path ? last : fragment(last)).toString();
    }
    private static String normalize(String s) {
        return s.contains("  ") || s.indexOf('\t') >= 0 || s.indexOf('\u00a0') >= 0
                ? SPACE.matcher(s).replaceAll(" ") : s;
    }
    private static String word(String s, int start) {
        int end = start + 1;
        while (end < s.length() && Character.isLetterOrDigit(s.charAt(end)))
            end++;
        return s.substring(start, end);
    }
    private static boolean edge(char c) {
        return Character.isWhitespace(c) || EDGE.indexOf(c) >= 0;
    }
    private String fragment(String s) {
        if (s.isEmpty())
            return s;
        String exact = labels.get(s);
        if (exact != null)
            return exact;
        int left = 0, right = s.length();
        while (left < right && edge(s.charAt(left))) left++;
        while (right > left && edge(s.charAt(right - 1))) right--;
        if (left == right)
            return s;
        String inner = s.substring(left, right);
        // Keep the original file spelling (including spaces, region and version tags).
        if (inner.indexOf('/') >= 0 && inner.indexOf(' ') < 0 || fileName(inner))
            return s;
        String normalized = normalize(inner);
        String value = labels.get(normalized);
        if (value == null)
            value = compound(inner);
        return value.equals(inner) ? s : s.substring(0, left) + value + s.substring(right);
    }
    private static boolean fileName(String s) {
        int dot = s.lastIndexOf('.');
        if (dot <= 0 || dot + 1 == s.length() || s.length() - dot > 7 || !Character.isLetter(s.charAt(dot + 1)))
            return false;
        for (int i = dot + 2; i < s.length(); i++)
            if (!Character.isLetterOrDigit(s.charAt(i)))
                return false;
        return true;
    }
    /** Counts, status prefixes, versions and trailing units. Unknown data passes through verbatim. */
    private String compound(String s) {
        StringBuilder result = null;
        int start = 0, i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (i > 0 && Character.isLetterOrDigit(s.charAt(i - 1)) && Character.isLetterOrDigit(c)) {
                i++;
                continue;
            }
            List<String> options = phrases.get(word(s, i));
            String match = null;
            if (options != null)
                for (String key : options) {
                    int end = i + key.length();
                    if (end <= s.length() && s.startsWith(key, i)
                            && (end == s.length() || !Character.isLetterOrDigit(s.charAt(end))
                            || !Character.isLetterOrDigit(key.charAt(key.length() - 1)))) {
                        match = key;
                        break;
                    }
                }
            if (match == null) {
                i++;
                continue;
            }
            if (result == null)
                result = new StringBuilder(s.length() + 12);
            result.append(s, start, i).append(labels.get(match));
            i += match.length();
            start = i;
        }
        return result == null ? s : result.append(s, start, s.length()).toString();
    }
}
