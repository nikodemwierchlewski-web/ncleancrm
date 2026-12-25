package com.example.Ncleanblogapp;

import com.example.Ncleanblogapp.config.WebSecurityConfig;
import com.example.Ncleanblogapp.controllers.*;
import com.example.Ncleanblogapp.models.*;
import com.example.Ncleanblogapp.repositories.PostRepository;
import com.example.Ncleanblogapp.services.*;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.domain.*;
import static org.mockito.Mockito.*;

@org.springframework.boot.test.context.SpringBootTest(classes=Stage7hIT.Config.class,
 webEnvironment=org.springframework.boot.test.context.SpringBootTest.WebEnvironment.DEFINED_PORT,
 properties={"server.address=127.0.0.1","server.port=19003","nclean.crm.site-enabled=true","nclean.crm.port=19002","nclean.crm.owner-id=7","nclean.crm.calendar=true",
 "spring.docker.compose.enabled=false","spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration"})
class Stage7hIT {
    @org.springframework.context.annotation.Configuration
    @org.springframework.boot.autoconfigure.EnableAutoConfiguration
    @org.springframework.context.annotation.Import({WebSecurityConfig.class,ContactIntake.class,NcleanEmailController.class,AccountController.class,PostController.class,HomeController.class,OfferController.class,NcleanAdditionalPagesController.class,NarkoClientsController.class,ExcelController.class,NcleanHomePageAdmin.class,FooterLinksAdvice.class,ThumbnailService.class})
    static class Config {
        @org.springframework.context.annotation.Bean
        org.springframework.jdbc.core.JdbcTemplate contactDb() {
            if (System.getenv("TEST_CMS_PASSWORD")==null) return mock(org.springframework.jdbc.core.JdbcTemplate.class);
            return new org.springframework.jdbc.core.JdbcTemplate(
                new org.springframework.jdbc.datasource.DriverManagerDataSource(
                  "jdbc:postgresql://127.0.0.1:55432/demo83cms","postgres",System.getenv("TEST_CMS_PASSWORD")));
        }
    }
    @MockitoBean NarcoHelperDataService helper;
    @MockitoBean NarcoModifyRequestService modify;
    @MockitoBean NarcoEmailRemoveRequestService removal;
    @MockitoBean AccountService accounts;
    @MockitoBean FileService files;
    @MockitoBean PostService posts;
    @MockitoBean NcleanAdditionalPagesService pages;
    @MockitoBean EmailNarcoClientsService clients;
    @MockitoBean NewsletterBodyService newsletter;
    @MockitoBean MultiMailingService mailing;
    @MockitoBean EmailClientsService inquiries;
    @MockitoBean NcleanHomeMostChoosedService sections;
    @MockitoBean NcleanEmailService mail;
    @MockitoBean OfferService offers;
    @MockitoBean PostRepository repository;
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


    @Test void testServer() throws Exception {
        owner();
        doThrow(new IllegalStateException("Simulated mail failure")).when(mail).sendEmail(any());
        var page = new NcleanAdditionalPages();
        page.setId(9L);
        page.setDocumentTitle("Test");
        page.setDocumentUrl("test");
        when(pages.all()).thenReturn(java.util.List.of(page));
        when(sections.findOneBySectionName("mostChosed")).thenReturn(new NcleanHomeMostChoosed());
        when(sections.company()).thenCallRealMethod();
        when(repository.findAll(any(Pageable.class))).thenReturn(Page.empty());
        System.out.println("READY-7H");
        for (int i=0;i<600&&!java.nio.file.Files.exists(java.nio.file.Path.of("target/stop7h"));i++) Thread.sleep(1000);
        if(System.getenv("TEST_CMS_PASSWORD")==null) verifyNoInteractions(mail);
    }
}
