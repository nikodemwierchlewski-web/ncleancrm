package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import static com.example.Ncleanblogapp.services.InlineStyle.*;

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
        Intro intro = intro(top, priceBox);
        List<Element> bands = bands(page, quote);
        tidy(page);
        gaps(page);
        StringBuilder before = new StringBuilder(), after = new StringBuilder();
        boolean passed = false, mist = intro.rest() != null, mistPrices = mist;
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
        return new Look(intro.hero(), intro.lead(), intro.rest(), before.toString(), after.toString(), mistPrices, mistGallery);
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
            if (dark(section)) callToAction(dress(section, "callout onDark"), quote);
            else if (!section.select("h2, h3, p, .cards, .points, .linkCards, .qa, .shot").isEmpty()) section.removeAttr("class").removeAttr("style");
        }
        // Ramka z edytora wokół wszystkich sekcji nic nie wnosi.
        for (Element frame : body.select("> div:has(> section)")) if (background(frame).isEmpty()) frame.unwrap();
        for (Element table : body.select("table")) table.wrap("<div class=\"tableBox\" tabindex=\"0\"></div>");
        tidy(body);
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
        for (Element box : page.select("div[style]")) if (isLabel(box)) box.addClass("nclean-badge");
        Labels labels = new Labels(page);
        litter(page);
        PageCards.prices(page, quote);
        shots(page, labels);
        PageCards.grids(page);
        PageCards.links(page);
        PageCards.buttons(page);
        for (Element label : page.select("div.nclean-badge")) label(label, labels);
        for (Element box : page.select("div:not(.note)")) if (background(box).equals("#e6f7ed")) dress(box, "note");
        for (Element list : page.select("div:has(> details)")) questions(dress(list, "qa"));
        for (Element small : page.select("p.nclean-small-text")) small.attr("class", "small");
        for (Element line : page.select("p")) {
            if (isPhone(line)) {
                line.attr("class", "callLine");
                dress(line.child(0), "callBig").prepend("<i class=\"i i-phone\"></i>");
            } else if (isDistricts(line)) {
                line.attr("class", "chips");
                line.children().removeAttr("style");
                line.textNodes().forEach(Node::remove);
            }
        }
        for (Element box : page.select("div")) if (dark(box)) callToAction(dress(box, "callout onDark"), quote);
        for (Element link : page.select("a"))
            link.forEachNode(node -> { if (node instanceof TextNode text) text.text(text.text().replaceFirst("\\s*→\\s*$", "")); });
    }

    /** Etykieta bez klasy z edytora: krótki tekst na kolorowym tle. */
    private static boolean isLabel(Element box) {
        return box.childrenSize() == 0 && !box.text().isBlank() && !background(box).isEmpty() && box.closest(".nclean-price-grid") == null
            && (style(box, "display").equals("inline-block") || style(box, "position").equals("absolute"));
    }

    /** Sam numer telefonu w akapicie. */
    private static boolean isPhone(Element line) {
        return line.childrenSize() == 1 && line.child(0).attr("href").startsWith("tel:") && line.ownText().isBlank();
    }

    /** Nazwy osiedli jedna za drugą, rozdzielone kropkami albo same w karcie. */
    private static boolean isDistricts(Element line) {
        return line.childrenSize() > 0 && line.ownText().replaceAll("[•\\s\\u00a0]", "").isEmpty()
            && (line.ownText().contains("•") || line.parent().hasClass("card"))
            && line.children().stream().allMatch(child -> child.is("a[href^=/wroclaw/]"));
    }

    /** Znaczki „✓” rysuje arkusz stylów, a puste akapity z edytora robiły odstępy. */
    private static void litter(Element page) {
        for (Element mark : page.select("div, span")) if (mark.childrenSize() == 0 && mark.text().equals("✓")) mark.remove();
        for (Element box : page.select("div")) for (TextNode text : box.textNodes()) if (text.text().strip().equals("✓")) text.remove();
        for (Element line : page.select("p, h1, h2, h3"))
            if (line.childrenSize() == 0 && line.text().replace('\u00a0', ' ').isBlank()) line.remove();
    }

    /** Pytanie jest nagłówkiem, więc widać je w spisie strony, choć odpowiedź jest zwinięta. */
    private static void questions(Element list) {
        for (Element question : list.select("> details > summary"))
            if (question.selectFirst("h2, h3, h4") == null) question.html("<h3>" + question.html() + "</h3>");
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

    // ---------- Etykiety ----------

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

    /** hero: pierwszy ekran, lead: akapit pod kafelkami, rest: dalszy ciąg wstępu. */
    private record Intro(String hero, String lead, String rest) { }

    /** Pierwszy ekran: nagłówek, pierwszy akapit, ceny i przyciski. Reszta wstępu idzie niżej. */
    private static Intro intro(Element top, boolean priceBox) {
        top.removeAttr("style");
        Element heading = top.selectFirst("h1"), lead = top.selectFirst("> p:not(.proof, .caption, .small)");
        Element facts = top.selectFirst(".facts"), go = top.selectFirst(".go"), proof = top.selectFirst(".proof");
        Element caption = caption(top.selectFirst(".caption"), heading);
        // Strona usługi bez kwot w kafelkach, np. mycie auta, też ma swoje przyciski na pierwszym ekranie. Osiedla mają tam okno wyceny.
        boolean priced = facts != null && (facts.text().contains("zł") || !priceBox && go != null);
        if (lead != null) lead.addClass("lead");
        Element first = new Element("div"), rest = new Element("div");
        move(first, heading, caption);
        if (priced) move(first, lead, facts, go);
        top.select("> .caption").remove();
        tidy(top);
        String leadBelow = null;
        if (!priced && lead != null) {
            leadBelow = lead.outerHtml();
            lead.remove();
        }
        if (proof != null) proof.remove();
        for (Node node : new ArrayList<>(top.childNodes())) rest.appendChild(node);
        top.remove();
        if (priced) shortLines(rest, first);
        move(first, proof);
        tidy(first);
        tidy(rest);
        return new Intro(first.html(), leadBelow, rest.text().isBlank() ? null : rest.html());
    }

    private static void move(Element target, Element... parts) {
        for (Element part : parts) if (part != null) target.appendChild(part);
    }

    /** Podpis nie powtarza tego, co już jest w nagłówku. Gdy nic nie wnosi, nie ma go wcale. */
    private static Element caption(Element caption, Element heading) {
        if (caption == null || heading == null) return caption;
        String said = heading.text().toLowerCase(Locale.ROOT);
        String left = Arrays.stream(caption.text().split(", ")).filter(part -> !said.contains(part.toLowerCase(Locale.ROOT)))
            .collect(Collectors.joining(", "));
        return left.isEmpty() ? null : caption.text(left.substring(0, 1).toUpperCase(Locale.ROOT) + left.substring(1));
    }

    /** Krótkie zdania zostają pod przyciskami. Dłuższy akapit idzie do osobnej sekcji niżej. */
    private static void shortLines(Element rest, Element first) {
        int room = 200;
        while (!rest.children().isEmpty() && rest.child(0).is("p")) {
            room -= rest.child(0).text().length();
            if (room <= 0) return;
            first.appendChild(rest.child(0).attr("class", "small"));
        }
    }

    private static List<Element> bands(Element page, String quote) {
        List<Element> bands = new ArrayList<>();
        for (Element section : new ArrayList<>(page.children())) {
            boolean deep = dark(section);
            Element previous = bands.isEmpty() ? null : bands.get(bands.size() - 1);
            // Biała ramka w środku sekcji nic nie wnosi, jej zawartość należy do sekcji.
            for (Element frame : section.select("div:not([class]):not([id])"))
                if (background(frame).equals("#ffffff") && style(frame, "border-left").isEmpty()) frame.unwrap();
            boolean continues = !deep && previous != null && !previous.hasClass("band--deep") && section.selectFirst("h1, h2") == null;
            if (continues) join(previous, section);
            else bands.add(band(section, deep, quote));
        }
        // Dopiero teraz wiadomo, które sekcje to sam tekst.
        for (Element band : bands) if (band.hasClass("band--split")) columns(band);
        return bands;
    }

    /** Sekcja bez nagłówka to dalszy ciąg poprzedniej. */
    private static void join(Element previous, Element section) {
        Element part = section.hasAttr("id") ? previous.appendElement("div").attr("id", section.id()) : previous;
        for (Node node : new ArrayList<>(section.childNodes())) part.appendChild(node);
        previous.removeClass("band--split");
    }

    private static Element band(Element section, boolean deep, String quote) {
        Element band = section.is("section") ? section : section.wrap("<section></section>").parent();
        dress(band, deep ? "band band--deep onDark" : "band");
        if (deep) callToAction(band, quote);
        else if (band.children().stream().allMatch(part -> part.is("h2, p")) && band.select("> h2").size() == 1) band.addClass("band--split");
        return band;
    }

    /** Nagłówek po lewej, akapity po prawej. */
    private static void columns(Element band) {
        Element head = new Element("div"), text = new Element("div");
        for (Element part : new ArrayList<>(band.children())) (part.is("h2, .caption") ? head : text).appendChild(part);
        band.empty().appendChild(head).appendChild(text);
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
}
