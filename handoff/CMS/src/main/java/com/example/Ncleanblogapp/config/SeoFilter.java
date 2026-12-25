package com.example.Ncleanblogapp.config;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.ServicePages;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Jeden publiczny adres każdej strony. Działa przed logowaniem i tylko dla odczytu. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SeoFilter extends OncePerRequestFilter {
    private static final String SITE = "https://nclean.pl";
    private static final String FURNITURE = ServicePages.FURNITURE.path();
    private static final String CARS = ServicePages.CARS.path();
    private static final String HEADLIGHTS = ServicePages.HEADLIGHTS.path();

    private static final Map<String, String> MOVED = Map.of(
        "/uslugi/pranie-tapicerki-meblowej", FURNITURE,
        "/uslugi/pranietapicerkimeblowej", FURNITURE,
        "/uslugi/czyszczenie-samochodu", CARS,
        "/uslugi/czyszczeniesamochodu", CARS,
        "/uslugi/polerowaniereflektorow", HEADLIGHTS,
        "/wroclaw/polerowanie-reflektorow-wroclaw", HEADLIGHTS);

    private static final Set<String> OLD_CARPETS = Set.of("/uslugi/pranie-dywanow", "/uslugi/praniedywanow");

    /** Nowe strony, które znikają po cofnięciu treści, i miejsce, w którym ich temat był wcześniej. */
    private static final Map<String, String> NEWER = Map.of(
        ServicePages.SOFAS.slug(), FURNITURE,
        ServicePages.MATTRESSES.slug(), FURNITURE,
        ServicePages.WASH.slug(), CARS,
        ServicePages.PAINT.slug(), HEADLIGHTS,
        ServicePages.SUBURBS, "/wroclaw/" + ServicePages.DISTRICTS);

    private static final Pattern TRAILING_SLASH = Pattern.compile("^(/(?:blog|wroclaw|uslugi|cennik)(?:/.*[^/])?)/+$");
    private static final Pattern NOT_FOR_SEARCH = Pattern.compile("^/(?:login|account|profile|manage|panel-blog)(?:/.*)?$");

    private final NcleanAdditionalPagesService pages;

    public SeoFilter(NcleanAdditionalPagesService pages) {
        this.pages = pages;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String method = request.getMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            chain.doFilter(request, response);
            return;
        }

        String requested = request.getRequestURI();
        String path = requested.replaceFirst("(?i);jsessionid=[^/;]*", "").replaceFirst("^/+", "/");
        path = TRAILING_SLASH.matcher(path).replaceFirst("$1");
        boolean temporary = false;
        if (OLD_CARPETS.contains(path)) {
            // Do czasu utworzenia strony dywanów w panelu przekierowanie jest tymczasowe (302).
            temporary = !pages.exists(ServicePages.CARPETS.slug());
            path = temporary ? "/" : ServicePages.CARPETS.path();
        } else if (withdrawn(path)) {
            temporary = true;
            path = NEWER.get(path.substring(9));
        } else {
            path = MOVED.getOrDefault(path, path);
        }

        boolean www = "www.nclean.pl".equalsIgnoreCase(request.getServerName());
        if (www || !path.equals(requested)) {
            String query = request.getQueryString();
            response.setStatus(temporary ? HttpServletResponse.SC_FOUND : HttpServletResponse.SC_MOVED_PERMANENTLY);
            response.setHeader("Location", (www ? SITE : "") + path + (query == null ? "" : "?" + query));
            return;
        }

        if (NOT_FOR_SEARCH.matcher(path).matches()) response.setHeader("X-Robots-Tag", "noindex");
        chain.doFilter(request, response);
    }

    /** Po cofnięciu treści jedna z tych stron znika. Kto ma jej adres z Google, trafia na dawną stronę, a nie na 404. */
    private boolean withdrawn(String path) {
        return path.startsWith("/wroclaw/") && NEWER.containsKey(path.substring(9)) && !pages.exists(path.substring(9));
    }
}
