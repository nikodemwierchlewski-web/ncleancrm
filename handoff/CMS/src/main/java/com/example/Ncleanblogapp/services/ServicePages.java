package com.example.Ncleanblogapp.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.models.Post;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Główne strony usług i dane strukturalne dla wyszukiwarek. Bez ocen, a ceny tylko z cennika zapisanego w panelu. */
public final class ServicePages {
    public record ServicePage(String key, String slug, String name, String offer) {
        public String path() { return "/wroclaw/" + slug; }
        /** Nazwa na przycisk, np. „Meble” zamiast „Pranie tapicerki meblowej”. */
        public String shortName() { return SHORT.get(key); }
        /** Nagłówek w „Jak pracujemy” na stronie głównej. Inne słowa niż na kafelku, bo klienci szukają też tych. */
        public String cleaning() { return CLEANING.get(key); }
    }
    private static final Map<String, String> SHORT = Map.of("meble", "Meble", "auta", "Auta", "reflektory", "Reflektory", "dywany", "Dywany", "materac", "Materace", "kanapy", "Kanapy i narożniki", "mycie", "Mycie auta", "lakier", "Lakier");
    private static final Map<String, String> CLEANING = Map.of("meble", "Pranie kanap, narożników i foteli", "auta", "Czyszczenie samochodu w środku",
        "reflektory", "Regeneracja lamp samochodowych", "dywany", "Czyszczenie dywanów i wykładzin", "materac", "Czyszczenie materacy");
    public record Price(String name, String amount) { }

    public static final ServicePage FURNITURE = new ServicePage("meble", "pranie-tapicerki-meblowej-wroclaw", "Pranie tapicerki meblowej", "pranie-tapicerki-meblowej");
    public static final ServicePage CARS = new ServicePage("auta", "pranie-tapicerki-samochodowej-wroclaw", "Pranie tapicerki samochodowej", "czyszczenie-samochodów");
    public static final ServicePage HEADLIGHTS = new ServicePage("reflektory", "Polerowanie-reflektorow-wroclaw", "Polerowanie reflektorów", "polerowanie-reflektorów");
    public static final ServicePage CARPETS = new ServicePage("dywany", "pranie-dywanow-i-wykladzin-wroclaw", "Pranie dywanów i wykładzin", "pranie-dywanów-i-wykładzin");
    public static final ServicePage MATTRESSES = new ServicePage("materac", "pranie-materacy-wroclaw", "Pranie materacy", "pranie-materacy");
    /** Część mebli z własną stroną, bo o kanapę i narożnik klienci pytają najczęściej. Zdjęcia i ceny ma wspólne z meblami. */
    public static final ServicePage SOFAS = new ServicePage("kanapy", "pranie-kanapy-i-naroznika-wroclaw", "Pranie kanapy i narożnika", FURNITURE.offer());
    /** Mycie z zewnątrz bez węża. Nie ma go w usługach z panelu, więc strona główna pokazuje je osobno. */
    public static final ServicePage WASH = new ServicePage("mycie", "mobilne-mycie-samochodu-wroclaw", "Mobilne mycie samochodu", "mobilne-mycie-samochodu");
    /** Jedyna usługa, do której klient musi mieć garaż i prąd. Tak jak mycia nie ma jej w usługach z panelu. */
    public static final ServicePage PAINT = new ServicePage("lakier", "polerowanie-lakieru-wroclaw", "Polerowanie lakieru", "polerowanie-lakieru");
    /** Meble przed kanapami: kafelek usługi prowadzi do pierwszej pasującej strony. */
    private static final List<ServicePage> ALL = List.of(FURNITURE, SOFAS, CARS, WASH, HEADLIGHTS, PAINT, CARPETS, MATTRESSES);

    private static final String SITE = "https://nclean.pl";
    private static final String BUSINESS = SITE + "/#firma";
    public static final String DISTRICTS = "pranie-tapicerki-dzielnice-wroclawia";
    /** Miejscowości na południowy zachód od miasta, od Smolca po Ślężę. */
    public static final String SUBURBS = "pranie-tapicerki-okolice-wroclawia";
    private static final List<String> TOWNS = List.of("Bielany Wrocławskie", "Smolec", "Kąty Wrocławskie", "Kobierzyce", "Sobótka");
    private static final ObjectMapper JSON = new ObjectMapper();

    private ServicePages() { }

    public static List<ServicePage> all() { return ALL; }

    /** Usługa opisana pod tym adresem albo null, gdy to inna podstrona. */
    public static ServicePage bySlug(String slug) {
        return ALL.stream().filter(service -> service.slug().equals(slug)).findFirst().orElse(null);
    }

    /** Usługa z tego kafelka albo null, gdy nie ma ona własnej podstrony. */
    public static ServicePage byOffer(String option) {
        return ALL.stream().filter(service -> service.offer().equals(option)).findFirst().orElse(null);
    }

    /** Krótka nazwa podstrony: tytuł bez reklamowej końcówki i nazwy firmy. */
    public static String shortName(String title) {
        return title == null ? "" : title.split(" [|–-] ", 2)[0].strip();
    }

