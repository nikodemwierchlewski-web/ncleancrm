package pl.nclean.crm.work;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import pl.nclean.crm.shared.DecimalInput;

/** How the owner confirmed the chemicals of every service in the visit, sorted by the position of the service. */
record ChemistryAnswers(
        List<WorkService.Measurement> measured,
        List<Integer> unused,
        List<Integer> standard,
        List<Integer> remembered) {
    private static final BigDecimal MAX = new BigDecimal("99999999999.999");

    static ChemistryAnswers of(Map<String, String> p, List<Integer> positions) {
        var answers = new ChemistryAnswers(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (int position : positions) answers.read(p, position);
        return answers;
    }

    private void read(Map<String, String> p, int position) {
        boolean remember = p.containsKey("remember_" + position);
        switch (p.getOrDefault("chem_" + position, "KEEP")) {
            case "KEEP" -> remember = false;
            case "STANDARD" -> {
                standard.add(position);
                remember = false;
            }
            case "ZERO" -> unused.add(position);
            case "MEASURED" -> {
                var quantities = quantities(p, position);
                if (quantities.isEmpty())
                    throw new IllegalArgumentException("Podaj ilości albo wybierz Nie użyto chemii.");
                measured.add(new WorkService.Measurement(position, version(p, position), quantities));
            }
            default -> throw new IllegalArgumentException("Wybierz sposób potwierdzenia chemii.");
        }
        if (remember) remembered.add(position);
    }

    /** Quantities typed in for one service; blank fields mean a chemical that was not used. */
    static Map<Long, BigDecimal> quantities(Map<String, String> p, int position) {
        var values = new LinkedHashMap<Long, BigDecimal>();
        String prefix = "usage_" + position + "_";
        p.forEach((key, value) -> {
            if (key.startsWith(prefix) && !value.isBlank())
                values.put(Long.parseLong(key.substring(prefix.length())), DecimalInput.parse(value, 3, MAX, false));
        });
        return values;
    }

    static long version(Map<String, String> p, int position) {
        return Long.parseLong(p.get("actualVersion_" + position));
    }

    /** Services answered here, for which completing the visit must not fill in the standard on its own. */
    Set<Integer> answered() {
        return Stream.concat(unused.stream(), standard.stream()).collect(Collectors.toSet());
    }
}
