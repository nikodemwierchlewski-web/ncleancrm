package com.example.Ncleanblogapp.services;

import java.util.List;

import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

import static com.example.Ncleanblogapp.services.InlineStyle.*;

/** Siatki z edytora: cennik, zdjęcia, karty, zalety, kafelki z ceną i listy linków. */
final class PageCards {
    private static final String GRIDS =
        "div[class^=nclean-grid], .nclean-service-grid, .nclean-facts, div[style*=grid]:not(:has(> details))";

    /** Rodzaj pola siatki: klasa całej siatki i klasa jednego pola. */
    private enum Cell {
        SHOT("shots", "shot"), LINK("linkCards", "linkCard"), CARD("cards", "card"), FACT("facts", "fact"), POINT("points", "point");

        final String grid, one;

        Cell(String grid, String one) {
            this.grid = grid;
            this.one = one;
        }
    }

    private PageCards() { }

    static void prices(Element page, String quote) {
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
                if (item.canPick()) row.appendElement("a").attr("class", "priceAdd").attr("href", quote)
                    .attr("data-wycena", "").attr("data-pozycja", item.name()).attr("aria-label", "Dodaj do wyceny: " + item.name())
                    .append("<i class=\"i i-plus\"></i>Dodaj");
                card.replaceWith(row);
            }
            dress(grid, "priceRows");
        }
    }

    static void grids(Element page) {
        for (Element grid : page.select(GRIDS)) {
            Cell last = null;
            boolean cards = grid.children().stream().anyMatch(cell -> cell.is("div") && framed(cell));
            for (Element cell : grid.children()) {
                Cell kind = kind(cell, cards, grid.hasClass("nclean-facts"));
                if (kind == null) continue;
                last = kind;
                cell(cell, kind);
            }
            if (last != null) dress(grid, last.grid);
        }
        for (Element fact : page.select(".fact")) if (fact.text().contains("zł")) quoteFrom(fact, page);
    }

    private static boolean framed(Element cell) {
        return !style(cell, "border-left").isEmpty();
    }

    private static Cell kind(Element cell, boolean cards, boolean facts) {
        if (cell.is("figure")) return Cell.SHOT;
        if (cell.is("a") && framed(cell)) return Cell.LINK;
        if (cards) return Cell.CARD;
        if (background(cell).isEmpty()) return null;
        return facts ? Cell.FACT : Cell.POINT;
    }

    private static void cell(Element cell, Cell kind) {
        dress(cell, kind.one);
        // Tytuł i opis stoją jeden pod drugim, ale w tekście strony nadal dzieli je odstęp.
        for (Element line : cell.select("> br")) line.replaceWith(new TextNode(" "));
        switch (kind) {
            case SHOT -> sizes(cell);
            case LINK -> title(cell);
            case CARD -> buttonsBelow(cell);
            case POINT -> step(cell);
            case FACT -> { }
        }
    }

    /** Dwa zdjęcia obok siebie, także na telefonie. Przy trzech pierwsze zajmuje tam całą szerokość. */
    private static void sizes(Element shot) {
        String sizes = shot.parent().childrenSize() != 3 ? "(min-width: 48rem) 34rem, 46vw"
            : "(min-width: 48rem) 24rem, " + (shot.elementSiblingIndex() == 0 ? "92vw" : "46vw");
        shot.select("img[sizes]").attr("sizes", sizes);
    }

    /** Kafelek z linkiem bez wyróżnionego tytułu: tytułem jest pierwszy tekst. */
    private static void title(Element link) {
        if (link.selectFirst("strong, h3") != null) return;
        link.textNodes().stream().filter(text -> !text.isBlank()).findFirst()
            .ifPresent(text -> text.replaceWith(new Element("strong").text(text.text().strip())));
    }

    /** Linki z karty w jednym rzędzie na dole. */
    private static void buttonsBelow(Element card) {
        List<Element> links = card.select("> a, > p > a[href*=#Kontakt]");
        if (links.isEmpty()) return;
        Element row = card.appendElement("div").attr("class", "go");
        for (Element link : links) row.appendChild(dress(link, link.attr("href").contains("#Kontakt") ? "btn" : "more"));
    }

    /** „1. Oględziny”: numer kroku rysuje arkusz stylów. */
    private static void step(Element point) {
        Element name = point.selectFirst("strong, h3");
        if (name == null || name.childrenSize() > 0 || !name.text().matches("\\d+\\. .*")) return;
        point.addClass("point--step");
        name.text(name.text().replaceFirst("^\\d+\\. ", ""));
    }

    /** Cena w pierwszym ekranie od razu otwiera wycenę tej rzeczy, a nie przewija do opisu. */
    private static void quoteFrom(Element fact, Element page) {
        String target = fact.attr("href");
        Element described = target.startsWith("#") ? page.getElementById(target.substring(1)) : null;
        Element quote = (described == null ? page : described).selectFirst("a[href*=usluga]");
        if (quote != null) fact.tagName("a").attr("href", quote.attr("href")).attr("data-wycena", "");
    }

    /** Same linki jeden pod drugim, na przykład „Zobacz także”: lista z miejscem na palec. */
    static void links(Element page) {
        for (Element section : page.select("section")) {
            List<Element> rows = section.children().stream().filter(part -> !part.is("h2, h3, .nclean-badge")).toList();
            List<Element> links = rows.stream().filter(part -> part.is("a[href^=/]")).toList();
            boolean onlyLinks = section.ownText().isBlank() && rows.stream().allMatch(part -> part.is("a[href^=/], br"));
            if (links.size() < 2 || !onlyLinks) continue;
            Element list = new Element("div").attr("class", "linkCards");
            for (Element link : links)
                list.appendElement("a").attr("class", "linkCard").attr("href", link.attr("href")).appendElement("strong").text(link.text());
            rows.forEach(Element::remove);
            section.appendChild(list);
        }
    }

    static void buttons(Element page) {
        for (Element button : page.select("a:not(.btn, .linkCard, .fact)")) {
            if (!button.hasClass("nclean-button") && (style(button, "display").isEmpty() || background(button).isEmpty())) continue;
            String target = button.attr("href");
            // Zielony przycisk zawsze oznacza wycenę, telefon jest obrysowany, a skok niżej na stronie to zwykły link.
            dress(button, target.contains("#Kontakt") ? "btn" : target.startsWith("#") ? "more" : "btn btn--line");
            if (target.startsWith("tel:")) button.prepend("<i class=\"i i-phone\"></i>");
            Element row = button.parent();
            if (row.is("div") && style(row, "display").equals("flex")) dress(row, "go");
        }
        for (Element quote : page.select("a[href*=#Kontakt]")) quote.attr("data-wycena", "");
    }
}
