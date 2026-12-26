package pl.nclean.crm.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.springframework.jdbc.core.JdbcTemplate;
import pl.nclean.crm.costs.CostService;
import pl.nclean.crm.dashboard.DashboardService.Period;
import pl.nclean.crm.dashboard.DashboardService.Point;
import pl.nclean.crm.dashboard.DashboardService.Slice;
import pl.nclean.crm.dashboard.DashboardService.Summary;
import pl.nclean.crm.dashboard.DashboardService.Trend;
import pl.nclean.crm.fuel.FuelJournalService;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.MonthlyAllocation;

/** What a period brought in and what it cost: visits, chemicals, fuel, monthly costs and single expenses. */
final class SummaryCalculator {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final JdbcTemplate db;
    private final FuelJournalService journal;
    private final CostService entries;

    SummaryCalculator(JdbcTemplate db, FuelJournalService journal, CostService entries) {
        this.db = db;
        this.journal = journal;
        this.entries = entries;
    }

    /** Visits of the period; counted holds the day of every visit that brings money in the chosen mode. */
    private record Visits(
            List<Map<String, Object>> all,
            int planned,
            int done,
            int cancelled,
            Map<Long, LocalDate> counted,
            DailyAmounts revenue) {}

    private record Chemistry(DailyAmounts cost, Set<Long> missing, Set<Long> estimated) {}

    private record Fuel(DailyAmounts cost, int missingDays) {}

    private record Monthly(DailyAmounts marketing, DailyAmounts fixed, SortedSet<YearMonth> missing) {}

    Trend calculate(Period p, String mode, boolean chart) {
        if (!Set.of("plan", "actual").contains(mode)) throw new IllegalArgumentException("Nieznany tryb podsumowania.");
        boolean actual = mode.equals("actual");
        var visits = visits(p, actual);
        var chemistry = actual ? usedChemistry(p, visits.counted()) : plannedChemistry(p, visits.counted());
        var fuel = actual ? boughtFuel(p) : plannedFuel(p);
        var monthly = monthly(p);

        var chemicals = chemistry.cost().total();
        var petrol = fuel.cost().total();
        var campaigns = money(entries.operatingMarketing(p.start(), p.end()));
        var marketing = monthly.marketing().total().add(campaigns);
        var fixed = monthly.fixed().total();
        var operating = money(entries.operating(p.start(), p.end()).subtract(campaigns));
        var total = chemicals.add(petrol).add(marketing).add(fixed).add(operating);
        var slices = List.of(
                slice("Chemia", "#218DCA", chemicals, total),
                slice("Paliwo", "#F1AA42", petrol, total),
                slice("Marketing", "#9D77CA", marketing, total),
                slice("Koszty stałe", "#42AC93", fixed, total),
                slice("Utrzymanie i inne", "#637bb9", operating, total));
        var current = YearMonth.from(BusinessDates.today());
        var gaps = actual
                ? ResultGap.actual(visits.all(), chemistry.missing(), monthly.missing(), current)
                : ResultGap.plan(chemistry.missing().size(), fuel.missingDays(), monthly.missing(), current);
        var revenue = visits.revenue().total();
        var summary = new Summary(
                p,
                mode,
                visits.all(),
                visits.planned(),
                visits.done(),
                visits.cancelled(),
                revenue,
                chemicals,
                petrol,
                marketing,
                fixed,
                total,
                revenue.subtract(total),
                chemistry.missing().size(),
                fuel.missingDays(),
                monthly.missing().size(),
                slices,
                operating,
                money(entries.investments(p.start(), p.end())),
                chemistry.estimated().size(),
                gaps);
        return new Trend(
                summary,
                chart
                        ? points(
                                p,
                                visits.revenue(),
                                chemistry.cost(),
                                fuel.cost(),
                                monthly.marketing(),
                                monthly.fixed())
                        : List.of());
    }

