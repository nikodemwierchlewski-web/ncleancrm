package com.example.Ncleanblogapp.services;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.EmailClients;
import com.example.Ncleanblogapp.models.NcleanEmail;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;


/** Poczta firmy NCLEAN: zapytania z formularza i ostrzeżenia o logowaniu. */
@Service
public class NcleanEmailService {

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private EmailClientsService emailClientsService;

    @Value("${spring.mail.username}")
    private String fromMail;

    // Prywatny adres właściciela ustawia się na serwerze, nie w kodzie.
    @Value("${nclean.alert-email:}")
    private String alertMail = "";

    @Value("${nclean.contact-email}")
    private String contactMail;

    @Value("${nclean.crm.contacts:false}")
    private boolean crmContacts;

    private final com.google.common.cache.Cache<String,Boolean> warned = com.google.common.cache.CacheBuilder.newBuilder()
        .expireAfterWrite(java.time.Duration.ofHours(1)).maximumSize(1000).build();

    private static final java.util.Map<String,String> SOURCES = java.util.Map.of(
        "GOOGLE_SEO", "Google, wyszukiwarka", "GOOGLE_MAPS", "Mapy Google", "GOOGLE_ADS", "Reklama Google",
        "SEARCH", "Inna wyszukiwarka", "META", "Facebook / Instagram", "WEBSITE", "Inna strona lub link",
        "DIRECT", "Wejście bezpośrednie");

    static String source(String origin) {
        String[] parts = origin.split("~", 2);
        return SOURCES.containsKey(parts[0]) ? "\n\nSkąd przyszło: " + SOURCES.get(parts[0]) + ", pierwsza strona: " + parts[1] : "";
    }

    /** Powiadomienie w tle, gdy zapytanie jest już zapisane w kolejce do CRM. */
    @Async
    public void sendEmail(NcleanEmail form){
        sendNow(form);
    }

    /** Zapytanie z formularza. „Odpowiedz” w poczcie pisze od razu do klienta. */
    public void sendNow(NcleanEmail form){
        String offer = oneLine(form.getOffer());
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom("\"nclean.pl\" <" + fromMail + ">");
        message.setTo(contactMail);
        message.setSubject("Nowe zapytanie: " + (offer.isEmpty() ? "" : offer + ", ") + oneLine(form.getName()));
        message.setText("Imię: " + oneLine(form.getName()) + "\nTelefon: " + oneLine(form.getTelephone())
            + (form.getEmail().isEmpty() ? "" : "\nE-mail: " + oneLine(form.getEmail()))
            + (offer.isEmpty() ? "" : "\nUsługa: " + offer) + "\n\n" + form.getMessage().strip() + source(form.cleanOrigin())
            + (crmContacts ? "\n\nZapytanie czeka też w CRM: https://nclean.pl/crm/online" : ""));
        try {
            new InternetAddress(form.getEmail(), true);
            message.setReplyTo(form.getEmail());
        } catch (AddressException unusual) {
            // Bez adresu do odpowiedzi wiadomość i tak musi dojść.
        }

        EmailClients emailClients = new EmailClients();
        emailClients.setName(form.getName());
        emailClients.setEmail(form.getEmail());
        emailClients.setTelephone(form.getTelephone());
        try {
            emailClientsService.save(emailClients);
        } catch (RuntimeException failed) {
            LoggerFactory.getLogger(NcleanEmailService.class).warn("Nie dopisano kontaktu do listy klientów. Wiadomość idzie dalej.");
        }
        mailSender.send(message);
    }

    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").strip();
    }

    @Async
    public void sendWarningMessage(String ip, int attempts){
        if (alertMail.isBlank()) {
            LoggerFactory.getLogger(NcleanEmailService.class).warn("Zablokowano logowanie do panelu. Brak adresu CMS_ALERT_EMAIL, nie wysłano ostrzeżenia.");
            return;
        }
        // Jedna wiadomość na godzinę z danego adresu, bez względu na liczbę prób.
        if (warned.asMap().putIfAbsent(ip, true) != null) return;
        SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
        simpleMailMessage.setFrom(fromMail);
        simpleMailMessage.setSubject("NCLEAN: zablokowano logowanie do panelu strony");
        simpleMailMessage.setText("Ktoś wielokrotnie podał złe hasło do panelu nclean.pl.\n\nAdres IP: " + ip
            + "\nLiczba prób do blokady: " + attempts
            + "\n\nTen adres jest zablokowany na dobę od ostatniej próby. Jeśli to nie Ty, nie musisz nic robić.");
        simpleMailMessage.setTo(alertMail);
        mailSender.send(simpleMailMessage);
    }
}
