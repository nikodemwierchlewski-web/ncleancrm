package com.example.Ncleanblogapp.services;

import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.models.Offer;
import com.example.Ncleanblogapp.models.OfferQa;
import com.example.Ncleanblogapp.models.PriceItem;
import com.example.Ncleanblogapp.repositories.OfferRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Usługi: kafelek na stronie głównej, zdjęcia, film i opis z krokami i pytaniami, a bez własnej podstrony także cennik. */
@Service
@RequiredArgsConstructor
public class OfferService {
    // Zwykły link, skrócony, z odtwarzacza, krótki film albo samo oznaczenie filmu.
    private static final Pattern VIDEO = Pattern.compile("(?:^|[?&]v=|youtu\\.be/|/embed/|/shorts/|/live/|/v/)([\\w-]{11})(?:$|[?&#/])");

    private final OfferRepository offers;
    private final PanelPhotos photos;

    public List<Offer> getAllOffers() {
        return offers.findAllByOrderByIdAsc();
    }

    public Offer getOfferById(Long id) {
        return offers.findById(id).orElseThrow(NotFoundException::new);
    }

    @Transactional
    public Offer create(Offer form, MultipartFile tile, MultipartFile[] gallery) {
        Offer offer = new Offer();
        copy(form, offer);
        copyWindow(form, offer);
        copyPrices(form, offer);
        offer.setOffcanvasOption(freeOption(offer.getOfferHeader()));
        if (!chosen(tile)) throw new FormRejected("Dodaj zdjęcie na kafelek.");
        return savePhotos(offer, tile, gallery);
    }

    /**
     * Zapisuje cały formularz naraz. Identyfikator zostaje, bo po nim strona usługi znajduje swój kafelek, zdjęcia i film.
     * Opis i cennik zmieniają się tylko wtedy, gdy były w formularzu.
     */
    @Transactional
    public Offer update(Long id, Offer form, boolean window, boolean prices, MultipartFile tile, MultipartFile[] gallery, List<String> removed) {
        Offer offer = getOfferById(id);
        copy(form, offer);
        if (window) copyWindow(form, offer);
        if (prices) copyPrices(form, offer);
        if (text(offer.getOffcanvasOption()) == null) offer.setOffcanvasOption(freeOption(offer.getOfferHeader()));
        if (removed != null) for (String path : removed) if (offer.getImgRel().remove(path)) photos.release(path);
        return savePhotos(offer, tile, gallery);
    }

    /** Usługa z formularza ze zdjęciami, które są już zapisane. Niczego nie zmienia w bazie. */
    public Offer preview(Long id, Offer form) {
        Offer offer = new Offer();
        copy(form, offer);
        copyWindow(form, offer);
        copyPrices(form, offer);
        offer.setOffcanvasOption("podglad");
        if (id == null) return offer;
        Offer saved = getOfferById(id);
        if (text(saved.getOffcanvasOption()) != null) offer.setOffcanvasOption(saved.getOffcanvasOption());
        offer.setFrontImageMobile(saved.getFrontImageMobile());
        offer.setFrontImageDesktop(saved.getFrontImageDesktop());
        offer.setImgRel(new ArrayList<>(saved.getImgRel()));
        return offer;
    }

    @Transactional
    public void deleteOffer(Long id) {
        Offer offer = getOfferById(id);
        photos.release(offer.getFrontImageMobile());
        photos.release(offer.getFrontImageDesktop());
        offer.getImgRel().forEach(photos::release);
        offers.delete(offer);
    }

    private Offer savePhotos(Offer offer, MultipartFile tile, MultipartFile[] gallery) {
        if (chosen(tile)) {
            photos.release(offer.getFrontImageMobile());
            photos.release(offer.getFrontImageDesktop());
            String path = photos.addPath(tile);
            offer.setFrontImageMobile(path);
            offer.setFrontImageDesktop(path);
        }
        if (gallery != null) for (MultipartFile file : gallery) if (chosen(file)) offer.getImgRel().add(photos.addPath(file));
        return offers.save(offer);
    }

    private static void copy(Offer form, Offer offer) {
        String name = text(form.getOfferHeader());
        if (name == null) throw new FormRejected("Wpisz nazwę usługi.");
        offer.setOfferHeader(name);
        offer.setOffcanvasHeader(name);
        offer.setFrontImageAlt(text(form.getFrontImageAlt()));
        offer.setOffcanvasYoutubeUrl(video(form.getOffcanvasYoutubeUrl()));
    }

    private static void copyWindow(Offer form, Offer offer) {
        offer.setOfferDescription(text(form.getOfferDescription()));
        offer.setOffcanvasHowWeClean(kept(form.getOffcanvasHowWeClean(), step -> text(step) != null));
        offer.setOffcanvasGoodToKnow(kept(form.getOffcanvasGoodToKnow(), fact -> text(fact) != null));
        offer.setOfferqa(kept(form.getOfferqa(), (OfferQa row) -> both(row.getQuestion(), row.getAnswer(), "Każde pytanie musi mieć odpowiedź.")));
    }

    private static void copyPrices(Offer form, Offer offer) {
        offer.setPrice(kept(form.getPrice(), (PriceItem row) -> both(row.getItemName(), row.getItemPrice(), "Każda pozycja cennika musi mieć nazwę i cenę.")));
    }

    /** Pusty wiersz znika. Wypełniony do połowy zatrzymuje zapis, żeby nic nie zginęło po cichu. */
    private static boolean both(String first, String second, String missing) {
        boolean start = text(first) != null, end = text(second) != null;
        if (start != end) throw new FormRejected(missing);
        return start;
    }

    private static <T> List<T> kept(List<T> rows, Predicate<T> filled) {
        return rows == null ? new ArrayList<>() : rows.stream().filter(filled).collect(Collectors.toCollection(ArrayList::new));
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip().replace("\r\n", "\n");
    }

    /** Oznaczenie filmu z linku. Puste pole to usługa bez filmu. */
    private static String video(String link) {
        if (text(link) == null) return null;
        var found = VIDEO.matcher(text(link));
        if (!found.find()) throw new FormRejected("To nie jest link do filmu z YouTube. W YouTube wybierz „Udostępnij”, potem „Kopiuj”.");
        return found.group(1);
    }

    /** Identyfikator kafelka z nazwy: małe litery, cyfry i myślniki. Dwa takie same otwierałyby jedno okno. */
    private String freeOption(String name) {
        String option = name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-|-$", "");
        if (option.isEmpty()) throw new FormRejected("Wpisz nazwę usługi.");
        if (offers.existsByOffcanvasOption(option)) throw new FormRejected("Usługa o tej nazwie już jest. Wpisz inną.");
        return option;
    }

    private static boolean chosen(MultipartFile file) {
        return file != null && !file.isEmpty();
    }
}
