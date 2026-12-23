package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/**
 * Clean, console-grade in-app ROM Bibliotheek (Library) showing every game installed in the user's
 * configured ROM folders (both DuoShop downloads and externally copied ROMs), with cover art,
 * console filtering, storage stats, and safe 1-confirm file deletion directly from storage
 * (automatically removing the title from frontends like Cocoon / ES-DE as well).
 */
final class Library {
    static final String TITLE = "Bibliotheek";

    static final class Item {
        final String id;
        final OwnedRoms.Entry rom;
        final String title;
        final Game resolved;
        final String sourceLabel;

        Item(OwnedRoms.Entry rom, String title, Game resolved, String sourceLabel) {
            this.rom = rom;
            this.id = !rom.docId.isEmpty() ? rom.docId : (rom.system + "|" + rom.name);
            this.title = title;
            this.resolved = resolved;
            this.sourceLabel = sourceLabel == null ? "" : sourceLabel;
        }
    }

    static final class Row {
        final Item item;
        final boolean child;
        final String actionId;
        final String label;
        final String subtitle;
        final String glyph;
        final int tintColor;

        Row(Item item, boolean child, String actionId, String label, String subtitle, String glyph, int tintColor) {
            this.item = item;
            this.child = child;
            this.actionId = actionId;
            this.label = label;
            this.subtitle = subtitle;
            this.glyph = glyph;
            this.tintColor = tintColor;
        }

        @Override
        public String toString() {
            return subtitle == null || subtitle.isEmpty() ? label : label + "\n" + subtitle;
        }
    }

    final Main m;
    final List<Item> allItems = new ArrayList<>();
    final List<String> availableSystems = new ArrayList<>();
    final List<Row> rows = new ArrayList<>();
    String systemFilter = "Alles";
    String expandedId = null;
    boolean scanning = false;
    long totalBytes = 0L;
    AlertDialog dialog;
    BaseAdapter adapter;

    Library(Main owner) {
        m = owner;
    }

    static void open(Main m) {
        Library mgr = new Library(m);
        m.libraryMgr = mgr;
        mgr.show();
    }

    boolean visible() {
        if (m.libraryMgr != this || m.current == null || !m.current.isShowing())
            return false;
        return dialog == null ? TITLE.equals(m.currentTitle) : m.current == dialog;
    }

