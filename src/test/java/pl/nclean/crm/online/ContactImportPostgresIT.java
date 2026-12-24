package pl.nclean.crm.online;

import java.nio.file.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.images.builder.Transferable;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.records.CrmRecords;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Zapytania z formularza strony: osobna baza, konto z plików wdrożenia i przerwa w najgorszym momencie. */
class ContactImportPostgresIT {
    @Test void noInquiryIsLostOrDoubled() throws Exception {
        try(var pg=new PostgreSQLContainer<>("postgres@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57")){
            pg.start();
            var crm=database(pg,pg.getDatabaseName(),pg.getUsername(),pg.getPassword());
            org.flywaydb.core.Flyway.configure().dataSource(crm.getDataSource()).load().migrate();
            crm.execute("CREATE DATABASE strona");
            var site=database(pg,"strona",pg.getUsername(),pg.getPassword());
            site.execute("CREATE TABLE email_clients(email text)");
            psql(pg,"deploy/cms-contact-outbox.sql");
            psql(pg,"deploy/ops/strona-uprawnienia.sql");
            site.execute("ALTER ROLE crm_contact_reader PASSWORD 'proba'");
            var online=new OnlineService(crm,mock(CalendarService.class),mock(CrmRecords.class));
            var reader=new ContactImport(online,address(pg,"strona"),"crm_contact_reader","proba");

            ask(site,120);
            for(int i=0;i<3;i++) reader.sync();
            assertFalse(reader.unavailable());
            assertEquals(120,count(crm,"contact_inquiry WHERE channel='GOOGLE_ADS' AND landing='/'"));
            assertEquals(0,count(site,"nclean_contact_outbox"));

            // CRM zapisał, ale nie zdążył potwierdzić stronie. Drugie pobranie niczego nie powtarza ani nie otwiera na nowo.
            site.execute("REVOKE DELETE ON nclean_contact_outbox FROM crm_contact_reader");
            ask(site,2);
            reader.sync();
            assertTrue(reader.unavailable());
            assertEquals(122,count(crm,"contact_inquiry"));
            var closed=site.queryForObject("SELECT id FROM nclean_contact_outbox LIMIT 1",UUID.class);
            assertTrue(online.contactState(closed,0,"CLOSED"));
            site.execute("GRANT DELETE ON nclean_contact_outbox TO crm_contact_reader");
            reader.sync();
            assertFalse(reader.unavailable());
            assertEquals(122,count(crm,"contact_inquiry"));
            assertEquals(1,count(crm,"contact_inquiry WHERE state='CLOSED'"));
            assertEquals(0,count(site,"nclean_contact_outbox"));

            // To konto widzi samą kolejkę, a nie kontakty z całej strony.
            assertThrows(DataAccessException.class,()->database(pg,"strona","crm_contact_reader","proba").queryForList("SELECT email FROM email_clients"));

            // Wyłączona strona nie przeszkadza w pracy CRM.
            var offline=new ContactImport(online,"jdbc:postgresql://127.0.0.1:1/strona","crm_contact_reader","proba");
            offline.sync();
            assertTrue(offline.unavailable());
        }
    }

    private static void ask(JdbcTemplate site,int people){
        site.update("""
            INSERT INTO nclean_contact_outbox(id,submitted_at,customer_name,phone,email,offer,message,origin)
            SELECT gen_random_uuid(),now()-n*interval '1 minute','Klient próbny '||n,'600000001','a@example.invalid','','Ile kosztuje narożnik?','GOOGLE_ADS~/'
            FROM generate_series(1,?) n
            """,people);
    }

    private static int count(JdbcTemplate db,String what){ return db.queryForObject("SELECT count(*) FROM "+what,Integer.class); }

    private static String address(PostgreSQLContainer<?> pg,String database){
        return "jdbc:postgresql://"+pg.getHost()+":"+pg.getMappedPort(5432)+"/"+database;
    }

    private static JdbcTemplate database(PostgreSQLContainer<?> pg,String name,String user,String password){
        return new JdbcTemplate(new DriverManagerDataSource(address(pg,name),user,password));
    }

    private static void psql(PostgreSQLContainer<?> pg,String file) throws Exception {
        var text=Files.readString(Path.of(file)).replace("\\set strona cms_app","\\set strona "+pg.getUsername());
        pg.copyFileToContainer(Transferable.of(text),"/tmp/plik.sql");
        var answer=pg.execInContainer("psql","-X","-v","ON_ERROR_STOP=1","-U",pg.getUsername(),"-d","strona","-f","/tmp/plik.sql");
        assertEquals(0,answer.getExitCode(),answer.getStderr());
    }
}
