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
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest
@ContextConfiguration(classes={com.example.Ncleanblogapp.config.WebConfig.class,WebSecurityConfig.class,SeoFilter.class,SitemapController.class,ThumbnailService.class,HomeController.class,PostController.class,AccountController.class,NcleanAdditionalPagesController.class,LoginController.class,MyErrorController.class,FooterLinksAdvice.class})
class SeoTest {
    static final String FURNITURE="/wroclaw/pranie-tapicerki-meblowej-wroclaw";
    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;
    @MockitoBean FileService files;
    @MockitoBean PostService posts;
    @MockitoBean NcleanAdditionalPagesService pages;
    @MockitoBean NcleanHomeMostChoosedService sections;
    @MockitoBean ContactIntake intake;
    @MockitoBean EmailNarcoClientsService clients;
    @MockitoBean OfferService offers;
    @MockitoBean PostRepository repository;

    @BeforeEach void pagesKeepTheirRules() {
        when(pages.body(org.mockito.ArgumentMatchers.any())).thenCallRealMethod();
        when(pages.published(org.mockito.ArgumentMatchers.any())).thenCallRealMethod();
        when(sections.company()).thenCallRealMethod();
        when(sections.opinions()).thenCallRealMethod();
    }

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

    @Test void authorPageAsksOnlyItsOwnerToFillTheProfile() throws Exception {
        var author=new Account();author.setId(7L);author.setFirstName("Autor");author.setEmail("autor@example.invalid");
        when(accounts.findByFirstName("Autor")).thenReturn(Optional.of(author));
        String guest=mvc.perform(get("/account/Autor")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(2,guest.split("<h1").length,"one main heading");
        assertFalse(guest.contains("/user/edit/")||guest.contains("Witamy w serwisie"));
        mvc.perform(get("/account/Autor").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("autor@example.invalid").roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("/user/edit/7")));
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
        mvc.perform(get(path)).andExpect(status().isFound()).andExpect(redirectedUrl("/login"));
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
        assertTrue(xml.contains("<loc>https://nclean.pl/cennik</loc>"),xml);
        assertEquals(5,xml.split("<loc>").length-1);
        assertEquals(1,xml.split("<lastmod>").length-1);
        assertFalse(xml.contains("#"));
    }

    @Test void googleWaitsForConsentAndPolicyIsPublic() throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        String policy=mvc.perform(get("/polityka-prywatnosci")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(policy.contains("<h2 id=\"cookies\">")&&policy.trim().endsWith("</html>"),policy);
        for(String html:List.of(policy,mvc.perform(get("/blog")).andReturn().getResponse().getContentAsString(),
                mvc.perform(get("/")).andReturn().getResponse().getContentAsString())){
            assertTrue(html.contains("data-gtm=\"GTM-WD9GZ7Q5\"")&&html.contains("/js/zgoda"),html);
            assertTrue(html.contains("data-zgoda=\"nie\"")&&html.contains("data-zgoda=\"tak\""),html);
            assertFalse(html.contains("googletagmanager.com"),html);
            assertFalse(html.matches("(?s).*<iframe[^>]*\\ssrc=\"https.*"),html);
        }
    }

