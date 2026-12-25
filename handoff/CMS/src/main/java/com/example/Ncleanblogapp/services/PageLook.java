package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/**
 * Wygląd podstron usług i dzielnic. Treść w bazie zostaje taka, jaką zapisał panel, ze stylami wpisanymi w znaczniki.
 * Przy wyświetlaniu rozpoznajemy po tych stylach, czym jest fragment (cena, zaleta, zdjęcie, wezwanie), i nadajemy mu
 * klasę z site.scss. Fragment, którego nie znamy, zostaje ze swoim stylem. Powrót do dawnego wyglądu to poprzednia
 * wersja programu, bez zmian w bazie.
 */
public final class PageLook {
    /**
     * hero: pierwszy ekran, lead: akapit pod kafelkami na stronie bez własnych cen, intro: dalszy ciąg wstępu,
     * before i after: treść przed miejscem na galerię i za nim. Strona bez rozpoznanego wstępu ma tylko before.
     * mistPrices i mistGallery: tło ramki z cenami i galerii, żeby białe i jasnoniebieskie sekcje szły na zmianę.
     */
    public record Look(String hero, String lead, String intro, String before, String after, boolean mistPrices, boolean mistGallery) { }

    private static final Pattern LABEL_SPLIT = Pattern.compile("\\s*[•·|]\\s*");
    /** Bez oznaczeń z cyfrą, np. „Q5” i „CX-5”: tam wielkie litery są częścią nazwy. */
    private static final Pattern WORD = Pattern.compile("\\p{L}++(?:-\\p{L}++)*+(?!-?\\d)");
    /** Etykiety, które nic nie mówią ani klientowi, ani wyszukiwarce. */
    private static final Set<String> EMPTY_LABELS = Set.of("zakres usług", "proces czyszczenia", "korzyści dla klienta", "zobacz także", "nclean");
    private static final String EFFECT = "Efekt przed i po";
    private static final Map<String, Look> CACHE = new HashMap<>();

    private PageLook() { }

    /**
     * Ta sama treść daje ten sam wygląd, więc pamiętamy go dla ostatnio oglądanych stron.
     * key: usługa z tej strony albo null, priceBox i gallery: czy szablon wstawi ramkę z cenami i zdjęcia.
     */
    public static synchronized Look of(String html, String key, boolean priceBox, boolean gallery) {
        if (html == null) html = "";
        String name = key + priceBox + gallery + html;
        Look known = CACHE.get(name);
        if (known != null) return known;
        if (CACHE.size() >= 80) CACHE.clear();
        Look look = make(html, quote(key), priceBox, gallery);
        CACHE.put(name, look);
        return look;
    }

    private static Look make(String html, String quote, boolean priceBox, boolean gallery) {
        Element body = parse(html);
        Element top = body.selectFirst("section.nclean-hero-inner");
        if (top == null) return new Look(null, null, null, body.html(), "", true, false);
        Element page = top.parent();
        parts(page, quote);
        if (page.selectFirst(".priceRows") == null) fold(page);
        gaps(page);
        String[] intro = hero(top, priceBox);
        List<Element> bands = bands(page, quote);
        styles(page);
        gaps(page);
        StringBuilder before = new StringBuilder(), after = new StringBuilder();
        boolean passed = false, mist = intro[2] != null, mistPrices = mist;
        // Galeria realizacji wchodzi zaraz za sekcją „Efekt przed i po”, a gdy strona jej nie ma, to za cennikiem.
        boolean effect = page.text().contains(EFFECT);
        if (priceBox) mist = !mist;
        boolean mistGallery = mist;
        for (Element band : bands) {
            if (!band.hasClass("band--deep")) {
                if (mist) band.addClass("band--mist");
                mist = !mist;
            }
            (passed ? after : before).append(band.outerHtml());
            if (!passed) {
                mistGallery = mist;
                passed = effect ? band.text().contains(EFFECT) : band.selectFirst(".priceRows") != null;
                if (passed && gallery) mist = !mist;
            }
        }
        return new Look(intro[0], intro[1], intro[2], before.toString(), after.toString(), mistPrices, mistGallery);
    }

