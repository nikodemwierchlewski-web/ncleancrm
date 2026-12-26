package pl.nclean.crm.records;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Read-only reminder of what was agreed for a customer's latest visit. Never copied without the owner's click. */
@Service
public class LastVisitNotes {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    /** {@code visit} names the day and address, because floor or parking details belong to that place only. */
    public record Note(String text, String visit) {}

    private final JdbcTemplate db;

    public LastVisitNotes(JdbcTemplate db) {
        this.db = db;
    }

    public Map<Long, Note> latest(Collection<Long> customers) {
        if (customers.isEmpty()) return Map.of();
        var notes = new HashMap<Long, Note>();
        db.query(
                "SELECT DISTINCT ON (customer_id) customer_id,day,address,work_note FROM booking WHERE removed_at IS NULL AND status<>'CANCELLED' AND btrim(work_note)<>'' AND customer_id IN ("
                        + String.join(",", Collections.nCopies(customers.size(), "?"))
                        + ") ORDER BY customer_id,day DESC,starts DESC,id DESC",
                row -> {
                    notes.put(
                            row.getLong("customer_id"),
                            note(
                                    row.getString("work_note"),
                                    row.getObject("day", LocalDate.class),
                                    row.getString("address")));
                },
                customers.toArray());
        return notes;
    }
    /** The district already chosen for a visit at the customer's current address. */
    public Map<Long, Long> districts(Collection<Long> customers) {
        if (customers.isEmpty()) return Map.of();
        var found = new HashMap<Long, Long>();
        db.query(
                "SELECT DISTINCT ON (b.customer_id) b.customer_id,b.route_district_id FROM booking b JOIN crm_customer c ON c.id=b.customer_id AND c.address=b.address JOIN district d ON d.id=b.route_district_id AND d.active WHERE b.removed_at IS NULL AND b.customer_id IN ("
                        + String.join(",", Collections.nCopies(customers.size(), "?"))
                        + ") ORDER BY b.customer_id,b.day DESC,b.starts DESC,b.id DESC",
                row -> {
                    found.put(row.getLong("customer_id"), row.getLong("route_district_id"));
                },
                customers.toArray());
        return found;
    }

    private static Note note(String text, LocalDate day, String address) {
        return new Note(
                text.strip(), DAY.format(day) + (address == null || address.isBlank() ? "" : " · " + address.strip()));
    }
}
