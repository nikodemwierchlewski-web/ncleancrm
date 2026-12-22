package pl.nclean.crm.work;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import static org.junit.jupiter.api.Assertions.*;

class VisitResultTest {
    private final Map<String,Object> order = new HashMap<>(Map.of("status","DONE",
        "total",new BigDecimal("390.00"),"final_total",new BigDecimal("300.00"),"work_minutes",90));
    private final Map<String,Object> item = new HashMap<>(Map.of("position",0,
        "forecast_defined",true,"chemical_cost",new BigDecimal("30.00"),
        "actual_defined",true,"actual_source","MEASURED","standard_work_minutes",new BigDecimal("120")));
    private final Map<String,Object> chemical = new HashMap<>(Map.of("item_position",0,
        "chemical_id",1L,"unit","ml","quantity",BigDecimal.ONE,"amount",new BigDecimal("12.50")));
    private VisitResult calculate(){
        return VisitResult.calculate(order,List.of(item),List.of(chemical),List.of(chemical));
    }
    @Test void actualUsesFinalAmountAndOneCostPerMaterial(){
        var other = new HashMap<>(chemical);
        other.put("chemical_id",2L);
        var result=VisitResult.calculate(order,List.of(item),List.of(chemical),List.of(chemical,other));
        assertEquals(new BigDecimal("275.00"),result.remaining());
        assertEquals(new BigDecimal("183.33"),result.hourly());
        assertFalse(result.estimatedChemistry());
    }
    @Test void plannedUsesForecastAndStandardTime(){
        order.put("status","PLANNED");
        assertEquals(new BigDecimal("360.00"),calculate().remaining());
        assertEquals(new BigDecimal("180.00"),calculate().hourly());
        assertTrue(calculate().estimatedTime());
        item.put("forecast_defined",false);
        assertNull(calculate().remaining());
    }
    @Test void unknownCostsAreNeverFree(){
        chemical.remove("amount");
        assertNull(calculate().remaining());
        assertNull(calculate().hourly());
        assertEquals(1,calculate().missing());
    }
    @Test void partialMeasurementDoesNotQualify(){
        var another = new HashMap<>(chemical);
        another.put("unit","g");
        assertNull(VisitResult.calculate(order,List.of(item),List.of(chemical),List.of(another)).remaining());
    }
    @Test void zeroUseAndZeroTimeDiffer(){
        order.put("work_minutes",0);
        item.put("actual_source","NONE");
        chemical.put("quantity",BigDecimal.ZERO);
        chemical.put("amount",BigDecimal.ZERO);
        assertEquals(new BigDecimal("300.00"),calculate().remaining());
        assertNull(calculate().hourly());
    }
    @Test void cancellationAndUnconfirmedPrice(){
        order.remove("final_total");
        assertNull(calculate().remaining());
        order.put("status","CANCELLED");
        assertNull(calculate());
    }
    @Test void rendersEstimateAndMissingDataWithoutServer(){
        var engine=new SpringTemplateEngine();
        var loader=new ClassLoaderTemplateResolver();
        loader.setPrefix("templates/");loader.setSuffix(".html");
        engine.setTemplateResolver(loader);engine.addDialect(new pl.nclean.crm.ui.PolishTextDialect());
        var context = new Context(Locale.forLanguageTag("pl"));
        item.put("actual_source","STANDARD");
        context.setVariable("visitResult",calculate());
        var html=engine.process("work/result",context);
        assertTrue(html.contains("szacunek"));
        assertTrue(html.contains("287,50 zł"));
        item.put("actual_defined",false);
        context.setVariable("visitResult",calculate());
        assertTrue(engine.process("work/result",context).contains("Brak danych"));
    }
}
