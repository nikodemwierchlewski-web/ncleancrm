package com.example.Ncleanblogapp.controllers;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import com.example.Ncleanblogapp.errors.NotFoundException;
import com.example.Ncleanblogapp.models.Account;
import com.example.Ncleanblogapp.services.AccountService;
import com.example.Ncleanblogapp.services.PostService;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;

/** Konta osób piszących na blogu: strona autora, zmiana swoich danych i lista swoich wpisów. */
@Controller
@RequiredArgsConstructor
public class AccountController {
    private final AccountService accountService;
    private final PostService postService;
    private final Validator validator;

    @GetMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    public String getUser(Principal user, Model model) {
        return profile(accountService.findByEmail(user.getName()), user, model);
    }

    @GetMapping("/user/{id}")
    @PreAuthorize("isAuthenticated()")
    public String getUserProfile(@PathVariable Long id, Principal user, Model model) {
        return profile(accountService.getById(id), user, model);
    }

    /** Strona autora wpisów, także dla gości. */
    @GetMapping("/account/{firstName}")
    public String getUserByUsername(@PathVariable String firstName, Principal user, Model model) {
        return profile(accountService.findByFirstName(firstName), user, model);
    }

    private static String profile(Optional<Account> account, Principal user, Model model) {
        model.addAttribute("accountPrev", found(account)).addAttribute("loggedUser", user);
        return "nclean-user-profile";
    }

    @GetMapping("/user/edit/{id}")
    @PreAuthorize("isAuthenticated()")
    public String editUserProfile(@PathVariable Long id, Principal user, Model model) {
        Account account = found(accountService.getById(id));
        return account.getEmail().equals(user.getName()) ? form(account, user, model) : "unauthorized";
    }

    @PostMapping("/user/{id}")
    @PreAuthorize("isAuthenticated()")
    public String updateUserProfile(@PathVariable Long id, Account typed, Principal user, Model model) {
        Account account = found(accountService.getById(id));
        if (!account.getEmail().equals(user.getName())) return "unauthorized";
        var errors = new BeanPropertyBindingResult(typed, "accountEdit");
        for (String field : List.of("firstName", "lastName"))
            for (var wrong : validator.validateProperty(typed, field)) errors.rejectValue(field, "invalid", wrong.getMessage());
        if (errors.hasErrors()) {
            typed.setId(id);
            model.addAttribute(BindingResult.MODEL_KEY_PREFIX + "accountEdit", errors);
            return form(typed, user, model);
        }
        if (typed.getEmail() != null && !typed.getEmail().isBlank()) account.setEmail(typed.getEmail());
        account.setFirstName(typed.getFirstName());
        account.setLastName(typed.getLastName());
        account.setAccountBio(typed.getAccountBio());
        accountService.updateProfile(account);
        return "redirect:/profile";
    }

    private static String form(Account account, Principal user, Model model) {
        model.addAttribute("accountEdit", account).addAttribute("loggedUser", user);
        return "profile_edit";
    }

    private static Account found(Optional<Account> account) {
        return account.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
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
}
