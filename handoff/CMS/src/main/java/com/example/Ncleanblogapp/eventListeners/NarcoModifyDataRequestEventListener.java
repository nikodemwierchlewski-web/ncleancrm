package com.example.Ncleanblogapp.eventListeners;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.Ncleanblogapp.event.NarcoModifyDataRequestEvent;
import com.example.Ncleanblogapp.services.NcleanEmailService;

import jakarta.mail.MessagingException;

@Component
public class NarcoModifyDataRequestEventListener {

	private final NcleanEmailService ncleanEmailService;

	public NarcoModifyDataRequestEventListener(NcleanEmailService ncleanEmailService ){
		this.ncleanEmailService = ncleanEmailService;
	}
	
	// @Autowired
	// private NcleanEmailService mailingService;
	
	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void handleEvent(NarcoModifyDataRequestEvent event) throws MessagingException {
		ncleanEmailService.sendAuthCodeToModifyData(event.getRequest().getNarcoEmailClients().getEmail(),event.getRequest().getAuthCode());
	}

}
