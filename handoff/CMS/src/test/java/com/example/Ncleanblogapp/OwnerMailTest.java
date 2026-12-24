package com.example.Ncleanblogapp;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import com.example.Ncleanblogapp.models.FishWebEmail;
import com.example.Ncleanblogapp.models.NcleanEmail;
import com.example.Ncleanblogapp.services.EmailClientsService;
import com.example.Ncleanblogapp.services.NcleanEmailService;

class OwnerMailTest {
    JavaMailSender sender=mock(JavaMailSender.class);

    NcleanEmailService service(String owner){
        var service=new NcleanEmailService();
        ReflectionTestUtils.setField(service,"mailSender",sender);
        ReflectionTestUtils.setField(service,"fromMail","strona@example.invalid");
        ReflectionTestUtils.setField(service,"alertMail",owner);
        ReflectionTestUtils.setField(service,"contactMail","firma@example.invalid");
        ReflectionTestUtils.setField(service,"emailClientsService",mock(EmailClientsService.class));
        return service;
    }
    FishWebEmail from(String ip){
        var warning=new FishWebEmail();
        warning.setIp(ip);
        warning.setAccessNumbers(10);
        return warning;
    }

    @Test void ownerGetsOneWarningPerAddress(){
        var service=service("wlasciciel@example.invalid");
        for(int i=0;i<5;i++) service.sendWarningMessage(from("198.51.100.7"));
        service.sendWarningMessage(from("198.51.100.8"));
        var sent=ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender,times(2)).send(sent.capture());
        assertArrayEquals(new String[]{"wlasciciel@example.invalid"},sent.getValue().getTo());
        assertTrue(sent.getValue().getText().contains("198.51.100.8"));
    }

    NcleanEmail inquiry(String email){
        var form=new NcleanEmail();
        form.setName("Anna Nowak");
        form.setTelephone("600 000 001");
        form.setEmail(email);
        form.setOffer("Pranie kanapy");
        form.setMessage("Plama po kawie.");
        form.setOrigin("GOOGLE_MAPS~/cennik");
        return form;
    }

    @Test void inquiryIsReadableAndReplyGoesToTheCustomer(){
        var service=service("");
        service.sendEmail(inquiry("anna@example.invalid"));
        ReflectionTestUtils.setField(service,"crmContacts",true);
        service.sendEmail(inquiry("dziwny adres"));
        var sent=ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender,times(2)).send(sent.capture());
        var first=sent.getAllValues().get(0);
        assertEquals("Nowe zapytanie: Pranie kanapy, Anna Nowak",first.getSubject());
        assertEquals("anna@example.invalid",first.getReplyTo());
        assertEquals("\"nclean.pl\" <strona@example.invalid>",first.getFrom());
        assertArrayEquals(new String[]{"firma@example.invalid"},first.getTo());
        assertEquals("""
            Imię: Anna Nowak
            Telefon: 600 000 001
            E-mail: anna@example.invalid
            Usługa: Pranie kanapy

            Plama po kawie.

            Skąd przyszło: Mapy Google, pierwsza strona: /cennik""",first.getText());
        assertNull(sent.getValue().getReplyTo());
        assertTrue(sent.getValue().getText().endsWith("Zapytanie czeka też w CRM: https://nclean.pl/crm/online"));
    }

    @Test void inquiryWithoutAnEmailDoesNotShowAnEmptyLine(){
        service("").sendNow(inquiry(null));
        var sent=ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(sent.capture());
        assertFalse(sent.getValue().getText().contains("E-mail"),sent.getValue().getText());
        assertNull(sent.getValue().getReplyTo());
    }

    @Test void brokenClientListDoesNotStopTheMessage(){
        var service=service("");
        var list=mock(EmailClientsService.class);
        doThrow(new IllegalStateException("baza")).when(list).save(any());
        ReflectionTestUtils.setField(service,"emailClientsService",list);
        service.sendNow(inquiry("anna@example.invalid"));
        verify(sender).send(any(SimpleMailMessage.class));
    }

    @Test void missingAddressSendsNothing(){
        service("").sendWarningMessage(from("198.51.100.7"));
        verify(sender,never()).send(any(SimpleMailMessage.class));
    }
}
