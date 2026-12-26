package com.example.Ncleanblogapp.controllers;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.example.Ncleanblogapp.excel.ExcelSheet;
import com.example.Ncleanblogapp.services.EmailClientsService;
import com.example.Ncleanblogapp.services.EmailNarcoClientsService;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/** Pobieranie list z panelu jako plik Excela. */
@Controller
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','CRM_SITE')")
public class ExcelController {
    private static final DateTimeFormatter NOW = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH:mm:ss");

    private final EmailClientsService clients;
    private final EmailNarcoClientsService subscribers;

    @GetMapping("/export-to-excel")
    public void clients(HttpServletResponse response) throws IOException {
        download(response, "klienci", ExcelSheet.clients(clients.getAll()));
    }

    @GetMapping("/export-to-excel-polo")
    public void subscribers(HttpServletResponse response) throws IOException {
        download(response, "zainteresowani", ExcelSheet.subscribers(subscribers.subscribers()));
    }

    private static void download(HttpServletResponse response, String name, ExcelSheet sheet) throws IOException {
        response.setContentType("application/octet-stream");
        response.setHeader("Content-Disposition", "attachment; filename=" + name + LocalDateTime.now().format(NOW) + ".xlsx");
        sheet.write(response);
    }
}
