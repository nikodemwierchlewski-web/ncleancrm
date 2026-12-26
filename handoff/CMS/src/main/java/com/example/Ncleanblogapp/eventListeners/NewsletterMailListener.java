package com.example.Ncleanblogapp.eventListeners;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.Ncleanblogapp.event.NarcoEmailClientsJoinEvent;
import com.example.Ncleanblogapp.event.NarcoEmailRemoveAuthorizationEvent;
import com.example.Ncleanblogapp.event.NarcoEmailRemoveRequestEvent;
import com.example.Ncleanblogapp.event.NarcoModifyDataAuthEvent;
import com.example.Ncleanblogapp.event.NarcoModifyDataRequestEvent;
import com.example.Ncleanblogapp.services.PoloNarcoMailService;

import jakarta.mail.MessagingException;
import lombok.RequiredArgsConstructor;

/** Wiadomości newslettera wychodzą dopiero wtedy, gdy zmiana jest już zapisana w bazie. */
@Component
@RequiredArgsConstructor
public class NewsletterMailListener {
    private final PoloNarcoMailService mail;

    @TransactionalEventListener
    public void joined(NarcoEmailClientsJoinEvent event) throws MessagingException {
        mail.sendNewPersonToAdmin(event.request());
        mail.sendWelcome(event.request().getEmail());
    }

    @TransactionalEventListener
    public void wantsToLeave(NarcoEmailRemoveRequestEvent event) throws MessagingException {
        mail.sendDeleteCode(event.request().getNarcoEmailClients().getEmail(), event.request().getAuthCode());
    }

    @TransactionalEventListener
    public void left(NarcoEmailRemoveAuthorizationEvent event) throws MessagingException {
        mail.sendDeleted(event.email());
        mail.sendDeletedToAdmin(event.email());
    }

    @TransactionalEventListener
    public void wantsToChange(NarcoModifyDataRequestEvent event) throws MessagingException {
        mail.sendChangeCode(event.request().getNarcoEmailClients().getEmail(), event.request().getAuthCode());
    }

    @TransactionalEventListener
    public void changed(NarcoModifyDataAuthEvent event) throws MessagingException {
        mail.sendChanged(event.request().getEmail());
    }
}
