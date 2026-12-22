package com.example.Ncleanblogapp.repositories;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NarcoEmailClients;

@Repository
public interface NarcoEmailClientsRepository extends JpaRepository<NarcoEmailClients,Long> {

    Optional<NarcoEmailClients> findOneByEmail(String email);
    
}
