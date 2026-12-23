package com.example.Ncleanblogapp.services;

import org.springframework.validation.BindingResult;

/** Formularza z panelu nie da się przyjąć. Komunikat jest po polsku i trafia na ekran. */
public class FormRejected extends RuntimeException {
    public FormRejected(String message) {
        super(message);
    }

    /** Szczegóły stoją przy polach, a na górze jest powód, dla którego nic nie zapisano. */
    public static void whenInvalid(BindingResult form) {
        if (form.hasErrors()) throw new FormRejected("Nie zapisano. Popraw to, co zaznaczone.");
    }
}
