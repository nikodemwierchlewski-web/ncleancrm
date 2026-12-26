package pl.nclean.crm.records;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import pl.nclean.crm.costs.EquipmentUsageService;
import pl.nclean.crm.persistence.RequestReplay;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.tycoon.AchievementService;

/** Taking a visit, moving it and keeping two visits from landing on the same hour. CrmRecords opens the transactions. */
final class BookingRecords {
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("10000");
    private static final long WEEK_IN_SECONDS = 604800;

    private final JdbcTemplate db;
    private final CustomerRecords customers;
    private final ChemistryService chemistry;
    private final RequestReplay replay;
    private final EquipmentUsageService equipmentUsage;
    private final AchievementService achievements;

    BookingRecords(
            JdbcTemplate db,
            CustomerRecords customers,
            ChemistryService chemistry,
            RequestReplay replay,
            EquipmentUsageService equipmentUsage,
            AchievementService achievements) {
        this.db = db;
        this.customers = customers;
        this.chemistry = chemistry;
        this.replay = replay;
        this.equipmentUsage = equipmentUsage;
        this.achievements = achievements;
    }

    /** One service of the visit with the price agreed today, which later changes of the price list do not touch. */
    private record Line(
            Map<String, Object> service,
            BigDecimal quantity,
            BigDecimal price,
            BigDecimal amount,
            ChemistryService.Quote quote) {
        BigDecimal workMinutes() {
            return quantity.multiply(BigDecimal.valueOf(((Number) service.get("minutes")).longValue()));
        }
    }

    private record Visitor(Long customer, String name, String phone, String type) {}

    long book(NewBooking form) {
        if (!possible(form.day()) || form.starts() == null || form.token() == null)
            throw new IllegalArgumentException("Wybierz poprawny dzień i godzinę.");
        lock();
        var historicalTotal = historicalTotal(form);
        String payload = replay.payload(payload(form, historicalTotal));
        var saved = db.queryForList("SELECT id,removed_at FROM booking WHERE request_token=?", form.token());
        if (!saved.isEmpty()) return repeated(form, payload, saved.get(0));

        if (form.historical() && !form.day().isBefore(BusinessDates.today()))
            throw new IllegalArgumentException("Wpis historyczny wymaga daty wcześniejszej niż dzisiaj.");
        String address = CrmRecords.text(form.address(), 240, !form.historical());
        String source = CustomerAcquisitionSource.normalize(form.source());
        String referral = source.equals("REFERRAL") ? CrmRecords.text(form.referral(), 200, false) : "";
        if (form.note() == null || form.note().isBlank())
            throw new IllegalArgumentException(
                    "Dodaj notatkę do zlecenia — wpisz ustalenia lub znane informacje o usłudze.");
        String note = CrmRecords.text(form.note(), 2000, true);
        var lines = lines(form);
        var visitor = visitor(form, address, source, referral);
        checkDistrict(form.routeDistrict());

        long id = insert(form, visitor, address, note, lines, historicalTotal);
        for (int position = 0; position < lines.size(); position++) insertLine(id, position, lines.get(position));
        if (historicalTotal != null && lines.size() == 1)
            db.update("UPDATE booking_item SET final_amount=? WHERE booking_id=?", historicalTotal, id);
        equipmentUsage.snapshotNewJob(id);
        if (!form.historical()) checkSchedule(id, form.day(), form.starts());
        replay.remember("BOOKING", form.token(), payload, id);
        return id;
    }

    private static boolean possible(LocalDate day) {
        return day != null && day.getYear() >= 2000 && day.getYear() <= 2100;
    }

    private void lock() {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
    }

    private static BigDecimal historicalTotal(NewBooking form) {
        if (form.historicalTotal() == null || form.historicalTotal().isBlank()) return null;
        var total = CrmRecords.money(form.historicalTotal());
        if (!form.historical())
            throw new IllegalArgumentException("Kwotę dawnej realizacji podaj wyłącznie w trybie historii.");
        return total;
    }

    /** Fields added later join only when they were filled in, so that a form sent before the update still matches. */
    private static List<Object> payload(NewBooking form, BigDecimal historicalTotal) {
        var payload = new ArrayList<Object>(Arrays.asList(
                form.day(),
                form.starts(),
                form.customer(),
                form.name(),
                form.phone(),
                form.address(),
                form.quantities(),
                form.prices(),
                form.forecasts(),
                form.source(),
                form.referral(),
                form.note(),
                form.historical(),
                form.type()));
        if (historicalTotal != null) payload.add(historicalTotal);
        if (form.routeDistrict() != null) payload.add(Map.of("routeDistrict", form.routeDistrict()));
        return payload;
    }

