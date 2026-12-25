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

    /** Kafelki w kolejności z panelu. Mycia auta i polerowania lakieru w panelu nie ma: ich kafelki powstają ze stron i stoją za reflektorami. */
    public static List<HomeService> tiles(List<HomeService> services, Function<String, NcleanAdditionalPages> pages, Predicate<String> photos) {
        if (services.isEmpty()) return services;
        var tiles = new java.util.ArrayList<>(services);
        int lamps = services.stream().map(HomeService::key).toList().indexOf(ServicePages.HEADLIGHTS.key());
        int next = lamps < 0 ? tiles.size() : lamps + 1;
        for (var service : List.of(ServicePages.WASH, ServicePages.PAINT)) {
            var page = pages.apply(service.slug());
            if (page == null) continue;
            var offer = new Offer();
            offer.setOffcanvasOption(service.offer());
            tiles.add(next++, new HomeService(offer, service.name(), service.key(), service, ServicePages.prices(page.getPageBody()), SitePhotos.art(service, photos)));
        }
        return tiles;
    }
}
