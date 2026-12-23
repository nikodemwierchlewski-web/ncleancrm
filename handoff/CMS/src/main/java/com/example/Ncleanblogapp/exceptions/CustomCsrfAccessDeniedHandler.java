package com.example.Ncleanblogapp.exceptions;

import java.io.IOException;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.InvalidCsrfTokenException;
import org.springframework.security.web.csrf.MissingCsrfTokenException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class CustomCsrfAccessDeniedHandler implements AccessDeniedHandler {
    public static final String CONTACT = "/send-email";

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,AccessDeniedException accessDeniedException) throws IOException {
        // Za duży formularz ze zdjęciami dociera bez żadnego pola, więc wygląda jak wygasła sesja.
        if (request.getAttribute("org.apache.catalina.parameter_parse_failed") != null) {
            response.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
        } else if ((request.getContextPath() + CONTACT).equals(request.getRequestURI())) {
            // Klient zobaczy numer telefonu, a nie logowanie do panelu.
            response.sendError(HttpServletResponse.SC_BAD_REQUEST);
        } else if (accessDeniedException instanceof InvalidCsrfTokenException || accessDeniedException instanceof MissingCsrfTokenException) {
            response.sendRedirect(request.getContextPath() + "/login?error=sessionExpired");
        } else {
            response.sendRedirect(request.getContextPath() + "/error");
        }
    }
}
