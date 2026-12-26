package com.example.Ncleanblogapp.services;

import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.nodes.Element;

/** „REALIZACJA NCLEAN • KRZYKI” → „Realizacja NCLEAN, Krzyki”. Wielkość liter bierzemy z tekstu tej samej strony. */
final class Labels {
    private static final Pattern LABEL_SPLIT = Pattern.compile("\\s*[•·|]\\s*");
    /** Bez oznaczeń z cyfrą, np. „Q5” i „CX-5”: tam wielkie litery są częścią nazwy. */
    private static final Pattern WORD = Pattern.compile("\\p{L}++(?:-\\p{L}++)*+(?!-?\\d)");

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
