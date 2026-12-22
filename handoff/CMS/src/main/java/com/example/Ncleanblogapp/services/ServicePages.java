package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.models.Post;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Główne strony usług i dane strukturalne dla wyszukiwarek. Bez ocen i cen, bo te zmieniają się w panelu. */
public final class ServicePages {
    public record ServicePage(String key, String slug, String name, String offer) {
        public String path() { return "/wroclaw/" + slug; }
    }
    /** Usługa na stronie głównej: link do jej strony i ceny. */
    public record Card(ServicePage service, List<Price> prices) { }
    public record Price(String name, String amount) { }

    public static final ServicePage FURNITURE = new ServicePage("meble", "pranie-tapicerki-meblowej-wroclaw", "Pranie tapicerki meblowej", "pranie-tapicerki-meblowej");
    public static final ServicePage CARS = new ServicePage("auta", "pranie-tapicerki-samochodowej-wroclaw", "Pranie tapicerki samochodowej", "czyszczenie-samochodów");
    public static final ServicePage HEADLIGHTS = new ServicePage("reflektory", "Polerowanie-reflektorow-wroclaw", "Polerowanie reflektorów", "polerowanie-reflektorów");
    public static final ServicePage CARPETS = new ServicePage("dywany", "pranie-dywanow-i-wykladzin-wroclaw", "Pranie dywanów i wykładzin", "pranie-dywanów-i-wykładzin");
    public static final ServicePage MATTRESSES = new ServicePage("materac", "pranie-materacy-wroclaw", "Pranie materacy", "pranie-materacy");
    private static final List<ServicePage> ALL = List.of(FURNITURE, CARS, HEADLIGHTS, CARPETS, MATTRESSES);

    private static final String SITE = "https://nclean.pl";
    private static final String BUSINESS = SITE + "/#firma";
    public static final String DISTRICTS = "pranie-tapicerki-dzielnice-wroclawia";
    private static final ObjectMapper JSON = new ObjectMapper();

    private ServicePages() { }

    public static List<ServicePage> all() { return ALL; }

    /** Usługa, której dotyczy wpis, albo null. */
    public static ServicePage related(Post post) {
        String text = (post.getHtmlUrl() + " " + post.getTitle()).toLowerCase(Locale.ROOT);
        if (text.contains("reflektor") || text.contains("lamp")) return HEADLIGHTS;
        if (text.contains("samochod")) return CARS;
        if (text.contains("kanap") || text.contains("narożnik") || text.contains("tapicerk")) return FURNITURE;
        if (text.contains("materac")) return MATTRESSES;
        return null;
    }

    /** Tytuł wpisu jest jedynym H1. Nagłówki H1 z treści schodzą o poziom niżej, puste znikają. */
    public static String postBody(String body) {
        if (body == null) return "";
        var document = org.jsoup.Jsoup.parseBodyFragment(body);
        document.outputSettings().prettyPrint(false);
        for (var heading : document.select("h1")) {
            if (heading.text().isBlank() && heading.select("img,video,iframe").isEmpty()) heading.remove();
            else heading.tagName("h2");
        }
        return document.body().html();
    }

    /** Strona dzielnicy albo lista dzielnic, a nie strona usługi. */
    public static boolean isDistrict(String slug) {
        return slug.startsWith("pranie-tapicerki-") && ALL.stream().noneMatch(s -> s.slug().equals(slug));
    }

    /** Ceny z kafelków na górze strony usługi. Pusta lista, gdy strona ich nie ma. */
    public static List<Price> prices(String body) {
        if (body == null) return List.of();
        return org.jsoup.Jsoup.parseBodyFragment(body).select(".nclean-facts > *").stream()
            .filter(tile -> tile.selectFirst("span") != null && tile.selectFirst("strong") != null)
            .map(tile -> new Price(tile.selectFirst("span").text(), tile.selectFirst("strong").text()))
            .filter(price -> price.amount().contains("zł")).toList();
    }

    /** Miejsce zaraz za wstępem strony albo jej koniec. */
    public static int introEnd(String body) {
        int intro = body.indexOf("nclean-hero-inner");
        int end = intro < 0 ? -1 : body.indexOf("</section>", intro);
        return end < 0 ? body.length() : end + "</section>".length();
    }

    /** Miejsce za sekcją „Efekt przed i po” albo koniec strony. */
    public static int galleryAt(String body) {
        int effect = body.indexOf("Efekt przed i po");
        int end = effect < 0 ? -1 : body.indexOf("</section>", effect);
        return end < 0 ? body.length() : end + "</section>".length();
    }

