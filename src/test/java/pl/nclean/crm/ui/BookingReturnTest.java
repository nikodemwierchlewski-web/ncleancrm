package pl.nclean.crm.ui;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookingReturnTest {
    @Test void navigationIsLimitedToKnownScreensAndUsesTheSavedCustomer() {
        assertEquals("/today?date=2026-11-20&saved=7#today-order-7", BookingReturn.destination(Map.of("origin","today","day","2026-11-20"),7,4L));
        assertEquals("/calendar?day=2026-11-20&saved=7", BookingReturn.destination(Map.of("origin","calendar","day","2026-11-20"),7,4L));
        assertEquals("/customers/4?saved=7#visit-7", BookingReturn.destination(Map.of("origin","customer","day","2026-11-20","customer","999"),7,4L));
        assertTrue(BookingReturn.destination(Map.of("origin","//evil.example","day","2026-11-20"),7,null).startsWith("/orders?"));
    }
    @Test void seriesMustBeExplicitAndHistorical() {
        assertEquals("/orders?day=2026-11-20&history=true&saved=7#new-order",BookingReturn.destination(Map.of("day","2026-11-20","historical","true","after_save","history"),7,null));
        assertFalse(BookingReturn.destination(Map.of("day","2026-11-20","after_save","history"),7,null).contains("history=true"));
    }
}
