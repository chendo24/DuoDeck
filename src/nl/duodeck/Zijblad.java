package nl.duodeck;

import static nl.duodeck.Scene.*;

import android.graphics.*;
import android.os.SystemClock;
import android.text.*;
import android.view.View;
import android.widget.*;

/**
 * The left page beside a list on a device with one screen: where you are, what the chosen row does, and
 * Dop on his ruler with the picture of that row. Never shows anything the list already says.
 */
final class Zijblad extends View {
    private final RectF tekenvak = new RectF(), notitievak = new RectF();
    final Main m;
    final SoloPage blad;
    private final float d;
    private String[] uitleg = {"", ""};
    private String kop = "", tel = "", pad = "", sleutel = "";
    private final Kruimels kruim = new Kruimels();
    /** The note as it was laid out last, and what for. */
    private String briefVan;
    private float briefBreed, briefHoog, briefMaat;
    private int briefVersie;
    private StaticLayout brief;

    Zijblad(Main m, SoloPage blad) {
        super(m);
        this.m = m;
        this.blad = blad;
        d = m.getResources().getDisplayMetrics().density;
        setFocusable(false);
        setAccessibilityHeading(true);
        bind();
    }
    void bind() {
        String[] t = titel(m.currentTitle);
        kop = t[0];
        tel = t[1];
        pad = blad.pad();
        int n = m.option;
        ListAdapter a = blad.list.getAdapter();
        Object o = a == null || n < 0 || n >= a.getCount() ? null : a.getItem(n);
        String regel = o instanceof String ? (String) o : "";
        // without a controller no row is chosen yet, so the page itself is explained
        boolean board = SourceCheck.TITLE.equals(kop) && m.check != null;
        boolean kies = m.controls.pad || board && m.controls.keys;
        uitleg = uitleg(m, m.currentTitle, kies ? n : -1, kies ? regel : "");
        uitleg[1] = T.ui(uitleg[1]);
        String nu = kop + tel + pad + uitleg[0] + uitleg[1] + m.freeSpaceLabel() + night;
        if (board) {
            int state = 0;
            for (int i = 1; i <= m.check.size(); i++)
                state = 4 * state + m.check.state(i);
            nu += "|" + n + "|" + state;
        }
        if (nu.equals(sleutel))
            return;
        sleutel = nu;
        setContentDescription(T.ui(kop) + (uitleg[1].isEmpty() ? "" : ". " + uitleg[1]));
        invalidate();
    }
    /** "Systemen   ·   12" becomes a heading and a count. */
    static String[] titel(String t) {
        String[] s = t.replace('\n', ' ').split("   ·   ", 2);
        return new String[] {s[0].trim(), s.length > 1 ? s[1].trim() : ""};
    }
    @Override
    protected void onDraw(Canvas c) {
        float px = Papier.px(c), w = getWidth(), h = getHeight(), rug = px * 8;
        Papier.vel(c, 0, 0, w, h);
        Papier.spiraal(c, 0, 0, h, rug);
        c.drawRect(w - px, 0, w, h, fill(Papier.rand));
        // the rings of the binding reach past it, further than this on a large screen
        float l = rug + Math.max(16 * d, px * 7), r = w - 14 * d, b = r - l;
        boolean laag = h < 400 * d, smal = b < 210 * d;
        long nu = SystemClock.uptimeMillis();
        boolean leef = Motion.enabled();

        // Dop and the picture of the chosen row, on a ruler at the foot of the page
        float ly = h - (laag ? 30 : 44) * d, vak = 16 * px, k = laag ? vak * 1.5f : vak * 2;
        Papier.liniaal(c, l, ly, r - px * 2, px * 5);
        String prent = uitleg[0];
        float groot = Math.round(Math.min(b * .48f, (laag ? 64 : 150) * d) / vak * 2) / 2f * vak;
        float px0 = r - groot / 2 - 8 * d;
        RectF kaart = tekenvak;
        kaart.set(px0 - groot * .62f, ly - groot * 1.16f, px0 + groot * .62f, ly);
        if (kaart.right > r)
            kaart.offset(r - kaart.right, 0);
        if (SourceCheck.TITLE.equals(kop) && m.check != null && m.check.size() > 0) {
            float available = Math.min(245 * d, b - 8 * d);
            if (available - k > 178 * d)
                available -= k;
            kaart.set(r - available, ly - Math.min(182 * d, h * .295f), r, ly);
            ContextCard.board(c, m.check, m.option, kaart.centerX(), ly, available, kaart.height(), d * 1.1f);
        } else {
            Papier.kaart(c, kaart, 6 * d, Papier.kaart, Papier.rand, 0);
            c.drawRect(kaart.left + px * 2, kaart.bottom - px * 2, kaart.right - px * 2, kaart.bottom - px, fill(Papier.map));
            icon(c, prent, kaart.centerX(), kaart.centerY(), prent.startsWith("sys:") ? groot * .66f
                    : prent.startsWith("badge:") ? groot * .5f : groot * .78f, Papier.inkt);
        }
        float kx = l + k * .55f;
        boolean bezig = m.hasActiveDownload() && "Downloads".equals(kop);
        String pose = !leef ? Dop.RUST : bezig ? Dop.REN : nu % 3700 < 150 ? Dop.DICHT : Dop.RUST;
        if (kaart.left - kx > k * .4f) {
            Dop.teken(c, pose, bezig ? Dop.tik(100) : 0, kx, ly, k, false);
            if (leef && isShown())
                Motion.stap(this, bezig ? 100 : nu % 3700 < 150 ? 150 - nu % 3700 : 3700 - nu % 3700);
        }

        // where you are
        float y = (laag ? 17 : 24) * d;
        if (!pad.isEmpty())
            text(c, kruim.van(pad, 15 * d, b), l, y, 15 * d, b, Papier.inkt2, bold, false);
        y = Papier.titel(c, T.ui(kop), l, y + 14 * d, b, h * .3f, (laag ? 25 : smal ? 27 : 33) * d, 18 * d, 3, 1) + 11 * d;
        if (!tel.isEmpty()) {
            Papier.etiket(c, null, tel, l, y + 11 * d, 23 * d, Papier.kaart, Papier.inkt, b);
            y += 32 * d;
        }

        // what it does, on a note held by tape
        float tot = ly - Math.max(kaart.height(), k) - 14 * d;
        StaticLayout blok = uitleg[1].isEmpty() || tot - y <= 44 * d ? null : notitie(uitleg[1], b - 26 * d, tot - y - 37 * d, (laag || smal ? 15 : 17) * d);
        if (blok != null) {
            y += 9 * d;
            RectF note = notitievak;
            note.set(l, y, r - px * 2, Math.min(tot, y + blok.getHeight() + 28 * d));
            Papier.kaart(c, note, 4 * d, Papier.kaart, Papier.rand, 2);
            Papier.tape(c, note.centerX(), note.top, Math.min(76 * d, b * .4f), 14 * d, -2, Papier.accent);
            c.save();
            c.clipRect(note);
            c.translate(note.left + 13 * d, note.top + 16 * d);
            blok.draw(c);
            c.restore();
            y = note.bottom;
        }
        String vrij = m.freeSpaceLabel();
        if (!vrij.isEmpty() && ("Downloads".equals(kop) || "Bibliotheek".equals(kop)) && tot - y > 32 * d)
            Papier.etiket(c, "folder", vrij, l, y + 22 * d, 24 * d, Papier.kaart, Papier.inkt, b);
    }

