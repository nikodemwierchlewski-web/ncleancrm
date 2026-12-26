package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.online.OnlineService.Availability;
import pl.nclean.crm.online.OnlineService.Hours;
import pl.nclean.crm.online.OnlineService.Opening;
import pl.nclean.crm.online.OnlineService.Plan;
import pl.nclean.crm.online.OnlineService.PublicDay;
import pl.nclean.crm.online.OnlineService.Slot;
import pl.nclean.crm.shared.BusinessDates;

/** Which hours are free: opening hours, days off, visits already arranged and the time needed to drive and unpack. */
final class VisitPlanner {
    private final JdbcTemplate db;
    private final CalendarService calendar;

    VisitPlanner(JdbcTemplate db, CalendarService calendar) {
        this.db = db;
        this.calendar = calendar;
    }

    List<Hours> hours() {
        return db.query(
                "SELECT * FROM online_hours ORDER BY weekday",
                (r, i) -> new Hours(
                        r.getInt(1), r.getTime(2).toLocalTime(), r.getTime(3).toLocalTime(), r.getBoolean(4)));
    }

    /** What clients order most often goes first. Anything the owner added follows by name. */
    List<Map<String, Object>> services() {
        return db.queryForList("""
            SELECT s.id,s.name,s.unit,s.minutes,s.price,c.name AS category FROM service_definition s JOIN service_category c ON s.category_id=c.id
            WHERE s.active AND s.removed_at IS NULL AND c.removed_at IS NULL
            ORDER BY c.id,array_position(ARRAY['Kanapa / sofa','Narożnik','Narożnik duży','Narożnik w kształcie U','Fotel',
                'Krzesło tapicerowane','Materac jednostronnie','Komplet siedzeń','Całe wnętrze samochodu','Fotel samochodowy',
                'Tylna kanapa auta','Pranie dywanu','Polerowanie pary reflektorów'],s.name::text),s.name,s.id
            """);
    }

    /** Everything the calendar needs for three weeks, read once. */
    record Schedule(
            LocalDateTime now,
            List<CalendarService.Day> days,
            List<Hours> hours,
            VisitRouting policy,
            List<VisitRouting.Visit> busy,
            List<CalendarService.District> districts,
            List<Map<String, Object>> services) {}

    Schedule schedule() {
        return schedule(hours());
    }

    Schedule schedule(List<Hours> hours) {
        var now = LocalDateTime.now(BusinessDates.WARSAW);
        var first = now.toLocalDate();
        var last = first.plusDays(20);
        var policy = VisitRouting.load(db);
        var busy = VisitRouting.visits(
                db,
                now.minusMinutes(policy.gap()),
                last.plusDays(1).atStartOfDay().plusMinutes(policy.gap()));
        var days = new ArrayList<CalendarService.Day>();
        for (var month = YearMonth.from(first); !month.isAfter(YearMonth.from(last)); month = month.plusMonths(1)) {
            for (var day : calendar.days(month)) {
                var date = day.date();
                if (date.isBefore(first) || date.isAfter(last)) continue;
                days.add(day);
            }
        }
        return new Schedule(now, days, hours, policy, busy, calendar.districts(), services());
    }

    /** The first hour a customer can pick for the shortest service in any district. */
    Optional<LocalDateTime> firstFree() {
        var schedule = schedule();
        return shortestVisit(schedule).stream()
                .filter(Slot::free)
                .map(Slot::time)
                .min(Comparator.naturalOrder());
    }

    /** Hours do not depend on the district, only the price does. */
    private List<Slot> shortestVisit(Schedule schedule) {
        var shortest =
                schedule.services().stream().min(Comparator.comparingInt(s -> ((Number) s.get("minutes")).intValue()));
        if (shortest.isEmpty() || schedule.districts().isEmpty()) return List.of();
        var offer = Offer.calculate(
                schedule.services(), Map.of((Long) shortest.get().get("id"), BigDecimal.ONE), Map.of());
        return plan(schedule, offer, schedule.districts().get(0).id())
                .forClient(schedule.now(), null)
                .slots();
    }

    /** Three weeks for the website, before the customer picks anything. */
    List<PublicDay> overview() {
        var schedule = schedule();
        var slots = shortestVisit(schedule).stream()
                .collect(Collectors.groupingBy(s -> s.time().toLocalDate()));
        return schedule.days().stream()
                .map(day -> {
                    var all = slots.getOrDefault(day.date(), List.of());
                    var free = all.stream()
                            .filter(Slot::free)
                            .map(s -> s.time().toLocalTime().toString())
                            .toList();
                    var near = free.isEmpty()
                            ? List.<Long>of()
                            : schedule.districts().stream()
                                    .map(CalendarService.District::id)
                                    .filter(area -> near(day, area, schedule.busy()))
                                    .toList();
                    return new PublicDay(
                            day.date().toString(),
                            near,
                            all.isEmpty() ? "closed" : free.isEmpty() ? "full" : "open",
                            free);
                })
                .toList();
    }