    boolean collapseIfExpanded() {
        if (expandedId == null)
            return false;
        String prev = expandedId;
        expandedId = null;
        rebuildRows();
        int target = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).child && rows.get(i).item != null && prev.equals(rows.get(i).item.id)) {
                target = i;
                break;
            }
        }
        syncSelection(target);
        m.playSfx(SoundEngine.BACK);
        return true;
    }

    void cycleSystem(int delta) {
        if (availableSystems.size() <= 1)
            return;
        List<String> ring = new ArrayList<>();
        ring.add("Alles");
        ring.addAll(availableSystems);
        int cur = ring.indexOf(systemFilter);
        if (cur < 0)
            cur = 0;
        systemFilter = ring.get(Math.floorMod(cur + delta, ring.size()));
        expandedId = null;
        m.playSfx(SoundEngine.TAB);
        rebuildRows();
        syncSelection(0);
    }

    private Map<String, JSONObject> loadHistoryMeta() {
        Map<String, JSONObject> map = new HashMap<>();
        try {
            JSONArray arr = new JSONArray(m.prefs.getString("historyList", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null)
                    continue;
                String sys = o.optString("system", "");
                String file = o.optString("file", "");
                String title = o.optString("title", "");
                if (!sys.isEmpty() && !file.isEmpty())
                    map.putIfAbsent(OwnedRoms.key(sys, file), o);
                if (!sys.isEmpty() && !title.isEmpty())
                    map.putIfAbsent(OwnedRoms.key(sys, title), o);
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    private Game resolveGame(OwnedRoms.Entry rom, Map<String, JSONObject> historyMeta) {
        String k = OwnedRoms.key(rom.system, rom.name);
        // 1. Check live store rows / feeds / offline cache first for rich artwork & store entry
        if (!k.isEmpty()) {
            for (Catalog.Group grp : m.rows) {
                Game g = grp.first();
                if (rom.system.equals(g.system) && k.equals(OwnedRoms.key(g.system, g.title)))
                    return g;
            }
            for (List<Game> feed : m.feeds.values()) {
                for (Game g : feed) {
                    if (rom.system.equals(g.system) && k.equals(OwnedRoms.key(g.system, g.title)))
                        return g;
                }
            }
            for (Offline off : m.copies.values()) {
                for (Game g : off.games) {
                    if (rom.system.equals(g.system) && k.equals(OwnedRoms.key(g.system, g.title)))
                        return g;
                }
            }
        }
        // 2. Check persisted DuoShop download history metadata (retains cover art, score, genre & clean title!)
        JSONObject hist = !k.isEmpty() ? historyMeta.get(k) : null;
        if (hist != null) {
            String t = hist.optString("title", rom.displayTitle());
            String pic = hist.optString("picture", "");
            String src = hist.optString("source", "Bibliotheek");
            String score = hist.optString("score", "");
            String genre = hist.optString("genre", "");
            String date = hist.optString("date", "");
            Game rebuilt = new Game(t, rom.system, src.isEmpty() ? "Bibliotheek" : src);
            rebuilt.file = rom.name;
            rebuilt.bytes = rom.size;
            rebuilt.picture = pic;
            if (!score.isEmpty() || !genre.isEmpty() || !date.isEmpty()) {
                BlueRoms.Offer bo = new BlueRoms.Offer(t, rom.system, "", "", pic, date, score, rom.size);
                if (!genre.isEmpty())
                    bo.details = new BlueRoms.Details(genre, "", "", score, date, "");
                rebuilt.blue = bo;
            }
            return rebuilt;
        }
        Game plain = new Game(rom.displayTitle(), rom.system, "Op opslag");
        plain.file = rom.name;
        plain.bytes = rom.size;
        return plain;
    }

    private void populateFromScan(List<OwnedRoms.Entry> scanned) {
        allItems.clear();
        availableSystems.clear();
        totalBytes = 0L;
        Set<String> sysSet = new LinkedHashSet<>();
        Map<String, JSONObject> histMeta = loadHistoryMeta();
        for (OwnedRoms.Entry rom : scanned) {
            Game resolved = resolveGame(rom, histMeta);
            String title = resolved != null && !resolved.title.isEmpty()
                    ? Scene.displayTitle(resolved) : rom.displayTitle();
            String src = resolved != null ? resolved.source : "";
            if (resolved != null && !resolved.picture.isEmpty())
                Media.load(m, resolved);
            allItems.add(new Item(rom, title, resolved, src));
            sysSet.add(rom.system);
            totalBytes += rom.size;
        }
        availableSystems.addAll(sysSet);
        if (!"Alles".equals(systemFilter) && !sysSet.contains(systemFilter))
            systemFilter = "Alles";
    }

    private void scanAsync(boolean showToast) {
        if (scanning)
            return;
        scanning = true;
        rebuildRows();
        Context app = m.getApplicationContext();
        m.async(() -> {
            List<OwnedRoms.Entry> fresh = OwnedRoms.scanAll(app, Transfer.prefs(app));
            Map<String, OwnedRoms.Entry> idx = new HashMap<>(fresh.size() * 2);
            for (OwnedRoms.Entry e : fresh) {
                String k = OwnedRoms.key(e.system, e.name);
                if (!k.isEmpty())
                    idx.put(k, e);
            }
            m.ui.post(() -> {
                m.owned = idx.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(idx);
                if (Main.live != m || m.libraryMgr != this)
                    return;
                scanning = false;
                populateFromScan(fresh);
                rebuildRows();
                if (showToast)
                    m.toast(fresh.size() == 1 ? "1 spel gevonden in je ROM-mappen"
                            : fresh.size() + " spellen gevonden in je ROM-mappen");
            });
        });
    }

    private boolean hasAnyRomFolder() {
        if (m.prefs.contains("map." + Systems.ROOT))
            return true;
        for (String code : Systems.all)
            if (!Systems.UNKNOWN.equals(code) && m.prefs.contains("map." + code))
                return true;
        return false;
    }

    private void rebuildRows() {
        rows.clear();
        if (availableSystems.size() > 1) {
            int shownCount = 0;
            for (Item it : allItems)
                if ("Alles".equals(systemFilter) || systemFilter.equals(it.rom.system))
                    shownCount++;
            String filterLbl = "Alles".equals(systemFilter)
                    ? "Alle consoles   ·   " + allItems.size()
                    : Systems.label(systemFilter) + "   ·   " + shownCount;
            rows.add(new Row(null, false, "cycle_system", "Filter   ·   " + filterLbl,
                    "Tik of druk op L1 / R1 om per console te filteren", "sliders", 0xff2563eb));
        }

        boolean expandedStillExists = false;
        for (Item it : allItems) {
            if (!"Alles".equals(systemFilter) && !systemFilter.equals(it.rom.system))
                continue;
            if (it.id.equals(expandedId))
                expandedStillExists = true;
            String sub = (it.rom.size > 0 ? Main.size(it.rom.size).replaceFirst("^[\\s·]+", "") : "")
                    + (!it.rom.folder.isEmpty()
                            ? (it.rom.size > 0 ? "  ·  " : "") + it.rom.folder : "");
            if (sub.isEmpty())
                sub = it.rom.name;
            rows.add(new Row(it, false, "toggle", it.title, sub, "sys:" + it.rom.system,
                    systemColor(it.rom.system)));
            if (it.id.equals(expandedId))
                addItemActions(it);
        }
        if (!expandedStillExists)
            expandedId = null;

        if (allItems.isEmpty()) {
            if (scanning) {
                rows.add(new Row(null, false, "scanning", "Bibliotheek scannen…",
                        "Je ROM-mappen worden gecontroleerd op spellen.", "search", 0xff2563eb));
            } else if (!hasAnyRomFolder()) {
                rows.add(new Row(null, false, "pick_folder", "Kies eerst je ROM-map",
                        "Stel je hoofdmap in om al je geïnstalleerde spellen hier te beheren.",
                        "folder", 0xffd97706));
            } else {
                rows.add(new Row(null, false, "empty", "Nog geen spellen gevonden",
                        "Download spellen in de winkel — ze verschijnen hier automatisch!",
                        "library", night ? 0xff283856 : 0xff475569));
            }
        }

        if (hasAnyRomFolder() && !scanning) {
            rows.add(new Row(null, false, "rescan",
                    "Bibliotheek opnieuw scannen"
                            + (allItems.isEmpty() ? "" : "   ·   " + allItems.size()
                                    + (totalBytes > 0 ? Main.size(totalBytes) : "")),
                    "Ververst je ROM-mappen na handmatige wijzigingen", "search", 0xff2563eb));
        }

        if (adapter != null)
            adapter.notifyDataSetChanged();
        refreshViews();
    }

    private void addItemActions(Item it) {
        if (it.rom.canDelete()) {
            rows.add(new Row(it, true, "delete_rom", "Spel verwijderen uit map",
                    "Verwijdert " + it.rom.name + " definitief (verdwijnt ook uit Cocoon)",
                    "trash", SEA));
        }
        if (it.resolved != null && it.resolved.available()) {
            rows.add(new Row(it, true, "open_store", "Spel bekijken in winkel",
                    Systems.label(it.rom.system) + "  ·  details en screenshots", "screen", 0xff2563eb));
        }
        rows.add(new Row(it, true, "folder_opts", "ROM-map & opties",
                "Huidige map: " + Systems.path(m.prefs, it.rom.system), "folder", 0xffd97706));
    }

    private void show() {
        // Seed immediately from cached m.owned if available, then refresh asynchronously from disk
        if (!m.owned.isEmpty()) {
            List<OwnedRoms.Entry> seed = new ArrayList<>(m.owned.values());
            seed.sort(Comparator
                    .comparingInt((OwnedRoms.Entry e) -> {
                        int idx = Main.CONSOLE_ORDER.indexOf(e.system);
                        return idx >= 0 ? idx : 100;
                    })
                    .thenComparing(e -> Systems.label(e.system), String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(OwnedRoms.Entry::displayTitle, String.CASE_INSENSITIVE_ORDER));
            populateFromScan(seed);
        }
        rebuildRows();
        adapter = new BaseAdapter() {
            public int getCount() {
                return rows.size();
            }
            public Object getItem(int i) {
                return i >= 0 && i < rows.size() ? rows.get(i) : "";
            }
            public long getItemId(int i) {
                return i;
            }
            public boolean areAllItemsEnabled() {
                return true;
            }
            public boolean isEnabled(int i) {
                if (i < 0 || i >= rows.size())
                    return false;
                String act = rows.get(i).actionId;
                return !"empty".equals(act) && !"scanning".equals(act);
            }
            public View getView(int i, View convert, ViewGroup parent) {
                if (i < 0 || i >= rows.size())
                    return new View(parent.getContext());
                return buildRowView(parent.getContext(), i, false, false);
            }
        };

        AlertDialog.Builder b = m.dialog(TITLE).setAdapter(adapter, null);
        dialog = m.show(b, false);
        if (m.nav.page != null)
            m.nav.page.reopen = () -> Library.open(m);
        ListView list = dialog.getListView();
        if (list != null) {
            list.setOnItemClickListener((p, v, i, id) -> handleClick(i));
        }
        dialog.setOnDismissListener(d -> {
            if (m.libraryMgr == this)
                m.libraryMgr = null;
            if (m.current == dialog) {
                m.current = null;
                m.currentGame = null;
                m.versions = null;
                m.nav.page = null;
                m.primary.refresh();
                if (m.second != null)
                    m.second.refresh();
            }
        });
        if (hasAnyRomFolder())
            scanAsync(false);
    }

    void handleClick(int index) {
        if (index < 0 || index >= rows.size())
            return;
        Row row = rows.get(index);
        if ("empty".equals(row.actionId) || "scanning".equals(row.actionId))
            return;
        if (!row.child && "toggle".equals(row.actionId) && row.item != null) {
            String clickedId = row.item.id;
            boolean expanding = !clickedId.equals(expandedId);
            expandedId = expanding ? clickedId : null;
            m.playSfx(expanding ? SoundEngine.OPEN : SoundEngine.BACK);
            rebuildRows();
            int target = 0;
            for (int i = 0; i < rows.size(); i++) {
                if (!rows.get(i).child && rows.get(i).item != null && clickedId.equals(rows.get(i).item.id)) {
                    target = expanding && i + 1 < rows.size() && rows.get(i + 1).child ? i + 1 : i;
                    break;
                }
            }
            syncSelection(target);
            return;
        }
        switch (row.actionId) {
            case "cycle_system":
                cycleSystem(1);
                break;
            case "delete_rom":
                if (row.item != null)
                    confirmDelete(row.item);
                break;
            case "open_store":
                if (row.item != null && row.item.resolved != null) {
                    m.playSfx(SoundEngine.OPEN);
                    new Store(m, Store.singleGroup(row.item.resolved)).open();
                }
                break;
            case "folder_opts":
                if (row.item != null) {
                    m.playSfx(SoundEngine.OPEN);
                    m.platforms.details(row.item.rom.system);
                }
                break;
            case "pick_folder":
                m.playSfx(SoundEngine.OPEN);
                m.folderGuide(() -> Library.open(m));
                break;
            case "rescan":
                m.playSfx(SoundEngine.SELECT);
                scanAsync(true);
                break;
            default:
                break;
        }
    }

    void confirmDelete(Item item) {
        String sizeStr = item.rom.size > 0 ? Main.size(item.rom.size).replaceFirst("^[\\s·]+", "") : "";
        String body = item.title + "\n"
                + Systems.label(item.rom.system) + (sizeStr.isEmpty() ? "" : "  ·  " + sizeStr)
                + "\nBestand: " + item.rom.name
                + (item.rom.folder.isEmpty() ? "" : "\nMap: " + item.rom.folder)
                + "\n\nDit verwijdert het spel definitief uit je ROM-map. "
                + "Daardoor verdwijnt het ook automatisch uit Cocoon en andere launchers.";
        m.playSfx(SoundEngine.OPEN);
        m.confirm("Spel verwijderen?", body, "Verwijderen", () -> executeDelete(item));
    }

    private void executeDelete(Item item) {
        Context app = m.getApplicationContext();
        m.doWork("Spel verwijderen…", item.title, () -> {
            OwnedRoms.deleteEntry(app, item.rom);
            return Boolean.TRUE;
        }, ok -> {
            m.playSfx(SoundEngine.BACK);
            String freed = item.rom.size > 0
                    ? " (" + Main.size(item.rom.size).replaceFirst("^[\\s·]+", "") + " vrijgemaakt)"
                    : "";
            m.toast(item.title + " verwijderd ✓" + freed);
            m.refreshLocal();
            // Re-open Bibliotheek cleanly refreshed so the deleted game is immediately gone!
            Library.open(m);
        });
    }

    private void syncSelection(int pos) {
        int clamped = Math.max(0, Math.min(Math.max(0, rows.size() - 1), pos));
        m.option = clamped;
        if (dialog != null && dialog.getListView() != null)
            Sheets.selectRow(dialog.getListView(), clamped);
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).jumpTo(clamped);
        refreshTopScreen();
    }

    private void refreshViews() {
        if (m.second != null && m.second.getChildAt(0) instanceof Remote)
            ((Remote) m.second.getChildAt(0)).refreshList();
        refreshTopScreen();
    }

    private void refreshTopScreen() {
        if (m.primary != null) {
            m.primary.invalidate();
            if (m.primary.getChildAt(0) instanceof ContextCard)
                m.primary.getChildAt(0).invalidate();
        }
    }

    private int dp(Context ctx, float n) {
        return Math.round(n * ctx.getResources().getDisplayMetrics().density);
    }

    private GradientDrawable round(Context ctx, int color, float rDp, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(ctx, rDp));
        if (strokeDp > 0)
            d.setStroke(dp(ctx, strokeDp), strokeColor);
        return d;
    }

    void applyHighlight(View rowView, int i, boolean hot) {
        if (rowView == null || i < 0 || i >= rows.size())
            return;
        Context ctx = rowView.getContext();
        Row row = rows.get(i);
        if (row.child) {
            int bg = hot ? (night ? 0xff2f1a24 : 0xffffeef0) : (night ? 0xff131b2c : 0xfff3efe6);
            rowView.setBackground(round(ctx, bg, 11, hot ? tint : border, hot ? 2f : 1f));
        } else {
            boolean expanded = row.item != null && row.item.id.equals(expandedId);
            int bg = hot ? (night ? 0xff2b161c : 0xfffff1f2)
                    : expanded ? (night ? 0xff1a2235 : 0xfffaf6ee) : surface;
            rowView.setBackground(round(ctx, bg, 14, hot ? tint : (expanded ? SEA : border), hot ? 2.1f : 1.1f));
        }
    }

    View buildRowView(Context ctx, int i, boolean hot, boolean duo) {
        Row row = rows.get(i);
        if (row.child) {
            LinearLayout wrap = new LinearLayout(ctx);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setGravity(Gravity.CENTER_VERTICAL);
            wrap.setPadding(dp(ctx, duo ? 22 : 26), dp(ctx, 7), dp(ctx, 12), dp(ctx, 7));
            wrap.setMinimumHeight(dp(ctx, duo ? 48 : 52));
            applyHighlight(wrap, i, hot);

            View badge = new View(ctx) {
                protected void onDraw(Canvas c) {
                    float s = getWidth();
                    c.drawRoundRect(0, 0, s, s, s * .32f, s * .32f, fill(row.tintColor));
                    icon(c, row.glyph, s / 2f, s / 2f, s * .56f, WHITE);
                }
            };
            wrap.addView(badge, dp(ctx, 30), dp(ctx, 30));

            LinearLayout col = new LinearLayout(ctx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(ctx, 11), 0, dp(ctx, 8), 0);
            TextView title = new TextView(ctx);
            title.setText(row.label);
            title.setTypeface(black);
            title.setTextSize(duo ? 13.5f : 14f);
            title.setTextColor("delete_rom".equals(row.actionId) ? (night ? 0xffff8a98 : SEA) : ink);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(title, -1, -2);
            if (row.subtitle != null && !row.subtitle.isEmpty()) {
                TextView sub = new TextView(ctx);
                sub.setText(row.subtitle);
                sub.setTypeface(body);
                sub.setTextSize(11.5f);
                sub.setTextColor(soft);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(sub, -1, -2);
            }
            wrap.addView(col, new LinearLayout.LayoutParams(0, -2, 1));

            TextView arrow = new TextView(ctx);
            arrow.setText("›");
            arrow.setTypeface(black);
            arrow.setTextSize(16);
            arrow.setTextColor(hot ? tint : soft);
            wrap.addView(arrow, -2, -2);
            return wrap;
        }

        // Main Library Game Card or Utility Row
        Item item = row.item;
        boolean expanded = item != null && item.id.equals(expandedId);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(ctx, 13), dp(ctx, 10), dp(ctx, 13), dp(ctx, 10));
        card.setMinimumHeight(dp(ctx, item != null ? (duo ? 66 : 70) : (duo ? 58 : 62)));
        applyHighlight(card, i, hot);

        int thumbSize = dp(ctx, item != null ? (duo ? 46 : 50) : 38);
        View thumb = new View(ctx) {
            protected void onDraw(Canvas c) {
                float w = getWidth(), h = getHeight();
                if (item != null && item.resolved != null) {
                    Bitmap b = Media.get(item.resolved);
                    if (b != null) {
                        RectF dst = new RectF(0, 0, w, h);
                        Path clip = new Path();
                        clip.addRoundRect(dst, w * .18f, w * .18f, Path.Direction.CW);
                        c.save();
                        c.clipPath(clip);
                        drawArt(c, b, Media.ambient(item.resolved), item.rom.system, dst, .04f,
                                Media.alpha(item.resolved), false, false);
                        c.restore();
                        stroke(c, dst, w * .18f, 1.2f, night ? 0x33ffffff : border);
                        return;
                    }
                }
                if (item != null && ConsoleIcons.get(item.rom.system) != null) {
                    int col = systemColor(item.rom.system);
                    RectF r = new RectF(1, 1, w - 1, h - 1);
                    c.drawRoundRect(r, w * .24f, w * .24f,
                            fill(night ? mix(0xff1e273c, col, .24f) : mix(WHITE, col, .12f)));
                    stroke(c, r, w * .24f, 1.2f, mix(col, WHITE, .25f));
                    ConsoleIcons.draw(c, item.rom.system, w / 2f, h / 2f, w * .72f);
                    return;
                }
                c.drawRoundRect(0, 0, w, h, w * .30f, w * .30f, fill(row.tintColor));
                icon(c, row.glyph, w / 2f, h / 2f, w * .56f, WHITE);
            }
        };
        card.addView(thumb, thumbSize, thumbSize);

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(ctx, 13), 0, dp(ctx, 8), 0);

        TextView title = new TextView(ctx);
        title.setText(row.label);
        title.setTypeface(black);
        title.setTextSize(duo ? 15f : 15.5f);
        title.setTextColor(ink);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title, -1, -2);

        if (row.subtitle != null && !row.subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(row.subtitle);
            sub.setTypeface(body);
            sub.setTextSize(12f);
            sub.setTextColor(soft);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setPadding(0, dp(ctx, 2), 0, 0);
            texts.addView(sub, -1, -2);
        }
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

        if (item != null) {
            TextView sysPill = new TextView(ctx);
            sysPill.setText(shortCode(item.rom.system));
            sysPill.setTypeface(black);
            sysPill.setTextSize(10.5f);
            sysPill.setTextColor(WHITE);
            sysPill.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
            sysPill.setBackground(round(ctx, systemColor(item.rom.system), 8, 0, 0));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
            sp.rightMargin = dp(ctx, 8);
            card.addView(sysPill, sp);

            TextView chev = new TextView(ctx);
            chev.setText(expanded ? "▴" : "▾");
            chev.setTypeface(black);
            chev.setTextSize(14f);
            chev.setTextColor(expanded ? SEA : (hot ? tint : soft));
            card.addView(chev, -2, -2);
        } else {
            TextView chev = new TextView(ctx);
            chev.setText("›");
            chev.setTypeface(black);
            chev.setTextSize(17f);
            chev.setTextColor(hot ? tint : soft);
            card.addView(chev, -2, -2);
        }
        return card;
    }

    Item selectedItem(int rowIdx) {
        if (rowIdx >= 0 && rowIdx < rows.size() && rows.get(rowIdx).item != null)
            return rows.get(rowIdx).item;
        for (Row r : rows)
            if (r.item != null)
                return r.item;
        return null;
    }

    /** Renders Duo's rich top-screen Bibliotheek showcase in ContextCard's 630x355 virtual coordinates. */
    void drawTopCard(Canvas c, float w, float h, int rowIdx, Showcase.HitMap hits) {
        Item it = selectedItem(rowIdx);
        Game g = it != null ? it.resolved : null;
        Showcase.backdrop(c, g, w, h, false);
        Showcase.drawTopBar(c, m, w, TITLE, null, hits);

        if (it == null) {
            float cx = w * .5f, cy = h * .50f;
            c.drawCircle(cx, cy - 34, 34, fill(surface));
            stroke(c, new RectF(cx - 34, cy - 68, cx + 34, cy), 34, 1.5f, border);
            icon(c, "library", cx, cy - 34, 34, tint);
            text(c, scanning ? "Bibliotheek scannen…" : "Je game-bibliotheek",
                    cx, cy + 20, 24, w * .76f, ink, display, true);
            text(c, hasAnyRomFolder()
                            ? "Alle spellen in je ROM-mappen staan hier overzichtelijk — direct te beheren of verwijderen."
                            : "Kies eerst je ROM-map om al je geïnstalleerde spellen hier te zien en beheren.",
                    cx, cy + 50, 13.5f, w * .76f, soft, body, true);
            return;
        }

        // Right half: BIG Game Cover Art on ambient bokeh stage
        float boxW = w * .42f;
        float nx = w * .755f, ny = h * .525f;
        RectF frame = new RectF(nx - boxW / 2, h * .18f, nx + boxW / 2, h * .85f);
        if (g != null && Media.get(g) == null)
            Media.load(m, g);
        Bitmap img = g != null ? Media.get(g) : null;
        if (img != null) {
            RectF photo = fit(img, frame);
            RectF outer = new RectF(photo);
            outer.inset(-7, -7);
            shadow(c, outer, 18, 5f, night ? 0x88000000 : 0x3c1c2434);
            c.drawRoundRect(outer, 18, 18, fill(surface));
            stroke(c, outer, 18, 1.4f, night ? 0x38ffffff : border);
            Path clip = new Path();
            clip.addRoundRect(photo, 11, 11, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            Paint imgP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            imgP.setAlpha(Media.alpha(g));
            c.drawBitmap(img, null, photo, imgP);
            c.restore();
        } else {
            shadow(c, frame, 20, 4f, night ? 0x60000000 : 0x261c2434);
            c.drawRoundRect(frame, 20, 20, fill(surface));
            stroke(c, frame, 20, 1.4f, border);
            if (!ConsoleIcons.draw(c, it.rom.system, nx, ny - 14, Math.min(boxW * .52f, h * .38f)))
                cartridge(c, it.rom.system, nx, ny - 14, Math.min(boxW * .44f, h * .34f));
            text(c, Systems.label(it.rom.system), nx, ny + h * .22f, 13.5f, boxW - 22, soft, bold, true);
        }

        // Left half: Console badge, Installed status pill, Game title, Metadata & Info Card
        float lx = w * .048f, lw = w * .46f, y = h * .185f;
        float xCur = lx;
        xCur += Showcase.drawChip(c, Systems.label(it.rom.system), xCur, y, 23,
                systemColor(it.rom.system), 0, WHITE, black, false) + 7f;
        xCur += Showcase.drawChip(c, "✓ Geïnstalleerd", xCur, y, 23,
                night ? 0xff132a22 : 0xffe6f7f0, 0, night ? 0xff34d399 : OK, black, false) + 7f;
        String countBadge = allItems.size() + (allItems.size() == 1 ? " spel" : " spellen");
        if (xCur + 56f <= lx + lw) {
            Showcase.drawChip(c, countBadge, xCur, y, 22,
                    night ? 0xff1b2438 : button, border, soft, bold, false);
        }
        y += 20f;

        android.text.TextPaint tp = new android.text.TextPaint(1);
        tp.setTypeface(display);
        tp.setColor(ink);
        tp.setTextSize(23.5f);
        android.text.StaticLayout tl = android.text.StaticLayout.Builder
                .obtain(it.title, 0, it.title.length(), tp, Math.max(1, (int) lw))
                .setIncludePad(false).setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build();
        c.save();
        c.translate(lx, y);
        tl.draw(c);
        c.restore();
        y += tl.getHeight() + 8f;

        // Score, genre & release date if available from BlueRoms/history
        String score = g != null && g.blue != null ? formatBadgeScore(g.blue.score) : "";
        String genre = g != null ? Main.genreOf(g) : "";
        String date = g != null && g.blue != null && g.blue.date != null ? BlueRoms.formatDate(g.blue.date) : "";
        if (!score.isEmpty() || !genre.isEmpty() || !date.isEmpty()) {
            float mx = lx;
            if (!score.isEmpty()) {
                mx += Showcase.drawChip(c, score, mx, y + 9, 20,
                        night ? 0xff3a2c12 : 0xfffef3c7, night ? 0xffb45309 : GOLD,
                        night ? 0xfffcd34d : 0xff92400e, pixel, true) + 8f;
            }
            String meta = (genre.isEmpty() ? "" : genre)
                    + (!genre.isEmpty() && !date.isEmpty() ? "  ·  " : "")
                    + date;
            if (!meta.isEmpty())
                text(c, meta, mx, y + 9, 11.8f, Math.max(40f, lx + lw - mx), soft, bold, false);
            y += 24f;
        } else {
            y += 4f;
        }

        // Frosted Info Panel (Bestand, Grootte, Map, Type, Tip)
        RectF infoCard = new RectF(lx, y, lx + lw, h * .89f);
        c.drawRoundRect(infoCard, 16, 16, fill(surface));
        stroke(c, infoCard, 16, 1.2f, border);
        float ix = infoCard.left + 14f, iw = infoCard.width() - 28f, iy = infoCard.top + 18f;

        String szText = it.rom.size > 0 ? Main.size(it.rom.size).replaceFirst("^[\\s·]+", "") : "Onbekend";
        String[][] specs = {
            {"Bestand", it.rom.name},
            {"Grootte", szText},
            {"Map", it.rom.folder.isEmpty() ? Systems.path(m.prefs, it.rom.system) : it.rom.folder},
            {"Type", it.rom.isFolder ? "Spelmap (meerdere bestanden)" : "ROM-bestand"},
            {"Tip", "A = opties of verwijderen"}
        };
        float rowGap = Math.max(16f, Math.min(22f, (infoCard.bottom - 10f - iy) / specs.length));
        for (String[] sp : specs) {
            if (iy > infoCard.bottom - 9f)
                break;
            text(c, sp[0], ix, iy, 11.0f, 70f, soft, bold, false);
            text(c, sp[1], ix + 74f, iy, 11.6f, iw - 74f,
                    "Tip".equals(sp[0]) ? tint : ink, black, false);
            iy += rowGap;
        }
    }
}
