package pl.nclean.crm.dashboard;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.DecimalInput;

@Service
@Transactional(readOnly = true)
public class DashboardService {
    private final JdbcTemplate db;
    private final pl.nclean.crm.costs.CostService entries;
    private final SummaryCalculator summaries;

    public DashboardService(
            JdbcTemplate db, pl.nclean.crm.fuel.FuelJournalService journal, pl.nclean.crm.costs.CostService entries) {
        this.entries = entries;
        this.db = db;
        this.summaries = new SummaryCalculator(db, journal, entries);
    }

    public static LocalDate today() {
        return BusinessDates.today();
    }

    public record Period(LocalDate start, LocalDate end, String range) {
        public LocalDate previous() {
            return switch (range) {
                case "week" -> start.minusWeeks(1);
                case "month" -> start.minusMonths(1);
                default -> start.minusDays(1);
            };
        }

        public LocalDate next() {
            return switch (range) {
                case "week" -> start.plusWeeks(1);
                case "month" -> start.plusMonths(1);
                default -> start.plusDays(1);
            };
        }
    }

    public static Period period(LocalDate date, String range) {
        var period = BusinessDates.period(date, range);
        return new Period(period.start(), period.end(), period.range());
    }

    public record Slice(String name, String color, BigDecimal amount, BigDecimal percentage) {}

    public record Summary(
            Period period,
            String mode,
            List<Map<String, Object>> orders,
            int planned,
            int done,
            int cancelled,
            BigDecimal revenue,
            BigDecimal chemistry,
            BigDecimal fuel,
            BigDecimal marketing,
            BigDecimal fixed,
            BigDecimal costs,
            BigDecimal remaining,
            int missingChemistry,
            int missingFuel,
            int missingMonths,
            List<Slice> slices,
            BigDecimal operating,
            BigDecimal investments,
            int estimatedChemistry,
            List<ResultGap> gaps) {
        public boolean complete() {
            return missingChemistry + missingFuel + missingMonths == 0;
        }

        public long unconfirmedPrices() {
            return mode.equals("actual")
                    ? orders.stream()
                            .filter(o -> "DONE".equals(o.get("status")) && o.get("final_total") == null)
                            .count()
                    : 0;
        }

        public boolean financialComplete() {
            return complete() && unconfirmedPrices() == 0 && estimatedChemistry == 0;
        }
    }

    public static BigDecimal allocated(BigDecimal amount, LocalDate day) {
        return pl.nclean.crm.shared.MonthlyAllocation.forDay(amount, day);
    }

    public record Point(LocalDate day, BigDecimal revenue, BigDecimal profit) {}

    public record Trend(Summary summary, List<Point> points) {}

    public Trend trend(LocalDate date, String range) {
        if (!Set.of("week", "month").contains(range))
            throw new IllegalArgumentException("Wybierz tydzień lub miesiąc.");
        return summaries.calculate(period(date, range), "actual", true);
    }

    public Summary summary(LocalDate date, String range, String mode) {
        return summaries.calculate(period(date, range), mode, false).summary();
    }

    public Trend trend(LocalDate focus, String filter, LocalDate from, LocalDate to) {
        return summaries.calculate(FinanceWindow.select(focus, filter, from, to), "actual", true);
    }

    public List<Map<String, Object>> monthCosts(YearMonth month) {
        return db.queryForList("SELECT * FROM dashboard_month_cost WHERE month=? ORDER BY id", month.atDay(1));
    }
    /** Costs shown in the form: this month's own, or the last confirmed list offered until the owner saves this month. */
    public record MonthForm(long version, boolean locked, List<Map<String, Object>> costs, String proposedFrom) {}

    public MonthForm monthForm(YearMonth month) {
        long version = monthVersion(month);
        boolean locked = month.isBefore(YearMonth.from(today()));
        if (version != -1 || locked) return new MonthForm(version, locked, monthCosts(month), null);
        var last = db.queryForList("""
                SELECT *
                FROM dashboard_month_cost
                WHERE month=(SELECT max(month) FROM dashboard_month WHERE configured AND month<?)
                ORDER BY id""", month.atDay(1));
        String from = last.isEmpty()
                ? null
                : ResultGap.label(YearMonth.from(((java.sql.Date) last.get(0).get("month")).toLocalDate()));
        return new MonthForm(version, false, last, from);
    }

