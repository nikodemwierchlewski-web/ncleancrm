package pl.nclean.crm.ui;

import java.time.LocalDate;
import java.util.Map;

/** Navigation after a successful write; never accepts a URL supplied by the browser. */
public final class BookingReturn {
    private BookingReturn() {}

    public static String destination(Map<String, String> fields, long booking, Long customer) {
        var day = LocalDate.parse(fields.get("day"));
        if ("true".equals(fields.get("historical")) && "history".equals(fields.get("after_save"))) {
            return "/orders?day=" + day + "&history=true&saved=" + booking + "#new-order";
        }
        String origin = fields.getOrDefault("origin", "orders");
        return switch (origin) {
            case "today" -> "/today?date=" + day + "&saved=" + booking + "#today-order-" + booking;
            case "customer" -> customer == null ? "/orders?day=" + day + "&saved=1" :
                    "/customers/" + customer + "?saved=" + booking + "#visit-" + booking;
            case "calendar" -> "/calendar?day=" + day + "&saved=" + booking;
            default -> "/orders?day=" + day + "&saved=1#order-" + booking;
        };
    }
}
