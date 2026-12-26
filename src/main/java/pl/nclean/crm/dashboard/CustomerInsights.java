package pl.nclean.crm.dashboard;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.records.CustomerType;
import pl.nclean.crm.shared.BusinessDates;

/** Completed-visit statistics; category prices are never guessed from a mixed invoice. */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class CustomerInsights {
    private final JdbcTemplate db;

    public CustomerInsights(JdbcTemplate db) {
        this.db = db;
    }

    public record Values(int count, BigDecimal total, BigDecimal average, BigDecimal median) {}

    public record Category(long id, String name, Values values, int missingSplit) {}

    public record Returns(
            int clients,
            int newClients,
            int returningClients,
            BigDecimal returningShare,
            int repeatVisits,
            BigDecimal repeatRevenue,
            BigDecimal medianDays) {}

    public record Report(
            String type,
            Values overall,
            List<Category> categories,
            int missingSplit,
            int unconfirmedPrices,
            int unlinkedVisits,
            Returns returns) {}

    private static final class CategoryValues {
        final long id;
        final String name;
        final List<BigDecimal> values = new ArrayList<>();
        int missing;

        CategoryValues(long id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public Report report(LocalDate start, LocalDate end, String type) {
        BusinessDates.period(start, "day");
        BusinessDates.period(end, "day");
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) >= 366)
            throw new IllegalArgumentException("Wybierz okres do 366 dni.");
        if (!"ALL".equals(type)) CustomerType.parse(type);
        var visits = visits(start, end, type);
        var lines = lines(start, end, type);
        var categories = new LinkedHashMap<Long, CategoryValues>();
        int missingSplit = 0;
        for (var visit : visits)
            if (!split(visit, lines.getOrDefault(number(visit, "id"), List.of()), categories)) missingSplit++;
        return new Report(
                type,
                values(visits.stream()
                        .map(visit -> (BigDecimal) visit.get("value"))
                        .toList()),
                categories.values().stream()
                        .sorted(Comparator.comparing(c -> c.name))
                        .map(c -> new Category(c.id, c.name, values(c.values), c.missing))
                        .toList(),
                missingSplit,
                without(visits, "final_total"),
                without(visits, "customer_id"),
                returns(visits, start));
    }

    /** History is computed BEFORE applying the period/type filter. Earlier visits of any type count. */
    private List<Map<String, Object>> visits(LocalDate start, LocalDate end, String type) {
        return db.queryForList("""
                WITH history AS (
                  SELECT b.*,MIN(day) OVER(PARTITION BY customer_id) AS first_day,
                         LAG(day) OVER(PARTITION BY customer_id ORDER BY day,starts,id) AS previous_day
                  FROM booking b WHERE removed_at IS NULL AND status='DONE' AND day<=?
                )
                SELECT *,COALESCE(final_total,total) AS value FROM history
                WHERE day>=? AND (?='ALL' OR customer_type=?) ORDER BY day,starts,id
                """, end, start, type, type);
    }

    private Map<Long, List<Map<String, Object>>> lines(LocalDate start, LocalDate end, String type) {
        return db.queryForList("""
                SELECT i.*,s.category_id,c.name AS category_name
                FROM booking_item i JOIN booking b ON b.id=i.booking_id
                JOIN service_definition s ON s.id=i.service_id JOIN service_category c ON c.id=s.category_id
                WHERE b.removed_at IS NULL AND b.status='DONE' AND b.day BETWEEN ? AND ?
                  AND (?='ALL' OR b.customer_type=?) ORDER BY b.day,b.starts,b.id,i.position
                """, start, end, type, type).stream()
                .collect(Collectors.groupingBy(line -> number(line, "booking_id")));
    }

    private static int without(List<Map<String, Object>> visits, String field) {
        return (int) visits.stream().filter(visit -> visit.get(field) == null).count();
    }

    /** Shares the value of a visit between categories. False when it has several and their amounts are not confirmed. */
    private static boolean split(
            Map<String, Object> visit, List<Map<String, Object>> lines, Map<Long, CategoryValues> categories) {
        var groups = new LinkedHashMap<Long, List<Map<String, Object>>>();
        for (var line : lines) {
            groups.computeIfAbsent(number(line, "category_id"), id -> new ArrayList<>())
                    .add(line);
            categories.computeIfAbsent(
                    number(line, "category_id"), id -> new CategoryValues(id, (String) line.get("category_name")));
        }
        var value = (BigDecimal) visit.get("value");
        if (groups.size() == 1) {
            categories.get(groups.keySet().iterator().next()).values.add(value);
            return true;
        }
        boolean confirmed = !groups.isEmpty()
                && visit.get("final_total") != null
                && lines.stream().allMatch(line -> line.get("final_amount") != null)
                && amount(lines).compareTo(value) == 0;
        groups.forEach((id, rows) -> {
            if (confirmed) categories.get(id).values.add(amount(rows));
            else categories.get(id).missing++;
        });
        return confirmed;
    }

    private static BigDecimal amount(List<Map<String, Object>> lines) {
        return lines.stream()
                .map(line -> (BigDecimal) line.get("final_amount"))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Returns returns(List<Map<String, Object>> visits, LocalDate start) {
        var newClients = new HashSet<Long>();
        var returningClients = new HashSet<Long>();
        var gaps = new ArrayList<BigDecimal>();
        var revenue = BigDecimal.ZERO;
        for (var visit : visits) {
            if (visit.get("customer_id") == null) continue;
            boolean known = day(visit.get("first_day")).isBefore(start);
            (known ? returningClients : newClients).add(number(visit, "customer_id"));
            if (visit.get("previous_day") == null) continue;
            revenue = revenue.add((BigDecimal) visit.get("value"));
            gaps.add(
                    BigDecimal.valueOf(ChronoUnit.DAYS.between(day(visit.get("previous_day")), day(visit.get("day")))));
        }
        int clients = newClients.size() + returningClients.size();
        var share = clients == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(100L * returningClients.size())
                        .divide(BigDecimal.valueOf(clients), 1, RoundingMode.HALF_UP);
        return new Returns(
                clients, newClients.size(), returningClients.size(), share, gaps.size(), revenue, median(gaps, 1));
    }

    private static long number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private static LocalDate day(Object value) {
        return ((java.sql.Date) value).toLocalDate();
    }

    static Values values(List<BigDecimal> amounts) {
        var total = amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Values(
                amounts.size(),
                total,
                amounts.isEmpty() ? null : total.divide(BigDecimal.valueOf(amounts.size()), 2, RoundingMode.HALF_UP),
                median(amounts, 2));
    }

    private static BigDecimal median(List<BigDecimal> amounts, int scale) {
        if (amounts.isEmpty()) return null;
        var sorted = amounts.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return (sorted.size() % 2 == 1
                        ? sorted.get(middle)
                        : sorted.get(middle - 1).add(sorted.get(middle)).divide(BigDecimal.valueOf(2)))
                .setScale(scale, RoundingMode.HALF_UP);
    }
}
