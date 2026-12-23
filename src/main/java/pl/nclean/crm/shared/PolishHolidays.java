package pl.nclean.crm.shared;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/** Dni ustawowo wolne od pracy (Dz.U. 2025 poz. 296). The weekly plan does not apply on them. */
public final class PolishHolidays {
    private static final Map<MonthDay, String> FIXED = Map.ofEntries(
        Map.entry(MonthDay.of(1, 1), "Nowy Rok"),
        Map.entry(MonthDay.of(1, 6), "Trzech Króli"),
        Map.entry(MonthDay.of(5, 1), "Święto Pracy"),
        Map.entry(MonthDay.of(5, 3), "Święto Konstytucji"),
        Map.entry(MonthDay.of(8, 15), "Wniebowzięcie NMP"),
        Map.entry(MonthDay.of(11, 1), "Wszystkich Świętych"),
        Map.entry(MonthDay.of(11, 11), "Święto Niepodległości"),
        Map.entry(MonthDay.of(12, 24), "Wigilia"),
        Map.entry(MonthDay.of(12, 25), "Boże Narodzenie"),
        Map.entry(MonthDay.of(12, 26), "Drugi dzień świąt"));
    /** Days after Easter Sunday. */
    private static final Map<Long, String> MOVABLE = Map.of(
        0L, "Wielkanoc", 1L, "Poniedziałek Wielkanocny", 49L, "Zielone Świątki", 60L, "Boże Ciało");

    private PolishHolidays() {}

    /** Name of the holiday, null on every other day. */
    public static String name(LocalDate day) {
        var name = FIXED.getOrDefault(MonthDay.from(day), MOVABLE.get(ChronoUnit.DAYS.between(easter(day.getYear()), day)));
        return "Wigilia".equals(name) && day.getYear() < 2025 ? null : name;
    }

    /** Gregorian computus (Meeus, Jones, Butcher). */
    static LocalDate easter(int year) {
        int a = year % 19, b = year / 100, c = year % 100;
        int h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30;
        int l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7;
        int n = h + l - 7 * ((a + 11 * h + 22 * l) / 451) + 114;
        return LocalDate.of(year, n / 31, n % 31 + 1);
    }
}
