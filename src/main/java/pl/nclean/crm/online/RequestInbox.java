package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import pl.nclean.crm.online.OnlineService.Hours;
import pl.nclean.crm.online.OnlineService.Suggestion;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.WroclawAreas;

/** Open requests with all the owner needs to answer: who is asking, where, for how much and which hours fit. */
final class RequestInbox {
    private final JdbcTemplate db;
    private final VisitPlanner planner;
    private final SavedQuotes quotes;

    RequestInbox(JdbcTemplate db, VisitPlanner planner, SavedQuotes quotes) {
        this.db = db;
        this.planner = planner;
        this.quotes = quotes;
    }

    /** The three-week list of hours is prepared only for the request that is unfolded. */
    List<Map<String, Object>> rows(Long open, List<Hours> hours) {
        var rows = db.queryForList("""
            SELECT q.id,q.revision,q.state,q.customer_name,q.phone,q.address,q.service_id,q.district_id,q.requested,q.quantity,
              lead.email,lead.message AS original_message,q.channel,q.landing,q.photo IS NOT NULL AS illustrated,d.name AS district,s.name AS service,s.unit,s.price
            FROM online_request q JOIN district d ON q.district_id=d.id JOIN service_definition s ON s.id=q.service_id
            LEFT JOIN contact_inquiry lead ON lead.id=q.contact_id
            WHERE q.state IN ('WAITING','AWAITING_REPLY') ORDER BY (q.state='AWAITING_REPLY'),q.created_at,q.id
            """);
        if (rows.isEmpty()) return rows;
        var customers = customers();
        // Someone who changed their mind sends the form again. Without a hint both hours could land in the calendar.
        var sent = rows.stream().collect(Collectors.groupingBy(row -> row.get("phone"), Collectors.counting()));
        var visits = nearestVisits();
        var schedule = planner.schedule(hours);
        var saved = quotes.all();
        var areas = WroclawAreas.options(schedule.districts());
        for (var row : rows) {
            var phone = (String) row.get("phone");
            var offer = saved.get(row.get("id"));
            boolean unfolded = row.get("id").equals(open);
            row.put("open", unfolded);
            row.put("origin", new Origin((String) row.get("channel"), (String) row.get("landing")));
            row.put("repeated", sent.get(phone) > 1);
            row.put("visit", visits.get(phone));
            if (row.get("requested") instanceof Timestamp time) row.put("requested", time.toLocalDateTime());
            place(row, areas);
            customer(row, customers.getOrDefault(phone, List.of()));
            quote(row, offer);
            try {
                hours(row, offer, schedule, unfolded);
            } catch (IllegalArgumentException unavailable) {
                row.put("times", List.of());
            }
        }
        return rows;
    }

    private Map<String, List<Map<String, Object>>> customers() {
        return db.queryForList("""
            SELECT c.id,c.name,c.address,c.phone FROM crm_customer c
            WHERE c.active AND c.phone IN (
                SELECT phone FROM online_request WHERE state IN ('WAITING','AWAITING_REPLY'))
            ORDER BY c.name,c.id
            """).stream().collect(Collectors.groupingBy(customer -> (String) customer.get("phone")));
    }

    private Map<String, LocalDateTime> nearestVisits() {
        var visits = new HashMap<String, LocalDateTime>();
        db.query(
                """
            SELECT phone,min(day+starts) AS nearest FROM booking
            WHERE removed_at IS NULL AND status='PLANNED' AND day>=? AND phone IN (
                SELECT phone FROM online_request WHERE state IN ('WAITING','AWAITING_REPLY'))
            GROUP BY phone
            """,
                rs -> {
                    visits.put(rs.getString("phone"), rs.getObject("nearest", LocalDateTime.class));
                },
                BusinessDates.today());
        return visits;
    }

    /** The address may name a neighbourhood that belongs to another district than the one chosen in the form. */
    private static void place(Map<String, Object> row, List<WroclawAreas.Area> areas) {
        var address = (String) row.get("address");
        var recognised = WroclawAreas.match(address, areas);
        row.put("areaKnown", address == null || recognised.isPresent());
        recognised
                .filter(area -> area.id() != (Long) row.get("district_id"))
                .ifPresent(area -> row.put("checkArea", area.label()));
    }

    private static void customer(Map<String, Object> row, List<Map<String, Object>> samePhone) {
        row.put("candidates", samePhone);
        if (samePhone.size() != 1) return;
        var customer = samePhone.get(0);
        if (row.get("customer_name").toString().equalsIgnoreCase((String) customer.get("name"))
                && customer.get("address").toString().equalsIgnoreCase((String) row.get("address")))
            row.put("matched", customer.get("id"));
    }

    private static void quote(Map<String, Object> row, Offer offer) {
        row.put("offer", offer);
        row.put("discounted", offer != null && offer.discounted());
        // Someone who has already lowered a price may have included the discount in it.
        row.put(
                "reduced",
                offer != null
                        && offer.lines().stream().anyMatch(line -> line.change().signum() < 0));
        if (offer == null) {
            var price = ((BigDecimal) row.get("price")).multiply((BigDecimal) row.get("quantity"));
            row.put("amount", price.setScale(2, RoundingMode.HALF_UP));
            row.put("scope", row.get("service"));
            return;
        }
        int more = offer.lines().size() - 1;
        row.put("amount", offer.total());
        row.put("scope", offer.lines().get(0).name() + (more > 0 ? " + " + more : ""));
    }

    private static void hours(Map<String, Object> row, Offer saved, VisitPlanner.Schedule schedule, boolean unfolded) {
        // The message for the client also exists before the owner saves a quote. It starts from the catalogue price.
        var offer = saved != null
                ? saved
                : Offer.calculate(
                        schedule.services(),
                        Map.of((Long) row.get("service_id"), (BigDecimal) row.get("quantity")),
                        Map.of());
        row.put("proposal", offer);
        if (!Boolean.TRUE.equals(row.get("discounted"))) row.put("cheaper", offer.cheaper());
        long area = (Long) row.get("district_id");
        var plan = VisitPlanner.plan(schedule, offer, area);
        var free = plan.free();
        row.put("minutes", plan.minutes());
        row.put("nearTimes", free.stream().filter(plan::near).collect(Collectors.toSet()));
        var first = new LinkedHashSet<LocalDateTime>();
        if (row.get("requested") instanceof LocalDateTime wanted && free.contains(wanted)) {
            first.add(wanted);
            row.put("valid", true);
            row.put("near", plan.near(wanted));
        }
        if (!unfolded) {
            row.put("times", List.of());
            return;
        }
        var suggestions = suggestions(schedule, plan, area);
        suggestions.forEach(suggestion -> first.add(suggestion.time()));
        free.stream().sorted().forEach(first::add);
        row.put("suggestions", suggestions);
        row.put("times", List.copyOf(first));
    }

    /** The best hour of each of the three best days. */
    private static List<Suggestion> suggestions(VisitPlanner.Schedule schedule, OnlineService.Plan plan, long area) {
        var suggestions = new ArrayList<Suggestion>();
        var days = new HashSet<LocalDate>();
        for (var time : plan.free()) {
            if (suggestions.size() == 3) break;
            if (!days.add(time.toLocalDate())) continue;
            var fit = schedule.policy().assess(schedule.busy(), time, plan.minutes(), area);
            String discount = plan.near(time) ? " · dzień z rabatem " + Offer.NEAR_DISCOUNT + "%" : "";
            suggestions.add(new Suggestion(time, fit.reason() + discount));
        }
        return suggestions;
    }
}