    /** Treść wpisu na blogu w jednej kolumnie. Tytuł wpisu jest jedynym H1, więc nagłówki H1 z treści schodzą o poziom niżej. */
    public static String article(String html, String key) {
        if (html == null || html.isBlank()) return "";
        String quote = quote(key);
        Element body = parse(html);
        body.select("img[sizes]").attr("sizes", "(min-width: 48rem) 44rem, 92vw");
        for (Element heading : body.select("h1")) heading.tagName("h2");
        parts(body, quote);
        for (Element section : body.select("section")) {
            if (dark(section)) callToAction(section.attr("class", "callout onDark").removeAttr("style"), quote);
            else if (!section.select("h2, h3, p, .cards, .points, .linkCards, .qa, .shot").isEmpty()) section.removeAttr("class").removeAttr("style");
        }
        // Ramka z edytora wokół wszystkich sekcji nic nie wnosi.
        for (Element frame : body.select("> div:has(> section)")) if (background(frame).isEmpty()) frame.unwrap();
        for (Element table : body.select("table")) table.wrap("<div class=\"tableBox\" tabindex=\"0\"></div>");
        styles(body);
        gaps(body);
        return body.html();
    }

    private static String quote(String key) {
        return key == null ? "/#Kontakt" : "/?usluga=" + key + "#Kontakt";
    }

    private static Element parse(String html) {
        Document document = Jsoup.parseBodyFragment(html);
        document.outputSettings().prettyPrint(false);
        Element body = document.body();
        for (Element link : body.select("a[href^=../]")) link.attr("href", link.attr("href").replaceFirst("^(?:\\.\\./)+", "/"));
        // Notatki autora wpisane jako komentarz nie są dla czytelnika.
        body.forEachNode(node -> { if (node instanceof Comment) node.remove(); });
        photos(body);
        return body;
    }

    /** Rozpoznane fragmenty dostają klasy. Sekcje zostają na swoim miejscu. */
    private static void parts(Element page, String quote) {
        // Etykieta bez klasy z edytora: krótki tekst na kolorowym tle.
        for (Element box : page.select("div[style]")) {
            if (box.childrenSize() == 0 && !box.text().isBlank() && !background(box).isEmpty() && box.closest(".nclean-price-grid") == null
                && (style(box, "display").equals("inline-block") || style(box, "position").equals("absolute"))) box.addClass("nclean-badge");
        }
        Labels labels = new Labels(page);
        for (Element mark : page.select("div, span")) if (mark.childrenSize() == 0 && mark.text().equals("✓")) mark.remove();
        for (Element box : page.select("div")) for (TextNode text : box.textNodes()) if (text.text().strip().equals("✓")) text.remove();
        for (Element empty : page.select("p, h1, h2, h3")) if (empty.childrenSize() == 0 && empty.text().replace('\u00a0', ' ').isBlank()) empty.remove();
        prices(page, quote);
        shots(page, labels);
        grids(page, labels);
        links(page);
        buttons(page);
        for (Element label : page.select("div.nclean-badge")) label(label, labels);
        for (Element box : page.select("div")) if (!box.hasClass("note") && background(box).equals("#e6f7ed") && !dark(box)) box.attr("class", "note").removeAttr("style");
        for (Element list : page.select("div:has(> details)")) {
            list.attr("class", "qa").removeAttr("style");
            // Pytanie jest nagłówkiem, więc widać je w spisie strony, choć odpowiedź jest zwinięta.
            for (Element question : list.select("> details > summary")) if (question.selectFirst("h2, h3, h4") == null) question.html("<h3>" + question.html() + "</h3>");
        }
        for (Element small : page.select("p.nclean-small-text")) small.attr("class", "small");
        for (Element line : page.select("p")) {
            if (line.childrenSize() == 1 && line.child(0).attr("href").startsWith("tel:") && line.ownText().isBlank()) {
                line.attr("class", "callLine");
                line.child(0).attr("class", "callBig").removeAttr("style").prepend("<i class=\"i i-phone\"></i>");
            } else if (line.childrenSize() > 0 && line.ownText().replaceAll("[•\\s\\u00a0]", "").isEmpty() && (line.ownText().contains("•") || line.parent().hasClass("card"))
                    && line.children().stream().allMatch(child -> child.is("a[href^=/wroclaw/]"))) {
                line.attr("class", "chips");
                line.children().removeAttr("style");
                line.textNodes().forEach(Node::remove);
            }
        }
        for (Element box : page.select("div")) if (dark(box)) callToAction(box.attr("class", "callout onDark").removeAttr("style"), quote);
        for (Element link : page.select("a")) link.forEachNode(node -> { if (node instanceof TextNode text) text.text(text.text().replaceFirst("\\s*→\\s*$", "")); });
    }

