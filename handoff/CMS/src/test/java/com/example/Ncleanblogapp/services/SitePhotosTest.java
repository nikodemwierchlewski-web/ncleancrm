package com.example.Ncleanblogapp.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Zdjęcie w podglądzie linku: efekt pracy, potem pierwsze istniejące zdjęcie z treści, a bez zdjęcia logo. */
class SitePhotosTest {
    @Test void sharedLinkShowsTheResultOfTheWork() {
        var pairs = SitePhotos.home(name -> true);
        assertEquals(3, pairs.size());
        assertEquals("/uploads/mini/800/" + pairs.get(0).after(), SitePhotos.share(pairs, "<img src=\"/uploads/inne.jpg\">", name -> true));
    }

    @Test void pageWithoutThePairShowsItsFirstExistingPhoto() {
        String html = "/uploads/brak.jpg <a href=\"/wroclaw/x\">x</a><img src=\"https://nclean.pl/images/pod%C5%82oga%201.jpg\"><img src='/uploads/mini/320/b.jpg'>";
        assertEquals("/uploads/mini/800/pod%C5%82oga%201.jpg", SitePhotos.share(List.of(), html, name -> !name.startsWith("brak")));
        assertEquals("/uploads/mini/800/b.jpg", SitePhotos.share(List.of(), html, "b.jpg"::equals));
        assertNull(SitePhotos.share(List.of(), html, name -> false));
        assertNull(SitePhotos.share(List.of(), null, name -> true));
    }

    @Test void phoneGetsTheSmallestPhotoThatIsEnough() {
        assertEquals("/uploads/mini/320/a%20b.jpg 320w, /uploads/mini/560/a%20b.jpg 560w, /uploads/mini/800/a%20b.jpg 800w", SitePhotos.sizes("a b.jpg"));
        assertNull(SitePhotos.sizes(null));
    }

    @Test void sofaPageShowsOnlySofasFromTheFurniturePhotos() {
        var photos = List.of("/uploads/kanapa.jpg", "/uploads/kanapa.jpg", "/uploads/usunieta.jpg", "/uploads/pranie-tapicerki-meblowej-wroclaw-psie-pole_1.jpg",
            "/uploads/pranie-tapicerki-meblowej-wroclaw-krzyki_4_x.jpg", "/uploads/pranie-tapicerki-meblowej-wroclaw-krzyki_7_x.jpg");
        assertEquals(List.of("/uploads/kanapa.jpg", "/uploads/pranie-tapicerki-meblowej-wroclaw-krzyki_7_x.jpg"),
            SitePhotos.gallery(ServicePages.SOFAS, photos, name -> !name.startsWith("usunieta")));
        assertEquals(4, SitePhotos.gallery(ServicePages.FURNITURE, photos, name -> !name.startsWith("usunieta")).size());
    }

    @Test void postsLeadToTheServiceWithTheirPrice() {
        var topics = java.util.Map.of("jak-wyczyscic-fotelik-samochodowy", ServicePages.FURNITURE, "jak-wyczyscic-krzesla-tapicerowane", ServicePages.FURNITURE,
            "jak-wyczyscic-kierownice-w-samochodzie", ServicePages.CARS, "pasta-do-zebow-na-reflektory", ServicePages.HEADLIGHTS, "domowe-sposoby-na-plamy-na-kanapie", ServicePages.SOFAS);
        topics.forEach((url, service) -> {
            var post = new com.example.Ncleanblogapp.models.Post();
            post.setHtmlUrl(url);
            post.setTitle("");
            assertEquals(service, ServicePages.related(post), url);
        });
    }
}
