package pl.nclean.crm.audit;

import pl.nclean.crm.support.Visits;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import pl.nclean.crm.records.*;
import pl.nclean.crm.work.WorkService;
import pl.nclean.crm.shared.BusinessDates;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
@Transactional
@AutoConfigureMockMvc
@SpringBootTest(properties={"spring.config.location=classpath:/application.yml","spring.profiles.active=integration","crm.admin.username=lean-qa","crm.admin.password-hash=$2a$12$....................................................."})
class LeanWorkflowPostgresIT {
    @Container static final PostgreSQLContainer<?> PG=new PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57")
            .withDatabaseName("lean_qa").withUsername("lean_qa").withPassword(UUID.randomUUID().toString());
    @DynamicPropertySource static void database(DynamicPropertyRegistry r){r.add("spring.datasource.url",PG::getJdbcUrl);r.add("spring.datasource.username",PG::getUsername);r.add("spring.datasource.password",PG::getPassword);}
    @Autowired JdbcTemplate db;
    @Autowired CrmRecords records;
    @Autowired WorkService work;
    @Autowired MockMvc mvc;
    @Autowired ChemistryService chemistry;
    @Autowired ActualUsageService usage;
    @Autowired pl.nclean.crm.dashboard.DashboardService dashboard;
    @Autowired pl.nclean.crm.costs.CostService costs;
    @Autowired pl.nclean.crm.fuel.FuelJournalService fuel;
    LocalDate today=BusinessDates.today();
    long service(){return db.queryForObject("SELECT min(id) FROM service_definition",Long.class);}
    long book(LocalDate day,String name){return Visits.book(records,UUID.randomUUID(),day,LocalTime.NOON,null,name,"500006801","Adres QA",Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Ustalenia QA");}

    @Test void movingToExactBoundaryIsAllowedButOneMinuteEarlierIsBlocked() {
        var day = today.plusDays(2);
        db.update("UPDATE service_definition SET minutes=60 WHERE id=?", service());
        book(day, "Wizyta A");
        long second = book(day.plusDays(1), "Wizyta B");
        records.reschedule(second, 0, day, LocalTime.of(13,0), "PLANNED");
        var error = assertThrows(IllegalArgumentException.class, () ->
            records.reschedule(second, 1, day, LocalTime.of(12,59), "PLANNED"));
        assertTrue(error.getMessage().contains("Kolizja"));
    }

    @Test void historicalPriceIsAtomicIdempotentAndLeavesUnknownUsageUnknown() throws Exception {
        UUID token=UUID.randomUUID();LocalDate day=today.minusDays(3);
        var request=post("/crm/orders").contextPath("/crm").with(user("owner").roles("OWNER")).with(csrf())
                .param("calendar","1").param("token",token.toString()).param("day",day.toString()).param("starts","10:00")
                .param("historical","true").param("note","Znane ustalenia dawnej realizacji").param("qty_"+service(),"1")
                .param("history_final_total","80").param("after_save","history").param("origin","orders");
        mvc.perform(request).andExpect(status().isOk()).andExpect(jsonPath("$.url",startsWith("/crm/orders?day="+day+"&history=true&saved=")));
        mvc.perform(request).andExpect(status().isOk());
        long id=db.queryForObject("SELECT id FROM booking WHERE request_token=?",Long.class,token);
        assertEquals(new BigDecimal("80.00"),records.booking(id).get("final_total"));assertEquals("DONE",records.booking(id).get("status"));
        assertEquals(new BigDecimal("80.00"),records.items(id).get(0).get("final_amount"));assertNull(records.booking(id).get("work_minutes"));
        assertFalse((Boolean)records.items(id).get(0).get("actual_defined"));assertTrue(records.actuals(id).isEmpty());
        assertEquals(0,db.queryForObject("SELECT count(*) FROM crm_customer",Integer.class));assertEquals(1,db.queryForObject("SELECT count(*) FROM booking WHERE request_token=?",Integer.class,token));
        assertThrows(pl.nclean.crm.persistence.RequestReplay.Conflict.class,()->Visits.book(records,token,day,LocalTime.of(10,0),null,null,null,null,Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),null,"","Znane ustalenia dawnej realizacji",true,null,"90"));
    }
    @Test void bookingRecallsLatestValidVisitArrangements() throws Exception {
        long customer=records.saveCustomer(null,0,"Stały klient QA","500006811","Adres kartoteki QA","",true);
        long older=visit(customer,today.minusDays(40),"Adres pierwszy QA","Starsze ustalenia QA");
        long latest=visit(customer,today.minusDays(10),"Adres drugi QA","Piętro: 3; Brak windy");
        long cancelled=visit(customer,today.minusDays(5),"Adres anulowany QA","Anulowane ustalenia QA");
        long removed=visit(customer,today.minusDays(2),"Adres usunięty QA","Usunięte ustalenia QA");
        db.update("UPDATE booking SET status='CANCELLED' WHERE id=?",cancelled);db.update("UPDATE booking SET removed_at=CURRENT_TIMESTAMP WHERE id=?",removed);
        records.saveCustomer(null,0,"Nowy klient QA","500006812","Adres QA","",true);
        String day=java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy").format(today.minusDays(10));
        mvc.perform(post("/customers/lookup").with(user("owner").roles("OWNER")).with(csrf()).param("query","500006811")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lastNote",is("Piętro: 3; Brak windy"))).andExpect(jsonPath("$[0].lastVisit",is(day+" · Adres drugi QA")));
        mvc.perform(post("/customers/lookup").with(user("owner").roles("OWNER")).with(csrf()).param("query","500006812")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lastNote",is(""))).andExpect(jsonPath("$[0].lastVisit",is("")));
        mvc.perform(get("/orders").param("repeat",""+older).with(user("owner").roles("OWNER"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-last-note=\"Piętro: 3; Brak windy\"")));
        assertEquals("Starsze ustalenia QA",records.booking(older).get("work_note"));assertEquals("Piętro: 3; Brak windy",records.booking(latest).get("work_note"));
    }
    @Test void bookingSuggestsOnlyTheDistrictConfirmedAtTheCurrentAddress() throws Exception {
        long krzyki=db.queryForObject("SELECT id FROM district WHERE name='Krzyki'",Long.class),psie=db.queryForObject("SELECT id FROM district WHERE name='Psie Pole'",Long.class);
        long customer=records.saveCustomer(null,0,"Klient z dzielnicą QA","500006815","Zwykła 7 QA","",true);
        long home=visit(customer,today.minusDays(20),"Zwykła 7 QA","Dom"),office=visit(customer,today.minusDays(3),"Inna 1 QA","Biuro");
        db.update("UPDATE booking SET route_district_id=? WHERE id=?",krzyki,home);db.update("UPDATE booking SET route_district_id=? WHERE id=?",psie,office);
        var lookup=post("/customers/lookup").with(user("owner").roles("OWNER")).with(csrf()).param("query","500006815");
        mvc.perform(lookup).andExpect(status().isOk()).andExpect(jsonPath("$[0].district",is((int)krzyki)));
        mvc.perform(get("/orders").param("forCustomer",""+customer).with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(containsString("data-district=\""+krzyki+"\"")));
        mvc.perform(get("/orders").param("repeat",""+office).with(user("owner").roles("OWNER"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-district=\""+psie+"\""))).andExpect(content().string(containsString("data-names=\"krzyki|bienkowice|")));
        // A removed visit or a district that is no longer served suggests nothing.
        db.update("UPDATE district SET active=FALSE WHERE id=?",krzyki);
        mvc.perform(lookup).andExpect(status().isOk()).andExpect(jsonPath("$[0].district",org.hamcrest.Matchers.nullValue()));
        db.update("UPDATE district SET active=TRUE WHERE id=?",krzyki);db.update("UPDATE booking SET removed_at=CURRENT_TIMESTAMP WHERE id=?",home);
        mvc.perform(lookup).andExpect(status().isOk()).andExpect(jsonPath("$[0].district",org.hamcrest.Matchers.nullValue()));
    }
    /** docs/ETAP-32.md describes the same example. Phone 60 zł and advertising 300 zł make 12 zł for each of the 30 days. */
    @Test void workedExampleGivesTheSameResultForDayWeekAndMonthOnEveryScreen() throws Exception {
        LocalDate tuesday=LocalDate.of(2026,6,9),wednesday=tuesday.plusDays(1),thursday=tuesday.plusDays(2),friday=tuesday.plusDays(3),saturday=LocalDate.of(2026,6,20);
        db.update("INSERT INTO dashboard_month(month,configured) VALUES ('2026-06-01',TRUE)");
        db.update("INSERT INTO dashboard_month_cost(month,name,category,amount) VALUES ('2026-06-01','Telefon','PHONE',60),('2026-06-01','Reklama','MARKETING',300)");
        long liquid=chemistry.saveMaterial(null,0,"Płyn z przykładu","l","1","25");
        finish(tuesday,10,"300",Map.of(liquid,new BigDecimal("500")));usage.zero(finish(thursday,10,"250",Map.of()),0,0,"QA");finish(saturday,10,"400",Map.of(liquid,new BigDecimal("800")));
        bookPriced(friday,10,"500");db.update("UPDATE booking SET status='CANCELLED' WHERE id=?",bookPriced(tuesday,15,"180"));
        fuel.saveQuickPurchase(new pl.nclean.crm.fuel.FuelJournalService.Purchase(null,0,UUID.randomUUID(),wednesday.atTime(8,0),"CAR","DIESEL","","32","6.25",false,"1000",false,"",null),false,"QA");
        long machine=((Number)costs.entry(spend(tuesday,"EQUIPMENT_PURCHASE","1000",Map.of())).get("asset_id")).longValue();
        spend(tuesday,"CHEMISTRY","150",Map.of("chemical_id",""+liquid));spend(tuesday,"MARKETING","40",Map.of());
        spend(thursday,"EQUIPMENT_SERVICE","80",Map.of("asset_id",""+machine));
        spend(LocalDate.of(2026,6,15),"OTHER","60",Map.of("covered","on","covered_month","2026-06","covered_category","PHONE"));

        // 300 - chemistry 12.50 - advertising 10 + 40 - phone 2. The machine and the bottle are purchases, not costs of this day.
        assertResult(tuesday,"day","300.00","64.50","235.50");
        assertResult(wednesday,"day","0.00","212.00","-212.00");
        assertResult(thursday,"day","250.00","92.00","158.00");
        assertResult(friday,"day","0.00","12.00","-12.00");
        assertResult(tuesday,"week","550.00","416.50","133.50");
        assertResult(tuesday,"month","950.00","712.50","237.50");
        assertEquals(new BigDecimal("1000.00"),dashboard.summary(tuesday,"month","actual").investments());
        for(String page:List.of("/dashboard?date=2026-06-09&range=day","/day-closeout?date=2026-06-09","/today?date=2026-06-09&finance=day"))
            assertTrue(screen(page).contains(">235,50 zł<"),page);
        for(String page:List.of("/dashboard?date=2026-06-09&range=week","/today?date=2026-06-09&finance=week"))assertTrue(screen(page).contains(">133,50 zł<"),page);
        for(String page:List.of("/dashboard?date=2026-06-09&range=month","/today?date=2026-06-09&finance=month"))assertTrue(screen(page).contains(">237,50 zł<"),page);
        String purchases=screen("/costs?month=2026-06");
        for(String amount:List.of(">1 530,00 zł<",">1 000,00 zł<",">712,50 zł<"))assertTrue(purchases.contains(amount),amount);
        for(String page:List.of("/dashboard?date=2026-06-09&range=month","/today?date=2026-06-09&finance=month","/day-closeout?date=2026-06-09"))
            assertTrue(screen(page).contains("Koszty i ceny potwierdzone"),page);
        assertFalse(purchases.contains("Zobacz braki"));

        // The file for the accountant has the same purchases and the same total as the list on the screen.
        var bought=file("/export/costs.csv");
        assertEquals(new BigDecimal("1530.00"),bought.stream().map(row->new BigDecimal(row.get(4).replace(',','.'))).reduce(BigDecimal.ZERO,BigDecimal::add));
        assertEquals(List.of("Zakup sprzętu 1000,00 nie, inwestycja","Zakup chemii 150,00 przez zużycie na zleceniach","Marketing jednorazowy 40,00 tak",
                "Paliwo 200,00 tak","Serwis sprzętu 80,00 tak","Inny wydatek 60,00 w koszcie stałym 06.2026"),
                bought.stream().map(row->row.get(1)+" "+row.get(4)+" "+row.get(5)).toList());
        var visits=file("/export/orders.csv").stream().map(row->String.join(" ",row.subList(1,7))+" "+row.get(10)).toList();
        assertTrue(visits.contains("2026-06-09 10:00 Klient z przykładu 500 006 817 Adres QA Wykonane 300,00"),visits.toString());
        assertTrue(visits.contains("2026-06-09 15:00 Klient z przykładu 500 006 817 Adres QA Anulowane 0"),visits.toString());
    }
    /** Rows of June 2026 from a file for Excel. */
    private List<List<String>> file(String url) throws Exception {
        return screen(url).lines().filter(line->line.contains("\"2026-06-")).map(line->List.of(line.substring(1,line.length()-1).split("\";\"",-1))).toList();
    }
    @Test void everyGapInTheResultIsNamedAndAnEstimateIsNotAGap() throws Exception {
        var month=YearMonth.from(today);String name=month.format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy",Locale.forLanguageTag("pl-PL")));
        long id=bookPriced(today,10,"200");db.update("UPDATE booking SET status='DONE' WHERE id=?",id);
        var gaps=dashboard.summary(today,"day","actual").gaps();
        assertEquals(List.of("Zlecenia bez potwierdzonej kwoty · 1","Zlecenia bez pełnych danych chemii · 1","Koszty stałe do potwierdzenia · "+name),gaps.stream().map(pl.nclean.crm.dashboard.ResultGap::text).toList());
        assertEquals("/day-closeout?date="+today+"&order="+id+"#current-review",gaps.get(0).href());
        for(var gap:gaps)mvc.perform(get("/crm"+gap.href().replaceFirst("#.*","")).contextPath("/crm").with(user("owner").roles("OWNER"))).andExpect(status().isOk());
        mvc.perform(get("/crm/today").contextPath("/crm").with(user("owner").roles("OWNER"))).andExpect(content().string(containsString("href=\"/crm/settings/costs?month="+month+"\"")));

        // The new month starts from the last confirmed list, but nothing counts before the owner saves it.
        db.update("INSERT INTO dashboard_month(month,configured) VALUES (?,TRUE)",month.minusMonths(1).atDay(1));
        db.update("INSERT INTO dashboard_month_cost(month,name,category,amount) VALUES (?,'Telefon firmowy','PHONE',60)",month.minusMonths(1).atDay(1));
        String form=screen("/settings/costs?month="+month);
        assertTrue(form.contains("value=\"Telefon firmowy\"")&&form.contains("value=\"60.00\"")&&form.contains("Dopiero zapis dolicza je do wyniku"));
        assertEquals(0,dashboard.summary(today,"month","actual").fixed().signum());
        dashboard.saveMonth(month,-1,List.of());
        assertFalse(screen("/settings/costs?month="+month).contains("Telefon firmowy"),"an empty month confirmed by the owner is not filled again");

        // Confirmed amount and a chemistry standard: nothing is missing, the estimate is said out loud.
        db.update("UPDATE booking SET final_total=total WHERE id=?",id);
        db.update("UPDATE booking_item SET actual_defined=TRUE,actual_source='STANDARD' WHERE booking_id=?",id);
        var estimated=dashboard.summary(today,"day","actual");assertTrue(estimated.gaps().isEmpty());assertEquals(1,estimated.estimatedChemistry());
        String day=screen("/day-closeout?date="+today);
        assertTrue(day.contains("Dane kompletne, chemia według standardu"));assertFalse(day.contains("Wynik niepełny"));

        // A month that ended without confirmation stays unknown and offers no button that cannot work.
        var closed=dashboard.summary(today.minusMonths(6),"month","actual").gaps();
        assertEquals(1,closed.size());assertNull(closed.get(0).href());assertTrue(closed.get(0).text().startsWith("Koszty stałe niepotwierdzone w zamkniętym miesiącu"));
    }
    @Test void anEveningPlanLeadsToTheNextVisitsWithReadyReminders() throws Exception {
        bookPriced(today.plusDays(4),9,"100");db.update("UPDATE booking SET status='CANCELLED' WHERE id=?",bookPriced(today.plusDays(2),10,"90"));
        assertNull(work.ahead(today),"nothing planned within a long weekend");assertFalse(screen("/today").contains("Przypomnij klientom"));
        bookPriced(today.plusDays(3),10,"200");bookPriced(today.plusDays(3),14,"150");
        assertEquals(List.of(today.plusDays(3),2),List.of(work.ahead(today).day(),work.ahead(today).visits()));
        String evening=screen("/today"),plan=screen("/today?date="+today.plusDays(3));
        assertTrue(evening.contains(work.ahead(today).label()+" · 2 wizyty. Przypomnij klientom →")&&evening.contains("/today?date="+today.plusDays(3)));
        assertEquals(3,plan.split("data-copy-message=\"Dzień dobry! Potwierdzam wizytę NClean",-1).length);assertFalse(plan.contains("Przypomnij klientom"));
        bookPriced(today.plusDays(1),10,"80");
        assertTrue(screen("/today").contains("Jutro · 1 wizyta. Przypomnij klientom →"));
        assertTrue(screen("/today?date="+today.plusDays(1)).contains("Potwierdzam jutrzejszą wizytę NClean"));
        // Work still waiting today comes first and is not confirmed again.
        bookPriced(today,10,"120");String working=screen("/today");
        assertFalse(working.contains("Przypomnij klientom")||working.contains("data-copy-message"));
    }
    private void assertResult(LocalDate day,String range,String revenue,String costs,String remaining) {
        var result=dashboard.summary(day,range,"actual");
        assertEquals(List.of(revenue,costs,remaining),List.of(result.revenue().toPlainString(),result.costs().toPlainString(),result.remaining().toPlainString()),day+" "+range);
        assertTrue(result.gaps().isEmpty(),()->result.gaps().toString());
    }
    private String screen(String url) throws Exception {
        return mvc.perform(get(url).with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString().replace('\u00a0',' ');
    }
    private long bookPriced(LocalDate day,int hour,String price) {
        return Visits.book(records,UUID.randomUUID(),day,LocalTime.of(hour,0),null,"Klient z przykładu","500006817","Adres QA",Map.of(service(),BigDecimal.ONE),Map.of(service(),new BigDecimal(price)),Map.of(),"UNKNOWN","","Ustalenia QA");
    }
    private long finish(LocalDate day,int hour,String price,Map<Long,BigDecimal> used) {
        long id=bookPriced(day,hour,price);
        Visits.complete(work,id,0,price,"60","",Map.of(),Map.of(),used.isEmpty()?List.of():List.of(new WorkService.Measurement(0,0,used)),"QA");
        return id;
    }
    private long spend(LocalDate day,String category,String amount,Map<String,String> more) {
        var fields=new HashMap<String,String>(Map.of("token",UUID.randomUUID().toString(),"spent_on",day.toString(),"category",category,"title","Wydatek z przykładu","amount",amount));
        fields.putAll(more);return costs.save(fields,"QA");
    }
    @Test void customerFilesKeepTheirRules(){
        long plain=records.saveCustomer(null,0,"  ","500 006 831","  Adres QA  "," Notatka ",true);
        long full=records.saveCustomerProfile(profile(null,0,"Żaneta Źdźbło QA","+48 500-006-832",true,"REFERRAL","  Od sąsiadki  ","PRIVATE"));
        var file=records.customer(plain);
        assertEquals(List.of("+48500006831","+48500006831","Adres QA","Notatka",true),List.of(file.get("name"),file.get("phone"),file.get("address"),file.get("notes"),file.get("active")));
        file=records.customer(full);
        assertEquals(List.of("+48500006832","REFERRAL","Od sąsiadki","PRIVATE"),List.of(file.get("phone"),file.get("source"),file.get("referral_note"),file.get("customer_type")));
        // Szukanie bez polskich liter, w dowolnej kolejności i po fragmencie numeru
        for(String query:new String[]{"zaneta","ZDZBLO zan","006-832","0048 500.006.832"})assertEquals(List.of(full),ids(records.customers(query)));
        assertEquals(List.of(plain),ids(records.customerPage("500 006 831",0,true)));
        // Wyłączony klient schodzi na koniec, a z listy aktywnych znika
        records.saveCustomer(plain,0,"Aaa pierwszy QA","500006831","","",false);
        assertEquals(List.of(full,plain),ids(records.customers(null)));assertEquals(List.of(full,plain),ids(records.customerPage("",0,false)));
        assertEquals(List.of(full),ids(records.customerPage("",0,true)));
        // Zmiana bez pytania o źródło zostawia źródło i rodzaj klienta, inne źródło kasuje polecenie
        records.saveCustomerProfile(profile(full,0,"Żaneta QA","500006832",false,"OLX","x",null));file=records.customer(full);
        assertEquals(List.of("Żaneta QA","REFERRAL","Od sąsiadki","PRIVATE",1L),List.of(file.get("name"),file.get("source"),file.get("referral_note"),file.get("customer_type"),((Number)file.get("version")).longValue()));
        records.saveCustomerProfile(profile(full,1,"Żaneta QA","500006832",true,"OLX","x",null));assertEquals("",records.customer(full).get("referral_note"));
        // Granice pól, stara wersja i nieistniejąca kartoteka
        for(var wrong:List.of(profile(null,0,"a".repeat(121),"500006833",true,"OLX","",null),profile(null,0,"QA","50000683",true,"OLX","",null),
                profile(null,0,"QA","500006833",true,"REFERRAL","a".repeat(201),null),profile(null,0,"QA","500006833",true,"OLX","","INNY"),profile(full,1,"QA","500006832",true,"OLX","",null)))
            assertThrows(IllegalArgumentException.class,()->records.saveCustomerProfile(wrong));
        assertEquals("Rekord zmienił się lub nie istnieje. Odśwież stronę przed ponowną edycją.",assertThrows(IllegalArgumentException.class,()->records.saveCustomer(full,1,"QA","500006832","","",true)).getMessage());
        assertEquals(404,assertThrows(org.springframework.web.server.ResponseStatusException.class,()->records.customer(-1)).getStatusCode().value());
    }
    private static CustomerProfileCommand profile(Long id,long version,String name,String phone,boolean updateSource,String source,String referral,String type){
        return new CustomerProfileCommand(id,version,name,phone,"","",true,updateSource,source,referral,type);
    }
    private static List<Long> ids(List<Map<String,Object>> rows){return rows.stream().map(row->((Number)row.get("id")).longValue()).toList();}
    @Test void samePhoneFindsExactNumberInAnyNotationIncludingInactive() throws Exception {
        long first=records.saveCustomer(null,0,"Pierwsza osoba QA","500006821","Adres 1 QA","",true);
        long second=records.saveCustomer(null,0,"Druga osoba QA","+48 500-006-821","Adres 2 QA","",true);
        records.saveCustomer(second,0,"Druga osoba QA","500006821","Adres 2 QA","",false);
        records.saveCustomer(null,0,"Inny numer QA","+495000068210","","",true);
        for(String phone:new String[]{"500006821","500 006 821","+48500006821"})
            mvc.perform(post("/customers/same-phone").with(user("owner").roles("OWNER")).with(csrf()).param("phone",phone)).andExpect(status().isOk())
                    .andExpect(jsonPath("$",hasSize(2))).andExpect(jsonPath("$[0].id",is((int)first))).andExpect(jsonPath("$[0].active",is(true))).andExpect(jsonPath("$[1].active",is(false)));
        for(String phone:new String[]{"50000682","","błędny"})
            mvc.perform(post("/customers/same-phone").with(user("owner").roles("OWNER")).with(csrf()).param("phone",phone)).andExpect(status().isOk()).andExpect(jsonPath("$",hasSize(0)));
        assertEquals(3,db.queryForObject("SELECT count(*) FROM crm_customer",Integer.class));
    }
    @Test void frequentServicesRankRealBookingsAndDayPlanSkipsCancelled() throws Exception {
        var services=db.queryForList("SELECT id FROM service_definition ORDER BY id LIMIT 3",Long.class);long customer=records.saveCustomer(null,0,"Klient QA","500006831","Adres QA","",true);
        assertTrue(records.frequentServices().isEmpty());
        long cancelled=0;for(int i=0;i<2;i++)bookService(customer,today,services.get(1),8+i);bookService(customer,today,services.get(0),12);
        for(int i=0;i<3;i++){cancelled=bookService(customer,today,services.get(2),14+i);db.update("UPDATE booking SET status='CANCELLED' WHERE id=?",cancelled);}
        assertEquals(List.of(services.get(1),services.get(0)),records.frequentServices());
        db.update("UPDATE service_definition SET active=FALSE WHERE id=?",services.get(1));assertEquals(List.of(services.get(0)),records.frequentServices());
        mvc.perform(get("/orders/day").param("day",today.toString()).with(user("owner").roles("OWNER"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.visits",hasSize(3))).andExpect(jsonPath("$.visits[*].starts",containsInAnyOrder("08:00","09:00","12:00"))).andExpect(jsonPath("$.visits[0].name",is("Klient QA")));
    }
    long bookService(long customer,LocalDate day,long service,int hour){return Visits.book(records,UUID.randomUUID(),day,LocalTime.of(hour,0),customer,null,null,"Adres QA",Map.of(service,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Ustalenia QA");}
    @Test void publicAssetsAreCachedByContentWhilePrivatePagesAreNot() throws Exception {
        String page=mvc.perform(get("/crm/today").contextPath("/crm").with(user("owner").roles("OWNER"))).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control",containsString("no-store"))).andReturn().getResponse().getContentAsString();
        var link=java.util.regex.Pattern.compile("/crm/css/crm-[0-9a-f]{32}\\.css").matcher(page);assertTrue(link.find());
        mvc.perform(get(link.group()).contextPath("/crm")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("immutable")));
        mvc.perform(get("/crm/pixel/van.svg").contextPath("/crm")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("max-age=86400")));
        // Strona główna nclean.pl prosi o kalendarz bez skrótu w nazwie: stary plik nie może zostać w przeglądarce klienta.
        String calendar="/crm/js/nclean-calendar.js";
        String tag=mvc.perform(get(calendar).contextPath("/crm")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-cache, public"))
                .andReturn().getResponse().getHeader("ETag");
        assertTrue(tag!=null&&tag.matches("W/\"[0-9a-f]{32}\""),tag);
        mvc.perform(get(calendar).contextPath("/crm").header("If-None-Match",tag)).andExpect(status().isNotModified());
        mvc.perform(get(calendar).contextPath("/crm").header("If-None-Match","W/\"inny\"").header("If-Modified-Since","Fri, 01 Jan 2100 00:00:00 GMT")).andExpect(status().isOk());
        String missing=mvc.perform(get("/crm/error").contextPath("/crm").accept(org.springframework.http.MediaType.TEXT_HTML).with(user("owner").roles("OWNER"))
                .requestAttr("jakarta.servlet.error.status_code",404).with(request->{request.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);return request;}))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertTrue(java.util.regex.Pattern.compile("/crm/css/crm-[0-9a-f]{32}\\.css").matcher(missing).find());
        assertFalse(java.util.regex.Pattern.compile("/crm/(css|js)/[a-z-]+\\.(css|js)").matcher(missing).find());
        mvc.perform(get("/crm/sw.js").contextPath("/crm")).andExpect(status().isOk()).andExpect(header().string("Cache-Control",containsString("no-store")));
    }
    @Test void timerStartedFromTodayReturnsThereAndEmptyDayHasNoClosingPrompt() throws Exception {
        mvc.perform(get("/today").with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(not(containsString("lean-next-action"))));
        long id=book(today,"Pomiar QA");
        mvc.perform(get("/today").with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(containsString("Rozpocznij pracę")));
        mvc.perform(post("/work/"+id+"/timer").param("version","0").param("action","start").param("return_to","today").with(user("owner").roles("OWNER")).with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/today"));
        assertNotNull(records.booking(id).get("timer_started"));
        mvc.perform(get("/today").with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(containsString("Trwa pomiar czasu"))).andExpect(content().string(not(containsString("Rozpocznij pracę"))));
    }
    @Test void measuredChemistryBecomesTheMissingStandardOnlyWhenAsked() throws Exception {
        long chemical=db.queryForObject("INSERT INTO chemical(name,package_unit,package_quantity,package_price) VALUES ('Środek QA','l',1,20) RETURNING id",Long.class);
        long service=service();db.update("DELETE FROM service_chemical WHERE service_id=?",service);db.update("UPDATE service_definition SET chemistry_defined=FALSE WHERE id=?",service);
        long first=Visits.book(records,UUID.randomUUID(),today,LocalTime.NOON,null,"Pierwsza QA","500006801","Adres QA",Map.of(service,new BigDecimal("2")),Map.of(),Map.of(),"UNKNOWN","","Ustalenia QA");
        long planned=book(today.plusDays(1),"Zaplanowana QA");
        mvc.perform(get("/work/"+first).with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(containsString("name=\"remember_0\"")));
        finish(first,chemical,"MEASURED","50",false).andExpect(status().isOk());
        assertFalse(defined(service));
        long second=Visits.book(records,UUID.randomUUID(),today,LocalTime.of(14,0),null,"Druga QA","500006802","Adres QA",Map.of(service,new BigDecimal("2")),Map.of(),Map.of(),"UNKNOWN","","Ustalenia QA");
        finish(second,chemical,"MEASURED","50",true).andExpect(status().isOk());
        assertTrue(defined(service));
        assertEquals(new BigDecimal("25.000"),db.queryForObject("SELECT quantity FROM service_chemical WHERE service_id=? AND chemical_id=?",BigDecimal.class,service,chemical));
        // The planned visit keeps its snapshot; a new one takes the standard and needs no chemistry decision.
        assertFalse((Boolean)records.items(planned).get(0).get("forecast_defined"));
        long third=book(today,"Trzecia QA");assertTrue((Boolean)records.items(third).get(0).get("forecast_defined"));
        mvc.perform(get("/work/"+third).with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(not(containsString("name=\"remember_0\""))));
        // A stale screen cannot overwrite the standard. The browser check covers the rollback: this test runs in one transaction.
        finish(third,chemical,"MEASURED","999",true).andExpect(status().is4xxClientError());
        assertEquals(new BigDecimal("25.000"),db.queryForObject("SELECT quantity FROM service_chemical WHERE service_id=? AND chemical_id=?",BigDecimal.class,service,chemical));
        long fourth=book(today,"Czwarta QA");finish(fourth,chemical,"KEEP",null,false).andExpect(status().isOk());
        assertEquals("STANDARD",records.items(fourth).get(0).get("actual_source"));
    }
    @Test void confirmedZeroChemistryCanBecomeTheStandard() throws Exception {
        long service=service();db.update("DELETE FROM service_chemical WHERE service_id=?",service);db.update("UPDATE service_definition SET chemistry_defined=FALSE WHERE id=?",service);
        long id=book(today,"Bez chemii QA");
        finish(id,0,"ZERO",null,true).andExpect(status().isOk());
        assertTrue(defined(service));assertEquals(0,db.queryForObject("SELECT count(*) FROM service_chemical WHERE service_id=?",Integer.class,service));
    }
    private boolean defined(long service){return db.queryForObject("SELECT chemistry_defined FROM service_definition WHERE id=?",Boolean.class,service);}
    private org.springframework.test.web.servlet.ResultActions finish(long id,long chemical,String mode,String amount,boolean remember) throws Exception {
        var request=post("/day-closeout/"+id).with(user("owner").roles("OWNER")).with(csrf()).param("date",today.toString()).param("version",records.booking(id).get("version").toString())
                .param("outcome","DONE").param("final_total","100").param("note","Wykonanie QA").param("chem_0",mode).param("actualVersion_0",records.items(id).get(0).get("actual_version").toString());
        if(amount!=null)request.param("usage_0_"+chemical,amount);if(remember)request.param("remember_0","1");
        return mvc.perform(request);
    }
    @Test void todayShowsEscapedArrangementsOnlyOnTheNextVisit() throws Exception {
        long customer=records.saveCustomer(null,0,"Klient dnia QA","500006813","Adres QA","",true);
        Visits.book(records,UUID.randomUUID(),today,LocalTime.of(9,0),customer,null,null,"Adres QA",Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Winda <b>QA</b>");
        Visits.book(records,UUID.randomUUID(),today,LocalTime.of(12,0),customer,null,null,"Adres QA",Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Późniejsze ustalenia QA");
        mvc.perform(get("/today").with(user("owner").roles("OWNER"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Winda &lt;b&gt;QA&lt;/b&gt;"))).andExpect(content().string(not(containsString("Późniejsze ustalenia QA"))))
                .andExpect(content().string(containsString("Zlecenia · 2")));
    }
    long visit(long customer,LocalDate day,String address,String note){return Visits.book(records,UUID.randomUUID(),day,LocalTime.NOON,customer,null,null,address,Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","",note);}
    @Test void historicalUnknownsRemainUnknownAndOrdinaryBookingsRejectHistoricalPrices() {
        long id=Visits.book(records,UUID.randomUUID(),today.minusDays(1),LocalTime.NOON,null,"","","",Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Dane archiwalne",true,null,"");
        assertNull(records.booking(id).get("final_total"));
        assertThrows(IllegalArgumentException.class,()->Visits.book(records,UUID.randomUUID(),today,LocalTime.NOON,null,"QA","500006801","Adres QA",Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","QA",false,null,"100"));
        assertThrows(IllegalArgumentException.class,()->Visits.book(records,UUID.randomUUID(),today.minusDays(1),LocalTime.NOON,null,"","","",Map.of(service(),BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN",""," ",true,null,"100"));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM booking",Integer.class));
    }
    @Test void focusedCustomerEditorPreservesRejectedFieldsAndVersionConflicts() throws Exception {
        long id=records.saveCustomer(null,0,"Klient QA","500006802","Adres QA","Stałe ustalenia QA",true);
        mvc.perform(get("/customers/"+id+"/edit").with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(content().string(containsString("Stałe ustalenia QA")));
        mvc.perform(post("/customers").with(user("owner").roles("OWNER")).with(csrf()).param("edit_contact","1").param("id",""+id).param("version","0").param("name","Klient QA").param("phone","błędny").param("notes","Moje zachowane ustalenia").param("active","on"))
                .andExpect(status().isBadRequest()).andExpect(view().name("records/customer-editor")).andExpect(content().string(containsString("Moje zachowane ustalenia")));
        assertEquals("Stałe ustalenia QA",records.customer(id).get("notes"));
        mvc.perform(post("/customers").with(user("owner").roles("OWNER")).with(csrf()).param("edit_contact","1").param("id",""+id).param("version","0").param("name","Poprawiony QA").param("phone","500006802").param("notes","Aktualne ustalenia").param("active","on"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/customers/"+id+"?saved=1"));
        mvc.perform(post("/customers").with(user("owner").roles("OWNER")).with(csrf()).param("edit_contact","1").param("id",""+id).param("version","0").param("name","Stara karta").param("phone","500006802").param("notes","Nie nadpisuj").param("active","on"))
                .andExpect(status().isBadRequest()).andExpect(content().string(containsString("Nie nadpisuj")));
        assertEquals("Aktualne ustalenia",records.customer(id).get("notes"));
    }
    @Test void todayPrioritisesPlannedVisitAndKeepsFinishedHistory() throws Exception {
        long done=book(today,"Wykonany QA");Visits.complete(work,done,0,"100","30","Wykonano QA",Map.of(),Map.of(),List.of(),"owner");
        long next=book(today,"Następny QA");
        mvc.perform(get("/today").with(user("owner").roles("OWNER"))).andExpect(status().isOk()).andExpect(model().attribute("nextOrder",hasEntry("id",next)))
                .andExpect(content().string(containsString("Najbliższa wizyta"))).andExpect(content().string(containsString("Zakończone / anulowane (1)"))).andExpect(content().string(not(containsString("Płatności rozliczysz osobno"))));
        assertEquals("PLANNED",records.booking(next).get("status"));
    }
    @Test void quickFinishOnlySelectsIntentAndPostConfirmsPriceOnce() throws Exception {
        long id=book(today,"Do wykonania QA");
        mvc.perform(get("/work/"+id).param("finish","true").param("return_to","today").with(user("owner").roles("OWNER")))
                .andExpect(status().isOk()).andExpect(model().attribute("completionOutcome","DONE")).andExpect(model().attribute("completionReturn","today"));
        assertEquals("PLANNED",records.booking(id).get("status"));
        mvc.perform(post("/day-closeout/"+id).with(user("owner").roles("OWNER")).with(csrf()).param("date",today.toString()).param("version","0").param("outcome","DONE").param("final_total","120").param("note","Wykonanie QA").param("return_to","today"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("/today?date="+today+"&saved="+id));
        assertEquals("DONE",records.booking(id).get("status"));assertEquals(new BigDecimal("120.00"),work.revenue(today,today,"actual"));
        mvc.perform(post("/day-closeout/"+id).with(user("owner").roles("OWNER")).with(csrf()).param("date",today.toString()).param("version","0").param("outcome","DONE").param("final_total","900").param("note","Stara karta").param("return_to","today"))
                .andExpect(status().isBadRequest());assertEquals(new BigDecimal("120.00"),records.booking(id).get("final_total"));
        long future=book(today.plusDays(1),"Jutro QA");mvc.perform(get("/work/"+future).param("finish","true").with(user("owner").roles("OWNER"))).andExpect(model().attributeDoesNotExist("completionOutcome"));
    }
    /** Rendered by the real templates, because a missing field used to fail only while the refused form was drawn again. */
    @Test void emptyFormsAreRefusedWithoutAServerError() throws Exception {
        long visit=book(today.plusDays(2),"Pusty formularz QA");
        for(String path:List.of("/customers","/orders","/orders?calendar=1","/orders/"+visit,"/settings/services","/settings/services/chemicals","/settings/services/category",
                "/fuel/baseline","/fuel/day","/fuel/parameters","/fuel/purchases","/fuel/purchases?entry_mode=full","/settings/costs/month","/settings/costs/fuel","/costs",
                "/equipment/asset","/equipment/counter","/equipment/reading","/equipment/plan","/equipment/execute","/equipment/depreciation","/equipment/standards","/equipment/jobs/usage",
                "/notes","/notes?reminder_config_present=1&reminder_frequency=DAILY","/day-closeout/"+visit+"?date="+today.plusDays(2)+"&version=0&outcome=MOVED","/work/"+visit+"/address","/work/"+visit+"/complete","/work/"+visit+"/timer","/work/"+visit+"/photo-time","/settings/areas"))
            mvc.perform(post(path).with(user("owner").roles("OWNER")).with(csrf())).andExpect(result->assertEquals(400,result.getResponse().getStatus(),path))
                .andExpect(content().string(not(containsString("For input string"))));
        for(String path:List.of("/settings/costs/fuel?day="+today+"&consumption=zły","/settings/costs/month?month="+today.toString().substring(0,7)+"&day="+today+"&name_0=QA&amount_0=zły",
                "/fuel/day?day="+today,"/fuel/parameters?effective_day="+today+"&token="+UUID.randomUUID(),"/fuel/purchases?purchased_at="+today+"T10:00&target=CAR"))
            mvc.perform(post(path).with(user("owner").roles("OWNER")).with(csrf())).andExpect(result->assertEquals(400,result.getResponse().getStatus(),path))
                .andExpect(content().string(allOf(containsString("</html>"),not(containsString("For input string")))));
        mvc.perform(post("/online/hours").with(user("owner").roles("OWNER")).with(csrf())).andExpect(flash().attribute("error","Sprawdź godziny rozpoczęcia i zakończenia."));
    }
    @Test void everyErrorHasOurOwnScreen() throws Exception {
        var owner=user("owner").roles("OWNER");
        for(var error:Map.of(403,"Nie można otworzyć tej strony",404,"Nie można otworzyć tej strony",413,"Zdjęcie jest za duże",500,"Coś poszło nie tak").entrySet())
            mvc.perform(get("/error").accept("text/html").requestAttr("jakarta.servlet.error.status_code",error.getKey()).with(owner))
                .andExpect(status().is(error.getKey())).andExpect(content().string(allOf(containsString(error.getValue()),containsString("Otwórz kalendarz"),containsString("</html>"))));
        // Klient z publicznej rezerwacji dostaje telefon, a nie logowanie.
        mvc.perform(get("/error").accept("text/html").requestAttr("jakarta.servlet.error.status_code",403).requestAttr("jakarta.servlet.error.request_uri","/rezerwacja"))
            .andExpect(content().string(allOf(containsString("Formularz nie został wysłany"),containsString("tel:+48"),not(containsString("Zaloguj się")))));
        var down=new org.springframework.transaction.CannotCreateTransactionException("QA",new java.sql.SQLTransientConnectionException("QA"));
        mvc.perform(get("/error").accept("text/html").requestAttr("jakarta.servlet.error.status_code",500).requestAttr("jakarta.servlet.error.exception",down).with(owner))
            .andExpect(status().isServiceUnavailable()).andExpect(content().string(containsString("Baza danych nie odpowiada")));
        // Znak zerowy w adresie czytał dopiero szablon, więc logowanie kończyło się błędem 500.
        mvc.perform(get(java.net.URI.create("/login?error=%00"))).andExpect(status().isBadRequest());
        mvc.perform(get(java.net.URI.create("/today?queueResult=a%00b")).with(owner)).andExpect(status().isBadRequest());
    }
    @Test void editorAndHistoricalWriteStillRequireOwnerAndCsrf() throws Exception {
        mvc.perform(get("/customers/1/edit")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/customers/1/edit").with(user("staff").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        mvc.perform(post("/orders").with(user("owner").roles("OWNER")).param("historical","true")).andExpect(status().isForbidden());
    }
}