    private long repeated(NewBooking form, String payload, Map<String, Object> saved) {
        if (saved.get("removed_at") != null)
            throw new IllegalArgumentException(
                    "Zlecenie z tego formularza zostało usunięte. Przywróć je lub otwórz nowy formularz.");
        return replay.existing("BOOKING", form.token(), payload, ((Number) saved.get("id")).longValue());
    }

    private List<Line> lines(NewBooking form) {
        var quantities = form.quantities();
        if (quantities == null || quantities.isEmpty() || quantities.size() > 30)
            throw new IllegalArgumentException("Wybierz od 1 do 30 usług.");
        if (form.prices() == null
                || form.forecasts() == null
                || !quantities.keySet().containsAll(form.prices().keySet())
                || !quantities.keySet().containsAll(form.forecasts().keySet()))
            throw new IllegalArgumentException("Cena lub prognoza dotyczy niewybranej usługi.");
        var recipes = chemistry.recipes();
        var materials = chemistry.materials();
        var lines = new ArrayList<Line>();
        for (var chosen : quantities.entrySet()) {
            long id = chosen.getKey();
            var quantity = chosen.getValue();
            if (quantity == null
                    || quantity.signum() <= 0
                    || quantity.scale() > 2
                    || quantity.compareTo(MAX_QUANTITY) > 0)
                throw new IllegalArgumentException(
                        "Ilość musi być dodatnia, maksymalnie 10000 i dwa miejsca po przecinku.");
            var service = service(id);
            var price = agreedPrice(form, id, (BigDecimal) service.get("price"));
            var quote = chemistry.quote(id, quantity, form.forecasts().get(id), recipes, materials);
            lines.add(new Line(
                    service, quantity, price, price.multiply(quantity).setScale(2, RoundingMode.HALF_UP), quote));
        }
        return lines;
    }

