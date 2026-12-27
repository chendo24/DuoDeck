package nl.duodeck;

import java.util.*;
import java.util.concurrent.ExecutorService;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.require;
import static nl.duodeck.RomSources.*;

/** One read from a public catalogue. A cursor contains numbers only, never a URL supplied by HTML. */
final class SourcePage {
    static final class Cursor {
        final int page, offset;
        Cursor(int page, int offset) {
            this.page = page;
            this.offset = offset;
        }
    }
    static final Cursor FIRST = new Cursor(1, 0);
    final List<Game> games;
    final Cursor next;

    SourcePage(List<Game> games, Cursor next) {
        this.games = games;
        this.next = next;
    }

    private static SourcePage offers(List<RomSources.Offer> offers, Cursor next) {
        List<Game> games = new ArrayList<>(offers.size());
        for (RomSources.Offer offer : offers)
            games.add(offer.game());
        return new SourcePage(games, next);
    }

    private static SourcePage empty() {
        return new SourcePage(Collections.emptyList(), null);
    }

    static SourcePage read(Net net, String type, String query, List<String> targets, Cursor position,
            ExecutorService pool) throws Exception {
        if (position == null || position.page < 1 || position.page > 10000 || position.offset < 0)
            return empty();
        String q = query == null ? "" : query.trim();
        int page = position.page;
        List<String> allow = new ArrayList<>();
        if (targets != null)
            for (String code : targets)
                if (supported(type, code) && !allow.contains(code))
                    allow.add(code);
        if (allow.isEmpty() || (q.isEmpty() && allow.size() > 1 && skipAllBrowse(type)))
            return empty();
        if (type.equals(BLUEROMS)) {
            BlueRoms.Page result = BlueRoms.browseMany(net, q, allow, page, pool);
            return new SourcePage(result.games, result.next ? new Cursor(page + 1, 0) : null);
        }
        if (q.isEmpty() && type.equals(RETROSTIC) && allow.size() == 1)
            return Retrostic.browse(net, allow.get(0), page);
        if (q.isEmpty() && type.equals(EDGEEMU)) {
            String system = sample(type, allow).get(0);
            EdgeEmu.Slice batch = EdgeEmu.browse(net, system, page, position.offset, Net.currentCancel());
            return offers(batch.offers, batch.remaining ? new Cursor(page, position.offset + batch.offers.size())
                    : page < 28 ? new Cursor(page + 1, 0) : null);
        }
        if (q.isEmpty() && type.equals(MDK)) {
            MdkArcade.Listing batch = MdkArcade.browse(net, page, position.offset, Net.currentCancel());
            return offers(batch.offers, batch.next ? new Cursor(page, position.offset + 1)
                    : page < MdkArcade.sections() ? new Cursor(page + 1, 0) : null);
        }
        if (!q.isEmpty() && (type.equals(HEXROM) || type.equals(RETROSTIC)))
            return search(net, type, q, allow, page);
        List<Game> hits = browseMany(net, type, q, allow, page, pool);
        boolean pageable = !hits.isEmpty() && page < 10000;
        if (q.isEmpty()) {
            if (IA.equals(type))
                pageable = hits.size() == 60;
            else if (PS2CHD.equals(type))
                pageable = hits.size() >= 10;
            else if (ROMSPURE.equals(type))
                pageable = hits.size() >= 18;
        } else {
            // Search endpoints without paging must not repeat the same HTTP request.
            pageable &= (ROMSFUN.equals(type) && hits.size() >= 32) || (IA.equals(type) && hits.size() >= 60);
        }
        return new SourcePage(hits, pageable ? new Cursor(page + 1, 0) : null);
    }

    /** These indexes mix consoles on the server. Skip at most two empty pages on a scoped search.
     * Only the presence of the next page number is read. Construct all requests on the known origin. */
    static SourcePage search(Net net, String type, String query, Collection<String> allow, int first)
            throws Exception {
        String q = BlueRoms.query(query);
        if (q.isEmpty() || first < 1 || first > 10000)
            return empty();
        boolean hex = HEXROM.equals(type);
        require(hex || RETROSTIC.equals(type), "Ongeldige zoekbron.");
        String scope = allow != null && allow.size() == 1 ? allow.iterator().next() : null;
        for (int page = first; page < first + 3 && page <= 10000; page++) {
            List<Game> games = new ArrayList<>();
            String html;
            boolean more;
            if (hex) {
                String url = HexRom.BASE + (page > 1 ? "/page/" + page : "") + "/?s=" + Net.enc(q);
                html = HexRom.getHtml(net, url);
                more = html.contains("/page/" + (page + 1) + "/?s=");
                for (HexRom.Offer offer : HexRom.parse(html, scope, false))
                    if (allow == null || allow.contains(offer.system))
                        games.add(offer.game());
            } else {
                String url = Retrostic.BASE + "/search?" + (page > 1 ? "currentpage=" + page + "&" : "")
                        + "search_term_string=" + Net.enc(q);
                html = Retrostic.getHtml(net, url);
                more = html.contains("/search?currentpage=" + (page + 1) + "&");
                for (Retrostic.Offer offer : Retrostic.parse(html, scope))
                    if (allow == null || allow.contains(offer.system))
                        games.add(offer.game());
            }
            if (!games.isEmpty() || !more || allow == null || page == first + 2)
                return new SourcePage(games, more && page < 10000 ? new Cursor(page + 1, 0) : null);
        }
        return empty();
    }
}
