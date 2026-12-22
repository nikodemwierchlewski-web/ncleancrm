package com.example.Ncleanblogapp.services;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.*;
import com.example.Ncleanblogapp.models.EmailClients;
import com.example.Ncleanblogapp.repositories.EmailClientsRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EmailClientsService {

    @Autowired
    private EmailClientsRepository emailClientsRepository;
    
    public EmailClients save(EmailClients emailClients){
        return emailClientsRepository.save(emailClients);
    }

    public List<EmailClients> getAll(){
        return emailClientsRepository.findAll();
    }
}
