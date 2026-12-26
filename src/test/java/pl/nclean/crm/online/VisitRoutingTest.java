package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import pl.nclean.crm.calendar.CalendarService;
import pl.nclean.crm.shared.WroclawAreas;
import static org.junit.jupiter.api.Assertions.*;

class VisitRoutingTest {
    @Test void openWindowsRespectGridBuffersAndDayBoundaries(){
        var shift=new OnlineService.Hours(1,LocalTime.of(8,0),LocalTime.of(18,0),true);
        var visits=List.of(visit(10,1),visit(12,2),visit(15,1));
        var windows=VisitPlanner.openings(day.atTime(8,25),shift,policy,visits);
        assertEquals(List.of(
            new OnlineService.Opening(LocalTime.of(9,0),LocalTime.of(9,30)),
            new OnlineService.Opening(LocalTime.of(13,30),LocalTime.of(14,30)),
            new OnlineService.Opening(LocalTime.of(16,30),LocalTime.of(17,55))),windows);
        for(var w:windows){
            assertTrue(policy.rank(visits,day.atTime(w.start()),(int)w.minutes(),1)>=0);
        }
        assertTrue(VisitPlanner.openings(day.atTime(17,15),shift,policy,visits).isEmpty());
        assertTrue(VisitPlanner.openings(day.atTime(7,0),
            new OnlineService.Hours(1,shift.opens(),shift.closes(),false),policy,List.of()).isEmpty());
    }
    @Test void paintWorkTakesTheWholeDayAlsoWhenTheDayIsShorter(){
        var hours=java.util.stream.IntStream.rangeClosed(1,7).mapToObj(n->new OnlineService.Hours(n,LocalTime.of(9,0),LocalTime.of(17,0),true)).toList();
        var areas=List.of(new CalendarService.District(1,"Test","",true));
        var days=List.of(new CalendarService.Day(day,areas,true),new CalendarService.Day(day.plusDays(1),areas,true));
        List<Map<String,Object>> services=List.of(service(1,"Korekta lakieru",1440),service(2,"Kanapa / sofa",600));
        var schedule=new VisitPlanner.Schedule(day.atTime(6,0),days,hours,policy,List.of(visit(15,1)),areas,services);
        // One start a day and only on a day without other visits. Other work still has to end before closing time.
        var paint=VisitPlanner.plan(schedule,Offer.calculate(services,Map.of(1L,BigDecimal.ONE),Map.of()),1);
        assertEquals(2,paint.slots().size());
        assertEquals(1,paint.free().size());
        assertEquals(day.plusDays(1),paint.free().get(0).toLocalDate());
        assertFalse(paint.free().get(0).toLocalTime().isBefore(LocalTime.of(9,0).plusMinutes(policy.setup())));
        assertTrue(VisitPlanner.plan(schedule,Offer.calculate(services,Map.of(2L,BigDecimal.ONE),Map.of()),1).slots().isEmpty());
    }
    private static Map<String,Object> service(long id,String name,int minutes){
        return Map.of("id",id,"name",name,"unit","szt.","minutes",minutes,"price",BigDecimal.TEN);
    }
    @Test void clientsDoNotSeeHoursThatStartTooSoon(){
        var now=LocalDateTime.of(2027,3,22,10,45);
        var plan=new OnlineService.Plan(30,java.util.stream.IntStream.rangeClosed(11,15).mapToObj(hour->new OnlineService.Slot(now.toLocalDate().atTime(hour,0),true)).toList());
        assertEquals(List.of(now.toLocalDate().atTime(14,0),now.toLocalDate().atTime(15,0)),plan.forClient(now,null).free());
        assertEquals(LocalTime.of(12,0),plan.forClient(now,"2027-03-22T12:00").slots().get(0).time().toLocalTime());
        assertEquals(5,plan.free().size());
    }
    @Test void holidaysStayClosedUntilTheOwnerPicksAreas(){
        var krzyki=List.of(new CalendarService.District(8,"Krzyki","",true));
        var christmas=LocalDate.of(2026,12,25);
        assertFalse(VisitPlanner.open(new CalendarService.Day(christmas,List.of())));
        assertTrue(VisitPlanner.open(new CalendarService.Day(christmas,krzyki,true)));
        assertFalse(VisitPlanner.open(new CalendarService.Day(christmas,List.of(),true)));
        assertTrue(VisitPlanner.open(new CalendarService.Day(christmas.plusDays(3),List.of())));
        assertFalse(VisitPlanner.open(new CalendarService.Day(christmas.plusDays(3),List.of(),true)));
    }
    @Test void onlyThePlanOrAConfirmedVisitMakesADayCheaper(){
        var krzyki=new CalendarService.Day(day,List.of(new CalendarService.District(8,"Krzyki","",true)));
        assertTrue(VisitPlanner.near(krzyki,8,List.of()));
        assertFalse(VisitPlanner.near(krzyki,3,List.of()));
        assertTrue(VisitPlanner.near(krzyki,3,List.of(visit(10,3))));
        assertFalse(VisitPlanner.near(new CalendarService.Day(day.plusDays(1),List.of()),3,List.of(visit(10,3))));
        assertFalse(VisitPlanner.near(new CalendarService.Day(day,List.of(),true),3,List.of(visit(10,3))));
        assertFalse(VisitPlanner.near(new CalendarService.Day(day,List.of(new CalendarService.District(8,"Krzyki","",false)),true),8,List.of()));
    }
    @Test void smallOrderCostsTheMinimumUntilTheOwnerAgreesOnAPrice(){
        var sofa=new Offer(List.of(new Offer.Line(1,"Kanapa / sofa","szt.",BigDecimal.ONE,new BigDecimal("120.00"),new BigDecimal("120.00"))));
        assertTrue(sofa.belowMinimum() && sofa.nearby().belowMinimum());
        assertEquals(new BigDecimal("30.00"),sofa.missing());
        assertEquals(new BigDecimal("150.00"),Offer.atLeast(sofa.nearby().total()));
        assertEquals(new BigDecimal("150.01"),Offer.atLeast(new BigDecimal("150.01")));
        assertTrue(sofa.message().contains("Razem 120,00 zł. Minimalne zamówienie to 150 zł, więc za brakujące 30,00 zł wyczyścimy coś jeszcze."),sofa.message());
        assertTrue(sofa.nearby().nearSummary().endsWith("coś jeszcze."));
        var agreed=new Offer(List.of(new Offer.Line(1,"Kanapa / sofa","szt.",BigDecimal.ONE,new BigDecimal("120.00"),new BigDecimal("130.00"))));
        assertFalse(agreed.belowMinimum());
        // Without a price in the catalogue there is nothing to compare.
        assertFalse(new Offer(List.of(new Offer.Line(1,"Mycie","szt.",BigDecimal.ONE,BigDecimal.ZERO,BigDecimal.ZERO))).belowMinimum());
    }
    @Test void discountIsTenPercentOfEveryPriceUntilTheOwnerChangesIt(){
        var offer=new Offer(List.of(new Offer.Line(1,"Narożnik","szt.",BigDecimal.ONE,new BigDecimal("250.00"),new BigDecimal("250.00")),
            new Offer.Line(2,"Dywan","m²",new BigDecimal("3.5"),new BigDecimal("19.99"),new BigDecimal("19.99"))));
        assertFalse(offer.discounted());
        var cheaper=offer.nearby();
        assertTrue(cheaper.discounted());
        assertEquals(List.of(new BigDecimal("225.00"),new BigDecimal("17.99")),cheaper.lines().stream().map(Offer.Line::price).toList());
        assertEquals(new BigDecimal("287.97"),cheaper.total());
        assertFalse(offer.belowMinimum() || cheaper.belowMinimum() || cheaper.summary().contains("Minimalne"));
    }
    @Test void locationHintsAreExplicitAndUnambiguous(){
        var areas=WroclawAreas.options(List.of(
            new CalendarService.District(8,"Krzyki","",true),
            new CalendarService.District(3,"Fabryczna","",true),
            new CalendarService.District(4,"Psie Pole","",false)));
        assertEquals(8,WroclawAreas.match("Wrocław, OLTASZYN",areas).orElseThrow().id());
        assertEquals(3,WroclawAreas.match("Muchobór-Wielki 3",areas).orElseThrow().id());
        assertTrue(WroclawAreas.match("Gajowicka 10",areas).isEmpty());
        assertTrue(WroclawAreas.match("Gaj, Popowice",areas).isEmpty());
        assertTrue(WroclawAreas.match("Psie Pole",areas).isEmpty());
    }
    /** A client who comes from a district page starts the calendar in the right part of the city. */
    @Test void everyDistrictPageOfTheWebsiteChoosesAnArea() throws Exception {
        var names=List.of("Fabryczna","Krzyki","Psie Pole","Stare Miasto","Śródmieście");
        var areas=WroclawAreas.options(java.util.stream.IntStream.range(0,5)
            .mapToObj(i->new CalendarService.District(i,names.get(i),"",true)).toList());
        var slugs=new tools.jackson.databind.ObjectMapper().readTree(java.nio.file.Files.readString(java.nio.file.Path.of("handoff/CMS/content/zamiany.json"))).get("pages");
        assertTrue(slugs.size()>=20);
        for(var slug:slugs){
            String name=slug.asString().replace("pranie-tapicerki-","");
            if(!name.startsWith("dzielnice")) assertTrue(WroclawAreas.match(name,areas).isPresent(),name);
        }
        for(var pair:java.util.Map.of("Kleczków","Śródmieście","Gądów Mały","Fabryczna","Osobowice","Psie Pole","Rynek 5","Stare Miasto").entrySet())
            assertEquals(names.indexOf(pair.getValue()),WroclawAreas.match(pair.getKey(),areas).orElseThrow().id(),pair.getKey());
    }
    private final VisitRouting policy=new VisitRouting(20,5,5,0,Set.of("1_2"));
    private final LocalDate day=LocalDate.now().plusDays(4);
    private VisitRouting.Visit visit(int hour,long area){
        return new VisitRouting.Visit(day.atTime(hour,0),day.atTime(hour+1,0),area);
    }
    @Test void boundariesOnBothSidesAndMidnight(){
        var visits=List.of(visit(10,1));
        assertEquals(-1,policy.rank(visits,day.atTime(11,29),60,1));
        assertEquals(-1,policy.rank(visits,day.atTime(8,31),60,1));
        assertTrue(policy.rank(visits,day.atTime(11,30),60,1)>=0);
        assertTrue(policy.rank(visits,day.atTime(8,30),60,1)>=0);
        assertEquals(-1,policy.rank(List.of(visit(0,1)),day.minusDays(1).atTime(22,31),60,1));
    }
    @Test void sameAreaThenNearbyThenDistant(){
        var visits=List.of(visit(10,1));
        var start=day.atTime(11,30);
        assertTrue(policy.rank(visits,start,30,1)<policy.rank(visits,start,30,2));
        assertTrue(policy.rank(visits,start,30,2)<policy.rank(visits,start,30,3));
        assertTrue(policy.rank(visits,start,30,1)<policy.rank(visits,start.plusMinutes(60),30,1));
    }
    @Test void suggestionsPreferNextThreeDaysAndLeaveCalendarOrdered(){
        var first=day.atTime(8,0);
        var slots=List.of(new OnlineService.Slot(first,true,20,false),
            new OnlineService.Slot(first.plusDays(2),true,5,false),new OnlineService.Slot(first.plusDays(3),true,0,false));
        var plan=new OnlineService.Plan(30,slots);
        assertEquals(first.plusDays(2),plan.free().get(0));
        assertEquals(first,plan.slots().get(0).time());
    }
    @Test void suggestsOnlyUsefulSwapsAndPrioritizesWarnings(){
        assertEquals(1,policy.advice(List.of(visit(8,1),visit(10,3),visit(12,1)),day).size());
        assertTrue(policy.advice(List.of(visit(8,1),visit(10,1),visit(12,3)),day).isEmpty());
        assertTrue(policy.advice(List.of(visit(8,1),visit(9,3),visit(12,1)),day).get(0).contains("30 min"));
    }
}
