package com.example.Ncleanblogapp.controllers;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;


import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.services.AccountService;
import com.example.Ncleanblogapp.services.EmailNarcoClientsService;
import com.example.Ncleanblogapp.services.PostService;

import org.springframework.web.bind.annotation.PostMapping;


@Controller
@Slf4j
public class AccountController {

    @Autowired
    private AccountService accountService;

    @Autowired
    private PostService postService;

    @Autowired
    private jakarta.validation.Validator validator;

    @Autowired
    private EmailNarcoClientsService emailNarcoClientsService;

    // Tutaj mamy wyciągnięcie wszystkich rzeczy z modelu Account!
    @GetMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    public String getUser(HttpServletRequest request,Model model) {
        Principal loggedUser = request.getUserPrincipal();
        Optional<Account> optionalAccount = accountService.findByEmail(loggedUser.getName());
        if (optionalAccount.isPresent()) {
            Account accountPreview = optionalAccount.get();
            if (loggedUser.getName().equals(accountPreview.getEmail())) {
                model.addAttribute("accountPrev", accountPreview);
                model.addAttribute("loggedUser", loggedUser);
                return "nclean-user-profile";
            } else {
                return "unauthorized";
            }

        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }
    @GetMapping("/profile/manage")
    @PreAuthorize("isAuthenticated()")
    public String manageNclean(HttpServletRequest request,Model model) {
        Principal loggedUser = request.getUserPrincipal();
        Optional<Account> optionalAccount = accountService.findByEmail(loggedUser.getName());
        if(optionalAccount.isPresent()){
            Account accountPreview = optionalAccount.get();
            if(loggedUser.getName().equals(accountPreview.getEmail())){
                model.addAttribute("loggedUser", loggedUser);
                return "manage";
            } else {
                return "unauthorized";
            }
        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }
    

    // Get mapping of konret user Dla wszystkich
    @GetMapping("/user/{id}")
    @PreAuthorize("isAuthenticated()")
    public String getUserProfile(@PathVariable Long id, Model model, HttpServletRequest request) {
        Optional<Account> optionalAccount = accountService.getById(id);
        Principal loggedUser = request.getUserPrincipal();

        if (optionalAccount.isPresent()) {
            Account accountPreview = optionalAccount.get();
            model.addAttribute("accountPrev", accountPreview);
            model.addAttribute("loggedUser", loggedUser);
            return "nclean-user-profile";
        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }
    
    @GetMapping("/account/{firstName}")
    public String getUserByUsername(@PathVariable String firstName,Model model, HttpServletRequest request) {
        Optional<Account> optionalAccount = accountService.findByFirstName(firstName);
        Principal loggedUser = request.getUserPrincipal();
        if(optionalAccount.isPresent()){
            Account accountPreview = optionalAccount.get();
            model.addAttribute("accountPrev", accountPreview);
            model.addAttribute("loggedUser", loggedUser);
            return "nclean-user-profile";
        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }
    

    @GetMapping("/user/edit/{id}")
    @PreAuthorize("isAuthenticated()")
    public String editUserProfile(@PathVariable Long id, Account account, HttpServletRequest request, Model model) {
        Optional<Account> optionalAccount = accountService.getById(id);
        Principal loggedUser = request.getUserPrincipal();
        if (optionalAccount.isPresent()) {
            Account accountEdit = optionalAccount.get();
            if (accountEdit.getEmail().equals(loggedUser.getName())) {
                model.addAttribute("accountEdit", accountEdit);
                model.addAttribute("loggedUser", loggedUser);
                return "profile_edit";
            } else {
                return "unauthorized";
            }
        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

    // Editing account!
    @PostMapping("/user/{id}")
    @PreAuthorize("isAuthenticated()")
    public String udpateUserProfile(@PathVariable Long id, Account account,
            Model model, HttpServletRequest request) {
        Optional<Account> optionalAccount = accountService.getById(id);
        Principal loggedUser = request.getUserPrincipal();
        if (optionalAccount.isPresent()) {
            Account exisitingAccount = optionalAccount.get();
            if (exisitingAccount.getEmail().equals(loggedUser.getName())) {
                var errors = new BeanPropertyBindingResult(account, "accountEdit");
                for (String field : List.of("firstName", "lastName"))
                    for (var wrong : validator.validateProperty(account, field)) errors.rejectValue(field, "invalid", wrong.getMessage());
                if (errors.hasErrors()) {
                    account.setId(id);
                    model.addAttribute("accountEdit", account);
                    model.addAttribute(BindingResult.MODEL_KEY_PREFIX + "accountEdit", errors);
                    model.addAttribute("loggedUser", loggedUser);
                    return "profile_edit";
                }
                if (account.getEmail() != null && !account.getEmail().isBlank()) exisitingAccount.setEmail(account.getEmail());
                exisitingAccount.setFirstName(account.getFirstName());
                exisitingAccount.setLastName(account.getLastName());
                exisitingAccount.setAccountBio(account.getAccountBio());


                // accountService.save(exisitingAccount);
                accountService.updateProfile(exisitingAccount);
                // model.addAttribute("loggedUser", loggedUser);
                return "redirect:/profile";
            } else {
                return "unauthorized";

            }

        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

    // Panel: wpisy zalogowanej osoby, od najnowszego.
    @GetMapping("/panel-blog")
    @PreAuthorize("isAuthenticated()")
    public String myPosts(@RequestParam(defaultValue = "1") int page, Principal user, Model model) {
        Account author = accountService.findByEmail(user.getName()).orElseThrow(NotFoundException::new);
        model.addAttribute("postPage", postService.byAuthor(author.getId(), PageRequest.of(Math.max(page, 1) - 1, 50)));
        return "user_posts";
    }

    // Dawny adres tej listy.
    @GetMapping("/user/posts/{username}")
    public String oldPostList() {
        return "redirect:/panel-blog";
    }

    @GetMapping("/manage/narco-clients")
    @PreAuthorize("isAuthenticated()")
    public String getNarcoClients(Model model, HttpServletRequest request) {
        Principal loggedUser = request.getUserPrincipal();
        Optional<Account> optionalAccount = accountService.findByEmail(loggedUser.getName());
        if (optionalAccount.isPresent()) {
            Account accountPreview = optionalAccount.get();
            if (loggedUser.getName().equals(accountPreview.getEmail())) {
                List<NarcoEmailClients> narcoEmailClients = emailNarcoClientsService.getAll();
                model.addAttribute("emailNarcoClients", narcoEmailClients);
                model.addAttribute("accountPrev", accountPreview);
                model.addAttribute("loggedUser", loggedUser);
                return "narco-manage";
            } else {
                return "unauthorized";
            }

        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }
}


