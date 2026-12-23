package com.example.Ncleanblogapp.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NarcoDataReqeustModify;
import com.example.Ncleanblogapp.models.Enums.NarcoModifyRequestStatus;

@Repository
public interface NarcoDataRequestModifyRepository extends JpaRepository <NarcoDataReqeustModify, Long> {
	public Optional<NarcoDataReqeustModify> findOneByNarcoEmailClientsEmail(String email);
	public Optional<NarcoDataReqeustModify> findFirstByAuthCodeAndStatusOrderByIdDesc(String authCode, NarcoModifyRequestStatus status);
	public boolean existsByAuthCode(String authCode);

	public List<NarcoDataReqeustModify> findRequestsByStatus(NarcoModifyRequestStatus status);
	public List<NarcoDataReqeustModify> findRequestsByNumberOfRequestsAndStatusAndExpiredDateBefore(int numberOfRequests, NarcoModifyRequestStatus status,LocalDateTime expiredDate);
}