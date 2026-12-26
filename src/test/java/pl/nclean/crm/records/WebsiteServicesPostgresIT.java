package pl.nclean.crm.records;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Consumer;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

/** V39, V42 and V44 add only what is missing, V41, V42 and V43 replace only untouched prices. Neither touches prices set by the owner or saved visits. */
class WebsiteServicesPostgresIT {
    private static PostgreSQLContainer<?> pg;

    @BeforeAll static void start(){
        pg=new PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57");
        pg.start();
    }
    @AfterAll static void stop(){ pg.stop(); }

    private static JdbcTemplate upgrade(String schema,Consumer<JdbcTemplate> before){
        return upgrade(schema,"38","39",before);
    }
    private static JdbcTemplate upgrade(String schema,String from,String to,Consumer<JdbcTemplate> before){
        var ds=new DriverManagerDataSource(pg.getJdbcUrl()+(pg.getJdbcUrl().contains("?")?"&":"?")+"currentSchema="+schema,pg.getUsername(),pg.getPassword());
        var flyway=Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema);
        flyway.target(from).load().migrate();
        var db=new JdbcTemplate(ds);
        before.accept(db);
        flyway.target(to).load().migrate();
        return db;
    }
    private static Map<String,BigDecimal> prices(JdbcTemplate db){
        var prices=new LinkedHashMap<String,BigDecimal>();
        db.query("SELECT name,price FROM service_definition ORDER BY id",(RowCallbackHandler) row->prices.put(row.getString(1),row.getBigDecimal(2)));
        return prices;
    }

    @Test void missingServicesAppearAndSavedVisitsKeepTheirPrice(){
        var db=upgrade("fresh",old->old.update("""
            WITH c AS (INSERT INTO crm_customer(name,phone) VALUES ('Test','500000001') RETURNING id),
                 b AS (INSERT INTO booking(request_token,customer_id,day,starts,customer_name,phone,address,total)
                       SELECT gen_random_uuid(),id,'2026-01-05','10:00','Test','500000001','Testowa 1',150 FROM c RETURNING id)
            INSERT INTO booking_item(booking_id,position,service_id,name,unit,quantity,price,amount,suggested_price)
            SELECT b.id,0,s.id,s.name,s.unit,1,s.price,s.price,s.price FROM b,service_definition s WHERE s.name='Polerowanie pary reflektorów'
            """));
        var prices=prices(db);
        assertEquals(new BigDecimal("10.00"),prices.get("Poduszka tapicerowana"));
        assertEquals(new BigDecimal("50.00"),prices.get("Gondola / wózek / fotelik"));
        assertEquals(new BigDecimal("100.00"),prices.get("Tylna kanapa auta"));
        assertEquals(new BigDecimal("25.00"),prices.get("Dywanik samochodowy"));
        assertEquals(new BigDecimal("80.00"),prices.get("Wykładzina podłogowa auta"));
        assertEquals(new BigDecimal("200.00"),prices.get("Polerowanie pary reflektorów"));
        assertEquals(new BigDecimal("80.00"),prices.get("Polerowanie jednego reflektora"));
        assertEquals(new BigDecimal("15.00"),prices.get("Pranie wykładziny"));
        assertEquals(new BigDecimal("180.00"),prices.get("Kanapa / sofa"));
        assertEquals(4,db.queryForObject("SELECT callback_months FROM service_definition WHERE name='Dywanik samochodowy'",Integer.class));
        assertEquals("150.00 150.00 150.00",db.queryForObject("SELECT i.price||' '||i.amount||' '||b.total FROM booking_item i JOIN booking b ON b.id=i.booking_id",String.class));
    }

    @Test void ownerDecisionsStay(){
        var before=new LinkedHashMap<String,BigDecimal>();
        var db=upgrade("changed",old->{
            old.update("UPDATE service_definition SET price=230 WHERE name='Polerowanie pary reflektorów'");
            old.update("INSERT INTO service_definition(category_id,name,unit,price,minutes,removed_at) SELECT id,'Poduszki ozdobne','szt.',7,5,now() FROM service_category WHERE name='Tapicerka meblowa'");
            old.update("INSERT INTO service_definition(category_id,name,unit,price,minutes,active) SELECT id,'Wózek dziecięcy','szt.',90,60,false FROM service_category WHERE name='Tapicerka meblowa'");
            old.update("UPDATE service_category SET name='Auta' WHERE name='Tapicerka samochodowa'");
            before.putAll(prices(old));
        });
        assertEquals(before,prices(db));
    }

    /** Clients see both price lists, so the catalogue starts from the prices on the prepared website pages. */
    @Test void examplePricesBecomeTheOnesFromTheWebsite() throws Exception {
        var db=upgrade("published","40","42",old->{});
        var prices=prices(db);
        var site=new HashMap<String,BigDecimal>();
        for(String page:List.of("pranie-tapicerki-meblowej-wroclaw","pranie-tapicerki-samochodowej-wroclaw","pranie-dywanow-i-wykladzin-wroclaw","Polerowanie-reflektorow-wroclaw")){
            var cards=java.util.regex.Pattern.compile("<h3[^>]*>([^<]+)</h3>(.*?)(?=<h3|\\z)",java.util.regex.Pattern.DOTALL)
                .matcher(java.nio.file.Files.readString(java.nio.file.Path.of("handoff/CMS/content/"+page+".html")));
            while(cards.find()){
                var amount=java.util.regex.Pattern.compile("(?i)od (\\d+)(?: ?[–-] ?\\d+)? ?zł").matcher(cards.group(2).replace("&nbsp;"," "));
                if(amount.find()) site.putIfAbsent(cards.group(1).strip(),new BigDecimal(amount.group(1)));
            }
        }
        var pairs=Map.ofEntries(Map.entry("Kanapa / sofa","Pranie kanapy lub sofy 2/3 osobowej"),Map.entry("Narożnik","Narożnik 3-osobowy"),
            Map.entry("Narożnik duży","Narożnik duży"),Map.entry("Narożnik w kształcie U","Narożnik w kształcie U"),Map.entry("Fotel","Fotel"),
            Map.entry("Krzesło tapicerowane","Krzesło tapicerowane"),Map.entry("Materac jednostronnie","Materac jednostronnie / dwustronnie"),
            Map.entry("Fotel samochodowy","Pranie fotela samochodowego"));
        pairs.forEach((service,card)->assertEquals(0,prices.get(service).compareTo(site.getOrDefault(card,BigDecimal.ZERO)),service+": "+prices.get(service)+" i "+site.get(card)));
        assertEquals("150 180",db.queryForObject("SELECT string_agg(minutes::text,' ' ORDER BY price) FROM service_definition WHERE name LIKE 'Narożnik _%'",String.class));
    }

    @Test void carWashIsQuotedIndividuallyUnlessTheOwnerAlreadyHasOne(){
        var db=upgrade("wash","41","42",old->{});
        assertEquals("Mycie samochodów|Mycie samochodu z zewnątrz|0.00|90",db.queryForObject("SELECT c.name||'|'||s.name||'|'||s.price||'|'||s.minutes FROM service_definition s JOIN service_category c ON c.id=s.category_id WHERE s.name LIKE 'Mycie%'",String.class));
        db=upgrade("washed","41","42",old->{
            old.update("UPDATE service_definition SET price=280 WHERE name='Narożnik'");
            old.update("INSERT INTO service_definition(category_id,name,unit,price,minutes,active) SELECT id,'Mycie auta','szt.',99,60,false FROM service_category WHERE name='Tapicerka samochodowa'");
        });
        assertEquals(List.of("Mycie auta"),db.queryForList("SELECT name FROM service_definition WHERE name ~* 'myci'",String.class));
        assertEquals(0,db.queryForObject("SELECT count(*) FROM service_category WHERE name ~* 'myci'",Integer.class));
        assertEquals(List.of("280.00","300.00","350.00"),db.queryForList("SELECT price::text FROM service_definition WHERE name LIKE 'Narożnik%' ORDER BY price",String.class));
    }

    @Test void carWashGetsThePriceFromTheWebsiteUnlessTheOwnerHasSetHisOwn(){
        String wash="SELECT price||'|'||minutes||'|'||callback_months FROM service_definition WHERE name='Mycie samochodu z zewnątrz'";
        assertEquals("150.00|60|3",upgrade("washprice","42","43",old->{}).queryForObject(wash,String.class));
        assertEquals("180.00|90|4",upgrade("washown","42","43",old->old.update("UPDATE service_definition SET price=180 WHERE name='Mycie samochodu z zewnątrz'")).queryForObject(wash,String.class));
        assertEquals("0.00|120|4",upgrade("washtime","42","43",old->old.update("UPDATE service_definition SET minutes=120 WHERE name='Mycie samochodu z zewnątrz'")).queryForObject(wash,String.class));
    }

    @Test void paintPolishingAppearsWithTheLowestWebsitePricesUnlessTheOwnerAlreadyHasIt(){
        String paint="SELECT c.name||'|'||s.name||'|'||s.price||'|'||s.callback_months FROM service_definition s JOIN service_category c ON c.id=s.category_id WHERE s.name ~* 'lakier' ORDER BY s.price";
        assertEquals(List.of("Polerowanie lakieru|Polerowanie lakieru, jeden etap|800.00|12","Polerowanie lakieru|Korekta lakieru|1500.00|12"),
            upgrade("paint","43","44",old->{}).queryForList(paint,String.class));
        assertEquals(List.of("Tapicerka samochodowa|Korekta lakieru auta|990.00|6"),upgrade("painted","43","44",
            old->old.update("INSERT INTO service_definition(category_id,name,unit,price,minutes,removed_at) SELECT id,'Korekta lakieru auta','szt.',990,600,now() FROM service_category WHERE name='Tapicerka samochodowa'")).queryForList(paint,String.class));
    }

    @Test void paintPolishingGetsTheTimesFromTheOwnerUnlessSomebodyHasSetThem(){
        String times="SELECT name||'|'||minutes FROM service_definition WHERE name ~* 'lakier' ORDER BY minutes";
        assertEquals(List.of("Polerowanie lakieru, jeden etap|600","Korekta lakieru|1440"),upgrade("painttime","45","46",old->{}).queryForList(times,String.class));
        assertEquals(List.of("Polerowanie lakieru, jeden etap|480","Korekta lakieru|1440"),upgrade("paintown","45","46",
            old->old.update("UPDATE service_definition SET minutes=480 WHERE name='Polerowanie lakieru, jeden etap'")).queryForList(times,String.class));
    }

    @Test void ownerPricesAndSizesStay(){
        var before=new LinkedHashMap<String,BigDecimal>();
        var db=upgrade("priced","40","41",old->{
            old.update("UPDATE service_definition SET price=price+1");
            before.putAll(prices(old));
        });
        assertEquals(before,prices(db));
        db=upgrade("sized","40","41",old->old.update("INSERT INTO service_definition(category_id,name,unit,price,minutes) SELECT id,'Duży narożnik','szt.',300,200 FROM service_category WHERE name='Tapicerka meblowa'"));
        assertEquals(Set.of("Narożnik","Duży narożnik"),Set.copyOf(db.queryForList("SELECT name FROM service_definition WHERE name ~* 'narożnik'",String.class)));
    }
}
