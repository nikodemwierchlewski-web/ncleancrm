package pl.nclean.crm.online;

import java.math.*;
import java.util.*;

public record Offer(List<Line> lines) {
    public record Line(long service, String name, String unit, BigDecimal quantity, BigDecimal base, BigDecimal price) {
        public BigDecimal amount() {
            return price.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
        }

        public BigDecimal change() {
            return price.subtract(base);
        }
    }

    public Offer {
        lines = List.copyOf(lines);
        if (lines.isEmpty() || lines.size() > 30) throw new IllegalArgumentException("Wybierz od 1 do 30 usług.");
        if (lines.stream()
                        .map(Line::amount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .precision()
                > 14) throw new IllegalArgumentException("Łączna kwota jest za duża.");
    }

    public BigDecimal total() {
        return lines.stream().map(Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
    /** Percent off when we already work in the customer's district that day. */
    public static final int NEAR_DISCOUNT = 10;
    /** The smallest order in zł, also after the district discount. It stands on the website too. */
    public static final int MINIMUM = 150;
    /** The amount shown to a client who has not agreed on a price yet. */
    public static BigDecimal atLeast(BigDecimal amount) {
        return amount.max(BigDecimal.valueOf(MINIMUM).setScale(2));
    }
    /** Catalogue prices add up to less than the smallest order. A price agreed by the owner is never questioned. */
    public boolean belowMinimum() {
        return total().signum() > 0
                && total().compareTo(BigDecimal.valueOf(MINIMUM)) < 0
                && (discounted() || lines.stream().allMatch(l -> l.change().signum() == 0));
    }

    public BigDecimal missing() {
        return BigDecimal.valueOf(MINIMUM).subtract(total());
    }

    private static BigDecimal nearChange(BigDecimal base) {
        return base.multiply(BigDecimal.valueOf(NEAR_DISCOUNT))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                .negate();
    }
    /** The catalogue price on a day in the customer's district. */
    public Offer nearby() {
        return new Offer(lines.stream()
                .map(l -> new Line(
                        l.service(),
                        l.name(),
                        l.unit(),
                        l.quantity(),
                        l.base(),
                        l.base().add(nearChange(l.base()))))
                .toList());
    }
    /** The same discount taken off prices the owner has already agreed on. */
    Offer cheaper() {
        return new Offer(lines.stream()
                .map(l -> new Line(
                        l.service(),
                        l.name(),
                        l.unit(),
                        l.quantity(),
                        l.base(),
                        l.price().add(nearChange(l.price()))))
                .toList());
    }
    /** Every price still carries the district discount. False as soon as the owner agrees on something else. */
    public boolean discounted() {
        return total().signum() > 0 && lines.stream().allMatch(l -> l.change().compareTo(nearChange(l.base())) == 0);
    }

    public Map<Long, BigDecimal> quantities() {
        var values = new LinkedHashMap<Long, BigDecimal>();
        lines.forEach(l -> values.put(l.service(), l.quantity()));
        return values;
    }

    public Map<Long, BigDecimal> prices() {
        var values = new LinkedHashMap<Long, BigDecimal>();
        lines.forEach(l -> values.put(l.service(), l.price()));
        return values;
    }

    private static String pl(BigDecimal n) {
        return n.toPlainString().replace('.', ',');
    }

    public String summary() {
        return list() + minimum();
    }

    private String minimum() {
        return belowMinimum()
                ? " Minimalne zamówienie to " + MINIMUM + " zł, więc za brakujące " + pl(missing())
                        + " zł wyczyścimy coś jeszcze."
                : "";
    }

    private String list() {
        var text = new StringBuilder("Dzień dobry! Przesyłam wycenę NClean.\n");
        for (var l : lines)
            text.append("• ")
                    .append(l.name())
                    .append(" · ")
                    .append(pl(l.quantity().stripTrailingZeros()))
                    .append(" ")
                    .append(l.unit())
                    .append(" — ")
                    .append(pl(l.amount()))
                    .append(" zł\n");
        return text + "Razem " + pl(total()) + " zł.";
    }
    /** Text for a quote that got the discount together with the date. */
    public String nearSummary() {
        return list() + " To cena z rabatem " + NEAR_DISCOUNT + "%, bo tego dnia pracujemy w Państwa dzielnicy."
                + minimum();
    }

    public String message() {
        return summary() + " Czy akceptują Państwo wycenę? Termin potwierdzimy osobno.";
    }

    static void quantity(BigDecimal qty) {
        if (qty.signum() <= 0 || qty.scale() > 2 || qty.compareTo(BigDecimal.valueOf(9999)) > 0)
            throw new IllegalArgumentException("Sprawdź ilość usługi.");
    }

    static Offer calculate(
            List<Map<String, Object>> catalog, Map<Long, BigDecimal> quantities, Map<Long, BigDecimal> changes) {
        var lines = new ArrayList<Line>();
        for (var item : catalog) {
            long id = ((Number) item.get("id")).longValue();
            if (!quantities.containsKey(id)) continue;
            var qty = quantities.get(id);
            quantity(qty);
            var base = (BigDecimal) item.get("price");
            var price = base.add(changes.getOrDefault(id, BigDecimal.ZERO));
            if (price.signum() < 0 || price.scale() > 2 || price.precision() > 12)
                throw new IllegalArgumentException("Sprawdź rabat lub dopłatę. Cena musi być nieujemna.");
            lines.add(new Line(id, (String) item.get("name"), (String) item.get("unit"), qty, base, price));
        }
        if (lines.size() != quantities.size()) throw new IllegalArgumentException("Usługa jest niedostępna.");
        return new Offer(lines);
    }
}
