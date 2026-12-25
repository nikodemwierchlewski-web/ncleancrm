package com.example.Ncleanblogapp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.Ncleanblogapp.excel.ExcelGenerator;
import com.example.Ncleanblogapp.excel.NarcoExcelGenerator;
import com.example.Ncleanblogapp.models.EmailClients;
import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.models.Subscriber;
import com.example.Ncleanblogapp.services.EmailNarcoClientsService;
import com.example.Ncleanblogapp.services.MultiMailingService;
import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

/** Newsletter bez prawdziwej poczty: kto dostaje wiadomość i co wiadomo, gdy poczta odmówi. */
class NewsletterTest {
    JavaMailSender sender = mock(JavaMailSender.class);
    EmailNarcoClientsService list = mock(EmailNarcoClientsService.class);
    MultiMailingService mailing = new MultiMailingService();

    static Subscriber person(String name, String email, String telephone, boolean approved) {
        return new Subscriber(1L, name, email, telephone, approved, null);
    }

    static NewsletterBody message() {
        var message = new NewsletterBody();
        message.setTitle("Nowość: żółta bluza");
        message.setBody("<p>Zażółć</p>");
        return message;
    }

    @BeforeEach void setUp() {
        ReflectionTestUtils.setField(mailing, "javaMailSender", sender);
        ReflectionTestUtils.setField(mailing, "emailNarcoClientsService", list);
        when(sender.createMimeMessage()).thenAnswer(call -> new MimeMessage((jakarta.mail.Session) null));
    }

    @Test void onlyPeopleWithConsentGetTheMessageAndNobodySeesOthers() throws Exception {
        when(list.subscribers()).thenReturn(List.of(person("Ala", "ala@example.invalid", "600000001", true), person("Ola", "ola@example.invalid", "", false),
            person("Zły adres", "to nie adres", "", true), person("Pusty", null, "", true), person("Ala", "ala@example.invalid", "", true), person("Iza", "iza@example.invalid", "", true)));
        assertEquals(new MultiMailingService.Sent(2, 2, false), mailing.executeMail(message()));
        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(sent.capture());
        var mail = sent.getValue();
        assertArrayEquals(new Address[]{new InternetAddress("ala@example.invalid"), new InternetAddress("iza@example.invalid")}, mail.getRecipients(Message.RecipientType.BCC));
        assertNull(mail.getRecipients(Message.RecipientType.TO));
        assertNull(mail.getRecipients(Message.RecipientType.CC));
        assertEquals("Nowość: żółta bluza", mail.getSubject());
        mail.saveChanges();
        String html = text(mail.getContent());
        assertTrue(html.startsWith("<p>Zażółć</p>") && html.contains("https://polonarko.com/marketingowe-cofanie/"), html);
    }

    static String text(Object content) throws Exception {
        while (content instanceof jakarta.mail.Multipart parts) content = parts.getBodyPart(0).getContent();
        return (String) content;
    }

    @Test void longListGoesInHundredsAndTheFirstOneAtOnce() {
        when(list.subscribers()).thenReturn(IntStream.range(0, 201).mapToObj(i -> person("Osoba", "o" + i + "@example.invalid", "", true)).toList());
        assertEquals(new MultiMailingService.Sent(201, 100, true), mailing.executeMail(message()));
        verify(sender).send(any(MimeMessage.class));
        verify(sender, timeout(8000).times(3)).send(any(MimeMessage.class));
    }

    @Test void refusedMailIsReportedInsteadOfBeingLost() throws Exception {
        when(list.subscribers()).thenReturn(IntStream.range(0, 150).mapToObj(i -> person("Osoba", "o" + i + "@example.invalid", "", true)).toList());
        doThrow(new MailAuthenticationException("złe hasło")).when(sender).send(any(MimeMessage.class));
        assertEquals(new MultiMailingService.Sent(150, 0, true), mailing.executeMail(message()));
        verify(sender, after(2500)).send(any(MimeMessage.class));

        when(list.subscribers()).thenReturn(Stream.of("a", "b", "c").map(one -> person(one, one + "@example.invalid", "", true)).toList());
        var refused = new SendFailedException("jeden adres nie istnieje", null, new Address[]{new InternetAddress("a@example.invalid"), new InternetAddress("c@example.invalid")}, null, new Address[]{new InternetAddress("b@example.invalid")});
        doThrow(new MailSendException(Map.of(new Object(), refused))).when(sender).send(any(MimeMessage.class));
        assertEquals(new MultiMailingService.Sent(3, 2, false), mailing.executeMail(message()));
        when(list.subscribers()).thenReturn(List.of());
        assertEquals(new MultiMailingService.Sent(0, 0, false), mailing.executeMail(message()));
    }

    @Test void excelKeepsPeopleWithoutPhoneAndShowsConsent() throws Exception {
        var since = java.time.LocalDateTime.of(2026, 5, 4, 3, 2);
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        new NarcoExcelGenerator(List.of(new Subscriber(7L, "Żaneta", "z@example.invalid", null, true, since), new Subscriber(8L, null, "b@example.invalid", "600000001", false, since))).generateExcelFile(response);
        try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook(new java.io.ByteArrayInputStream(response.getContentAsByteArray()))) {
            var rows = book.getSheetAt(0);
            var format = new org.apache.poi.ss.usermodel.DataFormatter();
            var text = IntStream.rangeClosed(0, rows.getLastRowNum()).mapToObj(row -> IntStream.range(0, 5).mapToObj(column -> format.formatCellValue(rows.getRow(row).getCell(column))).toList()).toList();
            assertEquals(List.of(List.of("ID", "Imię", "Numer Telefonu", "Adres Email", "Data zgody"), List.of("7", "Żaneta", "", "z@example.invalid", "04.05.2026"), List.of("8", "", "600000001", "b@example.invalid", "brak")), text);
        }
        var contacts = new org.springframework.mock.web.MockHttpServletResponse();
        new ExcelGenerator(List.of(new EmailClients(1L, "Ala", "a@example.invalid", null))).generateExcelFile(contacts);
        assertTrue(contacts.getContentAsByteArray().length > 0);
    }

    @Test void searchIgnoresPolishLettersAndPhoneSpacing() {
        var lukasz = person("Łukasz Żak", "l.zak@example.invalid", "600700801", true);
        var ola = person("Ola", "ola@example.invalid", null, true);
        var all = List.of(lukasz, ola);
        for (String text : List.of("lukasz", "ŻAK", "L.ZAK@", "700 801", "+48 600 700 801")) assertEquals(List.of(lukasz), EmailNarcoClientsService.matching(all, text), text);
        assertEquals(all, EmailNarcoClientsService.matching(all, " "));
        assertEquals(List.of(), EmailNarcoClientsService.matching(all, "48"));
        assertEquals("600 700 801", lukasz.phone());
        assertNull(ola.phone());
        assertEquals("48600700801", person("", "", "48600700801", true).phone());
    }
}
