package com.example.Ncleanblogapp.eventListeners;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.access.method.P;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.Ncleanblogapp.event.NarcoEmailRemoveRequestEvent;
import com.example.Ncleanblogapp.models.NarcoEmailRemoveRequest;
import com.example.Ncleanblogapp.models.Enums.NarcoRemovingStatus;
import com.example.Ncleanblogapp.services.MultiMailingService;
import com.example.Ncleanblogapp.services.NarcoEmailRemoveRequestService;
import com.example.Ncleanblogapp.services.NcleanEmailService;

import jakarta.mail.MessagingException;

@Component
public class NarcoEmailRemoveRequestEventListener {

    @Autowired
    private NcleanEmailService mailingService;

    @Autowired
    private NarcoEmailRemoveRequestService narcoEmailRemoveRequestService;
    

    
    

    // Event dla wysłania kodu autoryzacyjnego
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleRequest(NarcoEmailRemoveRequestEvent request) throws MessagingException{

        mailingService.sendAuthMailToUser(request.getRequest().getNarcoEmailClients().getEmail(), request.getRequest().getAuthCode());
        

        // try {
        //     NarcoEmailRemoveRequest request = event.getRequest(); // EVENT -> NOŚNIK DANYCH

        //     // Co robimy po prośbie?
    
        //     // 1. Wysyłamy maila i aktualizujemy status requesta -> DONE!
        //     mailingService.sendAuthMailToUser(request.getNarcoEmailClients().getEmail(), request.getGeneratedCodeToAuth());

        //     request.setSendDate(LocalDateTime.now());
        //     request.setExpiredDate(LocalDateTime.now().plusMinutes(15));
        //     request.setStatus(NarcoRemovingStatus.SENDED);
        //     request.setWasSended(true);
        //     // Koniec update
        //     narcoEmailRemoveRequestService.narcoEmailRemoveRequestSave(request);
    
        // } catch (Exception e) {
        //     throw new RuntimeException(e);
        // }

    }
}
