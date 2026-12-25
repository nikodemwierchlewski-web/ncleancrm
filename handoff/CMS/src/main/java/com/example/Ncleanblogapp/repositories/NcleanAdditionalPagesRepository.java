package com.example.Ncleanblogapp.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.models.Offer;

import java.util.List;


@Repository
public interface NcleanAdditionalPagesRepository extends JpaRepository<NcleanAdditionalPages, Long> {
    public NcleanAdditionalPages getAdditionalPageByDocumentUrl(String documentUrl);
    public List<NcleanAdditionalPages> findAllByShowLinkInFooterTrueOrderByIdAsc();
    boolean existsByDocumentUrlAndIdNot(String documentUrl, Long id);
    boolean existsByDocumentUrl(String documentUrl);
    List<NcleanAdditionalPages> findAllByOrderByIdAsc();

}
