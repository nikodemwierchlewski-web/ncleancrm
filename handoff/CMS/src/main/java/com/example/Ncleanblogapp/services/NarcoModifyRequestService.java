package com.example.Ncleanblogapp.services;

import java.util.Optional;
import org.springframework.stereotype.Service;
import com.example.Ncleanblogapp.exceptions.EmailNotFoundException;
import com.example.Ncleanblogapp.exceptions.RateLimitExceededException;
import com.example.Ncleanblogapp.models.NarcoDataReqeustModify;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestModifyRepository;


@Service
public class NarcoModifyRequestService{

	private final EmailNarcoClientsService emailNarcoClientsService;
	private final NarcoDataRequestModifyRepository narcoDataRequestModifyRepository;
	private final NarcoHelperDataService narcoHelperDataService;

	public NarcoModifyRequestService(EmailNarcoClientsService emailNarcoClientsService,NarcoDataRequestModifyRepository narcoDataRequestModifyRepository,NarcoHelperDataService narcoHelperDataService){
		this.emailNarcoClientsService = emailNarcoClientsService;
		this.narcoDataRequestModifyRepository = narcoDataRequestModifyRepository;
		this.narcoHelperDataService = narcoHelperDataService;
	}

	// @Autowired
	// private EmailNarcoClientsService emailNarcoClientsService;

	// @Autowired
	// private NarcoDataRequestModifyRepository narcoDataRequestModifyRepository;
	
	// @Autowired
	// private ApplicationEventPublisher applicationEventPublisher;
	
	// Znajdz request poprzez adres email
	public Optional<NarcoDataReqeustModify> findRequestByEmail(String email){
		return narcoDataRequestModifyRepository.findOneByNarcoEmailClientsEmail(email);
	}
	
	// // Proces zmieniania danych
	// @Transactional
	// public void authorizeAndModifyUserData(PoloNarcoDataChangeAuth modifyRequest){
	// 	NarcoDataReqeustModify requestToApprove = narcoDataRequestModifyRepository.findOneByAuthCode(modifyRequest.getAuthCode()).orElseThrow(() -> new InvalidAuthCodeException());
	// 	NarcoEmailClients dataToModify = requestToApprove.getNarcoEmailClients();
	// 	if(requestToApprove.getExpiredDate().isBefore(LocalDateTime.now()))  new AuthCodeExpiredException();

	// 	if(!modifyRequest.getEmail().isEmpty()) { dataToModify.setEmail(modifyRequest.getEmail()); }
	// 	if(!modifyRequest.getName().isEmpty()) {dataToModify.setName(modifyRequest.getName()); }
	// 	if(!modifyRequest.getTelephone().isEmpty()) {dataToModify.setTelephone(modifyRequest.getTelephone()); }
	// 	requestToApprove.setConfirmationDate(LocalDateTime.now());
	// 	requestToApprove.setStatus(NarcoModifyRequestStatus.COMPLETEDMOD);
	// 	// Zapis danych w tabelii danych
	// 	emailNarcoClientsService.save(dataToModify);
	// 	// Zapis danych odnosnie requestu
	// 	narcoDataRequestModifyRepository.save(requestToApprove);
	// 	// Event
	// 	applicationEventPublisher.publishEvent(new NarcoModifyDataAuthEvent(modifyRequest));
		
		
	// }
	
	// // Modyfikacja requestu
	// @Transactional
	// public void resendModifyRequestForUser(NarcoDataReqeustModify modifyRequest){
	// 	int newAuthCode = ThreadLocalRandom.current().nextInt(100000,1000000);
	// 	modifyRequest.setAuthCode(String.valueOf(newAuthCode));
	// 	modifyRequest.setCreatedAt(LocalDateTime.now());
	// 	modifyRequest.setExpiredDate(LocalDateTime.now().plusHours(12));
	// 	modifyRequest.setNumberOfRequests(modifyRequest.getNumberOfRequests()+ 1);
	// 	modifyRequest.setStatus(NarcoModifyRequestStatus.SENDEDMOD);
	// 	applicationEventPublisher.publishEvent(new NarcoModifyDataRequestEvent(modifyRequest));
	
	// }
	
	// // Tworzenie requestu
	// @Transactional
	// public void createModifyRequestForUser(String email){
	// 	NarcoEmailClients dataToModify = emailNarcoClientsService.findOneByEmail(email).orElseThrow(() ->  new EmailNotFoundException());
	// 	NarcoDataReqeustModify newRequest = new NarcoDataReqeustModify();
	// 	int authCode = ThreadLocalRandom.current().nextInt(100000,1000000);
	// 	newRequest.setCreatedAt(LocalDateTime.now());
	// 	newRequest.setExpiredDate(LocalDateTime.now().plusHours(12));
	// 	newRequest.setAuthCode(String.valueOf(authCode));
	// 	newRequest.setStatus(NarcoModifyRequestStatus.SENDEDMOD);
	// 	newRequest.setNumberOfRequests(1);
	// 	newRequest.setNarcoEmailClients(dataToModify);
	// 	narcoDataRequestModifyRepository.save(newRequest);
	// 	applicationEventPublisher.publishEvent(new NarcoModifyDataRequestEvent(newRequest));
	// }
	
	// // Blokowanie requestu
	// @Transactional
	// public void blockRequest(NarcoDataReqeustModify reqeustModify){
	// 	reqeustModify.setStatus(NarcoModifyRequestStatus.BLOCKEDMOD);
	// 	narcoDataRequestModifyRepository.save(reqeustModify);
	// }
	
	// Funkcja procesujaca request zmiany 
	public void processUserChangeData(String email){
	NarcoEmailClients dataToModify = emailNarcoClientsService.findOneByEmail(email).orElseThrow(EmailNotFoundException::new);
	Optional <NarcoDataReqeustModify> optionalRequestUserDataModify = narcoDataRequestModifyRepository.findOneByNarcoEmailClientsEmail(dataToModify.getEmail());
	
	if(!optionalRequestUserDataModify.isPresent()){
		narcoHelperDataService.createModifyRequestForUser(email);
	} else if (optionalRequestUserDataModify.get().getNumberOfRequests() < 3) {
		narcoHelperDataService.resendModifyRequestForUser(optionalRequestUserDataModify.get());
	} else {
		narcoHelperDataService.blockModifyRequest(optionalRequestUserDataModify.get());
		throw new RateLimitExceededException();
	}
	
	}
	
}
