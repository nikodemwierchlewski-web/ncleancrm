package com.example.Ncleanblogapp.services;

import java.text.Normalizer;
import java.util.Locale;

/** Tekst zamieniony na część adresu: małe litery bez polskich znaków, cyfry i myślniki. */
final class Slug {
    private Slug() {}

    static String of(String text, int max) {
        if (text == null) return "";
        String plain = Normalizer.normalize(text.replace('ł', 'l').replace('Ł', 'L'), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String slug = trim(plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-"));
        return slug.length() <= max ? slug : trim(slug.substring(0, max));
    }

    private static String trim(String slug) {
        return slug.replaceAll("^-+|-+$", "");
    }
}
