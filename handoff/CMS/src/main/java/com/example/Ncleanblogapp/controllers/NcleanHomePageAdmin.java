package com.example.Ncleanblogapp.controllers;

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

/** Tekst zapasowy strony głównej. Jest tylko jeden, więc nie ma listy. */
@Controller
@RequestMapping("/manage/nclean/homepage/sections")
@PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
@RequiredArgsConstructor
public class NcleanHomePageAdmin {
    private static final String NAME = "mostChosed";

    private final NcleanHomeMostChoosedService sections;

    @GetMapping
    public String edit(Model model) {
        model.addAttribute("section", sections.findOneBySectionName(NAME));
        return "nclean-home-section-edit";
    }

    @PostMapping
    public String save(@RequestParam String sectionBody, RedirectAttributes redirect) {
        sections.updateNcleanHomeSection(NAME, sectionBody);
        redirect.addFlashAttribute("success", "Zapisane.");
        return "redirect:/manage/nclean/homepage/sections";
    }
}
