package com.example.Ncleanblogapp;

import com.example.Ncleanblogapp.config.WebSecurityConfig;
import com.example.Ncleanblogapp.controllers.*;
import com.example.Ncleanblogapp.models.*;
import com.example.Ncleanblogapp.repositories.PostRepository;
import com.example.Ncleanblogapp.services.*;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.http.Cookie;
import java.net.InetSocketAddress;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.*;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc(print=org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint.NONE)
@WebMvcTest(properties={"nclean.crm.contacts=false","nclean.crm.site-enabled=true","nclean.crm.owner-id=7","nclean.crm.calendar=true"})
@ContextConfiguration(classes={WebSecurityConfig.class,ContactIntake.class,NcleanEmailController.class,AccountController.class,PostController.class,HomeController.class,NcleanPostsController.class,OfferController.class,NcleanAdditionalPagesController.class,NarkoClientsController.class,ExcelController.class,NcleanHomePageAdmin.class,CompanyController.class,OpinionsController.class,MyErrorController.class,FooterLinksAdvice.class,ThumbnailService.class})
class CrmBridgeTest {
    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;
    @MockitoBean NarcoHelperDataService helper;
    @MockitoBean NarcoModifyRequestService modify;
    @MockitoBean NarcoEmailRemoveRequestService removal;
    @MockitoBean org.springframework.jdbc.core.JdbcTemplate db;
    @MockitoBean FileService files;
    @MockitoBean PostService posts;
    @MockitoBean NcleanAdditionalPagesService pages;
    @MockitoBean NewsletterBodyService newsletter;
    @MockitoBean EmailNarcoClientsService clients;
    @MockitoBean MultiMailingService mailing;
    @MockitoBean EmailClientsService inquiries;
    @MockitoBean NcleanHomeMostChoosedService sections;
    @MockitoBean NcleanEmailService mail;
    @MockitoBean OfferService offers;
    @MockitoBean PostRepository repository;
    static HttpServer server;
    static final Cookie cookie = new Cookie("NCLEAN_CRM_SESSION","1234567890abcdefgh");

