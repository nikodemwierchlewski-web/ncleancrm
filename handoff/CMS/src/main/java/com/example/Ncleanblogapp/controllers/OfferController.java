package com.example.Ncleanblogapp.controllers;

import java.io.IOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.RequestMapping;

import com.example.Ncleanblogapp.models.Offer;
import com.example.Ncleanblogapp.models.OfferQa;
import com.example.Ncleanblogapp.models.PriceItem;
import com.example.Ncleanblogapp.services.FileService;
import com.example.Ncleanblogapp.services.OfferService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;



@Controller
// @RequestMapping("/manage/nclean")
public class OfferController {
    
    @Autowired
    private OfferService offerService;
    @Autowired
    private FileService fileService;

    // Zarządzanie offcanvami w panelu admina
    @GetMapping("/manage/nclean")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String listOffers(Model model, HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        model.addAttribute("offers", offerService.getAllOffers());
        model.addAttribute("loggedUser", loggedUser);
        return "nclean-manage";
    }

    // Formularz dodania nowej offcanvy
    @GetMapping("/manage/nclean/new")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String showAddOferrForm(Model model, HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        model.addAttribute("offer", new Offer());
        model.addAttribute("loggedUser", loggedUser);
        return "nclean-manage-new";
    }

    // Formularz edycji istniejącej offcanvy
    @GetMapping("/manage/nclean/edit/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String showEditForm(@PathVariable Long id, Model model,HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        model.addAttribute("offer", offerService.getOfferById(id));
        model.addAttribute("loggedUser", loggedUser);

        return "nclean-manage-edit";
    }

    // Formularz usunięcia całej offcanvy
    @PostMapping("/manage/nclean/delete/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String deleteFullOffer(@PathVariable Long id) {
        offerService.deleteOffer(id);
        
        return "redirect:/manage/nclean";
    }
    

    // Zapis danych offcanva formularz
    @PostMapping("/manage/nclean/create")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String createOffcanvasOffer(@ModelAttribute("offer") Offer offer,@RequestParam("fileMobile") MultipartFile fileMobile,@RequestParam("fileDesktop") MultipartFile fileDesktop,@RequestParam("imageFiles") MultipartFile[] imageFiles,RedirectAttributes redirectAttributes) {
        // Dzięki JPA/Hibernate, Spring automatycznie powiąże pola
        // w tym listy imgRel oraz price, jeśli nazwy pól w HTML się zgadzają.
        // offerService.saveOffer(offer);
        // offerService.createOfferWithImages(offer, imageFiles);
        // return "redirect:/nclean/manage";
        try{
            offerService.createFullOffcanva(offer, fileMobile, fileDesktop, imageFiles);
            redirectAttributes.addFlashAttribute("success","Oferta została utworzona pomyślnie!");
        } catch(Exception e){
            redirectAttributes.addFlashAttribute("error","Wystąpił błąd: "+e.getMessage());
            return "redirect:/manage/nclean/new";
        }
        return "redirect:/manage/nclean";
    }

    // OPERACJE OSOBNE OFFCANVAS

    // Zapis Kafelek Zdjęcie Mobilne
    @PostMapping("/manage/nclean/front-image/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveMobileFrontImage(@PathVariable Long id,@RequestParam("file") MultipartFile file) throws IOException {
        Offer offer = offerService.getOfferById(id);

        // Usuwamy stare zdjęcie z dysku
        if (offer.getFrontImageMobile() != null) {
            // Wyciągamy samą nazwę pliku ze ścieżki
            String oldFileName = offer.getFrontImageMobile().replace("/uploads/", "");
            fileService.deleteFiles(oldFileName);
        }

        // Zapis nowego zdjęcia
        String newPath = fileService.saveSingle(file);
        offer.setFrontImageMobile(newPath);
        offerService.saveOffer(offer);
        
        return "redirect:/manage/nclean/edit/" + id;
    }

    // Zapis Kafelek Zdjęcie Desktopowe
    @PostMapping("/manage/nclean/front-image-desktop/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveDesktopFrontImage(@PathVariable Long id,@RequestParam("file") MultipartFile file) throws IOException {
        Offer offer = offerService.getOfferById(id);

        // Usuwamy stare zdjęcie
        if (offer.getFrontImageDesktop() != null) {
            String oldFileName = offer.getFrontImageDesktop().replace("/uploads/","");
            fileService.deleteFiles(oldFileName);
        }

        // Zapis nowego
        String newPath = fileService.saveSingle(file);
        offer.setFrontImageDesktop(newPath);

        offerService.saveOffer(offer);
        
        return "redirect:/manage/nclean/edit/" + id;
    }

