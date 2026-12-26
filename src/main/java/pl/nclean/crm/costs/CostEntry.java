package pl.nclean.crm.costs;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import pl.nclean.crm.shared.BusinessDates;
import pl.nclean.crm.shared.DecimalInput;
import pl.nclean.crm.shared.FormError;

/** One expense read from the form. Everything that can be judged without the database is already checked here. */
record CostEntry(
        Long id,
        long version,
        UUID token,
        LocalDate day,
        String category,
        String title,
        String supplier,
        String note,
        BigDecimal amount,
        BigDecimal quantity,
        BigDecimal odometer,
        Long asset,
        Long chemical,
        UUID receipt,
        String effect,
        LocalDate month,
        String covered) {
    static CostEntry of(Map<String, String> p) {
        String category = p.get("category");
        if (!CostService.CATEGORIES.containsKey(Objects.toString(category, "")))
            throw new IllegalArgumentException(
                    "Wybierz rodzaj wydatku. Paliwo zapisuj w istniejącym formularzu tankowania.");
        var day = date(p.get("spent_on"), true);
        if (day.isAfter(BusinessDates.today()))
            throw new IllegalArgumentException("Zakup lub rachunek zapisz najwcześniej w dniu zdarzenia.");
        String title = text(p, "title", 160, true);
        String supplier = text(p, "supplier", 160, false);
        String note = text(p, "note", 2000, false);
        var amount = number(p.get("amount"), 2, "9999999999.99", false);
        var quantity = number(p.get("quantity"), 3, "99999999999.999", true);
        var odometer = number(p.get("odometer"), 1, "999999999.9", true);
        if (quantity != null && quantity.signum() == 0)
            throw new IllegalArgumentException("Ilość musi być dodatnia lub pusta.");
        if (odometer != null && !category.startsWith("CAR_"))
            throw new IllegalArgumentException("Przebieg w tym formularzu dotyczy samochodu.");
        Long id = id(p, "id");
        Long asset = id(p, "asset_id");
        Long chemical = id(p, "chemical_id");
        long version = Long.parseLong(p.getOrDefault("version", "0"));
        UUID token = UUID.fromString(Objects.toString(p.get("token"), ""));
        UUID receipt = p.getOrDefault("receipt_id", "").isBlank() ? null : UUID.fromString(p.get("receipt_id"));
        String effect = effect(category);
        LocalDate month = null;
        String covered = null;
        if (p.containsKey("covered")) {
            if (!effect.equals("OPERATING"))
                throw new IllegalArgumentException("Ten zakup nie jest kosztem miesięcznym.");
            month = YearMonth.parse(FormError.required(p, "covered_month")).atDay(1);
            BusinessDates.period(month, "day");
            covered = text(p, "covered_category", 20, true);
            effect = "COVERED";
        }
        return new CostEntry(
                id, version, token, day, category, title, supplier, note, amount, quantity, odometer, asset, chemical,
                receipt, effect, month, covered);
    }

    private static String effect(String category) {
        return switch (category) {
            case "EQUIPMENT_PURCHASE" -> "INVESTMENT";
            case "CHEMISTRY" -> "PURCHASE_ONLY";
            default -> "OPERATING";
        };
    }

    boolean purchase() {
        return category.equals("EQUIPMENT_PURCHASE");
    }

    boolean car() {
        return category.startsWith("CAR_");
    }

    /** Only these kinds of expense may point at a piece of equipment or at the car. */
    boolean concernsAsset() {
        return purchase() || car() || category.equals("EQUIPMENT_SERVICE") || category.equals("MATERIAL");
    }

    /** The same form with the equipment it finally belongs to; a purchase without a quantity means one piece. */
    CostEntry with(Long chosen) {
        var pieces = purchase() && quantity == null ? BigDecimal.ONE : quantity;
        return new CostEntry(
                id, version, token, day, category, title, supplier, note, amount, pieces, odometer, chosen, chemical,
                receipt, effect, month, covered);
    }

    /** What a repeated form is compared with; the order matters for forms sent before an update. */
    List<Object> payload(Map<String, String> p) {
        return Arrays.asList(
                day,
                category,
                title,
                supplier,
                note,
                amount,
                quantity,
                odometer,
                asset,
                chemical,
                receipt,
                effect,
                month,
                covered,
                p.get("asset_category"),
                p.get("model"),
                p.get("serial_number"),
                p.get("warranty_until"));
    }

    static String text(Map<String, String> p, String key, int max, boolean required) {
        String value = p.getOrDefault(key, "").strip();
        if (value.length() > max || required && value.isBlank())
            throw new IllegalArgumentException("Sprawdź opis i długość pól.");
        return value;
    }

    static LocalDate date(String value, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) throw new IllegalArgumentException("Wybierz datę.");
            return null;
        }
        var day = LocalDate.parse(value);
        BusinessDates.period(day, "day");
        return day;
    }

    private static Long id(Map<String, String> p, String key) {
        String value = p.get(key);
        return value == null || value.isBlank() ? null : Long.valueOf(value);
    }

    private static BigDecimal number(String value, int scale, String max, boolean optional) {
        return DecimalInput.parse(value, scale, new BigDecimal(max), optional);
    }
}
