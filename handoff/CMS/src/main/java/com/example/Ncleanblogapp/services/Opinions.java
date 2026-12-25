package com.example.Ncleanblogapp.services;

import com.example.Ncleanblogapp.models.Opinion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Prawdziwe opinie z Google i Facebooka. Pierwsze są wpisane w opinionBox.json, kolejne dodaje właściciel w panelu.
 * Żadna nie mówi, z jakiego osiedla jest klient.
 */
public final class Opinions {
    /** Wiersz w tabeli z tekstami strony głównej. */
    public static final String SECTION = "opinie";
    private static final int MOST = 60, TEXT = 600, NAME = 60;
    private static final Pattern PLACE = Pattern.compile("(?:.+\\.)?(?:google\\.(?:com|pl)|goo\\.gl|g\\.co|g\\.page|facebook\\.com|fb\\.com)");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<Opinion> FIRST = read();

    private Opinions() { }

    /** Opinie, które są w kodzie. Widać je, dopóki właściciel nic nie zmieni w panelu. */
    public static List<Opinion> first() {
        return FIRST;
    }

    /** Uszkodzony zapis nie może zatrzymać strony, więc wtedy wracają pierwsze opinie. */
    static List<Opinion> read(String saved) {
        if (saved == null || saved.isBlank()) return FIRST;
        try {
            var opinions = List.copyOf(JSON.readValue(saved, new TypeReference<List<Opinion>>() { }));
            return opinions.stream().allMatch(opinion -> opinion.getAuthor() != null && opinion.getDescription() != null) ? opinions : FIRST;
        } catch (JacksonException | NullPointerException damaged) {
            return FIRST;
        }
    }

    static String saved(List<Opinion> opinions) {
        return JSON.writeValueAsString(opinions);
    }

    /**
     * Trzy opinie, inne na różnych stronach, a na tej samej stronie zawsze te same. To opinie o praniu i ogólne,
     * dłuższe niż dwa słowa. Reflektory i lakier mają własne strony.
     */
    public static List<Opinion> forPage(List<Opinion> all, String slug) {
        var washing = all.stream().filter(opinion -> opinion.getDescription().length() >= 40
            && !opinion.getDescription().toLowerCase().matches("(?s).*(?:reflektor|lakier).*")).toList();
        int first = washing.isEmpty() ? 0 : Math.floorMod(slug.hashCode(), washing.size());
        return IntStream.range(0, washing.size() < 3 ? washing.size() : 3)
            .mapToObj(next -> washing.get((first + next * (washing.size() < 5 ? 1 : 2)) % washing.size())).toList();
    }

    /** Nowa lista z dopisaną albo poprawioną opinią. Nowa jest pierwsza, poprawiona zostaje na swoim miejscu. */
    static List<Opinion> with(List<Opinion> all, String id, Opinion typed) {
        var opinion = clean(typed);
        var changed = new ArrayList<>(all);
        if (id.isEmpty()) {
            if (all.size() >= MOST) throw new FormRejected("Jest już " + MOST + " opinii. Najpierw usuń starszą.");
            changed.add(0, opinion);
        } else {
            changed.set(place(all, id), opinion);
        }
        var seen = new HashSet<String>();
        if (!changed.stream().allMatch(one -> seen.add(one.getId()))) throw new FormRejected("Ta opinia już jest na stronie.");
        return changed;
    }

    static List<Opinion> without(List<Opinion> all, String id) {
        if (all.size() == 1) throw new FormRejected("To ostatnia opinia. Najpierw dodaj nową, potem usuń tę.");
        var changed = new ArrayList<>(all);
        changed.remove(place(all, id));
        return changed;
    }

    /** Numer opinii powstaje z jej treści, więc stara karta w przeglądarce nie usunie innej opinii. */
    private static int place(List<Opinion> all, String id) {
        return IntStream.range(0, all.size()).filter(at -> all.get(at).getId().equals(id)).findFirst()
            .orElseThrow(() -> new FormRejected("Ta opinia zmieniła się w międzyczasie. Sprawdź listę i spróbuj jeszcze raz."));
    }

    private static Opinion clean(Opinion typed) {
        String author = one(typed.getAuthor()), date = one(typed.getDate()), text = one(typed.getDescription()), link = one(typed.getLink());
        if (author.isEmpty()) throw new FormRejected("Wpisz imię klienta.");
        if (text.isEmpty()) throw new FormRejected("Wklej treść opinii.");
        if (author.length() > NAME || date.length() > NAME) throw new FormRejected("Imię i data mogą mieć po " + NAME + " znaków.");
        if (text.length() > TEXT) throw new FormRejected("Opinia jest za długa. Zmieści się " + TEXT + " znaków.");
        String host = host(link);
        if (host == null || link.length() > 600) throw new FormRejected("Wklej link do tej opinii z Google albo Facebooka. Zaczyna się od https://");
        return new Opinion(author, date, text, link, host.matches(".*(?:facebook|fb)\\.com") ? "fb" : "google");
    }

    private static String host(String link) {
        try {
            var address = URI.create(link);
            return "https".equals(address.getScheme()) && address.getUserInfo() == null && address.getHost() != null
                && PLACE.matcher(address.getHost().toLowerCase()).matches() ? address.getHost().toLowerCase() : null;
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    private static String one(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").strip();
    }

    private static List<Opinion> read() {
        try (var file = new ClassPathResource("static/textFiles/opinionBox.json").getInputStream()) {
            return List.copyOf(JSON.readValue(file, new TypeReference<List<Opinion>>() { }));
        } catch (IOException broken) {
            throw new UncheckedIOException(broken);
        }
    }
}
