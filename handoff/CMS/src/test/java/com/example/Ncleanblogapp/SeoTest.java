package com.example.Ncleanblogapp;

import com.example.Ncleanblogapp.config.*;
import com.example.Ncleanblogapp.controllers.*;
import com.example.Ncleanblogapp.dto.*;
import com.example.Ncleanblogapp.models.*;
import com.example.Ncleanblogapp.repositories.PostRepository;
import com.example.Ncleanblogapp.services.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest
@ContextConfiguration(classes={WebSecurityConfig.class,SeoFilter.class,SitemapController.class,HomeController.class,PostController.class,AccountController.class,NcleanAdditionalPagesController.class,LoginController.class})
class SeoTest {
    static final String FURNITURE="/wroclaw/pranie-tapicerki-meblowej-wroclaw";
    @Autowired MockMvc mvc;
    @MockBean AccountService accounts;
    @MockBean FileService files;
    @MockBean PostService posts;
    @MockBean NcleanAdditionalPagesService pages;
    @MockBean NcleanHomeMostChoosedService sections;
    @MockBean ContactIntake intake;
    @MockBean EmailNarcoClientsService clients;
    @MockBean OfferService offers;
    @MockBean PostRepository repository;

    @ParameterizedTest @CsvSource({
        "/uslugi/pranie-tapicerki-meblowej,301,"+FURNITURE,
        "/uslugi/pranietapicerkimeblowej/,301,"+FURNITURE,
        "/uslugi/czyszczenie-samochodu,301,/wroclaw/pranie-tapicerki-samochodowej-wroclaw",
        "/uslugi/czyszczeniesamochodu,301,/wroclaw/pranie-tapicerki-samochodowej-wroclaw",
        "/uslugi/polerowaniereflektorow,301,/wroclaw/Polerowanie-reflektorow-wroclaw",
        "/wroclaw/polerowanie-reflektorow-wroclaw,301,/wroclaw/Polerowanie-reflektorow-wroclaw",
        "/uslugi/pranie-dywanow,302,/",
        "/uslugi/praniedywanow,302,/",
        "/wroclaw/pranie-tapicerki-krzyki/,301,/wroclaw/pranie-tapicerki-krzyki",
        "/blog/,301,/blog"
    }) void oldAddressesMoveInOneStep(String from,int code,String to) throws Exception {
        mvc.perform(get(from)).andExpect(status().is(code)).andExpect(header().string("Location",to));
        mvc.perform(get(from).with(r->{r.setServerName("www.nclean.pl");return r;}))
            .andExpect(status().is(code)).andExpect(header().string("Location","https://nclean.pl"+to));
    }

    @Test void wwwMovesWithPathAndQueryButNeverPosts() throws Exception {
        mvc.perform(get(java.net.URI.create("https://www.nclean.pl"+FURNITURE+"?gclid=a%20b"))).andExpect(status().isMovedPermanently())
            .andExpect(header().string("Location","https://nclean.pl"+FURNITURE+"?gclid=a%20b"));
        mvc.perform(post("https://www.nclean.pl/uslugi/pranie-dywanow")).andExpect(header().string("Location",not("/")));
    }

    @Test void doubleSlashCannotLeaveSite() throws Exception {
        mvc.perform(get(java.net.URI.create("http://localhost//example.com/;jsessionid=1")))
            .andExpect(status().isMovedPermanently()).andExpect(header().string("Location","/example.com/"));
    }

    @ParameterizedTest @ValueSource(strings={"/wroclaw/nie-ma","/blog/nie-ma","/account/nie-ma","/nie-ma","/uslugi/inna","/managex"})
    void missingPagesAre404(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isNotFound());
    }

    @ParameterizedTest @ValueSource(strings={"/manage/nclean","/panel-blog","/profile","/posts/new","/user/posts/x","/narko-clients","/export-to-excel"})
    void panelStillAsksForLogin(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isFound()).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test void loginIsNotForSearch() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(header().string("X-Robots-Tag","noindex"));
        mvc.perform(get("/blog/nie-ma")).andExpect(header().doesNotExist("X-Robots-Tag"));
    }

    @Test void robotsPointsToSitemap() throws Exception {
        mvc.perform(get("/robots.txt")).andExpect(status().isOk())
            .andExpect(content().string(containsString("Sitemap: https://nclean.pl/sitemap.xml")));
    }

    @Test void sitemapHasOnlyRealPagesAndKnownDates() throws Exception {
        when(posts.getPagesForSitemap()).thenReturn(List.of(new NcleanBlogPostSitemapDto("pranie-narożnika","2026-05-04")));
        when(pages.getPagesForSitemap()).thenReturn(List.of(new NcleanAdditionalPagesDto("Lampy","Polerowanie-reflektorow-wroclaw")));
        String xml=mvc.perform(get("/sitemap.xml")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(xml.contains("<loc>https://nclean.pl/blog/pranie-naro%C5%BCnika</loc>"),xml);
        assertTrue(xml.contains("<loc>https://nclean.pl/wroclaw/Polerowanie-reflektorow-wroclaw</loc>"),xml);
        assertEquals(4,xml.split("<loc>").length-1);
        assertEquals(1,xml.split("<lastmod>").length-1);
        assertFalse(xml.contains("#"));
    }

    @Test void homeAndBlogHaveOneCanonicalAddress() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String home=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(home.contains("<link rel=\"canonical\" href=\"https://nclean.pl/\""));
        String title=home.replaceAll("(?s).*<title>(.*?)</title>.*","$1").trim();
        assertTrue(title.length()<=60 && title.contains("Wrocław"),title);
        mvc.perform(get("/blog")).andExpect(content().string(containsString("href=\"https://nclean.pl/blog\"")));
    }

    @ParameterizedTest @CsvSource({"kanapa,Pranie kanapy","naroznik,Pranie narożnika","fotele,Pranie foteli i krzeseł","materac,Pranie materaca","meble,Pranie tapicerki meblowej"})
    void chosenServiceIsMarkedInForm(String key,String label) throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        String input=chosen(mvc.perform(get("/").param("usluga",key)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(input.contains("value=\""+label+"\"") && input.contains("checked"),input);
    }

    @Test void unknownServiceIsIgnoredAndChoiceSurvivesFormError() throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        assertEquals("",chosen(mvc.perform(get("/").param("usluga","<script>")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()));
        var form=new NcleanEmail();
        form.setOffer("Pranie kanapy");
        assertTrue(chosen(mvc.perform(get("/").flashAttr("ncleanEmail",form)).andReturn().getResponse().getContentAsString()).contains("checked"));
        form.setOffer("Oferta dla firm");
        assertEquals("",chosen(mvc.perform(get("/").flashAttr("ncleanEmail",form)).andReturn().getResponse().getContentAsString()));
    }

    static String chosen(String html) {
        var match=java.util.regex.Pattern.compile("<input[^>]*id=\"chosenService\"[^>]*>").matcher(html);
        return match.find()?match.group():"";
    }
}
