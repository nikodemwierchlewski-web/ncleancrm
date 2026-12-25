package com.example.Ncleanblogapp.services;

import java.text.Normalizer;
import java.util.Locale;

/** Tekst zamieniony na część adresu: małe litery bez polskich znaków, cyfry i myślniki. */
final class Slug {
    private Slug() {}

    static String of(String text, int max) {
        if (text == null) return "";
        String slug = trim(plain(text).replaceAll("[^a-z0-9]+", "-"));
        return slug.length() <= max ? slug : trim(slug.substring(0, max));
    }

    /** Małe litery bez ogonków i kresek, do porównywania tekstów. */
    static String plain(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace('ł', 'l'), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private static String trim(String slug) {
        return slug.replaceAll("^-+|-+$", "");
    }
}
