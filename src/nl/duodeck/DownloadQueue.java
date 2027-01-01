package nl.duodeck;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/**
 * Application-scoped persistent download queue stored safely in SharedPreferences JSON.
 * Survives Home navigation, Activity destruction, and Android Recents swipe-away.
 * Never stores any API keys, tokens, or secrets.
 */
final class DownloadQueue {
    private static final String PREF_KEY = "downloadQueueV2";
    private static final Object LOCK = new Object();

    static final class Entry {
        final String id;
        final String title, system, key, source, method;
        final String kind; // "direct", "blueroms", "hexrom", "consoleroms", "retrostic", "ps2chd", "romsource", "torbox_ref", "magnet", "indexer"
        final String link, arg1, arg2;
        final String expectedFile, expectedSha1, romSha1;
        final long expectedBytes;
        final boolean approxSize;
        final boolean refWeb, refNews;
        final long refId;
        final String picture, score, genre, releaseDate, description;
        final String region, crc32, md5;
        final long addedAt;
        final boolean paused;
        final long pausedBytes;
        final String addonKind, addonFile, addonLabel;
        final boolean pinned;
        String variant = "", edition = "", variantFormat = "";
        String version = "", language = "";
        private String releaseKey;
        private Entry fileChoice(String fingerprint, String label, String format, String version, String language) {
            this.version = version == null ? "" : version;
            this.language = language == null ? "" : language;
            variant = fingerprint;
            edition = label;
            variantFormat = format;
            return this;
        }
        /** The region of a release that was picked by hand, as in RegionPref; AUTO = follow the preference. */
        int regio;
        private Entry regio(int regio) {
            this.regio = regio;
            return this;
        }

        Entry(String id, String title, String system, String key, String source, String method,
                String kind, String link, String arg1, String arg2,
                String expectedFile, long expectedBytes, boolean approxSize,
                String expectedSha1, String romSha1,
                boolean refWeb, boolean refNews, long refId,
                String picture, String score, String genre, String releaseDate, String description,
                long addedAt) {
            this(id, title, system, key, source, method, kind, link, arg1, arg2,
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    refWeb, refNews, refId, picture, score, genre, releaseDate, description,
                    addedAt, false, 0L, "—", "", "");
        }

        Entry(String id, String title, String system, String key, String source, String method,
                String kind, String link, String arg1, String arg2,
                String expectedFile, long expectedBytes, boolean approxSize,
                String expectedSha1, String romSha1,
                boolean refWeb, boolean refNews, long refId,
                String picture, String score, String genre, String releaseDate, String description,
                long addedAt, boolean paused, long pausedBytes) {
            this(id, title, system, key, source, method, kind, link, arg1, arg2,
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    refWeb, refNews, refId, picture, score, genre, releaseDate, description,
                    addedAt, paused, pausedBytes, "—", "", "");
        }

        Entry(String id, String title, String system, String key, String source, String method,
                String kind, String link, String arg1, String arg2,
                String expectedFile, long expectedBytes, boolean approxSize,
                String expectedSha1, String romSha1,
                boolean refWeb, boolean refNews, long refId,
                String picture, String score, String genre, String releaseDate, String description,
                long addedAt, boolean paused, long pausedBytes,
                String region, String crc32, String md5) {
            this(id, title, system, key, source, method, kind, link, arg1, arg2,
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    refWeb, refNews, refId, picture, score, genre, releaseDate, description,
                    addedAt, paused, pausedBytes, region, crc32, md5, "", "", "");
        }

        Entry(String id, String title, String system, String key, String source, String method,
                String kind, String link, String arg1, String arg2,
                String expectedFile, long expectedBytes, boolean approxSize,
                String expectedSha1, String romSha1,
                boolean refWeb, boolean refNews, long refId,
                String picture, String score, String genre, String releaseDate, String description,
                long addedAt, boolean paused, long pausedBytes,
                String region, String crc32, String md5,
                String addonKind, String addonFile, String addonLabel) {
            this(id, title, system, key, source, method, kind, link, arg1, arg2,
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    refWeb, refNews, refId, picture, score, genre, releaseDate, description,
                    addedAt, paused, pausedBytes, region, crc32, md5,
                    addonKind, addonFile, addonLabel, false);
        }

