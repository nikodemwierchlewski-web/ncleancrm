package pl.nclean.crm.records;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Suggestions use only explicitly recorded quantities from completed bookings. */
@Service
@Transactional(readOnly = true)
public class ActualUsageService {
    /** A visit item (i) without confirmed use: not filled in, without a price, or without a planned chemical. */
    public static final String MISSING = """
            (NOT i.actual_defined
                OR EXISTS(SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=i.booking_id
                    AND a.item_position=i.position AND a.amount IS NULL)
                OR EXISTS(SELECT 1 FROM booking_chemical c WHERE c.booking_id=i.booking_id
                    AND c.item_position=i.position AND c.quantity>0
                    AND NOT EXISTS(SELECT 1 FROM booking_actual_chemical a WHERE a.booking_id=c.booking_id
                        AND a.item_position=c.item_position AND a.chemical_id=c.chemical_id AND a.unit=c.unit)))""";

    public static final int MIN_SAMPLES = 5;
    private final JdbcTemplate db;
    private final ChemistryService chemistry;

    public ActualUsageService(JdbcTemplate db, ChemistryService chemistry) {
        this.db = db;
        this.chemistry = chemistry;
    }

    @Transactional
    public void zero(long booking, int position, long version, String actor) {
        lock();
        String before = snapshot(booking, position);
        replaceQuantities(booking, position, version, Map.of());
        db.update("""
                INSERT INTO booking_actual_chemical(booking_id,item_position,chemical_id,name,unit,quantity,unit_cost,
                    amount)
                SELECT booking_id,item_position,chemical_id,name,unit,0,unit_cost,0
                FROM booking_chemical
                WHERE booking_id=? AND item_position=?""", booking, position);
        db.update("""
                UPDATE booking_item
                SET actual_defined=TRUE,actual_no_chem=TRUE,actual_source='NONE'
                WHERE booking_id=? AND position=?""", booking, position);
        audit(booking, position, "ZERO", before, actor);
    }

    private void lock() {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
    }

    private String snapshot(long booking, int position) {
        return db.queryForList("""
                        SELECT jsonb_build_object('defined',actual_defined,'noChem',actual_no_chem,'version',actual_version,
                            'source',actual_source,'chemicals',
                            (SELECT COALESCE(jsonb_agg(to_jsonb(a) ORDER BY chemical_id),'[]') FROM booking_actual_chemical a
                            WHERE a.booking_id=i.booking_id AND a.item_position=i.position))::text
                        FROM booking_item i
                        WHERE booking_id=? AND position=?""", String.class, booking, position).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nieznana pozycja zlecenia."));
    }

    private void audit(long booking, int position, String action, String before, String actor) {
        db.update("""
                INSERT INTO chemical_usage_audit(booking_id,item_position,action,before_data,after_data,actor)
                VALUES (?,?,?,?::jsonb,?::jsonb,?)""", booking, position, action, before, snapshot(booking, position), actor);
    }

    public List<Map<String, Object>> history(long booking) {
        return db.queryForList("""
                SELECT a.created_at,a.actor,a.action,a.before_data->>'source' before_source,
                    a.after_data->>'source' after_source,
                    (SELECT string_agg(x->>'name'||': '||replace(trim_scale((x->>'quantity')::numeric)::text,'.',
                    ',')||' '||(x->>'unit')||' ('||COALESCE(replace(x->>'amount','.',',')||' zł','brak ceny')||')',', '
                    ORDER BY x->>'name') FROM jsonb_array_elements(a.before_data->'chemicals') x) before_usage,
                    (SELECT string_agg(x->>'name'||': '||replace(trim_scale((x->>'quantity')::numeric)::text,'.',
                    ',')||' '||(x->>'unit')||' ('||COALESCE(replace(x->>'amount','.',',')||' zł','brak ceny')||')',', '
                    ORDER BY x->>'name') FROM jsonb_array_elements(a.after_data->'chemicals') x) after_usage
                FROM chemical_usage_audit a
                WHERE booking_id=?
                ORDER BY a.id DESC
                LIMIT 50""", booking);
    }

