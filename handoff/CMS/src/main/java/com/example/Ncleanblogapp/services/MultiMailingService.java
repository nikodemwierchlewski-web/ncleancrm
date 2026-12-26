package com.example.Ncleanblogapp.services;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.models.Subscriber;

import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;

/** Wysyłka newslettera do wszystkich zapisanych, paczkami po sto osób. */
@Service
@RequiredArgsConstructor
public class MultiMailingService {
    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(MultiMailingService.class);

    private final JavaMailSender javaMailSender;
    private final EmailNarcoClientsService emailNarcoClientsService;
    private final ScheduledExecutorService later = Executors.newSingleThreadScheduledExecutor();

    /** Wynik wysyłki: ile osób jest na liście, do ilu już poszło i czy reszta wychodzi w tle. */
    public record Sent(int all, int now, boolean more) {}

    /** Osoby, które zgodziły się na newsletter. Jeden zły adres zatrzymałby całą paczkę, więc go pomijamy. */
    public List<String> recipients() {
        return emailNarcoClientsService.subscribers().stream().filter(Subscriber::approved).map(Subscriber::email)
            .filter(MultiMailingService::usable).distinct().toList();
    }

    private static boolean usable(String email) {
        try {
            new InternetAddress(email, true);
            return true;
        } catch (AddressException | NullPointerException wrong) {
            return false;
        }
    }

    /** Pierwsza paczka idzie od razu, żeby kłopot z pocztą było widać na ekranie. Kolejne wychodzą w tle co dwie sekundy. */
    public Sent executeMail(NewsletterBody message) {
        List<String> all = recipients();
        if (all.isEmpty()) return new Sent(0, 0, false);
        int now = sendMultiMail(batch(all, 0), message), batches = (all.size() + BATCH - 1) / BATCH;
        for (int i = 1; now > 0 && i < batches; i++) {
            List<String> next = batch(all, i);
            later.schedule(() -> sendMultiMail(next, message), i * 2, TimeUnit.SECONDS);
        }
        return new Sent(all.size(), now, batches > 1);
    }

    private static List<String> batch(List<String> all, int number) {
        return all.subList(number * BATCH, Math.min((number + 1) * BATCH, all.size()));
    }

    /** Zwraca, do ilu osób poczta przyjęła wiadomość. */
    int sendMultiMail(List<String> addresses, NewsletterBody content) {
        try {
            MimeMessage message = javaMailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "utf-8");

            helper.setFrom(PoloNarcoMailService.FROM);
            helper.setBcc(addresses.toArray(new String[0])); // Lista odbiorców
            helper.setSubject(content.getTitle());
            helper.setText(content.getBody() + PoloNarcoMailService.POLO_FOOTER, true);

            javaMailSender.send(message);
            log.info("Wysłano paczkę: {} odbiorców", addresses.size());
            return addresses.size();
        } catch (MessagingException | MailException e) {
            // Treść błędu potrafi zawierać adresy odbiorców.
            int accepted = accepted(e);
            log.error("Nie wysłano do {} z {} odbiorców, {}", addresses.size() - accepted, addresses.size(), e.getClass().getSimpleName());
            return accepted;
        }
    }

    /** Poczta potrafi odrzucić kilka adresów, a do pozostałych wysłać. */
    private static int accepted(Exception failure) {
        int accepted = 0;
        if (failure instanceof MailSendException some)
            for (Exception reason : some.getMessageExceptions())
                if (reason instanceof SendFailedException partial && partial.getValidSentAddresses() != null) accepted += partial.getValidSentAddresses().length;
        return accepted;
    }
}
