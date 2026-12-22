package com.example.Ncleanblogapp.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NcleanHomeMostChoosed;

@Repository
public interface NcleanHomeMostChoosedRepository extends JpaRepository<NcleanHomeMostChoosed,Long> {
    Optional<NcleanHomeMostChoosed> findOneBySectionName(String sectionName); 
    List<NcleanHomeMostChoosed> findAllByOrderByIdAsc();
}
