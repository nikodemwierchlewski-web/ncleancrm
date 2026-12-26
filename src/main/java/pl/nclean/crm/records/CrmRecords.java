package pl.nclean.crm.records;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.costs.EquipmentUsageService;
import pl.nclean.crm.persistence.RequestReplay;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.WroclawAreas;
import pl.nclean.crm.tycoon.AchievementService;

@Service
@Transactional(readOnly = true)
public class CrmRecords {
    private final JdbcTemplate db;
    private final CustomerRecords customers;
    private final BookingRecords bookings;
    private final ChemistryService chemistry;

    public CrmRecords(
            RequestReplay replay,
            JdbcTemplate db,
            ChemistryService chemistry,
            AchievementService achievements,
            EquipmentUsageService equipmentUsage) {
        this.db = db;
        this.customers = new CustomerRecords(db);
        this.chemistry = chemistry;
        this.bookings = new BookingRecords(db, customers, chemistry, replay, equipmentUsage, achievements);
    }

    public List<ChemistryService.Material> materials() {
        return chemistry.materials();
    }

    public List<ChemistryService.Material> materialsForBooking(long id) {
        return chemistry.materialsForBooking(id);
    }

    public Map<Long, ChemistryService.Recipe> recipes() {
        return chemistry.recipes();
    }

    public Map<Long, BigDecimal> standardCosts() {
        return chemistry.standardCosts();
    }

    public static void validateCompletionDay(LocalDate day) {
        if (day == null || day.isAfter(BusinessDates.today()))
            throw new IllegalArgumentException("Przyszła wizyta pozostaje zaplanowana. Najpierw popraw termin.");
    }

    public List<Map<String, Object>> customers(String query) {
        return customers.search(query);
    }

    public Map<String, Object> customer(long id) {
        return customers.one(id);
    }

