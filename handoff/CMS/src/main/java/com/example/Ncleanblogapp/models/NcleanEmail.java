package com.example.Ncleanblogapp.models;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NcleanEmail {
    private static final String PHONE="Podaj numer telefonu, np. 600 700 800.";
    /** Polski numer ma 9 cyfr, z +48 lub bez. Zagraniczny zaczyna się od + albo 00. Odstępy, kropki i kreski są dowolne.
     *  Znak „+” na końcu GAP zostaje: bez niego bardzo długi tekst zajmuje procesor na wiele godzin. */
    private static final String GAP="[ ()./-]*+", POLISH="(?:(?:(?:[+]|0"+GAP+"0)?"+GAP+"4"+GAP+"8|0)"+GAP+")?[1-9](?:"+GAP+"[0-9]){8}",
        FOREIGN="(?:[+]|0"+GAP+"0)"+GAP+"(?!4"+GAP+"8)[1-9](?:"+GAP+"[0-9]){6,14}";

    @NotBlank(message="Podaj imię lub nazwę firmy.") @Size(max=120, message="Skróć nazwę do 120 znaków.")
    @Pattern(regexp="[^\\r\\n]*", message="Wpisz nazwę w jednym wierszu.")
    private String name;
    /** Nieobowiązkowy: oddzwaniamy na telefon. Brak adresu to pusty tekst, nigdy null. */
    @Email(message="Sprawdź adres e-mail, np. jan@poczta.pl.")
    @Size(max=254, message="Sprawdź adres e-mail, jest za długi.")
    private String email = "";
    @NotNull(message=PHONE) @Size(max=30, message=PHONE)
    @Pattern(regexp=GAP+"(?:"+POLISH+"|"+FOREIGN+")"+GAP, message=PHONE)
    private String telephone;
    @Size(max=160)
    private String offer;
    @NotBlank(message="Napisz krótko, co mamy wyczyścić.") @Size(max=4000, message="Skróć wiadomość do 4000 znaków.")
    private String message;
    /** Źródło wejścia w postaci KANAŁ~/strona. Zła wartość jest pomijana i nie blokuje zapytania. */
    private String origin;

    public void setEmail(String email) {
        this.email = email == null ? "" : email.strip();
    }

    /** Wklejony numer miewa twarde spacje, inne myślniki i znaki, których nie widać w polu. */
    public void setTelephone(String telephone) {
        this.telephone = telephone == null ? null : telephone.replaceAll("\\p{Pd}", "-").replaceAll("[\\p{Z}\\p{C}]+", " ").strip();
    }

    public String cleanOrigin() {
        return origin != null && origin.matches("[A-Z_]{1,12}~/[A-Za-z0-9/._%-]{0,199}") ? origin : "";
    }
}
