package nl.duodeck;
import static nl.duodeck.Scene.*;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.ListView;

final class ContextCard extends View {
    final Main m;
    final AlertDialog d;
    final Showcase.HitMap hits = new Showcase.HitMap();
    final ListView observedList;
    float lastScale = 1f;
    float downX, downY;

    ContextCard(Context c, Main m) {
        super(c);
        this.m = m;
        d = m.current;
        setClickable(true);
        setFocusable(false);
        setDefaultFocusHighlightEnabled(false);
        ListView list = d.getListView();
        if (list != null && m.swapped) {
            observedList = list;
            list.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(android.widget.AdapterView<?> a) {
                }
                public void onItemSelected(android.widget.AdapterView<?> a, View child, int n, long id) {
                    if (m.current == d && n >= 0) {
                        m.option = n;
                        if (m.nav.page != null)
                            m.nav.page.row = n;
                    }
                    invalidate();
                }
            });
        } else {
            observedList = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (observedList != null)
            observedList.setOnItemSelectedListener(null);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (m.current != d)
            return super.onTouchEvent(e);
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            return true;
        }
        if (a == MotionEvent.ACTION_UP) {
            float slop = 18f * getResources().getDisplayMetrics().density;
            if (Math.hypot(e.getX() - downX, e.getY() - downY) <= slop && lastScale > 0f) {
                float ax = e.getX() / lastScale;
                float ay = e.getY() / lastScale;
                if (m.gameInfoMgr != null && m.gameInfoMgr.visible()) {
                    m.gameInfoMgr.handleTopTap(ax, ay);
                    return true;
                }
                if (m.libraryMgr != null && m.libraryMgr.visible()) {
                    ListView list = d.getListView();
                    int n = list != null && list.getSelectedItemPosition() >= 0
                            ? list.getSelectedItemPosition() : m.option;
                    Library.Item it = m.libraryMgr.selectedItem(n);
                    if (Showcase.handleTap(m, hits, it != null ? it.resolved : null, ax, ay))
                        return true;
                }
                Catalog.Game game = m.currentGame;
                if (game != null) {
                    ListView list = d.getListView();
                    int n = list != null && list.getSelectedItemPosition() >= 0
                            ? list.getSelectedItemPosition() : m.option;
                    if (m.versions != null && n < m.versions.size())
                        game = m.versions.get(n);
                    if (Showcase.handleTap(m, hits, game, ax, ay))
                        return true;
                } else {
                    if (Showcase.handleTap(m, hits, null, ax, ay))
                        return true;
                }
            }
        }
        return true;
    }

    protected void onDraw(Canvas c) {
        if (m.current != d || getWidth() <= 0 || getHeight() <= 0)
            return;
        float scale = Math.min(getWidth() / 630f, getHeight() / 355f), w = getWidth() / scale,
              h = getHeight() / scale;
        lastScale = scale;
        c.scale(scale, scale);
        ListView list = d.getListView();
        int n = list != null && list.getSelectedItemPosition() >= 0 ? list.getSelectedItemPosition()
                                                                    : Math.max(0, m.option);
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible()) {
            hits.clear();
            m.gameInfoMgr.drawTopCard(c, w, h);
            return;
        }
        if (m.libraryMgr != null && m.libraryMgr.visible()) {
            hits.clear();
            m.libraryMgr.drawTopCard(c, w, h, n, hits);
            return;
        }
        if (m.biosMgr != null && m.biosMgr.visible()) {
            hits.clear();
            m.biosMgr.drawTopCard(c, w, h, n, hits);
            return;
        }
        if (m.downloadsMgr != null && m.downloadsMgr.visible()) {
            hits.clear();
            m.downloadsMgr.drawTopCard(c, w, h, n, hits);
            return;
        }
        Object itemObj = list == null || n < 0 || n >= list.getCount() ? null : list.getItemAtPosition(n);
        String[] parts = (itemObj == null ? "" : itemObj.toString()).split("\n", 2);
        Catalog.Game game = m.currentGame;
        if (game != null) {
            if (m.versions != null && n < m.versions.size())
                game = m.versions.get(n);
            Media.load(m, game);
            Showcase.backdrop(c, game, w, h, false);
            Showcase.draw(c, m, game, w, h, 1, false, hits);
            if (Motion.enabled() && (Media.alpha(game) < 255 || Media.loading(game)))
                postInvalidateOnAnimation();
            return;
        }
        hits.clear();
        String title = m.currentTitle;
        String detail = parts.length < 2 ? "" : parts[1];
        String hint = "", action = parts[0].replace("＋   ", "").replace("☆   ", "").replace("★   ", "");
        String code = Systems.canonical(title), glyph = Sheets.symbol(action);
        String heading = action.split("   ·   ", 2)[0].trim();
        boolean systems = title.startsWith("Systemen   ·") || title.startsWith("Systeemmappen   ·")
                || title.startsWith("Kies systeem   ·");
        if (systems) {
            String[] bits = action.split("   ·   ");
            String selected = Systems.canonical(bits[bits.length - 1]);
            if (selected == null && bits.length > 0)
                selected = Systems.canonical(bits[0]);
            if (selected != null) {
                heading = Systems.label(selected);
                glyph = "sys:" + selected;
                hint = Systems.path(m.prefs, selected);
                if (hint.equals("Nog een map kiezen"))
                    hint = "Map   ›   " + Systems.folder(selected);
                if (title.startsWith("Systeemmappen") || title.startsWith("Kies systeem")) {
                    detail = Systems.policy(m.prefs, selected);
                }
            }
        } else if (title.equals("Instellingen")) {
            String[] tips = {
                    DownloadMethod.summary(DownloadMethod.current(m.prefs)),
                    DownloadMethod.linkedSummary(m.vault),
                    m.activeRomSummary(),
                    m.prefs.contains("map." + Systems.ROOT)
                            ? m.visibleActiveSystems().size() + " consoles"
                            : "Kies eerst je ROM-map",
                    (m.dual() ? "Duo" : "Eén scherm") + "   ·   " + Main.THEMES[m.themeIndex()],
                    "DuoShop   ·   " + Updates.version(m)};
            if (n < tips.length)
                hint = tips[n];
        } else if (title.equals("Downloadmethode")) {
            hint = action.startsWith("Automatisch")
                    ? "Kiest vanzelf de snelste optie: Direct Turbo HTTPS of gecachete TorBox."
                    : action.startsWith("Direct")
                            ? "4 parallelle HTTPS-stromen met automatisch hervatten — geen account nodig."
                    : action.startsWith("TorBox")
                            ? "Downloads via TorBox cloud-CDN met cache, seeders en slot-telling."
                    : action.startsWith("Alleen via Wi-Fi")
                            ? "Pauzeert downloads automatisch op mobiel internet en hervat op Wi-Fi."
                    : "Zet aan om bij elke game zelf tussen Direct Turbo of TorBox te kiezen.";
        } else if (title.equals("Bronnen")) {
            hint = action.startsWith("BlueRoms") ? BlueRoms.PLATFORMS.size() + " consoles · Covers, screenshots & hoge snelheid"
                    : action.startsWith("HexRom") ? "3DS, Wii, GameCube, PS2, PSP, GBA, N64 en meer · directe ZIP"
                    : action.startsWith("ConsoleROMs") ? "51 retro consoles · directe ZIP-archieven"
                    : action.startsWith("Retrostic") ? Retrostic.PLATFORMS.size() + " retro consoles · directe ZIP-archieven"
                    : action.startsWith("PS2 CHD") ? "PlayStation 2 in compact CHD-formaat · direct speelbaar"
                    : action.startsWith("Bron kiezen")
                            ? "Standaard kiest DuoShop automatisch. Zet aan om zelf te kiezen bij Download."
                    : action.startsWith("Regio-voorkeur")
                            ? "Geeft voorrang aan USA (60Hz NTSC), Europa (PAL) of Japan bij meerdere uitgaven."
                    : "Vernieuwt alle ingeschakelde ROM-bronnen direct.";
        } else if (title.equals("Sorteren & filteren")) {
            hint = action.startsWith("Verras me") ? "Opent direct een top-beoordeeld spel dat je nog niet hebt."
                    : action.startsWith("Genre") ? "Toon alleen spellen in één gekozen genre."
                    : action.startsWith("Regio") ? "Toon alleen USA-, Europa- of Japan-uitgaven."
                    : action.startsWith("Alleen directe") ? "Toon alleen spellen met directe Turbo HTTPS-download (⚡)."
                    : action.startsWith("Alleen nog niet") ? "Verbergt spellen die al in je ROM-map staan."
                    : action.startsWith("Alle filters") ? "Zet sortering en filters terug naar standaard."
                    : "Sorteert de huidige spellenlijst direct opnieuw.";
        } else if (title.equals("Back-up & herstel")) {
            hint = "Slaat alleen favorieten en instellingen op — nooit API-sleutels of wachtwoorden.";
        } else if (title.equals("Regio-voorkeur") || title.equals("Regio")) {
            hint = "NTSC (USA) draait op 60Hz; Europa (PAL) heeft vaker Nederlandse of Europese talen.";
        } else if (title.equals("Knoppenindeling")) {
            hint = "Past knop-hints (Y/X) en sneltoetsen dynamisch aan je controller aan.";
        } else if (title.equals("BlueRoms & catalogus")) {
            String[] tips = {"Haal direct de nieuwste spellen op van BlueRoms.",
                    "Laad de volgende pagina spellen van BlueRoms.",
                    "No-Intro en Redump vullen extra consoles aan."};
            if (n < tips.length)
                hint = tips[n];
        } else if (code != null) {
            glyph = "sys:" + code;
            hint = Systems.policy(m.prefs, code);
            if (action.startsWith("Eigen ROM-map"))
                hint = "Een eigen map krijgt voorrang op de hoofdmap.";
            if (action.startsWith("Eigen map los"))
                hint = "Opgeslagen spellen blijven op hun plek.";
        } else if (title.startsWith("Updates")) {
            hint = n == 0    ? "Controleert SHA-256, versie en handtekening · geen token nodig."
                    : n == 1 ? "Open de nieuwste release direct in je browser."
                    : n == 2 ? "Alleen nodig als je de anonieme GitHub-limiet raakt."
                             : "Verwijdert je optionele GitHub-token van dit toestel.";
        } else if (title.equals("Geluid en muziek"))
            hint = "UI-geluiden en achtergrondmuziek voor DuoShop.";
        else if (title.equals("TorBox koppelen") || title.equals("Inloggen bij TorBox"))
            detail = "Open TorBox Instellingen, kopieer je API-sleutel en DuoShop vult hem vanzelf in.";
        else if (title.startsWith("ZIP   ·")) {
            String system = title.substring("ZIP   ·   ".length());
            glyph = "sys:" + system;
            hint = Systems.target(m.prefs, system) + "   ·   " + Systems.folder(system);
        } else if (title.startsWith("Eén bestand") && m.job != null) {
            heading = m.job.title;
            detail = action;
            hint = Systems.path(m.prefs, m.job.system);
        } else if (title.equals("Thema")) {
            detail = n == 0  ? "Lichte panelen en donkere letters."
                    : n == 1 ? "Donkere panelen en lichte letters."
                             : "Automatisch met Android wisselen.";
            hint = "Je keuze geldt voor beide schermen.";
        } else if (d == m.modeDialog && n == 0) {
            heading = m.duoMode() ? "Duo" : "Eén scherm";
            hint = "Tik of kies met links en rechts.";
        } else if (d == m.modeDialog && n == 1) {
            heading = m.listView() ? "Rij (oneindige lijst)" : "Raster (grote tegels)";
            hint = "Past zich automatisch aan de grootte van elk scherm aan.";
        } else if (title.equals("Zichtbare platformen")) {
            String sysCode = Systems.canonical(heading);
            if (sysCode != null)
                glyph = "sys:" + sysCode;
            hint = Systems.follows(m.prefs) ? "Volgt je ES-DE-hoofdmap" : "Handmatige selectie";
            if (action.startsWith("Hoofdmap volgen"))
                detail = Systems.follows(m.prefs)
                        ? "Alleen bekende submappen in de hoofdmap zijn zichtbaar."
                        : "Je kiest zelf welke consoles zichtbaar zijn.";
            else if (action.startsWith("Hoofdmap opnieuw"))
                detail = "Controleert alleen de directe submappen van je gekozen boom.";
            else if (action.contains("Mapconflict"))
                hint = "Pas de mapnaam in je hoofdmap aan";
        } else if (title.equals("Opslag en uitpakken")) {
            hint = n == 0    ? "Een eigen systeemmap heeft altijd voorrang."
                    : n == 1 ? "Bepaal welke consoles zichtbaar zijn."
                    : n == 2 ? "Na uitpakken ruimt DuoShop de tijdelijke ZIP op."
                    : n == 4 ? "Controleert lokaal welke BIOS-bestanden klaarstaan — nooit downloads."
                    : n == 5 ? "Exporteer of herstel je favorieten en instellingen (zonder sleutels)."
                             : "Opslag op het toestel of een SD-kaart.";
        } else if (title.startsWith("TorBox   ·")) {
            String[] tips = {"Controleer direct je verbinding, abonnement en geldigheid.",
                    "Toon of verberg je eigen TorBox-bibliotheek in de winkel.",
                    "Laad de volgende honderd resultaten per soort.", "Je online bestanden blijven staan."};
            if (n < tips.length)
                detail = tips[n];
        }
        if (heading.isEmpty())
            heading = title;
        if (detail.isEmpty() && !hint.isEmpty()) {
            detail = hint;
            hint = "";
        } else if (detail.isEmpty()) {
            detail = "Maak je keuze op het bedieningsscherm.";
        }
        Showcase.backdrop(c, null, w, h, false);
        int color = Sheets.tone(glyph);
        float x = w * .5f;
        String topSection = title.replace('\n', ' ').split("   ·   ", 2)[0].trim();
        Showcase.drawTopBar(c, m, w, topSection, null, hits);
        RectF frame = new RectF(w * .084f, h * .182f, w * .916f, h * .912f);
        c.drawRoundRect(frame.left, frame.top + 3.5f, frame.right, frame.bottom + 3.5f,
                18, 18, fill(night ? 0xff05070c : 0xffcbc4b4));
        shadow(c, frame, 18, 3.5f, night ? 0x55000000 : 0x221c2434);
        c.drawRoundRect(frame, 18, 18, fill(surface));
        stroke(c, frame, 18, 1.4f, border);
        float cy = h * .335f;
        if (glyph.startsWith("sys:") && ConsoleIcons.get(glyph.substring(4)) != null) {
            // Museum-grade retro console hardware showcase medallion on top screen!
            RectF plate = new RectF(x - 42, cy - 36, x + 42, cy + 36);
            c.drawRoundRect(plate, 20, 20, fill(night ? mix(0xff1e273c, color, .22f) : mix(WHITE, color, .10f)));
            stroke(c, plate, 20, 2f, mix(color, WHITE, night ? .22f : .30f));
            ConsoleIcons.draw(c, glyph.substring(4), x, cy, 56);
        } else {
            c.drawCircle(x, cy, 35, fill(mix(surface, color, .16f)));
            c.drawCircle(x, cy, 28, gradient(x, cy - 25, x, cy + 25, mix(color, WHITE, .13f), color));
            icon(c, glyph, x, cy, 32, WHITE);
        }
        spark(c, x - 50, cy - 13, 7, mix(color, WHITE, .15f));
        spark(c, x + 51, cy + 9, 5, mix(color, WHITE, .30f));
        lines(c, heading, x, h * .515f, w * .74f, h * .14f, 28, 2, ink, display);
        lines(c, detail, x, h * (hint.isEmpty() ? .70f : .665f), w * .70f, h * .15f, 17f, 3, soft, body);
        if (!hint.isEmpty()) {
            RectF pillRect = new RectF(x - w * .39f, h * .765f, x + w * .39f, h * .882f);
            c.drawRoundRect(pillRect, 14, 14, fill(mix(surface, color, night ? .20f : .11f)));
            stroke(c, pillRect, 14, 1f, mix(border, color, .35f));
            lines(c, hint, x, h * .824f, w * .72f, h * .10f, 13f, 2, night ? ink : NAVY, bold);
        }
    }
}
