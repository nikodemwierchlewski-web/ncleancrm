package com.example.Ncleanblogapp.services;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.Ncleanblogapp.event.NarcoEmailClientsJoinEvent;
import com.example.Ncleanblogapp.event.NarcoEmailRemoveAuthorizationEvent;
import com.example.Ncleanblogapp.event.NarcoEmailRemoveRequestEvent;
import com.example.Ncleanblogapp.event.NarcoModifyDataAuthEvent;
import com.example.Ncleanblogapp.event.NarcoModifyDataRequestEvent;
import com.example.Ncleanblogapp.exceptions.AuthCodeExpiredException;
import com.example.Ncleanblogapp.exceptions.ClientExistsException;
import com.example.Ncleanblogapp.exceptions.EmailNotFoundException;
import com.example.Ncleanblogapp.exceptions.InvalidAuthCodeException;
import com.example.Ncleanblogapp.models.NarcoDataReqeustModify;
import com.example.Ncleanblogapp.models.NarcoDataRequestsHistory;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.models.NarcoEmailRemoveRequest;
import com.example.Ncleanblogapp.models.PoloNarcoDataChangeAuth;
import com.example.Ncleanblogapp.models.PoloNarcoMail;
import com.example.Ncleanblogapp.models.Enums.NarcoModifyRequestStatus;
import com.example.Ncleanblogapp.models.Enums.NarcoRemovingStatus;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestModifyRepository;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestsHistoryRepository;
import com.example.Ncleanblogapp.repositories.NarcoEmailClientsRepository;
import com.example.Ncleanblogapp.repositories.NarcoEmailRemoveRequestRepository;

@Service
public class NarcoHelperDataService {

    private final NarcoEmailClientsRepository narcoEmailClientsRepository;
    private final EmailNarcoClientsService emailNarcoClientsService;
    private final NarcoEmailRemoveRequestRepository narcoEmailRemoveRequestRepository;
    private final NarcoDataRequestModifyRepository narcoDataRequestModifyRepository;
    private final ApplicationEventPublisher applicationEventPublisher;
	private final NarcoDataRequestsHistoryRepository narcoDataRequestsHistoryRepository;

    public NarcoHelperDataService(NarcoEmailClientsRepository narcoEmailClientsRepository,EmailNarcoClientsService emailNarcoClientsService,NarcoEmailRemoveRequestRepository narcoEmailRemoveRequestRepository,ApplicationEventPublisher applicationEventPublisher,NarcoDataRequestModifyRepository narcoDataRequestModifyRepository,NarcoDataRequestsHistoryRepository narcoDataRequestsHistoryRepository){
        this.narcoEmailClientsRepository = narcoEmailClientsRepository;
        this.emailNarcoClientsService = emailNarcoClientsService;
        this.narcoEmailRemoveRequestRepository = narcoEmailRemoveRequestRepository;
        this.applicationEventPublisher = applicationEventPublisher;
        this.narcoDataRequestModifyRepository = narcoDataRequestModifyRepository;
		this.narcoDataRequestsHistoryRepository = narcoDataRequestsHistoryRepository;
    }

    // Event po tworzeniu nowego requestu DELETE
    @Transactional
    public void createDeleteRequest(String email){
        NarcoEmailClients narcoEmailClientToDelete = emailNarcoClientsService.findOneByEmail(email).orElseThrow(EmailNotFoundException::new);
        NarcoEmailRemoveRequest newRemoveRequest = new NarcoEmailRemoveRequest();
        int codeToDelete = ThreadLocalRandom.current().nextInt(100000, 1000000);
        newRemoveRequest.setNumberOfRequests(1);
        newRemoveRequest.setNarcoEmailClients(narcoEmailClientToDelete);
		newRemoveRequest.setExpiredDate(LocalDateTime.now().plusMinutes(15));
        newRemoveRequest.setWasSended(false);
        newRemoveRequest.setCreatedAt(LocalDateTime.now());
        newRemoveRequest.setAuthCode(String.valueOf(codeToDelete));
        newRemoveRequest.setStatus(NarcoRemovingStatus.SENDEDDEL);
        narcoEmailRemoveRequestRepository.save(newRemoveRequest);
        applicationEventPublisher.publishEvent(new NarcoEmailRemoveRequestEvent(newRemoveRequest));
    }

        // Event dla update requestu DELETE
        @Transactional
        public void resendDeleteRequestIfAllowed(NarcoEmailRemoveRequest removeRequest){
            
                int codeToDelete = ThreadLocalRandom.current().nextInt(100000, 1000000);
                removeRequest.setAuthCode(String.valueOf(codeToDelete));
                removeRequest.setSendDate(LocalDateTime.now());
                removeRequest.setStatus(NarcoRemovingStatus.SENDEDDEL);
                removeRequest.setNumberOfRequests(removeRequest.getNumberOfRequests() +1);
                removeRequest.setExpiredDate(LocalDateTime.now().plusMinutes(15));
                narcoEmailRemoveRequestRepository.save(removeRequest);
                applicationEventPublisher.publishEvent(new NarcoEmailRemoveRequestEvent(removeRequest));
            }

