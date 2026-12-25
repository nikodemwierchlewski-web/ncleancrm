package com.example.Ncleanblogapp.models;

import java.time.LocalDateTime;

/** Osoba z newslettera PoloNarko na liście i przy wysyłce, bez powiązanych próśb o zmianę danych. */
public record Subscriber(Long id, String name, String email, String telephone, boolean approved, LocalDateTime since) {
    /** „500 600 700” czyta się i dyktuje łatwiej niż dziewięć cyfr w ciągu. */
    public String phone() {
        return telephone != null && telephone.matches("[0-9]{9}") ? telephone.replaceAll("(...)(?=.)", "$1 ") : telephone;
    }
}
