package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.records.CrmRecords;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** A quote needs only the district, a visit needs the address, and the public limit never stops the owner. */
class DistrictQuotePostgresIT {
    private static PostgreSQLContainer<?> pg;
    private static DriverManagerDataSource ds;
    private static long kept;

    @BeforeAll static void migrateExistingRequests(){
        pg=new PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57");
        pg.start();
        ds=new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
        org.flywaydb.core.Flyway.configure().dataSource(ds).target("34").load().migrate();
        kept=new JdbcTemplate(ds).queryForObject("""
            INSERT INTO online_request(token,customer_name,phone,address,district_id,service_id,quantity,requested,photo,state)
            SELECT gen_random_uuid(),'Sprzed migracji','+48600000009','Stara 1',(SELECT min(id) FROM district),min(id),2,
                   '2026-01-02 10:00','x','DECLINED' FROM service_definition RETURNING id
            """,Long.class);
        org.flywaydb.core.Flyway.configure().dataSource(ds).load().migrate();
    }
    @AfterAll static void stop(){ pg.stop(); }

    private JdbcTemplate db;
    private OnlineService online;
    private long area,other,service;
    /** The owner's weekly plan: nothing, unless a test sets it. */
    private java.util.function.Function<LocalDate,List<CalendarService.District>> week;

    private void scenario(Runnable check){
        db=new JdbcTemplate(ds);
        new TransactionTemplate(new DataSourceTransactionManager(ds)).executeWithoutResult(tx->{
            tx.setRollbackOnly();
            week=day->List.of();
            db.update("UPDATE online_hours SET enabled=true, opens='08:00', closes='19:00'");
            var ids=db.queryForList("SELECT id FROM district ORDER BY id LIMIT 2",Long.class);
            area=ids.get(0); other=ids.get(1);
            var cal=mock(CalendarService.class);
            when(cal.districts()).thenReturn(List.of(new CalendarService.District(area,"Pierwszy","#000000",true),
                new CalendarService.District(other,"Drugi","#000000",true)));
            when(cal.days(any())).thenAnswer(call->{
                YearMonth month=call.getArgument(0);
                return month.atDay(1).datesUntil(month.plusMonths(1).atDay(1))
                    .map(day->new CalendarService.Day(day,pl.nclean.crm.shared.PolishHolidays.name(day)==null ? week.apply(day) : List.of())).toList();
            });
            var replay=new pl.nclean.crm.persistence.RequestReplay(db,tools.jackson.databind.json.JsonMapper.shared());
            online=new OnlineService(db,cal,new CrmRecords(replay,db,new pl.nclean.crm.records.ChemistryService(db),null,
                mock(pl.nclean.crm.costs.EquipmentUsageService.class)));
            service=(Long)online.services().get(0).get("id");
            db.update("UPDATE service_definition SET price=100,minutes=60 WHERE id=?",service);
            check.run();
        });
    }
    private UUID lead(String phone){
        var id=UUID.randomUUID();
        online.acceptContacts(List.of(new OnlineService.Inquiry(id,Instant.now(),"Ada",phone,"ada@example.invalid","Meble","Cena?","WAITING",0,Origin.UNKNOWN)));
        return id;
    }
    private long quote(UUID lead,String address){
        return online.convert(lead,0,"600100101",address,area,Map.of(service,BigDecimal.ONE),Map.of(),Map.of(service,BigDecimal.valueOf(100)));
    }
    private void ask(String address){
        Requests.submit(online,UUID.randomUUID(),"Jan","600000000",address,area,service,BigDecimal.ONE,null,null);
    }
    private Map<String,Object> open(long id){
        return online.inbox(id).requests().stream().filter(r->r.get("id").equals(id)).findFirst().orElseThrow();
    }

    @Test void migrationKeepsRequestsAndTheDatabaseGuardsTheAddress(){
        scenario(()->{
            var row=db.queryForMap("SELECT address,quantity,state FROM online_request WHERE id=?",kept);
            assertEquals("Stara 1",row.get("address"));
            assertEquals("DECLINED",row.get("state"));
        });
        for(var change:List.of("address=NULL","address=' '"))
            scenario(()->assertThrows(DataIntegrityViolationException.class,
                ()->db.update("UPDATE online_request SET "+change+" WHERE id=?",kept)));
        scenario(()->{
            long id=quote(lead("600100101"),null);
            assertThrows(DataIntegrityViolationException.class,()->db.update("UPDATE online_request SET state='ACCEPTED' WHERE id=?",id));
        });
    }