        Entry(String id, String title, String system, String key, String source, String method,
                String kind, String link, String arg1, String arg2,
                String expectedFile, long expectedBytes, boolean approxSize,
                String expectedSha1, String romSha1,
                boolean refWeb, boolean refNews, long refId,
                String picture, String score, String genre, String releaseDate, String description,
                long addedAt, boolean paused, long pausedBytes,
                String region, String crc32, String md5,
                String addonKind, String addonFile, String addonLabel, boolean pinned) {
            this.id = id != null && !id.isEmpty() ? id : UUID.randomUUID().toString();
            this.title = title == null ? "" : title;
            this.system = system == null ? "" : system;
            this.key = key == null ? "" : key;
            this.source = source == null ? "" : source;
            this.method = method == null || method.isEmpty() ? DownloadMethod.AUTO : method;
            this.kind = kind == null ? "direct" : kind;
            this.link = link == null ? "" : link;
            this.arg1 = arg1 == null ? "" : arg1;
            this.arg2 = arg2 == null ? "" : arg2;
            this.expectedFile = expectedFile == null ? "" : expectedFile;
            this.expectedBytes = Math.max(0L, expectedBytes);
            this.approxSize = approxSize;
            this.expectedSha1 = expectedSha1 == null ? "" : expectedSha1;
            this.romSha1 = romSha1 == null ? "" : romSha1;
            this.refWeb = refWeb;
            this.refNews = refNews;
            this.refId = refId;
            this.picture = picture == null ? "" : picture;
            this.score = score == null ? "" : score;
            this.genre = genre == null ? "" : genre;
            this.releaseDate = releaseDate == null ? "" : releaseDate;
            this.description = description == null ? "" : description;
            this.region = region == null || region.isEmpty() ? "—" : region;
            this.crc32 = crc32 == null ? "" : crc32;
            this.md5 = md5 == null ? "" : md5;
            this.addedAt = addedAt > 0 ? addedAt : System.currentTimeMillis();
            this.paused = paused;
            this.pausedBytes = Math.max(0L, pausedBytes);
            this.addonKind = addonKind == null ? "" : addonKind;
            this.addonFile = addonFile == null ? "" : addonFile;
            this.addonLabel = addonLabel == null ? "" : addonLabel;
            this.pinned = pinned;
        }

        boolean isAddon() {
            return Addons.isAddonKind(addonKind);
        }

        Entry withPaused(boolean isPaused, long savedBytes) {
            return new Entry(id, title, system, key, source, method, kind, link, arg1, arg2,
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    refWeb, refNews, refId, picture, score, genre, releaseDate, description,
                    addedAt, isPaused, isPaused ? Math.max(0L, savedBytes) : 0L, region, crc32, md5,
                    addonKind, addonFile, addonLabel, pinned).regio(regio).fileChoice(variant, edition, variantFormat, version, language);
        }

        /** The same order under another id: it takes over the partial file of an earlier try. */
        Entry withId(String newId) {
            return new Entry(newId, title, system, key, source, method, kind, link, arg1, arg2,
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    refWeb, refNews, refId, picture, score, genre, releaseDate, description,
                    addedAt, paused, pausedBytes, region, crc32, md5,
                    addonKind, addonFile, addonLabel, pinned).regio(regio).fileChoice(variant, edition, variantFormat, version, language);
        }

        String releaseKey() {
            if (releaseKey == null) {
                String area = region;
                // Older pinned tasks stored their only region in "regio".
                // Only an unnamed entry may fall back to that value.
                if (expectedFile.isEmpty() && edition.isEmpty() && ("—".equals(area) || area.isEmpty())) {
                    if (regio == RegionPref.USA) area = "USA";
                    if (regio == RegionPref.EUROPE) area = "Europe";
                    if (regio == RegionPref.JAPAN) area = "Japan";
                }
                releaseKey = isAddon() ? "" : Editions.key(title, expectedFile, edition, area,
                        variantFormat, version, language);
            }
            return releaseKey;
        }

        // Old orders without a file remain title-based. Different mirrors of the
        // same named release do not cost a second download. Resume is stricter.
        boolean sameRelease(Entry other) {
            if (other == null)
                return false;
            if (id.equals(other.id))
                return true;
            return key.equals(other.key) && (isAddon() || releaseKey().isEmpty()
                    || other.releaseKey().isEmpty() || releaseKey().equals(other.releaseKey())
                    && !Editions.conflicts(expectedSha1, other.expectedSha1)
                    && !Editions.conflicts(md5, other.md5) && !Editions.conflicts(crc32, other.crc32));
        }

        boolean matches(String baseKey, Catalog.Game selected) {
            if (!key.equals(baseKey))
                return false;
            if (selected == null || !selected.gekozen || releaseKey().isEmpty())
                return true;
            String selectedKey = Editions.key(selected);
            return selectedKey.isEmpty() || releaseKey().equals(selectedKey)
                    && !Editions.conflicts(expectedSha1, selected.sha1)
                    && !Editions.conflicts(md5, selected.md5) && !Editions.conflicts(crc32, selected.crc32);
        }

        private String canonicalSourceKey() {
            if ("torbox_ref".equals(kind))
                return "torbox_ref|" + refWeb + "|" + refNews + "|" + refId;
            if ("hexrom".equals(kind))
                return "romsource|" + RomSources.HEXROM + "|" + arg1 + "|";
            if ("consoleroms".equals(kind))
                return "romsource|" + RomSources.CONSOLEROMS + "|" + arg1 + "/" + arg2 + "|";
            if ("retrostic".equals(kind))
                return "romsource|" + RomSources.RETROSTIC + "|" + arg1 + "/" + arg2 + "|";
            if ("ps2chd".equals(kind))
                return "romsource|" + RomSources.PS2CHD + "|" + arg1 + "/" + arg2 + "|";
            if ("romsource".equals(kind))
                return "romsource|" + arg1 + "|" + arg2 + "|" + (isAddon() ? link : "");
            if ("blueroms".equals(kind))
                return "blueroms|" + arg1;
            return kind + "|" + link + "|" + arg1 + "|" + arg2;
        }

