package com.example.Ncleanblogapp.eventListeners;

import org.checkerframework.checker.units.qual.K;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.Ncleanblogapp.event.NarcoEmailClientsJoinEvent;
import com.example.Ncleanblogapp.services.NcleanEmailService;

import jakarta.mail.MessagingException;

@Component
public class NarcoEmailClientsJoinEventListener {
    	private final NcleanEmailService ncleanEmailService;

	public NarcoEmailClientsJoinEventListener(NcleanEmailService ncleanEmailService){
		this.ncleanEmailService = ncleanEmailService;
	}
	
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void handleEvent(NarcoEmailClientsJoinEvent event) throws MessagingException {
	//N
    	ncleanEmailService.sendPoloNarcoMail(event.getRequest());
//	K	
    ncleanEmailService.sendPoloNarcoResponse(event.getRequest().getEmail());
	}
}
