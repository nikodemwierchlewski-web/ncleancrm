package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.FormError;
import pl.nclean.crm.shared.WroclawAreas;

@Service
@Transactional(readOnly = true)
public class OnlineService {
    private final JdbcTemplate db;
    private final CalendarService calendar;
    private final CrmRecords records;

    public OnlineService(JdbcTemplate db, CalendarService calendar, CrmRecords records) {
        this.db = db;
        this.calendar = calendar;
        this.records = records;
    }

    public record Hours(int weekday, LocalTime opens, LocalTime closes, boolean enabled) {
        public String label() {
            return DayOfWeek.of(weekday).getDisplayName(java.time.format.TextStyle.FULL, Locale.forLanguageTag("pl"));
        }
    }

    public List<Hours> hours() {
        return db.query(
                "SELECT * FROM online_hours ORDER BY weekday",
                (r, i) -> new Hours(
                        r.getInt(1), r.getTime(2).toLocalTime(), r.getTime(3).toLocalTime(), r.getBoolean(4)));
    }

    private void lock() {
        db.queryForObject("SELECT id FROM work_write_guard WHERE id=1 FOR UPDATE", Integer.class);
    }

    @Transactional
    public void hours(Map<String, String> p) {
        lock();
        for (int i = 1; i <= 7; i++) {
            var start = LocalTime.parse(FormError.required(p, "from" + i));
            var end = LocalTime.parse(FormError.required(p, "to" + i));
            if (!end.isAfter(start)) throw new IllegalArgumentException("Koniec pracy musi być później niż początek.");
            db.update(
                    "UPDATE online_hours SET opens=?, closes=?, enabled=? WHERE weekday=?",
                    start,
                    end,
                    p.containsKey("active" + i),
                    i);
        }
    }
    /** What clients order most often goes first. Anything the owner added follows by name. */
    public List<Map<String, Object>> services() {
        return db.queryForList("""
            SELECT s.id,s.name,s.unit,s.minutes,s.price,c.name AS category FROM service_definition s JOIN service_category c ON s.category_id=c.id
            WHERE s.active AND s.removed_at IS NULL AND c.removed_at IS NULL
            ORDER BY c.id,array_position(ARRAY['Kanapa / sofa','Narożnik','Narożnik duży','Narożnik w kształcie U','Fotel',
                'Krzesło tapicerowane','Materac jednostronnie','Komplet siedzeń','Całe wnętrze samochodu','Fotel samochodowy',
                'Tylna kanapa auta','Pranie dywanu','Polerowanie pary reflektorów'],s.name::text),s.name,s.id
            """);
    }

    public VisitRouting routing() {
        return VisitRouting.load(db);
    }

    public List<VisitRouting.Pair> pairs(VisitRouting policy) {
        return policy.pairs(calendar.districts());
    }

    @Transactional
    public void configure(int travel, int setup, int pack, long version, List<String> links) {
        lock();
        if (travel < 0 || travel > 240 || setup < 0 || setup > 120 || pack < 0 || pack > 120)
            throw new IllegalArgumentException("Sprawdź liczbę minut dojazdu i obsługi sprzętu.");
        var pairs = pairs(routing());
        if (!pairs.stream().map(VisitRouting.Pair::key).toList().containsAll(links))
            throw new IllegalArgumentException("Sprawdź wybrane dzielnice.");
        if (db.update(
                        "UPDATE visit_routing SET travel=?,setup=?,pack=?,version=version+1 WHERE id=1 AND version=?",
                        travel,
                        setup,
                        pack,
                        version)
                != 1) throw new IllegalArgumentException("Ustawienia zmieniły się. Odśwież stronę.");
        db.update("DELETE FROM nearby_district");
        for (var pair : pairs)
            if (links.contains(pair.key()))
                db.update("INSERT INTO nearby_district(a,b) VALUES(?,?)", pair.a(), pair.b());
    }

    public List<String> routeHints(LocalDate day) {
        var policy = routing();
        return policy.advice(
                VisitRouting.visits(
                        db,
                        day.atStartOfDay().minusMinutes(policy.gap()),
                        day.plusDays(1).atStartOfDay()),
                day);
    }
    /** near: that day we work in the customer's district anyway, so the price is lower. */
    public record Slot(LocalDateTime time, boolean free, int rank, boolean near) {
        public Slot(LocalDateTime time, boolean free) {
            this(time, free, 0, false);
        }
    }

    public record Suggestion(LocalDateTime time, String reason) {}
    /** The owner has to read the request, confirm it and drive there, so clients do not see hours that start sooner. */
    static final int CLIENT_NOTICE_HOURS = 3;

    public record Plan(int minutes, List<Slot> slots) {
        /** Keeps the hour already chosen in a form that came back with a validation error. */
        Plan forClient(LocalDateTime now, String chosen) {
            var earliest = now.plusHours(CLIENT_NOTICE_HOURS);
            return new Plan(
                    minutes,
                    slots.stream()
                            .filter(s -> !s.time().isBefore(earliest)
                                    || s.time().toString().equals(chosen))
                            .toList());
        }

        boolean near(LocalDateTime time) {
            return slots.stream().anyMatch(s -> s.near() && s.time().equals(time));
        }