    static Plan plan(Schedule schedule, Offer offer, long area) {
        if (schedule.districts().stream().noneMatch(d -> d.id() == area))
            throw new IllegalArgumentException("Wybierz obszar obsługi.");
        var minutes = BigDecimal.ZERO;
        for (var line : offer.lines()) {
            var item = schedule.services().stream()
                    .filter(i -> i.get("id").equals(line.service())
                            && i.get("unit").equals(line.unit())
                            && i.get("name").equals(line.name()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Sprawdź zakres wyceny po zmianie cennika."));
            minutes = minutes.add(
                    line.quantity().multiply(BigDecimal.valueOf(((Number) item.get("minutes")).longValue())));
        }
        int duration = minutes.setScale(0, RoundingMode.CEILING).intValueExact();
        // Paint work fills the whole day, also a short one, so the owner is offered one start: the first hour of the day.
        boolean wholeDay = offer.lines().stream().anyMatch(line -> PickedServices.quotedFirst(line.name()));
        var slots = new ArrayList<Slot>();
        for (var day : schedule.days()) {
            var date = day.date();
            var h = schedule.hours().get(date.getDayOfWeek().getValue() - 1);
            if (!h.enabled() || !open(day)) continue;
            boolean near = near(day, area, schedule.busy());
            var policy = schedule.policy();
            var open = date.atTime(h.opens());
            var latest = date.atTime(h.closes()).minusMinutes(duration + policy.pack());
            if (wholeDay) latest = open.plusMinutes((policy.setup() + 29) / 30 * 30);
            for (var t = open; !t.isAfter(latest); t = t.plusMinutes(30)) {
                var prep = t.minusMinutes(policy.setup());
                if (prep.isBefore(open) || !prep.isAfter(schedule.now())) continue;
                int rank = policy.rank(schedule.busy(), t, duration, area);
                boolean free = rank >= 0;
                // Suggest the days of this district first and the days planned elsewhere last.
                if (free && near) rank /= 4;
                else if (free && !day.areas().isEmpty()) rank += 30000;
                slots.add(new Slot(t, free, rank, near));
            }
        }
        return new Plan(duration, slots);
    }

    Availability openings(LocalDateTime now) {
        var date = now.toLocalDate();
        var hours = hours().get(date.getDayOfWeek().getValue() - 1);
        if (!hours.enabled()) return new Availability("Dziś rezerwacje online są wyłączone.", List.of());
        var day = calendar.days(YearMonth.from(date)).stream()
                .filter(d -> date.equals(d.date()))
                .findFirst()
                .orElseThrow();
        if (day.closedForHoliday())
            return new Availability(day.holiday() + ". W święta klienci nie widzą terminów online.", List.of());
        var areas = !open(day)
                ? List.<String>of()
                : calendar.districts().stream()
                        .filter(d -> day.areas().isEmpty() || planned(day, d.id()))
                        .map(CalendarService.District::name)
                        .toList();
        if (areas.isEmpty()) return new Availability("Brak aktywnych obszarów na dziś.", List.of());
        var policy = VisitRouting.load(db);
        var visits = VisitRouting.visits(
                db, now.minusMinutes(policy.gap()), date.atTime(hours.closes()).plusMinutes(policy.gap()));
        var windows = openings(now, hours, policy, visits);
        return new Availability(
                windows.isEmpty() ? "Brak wolnych okien na co najmniej 30 min." : String.join(", ", areas), windows);
    }

    /** Every district can book an open day. The plan decides about the price, not about the access. */
    static boolean open(CalendarService.Day day) {
        if (day.closedForHoliday()) return false;
        return (!day.overridden() && day.areas().isEmpty())
                || day.areas().stream().anyMatch(CalendarService.District::active);
    }

    private static boolean planned(CalendarService.Day day, long area) {
        return day.areas().stream().anyMatch(d -> d.id() == area && d.active());
    }

    /** We are in this district that day anyway: it is in the owner's plan or a confirmed visit is already there. */
    static boolean near(CalendarService.Day day, long area, List<VisitRouting.Visit> visits) {
        return open(day)
                && (planned(day, area)
                        || visits.stream()
                                .anyMatch(v -> v.area() != null
                                        && v.area() == area
                                        && v.start().toLocalDate().equals(day.date())));
    }

    // Same 30-minute start grid and visit buffers as the public booking form.
    static List<Opening> openings(LocalDateTime now, Hours hours, VisitRouting policy, List<VisitRouting.Visit> busy) {
        if (!hours.enabled()) return List.of();
        var open = now.toLocalDate().atTime(hours.opens());
        var close = now.toLocalDate().atTime(hours.closes()).minusMinutes(policy.pack());
        var result = new ArrayList<Opening>();
        var start = open;
        while (start.minusMinutes(policy.setup()).isBefore(open)
                || !start.minusMinutes(policy.setup()).isAfter(now)) start = start.plusMinutes(30);
        for (var visit : busy) {
            var end = visit.start().minusMinutes(policy.gap());
            if (end.isAfter(close)) break;
            if (!start.plusMinutes(30).isAfter(end)) result.add(new Opening(start.toLocalTime(), end.toLocalTime()));
            while (start.isBefore(visit.end().plusMinutes(policy.gap())) && start.isBefore(close))
                start = start.plusMinutes(30);
            if (!start.isBefore(close)) return result;
        }
        if (!start.plusMinutes(30).isAfter(close)) result.add(new Opening(start.toLocalTime(), close.toLocalTime()));
        return result;
    }
}
