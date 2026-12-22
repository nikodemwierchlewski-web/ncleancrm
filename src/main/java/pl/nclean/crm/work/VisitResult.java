package pl.nclean.crm.work;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Contribution after chemicals only. Shared expenses are accounted for once in DashboardService. */
public record VisitResult(BigDecimal revenue, BigDecimal chemistry, BigDecimal remaining,
                          BigDecimal hourly, boolean estimatedChemistry, boolean estimatedTime,
                          boolean planned, int missing) {
    public static VisitResult calculate(Map<String,Object> order, List<Map<String,Object>> items,
                                        List<Map<String,Object>> forecast, List<Map<String,Object>> actual) {
        boolean plan = "PLANNED".equals(order.get("status"));
        if (!plan && !"DONE".equals(order.get("status"))) return null;
        BigDecimal revenue = (BigDecimal) order.get(plan ? "total" : "final_total");
        BigDecimal cost = BigDecimal.ZERO;
        boolean estimated = plan;
        int missing = items.isEmpty() ? 1 : 0;
        BigDecimal duration = BigDecimal.ZERO;
        for (var item : items) {
            if (duration != null) {
                var minutes = (BigDecimal)item.get("standard_work_minutes");
                duration = minutes == null ? null : duration.add(minutes);
            }
            if (plan) {
                if (!Boolean.TRUE.equals(item.get("forecast_defined")) || item.get("chemical_cost")==null) missing++;
                else cost = cost.add((BigDecimal)item.get("chemical_cost"));
                continue;
            }
            estimated |= "STANDARD".equals(item.get("actual_source"));
            var position = item.get("position");
            var used = actual.stream().filter(a -> position.equals(a.get("item_position"))).toList();
            boolean incomplete = !Boolean.TRUE.equals(item.get("actual_defined")) ||
                used.stream().anyMatch(a -> a.get("amount")==null) ||
                forecast.stream().anyMatch(f -> position.equals(f.get("item_position")) &&
                    ((BigDecimal)f.get("quantity")).signum()>0 && used.stream().noneMatch(a ->
                        Objects.equals(a.get("chemical_id"),f.get("chemical_id")) && Objects.equals(a.get("unit"),f.get("unit"))));
            if (incomplete) missing++;
            else for (var row : used) cost = cost.add((BigDecimal)row.get("amount"));
        }
        BigDecimal chemistry = missing==0 ? money(cost) : null;
        BigDecimal remaining = chemistry==null || revenue==null ? null : money(revenue.subtract(chemistry));
        if (!plan) duration = order.get("work_minutes") instanceof Number n ? BigDecimal.valueOf(n.longValue()) : null;
        else if (duration!=null) duration=duration.setScale(0,RoundingMode.CEILING);
        BigDecimal hourly = remaining==null || duration==null || duration.signum()<=0 ? null :
            remaining.multiply(BigDecimal.valueOf(60)).divide(duration,2,RoundingMode.HALF_UP);
        return new VisitResult(revenue,chemistry,remaining,hourly,estimated,
            plan || "STANDARD".equals(order.get("work_time_source")),plan,missing);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2,RoundingMode.HALF_UP);
    }
}
