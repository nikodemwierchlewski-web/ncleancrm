package com.example.Ncleanblogapp.services;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.models.Offer;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/** Usługa na stronie głównej i w podglądzie w panelu. page to jej własna strona albo null, wtedy całą treść pokazuje strona główna. */
public record HomeService(Offer offer, String name, String key, ServicePages.ServicePage page, List<ServicePages.Price> prices, SitePhotos.Art art) {
    public static HomeService of(Offer offer, Function<String, NcleanAdditionalPages> pages, Predicate<String> photos) {
        var service = ServicePages.byOffer(offer.getOffcanvasOption());
        var page = service == null ? null : pages.apply(service.slug());
        String header = offer.getOfferHeader() == null ? "" : offer.getOfferHeader().strip(), option = String.valueOf(offer.getOffcanvasOption());
        String name = page != null || header.isEmpty() ? service == null ? option : service.name()
            : header.substring(0, 1).toUpperCase() + header.substring(1).toLowerCase();
        String key = service != null ? service.key() : option.startsWith("sprz") ? "sprzatanie" : option.startsWith("ozon") ? "ozonowanie" : "inne";
        return new HomeService(offer, name, key, page == null ? null : service,
            page == null ? List.of() : ServicePages.prices(page.getPageBody()), SitePhotos.art(offer, photos));
    }

    /** Kafelki w kolejności z panelu. Mycia auta w panelu nie ma: jego kafelek powstaje ze strony i stoi za reflektorami. */
    public static List<HomeService> tiles(List<HomeService> services, NcleanAdditionalPages wash, Predicate<String> photos) {
        if (wash == null || services.isEmpty()) return services;
        var offer = new Offer();
        offer.setOffcanvasOption("Mycie");
        var tiles = new java.util.ArrayList<>(services);
        int lamps = services.stream().map(HomeService::key).toList().indexOf(ServicePages.HEADLIGHTS.key());
        tiles.add(lamps < 0 ? tiles.size() : lamps + 1, new HomeService(offer, ServicePages.WASH.name(), ServicePages.WASH.key(), ServicePages.WASH,
            ServicePages.prices(wash.getPageBody()), SitePhotos.wash(photos)));
        return tiles;
    }
}
