package pl.nclean.crm.work;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.records.*;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.DecimalInput;
import pl.nclean.crm.shared.FormError;

@Service
@Transactional(readOnly = true)
public class DayReviewService {
    private final JdbcTemplate db;
    private final WorkService work;
    private final CrmRecords records;
    private final ActualUsageService actual;
    private final pl.nclean.crm.tycoon.AchievementService achievements;

    public DayReviewService(
            JdbcTemplate db,
            WorkService work,
            CrmRecords records,
            ActualUsageService actual,
            pl.nclean.crm.tycoon.AchievementService achievements) {
        this.db = db;
        this.work = work;
        this.records = records;
        this.actual = actual;
        this.achievements = achievements;
    }

    public record Review(
            LocalDate day,
            List<Map<String, Object>> orders,
            List<Map<String, Object>> moves,
            int complete,
            String fingerprint,
            boolean closed,
            boolean changed) {}

    public Review review(LocalDate day) {
        BusinessDates.period(day, "day");
        var orders = work.orders(day);
        int complete = 0;
        for (var order : orders) {
            var missing = new ArrayList<String>();
            if ("PLANNED".equals(order.get("status"))) missing.add("potwierdź, czy usługa się odbyła");
            if ("DONE".equals(order.get("status"))) {
                if (order.get("final_total") == null) missing.add("kwota końcowa");
                if (Boolean.TRUE.equals(order.get("missing_chem"))) missing.add("rzeczywista chemia");
                if (!Boolean.TRUE.equals(order.get("has_before"))
                        && ((String) order.get("photo_before_exception")).isBlank()) missing.add("zdjęcie przed");
                if (!Boolean.TRUE.equals(order.get("has_after"))
                        && ((String) order.get("photo_after_exception")).isBlank()) missing.add("zdjęcie po");
                if (((String) order.get("completion_note")).isBlank()
                        && !Boolean.TRUE.equals(order.get("completion_no_notes")))
                    missing.add("notatka po wykonaniu lub Bez uwag");
            }
            order.put("missing", missing);
            order.put("complete", missing.isEmpty());
            if (missing.isEmpty()) complete++;
        }
        var moves = db.queryForList("""
                SELECT m.*,b.customer_name,b.starts
                FROM booking_move m
                JOIN booking b ON b.id=m.booking_id
                WHERE b.removed_at IS NULL AND from_day=?
                ORDER BY m.id""", day);
        var fingerprint = fingerprint(day);
        var saved = db.queryForList("SELECT * FROM day_review WHERE day=?", day);
        boolean closed =
                !saved.isEmpty() && fingerprint.equals(saved.get(0).get("fingerprint")) && complete == orders.size();
        return new Review(day, orders, moves, complete, fingerprint, closed, !saved.isEmpty() && !closed);
    }
    // Frozen v1 field set: added metadata must not reopen days. Business-field changes need an explicit signature
    // migration.
    private static final String FINGERPRINT_SQL = """
        SELECT md5(jsonb_build_array(
          (SELECT COALESCE(jsonb_agg((SELECT jsonb_object_agg(k,v) FROM jsonb_each(to_jsonb(b)) e(k,v) WHERE k IN ('id','version','request_token','customer_id','day','starts','customer_name','phone','address','status','total','chemical_cost','final_total','work_minutes','timer_started','work_note','work_time_source','work_started_at','work_finished_at','review_reason','completion_note','completion_no_notes','photo_before_exception','photo_after_exception'))-'removed_at'-'historical'-'customer_type' ORDER BY id),'[]') FROM booking b WHERE b.removed_at IS NULL AND day=?),
          (SELECT COALESCE(jsonb_agg((SELECT jsonb_object_agg(k,v) FROM jsonb_each(to_jsonb(i)) e(k,v) WHERE k IN ('booking_id','position','service_id','name','unit','quantity','price','amount','suggested_price','forecast_defined','chemical_cost','actual_defined','actual_version','final_amount','work_minutes','actual_no_chem')) ORDER BY booking_id,position),'[]') FROM booking_item i WHERE booking_id IN (SELECT id FROM booking WHERE removed_at IS NULL AND day=?)),
          (SELECT COALESCE(jsonb_agg((SELECT jsonb_object_agg(k,v) FROM jsonb_each(to_jsonb(a)) e(k,v) WHERE k IN ('booking_id','item_position','chemical_id','name','unit','quantity','unit_cost','amount')) ORDER BY booking_id,item_position,chemical_id),'[]') FROM booking_actual_chemical a WHERE booking_id IN (SELECT id FROM booking WHERE removed_at IS NULL AND day=?)),
          (SELECT COALESCE(jsonb_agg(jsonb_build_object('id',p.id,'booking_id',p.booking_id,'stage',p.stage,'name',p.original_name,'time',p.captured_at) ORDER BY p.id),'[]') FROM booking_photo p WHERE booking_id IN (SELECT id FROM booking WHERE removed_at IS NULL AND day=?)),
          (SELECT COALESCE(jsonb_agg((SELECT jsonb_object_agg(k,v) FROM jsonb_each(to_jsonb(m)) e(k,v) WHERE k IN ('id','booking_id','from_day','to_day','reason','moved_at')) ORDER BY id),'[]') FROM booking_move m WHERE from_day=?)
        )::text)
        """;
    private static final String REGULAR_FINGERPRINT_SQL = FINGERPRINT_SQL
            .replace("b.removed_at IS NULL AND ", "NOT b.historical AND b.removed_at IS NULL AND ")
            .replace(
                    "FROM booking WHERE removed_at IS NULL AND ",
                    "FROM booking WHERE NOT historical AND removed_at IS NULL AND ")
            .replace(
                    "FROM booking_move m WHERE from_day=?",
                    "FROM booking_move m WHERE booking_id IN (SELECT id FROM booking WHERE NOT historical) AND from_day=?");
    /** Historical additions alone must not reopen reminders for previously closed ordinary work. */
    public boolean needsReminder(Review review) {
        if (review.closed() || review.orders().stream().allMatch(o -> Boolean.TRUE.equals(o.get("historical"))))
            return false;
        var saved = db.queryForList("SELECT fingerprint FROM day_review WHERE day=?", String.class, review.day());
        if (saved.isEmpty()) return true;
        String ordinary = db.queryForObject(
                REGULAR_FINGERPRINT_SQL,
                String.class,
                review.day(),
                review.day(),
                review.day(),
                review.day(),
                review.day());
        return !saved.get(0).equals(ordinary);
    }
    /** Removing personal data must not reopen days the owner has already closed. Runs in the caller's transaction. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void keepClosed(Collection<LocalDate> days, Runnable change) {
        var signatures = new HashMap<LocalDate, String>();
        for (var day : days)
            for (String sql : List.of(REGULAR_FINGERPRINT_SQL, FINGERPRINT_SQL))
                if (db.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM day_review WHERE day=? AND fingerprint=(" + sql + "))",
                        Boolean.class,
                        day,
                        day,
                        day,
                        day,
                        day,
                        day)) signatures.put(day, sql);
        change.run();
        signatures.forEach((day, sql) ->
                db.update("UPDATE day_review SET fingerprint=(" + sql + ") WHERE day=?", day, day, day, day, day, day));
    }

    private String fingerprint(LocalDate day) {
        return db.queryForObject(FINGERPRINT_SQL, String.class, day, day, day, day, day);
    }

    private static final String STILL_CLOSED_SQL =
            "SELECT ?=(" + FINGERPRINT_SQL + ") OR ?=(" + REGULAR_FINGERPRINT_SQL + ")";
    /** Every past working day with the number of its rows and the sum of the transactions that wrote them, so any change shows, also a deletion. */
    private static final String DAY_STATES_SQL = """
        SELECT d.day,r.fingerprint,format('%s %s:%s %s:%s %s:%s %s:%s %s:%s',r.fingerprint,d.n,d.x,i.n,i.x,a.n,a.x,p.n,p.x,m.n,m.x) state
        FROM (SELECT day,count(*) n,sum(xmin::text::bigint) x FROM booking WHERE day<? GROUP BY day HAVING bool_or(NOT historical AND removed_at IS NULL)) d
        LEFT JOIN day_review r ON r.day=d.day
        LEFT JOIN (SELECT b.day,count(*) n,sum(c.xmin::text::bigint) x FROM booking_item c JOIN booking b ON b.id=c.booking_id GROUP BY b.day) i ON i.day=d.day
        LEFT JOIN (SELECT b.day,count(*) n,sum(c.xmin::text::bigint) x FROM booking_actual_chemical c JOIN booking b ON b.id=c.booking_id GROUP BY b.day) a ON a.day=d.day
        LEFT JOIN (SELECT b.day,count(*) n,sum(c.xmin::text::bigint) x FROM booking_photo c JOIN booking b ON b.id=c.booking_id GROUP BY b.day) p ON p.day=d.day
        LEFT JOIN (SELECT from_day AS day,count(*) n,sum(xmin::text::bigint) x FROM booking_move GROUP BY from_day) m ON m.day=d.day
        ORDER BY d.day DESC
        """;
    /** The fingerprint of a whole history takes seconds and this runs on every screen, so a closed day is read again only after a change. */
    private final Map<LocalDate, String> confirmed = new java.util.concurrent.ConcurrentHashMap<>();
    /** Uses the same canonical fingerprint as closing a day; payments deliberately do not affect it. */
    public Optional<Review> latestOpenBefore(LocalDate day) {
        BusinessDates.period(day, "day");
        for (var row : db.queryForList(DAY_STATES_SQL, day)) {
            var past = ((java.sql.Date) row.get("day")).toLocalDate();
            var saved = (String) row.get("fingerprint");
            var state = (String) row.get("state");
            if (saved != null && state.equals(confirmed.get(past))) continue;
            if (saved == null
                    || !Boolean.TRUE.equals(db.queryForObject(
                            STILL_CLOSED_SQL,
                            Boolean.class,
                            saved,
                            past,
                            past,
                            past,
                            past,
                            past,
                            saved,
                            past,
                            past,
                            past,
                            past,
                            past))) return Optional.of(review(past));
            confirmed.put(past, state);
        }
        return Optional.empty();
    }