    /** Na stronach dzielnic cztery i więcej kart z samym opisem zwija się do listy. Nagłówki widać od razu, opis otwiera dotknięcie. */
    private static void fold(Element page) {
        for (Element list : page.select(".cards")) {
            if (list.childrenSize() < 4 || !list.children().stream().allMatch(card -> card.childrenSize() == 2 && card.child(0).is("h3")
                    && card.child(1).is("p") && card.ownText().isBlank() && card.select("a, img").isEmpty())) continue;
            list.attr("class", "qa");
            for (Element card : list.children()) {
                card.tagName("details").removeAttr("class").removeAttr("style");
                card.child(0).wrap("<summary></summary>");
            }
        }
    }

    // ---------- Rozpoznawanie po stylu ----------

    private static String style(Element element, String property) {
        Matcher found = Pattern.compile("(?:^|;)\\s*" + property + "\\s*:\\s*([^;!]+)").matcher(element.attr("style").toLowerCase(Locale.ROOT));
        return found.find() ? found.group(1).strip() : "";
    }

    private static String background(Element element) {
        return style(element, "background(?:-color)?").replace(" ", "");
    }

    private static boolean dark(Element element) {
        String color = background(element);
        return !element.hasClass("nclean-badge") && element.selectFirst("h2, h3") != null && (color.equals("#111") || color.equals("#1a7f3c"));
    }

    // ---------- Zdjęcia ----------

    /** Zdjęcie z panelu w rozmiarze ekranu zamiast oryginału. Oryginał otwiera dotknięcie. */
    static void photos(Element body) {
        for (Element image : body.select("img[src]")) {
            String source = image.attr("src").replaceFirst("^(?:\\.\\./)+", "/");
            Matcher own = Pattern.compile("^(?:https?://(?:www\\.)?nclean\\.pl)?/(?:uploads|images)/([^/?#]+\\.(?i:jpe?g|png|webp))$").matcher(source);
            if (!own.matches()) continue;
            image.attr("src", "/uploads/mini/800/" + own.group(1))
                .attr("srcset", SitePhotos.srcset(own.group(1).replace(" ", "%20")))
                .attr("sizes", "(min-width: 62rem) 34rem, 92vw").attr("loading", "lazy").attr("decoding", "async").removeAttr("title");
            if (image.closest("a") == null) image.wrap("<a href=\"/uploads/" + own.group(1) + "\"></a>");
        }
    }

    private static void shots(Element page, Labels labels) {
        for (Element frame : page.select("div:has(img)")) {
            if (!style(frame, "position").equals("relative") && !(style(frame, "overflow").equals("hidden") && frame.text().isBlank())) continue;
            Element photo = frame.selectFirst("a:has(img)");
            if (photo == null) photo = frame.selectFirst("img");
            photo.select("img").removeAttr("style");
            List<String> words = new ArrayList<>();
            for (Element label : frame.select("div.nclean-badge")) if (!label.text().equalsIgnoreCase("nclean")) words.add(labels.sentence(label.text()));
            Element figure = new Element("figure").attr("class", "shot").attr("data-zdjecia", "").appendChild(photo);
            // Podpis ma sens przy parze przed i po. Pojedyncze zdjęcie opisuje już tekst obok i alt.
            if (!words.isEmpty() && frame.parent().is("[class^=nclean-grid]")) figure.appendElement("figcaption").text(String.join(", ", words));
            frame.replaceWith(figure);
        }
    }

