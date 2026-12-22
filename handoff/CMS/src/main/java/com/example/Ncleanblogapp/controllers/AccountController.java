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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;


import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.models.Post;
import com.example.Ncleanblogapp.services.AccountService;
import com.example.Ncleanblogapp.services.EmailNarcoClientsService;
import com.example.Ncleanblogapp.services.FileService;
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
                if (account.getEmail().length() == 0) {
                    System.out.println("There is empty");
                } else {
                    exisitingAccount.setEmail(account.getEmail());
                }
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

    // NEW PAGEABLE USERPOSTS!!!
    @GetMapping({"/panel-blog", "/user/posts/{username}"})
    @PreAuthorize("isAuthenticated()")
    public String getUserListPost(@PathVariable(required = false, name = "username") String username, Account account,
            @RequestParam("page") Optional<Integer> page, @RequestParam("size") Optional<Integer> size, Model model,
            HttpServletRequest request) {
        if (username == null) username = request.getUserPrincipal().getName();
        model.addAttribute("crmOwner", Boolean.TRUE.equals(request.getAttribute("crmOwner")));
        int currentPage = page.orElse(1);
        int pageSize = size.orElse(5);
        Optional<Account> optionalAccount = accountService.findByEmail(username);
        Principal loggedUser = request.getUserPrincipal();
        if (optionalAccount.isPresent()) {
            Account accountRev = optionalAccount.get();
            if (accountRev.getEmail().equals(loggedUser.getName())) {
                Page<Post> postPage = postService.paginetedListPostAccount(PageRequest.of(currentPage - 1, pageSize),
                        accountRev.getId());

                model.addAttribute("postPage", postPage);
                model.addAttribute("loggedUser", loggedUser);

                int totalPages = postPage.getTotalPages();
                if (totalPages > 0) {
                    List<Integer> pageNumbers = IntStream.rangeClosed(1, totalPages).boxed()
                            .collect(Collectors.toList());
                    model.addAttribute("pageNumbers", pageNumbers);
                }
                return "user_posts";
            } else {
                return "unauthorized";
            }
        } else {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/manage/narco-clients")
    @PreAuthorize("isAuthenticated()")
    public String getNarcoClients(Model model, HttpServletRequest request) {
          Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        System.out.println("Roles: " + authentication.getAuthorities());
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


