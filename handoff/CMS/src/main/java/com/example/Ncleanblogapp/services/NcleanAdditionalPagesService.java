package com.example.Ncleanblogapp.services;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.repositories.NcleanAdditionalPagesRepository;

import jakarta.transaction.Transactional;

@Service
public class NcleanAdditionalPagesService {
    
    @Autowired
    private  NcleanAdditionalPagesRepository ncleanAdditionalPagesRepository;
    @Autowired
    private PanelPhotos photos;

    /** Wszystkie podstrony według nazwy. */
    public List<NcleanAdditionalPages> all() {
        return ncleanAdditionalPagesRepository.findAll(Sort.by("documentTitle", "id"));
    }

    // Tworzenie podstrony
    @Transactional(rollbackOn = Exception.class)
    public NcleanAdditionalPages createNewNcleanAdditionalPage(NcleanAdditionalPages form){
        String url = Slug.of(form.getDocumentUrl(), 100);
        if (url.isEmpty()) throw new FormRejected("Wpisz adres podstrony, np. pranie-tapicerki-fabryczna.");
        if (ncleanAdditionalPagesRepository.existsByDocumentUrl(url))
            throw new FormRejected("Adres „" + url + "” ma już inna podstrona. Wpisz inny.");
        requireBody(form.getPageBody());
        var page = new NcleanAdditionalPages();
        page.setDocumentUrl(url);
        copy(form, page);
        return ncleanAdditionalPagesRepository.save(page);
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
        return ncleanAdditionalPagesRepository.findById(id).orElseThrow(NotFoundException::new);
    }
    // Pobranie podstrony po documentUrl
    public boolean exists(String documentUrl) {
        return ncleanAdditionalPagesRepository.existsByDocumentUrl(documentUrl);
    }

    public NcleanAdditionalPages getAdditionalPageByDocumentUrl(String documentUrl){
        return ncleanAdditionalPagesRepository.getAdditionalPageByDocumentUrl(documentUrl);
    }

    /** Ceny pochodzą ze stron usług, nigdzie indziej się ich nie wpisuje. */
    public List<ServicePages.PriceSection> priceSections() {
        var sections = new java.util.ArrayList<ServicePages.PriceSection>();
        for (var service : ServicePages.PRICE_LIST) {
            var page = getAdditionalPageByDocumentUrl(service.slug());
            var items = page == null ? List.<ServicePages.PriceItem>of() : ServicePages.priceList(page.getPageBody());
            if (!items.isEmpty()) sections.add(new ServicePages.PriceSection(service, items));
        }
        return sections;
    }

    /** Treść podstrony z cenami z cennika mebli tam, gdzie są powtórzone. */
    public String body(NcleanAdditionalPages page) {
        String body = page.getPageBody();
        if (body == null || !body.contains("data-cena")) return body;
        var furniture = getAdditionalPageByDocumentUrl(ServicePages.FURNITURE.slug());
        return furniture == null ? body : ServicePages.withPrices(body, ServicePages.priceList(furniture.getPageBody()));
    }

    /** Strona kanap powstaje dopiero po wgraniu treści. Do tego czasu jej tematy prowadzą na stronę mebli. */
    public ServicePages.ServicePage published(ServicePages.ServicePage service) {
        return service == ServicePages.SOFAS && !exists(service.slug()) ? ServicePages.FURNITURE : service;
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
        return ncleanAdditionalPagesRepository.findAllByOrderByIdAsc().stream().map(this::convertToDtoForFooter).collect(Collectors.toList());
    }

    /** Najpierw usługi, potem dzielnice. Bez stałej kolejności linki w stopce zmieniałyby miejsca po każdym zapisie podstrony. */
    public List<NcleanAdditionalPagesDto> getPagesForFooter() {
    return ncleanAdditionalPagesRepository.findAllByShowLinkInFooterTrueOrderByIdAsc()
            .stream()
            .sorted(java.util.Comparator.comparing(page -> ServicePages.bySlug(page.getDocumentUrl()) == null))
            .map(this::convertToDtoForFooter)
            .collect(Collectors.toList());
    }

    private NcleanAdditionalPagesDto convertToDtoForFooter (NcleanAdditionalPages ncleanAdditionalPages){
        String documentTitle = ncleanAdditionalPages.getDocumentTitle();
        String htmlUrl = ncleanAdditionalPages.getDocumentUrl();
        return new NcleanAdditionalPagesDto(documentTitle,htmlUrl);
    }
}
