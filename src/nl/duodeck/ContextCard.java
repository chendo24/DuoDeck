package nl.duodeck;
import static nl.duodeck.Scene.*;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.ListView;
import java.util.*;

/**
 * Upper screen while a list or a question is open: a page that tells what the chosen row does, with a
 * picture that stands up next to it. The rows themselves are on the lower screen.
 */
final class ContextCard extends View {
    private final Schrift.Staander staander = new Schrift.Staander();
    private final long begin = android.os.SystemClock.uptimeMillis();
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
                    : n == 4 ? "Exporteer of herstel je favorieten en instellingen (zonder sleutels)."
                             : "Opslag op het toestel of een SD-kaart.";
        } else if (title.startsWith("TorBox   ·")) {
            String[] tips = {"Controleer direct je verbinding, abonnement en geldigheid.",
                    "Toon of verberg je eigen TorBox-bibliotheek in de winkel.",
                    "Laad de volgende honderd resultaten per soort.", "Je online bestanden blijven staan."};
            if (n < tips.length)
                detail = tips[n];
        }
        if (heading.isEmpty())
            heading = Nav.label(title);
        String[] stukken = action.split("   ·   ");
        String staat = code == null && !systems && stukken.length > 1 ? stukken[stukken.length - 1].trim() : "";
        String uitleg = uitleg(title, heading, parts.length > 1 ? parts[1] : "");
        if (d == m.modeDialog && n < 2)
            staat = "";
        if (!uitleg.isEmpty()) {
            if (hint.isEmpty() && !detail.equals(parts.length > 1 ? parts[1] : ""))
                hint = detail;
            detail = uitleg;
        } else if (!hint.isEmpty() && (detail.isEmpty() || parts.length > 1 && detail.equals(parts[1]) && !systems && code == null)) {
            // the row itself already shows its second line on the lower screen
            detail = hint;
            hint = "";
        } else if (detail.isEmpty())
            detail = list == null ? lezen(m.current) ? "Lees het bericht op het andere scherm."
                                                      : "Je antwoord geef je op het andere scherm." : "Maak je keuze op het bedieningsscherm.";
        if (hint.equals(detail) || title.startsWith("Geluid"))
            hint = "";
        if (Inktdoos.open(m)) {
            heading = Inktdoos.naam();
            detail = "Zo zien de knoppen, de rug van het schrift en Krabbel eruit.";
        }
        List<String> labels = new ArrayList<>();
        String console = glyph.startsWith("sys:") && code == null && !title.startsWith("ZIP") ? glyph.substring(4) : null;
        if (console != null) {
            // the console itself: how many games there are and where they go
            Integer n2 = aantal().get(console);
            int eigen = m.ownedCount(console);
            hint = title.startsWith("Systeemmappen") || title.startsWith("Kies systeem") ? detail : "";
            detail = n2 == null ? "Nog geen spellen gevonden in je bronnen." : n2 + (n2 == 1 ? " spel" : " spellen") + " in de winkel.";
            labels.add("folder|Map: " + Systems.subfolder(m.prefs, console));
            if (eigen > 0)
                labels.add("check|" + eigen + (eigen == 1 ? " spel" : " spellen") + " in je map");
        }
        if (heading.equals(staat))
            staat = "";
        teken(c, w, h, title, heading, regel(detail), regel(hint), staat, glyph, labels);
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
        return s.replace("\n", " · ").replace('\u00a0', ' ').replaceAll(" {2,}", " ").replace("· ·", "·").trim();
    }
    private Map<String, Integer> tel;
    /** Titles per console, counted once per page. */
    private Map<String, Integer> aantal() {
        if (tel == null) {
            tel = new HashMap<>();
            for (Catalog.Group g : Catalog.filter(m.feeds.values(), "", "Alles", m.stars, s -> true)) tel.merge(g.first().system, 1, Integer::sum);
        }
        return tel;
    }

    /** What a row does, for rows whose own second line only tells how things stand now. */
    private String uitleg(String title, String heading, String regel) {
        String t = title.split("   ·   ", 2)[0], k = heading;
        switch (t) {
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
                        : k.startsWith(Inktdoos.TITEL) ? "De kleur van de knoppen, de rug van het schrift en Krabbel. Kies uit zestien potloden."
                        : k.startsWith("Knoppen") ? "Welke letter op je controller favoriet is en welke zoekt."
                        : k.startsWith("Bediening") ? "Een spiekbriefje met alle knoppen en gebaren." : "";
            case "Geluid en muziek":
                return k.startsWith("UI-geluiden") ? "Zachte tikjes bij bladeren, kiezen en teruggaan."
                        : k.startsWith("Achtergrond") ? "Rustige winkelmuziek terwijl je rondkijkt."
                        : k.startsWith("Muziekvolume") ? "Elke druk zet de muziek een stapje harder. Na het hardste begint het weer zacht."
                        : k.startsWith("Eigen") ? "Laat DuoShop je eigen nummer spelen, zolang het bestand op dit toestel staat."
                        : k.startsWith("Standaard") ? "Zet je eigen nummer opzij en speelt weer de winkelmuziek." : "";
            case "Opslag en uitpakken":
                return k.startsWith("Hoofdmap") ? "De map waarin al je spellen terechtkomen, per console een eigen submap."
                        : k.startsWith("Zichtbare") ? "Welke consoles je in de winkel ziet."
                        : k.startsWith("ZIP") ? "Pakt een download meteen uit, zodat je emulator hem kan openen."
                        : k.startsWith("Per systeem") ? "Geef een console een eigen map, of bewaar juist daar de ZIP."
                        : k.startsWith("Back-up") ? "Bewaar je favorieten en instellingen in een bestand, of zet ze terug."
                        : k.startsWith("Eigen systeem") ? "Voor een console die er nog niet bij staat."
                        : k.startsWith("Hoe werken") ? "Welke mapnamen DuoShop herkent en wat je dan ziet." : "";
            case "Bladeren":
                return k.startsWith("Alle spellen") ? "Alles uit je bronnen bij elkaar." : k.startsWith("Weergave") ? "Wisselt tussen grote tegels en een lijst."
                        : k.startsWith("Favorieten") ? "Alleen de spellen met een hartje." : k.startsWith("Blader") ? "Kies eerst een console en blader dan verder."
                        : k.startsWith("Zichtbare") ? "Welke consoles je in de winkel ziet." : k.startsWith("Meer spellen") ? "Haalt de volgende bladzijde van je bron op."
                        : k.startsWith("Met bestand") || k.startsWith("Alleen") ? regel : "";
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

    private void teken(Canvas c, float w, float h, String title, String heading, String detail, String hint, String staat,
            String glyph, List<String> labels) {
        RectF vak = new RectF(0, 0, w, h);
        float stip = Schrift.stip(c, vak), px = Papier.px(c), voet = h * .865f, cx = w * Schrift.PLEK;
        Schrift.tafel(c, vak, this, false);
        if (Inktdoos.open(m)) {
            int oud = Papier.accent;
            Integer proef = Inktdoos.proef();
            Papier.accent = proef == null ? oud : proef;
            Schrift.sta(c, Schrift.knipsel(Schrift.krabbel(this, begin, false), 96), cx, voet, stip, 1);
            Papier.accent = oud;
        } else if (glyph.startsWith("kr_"))
            Schrift.sta(c, Schrift.knipsel(Schrift.krabbel(this, begin, true), 96), cx, voet, stip, 1);
        else
            staander.teken(c, this, glyph, cx, voet, stip, 80);
        Schrift.tafel(c, vak, this, true);
        Papier.spiraal(c, 0, 0, h, px * 8);
        String deel = title.replace('\n', ' ').split("   ·   ", 2)[0].trim();
        // where you are only needs a label of its own when the title below says something else
        Showcase.drawTopBar(c, m, w, deel.equals(heading) ? null : deel, null, hits);

        float x = Showcase.KANT, breed = w * .53f - x;
        float y = Papier.titel(c, heading, x, 58, breed, h * .27f, 38, 21, 2, 1) + 16;
        float onder = h - 24, rand = 13, label = staat.isEmpty() && labels.isEmpty() ? 0 : 34;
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
        if (!staat.isEmpty()) {
            boolean aan = staat.equals("Aan") || staat.equals("Actief"), uit = staat.equals("Uit");
            String tekst = aan || uit ? "Staat nu " + (staat.equals("Actief") ? "aan" : staat.toLowerCase(java.util.Locale.ROOT)) : "Nu: " + staat;
            lx += Papier.etiket(c, aan ? "check" : null, tekst, lx, ly, 25, aan ? Papier.GOED : Papier.kaart, aan ? 0xff10142a : Papier.inkt, breed) + 8;
        }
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