    public record Suggestion(
            long serviceId,
            long chemicalId,
            String name,
            String unit,
            BigDecimal quantity,
            int samples,
            BigDecimal minimum,
            BigDecimal maximum,
            LocalDate lastDate) {}

    @Transactional
    public void record(long booking, int position, long version, Map<Long, BigDecimal> quantities, String actor) {
        lock();
        String before = snapshot(booking, position);
        replaceQuantities(booking, position, version, quantities);
        audit(booking, position, "MEASURED", before, actor);
    }

    private void replaceQuantities(long booking, int position, long version, Map<Long, BigDecimal> quantities) {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        var items = db.queryForList("""
                SELECT i.*,b.status
                FROM booking_item i
                JOIN booking b ON b.id=i.booking_id
                WHERE b.removed_at IS NULL AND i.booking_id=? AND i.position=? FOR UPDATE OF b,i""", booking, position);
        if (items.isEmpty()) throw new IllegalArgumentException("Nieznana pozycja zlecenia.");
        if (!"DONE".equals(items.get(0).get("status")))
            throw new IllegalArgumentException("Rzeczywiste zużycie zapisz po oznaczeniu zlecenia jako wykonane.");
        if (quantities == null || quantities.size() > 100)
            throw new IllegalArgumentException("Podaj do 100 pozycji rzeczywistego zużycia.");
        var materials = new HashMap<Long, ChemistryService.Material>();
        chemistry.materialsForBooking(booking).forEach(m -> materials.put(m.id(), m));
        var normalized = new LinkedHashMap<Long, BigDecimal>();
        for (var entry : quantities.entrySet()) {
            if (!materials.containsKey(entry.getKey()) || entry.getValue() == null)
                throw new IllegalArgumentException("Wybierz istniejący środek.");
            normalized.put(
                    entry.getKey(), ChemistryService.quantity(entry.getValue().toPlainString(), false));
        }
        CrmRecords.changed(db.update("""
                UPDATE booking_item
                SET actual_no_chem=FALSE,actual_source=CASE WHEN ? THEN 'MEASURED' ELSE 'UNKNOWN' END,actual_defined=?,
                    actual_version=actual_version+1
                WHERE booking_id=? AND position=? AND actual_version=?""", !normalized.isEmpty(), !normalized.isEmpty(), booking, position, version));
        var previous = new HashMap<Long, Map<String, Object>>();
        for (var row : db.queryForList(
                "SELECT * FROM booking_actual_chemical WHERE booking_id=? AND item_position=?", booking, position))
            previous.put(((Number) row.get("chemical_id")).longValue(), row);
        db.update("DELETE FROM booking_actual_chemical WHERE booking_id=? AND item_position=?", booking, position);
        for (var entry : normalized.entrySet()) {
            var material = materials.get(entry.getKey());
            var old = previous.get(material.id());
            var cost = old != null && material.unit().equals(old.get("unit")) && old.get("unit_cost") != null
                    ? (BigDecimal) old.get("unit_cost")
                    : material.unitCost();
            var amount = cost.multiply(entry.getValue()).setScale(2, RoundingMode.HALF_UP);
            if (amount.compareTo(new BigDecimal("999999999999.99")) > 0)
                throw new IllegalArgumentException("Koszt zużycia jest zbyt duży.");
            db.update(
                    """
                    INSERT INTO booking_actual_chemical(booking_id,item_position,chemical_id,name,unit,quantity,unit_cost,
                        amount)
                    VALUES (?,?,?,?,?,?,?,?)""",
                    booking,
                    position,
                    material.id(),
                    material.name(),
                    material.unit(),
                    entry.getValue(),
                    cost,
                    amount);
        }
    }

