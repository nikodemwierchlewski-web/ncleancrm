package com.example.Ncleanblogapp.controllers;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.models.Offer;
import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.FormRejected;
import com.example.Ncleanblogapp.services.HomeService;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.OfferService;
import com.example.Ncleanblogapp.services.ServicePages;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.propertyeditors.CustomCollectionEditor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Panel usług. Opis, kroki i pytania pokazuje strona główna. Ceny usługi z własną podstroną zmienia się na tej podstronie. */
@Controller
@RequestMapping("/manage/nclean")
@PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
@RequiredArgsConstructor
public class OfferController {
    /** Wiersz listy usług. Podstrony nie ma, gdy całą usługę opisuje strona główna. */
    public record Row(Offer offer, NcleanAdditionalPages page) { }

    private final OfferService offers;
    private final NcleanAdditionalPagesService pages;
    private final FileService files;

    // Numer, zdjęcia i identyfikator usługi nigdy nie pochodzą z pól formularza.
    @InitBinder("offer")
    void onlyFormFields(WebDataBinder binder) {
        binder.setAllowedFields("offerHeader", "frontImageAlt", "offcanvasYoutubeUrl", "offerDescription",
            "offcanvasHowWeClean", "offcanvasGoodToKnow", "offerqa*", "price*");
    }

    // Jeden krok z przecinkami to nadal jeden krok, a nie kilka.
    @InitBinder
    void keepCommas(WebDataBinder binder) {
        binder.registerCustomEditor(List.class, new CustomCollectionEditor(List.class));
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("rows", offers.getAllOffers().stream().map(offer -> new Row(offer, page(offer))).toList());
        return "nclean-manage";
    }

    @GetMapping("/new")
    public String blank(Model model) {
        return form(model, new Offer(), null, null);
    }

    @PostMapping("/new")
    public String create(@ModelAttribute("offer") Offer offer, @RequestParam(required = false) MultipartFile file,
            @RequestParam(required = false) MultipartFile[] imageFiles, Model model, RedirectAttributes redirect) {
        try {
            offers.create(offer, file, imageFiles);
        } catch (FormRejected rejected) {
            return form(model, offer, null, rejected.getMessage());
        }
        redirect.addFlashAttribute("success", "Usługa dodana. Jest już na stronie głównej.");
        return "redirect:/manage/nclean";
    }

    @GetMapping("/edit/{id}")
    public String edit(@PathVariable Long id, Model model) {
        Offer current = offers.getOfferById(id);
        return form(model, current, current, null);
    }

    @PostMapping("/edit/{id}")
    public String update(@PathVariable Long id, @ModelAttribute("offer") Offer offer, @RequestParam(defaultValue = "false") boolean window,
            @RequestParam(defaultValue = "false") boolean prices,
            @RequestParam(required = false) MultipartFile file, @RequestParam(required = false) MultipartFile[] imageFiles,
            @RequestParam(required = false) List<String> removePhotos, Model model, RedirectAttributes redirect) {
        try {
            offers.update(id, offer, window, prices, file, imageFiles, removePhotos);
        } catch (FormRejected rejected) {
            return form(model, offer, offers.getOfferById(id), rejected.getMessage());
        }
        redirect.addFlashAttribute("success", "Zapisane.");
        return "redirect:/manage/nclean/edit/" + id;
    }

    /** Usługa ze strony głównej z tym, co jest teraz w formularzu. Niczego nie zapisuje. */
    @PostMapping({"/preview", "/preview/{id}"})
    public String preview(@PathVariable(required = false) Long id, @ModelAttribute("offer") Offer offer, Model model) {
        try {
            model.addAttribute("service", HomeService.of(offers.preview(id, offer), pages::getAdditionalPageByDocumentUrl, files::has));
        } catch (FormRejected rejected) {
            model.addAttribute("error", rejected.getMessage());
        }
        return "service_preview";
    }

    @PostMapping("/delete/{id}")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        offers.deleteOffer(id);
        redirect.addFlashAttribute("success", "Usługa usunięta.");
        return "redirect:/manage/nclean";
    }

    /** Ten sam formularz dla nowej i zmienianej usługi. Po błędzie wpisany tekst zostaje na ekranie. */
    private String form(Model model, Offer offer, Offer current, String error) {
        model.addAttribute("offer", offer);
        model.addAttribute("current", current);
        model.addAttribute("page", current == null ? null : page(current));
        model.addAttribute("error", error);
        return "service_form";
    }

    private NcleanAdditionalPages page(Offer offer) {
        var service = ServicePages.byOffer(offer.getOffcanvasOption());
        return service == null ? null : pages.getAdditionalPageByDocumentUrl(service.slug());
    }
}
