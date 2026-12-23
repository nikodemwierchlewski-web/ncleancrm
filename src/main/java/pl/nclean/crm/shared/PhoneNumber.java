package pl.nclean.crm.shared;

/**
 * Numbers are typed, pasted from Messenger or copied from a phone book, so spaces of any kind, dots, dashes and
 * invisible direction marks are skipped. static/js/routes.js repeats these rules in the browser.
 */
public final class PhoneNumber {
    private PhoneNumber() {}

    /** The number without decoration. Letters stay, so that the caller can still refuse them. */
    public static String plain(String value) {
        return value == null ? "" : value.replaceAll("[\\p{Z}\\p{C}\\p{Pd}()./]", "");
    }

    /** What to look for in saved numbers: any part of one, or a complete Polish number without its prefix. */
    public static String fragment(String value) {
        return plain(value).replaceFirst("^(?:\\+48|0048|48|0)([1-9][0-9]{8})$", "$1");
    }

    /** +48 with nine digits or a foreign number with its prefix. */
    public static String full(String value) {
        String number = plain(value).replaceFirst("^00", "+").replaceFirst("^(?:0|48)?([1-9][0-9]{8})$", "+48$1");
        if (!number.matches("\\+48[1-9][0-9]{8}|\\+(?!48)[1-9][0-9]{6,14}"))
            throw new IllegalArgumentException("Sprawdź telefon. Polski numer ma 9 cyfr, a zagraniczny zaczyna się od + i numeru kraju.");
        return number;
    }
}
