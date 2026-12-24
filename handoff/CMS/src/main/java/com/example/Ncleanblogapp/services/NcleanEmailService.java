package com.example.Ncleanblogapp.services;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.EmailClients;
import com.example.Ncleanblogapp.models.FishWebEmail;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.models.NcleanEmail;
import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.models.PoloNarcoMail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;



@Service
public class NcleanEmailService {

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private EmailClientsService emailClientsService;

    @Autowired
    private EmailNarcoClientsService emailNarcoClientsService;

    @Autowired
    private NewsletterBodyService newsletterBodyService;
    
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

    private String footerEmail = "<br><br><br><div style="+"font-size:6px;font-weight:200;color:gray"+">Otrzymujesz ta wiadomosc poniewaz jestes subskrybentem POLONARKO. W przypadku, w ktorym nie chcesz juz otrzymywac wiadomosci mozesz odwiedzic link w celu cofniecia subskrypcji: <a href="+"https://polonarko.com/marketingowe-cofanie/"+">Cofnij subskrybcje</a>. W przypadku w ktorym chcesz zmodyfikowac swoje dane wejdz w link: <a href="+"https://polonarko.com/marketingowe-zmiana/"+">Zmien dane osobowe"+"</div>";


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
        public void sendPoloNarcoMail(PoloNarcoMail mailStructure) throws MessagingException {
            String setToMail = "polonarkoclothing@gmail.com";
            String subjectMail = "Otrzymałeś message że trzeba zrobić package!";
            SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
            simpleMailMessage.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
            simpleMailMessage.setSubject(subjectMail);
            simpleMailMessage.setText("Czołem niewolniku! \n\n" + "Nowa osoba chce dołączyć do ekipy: "+mailStructure.getName()+ "\n\n Adres email: "+mailStructure.getEmail()+"\n\nNumer telefonu: "+mailStructure.getTelephone());
            simpleMailMessage.setTo(setToMail);

            // NarcoEmailClients narcoEmailClients = new NarcoEmailClients();
            // narcoEmailClients.setName(mailStructure.getName());
            // narcoEmailClients.setEmail(mailStructure.getEmail());
            // narcoEmailClients.setTelephone(mailStructure.getTelephone());
            // narcoEmailClients.setApprovalDate(LocalDateTime.now());
            // narcoEmailClients.setApproved(true);
            // emailNarcoClientsService.save(narcoEmailClients);

            mailSender.send(simpleMailMessage);

            // sendPoloNarcoResponse(mailStructure);


            
        }


        @Async
        public void sendWarningMessage(FishWebEmail mailStructure){
            if (alertMail.isBlank()) {
                LoggerFactory.getLogger(NcleanEmailService.class).warn("Zablokowano logowanie do panelu. Brak adresu CMS_ALERT_EMAIL, nie wysłano ostrzeżenia.");
                return;
            }
            // Jedna wiadomość na godzinę z danego adresu, bez względu na liczbę prób.
            if (warned.asMap().putIfAbsent(String.valueOf(mailStructure.getIp()), true) != null) return;
            SimpleMailMessage simpleMailMessage = new SimpleMailMessage();
            simpleMailMessage.setFrom(fromMail);
            simpleMailMessage.setSubject("NCLEAN: zablokowano logowanie do panelu strony");
            simpleMailMessage.setText("Ktoś wielokrotnie podał złe hasło do panelu nclean.pl.\n\nAdres IP: " + mailStructure.getIp()
                + "\nLiczba prób do blokady: " + mailStructure.getAccessNumbers()
                + "\n\nTen adres jest zablokowany na dobę od ostatniej próby. Jeśli to nie Ty, nie musisz nic robić.");
            simpleMailMessage.setTo(alertMail);
            mailSender.send(simpleMailMessage);
        }