    private static Slice slice(String name, String color, BigDecimal amount, BigDecimal total) {
        var share =
                total.signum() == 0 ? BigDecimal.ZERO : amount.multiply(HUNDRED).divide(total, 2, RoundingMode.HALF_UP);
        return new Slice(name, color, amount, share);
    }

    private List<Point> points(Period p, DailyAmounts revenue, DailyAmounts... costs) {
        var expenses = entries.operatingByDay(p.start(), p.end());
        return p.start()
                .datesUntil(p.end().plusDays(1))
                .map(day -> {
                    var earned = money(revenue.on(day));
                    var spent = expenses.getOrDefault(day, BigDecimal.ZERO);
                    for (var cost : costs) spent = spent.add(cost.on(day));
                    return new Point(day, earned, money(earned.subtract(spent)));
                })
                .toList();
    }

    private Visits visits(Period p, boolean actual) {
        var all = db.queryForList("""
                SELECT b.*,COALESCE((SELECT string_agg(i.name, ', ' ORDER BY i.position) FROM booking_item i
                    WHERE i.booking_id=b.id),'') service_label
                FROM booking b
                WHERE b.removed_at IS NULL AND day BETWEEN ? AND ?
                ORDER BY day,starts,id""", p.start(), p.end());
        int planned = 0, done = 0, cancelled = 0;
        var counted = new HashMap<Long, LocalDate>();
        var revenue = new DailyAmounts();
        for (var visit : all) {
            boolean performed = "DONE".equals(visit.get("status"));
            if ("PLANNED".equals(visit.get("status"))) planned++;
            else if (performed) done++;
            else {
                cancelled++;
                continue;
            }
            if (actual && !performed) continue;
            boolean confirmed = actual && visit.get("final_total") != null;
            var day = day(visit, "day");
            counted.put(id(visit, "id"), day);
            revenue.add(day, (BigDecimal) visit.get(confirmed ? "final_total" : "total"));
        }
        return new Visits(all, planned, done, cancelled, counted, revenue);
    }

    private Chemistry plannedChemistry(Period p, Map<Long, LocalDate> visits) {
        var cost = new DailyAmounts();
        var missing = new HashSet<Long>();
        for (var line : db.queryForList("""
                SELECT i.booking_id,i.forecast_defined,i.chemical_cost
                FROM booking_item i
                JOIN booking b ON b.id=i.booking_id
                WHERE b.removed_at IS NULL AND b.day BETWEEN ? AND ?""", p.start(), p.end())) {
            var day = visits.get(id(line, "booking_id"));
            if (day == null) continue;
            if (!(Boolean) line.get("forecast_defined") || line.get("chemical_cost") == null)
                missing.add(id(line, "booking_id"));
            else cost.add(day, (BigDecimal) line.get("chemical_cost"));
        }
        return new Chemistry(cost, missing, Set.of());
    }

    // Aggregate before joining to avoid multiplying booking/item prices by chemical rows.
    private Chemistry usedChemistry(Period p, Map<Long, LocalDate> visits) {
        var cost = new DailyAmounts();
        var missing = new HashSet<Long>();
        var estimated = new HashSet<Long>();
        for (var line : db.queryForList("""
                SELECT i.booking_id,i.actual_defined,i.actual_source,
                    COALESCE((SELECT SUM(a.amount) FROM booking_actual_chemical a WHERE a.booking_id=i.booking_id
                    AND a.item_position=i.position),0) actual_cost, EXISTS(SELECT 1 FROM booking_actual_chemical a
                    WHERE a.booking_id=i.booking_id AND a.item_position=i.position
                    AND a.amount IS NULL) unknown_price, EXISTS(SELECT 1 FROM booking_chemical c
                    WHERE c.booking_id=i.booking_id AND c.item_position=i.position AND c.quantity>0
                    AND NOT EXISTS(SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=c.booking_id
                    AND a.item_position=c.item_position AND a.chemical_id=c.chemical_id AND a.unit=c.unit)) missing_material
                FROM booking_item i
                JOIN booking b ON b.id=i.booking_id
                WHERE b.removed_at IS NULL AND b.day BETWEEN ? AND ?""", p.start(), p.end())) {
            long visit = id(line, "booking_id");
            var day = visits.get(visit);
            if (day == null) continue;
            cost.add(day, (BigDecimal) line.get("actual_cost"));
            if ("STANDARD".equals(line.get("actual_source"))) estimated.add(visit);
            if (!(Boolean) line.get("actual_defined")
                    || (Boolean) line.get("unknown_price")
                    || (Boolean) line.get("missing_material")) missing.add(visit);
        }
        return new Chemistry(cost, missing, estimated);
    }

