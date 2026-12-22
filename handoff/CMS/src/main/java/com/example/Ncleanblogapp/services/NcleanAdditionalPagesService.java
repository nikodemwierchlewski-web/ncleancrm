package com.example.Ncleanblogapp.services;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.repositories.NcleanAdditionalPagesRepository;

import jakarta.transaction.Transactional;

@Service
public class NcleanAdditionalPagesService {
    
    @Autowired
    private  NcleanAdditionalPagesRepository ncleanAdditionalPagesRepository;
    @Autowired
    private PanelPhotos photos;

    public Page<NcleanAdditionalPages> getPaginatedList(Pageable page){
        int pageSize = page.getPageSize();
        int currentPage = page.getPageNumber();
        int startItem = currentPage * pageSize;

        List<NcleanAdditionalPages> list;

        if(ncleanAdditionalPagesRepository.findAll().size() < startItem) {
            list = Collections.emptyList();
        } else {
            int toIndex = Math.min(startItem + pageSize, ncleanAdditionalPagesRepository.findAll().size());
            list = ncleanAdditionalPagesRepository.findAll().subList(startItem,toIndex);
        }
        Page<NcleanAdditionalPages> additionalPage = new PageImpl<NcleanAdditionalPages>(list, PageRequest.of(currentPage,pageSize),ncleanAdditionalPagesRepository.findAll().size());
        return additionalPage;
    }

    // Tworzenie podstrony
    @Transactional(rollbackOn = Exception.class)
    public void createNewNcleanAdditionalPage(NcleanAdditionalPages form){
        String url = Slug.of(form.getDocumentUrl(), 100);
        if (url.isEmpty()) throw new FormRejected("Wpisz adres podstrony, np. pranie-tapicerki-fabryczna.");
        if (ncleanAdditionalPagesRepository.existsByDocumentUrl(url))
            throw new FormRejected("Adres „" + url + "” ma już inna podstrona. Wpisz inny.");
        requireBody(form.getPageBody());
        var page = new NcleanAdditionalPages();
        page.setDocumentUrl(url);
        copy(form, page);
        ncleanAdditionalPagesRepository.save(page);
    }

    // Aktualizowanie podstrony
    @Transactional(rollbackOn = Exception.class)
    public void newUpdateNcleanAdditionalPage(Long id, NcleanAdditionalPages form){
        NcleanAdditionalPages page = getAdditionalPageById(id);
        // Adres znany z Google zostaje co do znaku, dopóki nikt go świadomie nie zmieni.
        if (!page.getDocumentUrl().equals(form.getDocumentUrl())) {
            String url = Slug.of(form.getDocumentUrl(), 100);
            if (url.isEmpty()) throw new FormRejected("Wpisz adres podstrony, np. pranie-tapicerki-fabryczna.");
            if (ncleanAdditionalPagesRepository.existsByDocumentUrlAndIdNot(url, id))
                throw new FormRejected("Adres „" + url + "” ma już inna podstrona. Wpisz inny.");
            page.setDocumentUrl(url);
        }
        requireBody(form.getPageBody());
        copy(form, page);
        ncleanAdditionalPagesRepository.save(page);
    }

    private static void requireBody(String body) {
        if (body == null || body.isBlank()) throw new FormRejected("Treść podstrony jest pusta. Niczego nie zapisano.");
    }

    private static void copy(NcleanAdditionalPages form, NcleanAdditionalPages page) {
        page.setDocumentTitle(form.getDocumentTitle());
        page.setDocumentDescription(form.getDocumentDescription());
        page.setDocumentKeywords(form.getDocumentKeywords());
        // Przeglądarka wysyła końce wierszy jako \r\n. W bazie zostaje jeden zapis.
        page.setPageBody(form.getPageBody().replace("\r\n", "\n"));
        page.setShowLinkInFooter(form.isShowLinkInFooter());
    }

    // Pobranie jednej podstrony po id
    public NcleanAdditionalPages getAdditionalPageById(Long id){
        return ncleanAdditionalPagesRepository.findById(id).orElseThrow(() -> new RuntimeException("Nie znaleziono danej podstrony!"));
    }
    // Pobranie podstrony po documentUrl
    public boolean exists(String documentUrl) {
        return ncleanAdditionalPagesRepository.existsByDocumentUrl(documentUrl);
    }

    public NcleanAdditionalPages getAdditionalPageByDocumentUrl(String documentUrl){
        return ncleanAdditionalPagesRepository.getAdditionalPageByDocumentUrl(documentUrl);
    }

    // Usuwanie podstrony
    @Transactional(rollbackOn = Exception.class)
    public void deleteNcleanAdditionalPage(Long id){
        NcleanAdditionalPages page = getAdditionalPageById(id);
        photos.release(page.getPageMobileImage());
        photos.release(page.getPageDesktopImage());
        ncleanAdditionalPagesRepository.delete(page);
    }

    public List<NcleanAdditionalPagesDto> getPagesForSitemap() {
        return ncleanAdditionalPagesRepository.findAll().stream().map(this::convertToDtoForFooter).collect(Collectors.toList());
    }

    public List<NcleanAdditionalPagesDto> getPagesForFooter() {
    return ncleanAdditionalPagesRepository.findAllByShowLinkInFooterTrue()
            .stream()
            .map(this::convertToDtoForFooter)
            .collect(Collectors.toList());
    }

    private NcleanAdditionalPagesDto convertToDtoForFooter (NcleanAdditionalPages ncleanAdditionalPages){
        String documentTitle = ncleanAdditionalPages.getDocumentTitle();
        String htmlUrl = ncleanAdditionalPages.getDocumentUrl();
        return new NcleanAdditionalPagesDto(documentTitle,htmlUrl);
    }
}