    private OnlineService.ContactDraft draft(String offer,String message,String landing){
        var id=UUID.randomUUID();
        online.acceptContacts(List.of(new OnlineService.Inquiry(id,Instant.now(),"Ada","600100102","ada@example.invalid",offer,message,"WAITING",0,new Origin("GOOGLE_SEO",landing))));
        return online.contactDraft(id);
    }
    private Set<String> suited(String offer){
        var ids=draft(offer,"Cena?","/").suited();
        return new TreeSet<>(online.services().stream().filter(s->ids.contains(s.get("id"))).map(s->s.get("name").toString()).toList());
    }

    @Test void askedServiceAndDistrictPagePrepareTheQuote(){
        scenario(()->{
            assertEquals(Set.of("Bagażnik","Całe wnętrze samochodu","Dywanik samochodowy","Fotel samochodowy","Komplet siedzeń",
                "Tylna kanapa auta","Wykładzina podłogowa auta"),suited("Pranie tapicerki samochodowej"));
            assertEquals(9,suited("Pranie tapicerki meblowej").size());
            assertEquals(Set.of("Narożnik","Narożnik duży","Narożnik w kształcie U"),suited("Pranie narożnika"));
            assertEquals(Set.of("Pranie dywanu","Pranie wykładziny"),suited("Pranie dywanów i wykładzin"));
            assertEquals(Set.of("Sprzątanie biura","Sprzątanie mieszkania / domu"),suited("Sprzątanie mieszkań i biur"));
            assertEquals(Set.of(),suited("Inne zapytanie"));
            assertEquals(Set.of(),suited(""));
            var page=draft("","Cena?","/wroclaw/pranie-tapicerki-drugi");
            assertEquals(other,page.area());
            assertTrue(page.areaFromPage());
            var words=draft("","Pierwszy, cena?","/wroclaw/pranie-tapicerki-drugi");
            assertEquals(area,words.area());
            assertFalse(words.areaFromPage());
            assertNull(draft("","Cena?","/blog/lampy-drugi").area());
        });
    }

    @Test void tickedListFillsTheQuoteAndEveryPairExists(){
        scenario(()->{
            var names=new HashMap<String,Long>();
            online.services().forEach(s->names.put((String)s.get("name"),(Long)s.get("id")));
            PickedServices.SERVICES.values().forEach(match->assertTrue(names.containsKey(match.service()),match.service()));
            var page=draft("Pranie tapicerki meblowej","Z cennika:\r\n• Narożnik duży × 1\r\n• Czyszczenie skóry × 3\r\n• Pranie dywanu z krótkim włosiem × 3,68 m²\r\n"
                +"Razem od 263,60 zł, cena orientacyjna.\r\nDzielnica: Pierwszy","/cennik");
            assertEquals(Map.of(names.get("Narożnik duży"),new BigDecimal("1"),names.get("Pranie dywanu"),new BigDecimal("3.68")),page.amounts());
            assertEquals(List.of("Czyszczenie skóry × 3"),page.unmatched());
            assertEquals(area,page.area());
            db.update("UPDATE service_definition SET active=false WHERE name='Narożnik duży'");
            assertEquals(Set.of(names.get("Narożnik")),draft("","• Narożnik duży × 1","/cennik").amounts().keySet());
            db.update("UPDATE service_definition SET active=false WHERE name='Narożnik'");
            assertEquals(List.of("Narożnik duży × 1"),draft("","• Narożnik duży × 1","/cennik").unmatched());
        });
    }

