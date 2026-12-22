package com.example.Ncleanblogapp.controllers;

import java.util.List;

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

    // Linki do strony dywanów pojawiają się dopiero, gdy strona istnieje w panelu.
    @ModelAttribute("carpetsPage")
    public boolean carpetsPage() {
        return ncleanAdditionalPagesService.exists(com.example.Ncleanblogapp.services.ServicePages.CARPETS.slug());
    }

    @ModelAttribute("footerLinks")
    public List<NcleanAdditionalPagesDto> getFooterLinks() {
        // Ta metoda wykona się tylko dla kontrolerów zwracających widoki (HTML)
        return ncleanAdditionalPagesService.getPagesForFooter();
    }
}