        /** Whether both orders fetch from the same place, so that what one saved fits the other. */
        boolean sameSource(Entry other) {
            // BlueRoms hands out a fresh download page every time (arg2); its identity (arg1) stays
            return other != null && canonicalSourceKey().equals(other.canonicalSourceKey())
                    && releaseKey().equals(other.releaseKey())
                    && !Editions.conflicts(expectedSha1, other.expectedSha1)
                    && !Editions.conflicts(md5, other.md5) && !Editions.conflicts(crc32, other.crc32)
                    && variant.equals(other.variant)
                    && regio == other.regio
                    && (!"blueroms".equals(kind) || expectedFile.equalsIgnoreCase(other.expectedFile))
                    && addonFile.equals(other.addonFile);
        }

        Entry withTorBoxRef(Box.Ref ref) {
            if (ref == null || ref.id <= 0)
                return this;
            return new Entry(id, title, system, key, source, method, "torbox_ref", "", "", "",
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    ref.web, ref.usenet, ref.id, picture, score, genre, releaseDate, description,
                    addedAt, paused, pausedBytes, region, crc32, md5,
                    addonKind, addonFile, addonLabel, pinned).regio(regio).fileChoice(variant, edition, variantFormat, version, language);
        }

        Entry withAddonFile(String newAddonFile) {
            return new Entry(id, title, system, key, source, method, kind, link, arg1, arg2,
                    expectedFile, expectedBytes, approxSize, expectedSha1, romSha1,
                    refWeb, refNews, refId, picture, score, genre, releaseDate, description,
                    addedAt, paused, pausedBytes, region, crc32, md5,
                    addonKind, newAddonFile == null ? "" : newAddonFile, addonLabel, pinned).regio(regio).fileChoice(variant, edition, variantFormat, version, language);
        }

        static Entry forAddon(Catalog.Game base, Addons.Offer addon, String method) {
            BlueRoms.Details meta = Fotos.van(base);
            String score = base.blue != null && base.blue.score != null && !base.blue.score.isEmpty() ? base.blue.score
                    : (meta != null && !meta.score.isEmpty() ? meta.score : "");
            String genre = Main.genreOf(base);
            String relDate = base.blue != null && base.blue.date != null && !base.blue.date.isEmpty() ? base.blue.date
                    : (meta != null && !meta.date.isEmpty() ? meta.date : "");
            String pic = Media.coverUrl(base);
            String displayTitle = Scene.displayTitle(base) + " · " + addon.label;
            String useMethod = (method == null || method.isEmpty())
                    ? (addon.direct ? DownloadMethod.AUTO : DownloadMethod.TORBOX)
                    : method;
            return new Entry(UUID.randomUUID().toString(),
                    displayTitle, base.system, addon.queueKey(base.key()),
                    addon.sourceName, useMethod, addon.sourceKind,
                    addon.variantUrl, addon.arg1, addon.arg2,
                    addon.fileName, addon.bytes, true, "", "",
                    false, false, -1L,
                    pic, score, genre, relDate, base.description,
                    System.currentTimeMillis(), false, 0L, base.region, "", "",
                    addon.kind, addon.fileName, addon.label);
        }

        private static String sanitizeMagnet(String raw) {
            if (raw == null || !raw.startsWith("magnet:"))
                return raw == null ? "" : raw;
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(
                    "(?i)urn:btih:([0-9a-f]{40}|[a-z2-7]{32})").matcher(raw);
            return m.find() ? "magnet:?xt=urn:btih:" + m.group(1) : "";
        }

        static Entry fromGame(Catalog.Game g, String title, String system, String key,
                String method, boolean approxSize, String romSha1) {
            return fromGame(g, title, system, key, method, approxSize, romSha1, RegionPref.AUTO);
        }

        static Entry fromGame(Catalog.Game g, String title, String system, String key,
                String method, boolean approxSize, String romSha1, int preference) {
            return fromGame(g, title, system, key, method, approxSize, romSha1, preference, false);
        }

