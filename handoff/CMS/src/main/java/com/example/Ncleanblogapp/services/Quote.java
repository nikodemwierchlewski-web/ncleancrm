package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.example.Ncleanblogapp.services.ServicePages.PriceItem;
import com.example.Ncleanblogapp.services.ServicePages.PriceSection;
import com.example.Ncleanblogapp.services.ServicePages.ServicePage;

/** Najkrótsza droga do wyceny: kafelki z pierwszego ekranu i pozycje cennika, które klient widzi po dotknięciu. */
public final class Quote {
    /** amount to cena ze strony usługi albo null, gdy jej tam nie ma. */
    public record Tile(String key, String name, String amount) { }
    public record Row(ServicePage service, PriceItem item) { }
    /**
     * Okno wyceny. picked: pasuje jedna pozycja, więc jest od razu dodana.
     * describe: w cenniku nic nie pasuje i klient pisze, czego potrzebuje.
     */
    public record Window(List<Row> first, boolean picked, List<PriceSection> rest, boolean describe) { }

    /** price wybiera cenę na kafelek, first wybiera pozycje pokazane od razu w oknie. */
    private record Thing(String name, ServicePage service, Pattern price, Pattern first) { }

    private static final Map<String, Thing> TILES = new LinkedHashMap<>();
    private static final Map<String, Thing> OTHERS = new LinkedHashMap<>();
    static {
        add(TILES, "kanapa", "Kanapa", ServicePages.FURNITURE, "kanap|sof", "kanap|sof");
        add(TILES, "auta", "Tapicerka auta", ServicePages.CARS, "komplet tapicerki", "komplet tapicerki|kompleksowe|^pranie fotela");
        add(TILES, "naroznik", "Narożnik", ServicePages.FURNITURE, "narożnik", "narożnik");
        add(TILES, "materac", "Materac", ServicePages.FURNITURE, "materac", "materac");
        add(TILES, "dywany", "Dywan", ServicePages.CARPETS, "dywan", "");
        add(TILES, "reflektory", "Reflektory", ServicePages.HEADLIGHTS, "", "");
        add(OTHERS, "fotele", null, ServicePages.FURNITURE, "", "^fotel|krzes");
        // Strona kanap i narożników: klient sam wybiera, co ma, więc nic nie jest zaznaczone z góry.
        add(OTHERS, "kanapy", null, ServicePages.FURNITURE, "", "kanap|sof|narożnik");
        add(OTHERS, "mycie", null, ServicePages.WASH, "", "^mycie samochodu");
        add(OTHERS, "lakier", null, ServicePages.PAINT, "", "lakieru");
        add(OTHERS, "meble", null, ServicePages.FURNITURE, "", "kanap|sof|narożnik|^fotel|materac");
    }
    private static final Pattern POPULAR = pattern("kanap|sof|narożnik (?:3|duży)|^fotel$|materac|komplet tapicerki|^polerowanie reflektorów");

    private Quote() { }

    private static void add(Map<String, Thing> map, String key, String name, ServicePage service, String price, String first) {
        map.put(key, new Thing(name, service, pattern(price), pattern(first)));
    }

    private static Pattern pattern(String names) {
        return Pattern.compile(names, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /** Kafelki „Co mamy wyczyścić?”. Bez stron usług w bazie zostają same nazwy. */
    public static List<Tile> tiles(List<PriceSection> sections) {
        List<Tile> tiles = new ArrayList<>();
        TILES.forEach((key, thing) -> tiles.add(new Tile(key, thing.name(), rows(sections, thing.service(), thing.price()).stream()
            .map(Row::item).filter(item -> item.from() != null).min(Comparator.comparing(PriceItem::from))
            .map(item -> item.amount().startsWith("Od ") ? "od " + item.amount().substring(3) : item.amount()).orElse(null))));
        return tiles;
    }

    /** Trzy ceny do opisu w Google, np. „kanapa od 120 zł, tapicerka auta od 200 zł, narożnik od 250 zł”. */
    public static String examples(List<PriceSection> sections) {
        return tiles(sections).stream().filter(tile -> tile.amount() != null).limit(3)
            .map(tile -> tile.name().toLowerCase(java.util.Locale.ROOT) + " " + tile.amount()).collect(java.util.stream.Collectors.joining(", "));
    }

    /** known: usługa jest na liście formularza, nawet jeśli nie ma jej w cenniku, np. ozonowanie. */
    public static Window window(String key, List<PriceSection> sections, boolean known) {
        Thing thing = key == null ? null : TILES.getOrDefault(key, OTHERS.get(key));
        List<Row> first = thing != null ? rows(sections, thing.service(), thing.first())
            : known ? List.of() : rows(sections, null, POPULAR);
        List<PriceSection> rest = new ArrayList<>();
        for (var section : sections) {
            var items = section.items().stream().filter(PriceItem::canPick)
                .filter(item -> first.stream().noneMatch(row -> row.item() == item)).toList();
            if (!items.isEmpty()) rest.add(new PriceSection(section.service(), items));
        }
        // Usługa, o którą chodzi, na początku pozostałych.
        if (thing != null) rest.sort(Comparator.comparing(section -> section.service() != thing.service()));
        return new Window(first, thing != null && first.size() == 1, rest, first.isEmpty());
    }

    private static List<Row> rows(List<PriceSection> sections, ServicePage service, Pattern names) {
        return sections.stream().filter(section -> service == null || section.service() == service)
            .flatMap(section -> section.items().stream().filter(PriceItem::canPick)
                .filter(item -> names.matcher(item.name()).find()).map(item -> new Row(section.service(), item))).toList();
    }
}