    public Map<String, Object> booking(long id) {
        return db.queryForList("SELECT * FROM booking WHERE removed_at IS NULL AND id=?", id).stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    public List<Map<String, Object>> customerPage(String query, int page, boolean activeOnly) {
        return customers.page(query, page, activeOnly);
    }

    public List<Map<String, Object>> customersWithPhone(String value) {
        return customers.withPhone(value);
    }

    public List<Map<String, Object>> bookingPage(LocalDate day, Long customer, int page) {
        if (page < 0 || page > 100000) throw new IllegalArgumentException("Sprawdź numer strony.");
        return db.queryForList("""
                SELECT b.*,CASE WHEN b.status='DONE' THEN COALESCE(b.final_total,b.total) ELSE 0 END paid
                FROM booking b
                WHERE b.removed_at IS NULL AND (?::date IS NULL OR day=?) AND (?::bigint IS NULL OR customer_id=?)
                ORDER BY day DESC,starts,id DESC
                LIMIT 26 OFFSET ?""", day, day, customer, customer, page * 25);
    }

    public List<Map<String, Object>> bookingRows(String kind, List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        String table = switch (kind) {
            case "items" -> "booking_item";
            case "chemicals" -> "booking_chemical";
            case "actuals" -> "booking_actual_chemical";
            default -> throw new IllegalArgumentException();
        };
        return db.queryForList(
                "SELECT " + (kind.equals("chemicals") ? "t.*,i.name service_name" : "t.*") + " FROM " + table + " t "
                        + (kind.equals("chemicals")
                                ? "JOIN booking_item i ON i.booking_id=t.booking_id AND i.position=t.item_position "
                                : "")
                        + " WHERE t.booking_id IN (" + String.join(",", Collections.nCopies(ids.size(), "?"))
                        + ") ORDER BY t.booking_id,"
                        + (kind.equals("items") ? "t.position" : "t.item_position,t.chemical_id"),
                ids.toArray());
    }

    public List<Map<String, Object>> categories() {
        return db.queryForList("SELECT * FROM service_category WHERE removed_at IS NULL ORDER BY name,id");
    }

    public List<Map<String, Object>> removedCatalogue() {
        return db.queryForList("""
                SELECT 'category' kind,id,version,name
                FROM service_category
                WHERE removed_at IS NOT NULL
                UNION ALL SELECT 'service',id,version,name
                FROM service_definition
                WHERE removed_at IS NOT NULL
                UNION ALL SELECT 'chemical',id,version,name
                FROM chemical
                WHERE removed_at IS NOT NULL
                ORDER BY kind,name,id""");
    }

    public List<Map<String, Object>> removedBookings() {
        return db.queryForList(
                "SELECT * FROM booking WHERE removed_at IS NOT NULL ORDER BY removed_at DESC,id DESC LIMIT 200");
    }

    public List<Map<String, Object>> services() {
        return db.queryForList("""
                SELECT s.*,c.name category
                FROM service_definition s
                JOIN service_category c ON c.id=s.category_id
                WHERE s.removed_at IS NULL AND c.removed_at IS NULL
                ORDER BY c.name,s.name,s.id""");
    }
    /** Up to six services the owner really books, most frequent first. Offered before the full catalogue. */
    public List<Long> frequentServices() {
        return db.queryForList("""
                SELECT i.service_id
                FROM booking_item i
                JOIN booking b ON b.id=i.booking_id
                JOIN service_definition s ON s.id=i.service_id
                JOIN service_category c ON c.id=s.category_id
                WHERE b.removed_at IS NULL AND b.status<>'CANCELLED' AND b.day>=? AND s.active AND s.removed_at IS NULL
                    AND c.removed_at IS NULL
                GROUP BY i.service_id
                ORDER BY count(*) DESC,max(b.day) DESC,i.service_id
                LIMIT 6""", Long.class, BusinessDates.today().minusYears(1));
    }

    public List<Map<String, Object>> bookings(LocalDate day, Long customer) {
        return db.queryForList("""
                SELECT b.*,CASE WHEN b.status='DONE' THEN COALESCE(b.final_total,b.total) ELSE 0 END paid,
                    COALESCE((SELECT string_agg(name,', ' ORDER BY position) FROM booking_item WHERE booking_id=b.id),
                    '') service_label
                FROM booking b
                WHERE b.removed_at IS NULL AND (?::date IS NULL OR day=?) AND (?::bigint IS NULL OR customer_id=?)
                ORDER BY day DESC,starts,id DESC""", day, day, customer, customer);
    }

    public List<Map<String, Object>> monthBookings(YearMonth month) {
        return db.queryForList("""
                SELECT b.*, COALESCE((SELECT string_agg(i.name, ', ' ORDER BY i.position) FROM booking_item i
                    WHERE i.booking_id=b.id),'') service_label
                FROM booking b
                WHERE b.removed_at IS NULL AND day>=? AND day<?
                ORDER BY day,starts,id""", month.atDay(1), month.plusMonths(1).atDay(1));
    }

    public List<Map<String, Object>> monthItems(YearMonth month) {
        return db.queryForList("""
                SELECT i.*
                FROM booking_item i
                JOIN booking b ON b.id=i.booking_id
                WHERE b.removed_at IS NULL AND b.day>=? AND b.day<?
                ORDER BY i.booking_id,i.position""", month.atDay(1), month.plusMonths(1).atDay(1));
    }

    public List<Map<String, Object>> chemicals(long booking) {
        return db.queryForList("""
                SELECT c.*,i.name service_name
                FROM booking_chemical c
                JOIN booking_item i ON i.booking_id=c.booking_id AND i.position=c.item_position
                WHERE c.booking_id=?
                ORDER BY c.item_position,c.chemical_id""", booking);
    }

    public List<Map<String, Object>> monthChemicals(YearMonth month) {
        return db.queryForList("""
                SELECT c.*,i.name service_name
                FROM booking_chemical c
                JOIN booking_item i ON i.booking_id=c.booking_id AND i.position=c.item_position
                JOIN booking b ON b.id=c.booking_id
                WHERE b.removed_at IS NULL AND b.day>=? AND b.day<?
                ORDER BY c.booking_id,c.item_position,c.chemical_id""", month.atDay(1), month.plusMonths(1).atDay(1));
    }

    public List<Map<String, Object>> actuals(long booking) {
        return db.queryForList(
                "SELECT * FROM booking_actual_chemical WHERE booking_id=? ORDER BY item_position,chemical_id", booking);
    }

    public List<Map<String, Object>> monthActuals(YearMonth month) {
        return db.queryForList("""
                SELECT a.*
                FROM booking_actual_chemical a
                JOIN booking b ON b.id=a.booking_id
                WHERE b.removed_at IS NULL AND b.day>=? AND b.day<?
                ORDER BY a.booking_id,a.item_position,a.chemical_id""", month.atDay(1), month.plusMonths(1).atDay(1));
    }

    public Set<Integer> withoutStandard(long id) {
        return chemistry.withoutStandard(id);
    }

    public Map<String, BigDecimal> forecastHints(long id) {
        return forecastHints(chemicals(id));
    }

    public Map<String, BigDecimal> forecastHints(List<Map<String, Object>> forecasts) {
        var hints = new HashMap<String, BigDecimal>();
        for (var row : forecasts)
            hints.put(row.get("item_position") + ":" + row.get("chemical_id"), (BigDecimal) row.get("quantity"));
        return hints;
    }

    public Map<String, Map<Long, BigDecimal>> actualFields(
            Map<Long, List<Map<String, Object>>> lines,
            List<Map<String, Object>> forecasts,
            List<Map<String, Object>> actuals) {
        var result = new HashMap<String, Map<Long, BigDecimal>>();
        var units = new HashMap<Long, String>();
        chemistry.allMaterials().forEach(m -> units.put(m.id(), m.unit()));
        for (var entry : lines.entrySet())
            for (var item : entry.getValue()) {
                String key = entry.getKey() + ":" + item.get("position");
                var values = new LinkedHashMap<Long, BigDecimal>();
                var source = ((Number) item.get("actual_version")).longValue() == 0 ? forecasts : actuals;
                for (var row : source)
                    if (((Number) row.get("booking_id")).longValue() == entry.getKey()
                            && row.get("item_position").equals(item.get("position"))) {
                        long chemical = ((Number) row.get("chemical_id")).longValue();
                        if (Objects.equals(units.get(chemical), row.get("unit")))
                            values.put(chemical, (BigDecimal) row.get("quantity"));
                    }
                result.put(key, values);
            }
        return result;
    }

    public List<Map<String, Object>> items(long booking) {
        return db.queryForList("SELECT * FROM booking_item WHERE booking_id=? ORDER BY position", booking);
    }

    static String text(String v, int max, boolean required) {
        return RecordInput.text(v, max, required);
    }

    public static String phone(String value) {
        return RecordInput.phone(value);
    }

    static BigDecimal money(String value) {
        try {
            BigDecimal n = pl.nclean.crm.shared.DecimalInput.number(value).setScale(2, RoundingMode.UNNECESSARY);
            if (n.signum() < 0 || n.compareTo(new BigDecimal("9999999999.99")) > 0)
                throw new IllegalArgumentException();
            return n;
        } catch (Exception ex) {
            throw new IllegalArgumentException(
                    "Podaj cenę od 0 do 9999999999,99, z najwyżej dwoma miejscami po przecinku.");
        }
    }

    static void changed(int rows) {
        RecordInput.changed(rows);
    }

    @Transactional
    public long saveCustomer(
            Long id, long version, String name, String number, String address, String notes, boolean active) {
        return customers.save(id, version, name, number, address, notes, active);
    }

    @Transactional
    public long saveCustomerProfile(CustomerProfileCommand command) {
        return customers.saveProfile(command);
    }

    @Transactional
    public void category(Long id, String name) {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        name = text(name, 100, true);
        if (id == null) db.update("""
                    INSERT INTO service_category(name)
                    SELECT ?
                    WHERE NOT EXISTS (SELECT 1 FROM service_category WHERE removed_at IS NULL AND name=?)""", name, name);
        else
            changed(db.update(
                    "UPDATE service_category SET name=?,version=version+1 WHERE removed_at IS NULL AND id=?",
                    name,
                    id));
    }

    @Transactional
    public void service(
            Long id, long version, long category, String name, String unit, String price, int minutes, boolean active) {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        name = text(name, 120, true);
        unit = text(unit, 20, true);
        BigDecimal amount = money(price);
        if (minutes < 1
                || minutes > 1440
                || db.queryForObject(
                                "SELECT count(*) FROM service_category WHERE removed_at IS NULL AND id=?",
                                Integer.class,
                                category)
                        != 1) throw new IllegalArgumentException("Wybierz kategorię i czas od 1 do 1440 minut.");
        // A repeated click after a lost answer sends the same row again; it must not appear on the price list twice.
        if (id == null) db.update("""
      INSERT INTO service_definition(category_id,name,unit,price,minutes) SELECT ?,?,?,?,?
      WHERE NOT EXISTS (SELECT 1 FROM service_definition
          WHERE removed_at IS NULL AND active AND category_id=? AND name=? AND unit=? AND price=? AND minutes=?)
      """, category, name, unit, amount, minutes, category, name, unit, amount, minutes);
        else changed(db.update("""
                    UPDATE service_definition
                    SET category_id=?,name=?,unit=?,price=?,minutes=?,active=?,version=version+1
                    WHERE removed_at IS NULL AND id=? AND version=?""", category, name, unit, amount, minutes, active, id, version));
    }

    @Transactional
    public long book(NewBooking form) {
        return bookings.book(form);
    }

    private record ActiveDistrict(long id, String name) implements WroclawAreas.District {
        public boolean active() {
            return true;
        }
    }
    /** Active districts with the neighbourhood names that clearly point to them. */
    public List<WroclawAreas.Area> visitDistricts() {
        return WroclawAreas.options(db.query(
                "SELECT id,name FROM district WHERE active ORDER BY name",
                (row, n) -> new ActiveDistrict(row.getLong("id"), row.getString("name"))));
    }

    public static final class ScheduleConflict extends IllegalArgumentException {
        private final LocalDateTime suggestion;

        ScheduleConflict(String message, LocalDateTime suggestion) {
            super(message);
            this.suggestion = suggestion;
        }

        public Map<String, String> response() {
            return suggestion == null
                    ? Map.of("message", getMessage())
                    : Map.of("message", getMessage(), "suggestedStart", suggestion.toString());
        }
    }

    /** A visit brought back after removal must not land on one arranged in the meantime. The caller holds work_write_guard. */
    public void checkRestored(long id) {
        bookings.checkRestored(id);
    }

    @Transactional
    public void updateVisitContact(
            long id, long version, String address, String number, String note, String actor, Long district) {
        String visitPhone = number == null || number.isBlank() ? null : phone(number);
        String instructions = note == null ? null : text(note, 2000, true);
        String value = text(address, 240, true);
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        if (district != null
                && district != 0
                && !db.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM district WHERE id=? AND active)", Boolean.class, district))
            throw new IllegalArgumentException("Wybierz aktywną dzielnicę.");
        String before = db
                .queryForList(
                        "SELECT to_jsonb(b)::text FROM booking b WHERE id=? AND removed_at IS NULL FOR UPDATE",
                        String.class,
                        id)
                .stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
        changed(db.update("""
      UPDATE booking SET route_district_id=nullif(coalesce(?,route_district_id),0),address=?,phone=coalesce(?,phone),work_note=coalesce(?,work_note),version=version+1
      WHERE id=? AND version=? AND removed_at IS NULL
      """, district, value, visitPhone, instructions, id, version));
        db.update("""
                INSERT INTO booking_audit(booking_id,before_data,after_data,actor)
                SELECT id,?::jsonb,to_jsonb(b),?
                FROM booking b
                WHERE id=?""", before, actor, id);
    }

    @Transactional
    public void reschedule(long id, long version, LocalDate day, LocalTime starts, String status) {
        bookings.reschedule(id, version, day, starts, status);
    }
}