        static Entry fromGame(Catalog.Game g, String title, String system, String key,
                String method, boolean approxSize, String romSha1, int preference, boolean lockRelease) {
            String kind = "direct", arg1 = "", arg2 = "", link = g.link == null ? "" : g.link;
            boolean refWeb = false, refNews = false;
            long refId = -1;
            if (g.ref != null) {
                kind = "torbox_ref";
                refWeb = g.ref.web;
                refNews = g.ref.usenet;
                refId = g.ref.id;
                link = "";
            } else if (g.indexer != null) {
                kind = "indexer";
                arg1 = g.indexer.sourceId == null ? "" : g.indexer.sourceId;
                arg2 = (g.indexer.news ? "1|" : "0|")
                        + (g.indexer.guid == null ? "" : g.indexer.guid) + "|"
                        + (g.indexer.filename == null ? "" : g.indexer.filename);
                link = g.indexer.link == null ? "" : g.indexer.link;
            } else if (g.blue != null) {
                kind = "blueroms";
                arg1 = g.blue.identity == null ? "" : g.blue.identity;
                arg2 = g.blue.freshDownload != null && !g.blue.freshDownload.isEmpty()
                        ? g.blue.freshDownload : (g.blue.download == null ? "" : g.blue.download);
                link = "";
            } else if (g.offer != null) {
                kind = "romsource";
                arg1 = g.offer.type == null ? "" : g.offer.type;
                arg2 = g.offer.key == null ? "" : g.offer.key;
                link = g.offer.downloadUrl == null ? "" : g.offer.downloadUrl;
            } else if (g.hexrom != null) {
                kind = "hexrom";
                arg1 = g.hexrom.slug == null ? "" : g.hexrom.slug;
                link = "";
            } else if (g.consoleroms != null) {
                kind = "consoleroms";
                arg1 = g.consoleroms.consoleSlug == null ? "" : g.consoleroms.consoleSlug;
                arg2 = g.consoleroms.romSlug == null ? "" : g.consoleroms.romSlug;
                link = "";
            } else if (g.retrostic != null) {
                kind = "retrostic";
                arg1 = g.retrostic.consoleSlug == null ? "" : g.retrostic.consoleSlug;
                arg2 = g.retrostic.romSlug == null ? "" : g.retrostic.romSlug;
                link = "";
            } else if (g.ps2chd != null) {
                kind = "ps2chd";
                arg1 = g.ps2chd.genreSlug == null ? "" : g.ps2chd.genreSlug;
                arg2 = g.ps2chd.slug == null ? "" : g.ps2chd.slug;
                link = "";
            } else if (link.startsWith("magnet:")) {
                kind = "magnet";
                link = sanitizeMagnet(link);
            }
            BlueRoms.Details meta = Fotos.van(g);
            String score = g.blue != null && g.blue.score != null && !g.blue.score.isEmpty() ? g.blue.score
                    : (meta != null && !meta.score.isEmpty() ? meta.score : "");
            String genre = Main.genreOf(g);
            String relDate = g.blue != null && g.blue.date != null && !g.blue.date.isEmpty() ? g.blue.date
                    : (meta != null && !meta.date.isEmpty() ? meta.date : "");
            String pic = Media.coverUrl(g);
            return new Entry(UUID.randomUUID().toString(),
                    title, system, key, g.source, method, kind, link, arg1, arg2,
                    g.file, g.bytes, approxSize, g.sha1, romSha1,
                    refWeb, refNews, refId,
                    pic, score, genre, relDate, g.description,
                    System.currentTimeMillis(), false, 0L, Editions.area(g), g.crc32, g.md5,
                    "", "", "", lockRelease || g.gekozen || !g.variant.isEmpty() || preference != RegionPref.AUTO && g.offer != null)
                    .regio(g.gekozen ? Uitgave.regio(g) : preference)
                    .fileChoice(g.variant, g.edition, g.variantFormat.isEmpty() && g.ps2chd != null ? "CHD" : g.variantFormat,
                            g.version, g.language);
        }

