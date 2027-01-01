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
            hint = action.startsWith("Downloads & bronnen") ? m.activeRomSummary()
                    : action.startsWith("TorBox") ? DownloadMethod.linkedSummary(m)
                    : action.startsWith("Opslag")
                            ? (m.prefs.contains("map." + Systems.ROOT)
                                    ? m.visibleActiveSystems().size() + " consoles"
                                    : "Kies eerst je ROM-map")
                    : action.startsWith("Beeld")
                            ? (m.dual() ? "Duo" : "Eén scherm") + "   ·   " + Main.THEMES[m.themeIndex()]
                    : action.startsWith("Updates") ? "DuoShop   ·   " + Updates.version(m)
                    : "";
        } else if (title.equals(SourceCheck.TITLE) && m.check != null) {
            if (n <= 0)
                heading = m.check.heading();
            hint = m.check.hint(n);
        } else if (title.equals("Downloads & bronnen") || title.equals("Bronnen")) {
            String srcHint = RomSources.uiHint(heading);
            hint = action.startsWith("Downloadroute")
                            ? DownloadMethod.summary(DownloadMethod.current(m.prefs))
                    : action.startsWith("Bronnen testen") ? SourceCheck.HINT
                    : action.startsWith("Alleen via Wi-Fi")
                            ? "Pauzeert downloads automatisch op mobiel internet en hervat op Wi-Fi."
                    : action.startsWith("Regio-voorkeur")
                            ? "Geeft voorrang aan USA (60Hz NTSC), Europa (PAL) of Japan bij meerdere uitgaven."
                    : action.startsWith("Automatisch verversen") ? IndexRefresh.HINT
                    : action.startsWith("Bronnen verversen")
                            ? "Vernieuwt alle ingeschakelde ROM-bronnen direct."
                    : !srcHint.isEmpty() ? srcHint
                    : "Kies je bronnen en stel downloads in.";
        } else if (title.equals("Sorteren & filteren")) {
            hint = action.startsWith("Verras me") ? "Opent direct een top-beoordeeld spel dat je nog niet hebt."
                    : action.startsWith("Genre") ? "Toon alleen spellen in één gekozen genre."
                    : action.startsWith("Regio") ? "Toon alleen USA-, Europa- of Japan-uitgaven."
                    : action.startsWith("Alleen directe") ? "Toon alleen spellen met directe Turbo HTTPS-download."
                    : action.startsWith("Alleen nog niet") ? "Verbergt spellen die al in je ROM-map staan."
                    : action.startsWith("Alle filters") ? "Zet sortering en filters terug naar standaard."
                    : action.startsWith("Ontbrekende") ? "Zet al je favorieten die je nog niet hebt in de wachtrij."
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
                    : action.contains("Opgeslagen") ? "Bekijk of verwijder het in Bibliotheek."
                    : action.contains("In wachtrij") || action.contains("Bezig met") ? "Bekijk deze download."
                    : "Download deze update of DLC naar je ingestelde map.";
        } else if (title.startsWith("Updates & DLC · ")) {
            glyph = "trash";
            hint = action.startsWith("Alle updates & DLC")
                    ? "Verwijdert alle losse updates en DLC van dit spel · basisspel blijft intact."
                    : "Verwijdert alleen dit losse update-/DLC-bestand · basisspel blijft staan.";
        } else if (title.startsWith("Update- & DLC-map")) {
            glyph = "folder";
            hint = action.startsWith("Zelf een map")
                    ? "Kies een eigen map op je toestel of SD-kaart."
                    : "Met de hoofdmap krijgt elk spel een map met Updates en DLC's. Je basisspellen blijven in hun eigen systeemmap.";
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
        } else if (title.equals("Zichtbare platformen")) {
            String sysCode = Systems.canonical(heading);
            if (sysCode != null)
                glyph = "sys:" + sysCode;
            hint = Systems.follows(m.prefs) ? "Volgt je ES-DE-hoofdmap" : "Handmatige selectie";
            if (action.startsWith("Hoofdmap volgen"))
                detail = Systems.follows(m.prefs)
                        ? "Alleen bekende submappen in de hoofdmap zijn zichtbaar."
                        : Systems.AUTO_FOLDERS;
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
                            : "Toon of verberg je eigen TorBox-bestanden in de winkel.";
        }
        if (heading.isEmpty())
            heading = Nav.label(title);
        String uitleg = uitleg(m, title, heading, parts.length > 1 ? parts[1] : "");
        if (!uitleg.isEmpty()) {
            // what is chosen now stands in the row itself, on the other screen; only a few pages add to that
            if (!title.equals("Opslag en uitpakken") && !(title.equals("Instellingen") && heading.startsWith("Downloads & bronnen")))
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
            if (title.startsWith("Systemen   ·") || title.equals("Zichtbare platformen")) {
                String providers = m.coverage().description(console);
                hint = hint.isEmpty() ? providers : hint + "\n" + providers;
            }
            if (!map && !rij.contains("Map: "))
                labels.add("folder|Map: " + Systems.subfolder(m.prefs, console));
            if (eigen > 0 && !rij.contains(" in je map"))
                labels.add("check|" + eigen + (eigen == 1 ? " spel" : " spellen") + " in je map");
        }
        heading = T.title(title, heading);
        detail = T.ui(detail);
        hint = T.ui(hint);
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
    static String uitleg(Main m, String title, String heading, String regel) {
        String t = title.split("   ·   ", 2)[0], k = heading;
        String setup = RomSetup.hint(t, k);
        if (!setup.isEmpty()) return setup;
        if (Systems.canonical(t) != null)
            return k.startsWith("Bekijk catalogus") ? "Alle spellen van deze console bij elkaar."
                    : k.startsWith("Zichtbare") ? "Daar zet je een console aan of uit. Je spellen en mappen blijven gewoon staan."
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
            case "Downloads & bronnen":
            case "Bronnen": {
                if (k.startsWith("Downloadroute"))
                    return DownloadMethod.summary(DownloadMethod.current(m.prefs));
                if (k.startsWith(SourceHealth.TITLE))
                    return SourceHealth.METHOD;
                if (k.startsWith("Bronnen testen"))
                    return SourceCheck.HINT;
                if (k.startsWith("Alleen via Wi-Fi"))
                    return "Spaart je databundel: grote spellen wachten tot er Wi-Fi is.";
                if (k.startsWith("Regio-voorkeur"))
                    return "Zijn er meer uitgaven van een spel, dan staat deze regio vooraan.";
                if (k.startsWith("Bronnen verversen"))
                    return "Haalt alles op wat er sinds de vorige keer bij is gekomen.";
                String srcHint = RomSources.uiHint(k);
                return !srcHint.isEmpty() ? srcHint : "";
            }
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
            case "ROM-map & opties":
                return k.startsWith("ROM-map") ? "Kies een andere map voor deze console, of bepaal wat er met een ZIP gebeurt."
                        : k.startsWith("Versies") ? "Een spel komt vaak in meer landen uit. Kies welke uitgave je wilt." : "";
            case "Instellingen":
                if (k.startsWith("Downloads & bronnen"))
                    return "Downloadroute · " + DownloadMethod.label(DownloadMethod.current(m.prefs));
                if (k.startsWith("TorBox") && DownloadMethod.strict(m.prefs))
                    return DownloadMethod.summary(DownloadMethod.STRICT);
                return k.startsWith("TorBox") ? "Koppel je eigen TorBox-account. Zonder account kun je gewoon rechtstreeks downloaden."
                        : k.startsWith("Opslag") ? "Kies je ROM-map, welke consoles je ziet en of ZIP-bestanden worden uitgepakt."
                        : k.startsWith("Beeld") ? "Eén scherm of Duo, thema, inktkleur, geluid en je controller."
                        : k.startsWith("Taal") ? "Kies de taal voor beide schermen."
                        : "Kijkt of er een nieuwere DuoShop is en zet hem voor je klaar.";
            case "Taal":
                return "De taal geldt voor beide schermen. Speltitels, bestandsnamen en mappen blijven hetzelfde.";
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
                        : k.startsWith("Systeemmappen") ? "Voor een console die het net iets anders moet dan de rest."
                        : k.startsWith("Back-up") ? "Handig bij een nieuw toestel of na opnieuw installeren."
                        : k.startsWith("Eigen systeem") ? "Voor een console die er nog niet bij staat."
                        : k.startsWith("Hoe werken") ? "Welke mapnamen DuoShop herkent en wat je dan ziet." : "";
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
        } else if (SourceCheck.TITLE.equals(title) && m.check != null && m.check.size() > 0)
            delen.deel(c, k -> board(k, m.check, activeRow(), cx, voet, w * .368f, Math.min(205, h * .58f), 1.24f));
        else if (glyph.equals("dop"))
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
    /** Keep every tested source in view while the lower list scrolls. A stable layout
     * avoids re-playing the stand animation on every status update. */
    static void board(Canvas c, SourceCheck check, int selected, float cx, float foot,
            float maxWidth, float maxHeight, float maxScale) {
        int count = check.size(), columns = count <= 2 ? count : count <= 6 ? 3 : count <= 8 ? 4 : 5;
        int lines = (count + columns - 1) / columns;
        float unit = Math.min(maxScale, Math.min(maxWidth / (columns * 41 + 24), maxHeight / (lines * 57 + 58)));
        c.save();
        c.translate(cx, foot);
        c.scale(unit, unit);
        float wide = columns * 41 + 24, high = lines * 57 + 51;
        RectF frame = new RectF(-wide / 2, -high, wide / 2, -4);
        int navy = 0xff141d35, paper = 0xfff7f6e8;
        Papier.kaart(c, frame, 9, paper, navy, 5);
        RectF panel = new RectF(frame.left + 5, frame.top + 6, frame.right - 5, frame.bottom - 5);
        Papier.vlak(c, panel, 6, navy);
        // Two mounting screws and a narrow label in the top of the case.
        float y = panel.top + 14;
        for (int side : new int[]{-1, 1})
            c.drawRect(side * (wide / 2 - 16) - 2, y - 2, side * (wide / 2 - 16) + 2, y + 2, fill(0xff9fa9c1));
        text(c, columns == 1 ? "TEST" : T.ui("BRONNEN"), 0, y, columns == 1 ? 10 : 14, wide - 42, paper, pixel, true);
        for (int i = 0; i < count; i++) {
            int line = i / columns, across = Math.min(columns, count - line * columns);
            float x = (i % columns - (across - 1) * .5f) * 41, top = frame.top + 35 + line * 57;
            int state = check.state(i + 1);
            boolean hot = selected == i + 1;
            if (hot) {
                Papier.vlak(c, new RectF(x - 20, top - 4, x + 20, top + 50), 5, paper);
                Papier.vlak(c, new RectF(x - 18, top - 2, x + 18, top + 48), 4, navy);
            }
            c.save();
            c.translate(x - 16, top);
            Schrift.vakje(c, check.badge(i + 1), 32);
            c.restore();
            int color = state == SourceCheck.OK ? Papier.GOED : state == SourceCheck.ISSUE ? Papier.GOUD
                    : state == SourceCheck.SKIP ? 0xffbbc5d8 : 0xff465675;
            Papier.vlak(c, new RectF(x - 15, top + 32, x + 15, top + 46), 3, color);
            if (state == SourceCheck.OK)
                icon(c, "check", x, top + 39, 12, navy);
            else
                text(c, state == SourceCheck.ISSUE ? "!" : state == SourceCheck.SKIP ? "–" : "...",
                        x, top + 39, 14, 25, state == SourceCheck.IDLE ? paper : navy, black, true);
        }
        c.restore();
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
