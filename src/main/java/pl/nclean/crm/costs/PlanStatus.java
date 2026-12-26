package pl.nclean.crm.costs;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** How urgent a service plan is. The lower the rank, the higher it stands on the list; up to 2 it asks for attention. */
record PlanStatus(String label, String severity, int rank) {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    /** A null number of days or a null remainder means that this side of the plan is not set or not known yet. */
    static PlanStatus of(
            Long days, LocalDate due, int warningDays, BigDecimal remaining, BigDecimal warningValue, String unit) {
        if (days != null && days < 0) return danger("Termin przekroczony o " + days(-days));
        if (remaining != null && remaining.signum() < 0)
            return danger("Próg przekroczony o " + reading(remaining.abs()) + " " + unit);
        if (days != null && days == 0) return warning("Termin dzisiaj", 1);
        if (remaining != null && remaining.signum() == 0) return warning("Osiągnięty próg", 1);
        if (remaining != null && remaining.compareTo(warningValue) <= 0) return warning(left(remaining, unit), 2);
        if (days != null && days <= warningDays) return warning("Termin za " + days(days), 2);
        if (remaining != null) return new PlanStatus(left(remaining, unit), "neutral", 3);
        if (days != null) return new PlanStatus("Termin: " + DAY.format(due), "neutral", 3);
        return new PlanStatus("Brak danych do oceny", "neutral", 4);
    }

    static PlanStatus finished() {
        return new PlanStatus("Plan zakończony", "neutral", 9);
    }

    PlanStatus estimated() {
        return new PlanStatus(label + " · szacunek", severity, rank);
    }

    private static PlanStatus danger(String label) {
        return new PlanStatus(label, "danger", 0);
    }

    private static PlanStatus warning(String label, int rank) {
        return new PlanStatus(label, "warn", rank);
    }

    private static String left(BigDecimal remaining, String unit) {
        return "Pozostało " + reading(remaining) + " " + unit;
    }

    private static String reading(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String days(long days) {
        return days == 1 ? "1 dzień" : days + " dni";
    }
}
