package pl.nclean.crm.work;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Contribution after chemicals only. Shared expenses are accounted for once in DashboardService. */
public record VisitResult(
        BigDecimal revenue,
        BigDecimal chemistry,
        BigDecimal remaining,
        BigDecimal hourly,
        boolean estimatedChemistry,
        boolean estimatedTime,
        boolean planned,
        int missing) {
    public static VisitResult calculate(
            Map<String, Object> order,
            List<Map<String, Object>> items,
            List<Map<String, Object>> forecast,
            List<Map<String, Object>> actual) {
        boolean plan = "PLANNED".equals(order.get("status"));
        if (!plan && !"DONE".equals(order.get("status"))) return null;
        var costs = items.stream()
                .map(item -> plan ? forecastCost(item) : usedCost(item, forecast, actual))
                .toList();
        int missing = items.isEmpty()
                ? 1
                : (int) costs.stream().filter(Objects::isNull).count();
        var chemistry = missing == 0 ? money(costs.stream().reduce(BigDecimal.ZERO, BigDecimal::add)) : null;
        var revenue = (BigDecimal) order.get(plan ? "total" : "final_total");
        var remaining = chemistry == null || revenue == null ? null : money(revenue.subtract(chemistry));
        return new VisitResult(
                revenue,
                chemistry,
                remaining,
                hourly(remaining, plan ? plannedMinutes(items) : (Number) order.get("work_minutes")),
                plan || items.stream().anyMatch(item -> "STANDARD".equals(item.get("actual_source"))),
                plan || "STANDARD".equals(order.get("work_time_source")),
                plan,
                missing);
    }

    /** Null means that the service has no forecast yet. */
    private static BigDecimal forecastCost(Map<String, Object> item) {
        return Boolean.TRUE.equals(item.get("forecast_defined")) ? (BigDecimal) item.get("chemical_cost") : null;
    }

    /** Null when the use was not confirmed, a price is unknown or something from the forecast was left out. */
    private static BigDecimal usedCost(
            Map<String, Object> item, List<Map<String, Object>> forecast, List<Map<String, Object>> actual) {
        var used = of(item, actual);
        if (!Boolean.TRUE.equals(item.get("actual_defined"))
                || used.stream().anyMatch(row -> row.get("amount") == null)
                || of(item, forecast).stream().anyMatch(expected -> omitted(expected, used))) return null;
        return used.stream().map(row -> (BigDecimal) row.get("amount")).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<Map<String, Object>> of(Map<String, Object> item, List<Map<String, Object>> chemicals) {
        return chemicals.stream()
                .filter(row -> item.get("position").equals(row.get("item_position")))
                .toList();
    }

    private static boolean omitted(Map<String, Object> expected, List<Map<String, Object>> used) {
        return ((BigDecimal) expected.get("quantity")).signum() > 0
                && used.stream()
                        .noneMatch(row -> Objects.equals(row.get("chemical_id"), expected.get("chemical_id"))
                                && Objects.equals(row.get("unit"), expected.get("unit")));
    }

    private static BigDecimal plannedMinutes(List<Map<String, Object>> items) {
        var total = BigDecimal.ZERO;
        for (var item : items) {
            if (item.get("standard_work_minutes") == null) return null;
            total = total.add((BigDecimal) item.get("standard_work_minutes"));
        }
        return total.setScale(0, RoundingMode.CEILING);
    }

    private static BigDecimal hourly(BigDecimal remaining, Number minutes) {
        if (remaining == null || minutes == null || minutes.longValue() <= 0) return null;
        return remaining
                .multiply(BigDecimal.valueOf(60))
                .divide(BigDecimal.valueOf(minutes.longValue()), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
