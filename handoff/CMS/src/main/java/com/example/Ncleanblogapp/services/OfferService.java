package com.example.Ncleanblogapp.services;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.management.RuntimeErrorException;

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
    private FileService fileService;

    @Transactional
    public void createOfferWithImages(Offer offer, MultipartFile[] imageFiles) {
        // Zapisujemy pliki fizycznie i odbieramy listę ścieżek
        List<String> uploadedPaths = fileService.saveMultiple(imageFiles);

        // Dodajemy ściezki do pola imgRel
        if(offer.getImgRel() == null) {
            offer.setImgRel(new ArrayList<>());
        }
        offer.getImgRel().addAll(uploadedPaths);

        // Zapisujemy ofertę w bazie
        offerRepository.save(offer);
    }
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
    public void deleteOffer(Long id){
        Offer offerToDelete = offerRepository.findById(id).orElseThrow(() -> new RuntimeException("Nie znaleziono oferty!"));
        if(offerToDelete.getFrontImageMobile() != null && !offerToDelete.getFrontImageMobile().isEmpty()){
            String oldPath = offerToDelete.getFrontImageMobile();
            try {
                String filePathToDelete = oldPath.replace("/uploads/", "");
                fileService.deleteFiles(filePathToDelete);
            } catch (IOException e) {
                System.out.println("Nie udało sie usunąc pliku mobilnego OfferOffcanva: " + oldPath);
            }
        }
        if(offerToDelete.getFrontImageDesktop() != null && !offerToDelete.getFrontImageDesktop().isEmpty()){
            String oldPath = offerToDelete.getFrontImageDesktop();
            try {
                String filePathToDelete = oldPath.replace("/uploads/", "");
                fileService.deleteFiles(filePathToDelete);
            } catch (IOException e) {
                System.out.println("Nie udało sie usunąc pliku desktopowego OfferOffcanva: " + oldPath);
            }
        }
if (offerToDelete.getImgRel() != null && !offerToDelete.getImgRel().isEmpty()) {
    for (String path : offerToDelete.getImgRel()) {
        if (path == null || path.isEmpty()) continue; 

        try {
            String fileName = path.substring(path.lastIndexOf("/") + 1);
            fileService.deleteFiles(fileName);
        } catch (Exception e) {
            System.err.println("Błąd podczas usuwania pliku: " + path + " | " + e.getMessage());
        }
    }
}

        offerRepository.delete(offerToDelete);
    }

    // Tworzenie całościowej offcanvy
    @Transactional(rollbackOn = Exception.class)
    public void createFullOffcanva(Offer offer, MultipartFile fileMobile,MultipartFile fileDesktop,MultipartFile[] galleryFiles){
        // Kolekcja do przechowywania ścieżek nowo utworzonych plików. Przyda sie jeśli będziemy musieli je usunąć po błędzie z db
        List<String> uploadedFiles = new ArrayList<>();

        try {
            // 1. Zapis plików (na tym etapie pliki lądują na dysku)
            if (!fileMobile.isEmpty()){
                String path = fileService.saveSingle(fileMobile);
                offer.setFrontImageMobile(path);
                uploadedFiles.add(path);
            }
            if(!fileDesktop.isEmpty()){
                String path = fileService.saveSingle(fileDesktop);
                offer.setFrontImageDesktop(path);
                uploadedFiles.add(path);
            }
            if(galleryFiles != null && galleryFiles.length > 0 && !galleryFiles[0].isEmpty()) {
                List<String> paths = fileService.saveMultiple(galleryFiles);
                offer.setImgRel(paths);
                uploadedFiles.addAll(paths);
            }
            offer.setOfferHeader(offer.getOfferHeader());
            // 2. Zapisujemy offcanvasOption zmniejszone i treamowane
            String offcanvasOption = offer.getOfferHeader().toLowerCase().trim().replaceAll("\\s+", "-");
            offer.setOffcanvasOption(offcanvasOption);
            // 3. Zapisujemy offcanvasHeader -> takie jak wpisał
            offer.setOffcanvasHeader(offer.getOfferHeader());
            String videoUrl = extractYoutubeId(offer.getOffcanvasYoutubeUrl());
            offer.setOffcanvasYoutubeUrl(videoUrl);
            cleanOfferData(offer);
            offerRepository.save(offer);
        } catch (Exception e) {
            // Reczne wycofywanie zmian na dysku. Spring nie potrafi sam usuwac plikow przy rollbacku, musimy to zrobic sami
            for (String path : uploadedFiles){
                try{
                    fileService.deleteFiles(path.replace("/uploads/", ""));
                } catch (IOException ignored){}
            }
            // Rzucamy wyjątek dalej aby Spring wiedział że ma zrobić rollback w db
            throw new RuntimeException("Błąd podczas tworzenia offcanvas. Zmiany zostały wycofane.",e);
        }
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