    @DynamicPropertySource static void setup(DynamicPropertyRegistry props) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/crm/internal/cms-session", exchange -> {
            if (("NCLEAN_CRM_SESSION="+cookie.getValue()).equals(exchange.getRequestHeaders().getFirst("Cookie")))
                exchange.getResponseHeaders().add("X-Nclean-Session","owner");
            exchange.sendResponseHeaders(204,-1);
            exchange.close();
        });
        server.start();
        props.add("nclean.crm.port", () -> server.getAddress().getPort());
    }
    @AfterAll static void stop() { if (server!=null) server.stop(0); }

    Account owner() {
        var a=new Account();
        a.setId(7L);
        a.setEmail("owner@example.invalid");
        var role=new Authority();
        role.setName("ROLE_ADMIN");
        a.getAuthorities().add(role);
        when(accounts.getById(7L)).thenReturn(Optional.of(a));
        when(accounts.findByEmail(a.getEmail())).thenReturn(Optional.of(a));
        when(posts.byAuthor(eq(7L),any())).thenReturn(Page.empty(PageRequest.of(0,50)));
        return a;
    }

    @org.junit.jupiter.api.BeforeEach void companyIsReadFromItsSection() { when(sections.company()).thenCallRealMethod(); when(sections.opinions()).thenCallRealMethod(); }
    @Test void onlyActiveOwnerCanBorrowSession() throws Exception {
        owner();
        var session=new MockHttpSession();
        mvc.perform(get("/posts/new").cookie(cookie)).andExpect(status().isOk()).andExpect(view().name("post_form"));
        mvc.perform(get("/panel-blog").session(session).cookie(cookie,new Cookie("other","never-forward")))
            .andExpect(status().isOk()).andExpect(view().name("user_posts"))
            .andExpect(content().string(containsString("/crm/more")));
        mvc.perform(get("/panel-blog").session(session)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/panel-blog").cookie(new Cookie(cookie.getName(),"expired0123456789")))
            .andExpect(status().is3xxRedirection());
        mvc.perform(get("/profile").cookie(cookie)).andExpect(status().is3xxRedirection());
        mvc.perform(post("/posts/3/delete").cookie(cookie)).andExpect(redirectedUrl("/login?error=sessionExpired"));
        mvc.perform(post("/posts/3/delete").cookie(cookie).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(redirectedUrl("/panel-blog"));
        verify(posts).delete(eq(3L),any());
    }
    @Test void revokedAdminCannotEnter() throws Exception {
        owner().getAuthorities().clear();
        mvc.perform(get("/panel-blog").cookie(cookie)).andExpect(status().isForbidden());
    }
    @Test void homepageRendersWithCalendarAndContact() throws Exception {
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(repository.findAll(any(Pageable.class))).thenReturn(Page.empty());
        var html=mvc.perform(get("/").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(containsString("/crm/js/nclean-calendar.js")))
            .andExpect(content().string(containsString("/send-email")))
            .andReturn().getResponse().getContentAsByteArray();
        java.nio.file.Files.write(java.nio.file.Path.of("target/home-calendar-test.html"),html);
        verifyNoInteractions(mail,accounts);
    }

    @Test void contactErrorsArePlainPolish() throws Exception {
        var answer=mvc.perform(post("/send-email").with(csrf()).param("name","").param("telephone","123")
            .param("email","ania").param("message"," ").param("offer","Pranie narożnika")
            .with(r->{r.setRemoteAddr("192.0.2.77");return r;})).andExpect(redirectedUrl("/#telephone")).andReturn();
        var errors=(org.springframework.validation.BindingResult)answer.getFlashMap().get("org.springframework.validation.BindingResult.ncleanEmail");
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of("Podaj imię lub nazwę firmy.","Podaj numer telefonu, np. 600 700 800.",
            "Sprawdź adres e-mail, np. jan@poczta.pl.","Napisz krótko, co mamy wyczyścić."),
            new java.util.HashSet<>(errors.getFieldErrors().stream().map(e->e.getDefaultMessage()).toList()));
        org.junit.jupiter.api.Assertions.assertEquals(4,errors.getErrorCount());
        verifyNoInteractions(mail);
    }

    @Test void quoteWindowAnswersWithoutReloadingThePage() throws Exception {
        java.util.function.Function<String,org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder> quote=telephone->
            inquiry(telephone).header("X-Nclean","1").header("Sec-Fetch-Site","same-origin").with(r->{r.setRemoteAddr("192.0.2.79");return r;});
        mvc.perform(quote.apply("600 700 800")).andExpect(status().isOk()).andExpect(content().json("{\"ok\":true}"));
        mvc.perform(quote.apply("123")).andExpect(status().is(422))
            .andExpect(content().json("{\"fields\":{\"telephone\":\"Podaj numer telefonu, np. 600 700 800.\"}}"));
        doThrow(new IllegalStateException("QA")).when(mail).sendNow(any());
        mvc.perform(quote.apply("600 700 800")).andExpect(status().is(503)).andExpect(content().string(containsString("zadzwoń")));
        verify(mail,times(2)).sendNow(any());
    }

    @Test void inquiryNeedsAPhoneNumberButNotAnEmail() throws Exception {
        String[] without={null,""," "};
        for(int i=0;i<without.length;i++) {
            var form=post("/send-email").with(csrf()).param("name","Anna").param("telephone","600 700 800").param("message","Fotel");
            if(without[i]!=null) form.param("email",without[i]);
            mvc.perform(form.with(r->{r.setRemoteAddr("192.0.2.78");return r;}))
                .andExpect(redirectedUrl("/#Wyslane")).andExpect(flash().attribute("contactSaved",true));
        }
        verify(mail,times(3)).sendNow(argThat(form->form.getEmail().isEmpty()));
        mvc.perform(inquiry("").param("email","ania").with(csrf()).with(r->{r.setRemoteAddr("192.0.2.78");return r;}))
            .andExpect(redirectedUrl("/#telephone"));
        verifyNoMoreInteractions(mail);
    }

    @Test void throttleContactWithoutSendingMail() throws Exception {
        for(int i=0;i<5;i++)
            mvc.perform(post("/send-email").with(csrf())
                .param("name","Test 1").param("telephone","600000001")
                .param("email","test@example.invalid").param("message","Kanapa 2-osobowa, cena?"))
                .andExpect(redirectedUrl("/#Wyslane"));
        mvc.perform(post("/send-email").header("X-Forwarded-For","192.0.2.3"))
            .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After","60"));
        verify(mail,times(5)).sendNow(any());
    }

    @Test void formOpenedInTheMorningStillArrivesInTheEvening() throws Exception {
        // Bez klucza z sesji, bo sesja wygasła. Liczy się, skąd przeglądarka wysłała formularz.
        for (String[] own : new String[][]{{"Sec-Fetch-Site","same-origin"},{"Origin","http://localhost"}})
            mvc.perform(inquiry().header(own[0],own[1]).with(r->{r.setRemoteAddr("192.0.2.80");return r;}))
                .andExpect(redirectedUrl("/#Wyslane")).andExpect(flash().attribute("contactSaved",true));
        verify(mail,times(2)).sendNow(any());
        for (String[] strange : new String[][]{{"Sec-Fetch-Site","cross-site"},{"Sec-Fetch-Site","same-site"},{"Sec-Fetch-Site","none"},
                {"Origin","https://obca.example"},{"Origin","null"},{"Origin","http://localhost.obca.example"},{"Origin","::"},{"Referer","http://localhost/"}})
            mvc.perform(inquiry().header(strange[0],strange[1]).with(r->{r.setRemoteAddr("192.0.2."+(81+(int)(System.nanoTime()%100)));return r;}))
                .andExpect(status().is4xxClientError());
        verifyNoMoreInteractions(mail);
        // Panel właściciela dalej wymaga klucza, nawet z własnej strony.
        owner();
        mvc.perform(post("/posts/3/delete").cookie(cookie).header("Sec-Fetch-Site","same-origin")).andExpect(redirectedUrl("/login?error=sessionExpired"));
        verify(posts,never()).delete(any(),any());
    }

    static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder inquiry() { return inquiry("600000001"); }

    static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder inquiry(String telephone) {
        return post("/send-email").param("name","Anna").param("telephone",telephone).param("email","a@example.invalid").param("message","Fotel");
    }

    @Test void zeroCharacterIsRefusedNotCrashed() throws Exception {
        mvc.perform(inquiry().param("offer","kanapa\0").with(csrf()).with(r->{r.setRemoteAddr("192.0.2.47");return r;}))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(mail);
    }

    @Test void pastedPhoneNumberIsAcceptedAndAnIncompleteOneIsNot() throws Exception {
        int guest=100;
        for(String good:java.util.List.of("600700800","600.700.800","+48 600-700-800","0048 600 700 800","48600700800","(+48) 600/700/800",
                "600\u00a0700\u00a0800","\u202a+48 600 700 800\u202c","600\u2013700\u2013800","+49 170 1234567")) {
            String address="192.0.2."+guest++;
            mvc.perform(inquiry(good).with(csrf()).with(r->{r.setRemoteAddr(address);return r;})).andExpect(flash().attribute("contactSaved",true));
        }
        verify(mail,times(10)).sendNow(argThat(form->form.getTelephone().matches("[-+0-9 ()./]{9,30}")));
        clearInvocations(mail);
        for(String bad:java.util.List.of("60070080","+48 600 700 80","6007008001","600 700 800 w. 2","telefon","")) {
            String address="192.0.2."+guest++;
            mvc.perform(inquiry(bad).with(csrf()).with(r->{r.setRemoteAddr(address);return r;}))
                .andExpect(flash().attribute("contactSaved",org.hamcrest.Matchers.nullValue()));
        }
        verifyNoInteractions(mail);
    }

    @Test void hugeTextInsteadOfAPhoneNumberIsRefusedAtOnce() {
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10),()->
            mvc.perform(inquiry("(".repeat(200_000)).with(csrf()).with(r->{r.setRemoteAddr("192.0.2.47");return r;}))
                .andExpect(flash().attribute("contactSaved",org.hamcrest.Matchers.nullValue())));
        verifyNoInteractions(mail);
    }

    @Test void mailingListWithoutAConsentIsRefusedInsteadOfFailing() throws Exception {
        mvc.perform(post("/mail/api/polo-send-email").contentType("application/json")
            .content("{\"name\":\"Jan\",\"email\":\"a@example.invalid\",\"telephone\":\"600700800\"}")
            .with(r->{r.setRemoteAddr("192.0.2.46");return r;})).andExpect(status().isBadRequest());
    }

    @Test void everyMailingAddressHasALimit() throws Exception {
        for(int i=0;i<5;i++)
            mvc.perform(post("/mail/api/polo-user-data-delete-confirmation").contentType("application/json").content("{\"authCode\":\"12345"+i+"\"}")
                .with(r->{r.setRemoteAddr("192.0.2.48");return r;})).andExpect(status().isOk());
        mvc.perform(post("/mail/api/polo-user-data-change-authorization").contentType("application/json").content("{}")
            .with(r->{r.setRemoteAddr("192.0.2.48");return r;})).andExpect(status().isTooManyRequests());
    }

    @Test void strangePageOfThePublicListIsNotAnError() throws Exception {
        when(repository.findAll(any(Pageable.class))).thenReturn(Page.empty());
        mvc.perform(get("/api/nclean-posts?page=0&size=100000&sort=haslo")).andExpect(status().isOk());
        verify(repository).findAll(PageRequest.of(0,50,Sort.by("id")));
        mvc.perform(get("/api/nclean-posts?page=2&size=3&sort=title,desc")).andExpect(status().isOk());
        verify(repository).findAll(PageRequest.of(1,3,Sort.by("title").descending()));
    }

    @Test void polishAuthorNameIsAcceptedAndBadOneKeepsTheText() throws Exception {
        var saved=owner();
        var me=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(saved.getEmail());
        mvc.perform(post("/user/7").with(me).with(csrf()).param("firstName","Łukasz").param("lastName","Żak-Wójcik").param("accountBio","<p>O mnie</p>"))
            .andExpect(redirectedUrl("/profile"));
        verify(accounts).updateProfile(saved);
        org.junit.jupiter.api.Assertions.assertEquals("Łukasz",saved.getFirstName());
        mvc.perform(post("/user/7").with(me).with(csrf()).param("firstName","A1").param("lastName","").param("accountBio","<p>Długi tekst</p>"))
            .andExpect(status().isOk()).andExpect(view().name("profile_edit"))
            .andExpect(content().string(containsString("Wpisz same litery"))).andExpect(content().string(containsString("Długi tekst")));
        verify(accounts,times(1)).updateProfile(any());
    }

    @Test void bulkMailRequiresAdminAndCsrf() throws Exception {
        var admin=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");
        var csrf=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf();
        mvc.perform(post("/narko-mailing").with(admin)).andExpect(redirectedUrl("/login?error=sessionExpired"));
        mvc.perform(post("/narko-mailing").with(csrf)).andExpect(status().is3xxRedirection());
        for (String role : java.util.List.of("USER","CRM_BLOG"))
            mvc.perform(post("/narko-mailing").with(csrf)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("editor").roles(role)))
                .andExpect(redirectedUrl("/error"));
        verifyNoInteractions(mail,mailing);
    }

    static Post entry(long id, String title) {
        var post=new Post();
        post.setId(id);
        post.setTitle(title);
        post.setBody("<p>Treść</p>");
        post.setHtmlUrl("wpis-"+id);
        post.setImages(java.util.List.of("galeria.jpg"));
        post.setCreatedAt(java.time.LocalDateTime.of(2026,5,4,3,2));
        post.setUpdatedAt(post.getCreatedAt());
        return post;
    }

    @Test void deleteFormNamesItsOwnPost() throws Exception {
        owner();
        when(posts.byAuthor(eq(7L),any())).thenReturn(new PageImpl<>(java.util.List.of(entry(11,"Kanapa"),entry(12,"Fotel"))));
        var html=mvc.perform(get("/panel-blog").cookie(cookie)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        for (String row : new String[]{"11/delete|Kanapa","12/delete|Fotel"}) {
            String[] part=row.split("\\|");
            int form=html.indexOf("action=\"/posts/"+part[0]+"\"");
            Assertions.assertTrue(form>0 && html.substring(form,html.indexOf("</form>",form)).contains(part[1]),row);
        }
        Assertions.assertFalse(html.contains("data-bs-target=\"#exampleModal\""));
    }

    @Test void postFormTakesOnlyItsFieldsAndKeepsTextAfterError() throws Exception {
        owner();
        var typed=org.mockito.ArgumentCaptor.forClass(Post.class);
        when(posts.create(typed.capture(),any(),any(),any())).thenThrow(new FormRejected("Dodaj zdjęcie główne."));
        mvc.perform(multipart("/posts/new").cookie(cookie).with(csrf()).param("title","Moja kanapa").param("body","<p>Długi tekst</p>")
            .param("htmlDescription","  ").param("id","5").param("htmlUrl","cudzy-adres").param("account","1").param("published","false"))
            .andExpect(status().isOk()).andExpect(view().name("post_form"))
            .andExpect(content().string(containsString("Dodaj zdjęcie główne.")))
            .andExpect(content().string(containsString(">Moja kanapa</textarea>"))).andExpect(content().string(containsString("Długi tekst")));
        var form=typed.getValue();
        Assertions.assertTrue(form.getId()==null && form.getHtmlUrl()==null && form.getAccount()==null && form.isPublished());
        Assertions.assertNull(form.getHtmlDescription());
        mvc.perform(multipart("/posts/new").cookie(cookie).with(csrf()).param("title"," ").param("body","<p>Długi tekst</p>"))
            .andExpect(view().name("post_form")).andExpect(content().string(containsString("Pole tytuł nie może być puste!")))
            .andExpect(content().string(containsString("Długi tekst")));
        verify(posts,times(1)).create(any(),any(),any(),any());
    }

    @Test void panelLooksLikeTheSiteAndLoadsTheEditorOnlyForWriting() throws Exception {
        owner();
        when(posts.byAuthor(eq(7L),any())).thenReturn(new PageImpl<>(java.util.List.of(entry(11,"Kanapa"))));
        // Edytor bierze wygląd tekstu z arkuszy oznaczonych data-wyglad, a site.css jest ten sam co na stronie dla klienta.
        for (String path : new String[]{"/panel-blog","/posts/new"}) {
            var html=mvc.perform(get(path).cookie(cookie)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            for (String sheet : new String[]{"site","panel"}) Assertions.assertTrue(java.util.regex.Pattern.compile("<link [^>]*data-wyglad[^>]*/css/"+sheet+"[.-]").matcher(html).find()
                || java.util.regex.Pattern.compile("<link [^>]*/css/"+sheet+"[.-][^>]*data-wyglad").matcher(html).find(),path+" "+sheet);
            Assertions.assertTrue(html.contains("aria-label=\"Panel strony\""));
            Assertions.assertEquals(path.equals("/posts/new"),html.contains("tinymce"),path);
            Assertions.assertEquals(path.equals("/posts/new"),html.contains("/js/edytor"),path);
        }
    }

    @Test void editShowsPhotosAndSendsRemovedOnesUnchanged() throws Exception {
        owner();
        when(posts.own(eq(11L),any())).thenReturn(entry(11,"Kanapa"));
        mvc.perform(get("/posts/11/edit").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(containsString("action=\"/posts/11\""))).andExpect(content().string(containsString("value=\"galeria.jpg\"")));
        mvc.perform(multipart("/posts/11").cookie(cookie).with(csrf()).param("title","Kanapa").param("body","<p>Treść</p>").param("removePhotos","a,b.jpg"))
            .andExpect(redirectedUrl("/posts/11"));
        verify(posts).update(eq(11L),any(),any(),any(),eq(java.util.List.of("a,b.jpg")),any());
        when(posts.own(eq(12L),any())).thenThrow(new com.example.Ncleanblogapp.errors.UnauthorizedException());
        when(posts.own(eq(13L),any())).thenThrow(new com.example.Ncleanblogapp.errors.NotFoundException());
        mvc.perform(get("/posts/12/edit").cookie(cookie)).andExpect(status().isForbidden());
        mvc.perform(get("/posts/13/edit").cookie(cookie)).andExpect(status().isNotFound());
        mvc.perform(post("/posts1/11").cookie(cookie).with(csrf())).andExpect(status().isNotFound());
    }

    @Test void tooLargePhotosAreNotReportedAsExpiredSession() throws Exception {
        owner();
        // Tomcat odrzuca za duży formularz w całości, razem z polem _csrf.
        mvc.perform(multipart("/posts/new").cookie(cookie).requestAttr("org.apache.catalina.parameter_parse_failed","TOO_LARGE"))
            .andExpect(status().is(413));
        mvc.perform(multipart("/posts/new").cookie(cookie)).andExpect(redirectedUrl("/login?error=sessionExpired"));
        for (String[] page : new String[][]{{"413","15 MB"},{"403","Nie masz tu dostępu"},{"404","Nie ma takiej strony"}})
            mvc.perform(get("/error").requestAttr(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE,Integer.valueOf(page[0])))
                .andExpect(content().string(containsString(page[1])));
    }

    @Test void pageFormKeepsTextAfterErrorAndStaysOpenAfterSaving() throws Exception {
        owner();
        var saved=new NcleanAdditionalPages();
        saved.setId(9L);
        saved.setDocumentUrl("adres");
        when(pages.getAdditionalPageById(9L)).thenReturn(saved);
        when(pages.createNewNcleanAdditionalPage(any())).thenThrow(new FormRejected("Adres zajęty.")).thenReturn(saved);
        doThrow(new FormRejected("Adres zajęty.")).doNothing().when(pages).newUpdateNcleanAdditionalPage(eq(9L),any());
        for (String path : new String[]{"new","edit/9"}) {
            var form=multipart("/manage/nclean/sites/"+path).cookie(cookie).with(csrf()).param("documentTitle","Tytuł").param("documentDescription","Opis")
                .param("documentKeywords","x").param("documentUrl","adres").param("pageBody","<p>Długa podstrona</p>");
            mvc.perform(form).andExpect(status().isOk()).andExpect(content().string(containsString("Adres zajęty.")))
                .andExpect(content().string(containsString("Długa podstrona"))).andExpect(content().string(containsString("action=\"/manage/nclean/sites/"+path+"\"")));
            mvc.perform(form).andExpect(redirectedUrl("/manage/nclean/sites/edit/9"));
        }
    }

    Offer service(String option) {
        var offer=new Offer();
        offer.setId(8L);
        offer.setOfferHeader("Pranie krzeseł");
        offer.setOffcanvasOption(option);
        when(offers.getOfferById(8L)).thenReturn(offer);
        return offer;
    }

    @Test void serviceFormKeepsTextAndCommasStayInOneStep() throws Exception {
        owner();
        service("pranie-krzeseł");
        var typed=org.mockito.ArgumentCaptor.forClass(Offer.class);
        when(offers.create(typed.capture(),any(),any())).thenThrow(new FormRejected("Zdjęcie jest złe."));
        when(offers.update(eq(8L),typed.capture(),eq(true),eq(true),any(),any(),any())).thenThrow(new FormRejected("Zdjęcie jest złe."));
        for (String path : new String[]{"new","edit/8"})
            mvc.perform(multipart("/manage/nclean/"+path).cookie(cookie).with(csrf()).param("window","true").param("prices","true").param("offerHeader","Pranie krzeseł")
                .param("offcanvasHowWeClean","Odkurzanie, odplamianie, pranie").param("id","5").param("imgRel","/uploads/obce.jpg").param("offcanvasOption","obcy")
                .param("offerqa[0].question","Ile schnie?").param("offerqa[0].answer","Zwykle 4 godziny").param("price[0].itemName","Krzesło").param("price[0].itemPrice","20 zł"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Zdjęcie jest złe."))).andExpect(content().string(containsString("action=\"/manage/nclean/"+path+"\"")))
                .andExpect(content().string(containsString(">Odkurzanie, odplamianie, pranie</textarea>"))).andExpect(content().string(containsString("name=\"offerqa[0].answer\"")))
                .andExpect(content().string(containsString("Zwykle 4 godziny"))).andExpect(content().string(containsString("name=\"price[0].itemPrice\"")));
        for (var form : typed.getAllValues()) {
            Assertions.assertEquals(java.util.List.of("Odkurzanie, odplamianie, pranie"),form.getOffcanvasHowWeClean());
            Assertions.assertTrue(form.getId()==null && form.getImgRel().isEmpty() && form.getOffcanvasOption()==null);
        }
        mvc.perform(multipart("/manage/nclean/new").cookie(cookie).with(csrf()).param("offcanvasHowWeClean","Raz, dwa","Trzy").param("offerHeader","x"));
        Assertions.assertEquals(java.util.List.of("Raz, dwa","Trzy"),typed.getValue().getOffcanvasHowWeClean());
    }

    @Test void serviceWithItsOwnPageKeepsItsTextHereAndItsPricesThere() throws Exception {
        owner();
        service("pranie-krzeseł");
        mvc.perform(get("/manage/nclean/edit/8").cookie(cookie)).andExpect(content().string(containsString("name=\"window\"")))
            .andExpect(content().string(containsString("name=\"price[#].itemPrice\"")));
        var offer=service("pranie-tapicerki-meblowej");
        var page=new NcleanAdditionalPages();
        page.setId(9L);
        page.setDocumentUrl("pranie-tapicerki-meblowej-wroclaw");
        when(pages.getAdditionalPageByDocumentUrl(page.getDocumentUrl())).thenReturn(page);
        when(offers.getAllOffers()).thenReturn(java.util.List.of(offer));
        for (String path : new String[]{"/manage/nclean","/manage/nclean/edit/8"})
            mvc.perform(get(path).cookie(cookie)).andExpect(content().string(containsString("href=\"/manage/nclean/sites/edit/9\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("name=\"price")))); // ani cen, ani zgody na ich zmianę
        mvc.perform(get("/manage/nclean/edit/8").cookie(cookie)).andExpect(content().string(containsString("name=\"window\"")))
            .andExpect(content().string(containsString("name=\"offerDescription\""))).andExpect(content().string(containsString("name=\"offerqa[#].answer\"")))
            .andExpect(content().string(containsString("formaction=\"/manage/nclean/preview/8\"")));
        mvc.perform(multipart("/manage/nclean/edit/8").cookie(cookie).with(csrf()).param("offerHeader","Pranie mebli").param("removePhotos","/uploads/a,b.jpg"))
            .andExpect(redirectedUrl("/manage/nclean/edit/8"));
        verify(offers).update(eq(8L),any(),eq(false),eq(false),any(),any(),eq(java.util.List.of("/uploads/a,b.jpg")));
    }

    @Test void previewShowsTypedTextAndSavesNothing() throws Exception {
        owner();
        var shown=service("podglad");
        shown.setOfferDescription("Opis <b>bez kodu</b>");
        when(offers.preview(eq(8L),any())).thenReturn(shown);
        when(offers.preview(isNull(),any())).thenThrow(new FormRejected("Wpisz nazwę usługi."));
        mvc.perform(multipart("/manage/nclean/preview/8").cookie(cookie).with(csrf()).param("offerHeader","Pranie krzeseł")).andExpect(status().isOk())
            .andExpect(content().string(containsString("Opis &lt;b&gt;bez kodu"))).andExpect(content().string(containsString("id=\"podglad\"")))
            .andExpect(content().string(containsString("Pranie krzeseł"))).andExpect(content().string(org.hamcrest.Matchers.not(containsString("<script"))));
        mvc.perform(multipart("/manage/nclean/preview").cookie(cookie).with(csrf())).andExpect(status().isOk())
            .andExpect(content().string(containsString("Wpisz nazwę usługi.")));
        verify(offers,times(2)).preview(any(),any());
        verifyNoMoreInteractions(offers);
    }

    @Test void loginReturnsOnlyToPanelScreens() throws Exception {
        for (String path : new String[]{"/brak-obrazka.png","/sciezka","/posts/new"}) {
            var session=new MockHttpSession();
            mvc.perform(get(path).session(session));
            var wanted=(org.springframework.security.web.savedrequest.SavedRequest)session.getAttribute("SPRING_SECURITY_SAVED_REQUEST");
            if (path.equals("/posts/new")) Assertions.assertTrue(wanted.getRedirectUrl().endsWith("/posts/new"),wanted.getRedirectUrl());
            else Assertions.assertNull(wanted,path);
        }
    }

    @Test void removalRequiresAuthorizedPostAndCsrf() throws Exception {
        var admin=user("owner").roles("ADMIN");
        for (String path : java.util.List.of("/manage/nclean/delete/7","/manage/nclean/sites/delete/7","/narko-clients/delete/7")) {
            mvc.perform(get(path).with(admin)).andExpect(status().isMethodNotAllowed());
            mvc.perform(post(path).with(admin)).andExpect(redirectedUrl("/login?error=sessionExpired"));
            mvc.perform(post(path).with(csrf())).andExpect(status().is3xxRedirection());
            mvc.perform(post(path).with(user("editor").roles("USER")).with(csrf())).andExpect(redirectedUrl("/error"));
            mvc.perform(post(path).with(user("writer").roles("CRM_BLOG")).with(csrf())).andExpect(redirectedUrl("/error"));
        }
        verifyNoInteractions(offers,pages,clients);
        mvc.perform(post("/manage/nclean/delete/7").with(admin).with(csrf())).andExpect(redirectedUrl("/manage/nclean"));
        mvc.perform(post("/manage/nclean/sites/delete/7").with(admin).with(csrf())).andExpect(redirectedUrl("/manage/nclean/sites"));
        mvc.perform(post("/narko-clients/delete/7").with(admin).with(csrf())).andExpect(redirectedUrl("/manage/narco-clients"));
        verify(offers).deleteOffer(7L);
        verify(pages).deleteNcleanAdditionalPage(7L);
        verify(clients).deleteEmailClient(7L);
    }

    @Test void ownerFillsInAndTurnsOnTheCompanyDetails() throws Exception {
        owner();
        String path="/manage/nclean/company";
        mvc.perform(get(path)).andExpect(status().is3xxRedirection());
        mvc.perform(get(path).cookie(cookie)).andExpect(status().isOk()).andExpect(content().string(containsString("Włącz je przed publikacją")));
        mvc.perform(post(path).cookie(cookie).param("showNip","true")).andExpect(status().is3xxRedirection());
        verify(sections,never()).saveCompany(any());
        doCallRealMethod().when(sections).saveCompany(any());
        // Pomyłka: wpisany tekst zostaje, a powód jest po polsku.
        for (var wrong : java.util.Map.of("nip","1234563219","city","Wrocław").entrySet())
            mvc.perform(post(path).cookie(cookie).with(csrf()).param("name","PRZYKŁAD Jan Testowy").param(wrong.getKey(),wrong.getValue()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("PRZYKŁAD Jan Testowy"))).andExpect(content().string(containsString("alert-danger\" role")));
        mvc.perform(post(path).cookie(cookie).with(csrf()).param("showAddress","true"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Najpierw wpisz ulicę")));
        doNothing().when(sections).saveCompany(any());
        mvc.perform(post(path).cookie(cookie).with(csrf()).param("name"," PRZYKŁAD  Jan Testowy ").param("nip","123-456-32-18").param("showNip","true"))
            .andExpect(redirectedUrl(path));
        verify(sections).saveCompany(new CompanyDetails("PRZYKŁAD Jan Testowy","","","1234563218",false,false,true));
    }

    @Test void ownerAddsAndRemovesOpinionsWithoutLosingTypedText() throws Exception {
        owner();
        String path="/manage/nclean/opinions", fake="<script>alert(1)</script>";
        mvc.perform(get(path)).andExpect(status().is3xxRedirection());
        String id=com.example.Ncleanblogapp.services.Opinions.first().get(0).getId();
        mvc.perform(get(path).cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(containsString("name=\"id\" value=\""+id+"\"")))
            .andExpect(content().string(containsString("action=\"/manage/nclean/opinions/delete?id="+id+"\"")));
        mvc.perform(post(path).cookie(cookie).param("author","Ala")).andExpect(status().is3xxRedirection());
        verify(sections,never()).saveOpinion(any(),any());
        doCallRealMethod().when(sections).saveOpinion(any(),any());
        mvc.perform(post(path).cookie(cookie).with(csrf()).param("author","Ala").param("description",fake).param("link","https://example.org"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Wklej link do tej opinii")))
            .andExpect(content().string(containsString("&lt;script&gt;alert(1)"))).andExpect(content().string(not(containsString(fake))));
        doNothing().when(sections).saveOpinion(any(),any());
        mvc.perform(post(path).cookie(cookie).with(csrf()).param("author","Ala").param("description","Polecam").param("link","https://g.co/kgs/x"))
            .andExpect(redirectedUrl(path));
        mvc.perform(post(path+"/delete").cookie(cookie).with(csrf()).param("id",id)).andExpect(redirectedUrl(path));
        verify(sections).deleteOpinion(id);
    }

    @Test void siteSessionIsScopedAndFormsMatchTheirRows() throws Exception {
        owner();
        var offer=new Offer();
        offer.setId(8L);
        when(offers.getAllOffers()).thenReturn(java.util.List.of(offer));
        var page=new NcleanAdditionalPages();
        page.setId(9L);
        when(pages.all()).thenReturn(java.util.List.of(page));
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(clients.subscribers()).thenReturn(java.util.List.of(person(10L,"Ala","ala@example.invalid")));
        mvc.perform(get("/panel-blog").cookie(cookie)).andExpect(content().string(containsString("/manage/nclean/sites")));
        mvc.perform(get("/manage/nclean").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(containsString("action=\"/manage/nclean/delete/8\"")))
            .andExpect(content().string(containsString("name=\"_csrf\"")));
        mvc.perform(get("/manage/nclean/sites").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(containsString("action=\"/manage/nclean/sites/delete/9\"")));
        mvc.perform(get("/manage/nclean/homepage/sections").cookie(cookie)).andExpect(status().isOk());
        mvc.perform(post("/manage/nclean/homepage/sections").cookie(cookie).with(csrf()).param("sectionBody","<p>Tekst</p>"))
            .andExpect(redirectedUrl("/manage/nclean/homepage/sections"));
        verify(sections).updateNcleanHomeSection("mostChosed","<p>Tekst</p>");
        mvc.perform(get("/user/posts/x").cookie(cookie)).andExpect(redirectedUrl("/panel-blog"));
        mvc.perform(get("/manage/narco-clients").with(user("owner@example.invalid").roles("ADMIN")))
            .andExpect(content().string(containsString("action=\"/narko-clients/delete/10?page=1&amp;q=\"")));
        mvc.perform(post("/manage/nclean/delete/8").cookie(cookie).with(csrf())).andExpect(redirectedUrl("/manage/nclean"));
        verify(offers).deleteOffer(8L);
        for(String path : java.util.List.of("/profile","/profile/manage","/user/7"))
            mvc.perform(get(path).cookie(cookie)).andExpect(redirectedUrl("/login"));
    }

    static Subscriber person(long id, String name, String email) {
        return new Subscriber(id,name,email,"600000001",true,java.time.LocalDateTime.of(2026,5,4,3,2));
    }

    @Test void ownerKeepsTheNewsletterAfterCrmLogin() throws Exception {
        owner();
        when(clients.subscribers()).thenReturn(java.util.List.of(person(10L,"Łucja <b>","lucja@example.invalid"),person(11L,"Ola","ola@example.invalid"),
            new Subscriber(12L,"Ewa","ewa@example.invalid",null,false,null)));
        when(mailing.recipients()).thenReturn(java.util.List.of("lucja@example.invalid","ola@example.invalid"));
        mvc.perform(get("/panel-blog").cookie(cookie)).andExpect(content().string(containsString("href=\"/manage/narco-clients\"")));
        mvc.perform(get("/manage/narco-clients").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(allOf(containsString("3 osoby"),containsString("Łucja &lt;b&gt;"),containsString("600 000 001"),
                containsString("Zgoda z 04.05.2026"),containsString("Bez zgody, nie dostaje wiadomości."),containsString("/export-to-excel-polo"))));
        mvc.perform(get("/manage/narco-clients").param("q","lucja").cookie(cookie))
            .andExpect(content().string(allOf(containsString("lucja@example.invalid"),not(containsString("ola@example.invalid")),containsString("page=1&amp;q=lucja"))));
        mvc.perform(get("/manage/narco-clients").param("q","nikt").cookie(cookie)).andExpect(content().string(containsString("Nie ma takiej osoby.")));
        mvc.perform(post("/narko-clients/delete/10").param("q","łu").param("page","2").cookie(cookie).with(csrf()))
            .andExpect(redirectedUrl("/manage/narco-clients?q=%C5%82u&page=2"));
        verify(clients).deleteEmailClient(10L);

        var saved=new NewsletterBody();
        saved.setTitle("Witaj w ekipie");
        saved.setBody("<p>Kod: START</p>");
        when(newsletter.current()).thenReturn(Optional.of(saved));
        mvc.perform(get("/narko-newsletter").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(allOf(containsString("value=\"Witaj w ekipie\""),containsString("&lt;p&gt;Kod: START&lt;/p&gt;"))));
        mvc.perform(post("/narko-newsletter").param("id","99").param("title"," Cześć ").param("body","<p>Kod: LATO</p>").cookie(cookie).with(csrf()))
            .andExpect(redirectedUrl("/narko-newsletter"));
        verify(newsletter).save("Cześć","<p>Kod: LATO</p>");
        mvc.perform(post("/narko-newsletter").param("title","Cześć").param("body","<p>&nbsp;</p>").cookie(cookie).with(csrf()))
            .andExpect(content().string(allOf(containsString("Wpisz treść wiadomości."),containsString("value=\"Cześć\""))));

        when(mailing.executeMail(any())).thenReturn(new MultiMailingService.Sent(2,2,false),new MultiMailingService.Sent(2,0,false));
        mvc.perform(get("/narko-mailing").cookie(cookie)).andExpect(content().string(containsString("Wyślij do 2 osób")));
        mvc.perform(post("/narko-mailing").param("title","").param("body","<p>Tekst</p>").cookie(cookie).with(csrf()))
            .andExpect(content().string(containsString("Wpisz tytuł wiadomości.")));
        verify(mailing,never()).executeMail(any());
        mvc.perform(post("/narko-mailing").param("title","Nowość").param("body","<p>Tekst</p>").cookie(cookie).with(csrf()))
            .andExpect(redirectedUrl("/manage/narco-clients")).andExpect(flash().attribute("success","Wysłane do 2 osób."));
        mvc.perform(post("/narko-mailing").param("title","Nowość").param("body","<p>Tekst</p>").cookie(cookie).with(csrf()))
            .andExpect(status().isOk()).andExpect(content().string(allOf(containsString("nikt nie dostał wiadomości"),containsString("value=\"Nowość\""))));
        for (String path : java.util.List.of("/export-to-excel","/export-to-excel-polo"))
            mvc.perform(get(path).cookie(cookie)).andExpect(status().isOk()).andExpect(header().string("Content-Disposition",containsString(".xlsx")));
        mvc.perform(get("/profile/manage").with(user("owner@example.invalid").roles("ADMIN"))).andExpect(redirectedUrl("/manage/narco-clients"));
    }

    @Test void contactApiAcceptsNormalPunctuationAndRejectsEmptyMessages() throws Exception {
        String body = """
            {"name":"Anna K.","telephone":"+48 600 000 002","email":"a@example.invalid","message":"Cena za 2 fotele?"}
            """;
        mvc.perform(post("/mail/api/nclean-send-email").contentType("application/json").content(body)
            .with(r->{r.setRemoteAddr("192.0.2.44");return r;})).andExpect(status().isOk());
        mvc.perform(post("/mail/api/nclean-send-email").contentType("application/json").content(body.replace("Cena za 2 fotele?"," "))
            .with(r->{r.setRemoteAddr("192.0.2.44");return r;})).andExpect(status().isBadRequest());
        verify(mail).sendNow(any());
        verifyNoInteractions(db);
    }

    @Test void failedMessageCannotProduceSuccess() throws Exception {
        doThrow(new org.springframework.mail.MailSendException("brak")).when(mail).sendNow(any());
        mvc.perform(post("/send-email").with(csrf()).with(r->{r.setRemoteAddr("192.0.2.45");return r;})
            .param("name","Anna").param("telephone","600000001").param("email","a@example.invalid")
            .param("message","Fotel")).andExpect(redirectedUrl("/#Kontakt")).andExpect(flash().attributeExists("contactError","ncleanEmail"))
            .andExpect(flash().attributeCount(2));
    }

    @Test void inquiryCarriesSourceAndBadSourceNeverBlocksIt() throws Exception {
        for (String origin : new String[]{"GOOGLE_ADS~/blog", "<script>", ""}) {
            var saved=mock(org.springframework.jdbc.core.JdbcTemplate.class);
            var form=new NcleanEmail();
            form.setName("Anna"); form.setTelephone("600000001"); form.setEmail("a@example.invalid");
            form.setMessage("Fotel"); form.setOrigin(origin);
            new ContactIntake(saved,mail,true).receive(form);
            verify(saved).update(contains("origin"),any(),eq("Anna"),eq("600000001"),eq("a@example.invalid"),eq(""),eq("Fotel"),
                eq(origin.startsWith("GOOGLE")?origin:""));
        }
        mvc.perform(post("/send-email").with(csrf()).with(r->{r.setRemoteAddr("192.0.2.46");return r;})
            .param("name","Anna").param("telephone","600000001").param("email","a@example.invalid")
            .param("message","Fotel").param("origin","x".repeat(3000)))
            .andExpect(flash().attribute("contactSaved",true));
    }
}
