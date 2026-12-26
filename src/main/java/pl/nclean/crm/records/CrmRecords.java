package pl.nclean.crm.records;

import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.persistence.RequestReplay;
import pl.nclean.crm.shared.BusinessDates;

@Service
@Transactional(readOnly = true)
public class CrmRecords {
    private final JdbcTemplate db;
    private final CustomerRecords customers;
    private final RequestReplay replay;
    private final ChemistryService chemistry;
    private final pl.nclean.crm.costs.EquipmentUsageService equipmentUsage;
    private final pl.nclean.crm.tycoon.AchievementService achievements;

    public CrmRecords(
            RequestReplay replay,
            JdbcTemplate db,
            ChemistryService chemistry,
            pl.nclean.crm.tycoon.AchievementService achievements,
            pl.nclean.crm.costs.EquipmentUsageService equipmentUsage) {
        this.replay = replay;
        this.equipmentUsage = equipmentUsage;
        this.db = db;
        this.customers = new CustomerRecords(db);
        this.chemistry = chemistry;
        this.achievements = achievements;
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
    public long book(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String number,
            String address,
            Map<Long, BigDecimal> quantities) {
        return book(token, day, starts, customer, name, number, address, quantities, Map.of(), Map.of());
    }

    @Transactional
    public long book(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String number,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts) {
        return book(
                token, day, starts, customer, name, number, address, quantities, prices, forecasts, "UNKNOWN", "", "");
    }

    @Transactional
    public long book(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String number,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts,
            String source,
            String referral,
            String note) {
        return book(
                token,
                day,
                starts,
                customer,
                name,
                number,
                address,
                quantities,
                prices,
                forecasts,
                source,
                referral,
                note,
                false);
    }

    @Transactional
    public long book(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String number,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts,
            String source,
            String referral,
            String note,
            boolean historical) {
        return book(
                token,
                day,
                starts,
                customer,
                name,
                number,
                address,
                quantities,
                prices,
                forecasts,
                source,
                referral,
                note,
                historical,
                null);
    }

    @Transactional
    public long book(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String number,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts,
            String source,
            String referral,
            String note,
            boolean historical,
            CustomerType.Choice typeChoice) {
        return book(
                token,
                day,
                starts,
                customer,
                name,
                number,
                address,
                quantities,
                prices,
                forecasts,
                source,
                referral,
                note,
                historical,
                typeChoice,
                null);
    }

    @Transactional
    public long book(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String number,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts,
            String source,
            String referral,
            String note,
            boolean historical,
            CustomerType.Choice typeChoice,
            String historicalFinal) {
        return book(
                token,
                day,
                starts,
                customer,
                name,
                number,
                address,
                quantities,
                prices,
                forecasts,
                source,
                referral,
                note,
                historical,
                typeChoice,
                historicalFinal,
                null);
    }

    @Transactional
    public long book(
            UUID token,
            LocalDate day,
            LocalTime starts,
            Long customer,
            String name,
            String number,
            String address,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> prices,
            Map<Long, ChemistryService.Forecast> forecasts,
            String source,
            String referral,
            String note,
            boolean historical,
            CustomerType.Choice typeChoice,
            String historicalFinal,
            Long routeDistrict) {
        if (day == null || day.getYear() < 2000 || day.getYear() > 2100 || starts == null || token == null)
            throw new IllegalArgumentException("Wybierz poprawny dzień i godzinę.");
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        BigDecimal finalAmount = historicalFinal == null || historicalFinal.isBlank() ? null : money(historicalFinal);
        if (finalAmount != null && !historical)
            throw new IllegalArgumentException("Kwotę dawnej realizacji podaj wyłącznie w trybie historii.");
        var payload = new ArrayList<Object>(Arrays.asList(
                day,
                starts,
                customer,
                name,
                number,
                address,
                quantities,
                prices,
                forecasts,
                source,
                referral,
                note,
                historical,
                typeChoice));
        if (finalAmount != null)
            payload.add(finalAmount); // Preserve exact retries from the previous version when no historical price was
        // supplied.
        if (routeDistrict != null) payload.add(Map.of("routeDistrict", routeDistrict));
        String requestPayload = replay.payload(payload);
        var existing = db.queryForList("SELECT id,removed_at FROM booking WHERE request_token=?", token);
        if (!existing.isEmpty()) {
            if (existing.get(0).get("removed_at") != null)
                throw new IllegalArgumentException(
                        "Zlecenie z tego formularza zostało usunięte. Przywróć je lub otwórz nowy formularz.");
            return replay.existing(
                    "BOOKING", token, requestPayload, ((Number) existing.get(0).get("id")).longValue());
        }
        if (historical && !day.isBefore(BusinessDates.today()))
            throw new IllegalArgumentException("Wpis historyczny wymaga daty wcześniejszej niż dzisiaj.");
        address = text(address, 240, !historical);
        source = CustomerAcquisitionSource.normalize(source);
        referral = source.equals("REFERRAL") ? text(referral, 200, false) : "";
        if (note == null || note.isBlank())
            throw new IllegalArgumentException(
                    "Dodaj notatkę do zlecenia — wpisz ustalenia lub znane informacje o usłudze.");
        note = text(note, 2000, true);
        if (quantities == null || quantities.isEmpty() || quantities.size() > 30)
            throw new IllegalArgumentException("Wybierz od 1 do 30 usług.");
        if (prices == null
                || forecasts == null
                || !quantities.keySet().containsAll(prices.keySet())
                || !quantities.keySet().containsAll(forecasts.keySet()))
            throw new IllegalArgumentException("Cena lub prognoza dotyczy niewybranej usługi.");
        var quotes = new ArrayList<ChemistryService.Quote>();
        boolean allDefined = true;
        BigDecimal chemistryTotal = BigDecimal.ZERO;
        var lines = new ArrayList<Map<String, Object>>();
        BigDecimal total = BigDecimal.ZERO;
        for (var entry : quantities.entrySet()) {
            BigDecimal qty = entry.getValue();
            if (qty == null || qty.signum() <= 0 || qty.scale() > 2 || qty.compareTo(new BigDecimal("10000")) > 0)
                throw new IllegalArgumentException(
                        "Ilość musi być dodatnia, maksymalnie 10000 i dwa miejsca po przecinku.");
            var found = db.queryForList("""
                    SELECT s.*
                    FROM service_definition s
                    JOIN service_category c ON c.id=s.category_id
                    WHERE s.id=? AND s.active=TRUE AND s.removed_at IS NULL AND c.removed_at IS NULL""", entry.getKey());
            if (found.isEmpty())
                throw new IllegalArgumentException("Usługa została wyłączona lub nie istnieje. Odśwież cennik.");
            var line = new LinkedHashMap<>(found.get(0));
            line.put("suggested_price", line.get("price"));
            if (prices.containsKey(entry.getKey())) {
                if (prices.get(entry.getKey()) == null) throw new IllegalArgumentException("Podaj cenę uzgodnioną.");
                line.put("price", money(prices.get(entry.getKey()).toPlainString()));
            }
            var quote = chemistry.quote(entry.getKey(), qty, forecasts.get(entry.getKey()));
            quotes.add(quote);
            allDefined &= quote.defined();
            if (quote.cost() != null) chemistryTotal = chemistryTotal.add(quote.cost());
            BigDecimal amount = ((BigDecimal) line.get("price")).multiply(qty).setScale(2, RoundingMode.HALF_UP);
            line.put("quantity", qty);
            line.put("amount", amount);
            lines.add(line);
            total = total.add(amount);
        }
        boolean newCustomer = customer == null;
        Map<String, Object> person = Map.of();
        if (customer == null && !historical) {
            customer = customers.save(null, 0, name, number, address, "", true);
            customers.setSource(customer, source, referral);
        }
        if (customer != null) person = customers.active(customer);
        String visitType = Objects.toString(person.get("customer_type"), "UNKNOWN");
        if (typeChoice != null) {
            visitType = typeChoice.type().name();
            if (customer != null) customers.confirmType(person, typeChoice, newCustomer);
        }
        String visitName = name == null || name.isBlank()
                ? Objects.toString(person.get("name"), "Klient nieustalony")
                : text(name, 120, true);
        String visitPhone =
                number == null || number.isBlank() ? Objects.toString(person.get("phone"), "") : phone(number);
        if ((name == null || name.isBlank()) && person.get("name") == null && !visitPhone.isBlank())
            visitName = visitPhone;
        long id = db.queryForObject(
                """
                INSERT INTO booking(request_token,customer_id,day,starts,customer_name,phone,address,total,historical,
                    status,customer_type)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                RETURNING id""",
                Long.class,
                token,
                customer,
                day,
                starts,
                visitName,
                visitPhone,
                address,
                total,
                historical,
                historical ? "DONE" : "PLANNED",
                visitType);
        if (routeDistrict != null
                && !db.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM district WHERE id=? AND active)", Boolean.class, routeDistrict))
            throw new IllegalArgumentException("Wybierz aktywną dzielnicę.");
        db.update("UPDATE booking SET work_note=?,route_district_id=? WHERE id=?", note, routeDistrict, id);
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            var quote = quotes.get(i);
            db.update(
                    """
                    INSERT INTO booking_item(booking_id,position,service_id,name,unit,quantity,price,amount,suggested_price,
                        forecast_defined,chemical_cost)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?)""",
                    id,
                    i,
                    line.get("id"),
                    line.get("name"),
                    line.get("unit"),
                    line.get("quantity"),
                    line.get("price"),
                    line.get("amount"),
                    line.get("suggested_price"),
                    quote.defined(),
                    quote.cost());
            db.update(
                    """
                    UPDATE booking_item
                    SET standard_work_minutes=?,standard_time_origin='BOOKING',standard_time_captured_at=CURRENT_TIMESTAMP
                    WHERE booking_id=? AND position=?""",
                    ((BigDecimal) line.get("quantity"))
                            .multiply(BigDecimal.valueOf(((Number) line.get("minutes")).longValue())),
                    id,
                    i);
            for (var usage : quote.usages())
                db.update(
                        """
                        INSERT INTO booking_chemical(booking_id,item_position,chemical_id,name,unit,quantity,unit_cost,amount)
                        VALUES (?,?,?,?,?,?,?,?)""",
                        id,
                        i,
                        usage.chemicalId(),
                        usage.name(),
                        usage.unit(),
                        usage.quantity(),
                        usage.unitCost(),
                        usage.amount());
        }
        db.update("UPDATE booking SET chemical_cost=? WHERE id=?", allDefined ? chemistryTotal : null, id);
        if (finalAmount != null) {
            db.update("UPDATE booking SET final_total=? WHERE id=?", finalAmount, id);
            if (lines.size() == 1)
                db.update("UPDATE booking_item SET final_amount=? WHERE booking_id=?", finalAmount, id);
        }
        equipmentUsage.snapshotNewJob(id);
        if (!historical) checkSchedule(id, day, starts);
        replay.remember("BOOKING", token, requestPayload, id);
        return id;
    }

