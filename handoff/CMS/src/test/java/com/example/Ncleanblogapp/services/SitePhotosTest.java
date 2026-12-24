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
}
