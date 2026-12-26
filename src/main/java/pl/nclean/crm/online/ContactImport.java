package pl.nclean.crm.online;

import java.util.Properties;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "crm.contact.enabled", havingValue = "true")
public class ContactImport {
    private final JdbcTemplate source;
    private final OnlineService target;
    private volatile boolean unavailable;

    public ContactImport(
            OnlineService target,
            @Value("${crm.contact.url}") String url,
            @Value("${crm.contact.username}") String user,
            @Value("${crm.contact.password}") String password) {
        this.target = target;
        var props = new Properties();
        props.setProperty("user", user);
        props.setProperty("password", password);
        props.setProperty("connectTimeout", "3");
        props.setProperty("socketTimeout", "8");
        source = new JdbcTemplate(new DriverManagerDataSource(url, props));
        source.setQueryTimeout(5);
    }

    public boolean unavailable() {
        return unavailable;
    }

    @Scheduled(fixedDelayString = "${crm.contact.delay-ms:20000}")
    public void sync() {
        try {
            transfer(source, target);
            unavailable = false;
        } catch (RuntimeException error) {
            if (!unavailable)
                LoggerFactory.getLogger(ContactImport.class)
                        .warn(
                                "Nie udało się pobrać kontaktów z CMS. Kolejna próba automatyczna. Typ: {}",
                                error.getClass().getSimpleName());
            unavailable = true;
        }
    }

    // No ambient transaction: target commits before the independent CMS acknowledgement.
    static void transfer(JdbcTemplate source, OnlineService target) {
        var rows = source.query(
                """
            SELECT id, submitted_at, customer_name, phone, email, offer, message, origin
            FROM nclean_contact_outbox ORDER BY submitted_at,id LIMIT 50
            """,
                (rs, i) -> new OnlineService.Inquiry(
                        rs.getObject(1, UUID.class),
                        rs.getTimestamp(2).toInstant(),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getString(7),
                        "WAITING",
                        0,
                        Origin.parse(rs.getString(8))));
        if (rows.isEmpty()) return;
        target.acceptContacts(rows);
        source.batchUpdate(
                "DELETE FROM nclean_contact_outbox WHERE id=?",
                rows.stream().map(row -> new Object[] {row.id()}).toList());
    }
}
