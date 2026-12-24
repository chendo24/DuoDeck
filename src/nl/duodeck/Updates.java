package nl.duodeck;
import static nl.duodeck.Net.*;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import java.io.*;
import java.net.URI;
import java.util.*;
import org.json.*;

/** Dedicated application update path. No catalog inputs, TorBox keys or ROM storage. */
final class Updates {
    static final String REPO = "chendo24/DuoDeck", API = "https://api.github.com/repos/" + REPO;
    static final String KEY = "release@api.github.com", APK = "DuoShop.apk", LEGACY_APK = "DuoDeck.apk";
    static final String MANUAL = "https://github.com/" + REPO + "/releases/latest";
    static final String TOKEN = "https://github.com/settings/personal-access-tokens/"
                                + "new?name=DuoShop%20OTA&target_name=chendo24&contents=read";
    static final int CAP = 48 * MB;
    static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }
    static void owner(JSONObject j) throws Exception {
        JSONObject o = j.getJSONObject("owner");
        require(j.getLong("id") == 1507707308L && REPO.equals(j.getString("full_name"))
                        && o.getLong("id") == 29347681 && "chendo24".equals(o.getString("login")),
                "Geen toegang tot de juiste repository.");
    }
    static String formatNotes(String raw) {
        if (raw == null || raw.isEmpty())
            return "";
        String norm = raw.replace("\r\n", "\n").replace('\r', '\n');
        StringBuilder out = new StringBuilder();
        int shown = 0;
        boolean prevHeading = false;
        for (String line : norm.split("\n")) {
            String s = line.replaceAll("[\\p{Cntrl}]+", " ").trim();
            if (s.isEmpty())
                continue;
            boolean heading = s.startsWith("#");
            s = s.replaceFirst("^#{1,6}\\s*", "").replaceFirst("^>\\s*", "");
            s = s.replace("**", "").replace("__", "").replace("`", "").replace("\\", "");
            s = s.replaceAll("\\*([^\\s*][^*]*?[^\\s*])\\*", "$1");
            s = s.replaceAll("\\s+", " ").trim();
            if (s.isEmpty())
                continue;
            if (!heading && (s.startsWith("- ") || s.startsWith("* ") || s.startsWith("• ")))
                s = "• " + s.substring(2).trim();
            if (out.length() > 0)
                out.append(prevHeading ? "\n\n" : "\n");
            if (out.length() + s.length() > 680) {
                int room = Math.max(0, 678 - out.length());
                if (room > 20)
                    out.append(s, 0, Math.min(s.length(), room)).append("…");
                else if (out.length() > 0 && out.charAt(out.length() - 1) != '…')
                    out.append("…");
                break;
            }
            out.append(s);
            prevHeading = heading;
            shown++;
            if (shown >= 8) {
                out.append("\n…");
                break;
            }
        }
        return out.toString().trim();
    }
    static class Release {
        String tag, notes;
        JSONObject apk, checksum;
        Release(JSONObject j) throws Exception {
            tag = j.getString("tag_name");
            require(!j.getBoolean("draft") && !j.getBoolean("prerelease")
                            && tag.matches("v[0-9]{1,5}(\\.[0-9]{1,5}){1,3}"),
                    "Geen stabiele release.");
            notes = formatNotes(j.optString("body", ""));
            JSONArray assets = j.getJSONArray("assets");
            JSONObject legacyApk = null, legacySum = null;
            for (int n = 0; n < assets.length(); n++) {
                JSONObject a = assets.getJSONObject(n);
                String nm = a.optString("name");
                if (APK.equals(nm)) {
                    require(apk == null, "Dubbele APK.");
                    apk = a;
                } else if ((APK + ".sha256").equals(nm)) {
                    require(checksum == null, "Dubbele controlesom.");
                    checksum = a;
                } else if (LEGACY_APK.equals(nm)) {
                    require(legacyApk == null, "Dubbele APK.");
                    legacyApk = a;
                } else if ((LEGACY_APK + ".sha256").equals(nm)) {
                    require(legacySum == null, "Dubbele controlesom.");
                    legacySum = a;
                }
            }
            if ((apk == null || checksum == null) && legacyApk != null && legacySum != null) {
                apk = legacyApk;
                checksum = legacySum;
            }
            require(apk != null && checksum != null, "Onvolledige release.");
            for (JSONObject a : new JSONObject[] {apk, checksum}) {
                long id = a.getLong("id");
                require(id > 0 && a.getLong("size") > 0 && a.getLong("size") <= (a == apk ? CAP : 256)
                                && "uploaded".equals(a.getString("state"))
                                && (API + "/releases/assets/" + id).equals(a.getString("url")),
                        "Onveilige releaseverwijzing.");
            }
        }
        boolean newer(String installed) {
            if (installed == null || !installed.matches("[0-9]{1,9}(\\.[0-9]{1,9})*(-.*)?"))
                return false;
            try {
                String[] a = tag.substring(1).split("\\."), b = installed.split("-", 2)[0].split("\\.");
                int len = Math.max(a.length, b.length);
                for (int i = 0; i < len; i++) {
                    int x = i < a.length ? Integer.parseInt(a[i]) : 0,
                        y = i < b.length ? Integer.parseInt(b[i]) : 0;
                    if (x != y)
                        return x > y;
                }
                return installed.contains("-");
            } catch (NumberFormatException e) {
                return false;
            }
        }
    }
    static URI redirect(String link, String token) throws Exception {
        URI u = https(link);
        require("release-assets.githubusercontent.com".equals(u.getRawAuthority())
                        && u.getRawPath().matches(
                                "/github-production-release-asset/1507707308/[A-Fa-f0-9-]{36}")
                        && u.getQuery() != null
                        && (token == null || token.isEmpty() || !containsSecret(link, token)),
                "Onbekende GitHub-downloadserver. Update gestopt.");
        return u;
    }
    static byte[] readAsset(Reply r, JSONObject a) throws Exception {
        int size = a.getInt("size");
        require(r.status == 200 && (r.size < 0 || r.size == size) && !r.type.contains("html"),
                "GitHub-download geweigerd.");
        byte[] b = read(r.in, size);
        require(b.length == size
                        && (a.isNull("digest")
                                || ("sha256:" + Media.digest(b)).equalsIgnoreCase(a.optString("digest"))),
                "Onvolledig of gewijzigd releasebestand.");
        return b;
    }
    static byte[] asset(Net net, String token, JSONObject a) throws Exception {
        long id = a.getLong("id");
        require(id > 0, "Onbekend bestand.");
        URI target;
        try (Reply r = net.transport.send(https(API + "/releases/assets/" + id), token, null, null)) {
            if (r.status == 200)
                return readAsset(r, a);
            require(r.status == 302 && r.location != null, "GitHub-download geweigerd.");
            target = redirect(r.location, token);
        }
        try (Reply r = net.transport.send(target, null, null, null)) {
            return readAsset(r, a);
        }
    }
    static JSONObject data(Net net, String token, boolean release) throws Exception {
        try (Reply r = net.transport.send(
                     https(API + (release ? "/releases/latest" : "")), token, null, null)) {
            if (r.status == 403 || r.status == 429)
                throw new Problem(token == null || token.isEmpty()
                                ? "GitHub-limiet bereikt. Probeer later opnieuw of stel een optioneel token in."
                                : "Controleer je GitHub-token of probeer later opnieuw.");
            require(r.status == 200 && r.type.equals("application/json"),
                    token == null || token.isEmpty()
                            ? "Kan updates op GitHub nu niet ophalen. Probeer later opnieuw."
                            : "Controleer je GitHub-token en toegang tot DuoShop.");
            return new JSONObject(new String(read(r.in, MB), "UTF-8"));
        }
    }
    static String token(Main m) throws Exception {
        String token = m.vault.get(KEY);
        if (token == null || token.isEmpty())
            return null;
        require(!token.equals(m.vault.get(Vault.ACCOUNT)), "Stel een los GitHub-token in.");
        return token;
    }
    static Release latest(Net net, String token) throws Exception {
        owner(data(net, token, false));
        return new Release(data(net, token, true));
    }
    static byte[] download(Net net, String token, Release rel) throws Exception {
        owner(data(net, token, false));
        String sum = new String(asset(net, token, rel.checksum), "US-ASCII").trim();
        String expectedName = java.util.regex.Pattern.quote(rel.apk.getString("name"));
        require(sum.matches("(?i)[a-f0-9]{64}  " + expectedName), "Ongeldige controlesom.");
        byte[] apk = asset(net, token, rel.apk);
        require(Media.digest(apk).equalsIgnoreCase(sum.substring(0, 64)),
                "SHA-256 wijkt af. Update gestopt.");
        return apk;
    }
    static void verify(String name, String tag, String version, long before, long after, Signature[] a,
            Signature[] b) throws Exception {
        require("nl.duodeck".equals(name) && tag.equals("v" + version) && after > before,
                "Verkeerd pakket of oudere versie.");
        require(a != null && b != null && a.length == 1 && b.length == 1 && a[0].equals(b[0]),
                "Ondertekening wijkt af. Update gestopt.");
    }
    static File readAssetToFile(Context c, Reply r, JSONObject a) throws Exception {
        long size = a.getLong("size");
        require(r.status == 200 && (r.size < 0 || r.size == size) && !r.type.contains("html"),
                "GitHub-download geweigerd.");
        File f = File.createTempFile("update-", ".apk", c.getCacheDir());
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            long total = 0;
            byte[] buf = new byte[65536];
            try (FileOutputStream out = new FileOutputStream(f)) {
                int n;
                while ((n = r.in.read(buf)) != -1) {
                    total += n;
                    require(total <= size, "Onvolledig of gewijzigd releasebestand.");
                    md.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
                out.getFD().sync();
            }
            String hex = String.format(Locale.ROOT, "%064x", new java.math.BigInteger(1, md.digest()));
            require(total == size
                            && (a.isNull("digest") || ("sha256:" + hex).equalsIgnoreCase(a.optString("digest"))),
                    "Onvolledig of gewijzigd releasebestand.");
            return f;
        } catch (Exception e) {
            f.delete();
            throw e;
        }
    }
    static File downloadAndStage(Context c, Net net, String token, Release rel) throws Exception {
        owner(data(net, token, false));
        String sum = new String(asset(net, token, rel.checksum), "US-ASCII").trim();
        String expectedName = java.util.regex.Pattern.quote(rel.apk.getString("name"));
        require(sum.matches("(?i)[a-f0-9]{64}  " + expectedName), "Ongeldige controlesom.");
        long id = rel.apk.getLong("id");
        require(id > 0, "Onbekend bestand.");
        File f;
        URI target = null;
        try (Reply r = net.transport.send(https(API + "/releases/assets/" + id), token, null, null)) {
            if (r.status == 200) {
                f = readAssetToFile(c, r, rel.apk);
            } else {
                require(r.status == 302 && r.location != null, "GitHub-download geweigerd.");
                target = redirect(r.location, token);
                f = null;
            }
        }
        if (f == null) {
            try (Reply r = net.transport.send(target, null, null, null)) {
                f = readAssetToFile(c, r, rel.apk);
            }
        }
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            try (InputStream in = new FileInputStream(f)) {
                int n;
                while ((n = in.read(buf)) != -1)
                    md.update(buf, 0, n);
            }
            String hex = String.format(Locale.ROOT, "%064x", new java.math.BigInteger(1, md.digest()));
            require(hex.equalsIgnoreCase(sum.substring(0, 64)), "SHA-256 wijkt af. Update gestopt.");
            verifyStagedFile(c, rel.tag, f);
            return f;
        } catch (Exception e) {
            f.delete();
            throw e;
        }
    }
    static void verifyStagedFile(Context c, String tag, File f) throws Exception {
        PackageManager pm = c.getPackageManager();
        PackageInfo cur = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        PackageInfo next = pm.getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
        require(cur != null && cur.signingInfo != null && next != null && next.signingInfo != null,
                "Geen geldige Android-update.");
        verify(next.packageName, tag, next.versionName, cur.getLongVersionCode(),
                next.getLongVersionCode(), cur.signingInfo.getApkContentsSigners(),
                next.signingInfo.getApkContentsSigners());
    }
    static File stage(Context c, String tag, byte[] apk) throws Exception {
        File f = File.createTempFile("update-", ".apk", c.getCacheDir());
        try {
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(apk);
                out.getFD().sync();
            }
            verifyStagedFile(c, tag, f);
            return f;
        } catch (Exception e) {
            f.delete();
            throw e;
        }
    }
    static void install(Context c, File f) throws Exception {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        try {
            for (PackageInstaller.SessionInfo si : pi.getMySessions())
                if (!si.isCommitted())
                    try { pi.abandonSession(si.getSessionId()); } catch (Exception ignored) {}
        } catch (Exception ignored) {
        }
        PackageInstaller.SessionParams p =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName("nl.duodeck");
        p.setSize(f.length());
        if (Build.VERSION.SDK_INT >= 31)
            p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int session = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(session)) {
            try (InputStream in = new FileInputStream(f);
                    OutputStream out = s.openWrite("base.apk", 0, f.length())) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                s.fsync(out);
            }
            Intent callback = new Intent(c, Result.class).setAction("nl.duodeck.INSTALL." + session);
            PendingIntent reply = PendingIntent.getBroadcast(
                    c, session, callback, Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(reply.getIntentSender());
        } catch (Exception e) {
            try {
                pi.abandonSession(session);
            } catch (Exception ignored) {
            }
            throw e;
        } finally {
            f.delete();
        }
    }
    public static final class Result extends BroadcastReceiver {
        public void onReceive(Context c, Intent i) {
            int id = i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
            if (id < 0 || !("nl.duodeck.INSTALL." + id).equals(i.getAction()))
                return;
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -2);
            Main m = Main.live;
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent prompt = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (m != null && m.active && prompt != null) {
                    try {
                        m.startActivity(prompt);
                        return;
                    } catch (Exception ignored) {
                    }
                }
                try {
                    c.getPackageManager().getPackageInstaller().abandonSession(id);
                } catch (Exception ignored) {
                }
            }
            if (m != null)
                m.toast(status == 0 ? "Update voltooid" : "Installatie gestopt. Probeer opnieuw in Updates.");
        }
    }
    static void browse(Main m, String link) {
        try {
            m.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link)));
        } catch (Exception e) {
            m.toast("Geen browser beschikbaar.");
        }
    }
    static void menu(Main m) {
        String version = version(m);
        boolean has = m.vault.has(KEY);
        List<String> options = new ArrayList<>(Arrays.asList("Controleren op updates\n"
                        + (has ? "Laatste stabiele release · met eigen GitHub-token"
                               : "Direct controleren en bijwerken · geen token nodig"),
                "Handmatig bijwerken\nOpen de nieuwste release in je browser",
                "Optioneel GitHub-token " + (has ? "wijzigen" : "instellen")
                        + "\nAlleen nodig bij een GitHub-limiet"));
        if (has)
            options.add("Token verwijderen");
        m.menu("Updates   ·   " + version, options, i -> {
            if (i == 0) {
                m.doWork("Controleren op updates…", "Nieuwste release ophalen van GitHub",
                        () -> latest(m.net, token(m)), r -> {
                    boolean upgrade = r.newer(version);
                    m.confirm(upgrade ? "DuoShop " + r.tag + " beschikbaar" : "Geen nieuwere versie",
                            "Geïnstalleerd   " + version + "\nStabiel   " + r.tag
                                    + Main.size(r.apk.getLong("size")) + "\n\n" + r.notes,
                            upgrade ? "Downloaden" : "Sluiten", () -> {
                                if (upgrade)
                                    fetch(m, r);
                            });
                });
            } else if (i == 1)
                m.confirm("Handmatig bijwerken",
                        "Open de nieuwste release op GitHub, kies DuoShop.apk en open de APK. Android "
                        + "controleert de ondertekening.",
                        "Browser", () -> browse(m, MANUAL));
            else if (i == 2)
                m.input("Optioneel GitHub-token", "", "Alleen nodig bij een GitHub-limiet", true,
                        v -> {
                            require(v.matches("github_pat_[A-Za-z0-9_]{20,244}"),
                                    "Gebruik een fijnmazig GitHub-token.");
                            m.vault.put(KEY, v);
                            menu(m);
                        });
            else
                m.confirm("Token verwijderen?", "Updates blijven daarna ook zonder token werken.",
                        "Verwijderen", () -> m.vault.remove(KEY));
        });
    }
    static void fetch(Main m, Release r) {
        if (!m.getPackageManager().canRequestPackageInstalls()) {
            m.confirm("Installatierecht nodig",
                    "Sta updates door DuoShop toe en kies daarna opnieuw Controleren op updates.",
                    "Instellingen", () -> {
                        try {
                            m.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:nl.duodeck")));
                        } catch (Exception e) {
                            m.toast("Open installatie van onbekende apps in Android.");
                        }
                    });
            return;
        }
        final File[] stagedRef = {null};
        m.doWork("Update downloaden…", "APK wordt opgehaald en gecontroleerd op SHA-256",
                () -> {
                    File f = downloadAndStage(m, m.net, token(m), r);
                    stagedRef[0] = f;
                    return f;
                }, file -> {
            stagedRef[0] = null;
            if (!m.active || m.current != null) {
                file.delete();
                m.toast("Probeer opnieuw vanuit Updates.");
                return;
            }
            final boolean[] installing = {false};
            final Nav.Page backPage = m.nav.parent();
            AlertDialog d = m.show(
                    m.dialog("DuoShop " + r.tag)
                            .setMessage(
                                    "SHA-256, versie en ondertekening kloppen. Open de Android-installatie?")
                            .setPositiveButton("Installeren",
                                    (a, i) -> {
                                        if (m.isFinishing() || m.isDestroyed() || m.pool.isShutdown()) {
                                            file.delete();
                                            return;
                                        }
                                        installing[0] = true;
                                        m.doWork(() -> {
                                            install(m, file);
                                            return true;
                                        }, v -> {});
                                    })
                            .setNegativeButton("Annuleren", (a, i) -> {
                                file.delete();
                                a.cancel();
                            }),
                    false);
            if (d == null) {
                file.delete();
                return;
            }
            d.setOnDismissListener(a -> {
                if (!installing[0])
                    file.delete();
                if (m.current == d) {
                    m.current = null;
                    m.currentGame = null;
                    m.versions = null;
                    m.nav.page = null;
                    m.primary.refresh();
                    if (m.second != null)
                        m.second.refresh();
                }
            });
            d.setOnCancelListener(a -> {
                file.delete();
                if (m.current == d)
                    m.nav.restore(backPage);
            });
        }, () -> {
            if (stagedRef[0] != null)
                stagedRef[0].delete();
        });
    }
}
