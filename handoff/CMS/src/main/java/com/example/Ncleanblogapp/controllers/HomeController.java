package com.example.Ncleanblogapp.controllers;
import com.example.Ncleanblogapp.services.ServicePages;
import java.io.IOException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.domain.Sort.Order;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.Ncleanblogapp.dto.PostDto;
import com.example.Ncleanblogapp.models.FlippedBox;
import com.example.Ncleanblogapp.models.NcleanEmail;
import com.example.Ncleanblogapp.models.NcleanHomeMostChoosed;
import com.example.Ncleanblogapp.models.Offer;
import com.example.Ncleanblogapp.models.Opinion;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.repositories.PostRepository;
import com.example.Ncleanblogapp.services.ContactIntake;
import com.example.Ncleanblogapp.services.NcleanHomeMostChoosedService;
import com.example.Ncleanblogapp.services.OfferService;
import com.example.Ncleanblogapp.services.PostService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;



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


    @org.springframework.beans.factory.annotation.Value("${nclean.crm.calendar:false}")
    private boolean calendarEnabled;

    // Usługi w formularzu. Podstrony wybierają je kluczem, np. /?usluga=kanapa#Kontakt
    private static final java.util.Map<String, String> SERVICES = new java.util.LinkedHashMap<>();
    static {
        SERVICES.put("kanapa", "Pranie kanapy");
        SERVICES.put("naroznik", "Pranie narożnika");
        SERVICES.put("materac", "Pranie materaca");
        SERVICES.put("fotele", "Pranie foteli i krzeseł");
        SERVICES.put("meble", "Pranie tapicerki meblowej");
        SERVICES.put("auta", "Pranie tapicerki samochodowej");
        SERVICES.put("reflektory", "Polerowanie reflektorów");
        SERVICES.put("dywany", "Pranie dywanów i wykładzin");
        SERVICES.put("sprzatanie", "Sprzątanie mieszkań i biur");
        SERVICES.put("ozonowanie", "Ozonowanie");
        SERVICES.put("firma", "Oferta dla firm");
        SERVICES.put("inne", "Inne zapytanie");
    }

    @GetMapping("/polityka-prywatnosci")
    public String getPrivacyPolicy() {
        return "polityka-prywatnosci";
    }

    // Cały cennik w jednym miejscu. Ceny pochodzą ze stron usług, tutaj się ich nie wpisuje.
    @GetMapping("/cennik")
    public String getPriceList(Model model, HttpServletRequest request) {
        var sections = new ArrayList<ServicePages.PriceSection>();
        String examples = "";
        for (var service : ServicePages.PRICE_LIST) {
            var page = ncleanAdditionalPagesService.getAdditionalPageByDocumentUrl(service.slug());
            if (page == null) continue;
            if (service == ServicePages.FURNITURE) examples = ServicePages.priceSentence(ServicePages.prices(page.getPageBody()));
            var items = ServicePages.priceList(page.getPageBody());
            if (!items.isEmpty()) sections.add(new ServicePages.PriceSection(service, items));
        }
        if (!model.containsAttribute("ncleanEmail")) model.addAttribute("ncleanEmail", new NcleanEmail());
        model.addAttribute("formServices", SERVICES.values());
        model.addAttribute("serviceNames", SERVICES);
        model.addAttribute("priceSections", sections);
        model.addAttribute("priceDescription", "Cennik NCLEAN" + (examples.isEmpty() ? "" : ": " + examples)
            + ". Wrocław i okolice, dojazd gratis. Zaznacz, co czyścimy, i poproś o wycenę.");
        model.addAttribute("structuredData", ServicePages.priceListTrail());
        model.addAttribute("loggedUser", request.getUserPrincipal());
        return "cennik";
    }

    // Nclean Homepage
    @GetMapping("/")
    public String getHomePage(Model model, HttpServletRequest request, @RequestParam(required = false) String usluga) throws IOException {
        Principal loggedUser = request.getUserPrincipal();
        //0. Wczytujemy sekcje CMS
        NcleanHomeMostChoosed mostWantedSection = ncleanHomeMostChoosedService.findOneBySectionName("mostChosed");
        //1.  Wczytujemy offcanvasy
        List<Offer> offcanvasOffer = offerService.getAllOffers();
        // 2. Flipped Boxy
        ObjectMapper flippedBoxMapper = new ObjectMapper();
        // 3. Opinion wrappery
        ObjectMapper opinionMapper = new ObjectMapper();
        // 4. Posty
        Pageable postPageable = PageRequest.of(0,10,Sort.by("id").descending());
        Page<Post> postPage = postRepository.findAll(postPageable);
        List<PostDto> postsDto = postPage.getContent().stream().map(PostDto::new).collect(Collectors.toList());

        // Wczytujemy flipped boxy
        List<FlippedBox> flippedBoxes = flippedBoxMapper.readValue(new ClassPathResource("static/textFiles/flippedBoxText.json").getInputStream(), new TypeReference<List<FlippedBox>>() {});

        // Wczytujemy opinie
        List<Opinion> allOpinions = opinionMapper.readValue(new ClassPathResource("static/textFiles/opinionBox.json").getInputStream(), new TypeReference<List<Opinion>>() {});
        
        // Dzielimy listę na 4 mniejsze listy po 4 elementy (slajdy)
        List<List<Opinion>> slides = IntStream.range(0, (allOpinions.size() + 3) / 4).mapToObj(i -> allOpinions.subList(i * 4, Math.min(allOpinions.size(),(i+1) * 4))).collect(Collectors.toList());
    
        model.addAttribute("mostChoosed", mostWantedSection);
        model.addAttribute("offers", offcanvasOffer);
        model.addAttribute("flippedBoxes", flippedBoxes);
        model.addAttribute("opinionSlides", slides);
        model.addAttribute("posts", postsDto);
        if (!model.containsAttribute("ncleanEmail")) {
            NcleanEmail email = new NcleanEmail();
            if (usluga != null) email.setOffer(SERVICES.get(usluga));
            model.addAttribute("ncleanEmail", email);
        }
        model.addAttribute("formServices", SERVICES.values());
        // Usługi, które mają własną stronę, prowadzą z kafelka prosto do niej.
        var cards = new java.util.HashMap<String, ServicePages.Card>();
        for (var service : ServicePages.all()) {
            var page = ncleanAdditionalPagesService.getAdditionalPageByDocumentUrl(service.slug());
            if (page != null) cards.put(service.offer(), new ServicePages.Card(service, ServicePages.prices(page.getPageBody())));
        }
        model.addAttribute("serviceCards", cards);
        var furniture = cards.get(ServicePages.FURNITURE.offer());
        String examples = furniture == null ? "" : ServicePages.priceSentence(furniture.prices());
        if (!examples.isEmpty()) model.addAttribute("homeDescription",
            "Pranie tapicerki we Wrocławiu, dojazd gratis: " + examples + ". Pierzemy też auta i dywany. Poproś o wycenę.");
        model.addAttribute("pricesShown", cards.values().stream().anyMatch(card -> !card.prices().isEmpty()));
        model.addAttribute("districtsPage", ncleanAdditionalPagesService.exists(ServicePages.DISTRICTS));
        model.addAttribute("loggedUser", loggedUser);
        model.addAttribute("structuredData", ServicePages.business());
        model.addAttribute("calendarEnabled", calendarEnabled);
        return "nclean";
    }
    

    // NEW HOME
    @GetMapping("/blog")
        public String getPagningSorting(Model model, @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "6") int size,
            @RequestParam(defaultValue = "id,desc") String[] sort, HttpServletRequest request) {
        try {
            Principal loggedUser = request.getUserPrincipal();
            List<Post> posts = new ArrayList<Post>();

            model.addAttribute("services", ServicePages.all().stream()
                .filter(service -> ncleanAdditionalPagesService.exists(service.slug())).toList());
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

            posts = pageTuts.getContent();
            String emptyMessage = "Nie znaleziono żadnych postów !";
            
            if(posts.isEmpty()){
                model.addAttribute("emptyMessage", emptyMessage);
                model.addAttribute("posts", new ArrayList<>());
            } else {
                model.addAttribute("posts", posts);
                model.addAttribute("currentPage", pageTuts.getNumber() + 1);
                model.addAttribute("totalItems", pageTuts.getTotalElements());
                model.addAttribute("totalPages", pageTuts.getTotalPages());
                model.addAttribute("pageSize", size);
                model.addAttribute("sortField", sortField);
                model.addAttribute("sortDirection", sortDirection);
                model.addAttribute("reverseSortDirection", sortDirection.equals("asc") ? "desc" : "asc");
            }

            model.addAttribute("loggedUser", loggedUser);

        } catch (Exception e) {
            model.addAttribute("message", e.getMessage());
        }
        return "blog";
    }

    @PostMapping("/send-email")
    public String sendContactEmail(@jakarta.validation.Valid @ModelAttribute("ncleanEmail") NcleanEmail form,
            org.springframework.validation.BindingResult errors,
            org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
        if (errors.hasErrors()) {
            flash.addFlashAttribute("ncleanEmail", form);
            flash.addFlashAttribute("org.springframework.validation.BindingResult.ncleanEmail", errors);
            flash.addFlashAttribute("contactError", "Sprawdź dane w formularzu. Wiadomość nie została wysłana.");
        } else {
            try {
                intake.receive(form);
                flash.addFlashAttribute("contactSaved", true);
            } catch (RuntimeException failure) {
                flash.addFlashAttribute("ncleanEmail", form);
                flash.addFlashAttribute("contactError", "Nie udało się przyjąć zgłoszenia. Spróbuj ponownie lub zadzwoń.");
            }
        }
        return "redirect:/#Kontakt";
    }
}
