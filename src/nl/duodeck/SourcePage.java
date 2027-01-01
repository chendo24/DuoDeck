package nl.duodeck;

import java.util.*;
import java.util.concurrent.ExecutorService;
import static nl.duodeck.Catalog.*;
import static nl.duodeck.Net.require;
import static nl.duodeck.RomSources.*;

/** One read from a public catalogue. A cursor only carries local offsets and an optional validated item snapshot. */
final class SourcePage {
    static final class Cursor {
        final int page, offset;
        final ArchiveShelf.Window archive;
        Cursor(int page, int offset) {
            this(page, offset, null);
        }
        Cursor(int page, int offset, ArchiveShelf.Window archive) {
            this.page = page;
            this.offset = offset;
            this.archive = archive;
        }
    }
    static final Cursor FIRST = new Cursor(1, 0);
    final List<Game> games;
    final Cursor next;

    final int totalTitles, failedParts, loadedParts;
    final String partialSystems;

    SourcePage(List<Game> games, Cursor next) {
        this(games, next, -1, 0, 0);
    }
    SourcePage(List<Game> games, Cursor next, int totalTitles, int failedParts, int loadedParts) {
        this(games, next, totalTitles, failedParts, loadedParts, "");
    }
    SourcePage(List<Game> games, Cursor next, int totalTitles, int failedParts, int loadedParts, String partial) {
        this.games = games;
        this.next = next;
        this.totalTitles = totalTitles;
        this.failedParts = failedParts;
        this.loadedParts = loadedParts;
        this.partialSystems = partial;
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
        return read(net, type, query, targets, position, pool, null);
    }

    static SourcePage read(Net net, String type, String query, List<String> targets, Cursor position,
            ExecutorService pool, ArchiveShelf.Progress progress) throws Exception {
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
        if (type.equals(IA))
            return ArchiveShelf.read(net, q, allow, position, pool, progress);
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
        if (!q.isEmpty() && (type.equals(HEXROM) || type.equals(RETROSTIC) || type.equals(ROMSPURE)))
            return search(net, type, q, allow, page);
        List<Game> hits = browseMany(net, type, q, allow, page, pool);
        boolean pageable = !hits.isEmpty() && page < 10000;
        if (q.isEmpty()) {
            if (PS2CHD.equals(type))
                pageable = hits.size() >= 10;
            else if (ROMSPURE.equals(type))
                pageable = hits.size() >= 18;
        } else {
            // Search endpoints without paging must not repeat the same HTTP request.
            pageable &= ROMSFUN.equals(type) && hits.size() >= 32;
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
        require(hex || RETROSTIC.equals(type) || ROMSPURE.equals(type), "Ongeldige zoekbron.");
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
            } else if (ROMSPURE.equals(type)) {
                html = RomsPure.searchPage(net, q, page, Net.currentCancel());
                more = html.contains("/page/" + (page + 1) + "/?s=");
                for (Offer offer : RomsPure.cards(html, scope))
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
