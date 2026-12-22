package com.example.Ncleanblogapp.controllers;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

import com.example.Ncleanblogapp.models.SitemapUrl;
import com.example.Ncleanblogapp.models.Sitemapxml;
import com.example.Ncleanblogapp.services.NcleanAdditionalPagesService;
import com.example.Ncleanblogapp.services.PostService;

@RestController
public class SitemapController {
    private static final String SITE = "https://nclean.pl/";

    @Autowired
    private PostService postService;

    @Autowired
    private NcleanAdditionalPagesService additionalPagesService;

    // Data zmiany tylko tam, gdzie jest znana.
    @GetMapping(value = "/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public Sitemapxml generateSitemap() {
        List<SitemapUrl> urls = new ArrayList<>();
        urls.add(new SitemapUrl(SITE, null));
        urls.add(new SitemapUrl(SITE + "cennik", null));
        urls.add(new SitemapUrl(SITE + "blog", null));
        postService.getPagesForSitemap().forEach(item ->
            urls.add(new SitemapUrl(SITE + "blog/" + encode(item.getHtmlUrl()), item.getLastModified())));
        additionalPagesService.getPagesForSitemap().forEach(item ->
            urls.add(new SitemapUrl(SITE + "wroclaw/" + encode(item.getDocumentUrl()), null)));
        return new Sitemapxml(urls);
    }

    private static String encode(String segment) {
        return UriUtils.encodePathSegment(segment, StandardCharsets.UTF_8);
    }
}
