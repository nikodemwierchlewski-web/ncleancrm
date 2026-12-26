package com.example.Ncleanblogapp.services;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.Ncleanblogapp.models.NarcoDataReqeustModify;
import com.example.Ncleanblogapp.models.NarcoDataRequestsHistory;
import com.example.Ncleanblogapp.models.NarcoDataRequestsHistory.NarcoDataRequestsHistoryBuilder;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.models.NarcoEmailRemoveRequest;
import com.example.Ncleanblogapp.models.Enums.NarcoModifyRequestStatus;
import com.example.Ncleanblogapp.models.Enums.NarcoRemovingStatus;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestModifyRepository;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestsHistoryRepository;
import com.example.Ncleanblogapp.repositories.NarcoEmailRemoveRequestRepository;

import lombok.RequiredArgsConstructor;

/** W nocy zakończone i zablokowane prośby z newslettera przechodzą do historii. Po zablokowaniu na dobę można prosić od nowa. */
@Service
@RequiredArgsConstructor
public class NarcoDataRequestsHistoryService {
    private static final int LIMIT = 3;

    private final NarcoEmailRemoveRequestRepository removals;
    private final NarcoDataRequestModifyRepository changes;
    private final NarcoDataRequestsHistoryRepository history;

    @Async
    @Transactional
    @Scheduled(cron = "0 0 1 * * *", zone = "Europe/Warsaw")
    public void refreshAndArchiveRequestsTables() {
        var dayAgo = LocalDateTime.now().minusHours(24);
        List<NarcoEmailRemoveRequest> left = new ArrayList<>(removals.findRequestsByStatus(NarcoRemovingStatus.COMPLETEDDEL));
        left.addAll(removals.findRequestsByNumberOfRequestsAndStatusAndExpiredDateBefore(LIMIT, NarcoRemovingStatus.BLOCKEDDEL, dayAgo));
        List<NarcoDataReqeustModify> changed = new ArrayList<>(changes.findRequestsByStatus(NarcoModifyRequestStatus.COMPLETEDMOD));
        changed.addAll(changes.findRequestsByNumberOfRequestsAndStatusAndExpiredDateBefore(LIMIT, NarcoModifyRequestStatus.BLOCKEDMOD, dayAgo));

        history.saveAll(Stream.concat(
            // Potwierdzone usunięcie zapisało historię od razu i nie ma już danych klienta.
            left.stream().filter(request -> request.getNarcoEmailClients() != null).map(request -> about(request.getNarcoEmailClients())
                .createdAt(request.getCreatedAt()).expiredDate(request.getExpiredDate()).confirmationDate(request.getConfirmationDate())
                .status(String.valueOf(request.getStatus())).numberOfRequests(request.getNumberOfRequests()).build()),
            changed.stream().map(request -> about(request.getNarcoEmailClients())
                .createdAt(request.getCreatedAt()).expiredDate(request.getExpiredDate()).confirmationDate(request.getConfirmationDate())
                .status(String.valueOf(request.getStatus())).numberOfRequests(request.getNumberOfRequests()).build())).toList());
        removals.deleteAllInBatch(left);
        changes.deleteAllInBatch(changed);
    }

    private static NarcoDataRequestsHistoryBuilder about(NarcoEmailClients client) {
        return NarcoDataRequestsHistory.builder().deletedEmail(client.getEmail()).deletedName(client.getName()).telephone(client.getTelephone());
    }
}
