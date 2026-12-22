package com.example.Ncleanblogapp.eventListeners;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.Ncleanblogapp.event.NarcoModifyDataAuthEvent;
import com.example.Ncleanblogapp.services.NcleanEmailService;

import jakarta.mail.MessagingException;

@Component
public class NarcoModifyDataAuthEventListener {

    private final NcleanEmailService ncleanEmailService;

    public NarcoModifyDataAuthEventListener(NcleanEmailService ncleanEmailService){
        this.ncleanEmailService = ncleanEmailService;
    }

    // @Autowired
    // private NcleanEmailService mailingService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleEvent(NarcoModifyDataAuthEvent event) throws MessagingException{
        ncleanEmailService.sendConfirmMessageAfterModify(event.getRequest().getEmail());
    }
    
}
