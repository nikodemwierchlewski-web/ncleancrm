package pl.nclean.crm.online;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/** Sends and answers booking requests in tests, with the fields a test does not care about left out. */
final class Requests {
    private Requests() {}

    static boolean submit(
            OnlineService online,
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal quantity,
            LocalDateTime time,
            byte[] photo) {
        return online.submit(new OnlineService.BookingForm(
                token, name, phone, address, area, service, quantity, time, photo, Map.of(), Origin.UNKNOWN));
    }

    static boolean submit(
            OnlineService online,
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal quantity,
            LocalDateTime time,
            byte[] photo,
            Map<Long, BigDecimal> extras) {
        return online.submit(new OnlineService.BookingForm(
                token, name, phone, address, area, service, quantity, time, photo, extras, Origin.UNKNOWN));
    }

    static boolean submit(
            OnlineService online,
            UUID token,
            String name,
            String phone,
            String address,
            long area,
            long service,
            BigDecimal quantity,
            LocalDateTime time,
            byte[] photo,
            Map<Long, BigDecimal> extras,
            Origin origin) {
        return online.submit(new OnlineService.BookingForm(
                token, name, phone, address, area, service, quantity, time, photo, extras, origin));
    }

    static Long decide(
            OnlineService online, long id, boolean decline, LocalDateTime time, BigDecimal price, Long customer) {
        return decide(online, id, decline, time, price, customer, 0, "UNKNOWN", false);
    }

    static Long decide(
            OnlineService online,
            long id,
            boolean decline,
            LocalDateTime time,
            BigDecimal price,
            Long customer,
            int revision) {
        return decide(online, id, decline, time, price, customer, revision, "UNKNOWN", false);
    }

    static Long decide(
            OnlineService online,
            long id,
            boolean decline,
            LocalDateTime time,
            BigDecimal price,
            Long customer,
            int revision,
            String source) {
        return decide(online, id, decline, time, price, customer, revision, source, false);
    }

    static Long decide(
            OnlineService online,
            long id,
            boolean decline,
            LocalDateTime time,
            BigDecimal price,
            Long customer,
            int revision,
            String source,
            boolean discount) {
        if (!decline)
            return online.accept(new OnlineService.Acceptance(id, revision, time, price, customer, source, discount));
        online.decline(id, revision);
        return null;
    }
}
