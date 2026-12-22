package pl.nclean.crm.dashboard;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Predicate;

/** One thing that keeps a result from being complete and the screen that fixes it. An estimate is not a gap. */
public record ResultGap(String text, String action, String href) {
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("pl-PL"));

    static List<ResultGap> actual(List<Map<String,Object>> orders, Set<Long> chemistry, SortedSet<YearMonth> months, YearMonth current) {
        var gaps = new ArrayList<ResultGap>();
        visits(gaps, orders, "Zlecenia bez potwierdzonej kwoty", "Potwierdź",
                order -> "DONE".equals(order.get("status")) && order.get("final_total") == null);
        visits(gaps, orders, "Zlecenia bez pełnych danych chemii", "Uzupełnij", order -> chemistry.contains(id(order)));
        months(gaps, months, current);
        return List.copyOf(gaps);
    }

    static List<ResultGap> plan(int chemistry, int fuelDays, SortedSet<YearMonth> months, YearMonth current) {
        var gaps = new ArrayList<ResultGap>();
        if (chemistry > 0) gaps.add(new ResultGap("Zlecenia bez prognozy chemii · " + chemistry, null, null));
        if (fuelDays > 0) gaps.add(new ResultGap("Dni bez prognozy paliwa · " + fuelDays, null, null));
        months(gaps, months, current);
        return List.copyOf(gaps);
    }

    private static void visits(List<ResultGap> gaps, List<Map<String,Object>> orders, String text, String action, Predicate<Map<String,Object>> missing) {
        var found = orders.stream().filter(missing).toList();
        if (found.isEmpty()) return;
        var first = found.get(0);
        gaps.add(new ResultGap(text + " · " + found.size(), action,
                "/day-closeout?date=" + first.get("day") + "&order=" + id(first) + "#current-review"));
    }

    /** A closed month cannot be confirmed any more, so it is only named. */
    private static void months(List<ResultGap> gaps, SortedSet<YearMonth> months, YearMonth current) {
        var closed = months.headSet(current);
        if (closed.size() == 1) gaps.add(new ResultGap("Koszty stałe niepotwierdzone w zamkniętym miesiącu · " + label(closed.first()), null, null));
        else if (!closed.isEmpty()) gaps.add(new ResultGap("Miesiące zamknięte bez potwierdzenia kosztów stałych · " + closed.size(), null, null));
        for (var month : months.tailSet(current))
            gaps.add(new ResultGap("Koszty stałe do potwierdzenia · " + label(month), "Potwierdź", "/settings/costs?month=" + month));
    }

    static String label(YearMonth month) {
        return month.format(MONTH);
    }

    private static long id(Map<String,Object> order) {
        return ((Number) order.get("id")).longValue();
    }
}