        public List<LocalDateTime> free() {
            var open = slots.stream().filter(Slot::free).toList();
            if (open.isEmpty()) return List.of();
            var first = open.get(0).time().toLocalDate();
            return open.stream()
                    .sorted(Comparator.comparingLong((Slot s) -> java.time.temporal.ChronoUnit.DAYS.between(
                                            first, s.time().toLocalDate())
                                    / 3)
                            .thenComparingInt(Slot::rank)
                            .thenComparing(Slot::time))
                    .map(Slot::time)
                    .toList();
        }
    }

    private record Schedule(
            LocalDateTime now,
            List<CalendarService.Day> days,
            List<Hours> hours,
            VisitRouting policy,
            List<VisitRouting.Visit> busy,
            List<CalendarService.District> districts,
            List<Map<String, Object>> services) {}

    private Schedule schedule(List<Hours> hours) {
        var now = LocalDateTime.now(BusinessDates.WARSAW);
        var first = now.toLocalDate();
        var last = first.plusDays(20);
        var policy = routing();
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

    public Plan plan(long service, BigDecimal qty, long area) {
        return plan(service, qty, area, Map.of());
    }
    /** The first hour a customer can pick for the shortest service in any district. */
    public Optional<LocalDateTime> firstFree() {
        var schedule = schedule(hours());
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
    /** near: districts with the lower price. hours: free starts of the shortest visit. Nothing about customers. */
    public record PublicDay(String date, List<Long> near, String state, List<String> hours) {}
    /** Three weeks for the website, before the customer picks anything. */
    public List<PublicDay> overview() {
        var schedule = schedule(hours());
        var slots = shortestVisit(schedule).stream()
                .collect(java.util.stream.Collectors.groupingBy(s -> s.time().toLocalDate()));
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

    private Map<Long, BigDecimal> scope(long service, BigDecimal qty, Map<Long, BigDecimal> extras) {
        var all = new LinkedHashMap<>(extras);
        if (all.put(service, qty) != null)
            throw new IllegalArgumentException("Ta sama usługa jest wybrana dwa razy. Podaj łączną ilość.");
        return all;
    }

    public Plan plan(long service, BigDecimal qty, long area, Map<Long, BigDecimal> extras) {
        var schedule = schedule(hours());
        return plan(schedule, Offer.calculate(schedule.services(), scope(service, qty, extras), Map.of()), area);
    }
    /** Catalogue prices of what the client picked, shown before anything is sent. */
    public Offer price(long service, BigDecimal qty, Map<Long, BigDecimal> extras) {
        return Offer.calculate(services(), scope(service, qty, extras), Map.of());
    }

    private Plan plan(Schedule schedule, Offer offer, long area) {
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
        int duration = minutes.setScale(0, java.math.RoundingMode.CEILING).intValueExact();
        var slots = new ArrayList<Slot>();
        for (var day : schedule.days()) {
            var date = day.date();
            var h = schedule.hours().get(date.getDayOfWeek().getValue() - 1);
            if (!h.enabled() || !open(day)) continue;
            boolean near = near(day, area, schedule.busy());
            var policy = schedule.policy();
            var close = date.atTime(h.closes());
            for (var t = date.atTime(h.opens());
                    !t.plusMinutes(duration + policy.pack()).isAfter(close);
                    t = t.plusMinutes(30)) {
                var prep = t.minusMinutes(policy.setup());
                if (prep.isBefore(date.atTime(h.opens())) || !prep.isAfter(schedule.now())) continue;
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

    @Transactional
    public void submit(
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal qty,
            LocalDateTime time,
            byte[] photo) {
        submit(token, name, phone, address, area, service, qty, time, photo, Map.of());
    }
    /** Client requests that may stay open at once. Quotes prepared by the owner do not use this allowance. */
    static final int PUBLIC_LIMIT = 50;

    @Transactional
    public void submit(
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal qty,
            LocalDateTime time,
            byte[] photo,
            Map<Long, BigDecimal> extras) {
        submit(token, name, phone, address, area, service, qty, time, photo, extras, Origin.UNKNOWN);
    }
    /** False when this form has already been saved, for example after a repeated click. */
    @Transactional
    public boolean submit(
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal qty,
            LocalDateTime time,
            byte[] photo,
            Map<Long, BigDecimal> extras,
            Origin origin) {
        return request(token, name, phone, address, area, service, qty, time, photo, extras, null, origin);
    }

    private static String address(String value) {
        if (value == null || value.isBlank()) return null;
        if (value.strip().length() > 240) throw new IllegalArgumentException("Adres może mieć najwyżej 240 znaków.");
        return value.strip();
    }

    private boolean request(
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal qty,
            LocalDateTime time,
            byte[] photo,
            Map<Long, BigDecimal> extras,
            UUID contact,
            Origin origin) {
        // An absurd quantity stops here, before it reaches the database.
        Offer.quantity(qty);
        lock();
        var all = scope(service, qty, extras);
        if (name.isBlank() || name.length() > 120) throw new IllegalArgumentException("Podaj imię.");
        var place = address(address);
        if (time != null && place == null) throw new IllegalArgumentException("Podaj adres wizyty, aby wybrać termin.");
        var normalizedPhone = CrmRecords.phone(phone);
        // A retry can arrive after acceptance or when the queue has filled up.
        var previous = db.queryForList(
                """
            SELECT customer_name=? AND phone=? AND address IS NOT DISTINCT FROM ? AND district_id=? AND service_id=? AND quantity=?
                AND requested IS NOT DISTINCT FROM ?::timestamp AND photo IS NOT DISTINCT FROM ?::bytea
            FROM online_request WHERE token=?
            """, Boolean.class, name.strip(), normalizedPhone, place, area, service, qty, time, photo, token);
        if (!previous.isEmpty()) {
            var original = db.queryForList("""
                SELECT l.service_id,l.quantity FROM online_quote_line l JOIN online_request q ON q.id=l.request_id
                WHERE q.token=? AND l.revision=0 AND l.service_id<>q.service_id
                """, token);
            if (Boolean.TRUE.equals(previous.get(0))
                    && original.size() == extras.size()
                    && original.stream()
                            .allMatch(l -> ((BigDecimal) l.get("quantity"))
                                            .compareTo(extras.getOrDefault(l.get("service_id"), BigDecimal.ZERO))
                                    == 0)) return false;
            throw new IllegalArgumentException(
                    "To zgłoszenie już do nas dotarło. Aby wysłać kolejne, sprawdź dane i wyślij formularz jeszcze raz.");
        }
        if (contact == null && publicOpen() >= PUBLIC_LIMIT)
            throw new IllegalArgumentException("Lista zgłoszeń jest pełna. Spróbuj później.");
        var schedule = schedule(hours());
        var offer = Offer.calculate(schedule.services(), all, Map.of());
        var plan = plan(schedule, offer, area);
        if (time != null && !plan.free().contains(time))
            throw new IllegalArgumentException("Termin jest już niedostępny. Wybierz inny.");
        boolean near = time != null && plan.near(time);
        if (near) offer = offer.nearby();
        long id = db.queryForObject(
                """
            INSERT INTO online_request(token,customer_name,phone,address,district_id,service_id,quantity,requested,photo,contact_id,channel,landing)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id
            """,
                Long.class,
                token,
                name.strip(),
                normalizedPhone,
                place,
                area,
                service,
                qty,
                time,
                photo,
                contact,
                origin.channel(),
                origin.landing());
        if (near || !extras.isEmpty()) store(id, 0, offer);
        return true;
    }
    /** Whether the request just sent got a lower price. An order under the minimum costs the minimum on every day. */
    public boolean discounted(UUID token) {
        return !db.queryForList("""
            SELECT 1 FROM online_request q JOIN online_quote_line l ON l.request_id=q.id AND l.revision=0
            WHERE q.token=? GROUP BY q.id HAVING bool_or(l.price<l.base) AND (sum(l.base*l.quantity)>? OR bool_or(l.base=0))
            """, Integer.class, token, Offer.MINIMUM).isEmpty();
    }

    public int publicOpen() {
        return db.queryForObject("""
            SELECT count(*) FROM online_request WHERE contact_id IS NULL AND state IN ('WAITING','AWAITING_REPLY')
            """, Integer.class);
    }

    private static final String LINES = """
        SELECT l.* FROM online_quote_line l JOIN online_request q ON q.id=l.request_id
        WHERE l.revision=q.revision AND q.state IN ('WAITING','AWAITING_REPLY')
        """;

    private Map<Long, Offer> offers(Long id) {
        var groups = new HashMap<Long, List<Offer.Line>>();
        db.query(
                LINES + (id == null ? "" : " AND q.id=?") + " ORDER BY l.request_id,l.service_id",
                rs -> {
                    groups.computeIfAbsent(rs.getLong("request_id"), k -> new ArrayList<>())
                            .add(new Offer.Line(
                                    rs.getLong("service_id"),
                                    rs.getString("name"),
                                    rs.getString("unit"),
                                    rs.getBigDecimal("quantity"),
                                    rs.getBigDecimal("base"),
                                    rs.getBigDecimal("price")));
                },
                id == null ? new Object[0] : new Object[] {id});
        var result = new HashMap<Long, Offer>();
        groups.forEach((key, lines) -> result.put(key, new Offer(lines)));
        return result;
    }

    private void store(long id, int revision, Offer offer) {
        for (var l : offer.lines())
            db.update("""
            INSERT INTO online_quote_line(request_id,revision,service_id,name,unit,quantity,base,price)
            VALUES(?,?,?,?,?,?,?,?)
            """, id, revision, l.service(), l.name(), l.unit(), l.quantity(), l.base(), l.price());
    }

    public record Editor(String customer, int revision, List<Map<String, Object>> items) {}

    public Editor editor(long id) {
        var q = db.queryForList("""
            SELECT customer_name,revision,service_id,quantity FROM online_request
            WHERE id=? AND state IN ('WAITING','AWAITING_REPLY')
            """, id).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Zgłoszenie jest zamknięte."));
        var previous = offers(id).get(id);
        var items = services();
        for (var item : items) {
            long key = (Long) item.get("id");
            if (previous == null && item.get("id").equals(q.get("service_id"))) item.put("qty", q.get("quantity"));
            if (previous != null)
                for (var l : previous.lines())
                    if (l.service() == key) {
                        item.put("qty", l.quantity());
                        item.put("change", l.price().subtract((BigDecimal) item.get("price")));
                    }
        }
        items.sort(Comparator.comparing(i -> !i.containsKey("qty")));
        return new Editor((String) q.get("customer_name"), (int) q.get("revision"), items);
    }

    @Transactional
    public void saveOffer(
            long id,
            int revision,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> changes,
            Map<Long, BigDecimal> bases) {
        lock();
        var offer = checkedOffer(quantities, changes, bases);
        updateOffer(id, revision, offer);
    }

    private Offer checkedOffer(
            Map<Long, BigDecimal> quantities, Map<Long, BigDecimal> changes, Map<Long, BigDecimal> bases) {
        var offer = Offer.calculate(services(), quantities, changes);
        for (var l : offer.lines()) {
            if (l.base().compareTo(bases.getOrDefault(l.service(), BigDecimal.ONE.negate())) != 0)
                throw new IllegalArgumentException("Cennik się zmienił. Odśwież formularz i sprawdź kwoty.");
        }
        return offer;
    }

    private void updateOffer(long id, int revision, Offer offer) {
        int updated = db.update("""
            UPDATE online_request SET revision=revision+1
            WHERE id=? AND revision=? AND state IN ('WAITING','AWAITING_REPLY')
            """, id, revision);
        if (updated != 1) throw new IllegalArgumentException("Zgłoszenie się zmieniło. Otwórz je ponownie.");
        store(id, revision + 1, offer);
    }

    public record Inquiry(
            UUID id,
            Instant submitted,
            String name,
            String phone,
            String email,
            String offer,
            String message,
            String state,
            int revision,
            Origin origin) {
        public String received() {
            return java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
                    .withZone(BusinessDates.WARSAW)
                    .format(submitted);
        }

        public String dial() {
            return phone.replaceAll("[^+0-9]", "");
        }
    }

    @Transactional
    public void acceptContacts(List<Inquiry> rows) {
        db.batchUpdate(
                """
            INSERT INTO contact_inquiry(id,submitted_at,customer_name,phone,email,offer,message,channel,landing)
            VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING
            """,
                rows.stream()
                        .map(row -> new Object[] {
                            row.id(),
                            java.sql.Timestamp.from(row.submitted()),
                            row.name(),
                            row.phone(),
                            row.email(),
                            row.offer(),
                            row.message(),
                            row.origin().channel(),
                            row.origin().landing()
                        })
                        .toList());
    }

    /**
     * areaFromPage: the district comes from the first opened page, not from the customer's words.
     * amounts and unmatched: the list the customer ticked in the price list on the website.
     */
    public record ContactDraft(
            Inquiry lead,
            List<Map<String, Object>> matches,
            Long area,
            boolean areaFromPage,
            Set<Long> suited,
            Map<Long, BigDecimal> amounts,
            List<String> unmatched) {}

    public ContactDraft contactDraft(UUID id) {
        var lead = openContact(id);
        List<Map<String, Object>> matches = List.of();
        try {
            String phone = CrmRecords.phone(lead.phone());
            matches = db.queryForList(
                    "SELECT id,name,address FROM crm_customer WHERE active AND phone=? ORDER BY name,id", phone);
        } catch (IllegalArgumentException invalid) {
            // The website also accepts numbers without a country prefix. Allow correction before saving.
        }
        var options = WroclawAreas.options(calendar.districts());
        var area = WroclawAreas.match(lead.message(), options)
                .map(WroclawAreas.Area::id)
                .orElse(null);
        String landing = lead.origin().landing();
        boolean fromPage = area == null && landing != null && landing.startsWith("/wroclaw/");
        if (fromPage)
            area = WroclawAreas.match(landing, options)
                    .map(WroclawAreas.Area::id)
                    .orElse(null);
        var ids = new HashMap<String, Long>();
        for (var service : services()) ids.put((String) service.get("name"), (Long) service.get("id"));
        var picked = PickedServices.read(lead.message(), ids.keySet());
        var amounts = new LinkedHashMap<Long, BigDecimal>();
        picked.amounts().forEach((name, quantity) -> amounts.put(ids.get(name), quantity));
        return new ContactDraft(
                lead, matches, area, fromPage && area != null, suited(lead.offer()), amounts, picked.unmatched());
    }

    /** Services that fit the one chosen on the website, compared by word stems with the service and its category. */
    private Set<Long> suited(String offer) {
        var wanted = stems(offer);
        var scores = new LinkedHashMap<Long, Integer>();
        db.query("""
                SELECT s.id,s.name||' '||c.name
                FROM service_definition s
                JOIN service_category c ON s.category_id=c.id""", (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
            var common = stems(rs.getString(2));
            common.retainAll(wanted);
            if (!common.isEmpty()) scores.put(rs.getLong(1), common.size());
        });
        int enough = scores.containsValue(2) || scores.values().stream().anyMatch(n -> n > 2) ? 2 : 1;
        scores.values().removeIf(n -> n < enough);
        return scores.keySet();
    }

    private static Set<String> stems(String text) {
        var stems = new HashSet<String>();
        for (String word : WroclawAreas.key(text).split(" "))
            if (word.length() > 3 && !word.equals("pranie")) stems.add(word.substring(0, Math.min(5, word.length())));
        return stems;
    }

    private Inquiry openContact(UUID id) {
        return db.query("""
            SELECT id,submitted_at,customer_name,phone,email,offer,message,state,revision,channel,landing
            FROM contact_inquiry WHERE id=? AND state<>'CLOSED'
            """, this::readInquiry, id).stream()
                .findFirst()
                .orElseThrow(
                        () -> new IllegalArgumentException("Zapytanie jest już zamknięte lub przekazane do wyceny."));
    }

    private Inquiry readInquiry(java.sql.ResultSet rs, int index) throws java.sql.SQLException {
        return new Inquiry(
                rs.getObject(1, UUID.class),
                rs.getTimestamp(2).toInstant(),
                rs.getString(3),
                rs.getString(4),
                rs.getString(5),
                rs.getString(6),
                rs.getString(7),
                rs.getString(8),
                rs.getInt(9),
                new Origin(rs.getString(10), rs.getString(11)));
    }

    public Map<UUID, Long> converted(List<Inquiry> page) {
        var links = new HashMap<UUID, Long>();
        db.query(
                "SELECT contact_id,id FROM online_request WHERE contact_id=ANY(?::uuid[])",
                (org.springframework.jdbc.core.RowCallbackHandler)
                        rs -> links.put(rs.getObject(1, UUID.class), rs.getLong(2)),
                (Object) page.stream().map(Inquiry::id).toArray(UUID[]::new));
        return links;
    }

    @Transactional
    public long convert(
            UUID id,
            int revision,
            String phone,
            String address,
            long area,
            Map<Long, BigDecimal> quantities,
            Map<Long, BigDecimal> changes,
            Map<Long, BigDecimal> bases) {
        lock();
        var lead = openContact(id);
        if (lead.revision() != revision)
            throw new IllegalArgumentException("Zapytanie się zmieniło. Otwórz je ponownie.");
        var offer = checkedOffer(quantities, changes, bases);
        var first = offer.lines().get(0);
        var extras = offer.quantities();
        extras.remove(first.service());
        UUID token = UUID.randomUUID();
        if (!contactState(id, revision, "CLOSED"))
            throw new IllegalArgumentException("Zapytanie się zmieniło. Otwórz je ponownie.");
        request(
                token,
                lead.name(),
                phone,
                address,
                area,
                first.service(),
                first.quantity(),
                null,
                null,
                extras,
                id,
                lead.origin());
        long request = db.queryForObject("""
            UPDATE online_request SET revision=1, state=? WHERE token=? RETURNING id
            """, Long.class, lead.state(), token);
        store(request, 1, offer);
        return request;
    }

    public List<Inquiry> contacts(boolean archive, int page) {
        String filter = archive ? "state='CLOSED' AND erased_at IS NULL" : "state<>'CLOSED'";
        return db.query("""
            SELECT id,submitted_at,customer_name,phone,email,offer,message,state,revision,channel,landing
            FROM contact_inquiry WHERE %s ORDER BY submitted_at DESC,id LIMIT 11 OFFSET ?
            """.formatted(filter), this::readInquiry, 10L * page);
    }

    @Transactional
    public boolean contactState(UUID id, int revision, String state) {
        if (!Set.of("WAITING", "AWAITING_REPLY", "CLOSED").contains(state)) return false;
        return db.update("""
            UPDATE contact_inquiry SET state=?,revision=revision+1
            WHERE id=? AND revision=? AND erased_at IS NULL AND state<>? AND (state<>'CLOSED' OR ?='WAITING')
            AND NOT EXISTS (SELECT 1 FROM online_request WHERE contact_id=contact_inquiry.id)
            """, state, id, revision, state, state) == 1;
    }

    public record Task(
            String id,
            boolean contact,
            String name,
            String phone,
            String subject,
            int revision,
            boolean awaiting,
            LocalDateTime received,
            BigDecimal total) {
        public String dial() {
            return phone.replaceAll("[^+0-9]", "");
        }
    }

    /** A fresh lead cools down quickly, so the newest go first. Among those waiting for a reply the longest wait goes first. */
    public List<Task> priorities() {
        return db.query(
                """
            WITH tasks AS (
              SELECT id::text AS key,true AS contact,customer_name,phone,
                     coalesce(nullif(offer,''),'Zapytanie o wycenę') AS subject,
                     revision,state,submitted_at AS received,NULL::numeric AS total
              FROM contact_inquiry WHERE state<>'CLOSED'
              UNION ALL
              SELECT q.id::text,false,q.customer_name,q.phone,
                     CASE WHEN q.requested IS NULL THEN 'Zapytanie o termin' ELSE 'Rezerwacja' END,
                     q.revision,q.state,q.created_at,
                     (SELECT sum(round(l.price*l.quantity,2)) FROM online_quote_line l
                      WHERE l.request_id=q.id AND l.revision=q.revision)
              FROM online_request q WHERE q.state IN ('WAITING','AWAITING_REPLY')
            ), ranked AS (
              SELECT *,row_number() OVER (PARTITION BY state
                ORDER BY CASE WHEN state='WAITING' THEN received END DESC,received,key) AS position FROM tasks
            )
            SELECT * FROM ranked WHERE position<=3 ORDER BY state DESC,position
            """,
                (rs, i) -> new Task(
                        rs.getString("key"),
                        rs.getBoolean("contact"),
                        rs.getString("customer_name"),
                        rs.getString("phone"),
                        rs.getString("subject"),
                        rs.getInt("revision"),
                        "AWAITING_REPLY".equals(rs.getString("state")),
                        rs.getTimestamp("received")
                                .toInstant()
                                .atZone(BusinessDates.WARSAW)
                                .toLocalDateTime(),
                        rs.getBigDecimal("total")));
    }

    @Transactional
    public boolean changePriority(String kind, String key, int revision, boolean awaiting) {
        var target = awaiting ? "AWAITING_REPLY" : "WAITING";
        var expected = awaiting ? "WAITING" : "AWAITING_REPLY";
        if ("contact".equals(kind)) {
            return db.update("""
                UPDATE contact_inquiry SET state=?,revision=revision+1 WHERE id=? AND revision=? AND state=?
                """, target, UUID.fromString(key), revision, expected) == 1;
        }
        if (!"request".equals(kind)) return false;
        lock();
        return db.update(
                        "UPDATE online_request SET state=? WHERE id=? AND revision=? AND state=?",
                        target,
                        Long.parseLong(key),
                        revision,
                        expected)
                == 1;
    }

    public record Opening(LocalTime start, LocalTime end) {
        public long minutes() {
            return Duration.between(start, end).toMinutes();
        }
    }

    public record Availability(String note, List<Opening> openings) {}

    public Availability todayOpenings() {
        return openingsAt(LocalDateTime.now(BusinessDates.WARSAW));
    }

    Availability openingsAt(LocalDateTime now) {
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
        var policy = routing();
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

    public record Counts(int fresh, int awaiting) {}

    public Counts counts() {
        return db.queryForObject("""
            SELECT count(*) FILTER (WHERE state='WAITING'),count(*) FILTER (WHERE state='AWAITING_REPLY')
            FROM (SELECT state FROM online_request WHERE state IN ('WAITING','AWAITING_REPLY')
                  UNION ALL SELECT state FROM contact_inquiry WHERE state<>'CLOSED') AS queue
            """, (rs, i) -> new Counts(rs.getInt(1), rs.getInt(2)));
    }

    @Transactional
    public void awaiting(long id, boolean waitingForReply) {
        lock();
        int updated = db.update(
                "UPDATE online_request SET state=? WHERE id=? AND state=?",
                waitingForReply ? "AWAITING_REPLY" : "WAITING",
                id,
                waitingForReply ? "WAITING" : "AWAITING_REPLY");
        if (updated != 1) throw new IllegalArgumentException("Status zgłoszenia już się zmienił. Sprawdź listę.");
    }

    /** The place can change without touching the quote; the previous values guard against two open tabs. */
    @Transactional
    public void place(long id, String address, long area, String oldAddress, long oldArea) {
        lock();
        if (calendar.districts().stream().noneMatch(d -> d.id() == area))
            throw new IllegalArgumentException("Wybierz obszar obsługi.");
        var place = address(address);
        var state = db.queryForList(
                "SELECT requested FROM online_request WHERE id=? AND state IN ('WAITING','AWAITING_REPLY') FOR UPDATE",
                id);
        if (state.isEmpty()) throw new IllegalArgumentException("Zgłoszenie zostało już obsłużone. Odśwież listę.");
        if (place == null && state.get(0).get("requested") != null)
            throw new IllegalArgumentException("Podaj adres wizyty.");
        if (db.update("""
            UPDATE online_request SET address=?,district_id=?
            WHERE id=? AND address IS NOT DISTINCT FROM ?::varchar AND district_id=?
            """, place, area, id, address(oldAddress), oldArea) != 1)
            throw new IllegalArgumentException("Miejsce wizyty zmieniło się. Otwórz zgłoszenie ponownie.");
    }

    public List<Map<String, Object>> declined() {
        return db.queryForList("""
            SELECT q.id,q.customer_name,q.phone,(q.created_at AT TIME ZONE 'Europe/Warsaw')::date AS received,q.requested,d.name AS district,s.name AS service
            FROM online_request q JOIN district d ON d.id=q.district_id JOIN service_definition s ON s.id=q.service_id
            WHERE q.state='DECLINED' AND q.erased_at IS NULL ORDER BY q.created_at DESC,q.id DESC LIMIT 20
            """);
    }

    @Transactional
    public void restore(long id) {
        lock();
        if (db.update(
                        "UPDATE online_request SET state='WAITING' WHERE id=? AND state='DECLINED' AND erased_at IS NULL",
                        id)
                != 1) throw new IllegalArgumentException("Zgłoszenie nie jest już odrzucone. Sprawdź listę.");
    }

    public record Inbox(List<Map<String, Object>> requests, List<Hours> hours) {}
    /** Every open request, with the three-week list of hours only for the one that is unfolded. */
    public Inbox inbox(Long open) {
        var rows = db.queryForList("""
            SELECT q.id,q.revision,q.state,q.customer_name,q.phone,q.address,q.service_id,q.district_id,q.requested,q.quantity,
              lead.email,lead.message AS original_message,q.channel,q.landing,q.photo IS NOT NULL AS illustrated,d.name AS district,s.name AS service,s.unit,s.price
            FROM online_request q JOIN district d ON q.district_id=d.id JOIN service_definition s ON s.id=q.service_id
            LEFT JOIN contact_inquiry lead ON lead.id=q.contact_id
            WHERE q.state IN ('WAITING','AWAITING_REPLY') ORDER BY (q.state='AWAITING_REPLY'),q.created_at,q.id
            """);
        var hours = hours();
        if (rows.isEmpty()) return new Inbox(rows, hours);
        var candidates = db.queryForList("""
            SELECT c.id,c.name,c.address,c.phone FROM crm_customer c
            WHERE c.active AND c.phone IN (
                SELECT phone FROM online_request WHERE state IN ('WAITING','AWAITING_REPLY'))
            ORDER BY c.name,c.id
            """).stream()
                .collect(java.util.stream.Collectors.groupingBy(c -> (String) c.get("phone")));
        // Someone who changed their mind sends the form again. Without a hint both hours could land in the calendar.
        var sent = rows.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        row -> row.get("phone"), java.util.stream.Collectors.counting()));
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
        var schedule = schedule(hours);
        var saved = offers(null);
        var areas = WroclawAreas.options(schedule.districts());
        for (var row : rows) {
            long district = (Long) row.get("district_id");
            WroclawAreas.match((String) row.get("address"), areas)
                    .filter(a -> a.id() != district)
                    .ifPresent(a -> row.put("checkArea", a.label()));
            row.put(
                    "areaKnown",
                    row.get("address") == null
                            || WroclawAreas.match((String) row.get("address"), areas)
                                    .isPresent());
            row.put("origin", new Origin((String) row.get("channel"), (String) row.get("landing")));
            row.put("repeated", sent.get(row.get("phone")) > 1);
            row.put("visit", visits.get(row.get("phone")));
            var offer = saved.get(row.get("id"));
            row.put("offer", offer);
            row.put("discounted", offer != null && offer.discounted());
            // Someone who has already lowered a price may have included the discount in it.
            row.put(
                    "reduced",
                    offer != null
                            && offer.lines().stream().anyMatch(l -> l.change().signum() < 0));
            boolean unfolded = row.get("id").equals(open);
            row.put("open", unfolded);
            row.put(
                    "amount",
                    offer != null
                            ? offer.total()
                            : ((BigDecimal) row.get("price"))
                                    .multiply((BigDecimal) row.get("quantity"))
                                    .setScale(2, java.math.RoundingMode.HALF_UP));
            row.put(
                    "scope",
                    offer == null
                            ? row.get("service")
                            : offer.lines().get(0).name()
                                    + (offer.lines().size() > 1
                                            ? " + " + (offer.lines().size() - 1)
                                            : ""));
            var matches = candidates.getOrDefault(row.get("phone"), List.of());
            row.put("candidates", matches);
            if (matches.size() == 1) {
                var match = matches.get(0);
                if (row.get("customer_name").toString().equalsIgnoreCase((String) match.get("name"))
                        && match.get("address").toString().equalsIgnoreCase((String) row.get("address")))
                    row.put("matched", match.get("id"));
            }
            if (row.get("requested") instanceof java.sql.Timestamp t) row.put("requested", t.toLocalDateTime());
            try {
                if (offer == null)
                    offer = Offer.calculate(
                            schedule.services(),
                            Map.of((Long) row.get("service_id"), (BigDecimal) row.get("quantity")),
                            Map.of());
                // The message for the client also exists before the owner saves a quote. It starts from the catalogue
                // price.
                row.put("proposal", offer);
                if (!Boolean.TRUE.equals(row.get("discounted"))) row.put("cheaper", offer.cheaper());
                var planned = plan(schedule, offer, (Long) row.get("district_id"));
                row.put("minutes", planned.minutes());
                var free = planned.free();
                row.put("nearTimes", free.stream().filter(planned::near).collect(java.util.stream.Collectors.toSet()));
                var times = new ArrayList<LocalDateTime>();
                if (row.get("requested") instanceof LocalDateTime t && free.contains(t)) {
                    times.add(t);
                    row.put("valid", true);
                    row.put("near", planned.near(t));
                }
                if (!unfolded) {
                    row.put("times", List.of());
                    continue;
                }
                var alternatives = new ArrayList<Suggestion>();
                var dates = new HashSet<LocalDate>();
                for (var t : free) {
                    if (!dates.add(t.toLocalDate())) continue;
                    var fit = schedule.policy().assess(schedule.busy(), t, planned.minutes(), district);
                    alternatives.add(new Suggestion(
                            t,
                            fit.reason() + (planned.near(t) ? " · dzień z rabatem " + Offer.NEAR_DISCOUNT + "%" : "")));
                    if (!times.contains(t)) times.add(t);
                    if (alternatives.size() == 3) break;
                }
                row.put("suggestions", alternatives);
                var options = new LinkedHashSet<>(times);
                free.stream().sorted().forEach(options::add);
                row.put("times", List.copyOf(options));
            } catch (IllegalArgumentException unavailable) {
                row.put("times", List.of());
            }
        }
        return new Inbox(rows, hours);
    }

    public byte[] photo(long id) {
        return db
                .query("SELECT photo FROM online_request WHERE id=? AND photo IS NOT NULL", (r, i) -> r.getBytes(1), id)
                .stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    @Transactional
    public Long decide(long id, boolean decline, LocalDateTime selected, BigDecimal price, Long customerChoice) {
        return decide(id, decline, selected, price, customerChoice, 0);
    }

    @Transactional
    public Long decide(
            long id, boolean decline, LocalDateTime selected, BigDecimal price, Long customerChoice, int revision) {
        return decide(id, decline, selected, price, customerChoice, revision, "UNKNOWN");
    }

    @Transactional
    public Long decide(
            long id,
            boolean decline,
            LocalDateTime selected,
            BigDecimal price,
            Long customerChoice,
            int revision,
            String source) {
        return decide(id, decline, selected, price, customerChoice, revision, source, false);
    }
    /** @param discount take the district discount off a quote agreed before the date was known */
    @Transactional
    public Long decide(
            long id,
            boolean decline,
            LocalDateTime selected,
            BigDecimal price,
            Long customerChoice,
            int revision,
            String source,
            boolean discount) {
        lock();
        var q = db.queryForList("""
            SELECT q.revision,q.service_id,q.quantity,q.district_id,q.phone,q.customer_name,q.address,d.name AS district
            FROM online_request q JOIN district d ON d.id=q.district_id
            WHERE q.id=? AND q.state IN ('WAITING','AWAITING_REPLY')
            """, id).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Zgłoszenie zostało już obsłużone. Odśwież listę."));
        if ((int) q.get("revision") != revision)
            throw new IllegalArgumentException("Wycena została zmieniona. Sprawdź aktualną kwotę.");
        if (decline) {
            db.update("UPDATE online_request SET state='DECLINED' WHERE id=?", id);
            return null;
        }
        if (q.get("address") == null)
            throw new IllegalArgumentException("Uzupełnij adres wizyty przed zatwierdzeniem terminu.");
        long service = ((Number) q.get("service_id")).longValue();
        var qty = (BigDecimal) q.get("quantity");
        var schedule = schedule(hours());
        var offer = offers(id).get(id);
        boolean cheaper = offer != null && offer.discounted();
        if (offer == null) {
            if (revision != 0 || price == null || price.signum() < 0 || price.scale() > 2)
                throw new IllegalArgumentException("Sprawdź wycenę.");
            var initial = Offer.calculate(schedule.services(), Map.of(service, qty), Map.of());
            offer = Offer.calculate(
                    schedule.services(),
                    Map.of(service, qty),
                    Map.of(service, price.subtract(initial.lines().get(0).base())));
        }
        var plan = plan(schedule, offer, (Long) q.get("district_id"));
        if (selected == null || !plan.free().contains(selected))
            throw new IllegalArgumentException("Godzina niedostępna. Uzgodnij nowy termin z klientem.");
        if (discount) {
            if (!plan.near(selected))
                throw new IllegalArgumentException(
                        "Ten dzień nie ma już rabatu za dzielnicę. Otwórz zgłoszenie ponownie i sprawdź cenę.");
            if (cheaper)
                throw new IllegalArgumentException("Rabat za dzielnicę jest już w cenie. Otwórz zgłoszenie ponownie.");
            offer = offer.cheaper();
        }
        // Zero explicitly selects a new card when several people share a phone.
        var matches = db.queryForList(
                "SELECT id FROM crm_customer WHERE active AND phone=? ORDER BY id FOR UPDATE",
                Long.class,
                q.get("phone"));
        if (customerChoice == null && !matches.isEmpty())
            throw new IllegalArgumentException("Wybierz kartotekę klienta lub utwórz nową.");
        Long customer = customerChoice != null && customerChoice != 0 ? customerChoice : null;
        if (customer != null && !matches.contains(customer))
            throw new IllegalArgumentException(
                    "Kartoteka jest nieaktywna lub numer telefonu się zmienił. Wybierz ponownie.");
        long booking = records.book(
                UUID.randomUUID(),
                selected.toLocalDate(),
                selected.toLocalTime(),
                customer,
                (String) q.get("customer_name"),
                (String) q.get("phone"),
                (String) q.get("address"),
                offer.quantities(),
                offer.prices(),
                Map.of(),
                customer == null ? pl.nclean.crm.records.CustomerAcquisitionSource.normalize(source) : "UNKNOWN",
                "",
                "Zgłoszenie online nr " + id + " · " + q.get("district")
                        + (discount ? " · rabat " + Offer.NEAR_DISCOUNT + "% za dzielnicę" : ""));
        db.update("UPDATE booking SET route_district_id=? WHERE id=?", q.get("district_id"), booking);
        db.update("UPDATE online_request SET state='ACCEPTED',booking_id=? WHERE id=?", booking, id);
        return booking;
    }
}
