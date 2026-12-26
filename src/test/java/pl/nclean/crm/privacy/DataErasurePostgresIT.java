package pl.nclean.crm.privacy;

import pl.nclean.crm.support.Visits;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import pl.nclean.crm.backup.BackupStatus;
import pl.nclean.crm.online.OnlineService;
import pl.nclean.crm.online.SalesReport;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.work.DayReviewService;
import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@org.testcontainers.junit.jupiter.Testcontainers
@Transactional
@AutoConfigureMockMvc
@SpringBootTest(properties={"spring.config.location=classpath:/application.yml","spring.profiles.active=integration",
    "crm.admin.username=test-owner","crm.admin.password-hash=$2a$12$....................................................."})
class DataErasurePostgresIT {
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
    @Autowired DataErasure data;
    @Autowired DayReviewService reviews;
    @Autowired SalesReport sales;
    @Autowired OnlineService online;
    @Autowired MockMvc mvc;
    @MockitoBean BackupStatus backup;
    @MockitoBean pl.nclean.crm.online.ContactImport contactImport;
    @MockitoBean pl.nclean.crm.online.BookingNotice bookingNotice;

    private UUID inquiry(String name,String phone,String state,int daysAgo){
        var id=UUID.randomUUID();
        db.update("""
            INSERT INTO contact_inquiry(id,submitted_at,customer_name,phone,email,offer,message,state,channel,landing)
            VALUES(?,now()-?*interval '1 day',?,?,'sekret@example.invalid','Meble','Tajna wiadomosc',?,'GOOGLE_SEO','/')
            """,id,daysAgo,name,phone,state);
        return id;
    }
    private long request(String name,String phone,String state,int daysAgo,boolean photo,UUID contact,Long booking){
        return db.queryForObject("""
            INSERT INTO online_request(token,created_at,customer_name,phone,address,district_id,service_id,quantity,state,requested,photo,contact_id,booking_id)
            SELECT gen_random_uuid(),now()-?*interval '1 day',?,?,'Tajna 7',min(d.id),min(s.id),1,?,?::timestamp,?::bytea,?,?
            FROM district d CROSS JOIN service_definition s RETURNING id
            """,Long.class,daysAgo,name,phone,state,photo?"2026-01-05 10:00":null,photo?new byte[]{1,2,3}:null,contact,booking);
    }
    private long visit(LocalDate day,Long customer,String name,String phone){
        long service=db.queryForObject("SELECT min(id) FROM service_definition",Long.class);
        return Visits.book(records,UUID.randomUUID(),day,LocalTime.NOON,customer,name,phone,"Tajna 7",
            Map.of(service,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Tajna notatka");
    }
    /** Every row of every table as text, so a new column with personal data cannot be forgotten unnoticed. */
    private List<String> tablesWith(String text){
        var found=new ArrayList<String>();
        for(String table:db.queryForList("SELECT table_name FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE'",String.class))
            if(db.queryForObject("SELECT EXISTS(SELECT 1 FROM "+table+" t WHERE position(? in t::text)>0)",Boolean.class,text)) found.add(table);
        return found;
    }

    @Test void brokenConnectionsAreAnnouncedOnToday() throws Exception {
        var owner=user("test-owner").roles("OWNER");
        mvc.perform(get("/today").with(owner)).andExpect(content().string(allOf(not(containsString("nie pobiera teraz")),not(containsString("nie wyszedł")))));
        when(contactImport.unavailable()).thenReturn(true);
        when(bookingNotice.failing()).thenReturn(true);
        mvc.perform(get("/today").with(owner)).andExpect(content().string(allOf(
            containsString("CRM nie pobiera teraz zapytań ze strony"),containsString("E-mail o nowej rezerwacji nie wyszedł"))));
    }

    @Test void lateBackupIsAnnouncedOnTodayAndExplainedWithTheData() throws Exception {
        var owner=user("test-owner").roles("OWNER");
        mvc.perform(get("/today").with(owner)).andExpect(content().string(not(containsString("opii danych"))));
        mvc.perform(get("/settings/data").with(owner)).andExpect(content().string(not(containsString("id=\"backup\""))));
        when(backup.current()).thenReturn(new BackupStatus.Status(LocalDateTime.of(2026,3,2,18,0),false,false));
        mvc.perform(get("/today").with(owner)).andExpect(content().string(not(containsString("02.03.2026"))));
        mvc.perform(get("/settings/data").with(owner)).andExpect(content().string(allOf(containsString("Ostatnia · 02.03.2026 18:00"),not(containsString("Od ponad 3 dni")))));
        when(backup.current()).thenReturn(new BackupStatus.Status(LocalDateTime.of(2026,3,2,18,0),true,false));
        mvc.perform(get("/today").with(owner)).andExpect(content().string(containsString("Ostatnia kopia danych: 02.03.2026. Sprawdź →")));
        mvc.perform(get("/settings/data").with(owner)).andExpect(content().string(containsString("Od ponad 3 dni")));
        when(backup.current()).thenReturn(new BackupStatus.Status(null,true,false));
        mvc.perform(get("/today").with(owner)).andExpect(content().string(containsString("Nie ma kopii danych. Sprawdź →")));
        mvc.perform(get("/settings/data").with(owner)).andExpect(content().string(allOf(containsString("Nie ma jeszcze kopii"),containsString("CRM-PC.ps1"),not(containsString("serwer")))));
        // On a server the owner cannot do anything with the disk or the script.
        when(backup.current()).thenReturn(new BackupStatus.Status(null,true,true));
        mvc.perform(get("/settings/data").with(owner)).andExpect(content().string(allOf(containsString("która opiekuje się serwerem"),not(containsString("CRM-PC.ps1")),not(containsString("pendrive")))));
    }

    @Test void oldRequestsLoseContactDataButStayInTheReport() throws Exception {
        inquiry("Zofia Dawna","600700801","CLOSED",500);
        var both=inquiry("Zofia Obie","600700802","CLOSED",500);
        request("Zofia Obie","+48600700802","DECLINED",100,false,both,null);
        long photo=request("Zofia Foto","+48600700803","DECLINED",500,true,null,null);
        inquiry("Ewa Nowa","600700804","CLOSED",20);
        inquiry("Ewa Otwarta","600700805","WAITING",500);
        var from=BusinessDates.today().minusDays(520); var to=from.plusDays(60);
        var before=sales.results(from,to);
        var old=data.old(12);
        assertEquals(List.of(1,2,1),List.of(old.inquiries(),old.requests(),old.photos()));
        assertThrows(IllegalArgumentException.class,()->data.eraseOld(12,99,"owner"));
        assertThrows(IllegalArgumentException.class,()->data.old(1));
        var owner=user("owner").roles("OWNER");
        mvc.perform(get("/settings/data").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Usuń dane ze zgłoszeń · 3")));
        mvc.perform(post("/settings/data/old").with(owner).with(csrf()).param("months","12").param("expected","3"))
            .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/settings/data/old").with(user("staff").roles("EMPLOYEE")).with(csrf()).param("months","12")
            .param("expected","3").param("confirmed","true")).andExpect(status().isForbidden());
        assertFalse(tablesWith("Zofia").isEmpty());
        mvc.perform(post("/settings/data/old").with(owner).with(csrf()).param("months","12").param("expected","3").param("confirmed","true"))
            .andExpect(flash().attribute("erased",3));
        assertEquals(List.of(),tablesWith("Zofia"));
        assertEquals(List.of(),tablesWith("60070080" + "3"));
        assertEquals(2,db.queryForObject("SELECT count(*) FROM contact_inquiry WHERE customer_name LIKE 'Ewa%' AND message<>''",Integer.class));
        assertEquals(before,sales.results(from,to));
        assertEquals(0,data.old(12).total());
        assertThrows(IllegalArgumentException.class,()->online.restore(photo));
        assertFalse(online.contactState(both,0,"WAITING"));
        mvc.perform(get("/online").param("archive","true").with(owner)).andExpect(status().isOk())
            .andExpect(content().string(not(containsString("Dane usunięte"))));
        mvc.perform(get("/settings/data").with(owner)).andExpect(content().string(containsString("Co usunięto")));
    }

    @Test void customerDataDisappearsEverywhereWhileMoneyAndClosedDaysStay() throws Exception {
        var today=BusinessDates.today();
        long id=visit(today,null,"Zofia Tajna","600700900");
        long customer=(Long)records.booking(id).get("customer_id");
        records.reschedule(id,0,today,LocalTime.NOON,"DONE");
        db.update("""
            UPDATE booking SET final_total=250,completion_note='Tajna uwaga',photo_after_exception='Tajna przyczyna' WHERE id=?
            """,id);
        db.update("INSERT INTO booking_photo(id,request_token,booking_id,stage,original_name,image) VALUES(gen_random_uuid(),gen_random_uuid(),?,'BEFORE','zofia.jpg','abc')",id);
        db.update("INSERT INTO customer_contact(request_token,customer_id,contacted_on,note) VALUES(gen_random_uuid(),?,current_date,'Tajna rozmowa')",customer);
        db.update("INSERT INTO booking_move(booking_id,from_day,to_day,reason) VALUES(?,?,?,'Tajna choroba')",id,today.minusDays(1),today);
        db.update("INSERT INTO removal_audit(kind,entity_id,action,before_data,after_data,actor) SELECT 'booking',id,'REMOVE',to_jsonb(b),to_jsonb(b),'owner' FROM booking b WHERE id=?",id);
        db.update("UPDATE crm_customer SET notes='Tajna notatka',address='Tajna 7',source='REFERRAL',referral_note='Tajna polecajaca' WHERE id=?",customer);
        var contact=inquiry("Zofia Tajna","600 700 900","CLOSED",3);
        request("Zofia Tajna","+48600700900","ACCEPTED",3,true,contact,id);
        inquiry("Zofia Tajna","+48 600-700-900","CLOSED",40);
        // An unrelated client must stay untouched.
        long other=visit(today,null,"Ewa Inna","600700999");
        records.reschedule(other,0,today,LocalTime.of(15,0),"CANCELLED");
        db.update("UPDATE booking SET address='Inna 1',work_note='' WHERE id=?",other);
        db.update("UPDATE crm_customer SET address='Inna 1' WHERE id=?",records.booking(other).get("customer_id"));
        db.update("DELETE FROM booking_audit WHERE booking_id=?",other);
        db.update("DELETE FROM request_replay WHERE entity_id=?",other);
        db.update("UPDATE booking_item SET actual_defined=true WHERE booking_id=?",id);
        var closing=reviews.review(today);
        if(closing.complete()==closing.orders().size()) reviews.close(today,closing.fingerprint(),"owner");
        else db.update("INSERT INTO day_review(day,fingerprint,closed_by) VALUES(?,?,'owner')",today,closing.fingerprint());
        int complete=closing.complete();
        var version=((Number)records.customer(customer).get("version")).longValue();
        var owner=user("owner").roles("OWNER");
        mvc.perform(get("/customers/"+customer).with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Usuń na stałe dane tego klienta")));
        mvc.perform(post("/customers/"+customer+"/erase").with(owner).with(csrf()).param("version",version+""))
            .andExpect(flash().attributeExists("eraseError"));
        mvc.perform(post("/customers/"+customer+"/erase").with(owner).with(csrf()).param("version",(version+5)+"").param("confirmed","true"))
            .andExpect(flash().attributeExists("eraseError"));
        assertFalse(tablesWith("Tajna").isEmpty());
        mvc.perform(post("/customers/"+customer+"/erase").with(owner).with(csrf()).param("version",version+"").param("confirmed","true"))
            .andExpect(redirectedUrl("/customers/"+customer)).andExpect(flash().attributeCount(0));
        for(String secret:List.of("Tajna","Zofia","zofia","600700900","600 700 900","600-700-900","sekret"))
            assertEquals(List.of(),tablesWith(secret),secret);
        var booking=records.booking(id);
        assertEquals(0,new BigDecimal("250").compareTo((BigDecimal)booking.get("final_total")));
        assertEquals("DONE",booking.get("status"));
        assertEquals("Ewa Inna",records.booking(other).get("customer_name"));
        var after=reviews.review(today);
        assertEquals(complete,after.complete());
        assertEquals(after.fingerprint(),db.queryForObject("SELECT fingerprint FROM day_review WHERE day=?",String.class,today));
        mvc.perform(get("/customers/"+customer).with(owner)).andExpect(status().isOk())
            .andExpect(content().string(containsString("Dane klienta usunięto")))
            .andExpect(content().string(not(containsString("Usuń na stałe"))));
        mvc.perform(get("/customers").with(owner)).andExpect(content().string(not(containsString("Dane usunięte"))));
        for(String page:List.of("/work/"+id,"/orders?list=true","/today","/dashboard","/callbacks","/day-closeout?date="+today,"/export/customers.csv","/export/orders.csv"))
            mvc.perform(get(java.net.URI.create(page)).with(owner)).andExpect(status().isOk());
    }

    @Test void plannedVisitOpenRequestAndSharedNumberAreRespected(){
        var today=BusinessDates.today();
        long planned=visit(today.plusDays(3),null,"Plan","600700910");
        long customer=(Long)records.booking(planned).get("customer_id");
        assertTrue(data.blocked(customer).contains("zaplanowaną wizytę"));
        assertThrows(IllegalArgumentException.class,()->data.eraseCustomer(customer,0,"owner"));
        records.reschedule(planned,0,today.plusDays(3),LocalTime.NOON,"CANCELLED");
        var open=inquiry("Plan","600700910","WAITING",1);
        assertTrue(data.blocked(customer).contains("otwarte zgłoszenie"));
        // With a second card on this number the request may belong to the other person, so it is left alone.
        db.update("INSERT INTO crm_customer(name,phone) SELECT 'Drugi',phone FROM crm_customer WHERE id=?",customer);
        assertEquals("",data.blocked(customer));
        data.eraseCustomer(customer,((Number)records.customer(customer).get("version")).longValue(),"owner");
        assertEquals("Plan",db.queryForObject("SELECT customer_name FROM contact_inquiry WHERE id=?",String.class,open));
        assertEquals("Drugi",records.customers("600700910").get(0).get("name"));
    }
}
