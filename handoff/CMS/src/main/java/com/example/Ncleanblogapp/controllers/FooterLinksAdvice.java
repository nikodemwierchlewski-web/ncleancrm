package com.example.Ncleanblogapp.controllers;

import java.util.List;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.example.Ncleanblogapp.dto.NcleanAdditionalPagesDto;
import com.example.Ncleanblogapp.services.CompanyDetails;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.NcleanHomeMostChoosedService;
import com.example.Ncleanblogapp.services.ServicePages;

@ControllerAdvice(annotations = Controller.class)
public class FooterLinksAdvice {
    @Autowired
    private NcleanAdditionalPagesService ncleanAdditionalPagesService;
    @Autowired
    private NcleanHomeMostChoosedService sections;
    @Value("${nclean.crm.calendar:false}")
    private boolean calendarEnabled;

    /** Dane firmy, linki w stopce oraz do stron kanap, dywanów, materacy, mycia aut, polerowania lakieru i okolic miasta, które istnieją dopiero po wgraniu ich treści. */
    @ModelAttribute
    public void links(HttpServletRequest request, Model model) {
        boolean sofas = false, carpets = false, mattresses = false, wash = false, paint = false, suburbs = false;
        List<NcleanAdditionalPagesDto> footer = List.of();
        CompanyDetails company = CompanyDetails.HIDDEN;
        Object error = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        // Strona z błędem 500 nie pyta bazy, bo właśnie baza mogła zawieść.
        if (!(error instanceof Integer status && status >= 500)) {
            try {
                sofas = ncleanAdditionalPagesService.exists(ServicePages.SOFAS.slug());
                carpets = ncleanAdditionalPagesService.exists(ServicePages.CARPETS.slug());
                mattresses = ncleanAdditionalPagesService.exists(ServicePages.MATTRESSES.slug());
                wash = ncleanAdditionalPagesService.exists(ServicePages.WASH.slug());
                paint = ncleanAdditionalPagesService.exists(ServicePages.PAINT.slug());
                suburbs = ncleanAdditionalPagesService.exists(ServicePages.SUBURBS);
                footer = ncleanAdditionalPagesService.getPagesForFooter();
                company = sections.company();
            } catch (RuntimeException databaseDown) {
                // „Nie ma takiej strony” ma własny wygląd i telefon także bez bazy.
                if (error == null) throw databaseDown;
            }
        }
        model.addAttribute("calendarEnabled", calendarEnabled).addAttribute("sofasPage", sofas).addAttribute("carpetsPage", carpets).addAttribute("mattressesPage", mattresses)
            .addAttribute("washPage", wash).addAttribute("paintPage", paint).addAttribute("suburbsPage", suburbs).addAttribute("footerLinks", footer).addAttribute("company", company);
    }
}
