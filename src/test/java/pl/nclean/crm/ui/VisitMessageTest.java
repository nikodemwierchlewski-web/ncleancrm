package pl.nclean.crm.ui;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VisitMessageTest {
    private static final LocalDate TODAY=LocalDate.of(2027,1,4);
    private static Map<String,Object> order(LocalDate day){
        var order=new HashMap<String,Object>();
        order.put("status","PLANNED");order.put("day",java.sql.Date.valueOf(day));order.put("starts",java.sql.Time.valueOf("10:30:00"));
        order.put("address","ul. Próbna 5/2, Wrocław");order.put("phone","+48600100200");order.put("total",new BigDecimal("1250.00"));
        return order;
    }
    private static Map<String,Object> item(String name,String quantity,String unit){
        return Map.of("name",name,"quantity",new BigDecimal(quantity),"unit",unit);
    }
    @Test void confirmsDayHourAddressScopeAndPrice(){
        var message=VisitMessage.of(order(LocalDate.of(2027,1,8)),List.of(item("Narożnik","1.00","szt."),item("Dywan","12.50","m²")),TODAY);
        assertEquals("""
            Dzień dobry! Potwierdzam wizytę NClean.
            Termin: piątek, 8 stycznia, godz. 10:30
            Adres: ul. Próbna 5/2, Wrocław
            Zakres: Narożnik, Dywan (12,5 m²)
            Cena: 1 250,00 zł
            Gdyby coś się zmieniło, proszę o telefon lub wiadomość. Do zobaczenia!""",message.text());
        assertTrue(message.sms().startsWith("sms:+48600100200?&body=Dzie%C5%84%20dobry%21%20Potwierdzam"),message.sms());
        assertEquals(message.text(),URLDecoder.decode(message.sms().split("body=")[1],StandardCharsets.UTF_8));
    }
    @Test void namesTodayAndTomorrow(){
        assertTrue(VisitMessage.of(order(TODAY),List.of(),TODAY).text().startsWith("Dzień dobry! Potwierdzam dzisiejszą wizytę NClean.\n"));
        assertTrue(VisitMessage.of(order(TODAY.plusDays(1)),List.of(),TODAY).text().startsWith("Dzień dobry! Potwierdzam jutrzejszą wizytę NClean.\n"));
    }
    @Test void leavesOutWhatIsNotKnown(){
        var order=order(TODAY.plusDays(3));
        for(var key:List.of("starts","address","phone")) order.put(key,null);
        order.put("total",new BigDecimal("0.00"));
        var message=VisitMessage.of(order,null,TODAY);
        assertEquals("Dzień dobry! Potwierdzam wizytę NClean.\nTermin: czwartek, 7 stycznia\nGdyby coś się zmieniło, proszę o telefon lub wiadomość. Do zobaczenia!",message.text());
        assertNull(message.sms());
        order.put("service_label","Narożnik, Fotel");
        assertTrue(VisitMessage.of(order,null,TODAY).text().contains("\nZakres: Narożnik, Fotel\n"));
    }
    @Test void onlyPlannedVisitsFromTodayOn(){
        assertNull(VisitMessage.of(order(TODAY.minusDays(1)),List.of(),TODAY));
        for(var status:List.of("DONE","CANCELLED")){
            var order=order(TODAY.plusDays(1));order.put("status",status);
            assertNull(VisitMessage.of(order,List.of(),TODAY));
        }
    }
}
