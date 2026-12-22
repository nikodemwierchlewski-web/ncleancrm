package com.example.Ncleanblogapp.controllers;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.web.bind.annotation.GetMapping;


import java.io.IOException;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import com.example.Ncleanblogapp.excel.ExcelGenerator;
import com.example.Ncleanblogapp.excel.NarcoExcelGenerator;
import com.example.Ncleanblogapp.models.EmailClients;
import com.example.Ncleanblogapp.models.NarcoEmailClients;
import com.example.Ncleanblogapp.services.EmailClientsService;
import com.example.Ncleanblogapp.services.EmailNarcoClientsService;

import org.springframework.web.bind.annotation.RequestParam;


@Controller
public class ExcelController {
    @Autowired
    private EmailClientsService emailClientsService;
    @Autowired
    private EmailNarcoClientsService emailNarcoClientsService;

        @GetMapping("/export-to-excel")
        @PreAuthorize("isAuthenticated()")
        public void exportIntoExcelFile(HttpServletResponse response) throws IOException {
        response.setContentType("application/octet-stream");
        DateFormat dateFormatter = new SimpleDateFormat("yyyy-MM-dd_HH:mm:ss");
        String currentDateTime = dateFormatter.format(new Date());

        String headerKey = "Content-Disposition";
        String headerValue = "attachment; filename=klienci" + currentDateTime+".xlsx";
        response.setHeader(headerKey, headerValue);
        List <EmailClients> listOfEmailClients = emailClientsService.getAll();
        ExcelGenerator generator = new ExcelGenerator(listOfEmailClients);
        generator.generateExcelFile(response);
    }

    @GetMapping("/export-to-excel-polo")
    @PreAuthorize("isAuthenticated()")
    public void exportIntoExcelFilePolo(HttpServletResponse response) throws IOException {
        response.setContentType("application/octet-stream");
        DateFormat dateFormatter = new SimpleDateFormat("yyyy-MM-dd_HH:mm:ss");
        String currentDateTime = dateFormatter.format(new Date());

        String headerKey = "Content-Disposition";
        String headerValue = "attachment; filename=zainteresowani" + currentDateTime+".xlsx";
        response.setHeader(headerKey, headerValue);
        List<NarcoEmailClients> listOfEmailNarkoClients = emailNarcoClientsService.getAll();
        NarcoExcelGenerator generator = new NarcoExcelGenerator(listOfEmailNarkoClients);
        generator.generateExcelFile(response);
    }
    
}
