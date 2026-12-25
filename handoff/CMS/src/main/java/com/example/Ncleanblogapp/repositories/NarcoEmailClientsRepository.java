package com.example.Ncleanblogapp.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.models.Subscriber;

@Repository
public interface NarcoEmailClientsRepository extends JpaRepository<NarcoEmailClients,Long> {

    Optional<NarcoEmailClients> findOneByEmail(String email);

    /** Od najnowszego zapisu, jednym zapytaniem dla całej listy. */
    @Query("select new com.example.Ncleanblogapp.models.Subscriber(c.id, c.name, c.email, c.telephone, c.isApproved, c.approvalDate) from NarcoEmailClients c order by c.id desc")
    List<Subscriber> subscribers();
    
}
