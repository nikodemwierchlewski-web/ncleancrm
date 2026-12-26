package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.records.CustomerAcquisitionSource;
import pl.nclean.crm.records.NewBooking;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.FormError;

@Service
@Transactional(readOnly = true)
public class OnlineService {
    private final JdbcTemplate db;
    private final CalendarService calendar;
    private final CrmRecords records;
    private final VisitPlanner planner;
    private final ContactInquiries inquiries;
    private final SavedQuotes quotes;
    private final RequestInbox inbox;

    public OnlineService(JdbcTemplate db, CalendarService calendar, CrmRecords records) {
        this.db = db;
        this.calendar = calendar;
        this.records = records;
        this.planner = new VisitPlanner(db, calendar);
        this.inquiries = new ContactInquiries(db, calendar);
        this.quotes = new SavedQuotes(db);
        this.inbox = new RequestInbox(db, planner, quotes);
    }

    public record Hours(int weekday, LocalTime opens, LocalTime closes, boolean enabled) {
        public String label() {
            return DayOfWeek.of(weekday).getDisplayName(java.time.format.TextStyle.FULL, Locale.forLanguageTag("pl"));
        }
    }

    public List<Hours> hours() {
        return planner.hours();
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

    public List<Map<String, Object>> services() {
        return planner.services();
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

    public Plan plan(long service, BigDecimal qty, long area) {
        return plan(service, qty, area, Map.of());
    }

    /** near: districts with the lower price. hours: free starts of the shortest visit. Nothing about customers. */
    public record PublicDay(String date, List<Long> near, String state, List<String> hours) {}

    /** The first hour a customer can pick for the shortest service in any district. */
    public Optional<LocalDateTime> firstFree() {
        return planner.firstFree();
    }

    /** Three weeks for the website, before the customer picks anything. */
    public List<PublicDay> overview() {
        return planner.overview();
    }

    private Map<Long, BigDecimal> scope(long service, BigDecimal qty, Map<Long, BigDecimal> extras) {
        var all = new LinkedHashMap<>(extras);
        if (all.put(service, qty) != null)
            throw new IllegalArgumentException("Ta sama usługa jest wybrana dwa razy. Podaj łączną ilość.");
        return all;
    }

    public Plan plan(long service, BigDecimal qty, long area, Map<Long, BigDecimal> extras) {
        var schedule = planner.schedule();
        return VisitPlanner.plan(
                schedule, Offer.calculate(schedule.services(), scope(service, qty, extras), Map.of()), area);
    }
    /** Catalogue prices of what the client picked, shown before anything is sent. */
    public Offer price(long service, BigDecimal qty, Map<Long, BigDecimal> extras) {
        return Offer.calculate(services(), scope(service, qty, extras), Map.of());
    }

    /** Client requests that may stay open at once. Quotes prepared by the owner do not use this allowance. */
    static final int PUBLIC_LIMIT = 50;

    /** What the customer filled in on the website. Without a time it is only a question about the date. */
    public record BookingForm(
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal quantity,
            LocalDateTime time,
            byte[] photo,
            Map<Long, BigDecimal> extras,
            Origin origin) {}

    /** False when this form has already been saved, for example after a repeated click. */
    @Transactional
    public boolean submit(BookingForm form) {
        return request(form, null);
    }

    private static String address(String value) {
        if (value == null || value.isBlank()) return null;
        if (value.strip().length() > 240) throw new IllegalArgumentException("Adres może mieć najwyżej 240 znaków.");
        return value.strip();
    }

    private boolean request(BookingForm form, UUID contact) {
        // An absurd quantity stops here, before it reaches the database.
        Offer.quantity(form.quantity);
        lock();
        var scope = scope(form.service, form.quantity, form.extras);
        if (form.name.isBlank() || form.name.length() > 120) throw new IllegalArgumentException("Podaj imię.");
        var place = address(form.address);
        if (form.time != null && place == null)
            throw new IllegalArgumentException("Podaj adres wizyty, aby wybrać termin.");
        var phone = CrmRecords.phone(form.phone);
        // A retry can arrive after acceptance or when the queue has filled up.
        if (alreadySent(form, phone, place)) return false;
        if (contact == null && publicOpen() >= PUBLIC_LIMIT)
            throw new IllegalArgumentException("Lista zgłoszeń jest pełna. Spróbuj później.");
        var schedule = planner.schedule();
        var offer = Offer.calculate(schedule.services(), scope, Map.of());
        var plan = VisitPlanner.plan(schedule, offer, form.area);
        if (form.time != null && !plan.free().contains(form.time))
            throw new IllegalArgumentException("Termin jest już niedostępny. Wybierz inny.");
        boolean near = form.time != null && plan.near(form.time);
        long id = db.queryForObject(
                """
            INSERT INTO online_request(token,customer_name,phone,address,district_id,service_id,quantity,requested,photo,contact_id,channel,landing)
            VALUES(?,?,?,?,?,?,?,?,?,?,?,?) RETURNING id
            """,
                Long.class,
                form.token,
                form.name.strip(),
                phone,
                place,
                form.area,
                form.service,
                form.quantity,
                form.time,
                form.photo,
                contact,
                form.origin.channel(),
                form.origin.landing());
        if (near || !form.extras.isEmpty()) quotes.store(id, 0, near ? offer.nearby() : offer);
        return true;
    }

    /** The same form sent twice is one request; the same token with other data is refused. */
    private boolean alreadySent(BookingForm form, String phone, String place) {
        var same = db.queryForList(
                """
            SELECT customer_name=? AND phone=? AND address IS NOT DISTINCT FROM ? AND district_id=? AND service_id=? AND quantity=?
                AND requested IS NOT DISTINCT FROM ?::timestamp AND photo IS NOT DISTINCT FROM ?::bytea
            FROM online_request WHERE token=?
            """,
                Boolean.class,
                form.name.strip(),
                phone,
                place,
                form.area,
                form.service,
                form.quantity,
                form.time,
                form.photo,
                form.token);
        if (same.isEmpty()) return false;
        var extras = db.queryForList("""
            SELECT l.service_id,l.quantity FROM online_quote_line l JOIN online_request q ON q.id=l.request_id
            WHERE q.token=? AND l.revision=0 AND l.service_id<>q.service_id
            """, form.token);
        if (same.get(0)
                && extras.size() == form.extras.size()
                && extras.stream()
                        .allMatch(line -> ((BigDecimal) line.get("quantity"))
                                        .compareTo(form.extras.getOrDefault(line.get("service_id"), BigDecimal.ZERO))
                                == 0)) return true;
        throw new IllegalArgumentException(
                "To zgłoszenie już do nas dotarło. Aby wysłać kolejne, sprawdź dane i wyślij formularz jeszcze raz.");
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

    public record Editor(String customer, int revision, List<Map<String, Object>> items) {}

    public Editor editor(long id) {
        var q = db.queryForList("""
            SELECT customer_name,revision,service_id,quantity FROM online_request
            WHERE id=? AND state IN ('WAITING','AWAITING_REPLY')
            """, id).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Zgłoszenie jest zamknięte."));
        var previous = quotes.of(id);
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
        quotes.store(id, revision + 1, offer);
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

    @Transactional
    public void acceptContacts(List<Inquiry> rows) {
        inquiries.add(rows);
    }

    public ContactDraft contactDraft(UUID id) {
        return inquiries.draft(id, services());
    }

    public Map<UUID, Long> converted(List<Inquiry> page) {
        return inquiries.converted(page);
    }

    public List<Inquiry> contacts(boolean archive, int page) {
        return inquiries.page(archive, page);
    }

    @Transactional
    public boolean contactState(UUID id, int revision, String state) {
        return inquiries.changeState(id, revision, state);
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
        var lead = inquiries.open(id);
        if (lead.revision() != revision)
            throw new IllegalArgumentException("Zapytanie się zmieniło. Otwórz je ponownie.");
        var offer = checkedOffer(quantities, changes, bases);
        var first = offer.lines().get(0);
        var extras = offer.quantities();
        extras.remove(first.service());
        UUID token = UUID.randomUUID();
        if (!inquiries.changeState(id, revision, "CLOSED"))
            throw new IllegalArgumentException("Zapytanie się zmieniło. Otwórz je ponownie.");
        request(
                new BookingForm(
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
                        lead.origin()),
                id);
        long request = db.queryForObject("""
            UPDATE online_request SET revision=1, state=? WHERE token=? RETURNING id
            """, Long.class, lead.state(), token);
        quotes.store(request, 1, offer);
        return request;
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
        return planner.openings(now);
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
        var hours = hours();
        return new Inbox(inbox.rows(open, hours), hours);
    }

    public byte[] photo(long id) {
        return db
                .query("SELECT photo FROM online_request WHERE id=? AND photo IS NOT NULL", (r, i) -> r.getBytes(1), id)
                .stream()
                .findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    /** Null time means that no hour was chosen. A zero customer means a new file even when the phone is known. */
    public record Acceptance(
            long id,
            int revision,
            LocalDateTime time,
            BigDecimal price,
            Long customer,
            String source,
            boolean discount) {}

    @Transactional
    public void decline(long id, int revision) {
        lock();
        waiting(id, revision);
        db.update("UPDATE online_request SET state='DECLINED' WHERE id=?", id);
    }

    @Transactional
    public long accept(Acceptance choice) {
        lock();
        var request = waiting(choice.id, choice.revision);
        if (request.get("address") == null)
            throw new IllegalArgumentException("Uzupełnij adres wizyty przed zatwierdzeniem terminu.");
        var schedule = planner.schedule();
        var saved = quotes.of(choice.id);
        var offer = saved == null ? agreed(request, choice, schedule.services()) : saved;
        var plan = VisitPlanner.plan(schedule, offer, (Long) request.get("district_id"));
        if (choice.time == null || !plan.free().contains(choice.time))
            throw new IllegalArgumentException("Godzina niedostępna. Uzgodnij nowy termin z klientem.");
        if (choice.discount) {
            if (!plan.near(choice.time))
                throw new IllegalArgumentException(
                        "Ten dzień nie ma już rabatu za dzielnicę. Otwórz zgłoszenie ponownie i sprawdź cenę.");
            if (saved != null && saved.discounted())
                throw new IllegalArgumentException("Rabat za dzielnicę jest już w cenie. Otwórz zgłoszenie ponownie.");
            offer = offer.cheaper();
        }
        var customer = customer((String) request.get("phone"), choice.customer);
        long booking = records.book(new NewBooking(
                UUID.randomUUID(),
                choice.time.toLocalDate(),
                choice.time.toLocalTime(),
                customer,
                (String) request.get("customer_name"),
                (String) request.get("phone"),
                (String) request.get("address"),
                offer.quantities(),
                offer.prices(),
                Map.of(),
                customer == null ? CustomerAcquisitionSource.normalize(choice.source) : "UNKNOWN",
                "",
                "Zgłoszenie online nr " + choice.id + " · " + request.get("district")
                        + (choice.discount ? " · rabat " + Offer.NEAR_DISCOUNT + "% za dzielnicę" : "")));
        db.update("UPDATE booking SET route_district_id=? WHERE id=?", request.get("district_id"), booking);
        db.update("UPDATE online_request SET state='ACCEPTED',booking_id=? WHERE id=?", booking, choice.id);
        return booking;
    }

    private Map<String, Object> waiting(long id, int revision) {
        var request = db.queryForList("""
            SELECT q.revision,q.service_id,q.quantity,q.district_id,q.phone,q.customer_name,q.address,d.name AS district
            FROM online_request q JOIN district d ON d.id=q.district_id
            WHERE q.id=? AND q.state IN ('WAITING','AWAITING_REPLY')
            """, id).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Zgłoszenie zostało już obsłużone. Odśwież listę."));
        if ((int) request.get("revision") != revision)
            throw new IllegalArgumentException("Wycena została zmieniona. Sprawdź aktualną kwotę.");
        return request;
    }

    /** Without a saved quote the price typed in next to the hour counts for the one service of the request. */
    private static Offer agreed(Map<String, Object> request, Acceptance choice, List<Map<String, Object>> services) {
        var price = choice.price;
        if (choice.revision != 0 || price == null || price.signum() < 0 || price.scale() > 2)
            throw new IllegalArgumentException("Sprawdź wycenę.");
        long service = ((Number) request.get("service_id")).longValue();
        var scope = Map.of(service, (BigDecimal) request.get("quantity"));
        var listed = Offer.calculate(services, scope, Map.of()).lines().get(0).base();
        return Offer.calculate(services, scope, Map.of(service, price.subtract(listed)));
    }

    private Long customer(String phone, Long choice) {
        var known = db.queryForList(
                "SELECT id FROM crm_customer WHERE active AND phone=? ORDER BY id FOR UPDATE", Long.class, phone);
        if (choice == null && !known.isEmpty())
            throw new IllegalArgumentException("Wybierz kartotekę klienta lub utwórz nową.");
        // Zero explicitly selects a new card when several people share a phone.
        if (choice == null || choice == 0) return null;
        if (!known.contains(choice))
            throw new IllegalArgumentException(
                    "Kartoteka jest nieaktywna lub numer telefonu się zmienił. Wybierz ponownie.");
        return choice;
    }
}
