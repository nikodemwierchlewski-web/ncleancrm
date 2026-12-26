package com.example.Ncleanblogapp.controllers;
import com.example.Ncleanblogapp.services.HomeService;
import com.example.Ncleanblogapp.services.Opinions;
import com.example.Ncleanblogapp.services.Quote;
import com.example.Ncleanblogapp.services.ServicePages;
import com.example.Ncleanblogapp.services.SitePhotos;
import java.security.Principal;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.domain.Sort.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.Ncleanblogapp.dto.PostDto;
import com.example.Ncleanblogapp.models.NcleanEmail;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.repositories.PostRepository;
import com.example.Ncleanblogapp.services.ContactIntake;
import com.example.Ncleanblogapp.services.NcleanHomeMostChoosedService;
import com.example.Ncleanblogapp.services.OfferService;
import com.example.Ncleanblogapp.services.PostService;
import org.springframework.web.bind.annotation.PostMapping;



// With controller we can output to our html our services
// Controller that represents our HOME PAGE!
@Controller
public class HomeController {

    @Autowired
    private NcleanHomeMostChoosedService ncleanHomeMostChoosedService;
    @Autowired
    private PostService postService;
    @Autowired
    private OfferService offerService;
    @Autowired
    private ContactIntake intake;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private com.example.Ncleanblogapp.services.NcleanAdditionalPagesService ncleanAdditionalPagesService;

    // Usługi w formularzu. Podstrony wybierają je kluczem, np. /?usluga=kanapa#Kontakt
    private static final java.util.Map<String, String> SERVICES = new java.util.LinkedHashMap<>();
    static {
        SERVICES.put("kanapa", "Pranie kanapy");
        SERVICES.put("naroznik", "Pranie narożnika");
        SERVICES.put("materac", "Pranie materaca");
        SERVICES.put("fotele", "Pranie foteli i krzeseł");
        SERVICES.put("meble", "Pranie tapicerki meblowej");
        SERVICES.put("auta", "Pranie tapicerki samochodowej");
        SERVICES.put("mycie", "Mobilne mycie samochodu");
        SERVICES.put("reflektory", "Polerowanie reflektorów");
        SERVICES.put("lakier", "Polerowanie lakieru");
        SERVICES.put("dywany", "Pranie dywanów i wykładzin");
        SERVICES.put("sprzatanie", "Sprzątanie mieszkań i biur");
        SERVICES.put("ozonowanie", "Ozonowanie");
        SERVICES.put("firma", "Oferta dla firm");
        SERVICES.put("inne", "Inne zapytanie");
    }

    // W kolejności z formularza (fragments/quote.html)
    private static final List<String> FORM_FIELDS = List.of("telephone", "name", "message", "offer", "email");

    private static final String NOT_ACCEPTED = "Nie udało się przyjąć zgłoszenia. Spróbuj ponownie lub zadzwoń.";

    @GetMapping("/polityka-prywatnosci")
    public String getPrivacyPolicy() {
        return "polityka-prywatnosci";
    }

    @Autowired
    private com.example.Ncleanblogapp.services.FileService fileService;

    private void contactForm(Model model, String usluga) {
        if (!model.containsAttribute("ncleanEmail")) {
            NcleanEmail email = new NcleanEmail();
            if (usluga != null) email.setOffer(SERVICES.get(usluga));
            model.addAttribute("ncleanEmail", email);
        }
        model.addAttribute("formServices", SERVICES.values());
    }

    // Cały cennik w jednym miejscu.
    @GetMapping("/cennik")
    public String getPriceList(Model model, HttpServletRequest request, @RequestParam(required = false) String usluga) {
        var sections = ncleanAdditionalPagesService.priceSections();
        contactForm(model, usluga);
        model.addAttribute("priceSections", sections);
        String examples = Quote.examples(sections);
        model.addAttribute("priceDescription", "Cennik NCLEAN" + (examples.isEmpty() ? "" : ": " + examples)
            + ". Minimalne zamówienie 150 zł, dojazd we Wrocławiu gratis. Wycena w minutę.");
        model.addAttribute("structuredData", ServicePages.trail("Cennik", "/cennik"));
        model.addAttribute("shareImage", SitePhotos.share(SitePhotos.home(fileService::has), null, fileService::has));
        model.addAttribute("loggedUser", request.getUserPrincipal());
        return "cennik";
    }

    /** Środek okna „Poproś o wycenę”: pozycje cennika dla tej usługi i krótki formularz. Nie jest osobną stroną. */
    @GetMapping(value = "/cennik", params = "okno")
    public String getQuoteWindow(Model model, HttpServletResponse response, @RequestParam(required = false) String usluga) {
        response.setHeader("X-Robots-Tag", "noindex");
        contactForm(model, usluga);
        model.addAttribute("quote", Quote.window(usluga, ncleanAdditionalPagesService.priceSections(), SERVICES.containsKey(usluga == null ? "" : usluga)));
        return "fragments/quote :: window";
    }