    /** Usługa, której dotyczy wpis, albo null. */
    public static ServicePage related(Post post) {
        String text = (post.getHtmlUrl() + " " + post.getTitle()).toLowerCase(Locale.ROOT);
        if (text.contains("reflektor") || text.contains("lamp")) return HEADLIGHTS;
        // Foteliki i krzesła są w cenniku mebli, także fotelik samochodowy.
        if (text.contains("fotelik") || text.contains("krzes")) return FURNITURE;
        if (text.contains("samochod")) return CARS;
        if (text.contains("kanap") || text.contains("narożnik")) return SOFAS;
        if (text.contains("tapicerk")) return FURNITURE;
        if (text.contains("materac")) return MATTRESSES;
        return null;
    }

    /** Nazwa dzielnicy z tytułu jej strony, np. „Krzyki”. Lista dzielnic, okolice miasta i strony usług dają null. */
    public static String area(NcleanAdditionalPages page) {
        if (!isDistrict(page.getDocumentUrl()) || DISTRICTS.equals(page.getDocumentUrl()) || SUBURBS.equals(page.getDocumentUrl())) return null;
        String name = shortName(page.getDocumentTitle()).replaceFirst("(?i)^(?:mobilne )?(?:pranie|czyszczenie) tapicerki ", "").replaceFirst("(?i)^wrocław ", "").strip();
        return name.isEmpty() ? null : name;
    }

    /** Strona dzielnicy, lista dzielnic albo okolice miasta, a nie strona usługi. */
    public static boolean isDistrict(String slug) {
        return slug.startsWith("pranie-tapicerki-") && bySlug(slug) == null;
    }

    /** Ceny z kafelków na górze strony usługi. Pusta lista, gdy strona ich nie ma. */
    public static List<Price> prices(String body) {
        if (body == null) return List.of();
        return org.jsoup.Jsoup.parseBodyFragment(body).select(".nclean-facts > *").stream()
            .filter(tile -> tile.selectFirst("span") != null && tile.selectFirst("strong") != null)
            .map(tile -> new Price(tile.selectFirst("span").text(), tile.selectFirst("strong").text()))
            .filter(price -> price.amount().contains("zł")).toList();
    }

    /** Ceny z kafelków w jednym zdaniu, np. „kanapa od 120 zł, fotel od 70 zł”. */
    public static String priceSentence(List<Price> prices) {
        return prices.stream().map(p -> p.name().toLowerCase(Locale.ROOT) + " " + p.amount()).collect(java.util.stream.Collectors.joining(", "));
    }

    /** Pozycja cennika. Kwota from wchodzi do sumy. Bez kwoty pozycja jest do wyceny albo już w cenie. */
    public record PriceItem(String name, String note, String amount, java.math.BigDecimal from, String unit) {
        /** Dopłata liczona od ceny prania z tego samego cennika, np. 30 dla „+30% ceny prania”. */
        public Integer percent() {
            var found = PERCENT.matcher(amount);
            return found.lookingAt() ? Integer.valueOf(found.group(1)) : null;
        }
        public boolean canPick() { return from != null || !amount.toLowerCase(Locale.ROOT).contains("w cenie"); }
    }
    public record PriceSection(ServicePage service, List<PriceItem> items) { }

    /** Kolejność na stronie /cennik. Materace są w cenniku mebli. */
    public static final List<ServicePage> PRICE_LIST = List.of(FURNITURE, CARS, CARPETS, HEADLIGHTS, WASH, PAINT);
    private static final String NUMBER = "\\d[\\d ]*(?:,\\d{1,2})?";
    private static final java.util.regex.Pattern AMOUNT = java.util.regex.Pattern.compile("(" + NUMBER + ")(?: ?[–-] ?" + NUMBER + ")? ?zł");

    private static final java.util.regex.Pattern PERCENT = java.util.regex.Pattern.compile("\\+ ?(\\d{1,3}) ?% ceny prania");

    /** Cały cennik ze strony usługi, z kart w .nclean-price-grid. Zmiana ceny w panelu zmienia też /cennik. */
    public static List<PriceItem> priceList(String body) {
        if (body == null) return List.of();
        return org.jsoup.Jsoup.parseBodyFragment(body).select(".nclean-price-grid > *").stream()
            .map(ServicePages::priceItem).filter(java.util.Objects::nonNull).toList();
    }

    /**
     * Ceny powtórzone na innych stronach bierzemy z cennika mebli, żeby zmiana w panelu wystarczyła w jednym miejscu.
     * Miejsce na cenę ma w treści data-cena z nazwą pozycji. Gdy pozycji nie ma, zostaje cena wpisana w treść.
     */
    public static String withPrices(String body, List<PriceItem> items) {
        if (body == null || !body.contains("data-cena") || items.isEmpty()) return body;
        var document = org.jsoup.Jsoup.parseBodyFragment(body);
        document.outputSettings().prettyPrint(false);
        for (var place : document.select("[data-cena]")) {
            for (var item : items) {
                if (!item.name().equalsIgnoreCase(place.attr("data-cena"))) continue;
                boolean small = place.text().startsWith("od ");
                place.text(small && item.amount().startsWith("Od ") ? "od " + item.amount().substring(3) : item.amount());
            }
            place.removeAttr("data-cena");
        }
        return document.body().html();
    }

