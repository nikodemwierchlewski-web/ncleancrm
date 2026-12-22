package pl.nclean.crm.online;

import java.text.Normalizer;
import java.util.*;
import pl.nclean.crm.calendar.CalendarService.District;

/** Only explicit neighbourhood names. Never infer a district from a street number. */
final class WroclawAreas {
    private static final Map<String,List<String>> ESTATES = Map.of(
        "fabryczna", List.of("Gajowice","Grabiszyn","Grabiszynek","Kozanów","Kuźniki","Leśnica",
            "Maślice","Muchobór Mały","Muchobór Wielki","Nowy Dwór","Oporów","Pilczyce","Popowice",
            "Pracze Odrzańskie","Stabłowice","Żerniki","Złotniki"),
        "krzyki", List.of("Bieńkowice","Borek","Brochów","Gaj","Huby","Jagodno","Klecina","Księże",
            "Ołtaszyn","Partynice","Przedmieście Oławskie","Tarnogaj","Wojszyce"),
        "psie pole", List.of("Karłowice","Kowale","Lipa Piotrowska","Pawłowice","Polanowice",
            "Różanka","Sołtysowice","Swojczyce","Strachocin","Wojnów","Widawa","Zakrzów","Zgorzelisko"),
        "stare miasto", List.of("Przedmieście Świdnickie","Szczepin"),
        "srodmiescie", List.of("Biskupin","Dąbie","Nadodrze","Ołbin","Plac Grunwaldzki","Sępolno","Zacisze","Zalesie"));

    private static String key(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT),Normalizer.Form.NFD)
            .replace("ł","l").replaceAll("\\p{M}","").replaceAll("[^a-z0-9]+"," ").strip();
    }

    record Area(long id,String label,List<String> names) {}
    static List<Area> options(List<District> districts) {
        var active=districts.stream().filter(District::active).toList();
        var explicit=new HashSet<String>();
        active.forEach(d->explicit.add(key(d.name())));
        return active.stream().map(d->{
            var names=new ArrayList<String>();
            names.add(key(d.name()));
            ESTATES.getOrDefault(key(d.name()),List.of()).stream().map(WroclawAreas::key)
                .filter(name->!explicit.contains(name)).forEach(names::add);
            return new Area(d.id(),d.name(),names);
        }).toList();
    }

    static Optional<Area> match(String address,List<Area> options) {
        if(address==null) return Optional.empty();
        String text=" "+key(address)+" ";
        var matches=options.stream().filter(a->a.names().stream()
            .anyMatch(n->!n.isBlank() && text.contains(" "+n+" "))).toList();
        return matches.size()==1 ? Optional.of(matches.get(0)) : Optional.empty();
    }
}