        /** Reconstructs a display Game for Downloads cover art & Store preview using the true source kind. */
        Catalog.Game toDisplayGame() {
            Catalog.Game g = new Catalog.Game(title, system, source);
            g.file = expectedFile;
            g.bytes = expectedBytes;
            g.picture = picture;
            g.description = description;
            g.region = region;
            g.genre = genre;
            g.crc32 = crc32;
            g.md5 = md5;
            g.sha1 = expectedSha1;
            g.gekozen = pinned;
            g.variant = variant;
            g.variantFormat = variantFormat;
            g.edition = edition;
            g.version = version.isEmpty() ? Guide.parseVersion(Editions.label(g)) : version;
            g.language = language.isEmpty() ? Guide.parseLanguage(Editions.label(g)) : language;
            if ("hexrom".equals(kind) && !arg1.isEmpty()) {
                g.hexrom = new HexRom.Offer(title, system, arg1, picture, genre);
                g.offer = new RomSources.Offer(RomSources.HEXROM, title, system, arg1, "", expectedBytes,
                        expectedFile, picture, region, genre, description, crc32, md5, expectedSha1);
            } else if ("consoleroms".equals(kind) && !arg1.isEmpty() && !arg2.isEmpty()) {
                g.consoleroms = new ConsoleRoms.Offer(title, system, arg1, arg2, picture);
                g.offer = new RomSources.Offer(RomSources.CONSOLEROMS, title, system, arg1 + "/" + arg2, "",
                        expectedBytes, expectedFile, picture, region, genre, description, crc32, md5, expectedSha1);
            } else if ("retrostic".equals(kind) && !arg1.isEmpty() && !arg2.isEmpty()) {
                g.retrostic = new Retrostic.Offer(title, system, arg1, arg2, picture,
                        "—".equals(region) ? "" : region);
                g.offer = new RomSources.Offer(RomSources.RETROSTIC, title, system, arg1 + "/" + arg2, "",
                        expectedBytes, expectedFile, picture, region, genre, description, crc32, md5, expectedSha1);
            } else if ("ps2chd".equals(kind) && !arg1.isEmpty() && !arg2.isEmpty()) {
                g.ps2chd = new Ps2Chd.Offer(title, arg1, arg2, picture, expectedBytes);
                g.offer = new RomSources.Offer(RomSources.PS2CHD, title, system, arg1 + "/" + arg2, "",
                        expectedBytes, expectedFile, picture, region, genre, description, crc32, md5, expectedSha1);
            } else if ("romsource".equals(kind) && !arg1.isEmpty() && !arg2.isEmpty()) {
                // a source that was dropped has nothing to offer: the page of the game then asks the others itself
                if (RomSources.is(arg1)) {
                    g.offer = new RomSources.Offer(arg1, title, system, arg2, link, expectedBytes, expectedFile,
                            picture, region, genre, description, crc32, md5, expectedSha1);
                    if (RomSources.HEXROM.equals(arg1)) {
                        g.hexrom = new HexRom.Offer(title, system, arg2, picture, genre);
                    } else if (RomSources.CONSOLEROMS.equals(arg1) && arg2.contains("/")) {
                        String[] p = arg2.split("/", 2);
                        g.consoleroms = new ConsoleRoms.Offer(title, system, p[0], p[1], picture);
                    } else if (RomSources.RETROSTIC.equals(arg1) && arg2.contains("/")) {
                        String[] p = arg2.split("/", 2);
                        g.retrostic = new Retrostic.Offer(title, system, p[0], p[1], picture,
                                "—".equals(region) ? "" : region);
                    } else if (RomSources.PS2CHD.equals(arg1) && arg2.contains("/")) {
                        String[] p = arg2.split("/", 2);
                        g.ps2chd = new Ps2Chd.Offer(title, p[0], p[1], picture, expectedBytes);
                    }
                }
            } else if ("blueroms".equals(kind) && !arg1.isEmpty()) {
                g.blue = new BlueRoms.Offer(title, system, arg2, arg1, picture, releaseDate, score, expectedBytes);
            } else if ("torbox_ref".equals(kind) && refId > 0) {
                g.ref = new Box.Ref(refWeb, refNews, refId);
            } else if (!link.isEmpty()) {
                g.link = link;
            }
            return g;
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject()
                    .put("id", id)
                    .put("title", title)
                    .put("system", system)
                    .put("key", key)
                    .put("source", source)
                    .put("method", method)
                    .put("kind", kind)
                    .put("link", link)
                    .put("arg1", arg1)
                    .put("arg2", arg2)
                    .put("expectedFile", expectedFile)
                    .put("expectedBytes", expectedBytes)
                    .put("approxSize", approxSize)
                    .put("expectedSha1", expectedSha1)
                    .put("romSha1", romSha1)
                    .put("refWeb", refWeb)
                    .put("refNews", refNews)
                    .put("refId", refId)
                    .put("picture", picture)
                    .put("score", score)
                    .put("genre", genre)
                    .put("releaseDate", releaseDate)
                    .put("description", description)
                    .put("region", region)
                    .put("crc32", crc32)
                    .put("md5", md5)
                    .put("addedAt", addedAt)
                    .put("paused", paused)
                    .put("pausedBytes", pausedBytes)
                    .put("addonKind", addonKind)
                    .put("addonFile", addonFile)
                    .put("addonLabel", addonLabel)
                    .put("variant", variant)
                    .put("variantName", edition)
                    .put("variantFormat", variantFormat)
                    .put("version", version)
                    .put("language", language)
                    .put("pinned", pinned)
                    .put("regio", regio);
        }

        static Entry fromJson(JSONObject j) {
            return new Entry(
                    j.optString("id", ""),
                    j.optString("title", ""),
                    j.optString("system", ""),
                    j.optString("key", ""),
                    j.optString("source", ""),
                    j.optString("method", DownloadMethod.AUTO),
                    j.optString("kind", "direct"),
                    j.optString("link", ""),
                    j.optString("arg1", ""),
                    j.optString("arg2", ""),
                    j.optString("expectedFile", ""),
                    j.optLong("expectedBytes", 0L),
                    j.optBoolean("approxSize", true),
                    j.optString("expectedSha1", ""),
                    j.optString("romSha1", ""),
                    j.optBoolean("refWeb", false),
                    j.optBoolean("refNews", false),
                    j.optLong("refId", -1L),
                    j.optString("picture", ""),
                    j.optString("score", ""),
                    j.optString("genre", ""),
                    j.optString("releaseDate", ""),
                    j.optString("description", ""),
                    j.optLong("addedAt", System.currentTimeMillis()),
                    j.optBoolean("paused", false),
                    j.optLong("pausedBytes", 0L),
                    j.optString("region", "—"),
                    j.optString("crc32", ""),
                    j.optString("md5", ""),
                    j.optString("addonKind", ""),
                    j.optString("addonFile", ""),
                    j.optString("addonLabel", ""),
                    j.optBoolean("pinned", false) || !j.optString("variant", "").isEmpty())
                    .regio(RegionPref.clamp(j.optInt("regio", RegionPref.AUTO)))
                    .fileChoice(j.optString("variant", ""), j.optString("variantName", ""),
                            j.optString("variantFormat", ""), j.optString("version", ""), j.optString("language", ""));
        }
    }

    private static SharedPreferences prefs(Context app) {
        return app.getApplicationContext().getSharedPreferences("deck", 0);
    }

