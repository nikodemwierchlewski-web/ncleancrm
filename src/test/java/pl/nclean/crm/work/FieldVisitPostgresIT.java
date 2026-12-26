package pl.nclean.crm.work;

import pl.nclean.crm.support.Visits;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.shared.BusinessDates;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.testcontainers.junit.jupiter.Testcontainers
@Transactional
@AutoConfigureMockMvc
@SpringBootTest(properties={"spring.config.location=classpath:/application.yml","spring.profiles.active=integration","crm.online.public=true",
    "crm.admin.username=test-owner","crm.admin.password-hash=$2a$12$....................................................."})
class FieldVisitPostgresIT {
    @org.testcontainers.junit.jupiter.Container static final org.testcontainers.containers.PostgreSQLContainer<?> PG=
        new org.testcontainers.containers.PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57");
    @org.springframework.test.context.DynamicPropertySource
    static void database(org.springframework.test.context.DynamicPropertyRegistry r){
        r.add("spring.datasource.url",PG::getJdbcUrl);
        r.add("spring.datasource.username",PG::getUsername);
        r.add("spring.datasource.password",PG::getPassword);
    }
    @Autowired JdbcTemplate db;
    @Autowired CrmRecords records;
    @Autowired MockMvc mvc;
    @Autowired WorkService work;
    @Autowired DayReviewService reviews;
    @Autowired AftercareService care;
    @Test void followupNeedsCompletedVisitAndDeliberateConfirmation() throws Exception {
        var today=BusinessDates.today();
        var owner=user("owner").roles("OWNER");
        long service=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        long id=Visits.book(records,UUID.randomUUID(),today,LocalTime.NOON,null,"Anna","700000000","Test",
            Map.of(service,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
        long customer=(Long)work.order(id).get("customer_id");
        String url="/work/"+id;
        var token=UUID.randomUUID();
        mvc.perform(get(url).with(owner)).andExpect(content().string(org.hamcrest.Matchers.not(containsString("id=\"aftercare\""))));
        assertFalse(care.record(id,0,AftercareService.Kind.CARE,token,false));
        records.reschedule(id,0,today,LocalTime.NOON,"DONE");
        var version=work.order(id).get("version").toString();
        mvc.perform(get("/today").param("saved",""+id).with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString(url+"#aftercare")));
        mvc.perform(get(url).with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Najbliższe przypomnienie")))
            .andExpect(content().string(containsString(AftercareService.PROFILE)));
        assertTrue(care.history(customer).isEmpty());
        for(String expected:List.of("saved","stale")){
            mvc.perform(post(url+"/aftercare").with(owner).with(csrf()).param("version",version)
                .param("kind","REVIEW").param("confirmation",token.toString()).param("undo","false"))
                .andExpect(redirectedUrl(url+"?followup="+expected+"#aftercare"));
        }
        assertEquals(1,care.history(customer).size());
        long nextVisit=Visits.book(records,UUID.randomUUID(),today.plusDays(2),LocalTime.NOON,customer,null,null,"Test",
            Map.of(service,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
        assertNotNull(care.panel(nextVisit,customer).previousReview());
        assertTrue(care.panel(id,customer).reminder().contains("już zaplanowana"));
        mvc.perform(get("/customers/"+customer).with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Prośba o opinię Google")));
        mvc.perform(get(url).with(owner)).andExpect(content().string(containsString("Cofnij oznaczenie")));
        db.update("UPDATE crm_customer SET callbacks_paused=true WHERE id=?",customer);
        mvc.perform(get(url).with(owner)).andExpect(content().string(containsString("Kontakt wstrzymany")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("data-copy-quote"))));
        assertFalse(care.record(id,Long.parseLong(version),AftercareService.Kind.CARE,UUID.randomUUID(),false));
        assertFalse(care.record(id,Long.parseLong(version),AftercareService.Kind.REVIEW,UUID.randomUUID(),true));
        assertTrue(care.record(id,Long.parseLong(version),AftercareService.Kind.REVIEW,token,true));
        assertTrue(care.history(customer).isEmpty());
    }
    @Test void ownerPrioritiesStayOnTodayAndRejectStaleChanges() throws Exception {
        var owner=user("owner").roles("OWNER");
        var id=UUID.randomUUID();
        db.update("""
            INSERT INTO contact_inquiry(id,submitted_at,customer_name,phone,email,offer,message)
            VALUES (?,now(),'Anna <Test>','600 001 100','a@example.invalid','Kanapa','Wycena')
            """,id);
        var request=db.queryForObject("""
            INSERT INTO online_request(token,customer_name,phone,address,district_id,service_id,quantity,state)
            SELECT gen_random_uuid(),'Jan','+48600001001','Test',min(d.id),min(s.id),1,'AWAITING_REPLY'
            FROM district d CROSS JOIN service_definition s RETURNING id
            """,Long.class);
        db.update("""
            INSERT INTO online_quote_line(request_id,revision,service_id,name,quantity,unit,price,base)
            SELECT id,0,service_id,'Test',2,'szt',75,75 FROM online_request WHERE id=?
            """,request);
        mvc.perform(get("/today").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Anna &lt;Test&gt;")))
            .andExpect(content().string(containsString("tel:600001100")))
            .andExpect(content().string(containsString("/online/contact/"+id+"/quote")))
            .andExpect(content().string(containsString("Wycena · 150,00\u00a0zł")))
            .andExpect(content().string(containsString("/online?open="+request+"#request-"+request)));
        String url="/today/queue/contact/"+id;
        mvc.perform(post(url).with(owner)).andExpect(status().isForbidden());
        mvc.perform(post(url).with(user("staff").roles("EMPLOYEE")).with(csrf())).andExpect(status().isForbidden());
        for(String expected:List.of("updated","stale")){
            mvc.perform(post(url).with(owner).with(csrf()).param("revision","0").param("awaiting","true"))
                .andExpect(redirectedUrl("/today?queueResult="+expected+"#today-actions"));
            mvc.perform(post("/today/queue/request/"+request).with(owner).with(csrf()).param("revision","0").param("awaiting","false"))
                .andExpect(redirectedUrl("/today?queueResult="+expected+"#today-actions"));
        }
        assertEquals("AWAITING_REPLY",db.queryForObject("SELECT state FROM contact_inquiry WHERE id=?",String.class,id));
        assertEquals("WAITING",db.queryForObject("SELECT state FROM online_request WHERE id=?",String.class,request));
        mvc.perform(get("/today").with(owner).param("date",BusinessDates.today().minusDays(1).toString()))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(containsString("tel:600001100"))));
    }


    @Test void timerPhotosAndSettlement() throws Exception {
        var today=BusinessDates.today();
        var owner=user("owner").roles("OWNER");
        long service=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        long id=Visits.book(records,UUID.randomUUID(),today,LocalTime.NOON,null,"Test","700000000","Test",Map.of(service,BigDecimal.ONE),
            Map.of(service,BigDecimal.TEN),Map.of(),"UNKNOWN","","Test");
        String url="/work/"+id;
        mvc.perform(get("/today").with(owner)).andExpect(status().isOk()).andExpect(content().string(containsString("Rozpocznij pracę")));
        mvc.perform(post(url+"/timer").with(owner).with(csrf()).param("field","true").param("action","start").param("version","0"))
            .andExpect(redirectedUrl(url+"?return_to=today&camera=BEFORE"));
        mvc.perform(get(url).param("camera","BEFORE").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("data-visit-clock"))).andExpect(content().string(containsString("data-open-finish")));
        db.update("UPDATE booking SET timer_started=current_timestamp-interval '12 minutes' WHERE id=?",id);
        var image=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(30,30,1),"png",image);
        int version=1;
        for(var stage:List.of("BEFORE","AFTER")){
            var file=new org.springframework.mock.web.MockMultipartFile("image","test.png","image/png",image.toByteArray());
            mvc.perform(multipart(url+"/photos").file(file).with(owner).with(csrf()).param("stage",stage)
                .param("version",""+version++).param("token",UUID.randomUUID().toString())).andExpect(status().isOk());
        }
        mvc.perform(get(url).param("finish","true").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Przed 1 · Po 1")));
        var item=records.items(id).get(0);
        mvc.perform(post("/day-closeout/"+id).with(owner).with(csrf()).param("outcome","DONE").param("date",today.toString())
            .param("version","3").param("no_notes","on").param("final_total","10").param("return_to","today")
            .param("chem_"+item.get("position"),"ZERO").param("actualVersion_"+item.get("position"),item.get("actual_version").toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("/today?date="+today+"&saved="+id));
        var order=work.order(id);
        assertEquals("DONE",order.get("status"));
        assertEquals("TIMER",order.get("work_time_source"));
        assertNull(order.get("timer_started"));
        assertTrue(((Number)order.get("work_minutes")).intValue()>=12);
        assertEquals(1,reviews.review(today).complete());
    }

    @Autowired pl.nclean.crm.context.ContextService contacts;

    @Test void callbacksHandleIndependentServicesManualDateAndNextVisit() throws Exception {
        var today=BusinessDates.today();
        var owner=user("owner").roles("OWNER");
        long a=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        long b=db.queryForObject("SELECT max(id) FROM service_definition",Long.class);
        db.update("UPDATE service_definition SET callback_months=6 WHERE id IN (?,?)",a,b);
        long id=Visits.book(records,UUID.randomUUID(),today.minusMonths(4),LocalTime.NOON,null,"Test Powrotu","700000000","Test",
            Map.of(a,BigDecimal.ONE,b,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
        records.reschedule(id,0,today.minusMonths(4),LocalTime.NOON,"DONE");
        long customer=(Long)work.order(id).get("customer_id");
        assertEquals(0,contacts.dueCount());
        db.update("UPDATE crm_customer SET contact_due=?,callback_set_on=? WHERE id=?",today,today.minusDays(2),customer);
        assertEquals(1,contacts.dueCount());
        assertEquals(false,contacts.priorityCallbacks().get(0).get("overdue"));
        db.update("UPDATE crm_customer SET contact_due=NULL WHERE id=?",customer);
        mvc.perform(post("/callbacks/service/"+a).with(owner).with(csrf()).param("previous","6").param("months","3"))
            .andExpect(redirectedUrl("/callbacks?settings=1"));
        assertEquals(1,contacts.dueCount());
        assertThrows(IllegalArgumentException.class,()->contacts.interval(a,6,2));
        contacts.interval(b,6,4);
        assertEquals(1,contacts.dueCount());
        mvc.perform(get("/callbacks").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("repeat="+id)))
            .andExpect(content().string(containsString("Kopiuj wiadomość")));
        mvc.perform(get("/today").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Ponowny kontakt · 1")));
        String url="/callbacks/"+customer;
        var token=UUID.randomUUID();
        for(int i=0;i<2;i++){
            mvc.perform(post(url).with(owner).with(csrf()).param("version","0").param("token",token.toString())
                .param("delay","7")).andExpect(redirectedUrl("/callbacks?saved=1"));
        }
        assertEquals(0,contacts.dueCount());
        assertNull(records.customer(customer).get("last_contact"));
        assertEquals(1,contacts.contacts(customer).size());
        assertEquals(today.plusDays(7).toString(),records.customer(customer).get("contact_due").toString());
        contacts.contact(customer,1,UUID.randomUUID(),today.plusDays(2),"Po południu","INTERESTED");
        assertEquals(today.toString(),records.customer(customer).get("last_contact").toString());
        mvc.perform(get("/customers/"+customer).with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Zainteresowanie")))
            .andExpect(content().string(containsString("Po południu")));
        contacts.contact(customer,2,UUID.randomUUID(),null,"","PAUSE");
        assertEquals(0,contacts.dueCount());
        assertThrows(IllegalArgumentException.class,()->contacts.contact(customer,3,UUID.randomUUID(),today.plusDays(1),"","CONTACT"));
        contacts.contact(customer,3,UUID.randomUUID(),null,"","RESUME");
        assertEquals(1,contacts.dueCount());
        long next=Visits.book(records,UUID.randomUUID(),today.plusDays(2),LocalTime.NOON,customer,null,null,"Test",
            Map.of(a,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
        assertEquals(0,contacts.dueCount());
        records.reschedule(next,0,today.plusDays(2),LocalTime.NOON,"CANCELLED");
        assertEquals(1,contacts.dueCount());
        records.reschedule(next,1,today,LocalTime.NOON,"DONE");
        assertEquals(1,contacts.dueCount());
        assertEquals(id,contacts.callbacks(0).get(0).get("booking_id"));
        db.update("UPDATE crm_customer SET contact_due=?,callback_set_on=? WHERE id=?",today.minusDays(1),today,customer);
        var due=contacts.priorityCallbacks().get(0);
        assertEquals(true,due.get("overdue"));
        for(int i=0;i<2;i++)mvc.perform(post(url).with(owner).with(csrf()).param("version",due.get("version").toString())
            .param("token",due.get("token").toString()).param("delay","1").param("fromToday","true"))
            .andExpect(redirectedUrl("/today?queueResult=postponed#today-actions"));
        assertEquals(0,contacts.dueCount());
    }

    @Test void callbacksComeInPagesAndSavingKeepsThePage() throws Exception {
        var today=BusinessDates.today();
        var owner=user("owner").roles("OWNER");
        long service=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        db.update("UPDATE service_definition SET callback_months=6 WHERE id=?",service);
        for(int i=0;i<26;i++){
            // Co cztery dni: 30 i 31 marca po pół roku dają ten sam 30 września, a wtedy kolejność ustala numer klienta.
            var day=today.minusMonths(8).minusDays(4*i);
            long id=Visits.book(records,UUID.randomUUID(),day,LocalTime.NOON,null,"Klient "+i,"6000002"+(10+i),"Test",
                Map.of(service,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
            records.reschedule(id,0,day,LocalTime.NOON,"DONE");
        }
        assertEquals(25,contacts.callbacks(0).size());
        assertEquals("Klient 25",contacts.callbacks(0).get(0).get("name"));
        mvc.perform(get("/callbacks").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("26\u00a0klientów do kontaktu")))
            .andExpect(content().string(containsString("/callbacks?page=1")));
        var newest=contacts.callbacks(1).get(0);
        assertEquals("Klient 0",newest.get("name"));
        mvc.perform(post("/callbacks/"+newest.get("id")).with(owner).with(csrf()).param("version",newest.get("version").toString())
            .param("token",UUID.randomUUID().toString()).param("delay","7").param("page","1"))
            .andExpect(redirectedUrl("/callbacks?saved=1&page=1"));
        // Druga strona jest już pusta, więc widać pierwszą zamiast „nie ma zaległych kontaktów”.
        mvc.perform(get("/callbacks").with(owner).param("saved","1").param("page","1")).andExpect(status().isOk())
            .andExpect(content().string(containsString("25\u00a0klientów do kontaktu")))
            .andExpect(content().string(containsString("Klient 25")));
    }

    @Autowired pl.nclean.crm.online.SalesReport sales;
    @Autowired pl.nclean.crm.online.SalesBreakdown breakdown;

    @Test void convertedContactStaysInOriginalDateRangeAndCountsOnce() throws Exception {
        var day=java.time.LocalDate.of(2026,3,29);
        var received=day.atTime(23,59).atZone(BusinessDates.WARSAW).toOffsetDateTime();
        var later=day.plusDays(1).atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime();
        var lead=UUID.randomUUID();
        db.update("""
            INSERT INTO contact_inquiry(id,submitted_at,customer_name,phone,email,offer,message,state)
            VALUES (?,?,'Test','700000001','a@example.invalid','','','CLOSED'),
                   (gen_random_uuid(),?,'Test','700000002','b@example.invalid','','','WAITING')
            """,lead,received,received);
        db.update("""
            INSERT INTO online_request(token,contact_id,created_at,customer_name,phone,address,district_id,service_id,quantity,state,revision)
            SELECT gen_random_uuid(),?,?,'Test','700000001','Test',min(d.id),min(s.id),1,'AWAITING_REPLY',1
            FROM district d CROSS JOIN service_definition s
            """,lead,later);
        db.update("""
            INSERT INTO online_quote_line(request_id,revision,service_id,name,quantity,unit,price,base)
            SELECT id,revision,service_id,'Test',1,'szt',75,75 FROM online_request WHERE contact_id=?
            """,lead);
        var report=sales.results(day,day);
        assertEquals(2,report.total().requests());
        assertEquals(1,report.total().waiting());
        assertEquals(1,report.total().pendingQuotes());
        assertEquals(0,report.total().declined());
        assertEquals("Formularz kontaktowy",report.forms().get(0).label());
        assertEquals("Nie wybrano usługi",report.services().get(0).label());
        assertEquals(0,sales.results(day.plusDays(1),day.plusDays(1)).total().requests());
    }

    @Test void completedBreakdownReconcilesMixedVisitsAndChemistry() throws Exception {
        var day=BusinessDates.today().minusDays(3);
        long a=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        long b=db.queryForObject("SELECT max(id) FROM service_definition",Long.class);
        long customer=records.saveCustomer(null,0,"Anna","700000000","Test","",true);
        db.update("UPDATE crm_customer SET source='GOOGLE' WHERE id=?",customer);
        for(var when:List.of(day.minusDays(1),day,day.plusDays(1))){
            long id=Visits.book(records,UUID.randomUUID(),when,LocalTime.NOON,customer,null,null,"Test",
                Map.of(a,BigDecimal.ONE,b,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
            db.update("UPDATE booking SET status='DONE',final_total=200,route_district_id=(SELECT min(id) FROM district) WHERE id=?",id);
            db.update("""
                UPDATE booking_item SET actual_defined=true,actual_source='MEASURED',
                    final_amount=CASE WHEN service_id=? THEN 80 ELSE 120 END WHERE booking_id=?
                """,a,id);
            for(int cost:List.of(3,7)){
                long chemical=db.queryForObject("""
                    INSERT INTO chemical(name,package_unit,package_quantity,package_price)
                    VALUES('Test','ml',100,10) RETURNING id
                    """,Long.class);
                db.update("""
                    INSERT INTO booking_actual_chemical(booking_id,item_position,chemical_id,name,unit,quantity,amount)
                    SELECT booking_id,position,?,'Test','ml',1,? FROM booking_item WHERE booking_id=? AND service_id=?
                    """,chemical,cost,id,a);
            }
        }
        var end=day.plusDays(1);
        var r=breakdown.completed(day,end);
        assertEquals(2,r.total().visits());
        assertEquals(1,r.total().clients());
        assertEquals(1,r.total().returning());
        assertEquals("Google, nie wiem skąd",r.sources().get(0).label());
        assertEquals(new BigDecimal("380.00"),r.sources().get(0).remaining());
        assertEquals(new BigDecimal("400.00"),r.districts().get(0).revenue());
        assertEquals(new BigDecimal("240.00"),r.services().get(0).revenue());
        assertEquals(new BigDecimal("140.00"),r.services().get(1).remaining());
        mvc.perform(get("/online/results").with(user("owner").roles("OWNER")).param("from",day.toString()).param("to",end.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Google, nie wiem skąd")))
            .andExpect(content().string(containsString("Powracający · 1")))
            .andExpect(content().string(containsString("Po chemii · 380,00 zł")));
        db.update("UPDATE booking_item SET final_amount=NULL,actual_defined=false WHERE booking_id IN (SELECT id FROM booking WHERE day=?)",day);
        var partial=breakdown.completed(day,end);
        assertEquals(1,partial.total().missing());
        assertNull(partial.sources().get(0).remaining());
        assertEquals(new BigDecimal("200.00"),partial.services().stream()
            .filter(s->s.label().equals("Bez podziału ceny")).findFirst().orElseThrow().revenue());
        db.update("UPDATE booking SET final_total=NULL WHERE day=?",end);
        var incomplete=breakdown.completed(day,end);
        assertEquals(1,incomplete.total().unpriced());
        assertEquals(new BigDecimal("200.00"),incomplete.total().revenue());
    }

    @Test void customerSourceAndInquirySourceStaySeparateAndVisitCountsOnce() throws Exception {
        var day=BusinessDates.today().minusDays(2);
        var received=day.atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime();
        long service=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        long customer=records.saveCustomer(null,0,"Anna","700000009","Test","",true);
        db.update("UPDATE crm_customer SET source='REFERRAL' WHERE id=?",customer);
        long visit=Visits.book(records,UUID.randomUUID(),day,LocalTime.NOON,customer,null,null,"Test",
            Map.of(service,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
        long byPhone=Visits.book(records,UUID.randomUUID(),day,LocalTime.of(16,0),customer,null,null,"Test",
            Map.of(service,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
        db.update("UPDATE booking SET status='DONE',final_total=300 WHERE id IN (?,?)",visit,byPhone);
        var lead=UUID.randomUUID();
        // The same person wrote twice. One message became a quote and then the visit.
        db.update("""
            INSERT INTO contact_inquiry(id,submitted_at,customer_name,phone,email,offer,message,state,channel,landing)
            VALUES (?,?,'Anna','700 000 009','a@example.invalid','Pranie tapicerki meblowej','','CLOSED','GOOGLE_ADS','/meble'),
                   (gen_random_uuid(),?,'Anna','+48700000009','a@example.invalid','','','CLOSED','GOOGLE_SEO','/')
            """,lead,received,received);
        db.update("""
            INSERT INTO online_request(token,contact_id,created_at,customer_name,phone,address,district_id,service_id,quantity,
                state,revision,booking_id,channel,landing)
            SELECT gen_random_uuid(),?,?,'Anna','+48700000009','Test',min(id),?,1,'ACCEPTED',2,?,'GOOGLE_ADS','/meble' FROM district
            """,lead,received,service,visit);
        for(int revision:List.of(1,2)) db.update("""
            INSERT INTO online_quote_line(request_id,revision,service_id,name,quantity,unit,price,base)
            SELECT id,?,service_id,'Test',1,'szt',900,900 FROM online_request WHERE contact_id=?
            """,revision,lead);
        var report=sales.results(day,day);
        assertEquals(2,report.total().requests());
        assertEquals(1,report.total().phones());
        assertEquals(new BigDecimal("300.00"),report.total().revenue());
        var ads=report.channels().stream().filter(r->r.label().equals("Reklama Google")).findFirst().orElseThrow();
        assertEquals(1,ads.requests());
        assertEquals(new BigDecimal("300.00"),ads.revenue());
        assertEquals(Set.of("/meble","Strona główna"),report.landings().stream().map(r->r.label()).collect(java.util.stream.Collectors.toSet()));
        assertEquals(Set.of("Pranie tapicerki meblowej","Nie wybrano usługi"),
            report.services().stream().map(r->r.label()).collect(java.util.stream.Collectors.toSet()));
        var done=breakdown.completed(day,day);
        assertEquals(new BigDecimal("600.00"),done.total().revenue());
        assertEquals("Polecenie",done.sources().get(0).label());
        assertEquals(2,done.sources().get(0).visits());
        assertEquals(Map.of("Reklama Google",1L,"Bez zgłoszenia online",1L),
            done.channels().stream().collect(java.util.stream.Collectors.toMap(r->r.label(),r->r.visits())));
        mvc.perform(get("/online/results").with(user("owner").roles("OWNER")).param("from",day.toString()).param("to",day.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Różne numery telefonu · 1")))
            .andExpect(content().string(containsString("Bez zgłoszenia online")));
    }

    @Autowired pl.nclean.crm.online.PhoneClicks phones;

    @Test void phoneClicksAreAnonymousDailySumsWithLimits() throws Exception {
        db.update("DELETE FROM phone_click");
        var today=BusinessDates.today();
        String url="/rezerwacja/telefon";
        for(int i=0;i<2;i++) mvc.perform(post(url).param("_z","GOOGLE_ADS~/wroclaw/pranie-tapicerki-krzyki")
            .header("Sec-Fetch-Site","same-origin")).andExpect(status().isNoContent());
        mvc.perform(post(url).param("_z","<script>")).andExpect(status().isNoContent());
        mvc.perform(post(url)).andExpect(status().isNoContent());
        // Other websites and the owner do not count.
        mvc.perform(post(url).param("_z","DIRECT~/").header("Sec-Fetch-Site","cross-site")).andExpect(status().isNoContent());
        mvc.perform(post(url).param("_z","DIRECT~/").with(user("owner").roles("OWNER"))).andExpect(status().isNoContent());
        mvc.perform(get(url)).andExpect(status().is3xxRedirection());
        var report=phones.report(today,today);
        assertEquals(4,report.total());
        assertEquals(Map.of("Reklama Google",2L,"Nieustalone",2L),report.channels().stream()
            .collect(java.util.stream.Collectors.toMap(r->r.label(),r->r.clicks())));
        assertEquals("/wroclaw/pranie-tapicerki-krzyki",report.landings().get(0).label());
        assertEquals(0,phones.report(today.minusDays(9),today.minusDays(1)).total());
        mvc.perform(get("/online/results").with(user("owner").roles("OWNER"))).andExpect(status().isOk())
            .andExpect(content().string(containsString("Kliknięcia numeru · 4")))
            .andExpect(content().string(containsString("Reklama Google · 2")));
        // Invented pages and endless clicks cannot grow the table or the sum.
        db.update("INSERT INTO phone_click SELECT ?,'DIRECT','/'||n,1 FROM generate_series(1,300) n",today);
        db.update("UPDATE phone_click SET clicks=500 WHERE channel='GOOGLE_ADS'");
        for(var origin:List.of("DIRECT~/nowa","DIRECT~/inna","GOOGLE_ADS~/wroclaw/pranie-tapicerki-krzyki"))
            mvc.perform(post(url).param("_z",origin)).andExpect(status().isNoContent());
        assertEquals(304,db.queryForObject("SELECT count(*) FROM phone_click",Integer.class));
        assertEquals(500,db.queryForObject("SELECT max(clicks) FROM phone_click",Integer.class));
        db.update("DELETE FROM phone_click");
    }

    @Test void onlineSalesCountWholeRequestsAndConfirmedRevenueOnly() throws Exception {
        var day=BusinessDates.today().minusDays(7);
        var owner=user("owner").roles("OWNER");
        String url="/online/results";
        mvc.perform(get(url).with(user("guest").roles("EMPLOYEE"))).andExpect(status().isForbidden());
        mvc.perform(get(url).with(owner)).andExpect(content().string(containsString("Brak zgłoszeń")));
        assertThrows(IllegalArgumentException.class,()->sales.results(day,day.minusDays(1)));
        assertThrows(IllegalArgumentException.class,()->sales.results(day,day.plusDays(366)));
        long a=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        long b=db.queryForObject("SELECT max(id) FROM service_definition",Long.class);
        long district=db.queryForObject("SELECT min(id) FROM district",Long.class);
        var start=day.atStartOfDay(BusinessDates.WARSAW).toOffsetDateTime();
        for(String state:List.of("WAITING","AWAITING_REPLY","DECLINED","DONE","NO_PRICE","CANCELLED","PLANNED","OUTSIDE")){
            Long id=null;
            String request=state;
            if(state.equals("OUTSIDE"))request="WAITING";
            else if(!Set.of("WAITING","AWAITING_REPLY","DECLINED").contains(state)){
                id=Visits.book(records,UUID.randomUUID(),day.plusDays(1),LocalTime.NOON,null,"Test","700000000","Test",
                    Map.of(a,BigDecimal.ONE,b,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
                db.update("UPDATE booking SET status=?,final_total=? WHERE id=?",state.equals("NO_PRICE")?"DONE":state,
                    state.equals("DONE")?new BigDecimal("1250.14"):null,id);
                request="ACCEPTED";
            }
            db.update("""
                INSERT INTO online_request(token,created_at,customer_name,phone,address,district_id,service_id,quantity,state,booking_id)
                VALUES(?,?,'Test','700000000','Test',?,?,1,?,?)
                """,UUID.randomUUID(),state.equals("OUTSIDE")?start.plusDays(1):start,district,a,request,id);
        }
        var report=sales.results(day,day);
        assertEquals(1,report.services().size());
        var total=report.total();
        assertEquals(1,total.phones());
        assertEquals(7,total.requests());
        assertEquals(4,total.booked());
        assertEquals(1,total.cancelled());
        assertEquals(2,total.completed());
        assertEquals(1,total.unconfirmed());
        assertEquals(new BigDecimal("1250.14"),total.revenue());
        for(var rows:List.of(report.services(),report.channels(),report.landings(),report.forms()))
            assertEquals(total.revenue(),rows.get(0).revenue());
        assertEquals("57,1%",total.conversion());
        mvc.perform(get(url).with(owner).param("from",day.toString()).param("to",day.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("57,1%")))
            .andExpect(content().string(containsString("250,14 zł")));
    }

    @Test void homepageCalendarThroughCrmPath() throws Exception {
        db.update("UPDATE online_hours SET enabled=true,opens='08:00',closes='19:00'");
        String url="/crm/rezerwacja";
        long service=db.queryForObject("SELECT min(id) FROM service_definition WHERE active",Long.class);
        long area=db.queryForObject("SELECT min(id) FROM district WHERE active",Long.class);
        long extra=db.queryForObject("SELECT max(id) FROM service_definition WHERE active",Long.class);
        db.update("UPDATE service_definition SET minutes=30 WHERE id IN (?,?)",service,extra);
        String query="?service="+service+"&area="+area+"&qty=1&extra_"+extra+"=2";
        mvc.perform(get(url+"?sent=1").contextPath("/crm"))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Dziękujemy za zgłoszenie"))));
        mvc.perform(get(url+"/kalendarz").contextPath("/crm")).andExpect(status().isOk())
            .andExpect(jsonPath("$.demo").value(false)).andExpect(jsonPath("$.services[0].label").exists())
            .andExpect(jsonPath("$.services[0].label").value("Kanapa / sofa")).andExpect(jsonPath("$.services[0].price").value(120))
            .andExpect(jsonPath("$.services[0].unit").value("szt.")).andExpect(jsonPath("$.services[0].group").value("Tapicerka meblowa"))
            .andExpect(jsonPath("$.services[0].minutes").doesNotExist())
            .andExpect(jsonPath("$.days.length()").value(21)).andExpect(jsonPath("$.discount").value(10))
            .andExpect(jsonPath("$.days[0].near").isArray())
            // Paint polishing is quoted first, so the client does not pick its hour here or in the plain form.
            .andExpect(jsonPath("$.services[*].label",org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("Korekta lakieru"))))
            .andExpect(jsonPath("$.quoted[0]").value("Korekta lakieru"));
        mvc.perform(get(url).contextPath("/crm")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("lakieru"))));
        var data=mvc.perform(get(url+"/kalendarz"+query).contextPath("/crm"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.slots[0].rank").doesNotExist())
            .andExpect(jsonPath("$.minutes").value(90))
            .andExpect(jsonPath("$.slots[0].free").exists()).andExpect(jsonPath("$.suggested").isString())
            .andReturn().getResponse().getContentAsString();
        var slots=tools.jackson.databind.json.JsonMapper.shared().readTree(data).get("slots");
        var chosen=slots.get(slots.size()-1).get("time").asText();
        mvc.perform(get(url+query).contextPath("/crm").param("preferred",chosen))
            .andExpect(model().attribute("suggestion",java.time.LocalDateTime.parse(chosen)))
            .andExpect(content().string(containsString("/crm/rezerwacja")))
            .andExpect(content().string(containsString("href=\"/\"")))
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Podgląd testowy"))));
        mvc.perform(get(url+query).contextPath("/crm").param("preferred","2001-01-01T10:00"))
            .andExpect(model().attribute("slotExpired",true));
        mvc.perform(get(url+query).contextPath("/crm").param("preferred","ask"))
            .andExpect(model().attribute("suggestion",org.hamcrest.Matchers.nullValue()));
        mvc.perform(post(url).contextPath("/crm")).andExpect(status().isForbidden());
        mvc.perform(get("/crm/online").contextPath("/crm")).andExpect(status().is3xxRedirection());
        var image=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(30,30,1),"png",image);
        var file=new org.springframework.mock.web.MockMultipartFile("photo","test.png","image/png",image.toByteArray());
        var result=mvc.perform(multipart(url).file(file).contextPath("/crm").with(csrf()).param("extra_"+extra,"2")
            .param("service",""+service).param("area",""+area).param("qty","1").param("slot",chosen)
            .param("token",UUID.randomUUID().toString()).param("name","Test").param("phone","700000000").param("address","Test"))
             .andExpect(redirectedUrl("/crm/rezerwacja?sent=1")).andExpect(flash().attribute("submitted",true)).andReturn();
        mvc.perform(get(url+"?sent=1").contextPath("/crm").session((org.springframework.mock.web.MockHttpSession)result.getRequest().getSession()))
            .andExpect(content().string(containsString("Dziękujemy za zgłoszenie")))
            .andExpect(content().string(containsString("Godzina czeka na potwierdzenie")));
        assertEquals(2,db.queryForObject("SELECT count(*) FROM online_quote_line WHERE revision=0",Integer.class));
        assertEquals(1,db.queryForObject("SELECT count(*) FROM online_request WHERE state='WAITING' AND photo IS NOT NULL AND booking_id IS NULL",Integer.class));
        var request=db.queryForObject("SELECT max(id) FROM online_request",Long.class);
        mvc.perform(get("/crm/online").contextPath("/crm").param("open",request.toString()).with(user("owner").roles("OWNER")))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Edytuj wycenę")));
    }
}
