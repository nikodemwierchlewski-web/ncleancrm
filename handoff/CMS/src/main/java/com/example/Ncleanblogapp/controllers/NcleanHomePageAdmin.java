package com.example.Ncleanblogapp.controllers;

import java.security.Principal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.Ncleanblogapp.models.NcleanAdditionalPages;
import com.example.Ncleanblogapp.models.NcleanHomeMostChoosed;
import com.example.Ncleanblogapp.services.NcleanHomeMostChoosedService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;



@Controller
public class NcleanHomePageAdmin {

    @Autowired
    private NcleanHomeMostChoosedService ncleanHomeMostChoosedService;
    
    // Wyświetl wszystkie admin
    @GetMapping("/manage/nclean/homepage/sections")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String showNcleanSections(@RequestParam("page") Optional<Integer> page,@RequestParam("size") Optional<Integer> size, Model model,HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        int currentPage = page.orElse(1);
        int pageSize = size.orElse(5);
        // Zabezpieczenia
        Page<NcleanHomeMostChoosed> additionalSections = ncleanHomeMostChoosedService.getPaginatedList(PageRequest.of(currentPage -1,pageSize));
        model.addAttribute("ncleanSections", additionalSections);
        model.addAttribute("loggedUser", loggedUser);

        int totalPages = additionalSections.getTotalPages();
        if(totalPages > 0) {
            List<Integer> pageNumbers = IntStream.rangeClosed(1,totalPages).boxed().collect(Collectors.toList());
            model.addAttribute("pageNumbers", pageNumbers);
        }
        return "nclean-home-sections-admin";
    }

    // Wyswietl formularz utworzenia nowej sekcji
    // @GetMapping("/manage/nclean/homepage/section/new")
    // @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    // public String showNcleanNewFormSection(@RequestParam String param) {
    //     return "nclean-home-section-new";
    // }

    // Utworz sekcje
    // @PostMapping("/manage/nclean/homepage/section/create")
    // @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    // public String createNcleanNewSection(@RequestBody String entity) {
        
    //     return entity;
    // }
    
    // Wyswietl formularz edycji konkretnej sekcji
    @GetMapping("/manage/nclean/homepage/section/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String showNcleanEditFormSection(@PathVariable Long id,Model model, HttpServletRequest request) {
    Principal loggedUser = request.getUserPrincipal();
       model.addAttribute("ncleanSection", ncleanHomeMostChoosedService.findOneById(id));
       model.addAttribute("loggedUser", loggedUser);
        return "nclean-home-section-edit";
    }

    // Edytuj sekcje
    @PostMapping("/manage/nclean/homepage/section/edit/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    public String updateNcleanHomeSection(@PathVariable Long id, @ModelAttribute("ncleanSection") NcleanHomeMostChoosed ncleanHomeMostChoosed,HttpServletRequest request,Model model) {
      Principal loggedUser = request.getUserPrincipal();
      try{
        ncleanHomeMostChoosedService.updateNcleanHomeSection(id, ncleanHomeMostChoosed);        
        model.addAttribute("loggedUser", loggedUser);
      } catch(Exception e){
        return "redirect:/manage/nclean/homepage/section/" + id;
      }
    
        return "redirect:/manage/nclean/homepage/sections";
    }

    // Usuń sekcje
    // @GetMapping("/manage/nclean/homepage/section/delete/{id}")
    // @PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
    // public String deleteNcleanHomeSection(@RequestParam String param) {
    //     return new String();
    // }
    
    
    
    
}
