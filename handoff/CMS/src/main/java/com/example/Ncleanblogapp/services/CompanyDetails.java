package com.example.Ncleanblogapp.services;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Nazwa, adres i NIP firmy. Wpisuje je i włącza właściciel w panelu, każde osobno. Zanim to zrobi, strona ich nie pokazuje.
 * Dane są tylko w bazie strony, bo kod jest publiczny.
 *
 * @param city kod pocztowy i miejscowość
 */
public record CompanyDetails(String name, String street, String city, String nip, boolean showName, boolean showAddress, boolean showNip) {
    /** Wiersz w tabeli z tekstami strony głównej. */
    public static final String SECTION = "daneFirmy";
    public static final CompanyDetails HIDDEN = new CompanyDetails("", "", "", "", false, false, false);
    private static final ObjectMapper JSON = new ObjectMapper();

    public CompanyDetails {
        name = clean(name);
        street = clean(street);
        city = clean(city);
        nip = clean(nip);
        if (nip.matches("[0-9 -]+")) nip = nip.replaceAll("[ -]", "");
    }

    private static String clean(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").strip();
    }

    /** Uszkodzony zapis nie może zatrzymać strony ani pokazać danych, których właściciel nie włączył. */
    static CompanyDetails read(String saved) {
        if (saved == null || saved.isBlank()) return HIDDEN;
        try {
            return JSON.readValue(saved, CompanyDetails.class);
        } catch (JacksonException damaged) {
            return HIDDEN;
        }
    }

    String saved() {
        return JSON.writeValueAsString(this);
    }

    public String address() {
        return street + ", " + city;
    }

    /** Miejsce dla mapy i wyszukiwarek. Bez włączonego adresu jest to samo miasto. */
    public String place() {
        return showAddress ? address() : "Wrocław";
    }

    void check() {
        if (showName && name.isEmpty()) throw new FormRejected("Najpierw wpisz nazwę firmy, potem ją włącz.");
        if (showAddress && (street.isEmpty() || city.isEmpty())) throw new FormRejected("Najpierw wpisz ulicę, kod i miejscowość, potem włącz adres.");
        if (showNip && nip.isEmpty()) throw new FormRejected("Najpierw wpisz NIP, potem go włącz.");
        if (!city.isEmpty() && !city.matches("\\d{2}-\\d{3} \\S.*")) throw new FormRejected("Wpisz kod i miejscowość, na przykład 50-001 Wrocław.");
        if (!nip.isEmpty() && !properNip(nip)) throw new FormRejected("Ten NIP jest niepoprawny. Sprawdź cyfry.");
        if (name.length() > 160 || street.length() > 160 || city.length() > 160) throw new FormRejected("Tekst jest za długi. Zmieści się do 160 znaków.");
    }

    /** Ostatnia cyfra NIP wynika z poprzednich, więc literówka od razu wychodzi. */
    private static boolean properNip(String nip) {
        if (!nip.matches("\\d{10}")) return false;
        int[] weights = {6, 5, 7, 2, 3, 4, 5, 6, 7};
        int sum = 0;
        for (int i = 0; i < weights.length; i++) sum += weights[i] * (nip.charAt(i) - '0');
        return sum % 11 == nip.charAt(9) - '0';
    }
}