    /** An explicit choice while finishing a visit; an existing standard and past or planned bookings stay as they are. */
    @Transactional
    public void rememberAsStandard(long booking, int position) {
        lock();
        var row = db.queryForList("""
                        SELECT i.service_id,i.quantity,i.unit,i.actual_defined,s.unit service_unit,s.version,s.chemistry_defined
                        FROM booking_item i
                        JOIN service_definition s ON s.id=i.service_id
                        WHERE i.booking_id=? AND i.position=? AND s.removed_at IS NULL FOR UPDATE OF s""", booking, position).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Tej usługi nie ma już w cenniku. Odznacz zapamiętanie standardu."));
        if (Boolean.TRUE.equals(row.get("chemistry_defined")))
            throw new IllegalArgumentException(
                    "Ta usługa ma już standard chemii. Odznacz jego zapamiętanie; standard zmienisz w cenniku.");
        if (!row.get("unit").equals(row.get("service_unit")))
            throw new IllegalArgumentException(
                    "Jednostka usługi zmieniła się w cenniku. Odznacz zapamiętanie standardu.");
        if (!Boolean.TRUE.equals(row.get("actual_defined")))
            throw new IllegalArgumentException("Najpierw podaj zużycie chemii.");
        var quantities = new LinkedHashMap<Long, BigDecimal>();
        for (var used : db.queryForList("""
                SELECT chemical_id,quantity
                FROM booking_actual_chemical
                WHERE booking_id=? AND item_position=? AND quantity>0
                ORDER BY chemical_id""", booking, position)) {
            var perUnit = ((BigDecimal) used.get("quantity"))
                    .divide((BigDecimal) row.get("quantity"), 3, RoundingMode.HALF_UP);
            if (perUnit.signum() == 0)
                throw new IllegalArgumentException(
                        "Ilość na jedną jednostkę usługi jest zbyt mała na standard. Odznacz jego zapamiętanie.");
            quantities.put(((Number) used.get("chemical_id")).longValue(), perUnit);
        }
        chemistry.saveRecipe(
                ((Number) row.get("service_id")).longValue(),
                ((Number) row.get("version")).longValue(),
                true,
                quantities);
    }

    /** Copies immutable booking forecast prices, not today's catalogue prices. */
    @Transactional
    public void standard(long booking, int position, Long expectedVersion, boolean force, String actor) {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
        var row = db.queryForList("""
                        SELECT i.*,b.status
                        FROM booking_item i
                        JOIN booking b ON b.id=i.booking_id
                        WHERE b.id=? AND i.position=? AND b.removed_at IS NULL""", booking, position).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nieznana pozycja."));
        if (!"DONE".equals(row.get("status")))
            throw new IllegalArgumentException("Standard zużycia przyjmujemy po wykonaniu zlecenia.");
        if (expectedVersion != null && ((Number) row.get("actual_version")).longValue() != expectedVersion)
            throw new IllegalArgumentException("Zużycie zmieniło się w innym oknie.");
        if (!force && Boolean.TRUE.equals(row.get("actual_defined"))) return;
        if (!Boolean.TRUE.equals(row.get("forecast_defined"))) {
            if (force)
                throw new IllegalArgumentException("Brak standardu zapisanego w tym zleceniu. Podaj własne ilości.");
            return;
        }
        String before = snapshot(booking, position);
        db.update("DELETE FROM booking_actual_chemical WHERE booking_id=? AND item_position=?", booking, position);
        db.update("""
                INSERT INTO booking_actual_chemical(booking_id,item_position,chemical_id,name,unit,quantity,unit_cost,
                    amount)
                SELECT booking_id,item_position,chemical_id,name,unit,quantity,unit_cost,amount
                FROM booking_chemical
                WHERE booking_id=? AND item_position=?""", booking, position);
        db.update("""
                UPDATE booking_item
                SET actual_defined=TRUE,actual_no_chem=FALSE,actual_source='STANDARD',actual_version=actual_version+1
                WHERE booking_id=? AND position=?""", booking, position);
        audit(booking, position, "STANDARD", before, actor);
    }

