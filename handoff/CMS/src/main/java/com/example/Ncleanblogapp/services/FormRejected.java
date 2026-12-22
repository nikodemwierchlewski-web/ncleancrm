package com.example.Ncleanblogapp.services;

/** Formularza z panelu nie da się przyjąć. Komunikat jest po polsku i trafia na ekran. */
public class FormRejected extends RuntimeException {
    public FormRejected(String message) {
        super(message);
    }
}
