package pl.nclean.crm.costs;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Lists to choose from must look the same after every restart. */
class CostCategoriesTest {
    @Test void fixedCostsKeepTheirOrder() {
        assertEquals(List.of("Marketing","Leasing","Ubezpieczenie","Księgowość","Telefon","Oprogramowanie","Inne"),
                List.copyOf(CostController.MONTHLY.values()));
    }
}
