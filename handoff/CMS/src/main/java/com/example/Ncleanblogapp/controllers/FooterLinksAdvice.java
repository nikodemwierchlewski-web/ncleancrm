package com.example.Ncleanblogapp.controllers;

import java.util.List;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;

@ControllerAdvice(annotations = Controller.class)
public class FooterLinksAdvice {
    @Autowired
    private NcleanAdditionalPagesService ncleanAdditionalPagesService;

    /** Strona z błędem nie pyta bazy, bo właśnie baza mogła zawieść. */
    private static boolean failed(HttpServletRequest request) {
        return request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer status && status >= 500;
    }

    // Linki do stron dywanów i materacy pojawiają się dopiero, gdy strona istnieje w panelu.
    @ModelAttribute("carpetsPage")
    public boolean carpetsPage(HttpServletRequest request) {
        return !failed(request) && ncleanAdditionalPagesService.exists(com.example.Ncleanblogapp.services.ServicePages.CARPETS.slug());
    }

    @ModelAttribute("mattressesPage")
    public boolean mattressesPage(HttpServletRequest request) {
        return !failed(request) && ncleanAdditionalPagesService.exists(com.example.Ncleanblogapp.services.ServicePages.MATTRESSES.slug());
    }

    @ModelAttribute("footerLinks")
    public List<NcleanAdditionalPagesDto> getFooterLinks(HttpServletRequest request) {
        if (failed(request)) return List.of();
        // Ta metoda wykona się tylko dla kontrolerów zwracających widoki (HTML)
        return ncleanAdditionalPagesService.getPagesForFooter();
    }
}
