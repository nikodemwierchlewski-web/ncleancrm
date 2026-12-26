package com.example.Ncleanblogapp.events;

import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.stereotype.Component;

import com.example.Ncleanblogapp.services.LoginAttemptService;
import com.example.Ncleanblogapp.services.NcleanEmailService;

import lombok.RequiredArgsConstructor;

/** Liczy nieudane logowania do panelu. Po blokadzie właściciel dostaje wiadomość. */
@Component
@RequiredArgsConstructor
public class AuthenticationEventListener {
    private final LoginAttemptService attempts;
    private final NcleanEmailService mail;

    @EventListener
    public void onFailure(AbstractAuthenticationFailureEvent event) {
        // Ten sam adres, który sprawdza blokada logowania.
        String ip = attempts.getClientIP();
        if (attempts.isBlocked()) mail.sendWarningMessage(ip, LoginAttemptService.MAX_ATTEMPT);
        else attempts.loginFailed(ip);
    }
}
