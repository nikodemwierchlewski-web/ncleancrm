package pl.nclean.crm.context;

import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.regex.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import pl.nclean.crm.fuel.ReceiptService;
import pl.nclean.crm.records.CustomerAcquisitionSource;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.PhoneNumber;
import pl.nclean.crm.shared.SearchText;

@Service
@Transactional(readOnly = true)
public class ContextService {
    private final JdbcTemplate db;
    private final ReceiptService images;

    public ContextService(JdbcTemplate db, ReceiptService images) {
        this.db = db;
        this.images = images;
    }

    public static final Map<String, String> SOURCES = CustomerAcquisitionSource.LABELS;

    public static String source(String value) {
        return CustomerAcquisitionSource.normalize(value);
    }

    public static Optional<LocalDateTime> filenameTime(String filename) {
        if (filename == null) return Optional.empty();
        var m = Pattern.compile(
                        "^(?:IMG_|PXL_)?(\\d{8})[_-](\\d{6})(?:[._-].*)?\\.[A-Za-z0-9]+$", Pattern.CASE_INSENSITIVE)
                .matcher(filename);
        if (m.matches())
            try {
                return Optional.of(LocalDateTime.parse(
                        m.group(1) + m.group(2),
                        DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withResolverStyle(ResolverStyle.STRICT)));
            } catch (DateTimeException ignored) {
            }
        m = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})[_ ](\\d{2})[-.](\\d{2})[-.](\\d{2})\\.[A-Za-z0-9]+$")
                .matcher(filename);
        if (m.matches())
            try {
                return Optional.of(
                        LocalDateTime.parse(m.group(1) + "T" + m.group(2) + ":" + m.group(3) + ":" + m.group(4)));
            } catch (DateTimeException ignored) {
            }
        return Optional.empty();
    }

    public List<Map<String, Object>> photos(long booking) {
        return db.queryForList("""
                SELECT id,stage,original_name,captured_at
                FROM booking_photo
                WHERE booking_id=?
                ORDER BY stage DESC,captured_at NULLS LAST,created_at,id""", booking);
    }

    public record PhotoTime(LocalDateTime start, LocalDateTime end, Long minutes, String message) {}

    public PhotoTime time(long booking) {
        var rows = photos(booking);
        LocalDateTime start = null, end = null;
        boolean unknown = false;
        for (var row : rows) {
            if (row.get("captured_at") == null) {
                unknown = true;
                continue;
            }
            var t = ((java.sql.Timestamp) row.get("captured_at")).toLocalDateTime();
            if ("BEFORE".equals(row.get("stage")) && (start == null || t.isBefore(start))) start = t;
            if ("AFTER".equals(row.get("stage")) && (end == null || t.isAfter(end))) end = t;
        }
        if (unknown)
            return new PhotoTime(
                    start, end, null, "Nie rozpoznano czasu części zdjęć. Ustaw czas ręcznie w wykonaniu.");
        if (start == null || end == null)
            return new PhotoTime(start, end, null, "Dodaj zdjęcia Przed i Po z datą i godziną w nazwie.");
        var date = db.queryForObject(
                        "SELECT day FROM booking WHERE removed_at IS NULL AND id=?", java.sql.Date.class, booking)
                .toLocalDate();
        long seconds = seconds(start, end);
        if (!start.toLocalDate().equals(date) || seconds < 0 || seconds > 86400)
            return new PhotoTime(
                    start, end, null, "Daty zdjęć są sprzeczne z wizytą lub kolejnością. Ustaw czas ręcznie.");
        return new PhotoTime(start, end, (seconds + 59) / 60, "Czas ze zdjęć — możesz poprawić go ręcznie.");
    }

    private static long seconds(LocalDateTime start, LocalDateTime end) {
        var zone = ZoneId.of("Europe/Warsaw");
        if (zone.getRules().getValidOffsets(start).size() != 1
                || zone.getRules().getValidOffsets(end).size() != 1) return -1;
        return Duration.between(start.atZone(zone).toInstant(), end.atZone(zone).toInstant())
                .getSeconds();
    }

    @Transactional
    public long manualTime(long booking, long version, LocalDateTime start, LocalDateTime end, String actor) {
        var b = lock(booking);
        if (((Number) b.get("version")).longValue() != version)
            throw new IllegalArgumentException("Zlecenie zmieniło się. Odśwież formularz.");
        long seconds = seconds(start, end);
        if (seconds < 0
                || seconds > 604800
                || !start.toLocalDate().equals(((java.sql.Date) b.get("day")).toLocalDate())
                || b.get("timer_started") != null)
            throw new IllegalArgumentException(
                    "Sprawdź kolejność/datę godzin i zatrzymaj aktywny timer. Niejednoznaczne godziny zmiany czasu wymagają minut w wykonaniu.");
        int minutes = (int) ((seconds + 59) / 60);
        String before = db.queryForObject(
                "SELECT to_jsonb(b)::text FROM booking b WHERE b.removed_at IS NULL AND id=?", String.class, booking);
        db.update("""
                UPDATE booking
                SET work_started_at=?,work_finished_at=?,work_minutes=?,work_time_source='MANUAL',version=version+1
                WHERE id=?""", start, end, minutes, booking);
        db.update("UPDATE booking_item SET work_minutes=NULL WHERE booking_id=?", booking);
        if (db.queryForObject("SELECT count(*) FROM booking_item WHERE booking_id=?", Integer.class, booking) == 1)
            db.update("UPDATE booking_item SET work_minutes=? WHERE booking_id=?", minutes, booking);
        db.update("""
                INSERT INTO booking_audit(booking_id,before_data,after_data,actor)
                SELECT ?,?::jsonb,to_jsonb(b),?
                FROM booking b
                WHERE b.removed_at IS NULL AND id=?""", booking, before, actor, booking);
        return version + 1;
    }

    private Map<String, Object> lock(long booking) {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        return db.queryForList("SELECT * FROM booking WHERE removed_at IS NULL AND id=? FOR UPDATE", booking).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nieznane zlecenie."));
    }

    private void recalculate(long booking, String actor) {
        var b = lock(booking);
        if (!Set.of("UNKNOWN", "PHOTO", "STANDARD").contains((String) b.get("work_time_source"))
                || b.get("timer_started") != null) {
            db.update("UPDATE booking SET version=version+1 WHERE id=?", booking);
            return;
        }
        var t = time(booking);
        if ("STANDARD".equals(b.get("work_time_source")) && t.minutes() == null) {
            db.update("UPDATE booking SET version=version+1 WHERE id=?", booking);
            return;
        }
        String before = db.queryForObject(
                "SELECT to_jsonb(b)::text FROM booking b WHERE b.removed_at IS NULL AND id=?", String.class, booking);
        db.update(
                """
                UPDATE booking
                SET work_minutes=?,work_started_at=?,work_finished_at=?,work_time_source=?,version=version+1
                WHERE id=?""",
                t.minutes(),
                t.minutes() == null ? null : t.start(),
                t.minutes() == null ? null : t.end(),
                t.minutes() == null ? "UNKNOWN" : "PHOTO",
                booking);
        db.update("UPDATE booking_item SET work_minutes=NULL WHERE booking_id=?", booking);
        if (t.minutes() != null
                && db.queryForObject("SELECT count(*) FROM booking_item WHERE booking_id=?", Integer.class, booking)
                        == 1)
            db.update("UPDATE booking_item SET work_minutes=? WHERE booking_id=?", t.minutes(), booking);
        db.update("""
                INSERT INTO booking_audit(booking_id,before_data,after_data,actor)
                SELECT ?,?::jsonb,to_jsonb(b),?
                FROM booking b
                WHERE b.removed_at IS NULL AND id=?""", booking, before, actor, booking);
    }

    @Transactional
    public UUID upload(long booking, String stage, UUID token, MultipartFile file, String actor, long version) {
        if (!Set.of("BEFORE", "AFTER").contains(stage)) throw new IllegalArgumentException("Wybierz Przed lub Po.");
        byte[] bytes = images.normalize(file);
        var locked = lock(booking);
        var replay = db.queryForList("SELECT id,booking_id,stage FROM booking_photo WHERE request_token=?", token);
        if (!replay.isEmpty()) {
            if (((Number) replay.get(0).get("booking_id")).longValue() != booking
                    || !stage.equals(replay.get(0).get("stage")))
                throw new IllegalArgumentException(
                        "Zdjęcie zostało już zapisane w innym etapie lub wizycie. Odśwież widok.");
            return (UUID) replay.get(0).get("id");
        }
        if (((Number) locked.get("version")).longValue() != version)
            throw new IllegalArgumentException(
                    "Zlecenie zmieniło się. Zachowaj formularz i odśwież przed dodaniem zdjęć.");
        if (db.queryForObject("SELECT count(*) FROM booking_photo WHERE booking_id=?", Integer.class, booking) >= 40)
            throw new IllegalArgumentException("Maksymalnie 40 zdjęć na zlecenie.");
        String name = Optional.ofNullable(file.getOriginalFilename())
                .orElse("zdjęcie")
                .replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        if (name.length() > 180) throw new IllegalArgumentException("Nazwa zdjęcia może mieć do 180 znaków.");
        UUID id = UUID.randomUUID();
        db.update("""
                INSERT INTO booking_photo(id,request_token,booking_id,stage,original_name,captured_at,image)
                VALUES (?,?,?,?,?,?,?)""", id, token, booking, stage, name, filenameTime(name).orElse(null), bytes);
        recalculate(booking, actor);
        return id;
    }

    public long version(long booking) {
        return db.queryForObject("SELECT version FROM booking WHERE removed_at IS NULL AND id=?", Long.class, booking);
    }

    public byte[] image(UUID id) {
        return db.query("SELECT image FROM booking_photo WHERE id=?", (r, n) -> r.getBytes(1), id).stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    @Transactional
    public void delete(long booking, UUID id, String actor) {
        lock(booking);
        if (db.update("DELETE FROM booking_photo WHERE id=? AND booking_id=?", id, booking) != 1)
            throw new IllegalArgumentException("Zdjęcie nie istnieje.");
        recalculate(booking, actor);
    }

    public record Result(String type, long id, String title, String detail) {}

    private static final pl.nclean.crm.ui.PolishText TEXT = new pl.nclean.crm.ui.PolishText();

    public List<Result> search(String value) {
        String q = value == null ? "" : value.strip();
        if (q.length() < 2) return List.of();
        if (q.length() > 120) q = q.substring(0, 120);
        String phone = PhoneNumber.fragment(q).replace("+", "");
        String words = SearchText.words(q);
        var result = new ArrayList<Result>();
        db.query(
                "SELECT id,name,phone,address FROM crm_customer WHERE erased_at IS NULL AND ("
                        + SearchText.matches("name||' '||address")
                        + " OR (?<>'' AND position(? in regexp_replace(phone,'[^0-9]','','g'))>0)) ORDER BY name,id LIMIT 15",
                r -> {
                    result.add(new Result(
                            "customer",
                            r.getLong("id"),
                            r.getString("name"),
                            TEXT.phone(r.getString("phone")) + " · " + r.getString("address")));
                },
                words,
                phone,
                phone);
        db.query(
                "SELECT id,day,customer_name,address FROM booking WHERE removed_at IS NULL AND ("
                        + SearchText.matches("customer_name||' '||address")
                        + " OR (?<>'' AND position(? in regexp_replace(phone,'[^0-9]','','g'))>0)) ORDER BY day DESC,starts LIMIT 20",
                r -> {
                    result.add(new Result(
                            "order",
                            r.getLong("id"),
                            r.getString("customer_name"),
                            TEXT.date(r.getDate("day")) + " · " + r.getString("address")));
                },
                words,
                phone,
                phone);
        return result;
    }

    public List<Map<String, Object>> contacts(long customer) {
        return db.queryForList(
                "SELECT * FROM customer_contact WHERE customer_id=? ORDER BY id DESC LIMIT 30", customer);
    }

    public static final Map<String, String> OUTCOMES = Map.of(
            "CONTACT",
            "Rozmowa",
            "INTERESTED",
            "Zainteresowanie",
            "NO_ANSWER",
            "Brak odpowiedzi",
            "DECLINED",
            "Rezygnacja na teraz",
            "SNOOZE",
            "Odłożono przypomnienie",
            "PAUSE",
            "Wstrzymano kontakt",
            "RESUME",
            "Wznowiono przypomnienia");

    private static final String DUE = """
        FROM callback_schedule c WHERE c.due<=? AND NOT EXISTS (
            SELECT 1 FROM booking b WHERE b.customer_id=c.id AND b.status='PLANNED'
            AND b.removed_at IS NULL AND b.day>=?)
        """;
    public static final int CALLBACKS_ON_PAGE = 25;

    public List<Map<String, Object>> callbacks(int page) {
        if (page < 0 || page > 100000) throw new IllegalArgumentException("Sprawdź numer strony.");
        var today = BusinessDates.today();
        return db.queryForList(
                "SELECT c.* " + DUE + " ORDER BY c.due,c.name,c.id LIMIT ? OFFSET ?",
                today,
                today,
                CALLBACKS_ON_PAGE,
                page * CALLBACKS_ON_PAGE);
    }
    /** Trzy najpilniejsze; „total” w każdym wierszu to liczba wszystkich. */
    public List<Map<String, Object>> priorityCallbacks() {
        var today = BusinessDates.today();
        var rows = db.queryForList(
                "SELECT c.*,count(*) OVER() total " + DUE + " ORDER BY c.due,c.name,c.id LIMIT 3", today, today);
        for (var row : rows) {
            row.put("token", UUID.randomUUID());
            row.put("overdue", ((java.sql.Date) row.get("due")).toLocalDate().isBefore(today));
        }
        return rows;
    }

    public int dueCount() {
        var today = BusinessDates.today();
        return db.queryForObject("SELECT count(*) " + DUE, Integer.class, today, today);
    }

    public List<Map<String, Object>> intervals() {
        return db.queryForList("""
            SELECT s.id,s.name,s.callback_months FROM service_definition s
            JOIN service_category g ON g.id=s.category_id
            WHERE s.active AND s.removed_at IS NULL AND g.removed_at IS NULL ORDER BY g.name,s.name,s.id
            """);
    }

    @Transactional
    public void interval(long service, int previous, int months) {
        if (months < 1 || months > 60) throw new IllegalArgumentException("Wybierz od 1 do 60 miesięcy.");
        if (db.update("""
            UPDATE service_definition SET callback_months=? WHERE id=? AND callback_months=?
            AND active AND removed_at IS NULL
            """, months, service, previous) != 1)
            throw new IllegalArgumentException("Ustawienia zmieniły się. Odśwież listę.");
    }

    @Transactional
    public void contact(long customer, long version, UUID token, LocalDate next, String note) {
        contact(customer, version, token, next, note, "CONTACT");
    }

    @Transactional
    public void contact(long customer, long version, UUID token, LocalDate next, String note, String outcome) {
        var today = BusinessDates.today();
        if (!OUTCOMES.containsKey(outcome) || note == null || note.length() > 1000 || token == null)
            throw new IllegalArgumentException("Sprawdź wynik kontaktu i długość notatki.");
        boolean pause = outcome.equals("PAUSE"), resume = outcome.equals("RESUME");
        if (pause || resume) next = null;
        else if (next == null || !next.isAfter(today) || next.getYear() > 2100)
            throw new IllegalArgumentException("Wybierz przyszłą datę kontaktu.");
        db.queryForList("SELECT id FROM crm_customer WHERE id=? FOR UPDATE", customer);
        var replay = db.queryForList(
                "SELECT customer_id,outcome,next_on FROM customer_contact WHERE request_token=?", token);
        if (!replay.isEmpty()) {
            var old = replay.get(0);
            if (!Objects.equals(old.get("customer_id"), customer)
                    || !outcome.equals(old.get("outcome"))
                    || !Objects.equals(old.get("next_on"), next == null ? null : java.sql.Date.valueOf(next)))
                throw new IllegalArgumentException("Ten formularz już zapisano. Odśwież kartę klienta.");
            return;
        }
        boolean attempted = !pause && !resume && !outcome.equals("SNOOZE");
        if (db.update("""
            UPDATE crm_customer SET last_contact=CASE WHEN ? THEN ? ELSE last_contact END,
                contact_due=?,callback_set_on=?,callbacks_paused=?,version=version+1
            WHERE id=? AND version=? AND active AND callbacks_paused=?
            """, attempted, today, next, today, pause, customer, version, resume) != 1)
            throw new IllegalArgumentException("Kartoteka uległa zmianie. Odśwież ją przed zapisem.");
        db.update("""
            INSERT INTO customer_contact(request_token,customer_id,contacted_on,next_on,note,outcome)
            VALUES(?,?,?,?,?,?)
            """, token, customer, today, next, note.strip(), outcome);
    }
}
