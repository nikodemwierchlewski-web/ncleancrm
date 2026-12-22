package com.example.Ncleanblogapp.services;

import java.util.Optional;

import org.springframework.stereotype.Service;
import com.example.Ncleanblogapp.exceptions.EmailNotFoundException;
import com.example.Ncleanblogapp.exceptions.RateLimitExceededException;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.models.NarcoEmailRemoveRequest;
import com.example.Ncleanblogapp.repositories.NarcoEmailRemoveRequestRepository;

@Service
public class NarcoEmailRemoveRequestService {
    private final NarcoEmailRemoveRequestRepository narcoEmailRemoveRequestRepository;
    private final EmailNarcoClientsService emailNarcoClientsService;
    private final NarcoHelperDataService narcoHelperDataService;

    public NarcoEmailRemoveRequestService(NarcoEmailRemoveRequestRepository narcoEmailRemoveRequestRepository,EmailNarcoClientsService emailNarcoClientsService,NarcoHelperDataService narcoHelperDataService){
        this.narcoEmailRemoveRequestRepository = narcoEmailRemoveRequestRepository;
        this.emailNarcoClientsService = emailNarcoClientsService;
        this.narcoHelperDataService = narcoHelperDataService;
    }
    
    // @Autowired
    // private NarcoEmailRemoveRequestRepository narcoEmailRemoveRequestRepository;

    // @Autowired
    // private EmailNarcoClientsService emailNarcoClientsService;

    // @Autowired
    // private ApplicationEventPublisher applicationEventPublisher;

    


    // // Event po tworzeniu nowego requestu
    // @Transactional
    // public void createDeleteRequest(String email){
    //     NarcoEmailClients narcoEmailClientToDelete = emailNarcoClientsService.findOneByEmail(email).orElseThrow(() -> new EmailNotFoundException());
    //     NarcoEmailRemoveRequest newRemoveRequest = new NarcoEmailRemoveRequest();
    //     int codeToDelete = ThreadLocalRandom.current().nextInt(100000, 1000000);
    //     newRemoveRequest.setNumberOfRequests(1);
    //     newRemoveRequest.setNarcoEmailClients(narcoEmailClientToDelete);
    //     newRemoveRequest.setWasSended(false);
    //     newRemoveRequest.setCreatedAt(LocalDateTime.now());
    //     newRemoveRequest.setGeneratedCodeToAuth(String.valueOf(codeToDelete));
    //     newRemoveRequest.setStatus(NarcoRemovingStatus.SENDEDDEL);
    //     narcoEmailRemoveRequestRepository.save(newRemoveRequest);
    //     applicationEventPublisher.publishEvent(new NarcoEmailRemoveRequestEvent(newRemoveRequest));
    // }

    public void narcoEmailRemoveRequestSave(NarcoEmailRemoveRequest request){
        narcoEmailRemoveRequestRepository.save(request);
    }

    public Optional<NarcoEmailRemoveRequest> findOneByEmail(String email){
        return narcoEmailRemoveRequestRepository.findOneByNarcoEmailClientsEmail(email);
    }

    // // Event dla update requestu
    // @Transactional
    // public void resendDeleteRequestIfAllowed(NarcoEmailRemoveRequest removeRequest){
        
    //         int codeToDelete = ThreadLocalRandom.current().nextInt(100000, 1000000);
    //         removeRequest.setGeneratedCodeToAuth(String.valueOf(codeToDelete));
    //         removeRequest.setSendDate(LocalDateTime.now());
    //         removeRequest.setStatus(NarcoRemovingStatus.SENDEDDEL);
    //         removeRequest.setNumberOfRequests(removeRequest.getNumberOfRequests() +1);
    //         removeRequest.setExpiredDate(LocalDateTime.now().plusMinutes(15));
    //         narcoEmailRemoveRequestRepository.save(removeRequest);
    //         applicationEventPublisher.publishEvent(new NarcoEmailRemoveRequestEvent(removeRequest));


    //     }

    // // Blokowanie requestu po 3 probie
    //  @Transactional
    //  public void blockDeleteRequest(NarcoEmailRemoveRequest removeRequest){
    //     removeRequest.setStatus(NarcoRemovingStatus.BLOCKEDDEL);
    //     narcoEmailRemoveRequestRepository.save(removeRequest);
    //  }   


    // Obsługa prośby o usunięcie Główna funkcja dla kontrolera!
    public void processDeleteRequest(String email){
        NarcoEmailClients clientDataToDelete = emailNarcoClientsService.findOneByEmail(email).orElseThrow(EmailNotFoundException::new);

        Optional<NarcoEmailRemoveRequest> optionalDeleteRequest = narcoEmailRemoveRequestRepository.findOneByNarcoEmailClientsEmail(clientDataToDelete.getEmail());
        if(!optionalDeleteRequest.isPresent()){
           narcoHelperDataService.createDeleteRequest(email);
        } else if(optionalDeleteRequest.get().getNumberOfRequests() < 3) {
           narcoHelperDataService.resendDeleteRequestIfAllowed(optionalDeleteRequest.get());
        } else {
           narcoHelperDataService.blockDeleteRequest(optionalDeleteRequest.get());
            throw new RateLimitExceededException();
        }
    }

//     // Service dla usunicia requestu RemoveRequestService
//     @Transactional
//     public void confirmDeleteRequest(String authCode){
// 	// int authCode = Integer.parseInt(authCode);
// 	NarcoEmailRemoveRequest requestToAccept = narcoEmailRemoveRequestRepository.findOneByAuthCode(authCode).orElseThrow(() -> new InvalidAuthCodeException()); 
// 	if(requestToAccept.getExpiredDate().isBefore(LocalDateTime.now())){
// 			throw new AuthCodeExpiredException();
// 	}
	
// 	NarcoEmailClients dataToDelete = requestToAccept.getNarcoEmailClients();
// 	String clientEmail = dataToDelete.getEmail();
// 	String clientName = dataToDelete.getName();
// 	emailNarcoClientsService.deleteUserData(dataToDelete);
// 	requestToAccept.setStatus(NarcoRemovingStatus.COMPLETEDDEL);
// 	requestToAccept.setConfirmationDate(LocalDateTime.now());
// 	narcoEmailRemoveRequestRepository.save(requestToAccept);
// 	applicationEventPublisher.publishEvent(new NarcoEmailRemoveAuthorizationEvent(clientEmail, clientName));
// }
}