    @Test void districtOnlyQuoteBecomesAVisitOnlyWithAnAddress(){
        scenario(()->{
            long id=quote(lead("600100101")," ");
            var row=open(id);
            assertNull(row.get("address"));
            assertEquals(new BigDecimal("100.00"),row.get("amount"));
            var time=(LocalDateTime)((List<?>)row.get("times")).get(0);
            var refused=assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,time,null,null,1));
            assertTrue(refused.getMessage().contains("adres"));
            assertEquals(0,db.queryForObject("SELECT count(*) FROM booking",Integer.class));

            online.place(id,"Testowa 5",other,"",area);
            // A second tab still shows the old place and must not overwrite the new one.
            assertThrows(IllegalArgumentException.class,()->online.place(id,"Inna 1",area,"",area));
            assertThrows(IllegalArgumentException.class,()->online.place(id,"Inna 1",9999,"Testowa 5",other));
            assertThrows(IllegalArgumentException.class,()->online.place(id,"x".repeat(241),other,"Testowa 5",other));
            row=open(id);
            assertEquals("Testowa 5",row.get("address"));
            assertEquals(1,row.get("revision"));
            assertEquals(new BigDecimal("100.00"),((Offer)row.get("offer")).total());
            long booking=Requests.decide(online,id,false,time,null,null,1);
            assertEquals("Testowa 5",db.queryForObject("SELECT address FROM booking WHERE id=?",String.class,booking));
            assertEquals(other,db.queryForObject("SELECT route_district_id FROM booking WHERE id=?",Long.class,booking));
            assertThrows(IllegalArgumentException.class,()->online.place(id,"Inna 1",area,"Testowa 5",other));
        });
    }

    @Test void clientNeedsAnAddressOnlyForAChosenHour(){
        scenario(()->{
            ask(null);
            var token=UUID.randomUUID();
            for(int i=0;i<2;i++) Requests.submit(online,token,"Jan","600000000","",area,service,BigDecimal.ONE,null,null);
            assertEquals(2,online.publicOpen());
            assertThrows(IllegalArgumentException.class,()->Requests.submit(online,token,"Jan","600000000","Inny 1",area,service,BigDecimal.ONE,null,null));
            var time=online.plan(service,BigDecimal.ONE,area).free().get(0);
            assertThrows(IllegalArgumentException.class,()->Requests.submit(online,UUID.randomUUID(),"Jan","600000000"," ",area,service,BigDecimal.ONE,time,new byte[]{1}));
            Requests.submit(online,UUID.randomUUID(),"Jan","600000000","Testowa 2",area,service,BigDecimal.ONE,time,new byte[]{1});
            long id=db.queryForObject("SELECT id FROM online_request WHERE address='Testowa 2'",Long.class);
            assertThrows(IllegalArgumentException.class,()->online.place(id," ",area,"Testowa 2",area));
        });
    }

    /** Too many pieces typed by mistake used to hide every free hour for weeks, without a word to the owner. */
    @Test void mistypedQuantityClosesOneDayAndTheOwnerHearsWhenNothingIsLeft(){
        scenario(()->{
            assertTrue(online.firstFree().isPresent());
            // Whole days that customers can pick from, so the test also works right before a holiday.
            var days=online.plan(service,BigDecimal.ONE,area).free().stream().map(LocalDateTime::toLocalDate).distinct().sorted().toList();
            var day=days.get(1);
            long booking=db.queryForObject("""
                WITH c AS (INSERT INTO crm_customer(name,phone) VALUES ('QA','500000000') RETURNING id)
                INSERT INTO booking(request_token,customer_id,day,starts,customer_name,phone,address,total)
                SELECT ?,id,?,'08:00','QA','500000000','QA',999 FROM c RETURNING id
                """,Long.class,UUID.randomUUID(),day);
            db.update("INSERT INTO booking_item(booking_id,position,service_id,name,unit,quantity,price,amount,suggested_price,standard_work_minutes) VALUES (?,0,?,'QA','szt.',999,1,999,1,59940)",booking,service);
            var free=online.plan(service,BigDecimal.ONE,area).free();
            assertTrue(free.stream().noneMatch(t->t.toLocalDate().equals(day)));
            assertTrue(free.stream().anyMatch(t->t.toLocalDate().equals(days.get(2))));
            db.update("UPDATE online_hours SET closes='08:01'");
            assertTrue(online.firstFree().isEmpty());
        });
    }

    @Test void publicLimitStopsClientsButNotTheOwner(){
        scenario(()->{
            for(int i=1;i<=39;i++) ask("Testowa "+i);
            assertEquals(39,online.publicOpen());
            ask("Testowa 40");
            assertEquals(40,online.publicOpen());
            for(int i=41;i<=49;i++) ask("Testowa "+i);
            assertEquals(49,online.publicOpen());
            // Waiting for an answer still occupies a place in the public queue.
            online.awaiting((Long)online.inbox(null).requests().get(0).get("id"),true);
            ask("Testowa 50");
            assertEquals(50,online.publicOpen());
            assertThrows(IllegalArgumentException.class,()->ask("Testowa 51"));

            long first=quote(lead("600100101"),null);
            long second=quote(lead("600100102"),"Biurowa 2");
            assertEquals(50,online.publicOpen());
            var all=online.inbox(second);
            assertEquals(52,all.requests().size());
            assertEquals(1,all.requests().stream().filter(r->!((List<?>)r.get("times")).isEmpty()).count());
            assertTrue(((List<?>)open(second).get("times")).size()>60);
            assertTrue(all.requests().stream().anyMatch(r->r.get("id").equals(first)));

            long closed=(Long)all.requests().get(0).get("id");
            Requests.decide(online,closed,true,null,null,null);
            assertEquals(49,online.publicOpen());
            assertTrue(online.declined().stream().anyMatch(r->r.get("id").equals(closed)));
            ask("Testowa 51");
            online.restore(closed);
            assertThrows(IllegalArgumentException.class,()->online.restore(closed));
            assertThrows(IllegalArgumentException.class,()->ask("Testowa 52"));
        });
    }

    @Test void daysInTheDistrictAreCheaperAndTheOthersStayOpen(){
        scenario(()->{
            var ours=new CalendarService.District(area,"Pierwszy","#000000",true);
            var theirs=new CalendarService.District(other,"Drugi","#000000",true);
            week=day->day.getDayOfWeek().getValue()%2==0 ? List.of(ours) : List.of(theirs);
            var plan=online.plan(service,BigDecimal.ONE,area);
            var near=plan.slots().stream().filter(s->s.free() && s.near()).map(OnlineService.Slot::time).toList();
            var far=plan.slots().stream().filter(s->s.free() && !s.near()).map(OnlineService.Slot::time).toList();
            assertTrue(near.stream().allMatch(t->t.getDayOfWeek().getValue()%2==0));
            assertTrue(far.stream().allMatch(t->t.getDayOfWeek().getValue()%2==1));
            assertFalse(near.isEmpty() || far.isEmpty());

            // The website learns the districts and hours of each day, and nothing about customers.
            var days=online.overview();
            assertEquals(21,days.size());
            for(var day:days) if(day.state().equals("open"))
                assertEquals(List.of(LocalDate.parse(day.date()).getDayOfWeek().getValue()%2==0 ? area : other),day.near());

            var tokens=List.of(UUID.randomUUID(),UUID.randomUUID());
            var last=near.get(near.size()-1);
            var plain=far.get(far.size()-1);
            for(int again=0;again<2;again++) Requests.submit(online,tokens.get(0),"Jan","600000000","Testowa 1",area,service,BigDecimal.ONE,last,new byte[]{1});
            Requests.submit(online,tokens.get(1),"Ola","600000001","Testowa 2",area,service,BigDecimal.ONE,plain,new byte[]{1});
            assertFalse(online.discounted(tokens.get(0)),"100 zł is under the minimum, so the client is not promised a lower price");
            assertFalse(online.discounted(tokens.get(1)));
            var bigger=UUID.randomUUID();
            Requests.submit(online,bigger,"Ewa","600000002","Testowa 3",area,service,new BigDecimal(2),near.get(0),new byte[]{1});
            assertTrue(online.discounted(bigger));
            Requests.decide(online,db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,bigger),true,null,null,null);
            long cheap=db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,tokens.get(0));
            long full=db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,tokens.get(1));
            assertEquals(new BigDecimal("90.00"),open(cheap).get("amount"));
            assertEquals(true,open(cheap).get("discounted"));
            assertEquals(true,open(cheap).get("near"));
            assertEquals(new BigDecimal("100.00"),open(full).get("amount"));

            long booking=Requests.decide(online,cheap,false,last,null,null,0);
            assertEquals(new BigDecimal("90.00"),db.queryForObject("SELECT total FROM booking WHERE id=?",BigDecimal.class,booking));
            // A visit accepted on a day planned elsewhere makes that day cheaper for its neighbours too.
            Requests.decide(online,full,false,plain,new BigDecimal("100.00"),null,0);
            assertTrue(online.plan(service,BigDecimal.ONE,area).slots().stream()
                .filter(s->s.time().toLocalDate().equals(plain.toLocalDate())).allMatch(OnlineService.Slot::near));
        });
    }

    /** A quote is often agreed before the day. The owner can still give the discount that the website promises. */
    @Test void quoteAgreedFirstGetsTheDiscountTogetherWithTheDay(){
        scenario(()->{
            var ours=new CalendarService.District(area,"Pierwszy","#000000",true);
            week=day->day.getDayOfWeek().getValue()%2==0 ? List.of(ours) : List.of();
            long id=quote(lead("600100101"),"Testowa 5");
            var row=open(id);
            var slots=online.plan(service,BigDecimal.ONE,area).slots();
            var near=slots.stream().filter(s->s.free() && s.near()).map(OnlineService.Slot::time).findFirst().orElseThrow();
            var far=slots.stream().filter(s->s.free() && !s.near()).map(OnlineService.Slot::time).findFirst().orElseThrow();
            assertTrue(((Set<?>)row.get("nearTimes")).contains(near));
            assertFalse(((Set<?>)row.get("nearTimes")).contains(far));
            assertEquals(new BigDecimal("90.00"),((Offer)row.get("cheaper")).total());
            assertEquals(false,row.get("reduced"));
            assertThrows(IllegalArgumentException.class,()->Requests.decide(online,id,false,far,null,null,1,"UNKNOWN",true));
            assertEquals(0,db.queryForObject("SELECT count(*) FROM booking",Integer.class));
            long booking=Requests.decide(online,id,false,near,null,null,1,"UNKNOWN",true);
            assertEquals("90.00 rabat",db.queryForObject("SELECT total||CASE WHEN work_note LIKE '%rabat 10%' THEN ' rabat' ELSE '' END FROM booking WHERE id=?",String.class,booking));
            assertEquals(new BigDecimal("100.00"),db.queryForObject("SELECT suggested_price FROM booking_item WHERE booking_id=?",BigDecimal.class,booking));

            // Without the owner's tick the agreed price stays, and a price that already has the discount never gets a second one.
            long other=quote(lead("600100102"),"Testowa 6");
            var later=online.plan(service,BigDecimal.ONE,area).slots().stream().filter(s->s.free() && s.near()).map(OnlineService.Slot::time).toList();
            long full=Requests.decide(online,other,false,later.get(later.size()-1),null,0L,1);
            assertEquals(new BigDecimal("100.00"),db.queryForObject("SELECT total FROM booking WHERE id=?",BigDecimal.class,full));
            var token=UUID.randomUUID();
            var third=online.plan(service,BigDecimal.ONE,area).slots().stream().filter(s->s.free() && s.near()).map(OnlineService.Slot::time).reduce((a,b)->b).orElseThrow();
            Requests.submit(online,token,"Jan","600000000","Testowa 7",area,service,BigDecimal.ONE,third,new byte[]{1});
            long cheap=db.queryForObject("SELECT id FROM online_request WHERE token=?",Long.class,token);
            assertNull(open(cheap).get("cheaper"));
            assertThrows(IllegalArgumentException.class,()->Requests.decide(online,cheap,false,third,null,null,0,"UNKNOWN",true));
        });
    }

    @Test void addressWithoutADistrictIsMarkedForTheOwner(){
        scenario(()->{
            ask("Zielona 4");
            long id=db.queryForObject("SELECT max(id) FROM online_request",Long.class);
            assertEquals(false,open(id).get("areaKnown"));
            // A message for the client is ready before the first saved quote.
            assertNull(open(id).get("offer"));
            assertEquals(new BigDecimal("100.00"),((Offer)open(id).get("proposal")).total());
            online.place(id,"Zielona 4, Pierwszy",area,"Zielona 4",area);
            assertEquals(true,open(id).get("areaKnown"));
        });
    }

    @Test void newestLeadsGoFirstAndTheLongestWaitGoesFirst(){
        scenario(()->{
            db.update("UPDATE contact_inquiry SET state='CLOSED'");
            var now=Instant.now();
            for(int hours=1;hours<=5;hours++) for(var state:List.of("Nowy","Czeka")){
                var id=UUID.randomUUID();
                online.acceptContacts(List.of(new OnlineService.Inquiry(id,now.minus(Duration.ofHours(hours)),state+" "+hours,"60010010"+hours,"a@example.invalid","","Cena?","WAITING",0,Origin.UNKNOWN)));
                if(state.equals("Czeka")) db.update("UPDATE contact_inquiry SET state='AWAITING_REPLY' WHERE id=?",id);
            }
            var names=online.priorities().stream().map(OnlineService.Task::name).toList();
            assertEquals(List.of("Nowy 1","Nowy 2","Nowy 3","Czeka 5","Czeka 4","Czeka 3"),names);
        });
    }
}