    // ---------- Cennik, karty i zalety ----------

    private static void prices(Element page, String quote) {
        for (Element grid : page.select(".nclean-price-grid")) {
            for (Element card : grid.children()) {
                var item = ServicePages.priceItem(card);
                if (item == null) continue;
                Element row = new Element("div").attr("class", "priceRow");
                Element about = row.appendElement("div");
                about.appendElement("h3").text(item.name());
                if (!item.note().isEmpty()) about.appendElement("p").text(item.note());
                about.appendElement("strong").attr("class", "priceAmount").text(item.amount());
                // Dodanie otwiera okno wyceny z tą pozycją. Bez JavaScriptu prowadzi do formularza.
                if (item.canPick()) row.appendElement("a").attr("class", "priceAdd").attr("href", quote).attr("data-wycena", "")
                    .attr("data-pozycja", item.name()).attr("aria-label", "Dodaj do wyceny: " + item.name()).append("<i class=\"i i-plus\"></i>Dodaj");
                card.replaceWith(row);
            }
            grid.attr("class", "priceRows").removeAttr("style");
        }
    }

    private static void grids(Element page, Labels labels) {
        for (Element grid : page.select("div[class^=nclean-grid], .nclean-service-grid, .nclean-facts, div[style*=grid]:not(:has(> details))")) {
            boolean facts = grid.hasClass("nclean-facts"), cards = grid.children().stream().anyMatch(cell -> cell.is("div") && !style(cell, "border-left").isEmpty());
            String kind = null;
            for (Element cell : grid.children()) {
                if (cell.is("figure")) {
                    kind = "shots";
                    // Dwa zdjęcia obok siebie, także na telefonie. Przy trzech pierwsze zajmuje tam całą szerokość.
                    boolean three = grid.childrenSize() == 3;
                    cell.select("img[sizes]").attr("sizes", three ? "(min-width: 48rem) 24rem, " + (cell.elementSiblingIndex() == 0 ? "92vw" : "46vw") : "(min-width: 48rem) 34rem, 46vw");
                }
                else if (cell.is("a") && !style(cell, "border-left").isEmpty()) kind = "linkCards";
                else if (cards) kind = "cards";
                else if (!background(cell).isEmpty()) kind = facts ? "facts" : "points";
                else continue;
                String single = Map.of("shots", "shot", "linkCards", "linkCard", "cards", "card", "facts", "fact", "points", "point").get(kind);
                cell.attr("class", single).removeAttr("style");
                // Tytuł i opis stoją jeden pod drugim, ale w tekście strony nadal dzieli je odstęp.
                for (Element line : cell.select("> br")) line.replaceWith(new TextNode(" "));
                Element name = cell.selectFirst("strong, h3");
                if (single.equals("point") && name != null && name.childrenSize() == 0 && name.text().matches("\\d+\\. .*")) {
                    // Numer rysuje arkusz stylów.
                    cell.addClass("point--step");
                    name.text(name.text().replaceFirst("^\\d+\\. ", ""));
                }
                if (single.equals("linkCard") && name == null) for (TextNode text : cell.textNodes()) if (!text.isBlank()) {
                    text.replaceWith(new Element("strong").text(text.text().strip()));
                    break;
                }
                if (single.equals("card")) {
                    var links = cell.select("> a, > p > a[href*=#Kontakt]");
                    if (!links.isEmpty()) {
                        Element row = cell.appendElement("div").attr("class", "go");
                        for (Element link : links) row.appendChild(link.removeAttr("style").attr("class", link.attr("href").contains("#Kontakt") ? "btn" : "more"));
                    }
                }
            }
            if (kind != null) grid.attr("class", kind).removeAttr("style");
        }
        // Cena w pierwszym ekranie od razu otwiera wycenę tej rzeczy, a nie przewija do opisu.
        for (Element fact : page.select(".fact")) {
            if (!fact.text().contains("zł")) continue;
            Element described = fact.attr("href").startsWith("#") ? page.getElementById(fact.attr("href").substring(1)) : null;
            Element quote = described == null ? page.selectFirst("a[href*=usluga]") : described.selectFirst("a[href*=usluga]");
            if (quote != null) fact.tagName("a").attr("href", quote.attr("href")).attr("data-wycena", "");
        }
    }

