package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;
import static java.util.Map.entry;

/**
 * The list a client ticked on nclean.pl/cennik. The website writes it into the message as "• name × quantity" (wycena.js).
 * Only the pairs below are filled in. Anything else is left for the owner, because a wrong guess would give a wrong price.
 */
record PickedServices(Map<String,BigDecimal> amounts,List<String> unmatched) {
    private static final Pattern LINE=Pattern.compile("^• (.{2,120}?) × ([0-9]{1,3}(?:,[0-9]{1,2})?)( m²)?$",Pattern.MULTILINE);

    /** One website item is this many units of the CRM service. */
    record Match(String service,int units) {}
    static final Map<String,Match> SERVICES=Map.ofEntries(
        entry("Pranie kanapy lub sofy 2/3 osobowej",new Match("Kanapa / sofa",1)),
        entry("Narożnik mały",new Match("Narożnik",1)),
        entry("Narożnik duży",new Match("Narożnik",1)),
        entry("Narożnik w kształcie U",new Match("Narożnik",1)),
        entry("Fotel",new Match("Fotel",1)),
        entry("Krzesło tapicerowane",new Match("Krzesło tapicerowane",1)),
        entry("Poduszka tapicerowana",new Match("Poduszka tapicerowana",1)),
        entry("Gondola / wózek / fotelik samochodowy",new Match("Gondola / wózek / fotelik",1)),
        entry("Pranie fotela samochodowego",new Match("Fotel samochodowy",1)),
        entry("Pranie dwóch przednich foteli",new Match("Fotel samochodowy",2)),
        entry("Pranie tylnej kanapy",new Match("Tylna kanapa auta",1)),
        entry("Komplet tapicerki materiałowej",new Match("Komplet siedzeń",1)),
        entry("Pranie dywaników samochodowych",new Match("Dywanik samochodowy",1)),
        entry("Czyszczenie wykładziny podłogowej",new Match("Wykładzina podłogowa auta",1)),
        entry("Czyszczenie bagażnika",new Match("Bagażnik",1)),
        entry("Kompleksowe czyszczenie wnętrza auta",new Match("Całe wnętrze samochodu",1)),
        entry("Pranie dywanu z krótkim włosiem",new Match("Pranie dywanu",1)),
        entry("Pranie wykładziny",new Match("Pranie wykładziny",1)),
        entry("Polerowanie reflektorów",new Match("Polerowanie pary reflektorów",1)));

    /** Website names of one CRM service with their units, so the calendar on nclean.pl can start from the client's list. */
    static Map<String,Integer> siteNames(String service){
        var names=new TreeMap<String,Integer>();
        SERVICES.forEach((name,match)->{if(match.service().equals(service)) names.put(name,match.units());});
        return names;
    }

    /** @param available names of the services the owner still offers */
    static PickedServices read(String message,Set<String> available){
        var amounts=new LinkedHashMap<String,BigDecimal>();
        var unmatched=new ArrayList<String>();
        var lines=LINE.matcher(message==null?"":message);
        while(lines.find()){
            var quantity=new BigDecimal(lines.group(2).replace(',','.'));
            if(quantity.signum()==0) continue;
            var match=SERVICES.get(lines.group(1).strip());
            if(match!=null && available.contains(match.service()))
                amounts.merge(match.service(),quantity.multiply(BigDecimal.valueOf(match.units())),BigDecimal::add);
            else unmatched.add(lines.group().substring(2));
        }
        return new PickedServices(amounts,unmatched);
    }
}