    public Map<Long, List<Suggestion>> suggestions() {
        var materials = new HashMap<Long, ChemistryService.Material>();
        chemistry.materials().forEach(m -> materials.put(m.id(), m));
        // One observation per booking/service/chemical, including explicit zeros.
        var rows = db.queryForList("""
                SELECT b.id booking_id,i.service_id,a.chemical_id,a.unit,SUM(a.quantity) amount,
                    SUM(i.quantity) service_quantity,b.day
                FROM booking_actual_chemical a
                JOIN booking_item i ON i.booking_id=a.booking_id AND i.position=a.item_position
                JOIN booking b ON b.id=i.booking_id
                JOIN service_definition s ON s.id=i.service_id
                WHERE b.removed_at IS NULL AND b.status='DONE' AND i.actual_defined=TRUE
                    AND i.actual_source IN ('MEASURED','NONE') AND i.unit=s.unit
                GROUP BY b.id,i.service_id,a.chemical_id,a.unit,b.day""");
        record Key(long service, long chemical) {}
        record Sample(BigDecimal quantity, LocalDate day) {}
        var groups = new LinkedHashMap<Key, List<Sample>>();
        for (var row : rows) {
            long chemical = ((Number) row.get("chemical_id")).longValue();
            var material = materials.get(chemical);
            if (material == null || !material.unit().equals(row.get("unit"))) continue;
            var normalized = ((BigDecimal) row.get("amount"))
                    .divide((BigDecimal) row.get("service_quantity"), 12, RoundingMode.HALF_UP);
            var key = new Key(((Number) row.get("service_id")).longValue(), chemical);
            groups.computeIfAbsent(key, k -> new ArrayList<>())
                    .add(new Sample(normalized, ((java.sql.Date) row.get("day")).toLocalDate()));
        }
        var result = new LinkedHashMap<Long, List<Suggestion>>();
        for (var entry : groups.entrySet()) {
            var samples = entry.getValue();
            if (samples.size() < MIN_SAMPLES) continue;
            var values = samples.stream().map(Sample::quantity).sorted().toList();
            int size = values.size();
            var median = size % 2 == 1
                    ? values.get(size / 2)
                    : values.get(size / 2 - 1).add(values.get(size / 2)).divide(new BigDecimal("2"));
            var key = entry.getKey();
            var material = materials.get(key.chemical());
            var suggestion = new Suggestion(
                    key.service(),
                    key.chemical(),
                    material.name(),
                    material.unit(),
                    median.setScale(3, RoundingMode.HALF_UP),
                    size,
                    values.get(0).setScale(3, RoundingMode.HALF_UP),
                    values.get(size - 1).setScale(3, RoundingMode.HALF_UP),
                    samples.stream().map(Sample::day).max(LocalDate::compareTo).orElseThrow());
            result.computeIfAbsent(key.service(), k -> new ArrayList<>()).add(suggestion);
        }
        result.values()
                .forEach(list ->
                        list.sort(Comparator.comparing(Suggestion::name).thenComparingLong(Suggestion::chemicalId)));
        return result;
    }

    @Transactional
    public void apply(long service, long chemical, long version) {
        var suggestion = suggestions().getOrDefault(service, List.of()).stream()
                .filter(s -> s.chemicalId() == chemical)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Za mało potwierdzonych danych do propozycji."));
        var recipe = chemistry.recipes().get(service);
        if (recipe == null) throw new IllegalArgumentException("Nieznana usługa.");
        var quantities = new LinkedHashMap<>(recipe.quantities());
        quantities.put(chemical, suggestion.quantity());
        chemistry.saveRecipe(service, version, true, quantities);
    }
}
