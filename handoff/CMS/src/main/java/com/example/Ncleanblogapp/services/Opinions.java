package com.example.Ncleanblogapp.services;

import com.example.Ncleanblogapp.models.Opinion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Prawdziwe opinie z Google i Facebooka, wpisane w opinionBox.json. Żadna nie mówi, z jakiego osiedla jest klient. */
public final class Opinions {
    private static final List<Opinion> ALL = read();
    // Na stronie osiedla są opinie o praniu i ogólne, dłuższe niż dwa słowa. Reflektory mają własną stronę.
    private static final List<Opinion> WASHING = ALL.stream()
        .filter(opinion -> opinion.getDescription().length() >= 40 && !opinion.getDescription().toLowerCase().contains("reflektor")).toList();

    private Opinions() { }

    public static List<Opinion> all() {
        return ALL;
    }

    /** Trzy opinie, inne na różnych stronach, a na tej samej stronie zawsze te same. */
    public static List<Opinion> forPage(String slug) {
        int first = Math.floorMod(slug.hashCode(), WASHING.size());
        return IntStream.range(0, 3).mapToObj(next -> WASHING.get((first + next * 2) % WASHING.size())).toList();
    }

    private static List<Opinion> read() {
        try (var file = new ClassPathResource("static/textFiles/opinionBox.json").getInputStream()) {
            return List.copyOf(new ObjectMapper().readValue(file, new TypeReference<List<Opinion>>() { }));
        } catch (IOException broken) {
            throw new UncheckedIOException(broken);
        }
    }
}