    @Transactional
    public void close(LocalDate day, String expected, String actor) {
        if (day.isAfter(BusinessDates.today()))
            throw new IllegalArgumentException("Dzień możesz zamknąć najwcześniej w dniu pracy.");
        // Prevent a new booking or photo/measurement write between validation and closure.
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        db.execute(
                "LOCK TABLE booking,booking_item,booking_actual_chemical,booking_photo,booking_move,day_review IN SHARE ROW EXCLUSIVE MODE");
        var review = review(day);
        if (!review.fingerprint.equals(expected))
            throw new IllegalArgumentException("Dane zmieniły się w innym oknie. Odśwież dzień i sprawdź zmiany.");
        if (review.complete != review.orders.size())
            throw new IllegalArgumentException("Uzupełnij: "
                    + review.orders.stream()
                            .filter(o -> !Boolean.TRUE.equals(o.get("complete")))
                            .map(o -> o.get("customer_name") + ": " + o.get("missing"))
                            .findFirst()
                            .orElse("brakujące dane"));
        db.update("""
                INSERT INTO day_review(day,fingerprint,closed_by)
                VALUES (?,?,?)
                ON CONFLICT(day) DO UPDATE SET fingerprint=EXCLUDED.fingerprint,closed_by=EXCLUDED.closed_by,
                    closed_at=CURRENT_TIMESTAMP""", day, expected, actor);
        achievements.dayClosed(day, review.orders.size());
    }

