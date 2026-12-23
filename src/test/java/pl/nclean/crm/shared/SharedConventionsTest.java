package pl.nclean.crm.shared;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SharedConventionsTest {
    @Test void calendarBoundariesCoverYearCrossingAndLeapMonths() {
        var week=BusinessDates.period(LocalDate.of(2027,1,1),"week");
        assertEquals(LocalDate.of(2026,12,28),week.start());
        assertEquals(LocalDate.of(2027,1,3),week.end());
        assertEquals(LocalDate.of(2026,12,21),week.previous());
        assertEquals(LocalDate.of(2027,1,4),week.next());
        var leap=BusinessDates.period(LocalDate.of(2028,2,12),"month");
        assertEquals(LocalDate.of(2028,2,29),leap.end());
        assertThrows(IllegalArgumentException.class,()->BusinessDates.period(LocalDate.of(1999,12,31),"day"));
    }

    @Test void boundedDecimalsKeepMissingDataDistinctFromZeroAndRejectRounding() {
        assertNull(DecimalInput.parse("",2,new BigDecimal("100"),true));
        assertEquals(new BigDecimal("0.00"),DecimalInput.parse("0",2,new BigDecimal("100"),false));
        assertEquals(new BigDecimal("12.35"),DecimalInput.parse("12,35",2,new BigDecimal("100"),false));
        for(String bad:new String[]{"", "-1", "100.01", "12.351"}) {
            assertThrows(IllegalArgumentException.class,()->DecimalInput.parse(bad,2,new BigDecimal("100"),false));
        }
    }

    @Test void publicHolidaysFollowTheActAndEaster() {
        var free=LocalDate.of(2027,1,1).datesUntil(LocalDate.of(2028,1,1)).filter(day->PolishHolidays.name(day)!=null).map(LocalDate::toString).toList();
        assertEquals(List.of("2027-01-01","2027-01-06","2027-03-28","2027-03-29","2027-05-01","2027-05-03","2027-05-16",
            "2027-05-27","2027-08-15","2027-11-01","2027-11-11","2027-12-24","2027-12-25","2027-12-26"),free);
        for(var easter:List.of("2024-03-31","2025-04-20","2026-04-05","2028-04-16","2035-03-25","2038-04-25"))
            assertEquals("Wielkanoc",PolishHolidays.name(LocalDate.parse(easter)));
        assertEquals("Boże Ciało",PolishHolidays.name(LocalDate.of(2026,6,4)));
        assertNull(PolishHolidays.name(LocalDate.of(2024,12,24)));
        assertEquals("Wigilia",PolishHolidays.name(LocalDate.of(2025,12,24)));
    }
}
