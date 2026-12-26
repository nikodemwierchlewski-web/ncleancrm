package com.example.Ncleanblogapp.services;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.PoloNarcoMail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;

/** Wiadomości newslettera POLONARKO: powitanie, kody i potwierdzenia. */
@Service
@RequiredArgsConstructor
public class PoloNarcoMailService {
    static final String FROM = "\"POLONARKO\" <komityw@polonarko.com>";
    private static final String CREW = "komityw@polonarko.com", PACKING = "polonarkoclothing@gmail.com";
    private static final String BYE = "Do tego czasu z fartem mordeczko!<br><br><b>Ekipa POLONARKO</b>";

    private final JavaMailSender mailSender;
    private final NewsletterBodyService welcome;

    /** Pod każdą wiadomością POLONARKO: skąd się wzięła i jak się wypisać. */
    static final String POLO_FOOTER = """
        <p style="margin-top:32px;font-size:12px;color:#666">Otrzymujesz tę wiadomość, bo ten adres jest zapisany do newslettera POLONARKO. \
        Możesz <a href="https://polonarko.com/marketingowe-cofanie/">wypisać się</a> \
        albo <a href="https://polonarko.com/marketingowe-zmiana/">zmienić swoje dane</a>.</p>""";

    @Async
    public void sendNewPersonToAdmin(PoloNarcoMail person) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(FROM);
        message.setTo(PACKING);
        message.setSubject("Otrzymałeś message że trzeba zrobić package!");
        message.setText("Czołem niewolniku! \n\nNowa osoba chce dołączyć do ekipy: " + person.getName()
            + "\n\n Adres email: " + person.getEmail() + "\n\nNumer telefonu: " + person.getTelephone());
        mailSender.send(message);
    }

    /** Tekst powitania zapisuje się w panelu. Dopóki go nie ma, nic nie wychodzi. */
    @Async
    public void sendWelcome(String email) throws MessagingException {
        var message = welcome.current().orElse(null);
        if (message != null) send(email, message.getTitle(), message.getBody() + POLO_FOOTER);
    }

    @Async
    public void sendDeleteCode(String email, String code) throws MessagingException {
        send(email, "Opuszczasz komityw POLONARKO?!", """
            Jest nam bardzo przykro z powodu twojego odejścia z komitywu <b>POLONARKO</b>.<br><br>\
            Decydując się na ten krok <b>odbierasz sobie możliwość otrzymywania zniżek</b> czy bycia <b>na bieżąco z aktywnościami komitywu</b>.<br><br>\
            Przemyśl to dobrze czy warto sobie <b>odbierać</b> szanse na potencjalną szansę bycia częścią zajebistej zajawki.<br><br>\
            Jeżeli jesteś zdecydowany/zdecydowana na opuszczenie tego grona wejdź pod link poniżej:<br>\
            <a href=https://polonarko.com/marketingowe-cofanie-auth/>Potwierdź operacje usunięcia</a><br><br>\
            <b>Oraz wpisz kod poniżej aby potwierdzić operację:</b><br>\
            Kod autoryzacyjny: <b>%s</b><br>\
            Uwaga: Kod jest ważny <b>tylko 15 minut</b> więc jak się rozmyślisz to możesz ponowić prośbę pod linkiem:<br>\
            <a href=https://polonarko.com/marketingowe-cofanie/>Ponów próbę usunięcia!</a><br><br>\
            W przypadku przekroczenia liczby prób <b>(maksymalnie 3)</b>, zadanie jest blokowane na 24h! \
            W przypadku błędnego działania mechanizmu prosimy o kontakt pod adresem email:<br>\
            <a href=mailto:komityw@polonarko.com>Napisz do komitywu</a><br><br>""".formatted(code) + BYE + POLO_FOOTER);
    }

    @Async
    public void sendDeleted(String email) throws MessagingException {
        send(email, "Opuściłeś komity POLONARKO!", """
            To już potwierdzone...<br><br><b>Opuściłeś komityw POLONARKO!</b> <br><br>\
            Szkoda że to się tak skończyło.. Ale nie ma tego złego co by na dobre nie wyszło!\
            Gdybyś jednak chciał/chciała do nas powrócić, link do dołączenia jest poniżej:<br><br><br>\
            <a href=https://polonarko.com/>STRONA POLONARKO</a><br><br>""" + BYE + POLO_FOOTER);
    }

    @Async
    public void sendDeletedToAdmin(String email) throws MessagingException {
        send(CREW, "Niewolniku ktoś opuścił POLONARKO", """
            Czołem niewolniku!<br><br>Właśnie ktoś spierdolił z komitywu POLONARKO<br><br>\
            Zaktualizuj swoje używane listy danych osobowych usuwając dane należące do danego adresu email:<br><br>\
            <b>%s</b><br><b>SSIJ PAŁE<b><br><b>PUCUJ LAMPE<b><br>\
            Pozdrawiamy,<br>Twój jedyny i niepowtarzalny<br><b>Zespół FishWeB</b>""".formatted(email));
    }

    @Async
    public void sendChangeCode(String email, String code) throws MessagingException {
        send(email, "Zmiana namiaru w komitywie POLONARKO?!", """
            Doszły nas słuchy że chcesz zmienić namiary na siebie w komitywie <b>POLONARKO</b>.<br><br>\
            Dziękujemy że puszczasz nam sygnał! W komitywie cenimy sobie <b>lojalność</b>.<br><br>\
            Aby dokonać zmiany danych osobowych musisz wejść w link poniżej:<br><br>\
            <a href=https://polonarko.com/marketingowe-zmiana-auth/>Link Do Zmiany Danych osobowych</a><br><br>\
            <b>Wypełnić formularz tymi informacjami które się zmieniły</b>. \
            Jeżeli np. imie się nie zmieniło możesz pozostawić pole puste (dotyczy to wszystkich pól formularza)<br>\
            <b>Wpisz kod autoryzacyjny który znajduje się poniżej w ostatnie pole formularza:</b><br><br>\
            Kod autoryzacyjny: <b>%s</b><br><br>\
            Uwaga: Kod jest ważny <b>tylko 12 godzin</b> jeżeli z jakiegoś powodu nie otrzymałeś kodu wejdź w link poniżej \
            i ponów prosbę o zmianę danych:<br>\
            <a href=https://polonarko.com/marketingowe-zmiana/>Zmień dane osobowe</a><br><br>\
            W przypadku przekroczenia liczby prób <b>(maksymalnie 2)</b>, żądanie jest blokowane na 24h! \
            W przypadku błędnego działania mechanizmu prosimy o kontakt pod adresem email:<br>\
            <a href=mailto:komityw@polonarko.com>Napisz wiadomość do komitywu</a><br>""".formatted(code) + BYE + POLO_FOOTER);
    }

    @Async
    public void sendChanged(String email) throws MessagingException {
        send(email, "Twoje dane w POLONARKO zostały zmienione", """
            Potwierdzamy!!<br><br><b>Twoje dane osobowe zostały zmianione!</b> <br><br>\
            Dziękujemy za cynk o zmianie namiarów na twoją osobę!\
            Gdybyś miał/ miała uwagę co do działania komitywu zawsze możesz napisać do nas z linku poniżej:<br><br><br>\
            <a href=mailto:komityw@polonarko.com>Napisz do komitywu</a><br><br>""" + BYE + POLO_FOOTER);
    }

    private void send(String to, String subject, String html) throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, "utf-8");
        helper.setFrom(FROM);
        helper.setTo(to);
        helper.setSubject(subject);
        helper.setText(html, true);
        mailSender.send(message);
    }
}
