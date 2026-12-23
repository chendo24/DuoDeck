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
    ContextCard(Context c, Main m) {
        super(c);
        this.m = m;
        d = m.current;
        setClickable(true);
        ListView list = d.getListView();
        if (list != null && m.swapped)
            list.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(android.widget.AdapterView<?> a) {
                }
                public void onItemSelected(android.widget.AdapterView<?> a, View child, int n, long id) {
                    invalidate();
                }
            });
    }
    protected void onDraw(Canvas c) {
        if (m.current != d)
            return;
        float scale = Math.min(getWidth() / 630f, getHeight() / 355f), w = getWidth() / scale,
              h = getHeight() / scale;
        c.scale(scale, scale);
        ListView list = d.getListView();
        int n = list != null && list.getSelectedItemPosition() >= 0 ? list.getSelectedItemPosition()
                                                                    : m.option;
        String[] parts = (list == null || n >= list.getCount() ? "" : list.getItemAtPosition(n).toString())
                                 .split("\n", 2);
        Catalog.Game game = m.currentGame;
        if (game != null) {
            if (m.versions != null && n < m.versions.size())
                game = m.versions.get(n);
            Media.load(m, game);
            Showcase.backdrop(c, game, w, h, false);
            Showcase.draw(c, m, game, w, h, 1, false);
            return;
        }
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
            if (selected != null) {
                heading = Systems.label(selected);
                glyph = "pad";
                hint = Systems.path(m.prefs, selected);
                if (hint.equals("Nog een map kiezen"))
                    hint = "Map   ›   " + Systems.folder(selected);
                if (title.startsWith("Systeemmappen") || title.startsWith("Kies systeem")) {
                    detail = Systems.policy(m.prefs, selected);
                }
            }
        } else if (title.equals("Instellingen")) {
            String[] tips = {"Accounts en zoekdiensten",
                    m.sources.size() + " zoekbronnen"
                            + "   ·   " + Guide.all.size() + " titellijsten",
                    m.visiblePlatforms().size() + " platformen zichtbaar",
                    (m.dual() ? "Twee schermen" : "Eén scherm") + "   ·   " + Main.THEMES[m.themeIndex()],
                    "DuoDeck   ·   " + Updates.version(m)};
            if (n < tips.length)
                hint = tips[n];
        } else if (title.equals("Integraties")) {
            String[] tips = {m.links.status(), "Alleen officiële toegang met eigen gegevens.",
                    "BlueRoms + " + m.links.count(false) + " Torznab actief",
                    m.links.pro() ? "Newznab   ·   " + m.links.count(true) + " actief" : "Pro nodig",
                    "Je zoekdiensten ontvangen de speltitel.",
                    "Importeer je actieve zoekbronnen."};
            if (n < tips.length)
                hint = tips[n];
        } else if (code != null) {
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
        } else if (title.equals("ScreenScraper"))
            hint = "Je kunt per spel een andere match kiezen.";
        else if (title.equals("TorBox koppelen"))
            detail = n == 0 ? "Bevestig de eenmalige code op tor.box/link."
                            : "Je sleutel wordt lokaal versleuteld en alleen bij TorBox gebruikt.";
        else if (title.startsWith("ZIP   ·")) {
            String system = title.substring("ZIP   ·   ".length());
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
        } else if (title.equals("Zichtbare platformen")) {
            hint = Systems.follows(m.prefs) ? "Volgt je ES-DE-hoofdmap" : "Handmatige selectie";
            if (action.startsWith("Hoofdmap volgen"))
                detail = Systems.follows(m.prefs)
                        ? "Alleen bekende submappen in de hoofdmap zijn zichtbaar."
                        : "Je kiest zelf welke consoles zichtbaar zijn.";
            else if (action.startsWith("Hoofdmap opnieuw"))
                detail = "Controleert alleen de directe submappen van je gekozen boom.";
            else if (action.contains("Mapconflict"))
                hint = "Pas de mapnaam in je hoofdmap aan";
        } else if (title.equals("Bronnen"))
            hint = "Test of beheer je bronnen hier.";
        else if (title.equals("Opslag en uitpakken")) {
            hint = n == 0    ? "Een eigen systeemmap heeft altijd voorrang."
                    : n == 1 ? "Bepaal welke consoles zichtbaar zijn."
                    : n == 2 ? "Na uitpakken ruimt DuoDeck de tijdelijke ZIP op."
                             : "Opslag op het toestel of een SD-kaart.";
        } else if (title.startsWith("TorBox   ·")) {
            String[] tips = {"Werk je abonnement en de toegang tot nieuwsgroepen bij.",
                    "Zoek tussen je eigen beschikbare spelbestanden.",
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
        RectF frame = new RectF(w * .084f, h * .154f, w * .916f, h * .897f);
        shadow(c, frame, 28, 3.5f, night ? 0x55000000 : 0x221c2434);
        c.drawRoundRect(frame, 28, 28, fill(surface));
        stroke(c, frame, 28, 1.4f, border);
        text(c, title.replace('\n', ' '), x, h * .076f, 16, w * .81f, soft, black, true);
        float cy = h * .30f;
        c.drawCircle(x, cy, 35, fill(mix(surface, color, .16f)));
        c.drawCircle(x, cy, 28, gradient(x, cy - 25, x, cy + 25, mix(color, WHITE, .13f), color));
        icon(c, glyph, x, cy, 32, WHITE);
        spark(c, x - 42, cy - 13, 7, mix(color, WHITE, .15f));
        spark(c, x + 43, cy + 9, 5, mix(color, WHITE, .30f));
        lines(c, heading, x, h * .47f, w * .74f, h * .14f, 29, 2, ink, display);
        lines(c, detail, x, h * (hint.isEmpty() ? .671f : .63f), w * .70f, h * .165f, 18, 3, ink, body);
        if (!hint.isEmpty()) {
            RectF pillRect = new RectF(x - w * .332f, h * .752f, x + w * .332f, h * .847f);
            c.drawRoundRect(pillRect, 17, 17, fill(mix(surface, color, night ? .20f : .11f)));
            stroke(c, pillRect, 17, 1f, mix(border, color, .35f));
            text(c, hint, x, h * .799f, 14, w * .61f, night ? ink : NAVY, bold, true);
        }
    }
}