    private record ActiveDistrict(long id, String name) implements pl.nclean.crm.shared.WroclawAreas.District {
        public boolean active() {
            return true;
        }
    }
    /** Active districts with the neighbourhood names that clearly point to them. */
    public List<pl.nclean.crm.shared.WroclawAreas.Area> visitDistricts() {
        return pl.nclean.crm.shared.WroclawAreas.options(db.query(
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
        var visit = db.queryForMap("SELECT day,starts,status,historical FROM booking WHERE id=?", id);
        if (!"PLANNED".equals(visit.get("status")) || Boolean.TRUE.equals(visit.get("historical"))) return;
        try {
            checkSchedule(
                    id,
                    ((java.sql.Date) visit.get("day")).toLocalDate(),
                    ((java.sql.Time) visit.get("starts")).toLocalTime());
        } catch (ScheduleConflict taken) {
            throw new IllegalArgumentException(
                    "Ten termin jest już zajęty przez inną wizytę. Przesuń ją albo dodaj usuniętą wizytę jako nową.");
        }
    }

    // The caller holds work_write_guard and the booking items already contain the quoted durations.
    private void checkSchedule(long id, LocalDate day, LocalTime starts) {
        if (day.isBefore(BusinessDates.today())) return;
        var conflict = db.queryForList("""
      WITH buffer AS (SELECT (travel+setup+pack)*interval '1 minute' AS gap FROM visit_routing)
      SELECT other.begins,other.ends,other.begins-gap AS blocked_from,other.ends+gap AS blocked_until,
             extract(epoch FROM chosen.ends-chosen.begins) AS seconds
      FROM visit_window other JOIN visit_window chosen ON chosen.id=? CROSS JOIN buffer
      WHERE other.planned AND other.id<>chosen.id
        AND other.begins-gap < ?::timestamp+(chosen.ends-chosen.begins)
        AND other.ends+gap > ?::timestamp
      ORDER BY other.begins
      """, id, day.plusDays(1).atStartOfDay(), day.atTime(starts));
        if (!conflict.isEmpty()) {
            long seconds = ((Number) conflict.get(0).get("seconds")).longValue();
            LocalDateTime requested = day.atTime(starts), candidate = requested;
            for (var row : conflict) {
                var begins = ((java.sql.Timestamp) row.get("blocked_from")).toLocalDateTime();
                if (!begins.isBefore(candidate.plusSeconds(seconds))) break;
                var ends = ((java.sql.Timestamp) row.get("blocked_until")).toLocalDateTime();
                if (ends.isAfter(candidate)) candidate = ends;
            }
            if (candidate.equals(requested)) return;
            if (candidate.plusSeconds(seconds).isAfter(day.plusDays(1).atStartOfDay())
                    || candidate.isBefore(LocalDateTime.now(BusinessDates.WARSAW))) candidate = null;
            var slot = conflict.get(0);
            var format = java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm");
            var from = ((java.sql.Timestamp) slot.get("begins")).toLocalDateTime();
            var until = ((java.sql.Timestamp) slot.get("ends")).toLocalDateTime();
            throw new ScheduleConflict(
                    "Kolizja z wizytą " + format.format(from) + " – "
                            + format.format(until)
                            + (slot.get("ends").equals(slot.get("blocked_until"))
                                    ? ""
                                    : " (uwzględniono dojazd i sprzęt)")
                            + ". Wybierz inną godzinę.",
                    candidate);
        }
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
        if (day == null
                || day.getYear() < 2000
                || day.getYear() > 2100
                || starts == null
                || status == null
                || !Set.of("PLANNED", "DONE", "CANCELLED").contains(status))
            throw new IllegalArgumentException("Niepoprawny termin lub status.");
        if ("DONE".equals(status)) validateCompletionDay(day);
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        var before = db.queryForList("""
                SELECT to_jsonb(b)::text snapshot,b.timer_started,b.timer_seconds,b.day,b.starts,b.status,
                    b.work_time_source,b.historical
                FROM booking b
                WHERE b.removed_at IS NULL AND id=? FOR UPDATE""", id);
        if (before.isEmpty())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND);
        if (Boolean.TRUE.equals(before.get(0).get("historical")) && !day.isBefore(BusinessDates.today()))
            throw new IllegalArgumentException("Wpis historyczny musi pozostać w przeszłości.");
        var old = before.get(0);
        boolean moved = !day.equals(((java.sql.Date) old.get("day")).toLocalDate())
                || !starts.equals(((java.sql.Time) old.get("starts")).toLocalTime());
        if (moved && old.get("timer_started") != null) {
            throw new IllegalArgumentException(
                    "Najpierw zatrzymaj pomiar czasu w szczegółach wizyty. Zapisany czas zostanie zachowany.");
        }
        if ("PLANNED".equals(status) && (moved || !"PLANNED".equals(old.get("status")))) {
            checkSchedule(id, day, starts);
        }
        boolean stopped = before.get(0).get("timer_started") != null && !status.equals("PLANNED");
        if (stopped) {
            long seconds = ((Number) before.get(0).get("timer_seconds")).longValue()
                    + Math.max(
                            0,
                            Duration.between(
                                            ((java.sql.Timestamp) before.get(0).get("timer_started")).toInstant(),
                                            Instant.now())
                                    .getSeconds());
            if (seconds > 604800)
                throw new IllegalArgumentException("Czas przekracza 7 dni. Popraw go w panelu zakończenia.");
            db.update("UPDATE booking SET timer_seconds=?,work_minutes=? WHERE id=?", seconds, (seconds + 59) / 60, id);
        }
        changed(db.update("""
                UPDATE booking
                SET day=?,starts=?,status=?,work_time_source=CASE WHEN timer_started IS NOT NULL THEN 'TIMER'
                    ELSE work_time_source END,timer_started=CASE WHEN ?<>'PLANNED' THEN NULL ELSE timer_started END,
                    version=version+1
                WHERE id=? AND version=?""", day, starts, status, status, id, version));
        boolean photoMoved = "PHOTO".equals(before.get(0).get("work_time_source"))
                && !((java.sql.Date) before.get(0).get("day")).toLocalDate().equals(day);
        if (photoMoved) db.update("""
                    UPDATE booking
                    SET work_minutes=NULL,work_started_at=NULL,work_finished_at=NULL,work_time_source='UNKNOWN'
                    WHERE id=?""", id);
        if (photoMoved || stopped) {
            db.update("UPDATE booking_item SET work_minutes=NULL WHERE booking_id=?", id);
            if (stopped
                    && db.queryForObject("SELECT count(*) FROM booking_item WHERE booking_id=?", Integer.class, id)
                            == 1) db.update("""
                        UPDATE booking_item
                        SET work_minutes=(SELECT work_minutes FROM booking WHERE removed_at IS NULL AND id=?)
                        WHERE booking_id=?""", id, id);
        }
        db.update("""
                INSERT INTO booking_audit(booking_id,before_data,after_data,actor)
                SELECT ?,?::jsonb,to_jsonb(b),'OWNER'
                FROM booking b
                WHERE b.removed_at IS NULL AND id=?""", id, before.get(0).get("snapshot"), id);
        if (status.equals("DONE")) achievements.performed(id);
    }
}
