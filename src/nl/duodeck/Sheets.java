package nl.duodeck;
import static nl.duodeck.Catalog.Game;
import static nl.duodeck.Scene.*;

import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/** One family of native dialogs. System focus, touch and input methods still work. */
final class Sheets {
    private final Main m;
    float density;
    int margin;

    Sheets(Main m) {
        this.m = m;
        metrics();
    }
    void metrics() {
        density = m.getResources().getDisplayMetrics().density;
        margin = dp(21);
    }
    int dp(float value) {
        return Math.round(value * density);
    }
    static String symbol(String key) {
        // a window about one console or one source keeps the picture of that console or source
        if (key.startsWith("Formaten · ") || key.startsWith("Test · "))
            return symbol(key.substring(key.indexOf('·') + 1).trim());
        String k = key.toLowerCase(Locale.ROOT);
        if (key.startsWith(QuickFolders.FIND)) return "folder-find";
        if (key.startsWith(QuickFolders.MAKE)) return "folder-new";
        if (key.startsWith(QuickFolders.SOURCES)) return "boeken";
        if (key.startsWith(QuickFolders.ADVANCED)) return "gear";
        if (key.startsWith(QuickFolders.IN_FOLDER)) return "pad";
        if (key.startsWith(QuickFolders.MATCH) || key.startsWith(QuickFolders.MODIFY)
                || key.startsWith(Platforms.STORAGE) || key.startsWith(QuickFolders.AGAIN)) return "folder";
        if (k.startsWith("nieuwe rom-map") || k.startsWith("mappen maken")) return "add";
        if (k.startsWith("mappen koppelen")) return "link";
        if (k.startsWith("hoofdmap gebruiken")) return "check";
        if (k.startsWith("indeling bekijken")) return "grid";
        if (k.startsWith("overslaan")) return "back";
        if (k.equals("taal")) return "language";
        String language = T.languageCode(key.split("   ·   ", 2)[0]);
        if (!language.isEmpty()) return "badge:" + language;
        if (k.startsWith("inktkleur")) return "potlood";
        if (k.startsWith("achtergrondmuziek") || k.startsWith("eigen achtergrond") || k.startsWith("eigen muziek")
                || k.startsWith("standaardmuziek") || k.startsWith("standaard muziek")) return "e_noot";
        if (k.equals("bronnen") || k.startsWith("downloads & bronnen")) return "boeken";
        if (k.startsWith("updates & dlc-map") || k.startsWith("update- & dlc-map")
                || k.startsWith("per spel in de hoofdmap") || k.startsWith("zelf een map kiezen")) return "folder";
        if (k.startsWith("updates & dlc verwijderen") || k.startsWith("alle updates & dlc verwijderen")
                || k.startsWith("losse updates & dlc")) return "trash";
        if (k.startsWith("updates & dlc") || k.startsWith("alles in wachtrij")) return "download";
        if (k.startsWith("update ") || k.startsWith("update ·") || k.startsWith("dlc")) return "box";
        if (k.equals("broncontrole") || k.equals("geen netwerk") || k.startsWith("bronnen testen") || k.startsWith("testen   ·")
                || k.endsWith(" bereikbaar") && k.matches("[0-9]+ van [0-9]+ bereikbaar"))
            return "refresh";
        if (k.startsWith("updates") || k.startsWith("bronnen verversen") || k.startsWith("automatisch verversen")) return "refresh";
        if (k.equals("bediening")) return "vraag";
        if (k.startsWith("bronmeldingen") || k.startsWith("melding")) return "info";
        if (k.startsWith("duoshop ")) return "download";
        if (k.startsWith("koppelcode")) return "link";
        if (k.startsWith("zichtbare platformen")) return "screen";
        if (k.startsWith("formaten en mapinfo") || k.startsWith("volledige spelgegevens")) return "info";
        if (k.startsWith("bibliotheek") || k.startsWith("torbox-bestanden")) return "library";
        if (k.startsWith("zip")) return "box";
        if (k.startsWith("hoe werken")) return "vraag";
        if (k.startsWith("licht")) return "sun";
        if (k.startsWith("donker")) return "moon";
        if (k.equals("systeem") || k.startsWith("systeem  ")) return "gear";
        if (k.startsWith("instellingen")) return "gear";
        if (k.startsWith("welkom")) return "dop";
        if (k.startsWith("handmatig bijwerken")) return "link";
        if (k.startsWith("meer resultaten") || k.startsWith("meer spellen") || k.startsWith("meer laden")) return "add";
        if (k.startsWith("account controleren") || k.startsWith("torbox-account gecontroleerd")) return "check";
        if (k.startsWith("niet gelukt") || k.startsWith("geen verbinding")) return "info";
        if (k.startsWith("alle spellen") || k.startsWith("alle zichtbare") || k.startsWith("alle systemen")
                || k.startsWith("alle platformen")) return "grid";
        if (k.startsWith("back-up") || k.startsWith("backup")) return "folder";
        if (k.startsWith("verras me")) return "star";
        if (k.startsWith("regio") || k.startsWith("alle regio")) return "vlag";
        if (k.startsWith("alleen via wi-fi")) return "wifi";
        if (k.startsWith("alleen directe")) return "download";
        if (k.startsWith("spel verwijderen") || k.contains("verwijderen uit map")) return "trash";
        if (k.startsWith("foto")) return "photo";
        String srcBadge = RomSources.badge(key);
        if (!srcBadge.isEmpty()) return "badge:" + srcBadge;
        if (k.startsWith("direct (turbo")) return "download";
        if (k.startsWith("automatisch")) return "star";
        if (k.startsWith("methode kiezen")) return "gear";
        if (k.startsWith("populair") || k.startsWith("naam (") || k.startsWith("kleinste") || k.startsWith("grootste"))
            return "sorteer";
        if (k.startsWith("sorteren") || k.startsWith("genre")
                || k.startsWith("filter") || k.startsWith("alle filters")) return "filter";
        if (k.startsWith("hoogste rating")) return "star";
        if (k.startsWith("alleen nog niet")) return "check";
        if (k.startsWith("knoppenindeling")) return "pad";
        if (k.startsWith("zichtbare platform")) return "pad";
        if (k.startsWith("hoofdmap volgen") || k.startsWith("hoofdmap kiezen")) return "folder";
        if (k.contains("opnieuw scannen") || k.contains("opnieuw proberen")) return "search";
        if (k.contains("mapconflict") || k.contains("niet beschikbaar")) return "info";
        if (k.startsWith("magnet") || k.contains("torrent"))
            return "link";
        if (k.startsWith("prowlarr") || k.startsWith("integraties") || k.contains("indexer")
                || k.contains("newznab") || k.contains("nieuwsgroep"))
            return "link";
        if (k.equals("staat in bibliotheek") || k.equals("download gelukt!"))
            return "check";
        if (k.startsWith("opslag") || k.startsWith("hoofdmap"))
            return "folder";
        if (k.startsWith("catalog") || k.startsWith("blader"))
            return "grid";
        if (k.startsWith("spelinfo") || k.startsWith("spelgegevens"))
            return "info";
        if (k.startsWith("verder via torbox") || k.startsWith("kies uit mijn torbox"))
            return "download";
        if (k.startsWith("ververs voor beschikbaarheid"))
            return "search";
        if (k.equals("alleen informatie"))
            return "info";
        if (k.contains("favoriet"))
            return "liked";
        if (k.contains("zoek") || k.contains("controleren"))
            return "search";
        if (k.contains("sleutel") || k.contains("code") || k.contains("token"))
            return "lock";
        if (k.contains("update") || k.contains("bijwerken"))
            return "download";
        if (k.contains("geluid") || k.contains("muziek") || k.contains("volume"))
            return "sound";
        if (k.contains("thema"))
            return "moon";
        if (k.contains("scherm") || k.startsWith("boven en onder"))
            return "screen";
        if (k.contains("toevoegen"))
            return "add";
        if (k.contains("torbox") || k.contains("account"))
            return "box";
        if (k.contains("link") || k.contains("magnet") || k.contains("torznab"))
            return "link";
        if (k.startsWith("andere bestanden") || k.startsWith("bron kiezen") || k.startsWith("andere bron"))
            return "search";
        if (k.contains("bron") || k.contains("map") || k.contains("lokaal"))
            return "folder";
        if (k.contains("download") || k.contains("bestand") || k.contains("opslaan"))
            return "download";
        if (k.contains("bediening") || k.contains("systeem"))
            return "pad";
        if (k.contains("duoshop") || k.contains("duodeck"))
            return "gear";
        String head = key.split("   ·   ", 2)[0].trim();
        String code = Systems.canonical(head);
        if (code != null)
            return "sys:" + code;
        return "grid";
    }
    /** Paper colour that belongs to a picture: the console's own, a fixed stamp for a source, else the ink. */
    static int tone(String s) {
        if (s.startsWith("sys:"))
            return systemColor(s.substring(4));
        if (s.startsWith("badge:")) {
            int idx = RomSources.badgeColorIndex(s);
            if (idx >= 0)
                return Papier.INKTEN[Math.floorMod(idx, Papier.INKTEN.length)];
        }
        switch (s) {
            case "trash":
                return Papier.MIS;
            case "check":
                return Papier.GOED;
            default:
                return Papier.accent;
        }
    }
    Papier.Blad shape(int color, float radius, int border) {
        Papier.Blad r = new Papier.Blad();
        r.setColor(color);
        r.setCornerRadius(dp(radius));
        if (border != 0)
            r.setStroke(dp(1.5f), border);
        return r;
    }
    /** Real dialog button drawn as a thick paper button that sinks in, with its key next to the word. */
    final class KnopVlak extends Drawable {
        final TextView knop;
        final boolean hoofd;
        final String toets;
        private boolean omlaag, gekozen;
        KnopVlak(TextView knop, boolean hoofd, String toets) {
            this.knop = knop;
            this.hoofd = hoofd;
            this.toets = toets;
        }
        @Override
        public boolean isStateful() {
            return true;
        }
        @Override
        protected boolean onStateChange(int[] staat) {
            boolean p = false, f = false;
            for (int q : staat) {
                p |= q == android.R.attr.state_pressed;
                f |= q == android.R.attr.state_focused;
            }
            boolean anders = p != omlaag || f != gekozen;
            omlaag = p;
            gekozen = f;
            if (anders)
                invalidateSelf();
            return anders;
        }
        @Override
        public void draw(Canvas c) {
            Rect g = getBounds();
            float px = Papier.px(c);
            int vul = hoofd ? Papier.accent : gekozen ? Papier.strook : Papier.kaart;
            RectF r = Papier.knop(c, new RectF(g), px * 4, vul, 3, omlaag ? 1 : 0);
            if (gekozen) {
                RectF q = new RectF(r);
                q.inset(px, px);
                if (hoofd) {
                    boolean leeft = Motion.enabled();
                    Papier.kniplijn(c, q, Papier.opAccent, leeft ? android.os.SystemClock.uptimeMillis() % 1200 / 600f : 0);
                    if (leeft)
                        Motion.sier(knop, 100);
                } else {
                    q.inset(px / 2, px / 2);
                    Papier.rand(c, q, px * 2, px, Papier.accent);
                }
            }
            String naam = gekozen && !toets.equals("B") ? "A" : toets;
            if (naam.isEmpty() || !m.controls.pad)
                return;
            float h = Math.min(20 * density, r.height() * .55f), breed = Papier.toetsBreed(naam, h),
                  tekst = knop.getPaint().measureText(knop.getText().toString()), x = r.centerX() - tekst / 2 - 7 * density - breed / 2;
            if (x - breed / 2 > r.left + px * 2)
                Papier.toets(c, naam, x, r.centerY(), h, vul != Papier.strook);
        }
        @Override
        public void setAlpha(int a) {}
        @Override
        public void setColorFilter(ColorFilter f) {}
        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
    static ColorStateList wissel(int gewoon, int gekozen) {
        return new ColorStateList(new int[][] {{android.R.attr.state_selected}, {}}, new int[] {gekozen, gewoon});
    }
    TextView label(String name, Typeface face, int size, int color) {
        return rawLabel(T.ui(name), face, size, color);
    }
    TextView rawLabel(String name, Typeface face, int size, int color) {
        TextView t = new TextView(m);
        t.setText(name);
        t.setTypeface(face);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);
        return t;
    }
    LinearLayout line(boolean vertical) {
        LinearLayout l = new LinearLayout(m);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        return l;
    }
    class Glyph extends View {
        private final RectF tekenvak = new RectF();
        final String iconName;
        final Game g;
        Glyph(String name, Game game) {
            super(m);
            iconName = symbol(name);
            g = game;
        }
        @Override
        public void onDraw(Canvas c) {
            float s = getWidth();
            if (g != null) {
                tekenvak.set(0, 0, s, s);
                cover(c, g, tekenvak, 0);
            } else
                Schrift.vakje(c, iconName, s);
        }
    }
    View head(String title, Game g) {
        LinearLayout container = line(true);
        container.setTag("heading");
        container.setPadding(margin, dp(19), margin, dp(12));
        Nav.Page previous = m.nav.parent();
        if (previous != null && previous.label.equals(Nav.label(title)))
            previous = previous.parent;
        if (previous != null || g != null) {
            TextView path = label(m.nav.trail(previous, true), bold, 13, tint);
            path.setTag("head_path");
            path.setSingleLine(true);
            path.setEllipsize(TextUtils.TruncateAt.START);
            path.setPadding(dp(1), 0, 0, dp(7));
            container.addView(path, -1, -2);
        }
        LinearLayout heading = line(false);
        container.addView(heading, -1, -2);
        Glyph glyph = new Glyph(title, g);
        glyph.setTag("head_glyph");
        {
            heading.addView(glyph, dp(g == null ? 40 : 68), dp(g == null ? 40 : 68));
        }
        LinearLayout labels = line(true);
        labels.setPadding(dp(13), 0, 0, 0);
        String headingLabel = g == null || !title.equals(g.title) && !title.equals(Scene.displayTitle(g)) ? T.ui(title) : title;
        TextView headingText = rawLabel(headingLabel, display, g == null ? kopmaat(headingLabel, false) : 22, ink);
        headingText.setTag("head_title");
        headingText.setMaxLines(headingLabel.length() > 40 ? 3 : 2);
        headingText.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(headingText, -1, -2);
        if (g != null) {
            String meta = Showcase.console(g.system);
            if (!g.region.equals("—"))
                meta += "   ·   " + g.region;
            if (!g.language.equals("—"))
                meta += "   ·   " + g.language;
            if (!g.licence.equals("Niet opgegeven"))
                meta += "   ·   " + g.licence;
            TextView detail = rawLabel(meta, bold, 13, soft);
            detail.setTag("head_meta");
            detail.setPadding(0, dp(5), 0, 0);
            detail.setMaxLines(2);
            labels.addView(detail, -1, -2);
        }
        heading.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        if (g != null) {
            TextView desc = rawLabel(g.description, body, 16, soft);
            desc.setTag("summary");
            if (desc.getText().length() == 0)
                desc.setVisibility(View.GONE);
            desc.setMaxLines(3);
            desc.setEllipsize(TextUtils.TruncateAt.END);
            desc.setPadding(0, dp(13), 0, dp(2));
            container.addView(desc, -1, -2);
        }
        View stripe = new View(m) {
            {
                setTag("head_lat");
            }
            @Override
            protected void onDraw(Canvas c) {
                Papier.lat(c, 0, 0, getWidth(), getHeight());
            }
        };
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(2.5f));
        sp.topMargin = dp(12);
        container.addView(stripe, sp);
        return container;
    }
    String title;
    Game game;
    AlertDialog.Builder builder(String title, Game game) {
        this.title = title;
        this.game = game;
        return new AlertDialog
                .Builder(m,
                        night ? android.R.style.Theme_Material_Dialog_Alert
                              : android.R.style.Theme_Material_Light_Dialog_Alert)
                .setCustomTitle(head(title, game))
                .setNegativeButton("Terug", (dialog, which) -> m.terug(dialog));
    }
    BaseAdapter rows(List<String> labels, boolean games) {
        return rows(labels, games, java.util.Collections.emptySet());
    }
    BaseAdapter rows(List<String> labels, boolean games, java.util.Set<Integer> disabled) {
        return new BaseAdapter() {
            public boolean areAllItemsEnabled() {
                return disabled.isEmpty();
            }
            public boolean isEnabled(int i) {
                return !disabled.contains(i);
            }
            public int getCount() {
                return labels.size();
            }
            public Object getItem(int i) {
                return labels.get(i);
            }
            public long getItemId(int i) {
                return i;
            }
            public View getView(int i, View recycled, ViewGroup root) {
                if (root.getParent() instanceof SoloPage)
                    return ((SoloPage) root.getParent()).row(i, labels.get(i), isEnabled(i), recycled);
                // a row that would come out the same is kept; the block rows are never marked
                Object merk = Arrays.asList(labels.get(i), isEnabled(i), Papier.versie, Papier.korrel, m.controls.pad);
                if (recycled != null && merk.equals(recycled.getTag()))
                    return recycled;
                LinearLayout row = line(false);
                row.setPadding(dp(10), dp(6), dp(10), dp(6));
                row.setAlpha(isEnabled(i) ? 1f : .6f);
                row.setMinimumHeight(dp(50));
                StateListDrawable vlak = new StateListDrawable();
                vlak.addState(new int[] {android.R.attr.state_selected}, Papier.rij(true));
                vlak.addState(new int[] {android.R.attr.state_pressed}, Papier.rij(true));
                vlak.addState(new int[0], Papier.rij(false));
                row.setBackground(vlak);
                if (DisplayChoice.bind(m, m.current, i, row, true)) {
                    LinearLayout names = (LinearLayout) row.getChildAt(0);
                    for (int n = 0; n < names.getChildCount(); n++)
                        ((TextView) names.getChildAt(n)).setTextColor(wissel(n == 0 ? Papier.rijTekst(false) : Papier.rijTekst2(false),
                                n == 0 ? Papier.rijTekst(true) : Papier.rijTekst2(true)));
                    return row;
                }
                String[] parts = labels.get(i).split("\n", 2);
                String name = parts[0].replace("＋   ", "").replace("★   ", "").replace("☆   ", "");
                boolean schakel = name.endsWith("   ·   Aan") || name.endsWith("   ·   Uit"), aan = name.endsWith("   ·   Aan");
                row.addView(new Glyph(name, null), dp(34), dp(34));
                LinearLayout copy = line(true);
                copy.setPadding(dp(11), 0, dp(6), 0);
                TextView caption = rawLabel(T.title(m.currentTitle, schakel ? name.substring(0, name.length() - 10) : name), black, 16, ink);
                caption.setTextColor(wissel(Papier.rijTekst(false), Papier.rijTekst(true)));
                caption.setMaxLines(2);
                caption.setEllipsize(TextUtils.TruncateAt.END);
                copy.addView(caption, -1, -2);
                if (parts.length > 1) {
                    TextView sub = label(parts[1].replace("\n", "  ·  "), body, 14, soft);
                    sub.setTextColor(wissel(Papier.rijTekst2(false), Papier.rijTekst2(true)));
                    sub.setPadding(0, dp(2), 0, 0);
                    sub.setMaxLines(2);
                    sub.setEllipsize(TextUtils.TruncateAt.END);
                    copy.addView(sub, -1, -2);
                }
                row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
                if (schakel) {
                    Schrift.Schakel k = new Schrift.Schakel(m);
                    k.setTypeface(black);
                    k.setTextSize(14);
                    k.toon(name.substring(0, name.length() - 10), aan);
                    row.addView(k, dp(74), dp(32));
                } else {
                    Schrift.Pijl pijl = new Schrift.Pijl(m);
                    row.addView(pijl, dp(26), dp(26));
                }
                row.setTag(merk);
                return row;
            }
        };
    }
    // ListView.setSelection in touch mode only records a future selection. Move
    // focus to the list first, so Android draws its selector and handles A itself.
    static void selectRow(ListView list, int index) {
        if (index < 0 || index >= list.getCount() || !list.isAttachedToWindow())
            return;
        if (list.requestFocusFromTouch())
            list.setSelection(index);
    }
    /** Chooses this row and shows it a little above the middle, on a page that has no ride of its own. */
    static void naarMidden(ListView list, int index) {
        selectRow(list, index);
        if (list.getSelectedItemPosition() == index)
            list.setSelectionFromTop(index, Math.round(list.getHeight() * .35f));
    }
    /** Once the changed rows are laid out this one stands at the height where it stood, and then the rest may move. */
    static void blijf(ListView list, int index, int top, Runnable daarna) {
        blijf(list, index, () -> top, daarna);
    }
    static void blijf(ListView list, int index, java.util.function.IntSupplier target, Runnable daarna) {
        list.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            int keer;
            public boolean onPreDraw() {
                if (list.isLayoutRequested() && ++keer < 4)
                    return true;
                android.view.ViewTreeObserver kijk = list.getViewTreeObserver();
                if (kijk.isAlive())
                    kijk.removeOnPreDrawListener(this);
                View rij = list.getChildAt(index - list.getFirstVisiblePosition());
                int top = target.getAsInt();
                if (rij != null && rij.getTop() != top)
                    list.scrollListBy(rij.getTop() - top);
                daarna.run();
                return true;
            }
        });
        list.invalidate();
    }
    // Never let platform button order, a translated caption or a screen switch
    // arm an irreversible action. Keep input fields and ordinary dialogs alone.
    static Button safeButton(AlertDialog dialog) {
        Button action = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button back = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (action == null || back == null || !back.isEnabled()
                || action.getVisibility() != View.VISIBLE || back.getVisibility() != View.VISIBLE
                || dialog.getListView() != null || dialog.getCurrentFocus() instanceof EditText)
            return null;
        switch (T.action(action)) {
            case "Verwijderen":
            case "Loskoppelen":
            case "Wissen":
            case "Stoppen":
            case "Wachtrij legen":
            case "Lijst wissen":
            case "Terugzetten":
                return back;
            default:
                return null;
        }
    }

    static void initialFocus(AlertDialog dialog) {
        Button back = safeButton(dialog);
        if (back == null)
            return;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setFocusedByDefault(false);
        back.setFocusedByDefault(true);
        back.setFocusableInTouchMode(true);
        back.requestFocus();
    }

    void style(AlertDialog d) {
        Window w = d.getWindow();
        Motion.noFocusHighlight(w.getDecorView());
        bladVan = null;
        w.setBackgroundDrawable(new Schrift.Briefje(density));
        w.setDimAmount(.46f);
        View headRoot = w.getDecorView().findViewWithTag("heading");
        if (headRoot != null) {
            kleur(headRoot, "head_path", tint);
            kleur(headRoot, "head_title", ink);
            kleur(headRoot, "head_meta", soft);
            kleur(headRoot, "summary", soft);
            kleur(headRoot, "brief", ink);
        }
        kleur(w.getDecorView(), "inktuitleg", ink);
        View breed = w.getDecorView().findViewWithTag("breed");
        if (breed instanceof ScrollView && ((ScrollView) breed).getChildAt(0) instanceof TorBoxSetup.Koppelkaart)
            ((TorBoxSetup.Koppelkaart) ((ScrollView) breed).getChildAt(0)).kleur(this);
        View inp = w.getDecorView().findViewWithTag("input");
        if (inp instanceof EditText)
            styleInput((EditText) inp);
        // the button next to a secret field
        if (inp != null && inp.getParent() instanceof LinearLayout)
            for (int i = 0; i < ((ViewGroup) inp.getParent()).getChildCount(); i++) {
                View v = ((ViewGroup) inp.getParent()).getChildAt(i);
                if (v instanceof TextView && v != inp && !(v instanceof Schrift.Knop) && "plakken".equals(v.getTag())) {
                    ((TextView) v).setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {Papier.strookTekst, ink}));
                    v.setBackground(new KnopVlak((TextView) v, false, ""));
                    v.setPadding(dp(16), 0, dp(16), Math.round(Papier.korrel * 3));
                    v.setMinimumHeight(dp(54));
                    ((TextView) v).setMinHeight(dp(54));
                }
            }
        for (int i = 0; i < 12; i++) {
            View chip = w.getDecorView().findViewWithTag("recentChip:" + i);
            if (!(chip instanceof TextView))
                break;
            strookje((TextView) chip, false);
        }
        View leeg = w.getDecorView().findViewWithTag("recentWis");
        if (leeg instanceof TextView)
            strookje((TextView) leeg, true);
        Rect frame = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        w.setLayout(breedte(d, frame, dp(32)), WindowManager.LayoutParams.WRAP_CONTENT);
        boolean ruim = m.dual() && d.getListView() == null;
        // a short form has a small title and a small bar, see form()
        int laag = !ruim && inp instanceof EditText && kort(frame) ? dp(110) : dp(180);
        int maxBodyH = ruim ? frame.height() * 72 / 100 : Math.max(dp(160), Math.max(frame.height() * 54 / 100, frame.height() - laag));
        // Clamp tall ScrollViews (both message contentPanel and customPanel) so the bottom button bar NEVER clips!
        TextView message = d.findViewById(android.R.id.message);
        if (message != null) {
            message.setTypeface(body);
            if (!T.dutch() && message.getTag() == null) {
                String bodyText = message.getText().toString();
                message.setText(title(d).equals("Bediening") ? Schrift.help(bodyText) : T.ui(bodyText));
                message.setTag("translated");
            }
            String tekst = message.getText().toString();
            if (!tekst.isEmpty() && Character.isWhitespace(tekst.charAt(tekst.length() - 1)))
                message.setText(message.getText().subSequence(0, tekst.stripTrailing().length()));
            if (title(d).equals("Bediening"))
                message.setText(Schrift.toetsen(message.getText().toString()));
            message.setTextSize(17);
            message.setTextColor(ink);
            message.setLineSpacing(dp(3), 1);
            message.setPadding(margin, dp(2), margin, dp(12));
            ViewParent mp = message.getParent();
            while (mp instanceof View && !(mp instanceof ScrollView))
                mp = mp.getParent();
            if (mp instanceof ScrollView) {
                final ScrollView msgScroll = (ScrollView) mp;
                msgScroll.setVerticalScrollBarEnabled(true);
                msgScroll.setScrollBarSize(Math.round(Papier.korrel * 2));
                msgScroll.setVerticalScrollbarThumbDrawable(new Papier.Blad(Papier.accent, 0, 0, 0));
                if (msgScroll.getLayoutParams() != null) {
                    msgScroll.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    msgScroll.requestLayout();
                }
                // Leave room for the breadcrumb, heading, bottom bar and window insets on
                // shorter phones as well. Only the message scrolls, never the action row.
                int maxTekst = ruim ? Math.min(maxBodyH, frame.height() - dp(196))
                        : Math.min(maxBodyH, Math.max(dp(82), frame.height() - dp(260)));
                msgScroll.post(() -> {
                    if (d.isShowing() && msgScroll.getMeasuredHeight() > maxTekst
                            && msgScroll.getLayoutParams() != null) {
                        msgScroll.getLayoutParams().height = maxTekst;
                        msgScroll.requestLayout();
                    }
                });
            }
        }
        View customPanel = d.findViewById(android.R.id.custom);
        if (customPanel instanceof ViewGroup && ((ViewGroup) customPanel).getChildCount() > 0) {
            View child = ((ViewGroup) customPanel).getChildAt(0);
            if (child instanceof ScrollView) {
                if (child.getLayoutParams() != null) {
                    child.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    child.requestLayout();
                }
                child.post(() -> {
                    if (d.isShowing() && child.getMeasuredHeight() > maxBodyH && child.getLayoutParams() != null) {
                        child.getLayoutParams().height = maxBodyH;
                        child.requestLayout();
                    }
                });
            }
        }
        ListView list = d.getListView();
        if (list != null) {
            list.setDivider(null);
            list.setSelector(android.R.color.transparent);
            list.setDrawSelectorOnTop(false);
            list.setPadding(dp(14), dp(6), dp(14), dp(6));
            list.setClipToPadding(false);
            list.setVerticalScrollBarEnabled(true);
            list.setVerticalFadingEdgeEnabled(false);
            list.setSoundEffectsEnabled(false);
            Motion.tuneScroll(list);
            list.setDividerHeight(dp(5));
            list.post(() -> {
                if (d == m.current && d.isShowing()
                        && (d.getCurrentFocus() == null
                                || (list.hasFocus()
                                        && list.getSelectedItemPosition() == AdapterView.INVALID_POSITION)))
                    selectRow(list, Math.max(0, list.getSelectedItemPosition()));
            });
        }
        // Keep the real AlertDialog buttons and listeners, but control how their
        // width is shared. The platform may stack a ButtonBarLayout vertically at
        // large font sizes. Width=0 + weight would then leave all actions invisible.
        ViewGroup buttonGroup = null;
        ViewGroup buttonPanel = null;
        List<Button> shownButtons = new ArrayList<>(3);
        // Display order: Neutral (-3), Negative (-2 "Terug"), Positive (-1 primary CTA)
        for (int i : new int[] {-3, -2, -1}) {
            Button btn = d.getButton(i);
            if (btn == null || btn.getVisibility() != View.VISIBLE)
                continue;
            shownButtons.add(btn);
            if (buttonGroup == null && btn.getParent() instanceof ViewGroup) {
                buttonGroup = (ViewGroup) btn.getParent();
                if (buttonGroup.getParent() instanceof ViewGroup)
                    buttonPanel = (ViewGroup) buttonGroup.getParent();
            }
        }
        if (buttonGroup != null) {
            if (buttonPanel instanceof ScrollView && buttonGroup instanceof LinearLayout
                    && buttonGroup.getClass() != LinearLayout.class
                    && buttonPanel.getChildCount() == 1 && buttonPanel.getChildAt(0) == buttonGroup) {
                LinearLayout bar = new LinearLayout(m);
                bar.setId(buttonGroup.getId());
                bar.setOrientation(LinearLayout.HORIZONTAL);
                ViewGroup.LayoutParams params = buttonGroup.getLayoutParams();
                buttonPanel.removeView(buttonGroup);
                for (Button button : shownButtons) {
                    if (button.getParent() instanceof ViewGroup)
                        ((ViewGroup) button.getParent()).removeView(button);
                    bar.addView(button);
                }
                buttonPanel.addView(bar, params);
                buttonGroup = bar;
            }
            // Remove the spacer used by Android to align a single button at the end.
            for (int ci = 0; ci < buttonGroup.getChildCount(); ci++) {
                View ch = buttonGroup.getChildAt(ci);
                if (!(ch instanceof Button))
                    ch.setVisibility(View.GONE);
            }
            if (buttonGroup instanceof LinearLayout) {
                LinearLayout ll = (LinearLayout) buttonGroup;
                ll.setOrientation(LinearLayout.HORIZONTAL);
                ll.setGravity(Gravity.CENTER_VERTICAL);
            }
            int barH = dp(72);
            buttonGroup.setBackground(null);
            buttonGroup.setPadding(dp(16), dp(12), dp(16), dp(12));
            buttonGroup.setMinimumHeight(barH);
            if (buttonGroup.getLayoutParams() != null) {
                buttonGroup.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
                buttonGroup.getLayoutParams().height = barH;
                buttonGroup.setLayoutParams(buttonGroup.getLayoutParams());
            }
            if (buttonPanel != null) {
                buttonPanel.setPadding(0, 0, 0, 0);
                buttonPanel.setMinimumHeight(barH);
                if (buttonPanel instanceof ScrollView)
                    ((ScrollView) buttonPanel).setFillViewport(true);
                if (buttonPanel.getLayoutParams() != null) {
                    buttonPanel.getLayoutParams().width = ViewGroup.LayoutParams.MATCH_PARENT;
                    buttonPanel.getLayoutParams().height = barH;
                    buttonPanel.setLayoutParams(buttonPanel.getLayoutParams());
                }
            }
            for (int idx = 0; idx < shownButtons.size(); idx++) {
                Button btn = shownButtons.get(idx);
                boolean isPrimary = btn == d.getButton(-1);
                btn.setStateListAnimator(null);
                btn.setSoundEffectsEnabled(false);
                btn.setAllCaps(false);
                btn.setTypeface(black);
                btn.setTextSize(16);
                btn.setTextColor(isPrimary ? ColorStateList.valueOf(Papier.opAccent)
                        : new ColorStateList(new int[][] {{android.R.attr.state_focused}, {}}, new int[] {Papier.strookTekst, Papier.inkt}));
                // B always goes back, so its key only stands on the button that does the same
                T.button(btn);
                boolean terug = btn == d.getButton(-2) && ("Terug".equals(T.action(btn)) || "Annuleren".equals(T.action(btn)));
                btn.setBackground(new KnopVlak(btn, isPrimary, terug ? "B" : ""));
                btn.setGravity(Gravity.CENTER);
                btn.setSingleLine(false);
                btn.setHorizontallyScrolling(false);
                btn.setMaxLines(2);
                // Leave room for two lines and scale down long labels only when
                // necessary, even for the built-in Dutch copy at 200% text size.
                int targetSize = Math.round(android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_SP, 16, btn.getResources().getDisplayMetrics()));
                btn.setAutoSizeTextTypeUniformWithConfiguration(dp(11), Math.max(dp(11) + 1, targetSize), 1,
                        android.util.TypedValue.COMPLEX_UNIT_PX);
                btn.setEllipsize(TextUtils.TruncateAt.END);
                btn.setIncludeFontPadding(false);
                btn.setPadding(dp(6), 0, dp(6), Math.round(Papier.korrel * 3));
                btn.setMinWidth(0);
                btn.setMinimumWidth(0);
                btn.setMinHeight(dp(48));
                btn.setMinimumHeight(dp(48));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48),
                        // three words of different length do not fit a phone in equal parts
                        shownButtons.size() < 3 ? 1f : btn.getPaint().measureText(btn.getText().toString()) + dp(30));
                lp.leftMargin = idx > 0 ? dp(10) : 0;
                lp.rightMargin = 0;
                lp.topMargin = 0;
                lp.bottomMargin = 0;
                btn.setLayoutParams(lp);
            }
        }
        blad(d, false);
    }
    /** High enough for a finger; with a controller, or in a low window above the keyboard, height is worth more. */
    private void vinger(TextView v) {
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setMinHeight(m.controls.pad || kort(m.getWindowManager().getCurrentWindowMetrics().getBounds()) ? 0 : dp(44));
    }
    /** A slip with a word that was searched for before, or the one that clears them. A controller can stand on it. */
    private void strookje(TextView t, boolean wis) {
        StateListDrawable b = new StateListDrawable();
        Papier.Blad hier = new Papier.Blad(Papier.strook, 0, dp(6), 0);
        hier.setStroke(Math.round(Papier.korrel * 2), Papier.accent);
        b.addState(new int[] {android.R.attr.state_focused}, hier);
        if (!wis)
            b.addState(new int[0], new Papier.Blad(Papier.papier, Papier.rand, dp(6), 1));
        t.setBackground(b);
        t.setTextColor(new ColorStateList(new int[][] {{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}},
                new int[] {Papier.strookTekst, wis ? tint : ink, wis ? soft : ink}));
        t.setTextSize(15);
        t.setPadding(dp(11), dp(6), dp(wis ? 11 : 13), dp(8));
        vinger(t);
    }
    private boolean kort(Rect frame) {
        return frame.height() < dp(468) && frame.width() > frame.height();
    }
    /** The width of a note. One that can put its parts side by side does so where height is short. */
    private int breedte(AlertDialog d, Rect frame, int rand) {
        boolean breed = frame.height() < dp(560) && frame.width() > frame.height() * 1.2f && d.getWindow().getDecorView().findViewWithTag("breed") != null;
        return Math.min(dp(breed ? 640 : 504), frame.width() - rand);
    }
    private static void kleur(View root, String tag, int kleur) {
        View v = root.findViewWithTag(tag);
        if (v instanceof TextView)
            ((TextView) v).setTextColor(kleur);
    }
    private AlertDialog bladVan;
    private int bladStand;
    private boolean bladPagina;
    /** Windows that get a whole page of their own on a single screen as well. */
    private static boolean bladzijde(String title) {
        return title.startsWith("Welkom bij") || title.equals(Inktdoos.TITEL);
    }
    /**
     * Gives a window its place. On the upper screen of a pair (boven) every question becomes a page: the
     * title in ink, the words on a note and a picture standing next to it; the buttons are on the lower
     * screen. On one screen a question is a note, and the greeting and the pencil box fill a page.
     */
    void blad(AlertDialog d, boolean boven) {
        Window w = d.getWindow();
        View decor = w.getDecorView();
        Rect frame = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        boolean lijst = d.getListView() != null, vol = !lijst && (boven || bladzijde(title(d))), schrift = lijst && m.dual() && !boven;
        // with the screens swapped the shelf makes room for a question, so the note gets a sheet of its own
        boolean opVel = !lijst && !vol && m.dual() && !boven;
        // a page reaches the edges of the glass, so its note keeps clear of the camera and the gesture bar
        WindowInsets rand = vol && !boven ? m.primary.getRootWindowInsets() : null;
        Insets veilig = rand == null ? Insets.NONE : DeckView.safe(rand, !m.controls.pad);
        int stand = Objects.hash(boven, vol, schrift, opVel, frame.width(), frame.height(),
                veilig.left, veilig.top, veilig.right, veilig.bottom, Papier.versie);
        ViewGroup inhoud = d.findViewById(android.R.id.content);
        View kaart = inhoud == null ? null : inhoud.getChildAt(0);
        if (bladVan == d && bladStand == stand || kaart == null || kaart instanceof SoloPage)
            return;
        bladVan = d;
        bladStand = stand;
        bladPagina = vol || schrift || opVel;
        View kop = decor.findViewWithTag("heading");
        ViewGroup.LayoutParams lp = kaart.getLayoutParams();
        FrameLayout.LayoutParams fp = lp instanceof FrameLayout.LayoutParams ? (FrameLayout.LayoutParams) lp : new FrameLayout.LayoutParams(-1, -2);
        fp.setMargins(0, 0, 0, 0);
        fp.width = -1;
        fp.height = -2;
        fp.gravity = Gravity.TOP | Gravity.START;
        kaart.setBackground(null);
        kaart.setPadding(0, 0, 0, 0);
        View midden = midden(d);
        if (midden != null) {
            midden.setBackground(null);
            midden.setPadding(0, 0, 0, 0);
        }
        kop(kop, vol && boven, vol || schrift);
        TextView message = d.findViewById(android.R.id.message);
        EditText veld = decor.findViewWithTag("input");
        if (message != null)
            message.setTextSize(boven ? title(d).equals("Bediening") ? 19 : message.length() < 130 ? 27 : message.length() < 260 ? 23 : 20 : vol && frame.height() > dp(470) ? 20 : 17);
        if (veld != null && m.currentTitle.startsWith("Zoek"))
            veld.setTextSize(boven ? 42 : 18);
        if (veld != null && veld.getHint() != null) {
            // the hint is a sentence and the typed words are few, so on top only the words are large
            android.text.SpannableString tip = new android.text.SpannableString(veld.getHint().toString());
            if (boven && m.currentTitle.startsWith("Zoek"))
                tip.setSpan(new android.text.style.RelativeSizeSpan(.6f), 0, tip.length(), 0);
            veld.setHint(tip);
        }
        knoppen(d, !(boven && vol));
        if (vol) {
            boolean staand = Schrift.Bladzijde.staand(frame.width(), frame.height());
            w.setBackgroundDrawable(new Schrift.Bladzijde(decor, title(d).equals(Inktdoos.TITEL) ? "dop_inkt" : symbol(title(d))));
            w.setLayout(-1, -1);
            w.setDimAmount(0);
            boolean doos = title(d).equals(Inktdoos.TITEL);
            if (staand) {
                fp.gravity = Gravity.BOTTOM;
                fp.setMargins(dp(16), 0, dp(10), Math.max(dp(18), veilig.bottom + dp(6)));
                // sixteen pencils need their height, also on a short phone
                fp.height = doos ? Math.max(Math.round(frame.height() * .53f), Math.min(dp(430), Math.round(frame.height() * .68f))) : -2;
            } else {
                int links = boven ? Math.round(Showcase.KANT * frame.width() / 960f)
                        : Math.max(Math.round(Papier.korrel * 8) + dp(16), veilig.left + dp(6));
                fp.width = Math.max(Math.round(frame.width() * .56f) - links, boven ? 0 : Math.min(dp(290), frame.width() - links - dp(16)));
                fp.gravity = (boven ? Gravity.TOP : Gravity.CENTER_VERTICAL) | Gravity.START;
                fp.setMargins(links, dp(boven ? 34 : 8), 0, dp(boven ? 26 : 8));
                fp.height = doos && !boven ? Math.min(frame.height() - dp(12), dp(520)) : -2;
            }
            if (!boven)
                kaart.setBackground(new Schrift.Briefje(density));
            else if (midden != null) {
                midden.setBackground(new Schrift.Briefje(density));
                if (message != null && message.getVisibility() == View.VISIBLE)
                    message.setPadding(dp(18), dp(12), dp(18), dp(16));
                else
                    midden.setPadding(dp(2), dp(veld != null && !m.currentTitle.contains("TorBox") ? 20 : 15), dp(6), dp(veld != null && !m.currentTitle.contains("TorBox") ? 22 : 8));
            }
        } else if (schrift) {
            w.setBackgroundDrawable(new Schrift.Vel());
            w.setLayout(-1, -1);
            w.setDimAmount(0);
            fp.height = -1;
            fp.setMargins(Math.round(Papier.korrel * 11), dp(4), dp(4), dp(4));
        } else if (opVel) {
            w.setBackgroundDrawable(new Schrift.Vel());
            w.setLayout(-1, -1);
            w.setDimAmount(0);
            fp.width = breedte(d, frame, dp(64));
            // a field stays high on the sheet, clear of the keyboard of Android
            fp.gravity = (veld != null ? Gravity.TOP : Gravity.CENTER_VERTICAL) | Gravity.CENTER_HORIZONTAL;
            fp.topMargin = veld != null ? dp(10) : 0;
            kaart.setBackground(new Schrift.Briefje(density));
        } else if (!lijst) {
            w.setBackgroundDrawable(new Schrift.Briefje(density));
            w.setLayout(breedte(d, frame, dp(32)), WindowManager.LayoutParams.WRAP_CONTENT);
            if (message != null && message.length() > 0) {
                // AlertDialogLayout can give the scroll panel all remaining height, regardless of
                // its LayoutParams. Bound the window itself on phones that shift it below a cutout.
                WindowInsets screen = m.primary.getRootWindowInsets();
                Insets edges = screen == null ? Insets.NONE : screen.getInsetsIgnoringVisibility(
                        WindowInsets.Type.displayCutout() | WindowInsets.Type.systemBars());
                int edge = Math.max(dp(20), Math.max(edges.top, edges.bottom));
                int available = Math.max(frame.height() * 2 / 3, frame.height() - 2 * edge);
                decor.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                        view.removeOnLayoutChangeListener(this);
                        if (b - t > available && d.isShowing() && w.getAttributes().height == -2)
                            w.setLayout(w.getAttributes().width, available);
                    }
                });
            }
        }
        kaart.setLayoutParams(fp);
        if (!boven && title(d).equals(Inktdoos.TITEL) && frame.height() < dp(470) && kop != null) {
            // on a low screen the pencils get the room
            toon(kop, "head_path", false);
            kop.setPadding(margin, dp(10), margin, dp(4));
        }
        // what the lower screen already offers is not repeated here
        toon(decor, "dubbel", !boven);
        View doos = decor.findViewWithTag("inktdoos"), proef = decor.findViewWithTag("inktvoorbeeld");
        if (doos != null)
            doos.setVisibility(boven ? View.GONE : View.VISIBLE);
        if (proef != null)
            proef.setVisibility(boven || frame.height() > dp(470) ? View.VISIBLE : View.GONE);
        if (proef != null)
            proef.getLayoutParams().height = dp(boven ? 84 : 64);
        TextView uitleg = decor.findViewWithTag("inktuitleg");
        if (uitleg != null)
            uitleg.setTextSize(boven ? 21 : 16);
        if (veld != null)
            veld.setMinimumHeight(dp(boven ? (m.currentTitle.startsWith("Zoek") ? 96 : 60) : (kort(frame) ? 44 : 54)));
    }
    /** True while this window is a page of its own, so nothing behind it needs to be dimmed. */
    boolean pagina(AlertDialog d) {
        return bladVan == d && bladPagina;
    }
    private static void toon(View v, String tag, boolean aan) {
        if (tag.equals(v.getTag()))
            v.setVisibility(aan ? View.VISIBLE : View.GONE);
        else if (v instanceof ViewGroup)
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) toon(((ViewGroup) v).getChildAt(i), tag, aan);
    }
    private String title(AlertDialog d) {
        return d == m.current && m.currentTitle != null ? m.currentTitle : title == null ? "" : title;
    }
    /** The part between title and buttons, whether it holds a message or views of our own. */
    private static View midden(AlertDialog d) {
        View v = d.findViewById(android.R.id.message);
        if (v == null || !v.isShown() && v.getVisibility() != View.VISIBLE || v.getParent() == null)
            v = d.findViewById(android.R.id.custom);
        while (v != null && v.getParent() instanceof ViewGroup) {
            ViewGroup p = (ViewGroup) v.getParent();
            if (p.findViewById(android.R.id.button1) != null)
                return v;
            v = p;
        }
        return null;
    }
    /** The full name of a game is much longer than the name of a page, so it is written smaller. */
    private static int kopmaat(String tekst, boolean strook) {
        return tekst.length() > 40 ? strook ? 29 : 20 : strook ? 38 : 25;
    }
    private void kop(View kop, boolean strook, boolean groot) {
        if (!(kop instanceof ViewGroup))
            return;
        View brief = kop.findViewWithTag("brief");
        if (!strook && brief != null && brief.getVisibility() == View.VISIBLE)
            return;
        for (String tag : new String[] {"head_path", "head_glyph", "head_lat"}) {
            View v = kop.findViewWithTag(tag);
            if (v != null)
                v.setVisibility(strook ? View.GONE : View.VISIBLE);
        }
        kop.setPadding(strook ? 0 : margin, dp(strook ? 0 : 16), strook ? 0 : margin, dp(strook ? 12 : 10));
        TextView t = kop.findViewWithTag("head_title");
        if (t == null || strook == t.getBackground() instanceof Schrift.Strook)
            return;
        ((View) t.getParent()).setPadding(dp(strook ? 0 : 13), 0, 0, 0);
        t.setBackground(strook ? new Schrift.Strook() : null);
        t.setTextColor(strook ? Papier.strookTekst : ink);
        t.setTextSize(kopmaat(t.getText().toString(), strook));
        t.setPadding(strook ? dp(18) : 0, dp(strook ? 4 : 0), strook ? dp(18) : 0, dp(strook ? 6 : 0));
        t.getLayoutParams().width = strook ? -2 : -1;
        t.requestLayout();
    }
    /** On the upper screen the buttons stay alive but take no room; the lower screen shows them. */
    private void knoppen(AlertDialog d, boolean zichtbaar) {
        for (int i = -3; i < 0; i++) {
            Button b = d.getButton(i);
            if (b == null || b.getVisibility() != View.VISIBLE || !(b.getParent() instanceof ViewGroup))
                continue;
            ViewGroup groep = (ViewGroup) b.getParent();
            groep.setImportantForAccessibility(zichtbaar ? View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                                                         : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            groep.setPadding(dp(zichtbaar ? 16 : 0), dp(zichtbaar ? 12 : 0), dp(zichtbaar ? 16 : 0), dp(zichtbaar ? 12 : 0));
            for (int q = 0; q < groep.getChildCount(); q++) {
                View v = groep.getChildAt(q);
                if (!(v instanceof Button) || v.getLayoutParams() == null)
                    continue;
                ((Button) v).setMinHeight(zichtbaar ? dp(48) : 0);
                v.setMinimumHeight(zichtbaar ? dp(48) : 0);
                v.getLayoutParams().height = zichtbaar ? dp(48) : 1;
            }
            View[] bakken = {groep, groep.getParent() instanceof View ? (View) groep.getParent() : groep};
            for (View v : bakken) {
                v.setMinimumHeight(zichtbaar ? dp(72) : 0);
                if (v.getLayoutParams() != null) {
                    v.getLayoutParams().height = zichtbaar ? dp(72) : 1;
                    v.requestLayout();
                }
            }
            return;
        }
    }
    // The IME can consume over half a short landscape window. Keep the action row on screen.
    void form(AlertDialog d, EditText edit, boolean upper) {
        View decor = d.getWindow().getDecorView();
        LinearLayout heading = decor.findViewWithTag("heading");
        if (heading == null)
            return;
        Rect bounds = m.getWindowManager().getCurrentWindowMetrics().getBounds();
        boolean shortForm = !upper && kort(bounds);
        TextView brief = heading.findViewWithTag("brief");
        if (brief == null && !shortForm || brief != null && (brief.getVisibility() == View.VISIBLE) == shortForm)
            return;
        if (brief == null) {
            brief = label(m.currentTitle, black, 15, ink);
            brief.setTag("brief");
            brief.setSingleLine(true);
            brief.setEllipsize(TextUtils.TruncateAt.END);
            brief.setAccessibilityHeading(true);
            heading.addView(brief, -1, -2);
        }
        for (int i = 0; i < heading.getChildCount(); i++) {
            View child = heading.getChildAt(i);
            child.setVisibility((child == brief) == shortForm ? View.VISIBLE : View.GONE);
        }
        heading.setPadding(margin, dp(shortForm ? 5 : 19), margin, dp(shortForm ? 3 : 12));
        edit.setPadding(dp(16), dp(shortForm ? 5 : 10), dp(12), dp(shortForm ? 9 : 14));
        edit.setMinimumHeight(dp(shortForm ? 44 : 53));
        Button button = d.getButton(-1);
        if (button != null && button.getParent() instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) button.getParent();
            int barH = dp(shortForm ? 56 : 72);
            group.setPadding(dp(12), dp(shortForm ? 4 : 12), dp(12), dp(shortForm ? 4 : 12));
            group.setMinimumHeight(barH);
            if (group.getLayoutParams() != null) {
                group.getLayoutParams().height = barH;
                group.setLayoutParams(group.getLayoutParams());
            }
            if (group.getParent() instanceof ViewGroup) {
                ViewGroup panel = (ViewGroup) group.getParent();
                panel.setMinimumHeight(barH);
                if (panel.getLayoutParams() != null) {
                    panel.getLayoutParams().height = barH;
                    panel.setLayoutParams(panel.getLayoutParams());
                }
            }
        }
    }
    static void keyboard(EditText edit) {
        edit.post(() -> {
            if (edit.isAttachedToWindow() && edit.hasWindowFocus() && edit.hasFocus()
                    && edit.getShowSoftInputOnFocus())
                edit.getContext().getSystemService(android.view.inputmethod.InputMethodManager.class)
                        .showSoftInput(edit, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
    }
    /** The line you write on: white paper with the marks of a ruler along the lower edge. */
    static final class Regel extends Drawable {
        @Override
        public void draw(Canvas c) {
            RectF r = new RectF(getBounds());
            float px = Papier.px(c);
            Papier.vlak(c, r, px * 3, Papier.rand);
            r.inset(px, px);
            Papier.vlak(c, r, px * 2, Papier.kaart);
            c.drawRect(r.left, r.top, r.left + px * 2, r.bottom, fill(Papier.accent));
            int i = 0;
            for (float x = r.left + px * 5; x < r.right - px * 2; x += px * 4, i++) {
                float d = i % 5 == 0 ? px * 3 : px * 1.5f;
                c.drawRect(x, r.bottom - d, x + px * .75f, r.bottom, fill(Papier.zacht));
            }
        }
        @Override
        public void setAlpha(int a) {}
        @Override
        public void setColorFilter(ColorFilter f) {}
        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
    void styleInput(EditText edit) {
        edit.setTextColor(ink);
        edit.setHintTextColor(soft);
        edit.setTextSize(18);
        edit.setTypeface(bold);
        edit.setBackground(new Regel());
        edit.setHighlightColor(mix(Papier.kaart, Papier.accent, .55f));
        Papier.Blad streep = new Papier.Blad(Papier.accentTekst, 0, 0, 0);
        streep.setSize(Math.round(Papier.korrel), dp(24));
        edit.setTextCursorDrawable(streep);
        edit.setPadding(dp(16), dp(10), dp(12), dp(14));
        edit.setMinimumHeight(dp(54));
    }
}
