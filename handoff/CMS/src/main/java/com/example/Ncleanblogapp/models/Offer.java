package com.example.Ncleanblogapp.models;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Offer {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Przód
    private String frontImageMobile;
    private String frontImageDesktop;
    private String frontImageAlt;
    private String frontTextButton;
    // Nagłówek dla nazwy usługi z na froncie
    private String offerHeader;
    // Potrzebujemy podać to do id aby offcanva sie otwierała
    private String offcanvasOption;

    //OTWARCIE OFFCANVY
    private String offcanvasHeader; // Header na górze
    // Link dla youtube
    private String offcanvasYoutubeUrl;
    // Description po prawej stronie
    @Column(columnDefinition = "TEXT")
    private String offerDescription;
    // Lista jak przebiega czyszczenie
    @ElementCollection
    private List<String> offcanvasHowWeClean = new ArrayList<>();
    // Lista warto wiedzieć
    @ElementCollection
    private List<String> offcanvasGoodToKnow = new ArrayList<>();
    // Lista pytań i odpowiedzi ???
    @ElementCollection
    @CollectionTable(name = "offer_qa", joinColumns = @JoinColumn(name = "offer_id"))
    private List<OfferQa> offerqa = new ArrayList<>();
    // Zdjęcia do galerii
    @ElementCollection
    private List<String> imgRel = new ArrayList<>();
    // Cennik na zasadzie obiektów kluczy
    @ElementCollection
    @CollectionTable(name = "offer_prices", joinColumns = @JoinColumn(name = "offer_id"))
    private List<PriceItem> price = new ArrayList<>();
}
