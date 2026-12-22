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
        String hint = title.equals("DuoDeck") ? "Pas de winkel en je schermen aan."
                : title.startsWith("Systemen")
                ? "Kies een systeem om de bibliotheek, opslag en ZIP-voorkeur te bekijken."
                : title.startsWith("Updates")
                ? "Controleer je eigen privérelease. Android vraagt toestemming voor de installatie."
                : title.startsWith("Bronnen")
                ? "Beheer je eigen catalogi. Alleen TorBox levert spelbestanden."
                : title.contains("TorBox")
                ? "Geen rechtstreekse downloads. Controleer je eigen account en rechten."
                : title.contains("ScreenScraper") ? "Alleen voor eigen, toegestane toegang."
                : title.contains("bestand") || title.contains("ZIP")
                ? "Kies één spel. Je bevestigt de bestemming voor het opslaan."
                : title.contains("Thema")  ? "De keuze geldt voor beide schermen."
                : title.contains("Scherm") ? "De onderste helft is voor bediening. Boven vind je de details."
                                           : "";
        String action = parts[0], code = Systems.canonical(title);
        if (title.equals("DuoDeck")) {
            String[] help = {"Voeg een pakket toe of controleer de status per bron.",
                    "Koppel je persoonlijke account om een spel op te halen.",
                    "Kies een hoofdmap of geef elk systeem een eigen bestemming.",
                    "Detecteer het tweede scherm of wissel presentatie en bediening om.",
                    "Kies licht, donker of de kleurinstelling van Android.",
                    "Vraag de volgende pagina op bij een actieve bron.",
                    "Voeg één magnet, HTTPS-bestandslink of torrent toe via TorBox.",
                    m.job == null ? m.prefs.getString("history", "Er is geen actieve overdracht.")
                                  : m.job.status,
                    "Bekijk de knoppen, ondersteunde bronnen en bestandsformaten.",
                    "Koppel spelgegevens en beelden met je eigen geautoriseerde toegang.",
                    "Bekijk de nieuwste privéversie op GitHub of werk handmatig bij."};
            if (n < help.length)
                detail = help[n];
            hint = m.sources.size() + " bronnen   ·   " + m.rows.size() + " spellen in beeld";
        }
        if (title.startsWith("Systemen   ·") || title.startsWith("Kies systeem   ·")) {
            String[] bits = action.split("   ·   ");
            String selected = Systems.canonical(bits[bits.length - 1]);
            if (selected != null) {
                title = Systems.label(selected);
                hint = Systems.policy(m.prefs, selected);
            } else
                hint = "Zoek op naam, afkorting of extensie.";
        } else if (code != null) {
            hint = Systems.policy(m.prefs, code);
            if (action.startsWith("Eigen ROM-map"))
                hint = "Een eigen map krijgt voorrang op de hoofdmap.";
            if (action.startsWith("Eigen map los"))
                hint = "Ook na loskoppelen blijven opgeslagen bestanden staan.";
        } else if (title.startsWith("Updates")) {
            hint = n == 0    ? "De APK moet dezelfde ondertekening hebben als de geïnstalleerde versie."
                    : n == 1 ? "Selecteer alleen chendo24/DuoDeck en geef Contents uitsluitend leesrechten."
                    : n == 2 ? "Opent de tokeninstellingen van GitHub. Kies daar alleen DuoDeck."
                             : "Open de APK in Android en bevestig de installatie zelf.";
        } else if (title.equals("ScreenScraper"))
            hint = "Kies een spel en controleer de match vóór het koppelen.";
        else if (title.equals("TorBox koppelen"))
            detail = n == 0 ? "Bevestig de eenmalige code op tor.box/link."
                            : "Je sleutel wordt lokaal versleuteld en alleen naar de TorBox-API gestuurd.";
        else if (title.startsWith("ZIP   ·"))
            hint = "Alleen een gekozen bestand uit je TorBox-account.";
        else if (title.startsWith("Eén bestand") && m.job != null) {
            title = m.job.title;
            detail = action;
            hint = Systems.path(m.prefs, m.job.system);
        } else if (title.equals("Thema"))
            detail = n == 0  ? "Lichte panelen en donkere letters"
                    : n == 1 ? "Donkere panelen en lichte letters"
                             : "Automatisch met Android wisselen";
        else if (title.startsWith("Schermen"))
            detail = n == 0  ? "Zoek een beschikbaar tweede display."
                    : n == 1 ? "Combineer de spelinformatie en bediening op één scherm."
                             : "Kies welk scherm de bediening toont.";
        Showcase.backdrop(c, null, w, h, false);
        float x = w * .5f;
        RectF frame = new RectF(w * .09f, h * .12f, w * .91f, h * .88f);
        shadow(c, frame, 28, 5, 0x3821314d);
        c.drawRoundRect(frame, 28, 28, fill(surface));
        String glyph = Sheets.symbol(action);
        icon(c, glyph, x, h * .238f, 37, night ? tint : Sheets.tone(glyph));
        lines(c, title, x, h * .392f, w * .73f, h * .18f, 32, 2, ink, display);
        if (detail.isEmpty())
            detail = hint;
        if (detail.isEmpty())
            detail = action.isEmpty() ? "Bevestig je keuze op het bedieningsscherm." : action;
        lines(c, detail, x, h * .58f, w * .72f, h * .19f, 19, 4, ink, bold);
        String footer = hint.isEmpty() || detail.equals(hint) ? "" : hint;
        lines(c, footer, x, h * .76f, w * .68f, h * .12f, 14, 2, soft, bold);
    }
}