    // Zapis opisu zdjęcia do kafelka (ALT)
    @PostMapping("/manage/nclean/front-image-alt/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveFrontImageAlt(@PathVariable Long id,@RequestParam(value = "frontImageAlt",required = true) String frontImageAlt) {
        Offer offer = offerService.getOfferById(id);
        offer.setFrontImageAlt(frontImageAlt);
        offerService.saveOffer(offer);
        
        return "redirect:/manage/nclean/edit/" + id;
        
    }

    // Zapis tekstu buttona w kafelku
    @PostMapping("/manage/nclean/front-button/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveFrontButtonText(@PathVariable Long id,@RequestParam(value = "frontTextButton",required = true) String frontTextButton) {
        Offer offer = offerService.getOfferById(id);
        offer.setFrontTextButton(frontTextButton);
        offerService.saveOffer(offer);
        
        return "redirect:/manage/nclean/edit/" + id;
    }
    
    // Zapis OffcanvasHeader
    // 1. offerHeader -> Nagłówek Seo dla kafelka
    // 2. offcanvasOption -> Potrzebujemy id dla Buttona i offcanvy dla otwierania
    // 3. offcanvasHeader -> Potrzebujemy Headera dla offcanvaHeadera
    @PostMapping("/manage/nclean/offer-header/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveOfferHeader(@PathVariable Long id,@RequestParam(value = "offerHeader",required = true) String offerHeader) {
        Offer offer = offerService.getOfferById(id);
        // Nikuś wpisuje PRANIE TAPICERKI MOBILNEJ
        // 1. Zapisujemy offerHeader dla kafelka tak jak sobie to wpisał bo tekst h2 ma byc taki sam czytelny
        offer.setOfferHeader(offerHeader);
        // 2. Zapisujemy offcanvasOption zmniejszone i treamowane
        String offcanvasOption = offerHeader.toLowerCase().trim().replaceAll("\\s+", "-");
        offer.setOffcanvasOption(offcanvasOption);
        // 3. Zapisujemy offcanvasHeader -> takie jak wpisał
        offer.setOffcanvasHeader(offerHeader);
        offerService.saveOffer(offer);
        
        return "redirect:/manage/nclean/edit/" + id;
    }

    // Zapis filmiku Youtube
    @PostMapping("/manage/nclean/offcanva-yt/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveYoutubeUrl(@PathVariable Long id,@RequestParam String offcanvasYoutubeUrl) {
        offerService.updateYoutubeVideo(id, offcanvasYoutubeUrl);
        
        return "redirect:/manage/nclean/edit/" + id;
    }

    // Zapis opisu uslugi offcanva
    @PostMapping("/manage/nclean/offcanva-desc/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveOfferDescriptionOffcanvas(@PathVariable Long id,@RequestParam(value="offerDescription", required = true) String offerDescription) {
        Offer offer = offerService.getOfferById(id);
        offer.setOfferDescription(offerDescription);
        offerService.saveOffer(offer);
        
        return "redirect:/manage/nclean/edit/" + id;
    }
    
    
    // Zapis jak czyscimy Offcanvas
    @PostMapping("/manage/nclean/offcanva-how/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveHowWeCleanOffcanvas(@PathVariable Long id,@RequestParam(value = "steps", required = false) List<String> steps) {
        Offer offer = offerService.getOfferById(id);
        if(steps != null) {
            // Filtrowanie pustych pól aby nie zapisywać postych kroków
            List<String> filteredSteps = steps.stream().filter(s -> s != null && !s.trim().isEmpty()).collect(Collectors.toCollection(ArrayList::new));
            offer.setOffcanvasHowWeClean(filteredSteps);
        } else {
            // Jeśli użytkownik usunął wszystkie inputy i kliknął zapisz
            // offer.getOffcanvasHowWeClean().clear();
            offer.setOffcanvasHowWeClean(new ArrayList<>());
        }
        offerService.saveOffer(offer);
        return "redirect:/manage/nclean/edit/" + id;
    }
    