    // Nclean Homepage
    @GetMapping("/")
    public String getHomePage(Model model, HttpServletRequest request, @RequestParam(required = false) String usluga) {
        var newest = postRepository.findAll(PageRequest.of(0, 10, Sort.by("id").descending()));

        model.addAttribute("mostChoosed", ncleanHomeMostChoosedService.findOneBySectionName("mostChosed"));
        model.addAttribute("opinions", ncleanHomeMostChoosedService.opinions());
        model.addAttribute("posts", newest.getContent().stream().map(PostDto::new).toList());
        contactForm(model, usluga);
        var services = offerService.getAllOffers().stream()
            .map(offer -> HomeService.of(offer, ncleanAdditionalPagesService::getAdditionalPageByDocumentUrl, fileService::has)).toList();
        model.addAttribute("homeServices", services).addAttribute("homeTiles", HomeService.tiles(services,
            ncleanAdditionalPagesService::getAdditionalPageByDocumentUrl, fileService::has));
        model.addAttribute("pricesShown", services.stream().anyMatch(service -> !service.prices().isEmpty()));
        var pairs = SitePhotos.home(fileService::has);
        model.addAttribute("pairs", pairs).addAttribute("shareImage", SitePhotos.share(pairs, null, fileService::has));
        var sections = ncleanAdditionalPagesService.priceSections();
        model.addAttribute("tiles", Quote.tiles(sections));
        String examples = Quote.examples(sections);
        if (!examples.isEmpty()) model.addAttribute("homeDescription",
            Character.toUpperCase(examples.charAt(0)) + examples.substring(1) + ", zamówienie od 150 zł. Ponad 100 opinii 5★ w Google. Mobilnie we Wrocławiu, dojazd gratis.");
        model.addAttribute("districtsPage", ncleanAdditionalPagesService.exists(ServicePages.DISTRICTS));
        model.addAttribute("loggedUser", request.getUserPrincipal());
        model.addAttribute("structuredData", ServicePages.business(ncleanHomeMostChoosedService.company()));
        return "nclean";
    }

    // NEW HOME
    @GetMapping("/blog")
        public String getPagningSorting(Model model, @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "6") int size,
            @RequestParam(defaultValue = "id,desc") String[] sort, HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        String sortField = "title".equals(sort[0]) ? "title" : "id";
        String sortDirection = sort.length > 1 && "asc".equals(sort[1]) ? "asc" : "desc";
        page = Math.max(page, 1);
        size = Math.min(Math.max(size, 1), 24);
        if (keyword != null && keyword.isBlank()) keyword = null;
        Direction direction = sortDirection.equals("desc") ? Sort.Direction.DESC : Sort.Direction.ASC;
        Order order = new Order(direction, sortField);

        Pageable pageable = PageRequest.of(page - 1, size, Sort.by(order));
        Page<Post> pageTuts;

        if (keyword == null) {
            pageTuts = postRepository.findAll(pageable);
        } else {
            pageTuts = postRepository.findByTitleContainingIgnoreCase(keyword, pageable);
            model.addAttribute("keyword", keyword);
        }

        model.addAttribute("posts", pageTuts.getContent().stream().map(PostDto::new).toList());
        if (!pageTuts.isEmpty()) {
            model.addAttribute("currentPage", pageTuts.getNumber() + 1);
            model.addAttribute("totalItems", pageTuts.getTotalElements());
            model.addAttribute("totalPages", pageTuts.getTotalPages());
            model.addAttribute("pageSize", size);
            model.addAttribute("sortField", sortField);
            model.addAttribute("sortDirection", sortDirection);
            model.addAttribute("reverseSortDirection", sortDirection.equals("asc") ? "desc" : "asc");
        }

        model.addAttribute("loggedUser", loggedUser);
        model.addAttribute("structuredData", ServicePages.trail("Blog", "/blog"));
        return "blog";
    }

    /** Zapytanie z JavaScriptem: strona się nie przeładowuje, a po błędzie wszystkie pola zostają na miejscu. */
    @PostMapping(value = "/send-email", headers = "X-Nclean")
    public ResponseEntity<Map<String, Object>> sendQuote(@jakarta.validation.Valid @ModelAttribute("ncleanEmail") NcleanEmail form,
            org.springframework.validation.BindingResult errors) {
        if (errors.hasErrors()) {
            var fields = new java.util.LinkedHashMap<String, Object>();
            for (String field : FORM_FIELDS) if (errors.hasFieldErrors(field)) fields.put(field, errors.getFieldError(field).getDefaultMessage());
            return ResponseEntity.unprocessableContent().body(Map.of("fields", fields));
        }
        try {
            intake.receive(form);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (RuntimeException failure) {
            return ResponseEntity.status(503).body(Map.of("error", NOT_ACCEPTED));
        }
    }

    // Droga bez JavaScriptu.
    @PostMapping("/send-email")
    public String sendContactEmail(@jakarta.validation.Valid @ModelAttribute("ncleanEmail") NcleanEmail form,
            org.springframework.validation.BindingResult errors,
            org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
        // Przeglądarka sama przewija do miejsca z adresu i stawia tam kursor.
        String place = "Kontakt";
        if (errors.hasErrors()) {
            place = FORM_FIELDS.stream().filter(errors::hasFieldErrors).findFirst().orElse(place);
            flash.addFlashAttribute("ncleanEmail", form);
            flash.addFlashAttribute("org.springframework.validation.BindingResult.ncleanEmail", errors);
            flash.addFlashAttribute("contactError", "Sprawdź dane w formularzu. Wiadomość nie została wysłana.");
        } else {
            try {
                intake.receive(form);
                flash.addFlashAttribute("contactSaved", true);
                place = "Wyslane";
            } catch (RuntimeException failure) {
                flash.addFlashAttribute("ncleanEmail", form);
                flash.addFlashAttribute("contactError", NOT_ACCEPTED);
            }
        }
        return "redirect:/#" + place;
    }
}
