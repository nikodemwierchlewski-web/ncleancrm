package com.example.Ncleanblogapp.services;

import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.exceptions.EmailNotFoundException;
import com.example.Ncleanblogapp.exceptions.RateLimitExceededException;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.repositories.NarcoDataRequestModifyRepository;

import lombok.RequiredArgsConstructor;

/** Prośba o zmianę danych w newsletterze: kod przychodzi najwyżej trzy razy, potem prośba jest zablokowana. */
@Service
@RequiredArgsConstructor
public class NarcoModifyRequestService {
    private final NarcoDataRequestModifyRepository requests;
    private final EmailNarcoClientsService clients;
    private final NarcoHelperDataService newsletter;

    public void processUserChangeData(String email) {
        NarcoEmailClients client = clients.findOneByEmail(email).orElseThrow(EmailNotFoundException::new);
        var known = requests.findOneByNarcoEmailClientsEmail(client.getEmail()).orElse(null);
        if (known == null) newsletter.createModifyRequestForUser(email);
        else if (known.getNumberOfRequests() < 3) newsletter.resendModifyRequestForUser(known);
        else {
            newsletter.blockModifyRequest(known);
            throw new RateLimitExceededException();
        }
    }
}
