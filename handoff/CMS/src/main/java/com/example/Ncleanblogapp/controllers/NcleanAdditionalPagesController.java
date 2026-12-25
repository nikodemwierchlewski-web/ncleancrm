package com.example.Ncleanblogapp.controllers;

import java.security.Principal;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.FormRejected;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.Opinions;
import com.example.Ncleanblogapp.services.PageLook;
import com.example.Ncleanblogapp.services.Quote;
import com.example.Ncleanblogapp.services.ServicePages;
import com.example.Ncleanblogapp.services.SitePhotos;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.PostMapping;



@Controller
public class NcleanAdditionalPagesController {
    /** Wiersz listy podstron w panelu. */
    public record Row(Long id, String name, String address) { }
    private static final String SERVICES = "Usługi", OTHERS = "Dzielnice i pozostałe";

    @Autowired
    private NcleanAdditionalPagesService ncleanAdditionalPagesService;
    @Autowired
    private FileService fileService;
    @Autowired
    private com.example.Ncleanblogapp.services.ThumbnailService thumbnails;
    @Autowired
    private com.example.Ncleanblogapp.services.OfferService offerService;
    @Autowired
    private com.example.Ncleanblogapp.services.NcleanHomeMostChoosedService sections;



    // Panel: wszystkie podstrony, najpierw usługi, potem dzielnice.
    @GetMapping("/manage/nclean/sites")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String list(Model model) {
        var groups = new java.util.LinkedHashMap<String, List<Row>>();
        groups.put(SERVICES, new java.util.ArrayList<>());
        groups.put(OTHERS, new java.util.ArrayList<>());
        for (var page : ncleanAdditionalPagesService.all())
            groups.get(ServicePages.bySlug(page.getDocumentUrl()) == null ? OTHERS : SERVICES)
                .add(new Row(page.getId(), ServicePages.shortName(page.getDocumentTitle()), "/wroclaw/" + page.getDocumentUrl()));
        groups.values().removeIf(List::isEmpty);
        model.addAttribute("groups", groups);
        return "nclean-additional-page-admin";
    }

    // Numer podstrony bierze się z adresu, a nie z formularza.
    @InitBinder("page")
    void onlyFormFields(WebDataBinder binder) {
        binder.setAllowedFields("documentTitle", "documentDescription", "documentKeywords", "documentUrl", "pageBody", "showLinkInFooter");
    }

    @GetMapping("/manage/nclean/sites/new")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String blank(Model model) {
        return form(model, new NcleanAdditionalPages(), null, null);
    }

    @PostMapping("/manage/nclean/sites/new")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String create(@Valid @ModelAttribute("page") NcleanAdditionalPages page, BindingResult result, Model model, RedirectAttributes redirect) {
        try {
            FormRejected.whenInvalid(result);
            NcleanAdditionalPages saved = ncleanAdditionalPagesService.createNewNcleanAdditionalPage(page);
            redirect.addFlashAttribute("success", "Podstrona dodana.");
            return "redirect:/manage/nclean/sites/edit/" + saved.getId();
        } catch (FormRejected rejected) {
            return form(model, page, null, rejected.getMessage());
        }
    }

    @GetMapping("/manage/nclean/sites/edit/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String edit(@PathVariable Long id, Model model) {
        NcleanAdditionalPages current = ncleanAdditionalPagesService.getAdditionalPageById(id);
        return form(model, current, current, null);
    }

    @PostMapping("/manage/nclean/sites/edit/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("page") NcleanAdditionalPages page, BindingResult result, Model model, RedirectAttributes redirect) {
        try {
            FormRejected.whenInvalid(result);
            ncleanAdditionalPagesService.newUpdateNcleanAdditionalPage(id, page);
            redirect.addFlashAttribute("success", "Zapisane.");
            return "redirect:/manage/nclean/sites/edit/" + id;
        } catch (FormRejected rejected) {
            return form(model, page, ncleanAdditionalPagesService.getAdditionalPageById(id), rejected.getMessage());
        }
    }

    /** Ten sam formularz dla nowej i zmienianej podstrony. Po błędzie wpisany tekst zostaje na ekranie. */
    private static String form(Model model, NcleanAdditionalPages page, NcleanAdditionalPages current, String error) {
        model.addAttribute("page", page);
        model.addAttribute("current", current);
        model.addAttribute("name", current == null ? "Nowa podstrona" : ServicePages.shortName(current.getDocumentTitle()));
        model.addAttribute("error", error);
        return "page_form";
    }

    @PostMapping("/manage/nclean/sites/delete/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        ncleanAdditionalPagesService.deleteNcleanAdditionalPage(id);
        redirect.addFlashAttribute("success", "Podstrona usunięta.");
        return "redirect:/manage/nclean/sites";
    }

    // Wyświetlanie podstrony dla zwykłych użytkowników
    @GetMapping("/wroclaw/{documentUrl}")
    public String showNcleanAdditionalPage(@PathVariable String documentUrl,Model model,HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        NcleanAdditionalPages searchedPage = ncleanAdditionalPagesService.getAdditionalPageByDocumentUrl(documentUrl);
        if (searchedPage == null) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        model.addAttribute("ncleanAdditionalPages", searchedPage);
        model.addAttribute("structuredData", ServicePages.page(searchedPage));
        var service = ServicePages.bySlug(documentUrl);
        boolean district = ServicePages.isDistrict(documentUrl);
        // Zdjęcia i film z panelu usług.
        var offer = service == null ? null : offerService.getAllOffers().stream()
            .filter(other -> service.offer().equals(other.getOffcanvasOption())).findFirst().orElse(null);
        List<String> gallery = offer == null ? List.of() : SitePhotos.gallery(service, offer.getImgRel(), fileService::has);
        var pairs = service == null ? List.<SitePhotos.Pair>of() : SitePhotos.of(service, fileService::has);
        model.addAttribute("service", service).addAttribute("area", ServicePages.area(searchedPage))
            .addAttribute("look", PageLook.of(thumbnails.sized(ncleanAdditionalPagesService.body(searchedPage)), service == null ? null : service.key(), district, !gallery.isEmpty()))
            .addAttribute("pairs", pairs).addAttribute("shareImage", SitePhotos.share(pairs, String.join(" ", gallery) + " " + searchedPage.getPageBody(), fileService::has))
            .addAttribute("gallery", gallery).addAttribute("video", offer == null ? null : offer.getOffcanvasYoutubeUrl());
        if (district) {
            var prices = new java.util.LinkedHashMap<ServicePages.ServicePage, java.util.List<ServicePages.Price>>();
            for (var other : java.util.List.of(ServicePages.FURNITURE, ServicePages.CARS)) {
                NcleanAdditionalPages page = ncleanAdditionalPagesService.getAdditionalPageByDocumentUrl(other.slug());
                if (page != null) prices.put(other, ServicePages.prices(page.getPageBody()));
            }
            model.addAttribute("districtPrices", prices).addAttribute("tiles", Quote.tiles(ncleanAdditionalPagesService.priceSections()))
                .addAttribute("districtsPage", ncleanAdditionalPagesService.exists(ServicePages.DISTRICTS)).addAttribute("opinions", Opinions.forPage(sections.opinions(), documentUrl));
        }
        model.addAttribute("loggedUser", loggedUser);
        return "nclean-additional-page";
    }
}
