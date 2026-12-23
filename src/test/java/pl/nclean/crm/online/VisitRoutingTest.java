package pl.nclean.crm.online;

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
        var windows=OnlineService.openings(day.atTime(8,25),shift,policy,visits);
        assertEquals(List.of(
            new OnlineService.Opening(LocalTime.of(9,0),LocalTime.of(9,30)),
            new OnlineService.Opening(LocalTime.of(13,30),LocalTime.of(14,30)),
            new OnlineService.Opening(LocalTime.of(16,30),LocalTime.of(17,55))),windows);
        for(var w:windows){
            assertTrue(policy.rank(visits,day.atTime(w.start()),(int)w.minutes(),1)>=0);
        }
        assertTrue(OnlineService.openings(day.atTime(17,15),shift,policy,visits).isEmpty());
        assertTrue(OnlineService.openings(day.atTime(7,0),
            new OnlineService.Hours(1,shift.opens(),shift.closes(),false),policy,List.of()).isEmpty());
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
        assertFalse(OnlineService.serves(new CalendarService.Day(christmas,List.of()),8));
        assertTrue(OnlineService.serves(new CalendarService.Day(christmas,krzyki,true),8));
        assertFalse(OnlineService.serves(new CalendarService.Day(christmas,krzyki,true),3));
        assertFalse(OnlineService.serves(new CalendarService.Day(christmas,List.of(),true),8));
        assertTrue(OnlineService.serves(new CalendarService.Day(christmas.plusDays(3),List.of()),8));
        assertFalse(OnlineService.serves(new CalendarService.Day(christmas.plusDays(3),List.of(),true),8));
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
        var slots=List.of(new OnlineService.Slot(first,true,20),
            new OnlineService.Slot(first.plusDays(2),true,5),new OnlineService.Slot(first.plusDays(3),true,0));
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
