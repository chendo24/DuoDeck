package nl.duodeck;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/**
 * Source-neutral URL, HTML entity, filename, size and query normalization helpers.
 * Shared across all built-in and custom ROM sources so adapters stay decoupled from each other.
 */
final class RomText {
    private static final Pattern HAAKJES = Pattern.compile("\\([^()]*\\)|\\[[^\\[\\]]*\\]");
    private static final Pattern ENTITY = Pattern.compile("&(#[xX][0-9a-fA-F]{1,6}|#[0-9]{1,7}|[a-zA-Z]{2,16});");
    private static final Pattern SIZE_PAT = Pattern.compile(
            "(?i)([0-9]+(?:[.,][0-9]+)?)\\s*(bytes?|[kmgt]i?b|[kmgt])\\b");

    private RomText() {
    }

    static String enc(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return "";
        }
    }

    static String form(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    static String encodePath(String path) {
        if (path == null || path.isEmpty())
            return "";
        StringBuilder out = new StringBuilder();
        for (String part : path.split("/", -1)) {
            if (out.length() > 0)
                out.append('/');
            out.append(enc(part));
        }
        return out.toString();
    }

    /** Single-pass HTML entity decoder (prevents &amp;lt; double-decoding). */
    static String unescape(String raw) {
        if (raw == null || raw.indexOf('&') < 0)
            return raw == null ? "" : raw;
        Matcher m = ENTITY.matcher(raw);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String name = m.group(1), value;
            switch (name.toLowerCase(Locale.ROOT)) {
                case "amp": value = "&"; break;
                case "lt": value = "<"; break;
                case "gt": value = ">"; break;
                case "quot": value = "\""; break;
                case "apos": value = "'"; break;
                case "nbsp": value = " "; break;
                case "ndash": value = "–"; break;
                case "mdash": value = "—"; break;
                case "rsquo": case "lsquo": value = "'"; break;
                case "rdquo": case "ldquo": value = "\""; break;
                case "hellip": value = "…"; break;
                case "eacute": value = "é"; break;
                case "egrave": value = "è"; break;
                case "ecirc": value = "ê"; break;
                case "uuml": value = "ü"; break;
                case "ouml": value = "ö"; break;
                case "auml": value = "ä"; break;
                case "ntilde": value = "ñ"; break;
                case "ccedil": value = "ç"; break;
                case "aacute": value = "á"; break;
                case "iacute": value = "í"; break;
                case "oacute": value = "ó"; break;
                case "uacute": value = "ú"; break;
                case "trade": value = "™"; break;
                case "reg": value = "®"; break;
                case "copy": value = "©"; break;
                case "times": value = "×"; break;
                case "middot": value = "·"; break;
                default:
                    value = m.group();
                    try {
                        int code = name.matches("(?i)#x[0-9a-f]+")
                                ? Integer.parseInt(name.substring(2), 16)
                                : name.startsWith("#") ? Integer.parseInt(name.substring(1)) : -1;
                        if (code >= 32 && code <= 0x10ffff && (code < 0xd800 || code > 0xdfff))
                            value = new String(Character.toChars(code));
                    } catch (NumberFormatException ignored) {
                    }
            }
            m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }

    static String stripTags(String html) {
        if (html == null)
            return "";
        String s = html.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?s)<[^>]+>", " ");
        return unescape(s).replaceAll("\\s+", " ").trim();
    }

    static String title(String raw) {
        if (raw == null)
            return "";
        String plain = unescape(raw.replaceAll("(?s)<[^>]*>", "")).replaceAll("\\s+", " ").trim();
        return Catalog.clean(plain, 100);
    }

    static String plain(String raw) {
        if (raw == null)
            return "";
        return unescape(raw.replaceAll("(?s)<[^>]*>", " ")).replaceAll("\\s+", " ").trim();
    }

    /** Accent-folded search terms without parenthesized/bracketed tags, capped at 80 chars. */
    static String query(String raw) {
        if (raw == null)
            return "";
        String terms = Catalog.searchText(HAAKJES.matcher(raw).replaceAll(" "));
        return terms.length() <= 80 ? terms : terms.substring(0, 80).trim();
    }

    static String encodePathSpaces(String url) {
        if (url == null)
            return "";
        String s = unescape(url).trim();
        if (s.isEmpty())
            return "";
        int schemeEnd = s.indexOf("://");
        int pathStart = schemeEnd >= 0 ? s.indexOf('/', schemeEnd + 3) : 0;
        if (pathStart < 0)
            return s;
        int qIdx = s.indexOf('?', pathStart);
        int end = qIdx >= 0 ? qIdx : s.length();
        String prefix = s.substring(0, pathStart);
        String path = s.substring(pathStart, end);
        String suffix = end < s.length() ? s.substring(end) : "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        out.append(prefix);
        for (int i = 0; i < path.length(); i++) {
            char ch = path.charAt(i);
            if (ch == '%' && i + 2 < path.length()
                    && Character.digit(path.charAt(i + 1), 16) >= 0
                    && Character.digit(path.charAt(i + 2), 16) >= 0) {
                out.append(ch).append(path.charAt(i + 1)).append(path.charAt(i + 2));
                i += 2;
                continue;
            }
            if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')
                    || ch == '/' || ch == '-' || ch == '_' || ch == '.' || ch == '~'
                    || ch == '!' || ch == '$' || ch == '&' || ch == '(' || ch == ')'
                    || ch == '*' || ch == '+' || ch == ',' || ch == ';' || ch == '='
                    || ch == ':' || ch == '@') {
                out.append(ch);
            } else {
                byte[] utf8 = String.valueOf(ch).getBytes(StandardCharsets.UTF_8);
                for (byte b : utf8)
                    out.append(String.format(Locale.ROOT, "%%%02X", b & 0xff));
            }
        }
        if (!suffix.isEmpty())
            out.append(suffix.replace(" ", "%20").replace("#", "%23"));
        return out.toString();
    }

    private static final Pattern UNSAFE_NAME = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}\\p{Cf}]+");
    static String sanitizeFileName(String raw) {
        try {
            if (raw == null || raw.isEmpty())
                return "";
            String cleaned = UNSAFE_NAME.matcher(raw).replaceAll("_").trim();
            while (cleaned.startsWith(".") || cleaned.startsWith("_"))
                cleaned = cleaned.substring(1).trim();
            while (cleaned.endsWith("."))
                cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
            if (cleaned.length() > 148) {
                int dot = cleaned.lastIndexOf('.');
                if (dot > 0 && cleaned.length() - dot <= 8)
                    cleaned = cleaned.substring(0, 148 - (cleaned.length() - dot)) + cleaned.substring(dot);
                else
                    cleaned = cleaned.substring(0, 148);
            }
            return cleaned.isEmpty() ? "" : Files.safe(cleaned);
        } catch (Exception ignored) {
            return "";
        }
    }

    static String safeFileFromUrl(String url) {
        try {
            if (url == null)
                return "";
            String cleanUrl = url;
            int cut = cleanUrl.indexOf('#');
            if (cut >= 0) cleanUrl = cleanUrl.substring(0, cut);
            cut = cleanUrl.indexOf('?');
            if (cut >= 0) cleanUrl = cleanUrl.substring(0, cut);
            int slash = cleanUrl.lastIndexOf('/');
            if (slash <= 0 || slash + 1 >= cleanUrl.length())
                return "";
            return sanitizeFileName(android.net.Uri.decode(cleanUrl.substring(slash + 1)));
        } catch (Exception ignored) {
            return "";
        }
    }

    static long parseSize(String text) {
        if (text == null)
            return 0;
        Matcher m = SIZE_PAT.matcher(text);
        if (!m.find())
            return 0;
        try {
            double n = Double.parseDouble(m.group(1).replace(',', '.'));
            String u = m.group(2).toLowerCase(Locale.ROOT);
            double mult = u.startsWith("t") ? 1024d * 1024 * 1024 * 1024
                    : u.startsWith("g") ? 1024d * 1024 * 1024
                    : u.startsWith("m") ? 1024d * 1024
                    : u.startsWith("k") ? 1024d : 1d;
            long bytes = (long) (n * mult);
            return bytes > 0 && bytes <= Files.MAX ? bytes : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    static String niceSlug(String raw) {
        if (raw == null || raw.isEmpty())
            return "";
        String[] parts = raw.split("[-_]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty())
                continue;
            if (sb.length() > 0)
                sb.append(' ');
            if (p.equalsIgnoreCase("rpg") || p.equalsIgnoreCase("fps") || p.equalsIgnoreCase("mmo"))
                sb.append(p.toUpperCase(Locale.ROOT));
            else
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }
}
