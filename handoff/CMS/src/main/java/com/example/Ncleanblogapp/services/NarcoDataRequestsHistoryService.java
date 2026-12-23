package com.example.Ncleanblogapp.services;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.models.NarcoDataReqeustModify;
import com.example.Ncleanblogapp.models.NarcoDataRequestHistoryTransfer;
import com.example.Ncleanblogapp.models.NarcoDataRequestsHistory;
import com.example.Ncleanblogapp.models.NarcoEmailRemoveRequest;
import com.example.Ncleanblogapp.models.Enums.NarcoModifyRequestStatus;
import com.example.Ncleanblogapp.models.Enums.NarcoRemovingStatus;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestModifyRepository;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestsHistoryRepository;
import com.example.Ncleanblogapp.repositories.NarcoEmailRemoveRequestRepository;

@Service
public class NarcoDataRequestsHistoryService {
	@Autowired
	private NarcoEmailRemoveRequestRepository narcoEmailRemoveRequestRepository;
	
	@Autowired
	private NarcoDataRequestModifyRepository narcoDataRequestModifyRepository;

	@Autowired
	private NarcoDataRequestsHistoryRepository narcoDataRequestsHistoryRepository;
	
	// Funkcja ktora bedzie przegladac rekordy i je dodawac
	@Async
	@org.springframework.transaction.annotation.Transactional
	@Scheduled(cron = "0 0 1 * * *" ,zone = "Europe/Warsaw") // => Codziennie o 1:00
	public void refreshAndArchiveRequestsTables(){
		List<NarcoEmailRemoveRequest> deleteRequests = new ArrayList<>();
		deleteRequests.addAll(narcoEmailRemoveRequestRepository.findRequestsByStatus(NarcoRemovingStatus.COMPLETEDDEL));
		deleteRequests.addAll(narcoEmailRemoveRequestRepository.findRequestsByNumberOfRequestsAndStatusAndExpiredDateBefore(3,NarcoRemovingStatus.BLOCKEDDEL,LocalDateTime.now().minusHours(24)));
		List<NarcoDataReqeustModify> modifyRequests = new ArrayList<>();
		modifyRequests.addAll(narcoDataRequestModifyRepository.findRequestsByStatus(NarcoModifyRequestStatus.COMPLETEDMOD));
		modifyRequests.addAll(narcoDataRequestModifyRepository.findRequestsByNumberOfRequestsAndStatusAndExpiredDateBefore(3, NarcoModifyRequestStatus.BLOCKEDMOD,LocalDateTime.now().minusHours(24)));

		// Mapowanie histori remove
		List<NarcoDataRequestsHistory> historyFromRemoveRequests = deleteRequests.stream()
			// Potwierdzone usunięcie zapisało historię od razu i nie ma już danych klienta.
			.filter(req -> req.getNarcoEmailClients() != null).map(req ->
			NarcoDataRequestsHistory.builder().
			createdAt(req.getCreatedAt()).
			expiredDate(req.getExpiredDate()).
			confirmationDate(req.getConfirmationDate()).
			status(String.valueOf(req.getStatus())).
			numberOfRequests(req.getNumberOfRequests()).
			deletedEmail(req.getNarcoEmailClients().getEmail()).
			deletedName(req.getNarcoEmailClients().getName()).
			telephone(req.getNarcoEmailClients().getTelephone()).build()
		).collect(Collectors.toList());

		// Mapowanie historii edycji
		List<NarcoDataRequestsHistory> historyFromModifyRequests = modifyRequests.stream().map(req ->
			NarcoDataRequestsHistory.builder()
			.createdAt(req.getCreatedAt())
			.expiredDate(req.getExpiredDate())
			.confirmationDate(req.getConfirmationDate())
			.status(String.valueOf(req.getStatus()))
			.numberOfRequests(req.getNumberOfRequests())
			.deletedEmail(req.getNarcoEmailClients().getEmail())
			.deletedName(req.getNarcoEmailClients().getName())
			.telephone(req.getNarcoEmailClients().getTelephone()).build()
			).collect(Collectors.toList());

			// Łączymy wszystkie
			List<NarcoDataRequestsHistory> fullHistory = new ArrayList<>();
			fullHistory.addAll(historyFromRemoveRequests);
			fullHistory.addAll(historyFromModifyRequests);

			// Zapisz wszystkie
			narcoDataRequestsHistoryRepository.saveAll(fullHistory);

			// Usun rekordy ktore zostaly zebrane
			narcoEmailRemoveRequestRepository.deleteAllInBatch(deleteRequests);
			narcoDataRequestModifyRepository.deleteAllInBatch(modifyRequests);


	}
	

}