    /** Same linki jeden pod drugim, na przykład „Zobacz także”: lista z miejscem na palec. */
    private static void links(Element page) {
        for (Element section : page.select("section")) {
            List<Element> rows = section.children().stream().filter(part -> !part.is("h2, h3, .nclean-badge")).toList();
            List<Element> links = rows.stream().filter(part -> part.is("a[href^=/]")).toList();
            if (links.size() < 2 || !section.ownText().isBlank() || rows.stream().anyMatch(part -> !part.is("a, br")) || links.size() != rows.stream().filter(part -> part.is("a")).count()) continue;
            Element list = new Element("div").attr("class", "linkCards");
            for (Element link : links) list.appendElement("a").attr("class", "linkCard").attr("href", link.attr("href")).appendElement("strong").text(link.text());
            rows.forEach(Element::remove);
            section.appendChild(list);
        }
    }

    // ---------- Przyciski i etykiety ----------

    private static void buttons(Element page) {
        for (Element button : page.select("a")) {
            if (button.hasClass("btn") || button.hasClass("linkCard") || button.hasClass("fact")) continue;
            boolean call = button.attr("href").startsWith("tel:"), quote = button.attr("href").contains("#Kontakt");
            if (!button.hasClass("nclean-button") && (style(button, "display").isEmpty() || background(button).isEmpty())) continue;
            // Zielony przycisk zawsze oznacza wycenę, telefon jest obrysowany, a skok niżej na stronie to zwykły link.
            button.attr("class", quote ? "btn" : button.attr("href").startsWith("#") ? "more" : "btn btn--line").removeAttr("style");
            if (call) button.prepend("<i class=\"i i-phone\"></i>");
            Element row = button.parent();
            if (row.is("div") && style(row, "display").equals("flex")) row.attr("class", "go").removeAttr("style");
        }
        for (Element quote : page.select("a[href*=#Kontakt]")) quote.attr("data-wycena", "");
    }

    private static void label(Element label, Labels labels) {
        String text = label.text().strip();
        if (text.startsWith("★")) {
            label.tagName("p").attr("class", "proof").removeAttr("style").empty()
                .append("<span class=\"stars\" aria-hidden=\"true\">" + "<i class=\"i i-star\"></i>".repeat(5) + "</span> ").appendText(text.replaceFirst("^★+\\s*", ""));
            return;
        }
        if (EMPTY_LABELS.contains(text.toLowerCase(Locale.ROOT))) {
            label.remove();
            return;
        }
        // Etykieta stoi pod nagłówkiem jako podpis, zwykłymi literami.
        label.tagName("p").attr("class", "caption").removeAttr("style").text(labels.sentence(text));
        Element heading = label.nextElementSibling();
        if (heading != null && heading.is("h1, h2")) heading.after(label);
    }

    // ---------- Sekcje ----------

