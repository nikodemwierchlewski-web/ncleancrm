package pl.nclean.crm.online;

import java.time.*;
import java.util.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pl.nclean.crm.security.SecurityConfiguration;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OnlineController.class)
@Import(SecurityConfiguration.class)
@TestPropertySource(properties={"crm.admin.username=test-owner","crm.admin.password-hash=$2a$12$....................................................."})
class OnlineWorkflowTest {
    @MockitoBean OnlineService online;
    @MockitoBean PhoneClicks phones;
    @MockitoBean BookingNotice notice;
    @MockitoBean pl.nclean.crm.calendar.CalendarService calendar;
    @MockitoBean pl.nclean.crm.fuel.ReceiptService photos;
    @Autowired MockMvc mvc;
    private final LocalDateTime time=LocalDateTime.of(2028,4,1,13,30);
    @Test void ownerCanQuoteContactOnceWithCsrf() throws Exception {
        var id=UUID.randomUUID();
        var url="/online/contact/"+id+"/quote";
        var lead=new OnlineService.Inquiry(id,Instant.now(),"Ada","600000001",
            "ada@example.invalid","Meble","Cena <b>test</b>","WAITING",0,Origin.UNKNOWN);
        when(online.contactDraft(id)).thenReturn(new OnlineService.ContactDraft(lead,
            List.of(Map.of("name","Ada","address","Test 9")),1L,true,Set.of(2L),Map.of(3L,new BigDecimal("2")),List.of("Poduszka <i> × 1")));
        when(calendar.districts()).thenReturn(List.of(new pl.nclean.crm.calendar.CalendarService.District(1,"Krzyki","",true)));
        when(online.services()).thenReturn(List.of(Map.of("id",1L,"price",BigDecimal.TEN,"name","Bagażnik","unit","szt"),
            Map.of("id",2L,"price",BigDecimal.TEN,"name","Kanapa","unit","szt"),
            Map.of("id",3L,"price",BigDecimal.TEN,"name","Fotel","unit","szt")));
        mvc.perform(get(url).with(user("a").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        mvc.perform(get(url).with(user("a").roles("OWNER"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("action=\""+url+"\"")))
            .andExpect(content().string(containsString("data-use-address=\"Test 9\"")))
            .andExpect(content().string(containsString("Dzielnica strony, od której klient zaczął.")))
            .andExpect(content().string(org.hamcrest.Matchers.stringContainsInOrder("Ilości przepisane z listy klienta.","Poduszka &lt;i&gt; × 1",
                "Fotel ·","name=\"amount_3\" value=\"2\"","Kanapa ·","name=\"amount_2\"","Pozostałe usługi","Bagażnik ·")))
            .andExpect(content().string(containsString("Cena &lt;b&gt;test&lt;/b&gt;")));
        mvc.perform(post(url).with(user("a").roles("OWNER"))).andExpect(status().isForbidden());
        when(online.convert(id,0,lead.phone(),"Test 9",1L,Map.of(1L,BigDecimal.ONE),Map.of(),Map.of(1L,BigDecimal.TEN))).thenReturn(32L);
        mvc.perform(post(url).with(user("a").roles("OWNER")).with(csrf())
            .param("revision","0").param("area","1").param("address","Test 9").param("phone",lead.phone())
            .param("amount_1","1").param("base_1","10")).andExpect(redirectedUrl("/online?open=32#request-32"));
    }

    @Test void inquiryWithoutAnEmailShowsNoEmptyLink() throws Exception {
        var policy=new VisitRouting(20,5,10,0,Set.of());
        when(online.routing()).thenReturn(policy);
        when(online.inbox(null)).thenReturn(new OnlineService.Inbox(List.of(),List.of()));
        for(var email:List.of("","ada@example.invalid")){
            var lead=new OnlineService.Inquiry(UUID.randomUUID(),Instant.now(),"Ada","600000001",email,"Meble","Narożnik","WAITING",0,Origin.UNKNOWN);
            when(online.contacts(false,0)).thenReturn(List.of(lead));
            when(online.contactDraft(lead.id())).thenReturn(new OnlineService.ContactDraft(lead,List.of(),1L,true,Set.of(),Map.of(),List.of()));
            var link=email.isEmpty() ? not(containsString("mailto:")) : containsString("mailto:"+email);
            for(var page:List.of("/online","/online/contact/"+lead.id()+"/quote"))
                mvc.perform(get(page).with(user("a").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(link));
            mvc.perform(get("/online").with(user("a").roles("OWNER"))).andExpect(content().string(
                containsString(email.isEmpty() ? "<summary>Zmiana statusu</summary>" : "<summary>E-mail i zmiana statusu</summary>")));
        }
    }

    @Test void ownerCanIdentifySharedPhoneAndChangeState() throws Exception {
        var row=new HashMap<String,Object>();
        row.putAll(Map.of("state","AWAITING_REPLY","id",7,"customer_name","Anna","phone","+48600000000",
            "district","Krzyki","service","Kanapa","quantity",1,"unit","szt","address","Test","price",150));
        row.put("revision",1);
        row.put("offer",new Offer(List.of(new Offer.Line(1,"Kanapa","szt",BigDecimal.ONE,BigDecimal.TEN,BigDecimal.TEN))));
        row.put("proposal",row.get("offer"));
        row.put("requested",null);
        row.put("illustrated",false);
        row.put("times",List.of(time));
        row.put("nearTimes",Set.of(time));
        row.put("suggestions",List.of(new OnlineService.Suggestion(time,"Wolny dzień")));
        row.put("checkArea","Fabryczna");
        row.put("visit",time);
        row.put("repeated",true);
        row.put("origin",new Origin("GOOGLE_ADS","/polerowanie"));
        row.put("open",true); row.put("scope","Kanapa"); row.put("amount",BigDecimal.TEN); row.put("district_id",1L);
        row.put("candidates",List.of(Map.of("name","Ania","address","Test","id",33)));
        var policy=new VisitRouting(20,5,10,0,Set.of("1_2"));
        when(online.routing()).thenReturn(policy);
        when(online.pairs(policy)).thenReturn(List.of(new VisitRouting.Pair(1,2,"A ↔ B",true)));
        when(online.inbox(7L)).thenReturn(new OnlineService.Inbox(List.of(row),List.of()));
        mvc.perform(get("/online").param("open","7").with(user("a").roles("OWNER"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("data-route-time=\"2028-04-01T13:30\"")))
            .andExpect(content().string(containsString("Adres sugeruje obszar Fabryczna")))
            .andExpect(content().string(containsString("Ten numer ma już wizytę: sobota, 1 kwietnia, 13:30. Zapytaj, czy to zmiana terminu.")))
            .andExpect(content().string(containsString("35 min między wizytami")))
            .andExpect(content().string(containsString("Skąd przyszło · Reklama Google · wejście: /polerowanie")))
            .andExpect(content().string(containsString("value=\"GOOGLE_ADS\" selected=\"selected\"")))
            .andExpect(content().string(containsString("Kopiuj wycenę")))
            .andExpect(content().string(containsString("href=\"sms:+48600000000?&amp;body=Dzie%C5%84%20dobry%21")))
            .andExpect(content().string(containsString("Przywróć do nowych")))
            .andExpect(content().string(containsString("Ania · Test · #33")));
        row.put("open",false); row.put("address",null); row.put("times",List.of()); row.remove("visit");
        when(online.inbox(null)).thenReturn(new OnlineService.Inbox(List.of(row),List.of()));
        mvc.perform(get("/online").with(user("a").roles("OWNER"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("Uzupełnij adres")))
            .andExpect(content().string(containsString("Ten numer ma więcej niż jedno zgłoszenie.")))
            .andExpect(content().string(containsString("/online?open=7&amp;page=0#request-7")))
            .andExpect(content().string(not(containsString("Uzgodniony termin"))))
            .andExpect(content().string(not(containsString("żadnej wolnej godziny"))));
        when(online.inbox(null)).thenReturn(new OnlineService.Inbox(List.of(),List.of(new OnlineService.Hours(1,LocalTime.of(8,0),LocalTime.of(16,0),true))));
        for(var nearest:List.of(Optional.<LocalDateTime>empty(),Optional.of(time))){
            when(online.firstFree()).thenReturn(nearest);
            var warning=containsString("Klienci nie widzą teraz żadnej wolnej godziny");
            mvc.perform(get("/online").with(user("a").roles("OWNER"))).andExpect(content().string(nearest.isEmpty() ? warning : not(warning)));
        }
        for(var path:List.of("/online/7/place","/online/7/restore")){
            mvc.perform(post(path).with(user("a").roles("OWNER"))).andExpect(status().isForbidden());
            mvc.perform(post(path).with(user("a").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(post("/online/7/place").param("address","Testowa 1").param("area","2").param("oldArea","1")
            .with(user("a").roles("OWNER")).with(csrf())).andExpect(redirectedUrl("/online?open=7#request-7"));
        verify(online).place(7,"Testowa 1",2,null,1);
        mvc.perform(post("/online/7/reply").with(user("a").roles("OWNER"))).andExpect(status().isForbidden());
        mvc.perform(post("/online/7/reply").with(user("a").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/online/7/reply").param("awaiting","false").with(user("a").roles("OWNER")).with(csrf()))
            .andExpect(redirectedUrl("/online?open=7#request-7"));
        verify(online).awaiting(7,false);
    }

    @Test void validationKeepsRequestedTimeOrInquiry() throws Exception {
        when(calendar.districts()).thenReturn(List.of(new pl.nclean.crm.calendar.CalendarService.District(2,"Krzyki","",true)));
        when(online.plan(1,BigDecimal.ONE,2)).thenReturn(new OnlineService.Plan(30,List.of(
            new OnlineService.Slot(time.minusHours(1),true),new OnlineService.Slot(time,true))));
        when(online.price(1,BigDecimal.ONE,Map.of())).thenReturn(offer("120"));
        doThrow(new IllegalArgumentException("Telefon")).when(online).submit(any(),anyString(),anyString(),
            anyString(),anyLong(),anyLong(),any(),any(),any(),anyMap(),eq(new Origin("GOOGLE_MAPS","/")));
        for(String slot:List.of("ask",time.toString())){
            mvc.perform(multipart("/rezerwacja").with(user("a").roles("OWNER")).with(csrf())
                .param("_z","GOOGLE_MAPS~/").param("token",UUID.randomUUID().toString()).param("slot",slot).param("service","1")
                .param("area","2").param("qty","1").param("name","Anna").param("address","Test").param("phone","123"))
                .andExpect(content().string(containsString("data-names=\"krzyki|"))).andExpect(content().string(containsString("name=\"_z\" value=\"GOOGLE_MAPS~/\""))).andExpect(status().isOk()).andExpect(model().attribute("suggestion",slot.equals("ask")?org.hamcrest.Matchers.nullValue():org.hamcrest.Matchers.is(time)));
        }
    }

    /** A phone left for a few hours forgets the session, but the customer still has the filled form in front of them. */
    @Test void formOpenedLongAgoIsAcceptedOnlyFromTheOwnPage() throws Exception {
        mvc.perform(bookingSent("Accept","text/html")).andExpect(status().isForbidden());
        for(String foreign:List.of("cross-site","same-site","none"))
            mvc.perform(bookingSent("Sec-Fetch-Site",foreign)).andExpect(status().isForbidden());
        for(String foreign:List.of("https://example.invalid","null","http://"))
            mvc.perform(bookingSent("Origin",foreign)).andExpect(status().isForbidden());
        verifyNoInteractions(online);
        mvc.perform(bookingSent("Sec-Fetch-Site","same-origin")).andExpect(status().is3xxRedirection());
        mvc.perform(bookingSent("Origin","http://localhost")).andExpect(status().is3xxRedirection());
        verify(online,times(2)).submit(any(),eq("Anna"),eq("600700800"),eq("Test"),eq(2L),eq(1L),any(),isNull(),any(),anyMap(),any());
        // A form that was already saved does not write to the owner again.
        verifyNoInteractions(notice);
        when(online.submit(any(),any(),any(),any(),anyLong(),anyLong(),any(),any(),any(),anyMap(),any())).thenReturn(true);
        mvc.perform(bookingSent("Sec-Fetch-Site","same-origin")).andExpect(status().is3xxRedirection());
        verify(notice).received(any());
        // The exception covers one form only; everything behind the login still needs the key.
        mvc.perform(post("/online/7/reply").with(user("a").roles("OWNER")).header("Sec-Fetch-Site","same-origin").param("awaiting","true")).andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.RequestBuilder bookingSent(String header,String value) {
        return multipart("/rezerwacja").with(user("a").roles("OWNER")).header(header,value)
            .param("token",UUID.randomUUID().toString()).param("slot","ask").param("service","1").param("area","2")
            .param("qty","1").param("name","Anna").param("address","Test").param("phone","600700800");
    }

    @Test void photoOverTheServerLimitGivesTheCustomerAPageNotCode() throws Exception {
        doThrow(new org.springframework.web.multipart.MaxUploadSizeExceededException(1)).when(online).submit(any(),any(),any(),any(),anyLong(),anyLong(),any(),any(),any(),anyMap(),any());
        mvc.perform(multipart("/rezerwacja").with(user("a").roles("OWNER")).with(csrf())
            .param("token",UUID.randomUUID().toString()).param("slot","ask").param("service","1").param("area","2")
            .param("qty","1").param("name","Anna").param("phone","600700800")).andExpect(status().isContentTooLarge());
    }

    @Test void quoteFetchLeavesConfirmationForBrowserNavigation() throws Exception {
        mvc.perform(post("/crm/online/7/quote").contextPath("/crm")
            .with(user("a").roles("OWNER")).with(csrf())
            .header("X-Nclean-Quote","1").param("revision","1")
            .param("base_1","10").param("amount_1","2"))
            .andExpect(status().isNoContent())
            .andExpect(header().string("Location","/crm/online?open=7#request-7"))
            .andExpect(flash().attribute("message",containsString("Zapisano wycenę")));
    }

    @Test void ownerEditorAndPublicExtras() throws Exception {
        Map<String,Object> item=Map.of("id",1L,"price",BigDecimal.TEN,"name","Kanapa","unit","szt","category","Meble");
        when(online.editor(7)).thenReturn(new OnlineService.Editor("Anna",1,List.of(item)));
        mvc.perform(get("/online/7/quote").with(user("a").roles("OWNER")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("change_1")));
        mvc.perform(post("/online/7/quote").with(user("a").roles("OWNER")).with(csrf())
            .param("revision","1").param("base_1","10").param("amount_1","2").param("change_1","-1,50"))
            .andExpect(redirectedUrl("/online?open=7#request-7"));
        verify(online).saveOffer(7,1,Map.of(1L,new BigDecimal("2")),Map.of(1L,new BigDecimal("-1.50")),Map.of(1L,BigDecimal.TEN));
        when(online.services()).thenReturn(List.of(item));
        when(online.plan(2,BigDecimal.ONE,3,Map.of(1L,BigDecimal.TEN))).thenReturn(new OnlineService.Plan(60,List.of()));
        when(online.price(2,BigDecimal.ONE,Map.of(1L,BigDecimal.TEN))).thenReturn(offer("0"));
        mvc.perform(get("/rezerwacja").with(user("a").roles("OWNER")).param("service","2").param("area","3").param("extra_1","10"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("60 min")))
            .andExpect(content().string(containsString("Kanapa · od 10\u00a0zł")))
            .andExpect(content().string(not(containsString("data-cost"))));
    }
    private static Offer offer(String price){
        return new Offer(List.of(new Offer.Line(1,"Kanapa","szt",BigDecimal.ONE,new BigDecimal(price),new BigDecimal(price))));
    }

    /** Someone who has just picked an hour in the calendar sees it in one line, with the price of that day. */
    @Test void pickedHourTakesOneLineAndShowsThePriceOfTheDay() throws Exception {
        when(online.services()).thenReturn(List.of(Map.of("id",1L,"price",new BigDecimal("250.00"),"name","Kanapa","unit","szt","category","Meble")));
        when(online.plan(1,BigDecimal.ONE,2)).thenReturn(new OnlineService.Plan(120,List.of(new OnlineService.Slot(time,true,0,true))));
        when(online.price(1,BigDecimal.ONE,Map.of())).thenReturn(offer("250.00"));
        var form=get("/rezerwacja").with(user("a").roles("OWNER")).param("service","1").param("area","2");
        mvc.perform(form).andExpect(content().string(allOf(not(containsString("class=\"when\"")),containsString("Wybierz godzinę"))));
        mvc.perform(get("/rezerwacja").with(user("a").roles("OWNER")).param("service","1").param("area","2").param("preferred",time.toString()))
            .andExpect(content().string(allOf(containsString("<details class=\"when\">"),containsString(">od 225\u00a0zł</strong> zamiast 250\u00a0zł, bo tego dnia"),not(containsString("minimalne zamówienie")),
                containsString("data-cost=\"usual\" hidden"),not(containsString("data-cost=\"near\" hidden")))));
        mvc.perform(get("/rezerwacja").with(user("a").roles("OWNER")).param("service","1").param("area","2").param("preferred","ask"))
            .andExpect(content().string(allOf(containsString("data-when>Zapytam o inny termin<"),containsString("data-cost=\"near\" hidden"))));
        mvc.perform(get("/rezerwacja").with(user("a").roles("OWNER")).param("service","1").param("area","2").param("preferred",time.minusDays(9).toString()))
            .andExpect(content().string(allOf(not(containsString("class=\"when\"")),containsString("jest już niedostępny"))));
        // An order under the minimum costs the same on every day, so no discount is promised.
        when(online.price(1,BigDecimal.ONE,Map.of())).thenReturn(offer("120.00"));
        mvc.perform(get("/rezerwacja").with(user("a").roles("OWNER")).param("service","1").param("area","2").param("preferred",time.toString()))
            .andExpect(content().string(allOf(containsString(">od 150\u00a0zł</strong>.</span>"),containsString("To minimalne zamówienie"),
                containsString("działa od zamówień powyżej 150 zł"),not(containsString("zamiast")),not(containsString("Cena niższa")))));
    }

    @Test void calendarIsPrivateByDefault() throws Exception {
        mvc.perform(get("/rezerwacja/kalendarz")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/rezerwacja")).andExpect(status().is3xxRedirection());
        verifyNoInteractions(online);
    }

    @Test void contactsArePrivateAndCsrfProtected() throws Exception {
        var id=UUID.randomUUID();
        var url="/online/contact/"+id;
        mvc.perform(get("/online").param("archive","true")).andExpect(status().is3xxRedirection());
        mvc.perform(post(url).with(user("a").roles("OWNER"))).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user("a").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(online);
        mvc.perform(post(url).param("state","CLOSED").param("revision","0")
            .with(user("a").roles("OWNER")).with(csrf())).andExpect(flash().attributeExists("error"));
        verify(online).contactState(id,0,"CLOSED");
    }
}
