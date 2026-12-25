package nl.duodeck;
import static nl.duodeck.Scene.*;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.AdapterView;
import android.widget.ListView;
import java.util.*;

/**
 * Upper screen while a list or a question is open: a page that tells what the chosen row does, with a
 * picture that stands up next to it. The rows themselves are on the lower screen.
 */
final class ContextCard extends Delen.Vak {
    private final Schrift.Staander staander = new Schrift.Staander();
    private final long begin = android.os.SystemClock.uptimeMillis();
    final Main m;
    final AlertDialog d;
    final Showcase.HitMap hits = new Showcase.HitMap();
    final ListView observedList;
    final android.widget.AdapterView.OnItemSelectedListener selectedListener;
    float lastScale = 1f;
    float downX, downY;
    private final Veeg veeg = new Veeg();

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
            selectedListener = new android.widget.AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(android.widget.AdapterView<?> a) {
                }
                public void onItemSelected(AdapterView<?> a, View child, int n, long id) {
                    if (m.current == d && n >= 0) {
                        m.option = n;
                        if (m.nav.page != null)
                            m.nav.page.row = n;
                    }
                    invalidate();
                }
            };
            list.setOnItemSelectedListener(selectedListener);
        } else {
            observedList = null;
            selectedListener = null;
        }
    }

    private int activeRow() {
        return m.rijNu();
    }

    @Override
    protected void onDetachedFromWindow() {
        // this card can go long after the page for one screen took over the list
        if (observedList != null && observedList.getOnItemSelectedListener() == selectedListener)
            observedList.setOnItemSelectedListener(null);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (m.current != d)
            return super.onTouchEvent(e);
        int a = e.getActionMasked();
        if (lastScale > 0f && veeg.volg(e, e.getX() / lastScale, e.getY() / lastScale,
                    ViewConfiguration.get(getContext()).getScaledTouchSlop() / lastScale, m.toneelNu(), this))
            return true;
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
                    int n = activeRow();
                    Library.Item it = m.libraryMgr.selectedItem(n);
                    if (Showcase.handleTap(m, hits, it != null ? it.resolved : null, ax, ay))
                        return true;
                }
                Catalog.Game game = m.currentGame;
                if (game != null) {
                    int n = activeRow();
                    if (m.versions != null && n >= 0 && n < m.versions.size())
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

    /** The words of this card as they were gathered for the last new page. */
    private String[] woorden;
    private List<String> plakkers;

    @Override
    void beeld(Canvas c) {
        if (m.current != d || getWidth() <= 0 || getHeight() <= 0)
            return;
        float scale = Math.min(getWidth() / 630f, getHeight() / 355f), w = getWidth() / scale,
              h = getHeight() / scale;
        lastScale = scale;
        c.scale(scale, scale);
        if (delen.nieuw)
            hits.clear();
        else if (woorden != null) {
            teken(c, w, h, woorden[0], woorden[1], woorden[2], woorden[3], woorden[4], plakkers);
            return;
        }
        woorden = null;
        ListView list = d.getListView();
        int n = activeRow();
        lees(m.currentGame != null ? displayTitle(m.currentGame) + ", " + Systems.label(m.currentGame.system) : Nav.label(m.currentTitle));
        if (m.gameInfoMgr != null && m.gameInfoMgr.visible()) {
            m.gameInfoMgr.drawTopCard(c, w, h);
            return;
        }
        if (m.libraryMgr != null && m.libraryMgr.visible()) {
            m.libraryMgr.drawTopCard(c, w, h, n, hits);
            return;
        }
        if (m.downloadsMgr != null && m.downloadsMgr.visible()) {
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
            // the scenery and the binding fill the page to its edges
            Showcase.draw(c, m, game, w, h, 1, false, hits);
            return;
        }
        String title = m.currentTitle;
        String detail = parts.length < 2 ? "" : parts[1];
        String hint = "", action = parts[0].replace("＋   ", "").replace("☆   ", "").replace("★   ", "");
        String code = Systems.canonical(title), glyph = Sheets.symbol(itemObj == null ? title : action);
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
                    : action.startsWith("ROMSFUN") ? "Breed aanbod voor nieuwere en retroconsoles · directe ZIP"
                    : action.startsWith("HexRom") ? "3DS, Wii, GameCube, PS2, PSP, GBA, N64 en meer · directe ZIP"
                    : action.startsWith("Edge Emulation") ? "No-Intro-bibliotheek voor Nintendo, Sega en handhelds · directe ZIP"
                    : action.startsWith("ConsoleROMs") ? "37 retro consoles · directe ZIP-archieven"
                    : action.startsWith("Retrostic") ? Retrostic.PLATFORMS.size() + " retro consoles · directe ZIP-archieven"
                    : action.startsWith("PS2 CHD") ? "PlayStation 2 in compact CHD-formaat · direct speelbaar"
                    : action.startsWith("Internet Archive") ? "No-Intro-collecties voor 20 retroconsoles · directe ZIP of 7Z"
                    : action.startsWith("Bron kiezen")
                            ? "Standaard kiest DuoShop automatisch. Zet aan om zelf te kiezen bij Download."
                    : action.startsWith("Regio-voorkeur")
                            ? "Geeft voorrang aan USA (60Hz NTSC), Europa (PAL) of Japan bij meerdere uitgaven."
                    : action.startsWith("Bronnen verversen")
                            ? "Vernieuwt alle ingeschakelde ROM-bronnen direct."
                    : "Kies uit welke bronnen DuoShop spellen ophaalt.";
        } else if (title.equals("Sorteren & filteren")) {
            hint = action.startsWith("Verras me") ? "Opent direct een top-beoordeeld spel dat je nog niet hebt."
                    : action.startsWith("Genre") ? "Toon alleen spellen in één gekozen genre."
                    : action.startsWith("Regio") ? "Toon alleen USA-, Europa- of Japan-uitgaven."
                    : action.startsWith("Alleen directe") ? "Toon alleen spellen met directe Turbo HTTPS-download."
                    : action.startsWith("Alleen nog niet") ? "Verbergt spellen die al in je ROM-map staan."
                    : action.startsWith("Alle filters") ? "Zet sortering en filters terug naar standaard."
                    : "Sorteert de huidige spellenlijst direct opnieuw.";
        } else if (title.equals("Back-up & herstel")) {
            hint = "Slaat alleen favorieten en instellingen op — nooit API-sleutels of wachtwoorden.";
        } else if (title.equals("Regio-voorkeur") || title.equals("Regio")) {
            hint = "NTSC (USA) draait op 60Hz; Europa (PAL) heeft vaker Nederlandse of Europese talen.";
        } else if (title.equals("Knoppenindeling")) {
            hint = "Past knop-hints (Y/X) en sneltoetsen dynamisch aan je controller aan.";
        } else if (code != null) {
            glyph = "sys:" + code;
            hint = Systems.policy(m.prefs, code);
            if (action.startsWith("Eigen ROM-map"))
                hint = "Een eigen map krijgt voorrang op de hoofdmap.";
            if (action.startsWith("Eigen map los"))
                hint = "Opgeslagen spellen blijven op hun plek.";
        } else if (title.equals("Updates & DLC")) {
            glyph = "download";
            hint = action.startsWith("Alles in wachtrij")
                    ? "Zet alles wat nog ontbreekt in één keer in de wachtrij."
                    : action.startsWith("Update- & DLC-map")
                            ? "Kies of wijzig de opslagmap voor updates en DLC van deze console."
                    : action.contains("Opgeslagen") ? "Staat al in je map."
                    : action.contains("In wachtrij") || action.contains("Bezig met") ? "Bekijk deze download."
                    : "Download deze update of DLC naar je ingestelde map.";
        } else if (title.startsWith("Updates & DLC · ")) {
            glyph = "trash";
            hint = action.startsWith("Alle updates & DLC")
                    ? "Verwijdert alle losse updates en DLC van dit spel · basisspel blijft intact."
                    : "Verwijdert alleen dit losse update-/DLC-bestand · basisspel blijft staan.";
        } else if (title.startsWith("Update- & DLC-map")) {
            glyph = "folder";
            hint = action.startsWith("Aparte map naast")
                    ? "Onzichtbaar voor Cocoon, ES-DE en Daijisho · ideaal voor Eden & Sudachi."
                    : action.startsWith("Binnen ")
                            ? "Met noload.txt en .nomedia voor ES-DE en Cocoon met Submappen uit."
                            : action.startsWith("Zelf een map")
                                    ? "Kies een eigen map op je toestel of SD-kaart."
                                    : "Laat DuoShop bestaande Update- en DLC-mappen weer zelf herkennen.";
        } else if (title.equals("Updates")) {
            hint = n == 0    ? "Controleert SHA-256, versie en handtekening · geen token nodig."
                    : n == 1 ? "Open de nieuwste release direct in je browser."
                    : n == 2 ? "Alleen nodig als je de anonieme GitHub-limiet raakt."
                             : "Verwijdert je optionele GitHub-token van dit toestel.";
        } else if (title.equals("Geluid en muziek"))
            hint = "UI-geluiden en achtergrondmuziek voor DuoShop.";
        else if (title.equals("Inloggen bij TorBox"))
            detail = "Open je TorBox-instellingen en kopieer je sleutel; DuoShop vult hem vanzelf in. Hij blijft op dit toestel.";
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
            detail = m.duoMode() ? "Het spel staat op het ene scherm, de bediening op het andere." : "Alles staat samen op één scherm.";
            hint = "Wissel met links en rechts, of tik.";
        } else if (d == m.modeDialog && n == 1) {
            heading = m.listView() ? "Rij (oneindige lijst)" : "Raster (grote tegels)";
            detail = m.listView() ? "Spellen onder elkaar, met bij elk spel meer gegevens." : "Hoezen naast elkaar, zoveel als er op de plank passen.";
            hint = "Wissel met links en rechts, of tik.";
            glyph = m.listView() ? "list" : "grid";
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
                    : n == 2 ? "Na uitpakken ruimt DuoShop de tijdelijke ZIP op."
                    : n == 4 ? "Sleutels en wachtwoorden gaan nooit mee." : "";
        } else if (title.startsWith("TorBox   ·")) {
            hint = action.startsWith("Account controleren")
                    ? "Controleer direct je verbinding, abonnement en geldigheid."
                    : action.startsWith("Account loskoppelen")
                            ? "Je online bestanden in TorBox blijven gewoon staan."
                    : action.startsWith("Meer ")
                            ? "Laad de volgende 100 TorBox-bestanden per type."
                            : "Toon of verberg je eigen TorBox-bibliotheek in de winkel.";
        }
        if (heading.isEmpty())
            heading = Nav.label(title);
        String uitleg = uitleg(title, heading, parts.length > 1 ? parts[1] : "");
        if (!uitleg.isEmpty()) {
            // what is chosen now stands in the row itself, on the other screen; only a few pages add to that
            if (!title.equals("Opslag en uitpakken") && !(title.equals("Instellingen") && n == 0))
                hint = "";
            detail = uitleg;
        } else if (!hint.isEmpty() && (detail.isEmpty() || parts.length > 1 && detail.equals(parts[1]) && !systems && code == null)) {
            // the row itself already shows its second line on the lower screen
            detail = hint;
            hint = "";
        } else if (detail.isEmpty())
            detail = list == null ? d.getWindow().getDecorView().findViewWithTag("input") != null ? "Typen doe je op het andere scherm."
                    : lezen(d) ? "Lees het bericht op het andere scherm." : "Je antwoord geef je op het andere scherm."
                                  : "Maak je keuze op het bedieningsscherm.";
        if (hint.equals(detail) || title.startsWith("Geluid"))
            hint = "";
        if (list == null)
            // the question or the message carries its own title, on the other screen
            heading = "";
        if (Inktdoos.open(m)) {
            heading = Inktdoos.naam();
            detail = "Zo zien de knoppen, de rug van het schrift en Dop eruit.";
        }
        List<String> labels = new ArrayList<>();
        String console = uitleg.isEmpty() && glyph.startsWith("sys:") && code == null && !title.startsWith("ZIP") ? glyph.substring(4) : null;
        if (console != null && title.equals("Kies basissysteem")) {
            detail = "Je nieuwe systeem krijgt dezelfde formaten.";
            hint = "";
        } else if (console != null && !action.contains("Mapconflict")) {
            // Where a game for this console ends up and what happens to its ZIP. No number of games: the feeds
            // only hold what was fetched for the filter or the search of this moment.
            String rij = parts.length > 1 ? parts[1] : "", waar = Systems.path(m.prefs, console);
            boolean map = !waar.equals("Nog een map kiezen");
            int eigen = m.ownedCount(console);
            detail = Systems.policy(m.prefs, console);
            hint = map && !rij.contains(waar) ? waar : "";
            if (!map && !rij.contains("Map: "))
                labels.add("folder|Map: " + Systems.subfolder(m.prefs, console));
            if (eigen > 0 && !rij.contains(" in je map"))
                labels.add("check|" + eigen + (eigen == 1 ? " spel" : " spellen") + " in je map");
        }
        lees((heading.isEmpty() ? "" : heading + (heading.endsWith("?") ? " " : ". ")) + regel(detail));
        woorden = new String[] {title, heading, regel(detail), regel(hint), glyph};
        plakkers = labels;
        teken(c, w, h, title, heading, woorden[2], woorden[3], glyph, labels);
    }
    /** What a screen reader says about this card. */
    private void lees(String s) {
        if (!s.contentEquals(getContentDescription() == null ? "" : getContentDescription()))
            setContentDescription(s);
    }
    /** One running line: rows keep their words apart with hard spaces, which would break in odd places here. */
    /** True for a window with one button: there is nothing to answer, only something to read. */
    private static boolean lezen(android.app.AlertDialog d) {
        int n = 0;
        for (int id = -3; id < 0 && d != null; id++)
            if (d.getButton(id) != null && d.getButton(id).getVisibility() == VISIBLE && d.getButton(id).length() > 0)
                n++;
        return n == 1;
    }
    private static String regel(String s) {
        return s.replace("\n", " · ").replace('\u00a0', ' ').replaceAll(" {2,}", " ").replace("· ·", "·").trim().replace(" · ", "\u00a0· ");
    }

    /** What a row is good for, in other words than the row itself already uses. Empty when there is nothing to add. */
    static String uitleg(String title, String heading, String regel) {
        String t = title.split("   ·   ", 2)[0], k = heading;
        if (Systems.canonical(t) != null)
            return k.startsWith("Bekijk catalogus") ? "Alle spellen van deze console bij elkaar."
                    : k.startsWith("Platform uit") ? "Je spellen en mappen blijven gewoon staan. Hier zet je de console ook weer aan."
                    : k.startsWith("Platform in") ? "De console komt terug in de winkel en in je lijst met systemen."
                    : k.startsWith("Eigen ROM-map") ? "Een eigen map krijgt voorrang op de hoofdmap."
                    : k.startsWith("ZIP") ? "Uitpakken laat alleen de spelbestanden over. Bewaren houdt de ZIP heel, handig voor arcade."
                    : k.startsWith("Formaten") ? "Welke bestanden DuoShop herkent en in welke map ze komen."
                    : k.startsWith("Eigen map los") ? "De console gebruikt daarna weer je hoofdmap." : "";
        switch (t) {
            case "Archief":
                return "Hier zitten meer spellen in. Kies het spel dat je wilt; de rest wordt niet uitgepakt.";
            case "Systemen":
            case "Systeemmappen":
            case "Kies systeem":
            case "Zichtbare platformen":
                return k.startsWith("Zoek ") ? "Typ een paar letters en je ziet alleen de consoles die passen."
                        : k.startsWith("Hoofdmap kiezen") ? "Daarna laat de winkel precies de consoles zien waar je al een map voor hebt." : "";
            case "Downloadmethode":
                return k.startsWith("Automatisch") ? "DuoShop kiest per spel. Je hoeft er niets voor in te stellen."
                        : k.startsWith("Direct") ? "Haalt een spel rechtstreeks bij de bron op. Valt de verbinding weg, dan gaat hij verder waar hij was."
                        : k.startsWith("TorBox") ? "TorBox haalt het spel op en jij downloadt het daar. Hiervoor heb je een account nodig."
                        : k.startsWith("Alleen via Wi-Fi") ? "Spaart je databundel: grote spellen wachten tot er Wi-Fi is."
                                                          : "Handig als je de ene keer Direct en de andere keer TorBox wilt.";
            case "Bronnen":
                return k.startsWith("BlueRoms") ? "Met covers, schermafbeeldingen en hoge snelheid."
                        : k.startsWith("ROMSFUN") ? "Grote verzameling voor handhelds en consoles, zonder account."
                        : k.startsWith("HexRom") ? "Nieuwere consoles en handhelds, zonder account."
                        : k.startsWith("Edge Emulation") ? "No-Intro-verzameling met snelle directe ZIP-downloads."
                        : k.startsWith("ConsoleROMs") || k.startsWith("Retrostic") ? "Vooral oudere consoles, zonder account."
                        : k.startsWith("PS2 CHD") ? "Kleinere bestanden die je emulator meteen kan openen."
                        : k.startsWith("Internet Archive") ? "Twintig No-Intro-sets rechtstreeks uit het archief."
                        : k.startsWith("Bron kiezen") ? "Vraagt bij elke download van welke bron je het spel wilt."
                        : k.startsWith("Regio-voorkeur") ? "Zijn er meer uitgaven van een spel, dan staat deze regio vooraan."
                        : k.startsWith("Bronnen verversen") ? "Haalt alles op wat er sinds de vorige keer bij is gekomen." : "";
            case "Sorteren & filteren":
                return k.startsWith("Verras me") ? "Geen idee wat je wilt spelen? Laat DuoShop kiezen."
                        : k.startsWith("Regio") ? "Zo zie je alleen uitgaven die bij jouw taal of tv passen."
                        : k.startsWith("Alleen directe") ? "Deze spellen haal je binnen zonder TorBox-account."
                        : k.startsWith("Alleen nog niet") ? "Zo blijft over wat je nog kunt ontdekken."
                        : k.startsWith("Alle filters") ? "Je ziet daarna weer alles, met het populairste vooraan." : "";
            case "Back-up & herstel":
                return k.startsWith("Back-up opslaan") ? "Handig voor een nieuw toestel. Je koppelt TorBox daar zelf opnieuw."
                                                       : "Zet je hartjes, je inktkleur en je andere keuzes weer zoals ze waren.";
            case "Updates":
                return k.startsWith("Controleren") ? "Elke update wordt eerst nagekeken op versie, SHA-256 en handtekening."
                        : k.startsWith("Handmatig") ? "Voor als de gewone weg niet lukt. Je haalt het bestand dan zelf binnen."
                        : k.startsWith("Optioneel") || k.startsWith("GitHub-token v") ? "Met een eigen token mag DuoShop vaker bij GitHub kijken." : "";
            case "ZIP":
                return k.startsWith("Automatisch") ? "Je emulator kan het spel meteen openen. De ZIP zelf wordt daarna opgeruimd."
                        : k.startsWith("ZIP bewaren") ? "Voor emulators die zelf in een ZIP kijken. Er wordt niets uitgepakt."
                        : k.startsWith("Standaard") ? "Verander je later de keuze voor alle consoles, dan gaat deze console mee." : "";
            case "Map & opties":
                return k.startsWith("ROM-map") ? "Kies een andere map voor deze console, of bepaal wat er met een ZIP gebeurt."
                        : k.startsWith("Versies") ? "Een spel komt vaak in meer landen uit. Kies welke uitgave je wilt."
                        : k.startsWith("Volledige") ? "Alles wat de bron van dit spel weet, met de foto's erbij." : "";
            case "Kies downloadmethode":
                return k.startsWith("Automatisch") ? "DuoShop zoekt uit welke weg voor dit spel het snelst is."
                        : k.startsWith("Direct") ? "Haalt dit spel rechtstreeks bij de bron op. Valt de verbinding weg, dan gaat hij later verder."
                        : k.startsWith("TorBox") ? "TorBox haalt dit spel op en jij downloadt het daar." : "";
            case "Instellingen":
                return k.startsWith("Downloadmethode") ? "Bepaalt hoe spellen binnenkomen: rechtstreeks van de bron of via TorBox."
                        : k.startsWith("TorBox") ? "Koppel je eigen TorBox-account. Zonder account kun je gewoon rechtstreeks downloaden."
                        : k.startsWith("Bronnen") ? "Kies uit welke lijsten de winkel zijn spellen haalt."
                        : k.startsWith("Opslag") ? "Kies je ROM-map, welke consoles je ziet en of ZIP-bestanden worden uitgepakt."
                        : k.startsWith("Beeld") ? "Eén scherm of Duo, raster of rij, thema, inktkleur, geluid en je controller."
                        : "Kijkt of er een nieuwere DuoShop is en zet hem voor je klaar.";
            case "Beeld en bediening":
                return k.startsWith("Boven en onder") ? "De winkel en de bediening ruilen van scherm. Kies het nog eens om terug te ruilen."
                        : k.startsWith("Tweede scherm") ? "Kies welk aangesloten scherm de bediening krijgt."
                        : k.startsWith("Geluid") ? "Klikgeluiden, winkelmuziek en het volume. Eigen muziek kan ook."
                        : k.startsWith("Thema") ? "Je schrift bij daglicht of in het donker. Systeem volgt vanzelf Android."
                        : k.startsWith(Inktdoos.TITEL) ? "Zestien potloden liggen klaar. Je ziet elke kleur meteen op een voorbeeld."
                        : k.startsWith("Knoppen") ? "Welke letter op je controller favoriet is en welke zoekt."
                        : k.startsWith("Bediening") ? "Een spiekbriefje met alle knoppen en gebaren." : "";
            case "Geluid en muziek":
                return k.startsWith("UI-geluiden") ? "Zet ze uit als je liever in stilte bladert."
                        : k.startsWith("Achtergrond") ? "Een eigen nummer kan ook."
                        : k.startsWith("Muziekvolume") ? "Elke druk zet de muziek een stapje harder. Na het hardste begint het weer zacht."
                        : k.startsWith("Eigen") ? "Laat DuoShop je eigen nummer spelen, zolang het bestand op dit toestel staat."
                        : k.startsWith("Standaard") ? "Zet je eigen nummer opzij en speelt weer de winkelmuziek." : "";
            case "Opslag en uitpakken":
                return k.startsWith("Hoofdmap") ? "De map waarin al je spellen terechtkomen, per console een eigen submap."
                        : k.startsWith("Zichtbare") ? "Welke consoles je in de winkel ziet."
                        : k.startsWith("ZIP") ? "Pakt een download meteen uit, zodat je emulator hem kan openen."
                        : k.startsWith("Per systeem") ? "Voor een console die het net iets anders moet dan de rest."
                        : k.startsWith("Back-up") ? "Handig bij een nieuw toestel of na opnieuw installeren."
                        : k.startsWith("Eigen systeem") ? "Voor een console die er nog niet bij staat."
                        : k.startsWith("Hoe werken") ? "Welke mapnamen DuoShop herkent en wat je dan ziet." : "";
            case "Bladeren":
                return k.startsWith("Alle spellen") ? "Alles uit je bronnen bij elkaar." : "";
            case "Genre":
                return k.startsWith("Alle") ? "Laat elk genre zien." : "Laat alleen spellen uit dit genre zien.";
            case "Ga naar letter":
                return "Springt naar de eerste titel met deze letter.";
            case "Tweede scherm kiezen":
                return "Op dit scherm komt straks de bediening.";
            default:
                return "";
        }
    }

    private void teken(Canvas c, float w, float h, String title, String heading, String detail, String hint,
            String glyph, List<String> labels) {
        RectF vak = new RectF(0, 0, w, h);
        float stip = Schrift.stip(c, vak), px = Papier.px(c), voet = h * .865f, cx = w * Schrift.PLEK;
        Schrift.tafel(c, vak, this, false);
        if (Inktdoos.open(m)) {
            int oud = Papier.accent;
            Integer proef = Inktdoos.proef();
            Papier.accent = proef == null ? oud : proef;
            Schrift.dop(c, this, begin, false, cx, voet, stip);
            Papier.accent = oud;
        } else if (glyph.equals("dop"))
            Schrift.dop(c, this, begin, true, cx, voet, stip);
        else
            staander.teken(c, this, glyph, cx, voet, stip, 80);
        Schrift.tafel(c, vak, this, true);
        delen.deel(c, k -> {
            Papier.spiraal(k, 0, 0, h, px * 8);
            String deel = title.replace('\n', ' ').split("   ·   ", 2)[0].trim();
            // where you are only needs a label of its own when the title below says something else
            Showcase.drawTopBar(k, m, w, deel.equals(heading) ? null : deel, null, hits);
        });
        delen.deel(c, k -> papier(k, w, h, heading, detail, hint, labels));
    }
    /** The heading and the card with the explanation. */
    private void papier(Canvas c, float w, float h, String heading, String detail, String hint, List<String> labels) {
        float px = Papier.px(c);
        float x = Showcase.KANT, breed = w * .53f - x;
        float y = heading.isEmpty() ? 62 : Papier.titel(c, heading, x, 58, breed, h * .27f, 38, 21, 2, 1) + 16;
        float onder = h - 24, rand = 13, label = labels.isEmpty() ? 0 : 34;
        android.text.StaticLayout groot, klein = null;
        float maat = 21;
        while (true) {
            groot = blok(detail, body, maat, Papier.inkt, breed - rand * 2);
            klein = hint.isEmpty() ? null : blok(hint, bold, Math.max(13, maat - 6), Papier.inkt2, breed - rand * 2);
            float hoog = groot.getHeight() + rand * 2 + (klein == null ? 0 : klein.getHeight() + 14);
            if (y + hoog + label <= onder || maat <= 14)
                break;
            maat -= 1;
        }
        float hoog = groot.getHeight() + rand * 2 + 2 + (klein == null ? 0 : klein.getHeight() + 15);
        RectF kaart = new RectF(x, y, x + breed, Math.min(onder - label, y + hoog));
        Papier.kaart(c, kaart, 7, Papier.kaart, Papier.rand, 2);
        Papier.tape(c, kaart.right - 46, kaart.top, 56, 13, 3, Papier.accent);
        c.save();
        c.clipRect(kaart);
        c.translate(kaart.left + rand, kaart.top + rand);
        groot.draw(c);
        if (klein != null) {
            float t = groot.getHeight() + 7;
            for (float q = 0; q < breed - rand * 2; q += px * 4) c.drawRect(q, t, q + px * 2, t + px, fill(Papier.zacht));
            c.translate(0, t + 8);
            klein.draw(c);
        }
        c.restore();
        float ly = kaart.bottom + 21, lx = x;
        for (String s : labels) {
            int i = s.indexOf('|');
            float b = Papier.etiketBreed(s.substring(0, i), s.substring(i + 1), 25);
            if (lx > x && lx + b > x + breed) {
                lx = x;
                ly += 31;
                if (ly + 13 > h - 8)
                    break;
            }
            lx += Papier.etiket(c, s.substring(0, i), s.substring(i + 1), lx, ly, 25, Papier.kaart, Papier.inkt, breed) + 8;
        }
    }
    private static android.text.StaticLayout blok(String tekst, Typeface letter, float maat, int kleur, float breed) {
        android.text.TextPaint t = new android.text.TextPaint(1);
        t.setTypeface(letter);
        t.setTextSize(maat);
        t.setColor(kleur);
        return android.text.StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, Math.max(1, (int) breed))
                .setIncludePad(false)
                .setLineSpacing(0, 1.06f)
                .setMaxLines(7)
                .setEllipsize(android.text.TextUtils.TruncateAt.END)
                .build();
    }
}
