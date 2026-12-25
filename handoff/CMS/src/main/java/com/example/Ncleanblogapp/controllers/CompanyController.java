package com.example.Ncleanblogapp.controllers;

import com.example.Ncleanblogapp.services.CompanyDetails;
import com.example.Ncleanblogapp.services.FormRejected;
import com.example.Ncleanblogapp.services.NcleanHomeMostChoosedService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Dane firmy na stronie: co jest wpisane i co z tego widać. */
@Controller
@RequestMapping("/manage/nclean/company")
@PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
@RequiredArgsConstructor
public class CompanyController {
    private final NcleanHomeMostChoosedService sections;

    @GetMapping
    public String edit(Model model) {
        model.addAttribute("form", sections.company());
        return "company_form";
    }

    @PostMapping
    public String save(@RequestParam(defaultValue = "") String name, @RequestParam(defaultValue = "") String street,
            @RequestParam(defaultValue = "") String city, @RequestParam(defaultValue = "") String nip,
            @RequestParam(defaultValue = "false") boolean showName, @RequestParam(defaultValue = "false") boolean showAddress,
            @RequestParam(defaultValue = "false") boolean showNip, Model model, RedirectAttributes redirect) {
        var form = new CompanyDetails(name, street, city, nip, showName, showAddress, showNip);
        try {
            sections.saveCompany(form);
        } catch (FormRejected wrong) {
            model.addAttribute("form", form).addAttribute("error", wrong.getMessage());
            return "company_form";
        }
        redirect.addFlashAttribute("success", "Zapisane. Zmiana jest już na stronie.");
        return "redirect:/manage/nclean/company";
    }
}
