package com.example.Ncleanblogapp.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NarcoDataRequestsHistory;

@Repository
public interface NarcoDataRequestsHistoryRepository extends JpaRepository<NarcoDataRequestsHistory,Long>{

}