        @Async
        public void sendPoloNarcoResponse(String email) throws MessagingException{
            String setToMail = email;
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage,"utf-8");
            List<NewsletterBody> optionalNewsletterBody = newsletterBodyService.getNewsletterBody();
            // if(!optionalNewsletterBody.isEmpty()){
            //     String htmlSubject = optionalNewsletterBody.get(0).getTitle();
            //     String htmlMessage = optionalNewsletterBody.get(0).getBody();
            //     helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
            //     helper.setText(htmlMessage, true);
            //     helper.setTo(setToMail);
            //     helper.setSubject(htmlSubject);
            //     mailSender.send(mimeMessage);
            // }
            if(!optionalNewsletterBody.isEmpty()){
                String htmlSubject = optionalNewsletterBody.get(0).getTitle();
                String htmlMessage = optionalNewsletterBody.get(0).getBody();
                helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
                helper.setTo(setToMail);
                helper.setSubject(htmlSubject);
                helper.setText(htmlMessage + footerEmail, true);
                mailSender.send(mimeMessage);
            }
        
        }

        // Wysylanie wiadomosci do uzytkownika z kodem autoryzacyjnym DELETE!
        @Async
        public void sendAuthMailToUser(String email, String authCode) throws MessagingException{
            // DO zrobienia ciało wiadomości!
            // String firstTry = "Jest nam bardzo przykro z powodu twojego odejścia z komitywu <b>POLONARKO</b>.<br><br>\r\n" + //
            //                     "Decydując się na ten krok <b>odbierasz sobie możliwość otrzymywania zniżek</b> czy bycia <b>na bieżąco z aktywnościami komitywu</b>.<br><br>\r\n" + //
            //                     "Przemyśl to dobrze czy warto sobie <b>odbierać</b> szanse na potencjalną szansę bycia częścią zajebistej zajawki.<br><br>\r\n" + //
            //                     "Jeżeli jesteś zdecydowany/zdecydowana na opuszczenie tego grona wejdź pod link poniżej:<br>\r\n" + //
            //                     "<a href=\"LinkDoPotwierdzeniaOperacji\">LinkDoPotwierdzeniaOperacji</a><br><br>\r\n" + //
            //                     "<b>Oraz wpisz kod poniżej aby potwierdzić operację:</b><br>\r\n" + //
            //                     "<b>KodAutoryzacyjny</b><br><br>\r\n" + //
            //                     "Uwaga: Kod jest ważny <b>tylko 15 minut</b> więc jak się rozmyślisz to możesz ponowić prośbę pod linkiem:<br>\r\n" + //
            //                     "<a href=\"LinkDoProsbyOUsuniecie\">LinkDoProsbyOUsuniecie</a><br><br>\r\n" + //
            //                     "W przypadku przekroczenia liczby prób <b>(maksymalnie 3)</b>, zadanie jest blokowane na 24h! W przypadku błędnego działania mechanizmu prosimy o kontakt pod adresem email:<br>\r\n" + //
            //                     "<a href=\"mailto:MailDoPolonarko\">MailDoPolonarko</a>";
            String sformatowanyTekst = "Jest nam bardzo przykro z powodu twojego odejścia z komitywu <b>POLONARKO</b>.<br><br>"
                                        + "Decydując się na ten krok <b>odbierasz sobie możliwość otrzymywania zniżek</b> czy bycia <b>na bieżąco z aktywnościami komitywu</b>.<br><br>"
                                        + "Przemyśl to dobrze czy warto sobie <b>odbierać</b> szanse na potencjalną szansę bycia częścią zajebistej zajawki.<br><br>" + "Jeżeli jesteś zdecydowany/zdecydowana na opuszczenie tego grona wejdź pod link poniżej:<br>"
                                        + "<a href="+"https://polonarko.com/marketingowe-cofanie-auth/"+">Potwierdź operacje usunięcia</a><br><br>" +
                                        "<b>Oraz wpisz kod poniżej aby potwierdzić operację:</b><br>" 
                                        + "Kod autoryzacyjny: <b>"+ authCode + "</b><br>" 
                                        + "Uwaga: Kod jest ważny <b>tylko 15 minut</b> więc jak się rozmyślisz to możesz ponowić prośbę pod linkiem:<br>" +
                                        "<a href="+"https://polonarko.com/marketingowe-cofanie/"+">Ponów próbę usunięcia!</a><br><br>" 
                                        + "W przypadku przekroczenia liczby prób <b>(maksymalnie 3)</b>, zadanie jest blokowane na 24h! W przypadku błędnego działania mechanizmu prosimy o kontakt pod adresem email:<br>" +
                                        "<a href="+"mailto:komityw@polonarko.com"+">Napisz do komitywu</a>"+"<br><br>" + 
                                        "Do tego czasu z fartem mordeczko!<br><br>" +
                                        "<b>Ekipa POLONARKO</b>" + footerEmail;
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage,"utf-8");
            helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
            helper.setTo(email);
            helper.setSubject("Opuszczasz komityw POLONARKO?!");
            helper.setText(sformatowanyTekst,true);
            mailSender.send(mimeMessage);
        }



    // Wiadomość wysyłana po usunięciu danych DELETE
    @Async
    public void sendConfirmDeleteMailToUser(String email) throws MessagingException{
        String sformatowanyTekst = "To już potwierdzone...<br><br>" +
                                   "<b>Opuściłeś komityw POLONARKO!</b> <br><br>" +
                                   "Szkoda że to się tak skończyło.. Ale nie ma tego złego co by na dobre nie wyszło!" +
                                   "Gdybyś jednak chciał/chciała do nas powrócić, link do dołączenia jest poniżej:<br><br><br>" +
                                   "<a href=" +"https://polonarko.com/" + ">STRONA POLONARKO</a><br><br>" +
                                   "Do tego czasu z fartem mordeczko!<br><br>" +
                                   "<b>Ekipa POLONARKO</b>" + footerEmail;
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage,"utf-8");
        helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
        helper.setSubject("Opuściłeś komity POLONARKO!");
        helper.setTo(email);
        helper.setText(sformatowanyTekst,true);
        mailSender.send(mimeMessage);

    }

    // Wysyłanie wiadomości do administratora po usunięciu danych osobowych DELETE!
    @Async
    public void sendConfirmDeleteMailToAdmin(String email) throws MessagingException{
        String sformatowanyTekst = "Czołem niewolniku!<br><br>" + 
                                    "Właśnie ktoś spierdolił z komitywu POLONARKO<br><br>" +
                                    "Zaktualizuj swoje używane listy danych osobowych usuwając dane należące do danego adresu email:<br><br>" +
                                    "<b>" + email +"</b><br>" +
                                    "<b>SSIJ PAŁE<b><br>" +
                                    "<b>PUCUJ LAMPE<b><br>" + 
                                    "Pozdrawiamy,<br>" +
                                    "Twój jedyny i niepowtarzalny<br>" +
                                    "<b>Zespół FishWeB</b>";
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage,"utf-8");
        helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
        helper.setSubject("Niewolniku ktoś opuścił POLONARKO");
        helper.setTo("komityw@polonarko.com");
        helper.setText(sformatowanyTekst,true);
        mailSender.send(mimeMessage);
    // try {
    //     MimeMessage message = mailSender.createMimeMessage();
    //     MimeMessageHelper helper = new MimeMessageHelper(message,true);
    //     helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
    //     helper.setSubject("Żądanie usunięcia danych osobowych POLONARKO!");
    //     helper.setText(email,true);

    //     mailSender.send(message);
    //     System.out.println("Wysłano wiadomość o żądaniu danych osobowych z bazy do administratora!");
    // } catch(MessagingException e){
    //     System.out.println(e);
    // }
}


    // Wysyłka authCode na zmianę danych MODIFY
    @Async
    public void sendAuthCodeToModifyData(String email,String authCode) throws MessagingException{
        String sformatowanyTekst = "Doszły nas słuchy że chcesz zmienić namiary na siebie w komitywie <b>POLONARKO</b>.<br><br>"
        + "Dziękujemy że puszczasz nam sygnał! W komitywie cenimy sobie <b>lojalność</b>.<br><br>"
        + "Aby dokonać zmiany danych osobowych musisz wejść w link poniżej:<br><br>"
        + "<a href=" + "https://polonarko.com/marketingowe-zmiana-auth/"+ ">Link Do Zmiany Danych osobowych</a><br><br>" +
        "<b>Wypełnić formularz tymi informacjami które się zmieniły</b>. Jeżeli np. imie się nie zmieniło możesz pozostawić pole puste (dotyczy to wszystkich pól formularza)<br>"
        + "<b>Wpisz kod autoryzacyjny który znajduje się poniżej w ostatnie pole formularza:</b><br><br>"
        + "Kod autoryzacyjny: <b>"+ authCode + "</b><br><br>" 
        + "Uwaga: Kod jest ważny <b>tylko 12 godzin</b> jeżeli z jakiegoś powodu nie otrzymałeś kodu wejdź w link poniżej i ponów prosbę o zmianę danych:<br>" +
        "<a href=" + "https://polonarko.com/marketingowe-zmiana/" +">Zmień dane osobowe</a><br><br>" 
        + "W przypadku przekroczenia liczby prób <b>(maksymalnie 2)</b>, żądanie jest blokowane na 24h! W przypadku błędnego działania mechanizmu prosimy o kontakt pod adresem email:<br>" +
        "<a href=" + "mailto:komityw@polonarko.com" +">Napisz wiadomość do komitywu</a>" +
        "<br>Do tego czasu z fartem mordeczko!<br><br>" +
        "<b>Ekipa POLONARKO</b>" + footerEmail;
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage,"utf-8");
        helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
        helper.setTo(email);
        helper.setSubject("Zmiana namiaru w komitywie POLONARKO?!");
        helper.setText(sformatowanyTekst,true);
        mailSender.send(mimeMessage);
    }


    // Wysyłka wiadomości po udanej zmianie danych do użytkownika MODIFY
    @Async
    public void sendConfirmMessageAfterModify(String email) throws MessagingException{
        String sformatowanyTekst = "Potwierdzamy!!<br><br>" +
                                   "<b>Twoje dane osobowe zostały zmianione!</b> <br><br>" +
                                   "Dziękujemy za cynk o zmianie namiarów na twoją osobę!" +
                                   "Gdybyś miał/ miała uwagę co do działania komitywu zawsze możesz napisać do nas z linku poniżej:<br><br><br>" +
                                   "<a href=" + "mailto:komityw@polonarko.com" + ">Napisz do komitywu</a><br><br>" +
                                   "Do tego czasu z fartem mordeczko!<br><br>" +
                                   "<b>Ekipa POLONARKO</b>" + footerEmail;
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage,"utf-8");
        helper.setFrom("\"POLONARKO\" <komityw@polonarko.com>");
        helper.setSubject("Twoje dane w POLONARKO zostały zmienione");
        helper.setTo(email);
        helper.setText(sformatowanyTekst,true);
        mailSender.send(mimeMessage);
    }
}