    @Test void missingPageKeepsItsLookAndPhoneWithoutTheDatabase() throws Exception {
        when(pages.getPagesForFooter()).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("QA"));
        mvc.perform(get("/error").requestAttr("jakarta.servlet.error.status_code",404)).andExpect(content().string(
            allOf(containsString("Nie ma takiej strony"),containsString("tel:+48"),not(containsString("Przydatne linki")),containsString("</html>"))));
    }

    @Test void onlyFilesWithContentInTheNameStayInTheBrowser() throws Exception {
        String missing=mvc.perform(get("/error").requestAttr("jakarta.servlet.error.status_code",404)
            .with(r->{r.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);return r;})).andReturn().getResponse().getContentAsString();
        // site.css powstaje dopiero przy budowaniu strony, więc sprawdzamy skrypt.
        var link=java.util.regex.Pattern.compile("/js/site-[0-9a-f]{32}\\.js").matcher(missing);
        assertTrue(link.find());
        mvc.perform(get(link.group())).andExpect(status().isOk()).andExpect(header().string("Cache-Control","max-age=2592000, public"));
        String tag=mvc.perform(get("/js/site.js")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-cache, public"))
            .andReturn().getResponse().getHeader("ETag");
        mvc.perform(get("/js/site.js").header("If-None-Match",tag)).andExpect(status().isNotModified());
        mvc.perform(get("/js/site.js").header("If-None-Match","W/\"inny\"").header("If-Modified-Since","Fri, 01 Jan 2100 00:00:00 GMT")).andExpect(status().isOk());
    }

    @Test void footerLinksAreShort() throws Exception {
        when(pages.getPagesForFooter()).thenReturn(List.of(new NcleanAdditionalPagesDto("Pranie tapicerki Gaj – kanapy i auta, dojazd gratis | NCLEAN","gaj"),
            new NcleanAdditionalPagesDto("Lampy | NCLEAN","lampy")));
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String html=mvc.perform(get("/blog")).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains(">Pranie tapicerki Gaj</a>"),html);
        assertTrue(html.contains(">Lampy</a>"),html);
    }

    @Test void districtNameComesFromItsTitle() {
        for (String title : List.of("Pranie tapicerki Krzyki – kanapy i auta | NCLEAN","Czyszczenie Tapicerki Krzyki – Kanapy | NCLEAN","Mobilne pranie tapicerki Krzyki | NCLEAN"))
            assertEquals("Krzyki",ServicePages.area(page("pranie-tapicerki-krzyki",title)));
        assertNull(ServicePages.area(page(ServicePages.DISTRICTS,"Pranie tapicerki w dzielnicach Wrocławia | NCLEAN")));
        assertNull(ServicePages.area(page("pranie-tapicerki-meblowej-wroclaw","Pranie tapicerki meblowej Wrocław | NCLEAN")));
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
        int box=html.indexOf("quoteBox");
        assertTrue(html.contains("<h1>Gaj</h1>") && html.indexOf("<h1>Gaj</h1>")<box && box<html.indexOf("DALEJ"),html);
        assertTrue(html.contains("<dt>Kanapa</dt><dd>od 120 zł</dd>"),html);
        assertTrue(html.contains("<dt>Fotel</dt><dd>od 70 zł</dd>"),html);
        assertFalse(html.contains("<dt>Dojazd</dt>"));
        // Trzy prawdziwe opinie, zawsze te same na tej stronie. Bez kalendarza z CRM nie obiecujemy dni z rabatem.
        assertEquals(4,html.split("<li class=\"opinion\"").length);
        assertEquals(Opinions.forPage(Opinions.first(),slug),Opinions.forPage(Opinions.first(),slug));
        for(int size=0;size<6;size++)
            assertEquals(Math.min(size,3),new java.util.HashSet<>(Opinions.forPage(Opinions.first().subList(0,size),slug)).size(),"opinii "+size);
        assertFalse(html.contains("data-rabat"));
        assertTrue(html.contains("href=\"/?usluga=meble#Kontakt\"") && html.contains("href=\"/?usluga=auta#Kontakt\""),html);
        assertFalse(mvc.perform(get("/wroclaw/pranie-tapicerki-meblowej-wroclaw")).andReturn().getResponse().getContentAsString().contains("quoteBox"));
    }

    @Test void companyDetailsAppearOnlyWhenTheOwnerTurnsThemOn() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String name="PRZYKŁAD Jan Testowy", street="ul. Próbna 1/2", nip="1234563218";
        for (boolean on : new boolean[]{false,true}) {
            var saved=new NcleanHomeMostChoosed();
            saved.setSectionBody("{\"name\":\""+name+"\",\"street\":\""+street+"\",\"city\":\"50-001 Wrocław\",\"nip\":\"123-456-32-18\",\"showName\":"+on+",\"showAddress\":"+on+",\"showNip\":"+on+"}");
            when(sections.seedDataFind(CompanyDetails.SECTION)).thenReturn(Optional.of(saved));
            String home=mvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            String policy=mvc.perform(get("/polityka-prywatnosci")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            for (String detail : List.of(name,street,nip,"50-001")) {
                assertEquals(on,home.contains(detail),detail);
                assertEquals(on,policy.contains(detail),detail);
            }
            assertEquals(on,home.contains("\"streetAddress\":\""+street+"\""));
            assertEquals(on,home.contains("\"legalName\"") && home.contains("\"taxID\""));
            assertTrue(home.contains("\"addressLocality\":\"Wrocław\"") && policy.contains("Administratorem danych jest"));
            assertEquals(!on,home.contains("maps?q=Wroc%C5%82aw&amp;output=embed"));
        }
        // Uszkodzony zapis niczego nie pokazuje i nie zatrzymuje strony.
        var damaged=new NcleanHomeMostChoosed();
        damaged.setSectionBody("{\"name\":");
        when(sections.seedDataFind(CompanyDetails.SECTION)).thenReturn(Optional.of(damaged));
        mvc.perform(get("/")).andExpect(status().isOk());
    }

    @Test void homeAndBlogHaveOneCanonicalAddress() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String home=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(home.contains("href=\"/wroclaw/pranie-tapicerki-samochodowej-wroclaw\""));
        assertTrue(home.contains("<link rel=\"canonical\" href=\"https://nclean.pl/\""));
        String title=home.replaceAll("(?s).*<title>(.*?)</title>.*","$1").trim();
        // Google pokazuje ok. 60 znaków, więc usługa i miasto są na początku. Dalej zostają słowa, pod którymi już nas znajdują.
        assertTrue(title.length()<=90 && title.indexOf("Wrocław")>0 && title.indexOf("Wrocław")<50,title);
        for (String word : List.of("Pranie tapicerki","samochodowej","meblowej","czyszczenie kanap","narożników","NCLEAN")) assertTrue(title.contains(word),word);
        mvc.perform(get("/blog")).andExpect(content().string(containsString("href=\"https://nclean.pl/blog\"")))
            .andExpect(content().string(containsString("\"name\":\"Blog\",\"item\":\"https://nclean.pl/blog\"")));
    }

    @ParameterizedTest @CsvSource({"/,","/cennik,Cennik","/blog,Blog","/polityka-prywatnosci,"})
    void menuMarksOnlyTheOpenPage(String path,String name) throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        String html=mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var marked=java.util.regex.Pattern.compile("(?s)<a[^>]*class=\"nav-link\"[^>]*aria-current=\"page\"[^>]*>\\s*(.*?)\\s*</a").matcher(html).results().map(found->found.group(1)).toList();
        assertEquals(name==null ? List.of() : List.of(name),marked,html);
        // Przycisk w menu otwiera okno wyceny. W cenniku formularz stoi obok, więc prowadzi do niego.
        assertEquals(!path.equals("/cennik"),html.contains("data-wycena=\"okno\""),html);
    }

    @ParameterizedTest @CsvSource({"kanapa,Pranie kanapy","naroznik,Pranie narożnika","fotele,Pranie foteli i krzeseł","materac,Pranie materaca","meble,Pranie tapicerki meblowej","auta,Pranie tapicerki samochodowej","reflektory,Polerowanie reflektorów","dywany,Pranie dywanów i wykładzin"})
    void chosenServiceIsMarkedInForm(String key,String label) throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        String input=chosen(mvc.perform(get("/").param("usluga",key)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertTrue(input.contains("value=\""+label+"\""),input);
    }

    @Test void unknownServiceIsIgnoredAndChoiceSurvivesFormError() throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        assertEquals("",chosen(mvc.perform(get("/").param("usluga","<script>")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()));
        var form=new NcleanEmail();
        form.setOffer("Pranie kanapy");
        assertTrue(chosen(mvc.perform(get("/").flashAttr("ncleanEmail",form)).andReturn().getResponse().getContentAsString()).contains("Pranie kanapy"));
        form.setOffer("Nieznana usługa");
        assertEquals("",chosen(mvc.perform(get("/").flashAttr("ncleanEmail",form)).andReturn().getResponse().getContentAsString()));
    }

    static tools.jackson.databind.JsonNode graph(String html) throws Exception {
        var match=java.util.regex.Pattern.compile("(?s)<script type=\"application/ld\\+json\">(.*?)</script>").matcher(html);
        assertTrue(match.find());
        return tools.jackson.databind.json.JsonMapper.shared().readTree(match.group(1)).get("@graph");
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
        var all=graph(mvc.perform(get("/")).andReturn().getResponse().getContentAsString());
        var data=all.get(0);
        assertEquals("WebSite",all.get(1).get("@type").asText());
        assertEquals("NCLEAN",all.get(1).get("name").asText());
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

    @ParameterizedTest @CsvSource({"polerowanie-lamp-krzyki,Renault,reflektory,true","pranie-tapicerki-nie-zawsze,Pranie foteli samochodowych,auta,true","pranie-narożnika,Po dzieciach,meble,false","pranie-narożnika,Po dzieciach,kanapy,true","pranie-tapicerki,Pranie w domu,meble,true"})
    void postsLeadToTheirService(String url,String title,String key,boolean sofaPage) throws Exception {
        when(pages.exists("pranie-kanapy-i-naroznika-wroclaw")).thenReturn(sofaPage);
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
        when(posts.more(post)).thenReturn(List.of(new com.example.Ncleanblogapp.repositories.PostRepository.Listed(2L,"Inny wpis","inny",post.getCreatedAt(),post.getCreatedAt())));
        var service=page("x","x");
        service.setPageBody("<div class=\"nclean-facts\"><div><span>Kanapa</span><strong>od 120 zł</strong></div></div>");
        when(pages.getAdditionalPageByDocumentUrl(org.mockito.ArgumentMatchers.anyString())).thenReturn(service);
        when(posts.getByHtmlUrl(url)).thenReturn(Optional.of(post));
        String html=mvc.perform(get("/blog/{url}",url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("href=\"/?usluga="+key+"#Kontakt\""));
        assertTrue(html.contains("Kanapa <strong>od 120 zł</strong>") && html.contains("dojazd we Wrocławiu gratis"),html);
        assertTrue(html.contains("href=\"/blog/inny\"") && !html.contains("href=\"/blog/"+url+"\""),html);
        assertEquals("2026-01-02",graph(html).get(0).get("datePublished").asText());
    }

    @Test void oldCarpetAddressMovesPermanentlyOncePageExists() throws Exception {
        when(pages.exists("pranie-dywanow-i-wykladzin-wroclaw")).thenReturn(true);
        mvc.perform(get("/uslugi/praniedywanow")).andExpect(status().isMovedPermanently())
            .andExpect(header().string("Location","/wroclaw/pranie-dywanow-i-wykladzin-wroclaw"));
    }

    @Test void addressOfAWithdrawnPageLeadsBackToFurniture() throws Exception {
        for (String slug : List.of("pranie-kanapy-i-naroznika-wroclaw","pranie-materacy-wroclaw"))
            mvc.perform(get("/wroclaw/"+slug)).andExpect(status().isFound()).andExpect(header().string("Location",FURNITURE));
        mvc.perform(get("/wroclaw/mobilne-mycie-samochodu-wroclaw")).andExpect(status().isFound()).andExpect(header().string("Location","/wroclaw/pranie-tapicerki-samochodowej-wroclaw"));
        mvc.perform(get("/wroclaw/polerowanie-lakieru-wroclaw")).andExpect(status().isFound()).andExpect(header().string("Location","/wroclaw/Polerowanie-reflektorow-wroclaw"));
        mvc.perform(get("/wroclaw/pranie-tapicerki-okolice-wroclawia")).andExpect(status().isFound()).andExpect(header().string("Location","/wroclaw/pranie-tapicerki-dzielnice-wroclawia"));
    }

    /** Menu, karta i stopka prowadzą do nowych stron dopiero, gdy ich treść jest w bazie. */
    @Test void carWashAndSuburbsAppearWithTheirPages() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String wash="href=\"/wroclaw/mobilne-mycie-samochodu-wroclaw\"", around="href=\"/wroclaw/pranie-tapicerki-okolice-wroclawia\"";
        String before=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(!before.contains(wash) && !before.contains(around),before);
        assertTrue(before.contains("https://wa.me/48696857244") && before.contains("polis"));
        for(String slug:List.of("mobilne-mycie-samochodu-wroclaw","pranie-tapicerki-okolice-wroclawia")){
            when(pages.exists(slug)).thenReturn(true);
            var page=page(slug,slug.startsWith("mobilne") ? "Mobilna myjnia samochodowa Wrocław | NCLEAN" : "Pranie tapicerki Smolec | NCLEAN");
            page.setPageBody(java.nio.file.Files.readString(java.nio.file.Path.of("content/"+slug+".html")));
            when(pages.getAdditionalPageByDocumentUrl(slug)).thenReturn(page);
        }
        when(offers.getAllOffers()).thenReturn(List.of(offer("polerowanie-reflektorów","POLEROWANIE REFLEKTORÓW"),offer("ozonowanie","OZONOWANIE")));
        String home=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(home.contains(wash) && home.contains(around),home);
        // Mycie stoi za reflektorami. Cena na kafelku jest z treści strony. Zdjęcie dopiero, gdy plik jest na dysku.
        assertTrue(home.indexOf("id=\"polerowanie-reflektorów\"")>0 && home.indexOf("id=\"polerowanie-reflektorów\"")<home.indexOf("id=\"mobilne-mycie-samochodu\"") && home.indexOf("id=\"mobilne-mycie-samochodu\"")<home.indexOf("id=\"ozonowanie\""),home);
        assertTrue(home.contains("150–250 zł") && home.contains("i-mycie") && !home.contains("mazda-cx-5"),home);
        when(files.has(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        home=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(home.contains("mazda-cx-5") && !home.contains("servicePhoto--icon\"><i class=\"i i-mycie"),home);
        assertTrue(home.contains("<option value=\"Mobilne mycie samochodu\"") || home.contains("Mobilne mycie samochodu"));

        String car=mvc.perform(get("/wroclaw/mobilne-mycie-samochodu-wroclaw")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(car.contains("/?usluga=mycie#Kontakt"),car);
        assertEquals("Service",graph(car).get(0).get("@type").asText());
        String offers=graph(car).get(0).get("hasOfferCatalog").toString();
        assertTrue(offers.contains("Mycie samochodu z zewnątrz") && offers.contains("\"minPrice\":150") && !offers.contains("Sealant"),offers);
        String suburbs=mvc.perform(get("/wroclaw/pranie-tapicerki-okolice-wroclawia")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(suburbs.contains("Sobótka") && suburbs.contains("Koszt dojazdu podajemy"),suburbs);
    }

    @Test void paintPolishingHasItsTileAndSaysWhatTheClientNeeds() throws Exception {
        String slug="polerowanie-lakieru-wroclaw", link="href=\"/wroclaw/"+slug+"\"";
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(offers.getAllOffers()).thenReturn(List.of(offer("polerowanie-reflektorów","POLEROWANIE REFLEKTORÓW"),offer("ozonowanie","OZONOWANIE")));
        assertFalse(mvc.perform(get("/")).andReturn().getResponse().getContentAsString().contains(link));
        for(String address:List.of(slug,"mobilne-mycie-samochodu-wroclaw")){
            when(pages.exists(address)).thenReturn(true);
            var page=page(address,"Usługa | NCLEAN");
            page.setPageBody(java.nio.file.Files.readString(java.nio.file.Path.of("content/"+address+".html")));
            when(pages.getAdditionalPageByDocumentUrl(address)).thenReturn(page);
        }
        String home=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        // Za myciem auta, z obiema cenami.
        int tile=home.indexOf("id=\"polerowanie-lakieru\"");
        assertTrue(home.indexOf("id=\"mobilne-mycie-samochodu\"")<tile && tile<home.indexOf("id=\"ozonowanie\""),home);
        assertTrue(home.contains("800–1500 zł") && home.contains("1500–3000 zł") && home.contains("i-lakier"),home);

        String paint=mvc.perform(get("/wroclaw/"+slug)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(paint.contains("/?usluga=lakier#Kontakt") && paint.contains("Potrzebujemy garażu i gniazdka z prądem"),paint);
        String offers=graph(paint).get(0).get("hasOfferCatalog").toString();
        assertTrue(offers.contains("\"minPrice\":800") && offers.contains("\"minPrice\":1500") && !offers.contains("Ceramika"),offers);
        // Zdjęcia nie powtarzają się z tymi ze strony mycia.
        var photo=java.util.regex.Pattern.compile("uploads/([^\"]+)");
        var wash=photo.matcher(pages.getAdditionalPageByDocumentUrl("mobilne-mycie-samochodu-wroclaw").getPageBody()).results().map(found->found.group(1)).toList();
        var own=photo.matcher(pages.getAdditionalPageByDocumentUrl(slug).getPageBody()).results().map(found->found.group(1)).toList();
        assertEquals(6,own.stream().distinct().count());
        assertTrue(java.util.Collections.disjoint(own,wash));
    }

    @Test void searchEnginesGetThePricesFromThePageAndTheWholeAreaOfWork() throws Exception {
        var page=page("pranie-tapicerki-meblowej-wroclaw","Meble | NCLEAN");
        page.setPageBody(java.nio.file.Files.readString(java.nio.file.Path.of("content/pranie-tapicerki-meblowej-wroclaw.html")));
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-meblowej-wroclaw")).thenReturn(page);
        var service=graph(mvc.perform(get(FURNITURE)).andReturn().getResponse().getContentAsString()).get(0);
        String offers=service.get("hasOfferCatalog").toString();
        assertTrue(offers.contains("Narożnik 3-osobowy") && offers.contains("\"minPrice\":250") && !offers.contains("Impregnacja") && !offers.contains("Suszenie"),offers);
        String business=ServicePages.business(CompanyDetails.HIDDEN);
        assertTrue(business.contains("Sobótka") && business.contains("Kobierzyce") && business.contains("BLIK"),business);
    }

    static String card(String name,String note,String badge) {
        return "<div><h3>"+name+"</h3><p>"+note+"</p><div>"+badge+"</div></div>";
    }

    @Test void surchargeIsReadOnlyFromAPercentOfWashing() {
        var items=ServicePages.priceList("<div class=\"nclean-price-grid\">"+card("Narożnik","Do 4,5 m.","Od 250 zł")+card("Suszenie","Dmuchawą.","+30% ceny prania")+card("Rabat","Stały.","10% taniej")+"</div>");
        assertEquals(java.util.Arrays.asList(null,30,null),items.stream().map(ServicePages.PriceItem::percent).toList());
        assertTrue(items.get(1).canPick() && items.get(1).from()==null);
    }

    @Test void priceListComesFromServicePages() throws Exception {
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        String empty=mvc.perform(get("/cennik")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(empty.contains("class=\"contactForm\"") && !empty.contains("data-nazwa"));
        assertTrue(mvc.perform(get("/")).andReturn().getResponse().getContentAsString().contains("content=\"Pranie tapicerki samochodowej i meblowej we Wrocławiu i okolicach: kanapy"));
        when(pages.priceSections()).thenCallRealMethod();

        var furniture=page("pranie-tapicerki-meblowej-wroclaw","Meble | NCLEAN");
        furniture.setPageBody("<div class=\"nclean-facts\"><div><span>Kanapa</span><strong>od 120 zł</strong></div><div><span>Dojazd</span><strong>gratis</strong></div></div>"
            +"<div class=\"nclean-price-grid\"><div><div><div><h3>Narożnik <b>duży</b></h3><p>Powyżej 4,5 m.</p></div><div class=\"nclean-price-badge\">Od 1&nbsp;160 zł</div></div></div>"
            +card("Skóra \"X\"","Opis","Indywidualnie")+card("Ochrona","","W cenie")+"<div><p>Bez nazwy</p></div></div>");
        var carpets=page("pranie-dywanow-i-wykladzin-wroclaw","Dywany | NCLEAN");
        carpets.setPageBody("<div class=\"nclean-price-grid\">"+card("Dywan","","Od 20 zł/m²")+card("Lampy","","200–300 zł")+card("Listwa","","Od 12,50zł/szt.")+"</div>");
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-meblowej-wroclaw")).thenReturn(furniture);
        when(pages.getAdditionalPageByDocumentUrl("pranie-dywanow-i-wykladzin-wroclaw")).thenReturn(carpets);
        when(pages.pagesOf(ServicePages.PRICE_LIST)).thenReturn(java.util.Map.of("pranie-tapicerki-meblowej-wroclaw",furniture,"pranie-dywanow-i-wykladzin-wroclaw",carpets));
        assertEquals("[1160 szt. true, null szt. true, null szt. false]",ServicePages.priceList(furniture.getPageBody()).stream().map(p->p.from()+" "+p.unit()+" "+p.canPick()).toList().toString());
        assertEquals("[20 m² true, 200 szt. true, 12.50 szt. true]",ServicePages.priceList(carpets.getPageBody()).stream().map(p->p.from()+" "+p.unit()+" "+p.canPick()).toList().toString());

        String html=mvc.perform(get("/cennik")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("data-nazwa=\"Narożnik duży\" data-od=\"1160\" data-jednostka=\"szt.\""),html);
        assertTrue(html.contains("data-nazwa=\"Skóra &quot;X&quot;\" data-jednostka=\"szt.\""),html);
        assertTrue(html.contains(">Ochrona</h3>") && !html.contains("data-nazwa=\"Ochrona\""));
        assertTrue(html.indexOf("data-usluga=\"Pranie tapicerki meblowej\"")<html.indexOf("data-usluga=\"Pranie dywanów i wykładzin\""));
        assertTrue(html.contains("<link rel=\"canonical\" href=\"https://nclean.pl/cennik\""));
        assertTrue(html.contains("content=\"Cennik NCLEAN: narożnik od 1 160 zł, dywan od 20 zł/m². Minimalne zamówienie 150 zł, dojazd we Wrocławiu gratis."),html);
        assertEquals("Cennik",graph(html).get(0).get("itemListElement").get(1).get("name").asText());
        assertTrue(html.replaceAll("(?s).*<title>(.*?)</title>.*","$1").length()<=65);
        String home=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(home.contains("content=\"Narożnik od 1 160 zł, dywan od 20 zł/m², zamówienie od 150 zł. Ponad 100 opinii 5★ w Google.") && home.contains("href=\"/cennik\""),home);
        // Okno wyceny to kawałek strony, więc nie trafia do Google.
        String window=mvc.perform(get("/cennik").param("okno","1").param("usluga","naroznik")).andExpect(status().isOk())
            .andExpect(header().string("X-Robots-Tag","noindex")).andReturn().getResponse().getContentAsString();
        assertTrue(window.contains("class=\"pickFirst\"") && window.contains("data-nazwa=\"Narożnik duży\"") && window.contains("name=\"telephone\"") && !window.contains("<html"),window);
        assertTrue(chosen(window).contains("Pranie narożnika"),window);
        mvc.perform(get("/cennik/")).andExpect(status().isMovedPermanently()).andExpect(header().string("Location","/cennik"));
    }

    @Test void mattressPageIsServiceAndLinksWaitForIt() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String old="href=\"/wroclaw/pranie-tapicerki-meblowej-wroclaw#pranie-materaca\"", own="href=\"/wroclaw/pranie-materacy-wroclaw\"";
        String before=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(before.contains(old) && !before.contains(own));
        when(pages.exists("pranie-materacy-wroclaw")).thenReturn(true);
        String after=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(after.contains(own) && !after.contains(old));
        var page=page("pranie-materacy-wroclaw","Pranie materacy Wrocław | NCLEAN");
        page.setPageBody("<h1>Materace</h1>");
        when(pages.getAdditionalPageByDocumentUrl("pranie-materacy-wroclaw")).thenReturn(page);
        String html=mvc.perform(get("/wroclaw/pranie-materacy-wroclaw")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals("Pranie materacy Wrocław",graph(html).get(0).get("name").asText());
        assertFalse(html.contains("quoteBox"));
    }

    @Test void sofaPageTakesPricesAndPhotosFromFurnitureAndLinksWaitForIt() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(Page.empty());
        String slug="pranie-kanapy-i-naroznika-wroclaw", own="href=\"/wroclaw/"+slug+"\"";
        String before=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertTrue(before.contains("href=\"/wroclaw/pranie-tapicerki-meblowej-wroclaw#pranie-kanapy\"") && before.contains(">Meble i narożniki</a>") && !before.contains(own),before);
        when(pages.exists(slug)).thenReturn(true);
        String after=mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        assertEquals(3,after.split(own,-1).length-1,"menu, akapit o dojeździe i stopka");
        assertTrue(after.contains(">Tapicerka meblowa</a>"));

        var sofas=page(slug,"Pranie kanapy i narożnika Wrocław | NCLEAN");
        sofas.setPageBody("<h1>Kanapy</h1><p>Mały <span data-cena=\"Narożnik mały\">od 1 zł</span>, <b data-cena=\"Narożnik mały\">Od 1 zł</b>, <i data-cena=\"Bez pozycji\">od 7 zł</i></p>");
        var furniture=page("pranie-tapicerki-meblowej-wroclaw","Meble | NCLEAN");
        furniture.setPageBody("<div class=\"nclean-price-grid\">"+card("Narożnik mały","","Od 130 zł")+"</div>");
        when(pages.getAdditionalPageByDocumentUrl(slug)).thenReturn(sofas);
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-meblowej-wroclaw")).thenReturn(furniture);
        var offer=offer("pranie-tapicerki-meblowej","MEBLE");
        offer.setImgRel(List.of("/uploads/naroznik.jpg","/uploads/pranie-tapicerki-meblowej-wroclaw-psie-pole_1.jpg"));
        when(offers.getAllOffers()).thenReturn(List.of(offer));
        when(files.has(org.mockito.ArgumentMatchers.anyString())).thenReturn(true);
        String html=mvc.perform(get("/wroclaw/"+slug)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals("Pranie kanapy i narożnika Wrocław",graph(html).get(0).get("name").asText());
        assertTrue(html.contains("Mały <span>od 130 zł</span>, <b>Od 130 zł</b>, <i>od 7 zł</i>"),html);
        assertTrue(html.contains("/uploads/mini/320/naroznik.jpg") && !html.contains("psie-pole_1"),html);
        assertTrue(html.contains("href=\"/?usluga=kanapy#Kontakt\""),html);
        // Zanim powstanie strona mebli, zostają ceny wpisane w treść.
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-meblowej-wroclaw")).thenReturn(null);
        assertTrue(mvc.perform(get("/wroclaw/"+slug)).andReturn().getResponse().getContentAsString().contains("od 1 zł"));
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
        assertTrue(html.replaceAll("\\s+"," ").contains("size=6&amp;sort=id,desc\" aria-current=\"page\">1</a>"),html);
        assertFalse(html.contains("Poprzednia"));
        assertEquals(1,html.split("<h1",-1).length-1);
        when(repository.findByTitleContainingIgnoreCase(org.mockito.ArgumentMatchers.eq("a&b"),org.mockito.ArgumentMatchers.any(Pageable.class)))
            .thenAnswer(call->new org.springframework.data.domain.PageImpl<>(List.of(post),call.getArgument(1),20));
        String found=mvc.perform(get("/blog").param("keyword","a&b")).andReturn().getResponse().getContentAsString();
        assertTrue(found.contains("&amp;keyword=a%26b"));
        assertTrue(found.contains("noindex, follow"));
    }

    @Test void browsersFindTheIconUnderTheUsualAddress() throws Exception {
        for(String icon:List.of("nclean-favicon.svg","nclean-favicon-48x48.png","nclean-apple-touch-icon.png")) mvc.perform(get("/favicon/"+icon)).andExpect(status().isOk());
        mvc.perform(get("/favicon.ico")).andExpect(status().isOk()).andExpect(result->assertTrue(result.getResponse().getContentAsByteArray().length>1000));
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
        // Google ucina tytuł po ok. 60 znakach. Nazwę firmy pokazuje osobno, więc ona odpada pierwsza.
        String full="Domowe sposoby na plamy na kanapie: co działa, a co szkodzi";
        post.setHtmlTitle(full);
        assertTrue(mvc.perform(get("/blog/wpis")).andReturn().getResponse().getContentAsString().contains("<title>"+full+"</title>"));
        assertTrue(html.contains("property=\"og:image\" content=\"https://nclean.pl/uploads/mini/800/a%20b.jpg\""),html);
        assertFalse(html.contains("Tagi:"));
        assertTrue(html.contains("/uploads/mini/320/a.jpg"));
        assertFalse(html.contains("brak.jpg"));
        assertFalse(html.contains("exampleModalDelete"));
    }

    static String chosen(String html) {
        var match=java.util.regex.Pattern.compile("<option[^>]*selected[^>]*>").matcher(html);
        return match.find()?match.group():"";
    }

    static Offer offer(String option,String header) {
        var offer=new Offer();
        offer.setOffcanvasOption(option);
        offer.setOfferHeader(header);
        offer.setOffcanvasHeader(header);
        offer.setOfferDescription("Opis "+header);
        offer.setFrontImageMobile("/uploads/m.webp");
        offer.setFrontImageDesktop("/uploads/d.webp");
        offer.setImgRel(java.util.stream.IntStream.range(0,10).mapToObj(i->"/uploads/z"+i+".jpg").collect(java.util.stream.Collectors.toList()));
        return offer;
    }

    @Test void homeWithPostsAndServicesIsCompleteAndShowsPricesFromServicePages() throws Exception {
        var post=new Post();
        post.setId(1L);
        post.setTitle("Wpis próbny");
        post.setBody("<p>Treść wpisu</p>");
        post.setHtmlUrl("wpis");
        post.setHtmlDescription("Zajawka z panelu");
        post.setImageFilePath("wpis.jpg");
        post.setImageAlt("Fotel po praniu");
        post.setCreatedAt(java.time.LocalDateTime.now());
        post.setUpdatedAt(java.time.LocalDateTime.now());
        when(repository.findAll(org.mockito.ArgumentMatchers.any(Pageable.class))).thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(post)));
        var section=new NcleanHomeMostChoosed();
        section.setSectionBody("<p>Sekcja z panelu</p>");
        when(sections.findOneBySectionName("mostChosed")).thenReturn(section);
        when(offers.getAllOffers()).thenReturn(java.util.List.of(offer("pranie-tapicerki-meblowej","PRANIE TAPICERKI MEBLOWEJ"),offer("ozonowanie","OZONOWANIE")));

        // Bez strony usługi zostaje sekcja z panelu, a zdjęcia i opis usługi są na stronie głównej.
        String before=mvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(before.strip().endsWith("</html>") && before.contains("Sekcja z panelu") && before.contains("Opis PRANIE TAPICERKI MEBLOWEJ"));

        var furniture=page("pranie-tapicerki-meblowej-wroclaw","Meble");
        furniture.setPageBody("<div class=\"nclean-facts\"><a><span>Kanapa</span> <strong>od 120 zł</strong></a></div>");
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-meblowej-wroclaw")).thenReturn(furniture);
        String home=mvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(home.strip().endsWith("</html>"),"Strona główna urywa się");
        assertTrue(home.contains("alt=\"Fotel po praniu\"") && home.contains("Zajawka z panelu"));
        assertTrue(home.contains("Kanapa <strong>od 120 zł</strong>"));
        assertTrue(home.contains("href=\"/?usluga=meble#Kontakt\"") && home.contains("href=\""+FURNITURE+"\""),home);
        assertFalse(home.contains("Sekcja z panelu"));
        // Opis zostaje, bo za tę treść Google pokazuje stronę główną.
        assertTrue(home.contains("Opis PRANIE TAPICERKI MEBLOWEJ"));
        assertTrue(home.contains("Opis OZONOWANIE") && home.contains("id=\"ozonowanie\""));
        assertEquals(1,home.split("/uploads/mini/320/z0.jpg",-1).length-1);
        assertEquals(1,home.split("<h1",-1).length-1);
    }

    @Test void servicePageShowsExistingPhotosFromPanel() throws Exception {
        var furniture=page("pranie-tapicerki-meblowej-wroclaw","Meble");
        furniture.setPageBody("<div><section class=\"nclean-hero-inner\"><h1>x</h1></section><section><h2>Efekt przed i po – kanapa</h2></section><section id=\"dalej\"><h2>Dalej</h2></section></div>");
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-meblowej-wroclaw")).thenReturn(furniture);
        var offer=offer("pranie-tapicerki-meblowej","MEBLE");
        offer.setOffcanvasYoutubeUrl("abc123");
        when(offers.getAllOffers()).thenReturn(java.util.List.of(offer));
        assertFalse(mvc.perform(get(FURNITURE)).andReturn().getResponse().getContentAsString().contains("id=\"realizacje\""));
        when(files.has(org.mockito.ArgumentMatchers.anyString())).thenAnswer(call->!call.getArgument(0).equals("z3.jpg"));
        String html=mvc.perform(get(FURNITURE)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.indexOf("Efekt przed i po")<html.indexOf("id=\"realizacje\"") && html.indexOf("id=\"realizacje\"")<html.indexOf("id=\"dalej\""));
        assertFalse(html.contains("z3.jpg"));
        assertTrue(html.contains("Pokaż wszystkie zdjęcia (9)") && html.contains("https://www.youtube.com/watch?v=abc123"));
        assertTrue(html.contains("alt=\"Pranie tapicerki meblowej, realizacja 1\""));
        assertEquals(9,html.split("src=\"/uploads/mini/320/",-1).length-1);
        // Bez sekcji ze zdjęciami galeria trafia na koniec, a strona wczytuje się cała.
        furniture.setPageBody("<h1>x</h1><p id=\"dalej\">Dalej</p>");
        html=mvc.perform(get(FURNITURE)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.indexOf("id=\"dalej\"")<html.indexOf("id=\"realizacje\"") && html.strip().endsWith("</html>"));
        var district=page("pranie-tapicerki-gaj","Gaj");
        when(pages.getAdditionalPageByDocumentUrl("pranie-tapicerki-gaj")).thenReturn(district);
        assertTrue(mvc.perform(get("/wroclaw/pranie-tapicerki-gaj")).andReturn().getResponse().getContentAsString().strip().endsWith("</html>"));
    }
}
