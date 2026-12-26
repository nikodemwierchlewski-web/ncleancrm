package pl.nclean.crm.fuel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import pl.nclean.crm.fuel.FuelJournalService.Purchase;
import pl.nclean.crm.shared.BusinessDates;

/** A purchase form with its numbers read and every rule checked that needs no database. */
record FuelEntry(
        Purchase form,
        BigDecimal amount,
        BigDecimal litres,
        BigDecimal price,
        BigDecimal odometer,
        BigDecimal generator) {
    private static final BigDecimal TWO_GROSZE = new BigDecimal("0.02");
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999.999");

    static FuelEntry of(Purchase form) {
        checkKind(form);
        var amount = FuelJournalService.decimal(form.amount(), 2, "9999999999.99", false);
        var litres = FuelJournalService.decimal(form.litres(), 3, "9999999.999", true);
        var price = FuelJournalService.decimal(form.price(), 3, "9999999.999", true);
        var odometer = FuelJournalService.decimal(form.odometer(), 1, "999999999.9", true);
        if (zero(litres) || zero(price))
            throw new IllegalArgumentException("Litry i cena litra muszą być dodatnie albo pozostawione puste.");
        price = litrePrice(amount, litres, price);
        var generator = FuelJournalService.decimal(form.generatorMeter(), 2, "9999999999.99", true);
        var entry = new FuelEntry(form, amount, litres, price, odometer, generator);
        entry.checkFullTank();
        if (form.note() == null || form.note().length() > 1000)
            throw new IllegalArgumentException("Notatka może mieć do 1000 znaków.");
        return entry;
    }

    private static void checkKind(Purchase form) {
        var latest = LocalDateTime.now(ZoneId.of("Europe/Warsaw")).plusMinutes(5);
        if (form.time() == null || form.time().isAfter(latest))
            throw new IllegalArgumentException("Podaj datę i godzinę zakupu, bez przyszłych tankowań.");
        BusinessDates.period(form.time().toLocalDate(), "day");
        FuelJournalService.fuel(form.fuel());
        if (form.target() == null || !Set.of("CAR", "GENERATOR", "SHARED").contains(form.target()))
            throw new IllegalArgumentException("Wybierz przeznaczenie paliwa.");
    }

    private static boolean zero(BigDecimal value) {
        return value != null && value.signum() == 0;
    }

    /** The price typed in, or the one that follows from the bill when the field was left empty. */
    private static BigDecimal litrePrice(BigDecimal amount, BigDecimal litres, BigDecimal price) {
        if (litres == null) return price;
        var calculated = amount.divide(litres, 3, RoundingMode.HALF_UP);
        if (price != null
                && differs(price, calculated)
                && differs(FuelJournalService.rounded(litres.multiply(price)), amount))
            throw new IllegalArgumentException(
                    "Kwota, litry i cena litra nie są zgodne. Popraw dane lub zostaw cenę pustą.");
        if (calculated.compareTo(MAX_PRICE) > 0)
            throw new IllegalArgumentException("Wyliczona cena litra przekracza limit. Sprawdź kwotę i liczbę litrów.");
        if (price != null) return price;
        return calculated.signum() > 0 ? calculated : null;
    }

    static boolean differs(BigDecimal a, BigDecimal b) {
        return a.subtract(b).abs().compareTo(TWO_GROSZE) > 0;
    }

    private void checkFullTank() {
        if (form.full() && carReading() == null && generatorReading() == null)
            throw new IllegalArgumentException(
                    "Tankowanie do pełna wymaga odczytu licznika samochodu lub motogodzin agregatu.");
        if (form.meteredFull() && (!form.full() || !form.complete() || litres == null || !measuredWithItsOwnFuel()))
            throw new IllegalArgumentException(
                    "Wybierz samochód — diesel lub agregat — benzyna i podaj licznik oraz litry.");
    }

    private boolean measuredWithItsOwnFuel() {
        return carReading() != null && "DIESEL".equals(form.fuel())
                || generatorReading() != null && "PETROL".equals(form.fuel());
    }

    /** The odometer when this purchase went into the car, otherwise null. */
    BigDecimal carReading() {
        return "CAR".equals(form.target()) ? odometer : null;
    }

    /** The hour meter when this purchase went into the generator, otherwise null. */
    BigDecimal generatorReading() {
        return "GENERATOR".equals(form.target()) ? generator : null;
    }

    /** The car takes diesel and the generator petrol. */
    boolean wrongFuel() {
        return "CAR".equals(form.target()) && !"DIESEL".equals(form.fuel())
                || "GENERATOR".equals(form.target()) && !"PETROL".equals(form.fuel());
    }

    /** In the order of the columns written by insert and update; also the payload that recognises a repeated form. */
    List<Object> values() {
        return Arrays.asList(
                form.time(),
                form.target(),
                form.fuel(),
                amount,
                litres,
                price,
                form.full(),
                odometer,
                form.complete(),
                form.note().strip(),
                form.receipt(),
                generator,
                form.meteredFull());
    }
}
