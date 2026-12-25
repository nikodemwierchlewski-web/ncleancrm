package pl.nclean.crm.ui;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.format.support.DefaultFormattingConversionService;
import org.springframework.mock.web.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.expression.ThymeleafEvaluationContext;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;
import pl.nclean.crm.online.OnlineService;
import static org.junit.jupiter.api.Assertions.*;

class OwnerShortcutsTest {
    private final SpringTemplateEngine engine = new SpringTemplateEngine();
    private final MockServletContext servlet = new MockServletContext();
    private final MockHttpServletRequest request = new MockHttpServletRequest(servlet);
    private final WebContext model;

    OwnerShortcutsTest() {
        var loader = new ClassLoaderTemplateResolver();
        loader.setPrefix("templates/");
        loader.setSuffix(".html");
        engine.setTemplateResolver(loader);engine.addDialect(new pl.nclean.crm.ui.PolishTextDialect());
        request.setContextPath("/crm");
        request.setRequestURI("/crm/customers");
        var exchange=JakartaServletWebApplication.buildApplication(servlet)
            .buildExchange(request,new MockHttpServletResponse());
        model = new WebContext(exchange,Locale.forLanguageTag("pl"));
    }

    @Test void shortcutsRetainApplicationPrefixAndEmptyResultsOfferRecovery(){
        model.setVariables(Map.of("customers",List.of(),"page",0,"hasNext",false,"query","xyz"));
        String html=engine.process("records/customers",model);
        for(String path : List.of("/search","/calendar?add=true","/orders?list=true",
            "/customers#new-customer-card","/costs#new-cost","/fuel#purchase-form","/online","/day-closeout")){
            assertTrue(html.contains("/crm"+path),path);
        }
        assertTrue(html.contains("id=\"new-customer-card\""));
        assertTrue(html.contains("Wyczyść wyszukiwanie"));
    }

    @Test void todayControlsCrossMonthAndKeepSelectedExpenseDate(){
        model.setVariable("date", LocalDate.of(2026,3,1));
        model.setVariable("today", LocalDate.of(2026,3,2));
        String html=engine.process("work/today",Set.of("nav.date-neighbours","nav.today-shortcuts"),model);
        assertTrue(html.contains("/crm/today?date=2026-02-28"),html);
        assertTrue(html.contains("/crm/today?date=2026-03-02"),html);
        assertTrue(html.contains("/crm/costs?spent=2026-03-01#new-cost"),html);
    }
    @Test void hoursLookTheSameOnAPhoneSetToEnglish(){
        LocaleContextHolder.setLocale(Locale.US);
        try{
            model.setVariable(ThymeleafEvaluationContext.THYMELEAF_EVALUATION_CONTEXT_CONTEXT_VARIABLE_NAME,
                new ThymeleafEvaluationContext(new StaticApplicationContext(),new DefaultFormattingConversionService()));
            model.setVariables(Map.of("date",LocalDate.of(2026,3,2),"availability",Map.of("note","Krzyki","openings",
                List.of(new OnlineService.Opening(LocalTime.of(14,0),LocalTime.of(16,40))))));
            String html=engine.process("work/today-actions",Set.of("section.day-openings"),model);
            assertTrue(html.contains(">14:00–16:40 · 160 min<"),html);
            assertTrue(html.contains("start=14:00"),html);
        }finally{LocaleContextHolder.resetLocaleContext();}
    }
    @Test void customerWithoutVisitsCanStartAnOrder(){
        model.setVariables(Map.of("orders",List.of(),"contacts",List.of(),
            "person",Map.of("name","Test","active",true,"phone","500000000","address","Wrocław",
                "id",1L,"customer_type","UNKNOWN","source","UNKNOWN","referral_note","","notes","")));
        String html=engine.process("work/customer",model);
        assertTrue(html.contains("/crm/orders?forCustomer=1#new-order"));
        assertTrue(html.contains("Brak zleceń w kartotece."));
    }

    @Test void orderListKeepsCustomerAndDoesNotForceBookingFormOpen(){
        request.setParameter("list","true");
        model.setVariables(Map.of("orders",List.of(),"categories",List.of(),"services",List.of(),
            "chemicals",List.of(),"removedOrders",List.of(),"filterCustomer",5L,
            "page",0,"hasNext",false,"day",LocalDate.of(2026,12,31)));
        String html=engine.process("records/orders",model);
        assertTrue(html.contains("id=\"order-list\""));
        assertTrue(html.contains("name=\"customer\" value=\"5\""));
        assertTrue(html.contains("/crm/customers/5"));
        assertFalse(html.contains("id=\"new-order\" open"));
        assertTrue(html.contains("quote-jump"));
    }
    /** The server clock runs in UTC, so the link has to follow the Polish date also just after midnight. */
    @Test void finishLinkFollowsPolishDate(){
        model.setVariables(Map.of("order",Map.of("id",9L,"status","PLANNED","day",java.sql.Date.valueOf("2026-03-02")),
            "date",LocalDate.of(2026,3,2),"photos",List.of()));
        model.setVariable("today",LocalDate.of(2026,3,2));
        String html=engine.process("work/order",Set.of("nav.visit-shortcuts"),model);
        assertTrue(html.contains("finish=true")&&html.contains(">Zakończ<"),html);
        assertFalse(html.contains(">Wykonanie<"),html);
        model.setVariable("today",LocalDate.of(2026,3,1));
        html=engine.process("work/order",Set.of("nav.visit-shortcuts"),model);
        assertFalse(html.contains(">Zakończ<"),html);
        assertTrue(html.contains(">Wykonanie<"),html);
    }
    @Test void workNavigationReturnsToSelectedVisit(){
        model.setVariables(Map.of("order",Map.of("id",9L,"status","PLANNED"),
            "date",LocalDate.of(2026,12,31),"photos",List.of()));
        String html=engine.process("work/order",Set.of("nav.visit-shortcuts"),model);
        assertTrue(html.contains("/crm/today?date=2026-12-31#today-order-9"),html);
        assertTrue(html.contains("#visit-timer"));
    }
}
