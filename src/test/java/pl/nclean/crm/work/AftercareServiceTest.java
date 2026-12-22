package pl.nclean.crm.work;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AftercareServiceTest {
    @Test void onlyRelevantAdviceIsIncludedOnce(){
        var text=AftercareService.message(List.of("Tapicerka meblowa","Tapicerka meblowa","Dywany i wykładziny"));
        assertTrue(text.contains("materaca"));
        assertEquals(text.indexOf("materaca"),text.lastIndexOf("materaca"));
        assertTrue(text.contains("dywanie"));
        assertFalse(text.contains("auta"));
        assertFalse(text.contains("reflektorów"));
        var car=AftercareService.message(List.of("Tapicerka samochodowa","Polerowanie reflektorów"));
        assertTrue(car.contains("wnętrze auta"));
        assertTrue(car.contains("reflektorów"));
        assertFalse(car.contains("materaca"));
    }
    @Test void unknownCategoryUsesGenericThanksWithoutReview(){
        var text=AftercareService.message(List.of("Nowa usługa"));
        assertTrue(text.contains("Dziękujemy"));
        assertFalse(text.contains("Google"));
        assertFalse(text.contains("wyschnięcia"));
        assertTrue(AftercareService.REVIEW.contains(AftercareService.PROFILE));
    }
}