    public long monthVersion(YearMonth month) {
        var rows = db.queryForList("SELECT version FROM dashboard_month WHERE month=?", month.atDay(1));
        return rows.isEmpty() ? -1 : ((Number) rows.get(0).get("version")).longValue();
    }

    public Map<String, Object> fuel(LocalDate day) {
        var rows = db.queryForList("SELECT * FROM dashboard_fuel WHERE day=?", day);
        return rows.isEmpty() ? Map.of("version", -1) : rows.get(0);
    }

    public Map<String, Object> fuelDefaults() {
        var rows = db.queryForList("SELECT consumption,litre_price FROM dashboard_fuel ORDER BY day DESC LIMIT 1");
        return rows.isEmpty() ? Map.of("consumption", "", "litre_price", "") : rows.get(0);
    }

    public record Cost(String name, String category, BigDecimal amount) {}

    private static void changed(int count) {
        if (count != 1)
            throw new IllegalArgumentException(
                    "Dane zostały zmienione w innym oknie. Odśwież stronę przed ponownym zapisem.");
    }

    public static BigDecimal number(String value, int scale, BigDecimal max, boolean nullable) {
        return DecimalInput.parse(value, scale, max, nullable);
    }

    @Transactional
    public void saveMonth(YearMonth month, long version, List<Cost> costs) {
        if (month.getYear() < 2000 || month.getYear() > 2100 || month.isBefore(YearMonth.from(today())))
            throw new IllegalArgumentException(
                    "Zamkniętych miesięcy nie można zmieniać. Wybierz bieżący lub przyszły miesiąc.");
        if (costs.size() > 50) throw new IllegalArgumentException("Dodaj maksymalnie 50 kosztów.");
        for (var c : costs)
            if (c.name() == null
                    || c.name().isBlank()
                    || c.name().length() > 120
                    || c.category() == null
                    || !Set.of("MARKETING", "LEASE", "INSURANCE", "ACCOUNTING", "PHONE", "SOFTWARE", "OTHER")
                            .contains(c.category())
                    || c.amount() == null
                    || c.amount().signum() < 0
                    || c.amount().scale() > 2
                    || c.amount().compareTo(new BigDecimal("9999999999.99")) > 0)
                throw new IllegalArgumentException("Sprawdź nazwę, kategorię i kwotę kosztu.");
        entries.checkMonthCategories(
                month, costs.stream().map(Cost::category).collect(java.util.stream.Collectors.toSet()));
        if (version == -1)
            changed(db.update(
                    "INSERT INTO dashboard_month(month,configured) VALUES (?,TRUE) ON CONFLICT DO NOTHING",
                    month.atDay(1)));
        else
            changed(db.update(
                    "UPDATE dashboard_month SET configured=TRUE,version=version+1 WHERE month=? AND version=?",
                    month.atDay(1),
                    version));
        db.update("DELETE FROM dashboard_month_cost WHERE month=?", month.atDay(1));
        for (var c : costs)
            db.update(
                    "INSERT INTO dashboard_month_cost(month,name,category,amount) VALUES (?,?,?,?)",
                    month.atDay(1),
                    c.name().strip(),
                    c.category(),
                    c.amount());
    }

    @Transactional
    public void saveFuel(
            LocalDate day,
            long version,
            BigDecimal consumption,
            BigDecimal price,
            BigDecimal plan,
            BigDecimal actual,
            BigDecimal direct) {
        period(day, "day");
        number(consumption == null ? null : consumption.toPlainString(), 3, new BigDecimal("99999.999"), false);
        number(price == null ? null : price.toPlainString(), 3, new BigDecimal("99999.999"), false);
        for (var km : Arrays.asList(plan, actual))
            number(km == null ? null : km.toPlainString(), 3, new BigDecimal("9999999.999"), true);
        number(direct == null ? null : direct.toPlainString(), 2, new BigDecimal("9999999999.99"), true);
        if (version == -1) changed(db.update("""
                    INSERT INTO dashboard_fuel(day,consumption,litre_price,planned_km,actual_km,actual_cost)
                    VALUES (?,?,?,?,?,?)
                    ON CONFLICT DO NOTHING""", day, consumption, price, plan, actual, direct));
        else changed(db.update("""
                    UPDATE dashboard_fuel
                    SET consumption=?,litre_price=?,planned_km=?,actual_km=?,actual_cost=?,version=version+1
                    WHERE day=? AND version=?""", consumption, price, plan, actual, direct, day, version));
    }
}
