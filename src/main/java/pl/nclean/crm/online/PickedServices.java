package pl.nclean.crm.online;

import static java.util.Map.entry;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

/**
 * The list a client ticked on nclean.pl/cennik. The website writes it into the message as "• name × quantity" (wycena.js).
 * Only the pairs below are filled in. Anything else is left for the owner, because a wrong guess would give a wrong price.
 */
record PickedServices(Map<String, BigDecimal> amounts, List<String> unmatched) {
    private static final Pattern LINE =
            Pattern.compile("^• (.{2,120}?) × ([0-9]{1,3}(?:,[0-9]{1,2})?)( m²)?$", Pattern.MULTILINE);

    /**
     * One website item is this many units of the CRM service.
     * @param otherwise a more general service, used when the owner does not offer the exact one
     */
    record Match(String service, int units, String otherwise) {
        Match(String service, int units) {
            this(service, units, service);
        }

        String in(Set<String> available) {
            return available.contains(service) ? service : otherwise;
        }
    }

    static final Map<String, Match> SERVICES = Map.ofEntries(
            entry("Pranie kanapy lub sofy 2/3 osobowej", new Match("Kanapa / sofa", 1)),
            entry("Narożnik 3-osobowy", new Match("Narożnik", 1)),
            entry(
                    "Narożnik mały",
                    new Match("Narożnik", 1)), // The earlier name of the same item, still in older messages.
            entry("Narożnik duży", new Match("Narożnik duży", 1, "Narożnik")),
            entry("Narożnik w kształcie U", new Match("Narożnik w kształcie U", 1, "Narożnik")),
            entry("Fotel", new Match("Fotel", 1)),
            entry("Krzesło tapicerowane", new Match("Krzesło tapicerowane", 1)),
            entry("Poduszka tapicerowana", new Match("Poduszka tapicerowana", 1)),
            entry("Materac jednostronnie / dwustronnie", new Match("Materac jednostronnie", 1)),
            entry("Gondola / wózek / fotelik samochodowy", new Match("Gondola / wózek / fotelik", 1)),
            entry("Pranie fotela samochodowego", new Match("Fotel samochodowy", 1)),
            entry("Pranie dwóch przednich foteli", new Match("Fotel samochodowy", 2)),
            entry("Pranie tylnej kanapy", new Match("Tylna kanapa auta", 1)),
            entry("Komplet tapicerki materiałowej", new Match("Komplet siedzeń", 1)),
            entry("Pranie dywaników samochodowych", new Match("Dywanik samochodowy", 1)),
            entry("Czyszczenie wykładziny podłogowej", new Match("Wykładzina podłogowa auta", 1)),
            entry("Czyszczenie bagażnika", new Match("Bagażnik", 1)),
            entry("Kompleksowe czyszczenie wnętrza auta", new Match("Całe wnętrze samochodu", 1)),
            entry("Pranie dywanu z krótkim włosiem", new Match("Pranie dywanu", 1)),
            entry("Pranie wykładziny", new Match("Pranie wykładziny", 1)),
            entry("Polerowanie reflektorów", new Match("Polerowanie pary reflektorów", 1)),
            entry("Mycie samochodu z zewnątrz", new Match("Mycie samochodu z zewnątrz", 1)),
            entry("Polerowanie lakieru, jeden etap", new Match("Polerowanie lakieru, jeden etap", 1)),
            entry("Korekta lakieru", new Match("Korekta lakieru", 1)));

    /** What the client has to know before picking an hour. The same words are on the service page. */
    private static final Map<String, String> CONDITIONS = Map.of(
            "Mycie samochodu z zewnątrz",
            "Auto myjemy, gdy na dworze jest powyżej 15°C. Musi stać w cieniu i być najwyżej średnio zabrudzone. Gdy będzie za chłodno, zaproponujemy inny termin.");

    static String condition(String service) {
        return CONDITIONS.get(service);
    }

    /** The price and the time depend on the paint, so the owner quotes first and the client does not pick an hour alone. */
    private static final Set<String> QUOTED_FIRST = Set.of("Polerowanie lakieru, jeden etap", "Korekta lakieru");

    static boolean quotedFirst(String service) {
        return QUOTED_FIRST.contains(service);
    }
    /** Their website names, so the calendar can tell the client why they are missing. */
    static List<String> quotedNames() {
        return SERVICES.entrySet().stream()
                .filter(e -> quotedFirst(e.getValue().service()))
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
    }

    /** Website names of one CRM service with their units, so the calendar on nclean.pl can start from the client's list. */
    static Map<String, Integer> siteNames(String service, Set<String> available) {
        var names = new TreeMap<String, Integer>();
        SERVICES.forEach((name, match) -> {
            if (match.in(available).equals(service)) names.put(name, match.units());
        });
        return names;
    }

    /** @param available names of the services the owner still offers */
    static PickedServices read(String message, Set<String> available) {
        var amounts = new LinkedHashMap<String, BigDecimal>();
        var unmatched = new ArrayList<String>();
        var lines = LINE.matcher(message == null ? "" : message);
        while (lines.find()) {
            var quantity = new BigDecimal(lines.group(2).replace(',', '.'));
            if (quantity.signum() == 0) continue;
            var match = SERVICES.get(lines.group(1).strip());
            String service = match == null ? null : match.in(available);
            if (service != null && available.contains(service))
                amounts.merge(service, quantity.multiply(BigDecimal.valueOf(match.units())), BigDecimal::add);
            else unmatched.add(lines.group().substring(2));
        }
        return new PickedServices(amounts, unmatched);
    }
}
