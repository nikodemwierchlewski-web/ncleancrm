package pl.nclean.crm.fuel;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.persistence.RequestReplay;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.DecimalInput;
import pl.nclean.crm.ui.PolishText;

@Service
@Transactional(readOnly = true)
public class FuelJournalService {
    private static final PolishText TEXT = new PolishText();
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private final JdbcTemplate db;
    private final RequestReplay replay;

    public FuelJournalService(RequestReplay replay, JdbcTemplate db) {
        this.replay = replay;
        this.db = db;
    }

    public static BigDecimal decimal(String value, int scale, String max, boolean optional) {
        return DecimalInput.parse(value, scale, new BigDecimal(max), optional);
    }

    public static BigDecimal rounded(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal n(Map<String, Object> row, String key) {
        return (BigDecimal) row.get(key);
    }

    private static LocalDate day(Map<String, Object> row) {
        return ((java.sql.Date) row.get("day")).toLocalDate();
    }

    private void lock() {
        db.queryForObject("SELECT id FROM fuel_write_guard WHERE id=1 FOR UPDATE", Integer.class);
    }

    private static void changed(int rows) {
        if (rows != 1)
            throw new IllegalArgumentException(
                    "Dane zmieniły się w innym oknie. Zachowano formularz; odśwież go przed kolejnym zapisem.");
    }

    static void fuel(String type) {
        if (type == null || !Set.of("PETROL", "DIESEL", "LPG").contains(type))
            throw new IllegalArgumentException("Wybierz rodzaj paliwa.");
    }
    /** Cumulative confirmed meter only; daily generator durations are not cumulative readings. */
    public Map<String, Object> equipmentMeter(String target, LocalDate at) {
        BusinessDates.period(at, "day");
        if (!Set.of("CAR", "GENERATOR").contains(target))
            throw new IllegalArgumentException("Nieznany licznik paliwa.");
        String meter = target.equals("CAR") ? "odometer" : "generator_meter";
        String daily = target.equals("CAR")
                ? " UNION ALL SELECT odometer value,day read_on,day::timestamp observed_at FROM fuel_day WHERE day<=?"
                : "";
        String sql = "SELECT value,read_on FROM (SELECT " + meter
                + " value,purchased_at::date read_on,purchased_at observed_at FROM fuel_purchase WHERE target=? AND NOT cancelled AND "
                + meter
                + " IS NOT NULL AND purchased_at<? UNION ALL SELECT reading,started_at::date,started_at FROM fuel_baseline WHERE target=? AND started_at<?"
                + daily + ") meters ORDER BY read_on DESC,value DESC,observed_at DESC LIMIT 1";
        Object[] args = target.equals("CAR")
                ? new Object[] {
                    target,
                    at.plusDays(1).atStartOfDay(),
                    target,
                    at.plusDays(1).atStartOfDay(),
                    at
                }
                : new Object[] {
                    target,
                    at.plusDays(1).atStartOfDay(),
                    target,
                    at.plusDays(1).atStartOfDay()
                };
        return db.queryForList(sql, args).stream().findFirst().orElse(Map.of());
    }

    public List<Map<String, Object>> parameters() {
        return db.queryForList("SELECT * FROM fuel_parameters ORDER BY effective_day DESC,id DESC");
    }

    public Map<String, Object> parameters(LocalDate date) {
        return db
                .queryForList(
                        "SELECT * FROM fuel_parameters WHERE effective_day<=? ORDER BY effective_day DESC,id DESC LIMIT 1",
                        date)
                .stream()
                .findFirst()
                .orElse(Map.of());
    }

    @Transactional
    public void saveParameters(
            UUID token,
            LocalDate date,
            String carRate,
            String generatorRate,
            String carFuel,
            String generatorFuel,
            String carPrice,
            String generatorPrice) {
        BusinessDates.period(date, "day");
        if (date.isBefore(BusinessDates.today()))
            throw new IllegalArgumentException(
                    "Nowe parametry mogą obowiązywać od dziś lub w przyszłości. Historia pozostaje zachowana.");
        fuel(carFuel);
        fuel(generatorFuel);
        var cr = decimal(carRate, 3, "99999.999", false);
        var gr = decimal(generatorRate, 3, "99999.999", false);
        var cp = decimal(carPrice, 3, "99999.999", false);
        var gp = decimal(generatorPrice, 3, "99999.999", false);
        lock();
        db.update("""
                INSERT INTO fuel_parameters(request_token,effective_day,car_rate,generator_rate,car_fuel,generator_fuel,
                    car_price,generator_price)
                VALUES (?,?,?,?,?,?,?,?)
                ON CONFLICT(request_token) DO NOTHING""", token, date, cr, gr, carFuel, generatorFuel, cp, gp);
    }

    public String defaultCarFuel(LocalDate day) {
        var last = db.queryForList("""
                SELECT fuel_type
                FROM fuel_purchase
                WHERE target='CAR' AND NOT cancelled AND purchased_at<?
                ORDER BY purchased_at DESC,id DESC
                LIMIT 1""", String.class, day.plusDays(1).atStartOfDay());
        return last.isEmpty() ? (String) parameters(day).getOrDefault("car_fuel", "PETROL") : last.get(0);
    }

    public Map<String, Object> legacyFuel(LocalDate date) {
        return db.queryForList("SELECT * FROM dashboard_fuel WHERE day=?", date).stream()
                .findFirst()
                .orElse(Map.of());
    }

    public Map<String, Object> daily(LocalDate date) {
        return db.queryForList("SELECT * FROM fuel_day WHERE day=?", date).stream()
                .findFirst()
                .orElse(Map.of("version", -1));
    }

    public Map<String, Object> previous(LocalDate date) {
        return db.queryForList("SELECT * FROM fuel_day WHERE day<? ORDER BY day DESC LIMIT 1", date).stream()
                .findFirst()
                .orElse(Map.of());
    }

    public Map<String, Object> next(LocalDate date) {
        return db.queryForList("SELECT * FROM fuel_day WHERE day>? ORDER BY day LIMIT 1", date).stream()
                .findFirst()
                .orElse(Map.of());
    }

    public List<Map<String, Object>> history(LocalDate before) {
        return db.queryForList("SELECT * FROM fuel_day WHERE day<=? ORDER BY day DESC LIMIT 31", before);
    }

    public List<Map<String, Object>> audit(LocalDate date) {
        return db.queryForList("""
                SELECT created_at,actor,before_data->>'odometer' old_odometer,after_data->>'odometer' odometer,
                    before_data->>'generator_minutes' old_minutes,after_data->>'generator_minutes' minutes
                FROM fuel_audit
                WHERE kind='DAY' AND record_key=?
                ORDER BY id DESC
                LIMIT 20""", date.toString());
    }

    @Transactional
    public void saveDay(
            LocalDate date, long version, String odometer, int hours, int minutes, boolean confirmed, String actor) {
        BusinessDates.period(date, "day");
        if (date.isAfter(BusinessDates.today()))
            throw new IllegalArgumentException("Rzeczywisty odczyt zapisz najwcześniej w danym dniu.");
        var km = decimal(odometer, 1, "999999999.9", false);
        int worked = hours * 60 + minutes;
        if (hours < 0 || hours > 24 || minutes < 0 || minutes > 59 || worked > 1440)
            throw new IllegalArgumentException("Podaj czas od 0 do 24 godzin; minuty od 0 do 59.");
        lock();
        var old = daily(date);
        if (((Number) old.get("version")).longValue() != version)
            throw new IllegalArgumentException("Wpis zmienił się w innym oknie. Odśwież formularz.");
        var before = previous(date);
        var after = next(date);
        checkDayReading(date, km, before, after);
        boolean correction = version >= 0
                && (km.compareTo(n(old, "odometer")) != 0
                        || worked != ((Number) old.get("generator_minutes")).intValue());
        if ((correction || worked > 960 || unusualDistance(date, km, before, after)) && !confirmed)
            throw new IllegalArgumentException(
                    "Potwierdź korektę lub nietypowy wpis. Zmiana licznika przeliczy odcinek od poprzedniego i do następnego odczytu; luki pozostaną bez podziału na dni.");
        if (version < 0) insertDay(date, km, worked);
        else
            changed(db.update(
                    "UPDATE fuel_day SET odometer=?,generator_minutes=?,version=version+1 WHERE day=? AND version=?",
                    km,
                    worked,
                    date,
                    version));
        db.update("""
                INSERT INTO fuel_audit(kind,record_key,before_data,after_data,actor)
                SELECT 'DAY',?,?::jsonb,to_jsonb(f),?
                FROM fuel_day f
                WHERE day=?""", date.toString(), version < 0 ? null : jsonDayBefore(old), actor, date);
    }

    private void checkDayReading(LocalDate date, BigDecimal km, Map<String, Object> before, Map<String, Object> after) {
        if (outside(km, n(before, "odometer"), n(after, "odometer")))
            throw new IllegalArgumentException("Licznik musi mieścić się pomiędzy poprzednim i następnym odczytem.");
        var midnight = date.plusDays(1).atStartOfDay();
        var purchases = db.queryForMap("""
                SELECT max(odometer) FILTER(WHERE purchased_at<?) AS before,min(odometer) FILTER(WHERE purchased_at>=?) AS after
                FROM fuel_purchase
                WHERE NOT cancelled AND target='CAR'""", midnight, midnight);
        if (outside(km, n(purchases, "before"), n(purchases, "after")))
            throw new IllegalArgumentException(
                    "Odczyt końca dnia jest sprzeczny z licznikiem zapisanym przy tankowaniu.");
    }

    /** More than a thousand kilometres a day on average since the last reading or until the next one. */
    private static boolean unusualDistance(
            LocalDate date, BigDecimal km, Map<String, Object> before, Map<String, Object> after) {
        return !before.isEmpty() && tooFar(day(before), n(before, "odometer"), date, km)
                || !after.isEmpty() && tooFar(date, km, day(after), n(after, "odometer"));
    }

    private static boolean tooFar(LocalDate from, BigDecimal start, LocalDate to, BigDecimal end) {
        long days = ChronoUnit.DAYS.between(from, to);
        return end.subtract(start).compareTo(BigDecimal.valueOf(days * 1000)) > 0;
    }

    private void insertDay(LocalDate date, BigDecimal km, int worked) {
        var settings = parameters(date);
        if (settings.isEmpty())
            throw new IllegalArgumentException(
                    "Najpierw zapisz parametry spalania i ceny paliwa obowiązujące w tym dniu.");
        db.update(
                """
                INSERT INTO fuel_day(day,odometer,generator_minutes,parameters_id,car_rate,generator_rate,car_price,
                    generator_price,car_fuel,generator_fuel)
                VALUES (?,?,?,?,?,?,?,?,?,?)""",
                date,
                km,
                worked,
                settings.get("id"),
                settings.get("car_rate"),
                settings.get("generator_rate"),
                settings.get("car_price"),
                settings.get("generator_price"),
                settings.get("car_fuel"),
                settings.get("generator_fuel"));
    }

    private String jsonDayBefore(Map<String, Object> old) {
        // JdbcTemplate's JSON serialization stays in PostgreSQL; only known scalar columns are reconstructed.
        return db.queryForObject(
                """
                SELECT jsonb_build_object('day',?::text,'version',?::bigint,'odometer',?::numeric,'generator_minutes',
                    ?::integer,'parameters_id',?::bigint)::text""",
                String.class,
                old.get("day").toString(),
                old.get("version"),
                old.get("odometer"),
                old.get("generator_minutes"),
                old.get("parameters_id"));
    }

    public record DayUsage(
            LocalDate date,
            BigDecimal kilometres,
            BigDecimal carLitres,
            BigDecimal carCost,
            BigDecimal generatorLitres,
            BigDecimal generatorCost,
            boolean carKnown,
            boolean generatorKnown,
            String note) {}

    public Map<LocalDate, DayUsage> usage(LocalDate start, LocalDate end) {
        var result = new LinkedHashMap<LocalDate, DayUsage>();
        var rows = db.queryForList("""
                SELECT *
                FROM fuel_day
                WHERE day BETWEEN ? AND ? OR day=(SELECT max(day) FROM fuel_day WHERE day<?)
                ORDER BY day""", start, end, start);
        Map<String, Object> prev = null;
        for (var row : rows) {
            var date = day(row);
            if (date.isBefore(start)) {
                prev = row;
                continue;
            }
            var gen = n(row, "generator_rate")
                    .multiply(BigDecimal.valueOf(((Number) row.get("generator_minutes")).longValue()))
                    .divide(new BigDecimal("60"), 12, RoundingMode.HALF_UP);
            var km = prev == null ? null : n(row, "odometer").subtract(n(prev, "odometer"));
            boolean adjacent = prev != null && day(prev).plusDays(1).equals(date);
            String note = prev == null
                    ? "Pierwszy odczyt — punkt początkowy, bez dystansu."
                    : adjacent
                            ? "Dystans od poprzedniego dnia: " + TEXT.qty(km) + " km."
                            : "Od " + TEXT.date(day(prev)) + " do " + TEXT.date(date) + ": " + TEXT.qty(km)
                                    + " km. Brak podziału na dni; koszt samochodu niepełny.";
            var litres = adjacent ? km.multiply(n(row, "car_rate")).divide(new BigDecimal("100")) : null;
            result.put(
                    date,
                    new DayUsage(
                            date,
                            km,
                            litres,
                            litres == null ? null : rounded(litres.multiply(n(row, "car_price"))),
                            gen,
                            rounded(gen.multiply(n(row, "generator_price"))),
                            adjacent,
                            true,
                            note));
            prev = row;
        }
        return result;
    }

    public record Totals(
            BigDecimal kilometres,
            int generatorMinutes,
            BigDecimal carLitres,
            BigDecimal generatorLitres,
            BigDecimal carCost,
            BigDecimal generatorCost,
            BigDecimal purchases,
            int missingDays,
            int gapDays) {}

    public Totals totals(LocalDate start, LocalDate end) {
        var usages = usage(start, end);
        BigDecimal kilometres = BigDecimal.ZERO;
        int generatorMinutes = 0;
        BigDecimal cl = BigDecimal.ZERO, gl = BigDecimal.ZERO, cc = BigDecimal.ZERO, gc = BigDecimal.ZERO;
        int missing = 0, gaps = 0;
        for (var date = start; !date.isAfter(end); date = date.plusDays(1)) {
            var u = usages.get(date);
            if (u == null) {
                missing++;
                continue;
            }
            gl = gl.add(u.generatorLitres());
            gc = gc.add(u.generatorCost());
            if (u.carKnown()) {
                cl = cl.add(u.carLitres());
                cc = cc.add(u.carCost());
            } else gaps++;
        }
        generatorMinutes = db.queryForObject(
                "SELECT COALESCE(SUM(generator_minutes),0) FROM fuel_day WHERE day BETWEEN ? AND ?",
                Integer.class,
                start,
                end);
        for (var u : usages.values()) if (u.carKnown()) kilometres = kilometres.add(u.kilometres());
        var spend = db.queryForObject(
                """
                SELECT COALESCE(SUM(amount),0)
                FROM fuel_purchase
                WHERE NOT cancelled AND purchased_at>=? AND purchased_at<?""", BigDecimal.class, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        return new Totals(
                kilometres,
                generatorMinutes,
                cl.setScale(3, RoundingMode.HALF_UP),
                gl.setScale(3, RoundingMode.HALF_UP),
                rounded(cc),
                rounded(gc),
                rounded(spend),
                missing,
                gaps);
    }

    public List<Map<String, Object>> purchases(LocalDate start, LocalDate end) {
        return db.queryForList("""
                SELECT *
                FROM fuel_purchase
                WHERE purchased_at>=? AND purchased_at<?
                ORDER BY purchased_at DESC,id DESC""", start.atStartOfDay(), end.plusDays(1).atStartOfDay());
    }

    public Map<String, Object> purchase(long id) {
        return db.queryForList("SELECT * FROM fuel_purchase WHERE id=?", id).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nieznane tankowanie."));
    }
    /** Convert JDBC values at the read-model boundary, before they reach the HTTP adapter. */
    public Map<String, Object> purchaseForEdit(long id) {
        var result = new LinkedHashMap<String, Object>(purchase(id));
        if (result.get("purchased_at") instanceof java.sql.Timestamp timestamp) {
            result.put("purchased_at", timestamp.toLocalDateTime());
        }
        return result;
    }

    public record Purchase(
            Long id,
            long version,
            UUID token,
            LocalDateTime time,
            String target,
            String fuel,
            String amount,
            String litres,
            String price,
            boolean full,
            String odometer,
            boolean complete,
            String note,
            UUID receipt,
            String generatorMeter,
            boolean meteredFull) {
        public Purchase(
                Long id,
                long version,
                UUID token,
                LocalDateTime time,
                String target,
                String fuel,
                String amount,
                String litres,
                String price,
                boolean full,
                String odometer,
                boolean complete,
                String note,
                UUID receipt) {
            this(
                    id, version, token, time, target, fuel, amount, litres, price, full, odometer, complete, note,
                    receipt, null, false);
        }
    }
    /** Actual operating costs are paid fuel bills, never a second consumption estimate. */
    public Map<LocalDate, BigDecimal> spendingByDay(LocalDate start, LocalDate end) {
        var result = new LinkedHashMap<LocalDate, BigDecimal>();
        for (var row :
                db.queryForList("""
                SELECT purchased_at::date AS spent_day,SUM(amount) AS amount
                FROM fuel_purchase
                WHERE NOT cancelled AND purchased_at>=? AND purchased_at<?
                GROUP BY purchased_at::date""", start.atStartOfDay(), end.plusDays(1).atStartOfDay()))
            result.put(((java.sql.Date) row.get("spent_day")).toLocalDate(), n(row, "amount"));
        return result;
    }
    /** Quick entry derives the bill on the server; the legacy route retains incomplete history. */
    @Transactional
    public long saveQuickPurchase(Purchase p, boolean override, String actor) {
        var litres = decimal(p.litres(), 3, "9999999.999", false);
        var price = decimal(p.price(), 3, "9999999.999", false);
        if (litres.signum() <= 0 || price.signum() <= 0)
            throw new IllegalArgumentException("Podaj dodatnią liczbę litrów i cenę za litr.");
        if ("CAR".equals(p.target())) decimal(p.odometer(), 1, "999999999.9", false);
        var calculated = rounded(litres.multiply(price));
        var amount = override ? decimal(p.amount(), 2, "9999999999.99", false) : calculated;
        if (FuelEntry.differs(amount, calculated))
            throw new IllegalArgumentException(
                    "Kwota rachunku różni się od litrów × ceny o więcej niż 2 grosze. Sprawdź wpis.");
        return savePurchase(
                new Purchase(
                        p.id(),
                        p.version(),
                        p.token(),
                        p.time(),
                        p.target(),
                        p.fuel(),
                        amount.toPlainString(),
                        p.litres(),
                        p.price(),
                        p.full(),
                        p.odometer(),
                        p.complete(),
                        p.note(),
                        p.receipt()),
                actor);
    }

    @Transactional
    public long savePurchase(Purchase p, String actor) {
        var entry = FuelEntry.of(p);
        String requestPayload = replay.payload(entry.values());
        lock();
        if (p.id() == null) {
            var saved = db.queryForList("SELECT id FROM fuel_purchase WHERE request_token=?", Long.class, p.token());
            if (!saved.isEmpty()) return replay.existing("FUEL", p.token(), requestPayload, saved.get(0));
        }
        var old = p.id() == null ? null : purchase(p.id());
        checkChange(entry, old);
        checkReceipt(p);
        if (entry.carReading() != null) checkOdometer(p, entry.odometer());
        if (entry.generatorReading() != null) validateCounter(p, entry.generator());
        if (entry.carReading() != null) validateBaseline(p, entry.odometer());
        if (entry.generatorReading() != null) validateBaseline(p, entry.generator());
        String before = old == null ? null : purchaseJson(p.id());
        long id = old == null ? insert(entry) : update(entry);
        auditPurchase(id, before, actor);
        if (old == null) replay.remember("FUEL", p.token(), requestPayload, id);
        return id;
    }

    private static void checkChange(FuelEntry entry, Map<String, Object> old) {
        var p = entry.form();
        boolean keepsOldPair =
                old != null && p.target().equals(old.get("target")) && p.fuel().equals(old.get("fuel_type"));
        if (entry.wrongFuel() && !keepsOldPair)
            throw new IllegalArgumentException(
                    "Samochód wymaga diesla, a agregat benzyny. Historyczna para pozostaje zachowana tylko przy korekcie innych pól.");
        if (old == null) return;
        if ((Boolean) old.get("cancelled"))
            throw new IllegalArgumentException("Tankowanie jest anulowane i pozostaje w historii.");
        if (((Number) old.get("version")).longValue() != p.version())
            throw new IllegalArgumentException("Tankowanie zmieniło się w innym oknie. Odśwież formularz.");
    }

    private void checkReceipt(Purchase p) {
        if (p.receipt() == null) return;
        if (db.queryForObject("SELECT count(*) FROM fuel_receipt WHERE id=?", Integer.class, p.receipt()) != 1)
            throw new IllegalArgumentException("Zdjęcie wygasło lub nie istnieje. Prześlij je ponownie.");
        int used = db.queryForObject("""
                SELECT (SELECT count(*) FROM fuel_purchase WHERE receipt_id=? AND id<>?)
                    +(SELECT count(*) FROM cost_entry WHERE receipt_id=?)""", Integer.class, p.receipt(), p.id() == null ? -1 : p.id(), p.receipt());
        if (used > 0) throw new IllegalArgumentException("Zdjęcie jest już przypisane do innego rachunku.");
    }

    /** The reading must fit between the end-of-day readings and between the neighbouring purchases. */
    private void checkOdometer(Purchase p, BigDecimal reading) {
        var day = p.time().toLocalDate();
        var later = db.queryForList("SELECT odometer FROM fuel_day WHERE day>=? ORDER BY day LIMIT 1", day);
        if (outside(reading, n(previous(day), "odometer"), first(later, "odometer")))
            throw new IllegalArgumentException("Licznik tankowania jest sprzeczny z odczytami końca dnia.");
        if (contradictsNeighbours(p, reading, "odometer"))
            throw new IllegalArgumentException("Licznik tankowania jest sprzeczny z sąsiednimi tankowaniami.");
    }

    private static boolean outside(BigDecimal reading, BigDecimal before, BigDecimal after) {
        return before != null && reading.compareTo(before) < 0 || after != null && reading.compareTo(after) > 0;
    }

    private static BigDecimal first(List<Map<String, Object>> rows, String key) {
        return rows.isEmpty() ? null : n(rows.get(0), key);
    }

    private long insert(FuelEntry entry) {
        var values = new ArrayList<Object>(entry.values());
        values.add(0, entry.form().token());
        return db.queryForObject("""
                INSERT INTO fuel_purchase(request_token,purchased_at,target,fuel_type,amount,litres,litre_price,full_tank,
                    odometer,records_complete,note,receipt_id,generator_meter,metered_full)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                RETURNING id""", Long.class, values.toArray());
    }

    private long update(FuelEntry entry) {
        var values = new ArrayList<Object>(entry.values());
        values.add(entry.form().id());
        values.add(entry.form().version());
        changed(db.update("""
                UPDATE fuel_purchase
                SET purchased_at=?,target=?,fuel_type=?,amount=?,litres=?,litre_price=?,full_tank=?,odometer=?,
                    records_complete=?,note=?,receipt_id=?,generator_meter=?,metered_full=?,version=version+1
                WHERE id=? AND version=?""", values.toArray()));
        return entry.form().id();
    }

    private String purchaseJson(long id) {
        return db.queryForObject("SELECT to_jsonb(p)::text FROM fuel_purchase p WHERE id=?", String.class, id);
    }

    private void auditPurchase(long id, String before, String actor) {
        db.update("""
                INSERT INTO fuel_audit(kind,record_key,before_data,after_data,actor)
                SELECT 'PURCHASE',?,?::jsonb,to_jsonb(p),?
                FROM fuel_purchase p
                WHERE id=?""", Long.toString(id), before, actor, id);
    }

    private void validateCounter(Purchase p, BigDecimal reading) {
        if (contradictsNeighbours(p, reading, "generator_meter"))
            throw new IllegalArgumentException(
                    "Licznik musi mieścić się pomiędzy poprzednim i następnym tankowaniem tego urządzenia.");
    }

    /** Whether the reading contradicts the nearest earlier or later purchase for the same device. */
    private boolean contradictsNeighbours(Purchase p, BigDecimal reading, String column) {
        long id = p.id() == null ? -1 : p.id(), order = p.id() == null ? Long.MAX_VALUE : p.id();
        String others = "SELECT " + column + " reading FROM fuel_purchase WHERE NOT cancelled AND target=? AND "
                + column + " IS NOT NULL AND id<>?";
        var before = db.queryForList(
                others
                        + " AND (purchased_at<? OR (purchased_at=? AND id<?)) ORDER BY purchased_at DESC,id DESC LIMIT 1",
                p.target(),
                id,
                p.time(),
                p.time(),
                order);
        var after = db.queryForList(
                others + " AND (purchased_at>? OR (purchased_at=? AND id>?)) ORDER BY purchased_at,id LIMIT 1",
                p.target(),
                id,
                p.time(),
                p.time(),
                order);
        return outside(reading, first(before, "reading"), first(after, "reading"));
    }

    private void validateBaseline(Purchase p, BigDecimal reading) {
        var rows = db.queryForList("SELECT * FROM fuel_baseline WHERE target=?", p.target());
        if (rows.isEmpty()) return;
        var baseline = rows.get(0);
        var time = ((java.sql.Timestamp) baseline.get("started_at")).toLocalDateTime();
        int compare = reading.compareTo(n(baseline, "reading"));
        if (!p.time().isBefore(time) && compare < 0 || p.time().isBefore(time) && compare > 0)
            throw new IllegalArgumentException("Licznik jest sprzeczny ze stanem początkowym urządzenia.");
    }

    @Transactional
    public void cancelPurchase(long id, long version, String reason, String actor) {
        reason = reason == null ? "" : reason.strip();
        if (reason.isBlank() || reason.length() > 300)
            throw new IllegalArgumentException("Podaj powód anulowania do 300 znaków.");
        lock();
        var old = purchase(id);
        if (((Number) old.get("version")).longValue() != version || (Boolean) old.get("cancelled"))
            throw new IllegalArgumentException("Tankowanie zmieniło się lub jest już anulowane.");
        String before = purchaseJson(id);
        changed(db.update(
                "UPDATE fuel_purchase SET cancelled=TRUE,cancel_reason=?,version=version+1 WHERE id=? AND version=?",
                reason,
                id,
                version));
        auditPurchase(id, before, actor);
    }

    @Transactional
    public void restorePurchase(long id, long version, String actor) {
        lock();
        var old = purchase(id);
        if (((Number) old.get("version")).longValue() != version || !Boolean.TRUE.equals(old.get("cancelled")))
            throw new IllegalArgumentException("Tankowanie zmieniło się lub jest już przywrócone.");
        // Reuse all receipt, amount and odometer checks; rollback keeps it cancelled on failure.
        db.update("UPDATE fuel_purchase SET cancelled=FALSE,cancel_reason='' WHERE id=? AND version=?", id, version);
        savePurchase(
                new Purchase(
                        id,
                        version,
                        (UUID) old.get("request_token"),
                        ((java.sql.Timestamp) old.get("purchased_at")).toLocalDateTime(),
                        (String) old.get("target"),
                        (String) old.get("fuel_type"),
                        old.get("amount").toString(),
                        old.get("litres") == null ? null : old.get("litres").toString(),
                        old.get("litre_price") == null
                                ? null
                                : old.get("litre_price").toString(),
                        (Boolean) old.get("full_tank"),
                        old.get("odometer") == null ? null : old.get("odometer").toString(),
                        (Boolean) old.get("records_complete"),
                        (String) old.get("note"),
                        (UUID) old.get("receipt_id"),
                        Objects.toString(old.get("generator_meter"), null),
                        Boolean.TRUE.equals(old.get("metered_full"))),
                actor);
    }

    public record Comparison(
            long ending,
            LocalDateTime start,
            LocalDateTime end,
            BigDecimal kilometres,
            BigDecimal litres,
            BigDecimal actualRate,
            BigDecimal expectedLitres,
            BigDecimal difference,
            BigDecimal percent,
            boolean complete,
            String note) {}

    /** The last twenty stretches between full tanks, newest first. */
    public List<Comparison> comparisons(LocalDate end) {
        var until = end.plusDays(1).atStartOfDay();
        var rows = db.queryForList("""
                SELECT *
                FROM fuel_purchase
                WHERE NOT cancelled AND target='CAR' AND purchased_at<? AND purchased_at>=coalesce((SELECT purchased_at
                    FROM fuel_purchase
                    WHERE NOT cancelled AND target='CAR' AND full_tank AND purchased_at<?
                    ORDER BY purchased_at DESC,id DESC
                    OFFSET 20 LIMIT 1),'-infinity')
                ORDER BY purchased_at,id""", until, until);
        var rates = parameters();
        var result = new ArrayList<Comparison>();
        var refuelled = new ArrayList<Map<String, Object>>();
        Map<String, Object> first = null;
        for (var row : rows) {
            if (first != null) refuelled.add(row);
            if (!(Boolean) row.get("full_tank")) continue;
            if (first != null) result.add(compare(first, row, refuelled, rates));
            first = row;
            refuelled.clear();
        }
        Collections.reverse(result);
        return result.stream().limit(20).toList();
    }

    private static Comparison compare(
            Map<String, Object> first,
            Map<String, Object> last,
            List<Map<String, Object>> refuelled,
            List<Map<String, Object>> rates) {
        var start = ((java.sql.Timestamp) first.get("purchased_at")).toLocalDateTime();
        var finish = ((java.sql.Timestamp) last.get("purchased_at")).toLocalDateTime();
        var km = n(last, "odometer").subtract(n(first, "odometer"));
        var litres = litres(refuelled, first.get("fuel_type"));
        boolean valid = litres != null && km.signum() > 0 && (Boolean) last.get("records_complete");
        var norm = steadyRate(rates, start.toLocalDate(), finish.toLocalDate(), first.get("fuel_type"));
        var expected = valid && norm != null ? km.multiply(norm).divide(HUNDRED) : null;
        var difference = expected == null ? null : litres.subtract(expected);
        var percent = expected == null || expected.signum() == 0
                ? null
                : difference.multiply(HUNDRED).divide(expected, 2, RoundingMode.HALF_UP);
        return new Comparison(
                ((Number) last.get("id")).longValue(),
                start,
                finish,
                km,
                valid ? litres : null,
                valid ? litres.multiply(HUNDRED).divide(km, 3, RoundingMode.HALF_UP) : null,
                expected == null ? null : expected.setScale(3, RoundingMode.HALF_UP),
                difference == null ? null : difference.setScale(3, RoundingMode.HALF_UP),
                percent,
                valid && norm != null,
                note(valid, norm != null, percent));
    }

    /** Everything poured in during the stretch, or null when a purchase lacks litres or was another fuel. */
    private static BigDecimal litres(List<Map<String, Object>> refuelled, Object fuel) {
        BigDecimal total = BigDecimal.ZERO;
        for (var purchase : refuelled) {
            if (purchase.get("litres") == null || !purchase.get("fuel_type").equals(fuel)) return null;
            total = total.add(n(purchase, "litres"));
        }
        return total;
    }

    /** The expected consumption, or null when it was not set or changed during the stretch. Rates come newest first. */
    private static BigDecimal steadyRate(List<Map<String, Object>> rates, LocalDate start, LocalDate end, Object fuel) {
        var setting =
                rates.stream().filter(rate -> !effective(rate).isAfter(start)).findFirst();
        if (setting.isEmpty() || !setting.get().get("car_fuel").equals(fuel)) return null;
        var norm = n(setting.get(), "car_rate");
        boolean changed = rates.stream()
                .filter(rate ->
                        !effective(rate).isBefore(start) && !effective(rate).isAfter(end))
                .anyMatch(rate -> !norm.equals(rate.get("car_rate")) || !fuel.equals(rate.get("car_fuel")));
        return changed ? null : norm;
    }

    private static LocalDate effective(Map<String, Object> rate) {
        return ((java.sql.Date) rate.get("effective_day")).toLocalDate();
    }

    private static String note(boolean valid, boolean normKnown, BigDecimal percent) {
        if (!valid) return "Niepełne: sprawdź litry, rodzaj paliwa, dystans i potwierdzenie kompletności tankowań.";
        if (!normKnown) return "Spalanie rzeczywiste policzone; brak jednoznacznej normy dla całego odcinka.";
        if (percent != null && percent.compareTo(BigDecimal.TEN) > 0)
            return "Zużycie wyższe od oczekiwanego — sprawdź dane i warunki jazdy.";
        return "Porównanie pełny–pełny, przy potwierdzonej kompletności wpisów.";
    }
}
