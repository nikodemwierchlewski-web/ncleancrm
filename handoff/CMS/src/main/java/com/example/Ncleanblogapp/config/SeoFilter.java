package com.example.Ncleanblogapp.config;

import java.io.IOException;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Jeden publiczny adres każdej strony. Działa przed logowaniem i tylko dla odczytu. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SeoFilter extends OncePerRequestFilter {
    private static final String SITE = "https://nclean.pl";
    private static final String FURNITURE = "/wroclaw/pranie-tapicerki-meblowej-wroclaw";
    private static final String CARS = "/wroclaw/pranie-tapicerki-samochodowej-wroclaw";
    private static final String HEADLIGHTS = "/wroclaw/Polerowanie-reflektorow-wroclaw";

    private static final Map<String, String> MOVED = Map.of(
        "/uslugi/pranie-tapicerki-meblowej", FURNITURE,
        "/uslugi/pranietapicerkimeblowej", FURNITURE,
        "/uslugi/czyszczenie-samochodu", CARS,
        "/uslugi/czyszczeniesamochodu", CARS,
        "/uslugi/polerowaniereflektorow", HEADLIGHTS,
        "/wroclaw/polerowanie-reflektorow-wroclaw", HEADLIGHTS);

    // Tymczasowo (302), dopóki dywany i wykładziny nie mają własnej strony.
    private static final Map<String, String> TEMPORARY = Map.of(
        "/uslugi/pranie-dywanow", "/",
        "/uslugi/praniedywanow", "/");

    private static final Pattern TRAILING_SLASH = Pattern.compile("^(/(?:blog|wroclaw|uslugi)(?:/.*?)?)/+$");
    private static final Pattern NOT_FOR_SEARCH = Pattern.compile("^/(?:login|account|profile|manage|panel-blog)(?:/.*)?$");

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
        boolean temporary = TEMPORARY.containsKey(path);
        path = temporary ? TEMPORARY.get(path) : MOVED.getOrDefault(path, path);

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
}