    /** The words for the note: smaller before a word breaks or a line drops off, and never half a line. */
    private StaticLayout notitie(String tekst, float breed, float hoog, float maat) {
        if (!tekst.equals(briefVan) || breed != briefBreed || hoog != briefHoog || maat != briefMaat || briefVersie != Papier.versie) {
            briefVan = tekst;
            briefBreed = breed;
            briefHoog = hoog;
            briefMaat = maat;
            briefVersie = Papier.versie;
            brief = legNotitie(tekst, breed, hoog, maat);
        }
        return brief;
    }
    private StaticLayout legNotitie(String tekst, float breed, float hoog, float maat) {
        TextPaint t = new TextPaint(1);
        t.setTypeface(bold);
        t.setColor(Papier.inkt);
        t.setTextSize(maat);
        StaticLayout blok = notitie(tekst, t, breed, Integer.MAX_VALUE);
        while (maat > 13 * d && (blok.getHeight() > hoog || breekt(tekst, t, breed))) {
            t.setTextSize(maat -= d * .5f);
            blok = notitie(tekst, t, breed, Integer.MAX_VALUE);
        }
        // the margin at the foot may go before a line does
        hoog += 8 * d;
        if (blok.getHeight() <= hoog)
            return blok;
        int regels = 0;
        while (blok.getLineBottom(regels) <= hoog) regels++;
        int punt = regels == 0 ? -1 : tekst.lastIndexOf(". ", blok.getLineEnd(regels - 1) - 1);
        return punt > 0 ? notitie(tekst.substring(0, punt + 1), t, breed, regels) : regels < 2 ? null : notitie(tekst, t, breed, regels);
    }
    private StaticLayout notitie(String tekst, TextPaint t, float breed, int regels) {
        return StaticLayout.Builder.obtain(tekst, 0, tekst.length(), t, Math.max(1, (int) breed)).setIncludePad(false)
                .setLineSpacing(3 * d, 1).setMaxLines(regels).setEllipsize(TextUtils.TruncateAt.END).build();
    }
    private static boolean breekt(String tekst, TextPaint t, float breed) {
        for (String s : tekst.split("\\s+"))
            if (t.measureText(s) > breed)
                return true;
        return false;
    }

