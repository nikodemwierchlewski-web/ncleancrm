package pl.nclean.crm.online;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import pl.nclean.crm.records.CustomerAcquisitionSource;
import static org.junit.jupiter.api.Assertions.*;

class OriginTest {
    @Test void readsChannelAndLandingPage(){
        var origin=Origin.parse("GOOGLE_ADS~/pranie-tapicerki-meblowej-wroclaw");
        assertEquals(new Origin("GOOGLE_ADS","/pranie-tapicerki-meblowej-wroclaw"),origin);
        assertEquals(origin,Origin.parse(origin.code()));
        assertEquals("Google, wyszukiwarka · wejście: Strona główna",Origin.parse("GOOGLE_SEO~/").text());
        assertEquals("/wrocław",Origin.page("/wroc%C5%82aw"));
        assertEquals("/zly%zz",Origin.page("/zly%zz"));
        assertNull(Origin.parse("DIRECT~").landing());
    }

    @ParameterizedTest @NullSource
    @ValueSource(strings={"","GOOGLE_ADS","REFERRAL~/","google_ads~/","META~https://example.invalid/","META~/<b>","META~/a?tel=600000001"})
    void badValueIsOnlyUnknown(String value){assertEquals(Origin.UNKNOWN,Origin.parse(value));}

    @Test void everySuggestionIsAValidCustomerSource(){
        for(String channel:Origin.LABELS.keySet()){
            String source=new Origin(channel,null).customerSource();
            assertEquals(source,CustomerAcquisitionSource.normalize(source));
        }
    }
}
