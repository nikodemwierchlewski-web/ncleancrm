package com.example.Ncleanblogapp.controllers;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.Ncleanblogapp.models.SitemapUrl;
import com.example.Ncleanblogapp.models.Sitemapxml;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.PostService;

import java.io.File;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;



// @Controller
// public class SitemapController {
    
//     @GetMapping("/sitemap.xml")
//     public void serveSiteMapFile(HttpServletResponse response) throws IOException {

//         response.setContentType("application/xml");
//         try (BufferedReader bufferedReader = 
//                 new BufferedReader(new FileReader(new File("/sitemaps/sitemap.xml")))) {
//             String line;
//             StringBuilder siteMapBuilder = new StringBuilder();
//             while ((line = bufferedReader.readLine()) != null) {
//                 siteMapBuilder.append(line);
//             }
//             ServletOutputStream outStream = response.getOutputStream();
//             outStream.println(siteMapBuilder.toString());
//             outStream.flush();
//             outStream.close();
//         }
//     }
    
// }

@RestController
public class SitemapController {
    @Autowired
    private PostService postService;

    @Autowired
    private NcleanAdditionalPagesService additionalPagesService;

    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public Sitemapxml generateSitemap() {
        List<SitemapUrl> urls = new ArrayList<>();
        urls.add(new SitemapUrl("https://nclean.pl/", LocalDate.now().toString(), "daily", 1.0));
        urls.add(new SitemapUrl("https://nclean.pl/#ONas", LocalDate.now().toString(), "monthly", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/#Uslugi", LocalDate.now().toString(), "weekly", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/#pranie-tapicerki-meblowej", LocalDate.now().toString(), "daily", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/#czyszczenie-samochodów", LocalDate.now().toString(), "daily", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/#pranie-dywanów-i-wykładzin", LocalDate.now().toString(), "daily", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/#polerowanie-reflektorów", LocalDate.now().toString(), "daily", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/#sprzątanie-mieszkań-i-biur", LocalDate.now().toString(), "daily", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/#ozonowanie", LocalDate.now().toString(), "daily", 0.8));
        urls.add(new SitemapUrl("https://nclean.pl/blog", LocalDate.now().toString(), "weekly", 0.7));
        // WPISY BLOGOWE
        postService.getPagesForSitemap().forEach(item -> {
            urls.add(new SitemapUrl("https://nclean.pl/blog/" + item.getHtmlUrl(), item.getCreatedAt(), "weekly", 0.6));
        });

        urls.add(new SitemapUrl("https://nclean.pl/#Kontakt", LocalDate.now().toString(), "monthly", 0.8));
        // Podstrony
        additionalPagesService.getPagesForSitemap().forEach(item -> {
            urls.add(new SitemapUrl("https://nclean.pl/wroclaw/" + item.getDocumentUrl(), LocalDate.now().toString(), "weekly", 0.8));
        });

        return new Sitemapxml(urls);
    }
    
}
