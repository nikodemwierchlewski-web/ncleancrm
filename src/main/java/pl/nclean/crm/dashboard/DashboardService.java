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
    private final pl.nclean.crm.fuel.FuelJournalService journal;

    public DashboardService(
            JdbcTemplate db, pl.nclean.crm.fuel.FuelJournalService journal, pl.nclean.crm.costs.CostService entries) {
        this.entries = entries;
        this.db = db;
        this.journal = journal;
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

    private static BigDecimal money(BigDecimal n) {
        return n.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal allocated(BigDecimal amount, LocalDate day) {
        return pl.nclean.crm.shared.MonthlyAllocation.forDay(amount, day);
    }

    public record Point(LocalDate day, BigDecimal revenue, BigDecimal profit) {}

    public record Trend(Summary summary, List<Point> points) {}

    public Trend trend(LocalDate date, String range) {
        if (!Set.of("week", "month").contains(range))
            throw new IllegalArgumentException("Wybierz tydzień lub miesiąc.");
        return calculate(date, range, "actual", true);
    }

    public Summary summary(LocalDate date, String range, String mode) {
        return calculate(date, range, mode, false).summary();
    }

    public Trend trend(LocalDate focus, String filter, LocalDate from, LocalDate to) {
        return calculate(FinanceWindow.select(focus, filter, from, to), "actual", true);
    }

    private Trend calculate(LocalDate date, String range, String mode, boolean chart) {
        return calculate(period(date, range), mode, chart);
    }

    private Trend calculate(Period p, String mode, boolean chart) {
        if (!Set.of("plan", "actual").contains(mode)) throw new IllegalArgumentException("Nieznany tryb podsumowania.");
        var orders = db.queryForList("""
                SELECT b.*,COALESCE((SELECT string_agg(i.name, ', ' ORDER BY i.position) FROM booking_item i
                    WHERE i.booking_id=b.id),'') service_label
                FROM booking b
                WHERE b.removed_at IS NULL AND day BETWEEN ? AND ?
                ORDER BY day,starts,id""", p.start(), p.end());
        var revenueDays = new HashMap<LocalDate, BigDecimal>();
        var costDays = new HashMap<LocalDate, BigDecimal>();
        var bookingDays = new HashMap<Long, LocalDate>();
        int planned = 0, done = 0, cancelled = 0, missingChem = 0;
        BigDecimal revenue = BigDecimal.ZERO, chem = BigDecimal.ZERO;
        var included = new HashSet<Long>();
        for (var order : orders) {
            String status = (String) order.get("status");
            if (status.equals("PLANNED")) planned++;
            else if (status.equals("DONE")) done++;
            else cancelled++;
            if (status.equals("CANCELLED") || (mode.equals("actual") && !status.equals("DONE"))) continue;
            var amount = (BigDecimal)
                    (mode.equals("actual") && order.get("final_total") != null
                            ? order.get("final_total")
                            : order.get("total"));
            revenue = revenue.add(amount);
            long id = ((Number) order.get("id")).longValue();
            included.add(id);
            var day = ((java.sql.Date) order.get("day")).toLocalDate();
            bookingDays.put(id, day);
            if (chart) revenueDays.merge(day, amount, BigDecimal::add);
        }
        // Aggregate before joining to avoid multiplying booking/item prices by chemical rows.
        var lines = db.queryForList("""
                SELECT i.booking_id,i.forecast_defined,i.chemical_cost,i.actual_defined,i.actual_source,
                    COALESCE((SELECT SUM(a.amount) FROM booking_actual_chemical a WHERE a.booking_id=i.booking_id
                    AND a.item_position=i.position),0) actual_cost, EXISTS(SELECT 1 FROM booking_actual_chemical a
                    WHERE a.booking_id=i.booking_id AND a.item_position=i.position
                    AND a.amount IS NULL) unknown_price, EXISTS(SELECT 1 FROM booking_chemical c
                    WHERE c.booking_id=i.booking_id AND c.item_position=i.position AND c.quantity>0
                    AND NOT EXISTS(SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=c.booking_id
                    AND a.item_position=c.item_position AND a.chemical_id=c.chemical_id AND a.unit=c.unit)) missing_material
                FROM booking_item i
                JOIN booking b ON b.id=i.booking_id
                WHERE b.removed_at IS NULL AND b.day BETWEEN ? AND ?""", p.start(), p.end());
        var missingBookings = new HashSet<Long>();
        var estimatedBookings = new HashSet<Long>();
        for (var line : lines) {
            long id = ((Number) line.get("booking_id")).longValue();
            if (!included.contains(id)) continue;
            if (mode.equals("actual") && "STANDARD".equals(line.get("actual_source"))) estimatedBookings.add(id);
            var chemistryBefore = chem;
            if (mode.equals("plan")) {
                if (!(Boolean) line.get("forecast_defined") || line.get("chemical_cost") == null)
                    missingBookings.add(id);
                else chem = chem.add((BigDecimal) line.get("chemical_cost"));
            } else {
                chem = chem.add((BigDecimal) line.get("actual_cost"));
                if (!(Boolean) line.get("actual_defined")
                        || (Boolean) line.get("unknown_price")
                        || (Boolean) line.get("missing_material")) missingBookings.add(id);
            }
            if (chart) costDays.merge(bookingDays.get(id), chem.subtract(chemistryBefore), BigDecimal::add);
        }
        missingChem = missingBookings.size();
        BigDecimal fuel = BigDecimal.ZERO, marketing = BigDecimal.ZERO, fixed = BigDecimal.ZERO;
        int missingFuel = 0;
        var fuels = new HashMap<LocalDate, Map<String, Object>>();
        for (var row : db.queryForList("SELECT * FROM dashboard_fuel WHERE day BETWEEN ? AND ?", p.start(), p.end()))
            fuels.put(((java.sql.Date) row.get("day")).toLocalDate(), row);
        var months = new HashMap<LocalDate, Boolean>();
        for (var row : db.queryForList(
                "SELECT * FROM dashboard_month WHERE month BETWEEN ? AND ?",
                p.start().withDayOfMonth(1),
                p.end().withDayOfMonth(1)))
            months.put(((java.sql.Date) row.get("month")).toLocalDate(), (Boolean) row.get("configured"));
        var monthly = db.queryForList("""
                SELECT month,category,SUM(amount) amount
                FROM dashboard_month_cost
                WHERE month BETWEEN ? AND ?
                GROUP BY month,category""", p.start().withDayOfMonth(1), p.end().withDayOfMonth(1));
        var missingMonths = new TreeSet<YearMonth>();
        var journalUsage = journal.usage(p.start(), p.end());
        var fuelSpending = journal.spendingByDay(p.start(), p.end());
        var journalEnabledFrom =
                db.queryForObject("SELECT min(effective_day) FROM fuel_parameters", java.sql.Date.class);
        for (LocalDate day = p.start(); !day.isAfter(p.end()); day = day.plusDays(1)) {
            var fuelBefore = fuel;
            var marketingBefore = marketing;
            var fixedBefore = fixed;
            var f = fuels.get(day);
            String kmKey = mode.equals("plan") ? "planned_km" : "actual_km";
            var measured = journalUsage.get(day);
            if (mode.equals("actual")) fuel = fuel.add(fuelSpending.getOrDefault(day, BigDecimal.ZERO));
            else {
                boolean known = true;
                if (f != null && f.get(kmKey) != null)
                    fuel = fuel.add(money(((BigDecimal) f.get(kmKey))
                            .multiply((BigDecimal) f.get("consumption"))
                            .multiply((BigDecimal) f.get("litre_price"))
                            .divide(new BigDecimal("100"))));
                else if (measured != null && measured.carKnown()) fuel = fuel.add(measured.carCost());
                else known = false;
                if (measured != null) fuel = fuel.add(measured.generatorCost());
                else if (journalEnabledFrom != null && !day.isBefore(journalEnabledFrom.toLocalDate())) known = false;
                if (!known) missingFuel++;
            }
            if (!Boolean.TRUE.equals(months.get(day.withDayOfMonth(1)))) missingMonths.add(YearMonth.from(day));
            else
                for (var row : monthly)
                    if (((java.sql.Date) row.get("month")).toLocalDate().equals(day.withDayOfMonth(1))) {
                        var share = allocated((BigDecimal) row.get("amount"), day);
                        if (row.get("category").equals("MARKETING")) marketing = marketing.add(share);
                        else fixed = fixed.add(share);
                    }
            if (chart)
                costDays.merge(
                        day,
                        fuel.subtract(fuelBefore)
                                .add(marketing.subtract(marketingBefore))
                                .add(fixed.subtract(fixedBefore)),
                        BigDecimal::add);
        }
        chem = money(chem);
        fuel = money(fuel);
        marketing = money(marketing);
        fixed = money(fixed);
        var additionalMarketing = money(entries.operatingMarketing(p.start(), p.end()));
        marketing = marketing.add(additionalMarketing);
        var operating = money(entries.operating(p.start(), p.end()).subtract(additionalMarketing));
        var investments = money(entries.investments(p.start(), p.end()));
        var total = chem.add(fuel).add(marketing).add(fixed).add(operating);
        var slices = new ArrayList<Slice>();
        String[] names = {"Chemia", "Paliwo", "Marketing", "Koszty stałe", "Utrzymanie i inne"},
                colors = {"#218DCA", "#F1AA42", "#9D77CA", "#42AC93", "#637bb9"};
        BigDecimal[] amounts = {chem, fuel, marketing, fixed, operating};
        for (int i = 0; i < amounts.length; i++)
            slices.add(new Slice(
                    names[i],
                    colors[i],
                    amounts[i],
                    total.signum() == 0
                            ? BigDecimal.ZERO
                            : amounts[i].multiply(new BigDecimal("100")).divide(total, 2, RoundingMode.HALF_UP)));
        var current = YearMonth.from(today());
        var gaps = mode.equals("actual")
                ? ResultGap.actual(orders, missingBookings, missingMonths, current)
                : ResultGap.plan(missingChem, missingFuel, missingMonths, current);
        var summary = new Summary(
                p,
                mode,
                orders,
                planned,
                done,
                cancelled,
                money(revenue),
                chem,
                fuel,
                marketing,
                fixed,
                total,
                money(revenue.subtract(total)),
                missingChem,
                missingFuel,
                missingMonths.size(),
                slices,
                operating,
                investments,
                estimatedBookings.size(),
                gaps);
        var points = new ArrayList<Point>();
        if (chart) {
            entries.operatingByDay(p.start(), p.end())
                    .forEach((day, cost) -> costDays.merge(day, cost, BigDecimal::add));
            for (var day = p.start(); !day.isAfter(p.end()); day = day.plusDays(1)) {
                var earned = money(revenueDays.getOrDefault(day, BigDecimal.ZERO));
                points.add(new Point(day, earned, money(earned.subtract(costDays.getOrDefault(day, BigDecimal.ZERO)))));
            }
        }
        return new Trend(summary, List.copyOf(points));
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