    private static String gelezen = "[]";
    private static List<Entry> rij = Collections.emptyList();
    /** The list as it is kept, only parsed again when its text has changed. Shared, so only to read. */
    private static List<Entry> rijLocked(Context app) {
        String ruw = prefs(app).getString(PREF_KEY, "[]");
        if (!gelezen.equals(ruw)) {
            rij = Collections.unmodifiableList(lees(ruw));
            gelezen = ruw;
        }
        return rij;
    }

    /** A list of its own for whoever changes it; the entries themselves never change. */
    private static List<Entry> loadLocked(Context app) {
        return new ArrayList<>(rijLocked(app));
    }

    private static List<Entry> lees(String ruw) {
        List<Entry> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(ruw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !o.optString("title", "").isEmpty())
                    out.add(Entry.fromJson(o));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static boolean saveLocked(Context app, List<Entry> list) {
        return persistLocked(app, list, true);
    }

    /** A completed transfer, a user cancellation or a submitted TorBox task
     * cannot be undone. On disk failure keep the latest in-memory state and
     * stop the worker. Restoring the old row could immediately repeat it. */
    private static void saveProgressLocked(Context app, List<Entry> list) {
        if (!persistLocked(app, list, false))
            BackgroundRunner.queueWriteFailed();
    }

    private static boolean persistLocked(Context app, List<Entry> list, boolean rollback) {
        JSONArray arr = new JSONArray();
        try {
            for (Entry e : list)
                arr.put(e.toJson());
        } catch (JSONException invalid) {
            return false;
        }
        SharedPreferences store = prefs(app);
        String previous = store.getString(PREF_KEY, "[]");
        String next = arr.toString();
        if (next == null || !store.edit().putString(PREF_KEY, next).commit()) {
            // commit() can update the in-memory map before reporting disk failure.
            if (rollback)
                store.edit().putString(PREF_KEY, previous).commit();
            return false;
        }
        gelezen = next;
        rij = Collections.unmodifiableList(new ArrayList<>(list));
        return true;
    }

    static List<Entry> all(Context app) {
        synchronized (LOCK) {
            return loadLocked(app);
        }
    }

    static int size(Context app) {
        synchronized (LOCK) {
            return rijLocked(app).size();
        }
    }

    static int pendingCount(Context app, String excludeId) {
        synchronized (LOCK) {
            int n = 0;
            for (Entry e : rijLocked(app))
                if (excludeId == null || !excludeId.equals(e.id))
                    n++;
            return n;
        }
    }

    static int unpausedSize(Context app) {
        return unpausedSize(app, null);
    }

    static int unpausedSize(Context app, String excludeId) {
        synchronized (LOCK) {
            int n = 0;
            for (Entry e : rijLocked(app))
                if (!e.paused && (excludeId == null || !excludeId.equals(e.id)))
                    n++;
            return n;
        }
    }

    static boolean hasUnpaused(Context app) {
        return unpausedSize(app) > 0;
    }

    static Entry peekNextUnpaused(Context app) {
        synchronized (LOCK) {
            for (Entry e : rijLocked(app))
                if (!e.paused)
                    return e;
            return null;
        }
    }

    /** Updates an existing persisted entry in place (preserving its queue position) or prepends it if missing. */
    static void updateEntry(Context app, Entry entry) {
        if (entry == null)
            return;
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            for (int i = 0; i < list.size(); i++) {
                Entry cur = list.get(i);
                if (entry.id.equals(cur.id) || entry.sameRelease(cur)) {
                    list.set(i, entry);
                    saveProgressLocked(app, list);
                    return;
                }
            }
            list.add(0, entry);
            saveProgressLocked(app, list);
        }
    }