    public static String business() {
        Map<String, Object> data = map("@type", "LocalBusiness", "@id", BUSINESS, "name", "NCLEAN",
            "description", "Mobilne pranie tapicerki meblowej i samochodowej, dywanów i wykładzin oraz polerowanie reflektorów z dojazdem do klienta.",
            "url", SITE + "/", "telephone", "+48696857244", "image", SITE + "/image/logoM.webp");
        data.put("address", map("@type", "PostalAddress", "streetAddress", "Melchiora Wańkowicza 62",
            "postalCode", "54-622", "addressLocality", "Wrocław", "addressCountry", "PL"));
        data.put("areaServed", map("@type", "City", "name", "Wrocław"));
        data.put("openingHoursSpecification", List.of(
            hours(List.of("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"), "20:00"),
            hours(List.of("Sunday"), "17:00")));
        data.put("hasMap", "https://www.google.com/maps?cid=7440394264077176111");
        data.put("sameAs", List.of("https://www.facebook.com/nicodetaiiing",
            "https://www.instagram.com/ncleanwroclaw/", "https://www.youtube.com/@nicodetailing5706"));
        return json(List.of(data));
    }

    public static String page(NcleanAdditionalPages page) {
        String url = SITE + "/wroclaw/" + page.getDocumentUrl();
        List<Object> graph = new ArrayList<>();
        List<Object> path = new ArrayList<>();
        path.add(crumb(1, "NCLEAN", SITE + "/"));
        ServicePage service = ALL.stream().filter(s -> s.slug().equals(page.getDocumentUrl())).findFirst().orElse(null);
        if (service != null) {
            graph.add(map("@type", "Service", "name", service.name() + " Wrocław", "serviceType", service.name(), "url", url,
                "provider", map("@type", "LocalBusiness", "@id", BUSINESS, "name", "NCLEAN", "url", SITE + "/", "telephone", "+48696857244"),
                "areaServed", map("@type", "City", "name", "Wrocław")));
        } else if (!DISTRICTS.equals(page.getDocumentUrl())) {
            path.add(crumb(2, "Dzielnice Wrocławia", SITE + "/wroclaw/" + DISTRICTS));
        }
        String name = service != null ? service.name() : page.getDocumentTitle().split(" [–|] ")[0].strip();
        path.add(crumb(path.size() + 1, name, url));
        graph.add(map("@type", "BreadcrumbList", "itemListElement", path));
        return json(graph);
    }

    public static String post(Post post) {
        String url = SITE + "/blog/" + org.springframework.web.util.UriUtils.encodePathSegment(post.getHtmlUrl(), java.nio.charset.StandardCharsets.UTF_8);
        Map<String, Object> article = map("@type", "BlogPosting", "headline", post.getTitle(), "url", url,
            "author", map("@type", "Organization", "name", "NCLEAN", "url", SITE + "/"));
        if (post.getCreatedAt() != null) article.put("datePublished", post.getCreatedAt().toLocalDate().toString());
        if (post.getUpdatedAt() != null) article.put("dateModified", post.getUpdatedAt().toLocalDate().toString());
        if (post.getImageFilePath() != null && !post.getImageFilePath().isBlank())
            article.put("image", SITE + "/images/" + org.springframework.web.util.UriUtils.encodePath(post.getImageFilePath(), java.nio.charset.StandardCharsets.UTF_8));
        return json(List.of(article, map("@type", "BreadcrumbList", "itemListElement", List.of(
            crumb(1, "NCLEAN", SITE + "/"), crumb(2, "Blog", SITE + "/blog"), crumb(3, String.valueOf(post.getTitle()), url)))));
    }

    private static Map<String, Object> hours(List<String> days, String closes) {
        return map("@type", "OpeningHoursSpecification", "dayOfWeek", days, "opens", "09:00", "closes", closes);
    }

    private static Map<String, Object> crumb(int position, String name, String url) {
        return map("@type", "ListItem", "position", position, "name", name, "item", url);
    }

    private static Map<String, Object> map(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i + 1]);
        return map;
    }

    private static String json(List<?> graph) {
        try {
            // Znak < zapisany kodem, żeby treść z panelu nie mogła zamknąć znacznika script.
            return JSON.writeValueAsString(map("@context", "https://schema.org", "@graph", graph)).replace("<", "\\u003c");
        } catch (JsonProcessingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
