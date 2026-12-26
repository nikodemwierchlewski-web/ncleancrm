package pl.nclean.crm.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/** Money gathered day by day. Rounding waits for the total, so that a month does not lose pennies on every day. */
final class DailyAmounts {
    private final Map<LocalDate, BigDecimal> days = new HashMap<>();
    private BigDecimal total = BigDecimal.ZERO;

    void add(LocalDate day, BigDecimal amount) {
        days.merge(day, amount, BigDecimal::add);
        total = total.add(amount);
    }

    BigDecimal on(LocalDate day) {
        return days.getOrDefault(day, BigDecimal.ZERO);
    }

    BigDecimal total() {
        return total.setScale(2, RoundingMode.HALF_UP);
    }
}
