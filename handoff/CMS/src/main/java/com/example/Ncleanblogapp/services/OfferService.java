package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.example.Ncleanblogapp.models.Offer;
import com.example.Ncleanblogapp.models.OfferQa;
import com.example.Ncleanblogapp.models.PriceItem;
import com.example.Ncleanblogapp.repositories.OfferRepository;

import jakarta.transaction.Transactional;

@Service
public class OfferService {
    @Autowired
    private OfferRepository offerRepository;
    @Autowired
    private PanelPhotos photos;

    // Pobranie wszystkich ofert z bazy (do wyświetlenia na stronie)
    public List<Offer> getAllOffers() {
        return offerRepository.findAllByOrderByIdAsc();
    }
    // Pobranie jednej oferty po id
    public Offer getOfferById(Long id) {
        return offerRepository.findById(id).orElseThrow(() -> new RuntimeException("Oferta nie znaleziona!"));
    }

    // Zapis lub aktualizacja oferty
    @Transactional
    public Offer saveOffer(Offer offer){
        return offerRepository.save(offer);
    } 

    // Usunięcie oferty
    @Transactional
    public void deleteOffer(Long id){
        Offer offerToDelete = getOfferById(id);
        photos.release(offerToDelete.getFrontImageMobile());
        photos.release(offerToDelete.getFrontImageDesktop());
        if (offerToDelete.getImgRel() != null) offerToDelete.getImgRel().forEach(photos::release);
        offerRepository.delete(offerToDelete);
    }

    // Tworzenie całościowej offcanvy
    @Transactional(rollbackOn = Exception.class)
    public void createFullOffcanva(Offer offer, MultipartFile fileMobile, MultipartFile fileDesktop, MultipartFile[] galleryFiles){
        offer.setOffcanvasOption(freeOption(offer.getOfferHeader()));
        if (chosen(fileMobile)) offer.setFrontImageMobile(photos.addPath(fileMobile));
        if (chosen(fileDesktop)) offer.setFrontImageDesktop(photos.addPath(fileDesktop));
        offer.setImgRel(savedPaths(galleryFiles));
        // Zapisujemy offcanvasHeader -> takie jak wpisał
        offer.setOffcanvasHeader(offer.getOfferHeader());
        offer.setOffcanvasYoutubeUrl(extractYoutubeId(offer.getOffcanvasYoutubeUrl()));
        cleanOfferData(offer);
        offerRepository.save(offer);
    }

    /** Zmienia nazwę. Identyfikator zostaje, bo po nim strona usługi znajduje swój kafelek, zdjęcia i film. */
    @Transactional
    public void rename(Long id, String header) {
        if (header == null || header.isBlank()) throw new FormRejected("Wpisz nazwę usługi.");
        Offer offer = getOfferById(id);
        offer.setOfferHeader(header);
        offer.setOffcanvasHeader(header);
        if (offer.getOffcanvasOption() == null || offer.getOffcanvasOption().isBlank()) offer.setOffcanvasOption(freeOption(header));
        offerRepository.save(offer);
    }

    /** Identyfikator kafelka z nazwy: małe litery, cyfry i myślniki. Dwa takie same otwierałyby jedno okno. */
    private String freeOption(String header) {
        String option = header == null ? "" : header.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-|-$", "");
        if (option.isEmpty()) throw new FormRejected("Wpisz nazwę usługi.");
        if (offerRepository.existsByOffcanvasOption(option)) throw new FormRejected("Usługa o tej nazwie już jest. Wpisz inną.");
        return option;
    }

    /** Zmienia zdjęcie w kafelku. Stare zostaje, dopóki nowe się nie zapisze. */
    @Transactional
    public void replaceFrontImage(Long id, MultipartFile file, boolean desktop) {
        if (!chosen(file)) throw new FormRejected("Najpierw wybierz zdjęcie.");
        Offer offer = getOfferById(id);
        String path = photos.addPath(file);
        photos.release(desktop ? offer.getFrontImageDesktop() : offer.getFrontImageMobile());
        if (desktop) offer.setFrontImageDesktop(path);
        else offer.setFrontImageMobile(path);
        offerRepository.save(offer);
    }

