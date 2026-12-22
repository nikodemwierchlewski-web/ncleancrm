package com.example.Ncleanblogapp.controllers;

import org.springframework.web.bind.annotation.RestController;

import com.example.Ncleanblogapp.models.MultiMailingBody;
import com.example.Ncleanblogapp.models.PoloNarcoMail;
import com.example.Ncleanblogapp.services.MultiMailingService;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;


@RestController
public class MultimailController {

    @Autowired
    private MultiMailingService multiMailingService;


    @PostMapping("/narko-mailing/send")
    public ResponseEntity<String> sendMultiMail(@RequestBody @Valid MultiMailingBody multiMailingBody, BindingResult bindingResult) {
       multiMailingService.executeMail(multiMailingBody);
       return ResponseEntity.ok().body("Mail has been sended");
    }
    
    
}
