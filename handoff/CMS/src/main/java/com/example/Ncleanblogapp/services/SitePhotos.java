package com.example.Ncleanblogapp.services;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.web.util.UriUtils;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.example.Ncleanblogapp.models.Offer;
import com.example.Ncleanblogapp.services.ServicePages.ServicePage;

/**
 * Zdjęcia realizacji wybrane na publiczną stronę. W repo są tylko nazwy plików z katalogu uploads.
 * Każde sprawdzamy na dysku, więc usunięte w panelu po prostu znika ze strony.
 */
public final class SitePhotos {
    /** Dwa zdjęcia tej samej rzeczy z tego samego miejsca. label to podpis przycisku, name wchodzi do opisu zdjęcia. */
    public record Pair(ServicePage service, String label, String name, String before, String after) {
        public String beforeSizes() { return sizes(before); }
        public String afterSizes() { return sizes(after); }
    }
    /** Obrazek usługi: zdjęcie z opisem albo sama ikona. */
    public record Art(String photo, String alt, String icon) {
        public String photoSizes() { return sizes(photo); }
    }

    private static final List<Pair> PAIRS = List.of(
        new Pair(ServicePages.FURNITURE, "Narożnik", "Narożnik",
            "pranie-tapicerki-meblowej-wroclaw-srodmiescie_7_c2f7a6da.jpg", "pranie-tapicerki-meblowej-wroclaw-srodmiescie_8_6e892121.jpg"),
        new Pair(ServicePages.SOFAS, "Cały narożnik", "Narożnik",
            "pranie-tapicerki-meblowej-wroclaw-srodmiescie_7_c2f7a6da.jpg", "pranie-tapicerki-meblowej-wroclaw-srodmiescie_8_6e892121.jpg"),
        new Pair(ServicePages.SOFAS, "Plamy na siedzisku", "Siedzisko narożnika z plamami",
            "pranie-tapicerki-meblowej-wroclaw-srodmiescie_4_d495b42c.jpg", "pranie-tapicerki-meblowej-wroclaw-srodmiescie_11_7e4e6fd2.jpg"),
        new Pair(ServicePages.CARS, "Tapicerka auta", "Tylna kanapa w aucie",
            "efbbaa89-4967-4e05-8c8c-d55c464c843d_14.webp", "6dc012b1-5cf5-438d-9a99-5bb07139ee31_15.webp"),
        new Pair(ServicePages.HEADLIGHTS, "Reflektory", "Reflektor",
            "d88b9bb7-757a-4f1d-952e-330c41ad8380_57.webp", "7a24927b-bb63-452f-b28c-de6c3cf06d56_58.webp"),
        new Pair(ServicePages.HEADLIGHTS, "Drugi reflektor", "Zmatowiały reflektor",
            "polerowanie-reflektorow-wroclaw-srodmiescie_4_1fdfb04d.jpg", "polerowanie-reflektorow-wroclaw-srodmiescie_5_a6ec3b47.jpg"));

    /** Pierwsze kafelki miały wpisany w obrazek napis i ramkę. Zastępuje je zdjęcie albo ikona, a nowe zdjęcie z panelu ma pierwszeństwo. */
    private static final Map<String, Art> OLD_TILES = Map.of(
        "_PranieMebloweL.webp", new Art("pranie-tapicerki-meblowej-wroclaw-krzyki_7_0b82e806.jpg", "Narożnik w salonie, pranie tapicerki meblowej Wrocław Krzyki", "naroznik"),
        "_CzyszczenieSamL.webp", new Art("32b94f38-ff3a-40d1-8db4-412862aab03e_91.webp", "Jasne fotele w samochodzie, pranie tapicerki samochodowej Wrocław", "auta"),
        "_PranieDywL.webp", new Art("fbc8cdb8-bf53-4c05-a3ba-24431c8af5cc_pdiwRel2.jpg", "Pranie wykładziny ssawką: czysty pas obok zabrudzonego", "dywany"),
        "_PolerowanieRefL.webp", new Art("7a24927b-bb63-452f-b28c-de6c3cf06d56_58.webp", "Przejrzysty reflektor po polerowaniu", "reflektory"),
        "_SprzatanieMieszL.webp", new Art(null, null, "sprzatanie"),
        "_OzonowanieL.webp", new Art(null, null, "ozonowanie"));

