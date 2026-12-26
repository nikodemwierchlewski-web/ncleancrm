package pl.nclean.crm.work;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.records.ActualUsageService;
import pl.nclean.crm.shared.DecimalInput;

@Service
@Transactional(readOnly = true)
public class WorkService {
    private final JdbcTemplate db;
    private final ActualUsageService actual;
    private final pl.nclean.crm.tycoon.AchievementService achievements;
    private final pl.nclean.crm.records.CompletionDefaults defaults;

    public WorkService(
            JdbcTemplate db,
            ActualUsageService actual,
            pl.nclean.crm.tycoon.AchievementService achievements,
            pl.nclean.crm.records.CompletionDefaults defaults) {
        this.defaults = defaults;
        this.db = db;
        this.actual = actual;
        this.achievements = achievements;
    }

    public static BigDecimal money(String value) {
        return DecimalInput.parse(value, 2, new BigDecimal("9999999999.99"), false);
    }

    public static Integer minutes(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            int n = Integer.parseInt(value);
            if (n < 0 || n > 10080) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Podaj czas od 0 do 10080 minut lub pozostaw brak danych.");
        }
    }

    private void guard() {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
    }

    private Map<String, Object> locked(long id, long version) {
        var b = db.queryForList("SELECT * FROM booking WHERE removed_at IS NULL AND id=? FOR UPDATE", id).stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
        if (((Number) b.get("version")).longValue() != version)
            throw new IllegalArgumentException(
                    "Zlecenie zmieniło się w innym oknie. Zachowano dane; odśwież przed ponowną edycją.");
        return b;
    }

    private String before(long id) {
        return db.queryForObject(
                "SELECT to_jsonb(b)::text FROM booking b WHERE b.removed_at IS NULL AND id=?", String.class, id);
    }

    private void audit(long id, String before, String actor) {
        db.update("""
                INSERT INTO booking_audit(booking_id,before_data,after_data,actor)
                SELECT ?,?::jsonb,to_jsonb(b),?
                FROM booking b
                WHERE b.removed_at IS NULL AND id=?""", id, before, actor, id);
    }

    private static long elapsedSeconds(Map<String, Object> b) {
        if (b.get("timer_started") == null) return 0;
        return Math.max(
                0,
                Math.min(
                        604801,
                        Duration.between(((java.sql.Timestamp) b.get("timer_started")).toInstant(), Instant.now())
                                .getSeconds()));
    }

    static long timerSeconds(Map<String, Object> b) {
        return ((Number) b.getOrDefault("timer_seconds", 0)).longValue() + elapsedSeconds(b);
    }

    private static int roundedMinutes(long seconds) {
        if (seconds > 604800)
            throw new IllegalArgumentException("Czas przekracza 7 dni. Popraw go ręcznie w panelu zakończenia.");
        return (int) ((seconds + 59) / 60);
    }

    /** The nearest day with planned visits, so that their customers can be reminded the evening before. */
    public record Ahead(LocalDate day, int visits, String label) {}
    /** Looks three days ahead: a free weekend must not hide Monday. */
    public Ahead ahead(LocalDate today) {
        return db
                .query(
                        """
                        SELECT day,count(*) visits
                        FROM booking
                        WHERE removed_at IS NULL AND status='PLANNED' AND day>? AND day<=?
                        GROUP BY day
                        ORDER BY day
                        LIMIT 1""",
                        (row, n) -> {
                            var day = row.getObject("day", LocalDate.class);
                            return new Ahead(day, row.getInt("visits"), label(day, today));
                        },
                        today,
                        today.plusDays(3))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private static String label(LocalDate day, LocalDate today) {
        if (day.equals(today.plusDays(1))) return "Jutro";
        String name = java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl"))
                .format(day);
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    }

    public Map<String, Object> order(long id) {
        return db.queryForList("""
                        SELECT b.*,(SELECT q.id FROM online_request q WHERE q.booking_id=b.id
                            AND q.photo IS NOT NULL) AS online_photo,CASE WHEN b.status='DONE' THEN COALESCE(b.final_total,b.total)
                            ELSE 0 END paid
                        FROM booking b
                        WHERE b.removed_at IS NULL AND id=?""", id).stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    public List<Map<String, Object>> orders(LocalDate date) {
        return db.queryForList("""
                SELECT b.*,EXISTS(SELECT 1 FROM booking_photo WHERE booking_id=b.id AND stage='BEFORE') AS has_before,
                    EXISTS(SELECT 1 FROM booking_photo WHERE booking_id=b.id AND stage='AFTER') AS has_after,CASE
                    WHEN b.status='DONE' THEN COALESCE(b.final_total,b.total) ELSE 0 END paid,
                    COALESCE((SELECT string_agg(name,', ' ORDER BY position) FROM booking_item WHERE booking_id=b.id),
                    '') service_label,EXISTS(SELECT 1 FROM booking_item i WHERE i.booking_id=b.id
                    AND (NOT actual_defined OR EXISTS(SELECT 1 FROM booking_actual_chemical a
                    WHERE a.booking_id=i.booking_id AND a.item_position=i.position AND a.amount IS NULL)
                    OR EXISTS(SELECT 1 FROM booking_chemical c WHERE c.booking_id=i.booking_id
                    AND c.item_position=i.position AND c.quantity>0
                    AND NOT EXISTS(SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=c.booking_id
                    AND a.item_position=c.item_position AND a.chemical_id=c.chemical_id AND a.unit=c.unit)))) missing_chem
                FROM booking b
                WHERE b.removed_at IS NULL AND day=?
                ORDER BY starts,id""", date);
    }

    public List<Map<String, Object>> payments(long id) {
        return db.queryForList("""
                SELECT p.*,EXISTS(SELECT 1 FROM booking_payment r WHERE r.reverses=p.id) reversed
                FROM booking_payment p
                WHERE booking_id=?
                ORDER BY id DESC""", id);
    }

    public Map<String, Object> active() {
        return db.queryForList("""
                        SELECT id,customer_name,timer_started
                        FROM booking
                        WHERE removed_at IS NULL AND timer_started IS NOT NULL""").stream().findFirst().orElse(Map.of());
    }

    public List<Map<String, Object>> chemistryHistory(long id) {
        return actual.history(id);
    }

    public List<Map<String, Object>> history(long id) {
        return db.queryForList("""
                SELECT created_at,after_data->>'status' status,after_data->>'final_total' final_total,
                    after_data->>'work_minutes' work_minutes
                FROM booking_audit
                WHERE booking_id=?
                ORDER BY id DESC
                LIMIT 20""", id);
    }

    @Transactional
    public void timer(long id, long version, boolean start, String actor) {
        guard();
        var b = locked(id, version);
        if (!"PLANNED".equals(b.get("status")))
            throw new IllegalArgumentException("Pomiar czasu dotyczy niezakończonego zlecenia.");
        String before = before(id);
        if (start) {
            if (!active().isEmpty()) throw new IllegalArgumentException("Najpierw zakończ aktywny pomiar czasu.");
            db.update("""
                    UPDATE booking
                    SET timer_seconds=CASE WHEN work_time_source='TIMER' THEN timer_seconds
                        WHEN work_time_source IN ('PHOTO','STANDARD') THEN 0 ELSE COALESCE(work_minutes,0)*60 END,
                        timer_started=CURRENT_TIMESTAMP,work_started_at=NULL,work_finished_at=NULL,work_minutes=CASE
                        WHEN work_time_source IN ('PHOTO','STANDARD') THEN NULL ELSE work_minutes END,work_time_source='TIMER',
                        version=version+1
                    WHERE id=?""", id);
        } else {
            if (b.get("timer_started") == null) throw new IllegalArgumentException("Pomiar nie jest uruchomiony.");
            long seconds = timerSeconds(b);
            int total = roundedMinutes(seconds);
            db.update("""
                    UPDATE booking
                    SET timer_seconds=?,work_minutes=?,work_time_source='TIMER',timer_started=NULL,version=version+1
                    WHERE id=?""", seconds, total, id);
        }

        db.update("UPDATE booking_item SET work_minutes=NULL WHERE booking_id=?", id);
        if (!start && db.queryForObject("SELECT count(*) FROM booking_item WHERE booking_id=?", Integer.class, id) == 1)
            db.update("""
                    UPDATE booking_item
                    SET work_minutes=(SELECT work_minutes FROM booking WHERE removed_at IS NULL AND id=?)
                    WHERE booking_id=?""", id, id);
        audit(id, before, actor);
    }

    public record Measurement(int position, long version, Map<Long, BigDecimal> values) {}

    @Transactional
    public void complete(
            long id,
            long version,
            String finalPrice,
            String duration,
            String note,
            Map<Integer, BigDecimal> allocations,
            Map<Integer, Integer> times,
            List<Measurement> measured,
            String actor) {
        complete(id, version, finalPrice, duration, note, allocations, times, measured, actor, Set.of());
    }

    @Transactional
    public void complete(
            long id,
            long version,
            String finalPrice,
            String duration,
            String note,
            Map<Integer, BigDecimal> allocations,
            Map<Integer, Integer> times,
            List<Measurement> measured,
            String actor,
            Set<Integer> skipStandards) {
        guard();
        var b = locked(id, version);
        pl.nclean.crm.records.CrmRecords.validateCompletionDay(((java.sql.Date) b.get("day")).toLocalDate());
        if ("CANCELLED".equals(b.get("status")))
            throw new IllegalArgumentException("Najpierw przywróć anulowane zlecenie do planu.");
        var price = money(finalPrice);
        Integer mins = minutes(duration);
        if (note == null || note.length() > 2000)
            throw new IllegalArgumentException("Notatka może mieć do 2000 znaków.");
        if (mins == null && b.get("timer_started") != null) mins = roundedMinutes(timerSeconds(b));
        if (mins != null && mins > 10080) throw new IllegalArgumentException("Sprawdź czas pracy.");
        boolean standardTime = false;
        if (mins == null
                && b.get("work_minutes") != null
                && Set.of("PHOTO", "TIMER").contains((String) b.get("work_time_source")))
            mins = ((Number) b.get("work_minutes")).intValue();
        if (mins == null) {
            mins = defaults.captureTime(id);
            standardTime = mins != null;
        }
        var items = db.queryForList("SELECT position FROM booking_item WHERE booking_id=? ORDER BY position", id);
        var positions = new HashSet<Integer>();
        items.forEach(i -> positions.add(((Number) i.get("position")).intValue()));
        if (items.size() == 1) {
            allocations = new LinkedHashMap<>(allocations);
            allocations.put(positions.iterator().next(), price);
            if (mins != null) {
                times = new LinkedHashMap<>(times);
                times.put(positions.iterator().next(), mins);
            }
        }
        if (!allocations.isEmpty()
                && (!allocations.keySet().equals(positions)
                        || allocations.values().stream().anyMatch(v -> v == null || v.signum() < 0 || v.scale() > 2)
                        || allocations.values().stream()
                                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                                        .compareTo(price)
                                != 0))
            throw new IllegalArgumentException(
                    "Podaj kwoty wszystkich pozycji sumujące się do ceny końcowej albo pozostaw cały podział pusty.");
        if (!times.isEmpty()
                && (!times.keySet().equals(positions)
                        || mins == null
                        || times.values().stream().anyMatch(v -> v == null || v < 0)
                        || times.values().stream().mapToInt(Integer::intValue).sum() != mins))
            throw new IllegalArgumentException(
                    "Czasy pozycji muszą sumować się do łącznego czasu. Możesz pozostawić cały podział pusty.");
        String timeSource = standardTime
                ? "STANDARD"
                : b.get("timer_started") != null
                        ? "TIMER"
                        : (Objects.equals(mins, b.get("work_minutes"))
                                ? (String) b.get("work_time_source")
                                : mins == null ? "UNKNOWN" : "MANUAL");
        long preciseSeconds = "TIMER".equals(timeSource)
                ? ((b.get("timer_started") != null && (duration == null || duration.isBlank()))
                        ? timerSeconds(b)
                        : Objects.equals(mins, b.get("work_minutes"))
                                ? ((Number) b.get("timer_seconds")).longValue()
                                : mins * 60L)
                : 0;
        String before = before(id);
        db.update("UPDATE booking SET timer_seconds=? WHERE id=?", preciseSeconds, id);
        if (!"PHOTO".equals(timeSource) && !Objects.equals(mins, b.get("work_minutes")))
            db.update("UPDATE booking SET work_started_at=NULL,work_finished_at=NULL WHERE id=?", id);
        db.update("UPDATE booking SET work_time_source=? WHERE id=?", timeSource, id);
        db.update("""
                UPDATE booking
                SET status='DONE',final_total=?,work_minutes=?,completion_note=?,completion_no_notes=CASE
                    WHEN ?='' THEN completion_no_notes ELSE FALSE END,timer_started=NULL,version=version+1
                WHERE id=?""", price, mins, note.strip(), note.strip(), id);
        db.update("UPDATE booking_item SET final_amount=NULL,work_minutes=NULL WHERE booking_id=?", id);
        for (var e : allocations.entrySet())
            db.update(
                    "UPDATE booking_item SET final_amount=? WHERE booking_id=? AND position=?",
                    e.getValue(),
                    id,
                    e.getKey());
        for (var e : times.entrySet())
            db.update(
                    "UPDATE booking_item SET work_minutes=? WHERE booking_id=? AND position=?",
                    e.getValue(),
                    id,
                    e.getKey());
        for (var m : measured) actual.record(id, m.position(), m.version(), m.values(), actor);
        for (var item : items) {
            int position = ((Number) item.get("position")).intValue();
            if (!skipStandards.contains(position)) actual.standard(id, position, null, false, actor);
        }
        audit(id, before, actor);
        achievements.performed(id);
    }
    /** Current settlement follows service status; legacy payment rows are read-only history. */
    public BigDecimal paid(long id) {
        return (BigDecimal) order(id).get("paid");
    }

    public record Finance(
            BigDecimal received,
            BigDecimal outstanding,
            int minutes,
            boolean timeComplete,
            BigDecimal perHour,
            BigDecimal remainingPerHour,
            int estimatedTimeBookings) {}

    public Finance finance(
            LocalDate start, LocalDate end, BigDecimal revenue, BigDecimal remaining, boolean costsComplete) {
        var cash = revenue(start, end, "actual");
        var due = BigDecimal.ZERO;
        int mins = db.queryForObject("""
                SELECT COALESCE(SUM(work_minutes),0)
                FROM booking
                WHERE removed_at IS NULL AND day BETWEEN ? AND ? AND status='DONE'""", Integer.class, start, end);
        boolean complete = db.queryForObject("""
                        SELECT count(*)
                        FROM booking
                        WHERE removed_at IS NULL AND day BETWEEN ? AND ? AND status='DONE'
                            AND (work_minutes IS NULL OR final_total IS NULL)""", Integer.class, start, end) == 0;
        return new Finance(
                cash,
                due,
                mins,
                complete,
                complete && mins > 0
                        ? revenue.multiply(new BigDecimal("60"))
                                .divide(BigDecimal.valueOf(mins), 2, RoundingMode.HALF_UP)
                        : null,
                complete && costsComplete && mins > 0
                        ? remaining
                                .multiply(new BigDecimal("60"))
                                .divide(BigDecimal.valueOf(mins), 2, RoundingMode.HALF_UP)
                        : null,
                db.queryForObject("""
                        SELECT count(*)
                        FROM booking
                        WHERE removed_at IS NULL AND day BETWEEN ? AND ? AND status='DONE' AND work_time_source='STANDARD'""", Integer.class, start, end));
    }

    public BigDecimal revenue(LocalDate start, LocalDate end, String mode) {
        return db.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN ?='actual' THEN COALESCE(final_total,total) ELSE total END),0)
                FROM booking
                WHERE removed_at IS NULL AND day BETWEEN ? AND ? AND status<>'CANCELLED' AND (?='plan' OR status='DONE')""", BigDecimal.class, mode, start, end, mode);
    }

    public boolean previousComplete(LocalDate start, LocalDate end) {
        return db.queryForObject("""
                        SELECT count(*)
                        FROM booking
                        WHERE removed_at IS NULL AND day BETWEEN ? AND ? AND status='DONE' AND final_total IS NULL""", Integer.class, start, end) == 0;
    }

    public List<Map<String, Object>> analytics(LocalDate start, LocalDate end) {
        var rows = db.queryForList("""
                SELECT i.service_id,i.unit,MIN(i.name) name,COUNT(DISTINCT b.id) samples,SUM(i.quantity) quantity,
                    COUNT(*) FILTER(WHERE i.final_amount IS NULL) missing_price,
                    COUNT(*) FILTER(WHERE i.work_minutes IS NULL) missing_time,SUM(i.final_amount) revenue,
                    SUM(i.work_minutes) minutes,SUM((SELECT COALESCE(SUM(a.amount),0) FROM booking_actual_chemical a
                    WHERE a.booking_id=i.booking_id AND a.item_position=i.position)) chemical_cost,
                    COUNT(*) FILTER(WHERE NOT i.actual_defined
                    OR EXISTS(SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=i.booking_id
                    AND a.item_position=i.position AND a.amount IS NULL)
                    OR EXISTS(SELECT 1 FROM booking_chemical c WHERE c.booking_id=i.booking_id
                    AND c.item_position=i.position AND c.quantity>0
                    AND NOT EXISTS(SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=c.booking_id
                    AND a.item_position=c.item_position AND a.chemical_id=c.chemical_id AND a.unit=c.unit))) missing_chem
                FROM booking_item i
                JOIN booking b ON b.id=i.booking_id
                WHERE b.removed_at IS NULL AND b.status='DONE' AND b.day BETWEEN ? AND ?
                GROUP BY i.service_id,i.unit
                ORDER BY name""", start, end);
        for (var row : rows) {
            boolean known = ((Number) row.get("missing_price")).intValue() == 0
                    && ((Number) row.get("missing_chem")).intValue() == 0;
            BigDecimal cost = (BigDecimal) row.get("chemical_cost");
            var net = known && cost != null ? ((BigDecimal) row.get("revenue")).subtract(cost) : null;
            row.put("net", net);
            int mins = row.get("minutes") == null ? 0 : ((Number) row.get("minutes")).intValue();
            row.put(
                    "per_hour",
                    net != null && ((Number) row.get("missing_time")).intValue() == 0 && mins > 0
                            ? net.multiply(new BigDecimal("60"))
                                    .divide(BigDecimal.valueOf(mins), 2, RoundingMode.HALF_UP)
                            : null);
        }
        return rows;
    }
}
