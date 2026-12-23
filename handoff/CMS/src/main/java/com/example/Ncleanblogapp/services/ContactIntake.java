package com.example.Ncleanblogapp.services;

import com.example.Ncleanblogapp.models.NcleanEmail;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ContactIntake {
    private final JdbcTemplate db;
    private final NcleanEmailService mail;
    private final boolean enabled;

    public ContactIntake(JdbcTemplate db, NcleanEmailService mail,
                         @Value("${nclean.crm.contacts:false}") boolean enabled) {
        this.db=db;
        this.mail=mail;
        this.enabled=enabled;
    }

    public void receive(NcleanEmail form) {
        // Bez CRM wiadomość jest jedynym śladem zapytania, więc klient ma się dowiedzieć, że nie wyszła.
        if (!enabled) {
            mail.sendNow(form);
            return;
        }
        db.update("""
            INSERT INTO nclean_contact_outbox(id,customer_name,phone,email,offer,message,origin)
            VALUES (?,?,?,?,?,?,?)
            """, UUID.randomUUID(), form.getName().strip(), form.getTelephone().strip(),
            form.getEmail().strip(), form.getOffer()==null ? "" : form.getOffer().strip(),
            form.getMessage().strip(), form.cleanOrigin());
        try {
            mail.sendEmail(form);
        } catch (RuntimeException failed) {
            LoggerFactory.getLogger(ContactIntake.class).warn("Nie uruchomiono powiadomienia. Zapytanie zapisano w kolejce.");
        }
    }
}
