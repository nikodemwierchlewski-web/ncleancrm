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
import com.example.Ncleanblogapp.services.NcleanEmailService;

class LoginAlertTest {
    JavaMailSender sender=mock(JavaMailSender.class);

    NcleanEmailService service(String owner){
        var service=new NcleanEmailService();
        ReflectionTestUtils.setField(service,"mailSender",sender);
        ReflectionTestUtils.setField(service,"fromMail","strona@example.invalid");
        ReflectionTestUtils.setField(service,"alertMail",owner);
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

    @Test void missingAddressSendsNothing(){
        service("").sendWarningMessage(from("198.51.100.7"));
        verify(sender,never()).send(any(SimpleMailMessage.class));
    }
}
