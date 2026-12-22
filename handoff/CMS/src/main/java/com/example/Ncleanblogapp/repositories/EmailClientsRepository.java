package com.example.Ncleanblogapp.repositories;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.EmailClients;



@Repository
public interface EmailClientsRepository extends JpaRepository<EmailClients,Long>{
     
}
