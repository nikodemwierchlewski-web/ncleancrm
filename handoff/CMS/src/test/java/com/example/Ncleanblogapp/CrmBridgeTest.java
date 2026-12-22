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
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.*;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc(print=org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
@WebMvcTest(properties={"nclean.crm.contacts=false","nclean.crm.site-enabled=true","nclean.crm.owner-id=7","nclean.crm.calendar=true"})
@ContextConfiguration(classes={WebSecurityConfig.class,ContactIntake.class,NcleanEmailController.class,AccountController.class,PostController.class,HomeController.class,OfferController.class,NcleanAdditionalPagesController.class,NarkoClientsController.class,NcleanHomePageAdmin.class})
class CrmBridgeTest {
    @Autowired MockMvc mvc;
    @MockBean AccountService accounts;
    @MockBean NarcoHelperDataService helper;
    @MockBean NarcoModifyRequestService modify;
    @MockBean NarcoEmailRemoveRequestService removal;
    @MockBean org.springframework.jdbc.core.JdbcTemplate db;
    @MockBean FileService files;
    @MockBean PostService posts;
    @MockBean NcleanAdditionalPagesService pages;
    @MockBean NewsletterBodyService newsletter;
    @MockBean EmailNarcoClientsService clients;
    @MockBean NcleanHomeMostChoosedService sections;
    @MockBean NcleanEmailService mail;
    @MockBean OfferService offers;
    @MockBean PostRepository repository;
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
        when(posts.paginetedListPostAccount(any(),eq(7L))).thenReturn(Page.empty(PageRequest.of(0,5)));
        return a;
    }

    @Test void onlyActiveOwnerCanBorrowSession() throws Exception {
        owner();
        var session=new MockHttpSession();
        mvc.perform(get("/posts/new").cookie(cookie)).andExpect(status().isOk()).andExpect(view().name("post_new"));
        mvc.perform(get("/panel-blog").session(session).cookie(cookie,new Cookie("other","never-forward")))
            .andExpect(status().isOk()).andExpect(view().name("user_posts"))
            .andExpect(content().string(containsString("/crm/more")));
        mvc.perform(get("/panel-blog").session(session)).andExpect(status().is3xxRedirection());
        mvc.perform(get("/panel-blog").cookie(new Cookie(cookie.getName(),"expired0123456789")))
            .andExpect(status().is3xxRedirection());
        mvc.perform(get("/profile").cookie(cookie)).andExpect(status().is3xxRedirection());
        mvc.perform(post("/posts/3/delete").cookie(cookie)).andExpect(redirectedUrl("/login?error=sessionExpired"));
        mvc.perform(post("/posts/3/delete").cookie(cookie).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
            .andExpect(redirectedUrl("/"));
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
            .with(r->{r.setRemoteAddr("192.0.2.77");return r;})).andReturn();
        var errors=(org.springframework.validation.BindingResult)answer.getFlashMap().get("org.springframework.validation.BindingResult.ncleanEmail");
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of("Podaj imię lub nazwę firmy.","Podaj numer telefonu, np. 600 700 800.",
            "Sprawdź adres e-mail, np. jan@poczta.pl.","Napisz krótko, co mamy wyczyścić."),
            new java.util.HashSet<>(errors.getFieldErrors().stream().map(e->e.getDefaultMessage()).toList()));
        org.junit.jupiter.api.Assertions.assertEquals(4,errors.getErrorCount());
        verifyNoInteractions(mail);
    }

    @Test void throttleContactWithoutSendingMail() throws Exception {
        for(int i=0;i<5;i++)
            mvc.perform(post("/send-email").with(csrf())
                .param("name","Test 1").param("telephone","600000001")
                .param("email","test@example.invalid").param("message","Kanapa 2-osobowa, cena?"))
                .andExpect(redirectedUrl("/#Kontakt"));
        mvc.perform(post("/send-email").header("X-Forwarded-For","192.0.2.3"))
            .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After","60"));
        verify(mail,times(5)).sendEmail(any());
    }

    @Test void bulkMailRequiresAdminAndCsrf() throws Exception {
        var admin=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN");
        var csrf=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf();
        mvc.perform(post("/narko-mailing/send").with(admin)).andExpect(redirectedUrl("/login?error=sessionExpired"));
        mvc.perform(post("/narko-mailing/send").with(csrf)).andExpect(status().is3xxRedirection());
        mvc.perform(post("/narko-mailing/send").with(csrf)
            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("editor").roles("USER")))
            .andExpect(redirectedUrl("/error"));
        verifyNoInteractions(mail);
    }

    @Test void uploadsStayInsideImageDirectory() {
        var service = new FileService();
        for(String name : new String[]{"../outside.png","sub/image.jpg","page.html","test.svg"}) {
            var file=new org.springframework.mock.web.MockMultipartFile("image",name,"image/png",new byte[]{1});
            Assertions.assertThrows(RuntimeException.class,()->service.save(file));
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

    @Test void siteSessionIsScopedAndFormsMatchTheirRows() throws Exception {
        owner();
        var offer=new Offer();
        offer.setId(8L);
        when(offers.getAllOffers()).thenReturn(java.util.List.of(offer));
        var page=new NcleanAdditionalPages();
        page.setId(9L);
        when(pages.getPaginatedList(any())).thenReturn(new PageImpl<>(java.util.List.of(page)));
        when(sections.getPaginatedList(any())).thenReturn(Page.empty(PageRequest.of(0,5)));
        var contact=new NarcoEmailClients();
        contact.setId(10L);
        when(clients.getAll()).thenReturn(java.util.List.of(contact));
        mvc.perform(get("/panel-blog").cookie(cookie)).andExpect(content().string(containsString("/manage/nclean/sites")));
        mvc.perform(get("/manage/nclean").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(containsString("action=\"/manage/nclean/delete/8\"")))
            .andExpect(content().string(containsString("name=\"_csrf\"")));
        mvc.perform(get("/manage/nclean/sites").cookie(cookie)).andExpect(status().isOk())
            .andExpect(content().string(containsString("action=\"/manage/nclean/sites/delete/9\"")));
        mvc.perform(get("/manage/nclean/homepage/sections").cookie(cookie)).andExpect(status().isOk());
        mvc.perform(get("/manage/narco-clients").with(user("owner@example.invalid").roles("ADMIN")))
            .andExpect(content().string(containsString("action=\"/narko-clients/delete/10\"")));
        mvc.perform(post("/manage/nclean/delete/8").cookie(cookie).with(csrf())).andExpect(redirectedUrl("/manage/nclean"));
        verify(offers).deleteOffer(8L);
        for(String path : java.util.List.of("/manage/narco-clients","/export-to-excel","/narko-mailing","/profile"))
            mvc.perform(get(path).cookie(cookie)).andExpect(status().is3xxRedirection());
        mvc.perform(post("/narko-clients/delete/10").cookie(cookie).with(csrf())).andExpect(status().is3xxRedirection());
        verify(clients,never()).deleteEmailClient(anyLong());
    }

    @Test void contactApiAcceptsNormalPunctuationAndRejectsEmptyMessages() throws Exception {
        String body = """
            {"name":"Anna K.","telephone":"+48 600 000 002","email":"a@example.invalid","message":"Cena za 2 fotele?"}
            """;
        mvc.perform(post("/mail/api/nclean-send-email").contentType("application/json").content(body)
            .with(r->{r.setRemoteAddr("192.0.2.44");return r;})).andExpect(status().isOk());
        mvc.perform(post("/mail/api/nclean-send-email").contentType("application/json").content(body.replace("Cena za 2 fotele?"," "))
            .with(r->{r.setRemoteAddr("192.0.2.44");return r;})).andExpect(status().isBadRequest());
        verify(mail).sendEmail(any());
        verifyNoInteractions(db);
    }

    @Test void localStorageFailureCannotProduceSuccess() throws Exception {
        doThrow(new IllegalStateException()).when(mail).sendEmail(any());
        mvc.perform(post("/send-email").with(csrf()).with(r->{r.setRemoteAddr("192.0.2.45");return r;})
            .param("name","Anna").param("telephone","600000001").param("email","a@example.invalid")
            .param("message","Fotel")).andExpect(flash().attributeExists("contactError","ncleanEmail"))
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
