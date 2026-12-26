package pl.nclean.crm.online;

import pl.nclean.crm.support.Visits;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.records.CrmRecords;
import pl.nclean.crm.shared.PolishHolidays;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OnlineQueuePostgresIT {
    @Test void queueAndRetries(){
        try(var pg=new org.testcontainers.containers.PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57")){
            pg.start();
            checkQueue(new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()));
        }
    }

    private void checkQueue(DriverManagerDataSource ds){
        org.flywaydb.core.Flyway.configure().dataSource(ds).load().migrate();
        var db=new JdbcTemplate(ds);
        new TransactionTemplate(new DataSourceTransactionManager(ds)).executeWithoutResult(tx->{
            tx.setRollbackOnly();
            db.update("UPDATE online_request SET state='DECLINED' WHERE state='WAITING'");
            db.update("UPDATE online_hours SET enabled=true, opens='08:00', closes='19:00'");
            long area=db.queryForObject("SELECT min(id) FROM district",Long.class);
            var cal=mock(CalendarService.class);
            when(cal.districts()).thenReturn(List.of(new CalendarService.District(area,"Test","#000000",true)));
            when(cal.days(any())).thenAnswer(call->{
                YearMonth month=call.getArgument(0);
                return month.atDay(1).datesUntil(month.plusMonths(1).atDay(1))
                    .map(day->new CalendarService.Day(day,List.of())).toList();
            });
            var records=mock(CrmRecords.class);
            var online=new OnlineService(db,cal,records);
            var baseline=online.counts();
            var contactId=UUID.randomUUID();
            var contacts=List.of(new OnlineService.Inquiry(contactId,Instant.now(),"Test","600000001",
                "a@example.invalid","","Cena?","WAITING",0,Origin.UNKNOWN));
            online.acceptContacts(contacts);
            online.acceptContacts(contacts);
            assertEquals(baseline.fresh()+1,online.counts().fresh());
            assertTrue(online.contactState(contactId,0,"AWAITING_REPLY"));
            assertFalse(online.contactState(contactId,0,"CLOSED"));
            assertEquals(baseline.awaiting()+1,online.counts().awaiting());
            assertTrue(online.contactState(contactId,1,"CLOSED"));
            online.acceptContacts(contacts);
            assertEquals(baseline,online.counts());
            assertTrue(online.contacts(true,0).stream().anyMatch(x->x.id().equals(contactId)));
            assertTrue(online.contactState(contactId,2,"WAITING"));
            assertTrue(online.contactState(contactId,3,"CLOSED"));
            long service=((Number)online.services().get(0).get("id")).longValue();
            var token=UUID.randomUUID();
            var slots=online.plan(service,BigDecimal.ONE,area).free();
            var selected=slots.get(slots.size()-1);
            byte[] photo={1,2};
            Runnable send=()->Requests.submit(online,token,"Jan","600000000","Test",area,service,BigDecimal.ONE,selected,photo);
            // An hour can be chosen without a photo, the owner accepts the visit anyway.
            var bare=UUID.randomUUID();
            Requests.submit(online,bare,"Jan","600000000","Test",area,service,BigDecimal.ONE,selected,null);
            assertEquals(false,online.inbox(null).requests().get(0).get("illustrated"));
            Requests.decide(online,db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,bare),true,null,null,null);
            var inquiry=UUID.randomUUID();
            for(int i=0;i<2;i++) Requests.submit(online,inquiry,"Jan","600000000","Test",area,service,BigDecimal.ONE,null,null);
            assertEquals(1,online.inbox(null).requests().size());
            assertEquals(false,online.inbox(null).requests().get(0).get("repeated"));
            var notice=new BookingNotice(db,null,"wlasciciel@example.invalid","strona@example.invalid","https://example.invalid/crm/online");
            assertTrue(notice.message(inquiry).getSubject().startsWith("Nowe pytanie o termin · "));
            Requests.decide(online,db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,inquiry),true,null,null,null);
            assertNull(notice.message(inquiry));
            send.run();
            var message=notice.message(token);
            assertTrue(message.getSubject().matches("Nowa rezerwacja: \\p{L}+, \\d+ \\p{L}+, \\d\\d:\\d\\d · .+"),message.getSubject());
            assertTrue(message.getText().contains("https://example.invalid/crm/online?open="+db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,token)+"#request-"));
            assertFalse(message.toString().contains("Jan") || message.toString().contains("600000000") || message.toString().contains("Test"),message.toString());
            clearInvocations(cal);
            var single=online.inbox(online.inbox(null).requests().get(0).get("id") instanceof Long open ? open : null).requests().get(0);
            verify(cal,times(2)).districts();
            assertEquals(selected,((List<?>)single.get("times")).get(0));
            var options=(List<?>)single.get("times");
            var available=online.plan(service,BigDecimal.ONE,area).free();
            assertTrue(options.size()>60);
            assertTrue(available.stream().allMatch(time->PolishHolidays.name(time.toLocalDate())==null));
            var holiday=online.openingsAt(LocalDateTime.of(2027,5,27,7,0));
            assertTrue(holiday.openings().isEmpty() && holiday.note().startsWith("Boże Ciało."),holiday.note());
            assertFalse(online.openingsAt(LocalDateTime.of(2027,5,26,7,0)).openings().isEmpty());
            assertEquals(available.size(),options.size());
            assertTrue(options.containsAll(available));
            var picks=(List<?>)single.get("suggestions");
            assertEquals(3,picks.stream().map(p->((OnlineService.Suggestion)p).time().toLocalDate()).distinct().count());
            for(var p:picks) assertTrue(((List<?>)single.get("times")).contains(((OnlineService.Suggestion)p).time()));
            db.update("""
                INSERT INTO online_request(token,customer_name,phone,address,district_id,service_id,quantity)
                SELECT gen_random_uuid(),'Test','+48600000000','Test',?,?,1 FROM generate_series(1,49)
                """,area,service);
            clearInvocations(cal);
            assertEquals(50,online.inbox(null).requests().size());
            verify(cal,times(1)).districts();
            verify(cal,atMost(2)).days(any());
            send.run();
            assertThrows(IllegalArgumentException.class,()->Requests.submit(online,token,"Jan","600000000","Test",area,service,BigDecimal.ONE,selected,new byte[]{3}));
            long id=((Number)single.get("id")).longValue();
            assertEquals(new OnlineService.Counts(50,0),online.counts());
            online.awaiting(id,true);
            assertEquals(new OnlineService.Counts(49,1),online.counts());
            assertThrows(IllegalArgumentException.class,()->online.awaiting(id,true));
            assertThrows(IllegalArgumentException.class,()->Requests.submit(online,UUID.randomUUID(),"Jan","600000000","Test",area,service,BigDecimal.ONE,null,null));
            online.awaiting(id,false);
            online.awaiting(id,true);
            long card=db.queryForObject("INSERT INTO crm_customer(name,phone) VALUES ('Janek','+48600000000') RETURNING id",Long.class);
            db.update("INSERT INTO crm_customer(name,phone) VALUES ('Anna','+48600000000')");
            var last=online.inbox(null).requests().get(49);
            assertEquals(id,last.get("id"));
            assertEquals(2,((List<?>)last.get("candidates")).size());
            assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,selected,BigDecimal.TEN,null));
            assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,selected,BigDecimal.TEN,card+9999));
            verifyNoInteractions(records);
            // Stop at the booking boundary so we can exercise both choices on the same pending row.
            doThrow(new UnsupportedOperationException()).when(records).book(any());
            for(long choice:new long[]{card,0}){
                assertThrows(UnsupportedOperationException.class,()->Requests.decide(online,id,false,selected,BigDecimal.TEN,choice));
                verify(records).book(argThat(form->Objects.equals(form.customer(),choice==0?null:Long.valueOf(choice))
                    &&form.name().equals("Jan")&&form.phone().equals("+48600000000")&&form.address().equals("Test")
                    &&form.source()!=null&&form.referral()!=null&&form.note()!=null));
            }
            db.update("UPDATE crm_customer SET active=false WHERE id=?",card);
            assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,selected,BigDecimal.TEN,card));
            Requests.decide(online,id,true,null,null,null);
            assertThrows(IllegalArgumentException.class,()->online.awaiting(id,false));
            assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,true,null,null,null));
            send.run();
            assertEquals(49,online.inbox(null).requests().size());
            var work=new pl.nclean.crm.work.WorkService(db,null,null,null);
            var review=new pl.nclean.crm.work.DayReviewService(db,work,null,null,null);
            assertTrue(review.review(selected.toLocalDate()).orders().isEmpty());
            quoteToBooking(db,cal,area);
            assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                ()->db.update("UPDATE online_request SET state='ACCEPTED' WHERE id=?",id));
        });
    }

    private void quoteToBooking(JdbcTemplate db,CalendarService cal,long area){
        var replay=new pl.nclean.crm.persistence.RequestReplay(db,tools.jackson.databind.json.JsonMapper.shared());
        var records=new CrmRecords(replay,db,new pl.nclean.crm.records.ChemistryService(db),null,
            mock(pl.nclean.crm.costs.EquipmentUsageService.class));
        var online=new OnlineService(db,cal,records);
        long a=(Long)online.services().get(0).get("id"), b=(Long)online.services().get(1).get("id");
        db.update("UPDATE service_definition SET price=100,minutes=30 WHERE id IN (?,?)",a,b);
        var token=UUID.randomUUID();
        var extras=Map.of(b,BigDecimal.ONE);
        var plan=online.plan(a,BigDecimal.ONE,area,extras);
        assertEquals(60,plan.minutes());
        var late=plan.free().get(plan.free().size()-1);
        Runnable submit=()->Requests.submit(online,token,"Test","700000000","Adres",area,a,BigDecimal.ONE,late,new byte[]{1},extras);
        submit.run();
        assertFalse(Requests.submit(online,token,"Test","700000000","Adres",area,a,BigDecimal.ONE,late,new byte[]{1},extras,Origin.UNKNOWN));
        assertTrue(new BookingNotice(db,null,"a@example.invalid","","").message(token).getText().contains(" i inne usługi, "));
        long id=db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,token);
        assertThrows(IllegalArgumentException.class,()->Requests.submit(online,token,"Test","700000000","Adres",area,a,BigDecimal.ONE,late,new byte[]{1}));
        var amounts=Map.of(a,new BigDecimal("2.50"),b,BigDecimal.ONE);
        var bases=Map.of(a,BigDecimal.valueOf(100),b,BigDecimal.valueOf(100));
        assertThrows(IllegalArgumentException.class,()->online.saveOffer(id,0,amounts,Map.of(),Map.of(a,BigDecimal.ONE)));
        assertThrows(IllegalArgumentException.class,()->online.saveOffer(id,0,amounts,Map.of(a,new BigDecimal("-101")),bases));
        online.saveOffer(id,0,amounts,Map.of(a,new BigDecimal("-10.01"),b,BigDecimal.TEN),bases);
        assertEquals(1,online.editor(id).revision());
        assertThrows(IllegalArgumentException.class,()->online.saveOffer(id,0,amounts,Map.of(),bases));
        var row=online.inbox(id).requests().stream().filter(r->r.get("id").equals(id)).findFirst().orElseThrow();
        assertEquals(105,row.get("minutes"));
        var offer=(Offer)row.get("offer");
        assertEquals(new BigDecimal("334.98"),offer.total());
        assertTrue(offer.message().contains("334,98 zł"));
        var time=(LocalDateTime)((List<?>)row.get("times")).get(0);
        assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,late,null,null,1));
        assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,time,null,null,0));
        db.update("UPDATE service_definition SET price=200 WHERE id=?",a);
        var booking=Requests.decide(online,id,false,time,BigDecimal.ZERO,null,1,"GOOGLE");
        assertEquals("GOOGLE",db.queryForObject("SELECT c.source FROM booking b JOIN crm_customer c ON c.id=b.customer_id WHERE b.id=?",String.class,booking));
        assertEquals(offer.total(),db.queryForObject("SELECT total FROM booking WHERE id=?",BigDecimal.class,booking));
        assertEquals(2,db.queryForObject("SELECT count(*) FROM booking_item WHERE booking_id=?",Integer.class,booking));
        submit.run();
        assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,time,null,null,1));
        db.update("""
            INSERT INTO online_request(token,customer_name,phone,district_id,service_id,quantity)
            SELECT gen_random_uuid(),'Test','+48700000000',?,?,1 FROM generate_series(1,2)
            """,area,a);
        var again=online.inbox(null).requests().stream().filter(r->r.get("phone").equals("+48700000000")).toList();
        assertEquals(2,again.size());
        for(var one:again){
            assertEquals(true,one.get("repeated"));
            assertEquals(time,one.get("visit"));
            Requests.decide(online,(Long)one.get("id"),true,null,null,null);
        }

        assertEquals(area,db.queryForObject("SELECT route_district_id FROM booking WHERE id=?",Long.class,booking));
        var day=time.toLocalDate().plusDays(4).datesUntil(time.toLocalDate().plusDays(12)).filter(date->PolishHolidays.name(date)==null).findFirst().orElseThrow();
        long first=Visits.book(records,UUID.randomUUID(),day,LocalTime.NOON,null,"Test","700000001","Adres",
            Map.of(a,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test",false,null,null,area);
        assertEquals(area,db.queryForObject("SELECT route_district_id FROM booking WHERE id=?",Long.class,first));
        long second=Visits.book(records,UUID.randomUUID(),day,LocalTime.of(12,30),null,"Test","700000002","Adres",
            Map.of(a,BigDecimal.ONE),Map.of(),Map.of(),"UNKNOWN","","Test");
        records.updateVisitContact(first,0,"Adres","700000001","Test","owner",area);
        online.configure(20,5,5,0,List.of());
        assertThrows(IllegalArgumentException.class,()->online.configure(10,0,0,0,List.of()));
        assertEquals(30,online.routing().gap());
        assertTrue(online.routeHints(day).get(0).contains("30 min"));
        var conflict=assertThrows(CrmRecords.ScheduleConflict.class,()->
            records.reschedule(second,0,day,LocalTime.of(12,59),"PLANNED"));
        assertEquals(day.atTime(13,0).toString(),conflict.response().get("suggestedStart"));
        records.reschedule(second,0,day,LocalTime.of(13,0),"PLANNED");
        assertTrue(online.routeHints(day).isEmpty());
        var times=online.plan(a,BigDecimal.ONE,area).free();
        assertFalse(times.contains(day.atTime(8,0)));
        assertTrue(times.contains(day.atTime(8,30)));
        assertFalse(times.contains(day.atTime(18,30)));
        assertFalse(times.contains(day.atTime(13,30)));
        assertTrue(times.contains(day.atTime(14,0)));
        var leadId=UUID.randomUUID();
        var lead=new OnlineService.Inquiry(leadId,Instant.now(),"Ada","600 100 101",
            "ada@example.invalid","Meble","Proszę o cenę","WAITING",0,Origin.parse("GOOGLE_ADS~/polerowanie"));
        long customer=db.queryForObject("""
            INSERT INTO crm_customer(name,phone,address) VALUES('Ada','+48600100101','Test 9') RETURNING id
            """,Long.class);
        online.acceptContacts(List.of(lead));
        assertEquals(customer,online.contactDraft(leadId).matches().get(0).get("id"));
        var amounts85=Map.of(a,BigDecimal.ONE);
        var prices85=Map.of(a,BigDecimal.valueOf(200));
        assertThrows(IllegalArgumentException.class,()->online.convert(leadId,0,lead.phone(),"Test 9",area,amounts85,Map.of(),Map.of()));
        var request=online.convert(leadId,0,lead.phone(),"Test 9",area,amounts85,Map.of(a,BigDecimal.TEN.negate()),prices85);
        assertThrows(IllegalArgumentException.class,()->online.convert(leadId,0,lead.phone(),"Test 9",area,amounts85,Map.of(),prices85));
        assertFalse(online.contactState(leadId,1,"WAITING"));
        assertEquals(request,online.converted(List.of(lead)).get(leadId));
        var active=online.inbox(request).requests().stream().filter(r->r.get("id").equals(request)).findFirst().orElseThrow();
        assertEquals(customer,active.get("matched"));
        assertEquals(lead.message(),active.get("original_message"));
        assertEquals(lead.origin(),active.get("origin"));
        var proposed=(LocalDateTime)((List<?>)active.get("times")).get(0);
        long job=Requests.decide(online,request,false,proposed,null,customer,1,"OLX");
        assertEquals("UNKNOWN",db.queryForObject("SELECT source FROM crm_customer WHERE id=?",String.class,customer));
        assertEquals(new BigDecimal("190.00"),db.queryForObject("SELECT total FROM booking WHERE id=?",BigDecimal.class,job));
        assertEquals(customer,db.queryForObject("SELECT customer_id FROM booking WHERE id=?",Long.class,job));
        assertThrows(IllegalArgumentException.class,()->Requests.decide(online,request,false,proposed,null,customer,1));
    }
}