    @Transactional
    public void save(long id, LocalDate day, Map<String, String> p, String actor) {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        var b = db.queryForList("SELECT * FROM booking WHERE removed_at IS NULL AND id=? FOR UPDATE", id).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nieznane zlecenie."));
        long version = Long.parseLong(p.get("version"));
        if (((Number) b.get("version")).longValue() != version
                || !((java.sql.Date) b.get("day")).toLocalDate().equals(day))
            throw new IllegalArgumentException(
                    "Zlecenie zmieniło się w innym oknie. Zachowaj dane i odśwież widok przed korektą.");
        var outcome = p.getOrDefault("outcome", "");
        if (!Set.of("DONE", "CANCELLED", "MOVED", "UNKNOWN").contains(outcome))
            throw new IllegalArgumentException("Wybierz, czy zlecenie się odbyło.");
        if (outcome.equals("UNKNOWN") && !"PLANNED".equals(b.get("status")))
            throw new IllegalArgumentException("Aby przywrócić wizytę, wybierz zmianę statusu w szczegółach.");
        String note = limited(p.get("note"), 2000),
                before = limited(p.get("before_exception"), 300),
                after = limited(p.get("after_exception"), 300);
        boolean noNotes = p.containsKey("no_notes");
        if (noNotes && !note.isBlank()) throw new IllegalArgumentException("Wpisz notatkę albo wybierz Bez uwag.");
        String original = db.queryForObject(
                "SELECT to_jsonb(b)::text FROM booking b WHERE b.removed_at IS NULL AND id=?", String.class, id);
        if (outcome.equals("DONE")) {
            CrmRecords.validateCompletionDay(day);
            var measured = new ArrayList<WorkService.Measurement>();
            var zero = new ArrayList<int[]>();
            var standard = new ArrayList<int[]>();
            var remember = new ArrayList<Integer>();
            for (var item : records.items(id)) {
                int pos = ((Number) item.get("position")).intValue();
                String mode = p.getOrDefault("chem_" + pos, "KEEP");
                if (!Set.of("KEEP", "MEASURED", "ZERO", "STANDARD").contains(mode))
                    throw new IllegalArgumentException("Wybierz sposób potwierdzenia chemii.");
                if (p.containsKey("remember_" + pos) && (mode.equals("MEASURED") || mode.equals("ZERO")))
                    remember.add(pos);
                if (mode.equals("STANDARD")) standard.add(new int[] {pos});
                if (mode.equals("ZERO")) zero.add(new int[] {pos});
                if (mode.equals("MEASURED")) {
                    var values = new LinkedHashMap<Long, BigDecimal>();
                    String prefix = "usage_" + pos + "_";
                    p.forEach((key, value) -> {
                        if (key.startsWith(prefix) && !value.isBlank())
                            values.put(
                                    Long.parseLong(key.substring(prefix.length())),
                                    DecimalInput.parse(value, 3, new BigDecimal("99999999999.999"), false));
                    });
                    if (values.isEmpty())
                        throw new IllegalArgumentException("Podaj ilości albo wybierz Nie użyto chemii.");
                    measured.add(
                            new WorkService.Measurement(pos, Long.parseLong(p.get("actualVersion_" + pos)), values));
                }
            }
            if ("CANCELLED".equals(b.get("status")))
                throw new IllegalArgumentException("Przywróć anulowane zlecenie do planu w jego szczegółach.");
            // Preserve existing allocation and duration; no guessed distribution across services.
            var prices = new LinkedHashMap<Integer, BigDecimal>();
            var times = new LinkedHashMap<Integer, Integer>();
            for (var item : records.items(id)) {
                int pos = ((Number) item.get("position")).intValue();
                if (item.get("final_amount") != null) prices.put(pos, (BigDecimal) item.get("final_amount"));
                if (item.get("work_minutes") != null) times.put(pos, ((Number) item.get("work_minutes")).intValue());
            }
            if (p.containsKey("allocations")) {
                prices.clear();
                times.clear();
                for (var item : records.items(id)) {
                    int pos = ((Number) item.get("position")).intValue();
                    String amount = p.get("amount_" + pos), minutes = p.get("time_" + pos);
                    if (amount != null && !amount.isBlank()) prices.put(pos, WorkService.money(amount));
                    if (minutes != null && !minutes.isBlank()) times.put(pos, WorkService.minutes(minutes));
                }
            } else if (b.get("final_total") == null
                    || WorkService.money(p.get("final_total")).compareTo((BigDecimal) b.get("final_total")) != 0)
                prices.clear();
            work.complete(
                    id,
                    version,
                    p.get("final_total"),
                    b.get("timer_started") != null
                            ? null
                            : p.getOrDefault("minutes", Objects.toString(b.get("work_minutes"), "")),
                    note,
                    prices,
                    times,
                    measured,
                    actor,
                    java.util.stream.Stream.concat(zero.stream(), standard.stream())
                            .map(z -> z[0])
                            .collect(java.util.stream.Collectors.toSet()));
            for (var z : zero) actual.zero(id, z[0], Long.parseLong(p.get("actualVersion_" + z[0])), actor);
            for (var z : standard)
                actual.standard(id, z[0], Long.parseLong(p.get("actualVersion_" + z[0])), true, actor);
            for (int position : remember) actual.rememberAsStandard(id, position);
            db.update(
                    "UPDATE booking SET completion_no_notes=?,photo_before_exception=?,photo_after_exception=? WHERE id=?",
                    noNotes,
                    before,
                    after,
                    id);
        } else {
            var target = day;
            var starts = ((java.sql.Time) b.get("starts")).toLocalTime();
            if (outcome.equals("MOVED")) {
                target = LocalDate.parse(FormError.required(p, "new_day"));
                starts = LocalTime.parse(FormError.required(p, "new_starts"));
                if (target.equals(day) && starts.equals(((java.sql.Time) b.get("starts")).toLocalTime()))
                    throw new IllegalArgumentException("Wybierz inną godzinę lub dzień.");
                if (!target.equals(day))
                    db.update(
                            "INSERT INTO booking_move(booking_id,from_day,to_day,reason) VALUES (?,?,?,?)",
                            id,
                            day,
                            target,
                            limited(p.get("reason"), 300));
            }
            records.reschedule(id, version, target, starts, outcome.equals("CANCELLED") ? "CANCELLED" : "PLANNED");
            db.update("UPDATE booking SET review_reason=? WHERE id=?", limited(p.get("reason"), 300), id);
            if (!note.isBlank() || noNotes)
                db.update("UPDATE booking SET completion_note=?,completion_no_notes=? WHERE id=?", note, noNotes, id);
        }
        db.update("""
                INSERT INTO booking_audit(booking_id,before_data,after_data,actor)
                SELECT ?,?::jsonb,to_jsonb(b),?
                FROM booking b
                WHERE b.removed_at IS NULL AND id=?""", id, original, actor, id);
    }

    private static String limited(String value, int max) {
        String v = value == null ? "" : value.strip();
        if (v.length() > max) throw new IllegalArgumentException("Tekst przekracza limit " + max + " znaków.");
        return v;
    }
}
