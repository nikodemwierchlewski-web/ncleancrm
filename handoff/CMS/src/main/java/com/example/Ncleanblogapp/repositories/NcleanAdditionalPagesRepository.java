package com.example.Ncleanblogapp.repositories;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;

import java.util.Collection;
import java.util.List;


@Repository
public interface NcleanAdditionalPagesRepository extends JpaRepository<NcleanAdditionalPages, Long> {
    NcleanAdditionalPages getAdditionalPageByDocumentUrl(String documentUrl);
    List<NcleanAdditionalPages> findAllByDocumentUrlIn(Collection<String> documentUrls);
    /** Same tytuły i adresy. Stopka jest na każdej stronie, a treść wszystkich podstron to setki kilobajtów. */
    @Query("select new com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto(p.documentTitle, p.documentUrl) from NcleanAdditionalPages p where p.showLinkInFooter = true order by p.id")
    List<NcleanAdditionalPagesDto> footerLinks();
    @Query("select new com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto(p.documentTitle, p.documentUrl) from NcleanAdditionalPages p order by p.id")
    List<NcleanAdditionalPagesDto> links();
    boolean existsByDocumentUrlAndIdNot(String documentUrl, Long id);
    boolean existsByDocumentUrl(String documentUrl);
}
