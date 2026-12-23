package pl.nclean.crm.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Bounded decimal input; each feature still owns its scale and business limits. */
public final class DecimalInput {
    private DecimalInput() {}

    /** Plain digits only. „1e400000000” is a short text, but its first rounding would fill the whole memory. */
    public static BigDecimal number(String value) {
        String text = value.strip().replace(',', '.');
        if (text.length() > 40 || text.indexOf('e') >= 0 || text.indexOf('E') >= 0) throw new NumberFormatException();
        return new BigDecimal(text);
    }

    public static BigDecimal parse(String value, int scale, BigDecimal max, boolean nullable) {
        if (value == null || value.isBlank()) {
            if (nullable) return null;
            throw new IllegalArgumentException("Uzupełnij wymagane kwoty i parametry.");
        }
        try {
            BigDecimal number = number(value)
                    .setScale(scale, RoundingMode.UNNECESSARY);
            if (number.signum() < 0 || number.compareTo(max) > 0) {
                throw new NumberFormatException();
            }
            return number;
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new IllegalArgumentException("Podaj nieujemną liczbę, maksymalnie " + max
                    + ", do " + scale + " miejsc po przecinku.");
        }
    }
}
