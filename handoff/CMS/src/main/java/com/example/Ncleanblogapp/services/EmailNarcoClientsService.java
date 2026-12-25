package com.example.Ncleanblogapp.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.models.Subscriber;
import com.example.Ncleanblogapp.repositories.NarcoEmailClientsRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EmailNarcoClientsService {

    @Autowired
    NarcoEmailClientsRepository narcoEmailClientsRepository;

    public NarcoEmailClients save(NarcoEmailClients narcoEmailClients){
        narcoEmailClients.setApprovalDate(LocalDateTime.now());
        narcoEmailClients.setRequestTrue(false);
        return narcoEmailClientsRepository.save(narcoEmailClients);
    }

    public List<Subscriber> subscribers(){
        return narcoEmailClientsRepository.subscribers();
    }

    /** Szuka w imieniu, adresie i telefonie: bez polskich liter, a numer także ze spacjami i z +48. */
    public static List<Subscriber> matching(List<Subscriber> all, String text){
        String wanted = Slug.plain(text.strip()), digits = text.replaceAll("\\D", "").replaceFirst("^48(?=\\d{9}$)", "");
        return all.stream().filter(one -> Slug.plain(one.name() + " " + one.email()).contains(wanted)
            || digits.length() > 2 && one.telephone() != null && one.telephone().contains(digits)).toList();
    }

    public void deleteEmailClient(Long id){
         narcoEmailClientsRepository.deleteById(id);
    }

    public Optional <NarcoEmailClients> findOneByEmail(String email){
        return narcoEmailClientsRepository.findOneByEmail(email);
    }
    
    public void deleteUserData(NarcoEmailClients narcoEmailClientToDelete){
        if (narcoEmailClientToDelete == null || narcoEmailClientToDelete.getId() == null) {
            throw new IllegalArgumentException("Cannot delete NarcoEmailClient: ID is null.");
        }
        Optional<NarcoEmailClients> foundClient = narcoEmailClientsRepository.findById(narcoEmailClientToDelete.getId());
        foundClient.ifPresent(narcoEmailClientsRepository::delete);
    }
}