            // Blokowanie requestu po 3 probie DELETE
     @Transactional
     public void blockDeleteRequest(NarcoEmailRemoveRequest removeRequest){
        removeRequest.setStatus(NarcoRemovingStatus.BLOCKEDDEL);
        narcoEmailRemoveRequestRepository.save(removeRequest);
     } 

	 @Transactional
public void confirmDeleteRequest(String authCode) {
    NarcoEmailRemoveRequest requestToAccept = narcoEmailRemoveRequestRepository
            .findOneByAuthCode(authCode)
            .orElseThrow(InvalidAuthCodeException::new); 

    if (requestToAccept.getExpiredDate().isBefore(LocalDateTime.now())) {
        throw new AuthCodeExpiredException();
    }

    NarcoEmailClients dataToDelete = requestToAccept.getNarcoEmailClients();
    String clientEmail = dataToDelete.getEmail();
    String clientName = dataToDelete.getName();
    String clientTelephone = dataToDelete.getTelephone();

    // Record history
    NarcoDataRequestsHistory toHistory = new NarcoDataRequestsHistory();
    toHistory.setDeletedEmail(clientEmail);
    toHistory.setDeletedName(clientName);
    toHistory.setCreatedAt(null);
    toHistory.setStatus(String.valueOf(NarcoRemovingStatus.COMPLETEDDEL));
    toHistory.setConfirmationDate(LocalDateTime.now());
    toHistory.setExpiredDate(requestToAccept.getExpiredDate());
    toHistory.setNumberOfRequests(requestToAccept.getNumberOfRequests());
    toHistory.setTelephone(clientTelephone);
    narcoDataRequestsHistoryRepository.save(toHistory);

    // Detach reference before delete
    requestToAccept.setNarcoEmailClients(null);
    // narcoEmailRemoveRequestRepository.save(requestToAccept); // Save now with null reference

	    // Update requestToAccept status
		requestToAccept.setStatus(NarcoRemovingStatus.COMPLETEDDEL);
		requestToAccept.setConfirmationDate(LocalDateTime.now());
		narcoEmailRemoveRequestRepository.save(requestToAccept);

    // Now safe to delete the client
    emailNarcoClientsService.deleteUserData(dataToDelete);



    applicationEventPublisher.publishEvent(
        new NarcoEmailRemoveAuthorizationEvent(clientEmail, clientName)
    );
}

//         // Service dla usunicia requestu RemoveRequestService DELETE
//     @Transactional
//     public void confirmDeleteRequest(String authCode){
// 	NarcoEmailRemoveRequest requestToAccept = narcoEmailRemoveRequestRepository.findOneByAuthCode(authCode).orElseThrow(InvalidAuthCodeException::new); 
// 	if(requestToAccept.getExpiredDate().isBefore(LocalDateTime.now())){
// 			throw new AuthCodeExpiredException();
// 	}
// 	NarcoEmailClients dataToDelete = requestToAccept.getNarcoEmailClients();
// 	String clientEmail = dataToDelete.getEmail();
// 	String clientName = dataToDelete.getName();
// 	String clientTelephone = dataToDelete.getTelephone();
// 	NarcoDataRequestsHistory toHistory = new NarcoDataRequestsHistory();
// 	toHistory.setDeletedEmail(clientEmail);
// 	toHistory.setDeletedName(clientName);
// 	toHistory.setCreatedAt(null);
// 	toHistory.setStatus(String.valueOf(NarcoRemovingStatus.COMPLETEDDEL));
// 	toHistory.setConfirmationDate(LocalDateTime.now());
// 	toHistory.setExpiredDate(requestToAccept.getExpiredDate());
// 	toHistory.setNumberOfRequests(requestToAccept.getNumberOfRequests());
// 	toHistory.setTelephone(clientTelephone);
// 	narcoDataRequestsHistoryRepository.save(toHistory);
// 	requestToAccept.setNarcoEmailClients(null);
// 	emailNarcoClientsService.deleteUserData(dataToDelete);
// 	requestToAccept.setStatus(NarcoRemovingStatus.COMPLETEDDEL);
// 	requestToAccept.setConfirmationDate(LocalDateTime.now());
// 	narcoEmailRemoveRequestRepository.save(requestToAccept);
// 	applicationEventPublisher.publishEvent(new NarcoEmailRemoveAuthorizationEvent(clientEmail, clientName));
// }

