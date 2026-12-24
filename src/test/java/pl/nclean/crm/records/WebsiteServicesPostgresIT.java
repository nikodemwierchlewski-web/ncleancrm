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

/** V39 adds only what is missing. It never touches prices set by the owner or saved visits. */
class WebsiteServicesPostgresIT {
    private static PostgreSQLContainer<?> pg;

    @BeforeAll static void start(){
        pg=new PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57");
        pg.start();
    }
    @AfterAll static void stop(){ pg.stop(); }

    private static JdbcTemplate upgrade(String schema,Consumer<JdbcTemplate> before){
        var ds=new DriverManagerDataSource(pg.getJdbcUrl()+(pg.getJdbcUrl().contains("?")?"&":"?")+"currentSchema="+schema,pg.getUsername(),pg.getPassword());
        var flyway=Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema);
        flyway.target("38").load().migrate();
        var db=new JdbcTemplate(ds);
        before.accept(db);
        flyway.target("39").load().migrate();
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
}
