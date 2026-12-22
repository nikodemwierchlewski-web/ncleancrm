package com.example.Ncleanblogapp.services;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import com.example.Ncleanblogapp.models.EmailClients;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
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

    public List<NarcoEmailClients> getAll(){
        return narcoEmailClientsRepository.findAll();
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