    // Zapis dobrze wiedziec Offcanvas
    @PostMapping("/manage/nclean/offcanva-good/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveGoodToKnowOffcanvas(@PathVariable Long id,@RequestParam(value = "knows", required = false) List<String> knows) {
        Offer offer = offerService.getOfferById(id);
        if(knows != null){
            List<String> filteredKnows = knows.stream().filter(s -> s != null && !s.trim().isEmpty()).collect(Collectors.toCollection(ArrayList::new));
            offer.setOffcanvasGoodToKnow(filteredKnows);
        } else {
            offer.setOffcanvasGoodToKnow(new ArrayList<>());
            // offer.getOffcanvasGoodToKnow().clear();
        }
        offerService.saveOffer(offer);
        return "redirect:/manage/nclean/edit/" + id;
    }

    // Zapis pytania i odpowiedzi Offcanvas
    @PostMapping("/manage/nclean/offcanva-qa/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveQuestionAndAnswersOffcanvas(@PathVariable Long id,@ModelAttribute("offer") Offer formOffer) {
        Offer existingOffer = offerService.getOfferById(id);
        // Filtrujemy liste z formularza aby pozbyc sie pustych wierszy
        if (formOffer.getOfferqa() != null) {
            List<OfferQa> cleanQa = formOffer.getOfferqa().stream().filter(qa -> qa.getQuestion() != null && !qa.getQuestion().isBlank()).filter(qa -> qa.getAnswer() != null && !qa.getAnswer().isBlank()).collect(Collectors.toCollection(ArrayList::new));
            existingOffer.setOfferqa(cleanQa);
        } else {
            // existingOffer.getOfferqa().clear();
            existingOffer.setOfferqa(new ArrayList<>());
        }

        offerService.saveOffer(existingOffer);
        
        return "redirect:/manage/nclean/edit/" + id;
    }
    
    
    

    // Zapis zdjęć do offcanvy
    @PostMapping("/manage/nclean/update-images/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String addImages(@PathVariable Long id, @RequestParam("imageFiles") MultipartFile[] files) {
        Offer offer = offerService.getOfferById(id);
        // Filtrujemy aby nie przetwarzac pustyvh pól
        if (files != null && files.length > 0 && !files[0].isEmpty()){
            List<String> newPaths = fileService.saveMultiple(files);
            offer.getImgRel().addAll(newPaths);
            offerService.saveOffer(offer);
        }

        
        return "redirect:/manage/nclean/edit/" + id;
    }

    // Usuwanie zdjęć offcanvy pojedyńczo
    @PostMapping("/manage/nclean/delete-image/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String deleteImage(@PathVariable Long id,@RequestParam("imagePath") String imagePath) {
        Offer offer = offerService.getOfferById(id);
        // Usuwamy sciezke z listy w bazie
        offer.getImgRel().remove(imagePath);
        offerService.saveOffer(offer);

        // Usuwamy plik fizycznie z dysku
        String fileName = imagePath.replace("/uploads/", "");
        try {
            fileService.deleteFiles(fileName);
        } catch (IOException e) {
            // Logowanie błędu jeśli plik nie istnieje

            throw new RuntimeException("Podany plik nie istnieje! Kasuje path z bazy");
        }
        
        return "redirect:/manage/nclean/edit/" + id;
    }

    // Zapis cennika offcanvas
    @PostMapping("/manage/nclean/offcanva-price/update/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String saveOffcanvasPriceTable(@PathVariable Long id,@ModelAttribute("offer") Offer formOffer) {
        Offer existingOffer = offerService.getOfferById(id);
        if (formOffer.getPrice() != null){
            List<PriceItem> cleanPrice = formOffer.getPrice().stream().filter(p -> p.getItemName() != null && !p.getItemName().isBlank()).filter(p -> p.getItemPrice() != null && !p.getItemPrice().isBlank()).collect(Collectors.toCollection(ArrayList::new));
            existingOffer.setPrice(cleanPrice);
        } else {
            // existingOffer.getPrice().clear();
            existingOffer.setPrice(new ArrayList<>());
        }
        offerService.saveOffer(existingOffer);
        
        return "redirect:/manage/nclean/edit/" + id;
    }
    
    
    
    
    
    
    
}
