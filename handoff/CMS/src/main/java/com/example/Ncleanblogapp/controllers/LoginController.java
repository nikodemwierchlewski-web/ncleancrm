package com.example.Ncleanblogapp.controllers;


import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import jakarta.servlet.http.HttpServletRequest;

@Controller
public class LoginController {

    @GetMapping("/login")
    public String getLoginPage(HttpServletRequest request, Model model) {
        Principal loggedUser = request.getUserPrincipal();
        model.addAttribute("account", loggedUser);
        return "login";
    }
}