    /** Pierwszy ekran: nagłówek, pierwszy akapit, ceny i przyciski. Reszta wstępu idzie niżej. */
    private static String[] hero(Element top, boolean priceBox) {
        top.removeAttr("style");
        Element first = new Element("div"), rest = new Element("div");
        Element heading = top.selectFirst("h1"), lead = top.selectFirst("> p:not(.proof, .caption, .small)");
        Element facts = top.selectFirst(".facts"), go = top.selectFirst(".go"), proof = top.selectFirst(".proof"), caption = top.selectFirst(".caption");
        // Strona usługi bez kwot w kafelkach, np. mycie auta, też ma swoje przyciski na pierwszym ekranie. Osiedla mają tam okno wyceny.
        boolean priced = facts != null && (facts.text().contains("zł") || !priceBox && go != null);
        if (caption != null && heading != null) {
            // Podpis nie powtarza tego, co już jest w nagłówku.
            String said = heading.text().toLowerCase(Locale.ROOT);
            String left = java.util.Arrays.stream(caption.text().split(", ")).filter(part -> !said.contains(part.toLowerCase(Locale.ROOT)))
                .collect(java.util.stream.Collectors.joining(", "));
            if (left.isEmpty()) caption = null;
            else caption.text(left.substring(0, 1).toUpperCase(Locale.ROOT) + left.substring(1));
        }
        if (lead != null) lead.addClass("lead");
        for (Element part : new Element[] {heading, caption, priced ? lead : null, priced ? facts : null, priced ? go : null}) if (part != null) first.appendChild(part);
        top.select("> .caption").remove();
        styles(top);
        String leadBelow = !priced && lead != null ? lead.outerHtml() : null;
        if (leadBelow != null) lead.remove();
        if (proof != null) proof.remove();
        for (Node node : new ArrayList<>(top.childNodes())) rest.appendChild(node);
        top.remove();
        // Krótkie zdania zostają pod przyciskami. Dłuższy akapit idzie do osobnej sekcji niżej.
        int room = 200;
        while (priced && !rest.children().isEmpty() && rest.child(0).is("p") && (room -= rest.child(0).text().length()) > 0) {
            first.appendChild(rest.child(0).attr("class", "small"));
        }
        if (proof != null) first.appendChild(proof);
        styles(first);
        styles(rest);
        return new String[] {first.html(), leadBelow, rest.text().isBlank() ? null : rest.html()};
    }

    private static List<Element> bands(Element page, String quote) {
        List<Element> bands = new ArrayList<>();
        for (Element section : new ArrayList<>(page.children())) {
            boolean deep = dark(section);
            Element previous = bands.isEmpty() ? null : bands.get(bands.size() - 1);
            // Biała ramka w środku sekcji nic nie wnosi, jej zawartość należy do sekcji.
            for (Element frame : section.select("div:not([class]):not([id])"))
                if (background(frame).equals("#ffffff") && style(frame, "border-left").isEmpty()) frame.unwrap();
            if (!deep && previous != null && !previous.hasClass("band--deep") && section.selectFirst("h1, h2") == null) {
                Element part = section.hasAttr("id") ? previous.appendElement("div").attr("id", section.id()) : previous;
                for (Node node : new ArrayList<>(section.childNodes())) part.appendChild(node);
                previous.removeClass("band--split");
                continue;
            }
            if (!section.is("section")) section = section.wrap("<section></section>").parent();
            section.attr("class", deep ? "band band--deep onDark" : "band").removeAttr("style");
            if (deep) callToAction(section, quote);
            if (section.children().stream().allMatch(part -> part.is("h2, p")) && section.select("> h2").size() == 1) section.addClass("band--split");
            bands.add(section);
        }
        // Nagłówek po lewej, akapity po prawej. Dopiero teraz wiadomo, które sekcje to sam tekst.
        for (Element band : bands) {
            if (!band.hasClass("band--split") || band.hasClass("band--deep")) {
                band.removeClass("band--split");
                continue;
            }
            Element head = new Element("div"), text = new Element("div");
            for (Element part : new ArrayList<>(band.children())) (part.is("h2, .caption") ? head : text).appendChild(part);
            band.empty().appendChild(head).appendChild(text);
        }
        return bands;
    }

