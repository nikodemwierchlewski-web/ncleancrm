package pl.nclean.crm.online;

import jakarta.annotation.PreDestroy;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/**
 * Short e-mail to the owner about each new booking request. Works only with mail settings on the server.
 * The request is already saved in CRM, so a mail failure loses nothing and the customer never waits for it.
 * It carries no name, phone or address, because removing a customer in CRM does not reach the owner's mailbox.
 */
@Component
@ConditionalOnProperty("spring.mail.host")
public class BookingNotice {
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("EEEE, d MMMM, HH:mm", Locale.forLanguageTag("pl"));
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(task -> {
        var thread = new Thread(task, "booking-notice");
        thread.setDaemon(true);
        return thread;
    });
    /** Seconds before each next attempt. The last pause repeats, so a mailbox which comes back within two days gets its e-mail. */
    long[] pauses = {60, 600, 3600};

    int attempts = 50;
    private final JdbcTemplate db;
    private final JavaMailSender mail;
    private final String owner, sender, link;
    private volatile boolean failing;

    public BookingNotice(
            JdbcTemplate db,
            JavaMailSender mail,
            @Value("${crm.booking.email}") String owner,
            @Value("${spring.mail.username:}") String sender,
            @Value("${crm.booking.link}") String link) {
        this.db = db;
        this.mail = mail;
        this.owner = owner;
        this.sender = sender.isBlank() ? owner : sender;
        this.link = link;
        if (owner.isBlank())
            LoggerFactory.getLogger(getClass())
                    .warn("Brak crm.booking.email. Właściciel nie dostanie e-maili o rezerwacjach.");
    }

    /** The last e-mail did not go out, so the owner should not wait for one. */
    public boolean failing() {
        return failing;
    }

    public void received(UUID token) {
        if (!owner.isBlank()) worker.execute(() -> send(token, 1));
    }

    private void send(UUID token, int attempt) {
        try {
            var message = message(token);
            if (message != null) mail.send(message);
            // Answered in the meantime, so only the warning for the owner is left to check.
            else if (attempt > 1 && mail instanceof JavaMailSenderImpl server) server.testConnection();
            else return;
            failing = false;
        } catch (Exception error) {
            failing = true;
            LoggerFactory.getLogger(getClass())
                    .warn(
                            "Nie wysłano e-maila o rezerwacji, próba {}. Zgłoszenie jest w CRM. Typ: {}",
                            attempt,
                            error.getClass().getSimpleName());
            if (attempt < attempts)
                worker.schedule(
                        () -> send(token, attempt + 1), pauses[Math.min(attempt, pauses.length) - 1], TimeUnit.SECONDS);
        }
    }

    /** Null when the owner has already answered. */
    SimpleMailMessage message(UUID token) {
        return db
                .query(
                        """
            SELECT q.id,q.requested,d.name AS district,s.name AS service,
                EXISTS(SELECT 1 FROM online_quote_line l WHERE l.request_id=q.id AND l.service_id<>q.service_id) AS more
            FROM online_request q JOIN district d ON d.id=q.district_id JOIN service_definition s ON s.id=q.service_id
            WHERE q.token=? AND q.state='WAITING'
            """,
                        (row, n) -> {
                            var time = row.getObject("requested", LocalDateTime.class);
                            var message = new SimpleMailMessage();
                            message.setFrom(sender);
                            message.setTo(owner);
                            message.setSubject(
                                    (time == null ? "Nowe pytanie o termin" : "Nowa rezerwacja: " + TIME.format(time))
                                            + " · " + row.getString("district"));
                            message.setText(row.getString("service") + (row.getBoolean("more") ? " i inne usługi" : "")
                                    + ", " + row.getString("district") + ".\n"
                                    + (time == null
                                            ? "Klient nie wybrał godziny i czeka na telefon."
                                            : "Godzina czeka na Twoje potwierdzenie.")
                                    + "\n\nTelefon i szczegóły są w CRM:\n" + link + "?open=" + row.getLong("id")
                                    + "#request-" + row.getLong("id") + "\n");
                            return message;
                        },
                        token)
                .stream()
                .findFirst()
                .orElse(null);
    }

    @PreDestroy
    void close() throws InterruptedException {
        worker.shutdown();
        // While the mail is down only the next attempt waits here, perhaps for an hour.
        if (!failing) worker.awaitTermination(10, TimeUnit.SECONDS);
    }
}