    /** Removes a finished or failed active entry without disturbing BackgroundRunner's active worker loop. */
    static void removeCompleted(Context app, String idOrKey) {
        if (idOrKey == null || idOrKey.isEmpty())
            return;
        List<String> removedIds = new ArrayList<>();
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            Iterator<Entry> it = list.iterator();
            while (it.hasNext()) {
                Entry e = it.next();
                if (idOrKey.equals(e.id) || idOrKey.equals(e.key)) {
                    removedIds.add(e.id);
                    it.remove();
                }
            }
            if (!removedIds.isEmpty())
                saveProgressLocked(app, list);
        }
        for (String rid : removedIds)
            BackgroundRunner.cancelPrefetchAndDeletePartial(app, rid);
    }

    /** Takes a broken-off download out of the queue but keeps what it saved, for the list of failed ones. */
    static void removeFailed(Context app, String id) {
        if (id == null || id.isEmpty())
            return;
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            if (list.removeIf(e -> id.equals(e.id)))
                saveProgressLocked(app, list);
        }
        if (DirectDownloader.savedPartialBytes(partialFile(app, id)) <= 0L)
            BackgroundRunner.cancelPrefetchAndDeletePartial(app, id);
    }

    static java.io.File partialFile(Context app, String entryId) {
        String safe = (entryId == null ? "" : entryId).replaceAll("[^A-Za-z0-9_-]", "");
        if (safe.isEmpty())
            safe = "item";
        if (safe.length() > 64)
            safe = safe.substring(0, 64);
        java.io.File dir = new java.io.File(app.getApplicationContext().getCacheDir(), "paused");
        dir.mkdirs();
        return new java.io.File(dir, safe + ".part");
    }

    static void deletePartialFile(Context app, String entryId) {
        if (app == null || entryId == null || entryId.isEmpty())
            return;
        try {
            java.io.File f = partialFile(app, entryId);
            DirectDownloader.noteSource(f, null);
            if (f.exists())
                f.delete();
            java.io.File meta = new java.io.File(f.getPath() + ".meta");
            if (meta.exists())
                meta.delete();
            java.io.File tmp = new java.io.File(meta.getPath() + ".tmp");
            if (tmp.exists())
                tmp.delete();
        } catch (Exception ignored) {
        }
    }

    static void cleanupOrphanPartials(Context app) {
        try {
            Set<String> live = new HashSet<>();
            for (Entry e : all(app))
                live.add(partialFile(app, e.id).getName());
            // a failed download can be tried again, so what it saved is still in use
            Downloads.bewaar(app);
            for (String id : Downloads.misluktIds())
                live.add(partialFile(app, id).getName());
            java.io.File dir = new java.io.File(app.getApplicationContext().getCacheDir(), "paused");
            java.io.File[] files = dir.listFiles();
            if (files == null)
                return;
            for (java.io.File f : files) {
                String n = f.getName();
                String base = n.endsWith(".meta") ? n.substring(0, n.length() - 5) : n;
                if (!live.contains(base))
                    f.delete();
            }
        } catch (Exception ignored) {
        }
    }

    static int indexOf(Context app, String key) {
        if (key == null || key.isEmpty())
            return -1;
        synchronized (LOCK) {
            List<Entry> list = rijLocked(app);
            for (int i = 0; i < list.size(); i++)
                if (key.equals(list.get(i).key))
                    return i;
            return -1;
        }
    }

    static boolean contains(Context app, Entry target) {
        synchronized (LOCK) {
            for (Entry e : rijLocked(app))
                if (e.sameRelease(target))
                    return true;
            return false;
        }
    }

    /** One transaction on a worker thread. Count only actually inserted releases. */
    static int addAll(Context app, Collection<Entry> orders) {
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            int before = list.size();
            outer: for (Entry next : orders) {
                for (Entry other : list)
                    if (other.sameRelease(next))
                        continue outer;
                list.add(next);
            }
            if (list.size() != before && !saveLocked(app, list))
                return -1;
            return list.size() - before;
        }
    }

    /** Adds entry if not already queued (returns 1-based queue position). */
    static int add(Context app, Entry entry) {
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            for (int i = 0; i < list.size(); i++)
                if (entry.sameRelease(list.get(i)))
                    return i + 1;
            list.add(entry);
            return saveLocked(app, list) ? list.size() : -1;
        }
    }

    /** Pops the first non-paused entry for background execution (leaves paused entries untouched). */
    static Entry popNext(Context app) {
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            for (int i = 0; i < list.size(); i++) {
                if (!list.get(i).paused) {
                    Entry first = list.remove(i);
                    return saveLocked(app, list) ? first : null;
                }
            }
            return null;
        }
    }

    /** Re-inserts a paused/system-paused item at the head of the queue. */
    static void prepend(Context app, Entry entry) {
        if (entry == null)
            return;
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            list.removeIf(entry::sameRelease);
            list.add(0, entry);
            saveProgressLocked(app, list);
        }
    }

    /** Moves a queued item to index 0 so it downloads next with top priority. */
    static boolean moveToFront(Context app, String keyOrId) {
        if (keyOrId == null || keyOrId.isEmpty())
            return false;
        String newHeadKey = "";
        String nextPrefetchId = "";
        boolean moved = false;
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            int idx = -1;
            for (int i = 0; i < list.size(); i++) {
                Entry e = list.get(i);
                if (keyOrId.equals(e.key) || keyOrId.equals(e.id)) {
                    idx = i;
                    break;
                }
            }
            if (idx > 0) {
                Entry picked = list.remove(idx);
                list.add(0, picked);
                if (!saveLocked(app, list))
                    return false;
                moved = true;
            }
            BackgroundRunner.Active curAct = BackgroundRunner.active;
            String activeId = curAct != null ? curAct.entry.id : "";
            for (Entry e : list) {
                if (!e.paused) {
                    if (newHeadKey.isEmpty())
                        newHeadKey = e.key;
                    if (nextPrefetchId.isEmpty() && !e.id.equals(activeId))
                        nextPrefetchId = e.id;
                }
            }
        }
        if (moved) {
            BackgroundRunner.onEntryRemoved(newHeadKey);
            BackgroundRunner.onQueueReordered(app, nextPrefetchId);
        }
        return moved;
    }

    /** Unpauses an entry and promotes it to the front of the queue so it resumes immediately. */
    static boolean resume(Context app, String keyOrId) {
        if (keyOrId == null || keyOrId.isEmpty())
            return false;
        String resumedKey = null;
        String nextPrefetchId = "";
        synchronized (LOCK) {
            List<Entry> list = loadLocked(app);
            int idx = -1;
            for (int i = 0; i < list.size(); i++) {
                Entry e = list.get(i);
                if (keyOrId.equals(e.key) || keyOrId.equals(e.id)) {
                    idx = i;
                    break;
                }
            }
            if (idx < 0)
                return false;
            Entry e = list.remove(idx);
            Entry unpaused = e.withPaused(false, 0L);
            list.add(0, unpaused);
            if (!saveLocked(app, list))
                return false;
            resumedKey = unpaused.key;
            BackgroundRunner.Active curAct = BackgroundRunner.active;
            String activeId = curAct != null ? curAct.entry.id : "";
            for (Entry cand : list) {
                if (!cand.paused && !cand.id.equals(activeId)) {
                    nextPrefetchId = cand.id;
                    break;
                }
            }
        }
        BackgroundRunner.onEntryRemoved(resumedKey);
        BackgroundRunner.onQueueReordered(app, nextPrefetchId);
        return true;
    }

    static boolean remove(Context app, String keyOrId) {
        if (keyOrId == null || keyOrId.isEmpty())
            return false;
        List<String> removedIds = new ArrayList<>();
        boolean nowNoUnpaused;
        String newHeadKey = "";
        synchronized (BackgroundRunner.class) {
            BackgroundRunner.Active curActive = BackgroundRunner.active;
            String activeId = curActive != null ? curActive.entry.id : "";
            synchronized (LOCK) {
                List<Entry> list = loadLocked(app);
                Iterator<Entry> it = list.iterator();
                while (it.hasNext()) {
                    Entry e = it.next();
                    if (!activeId.isEmpty() && activeId.equals(e.id))
                        continue;
                    if (keyOrId.equals(e.key) || keyOrId.equals(e.id)) {
                        removedIds.add(e.id);
                        it.remove();
                    }
                }
                if (!removedIds.isEmpty() && !saveLocked(app, list))
                    return false;
                for (Entry e : list) {
                    if (!e.paused) {
                        newHeadKey = e.key;
                        break;
                    }
                }
                nowNoUnpaused = newHeadKey.isEmpty();
            }
        }
        for (String rid : removedIds)
            BackgroundRunner.cancelPrefetchAndDeletePartial(app, rid);
        if (!removedIds.isEmpty()) {
            if (nowNoUnpaused)
                BackgroundRunner.onQueueEmpty(app);
            else
                BackgroundRunner.onEntryRemoved(newHeadKey);
        }
        return !removedIds.isEmpty();
    }

    static boolean clearWaiting(Context app, String keepId) {
        List<Entry> removed = new ArrayList<>();
        boolean nowNoUnpaused;
        synchronized (BackgroundRunner.class) {
            BackgroundRunner.Active curActive = BackgroundRunner.active;
            String activeId = curActive != null ? curActive.entry.id : "";
            synchronized (LOCK) {
                List<Entry> prev = loadLocked(app);
                List<Entry> kept = new ArrayList<>();
                for (Entry e : prev) {
                    if (e.paused
                            || (keepId != null && !keepId.isEmpty() && keepId.equals(e.id))
                            || (!activeId.isEmpty() && activeId.equals(e.id)))
                        kept.add(e);
                    else
                        removed.add(e);
                }
                if (!removed.isEmpty() && !saveLocked(app, kept))
                    return false;
                boolean hasUnpaused = false;
                for (Entry e : kept) {
                    if (!e.paused) {
                        hasUnpaused = true;
                        break;
                    }
                }
                nowNoUnpaused = !hasUnpaused;
            }
        }
        for (Entry e : removed)
            BackgroundRunner.cancelPrefetchAndDeletePartial(app, e.id);
        if (!removed.isEmpty() && nowNoUnpaused)
            BackgroundRunner.onQueueEmpty(app);
        return true;
    }

    static boolean clear(Context app) {
        return clearExcept(app, null);
    }

    static boolean clearExcept(Context app, String keepId) {
        List<Entry> removed = new ArrayList<>();
        boolean nowNoUnpaused;
        synchronized (BackgroundRunner.class) {
            BackgroundRunner.Active curActive = BackgroundRunner.active;
            String activeId = curActive != null ? curActive.entry.id : "";
            synchronized (LOCK) {
                List<Entry> prev = loadLocked(app);
                List<Entry> kept = new ArrayList<>();
                for (Entry e : prev) {
                    if ((keepId != null && !keepId.isEmpty() && keepId.equals(e.id))
                            || (!activeId.isEmpty() && activeId.equals(e.id)))
                        kept.add(e);
                    else
                        removed.add(e);
                }
                if (!removed.isEmpty() && !saveLocked(app, kept))
                    return false;
                boolean hasUnpaused = false;
                for (Entry e : kept) {
                    if (!e.paused) {
                        hasUnpaused = true;
                        break;
                    }
                }
                nowNoUnpaused = !hasUnpaused;
            }
        }
        for (Entry e : removed)
            BackgroundRunner.cancelPrefetchAndDeletePartial(app, e.id);
        if (!removed.isEmpty() && nowNoUnpaused)
            BackgroundRunner.onQueueEmpty(app);
        return true;
    }
}