    /** Wezwanie zawsze ma wycenę i telefon, każde raz. */
    private static void callToAction(Element section, String quote) {
        Element big = section.selectFirst(".callLine");
        if (big != null) section.select("a.btn[href^=tel:]").remove();
        Element row = section.selectFirst(".go");
        if (row == null) {
            row = new Element("div").attr("class", "go");
            for (Element button : section.select("a.btn")) {
                Element line = button.parent();
                row.appendChild(button);
                if (line != section && line.childrenSize() == 0 && line.text().isBlank()) line.remove();
            }
            section.appendChild(row);
        }
        if (section.selectFirst("a[data-wycena]") == null) row.prepend("<a class=\"btn\" href=\"" + quote + "\" data-wycena>Poproś o wycenę</a>");
        if (big != null) row.after(big);
    }

    /** Dwa linki obok siebie albo tytuł i opis bez odstępu byłyby jednym słowem dla czytnika ekranu i wyszukiwarki. */
    private static void gaps(Element root) {
        for (Element element : root.select("a + a, strong + span, strong + strong"))
            if (element.previousSibling() == element.previousElementSibling()) element.before(new TextNode(" "));
    }

    /** Style wpisane w tekst znikają. Nierozpoznana ramka z własnym tłem zostaje taka, jak ją zapisano, razem z zawartością. */
    private static void styles(Element root) {
        Set<Element> kept = new HashSet<>();
        for (Element element : root.select("[style]")) {
            if (element.parents().stream().anyMatch(kept::contains)) continue;
            String color = background(element);
            if (!color.isEmpty() && !color.equals("#ffffff") && !color.equals("transparent")) {
                kept.add(element);
                continue;
            }
            String left = java.util.Arrays.stream(element.attr("style").split(";")).map(String::strip)
                .filter(rule -> !rule.isEmpty() && !rule.contains("!important") && !rule.startsWith("line-height")).collect(java.util.stream.Collectors.joining("; "));
            if (left.isEmpty()) element.removeAttr("style");
            else element.attr("style", left);
        }
    }

    // ---------- Wersaliki na zwykłe litery ----------

    /** „REALIZACJA NCLEAN • KRZYKI” → „Realizacja NCLEAN, Krzyki”. Wielkość liter bierzemy z tekstu tej samej strony. */
    static final class Labels {
        private final Set<String> forms = new HashSet<>();

        Labels(Element page) {
            Element text = page.clone();
            text.select(".nclean-badge").remove();
            // Pierwsze słowo zdania ma wielką literę z innego powodu, więc go nie liczymy.
            for (Element block : (Collection<Element>) text.select("p, li, span, strong, h1, h2, h3")) {
                Matcher words = WORD.matcher(block.text().replaceAll("(?:^|[.!?:–—]\\s+|\\s-\\s)\\p{L}+", " "));
                while (words.find()) forms.add(words.group());
            }
        }

        String sentence(String label) {
            StringBuilder all = new StringBuilder();
            for (String part : LABEL_SPLIT.split(label.strip())) {
                if (part.isBlank()) continue;
                if (!all.isEmpty()) all.append(", ");
                all.append(WORD.matcher(part).replaceAll(word -> Matcher.quoteReplacement(form(word.group()))));
            }
            return all.isEmpty() ? "" : all.substring(0, 1).toUpperCase(Locale.ROOT) + all.substring(1);
        }

        private String form(String word) {
            if (!word.equals(word.toUpperCase(Locale.ROOT))) return word;
            String lower = word.toLowerCase(Locale.ROOT), title = lower.substring(0, 1).toUpperCase(Locale.ROOT) + lower.substring(1);
            if (word.equals("NCLEAN") || word.equals("FAQ") || word.equals("TIR")) return word;
            if (forms.contains(lower)) return lower;
            if (forms.contains(title) || lower.startsWith("wrocław")) return title;
            // „BISKUPINA”, gdy w tekście jest „Biskupin” albo „Biskupinie”: ta sama nazwa w innym przypadku.
            String stem = lower.substring(0, Math.max(Math.min(5, lower.length()), lower.length() - 3));
            return lower.length() > 4 && forms.stream().anyMatch(known -> known.toLowerCase(Locale.ROOT).startsWith(stem))
                && forms.stream().noneMatch(known -> known.startsWith(stem)) ? title : lower;
        }
    }
}