    /** Kafelki usług, których nie ma w panelu. */
    private static final Map<ServicePage, Art> TILES = Map.of(
        ServicePages.WASH, new Art("mobilne-mycie-samochodu-wroclaw-mazda-cx-5.jpg", "Czerwona Mazda CX-5 po mobilnym myciu", "mycie"),
        ServicePages.PAINT, new Art("lakier-samochodu-wroclaw-czarne-audi-a7.jpg", "Czarne Audi A7 po polerowaniu lakieru, w masce odbijają się lampy", "lakier"));

    private static final Pattern PHOTO = Pattern.compile("/(?:uploads|images)/(?:mini/\\d+/)?([^\"'\\s/?#]+)");

    /** Zdjęcia mebli z panelu, na których są krzesła i fotelik. Strona kanap ich nie pokazuje. */
    private static final Pattern NOT_SOFA = Pattern.compile("meblowej-wroclaw-(?:psie-pole|krzyki_[45]_|fabryczna_(?:9c28e75b|2_))");

    private SitePhotos() { }

    /** Zdjęcie do podglądu linku na Facebooku i w komunikatorach: efekt pracy albo pierwsze zdjęcie z treści. null to logo. */
    public static String share(List<Pair> pairs, String html, Predicate<String> exists) {
        if (!pairs.isEmpty()) return mini(pairs.get(0).after());
        return PHOTO.matcher(html == null ? "" : html).results().map(found -> UriUtils.decode(found.group(1), UTF_8))
            .filter(exists).findFirst().map(SitePhotos::mini).orElse(null);
    }

    /** Wszystkie rozmiary zdjęcia do atrybutu srcset. Przeglądarka bierze najmniejszy, który wystarczy na jej ekran. */
    public static String sizes(String photo) {
        return photo == null ? null : srcset(UriUtils.encodePathSegment(photo, UTF_8));
    }

    /** name: nazwa pliku zapisana już tak jak w adresie. */
    static String srcset(String name) {
        return ThumbnailService.WIDTHS.stream().map(width -> "/uploads/mini/" + width + "/" + name + " " + width + "w").collect(Collectors.joining(", "));
    }

    private static String mini(String photo) {
        return "/uploads/mini/800/" + UriUtils.encodePathSegment(photo, UTF_8);
    }

    /** Pary na stronę główną: po jednej z każdej usługi. */
    public static List<Pair> home(Predicate<String> exists) {
        return List.of(ServicePages.FURNITURE, ServicePages.CARS, ServicePages.HEADLIGHTS).stream()
            .flatMap(service -> of(service, exists).stream().limit(1)).toList();
    }

    public static List<Pair> of(ServicePage service, Predicate<String> exists) {
        return PAIRS.stream().filter(pair -> pair.service() == service && exists.test(pair.before()) && exists.test(pair.after())).toList();
    }

    /** Galeria realizacji na stronie usługi, bez powtórzeń i bez zdjęć usuniętych z dysku. */
    public static List<String> gallery(ServicePage service, List<String> photos, Predicate<String> exists) {
        return photos.stream().distinct().filter(path -> exists.test(path.replace("/uploads/", "")))
            .filter(path -> service != ServicePages.SOFAS || !NOT_SOFA.matcher(path).find()).toList();
    }

    public static Art art(ServicePage service, Predicate<String> exists) {
        Art art = TILES.get(service);
        return exists.test(art.photo()) ? art : new Art(null, null, art.icon());
    }

    public static Art art(Offer offer, Predicate<String> exists) {
        String own = offer.getFrontImageDesktop() == null ? "" : offer.getFrontImageDesktop().replaceFirst("^/uploads/", "");
        for (var tile : OLD_TILES.entrySet()) {
            if (!own.endsWith(tile.getKey())) continue;
            Art art = tile.getValue();
            return art.photo() != null && exists.test(art.photo()) ? art : new Art(null, null, art.icon());
        }
        return own.isBlank() ? new Art(null, null, "firma") : new Art(own, offer.getFrontImageAlt(), null);
    }
}
