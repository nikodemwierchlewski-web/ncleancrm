package com.example.Ncleanblogapp.services;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.function.Predicate;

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

import lombok.RequiredArgsConstructor;

/** Zapisy do newslettera oraz potwierdzane kodem wypisanie i zmiana danych. Każda metoda to jeden zapis w bazie. */
@Service
@RequiredArgsConstructor
public class NarcoHelperDataService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final NarcoEmailClientsRepository clientTable;
    private final EmailNarcoClientsService clients;
    private final NarcoEmailRemoveRequestRepository removals;
    private final NarcoDataRequestModifyRepository changes;
    private final NarcoDataRequestsHistoryRepository history;
    private final ApplicationEventPublisher events;

    /** Kod działa raz i nie powtarza się w żadnej innej prośbie. */
    private static String newCode(Predicate<String> taken) {
        String code;
        do code = String.valueOf(RANDOM.nextInt(100000, 1000000)); while (taken.test(code));
        return code;
    }

    @Transactional
    public void saveNarcoEmailClient(PoloNarcoMail form) {
        if (clients.findOneByEmail(form.getEmail()).isPresent()) throw new ClientExistsException();
        NarcoEmailClients client = new NarcoEmailClients();
        client.setName(form.getName());
        client.setEmail(form.getEmail());
        client.setTelephone(form.getTelephone());
        client.setApproved(form.getIsApproved());
        client.setApprovalDate(LocalDateTime.now());
        clientTable.save(client);
        events.publishEvent(new NarcoEmailClientsJoinEvent(form));
    }

    // ---------- Wypisanie ----------

    @Transactional
    public void createDeleteRequest(String email) {
        NarcoEmailRemoveRequest request = new NarcoEmailRemoveRequest();
        request.setNarcoEmailClients(clients.findOneByEmail(email).orElseThrow(EmailNotFoundException::new));
        request.setCreatedAt(LocalDateTime.now());
        sendDeleteCode(request);
    }

    @Transactional
    public void resendDeleteRequestIfAllowed(NarcoEmailRemoveRequest request) {
        request.setSendDate(LocalDateTime.now());
        sendDeleteCode(request);
    }

    private void sendDeleteCode(NarcoEmailRemoveRequest request) {
        request.setAuthCode(newCode(removals::existsByAuthCode));
        request.setExpiredDate(LocalDateTime.now().plusMinutes(15));
        request.setNumberOfRequests(request.getNumberOfRequests() + 1);
        request.setStatus(NarcoRemovingStatus.SENDEDDEL);
        removals.save(request);
        events.publishEvent(new NarcoEmailRemoveRequestEvent(request));
    }

    @Transactional
    public void blockDeleteRequest(NarcoEmailRemoveRequest request) {
        request.setStatus(NarcoRemovingStatus.BLOCKEDDEL);
        removals.save(request);
    }

    @Transactional
    public void confirmDeleteRequest(String code) {
        NarcoEmailRemoveRequest request = removals.findFirstByAuthCodeAndStatusOrderByIdDesc(code, NarcoRemovingStatus.SENDEDDEL)
            .filter(one -> one.getNarcoEmailClients() != null).orElseThrow(InvalidAuthCodeException::new);
        if (request.getExpiredDate().isBefore(LocalDateTime.now())) throw new AuthCodeExpiredException();
        NarcoEmailClients client = request.getNarcoEmailClients();
        String email = client.getEmail();
        history.save(NarcoDataRequestsHistory.builder().deletedEmail(email).deletedName(client.getName())
            .telephone(client.getTelephone()).status(NarcoRemovingStatus.COMPLETEDDEL.name()).confirmationDate(LocalDateTime.now())
            .expiredDate(request.getExpiredDate()).numberOfRequests(request.getNumberOfRequests()).build());
        // Prośba musi puścić osobę, zanim baza pozwoli ją usunąć.
        request.setNarcoEmailClients(null);
        request.setStatus(NarcoRemovingStatus.COMPLETEDDEL);
        request.setConfirmationDate(LocalDateTime.now());
        removals.save(request);
        clients.deleteUserData(client);
        events.publishEvent(new NarcoEmailRemoveAuthorizationEvent(email));
    }

    // ---------- Zmiana danych ----------

    @Transactional
    public void createModifyRequestForUser(String email) {
        NarcoDataReqeustModify request = new NarcoDataReqeustModify();
        request.setNarcoEmailClients(clients.findOneByEmail(email).orElseThrow(EmailNotFoundException::new));
        resendModifyRequestForUser(request);
    }

    @Transactional
    public void resendModifyRequestForUser(NarcoDataReqeustModify request) {
        request.setAuthCode(newCode(changes::existsByAuthCode));
        request.setCreatedAt(LocalDateTime.now());
        request.setExpiredDate(LocalDateTime.now().plusHours(12));
        request.setNumberOfRequests(request.getNumberOfRequests() + 1);
        request.setStatus(NarcoModifyRequestStatus.SENDEDMOD);
        changes.save(request);
        events.publishEvent(new NarcoModifyDataRequestEvent(request));
    }

    @Transactional
    public void blockModifyRequest(NarcoDataReqeustModify request) {
        request.setStatus(NarcoModifyRequestStatus.BLOCKEDMOD);
        changes.save(request);
    }

    /** Puste pole w formularzu oznacza: bez zmiany. */
    @Transactional
    public void authorizeAndModifyUserData(PoloNarcoDataChangeAuth form) {
        NarcoDataReqeustModify request = changes.findFirstByAuthCodeAndStatusOrderByIdDesc(form.getAuthCode(), NarcoModifyRequestStatus.SENDEDMOD)
            .filter(one -> one.getNarcoEmailClients() != null).orElseThrow(InvalidAuthCodeException::new);
        if (request.getExpiredDate().isBefore(LocalDateTime.now())) throw new AuthCodeExpiredException();
        NarcoEmailClients client = request.getNarcoEmailClients();
        if (!form.getEmail().isEmpty()) client.setEmail(form.getEmail());
        if (!form.getName().isEmpty()) client.setName(form.getName());
        if (!form.getTelephone().isEmpty()) client.setTelephone(form.getTelephone());
        clients.save(client);
        request.setConfirmationDate(LocalDateTime.now());
        request.setStatus(NarcoModifyRequestStatus.COMPLETEDMOD);
        changes.save(request);
        events.publishEvent(new NarcoModifyDataAuthEvent(form));
    }
}