	// Proces zmieniania danych MODIFY
	@Transactional
	public void authorizeAndModifyUserData(PoloNarcoDataChangeAuth modifyRequest){
		NarcoDataReqeustModify requestToApprove = narcoDataRequestModifyRepository.findOneByAuthCode(modifyRequest.getAuthCode()).orElseThrow(InvalidAuthCodeException::new);
		NarcoEmailClients dataToModify = requestToApprove.getNarcoEmailClients();
		if(requestToApprove.getExpiredDate().isBefore(LocalDateTime.now()))  throw new AuthCodeExpiredException();

		if(!modifyRequest.getEmail().isEmpty()) { dataToModify.setEmail(modifyRequest.getEmail()); }
		if(!modifyRequest.getName().isEmpty()) {dataToModify.setName(modifyRequest.getName()); }
		if(!modifyRequest.getTelephone().isEmpty()) {dataToModify.setTelephone(modifyRequest.getTelephone()); }
		requestToApprove.setConfirmationDate(LocalDateTime.now());
		requestToApprove.setStatus(NarcoModifyRequestStatus.COMPLETEDMOD);
		// Zapis danych w tabelii danych
		emailNarcoClientsService.save(dataToModify);
		// Zapis danych odnosnie requestu
		narcoDataRequestModifyRepository.save(requestToApprove);
		// Event
		applicationEventPublisher.publishEvent(new NarcoModifyDataAuthEvent(modifyRequest));
	}

	// Modyfikacja requestu MODIFY
	@Transactional
	public void resendModifyRequestForUser(NarcoDataReqeustModify modifyRequest){
		int newAuthCode = ThreadLocalRandom.current().nextInt(100000,1000000);
		modifyRequest.setAuthCode(String.valueOf(newAuthCode));
		modifyRequest.setCreatedAt(LocalDateTime.now());
		modifyRequest.setExpiredDate(LocalDateTime.now().plusHours(12));
		modifyRequest.setNumberOfRequests(modifyRequest.getNumberOfRequests()+ 1);
		modifyRequest.setStatus(NarcoModifyRequestStatus.SENDEDMOD);
		applicationEventPublisher.publishEvent(new NarcoModifyDataRequestEvent(modifyRequest));
	
	}
	
	// Tworzenie requestu MODIFY
	@Transactional
	public void createModifyRequestForUser(String email){
		NarcoEmailClients dataToModify = emailNarcoClientsService.findOneByEmail(email).orElseThrow(EmailNotFoundException::new);
		NarcoDataReqeustModify newRequest = new NarcoDataReqeustModify();
		int authCode = ThreadLocalRandom.current().nextInt(100000,1000000);
		newRequest.setCreatedAt(LocalDateTime.now());
		newRequest.setExpiredDate(LocalDateTime.now().plusHours(12));
		newRequest.setAuthCode(String.valueOf(authCode));
		newRequest.setStatus(NarcoModifyRequestStatus.SENDEDMOD);
		newRequest.setNumberOfRequests(1);
		newRequest.setNarcoEmailClients(dataToModify);
        // dataToModify.setRequestTrue(true);
        
		narcoDataRequestModifyRepository.save(newRequest);
		applicationEventPublisher.publishEvent(new NarcoModifyDataRequestEvent(newRequest));
	}
	
	// Blokowanie requestu
	@Transactional
	public void blockModifyRequest(NarcoDataReqeustModify reqeustModify){
		reqeustModify.setStatus(NarcoModifyRequestStatus.BLOCKEDMOD);
		narcoDataRequestModifyRepository.save(reqeustModify);
	}


    //Zapis uzytkownika do newslettera
    @Transactional
    public void saveNarcoEmailClient(PoloNarcoMail poloNarcoMail){
	Optional<NarcoEmailClients> emailClient = emailNarcoClientsService.findOneByEmail(poloNarcoMail.getEmail());
	if(emailClient.isPresent()){ throw new ClientExistsException();}
	NarcoEmailClients newEmailClient = new NarcoEmailClients();
	newEmailClient.setName(poloNarcoMail.getName());
	newEmailClient.setEmail(poloNarcoMail.getEmail());
	newEmailClient.setTelephone(poloNarcoMail.getTelephone());
	newEmailClient.setApproved(poloNarcoMail.getIsApproved());
	newEmailClient.setApprovalDate(LocalDateTime.now());
	// Sprawdzamy co z tym statusem isRequest w NarcoHelperDataService* i czy tym operujemy
	narcoEmailClientsRepository.save(newEmailClient);
	applicationEventPublisher.publishEvent(new NarcoEmailClientsJoinEvent(poloNarcoMail));
}
    
}