    private Fuel boughtFuel(Period p) {
        var cost = new DailyAmounts();
        journal.spendingByDay(p.start(), p.end()).forEach(cost::add);
        return new Fuel(cost, 0);
    }

    /** Kilometres planned by hand come first, then what the fuel book measured. A day with neither is missing. */
    private Fuel plannedFuel(Period p) {
        var cost = new DailyAmounts();
        var byHand = new HashMap<LocalDate, Map<String, Object>>();
        for (var row : db.queryForList("""
                SELECT *
                FROM dashboard_fuel
                WHERE planned_km IS NOT NULL AND day BETWEEN ? AND ?""", p.start(), p.end())) byHand.put(day(row, "day"), row);
        var measured = journal.usage(p.start(), p.end());
        var journalSince = db.queryForObject("SELECT min(effective_day) FROM fuel_parameters", LocalDate.class);
        int missing = 0;
        for (var day = p.start(); !day.isAfter(p.end()); day = day.plusDays(1)) {
            var planned = byHand.get(day);
            var used = measured.get(day);
            boolean car = planned != null || used != null && used.carKnown();
            if (planned != null) cost.add(day, drive(planned));
            else if (car) cost.add(day, used.carCost());
            if (used != null) cost.add(day, used.generatorCost());
            boolean generator = used != null || journalSince == null || day.isBefore(journalSince);
            if (!car || !generator) missing++;
        }
        return new Fuel(cost, missing);
    }

    private static BigDecimal drive(Map<String, Object> planned) {
        return money(((BigDecimal) planned.get("planned_km"))
                .multiply((BigDecimal) planned.get("consumption"))
                .multiply((BigDecimal) planned.get("litre_price"))
                .divide(HUNDRED));
    }

    /** Costs of a month are spread evenly over its days; a month nobody has filled in yet is reported as missing. */
    private Monthly monthly(Period p) {
        var from = p.start().withDayOfMonth(1);
        var configured = new HashSet<>(db.queryForList(
                "SELECT month FROM dashboard_month WHERE configured AND month BETWEEN ? AND ?",
                LocalDate.class,
                from,
                p.end()));
        var costs = new HashMap<LocalDate, List<Map<String, Object>>>();
        for (var row : db.queryForList("""
                SELECT month,category,SUM(amount) amount
                FROM dashboard_month_cost
                WHERE month BETWEEN ? AND ?
                GROUP BY month,category""", from, p.end()))
            costs.computeIfAbsent(day(row, "month"), month -> new ArrayList<>()).add(row);
        var marketing = new DailyAmounts();
        var fixed = new DailyAmounts();
        var missing = new TreeSet<YearMonth>();
        for (var day = p.start(); !day.isAfter(p.end()); day = day.plusDays(1)) {
            var month = day.withDayOfMonth(1);
            if (!configured.contains(month)) {
                missing.add(YearMonth.from(day));
                continue;
            }
            for (var cost : costs.getOrDefault(month, List.of())) {
                var kind = "MARKETING".equals(cost.get("category")) ? marketing : fixed;
                kind.add(day, MonthlyAllocation.forDay((BigDecimal) cost.get("amount"), day));
            }
        }
        return new Monthly(marketing, fixed, missing);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static long id(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private static LocalDate day(Map<String, Object> row, String key) {
        return ((Date) row.get(key)).toLocalDate();
    }
}
