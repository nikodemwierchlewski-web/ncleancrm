package com.example.Ncleanblogapp.controllers;

import java.security.Principal;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import com.example.Ncleanblogapp.models.NewsletterBody;
import com.example.Ncleanblogapp.services.EmailNarcoClientsService;
import com.example.Ncleanblogapp.services.NewsletterBodyService;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.ui.Model;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;



@Controller
public class NarkoClientsController {
    
    @Autowired
    private EmailNarcoClientsService emailNarcoClientsService;

    @Autowired
    private NewsletterBodyService newsletterBodyService;


    @PostMapping("/narko-clients/delete/{clientId}")
    @PreAuthorize("hasRole('ADMIN')")
    public String deleteNarkoClient(@PathVariable("clientId") Long id) {
        emailNarcoClientsService.deleteEmailClient(id);
        return "redirect:/manage/narco-clients";
    }

    @GetMapping("/narko-newsletter")
    @PreAuthorize("hasRole('ADMIN')")
    public String getNewsletterEmailText(Model model, HttpServletRequest request) {
        List<NewsletterBody> newsletterBodyList = newsletterBodyService.getNewsletterBody();
        NewsletterBody newNewsletterBody = new NewsletterBody();
        Principal principal = request.getUserPrincipal();

        model.addAttribute("newsletterBodyList", newsletterBodyList);
        model.addAttribute("newsletterBody", newNewsletterBody);
                
        if(!newsletterBodyList.isEmpty()){
            Long firstId = newsletterBodyList.get(0).getId();
            model.addAttribute("newsletterId", firstId);
        }
        model.addAttribute("loggedUser", principal);
        // 6. KONIEC !
        return "newsletter-body";
    }

    @PostMapping("/narko-newsletter/save")
    @PreAuthorize("hasRole('ADMIN')")
    public String saveNewsletterBody(@ModelAttribute NewsletterBody newsletterBody, Model model, HttpServletRequest request) {
       
        newsletterBodyService.editNewsletterBody(newsletterBody);
        Principal principal = request.getUserPrincipal();
        model.addAttribute("loggedUser", principal);
        
        return "redirect:/narko-newsletter";
    }
    
    @GetMapping("/narko-mailing")
    @PreAuthorize("hasRole('ADMIN')")
    public String getMailingForm(Model model ,HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        model.addAttribute("loggedUser", principal);
        return "mailing-form";
    }
    
    
}
