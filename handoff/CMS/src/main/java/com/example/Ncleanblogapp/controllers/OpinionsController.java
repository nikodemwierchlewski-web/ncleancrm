package com.example.Ncleanblogapp.controllers;

import com.example.Ncleanblogapp.models.Opinion;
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

/** Opinie z Google i Facebooka, które widać na stronie głównej i na stronach osiedli. */
@Controller
@RequestMapping("/manage/nclean/opinions")
@PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
@RequiredArgsConstructor
public class OpinionsController {
    private static final String HERE = "redirect:/manage/nclean/opinions";
    private final NcleanHomeMostChoosedService sections;

    @GetMapping
    public String list(Model model) {
        return screen(model, "", new Opinion("", "", "", "", ""));
    }

    /** @param id puste, gdy opinia jest nowa */
    @PostMapping
    public String save(@RequestParam(defaultValue = "") String id, @RequestParam(defaultValue = "") String author,
            @RequestParam(defaultValue = "") String date, @RequestParam(defaultValue = "") String description,
            @RequestParam(defaultValue = "") String link, Model model, RedirectAttributes redirect) {
        var typed = new Opinion(author, date, description, link, "");
        try {
            sections.saveOpinion(id, typed);
        } catch (FormRejected wrong) {
            model.addAttribute("error", wrong.getMessage());
            return screen(model, id, typed);
        }
        redirect.addFlashAttribute("success", "Zapisane. Opinia jest już na stronie.");
        return HERE;
    }

    @PostMapping("/delete")
    public String delete(@RequestParam String id, RedirectAttributes redirect) {
        try {
            sections.deleteOpinion(id);
            redirect.addFlashAttribute("success", "Opinia zniknęła ze strony.");
        } catch (FormRejected wrong) {
            redirect.addFlashAttribute("error", wrong.getMessage());
        }
        return HERE;
    }

    /** Po pomyłce wpisany tekst zostaje w tym samym formularzu. */
    private String screen(Model model, String id, Opinion typed) {
        model.addAttribute("opinions", sections.opinions()).addAttribute("typedId", id).addAttribute("typed", typed);
        return "opinions_form";
    }
}
