package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class PickedServicesTest {
    private static final Set<String> ALL=new HashSet<>(PickedServices.SERVICES.values().stream().map(PickedServices.Match::service).toList());

    @Test void sameServiceIsAddedUpAndASetCountsItsPieces(){
        var picked=PickedServices.read("Z cennika:\n• Narożnik 3-osobowy × 1\n• Narożnik duży × 2\n• Pranie fotela samochodowego × 1\n"
            +"• Pranie dwóch przednich foteli × 1\n• Materac jednostronnie / dwustronnie × 1\nRazem od 640 zł, cena orientacyjna.\n",ALL);
        assertEquals(Map.of("Narożnik",new BigDecimal("1"),"Narożnik duży",new BigDecimal("2"),"Fotel samochodowy",new BigDecimal("3"),
            "Materac jednostronnie",new BigDecimal("1")),picked.amounts());
        assertEquals(List.of(),picked.unmatched());
    }

    /** An owner who keeps one corner sofa in the catalogue still gets all three sizes from the website. */
    @Test void missingSizeFallsBackToTheGeneralService(){
        var few=new HashSet<>(ALL);
        few.removeAll(Set.of("Narożnik duży","Narożnik w kształcie U"));
        assertEquals(Map.of("Narożnik",new BigDecimal("3")),PickedServices.read("• Narożnik mały × 1\n• Narożnik duży × 2",few).amounts());
        assertEquals(Set.of("Narożnik 3-osobowy","Narożnik mały","Narożnik duży","Narożnik w kształcie U"),PickedServices.siteNames("Narożnik",few).keySet());
        assertEquals(Set.of("Narożnik 3-osobowy","Narożnik mały"),PickedServices.siteNames("Narożnik",ALL).keySet());
        assertEquals(List.of("Narożnik duży × 1"),PickedServices.read("• Narożnik duży × 1",Set.of("Fotel")).unmatched());
    }

    @ParameterizedTest @NullSource
    @ValueSource(strings={"","Narożnik duży × 1","• Fotel x 2","• Fotel × 0","• Fotel × -1","• Fotel × 1000","• Fotel × 1,234","• Fotel ×","Mam • Fotel × 2","• Fotel × 2 i dywan"})
    void ordinaryTextChangesNothing(String message){
        assertEquals(new PickedServices(Map.of(),List.of()),PickedServices.read(message,ALL));
    }

    /** The website and this list use the same names. A renamed price would silently stop filling the quote. */
    @Test void everyPairIsOnThePreparedWebsitePages() throws Exception {
        var text=new StringBuilder();
        for(String page:List.of("pranie-tapicerki-meblowej-wroclaw","pranie-tapicerki-samochodowej-wroclaw","pranie-dywanow-i-wykladzin-wroclaw","Polerowanie-reflektorow-wroclaw","mobilne-mycie-samochodu-wroclaw","polerowanie-lakieru-wroclaw"))
            text.append(Files.readString(Path.of("handoff/CMS/content/"+page+".html")));
        for(String name:PickedServices.SERVICES.keySet()) if(!name.equals("Narożnik mały")) assertTrue(text.toString().contains(">"+name+"</h3>"),name);
    }

    @Test void carWashTellsAboutTheWeatherAndOtherServicesDoNot(){
        assertTrue(PickedServices.condition("Mycie samochodu z zewnątrz").contains("powyżej 15°C"));
        assertTrue(PickedServices.SERVICES.containsKey("Mycie samochodu z zewnątrz"));
        assertNull(PickedServices.condition("Kanapa / sofa"));
        // Every paint service from the website is quoted before an hour is picked.
        for(String service:ALL) assertEquals(service.contains("lakier"),PickedServices.quotedFirst(service),service);
    }
}
