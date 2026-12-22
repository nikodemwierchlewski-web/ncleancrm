package com.example.Ncleanblogapp.eventListeners;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.Ncleanblogapp.event.NarcoEmailRemoveAuthorizationEvent;
import com.example.Ncleanblogapp.services.NcleanEmailService;

import jakarta.mail.MessagingException;

@Component
public class NarcoEmailRemoveAuthorizationEventListener {

    private final NcleanEmailService ncleanEmailService;

    public NarcoEmailRemoveAuthorizationEventListener(NcleanEmailService ncleanEmailService){
        this.ncleanEmailService = ncleanEmailService;
    }
    // @Autowired
	// private NcleanEmailService mailingService;
	
	
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleEvent(NarcoEmailRemoveAuthorizationEvent event) throws MessagingException{
	ncleanEmailService.sendConfirmDeleteMailToUser(event.getEmail());
	ncleanEmailService.sendConfirmDeleteMailToAdmin(event.getEmail());
}
    
}