    /** Dokłada zdjęcia do realizacji: wszystkie wybrane albo żadne. */
    @Transactional
    public void addImages(Long id, MultipartFile[] files) {
        Offer offer = getOfferById(id);
        offer.getImgRel().addAll(savedPaths(files));
        offerRepository.save(offer);
    }

    @Transactional
    public void removeImage(Long id, String path) {
        Offer offer = getOfferById(id);
        if (offer.getImgRel().remove(path)) photos.release(path);
        offerRepository.save(offer);
    }

    private static boolean chosen(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    private List<String> savedPaths(MultipartFile[] files) {
        List<String> paths = new ArrayList<>();
        if (files != null) for (MultipartFile file : files) if (chosen(file)) paths.add(photos.addPath(file));
        return paths;
    }

/**
 * Czyści wszystkie kolekcje w obiekcie Offer z pustych lub niepełnych wpisów.
 * Metoda modyfikuje istniejące kolekcje zamiast je podmieniać, co jest 
 * bezpieczniejsze dla mechanizmów mapowania Hibernate (PersistentBag).
 */
private void cleanOfferData(Offer offer) {
    
    // 1. Czyszczenie kroków czyszczenia (List<String>)
    if (offer.getOffcanvasHowWeClean() != null) {
        List<String> filteredSteps = offer.getOffcanvasHowWeClean().stream()
                .filter(s -> s != null && !s.trim().isEmpty())
                .toList();
        
        offer.getOffcanvasHowWeClean().clear();
        offer.getOffcanvasHowWeClean().addAll(filteredSteps);
    }

    // 2. Czyszczenie "Warto wiedzieć" (List<String>)
    if (offer.getOffcanvasGoodToKnow() != null) {
        List<String> filteredKnows = offer.getOffcanvasGoodToKnow().stream()
                .filter(s -> s != null && !s.trim().isEmpty())
                .toList();
        
        offer.getOffcanvasGoodToKnow().clear();
        offer.getOffcanvasGoodToKnow().addAll(filteredKnows);
    }

    // 3. Czyszczenie pytań i odpowiedzi (List<OfferQa>)
    if (offer.getOfferqa() != null) {
        List<OfferQa> cleanQa = offer.getOfferqa().stream()
                .filter(qa -> qa.getQuestion() != null && !qa.getQuestion().isBlank())
                .filter(qa -> qa.getAnswer() != null && !qa.getAnswer().isBlank())
                .toList();
        
        offer.getOfferqa().clear();
        offer.getOfferqa().addAll(cleanQa);
    }

    // 4. Czyszczenie cennika (List<PriceItem>)
    if (offer.getPrice() != null) {
        List<PriceItem> cleanPrice = offer.getPrice().stream()
                .filter(p -> p.getItemName() != null && !p.getItemName().isBlank())
                .filter(p -> p.getItemPrice() != null && !p.getItemPrice().isBlank())
                .toList();
        
        offer.getPrice().clear();
        offer.getPrice().addAll(cleanPrice);
    }
}

    // Idiotoodporne wstrzykiwanie url filmiku z youtube
    public String extractYoutubeId(String url){
        if(url ==null || url.isBlank()) return null;

        // Ten Regex obsługuje:
        // - https://www.youtube.com/watch?v=ID
        // - https://youtu.be/ID
        // - https://www.youtube.com/embed/ID
        // - linki z dodatkowymi parametrami np. ?si=... lub &t=...
        String pattern = "(?<=watch\\?v=|/videos/|/embed/|/youtu.be/|/v/|/e/|watch\\?v%3D|watch\\?feature=player_embedded&v=|%2Fvideos%2F|embed%2F|youtu.be%2F|v%2F)[^#&?\\n]*";

        Pattern compiledPattern = Pattern.compile(pattern);
        Matcher matcher = compiledPattern.matcher(url);
        if(matcher.find()){
            return matcher.group(); // Zwraca np. "UPX9RLw8b_Y"
        }
        // Jeśli wklejono coś, co nie jest linkiem (np. ktoś już wpisał samo ID), zwróć oryginał
        return url.trim();
    }

    @Transactional
    public void updateYoutubeVideo(Long id,String rawUrl){
        Offer offer = getOfferById(id);
        String videoId = extractYoutubeId(rawUrl);
        offer.setOffcanvasYoutubeUrl(videoId); // Zapisujemy tylko ID
        offerRepository.save(offer);
    }
}

