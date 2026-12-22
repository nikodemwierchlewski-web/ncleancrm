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

    @Test void districtShowsPricesFromServicePagesAfterItsIntro() throws Exception {
        String slug="pranie-tapicerki-gaj";
        var district=page(slug,"Pranie Gaj | NCLEAN");
        district.setPageBody("<div><section class=\"nclean-hero-inner\"><h1>Gaj</h1></section><section>DALEJ</section></div>");
        var furniture=page("pranie-tapicerki-meblowej-wroclaw","Meble | NCLEAN");
        furniture.setPageBody("<div class=\"nclean-facts\"><a href=\"#k\"><span>Kanapa</span><br><strong>od 120 zł</strong></a><div><span>Fotel</span><br><strong>od 70 zł</strong></div><div><span>Dojazd</span><strong>gratis</strong></div></div>");
        when(pages.getAdditionalPageByDocumentUrl(slug)).thenReturn(district);
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-meblowej-wroclaw")).thenReturn(furniture);
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-samochodowej-wroclaw")).thenReturn(page("pranie-tapicerki-samochodowej-wroclaw","Auta | NCLEAN"));
        String html=mvc.perform(get("/wroclaw/"+slug)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int box=html.indexOf("nclean-quote-box");
        assertTrue(html.indexOf("<h1>Gaj</h1></section>")<box && box<html.indexOf("DALEJ"),html);
        assertTrue(html.contains("<dt>Kanapa</dt><dd>od 120 zł</dd>"),html);
        assertTrue(html.contains("<dt>Fotel</dt><dd>od 70 zł</dd>"),html);
        assertFalse(html.contains("<dt>Dojazd</dt>"));
        assertTrue(html.contains("href=\"/?usluga=meble#Kontakt\"") && html.contains("href=\"/?usluga=auta#Kontakt\""),html);
        assertFalse(mvc.perform(get("/wroclaw/pranie-tapicerki-meblowej-wroclaw")).andReturn().getResponse().getContentAsString().contains("nclean-quote-box"));
    }

    @Test void homeAndBlogHaveOneCanonicalAddress() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String home=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(home.contains("href=\"/wroclaw/pranie-tapicerki-samochodowej-wroclaw\""));
        assertTrue(home.contains("<link rel=\"canonical\" href=\"https://nclean.pl/\""));
        String title=home.replaceAll("(?s).*<title>(.*?)</title>.*","$1").trim();
        assertTrue(title.length()<=60 && title.contains("Wrocław"),title);
        mvc.perform(get("/blog")).andExpect(content().string(containsString("href=\"https://nclean.pl/blog\"")));
    }

    @ParameterizedTest @CsvSource({"kanapa,Pranie kanapy","naroznik,Pranie narożnika","fotele,Pranie foteli i krzeseł","materac,Pranie materaca","meble,Pranie tapicerki meblowej","auta,Pranie tapicerki samochodowej","reflektory,Polerowanie reflektorów","dywany,Pranie dywanów i wykładzin"})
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

    static com.fasterxml.jackson.databind.JsonNode graph(String html) throws Exception {
        var match=java.util.regex.Pattern.compile("(?s)<script type=\"application/ld\\+json\">(.*?)</script>").matcher(html);
        assertTrue(match.find());
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(match.group(1)).get("@graph");
    }

    static NcleanAdditionalPages page(String url,String title) {
        var page=new NcleanAdditionalPages();
        page.setDocumentUrl(url);
        page.setDocumentTitle(title);
        page.setPageBody("<h1>x</h1>");
        return page;
    }

    @Test void homeDescribesBusinessWithoutRatings() throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        var data=graph(mvc.perform(get("/")).andReturn().getResponse().getContentAsString()).get(0);
        assertEquals("LocalBusiness",data.get("@type").asText());
        assertEquals("+48696857244",data.get("telephone").asText());
        assertFalse(data.has("aggregateRating"));
    }

    @Test void servicePagesAndDistrictsHaveBreadcrumbs() throws Exception {
        when(pages.getAdditionalPageByDocumentUrl("Polerowanie-reflektorow-wroclaw")).thenReturn(page("Polerowanie-reflektorow-wroclaw","Polerowanie | NCLEAN"));
        var service=graph(mvc.perform(get("/wroclaw/Polerowanie-reflektorow-wroclaw")).andReturn().getResponse().getContentAsString());
        assertEquals("Polerowanie reflektorów Wrocław",service.get(0).get("name").asText());
        assertEquals(2,service.get(1).get("itemListElement").size());
        when(pages.getAdditionalPageByDocumentUrl("gaj")).thenReturn(page("gaj","Pranie Gaj </script><b> – Kanapy | NCLEAN"));
        var district=graph(mvc.perform(get("/wroclaw/gaj")).andReturn().getResponse().getContentAsString());
        assertEquals(3,district.get(0).get("itemListElement").size());
        assertEquals("Pranie Gaj </script><b>",district.get(0).get("itemListElement").get(2).get("name").asText());
    }

    @ParameterizedTest @CsvSource({"polerowanie-lamp-krzyki,Renault,reflektory","pranie-tapicerki-nie-zawsze,Pranie foteli samochodowych,auta","pranie-narożnika,Po dzieciach,meble"})
    void postsLeadToTheirService(String url,String title,String key) throws Exception {
        var post=new Post();
        var author=new Account();
        author.setFirstName("Test");
        author.setEmail("t@example.invalid");
        post.setAccount(author);
        post.setHtmlUrl(url);
        post.setTitle(title);
        post.setBody("x");
        post.setImages(List.of());
        post.setCreatedAt(java.time.LocalDateTime.of(2026,1,2,3,4));
        post.setUpdatedAt(post.getCreatedAt());
        post.setId(1L);
        var other=new Post();
        other.setId(2L);
        other.setHtmlUrl("inny");
        other.setTitle("Inny wpis");
        other.setAccount(author);
        other.setCreatedAt(post.getCreatedAt());
        other.setUpdatedAt(post.getCreatedAt());
        when(posts.getAll()).thenReturn(List.of(post,other));
        var service=page("x","x");
        service.setPageBody("<div class=\"nclean-facts\"><div><span>Kanapa</span><strong>od 120 zł</strong></div></div>");
        when(pages.getAdditionalPageByDocumentUrl(org.mockito.ArgumentMatchers.anyString())).thenReturn(service);
        when(posts.getByHtmlUrl(url)).thenReturn(Optional.of(post));
        String html=mvc.perform(get("/blog/{url}",url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("href=\"/?usluga="+key+"#Kontakt\""));
        assertTrue(html.contains("Kanapa od 120 zł. Dojazd gratis."),html);
        assertTrue(html.contains("href=\"/blog/inny\"") && !html.contains("href=\"/blog/"+url+"\""),html);
        assertEquals("2026-01-02",graph(html).get(0).get("datePublished").asText());
    }

    @Test void oldCarpetAddressMovesPermanentlyOncePageExists() throws Exception {
        when(pages.exists("pranie-dywanow-i-wykladzin-wroclaw")).thenReturn(true);
        mvc.perform(get("/uslugi/praniedywanow")).andExpect(status().isMovedPermanently())
            .andExpect(header().string("Location","/wroclaw/pranie-dywanow-i-wykladzin-wroclaw"));
    }

    @Test void blogSearchAndPagesStayOnBlog() throws Exception {
        var post=new Post();
        var author=new Account();
        author.setFirstName("Test");
        author.setEmail("t@example.invalid");
        post.setAccount(author);
        post.setHtmlUrl("wpis");
        post.setTitle("Wpis");
        post.setBody("x");
        post.setCreatedAt(java.time.LocalDateTime.of(2026,1,2,3,4));
        post.setUpdatedAt(post.getCreatedAt());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class)))
            .thenAnswer(call->new org.springframework.data.domain.PageImpl<>(List.of(post),call.getArgument(0),20));
        String html=mvc.perform(get("/blog").param("page","0").param("sort","haslo")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("/blog?page=2&amp;size=6&amp;sort=id,desc"));
        assertFalse(html.contains("href=\"/?page"));
        assertTrue(html.contains("action=\"/blog\""));
        assertEquals(1,html.split("<h1",-1).length-1);
        when(repository.findByTitleContainingIgnoreCase(org.mockito.ArgumentMatchers.eq("a&b"),org.mockito.ArgumentMatchers.any(Pageable.class)))
            .thenAnswer(call->new org.springframework.data.domain.PageImpl<>(List.of(post),call.getArgument(1),20));
        String found=mvc.perform(get("/blog").param("keyword","a&b")).andReturn().getResponse().getContentAsString();
        assertTrue(found.contains("&amp;keyword=a%26b"));
        assertTrue(found.contains("noindex, follow"));
    }

    @Test void postHasOneHeadingAndNoOwnerControls() throws Exception {
        var post=new Post();
        var author=new Account();
        author.setFirstName("Test");
        author.setEmail("t@example.invalid");
        post.setAccount(author);
        post.setHtmlUrl("wpis");
        post.setTitle("Tytuł");
        post.setBody("<h1> </h1><h1 class=\"a\">Treść</h1><p>Tekst</p>");
        post.setPostTag("Pranie narożnika");
        post.setImages(List.of("a.jpg","brak.jpg"));
        when(files.has("a.jpg")).thenReturn(true);
        post.setHtmlTitle("Tytuł w Google");
        post.setImageFilePath("a b.jpg");
        post.setCreatedAt(java.time.LocalDateTime.of(2026,1,2,3,4));
        post.setUpdatedAt(post.getCreatedAt());
        when(posts.getByHtmlUrl("wpis")).thenReturn(Optional.of(post));
        String html=mvc.perform(get("/blog/wpis")).andReturn().getResponse().getContentAsString();
        assertEquals(1,html.split("<h1",-1).length-1);
        assertTrue(html.contains("<h2 class=\"a\">Treść</h2><p>Tekst</p>"));
        assertTrue(html.contains("<title>Tytuł w Google | NCLEAN</title>"),html);
        assertTrue(html.contains("property=\"og:image\" content=\"https://nclean.pl/uploads/mini/800/a%20b.jpg\""),html);
        assertFalse(html.contains("Tagi:"));
        assertTrue(html.contains("/uploads/mini/320/a.jpg"));
        assertFalse(html.contains("brak.jpg"));
        assertFalse(html.contains("exampleModalDelete"));
    }

    static String chosen(String html) {
        var match=java.util.regex.Pattern.compile("<input[^>]*id=\"chosenService\"[^>]*>").matcher(html);
        return match.find()?match.group():"";
    }
}