    private Map<String, Object> service(long id) {
        return db.queryForList("""
                        SELECT s.*
                        FROM service_definition s
                        JOIN service_category c ON c.id=s.category_id
                        WHERE s.id=? AND s.active=TRUE AND s.removed_at IS NULL AND c.removed_at IS NULL""", id).stream()
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException("Usługa została wyłączona lub nie istnieje. Odśwież cennik."));
    }

    private static BigDecimal agreedPrice(NewBooking form, long service, BigDecimal listed) {
        if (!form.prices().containsKey(service)) return listed;
        var agreed = form.prices().get(service);
        if (agreed == null) throw new IllegalArgumentException("Podaj cenę uzgodnioną.");
        return CrmRecords.money(agreed.toPlainString());
    }

    /** The chosen customer, or a new file. A past job may stay without a customer. */
    private Visitor visitor(NewBooking form, String address, String source, String referral) {
        Long customer = form.customer();
        boolean created = customer == null;
        if (created && !form.historical()) {
            customer = customers.save(null, 0, form.name(), form.phone(), address, "", true);
            customers.setSource(customer, source, referral);
        }
        Map<String, Object> file = customer == null ? Map.of() : customers.active(customer);
        if (customer != null && form.type() != null) customers.confirmType(file, form.type(), created);
        String type = form.type() != null
                ? form.type().type().name()
                : Objects.toString(file.get("customer_type"), "UNKNOWN");
        String phone = blank(form.phone()) ? Objects.toString(file.get("phone"), "") : CrmRecords.phone(form.phone());
        return new Visitor(customer, visitorName(form, file, phone), phone, type);
    }

    private static String visitorName(NewBooking form, Map<String, Object> file, String phone) {
        if (!blank(form.name())) return CrmRecords.text(form.name(), 120, true);
        if (file.get("name") != null) return (String) file.get("name");
        return phone.isBlank() ? "Klient nieustalony" : phone;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private void checkDistrict(Long district) {
        if (district != null
                && !db.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM district WHERE id=? AND active)", Boolean.class, district))
            throw new IllegalArgumentException("Wybierz aktywną dzielnicę.");
    }

    private long insert(
            NewBooking form,
            Visitor visitor,
            String address,
            String note,
            List<Line> lines,
            BigDecimal historicalTotal) {
        var total = lines.stream().map(Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return db.queryForObject(
                """
                INSERT INTO booking(request_token,customer_id,day,starts,customer_name,phone,address,total,historical,status,
                    customer_type,work_note,route_district_id,chemical_cost,final_total)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                RETURNING id""",
                Long.class,
                form.token(),
                visitor.customer(),
                form.day(),
                form.starts(),
                visitor.name(),
                visitor.phone(),
                address,
                total,
                form.historical(),
                form.historical() ? "DONE" : "PLANNED",
                visitor.type(),
                note,
                form.routeDistrict(),
                chemicalCost(lines),
                historicalTotal);
    }

    /** Null means "not known": at least one service has no standard of chemicals yet. */
    private static BigDecimal chemicalCost(List<Line> lines) {
        var total = BigDecimal.ZERO;
        for (var line : lines) {
            if (!line.quote().defined()) return null;
            if (line.quote().cost() != null) total = total.add(line.quote().cost());
        }
        return total;
    }

    private void insertLine(long booking, int position, Line line) {
        var service = line.service();
        db.update(
                """
                INSERT INTO booking_item(booking_id,position,service_id,name,unit,quantity,price,amount,suggested_price,
                    forecast_defined,chemical_cost,standard_work_minutes,standard_time_origin,standard_time_captured_at)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,'BOOKING',CURRENT_TIMESTAMP)""",
                booking,
                position,
                service.get("id"),
                service.get("name"),
                service.get("unit"),
                line.quantity(),
                line.price(),
                line.amount(),
                service.get("price"),
                line.quote().defined(),
                line.quote().cost(),
                line.workMinutes());
        for (var usage : line.quote().usages())
            db.update(
                    """
                    INSERT INTO booking_chemical(booking_id,item_position,chemical_id,name,unit,quantity,unit_cost,amount)
                    VALUES (?,?,?,?,?,?,?,?)""",
                    booking,
                    position,
                    usage.chemicalId(),
                    usage.name(),
                    usage.unit(),
                    usage.quantity(),
                    usage.unitCost(),
                    usage.amount());
    }

    void reschedule(long id, long version, LocalDate day, LocalTime starts, String status) {
        if (!possible(day)
                || starts == null
                || status == null
                || !Set.of("PLANNED", "DONE", "CANCELLED").contains(status))
            throw new IllegalArgumentException("Niepoprawny termin lub status.");
        if (status.equals("DONE")) CrmRecords.validateCompletionDay(day);
        lock();
        var old = db.queryForList("""
                        SELECT to_jsonb(b)::text snapshot,b.timer_started,b.timer_seconds,b.day,b.starts,b.status,
                            b.work_time_source,b.historical
                        FROM booking b
                        WHERE b.removed_at IS NULL AND id=? FOR UPDATE""", id).stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (Boolean.TRUE.equals(old.get("historical")) && !day.isBefore(BusinessDates.today()))
            throw new IllegalArgumentException("Wpis historyczny musi pozostać w przeszłości.");
        boolean otherDay = !day.equals(((Date) old.get("day")).toLocalDate());
        boolean moved = otherDay || !starts.equals(((Time) old.get("starts")).toLocalTime());
        boolean timed = old.get("timer_started") != null;
        if (moved && timed)
            throw new IllegalArgumentException(
                    "Najpierw zatrzymaj pomiar czasu w szczegółach wizyty. Zapisany czas zostanie zachowany.");
        if (status.equals("PLANNED") && (moved || !"PLANNED".equals(old.get("status")))) checkSchedule(id, day, starts);
        boolean stopped = timed && !status.equals("PLANNED");
        if (stopped) stopTimer(id, old);
        CrmRecords.changed(db.update("""
                UPDATE booking
                SET day=?,starts=?,status=?,work_time_source=CASE WHEN timer_started IS NOT NULL THEN 'TIMER'
                    ELSE work_time_source END,timer_started=CASE WHEN ?<>'PLANNED' THEN NULL ELSE timer_started END,
                    version=version+1
                WHERE id=? AND version=?""", day, starts, status, status, id, version));
        boolean photoTimeLost = otherDay && "PHOTO".equals(old.get("work_time_source"));
        if (photoTimeLost) db.update("""
                    UPDATE booking
                    SET work_minutes=NULL,work_started_at=NULL,work_finished_at=NULL,work_time_source='UNKNOWN'
                    WHERE id=?""", id);
        if (photoTimeLost || stopped) resetLineTimes(id, stopped);
        db.update("""
                INSERT INTO booking_audit(booking_id,before_data,after_data,actor)
                SELECT ?,?::jsonb,to_jsonb(b),'OWNER'
                FROM booking b
                WHERE b.removed_at IS NULL AND id=?""", id, old.get("snapshot"), id);
        if (status.equals("DONE")) achievements.performed(id);
    }

    private void stopTimer(long id, Map<String, Object> visit) {
        var started = ((Timestamp) visit.get("timer_started")).toInstant();
        long seconds = ((Number) visit.get("timer_seconds")).longValue()
                + Math.max(0, Duration.between(started, Instant.now()).getSeconds());
        if (seconds > WEEK_IN_SECONDS)
            throw new IllegalArgumentException("Czas przekracza 7 dni. Popraw go w panelu zakończenia.");
        db.update("UPDATE booking SET timer_seconds=?,work_minutes=? WHERE id=?", seconds, (seconds + 59) / 60, id);
    }

    /** Times split between services no longer hold; a visit with one service takes the measured time whole. */
    private void resetLineTimes(long id, boolean measured) {
        db.update("UPDATE booking_item SET work_minutes=NULL WHERE booking_id=?", id);
        if (measured) db.update("""
                    UPDATE booking_item
                    SET work_minutes=(SELECT work_minutes FROM booking WHERE removed_at IS NULL AND id=?)
                    WHERE booking_id=? AND (SELECT count(*) FROM booking_item WHERE booking_id=?)=1""", id, id, id);
    }

    void checkRestored(long id) {
        var visit = db.queryForMap("SELECT day,starts,status,historical FROM booking WHERE id=?", id);
        if (!"PLANNED".equals(visit.get("status")) || Boolean.TRUE.equals(visit.get("historical"))) return;
        try {
            checkSchedule(id, ((Date) visit.get("day")).toLocalDate(), ((Time) visit.get("starts")).toLocalTime());
        } catch (CrmRecords.ScheduleConflict taken) {
            throw new IllegalArgumentException(
                    "Ten termin jest już zajęty przez inną wizytę. Przesuń ją albo dodaj usuniętą wizytę jako nową.");
        }
    }

    // The caller holds work_write_guard and the booking items already contain the quoted durations.
    private void checkSchedule(long id, LocalDate day, LocalTime starts) {
        if (day.isBefore(BusinessDates.today())) return;
        var requested = day.atTime(starts);
        var midnight = day.plusDays(1).atStartOfDay();
        var taken = db.queryForList("""
                WITH buffer AS (SELECT (travel+setup+pack)*interval '1 minute' AS gap FROM visit_routing)
                SELECT other.begins,other.ends,other.begins-gap AS blocked_from,other.ends+gap AS blocked_until,
                    extract(epoch FROM chosen.ends-chosen.begins) AS seconds
                FROM visit_window other
                JOIN visit_window chosen ON chosen.id=?
                CROSS JOIN buffer
                WHERE other.planned AND other.id<>chosen.id
                    AND other.begins-gap < ?::timestamp+(chosen.ends-chosen.begins)
                    AND other.ends+gap > ?::timestamp
                ORDER BY other.begins""", id, midnight, requested);
        if (taken.isEmpty()) return;
        long seconds = ((Number) taken.get(0).get("seconds")).longValue();
        var free = firstFree(taken, requested, seconds);
        if (free.equals(requested)) return;
        boolean sameDay = !free.plusSeconds(seconds).isAfter(midnight);
        boolean ahead = !free.isBefore(LocalDateTime.now(BusinessDates.WARSAW));
        throw new CrmRecords.ScheduleConflict(collision(taken.get(0)), sameDay && ahead ? free : null);
    }

    private static LocalDateTime firstFree(List<Map<String, Object>> taken, LocalDateTime wanted, long seconds) {
        var free = wanted;
        for (var visit : taken) {
            if (!time(visit, "blocked_from").isBefore(free.plusSeconds(seconds))) break;
            var until = time(visit, "blocked_until");
            if (until.isAfter(free)) free = until;
        }
        return free;
    }

    private static String collision(Map<String, Object> visit) {
        var hour = DateTimeFormatter.ofPattern("dd.MM HH:mm");
        boolean buffered = !visit.get("ends").equals(visit.get("blocked_until"));
        return "Kolizja z wizytą " + hour.format(time(visit, "begins")) + " – " + hour.format(time(visit, "ends"))
                + (buffered ? " (uwzględniono dojazd i sprzęt)" : "") + ". Wybierz inną godzinę.";
    }

    private static LocalDateTime time(Map<String, Object> row, String key) {
        return ((Timestamp) row.get(key)).toLocalDateTime();
    }
}
