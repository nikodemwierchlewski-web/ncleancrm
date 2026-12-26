package com.example.Ncleanblogapp.services;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;

/** Style wpisane w znaczniki przez edytor: odczyt, rozpoznanie i sprzątanie. */
final class InlineStyle {
    private InlineStyle() { }

    static String style(Element element, String property) {
        Matcher found = Pattern.compile("(?:^|;)\\s*" + property + "\\s*:\\s*([^;!]+)").matcher(element.attr("style").toLowerCase(Locale.ROOT));
        return found.find() ? found.group(1).strip() : "";
    }

    static String background(Element element) {
        return style(element, "background(?:-color)?").replace(" ", "");
    }

    static boolean dark(Element element) {
        String color = background(element);
        return !element.hasClass("nclean-badge") && element.selectFirst("h2, h3") != null && (color.equals("#111") || color.equals("#1a7f3c"));
    }

    /** Fragment dostaje klasę z arkusza zamiast swoich klas i stylów. */
    static Element dress(Element element, String name) {
        return element.attr("class", name).removeAttr("style");
    }

    /** Dwa linki obok siebie albo tytuł i opis bez odstępu byłyby jednym słowem dla czytnika ekranu i wyszukiwarki. */
    static void gaps(Element root) {
        for (Element element : root.select("a + a, strong + span, strong + strong"))
            if (element.previousSibling() == element.previousElementSibling()) element.before(new TextNode(" "));
    }

    /** Style wpisane w tekst znikają. Nierozpoznana ramka z własnym tłem zostaje taka, jak ją zapisano, razem z zawartością. */
    static void tidy(Element root) {
        Set<Element> kept = new HashSet<>();
        for (Element element : root.select("[style]")) {
            if (element.parents().stream().anyMatch(kept::contains)) continue;
            String color = background(element);
            if (!color.isEmpty() && !color.equals("#ffffff") && !color.equals("transparent")) {
                kept.add(element);
                continue;
            }
            String left = Arrays.stream(element.attr("style").split(";")).map(String::strip)
                .filter(rule -> !rule.isEmpty() && !rule.contains("!important") && !rule.startsWith("line-height"))
                .collect(Collectors.joining("; "));
            if (left.isEmpty()) element.removeAttr("style");
            else element.attr("style", left);
        }
    }
}
