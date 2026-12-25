package com.example.Ncleanblogapp.services;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import com.example.Ncleanblogapp.services.ServicePages.PriceItem;
import com.example.Ncleanblogapp.services.ServicePages.PriceSection;
import static org.junit.jupiter.api.Assertions.*;

/** Okno wyceny pokazuje najpierw to, w co klient kliknął. */
class QuoteTest {
    static PriceItem item(String name,String amount,Integer from) { return new PriceItem(name,"",amount,from==null ? null : BigDecimal.valueOf(from),"szt."); }
    static final List<PriceSection> PRICES=List.of(
        new PriceSection(ServicePages.FURNITURE,List.of(item("Kanapa / sofa 2/3 osobowa","Od 120 zł",120),item("Narożnik 3-osobowy","Od 250 zł",250),item("Narożnik duży","Od 300 zł",300),item("Fotel","Od 70 zł",70),item("Materac","Od 80 zł",80))),
        new PriceSection(ServicePages.CARS,List.of(item("Pranie fotela samochodowego","Od 50 zł",50),item("Komplet tapicerki materiałowej","Od 200 zł",200))),
        new PriceSection(ServicePages.HEADLIGHTS,List.of(item("Polerowanie reflektorów","200–300 zł",200),item("Zabezpieczenie po polerowaniu","W cenie",null))));

    @Test void tilesShowTheLowestPriceOrOnlyTheName() {
        assertEquals("[Kanapa od 120 zł, Tapicerka auta od 200 zł, Narożnik od 250 zł, Materac od 80 zł, Dywan null, Reflektory 200–300 zł]",
            Quote.tiles(PRICES).stream().map(tile->tile.name()+" "+tile.amount()).toList().toString());
        assertEquals("kanapa od 120 zł, tapicerka auta od 200 zł, narożnik od 250 zł",Quote.examples(PRICES));
        assertEquals(6,Quote.tiles(List.of()).size());
        assertEquals("",Quote.examples(List.of()));
    }

    @ParameterizedTest @CsvSource({"kanapa,1,true","naroznik,2,false","auta,2,false","reflektory,1,true","materac,1,true","fotele,1,true","kanapy,3,false"})
    void windowStartsWithTheChosenThing(String key,int first,boolean picked) {
        var window=Quote.window(key,PRICES,true);
        assertEquals(first,window.first().size());
        assertEquals(picked,window.picked());
        assertFalse(window.describe());
        // Każdą pozycję do wyboru widać dokładnie raz, a „w cenie” nie jest pozycją.
        var all=new java.util.ArrayList<>(window.first().stream().map(row->row.item().name()).toList());
        window.rest().forEach(section->section.items().forEach(item->all.add(item.name())));
        assertEquals(8,all.size());
        assertEquals(8,new java.util.HashSet<>(all).size());
        assertFalse(all.contains("Zabezpieczenie po polerowaniu"));
    }

    @Test void thingOutsideThePriceListAsksForADescription() {
        assertTrue(Quote.window("ozonowanie",PRICES,true).describe());
        assertTrue(Quote.window("dywany",PRICES,true).describe());
        assertFalse(Quote.window(null,PRICES,false).describe());
        assertFalse(Quote.window("nie-ma",PRICES,false).first().isEmpty());
        assertTrue(Quote.window(null,List.of(),false).describe());
        // Mycie auta ma pozycję do wyceny, więc klient ją zaznacza, a cenę dostaje po zdjęciu.
        var wash=new java.util.ArrayList<>(PRICES);
        wash.add(new PriceSection(ServicePages.WASH,List.of(item("Mycie samochodu z zewnątrz","Do wyceny",null))));
        var window=Quote.window("mycie",wash,true);
        assertFalse(window.describe());
        assertEquals("Mycie samochodu z zewnątrz",window.first().get(0).item().name());
        assertTrue(window.picked());
        // Przy lakierze klient sam wybiera jeden etap albo korektę. Bez wybranej usługi lakieru nie ma wśród najczęstszych.
        wash.add(new PriceSection(ServicePages.PAINT,List.of(item("Polerowanie lakieru, jeden etap","800–1500 zł",800),item("Korekta lakieru","1500–3000 zł",1500))));
        window=Quote.window("lakier",wash,true);
        assertEquals(List.of("Polerowanie lakieru, jeden etap","Korekta lakieru"),window.first().stream().map(row->row.item().name()).toList());
        assertFalse(window.picked());
        assertTrue(Quote.window(null,wash,false).first().stream().noneMatch(row->row.service()==ServicePages.PAINT));
    }
}