    /** Jedna karta cennika albo null, gdy nie ma w niej nazwy i kwoty. */
    static PriceItem priceItem(org.jsoup.nodes.Element card) {
        var name = card.selectFirst("h3");
        var note = card.selectFirst("p");
        var badge = card.selectFirst(".nclean-price-badge");
        if (badge == null) badge = card.lastElementChild();
        if (name == null || badge == null || badge == name || badge == note || badge.text().isBlank()) return null;
        String amount = badge.text().replace('\u00a0', ' ').strip();
        var found = AMOUNT.matcher(amount);
        var from = found.find() ? new java.math.BigDecimal(found.group(1).replace(" ", "").replace(',', '.')) : null;
        return new PriceItem(name.text(), note == null ? "" : note.text(), amount, from,
            amount.contains("m²") || amount.contains("mkw") ? "m²" : "szt.");
    }

    /** Ścieżka strony, która leży zaraz pod główną: cennik i blog. */
    public static String trail(String name, String path) {
        return json(List.of(map("@type", "BreadcrumbList", "itemListElement",
            List.of(crumb(1, "NCLEAN", SITE + "/"), crumb(2, name, SITE + path)))));
    }

    /** Adres, nazwa firmy i NIP tylko wtedy, gdy właściciel je włączył w panelu. */
    public static String business(CompanyDetails company) {
        Map<String, Object> data = map("@type", "LocalBusiness", "@id", BUSINESS, "name", "NCLEAN",
            "description", "Mobilne pranie tapicerki meblowej i samochodowej, dywanów i wykładzin, mycie aut bez wody z węża oraz polerowanie reflektorów i lakieru. Przyjeżdżamy do klienta z własnym prądem i wodą.",
            "url", SITE + "/", "telephone", "+48696857244", "image", SITE + "/image/logoM.webp");
        Map<String, Object> address = map("@type", "PostalAddress", "addressLocality", "Wrocław", "addressCountry", "PL");
        if (company.showAddress()) {
            address.put("streetAddress", company.street());
            address.put("postalCode", company.city().substring(0, 6));
            address.put("addressLocality", company.city().substring(7));
        }
        data.put("address", address);
        if (company.showName()) data.put("legalName", company.name());
        if (company.showNip()) data.put("taxID", company.nip());
        data.put("areaServed", area());
        data.put("paymentAccepted", "BLIK");
        data.put("currenciesAccepted", "PLN");
        data.put("openingHoursSpecification", List.of(
            hours(List.of("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"), "20:00"),
            hours(List.of("Sunday"), "17:00")));
        data.put("hasMap", "https://www.google.com/maps?cid=7440394264077176111");
        data.put("sameAs", List.of("https://www.facebook.com/nicodetaiiing",
            "https://www.instagram.com/ncleanwroclaw/", "https://www.youtube.com/@nicodetailing5706"));
        // Z tego Google bierze nazwę strony nad wynikiem.
        return json(List.of(data, map("@type", "WebSite", "name", "NCLEAN", "alternateName", "NCLEAN Wrocław", "url", SITE + "/", "inLanguage", "pl")));
    }

    public static String page(NcleanAdditionalPages page) {
        String url = SITE + "/wroclaw/" + page.getDocumentUrl();
        List<Object> graph = new ArrayList<>();
        List<Object> path = new ArrayList<>();
        path.add(crumb(1, "NCLEAN", SITE + "/"));
        ServicePage service = ALL.stream().filter(s -> s.slug().equals(page.getDocumentUrl())).findFirst().orElse(null);
        if (service != null) {
            Map<String, Object> data = map("@type", "Service", "name", service.name() + " Wrocław", "serviceType", service.name(), "url", url,
                "provider", map("@type", "LocalBusiness", "@id", BUSINESS, "name", "NCLEAN", "url", SITE + "/", "telephone", "+48696857244"),
                "areaServed", area());
            // Te same kwoty „od”, które klient widzi w cenniku na tej stronie.
            var offers = priceList(page.getPageBody()).stream().filter(item -> item.from() != null).map(item -> map("@type", "Offer", "name", item.name(),
                "priceSpecification", map("@type", "UnitPriceSpecification", "minPrice", item.from(), "priceCurrency", "PLN", "unitText", item.unit()))).toList();
            if (!offers.isEmpty()) data.put("hasOfferCatalog", map("@type", "OfferCatalog", "name", "Cennik: " + service.name(), "itemListElement", offers));
            graph.add(data);
        } else if (!DISTRICTS.equals(page.getDocumentUrl()) && !SUBURBS.equals(page.getDocumentUrl())) {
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

    private static List<Object> area() {
        List<Object> places = new ArrayList<>(List.of(map("@type", "City", "name", "Wrocław")));
        for (String town : TOWNS) places.add(map("@type", "Place", "name", town));
        return places;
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
        } catch (JacksonException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
