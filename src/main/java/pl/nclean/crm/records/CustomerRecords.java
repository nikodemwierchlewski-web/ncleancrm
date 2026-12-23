package pl.nclean.crm.records;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import pl.nclean.crm.shared.PhoneNumber;
import pl.nclean.crm.shared.SearchText;

/**
 * Customer files: search, one file and every write a customer or a new booking makes to it.
 * CrmRecords stays the entry point and owns the transaction, so a booking and its new customer are saved together.
 */
final class CustomerRecords {
    private static final String MATCHES = SearchText.matches("name") + " OR position(? in phone)>0";
    private static final String ORDER = " ORDER BY active DESC,name,id";

    private final JdbcTemplate db;

    CustomerRecords(JdbcTemplate db) {
        this.db = db;
    }

    List<Map<String, Object>> search(String query) {
        String typed = query == null ? "" : query.strip();
        return db.queryForList("SELECT * FROM crm_customer WHERE erased_at IS NULL AND (" + MATCHES + ")" + ORDER,
                SearchText.words(typed), digits(typed));
    }

    /** One row more than fits on the page tells the screen that there is a next one. */
    List<Map<String, Object>> page(String query, int page, boolean activeOnly) {
        if (query == null || query.length() > 120 || page < 0 || page > 100000)
            throw new IllegalArgumentException("Sprawdź wyszukiwanie i numer strony.");
        String typed = query.strip();
        return db.queryForList("SELECT * FROM crm_customer WHERE erased_at IS NULL AND (NOT ? OR active) AND (" + MATCHES + ")"
                        + ORDER + " LIMIT ? OFFSET ?",
                activeOnly, SearchText.words(typed), digits(typed), activeOnly ? 50 : 26, activeOnly ? 0 : page * 25);
    }

    /** Exact match after the same normalization as saving; an incomplete number simply has no match. */
    List<Map<String, Object>> withPhone(String value) {
        String phone;
        try {
            phone = RecordInput.phone(value);
        } catch (IllegalArgumentException incomplete) {
            return List.of();
        }
        return db.queryForList("SELECT * FROM crm_customer WHERE phone=?" + ORDER + " LIMIT 20", phone);
    }

    Map<String, Object> one(long id) {
        return db.queryForList("SELECT * FROM crm_customer WHERE id=?", id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    /** A new booking may only use a customer who has not been switched off. */
    Map<String, Object> active(long id) {
        return db.queryForList("SELECT * FROM crm_customer WHERE id=? AND active=TRUE", id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Wybierz aktywnego klienta."));
    }

    long save(Long id, long version, String name, String number, String address, String notes, boolean active) {
        String phone = RecordInput.phone(number);
        String shown = RecordInput.text(name, 120, false);
        if (shown.isBlank()) shown = phone;
        String place = RecordInput.text(address, 240, false);
        String remarks = RecordInput.text(notes, 2000, false);
        if (id == null)
            return db.queryForObject("INSERT INTO crm_customer(name,phone,address,notes) VALUES (?,?,?,?) RETURNING id",
                    Long.class, shown, phone, place, remarks);
        RecordInput.changed(db.update("""
                UPDATE crm_customer SET name=?,phone=?,address=?,notes=?,active=?,version=version+1
                WHERE id=? AND version=?
                """, shown, phone, place, remarks, active, id, version));
        return id;
    }

    long saveProfile(CustomerProfileCommand command) {
        if (command.customerType() != null) CustomerType.parse(command.customerType());
        long id = save(command.id(), command.version(), command.name(), command.phone(), command.address(),
                command.notes(), command.active());
        if (command.updateSource()) {
            String source = CustomerAcquisitionSource.normalize(command.source());
            String referral = !source.equals("REFERRAL") || command.referralNote() == null ? "" : command.referralNote().strip();
            if (referral.length() > 200) throw new IllegalArgumentException("Polecenie: maksymalnie 200 znaków.");
            setSource(id, source, referral);
        }
        if (command.customerType() != null)
            db.update("UPDATE crm_customer SET customer_type=? WHERE id=?", command.customerType(), id);
        return id;
    }

    /** Where the customer came from. Values are already checked; the version stays, as it belongs to the profile form. */
    void setSource(long id, String source, String referral) {
        db.update("UPDATE crm_customer SET source=?,referral_note=? WHERE id=?", source, referral, id);
    }

    /** The type chosen for a visit is kept on the customer, unless the file changed after the form was opened. */
    void confirmType(Map<String, Object> customer, CustomerType.Choice choice, boolean justCreated) {
        long version = ((Number) customer.get("version")).longValue();
        if (!justCreated && !Objects.equals(choice.customerVersion(), version))
            throw new IllegalArgumentException("Kartoteka klienta zmieniła się. Wybierz klienta ponownie przed zapisem rodzaju.");
        String type = choice.type().name();
        if (!type.equals(customer.get("customer_type")))
            RecordInput.changed(db.update("UPDATE crm_customer SET customer_type=?,version=version+1 WHERE id=? AND version=?",
                    type, customer.get("id"), version));
    }

    private static String digits(String typed) {
        return PhoneNumber.fragment(typed);
    }
}
