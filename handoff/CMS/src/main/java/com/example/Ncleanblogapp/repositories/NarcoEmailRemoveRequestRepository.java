package com.example.Ncleanblogapp.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NarcoEmailRemoveRequest;
import com.example.Ncleanblogapp.models.Enums.NarcoRemovingStatus;

@Repository
public interface NarcoEmailRemoveRequestRepository extends JpaRepository<NarcoEmailRemoveRequest, Long> {

    public Optional <NarcoEmailRemoveRequest> findOneByNarcoEmailClientsEmail(String email);

    public Optional <NarcoEmailRemoveRequest> findFirstByAuthCodeAndStatusOrderByIdDesc(String authCode, NarcoRemovingStatus status);
    public boolean existsByAuthCode(String authCode);

    	// Wyszukiwanie listy po statusie COMPLETED
	public List<NarcoEmailRemoveRequest> findRequestsByStatus(NarcoRemovingStatus status);
	// Wyszukiwanie listy po 3 probach i statusie BLOCKED
	public List<NarcoEmailRemoveRequest> findRequestsByNumberOfRequestsAndStatusAndExpiredDateBefore(int numberOfRequests, NarcoRemovingStatus status,LocalDateTime expiredDate);
    
}