    /** Picture and explanation for a row (n is -1 when no row is chosen: then for the page itself). */
    static String[] uitleg(Main m, String titel, int n, String regel) {
        String actie = regel.split("\n", 2)[0].replace("＋   ", "").replace("★   ", "").replace("☆   ", "").trim();
        String hoofd = actie.split("   ·   ", 2)[0].trim(), kop = titel(titel)[0];
        String prent = actie.isEmpty() ? prent(kop) : symbool(actie), t = "";
        if ("grid".equals(prent))
            prent = prent(kop);
        String setup = RomSetup.hint(kop, hoofd);
        if (!setup.isEmpty()) return new String[]{prent, setup};
        String code = Systems.canonical(kop);
        if (kop.equals("Systemen") || kop.equals("Systeemmappen") || kop.equals("Kies systeem")) {
            String[] stuk = actie.split("   ·   ");
            String sys = stuk.length == 0 ? null : Systems.canonical(stuk[stuk.length - 1]);
            if (sys == null && stuk.length > 0)
                sys = Systems.canonical(stuk[0]);
            if (sys != null) {
                prent = "sys:" + sys;
                t = kop.equals("Systemen") ? m.coverage().description(sys) : Systems.policy(m.prefs, sys);
            } else
                t = kop.equals("Systemen") ? "Kies een systeem en zie alleen de spellen daarvan."
                        : kop.equals("Kies systeem") ? "Voor welk systeem is dit bestand?" : "Geef een systeem een eigen map, of volg de hoofdmap.";
        } else if (kop.equals("Taal")) {
            t = "De taal geldt voor beide schermen. Speltitels, bestandsnamen en mappen blijven hetzelfde.";
        } else if (kop.equals("Instellingen")) {
            t = actie.startsWith("Downloads & bronnen") ? m.activeRomSummary()
                    : actie.startsWith("TorBox") ? DownloadMethod.linkedSummary(m)
                    : actie.startsWith(Platforms.STORAGE)
                            ? (m.prefs.contains("map." + Systems.ROOT)
                                    ? m.visibleActiveSystems().size() + " consoles"
                                    : "Kies eerst je ROM-map")
                    : actie.startsWith("Beeld")
                            ? (m.dual() ? "Duo" : "Eén scherm") + " · " + Main.THEMES[m.themeIndex()]
                    : actie.startsWith("Updates") ? "DuoShop " + Updates.version(m)
                    : "Downloaden, bronnen, je ROM-map en hoe alles eruitziet.";
        } else if (kop.equals(SourceCheck.TITLE) && m.check != null) {
            t = m.check.hint(n);
        } else if (kop.equals("Downloads & bronnen") || kop.equals("Bronnen") || kop.equals(QuickFolders.SOURCES)) {
            String srcHint = RomSources.uiHint(hoofd);
            t = actie.startsWith("Downloadroute") ? DownloadMethod.summary(DownloadMethod.current(m.prefs))
                    : actie.startsWith("Bronnen testen") ? SourceCheck.HINT
                    : actie.startsWith("Alleen via Wi-Fi") ? "Pauzeert downloads op mobiel internet en gaat verder op Wi-Fi."
                    : actie.startsWith("Regio-voorkeur") ? "Welke uitgave voorgaat als er meer zijn: USA, Europa of Japan."
                    : actie.startsWith("Automatisch verversen") ? IndexRefresh.HINT
                    : actie.startsWith("Bronnen verversen") ? "Vernieuwt alle bronnen die aanstaan."
                    : !srcHint.isEmpty() ? srcHint
                    : "Kies je bronnen en stel downloads in.";
        } else if (kop.equals("Sorteren & filteren"))
            t = actie.startsWith("Verras me") ? "Opent een goed beoordeeld spel dat je nog niet hebt."
                    : actie.startsWith("Genre") ? "Toon alleen spellen in één genre."
                    : actie.startsWith("Regio") ? "Toon alleen uitgaven voor USA, Europa of Japan."
                    : actie.startsWith("Alleen directe") ? "Toon alleen spellen die rechtstreeks te downloaden zijn."
                    : actie.startsWith("Alleen nog niet") ? "Verbergt spellen die al in je ROM-map staan."
                    : actie.startsWith("Alle filters") ? "Zet volgorde en filters terug."
                    : actie.isEmpty() ? "Bepaal wat er op de plank staat en in welke volgorde." : "Zet de plank meteen in deze volgorde.";
        else if (kop.equals("Back-up & herstel"))
            t = "Bewaart je favorieten en instellingen. Sleutels en wachtwoorden gaan nooit mee.";
        else if (kop.equals("Regio-voorkeur") || kop.equals("Regio"))
            t = "USA draait op 60 Hz. Europa heeft vaker Nederlands of andere Europese talen.";
        else if (kop.equals("Knoppenindeling"))
            t = "Zo kloppen de letters op het scherm met de knoppen op je controller.";
        else if (kop.equals("Updates & DLC"))
            t = "Download updates en DLC voor dit spel naar de ingestelde map.";
        else if (kop.startsWith("Updates & DLC · "))
            t = "Verwijder losse updates of DLC nadat je emulator ze heeft geïnstalleerd. Je basisspel blijft staan.";
        else if (kop.startsWith("Update- & DLC-map") || kop.startsWith("Updates & DLC-map"))
            t = "Met de hoofdmap krijgt elk spel een map met Updates en DLC's. Je basisspellen blijven in hun eigen systeemmap.";
        else if (kop.equals("Updates"))
            t = n == 0 ? "Controleert versie, SHA-256 en handtekening voor je installeert."
                    : n == 1 ? "Opent de nieuwste uitgave in je browser."
                    : n == 2 ? "Alleen nodig als je tegen de limiet van GitHub aanloopt."
                    : n == 3 ? "Verwijdert je GitHub-token van dit toestel." : "Houd DuoShop bij de tijd.";
        else if (kop.equals("Geluid en muziek"))
            t = "Geluidjes bij de knoppen en muziek op de achtergrond.";
        else if (kop.equals("Thema"))
            t = n == 0 ? "Licht ruitjespapier met donkere inkt." : n == 1 ? "Zwart papier met lichte inkt." : "Wisselt mee met Android.";
        else if (kop.equals("Zichtbare platformen")) {
            if (prent.startsWith("sys:"))
                t = Systems.follows(m.prefs) ? "Volgt je ES-DE-hoofdmap." : "Jij kiest wat er in de winkel staat.";
            else if (actie.startsWith("Hoofdmap opnieuw"))
                t = "Bekijkt opnieuw welke submappen er in je hoofdmap staan.";
            else if (actie.contains("Mapconflict"))
                t = RomSetup.CHOOSE;
            else
                t = "Kies welke consoles je in de winkel ziet.";
        } else if (kop.equals(Platforms.STORAGE) || kop.equals(QuickFolders.ADVANCED))
            t = actie.startsWith("ZIP") ? "Na het uitpakken ruimt DuoShop de tijdelijke ZIP op."
                    : actie.startsWith("Zichtbare") ? "Bepaal welke consoles zichtbaar zijn."
                    : actie.startsWith("Back-up") ? "Bewaar of herstel je favorieten en instellingen."
                    : "Waar je spellen terechtkomen, op het toestel of een SD-kaart.";
        else if (kop.equals("TorBox")) {
            t = actie.isEmpty() ? "Je gekoppelde account."
                    : actie.startsWith("Account controleren") ? "Controleert je verbinding, abonnement en geldigheid."
                    : actie.startsWith("Account loskoppelen") ? "Je online bestanden blijven gewoon staan."
                    : actie.startsWith("Meer ") ? "Laadt de volgende honderd bestanden per soort." : "Toon of verberg je eigen TorBox-bestanden in de winkel.";
        } else if (kop.equals("ZIP")) {
            String sys = titel(titel)[1];
            prent = "sys:" + sys;
            t = Systems.target(m.prefs, sys) + " · " + Systems.folder(sys);
        } else if (kop.startsWith("Eén bestand") && m.job != null)
            t = m.job.title + "\n" + Systems.path(m.prefs, m.job.system);
        else if (kop.equals("Downloads"))
            t = m.hasActiveDownload() ? "Kies een regel om te pauzeren, te stoppen of iets voor te laten gaan." : "Hier zie je wat er loopt, wacht en klaar is.";
        else if (kop.equals("Bibliotheek"))
            t = "Alles wat al in je ROM-map staat.";
        else if (kop.equals("Inktkleur"))
            t = "Kleur van de knoppen, de rug van het schrift en Dop.";
        else if (kop.equals("Ga naar letter"))
            t = "Spring meteen naar de spellen met deze letter.";
        else if (kop.equals("Tweede scherm kiezen"))
            t = "Op dit scherm komt de uitklappagina van je spel.";
        else if (m.modeDialog != null && m.modeDialog == m.current) {
            prent = n == 0 ? "screen" : prent;
            t = n == 0 ? "Eén scherm toont alles naast elkaar. Duo gebruikt je tweede scherm erbij."
                    : "Kies schermen, thema, geluid en knoppen.";
        } else if (code != null) {
            prent = "sys:" + code;
            t = actie.startsWith("Eigen ROM-map") ? "Een eigen map gaat voor op de hoofdmap."
                    : actie.startsWith("Eigen map los") ? "Opgeslagen spellen blijven op hun plek."
                    : actie.startsWith("ZIP") ? "Uitpakken laat alleen de spelbestanden over." : "Regel hier de map en de ZIP van dit systeem.";
        }
        // a chosen row gets the words that also stand on the upper screen of a pair, never the row once more
        String eigen = n < 0 || m.modeDialog != null && m.modeDialog == m.current && n < 1 ? "" : ContextCard.uitleg(m, titel, hoofd, "");
        if (!eigen.isEmpty())
            t = eigen;
        return new String[] {prent, t};
    }
    /** Picture for a row; a few rows deserve a clearer one than their words suggest. */
    static String symbool(String actie) {
        return actie.startsWith("Volledige spelgegevens") || actie.equals("Spelinfo") || actie.startsWith("Formaten en mapinfo") ? "info"
                : actie.startsWith("Meer TorBox") ? "refresh"
                : actie.startsWith("Updates & DLC-map") || actie.startsWith("Update- & DLC-map")
                        || actie.startsWith("Per spel in de hoofdmap") || actie.startsWith("Zelf een map kiezen") ? "folder"
                : actie.startsWith("Updates & DLC verwijderen") || actie.startsWith("Alle updates & DLC verwijderen") ? "trash"
                : actie.startsWith("Updates & DLC") ? "download"
                : actie.startsWith("Andere bestanden") ? "search"
                : actie.equals("Downloads & bronnen") || actie.equals("Bronnen") ? "boeken"
                : actie.startsWith("Bronnen testen") || actie.startsWith("Bronnen verversen") || actie.startsWith("Updates") ? "refresh"
                : actie.startsWith("Versies") ? "list" : Sheets.symbol(actie);
    }
    /** The picture that belongs to a page as a whole. */
    static String prent(String kop) {
        if (kop.startsWith("Update- & DLC-map") || kop.startsWith("Updates & DLC-map"))
            return "folder";
        if (kop.startsWith("Updates & DLC · "))
            return "trash";
        switch (kop) {
            case "Instellingen":
                return "gear";
            case "Downloads":
            case "Updates & DLC":
                return "download";
            case "Update- & DLC-map":
            case "Updates & DLC-map":
                return "folder";
            case "Bibliotheek":
                return "library";
            case "Systemen":
            case "Systeemmappen":
            case "Kies systeem":
            case "Kies basissysteem":
            case "Zichtbare platformen":
            case "Knoppenindeling":
                return "pad";
            case "Sorteren & filteren":
                return "filter";
            case "Ga naar letter":
                return "list";
            case "Andere bestanden":
                return "search";
            case "Kies bestand":
            case "Kies bron":
            case "Versies":
            case "Eén bestand kiezen":
                return "download";
            case RomSetup.MENU:
            case RomSetup.REVIEW:
            case RomSetup.ASSIGN:
            case "Map kiezen":
            case "Mappen maken":
            case "ROM-map & opties":
            case Platforms.STORAGE:
            case QuickFolders.ADVANCED:
            case QuickFolders.WHICH:
            case QuickFolders.WHAT:
            case "ZIP":
            case "Back-up & herstel":
                return "folder";
            case SourceCheck.TITLE:
                return "refresh";
            case QuickFolders.SOURCES:
            case "Downloads & bronnen":
            case "Bronnen":
                return "boeken";
            case "Updates":
                return "refresh";
            case "Geluid en muziek":
                return "sound";
            case "Thema":
                return "moon";
            case "TorBox":
                return "box";
            default:
                String code = Systems.canonical(kop);
                if (code != null)
                    return "sys:" + code;
                String s = Sheets.symbol(kop);
                return "grid".equals(s) ? "menu" : s;
        }
    }

