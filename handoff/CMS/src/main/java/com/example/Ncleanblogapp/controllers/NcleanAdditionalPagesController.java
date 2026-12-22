package com.example.Ncleanblogapp.controllers;

import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.FormRejected;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.ServicePages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.PostMapping;



@Controller
public class NcleanAdditionalPagesController {
    @Autowired
    private NcleanAdditionalPagesService ncleanAdditionalPagesService;
    @Autowired
    private FileService fileService;
    @Autowired
    private com.example.Ncleanblogapp.services.OfferService offerService;



    // Panel admina: Wyświetlanie listy dodatkowych stron
    @GetMapping("/manage/nclean/sites")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String showNcleanAdditionalPages(@RequestParam("page") Optional<Integer> page,@RequestParam("size") Optional<Integer> size, Model model,HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        int currentPage = page.orElse(1);
        int pageSize = size.orElse(5);
        // Zabezpieczenia
        Page<NcleanAdditionalPages> additionalPage = ncleanAdditionalPagesService.getPaginatedList(PageRequest.of(currentPage -1,pageSize));
        model.addAttribute("additionalPage", additionalPage);
        model.addAttribute("loggedUser", loggedUser);

        int totalPages = additionalPage.getTotalPages();
        if(totalPages > 0) {
            List<Integer> pageNumbers = IntStream.rangeClosed(1,totalPages).boxed().collect(Collectors.toList());
            model.addAttribute("pageNumbers", pageNumbers);
        }

        return "nclean-additional-page-admin";
    }

    // Panel admina: Wyświetlanie formularzu do utworzenia nowej podstrony
    @GetMapping("/manage/nclean/sites/new")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String showNcleanFormForCreatingAdditionalPage(Model model, HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        NcleanAdditionalPages ncleanAdditionalPage = new NcleanAdditionalPages();
        model.addAttribute("ncleanAdditionalPage", ncleanAdditionalPage);
        model.addAttribute("loggedUser", loggedUser);

        return "nclean-additional-page-new";
    }

    // Numer podstrony bierze się z adresu, a nie z formularza.
    @InitBinder({"ncleanAdditionalPage", "ncleanAdditionalPages"})
    void onlyFormFields(WebDataBinder binder) {
        binder.setAllowedFields("documentTitle", "documentDescription", "documentKeywords", "documentUrl", "pageBody", "showLinkInFooter");
    }

    // Panel admina: Tworzenie nowej podstrony. Po błędzie wpisany tekst zostaje na ekranie.
    @PostMapping("/manage/nclean/sites/create")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String createNcleanAdditionalPage(@Valid @ModelAttribute("ncleanAdditionalPage") NcleanAdditionalPages ncleanAdditionalPage,BindingResult result, HttpServletRequest request,RedirectAttributes redirectAttributes,Model model) {
        try {
            if (!result.hasErrors()) {
                ncleanAdditionalPagesService.createNewNcleanAdditionalPage(ncleanAdditionalPage);
                redirectAttributes.addFlashAttribute("success", "Podstrona została dodana.");
                return "redirect:/manage/nclean/sites";
            }
        } catch (FormRejected rejected) {
            model.addAttribute("error", rejected.getMessage());
        }
        model.addAttribute("loggedUser", request.getUserPrincipal());
        return "nclean-additional-page-new";
    }

    // Panel admina: Wyświetlanie formularza edycji podstrony
    @GetMapping("/manage/nclean/sites/edit/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String showFormToEditNcleanAdditionalPage(@PathVariable Long id,Model model, HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
       model.addAttribute("ncleanAdditionalPages", ncleanAdditionalPagesService.getAdditionalPageById(id));
       model.addAttribute("loggedUser", loggedUser);
        return "nclean-additional-page-edit";
    }

    // Panel admina: Edytowanie podstrony. Po błędzie wpisany tekst zostaje na ekranie.
    @PostMapping("/manage/nclean/sites/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String updateNcleanAdditionalPage(@PathVariable Long id,@Valid @ModelAttribute("ncleanAdditionalPages") NcleanAdditionalPages ncleanAdditionalPages,BindingResult result, HttpServletRequest request,RedirectAttributes redirectAttributes,Model model) {
        try {
            if (!result.hasErrors()) {
                ncleanAdditionalPagesService.newUpdateNcleanAdditionalPage(id, ncleanAdditionalPages);
                redirectAttributes.addFlashAttribute("success", "Podstrona została zapisana.");
                return "redirect:/manage/nclean/sites";
            }
        } catch (FormRejected rejected) {
            model.addAttribute("error", rejected.getMessage());
        }
        ncleanAdditionalPages.setId(id);
        model.addAttribute("loggedUser", request.getUserPrincipal());
        return "nclean-additional-page-edit";
    }

    // Panel admina: Usuwanie podstrony
    @PostMapping("/manage/nclean/sites/delete/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String deleteNcleanAdditionalPage(@PathVariable Long id) {
        ncleanAdditionalPagesService.deleteNcleanAdditionalPage(id);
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
        if (searchedPage.getPageBody() != null && ServicePages.isDistrict(documentUrl)) {
            var prices = new java.util.LinkedHashMap<ServicePages.ServicePage, java.util.List<ServicePages.Price>>();
            for (var service : java.util.List.of(ServicePages.FURNITURE, ServicePages.CARS)) {
                NcleanAdditionalPages page = ncleanAdditionalPagesService.getAdditionalPageByDocumentUrl(service.slug());
                if (page != null) prices.put(service, ServicePages.prices(page.getPageBody()));
            }
            model.addAttribute("districtPrices", prices);
            model.addAttribute("insertAt", ServicePages.introEnd(searchedPage.getPageBody()));
        }
        // Zdjęcia i film z panelu usług.
        ServicePages.all().stream().filter(service -> service.slug().equals(documentUrl)).findFirst().ifPresent(service ->
            offerService.getAllOffers().stream().filter(offer -> service.offer().equals(offer.getOffcanvasOption())).findFirst().ifPresent(offer -> {
                var photos = offer.getImgRel().stream().distinct().filter(path -> fileService.has(path.replace("/uploads/", ""))).toList();
                if (photos.isEmpty() || searchedPage.getPageBody() == null) return;
                model.addAttribute("gallery", photos);
                model.addAttribute("video", offer.getOffcanvasYoutubeUrl());
                model.addAttribute("service", service);
                model.addAttribute("insertAt", ServicePages.galleryAt(searchedPage.getPageBody()));
            }));
        model.addAttribute("loggedUser", loggedUser);
        return "nclean-additional-page";
    }
}
