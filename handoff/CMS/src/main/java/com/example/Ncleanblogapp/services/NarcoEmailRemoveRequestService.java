package com.example.Ncleanblogapp.services;

import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.exceptions.EmailNotFoundException;
import com.example.Ncleanblogapp.exceptions.RateLimitExceededException;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.repositories.NarcoEmailRemoveRequestRepository;

import lombok.RequiredArgsConstructor;

/** Prośba o wypisanie z newslettera: kod przychodzi najwyżej trzy razy, potem prośba jest zablokowana. */
@Service
@RequiredArgsConstructor
public class NarcoEmailRemoveRequestService {
    private final NarcoEmailRemoveRequestRepository requests;
    private final EmailNarcoClientsService clients;
    private final NarcoHelperDataService newsletter;

    public void processDeleteRequest(String email) {
        NarcoEmailClients client = clients.findOneByEmail(email).orElseThrow(EmailNotFoundException::new);
        var known = requests.findOneByNarcoEmailClientsEmail(client.getEmail()).orElse(null);
        if (known == null) newsletter.createDeleteRequest(email);
        else if (known.getNumberOfRequests() < 3) newsletter.resendDeleteRequestIfAllowed(known);
        else {
            newsletter.blockDeleteRequest(known);
            throw new RateLimitExceededException();
        }
    }
}