    /** The path you came along; the page you go back to always stays, the first ones give way. */
    private static final class Kruimels {
        private String van, kort;
        private float maat, ruim;
        String van(String pad, float m, float r) {
            if (!pad.equals(van) || m != maat || r != ruim) {
                van = pad;
                maat = m;
                ruim = r;
                kort = pad;
                for (int k = pad.indexOf("  ›  "); k > 0 && Spelblad.breed(kort, m, bold) > r; k = pad.indexOf("  ›  ", k + 1))
                    kort = "…" + pad.substring(k);
            }
            return kort;
        }
    }
    /** The heading above a list: a folder tab with a picture, and the path you came along. */
    static final class Kop extends View {
        private final RectF tekenvak = new RectF();
        final Main m;
        final SoloPage blad;
        private final float d;
        private final Kruimels kruim = new Kruimels();
        Kop(Main m, SoloPage blad) {
            super(m);
            this.m = m;
            this.blad = blad;
            d = m.getResources().getDisplayMetrics().density;
            setFocusable(false);
            setAccessibilityHeading(true);
            setContentDescription(T.ui(m.currentTitle) + (files() ? " " + m.store.fileHint : ""));
        }
        private boolean files() {
            return "Andere bestanden".equals(m.currentTitle) && m.store != null && !m.store.fileHint.isEmpty();
        }
        @Override
        protected void onDraw(Canvas c) {
            float px = Papier.px(c), w = getWidth(), h = getHeight(), kant = blad.marge, onder = h - px * 2;
            boolean laag = h < 70 * d;
            String[] t = titel(m.currentTitle);
            String symbol = prent(t[0]);
            t[0] = T.ui(t[0]);
            if (files()) {
                if (m.store.missingRegion)
                    t[0] = m.store.fileHint;
                else if (laag)
                    t[0] += " · " + m.store.fileHint;
                else
                    t[1] = m.store.fileHint;
            }
            float ty = laag ? 7 * d : 32 * d, th = onder - ty, ic = 16 * px * (16 * px < 23 * d ? 1 : .75f);
            float maat = Math.min((laag ? 25 : 29) * d, th * .74f), max = w - kant * 2 - ic - 34 * d;
            if (files() && !laag && !t[1].isEmpty())
                max -= Math.min(max * .42f, 35 * d + Spelblad.breed(t[1], 16 * d, bold));
            while (maat > 17 * d && Spelblad.breed(t[0], maat, display) > max)
                maat -= d;
            float tw = Math.min(max, Spelblad.breed(t[0], maat, display) + 4), r = kant + ic + 32 * d + tw;
            String pad = blad.pad();
            if (!laag)
                text(c, kruim.van(pad, 15 * d, w - kant * 2), kant, 18 * d, 15 * d, w - kant * 2, Papier.inkt2, bold, false);
            else if (r + 60 * d < w - kant)
                text(c, kruim.van(pad, 15 * d, w - kant - r - 12 * d), r + 12 * d, ty + th / 2, 15 * d, w - kant - r - 12 * d, Papier.inkt2, bold, false);
            // the tab stands on the ink line
            c.save();
            c.clipRect(0, 0, w, onder);
            RectF tab = tekenvak;
            tab.set(kant, ty, r, onder + 12 * d);
            Papier.vlak(c, tab, 9 * d, Papier.strook);
            c.drawRect(kant, ty + px * 4, kant + px * 2, onder, fill(Papier.accent));
            c.restore();
            icon(c, symbol, kant + 13 * d + ic / 2, ty + th / 2, ic, Papier.strookTekst);
            text(c, t[0], kant + 21 * d + ic, ty + th / 2, maat, tw, Papier.strookTekst, display, false);
            if (!t[1].isEmpty() && r + 40 * d < w - kant && !laag)
                Papier.etiket(c, null, t[1], r + 10 * d, ty + th / 2, 24 * d, Papier.kaart, Papier.inkt, w - kant - r - 10 * d);
            c.drawRect(0, onder, w, h, fill(Papier.strook));
        }
    }
}
