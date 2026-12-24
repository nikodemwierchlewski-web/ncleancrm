package pl.nclean.crm.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import pl.nclean.crm.shared.SearchText;

class PolishTextTest {
    private final PolishText text=new PolishText();

    @Test void nounsFollowTheNumber(){
        assertEquals("1 zlecenie",plain(text.count(1,"zlecenie","zlecenia","zleceń")));
        assertEquals("4 zlecenia",plain(text.count(4,"zlecenie","zlecenia","zleceń")));
        for(int many : new int[]{0,5,12,13,14,21,112})
            assertEquals(many+" zleceń",plain(text.count(many,"zlecenie","zlecenia","zleceń")));
        assertEquals("22 zlecenia",plain(text.count(22,"zlecenie","zlecenia","zleceń")));
        assertEquals("0 zleceń",plain(text.count(null,"zlecenie","zlecenia","zleceń")));
    }

    @Test void amountsKeepCentsAndUnitPrices(){
        assertEquals("250,00 zł",plain(text.zl(new BigDecimal("250"))));
        assertEquals("1 234 567,80 zł",plain(text.zl(new BigDecimal("1234567.8"))));
        assertEquals("6,449 zł",plain(text.zl(new BigDecimal("6.4490"))));
        assertEquals("−12,50 zł",plain(text.zl(new BigDecimal("-12.50"))));
        assertEquals("0,00 zł",plain(text.zl(0)));
        assertEquals("—",text.zl(null));
    }
    @Test void quantitiesDropEmptyDecimals(){
        assertEquals("1",text.qty(new BigDecimal("1.00")));
        assertEquals("100",text.qty(new BigDecimal("100")));
        assertEquals("12,5",text.qty(new BigDecimal("12.50")));
    }
    @Test void datesUseWarsawTime(){
        assertEquals("09.01.2026",text.date(java.sql.Date.valueOf("2026-01-09")));
        assertEquals("09.01.2026",text.date(LocalDate.of(2026,1,9)));
        assertEquals("22.12.2026 00:30",text.stamp(java.sql.Timestamp.from(Instant.parse("2026-12-21T23:30:00Z"))));
        assertEquals("—",text.date(null));
        assertEquals("piątek, 9 stycznia",text.day(LocalDate.of(2026,1,9)));
        assertEquals("piątek, 9 stycznia, 08:30",text.visit(java.time.LocalDateTime.of(2026,1,9,8,30)));
        assertEquals("—",text.day(null)+text.visit(""));
    }
    @Test void unreadableTextNeverBreaksThePage(){
        assertEquals("260,99 zł",plain(text.zl("260,99")));
        assertEquals("abc zł",plain(text.zl("abc")));
        assertEquals("5 stycznia",text.date("5 stycznia"));
        assertEquals("5 stycznia",text.stamp("5 stycznia"));
    }
    @Test void onlyPolishNumbersAreGrouped(){
        assertEquals("500 005 204",plain(text.phone("+48500005204")));
        assertEquals("501 112 221",plain(text.phone("501112221")));
        assertEquals("501 112 221",plain(text.phone("+48 501-112 221")));
        assertEquals("+4915112345678",text.phone("+4915112345678"));
        assertEquals("",text.phone(null));
    }
    @Test void searchIgnoresAccentsCaseAndSpacing(){
        assertEquals("przykladowa zolc",SearchText.words("  Przykładowa   ŻÓŁĆ "));
        assertEquals("",SearchText.words(null));
    }
    private static String plain(String value){return value.replace('\u00a0',' ');}
}
