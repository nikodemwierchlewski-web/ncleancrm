package com.example.Ncleanblogapp.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.Ncleanblogapp.models.Offer;

public interface OfferRepository extends JpaRepository<Offer,Long> {
    List<Offer> findAllByOrderByIdAsc();
    boolean existsByOffcanvasOption(String offcanvasOption);
}
