package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.online.OnlineService.ContactDraft;
import pl.nclean.crm.online.OnlineService.Inquiry;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.shared.WroclawAreas;

/** Questions sent through the contact form on the website, before they become a request with a quote. */
final class ContactInquiries {
    private final JdbcTemplate db;
    private final CalendarService calendar;

    ContactInquiries(JdbcTemplate db, CalendarService calendar) {
        this.db = db;
        this.calendar = calendar;
    }

    void add(List<Inquiry> rows) {
        db.batchUpdate(
                """
            INSERT INTO contact_inquiry(id,submitted_at,customer_name,phone,email,offer,message,channel,landing)
            VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO NOTHING
            """,
                rows.stream()
                        .map(row -> new Object[] {
                            row.id(),
                            Timestamp.from(row.submitted()),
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

    ContactDraft draft(UUID id, List<Map<String, Object>> services) {
        var lead = open(id);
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
        for (var service : services) ids.put((String) service.get("name"), (Long) service.get("id"));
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
                JOIN service_category c ON s.category_id=c.id""", (RowCallbackHandler) rs -> {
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

    Inquiry open(UUID id) {
        return db.query("""
            SELECT id,submitted_at,customer_name,phone,email,offer,message,state,revision,channel,landing
            FROM contact_inquiry WHERE id=? AND state<>'CLOSED'
            """, this::readInquiry, id).stream()
                .findFirst()
                .orElseThrow(
                        () -> new IllegalArgumentException("Zapytanie jest już zamknięte lub przekazane do wyceny."));
    }

    private Inquiry readInquiry(ResultSet rs, int index) throws SQLException {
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

    Map<UUID, Long> converted(List<Inquiry> page) {
        var links = new HashMap<UUID, Long>();
        db.query(
                "SELECT contact_id,id FROM online_request WHERE contact_id=ANY(?::uuid[])",
                (RowCallbackHandler) rs -> links.put(rs.getObject(1, UUID.class), rs.getLong(2)),
                (Object) page.stream().map(Inquiry::id).toArray(UUID[]::new));
        return links;
    }

    List<Inquiry> page(boolean archive, int page) {
        String filter = archive ? "state='CLOSED' AND erased_at IS NULL" : "state<>'CLOSED'";
        return db.query("""
            SELECT id,submitted_at,customer_name,phone,email,offer,message,state,revision,channel,landing
            FROM contact_inquiry WHERE %s ORDER BY submitted_at DESC,id LIMIT 11 OFFSET ?
            """.formatted(filter), this::readInquiry, 10L * page);
    }

    boolean changeState(UUID id, int revision, String state) {
        if (!Set.of("WAITING", "AWAITING_REPLY", "CLOSED").contains(state)) return false;
        return db.update("""
            UPDATE contact_inquiry SET state=?,revision=revision+1
            WHERE id=? AND revision=? AND erased_at IS NULL AND state<>? AND (state<>'CLOSED' OR ?='WAITING')
            AND NOT EXISTS (SELECT 1 FROM online_request WHERE contact_id=contact_inquiry.id)
            """, state, id, revision, state, state) == 1;
    }
}
